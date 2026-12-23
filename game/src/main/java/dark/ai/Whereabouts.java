package dark.ai;

import dark.City;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * Where somebody ought to be right now, going by the clock and their routine: in bed, at work or out for the evening.
 * A load uses it to put the town back on its feet, because where they were standing last time wasn't worth a damn.
 */
public final class Whereabouts {
    private final Rpg g;
    private final City city;
    /** Spots already handed out, so two people don't wake up inside each other. */
    private final List<float[]> taken = new ArrayList<>();

    public Whereabouts(Rpg g, City city) { this.g = g; this.city = city; }

    public float[] now(Npc n) {
        Routine r = n.routine;
        double hour = g.state.hourOfDay();
        if (r == null || city.military.enlisted(n.id)) return at(n.postX, n.postY, n.postZ);   // the garrison's hour already set their post
        if (r.visitor != null && r.schedule == Routine.Schedule.IDLE) return new float[]{r.postX, r.postY, r.postZ};
        if (r.bedtime(hour)) return at(n.homeX, n.homeY, n.homeZ);
        if (r.onShift(hour)) return new float[]{r.postX, r.postY, r.postZ};
        // nobody's down the park at half six in the morning. they're at home, looking for their other shoe
        if (hour < 11) return at(n.homeX, n.homeY, n.homeZ);
        return city.life.evening(n);
    }
    private static float[] at(float x, float y, float z) { return new float[]{x, Float.isNaN(y) ? rpg.world.Ground.at(x, z) : y, z}; }

    /** Stands them there, or on the nearest clear floor in sight of it. */
    public void place(Npc n) { place(n, now(n)); }
    public void place(Npc n, float[] want) {
        g.loadingStep();
        float[] spot = clear(want);
        taken.add(spot);
        g.teleport(n, spot[0], spot[1], spot[2]);
    }

    private float[] clear(float[] want) {
        for (int ring = 0; ring <= 10; ring++) {
            int around = ring == 0 ? 1 : 6 + ring * 2;
            for (int k = 0; k < around; k++) {
                double angle = k * Math.PI * 2 / around + ring;
                float x = want[0] + (float) Math.cos(angle) * ring * 0.8f, z = want[2] + (float) Math.sin(angle) * ring * 0.8f;
                if (!g.vox.navigation.validPoint(x, want[1], z, d -> true) || crowded(x, want[1], z)) continue;
                // same room, not the far side of somebody's wall
                if (ring > 0 && !g.vox.sight(want[0], want[1] + 1.6f, want[2], x, want[1] + 1.6f, z)) continue;
                return new float[]{x, want[1], z};
            }
        }
        return want;
    }
    private boolean crowded(float x, float y, float z) {
        for (float[] t : taken) if (Math.abs(t[1] - y) < 1.5f && Math.hypot(t[0] - x, t[2] - z) < 1.3) return true;
        return false;
    }
}
