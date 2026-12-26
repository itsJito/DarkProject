// Astratto Engine - the fall lab: the same falls every time, and what they did in numbers. One fixed list of cases, eight
// starts each, stepped at the solver's own rate. Built from the sources directly, and only out of what every version of
// the body has, so an old engine and a new one can be put through exactly the same thing.
//
//   fall_lab run [--only text] [--csv file] [--set name=value,...]     the table
//   fall_lab dump "case" seed file [--set name=value,...]              every frame's pose, for drawing
//   fall_lab ten                                                       what ten bodies at once cost
//   fall_lab elbow                                                     an elbow past its stop comes back the way it went
//   fall_lab same                                                      each case twice: does it do the same thing?
// Adam: the old audit only ever dropped dead people. Most of what a player sees is somebody alive having a bad day.
#define _CRT_SECURE_NO_WARNINGS
#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <memory>
#include <string>
#include <vector>

#include "physics/ragdoll.h"

using namespace astratto;
using namespace impulsis;
using namespace syd;

namespace {

constexpr int SX = 48, SY = 24, SZ = 48, GROUND = 4;
constexpr float FLOOR = GROUND, H = syd::STEP;
BlockTable table;
VoxelWorld* world = nullptr;

enum Scene { FLAT, WALL, LEDGE, STAIRS, RAMP };
enum After { SHOVED, DROPPED, DEAD, LEG };              // struck and left to cope; told to go down; killed; shot in the leg and staying down
enum Then { NOTHING, LEG_RISING, SHOVE_RISING };        // what happens once he's halfway up again

struct Case { const char* name; Scene scene; float speed, yaw; int at; float dx, dy, dz, J, force; After after; Then then; };

// Blows are the game's own: 30 and 70 a push, 110 knocked over, 165 to 210 thrown, 16 a round through the leg.
// He faces -z, so +z is from the front and puts him on his back.
const Case CASES[] = {
    {"push 30, front", FLAT, 0, 0, rd::NECK, 0, .15f, 1, 30, .6f, SHOVED, NOTHING},
    {"push 30, behind", FLAT, 0, 0, rd::NECK, 0, .15f, -1, 30, .6f, SHOVED, NOTHING},
    {"push 30, side", FLAT, 0, 0, rd::NECK, 1, .15f, 0, 30, .6f, SHOVED, NOTHING},
    {"push 70, front", FLAT, 0, 0, rd::NECK, 0, .15f, 1, 70, 1.2f, SHOVED, NOTHING},
    {"push 70, behind", FLAT, 0, 0, rd::NECK, 0, .15f, -1, 70, 1.2f, SHOVED, NOTHING},
    {"push 70, side", FLAT, 0, 0, rd::NECK, 1, .15f, 0, 70, 1.2f, SHOVED, NOTHING},
    {"push 70, walking", FLAT, 1.4f, 0, rd::NECK, 1, .15f, 0, 70, 1.2f, SHOVED, NOTHING},
    {"knocked over, front", FLAT, 0, 0, rd::NECK, 0, .35f, 1, 110, 44, DROPPED, NOTHING},
    {"knocked over, behind", FLAT, 0, 0, rd::NECK, 0, .35f, -1, 110, 44, DROPPED, NOTHING},
    {"knocked over, side", FLAT, 0, 0, rd::NECK, 1, .35f, 0, 110, 44, DROPPED, NOTHING},
    {"thrown 210", FLAT, 0, 0, rd::NECK, .5f, .35f, .87f, 210, 84, DROPPED, NOTHING},
    {"knocked over, walking", FLAT, 1.4f, 0, rd::NECK, 0, .35f, 1, 110, 44, DROPPED, NOTHING},
    {"knocked over, running", FLAT, 4.5f, 0, rd::NECK, .7f, .35f, -.7f, 110, 44, DROPPED, NOTHING},
    {"shoved into a wall", WALL, 0, 0, rd::NECK, 0, .35f, -1, 140, 56, DROPPED, NOTHING},
    {"knocked down the stairs", STAIRS, 0, 0, rd::NECK, 0, .35f, -1, 110, 44, DROPPED, NOTHING},
    {"backwards down stairs", STAIRS, 0, 3.14159f, rd::NECK, 0, .35f, -1, 110, 44, DROPPED, NOTHING},
    {"knocked over, downhill", RAMP, 0, 0, rd::NECK, 0, .35f, -1, 110, 44, DROPPED, NOTHING},
    {"knocked over, uphill", RAMP, 0, 0, rd::NECK, 0, .35f, 1, 110, 44, DROPPED, NOTHING},
    {"shoved off three metres", LEDGE, 0, 1.5708f, rd::NECK, -1, .35f, 0, 140, 56, DROPPED, NOTHING},
    {"leg shot, hip", FLAT, 0, 0, rd::LH, 0, .12f, 1, 16, 4.8f, LEG, NOTHING},
    {"leg shot, knee", FLAT, 0, 0, rd::RK, 0, .12f, 1, 16, 4.8f, LEG, NOTHING},
    {"leg shot, walking", FLAT, 1.4f, 0, rd::LK, 0, .12f, 1, 16, 4.8f, LEG, NOTHING},
    {"leg shot, running", FLAT, 4.5f, 0, rd::RH, 1, .12f, 0, 16, 4.8f, LEG, NOTHING},
    {"leg shot, stairs", STAIRS, 0, 0, rd::LK, 0, .12f, 1, 16, 4.8f, LEG, NOTHING},
    {"leg shot, slope", RAMP, 0, 0, rd::LK, 0, .12f, 1, 16, 4.8f, LEG, NOTHING},
    {"leg shot, getting up", FLAT, 0, 0, rd::NECK, 0, .35f, 1, 110, 44, DROPPED, LEG_RISING},
    {"knocked over, getting up", FLAT, 0, 0, rd::NECK, 0, .35f, 1, 110, 44, DROPPED, SHOVE_RISING},
    {"killed, head", FLAT, 0, 0, rd::HEAD_P, 0, .1f, 1, 35, 9, DEAD, NOTHING},
    {"killed, chest", FLAT, 0, 0, rd::NECK, 0, .1f, 1, 40, 10, DEAD, NOTHING},
    {"killed, shotgun", FLAT, 0, 0, rd::NECK, 1, .1f, .3f, 240, 60, DEAD, NOTHING},
    {"killed, walking", FLAT, 1.4f, 0, rd::NECK, 0, .1f, 1, 40, 10, DEAD, NOTHING},
    {"killed, running", FLAT, 4.5f, 0, rd::NECK, .7f, .1f, -.7f, 40, 10, DEAD, NOTHING},
    {"killed, by a wall", WALL, 0, 0, rd::NECK, 0, .1f, -1, 140, 35, DEAD, NOTHING},
    {"killed, on stairs", STAIRS, 0, 0, rd::NECK, 0, .1f, -1, 60, 15, DEAD, NOTHING},
    {"killed, on a slope", RAMP, 0, 0, rd::NECK, 0, .1f, 1, 40, 10, DEAD, NOTHING},
    {"killed, off a ledge", LEDGE, 0, 1.5708f, rd::NECK, -1, .1f, 0, 140, 35, DEAD, NOTHING}};

// ---------------------------------------------------------------- what's in the way
struct Solid { V3 c, half; Q q; };
std::vector<Solid> solids;                              // the scenery as the lab knows it, worked out apart from the engine
constexpr float RISE = 0.18f, GO = 0.28f, TOP = 1.8f, NOSE = 20.2f, LEAN = -0.245f;

void makeWorld(Scene scene) {
    astratto_block_def defs[3]{};
    defs[1].flags = ASTRATTO_BLOCK_SOLID | ASTRATTO_BLOCK_OPAQUE;
    table.set(defs, 3);
    delete world; world = new VoxelWorld(&table); solids.clear();
    std::vector<uint8_t> cells(static_cast<size_t>(SX) * SY * SZ, 0);
    for (int x = 0; x < SX; x++) for (int z = 0; z < SZ; z++) for (int y = 0; y < SY; y++) {
        bool solid = y < GROUND;
        if (scene == WALL && z == 19 && y < GROUND + 4) solid = true;
        if (scene == LEDGE && x >= 32 && x < 44 && z >= 10 && z < 40 && y < GROUND + 3) solid = true;
        cells[(static_cast<size_t>(x) * SZ + z) * SY + y] = solid ? 1 : 0;
    }
    world->create(SX, SY, SZ, 1, cells.data(), cells.size(), nullptr, 0);
    if (scene == WALL) solids.push_back({V3(24, FLOOR + 2, 19.5f), V3(24, 2, .5f), Q()});
    if (scene == LEDGE) solids.push_back({V3(38, FLOOR + 1.5f, 25), V3(6, 1.5f, 15), Q()});
    if (scene == RAMP) solids.push_back({V3(20.5f, FLOOR + 1.3f, 20.7f), V3(6, .2f, 5), axisAngle(V3(1, 0, 0), LEAN)});
    if (scene == STAIRS) {
        solids.push_back({V3(20.5f, FLOOR + TOP / 2, NOSE + 2), V3(3, TOP / 2, 2), Q()});
        for (int i = 0; i < 9; i++) { const float top = TOP - RISE * (i + 1); solids.push_back({V3(20.5f, FLOOR + top / 2, NOSE - GO * (i + .5f)), V3(3, top / 2, GO / 2), Q()}); }
    }
}

/** How far a point is from the nearest thing it can't be in. Under nought: it's in it. */
float gapTo(V3 p) {
    float g = p.y - FLOOR;
    for (const Solid& s : solids) {
        const V3 d = rotate(conj(s.q), p - s.c), q(std::fabs(d.x) - s.half.x, std::fabs(d.y) - s.half.y, std::fabs(d.z) - s.half.z);
        const V3 o(std::max(0.0f, q.x), std::max(0.0f, q.y), std::max(0.0f, q.z));
        g = std::min(g, len(o) + std::min(0.0f, std::max(q.x, std::max(q.y, q.z))));
    }
    return g;
}
float gapOf(const Body& b) {
    float g = 1e9f;
    const V3 h = b.shape.half;
    if (b.shape.type == ASTRATTO_SHAPE_BOX) for (int i = 0; i < 8; i++) g = std::min(g, gapTo(b.toWorld(V3(i & 1 ? h.x : -h.x, i & 2 ? h.y : -h.y, i & 4 ? h.z : -h.z))));
    else for (int i = -1; i < 2; i++) g = std::min(g, gapTo(b.toWorld(V3(0, b.shape.halfHeight * static_cast<float>(i), 0))) - b.shape.radius);
    return g;
}

// ---------------------------------------------------------------- the knobs
std::string knobs;
/** One of --set's numbers, or what it is without. */
float knob(const char* name, float normal) {
    const std::string all = "," + knobs, key = "," + std::string(name) + "=";
    const size_t at = all.find(key);
    return at == std::string::npos ? normal : static_cast<float>(std::atof(all.c_str() + at + key.size()));
}

/** One fall. Times count from the blow, -1 is never. */
struct Row {
    float first = -1, hand = -1, hip = -1, trunk = -1, head = -1, hipV = 0, headV = 0, slide = 0, dug = 0, over = 0, apart = 0, gain = 0, rebound = 0;
    float settled = -1, asleep = -1, twitch = 0, hips = 0, up = -1, cost = 0, costTop = 0, worst = 0;
    int firstPart = -1, overJoint = -1, steps = 0; bool fell = false, standing = false, finite = true, struck = true; uint64_t sum = 1469598103934665603ull;
};

float energy(const Ragdoll& r) {
    float e = 0;
    for (int p = 0; p < PARTS; p++) {
        const Body& b = r.body(p); const V3 w = transpose(b.R) * b.w, i = b.invInertiaLocal;
        e += .5f * b.mass * len2(b.v) + b.mass * r.gravity * b.p.y;
        e += .5f * (w.x * w.x / std::max(1e-9f, i.x) + w.y * w.y / std::max(1e-9f, i.y) + w.z * w.z / std::max(1e-9f, i.z));
    }
    return e;
}

/** The way the game hands somebody over: a drawn pose, soles a centimetre up, nothing weighed yet. Walking and running it's
 *  a stride, one leg out in front and the back knee bent. */
void handOver(Ragdoll& r, SydneyCharacter& sy, const Case& c, int seed) {
    const float n = static_cast<float>(seed), x = c.scene == LEDGE ? 32.4f : 20.5f, z = c.scene == LEDGE ? 25.5f : c.scene == WALL ? 20.6f : c.scene == STAIRS ? NOSE + .25f : 20.5f;
    r.gravity = 22; r.standAt(x + n * .0131f, FLOOR, z + n * .017f, c.yaw + (n - 3.5f) * .05f);
    V3 pt[rd::N]; for (int i = 0; i < rd::N; i++) pt[i] = r.pointWorld(i);
    const V3 f = r.body(TORSO).R * V3(0, 0, -1);
    if (c.speed <= 0) { pt[rd::LK] += f * .05f; pt[rd::RK] += f * .09f; }
    else {
        const float reach = (c.speed > 3 ? .34f : .22f) * (seed & 1 ? 1.0f : -1.0f), sink = c.speed > 3 ? .1f : .05f;
        for (int i = 0; i < rd::N; i++) if (i != rd::LA && i != rd::RA) pt[i].y -= sink;
        for (int side = 0; side < 2; side++) {
            const int hip = side ? rd::RH : rd::LH, ank = side ? rd::RA : rd::LA, knee = side ? rd::RK : rd::LK;
            const float go = side ? -reach : reach;
            pt[ank] += f * go + V3(0, go < 0 ? .1f : 0.0f, 0);
            const V3 d = pt[ank] - pt[hip], along = norm(d), ahead = norm(f - along * dot(f, along)); const float l = std::min(.67f, len(d));
            pt[knee] = pt[hip] + along * (l / 2) + ahead * std::sqrt(std::max(0.0f, .3375f * .3375f - l * l / 4));
        }
    }
    float raw[rd::N * 3]; for (int i = 0; i < rd::N; i++) { raw[i * 3] = pt[i].x; raw[i * 3 + 1] = pt[i].y; raw[i * 3 + 2] = pt[i].z; }
    r.fromPose(raw, f.x * c.speed, 0, f.z * c.speed);
    // stood on whatever's there, a centimetre up: out of it first, then down onto it
    // Adam: the ramp's a slab with air under it. Started underneath, his feet were "clear" and his chest was in concrete: he left at 20 m/s in pieces
    if (c.scene == RAMP) r.shift(0, 3.2f, 0);
    auto low = [&]() { return std::min(gapOf(r.body(L_FOOT)), gapOf(r.body(R_FOOT))); };
    for (int k = 0; k < 4000 && low() < .01f; k++) r.shift(0, .002f, 0);
    for (int k = 0; k < 4000 && low() > .012f; k++) r.shift(0, -.002f, 0);
    r.unbury(world); sy.primed = false;
}

Row fall(const Case& c, int seed, FILE* dump = nullptr) {
    makeWorld(c.scene);
    Ragdoll r(1); SydneyConfig cfg = SydneyConfig::human();
    cfg.deathFade = knob("fade", cfg.deathFade); cfg.yieldTime = knob("yield", cfg.yieldTime); cfg.fallStrength = knob("fallStrength", cfg.fallStrength);
    cfg.brace = knob("brace", cfg.brace); cfg.downStrength = knob("downStrength", cfg.downStrength);
    SydneyCharacter sy(&r, cfg);
    sy.traits.strength = sy.traits.agility = sy.traits.toughness = sy.traits.endurance = knob("traits", .95f);
    for (int p = 0; p < PARTS; p++) { r.body(p).friction *= knob("friction", 1); r.body(p).angDamp *= knob("damping", 1); }
    for (int j = 0; j < JOINTS; j++) {
        impulsis::Joint* t = r.space.joint(r.jointHandle[j]); const float k = knob("limits", 1);
        if (t->type != ASTRATTO_JOINT_HINGE) t->lo *= k; else if (t->lo < -1) t->lo *= k; else t->hi *= k;
    }
    if (c.scene == STAIRS || c.scene == RAMP) for (size_t i = 0; i < solids.size(); i++) {
        Body b; b.handle = 900 + i; b.flags = ASTRATTO_RIGID_STATIC; b.shape.half = solids[i].half; b.p = solids[i].c; b.q = solids[i].q; r.space.add(b);
    }
    handOver(r, sy, c, seed);

    Row o; const V3 way = norm(V3(c.dx, c.dy, c.dz)); sy.hit(c.at, way.x, way.y, way.z, c.J, c.force);
    if (c.after == DEAD) sy.die();
    if (c.after == DROPPED) sy.collapse();
    bool stay = c.after == LEG, again = false, risen = false, was[PARTS] = {};
    float t0 = 0, still = 0, low = 1e30f, hipLow = 1e9f, sum = 0, four = 0; V3 hipAt; std::vector<float> cost;
    const int all = static_cast<int>((c.after == SHOVED ? 5.0f : c.then != NOTHING ? 12.0f : 9.0f) / H + .5f);
    for (int k = 0; k < all; k++) {
        if (stay && k % 4 == 0) { sy.stayDown = true; if (sy.state < 2) sy.collapse(); }                 // told every frame, like the game does
        V3 before[PARTS]; for (int p = 0; p < PARTS; p++) before[p] = r.body(p).v;
        const auto from = std::chrono::steady_clock::now(); r.update(world, H); r.impacts.clear();
        four += std::chrono::duration<float, std::milli>(std::chrono::steady_clock::now() - from).count();
        if (k % 4 == 3) { cost.push_back(four); sum += four; four = 0; }
        if (dump && k % 4 == 3) {
            std::fprintf(dump, "%.4f %d", static_cast<float>(k + 1) * H, static_cast<int>(sy.state));
            for (int i = 0; i < rd::N; i++) { const V3 q = r.pointWorld(i); std::fprintf(dump, " %.4f %.4f %.4f", q.x, q.y, q.z); }
            std::fprintf(dump, "\n");
        }
        // halfway up: here it comes, and the clock starts over
        if (c.then != NOTHING && !again) {
            t0 = static_cast<float>(k + 1) * H;
            if (sy.state == SydneyCharacter::GETUP && r.body(PELVIS).p.y - FLOOR > .4f) {
                again = true;
                if (c.then == LEG_RISING) { sy.hit(rd::LK, 0, .12f, 1, 16, 4.8f); stay = true; } else { sy.hit(rd::NECK, 0, .33f, .94f, 110, 44); sy.collapse(); }
                continue;
            }
        }
        const bool counting = c.then == NOTHING || again; const float now = static_cast<float>(k + 1) * H - t0;

        for (int j = 0; j < JOINTS; j++) {
            const impulsis::Joint* t = r.space.joint(r.jointHandle[j]); const Body& A = r.space.body(t->a); const Body& B = r.space.body(t->b);
            o.apart = std::max(o.apart, len(A.toWorld(t->localA) - B.toWorld(t->localB)));
            const V3 ax = A.R * t->axisA; float past;
            if (t->type == ASTRATTO_JOINT_HINGE) {
                const V3 pa = A.R * t->perpA, b0 = B.R * t->perpB, pb = norm(b0 - ax * dot(b0, ax));
                float a = std::atan2(dot(cross(pa, pb), ax), dot(pa, pb)); const float mid = .5f * (t->lo + t->hi);
                if (a > mid + 3.14159265f) a -= 6.2831853f; else if (a < mid - 3.14159265f) a += 6.2831853f;
                past = std::max(a - t->hi, t->lo - a);
            } else past = std::acos(std::max(-1.0f, std::min(1.0f, dot(ax, B.R * t->axisB)))) - t->lo;     // the swing only, not the twist
            if (past > o.over) { o.over = past; o.overJoint = j; }
        }
        // what touches, when, and how hard it came down
        bool touch[PARTS]; float fast = 0;
        for (int p = 0; p < PARTS; p++) {
            const float g = gapOf(r.body(p)), v = len(r.body(p).v);
            o.dug = std::max(o.dug, -g); touch[p] = g < .006f; fast = std::max(fast, v);
            o.finite = o.finite && std::isfinite(g) && std::isfinite(v);
        }
        if (!o.finite) break;
        if (counting) {
            const bool hadHip = o.hip >= 0, hadHead = o.head >= 0;
            auto first = [&](float& at, bool is) { if (at < 0 && is) at = now; };
            if (o.first < 0) for (int p = 0; p < PARTS; p++) if (touch[p] && !was[p] && p != L_FOOT && p != R_FOOT) { o.first = now; o.firstPart = p; break; }
            first(o.hand, touch[L_FORE] || touch[R_FORE]); first(o.hip, touch[PELVIS]); first(o.trunk, touch[TORSO]); first(o.head, touch[HEAD]);
            if (!hadHip && o.hip >= 0) { o.hipV = -before[PELVIS].y; hipAt = r.body(PELVIS).p; }
            if (!hadHead && o.head >= 0) o.headV = -before[HEAD].y;
            const bool down = sy.state == SydneyCharacter::FALL || sy.state == SydneyCharacter::DOWN || sy.state == SydneyCharacter::DEAD;
            if (down) o.fell = true; else if (o.fell) risen = true;
            if (o.hip >= 0 && !risen) {
                V3 d = r.body(PELVIS).p - hipAt; d.y = 0; o.slide = std::max(o.slide, len(d));
                hipLow = std::min(hipLow, r.body(PELVIS).p.y);
                if (now < o.hip + .6f && c.scene != STAIRS && c.scene != LEDGE && c.scene != RAMP) o.rebound = std::max(o.rebound, r.body(PELVIS).p.y - hipLow);
            }
            if (o.fell && o.up < 0 && sy.state == SydneyCharacter::STAND) o.up = now;
            still = o.hip >= 0 && fast < .1f ? still + H : 0; if (o.settled < 0 && still > .3f) o.settled = now - .3f;
            if (o.asleep < 0 && r.settled) o.asleep = now;
            if (k > all - 480 && (stay || c.after == DEAD)) o.twitch = std::max(o.twitch, fast);
        }
        std::copy(touch, touch + PARTS, was);
        // nobody pushing and no muscle working: whatever it gains came from nowhere
        if (r.driver == nullptr) { const float e = energy(r); if (low < 1e29f) o.gain = std::max(o.gain, e - low); low = std::min(low, e); } else low = 1e30f;
    }
    o.struck = c.then == NOTHING || again;
    o.steps = std::max(o.steps, sy.steps); o.standing = sy.state == SydneyCharacter::STAND; o.hips = gapOf(r.body(PELVIS));
    std::sort(cost.begin(), cost.end());
    if (!cost.empty()) { o.cost = sum / static_cast<float>(cost.size()); o.costTop = cost[cost.size() * 99 / 100]; o.worst = cost.back(); }
    for (int p = 0; p < PARTS; p++) for (float v : {r.body(p).p.x, r.body(p).p.y, r.body(p).p.z}) { uint32_t b; std::memcpy(&b, &v, 4); o.sum = (o.sum ^ b) * 1099511628211ull; }
    return o;
}

const char* PART_NAME[] = {"hips", "trunk", "head", "l.arm", "l.hand", "r.arm", "r.hand", "l.thigh", "l.shin", "l.foot", "r.thigh", "r.shin", "r.foot"};
const char* JOINT_NAME[] = {"spine", "neck", "l.shoulder", "l.elbow", "r.shoulder", "r.elbow", "l.hip", "l.knee", "l.ankle", "r.hip", "r.knee", "r.ankle"};
constexpr int SEEDS = 8;

float mean(const std::vector<Row>& v, float Row::*m, bool only = false) { float s = 0; int n = 0; for (const Row& r : v) if (!only || r.*m >= 0) { s += r.*m; n++; } return n ? s / static_cast<float>(n) : -1; }
float most(const std::vector<Row>& v, float Row::*m) { float s = -1; for (const Row& r : v) s = std::max(s, r.*m); return s; }
std::string num(float x, int d) { char b[32]; if (x < 0) return "-"; std::snprintf(b, sizeof b, "%.*f", d, x); return b; }

}  // namespace

int main(int argc, char** argv) {
    int mine = 0, of = 1;                                // --share 1/4: every fourth start, so four of these can split a run
    const std::string what = argc > 1 ? argv[1] : "run"; std::string only; FILE* csv = nullptr;
    for (int i = 2; i + 1 < argc; i++) {
        if (!std::strcmp(argv[i], "--set")) knobs = argv[i + 1];
        if (!std::strcmp(argv[i], "--share")) std::sscanf(argv[i + 1], "%d/%d", &mine, &of);
        if (!std::strcmp(argv[i], "--only")) only = argv[i + 1];
        if (!std::strcmp(argv[i], "--csv")) csv = std::fopen(argv[i + 1], "w");
    }
    if (what == "dump" && argc > 4) {
        for (const Case& c : CASES) if (!std::strcmp(c.name, argv[2])) { FILE* f = std::fopen(argv[4], "w"); if (!f) return 1; std::fprintf(f, "rate %d\n", static_cast<int>(1 / H + .5f)); fall(c, std::atoi(argv[3]), f); std::fclose(f); return 0; }
        std::printf("no case called %s\n", argv[2]); return 1;
    }
    if (what == "ten") {                                // what ten dead men at once cost, a sixtieth of a second at a time. ms: all, falling, lying, the worst one
        std::vector<float> all; float down = 0, lie = 0; int nd = 0, nl = 0, awake = 0; long steps = 0, driven = 0; double spent = 0, led = 0; const Case* c = nullptr; for (const Case& k : CASES) if (!std::strcmp(k.name, "killed, chest")) c = &k;
        for (int round = 0; round < 6; round++) {
            makeWorld(FLAT); std::vector<std::unique_ptr<Ragdoll>> r; std::vector<std::unique_ptr<SydneyCharacter>> s;
            for (int i = 0; i < 10; i++) { r.push_back(std::make_unique<Ragdoll>(1)); s.push_back(std::make_unique<SydneyCharacter>(r.back().get(), SydneyConfig::human())); handOver(*r[i], *s[i], *c, i); s[i]->hit(c->at, 0, .1f, 1, c->J, c->force); s[i]->die(); }
            for (int k = 0; k < 180; k++) {
                const auto from = std::chrono::steady_clock::now();
                int n = 0; bool lead = false; for (auto& b : r) { lead = lead || b->driver != nullptr; for (int q = 0; q < 4; q++) { n += b->update(world, H); b->impacts.clear(); } }
                const float ms = std::chrono::duration<float, std::milli>(std::chrono::steady_clock::now() - from).count(); all.push_back(ms); steps += n; spent += ms; if (lead) { driven += n; led += ms; }
                if (k < 40) { down += ms; nd++; } else { lie += ms; nl++; }
            }
            for (auto& b : r) awake += !b->settled;
        }
        std::sort(all.begin(), all.end()); float sum = 0; for (float v : all) sum += v;
        std::printf("ten bodies: average %.3f ms, falling %.3f, lying %.3f, 99%% under %.3f, worst %.3f; still moving after 3 s: %d of 60\n", sum / static_cast<float>(all.size()), down / static_cast<float>(nd), lie / static_cast<float>(nl), all[all.size() * 99 / 100], all.back(), awake);
        std::printf("a step of one body: %.4f ms with SYDNEY still on it (%ld steps), %.4f ms without (%ld)\n", led / std::max(1L, driven), driven, (spent - led) / std::max(1L, steps - driven), steps - driven);
        return 0;
    }
    if (what == "elbow") {
        int bad = 0;
        for (float deg : {145.0f, 160.0f, 179.0f, 181.0f, 200.0f, 216.0f, -5.0f, -30.0f}) {
            solids.clear(); Ragdoll r(1); Space s; s.setRate(H, syd::ITERATIONS);
            const Body u = r.body(L_UPPER), f = r.body(L_FORE); impulsis::Joint t = *r.space.joint(r.jointHandle[L_ELBOW]);
            t.localA = u.toWorld(t.localA); t.axisA = u.R * t.axisA; t.a = 0; t.b = 1; const V3 at = t.localA, ax = t.axisA; s.add(u); s.add(f); s.addJoint(t);
            Body& g = s.body(1); const V3 arm = g.toLocal(at); g.q = qnorm(axisAngle(ax, deg / 57.29578f) * g.q); g.R = toM3(g.q); g.p = at - g.R * arm; g.wake();
            float gone = 0; impulsis::Joint* e = s.joint(t.handle);
            for (int k = 0; k < 480; k++) { s.tick(nullptr, 0); gone += e->speed * H; }
            const bool back = (deg > 70) == (gone < 0) && std::fabs(gone) > .01f; bad += !back;
            std::printf("elbow at %.0f: turned %+.0f deg, ends at %.0f, %s\n", deg, gone * 57.29578f, e->angle * 57.29578f, back ? "the way it came" : "THROUGH THE ARM");
        }
        return bad;
    }
    if (what == "same") {
        int bad = 0, n = 0; for (const Case& c : CASES) { n++; if (fall(c, 3).sum != fall(c, 3).sum) { bad++; std::printf("  %s: not the same twice\n", c.name); } }
        std::printf("same: %d of %d cases end in exactly the same place twice\n", n - bad, n); return bad;
    }
    if (csv) std::fprintf(csv, "case,seed,first,part,hand,hip,trunk,head,hipV,headV,slide,dug,over,joint,apart,gain,rebound,settled,asleep,twitch,hipGap,up,steps,fell,standing,ms,ms99,msWorst\n");
    std::printf("| case | fell | stands at the end | steps | first down s | lands first | hand s | hips s | head s | hips m/s | head m/s | slide m, mean / max | rebound cm | dug mm | over the stop | apart mm | gain J | still after s, mean / max | never still | twitch m/s | hips up | up again s | ms, mean / 99th |\n");
    std::printf("|"); for (int i = 0; i < 23; i++) std::printf("---|"); std::printf("\n");
    int cases = 0, bad = 0;
    for (const Case& c : CASES) {
        if (!only.empty() && !std::strstr(c.name, only.c_str())) continue;
        cases++; std::vector<Row> v; int fell = 0, stood = 0, never = 0, prop = 0, steps = 0, part[PARTS] = {}, mostPart = 0, overJ = 0; float over = 0;
        const bool lies = c.after == DEAD || c.after == LEG || c.then == LEG_RISING;
        for (int seed = mine; seed < SEEDS; seed += of) {
            const Row r = fall(c, seed); v.push_back(r);
            fell += r.fell; stood += r.standing; steps += r.steps;
            if (lies && r.settled < 0) never++;
            if (lies && r.hips > .05f) prop++;
            if (r.firstPart >= 0) part[r.firstPart]++;
            if (r.over > over) { over = r.over; overJ = std::max(0, r.overJoint); }
            if (!r.finite) { bad++; std::printf("BROKEN: %s, start %d, a number that isn't one\n", c.name, seed); }
            if (!r.struck) { bad++; std::printf("EMPTY: %s, start %d, never got halfway up, so nothing hit him\n", c.name, seed); }
            if (csv) std::fprintf(csv, "\"%s\",%d,%.3f,%s,%.3f,%.3f,%.3f,%.3f,%.2f,%.2f,%.3f,%.4f,%.1f,%s,%.4f,%.1f,%.3f,%.2f,%.2f,%.3f,%.3f,%.2f,%d,%d,%d,%.4f,%.4f,%.4f\n", c.name, seed, r.first, r.firstPart < 0 ? "-" : PART_NAME[r.firstPart],
                                  r.hand, r.hip, r.trunk, r.head, r.hipV, r.headV, r.slide, r.dug, r.over * 57.3f, r.overJoint < 0 ? "-" : JOINT_NAME[r.overJoint], r.apart, r.gain, r.rebound, r.settled, r.asleep, r.twitch, r.hips, r.up, r.steps, r.fell, r.standing, r.cost, r.costTop, r.worst);
        }
        for (int p = 1; p < PARTS; p++) if (part[p] > part[mostPart]) mostPart = p;
        const std::string cells[] = {c.name, std::to_string(fell), std::to_string(stood), num(static_cast<float>(steps) / SEEDS, 1), num(mean(v, &Row::first, true), 2), part[mostPart] ? std::string(PART_NAME[mostPart]) + " " + std::to_string(part[mostPart]) : "-",
            num(mean(v, &Row::hand, true), 2), num(mean(v, &Row::hip, true), 2), num(mean(v, &Row::head, true), 2), num(most(v, &Row::hipV), 1), num(most(v, &Row::headV), 1), num(mean(v, &Row::slide), 2) + " / " + num(most(v, &Row::slide), 2),
            num(most(v, &Row::rebound) * 100, 1), num(most(v, &Row::dug) * 1000, 0), num(over * 57.3f, 0) + " " + JOINT_NAME[overJ], num(most(v, &Row::apart) * 1000, 0), num(most(v, &Row::gain), 0), num(mean(v, &Row::settled, true), 1) + " / " + num(most(v, &Row::settled), 1),
            lies ? std::to_string(never) : "", lies ? num(most(v, &Row::twitch), 2) : "", lies ? std::to_string(prop) : "", num(mean(v, &Row::up, true), 1), num(mean(v, &Row::cost), 3) + " / " + num(most(v, &Row::costTop), 3)};
        std::printf("|"); for (const std::string& s : cells) std::printf(" %s |", s.c_str()); std::printf("\n"); std::fflush(stdout);
    }
    if (csv) std::fclose(csv);
    if (cases == 0) { std::printf("FAIL: no case has \"%s\" in it\n", only.c_str()); return 1; }
    return bad ? 1 : 0;
}
