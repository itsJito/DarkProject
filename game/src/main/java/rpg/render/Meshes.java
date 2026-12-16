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
         * (0.3.5) The vertex alpha given to the boxes added from now on: 1 for an ordinary model; for a plant mesh drawn as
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
    /** One of the twenty hairstyles of a sex (GDD 2.1), the part on the head: see {@link HairMeshes}. */
    /** Head-local details share the skin tint in portraits and the street renderer. */
    public static Boxes features(boolean fine, boolean glasses) {
        Boxes b = new Boxes();
        for (int side : new int[]{-1, 1}) {
            b.add(side * 0.513f, -0.108f, 0, 0.082f, 0.199f, 0.148f, 0.97f);
            b.add(side * 0.552f, -0.105f, -0.008f, 0.012f, 0.105f, 0.08f, 0.81f);
            b.add(side * 0.514f, -0.21f, -0.02f, 0.061f, 0.05f, 0.09f, 0.93f);
        }
        if (!glasses) b.add(0, -0.10f, -0.509f, 0.094f, 0.146f, 0.032f, 1.025f);
        b.add(0, -0.167f, -0.522f, fine ? 0.115f : 0.139f, 0.074f, fine ? 0.062f : 0.082f);
        return b;
    }

    /**
     * Closed eyelids over the face's painted eyes (head units: the head spans -0.5..0.5, the face at z -0.5, its texel
     * column i at x 0.5 - i/16 and row j at y 0.5 - j/16): each lid from the brow's foot to below the eye, in the skin a
     * shade darker, with the lash line along its lower edge.
     */
    /** Small cached overlays replace only brows and lips; the face's eyes, nose and skin remain its own. */
    /**
     * A face's overlay for a mood and a mouth (0.3.0: every mood its own): the brows (their height, and the slope from the
     * inner end out - knit in anger, up in the middle for fear and sorrow, one raised in doubt), upper lids lowered for
     * weariness, pain and a squint, and the mouth - its opening, its corners up or down, teeth bared in pain or anger,
     * pursed round in surprise, a sneer pulled to one side.
     */
    public static Boxes expression(int skin,int hair,Faces.Mood mood,int speaking,boolean female,boolean masked,boolean glasses) {
        Boxes b=new Boxes(); int brow=Skin.shade(0xFF000000|hair,0.78f)&0xFFFFFF, lid=Skin.shade(0xFF000000|skin,0.9f)&0xFFFFFF, lip=0x492024, teeth=0xDDD4BD, crease=Skin.shade(0xFF000000|skin,0.7f)&0xFFFFFF;
        float front=-0.519f;
        for(int side:new int[]{-1,1}) {
            float center=side*0.25f;
            b.span(center-0.15f,0.055f,front,center+0.15f,0.21f,-0.501f,skin);
            for(int step=0;step<3;step++) {
                float x=center+(step-1)*0.08f;
                // the slope: + raises the outer end (anger knits the inner ends down), - raises the inner ends
                float slope=switch(mood) {
                    case ANGRY, HURT -> 0.035f*side*(step-1);
                    case AFRAID, SAD -> -0.035f*side*(step-1);
                    case SUSPICIOUS, THINKING -> side>0?0.022f*step:0;
                    case DISGUSTED -> side<0?-0.02f*step:0.012f*step;
                    default -> 0;
                };
                float lift=switch(mood){case AFRAID->0.055f;case SURPRISED->0.075f;case HAPPY,WARM->0.015f;case SAD->0.02f;case TIRED->-0.02f;case THINKING->side>0?0.04f:0;case HURT->-0.01f;default->0;};
                float y=0.105f+lift+slope;
                b.span(x-0.045f,y,front-0.005f,x+0.045f,y+(female?0.025f:0.04f),front+0.005f,brow);
            }
            // upper lids: half down when weary, a squint in pain and suspicion
            float droop=switch(mood){case TIRED->0.07f;case HURT->0.06f;case SUSPICIOUS->0.035f;case DISGUSTED->side<0?0.045f:0.02f;case SAD->0.03f;default->0;};
            if(!glasses && droop>0)b.span(center-0.13f,0.0625f-droop,front-0.002f,center+0.13f,0.07f,-0.503f,lid);
        }
        if (masked) return b;
        b.span(-0.16f,-0.415f,-0.52f,0.16f,-0.26f,-0.503f,skin);
        float opening=speaking*0.023f+switch(mood){case AFRAID->0.03f;case SURPRISED->0.055f;case HURT->0.02f;default->0;};
        float half=mood==Faces.Mood.SURPRISED?0.06f:mood==Faces.Mood.HAPPY||mood==Faces.Mood.HURT?0.125f:0.105f;
        float shift=mood==Faces.Mood.DISGUSTED?0.03f:mood==Faces.Mood.THINKING?-0.025f:0;
        b.span(-half+shift,-0.353f-opening,-0.532f,half+shift,-0.331f,-0.515f,lip);
        // the corners: up for warmth and joy, down for sorrow and weariness, one side up in a sneer
        switch(mood){
            case WARM,HAPPY -> { float up=mood==Faces.Mood.HAPPY?0.035f:0.025f; for(int side:new int[]{-1,1})b.span(side*half-0.015f+shift,-0.336f,-0.534f,side*half+0.015f+shift,-0.331f+up,-0.516f,mood==Faces.Mood.HAPPY?lip:0x693B32);
                if(mood==Faces.Mood.HAPPY)for(int side:new int[]{-1,1})b.span(side*0.22f-0.04f,-0.25f,-0.522f,side*0.22f+0.04f,-0.225f,-0.504f,crease); }
            case SAD,TIRED -> { for(int side:new int[]{-1,1})b.span(side*half-0.015f,-0.37f,-0.534f,side*half+0.015f,-0.345f,-0.516f,lip); }
            case DISGUSTED -> b.span(half+shift-0.02f,-0.334f,-0.534f,half+shift+0.01f,-0.31f,-0.516f,lip);
            default -> { }
        }
        if((mood==Faces.Mood.ANGRY||mood==Faces.Mood.HURT) && speaking==0)b.span(-0.09f,-0.351f,-0.537f,0.09f,-0.334f,-0.521f,teeth);
        return b;
    }

    public static Boxes eyelids(int skin, boolean female) {
        Boxes b = new Boxes();
        int lid = Skin.shade(0xFF000000 | skin, 0.86f) & 0xFFFFFF, lash = female ? 0x1E1A1A : Skin.shade(0xFF000000 | skin, 0.55f) & 0xFFFFFF;
        float z0 = -0.5f - 0.014f, z1 = -0.5f + 0.004f;
        for (int e = 0; e < 2; e++) {
            float i0 = e == 0 ? 2.5f : 9.5f, i1 = i0 + 4;
            float x0 = 0.5f - i1 / 16f, x1 = 0.5f - i0 / 16f;
            b.span(x0, 0.5f - 9.6f / 16f, z0, x1, 0.5f - 7f / 16f, z1, lid);
            b.span(x0 - (female ? 0.01f : 0), 0.5f - 10.1f / 16f, z0 - 0.004f, x1 + (female ? 0.01f : 0), 0.5f - 9.5f / 16f, z1, lash);
        }
        return b;
    }

    public static Boxes hair(boolean female, int index) { return HairMeshes.head(female, index); }

    /** The part of a hairstyle that hangs below the jaw, hung from the neck (torso space, head units). */
    public static Boxes hairHang(boolean female, int index) { return HairMeshes.hang(female, index); }

    /** Facial hair (GDD 2.1: twenty presets, 0 clean-shaven; stubble is painted). */
    public static Boxes beard(int index) { return HairMeshes.beard(index); }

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
