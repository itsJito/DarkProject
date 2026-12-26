package rpg.actor;

import java.util.ArrayList;
import java.util.List;

/**
 * Blood on a body (gamefixes: blood on the character is simulated): each mark is a splash on one face of one part of
 * the figure, at the place a blow actually landed or blood actually flew - a cut to the right forearm marks the right
 * forearm where it was struck, a bleeding wound runs down the face below it, a blow struck close spatters the striker's
 * hands and chest. Marks are wet when made and dry darker with time; water washes them all off. The figure's skin is
 * painted from them (see {@code Skin.paint}), so blood shows on clothes and armor exactly where it is.
 */
public final class Blood {
    /** The base parts a mark can lie on (the skin's base boxes; armor over them takes it too). */
    public static final int HEAD = 0, TORSO = 1, R_ARM = 2, L_ARM = 3, R_LEG = 4, L_LEG = 5;
    /** Faces, as the skin numbers them. */
    public static final int TOP = 0, BOTTOM = 1, RIGHT = 2, FRONT = 3, LEFT = 4, BACK = 5;

    /**
     * One splash: part, face, where on the face (0..1 across, 0..1 down), how big (texels), wet or dried, its own shape -
     * or a scorch (gamefixes: fire chars bodies where it burns them): soot and burnt cloth, glowing at its edge while wet
     * (still smouldering), ash-grey and black once it has cooled.
     */
    public record Mark(int part, int face, float u, float v, float radius, boolean wet, int seed, double at, boolean scorch, int kind, float cap, float run) {
        public Mark(int part, int face, float u, float v, float radius, boolean wet, int seed, double at, boolean scorch) { this(part, face, u, v, radius, wet, seed, at, scorch, SPLASH, radius, 0); }
        Mark grown(float r, float cap, float run, double at) { return new Mark(part, face, u, v, r, wet, seed, at, scorch, kind, cap, run); }
        Mark dried() { return new Mark(part, face, u, v, radius, false, seed, at, scorch, kind, cap, run); }
    }
    /** Adam: blood that landed on them, or blood that's coming out of them. Only the second kind soaks and runs. */
    public static final int SPLASH = 0, WOUND = 1, STAB = 2;

    public final List<Mark> marks = new ArrayList<>();
    /** Bumped on every change, so the figure is repainted only when the blood on it changed. */
    public int version;
    private int seeds = 1;
    public static final int MAX = 28;
    /** Scorches kept besides the blood (a burnt body is charred all over in time, in patches). */
    public static final int MAX_SCORCH = 24;

    public boolean any() { return !marks.isEmpty(); }

    private double ranAt = -99, fedAt = -99;
    /** Whose run already went over the hem of the top and on to the trousers. */
    private final java.util.Set<Integer> overHem = new java.util.HashSet<>();
    /** How long after it was last fed a stain goes on spreading (s), and how often it moves (s). */
    public static final double RUN_TIME = 22, RUN_STEP = 0.5;
    /** The widest one hole can soak, in texels: 18 cm. Under POURS it's a graze: it weeps, it doesn't run. */
    public static final float SOAKED = 6.5f, POURS = 2.2f;

    /**
     * Adam: one stain a hole, and it grows. It used to lay up to four more blots under every blot, which is how a bullet
     * wound ended up as a stack of red squares. The cloth drinks fast and then slower, up to what the hole has given it (cap);
     * anything over that runs down, and only down: lying on the floor he soaks, he doesn't dribble towards his own feet.
     */
    public boolean trickle(double now, boolean upright) {
        if (marks.isEmpty()) return false;
        // a knife's in and out and everybody's looking at the shirt: that one spreads while you watch, and it's painted twice as often
        boolean fresh = false; for (Mark m : marks) if (m.kind == STAB && now - m.at < STAB_FAST) fresh = true;
        double step = fresh ? RUN_STEP / 2 : RUN_STEP;
        if (now - ranAt < step) return false;
        ranAt = now; float share = (float) (step / RUN_STEP);
        boolean ran = false;
        for (int i = marks.size() - 1; i >= 0; i--) {
            Mark m = marks.get(i);
            if (m.kind == SPLASH || !m.wet || now - m.at > RUN_TIME) continue;
            float r = m.radius + (m.cap - m.radius) * (m.kind == STAB && now - m.at < STAB_FAST ? .164f : .075f * share), far = m.cap < POURS || !upright || m.face == TOP || m.face == BOTTOM ? m.run : (m.cap - 1.6f) * 3.2f;
            float run = m.run + Math.max(0, Math.min(.9f, (far - m.run) * .15f) * share);
            if (r - m.radius < .02f * share && run - m.run < .04f * share) continue;
            marks.set(i, m.grown(r, m.cap, run, m.at));
            ran = true;
            if (m.part == TORSO && m.v * 24 + run > 25 && overHem.add(m.seed)) {
                boolean right = m.face == FRONT ? m.u < .5f : m.face == BACK ? m.u >= .5f : m.face == RIGHT;
                float u = m.face == RIGHT || m.face == LEFT ? m.u : (m.u * 2) % 1;
                wound(right ? R_LEG : L_LEG, m.face, u, 0, 2.6f, now);
            }
        }
        if (ran) version++;
        return ran;
    }

    /** A hole that bleeds: how much of it there is to come (cap, texels). It starts as nothing and soaks out from there. */
    public void wound(int part, int face, float u, float v, float cap, double now) {
        if (cap < .3f) return;
        cap = Math.min(SOAKED, cap);
        marks.add(new Mark(part, face, clamp(u), clamp(v), cap * .3f, true, seeds++ * 0x2F6B, now, false, WOUND, cap, 0));
        trim();
        version++;
    }

    /** How long a stab wound soaks fast (s). */
    private static final double STAB_FAST = 4;
    /** A knife: a dot on the shirt, a hand's width two seconds later. */
    public void stab(int part, int face, float u, float v, float cap, double now) {
        cap = Math.min(SOAKED, cap); if (cap < POURS) { wound(part, face, u, v, cap, now); return; }
        marks.add(new Mark(part, face, clamp(u), clamp(v), .9f, true, seeds++ * 0x2F6B, now, false, STAB, cap, 0));
        trim();
        version++;
    }

    public void add(int part, int face, float u, float v, float radius, double now) {
        if (radius < 0.6f) return;
        marks.add(new Mark(part, face, clamp(u), clamp(v), Math.min(7f, radius), true, seeds++ * 0x2F6B, now, false));
        trim();
        version++;
    }

    /**
     * Fire on the body: a scorch where the flames are licking. A scorch already near the spot grows (up to the face's
     * size) rather than a new one being laid, so a long burn chars a body through, patch by patch, rather than piling up.
     */
    public void scorch(int part, int face, float u, float v, float grow, double now) {
        for (int i = marks.size() - 1; i >= 0; i--) {
            Mark m = marks.get(i);
            if (!m.scorch || m.part != part || m.face != face || Math.hypot(m.u - u, m.v - v) > 0.3f) continue;
            if (m.radius >= 9f && m.wet) return;
            marks.set(i, new Mark(part, face, m.u, m.v, Math.min(9f, m.radius + grow), true, m.seed, now, true));
            version++;
            return;
        }
        marks.add(new Mark(part, face, clamp(u), clamp(v), Math.max(1.2f, grow), true, seeds++ * 0x2F6B, now, true));
        trim();
        version++;
    }

    /** The oldest blood goes past its cap, the oldest scorch past its own. */
    private void trim() {
        int blood = 0, soot = 0;
        for (Mark m : marks) if (m.scorch) soot++; else blood++;
        for (int i = 0; i < marks.size() && (blood > MAX || soot > MAX_SCORCH); i++) {
            Mark m = marks.get(i);
            if (m.scorch ? soot > MAX_SCORCH : blood > MAX) { marks.remove(i--); if (m.scorch) soot--; else blood--; }
        }
    }


    /** The hole on that part is still going: more for the cloth to drink, and it's fresh again. Every drip calls this, so not every drip counts. */
    public void run(int part, double now) {
        if (now - fedAt < .4 && now >= fedAt) return;
        // the worst one there. It used to be the last one, so a scratch next to a hole in the chest got the chest's blood
        int worst = -1;
        for (int i = 0; i < marks.size(); i++) if (marks.get(i).kind != SPLASH && !marks.get(i).scorch && marks.get(i).part == part && (worst < 0 || marks.get(i).cap > marks.get(worst).cap)) worst = i;
        if (worst < 0) return;
        Mark m = marks.get(worst);
        fedAt = now;
        marks.set(worst, new Mark(m.part, m.face, m.u, m.v, m.radius, true, m.seed, m.kind == STAB && now - m.at < STAB_FAST ? m.at : now, false, m.kind == STAB && now - m.at < STAB_FAST ? STAB : WOUND, Math.min(SOAKED, m.cap + .045f), m.run));
    }

    /** Wet blood dries (darker) after a while, and old blood flakes away. */
    public void age(double now) {
        boolean changed = false;
        for (int i = marks.size() - 1; i >= 0; i--) {
            Mark m = marks.get(i);
            // (a scorch is burnt into the cloth and skin: it is not flaked away by time; it cools in seconds)
            if (!m.scorch && now - m.at > 900) { marks.remove(i); changed = true; }
            else if (m.wet && now - m.at > (m.scorch ? 4 : 90)) { marks.set(i, m.dried()); changed = true; }
            else if (m.wet && !m.scorch && now - m.at > 40 && now - m.at < 42.5) changed = true;      // half dry, and it shows
        }
        if (changed) version++;
    }

    /** Rain on an uncovered body rinses its oldest stain away, one at a time (a scorch is burnt in: it stays). */
    public void rinse() {
        for (int i = 0; i < marks.size(); i++) if (!marks.get(i).scorch) { marks.remove(i); version++; return; }
    }

    /** Water washes the blood off (a scorch is burnt in: it stays). */
    public void wash() { if (marks.removeIf(m -> !m.scorch)) version++; }
    /** Healed whole (a new life, a mending): every mark goes. */
    public void clear() { overHem.clear(); ranAt = fedAt = -99; if (!marks.isEmpty()) { marks.clear(); version++; } }
    public void restore(Mark m) {
        marks.add(m);
        seeds = Math.max(seeds,Math.abs(m.seed())/0x2F6B+1);
        trim();
        version++;
    }

    private static float clamp(float x) { return Math.max(0.04f, Math.min(0.96f, x)); }

    /** A copy for the painter (it runs on another thread). */
    public List<Mark> snapshot() { return List.copyOf(marks); }

    /**
     * Where a world point on a body lies on its figure: {part, face, u, v} - by height up the body, which side of the spine
     * it is on, and which way it faces from the part's middle (front, back or a side).
     */
    public static float[] locate(Actor a, float px, float py, float pz) { return locate(a, px, py, pz, 0, 0); }

    /** Where a round that went in here comes out, and how far it went to get there. dx, dz is one long. */
    public static float[] through(Actor a, float px, float py, float pz, float dx, float dz) {
        float l = (float) Math.hypot(dx, dz);
        return l < 1e-4f ? null : locate(a, px, py, pz, dx / l, dz / l);
    }

    private static float[] locate(Actor a, float px, float py, float pz, float dx, float dz) {
        Body b = a.plan();
        float rx = (float) Math.cos(a.yaw), rz = (float) -Math.sin(a.yaw), fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw);
        float side = ((px - a.x) * rx + (pz - a.z) * rz) / Body.PX, fwd = ((px - a.x) * fx + (pz - a.z) * fz) / Body.PX, up = (py - a.y) / Body.PX;
        int part;
        float cx, halfW, halfD, top, h;
        float shoulderX = b.shoulderX();
        if (up >= Body.LEGS + Body.TORSO) { part = HEAD; cx = 0; halfW = b.head[0] / 2f; halfD = b.head[2] / 2f; top = Body.HEIGHT_PX; h = b.head[1]; }
        else if (up < Body.LEGS) { part = side >= 0 ? R_LEG : L_LEG; cx = (side >= 0 ? 1 : -1) * b.hipX(); halfW = b.leg[0] * b.limb / 2f; halfD = b.leg[2] * b.limb / 2f; top = Body.LEGS; h = b.leg[1]; }
        else if (Math.abs(side) > b.torso[0] * b.girth / 2f) { part = side >= 0 ? R_ARM : L_ARM; cx = (side >= 0 ? 1 : -1) * shoulderX; halfW = b.arm[0] * b.limb / 2f; halfD = b.arm[2] * b.limb / 2f; top = Body.LEGS + Body.TORSO; h = b.arm[1]; }
        else { part = TORSO; cx = 0; halfW = b.torso[0] * b.girth / 2f; halfD = b.torso[2] * b.depth / 2f; top = Body.LEGS + Body.TORSO; h = b.torso[1]; }
        float s = side - cx;
        float v = (top - up) / h;
        if (dx != 0 || dz != 0) {
            // Adam: straight on through him and out the far side of whatever it went into. It used to be a fixed jump past him, and if he'd turned a bit that was his arm
            float ds = dx * rx + dz * rz, df = dx * fx + dz * fz;
            float a2 = Math.abs(ds) < 1e-4f ? 1e9f : ((ds > 0 ? halfW : -halfW) - s) / ds, b2 = Math.abs(df) < 1e-4f ? 1e9f : ((df > 0 ? halfD : -halfD) - fwd) / df, far = Math.max(0, Math.min(a2, b2));
            s = Math.max(-halfW, Math.min(halfW, s + ds * far)); fwd = Math.max(-halfD, Math.min(halfD, fwd + df * far));
            int out = b2 <= a2 ? df > 0 ? FRONT : BACK : ds > 0 ? RIGHT : LEFT;
            float w = out == FRONT ? (halfW - s) / (2 * halfW) : out == BACK ? (s + halfW) / (2 * halfW) : out == RIGHT ? (halfD + fwd) / (2 * halfD) : (halfD - fwd) / (2 * halfD);
            return new float[]{part, out, w, v, far * Body.PX};
        }
        int face;
        float u;
        if (Math.abs(fwd) / Math.max(0.5f, halfD) >= Math.abs(s) / Math.max(0.5f, halfW)) {
            face = fwd >= 0 ? FRONT : BACK;
            u = face == FRONT ? (halfW - s) / (2 * halfW) : (s + halfW) / (2 * halfW);
        } else {
            face = s >= 0 ? RIGHT : LEFT;
            u = face == RIGHT ? (halfD + fwd) / (2 * halfD) : (halfD - fwd) / (2 * halfD);
        }
        return new float[]{part, face, u, v};
    }
}
