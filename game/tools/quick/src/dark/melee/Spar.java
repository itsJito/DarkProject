package dark.melee;

import rpg.actor.Actor;

/** Chris: two blokes and one punch, no world. Same Stance code the game runs, so if it looks wrong here it's wrong. */
public class Spar {
    static final int RD = astratto.bridge.AstrattoNative.RD_HEAD;
    public final Melee.Fighter a, v; public boolean guard; public double now = 10, hitAt = -1; public String said = "";
    final float[] idle = new float[Pose.N];
    public Spar(Actor x, Actor y) { a = new Melee.Fighter(x); v = new Melee.Fighter(y); a.stance = v.stance = .96f; }
    public void swing(String id) {
        Technique t = Techniques.byId(id); Rules.Fam m = Rules.fam(t); a.tech = t; a.fam = m; a.t = 0; a.W = m.windup; a.A = m.active; a.R = m.recovery; a.length = a.W + a.A + a.R; a.quality = 1; a.gap = t.gap(); a.advanceLeft = t.advance + .6f; a.hitPoint = null; a.since = 0; a.prevStrike = null; a.serial++; a.struck.clear(); hitAt = -1;
        said = String.format(java.util.Locale.ROOT, "%s gap %.2f start %.2f", id, a.gap, Math.hypot(y().x - x().x, y().z - x().z));
    }
    Actor x() { return a.a; } Actor y() { return v.a; }
    float[] fist() {
        float[] p = x().posePts; if (p == null) return null; boolean left = a.tech.lead();
        int w = left ? astratto.bridge.AstrattoNative.RD_L_WRIST : astratto.bridge.AstrattoNative.RD_R_WRIST, e = w - 1; float[] o = new float[3]; float l = 0;
        for (int i = 0; i < 3; i++) { o[i] = p[w * 3 + i] - p[e * 3 + i]; l += o[i] * o[i]; } l = (float) Math.sqrt(l); for (int i = 0; i < 3; i++) o[i] = p[w * 3 + i] + o[i] / l * .07f; return o;
    }
    /** One frame of everything but the drawing. */
    public void step(float dt) {
        now += dt; Technique t = a.tech;
        for (Melee.Fighter f : new Melee.Fighter[]{a, v}) {
            if (f.pause <= 0 || f.hurt < Stance.SNAPPED) if (f.hurt >= 0) f.hurt += dt;
            if (f.pause > 0) f.pause -= dt; else { float[] g = Stance.thrown(f, dt); if (g != null) { f.a.x += g[0]; f.a.z += g[1]; } }
        }
        if (t != null) {
            if (a.hitPoint != null) a.since += dt;
            if (a.pause <= 0) {
                a.t += dt; float m = Stance.close(a, (float) Math.hypot(y().x - x().x, y().z - x().z), dt); x().x -= Math.sin(x().yaw) * m; x().z -= Math.cos(x().yaw) * m;
                Pose.eval(t, a.s(), a.pose); float[] n = fist();
                if (n != null) {
                    if (System.getenv("FIST") != null && a.t < a.W + a.A + .05f) { float[] k = Stance.mark(x(), y(), t, false), q = y().posePts; System.out.printf("  t %.3f s %.2f w %.2f fist %.3f %.3f %.3f  mark %.3f %.3f %.3f  head %.3f %.3f %.3f mW %.2f%n", a.t, a.s(), Stance.weight(a), n[0], n[1], n[2], k[0], k[1], k[2], q[RD * 3], q[RD * 3 + 1], q[RD * 3 + 2], x().mW); }
                    if (a.prevStrike != null && a.t >= a.W && a.t <= a.W + a.A + .04f && a.hitPoint == null) {
                        float[] at = Melee.met(a, y(), a.prevStrike, n);
                        if (at != null) { float[] k = Stance.mark(x(), y(), t, false); Stance.blow(a, v, guard, k[3], k[5]); a.blocked = guard; a.hitPoint = new float[]{at[0] - k[3] * Stance.FIST, at[1] - k[4] * Stance.FIST, at[2] - k[5] * Stance.FIST, k[3], k[4], k[5]}; hitAt = a.t; said += String.format(java.util.Locale.ROOT, ", hit %.3f s at %.2f m", a.t, Math.hypot(y().x - x().x, y().z - x().z)); }
                    }
                    a.prevStrike = n;
                }
                if (a.t >= a.length) { a.tech = null; if (hitAt < 0) said += ", MISSED"; }
            }
        }
        for (Melee.Fighter f : new Melee.Fighter[]{a, v}) {
            float[] p = f.tech != null ? f.pose : idle; if (f.tech == null) { System.arraycopy(Pose.GUARD, 0, idle, 0, Pose.N); if (f == v && guard) Melee.cover(idle); }
            float hips = p[Pose.TWIST]; if (f.tech != null) { float[] h = new float[Pose.N]; Pose.eval(f.tech, Math.min(1, f.s() + .07f), h); hips = h[Pose.TWIST]; }
            Stance.wear(f, f == a ? y() : x(), p, hips, false, true, f.pause > 0 ? 0 : dt, now);
        }
    }
}
