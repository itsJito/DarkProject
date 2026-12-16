package dark.combat;

import dark.City;
import java.util.LinkedHashMap;
import java.util.Map;
import rpg.Rpg;

/**
 * Combat Focus (GDD 16.10): an optional ability unlocked by the Gunstore's range training. While on, the world runs at
 * 0.35 speed and the meter drains 20 units per real (unscaled) second; it regenerates 5 units per active second after 10
 * seconds without attacking or being hurt. Depletion, an invalid state or the player ends it. The weapon selector
 * suspends it (Hud.worldPace never multiplies the two scales).
 */
public final class Focus {
    public static final float MAX = 100, DRAIN = 20, SCALE = 0.35f, REGEN = 5, REGEN_DELAY = 10;
    private final Rpg g;
    private final City city;
    public boolean unlocked, active;
    public float meter = MAX;
    /** Unscaled seconds since the player last attacked or was hurt. */
    private float calm;
    private double lastHurtSeen = -1;

    public Focus(Rpg g, City city) { this.g = g; this.city = city; }

    /** The training is done: Focus is available from now on. */
    public void unlock() {
        if (unlocked) return;
        unlocked = true; meter = MAX;
        city.notices.post("Focus unlocked. Press " + key() + " in a fight to slow time while you aim.");
    }
    private String key() { return g.ui == null ? "Z" : g.ui.settings.values.label(rpg.Preferences.Action.FOCUS); }

    public void toggle() {
        if (active) { active = false; return; }
        if (!unlocked) { city.notices.post("You haven't learned Focus yet. The Gunstore runs range training."); return; }
        if (!allowed()) return;
        if (meter < 5) { city.notices.post("Focus is spent. It recovers after a while out of the fight."); return; }
        active = true;
    }

    /** Disabled while restrained, downed, in custody or in a modal interaction. */
    boolean allowed() {
        var p = g.player;
        return p.alive && p.ragdoll == 0 && city.law.state == dark.law.CityLaw.State.FREE && !g.law.inCustody(p) && (g.ui == null || !g.ui.paused());
    }

    /** The world's time scale Focus asks for (1 when off or suspended by the weapon selector). */
    public float scale() { return active && (g.ui == null || !g.ui.radialOpen()) ? SCALE : 1; }

    /** Called once per frame with the real (unscaled) frame time, only while the game is not paused. */
    public void update(float realDt) {
        var p = g.player;
        boolean hurt = p.cs.lastHurt != lastHurtSeen; lastHurtSeen = p.cs.lastHurt;
        boolean fought = hurt || p.cs.busy() || city.firearms.firedWithin(0.1);
        if (active) {
            if (!allowed()) active = false;
            else if (g.ui == null || !g.ui.radialOpen()) { meter = Math.max(0, meter - DRAIN * realDt); if (meter <= 0) { active = false; city.notices.post("Focus spent."); } }
        }
        calm = fought ? 0 : calm + realDt;
        if (!active && calm >= REGEN_DELAY) meter = Math.min(MAX, meter + REGEN * realDt);
    }

    public Map<String, Object> save() { Map<String, Object> m = new LinkedHashMap<>(); m.put("unlocked", unlocked); m.put("meter", (double) meter); return m; }
    public void load(Map<String, Object> m) {
        unlocked = Boolean.TRUE.equals(m.get("unlocked"));
        meter = m.get("meter") instanceof Number n ? Math.max(0, Math.min(MAX, n.floatValue())) : MAX;
        active = false;
    }
}
