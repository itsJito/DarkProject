package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.ai.People;
import dark.law.Enforcement;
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

/** Somebody loses it with a gun in the middle of town. Twice: once it's the player, once it isn't. */
final class CityChecksRampage {
    private CityChecksRampage() {}

    /** Everything worth knowing about how the town took it, written down as it happens. */
    private static final class Tape {
        final Actor shooter; final List<Npc> crowd; final double start = g.time;
        final int hits0 = c.firearms.hitLog.size();
        final Set<Long> before = new HashSet<>(c.enforcement.incidents.keySet());
        final Map<Integer, Double> starAt = new TreeMap<>();
        final Map<String, Double> arrived = new LinkedHashMap<>();
        final Map<String, Set<Long>> came = new LinkedHashMap<>();
        final Map<String, Integer> lines = new LinkedHashMap<>();
        final Map<String, Integer> doing = new TreeMap<>();
        final Map<Long, String> saying = new HashMap<>();
        final Set<Long> ran = new HashSet<>();
        final List<String> steps = new ArrayList<>();
        double firstShot = -1, known = -1, engaged = -1;
        int stars, peak, mostNear;
        final long shots0;
        Tape(Actor shooter, List<Npc> crowd) { this.shooter = shooter; this.crowd = crowd; shots0 = c.firearms.firedBy.getOrDefault(shooter.id, 0L); }

        double at() { return g.time - (firstShot < 0 ? start : firstShot); }
        String who(Npc n) {
            if (n.soldier) return "military";
            for (String r : c.enforcement.rosters.keySet()) for (String k : c.enforcement.rosters.get(r)) if (dark.ai.Residents.IDS.getOrDefault(k, 0L) == n.id) return r;
            return "officer";
        }
        void frame() {
            if (firstShot < 0 && c.firearms.firedBy.getOrDefault(shooter.id, 0L) > shots0) firstShot = g.time;
            if (known < 0) for (var in : c.enforcement.incidents.values()) if (!before.contains(in.id) && in.discovered && in.truth() == shooter.id) known = g.time;
            int now = c.enforcement.stars();
            if (now != stars) {
                steps.add(String.format(Locale.ROOT, "%.0fs %d>%d", at(), stars, now));
                if (now > peak) { for (int s = peak + 1; s <= now; s++) starAt.put(s, at()); peak = now; }
                stars = now;
            }
            int near = 0;
            for (Npc n : g.npcs) {
                if (!n.alive || !n.loaded) continue;
                if (n.watch() || n.soldier) {
                    float d = n.distTo(shooter);
                    if (d < 45) {
                        near++;
                        String w = who(n);
                        came.computeIfAbsent(w, k -> new HashSet<>()).add(n.id);
                        arrived.putIfAbsent(w, at());
                        if (n.fightTarget == shooter.id && engaged < 0) engaged = at();
                        if (Math.floorMod((long) (g.time * 60), 60L) == 0) doing.merge(n.goal + (n.duty == null ? "" : "/" + n.duty.kind) + " " + n.lastOutcome, 1, Integer::sum);
                    }
                    if (n.speech != null && !n.speech.equals(saying.put(n.id, n.speech))) lines.merge(n.speech, 1, Integer::sum);
                    if (n.speech == null) saying.remove(n.id);
                }
            }
            mostNear = Math.max(mostNear, near);
            for (Npc n : crowd) if (n.alive && (n.goal == Brain.Goal.FLEE || n.goal == Brain.Goal.HIDE || n.goal == Brain.Goal.SHELTER)) ran.add(n.id);
        }

        /** Who the police actually hit: {the shooter, bystanders, each other}, and how many the shooter did. */
        int[] hits() {
            int[] h = new int[4];
            for (int i = hits0; i < c.firearms.hitLog.size(); i++) {
                long[] r = c.firearms.hitLog.get(i);
                if (r[0] == shooter.id) { h[3]++; continue; }
                if (!(g.actor(r[0]) instanceof Npc o) || !o.watch() && !o.soldier) continue;
                Actor v = g.actor(r[1]);
                if (r[1] == shooter.id) h[0]++; else if (v instanceof Npc m && (m.watch() || m.soldier)) h[2]++; else h[1]++;
            }
            return h;
        }
        void print(String what) {
            int[] h = hits();
            System.out.printf(Locale.ROOT, "    (%s) first shot %.1fs in; police knew %.1fs after it; first engaged at %.1fs; stars %s (peak %d)%n", what, firstShot < 0 ? -1 : firstShot - start, known < 0 ? -1 : known - firstShot, engaged, steps, peak);
            for (var e : came.entrySet()) System.out.printf(Locale.ROOT, "    (%s) %-10s %2d came, the first after %.0fs%n", what, e.getKey(), e.getValue().size(), arrived.get(e.getKey()));
            System.out.printf("    (%s) most on scene at once %d; police rounds: %d on the shooter, %d on bystanders, %d on each other; the shooter hit %d%n", what, mostNear, h[0], h[1], h[2], h[3]);
            System.out.printf("    (%s) crowd: %d of %d ran or hid%n", what, ran.size(), crowd.size());
            doing.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(14).forEach(e -> System.out.printf("    (%s) officers, %3d s: %s%n", what, e.getValue(), e.getKey()));
            lines.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(24).forEach(e -> System.out.printf("    (%s) heard %dx: %s%n", what, e.getValue(), e.getKey()));
            for (var in : c.enforcement.incidents.values()) if (!before.contains(in.id)) {
                var l = in.links.get(shooter.id);
                System.out.printf("    (%s) case %d %s tier %d peak %d %s, victim %s, %s, %d reports%n", what, in.id, in.kind, in.tier, in.peak, in.pursuit, in.victim == 0 ? "-" : g.nameOf(in.victim), l == null ? "nobody named" : l.stage, in.reports.size());
            }
        }
    }

    /** More people about, up and down the street, so there's always somebody left to be horrible to. */
    private static void fill(float[] p, List<Npc> crowd) {
        for (int i = 0; i < 10; i++) {
            float[] q = CityChecks005.clearSpot(p[0] + (i - 5) * 5, p[1] + (i % 2 == 0 ? 7 : -7), 0, 0);
            crowd.add(People.make(g, People.Kind.CIVILIAN, q[0], q[1], 0));
        }
    }
    private static void tidy(List<Npc> crowd) { for (Npc n : crowd) if (n.alive) g.ai.discard(n); }

    /** Who they'd go for next: whoever's nearest and in the open, coppers first once the coppers are shooting back. */
    private static Actor prey(Actor p) {
        Actor best = null; float bd = 1e9f;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || c.recovery.isDowned(n) || g.law.inCustody(n)) continue;
            float d = n.distTo(p) * (n.fightTarget == p.id ? .5f : 1);
            if (n.distTo(p) > 45 || d >= bd || !g.vox.sight(p.x, p.y + 1.4f, p.z, n.x, n.chestY(), n.z)) continue;
            bd = d; best = n;
        }
        return best;
    }

    /**
     * The player walks into a crowd and starts shooting, then keeps going. Kept on their feet past the point where they'd
     * have dropped, so the whole ladder gets climbed; after that they're on their own.
     */
    static void playerRampage() {
        t.section("Stress: the player loses it");
        List<Npc> crowd = new ArrayList<>();
        c.enforcement.devWanted(0);
        float[] at = CityChecksStress.scene(8, crowd); fill(at, crowd);
        var p = g.player;
        g.teleport(p, at[0], DevCity.FLOOR, at[1]);
        CityChecksStress.prep(CityChecksStress.Prep.ARMED);
        var gun = p.eq.get(rpg.item.ItemDef.Slot.MAIN);
        int mag = dark.item.Guns.magazine(gun);
        gun.charges = mag;
        t.frames(30);
        Tape tape = new Tape(p, crowd);
        int blocks0 = c.roadblocks.raised; long dogs0 = c.k9.deployed;
        java.util.Random r = new java.util.Random(Long.getLong("rampage.seed", 11L));
        int topped = 0, clips = 0; double wouldHaveDied = -1, nextShot = g.time + .5, reload = -1, snap = 0; int snaps = 0;
        for (int i = 0; i < 60 * 240 && p.alive && c.law.state == dark.law.CityLaw.State.FREE; i++) {
            if (tape.peak >= 6 && tape.at() - tape.starAt.get(6) > 45) break;
            if (p.hp < p.maxHp() * .4f) { p.hp = p.maxHp(); topped++; if (wouldHaveDied < 0) wouldHaveDied = tape.at(); }
            Actor mark = prey(p);
            g.controller.in.forward = 0; g.controller.in.sprint = false;
            if (mark != null) {
                float yaw = (float) Math.atan2(-(mark.x - p.x), -(mark.z - p.z));
                if (i % 6 == 0) g.controller.snapTo(yaw);
                p.yaw = yaw;
                if (mark.distTo(p) > 14) g.controller.in.forward = 1;
                if (gun.charges <= 0 && reload < 0) { reload = g.time + 1.8; clips++; }
                if (reload > 0 && g.time >= reload) { gun.charges = mag; reload = -1; }
                if (reload < 0 && g.time >= nextShot && p.main() != null) {
                    var cam = g.controller; float off = (r.nextFloat() - .5f) * .05f * mark.distTo(p);
                    cam.cx = p.x; cam.cy = p.eyeY(); cam.cz = p.z;
                    cam.fx = mark.x - p.x + off; cam.fy = mark.y + 1.1f - cam.cy; cam.fz = mark.z - p.z - off;
                    c.firearms.fire(p, 0, 0);
                    nextShot = g.time + .45 + r.nextFloat() * .7;
                }
            } else if (i % 90 < 80) {
                // nobody left in sight: off down the road to find some more
                if (i % 90 == 0) g.controller.snapTo(p.yaw + (r.nextFloat() - .5f) * 1.6f);
                g.controller.in.forward = 1;
            }
            t.frames(1);
            tape.frame();
            if (g.time > snap && snaps < 8 && (snaps == 0 ? tape.at() > 4 : tape.mostNear > 0)) {
                snap = g.time + 22;
                g.reviewCam = new float[]{p.x + 11, p.y + 6.5f, p.z + 11, p.x, p.y + 1, p.z};
                t.shot("rampage-player-" + snaps++); g.reviewCam = null;
            }
        }
        g.controller.in.forward = 0; g.controller.in.sprint = false;
        tape.print("rampage");
        System.out.printf(Locale.ROOT, "    (rampage) would have gone down at %.0fs; propped up %d times; %d reloads; ended %s after %.0fs%n", wouldHaveDied, topped, clips, p.alive ? c.law.state.name() : "dead", tape.at());
        int[] h = tape.hits();
        double worst = 1e9; String fastest = "-"; Double last = null;
        for (var e : tape.starAt.entrySet()) { if (last != null && e.getKey() >= 5 && e.getValue() - last < worst) { worst = e.getValue() - last; fastest = (e.getKey() - 1) + " to " + e.getKey(); } last = e.getValue(); }
        t.need("the police hear about it inside twenty seconds", tape.known >= 0 && tape.known - tape.firstShot < 20);
        t.need("the first of them's there inside a minute (" + tape.arrived + ")", tape.arrived.values().stream().anyMatch(v -> v < 60));
        Double four = tape.starAt.get(4);
        // five takes another round of it after SWAT turn up. put down or cuffed before that is a better night for everybody
        t.need("a rampage gets to four stars, and past it if they can't stop it (peak " + tape.peak + ")", tape.peak >= 5 || four != null && tape.peak == 4 && c.enforcement.stars() == 0);
        t.need("five and six come one at a time (quickest " + fastest + ", " + (worst > 1e8 ? "-" : Math.round(worst) + "s") + ")", worst >= 4);
        t.need("somebody shuts a road (" + (c.roadblocks.raised - blocks0) + ")", c.roadblocks.raised > blocks0);
        t.need("the dogs come out (" + (c.k9.deployed - dogs0) + ")", c.k9.deployed > dogs0);
        t.need("SWAT turn out for it", tape.came.containsKey("tactical"));
        t.need("most of the street gets out of it (" + tape.ran.size() + " of " + crowd.size() + ")", tape.ran.size() * 10 >= crowd.stream().filter(n -> n.alive).count() * 7);
        t.need("no police round hits a bystander (" + h[1] + ")", h[1] == 0);
        t.need("no police round hits another copper (" + h[2] + ")", h[2] == 0);
        t.need("they talk to each other about it (" + tape.lines.size() + " different lines)", tape.lines.size() >= 6);

        // out of rounds and out of luck: nobody's holding them up now
        double alone = g.time; boolean over = false;
        gun.charges = 0;
        for (int i = 0; i < 60 * 150 && !over; i++) { t.frames(1); tape.frame(); over = !p.alive || c.law.state != dark.law.CityLaw.State.FREE || c.arrests.phase != dark.law.Arrests.Phase.NONE; }
        String how = !p.alive ? "shot dead" : c.law.state != dark.law.CityLaw.State.FREE || c.arrests.phase != dark.law.Arrests.Phase.NONE ? "arrested" : "still standing there";
        System.out.printf(Locale.ROOT, "    (rampage) left alone with an empty gun: %s after %.0fs%n", how, g.time - alone);
        t.need("standing there with an empty gun, it ends (" + how + ")", over);
        int late = 0;
        if (!p.alive) {
            long fired = c.firearms.shots;
            for (int i = 0; i < 60 * 8 && g.death.active && !g.death.choosing(); i++) t.frames(1);
            late = (int) (c.firearms.shots - fired);
            t.need("they stop shooting once it's over (" + late + " more rounds)", late <= 4);
            if (g.death.active) g.death.proceed();
            t.frames(60);
            t.need("dying clears the stars", c.enforcement.stars() == 0);
        }
        tidy(crowd);
        c.enforcement.devWanted(0);
    }

    /** Puts one on the books with a copper's word behind it, and says how many stars that makes. */
    private static int book(String kind, Actor victim) {
        long id = c.enforcement.newIncidentId(kind, c.me);
        var in = c.enforcement.incident(id, kind, g.player, g.player.x, g.player.z);
        if (victim != null) in.victim = victim.id;
        Long o = dark.ai.Residents.IDS.get("officer");
        c.enforcement.reportWith(id, "officer:" + o, c.me, Map.of("appearance", c.enforcement.appearanceOf(g.player)), .95f, 1f);
        t.frames(60);
        return c.enforcement.stars();
    }
    private static void wipe() { c.enforcement.devWanted(0); t.frames(60); }

    /** What each thing's worth, one at a time, and that nobody hears about the ones nobody saw. */
    static void starLadder() {
        t.section("Wanted: what gets you what");
        List<Npc> people = new ArrayList<>();
        float[] at = CityChecksStress.scene(9, people);
        g.teleport(g.player, at[0], DevCity.FLOOR, at[1]);
        g.ui.console.core.set("ai_disabled", "1");
        List<Npc> cops = new ArrayList<>();
        for (int i = 0; i < 6; i++) cops.add(People.make(g, People.Kind.POLICE, at[0] + 30 + i * 2, at[1] + 30, 0));
        try {
            wipe();
            long unseen = c.enforcement.newIncidentId("MURDER", c.me);
            c.enforcement.incident(unseen, "MURDER", g.player, g.player.x, g.player.z); t.frames(60);
            t.need("nobody saw it, nobody comes (" + c.enforcement.stars() + ")", c.enforcement.stars() == 0);
            for (String k : new String[]{"ASSAULT", "GUNFIRE", "BRANDISHING", "TRESPASS", "THEFT"}) { wipe(); int s = book(k, null); t.need(k.toLowerCase() + ": one star (" + s + ")", s == 1); }
            for (String k : new String[]{"EXPLOSION", "ROBBERY"}) { wipe(); int s = book(k, null); t.need(k.toLowerCase() + ": two stars (" + s + ")", s == 2); }
            wipe(); int s = book("ASSAULT", cops.get(0)); t.need("hitting a copper: two (" + s + ")", s == 2);
            wipe(); s = book("MURDER", people.get(0)); t.need("one dead: two (" + s + ")", s == 2);
            book("MURDER", people.get(1)); s = book("MURDER", people.get(2)); t.need("three dead: three (" + s + ")", s == 3);
            for (int i = 3; i < 5; i++) s = book("MURDER", people.get(i)); t.need("five dead: four (" + s + ")", s == 4);
            t.frames(60 * 50); s = c.enforcement.stars(); t.need("nearly a minute of nothing new: still four (" + s + ")", s == 4);
            for (int i = 5; i < 7; i++) s = book("MURDER", people.get(i)); t.need("two more: still four (" + s + ")", s == 4);
            for (int i = 0; i < 3; i++) s = book("MURDER", cops.get(i)); t.need("then three coppers: five (" + s + ")", s == 5);
            for (int i = 3; i < 5; i++) s = book("MURDER", cops.get(i)); t.need("two more of them: still five (" + s + ")", s == 5);
            s = book("MURDER", cops.get(5)); t.need("a third: six (" + s + ")", s == 6);
            wipe(); s = book("MURDER", cops.get(0)); t.need("one dead copper: three (" + s + ")", s == 3);
            book("MURDER", cops.get(1)); s = book("MURDER", cops.get(2)); t.need("three dead coppers: four (" + s + ")", s == 4);
        } finally { g.ui.console.core.set("ai_disabled", "0"); }
        wipe();
        for (Npc n : cops) g.ai.discard(n);
        tidy(people);
    }

    /** Somebody else loses it, and the player's just stood there. */
    static void berserkRampage() {
        t.section("Stress: somebody else loses it");
        List<Npc> crowd = new ArrayList<>();
        c.enforcement.devWanted(0);
        float[] at = CityChecksStress.scene(8, crowd); fill(at, crowd);
        Npc man = People.make(g, People.Kind.BERSERKER, at[0] + 1, at[1] + 1, 0);
        man.hostileToPlayer = false;
        Tape tape = new Tape(man, crowd);
        double over = -1, snap = 0; int snaps = 0; String how = "still at it";
        int medics = 0, blamed = 0, swaps = 0; long prey = 0;
        Set<Long> crews = new HashSet<>();
        for (int i = 0; i < 60 * 300; i++) {
            t.frames(1); tape.frame();
            if (man.fightTarget != prey) { prey = man.fightTarget; if (prey != 0) swaps++; }
            blamed = Math.max(blamed, c.enforcement.stars());
            for (Npc n : g.npcs) if (n.alive && n.loaded && c.ems.onCrew(n) && n.distTo(at[0], at[1]) < 40) crews.add(n.id);
            if (g.time > snap && snaps < 8 && (snaps == 0 ? tape.at() > 3 && tape.firstShot > 0 : tape.mostNear > 0)) {
                snap = g.time + (over < 0 ? 12 : 30);
                g.reviewCam = new float[]{man.x + 10, man.y + 6, man.z + 10, man.x, man.y + 1, man.z};
                t.shot("rampage-npc-" + snaps++); g.reviewCam = null;
            }
            if (over < 0 && CityChecksStress.down(man)) {
                over = g.time; how = !man.alive ? c.recovery.isDowned(man) ? "brought down" : "killed" : "in custody";
                tape.print("berserk");
                System.out.printf(Locale.ROOT, "    (berserk) %s %.0fs after the first shot; went for %d people%n", how, tape.at(), swaps);
            }
            if (over > 0 && g.time - over > 100) break;
        }
        if (over < 0) tape.print("berserk");
        medics = crews.size();
        int[] h = tape.hits();
        t.need("the police hear about it inside twenty seconds", tape.known >= 0 && tape.known - tape.firstShot < 20);
        t.need("the first of them's there inside a minute (" + tape.arrived + ")", tape.arrived.values().stream().anyMatch(v -> v < 60));
        t.need("more than a patrol pair turns out (" + tape.mostNear + " at once)", tape.mostNear >= 3);
        t.need("he's stopped inside three minutes (" + how + ")", over > 0 && over - tape.firstShot < 180);
        t.need("nobody blames the player for it (" + blamed + " stars)", blamed == 0);
        t.need("no police round hits a bystander (" + h[1] + ")", h[1] == 0);
        t.need("no police round hits another copper (" + h[2] + ")", h[2] == 0);
        t.need("most of the street gets out of it (" + tape.ran.size() + " of " + crowd.size() + ")", tape.ran.size() * 10 >= crowd.stream().filter(n -> n.alive).count() * 7);
        t.need("medics come in for the wounded (" + medics + ")", medics > 0);
        int hiding = 0; for (Npc n : crowd) if (n.alive && (n.goal == Brain.Goal.HIDE || n.goal == Brain.Goal.FLEE)) { hiding++; System.out.println("    (berserk) still " + n.goal + ": " + n.name + ", " + n.goalReason); }
        t.need("a minute and a half later the street's breathing again (" + hiding + " still hiding)", hiding <= 2);
        tidy(crowd); g.ai.discard(man);
        c.enforcement.devWanted(0);
    }
}
