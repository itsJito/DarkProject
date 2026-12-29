package rpg.render;

import astratto.voxel.VoxModel;

/** Simon: five drinks, five glasses. You should know what somebody's having from the other end of the bar. */
public final class Cocktails {
    private Cocktails() { }
    private static final int W = 17, C = 8;
    private static final int GLASS = ItemModels.mat(0xCFE2E8), RIM = ItemModels.mat(0xF2FAFC), ICE = ItemModels.mat(0xDDF1F6), SHINE = ItemModels.mat(0xFFFFFF);
    private static final int MINT = ItemModels.mat(0x3FA145), LEAF = ItemModels.mat(0x2C7A35), LIME = ItemModels.mat(0x7CC242), PITH = ItemModels.mat(0xE9F5C4), PINE = ItemModels.mat(0xF6C93A), RIND = ItemModels.mat(0xA9762B), CHERRY = ItemModels.mat(0xC8202F);

    /** Radius at each height, foot first. That's the whole glass. */
    private static final float[] TUMBLER = {4.1f, 4.2f, 4.3f, 4.4f, 4.5f, 4.6f, 4.7f, 4.8f, 4.8f};
    private static final float[] HURRICANE = {3.3f, 1.2f, 1.6f, 2.8f, 3.6f, 4.0f, 4.0f, 3.7f, 3.2f, 2.9f, 2.9f, 3.2f, 3.7f, 4.1f, 4.4f};
    private static final float[] BALLOON = {3.4f, 1.2f, 1.2f, 2.6f, 4.0f, 4.9f, 5.3f, 5.3f, 5.0f, 4.5f, 4.1f, 4.0f, 4.2f};
    private static final float[] HIGHBALL = {3.5f, 3.5f, 3.5f, 3.5f, 3.5f, 3.5f, 3.5f, 3.5f, 3.5f, 3.5f, 3.5f, 3.5f, 3.5f, 3.5f, 3.5f};
    private static final float[] COUPE = {3.6f, 1.0f, .6f, .6f, .6f, .6f, 1.4f, 3.6f, 5.2f, 5.9f, 6.1f};

    public static ItemModels.Model of(String id) {
        boolean empty = id.endsWith("_empty"); String d = empty ? id.substring(0, id.length() - 6) : id;
        return switch (d) { case "mai_tai" -> maiTai(empty); case "blue_paradiso" -> blueParadiso(empty); case "lava_flow" -> lavaFlow(empty); case "mojito" -> mojito(empty); case "daiquiri" -> daiquiri(empty); case "bar_shaker" -> shaker(); case "bar_cloth" -> cloth(); default -> null; };
    }
    private static ItemModels.Model shaker() {
        VoxModel m = new VoxModel(W, 16, W); int steel = ItemModels.metal(0xC6CBD2), dark = ItemModels.metal(0x9AA1AA); float[] r = {2.6f, 2.8f, 2.9f, 3, 3.1f, 3.2f, 3.3f, 3.4f, 3.5f, 3.5f, 3.2f, 2.8f, 2.2f, 1.6f, 1.6f, 1.4f};
        for (int y = 0; y < 16; y++) for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (Math.sqrt(x * x + z * z) <= r[y] + .3) dot(m, x, y, z, y == 9 || y == 12 ? dark : steel); return done(m);
    }
    private static ItemModels.Model cloth() {
        VoxModel m = new VoxModel(W, 3, W); int a = ItemModels.mat(0xEDE9DD), b = ItemModels.mat(0x4C86B8);
        for (int x = -6; x <= 6; x++) for (int z = -4; z <= 4; z++) dot(m, x, (int) Math.round(.9 + .9 * Math.sin(x * .9 + z * .5)), z, Math.abs(x) == 5 ? b : a); return done(m);
    }

    private interface Fill { int at(int x, int y, int z, double turn); }
    /** Glass outside, drink inside up to fill, and the wall takes its colour from what's behind it. */
    private static VoxModel glass(float[] shape, int bowl, int fill, int tall, boolean empty, Fill drink) {
        VoxModel m = new VoxModel(W, tall, W); int top = shape.length - 1;
        for (int y = 0; y <= top; y++) for (int x = -C; x <= C; x++) for (int z = -C; z <= C; z++) {
            double r = Math.sqrt(x * x + z * z); if (r > shape[y] + .3) continue; double turn = Math.atan2(z, x); boolean wall = r > shape[y] - .8 || y > bowl && r > shape[y - 1] - .2;
            int c; float lit = 1 - .1f * Math.clamp((x - z) / Math.max(1, shape[y]), -1, 1);
            if (y < bowl) c = ItemModels.sh(GLASS, y == 0 && wall ? 1.05f : .92f * lit);
            else if (y == top) c = wall ? RIM : 0;
            else if (y <= fill && !empty) c = ItemModels.sh(drink.at(x, y, z, turn), wall ? 1.06f * lit : 1);
            else c = !wall ? 0 : empty && y == bowl ? ItemModels.sh(drink.at(x, y, z, turn), 1.15f) : ItemModels.sh(GLASS, lit);   // the last drop never comes out
            if (c != 0) m.set(C + x, y, C + z, c);
        }
        // one streak of light down it, or it's a painted tin
        for (int y = bowl + 1; y < top; y++) { int r = Math.round(shape[y] * .707f); if (y % 5 != 4) m.set(C - r, y, C - r, SHINE); }
        return m;
    }
    private static void dot(VoxModel m, int x, int y, int z, int c) { m.set(C + x, y, C + z, c); }
    private static void ice(VoxModel m, int x, int y, int z) { for (int i = 0; i < 8; i++) dot(m, x + (i & 1), y + (i >> 1 & 1), z + (i >> 2), i == 2 ? SHINE : ItemModels.sh(ICE, i % 3 == 0 ? .94f : 1)); }
    /** A wheel of lime stood on the rim, flat side to the front and the back. */
    private static void wheel(VoxModel m, int x, int y, int z, int r) {
        for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) { double d = Math.sqrt(a * a + b * b); if (d > r + .3) continue; int c = d > r - .7 ? LIME : a == 0 || b == 0 || Math.abs(a) == Math.abs(b) ? PITH : ItemModels.mat(0xB4DC63); dot(m, x + a, y + b, z, c); }
    }
    private static void mint(VoxModel m, int x, int y, int z) {
        int[][] l = {{0, 0, 0}, {-1, 1, 0}, {1, 1, 0}, {0, 1, 1}, {0, 1, -1}, {-2, 2, 0}, {2, 2, 1}, {0, 2, 0}, {-1, 2, 1}, {1, 2, -1}, {0, 3, 0}, {-1, 3, -1}, {1, 3, 1}, {0, 4, 0}};
        for (int[] p : l) dot(m, x + p[0], y + p[1], z + p[2], (p[0] + p[1] + p[2] & 1) == 0 ? MINT : LEAF);
    }
    private static void straw(VoxModel m, int x, int y0, int y1, int z, int c) { for (int y = y0; y <= y1; y++) dot(m, x + (y - y0) / 5, y, z, y % 3 == 0 ? RIM : c); }
    private static void pineapple(VoxModel m, int x, int y, int z) {
        for (int a = 0; a < 5; a++) for (int b = 0; b <= a; b++) { int c = a == 4 ? RIND : (a + b) % 3 == 0 ? ItemModels.sh(PINE, .9f) : PINE; dot(m, x + b - a / 2, y + a, z, c); dot(m, x + b - a / 2, y + a, z + 1, ItemModels.sh(c, .93f)); }
        for (int k = -1; k <= 1; k++) for (int h = 0; h < 3 - Math.abs(k); h++) dot(m, x + k * (1 + h / 2), y + 5 + h, z, h == 1 ? MINT : LEAF);
    }

    /** Short and brown, with the dark rum sat on top. */
    private static ItemModels.Model maiTai(boolean e) {
        int gold = ItemModels.mat(0xE8902A), amber = ItemModels.mat(0xD06A1E), rum = ItemModels.mat(0x6B2812);
        var m = glass(TUMBLER, 1, 7, 17, e, (x, y, z, t) -> y >= 6 ? rum : y == 5 ? Math.sin(t * 5) > 0 ? rum : amber : y >= 3 ? amber : gold); if (e) return done(m);
        ice(m, -2, 7, -1); ice(m, 1, 7, 1); ice(m, 1, 6, -3); mint(m, -2, 9, 2); wheel(m, 3, 9, -1, 2); dot(m, 0, 9, 2, CHERRY); dot(m, 1, 9, 2, CHERRY); dot(m, 0, 10, 2, ItemModels.sh(CHERRY, 1.25f)); return done(m);
    }
    /** Swimming pool in a curvy glass. Pineapple and a brolly, or they send it back. */
    private static ItemModels.Model blueParadiso(boolean e) {
        int deep = ItemModels.mat(0x0E58C8), blue = ItemModels.mat(0x1787EA), pale = ItemModels.mat(0x35B9F2);
        var m = glass(HURRICANE, 3, 13, 24, e, (x, y, z, t) -> y < 6 ? deep : y < 7 ? Math.sin(t * 4) > 0 ? deep : blue : y < 11 ? blue : pale); if (e) return done(m);
        ice(m, -2, 13, -1); ice(m, 0, 13, 1); pineapple(m, 4, 13, 0); dot(m, 2, 15, 2, CHERRY); dot(m, 3, 15, 2, CHERRY);
        int pink = ItemModels.mat(0xF0468C), light = ItemModels.mat(0xFFC2DA); for (int y = 13; y < 20; y++) dot(m, -3, y, 0, ItemModels.mat(0xD9B27A));
        for (int k = 0; k < 3; k++) for (int x = -4 + k; x <= 4 - k; x++) for (int z = -4 + k; z <= 4 - k; z++) if (x * x + z * z <= (4.3 - k * 1.4) * (4.3 - k * 1.4)) dot(m, -3 + x, 19 + k, z, (int) Math.floor((Math.atan2(z, x) + Math.PI) / (Math.PI / 4)) % 2 == 0 ? pink : light);
        return done(m);
    }
    /** White, with the strawberry crawling up the inside. */
    private static ItemModels.Model lavaFlow(boolean e) {
        int red = ItemModels.mat(0xD9263A), hot = ItemModels.mat(0xF0563F), cream = ItemModels.mat(0xFFF3DC);
        var m = glass(BALLOON, 3, 11, 20, e, (x, y, z, t) -> { double up = 6 + 3.2 * Math.sin(t * 3 + .6) + 1.2 * Math.sin(t * 7); return y < up - 1 ? red : y < up ? hot : cream; }); if (e) return done(m);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (x * x + z * z < 11) dot(m, x, 12, z, (x + 2 * z) % 5 == 0 ? ItemModels.sh(cream, .95f) : cream); for (int[] p : new int[][]{{-1, 0}, {0, 1}, {1, 1}, {0, -1}}) dot(m, p[0], 12, p[1], hot);
        straw(m, -2, 12, 18, -1, red); float[] w = {.4f, 1.1f, 1.7f, 2.3f, 2.3f, 1.6f}; for (int y = 0; y < 6; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (Math.sqrt(x * x + z * z) <= w[y]) dot(m, 4 + x, 10 + y, z, y > 0 && y < 5 && Math.floorMod(x * 2 + y * 3 + z * 5, 11) == 0 ? ItemModels.mat(0xFFD98A) : ItemModels.sh(CHERRY, .92f + y * .05f));
        for (int[] p : new int[][]{{0, 0}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}}) dot(m, 4 + p[0], 16, p[1], p[0] == 0 ? MINT : LEAF); dot(m, 4, 17, 0, LEAF); return done(m);
    }
    /** Tall, clear and full of hedge. */
    private static ItemModels.Model mojito(boolean e) {
        int pale = ItemModels.mat(0xD3EDB4), green = ItemModels.mat(0xB2DD8C), cube = ItemModels.mat(0xEEFAE6);
        var m = glass(HIGHBALL, 1, 13, 23, e, (x, y, z, t) -> { int k = Math.floorMod((int) Math.floor(t * 3) + y / 3 * 2, 5); return y < 5 && Math.sin(t * 6 + y * 2.1) > .45 ? MINT : y > 3 && k == 0 ? cube : y > 2 && y < 12 && Math.sin(t * 4 - y * 1.3) > .9 ? LEAF : y < 6 ? green : pale; }); if (e) return done(m);
        for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++) if (x * x + y * y <= 5) for (int z : new int[]{3, -3}) dot(m, x, 8 + y, z, x * x + y * y > 3 ? LIME : x == 0 || y == 0 ? PITH : ItemModels.mat(0xB4DC63));
        ice(m, -2, 13, -2); ice(m, 0, 13, 0); mint(m, 1, 15, -1); mint(m, -1, 14, 1); straw(m, 2, 14, 22, 2, ItemModels.mat(0x2B2F33)); return done(m);
    }
    /** Up, on a stem, no ice. For people with opinions. */
    private static ItemModels.Model daiquiri(boolean e) {
        int lime = ItemModels.mat(0xE4EFA0), foam = ItemModels.mat(0xF8FAD9);
        var m = glass(COUPE, 7, 9, 17, e, (x, y, z, t) -> y == 9 ? foam : lime); if (e) return done(m); wheel(m, 4, 12, 0, 3); return done(m);
    }
    private static ItemModels.Model done(VoxModel m) { return new ItemModels.Model(m, W / 2f, 0, W / 2f); }
}
