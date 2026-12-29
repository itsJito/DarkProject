package rpg.render;

import astratto.voxel.VoxModel;
import rpg.actor.Apparel;
import rpg.item.ItemDef;

/** Clothes folded up and rounds in their box, so nobody's carryin' a sack of brown lumps no more. */
public final class Folded {
    private Folded() {}
    private static int c(int rgb) { return ItemModels.mat(rgb); }
    private static int sh(int c, float f) { return ItemModels.sh(c, f); }

    public static ItemModels.Model of(ItemDef d) {
        String sku = dark.item.CityItems.garmentSku(d);
        if (sku != null) { var s = Apparel.named(sku); return s == null ? shirt(d.color, sh2(d.color), false) : garment(s); }
        return switch (d.id) {
            case "story_envelope" -> envelope(); case "story_price" -> price(); case "story_stamp" -> stamp(); case "story_clipboard" -> clipboard(); case "story_lei" -> lei(); case "story_brickle" -> brickle();
            case "pistol_ammo" -> rounds(0x2F5D8C, 0xC9A24A, 4); case "magnum_ammo" -> rounds(0x7A4A22, 0xD9B25A, 5); case "smg_ammo" -> rounds(0x3B6B52, 0xC9A24A, 4);
            case "shotgun_shells" -> rounds(0x2B2E33, 0xB5342C, 5); case "rifle_ammo" -> rounds(0x59612F, 0xC58A45, 7); case "small_rifle_ammo" -> rounds(0x66707C, 0xC58A45, 6);
            case "tactical_rifle_ammo" -> rounds(0x23262B, 0xC58A45, 7); case "sniper_rifle_ammo" -> rounds(0x8A7A55, 0xD9B25A, 9); case "machine_gun_ammo" -> rounds(0x3D4A2A, 0xC58A45, 8); default -> null;
        };
    }
    private static int sh2(int rgb) { return ((rgb >> 16 & 255) * 3 / 4) << 16 | ((rgb >> 8 & 255) * 3 / 4) << 8 | (rgb & 255) * 3 / 4; }
    private static ItemModels.Model done(VoxModel m) { return new ItemModels.Model(m, m.sx / 2f, 0, m.sz / 2f); }

    /** What they give you at the desk: a manila envelope with a red stamp on it. */
    private static ItemModels.Model envelope() {
        VoxModel m = new VoxModel(20, 14, 2); int paper = c(0xD9B779), edge = sh(paper, .78f), red = c(0xA8322A);
        m.box(0, 0, 0, 19, 13, 1, paper); m.box(0, 0, 0, 19, 0, 1, edge); m.box(0, 13, 0, 19, 13, 1, edge); m.box(0, 0, 0, 0, 13, 1, edge); m.box(19, 0, 0, 19, 13, 1, edge);
        for (int i = 0; i < 10; i++) { int y = 12 - i * 6 / 10; for (int z = 0; z < 2; z++) { m.set(i, y, z, edge); m.set(19 - i, y, z, edge); } }
        for (int z = 0; z < 2; z++) m.box(13, 2, z, 16, 4, z, red); return done(m);
    }
    /** The thing she won't stop hitting the desk with. */
    private static ItemModels.Model stamp() {
        VoxModel m = new VoxModel(9, 11, 7); int wood = c(0x7A4A28), red = c(0xA8322A), dark = c(0x26221F); m.box(0, 0, 0, 8, 1, 6, red); m.box(0, 2, 0, 8, 3, 6, dark); m.box(3, 4, 2, 5, 8, 4, wood); m.box(2, 8, 1, 6, 10, 5, sh(wood, 1.15f)); return done(m);
    }
    private static ItemModels.Model clipboard() { VoxModel m = new VoxModel(13, 18, 3); int wood = c(0x8A5A33), paper = c(0xF3EFE4), ink = c(0x4A4F57), clip = ItemModels.metal(0xB9BEC6); m.box(0, 0, 0, 12, 17, 0, wood); m.box(1, 1, 1, 11, 15, 1, paper); m.box(4, 15, 1, 8, 17, 2, clip); for (int y = 3; y < 14; y += 2) m.box(2, y, 1, y % 4 == 3 ? 10 : 8, y, 1, ink); return done(m); }
    /** The phone everybody starts with. Lit up, so you know it works. */
    private static ItemModels.Model brickle() { VoxModel m = new VoxModel(7, 16, 4); int body = c(0x50565E), dark = c(0x34383E), screen = c(0x8FC7F2), key = c(0xD8DDE2); m.box(0, 0, 0, 6, 13, 3, body); m.box(5, 14, 1, 6, 15, 2, dark); m.box(1, 8, 0, 5, 12, 0, screen); for (int y = 1; y < 7; y += 2) for (int x = 1; x < 6; x += 2) m.box(x, y, 0, x, y, 0, key); return done(m); }
    /** Nobody's neck in it yet. */
    private static ItemModels.Model lei() { VoxModel m = new VoxModel(17, 21, 3); int[] f = {c(0xF2628F), c(0xFFF3E6), c(0xF7C23C)}; for (int i = 0; i < 30; i++) { double q = i * Math.PI * 2 / 30; int x = 8 + (int) Math.round(6.6 * Math.sin(q)), y = 10 + (int) Math.round(8.6 * Math.cos(q)); m.box(x - 1, y - 1, 0, x + 1, y + 1, 2, f[i % 3]); } return done(m); }
    /** Five dollars, on a card, for anybody reading along without the sound. */
    private static ItemModels.Model price() {
        VoxModel m = new VoxModel(17, 13, 2); int card = c(0xF3ECD8), ink = c(0x1D1B1A); m.box(0, 0, 0, 16, 12, 1, card); String[] art = {"..#....###", ".####..#..", "#.#....#..", ".###...##.", "..#.#....#", "####...#.#", "..#.....#."};
        for (int r = 0; r < 7; r++) for (int i = 0; i < 10; i++) if (art[r].charAt(i) == '#') { m.set(3 + i, 9 - r, 0, ink); m.set(13 - i, 9 - r, 1, ink); } return done(m);
    }

    /** Flap up, tips showin'. */
    private static ItemModels.Model rounds(int box, int brass, int tall) {
        VoxModel m = new VoxModel(14, 9 + tall, 10); int b = c(box), tip = ItemModels.metal(brass), white = c(0xE6E1D4);
        m.box(0, 0, 0, 13, 7, 9, b); m.box(1, 7, 1, 12, 7, 8, sh(b, .55f)); m.box(0, 8, 0, 13, 7 + tall, 0, sh(b, .85f));
        m.box(2, 2, 9, 11, 5, 9, white); m.box(3, 3, 9, 7, 4, 9, tip); m.set(8, 3, 9, sh(tip, .8f)); m.box(0, 0, 9, 13, 0, 9, sh(b, .7f));
        for (int x = 1; x < 13; x += 3) for (int z = 2; z < 9; z += 3) { m.box(x, 7, z, x + 1, 5 + tall, z + 1, tip); m.set(x, 6 + tall, z, sh(tip, .8f)); }
        return done(m);
    }
    private static ItemModels.Model garment(Apparel.Style s) {
        return switch (s.position().category) {
            case TOPS -> shirt(s.rgb(), s.trim(), s.position() == Apparel.Position.LAYER); case BOTTOMS -> trousers(s.rgb(), s.trim());
            case FOOTWEAR -> s.position() == Apparel.Position.SOCKS ? socks(s.rgb(), s.trim()) : shoes(s.rgb(), s.trim(), s.accent());
            case HEADWEAR -> cap(s.rgb(), s.trim()); case MASKS -> mask(s.rgb(), s.trim()); case EYEWEAR -> glasses(s.rgb(), s.trim()); case JEWELRY -> chain(s.rgb()); case WATCHES -> watch(s.rgb(), s.accent());
        };
    }
    private static ItemModels.Model shirt(int rgb, int trim, boolean coat) {
        VoxModel m = new VoxModel(20, 22, 6); int a = c(rgb), t = c(trim), dark = sh(a, .72f);
        m.box(1, 0, 0, 18, 19, 3, sh(a, .85f)); m.box(1, 1, 4, 18, 19, 4, a); m.box(1, 0, 4, 18, 0, 4, dark); m.box(1, 18, 4, 3, 19, 4, 0); m.box(16, 18, 4, 18, 19, 4, 0);
        for (int y = 1; y < 17; y++) { m.set(4, y, 4, sh(a, .84f)); m.set(15, y, 4, sh(a, .84f)); }
        m.box(1, 9, 4, 18, 9, 4, sh(a, .9f)); m.box(0, 4, 0, 0, 16, 2, dark); m.box(19, 4, 0, 19, 16, 2, dark);
        m.box(7, 17, 4, 12, 20, 4, sh(a, .5f)); m.box(6, 17, 5, 7, 20, 5, t); m.box(12, 17, 5, 13, 20, 5, t); m.box(8, 16, 5, 11, 16, 5, t); m.box(6, 20, 1, 13, 21, 3, t);
        if (coat) { m.box(9, 0, 5, 10, 16, 5, dark); m.box(9, 1, 5, 9, 15, 5, ItemModels.metal(0xB8BEC6)); m.box(12, 3, 5, 16, 6, 5, sh(a, .9f)); m.box(3, 3, 5, 7, 6, 5, sh(a, .9f)); }
        return done(m);
    }
    private static ItemModels.Model trousers(int rgb, int trim) {
        VoxModel m = new VoxModel(18, 21, 7); int a = c(rgb), t = c(trim), dark = sh(a, .7f);
        m.box(1, 0, 0, 16, 19, 3, sh(a, .85f)); m.box(1, 0, 4, 16, 9, 6, a); m.box(1, 9, 6, 16, 9, 6, sh(a, 1.12f)); m.box(1, 10, 4, 16, 17, 4, a);
        m.box(1, 18, 0, 16, 20, 4, t); m.box(8, 10, 4, 8, 17, 4, dark); m.box(8, 18, 5, 9, 19, 5, ItemModels.metal(0xC2A25A)); for (int x : new int[]{3, 13}) m.box(x, 17, 5, x, 20, 5, dark);
        m.box(2, 12, 5, 5, 15, 5, sh(a, .88f)); m.box(11, 12, 5, 14, 15, 5, sh(a, .88f)); m.box(1, 4, 6, 16, 4, 6, sh(a, .9f));
        return done(m);
    }
    private static ItemModels.Model shoes(int rgb, int trim, int accent) {
        VoxModel m = new VoxModel(22, 14, 18); int a = c(rgb), t = c(trim), sole = c(accent == rgb ? sh2(rgb) : accent);
        for (int k = 0; k < 2; k++) { int z = k == 0 ? 11 : 1, x = k == 0 ? 0 : 3;
            m.box(x, 0, z, x + 17, 1, z + 5, sole); m.box(x, 2, z, x + 17, 5, z + 5, a); m.box(x + 15, 5, z, x + 17, 5, z + 5, 0); m.box(x + 17, 2, z, x + 17, 5, z, 0); m.box(x + 17, 2, z + 5, x + 17, 5, z + 5, 0);
            m.box(x, 6, z, x + 10, 7, z + 5, a); m.box(x, 8, z, x + 7, 10, z + 5, a); m.box(x + 1, 9, z + 1, x + 6, 10, z + 4, sh(a, .4f)); m.box(x, 4, z, x + 1, 10, z + 5, t);
            for (int i = 0; i < 3; i++) m.box(x + 8 + i * 2, 8 - i, z + 1, x + 8 + i * 2, 8 - i, z + 4, t); }
        return done(m);
    }
    private static ItemModels.Model socks(int rgb, int trim) {
        VoxModel m = new VoxModel(16, 16, 7); int a = c(rgb), t = c(trim);
        for (int k = 0; k < 2; k++) { int x = k * 5, z = k * 3; m.box(x, 0, z, x + 9, 4, z + 2, k == 0 ? sh(a, .8f) : a); m.box(x, 5, z, x + 4, 14, z + 2, k == 0 ? sh(a, .8f) : a); m.box(x, 12, z, x + 4, 13, z + 2, t); }
        return done(m);
    }
    private static ItemModels.Model cap(int rgb, int trim) {
        VoxModel m = new VoxModel(20, 12, 24); int a = c(rgb), t = c(trim);
        for (int x = 0; x < 20; x++) for (int y = 0; y < 11; y++) for (int z = 0; z < 18; z++) { float dx = (x - 9.5f) / 9f, dy = y / 10.5f, dz = (z - 8.5f) / 8.5f; if (dx * dx + dy * dy + dz * dz <= 1) m.set(x, y, z, y == 0 ? sh(a, .7f) : Math.abs(x - 9.5f) < 1 ? sh(a, .86f) : a); }
        for (int x = 3; x < 17; x++) for (int z = 16; z < 24; z++) if (Math.pow((x - 9.5) / 7, 2) + Math.pow((z - 16) / 7.5, 2) <= 1) m.set(x, 0, z, t);
        m.set(9, 11, 8, t); m.set(10, 11, 8, t); m.box(8, 3, 17, 11, 5, 17, t);
        return done(m);
    }
    private static ItemModels.Model mask(int rgb, int trim) {
        VoxModel m = new VoxModel(16, 18, 6); int a = c(rgb); m.box(1, 1, 0, 14, 16, 4, a); m.box(3, 0, 0, 12, 17, 4, a); m.box(3, 10, 5, 6, 12, 5, c(0x101114)); m.box(9, 10, 5, 12, 12, 5, c(0x101114)); m.box(4, 4, 5, 11, 4, 5, c(trim)); m.box(3, 10, 4, 6, 12, 4, c(0x101114)); m.box(9, 10, 4, 12, 12, 4, c(0x101114)); return done(m);
    }
    private static ItemModels.Model glasses(int rgb, int trim) {
        VoxModel m = new VoxModel(20, 8, 12); int f = c(rgb), l = c(0x1A2630); m.box(0, 0, 10, 8, 7, 11, f); m.box(11, 0, 10, 19, 7, 11, f); m.box(1, 1, 11, 7, 6, 11, l); m.box(12, 1, 11, 18, 6, 11, l); m.box(2, 5, 11, 3, 5, 11, c(0x8FB6D0)); m.box(13, 5, 11, 14, 5, 11, c(0x8FB6D0)); m.box(9, 5, 10, 10, 6, 10, c(trim)); m.box(0, 5, 0, 0, 6, 9, f); m.box(19, 5, 0, 19, 6, 9, f); return done(m);
    }
    private static ItemModels.Model chain(int rgb) {
        VoxModel m = new VoxModel(18, 20, 3); int g = ItemModels.metal(rgb); for (int i = 0; i < 44; i++) { double a = i * Math.PI * 2 / 44; int x = (int) Math.round(8.5 + Math.cos(a) * 7.5), y = (int) Math.round(11 + Math.sin(a) * 7.5); m.box(x, y, 0, x, y, 1, i % 2 == 0 ? g : sh(g, .75f)); } m.box(7, 0, 0, 10, 3, 2, g); m.box(8, 1, 2, 9, 2, 2, sh(g, 1.3f)); return done(m);
    }
    private static ItemModels.Model watch(int rgb, int accent) {
        VoxModel m = new VoxModel(10, 20, 4); int g = ItemModels.metal(rgb); for (int y = 0; y < 20; y++) m.box(2, y, 0, 7, y, 1, y % 2 == 0 ? g : sh(g, .78f)); m.box(0, 6, 0, 9, 13, 3, g); m.box(1, 7, 3, 8, 12, 3, c(accent)); m.box(4, 9, 3, 4, 12, 3, c(0xF4F4F0)); m.box(5, 9, 3, 7, 9, 3, c(0xF4F4F0)); return done(m);
    }
    /** The knife's picture. The one in the hand is too small to read in a cell. */
    public static VoxModel knife() {
        VoxModel m = new VoxModel(13, 44, 5); int grip = c(0x2A2E35), rib = c(0x59626E), steel = ItemModels.metal(0xB9C1CA), edge = ItemModels.metal(0xF4F7FA), bolt = ItemModels.metal(0x8B939D);
        for (int y = 0; y < 19; y++) { int bend = y < 4 ? 1 : 0, l = 3 - bend, r = 8 + (y > 5 && y < 13 && y % 4 < 2 ? 0 : 1) - bend; m.box(l, y, 0, r, y, 4, y % 4 == 1 && y > 3 && y < 15 ? rib : grip); }
        m.box(2, 19, 0, 10, 20, 4, bolt); m.set(5, 3, 4, bolt); m.set(5, 16, 4, bolt); m.set(6, 16, 4, bolt);
        for (int y = 21; y < 44; y++) { int back = y < 33 ? 4 : 4 + (y - 33) / 2, cut = y < 36 ? 9 : 9 - (y - 36) / 5; if (back > cut) back = cut; m.box(back, y, 1, cut, y, 3, steel); m.box(cut, y, 1, cut, y, 3, edge); if (y > 23 && y < 32) m.set(5, y, 3, sh(steel, .72f)); }
        return m;
    }
}
