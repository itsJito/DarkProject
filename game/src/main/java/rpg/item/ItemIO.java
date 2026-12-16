package rpg.item;

import astratto.util.Json;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Item stacks to and from save data: definition id, amount, owner, provenance, and a bag's own grid with it. A grid
 * keeps where each item lies in it (its corner and whether it is turned), so a load puts back the same arrangement.
 */
public final class ItemIO {
    private ItemIO() {}

    public static Map<String, Object> stack(ItemStack s) {
        if (s == null) return null;
        Map<String, Object> m = new HashMap<>();
        m.put("id", s.def.id); m.put("n", s.amount); m.put("owner", s.owner); m.put("stolen", s.stolen); m.put("origin", s.origin);
        if (s.def.maxCharges > 0) m.put("charges", s.charges);
        if (s.wear > 0) m.put("wear", (double) s.wear);
        if (s.mods != null && !s.mods.isEmpty()) m.put("mods", new HashMap<>(s.mods));
        if (s.stolen && s.victims().size() > 1) { Map<String, Object> v = new HashMap<>(); for (var e : s.victims().entrySet()) v.put(String.valueOf(e.getKey()), e.getValue()); m.put("victims", v); }
        if (s.inner != null && !s.inner.isEmpty()) m.put("inner", inventory(s.inner));
        return m;
    }

    @SuppressWarnings("unchecked")
    public static ItemStack stack(Object o) {
        if (!(o instanceof Map)) return null;
        Map<String, Object> m = (Map<String, Object>) o;
        ItemDef d = Items.saved(Json.str(m, "id", ""));
        if (d == null) return null;
        ItemStack s = new ItemStack(d, Json.integer(m, "n", 1), Json.lng(m, "owner", 0), Json.bool(m, "stolen", false), Json.lng(m, "origin", 0));
        if (s.inner != null) inventory(s.inner, Json.list(m, "inner"));
        if (d.maxCharges > 0) s.charges = Json.integer(m, "charges", d.maxCharges);
        s.wear = (float) Json.num(m, "wear", 0);
        Map<String, Object> mods = Json.obj(m, "mods");
        if (mods != null && !mods.isEmpty()) { s.mods = new java.util.TreeMap<>(); for (var e : mods.entrySet()) s.mods.put(e.getKey(), String.valueOf(e.getValue())); }
        Map<String, Object> v = Json.obj(m, "victims");
        if (v != null && !v.isEmpty()) { java.util.LinkedHashMap<Long, Integer> l = new java.util.LinkedHashMap<>(); for (var e : v.entrySet()) l.put(Long.parseLong(e.getKey()), ((Number) e.getValue()).intValue()); s.ledger(l); }
        return s;
    }

    /** A grid: each item with where it lies. */
    /** (0.5.0) What is lodged in a body (arrows, bolts, thrown blades): the item and where and how it sits. */
    public static List<Object> lodged(java.util.List<rpg.combat.CombatSystem.Stuck> stuck) {
        List<Object> l = new java.util.ArrayList<>();
        for (var s : stuck) {
            if (s.stack() == null) continue;
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("item", stack(s.stack()));
            m.put("at", java.util.List.of((double) s.lx(), (double) s.ly(), (double) s.lz(), (double) s.dx(), (double) s.dy(), (double) s.dz()));
            m.put("bones", java.util.List.of(s.anchorA(), s.anchorB()));
            l.add(m);
        }
        return l;
    }
    @SuppressWarnings("unchecked")
    public static void lodged(java.util.List<rpg.combat.CombatSystem.Stuck> stuck, List<Object> l, double now) {
        stuck.clear();
        if (l == null) return;
        for (Object o : l) {
            if (!(o instanceof Map<?, ?> raw)) continue;
            Map<String, Object> m = (Map<String, Object>) raw;
            ItemStack item = stack(m.get("item"));
            if (item == null) continue;
            List<Object> at = (List<Object>) m.get("at"), bones = (List<Object>) m.get("bones");
            float[] f = new float[6];
            for (int k = 0; k < 6 && at != null && k < at.size(); k++) f[k] = ((Number) at.get(k)).floatValue();
            int a = bones == null || bones.isEmpty() ? -1 : ((Number) bones.get(0)).intValue(), b = bones == null || bones.size() < 2 ? -1 : ((Number) bones.get(1)).intValue();
            stuck.add(new rpg.combat.CombatSystem.Stuck(item, f[0], f[1], f[2], f[3], f[4], f[5], now, a, b));
        }
    }
    public static List<Object> inventory(Inventory inv) {
        List<Object> l = new ArrayList<>();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.get(i);
            if (s == null) continue;
            Map<String, Object> m = stack(s);
            m.put("x", inv.x(i)); m.put("y", inv.y(i)); m.put("r", inv.turned(i));
            l.add(m);
        }
        return l;
    }

    /** Rotate an old 10-by-4 carried layout into 4-by-10 without repacking, loss or provenance changes. */
    public static List<Object> transpose(List<Object> saved) {
        List<Object> rotated = new ArrayList<>();
        if (saved == null) return rotated;
        for (Object value : saved) {
            if (!(value instanceof Map<?, ?> entry)) continue;
            Map<String, Object> item = new HashMap<>();
            for (var e : entry.entrySet()) item.put(e.getKey().toString(), e.getValue());
            if (item.containsKey("x")) {
                int x = Json.integer(item, "x", 0);
                item.put("x", Json.integer(item, "y", 0)); item.put("y", x);
                item.put("r", !Json.bool(item, "r", false));
            }
            rotated.add(item);
        }
        return rotated;
    }

    /** Puts a saved grid back: each item where it lay (or wherever it fits, for an old save without places). */
    @SuppressWarnings("unchecked")
    public static void inventory(Inventory inv, List<Object> l) {
        inv.clear();
        if (l == null) return;
        List<ItemStack> unplaced = new ArrayList<>();
        for (Object o : l) {
            ItemStack s = stack(o);
            if (s == null) continue;
            Map<String, Object> m = (Map<String, Object>) o;
            if (m.containsKey("x") && inv.putAt(s, Json.integer(m, "x", 0), Json.integer(m, "y", 0), Json.bool(m, "r", false))) continue;
            unplaced.add(s);
        }
        for (ItemStack s : unplaced) if (!inv.add(s)) System.err.println("[save] no room for " + s + " in a " + inv.w + " x " + inv.h + " grid");
    }

    public static List<Object> equipment(Equipment eq) {
        List<Object> l = new ArrayList<>();
        for (ItemDef.Slot s : ItemDef.Slot.values()) l.add(stack(eq.get(s)));
        return l;
    }

    public static void equipment(Equipment eq, List<Object> l) {
        eq.clear();
        if (l == null) return;
        ItemDef.Slot[] slots = ItemDef.Slot.values();
        for (int i = 0; i < l.size() && i < slots.length; i++) eq.set(slots[i], stack(l.get(i)));
    }
}
