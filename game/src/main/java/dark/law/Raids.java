package dark.law;

import dark.City;
import dark.econ.Drug;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.ItemStack;
import rpg.objects.Container;
import rpg.objects.Door;
import rpg.objects.GroundItem;

/**
 * A search warrant served on a building, any building: hand it a box on the map, a tactical team and some patrol, and
 * it works the rest out. Patrol takes the corners. Tactical stacks on whatever's locked, knocks, says who they are,
 * waits a few seconds and goes in at every door at once. They clear what they can actually see, room by room, and
 * whoever they find gets the same choice as anyone else the police point a gun at. Prisoners wait on their knees till
 * it's over, then the place is searched and the drugs and guns go to evidence.
 */
public final class Raids {
    public enum Phase { STACK, KNOCK, ENTRY, REGROUP, SEARCH, DONE }
    /** From the knock to the door going in (s). */
    /** How long they get to come to the door (s), and the least they get when somebody can be heard getting rid of it. */
    static final double WAIT = 9, FLUSH = 3;
    /** Between the last one getting to the wall and the first knock (s). */
    static final double BREATH = 2.8;
    /** The longest anyone stands about waiting for the other door's team (s). */
    static final double STACK_MAX = 30;
    static final float SEE = 24, CLEAR_RANGE = 11;
    /** How long going through one container takes (s), and how long the whole search gets. */
    static final double RUMMAGE = 2.6, SEARCH_MAX = 150;

    public final class Raid {
        public final int x0, z0, x1, z1, floor;
        public final List<Long> tactical = new ArrayList<>(), patrol = new ArrayList<>(), suspects = new ArrayList<>();
        public Phase phase = Phase.STACK;
        /** Whose door is whose. */
        final Map<Long, Door> lines = new HashMap<>();
        /** Every gun they had when it started and whose, till it's in the locker; where each one was last. And whoever got out. */
        public final Map<Long, Long> theirs = new HashMap<>();
        final Map<Long, String> whereabouts = new HashMap<>();
        public final List<Long> gone = new ArrayList<>();
        /** Never made it to the wall. */
        public int astray;
        public double since = g.time, stackedAt = -1;
        public final double began = g.time;
        final List<float[]> rooms = new ArrayList<>(), posts = new ArrayList<>();
        double setAt = -1;
        final Set<Integer> cleared = new HashSet<>();
        final Map<Long, Integer> assigned = new HashMap<>();
        final Set<Long> met = new HashSet<>(), searched = new HashSet<>();
        final Map<Long, Double> rummaging = new HashMap<>(), dumping = new HashMap<>();
        public final List<String> log = new ArrayList<>();
        public final RaidNerve nerve = new RaidNerve(g, city, this);
        /** Held the door for somebody walking out; pulled back once; patrol who picked up a rifle's work. */
        public int lots;
        public boolean held, pulled; public final List<Long> stoodIn = new ArrayList<>();
        int strength; double calledAt = -1;
        /** Since when somebody's been trying to get to whatever he's meant to be going through. */
        final Map<Long, Double> slow = new HashMap<>();
        /** What came of it: packages and guns taken, packages lost down the toilet. */
        public int packages, guns, dumped;
        final Map<Drug, Integer> haul = new java.util.EnumMap<>(Drug.class);
        /** Shots before the knock: nobody's knocking now. */
        public boolean blown;
        public long event;
        /** What was in the bags, by what it was sold as. */
        final Map<String, Integer> took = new HashMap<>();
        Raid(int x0, int z0, int x1, int z1, int floor) { this.x0 = x0; this.z0 = z0; this.x1 = x1; this.z1 = z1; this.floor = floor; }
        public boolean holds(float x, float z) { return x >= x0 && x <= x1 + 1 && z >= z0 && z <= z1 + 1; }
        public int rooms() { return rooms.size(); }
        public int clear() { return cleared.size(); }
        void note(String s) { log.add(String.format("%.1f %s", g.time - began, s)); }
    }

    private final Rpg g;
    private final City city;
    public Raid now;
    private double next;

    public Raids(Rpg g, City city) { this.g = g; this.city = city; }

    /** Serves a warrant on everything between two corners. Whoever's inside and isn't police is who it's about. */
    public Raid serve(int x0, int z0, int x1, int z1, int floor, List<Npc> tactical, List<Npc> patrol) {
        Raid r = new Raid(Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1), floor);
        for (Npc n : tactical) r.tactical.add(n.id);
        for (Npc n : patrol) r.patrol.add(n.id);
        for (Npc n : g.npcs) if (n.alive && n.loaded && !n.watch() && !n.soldier && r.holds(n.x, n.z) && city.roles.crew(n.id) != null) r.suspects.add(n.id);
        // under a roof is inside. no roof anywhere and it's a yard: all of it wants looking at
        List<float[]> open = new ArrayList<>();
        for (int x = r.x0; x <= r.x1; x += 2) for (int z = r.z0; z <= r.z1; z += 2) {
            float px = x + .5f, pz = z + .5f;
            if (!g.vox.navigation.validPoint(px, floor, pz, d -> true)) continue;
            boolean roof = false;
            for (int y = floor + 2; y < floor + 9 && !roof; y++) roof = g.vox.solid(x, y, z);
            (roof ? r.rooms : open).add(new float[]{px, pz});
        }
        if (r.rooms.isEmpty()) r.rooms.addAll(open);
        // patrol's corners, a few metres out, then the middle of each side
        float m = 3.5f, cx = (r.x0 + r.x1 + 1) / 2f, cz = (r.z0 + r.z1 + 1) / 2f;
        float[][] want = {{r.x0 - m, r.z0 - m}, {r.x1 + m, r.z1 + m}, {r.x1 + m, r.z0 - m}, {r.x0 - m, r.z1 + m}, {cx, r.z1 + m + 1}, {cx, r.z0 - m - 1}};
        for (float[] w : want) r.posts.add(city.apprehension.searchPoint(w[0], w[1]));
        r.strength = r.tactical.size();
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s) { if (dark.item.CityItems.firearm(s.main())) r.theirs.put(s.eq.get(rpg.item.ItemDef.Slot.MAIN).origin, id); for (var grid : s.grids()) for (ItemStack k : grid.stacks()) if (k != null && dark.item.CityItems.firearm(k.def)) r.theirs.put(k.origin, id); }
        now = r;
        g.state.commit("WarrantServed", r.tactical.isEmpty() ? 0 : r.tactical.get(0), 0, DevCity.CITY, 0, "search warrant: " + r.suspects.size() + " inside, " + r.tactical.size() + " tactical, " + r.patrol.size() + " patrol");
        r.note("warrant: " + r.rooms.size() + " spots to clear");
        return r;
    }

    // ------------------------------------------------------------------ what the neighbours make of it
    /** The last one, once it's over: what the street and the station are still on about. */
    public Raid last;
    public double lastEnded = -1e9;
    /** How long it's worth talking about (game minutes), and how far off people notice the vans (m). */
    static final double TALKED_ABOUT = 600;
    static final float NOTICED = 55;
    public int told, rattled, bids;
    public boolean fresh() { return last != null && g.state.minutes - lastEnded >= 0 && g.state.minutes - lastEnded < TALKED_ABOUT; }
    public boolean inside(float x, float z) { return now != null && now.phase != Phase.DONE && now.holds(x, z); }
    /** Coppers on the corners with everybody's attention: worth stopping for once the knocking starts. */
    public List<Npc> onShow() {
        List<Npc> l = new ArrayList<>();
        if (now == null || now.phase == Phase.STACK || now.phase == Phase.DONE) return l;
        for (Npc n : pat(now)) if (l.size() < 2 && n.duty != null && n.duty.kind == Duty.Kind.CORDON && n.duty.arrived() && !now.holds(n.x, n.z)) l.add(n);
        return l;
    }
    /** Everybody near enough to see the vans knows about it. They'll do the rest. */
    private void tell(Raid r) {
        float cx = (r.x0 + r.x1) / 2f, cz = (r.z0 + r.z1) / 2f;
        String what = r.packages > 0 ? "drugs" : r.guns > 0 ? "guns" : "nothing";
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.asleep() || n.watch() || n.soldier || r.suspects.contains(n.id) || n.distTo(cx, cz) > NOTICED) continue;
            n.remember(new rpg.ai.Memory("RAID", 0, 0, DevCity.CITY, g.state.minutes, 1, "witnessed", r.event, r.packages, what), 24);
            told++;
        }
    }
    /** One of their places gets kicked in and the rest of them hear about it before the door's stopped swinging. */
    private void rattle(Raid r) {
        dark.role.Roles.Role crew = crew(r);
        if (crew == null) return;
        int spoke = 0;
        for (Npc n : g.npcs) {
            if (!n.alive || r.suspects.contains(n.id) || crew(n) != crew || g.law.inCustody(n)) continue;
            city.life.motives.rattle(n);
            rattled++;
            if (n.loaded && spoke < 2 && n.speech == null && !n.asleep() && n.fightTarget == 0) { spoke++; g.ai.say(n, spoke == 1 ? "They just hit our spot. Cops, everywhere." : "Nobody goes near that place tonight."); }
        }
    }
    private dark.role.Roles.Role crew(Npc n) { return n.gaitStyle == rpg.actor.Gait.Style.MAFIA ? dark.role.Roles.Role.MAFIA : n.gaitStyle == rpg.actor.Gait.Style.YAKUZA ? dark.role.Roles.Role.YAKUZA : dark.ai.GangTalk.crew(g, n); }
    private dark.role.Roles.Role crew(Raid r) { for (long id : r.suspects) if (g.actor(id) instanceof Npc n && crew(n) != null) return crew(n); return null; }

    // ------------------------------------------------------------------ what everyone else asks
    /** On the job: gun stays out. */
    public boolean armed(Npc n) { return now != null && now.phase != Phase.DONE && (now.tactical.contains(n.id) || now.patrol.contains(n.id) && now.phase != Phase.SEARCH) && n.restraint == 0; }
    /** On this raid, inside or out. Whatever else is going off, somebody else can go. */
    public boolean on(Npc n) { return now != null && now.phase != Phase.DONE && (now.tactical.contains(n.id) || now.patrol.contains(n.id)); }
    public boolean clearing(Npc n) { return now != null && now.phase != Phase.DONE && now.tactical.contains(n.id); }
    /** The stack's set but nobody's given the word. */
    boolean waiting(Npc n) { return clearing(n) && (now.phase == Phase.STACK || now.phase == Phase.KNOCK); }
    /** How long a stack gets to put its own door in before going round to somebody else's (s). */
    static final double OWN_DOOR = 20;
    /** The door he's been given, till it's open. Locked or not: nobody strolls in ahead of the knock because it happens to be open. */
    Door line(Npc n) {
        Raid r = now;
        if (r == null || !clearing(n) || r.holds(n.x, n.z)) return null;
        boolean entry = r.phase == Phase.ENTRY && !r.pulled && g.time - r.since < OWN_DOOR;
        if (!waiting(n) && !entry) return null;
        if (r.lines.isEmpty()) split(r);
        Door d = r.lines.get(n.id);
        if (d == null || d.removed) return null;
        var b = city.breaches.byDoor.get(d.id);
        return entry && (!d.locked || b == null || b.open) ? null : d;
    }
    /** Every way in is a wall to the team till the word's given. The quick way to the back door is through the front room, and they took it. */
    public boolean shut(Npc n, Door d) {
        Raid r = now;
        return r != null && waiting(n) && !r.blown && r.holds(d.x, d.z) && !r.holds(n.x, n.z);
    }
    /** Stood his ground with it in his hands: it stays there till he gives up or somebody takes it off him. */
    public boolean standing(Npc n) {
        Raid r = now; if (r == null || r.phase == Phase.DONE || !r.suspects.contains(n.id) || out(n) || n.restraint != 0 || r.nerve.givingUp(n) || city.apprehension.surrendered(n.id)) return false;
        var c = r.nerve.chose.get(n.id);
        return c == RaidNerve.Choice.STAND || c == RaidNerve.Choice.GUARD || c == RaidNerve.Choice.HOLE_UP;
    }
    /** Two doors if there's two to be had and enough of them to do both. */
    private void split(Raid r) {
        List<Npc> team = tac(r); if (team.isEmpty()) return;
        float mx = 0, mz = 0; for (Npc n : team) { mx += n.x / team.size(); mz += n.z / team.size(); }
        final float cx = mx, cz = mz;
        List<Door> ways = new ArrayList<>(r.nerve.ways());
        ways.sort(java.util.Comparator.comparingDouble(d -> Math.hypot(d.x - cx, d.z - cz)));
        if (ways.isEmpty()) return;
        Door a = ways.getFirst(), b = null;
        if (team.size() >= 4) for (Door d : ways) if (b == null && Math.hypot(d.x - a.x, d.z - a.z) > 4) b = d;
        for (int i = 0; i < team.size(); i++) r.lines.put(team.get(i).id, b != null && i % 2 == 1 ? b : a);
        r.note("doors: " + a.name + (a.locked ? " (locked)" : " (open)") + (b == null ? "" : " and " + b.name + (b.locked ? " (locked)" : " (open)")));
    }
    /** Cuffed and going nowhere until the place is clear. */
    boolean keeps(long who) { return now != null && now.phase != Phase.DONE && now.suspects.contains(who); }

    // ------------------------------------------------------------------ the job
    public void update() {
        Raid r = now;
        if (r == null || r.phase == Phase.DONE || g.time < next) return;
        next = g.time + 0.25;
        if (tac(r).isEmpty() && r.phase != Phase.SEARCH && r.phase != Phase.REGROUP) { if (r.phase == Phase.ENTRY && !r.pulled && pat(r).size() >= 3) pull(r); else { finish(r, "no team left to finish it"); return; } }
        r.nerve.update();
        see(r); guns(r);
        switch (r.phase) {
            case STACK -> stack(r);
            case KNOCK -> {
                double t = g.time - r.since;
                // hands up and walking: nobody puts a door in on somebody who's opening it
                if (r.nerve.anyoneComing() && t < WAIT + COMING) { if (!r.held) { r.held = true; r.note("holding: somebody's coming out"); order(r, "Hold! Hold! Someone's coming out!"); } }
                else if (r.blown || loud(r)) { r.blown = true; order(r, "Shots fired! Go, go!"); phase(r, Phase.ENTRY); }
                else if (t > FLUSH && r.dumped > 0) { order(r, "They're flushing it! Take the door!"); phase(r, Phase.ENTRY); }
                else if (t > WAIT) { order(r, "No answer. Take it!"); phase(r, Phase.ENTRY); }
            }
            case REGROUP -> regroup(r);
            case ENTRY -> entry(r);
            case SEARCH -> search(r);
            default -> { }
        }
        if (r.phase == Phase.DONE) return;
        tasks(r);
        dump(r);
    }
    /** How long they'll hold the door for somebody walking out of it, and how long to get back out of a bad one (s). */
    static final double COMING = 12, BACK = 12;
    private void order(Raid r, String s) {
        Npc lead = Command.lead(g, r.tactical, (r.x0 + r.x1) / 2f, (r.z0 + r.z1) / 2f);
        if (lead == null) lead = Command.lead(g, r.patrol, (r.x0 + r.x1) / 2f, (r.z0 + r.z1) / 2f);
        if (lead != null) { lead.speechUntil = g.time - 1; g.ai.say(lead, s); }
    }
    /** Half of them on the floor and more than one gun still going. No door's worth that. */
    private boolean bad(Raid r) {
        if (r.pulled || r.strength < 4 || tac(r).size() * 2 > r.strength) return false;
        int guns = 0;
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s && !out(s) && s.restraint == 0 && (s.fightTarget != 0 || g.time - s.gunShotAt < 10) && !city.apprehension.surrendered(id)) guns++;
        return guns >= 2;
    }
    private void pull(Raid r) { r.pulled = true; order(r, "Fall back! Everybody out, now!"); r.assigned.clear(); phase(r, Phase.REGROUP); }
    /** Out, count heads, borrow a couple of uniforms, shout through the hole where the door was, go again. */
    private void regroup(Raid r) {
        double t = g.time - r.since;
        List<Npc> team = tac(r); boolean clear = true; int k = 0;
        List<Door> ways = r.nerve.ways();
        for (Npc n : team) {
            Door d = null; for (Door q : ways) if (d == null || n.distTo(q.x, q.z) < n.distTo(d.x, d.z)) d = q;
            if (d == null) continue;
            float[] o = r.nerve.outside(d, 6);
            float side = (k++ % 2 == 0 ? 2.6f : -2.6f) * (1 + k / 3);
            boolean ns = Math.abs(o[0] - d.x) < .01; float x = o[0] + (ns ? side : 0), z = o[1] + (ns ? 0 : side);
            boolean inside = r.holds(n.x, n.z);
            clear &= !inside;
            // whoever's in the middle of it covers the rest, up to a point
            if (n.fightTarget != 0 && t < BACK * .6 && inside && g.actor(n.fightTarget) instanceof Npc f && g.ai.canSee(n, f)) continue;
            if (n.fightTarget != 0 && inside) { g.ai.calm(n); n.fightTarget = 0; }
            if (n.duty == null || !n.duty.why.equals("pulling back")) { n.duty = new Duty(Duty.Kind.SCENE, 1, x, z, (float) Math.atan2(-(d.x - x), -(d.z - z)), true, g.time + 40, "pulling back"); n.duty.within = 1; n.hunt = null; n.nextThink = 0; }
        }
        if (r.calledAt < 0) {
            if (!clear && t < BACK) return;
            for (Npc n : pat(r)) if (tac(r).size() < r.strength && r.stoodIn.size() < 2 && !busy(n) && pat(r).size() > 1) {
                r.patrol.remove(n.id); r.tactical.add(n.id); r.stoodIn.add(n.id); n.duty = null; n.nextThink = 0; city.policeArms.shoulder(n);
                r.note(n.name + " fills in");
                if (r.stoodIn.size() == 1) g.ai.say(n, "I'm with you. Where do you want me?");
            }
            r.calledAt = g.time;
            order(r, "Last chance! Come out with your hands up!");
            r.nerve.hear();
            return;
        }
        double since = g.time - r.calledAt;
        if (since < 6 || r.nerve.anyoneComing() && since < 6 + COMING) return;
        if (tac(r).isEmpty()) { finish(r, "no team left to finish it"); return; }
        for (Npc n : tac(r)) if (n.duty != null && n.duty.why.equals("pulling back")) n.duty = null;
        order(r, "Again. Slow, and stay together.");
        phase(r, Phase.ENTRY);
    }
    private void phase(Raid r, Phase p) { r.phase = p; r.since = g.time; r.note(p.toString()); if (p == Phase.ENTRY && !r.pulled) city.breaches.tryHandles(r.tactical); }

    private void stack(Raid r) {
        // somebody in the yard's already shooting: the surprise is gone, so's the manners
        if (!r.blown && loud(r)) {
            r.blown = true; r.note("shooting before the knock");
            heard(r); rattle(r);
            Npc lead = Command.lead(g, r.tactical, (r.x0 + r.x1) / 2f, (r.z0 + r.z1) / 2f);
            if (lead != null) { lead.speechUntil = g.time - 1; g.ai.say(lead, "Shots fired! Forget the knock, get to the door!"); }
        }
        int set = 0, teams = 0; boolean ready = true;
        for (var b : city.breaches.byDoor.values()) {
            if (b.open || b.team.stream().noneMatch(r.tactical::contains)) continue;
            teams++; set += b.stacked.size();
            if (b.stacked.size() < b.team.size()) ready = false;
        }
        if (set > 0 && r.stackedAt < 0) r.stackedAt = g.time;
        boolean all = ready && set >= tac(r).size();
        boolean late = r.stackedAt >= 0 && g.time - r.stackedAt > STACK_MAX || teams == 0 && g.time - r.since > STACK_MAX;
        if (r.blown) { if (set > 0 && g.time - r.stackedAt > 1.5 || late) phase(r, Phase.ENTRY); return; }   // they know. no speech
        if (!all && !late) return;
        // everybody's set. Nobody moves, nobody talks, and then the fist
        if (all && r.setAt < 0) r.setAt = g.time;
        if (all && g.time - r.setAt < BREATH) return;
        if (!all) for (Npc n : tac(r)) if (city.breaches.byDoor.values().stream().noneMatch(b -> b.stacked.contains(n.id))) { r.astray++;
            r.note(String.format("never stacked: %s at %.1f,%.1f, %s, in the way %s%s", n.name, n.x, n.z, n.lastOutcome, city.breaches.inTheWay(n), n.duty == null ? "" : String.format(", for %.1f,%.1f: ", n.duty.x, n.duty.z) + city.breaches.why(n, n.duty.x, n.duty.y, n.duty.z))); }
        Npc lead = Command.lead(g, r.tactical, (r.x0 + r.x1) / 2f, (r.z0 + r.z1) / 2f);
        if (lead != null) { lead.speechUntil = g.time - 1; g.ai.say(lead, "Police! Search warrant! Open the door!"); }
        for (var b : city.breaches.byDoor.values()) if (!b.open) city.breaches.knock(b);
        phase(r, Phase.KNOCK);
        heard(r); rattle(r);
    }

    private boolean loud(Raid r) {
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s && g.time - s.gunShotAt < 2) return true;
        return false;
    }
    /** Everybody inside just heard that. What they do about it is up to them. */
    private void heard(Raid r) {
        r.nerve.hear();
    }

    /** Somewhere close to wait that isn't dead in line with the door. Nobody sensible stands in the hallway. */
    float[] nook(Raid r, Npc s, Door d, Set<Integer> taken) {
        int best = -1; double bd = 1e9;
        for (int i = 0; i < r.rooms.size(); i++) {
            if (taken.contains(i)) continue;
            float[] p = r.rooms.get(i);
            double score = s.distTo(p[0], p[1]);
            if (score > 9 || !g.vox.sight(s.x, s.eyeY(), s.z, p[0], r.floor + 1.2f, p[1]) && score > 5) continue;
            if (d != null) {
                double gap = Math.hypot(p[0] - d.x, p[1] - d.z);
                if (gap < 3) score += 12;
                // off to one side of the doorway, not down the barrel of it
                float side = d.cells.length > 1 && d.cells[0][1] == d.cells[1][1] ? Math.abs(p[0] - d.x) : Math.abs(p[1] - d.z);
                if (side < 1.8) score += 8;
            }
            for (int k : taken) { float[] q = r.rooms.get(k); if (Math.hypot(p[0] - q[0], p[1] - q[1]) < 1.5) score += 4; }
            if (score < bd) { bd = score; best = i; }
        }
        if (best < 0) return null;
        taken.add(best);
        return r.rooms.get(best);
    }

    /** Stood at the stash with the lid up, getting shot of it a package at a time. */
    private void dump(Raid r) {
        for (var e : r.dumping.entrySet()) {
            if (!(g.actor(e.getKey()) instanceof Npc s) || out(s) || s.duty == null || !s.duty.why.equals("getting rid of the stash") || !s.duty.arrived()) continue;
            if (e.getValue() < 0) { e.setValue(g.time + 3); continue; }
            if (g.time < e.getValue()) continue;
            e.setValue(g.time + 3);
            for (Container c : stash(r)) {
                if (Math.hypot(c.x - s.x, c.z - s.z) > 2.6) continue;
                for (int i = 0; i < c.contents.size(); i++) {
                    ItemStack st = c.contents.get(i);
                    if (st == null || Drug.of(st.def) == null) continue;
                    c.contents.set(i, null); g.state.burn(st.def, st.amount); r.dumped++;
                    s.grab(g.time, c.x, c.y + .4f, c.z);
                    r.note(s.name + " destroyed " + Drug.of(st.def).measure(st.amount) + " of " + st.def.name);
                    break;
                }
                break;
            }
        }
    }

    private void entry(Raid r) {
        if (bad(r)) { pull(r); return; }
        for (int i = 0; i < r.rooms.size(); i++) {
            if (r.cleared.contains(i)) continue;
            float[] p = r.rooms.get(i);
            for (Npc n : tac(r)) if (n.distTo(p[0], p[1]) < CLEAR_RANGE && indoors(r, n) && g.vox.sight(n.x, n.eyeY(), n.z, p[0], r.floor + .9f, p[1])) { r.cleared.add(i); break; }
        }
        boolean trouble = false;
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s && !out(s) && r.holds(s.x, s.z)) trouble = true;
        boolean late = g.time - r.since > 240;
        if (r.cleared.size() < r.rooms.size() && !late || trouble && !late) return;
        Npc lead = Command.lead(g, r.tactical, (r.x0 + r.x1) / 2f, (r.z0 + r.z1) / 2f);
        if (lead != null) { lead.speechUntil = g.time - 1; g.ai.say(lead, "Building clear! Get the search team in."); }
        r.assigned.clear();
        phase(r, Phase.SEARCH);
    }

    /** Anyone the warrant's about, seen by anyone serving it, is a case. A shooter's everybody's who can see him. */
    private void see(Raid r) {
        List<Npc> all = tac(r); all.addAll(pat(r));
        for (long id : r.suspects) {
            if (!(g.actor(id) instanceof Npc s) || out(s)) continue;
            var k = city.apprehension.cases.get(id);
            if (k == null && r.nerve.givingUp(s)) continue;   // hands are already up: that's handled
            // a face at the window isn't an arrest: nobody goes for anyone in there till the word's given
            if (k == null && !r.blown && (r.phase == Phase.STACK || r.phase == Phase.KNOCK) && r.holds(s.x, s.z)) continue;
            boolean fighting = k != null && k.step == Apprehension.Step.FIGHT;
            for (Npc o : all) {
                if (o.restraint != 0 || o.distTo(s) > SEE || !g.ai.canSee(o, s)) continue;
                if (k == null) { k = city.apprehension.warrant(s, o); r.met.add(id); r.note(s.name + " met by " + o.name); }
                else if (fighting && !k.officers.contains(o.id) || k.officers.isEmpty() && k.step != Apprehension.Step.LAPSED) k.officers.add(o.id);
                if (!fighting) break;
            }
        }
    }

    private void tasks(Raid r) {
        // anyone inside at a loose end digs in again: they don't go back to pottering about with the door off its hinges
        if (r.phase == Phase.KNOCK || r.phase == Phase.ENTRY || r.blown && r.phase == Phase.STACK) {
            Set<Integer> taken = new HashSet<>();
            for (long id : r.suspects) if (g.actor(id) instanceof Npc s && !out(s) && s.fightTarget == 0 && !s.reacting && s.duty == null && !r.nerve.decided(s) && !city.apprehension.cases.containsKey(id) && r.holds(s.x, s.z)) {
                Door d = nearestDoor(s);
                float[] nook = nook(r, s, d, taken);
                city.policeArms.shoulder(s);
                if (nook == null) continue;
                s.hunt = null;
                s.duty = new Duty(Duty.Kind.EVENT, 0, nook[0], nook[1], d == null ? Float.NaN : (float) Math.atan2(-(d.x - nook[0]), -(d.z - nook[1])), true, g.time + 60, "waiting for them to come in");
                s.duty.within = .7f; s.nextThink = 0;
            }
        }
        // the door's in: the jumpy ones start looking at the windows
        if (r.phase == Phase.ENTRY && g.time - r.since > 1) for (long id : r.suspects)
            if (g.actor(id) instanceof Npc s && !out(s) && s.fightTarget == 0 && !r.dumping.containsKey(id) && !r.nerve.decided(s) && dark.social.Temperament.of(s).flee >= .35f && r.holds(s.x, s.z)) city.windows.panic(s, 1);
        // a scrap's over, it's back to the job: nobody goes wandering round the block looking for who they already got
        for (List<Npc> l : List.of(tac(r), pat(r))) for (Npc n : l) if (!busy(n) && n.hunt != null) { n.hunt = null; n.nextThink = 0; }
        for (Npc n : tac(r)) {
            if (busy(n) || r.phase == Phase.REGROUP) continue;
            if (r.phase == Phase.SEARCH) { if (n.duty == null) stand(n, "holding the building"); continue; }
            Integer at = r.assigned.get(n.id);
            if (at != null && !r.cleared.contains(at) && n.duty != null && n.duty.kind == Duty.Kind.CLEAR) { n.duty.until = g.time + 30; continue; }
            int best = -1; double bd = 1e9;
            for (int i = 0; i < r.rooms.size(); i++) {
                if (r.cleared.contains(i)) continue;
                float[] p = r.rooms.get(i);
                double d = n.distTo(p[0], p[1]);
                // spread out: a spot somebody's already on their way to is worth a detour round
                if (r.phase == Phase.ENTRY) for (var e : r.assigned.entrySet()) if (e.getKey() != n.id) { float[] q = r.rooms.get(e.getValue()); if (!r.cleared.contains(e.getValue()) && Math.hypot(p[0] - q[0], p[1] - q[1]) < 3) d += 6; }
                if (d < bd) { bd = d; best = i; }
            }
            if (best < 0) { r.assigned.remove(n.id); if (n.duty == null || n.duty.kind == Duty.Kind.CLEAR) stand(n, "holding the building"); continue; }
            r.assigned.put(n.id, best);
            float[] p = r.rooms.get(best);
            n.duty = new Duty(Duty.Kind.CLEAR, 0, p[0], p[1], Float.NaN, true, g.time + 30, "clearing the building");
            n.duty.y = r.floor; n.duty.room = "UNDER WARRANT"; n.nextThink = 0;
        }
        int k = 0;
        for (long id : r.patrol) {
            float[] p = r.posts.get(k++ % r.posts.size());
            if (!(g.actor(id) instanceof Npc n) || out(n) || busy(n) || r.phase == Phase.SEARCH && n.duty != null && n.duty.kind == Duty.Kind.SCENE) continue;
            if (n.duty == null || n.duty.kind != Duty.Kind.CORDON) {
                float face = (float) Math.atan2(-((r.x0 + r.x1) / 2f - p[0]), -((r.z0 + r.z1) / 2f - p[1]));
                n.duty = new Duty(Duty.Kind.CORDON, 0, p[0], p[1], face, r.phase == Phase.STACK, g.time + 30, "on the outside of a raid");
                n.nextThink = 0;
            } else n.duty.until = g.time + 30;
        }
    }
    private void stand(Npc n, String why) {
        n.duty = new Duty(Duty.Kind.SCENE, 1, n.x, n.z, n.yaw, false, g.time + 60, why);
        n.nextThink = 0;
    }

    /** Two of patrol go through the place, the rest keep the street off it. */
    private void search(Raid r) {
        List<Container> left = new ArrayList<>();
        for (var o : g.objects.all()) if (o instanceof Container c && r.holds(c.x, c.z) && Math.abs(c.y - r.floor) < 3 && !r.searched.contains(c.id) && !"evidence".equals(c.def) && !ours(c)) left.add(c);
        List<GroundItem> loose = new ArrayList<>();
        for (var o : g.objects.all()) if (o instanceof GroundItem i && i.exists() && r.holds(i.x, i.z) && Math.abs(i.y - r.floor) < 2 && (dark.item.CityItems.firearm(i.stack.def) || Drug.of(i.stack.def) != null)) loose.add(i);
        if (left.isEmpty() && loose.isEmpty() || g.time - r.since > SEARCH_MAX) { finish(r, "search finished"); return; }
        List<Npc> hands = new ArrayList<>(pat(r));
        hands.removeIf(this::busy);
        // patrol's stuck with the wounded: the team does its own looking. Whoever's on a crate stays on it
        java.util.Comparator<Npc> order = java.util.Comparator.<Npc>comparingInt(n -> his(n, n.duty == null ? 0 : n.duty.x, n.duty == null ? 0 : n.duty.z) ? 0 : 1).thenComparingLong(n -> n.id);
        int want = left.size() + loose.size() > 4 ? 3 : 2;
        if (hands.size() < want) { List<Npc> team = new ArrayList<>(tac(r)); team.removeIf(this::busy); team.sort(order); for (Npc n : team) if (hands.size() < want) hands.add(n); }
        hands.sort(order);
        if (hands.size() > want) hands = hands.subList(0, want);
        for (Npc n : hands) {
            float bx = 0, bz = 0; double bd = 1e9; Object pick = null;
            for (Container c : left) { double d = n.distTo(c.x, c.z); if (his(n, c.x, c.z)) d -= 6; else if (r.rummaging.containsKey(c.id) || near(hands, n, c.x, c.z)) d += 20; if (d < bd) { bd = d; pick = c; bx = c.x; bz = c.z; } }
            for (GroundItem i : loose) { double d = n.distTo(i.x, i.z) + 1; if (his(n, i.x, i.z)) d -= 6; else if (near(hands, n, i.x, i.z)) d += 20; if (d < bd) { bd = d; pick = i; bx = i.x; bz = i.z; } }
            if (pick == null) continue;
            if (n.duty == null || n.duty.kind != Duty.Kind.SCENE || Math.hypot(n.duty.x - bx, n.duty.z - bz) > .5) {
                n.duty = new Duty(Duty.Kind.SCENE, 1, bx, bz, 0, false, g.time + 45, "searching the building");
                n.duty.within = 1.3f; n.nextThink = 0;
            }
            n.duty.faceYaw = (float) Math.atan2(-(bx - n.x), -(bz - n.z)); n.duty.focusUntil = g.time + 1;
            if (n.distTo(bx, bz) > 1.9f) {
                if (r.slow.computeIfAbsent(n.id, k -> g.time) < g.time - 10) { r.slow.put(n.id, g.time); r.note(String.format("%s still %.1f m off %s at %.1f,%.1f: %s, stuck %s", n.name, n.distTo(bx, bz), pick instanceof Container c ? c.name : "something on the floor", bx, bz, n.lastOutcome, n.stuck)); }
                continue;
            }
            r.slow.remove(n.id);
            if (pick instanceof Container c) {
                Double at = r.rummaging.get(c.id);
                if (at == null) { r.rummaging.put(c.id, g.time); n.grab(g.time, c.x, c.y + .4f, c.z); continue; }
                if (g.time - at < RUMMAGE) { if (g.time - n.grabAt > .8) n.grab(g.time, c.x, c.y + .4f, c.z); continue; }
                r.searched.add(c.id); r.rummaging.remove(c.id);
                bag(r, n, c);
            } else if (pick instanceof GroundItem i) {
                n.lift(g.time, i); i.vanish(g); store(i.stack);
                city.loadout.dropped.remove(i.stack.origin);
                Drug d = Drug.of(i.stack.def);
                if (d != null) { r.took.merge(i.stack.def.id, i.stack.amount, Integer::sum); r.packages++; r.haul.merge(d, i.stack.amount, Integer::sum); } else if (r.theirs.containsKey(i.stack.origin)) secured(i.stack, n); else r.guns++;
                if (n.speech == null) g.ai.say(n, d == null ? "Weapon secured." : "Drugs on the floor here. Bagging it.");
                g.state.commit("EvidenceSeized", n.id, 0, DevCity.CITY, Evidence.locker(g).id, i.stack.def.name + " (search warrant)");
            }
        }
    }
    /** Already on it: finish that one before looking at the next. */
    private static boolean his(Npc n, float x, float z) { return n.duty != null && n.duty.kind == Duty.Kind.SCENE && n.duty.why.equals("searching the building") && Math.hypot(n.duty.x - x, n.duty.z - z) < .5; }
    private boolean near(List<Npc> hands, Npc me, float x, float z) { for (Npc o : hands) if (o != me && o.duty != null && Math.hypot(o.duty.x - x, o.duty.z - z) < .5) return true; return false; }
    private void bag(Raid r, Npc n, Container c) {
        Map<Drug, Integer> found = new java.util.EnumMap<>(Drug.class); int guns = 0;
        for (int i = 0; i < c.contents.size(); i++) {
            ItemStack s = c.contents.get(i);
            if (s == null) continue;
            Drug d = Drug.of(s.def); boolean gun = dark.item.CityItems.firearm(s.def);
            if (d == null && !gun && !s.stolen && s.def != dark.item.CityItems.SEALED_SUPPLIES && s.def != dark.item.CityItems.COMPONENT_LOT) continue;
            c.contents.set(i, null); store(s);
            if (d != null) { r.took.merge(s.def.id, s.amount, Integer::sum); found.merge(d, s.amount, Integer::sum); r.packages++; r.haul.merge(d, s.amount, Integer::sum); }
            if (gun) { guns++; if (r.theirs.containsKey(s.origin)) secured(s, n); else r.guns++; }
            // not drugs, not guns, still going in the van
            if (d == null && !gun) { r.lots++; r.took.merge(s.def.id, s.amount, Integer::sum); }
            g.state.commit("EvidenceSeized", n.id, 0, DevCity.CITY, Evidence.locker(g).id, s.amount + " " + s.def.name + " (search warrant)");
        }
        String said = null;
        for (var e : found.entrySet()) { said = "Got " + e.getKey().name().toLowerCase(java.util.Locale.ROOT) + " here. " + e.getKey().measure(e.getValue()).replace(" g", " grams").replace("pcs", "pieces") + "."; }
        if (found.size() > 1) said = "Jackpot. " + found.size() + " different kinds in here.";
        if (said == null) said = guns > 0 ? "Guns in here." : r.dumped > 0 ? "Empty. They got to it first." : "Nothing in this one.";
        n.speechUntil = g.time - 1; g.ai.say(n, said);
        r.note(n.name + " searched " + c.name + ": " + found + ", guns " + guns);
    }
    private void store(ItemStack s) {
        Container ev = Evidence.locker(g);
        if (!ev.contents.canAdd(s)) ev.contents.growRows(ev.contents.h + 4);
        ev.contents.add(s);
    }

    /** Bagged, by anybody with a badge, off anything: it still came out of this building. */
    public void secured(ItemStack s, Npc by) {
        Raid r = now; if (r == null || !r.theirs.containsKey(s.origin)) return;
        r.note("gun: " + g.nameOf(r.theirs.remove(s.origin)) + "'s " + s.def.name + " bagged by " + by.name + ", evidence"); r.guns++;
    }
    /** Follows each gun from hand to floor to bag, for the log. */
    private void guns(Raid r) {
        for (var e : r.theirs.entrySet()) {
            String at = "lost sight of"; ItemStack is = null;
            for (long id : r.suspects) if (g.actor(id) instanceof Npc s) {
                ItemStack m = s.eq.get(rpg.item.ItemDef.Slot.MAIN);
                if (m != null && m.origin == e.getKey()) { is = m; at = (s.sheathed ? "put away by " : "in the hand of ") + s.name; }
                for (var grid : s.grids()) for (ItemStack k : grid.stacks()) if (k != null && k.origin == e.getKey()) { is = k; at = "on " + s.name; }
            }
            if (is == null) for (var o : g.objects.all()) if (o instanceof GroundItem i && i.exists() && i.stack.origin == e.getKey()) { is = i.stack; at = String.format("on the floor at %.0f,%.0f", i.x, i.z); }
                else if (o instanceof Container c) for (ItemStack k : c.contents.stacks()) if (k != null && k.origin == e.getKey()) { is = k; at = "in the " + c.name; }
            String was = r.whereabouts.put(e.getKey(), at);
            if (was != null && !was.equals(at) && !(was.startsWith("on the floor") && at.startsWith("on the floor"))) r.note("gun: " + g.nameOf(e.getValue()) + "'s " + (is == null ? "" : is.def.name + " ") + at);
        }
    }

    private void finish(Raid r, String why) {
        // nobody gets forgotten about: whoever got out is somebody's job by name before the vans go
        for (long id : r.suspects) {
            if (!(g.actor(id) instanceof Npc s) || out(s) || s.restraint != 0) continue;
            r.gone.add(id); var k = city.apprehension.cases.get(id); Npc by = null;
            if (k != null && k.step != Apprehension.Step.LAPSED && k.officers.stream().anyMatch(o -> g.actor(o) instanceof Npc m && !out(m))) { r.note(s.name + " still out, " + k.step.name().toLowerCase(java.util.Locale.ROOT)); continue; }
            for (Npc n : pat(r)) if (by == null || n.distTo(s) < by.distTo(s)) by = n;
            if (by == null) for (Npc n : tac(r)) if (by == null || n.distTo(s) < by.distTo(s)) by = n;
            if (by == null) continue;
            city.apprehension.warrant(s, by); city.enforcement.radio(by, "One got out. " + s.name + ". I'll find them.");
            r.note(s.name + " got out, " + by.name + " has them");
        }
        Npc lead = null;
        for (Npc n : tac(r)) { lead = n; break; }
        if (lead == null) for (Npc n : pat(r)) { lead = n; break; }
        if (lead != null) {
            long in = r.suspects.stream().filter(id -> g.actor(id) instanceof Npc s && g.law.inCustody(s)).count();
            lead.speechUntil = g.time - 1;
            g.ai.say(lead, r.packages > 0 ? "That's everything. " + r.packages + (r.packages == 1 ? " package, " : " packages, ") + in + " in custody. Wrap it up." : in > 0 ? "No drugs. " + in + " in custody. Wrap it up." : "Nothing here. Wrap it up.");
        }
        phase(r, Phase.DONE); r.note(why);
        last = r; lastEnded = g.state.minutes; r.event = g.state.newEntityId();
        tell(r);
        for (var e : r.took.entrySet()) if (city.market.short_(e.getKey(), e.getValue())) bids++;
        for (List<Long> l : List.of(r.tactical, r.patrol)) for (long id : l) if (g.actor(id) instanceof Npc n && n.duty != null && (n.duty.kind == Duty.Kind.CLEAR || n.duty.kind == Duty.Kind.CORDON || n.duty.kind == Duty.Kind.SCENE)) { n.duty = null; n.nextThink = 0; }
        g.state.commit("WarrantFinished", lead == null ? 0 : lead.id, 0, DevCity.CITY, 0, r.packages + " packages, " + r.guns + " guns, " + r.lots + " other, " + r.dumped + " destroyed: " + why);
    }

    // ------------------------------------------------------------------ odds and ends
    /** One of their own on the floor isn't evidence. Keep your hands out of their pockets. */
    private boolean ours(Container c) { return c instanceof rpg.objects.Corpse k && g.actor(k.body) instanceof Npc n && (n.watch() || n.soldier); }
    private boolean out(Npc n) { return !n.alive || city.recovery.isDowned(n) || g.law.inCustody(n); }
    private boolean busy(Npc n) {
        if (n.fightTarget != 0 || n.reacting || n.restraint != 0 || n.duty != null && n.duty.kind == Duty.Kind.ESCORT) return true;
        for (var c : city.apprehension.cases.values()) if (c.officers.contains(n.id)) return true;
        return false;
    }
    private boolean indoors(Raid r, Npc n) { for (float[] p : r.rooms) if (n.distTo(p[0], p[1]) < 1.6f) return true; return false; }
    private List<Npc> up(List<Long> ids) { List<Npc> l = new ArrayList<>(); for (long id : ids) if (g.actor(id) instanceof Npc n && !out(n)) l.add(n); return l; }
    private List<Npc> tac(Raid r) { return up(r.tactical); }
    private List<Npc> pat(Raid r) { return up(r.patrol); }
    Door nearestDoor(Npc n) { Door b = null; for (Door d : g.objects.doors()) if (!d.removed && n.distTo(d.x, d.z) < 20 && (b == null || n.distTo(d.x, d.z) < n.distTo(b.x, b.z))) b = d; return b; }
    List<Container> stash(Raid r) {
        List<Container> l = new ArrayList<>();
        for (var o : g.objects.all()) if (o instanceof Container c && r.holds(c.x, c.z)) for (ItemStack s : c.contents.stacks()) if (s != null && Drug.of(s.def) != null) { l.add(c); break; }
        return l;
    }
}
