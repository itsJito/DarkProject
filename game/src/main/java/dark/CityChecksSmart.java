package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.fixture;
import static dark.CityChecks.g;
import static dark.CityChecks.pocket;
import static dark.CityChecks.t;

import astratto.cam.AstrattoCam;
import dark.econ.Money;
import dark.smart.SmartObjects;
import dark.world.CityFixtures;
import dark.world.DevCity;
import java.util.List;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.interact.Option;
import rpg.item.*;
import rpg.objects.*;

/** Everything in town you can put your hands on: does it work, and does it look like it's being worked. */
final class CityChecksSmart {
    private CityChecksSmart() {}

    private static Furniture at(String key) { return CityFixtures.FURNITURE.get(key); }
    private static Furniture inside(String place, rpg.render.InteriorModel m) { for (var e : CityFixtures.FURNITURE.entrySet()) if (e.getKey().startsWith(place + "/") && e.getValue().interior == m) return e.getValue(); return null; }
    private static float deep(Furniture f) { return f.facing % 2 == 0 ? f.depth() : f.width(); }
    /** Stood square in front of it. */
    private static void stand(Furniture f, float gap) {
        float[] o = c.smart.counters.out(f); float d = deep(f) / 2 + gap;
        t.at(f.x + o[0] * d, f.floor, f.z + o[1] * d, (float) Math.atan2(o[0], o[1]));
    }
    /** From over their shoulder and to one side, looking at the thing. */
    private static void film(Furniture f, float side, float back, float up, String shot) {
        float[] o = f.front(); float rx = -o[1], rz = o[0], d = deep(f) / 2 + back;
        // not stood on top of the wardrobe
        // from their right: that's the arm that does the work. From the left all you get is the spare one hanging there
        for (float q : new float[]{-side, side, -side * .4f, side * .4f, 0}) for (float b : new float[]{d, d * .75f, d * .5f}) {
            int cx = (int) Math.floor(f.x + o[0] * b + rx * q), cz = (int) Math.floor(f.z + o[1] * b + rz * q); boolean clear = true;
            for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) { var in = g.objects.furnitureAt(cx + i, (int) f.floor, cz + k); clear &= in == null || in == f || in.h < 1.3f; }
            if (clear && !g.vox.solid(cx, (int) f.floor + 1, cz) && !g.vox.solid(cx, (int) f.floor + 2, cz)) { shoot(f, o, f.x + o[0] * b + rx * q, f.floor + up, f.z + o[1] * b + rz * q, shot); return; }
        }
        float x = f.x + o[0] * d + rx * side, y = f.floor + up, z = f.z + o[1] * d + rz * side;
        shoot(f, o, x, y, z, shot);
    }
    private static void shoot(Furniture f, float[] o, float x, float y, float z, String shot) {
        float tx = f.x + o[0] * (deep(f) / 2 + .1f), tz = f.z + o[1] * (deep(f) / 2 + .1f), ty = f.floor + Math.min(1.15f, f.h * .6f + .25f);
        g.reviewCam = new float[]{x, y, z, tx, ty, tz};
        t.frames(2); t.shot(shot); g.reviewCam = null;
    }
    private static boolean use(Furniture f, String action) { var r = f.perform(g, g.player, action, g.state.newRequestId()); if (!r.committed()) System.out.println("    (smart) " + f.name + ": " + r.reason()); return r.committed(); }
    /** The same, and it says from how far and what the game made of it. */
    private static boolean press(Furniture f, String action) {
        var r = f.perform(g, g.player, action, g.state.newRequestId());
        System.out.printf(java.util.Locale.ROOT, "    (press) %s on %s: %.2f m from its middle, %.2f by the game's measure, reach %.2f + %.2f, he's at (%.2f, %.2f, %.2f), it said %s%n", action, f.label(), Math.hypot(g.player.x - f.x, g.player.z - f.z), f.dist(g.player), g.cfg.interactRange, f.focusRadius(), g.player.x, g.player.y, g.player.z, r.committed() ? "yes" : r.reason());
        return r.committed();
    }
    private static void home() { c.leases.units.values().forEach(u -> { if (u.tenant == 0) u.tenant = c.me; }); }
    private static void ready() {
        CityChecksEvents.bind(); c.loadout.holsterHand(); c.klasp.aimHeld = false; CityChecksEvents.jump(12);
        g.ui.closeAll(); c.smart.instant = false;
    }

    /** One of each, from reaching for it to letting go. */
    static void smartHands() {
        t.section("Smart objects: hands on them");
        ready();
        var u = c.leases.units.get("unit_a"); long tenant = u.tenant; u.tenant = c.me;
        try {
            for (String[] x : new String[][]{{"unit_a/Wardrobe", "svc", "wardrobe"}, {"unit_a/Storage locker", "svc", "locker"}, {"gunstore/Gun locker 1", "svc", "gunlockers"}, {"unit_a/Safe", "smart", "safe"},
                    {"plaza/ATM", "svc", "atm"}, {"hospital/Vending machine", "smart", "vending"}, {"jeweler/Jewelry case", "smart", "jewels"}})
                work(at(x[0]), x[1], x[2]);
            work(inside("unit_a", rpg.render.InteriorModel.FRIDGE), "smart", "fridge");
            var sec = c.security.buildings.get("store");
            if (sec != null) { work(sec.panel, "security", "panel"); work(sec.recorder, "footage", "recorder"); }
            Furniture lamp = at("unit_a/Floor lamp");
            if (lamp != null) { stand(lamp, .5f); int was = lamp.state; use(lamp, "smart"); t.frames(16); film(lamp, 1.5f, 1.5f, 1.6f, "smart-lamp-hand"); t.frames(40); t.need("the lamp's chain works", lamp.state != was); film(lamp, 1.7f, 1.9f, 1.6f, "smart-lamp-" + (lamp.state == 1 ? "on" : "off")); use(lamp, "smart"); t.frames(60); film(lamp, 1.7f, 1.9f, 1.6f, "smart-lamp-" + (lamp.state == 1 ? "on" : "off")); }
            Furniture sink = inside("unit_a", rpg.render.InteriorModel.SINK);
            if (sink != null) { stand(sink, .32f); t.need("hands under the tap", use(sink, "smart")); t.frames(50); t.need("and washing", g.player.use == Actor.Use.WASH && g.player.using(g.time) > .9f); film(sink, 1.2f, .9f, 1.75f, "smart-sink"); t.frames(200); t.need("done washing", g.player.using(g.time) == 0); }
            Furniture bells = at("unit_a/Dumbbells");
            if (bells != null) { stand(bells, .5f); t.need("a dumbbell off the rack", use(bells, "smart")); t.frames(75); t.need("and he's still curling it a second later, not stood there like a lemon", g.player.use == Actor.Use.CURL && g.player.using(g.time) > .9f); for (int i = 0; i < 4; i++) { t.frames(24); film(bells, 1.7f, 1.6f, 1.4f, "smart-curl-" + i); } g.player.letGo(g.time); t.frames(30); }
            Furniture juke = at("diner/Jukebox");
            t.need("the diner has a jukebox", juke != null);
            if (juke != null) { stand(juke, .4f); juke.show(0); film(juke, 1.4f, 1.9f, 1.5f, "smart-jukebox-off"); use(juke, "smart"); t.frames(30); film(juke, 1.2f, 1.3f, 1.6f, "smart-jukebox-hand"); t.frames(60); t.need("it lights up", juke.state == 1); film(juke, 1.4f, 1.9f, 1.5f, "smart-jukebox-on"); juke.show(0); }
        } finally { u.tenant = tenant; c.smart.instant = true; g.reviewCam = null; g.ui.closeAll(); t.frames(40); }
    }
    private static void work(Furniture f, String action, String name) {
        if (name.equals("jewels") && !c.staffed(c.stores.get("jeweler"))) CityChecks.atWork("jeweler");   // shut is shut, somebody has to be behind the counter
        t.need("there's a " + name + " to use", f != null);
        if (f == null) return;
        boolean doors = !rpg.render.SmartModels.leaves(f).isEmpty();
        stand(f, .42f);
        film(f, 1.5f, 1.9f, 1.65f, "smart-" + name + "-0");
        if (!use(f, action)) { t.need(name + ": it answers", false); return; }
        t.need(name + ": the hands go first, not the screen", g.ui.screen == null && g.player.use != null);
        t.frames(name.equals("safe") ? 45 : 18); film(f, 1.35f, 1.2f, 1.7f, "smart-" + name + "-1");
        int n = 0; while (g.ui.screen == null && !(g.ui.dialog != null) && g.ui.win != rpg.ui.Hud.Win.CONTAINER && n++ < 160) t.frames(1);
        t.need(name + ": then the screen", g.ui.screen != null || (g.ui.dialog != null) || g.ui.win == rpg.ui.Hud.Win.CONTAINER);
        t.need(name + ": in under two and a half seconds (" + n + " frames)", n < 130);
        t.frames(20); t.shot("smart-" + name + "-ui");
        if (doors) { t.need(name + ": the doors are open behind it", f.swing(g.time) > .8f); var s = g.ui.screen; g.ui.screen = null; var w = g.ui.win; film(f, 1.35f, 1.5f, 1.7f, "smart-" + name + "-2"); g.ui.screen = s; }
        g.ui.closeAll(); t.frames(90);
        t.need(name + ": hands off and doors to", g.player.using(g.time) == 0 && f.swing(g.time) < .02f);
    }

    // ------------------------------------------------------------------ who gets it
    /** The side the customers are, which isn't always the side it says. */
    private static float[] bar(Furniture f, float gap) { float[] o = c.smart.counters.out(f); float d = deep(f) / 2 + gap, x = f.x + o[0] * d, z = f.z + o[1] * d; float x0 = x, z0 = z; for (int k = 0; k < 64 && !g.vox.navigation.validPoint(x, f.floor, z, q -> false); k++) { double w = k * .785; float r = .5f + k / 8 * .5f; x = x0 + (float) Math.sin(w) * r; z = z0 + (float) Math.cos(w) * r; } return new float[]{x, f.floor, z}; }   // not on top of the dinner table
    private static float[] front(Furniture f, float gap) { float[] o = f.front(); float d = deep(f) / 2 + gap; return new float[]{f.x + o[0] * d, f.floor, f.z + o[1] * d}; }
    /** Lunchtime: the rest of the room's eating off the same shelf, so it's their own drinks that get counted. */
    private static long drank(Npc n, long since) { return g.state.recent((int) Math.min(2000, g.state.eventsTotal - since)).stream().filter(e -> e.type().equals("NpcDrink") && e.actor() == n.id).count(); }
    private static int stocked(dark.econ.Stores.Store s) { return s.lines.values().stream().mapToInt(l -> l.qty).sum(); }
    /** No chair there either. The grid doesn't know about chairs, and whoever's put on one ends up a metre in the air. */
    private static boolean bare(float x, float z, int floor) { for (var o : g.objects.near(x, z, 6)) if (o instanceof Furniture f && f.exists() && Math.abs(f.floor - floor) < 1 && x > f.x0 - .35f && x < f.x1 + 1.35f && z > f.z0 - .35f && z < f.z1 + 1.35f) return false; return true; }
    /** Somebody in town for the day, stood near it, hungry, with this much on them. */
    private static Npc rival(java.util.Set<Npc> used, Furniture f, DevCity.Place p, float out, float side) {
        for (Npc n : g.npcs) {
            if (used.contains(n) || !n.alive || n.dummy || n.routine == null || n.routine.visitor == null || n.routine.schedule != dark.ai.Routine.Schedule.IDLE || n.routine.pet != null || n.duty != null || n.ragdoll != 0 || g.law.inCustody(n) || c.events.of(n) != null) continue;
            used.add(n); if (!n.loaded) g.ai.reload(n);
            c.life.scenarios.interrupt(n);
            float[] o = f.front(), at = front(f, out); float x = at[0] - o[1] * side, z = at[2] + o[0] * side;
            // not up on the table that's stood there
            if (!bare(x, z, f.floor) || !g.vox.navigation.validPoint(x, f.floor, z, q -> false)) { float bx = x, bz = z; double near = 99; for (float dx = -2; dx <= 2; dx += .5f) for (float dz = -2; dz <= 2; dz += .5f) if (Math.hypot(dx, dz) < near && Math.hypot(x + dx - f.x, z + dz - f.z) > 1.6 && p.inside(x + dx, z + dz) && bare(x + dx, z + dz, f.floor) && g.vox.navigation.validPoint(x + dx, f.floor, z + dz, q -> false) && g.vox.navigation.validLeg(at[0], f.floor, at[2], x + dx, f.floor, z + dz, q -> false)) { near = Math.hypot(dx, dz); bx = x + dx; bz = z + dz; } x = bx; z = bz; }
            var r = n.routine; r.postPlace = p.id; r.postX = x; r.postY = f.floor; r.postZ = z; r.beatUntil = -1; r.eatingUntil = -1; r.zoneSince = g.time;
            g.teleport(n, x, f.floor, z); n.fearOf = 0; n.fightTarget = 0; n.hunger = .5f; n.fatigue = 0; n.goal = rpg.ai.Brain.Goal.CITY; n.nextThink = 0;
            CityChecks.drain(Money.pocket(n.id)); fixture(Money.pocket(n.id), 40);
            return n;
        }
        return null;
    }
    /** How far the hand you can SEE is from what it's meant to be on (m). Not drawn lately: miles off. */
    private static double off(rpg.actor.Actor a) { return g.time - a.handAt > .1 ? 99 : Math.sqrt(Math.pow(a.hand[0] - a.useX, 2) + Math.pow(a.hand[1] - a.useY, 2) + Math.pow(a.hand[2] - a.useZ, 2)); }
    /** What the drawn hand gets up to over some frames: nearest to the thing, lowest and highest off the floor. */
    private static double[] watch(rpg.actor.Actor a, int frames) {
        double[] w = {99, 99, -99};
        for (int i = 0; i < frames; i++) { t.frames(1); w[0] = Math.min(w[0], off(a)); if (g.time - a.handAt < .1) { w[1] = Math.min(w[1], a.hand[1] - a.y); w[2] = Math.max(w[2], a.hand[1] - a.y); } }
        return w;
    }
    private static final double TOUCH = .2, REP = .35, LOW = .65;
    private static String cm(double[] w) { return String.format(java.util.Locale.ROOT, "%.2f m off it, hand %.2f to %.2f m up", w[0], w[1], w[2]); }
    /** A camera that stays put, on the side of the arm that's working. */
    private static void rollOn(Furniture f, String name) {
        t.cut(); float[] o = f.front(); float back = deep(f) / 2 + 1.5f, side = -1.9f;
        g.reviewCam = new float[]{f.x + o[0] * back - o[1] * side, f.floor + 1.75f, f.z + o[1] * back + o[0] * side, f.x + o[0] * (deep(f) / 2 + .3f), f.floor + .95f, f.z + o[1] * (deep(f) / 2 + .3f)};
        t.frames(3); t.reel.roll(name);
    }
    /** The two machines everybody ends up at, start to finish and stopped halfway, on film. Judged on the arm that got drawn. */
    static void smartArms() {
        t.section("Smart objects: arms you can see");
        ready(); g.weatherSystem.force("clear", g.player.x, g.player.z, 5); CityChecksEvents.jump(13); c.enforcement.devWanted(0); t.frames(60);
        var u = c.leases.units.get("unit_a"); long tenant = u.tenant; u.tenant = c.me; var life = c.life.scenarios; var used = new java.util.HashSet<Npc>();
        var stock = c.stores.get("vend_hospital"); var p = DevCity.place("hospital"); Furniture f = at("hospital/Vending machine"), bells = at("unit_a/Dumbbells"), gym = at("clubhouse/Dumbbells");
        t.need("a machine and two racks", f != null && bells != null && gym != null); if (f == null || bells == null || gym == null) return;
        try {
            // him at the machine
            stand(f, .42f); fixture(Money.pocket(c.me), 50); rollOn(f, "machine-him"); int had = stocked(stock);
            t.need("money in", use(f, "smart")); double[] w = watch(g.player, 40); t.need("his hand's on the buttons: " + cm(w), w[0] < TOUCH);
            for (int i = 0; i < 120 && g.ui.screen == null; i++) t.frames(1);
            if (g.ui.screen instanceof dark.ui.VendingScreen v) { int k = 0; for (var l : stock.lines.values()) { if (l.qty > 0) break; k++; } String no = v.buy(k); t.need("bought one (" + no + ")", no == null && stocked(stock) == had - 1); } else t.need("the machine's front comes up", false);
            t.frames(20); g.ui.closeAll(); t.reel.mark("reaches in"); w = watch(g.player, 50); t.need("he bends and takes it out of the tray: " + cm(w), w[1] < LOW); t.frames(30); t.cut();
            // a resident, the whole way through on their own
            stand(f, 5); Npc n = rival(used, f, p, 2.4f, .6f); t.need("somebody hungry", n != null); if (n == null) return;
            rollOn(f, "machine-her"); had = stocked(stock); long cash = c.money.pocketOf(n.id); float hungry = n.hunger;
            t.need("gets there", life.send(n, p, f) && arrive(n, f)); w = watch(n, 120); t.need("her hand's on the buttons: " + cm(w), w[0] < TOUCH);
            int paid = 0; while (stocked(stock) == had && paid++ < 120) { t.frames(1); } w = watch(n, 80); t.reel.mark("took it");
            t.need("bends and takes it: " + cm(w), w[1] < LOW); t.need("one sold, one paid for, less hungry (" + had + " to " + stocked(stock) + ", $" + cash + " to $" + c.money.pocketOf(n.id) + ", " + hungry + " to " + n.hunger + ")", stocked(stock) == had - 1 && c.money.pocketOf(n.id) < cash && n.hunger < hungry);
            t.frames(90); t.cut(); life.interrupt(n);
            // clipped round the ear with the money in her hand
            n = rival(used, f, p, 1.2f, 0); t.need("another", n != null); if (n == null) return; rollOn(f, "machine-hit"); had = stocked(stock); cash = c.money.pocketOf(n.id);
            t.need("gets there too", life.send(n, p, f) && arrive(n, f)); for (int i = 0; i < 120 && n.using(g.time) < .9f; i++) t.frames(1); t.need("reaching", n.using(g.time) >= .9f);
            n.cs.lastHurt = g.time; t.reel.mark("hit"); w = watch(n, 90); t.need("her hand comes off it", n.using(g.time) == 0); t.need("nothing sold, nothing paid", stocked(stock) == had && c.money.pocketOf(n.id) == cash); t.cut();
            // the weights, him then somebody else
            stand(bells, .5f); rollOn(bells, "weights-him"); t.need("one off the rack", use(bells, "smart")); w = watch(g.player, 40); t.need("his hand goes to the rack: " + cm(w), w[0] < TOUCH);
            t.frames(20); w = watch(g.player, 130); t.need("and it goes up and down: " + cm(w), g.player.use == Actor.Use.CURL && w[2] - w[1] > REP);
            g.player.cs.lastHurt = g.time; t.reel.mark("hit"); t.frames(40); t.need("hit: he drops it", g.player.using(g.time) == 0 && !c.smart.holds(bells)); g.player.cs.lastHurt = -99; t.cut();
            stand(gym, 4); n = rival(used, gym, DevCity.place("clubhouse"), 1.4f, .4f); t.need("somebody for the weights", n != null); if (n == null) return; n.hunger = 0; n.stamina = n.maxStamina();
            float[] s = front(gym, .5f); g.teleport(n, s[0], s[1], s[2]); n.yaw = n.wantYaw = gym.yaw() + (float) Math.PI; g.ui.console.core.set("ai_disabled", "1"); rollOn(gym, "weights-her");
            c.smart.pump(n, gym); w = watch(n, 40); t.need("her hand goes to the rack: " + cm(w), w[0] < TOUCH); t.frames(25); w = watch(n, 130); t.need("up and down: " + cm(w), n.use == Actor.Use.CURL && w[2] - w[1] > REP);
            for (int i = 0; i < 700 && n.use == Actor.Use.CURL; i++) t.frames(1); t.reel.mark("back"); w = watch(n, 50); t.need("and it goes back where it came from: " + cm(w), n.use == Actor.Use.SHELF && w[0] < TOUCH); t.frames(60); t.cut();
        } finally { t.cut(); u.tenant = tenant; g.ui.console.core.set("ai_disabled", "0"); g.player.cs.lastHurt = -99; c.smart.instant = true; g.reviewCam = null; g.ui.closeAll(); }
    }

    /** Off she goes, and if she won't: who's got it. */
    private static boolean sent(Npc n, DevCity.Place p, Furniture f) {
        String before = c.life.scenarios.holding(f); boolean ok = c.life.scenarios.user(f, false) == n;   // thought of it himself while the camera was being set up
        if (!ok) { dark.ai.Scenarios.traced = n; try { ok = c.life.scenarios.send(n, p, f); } finally { dark.ai.Scenarios.traced = null; } }
        if (!ok && f.interior == rpg.render.InteriorModel.TV) for (var o : g.objects.near(f.x, f.z, 9)) if (o instanceof Furniture q && q.seat()) System.out.printf(java.util.Locale.ROOT, "      (claim) %s %.1f m from the screen: taken %b, turned down %b, floor %d to %d, sees it %b%n", q.label(), Math.hypot(q.x - f.x - f.front()[0], q.z - f.z - f.front()[1]), q.taken(g, n.id), g.ai.brain().seating.refused(n, q), q.floor, f.floor, g.vox.sight(f.x + f.front()[0], f.floor + 1, f.z + f.front()[1], q.x, q.floor + .8f, q.z));
        if (!ok) System.out.printf("    (holds) %s can't start on the %s: held by %s; she wants %s, it's free for her %b%n", n.name, f.label(), before, dark.ai.FixtureActivity.of(g, n, f), c.life.scenarios.available(f, n));
        return ok;
    }
    private static boolean arrive(Npc n, Furniture f) {
        String was = ""; dark.ai.Scenarios.traced = n;
        try {
            for (int i = 0; i < 600; i++) {
                String now = n.routine.doing + " / " + n.goal + " / " + n.lastOutcome + " / post " + n.routine.postPlace; if (!now.equals(was)) System.out.printf(java.util.Locale.ROOT, "      (doing) %.2f %s: %s, %d route cells%n", g.time, n.name, now, n.routeCells); was = now;
                if (c.life.scenarios.user(f, true) == n) return true;
                if (c.life.scenarios.user(f, false) != n) { System.out.println("    (holds) " + n.name + " hasn't got it any more. Held by " + c.life.scenarios.holding(f)); return false; }
                t.frames(1);
            }
            System.out.println("    (holds) ten seconds and " + n.name + " isn't there. Held by " + c.life.scenarios.holding(f)); return false;
        } finally { dark.ai.Scenarios.traced = null; }
    }
    private static Option prompt(Furniture f, String id) { for (Option o : f.options(g, g.player)) if (o.id().equals(id)) return o; return null; }

    /** One of them turns in and gets up again, on film. Nobody blinks from the rug to the pillow. */
    static void smartBeds() {
        t.section("Smart objects: bed and up again");
        ready(); c.enforcement.devWanted(0);
        Npc who = null; Furniture bed = null; double down = -1;
        for (Npc n : g.npcs) {
            if (!n.alive || n.dummy || n.routine == null || n.routine.visitor != null || n.duty != null || !Float.isFinite(n.homeY)) continue;
            Furniture f = g.objects.homeBed(n); if (f == null) continue;
            double at = -1; for (double h = 18; h < 30; h += .25) if (!n.routine.bedtime((h - .25) % 24) && n.routine.bedtime(h % 24)) { at = h % 24; break; }
            if (at >= 0) { who = n; bed = f; down = at; break; }
        }
        t.need("somebody with a bed and a bedtime", who != null); if (who == null) return;
        System.out.printf(java.util.Locale.ROOT, "    (smart) %s, bed at %s %.1f %.1f, turns in at %.2f%n", who.name, who.routine.home, bed.x, bed.z, down);
        CityChecksEvents.hour((down + 23.95) % 24);
        t.at(who.homeX, who.homeY, who.homeZ, 0);
        if (!who.loaded) g.ai.reload(who);
        // three steps short of it, wherever there's floor
        float[] from = null; for (int i = 0; i < 16 && from == null; i++) { double a = i * Math.PI / 8; float x = who.homeX + (float) Math.cos(a) * 3, z = who.homeZ + (float) Math.sin(a) * 3; if (g.vox.navigation.validPoint(x, bed.floor, z, d -> false) && g.vox.clear(who.homeX, bed.floor + 1.4f, who.homeZ, x, bed.floor + 1.4f, z)) from = new float[]{x, z}; }
        t.need("room to walk to it", from != null); if (from == null) return;
        g.teleport(who, from[0], bed.floor, from[1]); who.hunger = 0; who.fatigue = .6f; who.nextThink = 0;
        try {
            t.need("a camera on it", CityChecksReel.film("bed", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.ANY, java.util.List.of(who), java.util.List.of()));
            CityChecksEvents.hour((down + .02) % 24); who.nextThink = 0;
            int n = 0; while (!who.asleep() && n++ < 900) t.frames(1);
            t.need("in bed (" + n + " frames)", who.asleep()); if (!who.asleep()) return;
            t.reel.mark("asleep"); System.out.printf(java.util.Locale.ROOT, "    (smart) lay down from %.2f m off the middle of the bed%n", Math.hypot(who.x - bed.x, who.z - bed.z));
            float tired = who.fatigue; t.frames(150); t.need("resting (" + tired + " to " + who.fatigue + ")", who.fatigue < tired);
            var sleep = prompt(bed, "sleep"); System.out.println("    (smart) player at the bed with somebody in it: " + sleep);
            t.need("the player can't get in with them", sleep == null || !sleep.enabled());
            double up = down; do up += .25; while (who.routine.bedtime(up % 24) && up < down + 16);
            CityChecksEvents.hour((up + .02) % 24); who.nextThink = 0; t.reel.mark("morning");
            n = 0; while (who.asleep() && n++ < 600) t.frames(1);
            t.need("up in the morning (" + n + " frames)", !who.asleep()); t.reel.mark("up"); t.frames(180);
        } finally { t.cut(); c.smart.instant = true; g.reviewCam = null; }
    }

    /** One machine, two hungry people and the player. One of them gets it, and it's nobody's again the moment they can't finish. */
    /** Twice, the new way of picking a route first while the town's fresh, then the old one. The second goes through the first one's save, so what only fails second is leftovers. */
    static void smartRivals() {
        boolean was = rpg.ai.RuntimeNavigation.metres;
        try { for (boolean m : new boolean[]{true, false}) { rpg.ai.RuntimeNavigation.metres = m; rivals(m ? "by the metre" : "by the room"); } }
        finally { rpg.ai.RuntimeNavigation.metres = was; }
    }
    private static void rivals(String way) {
        t.section("Smart objects: who gets it, routes " + way);
        ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0);
        var p = DevCity.place("hospital"); Furniture f = at("hospital/Vending machine"); var stock = c.stores.get("vend_hospital"); var life = c.life.scenarios; var used = new java.util.HashSet<Npc>();
        t.need("a machine with something in it", f != null && stocked(stock) > 8); if (f == null) return;
        stand(f, .42f);
        try {
            // all three in the same second: the two residents aren't there yet, he is
            Npc a = rival(used, f, p, 2.6f, .9f), b = rival(used, f, p, 2.6f, -.9f);
            t.need("two hungry visitors for it", a != null && b != null); if (a == null || b == null) return;
            int had = stocked(stock); long ca = c.money.pocketOf(a.id), cb = c.money.pocketOf(b.id);
            boolean first = life.send(a, p, f), second = life.send(b, p, f), me = use(f, "smart");
            t.need("same second: one resident gets the claim, the other doesn't (" + first + ", " + second + ")", first && !second);
            t.need("the player's stood at it, so it's his", me && c.smart.holds(f));
            t.frames(3); t.need("whoever was walking over hasn't got it", life.user(f, true) == null);
            t.need("and nobody else can start while his hands are on it", !life.send(b, p, f));
            int n = 0; while (g.ui.screen == null && n++ < 160) t.frames(1);
            t.need("his screen comes up", g.ui.screen instanceof dark.ui.VendingScreen); g.ui.closeAll(); t.frames(60);
            t.need("nobody bought anything by magic", stocked(stock) == had && c.money.pocketOf(a.id) == ca && c.money.pocketOf(b.id) == cb);
            t.need("closed again, his hands are off it", !c.smart.holds(f));

            // he walks off, the one who waited gets her turn
            life.interrupt(a); used.clear(); stand(f, .42f); a = rival(used, f, p, 2.6f, .9f); had = stocked(stock); if (a == null) { t.need("one to lose it", false); return; }
            rollOn(f, "loses-" + way.substring(way.lastIndexOf(' ') + 1));
            boolean off = sent(a, p, f), his = press(f, "smart"); t.need("she's off to it and he gets there first (she " + off + ", he " + his + ")", off && his); t.reel.mark("beaten");
            n = 0; while (!life.waiting(a) && n++ < 60) t.frames(1); t.need("she sees that and waits", life.waiting(a)); String said = a.speech; t.frames(200);
            float gap = (float) Math.hypot(a.x - g.player.x, a.z - g.player.z), pace = (float) Math.hypot(a.vx, a.vz);
            System.out.printf(java.util.Locale.ROOT, "    (smart) waiting %.2f m off him, moving %.2f, \"%s\", %s%n", gap, pace, said, a.routine.doing);
            t.need("stood still, out of his way", life.waiting(a) && gap > .9f && pace < .15f);
            g.ui.closeAll(); t.frames(20); t.reel.mark("he's done"); float[] away = front(f, 4); g.teleport(g.player, away[0], f.floor, away[2]);
            n = 0; while (stocked(stock) == had && n++ < 600) t.frames(1); t.reel.mark("her turn"); t.frames(40);
            t.need("then she has hers (" + n + " frames)", stocked(stock) < had); t.cut();

            // and he won't budge
            life.interrupt(a); used.clear(); stand(f, .42f); a = rival(used, f, p, 2.6f, .9f); if (a == null) { t.need("one to give up", false); return; }
            rollOn(f, "gives-up-" + way.substring(way.lastIndexOf(' ') + 1));
            boolean off2 = sent(a, p, f), his2 = press(f, "smart"); t.need("beaten to it again (she " + off2 + ", he " + his2 + ")", off2 && his2); n = 0; while (!life.waiting(a) && n++ < 60) t.frames(1);
            n = 0; while (life.waiting(a) && n++ < 1500) t.frames(1); t.reel.mark("had enough"); System.out.println("    (smart) gave up after " + n + " frames: \"" + a.speech + "\"");
            t.need("she's had enough before the day's out", n > 300 && n < 1300 && !life.waiting(a));
            boolean back = false; for (int i = 0; i < 300; i++) { t.frames(1); back |= life.user(f, false) == a; }
            t.need("and doesn't come straight back for another go", !back); t.need("and finds something else to do (" + a.routine.doing + ")", !a.routine.doing.isEmpty() && !a.routine.doing.startsWith("waiting for the")); t.cut(); g.ui.closeAll(); t.frames(30);

            // a resident's there first
            stand(f, 2.2f);
            a = rival(used, f, p, 1.2f, 0); t.need("another one", a != null); if (a == null) return;
            var had1 = life.user(f, false); boolean sent = sent(a, p, f), got = sent && arrive(a, f);
            if (!got) System.out.printf("    (smart) %s didn't get there: sent %b, before her %s, now %s, %.1f m off, goal %s, duty %s, fears %d, wants %s, %s; from (%.2f, %.2f, %.2f) to (%.2f, %.2f), route %d cells, note \"%s\", free for her %b, his hands on it %b%n", a.name, sent, had1 == null ? "nobody" : had1.name, life.user(f, false) == null ? "nobody" : life.user(f, false).name, a.distTo(f.x, f.z), a.goal, a.duty == null ? "none" : a.duty.why, a.fearOf, dark.ai.FixtureActivity.of(g, a, f), a.lastOutcome, a.x, a.y, a.z, a.routine.beatX, a.routine.beatZ, a.routeCells, a.routeNote, life.available(f, a), c.smart.holds(f));
            t.need("she's sent and gets there", got); had = stocked(stock); long cash = c.money.pocketOf(a.id);
            Option o = prompt(f, "smart"); System.out.println("    (smart) prompt with somebody on it: " + o);
            t.need("no prompt and no notice while she's on it", o == null);
            t.need("and can't barge in", !use(f, "smart") && g.ui.screen == null);
            n = 0; while (stocked(stock) == had && n++ < 240) t.frames(1); t.frames(20);
            t.need("one sale, one snack, her money (" + had + " to " + stocked(stock) + ")", stocked(stock) == had - 1 && c.money.pocketOf(a.id) < cash);

            // everything that can go wrong with whoever's on it
            for (String what : new String[]{"dies", "is arrested", "runs from a gun"}) {
                life.interrupt(a); a = rival(used, f, p, 1.2f, 0); t.need("one who " + what, a != null); if (a == null) return;
                boolean on = sent(a, p, f) && arrive(a, f); if (!on) System.out.printf("    (smart) %s, who %s, never got on it: %.1f m off, route %d cells, \"%s\", goal %s, wants %s, free for her %b%n", a.name, what, a.distTo(f.x, f.z), a.routeCells, a.lastOutcome, a.goal, dark.ai.FixtureActivity.of(g, a, f), life.available(f, a)); t.need("on it before she " + what, on); if (!on) continue;
                had = stocked(stock); cash = c.money.pocketOf(a.id);
                switch (what) {
                    case "dies" -> a.hp = 0;
                    case "is arrested" -> g.law.arrest(a, DevCity.CITY, null);
                    default -> { a.fearOf = a.id; a.fearX = f.x; a.fearZ = f.z; a.fearSeenAt = g.time; a.hideSet = false; a.nextThink = 0; }
                }
                if (what.equals("dies")) a.alive = false;
                n = 0; while (life.user(f, false) == a && n++ < 60) t.frames(1);
                t.need("she " + what + ": free again in " + n + " frames", n < 60);
                t.need("she " + what + ": nothing sold, nothing taken off her for it", stocked(stock) == had && (what.equals("is arrested") || c.money.pocketOf(a.id) == cash));
                t.need("she " + what + ": the player can have it", prompt(f, "smart") != null && prompt(f, "smart").enabled());
            }

            // his turn to be interrupted
            stand(f, .42f); t.need("hands on it", use(f, "smart")); t.frames(10); g.player.cs.lastHurt = g.time; t.frames(60);
            System.out.printf("    (smart) hit: screen %s, hands on %.2f, held by %s%n", g.ui.screen == null ? "none" : g.ui.screen.getClass().getSimpleName(), g.player.using(g.time), life.holding(f)); t.need("hit halfway there: no screen, hands off, free", g.ui.screen == null && g.player.using(g.time) == 0 && !c.smart.holds(f));
            g.player.cs.lastHurt = -99;

            // shut while he's reaching for the glass
            CityChecks.atWork("jeweler"); Furniture box = at("jeweler/Jewelry case"); stand(box, .42f);
            boolean open = c.staffed(c.stores.get("jeweler")); t.need("the jeweler's open", open);
            if (open) {
                t.need("asks to see the rings", use(box, "smart")); t.frames(6);
                var staff = new java.util.ArrayList<Npc>(); var shop = DevCity.place("jeweler"); for (Npc q : g.npcs) if (q.alive && c.staffOf(c.stores.get("jeweler")).contains(q.id)) staff.add(q);
                float[] street = DevCity.place("plaza").point("gather"); for (Npc q : staff) g.teleport(q, street[0], street[1], street[2]);
                boolean gone = !c.staffed(c.stores.get("jeweler")); t.need("then everybody serving walks out (" + staff.size() + ")", gone && !staff.isEmpty()); t.frames(60);
                t.need("no shopping in an empty shop", g.ui.screen == null && !c.smart.holds(box));
            }

            // saved with somebody's hand out and the money not paid, and loaded again
            stand(f, 2.2f); a = rival(used, f, p, 1.2f, 0); t.need("one for the save", a != null && life.send(a, p, f) && arrive(a, f)); if (a == null) return;
            had = stocked(stock); cash = c.money.pocketOf(a.id); long id = a.id; var file = java.nio.file.Path.of("build", "smart-rivals.json");
            t.need("saved and loaded mid-reach", new rpg.SaveSystem(g).save(file) && new rpg.SaveSystem(g).load(file)); t.frames(3);
            f = at("hospital/Vending machine"); stock = c.stores.get("vend_hospital");
            t.need("same stock, same money (" + had + ", " + stocked(stock) + "; $" + cash + ", $" + c.money.pocketOf(id) + ")", stocked(stock) == had && c.money.pocketOf(id) == cash);
            t.need("nobody's ghost has it", life.user(f, false) == null || life.user(f, false).alive); t.need(String.format(java.util.Locale.ROOT, "the player's hands are his own (%.2f, machine's his %b)", g.player.using(g.time), c.smart.holds(f)), g.player.using(g.time) == 0 && !c.smart.holds(f));
        } finally { g.player.cs.lastHurt = -99; c.smart.instant = true; g.reviewCam = null; g.ui.closeAll(); }
    }

    /** Turns are for people who mean to pay. */
    static void smartRobbed() {
        t.section("Smart objects: robbed with somebody stood there");
        ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); c.smart.instant = false;
        var life = c.life.scenarios; var store = c.stores.get("store"); Furniture till = at("store/Store counter"), box = at("jeweler/Jewelry case");
        var clerk = g.actor(store.clerk); t.need("a clerk, a till and a case", till != null && box != null && clerk != null && clerk.alive); if (till == null || box == null || clerk == null) return;
        long who = till.sitter, him = box.sitter; float[] post = DevCity.place("store").point("counter");
        try {
            CityChecks.fixture(store.account, 1700); store.drawerOpen = false; g.teleport(clerk, post[0], post[1], post[2]);
            // nobody ever claims a till or a case on their own, so claim it for them: worst case there is
            till.sitter = clerk.id; t.need("the clerk's got the till", !life.available(till, g.player));
            CityChecks.faceRegister(till); long cash = pocket();
            var o = prompt(till, "openTill"); t.need("the till can still be opened (" + o + ")", o != null && o.enabled());
            t.need("drawer out with the clerk there", use(till, "openTill")); t.frames(45);
            o = prompt(till, "grabCash"); t.need("and the cash is there for the taking (" + o + ")", o != null && o.enabled() && use(till, "grabCash")); t.frames(45);
            t.need("in his pocket ($" + cash + " to $" + pocket() + ")", pocket() > cash);
            Npc n = rival(new java.util.HashSet<>(), box, DevCity.place("jeweler"), .8f, 1.1f); t.need("somebody at the case", n != null); if (n == null) return;
            box.sitter = n.id; stand(box, .5f); t.need("the case is hers", !life.available(box, g.player));
            var s = c.stores.get("jeweler"); int had = stocked(s); float[] f = box.front();
            for (int i = 0; i < 10; i++) g.wreckage.strike(box, i, box.x + f[0] * .25f + (i % 5 - 2) * .4f * Math.abs(f[1]), box.floor + 1.02f, box.z + f[1] * .25f + (i % 5 - 2) * .4f * Math.abs(f[0]), 30, -f[0], -.4f, -f[1], ItemDef.DamageType.BLUNT, g.player);
            t.frames(20); o = prompt(box, "grab"); t.need("smashed, and there's no queue for it (" + o + ")", g.wreckage.damaged(box) && o != null && o.enabled());
            t.need("a hand in the case with her stood there", use(box, "grab")); t.need("one piece gone", stocked(s) == had - 1);
        } finally { till.sitter = who; box.sitter = him; store.drawerOpen = false; g.wreckage.restore(box); c.enforcement.devWanted(0); c.smart.instant = true; g.reviewCam = null; }
    }

    /** The town gets to use them too, out of its own pocket. */
    static void smartTown() {
        t.section("Smart objects: residents help themselves");
        g.state.minutes = Math.floor(g.state.minutes / 1440) * 1440 + 13 * 60;
        t.frames(60);   // the clock's just jumped an hour. Whoever buys on the hour does it now, not in the middle of counting
        Object[][] jobs = {{"hospital/Vending machine", dark.ai.FixtureActivity.SNACK}, {"diner/Jukebox", dark.ai.FixtureActivity.MUSIC}, {"clubhouse/Dumbbells", dark.ai.FixtureActivity.LIFT}, {"plaza/ATM", dark.ai.FixtureActivity.CASH}};
        for (Object[] job : jobs) {
            Furniture f = at((String) job[0]); var use = (dark.ai.FixtureActivity) job[1]; String name = use.name().toLowerCase(java.util.Locale.ROOT);
            if (f == null) { t.need("there is a " + job[0], false); continue; }
            var place = dark.world.DevCity.placeOrNull(((String) job[0]).split("/")[0]);
            float s = (float) Math.sin(f.yaw()), k = (float) Math.cos(f.yaw()), reach = deep(f) / 2 + .55f;
            stand(f, 6);
            rpg.ai.Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, f.x - s * reach, f.z - k * reach, 0); n.y = f.floor; n.yaw = n.wantYaw = f.yaw() + (float) Math.PI; n.duty = null;
            n.hunger = .7f; n.fatigue = 0; n.stamina = n.maxStamina(); f.state = 0;
            c.money.openChecking(n.id); fixture(Money.checking(n.id), use == dark.ai.FixtureActivity.CASH ? 300 : 0); fixture(Money.pocket(n.id), use == dark.ai.FixtureActivity.CASH ? 5 : 60);
            t.need("a resident with a reason goes for the " + f.label(), dark.ai.FixtureActivity.of(g, n, f) == use);
            var stock = c.stores.get("vend_hospital"); int had = stock.lines.values().stream().mapToInt(l -> l.qty).sum(); long cash = c.money.pocketOf(n.id), bank = c.money.checkingOf(n.id); float hungry = n.hunger;
            boolean did = use.use(g, n, f, 0).committed();
            t.need("and gets it (" + name + ")", did);
            g.ui.console.core.set("ai_disabled", "1");   // stood still for the camera, as a visit would have them
            for (int i = 0; i < 24; i++) { n.x = f.x - s * reach; n.z = f.z - k * reach; n.vx = n.vz = 0; n.yaw = n.wantYaw = f.yaw() + (float) Math.PI; t.frames(1); }
            t.need("hands on it (" + name + ", " + String.format(java.util.Locale.ROOT, "%.2f", off(n)) + " m off)", n.use != null && n.using(g.time) > .5f && off(n) < TOUCH); if (use == dark.ai.FixtureActivity.SNACK) for (int i = 0; i < 130; i++) { n.x = f.x - s * reach; n.z = f.z - k * reach; n.vx = n.vz = 0; t.frames(1); } film(f, 1.5f, 1.7f, 1.5f, "smart-town-" + name);
            if (use == dark.ai.FixtureActivity.MUSIC || use == dark.ai.FixtureActivity.CASH) t.frames(50);   // it counts when the hand lands, not when it goes out
            g.ui.console.core.set("ai_disabled", "0");
            switch (use) {
                case SNACK -> t.need("paid for, one fewer in the machine, less hungry ($" + cash + " to $" + c.money.pocketOf(n.id) + ", bank $" + bank + " to $" + c.money.checkingOf(n.id) + ", " + had + " to " + stocked(stock) + ", hunger " + hungry + " to " + n.hunger + ")", c.money.pocketOf(n.id) < cash && stock.lines.values().stream().mapToInt(l -> l.qty).sum() == had - 1 && n.hunger < hungry);
                case MUSIC -> t.need("the music's on, and nobody picks another over it", f.state == 1 && dark.ai.FixtureActivity.of(g, n, f) == null);
                case LIFT -> t.need("it takes it out of them", n.stamina < n.maxStamina());
                case CASH -> t.need("out of the bank, into the pocket, to the dollar", c.money.pocketOf(n.id) - cash == bank - c.money.checkingOf(n.id) && c.money.pocketOf(n.id) > cash);
                default -> { }
            }
            f.state = 0; g.ai.discard(n);
        }
    }
    /** Stopped before the hand lands: nothing happened. Left alone: it happened once. Every one of them, every way of being stopped. */
    static void smartPress() {
        t.section("Smart objects: nothing till the hand lands");
        ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); t.frames(60);
        var tv = inside("unit_a", rpg.render.InteriorModel.TV); var washer = inside("unit_a", rpg.render.InteriorModel.WASHER);
        Object[][] jobs = {{at("plaza/ATM"), dark.ai.FixtureActivity.CASH}, {at("diner/Jukebox"), dark.ai.FixtureActivity.MUSIC}, {tv, dark.ai.FixtureActivity.WATCH}, {washer, dark.ai.FixtureActivity.WASH}};
        g.ui.console.core.set("ai_disabled", "1");
        try {
            for (Object[] job : jobs) {
                Furniture f = (Furniture) job[0]; var use = (dark.ai.FixtureActivity) job[1]; String name = use.name().toLowerCase(java.util.Locale.ROOT);
                if (f == null) { t.need("something to " + name + " with", false); continue; }
                for (String what : new String[]{"hit", "called away", "arrested", "left alone"}) {
                    float[] spot = front(f, .55f); stand(f, 4); f.state = 0;
                    Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0], spot[2], 0); n.y = f.floor; n.yaw = n.wantYaw = f.yaw() + (float) Math.PI; n.duty = null; n.fatigue = 0;
                    c.money.openChecking(n.id); fixture(Money.checking(n.id), 300); fixture(Money.pocket(n.id), 5);
                    long cash = c.money.pocketOf(n.id), bank = c.money.checkingOf(n.id);
                    boolean went = use.use(g, n, f, 0).committed(), early = false;
                    for (int i = 0; i < 12; i++) { n.x = spot[0]; n.z = spot[2]; n.vx = n.vz = 0; t.frames(1); early |= f.state != 0 || c.money.pocketOf(n.id) != cash; }
                    t.need(name + ", " + what + ": hand's out and nothing's happened yet", went && !early);
                    switch (what) { case "hit" -> n.cs.lastHurt = g.time; case "called away" -> n.letGo(g.time); case "arrested" -> g.law.arrest(n, DevCity.CITY, null); default -> { } }
                    for (int i = 0; i < 150; i++) { if (what.equals("left alone")) { n.x = spot[0]; n.z = spot[2]; n.vx = n.vz = 0; } t.frames(1); }
                    long in = c.money.pocketOf(n.id) - cash, out = bank - c.money.checkingOf(n.id); boolean done = use == dark.ai.FixtureActivity.CASH ? out > 0 : f.state != 0;
                    if (what.equals("left alone")) t.need(name + ", left alone: done" + (use == dark.ai.FixtureActivity.CASH ? ", $" + out + " out and $" + in + " in" : ""), done && (use != dark.ai.FixtureActivity.CASH || in == out && in == 100));
                    else t.need(name + ", " + what + ": it never happened (bank $" + bank + " to $" + c.money.checkingOf(n.id) + ", state " + f.state + ")", !done);
                    f.state = 0; g.ai.discard(n);
                }
            }
        } finally { g.ui.console.core.set("ai_disabled", "0"); c.smart.instant = true; }
    }
    static void smartGoods() {
        t.section("Smart objects: goods, cash and sleep");
        ready(); c.smart.instant = true;
        var u = c.leases.units.get("unit_a"); long tenant = u.tenant; u.tenant = c.me;
        var saved = c.smart.save(); long cash = pocket();
        try {
            Money.Route way = c.money.payWith; c.money.payWith = Money.Route.POCKET;
            fixture(Money.pocket(c.me), 500); long p = pocket();
            // the safe
            t.need("$300 in the safe is $300 off you", c.smart.bank(u, 300) == null && pocket() == p - 300 && c.ledger.balance(SmartObjects.safe("unit_a")) == 300);
            t.need("no taking out what isn't in there", c.smart.bank(u, -301) != null && pocket() == p - 300);
            t.need("nor putting in what you haven't got", c.smart.bank(u, 1_000_000) != null);
            t.need("it all comes back", c.smart.bank(u, -300) == null && pocket() == p);
            // the machine
            Furniture vend = at("hospital/Vending machine"); var stock = c.stores.get("vend_hospital"); var line = stock.line("soda");
            int had = line.qty, held = g.player.count(line.def()); long till = c.ledger.balance("biz:vending");
            line.qty = Math.max(1, had); int before = line.qty;
            var screen = new dark.ui.VendingScreen(g, "vend_hospital", vend);
            String why = screen.buy(0);
            t.need("a soda drops: one fewer in it, paid for, in the pocket (" + why + ")", why == null && line.qty == before - 1 && g.player.count(line.def()) == held + 1 && c.ledger.balance("biz:vending") > till && pocket() < p);
            line.qty = 0; screen = new dark.ui.VendingScreen(g, "vend_hospital", vend); p = pocket();
            t.need("sold out takes no money", screen.buy(0) != null && pocket() == p); line.qty = had;
            // the fridge
            Furniture fridge = inside("unit_a", rpg.render.InteriorModel.FRIDGE);
            Container cold = c.smart.larder(fridge, "Fridge", true);
            var soda = new ItemStack(line.def(), 1); var ring = new ItemStack(Items.find("gold_ring"), 1);
            t.need("food goes in the fridge, a ring doesn't", cold.contents.accepts(soda) && !cold.contents.accepts(ring));
            cold.contents.add(soda);
            var kept = c.smart.save(); c.smart.load(kept);
            t.need("and it's still there after a save", c.smart.larder(fridge, "Fridge", true).contents.stacks().size() == 1);
            // jewelry
            var jewels = c.stores.get("jeweler"); Furniture box = at("jeweler/Jewelry case");
            t.need("the case shows what's in stock", box != null && box.display != null && box.display.length > 0);
            stand(box, .42f); t.need("glass up: no helping yourself", !use(box, "grab"));
            // bed
            Furniture bed = u.bed; c.smart.instant = false; stand(bed, .5f);
            t.need("the bed asks how long", use(bed, "sleep")); t.frames(4);
            t.need("on its own screen", g.ui.screen instanceof dark.ui.BedScreen); t.shot("smart-bed-ui");
            double m = g.state.minutes; ((dark.ui.BedScreen) g.ui.screen).hours = 3; g.ui.screen.nav(0, 0, true, false);
            int n = 0; while (c.smart.lying == null && n++ < 200) t.frames(1);
            t.need("they get in", c.smart.lying == bed); t.frames(70); film(bed, 1.9f, 1.4f, 2.1f, "smart-bed-asleep");
            n = 0; while (c.smart.lying != null && n++ < 600) t.frames(1);
            t.need("three hours later, up again (" + Math.round(g.state.minutes - m) + " min)", c.smart.lying == null && g.state.minutes - m >= 180 && g.state.minutes - m < 200);
            t.frames(60); c.money.payWith = way;
            for (var s : new Object[][]{{new dark.ui.JewelryScreen(g), "smart-jewelry-ui"}, {new dark.ui.VendingScreen(g, "vend_hospital", vend), "smart-vending-screen"}, {new dark.ui.SafeScreen(g, u, c.smart.larder(at("unit_a/Safe"), "Safe", false)), "smart-safe-screen"}}) { g.ui.openScreen((rpg.ui.Screen) s[0]); t.frames(24); t.shot((String) s[1]); g.ui.closeAll(); t.frames(2); }
            // every piece the town was meant to get
            for (String k : new String[]{"hospital/Vending machine", "union/Vending machine", "police/Vending machine", "diner/Jukebox", "clubhouse/Jukebox", "clubhouse/Dumbbells", "unit_a/Dumbbells", "unit_a/Safe", "unit_b/Safe", "unit_c/Safe", "unit_a/Floor lamp", "unit_b/Floor lamp", "clubhouse/Floor lamp", "jeweler/Jewelry case"}) t.need("placed: " + k, at(k) != null);
        } finally { u.tenant = tenant; c.smart.load(saved); CityChecks.drain(Money.pocket(c.me)); fixture(Money.pocket(c.me), cash); c.smart.instant = true; g.reviewCam = null; g.ui.closeAll(); }
    }

    /** Nothing in town has its face to the wall. */
    /** Money over the counter: his hand, her hand, the drawer, and a card when it's a card. */
    static void smartPaying() {
        t.section("Smart objects: paying for things");
        CityChecksEvents.bind(); CityChecksEvents.jump(13); c.enforcement.devWanted(0);
        c.loadout.holsterHand(); c.smart.instant = false;
        var store = c.stores.get("store"); var till = c.services.tillOf("store"); var desk = DevCity.place("store").point("counter");
        if (!(g.actor(store.clerk) instanceof rpg.ai.Npc who) || !who.alive) { t.need("there's a clerk", false); return; }
        String sku = store.lines.values().stream().filter(l -> l.qty > 3 && l.def() != null && !dark.item.CityItems.firearm(l.def())).findFirst().get().sku;
        c.ledger.transfer("ext:fixture", dark.econ.Money.pocket(c.me), 200, "for the check", c.ledger.newEvent());
        c.ledger.transfer("ext:fixture", dark.econ.Money.checking(c.me), 200, "for the check", c.ledger.newEvent());
        float tz = till.z - rpg.render.Props.registerX(till.depth());
        var was = c.money.payWith;
        for (boolean card : new boolean[]{false, true}) {
            String how = card ? "card" : "cash";
            who.memories.clear(); who.fearOf = 0; who.duty = null; if (!who.loaded) g.ai.reload(who);
            g.teleport(g.player, till.x + 1.15f, DevCity.FLOOR, tz); g.teleport(who, desk[0], DevCity.FLOOR, desk[2]); t.frames(20);
            c.money.payWith = card ? dark.econ.Money.Route.CHECKING : null;
            float mx = (g.player.x + who.x) / 2, mz = (g.player.z + who.z) / 2;
            g.reviewCam = new float[]{mx + .5f, DevCity.FLOOR + 2.1f, mz + 2.6f, mx, DevCity.FLOOR + 1.15f, mz};
            int n0 = c.smart.paying.notes, c0 = c.smart.paying.cards;
            String why = c.services.buy(store, sku, 1);
            boolean open = false, met = false;
            for (int i = 0; i < 150; i++) {
                t.frames(1); open |= store.drawerOpen;
                met |= g.player.reachKind == rpg.actor.Actor.Reach.CASH && g.time - g.player.grabAt < .4 && who.reachKind == rpg.actor.Actor.Reach.CASH && g.time - who.grabAt < .4;
                if (i % 9 == 0 && i < 126) t.shot(String.format("smart-pay-%s-%02d", how, i / 9));
            }
            t.need("bought it by " + how + " (" + why + ")", why == null);
            if (card) t.need("the card comes out, and the drawer stays shut", c.smart.paying.cards == c0 + 1 && !open);
            else {
                t.need("notes into the clerk's hand", c.smart.paying.notes == n0 + 1 && met);
                t.need("the register opens for it and gets shut again", open && !store.drawerOpen);
            }
            long drawer = 0; for (int q : store.drawer) drawer += q;
            t.need("the drawer never has more in it than the shop does", drawer <= c.ledger.balance(store.account));
        }
        c.money.payWith = was;
        // out of the machine and counted before it goes away
        var atm = CityFixtures.FURNITURE.get("plaza/ATM");
        float[] way = atm.front(); g.teleport(g.player, atm.x + way[0] * 1.1f, DevCity.FLOOR, atm.z + way[1] * 1.1f); t.frames(20);
        g.player.yaw = (float) Math.atan2(g.player.x - atm.x, g.player.z - atm.z);
        g.reviewCam = new float[]{g.player.x + way[0] * .5f + way[1] * 1.7f, DevCity.FLOOR + 1.9f, g.player.z + way[1] * .5f - way[0] * 1.7f, g.player.x, DevCity.FLOOR + 1.25f, g.player.z};
        int k0 = c.smart.paying.counted;
        t.need("cash out of the ATM", c.money.withdraw(c.me, 60).ok());
        var tr = t.motion.track("counting cash", g.player, new MotionQa.Limits());
        for (int i = 0; i < 180; i++) { t.frames(1); if (i > 24 && i % 12 == 0) t.shot(String.format("smart-count-%03d", i)); }
        var rep = tr.report(); System.out.println("    (smart) " + rep);
        t.need("and it gets counted, smoothly " + rep.faults, c.smart.paying.counted == k0 + 1 && rep.ok());
        // somebody in for their lunch: along the shelf first, then the till
        Npc hungry = null;
        for (Npc n : g.npcs) if (hungry == null && n.alive && n.routine != null && !n.combatant() && !c.staffOf(store).contains(n.id) && n.duty == null && c.events.of(n) == null) hungry = n;
        if (!hungry.loaded) g.ai.reload(hungry);
        g.teleport(hungry, till.x + 3, DevCity.FLOOR, tz + 2); hungry.routine.mealStore = null;
        hungry.hunger = .9f; c.ledger.transfer("ext:fixture", dark.econ.Money.pocket(hungry.id), 60, "for the check", c.ledger.newEvent());
        g.teleport(g.player, till.x + 6, DevCity.FLOOR, tz + 6);
        boolean looked = false, bought = false; long sold = store.sales; int shot = 0;
        for (int i = 0; i < 60 * 50 && !bought; i++) {
            if (i % 10 == 0) c.life.lunch(hungry, store);
            t.frames(1);
            boolean at = hungry.use == Actor.Use.SHELF && hungry.using(g.time) > .5f; looked |= at;
            if (at && shot < 4 && i % 12 == 0) { float ax = (float) Math.cos(hungry.yaw), az = (float) -Math.sin(hungry.yaw), bx = (float) Math.sin(hungry.yaw), bz = (float) Math.cos(hungry.yaw); g.reviewCam = new float[]{hungry.x + ax * 2.1f + bx * .35f, DevCity.FLOOR + 1.75f, hungry.z + az * 2.1f + bz * .35f, hungry.x, DevCity.FLOOR + 1.15f, hungry.z}; t.shot("smart-browse-" + shot++); }
            bought = store.sales > sold;
        }
        t.need("a hungry one has a look along the shelf before buying (" + hungry.lastOutcome + ")", looked && bought);
        g.reviewCam = null;
    }

    /** The same rooms at noon and at night with more and less light bouncing about, to pick from. */
    static void roomLight() {
        t.section("Rooms: can you see the bloody ceiling");
        CityChecksEvents.bind();
        float day = rpg.render.Gfx.ROOM_DAY, lamp = rpg.render.Gfx.ROOM_LAMP;
        float[][] sets = {{day, lamp}, {.07f, .02f}, {.11f, .04f}, {.16f, .06f}};
        for (int h : new int[]{13, 22}) {
            CityChecksEvents.hour(h);
            int k = 0;
            for (String key : new String[]{"store/Store counter", "hospital/Hospital bed", "unit_d/Bed"}) {
                Furniture f = CityFixtures.FURNITURE.get(key);
                if (f == null) for (var e : CityFixtures.FURNITURE.entrySet()) if (f == null && e.getKey().startsWith(key)) f = e.getValue();
                if (f == null) { System.out.println("    (rooms) no " + key); continue; }
                float[] o = f.front(); float sx = f.x + o[0] * 1.6f, sz = f.z + o[1] * 1.6f;
                g.teleport(g.player, sx, f.floor, sz); t.frames(40);
                g.reviewCam = new float[]{sx + o[0] * .9f, f.floor + 1.8f, sz + o[1] * .9f, f.x - o[0], f.floor + 1.5f, f.z - o[1]};
                for (int s = 0; s < sets.length; s++) {
                    rpg.render.Gfx.ROOM_DAY = sets[s][0]; rpg.render.Gfx.ROOM_LAMP = sets[s][1];
                    t.frames(75); t.shot("room-" + h + "-" + k + "-" + s);
                }
                k++;
            }
        }
        rpg.render.Gfx.ROOM_DAY = day; rpg.render.Gfx.ROOM_LAMP = lamp; g.reviewCam = null;
        t.need("rooms filmed", true);
    }

    static void facings() {
        t.section("Facing: everything the right way round");
        CityChecksEvents.bind();
        var wrong = dark.world.Placing.wrong(g);
        wrong.forEach(w -> System.out.println("    (facing) " + w));
        System.out.println("    (facing) " + g.objects.furniture.size() + " pieces, " + dark.world.Placing.turned + " typed wrong and turned");
        t.need("every piece faces the right way (" + wrong.size() + " don't)", wrong.isEmpty());
        for (String k : new String[]{"unit_a/Wardrobe", "unit_c/Wardrobe", "clothing/Fitting room mirror", "gunstore/Gun rack", "police/Duty lockers"})
            if (at(k) != null) { stand(at(k), 1.2f); t.frames(50); film(at(k), 1.1f, 1.9f, 1.6f, "facing-" + k.replace('/', '-').replace(' ', '-').toLowerCase()); }
    }

    /** Glass, then hands. */
    static void smashAndGrab() {
        t.section("Smart objects: smash and grab");
        ready();
        Furniture box = at("jeweler/Jewelry case");
        if (box == null) { t.need("a case to smash", false); return; }
        CityChecksEvents.jump(11);
        stand(box, .5f); t.frames(120); film(box, 1.7f, 2.3f, 1.8f, "smart-case-whole");
        var s = c.stores.get("jeweler"); int had = s.lines.values().stream().mapToInt(l -> l.qty).sum();
        float[] o = box.front();
        for (int i = 0; i < 10; i++) g.wreckage.strike(box, i, box.x + o[0] * .25f + (i % 5 - 2) * .4f * Math.abs(o[1]), box.floor + 1.02f, box.z + o[1] * .25f + (i % 5 - 2) * .4f * Math.abs(o[0]), 30, -o[0], -.4f, -o[1], ItemDef.DamageType.BLUNT, g.player);
        t.frames(40); film(box, 1.7f, 2.3f, 1.8f, "smart-case-smashed");
        t.need("the glass is gone", g.wreckage.damaged(box));
        int crimes = c.enforcement.incidents.size();
        t.need("a hand in the case", use(box, "grab")); t.frames(20); film(box, 1.35f, 1.2f, 1.75f, "smart-case-grab");
        t.need("one piece gone and it's in the pocket", s.lines.values().stream().mapToInt(l -> l.qty).sum() == had - 1);
        t.need("somebody's calling it in", c.enforcement.incidents.size() > crimes);
        g.wreckage.restore(box); c.smart.instant = true; g.reviewCam = null;
    }

    // ------------------------------------------------------------------ sat down
    /** Somebody ordinary, not doing anything, put down by this seat. */
    private static Npc guest(java.util.Set<Npc> used, Furniture f, float side) {
        float[] by = g.ai.brain().seating.beside(f); if (by == null) return null;
        for (Npc n : g.npcs) {
            if (used.contains(n) || !n.alive || n.dummy || n.routine == null || n.duty != null || n.ragdoll != 0 || n.restraint != 0 || n.watch() || n.soldier || n.routine.pet != null || n.asleep()) continue;
            used.add(n); if (!n.loaded) g.ai.reload(n); c.life.scenarios.interrupt(n); g.ai.brain().seating.stand(n);
            // waiting chairs come in pairs, and a step to the side was a step up onto the other one
            float gx = by[0] + side, gz = by[1]; if (!bare(gx, gz, f.floor) || !g.vox.navigation.validPoint(gx, f.floor, gz, q -> false) || !g.vox.navigation.validLeg(gx, f.floor, gz, by[0], f.floor, by[1], q -> false)) { double near = 99; float hx = by[0], hz = by[1];
                for (float dx = -3; dx <= 3; dx += .5f) for (float dz = -3; dz <= 3; dz += .5f) { float x = by[0] + side + dx, z = by[1] + dz; if (Math.hypot(dx, dz) < near && bare(x, z, f.floor) && g.vox.navigation.validPoint(x, f.floor, z, q -> false) && g.vox.navigation.validLeg(x, f.floor, z, by[0], f.floor, by[1], q -> false)) { near = Math.hypot(dx, dz); hx = x; hz = z; } } gx = hx; gz = hz; }
            g.teleport(n, gx, f.floor, gz); n.fearOf = 0; n.fightTarget = 0; n.hunger = .3f; n.fatigue = 0; n.goal = rpg.ai.Brain.Goal.CITY; n.nextThink = 0;
            return n;
        }
        return null;
    }
    /** Dinner in front of them, on this seat, till further notice. */
    private static void dine(Npc n, Furniture f) { n.routine.beatSeat = f.id; n.routine.beatX = Float.NaN; n.routine.eatingUntil = g.time + 14; n.goal = rpg.ai.Brain.Goal.CITY; }
    private static boolean seatIn(int frames) { for (int i = 0; i < frames && !c.smart.sitting.settled(); i++) t.frames(1); return c.smart.sitting.settled(); }
    private static boolean upIn(int frames) { for (int i = 0; i < frames && c.smart.sitting.on() != null; i++) t.frames(1); return c.smart.sitting.on() == null; }
    /** A table with chairs, a stool and a bench: sit, eat, get up, share, and get thrown off. All of it on film. */
    static void smartSit() {
        t.section("Smart objects: sat at a table, eating (SO-09, SO-29)");
        ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); t.frames(30);
        var sit = c.smart.sitting; var used = new java.util.HashSet<Npc>(); var food = dark.item.CityItems.SANDWICH;
        Furniture table = null, chair = null;
        for (var f : g.objects.furniture) if (table == null && f.table() && f.exists() && f.floor == DevCity.FLOOR) {
            float[] by = null; Furniture q = null;
            for (var o : g.objects.furniture) if (o.kind == Furniture.Kind.CHAIR && o.floor == f.floor && Math.hypot(o.x - f.x, o.z - f.z) < f.width() / 2 + f.depth() / 2 + 1 && !o.taken(g, g.player.id) && (by = g.ai.brain().seating.beside(o)) != null) { q = o; break; }
            if (q == null) continue; t.at(by[0], f.floor, by[1], 0); t.frames(5); if (sit.chairAt(f) != null) { table = f; chair = sit.chairAt(f); }
        }
        t.need("a table with a free chair", table != null); if (table == null) return;
        try {
            g.give(g.player, food, 2); int had = g.player.inv.count(food); float hungry = c.needs.hunger;
            t.need("the table says sit", table.options(g, g.player).stream().anyMatch(o -> o.id().equals("sit") && o.enabled()));
            CityChecksReel.film("player-dinner", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, java.util.List.of(g.player), java.util.List.of());
            t.need("he sits", press(table, "sit")); chair = sit.on(); double t0 = g.time; float lx = g.player.x, lz = g.player.z; double most = 0;
            while (!sit.settled() && sit.on() != null && g.time - t0 < 9) { t.frames(1); most = Math.max(most, Math.hypot(g.player.x - lx, g.player.z - lz) * 60); lx = g.player.x; lz = g.player.z; }
            t.need(String.format("down in %.1f s, never quicker than a walk (%.1f m/s)", g.time - t0, most), sit.settled() && most < 2.2); if (!sit.settled()) return; t.reel.mark("sat");
            t.frames(60); t.need(String.format("on the chair, not near it (%.2f m)", Math.hypot(g.player.x - chair.x, g.player.z - chair.z)), Math.hypot(g.player.x - chair.x, g.player.z - chair.z) < .5);
            Npc else1 = g.npcs.get(0); t.need("nobody else can have it", chair.taken(g, else1.id) && !c.life.scenarios.available(chair, g.npcs.get(0)));
            var bite = chair.perform(g, g.player, "sit_eat", g.state.newRequestId()); t.need("eats (" + bite.status() + ")", !bite.rejected()); t.reel.mark("eats"); t.frames(120);
            t.need("one gone, and less hungry (" + hungry + " to " + c.needs.hunger + ")", g.player.inv.count(food) == had - 1 && c.needs.hunger != hungry); t.need("still sat down after it", sit.settled());
            // company
            Furniture other = null; for (var o : g.objects.furniture) if (o != chair && o.kind == Furniture.Kind.CHAIR && !o.taken(g, 1) && o.floor == chair.floor && Math.hypot(o.x - table.x, o.z - table.z) < table.width() / 2 + table.depth() / 2 + 1 && g.ai.brain().seating.beside(o) != null) other = o;
            if (other != null) { Npc n = guest(used, other, 0); if (n != null) { dine(n, other); for (int i = 0; i < 600 && !n.settled(); i++) { n.routine.eatingUntil = g.time + 14; t.frames(1); } t.reel.mark("company"); t.need(n.name + " eats at the same table" + (n.settled() ? "" : ": " + n.lastOutcome), n.settled()); t.frames(120); } }
            else System.out.println("    (sit) no second chair at this table");
            t.need("stands", use(chair, "sit_stand")); t.reel.mark("up"); t.need("and he's up", upIn(400)); t.frames(60); t.need("chair's free and back under the table", !chair.taken(g, g.npcs.get(0).id) && chair.pull < .05f); t.cut();
            // hit while he's sat there
            float[] by = g.ai.brain().seating.beside(chair); t.at(by[0], chair.floor, by[1], 0); t.frames(5); use(chair, "sit"); t.need("sat again", seatIn(500));
            g.player.cs.lastHurt = g.time + .01; t.frames(5); t.need("hit: he's off it, and it's nobody's", sit.on() == null && !chair.taken(g, g.npcs.get(0).id)); t.frames(30);
            // somebody's already there
            Npc first = guest(used, chair, 0);
            if (first != null) { dine(first, chair); for (int i = 0; i < 600 && !(first.seatFurniture == chair.id && first.seatDown); i++) { first.routine.eatingUntil = g.time + 14; t.frames(1); } by = g.ai.brain().seating.beside(chair); g.player.x = by[0]; t.need("somebody in it: no prompt", first.seatFurniture == chair.id && prompt(chair, "sit") == null); }
            // a bench with room on it
            Furniture bench = null; for (var f : g.objects.furniture) if (bench == null && f.places() >= 3 && f.exists() && f.service == null && f.owner == 0 && f.seatedOn(g) == 0 && g.ai.brain().seating.beside(f) != null) bench = f;
            for (var f : g.objects.furniture) if (bench == null && f.places() >= 2 && f.exists() && f.seatedOn(g) == 0 && g.ai.brain().seating.beside(f) != null) bench = f;
            t.need("a bench for more than one", bench != null); if (bench == null) return;
            int room = bench.places(); by = g.ai.brain().seating.beside(bench); t.at(by[0], bench.floor, by[1], 0); t.frames(60);
            CityChecksReel.film("bench-shared", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.FRONT, java.util.List.of(g.player), java.util.List.of());
            t.need("he takes a place on the bench", use(bench, "sit") && seatIn(500));
            var row = new java.util.ArrayList<Npc>(); for (int k = 1; k < room; k++) { Npc n = guest(used, bench, k * .7f); if (n != null) { row.add(n); dine(n, bench); } }
            Furniture b = bench; for (int i = 0; i < 900 && row.stream().anyMatch(n -> !n.settled()); i++) { for (Npc n : row) n.routine.eatingUntil = g.time + 14; t.frames(1); }
            long down = row.stream().filter(n -> n.settled() && n.seatFurniture == b.id).count(); double gap = 9; for (Npc n : row) { gap = Math.min(gap, Math.hypot(n.x - g.player.x, n.z - g.player.z)); for (Npc o : row) if (o != n) gap = Math.min(gap, Math.hypot(n.x - o.x, n.z - o.z)); }
            t.reel.mark("full"); t.need(down + " of " + (room - 1) + " sat down beside him", down == room - 1); t.need(String.format("nobody in anybody's lap (%.2f m)", gap), gap > .8);
            Npc late = guest(used, bench, 2); t.need("full: the next one stays on their feet", late == null || bench.taken(g, late.id) && !g.ai.brain().seating.sitOn(late, bench)); t.frames(90); t.cut();
            sit.stand(); t.need("up off the bench", upIn(400));
        } finally { sit.let(); t.cut(); g.reviewCam = null; g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }

    /** The telly and the washing, him and then a resident who lives there. */
    static void smartHome() {
        t.section("Smart objects: television and washing machine (SO-72, SO-38)");
        ready(); CityChecksEvents.jump(18); c.enforcement.devWanted(0); t.frames(30);
        Furniture tv = inside("unit_a", rpg.render.InteriorModel.TV), tub = inside("unit_a", rpg.render.InteriorModel.WASHER); var u = c.leases.units.get("unit_a"); long tenant = u.tenant; var p = DevCity.place("unit_a");
        t.need("a television and a washer in the flat", tv != null && tub != null); if (tv == null || tub == null) return;
        try {
            u.tenant = c.me == 1 ? 2 : 1; stand(tv, .45f); t.need("not his flat: no", !use(tv, "smart") && !use(tub, "smart")); u.tenant = c.me;
            film(tv, 1.5f, 1.8f, 1.5f, "home-tv-off"); t.need("he puts it on", use(tv, "smart")); t.frames(60); t.need("it's on", tv.state == 1); film(tv, 1.5f, 1.8f, 1.5f, "home-tv-on");
            t.frames(40); use(tv, "smart"); t.frames(60); t.need("and off", tv.state == 0); t.frames(40);
            stand(tub, .42f); t.need("a wash on", use(tub, "smart")); t.frames(20); film(tub, 1.5f, 1.8f, 1.5f, "home-wash-load"); t.frames(130); t.need("running, and it won't open", tub.state == 1 && !use(tub, "smart"));
            java.util.Map<String, Object> kept = c.smart.save(); c.smart.load(kept); t.need("saved halfway: still running", tub.state == 1);
            g.advanceTime(45, "a wash"); t.frames(60); t.need("done", tub.state == 2); stand(tub, .42f); use(tub, "smart"); t.frames(130); t.need("out again, and empty", tub.state == 0); t.frames(60);
            // somebody who lives there
            Npc n = null; for (Npc q : g.npcs) if (n == null && q.alive && !q.dummy && q.routine != null && q.routine.schedule == dark.ai.Routine.Schedule.IDLE && q.fearOf == 0 && q.goal == rpg.ai.Brain.Goal.CITY && q.duty == null && !q.watch() && !q.soldier && q.ragdoll == 0 && q.restraint == 0 && q.routine.pet == null) n = q;
            t.need("a resident", n != null); if (n == null) return; u.tenant = n.id; t.need("lives there", u.access(n.id)); if (n.routine.onShift(g.state.hourOfDay())) { t.need("didn't start right: " + n.name + " is due at work", false); return; } if (!n.loaded) g.ai.reload(n); c.life.scenarios.interrupt(n);
            float[] at = front(tv, 1.4f); var r = n.routine; r.postPlace = p.id; r.postX = at[0]; r.postY = at[1]; r.postZ = at[2]; r.eatingUntil = -1; r.washedOn = -1; g.teleport(n, at[0], at[1], at[2]); n.hunger = 0; n.fatigue = 0; n.fearOf = 0; n.goal = rpg.ai.Brain.Goal.CITY; n.nextThink = 0;
            t.at(at[0], at[1], p.z0 + 5.5f, 0); CityChecksReel.film("home-telly", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, java.util.List.of(n), java.util.List.of());
            t.need("goes to the television", sent(n, p, tv)); boolean on = false, sat = false;
            for (int i = 0; i < 1500 && !sat; i++) { n.hunger = 0; t.frames(1); if (tv.state == 1 && !on) { on = true; t.reel.mark("on"); } if (on && n.settled() && c.smart.watching(n) == tv) { sat = true; t.reel.mark("watching"); } }
            t.need("puts it on", on); t.need("and sits down in front of it (" + r.doing + ", " + n.lastOutcome + ")", sat); t.frames(240); t.need("still watching four seconds on: " + r.doing, n.seated && r.doing.equals("watching television")); t.cut();
            c.life.scenarios.interrupt(n); t.frames(120); at = front(tub, .9f); g.teleport(n, at[0], at[1], at[2]); n.goal = rpg.ai.Brain.Goal.CITY; n.nextThink = 0;
            CityChecksReel.film("home-washing", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, java.util.List.of(n), java.util.List.of());
            t.need("goes to the washer", sent(n, p, tub)); for (int i = 0; i < 900 && tub.state != 1; i++) { n.hunger = 0; t.frames(1); } t.need("puts a wash on, their own", tub.state == 1 && c.smart.theirs(tub, n)); t.frames(120); t.cut();
            t.need("nobody else can empty it", !c.smart.theirs(tub, g.player));
        } finally { u.tenant = tenant; tv.show(0); t.cut(); g.reviewCam = null; c.smart.instant = true; }
    }

    /** Fish in the pan, the bag down to the bin. Him, a resident, somebody in the way, halfway off, and a save in the middle. */
    static void smartKitchen() {
        t.section("Smart objects: stove and trash can (SO-07, SO-36)");
        ready(); CityChecksEvents.jump(15); c.enforcement.devWanted(0); t.frames(30);
        Furniture hob = inside("unit_a", rpg.render.InteriorModel.RANGE); var u = c.leases.units.get("unit_a"); long tenant = u.tenant; var used = new java.util.HashSet<Npc>(); var p = DevCity.place("unit_a");
        t.need("a stove in the flat", hob != null); if (hob == null) return; var raw = Items.find("raw_trout"); var fish = Items.find("trout");
        try {
            u.tenant = c.me; stand(hob, .45f); t.need("nothing on him to cook: no", !use(hob, "smart"));
            g.give(g.player, raw, 2); int had = g.player.inv.count(fish); film(hob, 1.5f, 1.7f, 1.6f, "kitchen-cold");
            CityChecksReel.film("cook-him", astratto.cam.AstrattoCam.Size.MEDIUM, astratto.cam.AstrattoCam.Angle.SIDE, java.util.List.of(g.player), java.util.List.of());
            t.need("he puts one on", press(hob, "smart")); t.frames(90); t.need("ring's lit", hob.state == 1);
            Npc n = guest(used, hob, 0); t.need("somebody else has to wait", n != null && !c.life.scenarios.available(hob, n) && c.smart.stove(n) != hob);
            if (n != null) g.teleport(n, hob.x, hob.floor, p.z0 + 9);
            t.frames(360); t.cut(); t.need("one raw gone, one cooked, ring off", g.player.inv.count(raw) == 1 && g.player.inv.count(fish) == had + 1 && hob.state == 0);
            stand(hob, .45f); use(hob, "smart"); t.frames(100); g.player.cs.lastHurt = g.time + .01; t.frames(60); t.need("hit halfway: still raw, ring off", g.player.inv.count(raw) == 1 && g.player.inv.count(fish) == had + 1 && hob.state == 0);
            // her own dinner
            CityChecksEvents.jump(19); n = null; int home = 0, hungry = 0;
            for (Npc q : g.npcs) {
                if (n != null || !q.alive || q.dummy || q.routine == null || q.routine.visitor != null || q.watch() || q.soldier || q.duty != null || q.fearOf != 0 || q.restraint != 0 || q.ragdoll != 0 || q.routine.pet != null || q.asleep() || !Float.isFinite(q.homeX)) continue;
                boolean off = true; for (int h = 19; h < 23; h++) off &= !q.routine.onShift(h); if (!off) continue; home++; if (c.trade.larder(q) <= 0) continue; hungry++;
                // he's got the evening off and food in, so he's gone home hungry
                float wasX = q.x, wasY = q.y, wasZ = q.z; if (!q.loaded) g.ai.reload(q); c.life.scenarios.interrupt(q); g.ai.brain().seating.stand(q); g.teleport(q, q.homeX, q.homeY, q.homeZ);
                if (c.smart.stove(q) == null) { q.homeX = hob.x + hob.front()[0] * 2; q.homeY = hob.floor; q.homeZ = hob.z + hob.front()[1] * 2; g.teleport(q, q.homeX, q.homeY, q.homeZ); u.tenant = q.id; System.out.println("    (kitchen) no house in town has a stove. " + q.name + " gets the flat for the evening"); }
                if (c.smart.stove(q) != null) { n = q; q.hunger = .7f; q.routine.eatingUntil = -1; q.goal = rpg.ai.Brain.Goal.CITY; q.nextThink = 0; } else g.teleport(q, wasX, wasY, wasZ);
            }
            if (n == null) t.need("didn't start right: nobody off till late with food in and a stove at home (" + home + " off, " + hungry + " of them with food in)", false);
            if (n != null) { if (!n.loaded) g.ai.reload(n); c.life.scenarios.interrupt(n); hob = c.smart.stove(n);
                float[] at = front(hob, 2.4f); t.at(at[0], at[1], at[2], 0); t.frames(20);
                n.nextThink = 0; int in = c.trade.larder(n), bags = c.smart.rubbish.scrapsOf(n); n.routine.cookedAt = -99; n.routine.cookFrom = -1; n.routine.eatingUntil = -1;
                CityChecksReel.film("cook-her", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, java.util.List.of(n), java.util.List.of()); boolean lit = false;
                for (int i = 0; i < 1500 && c.trade.larder(n) == in; i++) { n.hunger = Math.max(n.hunger, .56f); n.routine.mealAt = dark.econ.Trade.HOME; n.routine.mealAsk = g.time + 9; t.frames(1); lit |= hob.state == 1; }
                t.need(n.name + " cooks, then eats out of the cupboard (" + in + " to " + c.trade.larder(n) + ", " + n.routine.doing + ")", lit && c.trade.larder(n) < in); t.need("and there's something to throw out", c.smart.rubbish.scrapsOf(n) > bags); t.frames(120); t.cut();
            }
            // the bin
            Furniture can = null; for (var f : g.objects.furniture) if (can == null && dark.ai.Rubbish.bin(f) && f.exists() && f.floor == DevCity.FLOOR && g.vox.navigation.validPoint(front(f, .55f)[0], f.floor, front(f, .55f)[2], d -> false)) can = f;
            t.need("a bin in the street", can != null); if (can == null) return; stand(can, .5f); t.frames(20);
            ItemStack was = g.player.eq.get(ItemDef.Slot.MAIN); g.state.mint(CityBat(), 1); g.player.eq.set(ItemDef.Slot.MAIN, new ItemStack(CityBat(), 1)); var in = c.smart.rubbish.inside(can).contents; int before = in.stacks().size();
            CityChecksReel.film("bin-him", astratto.cam.AstrattoCam.Size.MEDIUM, astratto.cam.AstrattoCam.Angle.SIDE, java.util.List.of(g.player), java.util.List.of());
            t.need("in with it", press(can, "bin")); t.frames(100); t.cut(); t.need("out of his hand, into the bin", g.player.eq.get(ItemDef.Slot.MAIN) == null && in.stacks().size() == before + 1); g.player.eq.set(ItemDef.Slot.MAIN, was);
            Npc m = guest(used, can, 3); if (m != null) {
                float[] at = front(can, 5); g.teleport(m, at[0], at[1], at[2]); m.hunger = 0; m.routine.eatingUntil = -1; g.state.mint(dark.item.CityItems.TRASH_BAG, 1); m.store(new ItemStack(dark.item.CityItems.TRASH_BAG, 1)); int b = c.smart.rubbish.binned; CityChecksEvents.jump(19); m.nextThink = 0;
                CityChecksReel.film("bin-her", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, java.util.List.of(m), java.util.List.of());
                for (int i = 0; i < 1800 && c.smart.rubbish.binned == b; i++) { m.hunger = 0; t.frames(1); } t.need(m.name + " takes the rubbish out (" + m.routine.doing + ", " + m.lastOutcome + ")", c.smart.rubbish.binned > b && !m.inv.has(dark.item.CityItems.TRASH_BAG, 1)); t.frames(60); t.cut();
            }
            for (int i = 0; i < 8; i++) { g.advanceTime(1440, "a day"); c.morning(); t.frames(20); } t.need("Monday's been: empty", in.stacks().isEmpty() && c.smart.rubbish.collected > 0);
        } finally { u.tenant = tenant; t.cut(); g.reviewCam = null; c.smart.instant = true; }
    }
    private static ItemDef CityBat() { return Items.find("bat"); }
    /** A full bench through a save, then one of them shot and one cuffed. */
    private static void whereIs(String when, Furniture b) {
        var on = c.smart.sitting.on(); var who = new java.util.ArrayList<String>(); for (long id : b.holders()) who.add((g.actor(id) == null ? "nobody" : g.actor(id).name) + " at " + b.spot(g, id));
        System.out.printf(java.util.Locale.ROOT, "    (seats) %s: he's at (%.2f, %.2f, %.2f), %.2f m from the bench, sitting on %s, down %b, body %b, last hurt %.1f, now %.1f; bench held by %s%n", when, g.player.x, g.player.y, g.player.z, Math.hypot(g.player.x - b.x, g.player.z - b.z), on == null ? "nothing" : on.label() + " " + on.id, c.smart.sitting.settled(), g.player.body != 0, g.player.cs.lastHurt, g.time, who);
    }
    /** Cuffed or floored while he's still on his way down: walking in, turning, lowering himself. On his feet or on the floor, never half in a chair. */
    static void smartHalfDown() {
        t.section("Smart objects: stopped halfway into a chair (SO-29)");
        ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); var used = new java.util.HashSet<Npc>(); Furniture chair = null; var s = g.ai.brain().seating; Npc cop = null; for (Npc q : g.npcs) if (cop == null && q.alive && q.watch() && !q.soldier && q.duty == null) cop = q; if (cop != null && !cop.loaded) g.ai.reload(cop);
        for (var f : g.objects.furniture) if (chair == null && f.kind == Furniture.Kind.CHAIR && f.exists() && f.sitter == 0 && f.floor == DevCity.FLOOR && s.beside(f) != null) chair = f;
        t.need("a free chair", chair != null); if (chair == null) return; Furniture q = chair; float[] by = s.beside(q); t.at(by[0] + 1.5f, q.floor, by[1] + 1.5f, 0); t.frames(30);
        try {
            for (String how : new String[]{"cuffed", "floored"}) for (String when : new String[]{"walking in", "turning", "lowering"}) {
                Npc n = guest(used, q, 0); if (n == null) { t.need("didn't start right: nobody left to sit down", false); return; } boolean there = false;
                for (int i = 0; i < 500 && !there; i++) {
                    dine(n, q); t.frames(1); if (!n.seated || n.seatFurniture != q.id) continue;
                    double walk = Math.hypot(n.seatFrontX - n.standX, n.seatFrontZ - n.standZ) / rpg.ai.Seating.STEP, at = g.time - n.seatSince;
                    there = at > switch (when) { case "walking in" -> walk * .5; case "turning" -> walk + rpg.ai.Seating.TURN * .5; default -> walk + rpg.ai.Seating.TURN + rpg.ai.Seating.EASE * .5; };
                }
                if (!there) { t.need("didn't start right: " + n.name + " never got as far as " + when + " (" + n.lastOutcome + ")", false); continue; }
                if (how.equals("cuffed")) { if (cop == null) { t.need("didn't start right: no officer", false); return; } g.teleport(cop, by[0] + 1.6f, q.floor, by[1] + 1.6f); g.law.arrest(n, DevCity.CITY, cop); if (!c.arrests.escorts.containsKey(n.id)) { t.need("didn't start right: " + cop.name + " never took hold of " + n.name, false); continue; } } else g.reactions.knockDown(n, (float) Math.cos(n.yaw), (float) -Math.sin(n.yaw), 110, n.x, n.y + 1.1f, n.z);
                float lx = n.x, lz = n.z; double most = 0; rpg.Rpg.traced = n; for (int i = 0; i < 150; i++) { t.frames(1); if (Math.hypot(n.x - lx, n.z - lz) > .25) System.out.printf(java.util.Locale.ROOT, "      (moved) frame %d: %.2f, %.2f to %.2f, %.2f, goal %s, duty %s, seated %b, %s%n", i, lx, lz, n.x, n.z, n.goal, n.duty == null ? "none" : n.duty.why, n.seated, n.lastOutcome); if (how.equals("cuffed")) most = Math.max(most, Math.hypot(n.x - lx, n.z - lz)); lx = n.x; lz = n.z; }
                rpg.Rpg.traced = null; boolean clear = !n.seated && !n.seatDown && n.seatFurniture == 0 && n.riseSince < 0; double off = Math.hypot(n.x - q.x, n.z - q.z);
                t.need(String.format(java.util.Locale.ROOT, "%s while %s: off it, chair free (sitter %d, seated %b, still rising %b, %.2f m from it, floor %.2f)", how, when, q.sitter, n.seated, n.riseSince >= 0, off, n.y - q.floor), clear && q.sitter == 0 && (how.equals("floored") || off > .45 && Math.abs(n.y - q.floor) < .3));
                if (how.equals("cuffed")) t.need(String.format(java.util.Locale.ROOT, "%s while %s: no jump (%.2f m in a frame)", how, when, most), most < .25);
                c.arrests.escorts.remove(n.id); n.arrestedUntil = 0; if (cop != null) { cop.restraint = 0; cop.duty = null; } n.duty = null; n.restraint = 0; g.ai.discard(n); t.frames(60);
            }
        } finally { g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    static void smartSeatsKept() {
        t.section("Smart objects: who sat where, saved, shot and arrested (SO-29)");
        ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); var used = new java.util.HashSet<Npc>(); Furniture bench = null;
        for (var f : g.objects.furniture) if (bench == null && f.places() >= 3 && f.exists() && f.seatedOn(g) == 0 && f.floor == DevCity.FLOOR && g.ai.brain().seating.beside(f) != null) bench = f;
        t.need("a bench for three", bench != null); if (bench == null) return; Furniture b = bench;
        try {
            float[] by = g.ai.brain().seating.beside(b); t.at(by[0], b.floor, by[1], 0); t.frames(60); t.need("he sits", use(b, "sit") && seatIn(500));
            var row = new java.util.ArrayList<Npc>(); for (int k = 1; k < 3; k++) { Npc n = guest(used, b, k * .7f); if (n != null) { row.add(n); dine(n, b); } }
            for (int i = 0; i < 900 && row.stream().anyMatch(n -> !n.settled()); i++) { for (Npc n : row) n.routine.eatingUntil = g.time + 14; t.frames(1); }
            for (Npc n : row) if (!n.settled()) { float[] m = g.ai.brain().seating.middle(b, n.id), w = g.ai.brain().seating.wayIn(b, m[0], m[1]); System.out.printf(java.util.Locale.ROOT, "    (seats) %s isn't sat: place %d at %.2f, %.2f, way in %s, he's at %.2f, %.2f, turned it down %b, %s, %s%n", n.name, b.spot(g, n.id), m[0], m[1], w == null ? "none" : String.format(java.util.Locale.ROOT, "%.2f, %.2f", w[0], w[1]), n.x, n.z, g.ai.brain().seating.refused(n, b), n.routine.doing, n.lastOutcome); }
            t.need("two beside him", row.size() == 2 && row.stream().allMatch(n -> n.settled() && n.seatFurniture == b.id)); if (row.size() < 2) return;
            int mine = b.spot(g, g.player.id), one = b.spot(g, row.get(0).id), two = b.spot(g, row.get(1).id); long a1 = row.get(0).id, a2 = row.get(1).id;
            var file = java.nio.file.Path.of("build", "seats-kept.json"); whereIs("before the save", b); boolean kept = new rpg.SaveSystem(g).save(file); whereIs("saved", b); kept &= new rpg.SaveSystem(g).load(file); if (g.objects.get(b.id) != b) System.out.println("    (seats) the load made a new bench"); whereIs("just loaded", b); t.frames(1); whereIs("a frame later", b); t.frames(10); whereIs("ten more", b); t.need("saved and loaded", kept); t.frames(110); whereIs("two seconds on", b);
            Npc n1 = (Npc) g.actor(a1), n2 = (Npc) g.actor(a2);
            t.need("he's still on it, same place", c.smart.sitting.on() != null && c.smart.sitting.on().id == b.id && b.spot(g, g.player.id) == mine);
            t.need("so are they (" + n1.name + " " + n1.seated + ", " + n2.name + " " + n2.seated + ")", n1.seatFurniture == b.id && n2.seatFurniture == b.id && b.spot(g, a1) == one && b.spot(g, a2) == two); t.shot("seats-kept");
            for (Npc n : new Npc[]{n1, n2}) n.routine.eatingUntil = g.time + 30;
            int full = b.seatedOn(g); g.combat.bleedOut(n1); t.frames(60); t.need("shot dead: his place is free (" + full + " to " + b.seatedOn(g) + ", whoever ran off not counted)", !n1.alive && !b.holders().contains(a1) && n1.seatFurniture != b.id);
            c.enforcement.devWanted(0); n2.restraint = Actor.CUFFED; t.frames(90); t.need("cuffed: so is hers (" + b.seatedOn(g) + ")", n2.seatFurniture != b.id && !b.holders().contains(a2)); n2.restraint = 0;
            Npc next = guest(used, b, 1); t.need("and the next one can have it", next != null && !b.taken(g, next.id));
        } finally { c.smart.sitting.let(); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }

    /** Two residents and him at one bar, one server. In turn, paid for, and nobody robbed when it goes wrong halfway. */
    static void smartBar() {
        t.section("Smart objects: a drink at the bar, in line (SO-08)");
        ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1");
        Furniture bar = at("restaurant/Bar"); var q = c.smart.counters; var p = DevCity.place("restaurant"); var used = new java.util.HashSet<Npc>(); t.need("a bar", bar != null && q.counter(bar)); if (bar == null) return;
        try {
            float[] at = bar(bar, 4); t.at(at[0], at[1], at[2], 0); t.frames(30);
            // Joey's the one who went missing from the list, so it's a day he works
            Npc joey = null; for (Npc k : g.npcs) if (k.name.equals("Joey Marino")) joey = k;
            for (int i = 0; i < 8 && joey != null && !joey.routine.onShift(g.state.hourOfDay()); i++) { g.advanceTime(1440, "the test waits for Joey's day"); c.morning(); t.frames(3); }   // no hour(13) as well: it's a touch past one, and that made it two days a go
            t.frames(60); boolean his = joey != null && joey.alive && joey.routine.onShift(g.state.hourOfDay()); t.need("a day Joey works", his);
            // where they are by themselves. Nobody gets put anywhere
            for (Npc k : g.npcs) if (c.staffOf(c.stores.get("restaurant")).contains(k.id)) System.out.printf(java.util.Locale.ROOT, "    (bar) left to himself: %s, on shift %b, %s, %.0f m from the bar at %.1f, %.1f, %s%n", k.name, k.routine != null && k.routine.onShift(g.state.hourOfDay()), p.inside(k.x, k.z) ? "inside" : "not in the place", k.distTo(bar.x, bar.z), k.x, k.z, k.lastOutcome);
            for (int i = 0; i < 900 && q.shut(bar); i++) t.frames(1);
            System.out.printf(java.util.Locale.ROOT, "    (bar) %s, day %d, %.2f o'clock%n", g.state.weekdayName(), g.state.day(), g.state.hourOfDay());
            for (Npc k : g.npcs) if (c.staffOf(c.stores.get("restaurant")).contains(k.id)) System.out.printf("    (bar) %s: alive %b, about %b, on shift %b, %s, duty %s, goal %s, fears %d%n", k.name, k.alive, k.loaded, k.routine != null && k.routine.onShift(g.state.hourOfDay()), p.inside(k.x, k.z) ? "inside" : "not in the place", k.duty == null ? "none" : k.duty.why, k.goal, k.fearOf);
            if (his) {   // the rest of them out of it for a moment: is he enough on his own?
                var out = new java.util.HashMap<Npc, float[]>(); float[] yard = front(at("diner/Jukebox"), 2);
                for (Npc k : g.npcs) if (k != joey && c.staffOf(c.stores.get("restaurant")).contains(k.id) && p.inside(k.x, k.z)) { out.put(k, new float[]{k.x, k.y, k.z}); g.teleport(k, yard[0], yard[1], yard[2]); }
                String no = q.why(bar); t.need("Joey on his own, inside " + p.inside(joey.x, joey.z) + ": open (" + no + ")", no == null && p.inside(joey.x, joey.z)); out.forEach((k, w) -> g.teleport(k, w[0], w[1], w[2]));
            }
            t.need("open, somebody on (" + q.why(bar) + ")", !q.shut(bar)); if (q.shut(bar)) return; var s = c.stores.get("restaurant"); var keep = c.staffOf(s);
            var line = new java.util.ArrayList<Npc>(); while (line.size() < 2) { Npc n = guest(used, bar, 0); if (n == null) break; if (keep.contains(n.id)) continue; float[] x = bar(bar, .5f); { float[] o = c.smart.counters.out(bar); float al = line.isEmpty() ? 1.1f : -1.1f; x[0] -= o[1] * al; x[2] += o[0] * al; } g.teleport(n, x[0], x[1], x[2]); n.hunger = .2f; n.routine.lastDrink = -1e9; n.routine.eatingUntil = -1; n.routine.visitor = "LOCAL"; n.routine.postPlace = p.id; n.routine.postX = x[0]; n.routine.postY = x[1]; n.routine.postZ = x[2]; CityChecks.drain(Money.pocket(n.id)); fixture(Money.pocket(n.id), 40); line.add(n); }
            t.need("two of them", line.size() == 2); if (line.size() < 2) return; Npc a = line.get(0), b = line.get(1); int had = stocked(s); long from = g.state.eventsTotal; long ca = c.money.pocketOf(a.id), cb = c.money.pocketOf(b.id);
            CityChecksReel.film("bar-line", astratto.cam.AstrattoCam.Size.WIDE, astratto.cam.AstrattoCam.Angle.SIDE, java.util.List.of(a, b), java.util.List.of(g.player));
            t.need("both want one", sent(a, p, bar) & sent(b, p, bar)); for (int i = 0; i < 300 && q.place(bar, b) < 0; i++) t.frames(1);
            t.need("in line, one behind the other (" + q.place(bar, a) + ", " + q.place(bar, b) + ")", q.place(bar, a) >= 0 && q.place(bar, b) >= 0 && q.place(bar, a) != q.place(bar, b));
            stand(bar, .5f); t.need("he joins the back", press(bar, "queue") && q.place(bar, g.player) == 2); boolean early = false, mine = false; int k = 0; Npc srv = null; String queue = "";
            for (; k < 3600 && !mine; k++) { t.frames(1); if (srv == null) srv = q.server(bar); mine = g.ui.screen != null; early |= mine && (drank(a, from) == 0 || drank(b, from) == 0);
                String now = "a " + q.place(bar, a) + ", b " + q.place(bar, b) + ", him " + q.place(bar, g.player) + ", server " + (q.server(bar) == null ? "nobody" : q.server(bar).name) + ", drinks " + drank(a, from) + " and " + drank(b, from) + ", b is " + b.lastOutcome; if (!now.equals(queue)) { queue = now; System.out.printf("      (bar) %.1f s %s%n", k / 60.0, now); } if (k % 30 == 0) for (Npc n : line) n.fearOf = 0; }
            t.reel.mark("his turn"); System.out.printf("    (bar) server %s, his turn after %.1f s%n", srv == null ? "nobody" : srv.name, k / 60.0);
            t.need("both served before him, a drink each off the shelf (" + had + " to " + stocked(s) + ")", mine && !early && drank(a, from) == 1 && drank(b, from) == 1 && stocked(s) <= had - 2); t.need("and paid for ($" + ca + " to " + c.money.pocketOf(a.id) + ", $" + cb + " to " + c.money.pocketOf(b.id) + ")", c.money.pocketOf(a.id) < ca && c.money.pocketOf(b.id) < cb);
            t.frames(20); t.shot("bar-his-turn"); g.ui.closeAll(); t.frames(30); t.need("he's out of the line after", q.place(bar, g.player) < 0); t.cut();
            // pulled away while it's being made
            Npc n = a; float[] x = bar(bar, .5f); n.routine.eatingUntil = -1; n.routine.lastDrink = -1e9; g.ai.brain().seating.stand(n); t.frames(120); g.teleport(n, x[0], x[1], x[2]); had = stocked(s); ca = c.money.pocketOf(n.id); c.life.scenarios.interrupt(n); t.need("another round", c.life.scenarios.send(n, p, bar));
            for (int i = 0; i < 1200 && !(q.place(bar, n) == 0 && q.server(bar) != null && q.server(bar).using(g.time) > .3f); i++) t.frames(1); t.need("it's being made", q.place(bar, n) == 0); c.life.scenarios.interrupt(n); g.teleport(n, at[0], at[1], at[2]); n.routine.lastDrink = g.state.minutes; t.frames(180);
            t.need("walked off: not sold, not charged, line's clear", stocked(s) == had && c.money.pocketOf(n.id) == ca && q.place(bar, n) < 0);
            // saved with him in line
            stand(bar, .5f); use(bar, "queue"); t.frames(10); var file = java.nio.file.Path.of("build", "bar-line.json"); had = stocked(s); long cash = c.money.pocketOf(c.me); t.need("saved and loaded in line", new rpg.SaveSystem(g).save(file) && new rpg.SaveSystem(g).load(file)); t.frames(60);
            t.need("nothing sold, nothing owed, can ask again", stocked(c.stores.get("restaurant")) == had && c.money.pocketOf(c.me) == cash && q.place(bar, g.player) < 0);
        } finally { t.cut(); g.ui.closeAll(); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }

    /** The diner's jukebox on, two residents and him in front of it. Off, and they stop. */
    static void smartDance() {
        t.section("Smart objects: dancing at the jukebox (SO-70)");
        ready(); CityChecksEvents.jump(14); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); Furniture juke = at("diner/Jukebox"); var d = c.smart.dancing; var p = DevCity.place("diner"); var used = new java.util.HashSet<Npc>();
        t.need("a jukebox", juke != null); if (juke == null) return;
        try {
            juke.show(0); stand(juke, 1.8f); t.frames(20); t.need("nothing on: no dancing", juke.options(g, g.player).stream().noneMatch(o -> o.id().equals("dance"))); juke.show(1);
            var two = new java.util.ArrayList<Npc>(); while (two.size() < 2) { Npc n = rival(used, juke, p, 3 + two.size(), 0); if (n == null) break; if ("quiet".equals(n.routine.trait) || "stern".equals(n.routine.trait) || c.staffOf(c.stores.get("diner")).contains(n.id)) continue; float[] x = front(juke, 3 + two.size()); g.teleport(n, x[0], x[1], x[2]); n.hunger = 0; n.fatigue = 0; n.routine.eatingUntil = -1; n.routine.postPlace = p.id; n.routine.postX = x[0]; n.routine.postY = x[1]; n.routine.postZ = x[2]; two.add(n); }
            t.need("two who'd dance", two.size() == 2); if (two.size() < 2) return;
            CityChecksReel.film("dance", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.FRONT, java.util.List.of(g.player), new java.util.ArrayList<>(two));
            t.need("they're up for it", c.life.scenarios.send(two.get(0), p, juke) & c.life.scenarios.send(two.get(1), p, juke)); t.need("so is he", use(juke, "dance"));
            for (int i = 0; i < 600 && two.stream().anyMatch(n -> n.danceUntil < g.time); i++) { for (Npc n : two) n.hunger = 0; t.frames(1); } t.reel.mark("all dancing"); double gap = 9; var all = new java.util.ArrayList<Actor>(two); all.add(g.player); for (Actor a : all) for (Actor b : all) if (a != b) gap = Math.min(gap, Math.hypot(a.x - b.x, a.z - b.z));
            t.need(String.format("three on the floor, %.2f m apart", gap), all.stream().allMatch(a -> a.danceUntil > g.time) && d.dancers(juke) == 3 && gap > .85); t.frames(300);
            juke.show(0); t.frames(120); t.reel.mark("music's off"); t.need("music's off, so are they", all.stream().noneMatch(a -> a.danceUntil > g.time) && d.dancers(juke) == 0); t.frames(60); t.cut();
        } finally { t.cut(); juke.show(0); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    /** A knife out in the shop. They go for the door, not the corner. */
    static void smartExits() {
        t.section("Smart objects: the way out (SO-79)");
        ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); var used = new java.util.HashSet<Npc>(); var ex = c.smart.exits; int through = 0, tried = 0;
        try {
            for (String place : new String[]{"diner", "restaurant", "jeweler"}) {
                var p = DevCity.placeOrNull(place); Furniture by = null; if (p == null) continue;
                for (var e : CityFixtures.FURNITURE.entrySet()) if (by == null && e.getKey().startsWith(place + "/") && e.getValue().floor == DevCity.FLOOR && g.ai.brain().seating.beside(e.getValue()) != null) by = e.getValue(); if (by == null) continue;
                float cx = p.cx(), cz = p.cz(); float[] bad = null, good = null;
                for (float r = 0; r < 9 && good == null; r += .5f) for (int k = 0; k < 16; k++) { float x = cx + r * (float) Math.cos(k * .3927), z = cz + r * (float) Math.sin(k * .3927); if (!p.inside(x, z) || !g.vox.navigation.validPoint(x, DevCity.FLOOR, z, d -> false)) continue; if (bad == null) bad = new float[]{x, z}; else if (Math.hypot(x - bad[0], z - bad[1]) > 3) { good = new float[]{x, z}; break; } }
                if (good == null) continue; Npc b = guest(used, by, 0), n = guest(used, by, 0); if (b == null || n == null) break; t.at(good[0], DevCity.FLOOR, good[1], 0); t.frames(20);
                g.teleport(b, bad[0], DevCity.FLOOR, bad[1]); g.teleport(n, good[0], DevCity.FLOOR, good[1]); tried++;
                CityChecksReel.film("exit-" + place, astratto.cam.AstrattoCam.Size.WIDE, astratto.cam.AstrattoCam.Angle.ANY, java.util.List.of(n), java.util.List.of(b)); t.frames(30);
                float[] w = ex.way(n, b.x, b.z);
                for (float r = 3; r < 9 && w == null; r += .5f) for (int k = 0; k < 16 && w == null; k++) { float x = bad[0] + r * (float) Math.cos(k * .3927), z = bad[1] + r * (float) Math.sin(k * .3927); if (!p.inside(x, z) || !g.vox.navigation.validPoint(x, DevCity.FLOOR, z, d -> false)) continue; g.teleport(n, x, DevCity.FLOOR, z); w = ex.way(n, b.x, b.z); }
                if (w == null) { t.need("didn't start right: no way out of the " + place + " that isn't past her", false); t.cut(); continue; } b.waitUntil = g.time + 20; n.fearOf = b.id; n.fearX = b.x; n.fearZ = b.z; n.fearSeenAt = g.time; n.goal = rpg.ai.Brain.Goal.FLEE; n.nextThink = 0; boolean out = false; double near = 99;
                for (int i = 0; i < 900 && !out; i++) { t.frames(1); near = Math.min(near, n.distTo(b)); out = !p.inside(n.x, n.z); } if (out) through++;
                System.out.printf("    (exit) %s: %s %s, a way out %b, nearest to him %.1f m, %s%n", place, n.name, out ? "got out" : "stayed in", w != null, near, n.lastOutcome); t.need(place + ": out of the building", out); t.frames(60); t.cut(); n.fearOf = 0; b.fearOf = 0;
            }
            t.need(through + " of " + tried + " got out", tried >= 2 && through == tried);
        } finally { t.cut(); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    /** The one he's scared of comes in by the door he's running for. Then the same door again, one in and one out, nobody scared of anybody. */
    static void smartDoorway() {
        t.section("Smart objects: two people, one doorway"); 
        ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); var used = new java.util.HashSet<Npc>(); var ex = c.smart.exits;
        try {
            for (String name : new String[]{"doorway-scared", "doorway-calm"}) {
                boolean scared = name.endsWith("scared"); var p = DevCity.place("jeweler"); Furniture by = null;
                for (var e : CityFixtures.FURNITURE.entrySet()) if (by == null && e.getKey().startsWith("jeweler/") && e.getValue().floor == DevCity.FLOOR && g.ai.brain().seating.beside(e.getValue()) != null) by = e.getValue();
                var doors = ex.street(p); if (by == null || doors.isEmpty()) { t.need(name + ": a shop with an open street door", false); return; }
                float[] in = null, door = null; double most = 0;
                for (float[] d : doors) for (float r = 2; r < 13; r += .5f) for (int k = 0; k < 24; k++) { float x = d[0] + r * (float) Math.cos(k * .2618), z = d[1] + r * (float) Math.sin(k * .2618); if (r > most && p.inside(x, z) && g.vox.navigation.validPoint(x, DevCity.FLOOR, z, q -> false) && doors.stream().allMatch(o -> Math.hypot(x - o[0], z - o[1]) >= Math.hypot(x - d[0], z - d[1]))) { most = r; in = new float[]{x, z}; door = d; } }
                float[] outside = null; if (door != null) for (float r = 8; r >= 6.2f && outside == null; r -= .3f) { float x = door[0] + door[2] * r, z = door[1] + door[3] * r; if (g.vox.navigation.validPoint(x, DevCity.FLOOR, z, q -> true)) outside = new float[]{x, z}; }
                if (outside == null) { t.need(name + ": room to stand inside and out", false); continue; }
                c.enforcement.incidents.clear(); c.enforcement.perimeters.clear();   // she'd walk round the last scene's police
                Npc n = rival(used, by, p, 1, 0), b = rival(used, by, p, 1, 1); if (n == null || b == null) { t.need(name + ": two people for it", false); return; }
                t.at(in[0], DevCity.FLOOR, in[1], 0); g.teleport(n, in[0], DevCity.FLOOR, in[1]); g.teleport(b, outside[0], DevCity.FLOOR, outside[1]);
                b.routine.postX = in[0]; b.routine.postZ = in[1]; b.nextThink = 0; n.routine.postX = scared ? in[0] : outside[0]; n.routine.postZ = scared ? in[1] : outside[1];
                CityChecksReel.film(name, astratto.cam.AstrattoCam.Size.WIDE, astratto.cam.AstrattoCam.Angle.ANY, java.util.List.of(n), java.util.List.of(b));
                double d0 = Math.hypot(b.x - door[0], b.z - door[1]); int wait = 0; while (Math.hypot(b.x - door[0], b.z - door[1]) > 6.1 && wait++ < 400) t.frames(1);
                boolean first = !scared || ex.way(n, b.x, b.z) != null;
                System.out.printf("    (doorway) %s: %s %.1f m from the door inside, %s %.1f m outside (was %.1f), his door free when he starts %b%n", name, n.name, Math.hypot(n.x - door[0], n.z - door[1]), b.name, Math.hypot(b.x - door[0], b.z - door[1]), d0, first);
                if (wait >= 400 || !first) { t.need(name + ": she's on her way in and the door's still his to pick", false); t.cut(); continue; }
                if (scared) { n.fearOf = b.id; n.fearX = b.x; n.fearZ = b.z; n.fearSeenAt = g.time; n.goal = rpg.ai.Brain.Goal.FLEE; n.nextThink = 0; } t.reel.mark(scared ? "sees her" : "off they go");
                double near = 99, start = g.time, close = 0, plain = 0, say = -9; boolean nOut = false, bIn = false, wasOut = false; int turns = 0, had = 0, back = 0; String was = "";
                while (g.time - start < 30 && !(nOut && bIn)) {
                    double before = g.time; t.frames(1); double dt = g.time - before, gap = n.distTo(b); near = Math.min(near, gap); nOut |= !p.inside(n.x, n.z); bIn |= p.inside(b.x, b.z);
                    if (scared && n.fearOf == 0 && !nOut) { System.out.println("      (doorway) he's stopped being scared and he's still inside"); break; }
                    int now1 = ex.turns(n); if (now1 > had) { turns += now1 - had; System.out.printf("      (doorway) %.2f %s changes his mind, %s, knows where she is %b%n", g.time - start, n.name, ex.stuck(n) ? "waits" : "goes for a door", ex.knows(n, b)); } had = now1;
                    boolean inside = p.inside(n.x, n.z); if (wasOut && inside) back++; wasOut = !inside;
                    if (gap < 1) close += dt; if (scared && n.sneaking && !nOut && g.vox.sight(b.x, b.eyeY(), b.z, n.x, n.chestY(), n.z)) plain += dt;
                    String now = n.goal + ", " + n.lastOutcome; if (!now.equals(was)) System.out.printf("      (doorway) %.2f %s: %s%n", g.time - start, n.name, now); was = now;
                    if (gap < 1.5 && g.time - say >= .5) { say = g.time; for (Npc q : new Npc[]{n, b}) System.out.printf("      (doorway) %.2f %s at %.2f, %.2f, going %.2f, wants %.2f, %.2f m from the door%n", g.time - start, q.name, q.x, q.z, q.real, q.told, Math.hypot(q.x - door[0], q.z - door[1])); }
                }
                System.out.printf("    (doorway) %s: out %b, in %b, %.1f s, nearest %.2f m, under a metre for %.1f s, ducked in plain sight %.1f s%n", name, nOut, bIn, g.time - start, near, close, plain);
                if (scared) System.out.printf("    (doorway) %s: changed his mind %d times, went back in %d times%n", name, turns, back);
                t.need(name + ": he's out and she's in", nOut && bIn);
                if (scared) { t.need("he never runs into her arms", near > 1); t.need("no to and fro (" + turns + " changes of mind, back in " + back + ")", turns <= 2 && back == 0); t.need("no ducking where she can see him", plain < 1); } else t.need("they don't stand there jammed", close < 1.5);
                t.frames(40); t.cut(); n.fearOf = 0; b.fearOf = 0;
            }
        } finally { t.cut(); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }

    /** The whole town on paper: places, doors, furniture, people, where and what number. */
    static void homesCensus() {
        t.section("Smart objects: the town on paper"); var l = new java.util.ArrayList<String>(); var L = java.util.Locale.ROOT;
        for (var p : DevCity.PLACES) { l.add("place " + p.id + " " + p.use + " " + p.x0 + "," + p.z0 + "," + p.x1 + "," + p.z1); for (var e : new java.util.TreeMap<>(p.points).entrySet()) l.add("point " + p.id + "/" + e.getKey() + " " + java.util.Arrays.toString(e.getValue())); }
        for (var f : g.objects.furniture) l.add((dark.world.Homes.ours(f.id) ? "NEW " : "") + "furniture " + f.id + " " + f.kind + " " + f.name + " " + f.x0 + "," + f.z0 + "," + f.x1 + "," + f.z1 + " " + f.floor + " " + f.facing);
        for (var e : new java.util.TreeMap<>(CityFixtures.DOORS).entrySet()) l.add("door " + e.getKey() + " " + e.getValue().id);
        for (Npc n : g.npcs) l.add(String.format(L, "person %d %s, home %s %.1f,%.1f, post %s", n.id, n.name, n.routine == null ? "-" : n.routine.home, n.homeX, n.homeZ, n.routine == null ? "-" : n.routine.postPlace));
        for (var u : new java.util.TreeMap<>(c.leases.units).entrySet()) l.add("flat " + u.getKey() + " " + u.getValue().tenant);
        String file = "homes-with"; java.util.Collections.sort(l);
        try { java.nio.file.Files.write(java.nio.file.Path.of("build", file + ".txt"), l); } catch (java.io.IOException e) { t.need("wrote it down", false); return; }
        long mine = l.stream().filter(x -> x.startsWith("NEW ")).count(); System.out.println("    (homes) " + file + ": " + l.size() + " lines, " + mine + " of them new"); t.need("plenty of new furniture (" + mine + ")", mine > 150);
    }
    /** The first house. Can you still get about in it, does whoever lives there eat out of the fridge and watch the telly, and is it none of his business. */
    static void homesFirst() {
        t.section("Smart objects: a house with something in it"); ready(); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1");
        var p = DevCity.place("home_1"); Furniture fridge = at("home_1/Fridge"), tv = at("home_1/Tv"), chair = at("home_1/Armchair"), chest = at("home_1/Dresser"), bed = at("home_1/Bed");
        t.need("dresser, fridge, telly and a chair", fridge != null && tv != null && chair != null && chest != null); if (fridge == null || tv == null || chair == null || chest == null) return;
        try {
            for (Furniture f : new Furniture[]{fridge, tv, chair, chest}) System.out.printf("    (homes) %s #%d at %d,%d facing %d%n", f.name, f.id, f.x0, f.z0, f.facing);
            var wrong = dark.world.Placing.wrong(g); wrong.removeIf(w -> !w.startsWith("Fridge at " + fridge.x0 + "," + fridge.z0) && !w.startsWith("Tv at " + tv.x0 + "," + tv.z0) && !w.startsWith("Armchair at " + chair.x0 + "," + chair.z0) && !w.startsWith("Dresser at " + chest.x0 + "," + chest.z0)); t.need("all facing the room " + wrong, wrong.isEmpty());
            Furniture lamp = at("home_1/Floor lamp"), stool = at("home_1/Chair"), table = at("home_1/Table"), robe = at("home_1/Wardrobe");
            for (Furniture f : new Furniture[]{lamp, stool, table, robe, bed}) if (f != null) System.out.printf("    (homes) %s #%d at %d,%d facing %d%n", f.name, f.id, f.x0, f.z0, f.facing);
            t.need("a kitchen: table by the fridge, chair at it", stool != null && table != null && Math.hypot(table.x - fridge.x, table.z - fridge.z) < 3.6 && Math.hypot(table.x - stool.x, table.z - stool.z) < 1.1 && Math.abs(Math.cos(stool.yaw()) - (stool.z - table.z)) < .1 && Math.abs(Math.sin(stool.yaw()) - (stool.x - table.x)) < .1);
            t.need("a bedroom: bed, dresser and wardrobe together", robe != null && bed != null && Math.hypot(robe.x - bed.x, robe.z - bed.z) < 5 && Math.hypot(chest.x - bed.x, chest.z - bed.z) < 5);
            t.need("a lamp by the armchair, and it's on", lamp != null && lamp.state == 1 && Math.hypot(lamp.x - chair.x, lamp.z - chair.z) < 1.1);
            // every bit of floor, from the front door
            float[] in = p.point("inside"); int[] walk = walkable(p);
            t.need("all the floor can be walked to (" + walk[0] + " cells, " + walk[1] + " cut off), door included", walk[0] > 0 && walk[1] == 0 && walk[2] == 1);
            for (String k : new String[]{"bed", "inside"}) { float[] q = p.point(k); t.need("the " + k + " spot's clear", g.vox.navigation.validPoint(q[0], DevCity.FLOOR, q[2], x -> false)); } t.need("the bed's still there", bed != null && bed.exists());
            // him
            for (Furniture f : new Furniture[]{fridge, tv, chest}) { stand(f, .45f); Option o = prompt(f, "smart"); t.need(f.name + ": not his home (" + (o == null ? "nothing" : o.reason()) + ")", o != null && !o.enabled() && "This isn't your home.".equals(o.reason()) && !use(f, "smart")); }
            // whoever lives there
            Npc n = null; for (Npc q : g.npcs) if (n == null && q.alive && q.routine != null && "home_1".equals(q.routine.home)) n = q;
            t.need("somebody lives there", n != null); if (n == null) return; long day = 0; while (g.roll(n.id, (long) (g.state.minutes / 1440) * 31 + 7) > .3f && day++ < 20) g.advanceTime(1440, "till an evening in");
            CityChecksEvents.jump(19); if (n.routine.onShift(g.state.hourOfDay()) || !n.alive) { t.need("didn't start right: " + n.name + " is due at work", false); return; }
            t.at(in[0], in[1], in[2], 0); t.frames(20); if (!n.loaded) g.ai.reload(n); c.life.scenarios.interrupt(n); g.ai.brain().seating.stand(n); n.duty = null; n.fearOf = 0; if (c.trade.larder(n) <= 0) c.trade.stock(n, 2);
            float[] door = p.point("door"); g.teleport(n, door[0], door[1], door[2]); n.goal = rpg.ai.Brain.Goal.CITY; n.nextThink = 0; n.hunger = .7f; n.fatigue = 0; n.routine.eatingUntil = -1; n.routine.mealAt = dark.econ.Trade.HOME; n.routine.mealAsk = g.time + 60;
            CityChecksReel.film("house-evening", astratto.cam.AstrattoCam.Size.WIDE, astratto.cam.AstrattoCam.Angle.ANY, java.util.List.of(n), java.util.List.of());
            int had = c.trade.larder(n), early = 0; boolean hand = false; String was = ""; int i = 0;
            for (; i < 2400 && c.trade.larder(n) == had; i++) { t.frames(1); if (n.using(g.time) > .5f && Math.hypot(n.useX - fridge.x, n.useZ - fridge.z) < .7) hand = true; String now = n.routine.doing; if (!now.equals(was)) System.out.printf("      (homes) %.1f s %s: %s%n", i / 60.0, n.name, now); was = now; }
            int ate = had - c.trade.larder(n); t.reel.mark("fridge"); t.need(n.name + " eats out of the fridge, one count down (" + had + " to " + c.trade.larder(n) + "), hand in it first " + hand, hand && ate >= 1 && ate <= 2 && n.hunger < .7f); boolean sat = false, byHand = false;
            for (i = 0; i < 3600 && !sat; i++) { t.frames(1); String now = n.routine.doing; if (!now.equals(was)) System.out.printf("      (homes) %.1f s %s: %s%n", i / 60.0, n.name, now); was = now; if (tv.state == 0 && n.using(g.time) > .5f && Math.hypot(n.useX - tv.x, n.useZ - tv.z) < .9) byHand = true; sat = n.settled() && c.smart.watching(n) == tv && n.seatFurniture == chair.id && !"eating".equals(now); }
            t.need("puts it on by hand " + byHand + ", then sits down in the chair and watches (" + n.routine.doing + ", " + n.lastOutcome + ")", sat && byHand); t.frames(180); t.shot("house-first"); t.cut();
            // a minute of it: does she stay put
            int ups = 0; long in1 = n.seatFurniture; for (i = 0; i < 3600; i++) { t.frames(1); if (n.seatFurniture != in1) { if (n.seatFurniture == 0) ups++; in1 = n.seatFurniture; } } System.out.println("    (homes) a minute on: " + n.routine.doing + ", got up " + ups + " times, telly on " + (tv.state == 1)); t.need("she doesn't keep getting up", ups == 0 && tv.state == 1);
            // two for Hoodie: from the side with both of them in it, and the whole room from the corner that sees the most of it
            float mx = (tv.x + chair.x) / 2, mz = (tv.z + chair.z) / 2, ux = tv.x - chair.x, uz = tv.z - chair.z, ul = (float) Math.hypot(ux, uz); float[] side = null, corner = null; int most = -1;
            for (float r = 4; r >= 2 && side == null; r -= .5f) for (int k = -1; k <= 1; k += 2) { float x = mx - uz / ul * r * k, z = mz + ux / ul * r * k; if (side == null && p.inside(x, z) && !g.vox.solid((int) Math.floor(x), DevCity.FLOOR + 1, (int) Math.floor(z)) && g.vox.sight(x, DevCity.FLOOR + 1.7f, z, chair.x, DevCity.FLOOR + 1.2f, chair.z) && g.vox.sight(x, DevCity.FLOOR + 1.7f, z, tv.x + tv.front()[0] * .6f, DevCity.FLOOR + 1, tv.z + tv.front()[1] * .6f)) side = new float[]{x, DevCity.FLOOR + 1.7f, z, mx, DevCity.FLOOR + .8f, mz}; }
            for (float x : new float[]{p.x0 + 1.6f, p.x1 - .6f}) for (float z : new float[]{p.z0 + 1.6f, p.z1 - .6f}) { if (!p.inside(x, z) || g.vox.solid((int) Math.floor(x), DevCity.FLOOR + 2, (int) Math.floor(z))) continue; int k = 0; for (Furniture f : new Furniture[]{fridge, tv, chair, chest, bed}) if (f != null && g.vox.sight(x, DevCity.FLOOR + 2.6f, z, f.x + f.front()[0] * .7f, DevCity.FLOOR + 1, f.z + f.front()[1] * .7f)) k++; if (k > most) { most = k; corner = new float[]{x, DevCity.FLOOR + 2.6f, z, p.cx(), DevCity.FLOOR + .6f, p.cz()}; } }
            System.out.println("    (homes) picture from the side " + (side != null) + ", the corner sees " + most + " of 5; she's sat " + n.settled() + ", telly on " + (tv.state == 1));
            if (side != null) { g.reviewCam = side; t.frames(4); t.shot("house-side"); } if (corner != null) { g.reviewCam = corner; t.frames(4); t.shot("house-room"); } 
            // and from the street, through the windows either side of the set
            float[] tf = tv.front(); g.reviewCam = new float[]{tv.x - tf[0] * 6 + tf[1] * 2.5f, DevCity.FLOOR + 1.7f, tv.z - tf[1] * 6 - tf[0] * 2.5f, chair.x, DevCity.FLOOR + 1.1f, chair.z}; t.frames(20); t.shot("house-street"); g.reviewCam = null; t.need("nothing else came out of the cupboard", c.trade.larder(n) == had - ate);
            // called away with a hand in the door, then a bare cupboard
            c.life.scenarios.interrupt(n); g.ai.brain().seating.stand(n); t.frames(180); c.trade.stock(n, 2); had = c.trade.larder(n); n.hunger = .7f; n.routine.eatingUntil = -1; n.routine.mealAt = dark.econ.Trade.HOME; n.routine.mealAsk = g.time + 60; n.nextThink = 0;
            for (i = 0; i < 1800 && !(n.using(g.time) > .3f && Math.hypot(n.useX - fridge.x, n.useZ - fridge.z) < .7); i++) t.frames(1); boolean reached = i < 1800; n.letGo(g.time); n.routine.mealAt = null; n.routine.mealAsk = 0; n.hunger = 0; t.frames(90);
            t.need("called away with a hand in the door: nothing gone (" + had + " to " + c.trade.larder(n) + ")", reached && c.trade.larder(n) == had);
            c.trade.stock(n, -had); n.hunger = .9f; n.routine.mealAt = null; n.routine.mealAsk = 0; n.nextThink = 0; float low = n.hunger; boolean opened = false;
            for (i = 0; i < 900; i++) { t.frames(1); opened |= n.using(g.time) > 0 && Math.hypot(n.useX - fridge.x, n.useZ - fridge.z) < .7; low = Math.min(low, n.hunger); } System.out.printf(java.util.Locale.ROOT, "    (homes) nothing in: %s, %s, hunger %.2f%n", n.routine.doing, n.routine.mealAt, n.hunger);
            t.need("nothing in: he leaves the fridge alone and he's still hungry", !opened && low > .8f && c.trade.larder(n) == 0);
            // bedtime with the telly on
            n.hunger = 0; n.routine.eatingUntil = -1; n.routine.mealAt = null; g.teleport(n, chair.x + chair.front()[0], chair.floor, chair.z + chair.front()[1]); c.smart.telly(tv, true); CityChecksEvents.hour(23.5); n.fatigue = .9f; n.nextThink = 0; boolean off = false; was = "";
            for (i = 0; i < 1500 && tv.state == 1; i++) { t.frames(1); if (n.using(g.time) > .5f && Math.hypot(n.useX - tv.x, n.useZ - tv.z) < .9) off = true; String now = n.goal + ", " + n.lastOutcome; if (!now.equals(was)) System.out.printf("      (homes) bedtime %.1f s %s: %s%n", i / 60.0, n.name, now); was = now; }
            t.need("off to bed: she turns it off, by hand " + off, tv.state == 0 && off);
        } finally { t.cut(); g.reviewCam = null; g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    /** From the front door, how much of the floor you can get to: {cells, cut off, the door's in it}. */
    private static int[] walkable(DevCity.Place p) {
        var d = p.doors.get(0).cells()[0]; var seen = new java.util.HashSet<Long>(); var next = new java.util.ArrayDeque<int[]>(); float[] in = p.point("inside"); next.add(new int[]{(int) Math.floor(in[0]), (int) Math.floor(in[2])}); int floor = 0, cut = 0;
        while (!next.isEmpty()) { int[] q = next.poll(); if (q[0] < p.x0 || q[0] > p.x1 || q[1] < p.z0 || q[1] > p.z1 || !seen.add((long) q[0] << 32 | q[1]) || !g.vox.navigation.validPoint(q[0] + .5f, DevCity.FLOOR, q[1] + .5f, x -> true)) continue; for (int[] w : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) next.add(new int[]{q[0] + w[0], q[1] + w[1]}); }
        for (int x = p.x0; x <= p.x1; x++) for (int z = p.z0; z <= p.z1; z++) if (g.vox.navigation.validPoint(x + .5f, DevCity.FLOOR, z + .5f, q -> true) && p.inside(x + .5, z + .5)) { floor++; if (!seen.contains((long) x << 32 | z)) cut++; }
        return new int[]{floor, cut, seen.contains((long) d[0] << 32 | d[1]) ? 1 : 0};
    }
    /** Every house: what's in it, and can you still get to all of it. */
    static void homesRoom() {
        t.section("Smart objects: which houses have room"); ready(); var L = java.util.Locale.ROOT; var out = new java.util.ArrayList<String>(); int whole = 0, fits = 0, little = 0, big = 0, shut = 0, hobs = 0;
        for (var p : DevCity.PLACES) {
            if (p.use != DevCity.Use.HOME || !p.has("inside")) continue;
            var no = new java.util.ArrayList<String>(); boolean small = !CityFixtures.FURNITURE.containsKey(p.id + "/Table"); if (small) little++; else big++;
            for (String k : small ? new String[]{"Stove", "Fridge", "Dresser"} : new String[]{"Tv", "Armchair", "Fridge", "Stove", "Dresser", "Floor lamp", "Chair"}) if (!CityFixtures.FURNITURE.containsKey(p.id + "/" + k)) no.add("no " + k.toLowerCase());
            int[] b = walkable(p); if (b[1] > 0) { no.add(b[1] + " cells of floor cut off"); shut++; } if (b[2] < 1) { no.add("front door blocked"); shut++; }
            for (String k : new String[]{"bed", "bed2", "bed3", "bed4", "inside"}) if (p.has(k)) { float[] q = p.point(k); if (!g.vox.navigation.validPoint(q[0], DevCity.FLOOR, q[2], x -> false)) { no.add("nowhere to stand at the " + k); shut++; } }
            if (no.isEmpty()) { if (small) fits++; else whole++; } else out.add(p.id + ": " + String.join(", ", no));
            if (CityFixtures.FURNITURE.containsKey(p.id + "/Stove")) hobs++;
        }
        out.forEach(l -> System.out.println("    (room) " + l)); System.out.println("    (room) big ones: " + whole + " of " + big + " have all seven. Town houses: " + fits + " of " + little + " have all three. Somewhere to cook in " + hobs + " of " + (big + little));
        t.need("nobody's walled in", shut == 0); t.need("every big house has the lot", whole == big); t.need("nearly every town house can cook", hobs - whole >= little * .9);
    }
    private static boolean boxed(Furniture f, float x, float z) { return x > f.x0 && x < f.x1 + 1 && z > f.z0 && z < f.z1 + 1; }

    // ------------------------------------------------------------------ one object at a time, everything it's supposed to do
    private static void bust(Furniture f) { for (int i = 0; i < 80 && f.exists() && !g.wreckage.damaged(f); i++) g.wreckage.strike(f, i % 6, f.x, f.floor + .5f, f.z, 60, 0, -.2f, 1, ItemDef.DamageType.BLUNT, null); t.need(f.label() + " is broken", !f.exists() || g.wreckage.damaged(f)); }
    private static boolean saveLoad(String name) { var file = java.nio.file.Path.of("build", name + ".json"); return new rpg.SaveSystem(g).save(file) && new rpg.SaveSystem(g).load(file); }
    /** Where he is and what he thinks he's doing, for when that isn't what he was asked. */
    private static void how(Npc n, String what) { System.out.printf(java.util.Locale.ROOT, "    (contract) %s %s: at %.1f, %.2f, %.1f, goal %s, duty %s, \"%s\", doing %s, beat %s, seat %d sat %b (wants %d), fears %d, busy %b, held %d, asleep %b, loaded %b%n", n.name, what, n.x, n.y, n.z, n.goal, n.duty == null ? "none" : n.duty.why, n.lastOutcome, n.routine == null ? "-" : n.routine.doing, n.routine == null ? "-" : n.routine.beat, n.seatFurniture, n.settled(), n.routine == null ? 0 : n.routine.beatSeat, n.fearOf, n.cs.busy(), n.restraint, n.asleep(), n.loaded); }
    /** On foot, on an errand. {how long it took or -1, the longest he moved in one frame} */
    private static double[] trip(Npc n, float x, float z, int most) {
        n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, x, z, Float.NaN, false, g.time + most + 5, "an errand"); n.duty.within = .7f; n.nextThink = 0; double t0 = g.time, far = 0;
        for (int i = 0; i < most * 60; i++) { float ox = n.x, oz = n.z; t.frames(1); far = Math.max(far, Math.hypot(n.x - ox, n.z - oz)); if (Math.hypot(n.x - x, n.z - z) < 1.2) return new double[]{g.time - t0, far}; }
        how(n, String.format(java.util.Locale.ROOT, "didn't get to %.1f, %.1f in %d s", x, z, most)); return new double[]{-1, far};
    }
    static void contractDoor() {
        t.section("Contract: door (SO-24)"); ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1");
        Door d = null; Npc n = null; DevCity.Place p = null;
        for (var q : DevCity.PLACES) { if (d != null || q.use != DevCity.Use.HOME || q.doors.size() != 1 || !q.has("inside")) continue; var e = CityFixtures.DOORS.get(q.id + "/Front door"); if (e != null && !e.removed && g.actor(e.owner) instanceof Npc o && o.alive && o.restraint == 0 && !o.asleep()) { d = e; n = o; p = q; } }
        t.need("a house with one door and somebody with the key", d != null); if (d == null) return;
        float[] in = p.point("inside"), step = d.front(2 * d.x - in[0], 2 * d.z - in[2]); float ox = d.x + (step[0] - d.x) * 3, oz = d.z + (step[1] - d.z) * 3, fl = d.floor; boolean was = d.locked; Npc odd = null;
        try {
            if (!n.loaded) g.ai.reload(n); c.life.scenarios.interrupt(n); g.ai.brain().seating.stand(n); n.fearOf = 0; g.teleport(n, ox, fl, oz + .1f);
            if (d.open) d.setOpen(g, false, null, 0); t.at(step[0], fl, step[1], 0); t.frames(60); d.setLocked(g, false);
            // him
            t.need("him: opens it", d.perform(g, g.player, "open", g.state.newRequestId()).committed() && d.open); t.frames(90);
            g.teleport(n, d.x, fl, d.z); t.need("won't shut on somebody stood in it", !d.perform(g, g.player, "close", g.state.newRequestId()).committed() && d.open);
            g.teleport(n, ox, fl, oz); t.frames(10); boolean shut = d.perform(g, g.player, "close", g.state.newRequestId()).committed(); t.frames(120); t.need("and shut again", shut && !d.open);
            d.setLocked(g, true); Option o = d.options(g, g.player).stream().filter(q -> q.id().equals("open")).findFirst().orElse(null);
            t.need("locked, not his: says so (" + (o == null ? "nothing" : o.reason()) + ") and stays shut", o != null && !o.enabled() && o.reason() != null && !d.perform(g, g.player, "open", g.state.newRequestId()).committed() && !d.open);
            // Chris: Simon, this is the noise you hear before your lot give up and use the window
            t.at(step[0], fl, step[1], (float) Math.atan2(step[0] - d.x, step[1] - d.z)); t.frames(60); g.ui.console.core.set("ai_ignore_player", "0"); int tried = d.rattles; CityChecksReel.film("door-locked", AstrattoCam.Size.MEDIUM, AstrattoCam.Angle.ANY, List.of(g.player), List.of()); d.perform(g, g.player, "open", g.state.newRequestId()); boolean hand = g.player.reachKind == rpg.actor.Actor.Reach.HANDLE && g.time - g.player.grabAt < .1; t.frames(70); t.cut(); g.ui.console.core.set("ai_ignore_player", "1");
            t.need("his hand goes to the handle and it rattles, once (" + (d.rattles - tried) + ", " + hand + ")", d.rattles == tried + 1 && hand && !d.open && d.locked);
            // whoever lives there
            t.at(ox + 5, fl, oz + 5, 0); double[] r = trip(n, in[0], in[2], 20); t.need(String.format(java.util.Locale.ROOT, "%s has the key: in after %.1f s, never more than %.2f m in a frame", n.name, r[0], r[1]), r[0] >= 0 && r[1] < .4);
            t.frames(480); t.need("shut and locked behind them", !d.open && d.locked);
            // called back out with the door already open
            g.teleport(n, ox, fl, oz); n.duty = null; t.frames(30); n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, in[0], in[2], Float.NaN, false, g.time + 25, "an errand"); n.duty.within = .7f; n.nextThink = 0; int i = 0; for (; i < 1200 && !d.open; i++) t.frames(1); boolean got = d.open;
            r = trip(n, ox, oz, 10); t.frames(480); t.need("called away with it open: goes, and it's locked again (" + got + ")", got && r[0] >= 0 && !d.open && d.locked);
            // somebody who doesn't live there
            odd = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, ox, oz, 0); g.teleport(n, ox + 6, fl, oz + 6); n.duty = null; r = trip(odd, in[0], in[2], 20);
            t.need(String.format(java.util.Locale.ROOT, "no key: never gets in, door never moves (%s, %.1f m from it, biggest step %.2f)", odd.lastOutcome, Math.hypot(odd.x - d.x, odd.z - d.z), r[1]), r[0] < 0 && !d.open && d.locked && d.side(odd.x, odd.z) == d.side(ox, oz) && r[1] < .4);
            r = trip(odd, ox + 4, oz, 12); t.need("and still walks off afterwards", r[0] >= 0); g.ai.discard(odd); odd = null;
            // him in the doorway
            d.setLocked(g, false); d.setOpen(g, true, null, 0); t.frames(60); t.at(d.x, fl, d.z, 0); g.teleport(n, ox, fl, oz); r = trip(n, in[0], in[2], 5); double gap = Math.hypot(n.x - g.player.x, n.z - g.player.z);
            t.need(String.format(java.util.Locale.ROOT, "him stood in it: they wait, not through him (%.2f m apart, biggest step %.2f, %s)", gap, r[1], n.lastOutcome), r[0] < 0 && gap > .4 && r[1] < .4 && d.side(n.x, n.z) == d.side(ox, oz)); how(n, String.format(java.util.Locale.ROOT, "with him in the door at %.1f, %.1f, from %.1f, %.1f to %.1f, %.1f, took %.1f", g.player.x, g.player.z, ox, oz, in[0], in[2], r[0]));
            t.at(ox + 5, fl, oz + 5, 0); r = trip(n, in[0], in[2], 20); t.need("he moves, in they go", r[0] >= 0 && r[1] < .4);
            // kept
            n.duty = null; if (d.open) d.setOpen(g, false, null, 0); t.frames(120); d.setLocked(g, true); long id = d.id; boolean ok = saveLoad("contract-door"); d = (Door) g.objects.get(id); t.need("saved locked: still locked", ok && d.locked && !d.open);
            n = (Npc) g.actor(n.id); d.setLocked(g, false); d.setOpen(g, true, null, 0); t.frames(60); ok = saveLoad("contract-door"); d = (Door) g.objects.get(id); t.need("saved open: still open", ok && d.open && !d.locked); n = (Npc) g.actor(n.id);
            // kicked in
            d.setOpen(g, false, null, 0); t.frames(120); d.setLocked(g, true); d.burst(g, null, g.state.newRequestId()); t.frames(60); t.need("kicked in: open, lock's gone", d.open && !d.locked);
            if (!n.loaded) g.ai.reload(n); g.teleport(n, ox, fl, oz); r = trip(n, in[0], in[2], 20); t.need("and they can walk in past it", r[0] >= 0 && r[1] < .4);
        } finally { if (odd != null) g.ai.discard(odd); if (n != null) n.duty = null; if (d.open) d.setOpen(g, false, null, 0); d.setLocked(g, was); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    /** Chris: a night's sleep, with everything that ruins one. */
    static void contractBed() {
        t.section("Contract: bed (SO-28)"); ready(); c.enforcement.devWanted(0); Npc who = null; Furniture bed = null;
        for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null && n.routine.visitor == null && n.duty == null && !n.combatant() && Float.isFinite(n.homeY) && g.objects.homeBed(n) != null) { who = n; bed = g.objects.homeBed(n); break; }
        t.need("somebody with a bed", who != null); if (who == null) return; long id = bed.id, him = who.id; float far = 0;
        try {
            CityChecksEvents.hour(2); t.at(bed.x, bed.floor, bed.z, 0); if (!who.loaded) g.ai.reload(who); float[] in = null;
            for (int i = 0; i < 48 && in == null; i++) { double a = i * Math.PI / 8, r = 2.4 - i / 16 * .5; float x = bed.x + (float) (Math.cos(a) * r), z = bed.z + (float) (Math.sin(a) * r); if (g.vox.navigation.validPoint(x, bed.floor, z, d -> false) && g.vox.clear(x, bed.floor + 1.2f, z, bed.x, bed.floor + 1.2f, bed.z)) in = new float[]{x, z}; }
            t.need("room beside it", in != null); if (in == null) return;
            // in, and nothing skipped on the way
            g.ui.console.core.set("ai_ignore_player", "1"); t.at(in[0], bed.floor, in[1], 0); g.teleport(who, in[0], bed.floor, in[1]); who.fatigue = .8f; who.hunger = 0; who.goal = rpg.ai.Brain.Goal.SLEEP; who.nextThink = 0;
            // Chris: camera on when he's at the bed. Last time it filmed where he'd been and gave an empty room 8.7
            for (int i = 0; i < 600 && who.bedK <= 0; i++) t.frames(1); t.need("a camera on it", CityChecksReel.film("bed-in", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.ANY, java.util.List.of(who), java.util.List.of()));
            float was = who.bedK; int n = 0; for (; n < 900 && !dark.smart.Beds.flat(who); n++) { t.frames(1); far = Math.max(far, who.bedK - was); was = who.bedK; }
            t.need("in bed (" + n + " frames, " + who.goal + ", " + who.lastOutcome + ")", dark.smart.Beds.flat(who) && who.abed == bed); t.need("no jump on the way in (" + far + ")", far < .1f); if (!dark.smart.Beds.flat(who)) return;
            float tired = who.fatigue; t.frames(120); t.need("getting some rest", who.fatigue < tired);
            var sleep = prompt(bed, "sleep"); t.need("not for the player", sleep == null || !sleep.enabled());
            // woken
            g.ui.console.core.set("ai_ignore_player", "0"); t.reel.mark("noise"); g.ai.stealth.hear(g.player, g.player.x, g.player.y, g.player.z, 25, 1); was = who.bedK; far = 0; boolean rising = false;
            for (n = 0; n < 900 && who.abed != null; n++) { t.frames(1); far = Math.max(far, was - who.bedK); was = who.bedK; rising |= who.bedK > 0 && who.bedK < .9f; }
            t.need("woken by a noise (" + n + " frames, " + who.goal + ", " + who.lastOutcome + ")", who.abed == null && rising); t.need("no jump on the way out (" + far + ")", far < .12f); t.frames(60); t.cut();
            // two for one
            Npc two = null; for (Npc o : g.npcs) if (o != who && o.alive && !o.dummy && o.routine != null && o.duty == null && !o.combatant()) { two = o; break; } g.ui.console.core.set("ai_ignore_player", "1"); int room = dark.smart.Beds.room(bed);
            if (two != null) {
                if (!two.loaded) g.ai.reload(two); float hx = two.homeX, hy = two.homeY, hz = two.homeZ; two.homeX = who.homeX; two.homeY = who.homeY; two.homeZ = who.homeZ; String lives = two.routine.home; two.routine.home = who.routine.home; two.fatigue = .8f;   // Chris: moved in properly this time. He had the bed and somebody else's address
                settleIn(who, in, bed); settleIn(two, in, bed, who); int both = (who.abed == bed ? 1 : 0) + (two.abed == bed ? 1 : 0); t.need("two for one bed: " + both + " in it, room for " + room + ", the other: " + two.lastOutcome, both == Math.min(2, room) && (room > 1 || two.noBed && !two.asleep()));
                two.routine.home = lives; two.homeX = hx; two.homeY = hy; two.homeZ = hz; two.goal = rpg.ai.Brain.Goal.IDLE; two.nextThink = 0; for (int i = 0; i < 300 && two.abed != null; i++) t.frames(1); if (two.abed != null) how(two, "still in it"); t.need("and the other one's let go of it", two.abed == null);
            }
            // kept, broken, mended
            if (!dark.smart.Beds.flat(who)) settleIn(who, in, bed); boolean ok = saveLoad("contract-bed"); bed = (Furniture) g.objects.get(id); who = (Npc) g.actor(him); g.ui.console.core.set("ai_ignore_player", "1"); t.frames(60);
            t.need("saved in bed: still in it (" + who.goal + ")", ok && who.abed == bed && dark.smart.Beds.flat(who)); if (who.abed != bed) settleIn(who, in, bed);
            bust(bed); for (int i = 0; i < 240; i++) { who.goal = rpg.ai.Brain.Goal.SLEEP; who.nextThink = g.time + 5; t.frames(1); } t.need("broken under them: out of it, and not asleep stood up", who.abed == null && !who.asleep());
            g.wreckage.restore(bed); who.nextThink = 0; settleIn(who, in, bed); t.need("mended: back to bed", who.abed == bed);
            who.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, in[0], in[1], Float.NaN, false, g.time + 12, "called away"); who.nextThink = 0; t.frames(240); t.need("called away: up", who.abed == null); who.duty = null; g.teleport(who, in[0] + 40, bed.floor, in[1]);
            // the player, the same way
            g.ui.console.core.set("ai_ignore_player", "0"); g.player.look.bare = 0; c.smart.instant = false; t.at(in[0], bed.floor, in[1], 0); double m = g.state.minutes;
            c.smart.sleep(bed, 180); for (int i = 0; i < 400 && g.player.bedK <= 0; i++) t.frames(1); t.need("a camera on him", CityChecksReel.film("bed-player", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.ANY, java.util.List.of(g.player), java.util.List.of()));
            was = g.player.bedK; far = 0; boolean lay = false; for (n = 0; n < 400 && !dark.smart.Beds.flat(g.player); n++) { t.frames(1); far = Math.max(far, Math.abs(g.player.bedK - was)); was = g.player.bedK; } lay = dark.smart.Beds.flat(g.player); t.cut();   // the screen goes black for the night, that's not a film
            for (n = 0; n < 1200 && (n < 5 || g.player.abed != null); n++) { t.frames(1); far = Math.max(far, Math.abs(g.player.bedK - was)); was = g.player.bedK; lay |= dark.smart.Beds.flat(g.player); }
            t.need("him: in, three hours, out (" + Math.round(g.state.minutes - m) + " min, " + n + " frames)", lay && g.player.abed == null && g.state.minutes - m >= 180 && g.state.minutes - m < 200); t.need("no jump for him either (" + far + ")", far < .1f); t.frames(40);
        } finally { t.cut(); c.smart.instant = true; g.ui.console.core.set("ai_ignore_player", "0"); g.reviewCam = null; }
    }
    private static void settleIn(Npc n, float[] by, Furniture bed, Npc... already) {
        g.teleport(n, by[0], bed.floor, by[1]); n.noBed = false; t.frames(1);
        for (int i = 0; i < 600 && !dark.smart.Beds.flat(n) && !n.noBed; i++) { n.goal = rpg.ai.Brain.Goal.SLEEP; n.nextThink = g.time + 2; for (Npc o : already) { o.goal = rpg.ai.Brain.Goal.SLEEP; o.nextThink = g.time + 2; } t.frames(1); }
    }
    /** Chris: nothing's ever kept from the player. On the way there loses, really on it doesn't, and the prompt's back once they're off. */
    static void playerFirst() {
        t.section("The player goes first (order of 28 December)"); ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); c.smart.instant = false;
        try { for (var k : new Furniture.Kind[]{Furniture.Kind.CHAIR, Furniture.Kind.BENCH, Furniture.Kind.SOFA, Furniture.Kind.STOOL}) firstSeat(k); firstFixture(); firstBed(); firstLine(); firstCooker(); firstServed("store"); firstServed("restaurant"); }
        finally { c.smart.sitting.let(); g.ui.closeAll(); c.smart.instant = true; g.ui.console.core.set("ai_ignore_player", "0"); }
    }
    private static void firstSeat(Furniture.Kind kind) {
        var sit = c.smart.sitting; var s = g.ai.brain().seating; var used = new java.util.HashSet<Npc>(); Furniture f = null; float[] by = null; sit.let();
        for (var o : g.objects.furniture) if (f == null && o.kind == kind && o.exists() && o.floor == DevCity.FLOOR && o.holders().isEmpty() && !g.wreckage.damaged(o) && (by = s.beside(o)) != null) f = o;
        if (f == null) { System.out.println("    (first) no " + kind + " to try"); return; } String what = kind.title; int room = f.places();
        t.at(by[0], f.floor, by[1], 0); t.frames(20); var row = new java.util.ArrayList<Npc>(); for (int k = 0; k < room; k++) { Npc n = guest(used, f, 1.2f + k * .5f); if (n != null) { row.add(n); dine(n, f); f.take(g, n.id); } }
        t.need(what + ": " + row.size() + " on the way, the prompt's there", !row.isEmpty() && prompt(f, "sit") != null && prompt(f, "sit").enabled()); boolean got = use(f, "sit") && seatIn(500) && sit.on() == f; t.need(what + ": and it's his", got);
        for (Npc n : row) dine(n, f); t.frames(240); int on = 0; float close = 9; for (Npc n : row) { if (n.seated && n.seatDown && n.seatFurniture == f.id) on++; close = Math.min(close, n.distTo(g.player)); }
        t.need(what + ": nobody sat in his lap (" + on + " beside him, nearest " + close + " m)", on < room && sit.on() == f && (room > 1 || close > .5f)); sit.stand(); upIn(400); for (Npc n : row) { n.routine.eatingUntil = -1; n.routine.beatSeat = 0; s.stand(n); } t.frames(240);
        // really on it
        aside(by[0], f.floor, by[1], 5); row.clear(); for (int k = 0; k < room; k++) { Npc n = guest(used, f, k * .7f); if (n != null) row.add(n); } final Furniture it = f;
        for (int i = 0; i < 1200 && !row.stream().allMatch(n -> n.seated && n.seatDown && n.seatFurniture == it.id); i++) { for (Npc n : row) dine(n, f); t.frames(1); } int full = 0; for (Npc n : row) if (n.seated && n.seatDown) full++; else { how(n, "isn't on the " + what + ", place " + f.spot(g, n.id) + ", holders " + f.holders()); why(n, f); }
        t.at(by[0], f.floor, by[1], 0); for (Npc n : row) dine(n, f); t.frames(1); t.need(what + ": " + full + " of " + room + " sat on it, no prompt", full == room && prompt(f, "sit") == null && !use(f, "sit"));
        Npc one = row.getFirst(); one.routine.eatingUntil = -1; one.routine.beatSeat = 0; s.stand(one); int back = 0; for (; back < 200 && prompt(f, "sit") == null; back++) { for (Npc n : row) if (n != one) dine(n, f); t.frames(1); } t.need(what + ": the prompt's back once they're up (" + back + " frames)", back > 0 && back < 120);
        // gone the hard way
        for (int i = 0; i < 900 && !(one.seated && one.seatDown); i++) { for (Npc n : row) dine(n, f); t.frames(1); } boolean again = prompt(f, "sit") == null; g.combat.environmentalDamage(one, (int) Math.ceil(one.hp) + 1, "a check"); t.frames(3); t.need(what + ": dead, and it's free", again && prompt(f, "sit") != null);
        for (Npc n : row) if (n.alive) { n.routine.eatingUntil = -1; n.routine.beatSeat = 0; s.stand(n); } t.frames(60);
    }
    private static void firstFixture() {
        var life = c.life.scenarios; var used = new java.util.HashSet<Npc>();
        for (var kind : new Furniture.Kind[]{Furniture.Kind.VENDING, Furniture.Kind.NEWS_BOX, Furniture.Kind.NOTICE_BOARD}) {
            Furniture f = null; DevCity.Place in = null; for (var o : g.objects.furniture) if (f == null && o.kind == kind && o.exists() && !g.wreckage.damaged(o)) for (var p : DevCity.PLACES) if (f == null && p.inside(o.x, o.z)) { f = o; in = p; }
            if (f == null) { System.out.println("    (first) no " + kind + " to try"); continue; } String id = f.service != null ? "smart" : "fixture_break", what = kind.title; stand(f, .6f); t.frames(10);
            Npc a = rival(used, f, in, 2.6f, .9f); if (a == null || !sent(a, in, f)) { System.out.println("    (first) nobody to send to the " + what); continue; }
            t.need(what + ": somebody's coming, the prompt's there", life.user(f, false) == a && prompt(f, id) != null && prompt(f, id).enabled()); t.need(what + ": and it's his", use(f, id)); t.frames(30); t.need(what + ": they haven't got it", life.user(f, true) == null); g.ui.closeAll(); life.interrupt(a);
            stand(f, 2.2f); t.frames(420); a = rival(used, f, in, 1.2f, 0); if (a == null || !sent(a, in, f) || !arrive(a, f)) { System.out.println("    (first) nobody got to the " + what); continue; }
            t.need(what + ": hands on it, no prompt", prompt(f, id) == null); life.interrupt(a); a.routine.beatUntil = g.time + 60; t.frames(2); t.need(what + ": let go of, prompt's back", prompt(f, id) != null);
        }
    }
    private static void firstBed() {
        Npc n = null; Furniture bed = null; for (Npc o : g.npcs) { Furniture f = o.alive && o.loaded && !o.dummy ? g.objects.homeBed(o) : null; if (f != null && f.exists() && dark.smart.Beds.room(f) == 1 && g.ai.brain().seating.beside(f) != null) { n = o; bed = f; break; } }
        if (n == null) { System.out.println("    (first) no single bed to try"); return; } float[] by = g.ai.brain().seating.beside(bed); t.at(by[0], bed.floor, by[1], 0);
        t.need("bed: theirs, but nobody's in it, prompt's there", prompt(bed, "sleep") != null); settleIn(n, by, bed); t.need("bed: somebody in it, no prompt", dark.smart.Beds.flat(n) && prompt(bed, "sleep") == null && !use(bed, "sleep"));
        n.goal = rpg.ai.Brain.Goal.CITY; n.nextThink = g.time + 10; int back = 0; for (; back < 400 && prompt(bed, "sleep") == null; back++) t.frames(1); t.need("bed: up, prompt's back (" + back + " frames)", back > 0 && back < 400);
    }
    private static void firstLine() {
        var q = c.smart.counters; Furniture f = null; for (var e : dark.world.CityFixtures.FURNITURE.entrySet()) if (f == null && e.getKey().endsWith("/ATM") && !q.shut(e.getValue())) f = e.getValue(); if (!t.need("a cash machine", f != null)) return;
        var used = new java.util.HashSet<Npc>(); Npc a = null, b = null; for (Npc n : g.npcs) if (n.alive && n.loaded && !n.dummy && !n.watch() && n.routine != null && n.duty == null) { if (a == null) a = n; else if (b == null) b = n; }
        q.wait(a, f); q.wait(b, f); stand(f, .5f); t.need("two in line, nobody at it: prompt's there", q.place(f, a) == 0 && prompt(f, "svc") != null); boolean in = use(f, "svc"); t.need("and he's ahead of both (" + q.place(f, g.player) + ", " + q.place(f, a) + ", " + q.place(f, b) + ")", in && q.place(f, g.player) == 0 && q.place(f, a) == 1);
        q.leave(f, g.player); g.ui.closeAll(); t.frames(5); float[] s = q.lineSpot(f, 0); aside(s[0], f.floor, s[2], 2); g.teleport(a, s[0], f.floor, s[2]); final Npc one = a; int n = 0; for (; n < 60 && prompt(f, "svc") != null; n++) { q.wait(one, f); g.teleport(one, s[0], f.floor, s[2]); t.frames(1); }
        t.need("one of them's at the keys: no prompt (" + n + " frames)", prompt(f, "svc") == null); q.leave(f, a); q.leave(f, b); t.need("gone: it's back", prompt(f, "svc") != null);
    }
    /** On his own feet, stick forward. False: never got there. */
    private static boolean strollTo(float x, float z, int most, Runnable each) {
        var in = g.controller.in; try { String no = null; for (int i = 0; i < 120 && (no = CityChecks.inTheWay(g.player.x, g.player.z, x, z, .25f, List.of())) != null; i++) { each.run(); t.frames(1); } if (!t.need("the way's clear before he sets off (" + no + ")", no == null)) return false;
            for (int i = 0; i < most; i++) { for (Npc o : g.npcs) if (o.loaded && o.alive && Math.abs(o.y - g.player.y) < 1 && o.distTo(g.player) < .5) { t.need("he doesn't walk into anybody (" + o.name + ", " + o.distTo(g.player) + " m)", false); return false; } if (Math.hypot(g.player.x - x, g.player.z - z) < .3) return true; g.controller.snapTo((float) Math.atan2(g.player.x - x, g.player.z - z)); in.forward = 1; each.run(); t.frames(1); } return false; } finally { in.forward = 0; }
    }
    /** Every "you can't" on the screen. A sandwich receipt isn't one, Hoodie. I know. */
    private static java.util.List<String> refused() { var l = new java.util.ArrayList<String>(); for (var n : c.notices.showing()) if (n.kind() == dark.ui.Notices.Kind.NO) l.add(n.text()); return l; }
    /** Chris: what has to be true before there's anything to test. If it isn't, that's no pass and no fail, it says so and stops. */
    private static boolean setup(String what, boolean ok) { System.out.println((ok ? "    (setup) " : "    (setup failed) ") + what); return ok; }
    /** Where he sets off from. Shoulders' width with nothing and nobody in it, and as far from the other one as the room lets him. */
    private static float[] from(float x, float z, float[] away) {
        float[] best = null; double most = -1; for (float d = 2.6f; d >= 1.3f && best == null; d -= .4f) for (int k = 0; k < 24; k++) { double a = k * Math.PI / 12; float ax = x + (float) Math.cos(a) * d, az = z + (float) Math.sin(a) * d; double q = Math.hypot(ax - away[0], az - away[1]); if (q > most && CityChecks.open(ax, az, x, z, .25f, List.of())) { most = q; best = new float[]{ax, az}; } }
        setup("somewhere to walk up from", best != null); return best;
    }
    /** Out of the way, on a spot that's really free. A typed four metres put him wherever four metres happened to be. */
    private static void aside(float x, float y, float z, float far) {
        for (float d = far; d < far + 6; d += .5f) for (int k = 0; k < 16; k++) { double a = (k + 2) * Math.PI / 8; float ax = x + (float) Math.cos(a) * d, az = z + (float) Math.sin(a) * d; if (Math.abs(rpg.world.Ground.at(ax, az) - y) < .3 && CityChecks.open(ax, az, ax + .1f, az, .35f, List.of())) { t.at(ax, y, az, 0); return; } }
        t.need("somewhere out of the way to stand", false);
    }
    /** Chris: Hoodie, this is the one you asked to see. Somebody's on their way to it, he walks up and uses it. Stove, till, bar. */
    static void playerWalks() {
        t.section("Walks up and uses it, somebody else was headed there"); ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); c.smart.instant = false; g.player.look.bare = 0; c.loadout.holsterHand(); var used = new java.util.HashSet<Npc>(); var cash = c.money.payWith; c.money.payWith = Money.Route.POCKET; if (c.money.pocketOf(c.me) < 100) fixture(Money.pocket(c.me), 100);
        Furniture hob = inside("unit_a", rpg.render.InteriorModel.RANGE), till = c.services.tillOf("store"), bar = at("restaurant/Bar"); var q = c.smart.counters; var u = c.leases.units.get("unit_a"); long tenant = u.tenant; var raw = Items.find("raw_trout");
        try {
            Npc n;
            // the till
            CityChecks.atWork("manager"); CityChecks.atWork("employee"); for (int i = 0; i < 1500 && (q.shut(till) || q.front(till) != null); i++) t.frames(1); var s = c.stores.get("store"); var l = s.line("sandwich"); l.qty = 6; var st = c.smart.shelves.spot(g.player, rack(), l);
            if (t.need("till: open, with sandwiches (" + q.why(till) + ")", !q.shut(till) && st != null)) {
                t.at(st[0], st[1], st[2], (float) Math.atan2(st[0] - rack().x, 0)); t.frames(10); use(rack(), "take"); t.frames(90); n = shopper(used); if (t.need("till: another customer", n != null)) {
                    if (c.smart.shelves.basket(n, "store") == 0) c.smart.shelves.take(n, "store", l); float[] s0 = q.lineSpot(till, 0), s3 = q.lineSpot(till, 3), s2 = q.lineSpot(till, 2); g.teleport(n, s3[0], s3[1], s3[2]); float[] go = from(s0[0], s0[2], new float[]{s2[0], s2[2]}); if (go == null) return; t.at(go[0], s0[1], go[1], 0); long had = c.money.pocketOf(c.me); final Npc k = n;
                    CityChecksReel.film("walk-till", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, java.util.List.of(g.player), java.util.List.of(n)); for (int i = 0; i < 300 && q.place(till, n) < 0; i++) { k.hunger = k.fatigue = 0; t.frames(1); } int theirs = q.place(till, n); if (!setup("till: " + n.name + " first in line, nobody else served", theirs == 0 && !q.busy(till))) return; boolean busy = q.busy(till), got = strollTo(s0[0], s0[2], 400, () -> {}), in = use(till, "pay"); int his = q.place(till, g.player); t.reel.mark("he takes it"); var said = refused();
                    int f = 0; for (; f < 1500 && q.place(till, g.player) >= 0; f++) { k.hunger = k.fatigue = 0; t.frames(1); } System.out.printf("    (walks) till: %s was %d in line, being served %b, him %d, done after %d frames, notices %s, %s%n", n.name, theirs, busy, his, f, said, q.line(till));
                    t.need("till: they were in line, he went first and paid", theirs == 0 && got && in && his == (busy ? 1 : 0) && c.money.pocketOf(c.me) < had); t.need("till: nobody told him anything", said.isEmpty()); for (int i = 0; i < 240; i++) { k.hunger = k.fatigue = 0; t.frames(1); } t.cut();
                }
            }
            // the bar
            for (int i = 0; i < 1500 && (q.shut(bar) || q.front(bar) != null); i++) t.frames(1); var p = DevCity.place("restaurant"); n = null; for (int i = 0; i < 6 && (n == null || c.staffOf(c.stores.get("restaurant")).contains(n.id)); i++) n = guest(used, bar, 0);
            if (t.need("bar: open, and a guest (" + q.why(bar) + ")", !q.shut(bar) && n != null)) {
                float[] s0 = q.lineSpot(bar, 0), s3 = q.lineSpot(bar, 3), s2 = q.lineSpot(bar, 2); g.teleport(n, s3[0], s3[1], s3[2]); n.hunger = .2f; n.routine.lastDrink = -1e9; n.routine.eatingUntil = -1; n.routine.visitor = "LOCAL"; n.routine.postPlace = p.id; n.routine.postX = s3[0]; n.routine.postY = s3[1]; n.routine.postZ = s3[2]; float[] go = from(s0[0], s0[2], new float[]{s2[0], s2[2]}); if (go == null) return; t.at(go[0], s0[1], go[1], 0);
                CityChecksReel.film("walk-bar", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, java.util.List.of(g.player), java.util.List.of(n)); boolean off = sent(n, p, bar); for (int i = 0; i < 300 && q.place(bar, n) < 0; i++) t.frames(1); int theirs = q.place(bar, n); if (!setup("bar: " + n.name + " first in line, nobody else served", theirs == 0 && !q.busy(bar))) return; boolean busy = q.busy(bar), got = strollTo(s0[0], s0[2], 400, () -> {}), in = use(bar, "queue"); int his = q.place(bar, g.player); t.reel.mark("he takes it"); var said = refused();
                int f = 0; for (; f < 1500 && g.ui.screen == null; f++) t.frames(1); boolean menu = g.ui.screen != null; t.frames(60); g.ui.closeAll(); System.out.printf("    (walks) bar: %s sent %b, was %d in line, being served %b, him %d, menu after %d frames, notices %s, %s%n", n.name, off, theirs, busy, his, f, said, q.line(bar));
                t.need("bar: they were in line, he got the menu first", theirs == 0 && got && in && his == (busy ? 1 : 0) && menu); t.need("bar: nobody told him anything", said.isEmpty()); t.frames(300); t.cut();
            }
            // the stove, seven in the evening. At one she was "at work" in her own kitchen and headed for nothing
            CityChecksEvents.hour(19); n = lodger(hob, DevCity.place("unit_a"), used); if (t.need("stove: somebody hungry", n != null)) {
                u.tenant = c.me; g.give(g.player, raw, 1); if (c.trade.larder(n) < 3) c.trade.stock(n, 3); float[] f = front(hob, 3.2f), h = front(hob, .45f); g.teleport(n, f[0], hob.floor, f[2]); float[] go = from(h[0], h[2], new float[]{f[0], f[2]}); if (go == null) return; t.at(go[0], hob.floor, go[1], 0); final Npc k = n; k.routine.cookFrom = k.routine.fridgeFrom = -1;
                Runnable hungry = () -> { k.hunger = Math.max(k.hunger, .7f); k.routine.eatingUntil = -1; k.routine.cookedAt = -99; k.routine.mealAt = dark.econ.Trade.HOME; k.routine.mealAsk = g.time + 9; };
                CityChecksReel.film("walk-stove", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, java.util.List.of(g.player), java.util.List.of(n)); k.goal = rpg.ai.Brain.Goal.CITY; k.nextThink = 0; double far = n.distTo(hob.x, hob.z); for (int i = 0; i < 600 && !(k.routine.cookFrom >= 0 && k.distTo(hob.x, hob.z) < far - .3); i++) { hungry.run(); t.frames(1); } String was = n.routine.doing;
                if (!setup("stove: " + n.name + " on the way to it (" + was + ", " + far + " m, now " + n.distTo(hob.x, hob.z) + ")", k.routine.cookFrom >= 0 && k.distTo(hob.x, hob.z) < far - .3 && !c.smart.cookingAt(hob, g.player))) return;
                boolean got = strollTo(h[0], h[2], 400, hungry), on = got && use(hob, "smart"); t.reel.mark("he takes it"); var said = refused(); for (int i = 0; i < 240; i++) { hungry.run(); t.frames(1); } System.out.printf("    (walks) stove: %s was \"%s\", now \"%s\", %.2f m from him, notices %s%n", n.name, was, n.routine.doing, n.distTo(g.player), said);
                t.need("stove: walked up and it's his", on && hob.state == 1 && c.smart.cookingAt(hob, n)); t.need("stove: nobody told him anything", said.isEmpty()); t.frames(200); t.cut();
            }
            u.tenant = tenant;
        } finally { t.cut(); g.ui.closeAll(); u.tenant = tenant; c.smart.shelves.putBack(g.player, "store"); q.leave(till, g.player); q.leave(bar, g.player); int left = g.player.count(raw); if (left > 0) { g.player.takeItems(raw, left); g.state.burn(raw, left); } c.money.payWith = cash; c.smart.instant = true; }
    }
    private static void firstCooker() {
        Furniture hob = inside("unit_a", rpg.render.InteriorModel.RANGE); if (!t.need("a stove", hob != null)) return; var u = c.leases.units.get("unit_a"); long tenant = u.tenant; var raw = Items.find("raw_trout");
        try {
            u.tenant = c.me; stand(hob, .45f); g.give(g.player, raw, 1); Npc n = lodger(hob, DevCity.place("unit_a"), new java.util.HashSet<>()); if (!t.need("somebody else in the kitchen", n != null)) return; u.tenant = c.me; stand(hob, .45f);
            t.need("stove: they're only near it, prompt's there", prompt(hob, "smart") != null && prompt(hob, "smart").enabled()); t.need("stove: they put something on", c.smart.cook(n, hob, () -> {})); t.need("stove: no prompt while they're at it", prompt(hob, "smart") == null && !use(hob, "smart"));
            n.cs.lastHurt = g.time + .01; int back = 0; for (; back < 120 && prompt(hob, "smart") == null; back++) t.frames(1); t.need("stove: pulled away from it, prompt's back (" + back + " frames)", back < 120 && prompt(hob, "smart").enabled());
        } finally { u.tenant = tenant; int left = g.player.count(raw); if (left > 0) { g.player.takeItems(raw, left); g.state.burn(raw, left); } }
    }
    /** Somebody serving: the player's ahead of whoever's waiting and behind whoever's paying. */
    private static void firstServed(String shop) {
        var q = c.smart.counters; boolean till = shop.equals("store"); String what = till ? "till" : "bar", id = till ? "pay" : "queue"; var s = c.stores.get(shop); Furniture f = till ? c.services.tillOf(shop) : at(shop + "/Bar"); if (!t.need("a " + what, f != null)) return;
        if (till) { CityChecks.atWork("manager"); CityChecks.atWork("employee"); } for (int i = 0; i < 900 && q.shut(f); i++) t.frames(1); if (!t.need(what + ": open (" + q.why(f) + ")", !q.shut(f))) return;
        var was = c.money.payWith; c.money.payWith = Money.Route.POCKET; var used = new java.util.HashSet<Npc>(); var keep = c.staffOf(s); Npc a = null, b = null; if (c.money.pocketOf(c.me) < 100) fixture(Money.pocket(c.me), 100);
        try {
            if (till) { var l = s.line("sandwich"); l.qty = 6; var st = c.smart.shelves.spot(g.player, rack(), l); if (!t.need("sandwiches", st != null)) return; t.at(st[0], st[1], st[2], (float) Math.atan2(st[0] - rack().x, 0)); t.frames(10); use(rack(), "take"); t.frames(90); }
            for (int i = 0; i < 1500 && q.front(f) != null; i++) t.frames(1); for (Npc n : g.npcs) if (n.alive && n.loaded && !n.dummy && !n.watch() && n.routine != null && n.duty == null && !keep.contains(n.id) && !DevCity.place(shop).inside(n.x, n.z)) { if (a == null) a = n; else if (b == null) b = n; }
            float[] o = q.out(f), at = q.lineSpot(f, 0); t.at(at[0] + o[0] * .3f, at[1], at[2] + o[1] * .3f, (float) Math.atan2(o[0], o[1])); t.frames(5); q.wait(a, f); q.wait(b, f); boolean in = prompt(f, id) != null && use(f, id);
            t.need(what + ": two waiting, he goes ahead of both (" + q.place(f, g.player) + ", " + q.place(f, a) + ", " + q.place(f, b) + ")", in && q.place(f, g.player) == 0 && q.place(f, a) == 1 && q.place(f, b) == 2); q.leave(f, g.player); q.leave(f, a); q.leave(f, b); g.ui.closeAll(); t.frames(30);
            // somebody's getting served
            Npc n = till ? shopper(used) : a; if (!t.need(what + ": a customer", n != null)) return; if (till && c.smart.shelves.basket(n, shop) == 0) c.smart.shelves.take(n, shop, s.line("sandwich")); int k = 0;
            for (; k < 1200 && !(q.front(f) == n && q.busy(f)); k++) { if (q.wait(n, f) == null) break; at = q.lineSpot(f, Math.max(0, q.place(f, n))); if (q.place(f, n) == 0 && n.distTo(at[0], at[2]) > .4) g.teleport(n, at[0], at[1], at[2]); n.hunger = n.fatigue = 0; t.frames(1); }
            if (!t.need(what + ": they're being served (" + k + " frames, " + q.line(f) + ")", q.front(f) == n && q.busy(f))) return; long cash = c.money.pocketOf(c.me); in = prompt(f, id) != null && use(f, id); t.need(what + ": he's next, not through them (" + q.place(f, g.player) + ")", in && q.place(f, n) == 0 && q.place(f, g.player) == 1);
            boolean through = false; for (int i = 0; i < 900 && q.place(f, n) == 0; i++) { t.frames(1); boolean now = q.place(f, n) == 0 && (c.money.pocketOf(c.me) != cash || g.ui.screen != null); if (now && !through) System.out.printf("    (first) %s: cash %d then %d, screen %s, frame %d%n", what, cash, c.money.pocketOf(c.me), g.ui.screen, i); through |= now; } System.out.printf("    (first) %s ends: them %d, him %d, %s, why %s%n", what, q.place(f, n), q.place(f, g.player), q.line(f), q.why(f)); t.need(what + ": and doesn't pay till they're done", !through && q.place(f, n) != 0 && q.place(f, g.player) <= 0);
        } finally { if (till) c.smart.shelves.putBack(g.player, shop); q.leave(f, g.player); if (a != null) q.leave(f, a); if (b != null) q.leave(f, b); g.ui.closeAll(); c.money.payWith = was; }
    }
    static void contractSeat() {
        ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1");
        rpg.ai.Seating.trace = true; try { for (boolean bench : new boolean[]{false, true}) seat(bench); } finally { rpg.ai.Seating.trace = false; c.smart.sitting.let(); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    private static void seat(boolean bench) {
        t.section(bench ? "Contract: park bench (SO-73)" : "Contract: chair (SO-29)"); var sit = c.smart.sitting; var s = g.ai.brain().seating; var used = new java.util.HashSet<Npc>(); Furniture f = null; float[] by = null; sit.let();
        for (var o : g.objects.furniture) if (f == null && (bench ? o.places() >= 2 && o.kind == Furniture.Kind.BENCH : o.kind == Furniture.Kind.CHAIR) && o.exists() && o.floor == DevCity.FLOOR && o.seatedOn(g) == 0 && !g.wreckage.damaged(o) && (by = s.beside(o)) != null) f = o;
        t.need("one with nobody on it", f != null); if (f == null) return; long id = f.id; int room = f.places();
        t.at(by[0], f.floor, by[1], 0); t.frames(30);
        // him
        t.need("him: sits", use(f, "sit") && seatIn(500) && sit.on() == f); t.frames(60); sit.stand(); t.need("and gets up", upIn(400) && !f.holders().contains(g.player.id)); t.frames(60);
        t.at(by[0], f.floor, by[1], 0); use(f, "sit"); t.frames(20); boolean half = sit.on() == f && !sit.settled(); g.player.cs.lastHurt = g.time + .01; t.frames(30); t.need("hit halfway down: he's off it and it's free", half && sit.on() == null && !f.holders().contains(g.player.id));
        t.at(by[0] + 30, f.floor, by[1], 0); t.need("from thirty metres off: no", !use(f, "sit") && sit.on() == null);
        // them
        t.at(by[0] + 4, f.floor, by[1] + 4, 0); var row = new java.util.ArrayList<Npc>(); for (int k = 0; k < room; k++) { Npc n = guest(used, f, k * .7f); if (n != null) { row.add(n); dine(n, f); } } final Furniture on = f;
        for (int i = 0; i < 1200 && row.stream().anyMatch(n -> !n.settled()); i++) { for (Npc n : row) n.routine.eatingUntil = g.time + 14; t.frames(1); }
        long down = row.stream().filter(n -> n.settled() && n.seatFurniture == on.id).count(); t.need("them: " + down + " of " + room + " sat on it", down == room);
        for (Npc n : row) if (!n.settled()) { float[] m = s.middle(f, n.id), w = s.wayIn(f, m[0], m[1]); how(n, "isn't sat, place " + f.spot(g, n.id) + ", way in " + (w == null ? "none" : w[0] + ", " + w[1])); }
        var spots = new java.util.HashSet<Integer>(); for (Npc n : row) spots.add(f.spot(g, n.id)); t.need("a place each", spots.size() == row.size());
        float[] now = s.beside(f); if (now == null) now = by; t.at(now[0], f.floor, now[1], 0); t.need("full: not for him", prompt(f, "sit") == null && !use(f, "sit")); Npc late = guest(used, f, 2); t.need("nor for the next one", late != null && f.taken(g, late.id) && !s.sitOn(late, f)); t.at(by[0] + 4, f.floor, by[1] + 4, 0);
        // kept
        long who = row.isEmpty() ? 0 : row.get(0).id; int spot = f.spot(g, who); boolean ok = saveLoad("contract-seat"); f = (Furniture) g.objects.get(id); Npc one = (Npc) g.actor(who); if (one != null) { how(one, "just loaded"); t.frames(30); how(one, "half a second on"); } t.need("saved and loaded: still sat, same place", ok && one != null && one.seatFurniture == id && f.spot(g, who) == spot); if (one == null) return;
        // called away: one sat, one on the way
        one.routine.eatingUntil = -1; one.routine.beatSeat = 0; one.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, by[0] + 6, by[1], Float.NaN, false, g.time + 12, "called away"); one.nextThink = 0; t.frames(360); t.need("called away: up, and his place is free", !one.seated && one.seatFurniture != id && !f.holders().contains(who)); one.duty = null;
        Npc n = guest(used, f, 1); if (n == null) { t.need("somebody else for it", false); return; } float[] at = {by[0] + 3, by[1]}; dine(n, f); for (int i = 0; i < 600 && !n.seated; i++) { n.routine.eatingUntil = g.time + 14; t.frames(1); } boolean started = n.seated && !n.settled(); if (!started) { how(n, "never got to sitting down"); why(n, f); } n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, at[0], at[1], Float.NaN, false, g.time + 12, "called away"); n.routine.eatingUntil = -1; n.routine.beatSeat = 0; n.nextThink = 0; t.frames(300);
        t.need("called away halfway down: same (" + started + ")", started && !n.seated && !f.holders().contains(n.id)); n.duty = null;
        // broken under them
        Npc m = guest(used, f, 1); if (m == null) { t.need("somebody to sit on it", false); return; } dine(m, f); for (int i = 0; i < 900 && !m.settled(); i++) { m.routine.eatingUntil = g.time + 14; t.frames(1); } boolean sat = m.settled() && m.seatFurniture == id; if (!sat) { how(m, "never sat"); why(m, f); } bust(f);
        for (int i = 0; i < 240; i++) { m.routine.eatingUntil = g.time + 14; t.frames(1); } t.need("breaks under " + m.name + ": they don't stay sat on it (" + sat + ")", sat && !(m.seated && m.seatFurniture == id)); t.need("nobody else sits on it", !s.sitOn(late, f)); t.need("nor him", sit.refusal(f) != null && !use(f, "sit"));
        g.wreckage.restore(f); t.need("mended: it's a seat again", f.exists() && sit.refusal(f) == null);
    }
    private static void why(Npc n, Furniture f) { var s = g.ai.brain().seating; float[] m = s.middle(f, n.id), w = s.wayIn(f, m[0], m[1]); System.out.printf("    (seat) %s: chair %.1f %.1f, taken %b, refused %b, free %b, holders %s, way in %s%n", n.name, f.x, f.z, f.taken(g, n.id), s.refused(n, f), c.life.scenarios.available(f, n), f.holders(), w == null ? "none" : w[0] + " " + w[1]); for (var a : g.actors()) if (a != n && a.alive && Math.hypot(a.x - f.x, a.z - f.z) < 2) System.out.printf("    (seat) stood by it: %s at %.1f %.1f%n", a.name, a.x, a.z); }
    private static boolean dead(Furniture f) { return !use(f, "smart"); }
    private static Npc lodger(Furniture by, DevCity.Place p, java.util.Set<Npc> used) {
        Npc n = guest(used, by, 0); if (n == null) return null; float[] at = front(by, 2); n.homeX = at[0]; n.homeY = by.floor; n.homeZ = at[2]; g.teleport(n, at[0], by.floor, at[2]);
        c.leases.units.get(p.id).tenant = n.id; n.routine.visitor = null; n.duty = null; n.routine.cookedAt = -99; n.routine.cookFrom = n.routine.fridgeFrom = -1; return n;
    }
    /** Hungry, at home, food in. How many meals came out of the cupboard. */
    private static int supper(Npc n, int seconds, java.util.function.BooleanSupplier till) {
        if (c.trade.larder(n) < 3) c.trade.stock(n, 3); int had = c.trade.larder(n); n.routine.eatingUntil = -1; n.routine.cookedAt = -99; n.routine.cookFrom = n.routine.fridgeFrom = -1; n.goal = rpg.ai.Brain.Goal.CITY; n.nextThink = 0;
        for (int i = 0; i < seconds * 60 && c.trade.larder(n) == had && !till.getAsBoolean(); i++) { n.hunger = Math.max(n.hunger, .56f); n.routine.mealAt = dark.econ.Trade.HOME; n.routine.mealAsk = g.time + 9; t.frames(1); }
        return had - c.trade.larder(n);
    }
    static void contractMeal() {
        t.section("Contract: stove, fridge and dinner (SO-07, SO-10, SO-09, plates not cleared)"); ready(); CityChecksEvents.jump(19); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1");
        Furniture hob = inside("unit_a", rpg.render.InteriorModel.RANGE), box = inside("unit_a", rpg.render.InteriorModel.FRIDGE); var p = DevCity.place("unit_a"); var u = c.leases.units.get("unit_a"); long tenant = u.tenant; var used = new java.util.HashSet<Npc>();
        t.need("a stove in the flat", hob != null); t.need("and a fridge", box != null); if (hob == null || box == null) return; var raw = Items.find("raw_trout"); var fish = Items.find("trout");
        try {
            // him at the stove
            u.tenant = c.me; stand(hob, .45f); t.need("nothing to cook: no", dead(hob)); g.give(g.player, raw, 3); int r0 = g.player.inv.count(raw), f0 = g.player.inv.count(fish);
            t.need("one on", use(hob, "smart")); t.frames(90); boolean lit = hob.state == 1; t.frames(400); t.need("one raw gone, one cooked", lit && g.player.inv.count(raw) == r0 - 1 && g.player.inv.count(fish) == f0 + 1);
            stand(hob, .45f); use(hob, "smart"); t.frames(100); lit = hob.state == 1; g.player.cs.lastHurt = g.time + .01; t.frames(60); t.need("hit halfway: still raw, ring off", lit && g.player.inv.count(raw) == r0 - 1 && hob.state == 0);
            stand(hob, .45f); use(hob, "smart"); t.frames(100); lit = hob.state == 1; boolean ok = saveLoad("contract-meal"); t.frames(30); int a = g.player.inv.count(raw) + g.player.inv.count(fish); t.frames(420); t.need("saved with it on: nothing lost, nothing doubled, ring off", lit && ok && a == r0 + f0 && g.player.inv.count(raw) + g.player.inv.count(fish) == a && hob.state == 0);
            u.tenant = c.me == 1 ? 2 : 1; stand(hob, .45f); t.need("not his stove: no", dead(hob)); stand(box, .45f); t.need("not his fridge: no", dead(box)); u.tenant = c.me;
            // him at the fridge
            t.need("his own: opens", use(box, "smart")); t.frames(120); t.need("it's on the screen", g.ui.container == c.smart.larder(box, "Fridge", true)); g.ui.closeAll(); var in = c.smart.larder(box, "Fridge", true).contents; int b0 = in.count(fish), h0 = g.player.inv.count(fish);
            var one = g.player.inv.take(g.player.inv.first(fish), 1); boolean put = one != null && in.add(new ItemStack(fish, 1)); t.need("one in, off him", put && in.count(fish) == b0 + 1 && g.player.inv.count(fish) == h0 - 1); ok = saveLoad("contract-meal"); in = c.smart.larder(box, "Fridge", true).contents; t.need("saved: still in there", ok && in.count(fish) == b0 + 1);
            // somebody who lives there
            stand(hob, 6); Npc n = lodger(hob, p, used); t.need("somebody to live there", n != null); if (n == null) return; n.hunger = .7f; float hungry = n.hunger; Furniture h = hob, x = box;
            boolean[] on = {false}; int ate = supper(n, 40, () -> { on[0] |= h.state == 1; return false; }); t.need("cooks and eats, one or two out of the cupboard (" + ate + ")", on[0] && ate >= 1 && ate <= 2); Furniture chair = null; for (int i = 0; i < 900 && !n.settled(); i++) t.frames(1); if (n.seatFurniture != 0) chair = (Furniture) g.objects.get(n.seatFurniture); else how(n, "eats stood up");
            t.need("sat down with it (" + (chair == null ? "stood" : chair.label()) + ") on a seat that's theirs", chair != null && chair.holders().contains(n.id)); t.frames(900); t.need(String.format(java.util.Locale.ROOT, "and less hungry (%.2f to %.2f)", hungry, n.hunger), n.hunger < hungry);
            g.ai.brain().seating.stand(n); t.frames(120); n.hunger = .7f; int had = Math.max(3, c.trade.larder(n)); on[0] = false; supper(n, 30, () -> h.state == 1); boolean started = h.state == 1; int before = c.trade.larder(n); n.cs.lastHurt = g.time; n.letGo(g.time); n.routine.mealAt = null; n.routine.mealAsk = 0; n.hunger = 0; t.frames(120); t.need("dragged off halfway: nothing eaten, ring off", started && c.trade.larder(n) == before && h.state == 0);
            Npc other = lodger(hob, p, used); if (other != null) { u.tenant = n.id; stand(hob, .45f); u.tenant = c.me; use(hob, "smart"); t.frames(100); t.need("him cooking: they don't get the same ring", hob.state == 1 && c.smart.stove(other) != hob); t.frames(420); }
            stand(hob, 6); u.tenant = n.id; g.teleport(n, n.homeX, n.homeY, n.homeZ); bust(hob); t.need("broken stove: not for them", c.smart.stove(n) != hob); boolean[] hand = {false}; n.hunger = .7f; ate = supper(n, 40, () -> { hand[0] |= n.using(g.time) > .3f && Math.hypot(n.useX - x.x, n.useZ - x.z) < .7; return false; }); t.need("so it's out of the fridge, by hand (" + ate + ", " + n.routine.doing + ")", hand[0] && ate >= 1 && ate <= 2);
            u.tenant = c.me; stand(hob, .45f); t.need("nor for him", dead(hob)); stand(hob, 6); u.tenant = n.id; g.ai.brain().seating.stand(n); t.frames(600); n.hunger = .7f; bust(box); ate = supper(n, 45, () -> false); t.need("fridge broken as well: something cold out of the cupboard (" + ate + ")", ate >= 1 && ate <= 2);
            u.tenant = c.me; stand(box, .45f); t.need("and he can't open it", dead(box)); g.wreckage.restore(box); g.wreckage.restore(hob);
        } finally { u.tenant = tenant; g.wreckage.restore(box); g.wreckage.restore(hob); g.ui.closeAll(); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    private static void inHand(ItemDef d) { g.state.burnWhole(g.player.eq.get(ItemDef.Slot.MAIN)); g.state.mint(d, 1); g.player.eq.set(ItemDef.Slot.MAIN, new ItemStack(d, 1)); }
    /** Chris: the player's half, shelf to till and every way out of paying. The town's half is shelfTown, they need their own film. */
    static void contractShelf() {
        t.section("Contract: shop shelf and till (SO-04, SO-01)"); ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); var used = new java.util.HashSet<Npc>(); var sh = c.smart.shelves; var s = c.stores.get("store"); Furniture f = rack();
        CityChecks.atWork("manager"); CityChecks.atWork("employee"); t.need("a shelf, and somebody on the till", f != null && c.staffed(s) && c.trade.serving("store")); if (f == null) return;
        var l = s.line("sandwich"); int q0 = l.qty; var food = l.def(); Furniture till = c.services.tillOf("store"); var p = DevCity.place("store"); var was = c.money.payWith; c.money.payWith = Money.Route.POCKET; c.loadout.holsterHand();
        try {
            var st = sh.spot(g.player, f, l); t.need("somewhere to stand by the sandwiches", st != null); if (st == null) return; float fx = f.x, fz = f.z;
            Runnable there = () -> { t.at(st[0], st[1], st[2], (float) Math.atan2(st[0] - fx, 0)); t.frames(10); }; there.run();
            t.need("it's the sandwiches he's facing (" + sh.facing(g.player, f).name() + ")", sh.facing(g.player, f) == l);
            // one left
            // Chris: that switch turns him invisible, so the first film of this was a lovely 9.5 of a shelf with nobody at it
            g.ui.console.core.set("ai_ignore_player", "0"); g.player.look.bare = 0; l.qty = 1; t.frames(40); t.need("one left is one on the shelf (" + f.lots[0] + ")", f.lots[0] == 1); CityChecksReel.film("shelf-take", AstrattoCam.Size.MEDIUM, AstrattoCam.Angle.SIDE, List.of(g.player), List.of());
            t.need("takes it", use(f, "take")); t.need("not in his hand before he's reached", sh.basket(g.player, "store") == 0 && l.qty == 1); double near = 99; for (int i = 0; i < 90 && sh.basket(g.player, "store") == 0; i++) { t.frames(1); near = off(g.player); } t.reel.mark("the take"); t.need(String.format(java.util.Locale.ROOT, "his hand's on that one when it goes: %.2f m off it", near), near < TOUCH); t.frames(120); t.cut(); g.ui.console.core.set("ai_ignore_player", "1"); t.need("and there's the gap (" + f.lots[0] + ")", f.lots[0] == 0);
            t.need("in his hand, off the shelf (" + l.qty + " there)", sh.basket(g.player, "store") == 1 && l.qty == 0 && g.player.shopping == food); t.need("a second one: sold out", !use(f, "take"));
            Npc n = guest(used, f, 0); t.need("a resident who wants it", n != null); if (n == null) return; CityChecks.drain(Money.pocket(n.id)); fixture(Money.pocket(n.id), 60);
            var no = c.trade.sell(n, "store", "sandwich", 1); t.need("refused, he's got the last one (" + no + ")", no == dark.econ.Trade.No.SOLD_OUT && l.qty == 0);
            // Chris: a load wakes you at home or in hospital (GDD), so it can't still be in his hand. It has to be back up there, once, and nobody's a thief
            long e0 = g.state.eventsTotal; int held = g.player.count(food); boolean ok = saveLoad("contract-shelf"); t.frames(40);
            System.out.printf("    (shelf) loaded %b: basket %d, on him %d of %d, this line %d, the shop's line %d, same one %b, stolen events %d, at %.1f %.1f%n", ok, sh.basket(g.player, "store"), g.player.count(food), held, l.qty, c.stores.get("store").line("sandwich").qty, l == c.stores.get("store").line("sandwich"), shoplifted(e0), g.player.x, g.player.z);
            t.need("saved with it in his hand: he wakes elsewhere, it's back on the shelf, no theft (" + l.qty + " there)", ok && sh.basket(g.player, "store") == 0 && g.player.count(food) == held - 1 && l.qty == 1 && shoplifted(e0) == 0);
            CityChecks.atWork("manager"); CityChecks.atWork("employee"); there.run(); use(f, "take"); t.frames(90); t.need("puts it back", sh.basket(g.player, "store") == 1 && use(f, "return")); t.frames(90); t.need("out of his hand, on the shelf", sh.basket(g.player, "store") == 0 && l.qty == 1 && g.player.shopping == null);
            n = (Npc) g.actor(n.id); CityChecks.drain(Money.pocket(n.id)); fixture(Money.pocket(n.id), 60); no = c.trade.sell(n, "store", "sandwich", 1); t.need("now the resident gets it (" + no + ")", no == null && l.qty == 0); there.run(); t.need("bare: sold out", !use(f, "take"));
            // hit before he's got it
            l.qty = 6; there.run(); use(f, "take"); t.frames(8); g.player.cs.lastHurt = g.time + .01; t.frames(90); t.need("hit before he's reached it: nothing", sh.basket(g.player, "store") == 0 && l.qty == 6);
        } finally { t.cut(); sh.putBack(g.player, "store"); l.qty = q0; c.money.payWith = was; g.wreckage.restore(f); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    private static void served(Furniture till) { for (int i = 0; i < 1500 && c.smart.counters.place(till, g.player) >= 0; i++) t.frames(1); }
    /** Chris: paying, with somebody in front of you, like every other time you've been in a shop. */
    static void contractTill() {
        t.section("Contract: shop till and its line (SO-01)"); ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); var used = new java.util.HashSet<Npc>(); var sh = c.smart.shelves; var s = c.stores.get("store"); Furniture f = rack();
        CityChecks.atWork("manager"); CityChecks.atWork("employee"); t.need("a shelf, and somebody on the till", f != null && c.staffed(s) && c.trade.serving("store")); if (f == null) return;
        var l = s.line("sandwich"); int q0 = l.qty; var food = l.def(); Furniture till = c.services.tillOf("store"); var p = DevCity.place("store"); var was = c.money.payWith; c.money.payWith = Money.Route.POCKET; c.loadout.holsterHand();
        try {
            var st = sh.spot(g.player, f, l); if (!t.need("somewhere to stand by the sandwiches", st != null)) return; float fx = f.x; l.qty = 6;
            Runnable there = () -> { t.at(st[0], st[1], st[2], (float) Math.atan2(st[0] - fx, 0)); t.frames(10); };
            // the till
            there.run(); use(f, "take"); t.frames(90); long cash = c.money.pocketOf(c.me); CityChecks.drain(Money.pocket(c.me)); Runnable desk = () -> { float[] at = c.smart.counters.lineSpot(till, 0); t.at(at[0], at[1], at[2], (float) Math.PI / 2); t.frames(10); }; desk.run();
            use(till, "pay"); served(till); t.need("no money: not sold, still in his hand (" + l.qty + ")", sh.basket(g.player, "store") == 1 && l.qty == 5);
            fixture(Money.pocket(c.me), Math.max(100, cash)); long had = c.money.pocketOf(c.me), due = c.money.tax.total(c.stores.quote(s, c.me, l, 1)); int mine = g.player.count(food); var lines = c.smart.counters;
            // somebody's in front of him
            for (int i = 0; i < 1500 && lines.front(till) != null; i++) t.frames(1);   // Chris: whoever's really in line goes first, I'm not dropping anybody on their head again
            Npc n = shopper(used); t.need("a resident in front of him", n != null); if (n != null) { if (sh.basket(n, "store") == 0) sh.take(n, "store", l); float[] q0t = lines.lineSpot(till, 0); g.teleport(n, q0t[0], q0t[1], q0t[2]); for (int i = 0; i < 600 && lines.place(till, n) != 0; i++) { n.hunger = n.fatigue = 0; t.frames(1); } }
            if (n != null && lines.place(till, n) != 0) how(n, "isn't in line");
            g.ui.console.core.set("ai_ignore_player", "0"); g.player.look.bare = 0; float[] q1 = lines.lineSpot(till, 1); t.at(q1[0], q1[1], q1[2], (float) Math.PI / 2); boolean paid = use(till, "pay"); t.need("behind them (" + lines.line(till) + ")", n != null && lines.place(till, n) == 0 && lines.place(till, g.player) == 1); long before = c.money.pocketOf(c.me);
            CityChecksReel.film("shelf-pay", AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, lines.server(till) == null ? List.of(g.player) : List.of(g.player, lines.server(till)), n == null ? List.of() : List.of(n));
            for (Actor o : g.actors()) if (o.alive && Math.hypot(o.x - till.x, o.z - till.z) < 3.5) System.out.printf("    (till) %s at %.1f %.1f, till at %.1f %.1f, place in line %d, serving %b%n", o == g.player ? "the player" : o.name, o.x, o.z, till.x, till.z, lines.place(till, o), lines.server(till) == o);
            boolean pushed = false; String told = ""; for (int i = 0; i < 900 && lines.place(till, g.player) > 0; i++) { if (n != null && !told.equals(n.duty == null ? "" : n.duty.why)) { told = n.duty == null ? "" : n.duty.why; how(n, "told something else"); }  if (n != null) n.hunger = n.fatigue = 0; t.frames(1); pushed |= lines.place(till, g.player) > 0 && c.money.pocketOf(c.me) != before; } t.need("not a dollar till it's his go", !pushed); float[] q0s = lines.lineSpot(till, 0); if (n != null) for (int i = 0; i < 300 && Math.hypot(n.x - q0s[0], n.z - q0s[2]) < .8; i++) t.frames(1); if (n != null) how(n, "after being served"); t.need("and they're out of his way", n == null || Math.hypot(n.x - q0s[0], n.z - q0s[2]) >= .8); t.at(q0s[0], q0s[1], q0s[2], (float) Math.PI / 2); for (int i = 0; i < 600 && lines.server(till) == null; i++) t.frames(1); Npc on = lines.server(till); served(till); t.frames(60); int near = 0; if (on != null) for (Npc o : g.npcs) if (o != on && o.alive && o.routine != null && "store".equals(o.routine.employer) && Math.hypot(o.x - on.x, o.z - on.z) < 1.5) { near++; how(o, "hanging round the till"); } t.need("one clerk on the till, not a committee", on != null && near == 0); t.cut(); g.ui.console.core.set("ai_ignore_player", "1");
            t.need("pays $" + due + " and it's his (" + l.qty + ")", paid && had - c.money.pocketOf(c.me) == due && sh.basket(g.player, "store") == 0 && g.player.count(food) == mine); t.need("nothing left to pay for", !use(till, "pay"));
        } finally { t.cut(); sh.putBack(g.player, "store"); l.qty = q0; c.money.payWith = was; g.wreckage.restore(f); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    /** Chris: every way of not paying. */
    static void contractThief() {
        t.section("Contract: not paying (SO-04)"); ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); var used = new java.util.HashSet<Npc>(); var sh = c.smart.shelves; var s = c.stores.get("store"); Furniture f = rack();
        CityChecks.atWork("manager"); CityChecks.atWork("employee"); t.need("a shelf, and somebody on the till", f != null && c.staffed(s) && c.trade.serving("store")); if (f == null) return;
        var l = s.line("sandwich"); int q0 = l.qty; var food = l.def(); Furniture till = c.services.tillOf("store"); var p = DevCity.place("store"); var was = c.money.payWith; c.money.payWith = Money.Route.POCKET; c.loadout.holsterHand();
        try {
            var st = sh.spot(g.player, f, l); if (!t.need("somewhere to stand by the sandwiches", st != null)) return; float fx = f.x; l.qty = 5;
            Runnable there = () -> { t.at(st[0], st[1], st[2], (float) Math.atan2(st[0] - fx, 0)); t.frames(10); };
            // dropped, saved, and picked up again
            there.run(); use(f, "take"); t.frames(90); long e0 = g.state.eventsTotal; g.items.perform(g.player, g.player.inv, slotOf(food), "drop"); t.frames(60); t.need("dropped in the shop: still theirs, nobody's a thief (" + l.qty + ")", l.qty == 4 && shoplifted(e0) == 0);
            t.need("it's lying there", onFloor() != null); boolean ok = saveLoad("contract-shelf"); t.frames(40); var lies = onFloor(); t.need("and after a load", ok && lies != null && l.qty == 4 && shoplifted(e0) == 0);
            CityChecks.atWork("manager"); CityChecks.atWork("employee"); there.run(); if (lies != null) lies.takeBy(g, g.player, g.state.newRequestId(), "hand"); t.frames(40); t.need("picks it up: same again", sh.basket(g.player, "store") == 1 && l.qty == 4);
            // out of the door with it
            e0 = g.state.eventsTotal; t.at(p.x0 - 3, DevCity.FLOOR, p.z0 + 9.5f, (float) Math.PI / 2); t.frames(60); int thefts = shoplifted(e0);
            t.need("walks out with it: theft, once (" + thefts + ", " + l.qty + ")", thefts == 1 && l.qty == 4 && sh.basket(g.player, "store") == 0 && g.player.grids().stream().anyMatch(i -> i.stacks().stream().anyMatch(k -> k.def == food && k.stolen)));
            // or eats it. His own first, so he hasn't got one
            while (g.player.has(food, 1)) for (var k : g.player.takeItems(food, 1)) g.state.burn(food, k.amount); c.enforcement.devWanted(0);
            there.run(); use(f, "take"); t.frames(90); e0 = g.state.eventsTotal; g.items.perform(g.player, g.player.inv, slotOf(food), "eat"); t.frames(180); thefts = shoplifted(e0); t.need("eats it in the shop: theft as well (" + thefts + ", " + l.qty + ")", thefts == 1 && l.qty == 3); c.enforcement.devWanted(0);
            bust(f); there.run(); t.need("broken shelf: no", !use(f, "take") && sh.basket(g.player, "store") == 0);
        } finally { t.cut(); sh.putBack(g.player, "store"); l.qty = q0; c.money.payWith = was; g.wreckage.restore(f); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    /** Chris: somebody who was going shopping anyway. Jim handed people a list and shoved them in the doorway; these ones have to turn up on their own two feet. */
    static void shelfTown() {
        t.section("Town: shopping off the shelf (SO-04)"); ready(); g.ui.console.core.set("ai_ignore_player", "1"); c.enforcement.devWanted(0); var sh = c.smart.shelves; var s = c.stores.get("store"); var p = DevCity.place("store"); var used = new java.util.HashSet<Npc>(); Furniture f = rack();
        for (Npc n : g.npcs) if (n.alive && n.routine != null && c.trade.larder(n) > 0) c.trade.stock(n, -c.trade.larder(n));
        CityChecksEvents.jump(9); CityChecks.atWork("manager"); CityChecks.atWork("employee"); var sand = s.line("sandwich"); sand.qty = Math.max(sand.qty, 20);
        try {
            t.at(p.x0 + 14, DevCity.FLOOR, p.z0 + 10.5f, 0); t.need("a shelf, and somebody on the till", f != null && c.trade.serving("store"));
            Npc m = shopper(used); if (!t.need("a resident with shopping to do", m != null)) return; System.out.println("    (shelf) " + m.name + " at " + String.format("%.2f", g.state.hourOfDay()) + ", " + m.routine.key);
            int all = stocked(s); final Npc in = m; for (int i = 0; i < 3600 && !p.inside(in.x, in.z); i++) { m.hunger = m.fatigue = 0; t.frames(1); }   // Chris: from the door on. Nobody pays to watch a man cross a road
            CityChecksReel.film("shelf-resident", AstrattoCam.Size.MEDIUM, AstrattoCam.Angle.SIDE, List.of(m), List.of()); int took = carry(m); t.reel.mark("the take"); if (took == 0) how(m, "never took anything off the shelf"); int left = stocked(s);
            t.need(m.name + " takes " + took + " off the shelf by hand", took > 0 && left == all - took && m.shopping != null); int larder = c.trade.larder(m);
            for (int i = 0; i < 2700 && sh.basket(m, "store") > 0; i++) { m.hunger = m.fatigue = 0; t.frames(1); } t.frames(90); t.cut(); if (c.trade.larder(m) == larder) how(m, "never paid");
            System.out.printf("    (shelf) stock %d, was %d; larder %d, was %d; basket %d, in hand %s%n", stocked(s), left, c.trade.larder(m), larder, sh.basket(m, "store"), m.shopping);
            t.need("pays at the till: " + (c.trade.larder(m) - larder) + " in the bag", took > 0 && stocked(s) == left && c.trade.larder(m) == larder + took && sh.basket(m, "store") == 0);   // Chris: what's in his hand now is Alex's Armful, he's paid for it and he's taking it home
        } finally { t.cut(); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    /** Chris: the other half: what happens to the shopping when the shopping doesn't happen. On its own, so it gets finished before I retire. */
    static void shelfAway() {
        t.section("Town: shopping, interrupted (SO-04)"); ready(); g.ui.console.core.set("ai_ignore_player", "1"); c.enforcement.devWanted(0); var sh = c.smart.shelves; var s = c.stores.get("store"); var p = DevCity.place("store"); var used = new java.util.HashSet<Npc>(); int all;
        for (Npc n : g.npcs) if (n.alive && n.routine != null && c.trade.larder(n) > 0) c.trade.stock(n, -c.trade.larder(n));
        CityChecksEvents.jump(9); CityChecks.atWork("manager"); CityChecks.atWork("employee"); var sand = s.line("sandwich"); sand.qty = Math.max(sand.qty, 20);
        try {
            t.at(p.x0 + 14, DevCity.FLOOR, p.z0 + 10.5f, 0);
            // called away between the shelf and the till
            Npc w = shopper(used); if (!t.need("another", w != null)) return; all = stocked(s); int got = carry(w); if (got == 0) how(w, "never took anything off the shelf"); w.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, p.x0 - 12, p.z0 + 9.5f, Float.NaN, false, g.time + 20, "an errand"); t.frames(90);
            System.out.printf("    (shelf) stock %d, was %d; basket %d%n", stocked(s), all, sh.basket(w, "store"));
            t.need("called away: it's back, nothing sold, nothing kept (" + got + ")", got > 0 && sh.basket(w, "store") == 0 && stocked(s) == all);
            // frightened
            Npc y = shopper(used); if (!t.need("and another", y != null)) return; all = stocked(s); int hers = carry(y); if (hers == 0) how(y, "never took anything off the shelf"); y.fearOf = w.id; t.frames(40);   // not of him: he's invisible in here, and nobody's scared of nothing
            y.fearOf = 0;
            System.out.printf("    (shelf) stock %d, was %d; basket %d, floor %s%n", stocked(s), all, sh.basket(y, "store"), onFloor() != null);
            t.need("frightened: it's on the floor (" + hers + ")", hers > 0 && sh.basket(y, "store") == 0 && onFloor() != null && stocked(s) == all - hers);
            t.at(p.x0 - 40, DevCity.FLOOR, p.z0 + 9.5f, 0); t.frames(60 * 63); t.need("nobody looking, a minute on: tidied up", onFloor() == null);
        } finally { t.cut(); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    private static Furniture rack() { for (var e : dark.world.CityFixtures.FURNITURE.entrySet()) if (e.getKey().startsWith("store/Store shelves") && e.getValue().exists() && !c.smart.wrecked(e.getValue())) return e.getValue(); return null; }
    private static int carry(Npc n) { for (int i = 0; i < 5400 && c.smart.shelves.basket(n, "store") == 0; i++) { n.hunger = n.fatigue = 0; t.frames(1); } return c.smart.shelves.basket(n, "store"); }
    private static rpg.objects.GroundItem onFloor() { for (var o : g.objects.everything()) if (o instanceof rpg.objects.GroundItem i && !i.removed && i.stack.unpaid != null) return i; return null; }
    private static int shoplifted(long since) { return (int) g.state.recent((int) Math.min(2000, g.state.eventsTotal - since)).stream().filter(e -> e.type().equals("Shoplifted")).count(); }
    private static int slotOf(ItemDef d) { for (int i = 0; i < g.player.inv.size(); i++) if (g.player.inv.get(i) != null && g.player.inv.get(i).def == d && g.player.inv.get(i).unpaid != null) return i; return g.player.inv.first(d); }
    /** Whoever's own list says the shop, now. Moves the clock on until it does for somebody; put across the road, not in the aisle. */
    private static Npc shopper(java.util.Set<Npc> used) {
        var p = DevCity.place("store");
        for (double h = Math.max(9, g.state.hourOfDay()); h < 19.25; h += .5) {
            if (h > g.state.hourOfDay()) { CityChecksEvents.hour(h); CityChecks.atWork("manager"); CityChecks.atWork("employee"); t.frames(3); }
            for (Npc n : g.npcs) {
                if (used.contains(n) || !n.alive || n.dummy || n.routine == null || n.routine.visitor != null || n.duty != null || n.ragdoll != 0 || n.restraint != 0 || n.watch() || n.soldier || n.asleep() || c.staffOf(c.stores.get("store")).contains(n.id)) continue;
                var e = c.trade.errand(n); if (e == null || e.want != dark.econ.Trade.Want.GROCERIES || !e.shop.equals("store") || n.routine.working((g.state.hourOfDay() + .8) % 24) || n.routine.working((g.state.hourOfDay() + .4) % 24)) continue;   // due at work in ten minutes: he goes to work
                used.add(n); if (!n.loaded) g.ai.reload(n); c.life.scenarios.interrupt(n); g.ai.brain().seating.stand(n); n.fearOf = 0; n.fightTarget = 0; n.hunger = n.fatigue = 0; n.goal = rpg.ai.Brain.Goal.CITY; n.nextThink = 0; n.routine.eatingUntil = -1;
                g.teleport(n, p.x0 - 6, DevCity.FLOOR, p.z0 + 9.5f); CityChecks.drain(Money.pocket(n.id)); fixture(Money.pocket(n.id), 80); return n;
            }
        }
        return null;
    }
    static void contractBin() {
        t.section("Contract: trash can (SO-36)"); ready(); CityChecksEvents.jump(13); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); var used = new java.util.HashSet<Npc>(); Furniture can = null; var bag = dark.item.CityItems.TRASH_BAG;
        for (var f : g.objects.furniture) if (can == null && dark.ai.Rubbish.bin(f) && f.exists() && f.floor == DevCity.FLOOR && !g.wreckage.damaged(f) && g.vox.navigation.validPoint(front(f, .55f)[0], f.floor, front(f, .55f)[2], d -> false)) can = f;
        t.need("a bin in the street", can != null); if (can == null) return; var rub = c.smart.rubbish; ItemStack was = g.player.eq.get(ItemDef.Slot.MAIN); g.player.eq.set(ItemDef.Slot.MAIN, null); final Furniture bin = can;
        try {
            stand(can, .5f); t.frames(20); g.player.eq.set(ItemDef.Slot.MAIN, null); t.need("empty hands: nothing to throw", !use(can, "bin"));
            inHand(CityBat()); int b0 = rub.inside(can).contents.count(CityBat()); t.need("in with it", use(can, "bin")); t.frames(100); t.need("out of his hand, once", g.player.eq.get(ItemDef.Slot.MAIN) == null && rub.inside(can).contents.count(CityBat()) == b0 + 1);
            inHand(CityBat()); use(can, "bin"); t.frames(10); g.player.cs.lastHurt = g.time + .01; t.frames(90); t.need("hit before it lands: still holding it", g.player.eq.get(ItemDef.Slot.MAIN) != null && rub.inside(can).contents.count(CityBat()) == b0 + 1);
            boolean ok = saveLoad("contract-bin"); t.need("saved: still in there, once", ok && rub.inside(can).contents.count(CityBat()) == b0 + 1);
            // full
            int in = 0; while (in < 500) { g.state.mint(CityBat(), 1); if (!rub.inside(can).contents.add(new ItemStack(CityBat(), 1))) { g.state.burnWhole(new ItemStack(CityBat(), 1)); break; } in++; }
            inHand(CityBat()); t.need("full after " + in + " more: he keeps it", in < 500 && !use(can, "bin") && g.player.eq.get(ItemDef.Slot.MAIN) != null);
            // them: this one's full, so it's another one
            stand(can, 9); Npc n = guest(used, can, 3); t.need("somebody with a bag", n != null); if (n == null) return; float[] at = front(can, 5); g.teleport(n, at[0], at[1], at[2]); g.state.mint(bag, 1); n.store(new ItemStack(bag, 1)); int here = rub.inside(can).contents.count(bag), all = rub.binned; CityChecksEvents.jump(19); n.nextThink = 0;
            for (int i = 0; i < 2700 && rub.binned == all; i++) { n.hunger = n.fatigue = 0; t.frames(1); } t.need("full: " + n.name + " finds another (" + n.routine.doing + ")", rub.binned == all + 1 && rub.inside(can).contents.count(bag) == here && !n.inv.has(bag, 1));
            // Monday
            for (int i = 0; i < 8 && !rub.inside(can).contents.stacks().isEmpty(); i++) { g.advanceTime(1440, "a day"); c.morning(); t.frames(20); } t.need("Monday: empty", rub.inside(can).contents.stacks().isEmpty()); int gone = rub.collected; t.frames(120); t.need("and only once", rub.collected == gone);
            // called away with the bag over the rim
            CityChecksEvents.jump(19); Npc m = guest(used, can, 3); if (m != null) {
                g.teleport(m, at[0], at[1], at[2]); g.state.mint(bag, 1); m.store(new ItemStack(bag, 1)); all = rub.binned; m.nextThink = 0; int i = 0; for (; i < 2700 && !(m.using(g.time) > 0 && dark.ai.Rubbish.carrying(m)); i++) { m.hunger = m.fatigue = 0; t.frames(1); } boolean reached = i < 2700; m.cs.lastHurt = g.time; m.letGo(g.time); m.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, at[0], at[2], Float.NaN, false, g.time + 3, "called away"); t.frames(90);
                t.need("called away before it drops: still got the bag (" + reached + ")", reached && rub.binned == all && m.inv.count(bag) == 1); m.duty = null; for (i = 0; i < 2700 && rub.binned == all; i++) { m.hunger = m.fatigue = 0; t.frames(1); } t.need("and it goes in after", rub.binned == all + 1 && !m.inv.has(bag, 1));
            }
            bust(can); stand(can, .5f); if (g.player.eq.get(ItemDef.Slot.MAIN) == null) inHand(CityBat()); t.need("broken: no", !use(can, "bin") && g.player.eq.get(ItemDef.Slot.MAIN) != null); g.wreckage.restore(can);
        } finally { g.state.burnWhole(g.player.eq.get(ItemDef.Slot.MAIN)); g.player.eq.set(ItemDef.Slot.MAIN, was); g.wreckage.restore(can); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
    static void contractTelly() {
        t.section("Contract: television (SO-72)"); ready(); CityChecksEvents.jump(18); c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1"); Furniture tv = inside("unit_a", rpg.render.InteriorModel.TV); var u = c.leases.units.get("unit_a"); long tenant = u.tenant; var p = DevCity.place("unit_a"); var used = new java.util.HashSet<Npc>(); t.need("a television", tv != null); if (tv == null) return;
        try {
            tv.show(0); u.tenant = c.me == 1 ? 2 : 1; stand(tv, .45f); t.need("not his: no", dead(tv) && tv.state == 0); u.tenant = c.me; t.need("his: on", use(tv, "smart")); t.frames(60); boolean on = tv.state == 1; t.frames(40); use(tv, "smart"); t.frames(60); t.need("and off", on && tv.state == 0); t.frames(60);
            stand(tv, .45f); use(tv, "smart"); t.frames(8); g.player.cs.lastHurt = g.time + .01; t.frames(90); t.need("hit before he's pressed it: still off", tv.state == 0);
            // them
            stand(tv, 7); Npc n = lodger(tv, p, used); t.need("somebody to live there", n != null); if (n == null) return; n.routine.postPlace = p.id; float[] at = front(tv, 1.4f); n.routine.postX = at[0]; n.routine.postY = at[1]; n.routine.postZ = at[2]; n.routine.eatingUntil = -1; n.hunger = 0;
            if (!t.need("goes over to it", sent(n, p, tv))) return; int i = 0; for (; i < 900 && n.using(g.time) <= 0; i++) { n.hunger = 0; t.frames(1); } boolean reached = n.using(g.time) > 0 && tv.state == 0; c.life.scenarios.interrupt(n); n.letGo(g.time); n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, at[0], at[2], Float.NaN, false, g.time + 3, "called away"); t.frames(120); t.need("called away with a finger on it: still off (" + reached + ")", reached && tv.state == 0); n.duty = null;
            t.need("goes back", sent(n, p, tv)); boolean sat = false; for (i = 0; i < 1500 && !sat; i++) { n.hunger = 0; t.frames(1); sat = n.settled() && c.smart.watching(n) == tv; } t.need("on, sat down, watching (" + n.routine.doing + ")", sat && tv.state == 1); if (!sat) return; Furniture chair = (Furniture) g.objects.get(n.seatFurniture);
            Npc two = guest(used, tv, 1); Furniture other = two == null ? null : c.smart.seatFor(two, tv); t.need("the next one gets a place of their own or none (" + (other == null ? "none" : other.label()) + ")", two != null && (other != chair || !chair.taken(g, two.id))); if (two != null) g.teleport(two, at[0], at[1], p.z0 + 9);
            long id = n.id; boolean ok = saveLoad("contract-telly"); n = (Npc) g.actor(id); t.frames(30); if (n.seatFurniture != chair.id) how(n, "isn't back in the chair"); t.need("saved: still on, still sat", ok && tv.state == 1 && n.seatFurniture == chair.id); t.frames(60);
            bust(tv); for (i = 0; i < 1200 && (tv.exists() && tv.state == 1 || c.smart.watching(n) != null); i++) { n.hunger = 0; t.frames(1); } t.need("put a brick through it: dark in " + i / 60 + " s, nobody's watching it", i < 300 && c.smart.watching(n) == null); u.tenant = c.me; stand(tv, .45f); t.need("and he can't turn it on", dead(tv)); u.tenant = n.id;
            g.wreckage.restore(tv); tv.show(0); c.smart.telly(tv, true); g.ai.brain().seating.stand(n); c.life.scenarios.interrupt(n); g.teleport(n, tv.x, tv.floor, p.z0 - 12); stand(tv, 30); for (i = 0; i < 2700 && tv.state == 1; i++) t.frames(1); t.need("nobody in: off by itself after " + i / 60 + " s", tv.state == 0 && i > 1200);
        } finally { u.tenant = tenant; g.wreckage.restore(tv); tv.show(0); g.ui.console.core.set("ai_ignore_player", "0"); c.smart.instant = true; }
    }
}
