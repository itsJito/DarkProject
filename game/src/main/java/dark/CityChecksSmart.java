package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.fixture;
import static dark.CityChecks.g;
import static dark.CityChecks.pocket;
import static dark.CityChecks.t;

import dark.econ.Money;
import dark.smart.SmartObjects;
import dark.world.CityFixtures;
import dark.world.DevCity;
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
        float[] o = f.front(); float d = deep(f) / 2 + gap;
        t.at(f.x + o[0] * d, f.floor, f.z + o[1] * d, f.yaw() + (float) Math.PI);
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
    private static void home() { c.leases.units.values().forEach(u -> { if (u.tenant == 0) u.tenant = c.me; }); }
    private static void ready() {
        CityChecksEvents.bind(); c.loadout.holsterHand(); c.klasp.aimHeld = false; CityChecksEvents.hour(12);
        g.ui.closeAll(); c.smart.instant = false;
    }

    /** One of each, from reaching for it to letting go. */
    static void smartHands() {
        t.section("Smart objects: hands on them");
        ready();
        var u = c.leases.units.get("unit_a"); long tenant = u.tenant; u.tenant = c.me;
        try {
            for (String[] x : new String[][]{{"unit_a/Wardrobe", "svc", "wardrobe"}, {"unit_a/Storage locker", "svc", "locker"}, {"gunstore/Gunstore lockers", "svc", "gunlockers"}, {"unit_a/Safe", "smart", "safe"},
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
    private static float[] front(Furniture f, float gap) { float[] o = f.front(); float d = deep(f) / 2 + gap; return new float[]{f.x + o[0] * d, f.floor, f.z + o[1] * d}; }
    private static int stocked(dark.econ.Stores.Store s) { return s.lines.values().stream().mapToInt(l -> l.qty).sum(); }
    /** Somebody in town for the day, stood near it, hungry, with this much on them. */
    private static Npc rival(java.util.Set<Npc> used, Furniture f, DevCity.Place p, float out, float side) {
        for (Npc n : g.npcs) {
            if (used.contains(n) || !n.alive || n.dummy || n.routine == null || n.routine.visitor == null || n.routine.schedule != dark.ai.Routine.Schedule.IDLE || n.routine.pet != null || n.duty != null || n.ragdoll != 0 || g.law.inCustody(n) || c.events.of(n) != null) continue;
            used.add(n); if (!n.loaded) g.ai.reload(n);
            c.life.scenarios.interrupt(n);
            float[] o = f.front(), at = front(f, out); float x = at[0] - o[1] * side, z = at[2] + o[0] * side;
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
        ready(); CityChecksEvents.hour(13); c.enforcement.devWanted(0); t.frames(60);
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

    private static boolean arrive(Npc n, Furniture f) { for (int i = 0; i < 600; i++) { if (c.life.scenarios.user(f, true) == n) return true; if (c.life.scenarios.user(f, false) != n) return false; t.frames(1); } return false; }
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
    static void smartRivals() {
        t.section("Smart objects: who gets it");
        ready(); CityChecksEvents.hour(13); c.enforcement.devWanted(0);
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
            t.need("a camera on the one who loses it", CityChecksReel.film("loses", astratto.cam.AstrattoCam.Size.WIDE, astratto.cam.AstrattoCam.Angle.ANY, java.util.List.of(a), java.util.List.of(g.player)));
            t.need("she's off to it and he gets there first", life.send(a, p, f) && use(f, "smart")); t.reel.mark("beaten");
            n = 0; while (!life.waiting(a) && n++ < 60) t.frames(1); t.need("she sees that and waits", life.waiting(a)); String said = a.speech; t.frames(200);
            float gap = (float) Math.hypot(a.x - g.player.x, a.z - g.player.z), pace = (float) Math.hypot(a.vx, a.vz);
            System.out.printf(java.util.Locale.ROOT, "    (smart) waiting %.2f m off him, moving %.2f, \"%s\", %s%n", gap, pace, said, a.routine.doing);
            t.need("stood still, out of his way", life.waiting(a) && gap > .9f && pace < .15f);
            g.ui.closeAll(); t.frames(20); t.reel.mark("he's done"); float[] away = front(f, 4); g.teleport(g.player, away[0], f.floor, away[2]);
            n = 0; while (stocked(stock) == had && n++ < 600) t.frames(1); t.reel.mark("her turn"); t.frames(40);
            t.need("then she has hers (" + n + " frames)", stocked(stock) < had); t.cut();

            // and he won't budge
            life.interrupt(a); used.clear(); stand(f, .42f); a = rival(used, f, p, 2.6f, .9f); if (a == null) { t.need("one to give up", false); return; }
            t.need("a camera on the one who gives up", CityChecksReel.film("gives-up", astratto.cam.AstrattoCam.Size.WIDE, astratto.cam.AstrattoCam.Angle.ANY, java.util.List.of(a), java.util.List.of(g.player)));
            t.need("beaten to it again", life.send(a, p, f) && use(f, "smart")); n = 0; while (!life.waiting(a) && n++ < 60) t.frames(1);
            n = 0; while (life.waiting(a) && n++ < 1500) t.frames(1); t.reel.mark("had enough"); System.out.println("    (smart) gave up after " + n + " frames: \"" + a.speech + "\"");
            t.need("she's had enough before the day's out", n > 300 && n < 1300 && !life.waiting(a));
            boolean back = false; for (int i = 0; i < 300; i++) { t.frames(1); back |= life.user(f, false) == a; }
            t.need("and doesn't come straight back for another go", !back); t.need("and finds something else to do (" + a.routine.doing + ")", !a.routine.doing.isEmpty() && !a.routine.doing.startsWith("waiting for the")); t.cut(); g.ui.closeAll(); t.frames(30);

            // a resident's there first
            stand(f, 2.2f);
            a = rival(used, f, p, 1.2f, 0); t.need("another one", a != null); if (a == null) return;
            t.need("she's sent and gets there", life.send(a, p, f) && arrive(a, f)); had = stocked(stock); long cash = c.money.pocketOf(a.id);
            Option o = prompt(f, "smart"); System.out.println("    (smart) prompt with somebody on it: " + o);
            t.need("the player's told it's in use", o != null && !o.enabled() && "In use".equals(o.reason()));
            t.need("and can't barge in", !use(f, "smart") && g.ui.screen == null);
            n = 0; while (stocked(stock) == had && n++ < 240) t.frames(1); t.frames(20);
            t.need("one sale, one snack, her money (" + had + " to " + stocked(stock) + ")", stocked(stock) == had - 1 && c.money.pocketOf(a.id) < cash);

            // everything that can go wrong with whoever's on it
            for (String what : new String[]{"dies", "is arrested", "runs from a gun"}) {
                life.interrupt(a); a = rival(used, f, p, 1.2f, 0); t.need("one who " + what, a != null); if (a == null) return;
                boolean on = life.send(a, p, f) && arrive(a, f); t.need("on it before she " + what, on); if (!on) continue;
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
            t.need("hit halfway there: no screen, hands off, free", g.ui.screen == null && g.player.using(g.time) == 0 && !c.smart.holds(f));
            g.player.cs.lastHurt = -99;

            // shut while he's reaching for the glass
            CityChecks.atWork("jeweler"); Furniture box = at("jeweler/Jewelry case"); stand(box, .42f);
            boolean open = c.staffed(c.stores.get("jeweler")); t.need("the jeweler's open", open);
            if (open) {
                t.need("asks to see the rings", use(box, "smart")); t.frames(6);
                var staff = new java.util.ArrayList<Npc>(); var shop = DevCity.place("jeweler"); for (Npc q : g.npcs) if (q.alive && c.staffOf(c.stores.get("jeweler")).contains(q.id)) staff.add(q);
                float[] door = shop.point("door"); for (Npc q : staff) g.teleport(q, door[0], door[1], door[2]);
                boolean gone = !c.staffed(c.stores.get("jeweler")); t.need("then everybody serving walks out (" + staff.size() + ")", gone && !staff.isEmpty()); t.frames(60);
                t.need("no shopping in an empty shop", g.ui.screen == null && !c.smart.holds(box));
            }

            // saved with somebody's hand out and the money not paid, and loaded again
            stand(f, 2.2f); a = rival(used, f, p, 1.2f, 0); t.need("one for the save", a != null && life.send(a, p, f) && arrive(a, f)); if (a == null) return;
            had = stocked(stock); cash = c.money.pocketOf(a.id); long id = a.id; var file = java.nio.file.Path.of("build", "smart-rivals.json");
            t.need("saved and loaded mid-reach", new rpg.SaveSystem(g).save(file) && new rpg.SaveSystem(g).load(file)); t.frames(3);
            f = at("hospital/Vending machine"); stock = c.stores.get("vend_hospital");
            t.need("same stock, same money (" + had + ", " + stocked(stock) + "; $" + cash + ", $" + c.money.pocketOf(id) + ")", stocked(stock) == had && c.money.pocketOf(id) == cash);
            t.need("nobody's ghost has it", life.user(f, false) == null || life.user(f, false).alive); t.need("the player's hands are his own", g.player.using(g.time) == 0 && !c.smart.holds(f));
        } finally { g.player.cs.lastHurt = -99; c.smart.instant = true; g.reviewCam = null; g.ui.closeAll(); }
    }

    /** Turns are for people who mean to pay. */
    static void smartRobbed() {
        t.section("Smart objects: robbed with somebody stood there");
        ready(); CityChecksEvents.hour(13); c.enforcement.devWanted(0); c.smart.instant = false;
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
            t.need("hands on it (" + name + ", " + String.format(java.util.Locale.ROOT, "%.2f", off(n)) + " m off)", n.use != null && n.using(g.time) > .5f && off(n) < TOUCH); if (use == dark.ai.FixtureActivity.SNACK) for (int i = 0; i < 130; i++) { n.x = f.x - s * reach; n.z = f.z - k * reach; n.vx = n.vz = 0; t.frames(1); } film(f, 1.5f, 1.7f, 1.5f, "smart-town-" + name); g.ui.console.core.set("ai_disabled", "0");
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
        CityChecksEvents.bind(); CityChecksEvents.hour(13); c.enforcement.devWanted(0);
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
        CityChecksEvents.hour(11);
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
}
