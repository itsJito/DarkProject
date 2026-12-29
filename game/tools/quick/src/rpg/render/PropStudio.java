package rpg.render;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/** PropStudio <png> bed:0,bed:1 : the boxes a prop's made of, lit from a window, no game needed. */
public class PropStudio {
    static final int W = 620, H = 430;
    static List<float[]> boxes(String what) throws Exception {
        String[] p = what.split(":"); int seed = p.length > 1 ? Integer.parseInt(p[1]) : 0; List<float[]> l = new ArrayList<>();
        if (p[0].equals("bed")) { l.addAll(Props.bedFrame().list); l.addAll(Props.bedding(seed).list); return l; }
        for (Class<?> c : new Class<?>[]{Props.class, SmartModels.class, StorageModels.class}) for (var m : c.getDeclaredMethods()) if (m.getName().equals(p[0])) {
            m.setAccessible(true); Object o = m.getParameterCount() == 0 ? m.invoke(null) : m.getParameterTypes()[0] == boolean.class ? m.invoke(null, seed != 0) : m.invoke(null, seed); if (o instanceof Props.Layer[] ls) for (var y : ls) l.addAll(y.boxes().list);
            if (o instanceof Meshes.Boxes b) l.addAll(b.list); return l;
        }
        throw new IllegalArgumentException(what);
    }
    static BufferedImage draw(List<float[]> l, float az, float el, float dist) {
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); float[] zb = new float[W * H]; Arrays.fill(zb, 1e9f);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) im.setRGB(x, y, y > H * .3 ? 0x6E6458 : 0xA79B88);
        float ca = (float) Math.cos(az), sa = (float) Math.sin(az), ce = (float) Math.cos(el), se = (float) Math.sin(el);
        float[][] N = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}; float[] sun = {.45f, .78f, -.43f};
        for (float[] b : l) for (float[] n : N) {
            float vx = n[0] * ca - n[2] * sa, vz = n[0] * sa + n[2] * ca, vy = n[1];
            float light = .42f + .62f * Math.max(0, n[0] * sun[0] + n[1] * sun[1] + n[2] * sun[2]);
            float r = b.length > 8 ? b[6] : b[6], g = b.length > 8 ? b[7] : b[6], bl = b.length > 8 ? b[8] : b[6];
            int col = Math.min(255, (int) (r * light * 255)) << 16 | Math.min(255, (int) (g * light * 255)) << 8 | Math.min(255, (int) (bl * light * 255));
            float[] u = {n[1] != 0 || n[2] != 0 ? 1 : 0, 0, n[0] != 0 ? 1 : 0}, v = {0, n[1] == 0 ? 1 : 0, n[1] != 0 ? 1 : 0};
            float[][] q = new float[4][];
            for (int k = 0; k < 4; k++) {
                float su = k == 0 || k == 3 ? -1 : 1, sv = k < 2 ? -1 : 1; float[] P = new float[3];
                for (int i = 0; i < 3; i++) P[i] = b[i] + .5f * b[3 + i] * (n[i] + su * u[i] + sv * v[i]);
                P[1] -= .4f; float x = P[0] * ca - P[2] * sa, z = P[0] * sa + P[2] * ca, y = P[1] * ce - z * se; z = P[1] * se + z * ce; float d = dist - z;
                q[k] = new float[]{W / 2f + x / d * 760, H / 2f - y / d * 760, d};
            }
            for (int[] t : new int[][]{{0, 1, 2}, {0, 2, 3}}) tri(im, zb, q[t[0]], q[t[1]], q[t[2]], col);
        }
        return im;
    }
    static void tri(BufferedImage im, float[] zb, float[] a, float[] b, float[] c, int col) {
        float area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]); if (Math.abs(area) < 1e-4) return;
        int x0 = Math.max(0, (int) Math.min(a[0], Math.min(b[0], c[0]))), x1 = Math.min(W - 1, (int) Math.max(a[0], Math.max(b[0], c[0])) + 1), y0 = Math.max(0, (int) Math.min(a[1], Math.min(b[1], c[1]))), y1 = Math.min(H - 1, (int) Math.max(a[1], Math.max(b[1], c[1])) + 1);
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            float px = x + .5f, py = y + .5f, w0 = ((b[0] - px) * (c[1] - py) - (b[1] - py) * (c[0] - px)) / area, w1 = ((c[0] - px) * (a[1] - py) - (c[1] - py) * (a[0] - px)) / area, w2 = 1 - w0 - w1;
            if (w0 < 0 || w1 < 0 || w2 < 0) continue; float z = w0 * a[2] + w1 * b[2] + w2 * c[2]; if (z < zb[y * W + x]) { zb[y * W + x] = z; im.setRGB(x, y, col); }
        }
    }
    public static void main(String[] x) throws Exception {
        String[] all = x[1].split(","); BufferedImage out = new BufferedImage(W * Math.min(3, all.length), H * ((all.length + 2) / 3), BufferedImage.TYPE_INT_RGB); var g = out.createGraphics();
        for (int i = 0; i < all.length; i++) g.drawImage(draw(boxes(all[i]), 2.5f, .6f, 3.2f), i % 3 * W, i / 3 * H, null);
        ImageIO.write(out, "png", new File(x[0]));
    }
}
