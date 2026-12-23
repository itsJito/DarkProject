package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.ai.People;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.ai.Hunt;
import rpg.ai.Npc;
import rpg.ai.SquadPlan.Play;
import rpg.ai.SquadPlan.Post;
import rpg.objects.Door;
import rpg.world.Blocks;

/** Four kinds of squad and the ten jobs in them, each in the mess it's for. CITY_ONLY=squadDetail,squadHoldout,squadAmbush,squadManhunt,squadWar */
final class CityChecksSquads {
    private CityChecksSquads() {}
    private static final int F = DevCity.FLOOR;
    private static final Set<Post> everDone = EnumSet.noneOf(Post.class);

    // ------------------------------------------------------------------ somewhere to do it
    private static final List<int[]> placed = new ArrayList<>();
    private static final List<Door> doors = new ArrayList<>();
    private static float[] watch;
    private static final boolean TRACE = System.getenv("SQUAD_TRACE") != null;
    private static void put(int x, int y, int z, int b) { int was = g.vox.block(x, y, z); if (was != b) { placed.add(new int[]{x, y, z, was}); g.setBlock(x, y, z, b); } }
    private static int[] yard(int w, int d) {
        g.ui.console.core.set("ai_ignore_player", "1");
        CityChecksEvents.bind(); c.loadout.holsterHand(); c.klasp.aimHeld = false; CityChecksEvents.hour(13);
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        int[] lot = CityChecksStress.openLot(w, d);
        float[] p = CityChecks005.clearSpot(lot[0] + w / 2f, lot[1] + d + 20, 1, 1);
        g.teleport(g.player, p[0], F, p[1]); t.frames(40);
        g.plannedEdits = true;
        for (int x = lot[0]; x < lot[0] + w; x++) for (int z = lot[1]; z < lot[1] + d; z++) for (int y = F; y < F + 8; y++) put(x, y, z, Blocks.AIR);
        watch = new float[]{lot[0] + w / 2f, F + 17, lot[1] + d + 6, lot[0] + w / 2f, F, lot[1] + d / 2f};
        return lot;
    }
    private static void crates(int[] lot, int[][] at) { for (int[] q : at) for (int i = 0; i < q[2]; i++) for (int y = 0; y < 2; y++) put(lot[0] + q[0], F + y, lot[1] + q[1] + i, Blocks.PLANKS); }
    private static void clear(Collection<Npc> all) {
        for (Npc n : all) if (!n.alive || !g.law.inCustody(n)) {
            if (g.objects.get(n.corpse) instanceof rpg.objects.Corpse body) { for (var st : body.contents.stacks()) if (st != null && !st.def.natural) g.state.burn(st.def, st.amount); body.removed = true; }   // the next lot don't want to fight in a morgue
            g.ai.discard(n);
        }
        for (Door d : doors) { d.setLocked(g, false); d.setOpen(g, true, null, g.state.newRequestId()); d.removed = true; }
        doors.clear();
        g.plannedEdits = true;
        for (int k = placed.size() - 1; k >= 0; k--) { int[] q = placed.get(k); g.setBlock(q[0], q[1], q[2], q[3]); }
        placed.clear(); g.plannedEdits = false; g.reviewCam = null;
        g.ui.console.core.set("ai_ignore_player", "0");
    }
    private static Npc one(People.Kind k, float x, float z, String gun, float yaw) {
        Npc n = People.make(g, k, x, z, 0); CityChecksStress.kit(n, gun);
        n.duty = null; n.hunt = null; n.hostileToPlayer = false; n.yaw = n.wantYaw = yaw; return n;
    }
    private static float toward(Npc a, float x, float z) { return (float) Math.atan2(-(x - a.x), -(z - a.z)); }
    /** They know who and where: eyes on them, no matter how good their eyes are. */
    private static void at(Npc a, Npc b) {
        g.ai.provoked(a, b); a.provokedUntil = g.time + 600; c.policeArms.ready(a, b);
        var w = a.aware.computeIfAbsent(b.id, k -> new rpg.ai.Stealth.Aware()); w.level = 1; w.x = b.x; w.y = b.y; w.z = b.z; w.seenAt = w.at = g.time;
    }
    private static void war(List<Npc> a, List<Npc> b) {
        for (Npc n : a) c.policeArms.fired(n); for (Npc n : b) c.policeArms.fired(n);   // both sides know it's guns
        for (int i = 0; i < a.size(); i++) at(a.get(i), b.get(i % b.size())); for (int i = 0; i < b.size(); i++) at(b.get(i), a.get(i % a.size())); }

    // ------------------------------------------------------------------ watching them
    /** What one side's been at: the kinds of fight, who did which job and for how long, and the things that look stupid. */
    private static final class Eye {
        final String name; final List<Npc> crew; final Map<Play, Integer> plays = new EnumMap<>(Play.class); final Map<Post, Integer> posts = new EnumMap<>(Post.class);
        final Set<String> shot = new HashSet<>(), said = new java.util.LinkedHashSet<>(); final Map<Long, Post> last = new HashMap<>(); final Map<Long, Double> since = new HashMap<>();
        final Set<Long> fired = new HashSet<>(); double firstShot = -1; int swaps, frames, hits0 = c.firearms.hitLog.size(); final Map<Long, Integer> stuck = new HashMap<>();
        Eye(String name, List<Npc> crew) { busy = g.time; this.name = name; this.crew = crew; }
        void look() {
            if (TRACE && frames % 60 == 0) for (Npc n : crew) if (!CityChecksStress.down(n)) System.out.printf("      [t%3d] %-8s %-10s %-16s %-10s %5.1f %5.1f foe %4.1f see %s hp %.0f '%s'%n", frames / 60, name, n.name.split(" ")[0], CityChecksStress.gunName(n), n.squadPost, n.x, n.z, g.actor(n.fightTarget) == null ? -1f : n.distTo(g.actor(n.fightTarget)), g.actor(n.fightTarget) != null && g.ai.canSee(n, g.actor(n.fightTarget)), n.hp, n.lastOutcome);
            frames++;
            for (Npc n : crew) {
                if (n.speech != null && said.add(n.speech)) System.out.printf("      [%s] %s: %s%n", name, n.name, n.speech);
                if (CityChecksStress.down(n)) continue;
                if (n.stuck) stuck.merge(n.id, 1, Integer::sum);
                if (g.time - n.gunShotAt < .02) { fired.add(n.id); if (firstShot < 0) firstShot = g.time; }
                if (g.time - n.squadAt > .3 || n.squadPlay == null) continue;
                plays.merge(n.squadPlay, 1, Integer::sum);
                if (n.squadPost == null) continue;
                posts.merge(n.squadPost, 1, Integer::sum); everDone.add(n.squadPost);
                Post was = last.put(n.id, n.squadPost);
                if (was != n.squadPost) { if (was != null && g.time - since.getOrDefault(n.id, 0.0) < 1.5) swaps++; since.put(n.id, g.time); }
                // a portrait of each, once they're where they're going
                String o = n.lastOutcome;
                boolean there = o != null && (n.squadPost == Post.ANCHOR || n.squadPost == Post.SUPPRESSOR || n.squadPost == Post.FLANKER ? g.time - n.gunShotAt < .1
                        : o.contains("hands on") || o.contains("watching the way") || o.contains("on a knee") || o.contains("covering a way") || o.contains("up front") || o.contains("nobody's leaving") || o.contains("stood in front") || o.contains("waiting for them") || o.contains("their stretch"));
                if (there && !n.reacting && Math.hypot(n.vx, n.vz) < .5 && g.time - since.get(n.id) > 1 && shot.add(n.squadPlay + "-" + n.squadPost)) near(name + "-" + n.squadPlay + "-" + n.squadPost, n);
                if (n.signing(g.time) && g.time - n.signAt > .55 && shot.add("sign" + n.signKind)) near(name + "-sign-" + n.signKind, n);
            }
        }
        int friendly() { int k = 0; Set<Long> ids = new HashSet<>(); for (Npc n : crew) ids.add(n.id); for (int i = hits0; i < c.firearms.hitLog.size(); i++) { long[] h = c.firearms.hitLog.get(i); if (ids.contains(h[0]) && ids.contains(h[1])) { k++; System.out.printf("    (diag) friendly fire: %s hit %s at %.1f m%n", g.nameOf(h[0]), g.nameOf(h[1]), h[4] / 100f); } } return k; }
        long up() { return crew.stream().filter(n -> !CityChecksStress.down(n)).count(); }
        void report() {
            System.out.printf("    (squad) %s: %s, posts %s, %d fired, %d up of %d, quick swaps %d%n", name, plays, posts, fired.size(), up(), crew.size(), swaps);
            for (Npc n : crew) System.out.printf("      %-20s %-16s %-10s %s '%s'%n", n.name, CityChecksStress.gunName(n), n.squadPost, CityChecksStress.down(n) ? "down" : "up", n.lastOutcome);
            t.need(name + ": nobody shoots their own", friendly() == 0);
            t.need(name + ": nobody changes their mind every second (" + swaps + ")", swaps <= crew.size());
            t.need(name + ": nobody's stuck", stuck.values().stream().noneMatch(k -> k > 300));
        }
    }
    private static void near(String name, Npc n) {
        float[] back = g.reviewCam;
        for (int k = 0; k < 8; k++) {
            float a = n.yaw + (float) (k * Math.PI / 4 + .6), x = n.x - (float) Math.sin(a) * 2.9f, z = n.z - (float) Math.cos(a) * 2.9f;
            if (!g.vox.sight(x, n.y + 1.7f, z, n.x, n.y + 1.0f, n.z) || !g.vox.sight(x, n.y + 1.7f, z, n.x, n.y + 1.6f, n.z)) continue;
            g.reviewCam = new float[]{x, n.y + 1.7f, z, n.x, n.y + .9f, n.z}; for (int i = 0; i < 24; i++) t.draw(); t.shot("squad-" + name); break;
        }
        g.reviewCam = back;
    }
    private static double busy;
    /** Everyone's lost interest: no point filming a lawn. */
    private static boolean over(Eye... sides) {
        for (Eye e : sides) for (Npc n : e.crew) if (!CityChecksStress.down(n) && (n.fightTarget != 0 || n.hunt != null)) { busy = g.time; return false; }
        return g.time - busy > 8;
    }
    private static float share(Eye e, Play p) { int all = 0; for (int v : e.plays.values()) all += v; return all == 0 ? 0 : e.plays.getOrDefault(p, 0) / (float) all; }

    // ------------------------------------------------------------------ the four, and a proper war
    /** Somebody comes for the boss. The boss leaves, the rest make sure of it. */
    static void squadDetail() {
        t.section("Squad: a bodyguard detail gets the boss out");
        int[] lot = yard(46, 26); crates(lot, new int[][]{{14, 6, 2}, {14, 17, 2}, {8, 11, 3}, {25, 5, 2}, {26, 19, 2}, {34, 11, 3}}); g.plannedEdits = false; t.frames(20);
        float mz = lot[1] + 13;
        List<Npc> men = new ArrayList<>(), bad = new ArrayList<>();
        String[] guns = {"smg", "pump_shotgun", "pistol", "assault_rifle", "heavy_pistol"};
        Npc boss = one(People.Kind.MAFIA, lot[0] + 17, mz, "compact_pistol", (float) -Math.PI / 2);
        for (int i = 0; i < 5; i++) men.add(one(People.Kind.MAFIA, lot[0] + 16 + i % 3 * 1.6f, mz - 3.4f + i * 1.7f, guns[i], (float) -Math.PI / 2));
        for (int i = 0; i < 4; i++) bad.add(one(People.Kind.DEMONIOS, lot[0] + 39, mz - 5 + i * 3.2f, new String[]{"smg", "pistol", "pump_shotgun", "micro_smg"}[i], (float) Math.PI / 2));
        var org = c.roles.orgs.get(c.roles.crew(boss.id).org); long ran = org.leader; org.leader = boss.id;
        try {
            t.frames(10); g.reviewCam = watch; List<Npc> all = new ArrayList<>(men); all.add(boss);
            // they came here to do this. the others find out when it starts
            for (Npc n : bad) c.policeArms.fired(n); for (int i = 0; i < bad.size(); i++) at(bad.get(i), i == 0 ? boss : men.get(i));
            t.frames(35); war(all, bad);
            Eye e = new Eye("detail", men), b = new Eye("detail-foes", bad); double start = g.time; float bx = boss.x, bz = boss.z; int between = 0, stood = 0, coming = 0, watched = 0, covered = 0, away = 0, behind = 0; double far = 0; var why = new java.util.HashMap<String, Integer>();
            var bare = new java.util.LinkedHashMap<String, Integer>();
            for (int i = 0; i < 60 * 45 && b.up() > 0 && e.up() > 0 && !over(e, b); i++) {
                t.frames(1); e.look(); b.look();
                if (i == 240) t.shot("squad-detail-overview");
                if (CityChecksStress.down(boss)) break;
                far = Math.max(far, Math.hypot(boss.x - bx, boss.z - bz));
                boolean shielded = false; int guards = stood;
                for (Npc n : men) if (!CityChecksStress.down(n) && n.squadPost == Post.GUARDIAN && g.time - n.squadAt < .3 && g.time - start > 3) {
                    stood++; Npc foe = null; for (Npc q : bad) if (!CityChecksStress.down(q) && (foe == null || q.distTo(boss) < foe.distTo(boss))) foe = q;
                    if (foe != null && n.distTo(boss) < 4 && n.distTo(foe) < boss.distTo(foe)) { between++; shielded = true; }
                    else if (n.distTo(boss) >= 4) { away++; if (n.distTo(boss) > 9) { coming++; continue; } why.merge(n.goal + " '" + n.lastOutcome + "'" + (n.reacting ? " reacting" : "") + (n.stuck ? " stuck" : "") + (Math.hypot(n.vx, n.vz) > 2.6 ? " running" : Math.hypot(n.vx, n.vz) > .3 ? " walking" : " still") + " | boss " + boss.goal + " '" + boss.lastOutcome + "' " + (Math.hypot(boss.vx, boss.vz) > 2.6 ? "running" : Math.hypot(boss.vx, boss.vz) > .3 ? "walking" : "still"), 1, Integer::sum); } else behind++;
                }
                if (stood > guards) { watched++; if (shielded) covered++; else {
                    StringBuilder k = new StringBuilder();
                    for (Npc n : men) { if (CityChecksStress.down(n)) { k.append(" [down]"); continue; } k.append(String.format(" [%s %d m]", g.time - n.squadAt < .3 ? n.squadPost : "loose", Math.round(n.distTo(boss)))); }
                    bare.merge(k.toString(), 1, Integer::sum); } }
            }
            e.report(); b.report();
            bare.forEach((k, v) -> System.out.println("    (squad) uncovered " + v + ":" + k));
            why.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(8).forEach(x -> System.out.println("    (squad) lagging " + x.getValue() + ": " + x.getKey()));
            System.out.printf("    (squad) boss %s, moved %.1f m, guardians in place %d of %d (%d too far off, %d of those still running over to take somebody's place, %d on the wrong side); covered %d of %d frames%n", CityChecksStress.down(boss) ? "down" : "alive", far, between, stood, away, coming, behind, covered, watched);
            t.need("they treat it as protecting somebody", share(e, Play.PROTECT) > .6f);
            t.need("somebody's stood between the boss and the guns (" + covered + "/" + watched + " frames)", watched > 60 && covered > watched * .85f);
            t.need(String.format("the boss doesn't hang about (%.1f m)", far), far > 5);
            t.need("the boss lives", !CityChecksStress.down(boss));
        } finally { org.leader = ran; }
        List<Npc> all = new ArrayList<>(men); all.addAll(bad); all.add(boss); clear(all);
    }

    /** Five of them in a house with two ways in. They stay in it. */
    static void squadHoldout() {
        t.section("Squad: a crew holds a house");
        int[] lot = yard(44, 28); int x0 = lot[0] + 6, x1 = x0 + 15, z0 = lot[1] + 7, z1 = z0 + 13, dz = z0 + 6;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean w = x == x0 || x == x1 || z == z0 || z == z1;
            if (w) for (int y = F; y < F + 4; y++) put(x, y, z, Blocks.BRICK);
            put(x, F + 4, z, Blocks.ROOF);
        }
        for (int[] q : new int[][]{{x1, z0 + 3}, {x1, z1 - 3}, {x0 + 5, z0}, {x0 + 9, z1}}) for (int y = F + 1; y < F + 3; y++) put(q[0], y, q[1], Blocks.GLASS);
        for (int[] q : new int[][]{{x0 + 4, z0 + 4}, {x0 + 11, z1 - 4}, {x0 + 11, z0 + 4}, {x0 + 4, z1 - 4}, {x0 + 7, z0 + 7}}) put(q[0], F + 3, q[1], Blocks.LAMP);
        int[] dx = {x1, x0};
        for (int k = 0; k < 2; k++) {
            int[][] cells = {{dx[k], dz}, {dx[k], dz + 1}};
            for (int[] cl : cells) for (int y = F; y < F + 2; y++) put(cl[0], y, cl[1], Blocks.AIR);
            Door d = new Door(g.state.newEntityId(), k == 0 ? "front door" : "back door", cells, false, null, 0, 0, F);
            g.objects.add(d); d.spawn(g); d.setOpen(g, k == 0, null, g.state.newRequestId()); doors.add(d);
        }
        g.objects.registerDoors();
        crates(lot, new int[][]{{30, 6, 2}, {30, 18, 2}, {35, 12, 2}}); g.plannedEdits = false; t.frames(20); t.gfx.findLamps(g.vox);
        List<Npc> in = new ArrayList<>(), out = new ArrayList<>();
        String[] guns = {"pump_shotgun", "smg", "assault_rifle", "pistol", "micro_smg"};
        for (int i = 0; i < 5; i++) in.add(one(People.Kind.KINFOLK, x0 + 6 + i % 3 * 2, z0 + 3.5f + i * 1.8f, guns[i], (float) -Math.PI / 2));
        for (int i = 0; i < 4; i++) out.add(one(People.Kind.POLICE, lot[0] + 38, lot[1] + 7 + i * 4.2f, new String[]{"carbine_rifle", "pistol", "pump_shotgun", "pistol"}[i], (float) Math.PI / 2));
        t.frames(10); g.reviewCam = watch;
        war(in, out);
        Eye e = new Eye("holdout", in), o = new Eye("holdout-police", out); int inside = 0, seen = 0, gaveUp = 0, every = 0, everyIn = 0; Set<Npc> back = new HashSet<>(); var out0 = new java.util.HashMap<String, Integer>();
        for (int i = 0; i < 60 * 50 && e.up() > 0 && o.up() > 0 && !over(e, o); i++) {
            t.frames(1); e.look(); o.look();
            if (i == 420) t.shot("squad-holdout-overview");
            for (Npc n : in) if (!CityChecksStress.down(n)) { every++; if (n.x > x0 && n.x < x1 + 1 && n.z > z0 && n.z < z1 + 1) everyIn++; if (g.law.inCustody(n) || n.duty != null && "giving up to the police".equals(n.duty.why)) { gaveUp++; continue; } seen++; if (n.x > x0 && n.x < x1 + 1 && n.z > z0 && n.z < z1 + 1) inside++; else out0.merge(n.goal + " '" + n.lastOutcome + "' " + n.squadPost, 1, Integer::sum); if (n.squadPost == Post.REARGUARD) back.add(n); }
        }
        e.report(); o.report();
        System.out.printf("    (squad) indoors %d of %d frames, not counting %d with his hands up; counting everybody %d of %d, %d%%%n", inside, seen, gaveUp, everyIn, every, everyIn * 100 / Math.max(1, every));
        out0.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(10).forEach(x -> System.out.println("    (squad) outside " + x.getValue() + ": " + x.getKey()));
        t.need("they treat it as holding the place", share(e, Play.HOLDOUT) > .6f);
        t.need("nobody runs out to die in the street (" + inside * 100 / Math.max(1, seen) + "% indoors)", inside > seen * .9);
        t.need("somebody's on the back door", !back.isEmpty());
        t.need("it isn't just hiding: they shoot (" + e.fired.size() + ")", e.fired.size() >= 2);
        List<Npc> all = new ArrayList<>(in); all.addAll(out); clear(all);
    }

    /** Two of the Family out for a walk, four people who know the way they're walking. */
    static void squadAmbush() {
        t.section("Squad: an ambush");
        int[] lot = yard(48, 26); crates(lot, new int[][]{{9, 6, 3}, {9, 17, 3}, {13, 3, 2}, {13, 21, 2}}); g.plannedEdits = false; t.frames(20);
        float mz = lot[1] + 13;
        List<Npc> hid = new ArrayList<>(), prey = new ArrayList<>();
        float[][] spots = {{8, 7.5f}, {8, 18.5f}, {6.5f, 11}, {6.5f, 15}, {12, 4}}; String[] guns = {"smg", "pump_shotgun", "assault_rifle", "pistol", "micro_smg"};
        for (int i = 0; i < 2; i++) prey.add(one(People.Kind.MAFIA, lot[0] + 35, mz - 1 + i * 2, "pistol", (float) -Math.PI / 2));   // looking the other way when it starts
        for (int i = 0; i < 5; i++) { Npc n = one(People.Kind.DEMONIOS, lot[0] + spots[i][0], lot[1] + spots[i][1], guns[i], 0); n.yaw = n.wantYaw = toward(n, lot[0] + 40, mz); hid.add(n); }
        for (Npc p : prey) { p.yaw = p.wantYaw = (float) Math.PI / 2 * -1; }
        t.frames(5); g.reviewCam = watch;
        for (Npc p : prey) c.policeArms.fired(p);   // they've got a name for it
        for (int i = 0; i < 5; i++) { at(hid.get(i), prey.get(i % 2)); }
        for (int i = 0; i < 2; i++) prey.get(i).duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, lot[0] + 9, mz - 1 + i * 2, Float.NaN, false, g.time + 60, "walking home");
        Eye e = new Eye("ambush", hid), p = new Eye("ambush-prey", prey); double start = g.time, dist = -1; int waited = 0;
        Map<Long, Double> opened = new HashMap<>();
        for (int i = 0; i < 60 * 45 && p.up() > 0 && e.up() > 0 && !over(e, p); i++) {
            t.frames(1); e.look(); p.look();
            for (Npc n : hid) { if (g.time - n.gunShotAt < .02) opened.putIfAbsent(n.id, g.time); if (e.firstShot < 0 && n.squadPlay == Play.AMBUSH && g.time - n.squadAt < .3) waited++; }
            if (i == 150) t.shot("squad-ambush-waiting");
            if (e.firstShot > 0 && dist < 0) { dist = 99; for (Npc n : hid) for (Npc q : prey) dist = Math.min(dist, n.distTo(q)); t.shot("squad-ambush-sprung"); }
        }
        e.report(); p.report();
        long together = opened.values().stream().filter(v -> v - e.firstShot < 2).count();
        System.out.printf("    (squad) waited %.1f s, sprung at %.1f m, %d shooting inside two seconds%n", e.firstShot < 0 ? -1 : e.firstShot - start, dist, together);
        t.need("they lie in wait first (" + waited + ")", waited > 200);
        t.need(String.format("nobody shoots till they're close (%.1f m)", dist), dist > 0 && dist < 15);
        t.need("then all of them at once (" + together + ")", together >= 3);
        t.need("it works", p.up() == 0);
        List<Npc> all = new ArrayList<>(hid); all.addAll(prey); clear(all);
    }

    /** He was here a minute ago. Five police walk the ground in a line till they find him. */
    static void squadManhunt() {
        t.section("Squad: a manhunt walks a line");
        int[] lot = yard(56, 30); crates(lot, new int[][]{{16, 5, 3}, {22, 14, 3}, {30, 22, 3}, {33, 7, 3}, {42, 13, 4}}); g.plannedEdits = false; t.frames(20);
        float mz = lot[1] + 15;
        List<Npc> cops = new ArrayList<>();
        Npc him = one(People.Kind.KINFOLK, lot[0] + 44, mz, "pistol", (float) Math.PI / 2); him.sneaking = true;
        him.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, him.x, him.z, Float.NaN, false, g.time + 200, "keeping very still");
        c.policeArms.fired(him);
        for (int i = 0; i < 6; i++) cops.add(one(People.Kind.POLICE, lot[0] + 4 + i % 2 * 1.5f, mz - 4 + i * 1.6f, i == 0 ? "carbine_rifle" : i == 1 ? "pump_shotgun" : "pistol", (float) -Math.PI / 2));
        t.frames(5); g.reviewCam = watch;
        for (Npc n : cops) { Hunt h = new Hunt(him.id, "he went this way", lot[0] + 9, mz, g.time, 90); h.vx = 2; h.joined = true; n.hunt = h; n.provokedUntil = g.time + 600; n.nextThink = 0; }
        Eye e = new Eye("manhunt", cops); double start = g.time, found = -1, apart = 0; int looks = 0, pics = 0; float reach = 0;
        for (int i = 0; i < 60 * 100 && found < 0; i++) {
            t.frames(1); e.look();
            for (Npc n : cops) if (n.fightTarget == him.id || g.law.inCustody(him)) found = g.time;
            List<Npc> line = new ArrayList<>(); for (Npc n : cops) if (n.squadPlay == Play.MANHUNT && g.time - n.squadAt < .3) line.add(n);
            if (line.size() >= 4 && i % 30 == 0) {
                double sum = 0; for (Npc a : line) { double best = 99; for (Npc b : line) if (a != b) best = Math.min(best, a.distTo(b)); sum += best; }
                apart += sum / line.size(); looks++; for (Npc a : line) reach = Math.max(reach, a.x - lot[0]);
                if (looks == 10 || looks == 24) t.shot("squad-manhunt-line-" + pics++);
            }
        }
        e.report();
        System.out.printf("    (squad) found after %.0f s, %.1f m to the next one along, got %.0f m down the lot%n", found < 0 ? -1 : found - start, looks == 0 ? 0 : apart / looks, reach);
        t.need("they do it together", share(e, Play.MANHUNT) > .8f && looks > 5);
        t.need("spread out, not a queue", looks > 0 && apart / looks > 2.2);
        t.need("they find him", found > 0);
        List<Npc> all = new ArrayList<>(cops); all.add(him); clear(all);
    }

    /** Eight on eight, long guns and short. Everybody's got something of their own to do. */
    static void squadWar() {
        t.section("Squad: eight soldiers' worth of trouble, both sides");
        int[] lot = yard(54, 34); crates(lot, new int[][]{{12, 6, 3}, {12, 15, 3}, {12, 25, 3}, {20, 10, 2}, {20, 21, 2}, {26, 4, 3}, {26, 27, 3}, {33, 10, 2}, {33, 21, 2}, {41, 6, 3}, {41, 15, 3}, {41, 25, 3}}); g.plannedEdits = false; t.frames(20);
        String[] a = {"assault_rifle", "smg", "pump_shotgun", "dmr", "pistol", "light_mg", "micro_smg", "heavy_pistol"};
        for (int i = 0; i < a.length; i++) if (rpg.item.Items.find(a[i]) == null) { System.out.println("    (diag) no gun called " + a[i]); a[i] = "assault_rifle"; }
        List<Npc> l = new ArrayList<>(), r = new ArrayList<>();
        for (int i = 0; i < 8; i++) { l.add(one(People.Kind.MAFIA, lot[0] + 13 + i % 2, lot[1] + 5 + i * 3.3f, a[i], (float) -Math.PI / 2)); r.add(one(People.Kind.KINFOLK, lot[0] + 40 - i % 2, lot[1] + 5 + i * 3.3f, a[7 - i], (float) Math.PI / 2)); }
        t.frames(10); g.reviewCam = watch; war(l, r); long held0 = c.recovery.held;
        Eye x = new Eye("war-family", l), y = new Eye("war-kinfolk", r); double start = g.time;
        for (int i = 0; i < 60 * 120 && x.up() > 0 && y.up() > 0 && !over(x, y); i++) { t.frames(1); x.look(); y.look(); if (i == 300 || i == 900) t.shot("squad-war-" + i); }
        x.report(); y.report();
        Set<Post> both = EnumSet.noneOf(Post.class); both.addAll(x.posts.keySet()); both.addAll(y.posts.keySet());
        System.out.printf("    (squad) over in %.0f s; jobs this fight %s; wounds held %d; jobs all run %s%n", g.time - start, both, c.recovery.held - held0, everDone);
        t.need("seven different jobs going at least (" + both.size() + ")", both.size() >= 7);
        t.need("nearly everybody gets a shot off (" + x.fired.size() + ", " + y.fired.size() + ")", x.fired.size() >= 5 && y.fired.size() >= 5);
        t.need("it ends", x.up() == 0 || y.up() == 0 || over(x, y));
        if (everDone.size() < 10) System.out.println("    (diag) never seen: " + EnumSet.complementOf(EnumSet.copyOf(everDone)));
        List<Npc> all = new ArrayList<>(l); all.addAll(r); clear(all);
    }
}
