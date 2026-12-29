package dark;

import static dark.CityChecks.*;

import astratto.cam.AstrattoCam;
import dark.role.Compounds.*;
import dark.role.Roles.Role;
import java.util.*;
import rpg.ai.Npc;

/** Hoodie: buildings changing hands. CITY_ONLY=turfBook,turfDays,turfMove,racketDays. TURF_DAYS for how long, MONTH_SEED for another life. */
final class CityChecksTurf {
    private CityChecksTurf() {}
    private static boolean in(Site s) { return s.op != null && s.op.life != Life.WITHDRAWN; }
    private static boolean up() { CityChecksEvents.bind(); for (int i = 0; i < 60 * 12 && (c.compounds.sites.size() < 7 || c.compounds.sites.stream().anyMatch(s -> !s.fitted) || c.compounds.sites.stream().filter(CityChecksTurf::in).count() < 3); i++) t.frames(1); return c.compounds.sites.stream().filter(CityChecksTurf::in).count() == 3; }
    private static String who(Site s) { return s.id + " " + s.plan.id() + " " + (in(s) ? s.op.operator + " " + s.op.primary.id() + " x" + s.op.staff.size() : "empty"); }
    private static void look(String name, Site s) {
        float[] o = c.compounds.outside(s, s.ways.getFirst(), 19); g.teleport(g.player, o[0], DevCity(), o[1] + 4); t.frames(30); g.reviewCam = new float[]{o[0] + 5, DevCity() + 5, o[1] + 5, s.cx(), DevCity() + 2, s.cz()}; t.frames(4); t.shot(name); g.reviewCam = null;
    }
    private static float DevCity() { return dark.world.DevCity.FLOOR; }

    /** Seven buildings, four of them empty and boarded up, and every crew's got something it could do in one. */
    static void turfBook() {
        t.section("Turf: the empty ones"); t.need("three open, four not " + c.compounds.sites.stream().map(CityChecksTurf::who).toList(), up() && c.compounds.sites.size() == 7);
        for (Site s : c.compounds.sites) {
            if (c.compounds.placeOf(s.id) == null) continue; int boards = 0, glass = 0; for (int x = s.x0; x <= s.x1; x++) for (int z = s.z0; z <= s.z1; z++) if (s.plan.at(x - s.x0, z - s.z0) == 'g') for (int y = 1; y < 3; y++) { int b = g.vox.block(x, s.floor + y, z); if (b == rpg.world.Blocks.PLANKS) boards++; else glass++; }
            t.need(who(s) + ": " + (in(s) ? "glass in the windows" : "boards on them") + " (" + boards + " boards, " + glass + " glass)", in(s) ? boards == 0 : boards > glass);
            t.need(s.id + ": every way in goes everywhere " + c.compounds.unreachable(s), c.compounds.unreachable(s).isEmpty());
            Set<Role> could = new TreeSet<>(); for (Activity a : c.compounds.activities.values()) if (c.compounds.fits(s, a) && !c.compounds.opening(a.id()).isEmpty()) could.add(c.compounds.owner(a)); t.need(s.id + ": at least two crews want it " + could, could.size() >= 2);
        }
        for (Role r : new Role[]{Role.MAFIA, Role.DEMONIOS, Role.YAKUZA, Role.KINFOLK}) { String[] h = c.compounds.hangout(r); t.need(r + " have somewhere to go back to", h != null && dark.world.DevCity.placeOrNull(h[0]) != null && dark.world.DevCity.place(h[0]).has(h[1])); }
        look("turf-empty", c.compounds.sites.stream().filter(s -> !in(s)).findFirst().orElseThrow()); look("turf-open", c.compounds.sites.stream().filter(CityChecksTurf::in).findFirst().orElseThrow());
    }

    /** Nobody pushes anybody. The town's left to it and we read about it after. */
    static void turfDays() {
        t.section("Turf: left to themselves"); if (!up()) { t.need("the first three are open", false); return; }
        int days = Integer.parseInt(System.getenv().getOrDefault("TURF_DAYS", "10")); c.elapsed.salt = Long.parseLong(System.getenv().getOrDefault("MONTH_SEED", "0")) * 7919;
        Map<Role, Long> pots = new TreeMap<>(); for (var o : c.roles.orgs.values()) if (o.template.syndicate()) pots.put(o.template, c.ledger.balance(o.treasury)); int twice = 0, most = 0; List<Integer> open = new ArrayList<>();
        for (int d = 0; d < days; d++) {
            g.advanceTime(1440, "a day in the life"); t.frames(2); int k = 0; Set<Long> seen = new HashSet<>(); for (Site s : c.compounds.sites) if (in(s)) { k++; for (long id : s.op.staff) if (!seen.add(id)) twice++; } open.add(k); most = Math.max(most, k);
        }
        for (String s : c.turf.log) System.out.println("    (turf) " + s); for (Site s : c.compounds.sites) System.out.println("    (turf) " + who(s)); System.out.println("    (turf) open per day " + open);
        for (var o : c.roles.orgs.values()) if (o.template.syndicate()) System.out.printf("    (turf) %s: $%d, was $%d, %d members, %d with a place%n", o.id, c.ledger.balance(o.treasury), pots.get(o.template), o.members.size(), o.members.stream().filter(id -> c.compounds.of(id) != null).count());
        t.need("somebody moved in somewhere (" + c.turf.changes.size() + " changes)", c.turf.changes.size() >= 2); t.need("not all on the same day", c.turf.changes.stream().map(x -> (int) (x.minutes() / 1440)).distinct().count() >= 2);
        t.need("more than one crew at it", c.turf.changes.stream().map(x -> x.to()).distinct().count() >= 2); t.need("nobody in two places at once", twice == 0);
        for (var o : c.roles.orgs.values()) if (o.template.syndicate()) t.need(o.id + " aren't in the red", c.ledger.balance(o.treasury) >= 0);
        for (Site s : c.compounds.sites) if (in(s)) t.need(who(s) + ": all theirs, two at least", s.op.staff.size() >= 2 && s.op.staff.stream().allMatch(id -> c.roles.crew(id) != null && c.roles.crew(id).role == s.op.operator));
        var before = c.compounds.sites.stream().map(CityChecksTurf::who).toList(); var posts = new TreeMap<Long, String>(); for (Npc n : g.npcs) if (n.routine != null && c.compounds.of(n.id) != null) posts.put(n.id, n.routine.postPlace + ":" + n.routine.postPoint); int was = c.turf.changes.size();
        var file = java.nio.file.Path.of("build", "turf-save.json"); t.need("saved", new rpg.SaveSystem(g).save(file)); t.need("loaded", new rpg.SaveSystem(g).load(file)); t.frames(60);
        t.need("the same people in the same buildings", before.equals(c.compounds.sites.stream().map(CityChecksTurf::who).toList())); t.need("and they still know where they work", posts.entrySet().stream().allMatch(e -> g.actor(e.getKey()) instanceof Npc n && n.routine != null && e.getValue().equals(n.routine.postPlace + ":" + n.routine.postPoint))); t.need("and what's happened so far", c.turf.changes.size() == was);
    }

    /** One of them on film: a crew turns up on foot, the boards come off and they walk in. */
    static void turfMove() {
        t.section("Turf: moving in"); if (!up()) { t.need("the first three are open", false); return; } CityChecksEvents.hour(12); g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3); g.ui.console.core.set("ai_ignore_player", "1");
        c.turf.eager = true; for (int i = 0; i < 240 && c.turf.moves.isEmpty(); i++) t.frames(1); c.turf.eager = false; t.need("somebody fancies one", !c.turf.moves.isEmpty()); if (c.turf.moves.isEmpty()) return;
        var m = c.turf.moves.getFirst(); c.turf.moves.removeIf(x -> x != m); var s = m.site; long pot = c.ledger.balance(c.roles.orgs.get(m.org).treasury); System.out.println("    (turf) " + m.org + " to " + s.id + " with " + m.crew.size() + " for " + m.primary);
        // they've walked most of it already, I'm not filming four blocks of pavement
        float[] o = c.compounds.outside(s, s.ways.getFirst(), 15); g.teleport(g.player, o[0] + 9, DevCity(), o[1]); t.frames(40); List<Npc> crew = new ArrayList<>(); int k = 0;
        for (long id : m.crew) if (g.actor(id) instanceof Npc n) { float[] p = CityChecks005.clearSpot(o[0] + 2 - k * 1.4f, o[1] + (k++ % 2) * 1.2f, 1, 1); g.teleport(n, p[0], DevCity(), p[1]); crew.add(n); } t.frames(10);
        look("turf-before", s); g.teleport(g.player, o[0] + 9, DevCity(), o[1]); boolean filmed = CityChecksReel.film("movein", AstrattoCam.Size.WIDE, AstrattoCam.Angle.ANY, List.of(crew.getFirst()), crew.subList(1, crew.size())); t.need("there's somewhere to film it from", filmed);
        double t0 = g.time; while (!in(s) && g.time - t0 < 60 && c.turf.moves.contains(m)) t.frames(1); t.reel.mark("keys"); t.need("they opened up in " + Math.round(g.time - t0) + " s " + c.turf.log.getLast(), in(s) && s.op.operator == m.who); if (!in(s)) { t.cut(); return; }
        t0 = g.time; while (g.time - t0 < 45 && c.compounds.present(s.op).size() < s.op.staff.size()) t.frames(1); t.cut();
        t.need("inside, at it (" + c.compounds.present(s.op).size() + " of " + s.op.staff.size() + ")", c.compounds.present(s.op).size() >= 2); t.need("paid for ($" + (pot - c.ledger.balance(c.roles.orgs.get(m.org).treasury)) + ")", c.ledger.balance(c.roles.orgs.get(m.org).treasury) < pot); t.need("something in the crates", s.stock() > 0); look("turf-after", s);
    }

    // ------------------------------------------------------------------ protection
    /** Two weeks of it, nobody pushed. Whose envelope, how much of a shop's money that is, and who told them to get lost. */
    static void racketDays() {
        t.section("Rackets: left to themselves"); if (!up()) { t.need("the first three are open", false); return; }
        int days = Integer.parseInt(System.getenv().getOrDefault("TURF_DAYS", "14")); c.elapsed.salt = Long.parseLong(System.getenv().getOrDefault("MONTH_SEED", "0")) * 7919; int cases = c.enforcement.incidents.size();
        for (int d = 0; d < days; d++) { g.advanceTime(1440, "a day in the life"); t.frames(2); }
        for (String s : c.rackets.log) System.out.println("    (racket) " + s); var rs = c.rackets.rackets; long paid = 0;
        for (var r : rs) { paid += r.paid; var s = c.stores.get(r.place); System.out.printf("    (racket) %s %s: %s, $%d a week, $%d so far; the shop takes $%d a week and has $%d%n", r.crew, r.place, r.state, r.weekly, r.paid, s == null ? 0 : c.rackets.takings(s), s == null ? 0 : c.ledger.balance(s.account)); }
        t.need("somebody got asked (" + rs.size() + ")", rs.size() >= 3); t.need("somebody pays ($" + paid + ")", paid > 0); t.need("more than one crew does it", rs.stream().map(r -> r.crew).distinct().count() >= 2);
        t.need("not everybody says yes", rs.stream().anyMatch(r -> r.state == dark.role.Rackets.State.REFUSED || r.state == dark.role.Rackets.State.OVER || r.leaned > 0));
        t.need("one crew to a place", rs.stream().filter(dark.role.Rackets.Racket::live).map(r -> r.place).distinct().count() == rs.stream().filter(dark.role.Rackets.Racket::live).count());
        for (var r : rs) { var s = c.stores.get(r.place); if (s != null && r.live()) t.need(r.place + " isn't being bled dry ($" + c.ledger.balance(s.account) + ")", c.ledger.balance(s.account) > 0); }
        var list = rs.stream().map(r -> r.place + r.crew + r.state + r.weekly + "/" + r.paid).toList(); var file = java.nio.file.Path.of("build", "racket-save.json"); t.need("saved", new rpg.SaveSystem(g).save(file)); t.need("loaded", new rpg.SaveSystem(g).load(file)); t.need("the same deals after loading", list.equals(c.rackets.rackets.stream().map(r -> r.place + r.crew + r.state + r.weekly + "/" + r.paid).toList()));
    }

    /** Hoodie: three weeks of four crews wanting each other's streets. Numbers first, then one of them for real in liveTurf. */
    static void rivalDays() {
        t.section("Rivals: three weeks"); up(); var F = c.factionOps; var saved = F.save(); F.load(Map.of()); g.teleport(g.player, dark.world.DevCity.CITY0 + 4, DevCity(), dark.world.DevCity.CITY1 - 4);
        List<String> crews = List.of("mafia", "yakuza", "demonios", "kinfolk"); int n = F.control.length; Set<Long> alive = new HashSet<>(); for (Npc o : g.npcs) if (o.alive) alive.add(o.id);
        for (String k : crews) { float most = 0; for (int d = 0; d < n; d++) most = Math.max(most, F.influence(k, d)); t.need(k + " counts for something somewhere (" + most + ")", most >= 20); }
        int d1 = 1; float was = F.influence("mafia", d1); double x = 0, z = 0; for (var q : dark.world.DevCity.PLACES) if (dark.law.Enforcement.district(q.cx(), q.cz()) == d1) { x = q.cx(); z = q.cz(); break; }
        F.helped("mafia", (float) x, (float) z); F.helped("mafia", (float) x, (float) z); t.need("a job for them counts once a day (" + was + " to " + F.influence("mafia", d1) + ")", F.influence("mafia", d1) == was + 5);
        F.shut(Role.MAFIA, (float) x, (float) z); t.need("the police shutting one costs ten (" + F.influence("mafia", d1) + ")", F.influence("mafia", d1) == was - 5);
        Set<String> started = new TreeSet<>(); Map<Long, Integer> aDay = new TreeMap<>(); int from = F.log.size(), hours = 0; boolean bounds = true, paid = false; long sk = F.skirmishes; double t0 = g.state.minutes;
        for (; hours < 21 * 24 && !overBudget(); hours += 3) {
            g.advanceTime(180, "three weeks of this"); if (F.skirmishes != sk) { aDay.merge((long) (g.state.minutes / 1440), (int) (F.skirmishes - sk), Integer::sum); sk = F.skirmishes; }
            for (String k : crews) for (int d = 0; d < n; d++) { float v = F.influence(k, d); bounds &= v >= 0 && v <= 100; }
        }
        for (var o : F.log) if (o.kind().equals("skirmish")) { started.add(o.faction()); System.out.printf("    (rivals) day %.1f %s: %s%n", (o.minutes() - t0) / 1440, o.detail(), o.outcome()); }
        for (int d = 0; d < n; d++) { StringBuilder b = new StringBuilder(); for (String k : crews) b.append(k).append(' ').append((int) F.influence(k, d)).append("  "); System.out.println("    (rivals) " + dark.law.Enforcement.districtName(d) + " is " + F.control[d].holder + "'s: " + b); }
        t.need("three weeks went by (" + hours / 24 + " days)", hours >= 20 * 24); t.need("more than one crew starts things " + started, started.size() >= 3); t.need("one fight a day at most " + aDay, aDay.values().stream().allMatch(v -> v <= 1));
        t.need("districts change hands, and not every day (" + F.controlChanges + ")", F.controlChanges >= 2 && F.controlChanges <= 14); t.need("somebody fought somebody else's crew, not only the nobodies", F.log.stream().anyMatch(o -> o.kind().equals("skirmish") && !o.outcome().contains("the independents")));
        t.need("the numbers stay between 0 and 100", bounds); long dead = g.npcs.stream().filter(o -> !o.alive && alive.contains(o.id)).count(); System.out.println("    (rivals) dead for any reason: " + dead);
        for (String k : crews) { var o = c.roles.orgs.get(k); t.need(k + " is still in business (" + F.influence(k, 0) + ", " + o.members.size() + " people)", o.members.size() >= 3); }
        var kept = F.save(); var json = astratto.util.Json.parseObject(astratto.util.Json.write(kept)); F.load(json); t.need("same after a save", astratto.util.Json.write(F.save()).equals(astratto.util.Json.write(kept))); F.load(saved);
    }
}
