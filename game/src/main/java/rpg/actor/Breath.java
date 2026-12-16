package rpg.actor;

import rpg.Rpg;

import java.util.HashMap;
import java.util.Map;

/**
 * (0.5.1, gamefixes: systems interconnected - the weather, the body and its exertion) Breath seen on the cold air. Out
 * under the sky when the air is near freezing (or snow is falling), everyone close by - the player, the townsfolk, the
 * horses and the cattle - breathes out a small pale cloud now and then: slow and even at rest, quick and heavy when
 * running or winded. A warm room, a mild day or the dead show none. Only drawn near the eye.
 */
public final class Breath {
    private final Rpg g;
    private final Map<Long, Double> next = new HashMap<>();
    private double sweepAt;
    /** Colder than this (C) the breath shows; how near the player (m) it is drawn; seconds between breaths at rest and when hard at it. */
    static final float BELOW = rpg.Tuning.f("weather.breathBelow", 5f), REACH = rpg.Tuning.f("weather.breathReach", 28f),
            CALM = rpg.Tuning.f("weather.breathCalm", 3.4f), HARD = rpg.Tuning.f("weather.breathHard", 1.3f);

    public Breath(Rpg g) { this.g = g; }

    /** How cold the air reads for breath, 0 (none) .. 1 (a hard frost): the air's temperature, and falling snow or sleet. */
    public float chill() {
        if (g.timeSystem == null || g.timeSystem.weather == null) return 0;
        var w = g.timeSystem.weather;
        float t = g.weatherSystem == null ? 12 : g.weatherSystem.temperature();
        float byTemp = Math.max(0, Math.min(1, (BELOW - t) / 8f + 0.25f * (t < BELOW ? 1 : 0)));
        return Math.max(byTemp, Math.min(1, w.snow * 1.5f + w.hail * 0.5f));
    }

    /** (the gallery's) Someone's next breath now. */
    public void due(long id) { next.put(id, g.time); }

    public void update(float dt) {
        if (g.fx == null || g.player == null) return;
        float chill = chill();
        if (chill <= 0.02f) { next.clear(); return; }
        double now = g.time;
        for (Actor a : g.actors()) {
            if (!a.alive || a.dummy) continue;
            if (a instanceof rpg.animal.Animal an && (an.species.h < 0.7f || an.baby || an.species.plan == rpg.animal.Species.Plan.BIRD)) continue;
            if (Math.abs(a.x - g.player.x) > REACH || Math.abs(a.z - g.player.z) > REACH) continue;
            if (a.swimMode == Swimming.SWIM) continue;
            Double at = next.get(a.id);
            if (at == null) { next.put(a.id, now + (a.id % 17) / 17.0 * CALM); continue; }
            if (now < at) continue;
            float speed = (float) Math.hypot(a.vx, a.vz), winded = 1 - Math.min(1, a.stamina / Math.max(1, a.maxStamina()));
            float effort = Math.min(1, Math.max(speed > 3.2f ? 1 : speed / 3.2f * 0.5f, winded * 1.4f));
            next.put(a.id, now + CALM + (HARD - CALM) * effort + (a.id % 7) * 0.05);
            float mx, my, mz, fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw);
            if (a instanceof rpg.animal.Animal an) {
                float s = an.scale();
                mx = a.x + fx * (an.species.w * 0.75f * s); mz = a.z + fz * (an.species.w * 0.75f * s); my = a.y + an.species.h * 0.72f * s;
            } else { mx = a.x + fx * 0.36f; mz = a.z + fz * 0.36f; my = a.eyeY() - 0.14f; }   // (just clear of the face)
            if (g.vox.skyLight((int) Math.floor(mx), (int) Math.floor(my), (int) Math.floor(mz)) < 0.6f) continue;   // (a warm room)
            g.fx.breath(mx, my, mz, fx, fz, a.vx, a.vz, 0.6f + chill * 0.4f, effort);
        }
        if (now > sweepAt) { sweepAt = now + 30; next.keySet().removeIf(id -> !(g.actor(id) instanceof Actor x) || !x.alive); }
    }
}
