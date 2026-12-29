#include "ai/ai_service.h"

#include <algorithm>
#include <cmath>

#include "nav/pathfinder.h"
#include "perception/sight.h"
#include "physics/physics_service.h"

namespace astratto {

namespace {
constexpr float PI = 3.14159265358979f;
inline float clamp01(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
inline int fl(float v) { return static_cast<int>(std::floor(v)); }

float curve(uint32_t kind, float t) {
    switch (kind) {
        case ASTRATTO_CURVE_INVERSE: return 1 - t;
        case ASTRATTO_CURVE_QUADRATIC: return t * t;
        case ASTRATTO_CURVE_LOGISTIC: return 1.0f / (1.0f + std::exp(-10.0f * (t - 0.5f)));
        case ASTRATTO_CURVE_STEP: return t >= 0.5f ? 1.0f : 0.0f;
        default: return t;
    }
}
}  // namespace

astratto_handle AiService::reserve(uint32_t kind) {
    if (kind == ASTRATTO_KIND_AGENT) return agents_.reserve();
    if (kind == ASTRATTO_KIND_POLICY) return policies_.reserve();
    return ASTRATTO_NO_HANDLE;
}

bool AiService::release(Engine&, astratto_handle h) {
    if (handleKind(h) == ASTRATTO_KIND_AGENT) return agents_.release(h);
    if (handleKind(h) == ASTRATTO_KIND_POLICY) return policies_.release(h);
    return false;
}

uint32_t AiService::live(uint32_t kind) const {
    if (kind == ASTRATTO_KIND_AGENT) return agents_.live();
    if (kind == ASTRATTO_KIND_POLICY) return policies_.live();
    return 0;
}

void AiService::worldChanged(Engine&) {
    // a new world: every route is of the old one
    agents_.each([](astratto_handle, const Agent& ca) { Agent& a = const_cast<Agent&>(ca); a.route.clear(); a.routeAt = 0; a.wantPath = a.moving; a.navSeen = 0; });
}

int AiService::command(Engine& e, uint32_t type, const uint8_t* rec, uint32_t bytes) {
    switch (type) {
        case ASTRATTO_CMD_POLICY_CREATE: {
            astratto_cmd_policy_create c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            const uint64_t need = sizeof(c) + static_cast<uint64_t>(c.actions) * sizeof(astratto_action) + static_cast<uint64_t>(c.considerations) * sizeof(astratto_consideration);
            if (bytes < need) return ASTRATTO_ERR_STREAM;
            if (!policies_.valid(c.handle)) { e.error(type, ASTRATTO_ERR_HANDLE, c.handle); return ASTRATTO_OK; }
            if (c.actions == 0 || c.actions > 64 || c.considerations > 512) return ASTRATTO_ERR_ARGUMENT;
            std::unique_ptr<Policy> p(new Policy());
            p->actions.resize(c.actions);
            p->considerations.resize(c.considerations);
            std::memcpy(p->actions.data(), rec + sizeof(c), c.actions * sizeof(astratto_action));
            if (c.considerations) std::memcpy(p->considerations.data(), rec + sizeof(c) + c.actions * sizeof(astratto_action), c.considerations * sizeof(astratto_consideration));
            for (const astratto_action& a : p->actions)
                if (static_cast<uint64_t>(a.first) + a.count > c.considerations || a.kind > ASTRATTO_ACT_CUSTOM) return ASTRATTO_ERR_ARGUMENT;
            for (const astratto_consideration& k : p->considerations) if (k.input >= ASTRATTO_IN_COUNT) return ASTRATTO_ERR_ARGUMENT;
            p->inertia = c.inertia;
            p->think = c.think > 0 ? c.think : 0.2f;
            policies_.put(c.handle, std::move(p));
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_AGENT_CREATE: {
            astratto_cmd_agent_create c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            if ((c.flags & ASTRATTO_AGENT_DOMAIN_MASK) == ASTRATTO_AGENT_DOMAIN_MASK) return ASTRATTO_ERR_ARGUMENT;
            if (!agents_.valid(c.handle)) { e.error(type, ASTRATTO_ERR_HANDLE, c.handle); return ASTRATTO_OK; }
            std::unique_ptr<Agent> a(new Agent());
            a->self = c.handle; a->policy = c.policy; a->body = c.body;
            a->x = c.x; a->y = c.y; a->z = c.z;
            if (PhysicsService* ps = e.service<PhysicsService>()) if (Mover* m = ps->mover(c.body)) { a->x = m->x; a->y = m->y; a->z = m->z; m->flags |= ASTRATTO_MOVER_AGENT; }
            a->homeX = a->x; a->homeY = a->y; a->homeZ = a->z;
            a->eye = c.eye > 0 ? c.eye : 1.6f; a->viewRange = c.view_range > 0 ? c.view_range : 40; a->viewCos = c.view_cos; a->hearRange = c.hear_range;
            a->team = c.team; a->flags = c.flags; a->rng = c.seed ? c.seed : static_cast<uint32_t>(handleIndex(c.handle) * 2654435761u + 1u);
            a->thinkTimer = static_cast<float>(handleIndex(c.handle) % 7) * 0.03f;     // minds do not all think on the same frame
            agents_.put(c.handle, std::move(a));
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_AGENT_FACT: {
            astratto_cmd_agent_fact c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            Agent* a = agents_.get(c.handle);
            if (!a) { e.error(type, ASTRATTO_ERR_HANDLE, c.handle); return ASTRATTO_OK; }
            if (c.index >= 16) return ASTRATTO_ERR_ARGUMENT;
            a->facts[c.index] = c.value;
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_AGENT_TARGET: {
            astratto_cmd_agent_target c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            Agent* a = agents_.get(c.handle);
            if (!a) { e.error(type, ASTRATTO_ERR_HANDLE, c.handle); return ASTRATTO_OK; }
            if (a->target != c.target) { a->sees = false; a->lastSeen = -1e9; }
            a->target = c.target;
            a->hasTargetPlace = c.target == ASTRATTO_NO_HANDLE && (c.x != 0 || c.y != 0 || c.z != 0);
            if (a->hasTargetPlace) { a->targetX = c.x; a->targetY = c.y; a->targetZ = c.z; }
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_AGENT_GOAL: {
            astratto_cmd_agent_goal c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            Agent* a = agents_.get(c.handle);
            if (!a) { e.error(type, ASTRATTO_ERR_HANDLE, c.handle); return ASTRATTO_OK; }
            if (!a->hasGoal || std::abs(a->goalX-c.x)+std::abs(a->goalY-c.y)+std::abs(a->goalZ-c.z)>0.5f) a->partialStreak=0;
            a->hasGoal = true; a->goalX = c.x; a->goalY = c.y; a->goalZ = c.z;
            a->wantPath = true; a->arrived = false; a->fails = 0; a->stuck = false;
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_AGENT_POLICY: {
            astratto_cmd_agent_policy c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            Agent* a = agents_.get(c.handle);
            if (!a) { e.error(type, ASTRATTO_ERR_HANDLE, c.handle); return ASTRATTO_OK; }
            a->policy = c.policy; a->current = -1; a->thinkTimer = 0;
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_AGENT_RATE: {
            astratto_cmd_agent_fact c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            if (!std::isfinite(c.value) || c.value < 0 || c.value > 2) return ASTRATTO_ERR_ARGUMENT;
            Agent* a = agents_.get(c.handle);
            if (!a) { e.error(type, ASTRATTO_ERR_HANDLE, c.handle); return ASTRATTO_OK; }
            a->rate = c.value; return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_AGENT_FORCE: {
            astratto_cmd_agent_force c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            Agent* a = agents_.get(c.handle);
            if (!a) { e.error(type, ASTRATTO_ERR_HANDLE, c.handle); return ASTRATTO_OK; }
            const Policy* p = policies_.get(a->policy);
            if (c.action < 0) { a->forced = -2; a->thinkTimer = 0; return ASTRATTO_OK; }
            if (p == nullptr) return ASTRATTO_ERR_STATE;
            for (size_t i = 0; i < p->actions.size(); i++) if (p->actions[i].id == static_cast<uint32_t>(c.action)) { a->forced = static_cast<int>(i); a->thinkTimer = 0; return ASTRATTO_OK; }
            return ASTRATTO_ERR_ARGUMENT;
        }
        case ASTRATTO_CMD_NOISE: {
            astratto_cmd_noise c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            noises_.push_back(c);
            return ASTRATTO_OK;
        }
        case ASTRATTO_CMD_AVOID: {
            astratto_cmd_avoid c;
            if (!readRecord(rec, bytes, c)) return ASTRATTO_ERR_STREAM;
            if (!std::isfinite(c.x + c.y + c.z + c.radius + c.life) || c.radius <= 0 || c.radius > 8 || c.life <= 0 || c.life > 60) return ASTRATTO_ERR_ARGUMENT;
            // the same place again (a disc renewed) keeps one entry; a crowded street keeps the 64 newest
            const double until = e.time() + c.life;
            for (Avoid& v : avoids_) if (std::fabs(v.x - c.x) < 0.25f && std::fabs(v.z - c.z) < 0.25f && std::fabs(v.y - c.y) < 1.0f) { v.radius = c.radius; v.until = until; v.y = c.y; return ASTRATTO_OK; }
            if (avoids_.size() >= 64) avoids_.erase(avoids_.begin());
            avoids_.push_back(Avoid{c.x, c.y, c.z, c.radius, until});
            return ASTRATTO_OK;
        }
        default: return -1;
    }
}

bool AiService::targetPosition(Engine& e, const Agent& a, float* pos) const {
    if (a.target == ASTRATTO_NO_HANDLE) return false;
    if (handleKind(a.target) == ASTRATTO_KIND_AGENT) {
        const Agent* t = agents_.get(a.target);
        if (!t) return false;
        pos[0] = t->x; pos[1] = t->y + 0.9f; pos[2] = t->z;
        return true;
    }
    PhysicsService* ps = e.service<PhysicsService>();
    return ps != nullptr && ps->bodyPosition(a.target, pos, nullptr);
}

float AiService::input(const Engine& e, const Agent& a, uint32_t which) const {
    if (which < 16) return a.facts[which];
    const double now = e.time();
    switch (which) {
        case ASTRATTO_IN_TARGET_SEEN: return a.sees ? 1.0f : 0.0f;
        case ASTRATTO_IN_TARGET_DISTANCE: {
            if (a.target == ASTRATTO_NO_HANDLE && !a.hasTargetPlace) return 1e6f;
            const float dx = a.targetX - a.x, dy = a.targetY - a.y, dz = a.targetZ - a.z;
            return std::sqrt(dx * dx + dy * dy + dz * dz);
        }
        case ASTRATTO_IN_SINCE_SEEN: return static_cast<float>(std::min(1e6, now - a.lastSeen));
        case ASTRATTO_IN_SINCE_HEARD: return static_cast<float>(std::min(1e6, now - a.lastHeard));
        case ASTRATTO_IN_TIME_IN_ACTION: return a.actionTime;
        case ASTRATTO_IN_RANDOM: return a.random;
        case ASTRATTO_IN_GOAL_DISTANCE: {
            if (!a.hasGoal) return 1e6f;
            const float dx = a.goalX - a.x, dy = a.goalY - a.y, dz = a.goalZ - a.z;
            return std::sqrt(dx * dx + dy * dy + dz * dz);
        }
        case ASTRATTO_IN_HAS_TARGET: return a.target != ASTRATTO_NO_HANDLE || a.hasTargetPlace ? 1.0f : 0.0f;
        default: return 0;
    }
}

float AiService::score(const Engine& e, const Agent& a, const Policy& p, size_t ai) const {
    const astratto_action& act = p.actions[ai];
    float s = act.base;
    for (uint32_t k = 0; k < act.count && s > 0; k++) {
        const astratto_consideration& c = p.considerations[act.first + k];
        const float span = c.hi - c.lo;
        const float t = span == 0 ? (input(e, a, c.input) >= c.lo ? 1.0f : 0.0f) : clamp01((input(e, a, c.input) - c.lo) / span);
        const float w = clamp01(c.weight);
        s *= 1.0f - w * (1.0f - clamp01(curve(c.curve, t)));
    }
    if (static_cast<int>(ai) == a.current) s *= 1.0f + p.inertia;
    return s;
}

void AiService::decide(Engine& e, Agent& a) {
    const Policy* p = policies_.get(a.policy);
    if (p == nullptr || p->actions.empty()) return;
    a.random = rand01(a);
    int best = -1;
    if (a.forced >= 0 && a.forced < static_cast<int>(p->actions.size())) best = a.forced;
    else {
        float bs = 0;
        for (size_t i = 0; i < p->actions.size(); i++) { const float s = score(e, a, *p, i); if (s > bs) { bs = s; best = static_cast<int>(i); } }
    }
    if (best == a.current) return;
    astratto_evt_agent ev{};
    ev.handle = a.self; ev.other = a.target;
    ev.value = best >= 0 ? static_cast<int32_t>(p->actions[static_cast<size_t>(best)].id) : -1;
    ev.extra = a.current >= 0 ? static_cast<int32_t>(p->actions[static_cast<size_t>(a.current)].id) : -1;
    e.emit(ev, ASTRATTO_EVT_AGENT_ACTION);
    a.current = best;
    a.actionTime = 0;
    a.route.clear(); a.routeAt = 0; a.arrived = false; a.stuck = false; a.fails = 0;
    a.wantPath = false; a.moving = false;
}

/** What the current action wants: a place to go (and a route to be searched for it), or to stay where it is. */
void AiService::plan(Engine& e, Agent& a, const VoxelWorld* w) {
    const Policy* p = policies_.get(a.policy);
    if (p == nullptr || a.current < 0 || w == nullptr) { a.moving = false; return; }
    const astratto_action& act = p->actions[static_cast<size_t>(a.current)];
    a.speed = act.speed > 0 ? act.speed : 1.6f;
    auto setDest = [&](float x, float y, float z) {
        const float dx = x - a.destX, dz = z - a.destZ;
        // a destination that moved more than a metre and a half, or a plan with no route yet, is searched for again
        // having arrived counts only while it is still there: pushed or knocked away from the place, it goes back
        const float fx = x - a.x, fz = z - a.z;
        const bool away = fx * fx + fz * fz > 1.0f;
        if (!a.moving || dx * dx + dz * dz > 2.25f || (a.route.empty() && (!a.arrived || away))) { a.wantPath = !a.arrived || away || dx * dx + dz * dz > 2.25f; if (a.wantPath) a.arrived = false; }
        a.destX = x; a.destY = y; a.destZ = z;
        a.moving = true;
    };
    switch (act.kind) {
        case ASTRATTO_ACT_IDLE: case ASTRATTO_ACT_HOLD:
            a.moving = false; a.wantPath = false; a.route.clear(); break;
        case ASTRATTO_ACT_CUSTOM:
            if (a.hasGoal) setDest(a.goalX, a.goalY, a.goalZ); else { a.moving = false; a.route.clear(); }
            break;
        case ASTRATTO_ACT_MOVE_TO_GOAL:
            if (a.hasGoal) setDest(a.goalX, a.goalY, a.goalZ); else a.moving = false;
            break;
        case ASTRATTO_ACT_APPROACH: {
            if (a.target == ASTRATTO_NO_HANDLE && !a.hasTargetPlace) { a.moving = false; break; }
            const float dx = a.targetX - a.x, dz = a.targetZ - a.z, d = std::sqrt(dx * dx + dz * dz);
            if (d <= std::max(0.5f, act.range)) { a.moving = false; a.route.clear(); if (!a.arrived) { a.arrived = true; astratto_evt_agent ev{}; ev.handle = a.self; ev.other = a.target; e.emit(ev, ASTRATTO_EVT_AGENT_ARRIVED); } break; }
            a.arrived = false;
            setDest(a.targetX, a.targetY - 0.9f, a.targetZ);
            break;
        }
        case ASTRATTO_ACT_FLEE: {
            if (a.target == ASTRATTO_NO_HANDLE && !a.hasTargetPlace) { a.moving = false; break; }
            float dx = a.x - a.targetX, dz = a.z - a.targetZ, d = std::sqrt(dx * dx + dz * dz);
            const float want = act.range > 0 ? act.range : 20;
            if (d >= want) { a.moving = false; a.route.clear(); break; }
            if (a.moving && !a.route.empty() && a.routeAt < a.route.size() / 3) break;      // keep running the way it chose
            if (d < 1e-3f) { dx = 1; dz = 0; d = 1; }
            dx /= d; dz /= d;
            // the way out: straight away if it can stand there, else a little to either side
            for (int k = 0; k < 7; k++) {
                const float ang = (k == 0 ? 0 : (k + 1) / 2 * 0.45f * ((k & 1) ? 1.0f : -1.0f));
                const float c = std::cos(ang), s = std::sin(ang);
                const float ox = dx * c - dz * s, oz = dx * s + dz * c;
                const float tx = a.x + ox * want, tz = a.z + oz * want;
                const int ty = Pathfinder::stepY(*w, fl(tx), fl(tz), fl(a.y + 0.5f), (a.flags & ASTRATTO_AGENT_DOORS) != 0);
                if (ty >= 0 || k == 6) { a.moving = false; setDest(tx, ty >= 0 ? static_cast<float>(ty) : a.y, tz); a.wantPath = true; break; }
            }
            break;
        }
        case ASTRATTO_ACT_INVESTIGATE: {
            const bool seenLater = a.lastSeen >= a.lastHeard;
            if (a.lastSeen < -1e8 && a.lastHeard < -1e8) { a.moving = false; break; }
            const float tx = seenLater ? a.targetX : a.heardX, ty = seenLater ? a.targetY - 0.9f : a.heardY, tz = seenLater ? a.targetZ : a.heardZ;
            const float dx = tx - a.x, dz = tz - a.z;
            if (dx * dx + dz * dz < 1.0f) { a.moving = false; if (!a.arrived) { a.arrived = true; astratto_evt_agent ev{}; ev.handle = a.self; e.emit(ev, ASTRATTO_EVT_AGENT_ARRIVED); } break; }
            setDest(tx, ty, tz);
            break;
        }
        case ASTRATTO_ACT_WANDER: {
            if (a.moving && !a.arrived && !a.stuck) break;
            if ((a.arrived || a.stuck) && !a.waiting && a.actionTime > 0.05f) { a.waiting = true; a.pause = 1.0f + 2.5f * rand01(a); }
            if (a.waiting && a.pause > 0) break;
            a.waiting = false;
            const float range = act.range > 0 ? act.range : 8;
            // (0.4.8) the first tries only take a spot it can walk to straight from where it stands (a stroll round a
            // cramped home kept picking a cell behind a wall and stalling on it); the last fall back to any standing cell
            const bool doors = (a.flags & ASTRATTO_AGENT_DOORS) != 0;
            for (int tries = 0; tries < 12; tries++) {
                const float ang = rand01(a) * 2 * PI, dist = range * (0.3f + 0.7f * rand01(a));
                const float tx = a.homeX + std::cos(ang) * dist, tz = a.homeZ + std::sin(ang) * dist;
                const int ty = Pathfinder::stepY(*w, fl(tx), fl(tz), fl(a.homeY + 0.5f), doors);
                if (ty < 0) continue;
                if (tries < 9 && (std::abs(static_cast<float>(ty) - a.y) > 1.2f || !Pathfinder::clearBody(*w, a.x, a.y, a.z, static_cast<float>(fl(tx)) + 0.5f, static_cast<float>(fl(tz)) + 0.5f, doors, 0.3f))) continue;
                a.arrived = false; a.stuck = false; a.moving = false;
                setDest(static_cast<float>(fl(tx)) + 0.5f, static_cast<float>(ty), static_cast<float>(fl(tz)) + 0.5f);
                a.wantPath = true;
                break;
            }
            break;
        }
        default: a.moving = false; break;
    }
}

void AiService::follow(Engine& e, Agent& a, const VoxelWorld* w, float dt, PhysicsService* phys) {
    Mover* m = phys ? phys->mover(a.body) : nullptr;
    if (m && m->posed) return;
    Pathfinder::Swimmer swimmer((a.flags & ASTRATTO_AGENT_SWIMS) != 0);
    float wantX = 0, wantZ = 0, jump = 0;
    if(m){m->climb=false;m->wishY=0;}
    a.yieldTime=std::max(0.f,a.yieldTime-dt);a.yieldCooldown=std::max(0.f,a.yieldCooldown-dt);
    auto rememberBlock=[&](int x,int y,int z){
        const int cell=x|(z<<11)|(y<<22);bool found=false;
        for(auto& p:a.blockedCosts)if(p.first==cell){p.second=std::min(80.f,p.second+12.f);found=true;}
        if(!found)a.blockedCosts.emplace_back(cell,12.f);
        if(a.blockedCosts.size()>32)a.blockedCosts.erase(a.blockedCosts.begin());
        a.forgetBlockedAt=e.time()+30;
    };
    // Consume reached waypoints and steer toward the next one in the same frame.
    while (a.moving && w != nullptr && !a.route.empty() && a.routeAt * 3 < a.route.size()) {
        const bool doors = (a.flags & ASTRATTO_AGENT_DOORS) != 0;
        const float radius = m ? m->radius : 0.3f;
        // cut corners: the furthest of the next few cells it can walk to in a straight line is the one it heads for
        size_t aim = a.routeAt;
        for (size_t k = a.routeAt + 1; k * 3 < a.route.size() && k <= a.routeAt + 6; k++) {
            const float cx = static_cast<float>(a.route[k * 3]) + 0.5f, cz = static_cast<float>(a.route[k * 3 + 2]) + 0.5f;
            if (a.route[k * 3 + 1] != a.route[aim * 3 + 1]) break;
            if (!Pathfinder::clearBody(*w, a.x, a.y, a.z, cx, cz, doors, radius)) break;
            aim = k;
        }
        // aiming further along the route is progress: the distance to measure is to the new aim from here on
        if (aim > a.routeAt) { a.routeAt = aim; a.progressBest = 1e9f; a.progressTimer = 0; }
        const float cx = static_cast<float>(a.route[a.routeAt * 3]) + 0.5f, cy = static_cast<float>(a.route[a.routeAt * 3 + 1]), cz = static_cast<float>(a.route[a.routeAt * 3 + 2]) + 0.5f;
        float dx = cx - a.x, dz = cz - a.z;
        const float d = std::sqrt(dx * dx + dz * dz);
        const bool last = (a.routeAt + 1) * 3 >= a.route.size();
        // (2.14) a rung waypoint is reached as near across as the climb itself takes hold of the ladder (0.6 m): a
        // climber a little off the ladder's middle (the rungs slow any step across) chased the rung's height up and down
        // for ever, never near enough across to have reached it
        const bool rungs = Pathfinder::climb(*w,fl(a.x),fl(a.y),fl(a.z))
                && (Pathfinder::climb(*w,fl(cx),fl(cy),fl(cz)) || Pathfinder::climb(*w,fl(cx),fl(cy)-1,fl(cz)));
        const bool onRungs = Pathfinder::climb(*w,fl(a.x),fl(a.y),fl(a.z));
        if (d < (rungs ? 0.6f : last ? 0.3f : 0.45f) && std::fabs(cy - a.y) < (onRungs ? .35f : 1.2f)) {
            a.routeAt++;
            a.progressBest = 1e9f; a.progressTimer = 0;
            if (a.routeAt * 3 >= a.route.size()) {
                a.route.clear();a.routeAt=0;
                if(a.partial) {
                    rememberBlock(fl(a.x),fl(a.y+.5f),fl(a.z));
                    a.arrived=false;a.partialStreak++;
                    if(a.partialStreak>=3){a.stuck=true;a.moving=false;astratto_evt_agent ev{};ev.handle=a.self;e.emit(ev,ASTRATTO_EVT_AGENT_STUCK);}
                    else {a.wantPath=true;a.repathTimer=0.4f*static_cast<float>(a.partialStreak);}
                } else {
                    a.moving=false;a.arrived=true;a.partialStreak=0;
                    astratto_evt_agent ev{};ev.handle=a.self;ev.other=a.target;e.emit(ev,ASTRATTO_EVT_AGENT_ARRIVED);
                }
            }
        } else {
            dx /= std::max(d, 1e-4f); dz /= std::max(d, 1e-4f);
            // Vertical steering is explicit; horizontal proximity alone never completes a rung.
            if(m && ((d<.6f && std::abs(cy-a.y)>.2f) || (d<1.6f && cy>a.y-.15f)) && (Pathfinder::climb(*w,fl(a.x),fl(a.y),fl(a.z)) || Pathfinder::climb(*w,fl(a.x),fl(a.y)-1,fl(a.z)))){
                m->climb=true;
                // Clear the landing before releasing the rungs; chasing its exact height oscillates at the lip.
                const bool leaving=cy>a.y-.15f && !Pathfinder::climb(*w,fl(cx),fl(cy),fl(cz));
                m->wishY=leaving || cy>a.y?1.f:-1.f;
            }
            const float slow = last ? std::min(1.0f, d / 0.8f + 0.25f) : 1.0f;
            wantX = dx * a.speed * slow * a.rate; wantZ = dz * a.speed * slow * a.rate;
            shoulders(a, wantX, wantZ);
            // (2.10) round what the game asks walkers to keep clear of, toward the end of the route as well as along it
            if (!avoids_.empty()) { const size_t last3 = a.route.size() >= 3 ? a.route.size() - 3 : 0; steerClear(a, a.route.empty() ? a.destX : static_cast<float>(a.route[last3]) + 0.5f, a.route.empty() ? a.destZ : static_cast<float>(a.route[last3 + 2]) + 0.5f, wantX, wantZ); }
            // a body with weight slows for a sharp turn rather than swinging wide round the cell it has to reach
            if (m) {
                const float vl = std::sqrt(m->vx * m->vx + m->vz * m->vz);
                if (vl > 0.5f) { const float turn = std::max(0.3f, 0.5f + 0.5f * (m->vx * dx + m->vz * dz) / vl); wantX *= turn; wantZ *= turn; }
            }
            bool yielding=false;
            for(size_t k=a.routeAt;k*3<a.route.size() && k<a.routeAt+5;k++){
                const int qx=a.route[k*3],qy=a.route[k*3+1],qz=a.route[k*3+2];
                if(!Pathfinder::choke(*w,qx,qy,qz))continue;
                const float ax=qx+.5f-a.x,az=qz+.5f-a.z,ad=ax*ax+az*az;
                if(ad<.36f || ad>9.f)break;
                for(auto other:order_){const Agent* o=agents_.get(other);if(!o || o->self==a.self || !o->moving || std::abs(o->y-a.y)>1.5f)continue;
                    const float ox=qx+.5f-o->x,oz=qz+.5f-o->z,od=ox*ox+oz*oz;
                    if(od>9.f || ax*ox+az*oz>0)continue;
                    if(od<ad-.05f || (std::abs(od-ad)<.05f && o->self<a.self)){yielding=true;break;}
                }break;
            }
            if(yielding && (a.progressTimer>.5f || a.yieldWait>0) && a.yieldCooldown<=0){a.yieldWait+=dt;if(a.yieldWait<.15f){if(a.yieldTime<=0)a.yields++;a.yieldTime=.25f;wantX=wantZ=0;a.progressTimer=0;break;}a.yieldCooldown=1.5f;}
            a.yieldWait=0;
            a.yaw = std::atan2(-dx, -dz);
            // a ledge on the route that is not a stair is jumped
            // (2.13) a stair tread met from its side (its ramp runs across the way) is hopped onto once walking at it has
            // made no headway for a moment - an agent pressed against a flight's side stood there for good
            // (and any step up the body's own stride would take - a terrace's edge, a kerb - that it has stood against a
            // moment without rising: it hops it)
            const bool sideStep = a.progressTimer > 0.6f && cy - a.y <= 1.05f;
            if (m && cy > a.y + 0.6f && d < 1.4f && m->onGround && (!(a.flags & ASTRATTO_AGENT_EXTERNAL_TRAVERSAL) || cy - a.y <= 1.05f) && (sideStep || !(w->def(fl(cx), fl(cy) - 1, fl(cz)).flags & ASTRATTO_BLOCK_STEP)) && (sideStep || !(cy - a.y <= 1.05f && (w->def(fl(cx), fl(cy) - 1, fl(cz)).flags & ASTRATTO_BLOCK_GROUND)))) jump = std::sqrt(2 * 22.0f * (cy - a.y + 0.35f));
            // progress: if it has not got nearer for a second and a half it is stuck - search again; three times and it gives up
            a.progressTimer += dt;
            // (2.14) on a ladder the rungs are the way: height gained or lost is headway as much as ground covered
            const float prog = d + (m && m->climb ? std::fabs(cy - a.y) : 0.0f);
            if (prog < a.progressBest - 0.1f) { a.progressBest = prog; a.progressTimer = 0; a.fails = 0; }
            if (a.progressTimer > 1.5f) {
                rememberBlock(fl(cx),fl(cy),fl(cz));
                a.progressTimer = 0; a.progressBest = 1e9f;
                if (++a.fails >= 3) {
                    a.stuck = true; a.moving = false; a.route.clear();
                    astratto_evt_agent ev{}; ev.handle = a.self; e.emit(ev, ASTRATTO_EVT_AGENT_STUCK);
                } else a.wantPath = true;
            }
            break;
        }
    }
    // face what it is after when it can see it and is not running from it
    const Policy* p = policies_.get(a.policy);
    if (a.sees && p && a.current >= 0 && p->actions[static_cast<size_t>(a.current)].kind != ASTRATTO_ACT_FLEE && (!a.moving || p->actions[static_cast<size_t>(a.current)].kind == ASTRATTO_ACT_HOLD))
        a.yaw = std::atan2(-(a.targetX - a.x), -(a.targetZ - a.z));
    // (2.14) an agent on a ladder with nowhere to go this frame (its rung reached, the next not yet asked) holds on there
    // rather than sliding back down the rungs it has climbed
    if (m && !m->climb && !m->onGround && w != nullptr && wantX == 0 && wantZ == 0 && (Pathfinder::climb(*w, fl(a.x), fl(a.y), fl(a.z)) || Pathfinder::climb(*w, fl(a.x), fl(a.y) - 1, fl(a.z)))) { m->climb = true; m->wishY = 0; }
    if (m) {
        if (m->crouch) {
            const float speed = std::sqrt(wantX * wantX + wantZ * wantZ);
            if (speed > 1.35f) { wantX *= 1.35f / speed; wantZ *= 1.35f / speed; }
        }
        m->wishX = wantX; m->wishZ = wantZ;
        if (jump > 0) { m->jump = jump; m->jumpLeft = 0.2f; }
    } else if (a.moving && (wantX != 0 || wantZ != 0)) {
        // no body: it moves itself, along the route, at its speed
        a.x += wantX * dt; a.z += wantZ * dt;
        if (!a.route.empty() && a.routeAt * 3 < a.route.size()) a.y += (static_cast<float>(a.route[a.routeAt * 3 + 1]) - a.y) * std::min(1.0f, dt * 8);
    }
}

/*
 * Chris: your two in the shop. Bodies only push apart where the collision boxes meet, and the arms stick out past those, so
 * two people off to the same place rubbed shoulders all the way there. Walking pace only, a fight has its own rules.
 */
void AiService::shoulders(const Agent& a, float& wantX, float& wantZ) const {
    constexpr float ROOM = 1.05f;
    const float sp = std::sqrt(wantX * wantX + wantZ * wantZ);
    if (sp < 0.05f || sp > 2.2f) return;
    const float dx = wantX / sp, dz = wantZ / sp;
    float side = 0, ease = 1;
    for (astratto_handle h : order_) {
        const Agent* o = agents_.get(h);
        if (o == nullptr || o->self == a.self || o->self == a.target || std::fabs(o->y - a.y) > 1.2f) continue;
        const float ox = o->x - a.x, oz = o->z - a.z, d2 = ox * ox + oz * oz;
        if (d2 > ROOM * ROOM) continue;
        const float d = std::sqrt(d2), near = 1 - d / ROOM, ahead = ox * dx + oz * dz, right = -ox * dz + oz * dx;
        // dead level and dead centre there's no side to pick, so the handle picks one
        const float away = std::fabs(right) > 0.05f ? (right > 0 ? -1.0f : 1.0f) : (a.self < o->self ? -1.0f : 1.0f);
        side += away * near * 1.6f;
        if (o->moving && (ahead > 0.12f || (ahead > -0.12f && a.self > o->self))) ease = std::min(ease, 1 - 0.6f * near);
    }
    if (side == 0 && ease >= 1) return;
    side = std::max(-0.9f, std::min(0.9f, side));
    const float nx = dx - dz * side, nz = dz + dx * side, l = std::sqrt(nx * nx + nz * nz);
    wantX = nx / l * sp * ease; wantZ = nz / l * sp * ease;
}

/*
 * (2.10) Steering clear: a walker whose way passes close by an avoid disc bears off to the side away from it - harder the
 * nearer it comes, out of it if it is already inside - and keeps its pace. One going to a place inside the disc (the one
 * who has come for what lies there) is not turned away from it.
 */
void AiService::steerClear(const Agent& a, float goalX, float goalZ, float& wantX, float& wantZ) const {
    const float sp = std::sqrt(wantX * wantX + wantZ * wantZ);
    if (avoids_.empty() || sp < 0.05f) return;
    const float dx = wantX / sp, dz = wantZ / sp;
    float sx = 0, sz = 0;
    for (const Avoid& v : avoids_) {
        if (std::fabs(v.y - a.y) > 1.6f) continue;
        const float ox = v.x - a.x, oz = v.z - a.z, reach = v.radius + 0.9f, d2 = ox * ox + oz * oz;
        if (d2 > reach * reach) continue;
        const float gx = goalX - v.x, gz = goalZ - v.z;
        if (gx * gx + gz * gz < (v.radius + 0.6f) * (v.radius + 0.6f)) continue;
        const float d = std::sqrt(d2), ahead = ox * dx + oz * dz;
        if (ahead < -0.4f && d > v.radius) continue;
        // to the side, away from it; and straight out of it from inside
        float px = -dz, pz = dx;
        if (px * ox + pz * oz > 0) { px = -px; pz = -pz; }
        const float w = 1.0f - d / reach;
        sx += px * w * 1.4f; sz += pz * w * 1.4f;
        if (d < v.radius && d > 1e-3f) { sx -= ox / d * (1 - d / v.radius) * 1.2f; sz -= oz / d * (1 - d / v.radius) * 1.2f; }
    }
    if (sx == 0 && sz == 0) return;
    float nx = dx + sx, nz = dz + sz;
    const float l = std::sqrt(nx * nx + nz * nz);
    if (l < 1e-4f) return;
    wantX = nx / l * sp; wantZ = nz / l * sp;
}

void AiService::step(Engine& e, float dt) {
    if (!avoids_.empty()) { const double t = e.time(); avoids_.erase(std::remove_if(avoids_.begin(), avoids_.end(), [t](const Avoid& v) { return v.until <= t; }), avoids_.end()); }
    if (dt <= 0) { noises_.clear(); return; }
    const VoxelWorld* w = e.active();
    PhysicsService* phys = e.service<PhysicsService>();
    JobPool& pool = e.pool();
    while (finders_.size() < pool.workers()) finders_.emplace_back(new Pathfinder());
    const double now = e.time() + dt;

    order_.clear();
    agents_.each([&](astratto_handle h, const Agent&) { order_.push_back(h); });

    // ---- where everyone is (a body moves its agent)
    for (astratto_handle h : order_) {
        Agent& a = *agents_.get(h);
        if(now>a.forgetBlockedAt)a.blockedCosts.clear();
        if (Mover* m = phys ? phys->mover(a.body) : nullptr) { a.x = m->x; a.y = m->y; a.z = m->z; }
        a.lookValid = false;
        float tp[3];
        if (targetPosition(e, a, tp)) { a.lookX = tp[0]; a.lookY = tp[1]; a.lookZ = tp[2]; a.lookValid = true; }
        else if (a.target == ASTRATTO_NO_HANDLE && !(a.flags & ASTRATTO_AGENT_BLIND)) {
            // no target: the nearest agent of another team (team 0 is nobody's enemy) is the one it looks for
            float best = a.viewRange * a.viewRange;
            agents_.each([&](astratto_handle oh, const Agent& o) {
                if (oh == h || o.team == a.team || o.team == 0 || a.team == 0) return;
                const float dx = o.x - a.x, dz = o.z - a.z, d2 = dx * dx + dz * dz;
                if (d2 < best) { best = d2; a.lookX = o.x; a.lookY = o.y + 0.9f; a.lookZ = o.z; a.lookValid = true; a.target = oh; }
            });
        }
    }

    // ---- eyes: every agent's line to what it is looking for, at once, across the workers
    clear_.assign(order_.size(), 0);
    if (w != nullptr) pool.parallelFor(order_.size(), [&](size_t i, unsigned) {
        const Agent& a = *agents_.get(order_[i]);
        if (!a.lookValid || (a.flags & ASTRATTO_AGENT_BLIND)) return;
        const float ex = a.x, ey = a.y + a.eye, ez = a.z;
        const float dx = a.lookX - ex, dy = a.lookY - ey, dz = a.lookZ - ez, d = std::sqrt(dx * dx + dy * dy + dz * dz);
        if (d > a.viewRange) return;
        if (d > 2.0f) {
            // in front of it: within the field of view of the way it faces (forward is (-sin yaw, -cos yaw))
            const float fx = -std::sin(a.yaw), fz = -std::cos(a.yaw), hl = std::sqrt(dx * dx + dz * dz);
            if (hl > 1e-3f && (fx * dx + fz * dz) / hl < a.viewCos) return;
        }
        clear_[i] = sightClear(*w, ex, ey, ez, a.lookX, a.lookY, a.lookZ, true) ? 1 : 0;
    });
    for (size_t i = 0; i < order_.size(); i++) {
        Agent& a = *agents_.get(order_[i]);
        const bool saw = clear_[i] != 0;
        if (saw) {
            a.targetX = a.lookX; a.targetY = a.lookY; a.targetZ = a.lookZ; a.lastSeen = now;
            if (!a.sees) { a.sees = true; astratto_evt_agent ev{}; ev.handle = a.self; ev.other = a.target; e.emit(ev, ASTRATTO_EVT_AGENT_SEES); }
        } else {
            if (a.sees) { a.sees = false; astratto_evt_agent ev{}; ev.handle = a.self; ev.other = a.target; e.emit(ev, ASTRATTO_EVT_AGENT_LOST); }
            // a provisional target that was never seen is not kept
            if (a.lastSeen < -1e8 && handleKind(a.target) == ASTRATTO_KIND_AGENT && a.lookValid) {
                const Agent* t = agents_.get(a.target);
                if (t && t->team != a.team && t->team != 0) a.target = ASTRATTO_NO_HANDLE;
            }
        }
    }

    // ---- ears
    for (const astratto_cmd_noise& n : noises_) {
        for (astratto_handle h : order_) {
            Agent& a = *agents_.get(h);
            if (n.team != 0 && n.team == a.team) continue;
            const float dx = n.x - a.x, dy = n.y - a.y, dz = n.z - a.z, d = std::sqrt(dx * dx + dy * dy + dz * dz);
            if (d > n.radius || d > a.hearRange) continue;
            a.lastHeard = now; a.heardX = n.x; a.heardY = n.y; a.heardZ = n.z;
            astratto_evt_agent ev{}; ev.handle = h; ev.value = static_cast<int32_t>(n.loudness * 100); ev.extra = static_cast<int32_t>(d * 10);
            e.emit(ev, ASTRATTO_EVT_AGENT_HEARD);
        }
    }
    noises_.clear();

    // ---- minds
    for (astratto_handle h : order_) {
        Agent& a = *agents_.get(h);
        a.actionTime += dt;
        a.thinkTimer -= dt;
        a.pause -= dt;
        const Policy* p = policies_.get(a.policy);
        if (a.thinkTimer <= 0) { a.thinkTimer += p ? p->think : 0.2f; if (a.thinkTimer < 0) a.thinkTimer = 0; decide(e, a); }
        plan(e, a, w);
        // (0.2.3) a changed nav (a door swinging) re-routes those walking, spread over 0.6 s by handle instead of all in
        // the same frame - in a town that was dozens of searches at once, a hitch every time a door moved
        if (w != nullptr && a.moving && a.navSeen != w->navVersion()) {
            a.navSeen=w->navVersion();bool changed=false;
            for(const auto& column:a.navColumns)if(w->navColumnVersion(static_cast<int>(column.first>>16),static_cast<int>(column.first&65535))!=column.second){changed=true;break;}
            if(changed && !a.route.empty()){a.wantPath=true;a.repathTimer=std::max(a.repathTimer,static_cast<float>(static_cast<uint32_t>(a.self)%16u)*0.04f);}
        }
    }

    // ---- routes for those that want one, in parallel
    if (w != nullptr) {
        std::vector<size_t> want;
        for (size_t i = 0; i < order_.size(); i++) { Agent& a = *agents_.get(order_[i]); a.repathTimer -= dt; if (a.wantPath && a.moving && a.repathTimer <= 0) want.push_back(i); }
        const NavTuning& tune = e.tuning();
        pool.parallelFor(want.size(), [&](size_t k, unsigned worker) {
            Agent& a = *agents_.get(order_[want[k]]);
            PathQuery q;
            q.sx = a.x; q.sy = a.y; q.sz = a.z; q.tx = a.destX; q.ty = a.destY; q.tz = a.destZ;
            q.maxExpand = a.searchBudget;
            q.penalties=&a.blockedCosts;
            q.ladders=(a.flags & ASTRATTO_AGENT_NO_LADDERS)==0 && a.facts[15]>=0;
            q.doors = (a.flags & ASTRATTO_AGENT_DOORS) != 0;
            q.goalY = true;
            q.mantle = (a.flags & ASTRATTO_AGENT_MANTLE) != 0;
            q.swims = (a.flags & ASTRATTO_AGENT_SWIMS) != 0;
            uint32_t expansions = 0;
            auto& finder=*finders_[worker];
            if (!finder.path(*w, tune, q, a.route, expansions)) a.route.clear();
            a.partial=finder.partial();a.capped=finder.capped();
            a.searchBudget=a.capped?std::min(48000,a.searchBudget*2):5000;a.repaths++;a.expansions+=expansions;
            if(a.partial)a.partialPaths++;
            if(a.capped)a.capHits++;
            a.navColumns.clear();
            for(size_t point=0;point<a.route.size();point+=3){uint32_t cx=static_cast<uint32_t>(a.route[point]>>4),cz=static_cast<uint32_t>(a.route[point+2]>>4),key=(cx<<16)|cz;
                if(std::none_of(a.navColumns.begin(),a.navColumns.end(),[&](const auto& column){return column.first==key;}))a.navColumns.emplace_back(key,w->navColumnVersion(static_cast<int>(cx),static_cast<int>(cz)));}
            uint32_t cx=static_cast<uint32_t>(std::max(0,fl(a.x))>>4),cz=static_cast<uint32_t>(std::max(0,fl(a.z))>>4);a.navColumns.emplace_back((cx<<16)|cz,w->navColumnVersion(static_cast<int>(cx),static_cast<int>(cz)));
        });
        for (size_t k : want) {
            Agent& a = *agents_.get(order_[k]);
            a.wantPath = false; a.routeAt = 0; a.repathTimer = 0.4f; a.progressBest = 1e9f; a.progressTimer = 0;
            a.navSeen = w->navVersion();
            if (a.route.empty()) {
                const float dx = a.destX - a.x, dz = a.destZ - a.z;
                const bool distant = dx * dx + dz * dz > 0.5f || std::abs(a.destY - a.y) > 1.2f;
                if (distant && ++a.fails >= 3) {
                    a.stuck = true; a.moving = false;
                    astratto_evt_agent ev{}; ev.handle = a.self; e.emit(ev, ASTRATTO_EVT_AGENT_STUCK);
                } else if(distant){a.wantPath=true;a.repathTimer=0.4f;}
            }
        }
        e.counters().path_requests += want.size();
    }

    // ---- bodies follow
    for (astratto_handle h : order_) follow(e, *agents_.get(h), w, dt, phys);
}

bool AiService::snapshot(Engine&, uint32_t kind, std::vector<uint8_t>& out) {
    if (kind != ASTRATTO_SNAPSHOT_AGENTS) return false;
    agents_.each([&](astratto_handle h, const Agent& a) {
        astratto_snap_agent s{};
        s.handle = h; s.target = a.target;
        s.x = a.x; s.y = a.y; s.z = a.z; s.yaw = a.yaw;
        s.tx = a.targetX; s.ty = a.targetY; s.tz = a.targetZ;
        const Policy* p = policies_.get(a.policy);
        s.action = p && a.current >= 0 ? static_cast<int32_t>(p->actions[static_cast<size_t>(a.current)].id) : -1;
        s.sees = a.sees ? 1u : 0u; s.moving = a.moving ? 1u : 0u; s.stuck = a.stuck ? 1u : 0u;
        s.partial=a.partial?1u:0u;s.capped=a.capped?1u:0u;s.repaths=a.repaths;s.expansions=a.expansions;s.partial_paths=a.partialPaths;s.cap_hits=a.capHits;s.yields=a.yields;
        s.route_cells = static_cast<uint32_t>(a.route.size() / 3 - std::min(a.route.size() / 3, a.routeAt));
        appendRecord(out, s, ASTRATTO_SNAP_AGENT);
    });
    return true;
}

}  // namespace astratto
