package astratto.exstress;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * What's in one picture, in numbers. Knows nothing about who's in it or why.
 * Hoodie: the old grade asked one thing, is there any contrast. A clear day got a perfect score whatever was going on in it.
 * @param edge   how crisp the crispest twentieth of it is (Laplacian). Soft all over means fog, blur or a wall up close
 * @param mean   how bright it is overall, 0 to 255
 * @param dark   how much of it is too dark to make anything out
 * @param colour Hasler and Suesstrunk's colourfulness, 0 is grey
 * @param slab   the biggest flat patch in one piece, as a share of the part under the skyline. A wall or a back against the lens
 * @param busy   how much of the middle has something in it
 */
record Looks(float edge, float mean, float dark, float colour, float slab, float busy) {
    private static final int CW = 40, CH = 25;
    /** Nobody graded the camera, so nobody knows whether it's pointed at the right thing. That's never better than this. */
    static final float UNFRAMED = 7;

    private static float ramp(float v, float bad, float good) { return Math.clamp((v - bad) / (good - bad), 0, 1); }
    /** Each thing it's marked on, 0 to 1. The limits come from 457 pictures out of nine films we'd already argued about. */
    java.util.Map<String, Float> marks(int range, float clipped) {
        var m = new java.util.LinkedHashMap<String, Float>();
        m.put("contrast", ramp(range, 8, 70)); m.put("burnt or black", 1 - ramp(Math.max(clipped, dark), .03f, .35f)); m.put("brightness", Math.min(ramp(mean, 25, 62), 1 - ramp(mean, 170, 225)));
        m.put("soft", ramp(edge, 6, 30)); m.put("washed out", ramp(colour, 4, 22));
        m.put("colour cast", 1 - .7f * ramp(colour, 75, 125));   // Simon, that's your bar. 121, everything else in town tops out round 60
        m.put("wall in the way", 1 - ramp(slab, .18f, .6f)); m.put("nothing in the middle", ramp(busy, .1f, .6f)); return m;
    }
    /** Out of 10. The worst thing in it drags the lot down: a lovely picture of a wall is still a wall. */
    static float grade(java.util.Map<String, Float> marks, float framed) {
        double sum = 0; float low = 1; for (float v : marks.values()) { sum += Math.log(Math.max(.05, v)); low = Math.min(low, v); }
        float look = 10 * (float) Math.min(Math.exp(sum / marks.size()), .25 + .75 * low); return Math.min(look, framed < 0 ? UNFRAMED : 10 * framed);
    }

    /**
     * Focus, for a scene: the sharpest twelfth of the picture, 0 to 1. The background's soft on purpose there. In focus came
     * out 13 to 29, the same pictures put out of focus 5 to 8.
     */
    static float focus(BufferedImage im) {
        int w = im.getWidth(), h = im.getHeight(); int[] l = im.getRGB(0, 0, w, h, null, 0, w); for (int i = 0; i < l.length; i++) { int c = l[i]; l[i] = ((c >> 16 & 255) + 2 * (c >> 8 & 255) + (c & 255)) / 4; }
        int best = 0; for (int a = 0; a < 4; a++) for (int b = 0; b < 3; b++) {
            int[] laps = new int[1021]; int m = 0; for (int y = Math.max(1, b * h / 3); y < Math.min(h - 1, (b + 1) * h / 3); y += 2) for (int x = Math.max(1, a * w / 4); x < Math.min(w - 1, (a + 1) * w / 4); x += 2) { int i = y * w + x; laps[Math.min(1020, Math.abs(4 * l[i] - l[i - 1] - l[i + 1] - l[i - w] - l[i + w]))]++; m++; }
            int e = 1020; for (int k = m / 20; e > 0 && k >= laps[e]; e--) k -= laps[e]; best = Math.max(best, e);
        }
        return ramp(best, 6, 20);
    }

    static Looks at(BufferedImage any) {
        int w = any.getWidth(), h = any.getHeight(); BufferedImage im = any;
        if (any.getType() != BufferedImage.TYPE_INT_RGB) { im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); var g = im.createGraphics(); g.drawImage(any, 0, 0, null); g.dispose(); }
        int[] px = ((DataBufferInt) im.getRaster().getDataBuffer()).getData(), l = new int[w * h], laps = new int[1021];
        double sum = 0, rg = 0, rg2 = 0, yb = 0, yb2 = 0; int dark = 0, n = w * h;
        for (int i = 0; i < n; i++) {
            int c = px[i], r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255; l[i] = (r + 2 * g + b) / 4; sum += l[i]; if (l[i] < 18) dark++;
            double d = r - g, e = (r + g) / 2.0 - b; rg += d; rg2 += d * d; yb += e; yb2 += e * e;
        }
        int m = 0; for (int y = 1; y < h - 1; y += 2) for (int x = 1; x < w - 1; x += 2) { int i = y * w + x; laps[Math.min(1020, Math.abs(4 * l[i] - l[i - 1] - l[i + 1] - l[i - w] - l[i + w]))]++; m++; }
        int edge = 1020; for (int k = m / 20; edge > 0 && k >= laps[edge]; edge--) k -= laps[edge];
        rg /= n; yb /= n; double spread = Math.sqrt(Math.max(0, rg2 / n - rg * rg) + Math.max(0, yb2 / n - yb * yb)), off = Math.hypot(rg, yb);
        // cells: flat ones that touch and look the same are one slab
        int bw = w / CW, bh = h / CH; float[] mid = new float[CW * CH]; boolean[] flat = new boolean[CW * CH];
        for (int cy = 0; cy < CH; cy++) for (int cx = 0; cx < CW; cx++) {
            long s = 0, s2 = 0; int k = 0; for (int y = cy * bh; y < cy * bh + bh; y += 2) for (int x = cx * bw; x < cx * bw + bw; x += 2) { int v = l[y * w + x]; s += v; s2 += (long) v * v; k++; }
            float a = s / (float) k; mid[cy * CW + cx] = a; flat[cy * CW + cx] = s2 / (float) k - a * a < 6;
        }
        int from = CH * 2 / 5, most = 0, at = 0; int[] todo = new int[CW * CH]; boolean[] seen = new boolean[CW * CH];
        for (int s = from * CW; s < CW * CH; s++) {
            if (seen[s] || !flat[s]) continue; int size = 0; at = 0; todo[at++] = s; seen[s] = true;
            while (at > 0) { int c = todo[--at], x = c % CW, y = c / CW; size++; for (int d = 0; d < 4; d++) { int u = x + (d == 0 ? 1 : d == 1 ? -1 : 0), v = y + (d == 2 ? 1 : d == 3 ? -1 : 0), q = v * CW + u; if (u < 0 || u >= CW || v < from || v >= CH || seen[q] || !flat[q] || Math.abs(mid[q] - mid[c]) > 5) continue; seen[q] = true; todo[at++] = q; } }
            most = Math.max(most, size);
        }
        int full = 0, all = 0; for (int y = CH / 5; y < CH * 4 / 5; y++) for (int x = CW / 4; x < CW * 3 / 4; x++) { all++; if (!flat[y * CW + x]) full++; }
        return new Looks(edge, (float) (sum / n), dark / (float) n, (float) (spread + .3 * off), most / (float) ((CH - from) * CW), full / (float) all);
    }
}
