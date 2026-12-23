package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.ai.People;
import dark.ai.Residents;
import dark.world.CityFixtures;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import rpg.actor.Actor;
import rpg.ai.Brain;
import rpg.ai.Npc;

/** Knocking over the General Store the stupid way: broad daylight, cameras rolling, bell ringing, then legging it. */
final class CityChecksRobbery {
    private CityChecksRobbery() {}

    /** One person, start to finish: what they were up to and what came out of their mouth, only when it changes. */
    private static final class Diary {
        final Map<Long, String> was = new HashMap<>(), said = new HashMap<>();
        final Map<String, List<String>> pages = new LinkedHashMap<>();
        final double start = g.time;
        void note(String who, Npc n) {
            var page = pages.computeIfAbsent(who + " (" + n.name + ")", k -> new ArrayList<>());
            String now = n.goal + (n.duty == null ? "" : "/" + n.duty.kind + " '" + n.duty.why + "'") + (n.phoneUp > 0 ? " [phone]" : "") + (n.handsUpUntil > g.time ? " [hands up]" : "");
            if (!now.equals(was.put(n.id, now)) && page.size() < 40) page.add(String.format(Locale.ROOT, "%.1fs %s", g.time - start, now));
            if (n.speech != null && !n.speech.equals(said.put(n.id, n.speech)) && page.size() < 40) page.add(String.format(Locale.ROOT, "%.1fs says \"%s\"", g.time - start, n.speech));
            if (n.speech == null) said.remove(n.id);
        }
        void print() { for (var e : pages.entrySet()) { System.out.println("    (robbery) " + e.getKey()); for (String l : e.getValue()) System.out.println("        " + l); } }
    }

    private static Tapes tape;
    /** The clock on everything that ought to happen. */
    private static final class Tapes {
        final double start = g.time; final Map<String, Double> at = new LinkedHashMap<>();
        void once(String what, boolean yes) { if (yes) at.putIfAbsent(what, g.time - start); }
        double of(String what) { return at.getOrDefault(what, -1.0); }
    }

    private static List<Npc> inside, street; private static Npc clerk; private static Diary diary; private static float[] door;
    private static final Set<Long> atStore = new HashSet<>(); private static final Map<String, Integer> police = new TreeMap<>();
    private static double reviewed; private static int shot; private static double snapAt; private static float worstStill; private static String stillWho = ""; private static final Map<Long, float[]> stuck = new HashMap<>();
    private static final Map<String, Integer> repeats = new HashMap<>(); private static final Map<Long, String> heard = new HashMap<>();
    private static final Set<Long> before = new HashSet<>();

    /** One frame of the real thing, watched. */
    private static void watch() {
        t.frames(1);
        var b = c.security.buildings.get("store");
        tape.once("bell", b.alert(g.time));
        tape.once("on camera", b.records.stream().anyMatch(r -> r.subject == c.me && !before.contains(r.incident)));
        tape.once("star", c.enforcement.stars() > 0);
        tape.once("two stars", c.enforcement.stars() > 1);
        tape.once("searching", c.enforcement.incidents.values().stream().anyMatch(in -> !before.contains(in.id) && in.pursuit == dark.law.Enforcement.Pursuit.SEARCHING));
        tape.once("footage pulled", b.records.stream().anyMatch(r -> r.subject == c.me && !before.contains(r.incident) && r.state == dark.property.Security.RecState.ACQUIRED));
        if (clerk != null) diary.note("clerk", clerk);
        for (int i = 0; i < inside.size(); i++) diary.note("customer " + (i + 1), inside.get(i));
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded) continue;
            if (n.speech != null && !n.speech.equals(heard.put(n.id, n.speech)) && n.distTo(g.player) < 30) repeats.merge(n.speech, 1, Integer::sum);
            if (n.speech == null) heard.remove(n.id);
            if (!n.watch()) continue;
            boolean here = n.distTo(door[0], door[1]) < 14;
            if (here && atStore.add(n.id)) { tape.once("police at the store", true); System.out.printf(Locale.ROOT, "    (robbery) %s turns up at %.0fs%n", n.name, g.time - tape.start); }
            tape.once("police see the robber", n.fightTarget == g.player.id || n.hunt != null && n.hunt.target == c.me && n.distTo(g.player) < 25);
            if (atStore.contains(n.id)) diary.note("police", n);
            if (n.distTo(g.player) < 60 && Math.floorMod((long) (g.time * 60), 60L) == 0) police.merge(n.goal + (n.duty == null ? "" : "/" + n.duty.kind), 1, Integer::sum);
            // on a job, meant to be moving, and not: somebody's leaning on a wall
            if (n.duty != null && n.duty.run && !n.duty.arrived() || n.goal == Brain.Goal.SEARCH) {
                float[] s = stuck.computeIfAbsent(n.id, k -> new float[]{n.x, n.z, (float) (g.time - tape.start)});
                if (Math.hypot(n.x - s[0], n.z - s[1]) > .8f) { s[0] = n.x; s[1] = n.z; s[2] = (float) (g.time - tape.start); }
                else if ((float) (g.time - tape.start) - s[2] > 3 && Math.floorMod((long) (g.time * 60), 60L) == 0)
                    System.out.printf(Locale.ROOT, "    (still) %.0fs %s %s at %.1f,%.1f,%.1f leg %d/%d to %.1f,%.1f,%.1f stuck %s pause %.1f busy %s speech %s '%s' talk %s%n", g.time - tape.start, n.name, n.goal, n.x, n.y, n.z, n.legAt, n.legs == null ? -1 : n.legs.length, n.gx, n.goalY, n.gz, n.stuck, n.navPauseUntil - g.time, n.cs.busy(), n.speech, n.lastOutcome, n.lookUntil > g.time);
                if ((float) (g.time - tape.start) - s[2] > worstStill) { worstStill = (float) (g.time - tape.start) - s[2]; stillWho = String.format(Locale.ROOT, "%s, %s, %.1f m short of it, '%s', alone %s", n.name, n.duty == null ? n.goal : n.duty.kind + " " + n.duty.why, n.duty == null ? 0 : Math.hypot(n.duty.x - n.x, n.duty.z - n.z), n.lastOutcome, atStore.size() < 2); }
            } else stuck.remove(n.id);
        }
    }
    private static void snap(String name, float x, float y, float z, float dx, float dy, float dz) {
        g.reviewCam = new float[]{x + dx, y + dy, z + dz, x, y, z}; t.shot("robbery-" + String.format("%02d", shot++) + "-" + name); g.reviewCam = null;
    }
    /** The player on their own two feet to somewhere, door or no door. False: they never got there. */
    private static boolean go(float x, float z, boolean run, double limit) {
        double by = g.time + limit;
        while (Math.hypot(g.player.x - x, g.player.z - z) > .8 && g.time < by && g.player.alive) {
            if (c.law.state != dark.law.CityLaw.State.FREE || c.arrests.phase != dark.law.Arrests.Phase.NONE) break;
            g.controller.snapTo((float) Math.atan2(-(x - g.player.x), -(z - g.player.z)));
            g.controller.in.forward = 1; g.controller.in.sprint = run;
            for (var d : g.objects.doors()) if (!d.open && !d.locked && !d.removed && Math.hypot(d.x - g.player.x, d.z - g.player.z) < 2) g.interact.request(g.player, d, "open");
            watch();
        }
        g.controller.in.forward = 0; g.controller.in.sprint = false;
        return Math.hypot(g.player.x - x, g.player.z - z) <= 1.2;
    }

    /** A place's point as x and z. The one in the middle is the height, and reading it as a z puts the whole job on the beach. */
    private static float[] flat(DevCity.Place p, String key) { float[] q = p.point(key); return new float[]{q[0], q[2]}; }
    static void loudRobbery() {
        t.section("Stress: the store gets robbed, loudly");
        CityChecksEvents.bind();
        c.enforcement.devWanted(0);
        CityChecksEvents.hour(13);
        var store = c.stores.get("store"); var place = DevCity.place("store"); var b = c.security.buildings.get("store");
        Actor staff = g.actor(store.clerk);
        clerk = staff instanceof Npc n && n.alive ? n : null;
        door = flat(place, "door"); float[] desk = flat(place, "counter"), aisle = flat(place, "aisle"), front = flat(place, "customer");
        g.teleport(g.player, door[0] - 3, DevCity.FLOOR, door[1]); t.frames(20);
        if (clerk != null && !place.inside(clerk.x, clerk.z)) { g.ai.reload(clerk); g.teleport(clerk, desk[0], DevCity.FLOOR, desk[1]); }
        inside = new ArrayList<>(); street = new ArrayList<>();
        inside.add(People.make(g, People.Kind.CIVILIAN, front[0] + 1, front[1] + 4, 0));
        inside.add(People.make(g, People.Kind.CIVILIAN, aisle[0], aisle[1], 0));
        inside.add(People.make(g, People.Kind.CIVILIAN, aisle[0] + 4, aisle[1], 0));
        for (int i = 0; i < 6; i++) { float[] q = CityChecks005.clearSpot(door[0] - 2, door[1] + (i - 3) * 6 + 3, 0, 0); street.add(People.make(g, People.Kind.CIVILIAN, q[0], q[1], 0)); }
        CityChecksStress.prep(CityChecksStress.Prep.ARMED);
        c.loadout.holsterHand(); t.frames(60);
        var piece = c.loadout.carried().stream().filter(s -> s.def == dark.item.CityItems.PISTOL).findFirst().orElse(null);
        t.need("there's somebody serving (" + (clerk == null ? "nobody" : clerk.name) + ")", clerk != null && c.staffed(store));
        t.need("the bell and the cameras are on, like they'd be", b.alarmOn && b.cctvOn && b.hasAlarm && b.hasCctv);
        t.need("there's money in the till ($" + c.ledger.balance(store.account) + ")", store.bundles() > 0);
        before.clear(); before.addAll(c.enforcement.incidents.keySet()); atStore.clear(); police.clear(); stuck.clear(); repeats.clear(); heard.clear(); worstStill = 0; shot = 0;
        tape = new Tapes(); diary = new Diary();
        long pocket0 = c.money.pocketOf(c.me);

        // in through the front with it in their hand
        boolean in = go(door[0] + 3.2f, door[1], false, 12) && go(front[0], front[1], false, 10);
        t.need("in through the front door on foot, and it's the store", in && place.inside(g.player.x, g.player.z));
        String stuckGun = c.loadout.draw(piece); for (int i = 0; i < 40; i++) watch();
        t.need("the gun comes out" + (stuckGun == null ? "" : " (" + stuckGun + ")"), c.loadout.drawn() != null && !g.player.sheathed);
        tape.once("gun out", true);
        g.controller.snapTo((float) Math.atan2(-(clerk.x - g.player.x), -(clerk.z - g.player.z)));
        for (int i = 0; i < 150; i++) { if (clerk.distTo(g.player) < 6) c.events.holdup.aimed(clerk); watch(); if (i == 70) snap("gun-on-the-clerk", clerk.x, clerk.y + 1.3f, clerk.z, 2.2f, .7f, 3.4f); }
        tape.once("told to hand it over", true);
        // up to the counter for it
        var till = CityFixtures.FURNITURE.get("store/Store counter");
        float tz = till.z - rpg.render.Props.registerX(till.depth());
        go(till.x + 1.15f, tz, false, 5);
        long funds0 = c.ledger.balance(store.account); int bundles = store.bundles(); long inDrawer = 0; for (int q : store.drawer) inDrawer += q;
        var run = c.events.holdup.robAs(clerk, dark.events.Holdup.Answer.COMPLY);
        String stage = ""; boolean opened = false; int left = bundles;
        for (int i = 0; i < 60 * 22 && c.events.of(clerk) == run; i++) {
            g.controller.snapTo((float) Math.atan2(-(clerk.x - g.player.x), -(clerk.z - g.player.z)));
            watch(); opened |= store.drawerOpen;
            if (!run.phase.equals(stage)) { stage = run.phase; System.out.printf(Locale.ROOT, "    (robbery) %.1fs the clerk: %s%n", g.time - tape.start, stage); }
            if (store.bundles() != left) { left = store.bundles(); for (int q = 0; q < 14; q++) watch(); snap("clerk-lifts-" + left, clerk.x, clerk.y + 1.2f, clerk.z, 2.2f, 1.1f, 2.4f); }
        }
        snap("handed-over", till.x, till.floor + 1.2f, tz, .3f, 1.2f, 3.2f);
        long handed = run.took();
        t.need("the clerk opens the register for them", opened);
        t.need("and hands over what was in it ($" + handed + " of $" + inDrawer + ")", inDrawer > 0 && handed == inDrawer && funds0 - c.ledger.balance(store.account) == handed && c.money.pocketOf(c.me) - pocket0 == handed);
        t.need("nothing left in the drawer (" + store.bundles() + ")", store.bundles() == 0);
        for (int i = 0; i < 90; i++) watch();
        for (Npc n : inside) snap("customer", n.x, n.y + 1, n.z, 2.4f, 1.4f, 2.4f);

        // round the back to see if there's any more
        go(door[0] + 3.1f, door[1] - 1.6f, false, 8);
        t.need("round behind the counter", go(till.x - 1.25f, tz, false, 10));
        g.controller.snapTo(-(float) Math.PI / 2); g.controller.camPitch = -.35f; g.controller.syncCamera(); for (int i = 0; i < 10; i++) watch();
        String why = null; if (!store.drawerOpen) why = c.services.till(g.player, till, store, "openTill"); for (int i = 0; i < 40; i++) watch();
        while (store.bundles() > 0 && why == null) { why = c.services.till(g.player, till, store, "grabCash"); for (int i = 0; i < 40; i++) { watch(); if (i == 14) snap("till", till.x, till.floor + 1.2f, tz, -2.6f, 1.1f, 1.8f); } }
        long took = c.money.pocketOf(c.me) - pocket0;
        var kinds = new TreeMap<String, Integer>();
        for (var x : c.enforcement.incidents.values()) if (!before.contains(x.id) && x.truth() == c.me) kinds.merge(x.kind, 1, Integer::sum);
        System.out.printf(Locale.ROOT, "    (robbery) $%d in %d handfuls; on the books: %s%n", took, bundles, kinds);

        // and away: out, up the road, round the corner, round the next one
        int k = Math.round((door[0] - DevCity.road(0) - 4) / DevCity.PERIOD), j = Math.round((door[1] - DevCity.road(0) - 4) / DevCity.PERIOD);
        float rx = DevCity.road(k) + 4, cz = DevCity.road(j) + 4, rx2 = DevCity.road(k == 0 ? 1 : k - 1) + 4, cz2 = DevCity.road(j == 0 ? 1 : j - 1) + 4;
        go(door[0] + 3.1f, door[1] - 1.6f, true, 6);
        boolean out = go(door[0], door[1], true, 8);
        tape.once("out the door", true); double fled = g.time;
        t.need("out the front with the money", out);
        snap("out-the-door", g.player.x, g.player.y + 1, g.player.z, -6, 3, 5);
        go(rx, door[1], true, 8);
        boolean corner = go(rx, cz, true, 20); snap("corner", g.player.x, g.player.y + 1, g.player.z, 7, 4, 7);
        boolean away = go(rx2, cz, true, 25) && go(rx2, cz2, true, 25);
        t.need("still running two streets later (" + (corner ? away ? "clear" : "stopped on the second" : "stopped on the first") + ")", corner && (away || c.enforcement.stars() > 0));
        tape.once("gone to ground", true);
        float[] hide = CityChecks005.clearSpot(rx2 + 7, cz2 + 8, 0, 0); go(hide[0], hide[1], false, 10);
        g.player.crouched = g.player.sneaking = true;

        // everybody else's afternoon
        for (int i = 0; i < 60 * 170 && g.player.alive && c.law.state == dark.law.CityLaw.State.FREE; i++) {
            watch();
            if (!atStore.isEmpty() && g.time > snapAt && shot < 18) { 
                // from two streets off the store isn't even drawn. whoever's come looking is
                Npc near = null; for (Npc n : g.npcs) if (n.watch() && n.alive && n.loaded && n.distTo(g.player) < 40 && (near == null || n.distTo(g.player) < near.distTo(g.player))) near = n;
                if (near != null) { snapAt = g.time + 12; snap("officer", near.x, near.y + 1.1f, near.z, -4, 2, 4); }
            }
        }
        g.player.crouched = g.player.sneaking = false;

        for (var e : tape.at.entrySet()) System.out.printf(Locale.ROOT, "    (robbery) %6.1fs %s%n", e.getValue(), e.getKey());
        diary.print();
        police.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(12).forEach(e -> System.out.printf("    (robbery) police near, %3d s: %s%n", e.getValue(), e.getKey()));
        repeats.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(30).forEach(e -> System.out.printf("    (robbery) heard %dx: %s%n", e.getValue(), e.getKey()));
        for (var x : c.enforcement.incidents.values()) if (!before.contains(x.id)) { var l = x.links.get(c.me); System.out.printf("    (robbery) case %s tier %d %s, linked %s by %s%n", x.kind, x.tier, x.pursuit, l == null ? "to nobody" : l.stage, l == null ? "-" : l.sources.keySet()); }

        double hearing = tape.of("star"), arrived = tape.of("police at the store"), gun = tape.of("gun out");
        t.need("holding up a shop is a robbery, not shoplifting (" + kinds + ")", kinds.getOrDefault("ROBBERY", 0) == 1 && !kinds.containsKey("THEFT"));
        t.need("the bell goes while they're still in there", tape.of("bell") >= 0 && tape.of("bell") < tape.of("out the door"));
        t.need("it's all on camera", tape.of("on camera") >= 0);
        t.need("two stars for it (" + Math.round(hearing) + "s)", tape.of("two stars") >= 0);
        t.need("no more than that: nobody got hurt", c.enforcement.incidents.values().stream().filter(x -> !before.contains(x.id) && x.truth() == c.me).allMatch(x -> x.peak <= 2));
        t.need("police at the store inside a minute of the bell (" + Math.round(arrived - tape.of("bell")) + "s)", arrived >= 0 && arrived - tape.of("bell") < 60);
        t.need("two of them, for a gun (" + atStore.size() + ")", atStore.size() >= 2);
        t.need("they go looking for the robber", tape.of("searching") >= 0 || tape.of("police see the robber") >= 0);
        t.need("the tape's been pulled", tape.of("footage pulled") >= 0);
        System.out.println("    (robbery) stood longest: " + stillWho);
        t.need("nobody on the job stands there leaning on a wall (" + Math.round(worstStill) + "s)", worstStill < 8);
        long scared = inside.stream().filter(n -> diary.pages.entrySet().stream().anyMatch(e -> e.getKey().contains("(" + n.name + ")") && e.getValue().stream().anyMatch(l -> l.contains("FLEE") || l.contains("HIDE") || l.contains("hands up") || l.contains("SHELTER") || l.contains("REPORT")))).count();
        t.need("the customers notice (" + scared + " of " + inside.size() + ")", scared == inside.size());
        int most = repeats.values().stream().mapToInt(x -> x).max().orElse(0);
        t.need("not everybody's reading off the same card (" + most + "x the most said)", most <= 4);
        t.need("the clerk's still in one piece", clerk.alive);
        for (Npc n : inside) if (n.alive) g.ai.discard(n); for (Npc n : street) if (n.alive) g.ai.discard(n);
        c.enforcement.devWanted(0); if (store.drawerOpen) store.drawerOpen = false;
    }

    /** The clerk's side of it, the two ways it can go wrong: they can't stop crying, and the robber changes their mind. */
    static void clerkTill() {
        t.section("Robbery: the clerk and the register");
        CityChecksEvents.bind(); CityChecksEvents.hour(13);
        var store = c.stores.get("store"); var till = CityFixtures.FURNITURE.get("store/Store counter"); var desk = DevCity.place("store").point("counter");
        float tz = till.z - rpg.render.Props.registerX(till.depth());
        if (!(g.actor(store.clerk) instanceof Npc who) || !who.alive) { t.need("there's a clerk", false); return; }
        CityChecksStress.prep(CityChecksStress.Prep.ARMED);
        for (int round = 0; round < 2; round++) {
            boolean leaves = round == 1;
            c.enforcement.devWanted(0); who.memories.clear(); who.fearOf = 0; who.duty = null; who.hp = who.maxHp(); store.drawerOpen = false;
            if (store.bundles() == 0) { c.ledger.transfer("ext:imports", store.account, 1800, "a float for the check", c.ledger.newEvent()); store.depositCash(1800); }
            g.teleport(g.player, till.x + 1.15f, DevCity.FLOOR, tz); if (!who.loaded) g.ai.reload(who); g.teleport(who, desk[0], DevCity.FLOOR, desk[2]); t.frames(10);
            long had = c.ledger.balance(store.account), mine = c.money.pocketOf(c.me), drawer = 0; for (int q : store.drawer) drawer += q;
            var run = c.events.holdup.robAs(who, dark.events.Holdup.Answer.BREAKDOWN);
            System.out.printf("    (till) minding %s, till %s, armed %s%n", c.services.minding(who) != null, c.services.tillOf("store") != null, c.loadout.drawn() != null);
            System.out.printf("    (till) staff %s, clerk %d, who %d at %.1f %.1f, inside %s%n", c.staffOf(store), store.clerk, who.id, who.x, who.z, DevCity.place("store").inside(who.x, who.z));
            boolean opened = false, off = false;
            for (int i = 0; i < 60 * 25 && c.events.of(who) == run; i++) {
                g.controller.snapTo((float) Math.atan2(-(who.x - g.player.x), -(who.z - g.player.z)));
                t.frames(1); opened |= store.drawerOpen;
                if (leaves && !off && store.drawerOpen && store.bundles() < 2) { off = true; c.loadout.holsterHand(); }
            }
            long gone = had - c.ledger.balance(store.account), got = c.money.pocketOf(c.me) - mine, after = 0; for (int q : store.drawer) after += q;
            System.out.printf("    (till) %s: drawer $%d, went $%d, got $%d, drawer after $%d%n", leaves ? "changed their mind" : "in tears", drawer, gone, got, after);
            if (leaves) t.need("gun away halfway through: every dollar's back in the drawer", opened && gone == 0 && got == 0 && after == drawer);
            else t.need("in tears, but the register still gets opened and emptied", opened && gone == drawer && got == drawer && after == 0);
            t.frames(30);
        }
        c.enforcement.devWanted(0); store.drawerOpen = false;
    }
}
