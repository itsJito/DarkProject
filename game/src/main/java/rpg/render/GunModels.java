package rpg.render;

import astratto.voxel.VoxModel;

/**
 * Firearm models built from a short description: each gun class has its own silhouette (a pistol's slide,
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
                       String optic, boolean suppressor, boolean laser, boolean flashlight, int finish, boolean camo,
                       String id, java.util.Map<String, String> parts) {}

    private static void light(VoxModel m,int y0,int z0) {
        for(int i=0;i<6;i++) for(int x=2;x<=5;x++) for(int z=0;z<3;z++) {
            if(z==2 && (x==2 || x==5)) continue;
            int color=i==5 && z==1 && x>=3 && x<=4 ? 0xE8F5FF : i==4 ? 0x59636B : 0x1D2327;
            m.set(x,y0+i,z0+z,ItemModels.mat(color));
        }
    }

    private static boolean has(Spec s, String slot, String part) { return s.parts() != null && part.equals(s.parts().get(slot)); }
    private static void clear(VoxModel m, int y0, int y1, int z0, int z1) { for (int y = y0; y <= y1; y++) for (int x = 0; x < m.sx; x++) for (int z = z0; z <= z1; z++) m.set(x, y, z, 0); }

    /**
     * The cheap pump gun, the farmhand's shotgun everyone's grandad owned: a long blued barrel with a brass bead, the
     * magazine tube running almost to the muzzle under a clamp, a ribbed walnut pump, and a straight walnut stock that
     * runs into the wrist with no pistol grip - you hold it by the wood. The receiver is plain, flat-sided, with the
     * ejection port cut in the right.
     */
    private static int[] farmPump(VoxModel m, Spec s, int r0, int r1, int b1, int top, int bz, int body, int pumpBack) {
        int blued = ItemModels.mat(0x1E2329), sheen = ItemModels.mat(0x3A4450), dark = ItemModels.mat(0x121417);
        int wood = ItemModels.mat(0x7A4626), grain = ItemModels.mat(0x5E3418), light = ItemModels.mat(0x93592F), pad = ItemModels.mat(0x16110E);
        int brass = ItemModels.mat(0xD8B45A);
        if (s.finish() >= 0) { blued = ItemModels.mat(s.finish()); sheen = ItemModels.mat(shade(s.finish(), 1.3f)); }   // a refinish still shows on the steel
        // wipe what the generic builder drew for the stock, grip and fore-end: this gun draws its own
        clear(m, 0, r0 + 9, top, m.sz - 1);
        clear(m, r1, b1 - 1, bz - 1, m.sz - 1);
        // the stock: comb level with the receiver's top, the toe dropping to the butt, the wrist slimming into the receiver
        for (int y = 0; y < r0; y++) {
            float k = y / (float) Math.max(1, r0 - 1);            // 0 at the butt, 1 at the wrist
            int t = top + 1 + (int) (k * 1.2f), bot = top + 9 - (int) (k * 4.5f);
            for (int z = t; z <= bot; z++) for (int x = 2; x <= 5; x++) {
                boolean edge = (x == 2 || x == 5) && (z == t || z == bot);
                if (edge && y > 1) continue;
                int c = y < 2 ? pad : ((y * 3 + z * 5 + x) % 11 == 0) ? grain : z == t ? light : wood;
                m.set(x, y, z, c);
            }
        }
        // the wrist: wood carried under the back of the receiver to where the hand wraps it
        for (int y = r0; y <= r0 + 3; y++) for (int z = top + 5; z <= top + 7 - (y - r0) / 2; z++) for (int x = 2; x <= 5; x++) m.set(x, y, z, (y + z) % 4 == 0 ? grain : wood);
        // the receiver: plain blued slab, a lighter top edge, the ejection port on the right, the loading port underneath
        for (int y = r0; y < r1; y++) for (int x = 2; x <= 5; x++) for (int z = top; z <= top + 4; z++) m.set(x, y, z, z == top ? sheen : blued);
        for (int y = r0 + 5; y <= r0 + 9; y++) for (int z = top + 1; z <= top + 2; z++) m.set(5, y, z, dark);
        for (int y = r0 + 7; y < r1 - 1; y++) for (int x = 3; x <= 4; x++) m.set(x, y, top + 5, dark);
        // the trigger and its guard, steel
        for (int y = r0 + 3; y <= r0 + 7; y++) for (int x = 3; x <= 4; x++) m.set(x, y, top + 8, dark);
        for (int z = top + 5; z <= top + 8; z++) for (int x = 3; x <= 4; x++) m.set(x, r0 + 7, z, dark);
        for (int x = 3; x <= 4; x++) { m.set(x, r0 + 5, top + 5, sheen); m.set(x, r0 + 5, top + 6, sheen); }
        // the barrel, blued, with a brass bead at the muzzle
        for (int y = r1; y < b1; y++) for (int x = 3; x <= 4; x++) for (int z = bz; z <= bz + 1; z++) m.set(x, y, z, z == bz ? sheen : blued);
        for (int x = 3; x <= 4; x++) m.set(x, b1 - 1, bz - 1, brass);
        // the magazine tube, nearly the barrel's length, capped, clamped to the barrel near the end
        int tubeEnd = b1 - (has(s, "tube", "tube_ext") ? 1 : 4);
        for (int y = r1; y < tubeEnd; y++) for (int x = 3; x <= 4; x++) for (int z = bz + 2; z <= bz + 3; z++) m.set(x, y, z, y == tubeEnd - 1 ? sheen : blued);
        int clamp = tubeEnd - 3;
        for (int x = 2; x <= 5; x++) for (int z = bz; z <= bz + 3; z++) if (x == 2 || x == 5) m.set(x, clamp, z, dark);
        // the pump: ribbed walnut round the tube, a groove every other voxel, the action bars dark under it
        int p0 = r1 + 2 - pumpBack, p1 = r1 + 12 - pumpBack;
        for (int y = p0; y <= p1; y++) for (int x = 2; x <= 5; x++) for (int z = bz + 1; z <= bz + 5; z++) {
            boolean round = (x == 2 || x == 5) && (z == bz + 1 || z == bz + 5);
            if (round) continue;
            boolean rib = (y - p0) % 2 == 1 && (x == 2 || x == 5 || z == bz + 5);
            m.set(x, y, z, rib ? grain : y == p0 || y == p1 ? light : wood);
        }
        for (int y = r1; y < p0; y++) for (int x : new int[]{2, 5}) m.set(x, y, bz + 3, dark);
        // the hand sits on the wrist, just behind the trigger
        return new int[]{r0 + 1, top + 7};
    }

    /** Every fitted part draws itself onto the gun: grips, stocks, foregrips, rails, magazines, muzzle devices, sights. */
    private static void fittings(VoxModel m, Spec s, int r0, int r1, int b1, int top, int bz, int guard, int body) {
        int dark = ItemModels.mat(0x1A1C20), steel = ItemModels.mat(0x5A5E66), rubber = ItemModels.mat(0x202022), glass = ItemModels.mat(0x6E9AC0);
        int rail = ItemModels.mat(0x2B2E33), railHi = ItemModels.mat(0x474B52);
        // a railed handguard: picatinny teeth along the top and down each side
        if (has(s, "handguard", "tac_handguard")) for (int y = r1; y < r1 + Math.max(6, guard); y++) {
            for (int x = 2; x <= 5; x++) m.set(x, y, bz - 1, (y % 2 == 0) ? railHi : rail);
            for (int z = bz; z <= bz + 3; z++) { m.set(1, y, z, y % 2 == 0 && z == bz + 1 ? railHi : rail); m.set(6, y, z, y % 2 == 0 && z == bz + 1 ? railHi : rail); }
        }
        // a foregrip under the handguard: straight down, or raked forward
        // under-barrel kit sits under the handguard, or under the receiver's front on a gun with no handguard to speak of
        int fg = Math.min(r1 + Math.max(3, guard - 7), guard > 0 ? r1 + guard - 3 : r1 - 3);
        if (has(s, "foregrip", "vertical_grip")) for (int z = bz + 4; z <= bz + 10; z++) for (int y = fg; y <= fg + 2; y++) for (int x = 3; x <= 4; x++) m.set(x, y, z, z == bz + 10 ? steel : (z % 2 == 0 ? rubber : dark));
        if (has(s, "foregrip", "angled_grip")) for (int k = 0; k < 6; k++) for (int y = fg + k; y <= fg + k + 2; y++) for (int x = 3; x <= 4; x++) m.set(x, y, bz + 4 + k / 2, k == 5 ? steel : dark);
        // grips: rubber wrap stippled on, or the ergonomic grip's palm swell
        int py = r0 + 2;
        if (has(s, "grip", "rubber_grip") || has(s, "grip", "ergo_grip")) for (int k = 0; k < 7; k++) { int off = k / 3; for (int y = py - off; y <= py + 3 - off; y++) { m.set(1, y, top + 6 + k, (y + k) % 2 == 0 ? rubber : dark); m.set(6, y, top + 6 + k, (y + k) % 2 == 0 ? rubber : dark); } }
        if (has(s, "grip", "ergo_grip")) for (int y = py - 1; y <= py + 3; y++) m.set(1, y - 1, top + 9, rubber);
        // a folding stock's hinge block at the back of the receiver, steel, with the release button
        if (has(s, "stock", "folding_stock") && r0 > 0) for (int x = 1; x <= 6; x++) for (int z = top + 2; z <= top + 4; z++) m.set(x, r0 - 1, z, z == top + 3 && (x == 1 || x == 6) ? ItemModels.mat(0x8C9098) : steel);
        // stocks: a thick rubber pad on the butt
        if (has(s, "stock", "padded_stock") && r0 > 2) for (int z = top + 1; z <= top + 8; z++) for (int x = 2; x <= 5; x++) if (m.get(x, 2, z) != 0) { m.set(x, 0, z, rubber); m.set(x, 1, z, rubber); }
        // the magazine grows: a longer box is drawn by the builder; here the base plate gets a bumper
        // muzzle devices: a ported compensator, or a short choke ring
        if (has(s, "muzzle", "compensator")) for (int y = b1; y < b1 + 4; y++) for (int x = 2; x <= 5; x++) for (int z = bz - 1; z <= bz + 2; z++) {
            boolean port = z == bz - 1 && (y - b1) % 2 == 1 && (x == 3 || x == 4);
            if (!((x == 2 || x == 5) && (z == bz - 1 || z == bz + 2))) m.set(x, y, z, port ? 0 : steel);
        }
        if (has(s, "muzzle", "choke")) for (int y = b1; y < b1 + 2; y++) for (int x = 2; x <= 5; x++) for (int z = bz - 1; z <= bz + 2; z++) if (!((x == 2 || x == 5) && (z == bz - 1 || z == bz + 2))) m.set(x, y, z, (x == 3 || x == 4) && (z == bz || z == bz + 1) ? dark : ItemModels.mat(0x8A7A4C));
        // a side saddle of spare shells on the receiver's left: red hulls, brass heads
        if (has(s, "saddle", "shell_saddle")) for (int i = 0; i < 5; i++) { int y = r0 + 2 + i * 2; for (int z = top + 1; z <= top + 3; z++) m.set(1, y, z, z == top + 3 ? ItemModels.mat(0xC9A24A) : ItemModels.mat(0xA0241E)); m.set(1, y + 1, top + 2, dark); }
        // a match bolt's polished handle, or a heavy bolt's bigger knob, out the right side
        if (has(s, "bolt", "match_bolt") || has(s, "bolt", "heavy_bolt")) { int ky = r1 - 4; m.set(6, ky, top + 2, steel); m.set(7, ky, top + 3, steel); if (has(s, "bolt", "heavy_bolt")) { m.set(7, ky, top + 4, dark); m.set(7, ky + 1, top + 4, dark); m.set(6, ky + 1, top + 4, dark); } }
        // match irons: a hooded front post and an aperture at the back
        if (has(s, "irons", "match_irons")) { for (int x = 3; x <= 4; x++) { m.set(x, b1 - 2, bz - 2, dark); m.set(x, b1 - 2, bz - 1, steel); m.set(x, r0 + 3, top - 1, dark); } m.set(2, r0 + 3, top - 2, dark); m.set(5, r0 + 3, top - 2, dark); }
        // a holographic sight's box window, or a prism's squat block with dark glass
        if (has(s, "optic", "holo")) { int y0 = r0 + 6; for (int y = y0; y <= y0 + 5; y++) for (int x = 2; x <= 5; x++) { m.set(x, y, top - 1, dark); if (x == 2 || x == 5) for (int z = top - 4; z <= top - 2; z++) m.set(x, y, z, dark); } for (int x = 3; x <= 4; x++) for (int z = top - 4; z <= top - 2; z++) m.set(x, y0 + 5, z, glass); for (int x = 2; x <= 5; x++) m.set(x, y0 + 3, top - 4, dark); }
        if (has(s, "optic", "prism")) { int y0 = r0 + 5; for (int y = y0; y <= y0 + 6; y++) for (int x = 2; x <= 5; x++) for (int z = top - 3; z <= top - 1; z++) m.set(x, y, z, (y == y0 || y == y0 + 6) && x >= 3 && x <= 4 && z == top - 2 ? glass : dark); }
    }

    /** A handgun's fitted parts: a railed frame, a ported or lightened slide, a flared magwell, an extended magazine. */
    private static void handFittings(VoxModel m, Spec s, int r, int top) {
        int dark = ItemModels.mat(0x1A1C20), rail = ItemModels.mat(0x2B2E33), steel = ItemModels.mat(0x5A5E66);
        if (has(s, "frame", "tac_frame")) for (int y = r - 7; y < r; y++) for (int x = 2; x <= 5; x++) m.set(x, y, top + 4, y % 2 == 0 ? steel : rail);
        if (has(s, "slide", "ported_slide")) for (int y = r - 5; y < r - 1; y += 2) for (int x = 3; x <= 4; x++) m.set(x, y, top, 0);
        if (has(s, "slide", "light_slide")) for (int y = 6; y < r - 2; y += 3) for (int x : new int[]{2, 5}) m.set(x, y, top + 1, 0);
        if (has(s, "magwell", "flared_magwell")) for (int y = 0; y <= 6; y++) for (int x = 1; x <= 6; x++) if (m.get(Math.max(2, Math.min(5, x)), y, top + 12) != 0) m.set(x, y, top + 12, steel);
        if (has(s, "magazine", "ext_mag")) for (int z = top + 13; z <= top + 15; z++) for (int y = 0; y <= 4; y++) for (int x = 2; x <= 5; x++) m.set(x, y, z, z == top + 15 ? steel : dark);
        if (has(s, "grip", "rubber_grip") || has(s, "grip", "ergo_grip")) for (int k = 0; k < 8; k++) { int off = k / 3; for (int y = 3 - off; y <= 8 - off; y++) if (y >= 0) { m.set(1, y, top + 4 + k, (y + k) % 2 == 0 ? ItemModels.mat(0x202022) : dark); m.set(6, y, top + 4 + k, (y + k) % 2 == 0 ? ItemModels.mat(0x202022) : dark); } }
        if (has(s, "irons", "match_irons")) { m.set(3, r - 1, top - 1, dark); m.set(4, r - 1, top - 1, dark); m.set(3, 1, top - 1, dark); m.set(4, 1, top - 1, dark); }
    }

    public static ItemModels.Model build(Spec s) { return build(s, 0); }
    /** Bolt guns by model: their bolt handle is drawn and thrown. */
    static boolean bolted(String id) { return "rifle".equals(id) || "heavy_sniper".equals(id); }
    /**
     * The gun with its action part-way through a cycle (0 shut, 1 fully open): a pistol's slide run back off the barrel,
     * a pump drawn back down the tube, a bolt lifted and pulled. The renderer swaps these in off the shot clock, so the
     * gun works in time with the shot instead of sitting there like a brick.
     */
    public static ItemModels.Model build(Spec s, float open) {
        int pumpBack = s.pump() ? Math.round(4 * open) : 0;
        ItemModels.Model base = buildClosed(s, pumpBack, bolted(s.id()) ? Math.round(3 * open) : 0);
        if (open > 0 && s.handgun() && s.feed() == FEED_BOX) return slideBack(base, s, Math.max(1, Math.round(3 * open)));
        return base;
    }
    /** Transient reload meshes. Never modify the cached closed weapon. */
    static ItemModels.Model reloading(Spec s, int phase) {
        ItemModels.Model model = build(s);
        VoxModel vox = model.vox();
        int start = switch (s.stock()) { case STOCK_NONE -> 4; case STOCK_FRAME -> 14; default -> 18; };
        int end = start + s.receiver();
        int steel = ItemModels.mat(0x86898D);
        if (phase == 4 && s.feed() == FEED_CYLINDER) {
            // Swing the cylinder to the support side, exposing the frame window.
            for (int y = 5; y <= Math.min(s.receiver() - 3, 11); y++) for (int z = 4; z <= 8; z++) {
                for (int x = 0; x <= 6; x++) vox.set(x, y, z, x < 3 ? (z == 6 ? steel : ItemModels.mat(0x34353B)) : 0);
            }
        } else if (phase == 5) {
            // Raise the hinged cover as the support hand opens the feed tray.
            for (int i = 0; i < 11; i++) for (int x = 2; x <= 5; x++) {
                vox.set(x, end - 1 - i, 3, ItemModels.mat(0x15171A));
                vox.set(x, end - 1 - i, 3 - (i + 1) / 4, steel);
            }
        } else if (phase == 6) {
            int feed = Math.min(end - 5, start + 11);
            if (s.feed() == FEED_DRUM) clear(vox, feed - 3, feed + 7, 9, 18);
            else for (int i = 0; i < s.feedLen(); i++) {
                int y = feed + (s.feed() == FEED_CURVED ? i * i / 9 : 0);
                clear(vox, y, y + 4, 9 + i, 9 + i);
            }
        }
        return model;
    }

    /** The slide (and anything riding it: a dot sight) run back k voxels, the barrel bared in front of it. */
    private static ItemModels.Model slideBack(ItemModels.Model base, Spec s, int k) {
        VoxModel a = base.vox(), b = new VoxModel(a.sx, a.sy + k, a.sz);
        int top = 3, r = s.receiver();
        for (int x = 0; x < a.sx; x++) for (int y = 0; y < a.sy; y++) for (int z = 0; z < a.sz; z++) {
            int c = a.get(x, y, z);
            if (c == 0) continue;
            boolean slide = y < r && z <= top + 1;
            b.set(x, slide ? y : y + k, z, c);
        }
        int steel = ItemModels.mat(0x5A5E66);
        for (int y = r; y < r + k; y++) for (int x = 3; x <= 4; x++) b.set(x, y, top + 1, steel);
        return new ItemModels.Model(b, base.gx(), base.gy() + k, base.gz());
    }
    // Factory details use the same voxel coordinates as the moving action and sit below fitted parts.
    private static void handgunDetails(VoxModel m, Spec s, int r, int top, int steel, int dark) {
        if (s.id() == null) return;
        boolean wheel = s.feed() == FEED_CYLINDER;
        int end = r + s.barrel();
        int brass = ItemModels.mat(0xCB9D59);
        for (int x = 3; x <= 4; x++) {
            m.set(x, 1, top - 1, dark);
            m.set(x, wheel ? end - 2 : r - 2, top - 1, brass);
            if (wheel) m.set(x, end - 2, top, steel);
            m.set(x, 9, top + 4, dark);
            m.set(x, 9, top + 5, steel);
            if (wheel) {
                m.set(x, 0, top - 1, steel);
                for (int y = 11; y < end - 1; y++) m.set(x, y, top + 3, dark);
            }
        }
        for (int x : new int[]{2, 5}) {
            if (!wheel) for (int y = 1; y < 6; y += 2) m.set(x, y, top + 1, steel);
            switch (s.id()) {
                case "compact_pistol" -> {
                    for (int y = 0; y < 9; y++) m.set(x, y, top + 12, 0);
                    m.set(x, r - 1, top, 0);
                }
                case "pistol" -> {
                    for (int y = 6; y < 11; y++) m.set(x, y, top + 1, y == 6 ? dark : steel);
                    for (int y = 1; y < 8; y++) m.set(x, y, top + 13, dark);
                }
                case "heavy_pistol" -> {
                    for (int y = 0; y < r; y++) m.set(x, y, top + 3, dark);
                    for (int y = r - 6; y < r; y += 2) m.set(x, y, top + 1, steel);
                    for (int k : new int[]{6, 10}) m.set(x, 6 - k / 3, top + k, brass);
                    m.set(x, 0, top - 1, steel);
                }
                case "snub_revolver" -> {
                    for (int y = 0; y < 9; y++) for (int z = 11; z <= 12; z++) m.set(x, y, top + z, 0);
                    m.set(x, 3, top + 8, brass);
                }
                case "service_revolver" -> {
                    for (int y = 12; y < end; y++) m.set(x, y, top + 1, ItemModels.mat(0x38404A));
                    m.set(x, 4, top + 9, steel);
                }
                case "magnum_revolver" -> {
                    for (int y = 12; y < end; y++) {
                        m.set(x, y, top, steel);
                        m.set(x, y, top + 3, ItemModels.mat(0x777C82));
                        if (y % 3 == 0) m.set(x, y, top + 1, dark);
                    }
                    m.set(x, 4, top + 9, brass);
                }
            }
        }
    }

    private static void factory(VoxModel m, Spec s, int start, int front, int end, int top, int steel, int dark) {
        if (s.id() == null) return;
        int wood = ItemModels.mat(0x804929), walnut = ItemModels.mat(0x58301F);
        int tan = ItemModels.mat(0xAC936A), alloy = ItemModels.mat(0x777F86), black = ItemModels.mat(0x12171C);
        int trim = switch (s.id()) {
            case "combat_pdw", "combat_mg", "battle_rifle", "heavy_sniper" -> tan;
            case "auto_shotgun", "light_carbine", "dmr" -> alloy;
            case "survival_carbine", "twin_tube_shotgun" -> ItemModels.mat(0x58604A);
            default -> steel;
        };
        // Receiver window, catch, rear seam, butt pad and tapered comb.
        for (int x : new int[]{2, 5}) {
            for (int y = start + 4; y < front - 4; y++) m.set(x, y, top + 2, y < start + 8 ? black : trim);
            m.set(x, start + 3, top + 4, trim);
            if (s.stock() == STOCK_SOLID) {
                for (int y = 0; y < start; y++) {
                    if (y < 2) for (int z = 1; z <= 8; z++) m.set(x, y, top + z, dark);
                    if (y >= 3 && y < start - 5) m.set(x, y, top + 2, trim);
                    for (int z = 8 - y / 4; z <= 7; z++) for (int i = 2; i <= 5; i++) m.set(i, y, top + z, 0);
                }
            }
            switch (s.id()) {
                case "pump_shotgun" -> m.set(x, start + 2, top + 4, steel);
                case "micro_smg" -> {
                    for (int y = start; y < front; y++) m.set(x, y, top + 4, steel);
                    m.set(x, front - 1, top - 1, dark);
                }
                case "smg" -> {
                    for (int y = front; y < end - 3; y++) m.set(x, y, top + 5, dark);
                    for (int z = 0; z <= 3; z++) m.set(x, end - 3, top + z, dark);
                }
                case "combat_pdw", "light_carbine", "burst_rifle" -> {
                    for (int y = front; y < end - 2; y++) {
                        m.set(x, y, top + 1, trim);
                        m.set(x, y, top + 2, y % 3 == 0 ? trim : black);
                    }
                    if (s.stock() == STOCK_SOLID) clear(m, 5, start - 5, top + 3, top + 4);
                    else for (int y = 2; y < start - 4; y++) m.set(x, y, top + 2, trim);
                }
                case "twin_tube_shotgun" -> {
                    for (int y = 3; y < front; y++) m.set(x, y, top + 3, trim);
                    for (int y = start; y < front + 8; y++) m.set(x, y, top, y % 2 == 0 ? steel : dark);
                }
                case "auto_shotgun", "battle_rifle", "carbine_rifle" -> {
                    for (int y = front; y < end - 4; y++) {
                        m.set(x, y, top + 1, trim);
                        m.set(x, y, top + 3, y % 4 < 2 ? black : trim);
                    }
                    for (int y = start + 2; y < front - 1; y++) m.set(x, y, top + 5, trim);
                    if ("carbine_rifle".equals(s.id())) for (int z = -1; z < 4; z++) m.set(x, end - 5, top + z, dark);
                }
                case "assault_rifle", "lever_carbine", "rifle", "drum_mg" -> {
                    for (int y = front; y < Math.min(front + 13, end - 4); y++)
                        for (int z = 3; z <= 5; z++) m.set(x, y, top + z, (y + z / 2) % 5 == 0 ? walnut : wood);
                    if ("lever_carbine".equals(s.id())) {
                        for (int y = start + 4; y <= start + 10; y++) m.set(x, y, top + 10, steel);
                        for (int z = 7; z <= 10; z++) m.set(x, start + 10, top + z, steel);
                    }
                }
                case "survival_carbine" -> {
                    for (int y = 1; y < start - 6; y++) m.set(x, y, top + 2, trim);
                    for (int z = 2; z <= 6; z++) m.set(x, start - 1, top + z, steel);
                }
                case "marksman_rifle", "dmr", "semi_sniper", "heavy_sniper" -> {
                    for (int y = 3; y < start - 5; y++) m.set(x, y, top, s.stock() == STOCK_WOOD ? walnut : dark);
                    if ("dmr".equals(s.id())) for (int y = 3; y < start - 5; y++) m.set(x, y, top + 1, wood);
                    for (int y = front; y < end - 8; y += 3) m.set(x, y, top + 2, black);
                    if ("heavy_sniper".equals(s.id())) {
                        clear(m, 5, 12, top + 3, top + 4);
                        for (int y = end - 5; y < end; y++) for (int z = 1; z <= 4; z++)
                            m.set(x, y, top + z, y % 2 == 0 && z == 2 ? black : steel);
                    }
                }
                case "light_mg", "combat_mg" -> {
                    for (int y = start + 1; y < front; y++) m.set(x, y, top + 1, trim);
                    for (int y = front; y < end - 5; y++) m.set(x, y, top + 2, y % 2 == 0 ? black : trim);
                    for (int y = start + 9; y <= start + 16; y++) for (int z = 6; z <= 5 + s.feedLen(); z++)
                        m.set(x, y, top + z, z == 6 || z == 5 + s.feedLen() ? dark : trim);
                }
            }
        }
    }

    private static ItemModels.Model buildClosed(Spec s, int pumpBack, int boltBack) {
        int top = 3;                              // room for an optic above the receiver
        int muzzleExtra = s.suppressor() ? (s.handgun() ? 9 : 12) : has(s, "muzzle", "compensator") ? 4 : has(s, "muzzle", "choke") ? 2 : 0;
        int stockLen = s.handgun() ? 0 : switch (s.stock()) { case STOCK_NONE -> 4; case STOCK_FRAME -> 14; default -> 18; };
        int len = stockLen + s.receiver() + s.barrel() + muzzleExtra + 1;
        VoxModel m = new VoxModel(8, len, 22);   // x 0..7: room for side rails and a saddle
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
            // a compensator: a squared block on the muzzle, ports cut through its top to throw the gas up
            if (has(s, "muzzle", "compensator")) for (int y = muzzle; y < muzzle + muzzleExtra; y++) for (int x = 2; x <= 5; x++) for (int z = top; z <= top + 3; z++) {
                boolean port = z == top && (x == 3 || x == 4) && (y - muzzle) % 2 == 1;
                if (!((x == 2 || x == 5) && (z == top || z == top + 3))) m.set(x, y, z, port ? 0 : steel);
            }
            if (s.flashlight()) light(m,r-6,top+4);
            handgunDetails(m, s, r, top, steel, dark);
            handFittings(m, s, r, top);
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
        int pb = s.pump() ? pumpBack : 0;   // the pump drawn back toward the receiver mid-stroke
        if (guard > 0 && !s.twin()) for (int y = r1 - pb; y < r1 + guard - pb; y++) for (int x = 2; x <= 5; x++) for (int z = bz - 1; z <= bz + 3; z++) {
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
            case FEED_TUBE -> {
                // the magazine tube; an extension runs it to the muzzle with a steel cap and a clamp
                int end = has(s, "tube", "tube_ext") ? b1 : b1 - 2;
                for (int y = r1; y < end; y++) for (int x = 3; x <= 4; x++) m.set(x, y, bz + 3, y == end - 1 && end == b1 ? steel : dark);
                if (end == b1) for (int x = 2; x <= 5; x++) m.set(x, b1 - 3, bz + 3, steel);
            }
            case FEED_TWIN_TUBE -> {
                // two magazine tubes side by side under the barrel, a steel cap on each, the pump riding over both
                int tubeEnd = has(s, "tube", "tube_ext") ? b1 + 0 : b1 - 2;
                for (int y = r0; y < tubeEnd; y++) for (int x = 2; x <= 5; x++) for (int z = bz + 3; z <= bz + 5; z++) {
                    boolean seam = z == bz + 4 && (x == 2 || x == 5);
                    m.set(x, y, z, y == tubeEnd - 1 ? steel : seam ? ItemModels.mat(0x30333A) : dark);
                }
            }
            default -> {}
        }
        factory(m, s, r0, r1, b1, top, steel, dark);
        // a carry handle over the receiver, a bipod folded under the barrel's end
        if (s.handle()) { for (int y = r0 + 4; y <= r1 - 3; y++) for (int x = 3; x <= 4; x++) m.set(x, y, top - 2, dark); for (int x = 3; x <= 4; x++) { m.set(x, r0 + 4, top - 1, dark); m.set(x, r1 - 3, top - 1, dark); } }
        if (s.bipod()) {
            int cy = b1 - 5;
            for (int x = 2; x <= 5; x++) for (int z = bz - 1; z <= bz + 3; z++) m.set(x, cy, z, steel);
            for (int k = 0; k < 10; k++) for (int x : new int[]{2, 5}) for (int dz = 0; dz < 2; dz++) m.set(x, cy - 1 - k, bz + 3 + dz + k / 4, k == 9 ? steel : dark);
        }
        // the optic: a built-in or fitted scope, or a red-dot sight
        if ("pump_shotgun".equals(s.id())) { int[] gp = farmPump(m, s, r0, r1, b1, top, bz, body, pumpBack); gy = gp[0]; gz = gp[1]; }
        // a bolt gun's handle out the right side; worked, it lifts and comes back
        if (bolted(s.id())) {
            int kn = ItemModels.mat(0x2A2D33), ball = ItemModels.mat(0x4A4F57), ky = r1 - 4 - boltBack;
            if (boltBack == 0) { m.set(6, ky, top + 2, kn); m.set(7, ky, top + 3, kn); m.set(7, ky, top + 4, ball); }
            else { m.set(6, ky, top + 1, kn); m.set(7, ky, top, kn); m.set(7, ky, top - 1, ball); for (int y = ky; y < r1 - 4; y++) m.set(6, y, top + 1, ItemModels.mat(0x8C9098)); }
        }
        fittings(m, s, r0, r1, b1, top, bz, guard, body);
        boolean scope = s.builtInScope() || "scope".equals(s.optic()) || "hp_scope".equals(s.optic());
        if (scope) {
            boolean big = "hp_scope".equals(s.optic());
            int s0 = r0 + 2, s1 = Math.min(r1 + (big ? 14 : 8), b1 - 2);
            int tube = ItemModels.mat(0x202227), ring = ItemModels.mat(0x6A6E76);
            for (int y = s0; y <= s1; y++) for (int x = 2; x <= 5; x++) for (int z = 0; z <= 2; z++) {
                boolean bell = y < s0 + 3 || y > s1 - 4;
                boolean edge = (x == 2 || x == 5) && (z == 0 || z == 2);
                if (bell ? !edge || y == s0 || y == s1 : x >= 3 && x <= 4)
                    m.set(x, y, z, y == s0 || y == s1 ? glass : bell && z == 0 ? ItemModels.mat(0x2C2F35) : tube);
            }
            // the high-power glass: an objective bell wider than the tube, and elevation and windage turrets
            if (big) {
                for (int y = s1 - 4; y <= s1; y++) for (int z = 0; z <= 2; z++) { m.set(1, y, z, tube); m.set(6, y, z, tube); }
                int mid = (s0 + s1) / 2;
                for (int y = mid - 1; y <= mid; y++) { m.set(5, y, 1, ring); m.set(6, y, 1, ring); }
                m.set(3, mid, 0, ring); m.set(4, mid, 0, ring);
            }
            // the rings that hold it: steel, down onto the receiver's top
            for (int ry : new int[]{s0 + 4, s1 - 5}) for (int x = 2; x <= 5; x++) for (int z = 0; z <= top; z++) if (z == top || x == 2 || x == 5 || z == 0) m.set(x, ry, z, ring);
        } else if ("reddot".equals(s.optic())) {
            int y0 = r0 + 6;
            for (int y = y0; y <= y0 + 5; y++) for (int x = 3; x <= 4; x++) m.set(x, y, top - 1, dark);
            for (int x = 2; x <= 5; x++) { m.set(x, y0 + 5, top - 2, dark); m.set(x, y0 + 5, top - 3, glass); m.set(x, y0, top - 2, dark); }
        }
        if (s.suppressor()) for (int y = b1; y < b1 + muzzleExtra; y++) for (int x = 2; x <= 5; x++) for (int z = bz - 1; z <= bz + 2; z++) if (!((x == 2 || x == 5) && (z == bz - 1 || z == bz + 2))) m.set(x, y, z, (y - b1) % 4 == 0 ? steel : dark);
        int mount = Math.min(r1 + Math.max(2, guard - 6), guard > 0 ? r1 + guard - 6 : r1 - 6);
        if (s.flashlight()) light(m, mount, bz + 4);
        if (s.laser()) { int ly = s.flashlight() ? mount - 6 : mount; for (int y = ly; y < ly + 5; y++) for (int x = 3; x <= 4; x++) m.set(x, y, bz + 4, dark); m.set(3, ly + 5, bz + 4, red); m.set(4, ly + 5, bz + 4, red); }
        return new ItemModels.Model(m, gx, gy, gz);
    }

    static int shade(int rgb, float f) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * f)), g = Math.min(255, (int) (((rgb >> 8) & 255) * f)), b = Math.min(255, (int) ((rgb & 255) * f));
        return r << 16 | g << 8 | b;
    }
}
