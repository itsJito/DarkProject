package astratto.cam;

import astratto.cam.AstrattoCam.*;
import java.util.*;

/**
 * AstrattoCam's other half. The plain one is for proof: it shows what happened, same lens every time, and cuts when it can't
 * see. This one's for scenes. You say who, how big, from where and how it should move; it picks the lens, finds the spot,
 * and checks the start, the middle and the end of the move before it takes it, because a push that ends in a lamp post isn't a push.
 * <p>It stays on the audience's side of the action all scene long, so whoever's walking right keeps walking right. The cut
 * rules, 180 and 30 degrees, come from AstrattoCam along with every other opinion. Hoodie: it still knows no game.
 */
public final class Cinematic {
    /** PUSH in, PULL out, TRACK alongside, RISE up from low, ARC round, HAND held: breathing, never shaking. */
    public enum Move { STILL, PUSH, PULL, TRACK, RISE, ARC, HAND }
    public record Direction(Size size, Angle angle, Move move, float seconds) {}
    /** What came of one shot: the worst and the average of what it looked like while it ran, 0 to 10. */
    public record Take(Direction asked, float worst, float mean, String why) {}

    private final AstrattoCam eye; private final float aspect; private float[] side, light;
    private Direction now; private Brief brief; private double began; private float[] anchor, off, aim, moving = new float[3]; private float reach, turn, climb, worst, sum, fov; private int seen; private String why = "";
    private Shot last; private final List<Take> takes = new ArrayList<>();

    public Cinematic(Sight world, float aspect) { eye = new AstrattoCam(world); this.aspect = aspect; }
    /** Which way the audience sits, from the action. Set it once for a scene. */
    public void audience(float x, float z) { side = new float[]{x, z}; }
    /** The way to the light, or null. */
    public void light(float[] to) { light = to; }
    public List<Take> takes() { return List.copyOf(takes); }
    public Shot shot() { return last; }
    /** That's a wrap: the last shot goes in the book too. */
    public void done() { wrap(); now = null; }

    /** Wide lens for the place, long one for a face, like anybody with four lenses in a case would. Degrees, top to bottom. */
    public static float lens(Size s) { return switch (s) { case WIDE -> 46; case FULL -> 36; case MEDIUM -> 27; case CLOSE -> 20; }; }

    /** Cuts to a new shot. False: there's nowhere to film that from, and it's still on the old one. */
    public boolean cut(List<Subject> who, Direction d, double at) {
        Brief b = new Brief(d.size, d.angle, lens(d.size), aspect, light, d.size == Size.WIDE ? 24 : 14); Shot s = eye.find(who, b, last, this::ours);
        if (s == null) s = eye.find(who, b, null, this::ours); if (s == null) return false;
        wrap(); now = d; brief = b; began = at; last = s; worst = 1; sum = 0; seen = 0; why = ""; fov = b.fov(); anchor = middle(who); off = new float[]{s.ex() - anchor[0], s.ey() - anchor[1], s.ez() - anchor[2]}; aim = new float[]{s.lx(), s.ly(), s.lz()}; moving = new float[3];
        // as big a move as the place has room for, both ends and the middle looked at
        float way = 1; reach = turn = climb = 0;
        for (int go = 0; go < 4; go++, way *= .55f) {
            reach = d.move == Move.PUSH ? .3f * way : d.move == Move.PULL ? -.34f * way : 0; turn = d.move == Move.ARC ? .42f * way : 0; climb = d.move == Move.RISE ? 1.1f * way : 0; float poor = 1;
            for (float u : new float[]{0, .25f, .5f, .75f, 1}) { float[] p = place(u, 0); Shot q = eye.through(p[0], p[1], p[2], aim[0], aim[1], aim[2], who, b); poor = Math.min(poor, q == null ? 0 : q.score()); }
            if (poor >= Math.min(AstrattoCam.PASS, s.score() * .85f)) break; if (go == 3) reach = turn = climb = 0;
        }
        return true;
    }
    private boolean ours(float x, float z, float cx, float cz) { return side == null || (x - cx) * side[0] + (z - cz) * side[1] > .45 * Math.hypot(x - cx, z - cz); }
    private void wrap() { if (now != null && seen > 0) takes.add(new Take(now, worst * 10, sum / seen * 10, why)); }
    private static float[] middle(List<Subject> who) { float x = 0, y = 0, z = 0; int n = 0; for (Subject s : who) if (s.role() == Role.LEAD) { x += s.x(); y += s.y(); z += s.z(); n++; } return n == 0 ? null : new float[]{x / n, y / n, z / n}; }
    /** Where it stands, u of the way through the move. Halfway's where it was picked for, so it's at its best in the middle. */
    private float[] place(float u, double t) {
        float k = u * u * u * (u * (u * 6 - 15) + 10) - .5f, far = 1 - reach * k, a = turn * k, c = (float) Math.cos(a), s = (float) Math.sin(a);
        float x = (off[0] * c - off[2] * s) * far, z = (off[0] * s + off[2] * c) * far, y = Math.max(.35f, off[1] * (1 - reach * k * .3f) + climb * k);
        if (now.move == Move.HAND) { float w = .018f * (float) Math.hypot(off[0], off[2]) / 3; x += w * (float) (Math.sin(t * 1.3) + .5 * Math.sin(t * 2.9 + 1)); y += w * .7f * (float) (Math.sin(t * 1.7 + 2) + .4 * Math.sin(t * 3.7)); z += w * (float) (Math.sin(t * 1.1 + 4) + .5 * Math.sin(t * 2.3)); }
        return new float[]{anchor[0] + x, anchor[1] + y, anchor[2] + z};
    }

    /** Where the camera is right now. Every frame. */
    public Shot frame(List<Subject> who, double at, float dt) {
        if (now == null) return last; float[] m = middle(who); if (m == null || dt <= 0) return last;
        // the body goes with them on a track; on the rest only the head turns, and it takes its time about it
        if (now.move == Move.TRACK) for (int i = 0; i < 3; i++) { float[] r = spring(anchor[i], moving[i], m[i], i == 1 ? .5f : .22f, dt); anchor[i] = r[0]; moving[i] = r[1]; }
        float u = Math.clamp((float) ((at - began) / Math.max(.1f, now.seconds)), 0, 1); float[] p = place(u, at); float[] w = AstrattoCam.look(p[0], p[1], p[2], who, brief);
        float d0 = dist(aim, p), d1 = dist(w, p), k = 1 - (float) Math.exp(-dt * (now.move == Move.TRACK ? 7 : 4.5f)); for (int i = 0; i < 3; i++) { float a = p[i] + (aim[i] - p[i]) / d0 * 4, b = p[i] + (w[i] - p[i]) / d1 * 4; aim[i] = a + (b - a) * k; }
        Shot s = eye.grade(p[0], p[1], p[2], aim[0], aim[1], aim[2], who, brief, null); if (s.score() < worst) { worst = s.score(); why = s.why(); } sum += s.score(); seen++; return last = s;
    }
    private static float dist(float[] a, float[] b) { return Math.max(.01f, (float) Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]))); }
    /** Gets there without overshooting and without a jerk at either end. */
    private static float[] spring(float x, float v, float to, float time, float dt) { float w = 2 / time, e = (float) Math.exp(-w * dt), d = x - to, q = (v + w * d) * dt; return new float[]{to + (d + q) * e, (v - w * q) * e}; }
}
