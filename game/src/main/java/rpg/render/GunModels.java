package rpg.render;

import astratto.voxel.VoxModel;

/**
 * (DarkProject) Firearm models built from a short description: each gun class has its own silhouette (a pistol's slide,
 * a revolver's cylinder, a shotgun's pump or twin barrels, a rifle's handguard and magazine, a sniper's long barrel and
 * scope, a machine gun's drum, carry handle and bipod) and the attachments and finish of the individual gun show on it
 * (an optic on the receiver, a suppressor at the muzzle, a laser under the barrel; a colour or a camouflage pattern).
 * <p>Axes as every held item: y along the gun toward the muzzle, x across it, z downward from the top (z 0 is the top of
 * an optic); the grip point is where the hand holds the pistol grip.
 */
public final class GunModels {
    private GunModels() {}

    /** Stock shapes. */
    public static final int STOCK_NONE = 0, STOCK_WOOD = 1, STOCK_SOLID = 2, STOCK_FRAME = 3;
    /** Feed shapes. */
    public static final int FEED_NONE = 0, FEED_BOX = 1, FEED_CURVED = 2, FEED_DRUM = 3, FEED_TUBE = 4, FEED_CYLINDER = 5, FEED_TWIN_TUBE = 6;

    /**
     * What a gun looks like: whether it is a handgun, the receiver's length, the barrel's, its stock and feed, whether it
     * has a pump, twin barrels, a carry handle, a bipod or a built-in scope; its metal and furniture colours; the
     * attachments fitted ("reddot" or "scope" optic, suppressor, laser) and the finish (a colour, or camouflage).
     */
    public record Spec(boolean handgun, int receiver, int barrel, int stock, int feed, int feedLen, boolean pump, boolean twin,
                       boolean handle, boolean bipod, boolean builtInScope, int metal, int furniture,
                       String optic, boolean suppressor, boolean laser, int finish, boolean camo) {}

    public static ItemModels.Model build(Spec s) {
        int top = 3;                              // room for an optic above the receiver
        int muzzleExtra = s.suppressor() ? (s.handgun() ? 9 : 12) : 0;
        int stockLen = s.handgun() ? 0 : switch (s.stock()) { case STOCK_NONE -> 4; case STOCK_FRAME -> 14; default -> 18; };
        int len = stockLen + s.receiver() + s.barrel() + muzzleExtra + 1;
        VoxModel m = new VoxModel(8, len, 22);
        int body = s.finish() >= 0 ? s.finish() : s.metal();
        int magEdge = ItemModels.mat(0x34373D);
        int dark = ItemModels.mat(0x1A1C20), steel = ItemModels.mat(0x5A5E66), glass = ItemModels.mat(0x6E9AC0), red = ItemModels.mat(0xE02020);
        int furn = ItemModels.mat(s.furniture());
        java.util.function.IntBinaryOperator paint = (y, z) -> {
            if (s.camo()) {
                int h = ((y / 3) * 31 + (z / 2) * 17) % 5;
                return ItemModels.mat(h == 0 ? 0x3E4A2A : h == 1 ? 0x5C5236 : h == 2 ? 0x2C3420 : h == 3 ? 0x6A6A48 : 0x46502E);
            }
            return ItemModels.mat(((y + z) % 7 == 0) ? shade(body, 1.15f) : body);
        };
        int gx = 4, gy, gz;
        if (s.handgun()) {
            int r = s.receiver();
            // the frame and slide (a revolver's frame with a cylinder bulging at its front)
            for (int y = 0; y < r; y++) for (int x = 2; x <= 5; x++) for (int z = top; z <= top + 3; z++) m.set(x, y, z, z == top && (x == 2 || x == 5) ? ItemModels.mat(shade(body, 1.3f)) : paint.applyAsInt(y, z));
            if (s.feed() == FEED_CYLINDER) {
                int c0 = 5, c1 = Math.min(r - 3, 11);
                for (int y = c0; y <= c1; y++) for (int x = 1; x <= 6; x++) for (int z = top + 1; z <= top + 6; z++) {
                    boolean corner = (x == 1 || x == 6) && (z == top + 1 || z == top + 6);
                    if (!corner) m.set(x, y, z, (y == c0 || y == c1) ? steel : (x + z) % 3 == 0 ? dark : steel);
                }
            }
            // the barrel past the frame
            for (int y = r; y < r + s.barrel(); y++) for (int x = 3; x <= 4; x++) for (int z = top + 1; z <= top + 2; z++) m.set(x, y, z, steel);
            // the grip, raked back, and the trigger guard
            for (int k = 0; k < 9; k++) { int off = k / 3; for (int y = 1 - off + 2; y <= 6 - off + 2; y++) for (int x = 2; x <= 5; x++) if (y >= 0) m.set(x, y, top + 4 + k, (y + k) % 2 == 0 ? furn : ItemModels.mat(shade(s.furniture(), 1.2f))); }
            for (int y = 8; y <= 11; y++) { m.set(3, y, top + 6, dark); m.set(4, y, top + 6, dark); }
            for (int z = top + 4; z <= top + 6; z++) { m.set(3, 11, z, dark); m.set(4, 11, z, dark); }
            gy = 5; gz = top + 8;
            int muzzle = r + s.barrel();
            if (s.suppressor()) for (int y = muzzle; y < muzzle + muzzleExtra; y++) for (int x = 2; x <= 5; x++) for (int z = top; z <= top + 3; z++) if (!((x == 2 || x == 5) && (z == top || z == top + 3))) m.set(x, y, z, dark);
            if (s.laser()) { for (int y = r - 6; y < r - 1; y++) for (int x = 3; x <= 4; x++) m.set(x, y, top + 4, dark); m.set(3, r - 1, top + 4, red); m.set(4, r - 1, top + 4, red); }
            if ("reddot".equals(s.optic())) { for (int y = 2; y <= 5; y++) for (int x = 3; x <= 4; x++) m.set(x, y, top - 1, dark); m.set(3, 5, top - 2, glass); m.set(4, 5, top - 2, glass); m.set(3, 2, top - 2, dark); m.set(4, 2, top - 2, dark); }
            return new ItemModels.Model(m, gx, gy, gz);
        }
        int r0 = stockLen, r1 = stockLen + s.receiver(), b1 = r1 + s.barrel();
        // the stock
        switch (s.stock()) {
            case STOCK_WOOD -> { for (int y = 0; y < r0; y++) { int t = top + 1 + Math.max(0, (6 - y) / 3), bottom = top + 5 + Math.max(0, (r0 - y) / 4); for (int z = t; z <= bottom; z++) for (int x = 2; x <= 5; x++) m.set(x, y, z, y < 2 ? dark : (y + z) % 5 == 0 ? ItemModels.mat(shade(s.furniture(), 1.2f)) : furn); } }
            case STOCK_SOLID -> { for (int y = 0; y < r0; y++) for (int z = top + 1; z <= top + 7; z++) for (int x = 2; x <= 5; x++) m.set(x, y, z, y < 2 ? dark : paint.applyAsInt(y, z)); }
            case STOCK_FRAME -> { for (int y = 0; y < r0; y++) for (int x = 3; x <= 4; x++) { m.set(x, y, top + 2, dark); m.set(x, y, top + 6, dark); } for (int z = top + 2; z <= top + 6; z++) for (int x = 2; x <= 5; x++) m.set(x, 0, z, dark); }
            default -> { for (int y = 0; y < r0; y++) for (int x = 2; x <= 5; x++) for (int z = top + 1; z <= top + 4; z++) m.set(x, y, z, dark); }
        }
        // the receiver
        for (int y = r0; y < r1; y++) for (int x = 2; x <= 5; x++) for (int z = top; z <= top + 5; z++) m.set(x, y, z, z == top ? ItemModels.mat(shade(body, 1.25f)) : paint.applyAsInt(y, z));
        // the barrel(s), and a handguard or fore-end over its first part
        int bz = top + 2;
        for (int y = r1; y < b1; y++) {
            if (s.twin()) { for (int x = 2; x <= 5; x++) for (int z = bz - 1; z <= bz + 2; z++) m.set(x, y, z, (x == 3 || x == 4) && (z == bz || z == bz + 1) ? dark : steel); }
            else for (int x = 3; x <= 4; x++) for (int z = bz; z <= bz + 1; z++) m.set(x, y, z, steel);
        }
        int guard = Math.min(s.barrel() - 4, s.pump() ? 12 : s.twin() ? 14 : 16);
        if (guard > 0 && !s.twin()) for (int y = r1; y < r1 + guard; y++) for (int x = 2; x <= 5; x++) for (int z = bz - 1; z <= bz + 3; z++) {
            boolean inner = (x == 3 || x == 4) && (z == bz || z == bz + 1);
            if (!inner) m.set(x, y, z, s.pump() ? ((y - r1) % 3 == 0 ? dark : furn) : (y % 4 == 0 ? dark : paint.applyAsInt(y, z)));
        }
        if (s.twin()) for (int y = r1; y < r1 + guard; y++) for (int x = 2; x <= 5; x++) for (int z = bz + 3; z <= bz + 5; z++) m.set(x, y, z, furn);
        // the pistol grip under the back of the receiver, the trigger guard before it
        int py = r0 + 2;
        for (int k = 0; k < 7; k++) { int off = k / 3; for (int y = py - off; y <= py + 3 - off; y++) for (int x = 2; x <= 5; x++) m.set(x, y, top + 6 + k, s.stock() == STOCK_WOOD ? furn : (y + k) % 2 == 0 ? dark : ItemModels.mat(0x2A2C30)); }
        for (int y = py + 4; y <= py + 7; y++) { m.set(3, y, top + 8, dark); m.set(4, y, top + 8, dark); }
        gy = py + 2; gz = top + 9;
        // the feed
        int fy = Math.min(r1 - 5, py + 9);
        switch (s.feed()) {
            case FEED_BOX -> { for (int k = 0; k < s.feedLen(); k++) for (int y = fy; y <= fy + 4; y++) for (int x = 2; x <= 5; x++) m.set(x, y, top + 6 + k, k == s.feedLen() - 1 ? steel : y == fy + 4 ? magEdge : dark); }
            case FEED_CURVED -> { for (int k = 0; k < s.feedLen(); k++) { int off = k * k / 9; for (int y = fy + off; y <= fy + 4 + off; y++) for (int x = 2; x <= 5; x++) m.set(x, y, top + 6 + k, k == s.feedLen() - 1 ? steel : y == fy + 4 + off ? magEdge : (k % 3 == 0) ? ItemModels.mat(0x24262A) : dark); } }
            case FEED_DRUM -> { int cy = fy + 2, cz = top + 10; for (int y = cy - 5; y <= cy + 5; y++) for (int z = cz - 5; z <= cz + 5; z++) if ((y - cy) * (y - cy) + (z - cz) * (z - cz) <= 25) for (int x = 1; x <= 6; x++) m.set(x, y, z, (x == 1 || x == 6) && ((y - cy) * (y - cy) + (z - cz) * (z - cz) < 4) ? steel : dark); }
            case FEED_TUBE -> { for (int y = r1; y < b1 - 2; y++) for (int x = 3; x <= 4; x++) m.set(x, y, bz + 3, dark); }
            case FEED_TWIN_TUBE -> {
                // two magazine tubes side by side under the barrel, a steel cap on each, the pump riding over both
                for (int y = r0; y < b1 - 2; y++) for (int x = 2; x <= 5; x++) for (int z = bz + 3; z <= bz + 5; z++) {
                    boolean seam = z == bz + 4 && (x == 2 || x == 5);
                    m.set(x, y, z, y == b1 - 3 ? steel : seam ? ItemModels.mat(0x30333A) : dark);
                }
            }
            default -> {}
        }
        // a carry handle over the receiver, a bipod folded under the barrel's end
        if (s.handle()) { for (int y = r0 + 4; y <= r1 - 3; y++) for (int x = 3; x <= 4; x++) m.set(x, y, top - 2, dark); for (int x = 3; x <= 4; x++) { m.set(x, r0 + 4, top - 1, dark); m.set(x, r1 - 3, top - 1, dark); } }
        if (s.bipod()) {
            int cy = b1 - 5;
            for (int x = 2; x <= 5; x++) for (int z = bz - 1; z <= bz + 3; z++) m.set(x, cy, z, steel);
            for (int k = 0; k < 10; k++) for (int x : new int[]{2, 5}) for (int dz = 0; dz < 2; dz++) m.set(x, cy - 1 - k, bz + 3 + dz + k / 4, k == 9 ? steel : dark);
        }
        // the optic: a built-in or fitted scope, or a red-dot sight
        boolean scope = s.builtInScope() || "scope".equals(s.optic());
        if (scope) {
            int s0 = r0 + 2, s1 = Math.min(r1 + 8, b1 - 2);
            int tube = ItemModels.mat(0x202227), ring = ItemModels.mat(0x6A6E76);
            for (int y = s0; y <= s1; y++) for (int x = 2; x <= 5; x++) for (int z = 0; z <= 2; z++) {
                boolean bell = y < s0 + 3 || y > s1 - 4;
                boolean edge = (x == 2 || x == 5) && (z == 0 || z == 2);
                if (bell ? !edge || y == s0 || y == s1 : x >= 3 && x <= 4)
                    m.set(x, y, z, y == s0 || y == s1 ? glass : bell && z == 0 ? ItemModels.mat(0x2C2F35) : tube);
            }
            // the rings that hold it: steel, down onto the receiver's top
            for (int ry : new int[]{s0 + 4, s1 - 5}) for (int x = 2; x <= 5; x++) for (int z = 0; z <= top; z++) if (z == top || x == 2 || x == 5 || z == 0) m.set(x, ry, z, ring);
        } else if ("reddot".equals(s.optic())) {
            int y0 = r0 + 6;
            for (int y = y0; y <= y0 + 5; y++) for (int x = 3; x <= 4; x++) m.set(x, y, top - 1, dark);
            for (int x = 2; x <= 5; x++) { m.set(x, y0 + 5, top - 2, dark); m.set(x, y0 + 5, top - 3, glass); m.set(x, y0, top - 2, dark); }
        }
        if (s.suppressor()) for (int y = b1; y < b1 + muzzleExtra; y++) for (int x = 2; x <= 5; x++) for (int z = bz - 1; z <= bz + 2; z++) if (!((x == 2 || x == 5) && (z == bz - 1 || z == bz + 2))) m.set(x, y, z, (y - b1) % 4 == 0 ? steel : dark);
        if (s.laser()) { int ly = r1 + Math.max(2, guard - 6); for (int y = ly; y < ly + 5; y++) for (int x = 3; x <= 4; x++) m.set(x, y, bz + 4, dark); m.set(3, ly + 5, bz + 4, red); m.set(4, ly + 5, bz + 4, red); }
        return new ItemModels.Model(m, gx, gy, gz);
    }

    static int shade(int rgb, float f) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * f)), g = Math.min(255, (int) (((rgb >> 8) & 255) * f)), b = Math.min(255, (int) ((rgb & 255) * f));
        return r << 16 | g << 8 | b;
    }
}
