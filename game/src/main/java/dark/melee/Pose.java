package dark.melee;

/**
 * The channels of a fighting pose (Technique keys, the controller's output, the rig's input) and the guard they start and
 * end at. Hands {out, up, back} from their own shoulder; feet {out, up, back} from the hip line, with how much the pose
 * owns each foot (0: the gait's step, 1: the pose's); the body's twist (radians, the lead shoulder forward), lean
 * (forward), crouch (figure px down) and roll (toward the lead side).
 */
public final class Pose {
    private Pose() {}
    public static final int LEAD_HAND = 0, REAR_HAND = 3, LEAD_FOOT = 6, REAR_FOOT = 9, TWIST = 12, LEAN = 13, CROUCH = 14, ROLL = 15,
            LEAD_FOOT_W = 16, REAR_FOOT_W = 17, N = 18;
    public static final int X = 0, Y = 1, Z = 2;

    /**
     * A fighting stance: side-on with the lead shoulder forward, chin down behind the lead fist, the rear fist by the jaw,
     * knees soft, the lead foot a half step ahead and the rear heel light.
     */
    public static final float[] GUARD = new float[N];
    static {
        set(GUARD, LEAD_HAND, -0.7f, 1.0f, -4.4f);
        set(GUARD, REAR_HAND, -1.2f, 1.7f, -2.6f);
        set(GUARD, LEAD_FOOT, 0.15f, 0, -2.3f);
        set(GUARD, REAR_FOOT, 0.55f, 0, 1.9f);
        GUARD[TWIST] = 0.38f; GUARD[LEAN] = 0.07f; GUARD[CROUCH] = 0.8f; GUARD[ROLL] = 0;
        GUARD[LEAD_FOOT_W] = 0.75f; GUARD[REAR_FOOT_W] = 0.75f;
    }
    static void set(float[] p, int at, float x, float y, float z) { p[at] = x; p[at + 1] = y; p[at + 2] = z; }

    /**
     * The pose at s (0..1) through a technique: a Catmull-Rom curve through its five keys, so the body moves through each
     * key without stopping at it (the guard ends are held still: the curve's end tangents are zero).
     */
    public static void eval(Technique t, float s, float[] out) {
        s = Math.max(0, Math.min(1, s));
        int i = 0;
        while (i < 3 && s > t.keyT[i + 1]) i++;
        float span = Math.max(1e-4f, t.keyT[i + 1] - t.keyT[i]);
        float u = (s - t.keyT[i]) / span;
        float[] p0 = t.keys[Math.max(0, i - 1)], p1 = t.keys[i], p2 = t.keys[i + 1], p3 = t.keys[Math.min(4, i + 2)];
        // the segment's tangents from its neighbours (scaled to the uneven key spacing); held at the two guard ends
        float tPrev = i == 0 ? 0 : t.keyT[i + 1] - t.keyT[i - 1], tNext = i == 3 ? 0 : t.keyT[i + 2] - t.keyT[i];
        float u2 = u * u, u3 = u2 * u;
        float h00 = 2 * u3 - 3 * u2 + 1, h10 = u3 - 2 * u2 + u, h01 = -2 * u3 + 3 * u2, h11 = u3 - u2;
        for (int c = 0; c < N; c++) {
            float m1 = tPrev == 0 ? 0 : (p2[c] - p0[c]) / tPrev * span;
            float m2 = tNext == 0 ? 0 : (p3[c] - p1[c]) / tNext * span;
            out[c] = h00 * p1[c] + h10 * m1 + h01 * p2[c] + h11 * m2;
        }
    }
    /** a + (b - a) * w for every channel. */
    public static void blend(float[] a, float[] b, float w, float[] out) { for (int c = 0; c < N; c++) out[c] = a[c] + (b[c] - a[c]) * w; }
}
