package dark.ai;

import dark.City;
import dark.item.CityItems;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.AiSystem;
import rpg.ai.Npc;
import rpg.item.ItemStack;
import rpg.objects.Container;
import rpg.objects.Furniture;

/** Jim: what's left of dinner. It gets carried out by whoever ate it, and the city empties the bins on Mondays. */
public final class Rubbish {
    /** Meals at home to a bagful, and how far anybody walks with one (m). */
    private static final int BAGFUL = 3; private static final double WALK = 90;
    private static final double ROUND = 6;   // o'clock
    private final Rpg g; private final City city;
    private final Map<Long, Integer> scraps = new HashMap<>();
    private final Map<Long, Double> since = new HashMap<>();
    private long emptied = -1; public int binned, collected;
    public Rubbish(Rpg g, City city) { this.g = g; this.city = city; }

    public static boolean bin(Furniture f) { return f.kind == Furniture.Kind.TRASH_CAN || f.kind == Furniture.Kind.WHEEL_BIN || f.kind == Furniture.Kind.DUMPSTER; }
    public Container inside(Furniture f) { return city.smart.larder(f, "Trash", false); }
    private boolean whole(Furniture f) { return f.exists() && (g.wreckage == null || !g.wreckage.damaged(f)); }

    /** Ate in. */
    public void scraps(Npc n) { scraps.merge(n.id, 1, Integer::sum); }
    public int scrapsOf(Npc n) { return scraps.getOrDefault(n.id, 0); }

    /** What he's holding, in it. Null when it's gone in. */
    public String toss(Actor a, Furniture f, ItemStack s) {
        if (!whole(f)) return "Broken";
        if (s == null) return "Empty hands";
        if (!inside(f).contents.add(s)) return "Full";
        binned++; g.state.commit("Binned", a.id, f.id, f.jurisdiction(), 0, s + " in the " + f.label().toLowerCase(Locale.ROOT));
        return null;
    }
    private Furniture nearest(Npc n) {
        Furniture best = null; double d = WALK;
        for (Furniture f : g.objects.furniture) if (bin(f) && whole(f) && Math.abs(f.floor - n.y) < 6) { double q = Math.hypot(f.x - n.x, f.z - n.z); if (q < d && city.life.scenarios.available(f, n) && inside(f).contents.copy().add(new ItemStack(CityItems.TRASH_BAG, 1))) { d = q; best = f; } }
        return best;
    }
    /** Bag in his hand, from the door to the bin. It's gone when it lands. */
    public static boolean carrying(Npc n) { return n.routine != null && "taking the rubbish out".equals(n.routine.doing) && n.inv.has(CityItems.TRASH_BAG, 1); }
    /** Nothing better on: take it out. True while that's what they're at. */
    boolean out(Npc n, Routine r) {
        boolean has = n.inv.has(CityItems.TRASH_BAG, 1);
        if (!has && scrapsOf(n) < BAGFUL) return false;
        if (!has) {
            if (Math.hypot(n.x - n.homeX, n.z - n.homeZ) > 6) return false;   // it's at home, so are they or it waits
            ItemStack bag = new ItemStack(CityItems.TRASH_BAG, 1);
            if (!n.canStore(bag)) return false;
            g.state.mint(CityItems.TRASH_BAG, 1); n.store(bag); scraps.merge(n.id, -BAGFUL, Integer::sum); since.put(n.id, g.time);
        }
        // couldn't get there: it stays in the hall till they next think of it
        double from = since.computeIfAbsent(n.id, k -> g.time);
        if (g.time - from > 120) { if (g.time - from > 420) since.remove(n.id); return false; }
        Furniture f = nearest(n); if (f == null) return false;
        if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
        r.activity = Routine.Activity.LEISURE; r.doing = "taking the rubbish out"; n.lastOutcome = r.doing;
        float[] o = f.front(); float off = (f.facing % 2 == 0 ? f.depth() : f.width()) / 2 + .55f, x = f.x + o[0] * off, z = f.z + o[1] * off;
        if (!city.life.travel(n, x, f.floor, z, 1f)) return true;
        g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(n.x - f.x, n.z - f.z);
        if (n.using(g.time) > 0) return true;
        since.remove(n.id);
        city.smart.throwIn(n, f, () -> { var s = n.takeItems(CityItems.TRASH_BAG, 1); if (s != null && !s.isEmpty() && toss(n, f, s.getFirst()) != null) n.store(s.getFirst()); });
        return true;
    }

    /** Monday, first thing: the city's been round. Whatever was in there has left town. */
    public void update() {
        long day = g.state.day(); double h = g.state.hourOfDay();
        long last = day; int back = Math.floorMod(g.state.weekday() - 1, 7); last -= back; if (back == 0 && h < ROUND) last -= 7;
        if (emptied < 0) { emptied = last; return; }
        if (last <= emptied) return;
        emptied = last;
        for (Furniture f : g.objects.furniture) if (bin(f) && city.smart.hasLarder(f)) {
            var in = inside(f).contents;
            for (ItemStack s : new ArrayList<>(in.stacks())) { g.state.burnWhole(s); collected += s.amount; }
            in.clear();
        }
        g.state.commit("BinsEmptied", 0, 0, dark.world.DevCity.CITY, 0, collected + " things so far");
    }

    public Map<String, Object> save() {
        Map<String, Object> m = new HashMap<>(), s = new HashMap<>();
        scraps.forEach((k, v) -> { if (v > 0) s.put(Long.toString(k), v); });
        m.put("emptied", emptied); if (!s.isEmpty()) m.put("scraps", s); return m;
    }
    @SuppressWarnings("unchecked") public void load(Map<String, Object> m) {
        scraps.clear(); since.clear(); emptied = m.get("emptied") instanceof Number v ? v.longValue() : -1;
        for (var e : ((Map<String, Object>) m.getOrDefault("scraps", Map.of())).entrySet()) scraps.put(Long.parseLong(e.getKey()), ((Number) e.getValue()).intValue());
    }
}
