package rpg.render;

import rpg.render.Meshes.Boxes;

/** Sixteen hair and sixteen facial hair styles. Head space is a unit cube facing negative Z.
 * The lower lengths use the neck pivot. Each box's shade multiplies the selected hair colour. */
public final class HairMeshes {
    private HairMeshes() {}

    /** A sixteenth: one texel of the head. */
    private static final float U = 1f / 16f;

    // head landmarks (head units)
    private static final float TOP = 0.5f, BROW = 0.12f, EAR_TOP = 0.0f, EAR_BOTTOM = -0.25f, JAW = -0.5f;

    /**
     * facial hair laid as
     * strands a sixteenth of the head wide: each its own shade (a lighter tip, darker roots between), the lower ones ending
     * raggedly a fraction short or long, so a beard reads as hair rather than a block.
     */
    private static void strands(Boxes b, float x0, float y0, float z0, float x1, float y1, float z1, float shade) {
        float lo = Math.min(x0, x1), hi = Math.max(x0, x1), w = hi - lo;
        int n = Math.max(1, Math.round(w / U));
        float bottom = Math.min(y0, y1), top = Math.max(y0, y1);
        for (int i = 0; i < n; i++) {
            float sx0 = lo + w * i / n, sx1 = lo + w * (i + 1) / n;
            int h = (int) ((Math.round(sx0 * 97) * 2654435761L + Math.round(bottom * 53)) >>> 7) & 7;
            float k = shade * (0.88f + h * 0.022f);
            // Only extend free tips. Shortening a shared edge opens holes at the jaw.
            float ragged = bottom < JAW ? -(h % 3) * 0.17f * U : 0;
            // Curve the chin towards the cheeks and break up the flat front plane.
            float edge=Math.abs((sx0+sx1)*.5f);
            if(bottom<JAW && w>.32f) ragged+=Math.min((JAW-bottom)*.5f,edge*edge*.36f);
            float relief=(h%4)*.004f;
            box(b, sx0, bottom + ragged, Math.min(z0,z1)-relief, sx1, top, Math.max(z0,z1), k);
            // a lighter tip on the outermost face of every other strand
            if (h % 2 == 0 && top - bottom > 1.5f * U) box(b, sx0, bottom + ragged, Math.min(z0, z1) - relief - 0.004f, sx1, bottom + ragged + U, Math.min(z0, z1), Math.min(1.06f, k * 1.12f));
        }
    }

    private static void box(Boxes b, float x0, float y0, float z0, float x1, float y1, float z1, float shade) {
        b.add((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2, Math.abs(x1 - x0), Math.abs(y1 - y0), Math.abs(z1 - z0), shade);
    }

    /** A close cap over the crown and down the back and sides to a line (thickness t), the face left clear. */
    private static void cap(Boxes b, float t, float backDown, float sideDown, float frontLine, float shade) {
        box(b, -0.5f - t, TOP, -0.5f - t * 0.5f, 0.5f + t, TOP + t, 0.5f + t, shade);                          // crown
        box(b, -0.5f - t, backDown, 0.5f, 0.5f + t, TOP, 0.5f + t, shade * 0.96f);                               // back
        box(b, -0.5f - t, sideDown, frontLine, -0.5f, TOP, 0.5f, shade * 0.94f);                                 // sides
        box(b, 0.5f, sideDown, frontLine, 0.5f + t, TOP, 0.5f, shade * 0.94f);
        // Shorter corners above the temples and a darker root at each side.
        for (int i = 0; i < 8; i++) {
            float x = -0.5f + i * 2 * U;
            float arch = Math.abs(i - 3.5f) / 3.5f;
            float root = TOP - (2.35f - arch * arch + .16f*(i%3)) * U;
            box(b,x,TOP+t-.004f,-.43f,x+1.8f*U,TOP+t+.006f*(1+i%3),.39f,shade*(.96f+.04f*(i%3)));
            box(b, x, root, -0.5f - t - (i % 3) * 0.006f, x + 2 * U, TOP + t * 0.75f, -0.49f,
                    shade * (1.06f - 0.14f * arch));
        }
    }

    /** Small staggered boxes over the surface: curls or texture. */
    private static void bumps(Boxes b, float y0, float y1, float step, float size, float shade, int seed) {
        int k = seed;
        for (float x = -0.5f; x <= 0.5f; x += step) for (float z = -0.45f; z <= 0.5f; z += step) {
            k = k * 1103515245 + 12345;
            float h = size * (0.6f + ((k >>> 16) & 7) / 10f);
            box(b, x - step * 0.45f, TOP, z - step * 0.45f, x + step * 0.45f, TOP + h, z + step * 0.45f, shade * (0.85f + ((k >>> 20) & 3) * 0.05f));
        }
        for (float y = y0; y <= y1; y += step) for (float x = -0.5f; x <= 0.5f; x += step) {
            k = k * 1103515245 + 12345;
            float h = size * (0.5f + ((k >>> 16) & 7) / 12f);
            box(b, x - step * 0.45f, y - step * 0.45f, 0.5f, x + step * 0.45f, y + step * 0.45f, 0.5f + h, shade * (0.85f + ((k >>> 20) & 3) * 0.05f));
        }
    }

    /**
     * The hair on the head itself (head space) for a style catalog (0 is Bald), the same catalog for
     * both sexes; long hair falls a little longer on women. What hangs below the jaw comes from {@link #hang}.
     */
    public static Boxes head(boolean female, int style) {
        Boxes b = new Boxes();
        float t = 1.5f * U;
        switch (style) {
            case 0 -> { }                                          // Bald
            case 1 -> {                                            // Clipped Short: an even short clip over the whole head
                cap(b, U * 0.7f, EAR_TOP + U, EAR_TOP + 2 * U, -0.32f, 0.88f);
                box(b, -0.47f, TOP, -0.47f, 0.47f, TOP + U, 0.44f, 0.92f);
            }
            case 2 -> {                                            // Combed Back: smooth, lifted off the brow and laid back
                cap(b, U, EAR_TOP - U, EAR_TOP, -0.34f, 0.95f);
                for (int i = 0; i < 5; i++) {
                    float z0 = -0.5f + i * 0.2f, h = (2.6f - i * 0.35f) * U;
                    box(b, -0.48f, TOP, z0, 0.48f, TOP + h, z0 + 0.21f, 0.97f - (i & 1) * 0.04f);
                }
                for (float x = -0.36f; x <= 0.37f; x += 0.18f) box(b, x - 0.2f * U, TOP + 0.3f * U, -0.5f, x + 0.2f * U, TOP + 2.7f * U, 0.3f, 0.78f);   // comb lines
                box(b, -0.48f, TOP - U, -0.5f - 1.5f * U, 0.48f, TOP + 2.6f * U, -0.49f, 1f);
            }
            case 3 -> {                                            // Combed Forward: brushed down into a fringe over the brow
                cap(b, t, EAR_TOP - U, EAR_TOP, -0.36f, 0.95f);
                box(b, -0.5f, TOP, -0.5f, 0.5f, TOP + 2 * U, 0.5f, 0.98f);
                for (int i = 0; i < 8; i++) {
                    float x = -0.5f + i * 2 * U;
                    float tip = BROW + (1.65f + ((i * 5) % 3) * 0.48f) * U;
                    strands(b, x, tip, -0.5f - (1.7f + (i & 1) * 0.33f) * U, x + 2 * U, TOP + 2 * U, -0.48f, 1f);
                }
            }
            case 4 -> {                                            // Conservative Part: a neat side part, the top swept across
                cap(b, U, EAR_TOP - U, EAR_TOP, -0.34f, 0.94f);
                box(b, -0.5f - U, TOP, -0.5f, -0.2f, TOP + 1.5f * U, 0.5f, 0.95f);        // the short side of the part
                box(b, -0.2f + 0.6f * U, TOP, -0.52f, 0.5f + U, TOP + 3 * U, 0.48f, 0.99f); // the swept side, fuller
                box(b, -0.2f, TOP + 0.01f, -0.5f, -0.2f + 0.6f * U, TOP + 0.6f * U, 0.42f, 0.45f);   // the part line
                box(b, -0.2f, TOP - 2 * U, -0.5f - 1.5f * U, 0.5f + U, TOP + 3 * U, -0.49f, 1f);    // the front, lifted over
            }
            case 5 -> {                                            // Corn Rows: tight braided rows from the brow to the nape
                for (int r = 0; r < 7; r++) {
                    float x = -0.42f + r * 0.14f, w = 0.86f * U;
                    box(b, x - w, TOP - 1.5f * U, -0.55f, x + w, TOP + U, -0.47f, 0.88f);
                    for (int k = 0; k < 8; k++) {
                        float z = -0.48f + k * 0.125f;
                        box(b, x - w, TOP, z, x + w, TOP + 1.2f * U, z + 0.11f, (k & 1) == 0 ? 0.92f : 0.82f);
                    }
                    for (int k = 0; k < 5; k++) {
                        float y = TOP - 0.03f - k * 0.11f;
                        box(b, x - w, y - 0.1f, 0.5f, x + w, y, 0.5f + 1.2f * U, (k & 1) == 0 ? 0.9f : 0.8f);
                    }
                }
            }
            case 6 -> {                                            // Curly Short: a close head of tight curls
                cap(b, U, EAR_TOP, EAR_TOP + U, -0.36f, 0.86f);
                bumps(b, EAR_TOP, TOP, 0.11f, 2.2f * U, 0.95f, 5);
                for (float x = -0.42f; x <= 0.43f; x += 0.14f) box(b, x - 0.05f, TOP - 3 * U, -0.5f - 1.5f * U, x + 0.05f, TOP, -0.5f, 0.9f + ((int) (x * 50) & 1) * 0.06f);
            }
            case 7 -> {                                            // Fade: short on top, the sides faded down to skin (painted)
                box(b, -0.46f, TOP, -0.48f, 0.46f, TOP + 2 * U, 0.46f, 0.95f);
                box(b, -0.5f - 0.5f * U, TOP - 3 * U, -0.36f, 0.5f + 0.5f * U, TOP, 0.5f + 0.5f * U, 0.9f);
                box(b, -0.46f, TOP - 2 * U, -0.5f - U, 0.46f, TOP + 2 * U, -0.48f, 0.97f);
            }
            case 8 -> {                                            // Flat Top: a square-cut block standing level on top
                box(b, -0.47f, TOP, -0.49f, 0.47f, TOP + 6 * U, 0.47f, 0.96f);
                box(b, -0.47f, TOP + 6 * U - 0.3f * U, -0.49f, 0.47f, TOP + 6 * U, 0.47f, 1.04f);   // the level deck catches the light
                box(b, -0.5f - 0.5f * U, TOP - 3 * U, -0.36f, 0.5f + 0.5f * U, TOP, 0.5f + 0.5f * U, 0.9f);
                box(b, -0.47f, TOP - 2 * U, -0.5f - U, 0.47f, TOP + 6 * U, -0.48f, 0.98f);
            }
            case 9, 10 -> {                                        // Long and Straight / Long and Wavy: the head's part
                boolean wavy = style == 10;
                cap(b, t, JAW, JAW, -0.4f, 1f);
                box(b, -0.5f, TOP, -0.5f, 0.5f, TOP + 2 * U, 0.5f, 0.98f);
                box(b, -U * 0.5f, TOP + 0.005f, -0.5f, U * 0.5f, TOP + 2.2f * U, 0.1f, 0.55f);       // a centre part
                for (int sd = -1; sd <= 1; sd += 2) {
                    int n = wavy ? 6 : 1;
                    for (int i = 0; i < n; i++) {
                        float y1 = TOP - (TOP - JAW) * i / n, y0 = TOP - (TOP - JAW) * (i + 1) / n, o = wavy ? ((i & 1) == 0 ? 1 : 0) * U : 0;
                        float x0 = sd < 0 ? -0.5f - 2.5f * U - o : 0.5f, x1 = sd < 0 ? -0.5f : 0.5f + 2.5f * U + o;
                        box(b, x0, y0, -0.42f - o, x1, y1 + (i == 0 ? 0 : 0.016f), 0.52f + t + 0.24f * o, wavy ? 0.93f + (i & 1) * 0.06f : 0.98f);
                    }
                }
                for (int sd = -1; sd <= 1; sd += 2) box(b, sd < 0 ? -0.5f - U : 0.12f, BROW + U, -0.5f - 2 * U, sd < 0 ? -0.12f : 0.5f + U, TOP, -0.48f, 0.98f);
            }
            case 11 -> {                                           // Medium Dreads: roots in sections, locs to the shoulders
                cap(b, U, EAR_TOP, EAR_TOP, -0.36f, 0.84f);
                for (float x = -0.42f; x <= 0.43f; x += 0.14f) for (float z = -0.35f; z <= 0.43f; z += 0.14f)
                    box(b, x - U * 1.2f, TOP, z - U * 1.2f, x + U * 1.2f, TOP + 2 * U, z + U * 1.2f, 0.84f + ((int) ((x + z) * 20) & 1) * 0.08f);
                for (float x = -0.42f; x <= 0.43f; x += 0.14f) box(b, x - U * 1.2f, BROW + U, -0.5f - 2.4f * U, x + U * 1.2f, TOP + U, -0.5f, 0.86f);
                for (int sd = -1; sd <= 1; sd += 2) for (float z = -0.3f; z <= 0.45f; z += 0.15f)
                    box(b, sd * 0.53f - U * 1.1f, JAW, z - U * 1.1f, sd * 0.53f + U * 1.1f, TOP, z + U * 1.1f, 0.84f);
            }
            case 12 -> {                                           // Messy: uneven tufts pushed every way
                cap(b, t, EAR_TOP - 2 * U, EAR_TOP - U, -0.36f, 0.93f);
                int k = 23;
                for (int i = 0; i < 5; i++) for (int j = 0; j < 5; j++) {
                    k = k * 1103515245 + 12345;
                    float x = -0.4f + i * 0.2f, z = -0.4f + j * 0.2f, h = (2 + ((k >>> 16) & 3)) * U;
                    float lx = (((k >>> 18) & 3) - 1.5f) * 0.03f, lz = (((k >>> 20) & 3) - 1.5f) * 0.03f;
                    box(b, x - 0.09f + lx, TOP, z - 0.09f + lz, x + 0.09f + lx, TOP + h, z + 0.09f + lz, 0.88f + ((k >>> 22) & 3) * 0.04f);
                }
                for (int i = 0; i < 5; i++) {
                    k = k * 1103515245 + 12345;
                    float x = -0.4f + i * 0.2f;
                    box(b, x - 0.1f, BROW + (2 + ((k >>> 16) & 3)) * U, -0.5f - 2 * U, x + 0.1f, TOP + U, -0.48f, 0.95f);
                }
            }
            case 13 -> {                                           // Pompadour: high volume at the front, swept up and back
                cap(b, U, EAR_TOP - U, EAR_TOP, -0.34f, 0.9f);
                for (int i = 0; i < 5; i++) {
                    float z0 = -0.56f + i * 0.21f, h = (4.9f - i * 0.91f) * U;
                    box(b, -0.44f, TOP, z0, 0.44f, TOP + h, z0 + 0.22f, 0.98f - i * 0.02f);
                }
                box(b, -0.44f, TOP + 3.1f * U, -0.6f, 0.44f, TOP + 5.1f * U, -0.36f, 1.04f);     // the roll's crest
                box(b, -0.44f, TOP - 2 * U, -0.5f - 1.3f * U, 0.44f, TOP + 3.1f * U, -0.48f, 0.97f);
            }
            case 14 -> {                                           // Ponytail: pulled back tight, tied high enough to swing
                cap(b, U * 1.1f, EAR_TOP - 2 * U, EAR_TOP, -0.36f, 0.97f);
                box(b, -0.5f, TOP, -0.5f, 0.5f, TOP + 1.5f * U, 0.5f, 0.98f);
                for (float x = -0.36f; x <= 0.37f; x += 0.12f) box(b, x - 0.2f * U, TOP + 0.3f * U, -0.5f, x + 0.2f * U, TOP + 1.7f * U, 0.5f, 0.84f);   // drawn back
                gather(b);
            }
            case 15 -> {                                           // Small Afro: a rounded, even halo of tight curls
                float r = 3 * U;
                box(b, -0.5f - r, EAR_TOP - 2 * U, -0.38f, 0.5f + r, TOP + r, 0.5f + r, 0.93f);
                box(b, -0.5f - r * 0.6f, TOP, -0.5f - r * 0.6f, 0.5f + r * 0.6f, TOP + r * 1.5f, 0.5f + r * 0.6f, 0.95f);
                box(b, -0.5f, TOP - 3 * U, -0.5f - 2 * U, 0.5f, TOP + r, -0.36f, 0.94f);
                for (int i = -4; i <= 4; i++) {
                    float x = i * 0.125f, curve = i * i * 0.008f;
                    box(b, x - U, TOP - 0.21f + curve * 0.5f, -0.69f + curve, x + U,
                            TOP + 0.265f - curve, -0.44f, 0.87f + Math.floorMod(i * 5, 3) * 0.085f);
                }
                int k = 41;
                for (float x = -0.5f; x <= 0.51f; x += 0.125f) for (float z = -0.45f; z <= 0.5f; z += 0.125f) {
                    k = k * 1103515245 + 12345;
                    box(b, x - 0.05f, TOP + r * 1.5f, z - 0.05f, x + 0.05f, TOP + r * 1.5f + (0.6f + ((k >>> 16) & 3) * 0.3f) * U, z + 0.05f, 0.86f + ((k >>> 20) & 3) * 0.05f);
                }
            }
            default -> { }
        }
        return b;
    }

    /**
     * What hangs below the jaw (torso space, in head units: the origin at the top of the neck, -z forward): the length
     * of long hair down the back and over the shoulders, a tail or locs. Empty for short styles.
     */
    public static boolean hasFall(int style) {
        return style == 9 || style == 10 || style == 11 || style == 14;
    }

    public static Boxes hardHat() {
        Boxes b=new Boxes();
        b.span(-.56f,.28f,-.56f,.56f,.56f,.56f,0xF6AE16);
        b.span(-.61f,.25f,-.78f,.61f,.31f,.61f,0xFFBE24);
        b.span(-.49f,.56f,-.49f,.49f,.68f,.49f,0xFFCB36);
        for(int i=-1;i<=1;i++) b.span(.22f*i-.04f,.68f,-.43f,.22f*i+.04f,.735f,.43f,0xF4B32A);
        return b;
    }

    /**
     * A ballistic helmet's shell, standing clear of the head (head units): a crown with a raised dome, sides down over the
     * ears, the back down to the nape, a brow band and a lip over the eyes, the face open. The Military's carries a cloth
     * cover and its band; the tactical team's a rail on each side and the mount at the front.
     */
    public static Boxes helmet(boolean military) {
        Boxes b = new Boxes();
        float t = 0.1f, o = 0.5f + t;
        int shell = military ? 0x5C6539 : 0x3A3D44, low = military ? 0x434A29 : 0x2A2C32, rim = military ? 0x30351E : 0x1E2024;
        b.span(-o, TOP, -o, o, TOP + 0.13f, o, shell);                       // crown
        b.span(-o + 0.14f, TOP + 0.13f, -o + 0.14f, o - 0.14f, TOP + 0.21f, o - 0.14f, shell);   // the dome
        for (int s = -1; s <= 1; s += 2) {
            b.span(s * 0.5f, -0.2f, -0.44f, s * o, TOP, o, low);              // over the ears
            b.span(s * 0.5f, -0.26f, -0.44f, s * (o + 0.025f), -0.18f, o + 0.025f, rim);   // the flared edge
        }
        b.span(-o, -0.24f, 0.5f, o, TOP, o, low);                              // the back, down to the nape
        b.span(-o - 0.025f, -0.3f, 0.5f, o + 0.025f, -0.22f, o + 0.025f, rim);
        b.span(-o, 0.17f, -o, o, TOP, -0.5f, shell);                           // the brow
        b.span(-o - 0.02f, 0.12f, -o - 0.07f, o + 0.02f, 0.19f, -0.5f, rim);   // the lip over the eyes
        if (military) {
            int band = 0x2A2E1B, mottle = 0x7A8450;
            for (int s = -1; s <= 1; s += 2) b.span(s * 0.5f, 0.3f, -o, s * (o + 0.012f), 0.38f, o + 0.012f, band);
            b.span(-o - 0.012f, 0.3f, -o - 0.012f, o + 0.012f, 0.38f, -o, band);
            b.span(-o - 0.012f, 0.3f, o, o + 0.012f, 0.38f, o + 0.012f, band);
            b.span(-0.3f, TOP + 0.21f, -0.1f, -0.05f, TOP + 0.215f, 0.15f, mottle);
            b.span(0.08f, TOP + 0.13f, 0.32f, 0.36f, TOP + 0.135f, 0.5f, mottle);
        } else {
            int rail = 0x15161A, mount = 0x0C0D10;
            for (int s = -1; s <= 1; s += 2) b.span(s * o, 0.05f, -0.3f, s * (o + 0.05f), 0.16f, 0.36f, rail);
            b.span(-0.13f, 0.24f, -o - 0.06f, 0.13f, 0.44f, -o, mount);      // the mount for night vision
            b.span(-0.07f, TOP + 0.21f, 0.18f, 0.07f, TOP + 0.24f, 0.32f, 0x6A6E5E);   // the IR patch
        }
        return b;
    }

    /** Below a fitted cap, join the exposed locks to the scalp without a raised crown. */
    public static Boxes underCap(int style) {
        Boxes b = new Boxes();
        if (style == 14) {
            gather(b);
            box(b, -0.525f, -0.14f, 0.47f, 0.525f, 0.4f, 0.545f, 0.92f);   // or the tail's growin' outta bare scalp
        } else if (hasFall(style)) {
            box(b, -0.53f, JAW, 0.48f, 0.53f, 0.28f, 0.575f, 0.91f);
            for (int side : new int[]{-1, 1})
                box(b, side * 0.49f, JAW, -0.29f, side * 0.60f, 0.28f, 0.49f, 0.96f);
        }
        return b;
    }

    /** Hair pulled into the tie, and the tie. Same spot with a hat on. */
    private static void gather(Boxes b) {
        box(b, -0.3f, -0.12f, 0.5f, 0.3f, 0.24f, 0.585f, 0.95f);
        box(b, -0.19f, -0.07f, 0.5f, 0.19f, 0.19f, 0.61f, 1f);
        box(b, -0.115f, -0.035f, 0.55f, 0.115f, 0.145f, 0.675f, 0.35f);
    }

    public static Boxes hang(boolean female, int style) {
        Boxes b = new Boxes();
        float back = 0.42f;   // the back of the head, behind the neck
        switch (style) {
            case 9, 10 -> {
                float len = female ? 1.5f : 1.1f;
                boolean wavy = style == 10;
                int steps = wavy ? 7 : 1;
                for (int i = 0; i < steps; i++) {
                    float y0 = -len * (i + 1) / steps, y1 = -len * i / steps, o = wavy ? ((i & 1) == 0 ? 0.04f : -0.02f) : 0;
                    float narrow = wavy ? i * 0.01f : 0;
                    for (int lock = 0; lock < 9; lock++) {
                        float width = (1.12f - 2 * narrow) / 9;
                        float x = -0.56f + narrow + lock * width;
                        float relief = ((lock * 7 + 3) % 5) * 0.008f;
                        float tip = i + 1 == steps ? Math.abs(lock - 4) * 0.023f + relief : 0;
                        // Bury the shared end faces inside the adjacent wave. Exposed coplanar
                        // faces shimmer at grazing angles as the neck moves.
                        float overlap = i == 0 ? 0.065f : 0.018f;
                        box(b, x, y0 + tip, back - 0.04f + o - relief, x + width, y1 + overlap,
                                back + 0.14f + o + relief, 0.88f + relief * 4 + (i & 1) * 0.04f);
                    }
                }
                float fl = female ? 0.8f : 0.5f;
                for (int sd = -1; sd <= 1; sd += 2) {
                    int n = wavy ? 4 : 1;
                    for (int i = 0; i < n; i++) {
                        float y0 = -fl * (i + 1) / n, y1 = -fl * i / n, o = wavy ? ((i & 1) == 0 ? 0.02f : -0.01f) : 0;
                        box(b, sd < 0 ? -0.66f - o : 0.48f + o, y0, -0.22f - o, sd < 0 ? -0.48f - o : 0.66f + o, y1 + 0.025f, 0.15f + o, 0.95f);
                    }
                }
            }
            case 11 -> {
                int k = 9;
                for (float x = -0.5f; x <= 0.51f; x += 0.125f) for (int row = 0; row < 2; row++) {
                    k = k * 1103515245 + 12345;
                    float len = (female ? 0.75f : 0.6f) - ((k >>> 16) & 7) * 0.03f, z = back + 0.02f + row * 0.1f;
                    box(b, x - U * 1.1f, -len, z - U * 1.1f, x + U * 1.1f, 0.05f, z + U * 1.1f, 0.82f + ((k >>> 20) & 3) * 0.05f);
                }
                for (int sd = -1; sd <= 1; sd += 2) for (int i = 0; i < 3; i++) box(b, sd * 0.56f - U, -0.45f + i * 0.06f, -0.2f + i * 0.12f, sd * 0.56f + U, 0.0f, -0.12f + i * 0.12f, 0.84f);
            }
            case 14 -> {
                // David: zero down here is the bottom of the head, so the tail starts half a head UP, out the tie. It used to float
                float up = 0.5f, end = female ? -0.9f : -0.6f, mid = (up - 0.4f + end) / 2;
                box(b, -0.12f, up - 0.12f, 0.64f, 0.12f, up + 0.17f, 0.8f, 1f);
                box(b, -0.155f, up - 0.42f, 0.5f, 0.155f, up + 0.08f, 0.83f, 0.98f);
                box(b, -0.17f, mid, 0.49f, 0.17f, up - 0.38f, 0.79f, 0.95f);
                box(b, -0.14f, end, 0.43f, 0.14f, mid + 0.04f, 0.72f, 0.92f);
                for (int i = -1; i <= 1; i++) {
                    box(b, i * 0.092f - 0.045f, end - 0.15f + Math.abs(i) * 0.06f, 0.45f, i * 0.092f + 0.045f, end + 0.03f, 0.67f, 0.86f + i * 0.04f);   // the ends, uneven
                    box(b, i * 0.1f - 0.014f, up - 0.4f, 0.8f, i * 0.1f + 0.014f, up + 0.05f, 0.838f, 0.8f);
                    box(b, i * 0.11f - 0.014f, mid + 0.02f, 0.76f, i * 0.11f + 0.014f, up - 0.4f, 0.798f, 0.78f);
                }
            }
            default -> { }
        }
        return b;
    }

    /** Whether a style clips or fades the sides and back (the skin painter lays a fade of short hair on them). */
    public static boolean shavedSides(boolean female, int style) { return style == 7 || style == 8; }
    /** How far down the head (texel rows from the top) the painted hair reaches at the back and the sides; 0 for bald. */
    public static int scalpRows(boolean female, int style) {
        return switch (style) {
            case 0 -> 0;
            case 1, 7, 8 -> 7;
            case 2, 3, 4, 6, 12, 13, 14 -> 9;
            case 5 -> 10;
            default -> 16;
        };
    }

    // ------------------------------------------------------------------ facial hair (sixteen presets, 0 Clean Shaven)
    /**
     * Facial hair as volume (head space). The 5 O'Clock Shadow is painted, not modelled; moustaches and goatees are small
     * volumes on the face; beards hang from the jaw with their length.
     */
    public static Boxes beard(int index) {
        Boxes b = new Boxes();
        float f = -0.5f;   // the face
        switch (index) {
            case 2 -> {                                             // Balbo: a moustache apart from a chin beard and soul patch
                moustache(b, 0.3f, 1.4f * U, 0.98f);
                strands(b, -0.26f, JAW - 3 * U, f - 2 * U, 0.26f, -0.42f, f + 0.08f, 0.95f);
                strands(b, -0.06f, -0.42f, f - 1.5f * U, 0.06f, -0.385f, f, 0.95f);
            }
            case 3 -> { moustache(b, 0.34f, 2.2f * U, 0.98f); strands(b, -0.2f, -0.29f, f - 1.6f * U, 0.2f, -0.22f, f, 0.96f); }   // Chevron: thick, over the lip
            case 4 -> {                                             // Chin Strap: a narrow line along the jaw, ear to ear
                for (int sd = -1; sd <= 1; sd += 2) {
                    strands(b, sd * 0.5f - U, -0.42f, f + 0.06f, sd * 0.5f + U, EAR_TOP, -0.1f, 0.95f);
                    strands(b, sd < 0 ? -0.52f : 0.36f, JAW - U, f - 1.5f * U, sd < 0 ? -0.36f : 0.52f, -0.4f, f + 0.12f, 0.95f);
                }
                strands(b, -0.36f, JAW - 2 * U, f - 1.5f * U, 0.36f, JAW + U, f + 0.08f, 0.95f);
            }
            case 5 -> { fullBeard(b, 3 * U, 0.96f); moustache(b, 0.36f, 1.4f * U, 0.98f); }       // Full Beard
            case 6 -> {                                             // Full Goatee: moustache joined round the mouth to the chin
                moustache(b, 0.3f, 1.4f * U, 0.98f);
                // the ring lies close to the face, the chin a little fuller
                strands(b, -0.3f, -0.4f, f - U, -0.22f, -0.24f, f, 0.96f); strands(b, 0.22f, -0.4f, f - U, 0.3f, -0.24f, f, 0.96f);
                strands(b, -0.3f, JAW - 3 * U, f - 1.4f * U, 0.3f, -0.4f, f + 0.08f, 0.95f);
            }
            case 7 -> {                                             // Handlebar Mustache: long, the ends curled up
                moustache(b, 0.34f, 1.5f * U, 0.98f);
                for (int sd = -1; sd <= 1; sd += 2) { strands(b, sd * 0.4f - U, -0.26f, f - 2 * U, sd * 0.4f + U, -0.14f, f, 0.97f); strands(b, sd * 0.45f - U, -0.14f, f - 2 * U, sd * 0.45f + U, -0.07f, f, 0.95f); }
            }
            case 8 -> {                                             // Hollywoodian: beard on the jaw and chin and a moustache, no sideburns
                moustache(b, 0.36f, 1.4f * U, 0.98f);
                strands(b, -0.48f, JAW - 3 * U, f - 2 * U, 0.48f, -0.4f, f + 0.16f, 0.96f);
                strands(b, -0.5f, -0.4f, f - 1.5f * U, -0.28f, -0.26f, f + 0.12f, 0.96f); strands(b, 0.28f, -0.4f, f - 1.5f * U, 0.5f, -0.26f, f + 0.12f, 0.96f);
            }
            case 9 -> {                                             // Horseshoe: down past the corners of the mouth to the jaw
                moustache(b, 0.38f, 1.5f * U, 0.98f);
                strands(b, -0.38f, JAW - U, f - 1.2f * U, -0.28f, -0.2f, f, 0.97f); strands(b, 0.28f, JAW - U, f - 1.2f * U, 0.38f, -0.2f, f, 0.97f);
            }
            case 10 -> {                                            // Long Beard: a full beard down onto the chest
                fullBeard(b, 5 * U, 0.96f);
                strands(b, -0.32f, JAW - 0.48f, f - 2.5f * U, 0.32f, JAW - 5 * U, f + 0.12f, 0.93f);
                strands(b, -0.24f, JAW - 0.64f, f - 2 * U, 0.24f, JAW - 0.48f, f + 0.06f, 0.9f);
                moustache(b, 0.4f, 1.6f * U, 0.99f);
            }
            case 11 -> {                                            // Mutton Chops: broad sideburns sweeping into the moustache, the chin bare
                for (int sd = -1; sd <= 1; sd += 2) {
                    strands(b, sd * 0.5f - U, -0.36f, f, sd * 0.5f + U, EAR_TOP, -0.08f, 0.96f);
                    strands(b, sd < 0 ? -0.52f : 0.34f, -0.38f, f - 2 * U, sd < 0 ? -0.34f : 0.52f, -0.2f, f + 0.1f, 0.95f);
                }
                moustache(b, 0.4f, 1.5f * U, 0.98f);
            }
            case 12 -> moustache(b, 0.28f, 0.6f * U, 0.95f);        // Pencil Mustache
            case 13 -> strands(b, -0.14f, JAW - 2 * U, f - 2 * U, 0.14f, -0.38f, f + 0.06f, 0.95f);   // Short Goatee: the chin only
            case 14 -> strands(b, -0.06f, -0.43f, f - 1.5f * U, 0.06f, -0.385f, f, 0.95f);              // Soul Patch: under the lower lip
            case 15 -> { fullBeard(b, 1.5f * U, 0.94f); moustache(b, 0.34f, 1.1f * U, 0.97f); }    // Trimmed Beard: close and tidy
            default -> { }   // 0 Clean Shaven; 1 the 5 O'Clock Shadow is painted on the skin
        }
        return b;
    }

    /** A beard that covers the jaw and cheeks and hangs below the chin by l, the lips and the mouth's corners left clear. */
    private static void fullBeard(Boxes b, float l, float shade) {
        float f = -0.5f;
        strands(b, -0.32f, JAW - l, f - 2 * U, 0.32f, -0.39f, f + 0.18f, shade);
        for (int side : new int[]{-1, 1})
            strands(b, side * 0.32f, JAW - l * 0.56f, f - 1.75f * U, side * 0.5f, -0.39f, f + 0.16f, shade * 0.94f);                 // the chin and under the mouth
        strands(b, -0.52f, -0.39f, f - 1.5f * U, -0.26f, -0.12f, f + 0.12f, shade * 0.98f);    // the cheeks, beside the mouth
        strands(b, 0.26f, -0.39f, f - 1.5f * U, 0.52f, -0.12f, f + 0.12f, shade * 0.98f);
        strands(b, -0.53f, -0.12f, f + 0.05f, -0.48f, EAR_TOP, -0.1f, shade * 0.95f);          // up into the sideburns
        strands(b, 0.48f, -0.12f, f + 0.05f, 0.53f, EAR_TOP, -0.1f, shade * 0.95f);
    }

    private static void moustache(Boxes b, float half, float thick, float shade) {
        // Lip row 13 starts at -5U. Keep the centre clear even during speech.
        float low = -4.85f * U, high = low + Math.min(thick, 1.35f * U);
        float wing = half - U;
        // A split crest above the centre of the lip.
        for(int side:new int[]{-1,1})
            box(b,side*.025f,high-.02f,-.585f,side*half*.63f,high+.016f,-.50f,shade*1.05f);
        strands(b, -wing, low, -0.5f - 1.25f * U, wing, high, -0.49f, shade);
        for (int side : new int[]{-1, 1})
            strands(b, side * wing, low - 0.3f * U, -0.5f - U, side * half, high - 0.35f * U, -0.49f, shade * 0.94f);
    }

    /** How dense the painted shadow of a facial-hair preset is on the skin - 0 none. */
    public static float stubble(int index) { return switch (index) { case 1 -> 0.42f; case 5, 10, 15 -> 0.3f; case 8 -> 0.22f; default -> 0; }; }
}
