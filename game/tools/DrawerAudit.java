package dark.econ;

import java.util.Arrays;

/** Standalone checks for the physical share of the store account. */
public final class DrawerAudit {
    public static void main(String[] args) {
        Ledger bank = new Ledger();
        bank.external("float", "Float");
        bank.open("shop", "Shop", 0);
        if (!bank.transfer("float", "shop", 6000, "Opening", bank.newEvent())) throw new AssertionError();
        Stores stores = new Stores(bank);
        Stores.Store shop = new Stores.Store("test", "Shop", "shop", "", false, 0, 0);
        stores.stores.put(shop.id, shop);
        for (int dollars = 0; dollars <= 6000; dollars++) {
            shop.openingFloat(dollars);
            int[] before = shop.drawer.clone();
            if (Arrays.stream(before).sum() != Math.min(3000, dollars)
                    || Arrays.stream(before).anyMatch(v -> v < 0 || v > 1000)) throw new AssertionError("float " + dollars);
            var original = stores.save();
            Arrays.fill(shop.drawer, 0);
            stores.load(original);
            if (!Arrays.equals(before, shop.drawer)) throw new AssertionError("merged bundles " + dollars);
            Arrays.fill(shop.drawer, 0);
            shop.depositCash(dollars);
            int expected = Math.min(dollars, 5000);
            if (shop.bundles() != (expected + 999) / 1000 || Arrays.stream(shop.drawer).sum() != expected
                    || Arrays.stream(shop.drawer).anyMatch(v -> v < 0 || v > 1000)) throw new AssertionError(dollars);
            shop.drawerOpen = true;
            var save = stores.save();
            Arrays.fill(shop.drawer, 0);
            shop.drawerOpen = false;
            stores.load(save);
            if (!shop.drawerOpen || Arrays.stream(shop.drawer).sum() != expected) throw new AssertionError("load " + dollars);
            shop.reconcileDrawer(dollars / 2);
            if (Arrays.stream(shop.drawer).sum() != dollars / 2) throw new AssertionError("funds " + dollars);
        }
        Arrays.fill(shop.drawer, 0);
        int[] deposits = {1, 999, 237, 17, 1000};
        for (int value : deposits) shop.depositCash(value);
        stores.load(stores.save());
        if (!Arrays.equals(shop.drawer, deposits)) throw new AssertionError("distinct cash objects");
        shop.depositCash(6000);
        if (Arrays.stream(shop.drawer).sum() != 5000) throw new AssertionError("overflow");
        System.out.println("6001 drawer limits, funding and save round trips passed");
    }
}
