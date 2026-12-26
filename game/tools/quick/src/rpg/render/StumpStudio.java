package rpg.render;
import java.awt.image.BufferedImage;
import java.util.*;
import rpg.actor.*;
/** Adam: the torn ends without the game. Top row from below and in front, bottom row the half that came off, then a burnt one. */
public class StumpStudio {
    public static void main(String[] a) throws Exception {
        int W = WoundStudio.W, H = WoundStudio.H; CharModel.Seg[] segs = {CharModel.Seg.R_ARM_UP, CharModel.Seg.L_ARM_UP, CharModel.Seg.R_LEG_UP, CharModel.Seg.HEAD};
        BufferedImage out = new BufferedImage(W * 4, H * 3, BufferedImage.TYPE_INT_RGB);
        for (int c = 0; c < 4; c++) for (int row = 0; row < 3; row++) {
            Appearance look = new Appearance(); look.top = 5; look.topColor = 3; look.bottom = 0; look.bottomColor = 9; look.shoes = 10; if (c == 1) look.bare = Appearance.BARE_TOP;
            long n0 = System.nanoTime(); Skin s = Skin.paint(look, null); CharModel m = CharModel.build(s); long n1 = System.nanoTime(); m.tear(s, segs[c], row == 2); long n2 = System.nanoTime();
            BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); float[] zb = new float[W * H]; Arrays.fill(zb, 1e9f); int l = row == 1 ? 2 : 0, quads = 0;
            for (int k = 0; k < 2; k++) { float[] v = m.torn[l + k][segs[c].ordinal()].clone(); quads += v.length / 60;
                // tipped over so you look into the end of it
                float up = (segs[c] == CharModel.Seg.HEAD ? 1 : -1) * (row == 1 ? -1 : 1), t = up * -.95f, ct = (float) Math.cos(t), st = (float) Math.sin(t), mid = segs[c] == CharModel.Seg.HEAD ? 0 : Stump.at(segs[c]);
                for (int i = 0; i < v.length; i += 10) for (int o : new int[]{0, 7}) { float y = v[i + o + 1] - (o == 0 ? mid : 0), z = v[i + o + 2]; v[i + o + 1] = y * ct - z * st; v[i + o + 2] = y * st + z * ct; if (o == 0) { v[i] *= 1.7f; v[i + 1] *= 1.7f; v[i + 2] *= 1.7f; } }
                WoundStudio.draw(im, zb, v, 0); }
            out.getGraphics().drawImage(im, c * W, row * H, null); System.out.printf("%s %d: %d quads, %.1f ms%n", segs[c], row, quads, (n2 - n1) / 1e6);
        }
        javax.imageio.ImageIO.write(out, "png", new java.io.File(a[0]));
    }
}
