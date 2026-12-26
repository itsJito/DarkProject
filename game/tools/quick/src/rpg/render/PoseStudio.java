package rpg.render;

import astratto.math.Mat4;
import java.awt.image.BufferedImage;
import java.util.*;
import rpg.actor.*;
import rpg.item.*;

/** Film strips of a figure with a gun, straight off the rig: no window, no world, a second or two a sheet. */
public class PoseStudio {
    static final int W = 250, H = 300;
    static final Map<String, float[][]> GUN = new java.util.concurrent.ConcurrentHashMap<>();
    static class Shot {
        Actor a = new Actor(7, "Studio", 1); Rig rig = new Rig(); Rig.State st = new Rig.State(); double t = 10; Appearance look = new Appearance(); CharModel body;
        ItemStack gun; float aimTo = 0, aimRate = 16; float vz = 0; double fireEvery = 0, fireAt = -1;
        Shot(String weapon, Gait.Style style, boolean drawn) {
            look.top = 5; look.topColor = 21; look.bottom = 0; look.bottomColor = 9; look.shoes = 10; look.shoesColor = 23;
            body = CharModel.build(Skin.paint(look, null)); a.grounded = true; a.gaitStyle = style;
            gun = new ItemStack(Items.find(weapon), 1); gun.charges = 9;
            a.eq.set(ItemDef.Slot.MAIN, gun); a.sheathed = !drawn; a.sheatheAt = -99;
            step(1.2f);
        }
        void step(float secs) {
            int n = Math.max(1, Math.round(secs * 60));
            for (int i = 0; i < n; i++) {
                t += 1 / 60.0; a.cs.aim += (aimTo - a.cs.aim) * (1 - (float) Math.exp(-aimRate / 60)); a.vz = vz; a.z += vz / 60;
                if (fireEvery > 0 && t >= fireAt) { a.gunShotAt = t; fireAt = t + fireEvery; }
                rig.pose(a, st, 1f / 60, t, false);
            }
        }
        BufferedImage draw(float az, float el) {
            BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); float[] zb = new float[W * H]; Arrays.fill(zb, 1e9f);
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) im.setRGB(x, y, y > H * .9 ? 0x8a8d90 : 0xb9c4cc);
            float P = Body.PX;
            Mat4 root = new Mat4().identity().scale(P, P, P), m = new Mat4(), sg = new Mat4();
            for (CharModel.Seg s : CharModel.Seg.values()) {
                System.arraycopy(rig.seg[s.ordinal()], 0, sg.m, 0, 16); m.set(root).mul(sg);
                tris(im, zb, body.base[s.ordinal()], m.m, az, el); tris(im, zb, body.outer[s.ordinal()], m.m, az, el);
            }
            if (look.hair != 0) {   // David: "hair14:pistol" is style 14 all the way round
                System.arraycopy(rig.seg[CharModel.Seg.HEAD.ordinal()], 0, sg.m, 0, 16); int rgb = Appearance.hairColor(look.hairColor); int[] hd = Skin.paint(look, null).body.head; float hs = hd[1];
                for (int k = 0; k < 2; k++) { m.set(root).mul(sg).translate(0, k == 0 ? hs / 2 : 0, 0).scale(hd[0], hs, hd[2]);
                    float[] v = (k == 0 ? Meshes.hair(look.female, look.hair) : Meshes.hairHang(look.female, look.hair)).vertices(); for (int i = 0; i + 30 <= v.length; i += 10) { v[i + 3] *= (rgb >> 16 & 255) / 255f; v[i + 4] *= (rgb >> 8 & 255) / 255f; v[i + 5] *= (rgb & 255) / 255f; } tris(im, zb, v, m.m, az, el); }
            }
            var away = a.stowing(t); boolean in = a.inHand(t);
            if (in || away != null) {
                ItemDef d = (away != null ? away : gun).def; int ph = GunHolds.phase(d, a, t, gun);
                float[][] v = GUN.computeIfAbsent(d.id + ph, k -> VoxMesh.build(ph > 0 ? ItemModels.phased(d, ph) : ItemModels.of(d)));
                float[] g = rig.hand[0], dir = rig.itemDir[0]; float ax = dir[2], aq = -dir[0], al = (float) Math.hypot(ax, aq);
                m.identity().frame(new float[]{g[0] * P, g[1] * P, g[2] * P}, dir, rig.itemAcross[0]);
                for (float[] q : v) tris(im, zb, q, m.m, az, el);
            }
            return im;
        }
    }
    static void tris(BufferedImage im, float[] zb, float[] v, float[] m, float az, float el) {
        if (v == null) return;
        float ca = (float) Math.cos(az), sa = (float) Math.sin(az), ce = (float) Math.cos(el), se = (float) Math.sin(el), k = H / 2.25f;
        float[][] p = new float[3][3];
        for (int i = 0; i + 30 <= v.length; i += 30) {
            if (v[i + 6] < .5f) continue;
            for (int c = 0; c < 3; c++) {
                float x = v[i + c * 10], y = v[i + c * 10 + 1], z = v[i + c * 10 + 2];
                float wx = m[0] * x + m[4] * y + m[8] * z + m[12], wy = m[1] * x + m[5] * y + m[9] * z + m[13], wz = m[2] * x + m[6] * y + m[10] * z + m[14];
                // camera at azimuth az around the figure: 0 looks it in the face (it faces -z)
                float cx = -wx * ca + wz * sa, cz = wx * sa + wz * ca, yy = wy - .95f, cy = yy * ce + cz * se, d = cz * ce - yy * se;
                p[c][0] = W / 2f + cx * k; p[c][1] = H / 2f - cy * k + 4; p[c][2] = d;
            }
            float nx = m[0] * v[i + 7] + m[4] * v[i + 8] + m[8] * v[i + 9], ny = m[1] * v[i + 7] + m[5] * v[i + 8] + m[9] * v[i + 9], nz = m[2] * v[i + 7] + m[6] * v[i + 8] + m[10] * v[i + 9];
            float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-6f, lit = .55f + .45f * Math.max(0, (nx * .35f + ny * .75f - nz * .55f) / nl) ;
            int col = (int) Math.min(255, v[i + 3] * lit * 255) << 16 | (int) Math.min(255, v[i + 4] * lit * 255) << 8 | (int) Math.min(255, v[i + 5] * lit * 255);
            float x0 = Math.min(p[0][0], Math.min(p[1][0], p[2][0])), x1 = Math.max(p[0][0], Math.max(p[1][0], p[2][0])), y0 = Math.min(p[0][1], Math.min(p[1][1], p[2][1])), y1 = Math.max(p[0][1], Math.max(p[1][1], p[2][1]));
            float den = (p[1][1] - p[2][1]) * (p[0][0] - p[2][0]) + (p[2][0] - p[1][0]) * (p[0][1] - p[2][1]); if (Math.abs(den) < 1e-6) continue;
            for (int y = Math.max(0, (int) y0); y <= Math.min(H - 1, (int) y1 + 1); y++) for (int x = Math.max(0, (int) x0); x <= Math.min(W - 1, (int) x1 + 1); x++) {
                float a = ((p[1][1] - p[2][1]) * (x + .5f - p[2][0]) + (p[2][0] - p[1][0]) * (y + .5f - p[2][1])) / den, b = ((p[2][1] - p[0][1]) * (x + .5f - p[2][0]) + (p[0][0] - p[2][0]) * (y + .5f - p[2][1])) / den, c = 1 - a - b;
                if (a < -.002 || b < -.002 || c < -.002) continue;
                float d = a * p[0][2] + b * p[1][2] + c * p[2][2];
                if (d < zb[y * W + x]) { zb[y * W + x] = d; im.setRGB(x, y, col); }
            }
        }
    }
    static final float[][] VIEW = {{-.55f, .08f}, {1.5f, .05f}, {-2.55f, .22f}};
    static void sheet(String file, List<BufferedImage[]> cols, List<String> names) throws Exception {
        BufferedImage out = new BufferedImage(W * cols.size(), H * VIEW.length, BufferedImage.TYPE_INT_RGB); var g = out.createGraphics();
        for (int i = 0; i < cols.size(); i++) { for (int r = 0; r < VIEW.length; r++) g.drawImage(cols.get(i)[r], i * W, r * H, null); g.setColor(java.awt.Color.BLACK); g.drawString(names.get(i), i * W + 5, 14); }
        javax.imageio.ImageIO.write(out, "png", new java.io.File(file));
    }
    static BufferedImage[] all(Shot s) { float side = s.a.sheathed || s.t - s.a.sheatheAt < 1 ? -1.5f : 1.5f; BufferedImage[] b = new BufferedImage[VIEW.length]; for (int i = 0; i < b.length; i++) b[i] = s.draw(i == 1 ? side : VIEW[i][0], VIEW[i][1]); return b; }

    public static void main(String[] x) throws Exception {
        dark.item.CityItems.init(); String out = x[0] + "/";
        for (String what : x[1].split(",")) GunHolds.of(Items.find(what.split(":")[1]));
        var pool = java.util.concurrent.Executors.newFixedThreadPool(4); var jobs = new ArrayList<java.util.concurrent.Future<?>>();
        for (String what : x[1].split(",")) jobs.add(pool.submit(() -> {
            String[] w = what.split(":"); String hair = w[0].startsWith("hair") ? w[0].substring(4) : ""; if (!hair.isEmpty()) w[0] = "hair"; String gun = w[1]; Gait.Style style = w.length > 2 ? Gait.Style.valueOf(w[2]) : Gait.Style.values()[0];
            List<BufferedImage[]> c = new ArrayList<>(); List<String> n = new ArrayList<>();
            switch (w[0]) {
                case "hair" -> {
                    for (int sex = 0; sex < 2; sex++) { Shot s = new Shot(gun, style, false); s.a.eq.set(ItemDef.Slot.MAIN, null); s.look.female = sex == 1; s.look.hair = Integer.parseInt(hair); s.look.hairColor = 3; s.body = CharModel.build(Skin.paint(s.look, null)); s.step(1);
                        for (float az : new float[]{0, .8f, 1.57f, 2.4f, 3.14f}) { c.add(new BufferedImage[]{s.draw(az, .05f), s.draw(az, .4f), s.draw(az, -.15f)}); n.add((sex == 1 ? "f " : "m ") + Math.round(az * 57)); } }
                }
                case "hold" -> { Shot s = new Shot(gun, style, true); c.add(all(s)); n.add("carry"); s.aimTo = 1; for (int i = 0; i < 3; i++) { s.step(.05f); c.add(all(s)); n.add("raise " + (i + 1) * 50 + "ms"); } s.step(.8f); c.add(all(s)); n.add("aim"); s.a.pitch = .5f; s.step(.4f); c.add(all(s)); n.add("aim up"); s.a.pitch = -.4f; s.step(.4f); c.add(all(s)); n.add("aim down"); }
                case "fire" -> { Shot s = new Shot(gun, style, true); s.aimTo = 1; s.step(1); s.a.gunShotAt = s.t; for (float f : new float[]{.017f, .017f, .033f, .033f, .05f, .1f, .2f}) { s.step(f); c.add(all(s)); n.add(Math.round((s.t - s.a.gunShotAt) * 1000) + "ms"); } }
                case "auto" -> { Shot s = new Shot(gun, style, true); s.aimTo = 1; s.step(1); s.fireEvery = .1; for (int i = 0; i < 7; i++) { s.step(.05f); c.add(all(s)); n.add("burst " + i); } }
                case "draw" -> { Shot s = new Shot(gun, style, false); s.a.sheathed = false; s.a.sheatheAt = s.t; for (int i = 0; i < 7; i++) { s.step(.1f); c.add(all(s)); n.add("draw " + Math.round((s.t - s.a.sheatheAt) * 1000)); } }
                case "stow" -> { Shot s = new Shot(gun, style, true); s.a.eq.set(ItemDef.Slot.MAIN, null); s.a.stow(s.t, s.gun); for (int i = 0; i < 7; i++) { s.step(.1f); c.add(all(s)); n.add("stow " + Math.round((s.t - s.a.sheatheAt) * 1000)); } }
                case "go", "point", "halt" -> { Shot s = new Shot(gun, style, true); s.step(1); s.a.signKind = w[0].equals("go") ? 1 : w[0].equals("point") ? 2 : 0; s.a.signAt = s.t; for (int i = 0; i < 9; i++) { s.step(.12f); c.add(all(s)); n.add(w[0] + " " + Math.round((s.t - s.a.signAt) * 1000)); } }
                case "kneel" -> { Shot s = new Shot(gun, style, true); s.aimTo = 1; s.step(1); c.add(all(s)); n.add("stood"); s.a.sneaking = true; for (int i = 0; i < 4; i++) { s.step(.1f); c.add(all(s)); n.add("down " + (i + 1) * 100); } s.step(.6f); c.add(all(s)); n.add("set"); s.a.gunShotAt = s.t; s.step(.05f); c.add(all(s)); n.add("shot"); }
                case "walk" -> { Shot s = new Shot(gun, style, true); s.vz = w.length > 3 ? -Float.parseFloat(w[3]) : -1.5f; s.step(1.5f); for (int i = 0; i < 6; i++) { s.a.z = s.a.z; s.step(.13f); float z = s.a.z; c.add(all(s)); n.add("move " + i); } }
            }
            sheet(out + w[0] + "-" + gun + (w.length > 2 ? "-" + w[2] : "") + ".png", c, n);
            return null;
        }));
        pool.shutdown(); for (var j : jobs) j.get();
    }
}
