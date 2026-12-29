package dark.ai;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;

/** What scared looks like on somebody: legs, a hiding place, down on the floor, or the nearest open door. Drawn once a scare, by weight, so a whole street doesn't bolt like one guy. */
public final class Flight {
    public enum Way { RUN, HIDE, COWER, INSIDE }
    /** Not hiding or going down with him this close, down no longer than this before the legs come back, and no door further than this (m, s, m). */
    private static final float CLOSE = 5, DOOR = 24;
    private static final double DOWN = 9, FORGET = 20;
    public static final class Plan { public Way way; public double since, last; public long from; public float x, z; dark.world.DevCity.Place place; }
    private final Rpg g;
    private final java.util.Map<Long, Plan> plans = new java.util.HashMap<>();
    public final int[] drawn = new int[Way.values().length];
    public Flight(Rpg g) { this.g = g; }
    public Plan of(Npc n) { return plans.get(n.id); }

    /** The way this one's going. Chris: he sticks with it. Nobody rethinks it every step with a gun going off. */
    public Plan plan(Npc n, float fx, float fz) {
        Plan p = plans.get(n.id); double off = Math.hypot(n.x - fx, n.z - fz);
        if (p != null && g.time >= p.last && g.time - p.last < FORGET) {
            p.last = g.time;
            if (p.way == Way.COWER && (off < CLOSE - 1 || g.time - p.since > DOWN)) p.way = Way.RUN;   // he walked right up to them, or the floor got boring
            if (p.way == Way.INSIDE && p.place.inside(fx, fz)) p.way = Way.RUN;                       // he came in after them. Jim's doors take it from here
            return p;
        }
        plans.values().removeIf(q -> Math.abs(g.time - q.last) > FORGET);
        p = new Plan(); p.since = p.last = g.time; p.from = n.fearOf; var t = dark.social.Temperament.of(n);
        float[] door = n.watch() || n.soldier || rpg.ai.AiSystem.crook(n) || dark.world.DevCity.placeAt(n.x, n.z) instanceof dark.world.DevCity.Place in && in.inside(n.x, n.z) ? null : g.city.smart.exits.into(n, fx, fz, DOOR);
        double run = 1, hide = off < CLOSE ? 0 : 1, in = door == null ? 0 : 1.5 - door[2] / DOOR;
        // soft ones fold, hard ones don't. And nobody goes down in front of a guy who's right there
        double cower = off < CLOSE || n.combatant() ? 0 : .25 + t.flee * (1 - t.bravery.factor) * 1.5;
        double r = g.roll(n.id * 31 + (long) g.time, 4109) * (run + hide + cower + in);
        p.way = (r -= run) < 0 ? Way.RUN : (r -= hide) < 0 ? Way.HIDE : (r -= cower) < 0 ? Way.COWER : Way.INSIDE;
        if (p.way == Way.INSIDE) { p.x = door[0]; p.z = door[1]; p.place = dark.world.DevCity.placeAt(door[0], door[1]); if (p.place == null) p.way = Way.RUN; }
        drawn[p.way.ordinal()]++; plans.put(n.id, p); return p;
    }
    /** Put one on somebody, for the checks. */
    public void set(Npc n, Way way) { Plan p = plans.computeIfAbsent(n.id, k -> new Plan()); p.way = way; p.since = p.last = g.time; }
}
