package rpg.actor;

import rpg.Rpg;

/**
 * (0.5.1, gamefixes: systems interconnected - the weather, the body, the hearth) Clothes soaked through. Out under the
 * open sky in the rain (or falling snow, more slowly) a person's clothes take up the wet; a swim soaks them at once. Under
 * a roof they dry slowly, out in a dry day a little quicker, and at a fire several times quicker. A soaked figure is drawn
 * darker (the cloth gone dark with the wet), drips for a while after coming in out of it, and feels the cold sooner: the
 * arms are hugged in out in the open, and the hands go out to a fire even by day (AiSystem.carriage). Walking on wet
 * earth (grass, dirt, a muddy track) splashes the legs with mud, more the faster; it dries and flakes off over a while,
 * and wading washes it off. Out in a snowfall, snow settles on the head and shoulders and melts off indoors.
 */
public final class Soak {
    private final Rpg g;
    private double dripAt;
    /** Seconds of a full downpour to soak through; seconds to dry under a roof; how much quicker at a fire and out on a dry day. */
    static final float WET_TIME = rpg.Tuning.f("weather.soakSeconds", 75f), DRY_TIME = rpg.Tuning.f("weather.drySeconds", 300f),
            FIRE_DRY = rpg.Tuning.f("weather.fireDry", 5f), SUN_DRY = rpg.Tuning.f("weather.sunDry", 1.6f);
    /** How near the player (m) the people are kept (the rest are off away from the eye: dried, as if long since). */
    static final float REACH = rpg.Tuning.f("weather.soakReach", 64f);
    /** How fast mud is taken up (per metre walked on wet earth) and how long it takes to flake off (s). */
    /** Seconds of a heavy snowfall for a full cap of snow; seconds for it to melt under a roof. */
    static final float SNOW_SETTLE = rpg.Tuning.f("weather.snowSettleSeconds", 150f), SNOW_MELT = rpg.Tuning.f("weather.snowMeltSeconds", 45f);
    static final float MUD_RATE = rpg.Tuning.f("weather.mudPerMetre", 0.006f), MUD_TIME = rpg.Tuning.f("weather.mudSeconds", 600f);
    /** (0.5.2) Seconds for a full coat of rock dust to be shaken off, dry. */
    static final float DUST_TIME = rpg.Tuning.f("mining.dustSeconds", 900f);

    public Soak(Rpg g) { this.g = g; }

    public void update(float dt) {
        if (g.player == null || g.timeSystem == null || g.timeSystem.weather == null) return;
        var w = g.timeSystem.weather;
        float fall = w.rain + w.snow * 0.25f + w.hail * 0.3f;
        float day = rpg.ai.Stealth.daylight(g.state.hourOfDay());
        boolean drips = g.time >= dripAt;
        if (drips) dripAt = g.time + 0.35;
        for (Actor a : g.actors()) {
            if (a.dummy || a instanceof rpg.animal.Animal) continue;
            if (!a.alive) { a.wet = 0; continue; }
            if (Math.abs(a.x - g.player.x) > REACH || Math.abs(a.z - g.player.z) > REACH) { a.wet = 0; a.mud = 0; a.dust = 0; continue; }
            mud(a, w, dt);
            // (0.5.2) rock dust from the mine: rinsed off by rain on someone out in it or by the water, else shaken off in time
            if (a.dust > 0) {
                boolean openSky = g.vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.eyeY() + 1), (int) Math.floor(a.z)) > 0.6f;
                float wash = a.swimMode >= Swimming.WADE ? 0.5f : openSky && fall > 0.1f ? fall * 0.08f : 0;
                a.dust = Math.max(0, a.dust - dt * (wash + 1f / DUST_TIME));
            }
            if (a.swimMode >= Swimming.TREAD) { a.wet = 1; a.snowy = 0; continue; }
            boolean open = g.vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.eyeY() + 1), (int) Math.floor(a.z)) > 0.6f;
            // snow settling on the head and shoulders out in a snowfall (less on someone running), melting off under a
            // roof, at a fire or in the rain
            if (open && w.snow > 0.1f && w.rain < 0.2f) a.snowy = Math.min(1, a.snowy + w.snow * dt / SNOW_SETTLE * (Math.hypot(a.vx, a.vz) > 3.5f ? 0.4f : 1));
            else if (a.snowy > 0) a.snowy = Math.max(0, a.snowy - dt / SNOW_MELT * (warmAt(a) ? 4 : !open ? 1 : w.rain > 0.2f ? 3 : 0.25f));
            if (open && fall > 0.1f) { a.wet = Math.min(1, a.wet + fall * dt / WET_TIME); continue; }
            if (a.wet <= 0) continue;
            float rate = 1;
            if (warmAt(a)) rate = FIRE_DRY;
            else if (!open) rate = FIRE_DRY * 0.5f;   // (indoors: a heated building)
            else if (open && day > 0.5f && w.wetness < 0.3f) rate = SUN_DRY;
            a.wet = Math.max(0, a.wet - rate * dt / DRY_TIME);
            // in out of it, a few drops run off the hem and the sleeves for the first while
            if (drips && a.wet > 0.45f && g.fx != null && Math.abs(a.x - g.player.x) < 16 && Math.abs(a.z - g.player.z) < 16
                    && Math.floorMod(a.id + (long) (g.time * 3), 3) == 0) {
                double t = g.time * 1.7 + a.id;
                float side = (float) Math.sin(t) * 0.24f, fwd = (float) Math.cos(t * 1.3) * 0.12f;
                float fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw);
                g.fx.waterDrop(a.x + fx * fwd + fz * side, a.y + 0.55f + 0.35f * (float) Math.abs(Math.sin(t * 0.7)), a.z + fz * fwd - fx * side);
            }
        }
    }

    /** Mud up the legs: taken up walking on wet earth, washed off wading, flaking off as it dries. */
    private void mud(Actor a, astratto.weather.Weather w, float dt) {
        if (a.swimMode >= Swimming.WADE) { a.mud = Math.max(0, a.mud - dt * 0.6f); return; }
        float speed = (float) Math.hypot(a.vx, a.vz);
        float ground = Math.max(w.wetness, w.rain * 0.8f);
        if (speed > 0.5f && ground > 0.3f && a.riding == 0) {
            int below = g.vox.block((int) Math.floor(a.x), (int) Math.floor(a.y - 0.2f), (int) Math.floor(a.z));
            boolean open = g.vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.y + 1.2f), (int) Math.floor(a.z)) > 0.6f;
            if (open && rpg.world.Blocks.material(below) == rpg.world.Blocks.Material.EARTH) {
                a.mud = Math.min(1, a.mud + speed * dt * MUD_RATE * ground * (speed > 3.5f ? 1.6f : 1));
                return;
            }
        }
        if (a.mud > 0) a.mud = Math.max(0, a.mud - dt / MUD_TIME * (ground < 0.3f ? 1.5f : 0.5f));
    }

    /** Whether someone stands at a fire's warmth (holding the hands out to it, or near enough to one that is lit). */
    private boolean warmAt(Actor a) {
        if (a.warmHands > 0.3f) return true;
        for (float[] f : g.ai.fires()) if (Math.abs(f[0] - a.x) < 2.8f && Math.abs(f[1] - a.z) < 2.8f && Math.hypot(f[0] - a.x, f[1] - a.z) < 2.8f) return true;
        return false;
    }
}
