package dark.ai;

import dark.world.CityFixtures;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.objects.Door;

/** Jim: the way out of a building. Every door onto the street is one, as long as it opens and he isn't stood in it. */
public final class Exits {
    /** How far clear of the building they go before they'll stop and look back (m). */
    private static final float CLEAR = 11;
    private final Rpg g;
    public int used;
    /** What a frightened man's made up his mind to: that door, or keeping away from them till one's clear. */
    private static final class Plan { DevCity.Place place; boolean waiting, knew; double since, seen, last, picked = -9, stop = -1, stopped = -99; float[] to, spot; int turns; }
    private final java.util.Map<Long, Plan> plans = new java.util.HashMap<>();
    /** He sticks to it this long unless they come into view, and sits tight this long without a sign of them before he tries the door again (s). */
    private static final double STICK = 2, PEEK = 5;
    private Plan plan(Npc n) { Plan p = plans.get(n.id); return p == null || Math.abs(g.time - p.last) > 10 ? null : p; }
    /** Made for a door and not through it yet. Losing sight of her halfway doesn't turn him round. */
    public boolean leaving(Npc n) { Plan p = plan(n); return p != null && !p.waiting && p.to != null && p.place != null && p.place.inside(n.x, n.z); }
    /** Just walked into the sight of them. Half a second or so of nothing at all. */
    public boolean stopped(Npc n) { Plan p = plan(n); return p != null && g.time < p.stop; }
    public boolean stuck(Npc n) { Plan p = plan(n); return p != null && p.waiting; }
    /** How often he's changed his mind this time round. */
    public int turns(Npc n) { Plan p = plan(n); return p == null ? 0 : p.turns; }
    /** He only just got out of there. He's not hiding back inside. */
    public boolean stayOut(Npc n, float x, float z) { Plan p = plans.get(n.id); return p != null && p.to != null && g.time >= p.last && g.time - p.last < 60 && !p.place.inside(n.x, n.z) && p.place.inside(x, z); }
    /** Does he know where they are this second? In front of him and in view, or near enough to hear. Otherwise it's the last place he saw them. */
    public boolean knows(Npc n, rpg.actor.Actor f) {
        double d = n.distTo(f), pace = Math.hypot(f.vx, f.vz); if (d > 40) return false;
        if (d < (f.sneaking ? .8 : pace > 5 ? 9 : pace > 3 ? 5 : pace > .5 ? 2.5 : 1)) return true;
        double off = Math.abs(rpg.actor.Actor.wrap((float) Math.atan2(-(f.x - n.x), -(f.z - n.z)) - n.yaw));
        return off < 1.75 && g.vox.sight(n.x, n.eyeY(), n.z, f.x, f.chestY(), f.z);
    }
    public Exits(Rpg g) { this.g = g; }

    /** Every way onto the street from here: x, z, and which way is out. */
    public java.util.List<float[]> street(DevCity.Place p) {
        var l = new java.util.ArrayList<float[]>();
        for (var e : CityFixtures.DOORS.entrySet()) if (e.getKey().startsWith(p.id + "/") && !e.getValue().locked) { float[] o = outward(e.getValue(), p); if (o != null) l.add(o); }
        return l;
    }
    /** Does going straight from a to b take you past him, within arm's reach? Leaving from right beside him doesn't count. */
    private static boolean past(double ax, double az, double bx, double bz, double fx, double fz) {
        double dx = bx - ax, dz = bz - az, len = dx * dx + dz * dz; if (len < .01) return false;
        double t = ((fx - ax) * dx + (fz - az) * dz) / len; if (t <= 0) return false; t = Math.min(1, t);
        return Math.hypot(ax + dx * t - fx, az + dz * t - fz) < 1.5;
    }
    /** Will he be in that doorway by the time I am? */
    private static boolean meets(double mine, float[] o, float fx, float fz, rpg.actor.Actor him) {
        if (him == null || Math.hypot(him.vx, him.vz) < .4) return false;
        for (double s = .5; s <= 2.5; s += .5) if (Math.hypot(fx + him.vx * s - o[0], fz + him.vz * s - o[1]) < 1.3 && mine / 5 > s - .6) return true;
        return false;
    }
    /** Which way is out of this door (x, z), or null when both sides of it are indoors. */
    private float[] outward(Door d, DevCity.Place p) {
        float sx = 0, sz = 0; for (int[] c : d.cells) { sx += c[0] + .5f; sz += c[1] + .5f; } sx /= d.cells.length; sz /= d.cells.length;
        for (float[] w : new float[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            if (p.inside(sx + w[0] * 1.5f, sz + w[1] * 1.5f) || !p.inside(sx - w[0] * 1.5f, sz - w[1] * 1.5f)) continue;
            if (g.vox.navigation.validPoint(sx + w[0] * 1.5f, d.floor, sz + w[1] * 1.5f, q -> true)) return new float[]{sx, sz, w[0], w[1]};
        }
        return null;
    }
    /** Simon: the other way round. The nearest open door to get behind, and not past him to reach it: x, z, how far. Null: nothing open. */
    public float[] into(Npc n, float fx, float fz, float most) {
        float[] best = null; double least = most;
        for (var e : CityFixtures.DOORS.entrySet()) {
            Door d = e.getValue(); int cut = e.getKey().indexOf('/'); if (cut < 0 || Math.abs(d.floor - n.y) > 1.5) continue;
            String id = e.getKey().substring(0, cut); boolean his = d.keeps(n.id); if (!his && (d.locked || g.city.stores.get(id) == null || g.city.trade != null && !g.city.trade.open(id))) continue;
            var p = DevCity.placeOrNull(id); float[] o = p == null ? null : outward(d, p); if (o == null || p.inside(fx, fz)) continue;
            double mine = Math.hypot(n.x - o[0], n.z - o[1]); if (mine >= least || Math.hypot(fx - o[0], fz - o[1]) < Math.max(5, mine * .75) || past(n.x, n.z, o[0], o[1], fx, fz)) continue;
            for (float in = 6; in > 2; in -= 1) for (float side : new float[]{0, 2, -2}) {
                float x = o[0] - o[2] * in - o[3] * side, z = o[1] - o[3] * in + o[2] * side;
                if (best != null && best[2] == (float) mine || !p.inside(x, z) || !g.vox.navigation.validPoint(x, n.y, z, q -> false)) continue;
                least = mine; best = new float[]{x, z, (float) mine};
            }
        }
        return best;
    }
    /** Where to run to from in here, with what they're running from at x, z. Null: they're outside, or there's no way out that isn't past him. */
    public float[] way(Npc n, float fx, float fz) { return look(n, fx, fz, null, true, null, new boolean[1]); }
    /** What a frightened man does indoors. A door she's just walked into isn't his door any more, but he doesn't change his mind every step either. Null: not my business. */
    public float[] leave(Npc n, rpg.actor.Actor f) {
        boolean place = f == n, know = !place && knows(n, f);
        if (know || !place && n.fearOf != f.id) { n.fearX = f.x; n.fearZ = f.z; if (n.fearOf == f.id) n.fearSeenAt = g.time; }
        Plan p = plan(n); boolean fresh = p == null; if (fresh) { p = new Plan(); p.seen = g.time; }
        boolean came = know && !p.knew; p.knew = know; if (know) p.seen = g.time;
        // in the doorway or just through it, and only now does she see him
        if (came && !fresh && !p.waiting && p.to != null && g.time - p.stopped > 8 && n.distTo(f) < 14 && Math.hypot(n.x - p.to[2], n.z - p.to[3]) < 3.5) { p.stopped = g.time; p.stop = g.time + .45 + .4 * g.roll(n.id, 617); p.last = g.time; rpg.render.Faces.startle(g, n, rpg.render.Faces.Mood.AFRAID, 3); }
        boolean held = !fresh && g.time - p.since < STICK && !came;
        if (held && p.waiting && p.spot != null) { p.last = g.time; return corner(n, n.fearX, n.fearZ, p); }
        if (held && !p.waiting && !know && p.to != null && p.place.inside(n.x, n.z)) { p.last = g.time; return p.to; }
        // each time he's tried it and she was still there, he gives it longer
        boolean[] his = {false}; float[] w = look(n, n.fearX, n.fearZ, know ? f : null, place || g.time - p.seen < PEEK * (1 + p.turns / 2.0), p.waiting ? null : p.to, his);
        if (w == null && (place || !his[0])) return null;
        boolean waits = w == null, other = !fresh && (waits != p.waiting || !waits && p.to != null && (w[2] != p.to[2] || w[3] != p.to[3]));
        if (fresh) { plans.values().removeIf(q -> Math.abs(g.time - q.last) > 90); plans.put(n.id, p); p.since = g.time; }
        if (other) { p.turns++; p.since = g.time; p.spot = null; p.picked = -9; }
        p.last = g.time; p.waiting = waits; p.place = DevCity.placeAt(n.x, n.z);
        if (waits) return corner(n, n.fearX, n.fearZ, p);
        return p.to = w;
    }
    /** Away from them, out of sight if there's anywhere, and not past them to get there. */
    private float[] corner(Npc n, float fx, float fz, Plan s) {
        boolean bad = s.spot == null || Math.hypot(s.spot[0] - fx, s.spot[1] - fz) < 4 || g.vox.sight(fx, n.y + 1.5f, fz, s.spot[0], n.y + 1, s.spot[1]);
        if (!bad || g.time - s.picked < .8) return s.spot;
        s.picked = g.time; var p = DevCity.placeAt(n.x, n.z); if (p == null) return s.spot;
        float[] best = null; double most = -1e9;
        for (int i = 0; i < 48; i++) {
            double a = i * 2.39996, r = 1.5 + 12.5 * Math.sqrt(i / 48.0); float x = (float) Math.floor(n.x + r * Math.cos(a)) + .5f, z = (float) Math.floor(n.z + r * Math.sin(a)) + .5f;
            if (!p.inside(x, z) || !g.vox.navigation.validPoint(x, n.y, z, q -> false) || past(n.x, n.z, x, z, fx, fz)) continue;
            double off = Math.hypot(x - fx, z - fz), score = Math.min(12, off) - r * .15 + (g.vox.sight(fx, n.y + 1.5f, fz, x, n.y + 1, z) ? 0 : 9);
            if (off < 2.5) continue; if (s.spot != null && Math.hypot(x - s.spot[0], z - s.spot[1]) < 1) score += 1.5;
            if (score > most) { most = score; best = new float[]{x, z}; }
        }
        if (best != null) s.spot = best; return s.spot;
    }
    private float[] look(Npc n, float fx, float fz, rpg.actor.Actor him, boolean known, float[] mind, boolean[] blocked) {
        var p = DevCity.placeAt(n.x, n.z);
        if (p == null || !p.has("indoors") && p.doors.isEmpty() || !p.inside(n.x, n.z) || Math.hypot(n.x - fx, n.z - fz) > 40) return null;
        float[] best = null; double least = 1e9;
        for (var e : CityFixtures.DOORS.entrySet()) {
            Door d = e.getValue(); if (!e.getKey().startsWith(p.id + "/") || d.locked && !d.keeps(n.id) || Math.abs(d.floor - n.y) > 1.5) continue;
            float[] o = outward(d, p); if (o == null) continue;
            double mine = Math.hypot(n.x - o[0], n.z - o[1]), his = Math.hypot(fx - o[0], fz - o[1]);
            // he's out there and she can see him through the glass. That's not a way out, that's an introduction
            if (known && him != null && !p.inside(fx, fz) && his < 9 && (fx - o[0]) * o[2] + (fz - o[1]) * o[3] > 0) { blocked[0] = true; continue; }
            if (known && (his < 1.8 || his < mine * .75 && his < 6 || past(n.x, n.z, o[0], o[1], fx, fz) || meets(mine, o, fx, fz, him))) { blocked[0] = true; continue; }   // straight into his arms
            double cost = mine - Math.min(6, his) * .5 - (mind != null && mind[2] == o[0] && mind[3] == o[1] ? 4 : 0); if (cost < least) { least = cost; best = o; }
        }
        if (best == null) return null;
        for (float far = CLEAR; far > 1.4f; far -= 1.5f) for (float side : new float[]{0, 3, -3}) {
            float x = best[0] + best[2] * far - best[3] * side, z = best[1] + best[3] * far + best[2] * side;
            if (g.vox.navigation.validPoint(x, n.y, z, q -> true) && !p.inside(x, z)) { if (known && past(best[0], best[1], x, z, fx, fz)) { blocked[0] = true; continue; } return new float[]{x, z, best[0], best[1]}; }
        }
        return null;
    }
}
