package dark;

import static dark.CityChecks.*;

import dark.law.Narcotics;
import dark.law.Raids;
import dark.role.Compounds;
import dark.role.StreetSales;
import dark.world.DevCity;
import java.util.*;
import rpg.ai.Npc;

/** A man on a corner, somebody who didn't like it, and a door coming off. CITY_ONLY=cornerTip,cornerRaid */
final class CityChecksCorner {
    private CityChecksCorner() {}
    private static final int F = DevCity.FLOOR;
    private static Compounds.Site s; private static StreetSales.Seller sel; private static Npc man; private static List<Npc> crew, walkers;
    private static final Map<Long, String> last = new HashMap<>(); private static final Map<Long, Integer> lap = new HashMap<>();
    private static long evs; private static double t0, nextWalk, snapAt; private static int logged, filed, raidLog, snaps; private static Narcotics.Stage was; private static StreetSales.Step stepWas;
    private static double since() { return g.time - t0; }

    private static boolean open(double hour) {
        CityChecksEvents.bind(); CityChecksEvents.hour(hour); g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3); g.ui.console.core.set("ai_ignore_player", "1");
        for (int i = 0; i < 60 * 12 && (s = c.compounds.sites.stream().filter(q -> q.id.equals("CMP-DEV-03") && q.op != null).findFirst().orElse(null)) == null; i++) t.frames(1);
        t.need("the Kinfolk place is open", s != null && s.op.life == Compounds.Life.OPERATING); if (s == null) return false;
        for (int i = 0; i < 120 && (sel = c.streetSales.sellers.get(s.id)) == null; i++) t.frames(1);
        t.need("somebody's working the corner", sel != null); if (sel == null) return false;
        man = (Npc) g.actor(sel.id); crew = new ArrayList<>(); for (long id : s.op.staff) crew.add((Npc) g.actor(id));
        t.need("eight of them on the inside, and he isn't one (" + crew.size() + ")", crew.size() == 8 && !crew.contains(man));
        // clocked in already. the walk to work is the month's job, not this one's
        var spots = s.at('P'); int k = 0; for (Npc n : crew) { var a = spots.get(k++ % spots.size()); g.teleport(n, a.x(), s.floor, a.z()); }
        g.teleport(man, man.routine.postX, F, man.routine.postZ);
        float[] hide = c.compounds.outside(s, s.ways.getLast(), -4); g.teleport(g.player, man.routine.postX + 30, F, man.routine.postZ + 14); g.player.hp = g.player.maxHp();
        // people with somewhere to be, who happen to be going past
        walkers = new ArrayList<>(); for (Npc n : g.npcs) if (walkers.size() < 14 && n.alive && n.loaded && !n.watch() && !n.soldier && !n.dummy && n.routine != null && n.routine.employer == null && c.roles.crew(n.id) == null && c.market.dealerFor(n) == null && !c.ems.out(n) && n.duty == null) walkers.add(n);
        for (Npc n : walkers) lap.put(n.id, 0);
        t0 = g.time; evs = g.state.eventsTotal; nextWalk = 0; snapAt = 0; logged = filed = raidLog = snaps = 0; was = null; stages.clear(); had.clear(); filming = false; left = reels = 0; lastPhase = null; star = null; quitAt.clear(); bare.clear(); manSaid = ""; manBy = "nobody"; hurtAt.clear(); shotSeen.clear(); owed.clear(); wrong.clear(); passive.clear(); answered = 0; due = null; t.drawAll = false; stepWas = null; last.clear(); return true;
    }
    private static int out = 0;
    /** Sends the next one down the pavement and lets go of him. Whatever happens on the way is between him and Marcus. */
    private static void traffic() {
        if (g.time < nextWalk || walkers.isEmpty()) return;
        nextWalk = g.time + 9; Npc n = walkers.get(out++ % walkers.size()); if (!n.alive || n.duty != null || n.fightTarget != 0) return;
        for (var m : n.memories) if (m.pendingReport()) return;
        float px = man.routine.postX, pz = man.routine.postZ; boolean ew = px > s.x0 - 1 && px < s.x1 + 2; int way = out % 2 == 0 ? 1 : -1;
        float[] a = CityChecks005.clearSpot(px + (ew ? 24 * way : 0), pz + (ew ? 0 : 24 * way), 1, 1), b = {px - (ew ? 30 * way : 0), pz - (ew ? 0 : 30 * way)};
        if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
        g.teleport(n, a[0], F, a[1]); n.routine.forget(); n.nextThink = 0; n.yaw = n.wantYaw = (float) Math.atan2(-(b[0] - a[0]), -(b[1] - a[1]));
    }
    private static void frame() {
        t.frames(1); snap(); watch(); film();
        List<Npc> all = new ArrayList<>(crew); all.add(man); all.addAll(walkers); var f = c.narcotics.files.get(s.id);
        if (f != null) { for (long id : f.team) all.add((Npc) g.actor(id)); for (long id : f.patrol) all.add((Npc) g.actor(id)); if (g.actor(f.lead) instanceof Npc l) all.add(l); }
        for (Npc n : all) if (n != null && n.speech != null && !n.speech.equals(last.get(n.id))) { last.put(n.id, n.speech); System.out.printf("      [%5.1f] %s: %s%n", since(), n.name, n.speech); }
        long now = g.state.eventsTotal; if (now > evs) { for (var e : g.state.recent((int) Math.min(400, now - evs))) if (e.type().startsWith("Crime") || e.type().equals("EvidenceReported") || e.type().equals("BountyChanged") || e.type().equals("PersonArrested")) System.out.printf("      [%5.1f] (event) %s %s: %s%n", since(), e.type(), g.nameOf(e.actor()), e.payload()); evs = now; }
        for (; logged < c.streetSales.log.size(); logged++) System.out.printf("      [%5.1f] (corner) %s%n", since(), c.streetSales.log.get(logged));
        if (f != null) { for (; filed < f.log.size(); filed++) System.out.printf("      [%5.1f] (file) %s%n", since(), f.log.get(filed)); if (f.stage != was) { was = f.stage; stages.add(was); shot("file-" + was.name().toLowerCase()); }
            }
        if (sel.step != stepWas) { stepWas = sel.step; if (stepWas == StreetSales.Step.APPROACH && g.actor(sel.mark) instanceof Npc m) System.out.printf("      [%5.1f] (corner) after %s, %.0f m%n", since(), m.name, m.distTo(man)); if (stepWas == StreetSales.Step.ANSWER || stepWas == StreetSales.Step.PART) shot("corner-" + stepWas.name().toLowerCase()); }
        if (c.raids.now != null) for (; raidLog < c.raids.now.log.size(); raidLog++) System.out.printf("      [%5.1f] (raid) %s%n", since(), c.raids.now.log.get(raidLog));
    }
    private static final List<Narcotics.Stage> stages = new ArrayList<>();
    private static final Map<Long, Double> quitAt = new HashMap<>(), hurtAt = new HashMap<>(), shotSeen = new HashMap<>(), owed = new HashMap<>();
    private static String manSaid = "", manBy = "nobody";
    private static final Map<Long, Boolean> bare = new HashMap<>();
    private static final List<String> wrong = new ArrayList<>(), passive = new ArrayList<>(); private static int answered;
    /** Every blow a suspect takes off a copper, judged on what he was doing when it landed. And every time one of them shoots at police, whether anybody shot back. */
    private static void watch() {
        List<Npc> all = new ArrayList<>(crew); all.add(man); double police = -99;
        for (Npc o : g.npcs) if (o.watch() && o.gunShotAt > police) police = o.gunShotAt;
        var mk = c.apprehension.cases.get(man.id); if (mk != null && !mk.answer.isEmpty()) manSaid = mk.answer; if (mk != null && !mk.officers.isEmpty()) manBy = g.nameOf(mk.officers.getFirst());
        for (Npc n : all) {
            if (c.apprehension.surrendered(n.id)) quitAt.putIfAbsent(n.id, g.time); else quitAt.remove(n.id);
            boolean now = n.main() == null || n.sheathed; Boolean before = bare.put(n.id, now); boolean empty = before == null ? now : before;   // the hit itself knocks it out of his hand
            Double fired = shotSeen.put(n.id, n.gunShotAt);
            if (fired != null && n.gunShotAt > fired && g.actor(n.fightTarget) instanceof Npc at && at.watch()) owed.putIfAbsent(n.id, g.time);
            Double due = owed.get(n.id);
            if (due != null) {
                boolean seen = false; for (Npc o : g.npcs) if (o.watch() && o.alive && !c.recovery.isDowned(o) && o.distTo(n) < 25 && g.ai.canSee(o, n)) seen = true;
                if (police >= due) { answered++; owed.remove(n.id); }
                else if (CityChecksStress.down(n) || empty || quitAt.containsKey(n.id) || !seen) owed.remove(n.id);   // over, or nobody left with a shot at him
                else if (g.time - due > 5) { passive.add(n.name); owed.remove(n.id); }
            }
            double h = n.cs.lastHurt; Double was = hurtAt.put(n.id, h); if (was == null || h <= was || !(g.actor(n.cs.lastAttacker) instanceof Npc cop) || !cop.watch()) continue;
            Double q = quitAt.get(n.id); boolean shot = g.time - cop.gunShotAt < .5;
            String what = q != null && g.time - q > .1 && n.gunShotAt < q ? "after giving up" : n.restraint != 0 ? "in cuffs" : shot && empty ? "with nothing in their hands" : null;
            System.out.printf("      [%5.1f] (hit) %s by %s, %s, hand %s, last fired %.1f s ago%s%n", since(), n.name, cop.name, shot ? "shot (meant for " + g.nameOf(c.firearms.aimedAt.getOrDefault(cop.id, 0L)) + ")" : "struck", empty ? "empty" : n.main() == null ? "just dropped it" : n.main().id, g.time - n.gunShotAt, what == null ? "" : " <- " + what);
            if (what != null) wrong.add(n.name + " by " + cop.name + " " + what);
        }
    }
    /** Cut to it and let the picture catch up. One frame after a cut is mostly the last place we looked, which is how half a raid came out as sky. */
    private static void cut(float[] cam) {
        // the town's only drawn round the player, so he comes too. Never indoors: that's a stranger in their front room and they'd say so
        float k = (float) Math.max(.1, Math.hypot(cam[0] - cam[3], cam[2] - cam[5])), px = cam[0] + (cam[0] - cam[3]) / k * 2, pz = cam[2] + (cam[2] - cam[5]) / k * 2;
        if (!s.holds(px, pz) && !s.holds(cam[0], cam[2]) && g.vox.navigation.validPoint(px, F, pz, d -> false)) g.teleport(g.player, px, F, pz);
        else if (g.player.distTo(s.cx(), s.cz()) > 32) { float[] o = c.compounds.outside(s, s.ways.getFirst(), 12); g.teleport(g.player, o[0], F, o[1]); }
        g.reviewCam = cam; for (int i = 0; i < 60; i++) t.draw(); }
    private static boolean filming; private static String reel; private static int left, len, reels; private static Npc star; private static Raids.Phase lastPhase; private static int metSeen;
    private static final Set<String> had = new HashSet<>();
    /** Todd: ten pictures, every third frame, of each thing that matters. If it isn't on film nobody saw it. */
    private static void film() {
        var f = c.narcotics.files.get(s.id); var r = f == null ? null : f.raid(); if (t.shots == null || r == null) return;
        boolean on = r.phase != Raids.Phase.DONE && r.phase != Raids.Phase.SEARCH;
        if (on != filming) { filming = on; t.drawAll = on; if (!on) { g.reviewCam = null; left = 0; } }
        if (!on) return;
        if (left > 0) {
            if (star != null) { g.reviewCam[3] = star.x; g.reviewCam[4] = star.y + 1.05f; g.reviewCam[5] = star.z; }
            if (left % 3 == 0) t.shot(String.format("%02d-%s-%02d", reels, reel, (len - left) / 3)); left--; return;
        }
        int wall = 0; dark.law.Breaches.Breach at = null; for (var b : c.breaches.byDoor.values()) { wall += b.stacked.size(); if (at == null || b.stacked.size() > at.stacked.size()) at = b; }
        if (at != null && wall >= 4 && r.phase == Raids.Phase.STACK) { roll("stack", at.door, null); roll("line", at.door, null); }
        if (r.phase != lastPhase) { lastPhase = r.phase; if (at != null && r.phase == Raids.Phase.KNOCK) roll("knock", at.door, null); if (at != null && r.phase == Raids.Phase.ENTRY) roll("entry", at.door, null); }
        for (long id : r.suspects) if (left == 0 && g.actor(id) instanceof Npc n && n.alive) {
            if (n.restraint != 0) roll("cuffed " + n.name, null, n);
            else if (c.apprehension.surrendered(id)) roll("surrender " + n.name, null, n);
            else if (c.apprehension.cases.containsKey(id)) roll("contact " + n.name, null, n);
        }
    }
    private static void roll(String what, rpg.objects.Door d, Npc n) {
        what = what.replace(' ', '-'); if (left > 0 || reels >= 16 || !had.add(what)) return;
        float[] cam;
        if (d != null) { float[] o = c.compounds.outside(s, d, 5.5f); boolean ns = Math.abs(o[0] - d.x) < .1; cam = new float[]{o[0] + (ns ? 3 : 0), F + 1.75f, o[1] + (ns ? 0 : 3), d.x, F + 1.1f, d.z};
            // the end of the line: past the door on the thin side, close to the wall, looking back at their faces
            if (!what.equals("stack")) for (var b : c.breaches.byDoor.values()) if (b.door == d && !b.stacked.isEmpty()) {
                float ax = ns ? 1 : 0, az = ns ? 0 : 1, side = 0, ox = (o[0] - d.x) / 5.5f, oz = (o[1] - d.z) / 5.5f; for (long id : b.stacked) if (g.actor(id) instanceof Npc m) side += Math.signum((m.x - d.x) * ax + (m.z - d.z) * az);
                float w = side > 0 ? -1 : 1; cam = new float[]{d.x + ax * w * 2.9f + ox * 1.9f, F + 1.55f, d.z + az * w * 2.9f + oz * 1.9f, d.x - ax * w * .9f + ox * .4f, F + 1.3f, d.z - az * w * .9f + oz * .4f};
            }
        }
        else {
            // eye height, wherever in the room there's the longest clear look at them
            float bx = n.x, bz = n.z, best = 0;
            for (int k = 0; k < 24; k++) { float a = (float) (k * Math.PI / 12), dx = (float) Math.sin(a), dz = (float) Math.cos(a), q = 0; for (float e = .8f; e < 4.4f && g.vox.sight(n.x, n.eyeY(), n.z, n.x + dx * (e + .4f), F + 1.75f, n.z + dz * (e + .4f)); e += .3f) q = e; if (q > best + .2f) { best = q; bx = n.x + dx * q; bz = n.z + dz * q; } }
            if (best < 1.4f) { had.remove(what); return; }
            cam = new float[]{bx, F + 1.75f, bz, n.x, n.y + 1.05f, n.z};
        }
        reels++; reel = what; left = len = what.equals("knock") ? 84 : what.equals("entry") ? 60 : 30; star = n; cut(cam); System.out.printf("      [%5.1f] (film) %02d %s%n", since(), reels, what);
    }
    private static String fate(Npc n) {
        if (!n.alive) return "dead"; if (g.law.inCustody(n) || n.restraint != 0) return "in custody"; if (c.recovery.isDowned(n)) return "down";
        var k = c.apprehension.cases.get(n.id); if (k != null) return "wanted, " + k.step.name().toLowerCase(); return c.enforcement.warrantsAgainst(n.id) > 0 ? "got away, warrant out" : "";
    }
    /** When the raid's own log first says this, or -1. */
    private static double when(Raids.Raid r, String what) { for (String l : r.log) if (l.contains(what)) return Double.parseDouble(l.substring(0, l.indexOf(' '))); return -1; }
    private static String due; private static int dueIn;
    /** Asked for now, taken in a moment: drawn every frame till then, or the legs are still where they were a second ago. */
    private static void shot(String n) { if (t.shots == null || snaps >= 30 || t.drawAll || due != null) return; due = n; dueIn = 45; t.drawAll = true; }
    private static void snap() {
        if (due == null || --dueIn > 0) return;
        String n = due; due = null; if (n.startsWith("raid") || filming) { if (!filming) t.drawAll = false; return; } snaps++; Npc a = man; var f = c.narcotics.files.get(s.id);
        if (n.startsWith("file-watch") && f != null && g.actor(f.lead) instanceof Npc l) a = l;
        if (n.startsWith("file-muster") && !f.team.isEmpty()) a = (Npc) g.actor(f.team.getFirst());
        // the nearest one on the team to somebody inside: that's where it's happening
        if (n.startsWith("raid") && f != null) { double bd = 1e9; for (long id : f.team) if (g.actor(id) instanceof Npc q && !CityChecksStress.down(q)) for (Npc w : crew) if (!CityChecksStress.down(w) && q.distTo(w) < bd) { bd = q.distTo(w); a = q; } }
        float bx = a.x, bz = a.z, best = -1; for (int k = 0; k < 16; k++) { float ang = a.yaw + (float) (k * Math.PI / 8), dx = (float) Math.sin(ang), dz = (float) Math.cos(ang), d = .6f; while (d < 4.2f && !g.vox.solid((int) Math.floor(a.x + dx * (d + .4f)), F + 2, (int) Math.floor(a.z + dz * (d + .4f)))) d += .2f; if (d > best + .3f) { best = d; bx = a.x + dx * d; bz = a.z + dz * d; } }
        float[] cam = g.reviewCam; cut(new float[]{bx, F + 2.1f, bz, a.x, F + 1.2f, a.z}); t.shot(n + "-" + snaps); g.reviewCam = cam; t.drawAll = false;
    }

    /** The corner on its own: pitches, answers, sales, trips inside, and somebody ringing it in. */
    static void cornerTip() {
        t.section("Corner: he sells, somebody minds");
        if (!open(14)) return;
        long pot = c.ledger.balance("org:kinfolk"); int guilty = c.enforcement.warrantsAgainst(man.id);
        double by = g.time + 150; while (g.time < by && (sel.sold < 2 || c.narcotics.tipsTaken < 1 || sel.trips < 2)) { traffic(); frame(); }
        System.out.printf("    (corner) %d asked, %d bought, %d refused, %d trips in, %d tips, pot %+d%n", sel.asked, sel.sold, sel.refused, sel.trips, c.narcotics.tipsTaken, c.ledger.balance("org:kinfolk") - pot);
        t.need("he asks people (" + sel.asked + ")", sel.asked >= 3); t.need("some buy (" + sel.sold + ") and some don't (" + sel.refused + ")", sel.sold > 0 && sel.refused > 0);
        t.need("he goes in for more when he's out (" + sel.trips + ")", sel.trips > 0);
        t.need("somebody tells the police (" + c.narcotics.tipsTaken + ")", c.narcotics.tipsTaken > 0);
        t.need("it was nobody in a crew", c.narcotics.files.values().stream().flatMap(f -> f.tips.stream()).noneMatch(id -> c.roles.tight(id)));
        t.need("an offer nobody took isn't a crime on his sheet", c.enforcement.warrantsAgainst(man.id) == guilty || sel.sold > 0);
        t.need("money adds up (" + c.ledger.reconcile() + ")", c.ledger.reconcile() == null || c.ledger.reconcile().isEmpty());
    }
    /** All of it, first word to last crate. */
    static void cornerRaid() {
        t.section("Corner to raid: tip, watch, warrant, door");
        if (!open(14)) return;
        Narcotics.File f = null; double by = g.time + 620;
        while (g.time < by) { if (f == null || f.stage.ordinal() < Narcotics.Stage.MUSTER.ordinal()) traffic(); frame(); f = c.narcotics.files.get(s.id); if (f != null && f.stage.ordinal() >= Narcotics.Stage.SERVED.ordinal()) break; }
frame(); var order = List.of(Narcotics.Stage.TIP, Narcotics.Stage.WATCH, Narcotics.Stage.WARRANT, Narcotics.Stage.MUSTER, Narcotics.Stage.SERVED);
        // a tip can be picked up inside half a second: the file's own log has it even when no frame did
        if (f != null && !f.tips.isEmpty() && !stages.contains(Narcotics.Stage.TIP)) stages.addFirst(Narcotics.Stage.TIP);
        t.need("tip, watch, warrant, muster, door: each of them, in that order " + stages, stages.equals(order)); if (f != null && f.raid() != null) door(f);
    }
    /** The second half by itself: paper's signed, everybody's at work, the team's still at the station. */
    static void cornerDoor() {
        t.section("Corner: the door"); var f = wall(); if (f != null && f.raid() != null) door(f);
    }
    private static Narcotics.File wall() {
        double at = Double.parseDouble(System.getenv().getOrDefault("CORNER_HOUR", "15"));
        if (!open(at)) return null;
        for (int i = 0; i < (int) at * 7; i++) g.state.newRequestId();   // different dice, same door
        for (var d : s.ways) {
            float[] o = c.compounds.outside(s, d, 5); var l = c.breaches.survey(d, o[0], o[1]); int ok = 0; StringBuilder bad = new StringBuilder();
            for (var p : l) if (p.why() == null) ok++; else bad.append(String.format(" %.1f,%.1f %s;", p.x(), p.z(), p.why()));
            boolean way = g.vox.navigation.route(man.x, man.y, man.z, o[0], F, o[1], q -> !s.ways.contains(q), false, man.id, null, g.time) != null;
            System.out.printf("    (corner) %s, %s: %d places good, way round %s, bad:%s%n", d.name, d.locked ? "locked" : "open", ok, way, bad);
            t.need(d.name + ": room for three on the wall and a way round to it (" + ok + ", " + way + ")", ok >= 3 && way);
        }
        var f = c.narcotics.paper(s.id, man.id, man.routine.postX, man.routine.postZ); double by = g.time + 330;
        // the walk over isn't the question: they start where they were told to meet
        while (g.time < by && f.stage != Narcotics.Stage.MUSTER) frame();
        for (List<Long> l : List.of(f.team, f.patrol)) for (long id : l) if (g.actor(id) instanceof Npc n && n.duty != null) g.teleport(n, n.duty.x, F, n.duty.z);
        while (g.time < by && f.stage.ordinal() < Narcotics.Stage.SERVED.ordinal()) frame();
        // where each of them is on the way to the wall, and nobody indoors ahead of the knock
        Set<String> early = new TreeSet<>(); double nextLine = 0;
        by = Math.min(by, g.time + 45);
        while (g.time < by && f.raid() != null && f.raid().phase == Raids.Phase.STACK && !f.raid().blown) {
            frame(); boolean say = g.time > nextLine; if (say) nextLine = g.time + 4;
            for (long id : f.team) if (g.actor(id) instanceof Npc n) {
                if (f.raid().phase == Raids.Phase.STACK && f.raid().holds(n.x, n.z)) early.add(n.name);
                if (say) System.out.printf("      [%5.1f] (wall) %s at %.1f,%.1f, %s; %s going %s, failed %d, paused %.0f s%n", since(), n.name, n.x, n.z, n.lastOutcome, n.goal, n.hasGoalPos ? String.format("%.1f,%.1f", n.gx, n.gz) : "nowhere", n.failStreak, Math.max(0, n.navPauseUntil - g.time));
            }
        }
        Map<String, Integer> at2 = new TreeMap<>(); List<String> off = new ArrayList<>(); double gap = 9;
        for (long id : f.team) if (g.actor(id) instanceof Npc n) {
            String door = null; for (var b : c.breaches.byDoor.values()) if (b.stacked.contains(id)) door = b.door.name;
            System.out.printf("      [%5.1f] (wall) %s at %.1f,%.1f: %s%n", since(), n.name, n.x, n.z, door == null ? "nowhere, " + n.lastOutcome : door);
            if (door == null) off.add(n.name); else at2.merge(door, 1, Integer::sum);
            for (long o : f.team) if (o != id && g.actor(o) instanceof Npc m) gap = Math.min(gap, n.distTo(m));
        }
        List<String> ajar = new ArrayList<>(); for (var d : s.ways) if (d.open && !d.removed) ajar.add(d.name);
        t.need("every door's shut when they knock on it " + ajar, ajar.isEmpty());
        double took = f.raid() == null ? -1 : when(f.raid(), " KNOCK");
        t.need("all of them at their own place " + off, off.isEmpty()); t.need(String.format("nobody stood in anybody else (%.2f m)", gap), gap > .45);
        t.need("both doors covered " + at2, at2.size() == 2); t.need(String.format("on the wall inside half a minute (%.1f s)", took), took > 0 && took < 29.5);
        t.need("nobody's indoors before the knock " + early, early.isEmpty());
        t.need("the team gets there and goes (" + f.stage + ")", f.stage == Narcotics.Stage.SERVED);
        return f;
    }
    /** Signed too late to go tonight: it keeps till the morning. */
    static void cornerLate() {
        t.section("Corner: signed too late");
        if (!open(21.2)) return;
        var f = c.narcotics.paper(s.id, man.id, man.routine.postX, man.routine.postZ); for (int i = 0; i < 60 * 12; i++) frame();
        t.need("nobody goes at " + String.format("%.1f", g.state.hourOfDay()) + " (" + f.stage + ")", f.stage == Narcotics.Stage.WARRANT);
        CityChecksEvents.hour(5); for (int i = 0; i < 120; i++) frame(); f = c.narcotics.files.get(s.id);
        t.need("still good at five in the morning (" + f.stage + ")", f.stage == Narcotics.Stage.WARRANT);
        double went = -1; for (double h = 6.2; h < 21 && went < 0; h += 1) { CityChecksEvents.hour(h); for (int i = 0; i < 60 * 3 && went < 0; i++) { frame(); f = c.narcotics.files.get(s.id); if (f.stage == Narcotics.Stage.MUSTER) went = g.state.hourOfDay(); } }
        t.need(String.format("they go the next day, once the place is busy (%.1f, %s)", went, f.stage), went >= 6);
    }
    /** Just the wall: from the street to the knock, and not a second of what comes after. */
    static void cornerStack() { t.section("Corner: on the wall"); wall(); for (int i = 0; i < 100; i++) frame(); g.reviewCam = null; t.drawAll = false; }
    private static void door(Narcotics.File f) {
        double by;
        Raids.Raid r = f.raid(); int inside = r.suspects.size();
        t.need("all eight of them home when it lands (" + inside + ")", inside == 8);
        by = g.time + 300; double nextShot = 0; while (g.time < by && r.phase != Raids.Phase.DONE) { frame(); if (g.time > nextShot) { nextShot = g.time + 8; shot("raid-" + r.phase.name().toLowerCase()); } }
        t.need("the raid finishes (" + r.phase + ")", r.phase == Raids.Phase.DONE);
        for (int i = 0; i < 90; i++) frame();
        int cuffed = 0, down = 0, loose = 0; for (long id : r.suspects) { Npc n = (Npc) g.actor(id); if (g.law.inCustody(n) || n.restraint != 0) cuffed++; else if (!n.alive || c.recovery.isDowned(n)) down++; else { loose++; System.out.printf("      loose: %s, %s, %.0f m off%n", n.name, n.lastOutcome, n.distTo(s.cx(), s.cz())); } }
        int hurt = 0; for (long id : f.team) if (CityChecksStress.down((Npc) g.actor(id))) hurt++;
        System.out.printf("    (corner) raid: %d cuffed, %d down, %d loose; %d of %d tactical down; %d packages, %d guns, %d flushed; seller %s; %.0f s%n", cuffed, down, loose, hurt, f.team.size(), r.packages, r.guns, r.dumped, fate(man) + " (" + sel.nerve + ")", since());
        double met = when(r, " met by "), knock = when(r, " KNOCK"), entry = when(r, " ENTRY");
        t.need(String.format("knock, then in, then hands on people (knock %.1f, entry %.1f, first met %.1f%s)", knock, entry, met, r.blown ? ", shooting first" : ""), entry >= 0 && (r.blown || knock >= 0 && knock < entry && (met < 0 || met >= knock)));
        t.need("everybody made it to a door (" + r.astray + " didn't)", r.astray == 0);
        t.need("nobody shot who'd given up or had nothing in their hands " + wrong, wrong.isEmpty());
        t.need("shoot at the police and the police shoot back (" + answered + " answered, not " + passive + ")", passive.isEmpty());
        t.need("clear means looked at (" + r.clear() + " of " + r.rooms() + ")", r.clear() == r.rooms());
        List<String> lost = new ArrayList<>(); for (long id : r.suspects) if (fate((Npc) g.actor(id)).isEmpty()) lost.add(((Npc) g.actor(id)).name);
        t.need("everybody inside accounted for, by name " + lost, lost.isEmpty());
        // booking doesn't take a legal gun off them, so one still on its owner is where it should be
        Set<Long> held = new HashSet<>(r.theirs.keySet()); for (long id : r.suspects) if (g.actor(id) instanceof Npc n && n.alive) { if (n.main() != null) held.remove(n.eq.get(rpg.item.ItemDef.Slot.MAIN).origin); for (var grid : n.grids()) for (var k : grid.stacks()) if (k != null) held.remove(k.origin); }
        for (var o : g.objects.all()) if (o instanceof rpg.objects.Container b) for (var k : b.contents.stacks()) if (k != null) held.remove(k.origin);
        t.need("no gun of theirs unaccounted for (" + held.size() + " missing, " + r.guns + " bagged)", held.isEmpty()); t.need("they found what they came for (" + r.packages + ")", r.packages + r.dumped > 0);
        String did = (sel.nerve + " " + manSaid).trim();
        t.need("the man on the corner: " + fate(man) + " (" + did + ", by " + manBy + ")", !fate(man).isEmpty() && !did.isEmpty());
        t.need("the file's closed", c.narcotics.files.get(s.id).stage == Narcotics.Stage.CLOSED);
    }

    /** Up close: the ask, the answer, the handover, frame by frame. */
    static void cornerLook() {
        t.section("Corner: what it looks like");
        if (!open(16)) return;
        List<String> bad = new ArrayList<>(); int done = 0; double by = g.time + 200;
        while (g.time < by && done < 3) {
            t.drawAll = false; traffic(); frame();
            if (sel.step == StreetSales.Step.IDLE || sel.step == StreetSales.Step.RESTOCK || !(g.actor(sel.mark) instanceof Npc m) || m.distTo(man) > 6) continue;
            t.drawAll = true; String tag = "look" + ++done; float mx = (man.x + m.x) / 2, mz = (man.z + m.z) / 2;
            var a = t.motion.track(tag + " " + man.name, man, new MotionQa.Limits().pop(650).torso(.2f)); var b = t.motion.track(tag + " " + m.name, m, new MotionQa.Limits().pop(650).torso(.2f));
            for (int f = 0; f < 60 * 9 && sel.step != StreetSales.Step.IDLE; f++) {
                float dx = m.x - man.x, dz = m.z - man.z, d = Math.max(.1f, (float) Math.hypot(dx, dz)); mx += ((man.x + m.x) / 2 - mx) * .1f; mz += ((man.z + m.z) / 2 - mz) * .1f;
                g.reviewCam = new float[]{mx - dz / d * 3.4f, F + 1.7f, mz + dx / d * 3.4f, mx, F + 1.05f, mz}; frame();
                if (t.shots != null && f % 18 == 0) t.shot(tag + String.format("-%03d", f));
            }
            for (var r : List.of(a.report(), b.report())) { System.out.println("    (corner) " + r); if (!r.ok()) bad.add(r.toString()); }
            g.reviewCam = null;
        }
        t.drawAll = false; t.need("saw him work three people (" + done + ")", done == 3); t.need("nobody's joints pop (" + bad.size() + ")", bad.isEmpty());
    }
}
