package dark;

import astratto.bridge.NativeEngine;
import astratto.game.Game;
import astratto.platform.Input;
import astratto.platform.Window;
import dark.world.DevCity;
import java.util.HashMap;
import rpg.Preferences;
import rpg.render.Gfx;
import rpg.ui.Ui2D;

/** Run against a packaged game with CITY_ONLY=bedAnchors to initialize its test session.
 * No map replacements. Input edges go through the same CoverTap as the main loop. */
public final class StreetAudit {
    static void street(CityAcceptance t, String id) {
        var place = DevCity.place(id);
        var g = t.g;
        var p = new Preferences();
        var tap = new Preferences.CoverTap();
        var in = new Input();
        int key = p.keys.get(Preferences.Action.COVER);
        int floor = DevCity.FLOOR;
        for (int x = place.x0 + 2; x < place.x1 - 1; x++) {
            if (!g.vox.solid(x, floor, place.z0) || !g.vox.solid(x, floor + 1, place.z0)
                    || g.vox.solid(x, floor, place.z0 - 1) || g.vox.solid(x, floor, place.z0 - 2)) continue;
            t.at(x + 0.5f, floor, place.z0 - 1.65f, (float)Math.PI);
            t.frames(12);
            in.inject(key, true); in.endFrame();
            t.need(id + " waits for release", !tap.poll(p, in, 0.016f, false));
            in.inject(key, false); in.endFrame();
            if (tap.poll(p, in, 0.016f, false)) t.c.cover.toggle(g.player);
            for (int frame = 1; frame <= 90; frame++) {
                t.frames(1);
                if (id.equals("store") && frame <= 70 && frame % 3 == 1)
                    t.shot("attach-" + frame);
            }
            var wall = t.c.cover.spot;
            t.need(id + " attached to actual building face", wall != null && wall.cz() == place.z0 && !wall.low());
            t.shot("street-cover-" + id);
            if (wall != null) {
                float before = t.c.cover.along;
                g.controller.in.strafe = 1; t.frames(32); g.controller.in.strafe = 0;
                t.need(id + " slides along the wall", Math.abs(t.c.cover.along - before) > 0.15);
                t.need(id + " collision keeps player outside", g.player.z < place.z0);
                g.controller.in.jump = true; t.frames(1);
                t.need(id + " jump interrupts cover", !t.c.cover.active());
            }
            t.c.cover.cancel("audit reset");
            return;
        }
        t.need(id + " has a wall for the check", false);
    }

    static void inquiry(CityAcceptance t) {
        var g = t.g;
        var city = t.c;
        var plaza = CityChecksV12.plaza();
        t.at(plaza[0], DevCity.FLOOR, plaza[1], 0);
        var officer = CityChecks.npc("officer");
        g.ui.console.core.set("ai_ignore_player", "1");
        try {
            var minor = CityChecksV12.made("VANDALISM", g.player.x, g.player.z);
            city.enforcement.report(minor.id, "witness:" + dark.ai.Residents.id("lena"), city.me, (String)null, 0.8f, 0.8f);
            CityChecksV12.tick();
            t.need("single prior allegation opens an inquiry", minor.stars == 1);
            t.need("inquiry alone supplies no name", city.reportName(officer, city.me) == null);
            long initialReports = minor.reports.size();
            var previous = new HashMap<Long, float[]>();
            int minMoving = Integer.MAX_VALUE;
            for (int s = 0; s <= 40; s++) {
                t.run(1);
                int moving = 0;
                for (var n : g.npcs) {
                    if (!n.alive || !n.loaded || n.asleep()) continue;
                    var was = previous.put(n.id, new float[]{n.x, n.z});
                    if (was != null && Math.hypot(n.x - was[0], n.z - was[1]) > 0.2) moving++;
                }
                if (s > 0) minMoving = Math.min(minMoving, moving);
                if (s % 10 == 0) t.shot("inquiry-" + s);
            }
            t.need("movement in every sampled second, minimum " + minMoving, minMoving > 0);
            t.need("no new identifying testimony while invisible", minor.reports.stream().skip(initialReports).noneMatch(report -> report.suspect == city.me));
            t.need("no new verified identity during the invisible inquiry", city.reportName(officer, city.me) == null);
        } finally { g.ui.console.core.set("ai_ignore_player", "0"); }
    }

    /** Force sold-out counters, then exercise the real work-to-leisure rule at closing. */
    static void schedules(CityAcceptance test) {
        var g = test.g;
        var c = test.c;
        var stock = new HashMap<dark.econ.Stores.Line, Integer>();
        var shift = new java.util.ArrayList<rpg.ai.Npc>();
        for (String id : new String[]{"diner", "store", "storefront"}) {
            var store = c.stores.get(id);
            if (store == null) continue;
            for (var line : store.lines.values()) {
                stock.put(line, line.qty);
                line.qty = 0;
            }
        }
        try {
            for (String id : new String[]{"diner", "store"}) {
                var store = c.stores.get(id);
                var clerk = c.staffOf(store).stream().map(g::actor).filter(a -> a instanceof rpg.ai.Npc)
                        .map(a -> (rpg.ai.Npc)a).filter(n -> n.routine != null && id.equals(n.routine.postPlace)
                                && n.routine.onShift(g.state.hourOfDay())).findFirst().orElseThrow();
                shift.add(clerk);
                long cash = c.money.pocketOf(clerk.id), balance = c.ledger.balance(store.account);
                clerk.hunger = 0.94f;
                c.life.act(clerk, 1 / 60f);
                test.need(id + " sold out, hungry staff resume work", clerk.hunger < 0.55f
                        && clerk.routine.activity == dark.ai.Routine.Activity.WORK && clerk.routine.mealStore == null);
                test.need(id + " no fictitious sale", cash == c.money.pocketOf(clerk.id)
                        && balance == c.ledger.balance(store.account) && store.lines.values().stream().allMatch(l -> l.qty == 0));
            }
        } finally { stock.forEach((line, qty) -> line.qty = qty); }
        shift.sort(java.util.Comparator.comparingDouble(n -> n.routine.hours()[1]));
        for (var clerk : shift) {
            double end = clerk.routine.hours()[1];
            if (g.state.hourOfDay() < end) g.advanceTime((end - g.state.hourOfDay()) * 60 + 1, "closing time audit");
            clerk.hunger = 0.1f;
            c.life.act(clerk, 1 / 60f);
            test.need(clerk.name + " switches to leisure after shift", !clerk.routine.onShift(g.state.hourOfDay())
                    && clerk.routine.activity == dark.ai.Routine.Activity.LEISURE);
        }
    }

    /** The same endpoint is clear, occupied, then behind a solid obstruction. */
    static void routes(CityAcceptance test) throws ReflectiveOperationException {
        var g = test.g;
        var life = test.c.life;
        var actor = CityChecks.npc("grace");
        var place = DevCity.place("court");
        var at = place.point("hangout");
        float x = (float)Math.floor(at[0]) + 0.5f, z = (float)Math.floor(at[2]) + 0.5f;
        int floor = DevCity.FLOOR;
        test.at(x - 3, floor, z - 4, (float)Math.PI);
        g.teleport(actor, x, floor, z);
        var open = life.getClass().getDeclaredMethod("strollOpen", rpg.ai.Npc.class, float.class, float.class);
        open.setAccessible(true);
        float sign = 0;
        for (float side : new float[]{1, -1}) {
            if ((boolean)open.invoke(life, actor, x + side * 4, z)) { sign = side; break; }
        }
        if (!test.need("baseline walk has open destination", sign != 0)) return;
        float target = x + sign * 4;
        var blocker = CityChecks.npc("contact");
        float bx = blocker.x, by = blocker.y, bz = blocker.z;
        g.teleport(blocker, target, floor, z);
        test.need("occupied endpoint excluded", !(boolean)open.invoke(life, actor, target, z));
        g.teleport(blocker, bx, by, bz);
        g.setBlock((int)(x + 2 * sign), floor, (int)z, rpg.world.Blocks.STONE);
        test.frames(3);
        test.need("obstruction is committed in the voxel map", g.vox.solid((int)(x + 2 * sign), floor, (int)z));
        test.need("solid obstruction excluded", !(boolean)open.invoke(life, actor, target, z));
        g.setBlock((int)(x + 2 * sign), floor, (int)z, 0);
        test.frames(3);
        test.need("cleared route becomes usable again", (boolean)open.invoke(life, actor, target, z));
        // Saturate a local destination. Give a dozen walkers separate starting points.
        var crowd = g.npcs.stream().filter(n -> n.alive && n.loaded && n.routine != null && !n.watch()
                && !n.asleep() && n.seatFurniture == 0 && !n.reacting).limit(12).toList();
        var starts = new HashMap<Long, float[]>();
        for (int i = 0; i < crowd.size(); i++) {
            var n = crowd.get(i);
            var r = new dark.ai.Routine("walker" + i, "Walker", dark.ai.Routine.Schedule.IDLE,
                    place.id, "hangout", null, "calm", "");
            r.visitor = "LOCAL"; r.postX = x; r.postY = floor; r.postZ = z;
            n.routine = r; n.hunger = 0; n.nextThink = 0;
            g.teleport(n, x + (i % 4 - 1.5f), floor, z + (i / 4 - 1));
            starts.put(n.id, new float[]{n.x,n.z});
        }
        test.shot("crowd-start");
        var maximum = new HashMap<Long,Double>();
        for (int second = 0; second < 45; second++) {
            test.run(1);
            for (var n : crowd) {
                float[] point = starts.get(n.id);
                maximum.merge(n.id, Math.hypot(n.x - point[0], n.z - point[1]), Math::max);
            }
        }
        test.shot("crowd-end");
        int moved = 0;
        for (var n : crowd) {
            float[] point = starts.get(n.id);
            double end = Math.hypot(n.x - point[0], n.z - point[1]);
            if (maximum.get(n.id) > 0.75) moved++;
            if (end < 0.75) System.out.printf("    %s maximum %.2f, end %.2f, %s %s%n",
                    n.name, maximum.get(n.id), end, n.goal, n.lastOutcome);
        }
        test.need("twelve walkers have moved from their initial spaces (" + moved + ")", moved == 12);
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        if (!"bedAnchors".equals(System.getenv("CITY_ONLY"))) throw new IllegalArgumentException("Set CITY_ONLY=bedAnchors");
        rpg.audio.Sfx.warm();
        Window win = new Window();
        win.show = false;
        win.create("Street review", 1600, 900);
        NativeEngine.Config cfg = new NativeEngine.Config();
        cfg.audioDevice = false; cfg.deterministic = true;
        Game game = Game.create(cfg);
        game.activate(DevCity.build(game.engine()));
        Gfx gfx = new Gfx(game.engine(), win.width, win.height);
        Ui2D ui = new Ui2D(gfx.renderer());
        int result = 1;
        try {
            var test = new CityAcceptance(win, game, gfx, ui, args[0]);
            if (test.run() != 0) throw new AssertionError(test.failed);
            CityChecks.daytime();
            if (args.length > 1 && args[1].equals("schedules")) schedules(test);
            else if (args.length > 1 && args[1].equals("routes")) routes(test);
            else {
                for (var id : new String[]{"store", "police", "hospital"}) street(test, id);
                inquiry(test);
            }
            System.out.println("Street and startup checks: " + (test.checks - test.failed.size()) + "/" + test.checks);
            result = test.failed.isEmpty() ? 0 : 1;
        } finally { ui.free(); gfx.close(); game.close(); win.destroy(); }
        System.exit(result);
    }
}
