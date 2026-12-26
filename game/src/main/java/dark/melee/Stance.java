package dark.melee;

import static astratto.bridge.AstrattoNative.*;

import rpg.actor.Actor;
import rpg.actor.Body;

/** Chris: what a fighter's body does: where the fist goes, where the feet go, and what a punch does to whoever's wearing it. No world in here, so the pose studio runs the same code. */
public final class Stance {
    private Stance() {}
    static final float PX = Body.PX, FIST = .06f, HEAD = 4 * Body.PX;

    // ---------------------------------------------------------------- the feet
    /** Two feet that stay where they're put. Before this they slid about under him like a chess piece. */
    static final class Feet {
        final float[][] at = new float[2][2], from = new float[2][2];
        final float[] t = {1, 1}, dur = {.16f, .16f}, up = new float[2];
        float bx, bz, vx, vz; boolean set;
        void run(Melee.Fighter f, float[] p, int lead, float dt) {
            Actor a = f.a; float cy = (float) Math.cos(a.yaw), sy = (float) Math.sin(a.yaw), hip = a.plan().hipX();
            float[][] want = new float[2][];
            for (int k = 0; k < 2; k++) {
                int c = k == lead ? Pose.LEAD_FOOT : Pose.REAR_FOOT; float x = (k == 0 ? 1 : -1) * (hip + p[c]) * PX, z = p[c + 2] * PX;
                want[k] = new float[]{a.x + x * cy + z * sy, a.z - x * sy + z * cy};
            }
            if (!set || Math.hypot(a.x - bx, a.z - bz) > .6f) { for (int k = 0; k < 2; k++) { at[k] = want[k].clone(); t[k] = 1; } vx = vz = 0; set = true; }
            else if (dt > 1e-5f) { float e = 1 - (float) Math.exp(-dt / .04f); vx += ((a.x - bx) / dt - vx) * e; vz += ((a.z - bz) / dt - vz) * e; }
            bx = a.x; bz = a.z;
            boolean kick = f.tech != null && f.tech.leg(); int kicking = !kick ? -1 : f.tech.lead() ? lead : 1 - lead;
            float speed = (float) Math.hypot(vx, vz); int next = -1; float worst = .085f;
            if (t[0] >= 1 && t[1] >= 1) for (int k = 0; k < 2; k++) { float d = (float) Math.hypot(want[k][0] - at[k][0], want[k][1] - at[k][1]); if (k != kicking && d > worst) { worst = d; next = k; } }
            if (next >= 0) { t[next] = 0; from[next] = at[next].clone(); dur[next] = Math.max(.085f, .19f - .045f * speed); }
            for (int k = 0; k < 2; k++) {
                int c = k == lead ? Pose.LEAD_FOOT : Pose.REAR_FOOT; up[k] = Math.max(0, p[c + 1]);
                if (k == kicking) { at[k] = want[k].clone(); t[k] = 1; continue; }
                if (t[k] >= 1) continue;
                t[k] = Math.min(1, t[k] + dt / dur[k]); float u = t[k] * t[k] * (3 - 2 * t[k]), rest = (1 - t[k]) * dur[k] + .05f;
                for (int i = 0; i < 2; i++) at[k][i] = from[k][i] + (want[k][i] + (i == 0 ? vx : vz) * rest - from[k][i]) * u;
                up[k] += 4 * t[k] * (1 - t[k]) * Math.min(1.9f, .6f + 7 * (float) Math.hypot(at[k][0] - from[k][0], at[k][1] - from[k][1]));
            }
            for (int k = 0; k < 2; k++) {
                float dx = at[k][0] - a.x, dz = at[k][1] - a.z, x = (dx * cy - dz * sy) / PX, z = (dx * sy + dz * cy) / PX;
                a.mFoot[k * 3] = (k == 0 ? 1 : -1) * x - hip; a.mFoot[k * 3 + 1] = up[k]; a.mFoot[k * 3 + 2] = z;
            }
        }
    }

    // ---------------------------------------------------------------- the fist
    /** Which hand's throwing, as the rig counts them: 0 right, 1 left. */
    static int hand(Technique x, boolean southpaw) { return x.lead() != southpaw ? 1 : 0; }
    private static float ease(float u) { u = Math.max(0, Math.min(1, u)); return u * u * (3 - 2 * u); }

    /** Where on him it's meant to land: the wrist's spot in the world, or null if there's nobody to hit. {x, y, z, then the way the fist's travelling} */
    static float[] mark(Actor a, Actor v, Technique x, boolean southpaw) {
        if (!x.fist()) return null;
        float lx, lz, hx, hy, hz; float[] j = v == null || v.ragdoll != 0 ? null : v.posePts;
        if (v != null) { lx = v.x - a.x; lz = v.z - a.z; } else { lx = (float) -Math.sin(a.yaw); lz = (float) -Math.cos(a.yaw); }
        float l = Math.max(1e-3f, (float) Math.hypot(lx, lz)); lx /= l; lz /= l;
        float d = v == null ? x.gap() : l, hs = hand(x, southpaw) == 0 ? 1 : -1, sx = -lz * hs, sz = lx * hs;
        boolean body = x.body();
        if (j != null && Float.isFinite(v.poseX)) {
            float mx = v.x - v.poseX, my = v.y - v.poseY, mz = v.z - v.poseZ; int n = RD_NECK * 3, q = RD_PELVIS * 3, h = RD_HEAD * 3;
            if (body) { hx = j[n] * .55f + j[q] * .45f + mx; hy = j[n + 1] * .55f + j[q + 1] * .45f + my; hz = j[n + 2] * .55f + j[q + 2] * .45f + mz; }
            else { hx = j[h] + mx; hy = j[h + 1] - PX + my; hz = j[h + 2] + mz; }
        } else { hx = a.x + lx * d; hz = a.z + lz * d; hy = (v == null ? a.y : v.y) + (body ? 18 : 27) * PX; }
        float in, across, up, dx, dy, dz;
        switch (x.shape()) {
            case HOOK -> { in = body ? .05f : .1f; across = body ? .2f : HEAD; up = body ? 0 : -.05f; dx = -sx * .8f + lx * .6f; dy = 0; dz = -sz * .8f + lz * .6f; }
            case RISING -> { in = .17f; across = 0; up = -.2f; dx = lx * .5f; dy = .86f; dz = lz * .5f; }
            case OVER -> { in = HEAD - .03f; across = .05f; up = -.02f; dx = lx * .9f; dy = -.42f; dz = lz * .9f; }
            default -> { in = body ? .13f : HEAD - .03f; across = 0; up = body ? .04f : -.06f; dx = lx; dy = 0; dz = lz; }
        }
        return new float[]{hx - lx * in + sx * across - dx * FIST, hy + up - dy * FIST, hz - lz * in + sz * across - dz * FIST, dx, dy, dz};
    }

    /** When, on the action's own clock, the fist is supposed to be there. */
    static float due(Melee.Fighter f) { float cf = f.tech.contactFrom(), ct = f.tech.contactTo(); return f.W + f.A * (f.tech.keyT[2] - cf) / Math.max(1e-4f, ct - cf); }

    /** How far to go this frame so he's at the right distance when it lands. Under zero: too close, give yourself room. */
    static float close(Melee.Fighter f, float d, float dt) {
        float left = due(f) - f.t; if (left <= 0 || f.t < f.W * .12f) return 0;
        float need = Math.max(-.3f, Math.min(f.advanceLeft, d - f.gap));
        float m = need * Math.min(1, dt / Math.max(dt, left) * 1.35f);
        return Math.max(-2.2f * dt, Math.min(4.6f * dt, m));
    }

    /** How much the fist's going for him rather than just following the drawing. */
    static float weight(Melee.Fighter f) {
        Technique x = f.tech; float s = f.s(), k1 = x.keyT[1], k2 = x.keyT[2], k3 = x.keyT[3];
        return s < k2 ? ease((s - k1 * .7f) / (k2 - k1 * .7f)) : 1 - ease((s - k2 - .25f * (k3 - k2)) / (1.1f * (k3 - k2)));
    }

    /** The fist lands where it's meant to, then drives a little on through, then comes home. */
    static void aim(Melee.Fighter f, Actor v, boolean southpaw) {
        Actor a = f.a; a.mAimW[0] = a.mAimW[1] = 0; Technique x = f.tech; if (x == null) return;
        float[] m = f.hitPoint != null ? f.hitPoint : mark(a, v, x, southpaw); if (m == null) return;
        float w = weight(f);
        float push = f.hitPoint == null ? 0 : f.blocked ? .015f : (x.heavy ? .15f : .09f) * ease((float) f.since / .09f);
        for (int i = 0; i < 3; i++) a.mAim[i] = m[i] + m[3 + i] * push;
        a.mAimW[hand(x, southpaw)] = w;
    }

    /** Is the fist on him? A block of a head and a trunk, not a cloud round them, so nothing lands on thin air. */
    static boolean touch(Actor v, float[] fist, Technique x) {
        float[] j = v.posePts; if (j == null || !Float.isFinite(v.poseX)) return Math.hypot(fist[0] - v.x, fist[2] - v.z) < .3f && fist[1] > v.y + .6f && fist[1] < v.y + v.height + .1f;
        float mx = v.x - v.poseX, mz = v.z - v.poseZ, c = (float) Math.cos(v.yaw), s = (float) Math.sin(v.yaw);
        for (int i = 0; i < 2; i++) {
            int h = RD_HEAD * 3, n = RD_NECK * 3, q = RD_PELVIS * 3; float y0 = i == 0 ? j[h + 1] - 5 * PX : j[q + 1], y1 = i == 0 ? j[h + 1] + 3 * PX : j[n + 1];
            if (fist[1] < y0 - .04f || fist[1] > y1 + .04f) continue;
            float u = i == 0 ? 0 : Math.max(0, Math.min(1, (fist[1] - j[q + 1]) / Math.max(.05f, j[n + 1] - j[q + 1])));
            float px = (i == 0 ? j[h] : j[q] + (j[n] - j[q]) * u) + mx, pz = (i == 0 ? j[h + 2] : j[q + 2] + (j[n + 2] - j[q + 2]) * u) + mz;
            float dx = fist[0] - px, dz = fist[2] - pz, r = dx * c - dz * s, b = dx * s + dz * c;
            if (Math.abs(r) < 4 * PX + .045f && Math.abs(b) < (i == 0 ? HEAD : 2.6f * PX) + .045f) return true;   // knuckles have a size
        }
        return false;
    }

    // ---------------------------------------------------------------- taking one
    /** It landed. k is how hard, 1 a proper haymaker; dir is the way he was hit; the rest of him answers from here. */
    static void hurt(Melee.Fighter v, float k, float dx, float dz, float up, boolean body, boolean blocked, float back, float pause) {
        v.hurtK = k; v.hurtX = dx; v.hurtZ = dz; v.hurtUp = up; v.hurtBody = body; v.hurtBlocked = blocked; v.hurt = 0; v.pause = pause;
        v.goX = dx * back; v.goZ = dz * back; v.goLeft = back > 0 ? 1 : 0;
    }
    /** A fist, a boot or a shove got there. True if it was a proper one. */
    static boolean blow(Melee.Fighter f, Melee.Fighter vf, boolean blocked, float dx, float dz) {
        Technique x = f.tech; Rules.Fam fam = f.fam; Actor a = f.a, v = vf.a; boolean weighty = fam == Rules.Fam.HEAVY || fam == Rules.Fam.SHOVE || fam == Rules.Fam.PUSH;
        float k = switch (fam) { case SLAP -> .5f; case PUSH, SHOVE -> .8f; case HEAVY -> 1.05f; case KICK -> .8f; case COUNTER -> .8f; default -> x.family == Technique.Family.JAB ? .7f : .78f; } * (.9f + .2f * f.quality);
        float back = switch (fam) { case SLAP -> .05f; case PUSH -> .45f; case SHOVE -> .7f; case HEAVY -> .55f; case KICK -> .3f; default -> x.family == Technique.Family.JAB ? .2f : .26f; };
        float l = Math.max(1e-3f, (float) Math.hypot(v.x - a.x, v.z - a.z)), n = (float) Math.hypot(dx, dz), ux = n < .2f ? (v.x - a.x) / l : dx / n, uz = n < .2f ? (v.z - a.z) / l : dz / n;
        float pause = blocked ? .035f : weighty ? .1f : fam == Rules.Fam.SLAP ? .04f : .06f;
        hurt(vf, blocked ? k * 1.1f : k, ux, uz, x.shape() == Technique.Shape.RISING ? 1 : 0, x.body(), blocked, blocked ? back * .5f : back, pause);
        // a hook spins his head sideways but it's still the bloke in front pushing him back
        float gx = ux * .45f + (v.x - a.x) / l * .75f, gz = uz * .45f + (v.z - a.z) / l * .75f, gl = Math.max(1e-3f, (float) Math.hypot(gx, gz)), len = blocked ? back * .5f : back;
        vf.goX = gx / gl * len; vf.goZ = gz / gl * len;
        f.pause = pause;
        return weighty;
    }
    /** What's left of the shove this frame, {x, z}. Fast at first, like anything that's been hit. */
    static float[] thrown(Melee.Fighter v, float dt) {
        if (v.goLeft <= 0) return null;
        float was = v.goLeft; v.goLeft = was < .02f ? 0 : was * (float) Math.exp(-dt / (.09f + .06f * v.hurtK)); float d = was - v.goLeft; return new float[]{v.goX * d, v.goZ * d};
    }
    static final float SNAP = .034f, SNAPPED = .055f;
    /** Rises in two frames, sits there through the pause, then lets go slowly. */
    private static float env(float t, float late, float rise, float fall) { t -= late; return t <= 0 ? 0 : t < rise ? ease(t / rise) : (float) Math.exp(-(t - rise) / fall); }
    static void answer(Melee.Fighter f, float[] p) {
        if (f.hurt < 0 || f.hurt > 1.4f) return;
        Actor a = f.a; float k = f.hurtK, sy = (float) Math.sin(a.yaw), cy = (float) Math.cos(a.yaw), back = f.hurtX * sy + f.hurtZ * cy, side = f.hurtX * cy - f.hurtZ * sy, t = f.hurt;
        float fast = env(t, 0, SNAP, .10f + .08f * k), slow = env(t, .02f, .08f, .13f + .15f * k), arms = env(t, .01f, .085f, .12f + .1f * k);
        // still on the way: the head's knocked over to one side and he has to find it again
        float dazed = k > .8f ? env(t, .1f, .1f, .5f) * (k - .8f) * 2 : 0;
        if (f.hurtBlocked) {
            p[Pose.LEAD_HAND + 2] += 1.3f * k * fast; p[Pose.REAR_HAND + 2] += 1.1f * k * fast; p[Pose.CROUCH] += .7f * k * slow; a.mLean -= .1f * k * back * slow; a.mTwist -= .12f * k * side * slow; a.mNod += .12f * k * back * fast;
            return;
        }
        if (f.hurtBody) {
            a.mLean += (.5f * k) * slow; a.mCrouch += 2.2f * k * slow; a.mShift -= 1.8f * k * slow; a.mNod -= .25f * k * slow; a.mTwist -= .2f * k * side * slow; a.mRoll -= .14f * k * side * slow;
            p[Pose.REAR_HAND + 1] -= 4.6f * k * arms; p[Pose.REAR_HAND + 2] -= .8f * k * arms; p[Pose.LEAD_HAND + 1] -= 3 * k * arms;
        } else {
            a.mNod += (.4f * back + .2f * f.hurtUp) * k * fast; a.mTurn -= 1.05f * side * k * fast; a.mTilt -= .5f * side * k * fast;
            a.mLean -= (.34f * back + .12f * f.hurtUp) * k * slow; a.mTwist -= .55f * side * k * slow; a.mRoll -= .2f * side * k * slow; a.mHip -= .25f * side * k * slow; a.mCrouch += .9f * k * slow - 1.0f * f.hurtUp * k * fast; a.mShift -= 1.1f * k * back * slow;
            for (int h : new int[]{Pose.LEAD_HAND, Pose.REAR_HAND}) { p[h] += (1.6f + (h == Pose.LEAD_HAND ? 1.4f : 0)) * k * arms; p[h + 1] -= 3.4f * k * arms; p[h + 2] += (h == Pose.LEAD_HAND ? 1.2f : -.8f) * k * arms; }
            a.mTilt += dazed * .3f * (float) Math.sin(t * 7); a.mNod -= dazed * .22f; a.mRoll += dazed * .1f * (float) Math.sin(t * 7 - .6f);
        }
        // and then the hands come up. nobody needs telling twice
        float cover = ease((t - .22f - .16f * k) / .12f) * (1 - ease((t - .8f - .3f * k) / .3f)) * Math.min(1, .5f + k * .6f);
        p[Pose.LEAD_HAND + 1] += .9f * cover; p[Pose.REAR_HAND + 1] += .7f * cover; p[Pose.LEAD_HAND + 2] += 1f * cover; p[Pose.LEAD_HAND] -= .5f * cover; p[Pose.CROUCH] += .7f * cover;
    }

    // ---------------------------------------------------------------- all of it on to the rig
    /** One frame of him. p is the pose as authored; dt is nought while the punch is stuck to somebody's face. */
    static void wear(Melee.Fighter f, Actor v, float[] p, float hips, boolean southpaw, boolean feet, float dt, double now) {
        Actor a = f.a; int lead = southpaw ? 0 : 1, rear = 1 - lead; float turn = southpaw ? 1 : -1, moving = Math.min(1, (float) Math.hypot(a.vx, a.vz) / 1.5f);
        // whatever he was doing a moment ago wears off, it doesn't get cut
        int now1 = f.tech != null ? f.tech.hashCode() + f.serial : f.gripPosed ? 2 : a.cs.blocking ? 3 : f.evading(now) ? 4 : 1;
        if (!f.shownInit) { System.arraycopy(p, 0, f.shown, 0, Pose.N); f.shownInit = true; f.poseOf = now1; }
        if (now1 != f.poseOf) { f.poseOf = now1; for (int i = 0; i < Pose.N; i++) f.carry[i] = f.shown[i] - p[i]; }
        float keep = (float) Math.exp(-dt / (f.tech != null ? .045f : .08f)); 
        // the holds were drawn for something softer: their keys jump, so they get eased the old way
        if (f.gripPosed) { float e = 1 - (float) Math.exp(-14 * dt); for (int i = 0; i < Pose.N; i++) { f.shown[i] += (p[i] - f.shown[i]) * e; f.carry[i] = f.shown[i] - p[i]; } }
        else for (int i = 0; i < Pose.N; i++) { f.carry[i] *= keep; f.shown[i] = p[i] + f.carry[i]; }
        float[] q = f.worn; System.arraycopy(f.shown, 0, q, 0, Pose.N);
        a.mW = f.stance; a.mTwist = q[Pose.TWIST] * turn; a.mHip = f.gripPosed || f.tech != null && f.tech.leg() ? 0 : hips * turn * .62f; a.mLean = q[Pose.LEAN]; a.mCrouch = q[Pose.CROUCH]; a.mRoll = q[Pose.ROLL] * -turn; a.mShift = q[Pose.SHIFT]; a.mNod = a.mTurn = a.mTilt = 0;
        a.mLookW = v == null || !v.alive ? 0 : 1; if (a.mLookW > 0) a.mLook = (float) Math.atan2(a.x - v.x, a.z - v.z);
        answer(f, q); q[Pose.CROUCH] = 0;
        System.arraycopy(q, Pose.LEAD_HAND, a.mHand, lead * 3, 3); System.arraycopy(q, Pose.REAR_HAND, a.mHand, rear * 3, 3); a.mHandW[0] = a.mHandW[1] = 1;
        aim(f, v, southpaw);
        boolean hook = f.tech != null && f.tech.shape() == Technique.Shape.HOOK; float want = hook ? a.mAimW[hand(f.tech, southpaw)] * (hand(f.tech, southpaw) == 0 ? 1 : -1) : 0;
        a.mFlare += (want - a.mFlare) * (1 - (float) Math.exp(-24 * dt));
        boolean own = f.tech != null && f.tech.leg() || f.gripPosed;
        if (own || !feet) { System.arraycopy(q, Pose.LEAD_FOOT, a.mFoot, lead * 3, 3); System.arraycopy(q, Pose.REAR_FOOT, a.mFoot, rear * 3, 3); f.feet.set = false; a.mFootW[lead] = q[Pose.LEAD_FOOT_W]; a.mFootW[rear] = q[Pose.REAR_FOOT_W]; }
        else if (moving < 1) { f.feet.run(f, q, lead, dt); a.mFootW[0] = a.mFootW[1] = 1 - moving; }
        else { f.feet.set = false; a.mFootW[0] = a.mFootW[1] = 0; }
    }
}
