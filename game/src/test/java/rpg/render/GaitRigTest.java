package rpg.render;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import rpg.actor.*;

/** Nobody's knee is meant to go off like a mousetrap. Every way of walking there is, at a walk and flat out. */
class GaitRigTest {
    @Test void kneesNeverSnapAtAnySpeed() {
        StringBuilder bad = new StringBuilder();
        for (Gait.Style style : Gait.Style.values()) for (float speed : new float[]{1.4f, 3.2f, 4.6f, 5.4f, 6.2f, 7f, 7.8f, 8.2f}) {
            Player a = new Player(1, "Runner"); Rig.State st = new Rig.State(); a.gaitStyle = style; a.grounded = true; a.running = speed > 3; a.sprinting = speed > 5; a.vz = 0;
            Rig rig = new Rig(); float dt = 1 / 60f; double t = 10; double worst = 0; int at = 0;
            float[][] p1 = null, p2 = null;
            for (int i = 0; i < 240; i++) {
                a.vz = Math.max(-speed, a.vz - (speed > 5 ? 8 : speed > 3 ? 12 : 14) * dt);   // off the mark, not dropped in at full tilt
                t += dt; a.z += a.vz * dt; rig.pose(a, st, dt, t, false);
                float[][] k = new float[2][];
                for (int s = 0; s < 2; s++) { float[] m = rig.seg[(s == 0 ? CharModel.Seg.R_LEG_LO : CharModel.Seg.L_LEG_LO).ordinal()]; k[s] = new float[]{m[12] * Body.PX, m[13] * Body.PX, m[14] * Body.PX}; }
                if (i > 3) for (int s = 0; s < 2; s++) {
                    double acc = 0; for (int c = 0; c < 3; c++) { double v = k[s][c] - 2 * p1[s][c] + p2[s][c]; acc += v * v; }
                    acc = Math.sqrt(acc) / (dt * dt); if (acc > worst) { worst = acc; at = i; }
                }
                p2 = p1; p1 = k;
            }
            System.out.printf("%-10s %.1f m/s  knee %4.0f m/s2 at %d%n", style, speed, worst, at);
            if (worst > 650) bad.append(style).append(' ').append(speed).append(": ").append(Math.round(worst)).append("; ");
        }
        assertEquals("", bad.toString());
    }
}
