package dark.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import dark.City;
import dark.econ.Money;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.ai.Npc;

/** Persistent city census. Street presentation rotates existing identities at bounded intervals.
 * The roster includes authored residents, active pedestrians and residents simulated offstage.
 * A person involved in an incident keeps their body and leaves the discretionary quota. */
public final class Population {
    public enum Category { LOCAL, TOURIST, VAGRANT }

    /** Seconds between evaluations, and how many may arrive or leave in one. */
    public static final float EVALUATE_EVERY = 5;
    public static final int PER_EVALUATION = (int) dark.Data.lng("population", "perEvaluation", 3);
    /**
     * The active targets: by day, by night, and the hard ceiling.'s island-wide 30/15/50 left the DevMap's
     * streets empty; gamefixes ("the DevMap must not feel like a ghost town") sets them higher, in the data.
     */
    public static final int DAY_TARGET = (int) dark.Data.lng("population", "dayTarget", 72), NIGHT_TARGET = (int) dark.Data.lng("population", "nightTarget", 30), CEILING = (int) dark.Data.lng("population", "ceiling", 110);
    /** The initial mix at the normal target: locals, tourists, vagrants. */
    static final int[] MIX = {18, 9, 3};
    /** How near the player is too near to arrive or leave (heard, or within reach of an interaction). */
    public static final float HEARD = 30;
    /** How far an open incident's scene keeps arrivals away (an encounter's reservation). */
    static final float SCENE = 25;
    /** How long a visitor stays (game minutes): from, to. */
    static final double STAY_MIN = 90, STAY_MAX = 300;
    static final String VISITORS = "ext:visitors";

    /** A pedestrian zone: the place, the point visitors gather at, its weight and how many it holds. */
    public record Zone(String id, String name, int weight, int capacity, float x, float y, float z) {}

    /** One visitor's record (kept whether present, departed or promoted). */
    public static final class Visitor {
        public final long id, seed;
        public final Category category;
        public final String name;
        public final boolean female;
        public String zone;
        int housingSlot=-1;
        public boolean active, pinned, archived;
        /** Lives here for real, on the street or not: a job, a wage, rent and a cupboard. */
        public boolean settled;
        public double arrived, leaveAt;
        /** Came in for something at a shop the player's stood by: not to be sent home before then. */
        double here;
        public float x, y, z;
        Visitor(long id, long seed, Category category, String name, boolean female) { this.id = id; this.seed = seed; this.category = category; this.name = name; this.female = female; }
    }

    private final Rpg g;
    private final City city;
    public final Map<Long, Visitor> visitors = new LinkedHashMap<>();
    /** Why arrivals were put off, by reason (development inspection). */
    public final Map<String, Integer> deferrals = new TreeMap<>();
    public int admitted, departed, promoted;
    /** The most recent evaluation's target and allocation, for inspection. */
    public int lastTarget;
    public final Map<String, Integer> lastAllocation = new LinkedHashMap<>();
    private double nextEvaluation;
    private long identities;
    public final int capacity = (int)dark.Data.lng("population", "npcCapacity", 0);
    private static final long CENSUS_BASE = rpg.Ids.FIXED + 1_300_000;

    /**
     * a visitor's walk from who they are: tourists and vagrants have their
     * own; a local's follows their temperament - the proud and stylish carry themselves posh or with a swagger, the restless
     * roll, women often walk with a sway - and is otherwise an ordinary walk. Fixed by their identity, so it never changes.
     */
    static rpg.actor.Gait.Style walk(Visitor v, String trait) {
        return switch (v.category) {
            case TOURIST -> rpg.actor.Gait.Style.TOURIST;
            case VAGRANT -> rpg.actor.Gait.Style.VAGRANT;
            case LOCAL -> {
                int k = (int) Math.floorMod(v.seed >>> 7, 10);
                yield switch (trait) {
                    case "proud", "stylish", "smooth" -> k < 5 ? rpg.actor.Gait.Style.SWAGGER : k < 8 ? rpg.actor.Gait.Style.POSH : rpg.actor.Gait.Style.CIVILIAN;
                    case "restless", "gruff" -> k < 4 ? rpg.actor.Gait.Style.GANGSTER : rpg.actor.Gait.Style.CIVILIAN;
                    case "measured", "stern", "by-the-book" -> k < 5 ? rpg.actor.Gait.Style.POSH : rpg.actor.Gait.Style.CIVILIAN;
                    default -> v.female && k < 5 ? rpg.actor.Gait.Style.FEMININE : k == 9 ? rpg.actor.Gait.Style.SWAGGER : rpg.actor.Gait.Style.CIVILIAN;
                };
            }
        };
    }

    public int living() {
        int count = city.military.living() + city.ems.hiredLiving();
        for (long id : Residents.IDS.values()) if (g.actor(id) instanceof Npc n && n.alive) count++;
        for (Visitor v : visitors.values())
            if (!v.archived && g.actor(v.id) instanceof Npc n && n.alive) count++;
        return count;
    }

    public int vacancies() {
        return Math.max(0,capacity-living());
    }

    /** A final death frees one census slot. Recoverable patients keep theirs.
     * Keep the original actor, case links, bank accounts and body under their own ID. */
    private void replaceDeaths() {
        if(city.recovery.dead.isEmpty()) return;
        int missing=vacancies();
        if(missing==0) return;
        for(long id:city.recovery.dead) {
            if(replacements.containsKey(id) || !(g.actor(id) instanceof Npc old) || old.alive) continue;
            if(!visitors.containsKey(id) && !Residents.IDS.containsValue(id) && !city.military.enlisted(id)
                    && city.ems.staff().stream().noneMatch(n->n.id==id)) continue;
            long next=g.state.newEntityId();
            long seed=visitorSeed*31+(++identities)*0x9E3779B9L;
            double roll=g.roll(seed,5);
            Category category=roll<.6 ? Category.LOCAL : roll<.9 ? Category.TOURIST : Category.VAGRANT;
            Zone zone=zones().get(Math.floorMod(seed,zones().size()));
            Visitor newcomer=register(next,seed,category,zone);
            // Next eligible arrival in this category, through the ordinary hidden entrances.
            newcomer.arrived=-1;
            replacements.put(id,next);
            g.state.commit("ResidentArrived",next,id,DevCity.CITY,0,newcomer.name+" moved to "+zone.name());
            if(--missing==0) break;
        }
    }
    private final Map<Long,Long> replacements=new LinkedHashMap<>();
    public long replacement(long id) { return replacements.getOrDefault(id,0L); }

    /** Seed once on creation or upgrade. */
    public void initialize() {
        List<Zone> places = zones();
        if (places.isEmpty()) throw new IllegalStateException("No pedestrian zones for the census");
        int missing = capacity - city.military.size() - city.ems.hired() - Residents.IDS.size() - (int)visitors.values().stream().filter(v -> !v.archived).count();
        for (int i = 0; missing > 0; i++) {
            g.loadingStep();
            long id = CENSUS_BASE + i;
            if (visitors.containsKey(id) || g.actor(id) != null) continue;
            long seed = visitorSeed * 31 + (++identities) * 0x9E3779B9L;
            Category category = i % 10 < 6 ? Category.LOCAL : i % 10 < 9 ? Category.TOURIST : Category.VAGRANT;
            register(id,seed,category,places.get(Math.floorMod(i,places.size())));
            missing--;
        }
        settle(true);
    }

    static final int SETTLED = (int) dark.Data.lng("population", "settled", 0);
    /**
     * Howard: locals who stop being scenery. They used to have dinner nowhere and wages from nobody whenever they weren't in
     * the street. What they had in the bank already counts as brought with them, once.
     */
    private void settle(boolean bind) {
        int k = 0; for (Visitor v : visitors.values()) if (v.settled && !v.archived) k++;
        for (Visitor v : visitors.values()) {
            if (k >= SETTLED || Residents.jobs.isEmpty()) return;
            if (v.settled || v.archived || v.category != Category.LOCAL || !city.ledger.has(Money.checking(v.id))) continue;
            v.settled = true; k++;
            city.ledger.transfer(dark.econ.Wallets.HOUSEHOLDS, Money.checking(v.id), 350, "their own savings, brought into the city", city.ledger.newEvent());
            if (bind) bind(v, v.x, v.y, v.z);
        }
    }
    /** Everybody who's settled and still about. */
    public List<Npc> settled() { List<Npc> l = new ArrayList<>(); for (Visitor v : visitors.values()) if (v.settled && !v.archived && g.actor(v.id) instanceof Npc n && n.alive && n.routine != null) l.add(n); return l; }
    private Visitor register(long id,long seed,Category category,Zone zone) {
            boolean female = g.roll(seed, 1) < 0.5;
            Visitor v = new Visitor(id, seed, category, rpg.ai.Names.drawn(seed, female), female);
            v.zone = zone.id(); v.x = zone.x(); v.y = zone.y(); v.z = zone.z();
            visitors.put(id, v);
            city.money.openResident(id, v.name);
            city.ledger.external(VISITORS, "Residents' starting funds");
            long cash = switch (category) {
                case TOURIST -> 60 + (long)(g.roll(seed, 3) * 80);
                case LOCAL -> 20 + (long)(g.roll(seed, 3) * 50);
                case VAGRANT -> (long)(g.roll(seed, 3) * 6);
            };
            if (cash > 0) city.ledger.transfer(VISITORS, Money.pocket(id), cash, "starting cash", city.ledger.newEvent());
            bind(v, v.x, v.y, v.z);
            return v;
    }

    private final long visitorSeed;
    private List<Zone> zones;

    public Population(Rpg g, City city) {
        this.g = g; this.city = city;
        visitorSeed = g.scripted ? Long.getLong("city.visitorSeed", 0x50505L) :
                g.profile!=null && g.profile.populationSeed!=0 ? g.profile.populationSeed : 0x50505L;
    }

    // ------------------------------------------------------------------ the map's zones
    /** What a place's use gives it as a pedestrian zone: its weight (0: closed to visitors). */
    static int weight(DevCity.Use use) {
        return switch (use) {
            case STORE, COMMERCIAL, GUNSTORE, CLOTHING, DINER, RESTAURANT, SHOP -> 3;
            case PLAZA, PARK, POLICE, HOSPITAL -> 2;
            case APARTMENTS, HOME -> 1;
            default -> 0;
        };
    }
    /** Out on the town, as opposed to a local with a job to go to. Locals used to fill the parks on paper while sat in a fucking office. */
    private static boolean roams(Category c) { return c != Category.LOCAL || Residents.jobs.isEmpty(); }
    private static int roamers(int[] mix) { int n = 0; for (Category c : Category.values()) if (roams(c)) n += mix[c.ordinal()]; return n; }
    /** How much a place draws people now: sun fills the open ones, rain empties them. */
    int pull(Zone z) {
        var use = DevCity.place(z.id()).use;
        if (use != DevCity.Use.PLAZA && use != DevCity.Use.PARK) return z.weight();
        double h = g.state.hourOfDay();
        var sky = g.timeSystem.weather;
        if (sky.rain > 0.15f) return 1;
        return h >= 8 && h < 20 && sky.overcast < 0.65f ? z.weight() * 12 : z.weight();
    }
    public List<Zone> zones() {
        if (zones != null) return zones;
        List<Zone> l = new ArrayList<>();
        for (DevCity.Place p : DevCity.PLACES) {
            int w = weight(p.use);
            if (w == 0) continue;
            String key = p.has("gather") ? "gather" : p.has("door") ? "door" : null;
            if (key == null) continue;
            float[] at = open(p, key);
            if (at == null) continue;
            int capacity = p.use == DevCity.Use.PLAZA || p.use == DevCity.Use.PARK ? 14 : w >= 3 ? 7 : w == 2 ? 5 : 3;
            l.add(new Zone(p.id, p.name, w, capacity, at[0], at[1], at[2]));
        }
        l.sort(java.util.Comparator.comparing(Zone::id));
        return zones = l;
    }
    /** Where arrivals may come in: every place's door and gathering point that the navigation reaches. */
    List<float[]> anchors() {
        if (anchors != null) return anchors;
        List<float[]> l = new ArrayList<>();
        for (DevCity.Place p : DevCity.PLACES) for (String k : new String[]{"door", "gather"}) if (p.has(k)) {
            float[] at = open(p, k);
            if (at != null) l.add(at);
        }
        return anchors = l;
    }
    private List<float[]> anchors;
    /**
     * The point itself if a stranger can walk to it, else the pavement outside, else null. A house's door point is on the
     * wrong side of a locked door: people turned up in somebody's hall and were stuck in there till they rotted.
     */
    private float[] open(DevCity.Place p, String key) {
        float[] at = p.point(key);
        if (strangers(at)) return at;
        for (int far = 2; far <= 5; far++) for (int[] side : new int[][]{{0, 1}, {0, -1}, {1, 0}, {-1, 0}}) {
            float[] out = {at[0] + side[0] * far, at[1], at[2] + side[1] * far};
            if (!p.inside(out[0], out[2]) && strangers(out)) return out;
        }
        return null;
    }
    private boolean strangers(float[] at) {
        java.util.function.Predicate<rpg.objects.Door> unlocked = d -> !d.locked;
        if (!g.vox.navigation.validPoint(at[0], at[1], at[2], unlocked)) return false;
        for (DevCity.Place square : DevCity.PLACES) if (square.use == DevCity.Use.PLAZA && square.has("gather")) {
            float[] from = square.point("gather");
            return g.vox.navigation.route(from[0], from[1], from[2], at[0], at[1], at[2], unlocked, false, 0, null, g.time) != null;
        }
        return true;
    }

    // ------------------------------------------------------------------ targets
    /** The active target now: by the hour, no more than the zones hold, never past the ceiling. */
    public int target() {
        double h = g.state.hourOfDay();
        int base = h >= 8 && h < 20 ? DAY_TARGET : NIGHT_TARGET, room = 0;
        for (Zone z : zones()) room += z.capacity();
        return Math.min(CEILING, Math.min(base, room));
    }
    /** Shares of a total by weights, by largest remainder (ties to the earlier index). */
    static int[] apportion(int total, int[] weights) {
        int sum = 0; for (int w : weights) sum += w;
        int[] out = new int[weights.length];
        if (sum <= 0 || total <= 0) return out;
        double[] rem = new double[weights.length];
        int given = 0;
        for (int i = 0; i < weights.length; i++) { double q = (double) total * weights[i] / sum; out[i] = (int) Math.floor(q); rem[i] = q - out[i]; given += out[i]; }
        while (given < total) {
            int best = -1;
            for (int i = 0; i < weights.length; i++) if (best < 0 || rem[i] > rem[best] + 1e-9) best = i;
            out[best]++; rem[best] = -1; given++;
        }
        return out;
    }
    /** The target split between locals, tourists and vagrants. */
    public int[] mix(int target) { return apportion(target, MIX); }
    /** The target split over the zones (each no more than it holds). */
    Map<String, Integer> allocation(int target) {
        List<Zone> zs = zones();
        int[] w = new int[zs.size()];
        for (int i = 0; i < w.length; i++) w[i] = pull(zs.get(i));
        int[] a = apportion(target, w);
        Map<String, Integer> m = new LinkedHashMap<>();
        int spill = 0;
        for (int i = 0; i < a.length; i++) { int n = Math.min(a[i], zs.get(i).capacity()); spill += a[i] - n; m.put(zs.get(i).id(), n); }
        // what a full zone could not hold goes to the next with room (in zone order)
        for (int i = 0; i < a.length && spill > 0; i++) { Zone z = zs.get(i); int free = z.capacity() - m.get(z.id()); int k = Math.min(free, spill); m.merge(z.id(), k, Integer::sum); spill -= k; }
        return m;
    }

    // ------------------------------------------------------------------ the evaluation
    public void update(float dt) {
        if (g.time < nextEvaluation) return;
        nextEvaluation = g.time + EVALUATE_EVERY;
        replaceDeaths();
        evaluate();
    }

    /** One evaluation: pins, then at most two departures or arrivals. */
    public void evaluate() {
        for (Visitor v : visitors.values()) if (v.active && g.actor(v.id) instanceof Npc n) {
            boolean required = involved(n);
            if (required && !v.pinned) pin(v,n);
            // Keep their record forever. Their physical presence is only required while a scene is live.
            if (v.pinned && !required && !seen(n.x,n.y,n.z)) v.pinned=false;
        }
        int target = lastTarget = Math.max(0, target() - city.trade.passes());   // a soldier in town is somebody on the street too
        int[] mix = mix(target);
        Map<String, Integer> alloc = allocation(roamers(mix));
        lastAllocation.clear(); lastAllocation.putAll(alloc);
        int[] have = new int[Category.values().length];
        Map<String, Integer> inZone = new LinkedHashMap<>();
        List<Visitor> present = new ArrayList<>();
        for (Visitor v : visitors.values()) if (v.active && !v.pinned) { present.add(v); have[v.category.ordinal()]++; if (roams(v.category)) inZone.merge(v.zone, 1, Integer::sum); }
        int moves = 0;
        // departures: those over the target, or whose stay is over, when out of sight
        int over = present.size() - target;
        double now = g.state.minutes;
        for (Visitor v : present) {
            if (moves >= PER_EVALUATION) break;
            boolean due = now >= v.here && (over > 0 || now >= v.leaveAt || have[v.category.ordinal()] > mix[v.category.ordinal()]);
            if (!due || !(g.actor(v.id) instanceof Npc n)) continue;
            if (seen(n.x, n.y, n.z)) { defer("departure in view"); continue; }
            leave(v, n);
            have[v.category.ordinal()]--; if (roams(v.category)) inZone.merge(v.zone, -1, Integer::sum); over--; moves++;
        }
        // arrivals: the category most short of its share, into the zone most short of its own
        while (moves < PER_EVALUATION && present.size() - departedThisRound(present) < target) {
            int cat = -1;
            for (int i = 0; i < mix.length; i++) if (have[i] < mix[i] && (cat < 0 || mix[i] - have[i] > mix[cat] - have[cat])) cat = i;
            if (cat < 0) break;
            boolean out = roams(Category.values()[cat]);
            Zone zone = out ? null : zones().get((int) Math.floorMod(admitted, (long) zones().size())); int short_ = 0;
            if (out) for (Zone z : zones()) { int s = alloc.getOrDefault(z.id(), 0) - inZone.getOrDefault(z.id(), 0); if (s > short_) { short_ = s; zone = z; } }
            if (zone == null) { defer("no zone with room"); break; }
            float[] at = anchorFor(zone);
            if (at == null) { defer("no hidden anchor"); break; }
            if (!arrive(Category.values()[cat], zone, at)) { defer("no eligible resident"); break; }
            have[cat]++; if (out) inZone.merge(zone.id(), 1, Integer::sum); moves++;
            present.add(null);
        }
    }
    private static int departedThisRound(List<Visitor> present) { int n = 0; for (Visitor v : present) if (v != null && !v.active) n++; return n; }
    private void defer(String why) { deferrals.merge(why, 1, Integer::sum); }

    /** The anchor nearest a zone that nobody sees or hears and no open incident has reserved; null if there is none. */
    float[] anchorFor(Zone zone) {
        float[] best = null; double bestD = Double.MAX_VALUE;
        for (float[] a : anchors()) {
            if (seen(a[0], a[1], a[2]) || reserved(a[0], a[2])) continue;
            double d = Math.hypot(a[0] - zone.x(), a[2] - zone.z());
            if (d < bestD) { bestD = d; best = a; }
        }
        return best;
    }
    /** Whether a point is within an open incident's scene. */
    boolean reserved(float x, float z) {
        for(var p:city.enforcement.perimeters) if(p.active() && !p.type.equals("RESIDUAL")
                && Math.hypot(p.x-x,p.z-z)<Math.max(SCENE,p.r)) return true;
        return false;
    }
    /** Whether the player would see or hear something there: too near, or in front of the camera with a clear line to it. */
    public boolean seen(float x, float y, float z) {
        var p = g.player;
        float dx = x - p.x, dz = z - p.z;
        double d = Math.hypot(dx, dz);
        if (d < HEARD) return true;
        if (d > 180) return false;
        float yaw = g.controller == null ? p.yaw : g.controller.camYaw;
        double fx = -Math.sin(yaw), fz = -Math.cos(yaw);
        if ((dx * fx + dz * fz) / d < Math.cos(Math.toRadians(70))) return false;
        return g.vox.sight(p.x, p.eyeY(), p.z, x, y + 1.6f, z) || g.vox.sight(p.x, p.eyeY(), p.z, x, y + 0.4f, z);
    }

    /** Whether a visitor has become part of something ('s pinning conditions). */
    boolean involved(Npc n) { return involvement(n) != null; }
    /** Why a visitor is part of something (null: nothing holds them), for the pin and the checks' diagnostics. */
    public String involvement(Npc n) {
        if (!n.alive) return "dead";
        if (city.recovery.isDowned(n)) return "downed";
        if (g.law.inCustody(n)) return "custody";
        if (n.duty!=null) return "duty " + n.duty.kind;
        if (n.hunt!=null) return "hunt";
        if (n.fightTarget!=0) return "fight";
        if (n.companionOf!=0) return "companion";
        if (n==city.klasp.locked) return "locked";
        if (n.ragdoll!=0) return "ragdoll";
        if (g.interact.of(n)!=null) return "interaction";
        if (n.cs.lastAttacker!=0 && g.time-n.cs.lastHurt<30) return "hurt";
        if (city.tasks.active!=null && city.tasks.active.target==n.id) return "task";
        // (dealings, not hearsay: a visitor who has only heard of the player's crimes still goes home)
        if (city.relations.dealtWith(n.id, city.me) && (city.relations.of(n.id, city.me) != 0 || city.relations.of(city.me, n.id) != 0)) return "relation";
        // a detective wants a word: nobody evaporates off the pavement before they've had it
        for (var hc : g.law.homicide.cases) if (hc.open() && hc.toAsk.contains(n.id)) return "wanted for questions";
        String tag = ":" + n.id;
        for (var in : city.enforcement.incidents.values()) {
            if (in.pursuit==dark.law.Enforcement.Pursuit.RESOLVED) continue;
            // whoever actually did it stays in the world for a day. strolling 50 m and blinking out of existence is no way to get away with murder
            if (in.kind.equals("MURDER") && in.truth()==n.id && g.state.minutes-in.minutes<=1440) return "killer";
            if (in.pursuit==dark.law.Enforcement.Pursuit.DORMANT) continue;
            // stood by a killing with somebody's blood down their front: they don't get to vanish
            if (in.kind.equals("MURDER") && g.state.minutes-in.minutes<=90 && Math.hypot(n.x-in.x, n.z-in.z)<rpg.law.Homicide.CANVASS_RADIUS && rpg.law.Homicide.stained(n)) return "bloodstained";
            var link=in.links.get(n.id);
            if (link!=null && !link.cleared) return "suspect";
            if (g.state.minutes-in.minutes>90 || in.tasks.stream().allMatch(t->t.done())) continue;
            if (in.victim==n.id) return "victim";
            for (var r : in.reports) if (r.suspect == n.id || r.source.endsWith(tag)) return "report";
        }
        return null;
    }
    void pin(Visitor v, Npc n) {
        v.pinned = true; promoted++;
        g.state.commit("VisitorPromoted", 0, n.id, DevCity.CITY, 0, n.name + " stays on as a resident (" + v.category.name().toLowerCase() + ")");
    }

    // ------------------------------------------------------------------ coming and going
    boolean arrive(Category cat, Zone zone, float[] at) { return admit(cat, zone, at) != null; }
    private Visitor admit(Category cat, Zone zone, float[] at) {
        Visitor v = null;
        for (Visitor candidate : visitors.values()) {
            if (candidate.active || candidate.pinned || candidate.archived || candidate.category != cat) continue;
            if (!(g.actor(candidate.id) instanceof Npc n) || !n.alive || n.loaded || g.law.inCustody(n)) continue;
            if (v == null || candidate.arrived < v.arrived) v = candidate;
        }
        if (v == null) return null;
        boolean today = Math.floor(v.arrived / 1440) == Math.floor(g.state.minutes / 1440);
        v.zone = zone.id(); v.active = true; v.arrived = g.state.minutes;
        v.leaveAt = v.arrived + STAY_MIN + (STAY_MAX - STAY_MIN) * g.roll(v.seed, 2);
        bind(v, at[0], at[1], at[2]);
        if (!today && !v.settled) spending(v);
        admitted++;
        return v;
    }
    /** Nobody comes to town with empty pockets, bar the vagrants. Once a day, up to what they'd usually carry. */
    private void spending(Visitor v) {
        long short_ = city.wallets.usual((Npc) g.actor(v.id)) - city.money.pocketOf(v.id); if (short_ <= 0) return;
        city.ledger.external(VISITORS, "Residents' starting funds");
        city.ledger.transfer(VISITORS, Money.pocket(v.id), short_, v.category == Category.LOCAL ? "paid at a job out of town" : "a visitor's own cash", city.ledger.newEvent());
    }
    /**
     * Howard: a settled local who's off the street wants something from a shop the player can see into. They turn up in
     * person, by the same back ways as everybody else, and walk in. False if they can't: no room, or nowhere to come from.
     */
    boolean callIn(Npc n, float[] till) {
        Visitor v = visitors.get(n.id); if (v == null || !v.settled || v.active || v.pinned || n.loaded || !n.alive || g.law.inCustody(n)) return cant(v == null ? "not one of the locals who come and go" : !v.settled ? "only visiting" : v.active ? "already out" : v.pinned ? "held where they are" : n.loaded ? "on the map" : "dead or locked up");
        int out = 0; for (Visitor o : visitors.values()) if (o.active) out++;
        if (out >= CEILING) return cant("town full");
        Zone near = null; for (Zone z : zones()) if (near == null || Math.hypot(z.x() - till[0], z.z() - till[2]) < Math.hypot(near.x() - till[0], near.z() - till[2])) near = z;
        float[] at = near == null ? null : anchorFor(near); if (at == null) return cant("nowhere to come from");
        v.zone = near.id(); v.active = true; v.arrived = g.state.minutes; v.here = v.arrived + 90; v.leaveAt = v.arrived + STAY_MIN + (STAY_MAX - STAY_MIN) * g.roll(v.seed, 2);
        bind(v, at[0], at[1], at[2]); admitted++; calledIn++;
        return true;
    }
    public int calledIn;
    /** Alex: why somebody who wanted to walk into a shop in front of the player never turned up. For the checks. */
    public final Map<String, Integer> cant = new java.util.TreeMap<>();
    private boolean cant(String why) { cant.merge(why, 1, Integer::sum); return false; }
    /** Time's being skipped: everybody whose stay is up goes, and the next lot come in. Same rules, no waiting about. */
    void turnOver() {
        for (int k = 0; k < 40; k++) { int was = admitted + departed; evaluate(); if (admitted + departed == was) return; }
    }
    Npc bind(Visitor v, float x, float y, float z) {
        Npc.Role role = v.category == Category.VAGRANT ? Npc.Role.VAGRANT : Npc.Role.CITIZEN;
        String title = switch (v.category) { case LOCAL -> "Local"; case TOURIST -> "Tourist"; case VAGRANT -> "Vagrant"; };
        boolean fresh = !(g.actor(v.id) instanceof Npc);
        Npc n = fresh ? g.ai.addPerson(v.id, v.name, role, title, x, z, v.seed) : (Npc)g.actor(v.id);
        if (fresh) n.loaded = false;
        if (!n.loaded) { n.x = x; n.z = z; n.y = y; }
        n.offstage = !v.active;
        if (n.look.female != v.female) { n.look = rpg.actor.Appearance.of(rpg.ai.AiSystem.group(role), v.seed, v.female); n.fitBody(); }
        Zone zone = null; for (Zone zz : zones()) if (zz.id().equals(v.zone)) zone = zz;
        String[] traits = {"cheerful", "talkative", "calm", "quiet", "nosy", "easygoing", "wary", "restless", "practical", "nervous"};
        boolean local=v.category==Category.LOCAL && !Residents.jobs.isEmpty();
        if(local && v.housingSlot<0) {
            var used=new java.util.BitSet();
            for(Visitor other:visitors.values()) if(!other.archived && other.housingSlot>=0) used.set(other.housingSlot);
            v.housingSlot=used.nextClearBit(Residents.IDS.size());
        }
        Routine r;
        if(local) {
            var job=Residents.jobs.get(Math.floorMod(v.seed,Residents.jobs.size()));
            boolean shop=job.place().use==DevCity.Use.SHOP;
            r=new Routine("visitor:"+v.id,shop?"Shop assistant":"Office worker",
                    shop?Routine.Schedule.SHOP:Routine.Schedule.OFFICE,job.place().id,job.point(),null,
                    traits[Math.floorMod(v.seed,traits.length)],"");
            Residents.house(n,r,v.housingSlot);
        } else r = new Routine("visitor:" + v.id, title, Routine.Schedule.IDLE, v.zone, zone == null ? "door" : DevCity.place(v.zone).has("gather") ? "gather" : "door", null, traits[(int) Math.floorMod(v.seed, traits.length)], "");
        r.visitor = v.settled ? null : v.category.name(); if (v.settled) r.alone = false;
        if(local) {
            float[] post=DevCity.place(r.postPlace).point(r.postPoint);
            r.postX=post[0]; r.postY=post[1]; r.postZ=post[2];
        } else if (zone != null) { r.postX = zone.x(); r.postY = zone.y(); r.postZ = zone.z(); }
        else { r.postX = x; r.postY = y; r.postZ = z; }
        n.postX = r.postX; n.postY = r.postY; n.postZ = r.postZ; n.dutyX = r.postX; n.dutyZ = r.postZ;
        n.spawnX = x; n.spawnZ = z;
        n.homeJurisdiction = DevCity.CITY;
        if (fresh && ("restless".equals(r.trait) || "nervous".equals(r.trait)))
            g.give(n,dark.item.CityItems.PACKS.get(Math.floorMod(v.seed,3)),1);
        n.routine = r;
        n.gaitStyle = walk(v, r.trait);
        if (fresh) {
            n.hunger = (float)(g.roll(v.seed, 4) * 0.3);
            n.meetGear(); n.restore();
            dress(n, v);
        }
        if (v.active && !n.loaded && n.alive) g.ai.spawnBody(n);
        if (!v.active && !v.settled) n.routine = null;
        return n;
    }
    private void dress(Npc n, Visitor v) {
        String[] tops = v.category == Category.VAGRANT ? new String[]{"hoodie_grey", "hoodie_black"} : v.category == Category.TOURIST ? new String[]{"tee_white", "polo_green", "tee_red", "shirt_blue"} : new String[]{"tee_white", "shirt_blue", "hoodie_grey", "polo_green", "jacket_leather"};
        String[] legs = v.category == Category.VAGRANT ? new String[]{"joggers_grey", "jeans_black"} : v.category == Category.TOURIST ? new String[]{"shorts_navy", "chinos_tan"} : new String[]{"jeans_blue", "chinos_tan", "jeans_black"};
        String[] shoes = {"sneakers_white", "boots_brown", "loafers_black", "sneakers_red"};
        Map<String, String> on = new LinkedHashMap<>();
        on.put("top", tops[(int) Math.floorMod(v.seed, tops.length)]);
        on.put("legs", legs[(int) Math.floorMod(v.seed >> 3, legs.length)]);
        on.put("shoes", shoes[(int) Math.floorMod(v.seed >> 5, shoes.length)]);
        on.values().removeIf(s -> !city.wardrobe.shop.containsKey(s));
        city.wardrobe.dress(n, on);
        n.fitBody();
    }
    /**
     * A visitor's next stop (running an errand, moving on): another zone, preferring the one furthest short of its share,
     * so the walk there puts them on the streets between. Their record and routine follow; the allocation stays honest.
     * False when there is nowhere else to go.
     */
    public boolean moveOn(Npc n) {
        Visitor v = visitors.get(n.id);
        Routine r = n.routine;
        if (v == null || r == null || !v.active || v.pinned) return false;
        Map<String, Integer> inZone = new LinkedHashMap<>();
        for (Visitor o : visitors.values()) if (o.active && !o.pinned && roams(o.category)) inZone.merge(o.zone, 1, Integer::sum);
        Zone best = null; double bestScore = -1e9;
        long salt = (long) (g.time / 30);
        for (Zone z : zones()) {
            if (z.id().equals(v.zone)) continue;
            int room = z.capacity() - inZone.getOrDefault(z.id(), 0);
            if (room <= 0) continue;
            double near = Math.hypot(z.x() - n.x, z.z() - n.z);
            // short of its share first, then not too far (an errand, not a trek), a little of their own whim
            double score = lastAllocation.getOrDefault(z.id(), 0) - inZone.getOrDefault(z.id(), 0) + room * 0.3 - near / 120 + g.roll(n.id ^ salt, z.id().hashCode()) * 1.5;
            if (score > bestScore) { bestScore = score; best = z; }
        }
        if (best == null) return false;
        v.zone = best.id();
        r.postPlace = best.id();
        r.postPoint = DevCity.place(best.id()).has("gather") ? "gather" : "door";
        r.postX = best.x(); r.postY = best.y(); r.postZ = best.z();
        n.postX = r.postX; n.postY = r.postY; n.postZ = r.postZ; n.dutyX = r.postX; n.dutyZ = r.postZ;
        r.zoneSince = 0; r.beat = ""; r.beatUntil = -1;
        moved++;
        return true;
    }
    public int moved;

    /** End a street appearance without removing the person, their equipment or their accounts. */
    void leave(Visitor v, Npc n) {
        v.x = n.x; v.y = n.y; v.z = n.z;
        g.ai.unload(n);
        n.offstage = true; if (!v.settled) n.routine = null;
        v.active = false; departed++;
    }

    /**
     * The streets filled for this hour in one go, for a load: whoever was out has gone home, and the next in line are
     * already about their business. Anybody held where they are (or dead there) stays put.
     */
    public void repopulate(Whereabouts where) {
        for (Visitor v : visitors.values()) {
            if (!(g.actor(v.id) instanceof Npc n)) continue;
            v.pinned = v.active && (!n.alive || city.hold(n) != null);
            if (!v.active || v.pinned) continue;
            g.ai.unload(n); n.offstage = true; if (!v.settled) n.routine = null; v.active = false;
        }
        int target = lastTarget = target();
        int[] mix = mix(target);
        Map<String, Integer> alloc = allocation(roamers(mix));
        lastAllocation.clear(); lastAllocation.putAll(alloc);
        List<Zone> places = new ArrayList<>();
        for (Zone z : zones()) for (int i = alloc.getOrDefault(z.id(), 0); i > 0; i--) places.add(z);
        java.util.Collections.shuffle(places, new java.util.Random(visitorSeed ^ (long) g.state.minutes));
        int next = 0, local = 0;
        for (Category cat : Category.values()) for (int i = mix[cat.ordinal()]; i > 0 && (!roams(cat) || next < places.size()); i--) {
            Zone z = roams(cat) ? places.get(next++) : zones().get(local++ % zones().size());
            Visitor v = admit(cat, z, new float[]{z.x(), z.y(), z.z()});
            if (v == null) break;
            // part-way through their stay, or they'd all fuck off home together
            v.leaveAt = g.state.minutes + (v.leaveAt - g.state.minutes) * (0.15 + 0.85 * g.roll(v.seed, (long) g.state.minutes));
            where.place((Npc) g.actor(v.id));
        }
        nextEvaluation = g.time + EVALUATE_EVERY;
    }

    /** How many ambient visitors are present (not promoted), by category. */
    public int[] present() {
        int[] c = new int[Category.values().length];
        for (Visitor v : visitors.values()) if (v.active && !v.pinned) c[v.category.ordinal()]++;
        return c;
    }
    /** The development readout (console): counts, target and deferrals. */
    public String report() {
        int[] c = present();
        return String.format("Population: %d/%d NPCs, %d unavailable, %d pinned, %d/%d ambient (locals %d, tourists %d, vagrants %d); admitted %d, departed %d, promoted %d; deferred %s",
                living(), capacity, vacancies(), visitors.values().stream().filter(v->v.pinned).count(), c[0] + c[1] + c[2], target(), c[0], c[1], c[2], admitted, departed, promoted, deferrals);
    }

    // ------------------------------------------------------------------ persistence
    /** Who left to make room, and who didn't get taken on because nobody could (for the checks). */
    public final List<Long> movedAway = new ArrayList<>(); public final List<String> notTakenOn = new ArrayList<>();
    /** The books everybody's in. Being in one of these says nothing about anybody. */
    private static final java.util.Set<String> BOOKS = java.util.Set.of("population", "ledger", "money", "trade", "households", "wallets", "wardrobe", "people", "state", "objects", "npcs");
    private static void mentioned(Object o, java.util.Set<Long> out) {
        // everybody's got a card with the roles, and most of them are blank
        if (o instanceof Map<?, ?> m) { if (m.containsKey("who") && m.get("records") instanceof List<?> r && r.isEmpty() && m.get("approval") instanceof Map<?, ?> a && a.isEmpty()) return; for (var e : m.entrySet()) if (!BOOKS.contains(String.valueOf(e.getKey()))) { mentioned(e.getKey(), out); mentioned(e.getValue(), out); } }
        else if (o instanceof java.util.Collection<?> c) { for (Object x : c) mentioned(x, out); }
        else if (o instanceof Number n) out.add(n.longValue());
        else if (o instanceof String s) { var f = DIGITS.matcher(s); while (f.find()) out.add(Long.parseLong(f.group())); }
    }
    private static final java.util.regex.Pattern DIGITS = java.util.regex.Pattern.compile("\\d{5,18}");
    /** Nobody the player's ever had to do with, and nobody anybody's written down for any other reason. */
    boolean stranger(Npc n, java.util.Set<Long> said) {
        if (!n.alive || n.loaded || n.knowsPlayer || n.talkedDay >= 0 || said.contains(n.id) || involved(n) || g.rememberedNames.containsKey(n.id)) return false;
        if (city.relations.dealtWith(n.id, city.me) || city.relations.of(n.id, city.me) != 0 || city.relations.of(city.me, n.id) != 0) return false;
        for (var m : n.memories) if (m.subject == city.me || m.victim == city.me) return false;
        for (var c : city.money.claims) if (c.resident == n.id) return false;
        String theirs = "res:" + n.id + ":", ours = "res:" + city.me + ":";
        for (var e : city.ledger.log()) if (e.from().startsWith(theirs) && e.to().startsWith(ours) || e.from().startsWith(ours) && e.to().startsWith(theirs)) return false;
        return true;
    }
    /**
     * Howard: an old save's full up, and since then the shops have taken people on. For each of them a tourist nobody knows goes
     * home, then somebody who sleeps rough moves on. Never anybody who lives here. Not your mate, not anybody who owes you, not anybody in a file. No strangers left, no new clerk: that's fairer.
     */
    public void makeRoom(Map<String, Object> root) {
        movedAway.clear(); notTakenOn.clear();
        int over = Residents.IDS.size() + city.military.size() + city.ems.hired() + (int) visitors.values().stream().filter(v -> !v.archived).count() - replacements.size() - capacity;
        if (over <= 0) return;
        var said = new java.util.HashSet<Long>(); mentioned(root, said);
        // anything that ever happened between them and the player, too
        if (root.get("state") instanceof Map<?, ?> st && st.get("log") instanceof List<?> log) for (Object o : log) if (o instanceof Map<?, ?> e && e.get("actor") instanceof Number a && e.get("subject") instanceof Number b)
            if (a.longValue() == city.me) said.add(b.longValue()); else if (b.longValue() == city.me) said.add(a.longValue());
        for (Category from : new Category[]{Category.TOURIST, Category.VAGRANT}) for (Visitor v : new ArrayList<>(visitors.values()).reversed()) {
            if (over <= 0) break;
            if (v.archived || v.active || v.pinned || v.category != from || replacements.containsKey(v.id) || replacements.containsValue(v.id) || !(g.actor(v.id) instanceof Npc n) || !stranger(n, said)) continue;
            v.archived = true; movedAway.add(v.id); over--; gone(n);
        }
        for (String key : new ArrayList<>(Residents.IDS.keySet()).reversed()) {
            if (over-- <= 0) break;
            notTakenOn.add(key); if (!(g.actor(Residents.IDS.remove(key)) instanceof Npc n)) continue;
            if (n.loaded) g.ai.unload(n); n.offstage = true; waiting.put(n.id, n.routine); n.routine = null;
        }
    }
    /** The whole roster, and the ones a full town had no room for: they get another go at the next load. */
    private Map<String, Long> everybody; private final Map<Long, Routine> waiting = new LinkedHashMap<>();
    private void rollCall() {
        if (everybody == null) everybody = new LinkedHashMap<>(Residents.IDS);
        else { Residents.IDS.clear(); Residents.IDS.putAll(everybody); }
        waiting.forEach((id, r) -> { if (g.actor(id) instanceof Npc n) { n.routine = r; n.offstage = false; } }); waiting.clear();
    }
    /** Off the island, savings and all. */
    private void gone(Npc n) {
        city.ledger.external(VISITORS, "Residents' starting funds");
        for (String a : new String[]{Money.pocket(n.id), Money.checking(n.id)}) if (city.ledger.has(a) && city.ledger.balance(a) > 0) city.ledger.transfer(a, VISITORS, city.ledger.balance(a), "moved away", city.ledger.newEvent());
        city.wardrobe.people.remove(n.id); g.ai.discard(n);
    }

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> l = new ArrayList<>();
        for (Visitor v : visitors.values()) {
            if (v.active && g.actor(v.id) instanceof Npc n) { v.x = n.x; v.y = n.y; v.z = n.z; }
            // only somebody held there is still on the street after a load: who else is out is the hour's business
            boolean stays = v.active && g.actor(v.id) instanceof Npc n && (!n.alive || city.hold(n) != null);
            l.add(List.of(v.id, v.seed, v.category.name(), v.name, v.female, v.zone, stays, stays, v.archived, v.arrived, v.leaveAt, v.x, v.y, v.z, v.housingSlot, v.settled));
        }
        m.put("census", 2);
        m.put("replacements",replacements.entrySet().stream().map(e->List.of(e.getKey(),e.getValue())).toList());
        m.put("visitors", l);
        m.put("counts", List.of(admitted, departed, promoted, identities));
        return m;
    }
    private Visitor readVisitor(List<?> e) {
        Visitor v = new Visitor(((Number) e.get(0)).longValue(), ((Number) e.get(1)).longValue(), Category.valueOf(String.valueOf(e.get(2))), String.valueOf(e.get(3)), Boolean.TRUE.equals(e.get(4)));
        v.zone = String.valueOf(e.get(5)); v.active = Boolean.TRUE.equals(e.get(6)); v.pinned = Boolean.TRUE.equals(e.get(7)); v.archived = Boolean.TRUE.equals(e.get(8));
        v.arrived = ((Number) e.get(9)).doubleValue(); v.leaveAt = ((Number) e.get(10)).doubleValue();
        if(e.size()>14) v.housingSlot=((Number)e.get(14)).intValue();
        v.settled = e.size() > 15 && Boolean.TRUE.equals(e.get(15));
        v.x = ((Number) e.get(11)).floatValue(); v.y = ((Number) e.get(12)).floatValue(); v.z = ((Number) e.get(13)).floatValue();
        return v;
    }

    /** Older saves allocated pedestrian IDs dynamically. Create their shells before actor and wardrobe restoration. */
    public void prepareLoad(Map<String,Object> section) {
        rollCall();
        if (!(section.get("visitors") instanceof List<?> records)) return;
        for (Object row : records) {
            Visitor v=readVisitor((List<?>)row);
            if (v.archived || g.actor(v.id)!=null) continue;
            Npc n=g.ai.addPerson(v.id,v.name,v.category==Category.VAGRANT ? Npc.Role.VAGRANT : Npc.Role.CITIZEN,
                    switch(v.category) { case LOCAL -> "Local"; case TOURIST -> "Tourist"; case VAGRANT -> "Vagrant"; },v.x,v.z,v.seed);
            n.loaded=false;
            n.meetGear();
            n.restore();
            dress(n,v);
        }
    }

    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        replacements.clear();
        if(m.get("replacements") instanceof List<?> rows) for(Object row:rows) {
            var pair=(List<?>)row;
            replacements.put(((Number)pair.get(0)).longValue(),((Number)pair.get(1)).longValue());
        }
        var previous = new java.util.HashSet<>(visitors.keySet());
        visitors.clear();
        for (Object o : (List<Object>) m.getOrDefault("visitors", List.of())) {
            List<Object> e = (List<Object>) o;
            Visitor v = readVisitor(e);
            visitors.put(v.id, v);
            // a bed that's gone to somebody taken on since that save was made. they get another
            if (v.housingSlot >= 0 && v.housingSlot < Residents.IDS.size()) v.housingSlot = -1;
        }
        settle(false);
        for (Visitor v : visitors.values()) {
            if (!v.archived) {
                previous.remove(v.id);
                if (!v.active && g.actor(v.id) instanceof Npc n && n.loaded) g.ai.unload(n);
                bind(v, v.x, v.y, v.z);
            }
        }
        List<Object> c = (List<Object>) m.getOrDefault("counts", List.of(0, 0, 0, 0));
        admitted = ((Number) c.get(0)).intValue(); departed = ((Number) c.get(1)).intValue(); promoted = ((Number) c.get(2)).intValue(); identities = ((Number) c.get(3)).longValue();
        for (long id : previous) if (g.actor(id) instanceof Npc n) {
            city.wardrobe.people.remove(id);
            g.ai.discard(n);
        }
        if (!m.containsKey("census")) initialize();
        nextEvaluation = 0;
    }
}
