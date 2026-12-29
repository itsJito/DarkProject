package dark.ai;

import dark.City;
import dark.econ.Money;
import dark.item.CityItems;
import dark.life.Alcohol;
import dark.smart.Bar;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.AiSystem;
import rpg.ai.Npc;
import rpg.item.Items;
import rpg.objects.Furniture;

/** Simon: who goes out for one, who with, how many, and how they get home. Nobody's sent. Shift's over, there's money left, off they go. */
public final class Nightlife {
    public static final long SHIFT_PAY = 155;
    /** When people start turning up and when they're chucked out, and a sip every so often (s). */
    private static final double FROM = 16.4, LAST = 21.2, OUT = 21.7; private static final float SIP = 25; private static final int SIPS = 4;
    enum Phase { GO, WAIT, DRINK, HOME, SEE_HOME, SLEEP_OFF }
    private static final class Out { final int day; final double at; final String shop; long with; int want, had, sips; boolean noSeat, water; Phase phase = Phase.GO; String sku; double since, next, chat, dry; float open = .5f; Furniture seat; float[] stand; boolean done; Out(int day, double at, String shop) { this.day = day; this.at = at; this.shop = shop; } }
    /** One bar's day: what came in, what the drinks cost it, wages, faces, glasses. */
    public static final class Day { public long in, stock, wage, tips; public final Set<Long> guests = new HashSet<>(); public int drinks, cut; public long left() { return in - stock - wage; } }
    private final Map<Long, Out> outs = new HashMap<>();
    /** Who mixes where, since what day, and when a place that let him go might try again. */
    private final Map<String, Long> hired = new LinkedHashMap<>(); private final Map<String, Integer> since = new HashMap<>(), again = new HashMap<>();
    public final Map<String, TreeMap<Integer, Day>> books = new LinkedHashMap<>();
    /** Nights the place keeps the bar dark, by day of the week. It looks at its own books and decides. */
    public final Map<String, boolean[]> closed = new HashMap<>();
    public boolean open(String shop, int day) { boolean[] d = closed.get(shop); return bartender(shop) != null && (d == null || !d[Math.floorMod(day, 7)]); }
    private double[] rota(String shop, int slot) { boolean[] d = closed.get(shop); double[] r = new double[7]; for (int k = 0; k < 7; k++) r[Math.floorMod(k + slot, 7)] = d != null && d[k] ? -1 : 15.6; return r; }
    /** The week's over. Lost money? The worst nights go. Made a shift's pay on top? It tries one of them again. */
    private void review(String shop, dark.econ.Stores.Store s, Npc n) {
        long left = week(shop); var b = books.get(shop); boolean[] d = closed.computeIfAbsent(shop, k -> new boolean[7]); int shut = -1, again = -1; String did = "";
        while (left < 0) { shut = -1; long worst = 0; for (var e : b.entrySet()) { int k = Math.floorMod(e.getKey(), 7); if (e.getKey() > day() - 8 && e.getKey() < day() && !d[k] && e.getValue().left() < worst) { worst = e.getValue().left(); shut = k; } } if (shut < 0) break; d[shut] = true; left -= worst; did += " shut " + shut; }
        if (did.isEmpty() && left > SHIFT_PAY) { for (int k = 0; k < 7; k++) if (d[k] && again < 0) again = k; if (again >= 0) { d[again] = false; did = " tries " + again + " again"; } }
        int on = 0; for (boolean x : d) if (!x) on++; if (on == 0) { closed.remove(shop); sack(shop); this.again.put(shop, day() + 14); did = " no night pays, " + n.name + "'s out"; } else n.routine.rota = rota(shop, n.routine.slot);
        g.state.commit("BarReview", n.id, 0, DevCity.CITY, 0, s.name + ": $" + week(shop) + " on the week," + (did.isEmpty() ? " same again" : did)); if (trace) System.out.println("      (bar) " + s.name + " week $" + week(shop) + did);
    }
    public static boolean trace;
    /** Hoodie: shut till the damn thing pours a drink every time you order one. BAR=1 opens it, the checks need that. */
    public static final boolean ON = "1".equals(System.getenv("BAR"));
    private final Rpg g; private final City city; private double nextLook;
    public Nightlife(Rpg g, City city) { this.g = g; this.city = city; }

    private int day() { return (int) (g.state.minutes / 1440); }
    private double hour() { return g.state.hourOfDay(); }
    private double roll(Npc n, long k) { return g.roll(n.id + city.elapsed.salt, k); }
    private Day book(String shop) { var b = books.computeIfAbsent(shop, k -> new TreeMap<>()); while (b.size() > 14) b.pollFirstEntry(); return b.computeIfAbsent(day(), k -> new Day()); }

    // ------------------------------------------------------------------ the one behind it
    public Npc bartender(String shop) { return g.actor(hired.getOrDefault(shop, 0L)) instanceof Npc n && n.alive ? n : null; }
    private boolean on(String shop) { Npc n = bartender(shop); return n != null && n.routine != null && n.routine.working(hour()) && !g.law.inCustody(n) && !city.recovery.isDowned(n) && !city.roles.striking(n.id); }
    /** What his shift's worth: the going rate for the trade, and it goes in the bar's book. */
    long wage(Npc n, String shop, long usual) { if (!Objects.equals(hired.get(shop), n.id)) return usual; book(shop).wage += SHIFT_PAY; return SHIFT_PAY; }
    /** Once in a while: is there somebody to mix, can the place afford one, and did last week pay for him? */
    public void update() {
        for (var e : outs.entrySet()) { Out o = e.getValue(); if (o.done || o.sku == null || !(g.actor(e.getKey()) instanceof Npc n)) continue; if (!n.alive || !n.loaded || n.fightTarget != 0 || n.fearOf != 0 || n.ragdoll != 0 || n.restraint != 0) { n.inHand = null; o.sku = null; o.phase = Phase.HOME; o.since = g.time; } }   // that's his drink on the floor
        if (!ON) { for (String k : List.copyOf(hired.keySet())) sack(k); return; }
        if (g.state.minutes < nextLook && nextLook - g.state.minutes < 60) return; nextLook = g.state.minutes + 30;
        for (Bar b : city.smart.counters.bars) {
            var s = city.stores.get(b.shop); if (s == null) continue; Npc n = bartender(b.shop);
            if (n != null) { int from = since.getOrDefault(b.shop, day()); if (day() - from >= 7) { since.put(b.shop, day()); review(b.shop, s, n); } continue; }
            hired.remove(b.shop); if (day() < again.getOrDefault(b.shop, 0) || !city.ledger.has(s.account) || city.ledger.balance(s.account) < 7 * SHIFT_PAY) continue;
            Npc pick = null; double best = -1; for (Npc o : g.npcs) if (looking(o)) { double q = chatty(o) + .3 * roll(o, 77); if (q > best) { best = q; pick = o; } }
            if (pick != null) { employ(pick, b.shop); since.put(b.shop, day()); g.state.commit("Hired", 0, pick.id, DevCity.CITY, 0, pick.name + " behind the bar at " + s.name + ", $" + SHIFT_PAY + " a shift"); if (trace) System.out.println("      (bar) " + s.name + " takes on " + pick.name); }
        }
    }
    public long week(String shop) { long k = 0; var b = books.get(shop); if (b != null) for (var e : b.entrySet()) if (e.getKey() > day() - 8 && e.getKey() < day()) k += e.getValue().left(); return k; }
    /** Out of work, from here, and not the sort you'd keep away from the rum. */
    private boolean looking(Npc n) { Routine r = n.routine; return r != null && n.alive && !n.dummy && r.visitor == null && r.schedule == Routine.Schedule.IDLE && r.employer == null && r.home != null && !n.watch() && !n.soldier && Residents.IDS.containsValue(n.id) && city.roles.crew(n.id) == null && city.records.stars(n.id) == 0 && !g.law.inCustody(n) && !r.title.toLowerCase(Locale.ROOT).contains("retire") && dark.social.Temperament.of(n) != dark.social.Temperament.VOLATILE; }
    private final Map<Long, Routine> before = new HashMap<>();
    private void employ(Npc n, String shop) {
        Routine o = n.routine, r = new Routine(o.key, "Bartender", Routine.Schedule.SHOP, shop, "counter", shop, o.trait, o.ambition); float[] at = DevCity.place(shop).point("counter");
        r.home = o.home; r.bedName = o.bedName; r.pet = o.pet; r.alone = true; r.slot = o.slot; r.rota = rota(shop, r.slot); r.postX = at[0]; r.postY = at[1]; r.postZ = at[2]; r.walk = o.walk;
        before.put(n.id, o); n.routine = r; uniform(n, true); n.title = "Bartender"; hired.put(shop, n.id); n.nextThink = 0;
    }
    private void sack(String shop) { Npc n = bartender(shop); hired.remove(shop); Routine o = n == null ? null : before.remove(n.id); if (o != null) { n.routine = o; n.title = o.title; n.inHand = null; uniform(n, false); } }
    /** Black shirt, dark trousers. What he had on goes back on when he's done there. */
    private final Map<Long, Map<String, String>> own = new HashMap<>();
    private void uniform(Npc n, boolean on) {
        var w = city.wardrobe; var now = new LinkedHashMap<>(w.outfit(n.id)); if (on && !w.issuedDefs.containsKey("bartender_shirt")) return;
        if (on) { if (!"bartender_shirt".equals(now.get("top"))) own.put(n.id, new LinkedHashMap<>(now)); now.remove("outer"); now.put("top", "bartender_shirt"); now.put("legs", "bartender_trousers"); }
        else { var o = own.remove(n.id); if (o != null) now = new LinkedHashMap<>(o); else if ("bartender_shirt".equals(now.get("top"))) { now.put("top", "tee_white"); now.put("legs", "jeans_blue"); } }
        w.dress(n, now);
    }

    // ------------------------------------------------------------------ whose round is it
    private static boolean army(Npc n) { return n.routine.key.startsWith("military:"); }
    private boolean could(Npc n) { Routine r = n.routine; return n.alive && !n.dummy && r != null && r.visitor == null && r.home != null && !army(n) && !r.standing() && !g.law.inCustody(n) && !city.recovery.isDowned(n) && !hired.containsValue(n.id) && n.companionOf == 0; }
    private boolean off(Npc n, double at) { return !n.routine.working(at) && !n.routine.working(Math.min(23.9, at + 1.5)) && !n.routine.bedtime(at + 1); }
    /** How much company they like, 0 to 1. */
    private static double chatty(Npc n) { return switch (n.routine.trait) { case "cheerful", "talkative", "easygoing", "restless", "generous", "warm", "lonely", "romantic", "nosy" -> .9; case "quiet", "stern", "nervous", "wary", "disciplined", "fussy" -> .2; default -> .5; }; }
    /** What's left after the rent and the shopping. A drink's the last thing you buy, not the first. */
    private long spare(Npc n) { var rent = city.households.rents.get(n.id); return Math.max(city.money.pocketOf(n.id), city.money.checkingOf(n.id) - 200 - (rent == null ? 0 : rent.owed)); }
    /** How much they fancy it today, 0 to 1. The quiet ones stay in, a bad day or a day off sends them out. */
    private double fancies(Npc n) { return .06 + .16 * chatty(n) + (n.routine.rests(day()) ? .06 : 0) + .1 * city.life.motives.stress(n) - ("quiet".equals(n.routine.trait) ? .08 : 0); }
    /** Somebody hit him, robbed him or cleaned his place out since yesterday. That's a reason. */
    public boolean rough(Npc n) { for (var m : n.memories) if (m.victim == n.id && m.subject != n.id && g.state.minutes - m.minutes < 1440 && ROUGH.contains(m.kind)) return true; return false; }
    private static final Set<String> ROUGH = Set.of("ASSAULT", "ROBBERY", "MUGGING", "THEFT", "BURGLARY");
    private int wants(Npc n, int d) { return 1 + (int) (roll(n, d * 31L + 7) * (1.6 + .8 * chatty(n))) + (rough(n) ? 3 : 0); }
    private Out plan(Npc n) {
        Out o = outs.get(n.id); int d = day(); if (o != null && (o.day == d || !o.done && o.phase != Phase.GO)) return o.done ? null : o;
        // the one round the corner, mostly. A made guy drinks at the club and that's the end of it
        String shop = null; double near = 1e9; boolean made = city.roles.has(n.id, dark.role.Roles.Role.MAFIA); for (Bar b : city.smart.counters.bars) if (open(b.shop, d)) { double far = Math.hypot(b.f.x - n.homeX, b.f.z - n.homeZ) * (.6 + .8 * roll(n, d * 31L + b.shop.hashCode())) * (made && b.shop.equals("clubhouse") ? 0 : 1); if (far < near) { near = far; shop = b.shop; } }
        double at = FROM + 3.8 * roll(n, d * 31L + 3); o = new Out(d, at, shop); o.done = shop == null || !could(n) || roll(n, d * 31L + 5) > fancies(n) || !off(n, at) || spare(n) < 30; outs.put(n.id, o); if (o.done) return null;
        o.want = wants(n, d);
        // drags a mate along, if there's one with nothing on
        Npc mate = null; float like = .2f; for (Npc m : g.npcs) if (m != n && m.routine != null && could(m) && off(m, at) && spare(m) >= 30) { Out x = outs.get(m.id); if (x != null && x.day == d && !x.done) continue; float q = city.relations.of(n.id, m.id); if (q > like && city.relations.of(m.id, n.id) > .1f) { like = q; mate = m; } }
        if (mate != null) { Out x = new Out(d, at, shop); x.want = rough(n) ? wants(mate, d) : Math.max(1, o.want - (roll(mate, d) < .5 ? 1 : 0)); x.with = n.id; o.with = mate.id; outs.put(mate.id, x); }
        return o;
    }
    private Npc mate(Out o) { return g.actor(o.with) instanceof Npc m && m.alive ? m : null; }
    private boolean there(Npc m, String shop) { var p = DevCity.placeOrNull(shop); return m != null && m.loaded && p != null && p.inside(m.x, m.z); }

    /** What they're having. The favourite, unless it's sold out or too dear. Null: nothing off that shelf. */
    public String order(Npc n, Bar bar) {
        Out o = outs.get(n.id); if (o == null || o.done || o.phase != Phase.WAIT || !bar.mixing()) return null; var s = city.stores.get(bar.shop); long most = city.trade.purse(n); String pick = null; double best = 9;
        for (String sku : CityItems.COCKTAILS.keySet()) { var l = s.line(sku); if (l == null || l.qty < 1 || city.money.tax.total(city.stores.quote(s, n.id, l, 1)) > most) continue; double q = roll(n, sku.hashCode()); if (q < best) { best = q; pick = sku; } }
        return pick;
    }
    public void sold(String shop, String sku, Actor who) { Day b = book(shop); var l = city.stores.get(shop).line(sku); b.in += l.price; b.stock += l.cost; b.drinks++; b.guests.add(who.id); }
    public void wasted(String shop, String sku) { var l = city.stores.get(shop).line(sku); if (l != null) book(shop).stock += l.cost; }
    public void got(Npc n, Bar bar, String sku, Npc by) {
        Out o = outs.get(n.id); if (o == null) return; city.alcohol.ordered(n); sold(bar.shop, sku, n); tip(n, by, bar.shop); o.had++; o.sku = sku; o.sips = 0; o.phase = Phase.DRINK; o.since = g.time; o.next = g.time + 3; o.stand = null; o.seat = null; n.nextThink = 0;
        g.state.commit("NpcDrink", n.id, 0, DevCity.CITY, 0, n.name + " had a " + Items.find(sku).name + " at the bar");
    }
    private void tip(Npc n, Npc by, String shop) { long t = 1 + (long) (roll(n, day() * 7L) * 2.4); String to = Money.pocket(by.id), from = Money.pocket(n.id); if (city.ledger.has(from) && city.ledger.has(to) && city.ledger.balance(from) >= t && city.ledger.transfer(from, to, t, "tip", city.ledger.newEvent())) book(shop).tips += t; }

    /** Their night, a moment of it. False: they're not out. */
    public boolean tend(Npc n, Routine r) {
        if (r.visitor != null || r.home == null) return false; Out o = outs.get(n.id); boolean going = o != null && !o.done && o.phase != Phase.GO;
        if (!going) { if (hour() < FROM - .1 || hour() > LAST) return false; o = plan(n); if (o == null || hour() < o.at || !could(n)) return false; }
        var brain = g.ai.brain(); Bar bar = city.smart.counters.barOf(o.shop); if (bar == null) { o.done = true; return false; } r.activity = Routine.Activity.LEISURE; Npc mate = mate(o); boolean shutting = hour() > OUT || hour() < 6;
        switch (o.phase) {
            case GO -> {
                if (o.since == 0) { o.since = g.time; if (mate != null && mate.loaded && mate.distTo(n) < 12) g.ai.say(n, g.ai.fresh(n, "Drink? I'm buying. No I'm not.", "Come on. One drink.", "I need a drink after today.")); }
                if (dry(o, bar) && n.distTo(bar.f.x, bar.f.z) < 12 || g.time - o.since > 300 || shutting) { o.done = true; return false; }
                if (n.seatFurniture != 0 && n.distTo(bar.f.x, bar.f.z) > 14) brain.seating.stand(n);
                float[] at = DevCity.place(o.shop).point("customer"); r.doing = n.lastOutcome = mate == null ? "off out for a drink" : "off for a drink with " + mate.name;
                if (n.distTo(bar.f.x, bar.f.z) < 6.5 || brain.travel(n, at[0], at[1], at[2], false, 4)) { o.phase = Phase.WAIT; o.since = g.time; }
            }
            case WAIT -> {
                if (n.seatFurniture != 0) brain.seating.stand(n);
                if (o.want == 0) return enough(n, o);
                if (shutting || g.time - o.since > 150 || dry(o, bar) || bar.mixing() && order(n, bar) == null) return enough(n, o); r.doing = n.lastOutcome = "waiting at the bar";
                boolean coming = bar.busy(n); Npc by = bartender(o.shop); if (by != null && !coming && city.alcohol.refused(n)) { if (n.distTo(by) < 4) { bar.refuse(n, by); book(o.shop).cut++; g.ai.say(n, g.ai.fresh(n, "I'm fine! Look at me!", "One more. One!", "Fine. Your loss.")); } return enough(n, o); }
                // slow down first. A glass of water, stood there, whether he likes it or not
                if (by != null && !coming && n.distTo(by) < 4 && bar.refuse(n, by) != null) { g.ai.say(n, g.ai.fresh(n, "Water? What am I, a plant?", "Yeah. Yeah, all right.", "I'm walking, I'm walking. It's fine.")); city.smart.counters.leave(bar.f, n); o.water = true; n.inHand = Items.find("mojito_empty"); o.sku = "mojito"; o.sips = SIPS - 2; o.phase = Phase.DRINK; o.since = g.time; o.next = g.time + 4; return true; }
                float[] q = city.smart.counters.wait(n, bar.f);
                if (q == null) { if (city.smart.counters.room(bar.f, n) && bar.mixing()) return enough(n, o); g.ai.desire(n, AiSystem.A_HOLD); return true; }   // said forget it, so he forgets it
                if (brain.travel(n, q[0], q[1], q[2], false, .35f)) { g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(n.x - bar.f.x, n.z - bar.f.z); }
            }
            case DRINK -> drinking(n, r, o, bar, mate, shutting);
            case HOME -> {
                n.inHand = null; if (n.seatFurniture != 0) brain.seating.stand(n); r.doing = n.lastOutcome = "going home"; if (!o.noSeat && city.alcohol.step(n) == Alcohol.Step.GONE && !(mate != null && phase(mate) == Phase.SEE_HOME)) { o.phase = Phase.SLEEP_OFF; o.since = g.time; o.seat = null; return true; }
                if (steady(n)) return true;
                if (brain.travel(n, n.homeX, n.homeY, n.homeZ, false, 2.5f) || g.time - o.since > 420) o.done = true; chat(n, o, mate);
            }
            case SEE_HOME -> {
                if (n.seatFurniture != 0) brain.seating.stand(n); Out m = mate == null ? null : outs.get(mate.id); if (m == null || m.done || !mate.loaded || g.time - o.since > 420) { o.done = true; return true; }
                r.doing = n.lastOutcome = "seeing " + mate.name + " home"; float s = (float) Math.sin(mate.yaw), c = (float) Math.cos(mate.yaw); if (brain.travel(n, mate.x + c * .75f, mate.y, mate.z - s * .75f, n.distTo(mate) > 4, .5f)) { g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = mate.yaw; }
                if (n.speech == null && g.time > o.chat) { o.chat = g.time + 18; g.ai.say(n, g.ai.fresh(n, "Left foot. There you go.", "Nearly there.", "You're telling me this tomorrow, too, are you?", "Watch the curb.")); }
            }
            case SLEEP_OFF -> {
                n.inHand = null; r.doing = n.lastOutcome = "sleeping it off"; if (o.seat == null) { o.seat = brain.seatNear(n, n.x, n.y, n.z, 40, false); if (o.seat == null) { o.noSeat = true; o.phase = Phase.HOME; o.since = g.time; return true; } }
                if (!brain.seating.sitOn(n, o.seat)) return true; g.ai.desire(n, AiSystem.A_HOLD); if (city.alcohol.level(n) < Alcohol.UNSTEADY + .4) { o.phase = Phase.HOME; o.since = g.time; }
            }
        }
        return true;
    }
    /** Nobody behind it for a while now. Fifteen seconds, not one: he's allowed to sneeze. */
    private boolean dry(Out o, Bar bar) { if (bar.mixing()) { o.dry = 0; return false; } if (o.dry == 0) o.dry = g.time; return g.time - o.dry > 15; }
    /** On his own, back to the bar for a bit, watching the room. */
    private boolean room(Npc n) { return Math.floorMod((long) ((g.time + n.id * 5.3) / 20), 3) == 1; }
    /** Every few steps the pavement moves and he's got to wait for it to stop. */
    private boolean steady(Npc n) {
        float sway = n.intoxication == null ? 0 : n.intoxication.sway(); if (sway < .25f || (g.time + n.id * 1.7) % (10 - 4 * sway) > .5 + sway) return false;
        g.ai.desire(n, AiSystem.A_HOLD); n.nextThink = g.time + .2; return true;
    }
    public void pair(Npc a, Npc b) { Out x = outs.get(a.id), y = outs.get(b.id); if (x != null && y != null) { x.with = b.id; y.with = a.id; } }
    /** Stood there with a glass of water. */
    public boolean watered(Npc n) { Out o = outs.get(n.id); return o != null && o.water; }
    /** Still out? */
    public boolean out(Npc n) { Out o = outs.get(n.id); return o != null && !o.done && (o.phase != Phase.GO || o.since > 0); }
    /** The two of them, tonight, now. For the checks: the going out's theirs, this only picks the night. */
    public void take(Npc a, Npc b, String shop, int each) { for (Npc[] p : new Npc[][]{{a, b}, {b, a}}) { if (p[0] == null) continue; Out o = new Out(day(), hour(), shop); o.want = each > 0 ? each : wants(p[0], day()); o.with = p[1] == null ? 0 : p[1].id; if (p[0] != null) { outs.put(p[0].id, o); o.since = g.time; p[0].nextThink = 0; } } }
    /** On their feet for the checks. A stool hides half of it. */
    public void stood(Npc... all) { for (Npc n : all) { Out o = outs.get(n.id); if (o != null) o.noSeat = true; } }
    /** Got a spot at the bar and he's still using it. */
    public boolean stands(Npc n) { Out o = outs.get(n.id); return o != null && !o.done && (o.stand != null || o.phase == Phase.WAIT) && (o.phase == Phase.DRINK || o.phase == Phase.WAIT); }
    public float[] stand(Npc n) { Out o = outs.get(n.id); return o == null ? null : o.stand; }
    private Phase phase(Npc n) { Out o = outs.get(n.id); return o == null || o.done ? null : o.phase; }
    private void drinking(Npc n, Routine r, Out o, Bar bar, Npc mate, boolean shutting) {
        var brain = g.ai.brain(); boolean both = there(mate, o.shop); r.doing = n.lastOutcome = both ? "having a drink with " + mate.name : "having a drink";
        if (o.seat == null && o.stand == null) {
            Out m = mate == null ? null : outs.get(mate.id); if (!o.noSeat && (m == null || m.stand == null)) o.seat = m != null && m.seat != null ? brain.seatNear(n, m.seat.x, n.y, m.seat.z, 3.5f, true) : roll(n, day()) < .55 ? brain.seatNear(n, n.x, n.y, n.z, 12, true) : null;
            if (o.seat == null && (o.stand = bar.claim(n, mate)) == null && (o.seat = brain.seatNear(n, n.x, n.y, n.z, 14, true)) == null) o.stand = new float[]{n.x, n.z};
        }
        boolean set; if (o.seat != null && !o.seat.taken(g, n.id) && !brain.seating.refused(n, o.seat)) set = brain.seating.sitOn(n, o.seat) && n.settled();
        else { if (o.seat != null) { o.seat = null; o.stand = bar.claim(n, mate); if (o.stand == null) o.stand = new float[]{n.x, n.z}; } set = brain.travel(n, o.stand[0], n.y, o.stand[1], false, .4f); if (set) { g.ai.desire(n, AiSystem.A_HOLD); boolean turned = !both && room(n); n.wantYaw = both ? toward(n, o, mate) : turned ? Actor.wrap(bar.facing() + (float) Math.PI) : bar.facing(); if (!turned) lounge(n, bar); } }
        if (g.time - o.since > 25) set = true; if (!set) return;
        if (o.sips < SIPS && g.time >= o.next && n.speech == null && g.interact.of(n) == null) {   // not with his mouth full
            o.next = g.time + SIP * (.8 + .4 * g.roll(n.id, o.sips)); final Out x = o; final String sku = o.sku;
            g.interact.begin(new rpg.interact.Work(n, rpg.interact.ItemActions.selfTarget(n), "drink", "Drinking", 2, false, g.time, () -> { x.sips++; if (!x.water) city.alcohol.sip(n, CityItems.COCKTAILS.get(sku) / SIPS); return rpg.interact.Result.ok(); }));
        }
        chat(n, o, both ? mate : null);
        if (o.sips < SIPS && !(shutting && g.time - o.since > 60) || g.interact.of(n) != null) return;
        bar.leave(n, o.sku); n.inHand = null; o.sku = null; o.water = false;
        if (!shutting && hour() < LAST && o.had < o.want && city.trade.purse(n) > 20) { o.phase = Phase.WAIT; o.since = g.time; return; } enough(n, o);
    }
    /** That's them done. Whoever's worse gets walked home by whoever isn't. */
    private boolean enough(Npc n, Out o) {
        Npc mate = mate(o); Out m = mate == null ? null : outs.get(mate.id); boolean bad = city.alcohol.coming(n) >= Alcohol.UNSTEADY;
        if (m != null && !m.done && there(mate, o.shop)) {
            boolean worse = city.alcohol.coming(mate) >= Alcohol.UNSTEADY && city.alcohol.coming(mate) > city.alcohol.coming(n);
            if ((m.phase == Phase.DRINK || m.phase == Phase.WAIT) && m.want > 0 && hour() < OUT) { if (o.want != 0 || o.phase != Phase.WAIT) { o.want = 0; o.phase = Phase.WAIT; o.since = g.time; } n.routine.doing = "waiting for " + mate.name; g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = toward(n, o, mate); chat(n, o, mate); if (g.time - o.since < 260) return true; }
            if (bad && !worse) { m.phase = Phase.SEE_HOME; m.since = g.time; mate.inHand = null; g.ai.say(mate, g.ai.fresh(mate, "Come on, you. Home.", "Right, that's us. I've got you.")); }
            else if (worse) { o.phase = Phase.SEE_HOME; o.since = g.time; m.phase = Phase.HOME; m.since = g.time; mate.inHand = null; g.ai.say(n, g.ai.fresh(n, "Come on, you. Home.", "Right, that's us. I've got you.")); return true; }
            city.relations.nudge(n.id, mate.id, .03f, "went for a drink"); city.relations.nudge(mate.id, n.id, .03f, "went for a drink");
        }
        n.social = Math.max(0, n.social - .5f); o.phase = Phase.HOME; o.since = g.time; return true;
    }
    /** On the bar, off the bar, other leg, every ten seconds or so and never both at once. Drunk enough, that hand stays put. */
    private void lounge(Npc n, Bar bar) {
        long turn = (long) ((g.time + n.id * 3.7) / (8 + Math.floorMod(n.id, 7))); boolean gone = n.intoxication != null && n.intoxication.drug == null && n.intoxication.sway() > .35f;
        if (!gone && Math.floorMod(turn + n.id, 3) == 0) return; float[] e = bar.elbow(n); if (e != null) { n.elbow = e; n.elbowAt = g.time; }
    }
    /** Feet half to him, half to the room, and they stay there between lines. Same side for both or one of them's showing you his back. */
    private float toward(Npc n, Out o, Npc mate) {
        float open = city.banter.open(n); if (open != 0) { o.open = open; Out m = outs.get(mate.id); if (m != null) m.open = -open; } if (!city.banter.inChat(n)) city.banter.light.keep(n, mate, 4);   // David, that's yours: eyes and hands between one story and the next
        return Actor.wrap((float) Math.atan2(n.x - mate.x, n.z - mate.z) + o.open);
    }
    /** David, they talk through your Banter now, turns, faces and all. They had one line every fifteen seconds before and stood there like two coats. */
    private void chat(Npc n, Out o, Npc mate) {
        if (n.speech != null || g.time < o.chat || city.banter.inChat(n)) return;
        if (mate == null) { o.chat = g.time + 18 + 14 * g.roll(n.id, (long) g.time); String s = city.alcohol.step(n).compareTo(Alcohol.Step.LOOSE) < 0 ? g.roll(n.id, (long) g.time) < .6 ? city.banter.line("bar.alone", n, (Actor) null, false) : null : city.banter.line("drunk.ramble", n, (Actor) null, false); if (s != null) g.ai.say(n, s); return; }
        Out m = outs.get(mate.id); if (mate.speech != null || g.interact.of(n) != null) return;
        // whoever's further gone does the talking, and leaves less air between one story and the next
        float lit = n.intoxication == null ? 0 : Math.min(1, n.intoxication.strength * 2); boolean on = city.banter.start(n, mate, "bar.two") || city.banter.start(n, mate, "street");
        o.chat = g.time + (on ? 3 : 2); if (on) { double lull = city.banter.until(n) + 7 - 5 * lit + 5 * g.roll(n.id, (long) g.time); o.chat = lull + (1 - lit) * 3; if (m != null) m.chat = lull; }
    }

    /** Nobody's looking or time's being skipped: same evening, same money, done in one go. */
    void skipped(Npc n, double h) {
        if (n.routine.visitor != null || h < FROM || h > LAST + .5) return; Out o = plan(n); if (o == null || h < o.at || o.phase != Phase.GO) return;
        var bar = city.smart.counters.barOf(o.shop); float[] at = DevCity.place(o.shop).point("customer");
        if (!city.trade.away && Math.hypot(at[0] - g.player.x, at[2] - g.player.z) < 60) { city.population.callIn(n, at); return; }
        o.done = true; if (bar == null || !on(o.shop)) return; Npc by = bartender(o.shop); var s = city.stores.get(o.shop);
        for (int k = 0; k < o.want; k++) {
            if (city.alcohol.refused(n)) { book(o.shop).cut++; break; } String pick = null; double best = 9; for (String sku : CityItems.COCKTAILS.keySet()) { var l = s.line(sku); double q = roll(n, sku.hashCode()); if (l != null && l.qty > 0 && q < best) { best = q; pick = sku; } }
            if (pick == null || city.trade.sell(n, o.shop, pick, 1) != null) break; city.alcohol.ordered(n); city.alcohol.sip(n, CityItems.COCKTAILS.get(pick)); sold(o.shop, pick, n); tip(n, by, o.shop); o.had++;
        }
        if (o.had > 0) { n.social = Math.max(0, n.social - .5f); Npc m = mate(o); if (m != null) city.relations.nudge(n.id, m.id, .03f, "went for a drink"); }
    }

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>(), h = new LinkedHashMap<>(), a = new LinkedHashMap<>(), b = new LinkedHashMap<>(); hired.forEach((k, v) -> h.put(k, List.of(v, since.getOrDefault(k, day())))); again.forEach(a::put);
        books.forEach((k, v) -> { List<Object> l = new ArrayList<>(); v.forEach((d, x) -> l.add(List.of(d, x.in, x.stock, x.wage, x.tips, x.guests.size(), x.drinks, x.cut))); b.put(k, l); }); Map<String, Object> dk = new LinkedHashMap<>(); closed.forEach((k, v) -> { List<Object> l = new ArrayList<>(); for (int i = 0; i < 7; i++) if (v[i]) l.add(i); dk.put(k, l); }); m.put("dark", dk); m.put("hired", h); m.put("again", a); m.put("books", b); return m;
    }
    @SuppressWarnings("unchecked") public void load(Map<String, Object> m) {
        for (String k : List.copyOf(hired.keySet())) sack(k); hired.clear(); since.clear(); again.clear(); outs.clear(); books.clear(); before.clear(); closed.clear(); nextLook = 0;
        ((Map<String, Object>) m.getOrDefault("dark", Map.of())).forEach((k, v) -> { boolean[] d = new boolean[7]; for (Object i : (List<Object>) v) d[((Number) i).intValue()] = true; closed.put(k, d); });
        ((Map<String, Object>) m.getOrDefault("again", Map.of())).forEach((k, v) -> again.put(k, ((Number) v).intValue()));
        ((Map<String, Object>) m.getOrDefault("hired", Map.of())).forEach((k, v) -> { var l = (List<Object>) v; if (g.actor(((Number) l.get(0)).longValue()) instanceof Npc n && n.alive && n.routine != null && DevCity.placeOrNull(k) != null) { employ(n, k); since.put(k, ((Number) l.get(1)).intValue()); } });
        ((Map<String, Object>) m.getOrDefault("books", Map.of())).forEach((k, v) -> { var t = new TreeMap<Integer, Day>(); for (Object e : (List<Object>) v) { var l = (List<Object>) e; Day d = new Day(); d.in = n(l, 1); d.stock = n(l, 2); d.wage = n(l, 3); d.tips = n(l, 4); for (long i = 1; i <= n(l, 5); i++) d.guests.add(-i); d.drinks = (int) n(l, 6); d.cut = (int) n(l, 7); t.put((int) n(l, 0), d); } books.put(k, t); });
    }
    private static long n(List<Object> l, int i) { return ((Number) l.get(i)).longValue(); }
}
