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
        // they work late. Drop them in there at ten in the morning and they walk straight back out and get nicked in the street
        List<String> off = new ArrayList<>(); for (Npc n : crew) if (n.routine != null && !n.routine.onShift(hour)) off.add(n.name);
        t.need("they're all at work at this hour " + off, off.isEmpty()); if (!off.isEmpty()) return false;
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
    private static final Set<Long> harmlessly = new HashSet<>();   // shot with his own gun on nobody
    private static final Map<Long, Double> upAt = new HashMap<>(); private static final Set<String> froze = new TreeSet<>();
    private static final Map<Long, Double> hitAt = new HashMap<>(); private static final Map<Long, float[]> stoodAt = new HashMap<>(); private static Map<String, Integer> pushes = new HashMap<>();
    private static final Map<Long, Double> shouted = new HashMap<>(); private static final Map<Long, String> gunWas = new HashMap<>();
    private static final List<String> unwarned = new ArrayList<>(), wrong = new ArrayList<>(), passive = new ArrayList<>(); private static int answered;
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
            var cs = c.apprehension.cases.get(n.id); if (cs != null && !shouted.containsKey(n.id)) for (long id : cs.officers) if (g.actor(id) instanceof Npc o && o.speech != null && o.speechAt >= cs.stepAt - .1 && o.distTo(n) < 20) shouted.put(n.id, o.speechAt);
            // where his gun was the moment before, not after the round's knocked it sideways
            String gun = gunWas.get(n.id); { Npc at = null; double tight = .35; if (n.main() != null && !n.main().natural && !n.sheathed && n.cs.aim > .4f) for (Npc o : g.npcs) if (o.alive && o.loaded && o != n && o.distTo(n) < 20) { double a = Math.abs(Math.IEEEremainder(n.yaw - Math.atan2(-(o.x - n.x), -(o.z - n.z)), Math.PI * 2)); if (a < tight) { tight = a; at = o; } }
                // his gun's come up at a copper. How long till one of them does something about it, and who got there first
                boolean real = at != null && at.watch() && g.ai.canSee(at, n);   // through a wall doesn't count
                if (at == null && upAt.getOrDefault(n.id, 0d) < 0) upAt.remove(n.id);
                if (real && upAt.putIfAbsent(n.id, g.time) == null) System.out.printf("    (duel) %.2f %s has it up at %s%n", since(), n.name, at.name);
                Double up = upAt.get(n.id);
                if (up != null && up > 0) {
                    Npc back = null; for (Npc o : g.npcs) if (o.watch() && o.gunShotAt >= up && c.firearms.aimedAt.getOrDefault(o.id, 0L) == n.id) back = o;
                    if (back != null) { System.out.printf("    (duel) %.2f %s answered %s after %.2f s, %s%n", since(), back.name, n.name, back.gunShotAt - up, n.gunShotAt >= up ? n.name + " fired first or with him, at " + String.format("%.2f s", n.gunShotAt - up) : "no shot from " + n.name); if (back.gunShotAt - up > 1) froze.add(back.name + " " + String.format("%.1f s", back.gunShotAt - up)); upAt.put(n.id, -1d); }
                    else if (!real || !n.alive || n.reacting || c.apprehension.surrendered(n.id)) upAt.remove(n.id);
                    else if (g.time - up > 1) { froze.add("nobody answered " + n.name); System.out.printf("    (duel) %.2f nobody's answered %s in a second%n", since(), n.name); upAt.put(n.id, -1d); }
                }
                gunWas.put(n.id, at != null ? "pointed at " + at.name : n.main() == null || n.sheathed ? "no gun out" : String.format("not pointed at anybody (up %.1f)", n.cs.aim)); }
            double h = n.cs.lastHurt; Double was = hurtAt.put(n.id, h); if (was == null || h <= was || !(g.actor(n.cs.lastAttacker) instanceof Npc cop) || !cop.watch()) continue;
            Double q = quitAt.get(n.id); boolean shot = g.time - cop.gunShotAt < .5;
            String what = q != null && g.time - q > .1 && n.gunShotAt < q ? "after giving up" : n.restraint != 0 ? "in cuffs" : shot && empty ? "with nothing in their hands" : null;
            System.out.printf("      [%5.1f] (hit) %s by %s, %s, hand %s, last fired %.1f s ago%s%n", since(), n.name, cop.name, shot ? "shot (meant for " + g.nameOf(c.firearms.aimedAt.getOrDefault(cop.id, 0L)) + ")" : "struck, not shot", empty ? "empty" : n.main() == null ? "just dropped it" : n.main().id, g.time - n.gunShotAt, what == null ? "" : " <- " + what);
            if (shot && gun != null && !gun.startsWith("pointed")) harmlessly.add(n.id);
            Double told = shouted.get(n.id); boolean shotAny = n.gunShotAt > t0;
            if (shot) { System.out.printf("      [%5.1f] (hit) %s's gun was %s; %s%n", since(), n.name, gun, told == null ? "never shouted at" : String.format("shouted at %.1f s before", g.time - told));
                Double hit = hitAt.put(n.id, g.time); if (!shotAny && gun != null && !gun.startsWith("pointed") && (hit == null || g.time - hit > 1)) unwarned.add(n.name + " by " + cop.name + ", " + gun); }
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
        if (on != filming) { filming = on; if (!on) { t.drawAll = false; g.reviewCam = null; left = 0; } }
        if (!on) return;
        // the walk over costs as much to draw as the raid does, and nobody's watching it
        int close = 0; for (long id : f.team) if (g.actor(id) instanceof Npc n && c.breaches.off(n) >= 0 && c.breaches.off(n) < 4) close++;
        t.drawAll = at0 != null || usher != null || left > 0 || r.phase != Raids.Phase.STACK || close >= 4;
        for (List<Long> l : List.of(f.team, f.patrol, new ArrayList<>(r.suspects))) for (long id : l) if (g.actor(id) instanceof Npc n) grounded(n);
        // where everybody is when the quiet starts: after that one of them steps in to knock
        // nobody who isn't police within reach of a man on the wall
        if (r.setAt >= 0 && r.phase.ordinal() <= Raids.Phase.KNOCK.ordinal()) for (long id : f.team) if (g.actor(id) instanceof Npc n) for (Npc m : g.npcs) if (m.alive && m.loaded && !m.watch() && !r.suspects.contains(m.id) && m.distTo(n) < 3) strays.add(m.name);
        if (r.setAt >= 0 && offAt.isEmpty()) for (long id : f.team) if (g.actor(id) instanceof Npc n) { offAt.put(n.name, Math.round(c.breaches.off(n) * 100) / 100.0); if (c.breaches.inTheDoor(n)) mouth.add(n.name); }
        // the other side of the street
        if (crowd) {
            if (usher == null && close >= 4 && r.phase == Raids.Phase.STACK) {
                for (long id : f.patrol) if (g.actor(id) instanceof Npc n && n.duty != null && n.duty.arrived() && (usher == null || n.distTo(s.cx(), s.cz()) < usher.distTo(s.cx(), s.cz()))) usher = n;
                if (usher == null) return;
                // three people who happened to be coming past. What they do about it's up to them
                for (Npc n : g.npcs) {
                    if (gawpers.size() == 3) break;
                    if (!n.alive || !n.loaded || n.watch() || n.soldier || n.routine == null || n.goal != rpg.ai.Brain.Goal.CITY || c.roles.crew(n.id) != null || n.duty != null || s.holds(n.x, n.z)) continue;
                    for (int k = 0; k < 24; k++) {
                        float a = (float) (k * Math.PI / 12 + gawpers.size() * 2), q = 3.5f + gawpers.size(), x = usher.x + q * (float) Math.sin(a), z = usher.z + q * (float) Math.cos(a);
                        if (s.holds(x, z) || !g.vox.navigation.validPoint(x, F, z, w -> false) || !g.vox.sight(usher.x, F + 1.5f, usher.z, x, F + 1.5f, z)) continue;
                        g.teleport(n, x, F, z); gawpers.add(n); break;
                    }
                }
                CityChecksReel.film("crowd", astratto.cam.AstrattoCam.Size.WIDE, astratto.cam.AstrattoCam.Angle.ANY, List.of(usher), gawpers);
            }
            return;
        }
        // the whole of it: the last man in, the quiet, the arm going up, the fist
        if (at0 != null) {
            Npc k = c.breaches.first(at0); double rap = at0.door.rapAt;
            if (r.setAt >= 0 && had.add("m1")) t.reel.mark("it goes quiet");
            // he's out from the wall: whatever shot it's got now, it keeps
            if (k != null && k.entry == rpg.actor.Actor.Entry.KNOCK && k.entryT(g.time) > .8f && had.add("held")) CityChecksReel.hold(true);
            if (rap > 0 && rap != lastRap && raps < 4) { lastRap = rap; t.reel.mark("rap " + ++raps); if (k != null) touch.add(fromDoor(at0.door, k)); }
            if (raps == 4 && g.time - rap > 1) CityChecksReel.hold(false);
            if (k != null && r.setAt >= 0) { seenOf++; if (g.reviewCam == null || !clear(g.reviewCam, k, new float[]{k.x, k.eyeY(), k.z})) covered++; }
            if (rap > 0 && g.time - rap > 2.5 || at0.door.open && r.phase == Raids.Phase.ENTRY && g.time - r.since > 2) { t.cut(); at0 = null; }
            return;
        }
        // the room, from the sofa: running before the door goes, or the first second's missed
        if (room != null) {
            double went = -1; for (var b : c.breaches.byDoor.values()) if (b.open && b.openedAt > went) went = b.openedAt;
            if (went > 0 && had.add("m3")) t.reel.mark("the door goes");
            if (went > 0 && g.time - went > 45) { t.cut(); room = null; }   // past the shooting: the cuffs, the all clear, who walks out
            return;
        }
        if (r.phase == Raids.Phase.KNOCK && had.contains("knock") && !had.contains("room") && g.time > nextRoom) {
            var d = s.ways.getFirst(); for (var w : s.ways) if (!w.locked) d = w;
            final var by = d; List<Npc> in = new ArrayList<>(); for (Npc n : crew) if (n.alive && s.holds(n.x, n.z)) in.add(n);
            in.sort(java.util.Comparator.comparingDouble(n -> n.distTo(by.x, by.z)));
            // one bad moment isn't the end of it: somebody else in front, and again, till there's a shot or there's no door
            nextRoom = g.time + .4; if (in.size() > 2) { java.util.Collections.rotate(in, -(roomTry++ % in.size())); int lead = roomTry % 3 == 0 ? 1 : 2;
                if (CityChecksReel.film("room", astratto.cam.AstrattoCam.Size.WIDE, astratto.cam.AstrattoCam.Angle.ANY, List.copyOf(in.subList(0, lead)), List.copyOf(in.subList(lead, in.size())))) { room = by; had.add("room"); return; } }
        }
        int up = 0; for (var b : c.breaches.byDoor.values()) up += b.stacked.size();
        if (r.phase == Raids.Phase.STACK && up >= 5 && !had.contains("knock")) for (int dark = 0; dark < 2; dark++) for (var b : c.breaches.byDoor.values()) {
            Npc k = c.breaches.first(b); if (k == null || b.door.open != propped || b.stacked.size() < 2 || dark == 0 && !lit(b.door)) continue;
            List<Npc> mates = new ArrayList<>(); for (long id : b.stacked) if (id != k.id && g.actor(id) instanceof Npc n) mates.add(n);
            left = 0;
            // he's looking along the wall at the door now and square into it when he knocks: his front now is his side then
            if (CityChecksReel.film("knock", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.THREE_QUARTER, List.of(k), mates)) { had.add("knock"); at0 = b; return; }
        }
        if (left > 0) {
            if (star != null) { g.reviewCam[3] = star.x; g.reviewCam[4] = star.y + 1.05f; g.reviewCam[5] = star.z; }
            if (left % 3 == 0) t.shot(String.format("%02d-%s-%02d", reels, reel, (len - left) / 3)); left--; return;
        }
        int wall = 0; dark.law.Breaches.Breach at = null; for (var b : c.breaches.byDoor.values()) { wall += b.stacked.size(); if (at == null || b.stacked.size() > at.stacked.size()) at = b; }
        if (at != null && wall >= 4 && r.phase == Raids.Phase.STACK) { roll("stack", at.door, null); }
        if (r.phase != lastPhase) { lastPhase = r.phase; if (at != null && r.phase == Raids.Phase.ENTRY) roll("entry", at.door, null); }
        for (long id : r.suspects) if (left == 0 && g.actor(id) instanceof Npc n && n.alive) {
            if (n.restraint != 0) roll("cuffed " + n.name, null, n);
            else if (c.apprehension.surrendered(id)) roll("surrender " + n.name, null, n);
            else if (c.apprehension.cases.containsKey(id)) roll("contact " + n.name, null, n);
        }
    }
    /** How far it is from there to the nearest thing you'd bark your shins on, up to 2 m. */
    private static double room(float x, float z) {
        double best = 2;
        for (int bx = (int) Math.floor(x) - 2; bx <= Math.floor(x) + 2; bx++) for (int bz = (int) Math.floor(z) - 2; bz <= Math.floor(z) + 2; bz++)
            if (g.vox.solid(bx, F, bz) || g.vox.solid(bx, F + 1, bz)) best = Math.min(best, Math.hypot(Math.max(0, Math.max(bx - x, x - bx - 1)), Math.max(0, Math.max(bz - z, z - bz - 1))));
        return best;
    }
    private static rpg.objects.Door room; private static double lastRap; private static int raps; private static final List<Double> touch = new ArrayList<>();
    /** Gap between his knuckles and the wood (m). Off the side of the door counts as well. */
    private static double nextRoom; private static int roomTry;
    private static double fromDoor(rpg.objects.Door d, Npc k) {
        float[] o = c.compounds.outside(s, d, 1); float ox = o[0] - d.x, oz = o[1] - d.z, hx = (k.sheathed ? k.hand : k.offHand)[0] - d.x, hz = (k.sheathed ? k.hand : k.offHand)[2] - d.z;
        double out = hx * ox + hz * oz - .05 - .1, side = Math.abs(hx * oz - hz * ox) - Math.max(1, d.cells.length) * .5;   // half a leaf, half a fist
        return Math.round((Math.max(0, out) + Math.max(0, side)) * 100) / 100.0;
    }
    private static boolean crowd; private static final List<Npc> gawpers = new ArrayList<>(); private static Npc usher; private static final Set<String> strays = new TreeSet<>();
    private static final Map<Long, double[]> away = new HashMap<>();
    private static final Map<Long, Double> upSince = new HashMap<>();
    /** Nothing under him and he's not falling, for half a second: he's hanging on the wall. */
    private static void grounded(Npc n) {
        boolean held = !n.alive || n.reacting || n.ragdoll != 0 || !n.loaded;
        for (int k = 0; k < 5 && !held; k++) held = g.vox.solid((int) Math.floor(n.x + (k == 1 ? .25f : k == 2 ? -.25f : 0)), (int) Math.floor(n.y - .2f), (int) Math.floor(n.z + (k == 3 ? .25f : k == 4 ? -.25f : 0)));
        if (held) { upSince.remove(n.id); return; }
        if (g.time - upSince.computeIfAbsent(n.id, k -> g.time) > .5 && air.get(n.name) == null) System.out.printf("    (air) %.1f %s %.2f up at %.1f,%.1f, %s%n", since(), n.name, n.y - F, n.x, n.z, n.lastOutcome);
        if (g.time - upSince.computeIfAbsent(n.id, k -> g.time) > .5) air.merge(n.name, Math.round((n.y - F) * 100) / 100.0, Math::max);
    }
    private static final Map<String, Double> offAt = new TreeMap<>(); private static final Set<String> mouth = new TreeSet<>(); private static final Map<String, Double> air = new TreeMap<>();
    private static dark.law.Breaches.Breach at0; private static int covered, seenOf;
    /** Nobody's back between the lens and that. */
    private static boolean clear(float[] cam, Npc who, float[] p) {
        if (!g.vox.sight(cam[0], cam[1], cam[2], p[0], p[1], p[2])) return false;
        for (Npc o : g.npcs) {
            if (o == who || !o.alive || !o.loaded || o.distTo(who) > 6) continue;
            float dx = p[0] - cam[0], dz = p[2] - cam[2], u = Math.clamp(((o.x - cam[0]) * dx + (o.z - cam[2]) * dz) / Math.max(.01f, dx * dx + dz * dz), 0, 1);
            if (Math.hypot(cam[0] + dx * u - o.x, cam[2] + dz * u - o.z) < .42) return false;
        }
        return true;
    }
    /** The sun's on that door. */
    private static boolean lit(rpg.objects.Door d) {
        float[] o = c.compounds.outside(s, d, 1), v = t.gfx.toSun; float k = 24;
        return v[1] > .05f && (o[0] - d.x) * v[0] + (o[1] - d.z) * v[2] > .05f && g.vox.sight(o[0], F + 1.4f, o[1], o[0] + v[0] * k, F + 1.4f + v[1] * k, o[1] + v[2] * k);
    }
    private static void roll(String what, rpg.objects.Door d, Npc n) {
        float[] cam;
        what = what.replace(' ', '-'); if (left > 0 || reels >= 16 || !had.add(what)) return;
        if (d != null) { float[] o = c.compounds.outside(s, d, 5.5f); boolean ns = Math.abs(o[0] - d.x) < .1; cam = new float[]{o[0] + (ns ? 3 : 0), F + 1.75f, o[1] + (ns ? 0 : 3), d.x, F + 1.1f, d.z};
        }
        else {
            // eye height, wherever in the room there's the longest clear look at them
            float bx = n.x, bz = n.z, best = 0;
            for (int k = 0; k < 24; k++) { float a = (float) (k * Math.PI / 12), dx = (float) Math.sin(a), dz = (float) Math.cos(a), q = 0; for (float e = .8f; e < 4.4f && g.vox.sight(n.x, n.eyeY(), n.z, n.x + dx * (e + .4f), F + 1.75f, n.z + dz * (e + .4f)); e += .3f) q = e; if (q > best + .2f) { best = q; bx = n.x + dx * q; bz = n.z + dz * q; } }
            if (best < 1.4f) { had.remove(what); return; }
            cam = new float[]{bx, F + 1.75f, bz, n.x, n.y + 1.05f, n.z};
        }
        reels++; reel = what; left = len = what.equals("entry") ? 60 : what.equals("stack") ? 9 : 30; star = n; cut(cam); System.out.printf("      [%5.1f] (film) %02d %s%n", since(), reels, what);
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
    /** The man on the corner's off round the block, so nobody yells. With him there it's the loud version. */
    private static boolean quiet;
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
        if (quiet) spot: for (int q = 90; q > 60; q -= 5) for (int k = 0; k < 24; k++) {
            float x = s.cx() + q * (float) Math.sin(k * Math.PI / 12), z = s.cz() + q * (float) Math.cos(k * Math.PI / 12);
            if (g.vox.navigation.validPoint(x, F, z, d -> false)) { g.teleport(man, x, F, z); break spot; }
        }
        while (g.time < by && f.stage.ordinal() < Narcotics.Stage.SERVED.ordinal()) frame();
        // where each of them is on the way to the wall, and nobody indoors ahead of the knock
        if (propped) for (var d : s.ways) if (!d.locked) { d.setOpen(g, true, null, g.state.newRequestId()); d.autoOpened = false; }
        Set<String> early = new TreeSet<>(); double nextLine = 0; Map<Long, Double> got = new LinkedHashMap<>();
        by = Math.min(by, g.time + 45);
        while (g.time < by && f.raid() != null && f.raid().phase == Raids.Phase.STACK && !f.raid().blown) {
            frame(); boolean say = g.time > nextLine;
            for (var b : c.breaches.byDoor.values()) for (long id : b.stacked) got.putIfAbsent(id, since());
            // running away from where he's going: what's he going round?
            for (long id : f.team) if (g.actor(id) instanceof Npc n && n.hasGoalPos && Math.hypot(n.gx - n.x, n.gz - n.z) < 12) {
                double d = Math.hypot(n.gx - n.x, n.gz - n.z); double[] w = away.computeIfAbsent(id, k -> new double[]{n.gx, n.gz, d, 0});
                if (Math.hypot(w[0] - n.gx, w[1] - n.gz) > .3) { away.put(id, new double[]{n.gx, n.gz, d, 0}); continue; }
                w[2] = Math.min(w[2], d); if (d < w[2] + 1.5 || w[3] > 0) continue; w[3] = 1;
                StringBuilder in = new StringBuilder(); float gx = n.gx, gz = n.gz;
                for (int dz = -2; dz <= 2; dz++) { for (int dx = -3; dx <= 3; dx++) { int x = (int) Math.floor(gx) + dx, z = (int) Math.floor(gz) + dz; in.append(g.vox.solid(x, F, z) ? '#' : g.vox.solid(x, F + 1, z) ? '^' : !g.vox.solid(x, F - 1, z) ? 'o' : g.vox.navigation.validPoint(x + .5f, F, z + .5f, q -> true) ? '.' : 'x'); } in.append(dz < 2 ? " / " : ""); }
                StringBuilder who = new StringBuilder(); for (Npc m : g.npcs) if (m != n && m.alive && m.loaded && Math.hypot(m.x - gx, m.z - gz) < 2) who.append(m.name).append(String.format(" %.1f,%.1f; ", m.x, m.z));
                StringBuilder legs = new StringBuilder(); if (n.legs != null) for (int k = Math.max(0, n.legAt - 1); k < Math.min(n.legs.length, n.legAt + 4); k++) { float[] q = rpg.ai.Waypoints.point(n.legs[k]); legs.append(String.format("%.1f,%.1f (%.2f clear) ", q[0], q[1], room(q[0], q[1]))); }
                legs.append(String.format("; this one %.2f clear, straight line %s", room(gx, gz), g.vox.sight(n.x, F + .5f, n.z, gx, F + .5f, gz) ? "open" : "blocked"));
                System.out.printf("      [%5.1f] (away) %s at %.1f,%.1f runs from %.1f,%.1f, got within %.1f; cells round it %s; people by it: %s next points %s%n", since(), n.name, n.x, n.z, n.gx, n.gz, w[2], in, who, legs);
            } if (say) nextLine = g.time + 4;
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
        StringBuilder order = new StringBuilder(); for (var e : got.entrySet()) order.append(String.format("%s %.1f, ", g.actor(e.getKey()) instanceof Npc n ? n.name : "?", e.getValue()));
        System.out.println("    (wall) got there, first to last: " + order + (off.isEmpty() ? "" : "never: " + off));
        List<String> ajar = new ArrayList<>(); for (var b : c.breaches.byDoor.values()) if (b.door.open && !b.door.removed) { if (b.knocker != 0) ajar.add(b.door.name);
            StringBuilder by2 = new StringBuilder(); for (Npc n : g.npcs) if (n.alive && n.loaded && n.distTo(b.door.x, b.door.z) < 3) by2.append(String.format("%s %.1f m (%s), ", n.name, n.distTo(b.door.x, b.door.z), n.lastOutcome));
            System.out.printf("    (ajar) %s stood open, shuts itself %b, by it: %s%n", b.door.name, b.door.autoOpened, by2); }
        t.need("nobody's knocking on an open door " + ajar, ajar.isEmpty());
        double took = f.raid() == null ? -1 : when(f.raid(), " KNOCK"); boolean early2 = took < 0 && f.raid() != null && f.raid().blown;
        if (early2) took = when(f.raid(), "shooting before the knock");   // somebody inside opened up first: no knock to wait for
        t.need("all of them at their own place " + off, off.isEmpty()); t.need(String.format("nobody stood in anybody else (%.2f m)", gap), gap > .45);
        t.need("both doors covered " + at2, at2.size() == 2); t.need(String.format("on the wall inside half a minute (%.1f s%s)", took, early2 ? ", shot at first, no knock" : ""), took > 0 && took < 29.5);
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
    static void cornerStack() { t.section("Corner: on the wall"); quiet = true; wall();
        t.need("everybody's within a hand of his exact place when it goes quiet " + offAt, !offAt.isEmpty() && offAt.values().stream().allMatch(v -> v >= 0 && v <= .2));
        t.need("nobody's stood in front of the door " + mouth, !offAt.isEmpty() && mouth.isEmpty());
        for (int i = 0; i < 170; i++) frame(); g.reviewCam = null;
        t.need("everybody's feet are on the ground " + air, air.isEmpty());
        t.need("nobody off the street in amongst them " + strays, strays.isEmpty());
        t.need("his fist's on the door every time, not in the air or on the frame " + touch, t.shots == null || touch.size() == 4 && touch.stream().allMatch(v -> v <= .05));
        t.need("four raps (" + raps + ")", t.shots == null || raps == 4);
        if (t.shots != null) t.need("the knock's on film and nobody's back is in the way (" + covered + " of " + seenOf + " frames covered)", seenOf > 200 && covered * 20 < seenOf);
        t.drawAll = false; }
    /** Can you walk from one room to the next in there, or is it round the block every time? CITY_ONLY=cornerFloor */
    static void cornerFloor() {
        t.section("Corner: room to room"); if (!open(15)) return;
        floor("quiet"); for (var d : s.inner) { d.setLocked(g, false); d.setOpen(g, true, null, g.state.newRequestId()); } for (int i = 0; i < 40; i++) frame(); floor("doors open"); paces();
    }
    private static double onFoot(float[] a, float[] b) {
        int[] r = g.vox.navigation.route(a[0], F, a[1], b[0], F, b[1], q -> true, false, 0, null, g.time, true); if (r == null) return -1;
        double m = 0; float px = a[0], pz = a[1]; for (int leg : r) { float[] q = rpg.ai.Waypoints.point(leg); m += Math.hypot(q[0] - px, q[1] - pz); px = q[0]; pz = q[1]; } return m;
    }
    /** Same trips counted in rooms and in metres: how far, how long it takes to work out, and does it ever get worse. */
    private static void paces() {
        var nav = g.vox.navigation; var dice = new java.util.Random(23); List<float[][]> trips = new ArrayList<>(); trips.add(new float[][]{{279.6f, 417.5f}, {267.5f, 424.5f}});
        for (int tries = 0; trips.size() < 300 && tries < 60000; tries++) {
            float ax = 100 + dice.nextInt(400) + .5f, az = 200 + dice.nextInt(400) + .5f; double turn = dice.nextDouble() * Math.PI * 2, far = 8 + dice.nextInt(60); float bx = (float) Math.floor(ax + Math.sin(turn) * far) + .5f, bz = (float) Math.floor(az + Math.cos(turn) * far) + .5f;
            if (nav.validPoint(ax, F, az, q -> true) && nav.validPoint(bx, F, bz, q -> true)) trips.add(new float[][]{{ax, az}, {bx, bz}});
        }
        for (var p : trips) onFoot(p[0], p[1]);   // the map's built now, neither of them pays for it
        double[][] m = new double[2][trips.size()]; boolean was = rpg.ai.RuntimeNavigation.metres; double[] ms = new double[2], worst = new double[2]; long[] rooms = new long[2], cells = new long[2];
        try { for (int round = 0; round < 4; round++) for (int k = 0; k < 2; k++) { rpg.ai.RuntimeNavigation.metres = k == 1; long r0 = nav.regionExpansions, c0 = nav.expansions;
            for (int i = 0; i < trips.size(); i++) { long t0 = System.nanoTime(); m[k][i] = onFoot(trips.get(i)[0], trips.get(i)[1]); double took = (System.nanoTime() - t0) / 1e6; if (round > 0) { ms[k] += took / 3; worst[k] = Math.max(worst[k], took); } }
            rooms[k] = nav.regionExpansions - r0; cells[k] = nav.expansions - c0; } } finally { rpg.ai.RuntimeNavigation.metres = was; }
        double a = 0, b = 0; int shorter = 0, longer = 0, lost = 0, found = 0;
        for (int i = 0; i < trips.size(); i++) { double x = m[0][i], y = m[1][i]; if (x < 0 || y < 0) { if (x >= 0) lost++; if (y >= 0) found++; continue; } a += x; b += y; if (y < x - 2) shorter++; if (y > x + 2) longer++;
            if (Math.abs(x - y) > 8) { var p = trips.get(i); System.out.printf("    (paces) %.0f,%.0f to %.0f,%.0f: %.1f m in rooms, %.1f m in metres%n", p[0][0], p[0][1], p[1][0], p[1][1], x, y); } }
        for (int k = 0; k < 2; k++) System.out.printf("    (paces) %s: %.0f m, %.3f ms a trip, worst %.2f ms, %d rooms and %d cells opened%n", k == 0 ? "rooms " : "metres", k == 0 ? a : b, ms[k] / trips.size(), worst[k], rooms[k], cells[k]);
        System.out.printf("    (paces) %d trips, %d shorter, %d longer, %d lost, %d found%n", trips.size(), shorter, longer, lost, found);
        t.need(String.format("out of the side room to the front door without going round the building (%.1f m, %.1f m before)", m[1][0], m[0][0]), m[1][0] > 0 && m[1][0] < 26);
        // the officer who went 37 m for a man 14 m off, and the one at the front door: from there to every tile in the place
        int silly = 0, still = 0; try { for (float[] from : new float[][]{{279.6f, 417.5f}, {285.2f, 420.6f}}) for (int z = s.z0; z <= s.z1; z++) for (int x = s.x0; x <= s.x1; x++) {
            if (!nav.validPoint(x + .5f, F, z + .5f, q -> true)) continue; float[] to = {x + .5f, z + .5f}; double off = Math.hypot(to[0] - from[0], to[1] - from[1]); if (off < 3) continue;
            rpg.ai.RuntimeNavigation.metres = false; double x0 = onFoot(from, to); rpg.ai.RuntimeNavigation.metres = true; double x1 = onFoot(from, to);
            if (x0 < 0 || x0 > off * 1.8 + 3) silly++; if (x1 < 0 || x1 > off * 1.8 + 3) { still++; System.out.printf("    (paces) still silly: %.1f,%.1f to %d,%d, %.1f m off, %.1f m, was %.1f%n", from[0], from[1], x, z, off, x1, x0); }
            else if (x0 > off * 1.8 + 3) System.out.printf("    (paces) cured: %.1f,%.1f to %d,%d, %.1f m off, %.1f m, was %.1f%n", from[0], from[1], x, z, off, x1, x0); }
        } finally { rpg.ai.RuntimeNavigation.metres = was; }
        System.out.printf("    (paces) inside the clubhouse: %d silly ways in rooms, %d in metres%n", silly, still);
        t.need("counting metres loses nobody's way (" + lost + ")", lost == 0); t.need(String.format("and it's shorter all in all (%.0f to %.0f m, %d longer)", a, b, longer), b <= a && longer * 5 <= shorter);
        t.need(String.format("and no dearer to work out (%.3f to %.3f ms)", ms[0] / trips.size(), ms[1] / trips.size()), ms[1] < ms[0] * 1.25);
    }
    private static void floor(String when) {
        var nav = g.vox.navigation; System.out.println("    (floor) " + when + ", plan " + s.plan.name());
        for (int z = s.z0; z <= s.z1; z++) { StringBuilder l = new StringBuilder(); for (int x = s.x0; x <= s.x1; x++) l.append(nav.validPoint(x + .5f, F, z + .5f, q -> false) ? '.' : nav.validPoint(x + .5f, F, z + .5f, q -> true) ? 'd' : '#'); System.out.printf("    (floor) %3d %s   %s%n", z, l, z - s.z0 < s.plan.d() ? s.plan.rows()[z - s.z0] : ""); }
        List<String> round = new ArrayList<>();
        for (var d : s.inner) {
            System.out.printf("    (floor) %s at %.1f,%.1f open %b locked %b%n", d.name, d.x, d.z, d.open, d.locked);
            for (int k = 0; k < 2; k++) {
                float dx = k == 0 ? 2 : 0, dz = k == 0 ? 0 : 2; if (!nav.validPoint(d.x - dx, F, d.z - dz, q -> true) || !nav.validPoint(d.x + dx, F, d.z + dz, q -> true)) continue;
                for (int way = -1; way < 2; way += 2) for (boolean fine : new boolean[]{false, true}) {
                    int[] r = nav.route(d.x - dx * way, F, d.z - dz * way, d.x + dx * way, F, d.z + dz * way, q -> true, false, 0, null, g.time, fine);
                    double m = 0; float px = d.x - dx * way, pz = d.z - dz * way; if (r != null) { for (int leg : r) { float[] q = rpg.ai.Waypoints.point(leg); m += Math.hypot(q[0] - px, q[1] - pz); px = q[0]; pz = q[1]; } m += Math.hypot(d.x + dx * way - px, d.z + dz * way - pz); }
                    String at = String.format("%s %.0f,%.0f %s%s: %s", d.name, d.x, d.z, way < 0 ? "back" : "through", fine ? ", cell by cell" : "", r == null ? "no way" : String.format("%.1f m", m));
                    System.out.println("    (floor) " + at); if (r == null || m > 9) round.add(at);
                }
            }
        }
        for (int z = s.z0; z <= s.z1; z++) for (int x = s.x0; x <= s.x1; x++) if (s.plan.at(x - s.x0, z - s.z0) == '.' && !nav.validPoint(x + .5f, F, z + .5f, q -> true)) System.out.printf("    (floor) shut at %d,%d: block %d over %d, things %s%n", x, z, (int) g.vox.block(x, F, z), (int) g.vox.block(x, F - 1, z), g.objects.near(x + .5f, z + .5f, 1.2f).stream().map(q -> q.getClass().getSimpleName() + String.format(" %.1f,%.1f", q.x, q.z)).toList());
        t.need(when + ": every room's next door to the one beside it " + round, round.isEmpty());
    }
    /** Somebody's left the front door wide open. Nobody knocks on it, somebody shouts through it, and the shut one still gets the fist. CITY_ONLY=cornerOpen */
    private static boolean propped;
    static void cornerOpen() {
        t.section("Corner: the door's already open"); quiet = propped = true;
        try {
            var f = wall(); if (f == null || f.raid() == null) return; var r = f.raid();
            Map<rpg.objects.Door, Double> was = new HashMap<>(); Map<rpg.objects.Door, Integer> hit = new HashMap<>(); int open = 0, shut = 0; double from = g.time, went = -1;
            for (var b : c.breaches.byDoor.values()) { was.put(b.door, b.door.rapAt); if (b.door.open) open++; else shut++; }
            t.need("one's open and one's shut (" + open + ", " + shut + ")", open == 1 && shut == 1);
            List<String> silly = new ArrayList<>(), missed = new ArrayList<>(); Set<rpg.objects.Door> wide = new HashSet<>(); for (var d : was.keySet()) if (d.open) wide.add(d);
            while (g.time < from + (r.held ? 45 : 14) && (went < 0 || g.time < went + 3)) { frame();   // somebody walking out with his hands up: they wait for him, so do we
                if (went < 0 && r.phase == Raids.Phase.ENTRY) went = g.time;
                for (var e : was.entrySet()) if (e.getKey().rapAt != e.getValue()) { e.setValue(e.getKey().rapAt); hit.merge(e.getKey(), 1, Integer::sum); } }
            for (var d : was.keySet()) { int n = hit.getOrDefault(d, 0); System.out.printf("    (open) %s: %d raps%n", d.name, n); if (wide.contains(d) ? n > 0 : n == 0) (wide.contains(d) ? silly : missed).add(d.name); }
            t.need("not one rap on the open one " + silly, silly.isEmpty()); t.need("the shut one still got knocked on " + missed, missed.isEmpty());
            t.need("they noticed", r.log.stream().anyMatch(l -> l.contains("is open already, no knock")));
            t.need(went < 0 ? "they never went in" : String.format("and they don't stand about by an open door (%.1f s%s)", went - from, r.held ? ", held for somebody coming out" : ""), went > 0 && (went - from < 5 || r.held));
            int in = 0; for (long id : r.tactical) if (g.actor(id) instanceof Npc n && s.holds(n.x, n.z)) in++;
            t.need("somebody's inside three seconds after the word (" + in + ")", in > 0);
        } finally { propped = false; t.drawAll = false; g.reviewCam = null; }
    }
    /** A raid, a corner, three people on their way past and one copper with his hand up. CITY_ONLY=cornerCrowd */
    static void cornerCrowd() {
        t.section("Corner: the other side of the street"); quiet = crowd = true; var f = wall(); if (f == null || f.raid() == null) return;
        for (int i = 0; i < 420; i++) frame();
        t.cut(); t.drawAll = false; g.reviewCam = null; var r = f.raid(); long sent = r.log.stream().filter(l -> l.contains(" sends ")).count();
        t.need("three people came past (" + gawpers.size() + ")", gawpers.size() == 3);
        t.need("somebody told them to get back (" + sent + ")", sent > 0);
        List<String> near = new ArrayList<>(), about = new ArrayList<>(); for (Npc n : gawpers) {
            double off = Math.hypot(Math.max(0, Math.max(r.x0 - n.x, n.x - r.x1 - 1)), Math.max(0, Math.max(r.z0 - n.z, n.z - r.z1 - 1)));
            about.add(String.format("%s %.1f m off, %s", n.name, off, n.routine.doing)); if (off < 9) near.add(n.name);
        }
        t.need("and they did " + about, gawpers.size() == 3 && near.isEmpty());
    }
    /**
     * STAGED. Nobody shoots them, the check puts them on the floor: one dead, then one hit who'll live. It's only here to watch
     * what the others do about it. CITY_ONLY=cornerDown, or cornerHit and cornerDead for one of them at a time
     */
    static void cornerDown() { down(true, true); }
    static void cornerHit() { down(true, false); }
    static void cornerDead() { down(false, true); }
    private static void down(boolean hit, boolean dead) {
        t.section("Corner STAGED: officer " + (hit && dead ? "down" : hit ? "hit" : "dead")); quiet = true; var f = wall(); if (f == null || f.raid() == null) return; had.add("room");
        var r = f.raid(); double by = g.time + 40, went = -1;
        while (g.time < by && went < 0) { frame(); for (var b : c.breaches.byDoor.values()) if (b.open) went = b.openedAt; }
        t.need("a door went", went > 0); if (went < 0) return;
        while (g.time < went + 2.5) frame();
        // the one in the doorway first, while there's still somebody in there with a gun up
        if (hit) staged(r, false); if (dead) staged(r, true);
        t.drawAll = false; g.reviewCam = null;
    }
    private static void staged(Raids.Raid r, boolean dead) {
        String what = dead ? "dead" : "hit"; double by = g.time + 10; Npc d = null;
        while (d == null && g.time < by) { frame(); for (long id : r.tactical) if (g.actor(id) instanceof Npc n && n.alive && !n.reacting && n.restraint == 0 && n.fightTarget == 0 && s.holds(n.x, n.z) && c.melee.grapple.of(n) == null && (n.duty == null || n.duty.kind != rpg.ai.Duty.Kind.ESCORT)) { d = n; break; } }
        t.need("STAGED " + what + ": somebody in there to put on the floor", d != null); if (d == null) return;
        List<Npc> mates = new ArrayList<>(); for (List<Long> l : List.of(r.tactical, r.patrol)) for (long id : l) if (id != d.id && g.actor(id) instanceof Npc n && n.alive) mates.add(n);
        boolean rolling = t.shots != null && CityChecksReel.film("staged-" + what, astratto.cam.AstrattoCam.Size.WIDE, astratto.cam.AstrattoCam.Angle.ANY, List.of(d), mates);
        t.drawAll = rolling; double from = g.time; while (g.time < from + 1) frame();
        if (!dead) {
            rpg.objects.Door w = null; for (var q : r.nerve.ways()) if (w == null || d.distTo(q.x, q.z) < d.distTo(w.x, w.z)) w = q;
            if (w != null) g.teleport(d, w.x, d.y, w.z);
            StringBuilder up = new StringBuilder(); for (long id : r.suspects) if (g.actor(id) instanceof Npc q && q.alive && q.restraint == 0 && !q.reacting && c.policeArms.lethal(q)) up.append(String.format("%s %.1f m, ", q.name, q.distTo(d)));
            System.out.println("    (staged) in the doorway; still up with a gun: " + (up.isEmpty() ? "nobody" : up));
        }
        if (dead) floor("in the middle of it");   // same map as cornerFloor: what's different with a raid on?
        d.cs.lastAttacker = 0; if (dead) { d.cs.lastRanged = true; d.cs.hitPart = 2; d.cs.hitAt = g.time; }
        // a real round out of a real gun, so there's a real hole and real blood
        Npc from2 = null; for (Npc m : mates) if (from2 == null || m.distTo(d) > from2.distTo(d)) from2 = m;
        float bx = d.x - from2.x, bz = d.z - from2.z, bl = Math.max(.1f, (float) Math.hypot(bx, bz));
        g.gore.onHit(null, d, Math.max(1, Math.round(d.hp)), 60, rpg.item.ItemDef.DamageType.PIERCE, d.x, dead ? d.chestY() : d.y + 1.05f, d.z, bx / bl, bz / bl, dead);
        g.combat.bleedOutNow(d); double at = g.time, near = -1, knelt = -1, left = -1; int past = 0; Npc with = null; double say = 0, off = -1, inHim = 0;
        System.out.printf("    (staged) %.1f %s put on the floor, %s, at %.1f,%.1f, phase %s%n", since(), d.name, what, d.x, d.z, r.phase); if (rolling) t.reel.mark("he goes down");
        while (g.time < at + 20) {
            t.drawAll = rolling; frame(); Npc n = null; for (Npc m : mates) if (m.alive && m.distTo(d) < 1.6 && (n == null || m.distTo(d) < n.distTo(d))) n = m;
            if (n != null && near < 0) near = g.time - at;
            Npc by2 = null; for (Npc m : mates) if (m.alive && m.tending == d.id && m.distTo(d) < 1.8) by2 = m;
            if (by2 != null) { if (knelt < 0) { knelt = g.time - at; with = by2; } } else if (with != null && left < 0) { boolean any = false; for (Npc m : mates) if (m.alive && m.tending == d.id) any = true; if (any) off = -1; else if (off < 0) off = g.time; else if (g.time - off > 1) left = off - at; }   // changing his grip isn't leaving
            if (by2 != null && by2.distTo(d) < .5) inHim += g.lastDt;
            if (g.time > say) { say = g.time + 1; System.out.printf("    (staged) %.1f s in, %s, nearest %s%n", g.time - at, r.phase, n == null ? "nobody" : n.name + ", " + (n.duty == null ? "no job" : n.duty.why) + (n.tending == d.id ? ", hands on him" : "")); }
        }
        System.out.println("    (staged) ambulance: " + c.ems.describe(d)); var sc = c.ems.sceneOf(d.id);
        t.need("STAGED " + what + ": somebody rang for an ambulance", sc != null && sc.called);
        final Npc d2 = d; if (rolling) t.cut(); final String called = "called " + d.name + " down";
        for (String l : r.log) if (l.contains(d.name)) System.out.println("    (staged) " + l);
        t.need("STAGED " + what + ": it got called", r.log.stream().anyMatch(l -> l.contains(called)));
        t.need(String.format("STAGED %s: somebody got to him inside 8 s (%.1f, %s)", what, knelt, with == null ? "nobody" : with.name), knelt >= 0 && knelt < 8);
        if (!dead) t.need("STAGED hit: and pulled him out of the doorway first", r.log.stream().anyMatch(l -> {   // metres, not words: 0.0 m of 1.6 passed this for a day
            var m = java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(d2.name) + " dragged (-?[0-9.]+) m of ([0-9.]+)").matcher(l); return m.find() && Double.parseDouble(m.group(1)) >= .8 * Double.parseDouble(m.group(2)); }));
        t.need(String.format("STAGED %s: and nobody stood in him (%.1f s)", what, inHim), inHim < .7);
        if (!dead) t.need(String.format("STAGED hit: and stayed till the end or help came (left at %.1f)", left), left < 0 || d.alive);
    }
    /** The knock and the first six seconds in the room, nothing after. CITY_ONLY=cornerRoom */
    static void cornerRoom() {
        t.section("Corner: the room when the door goes"); quiet = true; var f = wall(); if (f == null || f.raid() == null) return;
        for (var d : f.raid().nerve.ways()) { float[] in = {d.x, d.z}; StringBuilder h = new StringBuilder(); for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) { float x = d.x + dx, z = d.z + dz; h.append(String.format("%.0f ", g.vox.navigation.standY(x, F + .2f, z) - F)); if (dz == 2) h.append("| "); }
            System.out.printf("    (way) %s at %.1f,%.1f floor %.2f, open %b locked %b, %.0f m through, heights %s, things %s%n", d.name, d.x, d.z, d.floor - (double) F, d.open, d.locked, c.raids.through(f.raid(), d), h, g.objects.near(d.x, d.z, 2.2f).stream().map(q -> q.getClass().getSimpleName() + String.format(" %.1f,%.1f,%.1f", q.x, q.y - F, q.z)).toList()); }
        var r = f.raid(); double by = g.time + 62, went = -1; int inside = 0; rpg.objects.Door in = null; Set<String> crossed = new TreeSet<>(), backs = new TreeSet<>(), idle = new TreeSet<>(), pressed = new TreeSet<>(), loose = new TreeSet<>(); Map<Long, Double> since = new HashMap<>(), say = new HashMap<>(), still = new HashMap<>(), upAt = new HashMap<>(); Set<Long> cuffed = new HashSet<>(), stood = new HashSet<>();
        double clear = -1, outAt = -1; Set<Long> inside2 = new HashSet<>(); String outWho = "nobody";
        while (g.time < by + 20 && (went < 0 && g.time < by || went > 0 && g.time < went + 47)) {   // long enough to see who walks out, and how
            pushes = new HashMap<>(); rpg.ai.Brain.NUDGED.forEach((w, v) -> pushes.put(w, v[0] + v[1]));
            frame();
            if (went < 0) for (var b : c.breaches.byDoor.values()) if (b.open) { went = b.openedAt; in = b.door; for (Npc n : crew) if (n.alive && s.holds(n.x, n.z)) inside++; }
            for (Npc n : crew) if (n.alive && !n.reacting && s.holds(n.x, n.z)) {
                // half a second of it, a pass in a doorway doesn't count
                for (Npc m : crew) if (m.id > n.id && m.alive && !m.reacting) { long k = n.id * 100003 + m.id; if (n.distTo(m) > .55) since.remove(k); else if (g.time - since.computeIfAbsent(k, q -> g.time) > .5) { if (pressed.add(n.name + " and " + m.name)) System.out.printf("    (press) %.2f %s (%s) and %s (%s), %.2f m, at %.1f,%.1f%n", since(), n.name, n.lastOutcome, m.name, m.lastOutcome, n.distTo(m), n.x, n.z); } }
                { float[] at = stoodAt.put(n.id, new float[]{n.x, n.z}); double leap = at == null ? 0 : Math.hypot(n.x - at[0], n.z - at[1]);
                    if (leap > .4) { StringBuilder by2 = new StringBuilder(); rpg.ai.Brain.NUDGED.forEach((w, v) -> { int was = pushes.getOrDefault(w, 0); if (v[0] + v[1] > was) by2.append(w).append(" seen ").append(v[1]).append(" not ").append(v[0]).append("; "); });
                        System.out.printf("    (leap) %.2f %s %.2f m, %.1f,%.1f to %.1f,%.1f, nudges %d, on camera %b, by [%s]%n", since(), n.name, leap, at[0], at[1], n.x, n.z, n.nudges, g.ai.brain().inView(n, n.x, n.y, n.z), by2); } }
                if (g.time > say.getOrDefault(n.id, 0d) && !c.breaches.byDoor.isEmpty()) { say.put(n.id, g.time + .5); System.out.printf("    (who) %.1f %s %s, duty %s, on %s, %s, %.1f m/s, aim %.1f, at %.1f,%.1f%n", since(), n.name, n.goal, n.duty == null ? "none" : n.duty.why, n.fightTarget == 0 ? "nobody" : n.fightTarget, n.lastOutcome, Math.hypot(n.vx, n.vz), n.cs.aim, n.x, n.z); }
                if (went > 0 && g.time < went + 6 && g.time > say.getOrDefault(-1L, 0d)) { say.put(-1L, g.time + .5); for (Npc p : g.npcs) if (p.watch() && p.loaded && p.alive && p.distTo(n) < 25) System.out.printf("    (cop) %.1f %s %s, duty %s, on %s, %s, %.1f m/s, aim %.1f, daylight %.2f, at %.1f,%.1f%n", since(), p.name, p.goal, p.duty == null ? "none" : p.duty.why, p.fightTarget == 0 ? "nobody" : g.nameOf(p.fightTarget), p.lastOutcome, Math.hypot(p.vx, p.vz), p.cs.aim, rpg.ai.Stealth.daylight(g.state.hourOfDay()), p.x, p.z); }
                if (went < 0 || g.time < went + 1.3 || g.time > went + 2.6 || n.restraint != 0) continue;
                if (n.duty == null && n.fightTarget == 0 && !c.apprehension.surrendered(n.id)) idle.add(n.name + " (" + n.lastOutcome + ")");
                // both doors go together now: it's his back to every one he can see that counts
                double turn = 9; for (var way : r.nerve.ways()) if (way.open && n.distTo(way.x, way.z) < 9 && g.vox.sight(n.x, n.eyeY(), n.z, way.x, F + 1.5f, way.z)) turn = Math.min(turn, Math.abs(Math.IEEEremainder(n.yaw - Math.atan2(-(way.x - n.x), -(way.z - n.z)), Math.PI * 2)));
                // looking at a copper who's in the room with him isn't having his back to anything
                for (Npc p : g.npcs) if (p.watch() && p.alive && p.loaded && p.distTo(n) < 9 && g.vox.sight(n.x, n.eyeY(), n.z, p.x, p.eyeY(), p.z)) turn = Math.min(turn, Math.abs(Math.IEEEremainder(n.yaw - Math.atan2(-(p.x - n.x), -(p.z - n.z)), Math.PI * 2)));
                if (Math.hypot(n.vx, n.vz) < .5 && turn > 1.6 && turn < 9) backs.add(n.name);
            }
            List<Npc> all = new ArrayList<>(crew); for (long id : r.tactical) if (g.actor(id) instanceof Npc n) all.add(n);
            for (Npc n : all) if (n.alive && n.reacting && went > 0 && g.time - n.reactSince > 3 && g.time > say.getOrDefault(-n.id - 10, 0d)) { say.put(-n.id - 10, g.time + 1); System.out.printf("    (held up) %.1f %s, not on their own feet for %.1f s, went down %b, shock %.1f, out cold %.1f, leg %b, at %.1f,%.1f%n", since(), n.name, g.time - n.reactSince, n.wentDown, n.shockUntil - g.time, n.unconsciousUntil - g.time, g.gore != null && g.gore.legShot(n), n.x, n.z); }
            // hands up to cuffs on, and any copper stood there doing sod all about it
            if (went > 0) for (Npc n : crew) if (n.alive && s.holds(n.x, n.z)) {
                boolean given = c.apprehension.surrendered(n.id) || n.handsUpUntil > g.time;
                if (n.restraint != 0) { if (cuffed.add(n.id)) System.out.printf("    (cuffs) %.2f %s, %s%n", since(), n.name, upAt.containsKey(n.id) ? String.format("%.1f s after his hands went up", g.time - upAt.get(n.id)) : "never put them up"); continue; }
                if (!given) continue; upAt.putIfAbsent(n.id, g.time);
                for (long a : r.tactical) if (g.actor(a) instanceof Npc p && p.alive && p.distTo(n) < 5 && p.duty != null && g.time - still.getOrDefault(a, g.time) > 3 && stood.add(a)) System.out.printf("    (stood) %.2f %s, %s, 3 s without moving, %s %.1f m off with hands up%n", since(), p.name, p.duty.why, n.name, p.distTo(n));
            }
            for (long a : r.tactical) if (g.actor(a) instanceof Npc p) { if (Math.hypot(p.vx, p.vz) > .3 || p.duty == null || c.melee.grapple.of(p) != null) { still.remove(a); stood.remove(a); } else still.putIfAbsent(a, g.time); }
            if (went > 0 && g.time > went + 44.5 && say.putIfAbsent(-2L, g.time) == null) {
                for (Npc n : crew) if (n.alive && !n.reacting && s.holds(n.x, n.z)) { if (n.restraint == 0) loose.add(n.name);
                    for (Npc m : crew) if (m.id > n.id && m.alive && !m.reacting && n.distTo(m) < 1.2) System.out.printf("    (close) %.2f %s and %s, %.2f m, at %.1f,%.1f%n", since(), n.name, m.name, n.distTo(m), n.x, n.z); }
            }
            // the all-clear, and the first one through the door in cuffs after it
            if (clear < 0 && r.phase == Raids.Phase.SEARCH) clear = g.time;
            if (went > 0 && g.time > say.getOrDefault(-3L, 0d)) { say.put(-3L, g.time + 1); String w = c.arrests.walking(); if (!w.isEmpty()) System.out.printf("    (walk) %.1f %s%n", since(), w); }
            for (Npc n : crew) if (n.alive && n.restraint == rpg.actor.Actor.CUFFED) { if (s.holds(n.x, n.z)) { if (inside2.add(n.id) && outWho.equals(n.name)) { System.out.printf("    (out) %.2f %s back in again%n", since(), n.name); outAt = -1; outWho = "nobody"; } } else if (r.nerve.ways().stream().allMatch(q -> n.distTo(q.x, q.z) > 3) && inside2.remove(n.id)) { System.out.printf("    (out) %.2f %s walked out in cuffs, %.1f s after the all-clear%n", since(), n.name, clear < 0 ? -1 : g.time - clear); if (outAt < 0) { outAt = g.time; outWho = n.name; } } }
            // a gun up and one of ours on the end of it. Half a second: any less is two people crossing
            if (went > 0) for (long a : r.tactical) if (g.actor(a) instanceof Npc p) for (long b : r.tactical) if (a != b && g.actor(b) instanceof Npc q && q.alive) {
                float fx = (float) -Math.sin(p.yaw), fz = (float) -Math.cos(p.yaw), dx = q.x - p.x, dz = q.z - p.z, along = dx * fx + dz * fz; long k = -(a * 100003 + b);
                if (!p.alive || p.reacting || p.sheathed || p.cs.aim <= .6 || along < .3 || along > 16 || Math.abs(dx * -fz + dz * fx) > .35 || !g.vox.sight(p.x, p.eyeY(), p.z, q.x, q.eyeY(), q.z)) { Double from = since.remove(k); if (from != null && g.time - from > .25) System.out.printf("    (cross) %.2f %s off %s after %.2f s%n", since(), p.name, q.name, g.time - from); }
                else if (g.time - since.computeIfAbsent(k, z -> g.time) > .5 && crossed.add(p.name + " on " + q.name)) System.out.printf("    (cross) %.2f %s has his gun on %s, %.1f m, %.1f,%.1f to %.1f,%.1f, %s, aim %.2f, him down %b%n", since(), p.name, q.name, along, p.x, p.z, q.x, q.z, p.lastOutcome, p.cs.aim, q.reacting);
            }
        }
        t.cut(); t.drawAll = false; g.reviewCam = null;
        var j = r.nerve.jolted; Map<String, Integer> kinds = new TreeMap<>(); for (var k : j.values()) kinds.merge(k.name().toLowerCase(), 1, Integer::sum);
        t.need("a door went", went > 0);
        t.need("everybody inside felt it (" + j.size() + " of " + inside + ")", inside > 0 && j.size() >= inside - 1);
        t.need("nobody shot who'd given up or had nothing in their hands " + wrong, wrong.isEmpty());
        List<String> meek = new ArrayList<>(); for (Npc n : crew) if (Set.of("SHRINK", "FREEZE", "HANDS_UP").contains(String.valueOf(j.get(n.id))) && (!n.alive || n.cs.lastHurt > went) && n.gunShotAt < went && harmlessly.contains(n.id)) meek.add(n.name + " " + j.get(n.id));
        t.need("nobody who cowered, froze or gave up got shot for it " + meek, meek.isEmpty());
        t.need("nobody shot who hadn't fired and hadn't got a gun on anybody " + unwarned, unwarned.isEmpty());
        t.need("a gun up at a copper gets an answer inside a second " + froze, froze.isEmpty());
        t.need("nobody's stood with his back to the door they came in by " + backs, backs.isEmpty());
        double ran = went < 0 ? 0 : g.time - went; c.raids.dipped.forEach((who, forWhom) -> System.out.printf("    (dip) %s, of %.1f s since the door: %s%n", who, ran, forWhom.entrySet().stream().map(e -> String.format("%.2f s for %s", e.getValue() / 60.0, e.getKey())).toList()));
        t.need("no copper keeps his gun on another copper " + crossed, crossed.isEmpty());
        List<String> booked = new ArrayList<>(); for (List<Long> l : List.of(r.tactical, r.patrol)) for (long id : l) if (g.law.bounty(id, dark.world.DevCity.CITY) > 0) booked.add(g.nameOf(id));
        t.need("nobody on the team's wanted for doing his job " + booked, booked.isEmpty());
        t.need("nobody's gone back to work " + idle, idle.isEmpty());
        t.need("nobody's stood in anybody else " + pressed, pressed.isEmpty());
        t.need(String.format("somebody's walked out of there inside 25 s of the all-clear (%s, %.1f s)", outWho, outAt < 0 || clear < 0 ? -1 : outAt - clear), outAt > 0 && clear > 0 && outAt - clear < 25);
        t.need("nobody left loose in there at the end " + loose, loose.isEmpty());
        t.need("four different ways of taking it " + kinds, kinds.size() >= 4);
        t.need("everybody's feet are on the ground " + air, air.isEmpty());
        for (Npc n : crew) System.out.printf("    (room) %s, %s, chose %s, %s: %s%n", n.name, dark.social.Temperament.of(n), r.nerve.chose.get(n.id), j.get(n.id), fate(n).isEmpty() ? n.lastOutcome : fate(n));
    }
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
