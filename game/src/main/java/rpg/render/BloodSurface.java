package rpg.render;

import rpg.combat.BloodFlow;

/** The skin on a pool: cut where the depth runs out, rounded at the lip, dark where it's deep. */
final class BloodSurface {
    private BloodSurface() {}
    private static final int N = BloodFlow.N;
    private static final float CUT = BloodFlow.FILM * .8f;

    /** From the depths at the corners of a tile's cells (BloodFlow.corners); null when there's nothing to see. */
    static float[] mesh(float[] deep) {
        float[] v = new float[6000];
        float[][] ring = new float[8][3];
        int k = 0;
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            int n = 0;
            for (int s = 0; s < 4; s++) {
                int ai = i + (s >> 1), aj = j + (s == 1 || s == 2 ? 1 : 0), q = s + 1 & 3, bi = i + (q >> 1), bj = j + (q == 1 || q == 2 ? 1 : 0);
                float ha = h(deep, ai, aj), hb = h(deep, bi, bj);
                if (ha >= CUT) set(ring[n++], ai, aj, ha);
                if (ha >= CUT != hb >= CUT) { float f = (CUT - ha) / (hb - ha); set(ring[n++], ai + (bi - ai) * f, aj + (bj - aj) * f, CUT); }
            }
            for (int p = 2; p < n; p++) for (int s = 0; s < 3; s++) {
                float[] at = ring[s == 0 ? 0 : p - 2 + s];
                float x = at[0], z = at[1], d = at[2], nx = -slope(deep, x, z, 1, 0) * .07f, nz = -slope(deep, x, z, 0, 1) * .07f, len = (float) Math.sqrt(nx * nx + nz * nz);
                if (len > .6f) { nx *= .6f / len; nz *= .6f / len; }
                float inv = 1 / (float) Math.sqrt(1 + nx * nx + nz * nz);
                if (k + 10 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
                v[k++] = x / N; v[k++] = .001f + Math.min(d, 6) * .0004f;      // Jon: a couple of millimetres, real blood never stands up
                v[k++] = z / N;
                v[k++] = .13f + .2f * Math.max(0, 1 - d / 1.8f); v[k++] = .007f; v[k++] = .01f; v[k++] = 1;
                v[k++] = nx * inv; v[k++] = inv; v[k++] = nz * inv;
            }
        }
        return k == 0 ? null : java.util.Arrays.copyOf(v, k);
    }
    private static void set(float[] p, float x, float z, float d) { p[0] = x; p[1] = z; p[2] = d; }
    /** Ragged round the lip: the road isn't glass. Same on both sides of a tile, so no seam. */
    private static float h(float[] c, int i, int j) {
        float d = c[j * (N + 1) + i];
        if (d <= 0 || d > CUT * 4) return d;
        int r = (i % N) * 374761393 + (j % N) * 668265263; r = (r ^ r >>> 13) * 1274126177;
        return d * (.72f + .56f * ((r ^ r >>> 16) & 255) / 255f * (1 - d / (CUT * 4)) + .28f * d / (CUT * 4));
    }
    private static float slope(float[] c, float x, float z, int dx, int dz) {
        int i = Math.round(x), j = Math.round(z), a = Math.max(0, i - dx), b = Math.max(0, j - dz), e = Math.min(N, i + dx), f = Math.min(N, j + dz);
        return (h(c, e, f) - h(c, a, b)) / Math.max(1, e - a + f - b);
    }
}
