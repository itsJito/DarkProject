package dark.role;

import dark.City;
import dark.Data;
import dark.law.Raids;
import dark.role.Compounds.*;
import dark.role.Roles.Role;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.ItemStack;

/**
 * Hoodie: who's got which building, and who wants it. A crew with money in the pot and people with nothing on walks into
 * an empty place, pays for what goes in the crates and opens up. Nothing empty that suits them: they take one off
 * somebody weaker, at night, on foot. Nobody gets a building because a script said so, and nobody gets it for free.
 * <p>Everything about the map is in data/compounds.json. Simon, this wants to work in Paradiso without anybody opening this file.
 */
public final class Turf {
    public static final String MOVING = "moving in", HITTING = "going to take a place";
    /** Fewest people for a job, most that go, how many stay behind at a place of their own, how many stay loose at home. */
    private static final int LEAST = 3, MOST = 5, KEEP = 3, HOME = 1;
    /** Game minutes: rest after a move, rest after a fight, how long they'll wait for stragglers, metres walked in one. */
    private static final double REST = 1.5 * 1440, SORE = 2 * 1440, STRAGGLE = 150, PACE = 4, GRUDGE = 7 * 1440;

    public static final class Move {
        public final long id; public final String org; public final Role who; public final Site site; public final String primary; public boolean hit, fighting;
        public final List<Long> crew = new ArrayList<>(); List<Long> theirs = List.of(); final Map<Long, Double> due = new HashMap<>(); final double since;
        Move(long id, String org, Role who, Site site, String primary, boolean hit, double since) { this.id = id; this.org = org; this.who = who; this.site = site; this.primary = primary; this.hit = hit; this.since = since; }
    }
    /** A place changing hands. from null: it was empty. For the news, and anybody with an opinion. */
    public record Change(double minutes, String site, String name, Role to, Role from) {}

    private final Rpg g; private final City city;
    public final List<Move> moves = new ArrayList<>(); public final List<Change> changes = new ArrayList<>(); public final List<String> log = new ArrayList<>();
    /** Whose turn it isn't yet, when each place was last fought over, and who's still sour about what. */
    private final Map<String, Double> next = new HashMap<>(), fought = new HashMap<>(), sour = new HashMap<>();
    /** Where somebody works now, and where they hung about before. */
    private final Map<Long, String[]> posts = new HashMap<>(), before = new HashMap<>();
    private double looked = -1; private long hour = Long.MIN_VALUE;
    /** For the checks: no waiting about, no luck. */
    public boolean eager;
    public Turf(Rpg g, City city) { this.g = g; this.city = city; }

    public Change last() { return changes.isEmpty() ? null : changes.getLast(); }
    public boolean busy(long who) { for (Move m : moves) if (m.crew.contains(who)) return true; return false; }
    private double roll(long a, long b) { return g.roll(a * 31 + (long) (g.state.minutes / 60), (int) (b ^ city.elapsed.salt)); }

    public void update() {
        if (!city.trade.away) { if (g.time < looked) return; looked = g.time + .5; }
        if (city.compounds.sites.isEmpty()) return;
        for (Move m : List.copyOf(moves)) go(m);
        long h = (long) Math.floor(g.state.minutes / 60); if (h == hour && !eager) return; hour = h;
        for (var o : city.roles.orgs.values()) if (o.template.syndicate() && city.ledger.has(o.treasury)) think(o);
    }

    // ------------------------------------------------------------------ making their minds up
    private void think(Roles.Org o) {
        double now = g.state.minutes; for (Move m : moves) if (m.org.equals(o.id)) return;
        // they don't all wake up on Monday with the same idea
        if (!next.containsKey(o.id)) next.put(o.id, now + 180 + 1440 * roll(o.id.hashCode(), 5));
        if (!eager && (now < next.get(o.id) || city.contracts.moved(o.id))) return;
        double h = g.state.hourOfDay(); boolean day = h >= 9 && h < 21, night = h >= 21 || h < 4;
        if (day) { Site s = pick(o, false); if (s != null && (eager || roll(o.id.hashCode(), 11) < .35)) { send(o, s, false); return; } }
        if (!night) return; for (Move m : moves) if (m.hit) return;   // one war at a time
        Site s = pick(o, true); if (s == null) return;
        boolean owed = now - sour.getOrDefault(o.id + ">" + org(s.op.operator), -1e9) < GRUDGE;
        if (eager || roll(o.id.hashCode(), 17) < (owed ? .25 : .08)) send(o, s, true);
    }
    /** The best place for them, or null: near what's theirs, room for what they do, and they can pay for it. */
    private Site pick(Roles.Org o, boolean hit) {
        List<Npc> free = free(o, hit); if (free.size() < LEAST) return null;
        double now = g.state.minutes; Site best = null; double top = -1e9; float hx = 0, hz = 0; for (Npc n : free) { hx += n.x / free.size(); hz += n.z / free.size(); }
        for (Site s : city.compounds.sites) {
            if (!s.fitted || place(s) == null || trade(o.template, s) == null || !eager && now - fought.getOrDefault(s.id, -1e9) < SORE) continue;
            boolean taken = s.op != null && s.op.life != Life.WITHDRAWN; boolean claimed = false; for (Move m : moves) claimed |= m.site == s; if (claimed || taken != hit) continue;
            int in = 0; if (hit) { if (s.op.operator == null || s.op.operator == o.template || s.op.life != Life.OPERATING || s.op.hit != null && s.op.hit.step != Hit.Step.OVER || s.op.raid != null) continue; in = working(s.op); if (in >= Math.min(MOST, free.size())) continue; }
            if (city.compounds.price(city.compounds.opening(trade(o.template, s))) > city.ledger.balance(o.treasury) / 2) continue;
            double score = -Math.hypot(s.cx() - hx, s.cz() - hz) / 60 - in + roll(s.id.hashCode(), o.id.hashCode()) * 2; if (score > top) { top = score; best = s; }
        }
        return best;
    }
    /** What they'd do in there, or null if it's no use to them. */
    private String trade(Roles.Role who, Site s) {
        for (Activity a : city.compounds.activities.values()) if (city.compounds.owner(a) == who && city.compounds.fits(s, a) && !city.compounds.opening(a.id()).isEmpty()) return a.id();
        return null;
    }
    private int working(Operation op) { int k = 0; for (long id : op.staff) if (g.actor(id) instanceof Npc n && fit(n) && (n.routine == null || n.routine.onShift(g.state.hourOfDay()))) k++; return k; }
    private boolean fit(Npc n) { return n.alive && !city.recovery.isDowned(n) && !g.law.inCustody(n); }
    /** Nothing on tonight. The boss never goes, somebody always stays behind, and a man with tables to wait waits tables. */
    private List<Npc> free(Roles.Org o, boolean hit) {
        List<Npc> loose = new ArrayList<>(), spare = new ArrayList<>(); Map<Operation, Integer> left = new HashMap<>();
        for (long id : o.members) {
            if (id == city.me || !(g.actor(id) instanceof Npc n) || !fit(n) || n.routine == null || n.fightTarget != 0 || n.hp < n.maxHp() * .7f) continue;
            var m = city.roles.crew(id); if (m == null || m.role != o.template || m.suspended || m.rank >= 3) continue;
            if (id == o.leader || busy(id) || city.rackets.busy(id) || city.events.housebreak != null && city.events.housebreak.busy(id) || city.grub.running(id) || city.streetSales.of(id) != null || dark.econ.Trade.worksAt(n, n.routine.postPlace)) continue;
            Operation op = city.compounds.of(id); if (n.duty != null && (op == null || n.duty.incident != op.id)) continue;
            if (op == null) loose.add(n); else if (op.mood == Mood.ROUTINE && (op.job == null || op.job.worker != id) && left.merge(op, 1, Integer::sum) > (hit ? KEEP - 1 : KEEP)) spare.add(n);
        }
        loose.sort(Comparator.comparingInt(n -> city.roles.crew(n.id).rank)); for (int i = 0; i < HOME && !loose.isEmpty() && !hit; i++) loose.removeLast();
        loose.addAll(spare); return loose;
    }

    // ------------------------------------------------------------------ getting there
    private void send(Roles.Org o, Site s, boolean hit) {
        double now = g.state.minutes; List<Npc> go = free(o, hit); go = go.subList(0, Math.min(MOST, go.size()));
        Move m = new Move(g.state.newEntityId(), o.id, o.template, s, trade(o.template, s), hit, now);
        for (Npc n : go) { m.crew.add(n.id); m.due.put(n.id, now + Math.hypot(n.x - s.cx(), n.z - s.cz()) / PACE); }
        moves.add(m); note((hit ? "going after " : "sending people to ") + name(s) + ", " + go.size() + " of them", o.id);
    }
    /** Shoulder to shoulder outside the front, further off if it's trouble they're after. */
    private float[] spot(Move m, int i) {
        var w = m.site.ways.getFirst(); float[] a = city.compounds.outside(m.site, w, 1), b = city.compounds.outside(m.site, w, m.hit ? 13 : 3.5f); float dx = b[0] - a[0], dz = b[1] - a[1], l = Math.max(.1f, (float) Math.hypot(dx, dz)), k = (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * 1.3f;
        return new float[]{b[0] - dz / l * k, b[1] + dx / l * k};
    }
    private void go(Move m) {
        double now = g.state.minutes; Site s = m.site; if (m.fighting) { fight(m); return; }
        boolean taken = s.op != null && s.op.life != Life.WITHDRAWN; if (taken != m.hit) { if (taken) off(m, "somebody beat them to it"); else m.hit = false; }   // it emptied out on its own? Even better
        List<Npc> here = new ArrayList<>(); int i = -1, coming = 0;
        for (long id : m.crew) {
            i++; if (!(g.actor(id) instanceof Npc n) || !fit(n)) continue; coming++;
            if (!n.loaded || city.trade.away) { if (now >= m.due.getOrDefault(id, now)) here.add(n); continue; }
            float[] at = spot(m, i); if (Math.hypot(n.x - at[0], n.z - at[1]) < 3) here.add(n);
            if (n.fightTarget != 0 || n.reacting || n.fearOf != 0 || n.duty != null && n.duty.incident != m.id && (city.compounds.of(id) == null || n.duty.incident != city.compounds.of(id).id)) continue;
            String why = m.hit ? HITTING : MOVING; if (n.duty != null && n.duty.why.equals(why)) { n.duty.until = g.time + 600; continue; }
            n.duty = new Duty(Duty.Kind.EVENT, m.id, at[0], at[1], (float) Math.atan2(at[0] - s.cx(), at[1] - s.cz()), false, g.time + 600, why); n.duty.within = 1.2f; n.nextThink = 0;
        }
        if (coming < LEAST) { off(m, "not enough of them left"); return; }
        if (here.size() < coming && now - m.since < STRAGGLE) return;
        if (here.size() < LEAST) { off(m, "half of them never showed"); return; }
        if (m.hit) start(m, here); else open(m, here);
    }
    private void off(Move m, String why) {
        moves.remove(m); for (long id : m.crew) if (g.actor(id) instanceof Npc n && n.duty != null && n.duty.incident == m.id) { n.duty = null; n.nextThink = 0; }
        next.put(m.org, g.state.minutes + REST / 2); note("called off " + name(m.site) + ": " + why, m.org);
    }

    // ------------------------------------------------------------------ taking it off somebody
    private void start(Move m, List<Npc> here) {
        Operation op = m.site.op; double now = g.state.minutes; m.theirs = List.copyOf(op.staff); fought.put(m.site.id, now); sour.put(org(op.operator) + ">" + m.org, now);
        boolean seen = !city.trade.away && here.stream().anyMatch(n -> n.loaded);
        if (seen) { for (Npc n : here) n.duty = null; String no = city.compounds.raid(m.site, here); if (no != null) { off(m, no); return; } m.fighting = true; note("kicked off at " + name(m.site), m.org); return; }
        // nobody there to see it, so nobody dies of it: same as the Family's street fights
        double us = here.size(), them = working(op); boolean won = roll(m.id, 23) < Math.clamp(us / (us + 1.3 * them), .1, .85); Role from = op.operator;
        city.compounds.settled(op, won); if (!won) { next.put(m.org, now + 2 * SORE); off(m, "got run off by the people in there"); return; }
        note("took " + name(m.site) + " off " + from, m.org); m.hit = false; lost = from; open(m, here); lost = null;
    }
    private void fight(Move m) {
        Operation op = m.site.op; if (op != null && op.hit != null && op.hit.step != Hit.Step.OVER) return;
        // over. they hang on outside till it's clear who's left holding the keys
        if (op != null && op.life != Life.WITHDRAWN) { if (op.mood == Mood.ROUTINE || g.state.minutes - m.since > STRAGGLE * 2) { next.put(m.org, g.state.minutes + SORE); off(m, "it didn't work"); } return; }
        lost = op == null ? null : op.operator; List<Npc> up = new ArrayList<>(); for (long id : m.crew) if (g.actor(id) instanceof Npc n && fit(n)) up.add(n);
        if (up.size() < 2) off(m, "won it and nobody left to stand in it"); else open(m, up); lost = null;
    }
    private Role lost;

    // ------------------------------------------------------------------ the keys
    private void open(Move m, List<Npc> here) {
        var o = city.roles.orgs.get(m.org); Site s = m.site; double now = g.state.minutes; Map<Npc, Operation> was = new HashMap<>();
        if (city.raids.now != null && city.raids.now.phase != Raids.Phase.DONE && city.raids.now.holds(s.cx(), s.cz())) { off(m, "it's crawling with police"); return; }
        var goods = city.compounds.goods(city.compounds.opening(m.primary), m.who); long cost = city.compounds.price(city.compounds.opening(m.primary));
        if (cost > city.ledger.balance(o.treasury) / 2) { off(m, "can't afford to fill it"); return; }
        for (Npc n : here) { Operation op = city.compounds.of(n.id); if (op != null) { was.put(n, op); op.staff.remove(n.id); } }
        String no = city.compounds.commission(s, m.who, m.primary, List.of(), here, goods);
        if (no != null) { was.forEach((n, op) -> op.staff.add(n.id)); off(m, no); return; }
        if (cost > 0) city.ledger.transfer(o.treasury, "ext:market", cost, "opening stock: " + name(s), city.ledger.newEvent());
        for (ItemStack i : goods) g.state.mint(i.def, i.amount);
        int k = 0; for (Npc n : here) { before.putIfAbsent(n.id, new String[]{n.routine.postPlace, n.routine.postPoint}); post(n, place(s), "p" + k++); if (n.duty != null && n.duty.incident == m.id) { n.duty = null; n.nextThink = 0; } }
        for (long id : m.crew) if (g.actor(id) instanceof Npc n && n.duty != null && n.duty.incident == m.id) n.duty = null;
        moves.remove(m); next.put(m.org, now + REST); changes.add(new Change(now, s.id, name(s), m.who, lost)); if (changes.size() > 40) changes.removeFirst(); if (lost != null) city.adversaries.takeover(name(s), m.who, lost, here, m.theirs);
        g.state.commit("TurfTaken", here.getFirst().id, s.op.id, DevCity.CITY, 0, m.org + " " + s.id + (lost == null ? "" : " from " + org(lost))); note("opened " + name(s) + " with " + here.size() + ", $" + cost + " of stock", m.org);
    }
    private void post(Npc n, String place, String point) {
        var p = DevCity.placeOrNull(place); if (p == null || !p.has(point)) return; float[] at = p.point(point); var r = n.routine; r.postPlace = place; r.postPoint = point; r.postX = at[0]; r.postY = at[1]; r.postZ = at[2]; posts.put(n.id, new String[]{place, point});
    }
    /** The place is finished: everybody goes back to wherever they used to hang about, or where the rest of the crew does. */
    void out(Operation op) {
        String[] hang = city.compounds.hangout(op.operator);
        for (long id : op.staff) if (g.actor(id) instanceof Npc n && n.routine != null) { String[] b = before.remove(id); if (b == null || b[0].equals(place(op.site))) b = hang; if (b != null) post(n, b[0], b[1]); if (n.duty != null && n.duty.incident == op.id) n.duty = null; }
    }

    // ------------------------------------------------------------------ odds and ends
    private String place(Site s) { return city.compounds.placeOf(s.id); }
    public static String org(Role r) { return r == null ? "" : r.name().toLowerCase(Locale.ROOT); }
    private String name(Site s) { return s.plan.name(); }
    private void note(String what, String org) { log.add(String.format(Locale.ROOT, "day %.1f %s %s", g.state.minutes / 1440, org, what)); if (log.size() > 200) log.removeFirst(); }

    public Map<String, Object> save() {
        List<Object> p = new ArrayList<>(), c = new ArrayList<>(); posts.forEach((id, a) -> { String[] b = before.get(id); p.add(b == null ? List.of(id, a[0], a[1]) : List.of(id, a[0], a[1], b[0], b[1])); });
        for (Change x : changes) c.add(List.of(x.minutes, x.site, x.name, x.to.name(), x.from == null ? "" : x.from.name()));
        return Map.of("next", new LinkedHashMap<>(next), "fought", new LinkedHashMap<>(fought), "sour", new LinkedHashMap<>(sour), "posts", p, "changes", c);
    }
    /** Anybody on the way somewhere when it was saved thinks again. */
    public void load(Map<String, Object> m) {
        moves.clear(); changes.clear(); posts.clear(); before.clear(); hour = Long.MIN_VALUE; looked = -1;
        for (var e : Map.of("next", next, "fought", fought, "sour", sour).entrySet()) { e.getValue().clear(); Data.obj(m, e.getKey()).forEach((k, v) -> e.getValue().put(k, ((Number) v).doubleValue())); }
        for (Object o : Data.raw(m, "posts")) { List<?> l = (List<?>) o; long id = ((Number) l.get(0)).longValue(); if (l.size() > 4) before.put(id, new String[]{l.get(3).toString(), l.get(4).toString()}); if (g.actor(id) instanceof Npc n && n.routine != null) post(n, l.get(1).toString(), l.get(2).toString()); }
        for (Object o : Data.raw(m, "changes")) { List<?> l = (List<?>) o; changes.add(new Change(((Number) l.get(0)).doubleValue(), l.get(1).toString(), l.get(2).toString(), Role.parse(l.get(3).toString()), l.get(4).toString().isEmpty() ? null : Role.parse(l.get(4).toString()))); }
    }
}
