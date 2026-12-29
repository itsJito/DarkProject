package rpg.render;

import astratto.bridge.AstrattoNative;
import astratto.math.Mat4;
import java.awt.image.BufferedImage;
import java.util.*;
import rpg.actor.*;

/** Chris: a punch as a film strip, off the rig, in two seconds flat. Rows: side on, over the shoulder. */
public class FightStudio {
    static final int W = 300, H = 300; static final float P = Body.PX;
    static class Man {
        final Actor a; final Rig rig = new Rig(); final Rig.State st = new Rig.State(); final CharModel body;
        Man(int id, int top, float z, float yaw) { a = new Actor(id, "Studio", 1); Appearance l = new Appearance(); l.top = 5; l.topColor = top; l.bottomColor = 9; l.shoes = 10; l.shoesColor = 23; a.look = l; body = CharModel.build(Skin.paint(l, null)); a.grounded = true; a.sheathed = true; a.z = z; a.yaw = a.aimYaw = yaw; }
        Mat4 root() { return new Mat4().identity().translate(a.x, a.y, a.z).rotateY(a.yaw).scale(P, P, P); }
        void put(int i, float x, float y, float z) { float[] o = new float[3]; root().transformPoint(x, y, z, o); System.arraycopy(o, 0, a.posePts, i * 3, 3); }
        void pose(double t) {
            rig.pose(a, st, 1f / 60, t, false); if (a.posePts == null) a.posePts = new float[AstrattoNative.RD_PARTICLES * 3];
            float[] tm = rig.seg[CharModel.Seg.TORSO.ordinal()], hm = rig.seg[CharModel.Seg.HEAD.ordinal()]; put(AstrattoNative.RD_PELVIS, tm[12], tm[13], tm[14]); put(AstrattoNative.RD_NECK, hm[12], hm[13], hm[14]); put(AstrattoNative.RD_HEAD, hm[12] + hm[4] * 5, hm[13] + hm[5] * 5, hm[14] + hm[6] * 5);
            for (int k = 0; k < 2; k++) { float[] lo = rig.seg[(k == 0 ? CharModel.Seg.R_ARM_LO : CharModel.Seg.L_ARM_LO).ordinal()]; int s = k == 0 ? AstrattoNative.RD_R_SHOULDER : AstrattoNative.RD_L_SHOULDER; float[] up = rig.seg[(k == 0 ? CharModel.Seg.R_ARM_UP : CharModel.Seg.L_ARM_UP).ordinal()]; put(s, up[12], up[13], up[14]); put(s + 1, lo[12], lo[13], lo[14]); put(s + 2, rig.hand[k][0], rig.hand[k][1], rig.hand[k][2]); }
            a.poseX = a.x; a.poseY = a.y; a.poseZ = a.z; a.poseYaw = a.yaw; a.poseAt = t;
        }
    }
    static BufferedImage draw(Man[] men, float[] eye, float[] at, float zoom) {
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); float[] zb = new float[W * H]; Arrays.fill(zb, 1e9f);
        float[] f = {at[0] - eye[0], at[1] - eye[1], at[2] - eye[2]}; float l = (float) Math.sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]); for (int i = 0; i < 3; i++) f[i] /= l;
        float rl = (float) Math.hypot(f[0], f[2]); float[] r = {-f[2] / rl, 0, f[0] / rl}, u = {r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) { float dy = f[1] - u[1] * (y - H / 2f) / zoom; im.setRGB(x, y, dy < -.02f && eye[1] / -dy < 30 ? ((int) Math.floor(eye[0] + eye[1] / -dy * (f[0] + r[0] * (x - W / 2f) / zoom - u[0] * (y - H / 2f) / zoom)) + (int) Math.floor(eye[2] + eye[1] / -dy * (f[2] + r[2] * (x - W / 2f) / zoom - u[2] * (y - H / 2f) / zoom)) & 1) == 0 ? 0x8a8d90 : 0x7e8184 : 0xb9c4cc); }
        for (Man n : men) for (CharModel.Seg s : CharModel.Seg.values()) { Mat4 sg = new Mat4(); System.arraycopy(n.rig.seg[s.ordinal()], 0, sg.m, 0, 16); Mat4 m = n.root().mul(sg); for (float[] v : new float[][]{n.body.base[s.ordinal()], n.body.outer[s.ordinal()]}) tris(im, zb, v, m.m, eye, f, r, u, zoom); }
        return im;
    }
    static void tris(BufferedImage im, float[] zb, float[] v, float[] m, float[] e, float[] f, float[] r, float[] u, float k) {
        if (v == null) return; float[][] p = new float[3][3];
        for (int i = 0; i + 30 <= v.length; i += 30) {
            if (v[i + 6] < .5f) continue; boolean cut = false;
            for (int c = 0; c < 3; c++) { float x = v[i + c * 10], y = v[i + c * 10 + 1], z = v[i + c * 10 + 2], wx = m[0] * x + m[4] * y + m[8] * z + m[12] - e[0], wy = m[1] * x + m[5] * y + m[9] * z + m[13] - e[1], wz = m[2] * x + m[6] * y + m[10] * z + m[14] - e[2], d = wx * f[0] + wy * f[1] + wz * f[2]; if (d < .05f) cut = true; p[c][0] = W / 2f + (wx * r[0] + wy * r[1] + wz * r[2]) / d * k; p[c][1] = H / 2f - (wx * u[0] + wy * u[1] + wz * u[2]) / d * k; p[c][2] = d; }
            if (cut) continue;
            float nx = m[0] * v[i + 7] + m[4] * v[i + 8] + m[8] * v[i + 9], ny = m[1] * v[i + 7] + m[5] * v[i + 8] + m[9] * v[i + 9], nz = m[2] * v[i + 7] + m[6] * v[i + 8] + m[10] * v[i + 9], nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-6f, lit = .5f + .5f * Math.max(0, (nx * .55f + ny * .75f - nz * .2f) / nl);
            int col = (int) Math.min(255, v[i + 3] * lit * 255) << 16 | (int) Math.min(255, v[i + 4] * lit * 255) << 8 | (int) Math.min(255, v[i + 5] * lit * 255);
            float den = (p[1][1] - p[2][1]) * (p[0][0] - p[2][0]) + (p[2][0] - p[1][0]) * (p[0][1] - p[2][1]); if (Math.abs(den) < 1e-6) continue;
            int x0 = Math.max(0, (int) Math.min(p[0][0], Math.min(p[1][0], p[2][0]))), x1 = Math.min(W - 1, (int) Math.max(p[0][0], Math.max(p[1][0], p[2][0])) + 1), y0 = Math.max(0, (int) Math.min(p[0][1], Math.min(p[1][1], p[2][1]))), y1 = Math.min(H - 1, (int) Math.max(p[0][1], Math.max(p[1][1], p[2][1])) + 1);
            for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) { float a = ((p[1][1] - p[2][1]) * (x + .5f - p[2][0]) + (p[2][0] - p[1][0]) * (y + .5f - p[2][1])) / den, b = ((p[2][1] - p[0][1]) * (x + .5f - p[2][0]) + (p[0][0] - p[2][0]) * (y + .5f - p[2][1])) / den, c = 1 - a - b; if (a < -.002 || b < -.002 || c < -.002) continue; float d = a * p[0][2] + b * p[1][2] + c * p[2][2]; if (d < zb[y * W + x]) { zb[y * W + x] = d; im.setRGB(x, y, col); } }
        }
    }
    /** out, then "jab:1.15,overhand:1.3:guard" */
    public static void main(String[] x) throws Exception {
        for (String what : x[1].split(",")) {
            String[] w = what.split(":"); float d = w.length > 1 ? Float.parseFloat(w[1]) : 1.15f; Man a = new Man(7, 21, 0, 0), v = new Man(8, 3, -d, (float) Math.PI); dark.melee.Spar s = new dark.melee.Spar(a.a, v.a); s.guard = w.length > 2 && w[2].equals("guard"); double t = 10; int step = 3;
            for (int i = 0; i < 60; i++) { s.step(1 / 60f); t += 1 / 60.0; a.pose(t); v.pose(t); }
            List<BufferedImage[]> c = new ArrayList<>(); List<String> n = new ArrayList<>(); s.swing(w[0]); double t0 = t; boolean was = false;
            for (int i = 0; i < 84 && c.size() < 14; i++) {
                s.step(1 / 60f); t += 1 / 60.0; a.pose(t); v.pose(t); boolean hit = s.hitAt >= 0 && !was; was |= hit;
                if (i % (i > 26 ? 9 : step) == 0 || hit) { float mz = -d / 2; c.add(new BufferedImage[]{draw(new Man[]{a, v}, new float[]{3.1f, 1.35f, mz - .1f}, new float[]{0, .98f, mz - .1f}, 370), draw(new Man[]{a, v}, new float[]{2.4f, 1.9f, .7f}, new float[]{0, 1.2f, mz}, 330)}); n.add(Math.round((t - t0) * 1000) + (hit ? " HIT" : "")); }
            }
            BufferedImage out = new BufferedImage(W * 7, H * 4, BufferedImage.TYPE_INT_RGB); var g = out.createGraphics(); g.setFont(g.getFont().deriveFont(18f));
            for (int i = 0; i < c.size(); i++) for (int r = 0; r < 2; r++) { g.drawImage(c.get(i)[r], i % 7 * W, (i / 7 * 2 + r) * H, null); g.setColor(java.awt.Color.BLACK); if (r == 0) g.drawString(n.get(i), i % 7 * W + 6, (i / 7 * 2) * H + 20); }
            javax.imageio.ImageIO.write(out, "png", new java.io.File(x[0] + "/" + w[0] + (s.guard ? "-guard" : "") + ".png")); System.out.println(s.said);
        }
    }
}
