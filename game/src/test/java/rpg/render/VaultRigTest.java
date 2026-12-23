package rpg.render;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import rpg.actor.*;

/** Out of a window at a run: the legs have to get over the sill without going off like party poppers. */
class VaultRigTest {
    private static float ease(float k) { return k * k * (3 - 2 * k); }
    private static float mix(float a, float b, float k) { return a + (b - a) * k; }

    @Test void legsSwingOverASill() {
        double worst = 0; String where = ""; int back = 0;
        for (float drop : new float[]{0}) for (float speed : new float[]{0, 3.2f, 5}) {
            Player a = new Player(1, "Jumper"); Rig.State st = new Rig.State(); Rig rig = new Rig();
            float dt = 1 / 60f; double t = 10; a.grounded = true; a.running = speed > 2; a.y = 0; a.vz = -speed;
            float[][][] was = new float[2][][]; int frame = 0;
            for (int i = 0; i < 60; i++) { t += dt; a.z -= speed * dt; rig.pose(a, st, dt, t, false); frame = track(rig, a, was, frame); }
            float hx = a.x, hz = a.z - .42f;
            var an = new Traversal.Anchor(hx, 1, hz, 0, 1, hx, hz - 1.5f, 1, 0, true);
            var m = new Traversal.Motion(); m.anchor = an; m.startX = a.x; m.startY = 0; m.startZ = a.z;
            m.hangX = hx; m.hangZ = hz + a.radius + .04f; m.hangY = 0; m.duration = .95f; m.reachEnd = .18f; m.hangEnd = .24f; m.mantleEnd = .62f; m.began = t;
            a.traversal = m; a.grounded = false; a.vz = 0;
            for (int i = 0; i < 120; i++) {
                t += dt;
                if (a.traversal != null) {
                    float p = m.progress = Math.min(1, m.progress + dt / m.duration), x = m.hangX, y = 0, z = m.hangZ, oz = hz - .5f, peak = 1 - .42f;
                    if (p < m.reachEnd) { float k = ease(p / m.reachEnd); z = mix(m.startZ, m.hangZ, k); }
                    else if (p >= m.hangEnd && p < m.mantleEnd) { m.phase = Traversal.Phase.MANTLE; float k = ease((p - m.hangEnd) / (m.mantleEnd - m.hangEnd)); z = mix(m.hangZ, oz, k); y = mix(0, peak, (float) Math.sin(k * Math.PI / 2)); }
                    else if (p >= m.mantleEnd) { m.phase = Traversal.Phase.EXIT; float k = ease((p - m.mantleEnd) / (1 - m.mantleEnd)); z = mix(oz, an.landZ(), k); y = mix(peak, 0, k * k); }
                    a.x = x; a.y = y; a.z = z;
                    if (p >= 1) { a.traversal = null; a.grounded = true; a.vz = -speed; }
                } else a.z += a.vz * dt;
                rig.pose(a, st, dt, t, false);
                float[] hip = at(rig, CharModel.Seg.L_LEG_UP), knee = at(rig, CharModel.Seg.L_LEG_LO);
                double[] acc = accel(rig, a, was); frame++;
                String s = String.format("%.1f m/s frame %d p %.2f", speed, i, a.traversal == null ? 1 : m.progress);
                if (System.getenv("VAULT") != null) { float[] R = at(rig, CharModel.Seg.R_LEG_UP), K = at(rig, CharModel.Seg.R_LEG_LO); float[] w = st.footWas[0]; System.out.printf("%s y %.2f z %.2f knees %5.0f %5.0f  hip %.1f %.1f knee %.1f %.1f %.1f foot %.1f %.1f %.1f%n", s, a.y, a.z, acc[0], acc[1], R[1]/Body.PX, R[2]/Body.PX, K[0]/Body.PX, K[1]/Body.PX, K[2]/Body.PX, w[0], w[1], w[2]); }
                for (int k = 0; k < 2; k++) if (acc[k] > worst) { worst = acc[k]; where = (k == 0 ? "right" : "left") + " knee, " + s; }
            }
        }
        System.out.printf("worst %.0f m/s2: %s%n", worst, where);
        assertTrue(worst < 650, "knees snap at " + Math.round(worst) + ": " + where);
    }
    private static float[] at(Rig r, CharModel.Seg s) { float[] m = r.seg[s.ordinal()]; return new float[]{m[12] * Body.PX, m[13] * Body.PX, m[14] * Body.PX}; }
    private static int track(Rig r, Actor a, float[][][] was, int n) { accel(r, a, was); return n + 1; }
    /** Knees in the world: facing north, so the figure's own axes will do. */
    private static double[] accel(Rig r, Actor a, float[][][] was) {
        double[] out = new double[2];
        for (int k = 0; k < 2; k++) {
            float[] p = at(r, k == 0 ? CharModel.Seg.R_LEG_LO : CharModel.Seg.L_LEG_LO); p[1] += a.y; p[2] += a.z; p[0] += a.x;
            if (was[k] == null) { was[k] = new float[][]{p, p}; continue; }
            double q = 0; for (int c = 0; c < 3; c++) { double v = p[c] - 2 * was[k][0][c] + was[k][1][c]; q += v * v; }
            out[k] = Math.sqrt(q) * 3600; was[k][1] = was[k][0]; was[k][0] = p;
        }
        return out;
    }
}
