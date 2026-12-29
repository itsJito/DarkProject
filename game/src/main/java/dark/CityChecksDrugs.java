package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.fixture;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.econ.Drug;
import dark.econ.Haggle;
import dark.econ.Haggle.Move;
import dark.econ.Haggle.Reaction;
import dark.econ.Market;
import dark.econ.Money;
import dark.ai.Residents;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/** Chris: the drug side. What it is, how good it is, what it's worth, and that none of it turns up or goes missing on its own. */
final class CityChecksDrugs {
    private CityChecksDrugs() {}
    private static ItemDef def(Drug d) { return c.market.commodities.get(d.id).def(); }
    private static ItemStack of(Drug d, int n, int q) { var s = new ItemStack(def(d), n); Drug.quality(s, q); return s; }
    /** What he's carrying: which, how good, how much. */
    private static Map<String, Integer> on() { Map<String, Integer> m = new TreeMap<>(); for (var i : g.player.grids()) for (var s : i.stacks()) if (Drug.of(s.def) != null) m.merge(Drug.of(s.def) + " " + Drug.grade(s) + " " + Drug.quality(s), s.amount, Integer::sum); return m; }
    private static void empty() { for (Drug d : Drug.values()) { int n = g.player.count(def(d)); if (n > 0) { g.player.takeItems(def(d), n); g.state.burn(def(d), n); } } }
    private static void give(ItemStack s) { g.state.mint(s.def, s.amount); if (!g.player.store(s)) { g.state.burn(s.def, s.amount); t.need("room for " + s.def.name, false); } }

    private static void sober() { c.habits.load(null); g.player.stamina = g.player.maxStamina(); g.player.hp = g.player.maxHp(); g.player.cs.regenDelay = 0; }
    /** What's on the nineteen metres in front of him, by name. Null: run. */
    /** Room for a camera as well as for him. */
    private static boolean roomy(float x, float z, float yaw) { return CityChecks.inTheWay(x, z, x - (float) Math.sin(yaw) * 15, z - (float) Math.cos(yaw) * 15, 2, java.util.List.of()) == null; }
    private static String clear(float x, float z, float yaw) { return CityChecks.inTheWay(x, z, x - (float) Math.sin(yaw) * 19, z - (float) Math.cos(yaw) * 19, .4f, java.util.List.of()); }
    /** Somebody's always crossing. He waits for them. */
    private static void lane(float x, float z, float yaw) { String no = null; for (int i = 0; i < 900 && (no = clear(x, z, yaw)) != null; i++) t.frames(1); t.need("the way's clear" + (no == null ? "" : ": " + no), no == null); }
    /** Two seconds flat out: how far, and what it took out of him. */
    private static float[] dash(float x, float y, float z, float yaw) {
        lane(x, z, yaw); t.at(x, y, z, yaw); g.player.stamina = g.player.maxStamina(); g.controller.snapTo(yaw); var in = g.controller.in; in.forward = 1; in.sprint = true; t.frames(60); float ox = g.player.x, oz = g.player.z, had = g.player.stamina; t.frames(60);
        in.forward = 0; in.sprint = false; float[] r = {(float) Math.hypot(g.player.x - ox, g.player.z - oz), had - g.player.stamina}; t.frames(40); return r;
    }
    /** Three hundred of the same blow, what each came to. The dice even out over that many. */
    private static float beaten(rpg.ai.Npc by) { float sum = 0; var p = g.player; for (int i = 0; i < 300; i++) { p.hp = p.maxHp(); p.cs.staggered = 0; p.cs.iframes = 0; g.combat.resolve(by, p, 30, 0, ItemDef.DamageType.BLUNT, null, p.x, p.y + 1.1f, p.z, "a check", false); sum += p.maxHp() - p.hp; } p.hp = p.maxHp(); return sum / 300; }
    private static boolean near(double a, double b, double by) { return Math.abs(a - b) <= by; }

    /** Chris: does it do anything. Measured on him, not read off the list it came from. */
    static void drugEffects() {
        t.section("Drugs: what they do and for how long (GDD 4.8.13)"); var p = g.player; var h = c.habits; var S = dark.life.Habits.Stat.values(); g.ui.console.core.set("ai_ignore_player", "1");
        try {
            float x = dark.world.DevCity.spawnX, y = dark.world.DevCity.FLOOR, z = dark.world.DevCity.spawnZ, yaw = Float.NaN, sx = x, sz = z;
            // Chris: the old one looked down a line with no shoulders on it. Now it's the whole of him, and the start moves till it fits
            for (int k = 0; k < 300 && Float.isNaN(yaw); k++) for (int i = 0; i < 16 && Float.isNaN(yaw); i++) { double w = k * 2.4, d = .9 * Math.sqrt(k), a = i * Math.PI / 8; float ax = sx + (float) (Math.cos(w) * d), az = sz + (float) (Math.sin(w) * d); if (clear(ax, az, (float) a) == null) { x = ax; z = az; yaw = (float) a; } }
            t.need("nineteen metres to run in", !Float.isNaN(yaw)); if (Float.isNaN(yaw)) return; sober(); float[] plain = dash(x, y, z, yaw); System.out.printf("    (drugs) sober: %.2f m, %.1f stamina%n", plain[0], plain[1]);
            // the real way in, off the item
            t.at(x, y, z, yaw); empty(); var one = of(Drug.COCAINE, 1, 50); if (!Drug.loose(one)) Drug.toggle(one); give(one); int slot = -1; for (int i = 0; i < p.inv.size(); i++) if (p.inv.get(i) != null && Drug.of(p.inv.get(i).def) == Drug.COCAINE) slot = i;
            t.need("one in his pocket", slot >= 0); if (slot >= 0) { g.items.perform(p, p.inv, slot, "use_drug"); t.frames(240); } t.need("used it: gone, and six minutes of it (" + h.left(p, Drug.COCAINE) + ")", p.count(def(Drug.COCAINE)) == 0 && h.left(p, Drug.COCAINE) > 5.7 && h.left(p, Drug.COCAINE) <= 6);
            t.need("cocaine: focus comes back a quarter faster", near(p.drug(dark.life.Habits.Stat.FOCUS), 1.25, .001));
            for (Drug d : new Drug[]{Drug.METH, Drug.HEROIN, Drug.ECSTASY, Drug.COCAINE}) {
                sober(); h.use(p, d, 50); float[] r = dash(x, y, z, yaw); double fast = switch (d) { case METH -> 1.08; case HEROIN -> .75; case COCAINE -> 1.05; default -> 1; }, cost = switch (d) { case METH -> .5; case ECSTASY -> 1.15; default -> 1; };
                t.need(String.format(java.util.Locale.ROOT, "%s: runs %.2f of what he did, tires %.2f", d, r[0] / plain[0], r[1] / plain[1]), near(r[0] / plain[0], fast, .03) && (d == Drug.HEROIN || near(r[1] / plain[1], cost, .08)));
            }
            t.at(x, y, z, yaw); sober(); p.stamina = 5; t.frames(120); float rest = p.stamina - 5; sober(); h.use(p, Drug.WEED, 50); p.stamina = 5; t.frames(120); t.need(String.format(java.util.Locale.ROOT, "weed: gets his breath back %.2f as fast", (p.stamina - 5) / rest), near((p.stamina - 5) / rest, 1.3, .03));
            rpg.ai.Npc by = null; for (var n : g.npcs) if (n.alive && n.loaded && !n.watch() && (by == null || n.distTo(p) < by.distTo(p))) by = n; sober(); float all = beaten(by); h.use(p, Drug.HEROIN, 50); float less = beaten(by);
            t.need(String.format(java.util.Locale.ROOT, "heroin: the same 300 punches, %.1f each and then %.1f", all, less), all > 0 && near(less / all, .65, .08));
            // good stuff does more, rough does less, and it never does nothing
            for (int q : new int[]{10, 50, 75, 95}) { sober(); h.use(p, Drug.WEED, q); double want = switch (q) { case 10 -> 1.24; case 50 -> 1.3; case 75 -> 1.33; default -> 1.36; }; t.need(Drug.Grade.at(q) + " weed: " + p.drug(dark.life.Habits.Stat.REGEN), near(p.drug(dark.life.Habits.Stat.REGEN), want, .001)); }
            // how long, and what comes after
            double[] lasts = {8, 10, 12, 10, 6, 12, 12};
            for (Drug d : Drug.values()) {
                sober(); h.use(p, d, 50); double m = lasts[d.ordinal()]; c.elapsed.run((int) (m * 15) - 5); h.update(); boolean still = h.left(p, d) > 0; c.elapsed.run(10); h.update();
                t.need(d + ": there at " + (m * 15 - 5) / 15 + " minutes, gone after " + (m * 15 + 5) / 15, still && h.left(p, d) == 0); t.need(d + (d == Drug.METH || d == Drug.COCAINE || d == Drug.ECSTASY ? ": and he pays for it" : ": nothing after"), h.crashing(p, d) == (d == Drug.METH || d == Drug.COCAINE || d == Drug.ECSTASY));
                if (d == Drug.METH) { double full = p.maxStamina(); c.elapsed.run(160); h.update(); t.need("meth: seventy percent of his stamina, ten minutes", near(full / p.maxStamina(), .7, .001) && !h.crashing(p, d)); }
            }
            // acid: people get read wrong, and now and then it turns on him
            sober(); t.need("sober: reads people right", h.misreads(p) == 0); h.use(p, Drug.ACID, 50); t.need("acid: gets one in three wrong (" + h.misreads(p) + ")", near(h.misreads(p), .35, .001)); int bad = 0; float spread = 0; for (int i = 0; i < 60; i++) { if (h.left(p, Drug.ACID) < 2) h.load(null); if (h.left(p, Drug.ACID) <= 0) h.use(p, Drug.ACID, 50); boolean had = h.panicking(p) > 0; c.elapsed.run(15); h.update(); if (h.panicking(p) > 0 && !had) { bad++; spread = p.drug(dark.life.Habits.Stat.SPREAD); } }
            t.need("acid: panics now and then, " + bad + " in an hour of it, and his hands shake (" + spread + ")", bad >= 1 && bad <= 15 && spread > 1.2);
            rpg.ai.Npc trip = by; sober(); boolean ran = false; for (int i = 0; i < 120 && !ran; i++) { trip.fearOf = 0; if (h.left(trip, Drug.ACID) < 2) { h.load(null); h.use(trip, Drug.ACID, 50); } t.at(trip.x + 2, trip.y, trip.z, 0); c.elapsed.run(15); h.update(); ran = h.panicking(trip) > 0 && trip.fearOf != 0; }
            t.need(trip.name + " on acid: scared of whoever's nearest", ran); trip.fearOf = 0; h.load(null);
            // hooked
            sober(); h.use(p, Drug.HEROIN, 50); h.use(p, Drug.HEROIN, 95); t.need("heroin twice, one of them prime: 22 of 100 (" + h.need(p, Drug.HEROIN) + ")", near(h.need(p, Drug.HEROIN), 22, .001)); var kept = h.save(); double left = h.left(p, Drug.HEROIN); h.load(null); t.need("cleared", h.left(p, Drug.HEROIN) == 0 && p.drug(dark.life.Habits.Stat.HURT) == 1); h.load(kept); h.update(); t.need("saved halfway: still on it, still hooked", near(h.left(p, Drug.HEROIN), left, .01) && near(h.need(p, Drug.HEROIN), 22, .001) && p.drug(dark.life.Habits.Stat.SPEED) < .8);
            double want = h.need(p, Drug.HEROIN); c.elapsed.run(1440); h.update(); double at = h.need(p, Drug.HEROIN); c.elapsed.run(1440); h.update(); t.need("a clean day takes one off (" + at + ", then " + h.need(p, Drug.HEROIN) + ")", near(at - h.need(p, Drug.HEROIN), 1, .02) && want >= at);
            // what it looks like, from where he's stood and from across the street
            for (Drug d : new Drug[]{Drug.ACID, Drug.HEROIN, Drug.METH}) { sober(); t.at(x, y, z, yaw); h.use(p, d, 50); t.frames(100); t.shot("on-" + d.name().toLowerCase(java.util.Locale.ROOT)); }
            CityChecksEvents.jump(13); for (int k = 0, found = 0; k < 900 && found == 0; k++) for (int i = 0; i < 16 && found == 0; i++) { double w = k * 2.4, d = 1.1 * Math.sqrt(k); float a = (float) (i * Math.PI / 8), ax = sx + (float) (Math.cos(w) * d), az = sz + (float) (Math.sin(w) * d); if (roomy(ax, az, a) && clear(ax, az, a) == null) { x = ax; z = az; yaw = a; found = 1; } }
            sober(); t.at(x, y, z, yaw); p.look.bare = 0; g.ui.console.core.set("ai_ignore_player", "0"); lane(x, z, yaw); float fromX = p.x, fromZ = p.z; g.controller.snapTo(yaw); var in = g.controller.in;
            CityChecksReel.film("drug-heavy", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.THREE_QUARTER, java.util.List.of(p), java.util.List.of()); in.forward = 1; t.frames(120); t.reel.mark("heroin"); h.use(p, Drug.HEROIN, 50); t.frames(240); in.forward = 0; double went = Math.hypot(p.x - fromX, p.z - fromZ); t.need("the film stays on the stretch that got checked (" + went + " m)", went < 19); t.frames(180); t.cut();
        } finally { t.cut(); g.controller.in.forward = 0; g.controller.in.sprint = false; sober(); empty(); g.ui.console.core.set("ai_ignore_player", "0"); }
    }

    /** Chris: too much of it, and then too little. */
    static void drugHooked() {
        t.section("Drugs: overdose and withdrawal (GDD 4.8.13)"); var h = c.habits; var p = g.player; var S = dark.life.Habits.Stat.STAMINA; g.ui.console.core.set("ai_ignore_player", "1");
        try {
            sober(); rpg.ai.Npc who = null; for (var n : g.npcs) if (n.alive && n.loaded && !n.dummy && !n.watch() && !n.soldier && n.routine != null && n.duty == null && (who == null || n.distTo(p) < who.distTo(p))) who = n; t.need("somebody", who != null); if (who == null) return;
            h.use(who, Drug.WEED, 50); h.use(who, Drug.WEED, 50); h.use(who, Drug.WEED, 50); t.need("three joints: on his feet (" + h.full(who) + ")", who.alive && h.full(who) < .25);
            h.load(null); int took = 0; while (who.alive && took < 10) { h.use(who, Drug.HEROIN, 50); took++; } t.need("heroin on heroin: down after " + took, !who.alive && took == 3 && h.overdoses > 0); t.need("somebody a medic can bring back", c.recovery.isDowned(who) && c.recovery.revivable(who));
            float[] by = null; for (int k = 0; k < 64 && by == null; k++) { double a = k * Math.PI / 8; float away = 3 - k / 16 * .5f, ax = who.x + (float) Math.cos(a) * away, az = who.z + (float) Math.sin(a) * away; if (CityChecks.open(ax, az, who.x, who.z, .3f, java.util.List.of(who))) by = new float[]{ax, az}; } if (!t.need("somewhere to see them from", by != null)) return; t.at(by[0], who.y, by[1], (float) Math.atan2(by[0] - who.x, by[1] - who.z)); t.frames(120); t.shot("overdose"); int sent = 0; for (int i = 0; i < 1800 && sent == 0; i++) { t.frames(1); for (var n : g.npcs) if (n.role == rpg.ai.Npc.Role.MEDIC && n.duty != null && Math.hypot(n.duty.x - who.x, n.duty.z - who.z) < 6) sent = i + 1; } t.need("a medic's sent (" + sent / 60 + " s)", sent > 0);
            // residents who buy on the street
            rpg.ai.Npc buyer = null; for (var n : g.npcs) if (n != who && n.alive && n.loaded && !n.dummy && !n.watch() && !n.soldier && n.routine != null) { buyer = n; break; }
            if (t.need("a buyer", buyer != null)) {
                var was = c.streetSales.save(); var with = new java.util.LinkedHashMap<String, Object>(was); with.put("regulars", new java.util.ArrayList<>(java.util.List.of(buyer.id))); c.streetSales.load(with);
                var one = of(Drug.PILLS, 1, 50); g.state.mint(one.def, 1); boolean has = buyer.store(one); if (!has) g.state.burn(one.def, 1); double before = h.need(buyer, Drug.PILLS); c.streetSales.nightly();
                t.need("what they bought gets used: gone, on it, and a bit more hooked (" + before + " to " + h.need(buyer, Drug.PILLS) + ")", has && buyer.count(one.def) == 0 && h.left(buyer, Drug.PILLS) > 9 && h.need(buyer, Drug.PILLS) == before + 4); c.streetSales.load(was);
            }
            // the player, hooked and dry
            sober(); for (int i = 0; i < 40 && h.need(p, Drug.METH) < 70; i++) { h.use(p, Drug.METH, 50); c.elapsed.run(240); h.update(); } t.need("hooked on meth, and never too much at once (" + h.need(p, Drug.METH) + ")", p.alive && h.need(p, Drug.METH) >= 60); if (!p.alive) return; double full = 100 + .5 * p.agility();
            t.need("fine while he's getting it", !h.withdrawn(p)); c.elapsed.run(1440 * 2 + 60); h.update(); t.need("two days without: feels it (" + p.maxStamina() + " of " + full + ")", h.withdrawn(p) && p.maxStamina() < full * .85);
            h.use(p, Drug.METH, 50); t.need("another one and it's gone", !h.withdrawn(p) && Math.abs(p.maxStamina() - full) < .01);
            for (int i = 0; i < 40 && h.need(p, Drug.METH) >= 60; i++) { c.elapsed.run(1440); h.update(); } t.need("or he sits it out (" + h.need(p, Drug.METH) + ")", !h.withdrawn(p) && Math.abs(p.maxStamina() - full) < .01);
        } finally { sober(); g.ui.console.core.set("ai_ignore_player", "0"); }
    }

    /** Buy, split, merge, save, sell, all seven. */
    static void drugLots() {
        t.section("Drugs: seven of them, four grades (GDD 4.8.2, 4.8.7, 4.8.13)");
        var m = c.market; var p = g.player; Money.Route was = c.money.payWith;
        t.need("seven, meth between ecstasy and cocaine", m.commodities.size() == 7 && String.join(" ", m.commodities.values().stream().map(Market.Commodity::name).toList()).equals("Weed Pills Acid Ecstasy Meth Cocaine Heroin"));
        for (Drug d : Drug.values()) { var x = m.commodities.get(d.id); t.need(x.name() + ": $" + x.reference() + " for one, up to " + d.measure(d.maxUnits()) + " a package", d.value(1) == x.reference() && d.tier(1) == 1 && d.tier(d.maxUnits()) == 4 && d.multiplier(d.maxUnits()) == 8); }
        t.need("a slab of meth's $7,800, seven days a week", Drug.METH.value(40) == 7800 && Drug.METH.value(5) == 1350 && Drug.METH.value(20) == 4800);
        t.need("grades at 0, 40, 70, 90", Drug.Grade.at(39) == Drug.Grade.ROUGH && Drug.Grade.at(40) == Drug.Grade.STANDARD && Drug.Grade.at(70) == Drug.Grade.FINE && Drug.Grade.at(89) == Drug.Grade.FINE && Drug.Grade.at(90) == Drug.Grade.PRIME);
        try {
            empty(); c.money.payWith = Money.Route.POCKET;
            // together, apart, and never mixed
            for (Drug d : Drug.values()) {
                empty(); give(of(d, 3, 72)); give(of(d, 1, 88)); give(of(d, 2, 30)); var have = on();
                boolean kept = have.size() == 2 && have.getOrDefault(d + " Fine 76", 0) == 4 && have.getOrDefault(d + " Rough 30", 0) == 2;
                var part = of(d, 5, 91).copy(2); t.need(d + ": fine goes with fine, rough stays out of it, a split keeps its grade (" + have + ")", kept && Drug.grade(part) == Drug.Grade.PRIME && part.amount == 2);
                double worth = d.value(java.util.List.of(of(d, 5, 76))), plain = d.value(5); t.need(d + ": five fine are worth 1.35 of five ordinary", Math.abs(worth - 1.35 * plain) < .01);
                double one = d.value(java.util.List.of(of(d, 1, 95))), more = d.value(java.util.List.of(of(d, 1, 95), of(d, 1, 10))); t.need(d + ": throwing in a bad one never makes it worth less", more > one);
            }
            // from the three of them, for cash
            empty(); Map<Drug, Integer> bought = new TreeMap<>(); var left = new HashSet<>(java.util.List.of(Drug.values()));
            for (var dl : m.dealers.values()) {
                dl.discovered = true; CityChecksV12.atDealer(dl); CityChecksV12.quiet(p.x, p.z, Residents.id(dl.key)); for (int w = 0; w < 1200 && m.unavailable(dl) != null; w++) { t.frames(1); if (w % 120 == 119) CityChecksV12.atDealer(dl); }
                for (String id : dl.catalog) {
                    Drug d = Drug.of(m.commodities.get(id).def()); if (!left.contains(d) || m.stock(dl, id) < 2) continue;
                    CityChecks.drain(Money.pocket(c.me)); fixture(Money.pocket(c.me), 5000); var q = m.quote(dl, id); long due = m.total(q, 2, true, 0), cash = c.money.pocketOf(c.me), theirs = c.ledger.balance(dl.account()); int had = m.stock(dl, id);
                    var good = Drug.grade(m.preview(dl, m.commodities.get(id), 2, true).get(0)); var r = m.buy(dl, q.id, 2, g.state.newRequestId());
                    t.need("buys 2 " + d + ", " + good + ", from " + dl.name + " for $" + due + (r.ok() ? "" : ": " + r.message()), r.ok() && c.money.pocketOf(c.me) == cash - due && c.ledger.balance(dl.account()) == theirs + due && m.stock(dl, id) == had - 2 && p.count(def(d)) == 2);
                    if (r.ok()) { left.remove(d); bought.put(d, 2); }
                }
            }
            t.need("somebody sells every one of them (nobody: " + left + ")", left.isEmpty());
            // kept
            var before = on(); boolean ok = CityChecksDrugs.saveLoad(); t.need("saved and loaded: same packages, same grades (" + before + " / " + on() + ")", ok && on().equals(before));
            t.frames(30); g.ui.openTab(rpg.ui.Hud.TAB_INV); t.frames(20); t.shot("drug-pockets"); g.ui.closeAll(); t.frames(5);
            // and back
            for (var dl : m.dealers.values()) {
                CityChecksV12.atDealer(dl); CityChecksV12.quiet(p.x, p.z, Residents.id(dl.key));
                for (String id : dl.catalog) {
                    Drug d = Drug.of(m.commodities.get(id).def()); if (!bought.containsKey(d)) continue;
                    CityChecks.drain(Money.pocket(c.me)); if (c.ledger.balance(dl.account()) < 3000) fixture(dl.account(), 3000); var q = m.quote(dl, id); long due = m.total(q, 2, false, 0), theirs = c.ledger.balance(dl.account()); int had = m.stock(dl, id); var r = m.sell(dl, q.id, 2, g.state.newRequestId());
                    t.need("sells 2 " + d + " to " + dl.name + " for $" + due + (r.ok() ? "" : ": " + r.message()), r.ok() && c.money.pocketOf(c.me) == due && c.ledger.balance(dl.account()) == theirs - due && m.stock(dl, id) == had + 2 && p.count(def(d)) == 0);
                    if (r.ok()) bought.remove(d);
                }
            }
            t.need("sold all seven (left: " + bought + ")", bought.isEmpty());
            // every package there is, side by side
            for (int tier = 1; tier <= 4; tier++) { empty(); for (Drug d : Drug.values()) { int n = d.maxUnits(); while (n > 1 && d.tier(n) > tier) n--; give(of(d, n, 25 + tier * 22 - (tier == 4 ? 18 : 0))); } g.ui.openTab(rpg.ui.Hud.TAB_INV); t.frames(20); t.shot("drug-tier-" + tier); g.ui.closeAll(); t.frames(5); }
            var odd = new java.util.ArrayList<String>(); for (String f : g.invariants.check(false)) if (f.contains("package_")) odd.add(f); t.need("every gram accounted for " + odd, odd.isEmpty());
        } finally { empty(); g.ui.closeAll(); c.money.payWith = was; }
    }
    private static boolean saveLoad() { var file = java.nio.file.Path.of("build", "drug-lots.json"); return new rpg.SaveSystem(g).save(file) && new rpg.SaveSystem(g).load(file); }

    // ------------------------------------------------------------------ haggling
    private static Haggle open(Market.Dealer d, String id, int n, boolean buying) { var h = c.market.haggle(d, id, n, buying); if (h == null) System.out.println("    (haggle) no: " + c.market.refusal(d, id, buying)); return h; }
    private static Haggle.Choice can(Haggle h, Move m) { for (var x : h.moves()) if (x.move() == m) return x; return null; }
    /** The same five things said in the same order. What came back, as text. */
    private static String script(Haggle h) {
        var b = new StringBuilder(h.view().standard() + ""); for (int i = 0; i < 5 && !h.view().over(); i++) {
            var o = can(h, Move.COUNTER); if (!o.open()) break; int arg = o.args().get(Math.max(0, o.args().size() - 1 - i * 2)); var r = i == 2 && can(h, Move.FIRM).open() ? h.make(Move.FIRM, 0) : h.make(Move.COUNTER, arg);
            b.append(' ').append(r.move()).append(r.arg()).append(r.reaction()).append(r.band()).append(r.tell()).append('$').append(h.view().counter()).append('p').append(h.view().patience());
        } return b.append(" agreed ").append(h.view().agreed()).toString();
    }
    /** Somebody who listens: starts high, comes down when they flinch, takes theirs before they've had enough. */
    private static void listen(Haggle h, java.util.List<String> wrong) {
        int at = 5; Haggle.Band last = null;
        for (int i = 0; i < 12 && !h.view().over(); i++) {
            var v = h.view(); var o = can(h, Move.COUNTER); if (v.patience() <= 1 || !o.open()) { h.make(can(h, Move.TAKE).open() ? Move.TAKE : Move.STANDARD, 0); break; }
            int want = i == 0 ? 20 : last == Haggle.Band.INSULTED ? at - 10 : at - 5, arg = o.args().get(0); for (int a : o.args()) if (Math.abs(a) <= want) arg = a; at = Math.abs(arg);
            int before = v.patience(); var r = h.make(Move.COUNTER, arg); last = r.band(); boolean yes = r.reaction() == Reaction.ACCEPT;
            if (yes && (last == Haggle.Band.INSULTED || last == Haggle.Band.STRETCHING) || r.reaction() == Reaction.OFFENDED && last != Haggle.Band.INSULTED) wrong.add(r.reaction() + " while " + last);
            if (yes ? h.view().patience() != before : h.view().patience() >= before) wrong.add("patience " + before + " to " + h.view().patience() + " on " + r.reaction());
        }
    }
    /** Chris: one hand to the other. Nobody's paid before they touch, and they do actually touch. */
    static void drugHands() {
        t.section("Hand to hand"); var m = c.market; var p = g.player; var x = c.smart.exchange; Money.Route was = c.money.payWith; boolean quick = c.smart.instant; c.smart.instant = false; p.look.bare = 0;
        try {
            empty(); c.money.payWith = Money.Route.POCKET; for (var d : m.dealers.values()) d.discovered = true; var kip = CityChecksV12.kip(); String id = Drug.PILLS.id;
            for (boolean buying : new boolean[]{true, false}) {
                CityChecksV12.atDealer(kip); CityChecksV12.quiet(p.x, p.z, Residents.id(kip.key)); CityChecks.drain(Money.pocket(c.me)); fixture(Money.pocket(c.me), 4000); if (c.ledger.balance(kip.account()) < 3000) fixture(kip.account(), 3000); if (!buying && p.count(def(Drug.PILLS)) < 3) give(of(Drug.PILLS, 3, 50));
                var n = m.npc(kip); var h = open(kip, id, 3, buying); if (!t.need("a deal", h != null && h.make(Move.STANDARD, 0) != null)) return; long cash = c.money.pocketOf(c.me); int had = p.count(def(Drug.PILLS)); var got = new Market.Trade[1];
                CityChecksReel.film("hands-" + (buying ? "buy" : "sell"), astratto.cam.AstrattoCam.Size.MEDIUM, astratto.cam.AstrattoCam.Angle.SIDE, java.util.List.of(p, n), java.util.List.of()); t.frames(20); m.shake(h, r -> got[0] = r); boolean early = false, both = false; int f = 0;
                for (; f < 400 && got[0] == null; f++) { t.frames(1); early |= got[0] == null && (c.money.pocketOf(c.me) != cash || p.count(def(Drug.PILLS)) != had); both |= x.on(n) && p.passingCash == n.passingCash && (p.passingCash || p.passing != null || n.passing != null); }
                t.reel.mark("touch"); boolean mine = buying ? p.passing != null && n.passingCash : p.passingCash && n.passing != null; t.frames(90); t.cut(); var l = x.last;
                t.need((buying ? "buys" : "sells") + ": " + (got[0] == null ? "nothing came of it" : got[0].message()) + " after " + f + " frames", got[0] != null && got[0].ok() && (buying ? p.count(def(Drug.PILLS)) == had + 3 : p.count(def(Drug.PILLS)) == had - 3)); t.need("nothing moved before the touch, and it's only ever in one hand", !early && !both && mine);
                if (l != null) t.need(String.format(java.util.Locale.ROOT, "looked %.2f, hands out %.2f, landed %.2f; hands %.3f m apart, bodies %.2f", 0f, l.hands() - l.looked(), l.landed() - l.looked(), l.gap(), l.bodies()), l.done() && l.gap() <= .1 && l.bodies() >= .5); t.need("both let go", !x.on(p) && !x.on(n));
            }
            // he takes one halfway
            CityChecksV12.atDealer(kip); CityChecksV12.quiet(p.x, p.z, Residents.id(kip.key)); for (int i = 0; i < 8 && m.refusal(kip, id, true) != null; i++) c.elapsed.run(30); CityChecksV12.atDealer(kip); var h = open(kip, id, 1, true); if (!t.need("one more", h != null && h.make(Move.STANDARD, 0) != null)) return;
            long cash = c.money.pocketOf(c.me); int had = p.count(def(Drug.PILLS)); var got = new Market.Trade[1]; m.shake(h, r -> got[0] = r); int f = 0; while (p.reachKind != rpg.actor.Actor.Reach.GIVE && f++ < 200) t.frames(1); p.cs.lastHurt = g.time + .01; t.frames(10);
            t.need("hit with his hand out: nothing's changed hands", got[0] != null && !got[0].ok() && c.money.pocketOf(c.me) == cash && p.count(def(Drug.PILLS)) == had && !x.on(p) && !x.on(m.npc(kip)));
        } finally { t.cut(); c.smart.instant = quick; empty(); c.money.payWith = was; }
    }
    /** Chris: same man, same pills. What he'll pay when he needs them, when he can get them next door, and when he's broke. */
    static void drugLeverage() {
        t.section("Haggling: need, rivals and an empty pocket (GDD 4.8.4)"); var m = c.market; var p = g.player; Money.Route was = c.money.payWith;
        try {
            empty(); c.money.payWith = Money.Route.POCKET; var kip = CityChecksV12.kip(); String id = Drug.PILLS.id; CityChecksV12.atDealer(kip); CityChecksV12.quiet(p.x, p.z, Residents.id(kip.key)); var n = m.npc(kip); give(of(Drug.PILLS, 5, 50));
            Market.Dealer other = null; for (var d : m.dealers.values()) { d.discovered = d == kip; if (d != kip && d.catalog.contains(id) && m.stock(d, id) > 0) other = d; } if (c.ledger.balance(kip.account()) < 5000) fixture(kip.account(), 5000);
            int alone = m.leans(kip, id, false); c.habits.load(null); for (int i = 0; i < 40 && c.habits.need(n, Drug.PILLS) < 60; i++) { c.habits.use(n, Drug.PILLS, 50); c.elapsed.run(240); c.habits.update(); } var needy = c.habits.save(); int hooked = m.leans(kip, id, false); t.need("on his own: " + alone + ", hooked: " + hooked, n.alive && alone == 0 && hooked == 25); c.habits.load(null);
            if (t.need("somebody else has pills too", other != null)) { other.discovered = true; int sell = m.leans(kip, id, false), buy = m.leans(kip, id, true); t.need("he's not the only one: pays less, asks less (" + sell + ", " + buy + ")", sell == -4 && buy == 4); }
            // broke: whatever he agrees to, he's got it on him
            CityChecksV12.atDealer(kip); CityChecksV12.quiet(p.x, p.z, Residents.id(kip.key)); var q = m.quote(kip, id); long due = m.total(q, 3, false, 0); CityChecks.drain(kip.account()); fixture(kip.account(), due + due / 20); c.habits.load(needy);
            var h = open(kip, id, 3, false); if (!t.need("a deal", h != null)) return; var o = can(h, Move.COUNTER); int ten = 0; for (int a : o.args()) if (Math.abs(a) == 10) ten = a; var r = h.make(Move.COUNTER, ten); t.need("wants them, hasn't got ten percent more: " + r.reaction() + ", has $" + (due + due / 20) + ", offers $" + h.view().counter(), r.reaction() != Reaction.ACCEPT && h.view().counter() <= due + due / 20);
        } finally { c.habits.load(null); empty(); c.money.payWith = was; }
    }
    static void drugHaggle() {
        t.section("Haggling (GDD 4.8.4)"); var m = c.market; var p = g.player; Money.Route was = c.money.payWith; var wrong = new java.util.ArrayList<String>();
        try {
            empty(); c.money.payWith = Money.Route.POCKET; for (var dl : m.dealers.values()) dl.discovered = true;
            var kip = CityChecksV12.kip(); CityChecksV12.atDealer(kip); CityChecksV12.quiet(p.x, p.z, Residents.id(kip.key)); String id = Drug.PILLS.id; Runnable cash = () -> { CityChecks.drain(Money.pocket(c.me)); fixture(Money.pocket(c.me), 4000); }; cash.run();
            // same deal, same answers
            var h = open(kip, id, 3, true); if (!t.need("a deal to argue about", h != null)) return; var v = h.view();
            t.need("nothing said, nothing shown: " + v.standard() + ", patience " + v.patience(), v.band() == null && v.patience() >= 3 && v.patience() <= 6 && v.ask() == 0 && v.agreed() == 0 && h.rounds().isEmpty());
            t.need("no taking an offer they haven't made", !can(h, Move.TAKE).open() && h.make(Move.TAKE, 0) == null && !can(h, Move.FIRM).open());
            var file = java.nio.file.Path.of("build", "haggle.json"); t.need("saved", new rpg.SaveSystem(g).save(file)); String one = script(h); CityChecksV12.atDealer(kip);
            t.need("loaded", new rpg.SaveSystem(g).load(file)); CityChecksV12.atDealer(kip); h = open(kip, id, 3, true); String two = h == null ? "nothing" : script(h); t.need("same deal, same answers: " + one + " / " + two, one.equals(two));
            t.need("loaded again", new rpg.SaveSystem(g).load(file)); CityChecksV12.atDealer(kip); h = open(kip, id, 3, true); var ask = can(h, Move.COUNTER); h.make(Move.COUNTER, ask.args().getLast()); String mid = h.view() + " " + h.rounds(); t.need("open it again: it's the one he was in", open(kip, id, 1, true) == h);
            boolean ok = saveLoad(); CityChecksV12.atDealer(kip); var back = open(kip, id, 1, true); String after = back == null ? "" : back.view() + " " + back.rounds(); t.need("saved in the middle of it: same patience, same offers" + (after.equals(mid) ? "" : " " + mid + " / " + after), ok && (h.view().over() || after.equals(mid)));
            // away, and yesterday
            h = back; if (h != null && !h.view().over()) { float px = p.x, py = p.y, pz = p.z; g.teleport(p, px + 30, py, pz); t.need("thirty metres off: it's off (" + h.interrupted() + ")", h.interrupted() != null && h.make(Move.STANDARD, 0) == null); g.teleport(p, px, py, pz); t.need("back: it's on", h.interrupted() == null); }
            // the ordinary price always works, and nothing moves till it's closed
            if (h == null || h.view().over()) { t.need("still arguing after one offer", false); return; } cash.run(); long pocket = c.money.pocketOf(c.me); int had = p.count(def(Drug.PILLS)), stock = m.stock(kip, id); var r = h.make(Move.STANDARD, 0); v = h.view();
            t.need("the standard offer's always there", r != null && r.reaction() == Reaction.ACCEPT && v.agreed() == v.standard()); t.need("agreed isn't paid", c.money.pocketOf(c.me) == pocket && p.count(def(Drug.PILLS)) == had); long req = g.state.newRequestId(); var done = m.close(h, req); int n = v.lines().get(0).units();
            t.need("closed: $" + v.agreed() + " for " + n + (done.ok() ? "" : ", " + done.message()), done.ok() && c.money.pocketOf(c.me) == pocket - v.agreed() && p.count(def(Drug.PILLS)) == had + n && m.stock(kip, id) == stock - n); t.need("only once", !m.close(h, g.state.newRequestId()).ok() && !m.close(h, req).ok() && p.count(def(Drug.PILLS)) == had + n);
            t.need("not again so soon (" + m.refusal(kip, id, true) + ")", m.refusal(kip, id, true) != null);
            // walking off
            h = open(kip, Drug.WEED.id, 2, true); r = h == null ? null : h.make(Move.WALK, 0); t.need("he walks: over, nothing agreed, they won't argue for a while", r != null && h.view().over() && h.view().agreed() == 0 && !m.close(h, g.state.newRequestId()).ok() && m.refusal(kip, Drug.ECSTASY.id, true) != null);
            // a free one, and two things at once
            Runnable later = () -> { g.advanceTime(61, "the test gives them an hour"); CityChecksV12.atDealer(kip); };
            later.run(); empty(); give(of(Drug.PILLS, 4, 80)); if (c.ledger.balance(kip.account()) < 3000) fixture(kip.account(), 3000); CityChecks.drain(Money.pocket(c.me)); h = open(kip, id, 3, false);
            if (t.need("selling to him", h != null)) { t.need("fine stuff can be talked up", can(h, Move.PITCH).open() && h.make(Move.PITCH, 0) != null && !can(h, Move.PITCH).open()); h.make(Move.SWEETEN, 1); t.need("one sweetener (" + h.view().sweetener() + ")", !can(h, Move.SWEETEN).open() && "Free unit".equals(h.view().sweetener())); h.make(Move.STANDARD, 0); stock = m.stock(kip, id); done = m.close(h, g.state.newRequestId()); t.need("three paid for, four gone" + (done.ok() ? "" : ": " + done.message()), done.ok() && p.count(def(Drug.PILLS)) == 0 && m.stock(kip, id) == stock + 4 && c.money.pocketOf(c.me) == h.view().agreed()); }
            later.run(); cash.run(); h = open(kip, id, 2, true); if (t.need("buying again", h != null)) { var b = can(h, Move.BUNDLE); String with = kip.catalog.get(b.args().get(0)); ItemDef other = m.commodities.get(with).def(); had = p.count(def(Drug.PILLS)); int also = p.count(other); h.make(Move.BUNDLE, b.args().get(0)); h.make(Move.STANDARD, 0); pocket = c.money.pocketOf(c.me); done = m.close(h, g.state.newRequestId()); t.need("two things, one price: $" + h.view().agreed() + (done.ok() ? "" : ": " + done.message()), done.ok() && h.view().lines().size() == 2 && p.count(def(Drug.PILLS)) == had + 2 && p.count(other) == also + 1 && c.money.pocketOf(c.me) == pocket - h.view().agreed()); }
            // forty of them, by somebody who pays attention. He needs something to sell for that
            { var def = def(Drug.PILLS); int n0 = 160 - m.stock(kip, id); if (n0 > 0) { m.stash(kip).contents.add(Drug.lot(def, n0, kip.faction)); g.state.mint(def, n0); } }
            double paid = 0, ordinary = 0, got = 0, worth = 0; int walkedOff = 0, deals = 0;
            for (int i = 0; i < 40; i++) {
                boolean buy = i % 2 == 0; later.run(); empty(); if (!buy) give(of(Drug.PILLS, 3, 50)); h = m.haggle(kip, id, 2, buy); if (h == null) { wrong.add("no deal " + i + ": " + m.refusal(kip, id, buy)); continue; }
                listen(h, wrong); v = h.view(); if (v.agreed() == 0) { walkedOff++; continue; } deals++; double f = v.agreed() / (double) v.standard(); if (f > 1.4 || f < .65 || (buy ? f > 1 : f < 1)) wrong.add((buy ? "bought at " : "sold at ") + f); if (buy) { paid += v.agreed(); ordinary += v.standard(); } else { got += v.agreed(); worth += v.standard(); }
            }
            System.out.printf(java.util.Locale.ROOT, "    (haggle) %d deals, %d walked: buying at %.1f%% of the ordinary price, selling at %.1f%%%n", deals, walkedOff, 100 * paid / Math.max(1, ordinary), 100 * got / Math.max(1, worth));
            t.need("nothing out of line in forty " + wrong.stream().distinct().limit(6).toList(), wrong.isEmpty()); t.need("listening pays", deals >= 30 && paid < ordinary * .97 && got > worth * 1.03);
            var odd = new java.util.ArrayList<String>(); for (String f : g.invariants.check(false)) if (f.contains("package_")) odd.add(f); t.need("every gram accounted for " + odd, odd.isEmpty());
        } finally { empty(); c.money.payWith = was; }
    }
}
