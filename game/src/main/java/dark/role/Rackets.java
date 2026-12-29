package dark.role;

import dark.City;
import dark.Data;
import dark.econ.*;
import dark.role.Roles.Role;
import dark.world.DevCity;
import java.nio.charset.StandardCharsets;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.ui.Dialog;

/**
 * Hoodie: protection. Somebody walks into a shop, says what a shame it would be, and comes back every week for the envelope.
 * The money's out of the shop's own till and in his pocket until he's walked it home, so you can rob him for it.
 * Say no, pay late, ring the police: all three happen, and all three cost somebody. Nobody pays because a marker on a map says so.
 * <p>What it costs: small shops get bled and big ones barely notice, about 40% of profit against 2% (Balletta and Lavezzi, on Sicily).
 * David, every word they say is yours: topics start with racket. in data/talk. No line, they just stand there and look at you.
 */
public final class Rackets {
    public static final String VISIT = "seeing somebody about a payment", HOME = "bringing the envelope back";
    public enum State { ASKED, PAYING, REFUSED, OVER }
    public enum Why { ASK, COLLECT, LEAN }
    /** What one crew's like about it. */
    public record Style(double period, int asks, double factor, int patience, double nerve, double walkin, long home) {}
    /** One place paying one crew, or not. "you" is the player at home, with no shop to lean on. */
    public static final class Racket {
        public final long id; public final Role crew; public final String place; public long weekly, paid; public State state = State.ASKED; public double since, due, lastPaid = -1; public int missed, leaned; public String last = "";
        Racket(long id, Role crew, String place, long weekly, double since) { this.id = id; this.crew = crew; this.place = place; this.weekly = weekly; this.since = since; }
        public boolean live() { return state != State.OVER; }
    }
    /** Somebody on his way, or on his way back with it. */
    public static final class Visit { public final Racket r; public final long who; public final Why why; public boolean back; public long cash; double due, since, there = -1; Visit(Racket r, long who, Why why, double now) { this.r = r; this.who = who; this.why = why; since = now; } }
    private static final double PACE = 4, LATE = 180, COOL = 7 * 1440;

    private final Rpg g; private final City city;
    public final List<Racket> rackets = new ArrayList<>(); public final List<Visit> visits = new ArrayList<>(); public final List<String> log = new ArrayList<>();
    private final Map<Role, Style> styles = new EnumMap<>(Role.class); private final Map<Role, Double> next = new EnumMap<>(Role.class);
    /** What each shop had taken when we last wrote it down, a week of it. */
    private final Map<String, Deque<double[]>> books = new HashMap<>();
    private double looked = -1; private long hour = Long.MIN_VALUE; public boolean eager;

    public Rackets(Rpg g, City city) {
        this.g = g; this.city = city;
        try (var in = Rackets.class.getResourceAsStream("/data/rackets.json")) {
            var m = Data.obj(astratto.util.Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8)), "crews");
            for (String k : m.keySet()) { var o = Data.obj(m, k); styles.put(Role.parse(k), new Style(Data.num(o, "period", 7), (int) Data.lng(o, "asks", 2), Data.num(o, "factor", 1), (int) Data.lng(o, "patience", 2), Data.num(o, "nerve", .6), Data.num(o, "walkin", 2), Data.lng(o, "home", 0))); }
        } catch (java.io.IOException e) { throw new IllegalStateException("data/rackets.json: " + e.getMessage(), e); }
    }
    private double roll(long a, long b) { return g.roll(a * 37 + (long) (g.state.minutes / 60), (int) (b ^ city.elapsed.salt)); }
    public boolean busy(long who) { for (Visit v : visits) if (v.who == who) return true; return false; }
    public Racket at(String place) { for (Racket r : rackets) if (r.live() && r.place.equals(place)) return r; return null; }

    // ------------------------------------------------------------------ what it's worth
    /** A week's takings, going by the last seven days. Not open long enough to know: a tenth of what's in the bank. */
    public long takings(Stores.Store s) {
        var q = books.get(s.id); double now = g.state.minutes; if (q == null || q.isEmpty() || now - q.getFirst()[0] < 1440) return city.ledger.balance(s.account) / 10;
        return Math.round((s.revenue - q.getFirst()[1]) * 10080 / (now - q.getFirst()[0]));
    }
    /** The going rate: 40% of a small shop's profit, down to 2% of a big one's. Three tenths of what's taken counts as profit. */
    public static double rate(double weeklyProfit) { return Math.clamp(.4 * Math.pow(400 / Math.max(400, weeklyProfit), .75), .02, .4); }
    public long price(Stores.Store s, Style y) { double profit = takings(s) * .3; return Math.max(20, Math.round(profit * rate(profit) * y.factor / 5) * 5); }

    // ------------------------------------------------------------------ the hour
    public void update() {
        if (!city.trade.away) { if (g.time < looked) return; looked = g.time + .5; }
        for (Visit v : List.copyOf(visits)) go(v);
        long h = (long) Math.floor(g.state.minutes / 60); if (h == hour && !eager) return; hour = h; double now = g.state.minutes;
        if (h % 24 == 3) for (var s : city.stores.stores.values()) { var q = books.computeIfAbsent(s.id, k -> new ArrayDeque<>()); if (q.isEmpty() || now - q.getLast()[0] > 1000) q.add(new double[]{now, s.revenue}); while (q.size() > 8) q.removeFirst(); }
        for (var o : city.roles.orgs.values()) { Style y = styles.get(o.template); if (y != null && city.ledger.has(o.treasury)) think(o, y, now); }
    }
    private void think(Roles.Org o, Style y, double now) {
        if (!next.containsKey(o.template)) next.put(o.template, now + 600 + 2880 * roll(o.id.hashCode(), 3));
        int mine = 0; for (Racket r : rackets) if (r.crew == o.template && r.live()) {
            mine++; if (out(r)) continue; Why why = r.state == State.REFUSED || r.missed >= y.patience ? Why.LEAN : r.state == State.PAYING ? Why.COLLECT : Why.ASK;
            if (now < r.due && !eager || !hours(r, why)) continue; send(o, r, why); return;   // one at a time, they've got other things on
        }
        if (mine >= y.asks || now < next.get(o.template) && !eager) return;
        String at = pick(o, y); if (at == null) return; next.put(o.template, now + y.walkin * 1440);
        var s = city.stores.get(at); Racket r = new Racket(g.state.newEntityId(), o.template, at, s == null ? y.home : price(s, y), now); r.due = now; rackets.add(r); note(r, "wants $" + r.weekly + " a week");
    }
    private boolean out(Racket r) { for (Visit v : visits) if (v.r == r) return true; return false; }
    private boolean mine(Racket r) { var s = city.stores.get(r.place); return r.place.equals("you") || s != null && s.manager == city.me; }
    /** You ask and collect over the counter. You lean on somebody when he's shut. */
    private boolean hours(Racket r, Why why) { double h = g.state.hourOfDay(); return why == Why.LEAN ? h >= 21 || h < 4 : mine(r) ? h >= 10 && h < 21 : city.trade.open(r.place) && city.trade.serving(r.place); }
    /** Close to what's theirs, not already spoken for, and never a place they run themselves. */
    private String pick(Roles.Org o, Style y) {
        List<float[]> ours = new ArrayList<>(); for (var s : city.compounds.sites) if (s.op != null && s.op.operator == o.template && s.op.life != Compounds.Life.WITHDRAWN) ours.add(new float[]{s.cx(), s.cz()});
        String[] hang = city.compounds.hangout(o.template); if (hang != null && DevCity.placeOrNull(hang[0]) != null) { float[] p = DevCity.place(hang[0]).point(hang[1]); ours.add(new float[]{p[0], p[2]}); } if (ours.isEmpty()) return null;
        String best = null; double top = -1e9; double now = g.state.minutes;
        for (var s : city.stores.stores.values()) {
            float[] p = s.machine() ? null : Trade.till(s.id); if (p == null || at(s.id) != null || s.id.equals(o.affiliation) || cool(s.id, o.template, now) || s.manager == city.me && ours(o)) continue;
            boolean front = false; for (var x : city.roles.orgs.values()) if (city.compounds.hangout(x.template) instanceof String[] h && h[0].equals(s.id)) front = true;   /* nobody sells protection to the people selling protection */ for (long id : o.members) if (g.actor(id) instanceof Npc n && Trade.worksAt(n, s.id)) front = true; if (front) continue;
            double d = 1e9; for (float[] q : ours) d = Math.min(d, Math.hypot(q[0] - p[0], q[1] - p[2])); double score = -d / 80 + Math.log10(Math.max(10, takings(s))) + roll(s.id.hashCode(), o.id.hashCode()); if (score > top) { top = score; best = s.id; }
        }
        // no shop of your own, but you live round the corner from them
        if (y.home > 0 && !ours(o) && at("you") == null && !cool("you", o.template, now) && city.stores.get("storefront") == null && home() != null && roll(o.id.hashCode(), 41) < .3) for (float[] q : ours) if (Math.hypot(q[0] - home()[0], q[1] - home()[2]) < 140) return "you";
        return best;
    }
    private float[] home() { var u = city.leases.home(city.me); return u == null ? null : u.spawn; }
    private boolean ours(Roles.Org o) { return o.members.contains(city.me) || city.roles.has(city.me, Role.LAW_ENFORCEMENT); }
    private boolean cool(String place, Role crew, double now) { for (Racket r : rackets) if (!r.live() && r.place.equals(place) && r.crew == crew && now - r.since < COOL) return true; return false; }

    // ------------------------------------------------------------------ the walk
    private void send(Roles.Org o, Racket r, Why why) {
        Npc best = null; double bd = 1e9; float[] to = to(r); if (to == null) { over(r, "nobody there any more"); return; }
        for (long id : o.members) if (id != city.me && id != o.leader && g.actor(id) instanceof Npc n && n.alive && n.routine != null && n.fightTarget == 0 && !g.law.inCustody(n) && !city.recovery.isDowned(n) && !busy(id) && !city.turf.busy(id) && (city.events.housebreak == null || !city.events.housebreak.busy(id)) && !city.grub.running(id) && city.streetSales.of(id) == null && !Trade.worksAt(n, n.routine.postPlace) && (n.duty == null || city.compounds.of(id) != null && n.duty.incident == city.compounds.of(id).id)) { double d = Math.hypot(n.x - to[0], n.z - to[2]) + (n.routine.onShift(g.state.hourOfDay()) ? 0 : 300); if (d < bd) { bd = d; best = n; } }
        if (best == null) return; Visit v = new Visit(r, best.id, why, g.state.minutes); v.due = g.state.minutes + Math.hypot(best.x - to[0], best.z - to[2]) / PACE; visits.add(v);
    }
    private float[] to(Racket r) { return mine(r) ? new float[]{g.player.x, g.player.y, g.player.z} : Trade.till(r.place); }
    private float[] base(Npc n, Role crew) {
        var op = city.compounds.of(n.id); if (op == null) for (var s : city.compounds.sites) if (s.op != null && s.op.operator == crew && s.op.life == Compounds.Life.OPERATING) { op = s.op; break; }
        if (op != null) { float[] a = city.compounds.outside(op.site, op.site.ways.getFirst(), 2.5f); return new float[]{a[0], op.site.floor, a[1]}; }
        String[] h = city.compounds.hangout(crew); return h == null || DevCity.placeOrNull(h[0]) == null ? new float[]{n.postX, n.postY, n.postZ} : DevCity.place(h[0]).point(h[1]);
    }
    private void go(Visit v) {
        double now = g.state.minutes; Npc n = g.actor(v.who) instanceof Npc x ? x : null;
        if (n == null || !n.alive || g.law.inCustody(n) || city.recovery.isDowned(n)) { end(v, n, v.cash > 0 ? "never made it back with it" : "never got there"); v.r.due = now + 1440; return; }
        if (now - v.since > LATE * (v.back ? 2 : 1)) { if (v.back) bank(v, n); else { v.r.due = now + 600; end(v, n, "gave up waiting"); } return; }
        float[] at = v.back ? base(n, v.r.crew) : to(v.r); if (at == null) { end(v, n, "nobody there any more"); over(v.r, "closed"); return; }
        boolean me = !v.back && mine(v.r) && v.why != Why.LEAN;
        if (n.loaded && !city.trade.away) {
            if (n.fightTarget != 0 || n.reacting || n.fearOf != 0) return; float near = me ? 2.4f : v.back ? 3 : 2.2f; if (v.why == Why.LEAN && !v.back) near = 9;
            if (Math.hypot(n.x - at[0], n.z - at[2]) > near) {
                String why = v.back ? HOME : VISIT; if (n.duty != null && n.duty.incident != v.r.id && (city.compounds.of(n.id) == null || n.duty.incident != city.compounds.of(n.id).id)) return;   // the police want a word first
                if (n.duty == null || !n.duty.why.equals(why) || Math.hypot(n.duty.x - at[0], n.duty.z - at[2]) > 1) { n.duty = new Duty(Duty.Kind.EVENT, v.r.id, at[0], at[1], at[2], false, g.time + 600, why); n.duty.within = near * .7f; n.nextThink = 0; } n.duty.until = g.time + 600; return;
            }
        } else if (now < v.due || me) return;   // he won't do your talking for you while you're asleep
        if (v.back) bank(v, n); else if (me) face(v, n); else if (v.why == Why.LEAN) lean(v, n); else counter(v, n);
    }
    private void end(Visit v, Npc n, String what) { visits.remove(v); if (what != null) note(v.r, (n == null ? "somebody" : n.name) + " " + what); if (n != null && n.duty != null && n.duty.incident == v.r.id) { n.duty = null; n.nextThink = 0; } }
    /** Turns round and walks it home. */
    private void home(Visit v, Npc n) { float[] b = base(n, v.r.crew); v.back = true; v.since = g.state.minutes; v.due = v.since + Math.hypot(n.x - b[0], n.z - b[2]) / PACE; }
    private void bank(Visit v, Npc n) {
        long got = Math.min(v.cash, city.money.pocketOf(n.id)); var o = org(v.r.crew); if (got > 0 && o != null) city.ledger.transfer(Money.pocket(n.id), o.treasury, got, "protection: " + v.r.place, city.ledger.newEvent());
        end(v, n, "brought back $" + got + (got < v.cash ? " of $" + v.cash : ""));
    }
    private Roles.Org org(Role r) { for (var o : city.roles.orgs.values()) if (o.template == r) return o; return null; }

    // ------------------------------------------------------------------ over the counter
    private void counter(Visit v, Npc n) {
        Racket r = v.r; double now = g.state.minutes; Style y = styles.get(r.crew); var s = city.stores.get(r.place); Npc k = keeper(r.place); if (!hours(r, v.why)) { r.due = now + 600; end(v, n, null); return; }
        if (v.why == Why.ASK) {
            say(n, k, "racket.ask", r); boolean yes = roll(r.id, 7) < y.nerve - (k == null ? 0 : .3 * (dark.social.Temperament.of(k).bravery.factor - .5)); if (yes) { r.state = State.PAYING; r.since = now; note(r, "said yes"); say(k, n, "racket.yes", r); take(v, n, s, k); }
            else { r.state = State.REFUSED; r.since = now; r.due = now + 1440; note(r, "said no"); say(k, n, "racket.no", r); if (roll(r.id, 13) < .25) tell(r, n, k); else end(v, n, null); }
        } else take(v, n, s, k);
    }
    /** Nobody shuts a shop over an envelope: they keep two days' takings back, or come up short and say so. */
    private void take(Visit v, Npc n, Stores.Store s, Npc k) {
        Racket r = v.r; double now = g.state.minutes; Style y = styles.get(r.crew); long due = Math.max(5, Math.round(r.weekly * y.period / 7)); r.due = now + y.period * 1440;
        if (city.ledger.balance(s.account) - Math.max(100, takings(s) / 4) < due) { r.missed++; note(r, "couldn't pay, " + r.missed + " missed"); say(k, n, "racket.short", r); end(v, n, null); return; }
        if (!city.ledger.transfer(s.account, Money.pocket(n.id), due, "protection: " + r.crew.name().toLowerCase(Locale.ROOT), city.ledger.newEvent())) { end(v, n, null); return; }
        s.reconcileDrawer(city.ledger.balance(s.account)); r.paid += due; r.lastPaid = now; r.missed = 0; v.cash = due; note(r, "paid $" + due + " to " + n.name); say(n, k, "racket.collect", r); g.state.commit("RacketPaid", n.id, r.id, DevCity.CITY, due, r.place);
        r.weekly = Math.max(20, Math.min(price(s, y), Math.round(r.weekly * 1.1)));   // it goes with what the shop makes, and never jumps
        home(v, n);
    }
    private Npc keeper(String shop) { var s = city.stores.get(shop); var p = Trade.till(shop); for (Npc n : g.npcs) if (n.alive && n.loaded && n.routine != null && (Trade.worksAt(n, shop) || s != null && s.clerk == n.id) && p != null && Math.hypot(n.x - p[0], n.z - p[2]) < 12) return n; return null; }
    private void say(Npc n, rpg.actor.Actor to, String topic, Racket r) {
        if (n == null || !n.loaded || city.trade.away || n.speech != null) return; var s = city.stores.get(r.place);
        String l = city.banter.line(topic, n, city.banter.facts(n, to).with("racket", r.crew.name().toLowerCase(Locale.ROOT)).with("amount", "$" + Math.max(5, Math.round(r.weekly * styles.get(r.crew).period / 7))).with("shop", s == null ? "place" : s.name).with("missed", r.missed), false); if (l != null) g.ai.say(n, l);
    }

    // ------------------------------------------------------------------ after dark
    /** A window, not a person. Then the shopkeeper sleeps on it. */
    private void lean(Visit v, Npc n) {
        Racket r = v.r; double now = g.state.minutes; Style y = styles.get(r.crew); r.leaned++; r.missed = 0; r.due = now + 720; say(n, null, "racket.lean", r); boolean broke = window(r, n); g.state.commit("RacketThreat", n.id, r.id, DevCity.CITY, 0, r.place);
        note(r, n.name + (broke ? " put a window in" : " left a message on the door"));
        if (mine(r)) { r.state = State.ASKED; city.phone.message(null, "Unknown", "Shame about the window. We'll come by again."); end(v, n, null); if (r.leaned >= 3) over(r, "gave up on you"); return; }
        double d = roll(r.id, 29); if (d < y.nerve) { r.state = State.PAYING; r.since = now; note(r, "changed their mind"); end(v, n, null); } else if (d < y.nerve + .2) tell(r, n, null); else { r.state = State.REFUSED; end(v, n, null); if (r.leaned >= 2) over(r, "wouldn't budge"); }
    }
    private boolean window(Racket r, Npc n) {
        if (!n.loaded || city.trade.away || g.glass == null) return false; var p = DevCity.placeOrNull(r.place.equals("storefront") ? "commercial" : r.place); if (p == null) return false; int fy = (int) Math.floor(n.y); int[] best = null; double bd = 16;
        for (int x = p.x0; x <= p.x1; x++) for (int z = p.z0; z <= p.z1; z++) for (int h = 1; h < 3; h++) if (rpg.world.Blocks.glass(g.vox.block(x, fy + h, z))) { double d = Math.hypot(x + .5 - n.x, z + .5 - n.z); if (d < bd) { bd = d; best = new int[]{x, fy + h, z}; } }
        if (best == null) return false; float dx = best[0] + .5f - n.x, dz = best[2] + .5f - n.z, l = Math.max(.1f, (float) Math.hypot(dx, dz)); g.glass.shatter(best[0], best[1], best[2], best[0] + .5f, best[1] + .5f, best[2] + .5f, dx / l, .1f, dz / l, 1.4f, n); return true;
    }
    /** Somebody rang it in. The case has a face on it, and the crew stays away for a week. */
    private void tell(Racket r, Npc n, Npc k) {
        long id = city.enforcement.newIncidentId("EXTORTION", n.id); float[] p = to(r); city.enforcement.incident(id, "EXTORTION", n, p[0], p[2]); city.enforcement.report(id, k == null ? "Shopkeeper" : k.name, n.id, null, .7f, .8f);
        for (Visit v : List.copyOf(visits)) if (v.r == r) end(v, n, null); over(r, "went to the police");
    }
    private void over(Racket r, String why) { r.state = State.OVER; r.since = g.state.minutes; note(r, "finished: " + why); g.state.commit("RacketOver", 0, r.id, DevCity.CITY, 0, r.place + ": " + why); }

    // ------------------------------------------------------------------ your turn
    private void face(Visit v, Npc n) {
        Racket r = v.r; if (v.there < 0) { v.there = g.time; say(n, g.player, v.why == Why.ASK ? "racket.ask" : "racket.you", r); city.notices.post(n.name + " wants a word"); }
        if (g.time - v.there < 60) return; r.missed++; r.due = g.state.minutes + 1440; if (r.state == State.ASKED && r.missed > 1) r.state = State.REFUSED; note(r, "you never answered"); end(v, n, null);
    }
    /** What there is to say about it, to the one collecting or to a cop. */
    public void talk(Dialog d, Npc n) {
        for (Visit v : List.copyOf(visits)) if (v.who == n.id && !v.back && mine(v.r) && v.why != Why.LEAN) {
            Racket r = v.r; Style y = styles.get(r.crew); long due = Math.max(5, Math.round(r.weekly * y.period / 7));
            d.closeChoice("Pay $" + due, () -> { if (!city.ledger.transfer(Money.pocket(city.me), Money.pocket(n.id), due, "protection", city.ledger.newEvent())) { city.notices.critical("Not enough cash"); return; } r.state = State.PAYING; r.missed = 0; r.paid += due; r.lastPaid = g.state.minutes; r.due = r.lastPaid + y.period * 1440; v.cash = due; note(r, "you paid $" + due); say(n, g.player, "racket.collect", r); home(v, n); });
            d.closeChoice("Next time", () -> { r.missed++; r.due = g.state.minutes + 1440; note(r, "you put them off"); say(n, g.player, "racket.late", r); end(v, n, null); });
            d.closeChoice("Refuse", () -> { r.state = State.REFUSED; r.due = g.state.minutes + 600; note(r, "you said no"); say(n, g.player, "racket.lost", r); end(v, n, null); });
        }
        if (n.watch()) for (Racket r : List.copyOf(rackets)) if (r.live() && mine(r) && (r.paid > 0 || r.leaned > 0 || r.state == State.REFUSED)) d.closeChoice("Report extortion", () -> { Npc x = null; for (long id : org(r.crew).members) if (id != org(r.crew).leader && g.actor(id) instanceof Npc q && q.alive) { x = q; break; } for (Visit v : visits) if (v.r == r && g.actor(v.who) instanceof Npc q) x = q; if (x != null) tell(r, x, null); city.notices.post("Report filed"); });
    }

    // ------------------------------------------------------------------ odds and ends
    private void note(Racket r, String what) { r.last = what; log.add(String.format(Locale.ROOT, "day %.1f %s at %s: %s", g.state.minutes / 1440, r.crew.name().toLowerCase(Locale.ROOT), r.place, what)); if (log.size() > 300) log.removeFirst(); }
    public Map<String, Object> save() {
        List<Object> l = new ArrayList<>(), b = new ArrayList<>(); for (Racket r : rackets) l.add(List.of(r.id, r.crew.name(), r.place, r.weekly, r.paid, r.state.name(), r.since, r.due, r.lastPaid, r.missed, r.leaned, r.last));
        books.forEach((k, q) -> { for (double[] x : q) b.add(List.of(k, x[0], x[1])); }); Map<String, Object> n = new LinkedHashMap<>(); next.forEach((k, v) -> n.put(k.name(), v)); return Map.of("rackets", l, "books", b, "next", n);
    }
    /** Whoever was carrying an envelope keeps it. Sue me. */
    public void load(Map<String, Object> m) {
        rackets.clear(); visits.clear(); books.clear(); next.clear(); hour = Long.MIN_VALUE; looked = -1;
        for (Object o : Data.raw(m, "rackets")) { List<?> l = (List<?>) o; Role c = Role.parse(l.get(1).toString()); if (c == null || !styles.containsKey(c)) continue; Racket r = new Racket(num(l, 0).longValue(), c, l.get(2).toString(), num(l, 3).longValue(), num(l, 6).doubleValue()); r.paid = num(l, 4).longValue(); r.state = State.valueOf(l.get(5).toString()); r.due = num(l, 7).doubleValue(); r.lastPaid = num(l, 8).doubleValue(); r.missed = num(l, 9).intValue(); r.leaned = num(l, 10).intValue(); r.last = l.get(11).toString(); rackets.add(r); }
        for (Object o : Data.raw(m, "books")) { List<?> l = (List<?>) o; books.computeIfAbsent(l.get(0).toString(), k -> new ArrayDeque<>()).add(new double[]{num(l, 1).doubleValue(), num(l, 2).doubleValue()}); }
        Data.obj(m, "next").forEach((k, v) -> next.put(Role.parse(k), ((Number) v).doubleValue()));
    }
    private static Number num(List<?> l, int i) { return (Number) l.get(i); }
}
