package dark;

import static dark.CityChecks.*;

import dark.life.Wardrobe;
import java.util.HashSet;
import java.util.Map;

/** What clothes cost, and where the next lot comes from. CITY_ONLY=clothingEconomy */
final class CityChecksClothes {
    private CityChecksClothes() {}

    /** Andrew's sky over our town. CITY_ONLY=cityClouds */
    static void cityClouds() {
        t.section("Weather: clouds, fog and rain over the town");
        CityChecksEvents.bind(); CityChecksEvents.hour(11);
        var was = g.player; float x = was.x, z = was.z;
        for (String kind : new String[]{"Sunny", "Clouds", "Rain", "Dense Fog"}) {
            boolean ok = true; float cloud = g.timeSystem.weather.overcast, fog = g.timeSystem.weather.fog;
            try { g.weatherSystem.force(kind, x, z, 600); } catch (RuntimeException e) { ok = false; System.out.println("    no weather called " + kind + ": " + e.getMessage()); }
            g.controller.camPitch = .5f; g.controller.camYaw = 2.2f; t.frames(90); t.shot("sky-" + kind.replace(" ", ""));
            ok &= kind.equals("Sunny") || Math.abs(g.timeSystem.weather.overcast - cloud) + Math.abs(g.timeSystem.weather.fog - fog) > .05f;
            t.need(kind + " is up", ok);
        }
    }

    static void clothingEconomy() {
        t.section("Clothing: catalog, prices, tills and vans");
        Wardrobe w = c.wardrobe;
        var bad = new StringBuilder(); var names = new HashSet<String>();
        for (var l : w.catalog.values()) {
            int lo = l.tier().equals("T1") ? 5 : l.tier().equals("T2") ? 19 : 70, hi = l.tier().equals("T1") ? 75 : l.tier().equals("T2") ? 370 : 8500;
            if (l.price() < lo || l.price() > hi) bad.append(l.code()).append(" $").append(l.price()).append("; ");
            if (l.id() < 10000 || l.id() > 89999 || !names.add(l.name())) bad.append(l.code()).append(" id or name; ");
        }
        t.need("176 garments, own id, own name, priced inside their tier (" + bad + ")", w.catalog.size() == 176 && bad.isEmpty());
        var ids = new HashSet<Integer>(); boolean match = true;
        for (var s : w.shop.values()) match &= ids.add(s.line.id()) && s.price == s.line.price() && s.name.equals(s.line.name()) && s.qty >= 0 && s.qty <= 5;
        t.need("the " + w.shop.size() + " on sale are all in it, once each, at sticker", match && w.shop.size() == 176);
        for (var e : Map.of("tee_white", 18L, "shorts_navy", 17L, "suit_vest", 495L, "pinstripe_jacket_navy", 420L, "loafers_black", 99L, "gold_chain", 225L, "bandana", 10L, "shades", 29L).entrySet())
            t.need(w.shop.get(e.getKey()).name + " $" + w.shop.get(e.getKey()).price, w.shop.get(e.getKey()).price == e.getValue());
        // off the boat with a hundred and nothing on
        long dressed = 0; for (String slot : new String[]{"top", "legs", "shoes"}) dressed += w.shop.values().stream().filter(s -> s.slot.equals(slot)).mapToLong(s -> s.price).min().orElse(999);
        t.need("dressed for $27, so $100 goes somewhere ($" + dressed + ", $" + c.money.tax.total(dressed) + " with tax)", dressed == 26 && c.money.tax.total(dressed) == 27);

        // sell one down and the shop pays for more
        atWork("stylist"); w.orders.clear();
        for (var s : w.shop.values()) s.qty = Math.max(s.qty, 3);
        w.salonSupply = 12;
        var tee = w.shop.get("tee_white");
        c.money.pay(FUNDS, c.me, 200, dark.econ.Money.Route.POCKET, "clothes money", c.ledger.newEvent(), false);
        tee.qty = 3;
        long p0 = pocket(), till = c.ledger.balance(w.salonAccount);
        String no = w.buy("tee_white", true);
        t.need("bought at $18 and tax (" + no + ")", no == null && p0 - pocket() == c.money.tax.total(18) && c.ledger.balance(w.salonAccount) - till == 18 && tee.qty == 2);
        till = c.ledger.balance(w.salonAccount);
        int placed = w.restock(g.state.minutes);
        t.need("one order, paid for, nothing on the shelf yet", placed == 1 && w.orders.size() == 1 && tee.qty == 2 && till - c.ledger.balance(w.salonAccount) == 3 * w.wholesale(tee));
        t.need("not ordered twice", w.restock(g.state.minutes) == 0 && w.orders.size() == 1);
        double due = w.orders.getFirst().due();
        w.deliver(due - 1); boolean early = tee.qty != 2;
        var saved = w.save(); w.load(saved);
        t.need("the van's still coming after a load", w.orders.size() == 1 && w.orders.getFirst().due() == due && tee.qty == 2);
        w.deliver(due); w.deliver(due);
        t.need("it lands once: five on the shelf", !early && tee.qty == 5 && w.orders.isEmpty());
        double m = 1 - w.wholesale(tee) / 18.0;
        t.need("they make " + Math.round(m * 100) + "% on it", m >= .20 && m <= .35);

        // skint
        long all = c.ledger.balance(w.salonAccount);
        c.ledger.transfer(w.salonAccount, "biz:supplier", all, "check: till emptied", c.ledger.newEvent());
        tee.qty = 0; w.salonSupply = 0;
        t.need("no money, no van", w.restock(g.state.minutes) == 0 && w.orders.isEmpty() && w.buy("tee_white", false) != null);
        c.ledger.transfer("biz:supplier", w.salonAccount, all, "check: till put back", c.ledger.newEvent());
        t.need("salon supplies get ordered too", w.restock(g.state.minutes) == 2 && w.orders.stream().anyMatch(d -> d.sku().isEmpty() && d.qty() == 12));
        w.deliver(g.state.minutes + 91);
        t.need("and land", w.salonSupply == 12 && tee.qty == 5);
        t.need("a waistcoat pawns for more than a tee, and less than it cost", dark.econ.Pawn.offerFor(dark.item.CityItems.garment("suit_vest", "", 0).value, 100) > 100 && dark.econ.Pawn.offerFor(dark.item.CityItems.garment("suit_vest", "", 0).value, 100) < 495);

        CityChecks004.standIn("clothing", "counter"); use("clothing/Shop counter"); t.frames(20);
        if (g.ui.screen instanceof dark.ui.ClothesScreen cs) { cs.selected = "buy:suit_vest"; t.frames(10); t.shot("clothes-shop"); }
        close();
        // the whole rail on a body, one after another
        String[][] fits = {{"hula_camp", "camo_cargo", "strap_sandals", "straw_sunhat", "retro_round", "woven_cord"}, {"flyy_court", "court_shorts", "flyy_rook_gold", "swaggys_cap", "hurai", "cotton_socks"},
                {"satin_blouse", "tiger_split", "gold_heel", "leopard_scarf", "cat_eye", "diamond_earrings"}, {"ruby_crystal", "court_heel", "sovereign_chain", "gold_charm"}, {"rust_slim", "painter_jeans", "worn_boots_brown", "biker_distressed", "hockey_mask"},
                {"silk_cuban", "relaxed_walnut", "horsebit_brown", "walnut_blazer", "navigators", "gold_analog"}, {"stripe_crop", "cargo_mini", "platform_boots", "neon_cap", "body_chain"}, {"clokked_hoodie", "swaggys_track", "forest_runners", "gingham_bucket", "nore_skull"}};
        for (int k = 0; k < fits.length; k++) {
            for (String slot : Wardrobe.SLOTS) w.remove(slot);
            boolean on = true;
            for (String sku : fits[k]) { var s = w.shop.get(sku); var gm = w.add(s.sku, s.name, s.slot, s.index, s.color, "check"); w.wear(gm); on &= gm.worn && g.player.look.apparel.has(rpg.actor.Apparel.named(sku).position()); }
            t.need("outfit " + (k + 1) + " is on, every piece of it", on);
            use("clothing/Shop counter"); t.frames(45);
            if (g.ui.screen instanceof dark.ui.ClothesScreen) t.shot("clothes-fit-" + (k + 1));
            close();
        }
        for (String slot : Wardrobe.SLOTS) w.remove(slot);
        var slip = w.shop.get("ruby_slip"); var jeans = w.shop.get("painter_jeans");
        w.wear(w.add(slip.sku, slip.name, slip.slot, slip.index, slip.color, "check")); w.wear(w.add(jeans.sku, jeans.name, jeans.slot, jeans.index, jeans.color, "check"));
        t.need("no jeans over a dress, and it says why (" + w.clash("painter_jeans", "legs") + ")", w.worn("legs") == null && w.clash("painter_jeans", "legs") != null);
        w.remove("top");
        for (String sku : new String[]{"worn_tee_white", "worn_track_shorts", "worn_runners"}) { var s = w.shop.get(sku); w.wear(w.add(s.sku, s.name, s.slot, s.index, s.color, "check")); }
        use("clothing/Shop counter"); t.frames(20);
        if (g.ui.screen instanceof dark.ui.ClothesScreen cs) { cs.selected = "buy:worn_runners"; t.frames(10); t.shot("clothes-starter"); }
        close();
    }
}
