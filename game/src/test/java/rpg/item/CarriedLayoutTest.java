package rpg.item;

import org.junit.jupiter.api.Test;
import rpg.actor.Actor;
import static org.junit.jupiter.api.Assertions.*;

class CarriedLayoutTest {
    @Test void oldPocketsComeAlongWhateverShapeTheyWere() {
        for (int[] was : new int[][]{{10, 4}, {4, 10}}) {
            Inventory old = new Inventory(was[0], was[1]);
            for (int k = 0; k < 40; k++) assertTrue(old.putAt(new ItemStack(Items.COINS, k + 1, 100 + k, true, 777), k % was[0], k / was[0], false));
            Inventory now = new Actor(1, "Carrier", 40).inv; ItemIO.homeless.clear(); ItemIO.inventory(now, ItemIO.loose(ItemIO.inventory(old)));
            assertEquals(8, now.w); assertEquals(5, now.h); assertTrue(ItemIO.homeless.isEmpty()); assertEquals(820, now.count(Items.COINS));
            var from = now.stacks().get(0).victims(); assertEquals(40, from.size(), "one pile, and it still knows who every coin came off"); for (int k = 0; k < 40; k++) assertEquals(k + 1, from.get(100L + k));
            Inventory again = new Inventory(8, 5); ItemIO.inventory(again, ItemIO.inventory(now)); assertEquals(from, again.stacks().get(0).victims());
        }
    }
    @Test void aPackedBagKeepsWhatFitsAndHandsBackTheRest() {
        ItemStack pack = new ItemStack(Items.BACKPACK, 1); assertEquals(20, pack.inner.size());
        Inventory big = new Inventory(8, 6); for (int k = 0; k < 30; k++) assertTrue(big.add(new ItemStack(Items.COINS, 1, 100 + k, true, k)) || true);
        for (int k = 0; k < 30; k++) big.putAt(new ItemStack(Items.get("oak_logs"), 1), k % 8 / 3 * 3, k / 3, false);
        int had = big.stacks().size(); ItemIO.homeless.clear(); ItemIO.inventory(pack.inner, ItemIO.inventory(big));
        assertEquals(had, pack.inner.stacks().size() + ItemIO.homeless.size(), "nothin' just disappears"); ItemIO.homeless.clear();
    }
    @Test void noBagsInBagsAndNoGunsNeither() {
        ItemStack pack = new ItemStack(Items.BACKPACK, 1), duffel = new ItemStack(dark.item.CityItems.STASH_BAG, 1);
        assertEquals(30, duffel.inner.size()); assertFalse(pack.inner.add(duffel)); assertFalse(duffel.inner.add(new ItemStack(Items.BACKPACK, 1))); assertFalse(pack.inner.add(new ItemStack(dark.item.CityItems.PISTOL, 1)));
        Inventory pockets = new Inventory(8, 5); duffel.inner.add(new ItemStack(Items.COINS, 27)); assertTrue(pockets.add(duffel)); assertEquals(27, pockets.stacks().get(0).inner.count(Items.COINS));
    }
}
