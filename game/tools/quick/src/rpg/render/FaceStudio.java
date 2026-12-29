package rpg.render;

import astratto.math.Mat4;
import java.awt.image.BufferedImage;
import java.util.*;
import rpg.actor.Appearance;

/** Heads on a sheet, drawn off the same meshes the game uses, no window and no world. FaceStudio OUT KIND: shapes, moods, beards, crowd. */
public class FaceStudio {
    static final int S = 250, BACK = Integer.getInteger("hers", 14);
    static BufferedImage head(Appearance look, Faces.Mood mood, boolean shut, float az, float el) {
        var im = new BufferedImage(S, S, BufferedImage.TYPE_INT_RGB); float[] zb = new float[S * S]; Arrays.fill(zb, 1e9f); for (int i = 0; i < S * S; i++) im.setRGB(i % S, i / S, 0xb9c4cc);
        Skin skin = Skin.paint(look, null); CharModel body = CharModel.build(skin); int[] h = skin.body.head; int at = CharModel.Seg.HEAD.ordinal();
        Mat4 px = new Mat4().identity().translate(0, -.5f, 0).scale(1f / h[0], 1f / h[1], 1f / h[2]), unit = new Mat4().identity();
        tris(im, zb, body.base[at], px.m, 0xFFFFFF, az, el); tris(im, zb, body.outer[at], px.m, 0xFFFFFF, az, el);
        int hair = Appearance.hairColor(look.hairColor); FaceShape f = FaceShape.of(look);
        if (look.hair != 0) { tris(im, zb, Meshes.hair(look.female, look.hair).vertices(), unit.m, hair, az, el); tris(im, zb, Meshes.hairHang(look.female, look.hair).vertices(), new Mat4().identity().translate(0, -.5f, 0).m, hair, az, el); }
        if (look.beard > 0) tris(im, zb, Meshes.beard(look.beard, f).vertices(), unit.m, Appearance.hairColor(look.beardColor), az, el);
        tris(im, zb, Meshes.features(look.female, look.glasses != 0, f).vertices(), unit.m, look.skinRgb(), az, el);
        if (mood != null) Faces.draw(mood.pose(), look.skinRgb(), hair, look.female, f, true, true, 1, (x, y, z, w, hh, d, tip, rgb) -> { if (hh > 0) tris(im, zb, Meshes.unitBox(), new Mat4().identity().translate(x, y, z).rotateZ(tip).scale(w, hh, d).m, rgb, az, el); });
        if (shut) tris(im, zb, Meshes.eyelids(look.skinRgb(), look.female, f).vertices(), unit.m, 0xFFFFFF, az, el);
        return im;
    }
    static void tris(BufferedImage im, float[] zb, float[] v, float[] m, int tint, float az, float el) {
        if (v == null) return; float ca = (float) Math.cos(az), sa = (float) Math.sin(az), ce = (float) Math.cos(el), se = (float) Math.sin(el), k = S * .62f; float[][] p = new float[3][3];
        for (int i = 0; i + 30 <= v.length; i += 30) {
            if (v[i + 6] < .5f) continue;
            for (int c = 0; c < 3; c++) {
                float x = v[i + c * 10], y = v[i + c * 10 + 1], z = v[i + c * 10 + 2], wx = m[0] * x + m[4] * y + m[8] * z + m[12], wy = m[1] * x + m[5] * y + m[9] * z + m[13], wz = m[2] * x + m[6] * y + m[10] * z + m[14];
                float cx = -wx * ca + wz * sa, cz = wx * sa + wz * ca; p[c][0] = S / 2f + cx * k; p[c][1] = S / 2f - (wy * ce + cz * se) * k; p[c][2] = cz * ce - wy * se;
            }
            float nx = m[0] * v[i + 7] + m[4] * v[i + 8] + m[8] * v[i + 9], ny = m[1] * v[i + 7] + m[5] * v[i + 8] + m[9] * v[i + 9], nz = m[2] * v[i + 7] + m[6] * v[i + 8] + m[10] * v[i + 9], nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-6f, lit = .62f + .4f * Math.max(0, (nx * .4f + ny * .6f - nz * .6f) / nl);
            int col = (int) Math.min(255, v[i + 3] * lit * (tint >> 16 & 255)) << 16 | (int) Math.min(255, v[i + 4] * lit * (tint >> 8 & 255)) << 8 | (int) Math.min(255, v[i + 5] * lit * (tint & 255));
            float x0 = Math.min(p[0][0], Math.min(p[1][0], p[2][0])), x1 = Math.max(p[0][0], Math.max(p[1][0], p[2][0])), y0 = Math.min(p[0][1], Math.min(p[1][1], p[2][1])), y1 = Math.max(p[0][1], Math.max(p[1][1], p[2][1]));
            float den = (p[1][1] - p[2][1]) * (p[0][0] - p[2][0]) + (p[2][0] - p[1][0]) * (p[0][1] - p[2][1]); if (Math.abs(den) < 1e-6) continue;
            for (int y = Math.max(0, (int) y0); y <= Math.min(S - 1, (int) y1 + 1); y++) for (int x = Math.max(0, (int) x0); x <= Math.min(S - 1, (int) x1 + 1); x++) {
                float a = ((p[1][1] - p[2][1]) * (x + .5f - p[2][0]) + (p[2][0] - p[1][0]) * (y + .5f - p[2][1])) / den, b = ((p[2][1] - p[0][1]) * (x + .5f - p[2][0]) + (p[0][0] - p[2][0]) * (y + .5f - p[2][1])) / den, c = 1 - a - b;
                if (a < -.002 || b < -.002 || c < -.002) continue; float d = a * p[0][2] + b * p[1][2] + c * p[2][2]; if (d < zb[y * S + x]) { zb[y * S + x] = d; im.setRGB(x, y, col); }
            }
        }
    }
    static Appearance look(boolean her, int face, int skin) { var a = new Appearance(); a.female = her; a.face = face; a.skin = skin; a.hair = her ? BACK : 1; a.hairColor = a.beardColor = 1; a.eyeColor = 5; return a; }
    static void sheet(String file, int cols, List<BufferedImage> l, List<String> names) throws Exception {
        var out = new BufferedImage(S * cols, S * ((l.size() + cols - 1) / cols), BufferedImage.TYPE_INT_RGB); var g = out.createGraphics(); g.setColor(java.awt.Color.BLACK);
        for (int i = 0; i < l.size(); i++) { g.drawImage(l.get(i), i % cols * S, i / cols * S, null); g.drawString(names.get(i), i % cols * S + 5, i / cols * S + 14); } javax.imageio.ImageIO.write(out, "png", new java.io.File(file)); System.out.println(file);
    }
    public static void main(String[] x) throws Exception {
        dark.item.CityItems.init(); for (String kind : x[1].split(",")) {
            var l = new ArrayList<BufferedImage>(); var n = new ArrayList<String>(); int cols = 5;
            switch (kind) {
                case "shapes" -> { for (int her = 0; her < 2; her++) for (float az : new float[]{0, .7f}) for (int f = 0; f < 5; f++) { l.add(head(look(her == 1, f, 3), az == .7f ? Faces.Mood.NEUTRAL : null, false, az, .05f)); n.add(FaceShape.of(her == 1, f).name()); } }
                case "moods" -> { cols = 10; for (var m : new Faces.Mood[]{Faces.Mood.NEUTRAL, Faces.Mood.HAPPY, Faces.Mood.FURIOUS, Faces.Mood.TERRIFIED, Faces.Mood.SUSPICIOUS, Faces.Mood.CRYING}) for (int k = 0; k < 10; k++) { l.add(head(look(k > 4, k % 5, 3), m, false, .25f, .03f)); n.add(m + " " + FaceShape.of(k > 4, k % 5).name()); } for (int k = 0; k < 10; k++) { l.add(head(look(k > 4, k % 5, 3), null, true, .25f, .03f)); n.add("shut"); } }
                case "beards" -> { for (int b : new int[]{4, 5, 7, 11, 15}) for (int f = 0; f < 5; f++) { var a = look(false, f, 4); a.beard = b; l.add(head(a, null, false, .5f, .03f)); n.add(Appearance.BEARD_NAMES[b]); } }
                default -> { cols = 8; for (int i = 0; i < 40; i++) { l.add(head(Appearance.random(1000 + i * 37L, null), Faces.Mood.NEUTRAL, false, .3f, .04f)); n.add(""); } }
            }
            sheet(x[0] + "/faces-" + kind + ".png", cols, l, n);
        }
    }
}
