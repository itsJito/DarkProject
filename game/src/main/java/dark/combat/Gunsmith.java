package dark.combat;

import dark.City;
import dark.item.CityItems;
import dark.item.Guns;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/**
 * The Gunstore's modification service. It works on one individual gun the resident owns and can reach - carried,
 * or kept in their Gunstore Locker - and changes only that gun. Fitting a part checks the class's compatibility table,
 * the part's stock (or one the resident carries), the price and the account the price must come from, and room for the
 * part it replaces; then it debits, takes the part from stock and fits it in one step. A part that needs another (a light
 * on a pistol needs the tactical frame) is fitted with it as one bundle. A removed or replaced part goes to the pack, and
 * the whole change is refused when there is no room for it. Finishes work the same way: previewing is free and changes
 * nothing; confirming pays and applies.
 */
public final class Gunsmith {
    private final Rpg g;
    private final City city;
    public static final String STORE = "gunstore";

    public Gunsmith(Rpg g, City city) { this.g = g; this.city = city; }

    /** The guns the resident owns and can reach here: carried, then those in their gun lockers. */
    public List<ItemStack> accessible() {
        List<ItemStack> l = new ArrayList<>();
        for (ItemStack s : city.loadout.carried()) if (city.loadout.owns(city.me, s)) l.add(s);
        for (int k = 1; k <= Loadout.LOCKERS; k++) for (ItemStack s : city.loadout.gunstoreLocker(k).contents.stacks()) if (CityItems.firearm(s.def) && city.loadout.owns(city.me, s)) l.add(s);
        return l;
    }

    private String open() {
        var s = city.stores.get(STORE);
        if (s == null) return "The Gunstore isn't open.";
        if (!city.staffed(s)) return "Nobody is at the counter.";
        if (city.enforcement.restricted(STORE)) return "The Gunstore is closed by police order for now.";
        return null;
    }
    private String pay(long price, String what) {
        if (price <= 0) return null;
        var out = city.money.retail(city.me, city.stores.get(STORE).account, price, what, city.ledger.newEvent());
        return out.ok() ? null : out.message();
    }

    /** The price of fitting a part: the part (unless the resident brings their own) and the fitting. */
    public long fitPrice(Guns.Part p, boolean own) { return (own ? 0 : p.price()) + 40; }
    /** Everything fitting this part takes: whatever it needs that isn't on yet, then the part itself. */
    public List<Guns.Part> bundle(ItemStack gun, Guns.Part p) {
        List<Guns.Part> l = new ArrayList<>(Guns.missing(Guns.model(gun.def), Guns.mods(gun), p));
        l.add(p);
        return l;
    }
    /** The whole bundle's price, each part as bought or brought. */
    public long bundlePrice(ItemStack gun, Guns.Part p) {
        long t = 0;
        for (Guns.Part q : bundle(gun, p)) t += fitPrice(q, g.player.has(Guns.partItem(q.id()), 1));
        return t;
    }

    /**
     * Fits a part, and anything it needs with it, in one go: every part checked for fit and stock, the pack checked for
     * room for whatever comes off, one payment for the lot, then the swap. Any refusal and nothing changes.
     */
    public String fit(ItemStack gun, String partId) {
        String closed = open(); if (closed != null) return closed;
        if (!accessible().contains(gun)) return "That gun isn't yours to modify here.";
        Guns.Model m = Guns.model(gun.def);
        Guns.Part p = Guns.PARTS.get(partId);
        if (m == null || p == null) return "Unknown part.";
        if (!Guns.compatible(m, p)) return p.name() + " doesn't fit the " + gun.def.name + ".";
        if (partId.equals(Guns.mod(gun, p.slot()))) return "Already fitted.";
        var store = city.stores.get(STORE);
        List<Guns.Part> set = bundle(gun, p);
        List<ItemDef> off = new ArrayList<>();
        long price = 0;
        for (Guns.Part q : set) {
            ItemDef item = Guns.partItem(q.id());
            boolean own = g.player.has(item, 1);
            var line = store.line(item.id);
            if (!own && (line == null || line.qty <= 0)) return q.name() + " is out of stock.";
            String there = Guns.mod(gun, q.slot());
            if (there != null) off.add(Guns.partItem(there));
            price += fitPrice(q, own);
        }
        // what comes off goes in the pack: all of it has to fit
        if (!off.isEmpty()) {
            var trial = new rpg.item.Inventory(g.player.inv.w, g.player.inv.h);
            for (var st : g.player.inv.stacks()) trial.add(st.copy(st.amount));
            for (ItemDef d : off) if (!trial.add(new ItemStack(d, 1))) return "No room in your pack for the " + d.name.toLowerCase() + " this replaces.";
        }
        String why = pay(price, (set.size() > 1 ? "Parts fitted to " : p.name() + " fitted to ") + gun.def.name);
        if (why != null) return why;
        StringBuilder note = new StringBuilder();
        for (Guns.Part q : set) {
            ItemDef item = Guns.partItem(q.id());
            if (g.player.has(item, 1)) { g.player.takeItems(item, 1); g.state.burn(item, 1); } else city.stores.take(store, item.id, 1);
            String there = Guns.mod(gun, q.slot());
            if (there != null) g.give(g.player, Guns.partItem(there), 1);
            Guns.setMod(gun, q.slot(), q.id());
            note.append(note.length() == 0 ? "" : ", ").append(q.name());
        }
        g.state.commit("GunModified", city.me, gun.origin, dark.world.DevCity.CITY, 0, gun.def.name + ": " + note);
        return null;
    }

    /** Takes a part off (free), with anything that hangs off it: they all go to the pack, or none of them move. */
    public String remove(ItemStack gun, String slot) {
        String closed = open(); if (closed != null) return closed;
        if (!accessible().contains(gun)) return "That gun isn't yours to modify here.";
        String part = Guns.mod(gun, slot);
        if (part == null) return "Nothing fitted there.";
        List<Guns.Part> set = new ArrayList<>(Guns.dependents(Guns.model(gun.def), Guns.mods(gun), slot));
        set.add(Guns.PARTS.get(part));
        var trial = new rpg.item.Inventory(g.player.inv.w, g.player.inv.h);
        for (var st : g.player.inv.stacks()) trial.add(st.copy(st.amount));
        for (Guns.Part q : set) if (!trial.add(new ItemStack(Guns.partItem(q.id()), 1))) return "No room in your pack for the " + q.name().toLowerCase() + ".";
        for (Guns.Part q : set) { g.give(g.player, Guns.partItem(q.id()), 1); Guns.setMod(gun, q.slot(), null); }
        g.state.commit("GunModified", city.me, gun.origin, dark.world.DevCity.CITY, 0, gun.def.name + ": " + part + " removed" + (set.size() > 1 ? " with " + (set.size() - 1) + " dependent part(s)" : ""));
        return null;
    }

    /** A finish (paint): consumes one paint kit from the store's declared stock. */
    public String finish(ItemStack gun, String finishId) {
        String closed = open(); if (closed != null) return closed;
        if (!accessible().contains(gun)) return "That gun isn't yours to modify here.";
        Guns.Finish f = Guns.finish(finishId);
        String now = Guns.mod(gun, "finish");
        if (f.id().equals(now == null ? "factory" : now)) return "It already has that finish.";
        var line = city.stores.get(STORE).line("paint_kit");
        if (f.price() > 0 && (line == null || line.qty <= 0)) return "Out of paint for refinishing.";
        String why = pay(f.price(), f.name() + " on " + gun.def.name);
        if (why != null) return why;
        if (f.price() > 0) city.stores.take(city.stores.get(STORE), "paint_kit", 1);
        Guns.setMod(gun, "finish", f.id().equals("factory") ? null : f.id());
        g.state.commit("GunRefinished", city.me, gun.origin, dark.world.DevCity.CITY, 0, gun.def.name + ": " + f.name());
        return null;
    }

}
