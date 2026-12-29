package astratto.cam;

import astratto.util.Json;
import java.util.*;

/**
 * AstrattoCam's Director mode, the part that's the same for every game: one film, on a timeline. Marks for the camera, cues
 * for the cast, undo for all of it, and a file you can keep. It asks nobody anything except where people are standing.
 *
 * <p>A {@link Key} is where the camera is at a moment, and how it gets there from the one before: a cut, an ease that stops
 * at every mark, or a smooth run straight through them. A key can ride along with somebody, or keep its eye on somebody.
 */
public final class Director {
    public enum Blend { CUT, EASE, SMOOTH }
    /**
     * @param x,y,z    where it stands. Riding with somebody, that's how far off them
     * @param lx,ly,lz what it looks at, the same way
     * @param soft     how soft everything behind the subject goes, 0 not at all
     * @param pace     how fast the world goes by, 1 is normal
     * @param ride     who it goes along with, or null
     * @param watch    who it keeps in the middle, or null
     */
    public record Key(double at, float x, float y, float z, float lx, float ly, float lz, float fov, float soft, float shake, float pace, Blend in, String ride, String watch) {
        public Key at(double t) { return new Key(t, x, y, z, lx, ly, lz, fov, soft, shake, pace, in, ride, watch); }
    }
    /** Somebody does something. What it's called and what comes with it is the game's business. */
    public record Cue(double at, double lasts, String who, String what, List<Object> with) {
        public Cue { with = List.copyOf(with); }
        public Cue at(double t) { return new Cue(t, lasts, who, what, with); }
    }
    public record View(float ex, float ey, float ez, float lx, float ly, float lz, float fov, float soft, float pace, float focus) { public float[] eyeLook() { return new float[]{ex, ey, ez, lx, ly, lz}; } }
    /** Where somebody's head is: x, y, z, or null when they're not in it. */
    public interface Where { float[] head(String who); }
    private record Film(List<Key> keys, List<Cue> cues) {}

    private Film now = new Film(List.of(), List.of()); private final ArrayDeque<Film> back = new ArrayDeque<>(), ahead = new ArrayDeque<>();
    public String name = "untitled";

    public List<Key> keys() { return now.keys; }
    public List<Cue> cues() { return now.cues; }
    /** To the end of the last thing that happens. */
    public double length() { double l = 0; for (Key k : now.keys) l = Math.max(l, k.at); for (Cue c : now.cues) l = Math.max(l, c.at + c.lasts); return l; }

    // ------------------------------------------------------------------ cutting
    private void change(List<Key> keys, List<Cue> cues) {
        var k = new ArrayList<>(keys); k.sort(Comparator.comparingDouble(Key::at)); var c = new ArrayList<>(cues); c.sort(Comparator.comparingDouble(Cue::at));
        back.push(now); if (back.size() > 200) back.removeLast(); ahead.clear(); now = new Film(List.copyOf(k), List.copyOf(c));
    }
    /** Two marks at the same moment make no sense, so the new one takes the old one's place. */
    public void add(Key k) { var l = new ArrayList<>(now.keys); l.removeIf(o -> Math.abs(o.at - k.at) < .02); l.add(k); change(l, now.cues); }
    public void add(Cue c) { var l = new ArrayList<>(now.cues); l.add(c); change(now.keys, l); }
    public void swap(Key was, Key is) { var l = new ArrayList<>(now.keys); if (!l.remove(was)) return; if (is != null) { l.removeIf(o -> Math.abs(o.at - is.at) < .02); l.add(is); } change(l, now.cues); }
    public void swap(Cue was, Cue is) { var l = new ArrayList<>(now.cues); if (!l.remove(was)) return; if (is != null) l.add(is); change(now.keys, l); }
    /** Somebody left the film: their cues go, and the camera lets go of them. */
    public void drop(String who, Where w) {
        var k = new ArrayList<Key>(); for (Key q : now.keys) k.add(who.equals(q.ride) || who.equals(q.watch) ? loose(q, w) : q);
        change(k, now.cues.stream().filter(c -> !who.equals(c.who)).toList());
    }
    private static Key loose(Key k, Where w) { float[] p = spot(k, w); return new Key(k.at, p[0], p[1], p[2], p[3], p[4], p[5], k.fov, k.soft, k.shake, k.pace, k.in, null, null); }
    public boolean undo() { if (back.isEmpty()) return false; ahead.push(now); now = back.pop(); return true; }
    public boolean redo() { if (ahead.isEmpty()) return false; back.push(now); now = ahead.pop(); return true; }
    public boolean canUndo() { return !back.isEmpty(); }
    public boolean canRedo() { return !ahead.isEmpty(); }

    // ------------------------------------------------------------------ what the camera sees
    private static float[] spot(Key k, Where w) {
        float[] r = k.ride == null || w == null ? null : w.head(k.ride), p = {k.x, k.y, k.z, k.lx, k.ly, k.lz}; if (r != null) for (int i = 0; i < 6; i++) p[i] += r[i % 3];
        float[] h = k.watch == null || w == null ? null : w.head(k.watch); if (h != null) System.arraycopy(h, 0, p, 3, 3); return p;
    }
    /** x, y, z, yaw, pitch, fov, soft, shake, pace and how far off it's looking. */
    private static float[] all(Key k, Where w) {
        float[] p = spot(k, w); float dx = p[3] - p[0], dy = p[4] - p[1], dz = p[5] - p[2], flat = (float) Math.hypot(dx, dz);
        return new float[]{p[0], p[1], p[2], flat < 1e-4f ? 0 : (float) Math.atan2(-dx, -dz), (float) Math.atan2(dy, flat), k.fov, k.soft, k.shake, k.pace, Math.max(.3f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz))};
    }
    /** The picture at that moment, or null without a single mark. */
    public View at(double t, Where w) {
        var k = now.keys; int n = k.size(); if (n == 0) return null; int i = 0; while (i + 1 < n && k.get(i + 1).at <= t + 1e-6) i++;
        float[] a = all(k.get(i), w), v = a; if (i + 1 < n && t > k.get(i).at && k.get(i + 1).in != Blend.CUT) {
            Key p = k.get(i), q = k.get(i + 1); float[] b = turned(all(q, w), a); double span = q.at - p.at; float u = (float) ((t - p.at) / span); v = new float[a.length]; boolean run = q.in == Blend.SMOOTH;
            float[] z = run && i > 0 && p.in == Blend.SMOOTH ? turned(all(k.get(i - 1), w), a) : null, y = run && i + 2 < n && k.get(i + 2).in == Blend.SMOOTH ? turned(all(k.get(i + 2), w), b) : null;
            float u2 = u * u, u3 = u2 * u;
            for (int j = 0; j < v.length; j++) {
                float d = b[j] - a[j], m0 = z == null ? 0 : (float) span * slope(a[j] - z[j], p.at - k.get(i - 1).at, d, span), m1 = y == null ? 0 : (float) span * slope(d, span, y[j] - b[j], k.get(i + 2).at - q.at);
                v[j] = (2 * u3 - 3 * u2 + 1) * a[j] + (u3 - 2 * u2 + u) * m0 + (3 * u2 - 2 * u3) * b[j] + (u3 - u2) * m1;
            }
        }
        float yaw = v[3], pitch = v[4]; if (v[7] > 0) { double s = v[7] * .012; yaw += (float) (s * (Math.sin(t * 5.1) + .6 * Math.sin(t * 11.3 + 1))); pitch += (float) (s * (Math.sin(t * 6.7 + 2) + .5 * Math.sin(t * 13.9))); }
        float c = (float) Math.cos(pitch), far = v[9]; return new View(v[0], v[1], v[2], v[0] - (float) Math.sin(yaw) * c * far, v[1] + (float) Math.sin(pitch) * far, v[2] - (float) Math.cos(yaw) * c * far, Math.clamp(v[5], 6, 100), Math.max(0, v[6]), Math.clamp(v[8], .05f, 4), far);
    }
    /** Fritsch and Carlson: as smooth as it gets without ever swinging out past a mark somebody put there on purpose. Per second. */
    private static float slope(float d0, double t0, float d1, double t1) { double a = d0 / t0, b = d1 / t1; if (a * b <= 0) return 0; double w0 = 2 * t1 + t0, w1 = t1 + 2 * t0; return (float) ((w0 + w1) / (w0 / a + w1 / b)); }
    private static float[] turned(float[] b, float[] a) { while (b[3] - a[3] > Math.PI) b[3] -= (float) (2 * Math.PI); while (b[3] - a[3] < -Math.PI) b[3] += (float) (2 * Math.PI); return b; }

    // ------------------------------------------------------------------ the file
    public Map<String, Object> save() {
        var m = new LinkedHashMap<String, Object>(); m.put("name", name); var ks = new ArrayList<Object>(); var cs = new ArrayList<Object>();
        for (Key k : now.keys) { var o = new LinkedHashMap<String, Object>(); o.put("at", k.at); o.put("eye", List.of(k.x, k.y, k.z)); o.put("look", List.of(k.lx, k.ly, k.lz)); o.put("fov", k.fov); o.put("soft", k.soft); o.put("shake", k.shake); o.put("pace", k.pace); o.put("in", k.in.name()); if (k.ride != null) o.put("ride", k.ride); if (k.watch != null) o.put("watch", k.watch); ks.add(o); }
        for (Cue c : now.cues) { var o = new LinkedHashMap<String, Object>(); o.put("at", c.at); o.put("lasts", c.lasts); if (c.who != null) o.put("who", c.who); o.put("what", c.what); o.put("with", new ArrayList<>(c.with)); cs.add(o); }
        m.put("keys", ks); m.put("cues", cs); return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        var ks = new ArrayList<Key>(); var cs = new ArrayList<Cue>();
        for (Object x : Json.list(m, "keys")) { var o = (Map<String, Object>) x; float[] e = three(o.get("eye")), l = three(o.get("look")); ks.add(new Key(Json.num(o, "at", 0), e[0], e[1], e[2], l[0], l[1], l[2], (float) Json.num(o, "fov", 36), (float) Json.num(o, "soft", 0), (float) Json.num(o, "shake", 0), (float) Json.num(o, "pace", 1), Blend.valueOf(Json.str(o, "in", "CUT")), (String) o.get("ride"), (String) o.get("watch"))); }
        for (Object x : Json.list(m, "cues")) { var o = (Map<String, Object>) x; cs.add(new Cue(Json.num(o, "at", 0), Json.num(o, "lasts", 0), (String) o.get("who"), Json.str(o, "what", "?"), Json.list(o, "with"))); }
        change(ks, cs); back.clear(); name = Json.str(m, "name", "untitled");
    }
    private static float[] three(Object o) { var l = (List<?>) o; return new float[]{((Number) l.get(0)).floatValue(), ((Number) l.get(1)).floatValue(), ((Number) l.get(2)).floatValue()}; }
}
