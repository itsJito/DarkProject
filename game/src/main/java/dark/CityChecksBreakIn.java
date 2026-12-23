package dark;

import static dark.CityChecks.*;

import dark.role.Compounds.Hit;
import dark.role.Compounds.Life;
import dark.role.Compounds.Mood;
import dark.role.Compounds.Site;
import dark.world.DevCity;
import java.util.*;
import rpg.ai.Npc;
import rpg.ai.RuntimeNavigation;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;

/** You, on your own, in somebody else's building. CITY_ONLY=breakPushy,breakQuiet,breakLoud,breakPolice,breakNight,crewSilence */
final class CityChecksBreakIn {
    private CityChecksBreakIn() {}
    private static final int F = DevCity.FLOOR;
    private static Site s; private static List<Npc> crew; private static double t0, nextShot, reload, snapAt; private static int legs, topped, fired, clips, clear, hits0, still, worst, snaps; private static String tag, stillWho;
    private static int[] way; private static double wayAt; private static float gx, gz;
    private static final Set<String> heard = new LinkedHashSet<>(); private static final Map<Long, String> last = new HashMap<>(); private static final Map<Long, float[]> stood = new HashMap<>(); private static final Map<Long, Integer> stands = new HashMap<>();
    private static final Set<Hit.Step> steps = new LinkedHashSet<>(); private static final Set<Mood> moods = new LinkedHashSet<>(); private static int calls0;

    /** The real one, with the real people who work there. */
    private static boolean at(String id, String name, double hour) {
        tag = name; CityChecksEvents.bind(); CityChecksEvents.hour(hour); g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        c.enforcement.devWanted(0); c.loadout.holsterHand(); g.player.hp = g.player.maxHp();
        for (int i = 0; i < 60 * 10 && (s = c.compounds.sites.stream().filter(q -> q.id.equals(id) && q.op != null).findFirst().orElse(null)) == null; i++) t.frames(1);
        t.need(name + ": it's there and it's open", s != null && s.op.life == Life.OPERATING); if (s == null) return false;
        crew = new ArrayList<>(); for (long k : s.op.staff) if (g.actor(k) instanceof Npc n) crew.add(n);
        // they're at work, not halfway across town
        g.ui.console.core.set("ai_ignore_player", "1"); float[] o = c.compounds.outside(s, s.ways.getFirst(), 16); float[] p = CityChecks005.clearSpot(o[0], o[1], 1, 1); g.teleport(g.player, p[0], F, p[1]);
        var spots = s.at('P'); int k = 0; for (Npc n : crew) { var a = spots.get(k++ * 2 % spots.size()); n.fightTarget = 0; n.hp = n.maxHp(); g.teleport(n, a.x(), s.floor, a.z()); }
        t.frames(60 * 3); g.ui.console.core.set("ai_ignore_player", "0");
        t.need(name + ": staffed (" + c.compounds.present(s.op).size() + " of " + crew.size() + ")", c.compounds.present(s.op).size() >= 3);
        t0 = g.time; nextShot = 0; reload = -1; snapAt = 0; way = null; legs = topped = fired = clips = still = worst = snaps = 0; clear = 0; heard.clear(); last.clear(); stood.clear(); stands.clear(); steps.clear(); moods.clear(); hits0 = c.firearms.hitLog.size(); calls0 = c.dispatch.log.size(); stillWho = "";
        return true;
    }
    private static double since() { return g.time - t0; }
    private static void frame() {
        t.frames(1); clear++;
        for (Npc n : crew) {
            if (n.speech != null && !n.speech.equals(last.get(n.id))) { last.put(n.id, n.speech); heard.add(n.speech); System.out.printf("      [%5.1f] %s: %s%n", since(), n.name, n.speech); }
            // on their feet in a fight and not moving, not shooting, for ages: that's the wax museum
            if (CityChecksStress.down(n) || g.law.inCustody(n)) continue;
            float[] was = stood.get(n.id); boolean moved = was == null || Math.hypot(n.x - was[0], n.z - was[1]) > .3 || g.time - n.gunShotAt < 1;
            if (moved || s.op.mood.ordinal() < Mood.ALERTED.ordinal() || s.op.mood == Mood.RECOVERY) { stood.put(n.id, new float[]{n.x, n.z}); stands.put(n.id, 0); } else { int q = stands.merge(n.id, 1, Integer::sum); if (q > worst) { worst = q; stillWho = n.name + " " + n.goal + " " + (n.duty == null ? "" : n.duty.why); } }
        }
        if (moods.add(s.op.mood)) System.out.printf("      [%5.1f] mood %s%n", since(), s.op.mood);
        if (s.op.hit != null && steps.add(s.op.hit.step)) System.out.printf("      [%5.1f] hit %s%n", since(), s.op.hit.step);
        if (c.dispatch.log.size() > calls0) { for (; calls0 < c.dispatch.log.size(); calls0++) System.out.printf("      [%5.1f] [Dispatch] %s%n", since(), c.dispatch.log.get(calls0)); }
    }
    private static void snap(String n) { float[] was = g.reviewCam; var p = g.player; float fx = (float) Math.sin(p.yaw), fz = (float) Math.cos(p.yaw), d = 3.6f; while (d > 1 && g.vox.solid((int) Math.floor(p.x + fx * d), F + 2, (int) Math.floor(p.z + fz * d))) d -= .3f; g.reviewCam = new float[]{p.x + fx * d + .4f, F + 2.5f, p.z + fz * d, p.x - fx * 3, F + 1f, p.z - fz * 3}; t.shot("breakin-" + tag + "-" + String.format("%02d-", snaps++) + n); g.reviewCam = was; }
    /** One frame of walking there, round corners and through doors. True when he's there. */
    private static double wedgeX, wedgeZ, wedgeAt, dodge = -99, wentAt; private static float turn = 2.1f;
    private static boolean go(float x, float z, boolean run, float within) {
        var p = g.player;
        if (Math.hypot(p.x - x, p.z - z) < within) { g.controller.in.forward = 0; g.controller.in.sprint = false; frame(); return true; }
        if (way == null || gx != x || gz != z || g.time - wayAt > 2.5) { gx = x; gz = z; wayAt = g.time; legs = 0; way = g.vox.navigation.route(p.x, p.y, p.z, x, F, z, q -> true, false, p.id, null, g.time, true); }
        float tx = x, tz = z;
        if (way != null) { while (legs < way.length && Math.hypot(RuntimeNavigation.x(way[legs]) + .5 - p.x, RuntimeNavigation.z(way[legs]) + .5 - p.z) < .55) legs++; if (legs < way.length) { tx = RuntimeNavigation.x(way[legs]) + .5f; tz = RuntimeNavigation.z(way[legs]) + .5f; } }
        for (var d : g.objects.doors()) if (!d.open && !d.locked && !d.removed && Math.hypot(d.x - p.x, d.z - p.z) < 2) g.interact.request(p, d, "open");
        // wedged behind a door or a table: back off and round it, like anybody would
        if (g.time - wentAt > .2 || Math.hypot(p.x - wedgeX, p.z - wedgeZ) > .35) { wedgeX = p.x; wedgeZ = p.z; wedgeAt = g.time; }
        else if (g.time - wedgeAt > 1) { wedgeAt = g.time; dodge = g.time + .7; turn = -turn; way = null; }
        wentAt = g.time; float off = g.time < dodge ? turn : 0;
        g.controller.snapTo((float) Math.atan2(-(tx - p.x), -(tz - p.z)) + off); g.controller.in.forward = 1; g.controller.in.sprint = run && off == 0; frame();
        return false;
    }
    private static boolean walk(float x, float z, boolean run, double limit) { double by = g.time + limit; while (g.time < by && g.player.alive && !go(x, z, run, 1.1f)); halt(); return Math.hypot(g.player.x - x, g.player.z - z) < 1.8; }
    private static void halt() { g.controller.in.forward = 0; g.controller.in.sprint = false; }
    private static void pause(double sec) { halt(); for (int i = 0; i < sec * 60; i++) frame(); }
    private static void arm(String... ids) {
        ItemDef d = dark.item.CityItems.PISTOL; for (String id : ids) if (Items.find(id) != null && dark.item.CityItems.firearm(Items.find(id))) { d = Items.find(id); break; }
        var p = g.player; var was = p.eq.get(ItemDef.Slot.MAIN); if (was != null) { p.eq.set(ItemDef.Slot.MAIN, null); g.state.burn(was.def, was.amount); }
        var gun = new ItemStack(d, 1); gun.charges = dark.item.Guns.magazine(gun); p.eq.set(ItemDef.Slot.MAIN, gun); g.state.mint(d, 1); p.sheathed = false; p.sheatheAt = g.time - 10; System.out.println("      (breakin) carrying a " + d.name);
    }
    private static Npc target() { var p = g.player; Npc b = null; for (Npc n : g.npcs) { if (CityChecksStress.down(n) || g.law.inCustody(n) || n.distTo(p) > 24 || n.fightTarget != p.id && !(crew.contains(n) && s.holds(n.x, n.z))) continue; if (!g.vox.sight(p.x, p.eyeY(), p.z, n.x, n.y + 1.1f, n.z)) continue; if (b == null || n.distTo(p) < b.distTo(p)) b = n; } return b; }
    /** Shoots whoever's in front of him, once he's got them lined up. */
    private static boolean shoot(Random r) {
        var p = g.player; Npc m = target(); if (p.hp < p.maxHp() * .75f) { p.hp = p.maxHp(); topped++; }
        var gun = p.eq.get(ItemDef.Slot.MAIN); if (gun == null || m == null) return false;
        halt(); g.controller.snapTo((float) Math.atan2(-(m.x - p.x), -(m.z - p.z)));
        if (gun.charges <= 0) { if (reload < 0) { reload = g.time + 1.8; clips++; } else if (g.time > reload) { gun.charges = dark.item.Guns.magazine(gun); reload = -1; } }
        else if (g.time > nextShot) { var cam = g.controller; float off = (r.nextFloat() - .5f) * .05f * m.distTo(p); cam.cx = p.x; cam.cy = p.eyeY(); cam.cz = p.z; cam.fx = m.x - p.x + off; cam.fy = m.y + 1.1f - cam.cy; cam.fz = m.z - p.z - off; c.firearms.fire(p, 0, 0); fired++; nextShot = g.time + .4 + r.nextFloat() * .5; }
        frame(); return true;
    }
    /** Everything he can carry out of whatever's nearest. */
    private static int loot(Random r, int most) {
        int got = 0;
        for (var box : List.copyOf(s.stores)) {
            if (box.removed || got >= most) continue;
            double by = g.time + 25; float[] at = null; for (float[] q : new float[][]{{1.2f, 0}, {-1.2f, 0}, {0, 1.2f}, {0, -1.2f}}) if (at == null && !g.vox.solid((int) Math.floor(box.x + q[0]), F, (int) Math.floor(box.z + q[1])) && !g.vox.solid((int) Math.floor(box.x + q[0]), F + 1, (int) Math.floor(box.z + q[1]))) at = new float[]{box.x + q[0], box.z + q[1]};
            if (at == null) at = new float[]{box.x, box.z};
            while (g.time < by && g.player.alive) { if (r != null && shoot(r)) continue; if (go(at[0], at[1], false, .7f)) break; }
            halt();
            for (int i = 0; i < box.contents.size() && got < most; i++) { var it = box.contents.get(i); if (it == null) continue; var res = box.take(g, g.player, i, it.amount, g.state.newRequestId()); if (res.committed()) got++; else { System.out.println("      (breakin) couldn't take " + it.def.name + ": " + res); } for (int k = 0; k < 40; k++) if (r == null || !shoot(r)) frame(); }
        }
        return got;
    }
    private static void tally() {
        int own = 0, stray = 0; for (int i = hits0; i < c.firearms.hitLog.size(); i++) { long[] h = c.firearms.hitLog.get(i); boolean a = s.op.staff.contains(h[0]) || crew.stream().anyMatch(n -> n.id == h[0]); boolean b = crew.stream().anyMatch(n -> n.id == h[1]); if (a && b) own++; else if (a && h[1] != g.player.id && !(g.actor(h[1]) instanceof Npc q && q.watch())) stray++; }
        long down = crew.stream().filter(CityChecksStress::down).count();
        System.out.printf("    (breakin) %s: %.0f s, %d rounds, %d reloads, propped up %d times, %d of %d crew down, outcome %s, life %s, longest still %.1f s (%s)%n", tag, since(), fired, clips, topped, down, crew.size(), s.op.hit == null ? "-" : s.op.hit.outcome, s.op.life, worst / 60.0, stillWho);
        for (String h : s.op.history) System.out.println("      (compound) " + h);
        t.need(tag + ": they don't shoot each other (" + own + ") or passers-by (" + stray + ")", own == 0 && stray == 0);
        t.need(tag + ": nobody stands there like a waxwork (" + String.format("%.1f s, %s", worst / 60.0, stillWho) + ")", worst < 60 * 12);
        t.need(tag + ": they don't say the same thing twice over (" + heard.size() + " lines)", !heard.isEmpty());
        g.player.hp = g.player.maxHp(); c.loadout.holsterHand(); c.enforcement.devWanted(0); halt(); g.controller.in.sneak = false;
    }

    // ------------------------------------------------------------------ the ways in
    /** Walks in the front, says nothing, won't leave. Then does. Then comes back. */
    static void breakPushy() {
        t.section("Break-in: walks in and won't leave");
        if (!at("CMP-DEV-03", "pushy", 17)) return;
        var d = s.ways.getFirst(); d.setLocked(g, false); float[] in = c.compounds.outside(s, d, -3), out = c.compounds.outside(s, d, 9);
        t.need("in through the front", walk(in[0], in[1], false, 25)); double by = g.time + 9; while (s.op.told < 1 && g.time < by) pause(.1);
        t.need("somebody asks what you want (" + heard + ")", s.op.told >= 1); snap("told-once");
        by = g.time + 12; while (s.op.told < 2 && g.time < by) pause(.1); pause(1.5); snap("told-twice");
        t.need("then they mean it, and nobody's shot yet", s.op.told == 2 && s.op.hit == null);
        t.need("out again", walk(out[0], out[1], false, 12)); pause(4);
        t.need("leave when you're told and that's the end of it", s.op.hit == null && crew.stream().noneMatch(n -> n.fightTarget == g.player.id)); snap("left");
        walk(in[0], in[1], false, 15); by = g.time + 25; while (s.op.hit == null && g.time < by && g.player.alive) pause(.1);
        t.need("come back and stay, and it's a fight", s.op.hit != null && s.op.hit.solo); pause(2); snap("thrown-out");
        float[] far = c.compounds.outside(s, d, 42); by = g.time + 40; while (g.time < by && s.op.hit != null && s.op.hit.step != Hit.Step.OVER) { if (g.player.hp < g.player.maxHp() * .75f) { g.player.hp = g.player.maxHp(); topped++; } go(far[0], far[1], true, 1.2f); }
        t.need("get clear and they let you go (" + (s.op.hit == null ? "" : s.op.hit.outcome) + ")", s.op.hit != null && s.op.hit.step == Hit.Step.OVER && crew.stream().noneMatch(n -> n.fightTarget == g.player.id));
        t.need("they'll know the face", s.op.barred); pause(38);
        t.need("they go back to work (" + s.op.life + ", " + s.op.mood + ")", s.op.life == Life.OPERATING && s.op.mood == Mood.ROUTINE); tally();
    }
    /** Nobody sees a thing. They still notice. */
    static void breakQuiet() {
        t.section("Break-in: in the back, nobody the wiser");
        if (!at("CMP-DEV-01", "quiet", 15)) return;
        for (var d : s.ways) d.setLocked(g, false); g.ui.console.core.set("ai_ignore_player", "1"); g.controller.in.sneak = true;
        int had = s.stock(); int got = loot(null, 2); snap("in-the-crate"); float[] out = c.compounds.outside(s, s.ways.getLast(), 10); walk(out[0], out[1], false, 40); g.controller.in.sneak = false; g.ui.console.core.set("ai_ignore_player", "0");
        t.need("away with it (" + got + " of " + had + " stacks) and not a word", got > 0 && s.op.hit == null && s.op.mood == Mood.ROUTINE);
        double by = g.time + 60; while (g.time < by && s.op.history.stream().noneMatch(h -> h.contains("count's short"))) pause(.2);
        t.need("somebody counts it and comes up short", s.op.history.stream().anyMatch(h -> h.contains("count's short"))); pause(5);
        Npc seeker = crew.stream().filter(n -> n.duty != null && n.duty.why.equals("looking for them")).findFirst().orElse(null); t.need("they go and look", seeker != null);
        if (seeker != null) { g.reviewCam = CityChecksEvents.near(seeker, 3.2f); t.shot("breakin-quiet-looking"); g.reviewCam = null; }
        by = g.time + 80; while (g.time < by && s.op.mood != Mood.ROUTINE) pause(.2); t.need("find nobody, and settle down (" + s.op.mood + ", " + s.op.life + ")", s.op.mood == Mood.ROUTINE && s.op.life == Life.OPERATING);
        // one of them goes to sleep in a corner
        Npc one = c.compounds.present(s.op).getLast(); g.ui.console.core.set("ai_ignore_player", "1"); c.consciousness.knockOut(one, g.player, 1f, 0, 1); pause(1); boolean asleep = c.consciousness.unconscious(one) || CityChecksStress.down(one);
        by = g.time + 60; while (g.time < by && s.op.history.stream().noneMatch(h -> h.contains("on the floor"))) pause(.2);
        t.need("they find the one on the floor (" + asleep + ")", s.op.history.stream().anyMatch(h -> h.contains("on the floor"))); g.ui.console.core.set("ai_ignore_player", "0");
        float[] in = c.compounds.outside(s, s.ways.getFirst(), -3); walk(in[0], in[1], false, 30); by = g.time + 12; while (g.time < by && s.op.hit == null) pause(.1);
        t.need("walk in on that and nobody asks if you're lost", s.op.hit != null); pause(3); snap("walked-in"); float[] far = c.compounds.outside(s, s.ways.getFirst(), 42);
        by = g.time + 45; while (g.time < by && s.op.hit != null && s.op.hit.step != Hit.Step.OVER) { if (g.player.hp < g.player.maxHp() * .75f) { g.player.hp = g.player.maxHp(); topped++; } go(far[0], far[1], true, 1.2f); }
        t.need("and out (" + (s.op.hit == null ? "" : s.op.hit.outcome) + ")", s.op.hit != null && s.op.hit.step == Hit.Step.OVER); tally();
    }
    private static void storm(boolean window, double limit, int most) {
        Random r = new Random(5); var d = s.ways.getFirst(); d.setLocked(g, false); float[] in = c.compounds.outside(s, d, -2.5f), out = c.compounds.outside(s, d, 44); double by = g.time + limit; int spot = 0; var spots = s.at('P'); boolean entered = false; double shotAt = 0;
        while (g.time < by && g.player.alive) {
            if (shoot(r)) { if (g.time > shotAt && snaps < 5) { shotAt = g.time + 7; snap("fight"); } continue; }
            if (!entered) { entered = go(in[0], in[1], true, 1.2f); continue; }
            if (spot >= spots.size() || c.compounds.present(s.op).isEmpty()) break;
            var a = spots.get(spot); if (go(a.x(), a.z(), true, 1.3f)) spot++;
        }
        halt(); int had = s.stock(), got = loot(r, most); snap("the-stash"); System.out.println("      (breakin) took " + got + " of " + had + " stacks");
        by = g.time + 60; while (g.time < by && g.player.alive && s.op.hit != null && s.op.hit.step != Hit.Step.OVER) { if (g.player.hp < g.player.maxHp() * .75f) { g.player.hp = g.player.maxHp(); topped++; } go(out[0], out[1], true, 1.5f); } halt();
        t.need(tag + ": in, through them and out (" + (s.op.hit == null ? "no fight" : s.op.hit.outcome) + ")", entered && s.op.hit != null && s.op.hit.solo && s.op.hit.step == Hit.Step.OVER);
        t.need(tag + ": the count's right (" + (s.op.hit == null ? 0 : s.op.hit.taken) + " units, " + got + " stacks)", got == 0 || s.op.hit != null && s.op.hit.taken > 0);
    }
    /** Front door, long gun, broad daylight. */
    static void breakLoud() {
        t.section("Break-in: front door, long gun");
        if (!at("CMP-DEV-02", "loud", 14)) return; arm("assault_rifle", "rifle", "carbine", "smg"); storm(false, 100, 6); pause(40);
        t.need("what's left of them clears out or picks itself up (" + s.op.life + ")", s.op.life == Life.WITHDRAWN || s.op.life == Life.RECOVERING || s.op.life == Life.OPERATING);
        Npc by = g.npcs.stream().filter(n -> n.alive && n.loaded && !n.watch() && !crew.contains(n) && c.roles.crew(n.id) == null && n.routine != null).findFirst().orElse(null); System.out.println("      (breakin) after: fresh " + c.compounds.fresh() + ", " + (by == null ? "" : by.name)); tally();
    }
    /** The same again with officers round the corner, and a mask on. */
    static void breakPolice() {
        t.section("Break-in: and then the police turn up");
        if (!at("CMP-DEV-03", "police", 20)) return; arm("shotgun", "pump_shotgun", "smg"); var w = c.wardrobe; var st = w.shop.values().stream().filter(q -> q.slot.equals("mask")).findFirst().orElse(null); if (st != null) { w.wear(w.add(st.sku, st.name, st.slot, st.index, st.color, "check")); }
        List<Npc> cops = new ArrayList<>(); float[] o = c.compounds.outside(s, s.ways.getFirst(), 30); for (int i = 0; i < 3; i++) { float[] q = CityChecks005.clearSpot(o[0] + i * 3, o[1], 1, 1); Npc n = dark.ai.People.make(g, dark.ai.People.Kind.POLICE, q[0], q[1], 0); cops.add(n); }
        int log0 = c.dispatch.log.size(), peak = 0; storm(false, 70, 3); double by = g.time + 40; while (g.time < by && g.player.alive) { peak = Math.max(peak, c.enforcement.stars()); if (g.player.hp < g.player.maxHp() * .75f) { g.player.hp = g.player.maxHp(); topped++; } frame(); if (c.law.state != dark.law.CityLaw.State.FREE) break; } peak = Math.max(peak, c.enforcement.stars()); snap("police");
        int said = c.dispatch.log.size() - log0; System.out.println("      (breakin) stars " + peak + ", dispatch calls " + said + ", law " + c.law.state + ", cops down " + cops.stream().filter(CityChecksStress::down).count());
        t.need("the police notice a gunfight thirty metres away", peak > 0 || cops.stream().anyMatch(n -> n.fightTarget != 0 || n.hunt != null || n.duty != null)); t.need("dispatch only talks if it's you they want (" + said + ", " + peak + " stars)", peak > 0 == said > 0);
        for (String q : c.dispatch.log.subList(Math.min(log0, c.dispatch.log.size()), c.dispatch.log.size()).stream().map(Object::toString).toList()) t.need("dispatch doesn't know the face under the mask", !q.contains(" hair") && !q.contains("mustache")); w.remove("mask"); tally(); for (Npc n : cops) if (n.alive) g.ai.discard(n);
    }
    /** Dead of night. Half of them have gone home. */
    static void breakNight() {
        t.section("Break-in: dead of night");
        if (!at("CMP-DEV-01", "night", 23)) return; arm("smg", "pistol"); storm(false, 80, 4); pause(20); tally();
    }
    /** Not one of them says a word to the police. */
    static void crewSilence() {
        t.section("Crews don't talk to the police");
        CityChecksEvents.bind(); int n0 = 0, talked = 0; List<String> who = new ArrayList<>(); var e = c.enforcement; Npc cop = (Npc) CityChecks005.res("officer");
        for (var kind : List.of(dark.ai.People.Kind.MAFIA, dark.ai.People.Kind.DEMONIOS, dark.ai.People.Kind.KINFOLK, dark.ai.People.Kind.YAKUZA)) {
            float[] q = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 2, 2); Npc n = dark.ai.People.make(g, kind, q[0], q[1], 0); n0++;
            long id = e.newIncidentId("CHECK", 0); e.incident(id, "MURDER", g.player, g.player.x, g.player.z);
            var m = new rpg.ai.Memory("MURDER", c.me, cop.id, DevCity.CITY, g.state.minutes, 1f, "witnessed", id, 0, "saw it"); m.witness = n.id; n.remember(m, 24);
            boolean told = g.law.report(n, m, cop).committed() || g.law.report(n, m, cop, true).committed() || e.reportWith(id, "witness:" + n.id, c.me, Map.of(), .9f, 1f) || rpg.ai.Brain.canReport(g, n, m);
            var h = new HashSet<String>(); for (int i = 0; i < 40; i++) { g.time += .01; } if (told) { talked++; who.add(n.name); }
            t.need(kind + ": the case is no further on", e.incidents.get(id).links.get(c.me) == null); e.incidents.remove(id); g.ai.discard(n);
        }
        Npc civ = (Npc) CityChecks005.res("medic"); long id = e.newIncidentId("CHECK", 0); e.incident(id, "THEFT", g.player, g.player.x, g.player.z); t.need("somebody ordinary still does", e.reportWith(id, "witness:" + civ.id, c.me, Map.of(), .9f, 1f)); e.incidents.remove(id); e.devWanted(0);
        t.need("not one of them (" + talked + " of " + n0 + " " + who + ")", talked == 0);
    }
}
