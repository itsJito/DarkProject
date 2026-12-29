package dark.smart;

import static astratto.bridge.AstrattoNative.MOVER_POSED;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.item.ItemStack;
import rpg.objects.Furniture;

/**
 * Two people, one handover, one clock. They look, the second one steps in to the right distance, both hands go out to the
 * same spot, and it changes owner in the frame they touch. Either of them drops out: it stays with whoever had it.
 */
public final class Exchange {
    /** Chris: David, Simon, this is the only thing you call. Goods null and cash false: that hand's empty. */
    public record Held(ItemStack goods, boolean cash) { public static final Held CASH = new Held(null, true), NOTHING = new Held(null, false); public static Held of(ItemStack s) { return new Held(s.copyWhole(), false); } }
    /** Eyes first (s), how far apart they stand with nothing between them (m), when it lands (s after the hands start). */
    private static final float LOOK = .3f, APART = .95f, LANDS = Actor.Reach.GIVE.contact + .1f, STEP = 1.2f, SHORT = .035f;
    private static final class Pair {
        final Actor lead, with; final Held his, theirs; final BooleanSupplier lands; final Runnable off; final boolean across; final double began; final float x, z;
        double hands = -1; boolean landed; float nearest = 9;
        Pair(Actor lead, Actor with, Held his, Held theirs, BooleanSupplier lands, Runnable off, boolean across, double now) { this.lead = lead; this.with = with; this.his = his; this.theirs = theirs; this.lands = lands; this.off = off; this.across = across; began = now; x = lead.x; z = lead.z; }
    }
    /** For the checks: when the hands started, when it landed, how far apart the hands were (m), how close the bodies got (m). */
    public record Log(Actor lead, Actor with, double looked, double hands, double landed, float gap, float bodies, boolean done) {}
    public Log last;
    private final Rpg g; private final List<Pair> pairs = new ArrayList<>();
    Exchange(Rpg g) { this.g = g; }

    public boolean on(Actor a) { for (Pair p : pairs) if (p.lead == a || p.with == a) return true; return false; }
    private boolean fit(Actor a, double since) { return a.alive && !a.reacting && a.ragdoll == 0 && a.restraint == 0 && a.carryBody == 0 && a.cs.lastHurt <= since && !(a instanceof Npc n && (!n.loaded || n.fightTarget != 0 || n.fearOf != 0)); }
    /**
     * The first one stays put, the second one comes to him (so the player's always first). What's in whose hand, what
     * happens when it lands (false: it didn't), and what happens if it never does. False: they can't, and nothing's been done.
     */
    public boolean start(Actor lead, Actor with, Held his, Held theirs, BooleanSupplier lands, Runnable off) {
        double d = lead.distTo(with); if (on(lead) || on(with) || !fit(lead, g.time) || !fit(with, g.time) || d > 2.6 || Math.abs(lead.y - with.y) > .6) return false;
        // over a counter they stay on their own sides of it
        Pair p = new Pair(lead, with, his, theirs, lands, off, between(lead, with), g.time);
        if (!p.across && d > .1 && !g.vox.navigation.validLeg(with.x, with.y, with.z, lead.x + (with.x - lead.x) / (float) d * APART, lead.y, lead.z + (with.z - lead.z) / (float) d * APART, q -> q.open)) return false;
        pairs.add(p); return true;
    }
    private boolean between(Actor a, Actor b) { for (var o : g.objects.near(a.x, a.z, 3)) if (o instanceof Furniture f && f.kind == Furniture.Kind.COUNTER && f.exists()) for (float k = .25f; k < .8f; k += .25f) { float x = a.x + (b.x - a.x) * k, z = a.z + (b.z - a.z) * k; if (x > f.x0 && x < f.x1 + 1 && z > f.z0 && z < f.z1 + 1) return true; } return false; }

    void update(float dt) {
        for (Pair p : List.copyOf(pairs)) {
            double d = p.lead.distTo(p.with); p.nearest = Math.min(p.nearest, (float) d);
            if (!fit(p.lead, p.began) || !fit(p.with, p.began) || d > 2.8 || p.lead.distTo(p.x, p.z) > .4 || g.time - p.began > 5) { drop(p); continue; }
            float to = (float) Math.atan2(p.lead.x - p.with.x, p.lead.z - p.with.z); boolean square = turn(p.lead, to, dt) & turn(p.with, Actor.wrap(to + (float) Math.PI), dt);
            if (p.lead instanceof Npc n) { n.lookAt = p.with.id; n.lookUntil = g.time + .5; } if (p.with instanceof Npc n) { n.lookAt = p.lead.id; n.lookUntil = g.time + .5; }
            if (p.hands < 0) {
                boolean there = p.across || Math.abs(d - APART) < .03;
                if (!there && p.with instanceof Npc n && d > .1) { float s = (float) Math.clamp(d - APART, -STEP * dt, STEP * dt), ux = (float) ((p.lead.x - n.x) / d), uz = (float) ((p.lead.z - n.z) / d); place(n, n.x + ux * s, n.z + uz * s, ux * Math.signum(s) * STEP, uz * Math.signum(s) * STEP); }
                else for (Actor a : new Actor[]{p.lead, p.with}) if (a instanceof Npc n) place(n, n.x, n.z, 0, 0);
                if (!there || !square || g.time - p.began < LOOK) continue;
                // one spot between the two of them, chest height on the shorter one, over the counter if there is one
                float x = (p.lead.x + p.with.x) / 2, z = (p.lead.z + p.with.z) / 2, y = Math.min(p.lead.chestY(), p.with.chestY()) - .12f, ux = (float) ((p.with.x - p.lead.x) / d), uz = (float) ((p.with.z - p.lead.z) / d);
                p.hands = g.time; reach(p.lead, p.his, x - ux * SHORT, y, z - uz * SHORT); reach(p.with, p.theirs, x + ux * SHORT, y, z + uz * SHORT); continue;
            }
            for (Actor a : new Actor[]{p.lead, p.with}) if (a instanceof Npc n) place(n, n.x, n.z, 0, 0);
            double t = g.time - p.hands;
            if (!p.landed && t >= LANDS) {
                if (!p.lands.getAsBoolean()) { back(p); log(p, -1); end(p); continue; }
                p.landed = true; log(p, g.time); hold(p.lead, p.theirs); hold(p.with, p.his);
            }
            if (t >= Actor.Reach.GIVE.end) end(p);
        }
    }
    private void log(Pair p, double landed) { last = new Log(p.lead, p.with, p.began, p.hands, landed, (p.lead.grabMissPx + p.with.grabMissPx) * rpg.actor.Body.PX + SHORT * 2, p.nearest, landed >= 0); }
    private void reach(Actor a, Held h, float x, float y, float z) { if (a.using(g.time) > 0) a.letGo(g.time); a.reach(g.time, Actor.Reach.GIVE, x, y, z); hold(a, h); }
    private static void hold(Actor a, Held h) { a.passing = h.goods; a.passingCash = h.cash; }
    /** Both hands back from wherever they'd got to, each with what it came with. */
    private void back(Pair p) { for (Actor a : new Actor[]{p.lead, p.with}) if (a.reachKind == Actor.Reach.GIVE && g.time - a.grabAt < Actor.Reach.GIVE.release) { float in = (float) Math.clamp((g.time - a.grabAt) / Actor.Reach.GIVE.contact, 0, 1); a.grabAt = g.time - Actor.Reach.GIVE.release - (1 - in) * (Actor.Reach.GIVE.end - Actor.Reach.GIVE.release); } }
    private void drop(Pair p) { back(p); boolean had = p.landed; if (!had) log(p, -1); end(p); if (!had && p.off != null) p.off.run(); }
    private void end(Pair p) { pairs.remove(p); for (Actor a : new Actor[]{p.lead, p.with}) if (a instanceof Npc n) { n.nextThink = 0; if (n.body != 0 && !n.reacting) g.game.commands().moverInput(n.body, 0, 0, 0, 0, 14, 0); } }
    private static boolean turn(Actor a, float yaw, float dt) { float by = Actor.wrap(yaw - a.yaw); a.yaw = Actor.wrap(a.yaw + Math.clamp(by, -6 * dt, 6 * dt)); if (a instanceof Npc n) n.wantYaw = a.yaw; return Math.abs(by) < .12f; }
    private void place(Npc a, float x, float z, float vx, float vz) { a.x = x; a.z = z; a.vx = vx; a.vz = vz; if (a.body == 0) return; g.game.commands().moverPlace(a.body, x, a.y, z, vx, 0, vz); g.game.commands().moverInput(a.body, 0, 0, 0, 0, 14, MOVER_POSED); }
    void clear() { pairs.clear(); }
}
