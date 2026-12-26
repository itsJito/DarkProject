package rpg.render;

import java.util.List;
import rpg.actor.Blood;
import rpg.actor.Injuries;

/**
 * Adam: what a hole looks like, and what the blood out of it does to whatever it's running over.
 *
 * The clothes are 28 mm to a texel. At that size a bullet wound is one red square and a stain is a pile of them, and no
 * colour in the world saves that. So a face that's hurt gets cut six times finer (4.7 mm, about half a pistol round) and painted here:
 * holes go through the cloth and into him, cloth drinks and goes dark before it goes red, skin doesn't drink at all.
 */
final class Wounds {
    private Wounds() {}
    static final int FINE = 6;
    /** One face, FINE times the skin's resolution: colour, how far in from the surface (pixels, minus is proud of it), how wet (0..1). */
    record Fine(int w, int h, int[] px, float[] deep, float[] wet) {}

    // out of the vein, soaked right through, and yesterday's
    private static final int FRESH = 0xFF640B08, SOAKED = 0xFF360605, DRY = 0xFF2B100B;

    static Fine paint(Skin s, Skin.Part p, int f, int part, List<Blood.Mark> marks, List<Injuries.Cut> cuts, double now, boolean[] bare) {
        var stains = marks.stream().filter(m -> m.part() == part && m.face() == f).toList();
        var holes = cuts.stream().filter(c -> c.part() == part && c.face() == f).toList();
        if (stains.isEmpty() && holes.isEmpty()) return null;
        int[] r = s.face(p, f);
        int w = r[2] * FINE, h = r[3] * FINE;
        if (w <= 0 || h <= 0) return null;
        boolean over = p == Skin.Part.HAT || p == Skin.Part.JACKET || p.name().endsWith("SLEEVE") || p.name().endsWith("PANTS");
        var out = new Fine(w, h, new int[w * h], new float[w * h], new float[w * h]);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int from = (r[1] + y / FINE) * Skin.N + r[0] + x / FINE, c = s.px[from], at = y * w + x;
            if ((c >>> 24) == 0) continue;
            out.px[at] = c;
            float u = (x + .5f) / FINE, v = (y + .5f) / FINE;
            boolean skin = bare[from];
            for (var m : stains) if (m.kind() == Blood.SPLASH) splash(out, at, m, u, v, r[2], r[3], skin, now);
            stain(out, at, stains, u, v, r[2], r[3], skin, now, r, bare);
            for (var k : holes) hole(out, at, k, u, v, r[2], r[3], skin, over);
        }
        return out;
    }

    /** All of it at once: two holes side by side make one wet patch, not one stain pasted on another. */
    private static void stain(Fine o, int at, List<Blood.Mark> marks, float u, float v, int w, int h, boolean skin, double now, int[] r, boolean[] bare) {
        float dry = 1, through = 0, damp = 0, run = 0; int seed = 0;
        for (var m : marks) {
            if (m.kind() == Blood.SPLASH) continue;
            float cx = m.u() * w, cy = m.v() * h, dx = u - cx, dy = v - cy, rad = m.radius();
            float old = m.wet() ? .55f * (float) Math.min(1, Math.max(0, now - m.at()) / 60) : 1;
            float far = rad * 1.5f + m.run() + 3;
            if (Math.abs(dx) > rad * 1.6f + 2 || dy < -rad * 1.6f - 1 || dy > far) continue;
            seed = m.seed();
            // skin holds a smear round the hole and what the wet shirt next to it rubs off, nothing more
            float reach = skin ? Math.min(rad, 1.2f) * .7f : rad;
            // it hangs: longer below the hole than above it. The edge creeps along the yarn, so it's ragged and never a circle
            float down = dy > 0 ? dy / (1 + .07f * Math.min(8, m.run()) + .12f) : dy * 1.18f;
            float d = (float) Math.hypot(dx, down) / Math.max(.3f, reach) + (noise(u * .55f, v * .42f, seed) - .5f) * .62f + (noise(u * 1.9f, v * 1.2f, seed + 5) - .5f) * .3f;
            float soak = ease((1.02f - d) / .5f);
            if (skin && rad > 1.4f && !bare[(r[1] + Math.min(h - 1, (int) cy)) * Skin.N + r[0] + Math.min(w - 1, (int) cx)]) { float rub = (float) Math.hypot(dx, down) / rad + (noise(u * 1.3f, v * .35f, seed + 21) - .5f) * 1.3f; soak = Math.max(soak, .75f * ease((.72f - rub) / .2f)); }
            through = 1 - (1 - through) * (1 - soak);
            // what's only damp: the thin part of it gets ahead of the red
            if (!skin) damp = Math.max(damp, ease((1.42f - d) / .3f));
            if (m.run() > .3f && dy > 0) for (int k = 0; k < (m.cap() > 4.6f ? skin ? 2 : 3 : m.cap() > 3 ? 2 : 1); k++) {
                float h1 = hash(seed, k * 7 + 1), h2 = hash(seed, k * 7 + 2), len = (k == 0 ? 1 : .35f + .5f * h1) * m.run() + (skin ? .4f : rad * .8f);
                if (dy > len) continue;
                float loose = Math.min(1, dy / 2.5f), way = cx + (k == 0 ? 0 : (k == 1 ? 1 : -1) * (.75f + h2 * Math.min(rad, 3) * .45f) * Math.min(1, .25f + dy / 1.6f)) + (noise(k * 9.1f, dy * .22f, seed) - .5f) * .95f * loose + (noise(k * 5.3f, dy * .9f, seed + 3) - .5f) * .22f * loose;
                float thick = (.17f + .13f * h2 + (k == 0 ? .08f : 0)) * (skin ? 1 : 1.35f) * (.7f + .45f * noise(k * 3.7f, dy * .8f, seed + 9));
                if (len - dy < .7f) thick *= len - dy < .12f ? .7f : 1.3f;                         // the bead at the front of it
                float side = Math.abs(u - way) / thick;
                run = Math.max(run, ease((1.15f - side) / .45f));
                if (!skin) damp = Math.max(damp, .8f * ease((2.7f - side) / 1.2f));
            }
            if (soak > .02f || damp > .02f || run > .02f) dry = Math.min(dry, old);
        }
        float red = Math.max(through, run);
        if (red < .06f && damp < .1f) return;
        int c = o.px[at];
        // wet cloth goes dark first
        damp = Math.round(damp * 4) / 4f;
        if (!skin && damp > 0) { c = tint(c, 1 - .22f * damp, 1 - .52f * damp, 1 - .5f * damp); o.wet[at] = Math.max(o.wet[at], .3f * damp * (1 - dry)); }
        if (red >= .06f) {
            red = Math.max(.17f, Math.round(red * 6) / 6f);
            int blood = Skin.mix(Skin.mix(FRESH, SOAKED, skin ? .55f * run : .15f + .85f * Math.round(4 * Math.min(1, through * through * (.45f + .95f * noise(u * .8f, v * .45f, seed + 13)))) / 4f), DRY, dry * dry);
            // you never see red on a black coat, you see wet
            float dark = luma(c);
            if (!skin && dark < .16f) blood = Skin.shade(blood, .45f + 3.2f * dark);
            c = Skin.mix(c, blood, skin ? .5f + .44f * red : .35f + .6f * red);
            o.wet[at] = Math.max(o.wet[at], Math.round((skin ? .95f : .3f + .4f * red) * red * (1 - dry) * 8) / 8f);
        }
        o.px[at] = c;
    }

    /** Somebody else's, landed on them: drops, a few big and a lot of small, further apart the further out. No soaking, there isn't enough of it. */
    private static void splash(Fine o, int at, Blood.Mark m, float u, float v, int w, int h, boolean skin, double now) {
        float dx = u - m.u() * w, dy = v - m.v() * h, rad = m.radius() * 1.25f;
        if (dx * dx + dy * dy > (rad + 1) * (rad + 1)) return;
        int n = 5 + (int) (m.radius() * 5);
        for (int k = 0; k < n; k++) {
            float a = hash(m.seed(), k * 3) * 6.2832f, out = (float) Math.pow(hash(m.seed(), k * 3 + 1), .8) * rad, big = (.09f + .34f * (float) Math.pow(hash(m.seed(), k * 3 + 2), 3)) * (1.15f - .5f * out / rad);
            float x = dx - (float) Math.cos(a) * out, y = dy - (float) Math.sin(a) * out;
            if (Math.hypot(x, y * (y < 0 ? .75f : 1)) > big) continue;
            float dry = m.wet() ? .55f * (float) Math.min(1, Math.max(0, now - m.at()) / 60) : 1;
            o.px[at] = Skin.mix(o.px[at], Skin.mix(FRESH, DRY, dry), skin ? .9f : .82f);
            o.wet[at] = Math.max(o.wet[at], Math.round((skin ? .9f : .45f) * (1 - dry) * 8) / 8f);
            return;
        }
    }

    /** In is neat: a dark punched hole and a scraped rim. Out is a mess: torn open, edges folded outwards, meat in it. A blade leaves a gaping slit. */
    private static void hole(Fine o, int at, Injuries.Cut k, float u, float v, int w, int h, boolean skin, boolean over) {
        float dx = u - k.u() * w, dy = v - k.v() * h, size = k.radius();
        if (Math.abs(dx) > size * 2 + 1 || Math.abs(dy) > size * 2 + 1) return;
        float rough = hash((int) (u * FINE) * 7919 + k.seed(), (int) (v * FINE));
        if (k.kind() == Injuries.SLIT) {
            float a = k.seed() * 2.39996f, across = Math.abs(dx * (float) Math.cos(a) + dy * (float) Math.sin(a)), along = Math.abs(dy * (float) Math.cos(a) - dx * (float) Math.sin(a));
            float gape = .34f * (float) Math.sqrt(Math.max(0, 1 - along * along / (size * size))) * (.75f + .5f * noise(along * 1.4f, 3, k.seed()));
            if (gape <= .05f || across > gape + .2f) return;
            if (across > gape) { o.px[at] = Skin.mix(o.px[at], skin ? 0xFF5A1A14 : 0xFF1C0706, .75f); return; }
            if (over) { o.px[at] = 0; return; }
            float in = 1 - across / gape;
            o.deep[at] = in > .5f ? .4f : .15f;
            o.px[at] = in > .5f ? 0xFF1A0303 : 0xFF6A1C16; o.wet[at] = .875f;
            return;
        }
        float d = (float) Math.hypot(dx, dy);
        if (k.kind() == Injuries.ENTRY) {
            d += (rough - .5f) * .14f;
            if (d > size + .42f) return;
            if (over) { if (d < size + .12f) o.px[at] = 0; else if (d < size + .3f) o.px[at] = Skin.mix(o.px[at], 0xFF120605, .7f); return; }
            if (d < size) { o.px[at] = d < size * .7f ? 0xFF0C0202 : 0xFF240504; o.deep[at] = d < size * .7f ? .9f : .35f; o.wet[at] = .5f; }
            else if (d < size + .22f) { o.px[at] = Skin.mix(o.px[at], skin ? 0xFF4A120D : 0xFF160504, .82f); o.deep[at] = skin ? .06f : 0; o.wet[at] = .5f; }
            else o.px[at] = Skin.mix(o.px[at], skin ? 0xFF6A2A1E : 0xFF1E0A08, .4f);
            return;
        }
        // five or six tears running out from the middle, no two the same length
        float a = (float) Math.atan2(dy, dx), star = 1 + .32f * (float) Math.sin(a * 5 + k.seed()) + .22f * (float) Math.sin(a * 3 - k.seed() * 1.7f), edge = size * star * .8f + (rough - .5f) * .16f;
        if (d > edge + .38f) return;
        if (d > edge) {
            // cloth and skin pushed out by what came through
            if (over || !skin) { o.px[at] = Skin.mix(o.px[at], 0xFF1A0504, d < edge + .2f ? .85f : .5f); o.deep[at] = d < edge + .2f ? -.14f : -.06f; o.wet[at] = .5f; }
            else { o.px[at] = Skin.mix(o.px[at], 0xFF5C140F, d < edge + .2f ? .85f : .45f); o.deep[at] = d < edge + .2f ? -.16f : -.07f; o.wet[at] = .75f; }
            return;
        }
        if (over) { o.px[at] = 0; return; }
        float lump = noise(u * 2.1f, v * 2.1f, k.seed()), in = Math.min(1, (edge - d) / Math.max(.2f, size * .7f));
        o.deep[at] = Math.round((.12f + .65f * in * (.55f + .6f * lump)) * 12) / 12f;
        o.px[at] = in > .75f && lump < .6f ? 0xFF120202 : lump > .62f ? (rough > .9f ? 0xFFB08C62 : 0xFF97382C) : lump > .4f ? 0xFF6C1A15 : 0xFF3A0807;
        o.wet[at] = .875f;
    }

    private static int tint(int c, float r, float g, float b) { return 0xFF000000 | (int) ((c >> 16 & 255) * r) << 16 | (int) ((c >> 8 & 255) * g) << 8 | (int) ((c & 255) * b); }
    private static float luma(int c) { return ((c >> 16 & 255) * .3f + (c >> 8 & 255) * .59f + (c & 255) * .11f) / 255; }
    private static float ease(float x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }
    static float hash(int a, int b) { int h = a * 374761393 + b * 668265263; h = (h ^ h >>> 13) * 1274126177; return ((h ^ h >>> 16) & 0xFFFF) / 65535f; }
    static float noise(float x, float y, int seed) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y); float fx = ease(x - i), fy = ease(y - j); int s = seed * 31;
        float a = hash(i + s, j), b = hash(i + 1 + s, j), c = hash(i + s, j + 1), d = hash(i + 1 + s, j + 1);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }
}
