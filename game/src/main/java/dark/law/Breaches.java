package dark.law;

import dark.City;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.AiSystem;
import rpg.ai.Npc;
import rpg.objects.Door;

/**
 * Breaching, worked out on the spot for whatever door is in the way - nothing about buildings is written down here.
 * An officer whose target is somewhere they can't get to works out whether one locked door is all that's stopping
 * them (no route as things are, a route if that one door gave). If it is, they stack on it: everyone of theirs who
 * ends up at the same door lines up on its hinge and handle sides, outside, and says so; the one carrying a shotgun
 * takes the breach (anyone of a breaching force otherwise, by ram); the call goes up, a beat, the door goes, and in
 * they go. Patrol don't force doors: they hold it and call for tactical. Soldiers blow it.
 */
public final class Breaches {
    /** How long a stack waits for a second body before the one there goes on their own (tactical only). */
    static final double ALONE_AFTER = 15;
    /** How long a "this door blocks me" verdict holds before it's worked out again (route searches aren't free). */
    static final double RECHECK = 2;
    /** One door goes, the other one's got this long to go with it (s). */
    static final double TOGETHER = 9;
    /** How long somebody shuffles about for his exact place on the wall before where he is will do (s). */
    static final double SQUEEZE = 4;

    public static final class Breach {
        final Map<Long, Double> due = new HashMap<>();
        public final Door door;
        /** Along the wall, and out of it toward the side the stack is on. */
        final float ax, az, ox, oz;
        public final Set<Long> team = new LinkedHashSet<>(), stacked = new LinkedHashSet<>();
        public long breacher, knocker;
        public final double started;
        public double calledAt = -1, goAt = -1, openedAt = -1;
        public boolean open, tacticalCalled;
        public String how = "";
        /** When the breacher got to work on it; the charge is on the door from {@link #setAt}. */
        public double actAt = -1, setAt = -1;
        int raps;
        /** Where people can actually stand for it. Worked out once. */
        List<float[]> places;
        final Map<Long, Integer> place = new HashMap<>();
        float fromX, fromY, fromZ;
        public float[] chargeAt() { return new float[]{door.x + ox * .09f, door.floor + 1.15f, door.z + oz * .09f, (float) Math.atan2(ox, oz)}; }
        Breach(Door door, float ax, float az, float ox, float oz, double started) { this.door = door; this.ax = ax; this.az = az; this.ox = ox; this.oz = oz; this.started = started; }
    }

    private final Rpg g;
    private final City city;
    public final Map<Long, Breach> byDoor = new HashMap<>();
    private final Map<Long, Double> checkedAt = new HashMap<>();
    private final Map<Long, Long> blocking = new HashMap<>();
    /** Counters for the checks. */
    public int breaches, stacks, tacticalCalls;
    public final List<String> calls = new ArrayList<>();

    public Breaches(Rpg g, City city) { this.g = g; this.city = city; }

    /**
     * Called by the fight logic for anyone in a uniform: true while this person is busy with a door between them and
     * their target (stacking, waiting on the call, holding it for tactical), false when there's no door in it.
     */
    public boolean hold(Npc n, Actor foe) {
        if (foe == null || !foe.alive) return false;
        // he's in the open or he's shooting: that comes before anybody's place on a wall
        if (city.raids.line(n) != null && (!city.raids.inside(foe.x, foe.z) || foe instanceof Npc s && city.policeArms.firedRecently(s))) return false;
        return hold(n, foe.x, foe.y, foe.z);
    }
    /** The same for a place: where a dangerous suspect was last seen, with a locked door between it and them. */
    public boolean hold(Npc n, float x, float y, float z) {
        if (Command.force(g, n) == null) return false;
        // the one who put the door in gets the hell out of it: back to the wall, the others go past
        for (Breach o : byDoor.values()) if (o.open && o.breacher == n.id && g.time - o.openedAt < CLEAR_DOOR) {
            float[] s = aside(o); g.ai.combatGoal(n, s[0], s[1]); n.lastOutcome = "clear of the door"; return true;
        }
        // nose against the wood there's no route left to work it out from: once he's been picked, it's his door till it's down
        Door d = null;
        for (Breach o : byDoor.values()) if (!o.open && o.breacher == n.id && o.calledAt >= 0 && !o.door.removed) d = o.door;
        if (d == null) d = city.raids.line(n);
        if (d == null) d = blockingDoor(n, x, y, z);
        if (d == null) { leave(n); return false; }
        Breach b = byDoor.get(d.id);
        if (b == null || b.open && !d.locked) {
            if (b != null && b.open) return false;
            b = start(d, n);
        }
        if (b.open) return false;
        b.team.add(n.id);
        if (b.actAt < 0 || n.id != b.breacher) carry(b, n);
        // he's down, or gone off somewhere: somebody else's turn
        if (b.calledAt >= 0 && b.actAt < 0 && g.time - b.calledAt > 6) { b.stacked.remove(b.breacher); b.team.remove(b.breacher); b.breacher = 0; b.calledAt = -1; b.team.add(n.id); }
        boolean mine = b.calledAt >= 0 && n.id == b.breacher;
        float[] spot = mine && (b.setAt < 0) ? front(b) : spot(b, n);
        if (mine && b.setAt < 0) {
            // up to the door itself, square on
            n.wantYaw = (float) Math.atan2(b.ox, b.oz);
            double short1 = Math.hypot(n.x - spot[0], n.z - spot[1]);
            // never got there: no swinging at thin air from across the yard, somebody nearer has it
            if (b.actAt < 0 && short1 > STEP_IN && g.time - b.calledAt >= 3.5) {
                b.stacked.remove(n.id); b.team.remove(n.id); b.breacher = 0; b.calledAt = -1; n.ramUntil = -99;
                Npc near = null;
                for (long id : b.team) if (g.actor(id) instanceof Npc m && m.alive && (near == null || m.distTo(d.x, d.z) < near.distTo(d.x, d.z))) near = m;
                b.team.add(n.id);
                if (near != null) near.ramUntil = g.time + 90;
                n.lastOutcome = "passed it to somebody nearer the " + d.name;
                g.ai.combatGoal(n, spot[0], spot[1]);
                return true;
            }
            if (b.actAt < 0 && short1 > 0.22 && g.time - b.calledAt < 3.5) { g.ai.combatGoal(n, spot[0], spot[1]); n.lastOutcome = "going up to the " + d.name; return true; }
            if (b.actAt < 0) act(b, n);
            g.ai.desire(n, AiSystem.A_HOLD);
            n.lastOutcome = "breaching the " + d.name;
            return true;
        }
        if (mine && b.how.equals("charge")) {   // it's lit. Nobody stands there and admires it
            float[] s = safe(b);
            if (Math.hypot(n.x - s[0], n.z - s[1]) > .4) { g.ai.combatGoal(n, s[0], s[1]); n.lastOutcome = "getting clear of the charge"; } else { g.ai.desire(n, AiSystem.A_HOLD); n.lastOutcome = "clear of the charge"; }
            return true;
        }
        double since = g.time - b.due.computeIfAbsent(n.id, k -> g.time);
        // some bastard put a planter where he's meant to stand: near enough
        boolean nearEnough = since > SQUEEZE && n.distTo(d.x, d.z) < 3.2 && Math.hypot(n.vx, n.vz) < .3;
        if (Math.hypot(n.x - spot[0], n.z - spot[1]) > 0.7 && !nearEnough) {
            // by the route, not the crow: the engine's own way there goes through whatever door happens to be open
            if (city.raids.line(n) != null) g.ai.brain().travel(n, spot[0], d.floor, spot[1], true, .3f); else g.ai.combatGoal(n, spot[0], spot[1]);
            n.lastOutcome = "stacking up on the " + d.name;
            return true;
        }
        g.ai.desire(n, AiSystem.A_HOLD);
        n.wantYaw = (float) Math.atan2(-(d.x - n.x), -(d.z - n.z));
        if (b.stacked.add(n.id)) {
            stacks++;
            // on a warrant nobody opens their mouth on the wall. That's the whole point of the wall
            if (b.stacked.size() > 1 && !city.raids.waiting(n)) say(b, n, pick(n, "Stacked!", "On you.", "Ready.", "Set."));
        }
        boolean canBreach = false;
        for (long id : b.team) if (g.actor(id) instanceof Npc m && m.alive && Command.force(g, m) != null && Command.force(g, m).breaches) canBreach = true;
        if (!canBreach) {
            // patrol hold the door and get the people who can open it
            if (!b.tacticalCalled) { b.tacticalCalled = true; tacticalCalls++; say(b, n, Command.Force.PATROL.lockedCall); g.state.commit("TacticalRequested", n.id, 0, DevCity.CITY, 0, d.name); }
            n.lastOutcome = "holding the locked " + d.name + " for tactical";
            return true;
        }
        // a warrant: nobody touches the door till it's been knocked on and they've been told
        if (city.raids.waiting(n)) { n.lastOutcome = "stacked on the " + d.name + ", waiting for the word"; return true; }
        if (b.calledAt < 0) {
            int near = 0;
            for (long id : b.team) if (g.actor(id) instanceof Npc m && m.alive && m.distTo(d.x, d.z) < 20) near++;
            boolean ready = b.stacked.size() >= Math.min(2, near) && ramHere(b) || justGone(b) || g.time - b.started > ALONE_AFTER;
            if (!ready) { n.lastOutcome = "stacked on the " + d.name + ", waiting for the team"; return true; }
            b.breacher = breacher(b);
            Npc br = g.actor(b.breacher) instanceof Npc m ? m : n;
            Command.Force bf = Command.force(g, br);
            boolean shotgun = bf != Command.Force.MILITARY && carriesShotgun(br) && city.policeArms.shotgun(br);
            b.how = bf == Command.Force.MILITARY ? "charge" : shotgun ? "shotgun" : "ram";
            say(b, br, b.how.equals("shotgun") ? "Shotgun breach!" : bf.lockedCall);
            b.calledAt = g.time;
            if (!shotgun) city.policeArms.stowFor(br);
        }
        n.lastOutcome = b.open ? "going in" : "stacked on the " + d.name + ", waiting for the breach";
        return !b.open;
    }

    /** The door this one last worked out was stopping them, for the logs. */
    public String inTheWay(Npc n) { Long id = blocking.get(n.id); Door d = id == null || id == 0 ? null : door(id); return d == null ? "nothing" : d.name; }
    /** Each step of the door question for one person and one place, for the logs. */
    public String why(Npc n, float x, float y, float z) {
        var nav = g.vox.navigation;
        StringBuilder sb = new StringBuilder(String.format("from y %.2f to y %.2f, sight %s, floor there %s", n.y, y, g.vox.sight(n.x, n.eyeY(), n.z, x, y + 1.2f, z), nav.validPoint(x, y, z, d -> true)));
        int[] shut = nav.route(n.x, n.y, n.z, x, y, z, d -> !d.locked || d.keeps(n.id), false, n.id, null, g.time);
        sb.append(shut == null ? ", no way as it is" : ", a way already (" + shut.length + ")");
        for (Door c : g.objects.doors()) if (!c.removed && Math.hypot(c.x - x, c.z - z) < 22)
            sb.append(String.format("; %s %s%s keeps %s: %s", c.name, c.locked ? "locked" : "unlocked", c.open ? " open" : "", c.keeps(n.id), nav.route(n.x, n.y, n.z, x, y, z, d -> !d.locked || d == c || d.keeps(n.id), false, n.id, null, g.time) == null ? "no" : "yes"));
        return sb.toString();
    }
    /** Whether this person is part of a stack right now (other tactics leave them be). */
    public boolean stacking(Npc n) { for (Breach b : byDoor.values()) if (!b.open && b.team.contains(n.id)) return true; return false; }

    /**
     * The one door in the way, or null. Worked out from the routes, not a list: no way to the target as doors stand,
     * and a way once a single locked door near them would give. Rechecked every couple of seconds.
     */
    Door blockingDoor(Npc n, float x, float y, float z) {
        Double at = checkedAt.get(n.id);
        if (at != null && g.time - at < RECHECK) { Long id = blocking.get(n.id); return id == null || id == 0 ? null : door(id); }
        checkedAt.put(n.id, g.time);
        Door found = null;
        // a room to clear wants walking into. seeing it through the window doesn't count
        if (n.distTo(x, z) < 45 && (city.raids.clearing(n) || !g.vox.sight(n.x, n.eyeY(), n.z, x, y + 1.2f, z))) {
            var nav = g.vox.navigation;
            if (nav.route(n.x, n.y, n.z, x, y, z, d -> !d.locked || d.keeps(n.id), false, n.id, null, g.time) == null) {
                List<Door> near = new ArrayList<>();
                for (Door d : g.objects.doors()) if (d.locked && !d.removed && !d.keeps(n.id) && Math.hypot(d.x - x, d.z - z) < 22 && Math.hypot(d.x - n.x, d.z - n.z) < 40) near.add(d);
                near.sort((a, b) -> Double.compare(Math.hypot(a.x - n.x, a.z - n.z), Math.hypot(b.x - n.x, b.z - n.z)));
                for (Door cand : near) {
                    if (nav.route(n.x, n.y, n.z, x, y, z, d -> !d.locked || d == cand || d.keeps(n.id), false, n.id, null, g.time) != null) { found = cand; break; }
                }
                // nose to the hinges and the route comes back empty: it's still his door
                if (found == null) for (Breach b : byDoor.values()) if (!b.open && b.team.contains(n.id) && b.door.locked && !b.door.removed && n.distTo(b.door.x, b.door.z) < 9
                        && (x - b.door.x) * b.ox + (z - b.door.z) * b.oz < 0) { found = b.door; break; }
            }
        }
        // the other team's door has just gone: finish this one, don't all pile round to theirs
        if (found == null) for (Breach b : byDoor.values()) if (!b.open && b.team.contains(n.id) && b.door.locked && !b.door.removed && n.distTo(b.door.x, b.door.z) < 4.5 && justGone(b)) { found = b.door; break; }
        blocking.put(n.id, found == null ? 0L : found.id);
        return found;
    }

    /** Another door on the same house went in the last few seconds. */
    private boolean justGone(Breach b) {
        for (Breach o : byDoor.values()) if (o != b && o.open && g.time - o.openedAt < TOGETHER && Math.hypot(o.door.x - b.door.x, o.door.z - b.door.z) < 45) return true;
        return false;
    }

    private Breach start(Door d, Npc first) {
        // which way the wall runs: a door's cells line up along it; a single cell, by which neighbours are wall
        int[][] c = d.cells;
        boolean alongX;
        if (c.length > 1) alongX = c[0][1] == c[c.length - 1][1];
        else alongX = g.vox.solid(c[0][0] - 1, d.floor + 1, c[0][1]) || g.vox.solid(c[0][0] + 1, d.floor + 1, c[0][1]);
        float ax = alongX ? 1 : 0, az = alongX ? 0 : 1;
        float nx = alongX ? 0 : 1, nz = alongX ? 1 : 0;
        // out toward the side the first of them came from
        if ((first.x - d.x) * nx + (first.z - d.z) * nz < 0) { nx = -nx; nz = -nz; }
        // Todd: on a warrant the building says which side is out. Come at it from round the back and "where I walked from" is the bloody front room
        if (city.raids.inside(d.x, d.z) && city.raids.inside(d.x + nx * 1.4f, d.z + nz * 1.4f)) { nx = -nx; nz = -nz; }
        Breach b = new Breach(d, ax, az, nx, nz, g.time);
        byDoor.put(d.id, b);
        g.state.commit("BreachStacking", first.id, 0, DevCity.CITY, 0, d.name);
        return b;
    }

    /** A place on the stack: alternating hinge and handle sides, flat to the wall, the next ones a step further back. */
    private float[] spot(Breach b, Npc n) {
        // his place is his till the door goes. People leaving the line don't make everybody else shuffle up
        Integer mine = b.place.get(n.id);
        if (mine == null) { mine = 0; while (b.place.containsValue(mine)) mine++; b.place.put(n.id, mine); }
        int k = mine;
        if (b.places == null) { b.places = new ArrayList<>(); for (Place p : places(b)) if (p.why == null) b.places.add(new float[]{p.x, p.z}); }
        return b.places.isEmpty() ? plan(b, k) : b.places.get(Math.min(k, b.places.size() - 1));
    }
    private static float[] plan(Breach b, int k) {
        float half = Math.max(1, b.door.cells.length) * 0.5f;
        int side = k % 2 == 0 ? 1 : -1, rank = k / 2;
        float along = side * (half + 0.75f + rank * 0.75f), out = 0.55f + rank * 0.35f;
        return new float[]{b.door.x + b.ax * along + b.ox * out, b.door.z + b.az * along + b.oz * out};
    }
    /** One place on the wall, and what's wrong with it (null: nothing). */
    public record Place(float x, float z, String why) {}
    /** Every place either side of the door, nearest first. A place somebody can't stand, or can't see the door from, isn't one. */
    private List<Place> places(Breach b) {
        List<Place> l = new ArrayList<>(); float y = b.door.floor;
        for (int k = 0; k < 12; k++) {
            float[] p = plan(b, k); String why = null;
            if (!g.vox.navigation.validPoint(p[0], y, p[1], d -> true)) why = "nowhere to stand";
            else if (g.vox.solid((int) Math.floor(p[0]), (int) y + 1, (int) Math.floor(p[1]))) why = "no headroom";
            else if (!g.vox.sight(p[0], y + 1.6f, p[1], b.door.x + b.ox * .7f, y + 1.4f, b.door.z + b.oz * .7f)) why = "cut off from the door";
            l.add(new Place(p[0], p[1], why));
        }
        return l;
    }
    /** The same for a door nobody's at yet, from the side this point's on: for looking before a raid. */
    public List<Place> survey(Door d, float x, float z) {
        int[][] c = d.cells;
        boolean alongX = c.length > 1 ? c[0][1] == c[c.length - 1][1] : g.vox.solid(c[0][0] - 1, d.floor + 1, c[0][1]) || g.vox.solid(c[0][0] + 1, d.floor + 1, c[0][1]);
        float nx = alongX ? 0 : 1, nz = alongX ? 1 : 0; if ((x - d.x) * nx + (z - d.z) * nz < 0) { nx = -nx; nz = -nz; }
        return places(new Breach(d, alongX ? 1 : 0, alongX ? 0 : 1, nx, nz, g.time));
    }

    /** The breacher: whoever has a shotgun, else the first of a breaching force on the stack. */
    private long breacher(Breach b) {
        long any = 0;
        for (long id : b.stacked) if (g.actor(id) instanceof Npc m && m.alive) {
            Command.Force f = Command.force(g, m);
            if (f == null || !f.breaches) continue;
            if (carriesShotgun(m)) return id;
            if (any == 0 || g.time < m.ramUntil) any = id;
        }
        return any;
    }

    /** How long whoever breached keeps out of the doorway after (s), and how far off the door he plants himself (m). */
    static final double CLEAR_DOOR = 1.1;
    static final float RAM_FROM = .74f, GUN_FROM = 1.15f, SET_FROM = .62f;
    /** Lit and walking away from it (s). */
    static final double FUSE = 2.1;

    /** Somebody has to have brought the thing. It's on his back all the way there. */
    private void carry(Breach b, Npc n) {
        if (Command.force(g, n) != Command.Force.SWAT) return;
        Npc has = null;
        for (long id : b.team) if (g.actor(id) instanceof Npc m && m.alive) { if (carriesShotgun(m)) return; if (g.time < m.ramUntil) has = m; }
        if (has == null) has = n;
        has.ramUntil = g.time + 90;
    }
    /** No sense calling it with the ram still jogging across the lawn. */
    private boolean ramHere(Breach b) {
        for (long id : b.team) if (g.actor(id) instanceof Npc m && m.alive && (g.time < m.ramUntil || carriesShotgun(m)) && !b.stacked.contains(id)) return false;
        return true;
    }
    /** Both hands spoken for: up at a door with a ram or a charge. Nobody goes for a gun halfway through that. */
    public boolean handsFull(Npc n) {
        if (n.entering(g.time) && n.entry != Actor.Entry.SHOT) return true;
        for (Breach b : byDoor.values()) if (!b.open && b.breacher == n.id && b.calledAt >= 0 && b.setAt < 0 && !b.how.equals("shotgun")) return true;
        return false;
    }
    private float[] front(Breach b) {
        float off = b.how.equals("ram") ? RAM_FROM : b.how.equals("shotgun") ? GUN_FROM : SET_FROM;
        return new float[]{b.door.x + b.ox * off, b.door.z + b.oz * off};
    }
    private float[] aside(Breach b) {
        float along = Math.max(1, b.door.cells.length) * .5f + .7f;
        return new float[]{b.door.x + b.ax * along + b.ox * 1.35f, b.door.z + b.az * along + b.oz * 1.35f};
    }
    /** Along the wall, past the frame, on whichever side has fewer of his mates on it. */
    private float[] safe(Breach b) {
        float along = Math.max(1, b.door.cells.length) * .5f + 1.5f; int side = 0;
        for (long id : b.stacked) if (id != b.breacher && g.actor(id) instanceof Npc m && m.alive) side += (m.x - b.door.x) * b.ax + (m.z - b.door.z) * b.az > 0 ? 1 : -1;
        if (side > 0) along = -along;
        return new float[]{b.door.x + b.ax * along + b.ox * 1.2f, b.door.z + b.az * along + b.oz * 1.2f};
    }
    private boolean inTheWay(Breach b, Npc n) { return Math.abs((n.x - b.door.x) * b.ax + (n.z - b.door.z) * b.az) < Math.max(1, b.door.cells.length) * .5f + .6f && n.distTo(b.door.x, b.door.z) < 3; }
    private void act(Breach b, Npc n) {
        Door d = b.door;
        Actor.Entry how = b.how.equals("ram") ? Actor.Entry.RAM : b.how.equals("shotgun") ? Actor.Entry.SHOT : Actor.Entry.CHARGE;
        // two leaves: the ram and the charge go where they meet, the gun goes for the lock
        n.enter(g.time, how, d.x + b.ox * .06f, d.floor + (how == Actor.Entry.RAM ? .98f : how == Actor.Entry.SHOT ? 1.02f : 1.15f), d.z + b.oz * .06f);
        b.fromX = n.x; b.fromY = n.y; b.fromZ = n.z;
        b.actAt = g.time; b.goAt = g.time + how.contact + (how == Actor.Entry.CHARGE ? FUSE : 0);
        n.hasGoalPos = false;
    }

    /** The word's given: anything that isn't locked gets opened like a door, not kicked in. */
    void tryHandles(java.util.Collection<Long> team) {
        for (Breach b : byDoor.values()) {
            if (b.open || b.door.locked || b.door.removed || b.team.stream().noneMatch(team::contains)) continue;
            Npc by = null; for (long id : b.stacked) if (g.actor(id) instanceof Npc m && m.alive && (by == null || m.distTo(b.door.x, b.door.z) < by.distTo(b.door.x, b.door.z))) by = m;
            if (by == null) continue;
            b.door.setOpen(g, true, by, g.state.newRequestId()); b.open = true; b.openedAt = g.time; b.how = "handle";
            by.speechUntil = g.time - 1; say(b, by, "It's open. Go, go!");
            for (long id : b.team) { checkedAt.remove(id); if (g.actor(id) instanceof Npc m) m.nextThink = 0; }
            city.apprehension.breached(b.door.x, b.door.z);
        }
    }

    /** Whoever's nearest the frame bangs on it. */
    void knock(Breach b) {
        Npc who = null; double best = 9;
        for (long id : b.stacked) if (g.actor(id) instanceof Npc m && m.alive) { double r = Math.hypot(m.x - b.door.x, m.z - b.door.z); if (r < best) { best = r; who = m; } }
        if (who == null) { if (g.sfx != null) g.sfx.play("heavyhit", b.door.x, b.door.floor + 1, b.door.z, .5f); return; }
        float side = (who.x - b.door.x) * b.ax + (who.z - b.door.z) * b.az >= 0 ? 1 : -1, along = side * (Math.max(1, b.door.cells.length) * .5f - .12f);
        who.enter(g.time, Actor.Entry.KNOCK, b.door.x + b.ax * along + b.ox * .06f, b.door.floor + 1.3f, b.door.z + b.az * along + b.oz * .06f);
        b.raps = 0; b.knocker = who.id;
    }

    /** Every frame: fists, rams, shells and fuses land when they land, not when somebody next has a think. */
    public void update(float dt) {
        for (Breach b : byDoor.values()) {
            Door d = b.door;
            if (b.knocker != 0 && g.actor(b.knocker) instanceof Npc k) {
                float t = k.entry == Actor.Entry.KNOCK ? k.entryT(g.time) : -1;
                if (t < 0) b.knocker = 0;
                else if (b.raps < RAPS && t >= Actor.Entry.KNOCK.contact + b.raps * RAP) { b.raps++; if (g.sfx != null) g.sfx.play("heavyhit", k.entryX, k.entryY, k.entryZ, .5f); }
            }
            if (b.open || b.calledAt < 0) continue;
            Npc br = g.actor(b.breacher) instanceof Npc m && m.alive && !m.reacting && !city.recovery.isDowned(m) ? m : null;
            if (br == null && b.setAt < 0) {   // dropped at the door: somebody else picks it up
                if (g.actor(b.breacher) instanceof Npc m) { m.entry = null; m.ramUntil = -99; }
                b.stacked.remove(b.breacher); b.team.remove(b.breacher);
                b.calledAt = b.actAt = b.goAt = -1; b.breacher = 0; continue;
            }
            if (b.actAt < 0) { if (g.time - b.calledAt > 8) { b.calledAt = -1; b.breacher = 0; } continue; }   // wandered off
            if (br != null && b.setAt < 0) square(b, br, dt);
            if (br != null && b.setAt < 0) { br.wantYaw = (float) Math.atan2(b.ox, b.oz); br.lookUntil = -1; }
            if (b.how.equals("shotgun") && br != null) { br.cs.aim = Math.min(1, br.cs.aim + dt * 3.2f); br.pitch = -.13f * br.cs.aim; }
            if (b.how.equals("charge") && b.setAt < 0 && g.time - b.actAt >= Actor.Entry.CHARGE.contact) { b.setAt = g.time; if (br != null) say(b, br, "Charge set! Get back!"); }
            // he's got the clacker, he can wait till he's out of the doorway himself. Not all day though
            if (b.how.equals("charge") && b.setAt >= 0 && br != null && inTheWay(b, br) && g.time < b.goAt + 3) continue;
            if (g.time >= b.goAt) force(b, br != null ? br : anyone(b));
        }
        // the hand on the one in front's shoulder
        for (Npc n : g.npcs) {
            if (!n.loaded) continue;
            Npc mate = n.alive && !n.reacting && !n.entering(g.time) ? ahead(n) : null;
            if (mate != null) { n.braceX = mate.x; n.braceY = mate.y + mate.height * .74f; n.braceZ = mate.z; }
            else if (n.brace <= 0) continue;
            n.brace = Math.max(0, Math.min(1, n.brace + (mate != null ? 1 : -1) * dt * 2.6f));
        }
    }
    /** Walking gets him within a boot's length of the right spot. The last bit's one step, taken while it's going back. */
    static final float STEP_IN = .95f;
    private void square(Breach b, Npc n, float dt) {
        float[] to = front(b); float dx = to[0] - b.fromX, dz = to[1] - b.fromZ, d = (float) Math.hypot(dx, dz);
        float t = (float) (g.time - b.actAt), over = .45f + .45f * Math.min(1, d);
        if (n.body == 0 || d < .03f || d > STEP_IN + .4f || t > over + dt) return;
        float u = Math.min(1, t / over), s = u * u * (3 - 2 * u), v = 6 * u * (1 - u) / over;   // off gently, down gently
        g.game.commands().moverPlace(n.body, b.fromX + dx * s, b.fromY, b.fromZ + dz * s, dx * v, 0, dz * v);
    }
    static final int RAPS = 4;
    public static final float RAP = .24f;
    private Npc anyone(Breach b) { for (long id : b.team) if (g.actor(id) instanceof Npc m && m.alive) return m; return null; }
    private Npc ahead(Npc n) {
        for (Breach b : byDoor.values()) {
            if (b.open || !b.stacked.contains(n.id) || n.id == b.breacher && b.calledAt >= 0) continue;
            long[] in = b.team.stream().mapToLong(Long::longValue).toArray();
            for (int k = 2; k < in.length; k++) if (in[k] == n.id && in[k - 2] != b.breacher && b.stacked.contains(in[k - 2]) && g.actor(in[k - 2]) instanceof Npc m && m.alive && Math.hypot(m.x - n.x, m.z - n.z) < 1.15) return m;
        }
        return null;
    }

    private void force(Breach b, Npc by) {
        Door d = b.door;
        d.burst(g, by, g.state.newRequestId());
        b.open = true; b.openedAt = g.time; breaches++;
        float hx = d.x + b.ox * .08f, hz = d.z + b.oz * .08f;
        if (by != null && b.how.equals("shotgun")) { city.firearms.breachShot(by, hx, d.floor + 1.02f, hz); by.pitch = 0; }
        else if (g.sfx != null) g.sfx.play(b.how.equals("charge") ? "explosion" : "heavyhit", d.x, d.floor + 1, d.z, 1f);
        if (g.fx != null) {
            // most of the frame ends up in the hallway
            g.fx.spray(hx, d.floor + 1.05f, hz, -b.ox, .25f, -b.oz, .7f, b.how.equals("ram") ? 16 : 26, 4.2f, 0x9A7448, .045f, false);
            g.fx.spray(hx, d.floor + 1.05f, hz, b.ox, .3f, b.oz, .8f, 7, 1.8f, 0x9A7448, .035f, false);
            g.fx.spray(hx, d.floor + 1.0f, hz, -b.ox * .5f, .2f, -b.oz * .5f, .9f, 9, 1.1f, 0xA89C8A, .16f, true);
            if (b.how.equals("charge")) {
                g.fx.explosion(hx, d.floor + .35f, hz, .8f, 0x77736C, (float) Math.hypot(g.player.x - d.x, g.player.z - d.z));
                g.fx.lights.add(hx, d.floor + 1.1f, hz, 12f, 11f, 7.8f, 4f, g.time, .12f, 1.6f);
            }
        }
        g.noise(by, d.x, d.floor + 1, d.z, b.how.equals("ram") ? 28 : 60, 1f);
        if (by == null) return;
        say(b, by, b.how.equals("charge") ? "Go!" : "Go, go, go!");
        g.state.commit("Breach", by.id, 0, DevCity.CITY, 0, d.name + " (" + b.how + ")");
        // through the door now: the routes worked out against it are stale
        for (long id : b.team) checkedAt.remove(id);
        city.apprehension.breached(d.x, d.z);
        // whoever's on the other side hears the door go and turns to it; the first of them shouts it
        boolean shouted = false;
        for (Npc o : g.npcs) {
            if (!o.alive || !o.loaded || b.team.contains(o.id) || Command.force(g, o) != null || Math.hypot(o.x - d.x, o.z - d.z) > 14) continue;
            if ((o.x - d.x) * b.ox + (o.z - d.z) * b.oz > 0) continue;   // on the stack's side: not inside
            o.wantYaw = (float) Math.atan2(-(d.x - o.x), -(d.z - o.z));
            o.nextThink = 0;
            if (!shouted && o.speech == null) { shouted = true; g.ai.say(o, o.combatant() ? pick(o, "They're coming in!", "Door! Door!", "Cops at the door!") : pick(o, "Oh God - they're here!", "Don't shoot! Don't shoot!")); calls.add(o.name + " (inside)"); }
        }
    }

    private void leave(Npc n) {
        for (var it = byDoor.values().iterator(); it.hasNext(); ) {
            Breach b = it.next();
            b.team.remove(n.id); b.stacked.remove(n.id); b.place.remove(n.id);
            if (b.team.isEmpty() || b.open && g.time - b.openedAt > 60) it.remove();
        }
    }

    private Door door(long id) { for (Door d : g.objects.doors()) if (d.id == id) return d; return null; }
    private static boolean carriesShotgun(Npc n) {
        if (n.main() != null && n.main().id.contains("shotgun")) return true;
        for (var st : n.inv.stacks()) if (st.def.id.contains("shotgun") && dark.item.CityItems.firearm(st.def)) return true;
        return false;
    }
    private void say(Breach b, Npc n, String line) { if (n.speech == null) g.ai.say(n, line); calls.add(n.name + ": " + line); }
    private static String pick(Npc n, String... l) { return l[(int) Math.floorMod(n.id * 31, l.length)]; }
}
