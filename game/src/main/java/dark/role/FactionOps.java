package dark.role;

import dark.City;
import dark.Data;
import dark.law.Enforcement;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * Hoodie: what the crews get up to on their own time. All four of them, whether anybody's watching or not.
 * <p>One move an hour each: a fight over a district, somebody new to replace one they lost, or supplies. Who holds a
 * district is a fact ({@link Control}), how much a crew counts there is a number from 0 to 100 ({@link #influence}). The
 * number never hands over a district by itself, it only says who's got any business asking for one: their own streets
 * first, then next door to something they already hold. Whoever got the worst of it last time remembers for a week.
 * <p>Near the player it's fought for real, further off it's the same odds and nobody dies. A leader and two people always
 * stay out of it, one fight a day in the whole city, and money that's promised stays where it is. Holding a district
 * decides what dealers charge and where the police look twice. It's never anybody's house.
 * <p>It used to be the Family against three guys with no name. Four crews in this town and one of them had plans.
 */
public final class FactionOps {
    public record Op(double minutes, String faction, String kind, String detail, String outcome) {}
    /** One district's local control: who holds it, since when, and the last time it was contested. */
    public static final class Control { public String holder; public double since, contested = -1e9; Control(String holder) { this.holder = holder; } }

    public static final double CONTROL_COOLDOWN = 3 * 1440, LIVE_LIMIT = 90;
    /** Days between one turf fight and the next. */
    public static final int SKIRMISH_DAYS = 3;
    public static final int MAX_MEMBERS = 12, CREW = 3, SKIRMISHES_PER_DAY = 1;
    /** A treasury below this is not spent on supplies (wages and promised money come first). */
    public static final long RESERVE = 500, SUPPLY = 120;
    /** How much dearer a dealer is in a district held by the other side (and no cheaper in their own). */
    public static final double CONTESTED_PREMIUM = 1.08;

    private final Rpg g;
    private final City city;
    public final Control[] control = new Control[Enforcement.DISTRICTS.length];
    public final List<Op> log = new ArrayList<>();
    private long lastHour = Long.MIN_VALUE;
    /** World day of the last autonomous death, and of each faction's last skirmish. */
    public double deathDay = -1, skirmishDay = -1;
    /** How much each crew counts in each district, and when it last did anything there. "independent" is everybody without one. */
    public final Map<String, float[]> influence = new LinkedHashMap<>(); private final Map<String, double[]> seen = new LinkedHashMap<>();
    /** The last fight each one picked (world day), who's sour at who and since when ("a>b"), who joined later, how many each had to begin with. */
    private final Map<String, Double> wars = new LinkedHashMap<>(), sour = new LinkedHashMap<>(); private final Set<Long> joined = new HashSet<>(); private final Map<String, Integer> had = new LinkedHashMap<>();
    private double turfSeen = -1, helpedDay = -1; private boolean[][] nextTo;
    public static final String NOBODYS = "independent";
    /** Points: holding a place, being around at all, a job that worked or didn't, the police shutting you down. Days until people forget you, days a grudge lasts. */
    static final float HELD = 60, AROUND = 20, STEP = 5, SHUT = 10, ENOUGH = 15; static final int FADE = 7, SORE = 7;
    public long recruits, refusals, supplies, skirmishes, controlChanges, deferred;
    /** A skirmish being fought where the player can see it (null when none). */
    public Live live;
    public static final class Live { boolean met; double metAt; float x, z; final Set<Long> ran = new HashSet<>(); public final int district; public final String org, rival; public final boolean owed; public final List<Long> crew, opponents; public final double started; public final Map<Long, Boolean> wasAlive = new LinkedHashMap<>();
        Live(String org, String rival, boolean owed, int district, List<Long> crew, List<Long> opponents, double started) { this.org = org; this.rival = rival; this.owed = owed; this.district = district; this.crew = crew; this.opponents = opponents; this.started = started; } }

    public FactionOps(Rpg g, City city) {
        this.g = g; this.city = city;
        var m = Data.obj("control");
        for (int i = 0; i < control.length; i++) control[i] = new Control(Data.str(m, Enforcement.DISTRICTS[i], "independent"));
    }

    // ------------------------------------------------------------------ effects of control
    /** The dealer's quote factor in their district: dearer when the other side holds it. */
    public double quoteModifier(String dealerFaction, int district) {
        if (district < 0 || district >= control.length) return 1;
        var o = dealerFaction == null ? null : city.roles.orgs.get(dealerFaction); String side = o != null && o.template.syndicate() ? o.id : NOBODYS;
        return side.equals(control[district].holder) ? 1 : CONTESTED_PREMIUM;
    }
    /** Whether the police lean on a district (patrol preference): where control changed hands lately. */
    public boolean hot(int district) { return district >= 0 && district < control.length && g.state.minutes - control[district].contested < 1440; }

    // ------------------------------------------------------------------ the hour
    public void update() {
        if (live != null) { liveStep(); return; }
        long hour = (long) Math.floor(g.state.minutes / 60);
        if (hour == lastHour) return;
        boolean first = lastHour == Long.MIN_VALUE; lastHour = hour;
        if (first) return;   // give the town an hour before anybody kicks off
        begin(); fade(); turf();
        // (story-protected residents may take part: nothing here kills offscreen, and a live fight's downed go to Recovery)
        List<Roles.Org> all = new ArrayList<>(crews()); java.util.Collections.rotate(all, (int) Math.floorMod(hour, 4L));   // they don't take turns in the order somebody typed them
        for (Roles.Org o : all) if (o.treasury != null && city.ledger.has(o.treasury) && !city.contracts.moved(o.id) && city.turf.moves.stream().noneMatch(m -> m.org.equals(o.id)) && !skirmish(o) && !recruit(o)) supply(o);
        union();
    }

    // ------------------------------------------------------------------ who counts where
    private List<Roles.Org> crews() { List<Roles.Org> l = new ArrayList<>(); for (var o : city.roles.orgs.values()) if (o.template.syndicate()) l.add(o); return l; }
    private static int where(Npc n) { return n.routine == null ? -1 : Enforcement.district(n.routine.postX, n.routine.postZ); }
    private int around(String org, int d) {
        int k = 0; if (org.equals(NOBODYS)) { for (Npc n : g.npcs) if (n.alive && where(n) == d && city.roles.role(n.id) == Roles.Role.INDEPENDENT_CRIMINAL) k++; return k; }
        var o = city.roles.orgs.get(org); if (o != null) for (long id : o.members) if (g.actor(id) instanceof Npc n && n.alive && where(n) == d) k++; return k;
    }
    private void begin() {
        for (var o : crews()) had.putIfAbsent(o.id, o.members.size()); if (!influence.isEmpty()) return;
        List<String> who = new ArrayList<>(List.of(NOBODYS)); for (var o : crews()) who.add(o.id);
        for (String w : who) {
            float[] a = new float[control.length]; double[] at = new double[control.length]; java.util.Arrays.fill(at, g.state.minutes);
            for (int d = 0; d < a.length; d++) { int k = around(w, d); a[d] = control[d].holder.equals(w) ? HELD : k == 0 ? 0 : Math.min(HELD - 10, AROUND + STEP * k); } influence.put(w, a); seen.put(w, at);
        }
    }
    /** What a crew counts for in a district, 0 to 100. */
    public float influence(String org, int d) { begin(); float[] a = influence.get(org); return a == null || d < 0 || d >= a.length ? 0 : a[d]; }
    private void shift(String org, int d, float by) { begin(); float[] a = influence.get(org); if (a == null || d < 0 || d >= a.length) return; a[d] = Math.clamp(a[d] + by, 0, 100); if (by > 0) seen.get(org)[d] = g.state.minutes; }
    /** A week without anybody there and they start to forget your name. */
    private void fade() { for (var e : influence.entrySet()) for (int d = 0; d < control.length; d++) { double[] at = seen.get(e.getKey()); if (e.getValue()[d] > 0 && g.state.minutes - at[d] > FADE * 1440 && around(e.getKey(), d) == 0) { shift(e.getKey(), d, -STEP); at[d] = g.state.minutes; } } }
    /** Buildings that changed hands since last time. That's felt out on the street too. */
    private void turf() {
        for (var c : city.turf.changes) { if (c.minutes() <= turfSeen) continue; turfSeen = c.minutes(); int d = -1; for (var s : city.compounds.sites) if (s.id.equals(c.site())) d = Enforcement.district(s.cx(), s.cz());
            shift(Turf.org(c.to()), d, STEP); if (c.from() != null) { shift(Turf.org(c.from()), d, -STEP); sour.put(Turf.org(c.from()) + ">" + Turf.org(c.to()), g.state.minutes); } }
    }
    /** The police shut one of theirs. */
    public void shut(Roles.Role who, float x, float z) { int d = Enforcement.district(x, z); shift(Turf.org(who), d, -SHUT); record(Turf.org(who), "closure", Enforcement.districtName(d), "shut by the police"); }
    /** The player did a job for their crew, and people saw them around. Once a day it counts, the rest is just work. */
    public void helped(String org, float x, float z) { double day = Math.floor(g.state.minutes / 1440); if (day == helpedDay || !influence.containsKey(org)) return; helpedDay = day; shift(org, Enforcement.district(x, z), STEP); }
    public boolean sour(String a, String b) { return g.state.minutes - sour.getOrDefault(a + ">" + b, -1e9) < SORE * 1440; }
    /** Came later, so they weren't raised in it and don't talk like it. */
    public boolean joined(long id) { return joined.contains(id); }
    /** Two districts with places across the road from each other. Off the map itself, so the next map works it out by itself. */
    private boolean borders(int a, int b) {
        if (nextTo == null) { nextTo = new boolean[control.length][control.length]; for (var p : DevCity.PLACES) for (var q : DevCity.PLACES) { if (Math.hypot(p.cx() - q.cx(), p.cz() - q.cz()) > 80) continue; int i = Enforcement.district(p.cx(), p.cz()), j = Enforcement.district(q.cx(), q.cz()); if (i >= 0 && j >= 0 && i != j) nextTo[i][j] = nextTo[j][i] = true; } }
        return nextTo[a][b];
    }

    List<Npc> members(Roles.Org fam) {
        List<Npc> l = new ArrayList<>();
        for (long id : fam.members) if (id != city.me && g.actor(id) instanceof Npc n && n.alive && !city.recovery.isDowned(n) && !g.law.inCustody(n)) l.add(n);
        return l;
    }
    /** A member free for a crew: not the leader, not busy, not on the player's errands. */
    boolean free(Roles.Org fam, Npc n) { return n.id != fam.leader && !city.turf.busy(n.id) && !city.rackets.busy(n.id) && n.duty == null && n.companionOf == 0 && n.fightTarget == 0 && n.id != fam.helper; }

    private int rank(Npc n) { var m = city.roles.crew(n.id); return m == null ? 0 : m.rank; }

    boolean recruit(Roles.Org fam) {
        // the Family grows, the other three replace who they lost. You don't walk up to those and ask
        if (members(fam).size() >= (fam.template == Roles.Role.MAFIA ? MAX_MEMBERS : had.getOrDefault(fam.id, 0) - 1)) return false;
        long day = (long) Math.floor(g.state.minutes / 1440);
        for (Npc n : g.npcs) {
            if (!n.alive || n.routine == null || fam.members.contains(n.id) || g.law.inCustody(n) || city.recovery.isDowned(n)) continue;
            if (city.roles.role(n.id) != Roles.Role.CIVILIAN || city.roles.incompatible(n.id, fam.template) != null) continue;
            int lean = willingness(n.routine.trait);
            if (lean <= 0 || asked.getOrDefault(n.id, -1L) == day) continue;
            // asked once a day at most; willing or not by their own nature (seeded, so a reload asks the same way)
            long h = (n.id * 0x9E3779B97F4A7C15L) ^ (day * 0xC2B2AE3D27D4EB4FL); h ^= h >>> 31;
            asked.put(n.id, day);
            boolean willing = Math.floorMod(h, 100) < lean;
            if (!willing) { refusals++; record(fam.id, "recruitment", n.name, "refused"); return true; }
            city.roles.enrol(n.id, fam.template, 0, fam.id);
            fam.members.add(n.id);
            recruits++; joined.add(n.id);
            record(fam.id, "recruitment", n.name, "joined");
            g.state.commit("FactionRecruited", fam.leader, n.id, DevCity.CITY, 0, n.name + " joined " + fam.name);
            return true;
        }
        return false;
    }
    private final Map<Long, Long> asked = new LinkedHashMap<>();
    /** How likely (percent) someone of this temperament says yes to the Family: the hungry and the proud more, the dutiful never. */
    static int willingness(String trait) {
        return switch (trait == null ? "" : trait) {
            case "restless", "proud", "gruff", "smooth", "eager" -> 40;
            case "stern", "by-the-book", "disciplined", "dutiful", "firm", "watchful", "alert" -> 0;
            default -> 12;
        };
    }

    /**
     * The Union's move for the hour (its own, beside the Family's): where members have been owed wages for a full hour
     * and the Union is led by a resident (the player calls their own), the President calls a stoppage there. Willing
     * members only walk out; it ends when the wages are paid or it lapses (Roles).
     */
    final Map<String, Double> disputeSince = new LinkedHashMap<>();
    /** The claims (their events) behind each open dispute, as last seen. */
    final Map<String, Set<Long>> disputeClaims = new LinkedHashMap<>();
    public long stoppagesCalled;
    void union() {
        Roles.Org u = city.roles.orgs.get("union");
        var open = city.roles.disputes();
        disputeSince.keySet().retainAll(open);
        disputeClaims.keySet().retainAll(open);
        for (String s : open) {
            // a dispute is its claims: one settled and another opened at the same employer within the hour (the Union
            // moves hourly) is a new dispute - represented afresh and given its own hour - not the old one escalated
            var st = city.stores.get(s);
            Set<Long> now = new HashSet<>();
            if (st != null) for (var c : city.roles.memberClaims()) if (c.source.equals(st.account)) now.add(c.event);
            Set<Long> before = disputeClaims.get(s);
            if (before != null && java.util.Collections.disjoint(before, now)) { disputeSince.remove(s); represented.remove(s); }
            disputeClaims.put(s, now);
            disputeSince.putIfAbsent(s, g.state.minutes);
        }
        represented.keySet().retainAll(open);
        if (u == null || u.leader == 0 || u.leader == city.me || city.roles.stoppage != null) return;
        if (!(g.actor(u.leader) instanceof Npc lead) || !lead.alive || g.law.inCustody(lead)) return;
        for (String s : open) {
            // representation comes first: a Steward or above takes the members' claims to the employer, who
            // settles what its funds allow; only a dispute the employer has refused or cannot fund goes to a stoppage
            if (!represented.containsKey(s)) { represent(u, s); return; }
            if (g.state.minutes - disputeSince.get(s) < 60) continue;
            String why = city.roles.callStoppage(s, u.leader);
            record("union", "collective action", s, why == null ? "stoppage called" : why);
            if (why == null) { stoppagesCalled++; return; }
        }
    }
    /** Disputes the Union has taken to the employer: store -> the representative who went. */
    final Map<String, Long> represented = new LinkedHashMap<>();
    public long representations;
    /** The representative for a dispute: the highest-ranked resident member who can represent, on their feet and free. */
    Npc representative(Roles.Org u) {
        Npc best = null; int br = -1;
        for (long id : u.members) {
            if (id == city.me || !(g.actor(id) instanceof Npc n) || !n.alive || g.law.inCustody(n) || !city.roles.can(id, Roles.Role.UNION, "represent")) continue;
            var m = city.roles.record(id, Roles.Role.UNION);
            int r = m == null ? 0 : m.rank;
            if (r > br) { best = n; br = r; }
        }
        return best;
    }
    void represent(Roles.Org u, String storeId) {
        var st = city.stores.get(storeId);
        Npc rep = representative(u);
        if (st == null || rep == null) { represented.put(storeId, 0L); record("union", "representation", storeId, "no representative available"); return; }
        long got = 0, owed = 0;
        for (var c : city.roles.memberClaims()) {
            if (!c.source.equals(st.account)) continue;
            owed += c.amount;
            long before = c.amount;
            String why = city.roles.represent(c, rep.id);
            if (why == null) got += before - Math.max(0, c.amount);
        }
        represented.put(storeId, rep.id);
        representations++;
        // they go there in person: the visit is seen (a Union rep at the counter), the talk itself settles at once
        var place = dark.world.DevCity.placeOrNull(st.id);
        if (place != null && rep.loaded && rep.duty == null) {
            float[] at = place.has("counter") ? new float[]{place.point("counter")[0], place.point("counter")[2]} : new float[]{place.cx(), place.cz()};
            rep.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, at[0], at[1], Float.NaN, false, g.time + 90, "taking the members' wage claims to the " + st.name);
            rep.nextThink = 0;
        }
        String outcome = got <= 0 ? "refused: the employer can't cover $" + owed : got < owed ? "part settled: $" + got + " of $" + owed : "settled: $" + got + " paid";
        record("union", "representation", st.name + " by " + rep.name, outcome);
        g.state.commit("LaborDisputeRepresented", rep.id, 0, DevCity.CITY, 0, st.name + ": " + outcome);
    }
    void supply(Roles.Org fam) {
        if (fam.treasury == null || city.ledger.balance(fam.treasury) < RESERVE + SUPPLY || !city.ledger.has("biz:supplier")) { deferred++; return; }
        // only the Family orders by the hour. The rest once a day, and how much is for whoever does the economy
        if (fam.template != Roles.Role.MAFIA && Math.floorMod(lastHour, 24L) != 15) return;
        city.ledger.transfer(fam.treasury, "biz:supplier", SUPPLY, "supply run: " + fam.name, city.ledger.newEvent());
        supplies++;
        record(fam.id, "supply", "$" + SUPPLY + " to the supply warehouse", "paid");
    }

    /** A fight over a district somebody else holds, if there's a reason to and enough of them to have it. */
    boolean skirmish(Roles.Org o) {
        double now = g.state.minutes, day = Math.floor(now / 1440); if (skirmishDay < 0) wars.clear();
        if (skirmishDay == day || day - wars.getOrDefault(o.id, -99.) < SKIRMISH_DAYS) return false;
        List<Npc> mem = members(o);
        if (mem.size() < 3 + CREW - 1) return false;          // the leader and two members are kept whatever happens
        List<Npc> crew = new ArrayList<>();
        // soldiers' work, on their own time. The underboss has people for this
        double h0 = g.state.hourOfDay(); mem.sort(java.util.Comparator.comparingInt(n -> -rank(n)));
        for (Npc n : mem) if (free(o, n) && rank(n) <= 1 && (n.routine == null || !n.routine.onShift(h0) && !n.routine.bedtime(h0)) && crew.size() < CREW) crew.add(n);
        if (crew.size() < CREW) return false;
        int best = -1; double top = -1e9; List<Npc> opp = List.of();
        for (int d = 0; d < control.length; d++) {
            String who = control[d].holder; if (who.equals(o.id) || now - control[d].contested < CONTROL_COOLDOWN) continue;
            boolean door = false; for (int k = 0; k < control.length; k++) door |= control[k].holder.equals(o.id) && borders(k, d);
            boolean owed = sour(o.id, who); if (!door && !owed && influence(o.id, d) < ENOUGH) continue;
            List<Npc> there = opponents(who, d); if (there == null) continue;
            double score = influence(o.id, d) - influence(who, d) / 2 + (owed ? 40 : 0) - there.size() * 4; if (score > top) { top = score; best = d; opp = there; }
        }
        if (best < 0) return false;
        int d = best; String rival = control[d].holder; boolean owed = sour(o.id, rival);
        skirmishDay = day; wars.put(o.id, day); control[d].contested = now; skirmishes++;
        if (opp.isEmpty()) { settle(o.id, d, true, "nobody was there to say no"); return true; }
        boolean near = false;
        for (Npc n : crew) near |= n.loaded && n.distTo(g.player) < 120;
        for (Npc n : opp) near |= n.loaded && n.distTo(g.player) < 120;
        if (near && deathDay != day) { startLive(o.id, rival, owed, d, crew, opp); return true; }
        // away from the player: the same odds, settled without a killing
        long h = (long) (now * 7919) ^ (d * 0x9E3779B97F4A7C15L); h ^= h >>> 29;
        double odds = crew.size() / (double) (crew.size() + opp.size() * (rival.equals(NOBODYS) ? 1.6 : 1.1));   // the independents know every door on the street
        boolean won = Math.floorMod(h, 1000) / 1000.0 < odds;
        Npc hurt = won ? opp.get(0) : crew.get(0);
        hurt.hp = Math.max(1, Math.min(hurt.hp, hurt.maxHp() * 0.35f));
        settle(o.id, d, won, (won ? "drove them off, " : "got sent home, ") + hurt.name + " hurt");
        return true;
    }
    /** Who'd stand up for it. Null: not now, they're all indoors or in bed. Empty: they've got nobody there at all, so help yourself. */
    private List<Npc> opponents(String who, int d) {
        List<Npc> l = new ArrayList<>(); boolean loose = who.equals(NOBODYS); var o = city.roles.orgs.get(who); double h = g.state.hourOfDay(); int lives = 0;
        for (Npc n : g.npcs) {
            if (!n.alive || city.recovery.isDowned(n) || g.law.inCustody(n) || (loose ? city.roles.role(n.id) != Roles.Role.INDEPENDENT_CRIMINAL : o == null || !o.members.contains(n.id))) continue;
            if (loose) { if (where(n) == d) l.add(n); continue; }
            boolean here = where(n) == d; if (here) lives++; if (n.id == o.leader || n.id == city.me || rank(n) > 1 || n.routine != null && n.routine.bedtime(h)) continue;
            // on the street, not in their building. Anybody who wants that has to go in and get it, and that's Turf
            if (city.trade.away || !n.loaded ? here : Enforcement.district(n.x, n.z) == d && g.vox.skyLight((int) Math.floor(n.x), (int) Math.floor(n.eyeY() + 1), (int) Math.floor(n.z)) > .5f) if (l.size() <= CREW) l.add(n);
        }
        return !l.isEmpty() ? l : loose || lives > 0 ? null : l;
    }
    void startLive(String org, String rival, boolean owed, int d, List<Npc> crew, List<Npc> opp) {
        List<Long> c = new ArrayList<>(), o = new ArrayList<>();
        for (Npc n : crew) c.add(n.id); for (Npc n : opp) o.add(n.id);
        live = new Live(org, rival, owed, d, c, o, g.time);
        for (Npc n : crew) live.wasAlive.put(n.id, true);
        for (Npc n : opp) live.wasAlive.put(n.id, true);
        // they walk over there like anybody else. nothing's said till they're stood in front of them
        for (Npc n : crew) send(n, opp.get(0));
        record(org, "skirmish", Enforcement.districtName(d), "under way");
        g.state.commit("FactionSkirmish", crew.get(0).id, opp.get(0).id, DevCity.CITY, 0, "over " + Enforcement.districtName(d));
    }
    void liveStep() {
        Live l = live;
        if (!l.met) { approach(l); return; }
        // somebody legged it: that's the job done. nobody chases a street dealer across town
        for (long id : l.crew) if (g.actor(id) instanceof Npc n && n.fightTarget != 0 && Math.hypot(n.x - l.x, n.z - l.z) > CHASE) settled(n);
        for (long id : l.opponents) if (g.actor(id) instanceof Npc n && Math.hypot(n.x - l.x, n.z - l.z) > CHASE) { settled(n); l.ran.add(id); }
        boolean oppStanding = false, crewStanding = false;
        for (long id : l.opponents) if (g.actor(id) instanceof Npc n && n.alive && !city.recovery.isDowned(n) && n.fearOf == 0 && !l.ran.contains(id)) oppStanding = true;
        for (long id : l.crew) if (g.actor(id) instanceof Npc n && n.alive && !city.recovery.isDowned(n) && n.fearOf == 0) crewStanding = true;
        if (oppStanding && crewStanding && g.time - l.metAt < LIVE_LIMIT) return;
        // a death in the fight spends the day's one autonomous death
        for (long id : l.wasAlive.keySet()) if (g.actor(id) instanceof Npc n && !n.alive && !city.recovery.isDowned(n)) deathDay = Math.floor(g.state.minutes / 1440);
        for (long id : l.crew) if (g.actor(id) instanceof Npc n) settled(n);
        for (long id : l.opponents) if (g.actor(id) instanceof Npc n) settled(n);
        boolean won = !oppStanding && crewStanding;
        live = null; last(won ? l.crew : l.opponents, won ? "Tell your people whose block this is." : crewStanding ? "Yeah. Keep walking." : "And don't come back.");
        settle(l.org, l.district, won, won ? "drove them off" : crewStanding ? "neither side gave ground" : "got sent home");
    }
    private void send(Npc n, Npc to) {
        n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, to.x, to.z, Float.NaN, false, g.time + APPROACH, ERRAND); n.duty.within = 3; n.nextThink = 0;
    }
    private static final String ERRAND = "going to have a word";
    /** How long they'll look for them (s), and how far a fight's allowed to wander from where it kicked off (m). */
    static final double APPROACH = 240, CHASE = 30;
    /** On the way over. Nobody home, or a copper stood there, and they go and do something else with their evening. */
    private void approach(Live l) {
        Npc first = null, them = null; double bd = 9;
        for (long a : l.crew) if (g.actor(a) instanceof Npc n && n.alive && !g.law.inCustody(n)) for (long b : l.opponents)
            if (g.actor(b) instanceof Npc o && o.alive && !city.recovery.isDowned(o) && !g.law.inCustody(o) && n.distTo(o) < bd && g.ai.canSee(n, o)) { bd = n.distTo(o); first = n; them = o; }
        boolean law = false;
        if (first != null) for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && o.distTo(first) < 28 && g.ai.canSee(o, first)) law = true;
        if (law || g.time - l.started > APPROACH) {
            for (long id : l.crew) if (g.actor(id) instanceof Npc n && n.duty != null && ERRAND.equals(n.duty.why)) { n.duty = null; n.nextThink = 0; }
            live = null; record(l.org, "skirmish", Enforcement.districtName(l.district), law ? "called off: police about" : "called off: nobody there"); return;
        }
        if (first == null) {
            for (long id : l.crew) if (g.actor(id) instanceof Npc n && g.actor(l.opponents.get(0)) instanceof Npc o && n.duty != null && ERRAND.equals(n.duty.why) && Math.hypot(n.duty.x - o.x, n.duty.z - o.z) > 8) send(n, o);
            return;
        }
        l.met = true; l.metAt = g.time; l.x = them.x; l.z = them.z; int k = 0;
        for (long id : l.crew) if (g.actor(id) instanceof Npc n) {
            if (n.duty != null && ERRAND.equals(n.duty.why)) n.duty = null;
            if (n.distTo(them) > 20 || !n.alive) continue;   // turned up late, missed it
            g.ai.say(n, k++ == 0 ? l.owed ? "This is for last time." : l.rival.equals(NOBODYS) ? "This street's ours now." : "Your crew's done on this block." : "You heard him."); g.ai.provoked(n, them);
        }
        k = 0; for (long id : l.opponents) if (g.actor(id) instanceof Npc n && n.alive && n.distTo(first) < 20) { if (k++ == 0) g.ai.say(n, "Then come and take it."); g.ai.provoked(n, first); }
    }
    /** Over, and properly over: no searching, no going back for another one because it still stings. */
    private void settled(Npc n) { g.ai.calm(n); n.fightTarget = 0; n.hunt = null; n.cs.lastAttacker = 0; n.cs.cancel(); }
    /** Whoever's still up gets the last word. */
    private void last(List<Long> side, String line) { for (long id : side) if (g.actor(id) instanceof Npc n && n.alive && n.loaded && !city.recovery.isDowned(n) && n.fearOf == 0) { g.ai.say(n, line); return; } }
    private String called(String org) { var o = city.roles.orgs.get(org); return o == null ? "the independents" : o.id.equals("mafia") ? "the Family" : o.name; }
    void settle(String org, int d, boolean won, String how) {
        String from = control[d].holder; shift(org, d, won ? STEP : -STEP); shift(from, d, won ? -STEP : STEP); sour.put(won ? from + ">" + org : org + ">" + from, g.state.minutes);
        if (won) {
            control[d].holder = org; control[d].since = g.state.minutes; controlChanges++;
            g.state.commit("ControlChanged", 0, 0, DevCity.CITY, 0, Enforcement.districtName(d) + " -> " + called(org));
            // Simon: Hoodie, your crews swap a district and my guys take it personal. Same as a building, bigger mug
            var in = city.roles.orgs.get(org); var out = city.roles.orgs.get(from);
            if (in != null && out != null) city.adversaries.takeover(Enforcement.districtName(d), in.template, out.template, in.members.stream().map(g::actor).filter(x -> x instanceof Npc n && n.alive).map(x -> (Npc) x).toList(), List.copyOf(out.members));
        }
        // anybody who works for either side hears about it. Everybody else notices when the prices change
        boolean ours = city.roles.has(city.me, Roles.Role.INDEPENDENT_CRIMINAL); for (String s : List.of(org, from)) { var o = city.roles.orgs.get(s); ours |= o != null && city.roles.has(city.me, o.template); }
        if (ours) city.notices.post("Territory: " + (won ? called(org) + " took " + Enforcement.districtName(d) + " from " + called(from) : called(from) + " held " + Enforcement.districtName(d) + " against " + called(org)));
        record(org, "skirmish", Enforcement.districtName(d), called(org) + (won ? " beat " : " lost to ") + called(from) + ": " + how);
    }
    void record(String faction, String kind, String detail, String outcome) {
        log.add(new Op(g.state.minutes, faction, kind, detail, outcome));
        if (log.size() > 120) log.remove(0);
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> cs = new ArrayList<>(); for (Control c : control) cs.add(List.of(c.holder, c.since, c.contested));
        m.put("control", cs);
        m.put("budget", List.of(deathDay, skirmishDay, (double) lastHour));
        m.put("counts", List.of(recruits, refusals, supplies, skirmishes, controlChanges, deferred));
        Map<String, Object> a = new LinkedHashMap<>(); asked.forEach((k, v) -> a.put(String.valueOf(k), v)); m.put("asked", a);
        List<Object> ops = new ArrayList<>(); for (Op o : log) ops.add(List.of(o.minutes(), o.faction(), o.kind(), o.detail(), o.outcome())); m.put("log", ops);
        Map<String, Object> rep = new LinkedHashMap<>(); represented.forEach(rep::put); m.put("represented", rep);
        Map<String, Object> since = new LinkedHashMap<>(); disputeSince.forEach(since::put); m.put("disputes", since);
        Map<String, Object> dc = new LinkedHashMap<>(); disputeClaims.forEach((k, v) -> dc.put(k, new ArrayList<>(v))); m.put("disputeClaims", dc);
        Map<String, Object> in = new LinkedHashMap<>(); influence.forEach((k, pts) -> { List<Object> l = new ArrayList<>(); for (int d = 0; d < pts.length; d++) l.add(List.of((double) pts[d], seen.get(k)[d])); in.put(k, l); });
        m.put("influence", in); m.put("wars", new LinkedHashMap<>(wars)); m.put("sour", new LinkedHashMap<>(sour)); m.put("had", new LinkedHashMap<>(had)); m.put("joined", new ArrayList<>(joined)); m.put("seen", List.of(turfSeen, helpedDay));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        List<Object> cs = (List<Object>) m.getOrDefault("control", List.of());
        for (int i = 0; i < cs.size() && i < control.length; i++) { List<Object> l = (List<Object>) cs.get(i); control[i].holder = String.valueOf(l.get(0)); control[i].since = ((Number) l.get(1)).doubleValue(); control[i].contested = ((Number) l.get(2)).doubleValue(); }
        if (cs.isEmpty()) { var d = Data.obj("control"); for (int i = 0; i < control.length; i++) { control[i].holder = Data.str(d, Enforcement.DISTRICTS[i], "independent"); control[i].since = 0; control[i].contested = -1e9; } }
        List<Object> b = (List<Object>) m.getOrDefault("budget", List.of(-1, -1, (double) Long.MIN_VALUE));
        deathDay = ((Number) b.get(0)).doubleValue(); skirmishDay = ((Number) b.get(1)).doubleValue(); lastHour = (long) ((Number) b.get(2)).doubleValue();
        List<Object> c = (List<Object>) m.getOrDefault("counts", List.of(0, 0, 0, 0, 0, 0));
        recruits = ((Number) c.get(0)).longValue(); refusals = ((Number) c.get(1)).longValue(); supplies = ((Number) c.get(2)).longValue();
        skirmishes = ((Number) c.get(3)).longValue(); controlChanges = ((Number) c.get(4)).longValue(); deferred = ((Number) c.get(5)).longValue();
        asked.clear(); ((Map<String, Object>) m.getOrDefault("asked", Map.of())).forEach((k, v) -> asked.put(Long.parseLong(k), ((Number) v).longValue()));
        log.clear(); for (Object o : (List<Object>) m.getOrDefault("log", List.of())) { List<Object> l = (List<Object>) o; log.add(new Op(((Number) l.get(0)).doubleValue(), String.valueOf(l.get(1)), String.valueOf(l.get(2)), String.valueOf(l.get(3)), String.valueOf(l.get(4)))); }
        represented.clear(); ((Map<String, Object>) m.getOrDefault("represented", Map.of())).forEach((k, v) -> represented.put(k, ((Number) v).longValue()));
        disputeSince.clear(); ((Map<String, Object>) m.getOrDefault("disputes", Map.of())).forEach((k, v) -> disputeSince.put(k, ((Number) v).doubleValue()));
        disputeClaims.clear(); ((Map<String, Object>) m.getOrDefault("disputeClaims", Map.of())).forEach((k, v) -> { Set<Long> e = new HashSet<>(); for (Object x : (List<Object>) v) e.add(((Number) x).longValue()); disputeClaims.put(k, e); });
        influence.clear(); seen.clear(); ((Map<String, Object>) m.getOrDefault("influence", Map.of())).forEach((k, v) -> { float[] a = new float[control.length]; double[] at = new double[control.length]; int d = 0; for (Object o : (List<Object>) v) if (d < a.length) { List<Object> l = (List<Object>) o; a[d] = ((Number) l.get(0)).floatValue(); at[d++] = ((Number) l.get(1)).doubleValue(); } influence.put(k, a); seen.put(k, at); });
        for (var e : Map.of("wars", wars, "sour", sour).entrySet()) { e.getValue().clear(); ((Map<String, Object>) m.getOrDefault(e.getKey(), Map.of())).forEach((k, v) -> e.getValue().put(k, ((Number) v).doubleValue())); }
        had.clear(); ((Map<String, Object>) m.getOrDefault("had", Map.of())).forEach((k, v) -> had.put(k, ((Number) v).intValue())); joined.clear(); for (Object o : (List<Object>) m.getOrDefault("joined", List.of())) joined.add(((Number) o).longValue());
        List<Object> sn = (List<Object>) m.getOrDefault("seen", List.of(-1, -1)); turfSeen = ((Number) sn.get(0)).doubleValue(); helpedDay = ((Number) sn.get(1)).doubleValue();
        live = null;
    }
}
