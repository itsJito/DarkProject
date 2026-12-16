package dark.tools;

import dark.City;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.item.ItemDef;
import rpg.item.Items;

/**
 * Tools (gamefixes 0.0.1.1): a kit carried apart from the pockets. A tool is never dropped or seized on death and never
 * taken into the escrow on arrest; it stays with its owner. In custody (a cell, jail, prison) it is out of reach: the
 * kit is still theirs, but nothing in it can be used until they are free. A tool found or bought as an item goes
 * straight into the kit.
 */
public final class Tools {
    private final Rpg g;
    private final City city;
    private final Map<Long, EnumSet<Tool>> kits = new HashMap<>();
    private float absorbIn;

    public Tools(Rpg g, City city) { this.g = g; this.city = city; }

    /** A tool: its id, what it is called, what it does, and the item it is when loose in the world. */
    public enum Tool {
        LOCKPICK("lockpick", "Lockpick", "Bypasses locked doors, gates, safes and containers.");
        public final String id, title, what;
        Tool(String id, String title, String what) { this.id = id; this.title = title; this.what = what; }
        public ItemDef item() { return switch (this) { case LOCKPICK -> Items.LOCKPICK; }; }
        public static Tool of(String id) { for (Tool t : values()) if (t.id.equals(id)) return t; return null; }
        public static Tool ofItem(ItemDef d) { for (Tool t : values()) if (t.item() == d) return t; return null; }
    }

    /** Whether the kit holds a tool (whether or not it can be used now). */
    public boolean owns(Actor a, Tool t) { var k = kits.get(a.id); return k != null && k.contains(t); }
    /** Whether a tool can be used now: owned, and its owner not in custody. */
    public boolean has(Actor a, Tool t) { return owns(a, t) && !held(a); }
    /** In custody (a cell, jail, prison): the kit is out of reach. */
    public boolean held(Actor a) { return a == g.player ? city.law.custodial() || g.law.inCustody(a) : g.law.inCustody(a); }
    /** Why a tool cannot be used now (null: it can). */
    public String refusal(Actor a, Tool t) {
        if (!owns(a, t)) return "Needs a " + t.title.toLowerCase();
        if (held(a)) return "Your tools are held while you are in custody";
        return null;
    }
    public void give(Actor a, Tool t) {
        if (kits.computeIfAbsent(a.id, k -> EnumSet.noneOf(Tool.class)).add(t) && a == g.player)
            city.notices.post(t.title + " added to your tools.");
    }
    public void take(Actor a, Tool t) { var k = kits.get(a.id); if (k != null) k.remove(t); }
    public List<Tool> kit(Actor a) { var k = kits.get(a.id); return k == null ? List.of() : new ArrayList<>(k); }

    /** A tool picked up or bought as an item goes into the kit (the item itself is used up in the move). */
    public void update(float dt) {
        if ((absorbIn -= dt) > 0) return;
        absorbIn = 0.5f;
        var p = g.player;
        if (p == null || !p.alive) return;
        for (var grid : p.grids()) for (int i = 0; i < grid.size(); i++) {
            var s = grid.get(i);
            Tool t = s == null ? null : Tool.ofItem(s.def);
            if (t == null) continue;
            give(p, t);
            grid.set(i, null);
            g.state.burn(s.def, s.amount);
        }
    }

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (var e : kits.entrySet()) if (!e.getValue().isEmpty()) {
            List<String> ids = new ArrayList<>();
            for (Tool t : e.getValue()) ids.add(t.id);
            m.put(String.valueOf(e.getKey()), ids);
        }
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        kits.clear();
        for (var e : m.entrySet()) {
            var set = EnumSet.noneOf(Tool.class);
            for (Object o : (List<Object>) e.getValue()) { Tool t = Tool.of(String.valueOf(o)); if (t != null) set.add(t); }
            if (!set.isEmpty()) kits.put(Long.parseLong(e.getKey()), set);
        }
    }
}
