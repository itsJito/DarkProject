package dark.smart;

import dark.City;
import dark.econ.Stores;
import dark.econ.Trade;
import dark.item.CityItems;
import dark.world.CityFixtures;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.AiSystem;
import rpg.ai.Npc;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.item.Inventory;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.objects.Container;
import rpg.objects.Furniture;
import rpg.objects.GroundItem;

/**
 * Jim: things you take off a shelf yourself. In your hand it's still the shop's until the till.
 * Chris: Jim's ledger of what's "held" is gone. It's off the shelf or it's on the shelf, and you can see which. I needed that to be simple.
 */
public final class Shelves {
    /** Past the wall and still not paid (m). */
    private static final double OUT = 1;
    /** How long somebody can forget they were shopping (s), and how long a thing lies on the shop floor before it's tidied. */
    private static final double FORGOT = 5, TIDY = 60;
    /** Chris: Hoodie, this is your Trade.BAG typed out again, because yours is private to econ and I was told to keep my hands off. Open it up and I'll bin this. */
    private static final int ARMFUL = 5;
    private final Rpg g;
    private final City city;
    private final SmartObjects smart;
    /** Whose shelf is whose. */
    private final Map<Furniture, String> racks = new HashMap<>();
    private static final class Visit { Furniture f; float[] at; double began, asked, pressed = -99; boolean gaveUp; }
    private final Map<Long, Visit> visits = new HashMap<>();
    /** Residents with something in their hand, and when they last thought about it. */
    private final Map<Long, Double> baskets = new HashMap<>();
    private final Map<GroundItem, Double> floor = new HashMap<>();
    private Map<String, Integer> had = new HashMap<>();
    private boolean fresh = true;
    private double next;

    Shelves(Rpg g, City city, SmartObjects smart) { this.g = g; this.city = city; this.smart = smart; }

    void bind() {
        racks.clear();
        for (var e : CityFixtures.FURNITURE.entrySet()) {
            String place = e.getKey().substring(0, e.getKey().indexOf('/')); Furniture f = e.getValue();
            if (f.kind != Furniture.Kind.SHELVES || !f.name.startsWith("Store shelves") || city.stores.get(place) == null) continue;
            racks.put(f, place); if (!(f.service instanceof Rack)) f.service = new Rack(f.service);
        }
    }
    void load() { fresh = true; visits.clear(); baskets.clear(); floor.clear(); had.clear(); next = 0; }

    // ------------------------------------------------------------------ what's where
    private List<Stores.Line> goods(Stores.Store s) { List<Stores.Line> l = new ArrayList<>(); for (var x : s.lines.values()) if (x.def() != null && !CityItems.firearm(x.def())) l.add(x); return l; }
    /** The thing in front of them: the goods are laid out along the shelf, end to end. */
    public Stores.Line facing(Actor a, Furniture f) {
        var s = city.stores.get(racks.get(f)); if (s == null) return null; var l = goods(s); if (l.isEmpty()) return null;
        float w = SmartObjects.wide(f), along = (a.x - f.x) * (float) Math.cos(f.yaw()) - (a.z - f.z) * (float) Math.sin(f.yaw());
        return l.get(Math.clamp((int) ((along / w + .5f) * l.size()), 0, l.size() - 1));
    }
    /** Somewhere to stand for that one, on whichever side there's floor. */
    public float[] spot(Actor a, Furniture f, Stores.Line want) {
        var l = goods(city.stores.get(racks.get(f))); float w = SmartObjects.wide(f), u = ((l.indexOf(want) + .5f) / l.size() - .5f) * w, c = (float) Math.cos(f.yaw()), s = (float) Math.sin(f.yaw());
        float deep = Math.min(f.width(), f.depth()) / 2 + .45f; float[] best = null; double near = 1e9;
        for (float v : new float[]{-deep, deep}) {
            float x = f.x + u * c + v * s, z = f.z - u * s + v * c;
            if (!g.vox.navigation.validPoint(x, f.floor, z, d -> !d.locked)) continue;
            double d = Math.hypot(a.x - x, a.z - z); if (d < near) { near = d; best = new float[]{x, f.floor, z}; }
        }
        return best;
    }
    /** The very one that's going, on their side of it. Not the shelf in general. */
    private SmartObjects.Pose pack(Actor a, Furniture f, Stores.Line l) {
        var all = goods(city.stores.get(racks.get(f))); float w = SmartObjects.wide(f), d = Math.min(f.width(), f.depth()); int side = (a.x - f.x) * Math.sin(f.yaw()) + (a.z - f.z) * Math.cos(f.yaw()) > 0 ? 1 : -1;
        float[] p = rpg.render.Props.packAt(w, d, f.h, all.size(), all.indexOf(l), Math.clamp(l.qty, 1, ROW), side); return new SmartObjects.Pose(Actor.Use.SHELF, p[0], p[1], p[2], SmartObjects.TAKE, -1);
    }
    private record Held(Inventory in, int slot, ItemStack s) {}
    private static List<Held> on(Actor a, String shop) {
        List<Held> l = new ArrayList<>();
        for (Inventory i : a.grids()) for (int k = 0; k < i.size(); k++) { ItemStack s = i.get(k); if (s != null && s.unpaid != null && (shop == null || shop.equals(s.unpaid))) l.add(new Held(i, k, s)); }
        return l;
    }
    /** How many things of that shop's they've got and haven't paid for. */
    public int basket(Actor a, String shop) { int n = 0; for (Held h : on(a, shop)) n += h.s.amount; return n; }

    public List<ItemDef> holding(Actor a, String shop) { List<ItemDef> l = new ArrayList<>(); for (Held h : on(a, shop)) for (int k = 0; k < h.s.amount; k++) l.add(h.s.def); return l; }
    // ------------------------------------------------------------------ taking and putting back
    public String take(Actor a, String shop, Stores.Line l) {
        if (l == null || l.qty <= 0) return "Sold out";
        var s = city.stores.get(shop); ItemStack one = new ItemStack(l.def(), 1, s.clerk, false, 0); one.unpaid = shop;
        if (!a.canStore(one)) return "No room";
        g.state.mint(l.def(), 1); a.store(one); l.qty--; a.shopping = l.def();
        if (a == g.player) had.merge(key(shop, l.sku), 1, Integer::sum); else baskets.put(a.id, g.time);
        lay(); return null;
    }
    /** All of it, back where it came from. */
    public void putBack(Actor a, String shop) {
        for (Held h : on(a, shop)) {
            // Chris: what take() hands you, not what was in the pocket: that one says 0 by now. I was putting nothing back, very carefully
            ItemStack s = h.in.take(h.slot, h.s.amount); shelve(s);
            if (a == g.player) had.merge(key(s.unpaid, s.def.id), -s.amount, Integer::sum);
        }
        baskets.remove(a.id); a.shopping = null; look();
    }
    /** Not a thing any more, just a number on the shop's count again. */
    private void shelve(ItemStack s) { g.state.burn(s.def, s.amount); var l = line(s); if (l != null) l.qty += s.amount; }
    private Stores.Line line(ItemStack s) { var shop = city.stores.get(s.unpaid); return shop == null ? null : shop.line(s.def.id); }
    private static String key(String shop, String sku) { return shop + "/" + sku; }

    /** The till: the ordinary sale, one thing at a time. What they won't sell him stays in his hand and stays theirs. */
    public String pay(String shop) {
        var s = city.stores.get(shop); String why = null;
        for (Held h : on(g.player, shop)) for (int n = h.s.amount; n > 0 && why == null; n--) {
            var l = line(h.s); int x = h.in.x(h.slot), y = h.in.y(h.slot); boolean turned = h.in.turned(h.slot);
            ItemStack one = h.in.take(h.slot, 1); l.qty++;   // back on the count for the second it takes to sell it
            why = city.services.buy(s, l.sku, 1);
            if (why == null) { g.state.burn(one.def, 1); had.merge(key(shop, l.sku), -1, Integer::sum); }
            else { l.qty--; if (!h.in.putAt(one, x, y, turned) && !g.player.store(one)) g.objects.drop(one, g.player.x, g.player.y, g.player.z); }
        }
        look(); return why;
    }

    /** Out the door with it, or down his neck: that's theft. It left the stock when he picked it up. */
    private void theft(String shop, Map<String, Integer> what) {
        var s = city.stores.get(shop); long worth = 0; List<String> names = new ArrayList<>();
        for (var e : what.entrySet()) { var l = s.line(e.getKey()); if (l == null) continue; worth += l.price * e.getValue(); names.add(l.name()); }
        Furniture shelf = null; for (var e : racks.entrySet()) if (e.getValue().equals(shop)) { shelf = e.getKey(); break; }
        int seen = g.law.crime(g.player, "THEFT", s.clerk, (int) worth, shelf, g.state.newRequestId());
        g.state.commit("Shoplifted", city.me, 0, DevCity.CITY, 0, String.join(", ", names) + " from " + s.name + (seen > 0 ? " (seen)" : " (unseen)"));
        city.say("You didn't pay for that.");
    }

    // ------------------------------------------------------------------ residents
    /** Their shopping, before the till. True: still busy at the shelf. */
    public boolean fetch(Npc n, String shop) {
        if (baskets.containsKey(n.id)) { baskets.put(n.id, g.time); return false; }
        if (smart.instant || !racks.containsValue(shop)) return false;
        Visit v = visits.get(n.id);
        if (v == null) { v = new Visit(); v.began = g.time; visits.put(n.id, v); }
        v.asked = g.time;
        if (v.gaveUp) return false;
        var s = city.stores.get(shop); Stores.Line want = null;
        for (var l : s.lines.values()) if (l.qty > 0 && l.def() != null && CityItems.filling(l.sku) && (want == null || l.price < want.price)) want = l;
        // nothing left, or he can't get at it. He asks at the counter, same as anybody
        if (want == null || g.time - v.began > 90) { v.gaveUp = true; return false; }
        if (v.f == null || smart.wrecked(v.f) || !v.f.exists()) {
            v.f = null; double near = 1e9;
            for (var e : racks.entrySet()) if (e.getValue().equals(shop) && e.getKey().exists() && !smart.wrecked(e.getKey())) {
                float[] at = spot(n, e.getKey(), want); if (at == null) continue;
                double d = Math.hypot(n.x - at[0], n.z - at[2]) + 3 * g.roll(n.id + e.getKey().id, (long) (g.state.minutes / 1440)); if (d < near) { near = d; v.f = e.getKey(); v.at = at; }
            }
            if (v.f == null) { v.gaveUp = true; return false; }
        }
        if (g.time - v.pressed < 2.5) { g.ai.desire(n, AiSystem.A_HOLD); return true; }
        if (!g.ai.brain().travel(n, v.at[0], v.at[1], v.at[2], false, .5f)) return true;
        g.ai.desire(n, AiSystem.A_HOLD); final Stores.Line l = want; var at = pack(n, v.f, l); float c = (float) Math.cos(v.f.yaw()), sn = (float) Math.sin(v.f.yaw());
        n.wantYaw = (float) Math.atan2(n.x - (v.f.x + at.u() * c + at.v() * sn), n.z - (v.f.z - at.u() * sn + at.v() * c)); n.nextThink = 0;
        if (Math.abs(Actor.wrap(n.wantYaw - n.yaw)) > .2f) return true;   // turn round first. Simon, your lot reach behind themselves like they're after a seatbelt
        v.pressed = g.time;
        smart.press(n, v.f, at, () -> {
            for (int k = Math.min(ARMFUL, l.qty); k > 0; k--) if (k == 1 || city.money.tax.total(l.price * k) <= city.trade.purse(n)) { while (k-- > 0 && take(n, shop, l) == null); break; }
        });
        return true;
    }
    /** At the till. It goes on the counter and the sale's the ordinary one, right after this. */
    public void counter(Npc n) { visits.remove(n.id); if (baskets.containsKey(n.id)) putBack(n, null); }

    // ------------------------------------------------------------------ keeping count
    void update() {
        if (g.time < next && !fresh) return;
        next = g.time + .5;
        // Chris: Jim, that's your missing sandwich. A loaded game wakes you at home or in hospital, so the thing "walked out" with him. Now it goes back up, he never stole it
        if (fresh) { fresh = false; int left = 0; for (Held h : on(g.player, null)) { var p = DevCity.placeOrNull(h.s.unpaid); if (p == null || !p.inside(g.player.x, g.player.z)) { left += h.s.amount; shelve(h.in.take(h.slot, h.s.amount)); } }
            if (left > 0) city.say("What you hadn't paid for went back.");  for (Npc n : g.npcs) if (!on(n, null).isEmpty()) baskets.put(n.id, g.time); sweep(); had = mine(); }
        visits.values().removeIf(v -> g.time - v.asked > 30);
        for (long id : List.copyOf(baskets.keySet())) {
            if (!(g.actor(id) instanceof Npc n)) { baskets.remove(id); continue; }
            if (!n.alive || n.ragdoll != 0 || n.fearOf != 0 || n.fightTarget != 0) spill(n);
            else if (!n.loaded || n.duty != null || g.law.inCustody(n) || g.time - baskets.get(id) > FORGOT) putBack(n, null);
        }
        Actor me = g.player;
        if (!me.alive || g.law.inCustody(me)) { putBack(me, null); reclaim(null); had.clear(); }
        else {
            // walked out with it
            for (String shop : racks.values().stream().distinct().toList()) {
                var p = DevCity.placeOrNull(shop); var l = on(me, shop); if (l.isEmpty() || p == null) continue;
                double off = Math.hypot(Math.max(0, Math.max(p.x0 - me.x, me.x - p.x1 - 1)), Math.max(0, Math.max(p.z0 - me.z, me.z - p.z1 - 1))); if (off < OUT) continue;
                Map<String, Integer> what = new HashMap<>(); for (Held h : l) { what.merge(h.s.def.id, h.s.amount, Integer::sum); steal(h.s); }
                for (String sku : what.keySet()) had.remove(key(shop, sku));
                theft(shop, what);
            }
            // or it's not on him and not on the floor: eaten, or stuffed in something
            var now = mine(); boolean less = false; for (var e : had.entrySet()) if (now.getOrDefault(e.getKey(), 0) < e.getValue()) less = true;
            if (less) {
                sweep(); now = mine(); Map<String, Map<String, Integer>> gone = new HashMap<>();
                for (var e : had.entrySet()) { int k = e.getValue() - now.getOrDefault(e.getKey(), 0); int cut = e.getKey().indexOf('/'); if (k > 0) gone.computeIfAbsent(e.getKey().substring(0, cut), x -> new HashMap<>()).put(e.getKey().substring(cut + 1), k); }
                for (var e : gone.entrySet()) { reclaim(e.getKey()); theft(e.getKey(), e.getValue()); }
            }
            had = now;
        }
        // whatever's on the shop floor goes back up when he isn't there to see it
        for (var it = floor.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next(); GroundItem i = e.getKey();
            if (i.removed) { it.remove(); continue; }
            if (g.time - e.getValue() < TIDY || Math.hypot(me.x - i.x, me.z - i.z) < 14) continue;
            var k = key(i.stack.unpaid, i.stack.def.id); if (had.containsKey(k)) had.merge(k, -i.stack.amount, Integer::sum);
            shelve(i.stack); i.vanish(g); it.remove();
        }
        look();
    }
    private static void steal(ItemStack s) { long from = s.owner; s.unpaid = null; s.owner = 0; s.markStolen(from); }
    /** His, on him or on the floor where he let go of it. */
    private Map<String, Integer> mine() {
        Map<String, Integer> m = new HashMap<>(); for (Held h : on(g.player, null)) m.merge(key(h.s.unpaid, h.s.def.id), h.s.amount, Integer::sum);
        for (GroundItem i : floor.keySet()) if (!i.removed) m.merge(key(i.stack.unpaid, i.stack.def.id), i.stack.amount, Integer::sum);
        return m;
    }
    private void sweep() { for (var o : g.objects.everything()) if (o instanceof GroundItem i && !i.removed && i.stack.unpaid != null) floor.putIfAbsent(i, g.time); }
    /** Marked things in boxes. Null: they go back to the shop. A shop: he's hidden them, they're stolen. */
    private void reclaim(String hidden) {
        List<Container> all = new ArrayList<>(smart.insides()); for (var o : g.objects.everything()) if (o instanceof Container c && !c.removed) all.add(c);
        for (Container c : all) for (int k = 0; k < c.contents.size(); k++) {
            ItemStack s = c.contents.get(k); if (s == null || s.unpaid == null || hidden != null && !hidden.equals(s.unpaid)) continue;
            if (hidden != null) steal(s); else shelve(c.contents.take(k, s.amount));
        }
    }
    /** Frightened, hit or dead: it ends up on the floor. */
    private void spill(Npc n) {
        baskets.remove(n.id); n.shopping = null;
        for (Held h : on(n, null)) { ItemStack s = h.in.take(h.slot, h.s.amount); GroundItem i = g.objects.dropFrom(n, s, .2f); floor.put(i, g.time); had.merge(key(s.unpaid, s.def.id), s.amount, Integer::sum); }
    }
    /** What's in front of you on the shelf: one gone is one gap, up to a full row. */
    private static final int ROW = 8;
    private void lay() {
        for (var e : racks.entrySet()) {
            Furniture f = e.getKey(); var s = city.stores.get(e.getValue()); if (s == null) { f.lots = null; continue; }
            // from down the street, and what's left of it once it's smashed: quarters will do
            if (s.restockTo > 0 && (g.wreckage == null || !g.wreckage.states.containsKey(f.id))) { int have = 0, room = 0; for (var x : s.lines.values()) { have += Math.min(x.qty, s.restockTo); room += s.restockTo; } f.show(4 - Math.clamp((int) Math.ceil(have * 4.0 / Math.max(1, room)), 0, 4)); }
            var l = goods(s); if (f.lots == null || f.lots.length != l.size()) f.lots = new int[l.size()];
            for (int i = 0; i < f.lots.length; i++) f.lots[i] = Math.clamp(l.get(i).qty, 0, ROW);
        }
    }
    /** What each of them is carrying about, so it's in their hand on screen. Nothing's saved but the marks. */
    private void look() {
        lay();
        List<Actor> who = new ArrayList<>(); who.add(g.player); for (long id : baskets.keySet()) if (g.actor(id) != null) who.add(g.actor(id));
        for (Actor a : who) { a.shopping = null; if (!city.smart.counters.laid(a)) for (Held h : on(a, null)) a.shopping = h.s.def; }
    }

    // ------------------------------------------------------------------ the prompt
    private final class Rack implements Furniture.Service {
        private final Furniture.Service was;
        Rack(Furniture.Service was) { this.was = was; }
        @Override public boolean alone(Furniture f, String action) { return was != null && was.alone(f, action); }
        @Override public List<Option> options(Rpg r, Actor a, Furniture f) {
            List<Option> o = new ArrayList<>(was == null ? List.of() : was.options(r, a, f)); if (a != g.player) return o;
            var l = facing(a, f); String why = smart.wrecked(f) ? "Broken" : l == null || l.qty <= 0 ? "Sold out" : null;
            o.add(Option.when(why == null, "take", l == null ? "Take" : "Take " + l.name().toLowerCase(), 16, why, g.cfg.interactRange + .4f));
            if (basket(a, racks.get(f)) > 0) o.add(Option.on("return", "Put back", 14, g.cfg.interactRange + .4f));
            return o;
        }
        @Override public Result perform(Rpg r, Actor a, Furniture f, String action, long req) {
            if (!action.equals("take") && !action.equals("return")) return was == null ? null : was.perform(r, a, f, action, req);
            if (a != g.player) return null;
            if (smart.wrecked(f)) return Result.no("Broken");
            String shop = racks.get(f);
            if (action.equals("return")) { if (basket(a, shop) == 0) return Result.no("Nothing to put back"); smart.work(f, () -> putBack(a, shop)); return Result.ok(); }
            var l = facing(a, f); if (l == null || l.qty <= 0) return Result.no("Sold out");
            smart.work(f, pack(a, f, l), () -> { String no = take(a, shop, l); if (no != null) city.notices.refuse(no); });
            return Result.ok();
        }
    }
}
