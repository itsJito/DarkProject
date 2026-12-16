package rpg.law;

import rpg.Rpg;
import rpg.item.Inventory;
import rpg.item.ItemStack;

/** Provenance-aware confiscation shared by prison and death recovery. Originals never disappear. */
final class Property {
    private Property() {}
    static int confiscate(Rpg g, Inventory inventory) {
        int returned = 0;
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack item = inventory.get(i);
            if (item == null) continue;
            if (!item.stolen) { if (item.inner != null) returned += confiscate(g, item.inner); continue; }
            inventory.set(i, null);
            for (var victim : item.victims().entrySet()) {
                ItemStack back = item.copy(victim.getValue()); back.owner = victim.getKey(); back.stolen = false;
                var owner = g.actor(back.owner);
                if (owner == null || !owner.store(back)) {
                    var evidence = g.objects.custody();
                    if (!evidence.contents.add(back)) g.objects.drop(back, evidence.x, evidence.y, evidence.z);
                }
                returned += back.amount;
            }
        }
        return returned;
    }
}
