package rpg.render;

import rpg.actor.Body;
import rpg.render.CharModel.Seg;
import rpg.render.Skin.Part;

/**
 * Adam: both ends of a limb that isn't one any more. It used to be the whole sleeve squashed to 42% with a red coin glued on,
 * and the arm on the floor had a whole sleeve as well. Now the one limb is torn in two: what's on him plus what's on the floor is one arm.
 * From the outside in: cloth in rags, skin, a ring of fat, muscle in bundles, and a bone that snapped where it felt like it.
 */
public final class Stump {
    private Stump() {}
    /** How much of the upper arm and thigh he keeps. */
    static final float ARM = .42f, LEG = .3f;
    private static final float CELL = 1f / 6;                                     // 9 mm across the meat; the edges of skin and cloth go twice as fine
    private static final int FRESH = 0xFF5E0A08, SOAKED = 0xFF300504, CHAR = 0xFF14100E;

    /** Where it came off, in the segment's own pixels: the joint's nought and down is minus. */
    public static float at(Seg s) {
        boolean arm = s == Seg.R_ARM_UP || s == Seg.L_ARM_UP; float top = arm ? Body.ARM_TOP : 0, end = arm ? Body.ARM_CUT : -Body.THIGH;
        return top + (end - top) * (arm ? ARM : LEG);
    }

    /** {base, outer} of one side of the tear. rest: the half that left. */
    static float[][] build(Skin s, Seg seg, boolean rest, boolean burnt) {
        Body b = s.body; int seed = seg.ordinal() * 977 + 13;
        if (seg == Seg.HEAD) { var q = new CharModel.Quads(); meat(q, 1.95f, 1.95f, 0, rest ? -1 : 1, .52f, rest ? .25f : .75f, seed, burnt); return new float[][]{q.array(), new float[0]}; }
        boolean arm = seg == Seg.R_ARM_UP || seg == Seg.L_ARM_UP, right = seg == Seg.R_ARM_UP || seg == Seg.R_LEG_UP;
        int[] d = arm ? b.arm : b.leg; float x = d[0] * b.limb / 2f - (arm ? 0 : .13f), z = d[2] * b.limb / 2f, top = arm ? Body.ARM_TOP : 0, end = arm ? Body.ARM_CUT : -Body.THIGH, cut = at(seg);
        Part in = arm ? right ? Part.R_ARM : Part.L_ARM : right ? Part.R_LEG : Part.L_LEG, over = arm ? right ? Part.R_SLEEVE : Part.L_SLEEVE : right ? Part.R_PANTS : Part.L_PANTS;
        var skin = new CharModel.Quads(); var cloth = new CharModel.Quads();
        shell(skin, s, in, x, z, 0, top, end, cut, rest, .22f, seed, burnt);
        shell(cloth, s, over, x, z, .25f, top, end, cut, rest, .8f, seed + 7, burnt);
        // the meat pulls back into the sleeve on him, the bone doesn't. Its other half is still in the arm, a bit shorter
        meat(skin, x - .04f, z - .04f, cut + (rest ? -.2f : .2f), rest ? 1 : -1, arm ? .5f : .68f, rest ? .45f : 1.15f, seed, burnt);
        return new float[][]{skin.array(), cloth.array()};
    }

    /** The four sides, down to an edge that no knife ever made, and soaked the nearer they get to it. */
    private static void shell(CharModel.Quads q, Skin s, Part p, float hx, float hz, float puff, float top, float end, float cut, boolean rest, float rag, int seed, boolean burnt) {
        final int k = Wounds.FINE; float X = hx + puff, Z = hz + puff, cell = 1f / (Skin.T * k);
        for (int f : new int[]{Skin.FRONT, Skin.BACK, Skin.RIGHT, Skin.LEFT}) {
            int[] r = s.face(p, f); int cols = r[2] * k, rows = Math.round((top - end) / cell); if (cols <= 0) continue;
            var fine = s.fine(p, f); int[] grid = new int[cols * rows]; float[] wet = new float[grid.length]; boolean[] lip = new boolean[grid.length];
            for (int i = 0; i < cols; i++) {
                float t = (i + .5f) / cols, px = f == Skin.FRONT ? X - 2 * X * t : f == Skin.BACK ? -X + 2 * X * t : f == Skin.RIGHT ? X : -X, pz = f == Skin.FRONT ? -Z : f == Skin.BACK ? Z : f == Skin.RIGHT ? Z - 2 * Z * t : -Z + 2 * Z * t;
                // long rags and short ones, and a few threads. Same function all the way round, so the corners meet
                float n = Wounds.noise(px * .8f + 40, pz * .8f + 40, seed), fray = Wounds.noise(px * 3.1f + 40, pz * 3.1f + 40, seed + 3), edge = cut + (rest ? -1 : 1) * rag * (n * 1.5f - .95f + (fray - .5f) * .7f);
                for (int j = 0; j < rows; j++) {
                    float y = top - (j + .5f) * cell, in = rest ? edge - y : y - edge; if (in < 0) continue;
                    int c, at = j * cols + i; if (fine != null && at < fine.px().length) { c = fine.px()[at]; wet[at] = fine.wet()[at]; } else c = s.get(p, f, i / k, j / k);
                    if ((c >>> 24) == 0) { wet[at] = 0; continue; }
                    // it wicks up the cloth in tongues, and a good bit further than it splashes on skin
                    float far = (puff > 0 ? 1.9f : 1.3f) * (.45f + 1.1f * Wounds.noise(px * 1.4f + 40, pz * 1.4f + 40, seed + 11)), red = Math.round(4 * Math.clamp(1.35f * (1 - in / far), 0, 1)) / 4f;
                    if (red > 0) { c = Skin.mix(c, burnt ? CHAR : in < far * .4f ? SOAKED : FRESH, .35f + .6f * red); wet[at] = burnt ? 0 : Math.max(wet[at], .25f + .375f * red); }
                    grid[at] = c; lip[at] = in < 1.3f;
                }
            }
            float[] tl = f == Skin.FRONT ? new float[]{X, top, -Z} : f == Skin.BACK ? new float[]{-X, top, Z} : f == Skin.RIGHT ? new float[]{X, top, Z} : new float[]{-X, top, -Z};
            float[] u = f == Skin.FRONT ? new float[]{-2 * X / cols, 0} : f == Skin.BACK ? new float[]{2 * X / cols, 0} : f == Skin.RIGHT ? new float[]{0, -2 * Z / cols} : new float[]{0, 2 * Z / cols};
            float nx = f == Skin.RIGHT ? 1 : f == Skin.LEFT ? -1 : 0, nz = f == Skin.FRONT ? -1 : f == Skin.BACK ? 1 : 0;
            rects(q, grid, wet, cols, rows, tl, u, cell, nx, nz, 0);
            // the inside of a rag is as red as the outside, and without it you'd look straight through him
            for (int i = 0; i < grid.length; i++) { grid[i] = lip[i] && grid[i] != 0 ? burnt ? CHAR : SOAKED : 0; wet[i] = burnt ? 0 : .5f; }
            rects(q, grid, wet, cols, rows, tl, u, cell, -nx, -nz, .05f);
        }
        if (rest || puff > 0) return;
        int c = s.get(p, Skin.TOP, 1, 1); if ((c >>> 24) != 0) q.quad(new float[]{hx, top, hz}, new float[]{-hx, top, hz}, new float[]{hx, top, -hz}, c, 0, 1, 0);
    }

    private static void rects(CharModel.Quads q, int[] g, float[] wet, int cols, int rows, float[] tl, float[] u, float cell, float nx, float nz, float in) {
        boolean[] used = new boolean[g.length];
        for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
            int k = j * cols + i; if (used[k] || g[k] == 0) continue;
            int w = 1, h = 1; while (i + w < cols && !used[k + w] && g[k + w] == g[k] && wet[k + w] == wet[k]) w++;
            grow: while (j + h < rows) { for (int x = 0; x < w; x++) { int o = k + h * cols + x; if (used[o] || g[o] != g[k] || wet[o] != wet[k]) break grow; } h++; }
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) used[k + y * cols + x] = true;
            float[] a = {tl[0] + u[0] * i + nx * in, tl[1] - cell * j, tl[2] + u[1] * i + nz * in};
            q.quad(a, new float[]{a[0] + u[0] * w, a[1], a[2] + u[1] * w}, new float[]{a[0], a[1] - cell * h, a[2]}, g[k], nx, 0, nz, wet[k]);
        }
    }

    /** The end of it. dir: which way it's looking. Heights in twelfths, so it's lumps and not noise. */
    private static void meat(CharModel.Quads q, float hx, float hz, float y, int dir, float bone, float juts, int seed, boolean burnt) {
        int nx = Math.max(4, Math.round(2 * hx / CELL)), nz = Math.max(4, Math.round(2 * hz / CELL)); float cx = 2 * hx / nx, cz = 2 * hz / nz;
        float ox = .22f * (hash(seed, 1) - .5f) * hx, oz = .22f * (hash(seed, 2) - .5f) * hz;
        int[] col = new int[nx * nz]; float[] up = new float[nx * nz], wet = new float[nx * nz];
        for (int j = 0; j < nz; j++) for (int i = 0; i < nx; i++) {
            float x = -hx + (i + .5f) * cx, z = -hz + (j + .5f) * cz, ax = hx - Math.abs(x), az = hz - Math.abs(z), rim = ax < 1 && az < 1 ? 1 - (float) Math.hypot(1 - ax, 1 - az) : Math.min(ax, az), r = (float) Math.hypot(x - ox, z - oz), rough = hash(i * 7919 + seed, j);
            // the ring's thick here and gone there, and half of it is under blood
            float wob = (Wounds.noise(x * 1.1f + 40, z * 1.1f + 40, seed) - .5f) * .75f, wash = Wounds.noise(x * 1.5f + 40, z * 1.5f + 40, seed + 17), h; int c, k = j * nx + i; float w = .75f;
            if (r < bone) {
                // a tube with marrow in it, broken on a slant with a splinter or two
                boolean marrow = r < bone * .48f; float a = (float) Math.atan2(z - oz, x - ox);
                h = marrow ? juts * .3f : juts * (.62f + .38f * (float) Math.sin(a + seed)) + (rough > .8f ? .17f : 0);
                c = marrow ? rough > .5f ? 0xFF4A0E0C : 0xFF6B1B16 : rough > .75f ? 0xFFB08E6C : rough > .3f ? 0xFFD2BC98 : 0xFFC2A580; w = marrow ? .75f : .375f;
                if (!marrow && h < juts * .45f) c = Skin.mix(c, FRESH, .45f);
            } else if (rim + wob * .4f < .27f) { h = .08f; c = rough > .5f ? 0xFF7A2A20 : 0xFF551410; }
            else if (rim + wob < .62f) { h = rough > .6f ? .17f : .08f; c = Skin.mix(0xFFB79C80, wash > .5f ? 0xFF4E0F0C : 0xFF6A1814, Math.round(4 * Math.clamp(.35f + 1.05f * wash, 0, .95f)) / 4f); w = .625f; }          // fat. it isn't white, it's been standing in blood
            else {
                // bundles, each torn at its own length, dark in the gaps between them
                float best = 9, next = 9; int who = 0; int gx = (int) Math.floor(x * 1.25f), gz = (int) Math.floor(z * 1.25f);
                for (int a = -1; a < 2; a++) for (int b = -1; b < 2; b++) { int id = (gx + a) * 31 + (gz + b) * 57 + seed; float e = (float) Math.hypot(x * 1.25f - gx - a - .15f - .7f * hash(id, 3), z * 1.25f - gz - b - .15f - .7f * hash(id, 4)); if (e < best) { next = best; best = e; who = id; } else if (e < next) next = e; }
                boolean gap = next - best < .13f; float len = hash(who, 5);
                h = gap ? -.33f : -.17f + .62f * len * len + (rough > .85f ? .08f : 0);
                c = gap ? 0xFF230403 : rough > .97f ? 0xFF8E3A32 : len > .6f ? 0xFF7E1D19 : len > .3f ? 0xFF681411 : 0xFF520D0C; if (r < bone + .16f) { c = 0xFF2C0605; h = -.25f; }
                w = .875f;
            }
            col[k] = burnt ? Skin.mix(c, r < bone ? 0xFF4A4038 : CHAR, .85f) : c; up[k] = Math.round(h * 12) / 12f; wet[k] = burnt ? 0 : w;
        }
        for (int j = 0; j < nz; j++) for (int i = 0; i < nx; i++) {
            int k = j * nx + i, n = 1; float x = -hx + i * cx, z = -hz + j * cz, top = y + dir * up[k];
            if (i == 0 || col[k - 1] != col[k] || up[k - 1] != up[k] || wet[k - 1] != wet[k]) {
                while (i + n < nx && col[k + n] == col[k] && up[k + n] == up[k] && wet[k + n] == wet[k]) n++;
                q.quad(new float[]{x, top, z}, new float[]{x + cx * n, top, z}, new float[]{x, top, z + cz}, col[k], 0, dir, 0, wet[k]);
            }
            for (int s = 0; s < 4; s++) {
                int a = i + (s == 0 ? -1 : s == 1 ? 1 : 0), b = j + (s == 2 ? -1 : s == 3 ? 1 : 0); float low = a < 0 || b < 0 || a >= nx || b >= nz ? -.6f : up[b * nx + a]; if (low >= up[k]) continue;
                float lo = y + dir * low, sx = x + (s == 1 ? cx : 0), sz = z + (s == 3 ? cz : 0);
                q.quad(new float[]{sx, top, sz}, new float[]{sx + (s > 1 ? cx : 0), top, sz + (s < 2 ? cz : 0)}, new float[]{sx, lo, sz}, Skin.shade(col[k], .72f), s == 0 ? -1 : s == 1 ? 1 : 0, 0, s == 2 ? -1 : s == 3 ? 1 : 0, wet[k]);
            }
        }
    }
    private static float hash(int a, int b) { return Wounds.hash(a, b); }
}
