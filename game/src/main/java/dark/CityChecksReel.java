package dark;

import static dark.CityChecks.*;

import astratto.cam.AstrattoCam;
import astratto.exstress.Recorder;
import java.util.*;
import rpg.ai.Npc;

/** Hoodie: stand in the street and film it. CITY_ONLY=reelTown, CITY_SECONDS=30 up to whatever you've got time for, CITY_HOUR for when. */
final class CityChecksReel {
    private CityChecksReel() {}
    private static final Map<Long, float[]> was = new HashMap<>(); private static long beat;

    /**
     * Pictures a second. Hoodie: a punch lasts a fifth of a second, so anything fast or anything with hands on it gets 30.
     * The rest stays at 20, or a long film runs out of room. Don't like it? CITY_FPS=20 or CITY_FPS=30 for the lot, or
     * t.reel.roll("name", 20) for the one take. Simon, your street films are still 20, you can stop typing.
     */
    static int rate(String take, String section) {
        String all = System.getenv("CITY_FPS"); if (all != null && all.matches("20|30")) return Integer.parseInt(all);
        for (var f : new Throwable().getStackTrace()) if (f.getClassName().matches("dark\\.CityChecks(Gore|Melee|Smart|Raid)")) return Recorder.FAST;
        return FAST.matcher(take + " " + section).find() ? Recorder.FAST : Recorder.SLOW;
    }
    private static final java.util.regex.Pattern FAST = java.util.regex.Pattern.compile("(?i)fight|punch|kick|brawl|mugg|shoot|shot|gun|pistol|rifle|raid|stab|knife|wound|gore|blood|ragdoll|close.?up|\\b(door|shelf|shelves|till|register|atm|fridge|safe|counter|seat|chair|bed)\\b");

    /** Chris had an 8.7 for a film with nobody in it, David a 7.0 for six people stood inside each other. So: how many are in the picture, and how many of those you can really see. */
    private static Recorder.Fact seen(rpg.Rpg g) {
        var k = g.controller; float[] r = g.reviewCam; float ex = r == null ? k.cx : r[0], ey = r == null ? k.cy : r[1], ez = r == null ? k.cz : r[2], fx = r == null ? k.fx : r[3] - ex, fy = r == null ? k.fy : r[4] - ey, fz = r == null ? k.fz : r[5] - ez, l = (float) Math.sqrt(fx * fx + fy * fy + fz * fz); fx /= l; fy /= l; fz /= l;
        double tan = Math.tan(Math.toRadians(t.gfx.fovDeg / 2)); var in = new ArrayList<float[]>(); var all = new ArrayList<rpg.actor.Actor>(g.npcs); all.add(g.player);
        for (var a : all) {
            if (a instanceof Npc n && !n.loaded) continue; float x = a.x - ex, y = (a.eyeY() + a.y) / 2 - ey, z = a.z - ez, d = x * fx + y * fy + z * fz; if (d < .3f || d > 22) continue; double side = Math.abs(x * -fz + z * fx) / Math.max(.05, Math.hypot(fx, fz)), up = Math.sqrt(Math.max(0, x * x + y * y + z * z - d * d - side * side));
            if (side < d * tan * 16 / 9 && up < d * tan + .8) in.add(new float[]{a.x, a.eyeY(), a.z, (float) Math.hypot(x, z)});
        }
        int got = 0; for (float[] a : in) { if (!g.vox.sight(ex, ey, ez, a[0], a[1], a[2])) continue; boolean hid = false; for (float[] o : in) if (o != a && o[3] < a[3] && Math.abs(Math.atan2(Math.sin(Math.atan2(a[2] - ez, a[0] - ex) - Math.atan2(o[2] - ez, o[0] - ex)), Math.cos(Math.atan2(a[2] - ez, a[0] - ex) - Math.atan2(o[2] - ez, o[0] - ex)))) < .2 / Math.max(.3, o[3])) hid = true; if (!hid) got++; }
        return new Recorder.Fact("@seen", g.city != null && g.city.story.stage.card() ? "card" : g.city != null && g.city.story.playing() ? "scene" : "", 0, -1, got, in.size());
    }
    /** The six nearest the lens: what they think they're at, the speed they claim and the ground they really covered. */
    static List<Recorder.Fact> facts(rpg.Rpg g) {
        float[] c = g.reviewCam; float x = c == null ? g.player.x : c[3], z = c == null ? g.player.z : c[5]; beat++;
        var near = new ArrayList<Npc>(); for (Npc n : g.npcs) if (n.loaded && n.alive && Math.abs(n.x - x) < 25 && Math.abs(n.z - z) < 25) near.add(n);
        near.sort(Comparator.comparingDouble(n -> Math.hypot(n.x - x, n.z - z))); var out = new ArrayList<Recorder.Fact>(8); out.add(seen(g));
        // Hoodie: 4.5 for the back of a head that didn't move for twenty seconds. Now the film knows what the leads' hands, heads and feet were up to
        if (leads != null) { float most = -1; for (var list : List.of(leads, others)) for (var a : list) if (a.alive && a.ragdoll == 0 && g.time - a.actingAt < .5) most = Math.max(most, a.acting + (float) Math.hypot(a.vx, a.vz)); if (most >= 0) out.add(new Recorder.Fact("@acting", "", most, -1, 0, 0)); }
        for (Npc n : near.subList(0, Math.min(6, near.size()))) {
            float[] p = was.put(n.id, new float[]{n.x, n.z, beat}); float went = p == null || beat - p[2] != 1 || n.ragdoll != 0 || n.reacting || g.time - n.cs.hitAt < .5 /* David: he got knocked back, he ain't slidin' */ ? -1 : (float) Math.hypot(n.x - p[0], n.z - p[1]) * 60 / t.reel.step();
            out.add(new Recorder.Fact(n.name == null ? "?" : n.name, n.duty != null ? ("duty: " + n.duty.kind).toLowerCase(Locale.ROOT) : n.goal != rpg.ai.Brain.Goal.CITY ? ("goal: " + n.goal).toLowerCase(Locale.ROOT) : n.routine == null || n.routine.doing == null ? "" : n.routine.doing, (float) Math.hypot(n.vx, n.vz), went, n.x, n.z));
        }
        return out;
    }
    // ------------------------------------------------------------------ AstrattoCam on the end of it
    private static AstrattoCam cam; private static AstrattoCam.Brief brief; private static List<? extends rpg.actor.Actor> leads, others; private static float fov;
    /**
     * Films somebody properly: finds the best spot, stays with them, grades every picture. t.cut() ends it.
     * film("knock", Size.FULL, Angle.SIDE, List.of(knocker), team). False if there's nowhere to see them from.
     */
    static boolean film(String name, AstrattoCam.Size size, AstrattoCam.Angle angle, List<? extends rpg.actor.Actor> lead, List<? extends rpg.actor.Actor> rest) {
        // Chris: it gave a 9.5 to a film with nobody in it. Hoodie: fair, that one hurt
        if (g.notarget() && lead.contains(g.player)) { System.out.println("    (cam) not filming " + name + ": ai_ignore_player is on, so nobody can see the player, me included"); return false; }
        t.cut(); tripod = false; if (cam == null) cam = new AstrattoCam(new AstrattoCam.Sight() {
            public boolean clear(float a, float b, float c, float x, float y, float z) { return g.vox.sight(a, b, c, x, y, z) && g.vox.clear(a, b, c, x, y, z); }   // sight looks straight through hedges and furniture, a lens can't
            public boolean solid(float x, float y, float z) { return g.vox.solid((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)); }
        });
        leads = lead; others = rest; brief = AstrattoCam.Brief.of(size, angle); float[] sun = t.gfx.toSun; var m = lead.getFirst(); float up = m.y + 2.2f;
        // no point chasing sunlight at night or under a roof
        if (sun[1] > .1f && g.vox.sight(m.x, up, m.z, m.x, up + 12, m.z)) { float l = (float) Math.sqrt(sun[0] * sun[0] + sun[1] * sun[1] + sun[2] * sun[2]); brief = brief.lit(sun[0] / l, sun[1] / l, sun[2] / l); }
        var s = cam.find(cast(), brief, null); if (s == null || s.score() < AstrattoCam.PASS) s = settle(lead, rest); if (s == null) { leads = null; System.out.println("    (cam) nowhere to see " + name + " from"); return false; }
        cam.cutTo(s); fov = t.gfx.fovDeg; t.gfx.fovDeg = brief.fov(); stand(s); t.frames(20); s = cam.find(cast(), brief, null); if (s != null) cam.cutTo(s);
        System.out.printf(Locale.ROOT, "    (cam) %s: %.2f %s%n", name, cam.current().score(), cam.current().why()); was.clear(); t.reel.roll(name); return true;
    }
    /** Can't get everybody: whoever's got the most company in sight, then closer in. Half a room on film beats an apology. */
    private static AstrattoCam.Shot settle(List<? extends rpg.actor.Actor> lead, List<? extends rpg.actor.Actor> rest) {
        var all = new ArrayList<rpg.actor.Actor>(lead); all.addAll(rest); var company = new HashMap<rpg.actor.Actor, Long>();
        for (var a : all) company.put(a, all.stream().filter(o -> o != a && Math.hypot(o.x - a.x, o.z - a.z) < 9 && g.vox.sight(a.x, a.y + 1.6f, a.z, o.x, o.y + 1.6f, o.z)).count());
        all.sort(Comparator.comparingLong(a -> -company.get(a)));
        for (var size : new AstrattoCam.Size[]{brief.size(), AstrattoCam.Size.FULL}) for (var a : all) {
            leads = List.of(a); others = all.stream().filter(o -> o != a).toList(); brief = new AstrattoCam.Brief(size, brief.angle(), brief.fov(), brief.aspect(), brief.light(), brief.high());
            var s = cam.find(cast(), brief, null); if (s != null && s.score() >= AstrattoCam.PASS) { System.out.printf("    (cam) settled for %s, %d others about, %s%n", a.name, company.get(a), size); return s; }
        }
        return null;
    }
    private static long astray;
    private static AstrattoCam.Subject one(rpg.actor.Actor a, AstrattoCam.Role r) {
        // on his way down, or down: frame the body where it really is, half his length counts as tall so he fits lying across the picture
        var rd = a.ragdoll == 0 || g.lastBodies == null ? null : g.lastBodies.ragdoll(a.ragdoll);
        if (rd != null) {
            float[] lo = {1e9f, 1e9f, 1e9f}, hi = {-1e9f, -1e9f, -1e9f}; for (int i = 0; i < rd.p.length; i++) { int k = i % 3; lo[k] = Math.min(lo[k], rd.p[i]); hi[k] = Math.max(hi[k], rd.p[i]); }
            int nk = astratto.bridge.AstrattoNative.RD_NECK * 3, pv = astratto.bridge.AstrattoNative.RD_PELVIS * 3; float ax = rd.p[nk] - rd.p[pv], az = rd.p[nk + 2] - rd.p[pv + 2], al = (float) Math.hypot(ax, az); boolean flat = al > .25f && al > Math.abs(rd.p[nk + 1] - rd.p[pv + 1]);
            // a body across town from its owner isn't his: it once dragged the camera out of a raid and down the street
            double off = Math.hypot((lo[0] + hi[0]) / 2 - a.x, (lo[2] + hi[2]) / 2 - a.z);
            if (off > 5 && astray != a.id) { astray = a.id; System.out.printf(Locale.ROOT, "    (cam) %s's body is at %.1f,%.1f,%.1f and he's at %.1f,%.1f,%.1f%n", a.name, (lo[0] + hi[0]) / 2, lo[1], (lo[2] + hi[2]) / 2, a.x, a.y, a.z); }
            if (Float.isFinite(lo[0]) && hi[1] - lo[1] < 4 && off <= 5) return new AstrattoCam.Subject(a.name, r, (lo[0] + hi[0]) / 2, lo[1], (lo[2] + hi[2]) / 2, Math.max(hi[1] - lo[1] + .2f, .6f), Math.max(.35f, (float) Math.hypot(hi[0] - lo[0], hi[2] - lo[2]) / 2 + .2f), flat ? ax / al : -(float) Math.sin(a.yaw), flat ? az / al : -(float) Math.cos(a.yaw));
        }
        return new AstrattoCam.Subject(a.name, r, a.x, a.y, a.z, Math.max(.4f, a.eyeY() - a.y + .15f), .3f, -(float) Math.sin(a.yaw), -(float) Math.cos(a.yaw));
    }
    private static List<AstrattoCam.Subject> cast() {
        var l = new ArrayList<AstrattoCam.Subject>(); for (var a : leads) l.add(one(a, AstrattoCam.Role.LEAD)); for (var a : others) l.add(one(a, AstrattoCam.Role.SUPPORT)); var m = leads.getFirst();
        for (Npc n : g.npcs) if (n.loaded && n.alive && !leads.contains(n) && !others.contains(n) && Math.abs(n.x - m.x) < 12 && Math.abs(n.z - m.z) < 12) l.add(one(n, AstrattoCam.Role.EXTRA)); return l;
    }
    /** The town's only drawn round the player, so he comes along and stands behind the camera like a good assistant. */
    private static void stand(AstrattoCam.Shot s) {
        g.reviewCam = s.eyeLook(); if (leads.contains(g.player) || others.contains(g.player)) return;   // Jim: he's in the picture, he stays where he is
        float dx = s.ex() - s.lx(), dz = s.ez() - s.lz(), l = Math.max(.1f, (float) Math.hypot(dx, dz)), y = leads.getFirst().y;
        for (float d : new float[]{2, 3, 1.2f}) { float x = s.ex() + dx / l * d, z = s.ez() + dz / l * d; if (!g.vox.solid((int) Math.floor(x), (int) Math.floor(y + .1f), (int) Math.floor(z)) && !g.vox.solid((int) Math.floor(x), (int) Math.floor(y + 1.1f), (int) Math.floor(z))) { g.teleport(g.player, x, y, z); return; } }
    }
    private static float lost;
    private static float[] spot; private static rpg.actor.Actor watched;
    /** Jim: on a tripod. For a street full of people running off in five directions, chasing them only gets you rooftops. Off again at the next film(). */
    static boolean tripod;
    static void aim(float dt) { if (leads == null || !t.reel.rolling() || tripod) return; var s = cam.follow(cast(), brief, dt);
        var lead = leads.getFirst(); if (lead == watched && spot != null && Math.hypot(lead.x - spot[0], lead.z - spot[1]) > 5) { System.out.printf(Locale.ROOT, "    (cam) %s went from %.1f,%.1f to %.1f,%.1f in one frame%n", lead.name, spot[0], spot[1], lead.x, lead.z); lost = 1; }
        watched = lead; spot = new float[]{(float) lead.x, (float) lead.z};
        // whoever it was filming walked out, and it filmed the wallpaper for two seconds: pick somebody still in the room
        lost = s.score() < .35f ? lost + dt * 2 : s.score() < .55f ? lost + dt * .4f : lost < 0 ? lost + dt : 0; // a wall goes in a quarter second, a door frame in a bit over one
        if (lost > .5f && !cam.hold) { lost = -1; var was = leads; var with = others; var plan = brief; var all = new ArrayList<rpg.actor.Actor>(leads); all.addAll(others); all.removeIf(a -> a instanceof Npc n && !n.loaded); var next = all.isEmpty() ? null : settle(List.of(all.getFirst()), all.subList(1, all.size())); if (next == null || next.score() < s.score() + .1f) { leads = was; others = with; brief = plan; } else { cam.cutTo(next); s = next; } }
        s = bored(s, dt);
        g.reviewCam = s.eyeLook(); if (Math.hypot(g.player.x - s.ex(), g.player.z - s.ez()) > 8) stand(s); }
    private static float dull; private static float[] sat; private static rpg.actor.Actor sitter;
    /** Hoodie: it filmed one kneeling man's face for 25 seconds with the whole raid going on behind his head. Seven of nothing and it's somebody else's turn. */
    private static AstrattoCam.Shot bored(AstrattoCam.Shot s, float dt) {
        var lead = leads.getFirst(); boolean down = lead.ragdoll != 0 || lead instanceof Npc n && !n.alive;   // somebody lying there is the scene
        if (lead != sitter || sat == null || Math.hypot(lead.x - sat[0], lead.z - sat[1]) > .6 || lead instanceof Npc n && n.speech != null) { sitter = lead; sat = new float[]{lead.x, lead.z}; dull = 0; }
        if (down || cam.hold || others.isEmpty() || (dull += dt) < 7) return s;
        dull = 5; var was = leads; var with = others; var all = new ArrayList<rpg.actor.Actor>(leads); all.addAll(others); AstrattoCam.Shot best = null; List<rpg.actor.Actor> star = null;
        var busy = new ArrayList<Npc>(); for (Npc n : g.npcs) if (n != lead && n.loaded && n.alive && Math.abs(n.y - lead.y) < 2 && Math.hypot(n.x - lead.x, n.z - lead.z) < 10 && (n.speech != null || Math.hypot(n.vx, n.vz) > .6) && g.vox.sight(lead.x, lead.y + 1.6f, lead.z, n.x, n.y + 1.6f, n.z)) busy.add(n);   // same room: it once popped outside for a chat while the door went in
        busy.sort(Comparator.comparingDouble(n -> (n.speech != null ? 0 : 5) + Math.hypot(n.x - lead.x, n.z - lead.z)));
        for (Npc n : busy.subList(0, Math.min(3, busy.size()))) { leads = List.of(n); others = all.stream().filter(o -> o != n).toList(); var c = cam.find(cast(), brief, null); if (c != null && c.score() > .55f && (best == null || c.score() > best.score())) { best = c; star = List.of(n); } }
        if (best == null) { leads = was; others = with; return s; }
        var on = star.getFirst(); leads = star; others = all.stream().filter(o -> o != on).toList(); cam.cutTo(best); lost = -1; dull = 0; System.out.printf(Locale.ROOT, "    (cam) enough of %s, over to %s (%.2f)%n", lead.name, on.name, best.score()); return best;
    }
    /** Todd wanted this: hold(true) before the moment, hold(false) after it. No cutting away in between. Ends with the take. */
    static void hold(boolean on) { if (cam != null) cam.hold = on; }
    static AstrattoCam.Shot shot() { return g != null && g.city != null && g.city.story.playing() ? g.city.story.stage.shot() : leads == null ? null : cam.current(); }
    static void packUp() { if (leads == null) return; leads = null; cam.hold = false; g.reviewCam = null; t.gfx.fovDeg = fov; }
    /** Somebody walking, two people near each other, one shot each. CITY_ONLY=reelCam */
    static void reelCam() {
        t.section("AstrattoCam: finds its own spot"); CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "1"); t.frames(60);
        Npc walker = null, a = null, b = null; double far = 0, near = 9;
        for (Npc n : g.npcs) if (n.loaded && n.alive && n.distTo(g.player) < 45 && g.vox.sight(n.x, n.y + 1.5f, n.z, n.x, n.y + 14, n.z)) {
            double v = Math.hypot(n.vx, n.vz); if (v > far) { far = v; walker = n; }
            for (Npc o : g.npcs) if (o != n && o.loaded && o.alive && Math.hypot(n.vx, n.vz) + Math.hypot(o.vx, o.vz) < .2) { double d = Math.hypot(n.x - o.x, n.z - o.z); if (d > .7 && d < near) { near = d; a = n; b = o; } }
        }
        for (var size : new AstrattoCam.Size[]{AstrattoCam.Size.FULL, AstrattoCam.Size.CLOSE}) if (walker != null && film("walker " + size, size, AstrattoCam.Angle.THREE_QUARTER, List.of(walker), List.of())) { t.frames(360); double s = cam.current().score(); t.cut(); t.need(String.format(Locale.ROOT, "%s framed well enough to show somebody (%.2f)", walker.name, s), s > .6); }
        if (a == null) for (Npc n : g.npcs) for (Npc o : g.npcs) if (n != o && n.loaded && o.loaded && n.alive && o.alive && n.distTo(g.player) < 45 && Math.hypot(n.vx, n.vz) + Math.hypot(o.vx, o.vz) < .4) { double d = Math.hypot(n.x - o.x, n.z - o.z); if (d > .5 && d < near && Math.abs(n.y - o.y) < 1) { near = d; a = n; b = o; } }
        t.need("two people to film together", a != null);
        if (a != null && film("pair", AstrattoCam.Size.FULL, AstrattoCam.Angle.ANY, List.of(a, b), List.of())) { t.frames(240); double s = cam.current().score(); t.cut(); t.need(String.format(Locale.ROOT, "%s and %s framed together (%.2f)", a.name, b.name, s), s > .6); }
        // and under a roof, where there's no room to be clever
        Npc in = null; double close = 1e9; for (Npc n : g.npcs) if (n.loaded && n.alive && !n.offstage && n.routine != null && n.routine.doing.matches(".*(work|counter|desk|till|shel).*") && !g.vox.sight(n.x, n.y + 1.9f, n.z, n.x, n.y + 14, n.z)) { double d = n.distTo(g.player); if (d < close) { close = d; in = n; } }
        t.need("somebody's working indoors", in != null); if (in == null) return;
        if (t.need("a spot to see " + in.name + " indoors (" + in.routine.doing + ")", film("indoors", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(in), List.of()))) { t.frames(240); double s = cam.current().score(); t.cut(); t.need(String.format(Locale.ROOT, "%s framed well enough indoors (%.2f)", in.name, s), s > .55); }
    }
    static void reelTown() {
        t.section("EXSTRESS: the street"); CityChecksEvents.bind();
        int s = Integer.parseInt(System.getenv().getOrDefault("CITY_SECONDS", "60")); String hour = System.getenv("CITY_HOUR");
        if (hour != null) CityChecksEvents.hour(Double.parseDouble(hour));
        g.ui.console.core.set("ai_ignore_player", "1"); t.frames(30);
        // whoever's got the most company, seen wide
        Npc in = null; int most = -1; for (Npc n : g.npcs) if (n.loaded && n.alive && n.distTo(g.player) < 45 && g.vox.sight(n.x, n.y + 1.9f, n.z, n.x, n.y + 14, n.z)) { int k = 0; for (Npc o : g.npcs) if (o != n && o.loaded && o.alive && o.distTo(n) < 9) k++; if (k > most) { most = k; in = n; } }
        if (!t.need("somebody out there to film", in != null) || !t.need("a spot to see the street", film("street", AstrattoCam.Size.WIDE, AstrattoCam.Angle.ANY, List.of(in), List.of()))) return;
        long t0 = System.nanoTime(); t.frames(s * 20); t.reel.mark("a third in"); t.frames(s * 40); t.cut();
        System.out.printf("    (exstress) %d s of street took %.0f s%n", s, (System.nanoTime() - t0) / 1e9);
    }
    /** The route map's remembered steps, before and after a busy half minute of doors and people. CITY_ONLY=routeSteps */
    static void routeSteps() {
        t.section("Routes: remembered steps are still true"); int[] a = g.vox.navigation.auditSteps(); t.frames(1800); int[] b = g.vox.navigation.auditSteps();
        System.out.printf("    (steps) %d cells, %d wrong; half a minute on %d cells, %d wrong%n", a[0], a[1], b[0], b[1]); t.need("every remembered step is right", a[0] > 1000 && a[1] == 0 && b[1] == 0);
    }
    /** Long walks worked out a bit at a time come out the same as in one go. CITY_ONLY=routeSlices */
    static void routeSlices() {
        t.section("Routes: a bit at a time is the same way"); var nav = g.vox.navigation; var on = g.npcs.stream().filter(n -> n.loaded && n.alive).limit(60).toList(); int same = 0, all = 0, slices = 0, longest = 0; double worst = 0, begin = 0; nav.road = rpg.ai.RuntimeNavigation.ROAD;
        for (int i = 0; i + 1 < on.size(); i++) {
            Npc a = on.get(i), b = on.get(on.size() - 1 - i); if (a == b) continue;
            int[] whole = nav.route(a.x, a.y, a.z, b.x, b.y, b.z, d -> true, false, a.id, null, 0, false); long st = System.nanoTime(); var p = nav.plan(a.x, a.y, a.z, b.x, b.y, b.z, d -> true, false, a.id, null, 0, false); begin = Math.max(begin, (System.nanoTime() - st) / 1e6); int k = 1;
            for (;;) { long at = System.nanoTime(); boolean over = p.run(400); worst = Math.max(worst, (System.nanoTime() - at) / 1e6); if (over) break; k++; }
            all++; slices += k; longest = Math.max(longest, k); if (Arrays.equals(whole, p.legs)) same++;
        }
        nav.road = 1; System.out.printf(Locale.ROOT, "    (slices) %d of %d the same; %.1f slices on average, %d at most, the slowest %.1f ms, the slowest start %.1f ms%n", same, all, slices / (double) Math.max(1, all), longest, worst, begin);
        t.need("every way comes out the same", all > 30 && same == all); t.need("some of them were long enough to matter", longest > 2);
    }
    /** Down with a bad leg and still in charge of his own head. CITY_ONLY=floorMind */
    static void floorMind() {
        t.section("Down, not out: what a wounded man wants"); CityChecksEvents.bind(); CityChecksEvents.hour(13); g.ui.console.core.set("ai_ignore_player", "1");
        int[] lot = CityChecksStress.openLot(14, 14); float x = lot[0] + 7, z = lot[1] + 7, y = g.vox.standY(x, g.player.y, z); t.at(x + 6, y, z + 6, 0); t.frames(60);
        var folk = new ArrayList<Npc>(); Npc cop = null, thug = null;
        for (Npc n : g.npcs) { if (!n.alive || n.offstage || n.reacting) continue; if (n.watch()) { if (cop == null) cop = n; } else if (n.role == Npc.Role.THUG || n.combatant()) { if (thug == null) thug = n; } else if (!n.combatant() && folk.size() < 3) folk.add(n); }
        if (!t.need("three residents, an officer and a crew member", folk.size() == 3 && cop != null && thug != null)) return;
        // nobody near him: he calls out. A crew member stood over him: he drags himself off. The police, with a gun in his hand and nearly gone: he gives up and it falls out of it
        lie("alone", folk.get(0), null, x, y, z, Npc.FloorWant.CALL);
        lie("the one who shot him", folk.get(1), thug, x, y, z, Npc.FloorWant.CRAWL);
        Npc s = folk.get(2); s.eq.set(rpg.item.ItemDef.Slot.MAIN, new rpg.item.ItemStack(dark.item.CityItems.PISTOL, 1)); s.sheathed = false; s.hp = 1;
        lie("the police", s, cop, x, y, z, Npc.FloorWant.SURRENDER);
        t.need("he's given up as far as the police know", g.city.apprehension.surrendered(s.id) || g.law.inCustody(s)); t.need("the gun's out of his hand", s.eq.get(rpg.item.ItemDef.Slot.MAIN) == null);
    }
    private static void lie(String name, Npc n, Npc foe, float x, float y, float z, Npc.FloorWant expect) {
        for (Npc o : g.npcs) if (o != n && o != foe && o.loaded && o.distTo(n) < 3 && Math.hypot(o.x - x, o.z - z) < 3) g.teleport(o, x + 12, y, z);
        g.teleport(n, x, y, z); if (foe != null) { g.teleport(foe, x + 5, y, z); n.cs.lastAttacker = foe.id; n.fightTarget = foe.watch() ? foe.id : 0; }
        t.at(x + 4, y, z + 4, 0); t.frames(40); g.reactions.knockDown(n, 1, 0, 30, n.x, n.y + .5f, n.z); g.gore.of(n).legAt = g.time;
        film(name, AstrattoCam.Size.FULL, AstrattoCam.Angle.ANY, List.of(n), foe == null ? List.of() : List.of(foe));
        var seen = new LinkedHashMap<Npc.FloorWant, Integer>(); var said = new LinkedHashSet<String>(); float x0 = n.x, z0 = n.z;
        for (int f = 0; f < 420; f++) { t.frames(1); if (n.floored(g.time)) seen.merge(n.floorWant, 1, Integer::sum); if (n.speech != null) said.add(n.speech); if (foe != null && !foe.watch()) { foe.fightTarget = 0; } }
        t.cut(); System.out.printf("    (floor) %s: %s wanted %s, said %s, still held %s, moved %.2f m%n", name, n.name, seen, said, n.reacting, Math.hypot(n.x - x0, n.z - z0));
        int all = seen.values().stream().mapToInt(v -> v).sum(); t.need(name + ": he wants " + expect, all > 200 && seen.getOrDefault(expect, 0) > all * .8); t.need(name + ": he says something", !said.isEmpty());
    }
}
