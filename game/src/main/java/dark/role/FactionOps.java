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
 * Bounded faction operations: what the Family does with its own hours, whether or not the player is there.
 * <p>Once per world hour the Family may make one consequential move: a <b>recruitment</b> (a willing, compatible resident
 * joins and is armed; a refusal is a refusal), a <b>supply run</b> (a real payment from its treasury to the supplier), or
 * a <b>skirmish</b> with independent operators over a district's <b>local control</b>. A skirmish needs a hostile local
 * interest (a district another side holds), a crew (three members free beyond the leader), an opponent who is actually
 * there, the day's risk budget and the district's cooldown. Near the player it is fought for real by the people involved;
 * away from them it is settled by the same odds without a killing. Either way it ends in one control change or none.
 * <p>The floors hold before anything is decided: the Family keeps its leader and two active members, nobody protected
 * is put at risk, at most one autonomous death a world day across all of it, and no operation spends money set aside.
 * Local control is a rights record, not ownership: it shifts where the police patrol harder and what dealers in the
 * district charge, never anyone's property or accounts. Budgets and cooldowns are saved.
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
    public long recruits, refusals, supplies, skirmishes, controlChanges, deferred;
    /** A skirmish being fought where the player can see it (null when none). */
    public Live live;
    public static final class Live { boolean met; double metAt; float x, z; final Set<Long> ran = new HashSet<>(); public final int district; public final List<Long> crew, opponents; public final double started; public final Map<Long, Boolean> wasAlive = new LinkedHashMap<>();
        Live(int district, List<Long> crew, List<Long> opponents, double started) { this.district = district; this.crew = crew; this.opponents = opponents; this.started = started; } }

    public FactionOps(Rpg g, City city) {
        this.g = g; this.city = city;
        var m = Data.obj("control");
        for (int i = 0; i < control.length; i++) control[i] = new Control(Data.str(m, Enforcement.DISTRICTS[i], "independent"));
    }

    // ------------------------------------------------------------------ effects of control
    /** The dealer's quote factor in their district: dearer when the other side holds it. */
    public double quoteModifier(String dealerFaction, int district) {
        if (district < 0 || district >= control.length) return 1;
        String side = "mafia".equals(dealerFaction) ? "mafia" : "independent";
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
        Roles.Org fam = city.roles.orgs.get("mafia");
        if (fam == null) return;
        // (story-protected residents may take part: nothing here kills offscreen, and a live fight's downed go to Recovery)
        // one consequential move an hour for the Family: whichever is open, in this order of need
        if (!city.contracts.moved(fam.id) && !skirmish(fam) && !recruit(fam)) supply(fam);
        union();
    }

    List<Npc> members(Roles.Org fam) {
        List<Npc> l = new ArrayList<>();
        for (long id : fam.members) if (id != city.me && g.actor(id) instanceof Npc n && n.alive && !city.recovery.isDowned(n) && !g.law.inCustody(n)) l.add(n);
        return l;
    }
    /** A member free for a crew: not the leader, not busy, not on the player's errands. */
    boolean free(Roles.Org fam, Npc n) { return n.id != fam.leader && n.duty == null && n.companionOf == 0 && n.fightTarget == 0 && n.id != fam.helper; }

    private int rank(Npc n) { var m = city.roles.record(n.id, Roles.Role.MAFIA); return m == null ? 0 : m.rank; }

    boolean recruit(Roles.Org fam) {
        if (members(fam).size() >= MAX_MEMBERS) return false;
        long day = (long) Math.floor(g.state.minutes / 1440);
        for (Npc n : g.npcs) {
            if (!n.alive || n.routine == null || fam.members.contains(n.id) || g.law.inCustody(n) || city.recovery.isDowned(n)) continue;
            if (city.roles.role(n.id) != Roles.Role.CIVILIAN || city.roles.incompatible(n.id, Roles.Role.MAFIA) != null) continue;
            int lean = willingness(n.routine.trait);
            if (lean <= 0 || asked.getOrDefault(n.id, -1L) == day) continue;
            // asked once a day at most; willing or not by their own nature (seeded, so a reload asks the same way)
            long h = (n.id * 0x9E3779B97F4A7C15L) ^ (day * 0xC2B2AE3D27D4EB4FL); h ^= h >>> 31;
            asked.put(n.id, day);
            boolean willing = Math.floorMod(h, 100) < lean;
            if (!willing) { refusals++; record("mafia", "recruitment", n.name, "refused"); return true; }
            city.roles.enrol(n.id, Roles.Role.MAFIA, 0, fam.id);
            fam.members.add(n.id);
            recruits++;
            record("mafia", "recruitment", n.name, "joined");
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
        city.ledger.transfer(fam.treasury, "biz:supplier", SUPPLY, "Family supply run", city.ledger.newEvent());
        supplies++;
        record("mafia", "supply", "$" + SUPPLY + " to the supply warehouse", "paid");
    }

    /** A skirmish over a district the independents hold, if every precondition and floor allows it. */
    boolean skirmish(Roles.Org fam) {
        double now = g.state.minutes, day = Math.floor(now / 1440);
        if (skirmishDay >= 0 && day - skirmishDay < SKIRMISH_DAYS) return false;
        List<Npc> mem = members(fam);
        if (mem.size() < 3 + CREW - 1) return false;          // the leader and two members are kept whatever happens
        List<Npc> crew = new ArrayList<>();
        // soldiers' work, on their own time. The underboss has people for this
        double h0 = g.state.hourOfDay(); mem.sort(java.util.Comparator.comparingInt(n -> -rank(n)));
        for (Npc n : mem) if (free(fam, n) && rank(n) <= 1 && (n.routine == null || !n.routine.onShift(h0) && !n.routine.bedtime(h0)) && crew.size() < CREW) crew.add(n);
        if (crew.size() < CREW) return false;
        for (int d = 0; d < control.length; d++) {
            if (!"independent".equals(control[d].holder) || now - control[d].contested < CONTROL_COOLDOWN) continue;
            // an opponent actually working that district
            List<Npc> opp = new ArrayList<>();
            for (Npc n : g.npcs) {
                if (!n.alive || city.recovery.isDowned(n) || g.law.inCustody(n) || city.roles.role(n.id) != Roles.Role.INDEPENDENT_CRIMINAL) continue;
                if (n.routine == null || Enforcement.district(n.routine.postX, n.routine.postZ) != d) continue;
                opp.add(n);
            }
            if (opp.isEmpty()) continue;
            skirmishDay = day; control[d].contested = now; skirmishes++;
            boolean near = false;
            for (Npc n : crew) near |= n.loaded && n.distTo(g.player) < 120;
            for (Npc n : opp) near |= n.loaded && n.distTo(g.player) < 120;
            boolean deathAllowed = deathDay != day;
            if (near && deathAllowed) { startLive(d, crew, opp); return true; }
            // away from the player: the same odds, settled without a killing
            long h = (long) (now * 7919) ^ (d * 0x9E3779B97F4A7C15L); h ^= h >>> 29;
            double odds = crew.size() / (double) (crew.size() + opp.size() * 1.6);
            boolean won = Math.floorMod(h, 1000) / 1000.0 < odds;
            Npc hurt = won ? opp.get(0) : crew.get(0);
            hurt.hp = Math.max(1, Math.min(hurt.hp, hurt.maxHp() * 0.35f));
            settle(d, won, (won ? "the Family drove off " : "the independents saw off the Family; ") + hurt.name + " hurt");
            return true;
        }
        return false;
    }
    void startLive(int d, List<Npc> crew, List<Npc> opp) {
        List<Long> c = new ArrayList<>(), o = new ArrayList<>();
        for (Npc n : crew) c.add(n.id); for (Npc n : opp) o.add(n.id);
        live = new Live(d, c, o, g.time);
        for (Npc n : crew) live.wasAlive.put(n.id, true);
        for (Npc n : opp) live.wasAlive.put(n.id, true);
        // they walk over there like anybody else. nothing's said till they're stood in front of them
        for (Npc n : crew) send(n, opp.get(0));
        record("mafia", "skirmish", Enforcement.districtName(d), "under way");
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
        live = null;
        settle(l.district, won, won ? "the Family drove the independents off" : crewStanding ? "neither side gave ground" : "the independents held");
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
            live = null; record("mafia", "skirmish", Enforcement.districtName(l.district), law ? "called off: police about" : "called off: nobody there"); return;
        }
        if (first == null) {
            for (long id : l.crew) if (g.actor(id) instanceof Npc n && g.actor(l.opponents.get(0)) instanceof Npc o && n.duty != null && ERRAND.equals(n.duty.why) && Math.hypot(n.duty.x - o.x, n.duty.z - o.z) > 8) send(n, o);
            return;
        }
        l.met = true; l.metAt = g.time; l.x = them.x; l.z = them.z; int k = 0;
        for (long id : l.crew) if (g.actor(id) instanceof Npc n) {
            if (n.duty != null && ERRAND.equals(n.duty.why)) n.duty = null;
            if (n.distTo(them) > 20 || !n.alive) continue;   // turned up late, missed it
            g.ai.say(n, k++ == 0 ? "This street's ours now." : "You heard him."); g.ai.provoked(n, them);
        }
        for (long id : l.opponents) if (g.actor(id) instanceof Npc n && n.alive && n.distTo(first) < 20) g.ai.provoked(n, first);
    }
    /** Over, and properly over: no searching, no going back for another one because it still stings. */
    private void settled(Npc n) { g.ai.calm(n); n.fightTarget = 0; n.hunt = null; n.cs.lastAttacker = 0; n.cs.cancel(); }
    void settle(int d, boolean won, String how) {
        if (won && !"mafia".equals(control[d].holder)) {
            control[d].holder = "mafia"; control[d].since = g.state.minutes; controlChanges++;
            g.state.commit("ControlChanged", 0, 0, DevCity.CITY, 0, Enforcement.districtName(d) + " -> the Family");
            if (city.roles.has(city.me, Roles.Role.MAFIA) || city.roles.has(city.me, Roles.Role.INDEPENDENT_CRIMINAL))
                city.notices.post("Territory: the Family took " + Enforcement.districtName(d));
        }
        record("mafia", "skirmish", Enforcement.districtName(d), how);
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
        live = null;
    }
}
