package dark.law;

import dark.City;
import dark.ai.Residents;
import dark.role.Compounds;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Memory;
import rpg.ai.Npc;

/**
 * How a building ends up with its door off. Somebody rings in about a man on a corner. That's worth a look, not a
 * raid, so an officer goes and looks. Once they've watched him sell and watched him go inside for more, the chief will
 * sign for the building, and the team musters round the corner and goes when there's somebody home.
 */
public final class Narcotics {
    public enum Stage { TIP, WATCH, WARRANT, MUSTER, SERVED, CLOSED, COLD }
    /** A corner this near a building is that building's corner (m). How far off the officer stands to watch it. */
    static final float NEAR = 30, FROM = 25, TO = 36;
    /** The chief's paperwork (game minutes), the hours a warrant can be served, and how long a file stays warm (game minutes). */
    static final double SIGNING = 30, EARLIEST = 6, LATEST = 22, WARM = 4320;
    /** How long the first ones there wait for the rest (s). */
    static final double GATHER = 75;
    static final int TEAM = 6, UNIFORMS = 4;

    public static final class File {
        public final String site; public Stage stage = Stage.TIP; public double opened, touched, due = -1;
        public final Set<Long> tips = new LinkedHashSet<>(), subjects = new LinkedHashSet<>();
        /** Sales on the sheet for when he's finally lifted: the incident each one was. */
        public final Set<Long> bought = new LinkedHashSet<>();
        public int sales, trips; public long lead, event; public float x, z;
        public final List<Long> team = new ArrayList<>(), patrol = new ArrayList<>();
        float[] watch, muster; double since, gather = -1; boolean warned; Raids.Raid raid; public Raids.Raid raid() { return raid; }
        public final List<String> log = new ArrayList<>();
        File(String site) { this.site = site; }
    }
    private final Rpg g; private final City city; private double next;
    public final Map<String, File> files = new LinkedHashMap<>();
    public int tipsTaken, unplaced;
    public Narcotics(Rpg g, City city) { this.g = g; this.city = city; }

    private void note(File f, String s) { f.log.add(DevClock(g.state.minutes) + " " + s); f.touched = g.state.minutes; }
    private static String DevClock(double m) { return String.format("day %d %02d:%02d", (int) (m / 1440) + 1, (int) (m % 1440) / 60, (int) (m % 60)); }
    private void stage(File f, Stage s, String why) { f.stage = s; f.since = g.time; note(f, s + ": " + why); g.state.commit("Narcotics" + s, f.lead, 0, DevCity.CITY, f.event, f.site + ": " + why); }
    private Compounds.Site site(File f) { for (var s : city.compounds.sites) if (s.id.equals(f.site)) return s; return null; }

    // ------------------------------------------------------------------ what comes in
    /** A sale by somebody who works a crew's corner goes in the file. Lifting him tonight just means a new face tomorrow. */
    public boolean theirs(Memory m) {
        if (city.streetSales.of(m.subject) == null) return false;
        String at = city.streetSales.of(m.subject).site; if (city.compounds.sites.stream().noneMatch(s -> s.id.equals(at) && s.op != null && s.op.life != Compounds.Life.WITHDRAWN)) return false;
        File f = files.get(at); return f == null || f.stage.ordinal() < Stage.SERVED.ordinal();
    }
    /** Somebody who was offered, or heard it, tells the police. No charge comes of it: an offer nobody took isn't a sale. */
    public void tip(Npc witness, Memory m, Npc officer, boolean phone) {
        tipsTaken++;
        boolean sale = m.kind.equals("DEALING");
        String thing = m.detail.replaceFirst("^offered ", "").replaceFirst(" outside .*", "");
        if (sale) g.ai.say(witness, "I just watched a man sell drugs. Money and everything."); else g.ai.say(witness, m.victim == witness.id ? "A man just tried to sell me " + thing + ". Right out on the street." : "There's a man selling " + thing + " on the corner. I heard him.");
        if (!phone) g.ai.reply(officer, "Thanks for telling us. Did you see where he came from?"); else city.enforcement.radio(officer, "Copy. Caller reports street sales. I'll take a look.");
        Compounds.Site near = null; double bd = NEAR;
        if (sale) for (var s : city.compounds.sites) { var k = city.streetSales.of(m.subject); if (k != null && s.id.equals(k.site) && g.actor(m.subject) instanceof Npc q) { near = s; m.navKnown = true; m.navX = q.routine.postX; m.navY = q.y; m.navZ = q.routine.postZ; } }
        else if (m.navKnown) for (var s : city.compounds.sites) { double dx = Math.max(0, Math.max(s.x0 - m.navX, m.navX - s.x1)), dz = Math.max(0, Math.max(s.z0 - m.navZ, m.navZ - s.z1)), d = Math.hypot(dx, dz); if (d < bd) { bd = d; near = s; } }
        g.state.commit("DrugTip", witness.id, m.subject, DevCity.CITY, m.eventId, near == null ? "no address" : near.id);
        if (near == null) { unplaced++; return; }
        File f = files.get(near.id);
        if (f == null || f.stage == Stage.CLOSED || f.stage == Stage.COLD) { f = new File(near.id); f.opened = g.state.minutes; f.event = m.eventId; files.put(near.id, f); }
        if (m.navKnown) { f.x = m.navX; f.z = m.navZ; } f.subjects.add(m.subject);
        if (sale) f.bought.add(m.eventId);
        if (f.tips.add(witness.id)) note(f, witness.name + (sale ? " saw a sale and" : "") + (phone ? " phoned it in" : " told " + officer.name));
    }
    /** Money and a packet changed hands. Only counts if the one watching saw it. */
    public void sale(Npc seller, Npc buyer, long incident) {
        for (File f : files.values()) if (f.stage == Stage.WATCH && sees(f, seller)) { f.sales++; f.subjects.add(seller.id); if (incident != 0) f.bought.add(incident); note(f, g.nameOf(f.lead) + " watched a sale"); }
    }
    public void fetched(Npc seller, Compounds.Site s) {
        File f = files.get(s.id); if (f == null || f.stage != Stage.WATCH || f.lead == 0 || !(g.actor(f.lead) instanceof Npc o)) return;
        if (f.subjects.contains(seller.id) && o.duty != null && o.duty.arrived()) { f.trips++; note(f, o.name + " watched him go inside for more"); }
    }
    private boolean sees(File f, Npc seller) { return g.actor(f.lead) instanceof Npc o && fit(o) && o.duty != null && o.duty.arrived() && o.distTo(seller) < TO + 14 && g.vox.sight(o.x, o.eyeY(), o.z, seller.x, seller.chestY(), seller.z); }

    /** The legwork's done and the paper's on the chief's desk: for checks that start there. */
    public File paper(String site, long seller, float x, float z) {
        File f = new File(site); f.opened = f.touched = g.state.minutes; f.x = x; f.z = z; f.sales = 2; f.trips = 1; f.subjects.add(seller); f.due = g.state.minutes; files.put(site, f); stage(f, Stage.WARRANT, "handed over ready"); return f;
    }

    /** Tactical coming at this building or already on it. */
    public boolean closing(String site) { File f = files.get(site); return f != null && (f.stage == Stage.MUSTER || f.stage == Stage.SERVED && f.raid != null && f.raid.phase != Raids.Phase.DONE); }
    /** Somebody outside shouted. Whoever's in there heard it. */
    public void warned(String site) {
        File f = files.get(site); if (f == null || f.warned) return;
        f.warned = true; if (f.raid != null && f.raid.phase != Raids.Phase.DONE) { f.raid.made = true; f.raid.note("they were warned"); f.raid.nerve.hear(); }
    }

    // ------------------------------------------------------------------ who's on it
    /** On the watch: keeps their mouth shut and writes it down. Blowing it over one packet helps nobody. */
    public boolean watching(long id) { for (File f : files.values()) if (f.lead == id && f.stage == Stage.WATCH) return true; return false; }
    public boolean holds(long id) { for (File f : files.values()) if (f.lead == id && (f.stage == Stage.WATCH || f.stage == Stage.MUSTER) || f.stage == Stage.MUSTER && (f.team.contains(id) || f.patrol.contains(id))) return true; return false; }
    private boolean fit(Npc n) { return n.alive && n.ragdoll == 0 && n.fightTarget == 0 && n.restraint == 0 && !city.recovery.isDowned(n) && !g.law.inCustody(n); }
    private boolean idle(Npc n) { return fit(n) && !n.asleep() && n.hunt == null && n.duty == null && !city.enforcement.busy(n.id) && !city.enforcement.assigned.containsKey(n.id) && g.law.homicide.workedBy(n.id) == null && !holds(n.id) && !city.raids.on(n); }
    private List<Npc> roster(String which, float x, float z) {
        List<Npc> l = new ArrayList<>();
        for (String k : city.enforcement.rosters.getOrDefault(which, List.of())) { Long id = Residents.IDS.get(k); if (id != null && g.actor(id) instanceof Npc n && idle(n)) l.add(n); }
        l.sort(Comparator.comparingDouble(n -> n.distTo(x, z))); return l;
    }
    private void send(Npc n, float x, float z, float yaw, boolean run, String why) {
        if (!n.loaded) g.ai.reload(n);
        if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
        n.duty = new Duty(Duty.Kind.SCENE, 0, x, z, yaw, run, g.time + 120, why); n.duty.within = 1.4f; n.nextThink = 0;
    }
    private static float face(float x, float z, float tx, float tz) { return (float) Math.atan2(-(tx - x), -(tz - z)); }
    private void release(Npc n) { if (n != null && n.duty != null && n.duty.why.startsWith("narcotics: ")) { n.duty = null; n.nextThink = 0; } }

    public void update() {
        if (g.time < next) return;
        next = g.time + .5;
        for (File f : files.values()) {
            var s = site(f);
            if (f.stage == Stage.CLOSED || f.stage == Stage.COLD) continue;
            if (s == null || s.op == null || s.op.life == Compounds.Life.WITHDRAWN && f.stage != Stage.SERVED) { drop(f, "nobody there any more"); continue; }
            if (f.stage != Stage.SERVED && g.state.minutes - f.touched > WARM) { drop(f, "nothing new in three days"); continue; }
            switch (f.stage) {
                case TIP -> { if (post(f, s)) stage(f, Stage.WATCH, g.nameOf(f.lead) + " sent to watch the corner"); }
                case WATCH -> watch(f, s);
                case WARRANT -> warrant(f, s);
                case MUSTER -> muster(f, s);
                case SERVED -> served(f, s);
                default -> { }
            }
        }
    }
    private void drop(File f, String why) { if (g.actor(f.lead) instanceof Npc n) release(n); for (long id : f.team) if (g.actor(id) instanceof Npc n) release(n); for (long id : f.patrol) if (g.actor(id) instanceof Npc n) release(n); stage(f, Stage.COLD, why); f.lead = 0; }

    /** Somewhere with a view of the corner that isn't on top of it. */
    private float[] lookout(File f, Compounds.Site s, Npc n) {
        float[] best = null; double bd = 1e9;
        for (float r = FROM; r <= TO; r += 3.5f) for (int k = 0; k < 20; k++) {
            float x = f.x + (float) Math.cos(k * Math.PI / 10) * r, z = f.z + (float) Math.sin(k * Math.PI / 10) * r;
            if (s.holds(x, z) || !DevCity.inCity(x, z) || !g.vox.navigation.validPoint(x, DevCity.FLOOR, z, d -> false)) continue;
            if (!g.vox.sight(x, DevCity.FLOOR + 1.6f, z, f.x, DevCity.FLOOR + 1.2f, f.z)) continue;
            double d = n.distTo(x, z) + (r - FROM); if (d < bd) { bd = d; best = new float[]{x, z}; }
        }
        return best;
    }
    private boolean post(File f, Compounds.Site s) {
        for (Npc n : roster("patrol", f.x, f.z)) {
            float[] at = lookout(f, s, n); if (at == null) return false;
            f.lead = n.id; f.watch = at; send(n, at[0], at[1], face(at[0], at[1], f.x, f.z), false, "narcotics: watching a corner"); return true;
        }
        return false;
    }
    private void watch(File f, Compounds.Site s) {
        boolean open = city.streetSales.sellers.containsKey(s.id) && g.actor(city.streetSales.sellers.get(s.id).id) instanceof Npc q && q.routine != null && q.routine.onShift(g.state.hourOfDay());
        Npc n = g.actor(f.lead) instanceof Npc o ? o : null;
        if (f.lead != 0 && (n == null || !fit(n) || n.duty == null || !n.duty.why.startsWith("narcotics: "))) { note(f, g.nameOf(f.lead) + " called away"); f.lead = 0; n = null; }
        if (!open) { if (n != null) { release(n); f.lead = 0; note(f, "corner's shut for the night"); } return; }
        if (f.lead == 0) { if (post(f, s)) note(f, g.nameOf(f.lead) + " takes over the watch"); return; }
        n.duty.until = g.time + 120;
        if (n.duty.arrived() && g.time - f.since > 6 && f.sales + f.trips == 0 && n.speech == null && f.log.stream().noneMatch(l -> l.endsWith("eyes on"))) { note(f, "eyes on"); city.enforcement.radio(n, "I've got eyes on the corner. He's working it."); }
        if (f.sales < 1 || f.trips < 1 || f.sales + f.trips < 3) return;
        city.enforcement.radio(n, "That's a sale, and he's going inside to restock. I've got enough for paper.");
        release(n); f.due = g.state.minutes + SIGNING; stage(f, Stage.WARRANT, f.tips.size() + " tip(s), " + f.sales + " sale(s) seen, " + f.trips + " trip(s) inside"); f.lead = n.id;
    }
    private Npc judge() { for (String k : new String[]{"sergeant", "reserve1", "reserve2"}) { Long id = Residents.IDS.get(k); if (id != null && g.actor(id) instanceof Npc n && fit(n)) return n; } return null; }
    private void warrant(File f, Compounds.Site s) {
        double h = g.state.hourOfDay();
        if (g.state.minutes < f.due || h < EARLIEST || h > LATEST - 1 || city.raids.now != null && city.raids.now.phase != Raids.Phase.DONE) return;
        Npc chief = judge(); if (chief == null) return;
        // nobody kicks in the door of an empty house: they go when the place is busy
        if (city.compounds.present(s.op).size() < Math.max(2, s.op.staff.size() * 3 / 4)) return;
        var swat = roster("tactical", s.cx(), s.cz()); var blue = roster("patrol", s.cx(), s.cz());
        if (swat.size() < 4 || blue.isEmpty()) return;
        f.team.clear(); f.patrol.clear(); f.gather = -1;
        for (Npc n : swat) if (f.team.size() < TEAM) f.team.add(n.id);
        for (Npc n : blue) if (f.patrol.size() < UNIFORMS) f.patrol.add(n.id);
        // round the corner, out of sight of the windows, on the side they're coming from
        Npc first = swat.getFirst(); f.muster = null; double bd = 1e9;
        for (float r = 30; r <= 44; r += 4) for (int k = 0; k < 20; k++) {
            float x = s.cx() + (float) Math.cos(k * Math.PI / 10) * r, z = s.cz() + (float) Math.sin(k * Math.PI / 10) * r;
            if (!DevCity.inCity(x, z) || !g.vox.navigation.validPoint(x, DevCity.FLOOR, z, d -> false)) continue;
            double d = first.distTo(x, z) + (g.vox.sight(x, DevCity.FLOOR + 1.6f, z, s.cx(), DevCity.FLOOR + 3.5f, s.cz()) ? 25 : 0); if (d < bd) { bd = d; f.muster = new float[]{x, z}; }
        }
        if (f.muster == null) return;
        g.state.commit("SearchWarrantSigned", chief.id, f.lead, DevCity.CITY, f.event, s.id);
        city.enforcement.radio(chief, "Warrant's signed. Tactical, you're on it. Bring them out alive.");
        int k = 0;
        for (List<Long> l : List.of(f.team, f.patrol)) for (long id : l) { float[] at = city.enforcement.arrival(f.muster[0], f.muster[1], k++); send((Npc) g.actor(id), at[0], at[1], face(at[0], at[1], s.cx(), s.cz()), true, "narcotics: mustering for a warrant"); }
        stage(f, Stage.MUSTER, f.team.size() + " tactical and " + f.patrol.size() + " patrol called in, signed by " + chief.name);
    }
    private void muster(File f, Compounds.Site s) {
        f.team.removeIf(id -> !(g.actor(id) instanceof Npc n) || !fit(n)); f.patrol.removeIf(id -> !(g.actor(id) instanceof Npc n) || !fit(n));
        if (f.team.size() < 3) { drop(f, "not enough of a team left"); return; }
        int there = 0, all = f.team.size() + f.patrol.size();
        for (List<Long> l : List.of(f.team, f.patrol)) for (long id : l) { Npc n = (Npc) g.actor(id); if (n.duty == null) { float[] at = city.enforcement.arrival(f.muster[0], f.muster[1], there); send(n, at[0], at[1], face(at[0], at[1], s.cx(), s.cz()), true, "narcotics: mustering for a warrant"); } n.duty.until = g.time + 120; if (n.duty.arrived()) there++; }
        if (there > 0 && f.gather < 0) f.gather = g.time + GATHER;
        if (there < all && !(f.gather > 0 && g.time > f.gather) && g.time - f.since < 240) return;
        if (there < 3) { drop(f, "they never got there"); return; }
        List<Npc> swat = new ArrayList<>(), blue = new ArrayList<>();
        for (long id : f.team) swat.add((Npc) g.actor(id)); for (long id : f.patrol) blue.add((Npc) g.actor(id));
        for (Npc n : swat) release(n); for (Npc n : blue) release(n);
        Npc lead = Command.lead(g, f.team, s.cx(), s.cz());
        if (lead != null) g.ai.say(lead, "Two doors, eight or so inside, guns likely. Nice and tidy. Go.".replace("eight or so", number(city.compounds.present(s.op).size())));
        f.raid = city.compounds.warrant(s, swat, blue); f.raid.event = f.event;
        if (f.warned) { f.raid.made = true; f.raid.note("they were warned"); f.raid.nerve.hear(); }
        for (long in : f.bought) for (long who : f.subjects) { var k = city.enforcement.incidents.get(in); if (k != null && k.truth() == who) city.enforcement.reportWith(in, "officer:" + f.lead, who, Map.of(), .95f, 1); }
        stage(f, Stage.SERVED, there + " of " + all + " in place, " + f.raid.suspects.size() + " inside");
    }
    private static String number(int n) { return n < 4 ? "a few" : n < 7 ? "half a dozen" : n < 11 ? "eight or so" : "a dozen"; }
    private void served(File f, Compounds.Site s) {
        // the one on the corner's coming too, his name's on the warrant. Nobody in sight of him? somebody walks round there from the start
        if (f.raid != null) { f.raid.corner = null; if (f.raid.phase != Raids.Phase.STACK) for (long id : f.subjects) if (g.actor(id) instanceof Npc x && fit(x) && !city.apprehension.cases.containsKey(id) && !f.raid.holds(x.x, x.z)) f.raid.corner = new float[]{f.x, f.z}; }
        if (f.raid == null || f.raid.phase != Raids.Phase.STACK)   // shouting at him in the street tells the whole house
        for (long id : f.subjects) if (f.raid != null && g.actor(id) instanceof Npc x && fit(x) && !city.apprehension.cases.containsKey(id) && !f.raid.holds(x.x, x.z))
            for (long o : f.patrol) if (g.actor(o) instanceof Npc n && fit(n) && n.distTo(x) < 30 && g.ai.canSee(n, x)) { city.apprehension.warrant(x, n); note(f, n.name + " goes for " + x.name); break; }
        if (f.raid != null && f.raid.phase != Raids.Phase.DONE) return;
        stage(f, Stage.CLOSED, f.raid == null ? "over" : f.raid.packages + " packages, " + f.raid.guns + " guns, " + f.raid.dumped + " flushed");
        // the ones who rang get to see it was worth ringing
        for (long id : f.tips) if (g.actor(id) instanceof Npc w && w.alive) {
            w.remember(new Memory("RAID", 0, 0, DevCity.CITY, g.state.minutes, 1, "personal", f.event, f.raid == null ? 0 : f.raid.packages, "drugs"), Npc.MEMORIES);
            if (w.loaded && !w.asleep() && w.speech == null && w.fightTarget == 0) g.ai.say(w, "They actually did something about it. Good.");
        }
    }

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        // a team halfway there isn't worth keeping: the paper is, and they get called again
        for (File f : files.values()) m.put(f.site, Map.of("stage", (f.stage == Stage.MUSTER ? Stage.WARRANT : f.stage == Stage.SERVED ? Stage.CLOSED : f.stage).name(), "opened", f.opened, "touched", f.touched, "event", f.event, "at", List.of(f.x, f.z), "seen", List.of(f.sales, f.trips), "tips", new ArrayList<>(f.tips), "who", new ArrayList<>(f.subjects), "bought", new ArrayList<>(f.bought), "log", new ArrayList<>(f.log)));
        return m;
    }
    @SuppressWarnings("unchecked") public void load(Map<String, Object> m) {
        files.clear();
        for (var e : m.entrySet()) {
            var o = (Map<String, Object>) e.getValue(); File f = new File(e.getKey());
            f.stage = Stage.valueOf(String.valueOf(o.get("stage"))); f.opened = ((Number) o.get("opened")).doubleValue(); f.touched = ((Number) o.get("touched")).doubleValue(); f.event = ((Number) o.get("event")).longValue();
            var at = (List<Object>) o.get("at"); f.x = ((Number) at.get(0)).floatValue(); f.z = ((Number) at.get(1)).floatValue(); var n = (List<Object>) o.get("seen"); f.sales = ((Number) n.get(0)).intValue(); f.trips = ((Number) n.get(1)).intValue();
            for (Object q : (List<Object>) o.get("tips")) f.tips.add(((Number) q).longValue()); for (Object q : (List<Object>) o.getOrDefault("bought", List.of())) f.bought.add(((Number) q).longValue()); for (Object q : (List<Object>) o.get("who")) f.subjects.add(((Number) q).longValue()); for (Object q : (List<Object>) o.get("log")) f.log.add(String.valueOf(q));
            files.put(f.site, f);
        }
    }
}
