package astratto.fx;

import java.util.ArrayDeque;

/**
 * Brief lights: a muzzle flash, sparks off steel, a pane catching a strike. Each is a pulse - full on almost at once,
 * then gone in a few frames - and its colour cools as it dies (white-hot to orange), because that's what the eye
 * reads as a flash rather than a lamp switched on and off. The game adds pulses as things happen and asks each frame
 * for the ones still lit, nearest the camera first; the renderer turns them into point lights.
 *
 * Only the brightest one near the camera is worth a shadow: a shooter's silhouette thrown on the wall behind by their
 * own muzzle is the whole effect; a dozen shadowed flashes in a firefight cost a fortune and read as noise.
 */
public final class LightPulses {
    /** One pulse: where, how far it reaches, its hottest colour, when it fired, how long it lasts, how hard it peaks. */
    public record Pulse(float x, float y, float z, float radius, float r, float g, float b, double at, float life, float peak) {}

    /** A lit pulse right now: where, its reach and its colour at this moment (already scaled by brightness). */
    public interface Sink { void light(float x, float y, float z, float radius, float r, float g, float b, boolean shadow); }

    private final ArrayDeque<Pulse> live = new ArrayDeque<>();
    /** Pulses ever added (checks). */
    public long added;

    public void add(float x, float y, float z, float radius, float r, float g, float b, double now, float life, float peak) {
        live.addLast(new Pulse(x, y, z, radius, r, g, b, now, Math.max(0.01f, life), peak));
        added++;
        while (live.size() > 64) live.pollFirst();
    }

    /** How bright a pulse is k of the way through its life: up in the first tenth, down hard after. */
    static float envelope(float k) {
        if (k < 0 || k >= 1) return 0;
        if (k < 0.1f) return k / 0.1f;
        float d = (k - 0.1f) / 0.9f;
        return (1 - d) * (1 - d) * (1 - d * 0.5f);
    }

    /**
     * Every pulse still lit at now within reach of the camera, at most max of them, brightest first; the first (if
     * shadows) casts them. Dead ones are dropped as it goes.
     */
    public int lit(double now, float camX, float camZ, float reach, int max, boolean shadows, Sink out) {
        live.removeIf(p -> now - p.at() > p.life());
        if (live.isEmpty() || max <= 0) return 0;
        Pulse[] order = live.toArray(new Pulse[0]);
        float[] score = new float[order.length];
        for (int i = 0; i < order.length; i++) {
            Pulse p = order[i];
            float k = (float) ((now - p.at()) / p.life()), e = envelope(k), d = (float) Math.hypot(p.x() - camX, p.z() - camZ);
            score[i] = d > reach ? -1 : e * p.peak() * p.radius() / (1 + d * 0.15f);
        }
        int n = 0;
        boolean[] used = new boolean[order.length];
        while (n < max) {
            int best = -1;
            for (int i = 0; i < order.length; i++) if (!used[i] && score[i] > 0 && (best < 0 || score[i] > score[best])) best = i;
            if (best < 0) break;
            used[best] = true;
            Pulse p = order[best];
            float k = (float) ((now - p.at()) / p.life()), e = envelope(k) * p.peak();
            // the colour cools as it dies: the blue and then the green go first
            float cool = Math.min(1, k * 1.4f);
            out.light(p.x(), p.y(), p.z(), p.radius() * (0.75f + 0.25f * e / Math.max(1e-3f, p.peak())), p.r() * e, p.g() * e * (1 - 0.35f * cool), p.b() * e * (1 - 0.8f * cool), shadows && n == 0);
            n++;
        }
        return n;
    }

    public int size() { return live.size(); }
}
