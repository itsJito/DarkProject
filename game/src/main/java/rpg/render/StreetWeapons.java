package rpg.render;

import astratto.voxel.VoxModel;

/**
 * The city's melee weapons at 1/64 m (GDD 3.3.2.2: baton, pool cue, baseball bat, knife, axe), each built to its real
 * proportions: an aluminium bat with grip tape and a printed band, a two-piece cue with a brass joint and a chalked tip,
 * an expandable steel baton with a ridged rubber handle, a folding utility knife and a fire axe with a painted head and a
 * fibreglass handle. The models stand along +y with the hand's grip point where a person holds them.
 */
public final class StreetWeapons {
    private StreetWeapons() { }

    public static ItemModels.Model of(String id) {
        return switch (id) {
            case "bat" -> bat();
            case "pool_cue" -> cue();
            case "nightstick" -> baton();
            case "knife" -> knife();
            case "axe" -> axe();
            default -> null;
        };
    }

    private static int mat(int rgb) { return ItemModels.mat(rgb); }
    private static int metal(int rgb) { return ItemModels.metal(rgb); }
    private static int sh(int c, float f) { return ItemModels.sh(c, f); }

    /** A round cross-section of radius r about (cx + 0.5, cz + 0.5), lit a touch darker away from the light. */
    private static void disc(VoxModel m, float cx, float cz, int y, float r, int c) {
        int lo = (int) Math.floor(-r - 1), hi = (int) Math.ceil(r + 1);
        for (int x = lo; x <= hi; x++) for (int z = lo; z <= hi; z++) {
            float dx = x + 0.5f - 0.5f, dz = z + 0.5f - 0.5f;
            if (dx * dx + dz * dz > r * r + 0.25f) continue;
            float side = (dx - dz) / Math.max(0.5f, r);
            m.set((int) cx + x, y, (int) cz + z, side > 0.45f ? sh(c, 0.86f) : side < -0.45f ? sh(c, 1.08f) : c);
        }
    }

    /** An aluminium baseball bat (0.84 m): knob, taped handle, the taper and the barrel with a printed band, a rounded end. */
    static ItemModels.Model bat() {
        int len = 54, w = 11, c = 5;
        VoxModel m = new VoxModel(w, len, w);
        int alu = metal(0xB9C0C8), tape = mat(0x1B1C1F), band = mat(0x2B5BAA), knob = metal(0x8E959E);
        for (int y = 0; y < len; y++) {
            float r; int col;
            if (y < 2) { r = 2.8f; col = knob; }
            else if (y < 21) { r = 1.5f; col = (y % 3 == 0) ? sh(tape, 1.25f) : tape; }
            else if (y < 34) { r = 1.6f + (y - 21) / 13f * 1.9f; col = alu; }
            else { r = 3.5f - Math.max(0, y - 51) * 0.9f; col = y >= 39 && y <= 44 ? (y == 39 || y == 44 ? mat(0xE8E8EA) : band) : alu; }
            disc(m, c, c, y, r, col);
        }
        return new ItemModels.Model(m, c + 0.5f, 9, c + 0.5f);
    }

    /** A two-piece pool cue (1.45 m): a rubber bumper, the dark butt with maple points, a brass joint, the maple shaft tapering to a white ferrule and a chalked tip. */
    static ItemModels.Model cue() {
        int len = 93, w = 7, c = 3;
        VoxModel m = new VoxModel(w, len, w);
        int butt = mat(0x2A1810), maple = mat(0xE0C48E), inlay = mat(0xD8B878), brass = metal(0xC9A23E);
        for (int y = 0; y < len; y++) {
            float r; int col;
            if (y < 2) { r = 2.1f; col = mat(0x111111); }
            else if (y < 30) {
                r = 2.1f - (y - 2) / 28f * 0.4f;
                // the butt's four maple points reaching up into the dark wood
                col = y > 18 && y < 29 && (y - 18) % 3 != 2 ? inlay : y == 8 || y == 9 ? mat(0x7A1A1A) : butt;
            }
            else if (y < 32) { r = 1.75f; col = brass; }
            else if (y < 89) { r = 1.6f - (y - 32) / 57f * 0.85f; col = (y * 5) % 17 == 0 ? sh(maple, 0.9f) : maple; }
            else if (y < 91) { r = 0.75f; col = mat(0xF2F1EC); }
            else { r = 0.7f; col = mat(0x3A6EC8); }
            disc(m, c, c, y, r, col);
        }
        return new ItemModels.Model(m, c + 0.5f, 12, c + 0.5f);
    }

    /** An expandable steel baton (0.6 m): a ridged black rubber handle, two telescoped steel sections and a round tip. */
    static ItemModels.Model baton() {
        int len = 39, w = 7, c = 3;
        VoxModel m = new VoxModel(w, len, w);
        int rubber = mat(0x1F2023), steel = metal(0x33363B), steel2 = metal(0x45494F);
        for (int y = 0; y < len; y++) {
            float r; int col;
            if (y < 1) { r = 1.7f; col = metal(0x2A2C30); }
            else if (y < 15) { r = y % 2 == 0 ? 1.75f : 1.5f; col = rubber; }
            else if (y < 16) { r = 1.4f; col = steel2; }
            else if (y < 26) { r = 1.15f; col = steel; }
            else if (y < 27) { r = 1.05f; col = steel2; }
            else if (y < 37) { r = 0.85f; col = steel; }
            else { r = 1.35f; col = steel2; }
            disc(m, c, c, y, r, col);
        }
        return new ItemModels.Model(m, c + 0.5f, 6, c + 0.5f);
    }

    /** A folding utility knife (0.2 m): a grooved black handle with steel bolsters and a clip-point blade, its edge brighter. */
    static ItemModels.Model knife() {
        int len = 15, w = 3, d = 6;
        VoxModel m = new VoxModel(w, len, d);
        int grip = mat(0x2C3036), bolster = metal(0x9AA0A8), blade = metal(0xCDD2D8), edge = metal(0xEEF1F4);
        for (int y = 0; y < 7; y++) for (int x = 0; x < 3; x++) for (int z = 1; z < 5; z++) {
            boolean b = y == 0 || y == 6;
            m.set(x, y, z, b ? bolster : (y % 2 == 0 && x != 1) ? sh(grip, 1.2f) : grip);
        }
        // the blade: one voxel thick, its width tapering to the clipped point; the cutting edge along the lower side
        for (int y = 7; y < len; y++) {
            int top = 4, bottom = 1 + Math.max(0, (y - 11));
            if (y >= 12) top = 4 - (y - 12);
            for (int z = bottom; z <= top; z++) m.set(1, y, z, z == bottom ? edge : blade);
        }
        return new ItemModels.Model(m, 1.5f, 3, 3f);
    }

    /** A fire axe (0.9 m): a yellow fibreglass handle with a black grip, a red-painted head with a steel edge and a pick. */
    static ItemModels.Model axe() {
        int len = 58, w = 26, c = 12, d = 5, cz = 2;
        VoxModel m = new VoxModel(w, len, d);
        int glass = mat(0xE2B81E), grip = mat(0x17181A), paint = mat(0xB3211E), steel = metal(0xC8CCD2);
        for (int y = 0; y < 52; y++) for (int x = 0; x < 3; x++) for (int z = 1; z < 4; z++) {
            if ((x == 0 || x == 2) && (z == 1 || z == 3)) continue;   // an oval section
            int col = y < 17 ? (y % 4 == 0 ? sh(grip, 1.3f) : grip) : (x + z) % 2 == 0 ? glass : sh(glass, 0.92f);
            m.set(c + x - 1, y, z, col);
        }
        // the head: the eye about the handle's top, the blade out to +x widening to its edge, the pick to -x tapering
        for (int y = 46; y < 58; y++) for (int z = 0; z < d; z++) for (int dx = -1; dx <= 1; dx++) m.set(c + dx, y, z, paint);
        for (int k = 2; k <= 11; k++) {
            int half = 3 + (k * 4) / 11;                     // the blade's height grows towards the edge
            int thick = k < 7 ? 1 : 0;                       // and it thins: three voxels deep, then one
            for (int y = 52 - half; y <= 52 + half; y++) for (int z = cz - thick; z <= cz + thick; z++)
                m.set(c + k, Math.max(0, Math.min(len - 1, y)), z, k >= 10 ? steel : paint);
        }
        for (int k = 2; k <= 9; k++) {
            int half = Math.max(0, 2 - k / 4);
            for (int y = 51 - half; y <= 51 + half + (k < 5 ? 1 : 0); y++) m.set(c - k, y, cz, k >= 8 ? steel : paint);
        }
        return new ItemModels.Model(m, c + 0.5f, 10, cz + 0.5f);
    }
}
