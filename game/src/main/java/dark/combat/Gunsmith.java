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
 * The Gunstore's modification service (GDD 7.4). It works on one individual gun the resident owns and can reach - carried,
 * or kept in their Gunstore Locker - and changes only that gun. Fitting a part checks the class's compatibility table,
 * the part's stock (or one the resident carries), the price and the account the price must come from, and room for the
 * part it replaces; then it debits, takes the part from stock and fits it in one step. A removed or replaced part goes to
 * the resident's pack, and the whole change is refused when there is no room for it. The paid upgrade and the finishes
 * work the same way: previewing is free and changes nothing; confirming pays and applies.
 */
public final class Gunsmith {
    private final Rpg g;
    private final City city;
    public static final String STORE = "gunstore";

    public Gunsmith(Rpg g, City city) { this.g = g; this.city = city; }

    /** The guns the resident owns and can reach here: carried, then those in their Gunstore Locker. */
    public List<ItemStack> accessible() {
        List<ItemStack> l = new ArrayList<>();
        for (ItemStack s : city.loadout.carried()) if (city.loadout.owns(city.me, s)) l.add(s);
        var locker = city.loadout.gunstoreLocker();
        if (locker != null) for (ItemStack s : locker.contents.stacks()) if (CityItems.firearm(s.def) && city.loadout.owns(city.me, s)) l.add(s);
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

    /** Fits a part to a gun (replacing what is in that slot, which goes to the pack). */
    public String fit(ItemStack gun, String partId) {
        String closed = open(); if (closed != null) return closed;
        if (!accessible().contains(gun)) return "That gun isn't yours to modify here.";
        Guns.Model m = Guns.model(gun.def);
        Guns.Part p = Guns.PARTS.get(partId);
        if (m == null || p == null) return "Unknown part.";
        if (!Guns.compatible(m, p)) return p.name() + " doesn't fit a " + m.cls().label.toLowerCase().replaceAll("s$", "") + ".";
        if (partId.equals(Guns.mod(gun, p.slot()))) return "Already fitted.";
        ItemDef item = Guns.partItem(partId);
        boolean own = g.player.has(item, 1);
        var line = city.stores.get(STORE).line(item.id);
        if (!own && (line == null || line.qty <= 0)) return p.name() + " is out of stock.";
        String replaced = Guns.mod(gun, p.slot());
        if (replaced != null && !room(Guns.partItem(replaced))) return "No room in your pack for the " + Guns.PARTS.get(replaced).name().toLowerCase() + " this replaces.";
        String why = pay(fitPrice(p, own), p.name() + " fitted to " + gun.def.name);
        if (why != null) return why;
        if (own) { g.player.takeItems(item, 1); } else city.stores.take(city.stores.get(STORE), item.id, 1);
        if (replaced != null) g.give(g.player, Guns.partItem(replaced), 1);
        Guns.setMod(gun, p.slot(), partId);
        g.state.commit("GunModified", city.me, gun.origin, dark.world.DevCity.CITY, 0, gun.def.name + ": " + p.name() + (replaced != null ? " (replacing " + replaced + ")" : ""));
        return null;
    }

    /** Takes a part off (free): it goes to the pack, or the removal is refused. */
    public String remove(ItemStack gun, String slot) {
        String closed = open(); if (closed != null) return closed;
        if (!accessible().contains(gun)) return "That gun isn't yours to modify here.";
        String part = Guns.mod(gun, slot);
        if (part == null) return "Nothing fitted there.";
        if (!room(Guns.partItem(part))) return "No room in your pack for it.";
        g.give(g.player, Guns.partItem(part), 1);
        Guns.setMod(gun, slot, null);
        g.state.commit("GunModified", city.me, gun.origin, dark.world.DevCity.CITY, 0, gun.def.name + ": " + part + " removed");
        return null;
    }

    /** The paid statistical upgrade, one level at a time. */
    public String upgrade(ItemStack gun) {
        String closed = open(); if (closed != null) return closed;
        if (!accessible().contains(gun)) return "That gun isn't yours to modify here.";
        int lv = Guns.upgrade(gun);
        if (lv >= Guns.UPGRADE_MAX) return "Fully upgraded.";
        String why = pay(Guns.UPGRADE_PRICE[lv + 1], Guns.UPGRADE_NAME + " " + (lv + 1) + " on " + gun.def.name);
        if (why != null) return why;
        Guns.setMod(gun, "upgrade", String.valueOf(lv + 1));
        g.state.commit("GunUpgraded", city.me, gun.origin, dark.world.DevCity.CITY, 0, gun.def.name + " level " + (lv + 1));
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

    private boolean room(ItemDef d) { return g.player.inv.canAdd(new ItemStack(d, 1)); }
}
