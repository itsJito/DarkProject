package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.item.CityItems;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/** Alpha 0.0.0.6's acceptance checks: each section starts from a clean scene (CityChecks004.fresh). */
final class CityChecks006 {
    private CityChecks006() {}

    static void all() {
        CityChecks004.fresh(); meleeHolster();
        CityChecks004.fresh(); robberyNoSale();
    }

    /** (gamefixes) The holster key puts a melee weapon away and takes it out again. */
    static void meleeHolster() {
        t.section("006 melee holster");
        var p = g.player;
        p.eq.set(ItemDef.Slot.MAIN, new ItemStack(CityItems.BAT, 1, c.me, false, 0));
        g.state.mint(CityItems.BAT, 1);
        p.sheathed = false; p.sheatheAt = g.time - 5; p.armsUsedAt = g.time;
        t.frames(10);
        ItemStack bat = p.eq.get(ItemDef.Slot.MAIN);
        c.loadout.holsterKey();
        t.frames(60);
        boolean inPack = false; for (var grid : p.grids()) for (ItemStack s : grid.stacks()) if (s.def == bat.def) inPack = true;
        t.need("the holster key puts the bat away into the pack, leaving bare fists", p.sheathed && p.main() == null && inPack);
        p.eq.set(ItemDef.Slot.MAIN, null);
    }

    /** (gamefixes) A robbed store will not sell to the robber, and nothing is sold at gunpoint. */
    static void robberyNoSale() {
        t.section("006 no sale after robbery");
        var s = c.stores.get("store");
        String sku = s.lines.keySet().iterator().next();
        c.services.robbedAt.put("store", g.state.minutes);
        String why = c.services.buy(s, sku, 1);
        t.need("the robbed store refuses the robber (" + why + ")", why != null);
        c.services.robbedAt.remove("store");
    }
}
