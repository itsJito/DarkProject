package rpg.objects;

import rpg.Rpg;

/**
 * (0.5.1, gamefixes: systems interconnected - death, time and the weather) Flies on the dead. A body left lying - a
 * townsperson's not yet taken up, or a beast's carcass not yet butchered - draws flies after a while in the warm: a few
 * dark specks darting in loops over it (drawn by Gfx.flies), more the longer it lies. The cold, the rain and the night keep them off; a body carried
 * away or buried takes them with it. Only drawn near the eye.
 */
public final class Flies {
    private final Rpg g;
    private double nextAt;
    /** Game minutes a body lies before the flies find it; how warm (C) it must be; how near the player (m) they are drawn. */
    static final float AFTER = rpg.Tuning.f("decay.fliesAfterMinutes", 45f), WARM = rpg.Tuning.f("decay.fliesAbove", 9f), REACH = rpg.Tuning.f("decay.fliesReach", 18f);

    public Flies(Rpg g) { this.g = g; }

    /** How many flies a body has now (0 none .. 1 a cloud), by how long it has lain and the air (-1: not dead). */
    public float swarm(double diedAt) {
        if (diedAt == -1 || g.timeSystem == null || g.timeSystem.weather == null) return 0;
        var w = g.timeSystem.weather;
        return swarm((g.time - diedAt) * g.cfg.minutesPerSecond, g.weatherSystem == null ? 14 : g.weatherSystem.temperature(),
                Math.max(w.rain, Math.max(w.snow, w.hail) * 6), rpg.ai.Stealth.daylight(g.state.hourOfDay()));
    }
    /** The same from the minutes lain, the air's temperature (C), what is falling (0..1) and the daylight (0..1). */
    public static float swarm(double lain, float temp, float falling, float daylight) {
        if (temp < WARM || falling > 0.3f || daylight < 0.3f || lain < AFTER) return 0;
        return (float) Math.min(1, (lain - AFTER) / (AFTER * 4)) * Math.min(1, (temp - WARM) / 8f + 0.35f);
    }

    /** The swarms near the eye this moment, for the renderer: {x, y, z (over the body), how many (0..1), a seed}. */
    public final java.util.List<float[]> near = new java.util.ArrayList<>();

    public void update(float dt) {
        if (g.player == null || g.time < nextAt) return;
        nextAt = g.time + 0.25;
        near.clear();
        for (var n : g.npcs) {
            if (n.alive || n.corpse == 0 && n.ragdoll == 0) continue;
            if (g.objects.get(n.corpse) instanceof Corpse c && c.heldBy != 0) continue;
            keep(n.x, n.y + 0.25f, n.z, swarm(n.diedAt), n.id);
        }
        if (g.animals != null) for (var a : g.animals.all()) {
            if (!a.carcass() || a.carriedBy != 0) continue;
            keep(a.x, a.y + a.species.h * a.scale() * 0.35f, a.z, swarm(a.diedAt), a.id);
        }
    }

    private void keep(float x, float y, float z, float k, long id) {
        if (k <= 0.02f || Math.abs(x - g.player.x) > REACH || Math.abs(z - g.player.z) > REACH) return;
        near.add(new float[]{x, y, z, k, Math.floorMod(id * 37, 1000) / 1000f});
    }
}
