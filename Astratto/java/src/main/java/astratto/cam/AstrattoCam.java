package astratto.cam;

import java.util.*;

/**
 * AstrattoCam: finds somewhere worth standing. Nobody holds it and it isn't the player. Tell it who matters, how big and
 * from which side; it tries a few hundred spots, scores each from 0 to 1 the way a camera operator would grumble about
 * them, polishes the best few and hands back the winner with its reasons. {@link #grade} scores a camera somebody else
 * placed by the same rules. {@link #follow} keeps a moving scene framed without jittering about.
 * <p>The scoring is viewpoint computation (Ranon and Urli, 2014: every wish a satisfaction from 0 to 1, then combined). Wishes: seen, size,
 * angle, thirds with lead room and headroom, the others in shot and not stacked, light on the face, depth behind, nothing
 * against the lens, and on a cut the 180 and 30 degree rules. Hoodie: it knows no game. The world comes in through Sight.
 */
public final class AstrattoCam {
    /** What the camera needs to know about the world. */
    public interface Sight {
        /** Nothing solid between two points. */
        boolean clear(float x0, float y0, float z0, float x1, float y1, float z1);
        /** That point's inside something. */
        boolean solid(float x, float y, float z);
    }
    /** LEAD must be seen, SUPPORT should be in the shot, EXTRA only matters if they get in the way. */
    public enum Role { LEAD, SUPPORT, EXTRA }
    /** How much of the picture's height a lead takes up. */
    public enum Size { WIDE(.3f), FULL(.68f), MEDIUM(1.25f), CLOSE(2.1f); public final float tall; Size(float t) { tall = t; } }
    public enum Angle { ANY, FRONT, THREE_QUARTER, SIDE, BACK }
    /** x, y, z at the feet; (fx, fz) the way it faces, or for somebody lying down the way his head points. A hand or a door knob is one too: small, low radius. */
    public record Subject(String name, Role role, float x, float y, float z, float height, float radius, float fx, float fz) {}
    /** @param fov vertical, degrees. @param light the way TO the light, or null. @param high steepest look down allowed, degrees. */
    public record Brief(Size size, Angle angle, float fov, float aspect, float[] light, float high) {
        public static Brief of(Size s, Angle a) { return new Brief(s, a, 45, 16 / 9f, null, 28); }
        public Brief lit(float... to) { return new Brief(size, angle, fov, aspect, to, high); }
        public Brief lens(float f) { return new Brief(size, angle, f, aspect, light, high); }
    }
    /** A place to stand and a point to look at. Score 0 to 1, and what each wish thought of it. */
    public record Shot(float ex, float ey, float ez, float lx, float ly, float lz, float fov, float score, Map<String, Float> wishes) {
        /** Public review scale. Negative means an ungraded survey camera. */
        public float grade10() { return score < 0 ? -1 : Math.clamp(score, 0, 1) * 10; }
        public float[] eyeLook() { return new float[]{ex, ey, ez, lx, ly, lz}; }
        /** The worst complaints first, in words. Empty if there's nothing to moan about. */
        public String why() {
            var b = new StringBuilder(); wishes.entrySet().stream().filter(e -> e.getValue() < .5f).sorted(Map.Entry.comparingByValue()).limit(3)
                .forEach(e -> b.append(b.isEmpty() ? "" : ", ").append(MOAN.getOrDefault(e.getKey(), e.getKey())).append(String.format(Locale.ROOT, " (%.1f/10)", 10 * e.getValue()))); return b.toString();
        }
    }
    private static final Map<String, String> MOAN = Map.ofEntries(Map.entry("headroom", "top clipped"), Map.entry("margin", "lead touches edge"), Map.entry("footroom", "feet clipped"), Map.entry("seen", "lead hidden"), Map.entry("level", "too steep"), Map.entry("crowd", "somebody's in the foreground"), Map.entry("size", "wrong size"), Map.entry("angle", "wrong side"), Map.entry("frame", "badly placed in frame"), Map.entry("others", "others cut off"), Map.entry("apart", "bodies stacked up"), Map.entry("light", "face in the dark"), Map.entry("depth", "flat against a wall"), Map.entry("lens", "scenery in the way"), Map.entry("cropped", "somebody big cut off by the edge"), Map.entry("cut", "jarring cut"), Map.entry("between", "can't see what's going on between them"), Map.entry("small", "too small to make out"), Map.entry("faces", "nobody's face to the camera"));
    private static final Map<String, Float> WEIGHT = Map.ofEntries(Map.entry("headroom", 1.3f), Map.entry("margin", 1.4f), Map.entry("footroom", 1f), Map.entry("seen", 4f), Map.entry("size", 2f), Map.entry("angle", 3f), Map.entry("frame", 2f), Map.entry("others", 1.5f), Map.entry("apart", 1f), Map.entry("light", 1f), Map.entry("depth", .5f), Map.entry("lens", 2f), Map.entry("crowd", 2f), Map.entry("level", 2f), Map.entry("cut", 1f));
    /** Good enough to show somebody. */
    public static final float GOOD = .7f;
    /** Under this it isn't a shot, it's a mistake: nobody films from there. */
    public static final float PASS = .5f;

    private final Sight world; private Shot now; private double badFor; private float[] at; private float vx, vy, vz;
    public AstrattoCam(Sight world) { this.world = world; }
    /** True: stay on this shot whatever walks in front of it, for a moment you can't cut away from. It still follows. */
    public boolean hold;
    /** The shot it's on, or null. */
    public Shot current() { return now; }
    /** Forgets the last shot, so the next one owes it nothing. */
    public void cutTo(Shot s) { now = s; badFor = 0; at = null; vx = vy = vz = 0; }

    /** The best spot it can find, or null if the leads can't be seen from anywhere. {@code after}: the shot it cuts from, or null. */
    public Shot find(List<Subject> who, Brief b, Shot after) { return find(who, b, after, null); }
    /** Somewhere the camera's allowed to stand, from the middle of the leads. {@link Cinematic} keeps it on the audience's side with this. */
    interface Where { boolean ok(float x, float z, float cx, float cz); }
    /** Any old camera, or null if it's inside something. */
    Shot through(float ex, float ey, float ez, float lx, float ly, float lz, List<Subject> who, Brief b) { return stuck(ex, ey, ez) ? null : grade(ex, ey, ez, lx, ly, lz, who, b, null); }
    static float[] look(float ex, float ey, float ez, List<Subject> who, Brief b) { return aim(ex, ey, ez, who.stream().filter(s -> s.role == Role.LEAD).toList(), b); }
    Shot find(List<Subject> who, Brief b, Shot after, Where where) {
        var leads = who.stream().filter(s -> s.role == Role.LEAD).toList(); if (leads.isEmpty()) return null;
        float[] c = centre(leads, b.size); float tan = (float) Math.tan(Math.toRadians(b.fov / 2)), reach = 0;
        for (Subject s : leads) reach = Math.max(reach, (float) Math.hypot(s.x - c[0], s.z - c[2]) + s.radius);
        float base = Math.max(leads.getFirst().height / (2 * tan * b.size.tall), reach / (tan * b.aspect * .75f)) + (leads.size() == 1 ? 0 : reach * .5f);
        var top = new ArrayList<float[]>(); var got = new ArrayList<Shot>();
        for (int a = 0; a < 32; a++) for (float up : new float[]{-4, 4, 12, 22}) for (float k : new float[]{.8f, 1, 1.3f}) {
            if (up > b.high) continue; float[] p = {(float) (a * Math.PI / 16), (float) Math.toRadians(up), base * k}; Shot s = at(p, c, who, leads, b, after, where); if (s != null) { top.add(p); got.add(s); }
        }
        Integer[] by = new Integer[got.size()]; Arrays.setAll(by, i -> i); Arrays.sort(by, (i, j) -> Float.compare(got.get(j).score, got.get(i).score)); Shot best = null;
        for (int i = 0; i < Math.min(5, by.length); i++) {   // shuffle the best few about until it stops helping
            float[] p = top.get(by[i]).clone(); Shot s = got.get(by[i]); float da = .1f, du = .07f, dk = .12f;
            for (int go = 0; go < 6; go++) { boolean up = false; for (float[] d : new float[][]{{da, 0, 0}, {-da, 0, 0}, {0, du, 0}, {0, -du, 0}, {0, 0, dk}, {0, 0, -dk}}) { float[] q = {p[0] + d[0], Math.min((float) Math.toRadians(b.high), p[1] + d[1]), p[2] * (1 + d[2])}; Shot t = at(q, c, who, leads, b, after, where); if (t != null && t.score > s.score) { s = t; p = q; up = true; } } if (!up) { da /= 2; du /= 2; dk /= 2; } }
            if (best == null || s.score > best.score) best = s;
        }
        return best;
    }
    private Shot at(float[] p, float[] c, List<Subject> who, List<Subject> leads, Brief b, Shot after, Where where) {
        float flat = (float) Math.cos(p[1]) * p[2], ex = c[0] + (float) Math.cos(p[0]) * flat, ey = c[1] + (float) Math.sin(p[1]) * p[2], ez = c[2] + (float) Math.sin(p[0]) * flat;
        if (where != null && !where.ok(ex, ez, c[0], c[2]) || stuck(ex, ey, ez)) return null;
        for (Subject s : who) if (Math.hypot(s.x - ex, s.z - ez) < s.radius + .35f && ey > s.y - .2f && ey < s.y + s.height + .2f) return null;   // not up somebody's nose
        float[] look = aim(ex, ey, ez, leads, b); Shot s = grade(ex, ey, ez, look[0], look[1], look[2], who, b, after); return s.wishes.get("seen") < .3f ? null : s;
    }
    private boolean stuck(float x, float y, float z) { for (float[] d : new float[][]{{0, 0, 0}, {.2f, 0, 0}, {-.2f, 0, 0}, {0, 0, .2f}, {0, 0, -.2f}, {0, -.25f, 0}, {0, .2f, 0}}) if (world.solid(x + d[0], y + d[1], z + d[2])) return true; return false; }
    private static float face(Subject s) { return s.y + s.height * .88f; }
    /** The middle of what matters: chest height for one, the lot of them for more. Tight shots go up to eye level, or you're filming nostrils. */
    private static float[] centre(List<Subject> l, Size size) { float x = 0, y = 0, z = 0, k = size == Size.CLOSE ? .9f : size == Size.MEDIUM ? .84f : .7f; for (Subject s : l) { x += s.x; y += s.y + s.height * k; z += s.z; } int n = l.size(); return new float[]{x / n, y / n, z / n}; }
    /** Where in the picture the lead belongs: a third across with room in front of the nose, eyes on the upper third. */
    private static float[] want(float ex, float ez, List<Subject> leads, Brief b) {
        float x = 0, y = b.size == Size.WIDE ? .1f : b.size == Size.FULL ? .5f : b.size == Size.MEDIUM ? .3f : .15f;
        if (leads.size() == 1) { Subject s = leads.getFirst(); float dx = s.x - ex, dz = s.z - ez, l = (float) Math.hypot(dx, dz), side = l < 1e-3f ? 0 : (s.fx * -dz + s.fz * dx) / l; x = -Math.clamp(side * 1.3f, -1, 1) / 3; }
        return new float[]{x, y};
    }
    private static float[] aim(float ex, float ey, float ez, List<Subject> leads, Brief b) {
        float tx = 0, ty = 0, tz = 0; for (Subject s : leads) { tx += s.x; ty += face(s); tz += s.z; } int n = leads.size(); tx /= n; ty /= n; tz /= n;
        float[] w = want(ex, ez, leads, b); double yaw = Math.atan2(tz - ez, tx - ex), pitch = Math.atan2(ty - ey, Math.hypot(tx - ex, tz - ez)); float tan = (float) Math.tan(Math.toRadians(b.fov / 2)); float[] look = null;
        for (int i = 0; i < 4; i++) { look = new float[]{ex + (float) (Math.cos(yaw) * Math.cos(pitch)) * 4, ey + (float) Math.sin(pitch) * 4, ez + (float) (Math.sin(yaw) * Math.cos(pitch)) * 4}; float[] q = project(new Eye(ex, ey, ez, look[0], look[1], look[2], tan, b.aspect), tx, ty, tz); yaw += Math.atan((q[0] - w[0]) * tan * b.aspect); pitch = Math.clamp(pitch + Math.atan((q[1] - w[1]) * tan), -1.2, 1.2); }
        return look;
    }
    private static final class Eye {
        final float x, y, z, fx, fy, fz, rx, rz, ux, uy, uz, tan, aspect;
        Eye(float x, float y, float z, float lx, float ly, float lz, float tan, float aspect) {
            this.x = x; this.y = y; this.z = z; this.tan = tan; this.aspect = aspect; float dx = lx - x, dy = ly - y, dz = lz - z, l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz); fx = dx / l; fy = dy / l; fz = dz / l;
            float h = Math.max(1e-4f, (float) Math.hypot(fx, fz)); rx = -fz / h; rz = fx / h; ux = -rz * fy; uy = rz * fx - rx * fz; uz = rx * fy;
        }
    }
    /** Point to picture: -1 to 1 across (right positive) and up; third is how far ahead, negative behind. */
    private static float[] project(Eye e, float x, float y, float z) { float dx = x - e.x, dy = y - e.y, dz = z - e.z, d = dx * e.fx + dy * e.fy + dz * e.fz, k = Math.max(.05f, Math.abs(d)) * e.tan; return new float[]{(dx * e.rx + dz * e.rz) / (k * e.aspect), (dx * e.ux + dy * e.uy + dz * e.uz) / k, d}; }
    private static float near(float v, float want, float slack) { float d = Math.max(0, Math.abs(v - want) - slack * .3f) / slack; return (float) Math.exp(-d * d); }
    private static boolean inside(float[] q, float m) { return q[2] > .1f && Math.abs(q[0]) < m && Math.abs(q[1]) < m; }

    /** Scores any camera at all, including one a person put there. */
    public Shot grade(float ex, float ey, float ez, float lx, float ly, float lz, List<Subject> who, Brief b, Shot after) {
        float tan = (float) Math.tan(Math.toRadians(b.fov / 2)); Eye e = new Eye(ex, ey, ez, lx, ly, lz, tan, b.aspect); var w = new LinkedHashMap<String, Float>(); var leads = who.stream().filter(s -> s.role == Role.LEAD).toList();
        if (leads.isEmpty()) return new Shot(ex, ey, ez, lx, ly, lz, b.fov, 0, Map.of("seen", 0f));
        float headroom=1, footroom=1, margin=1;
        float seen = 1, size = 1, angle = 1, light = 1, depth = 1; float need = Math.max(leads.getFirst().height / (2 * tan * b.size.tall), 0);
        for (Subject s : leads) {
            // Two faces can average to dead centre while one of them is half out of frame.
            float[] top = project(e,s.x,s.y+s.height,s.z);
            float[] bottom = project(e,s.x,s.y,s.z);
            float radius = s.radius / (Math.max(.05f,top[2]) * tan * b.aspect);
            float side = Math.abs(top[0])+radius;
            // With a pitched lens the nearer feet can leave the frame first.
            if (b.size == Size.FULL || b.size == Size.WIDE)
                side = Math.max(side, Math.abs(bottom[0])+s.radius/(Math.max(.05f,bottom[2])*tan*b.aspect));
            margin = Math.min(margin, Math.clamp((1.04f-side)/.16f,0,1));
            headroom = Math.min(headroom, Math.clamp((1.025f-top[1])/.14f,0,1));
            footroom = Math.min(footroom, Math.clamp((1.025f+bottom[1])/.14f,0,1));
            seen = Math.min(seen, seen(e, s, who, b.size)); float dx = s.x - ex, dz = s.z - ez, d = Math.max(.01f, (float) Math.hypot(dx, dz)); float[] q = project(e, s.x, s.y + s.height * .6f, s.z);
            float tall = s.height / (2 * Math.max(.05f, q[2]) * tan); if (leads.size() == 1) { float right = Math.max(s.height / (2 * tan * b.size.tall), s.radius / (tan * b.aspect * .75f)); size = near((float) Math.log(right / Math.max(.05f, q[2])), 0, .45f); } else size = Math.min(size, Math.clamp(tall / .12f, 0, 1));   // somebody lying down is wide, not tall
            float dot = -(s.fx * dx + s.fz * dz) / d;   // 1: looking down the lens, -1: we're looking at the back of a head
            float deg = (float) Math.toDegrees(Math.acos(Math.clamp(dot, -1, 1)));
            // flat on the floor (wider than tall) he faces the way his head points. From behind the head that's a film of a haircut, whatever anybody asked for
            // A directionless landscape has no face. Keep the projected coverage and sightline tests.
            if (s.fx == 0 && s.fz == 0 && b.angle == Angle.ANY && b.size == Size.WIDE) { /* no facing penalty */ } else
            if (s.radius > s.height) { seen = Math.min(seen, Math.clamp((deg - 20) / 35, .15f, 1)); angle = Math.min(angle, near(deg, 95, 45)); } else
            angle = Math.min(angle, switch (b.angle) { case ANY -> Math.clamp(1.25f - deg / 160, .3f, 1); case FRONT -> near(deg, 10, 30); case THREE_QUARTER -> near(deg, 42, 28); case SIDE -> near(deg, 85, 28); case BACK -> near(deg, 160, 35); });
            if (b.light != null && b.angle != Angle.BACK) { float fl = (float) Math.hypot(b.light[0], b.light[2]); float key = fl < .05f ? 0 : -(b.light[0] * dx + b.light[2] * dz) / (fl * d); boolean shade = !world.clear(s.x + b.light[0] * .6f, face(s) + b.light[1] * .6f, s.z + b.light[2] * .6f, s.x + b.light[0] * 14, face(s) + b.light[1] * 14, s.z + b.light[2] * 14); light = Math.min(light, shade ? .6f : Math.clamp(.7f + key * .4f, .3f, 1)); }
            float far = 1; while (far < 12 && world.clear(s.x + dx / d * .5f, face(s), s.z + dz / d * .5f, s.x + dx / d * (far + 2), face(s), s.z + dz / d * (far + 2))) far += 2; depth = Math.min(depth, .4f + .6f * far / 13);
        }
        float cx = 0, cy = 0; for (Subject s : leads) { float[] q = project(e, s.x, face(s), s.z); cx += q[0]; cy += q[1]; } cx /= leads.size(); cy /= leads.size(); float[] t = want(ex, ez, leads, b);
        if (b.size != Size.CLOSE) {
            w.put("margin",margin);
            w.put("headroom",headroom);
            if (b.size != Size.MEDIUM) w.put("footroom",footroom);
        }
        w.put("seen", seen); w.put("size", size); w.put("angle", angle); w.put("frame", (float) Math.sqrt(near(cx, t[0], .4f) * near(cy, t[1], .4f)));
        int n = 0; float others = 0, apart = 1; var cast = who.stream().filter(s -> s.role != Role.EXTRA).toList();
        for (Subject s : cast) if (s.role == Role.SUPPORT) { n++; others += inside(project(e, s.x, face(s), s.z), .97f) ? .35f + .65f * seen(e, s, who, Size.WIDE) : 0; } if (n > 0) w.put("others", others / n);
        for (int i = 0; i < cast.size(); i++) for (int j = i + 1; j < cast.size(); j++) { Subject a = cast.get(i), o = cast.get(j); float[] p = project(e, a.x, face(a), a.z), q = project(e, o.x, face(o), o.z); if (p[2] < .1f || q[2] < .1f) continue; float room = (a.radius / p[2] + o.radius / q[2]) / (tan * b.aspect); apart = Math.min(apart, Math.clamp(Math.abs(p[0] - q[0]) / Math.max(.01f, room), .15f, 1)); }
        if (cast.size() > 1) w.put("apart", apart); if (b.light != null) w.put("light", light); w.put("depth", depth);
        int open = 0, all = 0, low = 0, under = 0; for (float u = -.8f; u < .9f; u += .4f) for (float v = -.8f; v < .9f; v += .8f) { all++; float gx = e.fx + e.rx * u * tan * b.aspect + e.ux * v * tan, gy = e.fy + e.uy * v * tan, gz = e.fz + e.rz * u * tan * b.aspect + e.uz * v * tan; float k = Math.min(1.4f, need * .5f); boolean ok = world.clear(ex, ey, ez, ex + gx * k, ey + gy * k, ez + gz * k); if (ok) open++; if (v < 0 && ey + gy * k > leads.getFirst().y + .1f) { low++; if (!ok) under++; } } 
        // a tree trunk three metres off isn't on the lens, but it still eats half the picture. Nothing below the middle: that's the floor
        int wide = 0, tried = 0; Subject m = leads.getFirst(); float dist = (float) Math.hypot(m.x - ex, m.z - ez) * .85f; for (float u = -.9f; u < 1; u += .3f) for (float v = -.1f; v < .8f; v += .4f) { tried++; float gx = e.fx + e.rx * u * tan * b.aspect + e.ux * v * tan, gy = e.fy + e.uy * v * tan, gz = e.fz + e.rz * u * tan * b.aspect + e.uz * v * tan; if (world.clear(ex, ey, ez, ex + gx * dist, ey + gy * dist, ez + gz * dist)) wide++; }
        // a wine rack right under the lens and two heads over the top of it: that was a 9.2. The floor doesn't count, a low shot's allowed to see that
        w.put("lens", stuck(ex, ey, ez) ? 0 : (float) open / all * (low == 0 ? 1 : Math.clamp(1.25f - 1.2f * under / low, .05f, 1)) * Math.clamp(((float) wide / tried - .35f) / .45f, .05f, 1));   // it once filmed planks for twelve seconds with half a face in the corner, and called it .79
        // somebody's haircut in the corner of the lens: whoever's nearer than the lead and not part of it, by how much picture they eat
        // the leads count too, once they're twice as near as the rest: one of them filled half a raid with his jacket
        float mid = 0; for (Subject s : leads) mid += (float) Math.hypot(s.x - ex, s.z - ez) / leads.size(); float close = mid * .5f; if (leads.size() > 1) dist = Math.max(dist, mid * .85f);
        int eaten = 0, cells = 0; for (float u = -.9f; u < 1; u += .3f) for (float v = -.9f; v < 1; v += .3f) { cells++; float x = ex + (e.fx + e.rx * u * tan * b.aspect + e.ux * v * tan) * dist, y = ey + (e.fy + e.uy * v * tan) * dist, z = ez + (e.fz + e.rz * u * tan * b.aspect + e.uz * v * tan) * dist; for (Subject o : who) if ((o.role == Role.EXTRA || Math.hypot(o.x - ex, o.z - ez) < close) && blocks(e, o, x, y, z)) { eaten++; break; } }
        w.put("crowd", Math.clamp(1 - 4f * eaten / cells, .05f, 1));
        // the tighter the shot, the nearer to eye level: steep and close is a film of somebody's parting. Wide can look down all it likes
        double steep = Math.toDegrees(Math.atan2(ly - ey, Math.hypot(lx - ex, lz - ez))); w.put("level", near((float) steep, 0, switch (b.size) { case CLOSE -> 11; case MEDIUM -> 15; case FULL -> 26; case WIDE -> 45; }));
        if (after != null) {
            float[] c = centre(leads, b.size); double was = Math.atan2(after.ez - c[2], after.ex - c[0]), is = Math.atan2(ez - c[2], ex - c[0]), turn = Math.toDegrees(Math.abs(Math.atan2(Math.sin(is - was), Math.cos(is - was)))); float cut = turn < 30 && Math.abs(Math.hypot(ex - c[0], ez - c[2]) / Math.max(.1, Math.hypot(after.ex - c[0], after.ez - c[2])) - 1) < .35 ? .35f : 1;   // too close to the last one: reads as a glitch
            Subject a = leads.getFirst(); float ax = leads.size() > 1 ? leads.get(1).x - a.x : a.fx, az = leads.size() > 1 ? leads.get(1).z - a.z : a.fz; float s0 = ax * (after.ez - a.z) - az * (after.ex - a.x), s1 = ax * (ez - a.z) - az * (ex - a.x); if (s0 * s1 < 0 && b.angle != Angle.BACK) cut *= .4f; w.put("cut", cut);
        }
        double sum = 0, by = 0; for (var q : w.entrySet()) { float k = WEIGHT.get(q.getKey()); sum += k * Math.log(Math.max(.02, q.getValue())); by += k; }
        float score = (float) Math.exp(sum / by); for (String q : List.of("seen", "crowd", "lens", "level")) if (w.get(q) < .3f) score = Math.min(score, .5f);   // ruined is ruined, however nice the rest is
        // one thing badly wrong isn't made up for by seven that are fine
        for (var q : w.entrySet()) if (WEIGHT.get(q.getKey()) >= 1.3f) score = Math.min(score, .6f + .4f * q.getValue());
        // Hoodie: these three only ever take away. As ordinary wishes they'd have pushed every decent shot UP for passing them
        float between = 1, small = 1, faces = leads.size() < 2 ? 1 : 0; Subject one = leads.getFirst();
        for (Subject s : leads) {
            float ahead = project(e, s.x, s.y + s.height * .6f, s.z)[2]; if (leads.size() > 1) small = Math.min(small, Math.clamp((Math.max(s.height, s.radius) / (2 * Math.max(.05f, ahead) * tan) - .06f) / .16f, 0, 1));
            float dx = s.x - ex, dz = s.z - ez; faces = Math.max(faces, Math.clamp(.6f - (s.fx * dx + s.fz * dz) / Math.max(.01f, (float) Math.hypot(dx, dz)), 0, 1));
            if (s == one || Math.hypot(s.x - one.x, s.z - one.z) > 3) continue;   // close enough to have hold of each other, so the hands are the story
            float mx = (s.x + one.x) / 2, my = (s.y + s.height * .65f + one.y + one.height * .65f) / 2, mz = (s.z + one.z) / 2; int got = 0;
            for (float h : new float[]{-.25f, 0, .25f}) if (inside(project(e, mx, my + h, mz), 1) && world.clear(ex, ey, ez, mx, my + h, mz)) got++;
            for (Subject o : who) if (o != s && o != one && blocks(e, o, mx, my, mz)) got = 0; between = Math.min(between, got / 3f);
        }
        if (b.size == Size.WIDE) { small = Math.max(small, .8f); faces = 1; } if (b.angle == Angle.BACK || one.radius > one.height) faces = 1;   // flat out on the floor: seen() already deals with him
        // David: a head sliced off by the edge of the picture got 9.9. Anybody who fills a third of it is in it or he isn't
        float cropped = 1; for (Subject o : who) if (o.role != Role.LEAD) {
            float[] q = project(e, o.x, o.y + o.height * .6f, o.z); if (q[2] < .3f || o.height / (2 * q[2] * tan) < .33f) continue;
            float r = o.radius / (q[2] * tan * b.aspect), in = Math.clamp((1 - Math.abs(q[0]) + r) / Math.max(.01f, 2 * r), 0, 1); if (in > .05f && in < .95f) cropped = Math.min(cropped, Math.abs(in - .5f) * 2);
        }
        if (cropped < 1) { w.put("cropped", cropped); score *= .75f + .25f * cropped; }
        if (between < 1) w.put("between", between); if (small < 1) w.put("small", small); if (faces < 1) w.put("faces", faces); score *= (.6f + .4f * between) * (.6f + .4f * small) * (.75f + .25f * faces);
        if (seen < .55f) score = Math.min(score, .45f);   // half of him behind a door frame isn't a good shot with a small problem, it's the wrong shot
        for (Subject o : who) if (Math.hypot(o.x - ex, o.z - ez) < o.radius + .2f && ey > o.y - .1f && ey < o.y + o.height + .2f) { w.put("crowd", .02f); score = Math.min(score, .2f); break; }   // inside his helmet. nobody's in front of the lens because he's all the way round it
        // Keep a clipped lead below the film pass threshold even after temporal smoothing.
        if (b.size != Size.CLOSE && (margin < .25f || headroom < .025f/.14f ||
                b.size != Size.MEDIUM && footroom < .025f/.14f)) score = Math.min(score, .38f);
        return new Shot(ex, ey, ez, lx, ly, lz, b.fov, score, w);
    }
    /** How much of somebody you can see: head counts most. Other bodies block too. */
    private float seen(Eye e, Subject s, List<Subject> who, Size size) {
        float[][] at = {{.9f, 0, 2}, {.9f, .75f, 1}, {.9f, -.75f, 1}, {.7f, 0, 2}, {.7f, .8f, 1}, {.7f, -.8f, 1}, {.45f, 0, 1.5f}, {.08f, 0, 1}}; float got = 0, all = 0;
        for (int i = 0; i < at.length; i++) {
            if (size == Size.CLOSE && i > 2 || size == Size.MEDIUM && i > 6) break;
            float x = s.x + e.rx * at[i][1] * s.radius, y = s.y + s.height * at[i][0], z = s.z + e.rz * at[i][1] * s.radius; all += at[i][2];
            if (!inside(project(e, x, y, z), 1) || !world.clear(e.x, e.y, e.z, x, y, z)) continue;
            boolean hid = false; for (Subject o : who) if (o != s && blocks(e, o, x, y, z)) { hid = true; break; } if (!hid) got += at[i][2];
        }
        return got / all;
    }
    private static boolean blocks(Eye e, Subject o, float x, float y, float z) {
        float dx = x - e.x, dz = z - e.z, l = dx * dx + dz * dz; if (l < 1e-4f) return false; float t = ((o.x - e.x) * dx + (o.z - e.z) * dz) / l; if (t <= 0 || t >= 1) return false;
        float h = e.y + (y - e.y) * t; return Math.hypot(e.x + dx * t - o.x, e.z + dz * t - o.z) < o.radius && h > o.y && h < o.y + o.height;
    }
    /** Every frame while something moves: drifts after it, and only cuts when the shot's been poor for half a second (ruined: a quarter) and there's a clearly better one. */
    public Shot follow(List<Subject> who, Brief b, float dt) {
        if (now == null) return now = find(who, b, null); var leads = who.stream().filter(s -> s.role == Role.LEAD).toList(); if (leads.isEmpty()) return now;
        float[] c = centre(leads, b.size);
        // keep pace with them, then tidy up the framing: chasing where they are is always half a step behind
        if (at != null && dt > 0) { float mx = (c[0] - at[0]) / dt, my = (c[1] - at[1]) / dt, mz = (c[2] - at[2]) / dt; if (mx * mx + my * my + mz * mz < 144) { float m = 1 - (float) Math.exp(-dt * 8); vx += (mx - vx) * m; vy += (my - vy) * m; vz += (mz - vz) * m; } } at = c;
        float gx = vx * dt, gy = vy * dt, gz = vz * dt; float[] was = {now.lx + gx, now.ly + gy, now.lz + gz}; float hx = now.ex + gx, hy = now.ey + gy, hz = now.ez + gz; float k = 1 - (float) Math.exp(-dt * 3.5f); float tan = (float) Math.tan(Math.toRadians(b.fov / 2)), reach = 0; for (Subject s : leads) reach = Math.max(reach, (float) Math.hypot(s.x - c[0], s.z - c[2]) + s.radius);
        float want = Math.max(leads.getFirst().height / (2 * tan * b.size.tall), reach / (tan * b.aspect * .75f) + reach * .5f), dx = hx - c[0], dy = hy - c[1], dz = hz - c[2], d = Math.max(.1f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz)), g = Math.abs(d - want) < want * .12f ? d : want + Math.signum(d - want) * want * .12f;
        float ex = hx + (c[0] + dx / d * g - hx) * k, ey = hy + (c[1] + dy / d * g - hy) * k, ez = hz + (c[2] + dz / d * g - hz) * k; if (stuck(ex, ey, ez) || !world.clear(now.ex,now.ey,now.ez,ex,ey,ez)) { ex = now.ex; ey = now.ey; ez = now.ez; }
        float[] a = aim(ex, ey, ez, leads, b); double y0 = Math.atan2(was[2] - hz, was[0] - hx), y1 = Math.atan2(a[2] - ez, a[0] - ex), p0 = Math.atan2(was[1] - hy, Math.hypot(was[0] - hx, was[2] - hz)), p1 = Math.atan2(a[1] - ey, Math.hypot(a[0] - ex, a[2] - ez)); float turn = 1 - (float) Math.exp(-dt * 6);
        double yaw = y0 + Math.atan2(Math.sin(y1 - y0), Math.cos(y1 - y0)) * turn, pitch = p0 + (p1 - p0) * turn;
        Shot s = grade(ex, ey, ez, ex + (float) (Math.cos(yaw) * Math.cos(pitch)) * 4, ey + (float) Math.sin(pitch) * 4, ez + (float) (Math.sin(yaw) * Math.cos(pitch)) * 4, who, b, null);
        badFor = s.wishes.get("seen") < .5f || s.score < PASS ? badFor + dt * 2 : s.score < GOOD ? badFor + dt : 0; now = s;
        // backed into a corner and they walk right into the lens: get out the way now, not in half a second
        boolean bumped = false; for (Subject o : who) bumped |= Math.hypot(o.x - ex, o.z - ez) < o.radius + .6f && ey > o.y - .2f && ey < o.y + o.height + .2f;
        if ((badFor > .5 || bumped) && !hold) { badFor = 0; Shot n = find(who, b, s); if (n != null && (bumped || n.score > s.score + .15f)) now = n; }
        return now;
    }
}
