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
import rpg.ai.AiSystem;
import rpg.ai.Duty;
import rpg.actor.Actor;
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
    /** The same with a door stood wide open: they can see each other, nobody's walking over to answer anything (s). */
    static final double WIDE = 3.5;
    /** Between the last one getting to the wall and the first knock (s). */
    static final double BREATH = 3.3;
    /** How long the boss waits for the last man once most of them are on the wall (s). */
    static final double PATIENCE = 10;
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
        double mostAt = -1; public double setAt = -1; public boolean made, wide; boolean fist; final Set<String> did = new HashSet<>();
        final Set<Integer> cleared = new HashSet<>();
        final Map<Long, Integer> assigned = new HashMap<>(), first = new HashMap<>(); final Map<Long, Double> firstAt = new HashMap<>(); final java.util.Set<Long> been = new java.util.HashSet<>(); final java.util.Set<String> longWay = new java.util.TreeSet<>();
        final Set<Long> met = new HashSet<>(), searched = new HashSet<>();
        final Map<Long, Double> rummaging = new HashMap<>(), dumping = new HashMap<>();
        public final List<String> log = new ArrayList<>();
        public final RaidNerve nerve = new RaidNerve(g, city, this);
        /** Held the door for somebody walking out; pulled back once; patrol who picked up a rifle's work. */
        public int lots;
        /** Where the seller works, while he's still to be fetched. */
        public float[] corner; long toCorner;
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
        for (float[] w : want) r.posts.add(post(r, w[0], w[1]));
        r.strength = r.tactical.size();
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s) { if (dark.item.CityItems.firearm(s.main())) r.theirs.put(s.eq.get(rpg.item.ItemDef.Slot.MAIN).origin, id); for (var grid : s.grids()) for (ItemStack k : grid.stacks()) if (k != null && dark.item.CityItems.firearm(k.def)) r.theirs.put(k.origin, id); }
        now = r; pulls.clear(); back.clear(); lookedUp.clear(); cameFor.clear(); shot.clear(); once.clear(); bandaged.clear(); pressing.clear(); patTried.clear(); facing.clear(); lookedDown.clear(); slowed.clear(); patted.clear(); patting.clear(); talkAt = 0; crewTurn = false; said.clear(); floored.clear(); hitSeen.clear(); vigil.clear(); tender.clear(); called.clear(); wentIn.clear(); reaching.clear(); grabbed.clear(); ordered.clear();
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
            n.remember(new rpg.ai.Memory("RAID", 0, 0, DevCity.CITY, g.state.minutes, 1, "witnessed", r.event, r.packages, what), Npc.MEMORIES);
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
    public boolean armed(Npc n) { return now != null && now.phase != Phase.DONE && (now.tactical.contains(n.id) || now.patrol.contains(n.id) && now.phase != Phase.SEARCH) && n.restraint == 0 && !tender.containsValue(n.id); }
    /** On this raid, inside or out. Whatever else is going off, somebody else can go. */
    /** The door went and what his body did was get small, stop dead or put its hands up. */
    public boolean shaken(Npc s) {
        if (floored.contains(s.id) && now != null && now.phase != Phase.DONE) return true;
        var j = now == null || now.phase == Phase.DONE ? null : now.nerve.jolted.get(s.id);
        return (j == RaidNerve.Jolt.SHRINK || j == RaidNerve.Jolt.FREEZE || j == RaidNerve.Jolt.HANDS_UP) && s.gunShotAt < now.began;
    }
    public boolean on(Npc n) { return now != null && now.phase != Phase.DONE && (now.tactical.contains(n.id) || now.patrol.contains(n.id)); }
    public boolean clearing(Npc n) { return now != null && now.phase != Phase.DONE && now.tactical.contains(n.id); }
    /** The stack's set but nobody's given the word. */
    // ------------------------------------------------------------------ the public
    /** How close is too close, and how far back they get put (m from the walls). */
    static final float TAPE = 9, BEHIND = 13;
    /** Who's been sent back, where to, and when somebody last told them. */
    public final Map<Long, float[]> backed = new HashMap<>();
    private final Map<Long, Double> warnedOff = new HashMap<>();
    /**
     * Todd: a bloke on his way to work walked through the stack and stood in front of the knock. Not on my raid. Anybody
     * who strays in gets sent back over the road, and stays there gawping till the shooting part's over.
     */
    public boolean keptBack(Npc n) {
        Raid r = now;
        if (r == null || r.phase == Phase.DONE || r.phase == Phase.SEARCH) { if (!backed.isEmpty()) { backed.clear(); warnedOff.clear(); } return false; }
        if (n.watch() || n.soldier || n.fightTarget != 0 || n.fearOf != 0 || n.duty != null || n.restraint != 0 || r.suspects.contains(n.id) || city.roles.crew(n.id) != null || r.holds(n.x, n.z)) return false;
        float[] to = backed.get(n.id);
        if (to == null) {
            if (off(r, n.x, n.z) > TAPE) return false;
            to = across(r, n); if (to == null) return false;
            backed.put(n.id, to);
        }
        // whoever's on the corner: a hand up while it's quiet, a voice as well once it isn't
        Npc cop = null; for (Npc p : pat(r)) if (!busy(p) && p.distTo(n) < 14 && (cop == null || p.distTo(n) < cop.distTo(n)) && g.ai.canSee(p, n)) cop = p;
        if (cop != null && off(r, n.x, n.z) < TAPE + 1 && g.time - warnedOff.getOrDefault(cop.id, -99d) > 3.5) {
            warnedOff.put(cop.id, g.time); cop.palmAt = g.time; cop.glance(g.time, n.x, n.z, 1.6f); cop.wantYaw = (float) Math.atan2(-(n.x - cop.x), -(n.z - cop.z));
            if (r.phase != Phase.STACK) { cop.speechUntil = g.time - 1; g.ai.say(cop, new String[]{"Back up! Other side of the street!", "Stay back! Police!", "Not this way. Go round!"}[(int) ((cop.id + (long) g.time) % 3)]); }
            r.note(cop.name + " sends " + n.name + " back");
        }
        if (n.distTo(to[0], to[1]) > 1.2) { g.ai.brain().travel(n, to[0], r.floor, to[1], off(r, n.x, n.z) < TAPE, .8f); if (n.routine != null) n.routine.doing = "getting out of the way"; return true; }
        g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(-((r.x0 + r.x1 + 1) / 2f - n.x), -((r.z0 + r.z1 + 1) / 2f - n.z));
        if (n.routine != null) n.routine.doing = "watching the raid";
        return true;
    }
    /** How far outside the walls a spot is. */
    private static double off(Raid r, float x, float z) { return Math.hypot(Math.max(0, Math.max(r.x0 - x, x - r.x1 - 1)), Math.max(0, Math.max(r.z0 - z, z - r.z1 - 1))); }
    /** The nearest place to stand that's far enough off, can see it, and hasn't got somebody in it. */
    private float[] across(Raid r, Npc n) {
        float[] best = null; double bd = 1e9;
        for (int dx = -18; dx <= 18; dx += 2) for (int dz = -18; dz <= 18; dz += 2) {
            float x = (float) Math.floor(n.x) + dx + .5f, z = (float) Math.floor(n.z) + dz + .5f; double d = off(r, x, z);
            if (d < BEHIND || d > BEHIND + 7 || !DevCity.inCity(x, z) || !g.vox.navigation.validPoint(x, r.floor, z, q -> false)) continue;
            // not through the building to get there
            if (!g.vox.sight(n.x, r.floor + 1.5f, n.z, x, r.floor + 1.5f, z)) d += 14;
            double v = Math.hypot(dx, dz) + d * .2; for (float[] o : backed.values()) if (Math.hypot(o[0] - x, o[1] - z) < 1.6) v += 20;
            if (v < bd) { bd = v; best = new float[]{x, z}; }
        }
        return best;
    }

    /** Todd: going in, the lamps are on. Noon or midnight, from the knock till the place is clear. */
    public boolean lampsOn() { return now != null && (now.phase == Phase.KNOCK || now.phase == Phase.ENTRY || now.phase == Phase.REGROUP); }
    public boolean entryLamp(Actor a) { return a != null && lampsOn() && now.tactical.contains(a.id); }
    /** Every one of these costs the graphics card. The four nearest the camera get a real light, the rest are just holding a gun. */
    public boolean lampDrawn(Actor a, float x, float y, float z) {
        double d = Math.hypot(Math.hypot(a.x - x, a.z - z), a.y - y); int nearer = 0;
        for (long id : now.tactical) if (id != a.id && g.actor(id) instanceof Npc q && q.alive && q.loaded && !q.sheathed && Math.hypot(Math.hypot(q.x - x, q.z - z), q.y - y) < d) nearer++;
        return nearer < 4;
    }
    void doorWent(Door d) { if (now != null && now.phase != Phase.DONE && now.holds(d.x, d.z)) now.nerve.went(d); }
    /** In the room with them coming through the door: nobody gets to think it over. */
    boolean inThere(Npc s) { return now != null && now.phase == Phase.ENTRY && now.suspects.contains(s.id) && now.holds(s.x, s.z); }
    /** Where somebody inside a raid legs it to (null: he isn't in one). */
    float[] bolt(Npc s) { return now != null && now.phase != Phase.DONE && now.suspects.contains(s.id) && now.holds(s.x, s.z) ? now.nerve.bolt(s) : null; }
    /** Somebody on the team changed his mind: why goes in the log. */
    void said(String why) { if (now != null) now.note(why); }
    boolean waiting(Npc n) { return clearing(n) && (now.phase == Phase.STACK || now.phase == Phase.KNOCK); }
    /** How long a stack gets to put its own door in before going round to somebody else's (s). */
    static final double OWN_DOOR = 20;
    /** The door he's been given, till it's open. Locked or not: nobody strolls in ahead of the knock because it happens to be open. */
    Door line(Npc n) {
        Raid r = now;
        // Todd: a foot over the step doesn't let him off. Before the word he's still got a wall to stand on, so out he comes
        if (r == null || !clearing(n) || r.holds(n.x, n.z) && !waiting(n)) return null;
        boolean entry = r.phase == Phase.ENTRY && !r.pulled && g.time - r.since < OWN_DOOR;
        if (!waiting(n) && !entry) return null;
        if (r.lines.isEmpty()) split(r);
        Door d = r.lines.get(n.id);
        if (d == null || d.removed) return null;
        var b = city.breaches.byDoor.get(d.id);
        return entry && (b == null || b.open || !d.locked && g.time - r.since > Breaches.WORD + .5) ? null : d;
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
    boolean keeps(long who) { return now != null && now.phase != Phase.DONE && now.suspects.contains(who) && !(now.phase == Phase.SEARCH && (patted.contains(who) && g.time - now.since > 3 && !lastOut(who) || g.time - now.since > 12 && !lastOut(who))); }

    // ------------------------------------------------------------------ the job
    public void update() {
        Raid r = now;
        if (r == null || r.phase == Phase.DONE) return;
        if (r.phase == Phase.ENTRY) city.breaches.tryHandles(r.tactical);
        muzzles(r);
        r.nerve.jolts();   // a third of a second's too quick for four looks a second
        hauls(r);
        if (g.time < next) return;
        next = g.time + 0.25;
        if (tac(r).isEmpty() && r.phase != Phase.SEARCH && r.phase != Phase.REGROUP) { if (r.phase == Phase.ENTRY && !r.pulled && pat(r).size() >= 3) pull(r); else { finish(r, "no team left to finish it"); return; } }
        r.nerve.update();
        see(r); floored(r); guns(r); fallen(r);
        switch (r.phase) {
            case STACK -> stack(r);
            case KNOCK -> {
                double t = g.time - r.since;
                // hands up and walking: nobody puts a door in on somebody who's opening it
                if (r.nerve.anyoneComing() && t < WAIT + COMING) { if (!r.held) { r.held = true; r.note("holding: somebody's coming out"); order(r, "Hold! Hold! Someone's coming out!"); } }
                else if (r.blown || loud(r)) { r.blown = true; order(r, "Shots fired! Go, go!"); phase(r, Phase.ENTRY); }
                else if (t > FLUSH && r.dumped > 0) { order(r, "They're flushing it! Take the door!"); phase(r, Phase.ENTRY); }
                else if (t > (r.wide ? WIDE : WAIT)) { order(r, r.wide ? "Door's open. Go, go!" : "No answer. Take it!"); phase(r, Phase.ENTRY); }
            }
            case REGROUP -> regroup(r);
            case ENTRY -> entry(r);
            case SEARCH -> search(r);
            default -> { }
        }
        if (r.phase == Phase.DONE) return;
        passing(r);
        after(r);
        tasks(r);
        dump(r);
    }
    /** How long they'll hold the door for somebody walking out of it, and how long to get back out of a bad one (s). */
    static final double COMING = 18, BACK = 12;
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
    private void phase(Raid r, Phase p) { r.phase = p; r.since = g.time; r.note(p.toString()); if (p == Phase.ENTRY && !r.pulled) city.breaches.tryHandles(r.tactical); if (p == Phase.KNOCK) city.life.knocked(); }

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
        // most of them are on the wall: the last man gets ten seconds, then they go with who they've got
        if (r.mostAt < 0 && set * 3 >= tac(r).size() * 2) r.mostAt = g.time;
        if (r.mostAt >= 0 && g.time - r.mostAt > PATIENCE) late = true;
        boolean go = all || late;
        if (r.blown) { if (set > 0 && g.time - r.stackedAt > 1.5 || late) phase(r, Phase.ENTRY); return; }   // they know. no speech
        if (!go) { waitingAbout(); return; }
        // everybody's set. Nobody moves, nobody talks, and then the fist
        if (r.setAt < 0) { r.setAt = g.time; if (!all) r.note("going without the last of them"); }
        // somebody in the street's yelled it: no surprise left to wait for. What the house has seen through a window, they can't know
        double breath = r.made ? Actor.Entry.KNOCK.contact : BREATH;
        if (!r.made) wall(r);
        if (!r.fist && g.time - r.setAt >= breath - Actor.Entry.KNOCK.contact) { r.fist = true; for (var b : city.breaches.byDoor.values()) if (!b.open) city.breaches.knock(b); }
        if (g.time - r.setAt < breath) return;
        if (!all) for (Npc n : tac(r)) if (city.breaches.byDoor.values().stream().noneMatch(b -> b.stacked.contains(n.id))) { r.astray++;
            r.note(String.format("never stacked: %s at %.1f,%.1f, %s, in the way %s%s", n.name, n.x, n.z, n.lastOutcome, city.breaches.inTheWay(n), n.duty == null ? "" : String.format(", for %.1f,%.1f: ", n.duty.x, n.duty.z) + city.breaches.why(n, n.duty.x, n.duty.y, n.duty.z))); }
        Npc lead = Command.lead(g, r.tactical, (r.x0 + r.x1) / 2f, (r.z0 + r.z1) / 2f);
        // Hoodie: they stood there and knocked on a door that was wide open. Who the fuck does that. An open one gets shouted through,
        // a shut one still gets the fist
        boolean shut = false;
        for (var b : city.breaches.byDoor.values()) if (!b.open && !b.stacked.isEmpty()) {
            if (!b.door.open) { shut = true; continue; }
            r.wide = true; r.note(b.door.name + " is open already, no knock");
            Npc front = city.breaches.first(b);
            if (front != null && front != lead) { front.speechUntil = g.time - 1; g.ai.say(front, "Police! We can see you! Hands up, all of you!"); }
        }
        if (lead != null) { lead.speechUntil = g.time - 1; g.ai.say(lead, shut ? "Police! Search warrant! Open the door!" : "Police! Search warrant! Come out with your hands up!"); }
        if (!r.fist) for (var b : city.breaches.byDoor.values()) if (!b.open) city.breaches.knock(b);
        phase(r, Phase.KNOCK);
        heard(r); rattle(r);
    }

    /** Still waiting on the last man: up the street, at the bloke beside him, at the windows. Each in his own time. */
    private void waitingAbout() {
        for (var b : city.breaches.byDoor.values()) if (!b.open) for (long id : b.stacked) {
            if (!(g.actor(id) instanceof Npc n) || !n.alive || g.time - n.glanceAt < 2 + 2.4 * g.roll(id, (long) (n.glanceAt * 10))) continue;
            double q = g.roll(id, (long) (g.time * 4)); float w = q < .35 ? 3 : q < .7 ? -3 : 0;
            n.glance(g.time, n.x + b.ox * 4 + b.ax * w, n.z + b.oz * 4 + b.az * w, 1.1f + .5f * (float) q);
            if (q > .8 && city.breaches.ahead(n) != null) n.squeezeAt = g.time;
        }
    }

    /**
     * Held breath, not a photograph. Fist up from the boss, each front man looks back, the hand behind him squeezes his
     * shoulder, he nods. The one on his own side of the door minds the street. One thing at a time.
     */
    private void wall(Raid r) {
        double t = g.time - r.setAt; int k = 0;
        Npc lead = Command.lead(g, r.tactical, (r.x0 + r.x1) / 2f, (r.z0 + r.z1) / 2f);
        if (lead != null && r.did.add("fist")) lead.fistAt = g.time;
        for (var b : city.breaches.byDoor.values()) {
            if (b.open) continue;
            Npc front = city.breaches.first(b); if (front == null) continue;
            double late = .3 * k++; String d = b.door.id + " ";
            for (long id : b.stacked) if (g.actor(id) instanceof Npc n && n.alive && n != front) {
                if (city.breaches.ahead(n) == front) {
                    if (t > .2 + late && r.did.add(d + "back")) front.glance(g.time, n.x, n.z, 1.15f);
                    if (t > .6 + late && r.did.add(d + "squeeze")) n.squeezeAt = g.time;
                    if (t > 1.3 + late && r.did.add(d + "nod")) front.nodAt = g.time;
                } else if (t > .9 + late && r.did.add(d + "street")) n.glance(g.time, n.x + b.ox * 6 + b.ax * 2, n.z + b.oz * 6 + b.az * 2, 1.1f);
            }
        }
    }
    /** Somewhere on that corner a sane man would stand: something solid in front of him, out of line with the doors, and not on show to the front room. */
    private float[] post(Raid r, float wx, float wz) {
        float[] best = null; double bd = 1e9; List<Door> ways = r.nerve.ways();
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
            float x = (float) Math.floor(wx) + dx + .5f, z = (float) Math.floor(wz) + dz + .5f;
            if (r.holds(x, z) || !g.vox.navigation.validPoint(x, r.floor, z, d -> false)) continue;
            double v = Math.hypot(x - wx, z - wz) * .35;
            for (float[] p : r.posts) if (Math.hypot(p[0] - x, p[1] - z) < 5) v += 10;
            for (Door d : ways) { float[] o = r.nerve.outside(d, 6); boolean ns = Math.abs(o[0] - d.x) < .1; if ((ns ? Math.abs(x - d.x) : Math.abs(z - d.z)) < 2.2 && (ns ? (z - d.z) * (o[1] - d.z) : (x - d.x) * (o[0] - d.x)) > 0) v += 8; }
            float cx = Math.max(r.x0, Math.min(r.x1 + 1, x)) - x, cz = Math.max(r.z0, Math.min(r.z1 + 1, z)) - z, l = (float) Math.max(.1, Math.hypot(cx, cz));
            if (g.vox.solid((int) Math.floor(x + cx / l * .95f), r.floor, (int) Math.floor(z + cz / l * .95f))) v -= 3;
            int seen = 0; for (int i = 0; i < r.rooms.size(); i += 7) { float[] p = r.rooms.get(i); if (g.vox.sight(x, r.floor + 1.6f, z, p[0], r.floor + 1.5f, p[1])) seen++; }
            v += seen * .6;
            if (v < bd) { bd = v; best = new float[]{x, z}; }
        }
        return best != null ? best : city.apprehension.searchPoint(wx, wz);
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
        int best = -1; double bd = 1e9; List<Container> stash = stash(r);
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
            for (int k : taken) { float[] q = r.rooms.get(k); if (Math.hypot(p[0] - q[0], p[1] - q[1]) < 1.5) score += 14; }
            for (Npc m : up(r.suspects)) if (m != s && (Math.hypot(p[0] - m.x, p[1] - m.z) < 1.3 || m.duty != null && Math.hypot(p[0] - m.duty.x, p[1] - m.duty.z) < 1.3)) score += 60;
            // somebody's about to come through here with an armful of weed
            for (Container k : stash) if (Math.hypot(p[0] - k.x, p[1] - k.z) < 1.9) score += 9;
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
        // Todd: closest one first. He was shouting at a man across the room with another stood at his elbow
        List<Long> who = new ArrayList<>(r.suspects);
        if (r.phase == Phase.ENTRY) { Map<Long, Double> off = new HashMap<>(); for (long id : who) { double q = 99; if (g.actor(id) instanceof Npc s) for (Npc o : tac(r)) if (!inTheHole(r, o)) q = Math.min(q, o.distTo(s)); off.put(id, q); } who.sort(java.util.Comparator.comparingDouble(off::get)); }
        for (long id : who) {
            if (!(g.actor(id) instanceof Npc s) || out(s)) continue;
            var k = city.apprehension.cases.get(id);
            if (k == null && r.nerve.givingUp(s)) continue;   // hands are already up: that's handled
            // a face at the window isn't an arrest: nobody goes for anyone in there till the word's given
            if (k == null && !r.blown && (r.phase == Phase.STACK || r.phase == Phase.KNOCK) && r.holds(s.x, s.z)) continue;
            boolean fighting = k != null && k.step == Apprehension.Step.FIGHT;
            // Todd: whoever's nearest with his hands free, not whoever's top of the list. One man was taking the whole room while his mates ran past them
            all.sort(java.util.Comparator.comparingDouble(o -> o.distTo(s) + (busy(o) ? 30 : 0)));
            boolean gun = s.main() != null && !s.main().natural && !s.sheathed;
            for (Npc o : all) {
                if (o.restraint != 0 || o.distTo(s) > SEE || !g.ai.canSee(o, s)) continue;
                // Todd: nobody stops in a doorway to nick somebody. In, off the line, then he's yours. Unless there's a gun in your face
                if (r.phase == Phase.ENTRY && r.tactical.contains(o.id) && r.holds(s.x, s.z) && inTheHole(r, o) && !drawnOn(s, o)) continue;
                // the lot outside stay out of it. One of them shouted through the open door and started the war before the ram landed
                if (k == null && r.phase == Phase.ENTRY && !r.tactical.contains(o.id) && r.holds(s.x, s.z) && !drawnOn(s, o)) continue;
                // Todd: nobody leaves the wall for a man in the street. He calls it in and the patrol lot have him
                if (!fighting && !r.blown && waiting(o)) {
                    if (k != null && !k.officers.isEmpty()) break;
                    Npc free = null; for (Npc q : pat(r)) if (!busy(q) && (free == null || q.distTo(s) < free.distTo(s))) free = q;
                    if (free == null) continue;
                    if (k == null) r.note(o.name + " called " + s.name + " in to " + free.name);
                    o = free;
                }
                // one at a time each: he can't hold four people and look at any of them
                if (k == null && r.phase == Phase.ENTRY && r.tactical.contains(o.id) && o.distTo(s) > 3 && asking(o)) continue;
                if (k == null) { k = city.apprehension.warrant(s, o); r.met.add(id); r.note(s.name + " met by " + o.name); }
                // he's got a gun in his hand: one talks, one covers. The cupboards can wait
                else if (gun && r.phase == Phase.ENTRY && k.step == Apprehension.Step.CONTACT && k.officers.size() < 2 && !busy(o) && o.distTo(s) < 12) { k.officers.add(o.id); r.note(o.name + " covering " + s.name); }
                else if (fighting && !k.officers.contains(o.id) || k.officers.isEmpty() && k.step != Apprehension.Step.LAPSED) k.officers.add(o.id);
                if (!fighting) break;
            }
        }
    }

    /** Shot, went down and that's that. */
    private final Set<Long> floored = new HashSet<>();
    private final Map<Long, Double> hitSeen = new HashMap<>();
    /** Todd: three times one of them got shot, stood up and got shot again. Three in four stay where they fell now, gun out of the hand, till somebody cuffs them. */
    private void floored(Raid r) {
        for (long id : r.suspects) {
            if (!(g.actor(id) instanceof Npc s) || !s.alive) continue;
            if (s.restraint != 0 || g.law.inCustody(s)) { if (floored.remove(id)) s.shockUntil = Math.min(s.shockUntil, g.time); continue; }
            if (floored.contains(id)) { if (s.reacting) s.shockUntil = g.time + 1; continue; }
            if (s.cs.lastRanged && g.time - s.cs.lastHurt < 1 && g.actor(s.cs.lastAttacker) instanceof Npc sh && sh.watch() && shot.add(id)) r.note(s.name + " has been shot");
            if (!s.reacting || !s.wentDown || !s.cs.lastRanged || !(g.actor(s.cs.lastAttacker) instanceof Npc by) || !by.watch() || g.time - s.cs.lastHurt > 1.5) continue;
            Double was = hitSeen.put(id, s.cs.lastHurt); if (was != null && was == s.cs.lastHurt || g.roll(id, (long) (s.cs.lastHurt * 100)) > .75) continue;
            Npc near = null; for (Npc n : tac(r)) if (near == null || n.distTo(s) < near.distTo(s)) near = n;
            if (near == null) continue;
            floored.add(id); s.shockUntil = g.time + 1;
            ItemStack gun = s.eq.get(rpg.item.ItemDef.Slot.MAIN);
            if (gun != null && dark.item.CityItems.firearm(gun.def)) { s.eq.set(rpg.item.ItemDef.Slot.MAIN, null); s.cs.aim = 0; g.objects.dropFrom(s, gun, 1f); city.policeArms.weaponDown(s, false); }
            city.apprehension.yield(s, near, "shot and on the floor");
            if (s.speech == null) g.ai.say(s, "I'm hit! I'm done, I'm done!");
            r.note(s.name + " shot by " + by.name + ", staying down");
        }
    }
    /** One of theirs on the floor -> who's with him. And who's been shouted about, and since when somebody's been with him. */
    private final Map<Long, Long> tender = new HashMap<>();
    /** Hurt man -> since when whoever's with him has had something else to look at. */
    private final Map<Long, Double> lookedUp = new HashMap<>();
    /** On his way to one of ours who's down, or already on him. Somebody else can go and be a hero. */
    public boolean helping(Npc n) { return tender.containsValue(n.id); }
    private final Map<Long, Double> called = new HashMap<>();
    private static final double WITH_HIM = 5;
    private final Set<Long> vigil = new HashSet<>();
    /** One of the team, tonight or on the last one. */
    public boolean ours(long id) { return now != null && (now.tactical.contains(id) || now.patrol.contains(id)); }
    /** One of theirs is on the floor in there with nobody by him. The pistols can wait. */
    public boolean oneDown(Npc n) {
        if (!on(n)) return false;
        for (long id : called.keySet()) if (!tender.containsKey(id) && g.actor(id) instanceof Npc d && !d.alive && d.distTo(n) < 20) return true;
        return false;
    }
    /**
     * Todd: Joseph got shot in the back and they stepped over him. Now somebody says it, somebody gets to him, somebody stands
     * over the pair of them, and somebody goes after whoever did it.
     */
    private void fallen(Raid r) {
        for (long id : both(r)) {
            if (!(g.actor(id) instanceof Npc d)) continue;
            if (d.alive && !city.recovery.isDowned(d)) { if (tender.remove(id) instanceof Long t && g.actor(t) instanceof Npc n) { n.tending = 0; n.duty = null; n.nextThink = 0; } continue; }
            Actor by = g.actor(d.cs.lastAttacker);
            if (!called.containsKey(id)) {
                Npc saw = null; for (long m : both(r)) if (m != id && g.actor(m) instanceof Npc n && !out(n) && n.distTo(d) < 25 && (saw == null || n.distTo(d) < saw.distTo(d)) && g.vox.sight(n.x, n.eyeY(), n.z, d.x, d.y + .5f, d.z)) saw = n;
                if (saw == null) continue;
                called.put(id, -1d);
                saw.speechUntil = g.time - 1; g.ai.say(saw, saw.id % 2 == 0 ? "Officer down! Officer down!" : d.name.split(" ")[0] + "'s hit! Officer down!");
                r.note(saw.name + " called " + d.name + " down");
                // the ones nearest whoever did it go and get him
                if (by instanceof Npc s && s.alive && !s.watch() && !g.law.inCustody(s)) {
                    var c = city.apprehension.cases.get(s.id);
                    List<Npc> near = new ArrayList<>(r.holds(s.x, s.z) ? tac(r) : pat(r)); near.removeIf(n -> n.id == id || busy(n)); near.sort(java.util.Comparator.comparingDouble(n -> n.distTo(s)));
                    if (c == null && !near.isEmpty()) c = city.apprehension.warrant(s, near.getFirst());
                    if (c != null) { c.allUnits = true; for (Npc n : near.subList(0, Math.min(2, near.size()))) if (!c.officers.contains(n.id)) c.officers.add(n.id); }
                    r.note(near.isEmpty() ? "nobody free to go after " + s.name : near.getFirst().name + " after " + s.name);
                }
            }
            double with = called.get(id); boolean dead = !city.recovery.revivable(d), gone = dead && with > 0 && g.time - with > WITH_HIM;
            // still shooting: they leave him. Building's clear: somebody comes back and stops with him
            if (gone && r.phase != Phase.SEARCH) {
                if (tender.remove(id) instanceof Long t && g.actor(t) instanceof Npc n) { n.tending = 0; n.duty = null; n.nextThink = 0; g.ai.say(n, "He's gone. Keep moving.".replace("He's", d.name.split(" ")[0] + "'s")); r.note(n.name + " left " + d.name); }
                continue;
            }
            Npc n = g.actor(tender.getOrDefault(id, 0L)) instanceof Npc t && !out(t) && t.fightTarget == 0 && !t.reacting ? t : null;
            if (n != null) lookedUp.remove(id);
            // Hoodie: he looks up because some bastard's shooting next to him, he doesn't resign. He was on him one second and we sent
            // a man from fourteen metres off to replace him. Head down again when it's over; eight seconds of it and it's somebody else's
            else if (g.actor(tender.getOrDefault(id, 0L)) instanceof Npc t && !out(t) && t.distTo(d) < 6 && g.time - lookedUp.computeIfAbsent(id, k -> g.time) < 8) { t.tending = 0; continue; }
            if (n == null) {
                lookedUp.remove(id);
                if (tender.remove(id) instanceof Long was && g.actor(was) instanceof Npc w) w.tending = 0;
                n = quickest(r, d);
                // somebody with a man in cuffs right there beats somebody free on the other side of the building
                Npc held = null; for (Npc t : tac(r)) if (t.fightTarget == 0 && !t.reacting && t.distTo(d) < 7 && city.arrests.canLetKneel(t) && (held == null || t.distTo(d) < held.distTo(d))) held = t;
                if (held != null && (n == null || n.distTo(d) > held.distTo(d) + 4) && city.arrests.letKneel(held)) { n = held; r.note(n.name + " left his prisoner for " + d.name); }
                if (n == null) continue;
                r.assigned.remove(n.id); tender.put(id, n.id); r.note(n.name + " to " + d.name);
            }
            // Hoodie: James was three metres off him and ran twenty past, because somebody across the room wanted backup
            if (n.hunt != null) { r.note(n.name + " stays on " + d.name + ", not after " + g.nameOf(n.hunt.target)); n.hunt = null; }
            String why = "getting to " + d.name;
            if (n.duty == null || !n.duty.why.equals(why)) { n.duty = new Duty(Duty.Kind.EVENT, 0, n.x, n.z, Float.NaN, true, g.time + 30, why); n.nextThink = 0; }
            n.duty.until = g.time + 30;
            if (!dead && drag(r, n, d)) { if (with < 0) called.put(id, g.time); continue; }
            if (n.tending != id && !city.arrests.getTo(n, d, n.duty)) continue;
            if (gone) { n.tending = id; n.tendStyle = Actor.TEND_SIT; n.tendX = d.x; n.tendY = d.y + .25f; n.tendZ = d.z; n.wantYaw = (float) Math.atan2(-(d.x - n.x), -(d.z - n.z)); if (vigil.add(id)) { g.ai.say(n, "I'll stop with him. You lot finish up."); r.note(n.name + " stays with " + d.name); } continue; }
            if (n.tending != id || stay.remove(id)) { n.tending = id; if (with < 0) called.put(id, g.time); n.speechUntil = g.time - 1; g.ai.say(n, "Stay with me! Come on, stay with me!"); r.note(n.name + " with " + d.name); cover(r, n, d, by); }
            n.tendStyle = Actor.TEND_PRESS; n.tendX = d.x; n.tendY = d.y + .2f; n.tendZ = d.z; n.wantYaw = (float) Math.atan2(-(d.x - n.x), -(d.z - n.z));
            if (!dead) city.recovery.press(d);
        }
    }
    /**
     * Hoodie: whoever's there first on his own two feet. We went by the ruler, picked a man sixteen metres off through a wall, and he
     * ran round the whole fucking building. Patrol only if they beat the team by a good bit, they've got a street to hold.
     */
    private Npc quickest(Raid r, Npc d) {
        List<Npc> near = new ArrayList<>(); for (long m : both(r)) if (m != d.id && g.actor(m) instanceof Npc t && !out(t) && !busy(t) && t.distTo(d) < 20) near.add(t);
        near.sort(java.util.Comparator.comparingDouble(t -> t.distTo(d)));
        Npc best = null; double bd = 1e9;
        for (Npc t : near.subList(0, Math.min(5, near.size()))) {
            double extra = r.tactical.contains(t.id) ? 0 : 4; if (t.distTo(d) + extra >= bd) continue;
            int[] way = t.distTo(d) < 2 ? new int[0] : g.vox.navigation.route(t.x, t.y, t.z, d.x, d.y, d.z, q -> true, false, t.id, t.routeBook, g.time, true);
            double m = 0; float px = t.x, pz = t.z;
            if (way == null) m = 30; else for (int leg : way) { float[] p = rpg.ai.Waypoints.point(leg); m += Math.hypot(p[0] - px, p[1] - pz); px = p[0]; pz = p[1]; }
            m += Math.hypot(d.x - px, d.z - pz) + extra;
            System.out.printf("    (helper) %s, %.1f m off, %.1f m on foot%s%n", t.name, t.distTo(d), m - extra, way == null ? ", no way found" : "");
            if (m - extra > t.distTo(d) * 1.8 + 3) detour(t, d.x, d.z);
            if (m < bd) { bd = m; best = t; }
        }
        return best;
    }
    /** For checks: is it the building that's in his way, or something he remembers about it? */
    private void detour(Npc t, float x, float z) {
        int[] way = g.vox.navigation.route(t.x, t.y, t.z, x, t.y, z, q -> true, false, t.id, null, g.time, true); double m = 0; float px = t.x, pz = t.z;
        if (way != null) for (int leg : way) { float[] p = rpg.ai.Waypoints.point(leg); m += Math.hypot(p[0] - px, p[1] - pz); px = p[0]; pz = p[1]; }
        StringBuilder bad = new StringBuilder(); for (var r : t.routeBook.routes) if (r.failures > 0 && r.avoidUntil > g.time) bad.append(String.format("%.1f,%.1f failed %d, %.0f s left; ", r.blockedX, r.blockedZ, r.failures, r.avoidUntil - g.time));
        System.out.printf("    (detour) %s from %.1f,%.1f to %.1f,%.1f: %s if he'd forgotten, remembers [%s]%n", t.name, t.x, t.z, x, z, way == null ? "no way" : String.format("%.1f m", m + Math.hypot(x - px, z - pz)), bad);
    }
    /** Hurt man -> the pull: which way, where he lay, since when, the last word on it, done, said. */
    private static final class Pull { float dx, dz, far, x, z; double at, toldAt, last; boolean done, said; }
    private final Map<Long, Pull> pulls = new HashMap<>();
    /** Just been pulled clear: same hands, now get him talking. */
    private final Set<Long> stay = new HashSet<>();
    /** Whoever's pulling -> {x, z, facing, when}. */
    private final Map<Long, double[]> back = new HashMap<>();
    private boolean inDoorway(double x, double z, double near) { for (Door w : now.nerve.ways()) if (Math.hypot(w.x - x, w.z - z) < near) return true; return false; }
    /** Going backwards with a man in his hands: where to, and which way he's facing. */
    public float[] hauling(Npc n) { double[] b = back.get(n.id); return b == null || g.time - b[3] > .1 ? null : new float[]{(float) b[0], (float) b[1], (float) b[2]}; }
    /**
     * Somebody lying in a doorway gets shot again and blocks the lot of us. Todd had them pulled to wherever there was most room, and
     * the puller had to get round to that side first, past a man who fills the whole fucking door. So: his way, whichever side he's on.
     */
    private boolean drag(Raid r, Npc n, Npc d) {
        Pull p = pulls.get(d.id);
        if (p == null) {
            if (!inDoorway(d.x, d.z, 1.2) || !city.arrests.there(n, d) || d.ragdoll == 0) return false;
            float nx = n.x - d.x, nz = n.z - d.z, nl = Math.max(.01f, (float) Math.hypot(nx, nz)); double best = -9; p = new Pull();
            for (float l = 1.6f; l < 3.7f; l += .4f) for (int k = 0; k < 24; k++) {
                float ux = (float) Math.sin(k * Math.PI / 12), uz = (float) Math.cos(k * Math.PI / 12), his = (ux * nx + uz * nz) / nl;
                float x = d.x + ux * l, z = d.z + uz * l, ax = d.x + ux * (l + 1), az = d.z + uz * (l + 1);
                // his side of the man, out of the door, and floor behind him to walk back on
                if (his < .6f || inDoorway(x, z, 1.5) || !g.vox.navigation.validPoint(x, d.y, z, q -> false) || !g.vox.navigation.validPoint(ax, d.y, az, q -> false) || !g.vox.clear(d.x, d.y + .5f, d.z, ax, d.y + .5f, az)) continue;
                double room = 2; for (Npc m : g.npcs) if (m != d && m != n && m.loaded && m.distTo(d) < 6) room = Math.min(room, m.distTo(x, z));
                double s = his * 2 + room - .5 * l; if (s > best) { best = s; p.dx = ux; p.dz = uz; p.far = l; }
            }
            p.x = d.x; p.z = d.z; p.at = p.toldAt = p.last = g.time; p.done = best < -8; pulls.put(d.id, p);
            r.note(p.done ? "nowhere to drag " + d.name : String.format("%s dragging %s clear, %.1f m", n.name, d.name, p.far));
        }
        return !p.done;
    }
    /**
     * Hoodie: the pull itself, every single frame. It used to sit in the four-looks-a-second part with an order that went stale after
     * a tenth, so he got one tug, forgot what he was doing and legged it the long way round. David moved a whole fucking centimetre.
     */
    private void hauls(Raid r) {
        for (var e : tender.entrySet()) {
            Pull p = pulls.get(e.getKey());
            if (p != null && !p.done && g.actor(e.getKey()) instanceof Npc d && g.actor(e.getValue()) instanceof Npc n && n.duty != null && !out(n) && !n.reacting && n.fightTarget == 0) haul(r, n, d, p);
        }
    }
    private void haul(Raid r, Npc n, Npc d, Pull p) {
        double moved = (d.x - p.x) * p.dx + (d.z - p.z) * p.dz;
        if (g.time - p.toldAt > 1) { p.toldAt = g.time; System.out.printf("    (drag) %s %.2f m of %.1f, %s %.2f m from him%n", d.name, moved, p.far, n.name, n.distTo(d)); }
        // not a word about it till he's actually shifted
        if (!p.said && moved > .25) { p.said = true; n.speechUntil = g.time - 1; g.ai.say(n, "I've got you. Moving you, moving you!"); }
        if (moved > p.far - .2 || g.time - p.at > 8) { p.done = true; n.tendStyle = Actor.TEND_PRESS; stay.add(d.id); back.remove(n.id); r.note(String.format("%s dragged %.1f m of %.1f in %.1f s", d.name, moved, p.far, g.time - p.at)); return; }
        // he backs off and the weight comes after him, never faster than he can walk it. Any softer than this and the floor wins:
        // friction took nearly all of it back every frame, a second of hauling was worth eight centimetres
        float ahead = (n.x - d.x) * p.dx + (n.z - d.z) * p.dz;
        // Hoodie: his legs won't get out of bed for less than a metre and a half, so he stood in the man's ribs. Aim well past it till
        // there's room between them, never further than the floor we looked at
        float room = ahead < 1.2f ? (float) Math.max(1.6, Math.min(2.8, p.far + 1 - moved)) : 1.6f;
        float bx = d.x + p.dx * room, bz = d.z + p.dz * room, yaw = (float) Math.atan2(-(d.x - n.x), -(d.z - n.z));
        back.put(n.id, new double[]{bx, bz, yaw, g.time}); n.duty.x = bx; n.duty.z = bz; n.duty.arrivedAt = -1; n.wantYaw = yaw;
        n.nextThink = Math.min(n.nextThink, g.time + (ahead < .8f ? 0 : .15));
        n.tending = d.id; n.tendStyle = Actor.TEND_DRAG; n.tendX = d.x + p.dx * .3f; n.tendY = d.y + .4f; n.tendZ = d.z + p.dz * .3f;
        if (g.time - p.at > .35 && ahead > .35f && n.distTo(d) < 1.9f) g.game.commands().ragdollCarry(d.ragdoll, p.dx, 0, p.dz, 1 - (float) Math.exp(-100 * Math.min(.1, g.time - p.last)));
        p.last = g.time;
    }
    /** Nobody steps over one of their own without looking down. */
    private final Set<Long> lookedDown = new HashSet<>();
    private void passing(Raid r) {
        for (long id : called.keySet()) if (g.actor(id) instanceof Npc d && (!d.alive || city.recovery.isDowned(d)))
            for (long m : both(r)) if (m != id && g.actor(m) instanceof Npc n && !out(n) && n.tending == 0 && n.distTo(d) < 1.9f && n.fightTarget == 0 && Math.hypot(n.vx, n.vz) > .6 && lookedDown.add(id * 100003 + m)) {
                n.glance(g.time, d.x, d.z, .8f); slowed.put(m, g.time + .5);
            }
        slowed.values().removeIf(t -> t < g.time);
    }
    private final Map<Long, Double> slowed = new HashMap<>();
    /** Half a second of it, then he's moving again. */
    public boolean slowed(Npc n) { return slowed.getOrDefault(n.id, 0d) > g.time; }
    private static List<Long> both(Raid r) { List<Long> l = new ArrayList<>(r.tactical); l.addAll(r.patrol); return l; }
    /** Somebody over the two of them, looking the way it came from. */
    private void cover(Raid r, Npc with, Npc d, Actor by) {
        Npc c = null; for (Npc n : tac(r)) if (n != with && !busy(n) && n.distTo(d) < 14 && (c == null || n.distTo(d) < c.distTo(d))) c = n;
        if (c == null) return;
        r.assigned.remove(c.id); c.duty = new Duty(Duty.Kind.SCENE, 1, c.x, c.z, by == null ? c.yaw : (float) Math.atan2(-(by.x - c.x), -(by.z - c.z)), false, g.time + WITH_HIM + 1, "covering " + with.name); c.duty.arrivedAt = g.time; c.nextThink = 0;
        r.note(c.name + " covering them");
    }
    // ------------------------------------------------------------------ once it's gone quiet
    /** Who's been patted down, and who's doing whom: officer -> {who, since when, 0 till he gets there}. */
    private final Set<Long> patted = new HashSet<>();
    private final Map<Long, double[]> patting = new HashMap<>();
    private final Set<Long> patTried = new HashSet<>(), pressing = new HashSet<>();
    private double talkAt; private boolean crewTurn; private final Set<String> said = new HashSet<>();
    /** Todd: the shooting stopped and so did everybody. One goes through their pockets, one watches the door, and people talk. */
    /** Nothing on but standing about, now it's clear. */
    private boolean loose(Npc n) { return !busy(n) && (n.duty == null || n.duty.kind == Duty.Kind.CLEAR || n.duty.kind == Duty.Kind.CORDON && n.id != now.toCorner || n.duty.why.equals("holding the building")); }
    /** The way out of the place for somebody being walked out of it. Null if they're not in it. */
    Door wayOut(Npc s) {
        if (now == null || !now.holds(s.x, s.z)) return null;
        Door b = null; for (Door d : now.nerve.ways()) if (d.open && (b == null || s.distTo(d.x, d.z) < s.distTo(b.x, b.z))) b = d; return b;
    }
    float[] doorway(Door d, float out) { return now.nerve.outside(d, out); }
    /** Said once a raid and not by everybody who walks past it. */
    private final Set<String> once = new HashSet<>();
    public boolean once(String what) { return once.add(what); }
    private final Set<Long> bandaged = new HashSet<>();
    /** Took a round off one of us tonight. Stays true once he's cuffed. */
    private final Set<Long> shot = new HashSet<>();
    /** One of the lot in there, whether or not anybody's opened a case on him yet. */
    public boolean wanted(Npc n) { return now != null && now.phase != Phase.DONE && now.suspects.contains(n.id); }
    /** Shot, still breathing, and still in there with people who can walk: they go last. */
    private boolean lastOut(long id) {
        if (!shot.contains(id) || g.time - now.since > 60) return false;
        if (!bandaged.contains(id)) return true;
        for (long x : now.suspects) if (x != id && !shot.contains(x) && g.actor(x) instanceof Npc s && s.alive && s.restraint == Actor.CUFFED && now.holds(s.x, s.z)) return true;
        return false;
    }
    /** Building's clear and he's only holding a wall up: he can walk somebody out. */
    boolean canFetch(Npc n) { return now != null && now.phase == Phase.SEARCH && on(n) && !out(n) && loose(n); }
    private void after(Raid r) {
        if (r.phase != Phase.SEARCH && r.phase != Phase.ENTRY) return;
        List<Npc> knelt = new ArrayList<>(); for (long id : r.suspects) if (g.actor(id) instanceof Npc s && s.alive && s.restraint == Actor.CUFFED && s.restraintStyle == Actor.R_KNEEL) knelt.add(s);
        for (var it = patting.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next(); double[] w = e.getValue();
            if (!(g.actor(e.getKey()) instanceof Npc n) || !(g.actor((long) w[0]) instanceof Npc s) || out(n) || n.fightTarget != 0 || n.reacting || !knelt.contains(s) || g.time - w[2] > 12 + (w[1] > 0 ? 4 : 0)) { if (g.actor(e.getKey()) instanceof Npc q && g.actor((long) w[0]) instanceof Npc v) r.note(String.format("%s gave up patting down %s: %.1f m off after %.1f s, knelt %b, fighting %b", q.name, v.name, q.distTo(v), g.time - w[2], knelt.contains(v), q.fightTarget != 0)); if (w[1] == 0) patTried.add(e.getKey() * 100003 + (long) w[0]); if (g.actor(e.getKey()) instanceof Npc n) { n.tending = 0; if (n.duty != null && n.duty.why.startsWith("patting")) n.duty = null; } it.remove(); continue; }
            n.duty.until = g.time + 5;
            // the clock's for being stuck, not for a long room
            if (w[1] == 0 && n.distTo(s) < w[3] - .3) { w[3] = n.distTo(s); w[2] = g.time; }
            if (w[1] == 0 && !city.arrests.getTo(n, s, n.duty)) continue;
            if (w[1] == 0) { w[1] = g.time; if (n.speech == null && (!shot.contains(s.id) || bandaged.contains(s.id))) g.ai.say(n, pick(n, "Anything sharp on you? Tell me now.", "Anything in these pockets gonna stick me?", "Hold still. I'm going through your pockets.")); talkAt = g.time + 2.5; }
            n.tending = s.id; n.tendStyle = Actor.TEND_FINE; n.tendX = s.x; n.tendY = s.y + .7f; n.tendZ = s.z; n.wantYaw = (float) Math.atan2(-(s.x - n.x), -(s.z - n.z));
            // been shot: never mind what's in his pockets, get a hand on that first
            if (shot.contains(s.id) && !bandaged.contains(s.id)) {
                n.tendStyle = Actor.TEND_PRESS; n.tendY = s.y + .85f;
                if (pressing.add(s.id)) { w[1] = w[2] = g.time; n.speechUntil = g.time - 1; g.ai.say(n, "You're hit. Hold still, let me get some pressure on that."); talkAt = g.time + 3; r.note(n.name + " seeing to " + s.name); }
                if (g.time - w[1] > 5) { bandaged.add(s.id); g.gore.staunch(s); w[1] = w[2] = g.time; r.note(n.name + " stopped the bleeding on " + s.name); }
                continue;
            }
            if (g.time - w[1] > 3) { n.tending = 0; n.duty = null; n.nextThink = 0; patted.add(s.id); r.note(n.name + " patted down " + s.name); it.remove(); if (r.phase == Phase.SEARCH && r.holds(s.x, s.z)) city.arrests.collect(s, n); }
        }
        if (r.phase == Phase.SEARCH) {
            Npc door = null; for (Npc n : tac(r)) if (n.duty != null && n.duty.why.equals("watching the door")) { door = n; n.duty.until = g.time + 5; n.duty.focusUntil = g.time + 1; }
            if (door == null) for (Npc n : tac(r)) if (loose(n)) {
                Door d = nearestDoor(n); if (d == null) break;
                // beside it, not in it: there's people to be walked out
                float[] in = r.nerve.outside(d, -1.5f); float ix = in[0] - d.x, iz = in[1] - d.z, x = in[0], z = in[1];
                for (float k : new float[]{1.2f, -1.2f, 1, -1}) if (g.vox.navigation.validPoint(in[0] - iz * k, r.floor, in[1] + ix * k, q -> false) && r.holds(in[0] - iz * k, in[1] + ix * k)) { x = in[0] - iz * k; z = in[1] + ix * k; break; }
                n.duty = new Duty(Duty.Kind.SCENE, 1, x, z, (float) Math.atan2(-(d.x - x), -(d.z - z)), false, g.time + 5, "watching the door"); n.duty.within = .6f; n.nextThink = 0; r.note(n.name + " watching the door"); break;
            }
            // the ones in here first, and whoever's nearest one of us
            List<Npc> next = new ArrayList<>(knelt); Map<Long, Double> far = new HashMap<>(); for (Npc s : next) { double m = r.holds(s.x, s.z) ? 0 : 50; double q = 99; for (Npc n : tac(r)) if (loose(n)) q = Math.min(q, n.distTo(s)); far.put(s.id, m + q); }
            next.sort(java.util.Comparator.comparingDouble(s -> far.get(s.id)));
            if (patting.size() < 3) for (Npc s : next) {
                if (patted.contains(s.id) || patting.values().stream().anyMatch(w -> (long) w[0] == s.id)) continue;
                Npc b = null; for (Npc n : tac(r)) if (loose(n) && !patTried.contains(n.id * 100003 + s.id) && (b == null || n.distTo(s) < b.distTo(s))) b = n;
                if (b == null) break;
                float[] at = city.arrests.beside(s, b, null);
                b.duty = new Duty(Duty.Kind.EVENT, 0, at[0], at[1], Float.NaN, false, g.time + 5, "patting down " + s.name); b.duty.within = .2f; b.nextThink = 0;
                patting.put(b.id, new double[]{s.id, 0, g.time, 99}); r.note(b.name + " going to pat down " + s.name); break;
            }
        }
        chatter(r, knelt);
    }
    private String pick(Npc n, String... l) { return l[(int) Math.floorMod(n.id * 7 + (long) (g.time * 3), (long) l.length)]; }
    /** One voice at a time, us then them, and what they say is what happened. */
    private void chatter(Raid r, List<Npc> knelt) {
        if (knelt.isEmpty() || g.time < talkAt || g.time - hotAt < 2.5) return;
        for (long id : both(r)) if (g.actor(id) instanceof Npc n && n.speech != null && r.holds(n.x, n.z)) return;
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s && s.speech != null) return;
        Npc who = knelt.get((int) Math.floorMod((long) (g.time * 5), (long) knelt.size())); List<String> l = new ArrayList<>(); Npc by = who;
        int dead = 0, shots = 0; Npc mate = null; for (long id : r.suspects) if (g.actor(id) instanceof Npc s) { if (!s.alive) { dead++; mate = s; } if (s.gunShotAt > r.began) shots++; }
        if (crewTurn) {
            if (mate != null) { String first = mate.name.split(" ")[0]; l.add("Y'all shot " + first + "! Y'all ain't have to do that!"); l.add("Nah, look at " + first + "! Somebody get a doctor in here!"); }
            if (grabbed.containsKey(who.id)) { l.add("You ain't have to slam me like that, bruh!"); l.add("Damn, these cuffs tight! Loosen 'em up!"); }
            else if (floored.contains(who.id) || who.hp < who.maxHp() * .6f) { l.add("I'm bleedin' over here! Get me a doctor, man!"); }
            else { l.add("I put my hands up, why I'm still on the floor?"); l.add("Man, I ain't even do nothin'. What y'all want with me?"); }
            if (knelt.size() > 1) { l.add("Don't nobody say nothin' to 'em. Not a word."); l.add("Shut up, man. Lawyer. That's all they gettin'."); }
            l.add("Who snitched? Somebody snitched, on God.");
        } else {
            by = null; for (Npc n : tac(r)) if (r.holds(n.x, n.z) && n.fightTarget == 0 && !n.reacting && (by == null || n.distTo(who) < by.distTo(who))) by = n;
            if (by == null) return;
            int have = 0; for (long id : r.suspects) if (g.actor(id) instanceof Npc s && s.restraint != 0) have++;
            if (r.phase == Phase.SEARCH) l.add("Control, " + new String[]{"none", "one", "two", "three", "four", "five", "six", "seven", "eight"}[Math.min(8, have)] + " in custody" + (dead > 0 ? ", " + dead + " down." : shots == 0 ? ", no shots fired." : "."));
            l.add("What's your name? Look at me. Name."); l.add("Stay down. Nobody moves till I say so."); l.add("Eyes on the floor. You'll get your turn to talk.");
        }
        l.removeAll(said); talkAt = g.time + 1; crewTurn = !crewTurn; if (l.isEmpty()) return;
        String line = l.get(crewTurn ? 0 : (int) Math.floorMod(who.id + said.size(), (long) l.size())); said.add(line); g.ai.say(by, line); talkAt = g.time + 3.2;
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
        // it's been put in. It doesn't swing shut behind them like a shop
        if (r.phase == Phase.KNOCK || r.phase == Phase.ENTRY || r.phase == Phase.SEARCH) for (Door d : r.nerve.ways()) if (d.open) d.autoOpened = false;
        // the door's in: the jumpy ones start looking at the windows
        if (r.phase == Phase.ENTRY && g.time - r.since > 1) for (long id : r.suspects)
            if (g.actor(id) instanceof Npc s && !out(s) && s.fightTarget == 0 && !r.dumping.containsKey(id) && !r.nerve.decided(s) && !r.nerve.standing(s) && dark.social.Temperament.of(s).flee >= .35f && r.holds(s.x, s.z)) city.windows.panic(s, 1);
        // a scrap's over, it's back to the job: nobody goes wandering round the block looking for who they already got
        for (List<Npc> l : List.of(tac(r), pat(r))) for (Npc n : l) if (!busy(n) && n.hunt != null) { n.hunt = null; n.nextThink = 0; }
        for (Npc n : tac(r)) {
            if (busy(n) || r.phase == Phase.REGROUP) continue;
            if (r.phase == Phase.SEARCH) { if (n.duty == null || n.duty.kind == Duty.Kind.CLEAR) stand(n, "holding the building"); continue; }
            int spot = firstSpot(r, n);
            if (spot >= 0) {
                float[] p = r.rooms.get(spot); r.assigned.put(n.id, spot);
                if (n.duty == null || n.duty.kind != Duty.Kind.CLEAR || n.duty.x != p[0] || n.duty.z != p[1]) {
                    n.duty = new Duty(Duty.Kind.CLEAR, 0, p[0], p[1], Float.NaN, true, g.time + 30, "clearing the building"); n.duty.y = r.floor; n.duty.room = "UNDER WARRANT"; n.nextThink = 0;
                }
                continue;
            }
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
        if (r.corner != null && !(g.actor(r.toCorner) instanceof Npc q && !out(q) && !busy(q))) {
            Npc b = null; for (Npc n : pat(r)) if (!busy(n) && (b == null || n.distTo(r.corner[0], r.corner[1]) < b.distTo(r.corner[0], r.corner[1]))) b = n;
            r.toCorner = b == null ? 0 : b.id; if (b != null) r.note(b.name + " round to the corner");
        }
        int k = 0;
        for (long id : r.patrol) {
            float[] p = r.posts.get(k++ % r.posts.size());
            if (r.corner != null && id == r.toCorner) p = r.corner;
            if (!(g.actor(id) instanceof Npc n) || out(n) || busy(n) || r.phase == Phase.SEARCH && n.duty != null && n.duty.kind == Duty.Kind.SCENE) continue;
            if (n.duty == null || n.duty.kind != Duty.Kind.CORDON || p == r.corner && Math.hypot(n.duty.x - p[0], n.duty.z - p[1]) > 1) {
                float face = (float) Math.atan2(-((r.x0 + r.x1) / 2f - p[0]), -((r.z0 + r.z1) / 2f - p[1]));
                n.duty = new Duty(Duty.Kind.CORDON, 0, p[0], p[1], face, r.phase == Phase.STACK || p == r.corner, g.time + 30, p == r.corner ? "going to get the seller" : "on the outside of a raid");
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
                if (r.slow.computeIfAbsent(n.id, k -> g.time) < g.time - 10) { r.slow.put(n.id, g.time); r.note(String.format("%s still %.1f m off %s at %.1f,%.1f: %s, stuck %s", n.name, n.distTo(bx, bz), pick instanceof Container c ? c.name : "something on the floor", bx, bz, n.lastOutcome, n.stuck) + String.format("; %s, duty %s, %.1f m/s, going %s, failed %d", n.goal, n.duty.why, Math.hypot(n.vx, n.vz), n.hasGoalPos ? String.format("%.1f,%.1f", n.gx, n.gz) : "nowhere", n.failStreak)); }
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
        if (said == null) said = guns > 0 ? "Guns in here." : r.dumped > 0 ? once("flushed") ? pick(n, "Empty. They got to it first.", "Toilet's still running. It's gone.", "Nothing but dust and a wet floor. They dumped it.", "Residue. That's all they left us.") : pick(n, "Same here. Flushed.", "This one's been cleaned out too.") : "Nothing in this one.";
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
        if (patting.containsKey(n.id)) return true;
        if (n.fightTarget != 0 || n.reacting || n.restraint != 0 || n.duty != null && n.duty.kind == Duty.Kind.ESCORT || tender.containsValue(n.id)) return true;
        for (var c : city.apprehension.cases.values()) if (c.officers.contains(n.id)) return true;
        return false;
    }
    private double hotAt = -9, hotNext = -9;
    /** Somebody in there has a gun up. Nobody's getting cuffed till that's dealt with. */
    boolean hotRoom(Npc o) { return now != null && now.phase == Phase.ENTRY && now.tactical.contains(o.id) && g.time - hotAt < .8; }
    /** Todd: door's open, guns are up, and they stay up till it's clear. One comes down when a mate's in front of it. And a gun coming up at any of them is everybody's business that instant, not next time somebody has a think. */
    private void muzzles(Raid r) {
        if (r.phase != Phase.ENTRY || r.pulled) return;
        List<Npc> team = tac(r);
        for (Npc n : team) {
            Door d = r.lines.get(n.id); if (d == null) d = nearestDoor(n);   // done with the wall, still outside the door: it counts there too
            if (!r.holds(n.x, n.z) && (d == null || !d.open || n.distTo(d.x, d.z) > 5) || n.reacting || city.breaches.handsFull(n) || n.carryBody != 0 || n.restraint != 0) continue;
            if (city.melee.grapple.of(n) != null) continue;
            if (n.fightTarget == 0) city.policeArms.shoulder(n);
            if (n.sheathed || n.main() == null || n.main().natural) continue;
            Npc mate = null; float fx = (float) -Math.sin(n.yaw), fz = (float) -Math.cos(n.yaw);
            for (Npc m : team) if (m != n) { float dx = m.x - n.x, dz = m.z - n.z, q = (float) Math.hypot(dx, dz); if (q < 4 && q > .05f && (dx * fx + dz * fz) / q > .93f) { mate = m; break; } }
            if (mate == null) mate = mateAhead(n, fx, fz, 16);   // the other team's coming the other way
            if (mate == null) n.cs.aim = Math.min(1, n.cs.aim + .16f);
            else {
                // the muzzle dips, he doesn't put it away: still covering, just not covering his mate
                n.cs.aim = n.cs.aim < .5f ? Math.min(.53f, n.cs.aim + .16f) : Math.max(.5f, n.cs.aim - .3f);   // down, whatever else wants it up. It used to wait for it to sink, and it never did
                dipped.computeIfAbsent(n.name, k -> new java.util.TreeMap<>()).merge(mate.name, 1, Integer::sum);
            }
        }
        // theirs too. Tyrell had his pointed at the back of Andre's head and nobody'd told him not to
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s && !out(s) && s.restraint == 0 && !s.reacting && s.cs.aim > .5f && !s.sheathed && s.main() != null && !s.main().natural) {
            float fx = (float) -Math.sin(s.yaw), fz = (float) -Math.cos(s.yaw);
            for (long x : r.suspects) if (x != id && g.actor(x) instanceof Npc m && m.alive) {
                float dx = m.x - s.x, dz = m.z - s.z, in = dx * fx + dz * fz;
                if (in < .3f || in > 14 || Math.abs(dx * -fz + dz * fx) > .45f + in * .03f || !g.vox.sight(s.x, s.eyeY(), s.z, m.x, m.eyeY(), m.z)) continue;
                if (g.actor(s.fightTarget) instanceof Npc t && t.distTo(s) < in - .4f) continue;   // he's got a copper in front of that one
                s.cs.aim = Math.max(.45f, s.cs.aim - .3f); break;
            }
        }
        // got small when the door went and hasn't fired: his mates shouting "move up" doesn't make a gunman of him
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s && !out(s) && shaken(s)) { s.cs.aim = Math.min(s.cs.aim, .15f); if (s.fightTarget != 0) { g.ai.calm(s); s.fightTarget = 0; } }
        if (g.time < hotNext) return; hotNext = g.time + .1;
        hands(r, team);
        standoff(r, team);
        // given up and there's shooting: down, and stay down till it's been quiet a bit
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s && !out(s) && s.restraint == 0 && !s.reacting && (shaken(s) || city.apprehension.surrendered(id)) && city.firearms.shotsNear(s.x, s.z, 25, 2.5) > 0) {
            if (s.duckUntil < g.time) r.note(s.name + " down, shooting"); s.duckUntil = g.time + 1.5;
        }
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s && !out(s) && s.restraint == 0 && !s.reacting && r.holds(s.x, s.z) && !city.apprehension.surrendered(id)) {
            Npc on = null; boolean shooter = g.time - s.gunShotAt < 3 && s.main() != null && !s.main().natural && !s.sheathed; for (Npc o : team) if ((shooter || drawnOn(s, o)) && g.ai.canSee(s, o) && (on == null || o.distTo(s) < on.distTo(s))) on = o;
            if (on == null) { up.remove(id); continue; }
            hotAt = g.time;
            // a breath to take it off them again. Anybody still pointing one after that means it
            if (!shooter && g.time - up.computeIfAbsent(id, k -> g.time) < .2) continue;
            city.apprehension.drew(s, on);
            team.sort(java.util.Comparator.comparingDouble(o -> o.distTo(s)));
            int k = 0;
            for (Npc o : List.copyOf(team)) {
                if (k >= 2) break;
                if (o.reacting || city.breaches.handsFull(o) || o.distTo(s) > 14 || !g.ai.canSee(o, s)) continue;
                k++;
                if (o.fightTarget == s.id || g.actor(o.fightTarget) instanceof Npc other && other.alive && drawnOn(other, o)) continue;
                o.duty = null; g.ai.provoked(o, s); r.note(o.name + " onto " + s.name + ", gun up");
            }
        }
    }
    private final Map<Long, Double> up = new HashMap<>();
    /** Man with a gun in his hand -> when they first had him, when somebody went. */
    private final Map<Long, double[]> facing = new HashMap<>();
    /** Todd: Tyrell stood there with a pistol for ten seconds, three of us in the room, everybody busy with somebody on the floor. The gun comes first. One's on him and tells him, and if that does nothing somebody goes and gets it. */
    private void standoff(Raid r, List<Npc> team) {
        for (long id : r.suspects) {
            if (!(g.actor(id) instanceof Npc s) || out(s) || s.restraint != 0 || s.reacting || s.main() == null || s.main().natural || s.sheathed || !r.holds(s.x, s.z) || shaken(s) || city.apprehension.surrendered(id) || city.melee.grapple.of(s) != null) { facing.remove(id); continue; }
            List<Npc> on = new ArrayList<>();
            for (Npc o : team) if (!o.reacting && o.restraint == 0 && !city.breaches.handsFull(o) && city.melee.grapple.of(o) == null && r.holds(o.x, o.z) && !inTheHole(r, o) && o.distTo(s) < 12 && g.ai.canSee(o, s)
                    && !(g.actor(o.fightTarget) instanceof Npc other && other != s && other.alive && drawnOn(other, o))) on.add(o);
            if (on.isEmpty()) continue;
            hotAt = g.time;
            on.sort(java.util.Comparator.comparingDouble(o -> o.distTo(s)));
            double[] f = facing.get(id);
            if (f == null) {
                facing.put(id, f = new double[]{g.time, 0, 0}); Npc by = on.getFirst();
                by.speechUntil = g.time - 1; g.ai.say(by, (by.id & 1) == 0 ? "Put the gun down! Now!" : "Drop it! Drop the gun!"); r.note(by.name + " telling " + s.name + " to drop it");
            }
            // four guns on her: she looks round for whoever she's with, and then it's down to what sort she is
            if (f[2] == 0) {
                f[2] = 1; Npc pal = null; for (long x : r.suspects) if (x != id && g.actor(x) instanceof Npc m && m.alive && m.distTo(s) < 12 && (pal == null || m.distTo(s) < pal.distTo(s))) pal = m;
                if (pal != null) s.glance(g.time, pal.x, pal.z, .9f);
            }
            if (f[2] == 1 && g.time - f[0] > 1.5) {
                f[2] = 2; float fight = dark.social.Temperament.of(s).fight;
                if (!drawnOn(s, on.getFirst()) && g.time - s.gunShotAt > 3 && fight < .55f) { city.policeArms.letGo(s); s.cs.aim = 0; city.apprehension.yield(s, on.getFirst(), "told to drop it"); r.note(String.format("%s dropped it when told (fight %.2f)", s.name, fight)); facing.remove(id); continue; }
                r.note(String.format("%s isn't dropping it (fight %.2f)", s.name, fight));
            }
            for (Npc o : on.subList(0, Math.min(2, on.size()))) if (o.fightTarget != s.id) { if (o.duty != null && o.duty.kind != Duty.Kind.ESCORT) o.duty = null; g.ai.provoked(o, s); }
            // two seconds is plenty. The one with a mate covering goes; on his own he gives it four
            if (g.time - f[0] < (on.size() > 1 ? 2 : 4)) continue;
            Npc go = on.getFirst(); for (Npc o : on) if (o.id == (long) f[1]) go = o;
            if (f[1] != go.id) { f[1] = go.id; r.note(go.name + " going in for " + s.name + "'s gun" + (on.size() > 1 ? ", covered" : ", on his own")); }
            reaching.put(go.id, new double[]{s.x, s.z, g.time});
        }
    }
    public int grabs;
    /** Who had his gun dipped, for whom, how many frames. */
    public final Map<String, Map<String, Integer>> dipped = new java.util.TreeMap<>();
    private final java.util.Set<Long> ordered = new java.util.HashSet<>();
    private final Map<Long, double[]> reaching = new HashMap<>();
    private final Map<Long, Double> grabbed = new HashMap<>();
    /** Putting an armed suspect on the floor in a raid is the job. It got David a bounty the first time. */
    public boolean restraining(Npc o, Npc s) {
        if (!on(o) || !now.suspects.contains(s.id)) return false;
        // James stopped Keisha on the pavement with his bare hands and Michael reported him for it. Hands are the job, in there or out here. A bullet still has to answer for itself
        return g.time - grabbed.getOrDefault(s.id, -99d) < 6 || s.restraint == 0 && g.time - o.gunShotAt > 1;
    }
    /** One of ours stood down that line, whether or not there's somebody in between. */
    private Npc mateAhead(Npc n, float fx, float fz, float reach) {
        for (Npc m : tac(now)) if (m != n) { float dx = m.x - n.x, dz = m.z - n.z, in = dx * fx + dz * fz; if (in > .3f && in < reach && Math.abs(dx * -fz + dz * fx) < .45f + in * .03f && g.vox.sight(n.x, n.eyeY(), n.z, m.x, m.eyeY(), m.z)) return m; }
        return null;
    }
    /** Shoot at her and it goes through into one of ours. */
    public boolean mateInLine(Npc n, Actor t) { if (now == null) return false; float dx = t.x - n.x, dz = t.z - n.z, d = (float) Math.max(.05, Math.hypot(dx, dz)); return mateAhead(n, dx / d, dz / d, 16) != null; }
    /** Todd: close enough to touch and she's got a pistol in her hand. That's not a conversation and it's not a gunfight. Get hold of the arm and put her on the floor. */
    private void hands(Raid r, List<Npc> team) {
        for (Npc o : team) {
            var x = city.melee.grapple.of(o); if (x == null || x.holder != o) continue;
            if (x.held instanceof Npc h && city.apprehension.surrendered(h.id)) {
                // she's packed it in with his hands already on her: he doesn't let go, that's the cuffs
                var k = city.apprehension.cases.get(h.id); city.melee.grapple.release(o);
                if (k != null) city.apprehension.arrest(k, h, o, "gave up in his hands");
                continue;
            }
            if (x.act != null || g.time - x.since <= .22) continue;
            // two of them at it in the same spot: each puts theirs down away from the other
            float ax = 0, az = 0; for (var y : city.melee.grapple.grips) if (y != x && y.holder.distTo(o) < 2.5) { ax = o.x - y.holder.x; az = o.z - y.holder.z; }
            city.melee.grapple.act(o, true, ax, az);
        }
        // one word on the way past for whoever's stood there with his hands up. Running by him like he's furniture looked mental
        for (long id : r.suspects) if (g.actor(id) instanceof Npc s && !out(s) && s.restraint == 0 && (shaken(s) || city.apprehension.surrendered(id))) {
            // on his knees from then on, out of everybody's way and everybody's line, till somebody's got cuffs for him
            if (ordered.contains(id)) { if (!s.reacting) s.duckUntil = g.time + 1; continue; }
            Npc by = null; for (Npc o : team) if (!o.reacting && r.holds(o.x, o.z) && o.distTo(s) < 5 && (o.speech == null || g.time > o.speechUntil) && (by == null || o.distTo(s) < by.distTo(s)) && g.ai.canSee(o, s)) by = o;
            if (by != null) { ordered.add(id); g.ai.say(by, (s.id & 1) == 0 ? "On your knees! Stay there!" : "Get on your knees! Hands where I can see 'em!"); r.note(by.name + " told " + s.name + " to get on their knees"); }
        }
        for (long id : r.suspects) {
            if (!(g.actor(id) instanceof Npc s) || out(s) || s.restraint != 0 || s.reacting || s.ragdoll != 0 || s.main() == null || s.main().natural || s.sheathed || city.apprehension.surrendered(id) || city.melee.grapple.of(s) != null) continue;
            Npc by = null;
            for (Npc o : team) if (!o.reacting && !city.breaches.handsFull(o) && city.melee.grapple.of(o) == null && o.distTo(s) < 2.2 && (by == null || o.distTo(s) < by.distTo(s)) && g.ai.canSee(o, s)) by = o;
            if (by == null) continue;
            if (by.distTo(s) > 1.12) {
                reaching.put(by.id, new double[]{s.x, s.z, g.time});   // fighting or not, his legs take him to her
                if (by.fightTarget == 0) { by.duty = new Duty(Duty.Kind.CLEAR, 0, s.x, s.z, Float.NaN, true, g.time + 1, "getting hands on somebody"); by.duty.y = r.floor; by.duty.room = "UNDER WARRANT"; by.duty.within = .7f; by.nextThink = 0; }
                continue;
            }
            by.yaw = by.wantYaw = (float) Math.atan2(-(s.x - by.x), -(s.z - by.z));
            city.policeArms.stowFor(by); grabbed.put(id, g.time);
            var hold = city.melee.grapple.seize(by, s); if (hold == null) continue; hold.gentle = true;
            if (!city.apprehension.cases.containsKey(id)) { city.apprehension.warrant(s, by); r.met.add(id); }
            city.policeArms.letGo(s); s.cs.aim = 0; grabs++;
            by.speechUntil = g.time - 1; g.ai.say(by, (by.id & 1) == 0 ? "Give me the gun!" : "Let go of it! Down!"); r.note(by.name + " has hold of " + s.name);
            // the one next to him covers
            for (Npc m : team) if (m != by && !m.reacting && m.distTo(s) < 6 && m.fightTarget == 0) { m.wantYaw = (float) Math.atan2(-(s.x - m.x), -(s.z - m.z)); break; }
        }
    }
    /** How far it is on foot, in metres. Todd: I'd been counting corners and calling them metres. No wonder everybody ran round the block. */
    private static double walk(float x, float z, int[] legs) {
        if (legs == null) return 999;
        double m = 0; for (int leg : legs) { float[] p = rpg.ai.Waypoints.point(leg); m += Math.hypot(p[0] - x, p[1] - z); x = p[0]; z = p[1]; }   // a leg's one packed number, not three: read as three, every corner was three million kilometres off
        return m;
    }
    /** Metres from one side of this door to the other. About four if you can walk through the bloody thing. */
    public double through(Raid r, Door d) {
        float[] a = r.nerve.outside(d, 1.2f), b = r.nerve.outside(d, -2.8f);
        int[] legs = g.vox.navigation.route(a[0], r.floor, a[1], b[0], r.floor, b[1], q -> !q.locked || q == d, false, 0, null, g.time, true);
        return walk(a[0], a[1], legs);
    }
    /** Not in yet, or in and still stood on the mat. */
    private boolean inTheHole(Raid r, Npc n) {
        if (!r.holds(n.x, n.z)) return true;
        for (Door d : r.nerve.ways()) if (Math.hypot(d.x - n.x, d.z - n.z) < 2) return true;
        return false;
    }
    private boolean asking(Npc o) { for (var c : city.apprehension.cases.values()) if (c.step == Apprehension.Step.CONTACT && c.officers.contains(o.id)) return true; return false; }
    private static boolean drawnOn(Npc s, Npc o) {
        return s.cs.aim > .4f && s.main() != null && !s.main().natural && !s.sheathed && s.distTo(o) < 14
                && Math.abs(Math.IEEEremainder(s.yaw - Math.atan2(-(o.x - s.x), -(o.z - s.z)), Math.PI * 2)) < .35;
    }
    /** Going through somebody's front room: he doesn't give ground to get a nicer shot. */
    public boolean pushing(Npc n) { return now != null && now.phase == Phase.ENTRY && !now.pulled && now.tactical.contains(n.id); }
    private final java.util.Set<Long> wentIn = new java.util.HashSet<>();
    /** Nobody else's to deal with: no fight, no other arrest, nobody in his hands. */
    boolean handsFree(Npc n, long suspect) {
        if (helping(n) || n.fightTarget != 0 || n.reacting || n.restraint != 0 || city.melee.grapple.of(n) != null || n.duty != null && n.duty.kind == Duty.Kind.ESCORT) return false;
        for (var c : city.apprehension.cases.values()) if (c.suspect != suspect && c.officers.contains(n.id)) return false;
        return true;
    }
    /** The nearest one in the building with nothing on. One man trying to arrest two people arrests nobody. */
    Npc spare(Npc s) {
        if (now == null || !inThere(s)) return null;
        Npc b = null; for (Npc n : tac(now)) if (now.holds(n.x, n.z) && handsFree(n, s.id) && (b == null || n.distTo(s) < b.distTo(s))) b = n;
        if (b != null) return b;
        // Todd: Andre had his hands up fourteen seconds with Larry a yard off, because Larry and Walter were both on Jada and she was
        // on the floor. One's enough for somebody without a gun. The other one comes and does this
        for (Npc n : tac(now)) if (now.holds(n.x, n.z) && canLeave(n, s.id) && n.distTo(s) < 8 && (b == null || n.distTo(s) < b.distTo(s))) b = n;
        if (b == null) return null;
        for (var c : city.apprehension.cases.values()) if (c.suspect != s.id) c.officers.remove((Long) b.id);
        if (b.fightTarget != 0) { g.ai.calm(b); b.fightTarget = 0; }
        cameFor.put(b.id, new double[]{s.id, g.time});
        now.note(b.name + " left the other one to his mate and came for " + s.name);
        return b;
    }
    /** Officer -> who he came over for, and when. */
    private final Map<Long, double[]> cameFor = new HashMap<>();
    /** Whoever he's busy with has no gun and somebody else on them. */
    private boolean canLeave(Npc n, long suspect) {
        if (helping(n)) return false;   // Hoodie: Joseph got sent off a bleeding man three times in two seconds to nick somebody
        // Hoodie: Larry went back and forth between two of them twice a second and cuffed neither. Finish one first
        double[] w = cameFor.get(n.id);
        if (w != null && (long) w[0] != suspect && g.time - w[1] < 12 && g.actor((long) w[0]) instanceof Npc t && t.alive && t.restraint == 0) return false;
        if (n.reacting || n.restraint != 0 || city.melee.grapple.of(n) != null || n.duty != null && n.duty.kind == Duty.Kind.ESCORT) return false;
        if (g.actor(n.fightTarget) instanceof Npc t && (city.policeArms.lethal(t) || !now.suspects.contains(t.id))) return false;
        for (var c : city.apprehension.cases.values()) if (c.suspect != suspect && c.officers.contains(n.id)) {
            if (g.actor(c.suspect) instanceof Npc t && city.policeArms.lethal(t)) return false;
            if (c.officers.stream().noneMatch(x -> x != n.id && g.actor(x) instanceof Npc m && !out(m) && !m.reacting)) return false;
        }
        return true;
    }
    /**
     * Todd: till he's off the mat his legs belong to the entry, only the gun belongs to the fight. Where he's walking to, or null
     * when he's in and can scrap how he likes. Three men once had a whole gunfight on one doormat.
     */
    public float[] goingIn(Npc n) {
        Raid r = now;
        if (r == null || r.phase != Phase.ENTRY || r.pulled || !r.tactical.contains(n.id) || n.reacting || n.restraint != 0 || city.melee.grapple.of(n) != null || city.breaches.handsFull(n) || city.breaches.stepping(n)) return null;
        Door d = r.lines.get(n.id); if (d == null || !d.open || n.distTo(d.x, d.z) > 12) return null;
        double[] to = reaching.get(n.id); if (to != null && g.time - to[2] < .25) return new float[]{(float) to[0], (float) to[1]};
        if (!r.holds(n.x, n.z)) {
            if (wentIn.contains(n.id) || line(n) != null) return null;   // been in already, or the word's not given
            // through the middle of it first. Cutting the corner's how you end up hugging the frame
            float[] in = r.nerve.outside(d, -1.4f); return Math.hypot(d.x - n.x, d.z - n.z) > 1.3 && Math.abs((n.x - d.x) * (in[1] - d.z) - (n.z - d.z) * (in[0] - d.x)) > .9 ? r.nerve.outside(d, .5f) : in;
        }
        // off the mat once and that's him done with it. It grabbed his legs again when he came back to cuff somebody by the door, and there he stood
        if (wentIn.contains(n.id) || !inTheHole(r, n)) { wentIn.add(n.id); return null; }
        int spot = firstSpot(r, n); if (spot >= 0) return r.rooms.get(spot);
        return inTheHole(r, n) ? r.nerve.outside(d, -3.4f) : null;
    }
    /** First through goes to one corner, second to the other, third up the middle. The spot (into rooms), or -1 when he's had his. */
    private int firstSpot(Raid r, Npc n) {
        if (r.phase != Phase.ENTRY || r.pulled || r.been.contains(n.id)) return -1;
        Door d = r.lines.get(n.id); if (d == null || !d.open) return -1;
        Integer had = r.first.get(n.id);
        if (had != null) {
            float[] p = r.rooms.get(had);
            if (n.distTo(p[0], p[1]) < 1.1 || g.time - r.firstAt.get(n.id) > 6) { r.been.add(n.id); return -1; }
            return had;
        }
        // the order they go in is how close they are, not who's top of the list
        int k = 0; for (Npc m : tac(r)) if (m != n && r.lines.get(m.id) == d && m.distTo(d.x, d.z) < n.distTo(d.x, d.z)) k++;
        float[] o = r.nerve.outside(d, 1); float ix = d.x - o[0], iz = d.z - o[1]; float l = (float) Math.max(.01, Math.hypot(ix, iz)); ix /= l; iz /= l;
        int best = -1; double bs = -1e9;
        for (int i = 0; i < r.rooms.size(); i++) {
            if (r.first.containsValue(i)) continue;
            float[] p = r.rooms.get(i); float dx = p[0] - d.x, dz = p[1] - d.z; double in = dx * ix + dz * iz, side = dx * -iz + dz * ix;
            if (in < 1 || in > 7 || Math.abs(side) > 6 || !g.vox.sight(d.x + ix, r.floor + 1.5f, d.z + iz, p[0], r.floor + 1.5f, p[1])) continue;
            double score = k % 3 == 0 ? side - in * .5 : k % 3 == 1 ? -side - in * .5 : in - Math.abs(side);
            if (score <= bs) continue;
            // through his own door, not out and round the whole bloody building to somebody else's
            int[] legs = g.vox.navigation.route(n.x, n.y, n.z, p[0], r.floor, p[1], q -> !q.locked, false, n.id, null, g.time, true);
            double far = walk(n.x, n.z, legs);
            if (far > 4 + n.distTo(p[0], p[1]) * 1.6) { r.longWay.add(n.name + " to " + Math.round(p[0]) + "," + Math.round(p[1]) + (legs == null ? " no way" : " " + Math.round(far) + " m")); continue; }
            bs = score; best = i;
        }
        if (best < 0) { r.been.add(n.id); r.note(n.name + ": no corner to go to from the " + d.name + " " + r.longWay); r.longWay.clear(); return -1; }
        r.first.put(n.id, best); r.firstAt.put(n.id, g.time); r.note(n.name + " in " + (k % 3 == 0 ? "to one corner" : k % 3 == 1 ? "to the other corner" : "up the middle"));
        return best;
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
