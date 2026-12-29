package rpg.item;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** David: things move all the way or they don't move. */
class ShiftTest {
    private static ItemDef def(String id, int w, int h, boolean stacks) { ItemDef d = new ItemDef("shift_" + id, id); d.gw = w; d.gh = h; d.stackable = stacks; return d; }
    private static final ItemDef CASE = def("case", 3, 2, false), ROD = def("rod", 1, 3, false), NUT = def("nut", 1, 1, true);
    private static int all(Inventory i) { return i.stacks().stream().mapToInt(s -> s.amount).sum(); }

    @Test void aFullBoxTakesNothinAndNobodyLosesNothin() {
        Inventory me = new Inventory(4, 2), box = new Inventory(3, 2); me.add(new ItemStack(ROD, 1)); box.add(new ItemStack(CASE, 1));
        var was = ItemIO.inventory(me); var in = ItemIO.inventory(box);
        assertEquals("No room", Inventory.shift(me, 0, 1, box, null)); assertEquals(was, ItemIO.inventory(me)); assertEquals(in, ItemIO.inventory(box));
    }
    @Test void aTurnedThingLandsTurned() {
        Inventory me = new Inventory(4, 4), box = new Inventory(3, 1); me.add(new ItemStack(ROD, 1));
        assertNull(Inventory.shift(me, 0, 1, box, new int[]{0, 0, 1})); assertTrue(me.isEmpty()); assertTrue(box.turned(box.at(2, 0)));
    }
    @Test void halfAStackGoesAndHalfStays() {
        Inventory me = new Inventory(4, 1), box = new Inventory(2, 1); me.add(new ItemStack(NUT, 9));
        assertNull(Inventory.shift(me, 0, 4, box, new int[]{1, 0, 0})); assertEquals(5, all(me)); assertEquals(4, all(box));
        assertNull(Inventory.shift(me, 0, 2, me, new int[]{3, 0, 0})); assertEquals(5, all(me)); assertEquals(2, me.stacks().size());
        assertNull(Inventory.shift(me, me.at(3, 0), 2, me, new int[]{0, 0, 0})); assertEquals(1, me.stacks().size()); assertEquals(5, all(me));
    }
    @Test void twoThingsTradePlaces() {
        Inventory me = new Inventory(3, 2), box = new Inventory(3, 3); me.add(new ItemStack(CASE, 1)); box.putAt(new ItemStack(ROD, 1), 0, 0, true);
        assertNull(Inventory.shift(box, 0, 1, me, new int[]{0, 0, 1})); assertEquals(ROD, me.stacks().get(0).def); assertEquals(CASE, box.stacks().get(0).def);
        Inventory tight = new Inventory(3, 1); tight.add(new ItemStack(ROD, 1)); var was = ItemIO.inventory(tight);
        assertEquals("No room", Inventory.shift(tight, 0, 1, box, new int[]{0, 0, 1})); assertEquals(was, ItemIO.inventory(tight)); assertEquals(1, box.stacks().size());
    }
    @Test void aBagKeepsWhatsInItAndDontGoInItself() {
        Inventory me = new Inventory(5, 5), box = new Inventory(5, 5); ItemDef bag = def("bag", 2, 2, false); bag.bagW = 3; bag.bagH = 3; ItemStack b = new ItemStack(bag, 1); b.inner.add(new ItemStack(NUT, 7)); me.add(b);
        assertNotNull(Inventory.shift(me, 0, 1, me.get(0).inner, null)); assertNull(Inventory.shift(me, 0, 1, box, null)); assertEquals(7, all(box.stacks().get(0).inner));
    }

    @Test void fiveToACell() {
        var soda = dark.item.CityItems.SODA; var v = new Inventory(3, 1); v.container = false;
        assertTrue(v.add(new ItemStack(soda, 12))); assertEquals(java.util.List.of(5, 5, 2), v.stacks().stream().map(s -> s.amount).toList());
        assertFalse(v.canAdd(new ItemStack(soda, 4))); assertFalse(v.add(new ItemStack(soda, 4))); assertEquals(12, v.count(soda));
        assertTrue(v.add(new ItemStack(soda, 3))); assertEquals(15, v.count(soda));
        var w = new Inventory(6, 1); for (int i = 0; i < 6; i++) assertTrue(w.putAt(new ItemStack(soda, 1), i, 0, false)); assertTrue(w.sort()); assertEquals(java.util.List.of(5, 1), w.stacks().stream().map(s -> s.amount).toList());
        var hot = new ItemStack(soda, 4, 7, true, 0); var x = new Inventory(4, 1); x.add(hot); x.add(new ItemStack(soda, 4, 9, true, 0)); assertEquals(2, x.stacks().size()); int mine = 0; for (var s : x.stacks()) mine += s.victims().getOrDefault(7L, 0); assertEquals(4, mine);
    }
    @Test void sixtyRoundsAndTwoGrenades() {
        var v = new Inventory(8, 5); assertTrue(v.add(new ItemStack(dark.item.CityItems.PISTOL_AMMO, 150))); assertTrue(v.add(new ItemStack(dark.item.CityItems.GRENADE, 5)));
        assertEquals(java.util.List.of(1, 2, 2, 30, 60, 60), v.stacks().stream().map(s -> s.amount).sorted().toList());
    }
    @Test void oldPilesComeApart() {
        var row = new java.util.HashMap<String, Object>(ItemIO.stack(new ItemStack(dark.item.CityItems.PISTOL_AMMO, 150))); row.put("x", 3); row.put("y", 2); row.put("r", false);
        var v = new Inventory(8, 5); ItemIO.homeless.clear(); ItemIO.inventory(v, java.util.List.of(row));
        assertEquals(60, v.get(v.at(3, 2)).amount); assertEquals(150, v.count(dark.item.CityItems.PISTOL_AMMO)); assertEquals(3, v.stacks().size()); assertTrue(ItemIO.homeless.isEmpty());
        var hand = new java.util.ArrayList<Object>(); for (var s : ItemDef.Slot.values()) hand.add(s == ItemDef.Slot.MAIN ? ItemIO.stack(new ItemStack(dark.item.CityItems.GRENADE, 5)) : null);
        var eq = new Equipment(); ItemIO.equipment(eq, hand); assertEquals(2, eq.get(ItemDef.Slot.MAIN).amount); assertEquals(3, ItemIO.homeless.stream().mapToInt(s -> s.amount).sum()); ItemIO.homeless.clear();
    }
}
