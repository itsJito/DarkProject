// Astratto Engine - the Sydney lab: Sydney's body and nervous system run on their own in a small world of stone, through
// the scenarios its behaviour is tuned against, with the numbers that say how it went and (with --dump) every frame's
// pose for a contact sheet. Built from the sources directly (not through the C interface), for development.
//
//   astratto_sydney_lab stand|push|die|drop|getup|ledge|walk|sweep [--dump file] [--dir x z] [--impulse n] [--at point]
#define _CRT_SECURE_NO_WARNINGS
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>
#include <algorithm>

#include "physics/ragdoll.h"

using namespace astratto;
using namespace impulsis;
using namespace syd;

namespace {

const int SX = 48, SY = 24, SZ = 48, FLOOR = 4;
BlockTable table;
VoxelWorld* world = nullptr;
FILE* dump = nullptr;
float frameT = 0;
const char* STATES[] = {"STAND", "STEP", "FALL", "DOWN", "GETUP", "DEAD"};

float setting(const char* key,float fallback,float low,float high) {
    const char* raw=std::getenv(key);
    if (!raw) return fallback;
    const float value=static_cast<float>(std::atof(raw));
    return std::isfinite(value) ? std::min(high,std::max(low,value)) : fallback;
}

void makeWorld(const std::string& scene) {
    astratto_block_def defs[3]{};
    defs[1].flags = ASTRATTO_BLOCK_SOLID | ASTRATTO_BLOCK_OPAQUE;
    table.set(defs, 3);
    world = new VoxelWorld(&table);
    std::vector<uint8_t> cells(static_cast<size_t>(SX) * SY * SZ, 0);
    for (int x = 0; x < SX; x++) for (int z = 0; z < SZ; z++) for (int y = 0; y < SY; y++) {
        bool solid = y < FLOOR;
        if(scene=="wall" && z==19 && y<FLOOR+4) solid=true;
        if(scene=="stairs" && z>=18 && y<FLOOR+std::min(3,z-17)) solid=true;
        // a platform 3 m high, its edge at x = 32 (for ledges and drops)
        if (x >= 32 && x < 44 && z >= 10 && z < 40 && y < FLOOR + 3) solid = true;
        cells[(static_cast<size_t>(x) * SZ + z) * SY + y] = solid ? 1 : 0;
    }
    world->create(SX, SY, SZ, 1, cells.data(), cells.size(), nullptr, 0);
}

/** LAB_CFG="name=value,name=value": the profile's numbers overridden, for tuning runs. */
void tune(SydneyConfig& c) {
    const char* e = std::getenv("LAB_CFG");
    if (!e) return;
    struct F { const char* n; float* p; } fields[] = {
        {"yieldTime", &c.yieldTime}, {"brace", &c.brace}, {"fallStrength", &c.fallStrength}, {"deathFade", &c.deathFade},
        {"stepTime", &c.stepTime}, {"strength", &c.strength}, {"stepReach", &c.stepReach}, {"stepLift", &c.stepLift}, {"stepOvershoot", &c.stepOvershoot}, {"stepThreshold", &c.stepThreshold},
        {"stepWidth", &c.stepWidth}, {"shiftTime", &c.shiftTime}, {"balanceGain", &c.balanceGain}, {"stanceGain", &c.stanceGain}, {"stanceHip", &c.stanceHip},
        {"standPosture", &c.standPosture}, {"lostReach", &c.lostReach}, {"fallTilt", &c.fallTilt}, {"landBrake", &c.landBrake}, {"hipStrategy", &c.hipStrategy}, {"pelvisGain", &c.pelvisGain}, {"rootMode", &c.rootMode}, {"spineStiff", &c.spineStiff}, {"hipRollKeep", &c.hipRollKeep}, {"rollTwist", &c.rollTwist},
        {"freqSpine", &c.freq[0]}, {"freqHip", &c.freq[1]}, {"freqKnee", &c.freq[2]}, {"zetaHip", &c.zeta[1]}, {"zetaSpine", &c.zeta[0]}};
    std::string all = e;
    size_t at = 0;
    while (at < all.size()) {
        size_t end = all.find(',', at);
        if (end == std::string::npos) end = all.size();
        const std::string kv = all.substr(at, end - at);
        const size_t eq = kv.find('=');
        if (eq != std::string::npos) {
            const std::string name = kv.substr(0, eq);
            const float v = static_cast<float>(std::atof(kv.c_str() + eq + 1));
            if (name == "maxSteps") c.maxSteps = static_cast<int>(v);
            for (const F& f : fields) if (name == f.n) *f.p = v;
        }
        at = end + 1;
    }
}

// what one body costs a frame (LAB_COST=1)
double costSum = 0; long costN = 0; std::vector<float> costTop;
struct Sim {
    Ragdoll body{1.0f};
    SydneyCharacter* sy = nullptr;
    int lastState = -1, landSide = 0;
    float lastPhase = -1;
    V3 landTo;
    float t = 0;
    Sim(float x, float y, float z, float yaw, bool active) {
        body.gravity = 22.0f;
        body.standAt(x, y, z, yaw);
        const float friction=setting("LAB_FRICTION",1,.05f,2);
        const float damping=setting("LAB_DAMPING",1,.05f,5);
        for(int i=0;i<PARTS;++i) {
            body.body(i).friction*=friction;
            body.body(i).angDamp*=damping;
        }
        for(int i:{L_KNEE,R_KNEE})
            body.space.joint(body.jointHandle[i])->lo=-setting("LAB_KNEE",2.4f,1.2f,2.65f);
        if (active) {
            SydneyConfig c = SydneyConfig::human(); tune(c); sy = new SydneyCharacter(&body, c);
            // LAB_TRAITS="strength,agility,toughness,endurance": a weaker or stronger body (a new player is about 0.76)
            // LAB_HANDED=mm: started like the game does it, out of a drawn pose with the knees a little bent, the soles that far up and the right one 6 mm more.
            if (const char* ha = std::getenv("LAB_HANDED")) {
                float pt[rd::N * 3]; for (int i = 0; i < rd::N; i++) { const V3 q = body.pointWorld(i); pt[i * 3] = q.x; pt[i * 3 + 1] = q.y; pt[i * 3 + 2] = q.z; }
                const V3 f = body.body(TORSO).R * V3(0, 0, -1);
                for (int k : {rd::LK, rd::RK}) { pt[k * 3] += f.x * 0.05f; pt[k * 3 + 2] += f.z * 0.05f; }
                pt[rd::RK * 3] += f.x * 0.04f; pt[rd::RK * 3 + 2] += f.z * 0.04f;
                body.fromPose(pt, 0, 0, 0);
                auto sole = [&](int p) { const auto& b = body.body(p); return b.p.y - b.shape.half.y; };
                body.shift(0, FLOOR + static_cast<float>(std::atof(ha)) * 0.001f - std::min(sole(L_FOOT), sole(R_FOOT)), 0);
                body.unbury(world);
                sy->primed = false;
            }
            if (const char* tr = std::getenv("LAB_TRAITS")) std::sscanf(tr, "%f,%f,%f,%f", &sy->traits.strength, &sy->traits.agility, &sy->traits.toughness, &sy->traits.endurance);
        }
    }
    ~Sim() { delete sy; }
    void frame(float dt) {
        const auto from = std::chrono::steady_clock::now();
        body.update(world, dt);
        const double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - from).count();
        costSum += ms; costN++; costTop.push_back(static_cast<float>(ms));
        t += dt;
        if (sy && std::getenv("LAB_LAND") && lastPhase >= 0 && (sy->swingSide() < 0 || sy->stepPhase() < lastPhase)) {
            const int f = landSide;
            const V3 fp = body.body(f == 0 ? L_FOOT : R_FOOT).p;
            std::printf("    landed %s foot at (%.3f %.3f), aimed (%.3f %.3f), capture now (%.3f %.3f), com (%.3f %.3f) tilt %.0f\n", f == 0 ? "left" : "right", fp.x, fp.z, landTo.x, landTo.z,
                        sy->s.capture.x, sy->s.capture.z, sy->s.com.x, sy->s.com.z, sy->s.tilt * 57.3f);
        }
        if (sy && sy->swingSide() >= 0) { landSide = sy->swingSide(); landTo = sy->stepTarget(); lastPhase = sy->stepPhase(); } else lastPhase = -1;
        if (sy && sy->state != lastState) {
            if (!std::getenv("LAB_QUIET")) std::printf("    %6.2fs  %s%s  (h %.2f, tilt %.0f, capture %+.3f, feet %d, steps %d)\n", t, STATES[sy->state], sy->outcome == SydneyCharacter::RECOVERED ? " [recovered]" : "",
                        sy->s.height, sy->s.tilt * 57.3f, sy->s.captureOut, sy->s.feet, sy->steps);
            lastState = sy->state;
        }
        if (std::getenv("LAB_TRACE") && sy && t < std::atof(std::getenv("LAB_TRACE"))) {
            const SydneySenses& q = sy->s;
            std::printf("  t %.3f com (%.3f %.3f %.3f) v (%+.2f %+.2f %+.2f) cop (%.3f %.3f) want (%.3f %.3f) sup L %.0f R %.0f  K %.2f %.2f\n", t, q.com.x, q.com.y, q.com.z, q.comV.x, q.comV.y, q.comV.z,
                        q.cop.x, q.cop.z, sy->copWanted.x, sy->copWanted.z, q.support[0], q.support[1], sy->lqrGain(0), sy->lqrGain(1));
            std::printf("           knee L want %+.0f got %+.0f  R want %+.0f got %+.0f | hip L x %+.0f/%+.0f  ankle L %+.0f/%+.0f  spine x %+.0f/%+.0f\n",
                        sy->wantTorque[L_KNEE][0], sy->gotTorque[L_KNEE][0], sy->wantTorque[R_KNEE][0], sy->gotTorque[R_KNEE][0], sy->wantTorque[L_HIP][0], sy->gotTorque[L_HIP][0],
                        sy->wantTorque[L_ANKLE][0], sy->gotTorque[L_ANKLE][0], sy->wantTorque[SPINE][0], sy->gotTorque[SPINE][0]);
        }
        if (std::getenv("LAB_GETUP") && sy && sy->state == 4 && ((int)(t * 60) % 6) == 0)
            std::printf("  t %.2f phase %d fwd.y %+.2f up (%+.2f %+.2f %+.2f) h %.2f supine %d prone %d hips L(%+.2f %+.2f %+.2f) spine (%+.2f %+.2f %+.2f)\n", t, sy->getUpPhase(), sy->s.fwd.y, sy->s.up.x, sy->s.up.y, sy->s.up.z, sy->s.height, sy->s.supine, sy->s.prone,
                        sy->jointAngles(L_HIP).x, sy->jointAngles(L_HIP).y, sy->jointAngles(L_HIP).z, sy->jointAngles(SPINE).x, sy->jointAngles(SPINE).y, sy->jointAngles(SPINE).z);
        if (std::getenv("LAB_LEAN") && sy && t > (float)std::atof(std::getenv("LAB_LEAN"))) {
            const V3 tu = body.body(TORSO).R.col(1), pu = body.body(PELVIS).R.col(1);
            std::printf("  t %.2f %-5s torso up (%+.2f %+.2f) pelvis up (%+.2f %+.2f) | spine z %+5.0f/%+5.0f x %+5.0f/%+5.0f | hipL x %+5.0f/%+5.0f hipR x %+5.0f/%+5.0f | sup %4.0f %4.0f\n", t, STATES[sy->state],
                        tu.x, tu.z, pu.x, pu.z, sy->wantTorque[SPINE][2], sy->gotTorque[SPINE][2], sy->wantTorque[SPINE][0], sy->gotTorque[SPINE][0],
                        sy->wantTorque[L_HIP][0], sy->gotTorque[L_HIP][0], sy->wantTorque[R_HIP][0], sy->gotTorque[R_HIP][0], sy->s.support[0], sy->s.support[1]);
        }
        if (std::getenv("LAB_REACH") && sy && sy->state == 2) {
            const V3 sh = body.jointPoint(L_SHOULDER);
            std::printf("  t %.2f com (%.2f %.2f %.2f) v.y %+.2f shoulder (%.2f %.2f) hands sent L %d (%.2f %.2f %.2f) R %d grips %d%d\n", t, sy->s.com.x, sy->s.com.y, sy->s.com.z, sy->s.comV.y,
                        sh.x, sh.y, sy->reaching[0], sy->reachAt[0].x, sy->reachAt[0].y, sy->reachAt[0].z, sy->reaching[1], sy->gripping(0), sy->gripping(1));
        }
        if (std::getenv("LAB_FD") && sy) {
            static float last[12];
            for (int j = 0; j < 12; j++) {
                const float a = sy->jointAngles(j).x, w = -sy->muscle[j][0][0].v / sy->muscle[j][0][0].k;
                if (j == L_KNEE || j == L_ELBOW || j == L_ANKLE) std::printf("  t %.3f joint %d angle %+.3f  d/dt %+.2f  measured %+.2f\n", t, j, a, (a - last[j]) * 60, w);
                last[j] = a;
            }
        }
        if (std::getenv("LAB_OMEGA") && sy) {
            std::printf("  t %.3f knee w L %+.2f R %+.2f  hip w L %+.2f R %+.2f  ankle L %+.2f  spine %+.2f  elbow L %+.2f\n", t, -sy->muscle[L_KNEE][0][0].v / sy->muscle[L_KNEE][0][0].k,
                        -sy->muscle[R_KNEE][0][0].v / sy->muscle[R_KNEE][0][0].k, -sy->muscle[L_HIP][0][0].v / sy->muscle[L_HIP][0][0].k, -sy->muscle[R_HIP][0][0].v / sy->muscle[R_HIP][0][0].k,
                        -sy->muscle[L_ANKLE][0][0].v / sy->muscle[L_ANKLE][0][0].k, -sy->muscle[SPINE][0][0].v / sy->muscle[SPINE][0][0].k, -sy->muscle[L_ELBOW][0][0].v / sy->muscle[L_ELBOW][0][0].k);
        }
        if (std::getenv("LAB_ANGLES") && sy && sy->state == 1) {
            const int sw = sy->swingSide() < 0 ? 0 : sy->swingSide();
            const int hp = sw == 0 ? L_HIP : R_HIP, kn = sw == 0 ? L_KNEE : R_KNEE;
            const V3 a = sy->jointAngles(hp), ta = sy->targetAngles(hp), b = sy->jointAngles(kn), tb = sy->targetAngles(kn);
            std::printf("  t %.3f k %.2f swing hip x %+.2f (want %+.2f, gain %.1f) z %+.2f (%+.2f) knee %+.2f (want %+.2f) | torque hip %+5.0f/%+5.0f knee %+5.0f/%+5.0f\n", t, sy->stepPhase(),
                        a.x, ta.x, sy->servoGain(hp), a.z, ta.z, b.x, tb.x, sy->wantTorque[hp][0], sy->gotTorque[hp][0], sy->wantTorque[kn][0], sy->gotTorque[kn][0]);
            const Muscle& ke = sy->muscle[kn][0][0];
            const Muscle& kf = sy->muscle[kn][0][1];
            std::printf("           knee ext a %.2f u %.2f l %.2f fl %.2f fv %.2f pas %+.0f | flex a %.2f u %.2f l %.2f fl %.2f fv %.2f pas %+.0f\n", ke.a, ke.u, ke.l, ke.fl, ke.fv, ke.passive(), kf.a, kf.u, kf.l, kf.fl, kf.fv, kf.passive());
        }
        if (std::getenv("LAB_KNEE") && sy && sy->state == 1) {
            std::printf("  t %.3f knees L want %+5.0f got %+5.0f len %.2f sup %4.0f | R want %+5.0f got %+5.0f len %.2f sup %4.0f | hips L %+5.0f/%+5.0f R %+5.0f/%+5.0f\n", t,
                        sy->wantTorque[L_KNEE][0], sy->gotTorque[L_KNEE][0], sy->muscle[L_KNEE][0][0].l, sy->s.support[0],
                        sy->wantTorque[R_KNEE][0], sy->gotTorque[R_KNEE][0], sy->muscle[R_KNEE][0][0].l, sy->s.support[1],
                        sy->wantTorque[L_HIP][0], sy->gotTorque[L_HIP][0], sy->wantTorque[R_HIP][0], sy->gotTorque[R_HIP][0]);
        }
        if (std::getenv("LAB_STEP") && sy && sy->swingSide() >= 0) {
            const int sw = sy->swingSide();
            const Body& f = body.body(sw == 0 ? L_FOOT : R_FOOT);
            const V3 to = sy->stepTarget();
            std::printf("  t %.3f k %.2f swing %d foot (%.3f %.3f %.3f) to (%.3f %.3f) capture (%.3f %.3f) com (%.3f %.3f) tilt %.0f sup %.0f/%.0f\n", t, sy->stepPhase(), sw, f.p.x, f.p.y, f.p.z, to.x, to.z,
                        sy->s.capture.x, sy->s.capture.z, sy->s.com.x, sy->s.com.z, sy->s.tilt * 57.3f, sy->s.support[0], sy->s.support[1]);
        }
        if (dump) {
            std::fprintf(dump, "%.4f %d %d", t, sy ? sy->state : 5, sy ? sy->activity : 0);
            for (int i = 0; i < rd::N; i++) std::fprintf(dump, " %.4f %.4f %.4f", body.x[i], body.y[i], body.z[i]);
            std::fprintf(dump, "\n");
        }
        body.impacts.clear();
    }
    void run(float seconds, float dt = 1.0f / 60) { for (float k = 0; k < seconds; k += dt) frame(dt); }
    float headY() const { return body.y[rd::HEAD_P]; }
};

void report(const char* what, Sim& s) {
    const SydneyCharacter* y = s.sy;
    std::printf("  %-34s state %-5s outcome %d  head %.2f m  com h %.2f  tilt %4.0f  capture %+.3f  feet %d  steps %d falls %d  effort %.2f%s\n", what,
                y ? STATES[y->state] : "-", y ? y->outcome : 0, s.headY() - FLOOR, y ? y->s.height : 0, y ? y->s.tilt * 57.3f : 0, y ? y->s.captureOut : 0, y ? y->s.feet : 0,
                y ? y->steps : 0, y ? y->falls : 0, y ? y->effort : 0, y && y->invalid ? "  INVALID" : "");
}

int pointByName(const char* n) {
    if (!std::strcmp(n, "neck")) return rd::NECK;
    if (!std::strcmp(n, "head")) return rd::HEAD_P;
    if (!std::strcmp(n, "pelvis")) return rd::PELVIS;
    if (!std::strcmp(n, "shoulder")) return rd::RS;
    if (!std::strcmp(n, "knee")) return rd::LK;
    return atoi(n);
}

}  // namespace

/** What a falling body must never do, measured every frame: joints past their stops or pulled apart, parts in the wall,
 *  parts through each other, energy out of nowhere, twitching where it lies. */
struct Audit {
    float over = 0, stretch = 0, dug = 0, through = 0, gain = 0, jitter = 0, settledAt = -1, start = 0, slack = 0;
    int lateN = 0; V3 late0[PARTS], lateLast[PARTS]; float path[PARTS] = {}, top[PARTS] = {};
    int slackN = 0; bool finite = true; float low = 1e30f, last = -1e30f;
    static float segDist(V3 p1, V3 q1, V3 p2, V3 q2) {
        const V3 d1 = q1 - p1, d2 = q2 - p2, r = p1 - p2;
        const float a = std::max(1e-9f, len2(d1)), e = std::max(1e-9f, len2(d2)), f = dot(d2, r), c = dot(d1, r), b = dot(d1, d2), den = a * e - b * b;
        float s = den > 1e-9f ? std::min(1.0f, std::max(0.0f, (b * f - c * e) / den)) : 0.0f, t = (b * s + f) / e;
        if (t < 0) { t = 0; s = std::min(1.0f, std::max(0.0f, -c / a)); } else if (t > 1) { t = 1; s = std::min(1.0f, std::max(0.0f, (b - c) / a)); }
        return len((p1 + d1 * s) - (p2 + d2 * t));
    }
    static void bone(const Body& b, V3& p, V3& q, float& r) {
        const bool box = b.shape.type == ASTRATTO_SHAPE_BOX;
        r = box ? std::min(b.shape.half.x, std::min(b.shape.half.y, b.shape.half.z)) : b.shape.radius;
        V3 h(0, box ? 0.0f : b.shape.halfHeight, 0);
        if (box) { if (b.shape.half.z > b.shape.half.y && b.shape.half.z > b.shape.half.x) h = V3(0, 0, b.shape.half.z - r); else if (b.shape.half.y >= b.shape.half.x) h = V3(0, b.shape.half.y - r, 0); else h = V3(b.shape.half.x - r, 0, 0); }
        p = b.toWorld(h); q = b.toWorld(-h);
    }
    static float energy(const Ragdoll& r) {
        float e = 0;
        for (int p = 0; p < PARTS; p++) { const Body& b = r.body(p); const V3 w = transpose(b.R) * b.w; e += 0.5f * b.mass * len2(b.v) + b.mass * r.gravity * b.p.y;
            e += 0.5f * (w.x * w.x / std::max(1e-9f, b.invInertiaLocal.x) + w.y * w.y / std::max(1e-9f, b.invInertiaLocal.y) + w.z * w.z / std::max(1e-9f, b.invInertiaLocal.z)); }
        return e;
    }
    void look(Sim& s) {
        Ragdoll& r = s.body;
        for (int j = 0; j < JOINTS; j++) {
            impulsis::Joint* jt = r.space.joint(r.jointHandle[j]);
            const Body& A = r.space.body(jt->a); const Body& B = r.space.body(jt->b);
            stretch = std::max(stretch, len(A.toWorld(jt->localA) - B.toWorld(jt->localB)));
            const V3 axA = A.R * jt->axisA;
            if (jt->type == ASTRATTO_JOINT_HINGE) {
                const V3 pa = A.R * jt->perpA, pb0 = B.R * jt->perpB, pb = norm(pb0 - axA * dot(pb0, axA));
                float ang = std::atan2(dot(cross(pa, pb), axA), dot(pa, pb));
                const float mid = 0.5f * (jt->lo + jt->hi);
                if (ang > mid + 3.14159265f) ang -= 6.2831853f; else if (ang < mid - 3.14159265f) ang += 6.2831853f;
                if (std::max(ang - jt->hi, jt->lo - ang) > 0.105f && std::getenv("LAB_WHY")) std::printf("      t %.2f joint %d past by %.0f\n", s.t - start, j, std::max(ang - jt->hi, jt->lo - ang) * 57.3f);
                over = std::max(over, std::max(ang - jt->hi, jt->lo - ang));
            } else { if (std::acos(std::max(-1.0f, std::min(1.0f, dot(axA, B.R * jt->axisB)))) - jt->lo > 0.105f && std::getenv("LAB_WHY")) std::printf("      t %.2f joint %d cone past, drive %d\n", s.t - start, j, r.driver != nullptr);
                over = std::max(over, std::acos(std::max(-1.0f, std::min(1.0f, dot(axA, B.R * jt->axisB)))) - jt->lo); }
        }
        for (int a = 0; a < PARTS; a++) {
            V3 p, q; float ra; bone(r.body(a), p, q, ra);
            for (V3 e : {p, q}) {
                const int x = static_cast<int>(std::floor(e.x)), y = static_cast<int>(std::floor(e.y)), z = static_cast<int>(std::floor(e.z));
                if (world->solid(x, y, z)) {
                    float d = 1e9f;
                    if (!world->solid(x, y + 1, z)) d = std::min(d, y + 1 - e.y);
                    if (!world->solid(x - 1, y, z)) d = std::min(d, e.x - x);
                    if (!world->solid(x + 1, y, z)) d = std::min(d, x + 1 - e.x);
                    if (!world->solid(x, y, z - 1)) d = std::min(d, e.z - z);
                    if (!world->solid(x, y, z + 1)) d = std::min(d, z + 1 - e.z);
                    dug = std::max(dug, ra + std::min(d, 1.0f));
                } else if (world->solid(x, y - 1, z)) dug = std::max(dug, ra - (e.y - y));
            }
            for (int b = a + 1; b < PARTS; b++) {
                bool joined = false;
                for (int j = 0; j < JOINTS; j++) if ((Ragdoll::jointParent(j) == a && Ragdoll::jointChild(j) == b) || (Ragdoll::jointParent(j) == b && Ragdoll::jointChild(j) == a)) joined = true;
                if (joined) continue;
                V3 u, v; float rb; bone(r.body(b), u, v, rb);
                through = std::max(through, ra + rb - segDist(p, q, u, v));
            }
        }
        const float e = energy(r);
        finite = finite && std::isfinite(e);
        if (std::getenv("LAB_GAIN") && r.driver == nullptr && last > -1e29f && e - last > 20) {
            std::printf("      t %.2f +%.0f J, com h %.2f v %.1f:", s.t - start, e - last, r.com().y - FLOOR, len(r.comVelocity()));
            for (int p = 0; p < PARTS; p++) std::printf(" %.1f/%.0f", len(r.body(p).v), len(r.body(p).w));
            for (int j = 0; j < JOINTS; j++) { const impulsis::Joint* q = r.space.joint(r.jointHandle[j]); if (q->Psoft[0] + q->Psoft[1] > 0.05f || q->limitState || std::fabs(q->Pswing) > 0.01f) std::printf(" [%d soft %.2f %.2f lim %.2f sw %.2f]", j, q->Psoft[0], q->Psoft[1], q->Plimit, q->Pswing); }
            std::printf("\n");
        }
        last = r.driver == nullptr ? e : -1e30f;
        if (r.driver == nullptr) { gain = std::max(gain, e - low); low = std::min(low, e); }
        float mv = 0; for (int p = 0; p < PARTS; p++) mv = std::max(mv, len(r.body(p).v));
        if (!r.settled && r.quiet > 0.3f) jitter = std::max(jitter, mv);
        // past four seconds, what's still at it: gone somewhere (a slide) or going nowhere fast (a twitch)?
        if (!r.settled && s.t - start > 4) for (int p = 0; p < PARTS; p++) {
            const V3 at = r.body(p).p;
            if (lateN == 0) late0[p] = at; else path[p] += len(at - lateLast[p]);
            lateLast[p] = at; top[p] = std::max(top[p], len(r.body(p).v));
        }
        if (!r.settled && s.t - start > 4) lateN++;
        if (r.settled && settledAt < 0) settledAt = s.t - start;
    }
    void run(Sim& s, float seconds) { start = s.t; for (float k = 0; k < seconds && settledAt < 0; k += 1.0f / 60) { s.frame(1.0f / 60); look(s); } }
};
/** One limb on its own, thrown spinning about its worst axis, no gravity, nothing near it. If this gains, the joints aren't to blame. */
void spin() {
    Sim s(20.5f, 0, 20.5f, 0, true);
    impulsis::Space free; free.setRate(1.0f / 240, 14);
    Body b = s.body.body(L_THIGH);
    b.p = V3(20, 60, 20); b.v = V3(); b.linDamp = b.angDamp = 0; b.gravityScale = 0;
    b.w = V3(3, 25, 3); b.flags |= ASTRATTO_RIGID_NO_SLEEP;
    const int i = free.add(b);
    auto e = [&]() { const Body& q = free.body(i); const V3 w = transpose(q.R) * q.w; return 0.5f * (w.x * w.x / q.invInertiaLocal.x + w.y * w.y / q.invInertiaLocal.y + w.z * w.z / q.invInertiaLocal.z); };
    const float e0 = e(); float hi = e0, lo = e0;
    for (int k = 0; k < 2400; k++) { free.tick(nullptr, 0); hi = std::max(hi, e()); lo = std::min(lo, e()); }
    std::printf("  free limb, 25 rad/s, ten seconds: %.3f J at the start, %.3f to %.3f after\n", e0, lo, hi);
}

int audit() {
    struct Case { const char* name; const char* scene; float x, y, z; int at; float dx, dz, J, speed, spin; };
    const Case cases[] = {
        {"shot in the head", "", 20.5f, 0, 20.5f, rd::HEAD_P, 0, 1, 35, 0, 0}, {"shot in the chest", "", 20.5f, 0, 20.5f, rd::NECK, 0, 1, 90, 0, 0},
        {"shotgun, close", "", 20.5f, 0, 20.5f, rd::NECK, 1, 0.3f, 240, 0, 0}, {"shot in the knee", "", 20.5f, 0, 20.5f, rd::LK, 0, 1, 60, 0, 0},
        {"running, dropped", "", 20.5f, 0, 20.5f, rd::NECK, 0, -1, 60, 4.5f, 0}, {"into a wall", "wall", 20.5f, 0, 20.6f, rd::NECK, 0, -1, 200, 0, 0},
        {"down the stairs", "stairs", 20.5f, 3, 21.2f, rd::NECK, 0, -1, 90, 0, 0}, {"off a ledge", "ledge", 32.4f, 3, 25.5f, rd::NECK, -1, 0, 140, 0, 0},
        {"fell eight metres", "", 20.5f, 8, 20.5f, rd::PELVIS, 0.4f, 0.2f, 40, 0, 5}, {"blown up", "", 20.5f, 0.3f, 20.5f, rd::PELVIS, 0.7f, 0.7f, 420, 0, 9}};
    Audit worst; int n = 0, bad = 0, leaky = 0, good = 0;
    std::printf("  %-20s %8s %8s %8s %8s %8s %8s %8s\n", "case", "over deg", "apart mm", "dug mm", "thru mm", "gain J", "twitch", "settled");
    for (const Case& c : cases) {
        Audit m; costSum = 0; costN = 0; costTop.clear();
        for (int seed = 0; seed < (std::getenv("LAB_SEEDS") ? std::atoi(std::getenv("LAB_SEEDS")) : 4); seed++) {
            makeWorld(c.scene);
            Sim s(c.x + seed * 0.0131f, FLOOR + c.y, c.z + seed * 0.017f, seed * 0.2f, true);
            if (c.y < 3.5f && c.spin == 0) s.run(0.6f);
            if (c.speed > 0) s.body.kickAll(0, 0, -c.speed);
            if (c.spin > 0) for (int p = 0; p < PARTS; p++) { s.body.body(p).w += V3(c.spin * 0.3f, 0, c.spin * 0.2f); s.body.body(p).v.y += c.J > 200 ? 6.0f : 0.0f; }
            const float l = std::hypot(c.dx, c.dz);
            s.sy->hit(c.at, c.dx / l, 0.1f, c.dz / l, c.J, c.J * 0.25f); s.sy->die();
            Audit a; a.run(s, 15);
            if (std::getenv("LAB_WHY") && (a.settledAt < 0 || a.settledAt > 5)) {
                int busy = 0; for (int p = 1; p < PARTS; p++) if (a.path[p] > a.path[busy]) busy = p;
                std::printf("    LATE %s seed %d, still at %.1f s: part %d moved %.3f m along its path after 4 s but only %.3f m from where it was, top %.2f m/s; trunk went %.3f m\n",
                        c.name, seed, a.settledAt, busy, a.path[busy], len(a.lateLast[busy] - a.late0[busy]), a.top[busy], len(a.lateLast[TORSO] - a.late0[TORSO]));
            }
            if (std::getenv("LAB_WHY") && a.settledAt < 0) {
                std::printf("    %s seed %d: driver %d state %d tilt %.0f quiet %.2f age %.1f |", c.name, seed, s.body.driver != nullptr, s.sy->state, s.sy->s.tilt * 57.3f, s.body.quiet, s.body.age);
                for (int p = 0; p < PARTS; p++) std::printf(" %.2f/%.1f", len(s.body.body(p).v), len(s.body.body(p).w));
                std::printf("  com h %.2f\n", s.body.com().y - FLOOR);
            }
            m.over = std::max(m.over, a.over); m.stretch = std::max(m.stretch, a.stretch); m.dug = std::max(m.dug, a.dug); m.through = std::max(m.through, a.through);
            m.gain = std::max(m.gain, a.gain); m.jitter = std::max(m.jitter, a.jitter); m.settledAt = std::max(m.settledAt, a.settledAt < 0 ? 99.0f : a.settledAt); m.finite = m.finite && a.finite;
        }
        // nobody's pushing and no muscle's working: the most it may gain is what a centimetre of being eased up out of the
        // floor is worth (78 kg x 22 x 0.01 = 17 J). anything more came from nowhere
        const bool kept = m.gain <= 17.2f; if (!kept) leaky++;
        const bool ok = m.finite && m.over < 0.105f && m.stretch < 0.03f && m.dug < 0.05f && m.through < 0.05f && m.settledAt < 6;
        std::printf("  %-20s %8.1f %8.1f %8.1f %8.1f %8.1f %8.2f %8.2f%s\n", c.name, m.over * 57.3f, m.stretch * 1000, m.dug * 1000, m.through * 1000, m.gain, m.jitter, m.settledAt, ok ? "" : "  <-- bad");
        if (ok && !kept) std::printf("  %-20s          gained energy\n", c.name);
        if (std::getenv("LAB_COST") && costN > 0) {
            std::sort(costTop.begin(), costTop.end());
            std::printf("  %-20s          one body, ms a frame: mean %.3f, 99th %.3f, worst %.3f\n", c.name, costSum / costN, costTop[costTop.size() * 99 / 100], costTop.back());
        }
        n++; if (!ok) bad++; if (ok && kept) good++;
    }
    std::printf("  audit: %d of %d clean leaving energy out of it, %d of %d with it (%d gained energy)\n", n - bad, n, good, n, leaky);
    return good < n ? 1 : 0;
}

int main(int argc, char** argv) {
    const char* what = argc > 1 ? argv[1] : "stand";
    float dirX = 1, dirZ = 0, impulse = 120, extra = 0;
    int at = rd::NECK;
    for (int i = 2; i < argc; i++) {
        if (!std::strcmp(argv[i], "--dump") && i + 1 < argc) dump = std::fopen(argv[++i], "w");
        else if (!std::strcmp(argv[i], "--dir") && i + 2 < argc) { dirX = static_cast<float>(atof(argv[++i])); dirZ = static_cast<float>(atof(argv[++i])); }
        else if (!std::strcmp(argv[i], "--impulse") && i + 1 < argc) impulse = static_cast<float>(atof(argv[++i]));
        else if (!std::strcmp(argv[i], "--at") && i + 1 < argc) at = pointByName(argv[++i]);
        else if (!std::strcmp(argv[i], "--extra") && i + 1 < argc) extra = static_cast<float>(atof(argv[++i]));
    }
    const std::string w = what;
    makeWorld(w);
    if (w == "sever") {
        // alive and standing, then a limb's gone that instant. is he down, does anything invisible hold him up, does he stay in one piece?
        struct L { const char* n; uint32_t bits; } limbs[] = {{"left leg", 4}, {"right leg", 8}, {"left shin", 1024}, {"right foot", 8192}, {"left arm", 1}, {"right forearm", 512}, {"head", 16}};
        for (const L& l : limbs) for (int dead = 0; dead < 2; dead++) {
            Sim s(20.5f, FLOOR, 20.5f, 0, true); s.run(0.6f);
            s.sy->setBody(l.bits); if (dead || l.bits == 16) s.sy->die();
            float downAt = -1, worst = 0, fast = 0;
            for (int k = 0; k < 480; k++) {
                s.frame(1.0f / 60);
                bool bad = false;
                for (int p = 0; p < PARTS; p++) if (!std::isfinite(len2(s.body.body(p).v)) || len2(s.body.body(p).v) > 2500) { bad = true; std::printf("  %s: part %d went mental at frame %d (%.1f m/s, mass %.3f)\n", l.n, p, k, len(s.body.body(p).v), s.body.body(p).mass); }
                std::fflush(stdout);
                if (bad) break;
                if (downAt < 0 && s.body.body(PELVIS).p.y - FLOOR < 0.4f) downAt = (k + 1) / 60.0f;
                for (int j = 0; j < JOINTS; j++) { impulsis::Joint* jt = s.body.space.joint(s.body.jointHandle[j]); worst = std::max(worst, len(s.body.space.body(jt->a).toWorld(jt->localA) - s.body.space.body(jt->b).toWorld(jt->localB))); }
                if (k > 240) for (int p = 0; p < PARTS; p++) if (!((s.body.lost >> p) & 1u)) fast = std::max(fast, len(s.body.body(p).v));
            }
            std::printf("  %-13s %s: hips down %.2f s, weighs %.1f kg, joints apart %.1f mm at most, fastest after 4 s %.2f m/s, state %d, head %.2f m up\n", l.n, dead || l.bits == 16 ? "dead " : "alive", downAt, s.body.totalMass, worst * 1000, fast, s.sy->state, s.body.y[rd::HEAD_P] - FLOOR);
        }
        return 0;
    }
    if (w == "handover") {
        // Jon: somebody standing still, handed over, nothing touching him. He's got no business moving
        {
            Sim s(20.5f, FLOOR, 20.5f, 0, true); std::printf("  soles start %+.1f and %+.1f mm off the road\n", (s.body.body(L_FOOT).p.y - s.body.body(L_FOOT).shape.half.y - FLOOR) * 1000, (s.body.body(R_FOOT).p.y - s.body.body(R_FOOT).shape.half.y - FLOOR) * 1000);
            const V3 hip0 = s.body.body(PELVIS).p, head0 = s.body.pointWorld(rd::HEAD_P);
            float drop = 0, slid = 0, nod = 0;
            float worst = 0, hard = 0;
            for (int k = 0; k < 48; k++) {
                s.frame(1.0f / 240); const V3 d = s.body.body(PELVIS).p - hip0; drop = std::min(drop, d.y); slid = std::max(slid, std::sqrt(d.x * d.x + d.z * d.z)); nod = std::max(nod, len(s.body.pointWorld(rd::HEAD_P) - head0));
                const auto& q = s.sy->s;
                worst = std::min(worst, s.body.comVelocity().y); hard = std::max(hard, (q.support[0] + q.support[1]) / q.weight);
                if (std::getenv("LAB_EACH") && (k < 8 || k % 8 == 7)) std::printf("    %.3f s: hips %+.1f mm, falling %+.2f m/s, load %.0f + %.0f of %.0f N, feet %d, knees turning %.2f %.2f\n", (k + 1) / 240.0f, d.y * 1000, s.body.comVelocity().y, q.support[0], q.support[1], q.weight, q.feet, len(s.body.body(L_SHIN).w - s.body.body(L_THIGH).w), len(s.body.body(R_SHIN).w - s.body.body(R_THIGH).w));
            }
            std::printf("  => hips dropped %.1f mm, slid %.1f mm, head moved %.1f mm in 0.2 s, fastest down %.2f m/s, landed %.1f times his weight  %s\n", -drop * 1000, slid * 1000, nod * 1000, -worst, hard, std::max(std::max(-drop, slid), nod) < 0.01f ? "fine" : "WRONG");
        }
        return 0;
    }
    if (w == "mark") {
        // one leg shot, every solver step from lift to landing, all in cm along the way he faced when he was hit, from where the good foot stood. Is the mark steering the foot?
        for (int handed = 0; handed < 2; handed++) {
            Sim s(20.5f, FLOOR, 20.5f, 0, true); if (!handed) s.run(0.6f);
            V3 f = s.body.body(PELVIS).R * V3(0, 0, -1); f.y = 0; f = f / std::max(1e-4f, len(f));
            const V3 from = s.body.body(R_FOOT).p; auto cm = [&](V3 p) { return dot(p - from, f) * 100; };
            s.sy->stayDown = true; s.sy->hit(rd::LH, 0, 0.12f, 1, 16, 4.8f);
            std::printf("  %s, good foot is the right one\n", handed ? "shot at the handover" : "had stood for 0.6 s");
            for (int k = 0; k < 150; k++) {
                if (k % 4 == 0 && s.sy->state < 2) s.sy->collapse();
                s.frame(1.0f / 240);
                if (s.sy->state != SydneyCharacter::STEP && s.sy->state != SydneyCharacter::STAND) { std::printf("    %.3f s: down he goes\n", (k + 1) / 240.0f); break; }
                const V3 x = s.body.com(), v = s.body.comVelocity(), c = x + v * std::sqrt(std::max(0.05f, x.y - FLOOR) / s.body.gravity), foot = s.body.body(R_FOOT).p;
                std::printf("    %.3f s %s swing %2d phase %.2f: mark %+6.1f, foot %+6.1f (%4.1f up, load %4.0f), c %+6.1f, weight %+6.1f, hip %+6.1f, hurt foot %+6.1f\n", (k + 1) / 240.0f, s.sy->state == SydneyCharacter::STEP ? "STEP " : "stand", s.sy->swingSide(), s.sy->stepPhase(), cm(s.sy->stepTarget()), cm(foot), (foot.y - from.y) * 100, s.sy->s.support[1], cm(c), cm(x), cm(s.body.jointPoint(R_HIP)), cm(s.body.body(L_FOOT).p));
            }
        }
        return 0;
    }
    if (w == "leg") {
        int nn = 0, nStep = 0, nFace = 0, nBad = 0, nEarly = 0; float tLo = 99, tHi = 0, tSum = 0, kSum = 0, aLo = 999, aHi = -999, aSum = 0, satSum[4] = {0, 0, 0, 0};
        // shot through one thigh from in front: which way over, how long it takes, what gets there first
        // where it lands: hip, mid thigh (the game sends hip or knee, whichever is nearer that day), just above the knee
        for (int live = std::getenv("LAB_LIVE") ? 1 : 0; live < 2; live++) for (int side = 0; side < 2; side++) for (int seed = 0; seed < 8; seed++) {
            const int low = seed >= 4 ? 1 : 0; const char* spot = seed < 2 ? "hip" : seed < 6 ? "mid thigh" : "above the knee";
            Sim s(20.5f + seed * 0.0131f, FLOOR, 20.5f, 0, true); if (seed % 4 < 2) s.run(0.6f + (seed % 4) * 0.13f);      // the other two are shot the moment they are handed over, like in the game
            const V3 up0 = s.body.body(PELVIS).p;
            if (live) s.sy->hit((side == 0 ? rd::LH : rd::RH) + low, 0, 0.12f, 1, 16, 4.8f);
            else { s.sy->die(); s.sy->hit((side == 0 ? rd::LH : rd::RH) + low, 0, 0, 1, 14, 0); }
            float handAt = -1, downAt = -1, heelWent = 0, kneeWent = 0, hands[2] = {0, 0}, lean = 0; int watched = 0; V3 heelWas, kneeWas;
            float up[2] = {0, 0}, upWorst[2] = {0, 0}, same = 0, sameWorst = 0, high[2] = {0, 0}; V3 pose[6];
            const int goodAnkle = side == 0 ? R_ANKLE : L_ANKLE; const V3 foot0 = s.body.jointPoint(goodAnkle);
            float sits[4] = {0, 0, 0, 0}, ahead = 0, cAhead = 0, comAhead = 0, fastest = 0, fastAt = -1, bent[7] = {0, 0, 0, 0, 0, 0, 0}; float sat = 0, lift = 0, liftAt = -1, landAt = -1, went = 0, apart = 0;
            auto bend = [&](int hip, int knee, int ankle) { const V3 a = s.body.jointPoint(hip) - s.body.jointPoint(knee), b = s.body.jointPoint(ankle) - s.body.jointPoint(knee); return std::acos(std::max(-1.0f, std::min(1.0f, dot(a, b) / std::max(1e-5f, len(a) * len(b))))); };
            for (int k = 0; k < 480; k++) {
                if (live) { s.sy->stayDown = true; if (s.sy->state < 2) s.sy->collapse(); }      // the way the game does it: told again every frame, a frame late
                s.frame(1.0f / 60); const float now = (k + 1) / 60.0f;
                if (live && std::getenv("LAB_FIRST") && low == 0 && side == 0 && (seed == 0 || seed == 2) && (k == 0 || k == 3 || k == 6 || k == 12)) {
                    // standing a while against only just handed over: what's different before anything's happened
                    const auto& q = s.sy->s; std::printf("    %s %.3f s: weight moving %+.2f %+.2f %+.2f, hips %.3f up, tilt %.1f, load %.0f %.0f of %.0f, feet %d, balance %+.2f\n      turning:", seed == 0 ? "stood  " : "handed ", now, q.comV.x, q.comV.y, q.comV.z, s.body.body(PELVIS).p.y - FLOOR, q.tilt * 57.3f, q.support[0], q.support[1], q.weight, q.feet, q.captureOut);
                    for (int i = 0; i < PARTS; i++) std::printf(" %.1f", len(s.body.body(i).w)); std::printf("\n");
                }
                if (handAt < 0 && s.body.body(side == 0 ? L_FORE : R_FORE).p.y - FLOOR < 0.22f) handAt = now;
                if (downAt < 0 && s.body.body(TORSO).p.y - FLOOR < 0.3f) downAt = now;
                if (live && downAt < 0 && s.body.body(PELVIS).p.y - FLOOR > 0.45f) {
                    // a step's a foot that leaves the road and comes down somewhere else, whatever the state's called
                    const V3 foot = s.body.jointPoint(goodAnkle); const float y = foot.y - foot0.y;
                    if (liftAt < 0 && y > 0.03f) liftAt = now;
                    if (liftAt >= 0 && landAt < 0 && y < 0.015f && now > liftAt + 0.05f) { landAt = now; V3 d = foot - foot0; d.y = 0; went = len(d);
                        // c = x + v * sqrt(h / g), worked out here and not taken from him. All of it measured on his own front, from his weight
                        const V3 x = s.body.com(), v = s.body.comVelocity(); V3 f = s.body.body(PELVIS).R * V3(0, 0, -1); f.y = 0; f = f / std::max(1e-4f, len(f));
                        const float root = std::sqrt((x.y - FLOOR) / s.body.gravity); const V3 c = x + v * root;
                        cAhead = dot(c - x, f); ahead = dot(s.body.body(side == 0 ? R_FOOT : L_FOOT).p - x, f) - cAhead; comAhead = root; }
                    if (landAt < 0) lift = std::max(lift, y);
                    const float l = bend(L_HIP, L_KNEE, L_ANKLE), rr = bend(R_HIP, R_KNEE, R_ANKLE);
                    apart = std::max(apart, side == 0 ? rr - l : l - rr);
                    for (int i = 6; i > 0; i--) bent[i] = bent[i - 1]; bent[0] = side == 0 ? l : rr;
                    if (k >= 6 && bent[6] - bent[0] > fastest) { fastest = bent[6] - bent[0]; fastAt = now; }
                }
                // sitting: hips on the road and the trunk still up
                if (live && s.body.body(PELVIS).p.y - FLOOR < 0.32f && (s.body.body(TORSO).R * V3(0, 1, 0)).y > 0.5f) sat += 1 / 60.0f;
                if (live && s.body.body(PELVIS).p.y - FLOOR < 0.32f) for (int i = 0; i < 4; i++) if (s.body.body(TORSO).p.y - FLOOR > 0.32f + 0.05f * i) sits[i] += 1 / 60.0f;
                if (live && now > 1.8f) {
                    // nobody hurt in the leg holds a foot in the air, and nobody hurting lies in one pose for two seconds
                    for (int f = 0; f < 2; f++) { const float y = s.body.jointPoint(f == 0 ? L_ANKLE : R_ANKLE).y - FLOOR; high[f] = std::max(high[f], y); up[f] = y > 0.35f ? up[f] + 1 / 60.0f : 0; upWorst[f] = std::max(upWorst[f], up[f]); }
                    const V3 is[6] = {s.body.jointPoint(L_KNEE), s.body.jointPoint(R_KNEE), s.body.pointWorld(rd::LW), s.body.pointWorld(rd::RW), s.body.pointWorld(rd::HEAD_P), s.body.body(TORSO).p};
                    bool moved = false; for (int i = 0; i < 6; i++) if (len(is[i] - pose[i]) > 0.08f) moved = true;
                    same = moved ? 0 : same + 1 / 60.0f; if (moved) for (int i = 0; i < 6; i++) pose[i] = is[i];
                    sameWorst = std::max(sameWorst, same);
                }
                // is anybody in there? how far the good heel and the bad knee travel, where the hands are, which side he's on
                if (now > 2.5f) {
                    const V3 heel = s.body.jointPoint(side == 0 ? R_ANKLE : L_ANKLE), knee = s.body.jointPoint(side == 0 ? L_KNEE : R_KNEE), hole = s.body.jointPoint(side == 0 ? L_HIP : R_HIP);
                    if (watched > 0) { heelWent += len(heel - heelWas); kneeWent += len(knee - kneeWas); }
                    heelWas = heel; kneeWas = knee; watched++;
                    for (int a = 0; a < 2; a++) hands[a] += len(s.body.pointWorld(a == 0 ? rd::LW : rd::RW) - (hole + (knee - hole) * 0.3f));
                    lean += (s.body.body(PELVIS).R * V3(side == 0 ? 1.0f : -1.0f, 0, 0)).y;
                }
            }
            const V3 d = s.body.body(TORSO).p - up0, f = s.body.body(TORSO).R * V3(0, 0, -1);
            std::printf("  %s, %s leg, seed %d: arm down %.2f s, trunk down %.2f s, ended %.2f m to the right, %.2f m forward, face %s, knees %.2f %.2f m up, state %d\n", live ? "hurt" : "dead", side == 0 ? "left" : "right", seed, handAt, downAt, d.x, -d.z,
                        f.y > 0.6f ? "up" : f.y < -0.6f ? "down" : "sideways", s.body.jointPoint(L_KNEE).y - FLOOR, s.body.jointPoint(R_KNEE).y - FLOOR, static_cast<int>(s.sy->state));
            if (live) std::printf("      %s, filed at the %s\n      step: good foot off %.2f s, down %.2f s, %.3f m high, %.2f m along, foot %+.0f cm in front of c (c %+.0f cm off his weight, root %.2f), hurt knee bends %.0f deg more, %.0f deg in 0.1 s at %.2f, sat %.2f s\n", spot, low ? "knee" : "hip", liftAt, landAt, lift, went, ahead * 100, cAhead * 100, comAhead, apart * 57.3f, fastest * 57.3f, fastAt, sat);
            if (live) std::printf("      feet: hurt one up %.2f s (%.2f m), good one %.2f s (%.2f m), longest in one pose %.2f s  %s\n", upWorst[side], high[side], upWorst[1 - side], high[1 - side], sameWorst, upWorst[0] > 0.4f || upWorst[1] > 0.4f || sameWorst > 2 ? "WRONG" : "fine");
            if (live && watched > 0) std::printf("      down there: good heel %.2f m a second, bad knee %.2f, hands %.2f and %.2f m from the thigh, good hip points %s (%.2f)\n", heelWent * 60 / watched, kneeWent * 60 / watched, hands[0] / watched, hands[1] / watched, lean < 0 ? "down" : "up", lean / watched);
            if (live) {
                nn++; if (landAt > 0) { nStep++; aLo = std::min(aLo, ahead * 100); aHi = std::max(aHi, ahead * 100); aSum += ahead * 100; } if (f.y < -0.6f) nFace++; if (upWorst[0] > 0.4f || upWorst[1] > 0.4f || sameWorst > 2) nBad++;
                if (downAt < 1.3f) nEarly++; tLo = std::min(tLo, downAt); tHi = std::max(tHi, downAt); tSum += downAt; kSum += fastest * 57.3f; for (int j = 0; j < 4; j++) satSum[j] += sits[j];
            }
        }
        if (nn > 0) std::printf("SUM stepped %d, face down %d, breaks the rule %d, trunk down %.2f to %.2f s (mean %.2f, %d before 1.3), knee %.0f deg in 0.1 s, foot %+.0f to %+.0f cm in front of c (mean %+.0f), sat %.2f %.2f %.2f %.2f  of %d\n",
                                nStep, nFace, nBad, tLo, tHi, tSum / nn, nEarly, kSum / nn, aLo, aHi, nStep ? aSum / nStep : 0, satSum[0] / nn, satSum[1] / nn, satSum[2] / nn, satSum[3] / nn, nn);
        return 0;
    }
    if (w == "spin") { spin(); return 0; }
    if (w == "audit") return audit();
    if(w=="runhit" || w=="walkhit" || w=="stairs" || w=="wall" || w=="slope") {
        const bool stairs=w=="stairs", slope=w=="slope";
        Sim s(20.5f,FLOOR+(stairs?3.0f:slope?1.6f:0.0f),stairs?21.55f:20.7f,0,true);
        if(slope) {
            Body ramp;
            ramp.handle=900;
            ramp.flags=ASTRATTO_RIGID_STATIC;
            ramp.shape.half=V3(6,.2f,5);
            ramp.p=V3(20.5f,FLOOR+1.3f,20.7f);
            ramp.q=axisAngle(V3(1,0,0),-.245f);
            s.body.space.add(ramp);
        }
        if(!slope) s.run(.5f);
        if(w=="walkhit" || w=="runhit") {
            SydneyIntent intent;
            intent.kind=ASTRATTO_INTENT_WALK;
            intent.z=-1.1f;
            s.sy->setIntent(intent);
            s.run(.42f);
            s.sy->setIntent(SydneyIntent{});
            float speed=w=="runhit"?4.5f:1.45f;
            s.body.kickAll(0,0,-speed-s.body.body(TORSO).v.z);
        }
        if(stairs) s.body.kickAll(0,0,-2.3f);
        s.sy->hit(at,dirX,0,dirZ,impulse,impulse*.25f);
        s.run(extra>0?extra:8);
        report(what,s);
        if(s.sy->invalid) return 2;
    } else if (w == "stand") {
        Sim s(20.5f, FLOOR, 20.5f, 0, true);
        float minHead = 1e9f, maxHead = -1e9f, drift = 0;
        const float x0 = s.body.com().x, z0 = s.body.com().z;
        for (int k = 0; k < 600; k++) {
            s.frame(1.0f / 60);
            if (k > 60) { minHead = std::min(minHead, s.headY()); maxHead = std::max(maxHead, s.headY()); }
            drift = std::max(drift, std::hypot(s.body.com().x - x0, s.body.com().z - z0));
        }
        report("stood ten seconds", s);
        std::printf("    head %.3f..%.3f m over the floor, centre of mass drifted at most %.3f m\n", minHead - FLOOR, maxHead - FLOOR, drift);
        std::printf("    LQR gains on the pendulum: %.3f, %.3f\n", s.sy->lqrGain(0), s.sy->lqrGain(1));
    } else if (w == "push") {
        Sim s(20.5f, FLOOR, 20.5f, 0, true);
        s.run(1.0f);
        const float l = std::hypot(dirX, dirZ);
        s.sy->hit(at, dirX / l, 0, dirZ / l, impulse, impulse * 0.25f);
        s.run(extra > 0 ? extra : 6.0f);
        char buf[96];
        std::snprintf(buf, sizeof buf, "push %.0f N s at %d toward (%.1f, %.1f)", impulse, at, dirX, dirZ);
        report(buf, s);
    } else if (w == "sweep") {
        // pushes of growing size from the four sides: what it takes to make it step, and to put it down
        const float dirs[4][2] = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        float score = 0;
        const char* names[4] = {"from its left (toward +x)", "from its right (toward -x)", "from the front (toward +z, back)", "from behind (toward -z, forward)"};
        for (int d = 0; d < 4; d++) {
            std::printf("  %s\n", names[d]);
            for (float J = std::getenv("LAB_J0") ? (float)std::atof(std::getenv("LAB_J0")) : 20.0f; J <= (std::getenv("LAB_J1") ? (float)std::atof(std::getenv("LAB_J1")) : 260.0f); J += (std::getenv("LAB_JS") ? (float)std::atof(std::getenv("LAB_JS")) : 40.0f)) {
                Sim s(20.5f, FLOOR, 20.5f, 0, true);
                s.run(1.0f);
                s.sy->hit(std::getenv("LAB_AT") ? pointByName(std::getenv("LAB_AT")) : rd::NECK, dirs[d][0], 0, dirs[d][1], J, J * 0.25f);
                int maxSteps = 0, fell = 0;
                for (int k = 0; k < 360; k++) { s.frame(1.0f / 60); maxSteps = std::max(maxSteps, s.sy->steps); if (s.sy->state == SydneyCharacter::FALL) fell = 1; }
                std::printf("    %4.0f N s: %-5s steps %d%s  head %.2f\n", J, STATES[s.sy->state], maxSteps, fell ? "  fell" : "", s.headY() - FLOOR);
                if (!fell && s.sy->state == SydneyCharacter::STAND) score += J;
            }
        }
        std::printf("  score %.0f\n", score);
    } else if (w == "die") {
        // LAB_SCENE=wall|stairs|ledge puts something in the way; LAB_SPEED=<m/s> has it running (toward -z) when it's killed
        const std::string scene = std::getenv("LAB_SCENE") ? std::getenv("LAB_SCENE") : "";
        makeWorld(scene);
        const bool stairs = scene == "stairs", ledge = scene == "ledge";
        Sim s((ledge ? 32.4f : 20.5f) + setting("LAB_SEED", 0, 0, 99) * 0.0131f, FLOOR + (stairs || ledge ? 3.0f : 0.0f), ledge ? 25.5f : stairs ? 21.2f : scene == "wall" ? 20.6f : 20.5f, 0, true);
        s.run(1.0f);
        const float speed = setting("LAB_SPEED", 0, 0, 7), dl = std::max(1e-4f, std::hypot(dirX, dirZ));
        if (speed > 0) {
            SydneyIntent intent; intent.kind = ASTRATTO_INTENT_WALK; intent.z = -1.1f;
            s.sy->setIntent(intent); s.run(0.42f); s.sy->setIntent(SydneyIntent{});
            s.body.kickAll(0, 0, -speed - s.body.body(TORSO).v.z);
        }
        s.sy->hit(at, dirX / dl, 0, dirZ / dl, impulse, impulse * 0.25f);
        s.sy->die();
        float settledAt = -1;
        float up = 0, upAt = 0, sat = 0, minCom = 1e9f; bool finite = true;
        const V3 before = s.body.com();
        for (int k = 0; k < 900 && settledAt < 0; k++) {
            s.frame(1.0f / 60);
            const V3 c = s.body.com();
            if (s.body.body(PELVIS).v.y > up) { up = s.body.body(PELVIS).v.y; upAt = s.t; }
            minCom = std::min(minCom, c.y); sat = std::max(sat, c.y - minCom);
            finite = finite && std::isfinite(c.x + c.y + c.z);
            if (s.body.settled) settledAt = s.t;
        }
        report("died", s);
        {
            // which way it went down, how it ended up lying, and whether anything threw it about after
            const V3 c = s.body.com(), chest = s.body.body(TORSO).R.col(2);
            std::printf("    SUMMARY settled %.2f up %.2f at %.2f rose %.2f went %.2f %.2f lying %s finite %d\n", settledAt, up, upAt, sat, c.x - before.x, c.z - before.z,
                        chest.y > 0.5f ? "face-down" : chest.y < -0.5f ? "face-up" : "side", finite ? 1 : 0);
        }
        float lo = 1e9f, hi = -1e9f;
        for (int i = 0; i < rd::N; i++) { lo = std::min(lo, s.body.y[i]); hi = std::max(hi, s.body.y[i]); }
        std::printf("    settled at %.2f s; points between %.3f and %.3f m over the floor\n", settledAt, lo - FLOOR, hi - FLOOR);
    } else if (w == "drop") {
        // walked off the platform's edge
        Sim s(31.4f, FLOOR + 3, 25.5f, 1.5707963f, true);
        s.run(0.5f);
        s.sy->hit(rd::NECK, -1, 0, 0, 90, 10);
        s.run(extra > 0 ? extra : 8.0f);
        report("pushed off a 3 m ledge", s);
    } else if (w == "ledge") {
        // standing at the edge with its back to the drop, shoved over it: the hands should find the edge
        Sim s(32.35f, FLOOR + 3, 25.5f, -1.5707963f, true);
        s.run(0.5f);
        s.sy->hit(rd::NECK, -1, 0, 0, impulse, 10);
        const std::string how = std::getenv("LAB_SCENE") ? std::getenv("LAB_SCENE") : "";
        if (how == "stunned") s.sy->stun = 3;
        if (how == "dead") s.sy->die();
        float hung = 0;
        for (int k = 0; k < 480; k++) { s.frame(1.0f / 60); if (s.sy->gripping(0) || s.sy->gripping(1)) hung += 1.0f / 60; }
        report("shoved backward off a ledge", s);
        std::printf("    hung on for %.2f s\n", hung);
    } else if (w == "getup") {
        Sim s(20.5f, FLOOR, 20.5f, 0, true);
        s.run(0.5f);
        s.sy->hit(rd::NECK, 0, 0, dirZ >= 0 ? 1.0f : -1.0f, 320, 60);
        float upAt = -1;
        for (int k = 0; k < 60 * 20 && upAt < 0; k++) { s.frame(1.0f / 60); if (s.sy->state == SydneyCharacter::STAND && s.sy->falls > 0) upAt = s.t; }
        if (upAt > 0) s.run(3.0f);
        report("knocked down, getting up", s);
        std::printf("    back on its feet at %.2f s (tries %d)\n", upAt, s.sy->tries);
    } else if (w == "tilt") {
        // the trunk set turning (2 rad/s about the given axis), nothing else: how the torso is brought back
        Sim s(20.5f, FLOOR, 20.5f, 0, true);
        s.run(1.0f);
        const float l = std::hypot(dirX, dirZ);
        s.body.body(TORSO).w += V3(dirX / l, 0, dirZ / l) * (extra > 0 ? extra : 2.0f);
        for (int k = 0; k < 120; k++) {
            s.frame(1.0f / 60);
            if (k % 6 == 0) std::printf("    %.2fs tilt %4.1f  pelvis tilt %4.1f  com (%.3f %.3f)  capture out %+.3f  feet %d\n", s.t, s.sy->s.tilt * 57.3f,
                                        std::acos(std::max(-1.0f, std::min(1.0f, s.body.body(PELVIS).R.col(1).y))) * 57.3f, s.sy->s.com.x, s.sy->s.com.z, s.sy->s.captureOut, s.sy->s.feet);
        }
        report("trunk set turning", s);
    } else if (w == "lift") {
        // a deliberate step forward with the left foot, 30 cm, from quiet standing
        Sim s(20.5f, FLOOR, 20.5f, 0, true);
        s.run(1.0f);
        const int side = std::getenv("LAB_SIDE") ? std::atoi(std::getenv("LAB_SIDE")) : 0;
        const V3 f = s.body.body(side == 0 ? L_FOOT : R_FOOT).p;
        const float dx = std::getenv("LAB_DX") ? (float)std::atof(std::getenv("LAB_DX")) : 0.0f, dz = std::getenv("LAB_DZ") ? (float)std::atof(std::getenv("LAB_DZ")) : -0.3f;
        s.sy->forceStep(side, V3(f.x + dx, FLOOR, f.z + dz));
        s.run(extra > 0 ? extra : 2.0f);
        report("a deliberate step", s);
        const V3 g = s.body.body(side == 0 ? L_FOOT : R_FOOT).p;
        std::printf("    the stepping foot moved (%.3f, %.3f)\n", g.x - f.x, g.z - f.z);
    } else if (w == "walk") {
        Sim s(20.5f, FLOOR, 10.5f, 3.1415927f, true);
        s.run(0.5f);
        // LAB_WALK=<speed> (negative: backward), the way it faces
        const char* ws = std::getenv("LAB_WALK");
        const float sp = ws ? static_cast<float>(std::atof(ws)) : 1.1f;
        const impulsis::V3 f = impulsis::rotate(s.body.body(syd::TORSO).q, impulsis::V3(0, 0, -1));
        const float fl = std::sqrt(f.x * f.x + f.z * f.z);
        SydneyIntent i; i.kind = ASTRATTO_INTENT_WALK; i.x = f.x / fl * sp; i.z = f.z / fl * sp;
        s.sy->setIntent(i);
        const impulsis::V3 c0 = s.body.com();
        s.run(extra > 0 ? extra : 8.0f);
        report("walking ahead", s);
        const impulsis::V3 c1 = s.body.com();
        std::printf("    went %.2f m along the way it faced (%.2f m across)\n", ((c1.x - c0.x) * f.x + (c1.z - c0.z) * f.z) / fl, ((c1.x - c0.x) * f.z - (c1.z - c0.z) * f.x) / fl);
    }
    if (dump) std::fclose(dump);
    return 0;
}
