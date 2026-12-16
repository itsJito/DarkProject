package rpg.world;

import java.util.Random;
import static rpg.world.Blocks.*;

/**
 * The world's textures (0.2.0, gamefixes: a full art-style overhaul - every terrain, block, building, plant and prop
 * surface redrawn by hand in a vibrant hand-painted fantasy style, in place of 0.1.9's procedural noise under a
 * painterly filter). Each material is its own painting, authored here stroke by stroke on a 64 x 64 canvas that wraps
 * at its edges (so every texture tiles seamlessly): big readable shapes first - stones, boards, courses, shingles, leaf
 * clusters - each lit from the upper left as one light falls on the whole world, highlights going warm and shadows cool
 * and saturated rather than grey, crevices deep but coloured, then the painted detail on top (grain, blades, cracks,
 * moss, glints). Fine high-contrast noise is avoided on purpose: at a distance a wall must read as a calm surface, not
 * shimmer.
 */
final class Textures {
    private Textures() {}
    static final int T = TEX;
    /** The light's direction across a face (upper left), as a unit vector in texel space (y down). */
    private static final float LX = -0.6f, LY = -0.8f;

    /** A 64 x 64 wrapping canvas of linear-ish RGB (0..255) and alpha. */
    static final class Canvas {
        final float[] r = new float[T * T], g = new float[T * T], b = new float[T * T], a = new float[T * T];
        final Random rnd;
        private final float[][] lattice = new float[7][];
        private static final int[] PERIODS = {2, 4, 8, 16, 32, 64, 3};
        Canvas(long seed) {
            rnd = new Random(seed);
            for (int i = 0; i < lattice.length; i++) { int p = PERIODS[i]; lattice[i] = new float[p * p]; for (int k = 0; k < p * p; k++) lattice[i][k] = rnd.nextFloat(); }
            java.util.Arrays.fill(a, 255);
        }
        static int w(int v) { return Math.floorMod(v, T); }
        float rf() { return rnd.nextFloat(); }
        float rs() { return rnd.nextFloat() * 2 - 1; }

        /** Smooth wrapping value noise at a lattice period (0..1); oct indexes PERIODS. */
        float noise(int oct, float x, float y) {
            int p = PERIODS[oct];
            float fx = x * p / T, fy = y * p / T;
            int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy);
            float tx = fx - x0, ty = fy - y0;
            tx = tx * tx * (3 - 2 * tx); ty = ty * ty * (3 - 2 * ty);
            float[] l = lattice[oct];
            float a0 = l[Math.floorMod(y0, p) * p + Math.floorMod(x0, p)], b0 = l[Math.floorMod(y0, p) * p + Math.floorMod(x0 + 1, p)];
            float c0 = l[Math.floorMod(y0 + 1, p) * p + Math.floorMod(x0, p)], d0 = l[Math.floorMod(y0 + 1, p) * p + Math.floorMod(x0 + 1, p)];
            return (a0 + (b0 - a0) * tx) * (1 - ty) + (c0 + (d0 - c0) * tx) * ty;
        }
        /** Soft, broad variation (no fine grain). */
        float broad(float x, float y) { return noise(1, x, y) * 0.5f + noise(2, x, y) * 0.32f + noise(3, x, y) * 0.18f; }

        void fill(int rgb) { float[] c = rgb(rgb); for (int i = 0; i < T * T; i++) { r[i] = c[0]; g[i] = c[1]; b[i] = c[2]; } }
        void set(int i, float[] c, float k) { r[i] += (c[0] - r[i]) * k; g[i] += (c[1] - g[i]) * k; b[i] += (c[2] - b[i]) * k; }
        float[] at(int i) { return new float[]{r[i], g[i], b[i]}; }
        /** Lights or darkens a texel in place by k (-1..1): warm toward the light, cool and saturated toward shadow. */
        void light(int i, float k) { float[] c = shade(at(i), k); r[i] = c[0]; g[i] = c[1]; b[i] = c[2]; }

        /** Broad soft value shapes over the whole canvas (amount: how far the light swings). */
        void mottle(float amount, int seed) {
            for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) light(y * T + x, (broad(x + seed * 13, y + seed * 7) - 0.5f) * 2 * amount);
        }

        /** A soft elliptical brush dab, wrapping: colour laid by alpha, feathered by softness (0 hard .. 1 all feather). */
        void dab(float cx, float cy, float rx, float ry, float ang, float[] c, float alpha, float soft) {
            float co = (float) Math.cos(ang), si = (float) Math.sin(ang), ext = Math.max(rx, ry) + 1;
            for (int y = (int) Math.floor(cy - ext); y <= (int) Math.ceil(cy + ext); y++) for (int x = (int) Math.floor(cx - ext); x <= (int) Math.ceil(cx + ext); x++) {
                float dx = x + 0.5f - cx, dy = y + 0.5f - cy;
                float u = (dx * co + dy * si) / Math.max(0.3f, rx), v = (-dx * si + dy * co) / Math.max(0.3f, ry);
                float d = (float) Math.sqrt(u * u + v * v);
                if (d >= 1) continue;
                float k = soft <= 0 ? 1 : Math.min(1, (1 - d) / soft);
                set(w(y) * T + w(x), c, k * alpha);
            }
        }
        /** A dab that only lights or darkens (k -1..1) what is under it. */
        void tone(float cx, float cy, float rx, float ry, float ang, float k, float soft) {
            float co = (float) Math.cos(ang), si = (float) Math.sin(ang), ext = Math.max(rx, ry) + 1;
            for (int y = (int) Math.floor(cy - ext); y <= (int) Math.ceil(cy + ext); y++) for (int x = (int) Math.floor(cx - ext); x <= (int) Math.ceil(cx + ext); x++) {
                float dx = x + 0.5f - cx, dy = y + 0.5f - cy;
                float u = (dx * co + dy * si) / Math.max(0.3f, rx), v = (-dx * si + dy * co) / Math.max(0.3f, ry);
                float d = (float) Math.sqrt(u * u + v * v);
                if (d >= 1) continue;
                float f = soft <= 0 ? 1 : Math.min(1, (1 - d) / soft);
                light(w(y) * T + w(x), k * f);
            }
        }
        /** A brush stroke from one point to another, its width tapering from w0 to w1. */
        void stroke(float x0, float y0, float x1, float y1, float w0, float w1, float[] c, float alpha) {
            float len = (float) Math.hypot(x1 - x0, y1 - y0);
            int n = Math.max(2, (int) (len * 1.6f));
            for (int i = 0; i <= n; i++) { float t = i / (float) n; dab(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, w0 + (w1 - w0) * t, w0 + (w1 - w0) * t, 0, c, alpha, 0.6f); }
        }
        void toneStroke(float x0, float y0, float x1, float y1, float w0, float w1, float k) {
            float len = (float) Math.hypot(x1 - x0, y1 - y0);
            int n = Math.max(2, (int) (len * 1.2f));
            for (int i = 0; i <= n; i++) { float t = i / (float) n; tone(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, w0 + (w1 - w0) * t, w0 + (w1 - w0) * t, 0, k / 1.6f, 0.8f); }
        }
        /** A wavering line (a crack, a vein, a grain line): a random walk from a point along a heading. */
        void wander(float x, float y, float ang, int steps, float step, float wobble, float width, float[] c, float alpha) {
            for (int i = 0; i < steps; i++) {
                float nx = x + (float) Math.cos(ang) * step, ny = y + (float) Math.sin(ang) * step;
                stroke(x, y, nx, ny, width, width * 0.85f, c, alpha);
                x = nx; y = ny; ang += rs() * wobble;
            }
        }

        int[][] out() {
            int[][] o = new int[T * T][];
            for (int i = 0; i < T * T; i++) o[i] = new int[]{c(r[i]), c(g[i]), c(b[i]), c(a[i])};
            return o;
        }
    }

    static int c(float v) { return Math.max(0, Math.min(255, Math.round(v))); }
    static float[] rgb(int v) { return new float[]{v >> 16 & 255, v >> 8 & 255, v & 255}; }
    static float[] mix(float[] a, float[] b, float t) { return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t}; }
    /**
     * The painter's light: k > 0 toward a warm, brighter version of the colour (a sunlit edge goes gold); k < 0 toward a
     * cool, deeper and more saturated one (a shadow goes violet-blue, never grey).
     */
    static float[] shade(float[] c, float k) {
        if (k >= 0) {
            float[] hi = {Math.min(255, c[0] * 1.32f + 26), Math.min(255, c[1] * 1.28f + 18), Math.min(255, c[2] * 1.12f + 4)};
            return mix(c, hi, Math.min(1, k));
        }
        float[] lo = {c[0] * 0.46f + 4, c[1] * 0.47f + 6, c[2] * 0.56f + 18};
        return mix(c, lo, Math.min(1, -k));
    }
    static float[] jitter(Canvas cv, int rgb, float amount) {
        float[] c = rgb(rgb);
        float k = cv.rs() * amount, hue = cv.rs() * amount * 18;
        c = shade(c, k);
        return new float[]{Math.max(0, Math.min(255, c[0] + hue)), c[1], Math.max(0, Math.min(255, c[2] - hue))};
    }

    // ------------------------------------------------------------------ the shared painting procedures
    /**
     * Stones laid in a field (Voronoi cells, wrapping): each stone its own colour off the base, bevelled - lit along the
     * edges that face the light, shadowed along the others - with a soft dome across it, set in grout.
     */
    static void stones(Canvas cv, int n, int base, float vary, float bevel, int grout, float groutW, float round) {
        float[][] s = new float[n][];
        float[][] col = new float[n][];
        // sites spread out evenly-ish (a jittered grid) so stones are of a size
        int side = (int) Math.ceil(Math.sqrt(n));
        for (int i = 0; i < n; i++) {
            float gx = (i % side + 0.5f) * T / side, gy = (i / side + 0.5f) * T / side;
            s[i] = new float[]{gx + cv.rs() * T / side * 0.38f, gy + cv.rs() * T / side * 0.38f};
            col[i] = jitter(cv, base, vary);
        }
        float[] gr = rgb(grout);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float d1 = 1e9f, d2 = 1e9f; int best = 0; float bx = 0, by = 0;
            for (int i = 0; i < n; i++) {
                float dx = x + 0.5f - s[i][0], dy = y + 0.5f - s[i][1];
                dx -= Math.round(dx / T) * T; dy -= Math.round(dy / T) * T;
                float d = dx * dx + dy * dy;
                if (d < d1) { d2 = d1; d1 = d; best = i; bx = dx; by = dy; } else if (d < d2) d2 = d;
            }
            d1 = (float) Math.sqrt(d1); d2 = (float) Math.sqrt(d2);
            float edge = (d2 - d1) * 0.5f;                       // distance to the stone's border
            int i = y * T + x;
            // warp the border a little so stones are not polygons
            edge += (cv.noise(4, x, y) - 0.5f) * 1.6f;
            if (edge < groutW) { float[] g2 = shade(gr, (cv.noise(3, x, y) - 0.5f) * 0.5f); cv.r[i] = g2[0]; cv.g[i] = g2[1]; cv.b[i] = g2[2]; continue; }
            float[] c = col[best];
            float len = Math.max(0.01f, (float) Math.hypot(bx, by));
            float facing = (bx * LX + by * LY) / len;              // >0: this side of the stone faces the light
            float k = 0;
            if (edge < groutW + bevel) { float t = 1 - (edge - groutW) / bevel; k = facing * t * 0.85f - t * 0.15f; }
            // a dome across the stone: brighter toward its lit side
            k += facing * Math.min(1, len / 14f) * round;
            k += (cv.broad(x * 2, y * 2) - 0.5f) * 0.35f;
            float[] o = shade(c, k);
            cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
        }
    }

    /** Courses of bricks (rows x cols, every other row offset by half): rounded corners, bevelled, per-brick colour, in mortar. */
    static void bricks(Canvas cv, int rows, int cols, int base, float vary, int mortar, float mw, float bevel, float chips) {
        float bh = (float) T / rows, bw = (float) T / cols;
        float[][] col = new float[rows * cols][];
        for (int i = 0; i < col.length; i++) col[i] = jitter(cv, base, vary);
        float[] mo = rgb(mortar);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int row = (int) (y / bh);
            float off = (row & 1) == 1 ? bw / 2 : 0;
            float xx = Math.floorMod((int) Math.floor(x + off), T) + (x + off - (float) Math.floor(x + off));
            int ci = (int) (xx / bw);
            float lx = xx - ci * bw, ly = y - row * bh;
            float ex = Math.min(lx, bw - lx), ey = Math.min(ly, bh - ly);
            // rounded corners
            float corner = 1.4f;
            float e = Math.min(ex, ey);
            if (ex < corner && ey < corner) e = corner - (float) Math.hypot(corner - ex, corner - ey);
            e += (cv.noise(4, x, y) - 0.5f) * chips * 0.6f + (cv.noise(3, x, y) - 0.5f) * chips * 0.4f;
            int i = y * T + x;
            if (e < mw) { float[] m = shade(mo, (cv.noise(4, x, y) - 0.5f) * 0.35f); cv.r[i] = m[0]; cv.g[i] = m[1]; cv.b[i] = m[2]; continue; }
            float[] c = col[(row * cols + ci) % col.length];
            float k = 0;
            if (e < mw + bevel) {
                float t = 1 - (e - mw) / bevel;
                // which edge: top/left lit, bottom/right in shadow
                boolean lit = (ey < ex ? ly < bh / 2 : lx < bw / 2);
                k = (lit ? 0.7f : -0.75f) * t;
            }
            k += (cv.broad(x * 1.5f, y * 1.5f) - 0.5f) * 0.4f + (0.5f - ly / bh) * 0.16f;
            float[] o = shade(c, k);
            cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
        }
    }

    /** Boards side by side (horizontal: lying in rows), each its own tone, grain painted along it, gaps between. */
    static void boards(Canvas cv, int count, boolean horizontal, int base, float vary, float gap, boolean nails, float knots) {
        float bw = (float) T / count;
        float[][] col = new float[count][];
        for (int i = 0; i < count; i++) col[i] = jitter(cv, base, vary);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float across = horizontal ? y : x;
            int bi = (int) (across / bw);
            float la = across - bi * bw;
            int i = y * T + x;
            float[] c = col[bi];
            // the grain: long soft streaks along the board
            float gx = horizontal ? x * 0.35f : x * 3f, gy = horizontal ? y * 3f : y * 0.35f;
            float grain = cv.noise(5, gx + bi * 9, gy + bi * 17) * 0.6f + cv.noise(4, gx, gy) * 0.4f;
            float k = (grain - 0.5f) * 0.55f;
            if (la < 1.2f) k += 0.45f;                                // the lit edge
            else if (la > bw - gap - 1.2f && la <= bw - gap) k -= 0.5f; // its shadowed edge
            if (la > bw - gap) { k = -0.92f; }                        // the gap
            float[] o = shade(c, k);
            cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
        }
        // knots
        for (int bi = 0; bi < count; bi++) if (cv.rf() < knots) {
            float along = cv.rf() * T, across = bi * bw + bw * (0.3f + cv.rf() * 0.4f);
            float kx = horizontal ? along : across, ky = horizontal ? across : along;
            cv.tone(kx, ky, horizontal ? 3 : 1.8f, horizontal ? 1.8f : 3, 0, -0.55f, 0.5f);
            cv.tone(kx, ky, horizontal ? 1.4f : 0.8f, horizontal ? 0.8f : 1.4f, 0, -0.7f, 0.2f);
            cv.tone(kx - 1, ky - 1, 1.2f, 1.2f, 0, 0.3f, 0.8f);
        }
        if (nails) for (int bi = 0; bi < count; bi++) for (float along : new float[]{5, T / 2f + 5}) {
            float across = bi * bw + bw / 2 - gap / 2;
            float nx = horizontal ? along : across, ny = horizontal ? across : along;
            cv.dab(nx, ny, 1.3f, 1.3f, 0, rgb(0x2C2622), 1, 0.2f);
            cv.dab(nx - 0.4f, ny - 0.4f, 0.6f, 0.6f, 0, rgb(0x9A9488), 0.9f, 0.3f);
        }
    }

    /** Leaves in clusters: dark under-leaves first, each layer lighter, lit from above; where no leaf lies, nothing (cut out). */
    static void leaves(Canvas cv, int base, float lr, float lw, int count, float hole) {
        java.util.Arrays.fill(cv.a, 0);
        float[] b = rgb(base);
        // a backing of dense dark foliage where clusters sit, leaving gaps
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float cl = cv.noise(2, x, y) * 0.6f + cv.noise(3, x, y) * 0.4f;
            if (cl > hole) { cv.a[i] = 255; float[] o = shade(b, -0.55f + (cl - hole) * 0.6f); cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2]; }
        }
        for (int layer = 0; layer < 3; layer++) {
            float k = -0.35f + layer * 0.42f;
            for (int n = 0; n < count; n++) {
                float x = cv.rf() * T, y = cv.rf() * T;
                float cl = cv.noise(2, x, y) * 0.6f + cv.noise(3, x, y) * 0.4f;
                if (cl < hole - 0.06f + layer * 0.05f) continue;
                float ang = (float) (cv.rf() * Math.PI);
                // the top of a cluster catches the light: lighter leaves higher up in it
                float lift = (cv.noise(3, x, y - 4) - cv.noise(3, x, y + 4)) * 1.4f;
                float[] c = shade(jitter(cv, base, 0.12f), k + lift * 0.3f);
                leaf(cv, x, y, lr * (0.8f + cv.rf() * 0.4f), lw, ang, c);
            }
        }
    }
    /** One leaf: a pointed ellipse with a lit upper edge and a midrib. */
    static void leaf(Canvas cv, float x, float y, float len, float wid, float ang, float[] c) {
        float co = (float) Math.cos(ang), si = (float) Math.sin(ang), ext = len + 1;
        for (int yy = (int) Math.floor(y - ext); yy <= (int) Math.ceil(y + ext); yy++) for (int xx = (int) Math.floor(x - ext); xx <= (int) Math.ceil(x + ext); xx++) {
            float dx = xx + 0.5f - x, dy = yy + 0.5f - y;
            float u = (dx * co + dy * si) / len, v = (-dx * si + dy * co) / wid;
            // pointed at both ends: the width narrows with |u|
            float half = 1 - u * u;
            if (half <= 0 || Math.abs(v) > half) continue;
            int i = Canvas.w(yy) * T + Canvas.w(xx);
            // lit on the side toward the light, a pale midrib, darker at the rim and toward the tip (0.2.2: it reads as a leaf)
            float k = -v * 0.35f * Math.signum(co * LY - si * LX) + (Math.abs(v) < 0.14f * half ? 0.16f : 0)
                    - (Math.abs(v) > 0.78f * half ? 0.2f : 0) - Math.max(0, u) * 0.12f;
            float[] o = shade(c, k);
            cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2]; cv.a[i] = 255;
        }
    }

    /** Pebbles: small stones with a lit top and a shadow beneath. */
    static void pebbles(Canvas cv, int n, int base, float rmin, float rmax) {
        for (int k = 0; k < n; k++) {
            float x = cv.rf() * T, y = cv.rf() * T, rr = rmin + cv.rf() * (rmax - rmin);
            float[] c = jitter(cv, base, 0.25f);
            cv.tone(x + 0.6f, y + rr * 0.7f, rr * 1.15f, rr * 0.7f, 0, -0.6f, 0.6f);
            cv.dab(x, y, rr, rr * 0.8f, cv.rf(), c, 1, 0.25f);
            cv.tone(x - rr * 0.3f, y - rr * 0.35f, rr * 0.55f, rr * 0.4f, 0, 0.55f, 0.7f);
        }
    }

    /** Bark: deep vertical fissures between raised plates, lit on their left faces. */
    static void bark(Canvas cv, int base, int ridges, float depth, float plateLen) {
        cv.fill(base);
        cv.mottle(0.25f, 3);
        float sp = (float) T / ridges;
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float wob = (cv.noise(2, x * 0.3f, y) - 0.5f) * sp * 0.32f + (cv.noise(4, x, y * 0.5f) - 0.5f) * 1.2f;
            float xx = x + wob;
            float f = (xx / sp) - (float) Math.floor(xx / sp);
            // plates break up along the length
            float brk = cv.noise(3, x * 0.5f, y * (T / plateLen) / 8f);
            float k;
            if (f < 0.14f) k = -depth * (0.42f + brk * 0.36f);                                  // the fissure
            else if (f < 0.3f) k = 0.24f * (1 - (f - 0.14f) / 0.16f);   // the lit face rising out of it
            else if (f > 0.86f) k = -0.24f * (f - 0.86f) / 0.14f;       // the far face turning into shadow
            else k = (brk - 0.5f) * 0.35f;
            if (brk > 0.78f && f > 0.2f && f < 0.8f) k -= 0.5f;          // a cross-crack between plates
            cv.light(i, k);
        }
    }

    /** The end of a log: rings from the heart out, radial checks, the bark round the rim. */
    static void endGrain(Canvas cv, int wood, int barkCol, float ringSp) {
        cv.fill(wood);
        float[] bk = rgb(barkCol);
        float cx = T / 2f, cy = T / 2f;
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float dx = x + 0.5f - cx, dy = y + 0.5f - cy;
            float d = (float) Math.hypot(dx, dy) + (cv.noise(3, x, y) - 0.5f) * 3;
            if (d > 29) { float[] o = shade(bk, d > 31 ? -0.4f : 0.15f + (cv.noise(4, x, y) - 0.5f) * 0.5f); cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2]; continue; }
            float ring = (float) Math.sin(d / ringSp * Math.PI * 2);
            float k = ring > 0.7f ? -0.32f : ring < -0.4f ? 0.12f : 0;
            k += (0.5f - d / 29f) * 0.25f;                               // heartwood darker toward the rim? lighter at centre
            if (d > 26) k -= 0.25f;                                        // sapwood ring under the bark
            cv.light(i, k + (cv.broad(x, y) - 0.5f) * 0.2f);
        }
        for (int k = 0; k < 4; k++) {
            double a = cv.rf() * Math.PI * 2;
            float r0 = 4 + cv.rf() * 6, r1 = 18 + cv.rf() * 9;
            cv.toneStroke(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0, cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1, 0.9f, 0.4f, -0.8f);
        }
        cv.tone(cx, cy, 2.2f, 2.2f, 0, -0.5f, 0.5f);
    }

    /** Woven cloth: a fine over-under weave, a patterned border, a motif in the field. */
    static void carpet(Canvas cv, int field, int border, int motif) {
        cv.fill(field);
        float[] bd = rgb(border), mo = rgb(motif);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float bx = Math.min(x, T - 1 - x), by = Math.min(y, T - 1 - y), e = Math.min(bx, by);
            if (e < 6) { cv.set(i, bd, 1); if (e > 2 && e < 4) cv.set(i, mo, 0.85f); }
            // a diamond in the middle, and its echoes
            float dx = Math.abs(x + 0.5f - T / 2f), dy = Math.abs(y + 0.5f - T / 2f);
            float dia = dx + dy;
            if (e >= 6 && (Math.abs(dia - 16) < 1.6f || dia < 5)) cv.set(i, mo, 0.9f);
            if (e >= 6 && Math.abs(dia - 22) < 1.0f) cv.set(i, bd, 0.7f);
            // the weave
            float wv = ((x + y) & 1) == 0 ? 0.08f : -0.08f;
            cv.light(i, wv + (cv.broad(x, y) - 0.5f) * 0.25f);
        }
    }

    /** Polished metal plate: brushed streaks, bevelled edges, rivets at the corners. */
    static void plate(Canvas cv, int base, boolean rivets) {
        cv.fill(base);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float k = (cv.noise(5, x * 0.15f, y * 2) - 0.5f) * 0.25f + (0.5f - (x + y) / (2f * T)) * 0.45f;
            float e = Math.min(Math.min(x, y), Math.min(T - 1 - x, T - 1 - y));
            if (e < 3) k = (x < 3 || y < 3) && x + y < T ? 0.7f : -0.65f;
            // a broad sheen across the plate
            float sheen = 1 - Math.abs((x - y) / (float) T - 0.15f) * 4;
            if (sheen > 0) k += sheen * 0.35f;
            cv.light(i, k);
        }
        if (rivets) for (float[] p : new float[][]{{7, 7}, {T - 8, 7}, {7, T - 8}, {T - 8, T - 8}}) {
            cv.tone(p[0] + 0.8f, p[1] + 1, 2.4f, 2.4f, 0, -0.6f, 0.6f);
            cv.tone(p[0], p[1], 2, 2, 0, 0.2f, 0.3f);
            cv.tone(p[0] - 0.7f, p[1] - 0.7f, 0.9f, 0.9f, 0, 0.9f, 0.6f);
        }
    }

    /** Straw: crossing golden strands, each lit along its top. */
    static void straw(Canvas cv, int base, boolean vertical, int strands) {
        cv.fill(base);
        cv.mottle(0.3f, 5);
        float[] b = rgb(base);
        for (int k = 0; k < strands; k++) {
            float x = cv.rf() * T, y = cv.rf() * T, len = 8 + cv.rf() * 14;
            float ang = vertical ? (float) (Math.PI / 2 + cv.rs() * 0.25f) : (float) (cv.rf() * Math.PI);
            float[] c = shade(b, cv.rs() * 0.6f);
            float x1 = x + (float) Math.cos(ang) * len, y1 = y + (float) Math.sin(ang) * len;
            cv.toneStroke(x + 0.6f, y + 0.8f, x1 + 0.6f, y1 + 0.8f, 0.9f, 0.7f, -0.4f);
            cv.stroke(x, y, x1, y1, 0.75f, 0.55f, c, 0.95f);
            cv.stroke(x - 0.3f, y - 0.3f, x1 - 0.3f, y1 - 0.3f, 0.35f, 0.25f, shade(c, 0.5f), 0.7f);
        }
    }

    // ------------------------------------------------------------------ the materials, one painting each
    /** Paints one layer (not the charred twins, which Blocks burns over their wood). */
    static int[][] layer(int l) {
        Canvas cv = new Canvas(0x5EED + l * 7919L);
        switch (l) {
            case L_GRASS -> grass(cv);
            case L_GRASS_SIDE -> { dirt(cv, 0x7A5032, 10); grassLip(cv); }
            case L_DIRT -> dirt(cv, 0x7A5032, 14);
            case L_BARE -> { dirt(cv, 0x8E6741, 6); for (int k = 0; k < 6; k++) cv.wander(cv.rf() * T, cv.rf() * T, cv.rf() * 6.28f, 5, 2.2f, 0.7f, 0.45f, rgb(0x4A2E1C), 0.55f); }
            case L_SAND -> sand(cv, 0xE6CC8C, 0xC8A96A);
            case L_MUD -> mud(cv);
            case L_CLAY -> { cv.fill(0xB87E5C); cv.mottle(0.42f, 2); for (int k = 0; k < 18; k++) { float x = cv.rf() * T, y = cv.rf() * T; cv.toneStroke(x, y, x + 7 + cv.rf() * 7, y + cv.rs() * 2, 2.0f, 0.8f, cv.rf() < 0.6f ? 0.32f : -0.28f); } for (int k = 0; k < 5; k++) cv.wander(cv.rf() * T, cv.rf() * T, cv.rf() * 6.28f, 6, 2, 0.8f, 0.4f, rgb(0x6A4232), 0.6f); }
            case L_STONE -> { stones(cv, 7, 0x8E8C96, 0.18f, 3.4f, 0x544E5C, 1.0f, 0.4f); cracks(cv, 4, 0x5A5462); }
            case L_SPENT -> { stones(cv, 7, 0x6E6A70, 0.18f, 3, 0x2E2A32, 1.1f, 0.25f); pits(cv, 9); }
            case L_COPPER -> ore(cv, 0xD9783A, 0x4FB08E, 0.0f);
            case L_TIN -> ore(cv, 0xD6DCE2, 0x9AA6B4, 0.0f);
            case L_IRON -> ore(cv, 0xB8643C, 0x5A4A48, 0.0f);
            case L_COAL -> ore(cv, 0x1E1C24, 0x6A7896, 0.0f);
            // DarkProject: the fantasy ore rocks' layers repainted as DevCity's modern materials (Blocks.ASPHALT and the rest)
            case L_WROUGHT -> floorTile(cv);
            case L_MITHRIL -> concreteWall(cv);
            case L_COBALT -> { asphalt(cv); crosswalk(cv); }
            case L_DRAGONITE -> { asphalt(cv); roadLine(cv, true, 0xE8C24A); }
            case L_MOLTENITE -> sidewalk(cv);
            case L_GODSTONE -> asphalt(cv);
            case L_MALEVOLENT -> { asphalt(cv); roadLine(cv, false, 0xE8C24A); }
            // (0.3.2, gamefixes: the world's textures 1/10) a fired-clay red that is not one colour: burnt and pale bricks mixed
            // in, mortar a warm sandy grey set back in shadow, soot and damp creeping up from the foot of the wall
            case L_BRICK -> { brickWall(cv); }
            // (0.3.1, gamefixes: textures) fewer, larger setts with a soft bevel, bedded in a mid-grey mortar - the near-black grout
            // and bright tops read as a harsh checker from any distance
            case L_COBBLE -> cobbles(cv);
            case L_ROOF -> roofTiles(cv);
            case L_PLASTER -> plaster(cv);
            case L_BEAM -> { boards(cv, 1, false, 0x664226, 0.05f, 0, false, 1f); cv.mottle(0.2f, 4); grainLines(cv, false, 0x2E1C10, 12); grainLines(cv, false, 0x8A6038, 6); for (int y = 0; y < T; y++) { cv.light(y * T, 0.45f); cv.light(y * T + 1, 0.25f); cv.light(y * T + T - 1, -0.55f); cv.light(y * T + T - 2, -0.3f); } }
            case L_PLANKS -> { boards(cv, 4, true, 0xAC7642, 0.16f, 1.6f, true, 0.4f); grainLines(cv, true, 0x6E4426, 14); }
            case L_TABLE_SIDE -> { boards(cv, 2, true, 0x8E5C32, 0.1f, 1.4f, false, 0.3f); grainLines(cv, true, 0x5A3820, 10); }
            case L_TABLE_TOP -> tableTop(cv);
            case L_DOOR -> door(cv, false);
            case L_LOCKED -> door(cv, true);
            case L_BARK -> { bark(cv, 0x80583A, 6, 0.6f, 18); barkLight(cv, 0xA27A50); }
            case L_OAK_BARK -> { bark(cv, 0x7A5A3C, 5, 0.65f, 14); barkLight(cv, 0x9E7E58); moss(cv, 0x6A8A3A, 4, false); }
            case L_WILLOW_BARK -> bark(cv, 0x7C6E58, 8, 0.6f, 30);
            case L_SPRUCE_BARK -> bark(cv, 0x5C3424, 7, 0.7f, 10);
            case L_JUNGLE_BARK -> { bark(cv, 0x6C5A3A, 6, 0.65f, 20); moss(cv, 0x4E8A30, 12, false); }
            case L_BIRCH_BARK -> birch(cv);
            case L_RINGS -> endGrain(cv, 0xC8965A, 0x6E4A2C, 3.4f);
            case L_SPRUCE_TOP -> endGrain(cv, 0xC48A5C, 0x5C3424, 2.6f);
            case L_JUNGLE_TOP -> endGrain(cv, 0xC89A60, 0x6C5A3A, 3.8f);
            case L_BIRCH_TOP -> endGrain(cv, 0xE0C896, 0xE8E2D2, 3.0f);
            // (0.2.2, gamefixes: leaves did not look like leaves) fewer, bigger leaves - each one a shape you can read at
            // a few metres: a broad pointed leaf, an oak's wide blunt one, a willow's long blade
            // (0.4.1, gamefixes: leaves should read as a full, bushy crown) smaller leaves, more of them, the gaps between
            // the clusters closed down to flecks of light - the crown's faces are drawn under its leaf cards now
            case L_LEAVES -> leaves(cv, 0x487D42, 5.2f, 2.7f, 176, 0.24f);
            case L_OAK_LEAVES -> leaves(cv, 0x3C7E26, 4.4f, 2.4f, 210, 0.22f);
            case L_WILLOW_LEAVES -> leaves(cv, 0x78AE3A, 6.0f, 1.3f, 260, 0.27f);
            // (0.4.0) the conifers' needles: many short narrow blades, a cool deep green, gaps of sky between the sprays
            case L_PINE_LEAVES -> leaves(cv, 0x2C5A30, 3.6f, 0.9f, 380, 0.2f);
            // 0.4.2 (gamefixes: each territory's buildings their own) the jurisdictions' walling
            case L_RUBBLE -> { stones(cv, 9, 0x8C887E, 0.24f, 3.0f, 0xC9BDA4, 1.5f, 0.6f); cracks(cv, 3, 0x5C564E); moss(cv, 0x5E7E34, 5, true); grime(cv, 0.06f); }
            case L_DAUB -> daub(cv);
            case L_ASHLAR -> { bricks(cv, 3, 2, 0x989AA0, 0.1f, 0x55575E, 0.6f, 2.4f, 0.7f); speckle(cv, 0x2E3036, 0xD8D8DC, 260); grime(cv, 0.05f); }
            case L_TARRED -> { boards(cv, 5, true, 0x54463A, 0.16f, 1.4f, true, 0.15f); grainLines(cv, true, 0x76624E, 12); grainLines(cv, true, 0x2A221C, 10); grime(cv, 0.05f); }
            case L_ADOBE -> adobe(cv);
            case L_STUCCO -> stucco(cv);
            // (0.4.7, gamefixes: six new interior finishes, the territories' walls' insides)
            case L_LIMEWASH -> limewash(cv);
            case L_PAINTED -> paintedPlaster(cv);
            case L_LINENFOLD -> linenfold(cv);
            case L_CLAY_RENDER -> clayRender(cv);
            case L_TADELAKT -> tadelakt(cv);
            case L_FRESCO -> fresco(cv);
            case L_CEDAR -> cedar(cv);
            case L_STENCIL -> stencil(cv);
            case L_MARBLE_REVET -> marbleRevetment(cv);
            case L_HANGING -> hanging(cv);
            case L_WHITE_ASHLAR -> { bricks(cv, 3, 2, 0xE4DFD2, 0.06f, 0xA8A090, 0.5f, 2.2f, 0.5f); grime(cv, 0.04f); }
            // 0.4.4: the jail's bars, Rome's thin brick, a mosaic floor, Byzantium's banded wall
            case L_IRON_BARS -> ironBars(cv);
            case L_ROMAN_BRICK -> { bricks(cv, 8, 2, 0xB4623E, 0.16f, 0xD6C8A8, 1.3f, 1.4f, 0.6f); grime(cv, 0.05f); }
            case L_MOSAIC -> mosaic(cv);
            case L_BANDED -> banded(cv);
            // the hedge: small clipped leaves packed tight on a dark body, barely a gap in it, the light on its top edge
            case L_HEDGE -> leaves(cv, 0x2F7428, 2.8f, 1.5f, 420, 0.08f);
            case L_BERRY -> berries(cv);
            case L_HERB -> herb(cv);
            case L_FLAX -> flax(cv);
            case L_FENCE -> fence(cv);
            case L_WATER -> water(cv);
            case L_GLASS -> glass(cv, 0x9FBDC3, 0x536867, 64);
            case L_WHITE_GLASS -> glass(cv, 0xF0F0EC, 0xBCB8B0, 150);
            case L_BLUE_GLASS -> glass(cv, 0x60858F, 0x3E535A, 112);
            case L_LAMP -> lamp(cv);
            case L_FURNACE -> furnace(cv);
            case L_METAL -> { plate(cv, 0x5A5E66, false); for (int y = 0; y < 6; y++) for (int x = 0; x < T; x++) cv.light(y * T + x, 0.35f - y * 0.04f); }
            case L_RANGE -> range(cv);
            case L_SAW -> saw(cv);
            case L_TARGET -> target(cv);
            case L_CRATE -> crate(cv);
            case L_BOOKS -> books(cv);
            case L_RED -> banner(cv, 0xC03A30);
            case L_LAVA -> lava(cv);
            case L_YELLOW -> banner(cv, 0xE6B82E);
            case L_GREEN -> banner(cv, 0x3EA84A);
            case L_DEBUG -> debug(cv);
            case L_GRANITE -> granite(cv);
            case L_STONE_BRICKS -> { bricks(cv, 4, 2, 0xAC9E89, 0.08f, 0x756954, 0.6f, 1.4f, 0.4f); grime(cv, 0.05f); }
            case L_LIMESTONE -> { bricks(cv, 4, 2, 0xDCCDA8, 0.12f, 0x8C7C62, 0.7f, 2.6f, 0.9f); grime(cv, 0.08f); }
            case L_MARBLE -> marble(cv);
            case L_SANDSTONE_TOP -> sandstoneTop(cv, 0xDCC690);
            case L_SANDSTONE -> strata(cv, 0xD6BE88);
            case L_RED_SANDSTONE_TOP -> sandstoneTop(cv, 0xC8723E);
            case L_RED_SANDSTONE -> strata(cv, 0xC06A3A);
            case L_WHITE_CARPET -> carpet(cv, 0xE8E2D4, 0xB8A888, 0x7A9AB8);
            case L_BLACK_CARPET -> carpet(cv, 0x2C2A32, 0x6A3A2A, 0xB89048);
            case L_BROWN_CARPET -> carpet(cv, 0x7A4E30, 0x3E2A1C, 0xD0A050);
            case L_RED_CARPET -> carpet(cv, 0xA8302A, 0x5A1C1E, 0xE0B050);
            case L_IRON_BLOCK -> plate(cv, 0xBCC2CA, true);
            case L_GOLD_BLOCK -> { plate(cv, 0xE8B238, true); for (int k = 0; k < 6; k++) cv.tone(cv.rf() * T, cv.rf() * T, 3, 1.2f, 0.6f, 0.5f, 0.8f); }
            case L_COPPER_BLOCK -> { plate(cv, 0xC8723E, true); moss(cv, 0x4FA88A, 7, false); }
            case L_COAL_BLOCK -> { stones(cv, 18, 0x24222A, 0.25f, 2.6f, 0x0E0C10, 0.9f, 0.6f); glints(cv, 18, 0x8A9AC0); }
            case L_HAY_TOP -> { straw(cv, 0xD6AE48, false, 260); }
            case L_HAY_SIDE -> { straw(cv, 0xD2AA46, true, 240); for (float by : new float[]{16, 46}) for (int x = 0; x < T; x++) { cv.dab(x, by, 0.6f, 1.6f, 0, rgb(0x8A5E2A), 1, 0.3f); cv.light(Canvas.w((int) by - 1) * T + x, 0.3f); } }
            // 0.3.8: the library's new materials
            case L_PAPER_GREEN -> damask(cv, 0x2E5A3E, 0x4E8A5C, 0xC8A85A);
            case L_PAPER_RED -> damask(cv, 0x6E1E22, 0x9A3A36, 0xD0A860);
            case L_PAPER_BLUE -> damask(cv, 0x23365E, 0x3E5A8E, 0xD8C890);
            case L_WAINSCOT -> wainscot(cv);
            case L_PARQUET -> parquet(cv);
            case L_DARK_PLANKS -> { boards(cv, 4, true, 0x5A3820, 0.12f, 1.4f, false, 0.25f); grainLines(cv, true, 0x2E1C10, 14); grainLines(cv, true, 0x7A5432, 6); }
            case L_CHECKER -> checker(cv);
            case L_FLAGSTONE -> promenade(cv);
            case L_SLATE -> slate(cv);
            case L_TIMBER -> timber(cv);
            case L_MOSSY -> { bricks(cv, 4, 2, 0x84867A, 0.18f, 0x3A3C34, 0.8f, 3f, 1.2f); cracks(cv, 5, 0x44463C); moss(cv, 0x4E7A26, 22, false); moss(cv, 0x6E9A36, 10, true); }
            case L_TERRACOTTA -> terracotta(cv);
            case L_VELVET -> velvet(cv);
            case L_THATCH -> { straw(cv, 0xB89048, true, 300); for (int y = 0; y < T; y += 16) for (int x = 0; x < T; x++) cv.light(y * T + x, -0.35f); grime(cv, 0.06f); }
            case L_THATCH_TOP -> { straw(cv, 0xC09A50, false, 280); grime(cv, 0.05f); }
            case L_BASALT -> basalt(cv, false);
            case L_BASALT_TOP -> basalt(cv, true);
            case L_STAINED -> stained(cv);
            case L_GRAVEL -> gravel(cv);
            case L_ASH -> ash(cv);
            case L_HEATH -> heath(cv);
            case L_HEATH_SIDE -> { dirt(cv, 0x6A4630, 10); lip(cv, 0x5E5A34, 0x8A5A7A); }
            case L_PODZOL -> podzol(cv);
            case L_PODZOL_SIDE -> { dirt(cv, 0x5E3E26, 10); lip(cv, 0x4A3220, 0x7A4A22); }
            case L_DRY_GRASS -> dryGrass(cv);
            case L_DRY_GRASS_SIDE -> { dirt(cv, 0x7E5634, 10); lip(cv, 0x9A8C48, 0xC2B064); }
            case L_BRASS -> { plate(cv, 0xC8A050, false); for (int k = 0; k < 4; k++) cv.tone(cv.rf() * T, cv.rf() * T, 4, 1.5f, cv.rf() * 3, 0.4f, 0.9f); for (int y = 0; y < T; y += 21) for (int x = 0; x < T; x++) { cv.light(y * T + x, -0.4f); cv.light(Canvas.w(y + 1) * T + x, 0.35f); } }
            default -> { cv.fill(0xFF00FF); }
        }
        return cv.out();
    }

    // ---- 0.3.8: a fine house's finishes, and the builder's new materials
    /**
     * Damask wallpaper: a field with a printed pattern in a lighter tone of itself - a stylised flower in a pointed
     * medallion, set on a half-drop so the repeat tiles in both directions - picked out with a thin metallic line, and the
     * paper's own faint texture over it.
     */
    static void damask(Canvas cv, int field, int print, int gilt) {
        cv.fill(field);
        cv.mottle(0.06f, 3);
        float[] pr = rgb(print), gd = rgb(gilt);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            // two medallions per tile: one centred, one half a step over and down (the half-drop)
            float best = 9;
            for (float[] c : new float[][]{{16, 16}, {48, 48}, {48, -16}, {16, 80}, {-16, 48}, {80, 48}, {48, 16 + 64}, {16 - 64, 16}}) {
                float dx = (x + 0.5f - c[0]), dy = (y + 0.5f - c[1]);
                // a pointed oval (the medallion), with a four-petal flower inside
                float m = Math.abs(dx) / 11f + Math.abs(dy) / 15f;
                best = Math.min(best, m);
                float ang = (float) Math.atan2(dy, dx), rr = (float) Math.sqrt(dx * dx + dy * dy);
                float petal = 4.2f + 2.0f * (float) Math.cos(ang * 4);
                if (rr < petal) cv.set(i, pr, 0.5f);
                if (Math.abs(rr - petal) < 0.45f) cv.set(i, gd, 0.22f);
                if (rr < 1.2f) cv.set(i, gd, 0.35f);
            }
            if (Math.abs(best - 1) < 0.05f) cv.set(i, gd, 0.3f);
            else if (best < 1 && best > 0.84f) cv.set(i, pr, 0.35f);
            // the leaves between: small diamonds on the diagonal lattice
            float lx = Math.abs(((x + 32) % 32) - 16f), ly = Math.abs(((y) % 32) - 16f);
            if (lx + ly < 2.4f) cv.set(i, pr, 0.4f);
            cv.light(i, (cv.noise(5, x, y) - 0.5f) * 0.05f);
        }
    }

    /** Wood panelling: a rail top and bottom, two raised panels between stiles, the panels' bevels catching the light. */
    static void wainscot(Canvas cv) {
        cv.fill(0x6A4428);
        cv.mottle(0.1f, 5);
        grainLines(cv, false, 0x3A2414, 14);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            boolean rail = y < 6 || y >= T - 7, stile = x % 32 < 4;
            if (rail || stile) { cv.light(i, rail && (y == 0 || y == T - 7) ? 0.35f : rail && (y == 5 || y == T - 1) ? -0.4f : 0.05f); continue; }
            // inside a panel: its bevel (lit on the upper left, shadowed lower right), then the flat field raised
            int px = x % 32 - 4, py = y - 6, pw = 28, ph = T - 13;
            int edge = Math.min(Math.min(px, pw - 1 - px), Math.min(py, ph - 1 - py));
            if (edge < 3) cv.light(i, (px < pw - 1 - px && py < ph - 1 - py ? (px < py ? 0.3f : 0.22f) : -0.32f) * (1 - edge / 3f));
            else if (edge == 3) cv.light(i, -0.18f);
            else cv.light(i, 0.06f);
        }
        for (int k = 0; k < 3; k++) cv.tone(cv.rf() * T, cv.rf() * T, 10, 4, 0, 0.08f, 1);
    }

    /** Herringbone parquet: short oak blocks laid at right angles in zigzag rows, each its own tone, waxed. */
    static void parquet(Canvas cv) {
        cv.fill(0x9A6838);
        int n = 64;
        float[][] tones = new float[n][];
        for (int k = 0; k < n; k++) tones[k] = jitter(cv, 0xA87444, 0.16f);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            // a herringbone of blocks 16 x 4: which way this texel's block runs, and its index
            int u = Math.floorMod(x + y, 32), v = Math.floorMod(x - y, 64);
            boolean across = u < 16;
            int along = across ? Math.floorMod(x, 16) : Math.floorMod(y, 16);
            int row = across ? Math.floorMod(y + (x / 16) * 4, 64) / 4 : Math.floorMod(x + (y / 16) * 4, 64) / 4;
            int block = (row * 3 + (across ? 0 : 1) + v / 16) % n;
            cv.set(i, tones[block], 1);
            int seamA = Math.floorMod(x + y, 16), seamB = Math.floorMod(across ? y : x, 4);
            if (seamA == 0 || seamB == 0) cv.light(i, -0.38f);
            else if (seamA == 1 || seamB == 1) cv.light(i, 0.12f);
            cv.light(i, (cv.noise(5, x * (across ? 1 : 0.2f), y * (across ? 0.2f : 1)) - 0.5f) * 0.12f + (along % 7 == 3 ? -0.04f : 0));
        }
    }

    /** A chequered floor of black and white polished marble squares, veined, the joints fine and dark. */
    static void checker(Canvas cv) {
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            boolean white = ((x / 32) + (y / 32)) % 2 == 0;
            float[] base = rgb(white ? 0xE8E4DA : 0x24222A);
            cv.set(i, base, 1);
            float vein = cv.noise(4, x * 0.6f + y * 0.4f, y * 0.9f - x * 0.2f);
            if (Math.abs(vein - 0.5f) < 0.03f) cv.set(i, rgb(white ? 0x9A968E : 0x6A6876), 0.65f);
            cv.light(i, (cv.broad(x, y) - 0.5f) * 0.12f);
            if (x % 32 == 0 || y % 32 == 0) cv.set(i, rgb(0x46423E), 0.8f);
            if (x % 32 == 1 || y % 32 == 1) cv.light(i, 0.15f);
        }
    }

    /** Slate shingles: thin dark blue-grey slates in staggered courses, each a little ragged at its foot, a damp sheen. */
    static void slate(Canvas cv) {
        int rows = 6; float rh = (float) T / rows;
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            int row = (int) (y / rh);
            float off = row % 2 == 0 ? 0 : 6;
            int col = (int) Math.floor((x + off) / 12f);
            float[] c = jitter(cv, 0x4A5260, 0.12f);
            cv.set(i, mix(rgb(0x48505E), c, 0.5f), 1);
            float inRow = y - row * rh, foot = rh - inRow;
            float rag = 1.2f + 1.4f * cv.noise(5, x, row * 7);
            if (foot < rag) cv.light(i, -0.5f);
            else if (inRow < 1.5f) cv.light(i, 0.25f);
            if (Math.floorMod((int) (x + off), 12) == 0) cv.light(i, -0.45f);
            cv.light(i, (cv.noise(4, x + col * 13, y) - 0.5f) * 0.18f);
        }
        for (int k = 0; k < 4; k++) cv.dab(cv.rf() * T, cv.rf() * T, 2, 1, 0, rgb(0x6A7A5A), 0.3f, 0.9f);
    }

    /** Timber framing: cream plaster panels between dark oak posts, a rail across, and a brace on the diagonal. */
    static void timber(Canvas cv) {
        // (the frame itself is built of real beams round the panels; the panel is lime plaster, a shade warmer and with
        // a little weathering under the beam above it)
        plaster(cv);
        for (int y = 0; y < 6; y++) for (int x = 0; x < T; x++) cv.light(y * T + x, -0.12f + y * 0.02f);
        for (int k = 0; k < 6; k++) cv.tone(cv.rf() * T, T - 4 - cv.rf() * 8, 6, 2, 0, -0.06f, 1);
    }

    /** Terracotta: square fired-clay tiles, warm and uneven, the glaze worn off in the middle. */
    static void terracotta(Canvas cv) {
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            int tx = x / 16, ty = y / 16;
            float[] c = jitter(cv, 0xB0603A, 0.08f + ((tx * 7 + ty * 3) % 5) * 0.02f);
            cv.set(i, c, 1);
            int ex = x % 16, ey = y % 16;
            if (ex == 0 || ey == 0) cv.set(i, rgb(0x8A7A66), 0.9f);
            else if (ex == 1 || ey == 1) cv.light(i, 0.2f);
            else if (ex == 15 || ey == 15) cv.light(i, -0.25f);
            float worn = 1 - Math.min(1, (Math.abs(ex - 8f) + Math.abs(ey - 8f)) / 10f);
            cv.light(i, worn * 0.12f + (cv.noise(4, x, y) - 0.5f) * 0.2f);
        }
    }

    /** Velvet: a deep royal pile, its nap catching the light in soft drifts, a woven gold border. */
    static void velvet(Canvas cv) {
        carpet(cv, 0x2A2A6A, 0x6A1E2E, 0xD8B050);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) cv.light(y * T + x, (cv.noise(2, x * 1.3f, y) - 0.5f) * 0.35f);
    }

    /** Basalt: dark columnar stone - hexagon tops, long vertical prisms on the side. */
    static void basalt(Canvas cv, boolean top) {
        if (top) { stones(cv, 9, 0x3A3A42, 0.1f, 2.6f, 0x18181E, 1.2f, 0.05f); return; }
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            int col = x / 11;
            cv.set(i, jitter(cv, 0x3C3C46, 0.06f + (col % 3) * 0.02f), 1);
            if (x % 11 == 0) cv.light(i, -0.5f); else if (x % 11 == 1) cv.light(i, 0.25f);
            cv.light(i, (cv.noise(3, x * 0.3f, y) - 0.5f) * 0.2f);
            if (Math.floorMod(y + col * 17, 37) == 0) cv.light(i, -0.4f);
        }
    }

    /** Stained glass: coloured panes in lead cames - a rose of jewel colours round a gold heart, clear quarries outside. */
    static void stained(Canvas cv) {
        cv.fill(0x9AB8C8);
        int[] jewels = {0xB0283A, 0x2A4AB8, 0xE0B030, 0x2E8A4A, 0x7A3AA8};
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float dx = x + 0.5f - T / 2f, dy = y + 0.5f - T / 2f, r = (float) Math.sqrt(dx * dx + dy * dy);
            float ang = (float) ((Math.atan2(dy, dx) + Math.PI) / (2 * Math.PI));
            int sector = (int) (ang * 10) % 10;
            if (r < 6) cv.set(i, rgb(0xE8C040), 1);
            else if (r < 22) cv.set(i, rgb(jewels[(sector + (r < 14 ? 0 : 2)) % jewels.length]), 1);
            else cv.set(i, rgb(((x / 16 + y / 16) & 1) == 0 ? 0xA8C4D2 : 0x90ACBA), 1);
            boolean lead = Math.abs(r - 6) < 0.8f || Math.abs(r - 14) < 0.8f || Math.abs(r - 22) < 0.9f || r >= 6 && r < 22 && Math.abs(ang * 10 - Math.round(ang * 10)) * r * 0.63f < 0.6f
                    || r >= 22 && (Math.floorMod(x + y, 16) == 0 || Math.floorMod(x - y, 16) == 0) || x == 0 || y == 0;
            // (0.4.2, gamefixes: church glass was not see-through and let no light in) the leading is opaque; the panes
            // are coloured glass - the jewels deep and half-clear, the plain quarries round them clearer still - so the
            // window is seen through and the day comes through it tinted
            if (lead) { cv.set(i, rgb(0x2A2A30), 1); cv.a[i] = 255; }
            else { cv.light(i, (cv.noise(4, x, y) - 0.5f) * 0.25f); cv.a[i] = r < 22 ? 150 + cv.noise(3, x, y) * 30 : 105 + cv.noise(3, x, y) * 25; }
        }
    }

    /** Gravel: a loose bed of small rounded stones in greys and buffs, dust between them. */
    static void gravel(Canvas cv) {
        cv.fill(0x8A8070);
        cv.mottle(0.15f, 9);
        pebbles(cv, 420, 0x9A9284, 0.8f, 2.2f);
        pebbles(cv, 120, 0x6E6A62, 0.7f, 1.6f);
        pebbles(cv, 80, 0xB8A888, 0.7f, 1.5f);
    }

    // ---- terrain
    // (0.4.0, gamefixes: the large map) the wild ground of the permanent world, painted as the grass and earth are: broad
    // soft areas of light and shade, then the small things that make it read at a metre - and nothing that tiles into a
    // pattern across a slope

    /** Ash: a volcano's fall - fine grey dust drifted into soft ridges, black cinders through it, a few pale pumice crumbs. */
    static void ash(Canvas cv) {
        cv.fill(0x6A6662);
        cv.mottle(0.14f, 3);
        for (int k = 0; k < 6; k++) cv.dab(cv.rf() * T, cv.rf() * T, 14 + cv.rf() * 12, 9 + cv.rf() * 8, cv.rf() * 3, rgb(0x6E6A66), 0.32f, 1f);
        for (int k = 0; k < 5; k++) cv.dab(cv.rf() * T, cv.rf() * T, 12 + cv.rf() * 10, 8 + cv.rf() * 7, cv.rf() * 3, rgb(0x4A4746), 0.34f, 1f);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float wv = (float) Math.sin((x * 0.7f + y + (cv.noise(2, x, y) - 0.5f) * 14) * Math.PI * 2 / 21.333f);
            cv.light(y * T + x, wv * 0.07f);
        }
        pebbles(cv, 70, 0x26242A, 0.6f, 1.7f);
        pebbles(cv, 18, 0x9A948C, 0.5f, 1.0f);
        cv.mottle(0.05f, 7);
    }

    /** Heath: the moor's cover - low, wiry heather in olive and rust, purple bloom in loose drifts, dark gaps between the crowns. */
    static void heath(Canvas cv) {
        cv.fill(0x4E5630);
        cv.mottle(0.2f, 2);
        for (int k = 0; k < 5; k++) cv.dab(cv.rf() * T, cv.rf() * T, 14 + cv.rf() * 12, 10 + cv.rf() * 8, cv.rf() * 3, rgb(0x66603A), 0.32f, 1f);
        for (int k = 0; k < 4; k++) cv.dab(cv.rf() * T, cv.rf() * T, 12 + cv.rf() * 10, 9 + cv.rf() * 7, cv.rf() * 3, rgb(0x6A4A3A), 0.3f, 1f);
        // the crowns: small rounded clumps, shadowed under, lit on top
        for (int k = 0; k < 120; k++) {
            float x = cv.rf() * T, y = cv.rf() * T, r = 1.2f + cv.rf() * 1.8f;
            cv.tone(x + 0.3f, y + r * 0.6f, r * 1.1f, r * 0.6f, 0, -0.35f, 0.7f);
            cv.dab(x, y, r, r * 0.8f, cv.rf() * 3, shade(rgb(cv.rf() < 0.75f ? 0x5A6236 : 0x6E5A3A), (cv.rf() - 0.3f) * 0.35f), 0.85f, 0.6f);
        }
        // the bloom: purple in drifts, not every crown
        for (int k = 0; k < 5; k++) {
            float cx = cv.rf() * T, cy = cv.rf() * T;
            for (int t = 0; t < 22; t++) {
                float x = cx + cv.rs() * 7, y = cy + cv.rs() * 5;
                cv.dab(x, y, 0.7f, 0.7f, 0, shade(rgb(0x8A4E86), cv.rs() * 0.2f), 0.85f, 0.5f);
            }
        }
        cv.mottle(0.06f, 11);
    }

    /** Podzol: the Dead Wood's floor - dark needle-litter over grey-brown soil, the needles crossing every way, rusty patches. */
    static void podzol(Canvas cv) {
        cv.fill(0x45301E);
        cv.mottle(0.22f, 3);
        for (int k = 0; k < 5; k++) cv.dab(cv.rf() * T, cv.rf() * T, 12 + cv.rf() * 10, 8 + cv.rf() * 8, cv.rf() * 3, rgb(0x6A4424), 0.3f, 1f);
        for (int k = 0; k < 4; k++) cv.dab(cv.rf() * T, cv.rf() * T, 10 + cv.rf() * 9, 7 + cv.rf() * 6, cv.rf() * 3, rgb(0x3A3028), 0.3f, 1f);
        for (int k = 0; k < 420; k++) {
            float x = cv.rf() * T, y = cv.rf() * T, a = cv.rf() * 6.28f, len = 1.6f + cv.rf() * 2.4f;
            float[] c = shade(rgb(cv.rf() < 0.6f ? 0x7A5228 : 0x5A4430), (cv.rf() - 0.4f) * 0.4f);
            cv.stroke(x, y, x + (float) Math.cos(a) * len, y + (float) Math.sin(a) * len, 0.32f, 0.25f, c, 0.75f);
        }
        pebbles(cv, 10, 0x6E665E, 0.6f, 1.4f);
        cv.mottle(0.05f, 9);
    }

    /** Dry grass: sun-cured turf - straw and olive over a pale earth, the blades thinner and fewer than the meadow's. */
    static void dryGrass(Canvas cv) {
        // (olive turf going to straw: a grass first - it read as sand from a few metres - then dry)
        cv.fill(0x6E7A3C);
        cv.mottle(0.16f, 2);
        for (int k = 0; k < 5; k++) cv.dab(cv.rf() * T, cv.rf() * T, 16 + cv.rf() * 12, 12 + cv.rf() * 9, cv.rf() * 3, rgb(0x8E9048), 0.32f, 1f);
        for (int k = 0; k < 5; k++) cv.dab(cv.rf() * T, cv.rf() * T, 14 + cv.rf() * 12, 10 + cv.rf() * 9, cv.rf() * 3, rgb(0x56682E), 0.36f, 1f);
        for (int k = 0; k < 6; k++) cv.dab(cv.rf() * T, cv.rf() * T, 3 + cv.rf() * 4, 2 + cv.rf() * 3, cv.rf() * 3, rgb(0x7E6A44), 0.45f, 1f);
        int n = 22;
        for (int gy = 0; gy < n; gy++) for (int gx = 0; gx < n; gx++) {
            float x = (gx + cv.rf()) * T / n, y = (gy + cv.rf()) * T / n;
            float lean = cv.rs() * 1.4f, len = 1.8f + cv.rf() * 2.4f;
            cv.toneStroke(x, y + 0.5f, x + lean * 0.3f, y - len * 0.3f, 0.55f, 0.4f, -0.3f);
            float[] tip = shade(rgb(cv.rf() < 0.6f ? 0xB8B068 : 0x8EA050), (cv.rf() - 0.3f) * 0.35f);
            cv.stroke(x + lean * 0.3f, y - len * 0.3f, x + lean, y - len, 0.38f, 0.2f, tip, 0.7f);
        }
        cv.mottle(0.06f, 11);
    }

    /** A cover's lip over an earth face: like the grass's, in the cover's own colours (body, then its lit crown). */
    static void lip(Canvas cv, int body, int crown) {
        float[] gr = rgb(body);
        for (int x = 0; x < T; x++) {
            float depth = 8 + cv.noise(3, x, 0) * 5 + (float) Math.abs(Math.sin(x * 0.55 + cv.noise(4, x, 3) * 3)) * 3;
            for (int y = 0; y < T; y++) {
                int i = y * T + x;
                if (y < depth) {
                    float k = (y < 2 ? 0.4f : 0.08f) - y / depth * 0.45f + (cv.noise(5, x, y) - 0.5f) * 0.3f;
                    float[] o = shade(gr, k);
                    cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
                } else if (y < depth + 3) cv.light(i, -0.5f * (1 - (y - depth) / 3));
            }
        }
        for (int k = 0; k < 30; k++) { float x = cv.rf() * T, y = 2 + cv.rf() * 7; cv.stroke(x, y, x + cv.rs(), y - 2 - cv.rf() * 2, 0.5f, 0.25f, rgb(crown), 0.8f); }
    }

    static void grass(Canvas cv) {
        // (0.3.2, gamefixes: textures 1/10, at least 7/10 wanted) painted turf: a calm mid green with broad, soft areas of
        // warmer sunlit and cooler shaded green (large enough not to read as a pattern when the block repeats), over it an
        // even nap of short blades leaning every way - dark at their roots, lit at their tips - so the ground has a grain
        // and a depth without single bright pixels jumping out; a little clover, no flowers on every metre
        cv.fill(0x5A8E36);
        cv.mottle(0.16f, 2);
        for (int k = 0; k < 5; k++) cv.dab(cv.rf() * T, cv.rf() * T, 16 + cv.rf() * 14, 12 + cv.rf() * 10, cv.rf() * 3, rgb(0x70A03E), 0.34f, 1f);
        for (int k = 0; k < 5; k++) cv.dab(cv.rf() * T, cv.rf() * T, 14 + cv.rf() * 12, 10 + cv.rf() * 9, cv.rf() * 3, rgb(0x42752D), 0.36f, 1f);
        for (int k = 0; k < 3; k++) {
            float cx = cv.rf() * T, cy = cv.rf() * T;
            for (int t = 0; t < 4; t++) {
                float x = cx + cv.rs() * 3, y = cy + cv.rs() * 2.5f;
                for (int l = 0; l < 3; l++) { double a = l * 2.09 + cv.rf(); cv.dab(x + (float) Math.cos(a) * 0.8f, y + (float) Math.sin(a) * 0.8f, 0.8f, 0.8f, 0, shade(rgb(0x4E8A48), cv.rs() * 0.15f), 0.75f, 0.45f); }
            }
        }
        // the nap: short blades evenly over the whole metre on a jittered grid (no bare patches, no rows)
        int n = 22;
        for (int gy = 0; gy < n; gy++) for (int gx = 0; gx < n; gx++) {
            float x = (gx + cv.rf()) * T / n, y = (gy + cv.rf()) * T / n;
            float lean = cv.rs() * 1.2f, len = 1.6f + cv.rf() * 2.2f;
            cv.toneStroke(x, y + 0.5f, x + lean * 0.3f, y - len * 0.3f, 0.6f, 0.4f, -0.34f);
            float[] tip = shade(rgb(0x82B248), (cv.rf() - 0.3f) * 0.4f);
            cv.stroke(x + lean * 0.3f, y - len * 0.3f, x + lean, y - len, 0.42f, 0.2f, tip, 0.7f);
        }
        cv.mottle(0.06f, 11);
    }
    /** The grass hanging over the top of an earth face: a scalloped lip, lit along its crown, casting a soft shadow down. */
    static void grassLip(Canvas cv) {
        float[] gr = rgb(0x5C9E2C);
        for (int x = 0; x < T; x++) {
            float depth = 9 + cv.noise(3, x, 0) * 6 + (float) Math.abs(Math.sin(x * 0.55 + cv.noise(4, x, 3) * 3)) * 4;
            for (int y = 0; y < T; y++) {
                int i = y * T + x;
                if (y < depth) {
                    float k = (y < 2 ? 0.45f : 0.1f) - y / depth * 0.45f + (cv.noise(5, x, y) - 0.5f) * 0.3f;
                    float[] o = shade(gr, k);
                    cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
                } else if (y < depth + 3) cv.light(i, -0.55f * (1 - (y - depth) / 3));
            }
        }
        for (int k = 0; k < 40; k++) { float x = cv.rf() * T, y = 2 + cv.rf() * 8; cv.stroke(x, y, x + cv.rs(), y - 2 - cv.rf() * 2, 0.5f, 0.25f, rgb(0x96CC4A), 0.8f); }
    }
    static void dirt(Canvas cv, int base, int stones) {
        // (0.3.2) painted earth: broad soft areas of drier, paler soil and damper, darker soil; small clods lit on their top
        // and shadowed beneath; a few pebbles and roots - the grain of turned ground rather than a flat brown
        cv.fill(base);
        cv.mottle(0.28f, 2);
        for (int k = 0; k < 5; k++) cv.dab(cv.rf() * T, cv.rf() * T, 10 + cv.rf() * 10, 7 + cv.rf() * 7, cv.rf() * 3, shade(rgb(base), 0.28f), 0.3f, 1f);
        for (int k = 0; k < 5; k++) cv.dab(cv.rf() * T, cv.rf() * T, 9 + cv.rf() * 9, 6 + cv.rf() * 6, cv.rf() * 3, shade(rgb(base), -0.3f), 0.32f, 1f);
        for (int k = 0; k < 34; k++) {
            float x = cv.rf() * T, y = cv.rf() * T, r = 0.9f + cv.rf() * 1.6f;
            cv.tone(x + 0.4f, y + r * 0.7f, r * 1.1f, r * 0.6f, 0, -0.4f, 0.7f);
            cv.dab(x, y, r, r * 0.75f, cv.rf() * 3, shade(rgb(base), 0.12f + cv.rf() * 0.2f), 0.9f, 0.6f);
            cv.tone(x - r * 0.25f, y - r * 0.3f, r * 0.5f, r * 0.35f, 0, 0.3f, 0.8f);
        }
        pebbles(cv, stones / 2, 0x9C8468, 1.0f, 2.2f);
        for (int k = 0; k < 3; k++) cv.wander(cv.rf() * T, cv.rf() * T, cv.rf() * 6.28f, 5, 2.0f, 0.7f, 0.3f, rgb(0x3E2616), 0.45f);
    }
    static void sand(Canvas cv, int base, int ripple) {
        cv.fill(base);
        cv.mottle(0.22f, 4);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float wv = (float) Math.sin((y + (cv.noise(2, x, y) - 0.5f) * 10 + (cv.noise(1, x, y) - 0.5f) * 8) * Math.PI * 2 / 10.667f);
            cv.light(y * T + x, wv * (wv > 0 ? 0.16f : 0.11f));
        }
        pebbles(cv, 5, 0xB8A890, 0.6f, 1.2f);
    }
    static void mud(Canvas cv) {
        // (0.3.2) dark, wet earth: rich brown, glistening where it is wettest (a cool sky sheen on the tops of the ruts),
        // churned into soft ruts and clods
        cv.fill(0x5A3C26);
        cv.mottle(0.25f, 6);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float rut = (float) Math.sin((x + (cv.noise(2, x, y) - 0.5f) * 14) * Math.PI * 2 / 16.0);
            cv.light(y * T + x, rut * 0.12f);
        }
        for (int k = 0; k < 26; k++) {
            float x = cv.rf() * T, y = cv.rf() * T, r = 1.0f + cv.rf() * 1.8f;
            cv.tone(x + 0.4f, y + r * 0.6f, r, r * 0.6f, 0, -0.4f, 0.7f);
            cv.dab(x, y, r, r * 0.7f, cv.rf() * 3, shade(rgb(0x5A3C26), 0.15f + cv.rf() * 0.15f), 0.85f, 0.6f);
        }
        for (int k = 0; k < 4; k++) {
            float x = cv.rf() * T, y = cv.rf() * T, rx = 4 + cv.rf() * 5, ry = 2 + cv.rf() * 2;
            cv.dab(x, y, rx, ry, 0, rgb(0x3E2A1C), 0.5f, 0.7f);
            cv.dab(x - rx * 0.2f, y - ry * 0.3f, rx * 0.55f, ry * 0.35f, 0, rgb(0x8A92A0), 0.3f, 0.9f);
        }
        pebbles(cv, 3, 0x7A6A5A, 0.8f, 1.4f);
    }

    // ---- stone and masonry details
    static void cracks(Canvas cv, int n, int col) { for (int k = 0; k < n; k++) cv.wander(cv.rf() * T, cv.rf() * T, cv.rf() * 6.28f, 3 + (int) (cv.rf() * 3), 2.2f, 0.9f, 0.4f, rgb(col), 0.7f); }
    static void grime(Canvas cv, float amount) { for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) { float n = cv.noise(2, x, y); if (n < 0.35f) cv.light(y * T + x, -(0.35f - n) * amount * 6); } }
    static void pits(Canvas cv, int n) {
        for (int k = 0; k < n; k++) {
            float x = cv.rf() * T, y = cv.rf() * T, r = 1.5f + cv.rf() * 2;
            cv.dab(x, y, r, r * 0.8f, 0, rgb(0x1E1A20), 0.95f, 0.3f);
            cv.tone(x + r * 0.4f, y + r * 0.6f, r * 0.6f, r * 0.4f, 0, 0.35f, 0.7f);
            cv.dab(x, y + r + 1.5f, 0.8f, 2, 0, rgb(0x8A4A2A), 0.35f, 0.8f);   // a rust stain run down below
        }
    }
    /** Moss in the hollows: where the surface is low (or anywhere, for bark), soft green tufts. */
    static void moss(Canvas cv, int col, int clumps, boolean lowOnly) {
        float[] m = rgb(col);
        for (int k = 0; k < clumps; k++) {
            float x = cv.rf() * T, y = cv.rf() * T;
            if (lowOnly) {
                // look for a dark (grout) spot nearby
                int best = -1; float dark = 999;
                for (int t = 0; t < 12; t++) { int xx = Canvas.w((int) (x + cv.rs() * 4)), yy = Canvas.w((int) (y + cv.rs() * 4)); float l = cv.r[yy * T + xx] + cv.g[yy * T + xx]; if (l < dark) { dark = l; best = yy * T + xx; } }
                x = best % T; y = best / T;
            }
            for (int t = 0; t < 6; t++) cv.dab(x + cv.rs() * 2.5f, y + cv.rs() * 1.5f, 1 + cv.rf() * 1.4f, 0.8f + cv.rf(), 0, shade(m, cv.rs() * 0.4f), 0.85f, 0.5f);
            cv.dab(x - 0.6f, y - 0.8f, 0.9f, 0.6f, 0, shade(m, 0.5f), 0.7f, 0.6f);
        }
    }
    static void glints(Canvas cv, int n, int col) { for (int k = 0; k < n; k++) { float x = cv.rf() * T, y = cv.rf() * T; cv.dab(x, y, 0.9f, 0.5f, 0.7f, rgb(col), 0.9f, 0.5f); cv.dab(x, y, 0.35f, 0.35f, 0, rgb(0xF0F4FF), 1, 0.2f); } }
    /** Stone holding ore: clusters of nuggets that stand out of the rock, lit, with a coloured bloom round them. */
    static void ore(Canvas cv, int nugget, int accent, float unused) {
        stones(cv, 7, 0x84828C, 0.18f, 3.5f, 0x37323F, 1.1f, 0.3f);
        float[] n = rgb(nugget), ac = rgb(accent);
        for (int k = 0; k < 6; k++) {
            float cx = cv.rf() * T, cy = cv.rf() * T;
            cv.dab(cx, cy, 6, 5, 0, ac, 0.22f, 1);
            for (int j = 0; j < 4; j++) {
                float x = cx + cv.rs() * 4, y = cy + cv.rs() * 4, r = 1.3f + cv.rf() * 1.6f;
                cv.tone(x + 0.7f, y + r * 0.8f, r * 1.1f, r * 0.7f, 0, -0.65f, 0.5f);
                cv.dab(x, y, r, r * 0.85f, cv.rf() * 3, shade(n, cv.rs() * 0.25f), 1, 0.15f);
                cv.dab(x - r * 0.3f, y - r * 0.35f, r * 0.45f, r * 0.35f, 0, shade(n, 0.75f), 0.95f, 0.4f);
                if (cv.rf() < 0.5f) cv.dab(x + r * 0.4f, y + r * 0.2f, r * 0.4f, r * 0.3f, 0, ac, 0.8f, 0.5f);
            }
        }
    }
    static void shingles(Canvas cv, int base) {
        int rows = 8; float rh = (float) T / rows, sw = 8;
        float[][] col = new float[rows * 8][];
        for (int i = 0; i < col.length; i++) col[i] = jitter(cv, base, 0.2f);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int row = (int) (y / rh);
            float off = (row & 1) == 1 ? sw / 2 : 0;
            float xx = Math.floorMod((int) (x + off), T);
            int ci = (int) (xx / sw);
            float lx = xx - ci * sw, ly = y - row * rh;
            // a rounded tile bottom: the scallop
            float cx = (lx - sw / 2) / (sw / 2), bottom = rh - 0.6f - 3.6f * cx * cx;
            int i = y * T + x;
            float[] c = col[(row * 8 + ci) % col.length];
            float k = 0.4f - ly / rh * 0.7f - cx * 0.18f;     // each tile lit at its top and left, deep at its lip
            if (ly > bottom) k = -0.9f + (ly - bottom) * 0.12f; // the tile below shows in shadow under the lip
            else if (ly > bottom - 1.2f) k += 0.35f;            // the lip's rounded edge catching the light
            k += (cv.noise(4, x, y) - 0.5f) * 0.2f;
            float[] o = shade(c, k);
            cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
        }
    }
    /**
     * (0.3.2) Cobbles in the hand-painted manner: many rounded setts of a size, each its own warm or cool grey (a few
     * sandy, a few slate-blue), domed - a soft highlight toward the light, a shadowed underside - and bedded in dark earthen
     * joints with grit in them; a little worn moss low in a joint here and there, never bright.
     */
    static void cobbles(Canvas cv) {
        int n = 16;
        float[][] site = new float[n][];
        float[][] col = new float[n][];
        int side = (int) Math.ceil(Math.sqrt(n));
        int[] tones = {0x9C948A, 0x8C8A88, 0xA49A84, 0x84868E, 0x968C80, 0x7E7C80};
        for (int i = 0; i < n; i++) {
            float gx = (i % side + 0.5f) * T / side, gy = (i / side + 0.5f) * T / side;
            site[i] = new float[]{gx + cv.rs() * T / side * 0.32f, gy + cv.rs() * T / side * 0.32f};
            col[i] = jitter(cv, tones[(int) (cv.rf() * tones.length)], 0.1f);
        }
        float[] joint = rgb(0x463C33);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float d1 = 1e9f, d2 = 1e9f; int best = 0; float bx = 0, by = 0;
            for (int i = 0; i < n; i++) {
                float dx = x + 0.5f - site[i][0], dy = y + 0.5f - site[i][1];
                dx -= Math.round(dx / T) * T; dy -= Math.round(dy / T) * T;
                float d = dx * dx + dy * dy;
                if (d < d1) { d2 = d1; d1 = d; best = i; bx = dx; by = dy; } else if (d < d2) d2 = d;
            }
            float edge = ((float) Math.sqrt(d2) - (float) Math.sqrt(d1)) * 0.5f + (cv.noise(4, x, y) - 0.5f) * 1.2f;
            int i = y * T + x;
            float jw = 1.15f;
            if (edge < jw) {
                // the joint: earth with grit, darkest at its middle
                float[] j2 = shade(joint, -0.25f * (1 - edge / jw) + (cv.noise(5, x, y) - 0.5f) * 0.4f);
                cv.r[i] = j2[0]; cv.g[i] = j2[1]; cv.b[i] = j2[2];
                continue;
            }
            float len = Math.max(0.01f, (float) Math.hypot(bx, by));
            float facing = (bx * LX + by * LY) / len;
            // a rounded sett: lit across its dome toward the light, falling into shadow on the far side, a soft rim
            float dome = Math.min(1, len / 7.5f);
            float k = facing * dome * 0.5f - dome * dome * 0.12f;
            if (edge < jw + 2.2f) { float t = 1 - (edge - jw) / 2.2f; k += facing * t * 0.35f - t * 0.32f; }
            k += (cv.broad(x * 2, y * 2) - 0.5f) * 0.22f;
            float[] o = shade(col[best], k);
            cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
        }
        // wear: a pale scuff across the tops of a few, and a speck or two of moss in the joints
        for (int k = 0; k < 6; k++) { float x = cv.rf() * T, y = cv.rf() * T; cv.tone(x, y, 2.2f, 1.2f, cv.rf() * 3, 0.18f, 0.9f); }
        moss(cv, 0x5E7038, 3, true);
    }

    /** (0.3.2) A brick wall: courses of fired clay in several tones - most a soft red, some burnt dark, some pale - in sunk mortar, with soot at the foot. */
    static void brickWall(Canvas cv) {
        int rows = 8, cols = 4;
        float bh = (float) T / rows, bw = (float) T / cols;
        int[] tones = {0xA55D46, 0x924E3D, 0xAE6C51, 0x9A5040, 0xBC7958, 0x854636};
        float[][] col = new float[rows * cols][];
        for (int i = 0; i < col.length; i++) col[i] = jitter(cv, tones[(int) (cv.rf() * tones.length)], 0.08f);
        float[] mo = rgb(0xA79278);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int row = (int) (y / bh);
            float off = (row & 1) == 1 ? bw / 2 : 0;
            float xx = Math.floorMod((int) Math.floor(x + off), T) + (x + off - (float) Math.floor(x + off));
            int ci = (int) (xx / bw);
            float lx = xx - ci * bw, ly = y - row * bh;
            float ex = Math.min(lx, bw - lx), ey = Math.min(ly, bh - ly);
            float e = Math.min(ex, ey);
            if (ex < 1.6f && ey < 1.6f) e = 1.6f - (float) Math.hypot(1.6f - ex, 1.6f - ey);
            e += (cv.noise(4, x, y) - 0.5f) * 0.7f;
            int i = y * T + x;
            if (e < 0.75f) {
                // mortar, sunk behind the bricks: in shadow under each course, lit along the top of the one below
                boolean underBrick = ly < bh / 2;
                float[] m = shade(mo, (underBrick ? -0.3f : 0.05f) + (cv.noise(5, x, y) - 0.5f) * 0.35f);
                cv.r[i] = m[0]; cv.g[i] = m[1]; cv.b[i] = m[2];
                continue;
            }
            float[] c = col[(row * cols + ci) % col.length];
            float k = 0;
            if (e < 2.2f) { float t = 1 - (e - 0.75f) / 1.45f; boolean lit = ey < ex ? ly < bh / 2 : lx < bw / 2; k = (lit ? 0.23f : -0.31f) * t; }
            // the brick's own face: a gentle swell, pitting, a paler streak of the clay
            k += (cv.broad(x * 1.6f, y * 1.6f) - 0.5f) * 0.3f + (0.5f - ly / bh) * 0.12f;
            float[] o = shade(c, k);
            cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
        }
        for (int k = 0; k < 14; k++) { float x = cv.rf() * T, y = cv.rf() * T; cv.tone(x, y, 0.7f, 0.7f, 0, -0.35f, 0.5f); }
        // (the soot and damp at a wall's foot is the renderer's, by height in the world: painted here it banded every block)
        grime(cv, 0.06f);
    }

    /** (0.3.2) Roof tiles: rounded clay tiles in overlapping courses, a dusty terracotta, some weathered paler, lichen at the lips. */
    static void roofTiles(Canvas cv) {
        int rows = 8; float rh = (float) T / rows, sw = 8;
        int[] tones = {0xA8503A, 0xB45E40, 0x9C4836, 0xB86A4C, 0x92443A};
        float[][] col = new float[rows * 8][];
        for (int i = 0; i < col.length; i++) col[i] = jitter(cv, tones[(int) (cv.rf() * tones.length)], 0.07f);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int row = (int) (y / rh);
            float off = (row & 1) == 1 ? sw / 2 : 0;
            float xx = Math.floorMod((int) (x + off), T);
            int ci = (int) (xx / sw);
            float lx = xx - ci * sw, ly = y - row * rh;
            float cx = (lx - sw / 2) / (sw / 2), bottom = rh - 0.6f - 3.0f * cx * cx;
            int i = y * T + x;
            float[] c = col[(row * 8 + ci) % col.length];
            // the tile's curve: lit down its crown, falling away to its edges; deep shadow under the lip of the one above
            float k = 0.3f * (1 - Math.abs(cx)) - 0.25f * Math.abs(cx) - ly / rh * 0.3f;
            if (ly > bottom) k = -0.85f + (ly - bottom) * 0.1f;
            else if (ly > bottom - 1.0f) k += 0.3f;
            k += (cv.noise(4, x, y) - 0.5f) * 0.18f;
            float[] o = shade(c, k);
            cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
        }
        for (int k = 0; k < 5; k++) { float x = cv.rf() * T, y = cv.rf() * T; cv.dab(x, y, 1.6f, 0.9f, 0, rgb(0xB8B08A), 0.35f, 0.8f); }
    }

    /** (0.3.2) The light catching bark's raised plates: a paler, warm skin along the plate crowns, so a trunk reads as round and rough, not as dark noise. */
    static void barkLight(Canvas cv, int pale) {
        float[] pc = rgb(pale);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float lum = (cv.r[i] + cv.g[i] + cv.b[i]) / 3;
            if (lum > 92) cv.set(i, pc, Math.min(0.45f, (lum - 92) / 60f));
        }
        cv.mottle(0.12f, 9);
    }

    static void plaster(Canvas cv) {
        // (0.3.2) lime plaster: a warm cream, the trowel's broad soft swirls barely there, a hairline crack or two, a
        // little weathering darker toward the foot - it was a pale field of dark diagonal scratches
        cv.fill(0xE4D3B0);
        cv.mottle(0.12f, 7);
        for (int k = 0; k < 10; k++) {
            float x = cv.rf() * T, y = cv.rf() * T, r = 8 + cv.rf() * 8;
            cv.tone(x, y, r, r * 0.6f, cv.rf() * 3, cv.rf() < 0.5f ? 0.08f : -0.07f, 1f);
        }
        for (int k = 0; k < 2; k++) cv.wander(cv.rf() * T, cv.rf() * T, cv.rf() * 6.28f, 4, 1.8f, 0.9f, 0.22f, rgb(0xB8A482), 0.5f);
    }
    /**
     * (0.4.7) Limewash: coat on coat of lime brushed over the rubble - a cool chalky white, the stones' humps
     * showing through as soft swells, the brush's broad strokes, a grey bloom of damp toward the foot.
     */
    static void limewash(Canvas cv) {
        cv.fill(0xE8E4D8);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float n = cv.noise(2, x, y), m = cv.noise(3, x + 17, y + 5);
            cv.light(y * T + x, (n - 0.5f) * 0.16f + (m > 0.62f ? 0.05f : m < 0.3f ? -0.05f : 0));
        }
        for (int k = 0; k < 18; k++) { float x = cv.rf() * T, y = cv.rf() * T, a = cv.rs() * 0.5f, l = 10 + cv.rf() * 12; cv.toneStroke(x, y, x + (float) Math.cos(a) * l, y + (float) Math.sin(a) * l, 3.5f, 2.5f, cv.rf() < 0.5f ? 0.05f : -0.045f); }
        for (int y = T - 14; y < T; y++) for (int x = 0; x < T; x++) { float n = cv.noise(3, x, y); cv.set(y * T + x, rgb(0xB8B6A8), (y - (T - 14)) / 14f * 0.35f * n); }
        for (int k = 0; k < 2; k++) cv.wander(cv.rf() * T, cv.rf() * T, cv.rf() * 6.28f, 5, 2f, 0.9f, 0.22f, rgb(0xA8A496), 0.45f);
    }
    /**
     * (0.4.7) Painted plaster: a deep red-ochre dado to waist height under a band of stencilled lozenges, the
     * wall above a warm cream - the way a manor village's hall is painted.
     */
    static void paintedPlaster(Canvas cv) {
        plaster(cv);
        float[] dado = rgb(0x8E3A26), band = rgb(0x2E3A5A), gold = rgb(0xC8A048);
        for (int y = 30; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float[] c = shade(dado, (cv.noise(3, x, y) - 0.5f) * 0.18f + (y >= T - 3 ? -0.25f : 0));
            cv.set(i, c, 0.88f);
        }
        for (int y = 24; y < 31; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x, cx = Math.floorMod(x, 8) - 4, cy = y - 27;
            boolean loz = Math.abs(cx) + Math.abs(cy) <= 2;
            cv.set(i, y == 24 || y == 30 ? band : loz ? gold : band, loz ? 0.85f : 0.8f);
        }
        grime(cv, 0.04f);
    }
    /**
     * (0.4.7) Linenfold: oak panels framed by rails and stiles, each panel carved as folded cloth hanging in long
     * upright pleats, lit on their crests and shadowed in their folds.
     */
    static void linenfold(Canvas cv) {
        cv.fill(0x7A4E2C);
        cv.mottle(0.1f, 19);
        grainLines(cv, false, 0x4A2C16, 12);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            boolean rail = y < 5 || y >= T - 5, stile = x % 32 < 4;
            if (rail || stile) { cv.light(i, rail && (y == 0 || y == T - 5) ? 0.32f : rail && (y == 4 || y == T - 1) ? -0.38f : x % 32 == 0 ? 0.25f : x % 32 == 3 ? -0.3f : 0.04f); continue; }
            int px = x % 32 - 4, py = y - 5, ph = T - 10;
            // the folds: four pleats across the panel, a ripple in profile, the ends curled over top and foot
            float f = (float) Math.sin(px / 28f * Math.PI * 4);
            float end = py < 5 ? (5 - py) / 5f : py > ph - 6 ? (py - (ph - 6)) / 6f : 0;
            cv.light(i, f * 0.24f * (1 - end) + (end > 0 ? (float) Math.sin(px / 28f * Math.PI * 8) * 0.12f - end * 0.12f : 0) + (px == 0 || px == 27 ? -0.25f : 0));
        }
    }
    /**
     * (0.4.7) Clay render: a hand-thrown coat of earth and straw over the boards, a warm buff, the palm's and
     * the float's marks across it, straw flecks bright in it.
     */
    static void clayRender(Canvas cv) {
        cv.fill(0xB08A60);
        cv.mottle(0.2f, 23);
        for (int k = 0; k < 16; k++) { float x = cv.rf() * T, y = cv.rf() * T, r = 5 + cv.rf() * 8; cv.tone(x, y, r, r * 0.55f, cv.rf() * 3, cv.rf() < 0.5f ? 0.1f : -0.1f, 1f); }
        for (int k = 0; k < 9; k++) { float x = cv.rf() * T, y = cv.rf() * T; cv.toneStroke(x, y, x + 6 + cv.rf() * 8, y + cv.rs() * 3, 2.4f, 1.2f, cv.rf() < 0.5f ? 0.08f : -0.07f); }
        for (int k = 0; k < 46; k++) { float x = cv.rf() * T, y = cv.rf() * T, a = cv.rs() * 3f; cv.stroke(x, y, x + (float) Math.cos(a) * 2.8f, y + (float) Math.sin(a) * 2.8f, 0.3f, 0.2f, rgb(0xE2C27A), 0.65f); }
        cracks(cv, 3, 0x6E4E30);
        grime(cv, 0.06f);
    }
    /**
     * (0.5.0, gamefixes: the zellige tiling at 813, 37, 1033 was never to be seen again) Tadelakt: lime plaster
     * trowelled on in coats and burnished with a stone until it shines, a warm sand-rose; the long arcs of the polishing
     * stone faintly lighter across it, the hairline crazing of a lime finish, a little darker where hands have rubbed.
     */
    static void tadelakt(Canvas cv) {
        cv.fill(0xD2A07A);
        cv.mottle(0.1f, 41);
        // broad, soft clouds of a slightly deeper and slightly paler coat, the way a hand-mixed lime takes its pigment
        for (int k = 0; k < 9; k++) { float x = cv.rf() * T, y = cv.rf() * T, r = 10 + cv.rf() * 14; cv.tone(x, y, r, r * 0.7f, cv.rf() * 3, cv.rf() < 0.5f ? 0.06f : -0.05f, 1f); }
        // the burnishing stone's sweeps: long shallow arcs, lighter, overlapping
        for (int k = 0; k < 14; k++) {
            float x = cv.rf() * T, y = cv.rf() * T, len = 10 + cv.rf() * 14, a = (cv.rf() - 0.5f) * 0.6f;
            float mx = x + (float) Math.cos(a) * len * 0.5f, my = y + (float) Math.sin(a) * len * 0.5f + 1.2f;
            cv.toneStroke(x, y, mx, my, 2.6f, 3.4f, 0.05f);
            cv.toneStroke(mx, my, x + (float) Math.cos(a) * len, y + (float) Math.sin(a) * len, 3.4f, 2.2f, 0.05f);
        }
        // the polished sheen: a fine pale lift where the noise runs high
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) { float n = cv.noise(3, x + 17, y + 5); if (n > 0.62f) cv.light(y * T + x, (n - 0.62f) * 0.32f); }
        cracks(cv, 2, 0x9A6E4E);
        grime(cv, 0.025f);
    }
    /**
     * (0.4.7) Fresco: plaster painted while wet - a deep oxblood dado, a frieze of vine scroll on ochre above
     * it, the field over that a faded sky-blue with the pigment worn thin in patches, the Byzantine way of a merchant's hall.
     */
    static void fresco(Canvas cv) {
        cv.fill(0x9AB4C4);
        cv.mottle(0.12f, 29);
        for (int k = 0; k < 10; k++) { float x = cv.rf() * T, y = cv.rf() * 26, r = 6 + cv.rf() * 9; cv.tone(x, y, r, r * 0.6f, cv.rf() * 3, 0.12f, 1f); }
        float[] ochre = rgb(0xC89A52), vine = rgb(0x4E6A30), red = rgb(0x6E1E1C), line = rgb(0x2A1A14);
        for (int y = 26; y < 38; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            cv.set(i, ochre, 0.9f);
            float v = 32 + (float) Math.sin(x / 64f * Math.PI * 4) * 3.5f;
            if (Math.abs(y - v) < 0.9f) cv.set(i, vine, 0.9f);
            int lx = Math.floorMod(x, 16);
            if ((lx == 5 || lx == 6) && Math.abs(y - (v - (Math.sin(x / 64f * Math.PI * 4) > 0 ? 2.5f : -2.5f))) < 1.4f) cv.set(i, vine, 0.85f);
            if (y == 26 || y == 37) cv.set(i, line, 0.8f);
        }
        for (int y = 38; y < T; y++) for (int x = 0; x < T; x++) cv.set(y * T + x, shade(red, (cv.noise(3, x, y) - 0.5f) * 0.2f), 0.9f);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) { float n = cv.noise(2, x + 31, y + 7); if (n > 0.7f) cv.set(y * T + x, rgb(0xE2D6BC), (n - 0.7f) * 1.6f); }
        grime(cv, 0.04f);
    }

    /**
     * (0.4.9) Carved cedar: warm reddish panels set in a frame, each with a carved lattice of interlocking
     * diamonds (the cut lines dark, the faces catching the light), a moulded rail across the middle, the grain running up.
     */
    static void cedar(Canvas cv) {
        float[] wood = rgb(0x9A5A34), dark = rgb(0x4A2614), light = rgb(0xC07A46), rail = rgb(0x7A4224);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float grain = (float) Math.sin(x * 0.9f + cv.noise(3, x, y) * 6) * 0.06f + (cv.noise(5, x * 3, y) - 0.5f) * 0.1f;
            float[] c = shade(wood, grain);
            int px = Math.floorMod(x, 32), py = Math.floorMod(y, 32);
            boolean frame = px < 3 || px > 28 || py < 3 || py > 28;
            if (frame) c = shade(rail, grain * 0.5f + (px == 0 || py == 0 ? -0.15f : px == 3 || py == 3 ? 0.1f : 0));
            else {
                // the lattice: two sets of diagonals, cut in
                int u = Math.floorMod(px + py, 8), v = Math.floorMod(px - py, 8);
                if (u == 0 || v == 0) c = dark;
                else if (u == 1 || v == 1) c = shade(light, grain);
            }
            if (y >= 30 && y <= 33) c = shade(rail, y == 30 ? 0.18f : y == 33 ? -0.2f : 0);
            cv.r[i] = c[0]; cv.g[i] = c[1]; cv.b[i] = c[2];
        }
        grime(cv, 0.03f);
    }
    /**
     * (0.4.9) Stencilled plaster: a warm limewash with a stencilled pattern of small four-petalled flowers in
     * red ochre on a lattice of thin green lines, a band of chevrons at the top, the paint rubbed thin in places.
     */
    static void stencil(Canvas cv) {
        cv.fill(0xE6DCC4);
        cv.mottle(0.08f, 41);
        float[] red = rgb(0xA4442C), green = rgb(0x5A7A4A), band = rgb(0x6A3A22);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float wear = cv.noise(3, x + 11, y + 5);
            int cx = Math.floorMod(x, 16) - 8, cy = Math.floorMod(y, 16) - 8;
            boolean petal = (Math.abs(cx) <= 1 && Math.abs(cy) <= 4) || (Math.abs(cy) <= 1 && Math.abs(cx) <= 4);
            boolean heart = Math.abs(cx) <= 1 && Math.abs(cy) <= 1;
            boolean line = Math.floorMod(x + y, 16) == 0 || Math.floorMod(x - y, 16) == 0;
            if (y < 8) { int ch = Math.floorMod(x + (y < 4 ? y : 7 - y), 8); if (ch < 2) cv.set(i, band, 0.8f * (1 - wear * 0.4f)); continue; }
            if (y == 8 || y == 9) { cv.set(i, band, 0.75f); continue; }
            if (heart) cv.set(i, rgb(0xD8B048), 0.85f * (1 - wear * 0.5f));
            else if (petal) cv.set(i, red, 0.8f * (1 - wear * 0.5f));
            else if (line) cv.set(i, green, 0.55f * (1 - wear * 0.5f));
        }
        grime(cv, 0.04f);
    }
    /**
     * (0.4.9) Marble revetment: slabs of veined white marble in a running course, a band of green porphyry
     * between the courses and a dado of red, the joints fine and dark - a church's or a palace's wall.
     */
    static void marbleRevetment(Canvas cv) {
        float[] white = rgb(0xE8E4DA), vein = rgb(0x8A8A90), green = rgb(0x2E5A44), red = rgb(0x7A2A26), joint = rgb(0x5A5650);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            int row = y / 21, ox = row % 2 == 0 ? 0 : 16;
            int sx = Math.floorMod(x + ox, 32), sy = y % 21;
            float[] c;
            if (y >= 52) c = shade(red, (cv.noise(4, x, y) - 0.5f) * 0.25f);
            else if (sy >= 18) c = shade(green, (cv.noise(5, x, y) - 0.5f) * 0.3f);
            else {
                float n = cv.noise(2, x * 2 + row * 37, y * 2) * 0.6f + cv.noise(5, x, y) * 0.4f;
                c = shade(white, (n - 0.5f) * 0.1f);
                float veinK = Math.abs((float) Math.sin((x + y * 0.6f) * 0.21f + n * 7));
                if (veinK < 0.06f) c = mix(c, vein, 0.6f);
            }
            if (sx == 0 || sy == 17 || y == 51) c = joint;
            cv.r[i] = c[0]; cv.g[i] = c[1]; cv.b[i] = c[2];
        }
        grime(cv, 0.02f);
    }
    /**
     * (0.4.9) A hung wall: dark boarding below, a woven hanging above it - a deep blue ground with a border of
     * knotwork in gold and red, its fringe at the bottom - the warm, close wall of a northern hall.
     */
    static void hanging(Canvas cv) {
        float[] board = rgb(0x5A3E26), blue = rgb(0x24365A), gold = rgb(0xC8A040), red = rgb(0x8A2A22), fringe = rgb(0xB89A5A);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float[] c;
            if (y >= 46) {
                c = shade(board, (cv.noise(3, x * 3, y) - 0.5f) * 0.14f + (Math.floorMod(x, 13) == 0 ? -0.25f : 0));
            } else if (y >= 42) {
                c = Math.floorMod(x, 2) == 0 ? shade(fringe, (y - 42) * -0.05f) : shade(board, -0.3f);
            } else {
                float weave = (Math.floorMod(x + y, 2) == 0 ? 0.04f : -0.04f) + (cv.noise(4, x, y) - 0.5f) * 0.1f;
                c = shade(blue, weave);
                boolean border = y < 6 || y > 35 || Math.floorMod(x, 64) < 5;
                if (border) {
                    int k = Math.floorMod(x + y * 3, 6);
                    c = shade(k < 2 ? gold : k < 4 ? red : blue, weave);
                } else {
                    // a field of small gold crosses
                    int fx = Math.floorMod(x, 12) - 6, fy = Math.floorMod(y - 6, 12) - 6;
                    if ((fx == 0 && Math.abs(fy) <= 2) || (fy == 0 && Math.abs(fx) <= 2)) c = shade(gold, weave);
                }
            }
            cv.r[i] = c[0]; cv.g[i] = c[1]; cv.b[i] = c[2];
        }
        grime(cv, 0.03f);
    }

    /**
     * (0.4.7) Lava: a black-red crust broken into plates, the melt glowing orange and yellow in the cracks between them,
     * brightest where they are widest.
     */
    static void lava(Canvas cv) {
        float[] crust = rgb(0x2A1410), hot = rgb(0xFF7A1A), white = rgb(0xFFE070);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float n = cv.noise(3, x, y), m = cv.noise(4, x + 13, y + 7);
            float crack = Math.abs(n - 0.5f) * 2;
            float[] c = crack < 0.12f ? (crack < 0.05f ? white : hot) : shade(crust, (m - 0.5f) * 0.4f + (crack < 0.25f ? 0.35f : 0));
            cv.r[i] = c[0]; cv.g[i] = c[1]; cv.b[i] = c[2];
        }
    }

    /** (0.4.2) Daub: limewash over clay, warm ochre-cream, the trowel's patches, straw showing through here and there. */
    static void daub(Canvas cv) {
        cv.fill(0xE2CC98);
        cv.mottle(0.16f, 11);
        for (int k = 0; k < 12; k++) { float x = cv.rf() * T, y = cv.rf() * T, r = 6 + cv.rf() * 9; cv.tone(x, y, r, r * 0.7f, cv.rf() * 3, cv.rf() < 0.5f ? 0.09f : -0.1f, 1f); }
        for (int k = 0; k < 26; k++) { float x = cv.rf() * T, y = cv.rf() * T, a = cv.rs() * 0.6f; cv.stroke(x, y, x + (float) Math.cos(a) * 3.5f, y + (float) Math.sin(a) * 3.5f, 0.35f, 0.25f, rgb(0xB8964E), 0.55f); }
        grime(cv, 0.07f);
    }
    /** (0.4.2) Adobe: sun-dried mud plaster, straw-flecked, crazed fine, a mud brick bared where the skin fell away. */
    static void adobe(Canvas cv) {
        cv.fill(0xC49A66);
        cv.mottle(0.22f, 13);
        for (int k = 0; k < 40; k++) { float x = cv.rf() * T, y = cv.rf() * T, a = cv.rs() * 3f; cv.stroke(x, y, x + (float) Math.cos(a) * 2.6f, y + (float) Math.sin(a) * 2.6f, 0.3f, 0.2f, rgb(0xE0C080), 0.6f); }
        cracks(cv, 6, 0x7E5C3A);
        float bx = cv.rf() * (T - 24), by = cv.rf() * (T - 14);
        for (int y = (int) by; y < by + 12; y++) for (int x = (int) bx; x < bx + 22; x++) {
            int i = Canvas.w(y) * T + Canvas.w(x);
            boolean joint = (y - (int) by) % 6 == 0 || (x - (int) bx + ((y - (int) by) / 6 % 2) * 5) % 11 == 0;
            cv.set(i, rgb(joint ? 0x7A5A3A : 0xA87A50), 0.75f);
        }
    }
    /** (0.4.2) Stucco: a warm ochre render, with a sand finish. */
    static void stucco(Canvas cv) {
        // Trowelled ochre plaster. Keep the coarse patches tileable across tall walls.
        cv.fill(0xD0A47A);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float lime = cv.broad(x, y) - 0.5f;
            float sand = cv.noise(5, x, y) - 0.5f;
            cv.light(y * T + x, lime * 0.12f + sand * 0.08f + cv.rs() * 0.018f);
        }
        speckle(cv, 0xAF8766, 0xE2B88D, 138);
    }
    /** (0.4.4) A jail's iron bars: four round uprights through two flat bands, the gaps between them open. */
    static void ironBars(Canvas cv) {
        java.util.Arrays.fill(cv.a, 0);
        float[] iron = rgb(0x3E3E44);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int bx = x % 16;
            boolean bar = bx >= 6 && bx < 11, band = y >= 4 && y < 9 || y >= 55 && y < 60;
            if (!bar && !band) continue;
            int i = y * T + x;
            float k = (cv.noise(5, x * 0.4f, y * 2) - 0.5f) * 0.3f;
            if (bar && !band) k += bx == 6 ? -0.35f : bx == 7 ? 0.45f : bx == 8 ? 0.2f : bx == 10 ? -0.5f : 0;
            if (band) k += (y == 4 || y == 55) ? 0.45f : (y == 8 || y == 59) ? -0.5f : 0;
            float[] o = shade(iron, k);
            cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2]; cv.a[i] = 255;
        }
        for (int k = 0; k < 14; k++) cv.tone(cv.rf() * T, cv.rf() * T, 1.5f, 3, 0, -0.25f, 1);
    }
    /**
     * (0.4.4) A mosaic floor of small square tesserae on a cream ground: a lattice of diamonds in terracotta and ochre with
     * a dark blue knot at each crossing, a border band of blue and red along two edges so the tiles join into a carpet.
     */
    static void mosaic(Canvas cv) {
        float[] cream = rgb(0xE6DABE), red = rgb(0xA8452E), ochre = rgb(0xC89A44), blue = rgb(0x2E4C7A), grout = rgb(0x9A8E78);
        int ts = 4;
        for (int ty = 0; ty < T / ts; ty++) for (int tx = 0; tx < T / ts; tx++) {
            int cx = tx - 8, cy = ty - 8;
            int d = Math.abs(cx) + Math.abs(cy);
            float[] c = cream;
            if (ty <= 1 || tx <= 1) c = ty == 0 || tx == 0 ? blue : red;
            else if (d == 6 || d == 7) c = red;
            else if (d == 3) c = ochre;
            else if (d == 0 || d == 1) c = blue;
            else if (Math.abs(cx) == Math.abs(cy) && d > 7) c = ochre;
            float[] jit = shade(c, cv.rs() * 0.12f);
            for (int y = 0; y < ts; y++) for (int x = 0; x < ts; x++) {
                int i = (ty * ts + y) * T + tx * ts + x;
                boolean gap = x == ts - 1 || y == ts - 1;
                float[] o = gap ? shade(grout, cv.rs() * 0.1f) : shade(jit, (x == 0 || y == 0 ? 0.12f : 0) + (cv.noise(5, tx * ts + x, ty * ts + y) - 0.5f) * 0.12f);
                cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
            }
        }
        grime(cv, 0.03f);
        for (int k = 0; k < 4; k++) cv.tone(cv.rf() * T, cv.rf() * T, 10, 8, cv.rf() * 3, -0.06f, 1);
    }
    /**
     * (0.4.4) The Byzantine banded wall: a deep course of pale dressed stone, then a band of three courses of thin red
     * brick set in thick mortar, twice to the tile.
     */
    static void banded(Canvas cv) {
        bricks(cv, 2, 1, 0xD8CCAE, 0.08f, 0xB0A486, 0.8f, 2.2f, 0.6f);
        float[] brick = rgb(0xAE5636), mortar = rgb(0xD4C6A6);
        for (int band : new int[]{0, 32}) {
            for (int y = band; y < band + 13; y++) for (int x = 0; x < T; x++) {
                int i = y * T + x, ry = (y - band) % 4, row = (y - band) / 4;
                int off = (row % 2) * 8, bx = Math.floorMod(x + off, 16);
                boolean joint = ry == 3 || bx == 15 || y == band + 12;
                float[] o = joint ? shade(mortar, (cv.noise(4, x, y) - 0.5f) * 0.3f) : shade(brick, (ry == 0 ? 0.25f : ry == 2 ? -0.3f : 0) + (cv.noise(3, x + row * 9, y) - 0.5f) * 0.35f);
                cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
            }
        }
        grime(cv, 0.05f);
    }
    // ------------------------------------------------------------------ DarkProject: DevCity's modern materials
    /** Asphalt: quiet charcoal binder, restrained aggregate and broad wear readable at street distance. */
    static void asphalt(Canvas cv) {
        cv.fill(0x42464A);
        cv.mottle(0.035f, 41);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) { float n = cv.broad(x, y); cv.light(y * T + x, (n - 0.5f) * 0.10f); }
        speckle(cv, 0x353634, 0x545550, 360);
        speckle(cv, 0x393A38, 0x62635D, 48);
        for (int k = 0; k < 2; k++) cv.wander(cv.rf() * T, cv.rf() * T, cv.rf() * 6.28f, 6, 3f, 0.5f, 0.6f, rgb(0x1E1F22), 0.55f);
    }
    /** A painted centre line on asphalt, along the texture's u (alongU) or v axis: worn paint, the asphalt's grain through it. */
    static void roadLine(Canvas cv, boolean alongU, int paint) {
        float[] p = rgb(paint);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int across = alongU ? y : x;
            if (across < T / 2 - 5 || across > T / 2 + 4) continue;
            int i = y * T + x;
            float wear = cv.noise(5, x, y);
            boolean edge = across == T / 2 - 5 || across == T / 2 + 4;
            float tooth = cv.noise(3, x, y) * 0.36f + wear * 0.64f;
            float coverage = Math.clamp(0.59f + tooth * 0.64f - (edge ? 0.28f : 0), 0, 0.96f);
            cv.set(i, shade(p, (cv.noise(4, x, y) - 0.5f) * 0.10f), coverage);
        }
    }
    /** A crosswalk bar: a broad block of white paint with the asphalt showing round its edges, scuffed by feet. */
    static void crosswalk(Canvas cv) {
        float[] p = rgb(0xE6E6E0);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            if (x < 10 || x >= T - 10 || y < 4 || y >= T - 4) continue;
            int i = y * T + x;
            // Wear follows the edges and shallow scuff patches instead of scattered black pixels.
            int edge = Math.min(Math.min(x - 10, T - 11 - x), Math.min(y - 4, T - 5 - y));
            float grit = cv.noise(5, x, y);
            float wear = cv.noise(3, x, y) * 0.72f + grit * 0.28f;
            float coverage = Math.clamp(0.64f + wear * 0.54f - (edge < 2 ? 0.34f : 0), 0, 0.95f);
            cv.set(i, shade(p, (wear - 0.5f) * 0.16f), coverage);
        }
    }
    /** Staggered limestone setts with a narrow sand joint and a sunlit arris. */
    static void promenade(Canvas cv) {
        int[] colors = {0xA59681, 0xB6A892, 0xBEAF95, 0xAA9A84, 0xBCAC91, 0xAC9B83, 0xBBA88B, 0xB39E85};
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x, row = y / 16, u = (x + (row % 2) * 16) % T;
            int sx = u % 32, sy = y % 16;
            cv.set(i, rgb(colors[row * 2 + u / 32]), 1);
            float k = (cv.broad(x,y) - 0.5f) * 0.13f + cv.rs() * 0.03f;
            if (sx == 0 || sy == 0) k -= 0.25f;
            else if (sx == 1 || sy == 1) k += 0.10f;
            else if (sx == 31 || sy == 15) k -= 0.055f;
            cv.light(i, k);
        }
        speckle(cv, 0x978772, 0xD1BFA2, 92);
    }

    /** Full metre slabs with brushed aggregate and a bevel around the expansion gap. */
    static void sidewalk(Canvas cv) {
        cv.fill(0xADA99F);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int edge = Math.min(Math.min(x,y), Math.min(T-1-x,T-1-y));
            float brush = (cv.noise(5, x, y / 4) - 0.5f) * 0.044f;
            float stain = (cv.broad(x,y) - 0.5f) * 0.145f;
            float joint = x == 0 || y == 0 ? -0.35f : edge == 0 ? -0.095f : edge == 1 ? 0.09f : 0;
            cv.light(y*T+x, stain + brush + joint + cv.rs()*0.024f);
        }
        speckle(cv, 0x888781, 0xC7C1B3, 215);
    }
    /** Precast panels with recessed fasteners and fine drip marks below the joints. */
    static void concreteWall(Canvas cv) {
        cv.fill(0xB2B3AE);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float run = (cv.noise(4,x,0) - 0.5f) * (1 - y / (float)T);
            float seam = x == 0 || y == 0 ? -0.24f : x == 1 || y == 1 ? 0.07f : 0;
            cv.light(y*T+x, (cv.broad(x,y)-0.5f)*0.115f + run*0.10f + seam + cv.rs()*0.016f);
        }
        for (int x : new int[]{9,55}) for (int y : new int[]{9,55}) {
            cv.tone(x,y+1,1.6f,1.2f,0,0.18f,0.8f);
            cv.tone(x,y,1.5f,1.5f,0,-0.38f,0.9f);
        }
    }
    /** Floor tiles: glazed off-white squares, four to the metre, in grey grout, each tile its own faint tone. */
    static void floorTile(Canvas cv) {
        float[] tile = rgb(0xE4E2DC), grout = rgb(0x9C9A94);
        int ts = 16;
        for (int ty = 0; ty < T / ts; ty++) for (int tx = 0; tx < T / ts; tx++) {
            float[] c = shade(tile, cv.rs() * 0.05f);
            for (int y = 0; y < ts; y++) for (int x = 0; x < ts; x++) {
                int i = (ty * ts + y) * T + tx * ts + x;
                boolean gap = x == 0 || y == 0;
                float[] o = gap ? grout : shade(c, (x == 1 || y == 1 ? 0.12f : 0) + (x == ts - 1 || y == ts - 1 ? -0.08f : 0) + (cv.noise(5, tx * ts + x, ty * ts + y) - 0.5f) * 0.05f);
                cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2];
            }
        }
    }
    /** Fine flecks of two colours (granite's dark and light crystals). */
    static void speckle(Canvas cv, int dark, int light, int n) {
        for (int k = 0; k < n; k++) { int i = Canvas.w((int) (cv.rf() * T)) * T + Canvas.w((int) (cv.rf() * T)); cv.set(i, rgb(cv.rf() < 0.6f ? dark : light), 0.45f); }
    }
    static void grainLines(Canvas cv, boolean horizontal, int col, int n) {
        for (int k = 0; k < n; k++) {
            float x = cv.rf() * T, y = cv.rf() * T;
            cv.wander(x, y, horizontal ? 0 : (float) Math.PI / 2, 10, 2.6f, 0.12f, 0.4f, rgb(col), 0.5f);
        }
    }
    static void tableTop(Canvas cv) {
        boards(cv, 3, true, 0xA06C3C, 0.1f, 1.2f, false, 0.3f);
        grainLines(cv, true, 0x6A4222, 10);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float e = Math.min(Math.min(x, y), Math.min(T - 1 - x, T - 1 - y));
            int i = y * T + x;
            if (e < 4) cv.light(i, e < 1 ? -0.6f : e < 2 ? 0.45f : -0.15f);
            // polish: a soft sheen across the top
            float sheen = 1 - Math.abs((x + y) / (float) T - 0.8f) * 2.2f;
            if (sheen > 0) cv.light(i, sheen * 0.25f);
        }
    }
    static void door(Canvas cv, boolean locked) {
        boards(cv, 3, false, locked ? 0x74462A : 0x8C5832, 0.12f, 1.4f, false, 0.4f);
        grainLines(cv, false, 0x4E301A, 9);
        float[] iron = rgb(0x34303A);
        if (locked) for (float by : new float[]{12, 50}) {
            for (int x = 0; x < T; x++) for (int y = (int) by - 2; y <= by + 2; y++) { int i = Canvas.w(y) * T + x; cv.set(i, iron, 1); cv.light(i, y == by - 2 ? 0.5f : y == by + 2 ? -0.5f : 0); }
            for (float rx = 6; rx < T; rx += 12) { cv.dab(rx, by, 1.2f, 1.2f, 0, rgb(0x6A6670), 1, 0.3f); cv.dab(rx - 0.4f, by - 0.4f, 0.5f, 0.5f, 0, rgb(0xB0ACB4), 1, 0.3f); }
        }
        // the handle (a ring) and, locked, a brass plate with its keyhole
        float hx = 50, hy = 34;
        if (locked) { cv.dab(hx, hy, 3.4f, 5, 0, rgb(0xC89A3A), 1, 0.2f); cv.tone(hx - 1, hy - 2, 1.6f, 2.4f, 0, 0.5f, 0.6f); cv.dab(hx, hy + 0.5f, 0.8f, 1.8f, 0, rgb(0x1A1410), 1, 0.2f); }
        else for (int k = 0; k < 20; k++) { double a = k / 20.0 * Math.PI * 2; cv.dab(hx + (float) Math.cos(a) * 2.6f, hy + 2 + (float) Math.sin(a) * 2.6f, 0.7f, 0.7f, 0, shade(iron, (float) -Math.sin(a) * 0.6f), 1, 0.3f); }
    }
    static void birch(Canvas cv) {
        cv.fill(0xE8E2D2);
        cv.mottle(0.18f, 8);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) cv.light(y * T + x, (float) Math.sin(x / (float) T * Math.PI * 2) * 0.12f);
        // the black lenticels and the dark scars
        for (int k = 0; k < 26; k++) { float x = cv.rf() * T, y = cv.rf() * T, len = 2 + cv.rf() * 6; cv.stroke(x, y, x + len, y + cv.rs() * 0.4f, 0.6f + cv.rf() * 0.5f, 0.3f, rgb(0x2A2622), 0.9f); cv.toneStroke(x, y - 1, x + len, y - 1, 0.4f, 0.3f, 0.3f); }
        for (int k = 0; k < 3; k++) { float x = cv.rf() * T, y = cv.rf() * T; cv.dab(x, y, 4, 2.4f, 0, rgb(0x3A3430), 0.9f, 0.4f); cv.dab(x, y - 3, 2, 3, 0, rgb(0x3A3430), 0.7f, 0.6f); }
        for (int k = 0; k < 5; k++) { float x = cv.rf() * T, y = cv.rf() * T; cv.dab(x, y, 4, 1.4f, 0, rgb(0xC8A87A), 0.35f, 0.8f); }
    }

    // ---- plants (cut out)
    static void berries(Canvas cv) {
        leaves(cv, 0x3A8030, 3.0f, 1.8f, 260, 0.3f);
        for (int k = 0; k < 9; k++) {
            float cx = cv.rf() * T, cy = cv.rf() * T;
            for (int j = 0; j < 4; j++) {
                float x = cx + cv.rs() * 2.6f, y = cy + cv.rs() * 2.6f;
                int i = Canvas.w((int) y) * T + Canvas.w((int) x);
                if (cv.a[i] == 0) continue;
                cv.dab(x, y, 1.5f, 1.5f, 0, rgb(0xC81E32), 1, 0.15f);
                cv.dab(x + 0.5f, y + 0.6f, 0.9f, 0.7f, 0, rgb(0x781020), 0.7f, 0.5f);
                cv.dab(x - 0.5f, y - 0.5f, 0.5f, 0.5f, 0, rgb(0xFFD0D0), 1, 0.3f);
            }
        }
    }
    static void herb(Canvas cv) {
        java.util.Arrays.fill(cv.a, 0);
        for (int s = 0; s < 6; s++) {
            float x = 6 + s * 10 + cv.rs() * 2, top = 14 + cv.rf() * 16, lean = cv.rs() * 3;
            cv.stroke(x, T, x + lean, top, 1.2f, 0.6f, rgb(0x3E7A28), 1);
            for (float y = T - 8; y > top + 2; y -= 7) {
                float side = ((int) y / 7) % 2 == 0 ? 1 : -1, px = x + lean * (T - y) / (T - top);
                leaf(cv, px + side * 3.4f, y - 1.5f, 3.6f, 1.7f, side > 0 ? -0.5f : 3.64f, shade(rgb(0x5AA436), 0.15f));
            }
            leaf(cv, x + lean, top - 1, 2.6f, 1.4f, (float) -Math.PI / 2, shade(rgb(0x7CC04A), 0.25f));
        }
        markStems(cv);
    }
    static void flax(Canvas cv) {
        java.util.Arrays.fill(cv.a, 0);
        for (int s = 0; s < 7; s++) {
            float x = 4 + s * 9 + cv.rs() * 2, top = 8 + cv.rf() * 14, lean = cv.rs() * 3;
            cv.stroke(x, T, x + lean, top + 2, 0.8f, 0.5f, rgb(0x8AA050), 1);
            float fx = x + lean, fy = top;
            for (int p = 0; p < 5; p++) { double a = p / 5.0 * Math.PI * 2; leaf(cv, fx + (float) Math.cos(a) * 1.8f, fy + (float) Math.sin(a) * 1.8f, 1.9f, 1.2f, (float) a, shade(rgb(0x6E8CE6), 0.1f)); }
            cv.dab(fx, fy, 0.8f, 0.8f, 0, rgb(0xF2E070), 1, 0.2f);
        }
        markStems(cv);
    }
    /** Marks every painted texel of a cut-out plant as solid (strokes and dabs paint colour only). */
    static void markStems(Canvas cv) { for (int i = 0; i < T * T; i++) if (cv.a[i] == 0 && (cv.r[i] + cv.g[i] + cv.b[i]) > 1) cv.a[i] = 255; }
    static void fence(Canvas cv) {
        java.util.Arrays.fill(cv.a, 0);
        float[] wood = rgb(0x8E5E34);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            boolean post = x < 8 || x >= T - 8, rail = (y >= 14 && y < 22) || (y >= 40 && y < 48);
            if (!post && !rail) continue;
            int i = y * T + x;
            float lx = post ? (x < 8 ? x : x - (T - 8)) : 0, ly = rail ? (y >= 40 ? y - 40 : y - 14) : 0;
            float k = (cv.noise(5, post ? x * 3 : x * 0.3f, post ? y * 0.3f : y * 3) - 0.5f) * 0.5f;
            if (post) k += lx < 1.5f ? 0.45f : lx > 6 ? -0.5f : 0;
            else k += ly < 1.5f ? 0.45f : ly > 6 ? -0.5f : 0;
            float[] o = shade(wood, k);
            cv.r[i] = o[0]; cv.g[i] = o[1]; cv.b[i] = o[2]; cv.a[i] = 255;
        }
    }

    // ---- water, glass, light
    static void water(Canvas cv) {
        cv.fill(0x2A86AE);
        cv.mottle(0.3f, 9);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float wv = (float) Math.sin((x * 0.6f + y + (cv.noise(2, x, y) - 0.5f) * 18) * Math.PI * 2 / 16);
            int i = y * T + x;
            cv.light(i, wv > 0.82f ? 0.5f : wv < -0.5f ? -0.25f : 0);
            cv.a[i] = 172;
        }
        for (int k = 0; k < 10; k++) { float x = cv.rf() * T, y = cv.rf() * T; cv.stroke(x, y, x + 3 + cv.rf() * 4, y - 1, 0.5f, 0.3f, rgb(0xC8F0F4), 0.75f); }
    }
    static void glass(Canvas cv, int tint, int frame, int clear) {
        cv.fill(tint);
        float[] fr = rgb(frame);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float e = Math.min(Math.min(x, y), Math.min(T - 1 - x, T - 1 - y));
            if (e < 1) { cv.set(i, fr, 1); cv.light(i, x + y < T ? 0.14f : -0.18f); cv.a[i] = 206; continue; }
            cv.a[i] = clear;
            float sky = 1 - y / (float)T;
            float glint = Math.max(0, 1 - Math.abs(x + y * 0.65f - 31) / 15f);
            cv.light(i, sky * 0.18f + glint * 0.18f - 0.10f + (cv.broad(x, y) - 0.5f) * 0.06f);
            cv.a[i] = Math.min(255, clear + 22 * glint + 12 * sky);
        }
    }
    static void lamp(Canvas cv) {
        float[] iron = rgb(0x26222A);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float e = Math.min(Math.min(x, y), Math.min(T - 1 - x, T - 1 - y));
            boolean frame = e < 5 || Math.abs(x - T / 2f + 0.5f) < 3 || Math.abs(y - T / 2f + 0.5f) < 3;
            if (frame) { cv.r[i] = iron[0]; cv.g[i] = iron[1]; cv.b[i] = iron[2]; cv.light(i, e < 1.5f ? -0.3f : (x + y) % 9 == 0 ? 0.3f : 0.1f); continue; }
            // a pane: brightest at the flame (the middle), warm amber toward the frame
            float px = (x % 32) - 16, d = (float) Math.hypot(Math.abs(px) < 16 ? x - 32 : 0, y - 32) / 32;
            float[] c = mix(rgb(0xFFF4C8), rgb(0xE89A38), Math.min(1, d * 1.2f));
            cv.r[i] = c[0]; cv.g[i] = c[1]; cv.b[i] = c[2];
        }
    }
    static void furnace(Canvas cv) {
        bricks(cv, 6, 3, 0x7A7480, 0.18f, 0x2E2A32, 0.7f, 2.4f, 0.8f);
        // the mouth: an arch of fire, brightest deep in it
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float dx = (x + 0.5f - 32) / 16f;
            boolean in = y >= 30 && y < 58 && Math.abs(dx) < 1 && (y > 44 || dx * dx + ((y - 44) / 14f) * ((y - 44) / 14f) < 1);
            int i = y * T + x;
            if (in) {
                float depth = Math.min(1, (float) Math.hypot(dx, (y - 50) / 10f));
                float[] c = mix(rgb(0xFFE890), rgb(0xD84A10), depth);
                c = mix(c, rgb(0x5A1408), Math.max(0, depth - 0.75f) * 3);
                cv.r[i] = c[0]; cv.g[i] = c[1]; cv.b[i] = c[2];
            } else if (y >= 28 && y < 60 && Math.abs(dx) < 1.18f) cv.light(i, -0.4f);
        }
    }
    static void range(Canvas cv) {
        plate(cv, 0x3E3A42, false);
        for (float[] p : new float[][]{{18, 18}, {46, 46}}) for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float d = (float) Math.hypot(x + 0.5f - p[0], y + 0.5f - p[1]);
            int i = y * T + x;
            if (Math.abs(d - 10) < 2.2f) cv.light(i, (y < p[1] ? 0.5f : -0.6f) * (1 - Math.abs(d - 10) / 2.2f));
            if (d < 8) cv.light(i, -0.45f);
            if (Math.abs(d - 5) < 0.8f) cv.light(i, 0.3f);
        }
    }
    static void saw(Canvas cv) {
        tableTop(cv);
        float[] steel = rgb(0xBCC0C8);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float d = (x - y) / 1.414f;
            int i = y * T + x;
            if (Math.abs(d) < 2.5f) { cv.set(i, steel, 1); cv.light(i, d < -1 ? 0.5f : d > 1.2f ? -0.4f : 0); }
            else if (d > 2.5f && d < 4 && ((x + y) % 4) < 2) { cv.set(i, steel, 1); cv.light(i, -0.2f); }
        }
    }
    static void target(Canvas cv) {
        straw(cv, 0xD8BC78, false, 120);
        float[][] rings = {{30, 0xF2EEE2}, {24, 0xC8322A}, {18, 0xF2EEE2}, {12, 0xC8322A}, {6, 0xE8C030}};
        for (float[] r : rings) for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float d = (float) Math.hypot(x + 0.5f - 32, y + 0.5f - 32);
            if (d < r[0]) { int i = y * T + x; cv.set(i, rgb((int) r[1]), 0.92f); cv.light(i, (r[0] - d < 1.2f ? -0.3f : 0) + (32 - y) / 200f); }
        }
    }
    static void crate(Canvas cv) {
        boards(cv, 4, true, 0xB07A44, 0.15f, 1.4f, false, 0.3f);
        float[] fr = rgb(0x7A5030);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float e = Math.min(Math.min(x, y), Math.min(T - 1 - x, T - 1 - y));
            float diag = Math.abs(x - (T - 1 - y)) / 1.414f;
            if (e < 6) { cv.set(i, fr, 1); cv.light(i, e < 1 ? -0.6f : e < 2 ? 0.45f : e > 5 ? -0.35f : (cv.noise(5, x, y) - 0.5f) * 0.4f); }
            else if (diag < 3.5f) { cv.set(i, fr, 1); cv.light(i, diag > 2.6f ? -0.4f : diag < 1 ? 0.3f : 0); }
        }
        for (float[] p : new float[][]{{3, 3}, {T - 4, 3}, {3, T - 4}, {T - 4, T - 4}}) { cv.dab(p[0], p[1], 1.2f, 1.2f, 0, rgb(0x2A2422), 1, 0.2f); cv.dab(p[0] - 0.4f, p[1] - 0.4f, 0.5f, 0.5f, 0, rgb(0xA09A90), 1, 0.3f); }
    }
    static void books(Canvas cv) {
        cv.fill(0x5A3820);
        int[] spines = {0x8A2A26, 0x2A4A7A, 0x3A6A34, 0x8A6A2A, 0x5A2A5A, 0x2A5A5A, 0x9A4A22, 0x3A3A44};
        for (int shelf = 0; shelf < 2; shelf++) {
            float top = shelf * 32 + 3, bottom = shelf * 32 + 28;
            float x = 1;
            while (x < T - 1) {
                float wdt = 3 + cv.rf() * 4, h = 18 + cv.rf() * 7;
                float[] c = jitter(cv, spines[(int) (cv.rf() * spines.length)], 0.15f);
                for (int y = (int) (bottom - h); y < bottom; y++) for (int xx = (int) x; xx < Math.min(T - 1, x + wdt); xx++) {
                    int i = y * T + xx;
                    float lx = xx - x;
                    float k = lx < 1 ? 0.45f : lx > wdt - 1.2f ? -0.5f : 0;
                    if (Math.abs(y - (bottom - h + 4)) < 1 || Math.abs(y - (bottom - 5)) < 1) { cv.set(i, rgb(0xD8B860), 1); k = 0.1f; }
                    else { cv.r[i] = c[0]; cv.g[i] = c[1]; cv.b[i] = c[2]; }
                    cv.light(i, k);
                }
                x += wdt + 0.5f;
            }
            for (int y = (int) bottom; y < bottom + 4; y++) for (int xx = 0; xx < T; xx++) { int i = Canvas.w(y) * T + xx; cv.set(i, rgb(0x8A5A32), 1); cv.light(i, y == (int) bottom ? 0.5f : y > bottom + 2 ? -0.5f : 0); }
            for (int y = (int) (shelf * 32); y < top; y++) for (int xx = 0; xx < T; xx++) cv.light(y * T + xx, -0.4f);
        }
    }
    static void banner(Canvas cv, int col) {
        cv.fill(col);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            int i = y * T + x;
            float e = Math.min(Math.min(x, y), Math.min(T - 1 - x, T - 1 - y));
            float fold = (float) Math.sin(x / (float) T * Math.PI * 4) * 0.22f;
            cv.light(i, fold + (cv.broad(x, y) - 0.5f) * 0.2f + (e < 3 ? -0.4f : e < 5 && (x + y) % 3 == 0 ? 0.35f : 0));
        }
    }
    static void debug(Canvas cv) {
        cv.fill(0x3A3E48);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) { int i = y * T + x; if (x % 16 == 0 || y % 16 == 0) cv.set(i, rgb(0xE6C040), 0.9f); else cv.light(i, (cv.broad(x, y) - 0.5f) * 0.2f); }
    }
    static void granite(Canvas cv) {
        cv.fill(0xA8786A);
        cv.mottle(0.25f, 10);
        for (int k = 0; k < 85; k++) { float x = cv.rf() * T, y = cv.rf() * T; int[] cols = {0x3A2E30, 0xEADCCC, 0x7A4A42, 0xD0A090}; cv.dab(x, y, 1.0f + cv.rf() * 1.4f, 0.7f + cv.rf() * 0.9f, cv.rf() * 3, rgb(cols[(int) (cv.rf() * 4)]), 0.7f, 0.5f); }
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) { float sheen = 1 - Math.abs((x + y) / (float) T - 0.7f) * 2.5f; if (sheen > 0) cv.light(y * T + x, sheen * 0.3f); }
    }
    static void marble(Canvas cv) {
        cv.fill(0xEEEAE2);
        cv.mottle(0.2f, 11);
        for (int k = 0; k < 4; k++) { float x = cv.rf() * T, y = cv.rf() * T, a = (float) (cv.rf() * 6.28); cv.wander(x, y, a, 16, 3.4f, 0.4f, 2.4f, rgb(0xC4CAD8), 0.35f); cv.wander(x, y, a, 16, 3.4f, 0.4f, 0.8f, rgb(0x7E88A0), 0.6f); }
        for (int k = 0; k < 6; k++) cv.wander(cv.rf() * T, cv.rf() * T, (float) (cv.rf() * 6.28), 8, 2.2f, 0.7f, 0.45f, rgb(0xB0A088), 0.5f);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) { float sheen = 1 - Math.abs((x + y) / (float) T - 0.6f) * 2.2f; if (sheen > 0) cv.light(y * T + x, sheen * 0.25f); }
    }
    static void sandstoneTop(Canvas cv, int base) {
        cv.fill(base);
        cv.mottle(0.32f, 12);
        for (int k = 0; k < 8; k++) cv.dab(cv.rf() * T, cv.rf() * T, 4 + cv.rf() * 6, 3 + cv.rf() * 4, cv.rf() * 3, shade(rgb(base), cv.rf() < 0.5f ? 0.3f : -0.3f), 0.35f, 0.9f);
        for (int k = 0; k < 6; k++) cv.wander(cv.rf() * T, cv.rf() * T, (float) (cv.rf() * 6.28), 5, 2.4f, 0.6f, 0.35f, shade(rgb(base), -0.5f), 0.6f);
        pebbles(cv, 5, base, 0.8f, 1.6f);
    }
    static void strata(Canvas cv, int base) {
        cv.fill(base);
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) {
            float yy = y + (cv.noise(2, x, y) - 0.5f) * 5;
            float band = yy % 16;
            int i = y * T + x;
            float k = band < 1.4f ? -0.55f : band < 3 ? 0.35f : (band > 9 && band < 10) ? -0.2f : 0;
            k += (float) Math.sin(yy * 0.9f) * 0.05f + (cv.broad(x, y) - 0.5f) * 0.25f;
            cv.light(i, k);
        }
        cracks(cv, 3, 0x6A4A30);
    }
}
