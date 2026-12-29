package rpg.render;

import java.util.ArrayList;
import java.util.List;

/**
 * Model geometry built from boxes (the test map is greybox): a unit box, and merged box-sets - hairstyles, facial hair,
 * weapons - as 10-float vertices (position, colour with alpha, normal). Pieces are white or grey so the renderer's
 * per-instance tint colours them.
 */
public final class Meshes {
    private Meshes() {}

    /** A box set: {cx, cy, cz, sx, sy, sz, shade} each (shade multiplies the tint: 1 = full), or with a colour of its own. */
    public static final class Boxes {
        public final List<float[]> list = new ArrayList<>();
        /**
         * The vertex alpha given to the boxes added from now on: 1 for an ordinary model; for a plant mesh drawn as
         * foliage, the packed root its parts bend from (model.vert), or the rigid marker.
         */
        public float alpha = 1;
        public Boxes add(float cx, float cy, float cz, float sx, float sy, float sz, float shade) { list.add(new float[]{cx, cy, cz, sx, sy, sz, shade}); return this; }
        public Boxes add(float cx, float cy, float cz, float sx, float sy, float sz) { return add(cx, cy, cz, sx, sy, sz, 1); }
        /** A box in a colour (RGB), for models drawn untinted. */
        public Boxes rgb(float cx, float cy, float cz, float sx, float sy, float sz, int rgb) {
            if (alpha != 1) list.add(new float[]{cx, cy, cz, sx, sy, sz, ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, alpha});
            else list.add(new float[]{cx, cy, cz, sx, sy, sz, ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f});
            return this;
        }
        /** A box from corner to corner (x0, y0, z0)-(x1, y1, z1), in a colour. */
        public Boxes span(float x0, float y0, float z0, float x1, float y1, float z1, int rgb) {
            return rgb((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2, Math.abs(x1 - x0), Math.abs(y1 - y0), Math.abs(z1 - z0), rgb);
        }
        public float[] vertices() {
            float[] v = new float[list.size() * 36 * 10];
            int k = 0;
            for (float[] b : list) k = b.length > 7 ? box(v, k, b[0], b[1], b[2], b[3], b[4], b[5], b[6], b[7], b[8], b.length > 9 ? b[9] : 1) : box(v, k, b[0], b[1], b[2], b[3], b[4], b[5], b[6], b[6], b[6], 1);
            return v;
        }
        public int count() { return list.size() * 36; }
    }

    /** Appends one box's 36 vertices at offset k (in floats); returns the new offset. */
    public static int box(float[] v, int k, float cx, float cy, float cz, float sx, float sy, float sz, float r, float g, float b, float a) {
        float[][] n = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (float[] f : n) {
            float[] u = Math.abs(f[1]) > 0.5f ? new float[]{1, 0, 0} : new float[]{0, 1, 0};
            float[] w = {f[1] * u[2] - f[2] * u[1], f[2] * u[0] - f[0] * u[2], f[0] * u[1] - f[1] * u[0]};
            float[][] q = new float[4][3];
            int[][] sgn = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
            for (int c = 0; c < 4; c++) for (int i = 0; i < 3; i++) {
                float s = i == 0 ? sx : i == 1 ? sy : sz, o = i == 0 ? cx : i == 1 ? cy : cz;
                q[c][i] = o + (f[i] + u[i] * sgn[c][0] + w[i] * sgn[c][1]) * 0.5f * s;
            }
            float[] e1 = {q[1][0] - q[0][0], q[1][1] - q[0][1], q[1][2] - q[0][2]}, e2 = {q[2][0] - q[0][0], q[2][1] - q[0][1], q[2][2] - q[0][2]};
            float dot = (e1[1] * e2[2] - e1[2] * e2[1]) * f[0] + (e1[2] * e2[0] - e1[0] * e2[2]) * f[1] + (e1[0] * e2[1] - e1[1] * e2[0]) * f[2];
            int[] order = dot < 0 ? new int[]{0, 2, 1, 0, 3, 2} : new int[]{0, 1, 2, 0, 2, 3};
            for (int o : order) {
                float[] p = q[o];
                v[k++] = p[0]; v[k++] = p[1]; v[k++] = p[2]; v[k++] = r; v[k++] = g; v[k++] = b; v[k++] = a; v[k++] = f[0]; v[k++] = f[1]; v[k++] = f[2];
            }
        }
        return k;
    }

    public static float[] unitBox() { float[] v = new float[360]; box(v, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1); return v; }

    /** Shared cut surface: mottled muscle, a dark torn rim and a small exposed bone core. */
    public static Boxes wound() {
        Boxes b = new Boxes();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            float dx = (x - 7.5f) / 8, dz = (z - 7.5f) / 8, r = dx * dx + dz * dz;
            int grain = (x * 31 + z * 17 + x * z * 7) & 15;
            if (r > 0.85f + grain * 0.01f) continue;
            int color = r < 0.045f ? (grain < 7 ? 0xD9C9AA : 0xA99A80)
                    : r > 0.65f ? (grain < 8 ? 0x400A0B : 0x71151A)
                    : grain < 5 ? 0xB84948 : grain < 10 ? 0x8D252A : 0xD36C62;
            b.rgb((x - 7.5f) / 16, (grain % 3) * 0.008f, (z - 7.5f) / 16, 1f / 16, 0.035f, 1f / 16, color);
        }
        return b;
    }

    // ------------------------------------------------------------------ hair and faces (head space: the head is 1 x 1 x 1, centred; -z is the face)
    /** One of the twenty hairstyles of a sex, the part on the head: see {@link HairMeshes}. */
    /** Head-local details share the skin tint in portraits and the street renderer. */
    public static Boxes features(boolean fine, boolean glasses, FaceShape s) {
        Boxes b = new Boxes();
        for (int side : new int[]{-1, 1}) {
            b.add(side * 0.513f, -0.108f, 0, 0.082f, 0.199f, 0.148f, 0.97f);
            b.add(side * 0.552f, -0.105f, -0.008f, 0.012f, 0.105f, 0.08f, 0.81f);
            b.add(side * 0.514f, -0.21f, -0.02f, 0.061f, 0.05f, 0.09f, 0.93f);
        }
        // one nose, two pieces, no paint under it. The bridge is the skin's own colour or it's a strip of tape
        float low = s.noseY() / 16f, wide = (fine ? .115f : .135f) * s.noseW(), out = (fine ? .055f : .07f) * s.noseOut(), foot = -.204f - low;
        if (!glasses) b.add(0, (foot + .02f) / 2, -.5f - out * .22f, wide * .62f, .02f - foot, out * .44f, 1);
        b.add(0, foot + .04f, -.5f - out / 2, wide, .08f, out, .95f);
        if (s.chin() > 0) b.add(0, -.455f, -.5f, s.chin(), .09f, .034f, 1);   // low and thin, it came out of his mouth when he screamed
        return s.fit(b);
    }

    /**
     * Closed eyelids over the face's painted eyes (head units: the head spans -0.5..0.5, the face at z -0.5, its texel
     * column i at x 0.5 - i/16 and row j at y 0.5 - j/16): each lid from the brow's foot to below the eye, in the skin a
     * shade darker, with the lash line along its lower edge.
     */
    public static Boxes eyelids(int skin, boolean female, FaceShape s) {
        Boxes b = new Boxes();
        int lid = Skin.shade(0xFF000000 | skin, 0.93f) & 0xFFFFFF, lash = female ? 0x1E1A1A : Skin.shade(0xFF000000 | skin, 0.55f) & 0xFFFFFF;
        float z0 = -0.5f - 0.014f, z1 = -0.5f + 0.004f;
        for (int e = 0; e < 2; e++) {
            float i0 = e == 0 ? 2.5f - s.set() : 9.5f + s.set(), i1 = i0 + 4; if (female) { if (e == 0) i0 -= .5f; else i1 += .5f; }
            float x0 = 0.5f - i1 / 16f, x1 = 0.5f - i0 / 16f;
            b.span(x0, 0.5f - 9.6f / 16f - s.eyeDrop(), z0, x1, 0.5f - 7f / 16f, z1, lid);
            b.span(x0 - (female ? 0.01f : 0), 0.5f - 10.1f / 16f - s.eyeDrop(), z0 - 0.004f, x1 + (female ? 0.01f : 0), 0.5f - 9.5f / 16f - s.eyeDrop(), z1, lash);
        }
        return s.fit(b);
    }

    public static Boxes hair(boolean female, int index) { return HairMeshes.head(female, index); }

    /** The part of a hairstyle that hangs below the jaw, hung from the neck (torso space, head units). */
    public static Boxes hairHang(boolean female, int index) { return HairMeshes.hang(female, index); }

    /** Facial hair (twenty presets, 0 clean-shaven; stubble is painted). */
    public static Boxes beard(int index, FaceShape s) { return s.fit(HairMeshes.beard(index)); }

    /** One arrow or bolt, with its nock at the origin and its tip along +y. */
    public static Boxes arrow(int tip, boolean bolt) {
        Boxes b = new Boxes();
        float length = bolt ? 0.45f : 0.85f;
        b.rgb(0, length / 2, 0, 0.012f, length, 0.012f, 0xB89A65);
        b.rgb(0, length, 0, 0.025f, 0.055f, 0.025f, tip);
        b.rgb(0, 0.07f, 0, 0.065f, 0.12f, 0.004f, 0xE5DED0);
        b.rgb(0, 0.07f, 0, 0.004f, 0.12f, 0.065f, 0xD0C8B5);
        return b;
    }
}
