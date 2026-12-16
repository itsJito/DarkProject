package rpg.objects;

import java.util.List;
import java.util.Map;
import rpg.actor.Actor;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.Rpg;
import rpg.interact.WorldObject;

/**
 * A fire someone lit (a campfire, a trash-can blaze, a set fire): it lights and warms its surroundings, people gather to
 * it, and it burns out after a time that grows with what was burnt. Rain beats it down. When it goes out it leaves nothing.
 */
public final class Fire extends WorldObject {
    public double outAt;
    private double emitAt;
    private boolean attributed = true, marked;
    /** (0.5.1) The clock last seen (game minutes) and how long a downpour has been beating on the fire (s). */
    private double lastMinutes = -1;
    private float drench;
    /** Extra minutes of burning a full rain takes off each minute; the seconds of a downpour that put a fire out. */
    static final float RAIN_BURN = rpg.Tuning.f("weather.rainBurn", 1.5f), DROWN = rpg.Tuning.f("weather.fireDrown", 25f);
    /** The fire's own cell, marked as a hazard for routes while it burns (Blocks.EMBERS) and cleared when it goes out. */
    private void mark(Rpg g, boolean on) {
        int bx = (int) Math.floor(x), by = (int) Math.floor(y + 0.1f), bz = (int) Math.floor(z);
        int now = g.vox.block(bx, by, bz);
        if (on && now == rpg.world.Blocks.AIR) { g.setBlock(bx, by, bz, rpg.world.Blocks.EMBERS); marked = true; }
        else if (!on && now == rpg.world.Blocks.EMBERS) g.setBlock(bx, by, bz, rpg.world.Blocks.AIR);
    }
    public void retireAttribution() { attributed = false; }

    public Fire(long id, float x, float y, float z, double outAt, long owner) {
        super(id, "fire", "Fire", x, y, z);
        this.outAt = outAt;
        this.owner = owner;
    }

    public void update(Rpg g, float dt) {
        if (removed) return;
        if (!marked && g.state.minutes < outAt) mark(g, true);
        if (g.state.minutes >= outAt) {
            removed = true;
            mark(g, false);
            g.state.commit("FireBurntOut", 0, id, jurisdiction(), 0, "at " + (int) x + "," + (int) z);
            if (g.fx != null) g.fx.puff(x, y, z);
            return;
        }
        // (0.5.1, gamefixes: systems interconnected - weather and fire) a fire under the open sky burns down faster in
        // the rain and is put out by a downpour that keeps on; under a roof or an overhang it burns as it would
        var w = g.timeSystem == null ? null : g.timeSystem.weather;
        float rain = w == null ? 0 : Math.max(w.rain, w.snow * 0.5f);
        if (rain > 0.15f && g.vox.skyLight((int) Math.floor(x), (int) Math.floor(y + 1.2f), (int) Math.floor(z)) > 0.7f) {
            double minutes = lastMinutes < 0 ? 0 : Math.max(0, g.state.minutes - lastMinutes);
            outAt -= minutes * rain * RAIN_BURN;
            drench = rain > 0.6f ? drench + dt * rain : Math.max(0, drench - dt);
            if (drench > DROWN) {
                outAt = g.state.minutes;
                g.state.commit("FireDoused", 0, id, jurisdiction(), 0, "the rain");
                if (g.fx != null) { g.fx.puff(x, y + 0.3f, z); g.fx.puff(x, y + 0.7f, z); }
            }
        } else drench = Math.max(0, drench - dt);
        lastMinutes = g.state.minutes;
        if (g.time >= emitAt) { emitAt = g.time + 0.5; g.chemistry.emit(attributed ? g.actor(owner) : null, astratto.bridge.AstrattoNative.CHEM_FIRE, x, y + 0.3f, z, 1, 1, 0.6f); }
    }


    @Override public String label() { return "Fire"; }
    @Override public List<Option> options(Rpg g, Actor a) { return List.of(Option.on("stamp", "Stamp out", 5, 1.8f)); }
    /** Stamping a fire out: it is out at once, a puff of smoke and ash, the hazard cell cleared on the next tick. */
    @Override public Result perform(Rpg g, Actor a, String action, long req) {
        if (!action.equals("stamp") || removed) return Result.no("You can't do that.");
        if (a.distTo(x, z) > 2.2f) return Result.no("Get closer to stamp it out.");
        outAt = g.state.minutes;
        g.state.commit("FireStampedOut", a.id, id, jurisdiction(), req, a.name + " stamped it out");
        if (g.fx != null) { g.fx.puff(x, y + 0.2f, z); g.fx.puff(x, y + 0.5f, z); }
        return Result.ok();
    }

    @Override public void load(Rpg g, Map<String,Object> saved) {
        super.load(g,saved); attributed=astratto.util.Json.bool(saved,"attributed",true);
    }

    @Override public Map<String, Object> save() { Map<String, Object> m = super.save(); m.put("x", x); m.put("y", y); m.put("z", z); m.put("outAt", outAt); m.put("attributed",attributed); return m; }
}
