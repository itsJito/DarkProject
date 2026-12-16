package dark.world;

import java.awt.image.BufferedImage;
import java.io.File;
import rpg.world.Blocks;

/** Draws DevCity's layout from above into a PNG (no engine): each column's top block, buildings shaded by height, places labelled. */
public final class Survey {
    public static void main(String[] args) throws Exception {
        long t = System.nanoTime();
        byte[] c = DevCity.cells();
        System.out.printf("laid out in %.2fs, %d places%n", (System.nanoTime() - t) / 1e9, DevCity.PLACES.size());
        int S = DevCity.S, H = DevCity.H, k = 2;
        BufferedImage img = new BufferedImage(S * k, S * k, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < S; x++) for (int z = 0; z < S; z++) {
            int top = 0, y = H - 1;
            for (; y >= 0; y--) { top = c[(x * S + z) * H + y] & 0xFF; if (top != 0) break; }
            int rgb = colour(top);
            float shade = Math.min(1.4f, 0.75f + (y - DevCity.FLOOR) * 0.02f);
            int r = Math.min(255, (int) ((rgb >> 16 & 255) * shade)), g = Math.min(255, (int) ((rgb >> 8 & 255) * shade)), b = Math.min(255, (int) ((rgb & 255) * shade));
            for (int i = 0; i < k; i++) for (int j = 0; j < k; j++) img.setRGB(x * k + i, z * k + j, r << 16 | g << 8 | b);
        }
        var g2 = img.createGraphics();
        g2.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 10));
        for (var p : DevCity.PLACES) {
            if (p.use == DevCity.Use.SHOP || p.use == DevCity.Use.OFFICE) continue;
            g2.setColor(java.awt.Color.RED);
            for (var d : p.doors) for (int[] cell : d.cells()) g2.fillRect(cell[0] * k, cell[1] * k, k, k);
            g2.setColor(java.awt.Color.YELLOW);
            if (p.use != DevCity.Use.UNIT && p.use != DevCity.Use.HOME) g2.drawString(p.name, p.x0 * k + 2, p.z0 * k + 12);
            g2.setColor(java.awt.Color.CYAN);
            for (var pt : p.points.values()) g2.fillRect((int) (pt[0] * k) - 1, (int) (pt[2] * k) - 1, 3, 3);
        }
        g2.setColor(java.awt.Color.MAGENTA);
        g2.fillOval((int) (DevCity.spawnX * k) - 4, (int) (DevCity.spawnZ * k) - 4, 8, 8);
        File out = new File(args.length > 0 ? args[0] : "build/devcity-survey.png");
        out.getAbsoluteFile().getParentFile().mkdirs();
        javax.imageio.ImageIO.write(img, "png", out);
        System.out.println("survey: " + out.getAbsolutePath());
    }
    static int colour(int b) {
        return switch (b) {
            case Blocks.GRASS -> 0x4E8A34; case Blocks.ASPHALT -> 0x3C3E44; case Blocks.SIDEWALK -> 0xB4B2AC; case Blocks.LINE_X, Blocks.LINE_Z -> 0xE8C24A;
            case Blocks.CROSSWALK -> 0xE6E6E0; case Blocks.WATER -> 0x3A6EB0; case Blocks.GRAVEL -> 0x8E8A84; case Blocks.LAMP -> 0xFFF2A0;
            case Blocks.OAK_LEAVES, Blocks.LEAVES, Blocks.PINE_LEAVES, Blocks.HEDGE -> 0x2E6A22; case Blocks.FLAGSTONE -> 0xA09A8C; case Blocks.SAND -> 0xD8C080;
            case Blocks.PODZOL -> 0x5A4A30; case Blocks.DRY_GRASS -> 0x9AA050; case Blocks.CONCRETE -> 0xC9C3B8; case Blocks.BRICK -> 0x9E4A36; case Blocks.IRON_BLOCK -> 0x8A8E94;
            default -> 0x9A8A7A;
        };
    }
}
