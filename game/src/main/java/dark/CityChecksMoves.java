package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.ai.Habits.Habit;
import dark.ai.People;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import rpg.actor.Actor;
import rpg.actor.Gait;
import rpg.ai.Npc;
import rpg.world.Blocks;

/** How the coppers and the crews carry themselves, and how a door gets put in. */
final class CityChecksMoves {
    private CityChecksMoves() {}
    private static final List<String> bad = new ArrayList<>();

    /** The same door three ways: the ram, a shell in the lock, a charge. */
    static void breachMoves() {
        t.section("Stress: putting a door in");
        CityChecksEvents.bind(); CityChecksEvents.hour(12);
        c.loadout.holsterHand(); c.klasp.aimHeld = false;
        g.ui.console.core.set("ai_ignore_player", "1");
        bad.clear();
        breach("ram", People.Kind.SWAT, null);
        breach("shotgun", People.Kind.SWAT, "pump_shotgun");
        breach("charge", People.Kind.SOLDIER, null);
        for (String b : bad) System.out.println("    (breach) fault: " + b);
        t.need("every way in moves clean (" + bad.size() + " don't)", bad.isEmpty());
        g.reviewCam = null;
    }

    private static void breach(String how, People.Kind kind, String gun) {
        String just = System.getenv("BREACH_ONLY"); if (just != null && !just.contains(how)) return;
        final int F = DevCity.FLOOR;
        int[] lot = CityChecksStress.openLot(18, 20);
        final int x0 = lot[0] + 5, z0 = lot[1] + 3;
        g.teleport(g.player, lot[0] + 1.5f, F, lot[1] + 17.5f); t.frames(40);
        List<int[]> placed = new ArrayList<>();
        java.util.function.BiConsumer<int[], Integer> put = (q, b) -> { int was = g.vox.block(q[0], q[1], q[2]); if (was != b) { placed.add(new int[]{q[0], q[1], q[2], was}); g.setBlock(q[0], q[1], q[2], b); } };
        g.plannedEdits = true;
        final int ddx = x0 + 3, ddz = z0 + 7;
        for (int x = lot[0]; x < lot[0] + 18; x++) for (int z = lot[1]; z < lot[1] + 20; z++) for (int y = F; y < F + 10; y++) {
            boolean in = x >= x0 && x < x0 + 8 && z >= z0 && z <= ddz, wall = in && (x == x0 || x == x0 + 7 || z == z0 || z == ddz);
            boolean door = z == ddz && (x == ddx || x == ddx + 1) && y < F + 2;
            put.accept(new int[]{x, y, z}, in && y == F + 3 ? Blocks.DARK_PLANKS : wall && y < F + 3 && !door ? Blocks.BRICK : Blocks.AIR);
        }
        var door = new rpg.objects.Door(g.state.newEntityId(), "house door", new int[][]{{ddx, ddz}, {ddx + 1, ddz}}, true, null, 40, 0, F);
        g.objects.add(door); door.spawn(g); g.objects.registerDoors();
        g.plannedEdits = false;
        t.frames(20);
        for (Npc o : g.npcs) if (o.alive && o.loaded && Math.hypot(o.x - ddx, o.z - ddz) < 22) g.teleport(o, 20 + (o.id % 30), F, 20);
        Npc perp = People.make(g, People.Kind.MAFIA, x0 + 5.5f, z0 + 2.5f, 0);
        perp.duty = null; perp.hostileToPlayer = false;
        List<Npc> team = new ArrayList<>();
        for (int i = 0; i < 4; i++) { Npc n = People.make(g, kind, ddx - 2 + i * 1.6f, ddz + 7.5f, 0); n.duty = null; n.hunt = null; team.add(n); }
        if (gun != null) CityChecksStress.kit(team.get(0), gun);
        t.frames(10);
        c.policeArms.fired(perp);
        for (Npc s : team) { g.ai.provoked(s, perp); s.provokedUntil = g.time + 200; s.cs.lastAttacker = perp.id; s.cs.lastHurt = g.time; c.policeArms.ready(s, perp); }
        float[] cam = {ddx - .9f, F + 3.0f, ddz + 4.6f, ddx + 1.1f, F + .95f, ddz + 1.3f};
        g.reviewCam = cam;
        t.drawAll = true;
        dark.law.Breaches.Breach b = null; Npc br = null; MotionQa.Track tr = null;
        boolean stacked = false, braced = false, free = false, looked = false; double hitAt = -1; float miss = 9, off = 9, from = 9, rose = 0, clear = 0; boolean bang = false; int shot = 0;
        double start = g.time; int lines = 0; var steps = new java.util.HashMap<Long, String>();
        float[] at = how.equals("ram") ? new float[]{.12f, .42f, .8f, 1.02f, 1.17f, 1.4f, 1.8f} : how.equals("shotgun") ? new float[]{.2f, .7f, .97f, 1.15f, 1.45f} : new float[]{.35f, .9f, 1.4f, 2.0f, 3.0f, 3.9f, 4.1f};
        while (g.time - start < 45) {
            c.apprehension.cases.values().removeIf(x -> x.suspect == perp.id);   // this one's about the door, not the paperwork
            for (Npc s : team) { if (s.duty != null) s.duty = null; }
            for (Npc s : team) if (s.alive && s.fightTarget != perp.id) { s.fightTarget = perp.id; s.goal = rpg.ai.Brain.Goal.FIGHT; }
            perp.fightTarget = 0; perp.cs.reload = 1;
            if (b == null || !b.open) { perp.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, x0 + 5.5f, z0 + 2.5f, 0, false, g.time + 5, "waiting for it"); }
            boolean was = door.open;
            t.frames(1);
            if (bang) { bang = false; t.shot("breach-charge-bang"); }
            if (b == null) b = c.breaches.byDoor.get(door.id);
            if (b == null) continue;
            for (Npc s : team) if (s.brace > .95f) braced = true;
            if (!b.open) for (Npc s : team) {
                String now = s.goal + "/" + (s.duty == null ? "-" : s.duty.kind) + " '" + s.lastOutcome + "'" + (b.stacked.contains(s.id) ? " stacked" : "") + (b.breacher == s.id ? " BREACHER called " + (b.calledAt >= 0) + " at it " + (b.actAt >= 0) : "") + (s.hunt == null ? "" : " hunt") + (g.time < s.ramUntil ? " ram" : "");
                if (!now.equals(steps.put(s.id, now)) && lines++ < 90) System.out.printf(Locale.ROOT, "      [breach] %.1fs %s: %s%n", g.time - start, s.name, now);
            }
            if (!stacked && b.stacked.size() >= 4) { stacked = true; t.frames(25); t.shot("breach-" + how + "-stack"); }
            if (br == null && b.actAt >= 0 && g.actor(b.breacher) instanceof Npc) {
                br = (Npc) g.actor(b.breacher); tr = t.motion.track("breach " + how, br, new MotionQa.Limits().pop(900).torso(.3f));
            }
            if (br == null) continue;
            double since = g.time - b.actAt; if (!b.open) rose = Math.max(rose, br.y - F);
            if (!how.equals("shotgun") && since > .3 && since < 1) free = !br.inHand(g.time);
            if (since > .5 && since < .6) looked = Math.abs(Math.IEEEremainder(br.yaw, Math.PI * 2)) < .3;
            if (!was && door.open) { hitAt = since; miss = Math.abs(br.ramNose[2] - (ddz + .5f)); off = Math.abs(br.x - (ddx + 1)); from = br.z - (ddz + .5f); clear = (float) Math.hypot(br.x - (ddx + 1), br.z - (ddz + .5f)); bang = how.equals("charge"); }
            // the door goes on the tick, the ram gets there on the frame that draws it
            if (hitAt >= 0 && since > hitAt && since < hitAt + .04) miss = Math.min(miss, Math.abs(br.ramNose[2] - (ddz + .5f)));
            if (shot < at.length && since >= at[shot]) t.shot("breach-" + how + "-" + ++shot);
            if (b.openedAt > 0 && g.time - b.openedAt > 3 && shot >= at.length) break;
        }
        t.drawAll = false;
        Actor.Entry e = how.equals("ram") ? Actor.Entry.RAM : how.equals("shotgun") ? Actor.Entry.SHOT : Actor.Entry.CHARGE;
        System.out.printf(Locale.ROOT, "    (breach) %s: how %s, opened %.2f s after starting, nose %.2f m from the door, %.2f m off the middle, stood %.2f m out, %.2f m from the middle of it%n", how, b == null ? "nothing" : b.how, hitAt, miss, off, from, clear);
        if (br == null) for (Npc s : team) System.out.printf(Locale.ROOT, "    (breach) %s%s: %s, '%s', %.2f m off, gun away %s, alive %s, hunting %s%n", s.name, b != null && b.breacher == s.id ? " (picked)" : "", s.goal, s.lastOutcome, s.distTo(ddx + 1, ddz + .5f), s.sheathed, s.alive, s.hunt != null);
        t.need(how + ": both boots on the ground (" + String.format(Locale.ROOT, "%.2f", rose) + " m up)", rose < .15f);
        t.need(how + ": the team stacks up", stacked);
        t.need(how + ": a hand on the shoulder in front", braced);
        t.need(how + ": somebody goes up and does it, square to the door", br != null && b.how.equals(how) && looked);
        t.need(how + ": the door goes when it's hit, not before (" + String.format(Locale.ROOT, "%.2f", hitAt) + " s)", hitAt >= e.contact - .02 && hitAt < e.contact + (how.equals("charge") ? 5.3 : .06));   // 2.3 to blow, up to 3 more while he gets out of the way
        if (how.equals("ram")) t.need("ram: the nose of it meets the door (" + String.format(Locale.ROOT, "%.2f", miss) + " m)", miss < .2f);
        if (!how.equals("shotgun")) t.need(how + ": the gun's away while both hands are busy", free);
        t.need(how + ": gun back out after", br != null && br.alive && br.inHand(g.time) && dark.item.CityItems.firearm(br.main()));
        if (tr != null) { var r = tr.report(); System.out.println("    (breach) " + r); if (!r.ok()) bad.add(how + " " + r.faults); }
        for (Npc s : team) { s.fightTarget = 0; s.provokedUntil = -1; g.ai.discard(s); }
        g.ai.discard(perp);
        g.plannedEdits = true;
        for (int k = placed.size() - 1; k >= 0; k--) { int[] q = placed.get(k); g.setBlock(q[0], q[1], q[2], q[3]); }
        g.plannedEdits = false;
        door.removed = true; t.frames(10);
    }

    static void copMoves() {
        t.section("Stress: what a copper does with his hands");
        habits(People.Kind.POLICE, Habit.BELT, Habit.FOLD, Habit.VEST, Habit.PARADE, Habit.HOLSTER, Habit.RADIO, Habit.NOTES, Habit.CAP, Habit.SCAN, Habit.SIGNAL, Habit.SHRUG);
        habits(People.Kind.SWAT, Habit.VEST, Habit.FOLD, Habit.CAP, Habit.MAGCHECK, Habit.SCAN, Habit.SIGNAL, Habit.RADIO);
        variety(People.Kind.POLICE, 5);
        variety(People.Kind.SWAT, 4);
    }

    /** Same three corners, same light, three crews: nobody should need the hoodie to tell them apart. */
    static void gangMoves() {
        t.section("Stress: three crews, three ways of standing about");
        habits(People.Kind.MAFIA, Habit.CUFFS, Habit.LAPEL, Habit.RING, Habit.PINCH, Habit.DARE, Habit.MOURN);
        habits(People.Kind.DEMONIOS, Habit.KNUCKLES, Habit.COLLAR, Habit.THUMB, Habit.ROLLNECK, Habit.DARE, Habit.MOURN);
        habits(People.Kind.KINFOLK, Habit.DUSTOFF, Habit.HANDRUB, Habit.HITCH, Habit.CHIN, Habit.DARE, Habit.MOURN);
        variety(People.Kind.MAFIA, 4); variety(People.Kind.DEMONIOS, 4); variety(People.Kind.KINFOLK, 4);
        gaits();
    }

    private static void habits(People.Kind kind, Habit... all) {
        String who = kind.name().toLowerCase(Locale.ROOT);
        g.ui.console.core.set("ai_disabled", "1");
        CityChecksEvents.hour(12);
        bad.clear(); t.drawAll = true;
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        float[] at = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 6);
        g.teleport(g.player, at[0] + 5, DevCity.FLOOR, at[1] - 7);
        Npc n = People.make(g, kind, at[0], at[1], 0);
        n.duty = null; n.hostileToPlayer = false; n.yaw = n.wantYaw = 0;
        t.frames(60);
        if (kind == People.Kind.SWAT) n.habitNext = g.time + 999;
        for (Habit h : all) {
            if (h == Habit.MAGCHECK) { c.policeArms.keepOut.add(n.id); c.policeArms.shoulder(n); t.frames(60); }
            for (int i = 0; i < 40; i++) { n.yaw = n.wantYaw = 0; t.frames(1); }
            g.reviewCam = new float[]{n.x - 1.0f, n.y + 1.35f, n.z - 2.5f, n.x, n.y + 1.0f, n.z};
            var tr = t.motion.track(who + " " + h.name().toLowerCase(Locale.ROOT), n, new MotionQa.Limits().torso(.25f));
            n.habit = h; n.habitAt = g.time; n.habitNext = g.time + 999;
            boolean kept = true;
            int frames = Math.round(Math.min(h.seconds, 5.6f) * 60), snap = Math.round(frames * .42f);
            for (int f = 0; f < frames; f++) { n.yaw = n.wantYaw = 0; t.frames(1); if (f == snap) { kept = n.habit == h; t.shot("moves-" + who + "-" + h.name().toLowerCase(Locale.ROOT)); } }
            var r = tr.report();
            System.out.println("    (moves) " + r);
            if (!r.ok()) bad.add(who + " " + h + " " + r.faults);
            if (!kept) bad.add(who + " " + h + " cut short");
            n.habit = null;
            c.policeArms.keepOut.remove(n.id);
        }
        t.drawAll = false; g.reviewCam = null;
        for (String b : bad) System.out.println("    (moves) fault: " + b);
        t.need(who + ": " + all.length + " habits, none of them broken (" + bad.size() + " are)", bad.isEmpty());
        g.ai.discard(n);
        g.ui.console.core.set("ai_disabled", "0");
    }

    /** Left alone on a corner, what do they get up to? */
    private static void variety(People.Kind kind, int least) {
        g.ui.console.core.set("ai_disabled", "1");
        float[] at = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 9, 5);
        List<Npc> all = new ArrayList<>();
        for (int i = 0; i < 6; i++) { Npc n = People.make(g, kind, at[0] + i * 1.5f, at[1], 0); n.duty = null; n.hostileToPlayer = false; all.add(n); }
        java.util.EnumMap<Habit, Integer> seen = new java.util.EnumMap<>(Habit.class);
        java.util.Map<Long, Double> last = new java.util.HashMap<>();
        double end = g.time + 60;
        while (g.time < end) {
            t.frames(1); c.life.habits.update();   // brains off so nobody wanders, fidgeting still on
            for (Npc n : all) if (n.habit != null && !Double.valueOf(n.habitAt).equals(last.get(n.id))) { last.put(n.id, n.habitAt); seen.merge(n.habit, 1, Integer::sum); }
        }
        System.out.println("    (moves) six " + kind + " over a minute: " + seen);
        t.need(kind.name().toLowerCase(Locale.ROOT) + ": left alone they find things to do (" + seen.size() + " kinds)", seen.size() >= least);
        for (Npc n : all) g.ai.discard(n);
        g.ui.console.core.set("ai_disabled", "0");
    }

    static void gaits() {
        g.ui.console.core.set("ai_disabled", "1");
        CityChecksEvents.hour(12);
        c.loadout.holsterHand();
        boolean unseen = g.ui.console.invisible; g.ui.console.invisible = false;   // nobody can review a ghost
        float[] at = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 3, 22);
        bad.clear();
        for (Gait.Style s : new Gait.Style[]{Gait.Style.MAFIA, Gait.Style.DEMONIOS, Gait.Style.KINFOLK}) for (boolean run : new boolean[]{false, true}) {
            var p = g.player; String name = s.name().toLowerCase(Locale.ROOT) + (run ? "-run" : "-walk");
            p.gaitStyle = s;
            t.at(at[0] + 1, DevCity.FLOOR, at[1] + .5f, (float) Math.PI); t.frames(20);
            var tr = t.motion.track(name, p, new MotionQa.Limits());
            for (int i = 0; i < 130; i++) {
                g.controller.in.forward = 1; g.controller.in.sprint = run;
                g.reviewCam = new float[]{p.x + 2.4f, p.y + 1.2f, p.z + 1.9f, p.x, p.y + .9f, p.z};
                t.frames(1);
            }
            var r = tr.report(); System.out.println("    (moves) " + r); if (!r.ok()) bad.add(name + " " + r.faults);
            // pictures once the measuring's done: every one draws him an extra time, and that reads as a snapped knee
            for (int i = 0; i < 18; i++) {
                g.reviewCam = new float[]{p.x + 2.4f, p.y + 1.2f, p.z + 1.9f, p.x, p.y + .9f, p.z};
                t.frames(1);
                if (i % 6 == 0) t.shot("gait-" + name + "-" + i / 6);
            }
            g.controller.in.forward = 0; g.controller.in.sprint = false;
            t.frames(15);
        }
        g.player.gaitStyle = Gait.Style.CIVILIAN; g.reviewCam = null; g.ui.console.invisible = unseen;
        for (String b : bad) System.out.println("    (moves) fault: " + b);
        t.need("all three walk and run clean (" + bad.size() + " don't)", bad.isEmpty());
        g.ui.console.core.set("ai_disabled", "0");
    }

    /** The town after dark: dusk, the dead of night, and wet. Pictures to tune the light by, not a pass mark for it. */
    static void nightScenes() {
        t.section("Stress: the town after dark");
        g.ui.console.core.set("ai_ignore_player", "1");
        c.loadout.holsterHand();
        String[] where = {"police", "diner", "gunstore", "plaza", "clubhouse", "court", "alley"};
        int shots = 0;
        for (double hour : new double[]{19.6, 23}) {
            CityChecksEvents.hour(hour);
            for (String w : where) { if (outside(w, "night-" + (hour < 20 ? "dusk" : "late") + "-" + w)) shots++; }
        }
        for (String w : new String[]{"store", "clubhouse", "diner", "police"}) {
            var p = DevCity.place(w);
            if (inside(p, "night-inside-" + w)) shots++;
        }
        g.weatherSystem.force("Rain", g.player.x, g.player.z, 3); for (int i = 0; i < 6; i++) t.frames(60);
        for (String w : new String[]{"diner", "plaza"}) if (outside(w, "night-rain-" + w)) shots++;
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3); t.frames(120);
        // people by street light: a face, a gun going off, a torch on somebody
        CityChecksEvents.hour(23);
        float[] at = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 6);
        g.teleport(g.player, at[0] + 4, DevCity.FLOOR, at[1] - 5); g.ui.console.core.set("ai_disabled", "1");
        People.Kind[] kinds = {People.Kind.KINFOLK, People.Kind.DEMONIOS, People.Kind.MAFIA, People.Kind.POLICE};
        List<Npc> row = new ArrayList<>();
        for (int i = 0; i < kinds.length; i++) { Npc n = People.make(g, kinds[i], at[0] + 2.1f - i * 1.4f, at[1], 0); n.duty = null; n.hostileToPlayer = false; n.yaw = n.wantYaw = 0; row.add(n); }
        for (int i = 0; i < 60; i++) { for (Npc n : row) n.yaw = n.wantYaw = 0; t.frames(1); }
        g.reviewCam = new float[]{at[0], DevCity.FLOOR + 1.5f, at[1] - 4.2f, at[0], DevCity.FLOOR + 1.0f, at[1]}; settle(); t.shot("night-faces"); shots++;
        Npc cop = row.get(3);
        c.policeArms.keepOut.add(cop.id); c.policeArms.shoulder(cop); t.frames(60);
        cop.yaw = cop.wantYaw = (float) (-Math.PI / 2 + .35); cop.aimYaw = cop.yaw; cop.cs.aim = 1; t.frames(20); cop.cs.aim = 1;
        g.reviewCam = new float[]{cop.x - 1.5f, DevCity.FLOOR + 1.6f, cop.z - 3.2f, cop.x + 2, DevCity.FLOOR + 1.0f, cop.z}; settle(); t.shot("night-torch"); shots++;
        cop.cs.aim = 1; cop.yaw = cop.wantYaw = -.6f; t.frames(12); cop.cs.aim = 1; g.combat.shootCrossbow(cop, cop.yaw, .1f);   // (away from the row: he won't fire past them, bless him)
        t.drawAll = true; t.frames(1); t.shot("night-muzzle"); t.drawAll = false; shots++;
        for (Npc n : row) g.ai.discard(n);
        c.policeArms.keepOut.remove(cop.id);
        g.reviewCam = null; g.ui.console.core.set("ai_disabled", "0");
        CityChecksEvents.hour(12);
        t.need("the town was photographed after dark (" + shots + " pictures)", shots >= 18);
    }
    /** From one corner of the room to the far end of it. In the room, mind. Not the car park. */
    private static boolean inside(DevCity.Place p, String shot) {
        int F = DevCity.FLOOR; List<int[]> open = new ArrayList<>();
        for (int x = p.x0 + 1; x < p.x1; x++) for (int z = p.z0 + 1; z < p.z1; z++) {
            boolean ok = g.vox.solid(x, F - 1, z) && !g.vox.sight(x + .5f, F + 1.6f, z + .5f, x + .5f, F + 14, z + .5f);
            for (int y = F; y < F + 3 && ok; y++) ok = !g.vox.solid(x, y, z);
            if (ok) open.add(new int[]{x, z});
        }
        int[] from = null, to = null; double far = 0;
        for (int i = 0; i < open.size(); i += 1 + open.size() / 120) for (int j = 0; j < open.size(); j += 1 + open.size() / 120) {
            int[] a = open.get(i), b = open.get(j); double d = Math.hypot(a[0] - b[0], a[1] - b[1]);
            if (d > far && d < 22 && g.vox.clear(a[0] + .5f, F + 1.9f, a[1] + .5f, b[0] + .5f, F + 1.1f, b[1] + .5f)) { far = d; from = a; to = b; }
        }
        if (from == null) { System.out.println("    (night) no room to stand in at " + p.id); return false; }
        g.teleport(g.player, to[0] + .5f, F, to[1] + .5f); t.frames(40);
        g.reviewCam = new float[]{from[0] + .5f, F + 2.0f, from[1] + .5f, to[0] + .5f, F + 1.1f, to[1] + .5f};
        settle(); t.shot(shot); g.reviewCam = null;
        return true;
    }
    private static void settle() { for (int i = 0; i < 70; i++) t.draw(); }
    private static boolean outside(String id, String shot) {
        var p = DevCity.place(id);
        if (p == null) return false;
        float[] s = CityChecks005.clearSpot(p.cx(), p.z1 + 9, 1, 1);
        g.teleport(g.player, s[0], DevCity.FLOOR, s[1]); t.frames(40);
        g.reviewCam = new float[]{s[0] + 2, DevCity.FLOOR + 2.1f, s[1] + 1, p.cx(), DevCity.FLOOR + 1.9f, p.z1};
        settle(); t.shot(shot); g.reviewCam = null;
        return true;
    }
}
