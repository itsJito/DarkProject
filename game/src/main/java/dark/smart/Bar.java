package dark.smart;

import dark.City;
import dark.econ.Money;
import dark.econ.Stores;
import dark.item.CityItems;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.Items;
import rpg.objects.Furniture;

/** Simon: one bar, whoever's place it's in. Its shelf, its till, somebody behind it who can mix, and the glasses all over it. */
public final class Bar implements Counters.Serving {
    /** Glass out, shaken, poured, slid over (s from the order). */
    private static final float GLASS = 1.1f, SHAKE = 1.5f, POUR = 5f, FULL = 6.7f, SLIDE = 7.4f, THERE = 8f, MADE = 8.4f;
    /** One on the bar or on a table. (tx, tz) is where it's sliding to. */
    public static final class Glass { public final String sku; public boolean empty = true; public float x, y, z; float fx, fz, tx, tz; double slid = -1; final double at; Glass(String sku, float x, float y, float z, double at) { this.sku = sku; this.x = x; this.y = y; this.z = z; this.at = at; }
        public ItemDef def() { return Items.find(empty ? sku + "_empty" : sku); } }
    private static final class Order { final Actor who; final String sku; final Npc by; double from; final double asked; Glass glass; int step; Order(Actor who, String sku, Npc by, double from) { this.who = who; this.sku = sku; this.by = by; this.from = this.asked = from; } }
    public final String shop; public final Furniture f; public final List<Glass> glasses = new ArrayList<>();
    public int mixed, collected, wiped, refusals;
    private final Rpg g; private final City city;
    private Order now; private String asked; private Glass fetching; private double choreAt = -1, nextWipe; private final Map<Long, Double> warned = new HashMap<>(); private float wipeAt; private boolean polish;
    public Bar(Rpg g, City city, String shop, Furniture f) { this.g = g; this.city = city; this.shop = shop; this.f = f; }

    private Stores.Store s() { return city.stores.get(shop); }
    private DevCity.Place place() { return DevCity.placeOrNull(shop); }
    private boolean fit(Npc n) { return n.alive && n.loaded && !n.reacting && n.ragdoll == 0 && n.restraint == 0 && n.fightTarget == 0 && n.fearOf == 0 && n.duty == null && !g.law.inCustody(n); }
    @Override public String shut() { return s() == null || !city.trade.open(shop) ? "Closed" : staff().isEmpty() ? "Nobody serving" : null; }
    /** Whoever can mix goes first. A waiter'll still do you a coffee. */
    @Override public List<Npc> staff() {
        var l = new ArrayList<Npc>(); var p = place(); Npc mixer = city.nightlife.bartender(shop); if (mixer != null && here(mixer, p)) return List.of(mixer);
        for (long id : city.staffOf(s())) if (g.actor(id) instanceof Npc n && in(n, p)) l.add(n); return l;
    }
    /** Behind it tonight, even if he's jumped at something this second. He flinched once and the whole line put their coats on. */
    private boolean here(Npc n, DevCity.Place p) { return n.alive && n.loaded && n.duty == null && n.restraint == 0 && !g.law.inCustody(n) && !city.recovery.isDowned(n) && n.routine != null && n.routine.onShift(g.state.hourOfDay()) && p != null && p.inside(n.x, n.z); }
    private boolean in(Npc n, DevCity.Place p) { return fit(n) && n.routine != null && n.routine.onShift(g.state.hourOfDay()) && p != null && p.inside(n.x, n.z); }
    /** Somebody who knows a daiquiri from a dishcloth is stood behind it. */
    public boolean mixing() { Npc n = city.nightlife.bartender(shop); return n != null && here(n, place()) && city.trade.open(shop); }

    // ------------------------------------------------------------------ the order
    private String wants(Actor who) { return who == g.player ? asked : who instanceof Npc n ? city.nightlife.order(n, this) : null; }
    @Override public float makes(Actor who) { return CityItems.COCKTAILS.containsKey(String.valueOf(wants(who))) ? MADE : -1; }
    @Override public boolean begin(Npc server, Actor who) {
        String sku = wants(who); if (sku == null || !CityItems.COCKTAILS.containsKey(sku)) return false;
        drop(); now = new Order(who, sku, server, g.time); fetching = null; String name = Items.find(sku).name;
        if (who instanceof Npc n) g.ai.say(n, g.ai.fresh(n, name + ", please.", "I'll have a " + name + ".", name + ". It's been a day.")); return true;
    }
    /** The player's picked something off the menu that wants mixing. Null: it's coming. */
    public String order(String sku) {
        var l = s().line(sku); if (!mixing()) return "No bartender"; if (l == null || l.qty < 1) return "Sold out"; Npc by = city.nightlife.bartender(shop);
        String no = refuse(g.player, by); if (no != null) return no; if (city.money.tax.total(city.stores.quote(s(), city.me, l, 1)) > Math.max(city.money.pocketOf(city.me), city.money.checkingOf(city.me))) return "Not enough money";
        asked = sku; begin(by, g.player); now.from = -1; by.nextThink = 0; g.ui.closeAll(); return null;
    }
    @Override public boolean busy(Actor who) { return now != null && now.who == who; }
    /** Had enough. He's nice about it before he isn't. */
    public String refuse(Actor who, Npc by) {
        if (city.alcohol.refused(who)) { refusals++; g.ai.say(by, g.ai.fresh(by, "That's you done for tonight.", "I'm not pouring you another. Water's free.", "You've had your last one here, friend.")); return "Cut off"; }
        if (city.alcohol.step(who).compareTo(dark.life.Alcohol.Step.UNSTEADY) >= 0 && g.state.minutes - warned.getOrDefault(who.id, -1e9) > 180) { warned.put(who.id, g.state.minutes); g.ai.say(by, g.ai.fresh(by, "Have a water first. And something to eat.", "You walking home tonight? Good.", "Slow down. The bar's not going anywhere.")); return "Have some water first"; }
        return null;
    }

    /** Which way the guests are. */
    private float[] out() { return city.smart.counters.out(f); }
    private float[] spot(float along, float out) { float[] o = out(); return new float[]{f.x + o[0] * out - o[1] * along, f.floor + Furniture.COUNTER_TOP, f.z + o[1] * out + o[0] * along}; }
    private float along(Actor a) { float[] o = out(); return Math.clamp(-(a.x - f.x) * o[1] + (a.z - f.z) * o[0], -wide() + .3f, wide() - .3f); }
    private float wide() { return (f.facing % 2 == 0 ? f.width() : f.depth()) / 2; }
    private void hands(Npc n, Actor.Use use, float y, float out, float seconds) { float[] p = spot(along(n), out); n.use(g.time, use, seconds, p[0], f.floor + y, p[2]); }
    private void drop() { if (now != null) { if (now.glass != null) { if (now.glass.empty) glasses.remove(now.glass); else { now.glass.empty = true; now.glass.slid = -1; var l = s().line(now.sku); if (l != null && l.qty > 0) l.qty--; city.nightlife.wasted(shop, now.sku); } }   // poured and nobody there to drink it: down the sink, and it still cost money
        if (now.by.inHand == CityItems.SHAKER) now.by.inHand = null; } now = null; }

    public void update() {
        for (Glass a : glasses) if (a.slid >= 0) { float k = (float) Math.clamp((g.time - a.slid) / (THERE - SLIDE), 0, 1); k = 1 - (1 - k) * (1 - k); a.x = a.fx + (a.tx - a.fx) * k; a.z = a.fz + (a.tz - a.fz) * k; }
        if (now == null) return;
        Npc by = now.by; float[] b = home();
        // he's got to be stood behind it first. Drinks don't pour themselves
        if (now.from < 0 && fit(by) && now.who.alive && g.time - now.asked < 25 && now.who.distTo(f.x, f.z) < 7) { if (Math.hypot(by.x - b[0], by.z - b[1]) > .6) return; now.from = g.time; }
        double t = now.from < 0 ? 99 : g.time - now.from;
        if (!fit(by) || !now.who.alive || now.who.distTo(f.x, f.z) > 7 || t > MADE + 6) { drop(); asked = null; return; }
        if (now.step == 0 && t > .7) { now.step = 1; if (by.speech == null) g.ai.say(by, g.ai.fresh(by, "Coming right up.", "You got it.", "One " + Items.find(now.sku).name + ".")); }
        if (now.step == 1 && t > GLASS) { now.step = 2; float[] p = spot(along(by) + .28f, -.2f); glasses.add(now.glass = new Glass(now.sku, p[0], p[1], p[2], g.time)); }
        if (now.step == 2 && t > SHAKE) { now.step = 3; by.inHand = CityItems.SHAKER; hands(by, Actor.Use.WASH, 1.36f, -.42f, POUR - SHAKE - .2f); }
        if (now.step == 3 && t > POUR) { now.step = 4; float[] p = spot(along(by) + .28f, -.2f); by.use(g.time, Actor.Use.SINGLE, FULL - POUR + .5f, p[0], p[1] + .36f, p[2]); }
        if (now.step == 4 && t > FULL) { now.step = 5; now.glass.empty = false; by.inHand = null; mixed++; }
        if (now.step == 5 && t > SLIDE) { now.step = 6; var a = now.glass; float[] p = spot(along(now.who), .2f); a.fx = a.x; a.fz = a.z; a.tx = p[0]; a.tz = p[2]; a.slid = g.time; by.use(g.time, Actor.Use.SINGLE, .7f, a.fx, a.y + .1f, a.fz); }
        if (now.step == 6 && t > MADE && now.who == g.player) {
            Order o = now; asked = null; glasses.remove(o.glass); now = null; String no = city.services.buy(s(), o.sku, 1);
            if (no == null) { city.alcohol.ordered(g.player); city.nightlife.sold(shop, o.sku, g.player); g.player.grab(g.time, o.glass.x, o.glass.y + .1f, o.glass.z); } else { city.say(no); o.glass.empty = true; glasses.add(o.glass); }
        }
    }
    /** Money over, glass out of the way, drink in the hand. */
    @Override public boolean serve(Npc n) {
        if (now == null || now.who != n) return city.nightlife.order(n, this) == null && soft(n);
        Order o = now; now = null; o.by.inHand = null; glasses.remove(o.glass); var no = city.trade.sell(n, shop, o.sku, 1); if (no != null) { if (dark.ai.Nightlife.trace) System.out.printf(Locale.ROOT, "      (bar) %.1f %s doesn't get the %s: %s, purse %d%n", g.time, n.name, o.sku, no, city.trade.purse(n)); return false; }
        float[] p = spot(along(n), .2f); n.grab(g.time, p[0], p[1] + .1f, p[2]); n.inHand = Items.find(o.sku); city.nightlife.got(n, this, o.sku, o.by); return true;
    }
    /** A coffee or a soda, for whoever's just passing. */
    private boolean soft(Npc n) {
        String sku = city.smart.counters.drink(n, shop); if (sku == null || city.trade.sell(n, shop, sku, 1) != null) return false;
        n.hunger = Math.max(0, n.hunger - CityItems.NUTRITION.getOrDefault(sku, 0f));
        if (n.routine != null) { var seat = g.ai.brain().seatNear(n, n.x, n.y, n.z, 12, true); n.routine.beatSeat = seat == null ? 0 : seat.id; n.routine.beatX = Float.NaN; n.routine.eatingUntil = g.time + 16; n.routine.lastDrink = g.state.minutes; }
        g.state.commit("NpcDrink", n.id, 0, DevCity.CITY, 0, n.name + " had a " + sku + " at the bar"); return true;
    }
    @Override public void player() { if (g.ui != null) g.ui.openScreen(new dark.ui.CounterScreen(g, shop)); }

    /** Finished. It goes on whatever's nearest and flat. */
    public void leave(Actor a, String sku) {
        Furniture t = null; double d = 1.5; for (var o : g.objects.near(a.x, a.z, 3)) if (o instanceof Furniture x && x.kind == Furniture.Kind.TABLE && x.exists() && Math.abs(x.floor - a.y) < .6) { double q = Math.hypot(Math.max(0, Math.abs(x.x - a.x) - x.width() / 2), Math.max(0, Math.abs(x.z - a.z) - x.depth() / 2)); if (q < d) { d = q; t = x; } }
        float[] p = t == null ? spot(along(a), .22f) : new float[]{Math.clamp(a.x, t.x - t.width() / 2 + .16f, t.x + t.width() / 2 - .16f), t.floor + Furniture.TABLE_TOP, Math.clamp(a.z, t.z - t.depth() / 2 + .16f, t.z + t.depth() / 2 - .16f)};
        for (Glass o : glasses) if (Math.hypot(o.x - p[0], o.z - p[2]) < .15) { p[2] += .17f; p[0] += .05f; }
        // four in, it goes down like it's wired to something
        if (a.intoxication != null && a.intoxication.drug == null && a.intoxication.sway() > .3f) a.use(g.time, Actor.Use.SINGLE, 2.2f, p[0], p[1] + .1f, p[2]); else a.grab(g.time, p[0], p[1] + .08f, p[2]);
        glasses.add(new Glass(sku, p[0], p[1], p[2], g.time)); if (glasses.size() > 24) glasses.removeFirst();
    }

    // ------------------------------------------------------------------ nobody waiting
    /** Empties in, bar wiped. True while there's something in his hands. */
    @Override public boolean chores(Npc n) {
        if (n != city.nightlife.bartender(shop) || !in(n, place())) return false;
        if (now != null) { if (now.by != n) return false; float[] at = home(); fetching = null; n.routine.doing = "mixing a " + Items.find(now.sku).name; if (n.seatFurniture != 0) g.ai.brain().seating.stand(n); if (g.ai.brain().travel(n, at[0], f.floor, at[1], false, .4f)) { g.ai.desire(n, rpg.ai.AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(n.x - now.who.x, n.z - now.who.z); } return true; }
        if (fetching != null && !glasses.contains(fetching)) fetching = null;
        if (fetching == null && choreAt < g.time) for (Glass a : glasses) if (a.empty && g.time - a.at > 5) { fetching = a; choreAt = -1; break; }
        var brain = g.ai.brain(); if (n.seatFurniture != 0) brain.seating.stand(n);
        if (fetching != null) {
            boolean top = Math.abs(fetching.y - f.floor - Furniture.COUNTER_TOP) < .05 && Math.hypot(fetching.x - f.x, fetching.z - f.z) < wide() + .6; float[] o = out(); float al = Math.clamp(-(fetching.x - f.x) * o[1] + (fetching.z - f.z) * o[0], -wide() + .2f, wide() - .2f), back = depth() + .5f;
            float x = top ? f.x - o[0] * back - o[1] * al : fetching.x, z = top ? f.z - o[1] * back + o[0] * al : fetching.z; n.routine.doing = "collecting the empties";
            if (choreAt < 0 && !brain.travel(n, x, f.floor, z, false, top ? .45f : 1.15f)) return true;
            g.ai.desire(n, rpg.ai.AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(n.x - fetching.x, n.z - fetching.z);
            if (choreAt < 0) { choreAt = g.time + .45; n.grab(g.time, fetching.x, fetching.y + .08f, fetching.z); return true; }
            if (g.time < choreAt) return true;
            n.inHand = fetching.def(); glasses.remove(fetching); fetching = null; choreAt = -1; collected++; nextWipe = 0; return true;
        }
        float[] b = home(); if (!brain.travel(n, b[0], f.floor, b[1], false, .4f)) { n.routine.doing = "behind the bar"; return true; }
        g.ai.desire(n, rpg.ai.AiSystem.A_HOLD); float[] o = out(); n.wantYaw = (float) Math.atan2(-o[0], -o[1]);
        if (g.time >= nextWipe) { nextWipe = g.time + 11 + 9 * g.roll(n.id, (long) g.time); wipeAt = 4.5f; if (polish = !polish) { n.inHand = Items.find("mojito_empty"); hands(n, Actor.Use.WASH, 1.24f, -.4f, wipeAt); } else { n.inHand = CityItems.BAR_CLOTH; hands(n, Actor.Use.WASH, Furniture.COUNTER_TOP + .05f, -.05f, wipeAt); wiped++; } choreAt = g.time + wipeAt; }   // a glass, the bar, a glass. Nobody's ever seen a bartender stand still
        if (n.inHand != null && g.time > choreAt) n.inHand = null; n.routine.doing = n.inHand != null ? polish ? "polishing a glass" : "wiping the bar down" : "behind the bar"; return true;
    }
    private float depth() { return (f.facing % 2 == 0 ? f.depth() : f.width()) / 2; }
    private float[] home() { float[] p = city.smart.counters.post(f); if (p != null) return new float[]{p[0], p[2]}; float[] o = out(); float back = depth() + .5f; for (float al : new float[]{0, .8f, -.8f, 1.6f, -1.6f}) { float x = f.x - o[0] * back - o[1] * al, z = f.z - o[1] * back + o[0] * al; if (g.vox.navigation.validPoint(x, f.floor, z, d -> false)) return new float[]{x, z}; } return new float[]{f.x - o[0] * back, f.z - o[1] * back}; }
    /** The bar's layout: one deep, a shoulder's width between, and whoever's ordering gets their own gap. Three of them stood on top of each other for a whole film, facing three ways. */
    private float[][] places; private final Map<Integer, Long> held = new HashMap<>();
    private float[][] places() {
        if (places != null) return places; var l = new ArrayList<float[]>(); float[] o = out(), q = city.smart.counters.lineSpot(f, 0); float gap = -(q[0] - f.x) * o[1] + (q[2] - f.z) * o[0];   // where they really order, not where the map says they do
        for (float al = -wide() + .4f; al <= wide() - .35f; al += 1.05f) { if (Math.abs(al - gap) < .8f) continue; float x = f.x + o[0] * (depth() + .45f) - o[1] * al, z = f.z + o[1] * (depth() + .45f) + o[0] * al; if (g.vox.navigation.validPoint(x, f.floor, z, d -> false)) l.add(new float[]{x, z, al}); }
        return places = l.toArray(float[][]::new);
    }
    private boolean free(int i, Npc n) { Long id = held.get(i); return i >= 0 && i < places().length && (id == null || id == n.id || !(g.actor(id) instanceof Npc m) || !m.alive || !city.nightlife.stands(m)); }
    private int mine(Npc n) { for (var e : held.entrySet()) if (n != null && e.getValue() == n.id) return e.getKey(); return -1; }
    /** His spot at the bar, next to whoever he's with. Null: it's packed. */
    public float[] claim(Npc n, Npc mate) {
        int k = mine(n); if (k < 0) { int by = mine(mate); double best = 1e9; for (int i = 0; i < places().length; i++) if (free(i, n)) { boolean room = i > 0 && free(i - 1, n) || i < places().length - 1 && free(i + 1, n); double d = by >= 0 ? 3 * Math.abs(places()[i][2] - places()[by][2]) : (mate != null && !room ? 9 : 0) + n.distTo(places()[i][0], places()[i][1]); if (d < best) { best = d; k = i; } } if (k >= 0) held.put(k, n.id); }
        return k < 0 ? null : new float[]{places()[k][0], places()[k][1]};
    }
    /** Square on to it, for anybody drinking by himself. */
    public float facing() { float[] o = out(); return (float) Math.atan2(o[0], o[1]); }
    /** Where an elbow goes on it. Null: too far off to lean on. */
    public float[] elbow(Actor a) { float[] p = spot(along(a), depth() - .14f); return a.distTo(p[0], p[2]) > 1 ? null : new float[]{p[0], p[1] + .03f, p[2]}; }
    /** One set down where you can look at it. */
    public void show(String sku, float along) { float[] p = spot(along, .05f); Glass a = new Glass(sku, p[0], p[1], p[2], g.time); a.empty = false; glasses.add(a); }
    void clear() { held.clear(); drop(); glasses.clear(); fetching = null; asked = null; }
}
