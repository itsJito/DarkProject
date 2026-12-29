package dark.melee;

import rpg.actor.Actor;

/** Chris: two blokes and one punch, no world. Same Stance code the game runs, so if it looks wrong here it's wrong. */
public class Spar {
    static final int RD = astratto.bridge.AstrattoNative.RD_HEAD;
    public final Melee.Fighter a, v; public boolean guard; public double now = 10, hitAt = -1; public String said = "";
    final float[] idle = new float[Pose.N];
    public Spar(Actor x, Actor y) { a = new Melee.Fighter(x); v = new Melee.Fighter(y); a.stance = GREEN ? 0 : .96f; v.stance = COLD ? 0 : .96f; } static final boolean GREEN = System.getenv("GREEN") != null, POP = System.getenv("POP") != null;   // GREEN: fists still in his pockets when it starts. POP: the worst jerk in his arms, like the game grades it
    final float[][] was = new float[2][]; float worst; String where = ""; int n;
    void pops() {
        float[] j = x().posePts; if (j == null || n++ < 3) { was[0] = was[1] = null; return; } int[] arm = {astratto.bridge.AstrattoNative.RD_L_ELBOW, astratto.bridge.AstrattoNative.RD_L_WRIST, astratto.bridge.AstrattoNative.RD_R_ELBOW, astratto.bridge.AstrattoNative.RD_R_WRIST}; int q = astratto.bridge.AstrattoNative.RD_PELVIS * 3; float[] at = new float[12];
        for (int i = 0; i < 4; i++) for (int c = 0; c < 3; c++) at[i * 3 + c] = j[arm[i] * 3 + c] - j[q + c];
        if (was[1] != null) for (int i = 0; i < 4; i++) { float e = 0; for (int c = 0; c < 3; c++) { float d = (at[i * 3 + c] - 2 * was[0][i * 3 + c] + was[1][i * 3 + c]) * 3600; e += d * d; } e = (float) Math.sqrt(e); if (e > worst) { worst = e; where = new String[]{"l elbow", "l wrist", "r elbow", "r wrist"}[i] + String.format(" at %.3f", a.t); } }
        was[1] = was[0]; was[0] = at;
    }
    static final boolean COLD = System.getenv("COLD") != null;
    public void swing(String id) {
        Technique t = Techniques.byId(id); Rules.Fam m = Rules.fam(t); a.tech = t; a.fam = m; a.t = 0; a.W = m.windup; a.A = m.active; a.R = m.recovery; a.length = a.W + a.A + a.R; a.quality = Float.parseFloat(System.getenv().getOrDefault("SKILL", "1")); a.gap = t.gap(); a.advanceLeft = t.advance + .6f; a.hitPoint = null; a.since = 0; a.prevStrike = null; a.serial++; a.struck.clear(); hitAt = -1;
        said = String.format(java.util.Locale.ROOT, "%s gap %.2f start %.2f", id, a.gap, Math.hypot(y().x - x().x, y().z - x().z));
    }
    Actor x() { return a.a; } Actor y() { return v.a; }
    /** Shoulder to wrist, how straight that arm is (.56 or so is all he's got). */
    float[] p() { float[] j = x().posePts; int s = (a.tech.lead() ? astratto.bridge.AstrattoNative.RD_L_SHOULDER : astratto.bridge.AstrattoNative.RD_R_SHOULDER) * 3; return new float[]{j[s], j[s + 1], j[s + 2], j[s + 6], j[s + 7], j[s + 8]}; }
    static float len(float[] q) { return (float) Math.sqrt((q[3] - q[0]) * (q[3] - q[0]) + (q[4] - q[1]) * (q[4] - q[1]) + (q[5] - q[2]) * (q[5] - q[2])); }
    float[] fist() {
        float[] p = x().posePts; if (p == null) return null; boolean left = a.tech.lead();
        int w = left ? astratto.bridge.AstrattoNative.RD_L_WRIST : astratto.bridge.AstrattoNative.RD_R_WRIST, e = w - 1; float[] o = new float[3]; float l = 0;
        for (int i = 0; i < 3; i++) { o[i] = p[w * 3 + i] - p[e * 3 + i]; l += o[i] * o[i]; } l = (float) Math.sqrt(l); for (int i = 0; i < 3; i++) o[i] = p[w * 3 + i] + o[i] / l * .07f; return o;
    }
    /** One frame of everything but the drawing. */
    static final boolean ELBOW = System.getenv("ELBOW") != null;
    public void step(float dt) {
        if (ELBOW && hitAt >= 0 && y().posePts != null) { float[] j = y().posePts; int e = astratto.bridge.AstrattoNative.RD_R_ELBOW * 3; System.out.printf("  hurt %.3f elbow %.2f %.2f %.2f wrist %.2f %.2f %.2f hand %.1f %.1f %.1f%n", v.hurt, j[e] - y().x, j[e + 1], j[e + 2] - y().z, j[e + 3] - y().x, j[e + 4], j[e + 5] - y().z, y().mHand[0], y().mHand[1], y().mHand[2]); }
        if (POP) { pops(); if (a.tech == null) worst = 0; else said = said.replaceAll(" pop.*", "") + String.format(" pop %.0f %s", worst, where); }
        if (GREEN && a.tech != null) for (int i = 0; i < 2; i++) { a.stanceV += (676 * (1 - a.stance) - 52 * a.stanceV) * dt / 2; a.stance = Math.min(1, a.stance + a.stanceV * dt / 2); }
        now += dt; Technique t = a.tech; if (COLD && hitAt >= 0) { v.stanceV += (676 * (1 - v.stance) - 52 * v.stanceV) * dt; v.stance = Math.min(1, v.stance + v.stanceV * dt); }
        for (Melee.Fighter f : new Melee.Fighter[]{a, v}) {
            if (f.pause <= 0 || f.hurt < Stance.SNAPPED) if (f.hurt >= 0) f.hurt += dt;
            if (f.pause > 0) f.pause -= dt; else { float[] g = Stance.thrown(f, dt); if (g != null) { f.a.x += g[0]; f.a.z += g[1]; } }
        }
        if (t != null) {
            if (a.hitPoint != null) a.since += dt;
            if (a.pause <= 0) {
                a.t += dt; float m = Stance.close(a, (float) Math.hypot(y().x - x().x, y().z - x().z), dt); x().x -= Math.sin(x().yaw) * m; x().z -= Math.cos(x().yaw) * m;
                Pose.eval(t, a.s(), a.pose); Melee.execution(a); float[] n = fist();
                if (n != null) {
                    if (System.getenv("FIST") != null && Stance.mark(x(), y(), t, false) != null && a.t < a.W + a.A + .05f) { float[] k = Stance.mark(x(), y(), t, false), q = y().posePts; System.out.printf("  t %.3f s %.2f w %.2f fist %.3f %.3f %.3f  mark %.3f %.3f %.3f  head %.3f %.3f %.3f mW %.2f arm %.2f shoulder %.3f %.3f%n", a.t, a.s(), Stance.weight(a), n[0], n[1], n[2], k[0], k[1], k[2], q[RD * 3], q[RD * 3 + 1], q[RD * 3 + 2], x().mW, len(p()), p()[1], p()[2]); }
                    if (a.prevStrike != null && a.t >= a.W && a.t <= a.W + a.A + .04f && a.hitPoint == null) {
                        float[] at = Melee.met(a, y(), a.prevStrike, n);
                        if (at != null) { float[] k = Stance.mark(x(), y(), t, false); if (k == null) k = new float[]{at[0], at[1], at[2], 0, 0, -1}; if (ELBOW) System.out.println("  hit"); Stance.blow(a, v, guard, k[3], k[5]); a.blocked = guard; a.hitPoint = t.limb == Technique.Limb.BOTH_HANDS ? at : new float[]{at[0] - k[3] * Stance.FIST, at[1] - k[4] * Stance.FIST, at[2] - k[5] * Stance.FIST, k[3], k[4], k[5]}; hitAt = a.t; said += String.format(java.util.Locale.ROOT, ", hit %.3f s at %.2f m", a.t, Math.hypot(y().x - x().x, y().z - x().z)); }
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
