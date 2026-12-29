package dark.role;

import astratto.util.Json;
import dark.City;
import dark.Data;
import dark.law.Raids;
import dark.role.Roles.Role;
import dark.world.DevCity;
import dark.world.Placing;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.ItemStack;
import rpg.objects.Container;
import rpg.objects.Door;
import rpg.objects.Furniture;
import rpg.world.Blocks;

/**
 * Places a crew works out of. The building, what goes on in it and who's running it are three separate things: the same
 * warehouse can sit empty, hold somebody's shipment, or get cleaned out and never open again. Everybody in it is a real
 * person who was already in town, everything in it is a real item, and if it gets hit that's what's gone.
 * <p>Nobody inside is psychic. One of them sees something, opens his mouth, and whoever's in earshot knows.
 */
public final class Compounds {
    public enum Life { VACANT, PREPARING, OPERATING, INTERRUPTED, RECOVERING, WITHDRAWN }
    public enum Mood { ROUTINE, SUSPICIOUS, ALERTED, ENGAGED, RECOVERY }
    public record Activity(String id, String name, List<String> subtypes, List<String> fixtures, String work) {
        public String faction() { return id.substring(0, 3); }
    }
    public record Subtype(String id, String name, List<String> base) {}
    public record Reserved(String id, String county, String district, List<String> focus) {}
    public record Plan(String id, String name, String subtype, String size, String[] rows, Map<String, Object> look) {
        int of(String part, int def) { return (int) Data.lng(look, part, def); }
        public int w() { return rows[0].length(); }
        public int d() { return rows.length; }
        public char at(int x, int z) { return x < 0 || z < 0 || x >= w() || z >= d() ? ' ' : rows[z].charAt(x); }
    }
    public record Batch(String id, String activity, String station, String input, int count, String output, int units, double minutes) {}
    /** Somebody stood at the station with the clock running. Nothing's used up till it's finished. */
    public static final class Job { public final Batch batch; public final long worker; public final Anchor at; public double due; double seen; Job(Batch b, long w, Anchor at, double due) { batch = b; worker = w; this.at = at; this.due = due; } }
    public record Anchor(char kind, float x, float z) {}

    // ------------------------------------------------------------------ what's allowed
    public final Map<String, Activity> activities = new LinkedHashMap<>();
    public final Map<String, Subtype> subtypes = new LinkedHashMap<>();
    public final Map<String, Reserved> reserved = new LinkedHashMap<>();
    public final Map<String, Plan> plans = new LinkedHashMap<>();
    public final Map<String, int[]> bands = new LinkedHashMap<>();
    public final Map<String, Batch> batches = new LinkedHashMap<>();
    private final Map<String, String> owners = new LinkedHashMap<>();

    /** A building somebody could work out of, stood on the map. */
    public final class Site {
        public final String id; public final Plan plan;
        public final int x0, z0, x1, z1, floor;
        public final List<Door> ways = new ArrayList<>(), inner = new ArrayList<>();
        public final List<Anchor> anchors = new ArrayList<>();
        public final List<Container> stores = new ArrayList<>();
        public final List<Furniture> fittings = new ArrayList<>();
        final List<int[]> was = new ArrayList<>();
        /** Lamp posts and bins that were stood where the front room is now. They go back after. */
        final List<Furniture> moved = new ArrayList<>();
        public boolean fitted;
        /** Off a save: when to fit it out, which crates are its own, and how the doors were left. */
        double fitAt; List<Long> crates = List.of(); List<Object> doorsWere = List.of();
        public Operation op;
        Site(String id, Plan plan, int x0, int z0, int floor) {
            this.id = id; this.plan = plan; this.x0 = x0; this.z0 = z0; this.floor = floor; x1 = x0 + plan.w() - 1; z1 = z0 + plan.d() - 1;
            for (int z = 0; z < plan.d(); z++) for (int x = 0; x < plan.w(); x++) { char k = plan.at(x, z); if ("PvCSVRKHTNUWGJBQX".indexOf(k) >= 0) anchors.add(new Anchor(k, x0 + x + .5f, z0 + z + .5f)); }
        }
        public boolean holds(float x, float z) { return x >= x0 && x <= x1 + 1 && z >= z0 && z <= z1 + 1; }
        public float cx() { return (x0 + x1 + 1) / 2f; }
        public float cz() { return (z0 + z1 + 1) / 2f; }
        public List<Anchor> at(char k) { return anchors.stream().filter(a -> a.kind == k).toList(); }
        public Subtype subtype() { return subtypes.get(plan.subtype); }
        /** Packages, guns and anything else worth nicking that's still here. */
        public int stock() { int n = 0; for (Container c : stores) for (ItemStack s : c.contents.stacks()) if (s != null) n++; return n; }
        /** The fixtures this place has got, by the numbers the activities ask for. */
        public Set<String> has() {
            Set<String> s = new HashSet<>();
            if (ways.size() > 0) s.add("24");
            if (ways.size() > 1) s.add("79");
            for (Anchor a : anchors) switch (a.kind) {
                case 'C', 'R' -> s.add("18"); case 'S' -> { s.add("18"); s.add("30"); } case 'V' -> s.add("23"); case 'K' -> s.add("19");
                case 'H' -> s.add("29"); case 'T' -> s.add("43"); case 'N' -> s.add("35"); case 'U' -> s.add("40"); case 'J' -> s.add("71"); case 'Q' -> s.add("37"); case 'X' -> { s.add("81"); s.add("82"); } default -> { }
            }
            return s;
        }
    }

    public static final class Operation {
        public final long id; public final Site site; public final Role operator; public final Activity primary; public final List<Activity> secondary;
        public Life life = Life.PREPARING; public Mood mood = Mood.ROUTINE;
        public final double opened; public double moodAt;
        public final Set<Long> staff = new LinkedHashSet<>();
        /** What each of them knows about, and since when. */
        final Map<Long, Mood> knows = new HashMap<>();
        final Map<Long, Double> toldAt = new HashMap<>();
        public final List<String> history = new ArrayList<>();
        public int stocked;
        /** What's on the go, and how many have come off it. */
        public Job job; public int made, spoiled;
        double calmAt = -1, nextWork;
        /** Somebody's hitting it. One lot at a time; the police can turn up to anything. */
        public Hit hit;
        /** (the player) Told how many times, since when, and whether they know the face from last time. */
        public int told; public boolean barred; double inSince = -1, toldAtLast = -99, lookTill = -1, shortAt = -1; float lookX, lookZ; int units = -1, shortBy; final Set<Long> found = new java.util.HashSet<>(); boolean searching() { return lookTill > 0; }
        public Raids.Raid raid;
        Operation(long id, Site site, Role operator, Activity primary, List<Activity> secondary, double now) { this.id = id; this.site = site; this.operator = operator; this.primary = primary; this.secondary = secondary; opened = now; }
        void note(double now, String s) { history.add(String.format("%.1f %s", now, s)); }
        /** At the place's own work, and nothing else. */
        public boolean graft(Npc n) { return n.duty != null && n.duty.incident == id && (n.duty.why.equals(primary.work) || n.duty.why.equals("working the station")); }
        /** Nothing kicking off, as far as they know or we do. */
        public boolean quiet(Npc n) { return mood == Mood.ROUTINE && knows(n.id) == Mood.ROUTINE && hit == null; }
        public Mood knows(long who) { return knows.getOrDefault(who, Mood.ROUTINE); }
    }

    /** A rival crew through the door for what's inside. */
    public static final class Hit {
        public enum Step { APPROACH, FIGHT, LOOT, LEAVE, OVER }
        public final List<Long> crew = new ArrayList<>();
        public Step step = Step.APPROACH;
        public double since; public final double began;
        public int taken; public String outcome = "";
        /** One person, on their own two feet: you. */
        public boolean solo; int had; double lostAt = -1;
        final Map<Long, Double> hands = new HashMap<>();
        public final Map<Long, Integer> carried = new LinkedHashMap<>();
        /** Who they've clapped eyes on lately and where, the corners somebody's looked in, who's had enough, who rang who. */
        final Map<Long, double[]> seen = new HashMap<>(); final Set<Anchor> swept = new java.util.HashSet<>();
        public final Set<Long> quit = new LinkedHashSet<>(), help = new LinkedHashSet<>(), fled = new LinkedHashSet<>();
        public long lookout; double fightAt = -1; Door way;
        Hit(double now) { began = since = now; }
    }

    private final Rpg g;
    private final City city;
    public final List<Site> sites = new ArrayList<>();
    private double next;
    static final float EARSHOT = 13, NEAR = 26;
    /** Quiet for this long and somebody finally puts the gun down (s). */
    static final double SETTLE = 25;

    /** A lot somebody's already got: which block, what's built on it, who runs it and what's in the crates on day one. */
    public record Placement(String site, String place, int bx, int bz, String plan, String title, String[] rows, Role who, String primary, List<String> secondary, String seller, Map<String, Object> stock, List<?> at) {
        /** Middle of the block, or exactly where "at" says: a real map hasn't got blocks. No "who": it's empty, and anybody's. */
        public int x0() { return !at.isEmpty() ? ((Number) at.get(0)).intValue() : DevCity.block0(bx) + (DevCity.BLOCK - rows[0].length()) / 2; }
        public int z0() { return !at.isEmpty() ? ((Number) at.get(1)).intValue() : DevCity.block0(bz) + (DevCity.BLOCK - rows.length) / 2; }
    }
    private static Map<String, Object> book() {
        try (InputStream in = Compounds.class.getResourceAsStream("/data/compounds.json")) {
            if (in == null) throw new IllegalStateException("data/compounds.json is missing");
            return Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (java.io.IOException e) { throw new IllegalStateException("data/compounds.json: " + e.getMessage(), e); }
    }
    public static List<Placement> placements(String map) {
        var m = book(); List<Placement> l = new ArrayList<>();
        for (var o : Data.list(Data.obj(m, "placements"), map)) {
            var p = Data.obj(Data.obj(m, "plans"), Data.str(o, "plan", "")); var b = Data.raw(o, "block");
            l.add(new Placement(Data.str(o, "site", ""), Data.str(o, "place", ""), b.isEmpty() ? 0 : ((Number) b.get(0)).intValue(), b.isEmpty() ? 0 : ((Number) b.get(1)).intValue(), Data.str(o, "plan", ""), Data.str(p, "name", "Compound"),
                    words(p, "rows").toArray(String[]::new), Role.parse(Data.str(o, "who", "")), Data.str(o, "primary", ""), words(o, "secondary"), Data.str(o, "seller", ""), Data.obj(o, "stock"), Data.raw(o, "at")));
        }
        return l;
    }
    private final Map<String, Placement> placed = new LinkedHashMap<>();
    private Map<String, String> corners;
    /** Who works the pavement outside, or null. */
    public String sellerAt(String site) {
        if (corners == null) { corners = new LinkedHashMap<>(); for (Placement p : placements(rpg.world.WorldMap.active().id)) if (!p.seller.isEmpty()) corners.put(p.site, p.seller); }
        return corners.get(site);
    }
    /** Everybody whose job is at that address. */
    public List<Npc> posted(Placement p) {
        List<Npc> l = new ArrayList<>(); int most = bands.get(plans.get(p.plan).size)[1];
        for (Npc n : g.npcs) { var m = city.roles.crew(n.id); if (l.size() < most && n.routine != null && p.place.equals(n.routine.postPlace) && !"corner".equals(n.routine.postPoint) && m != null && m.role == p.who && !m.suspended && !out(n) && of(n.id) == null) l.add(n); }
        return l;
    }
    /** Day one: the buildings go up. Who's in them and what's in the crates follows once the doors are on. */
    private void settleIn() {
        for (Placement p : placements(rpg.world.WorldMap.active().id)) {
            if (sites.stream().anyMatch(s -> s.id.equals(p.site))) continue;
            if (p.who != null) placed.put(p.site, p); raise(p.site, p.plan, p.x0(), p.z0(), DevCity.FLOOR).fitAt = g.time + .4;
        }
    }
    private void open(Site s, Placement p) {
        List<ItemStack> stock = goods(p.stock, p.who);
        String no = commission(s, p.who, p.primary, p.secondary, posted(p), stock);
        if (no == null) { for (ItemStack i : stock) g.state.mint(i.def, i.amount); placed.remove(s.id); } else System.out.println("[Compound] " + s.id + " stays shut: " + no);
        if (no != null) placed.remove(s.id);
    }

    // ------------------------------------------------------------------ for whoever takes one over (Turf)
    private final Map<String, Map<String, Object>> opening = new HashMap<>(); private final Map<Role, Integer> cues = new HashMap<>(); private final Map<Role, String[]> hangouts = new HashMap<>(); private Map<String, Placement> lots;
    private Map<String, Placement> lots() { if (lots == null) { lots = new LinkedHashMap<>(); for (Placement p : placements(rpg.world.WorldMap.active().id)) lots.put(p.site, p); } return lots; }
    /** The address people get sent to work at, or null for one that isn't on the map (the demo, the checks). */
    public String placeOf(String site) { Placement p = lots().get(site); return p == null ? null : p.place; }
    /** What goes in the crates when somebody opens up, and what it costs them. */
    public Map<String, Object> opening(String activity) { return opening.getOrDefault(activity, Map.of()); }
    public String[] hangout(Role r) { return hangouts.get(r); }
    public List<ItemStack> goods(Map<String, Object> what, Role who) {
        List<ItemStack> stock = new ArrayList<>();
        for (var e : what.entrySet()) { var d = rpg.item.Items.find(e.getKey()); int n = ((Number) e.getValue()).intValue(); if (d == null) continue; if (dark.econ.Drug.of(d) != null) stock.add(dark.econ.Drug.lot(d, n, who.name().toLowerCase(java.util.Locale.ROOT))); else for (int i = 0; i < n; i += Math.max(1, d.stackable ? n : 1)) stock.add(new ItemStack(d, d.stackable ? n : 1)); }
        return stock;
    }
    private long each(rpg.item.ItemDef d) { var c = city.market.commodities.get(d.id); return Math.max(1, Math.round((c == null ? d.value : c.reference()) * WHOLESALE)); }
    public long price(Map<String, Object> what) { long sum = 0; for (var e : what.entrySet()) { var d = rpg.item.Items.find(e.getKey()); if (d != null) sum += each(d) * ((Number) e.getValue()).longValue(); } return sum; }
    public boolean fits(Site s, Activity a) {
        if (!a.subtypes.contains(s.plan.subtype)) return false; var has = s.has();
        for (String so : a.fixtures) if (java.util.Arrays.stream(so.split("\\|")).noneMatch(has::contains)) return false; return true;
    }
    /** What they keep in there: the day one list while it's still that lot, their own once somebody else has it. */
    private Map<String, Object> keeps(Site s) { Placement p = lots().get(s.id); return p != null && p.who == s.op.operator && p.primary.equals(s.op.primary.id) ? p.stock : opening(s.op.primary.id); }
    /** Sorted out with nobody watching. Lost: whoever ran it is gone, what's in the crates stays in the crates. */
    void settled(Operation op, boolean lost) {
        op.hit = new Hit(g.time); op.hit.taken = lost ? 1 : 0; over(op, lost ? "run out of the place" : "beaten off"); if (lost) quit(op, "taken off them");
    }
    private void quit(Operation op, String why) { life(op, Life.WITHDRAWN, why); city.turf.out(op); op.staff.clear(); dress(op.site); }
    /**
     * Who's in, from across the street: their color over the front door. Nobody in: boards up at the windows. Chris, if you
     * can hang a proper sign off this instead, be my guest. The rest of the building stays nobody's.
     */
    void dress(Site s) {
        boolean in = s.op != null && s.op.life != Life.WITHDRAWN, was = g.plannedEdits; int cue = in ? cues.getOrDefault(s.op.operator, 0) : 0, wall = s.plan.of("wall", Blocks.BRICK), w = s.plan.w(), d = s.plan.d(); g.plannedEdits = true;
        int[][] front = openings(s.plan).getFirst();
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            boolean edge = x == 0 || z == 0 || x == w - 1 || z == d - 1; if (!edge) continue; int X = s.x0 + x, Z = s.z0 + z;
            if (s.plan.at(x, z) == 'g') for (int y = 1; y < 3; y++) { int b = due(X, s.floor + y, Z); if (in ? b == Blocks.PLANKS : b != Blocks.PLANKS && (x + z + y) % 5 != 0) set(X, s.floor + y, Z, in ? Blocks.GLASS : Blocks.PLANKS); }
            int near = 99; for (int[] c : front) if (front[0][0] == 0 || front[0][0] == w - 1 ? x == c[0] : z == c[1]) near = Math.min(near, Math.abs(x - c[0]) + Math.abs(z - c[1]));
            boolean corner = (x == 0 || x == w - 1) && (z == 0 || z == d - 1);
            if (near <= 3 && !corner) for (int y : near == 0 ? new int[]{2, 3, 5} : new int[]{5}) { int b = cue == 0 ? wall : cue; if (due(X, s.floor + y, Z) != b) set(X, s.floor + y, Z, b); }
        }
        g.plannedEdits = was;
    }

    public Compounds(Rpg g, City city) {
        this.g = g; this.city = city;
        Map<String, Object> m = book();
        Data.obj(m, "orgs").forEach((k, v) -> owners.put(k, v.toString()));
        for (var e : Data.obj(m, "staff").entrySet()) { List<?> l = (List<?>) e.getValue(); bands.put(e.getKey(), new int[]{((Number) l.get(0)).intValue(), ((Number) l.get(1)).intValue()}); }
        var turf = Data.obj(m, "turf"); for (var e : Data.obj(turf, "opening").keySet()) opening.put(e, Data.obj(Data.obj(turf, "opening"), e));
        Data.obj(turf, "cue").forEach((k, v) -> cues.put(Role.parse(k), ((Number) v).intValue()));
        Data.obj(Data.obj(turf, "hangouts"), rpg.world.WorldMap.active().id).forEach((k, v) -> hangouts.put(Role.parse(k), v.toString().split(":")));
        var subs = Data.obj(m, "subtypes");
        for (String k : subs.keySet()) { var o = Data.obj(subs, k); subtypes.put(k, new Subtype(k, Data.str(o, "name", k), words(o, "base"))); }
        for (var o : Data.list(m, "activities")) { var a = new Activity(Data.str(o, "id", ""), Data.str(o, "name", ""), words(o, "subtypes"), words(o, "fixtures"), Data.str(o, "work", "")); if (activities.put(a.id, a) != null) throw new IllegalStateException("two of " + a.id); }
        for (var o : Data.list(m, "sites")) { var s = new Reserved(Data.str(o, "id", ""), Data.str(o, "county", ""), Data.str(o, "district", ""), words(o, "focus")); if (reserved.put(s.id, s) != null) throw new IllegalStateException("two of " + s.id); }
        for (var o : Data.list(m, "batches")) { var b = new Batch(Data.str(o, "id", ""), Data.str(o, "activity", ""), Data.str(o, "station", ""), Data.str(o, "input", ""), (int) Data.lng(o, "count", 1), Data.str(o, "output", ""), (int) Data.lng(o, "units", 1), Data.num(o, "minutes", 60)); batches.put(b.id, b); }
        var ps = Data.obj(m, "plans");
        for (String k : ps.keySet()) { var o = Data.obj(ps, k); plans.put(k, new Plan(k, Data.str(o, "name", k), Data.str(o, "subtype", ""), Data.str(o, "size", "medium"), words(o, "rows").toArray(String[]::new), Data.obj(o, "look"))); }
    }
    private static List<String> words(Map<String, Object> o, String k) { return Data.raw(o, k).stream().map(Object::toString).toList(); }

    /** Everything wrong with the book of compounds. Empty is what you want. */
    public List<String> faults() {
        List<String> bad = new ArrayList<>();
        Map<String, Integer> per = new LinkedHashMap<>(), dist = new LinkedHashMap<>();
        for (Activity a : activities.values()) {
            per.merge(a.faction(), 1, Integer::sum);
            if (!owners.containsKey(a.faction())) bad.add(a.id + " belongs to nobody");
            for (String s : a.subtypes) if (!subtypes.containsKey(s)) bad.add(a.id + " wants a " + s);
            if (a.fixtures.isEmpty() || a.work.isEmpty()) bad.add(a.id + " has nothing to do");
        }
        if (activities.size() != 24) bad.add(activities.size() + " activities, not 24");
        per.forEach((k, n) -> { if (n != 6) bad.add(k + " has " + n + " activities, not 6"); });
        for (Reserved s : reserved.values()) { dist.merge(s.district, 1, Integer::sum); for (String f : s.focus) if (!subtypes.containsKey(f)) bad.add(s.id + " wants a " + f); }
        if (reserved.size() != 32 || dist.size() != 16) bad.add(reserved.size() + " sites in " + dist.size() + " districts");
        dist.forEach((k, n) -> { if (n < 1 || n > 3) bad.add(k + " has " + n); });
        for (Batch b : batches.values()) {
            Activity a = activities.get(b.activity);
            if (a == null || !a.fixtures.contains(b.station)) bad.add(b.id + " has nowhere to happen");
            if (rpg.item.Items.find(b.input) == null || rpg.item.Items.find(b.output) == null || b.count < 1 || b.units < 1 || b.minutes <= 0) bad.add(b.id + " makes no sense");
        }
        for (Plan p : plans.values()) {
            for (String r : p.rows) if (r.length() != p.w()) bad.add(p.id + " has a crooked wall");
            if (!subtypes.containsKey(p.subtype)) bad.add(p.id + " is no kind of building");
            if (!bands.containsKey(p.size)) bad.add(p.id + " is no size");
            if (openings(p).size() < 2) bad.add(p.id + " only has one way in");
            // two chairs behind the clubhouse's back door kept a whole SWAT team outside
            for (char k : new char[]{'D', 'd'}) for (int[][] r : runs(p, k)) for (int[] c : r) for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) { char at = p.at(c[0] + o[0], c[1] + o[1]); if (Character.isUpperCase(at) && "DLP".indexOf(at) < 0) bad.add(p.id + " has a " + at + " in a doorway at " + (c[0] + o[0]) + "," + (c[1] + o[1])); }
        }
        return bad;
    }

    /** Doors in a plan: each run of touching cells is one door. Outside ones only. */
    private static List<int[][]> openings(Plan p) { return runs(p, 'D'); }
    private static List<int[][]> runs(Plan p, char k) {
        List<int[][]> out = new ArrayList<>(); Set<Integer> seen = new HashSet<>();
        for (int z = 0; z < p.d(); z++) for (int x = 0; x < p.w(); x++) {
            if (p.at(x, z) != k || !seen.add(z * 1000 + x)) continue;
            boolean across = p.at(x + 1, z) == k, down = p.at(x, z + 1) == k;
            if (across) { seen.add(z * 1000 + x + 1); out.add(new int[][]{{x, z}, {x + 1, z}}); }
            else if (down) { seen.add((z + 1) * 1000 + x); out.add(new int[][]{{x, z}, {x, z + 1}}); }
            else out.add(new int[][]{{x, z}});
        }
        return out;
    }

    // ------------------------------------------------------------------ the building
    /** Walls and a roof, where you say. Fit it out a couple of frames later: the blocks have to land first. */
    public Site raise(String id, String plan, int x0, int z0, int floor) {
        Plan p = plans.get(plan);
        if (p == null) throw new IllegalArgumentException("no plan called " + plan);
        Site s = new Site(id, p, x0, z0, floor);
        for (Furniture f : List.copyOf(g.objects.furniture)) if (f.exists() && Math.abs(f.floor - floor) < 4 && f.x1 >= x0 && f.x0 <= s.x1 && f.z1 >= z0 && f.z0 <= s.z1) { f.place(g, false); f.removed = true; g.objects.furniture.remove(f); s.moved.add(f); }
        boolean was = g.plannedEdits; g.plannedEdits = true;
        for (int z = 0; z < p.d(); z++) for (int x = 0; x < p.w(); x++) {
            char k = p.at(x, z); int X = x0 + x, Z = z0 + z;
            boolean edge = x == 0 || z == 0 || x == p.w() - 1 || z == p.d() - 1;
            int wall = edge ? p.of("wall", Blocks.BRICK) : p.of("partition", Blocks.PLASTER), trim = p.of("trim", Blocks.STONE_BRICKS);
            boolean corner = (x == 0 || x == p.w() - 1) && (z == 0 || z == p.d() - 1);
            put(s, X, floor - 1, Z, p.of("floor", Blocks.DARK_PLANKS));
            for (int y = 0; y < 4; y++) put(s, X, floor + y, Z, switch (k) {
                case '#' -> corner || edge && y == 0 ? trim : wall;
                case 'g' -> y == 1 || y == 2 ? Blocks.GLASS : edge && y == 0 ? trim : wall;
                case 'D', 'd' -> y < 2 ? Blocks.AIR : wall;
                case 'L' -> y == 3 ? Blocks.LAMP : Blocks.AIR;
                default -> Blocks.AIR;
            });
            put(s, X, floor + 4, Z, edge ? trim : p.of("ceiling", Blocks.PLASTER));
            put(s, X, floor + 5, Z, corner ? trim : edge ? wall : Blocks.GRAVEL);
            if (edge) put(s, X, floor + 6, Z, trim);
        }
        g.plannedEdits = was;
        sites.add(s);
        return s;
    }
    /** Edits still on their way. Asking the world about those gets you yesterday's answer. */
    private final Map<Long, Integer> coming = new HashMap<>(); private double comingAt;
    private static long cell(int x, int y, int z) { return (long) x << 32 ^ (z & 0xFFFFFL) << 10 ^ y; }
    private void set(int x, int y, int z, int b) { coming.put(cell(x, y, z), b); comingAt = g.time; g.setBlock(x, y, z, b); }
    /** What's there once everything on its way has landed. Move in the same minute the boards go up and you'd be livin' behind 'em. */
    private int due(int x, int y, int z) { Integer b = coming.get(cell(x, y, z)); return b != null ? b : g.vox.block(x, y, z); }
    private void put(Site s, int x, int y, int z, int b) { int was = due(x, y, z); if (was != b) { s.was.add(new int[]{x, y, z, Blocks.objectCell(was) ? Blocks.AIR : was}); set(x, y, z, b); } }

    /** Doors, crates, desks and somewhere to put the goods. */
    public void fit(Site s) {
        if (s.fitted) return;
        s.fitted = true;
        boolean was = g.plannedEdits; g.plannedEdits = true;
        boolean open = switch (s.plan.subtype) { case "bar", "nightclub", "retail" -> true; default -> false; };
        int k = 0;
        for (int[][] r : openings(s.plan)) { s.ways.add(door(s, r, k == 0 ? "Front door" : "Back door", k > 0 || !open)); k++; }
        for (int[][] r : runs(s.plan, 'd')) s.inner.add(door(s, r, "Inner door", false));
        g.objects.registerDoors();
        for (Anchor a : s.anchors) switch (a.kind) {
            case 'S', 'V' -> { if (!s.crates.isEmpty()) break; s.stores.add(g.objects.add(new Container(g.state.newEntityId(), "crate", a.kind == 'V' ? "Strongbox" : "Stash crate", "chest", a.x, s.floor, a.z, 12, 0))); }
            case 'C' -> piece(s, Furniture.Kind.CRATE, "Crates", a, 1);
            case 'R' -> piece(s, Furniture.Kind.SHELVES, "Shelves", a, 2);
            case 'K' -> piece(s, Furniture.Kind.DESK, "Desk", a, 1);
            case 'H' -> piece(s, Furniture.Kind.CHAIR, "Chair", a, 1);
            case 'T' -> piece(s, Furniture.Kind.TABLE, "Meeting table", a, 1);
            case 'N' -> piece(s, Furniture.Kind.NOTICE_BOARD, "Notice board", a, 2);
            case 'U' -> piece(s, Furniture.Kind.COUNTER, "Dispatch hatch", a, 1);
            case 'W' -> piece(s, Furniture.Kind.SACKS, "Sacks", a, 1);
            case 'G' -> piece(s, Furniture.Kind.PLANTER, "Plant", a, 1);
            case 'J' -> piece(s, Furniture.Kind.JUKEBOX, "Jukebox", a, 2);
            case 'Q' -> piece(s, Furniture.Kind.WORKBENCH, "Workbench", a, 1);
            case 'X' -> piece(s, Furniture.Kind.WORKBENCH, "Batch station", a, 1);
            case 'B' -> piece(s, Furniture.Kind.BOOKCASE, "Bookcase", a, 2);
            default -> { }
        }
        for (long id : s.crates) if (g.objects.get(id) instanceof Container c) { s.stores.add(c); c.solid(g); }   // the walls went up after it did
        List<Door> all = new ArrayList<>(s.ways); all.addAll(s.inner);
        for (int i = 0; i < all.size() && i < s.doorsWere.size(); i++) { int d = ((Number) s.doorsWere.get(i)).intValue(); all.get(i).setLocked(g, (d & 1) != 0); if ((d & 2) != 0) all.get(i).setOpen(g, true, null, g.state.newRequestId()); }
        g.plannedEdits = was; if (lots().containsKey(s.id)) dress(s);
    }
    private Door door(Site s, int[][] run, String name, boolean locked) {
        int[][] cells = new int[run.length][];
        for (int i = 0; i < run.length; i++) cells[i] = new int[]{s.x0 + run[i][0], s.z0 + run[i][1]};
        Door d = new Door(g.state.newEntityId(), name, cells, locked, null, 40, 0, s.floor);
        d.admits = id -> s.op != null && s.op.life != Life.WITHDRAWN && s.op.staff.contains(id);   // they've got keys, it's their place
        g.objects.add(d); d.spawn(g);
        return d;
    }
    private void piece(Site s, Furniture.Kind kind, String name, Anchor a, int h) {
        int x = (int) Math.floor(a.x), z = (int) Math.floor(a.z);
        Furniture f = new Furniture(g.state.newEntityId(), kind, x, z, x, z, h, kind == Furniture.Kind.CHAIR ? toTable(s, a) : Placing.facing(g, kind, x, z, s.floor, h), 0, false, s.floor);
        f.name = name; g.objects.add(f); g.objects.furniture.add(f); f.place(g, true); s.fittings.add(f);
    }
    /** A chair looks at whatever it was pulled up to. The table's blocks aren't down yet, so ask the plan. */
    private int toTable(Site s, Anchor a) {
        Anchor t = null; double bd = 1e9;
        for (Anchor o : s.anchors) if (o.kind == 'T' || o.kind == 'K') { double d = Math.hypot(o.x - a.x, o.z - a.z); if (d < bd) { bd = d; t = o; } }
        if (t == null || bd > 3) return Placing.facing(g, Furniture.Kind.CHAIR, (int) Math.floor(a.x), (int) Math.floor(a.z), s.floor, 1);   // no table: back to the wall
        float dx = t.x - a.x, dz = t.z - a.z;
        return Math.abs(dx) > Math.abs(dz) ? dx < 0 ? 1 : 3 : dz < 0 ? 0 : 2;
    }
    /** Every way in goes all the way to every bit of the place, or it isn't a way in. */
    public List<String> unreachable(Site s) {
        List<String> bad = new ArrayList<>();
        for (Door d : s.ways) {
            float[] o = outside(s, d, 3);
            for (Anchor a : s.anchors) if (a.kind == 'P' && g.vox.navigation.route(o[0], s.floor, o[1], a.x, s.floor, a.z, x -> true, false, 0, null, g.time) == null) bad.add(d.name + " to " + (int) a.x + "," + (int) a.z);
        }
        return bad;
    }
    /** So far out from a door, on the street side. */
    public float[] outside(Site s, Door d, float far) {
        float x = 0, z = 0; for (int[] c : d.cells) { x += c[0] + .5f; z += c[1] + .5f; } x /= d.cells.length; z /= d.cells.length;
        if (d.cells[0][0] == s.x0) return new float[]{s.x0 - far, z};
        if (d.cells[0][0] == s.x1) return new float[]{s.x1 + 1 + far, z};
        return d.cells[0][1] == s.z0 ? new float[]{x, s.z0 - far} : new float[]{x, s.z1 + 1 + far};
    }
    /** The street gets its lamp posts back. */
    private void back(Site s) {
        for (Furniture f : s.moved) { f.removed = false; if (g.objects.get(f.id) == null) g.objects.add(f); g.objects.furniture.add(f); f.place(g, true); }
        s.moved.clear();
    }
    /** Knocks it down and puts back what was there. */
    public void raze(Site s) {
        for (Furniture f : s.fittings) { if (f.exists()) f.place(g, false); f.removed = true; g.objects.furniture.remove(f); }
        for (List<Door> l : List.of(s.ways, s.inner)) for (Door d : l) { d.setLocked(g, false); d.setOpen(g, true, null, g.state.newRequestId()); d.removed = true; }
        for (Container c : s.stores) { for (ItemStack i : c.contents.stacks()) if (i != null) g.state.burn(i.def, i.amount); c.contents.clear(); c.removed = true; }
        boolean was = g.plannedEdits; g.plannedEdits = true;
        for (int k = s.was.size() - 1; k >= 0; k--) { int[] q = s.was.get(k); set(q[0], q[1], q[2], q[3]); }
        back(s);
        g.plannedEdits = was;
        sites.remove(s);
    }

    // ------------------------------------------------------------------ setting up shop
    public Role owner(Activity a) { return Role.parse(owners.get(a.faction())); }
    /** Why this lot can't run that in there, or null if they can. Changes nothing. */
    public String refusal(Site s, Role who, String primary, List<String> secondary, List<Npc> staff, List<ItemStack> stock) {
        if (!s.fitted) return "It isn't fitted out.";
        if (s.op != null && s.op.life != Life.WITHDRAWN) return "Somebody's already in there.";
        if (secondary.size() > 2) return "Two sidelines at most.";
        List<String> all = new ArrayList<>(); all.add(primary); all.addAll(secondary);
        if (new HashSet<>(all).size() != all.size()) return "Same thing twice.";
        for (String id : all) {
            Activity a = activities.get(id);
            if (a == null) return "No such activity: " + id + ".";
            if (who == null || owner(a) != who) return a.name + " isn't theirs.";
            if (!a.subtypes.contains(s.plan.subtype)) return "Wrong kind of building for " + a.name + ".";
            for (String so : a.fixtures) if (java.util.Arrays.stream(so.split("\\|")).noneMatch(s.has()::contains)) return "Nothing to do it with: " + a.name + " needs SO-" + so + ".";
        }
        for (String so : s.subtype().base) if (!s.has().contains(so)) return "The place is missing SO-" + so + ".";
        if (stock.isEmpty()) return "Nothing to work with.";
        if (!unreachable(s).isEmpty()) return "You can't get to half of it.";
        int[] band = bands.get(s.plan.size);
        if (staff.size() < 2) return "Not enough people.";
        if (staff.size() > band[1]) return "Too many people for the place.";
        Set<Long> seen = new HashSet<>();
        for (Npc n : staff) {
            var m = city.roles.crew(n.id);
            if (m == null || m.role != who) return n.name + " isn't one of theirs.";
            if (!n.alive || city.recovery.isDowned(n) || g.law.inCustody(n) || m.suspended) return n.name + " isn't available.";
            if (!seen.add(n.id) || of(n.id) != null) return n.name + " is already on something.";
        }
        return null;
    }
    /** Opens the place. The goods go in the crates; anything that won't fit and the whole thing's off. */
    public String commission(Site s, Role who, String primary, List<String> secondary, List<Npc> staff, List<ItemStack> stock) {
        String no = refusal(s, who, primary, secondary, staff, stock);
        if (no != null) return no;
        List<Container> into = new ArrayList<>(); List<ItemStack> in = new ArrayList<>();
        for (int i = 0; i < stock.size(); i++) {
            Container c = null;
            for (int k = 0; k < s.stores.size() && c == null; k++) { Container q = s.stores.get((i + k) % s.stores.size()); if (q.contents.add(stock.get(i))) c = q; }
            if (c == null) { for (int k = 0; k < in.size(); k++) { var g2 = into.get(k).contents; for (int j = 0; j < g2.size(); j++) if (g2.get(j) == in.get(k)) g2.set(j, null); } return "Nowhere to put it all."; }
            into.add(c); in.add(stock.get(i));
        }
        Operation op = new Operation(g.state.newEntityId(), s, who, activities.get(primary), secondary.stream().map(activities::get).toList(), g.state.minutes);
        for (Npc n : staff) op.staff.add(n.id);
        op.stocked = stock.size(); s.op = op; if (lots().containsKey(s.id)) dress(s);
        life(op, Life.OPERATING, op.primary.name + ", " + staff.size() + " on");
        work(op);
        return null;
    }
    private void life(Operation op, Life l, String why) {
        if (op.life == l) return;
        op.life = l; op.note(g.state.minutes, l + ": " + why);
        g.state.commit("Compound" + l.name().charAt(0) + l.name().substring(1).toLowerCase(java.util.Locale.ROOT), 0, op.id, DevCity.CITY, 0, op.site.id + ": " + why);
    }
    public Operation of(long who) { for (Site s : sites) if (s.op != null && s.op.life != Life.WITHDRAWN && s.op.staff.contains(who)) return s.op; return null; }
    /** Robbing the place, or being robbed. Either way he's not stopping to gossip about it. */
    public boolean busy(Npc n) {
        for (Site s : sites) {
            Operation op = s.op;
            if (op == null || op.life == Life.WITHDRAWN) continue;
            if (op.hit != null && op.hit.step != Hit.Step.OVER && op.hit.crew.contains(n.id)) return true;
            if (op.staff.contains(n.id) && rank(op.knows(n.id)) >= rank(Mood.ALERTED)) return true;
        }
        return false;
    }
    /** Still standing, still here, still theirs. */
    public List<Npc> present(Operation op) {
        List<Npc> l = new ArrayList<>();
        for (long id : op.staff) if (g.actor(id) instanceof Npc n && !out(n) && op.site.holds(n.x, n.z)) l.add(n);
        return l;
    }
    private boolean out(Npc n) { return !n.alive || city.recovery.isDowned(n) || g.law.inCustody(n); }

    // ------------------------------------------------------------------ a normal day
    /** Everybody somewhere sensible, doing what the place is for. They swap about so it doesn't look like a wax museum. */
    private void work(Operation op) {
        op.nextWork = g.time + 22 + (op.id % 7);
        List<Anchor> spots = new ArrayList<>(op.site.at('P'));
        if (spots.isEmpty()) return;
        int turn = (int) (g.time / 22), k = 0;
        for (Npc n : present(op)) {
            if (op.job != null && op.job.worker == n.id) continue;
            if (city.grub.running(n.id)) { k++; continue; }   // out getting the dinner in
            if (n.routine != null && g.time < n.routine.eatingUntil) { k++; continue; }   // Howard: let them finish the sandwich
            // clocked off: whatever he's doing, he can stop. home, or wherever it is they go
            if (n.routine != null && !n.routine.onShift(g.state.hourOfDay())) { if (n.duty != null && mine(n)) { n.duty = null; n.nextThink = 0; } continue; }
            if (n.fightTarget != 0 || n.fearOf != 0 || n.reacting || op.knows(n.id) != Mood.ROUTINE || n.duty != null && !mine(n)) { k++; continue; }
            Anchor a = spots.get((k * 3 + turn) % spots.size());
            while (taken(op, n, a) && k < 60) a = spots.get((++k * 3 + turn) % spots.size());
            Anchor at = null; double bd = 3.2;
            for (Anchor f : op.site.anchors) if ("CSVRKTNUQX".indexOf(f.kind) >= 0) { double d = Math.hypot(f.x - a.x, f.z - a.z); if (d < bd) { bd = d; at = f; } }
            float face = at == null ? Float.NaN : (float) Math.atan2(-(at.x - a.x), -(at.z - a.z));
            n.duty = new Duty(Duty.Kind.EVENT, op.id, a.x, a.z, face, false, g.time + 60, op.primary.work);
            n.duty.within = .7f; n.nextThink = 0;
            k++;
        }
    }
    private boolean mine(Npc n) { return n.duty.kind == Duty.Kind.EVENT && of(n.id) != null && n.duty.incident == of(n.id).id; }
    private boolean taken(Operation op, Npc me, Anchor a) {
        for (long id : op.staff) if (id != me.id && g.actor(id) instanceof Npc o && o.duty != null && Math.hypot(o.duty.x - a.x, o.duty.z - a.z) < .6) return true;
        return false;
    }

    // ------------------------------------------------------------------ production
    private Container with(Site s, String item) { for (Container c : s.stores) if (!c.removed) for (ItemStack i : c.contents.stacks()) if (i != null && i.def.id.equals(item)) return c; return null; }
    /** Why a batch can't be started right now, or null. */
    public String batchRefusal(Operation op, Npc n) {
        Batch b = batchOf(op);
        if (b == null) return "They don't make anything here.";
        if (op.job != null) return "There's one on already.";
        if (op.life != Life.OPERATING || op.mood != Mood.ROUTINE) return "Not now.";
        if (n == null || !op.staff.contains(n.id) || out(n) || !op.site.holds(n.x, n.z)) return "Nobody to do it.";
        if (op.site.at('X').isEmpty()) return "Nowhere to do it.";
        if (count(op.site, b.input) < b.count) return "Out of supplies.";
        return null;
    }
    private int count(Site s, String item) { int k = 0; for (Container c : s.stores) if (!c.removed) for (ItemStack i : c.contents.stacks()) if (i != null && i.def.id.equals(item)) k += i.amount; return k; }
    private Batch batchOf(Operation op) { for (Batch b : batches.values()) { if (b.activity.equals(op.primary.id)) return b; for (Activity a : op.secondary) if (a.id.equals(b.activity)) return b; } return null; }
    /** The free spot nearest the station, so he isn't stood in it. */
    private Anchor bench(Operation op) { Anchor x = op.site.at('X').getFirst(), best = null; double bd = 1e9; for (Anchor a : op.site.at('P')) { double d = Math.hypot(a.x - x.x, a.z - x.z); if (d < bd) { bd = d; best = a; } } return best; }
    private void batch(Operation op) {
        Batch b = batchOf(op);
        if (b == null) return;
        Job j = op.job;
        if (j == null) {
            for (Npc n : present(op)) if (n.fightTarget == 0 && (n.routine == null || n.routine.onShift(g.state.hourOfDay())) && op.knows(n.id) == Mood.ROUTINE && (n.duty == null || mine(n)) && batchRefusal(op, n) == null) {
                op.job = new Job(b, n.id, bench(op), g.state.minutes + b.minutes); op.job.seen = g.state.minutes; n.duty = null;
                op.note(g.state.minutes, n.name + " started " + b.id); return;
            }
            return;
        }
        Npc n = g.actor(j.worker) instanceof Npc w ? w : null;
        // whatever he was doing it for, he isn't now. nothing was used yet
        if (n == null || out(n) || op.mood != Mood.ROUTINE && op.mood != Mood.SUSPICIOUS || op.life != Life.OPERATING) { op.job = null; op.spoiled++; op.note(g.state.minutes, b.id + " dropped"); return; }
        if (n.duty == null || !n.duty.why.equals("working the station")) {
            Anchor x = op.site.at('X').getFirst();
            n.duty = new Duty(Duty.Kind.EVENT, op.id, j.at.x, j.at.z, (float) Math.atan2(-(x.x - j.at.x), -(x.z - j.at.z)), false, g.time + 600, "working the station"); n.duty.within = .5f; n.nextThink = 0;
        }
        n.duty.until = g.time + 600;
        double now = g.state.minutes, gone = now - j.seen; j.seen = now;
        if (n.distTo(j.at.x, j.at.z) > 1.4f) { j.due += gone; return; }   // the clock only runs while he's stood there
        if (g.time - n.grabAt > 2.6) { Anchor x = op.site.at('X').getFirst(); n.grab(g.time, x.x, op.site.floor + .95f, x.z); }
        if (now < j.due) return;
        finish(op, j, n);
    }
    /** Room for it first, then one goes and the other comes, or neither does. */
    private void finish(Operation op, Job j, Npc n) {
        Batch b = j.batch; var od = rpg.item.Items.find(b.output);
        op.job = null;
        if (count(op.site, b.input) < b.count) { op.spoiled++; op.note(g.state.minutes, b.id + " dropped: somebody took the supplies"); return; }
        ItemStack made = dark.econ.Drug.of(od) != null ? dark.econ.Drug.lot(od, b.units, op.operator.name().toLowerCase(java.util.Locale.ROOT)) : new ItemStack(od, b.units);
        Container into = null; for (Container c : op.site.stores) if (into == null && !c.removed && c.contents.add(made)) into = c;
        if (into == null) { op.spoiled++; op.note(g.state.minutes, b.id + " dropped: nowhere to put it"); op.nextWork = 0; return; }
        g.state.mint(od, b.units);
        int left = b.count;
        for (Container c : op.site.stores) for (int i = 0; i < c.contents.size() && left > 0; i++) { ItemStack s = c.contents.get(i); if (s == null || !s.def.id.equals(b.input)) continue; int k = Math.min(left, s.amount); if (k == s.amount) c.contents.set(i, null); else s.amount -= k; g.state.burn(s.def, k); left -= k; }
        op.made++; op.note(g.state.minutes, n.name + " finished " + b.id);
        g.state.commit("CompoundBatch", n.id, op.id, DevCity.CITY, into.id, b.id + ": " + b.units + " " + od.name);
        if (n.speech == null) g.ai.say(n, op.operator == Role.DEMONIOS ? "That's another one done, homes." : op.operator == Role.KINFOLK ? "That's another one, bruh." : op.operator == Role.YAKUZA ? "Finish. Count it." : "That's another one done.");
        n.duty = null;
    }

    // ------------------------------------------------------------------ noticing
    public void update() {
        if (g.time < next) return;
        next = g.time + .25;
        if (city.flags.raise("compounds.settled", g.state.minutes)) settleIn();
        if (sites.isEmpty()) return;
        if (demoAt > 0 && g.time > demoAt) demoOpen();
        if (!coming.isEmpty() && g.time - comingAt > .3) coming.clear();
        for (Site s : sites) if (s.fitAt > 0 && g.time > s.fitAt) { s.fitAt = 0; fit(s); if (s.op != null && s.op.life == Life.OPERATING) work(s.op); }
        for (Placement p : List.copyOf(placed.values())) for (Site s : List.copyOf(sites)) if (s.fitted && s.op == null && s.id.equals(p.site)) open(s, p);
        for (Site s : List.copyOf(sites)) if (s.fitted && s.op != null && s.op.life != Life.WITHDRAWN) { guest(s.op); notice(s.op); if (s.op.hit != null) hit(s.op); batch(s.op); settle(s.op); s.op.units = units(s); }
    }
    /** What one of them can tell with his own eyes. */
    private Mood sees(Operation op, Npc n) {
        if (n.fightTarget != 0 || g.time - n.gunShotAt < 4) return Mood.ENGAGED;
        Mood m = Mood.ROUTINE;
        for (Actor a : g.actors()) {
            if (a == g.player && solo(op) && a.alive && n.distTo(a) < NEAR && g.ai.canSee(n, a)) { m = Mood.ALERTED; continue; }
            if (a == n || !a.alive || n.distTo(a.x, a.z) > NEAR || !(a instanceof Npc o)) continue;
            boolean police = o.watch(), raider = op.hit != null && op.hit.crew.contains(o.id) && op.hit.step != Hit.Step.OVER;
            if (!police && !raider || m == Mood.ALERTED || !g.ai.canSee(n, o)) continue;
            m = raider || city.raids.on(o) ? Mood.ALERTED : Mood.SUSPICIOUS;
        }
        return m;
    }
    private void notice(Operation op) {
        List<Npc> here = present(op);
        Mood top = Mood.ROUTINE;
        for (Npc n : here) {
            Mood m = sees(op, n);
            if (rank(m) > rank(op.knows(n.id))) learn(op, n, m, null);
        }
        // he only knows because somebody told him: close enough to hear it, and a second to say it
        for (Npc n : here) for (Npc o : here) {
            if (n == o || rank(op.knows(o.id)) < rank(Mood.ALERTED) || rank(op.knows(n.id)) >= rank(Mood.ALERTED)) continue;
            if (g.time - op.toldAt.getOrDefault(o.id, g.time) < 1.1 || n.distTo(o) > EARSHOT) continue;
            learn(op, n, Mood.ALERTED, o);
        }
        for (Npc n : here) if (rank(op.knows(n.id)) > rank(top)) top = op.knows(n.id);
        if (rank(top) > rank(op.mood) || op.mood == Mood.RECOVERY && rank(top) >= rank(Mood.ALERTED)) mood(op, top);
        if (g.time > op.nextWork && op.mood == Mood.ROUTINE && op.life == Life.OPERATING) work(op);
    }
    private static int rank(Mood m) { return m == Mood.RECOVERY ? 0 : m.ordinal(); }
    private void mood(Operation op, Mood m) {
        op.mood = m; op.moodAt = g.time; op.calmAt = -1; op.note(g.state.minutes, "mood " + m);
        if (m == Mood.ENGAGED && op.life == Life.OPERATING) life(op, Life.INTERRUPTED, city.raids.now != null && city.raids.now.phase != Raids.Phase.DONE ? "police at the door" : "somebody's shooting");
    }
    private void learn(Operation op, Npc n, Mood m, Npc from) {
        op.knows.put(n.id, m); op.toldAt.put(n.id, g.time);
        if (rank(m) < rank(Mood.ALERTED)) { if (n.speech == null && op.mood == Mood.ROUTINE) g.ai.say(n, line(op, 0)); return; }
        boolean raided = city.raids.now != null && city.raids.now.phase != Raids.Phase.DONE && city.raids.now.suspects.contains(n.id) && city.raids.now.phase != Raids.Phase.STACK;
        op.note(g.state.minutes, n.name + (from == null ? " saw it" : " heard it from " + from.name));
        if (n.duty != null && mine(n)) n.duty = null;
        n.nextThink = 0;
        if (raided) return;   // the raid's got its own ideas about what they do at the door
        if (from == null && n.speech == null) g.ai.say(n, line(op, op.hit != null && op.hit.step != Hit.Step.OVER ? 2 : 1));
        city.policeArms.shoulder(n);
        if (op.hit != null && op.hit.step != Hit.Step.OVER) {
            Actor foe = nearest(n, op.hit.crew);
            if (foe != null && g.ai.canSee(n, foe)) at(n, foe);
            else if (foe != null) { Anchor a = cover(op, n, foe); n.duty = new Duty(Duty.Kind.EVENT, op.id, a.x, a.z, (float) Math.atan2(-(foe.x - a.x), -(foe.z - a.z)), true, g.time + 40, "waiting for them to come in"); n.duty.within = .7f; }
        }
    }
    private String line(Operation op, int what) {
        boolean kin = op.operator == Role.KINFOLK, dem = op.operator == Role.DEMONIOS;
        if (op.operator == Role.YAKUZA) return switch (what) { case 0 -> "Satsu outside. Keep work. Quiet."; case 1 -> "They at door! Go to your place, hayaku!"; case 2 -> "Oi! We have bad guest. Now!"; case 3 -> "They gone. Look after our brothers."; default -> "This place is finish. Leave nothing."; };
        return switch (what) {
            case 0 -> kin ? "Aye, twelve out there. Be cool." : dem ? "Cops outside, homes. Stay cool." : "There's a cop out there. Nobody do anything stupid.";
            case 1 -> kin ? "Twelve comin' heavy! They finna hit us!" : dem ? "It's a raid, ese! Get up, get up!" : "They're coming in! Off your asses!";
            case 2 -> kin ? "We got company! That ain't our people!" : dem ? "They're hitting us, homes! Strap up!" : "We've got visitors! Guns, now!";
            case 3 -> kin ? "They gone. Check on everybody." : dem ? "They're gone, homes. Who's hit?" : "It's over. Somebody count heads.";
            default -> kin ? "This spot's burnt. We out." : dem ? "This place is hot now, ese. We're done here." : "This place is finished. Lock it up.";
        };
    }
    private static boolean solo(Operation op) { return op.hit != null && op.hit.solo && op.hit.step != Hit.Step.OVER; }
    private Actor nearest(Npc n, List<Long> of) { Actor b = null; for (long id : of) if (g.actor(id) instanceof Actor o && o.alive && !(o instanceof Npc q && out(q)) && (b == null || n.distTo(o) < n.distTo(b))) b = o; return b; }
    /** Somewhere near with something solid between him and whoever's coming. */
    private Anchor cover(Operation op, Npc n, Actor foe) {
        Anchor best = null; double bd = 1e9;
        for (Anchor a : op.site.at('P')) {
            double s = n.distTo(a.x, a.z) + (taken(op, n, a) ? 10 : 0) + (Math.hypot(a.x - foe.x, a.z - foe.z) < 5 ? 8 : 0);
            for (Anchor c : op.site.anchors) if ("CRKTU".indexOf(c.kind) >= 0 && Math.hypot(c.x - a.x, c.z - a.z) < 2.6) { s -= 3; break; }
            if (s < bd) { bd = s; best = a; }
        }
        return best;
    }
    private void at(Npc a, Actor b) {
        g.ai.provoked(a, b); a.provokedUntil = g.time + 120; city.policeArms.ready(a, b);
    }
    /** Quiet again. Whoever's left picks the place up, or decides it's not worth it. */
    private void settle(Operation op) {
        List<Npc> here = present(op);
        boolean busy = op.searching() || op.hit != null && op.hit.step != Hit.Step.OVER || city.raids.now != null && city.raids.now.phase != Raids.Phase.DONE && city.raids.now.holds(op.site.cx(), op.site.cz());
        for (Npc n : here) if (sees(op, n) != Mood.ROUTINE) busy = true;
        if (busy) { op.calmAt = -1; return; }
        if (op.mood != Mood.ROUTINE && op.calmAt < 0) op.calmAt = g.time;
        if (op.calmAt < 0 || g.time - op.calmAt < (op.mood == Mood.SUSPICIOUS ? 8 : op.mood == Mood.RECOVERY ? SETTLE : 6)) return;
        op.calmAt = -1;
        if (op.mood != Mood.RECOVERY && op.mood != Mood.SUSPICIOUS) {
            mood(op, Mood.RECOVERY); op.knows.clear();
            boolean go = here.size() < 2 || op.site.stock() == 0 || op.raid != null;
            if (!here.isEmpty()) { Npc n = here.getFirst(); if (n.speech == null) g.ai.say(n, line(op, go ? 4 : 3)); }
            for (Npc n : here) if (n.duty != null && mine(n)) n.duty = null;
            if (go && op.raid != null) city.factionOps.shut(op.operator, op.site.cx(), op.site.cz());
            if (go) quit(op, here.isEmpty() ? "nobody left to run it" : op.site.stock() == 0 ? "cleaned out" : "too hot, or too few of them");
            else life(op, Life.RECOVERING, here.size() + " of " + op.staff.size() + " still on their feet");
            return;
        }
        op.knows.clear(); mood(op, Mood.ROUTINE); op.staff.removeIf(id -> !(g.actor(id) instanceof Npc n) || out(n));
        life(op, Life.OPERATING, "back to it with " + here.size());
        work(op);
    }

    // ------------------------------------------------------------------ persistence
    /** The building, the doors and who's in business. Crates and people are already in the save on their own account. */
    public Map<String, Object> save() {
        List<Object> l = new ArrayList<>();
        for (Site s : sites) {
            if (!s.fitted) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.id); m.put("plan", s.plan.id); m.put("x", s.x0); m.put("z", s.z0); m.put("floor", s.floor); m.put("demo", s == demo);
            m.put("crates", s.stores.stream().filter(c -> !c.removed).map(c -> c.id).toList());
            List<Object> d = new ArrayList<>();
            for (List<Door> ds : List.of(s.ways, s.inner)) for (Door q : ds) d.add((q.locked ? 1 : 0) + (q.open ? 2 : 0));
            m.put("doors", d);
            if (s.op != null) {
                Operation op = s.op; Map<String, Object> o = new LinkedHashMap<>();
                o.put("id", op.id); o.put("who", op.operator.name()); o.put("primary", op.primary.id); o.put("secondary", op.secondary.stream().map(Activity::id).toList());
                o.put("life", op.life.name()); o.put("opened", op.opened); o.put("staff", new ArrayList<>(op.staff)); o.put("stocked", op.stocked); o.put("made", op.made); o.put("barred", op.barred); if (op.job != null) o.put("job", List.of(op.job.batch.id, op.job.worker, op.job.due)); o.put("history", new ArrayList<>(op.history));
                m.put("op", o);
            }
            l.add(m);
        }
        return Map.of("sites", l);
    }
    /** A fight that was on when it was saved is over: whoever's still about picks up from there. */
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        for (Site s : List.copyOf(sites)) drop(s);
        demo = null; demoAt = 0; demoCast.clear(); last = null; lastAt = -1e9;
        for (var o : Data.list(m, "sites")) {
            if (!plans.containsKey(Data.str(o, "plan", ""))) continue;
            Site s = raise(Data.str(o, "id", ""), Data.str(o, "plan", ""), (int) Data.lng(o, "x", 0), (int) Data.lng(o, "z", 0), (int) Data.lng(o, "floor", DevCity.FLOOR));
            s.crates = Data.raw(o, "crates").stream().map(x -> ((Number) x).longValue()).toList(); s.doorsWere = Data.raw(o, "doors"); s.fitAt = g.time + .4;
            if (o.get("op") instanceof Map<?, ?> q) {
                var p = (Map<String, Object>) q;
                Activity a = activities.get(Data.str(p, "primary", "")); Role who = Role.parse(Data.str(p, "who", ""));
                if (a != null && who != null) {
                    s.op = new Operation(Data.lng(p, "id", 0), s, who, a, Data.raw(p, "secondary").stream().map(x -> activities.get(x.toString())).filter(java.util.Objects::nonNull).toList(), Data.num(p, "opened", 0));
                    s.op.life = Life.valueOf(Data.str(p, "life", "OPERATING")); s.op.stocked = (int) Data.lng(p, "stocked", 0); s.op.made = (int) Data.lng(p, "made", 0); s.op.barred = Data.bool(p, "barred", false);
                    if (p.get("job") instanceof List<?> jl && batches.get(jl.get(0).toString()) != null && !s.at('X').isEmpty()) { s.op.job = new Job(batches.get(jl.get(0).toString()), ((Number) jl.get(1)).longValue(), bench(s.op), ((Number) jl.get(2)).doubleValue()); s.op.job.seen = g.state.minutes; }
                    for (Object id : Data.raw(p, "staff")) if (g.actor(((Number) id).longValue()) instanceof Npc) s.op.staff.add(((Number) id).longValue());
                    for (Object h : Data.raw(p, "history")) s.op.history.add(h.toString());
                    if (s.op.life == Life.INTERRUPTED || s.op.life == Life.RECOVERING) { s.op.mood = Mood.RECOVERY; s.op.moodAt = g.time; }
                }
            }
            if (Data.bool(o, "demo", false)) { demo = s; if (s.op != null) for (long id : s.op.staff) if (g.actor(id) instanceof Npc n) demoCast.add(n); }
        }
    }
    /** Another save's about to go in: take the building off the map and leave everything else to the loader. */
    private void drop(Site s) {
        for (Furniture f : s.fittings) { if (f.exists()) f.place(g, false); f.removed = true; g.objects.furniture.remove(f); }
        for (List<Door> l : List.of(s.ways, s.inner)) for (Door d : l) { d.setLocked(g, false); d.setOpen(g, true, null, g.state.newRequestId()); d.removed = true; }
        boolean was = g.plannedEdits; g.plannedEdits = true;
        for (int k = s.was.size() - 1; k >= 0; k--) { int[] q = s.was.get(k); set(q[0], q[1], q[2], q[3]); }
        back(s);
        g.plannedEdits = was; sites.remove(s);
    }

    // ------------------------------------------------------------------ from the console
    private Site demo; private dark.ai.People.Kind demoCrew; private double demoAt; private final List<Npc> demoCast = new ArrayList<>();
    /** One in front of you, staffed and stocked, or why not. */
    public String demo(String plan, dark.ai.People.Kind kind) {
        if (demo != null) return "There's one up already. Clear it first.";
        Plan p = plans.get(plan);
        if (p == null) return "Plans: " + String.join(", ", plans.keySet());
        Role who = role(kind);
        if (who == null) return "Mafia, Yakuza, Kinfolk or Demonios.";
        Actor a = g.player;
        int x0 = Math.round(a.x - (float) Math.sin(a.yaw) * (p.w() / 2f + 6)) - p.w() / 2, z0 = Math.round(a.z - (float) Math.cos(a.yaw) * (p.d() / 2f + 6)) - p.d() / 2, f = Math.round(a.y);
        for (int x = x0 - 2; x < x0 + p.w() + 2; x++) for (int z = z0 - 2; z < z0 + p.d() + 2; z++) {
            if (!g.vox.solid(x, f - 1, z)) return "The ground isn't flat enough.";
            for (int y = f; y < f + 8; y++) if (g.vox.block(x, y, z) != Blocks.AIR) return "There's something in the way. Face an open lot.";
        }
        demo = raise("CMP-CONSOLE", plan, x0, z0, f); demoCrew = kind; demoAt = g.time + .4;
        return null;
    }
    private static Role role(dark.ai.People.Kind k) { return k == null ? null : switch (k) { case MAFIA -> Role.MAFIA; case KINFOLK -> Role.KINFOLK; case DEMONIOS -> Role.DEMONIOS; case YAKUZA -> Role.YAKUZA; default -> null; }; }
    private void demoOpen() {
        Site s = demo; Role who = role(demoCrew); demoAt = 0;
        fit(s);
        List<Anchor> spots = s.at('P'); List<Npc> crew = new ArrayList<>();
        for (int i = 0; i < Math.min(spots.size(), bands.get(s.plan.size)[1]); i++) crew.add(guest(demoCrew, spots.get(i).x, spots.get(i).z));
        List<ItemStack> stock = new ArrayList<>();
        for (String id : new String[]{"package_a", "package_b", "package_e"}) { var d = rpg.item.Items.find(id); stock.add(dark.econ.Drug.lot(d, 12, who.name().toLowerCase(java.util.Locale.ROOT))); }
        String no = "Nothing they run fits in there.";
        for (Activity a : activities.values()) if (owner(a) == who && (no = commission(s, who, a.id, List.of(), crew, stock)) == null) break;
        if (no == null) for (ItemStack i : stock) g.state.mint(i.def, i.amount);
        g.ui.console.print(no == null ? s.op.primary.name + " is open." : no, 0xFFFFFFFF);
        if (no != null) demoClear();
    }
    private Npc guest(dark.ai.People.Kind k, float x, float z) { Npc n = dark.ai.People.make(g, k, x, z, 0); n.duty = null; n.hunt = null; demoCast.add(n); return n; }
    /** police, or another crew. */
    public String demoRaid(String by) {
        if (demo == null || demo.op == null) return "Nothing to raid.";
        float[] o = outside(demo, demo.ways.getFirst(), 12), b = outside(demo, demo.ways.getLast(), 12);
        if (by.equals("police")) {
            if (city.raids.now != null && city.raids.now.phase != Raids.Phase.DONE) return "They're already on one.";
            List<Npc> swat = new ArrayList<>(), patrol = new ArrayList<>();
            for (int i = 0; i < 6; i++) { float[] q = i % 2 == 0 ? o : b; swat.add(guest(dark.ai.People.Kind.SWAT, q[0] + i * .4f, q[1] - 2 + i)); }
            for (int i = 0; i < 4; i++) patrol.add(guest(dark.ai.People.Kind.POLICE, o[0] - 3 + i * 2, o[1] + 3));
            warrant(demo, swat, patrol); return null;
        }
        dark.ai.People.Kind k = null;
        for (var q : dark.ai.People.Kind.values()) if (q.name().equalsIgnoreCase(by)) k = q;
        if (role(k) == null || role(k) == demo.op.operator) return "Police, or a crew that isn't theirs.";
        List<Npc> crew = new ArrayList<>();
        for (int i = 0; i < 6; i++) crew.add(guest(k, o[0] - 3 + i * 1.3f, o[1]));
        return raid(demo, crew);
    }
    public String demoClear() {
        if (demo == null) return "Nothing to clear.";
        for (Npc n : demoCast) if (!n.alive || !g.law.inCustody(n)) g.ai.discard(n);
        demoCast.clear();
        if (city.raids.now != null && demo.op != null && city.raids.now == demo.op.raid) city.raids.now = null;
        raze(demo); demo = null; demoAt = 0;
        return null;
    }
    public List<String> demoStatus() {
        if (demo == null || demo.op == null) return List.of("None up. compound <" + String.join("|", plans.keySet()) + "> <mafia|kinfolk|demonios>, then compound raid <police|crew>, compound clear.");
        List<String> l = new ArrayList<>(); l.add(demo.op.primary.name + ": " + demo.op.life + ", " + demo.op.mood + ", " + present(demo.op).size() + " in, " + demo.stock() + " in the crates"); l.addAll(demo.op.history); return l;
    }

    // ------------------------------------------------------------------ keeping the shelves full
    static final double WHOLESALE = .55;
    /** Once a day: whatever they're down on, bought in with their own money. Broke means empty crates. */
    public void resupply() {
        for (Site s : sites) {
            if (s.op == null || s.op.life != Life.OPERATING || s.op.operator == null) continue;
            var keeps = keeps(s);
            String pot = "org:" + s.op.operator.name().toLowerCase(java.util.Locale.ROOT);
            if (keeps.isEmpty() || !city.ledger.has(pot)) continue;
            for (var e : keeps.entrySet()) {
                var d = rpg.item.Items.find(e.getKey()); if (d == null) continue;
                int want = ((Number) e.getValue()).intValue() - count(s, d.id); long each = each(d);
                // half the pot stays in the pot
                int buy = (int) Math.min(want, city.ledger.balance(pot) / 2 / each);
                if (buy <= 0) continue;
                ItemStack in = dark.econ.Drug.of(d) == null ? new ItemStack(d, buy) : dark.econ.Drug.lot(d, buy, s.op.operator.name().toLowerCase(java.util.Locale.ROOT)); boolean put = false;
                for (Container q : s.stores) if (!q.removed && q.contents.add(in)) { put = true; break; }
                if (!put) continue;
                if (!city.ledger.transfer(pot, "ext:market", buy * each, "wholesale: " + buy + " " + d.name, city.ledger.newEvent())) { for (Container q : s.stores) for (int i = 0; i < q.contents.size(); i++) if (q.contents.get(i) == in) q.contents.set(i, null); continue; }
                g.state.mint(d, buy); s.op.note(g.state.minutes, "restocked " + buy + " " + d.name + " for $" + buy * each);
            }
        }
    }

    /** Their place has gone up and they've got one in their hand: it stays there till it calms down. */
    public boolean onEdge(Npc n) {
        if (n.sheathed || n.restraint != 0 || !dark.item.CityItems.firearm(n.main()) || g.law.inCustody(n) || city.apprehension.surrendered(n.id)) return false;
        for (Site s : sites) if (s.op != null && (s.op.mood == Mood.ALERTED || s.op.mood == Mood.ENGAGED) && s.op.staff.contains(n.id)) return true;
        return false;
    }

    // ------------------------------------------------------------------ who comes knocking
    /** A warrant on the building and whoever works there. Visitors aren't who it's about. */
    public Raids.Raid warrant(Site s, List<Npc> tactical, List<Npc> patrol) {
        var r = city.raids.serve(s.x0, s.z0, s.x1, s.z1, s.floor, tactical, patrol);
        if (s.op != null) { s.op.raid = r; s.op.note(g.state.minutes, "warrant served"); }
        return r;
    }
    /** Another crew comes for the goods. Null if they're off, or why they aren't. */
    public String raid(Site s, List<Npc> crew) {
        Operation op = s.op;
        if (op == null || op.life == Life.WITHDRAWN) return "Nobody's running anything in there.";
        if (op.hit != null && op.hit.step != Hit.Step.OVER) return "Somebody's already hitting it.";
        if (city.raids.now != null && city.raids.now.phase != Raids.Phase.DONE) return "It's crawling with police.";
        if (crew.size() < 3) return "Not enough of them.";
        for (Npc n : crew) { var m = city.roles.crew(n.id); if (out(n) || m == null || m.role == op.operator) return n.name + " can't be in on it."; }
        Hit h = new Hit(g.time);
        for (Npc n : crew) h.crew.add(n.id);
        op.hit = h; op.note(g.state.minutes, crew.size() + " coming for it");
        return null;
    }
    private void step(Operation op, Hit.Step s) { op.hit.step = s; op.hit.since = g.time; op.note(g.state.minutes, "hit " + s); }
    /** How long a sighting's worth anything, and how long two of them sit on the back way (s). */
    private static final double STALE = 8, BACK = 15;
    private void hit(Operation op) {
        Hit h = op.hit; Site s = op.site;
        if (h.step == Hit.Step.OVER) return;
        if (h.solo) { alone(op); return; }
        List<Npc> all = new ArrayList<>(), up = new ArrayList<>(), against = present(op);
        for (long id : h.crew) if (g.actor(id) instanceof Npc n && !out(n)) { all.add(n); if (!h.quit.contains(id)) up.add(n); }
        if (up.isEmpty()) { over(op, "all of them down"); return; }
        // what they've seen, and shouted to each other. Nothing else
        Npc cop = null, saw = null;
        for (Npc n : up) {
            for (Npc o : against) if (g.ai.canSee(n, o)) h.seen.put(o.id, new double[]{o.x, o.z, g.time});
            if (cop == null) for (Npc o : g.npcs) if (o.alive && o.watch() && o.distTo(n) < 34 && g.ai.canSee(n, o)) { cop = o; saw = n; break; }
            if (s.holds(n.x, n.z)) for (Anchor a : s.at('P')) if (Math.hypot(a.x - n.x, a.z - n.z) < 7 && g.vox.sight(n.x, n.eyeY(), n.z, a.x, s.floor + .9f, a.z)) h.swept.add(a);
        }
        h.seen.entrySet().removeIf(e -> g.time - e.getValue()[2] > STALE || !(g.actor(e.getKey()) instanceof Npc o) || out(o));
        boolean quiet = h.seen.isEmpty() && h.swept.containsAll(s.at('P'));
        // nobody robs a place with the police stood outside it
        if (cop != null && h.step != Hit.Step.LEAVE) {
            say(saw, "Cops! Everybody out!"); h.outcome = h.taken > 0 ? "" : "scared off";
            h.way = far(s, cop.x, cop.z); step(op, Hit.Step.LEAVE);
        }
        // half of them on the floor and it stops being about the money
        if (h.step != Hit.Step.LEAVE && up.size() * 2 < h.crew.size() && !quiet) { say(up.getFirst(), "Forget it! Out, everybody out!"); h.outcome = "beaten off"; step(op, Hit.Step.LEAVE); }
        // one of them's had enough on his own account
        if (h.step != Hit.Step.LEAVE) for (Npc n : List.copyOf(up)) if (n.hp < n.maxHp() * .35f && up.size() > 1 && dark.social.Ways.of(n).plan() != dark.social.Ways.Plan.LAST) {
            h.quit.add(n.id); up.remove(n); say(n, "I'm hit! I'm out!"); op.note(g.state.minutes, n.name + " limped off");
        }
        for (Npc n : all) if (h.quit.contains(n.id)) away(op, n, near(s, n));
        switch (h.step) {
            case APPROACH, FIGHT -> {
                int back = up.size() >= 5 && s.ways.size() > 1 && (h.fightAt < 0 || g.time - h.fightAt < BACK) ? 2 : 0;
                for (int i = 0; i < up.size(); i++) {
                    Npc n = up.get(i);
                    Npc foe = null; for (Npc o : against) if (g.ai.canSee(n, o) && (foe == null || n.distTo(o) < n.distTo(foe))) foe = o;
                    if (foe != null && n.fightTarget == 0) { n.duty = null; at(n, foe); if (h.step == Hit.Step.APPROACH) { say(n, "Everybody down! This is ours now!"); h.fightAt = g.time; step(op, Hit.Step.FIGHT); help(op); } }
                    if (n.fightTarget != 0) continue;
                    if (i >= up.size() - back) {
                        // somebody always goes out the back. So somebody waits there
                        float[] o = outside(s, s.ways.get(1), 4.5f); float side = i % 2 == 0 ? 1.6f : -1.6f; Door d = s.ways.get(1);
                        boolean ns = Math.abs(o[0] - d.x) < Math.abs(o[1] - d.z);
                        if (n.duty == null || !n.duty.why.equals("watching the back")) { float x = o[0] + (ns ? side : 0), z = o[1] + (ns ? 0 : side); n.duty = new Duty(Duty.Kind.EVENT, op.id, x, z, (float) Math.atan2(-(d.x - x), -(d.z - z)), true, g.time + 40, "watching the back"); n.duty.within = .8f; n.nextThink = 0; }
                        continue;
                    }
                    if (n.duty != null && n.duty.incident == op.id && n.duty.why.equals("hitting the place") && !n.duty.arrived()) continue;
                    // where one was last seen, or whichever corner nobody's looked in yet
                    double[] look = null; for (double[] q : h.seen.values()) if (look == null || n.distTo((float) q[0], (float) q[1]) < n.distTo((float) look[0], (float) look[1])) look = q;
                    Anchor a = null; double best = 1e9;
                    for (Anchor q : s.at('P')) {
                        if (look == null && h.swept.contains(q)) continue;
                        double d = look != null ? Math.hypot(q.x - look[0], q.z - look[1]) : n.distTo(q.x, q.z) + (up.stream().anyMatch(m -> m != n && m.duty != null && Math.hypot(m.duty.x - q.x, m.duty.z - q.z) < 1) ? 9 : 0);
                        if (d < best) { best = d; a = q; }
                    }
                    if (a == null) continue;
                    n.duty = new Duty(Duty.Kind.EVENT, op.id, a.x, a.z, Float.NaN, true, g.time + 12, "hitting the place"); n.duty.within = 1; n.nextThink = 0;
                }
                if (quiet && up.stream().anyMatch(n -> s.holds(n.x, n.z)) && up.stream().noneMatch(n -> n.fightTarget != 0)) {
                    say(up.getFirst(), "That's all of 'em. Grab everything!"); for (Npc n : up) n.duty = null;
                    // one on the door while the rest fill their pockets
                    if (up.size() >= 4) { Npc w = up.getLast(); h.lookout = w.id; float[] o = outside(s, s.ways.getFirst(), 2.6f), f = outside(s, s.ways.getFirst(), 12); w.duty = new Duty(Duty.Kind.EVENT, op.id, o[0], o[1], (float) Math.atan2(-(f[0] - o[0]), -(f[1] - o[1])), true, g.time + 90, "keeping a lookout"); w.duty.within = .8f; w.nextThink = 0; }
                    step(op, Hit.Step.LOOT);
                }
                else if (g.time - h.began > 150) { h.outcome = "gave up"; step(op, Hit.Step.LEAVE); }
            }
            case LOOT -> loot(op, up.stream().filter(n -> n.id != h.lookout).toList());
            case LEAVE -> {
                boolean clear = true;
                for (Npc n : up) clear &= away(op, n, h.way != null ? h.way : s.ways.getFirst());
                if (clear || g.time - h.since > 45) over(op, h.outcome.isEmpty() ? "got away with " + h.taken : h.outcome);
            }
            default -> { }
        }
        defend(op, against);
    }
    /** True once he's well clear. */
    private boolean away(Operation op, Npc n, Door by) {
        Site s = op.site;
        if (n.distTo(s.cx(), s.cz()) > 34) return true;
        if (n.duty == null || n.duty.incident != op.id || !n.duty.why.equals("getting away")) {
            float[] o = outside(s, by, 34); n.fightTarget = 0; n.hunt = null;
            n.duty = new Duty(Duty.Kind.EVENT, op.id, o[0], o[1] + (n.id % 5) - 2, Float.NaN, true, g.time + 40, "getting away"); n.duty.within = 3; n.nextThink = 0;
        }
        return false;
    }
    private Door far(Site s, float x, float z) { Door b = s.ways.getFirst(); for (Door d : s.ways) if (Math.hypot(d.x - x, d.z - z) > Math.hypot(b.x - x, b.z - z)) b = d; return b; }
    private Door near(Site s, Npc n) { Door b = s.ways.getFirst(); for (Door d : s.ways) if (n.distTo(d.x, d.z) < n.distTo(b.x, b.z)) b = d; return b; }
    /** Whoever's about and on the same side gets a phone call. Real people, coming from wherever they were. */
    private void help(Operation op) {
        List<Npc> in = present(op); if (in.isEmpty()) return;
        Npc who = in.stream().filter(n -> n.fightTarget == 0).findFirst().orElse(in.getFirst());
        List<Npc> near = new ArrayList<>();
        for (Npc n : g.npcs) if (!out(n) && n.loaded && !op.staff.contains(n.id) && !op.hit.crew.contains(n.id) && n.fightTarget == 0 && n.duty == null && rpg.ai.Squads.crew(n, who) && n.distTo(who) < 120) near.add(n);
        near.sort(java.util.Comparator.comparingDouble(n -> n.distTo(who)));
        for (Npc n : near.subList(0, Math.min(3, near.size()))) {
            op.hit.help.add(n.id);
            float[] o = outside(op.site, op.site.ways.getFirst(), 3);
            n.duty = new Duty(Duty.Kind.EVENT, op.id, o[0], o[1], Float.NaN, true, g.time + 60, "coming to help"); n.duty.within = 2; n.nextThink = 0;
        }
        if (!op.hit.help.isEmpty()) { say(who, "Get down here! We're getting hit!"); op.note(g.state.minutes, op.hit.help.size() + " on their way"); }
    }
    /** Theirs to lose. Some of them would sooner lose it than die for it. */
    private void defend(Operation op, List<Npc> in) {
        Hit h = op.hit;
        for (long id : h.help) if (g.actor(id) instanceof Npc n && !out(n) && n.fightTarget == 0) for (long c : h.crew) if (g.actor(c) instanceof Actor m && m.alive && !(m instanceof Npc q && out(q)) && g.ai.canSee(n, m)) { n.duty = null; at(n, m); break; }
        if (h.step != Hit.Step.FIGHT) return;
        for (Npc n : in) {
            if (h.fled.contains(n.id)) { away(op, n, near(op.site, n)); continue; }
            var w = dark.social.Ways.of(n);
            if (w.plan() == dark.social.Ways.Plan.LAST || w.plan() == dark.social.Ways.Plan.STAND || n.hp > n.maxHp() * .45f) continue;
            long mates = in.stream().filter(m -> m != n && m.distTo(n) < 12).count(), them = h.crew.stream().filter(c -> g.actor(c) instanceof Actor m && m.alive && !(m instanceof Npc q && out(q)) && g.ai.canSee(n, m)).count();
            if (them <= mates && w.run() <= 0 || w.stand() > .15f) continue;
            h.fled.add(n.id); say(n, "It ain't worth it!"); op.note(g.state.minutes, n.name + " ran");
        }
    }
    /** One armful at a time, out of the crate and into his pockets. Full pockets, that's him done. */
    private void loot(Operation op, List<Npc> up) {
        Hit h = op.hit; boolean any = false;
        List<Container> left = new ArrayList<>();
        for (Container c : op.site.stores) if (c.contents.stacks().stream().anyMatch(i -> i != null)) left.add(c);
        for (int k = 0; k < up.size() && !left.isEmpty(); k++) {
            Npc n = up.get(k);
            if (n.fightTarget != 0 || h.hands.getOrDefault(n.id, 0d) == Double.MAX_VALUE) continue;
            Container c = left.get(k % left.size());
            any = true;
            if (n.duty == null || n.duty.incident != op.id || Math.hypot(n.duty.x - c.x, n.duty.z - c.z) > .5) { n.duty = new Duty(Duty.Kind.EVENT, op.id, c.x, c.z, Float.NaN, true, g.time + 30, "cleaning the place out"); n.duty.within = 1.3f; n.nextThink = 0; }
            if (n.distTo(c.x, c.z) > 1.9f) continue;
            n.duty.faceYaw = (float) Math.atan2(-(c.x - n.x), -(c.z - n.z)); n.duty.focusUntil = g.time + 1; n.duty.until = g.time + 30;
            Double at = h.hands.get(n.id);
            if (at == null) { h.hands.put(n.id, g.time + 1.4); n.grab(g.time, c.x, c.y + .4f, c.z); continue; }
            if (g.time < at) continue;
            h.hands.remove(n.id);
            boolean got = false;
            for (int i = 0; i < c.contents.size() && !got; i++) {
                ItemStack it = c.contents.get(i);
                if (it == null || !n.store(it)) continue;
                c.contents.set(i, null); it.stolen = true; got = true; h.taken++; h.carried.merge(n.id, 1, Integer::sum);
                g.state.commit("CompoundLooted", n.id, op.id, DevCity.CITY, c.id, it.amount + " " + it.def.name);
            }
            if (!got) h.hands.put(n.id, Double.MAX_VALUE);
        }
        if (!any || left.isEmpty() || g.time - h.since > 60) { say(up.getFirst(), h.taken > 0 ? "That's enough! Move, move!" : "There's nothing here! Go!"); step(op, Hit.Step.LEAVE); }
    }
    // ------------------------------------------------------------------ you
    private static int units(Site s) { int k = 0; for (Container c : s.stores) if (!c.removed) for (ItemStack i : c.contents.stacks()) if (i != null) k += i.amount; return k; }
    private boolean theirs(Operation op) { var m = city.roles.crew(city.me); return m != null && m.role == op.operator; }
    private boolean masked() { return city.wardrobe.worn("mask") != null; }
    /** Somebody's walked in off the street. They get told, then they get told properly, and then it's their own fault. */
    private void guest(Operation op) {
        Site s = op.site; Actor p = g.player;
        if (op.lookTill > 0 && g.time > op.lookTill + 5) op.lookTill = -1;   // everybody went home halfway through
        op.found.removeIf(id -> id > 0 && g.actor(id) instanceof Npc q && !out(q) || id < 0 && g.actor(-id) instanceof Npc w && g.time >= w.provokedUntil);
        if (!p.alive || g.notarget() || city.consciousness.unconscious(p) || solo(op) || op.hit != null && op.hit.step != Hit.Step.OVER || city.raids.now != null && city.raids.now.phase != Raids.Phase.DONE && city.raids.now.holds(s.cx(), s.cz())) return;
        boolean in = p.alive && s.holds(p.x, p.z) && Math.abs(p.y - s.floor) < 4;
        int gone = op.units < 0 ? 0 : op.units - units(s);
        if (!in && op.told == 0 && !op.searching() && op.shortBy == 0 && p.distTo(s.cx(), s.cz()) > 45) return;
        List<Npc> here = present(op); if (here.isEmpty()) return;
        Npc eyes = null; for (Npc n : here) if (g.ai.canSee(n, p) && (eyes == null || n.distTo(p) < eyes.distTo(p))) eyes = n;
        // somebody's already had one off you
        for (Npc n : here) if (n.fightTarget == p.id || n.provokedBy == p.id && g.time < n.provokedUntil && !op.found.contains(-n.id)) { op.found.add(-n.id); if (!theirs(op)) { intruder(op, n, "went for " + n.name); return; } }
        // one of theirs on the floor, and nobody saw how
        for (long id : op.staff) if (!op.found.contains(id) && g.actor(id) instanceof Npc d && out(d) && !g.law.inCustody(d) && s.holds(d.x, d.z))
            for (Npc n : here) if (n.distTo(d) < 12 && facing(n, d) && g.vox.sight(n.x, n.eyeY(), n.z, d.x, d.y + .4f, d.z)) {
                op.found.add(id); say(n, "They got " + d.name.split(" ")[0] + "!"); search(op, n, d.x, d.z, "found " + d.name + " on the floor"); break;
            }
        boolean near = s.stores.stream().anyMatch(c -> p.distTo(c.x, c.z) < 3);
        if (theirs(op)) return;
        if (gone > 0 && in && near) { op.shortBy += gone; if (op.shortAt < 0) op.shortAt = g.time; }
        if (in && eyes != null) {
            boolean gun = city.loadout.drawn() != null && !p.sheathed;
            if (gun) { intruder(op, eyes, "walked in with a gun out"); return; }
            if (gone > 0 && near) { intruder(op, eyes, "caught with a hand in the crate"); return; }
            if (op.searching()) { intruder(op, eyes, "found where they shouldn't be"); return; }
            if (op.barred && !masked()) { say(eyes, "You've got some nerve coming around here."); intruder(op, eyes, "back again"); return; }
            if (op.inSince < 0) op.inSince = g.time;
            double wait = op.told == 0 ? 1.2 : op.told == 1 ? 7 : 5;
            double since = op.told == 0 ? op.inSince : op.toldAtLast;
            if (g.time - since > wait) {
                eyes.wantYaw = (float) Math.atan2(-(p.x - eyes.x), -(p.z - eyes.z));
                if (op.told == 0) { word(op, eyes, 0); for (Npc n : here) if (n.distTo(p) < 9 && n.fightTarget == 0) n.wantYaw = (float) Math.atan2(-(p.x - n.x), -(p.z - n.z)); }
                else if (op.told == 1) { word(op, eyes, 1); crowd(op, eyes, p); city.policeArms.shoulder(eyes); }
                else { intruder(op, eyes, "was told twice"); return; }
                op.told++; op.toldAtLast = g.time; op.note(g.state.minutes, eyes.name + " told them to get out (" + op.told + ")");
            } else if (op.told == 2) crowd(op, eyes, p);
        } else if (!in) {
            op.inSince = -1;
            if (op.told > 0 && op.toldAtLast > 0 && g.time - op.toldAtLast > 90) op.told = 0;   // nobody saw you go. Clean slate
            if (op.told > 0 && g.time - op.toldAtLast > 2 && eyes != null && op.toldAtLast > 0) { if (op.told > 1) word(op, eyes, 2); for (Npc n : here) if (n.duty != null && n.duty.incident == op.id && n.duty.why.equals("seeing somebody out")) n.duty = null; op.told = Math.min(op.told, 1); op.toldAtLast = -g.time; op.nextWork = 0; }
            if (op.told > 0 && g.time + op.toldAtLast > 90 && op.toldAtLast < 0) op.told = 0;
        }
        // nobody saw it go, but somebody can count
        if (op.shortBy > 0 && g.time - op.shortAt > 9 && !op.searching()) for (Npc n : here) for (Container c : s.stores)
            if (op.shortBy > 0 && n.distTo(c.x, c.z) < 4.5f && g.vox.sight(n.x, n.eyeY(), n.z, c.x, c.y + .5f, c.z)) { op.note(g.state.minutes, op.shortBy + " missing"); op.shortBy = 0; op.shortAt = -1; say(n, "Somebody's been in the stash!"); search(op, n, c.x, c.z, "the count's short"); }
        if (op.searching()) look(op, here);
    }
    private static boolean facing(Npc n, Actor a) { float dx = a.x - n.x, dz = a.z - n.z, d = (float) Math.max(.1, Math.hypot(dx, dz)); return (-Math.sin(n.yaw) * dx - Math.cos(n.yaw) * dz) / d > -.2; }
    private void word(Operation op, Npc n, int k) {
        boolean kin = op.operator == Role.KINFOLK, dem = op.operator == Role.DEMONIOS, yak = op.operator == Role.YAKUZA;
        say(n, switch (k) {
            case 0 -> kin ? "Aye, you lost? This ain't your spot." : dem ? "Ey, homes. You lost? This is private." : yak ? "Oi. Private place. You leave." : "Private property. Door's behind you.";
            case 1 -> kin ? "I ain't askin' again. Bounce." : dem ? "Last time, ese. Get the fuck out." : yak ? "Last time I say nice. Out." : "Last time. Out, or you get carried out.";
            default -> kin ? "And don't come back!" : dem ? "Keep walkin', puto!" : yak ? "Walk. And no come back!" : "Smart. Keep walking.";
        });
    }
    /** Two of them, close enough to smell. */
    private void crowd(Operation op, Npc eyes, Actor p) {
        int k = 0;
        for (Npc n : present(op)) {
            if (k >= 2 || n.fightTarget != 0 || n.distTo(p) > 12 || n != eyes && !g.ai.canSee(n, p)) continue;
            float a = (float) Math.atan2(n.x - p.x, n.z - p.z) + (k == 0 ? 0 : .7f), x = p.x + (float) Math.sin(a) * 1.7f, z = p.z + (float) Math.cos(a) * 1.7f; k++;
            if (n.duty == null || n.duty.incident != op.id || !n.duty.why.equals("seeing somebody out") || Math.hypot(n.duty.x - x, n.duty.z - z) > 1.2) { n.duty = new Duty(Duty.Kind.EVENT, op.id, x, z, Float.NaN, false, g.time + 8, "seeing somebody out"); n.duty.within = .6f; n.nextThink = 0; }
            n.duty.faceYaw = (float) Math.atan2(-(p.x - n.x), -(p.z - n.z)); n.duty.focusUntil = g.time + 1;
        }
    }
    /** Somebody's in here, or was. Two on the doors, the rest go and look. */
    private void search(Operation op, Npc n, float x, float z, String why) {
        op.lookTill = g.time + 35; op.lookX = x; op.lookZ = z; op.note(g.state.minutes, n.name + " " + why);
        learn(op, n, Mood.ALERTED, n);
    }
    private void look(Operation op, List<Npc> here) {
        if (g.time > op.lookTill) { op.lookTill = -1; for (Npc n : here) if (n.duty != null && n.duty.incident == op.id && n.duty.why.equals("looking for them")) n.duty = null; op.note(g.state.minutes, "found nobody"); return; }
        List<Anchor> spots = op.site.at('P'); int k = 0;
        for (Npc n : here) {
            k++;
            if (n.fightTarget != 0 || rank(op.knows(n.id)) < rank(Mood.ALERTED) || n.duty != null && n.duty.incident == op.id && n.duty.why.equals("looking for them") && !(n.duty.arrived() && g.time - n.duty.arrivedAt > 1.6)) continue;
            Anchor a = null; double bd = 1e9; int turn = (int) (g.time / 3);
            for (int i = 0; i < spots.size(); i++) { Anchor q = spots.get(i); if (taken(op, n, q) || n.distTo(q.x, q.z) < 2) continue; double d = Math.hypot(q.x - op.lookX, q.z - op.lookZ) + ((i * 7 + k * 5 + turn) % 11) * 1.4; if (d < bd) { bd = d; a = q; } }
            if (a == null) continue;
            n.duty = new Duty(Duty.Kind.EVENT, op.id, a.x, a.z, Float.NaN, false, g.time + 14, "looking for them"); n.duty.within = .8f; n.nextThink = 0;
        }
    }
    private void intruder(Operation op, Npc n, String why) {
        Hit h = new Hit(g.time); h.solo = true; h.crew.add(city.me); h.step = Hit.Step.FIGHT; h.fightAt = g.time; h.had = units(op.site) + op.shortBy; op.lookTill = -1; op.shortBy = 0; op.shortAt = -1;
        if (!masked()) op.barred = true;
        op.hit = h; op.told = 0; op.inSince = -1; op.note(g.state.minutes, "one person: " + why);
        for (Npc o : present(op)) if (o.duty != null && o.duty.incident == op.id) o.duty = null;
        learn(op, n, Mood.ALERTED, null);
        help(op);
    }
    /** One of you, all of them. They want you out or on the floor, and they don't leave the goods to chase you across town. */
    private void alone(Operation op) {
        Hit h = op.hit; Site s = op.site; Actor p = g.player; List<Npc> here = present(op);
        h.taken = Math.max(h.taken, h.had - units(s));
        boolean seen = false; for (Npc n : here) if (g.ai.canSee(n, p)) { seen = true; h.seen.put(p.id, new double[]{p.x, p.z, g.time}); op.lookX = p.x; op.lookZ = p.z; }
        boolean in = s.holds(p.x, p.z); float d = p.distTo(s.cx(), s.cz());
        if (seen) h.lostAt = -1; else if (h.lostAt < 0) h.lostAt = g.time;
        if (!p.alive || city.consciousness.unconscious(p) || g.law.inCustody(p)) { finish(op, "put down"); return; }
        if (!in && (d > 38 || h.lostAt > 0 && g.time - h.lostAt > 12)) {
            finish(op, h.taken > 0 ? "got away with " + h.taken : here.isEmpty() ? "shot the place up" : "ran them off"); return;
        }
        for (Npc n : here) {
            boolean sees = g.ai.canSee(n, p);
            if (n.fightTarget == p.id && !in && n.distTo(s.cx(), s.cz()) > 26) { n.fightTarget = 0; n.hunt = null; n.duty = null; }
            if (rank(op.knows(n.id)) < rank(Mood.ALERTED) || n.fightTarget != 0 || h.fled.contains(n.id)) continue;
            if (sees && (in || n.distTo(p) < 20)) { n.duty = null; at(n, p); }
        }
        // lost you: they go and look, they don't stand there till teatime
        if (h.lostAt > 0 && g.time - h.lostAt > 5) { op.lookTill = g.time + 2; look(op, here); op.lookTill = -1; }
        defend(op, here);
    }
    private void finish(Operation op, String why) {
        for (Npc n : g.npcs) if (n.fightTarget == city.me && (op.staff.contains(n.id) || op.hit.help.contains(n.id))) { n.fightTarget = 0; n.hunt = null; n.provokedUntil = 0; if (n.duty != null && n.duty.incident == op.id) n.duty = null; n.nextThink = 0; }
        for (long id : op.staff) if (g.actor(id) instanceof Npc n && n.alive) city.relations.nudge(id, city.me, masked() ? -.1f : -.5f, "hit their place");
        op.lookTill = -1; over(op, why);
    }
    private void say(Npc n, String s) { n.speechUntil = g.time - 1; g.ai.say(n, s); }
    /** The last place that got robbed, and when it finished (game minutes). People are on about it for hours. */
    public Operation last; public double lastAt = -1e9;
    public boolean fresh() { return last != null && last.hit != null && g.state.minutes >= lastAt && g.state.minutes - lastAt < 600; }
    private void over(Operation op, String why) {
        last = op; lastAt = g.state.minutes;
        op.hit.outcome = why; step(op, Hit.Step.OVER); op.note(g.state.minutes, why);
        for (long id : op.hit.crew) if (g.actor(id) instanceof Npc n && n.duty != null && n.duty.incident == op.id) n.duty = null;
        g.state.commit("CompoundHit", 0, op.id, DevCity.CITY, 0, why);
    }
}
