package rpg.render;

import astratto.math.Mat4;
import java.awt.image.BufferedImage;
import java.util.*;
import rpg.actor.*;

/** Adam: wounds up close, no game, seconds not minutes. Rows: 0.5 s, 4 s, 14 s, two minutes. The light's a lamp and a sky, enough to see depth and shine. */
public class WoundStudio {
    static final int W = 420, H = 420;
    public static void main(String[] a) throws Exception {
        String[] names = {"entry, light shirt", "exit, light shirt", "entry, dark coat", "graze + round, bare", "slit, light shirt", "leg, jeans"};
        BufferedImage out = new BufferedImage(W * names.length, H * 4, BufferedImage.TYPE_INT_RGB); long ns = 0; int most = 0;
        for (int c = 0; c < names.length; c++) {
            Appearance look = new Appearance(); look.top = 5; look.topColor = c == 2 ? 23 : 3; look.bottom = 0; look.bottomColor = 9; look.shoes = 10;
            if (c == 3) look.bare = Appearance.BARE_TOP;
            Actor v = new Actor(7, "Studio", 1); Blood b = v.blood; int part = c == 5 ? Blood.R_LEG : Blood.TORSO;
            float at = c == 5 ? .25f : .3f;
            b.wound(part, Blood.FRONT, .45f, at, c == 1 ? 6.2f : 4.4f, 0);
            if (c == 4) v.injuries.hole(part, Blood.FRONT, .45f, at, 2.4f, Injuries.SLIT); else v.injuries.hole(part, Blood.FRONT, .45f, at, c == 1 ? 1.05f : .34f, c == 1 ? Injuries.EXIT : Injuries.ENTRY);
            if (c == 3) { b.wound(part, Blood.FRONT, .78f, .45f, 1.2f, 0); v.injuries.hole(part, Blood.FRONT, .78f, .45f, .26f, Injuries.ENTRY); }
            if (c == 0) b.add(part, Blood.FRONT, .8f, .7f, 2.2f, 0);
            double t = 0; int row = 0;
            for (double stop : new double[]{.5, 4, 14, 120}) {
                while (t < stop) { t += .1; if (t < 12) b.run(part, t); b.trickle(t, true); }
                b.age(t); long n0 = System.nanoTime(); Skin s = Skin.paint(look, null, b.snapshot(), t); s.injure(v.injuries.snapshot(), 3); CharModel m = CharModel.build(s); ns = System.nanoTime() - n0; if (row == 3) System.out.printf("%.1f ms ", ns / 1e6);
                int seg = part == Blood.TORSO ? CharModel.Seg.TORSO.ordinal() : CharModel.Seg.R_LEG_UP.ordinal(); most = Math.max(most, m.base[seg].length / 60 + m.outer[seg].length / 60);
                BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); float[] zb = new float[W * H]; Arrays.fill(zb, 1e9f);
                draw(im, zb, m.base[seg], part == Blood.TORSO ? 6 : -3); draw(im, zb, m.outer[seg], part == Blood.TORSO ? 6 : -3);
                if (part != Blood.TORSO) { }
                out.getGraphics().drawImage(im, c * W, row++ * H, null);
            }
            var g = out.createGraphics(); g.setColor(java.awt.Color.WHITE); g.drawString(names[c], c * W + 6, 14);
        }
        javax.imageio.ImageIO.write(out, "png", new java.io.File(a[0])); System.out.printf("last build %.1f ms, most quads in one part %d%n", ns / 1e6, most);
    }
    /** From a bit to the side and above, about a metre off. */
    static void draw(BufferedImage im, float[] zb, float[] v, float mid) {
        if (v == null) return; float az = .42f, el = .14f, ca = (float) Math.cos(az), sa = (float) Math.sin(az), ce = (float) Math.cos(el), se = (float) Math.sin(el), k = H / 12.5f;
        for (int i = 0; i + 30 <= v.length; i += 30) {
            float[][] p = new float[3][3];
            for (int c = 0; c < 3; c++) { float x = -v[i + c * 10], y = v[i + c * 10 + 1] - mid, z = v[i + c * 10 + 2], X = x * ca - z * sa, Z = z * ca + x * sa; p[c][0] = W / 2f + X * k; p[c][1] = H / 2f - (y * ce - Z * se * -1) * k; p[c][2] = Z * ce - y * se; }
            float nx = -v[i + 7] * ca - v[i + 9] * sa, ny = v[i + 8], nz = v[i + 9] * ca - v[i + 7] * sa, wet = Math.max(0, v[i + 6] - 1);
            float lit = .45f + .5f * Math.max(0, nx * .3f + ny * .6f - nz * .74f), shine = wet * .16f * (float) Math.pow(Math.max(0, nx * .1f + ny * .32f - nz * .94f), 6);
            int col = 0; for (int c = 0; c < 3; c++) col = col << 8 | (int) Math.min(255, (v[i + 3 + c] * lit + shine) * 255);
            float x0 = Math.min(p[0][0], Math.min(p[1][0], p[2][0])), x1 = Math.max(p[0][0], Math.max(p[1][0], p[2][0])), y0 = Math.min(p[0][1], Math.min(p[1][1], p[2][1])), y1 = Math.max(p[0][1], Math.max(p[1][1], p[2][1]));
            float den = (p[1][1] - p[2][1]) * (p[0][0] - p[2][0]) + (p[2][0] - p[1][0]) * (p[0][1] - p[2][1]); if (Math.abs(den) < 1e-6) continue;
            for (int y = Math.max(0, (int) y0); y <= Math.min(H - 1, (int) y1 + 1); y++) for (int x = Math.max(0, (int) x0); x <= Math.min(W - 1, (int) x1 + 1); x++) {
                float a = ((p[1][1] - p[2][1]) * (x + .5f - p[2][0]) + (p[2][0] - p[1][0]) * (y + .5f - p[2][1])) / den, b = ((p[2][1] - p[0][1]) * (x + .5f - p[2][0]) + (p[0][0] - p[2][0]) * (y + .5f - p[2][1])) / den, c = 1 - a - b;
                if (a < -.002 || b < -.002 || c < -.002) continue; float d = a * p[0][2] + b * p[1][2] + c * p[2][2];
                if (d < zb[y * W + x]) { zb[y * W + x] = d; im.setRGB(x, y, col); }
            }
        }
    }
}
