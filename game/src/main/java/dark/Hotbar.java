package dark;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dark.item.CityItems;
import rpg.Rpg;
import rpg.interact.Option;
import rpg.item.Inventory;
import rpg.item.ItemStack;

/**
 * The five-slot hotbar: each slot holds a reference to a carried, usable, non-firearm stack - never a copy -
 * and the number keys submit that stack's normal use or equip action. Firearms use the weapon selector instead.
 *
 * <p>The reference follows the stack: if it is merged into another stack of the same kind, the slot moves to the
 * surviving stack; if it is used up, dropped, sold, stored or taken, the slot clears and says why. Nothing stored
 * elsewhere is ever used in its place. Several slots may name the same stack; one press uses it once.
 */
public final class Hotbar {
    public static final int SLOTS = 5;
    private final Rpg g;
    private final City city;
    private final ItemStack[] refs = new ItemStack[SLOTS];
    /** When each slot was last pressed (for the slot's flash and the bar's fade-in). */
    public final double[] usedAt = {-99, -99, -99, -99, -99};
    public double changedAt = -99;

    Hotbar(Rpg g, City city) { this.g = g; this.city = city; }

    public ItemStack get(int k) { return k < 0 || k >= SLOTS ? null : refs[k]; }

    /** Why a stack cannot go on the hotbar (null: it can). */
    public String refusal(ItemStack s) {
        if (s == null) return "Nothing there";
        if (CityItems.firearm(s.def)) return "Guns use the wheel";
        if (!carried(s)) return "Not carried";
        if (useOption(s) == null && !worn(s)) return s.def.name + " has nothing to use it for.";
        return null;
    }
    public String assign(int k, ItemStack s) {
        if (k < 0 || k >= SLOTS) return "No such slot";
        String why = refusal(s);
        if (why != null) return why;
        refs[k] = s; changedAt = g.time;
        return null;
    }
    /** Puts the stack in the first empty slot (or reports it is already there, or that the bar is full). */
    public String assignFirstFree(ItemStack s) {
        for (int k = 0; k < SLOTS; k++) if (refs[k] == s) return s.def.name + " is already on hotbar " + (k + 1) + ".";
        for (int k = 0; k < SLOTS; k++) if (refs[k] == null) { String why = assign(k, s); if (why == null) city.notices.post("Slot " + (k + 1) + ": " + s.def.name); return why; }
        return "Hotbar full";
    }
    public void clear(int k) { if (k >= 0 && k < SLOTS && refs[k] != null) { refs[k] = null; changedAt = g.time; } }

    /** A number key: the slot's stack used by its normal action (equip, eat, drink, put on...). */
    public void use(int k) {
        reconcile();
        ItemStack s = get(k);
        if (s == null) return;
        usedAt[k] = g.time;
        useCarried(s);
    }

    public void useCarried(ItemStack s) {
        if (worn(s)) {
            // already equipped: a weapon comes up into the hands; anything worn stays as it is
            if (s == g.player.eq.get(rpg.item.ItemDef.Slot.MAIN) && g.player.sheathed) g.combat.sheathe(g.player, false);
            return;
        }
        for (Inventory grid : g.player.grids()) {
            int slot = indexOf(grid, s);
            if (slot < 0) continue;
            Option op = useOption(grid, slot);
            if (op == null) { city.notices.refuse("No use here"); return; }
            if (!op.enabled()) { city.notices.refuse(op.reason() != null ? op.reason() : "Not now"); return; }
            var p = g.player;
            ItemStack had = p.eq.get(rpg.item.ItemDef.Slot.MAIN);
            boolean out = p.inHand(g.time);
            g.items.perform(p, grid, slot, op.id());
            if (p.eq.get(rpg.item.ItemDef.Slot.MAIN) == s && had != s) p.swapTo(g.time, out ? had : null);
            reconcile();
            return;
        }
    }

    /**
     * Brings every slot up to date with what is actually carried: a stack that was merged moves to the surviving stack of
     * the same kind and owner; one that is gone clears, with the reason posted once.
     */
    public void reconcile() {
        for (int k = 0; k < SLOTS; k++) {
            ItemStack s = refs[k];
            if (s == null || carried(s) && s.amount > 0) continue;
            ItemStack survivor = s.amount > 0 ? sameKind(s) : null;
            if (survivor != null) { refs[k] = survivor; continue; }
            refs[k] = null; changedAt = g.time;
            city.notices.post("Slot " + (k + 1) + " empty: " + s.def.name);
        }
    }

    // ------------------------------------------------------------------ what counts as carried and usable
    private boolean worn(ItemStack s) { for (ItemStack w : g.player.eq.stacks()) if (w == s) return true; return false; }
    private boolean carried(ItemStack s) {
        if (worn(s)) return true;
        for (Inventory grid : g.player.grids()) if (indexOf(grid, s) >= 0) return true;
        return false;
    }
    private ItemStack sameKind(ItemStack s) {
        for (Inventory grid : g.player.grids()) for (ItemStack c : grid.stacks()) if (c.def == s.def && c.owner == s.owner && c.stolen == s.stolen) return c;
        return null;
    }
    private static int indexOf(Inventory grid, ItemStack s) { for (int i = 0; i < grid.size(); i++) if (grid.get(i) == s) return i; return -1; }
    private Option useOption(ItemStack s) {
        for (Inventory grid : g.player.grids()) { int i = indexOf(grid, s); if (i >= 0) return useOption(grid, i); }
        return null;
    }
    /** The stack's normal action: its first option that is not dropping, examining, splitting or handing it over. */
    private Option useOption(Inventory grid, int slot) {
        for (Option op : g.items.options(g.player, grid, slot)) {
            String id = op.id();
            if (id.equals("drop") || id.equals("examine") || id.startsWith("split") || id.startsWith("give") || id.startsWith("rotate")) continue;
            return op;
        }
        return null;
    }

    // ------------------------------------------------------------------ save
    /** Saved by kind, serial and position among the carried stacks, and resolved again against what is carried on load. */
    public List<Object> save() {
        List<Object> l = new ArrayList<>();
        for (ItemStack s : refs) {
            if (s == null) { l.add(Map.of()); continue; }
            Map<String, Object> m = new HashMap<>();
            m.put("item", s.def.id); m.put("origin", s.origin); m.put("nth", nth(s));
            l.add(m);
        }
        return l;
    }
    @SuppressWarnings("unchecked")
    public void load(List<Object> l) {
        java.util.Arrays.fill(refs, null);
        if (l == null) return;
        for (int k = 0; k < Math.min(SLOTS, l.size()); k++) {
            if (!(l.get(k) instanceof Map<?, ?> raw) || raw.isEmpty()) continue;
            Map<String, Object> m = (Map<String, Object>) raw;
            String id = String.valueOf(m.get("item"));
            long origin = m.get("origin") instanceof Number n ? n.longValue() : 0;
            int nth = m.get("nth") instanceof Number n ? n.intValue() : 0;
            refs[k] = find(id, origin, nth);
        }
    }
    private List<ItemStack> carriedStacks() {
        List<ItemStack> all = new ArrayList<>(g.player.eq.stacks());
        for (Inventory grid : g.player.grids()) all.addAll(grid.stacks());
        return all;
    }
    private int nth(ItemStack s) { int n = 0; for (ItemStack c : carriedStacks()) { if (c == s) return n; if (c.def == s.def) n++; } return 0; }
    private ItemStack find(String id, long origin, int nth) {
        ItemStack byKind = null; int n = 0;
        for (ItemStack c : carriedStacks()) {
            if (!c.def.id.equals(id)) continue;
            if (origin != 0 && c.origin == origin) return c;
            if (n++ == nth) byKind = c;
        }
        return byKind;
    }
}
