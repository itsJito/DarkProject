package rpg.render;

import rpg.actor.Apparel;
import rpg.actor.Appearance;
import rpg.actor.Body;
import rpg.item.ItemDef;
import rpg.item.Tier;

/**
 * A human's 128 x 128 skin texture (two texels to the model pixel), painted from code from their look and the armor
 * they wear. The layout is the familiar box unwrap: each part's six faces laid out round its front, the base layer
 * (skin, clothes) and an outer layer (armor) one band apart. {@link CharModel} turns it into the figure's geometry.
 */
public final class Skin {
    public static final int N = Body.SKIN, T = Body.TEXELS;
    public static final int TOP = 0, BOTTOM = 1, RIGHT = 2, FRONT = 3, LEFT = 4, BACK = 5;

    /** Each part's box on the texture: where its unwrapped faces start, in model pixels. */
    public enum Part {
        HEAD(0, 0), HAT(32, 0), TORSO(16, 16), JACKET(16, 32), R_ARM(40, 16), R_SLEEVE(40, 32), L_ARM(32, 48), L_SLEEVE(48, 48),
        R_LEG(0, 16), R_PANTS(0, 32), L_LEG(16, 48), L_PANTS(0, 48);
        final int u, v;
        Part(int u, int v) { this.u = u; this.v = v; }
    }

    /** ARGB; alpha 0 is a hole (the outer layer is mostly holes). */
    public final int[] px = new int[N * N];
    /** Adam: whatever has been done to them. Painted when the model's built, at FINE times the resolution, only on faces that need it. */
    private java.util.List<rpg.actor.Blood.Mark> blood = java.util.List.of();
    private java.util.List<rpg.actor.Injuries.Cut> holes = java.util.List.of();
    private double now;
    /** Skin with nothing over it, noted before the light goes on. Blood soaks into cloth. It runs off skin. */
    private final boolean[] bare = new boolean[N * N];
    private final java.util.Map<Integer, Wounds.Fine> fine = new java.util.HashMap<>();
    public final Body body;

    final Appearance look;
    final Armor cover;

    private Skin(Appearance look, Armor cover) {
        this.look = look.copy();
        this.cover = cover;
        this.body = Body.of(look);
    }

    public int[] dims(Part p) {
        return switch (p) {
            case HEAD, HAT -> body.head;
            case TORSO, JACKET -> body.torso;
            case R_ARM, R_SLEEVE, L_ARM, L_SLEEVE -> body.arm;
            default -> body.leg;
        };
    }

    /** A face's rectangle on the texture, in texels: x, y, width, height. */
    public int[] face(Part p, int f) {
        int[] d = dims(p);
        int w = d[0], h = d[1], dp = d[2], u = p.u, v = p.v;
        int[] r = switch (f) {
            case TOP -> new int[]{u + dp, v, w, dp};
            case BOTTOM -> new int[]{u + dp + w, v, w, dp};
            case RIGHT -> new int[]{u, v + dp, dp, h};
            case FRONT -> new int[]{u + dp, v + dp, w, h};
            case LEFT -> new int[]{u + dp + w, v + dp, dp, h};
            default -> new int[]{u + 2 * dp + w, v + dp, w, h};
        };
        return new int[]{r[0] * T, r[1] * T, r[2] * T, r[3] * T};
    }

    public void injure(java.util.List<rpg.actor.Injuries.Cut> wounds,int severity) {
        holes = severity == 0 ? java.util.List.of() : wounds; fine.clear();
    }
    /** A face close up, with its holes and its blood; null when there's nothing wrong with it. */
    Wounds.Fine fine(Part p, int f) {
        if (blood.isEmpty() && holes.isEmpty()) return null;
        return fine.computeIfAbsent(p.ordinal() * 6 + f, k -> Wounds.paint(this, p, f, partOf(p), blood, holes, now, bare));
    }
    private static int partOf(Part p) { for (int i = 0; i < BLOOD_PARTS.length; i++) if (BLOOD_PARTS[i][0] == p || BLOOD_PARTS[i][1] == p) return i; return -1; }

    public int get(Part p, int f, int i, int j) {
        int[] r = face(p, f);
        if (i < 0 || j < 0 || i >= r[2] || j >= r[3]) return 0;
        return px[(r[1] + j) * N + r[0] + i];
    }

    private void set(Part p, int f, int i, int j, int argb) {
        int[] r = face(p, f);
        if (i < 0 || j < 0 || i >= r[2] || j >= r[3]) return;
        px[(r[1] + j) * N + r[0] + i] = argb;
    }

    // ------------------------------------------------------------------ painting tools
    private long seed;

    /**
     * Variation so flat colours read as cloth and skin, painted as the town's walls are (rpg.world.Textures): broad soft
     * shapes a few texels across that go warm toward the light and cool toward shadow, never per-texel speckle - at a
     * distance a coat must read as a calm surface, as a wall does.
     */
    private int grain(int rgb, Part p, int f, int i, int j, float amount) {
        float n = soft(p.ordinal() * 37 + f * 11, i / 3.5f, j / 3.5f) * 0.65f + soft(p.ordinal() * 53 + f * 17 + 5, i / 1.6f, j / 1.6f) * 0.35f;
        return paint(rgb, (n - 0.5f) * 2 * amount * 4f);
    }

    /** Smooth value noise (0..1) on an integer lattice, keyed by the figure's seed and a layer. */
    private float soft(int layer, float x, float y) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float tx = x - x0, ty = y - y0;
        tx = tx * tx * (3 - 2 * tx); ty = ty * ty * (3 - 2 * ty);
        float a = lattice(layer, x0, y0), b = lattice(layer, x0 + 1, y0), c = lattice(layer, x0, y0 + 1), d = lattice(layer, x0 + 1, y0 + 1);
        return (a + (b - a) * tx) * (1 - ty) + (c + (d - c) * tx) * ty;
    }
    private float lattice(int layer, int x, int y) {
        long h = (seed + layer * 0x632BE59BD9B4E019L + x * 0x9E3779B97F4A7C15L + y * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 31; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 29;
        return (h & 1023) / 1023f;
    }

    /**
     * The town's painter's light (rpg.world.Textures.shade) on one colour: k > 0 toward a warm, brighter version (a lit
     * fold goes gold), k < 0 toward a cool, deeper and more saturated one (a shadow goes blue-violet, never grey).
     */
    static int paint(int argb, float k) {
        float r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        float tr, tg, tb, t = Math.min(1, Math.abs(k));
        if (k >= 0) { tr = Math.min(255, r * 1.32f + 26); tg = Math.min(255, g * 1.28f + 18); tb = Math.min(255, b * 1.12f + 4); }
        else { tr = r * 0.46f + 4; tg = g * 0.47f + 6; tb = b * 0.56f + 18; }
        return (argb & 0xFF000000) | clamp(r + (tr - r) * t) << 16 | clamp(g + (tg - g) * t) << 8 | clamp(b + (tb - b) * t);
    }

    /**
     * The light over the whole figure, as on the buildings: each part's sides lit from above - warm toward the top, cool
     * toward the bottom - with the seams where a face meets the next a little deeper, so sleeves, legs and the torso read
     * as rounded forms at native size rather than flat cards. The head's front (the face's features) is left as painted.
     */
    private void light(Appearance look) {
        int skin = look.skinRgb();
        boolean tee = Outfit.top(look).detail()==Outfit.T_TEE && look.outer==0;
        if (look.mask == 0) for (int f = TOP; f <= BACK; f++) { int[] r = face(Part.HEAD, f); for (int j = 0; j < r[3]; j++) java.util.Arrays.fill(bare, (r[1] + j) * N + r[0], (r[1] + j) * N + r[0] + r[2], true); }
        for (Part p : Part.values()) for (int f = RIGHT; f <= BACK; f++) {
            if ((p == Part.HEAD || p == Part.HAT) && f == FRONT) continue;
            int[] r = face(p, f);
            int w = r[2], h = r[3];
            if (w <= 0 || h <= 0) continue;
            for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
                int c = px[(r[1] + j) * N + r[0] + i];
                if ((c >>> 24) == 0) continue;
                float v = h <= 1 ? 0 : j / (float) (h - 1);
                float k = 0.28f - v * 0.58f;
                if (w > 2 && (i == 0 || i == w - 1)) k -= 0.22f;
                if (j == h - 1 && h > 2) k -= 0.15f;
                if (p != Part.HEAD) bare[(r[1] + j) * N + r[0] + i] = near(c, skin);
                if (!near(c, skin)) {
                    float fold = folds(p, f, i, v, h);
                    // A tee bunches at the side seams. Running that shadow all
                    // the way across a white shirt gave everybody a blue belt.
                    if (tee && (p == Part.TORSO || p == Part.JACKET)) {
                        float edge = Math.abs(2f*(i+.5f)/w - 1);
                        fold *= .06f + .21f*edge*edge;
                    }
                    k += fold;
                }
                px[(r[1] + j) * N + r[0] + i] = paint(c, k);
            }
        }
    }

    /**
     * The folds cloth takes on a body, painted as the walls' courses are - a cool crease with a warm lit ridge above it,
     * wandering a little so no two are ruled lines: at the elbow on a sleeve, the knee on a leg, and the waist where a
     * top gathers. Bare skin takes none.
     */
    private float folds(Part p, int f, int i, float v, int h) {
        float wob = (soft(p.ordinal() * 71 + f * 13 + 9, i / 2.5f, 0) - 0.5f) * 3f / Math.max(1, h);
        float at = switch (p) {
            case R_ARM, L_ARM, R_SLEEVE, L_SLEEVE -> 0.46f;
            case R_LEG, L_LEG, R_PANTS, L_PANTS -> 0.52f;
            case TORSO, JACKET -> 0.80f;
            default -> -1;
        };
        if (at < 0) return 0;
        float d = v - (at + wob), band = 2.2f / Math.max(1, h);
        float crease = Math.max(0, 1 - Math.abs(d) / band), ridge = Math.max(0, 1 - Math.abs(d + band * 1.6f) / band);
        return -0.65f * crease + 0.35f * ridge;
    }
    private static boolean near(int c, int rgb) {
        int dr = ((c >> 16) & 255) - ((rgb >> 16) & 255), dg = ((c >> 8) & 255) - ((rgb >> 8) & 255), db = (c & 255) - (rgb & 255);
        return dr * dr + dg * dg + db * db < 34 * 34;
    }

    static int shade(int rgb, float f) {
        int r = clamp(((rgb >> 16) & 255) * f), g = clamp(((rgb >> 8) & 255) * f), b = clamp((rgb & 255) * f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    static int mix(int a, int b, float t) {
        int r = clamp(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), g = clamp(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), bl = clamp((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    private static int clamp(float v) { return Math.max(0, Math.min(255, Math.round(v))); }

    /** Rows j0..j1-1 (texels from the top) of the four side faces. */
    private void sides(Part p, int j0, int j1, int rgb, float grain) {
        for (int f = RIGHT; f <= BACK; f++) {
            int[] r = face(p, f);
            for (int j = Math.max(0, j0); j < Math.min(r[3], j1); j++) for (int i = 0; i < r[2]; i++) set(p, f, i, j, grain(rgb, p, f, i, j, grain));
        }
    }

    private void cap(Part p, int f, int rgb, float grain) {
        int[] r = face(p, f);
        for (int j = 0; j < r[3]; j++) for (int i = 0; i < r[2]; i++) set(p, f, i, j, grain(rgb, p, f, i, j, grain));
    }

    private void all(Part p, int rgb, float grain) { cap(p, TOP, rgb, grain); cap(p, BOTTOM, rgb, grain); sides(p, 0, 999, rgb, grain); }

    private void rect(Part p, int f, int i0, int j0, int i1, int j1, int rgb) { for (int j = j0; j < j1; j++) for (int i = i0; i < i1; i++) set(p, f, i, j, rgb); }

    /** Multiplies what is already painted in a rectangle. */
    private void darken(Part p, int f, int i0, int j0, int i1, int j1, float k) {
        for (int j = j0; j < j1; j++) for (int i = i0; i < i1; i++) { int c = get(p, f, i, j); if ((c >>> 24) != 0) set(p, f, i, j, shade(c, k)); }
    }

    private int faceW(Part p, int f) { return face(p, f)[2]; }
    private int faceH(Part p, int f) { return face(p, f)[3]; }

    // ------------------------------------------------------------------ the figure
    /** What is worn over the body, by slot (null where nothing is). */
    public record Armor(ItemDef head, ItemDef body, ItemDef legs, ItemDef feet, ItemDef hands, ItemDef cape) {
        public Armor(ItemDef head, ItemDef body, ItemDef legs, ItemDef feet, ItemDef hands) { this(head, body, legs, feet, hands, null); }
        public String key() { return id(head) + "," + id(body) + "," + id(legs) + "," + id(feet) + "," + id(hands) + "," + id(cape); }
        private static String id(ItemDef d) { return d == null ? "-" : d.id; }
    }

    public static Skin paint(Appearance look, Armor armor) { return paint(look, armor, null, 0); }

    /** The skin with the blood on the body painted over it (on the clothes, and on armor where armor covers). */
    public static Skin paint(Appearance look, Armor armor, java.util.List<rpg.actor.Blood.Mark> blood, double now) {
        Skin s = new Skin(look, armor);
        s.seed = 0x51ED + look.skin * 31L + look.hair * 977L + look.top * 7L;
        s.head(look);
        s.torso(look);
        s.arm(look, Part.R_ARM, true);
        s.arm(look, Part.L_ARM, false);
        s.leg(look, Part.R_LEG, true);
        s.leg(look, Part.L_LEG, false);
        s.underwear(look);
        s.extras(look);
        s.trinkets(look);
        s.outer(look);
        if (armor != null) s.armor(armor);
        s.light(look);
        if (blood != null) for (rpg.actor.Blood.Mark m : blood) if (m.scorch()) s.scorch(m);
        if (blood != null) { s.blood = blood.stream().filter(m -> !m.scorch()).toList(); s.now = now; }
        return s;
    }

    /**
     * The accessories and tattoos ('s minimal overlay): dark glasses over the eyes, a gold chain at the
     * collar, a cap over the crown with a brim at the front, and each tattoo on the bare skin of an arm (a sleeve covers it,
     * as cloth would).
     */
    private void extras(Appearance look) {
        if (look.glasses > 0) {
            var pair = look.apparel.at(Apparel.Position.EYES);
            int lens = pair == null ? 0xFF15171C : pair.graphic() == Apparel.Graphic.CLEAR ? 0xFFC9D2D6 : mix(0xFF15171C, 0xFF000000 | pair.accent(), .25f), rim = pair == null ? 0xFF2A2C32 : 0xFF000000 | pair.rgb();
            boolean round=pair!=null && (pair.cut()==Apparel.Cut.ROUND || pair.cut()==Apparel.Cut.NAVIGATOR);
            if (pair != null && !round) { rect(Part.HEAD, FRONT, 1, 6, 15, 7, rim); if (pair.cut() == Apparel.Cut.CAT_EYE) { set(Part.HEAD, FRONT, 1, 5, rim); set(Part.HEAD, FRONT, 14, 5, rim); } }
            for(int left : new int[]{2,9}) {
                int bottom=pair!=null && pair.cut()==Apparel.Cut.RECTANGLE ? 9 : 10;
                for(int row=7;row<bottom;row++) {
                    int inset=round && row!=8 ? 1 : 0;
                    rect(Part.HEAD, FRONT, left+inset, row, left+5-inset, row+1, shade(lens,1.13f-.13f*(row-7)));
                }
            }
            rect(Part.HEAD, FRONT, 7, 7, 9, 8, rim);
            set(Part.HEAD, FRONT, 3, 7, 0xFF4A5060); set(Part.HEAD, FRONT, 10, 7, 0xFF4A5060);
            for (int f : new int[]{RIGHT, LEFT}) { int[] r = face(Part.HEAD, f); for (int i = 0; i < r[2]; i++) if (f == RIGHT ? i >= r[2] - 6 : i < 6) set(Part.HEAD, f, i, 7, rim); }
        }
        if (look.mask == Appearance.MASK_BALACLAVA) {
            // a knit balaclava: the whole head in ribbed wool, a single slit for the eyes
            int wool = mix(0xFF000000 | Appearance.color(look.maskColor), 0xFF3A3C42, 0.18f);   // knit never reads pure black
            for (int f : new int[]{FRONT, RIGHT, LEFT, BACK, TOP, BOTTOM}) { int[] r = face(Part.HEAD, f); for (int i = 0; i < r[2]; i++) for (int j = 0; j < r[3]; j++) {
                if (f == FRONT && j >= 7 && j < 10 && i >= 2 && i < 14) continue;
                set(Part.HEAD, f, i, j, (i & 1) == 0 ? wool : shade(wool, 0.86f)); } }
            rect(Part.HEAD, FRONT, 1, 6, 15, 7, shade(wool, 0.7f)); rect(Part.HEAD, FRONT, 1, 10, 15, 11, shade(wool, 0.7f));   // the slit's hemmed edges
        } else if (look.mask == Appearance.MASK_BANDANA) {
            // a bandana tied over the nose: the lower face in printed cotton, folded to a point under the chin
            var face = look.apparel.at(Apparel.Position.MASK);
            int cloth = 0xFF000000 | look.maskRgb(), print = shade(cloth, 1.35f), fold = shade(cloth, 0.75f);
            for (int i = 0; i < 16; i++) for (int j = 10; j < 16; j++) set(Part.HEAD, FRONT, i, j, (i * 3 + j * 5) % 7 == 0 ? print : cloth);
            for (int i = 0; i < 16; i++) set(Part.HEAD, FRONT, i, 10, fold);
            for (int f : new int[]{RIGHT, LEFT}) for (int i = 0; i < 16; i++) for (int j = 11; j < 16; j++) if (f == RIGHT ? i >= 6 : i <= 9) set(Part.HEAD, f, i, j, cloth);
            for (int i = 6; i < 10; i++) set(Part.HEAD, BACK, i, 11, fold);   // the knot at the back
            if (face != null && face.graphic() == Apparel.Graphic.SKULL) for (int i = 3; i < 13; i++) for (int j = 12; j < 15; j++) set(Part.HEAD, FRONT, i, j, i % 2 == 0 || j == 13 ? 0xFFF2EEE2 : 0xFF17181B);
            if (face != null && face.cut() == Apparel.Cut.GOALIE) {
                // old hockey mask: yellowed plastic, holes, a crack somebody's lived with
                int shell = 0xFFE3DCC4;
                for (int i = 1; i < 15; i++) for (int j = 2; j < 16; j++) set(Part.HEAD, FRONT, i, j, (j == 5 || j >= 11) && i % 3 == 1 ? 0xFF2A2724 : grain(shell, Part.HEAD, FRONT, i, j, .03f));
                rect(Part.HEAD, FRONT, 3, 7, 6, 10, 0xFF17181B); rect(Part.HEAD, FRONT, 10, 7, 13, 10, 0xFF17181B);
                for (int j = 2; j < 7; j++) set(Part.HEAD, FRONT, 9 + (j & 1), j, 0xFF6E6552);
                for (int f : new int[]{RIGHT, LEFT}) rect(Part.HEAD, f, 0, 7, 16, 8, 0xFF3A2A20);
            }
        }
        if (look.hat == Appearance.HAT_POLICE) {
            // the peaked cap: navy crown, black band and peak, a silver cap badge front and centre
            int crown = 0xFF1E2A4A, band = 0xFF0E0F12, silver = 0xFFD9DCE2;
            int[] top = face(Part.HAT, TOP);
            for (int i = 0; i < top[2]; i++) for (int j = 0; j < top[3]; j++) set(Part.HAT, TOP, i, j, ((i + j) % 6 == 0) ? shade(crown, 1.12f) : crown);
            for (int f : new int[]{FRONT, RIGHT, LEFT, BACK}) { int[] r = face(Part.HAT, f); for (int i = 0; i < r[2]; i++) { set(Part.HAT, f, i, 0, crown); set(Part.HAT, f, i, 1, band); } }
            int[] r = face(Part.HAT, FRONT);
            for (int i = 1; i < r[2] - 1; i++) set(Part.HAT, FRONT, i, 2, band);
            int cx = r[2] / 2;
            set(Part.HAT, FRONT, cx - 1, 0, silver); set(Part.HAT, FRONT, cx, 0, silver);
            set(Part.HAT, FRONT, cx - 1, 1, shade(silver, 0.8f)); set(Part.HAT, FRONT, cx, 1, shade(silver, 0.8f));
        } else if (look.hat == Appearance.HAT_HELMET && (look.outerColor == 5 && look.outer == Appearance.OUTER_VEST || look.topColor == 5 && look.top == 22)) {
            // the Military's combat helmet (worn with the olive service kit): an olive shell under a mottled cloth cover,
            // a darker elastic band round it holding the cover down, the chin-strap buckles at the ears; no rails or mount
            int shell = 0xFF5A6338, dark = 0xFF3E4526, light = 0xFF77804C, band = 0xFF2C301C;
            int[] top = face(Part.HAT, TOP);
            for (int i = 0; i < top[2]; i++) for (int j = 0; j < top[3]; j++) {
                int k = Math.floorMod(i * 5 + j * 3 + (i * j) % 7, 9);
                set(Part.HAT, TOP, i, j, k == 0 ? dark : k == 4 ? light : shell);
            }
            for (int f : new int[]{FRONT, RIGHT, LEFT, BACK}) {
                int[] r = face(Part.HAT, f); int rows = f == FRONT ? 3 : 6;
                for (int i = 0; i < r[2]; i++) for (int j = 0; j < rows; j++) {
                    int k = Math.floorMod(i * 3 + j * 5 + f, 8);
                    set(Part.HAT, f, i, j, j == 1 ? band : j == rows - 1 ? shade(shell, 0.72f) : k == 0 ? dark : k == 5 ? light : shell);
                }
                if (f == RIGHT || f == LEFT) set(Part.HAT, f, r[2] / 2, rows - 1, 0xFF1A1B14);   // the strap buckle
            }
        } else if (look.hat == Appearance.HAT_HELMET) {
            // a ballistic helmet: matte charcoal shell low over the ears, a rail along each side, the mount on the front,
            // a reflective IR patch on top; the face stays open
            int shell = 0xFF2A2C31, rail = 0xFF1A1B1F, mount = 0xFF101114;
            int[] top = face(Part.HAT, TOP);
            for (int i = 0; i < top[2]; i++) for (int j = 0; j < top[3]; j++) set(Part.HAT, TOP, i, j, ((i * 7 + j * 3) % 11 == 0) ? shade(shell, 1.12f) : shell);
            rect(Part.HAT, TOP, top[2] / 2 - 1, top[3] / 2 - 1, top[2] / 2 + 1, top[3] / 2 + 1, 0xFF5A5E50);
            for (int f : new int[]{RIGHT, LEFT, BACK}) { int[] r = face(Part.HAT, f); for (int i = 0; i < r[2]; i++) for (int j = 0; j < 6; j++) set(Part.HAT, f, i, j, j == 5 ? shade(shell, 0.7f) : shell); if (f != BACK) for (int i = 2; i < r[2] - 2; i++) set(Part.HAT, f, i, 3, rail); }
            int[] r = face(Part.HAT, FRONT);
            for (int i = 0; i < r[2]; i++) { set(Part.HAT, FRONT, i, 0, shell); set(Part.HAT, FRONT, i, 1, shell); set(Part.HAT, FRONT, i, 2, shade(shell, 0.7f)); }
            int cx = r[2] / 2;
            set(Part.HAT, FRONT, cx - 1, 0, mount); set(Part.HAT, FRONT, cx, 0, mount); set(Part.HAT, FRONT, cx - 1, 1, mount); set(Part.HAT, FRONT, cx, 1, mount);
        } else if (look.hat == Appearance.HAT_TOWN) {
            // the town department's cap: a brown crown, a black band and peak, a gold star front and centre
            int crown = 0xFF5A4630, band = 0xFF0E0F12, gold = 0xFFE2C25A;
            int[] top = face(Part.HAT, TOP);
            for (int i = 0; i < top[2]; i++) for (int j = 0; j < top[3]; j++) set(Part.HAT, TOP, i, j, ((i + j) % 6 == 0) ? shade(crown, 1.12f) : crown);
            for (int f : new int[]{FRONT, RIGHT, LEFT, BACK}) { int[] r = face(Part.HAT, f); for (int i = 0; i < r[2]; i++) { set(Part.HAT, f, i, 0, crown); set(Part.HAT, f, i, 1, band); } }
            int[] r = face(Part.HAT, FRONT);
            for (int i = 1; i < r[2] - 1; i++) set(Part.HAT, FRONT, i, 2, band);
            int cx = r[2] / 2;
            set(Part.HAT, FRONT, cx - 1, 0, gold); set(Part.HAT, FRONT, cx, 0, gold); set(Part.HAT, FRONT, cx - 1, 1, gold); set(Part.HAT, FRONT, cx, 1, gold);
        } else if (look.hat > 0) {
            var worn = look.apparel.at(Apparel.Position.HAT);
            int cap = worn == null ? 0xFF000000 | Appearance.color(23) : 0xFF000000 | worn.rgb(), brim = worn == null ? shade(cap, 0.75f) : 0xFF000000 | worn.trim();
            int[] top = face(Part.HAT, TOP);
            for (int i = 0; i < top[2]; i++) for (int j = 0; j < top[3]; j++) set(Part.HAT, TOP, i, j, ((i + j) % 5 == 0) ? shade(cap, 1.15f) : cap);
            for (int f : new int[]{FRONT, RIGHT, LEFT, BACK}) { int[] r = face(Part.HAT, f); for (int i = 0; i < r[2]; i++) for (int j = 0; j < 2; j++) set(Part.HAT, f, i, j, f == FRONT && j == 1 ? brim : cap); }
            int[] r = face(Part.HAT, FRONT);
            for (int i = 2; i < r[2] - 2; i++) set(Part.HAT, FRONT, i, 2, brim);
            if (worn != null) {
                weave(Part.HAT, 0, 2, worn, 0);
                if (worn.cut() == Apparel.Cut.VISOR) rect(Part.HAT, TOP, 0, 0, top[2], top[3], 0);
                else if (worn.cut() == Apparel.Cut.CAP && worn.graphic() != Apparel.Graphic.NONE) rect(Part.HAT, FRONT, r[2] / 2 - 2, 0, r[2] / 2 + 2, 1, 0xFF000000 | worn.accent());
                if (worn.cut() == Apparel.Cut.SCARF) for (int f : new int[]{RIGHT, LEFT, BACK}) { rect(Part.HAT, f, 0, 0, faceW(Part.HAT, f), 5, cap); weave(Part.HAT, 0, 5, worn, 0); }
            }
        }
        if (look.tattoos != 0) {
            int skin = 0xFF000000 | look.skinRgb();
            int ink = 0xFF263848, red = 0xFFA83040, green = 0xFF2E6A3A;
            // each design on its own arm and height, painted only over bare skin
            if ((look.tattoos & 1) != 0) tattoo(Part.R_ARM, FRONT, 10, new int[][]{{1, 0, red}, {2, 0, red}, {1, 1, red}, {2, 1, red}, {1, 2, green}, {2, 3, green}}, skin);
            if ((look.tattoos & 2) != 0) tattoo(Part.L_ARM, FRONT, 10, new int[][]{{1, 0, ink}, {1, 1, ink}, {1, 2, ink}, {0, 2, ink}, {2, 2, ink}, {0, 3, ink}, {2, 3, ink}}, skin);
            if ((look.tattoos & 4) != 0) for (int f : new int[]{FRONT, RIGHT, BACK}) tattoo(Part.R_ARM, f, 4, new int[][]{{0, 0, green}, {1, 1, green}, {2, 2, red}, {1, 3, green}, {0, 4, green}, {1, 5, ink}, {2, 6, green}, {1, 7, red}, {0, 8, green}, {1, 9, green}, {2, 10, ink}}, skin);
            if ((look.tattoos & 8) != 0) for (int f : new int[]{FRONT, RIGHT, LEFT, BACK}) tattoo(Part.L_ARM, f, 6, new int[][]{{0, 0, ink}, {1, 0, ink}, {2, 0, ink}, {3, 0, ink}, {0, 1, ink}, {2, 1, ink}, {1, 2, ink}, {3, 2, ink}}, skin);
        }
    }
    /** Block letters three pixels wide, five high (the vest's lettering). */
    private static final java.util.Map<Character, int[]> GLYPHS = new java.util.HashMap<>(java.util.Map.of(
            'S', new int[]{7, 4, 7, 1, 7}, 'W', new int[]{5, 5, 7, 7, 5}, 'A', new int[]{2, 5, 7, 5, 5}, 'T', new int[]{7, 2, 2, 2, 2},
            'P', new int[]{6, 5, 6, 4, 4}, 'D', new int[]{6, 5, 5, 5, 6}, 'R', new int[]{6, 5, 6, 5, 5}, 'V', new int[]{5, 5, 5, 5, 2}, 'C', new int[]{7, 4, 4, 4, 7}, 'E', new int[]{7, 4, 6, 4, 7}));
    static {
        GLYPHS.putAll(java.util.Map.of('I', new int[]{7, 2, 2, 2, 7}, 'Y', new int[]{5, 5, 2, 2, 2}, 'F', new int[]{7, 4, 6, 4, 4}, 'L', new int[]{4, 4, 4, 4, 7}, 'X', new int[]{5, 5, 2, 5, 5},
                'Z', new int[]{7, 1, 2, 4, 7}, 'G', new int[]{7, 4, 5, 5, 7}, 'K', new int[]{5, 5, 6, 5, 5}, 'M', new int[]{5, 7, 7, 5, 5}, 'N', new int[]{7, 5, 5, 5, 5}));
    }
    /** A word in block letters, centred on the face at row y (letters that do not fit are left off). */
    private void letters(Part p, int f, String word, int y, int rgb) {
        int w = faceW(p, f), n = Math.min(word.length(), (w + 1) / 4), x0 = (w - (n * 4 - 1)) / 2;
        for (int k = 0; k < n; k++) {
            int[] gl = GLYPHS.get(word.charAt(k));
            if (gl == null) continue;
            for (int j = 0; j < 5; j++) for (int i = 0; i < 3; i++) if ((gl[j] >> (2 - i) & 1) != 0) set(p, f, x0 + k * 4 + i, y + j, rgb);
        }
    }

    /**
     * What is worn over the top, on the body's outer shell: a tailored pinstripe suit jacket
     * (lapels open on the shirt beneath, buttoned at the waist, sleeves to the wrist) or a ballistic vest (a plate carrier:
     * no sleeves, shoulder straps, webbing and pouches, the team's lettering front and back).
     */
    private void outer(Appearance look) {
        if (look.outer == 0) return;
        Part p = Part.JACKET;
        int c = look.outer == Appearance.OUTER_JACKET ? suiting(look.outerColor) : garment(look.outerColor);
        int w = faceW(p, FRONT), h = faceH(p, FRONT), cx = w / 2, tw = faceW(p, TOP), th = faceH(p, TOP);
        clear(p);
        var layer = look.apparel.at(Apparel.Position.LAYER);
        if (layer != null) { jacket(layer); return; }
        if (look.outer == Appearance.OUTER_JACKET) {
            int stripe = mix(c, 0xFFC9C9C1, 0.21f), lapel = shade(c, 0.76f);
            for (int f = RIGHT; f <= BACK; f++) { int fw = faceW(p, f); for (int j = 0; j < h; j++) for (int i = 0; i < fw; i++) set(p, f, i, j, i % 3 == 1 ? mix(grain(c, p, f, i, j, 0.04f), stripe, 0.7f) : grain(c, p, f, i, j, 0.04f)); }
            cap(p, TOP, c, 0.04f);
            rect(p, TOP, cx - 2, th / 2 - 1, cx + 2, th, 0);                                      // the collar's opening
            // the lapels: a V open to the third button, its edges rolled darker, a notch where collar meets lapel
            for (int j = 0; j < 13; j++) {
                int half = Math.max(0, 4 - j / 3);
                rect(p, FRONT, cx - half, j, cx + half, j + 1, 0);
                if (half > 0) { set(p, FRONT, cx - half - 1, j, lapel); set(p, FRONT, cx + half, j, lapel); }
            }
            // A highlight on the folded collar, with a dark notch instead of exposed shirt.
            for (int side : new int[]{-1, 1}) {
                int edge = side < 0 ? cx - 1 : cx;
                for (int j = 0; j < 9; j++)
                    set(p, FRONT, edge + side * (5 - j / 3), j, j == 3 ? lapel : shade(c, 1.18f));
            }
            // two buttons, the cutaway below them, flap pockets at the hips, the breast pocket with its square
            set(p, FRONT, cx, 14, 0xFF15161A); set(p, FRONT, cx, 17, 0xFF15161A);
            for (int j = 19; j < h; j++) { int half = (j - 18) / 2; rect(p, FRONT, cx - half, j, cx + half + 1, j + 1, 0); }
            rect(p, FRONT, 1, 17, 5, 18, lapel); rect(p, FRONT, w - 5, 17, w - 1, 18, lapel);
            rect(p, FRONT, w - 5, 6, w - 2, 7, lapel); set(p, FRONT, w - 4, 5, 0xFFF2F0EA); set(p, FRONT, w - 3, 5, 0xFFF2F0EA);
            darken(p, BACK, cx, 12, cx + 1, h, 0.8f);                                              // the centre vent
            // the sleeves to the wrist (the shirt's cuff showing below)
            for (Part sl : new Part[]{Part.R_SLEEVE, Part.L_SLEEVE}) {
                Part underneath = sl == Part.R_SLEEVE ? Part.R_ARM : Part.L_ARM;
                // The articulated sleeve shell narrows at the elbow. Keep its covered
                // base in the jacket colour so the white shirt cannot flash at the joint.
                sides(underneath, 0, 19, c, 0.018f);
                cap(underneath, TOP, c, 0.018f);
                clear(sl);
                for (int f = RIGHT; f <= BACK; f++) { int fw = faceW(sl, f); for (int j = 0; j < 19; j++) for (int i = 0; i < fw; i++) set(sl, f, i, j, i % 3 == 1 ? mix(c, stripe, 0.7f) : grain(c, sl, f, i, j, 0.04f)); }
                cap(sl, TOP, c, 0.04f);
                sides(sl, 18, 19, lapel, 0.02f);
                for (int f = RIGHT; f <= BACK; f++) { set(sl, f, 1, 17, 0xFF15161A); }
            }
        } else if (look.outer==Appearance.OUTER_VEST && look.outerColor==12) {
            for(int f=RIGHT;f<=BACK;f++) {
                int width=faceW(p,f);
                rect(p,f,0,1,width,21,0xFFF96816);
                for(int j:new int[]{12,17}) rect(p,f,0,j,width,j+2,0xFFE9EFCA);
                if(f==FRONT || f==BACK) for(int x:new int[]{3,width-5})
                    rect(p,f,x,0,x+2,13,0xFFE9EFCA);
            }
            rect(p,FRONT,cx-1,0,cx+1,21,0xFF303A40);
            for(int x:new int[]{3,tw-5}) rect(p,TOP,x,0,x+2,th,0xFFE9EFCA);
        } else if (look.outer == Appearance.OUTER_VEST) {
            int web = shade(c, 0.72f), plate = shade(c, 1.12f), pouch = shade(c, 0.9f), ink = 0xFFE6E6E0;
            // the marking says whose vest it is: SWAT's black carries the word, the Military's olive a name tape and a
            // subdued flag, anyone else's is plain (a civilian's armour announces nobody)
            boolean swat = look.outerColor == 23, military = look.outerColor == 5;
            if(swat) { c=0xFF2D3641; plate=0xFF39434E; pouch=0xFF202733; web=0xFF141C24; }
            for (int f = RIGHT; f <= BACK; f++) { int fw = faceW(p, f); for (int j = 1; j < 21; j++) for (int i = 0; i < fw; i++) set(p, f, i, j, grain(c, p, f, i, j, 0.05f)); }
            // shoulder straps only: the neck and the shoulders' points stay open
            for (int j = 0; j < th; j++) for (int i = 0; i < tw; i++) if (i >= 1 && i <= 3 || i >= tw - 4 && i <= tw - 2) set(p, TOP, i, j, web);
            for (int f : new int[]{FRONT, BACK}) { rect(p, f, 1, 0, 4, 1, web); rect(p, f, w - 4, 0, w - 1, 1, web); }
            rect(p, FRONT, cx - 3, 1, cx + 3, 3, 0);                                                // the neck's cut
            // the front plate (raised, lettered), the webbing rows, three magazine pouches and the cummerbund
            rect(p, FRONT, 2, 3, w - 2, 12, plate); rect(p, FRONT, 2, 11, w - 2, 12, shade(c, 0.8f));
            if (swat) {
                rect(p,FRONT,0,4,w,11,0xFF10161F);
                letters(p,FRONT,"SWAT",5,0xFFF2F3EB);
                for(int i:new int[]{2,w-4}) rect(p,FRONT,i,1,i+2,3,0xFF626B71);
            }
            else if (military) {
                int tape = shade(c, 0.6f), thread = shade(c, 1.5f);
                rect(p, FRONT, 3, 5, w - 3, 7, tape);
                for (int i = 4; i < w - 4; i += 2) set(p, FRONT, i, 6, thread);
                // a subdued flag patch: stripes in the vest's own olive, a darker canton
                rect(p, FRONT, w - 7, 8, w - 3, 11, shade(c, 0.85f));
                for (int j = 8; j <= 10; j += 2) rect(p, FRONT, w - 7, j, w - 3, j + 1, shade(c, 1.25f));
                rect(p, FRONT, w - 7, 8, w - 5, 9, shade(c, 0.55f));
            }
            for (int j = 13; j < 20; j += 2) rect(p, FRONT, 1, j, w - 1, j + 1, web);
            int pw = Math.max(3, (w - 4) / 3);
            for (int k = 0; k < 3; k++) { int x0 = 2 + k * pw; rect(p, FRONT, x0, 14, x0 + pw - 1, 20, pouch); rect(p, FRONT, x0, 14, x0 + pw - 1, 15, web); set(p, FRONT, x0 + pw / 2 - 1, 15, 0xFF101114); }
            for (int f : new int[]{RIGHT, LEFT}) { int fw = faceW(p, f); for (int j = 12; j < 20; j += 2) rect(p, f, 0, j, fw, j + 1, web); }
            rect(p, FRONT, 1, 20, w - 1, 21, shade(c, 0.6f));
            // the back: the drag handle, the big lettering, the hydration pouch outline
            rect(p, BACK, cx - 2, 1, cx + 2, 3, web);
            if (swat) {
                rect(p,BACK,0,5,w,12,0xFF10161F);
                letters(p,BACK,"SWAT",6,ink);
                rect(p,BACK,3,2,w-3,3,0xFF515B67);
            }
            else if (military) { rect(p, BACK, 3, 6, w - 3, 8, shade(c, 0.6f)); rect(p, BACK, cx - 1, 9, cx + 1, 11, shade(c, 0.8f)); }
            rect(p, BACK, 3, 13, w - 3, 19, pouch); rect(p, BACK, 3, 13, w - 3, 14, web);
            rect(p, BACK, 1, 20, w - 1, 21, shade(c, 0.6f));
        }
    }

    /**
     * The base body where a clothing slot is empty: bare skin, and the non-removable underwear (plain
     * briefs; a band across the chest for a female body). Painted over the garment the record's indices would otherwise
     * show, and the loose outer layers of that slot cleared, so nothing stale is left on the figure.
     */
    private void underwear(Appearance look) {
        if (look.bare == 0) return;
        int skin = 0xFF000000 | look.skinRgb(), cloth = 0xFFE4E0D8, seam = shade(cloth, 0.8f);
        if ((look.bare & Appearance.BARE_TOP) != 0) {
            all(Part.TORSO, skin, 0.025f);
            clear(Part.JACKET);
            for (Part arm : new Part[]{Part.R_ARM, Part.L_ARM}) { sides(arm, 0, 22, skin, 0.025f); cap(arm, TOP, skin, 0.025f); }
            clear(Part.R_SLEEVE); clear(Part.L_SLEEVE);
            int w = faceW(Part.TORSO, FRONT), cx = w / 2;
            darken(Part.TORSO, BACK, cx - 1, 2, cx + 1, 18, 0.94f);
            if (look.female) { sides(Part.TORSO, 6, 11, cloth, 0.03f); sides(Part.TORSO, 10, 11, seam, 0.02f); }
            else { darken(Part.TORSO, FRONT, 1, 7, cx - 1, 8, 0.9f); darken(Part.TORSO, FRONT, cx + 1, 7, w - 1, 8, 0.9f); }
        }
        if ((look.bare & Appearance.BARE_LEGS) != 0) {
            for (Part leg : new Part[]{Part.R_LEG, Part.L_LEG}) {
                int keepFrom = (look.bare & Appearance.BARE_FEET) != 0 ? 24 : 24 - Outfit.shoes(look).rows();
                sides(leg, 0, keepFrom, skin, 0.025f);
                cap(leg, TOP, cloth, 0.03f);
                sides(leg, 0, 4, cloth, 0.03f); sides(leg, 3, 4, seam, 0.02f);
                darken(leg, FRONT, 0, 11, 99, 12, 0.95f);
            }
            clear(Part.R_PANTS); clear(Part.L_PANTS);
            // the briefs' waistband shows below a bare torso or a short top
            if ((look.bare & Appearance.BARE_TOP) != 0) { sides(Part.TORSO, 20, 24, cloth, 0.03f); sides(Part.TORSO, 20, 21, seam, 0.02f); }
        }
        if ((look.bare & Appearance.BARE_FEET) != 0) {
            for (Part leg : new Part[]{Part.R_LEG, Part.L_LEG}) {
                int from = (look.bare & Appearance.BARE_LEGS) != 0 ? 4 : 24 - Outfit.shoes(look).rows();
                sides(leg, Math.max(from, 18), 24, skin, 0.025f);
                cap(leg, BOTTOM, shade(skin, 0.85f), 0.02f);
                darken(leg, FRONT, 0, 23, 99, 24, 0.9f);
            }
        }
    }
    /** Clears an outer layer's texels (an empty slot leaves no loose cloth standing off the body). */
    private void clear(Part p) { for (int f = RIGHT; f <= BACK; f++) { int[] r = face(p, f); for (int j = 0; j < r[3]; j++) for (int i = 0; i < r[2]; i++) set(p, f, i, j, 0); } int[] t = face(p, TOP); for (int j = 0; j < t[3]; j++) for (int i = 0; i < t[2]; i++) set(p, TOP, i, j, 0); }

    private void tattoo(Part p, int f, int row, int[][] marks, int skin) {
        int[] r = face(p, f);
        for (int[] m : marks) {
            int i = m[0] + Math.max(0, r[2] / 2 - 2), j = row + m[1];
            if (i < 0 || j < 0 || i >= r[2] || j >= r[3]) continue;
            int c = get(p, f, i, j);
            int dr = Math.abs((c >> 16 & 255) - (skin >> 16 & 255)), dg = Math.abs((c >> 8 & 255) - (skin >> 8 & 255)), db = Math.abs((c & 255) - (skin & 255));
            if (dr + dg + db < 70) set(p, f, i, j, mix(c, m[2], 0.82f));
        }
    }

    private static final Part[][] BLOOD_PARTS = {{Part.HEAD, Part.HAT}, {Part.TORSO, Part.JACKET}, {Part.R_ARM, Part.R_SLEEVE}, {Part.L_ARM, Part.L_SLEEVE},
            {Part.R_LEG, Part.R_PANTS}, {Part.L_LEG, Part.L_PANTS}};

    /**
     * A scorch: charred black at its heart, a ring of browned, singed cloth or skin round it, flecked with grey ash; while
     * it smoulders (wet) the edge of the black glows ember-orange. Ragged, from its own noise, on the base layer and any
     * armor over it (metal darkens and blues rather than burning: it is only sooted).
     */
    private void scorch(rpg.actor.Blood.Mark m) {
        int[] r = face(BLOOD_PARTS[m.part()][0], m.face());
        int w = r[2], h = r[3];
        if (w <= 0 || h <= 0) return;
        float cx = m.u() * w, cy = m.v() * h, rad = m.radius();
        long sd = m.seed() * 0x9E3779B97F4A7C15L;
        for (int layer = 0; layer < 2; layer++) {
            Part p = BLOOD_PARTS[m.part()][layer];
            for (int j = (int) Math.floor(cy - rad - 2); j <= cy + rad + 2; j++) for (int i = (int) Math.floor(cx - rad - 2); i <= cx + rad + 2; i++) {
                if (i < 0 || j < 0 || i >= w || j >= h) continue;
                long hh = (sd + i * 0x632BE59BD9B4E019L + j * 0x85EBCA77C2B2AE63L);
                hh ^= hh >>> 31; hh *= 0xBF58476D1CE4E5B9L; hh ^= hh >>> 29;
                float noise = (hh & 1023) / 1023f;
                // flames climb: the scorch reaches further up its face than down
                float d = (float) Math.hypot(i + 0.5f - cx, (j + 0.5f - cy) * (j < cy ? 0.8f : 1.2f)) / Math.max(0.5f, rad);
                float edge = 0.75f + noise * 0.5f;
                if (d > edge + 0.45f) continue;
                int c = get(p, m.face(), i, j);
                if ((c >>> 24) == 0) continue;
                int out;
                if (d < edge * 0.7f) out = ((hh >>> 12) & 7) == 0 ? 0xFF6E6A66 : mix(0xFF141110, c, 0.12f + noise * 0.1f);          // charred through, ash flecks
                else if (d < edge) out = m.wet() && ((hh >>> 16) & 3) == 0 ? 0xFFE0702A : mix(0xFF2A1E16, c, 0.35f);                 // the burning line
                else out = mix(c, 0xFF5A3A22, 0.45f * (1 - (d - edge) / 0.45f));                                                      // singed round it
                set(p, m.face(), i, j, out);
            }
        }
    }

    private static int garment(int index) { return 0xFF000000 | Appearance.color(index); }

    private static int suiting(int index) {
        int colour = garment(index);
        // Charcoal cloth needs a lighter field than black leather to retain its weave in shade.
        return colour == 0xFF1B1C20 ? 0xFF555860 : colour;
    }
    /** A lighter or darker companion of a garment colour (linings, undershirts, trims), never another catalog colour. */
    private static int companion(int rgb, float k) { return k >= 1 ? mix(rgb, 0xFFF0EBDD, k - 1) : shade(rgb, k); }

    private void head(Appearance look) {
        int skin = 0xFF000000 | look.skinRgb(), hair = 0xFF000000 | Appearance.hairColor(look.hairColor);
        all(Part.HEAD, skin, 0.025f);
        cap(Part.HEAD, BOTTOM, shade(skin, 0.78f), 0.02f);
        // the hair as it lies on the scalp under the volume: roots for the styles that have them, stubble on shaved sides
        int rows = HairMeshes.scalpRows(look.female, look.hair);
        boolean shaved = HairMeshes.shavedSides(look.female, look.hair);
        if (rows > 0) {
            int scalp = shade(hair, 0.92f);
            cap(Part.HEAD, TOP, scalp, 0.08f);
            for (int i = 0; i < 16; i++) for (int j = 0; j < rows; j++) set(Part.HEAD, BACK, i, j, grain(scalp, Part.HEAD, BACK, i, j, 0.08f));
            for (int f : new int[]{RIGHT, LEFT}) for (int i = 0; i < 16; i++) {
                boolean front = f == RIGHT ? i >= 12 : i <= 3;
                int r = front ? Math.min(rows, 6) : Math.min(rows, 7) + (i % 3 == 0 ? 1 : 0);
                for (int j = 0; j < r; j++) set(Part.HEAD, f, i, j, grain(mix(scalp,skin,shaved?.68f*j/r:.16f*j/r), Part.HEAD, f, i, j, 0.08f));
            }
            // A continuous hairline sweeping into the temples. Keep the centre clear under a part.
            for (int i = 0; i < 16; i++) {
                int edge = Math.min(i, 15 - i);
                int depth = edge < 2 ? 4 : edge < 4 ? 3 : 2;
                if (look.hair == 4 && i < 6) depth++;
                if (look.hair == 5 && (i & 1) == 0) depth--;
                for (int j = 0; j < depth; j++)
                    set(Part.HEAD, FRONT, i, j, grain(scalp, Part.HEAD, FRONT, i, j, 0.055f));
            }
        } else if (look.hair == 0) darken(Part.HEAD, TOP, 0, 0, 16, 16, 1.06f);   // bald: the scalp catches the light
        if (shaved) {
            // a fade: dense under the top, thinning down the sides and the back to bare skin above the ears and the nape
            for (int f : new int[]{RIGHT, LEFT, BACK}) for (int i = 0; i < 16; i++) for (int j = 0; j < 11; j++)
                set(Part.HEAD, f, i, j, grain(mix(skin, hair, Math.max(0.08f, 0.62f - j * 0.055f)), Part.HEAD, f, i, j, 0.1f));
        }
        // ears: on both sides, level with the eyes
        for (int f : new int[]{RIGHT, LEFT}) {
            int c0 = f == RIGHT ? 6 : 7;
            rect(Part.HEAD, f, c0, 8, c0 + 3, 12, shade(skin, 0.9f));
            rect(Part.HEAD, f, c0 + 1, 9, c0 + 2, 11, shade(skin, 0.74f));
        }
        // the face (the viewer's left is the figure's right)
        int brow = look.hair == 0 && look.beard == 0 ? shade(hair, 0.8f) : shade(hair, 0.85f);
        if (look.female) {
            // hers are finer and arched: a thin line, high in the middle, falling at the outer ends, softened toward the skin
            int fine = mix(skin, brow, 0.75f);
            rect(Part.HEAD, FRONT, 3, 5, 6, 6, fine); set(Part.HEAD, FRONT, 2, 6, fine);
            rect(Part.HEAD, FRONT, 10, 5, 13, 6, fine); set(Part.HEAD, FRONT, 13, 6, fine);
        } else {
            rect(Part.HEAD, FRONT, 2, 6, 6, 7, brow);
            rect(Part.HEAD, FRONT, 10, 6, 14, 7, brow);
        }
        rect(Part.HEAD, FRONT, 2, 7, 7, 8, shade(skin, 0.9f));   // lids
        rect(Part.HEAD, FRONT, 9, 7, 14, 8, shade(skin, 0.9f));
        int iris = 0xFF000000 | Appearance.eyeColor(look.eyeColor);
        for (int e = 0; e < 2; e++) {
            int x0 = e == 0 ? 3 : 10;
            rect(Part.HEAD, FRONT, x0, 8, x0 + 3, 10, 0xFFF2EEE6);
            int ix = x0 + 1;
            rect(Part.HEAD, FRONT, x0, 8, x0 + 3, 9, 0xFFD5CAC0);
            set(Part.HEAD, FRONT, ix, 8, mix(iris, 0xFF15151C, 0.78f));
            set(Part.HEAD, FRONT, ix, 9, shade(iris, 1.14f));
            set(Part.HEAD, FRONT, e == 0 ? x0 : x0 + 2, 8, mix(iris, skin, 0.38f));
            rect(Part.HEAD, FRONT, x0, 10, x0 + 3, 11, shade(skin, 0.91f));
            if (look.female) {
                // lashes along the lid, flicked out at the outer corner
                rect(Part.HEAD, FRONT, x0, 7, x0 + 3, 8, 0xFF1E1A1A);
                set(Part.HEAD, FRONT, e == 0 ? x0 - 1 : x0 + 3, 7, 0xFF1E1A1A);
                set(Part.HEAD, FRONT, e == 0 ? x0 - 1 : x0 + 3, 6, mix(skin, 0xFF1E1A1A, 0.6f));
            }
        }
        rect(Part.HEAD, FRONT, 7, 8, 9, 11, shade(skin, 0.95f));   // the nose's bridge and tip
        rect(Part.HEAD, FRONT, 6, 11, 10, 12, shade(skin, 0.82f));
        set(Part.HEAD, FRONT, 6, 11, shade(skin, 0.7f)); set(Part.HEAD, FRONT, 9, 11, shade(skin, 0.7f));
        int lip = mix(skin, look.female ? 0xFFB04050 : 0xFF8A4038, look.female ? 0.5f : 0.38f);
        rect(Part.HEAD, FRONT, 6, 13, 10, 14, lip);
        rect(Part.HEAD, FRONT, 6, 14, 10, 15, shade(skin, 0.9f));
        if (look.female) { rect(Part.HEAD, FRONT, 2, 11, 4, 13, mix(skin, 0xFFE07080, 0.16f)); rect(Part.HEAD, FRONT, 12, 11, 14, 13, mix(skin, 0xFFE07080, 0.16f)); }
        darken(Part.HEAD, FRONT, 0, 15, 16, 16, 0.9f);              // under the jaw
        if (look.female) {                                           // a softer, narrower jaw: its corners fall into shadow
            darken(Part.HEAD, FRONT, 0, 13, 1, 16, 0.86f); darken(Part.HEAD, FRONT, 15, 13, 16, 16, 0.86f);
            darken(Part.HEAD, FRONT, 1, 15, 2, 16, 0.9f); darken(Part.HEAD, FRONT, 14, 15, 15, 16, 0.9f);
        }
        // stubble, and the shadow a beard's roots leave under its volume
        float st = look.female ? 0 : HairMeshes.stubble(look.beard);
        if (st > 0) {
            int bc = mix(skin, 0xFF000000 | Appearance.hairColor(look.beardColor), st);
            for (int i = 1; i < 15; i++) for (int j = 11; j < 16; j++) {
                if (j < 13 && i > 4 && i < 11) continue;              // the lips and the nose's foot stay clear
                float density=Math.min(1,.53f+.16f*(j-11));
                int root=mix(skin,bc,density);
                set(Part.HEAD,FRONT,i,j,grain(root,Part.HEAD,FRONT,i,j,.09f));
            }
            rect(Part.HEAD, FRONT, 5, 12, 11, 13, mix(skin, 0xFF000000 | Appearance.hairColor(look.beardColor), st * 0.9f));
            for (int f : new int[]{RIGHT, LEFT}) for (int i = 0; i < 16; i++) for (int j = 12; j < 16; j++) if (f == RIGHT ? i >= 9 : i <= 6) set(Part.HEAD, f, i, j, bc);
            rect(Part.HEAD, FRONT, 6, 13, 10, 14, lip);
        }
        // scars a fight left: a pale, slightly raised line with a darker edge, over everything but a mask
        if (look.scars != 0) {
            int scar = mix(skin, 0xFFE9C9C0, 0.55f), edge = shade(skin, 0.78f);
            if ((look.scars & 1) != 0) for (int k = 0; k < 5; k++) { set(Part.HEAD, FRONT, 3 + k / 2, 4 + k, scar); set(Part.HEAD, FRONT, 4 + k / 2, 4 + k, edge); }   // through the left brow
            if ((look.scars & 2) != 0) for (int k = 0; k < 4; k++) { set(Part.HEAD, FRONT, 11 + k, 10 + k / 2, scar); set(Part.HEAD, FRONT, 11 + k, 11 + k / 2, edge); } // across the right cheek
            if ((look.scars & 4) != 0) { set(Part.HEAD, FRONT, 7, 15, scar); set(Part.HEAD, FRONT, 8, 15, scar); set(Part.HEAD, FRONT, 8, 14, edge); }                     // a nick on the chin
        }
    }

    // ------------------------------------------------------------------ clothes (catalogs, see Outfit)
    private void torso(Appearance look) {
        Outfit.Top t = Outfit.top(look);
        Outfit.Legs l = Outfit.legs(look);
        Part p = Part.TORSO;
        int skin = 0xFF000000 | look.skinRgb(), top = 0xFF000000 | look.topRgb(), under = companion(top, 1.55f);
        int w = faceW(p, FRONT), cx = w / 2, h = faceH(p, FRONT);
        // the undershirt, where something is worn over it, is a pale companion of the garment
        all(p, t.layer() == Outfit.LAYER_NONE ? top : under, 0.05f);
        if (t.layer() == Outfit.LAYER_UNDERSHIRT || t.layer() == Outfit.LAYER_OPEN_FRONT) {
            // the bodice, vest or waistcoat itself
            for (int f = RIGHT; f <= BACK; f++) {
                int fw = faceW(p, f);
                for (int j = t.neck() == Outfit.NECK_SCOOP ? 6 : 2; j < h; j++) for (int i = 0; i < fw; i++) set(p, f, i, j, grain(top, p, f, i, j, 0.05f));
            }
            cap(p, TOP, under, 0.04f);
            if (t.layer() == Outfit.LAYER_OPEN_FRONT) rect(p, FRONT, cx - 2, 0, cx + 2, h, under);       // open down the front
            if (t.neck() == Outfit.NECK_V) for (int j = 0; j < 10; j++) rect(p, FRONT, cx - 1 - (10 - j) / 3, j, cx + 1 + (10 - j) / 3, j + 1, under);
        }
        if (t.layer() == Outfit.LAYER_OVER_TUNIC) sides(p, 0, h, top, 0.05f);
        // the neckline
        switch (t.neck()) {
            case Outfit.NECK_CREW -> { rect(p, FRONT, cx - 2, 0, cx + 2, 1, skin); rect(p, TOP, cx - 2, faceH(p, TOP) / 2 - 1, cx + 2, faceH(p, TOP), skin); sides(p, 0, 1, shade(top, 0.85f), 0.03f); rect(p, FRONT, cx - 2, 0, cx + 2, 1, skin); }
            case Outfit.NECK_V -> { if (t.layer() == Outfit.LAYER_NONE) for (int j = 0; j < 5; j++) rect(p, FRONT, cx - 2 + j / 2, j, cx + 2 - j / 2, j + 1, skin); rect(p, TOP, cx - 2, faceH(p, TOP) / 2 - 1, cx + 2, faceH(p, TOP), skin); }
            case Outfit.NECK_SCOOP -> { for (int j = 0; j < 4; j++) rect(p, FRONT, 2 + j / 2, j, w - 2 - j / 2, j + 1, skin); rect(p, TOP, 1, 0, faceW(p, TOP) - 1, faceH(p, TOP), skin); }
            case Outfit.NECK_HIGH -> { cap(p, TOP, shade(top, 0.9f), 0.03f); rect(p, TOP, cx - 1, faceH(p, TOP) / 2 - 1, cx + 1, faceH(p, TOP), shade(top, 0.75f)); sides(p, 0, 2, shade(top, 0.92f), 0.03f); }
            case Outfit.NECK_COLLAR -> { for (int j = 0; j < 6; j++) rect(p, FRONT, cx - 1 - j / 3, j, cx + 1 + j / 3, j + 1, skin); rect(p, FRONT, cx - 4, 0, cx - 2, 3, companion(top, 1.2f)); rect(p, FRONT, cx + 2, 0, cx + 4, 3, companion(top, 1.2f)); rect(p, TOP, cx - 2, faceH(p, TOP) / 2 - 1, cx + 2, faceH(p, TOP), skin); }
            case Outfit.NECK_WRAP -> {
                for (int j = 0; j < 12; j++) { set(p, FRONT, Math.min(w - 1, cx - 3 + j), j, shade(top, 0.78f)); set(p, FRONT, Math.min(w - 1, cx - 2 + j), j, shade(top, 0.86f)); }
                for (int j = 0; j < 4; j++) rect(p, FRONT, cx - 2, j, cx - 2 + 4 - j, j + 1, skin);
                rect(p, TOP, cx - 2, faceH(p, TOP) / 2 - 1, cx + 2, faceH(p, TOP), skin);
            }
            case Outfit.NECK_ONE_SHOULDER -> {
                // bare on the figure's left shoulder, the drape running across from the right
                int tw = faceW(p, TOP);
                rect(p, TOP, tw / 2, 0, tw, faceH(p, TOP), skin);
                for (int j = 0; j < 8; j++) rect(p, FRONT, cx + 1 + j / 2, j, w, j + 1, skin);
                for (int j = 0; j < 8; j++) rect(p, BACK, 0, j, Math.max(0, cx - 1 - j / 2), j + 1, skin);
                rect(p, LEFT, 0, 0, faceW(p, LEFT), 4, skin);
            }
            default -> { }
        }
        // the shape under the cloth: fitted garments follow the body, loose ones fold
        if (t.fitted()) { darken(p, FRONT, 0, 0, 1, h, 0.86f); darken(p, FRONT, w - 1, 0, w, h, 0.86f); darken(p, FRONT, 1, 16, w - 1, 17, 0.92f); }
        else { for (int j = 4; j < h; j += 5) darken(p, FRONT, 1 + (j % 3), j, 2 + (j % 3), j + 3, 0.92f); }
        if (look.bodyType == Appearance.HEAVY) { darken(p, FRONT, 1, 14, w - 1, 15, 0.9f); darken(p, RIGHT, 0, 0, 99, h, 0.95f); darken(p, LEFT, 0, 0, 99, h, 0.95f); }
        if (look.bodyType == Appearance.MASCULINE && !look.female) { darken(p, FRONT, 1, 7, cx - 1, 8, 0.9f); darken(p, FRONT, cx + 1, 7, w - 1, 8, 0.9f); }
        if (look.female) { darken(p, FRONT, 1, 8, cx - 1, 9, 0.86f); darken(p, FRONT, cx + 1, 8, w - 1, 9, 0.86f); darken(p, FRONT, 1, 5, w - 1, 6, 1.07f); darken(p, FRONT, 0, 12, w, 15, 0.95f); }
        darken(p, BACK, cx - 1, 2, cx + 1, 18, 0.94f);              // the spine's crease
        // details
        switch (t.detail()) {
            case Outfit.T_TEE -> {
                rect(p, FRONT, cx - 3, 1, cx + 3, 2, shade(top, 0.83f));
                // Bound neckline, shoulder seams and folds gathering at the hip.
                rect(p, FRONT, cx - 2, 2, cx + 2, 3, shade(top, 0.93f));
                for (int y = 0; y < 3; y++) {
                    set(p, FRONT, y, y + 1, shade(top, 0.89f));
                    set(p, FRONT, w - 1 - y, y + 1, shade(top, 0.89f));
                }
                darken(p, FRONT, 1, 17, 5, 18, 0.90f);
                darken(p, FRONT, 0, 18, 3, 19, 0.94f);
                darken(p, FRONT, w - 5, 19, w - 1, 20, 0.91f);
            }
            case Outfit.T_POLO -> {
                rect(p, FRONT, cx - 1, 2, cx + 1, 9, shade(top, 0.73f));
                for (int y = 3; y <= 7; y += 2) set(p, FRONT, cx, y, 0xFFDAD8C7);
                rect(p, FRONT, w - 6, 7, w - 2, 12, shade(top, 0.91f));
                rect(p, FRONT, w - 6, 7, w - 2, 8, shade(top, 0.66f));
                set(p, FRONT, w - 4, 8, 0xFFE2D8C1);
            }
            case Outfit.T_HOOD -> {
                int seam = shade(top, 0.75f);
                for (int side : new int[]{-1, 1}) {
                    int x = cx + (side < 0 ? -3 : 2);
                    for (int j = 0; j < 4; j++) set(p, FRONT, x + side * (j + 1), 13 + j, seam);
                }
                for (int j = 0; j < 6; j++)
                    rect(p, FRONT, Math.max(1, cx - 3 - j), 13 + j, Math.min(w - 1, cx + 3 + j), 14 + j, shade(top, 0.95f));
                rect(p, FRONT, cx - 3, 12, cx + 3, 13, seam);
                rect(p, FRONT, 2, 19, w - 2, 20, seam);
            }
            case Outfit.T_LEATHER -> {
                rect(p, FRONT, cx - 1, 3, cx + 1, h, shade(top, 0.52f));
                for (int j = 4; j < h; j++) set(p, FRONT, cx, j, (j & 1) == 0 ? 0xFF918777 : 0xFF564F48);
                for (int side : new int[]{-1, 1}) {
                    int x = side < 0 ? 2 : w - 3;
                    for (int j = 0; j < 4; j++) {
                        set(p, FRONT, x + side * (j / 2), 14 + j, 0xFF161718);
                        set(p, FRONT, x - side * j, 2 + j, companion(top, 1.16f));
                    }
                }
                darken(p, BACK, 0, 5, w, 6, 0.62f);
            }
            case Outfit.T_LACES -> { for (int j = 6; j < 20; j += 2) { set(p, FRONT, cx - 1, j, 0xFFE8DCC0); set(p, FRONT, cx, j + 1, 0xFFE8DCC0); } darken(p, FRONT, cx - 1, 5, cx + 1, 21, 0.75f); for (int j = 6; j < 20; j += 2) { set(p, FRONT, cx - 1, j, 0xFFE8DCC0); set(p, FRONT, cx, j + 1, 0xFFE8DCC0); } }
            case Outfit.T_BUTTONS -> { rect(p, FRONT, cx - 1, 3, cx + 1, 22, shade(top, 0.85f)); for (int j = 5; j < 22; j += 4) set(p, FRONT, cx, j, 0xFFD8C890); }
            case Outfit.T_SASH -> { sides(p, 17, 20, companion(top, 0.62f), 0.04f); rect(p, FRONT, 1, 18, 4, 23, companion(top, 0.62f)); }
            case Outfit.T_POLICE -> {
                // placket and buttons, two flap pockets, the shield badge over the left breast, a name plate over the
                // right, the radio mic on the shoulder strap, and the black duty belt with its silver buckle and pouches
                int dark = shade(top, 0.72f), gold = 0xFFE2C25A, goldDeep = 0xFFA8892E, silver = 0xFFD9DCE2;
                rect(p, FRONT, cx - 1, 3, cx + 1, 19, shade(top, 0.86f));
                for (int j = 5; j < 19; j += 4) set(p, FRONT, cx, j, silver);
                int lp = Math.max(1, cx - 6), rp = cx + 2;
                rect(p, FRONT, lp, 7, lp + 4, 11, dark); rect(p, FRONT, lp, 7, lp + 4, 8, shade(top, 0.6f));
                rect(p, FRONT, rp, 7, rp + 4, 11, dark); rect(p, FRONT, rp, 7, rp + 4, 8, shade(top, 0.6f));
                // the badge: a small gold shield
                rect(p, FRONT, rp + 1, 3, rp + 4, 6, gold); set(p, FRONT, rp + 2, 6, gold); set(p, FRONT, rp + 2, 4, goldDeep);
                // the name plate
                rect(p, FRONT, lp, 5, lp + 4, 6, silver);
                // the radio on the shoulder
                rect(p, FRONT, Math.max(0, lp - 1), 1, lp + 1, 3, 0xFF15161A);
                // the duty belt
                sides(p, 19, 22, 0xFF111214, 0.04f);
                rect(p, FRONT, cx - 1, 19, cx + 1, 22, silver);
                rect(p, FRONT, 1, 19, 3, 22, 0xFF22242A); rect(p, FRONT, w - 3, 19, w - 1, 22, 0xFF22242A);
                rect(p, RIGHT, 1, 19, 4, 23, 0xFF1A1B1F); rect(p, LEFT, 1, 19, 4, 23, 0xFF1A1B1F);
                rect(p,BACK,0,3,w,10,0xFF182333);
                letters(p,BACK,Appearance.department(look.topColor),4,0xFFF3F2DC);
                rect(p,BACK,1,10,w-1,11,shade(top,.76f));
            }
            case Outfit.T_TACTICAL -> {
                // a quarter-zip collar, two sleeve-pen pockets high on the chest, a darker side panel down each flank
                int seam = shade(top, 0.74f);
                rect(p, FRONT, cx - 1, 0, cx, 6, seam); set(p, FRONT, cx - 1, 6, 0xFF8A8E96);
                rect(p, FRONT, Math.max(1, cx - 6), 4, cx - 2, 8, shade(top, 0.86f)); rect(p, FRONT, Math.max(1, cx - 6), 4, cx - 2, 5, seam);
                rect(p, FRONT, cx + 2, 4, Math.min(w - 1, cx + 6), 8, shade(top, 0.86f)); rect(p, FRONT, cx + 2, 4, Math.min(w - 1, cx + 6), 5, seam);
                rect(p, RIGHT, 0, 2, faceW(p, RIGHT), h, shade(top, 0.9f)); rect(p, LEFT, 0, 2, faceW(p, LEFT), h, shade(top, 0.9f));
                // the rigger's belt
                sides(p, 20, 23, 0xFF15161A, 0.03f); rect(p, FRONT, cx - 2, 20, cx + 2, 23, 0xFF3A3D44);
            }
            case Outfit.T_INMATE -> {
                // a one-piece jumpsuit: a zip down the front, a breast pocket, the facility's stencil across the back
                int seam = shade(top, 0.78f), ink = 0xFF1A1A1A;
                rect(p, FRONT, cx - 1, 2, cx, 22, seam);
                rect(p, FRONT, cx + 2, 6, cx + 5, 9, seam);
                rect(p, BACK, 2, 4, w - 2, 9, companion(top, 1.18f));
                for (int i = 3; i < w - 3; i++) if (i % 3 != 2) { set(p, BACK, i, 5, ink); set(p, BACK, i, 7, ink); }
                for (int i = 3; i < w - 3; i += 3) set(p, BACK, i, 6, ink);
                sides(p, 21, 24, seam, 0.04f);
            }
            default -> { }
        }
        // what holds it at the waist
        boolean skirt = Outfit.skirtLength(look) > 0;
        if (t.detail() == Outfit.T_TEE || t.detail() == Outfit.T_POLO || t.detail() == Outfit.T_HOOD
                || t.detail() == Outfit.T_LEATHER || (look.bare & Appearance.BARE_LEGS) != 0) {
            int band = t.detail() == Outfit.T_HOOD || t.detail() == Outfit.T_LEATHER ? 3 : 1;
            sides(p, h - band, h, shade(top, band == 1 ? 0.89f : 0.73f), 0.025f);
        } else if (t.belt()) { sides(p, 19, 21, 0xFF4A3420, 0.06f); rect(p, FRONT, cx - 1, 19, cx + 1, 21, 0xFFC8A040); }
        else if (t.hem() == Outfit.HEM_WAIST) {
            int legsCol = 0xFF000000 | look.bottomRgb();
            if (l.kind() == Outfit.L_TROUSERS || l.kind() == Outfit.L_SHORTS || l.kind() == Outfit.L_CROPPED || l.kind() == Outfit.L_BREECHES || l.kind() == Outfit.L_DIVIDED) {
                sides(p, 22, 24, 0xFF4A3420, 0.06f); rect(p, FRONT, cx - 1, 22, cx + 1, 24, 0xFFC8A040);
                if (l.detail() == Outfit.D_DRAWSTRING) { sides(p, 21, 24, shade(legsCol, 0.9f), 0.05f); set(p, FRONT, cx - 1, 23, 0xFFEDE6D2); set(p, FRONT, cx, 23, 0xFFEDE6D2); set(p, FRONT, cx - 1, 24 - 0, 0xFFEDE6D2); }
            } else sides(p, 22, 24, skirt ? legsCol : shade(legsCol, 0.9f), 0.05f);
        }
        // the hood's fall down the back
        if (t.detail() == Outfit.T_HOOD) { rect(p, BACK, 1, 0, w - 1, 6, shade(top, 0.82f)); rect(p, BACK, 2, 6, w - 2, 7, shade(top, 0.7f)); }
        // Retail cuts. Paint before copying the cloth to the loose outer shell.
        int ivory = 0xFFF6F0DB, ink = 0xFF232337;
        switch (look.top) {
            case 23 -> {
                rect(p, FRONT, cx-1, 2, cx+1, h, shade(top,.63f));
                rect(p, FRONT, cx, 3, cx+1, h, ivory);
                rect(p, FRONT, cx-1, 6, cx+1, 8, 0xFFEED180);
                for (int j=0; j<4; j++) for (int sign : new int[]{-1,1})
                    set(p, FRONT, cx+sign*(4+j), 16+j, shade(top,.7f));
            }
            case 24 -> {
                sides(p,21,23,ink,0);
                rect(p,FRONT,2,7,w-2,11,0xFFBB383C);
                rect(p,FRONT,3,11,w-3,13,ink);
                rect(p,FRONT,3,8,w-3,10,ink);
                set(p,FRONT,4,9,ivory);
                set(p,FRONT,w-5,9,ivory);
                rect(p,FRONT,cx-1,11,cx+1,12,ivory);
            }
            case 25 -> {
                rect(p,FRONT,w-5,7,w-2,9,ivory);
                rect(p,FRONT,w-4,9,w-3,10,0xFFFDB942);
                sides(p,22,23,ivory,0);
            }
            case 26 -> {
                for (int face : new int[]{FRONT,BACK}) {
                    rect(p,face,cx-5,7,cx-1,16,ivory);
                    rect(p,face,cx-4,8,cx-2,15,top);
                    rect(p,face,cx,7,cx+5,9,ivory);
                    for(int j=0;j<7;j++) rect(p,face,cx+3-j/2,9+j,cx+5-j/2,10+j,ivory);
                }
                sides(p,20,21,ivory,0);
            }
            case 27 -> {
                for(int j=6;j<21;j+=4) sides(p,j,j+1,0xFF999BA5,0);
                rect(p,FRONT,cx-1,3,cx+1,11,ink);
                for(int j=4;j<11;j+=3) set(p,FRONT,cx,j,ivory);
            }
            case 28 -> {
                sides(p,21,24,ivory,.02f);
                for(int j=0;j<6;j++) rect(p,FRONT,3+j,8+j,7+j,9+j,0xFFFFA23D);
            }
            case 29 -> {
                sides(p,19,h,skin,.025f);
                sides(p,18,19,shade(top,.72f),0);
                for(int j=-3;j<=3;j++) for(int i=-3;i<=3;i++)
                    if(i*i+j*j<=5 || i==0 || j==0 || Math.abs(i)==Math.abs(j))
                        set(p,FRONT,cx+i,11+j,i*i+j*j<=5 ? 0xFFFFB232 : ivory);
            }
            case 30 -> plaid(p, h, top);
            case 31 -> {
                // slept in. Washed out at the shoulders, something down the front, hem coming apart
                sides(p, 0, 5, mix(top, 0xFFE9E2D0, .3f), .03f);
                blot(p, FRONT, cx+2, 9, 3, shade(top,.74f)); blot(p, FRONT, cx-4, 16, 2, mix(top,0xFF7A5A34,.45f)); blot(p, BACK, cx-1, 12, 3, shade(top,.8f));
                for (int f = RIGHT; f <= BACK; f++) for (int i = 0; i < faceW(p,f); i++) if ((i*7+f*3)%5 < 2) set(p, f, i, h-1, shade(top,.62f));
                rect(p, FRONT, cx+3, 17, cx+6, 18, skin); set(p, FRONT, cx+4, 18, skin); set(p, FRONT, cx+2, 17, shade(top,.6f));
            }
        }
        var cut = look.apparel.at(Apparel.Position.BASE);
        if (cut != null) {
            weave(p, 1, h, cut, skin);
            if (cut.cut() == Apparel.Cut.CROP_TANK || cut.cut() == Apparel.Cut.BUSTIER) { sides(p, 17, h, skin, .025f); sides(p, 16, 17, shade(top, .72f), 0); }
            if (cut.cut() == Apparel.Cut.STRAPLESS || cut.cut() == Apparel.Cut.BUSTIER) { sides(p, 0, 4, skin, .025f); cap(p, TOP, skin, .025f); sides(p, 4, 5, shade(top, .8f), 0); }
            badge(p, cut, top);
        }
        // loose garments stand off the body: their cloth is the outer layer too (armor is painted over it)
        if (t.loose() > 0 && t.layer() != Outfit.LAYER_UNDERSHIRT) {
            Part o = Part.JACKET;
            for (int f = RIGHT; f <= BACK; f++) { int[] r = face(o, f); for (int j = 2; j < r[3]; j++) for (int i = 0; i < r[2]; i++) set(o, f, i, j, get(p, f, i, j)); }
            if (t.neck() != Outfit.NECK_ONE_SHOULDER) cap(o, TOP, top, 0.04f);
            rect(o, TOP, cx - 3, faceH(o, TOP) / 2 - 2, cx + 3, faceH(o, TOP), 0);
            rect(o, FRONT, cx - 3, 0, cx + 3, 4, 0);
        }
    }

    /** What's printed, woven or spilt on it, over the plain cloth. Every pixel lands the same place every time. */
    private void weave(Part p, int from, int to, Apparel.Style s, int skin) {
        int a = 0xFF000000 | s.trim(), b = 0xFF000000 | s.accent();
        float rough = s.material().grain();
        for (int f = RIGHT; f <= BACK; f++) for (int i = 0; i < faceW(p, f); i++) for (int j = from; j < to; j++) {
            int was = get(p, f, i, j);
            if (was == skin || was >>> 24 == 0) continue;
            int x = i + f * 5, r = Math.floorMod(x * 73 + j * 151 + x * j * 7, 101), c = was;
            switch (s.graphic()) {
                case HULA -> {
                    // A little dancer and a flower share the repeat. Leave enough blue to see both.
                    int u=(i+4*(j/10))%8, v=j%10;
                    if (v==1 && u==3 || v==2 && (u==1 || u==5) || v==3 && u>=2 && u<=4
                            || v==4 && u==3 || v==8 && (u==2 || u==4)) c=b;
                    if (v>=5 && v<=7 && Math.abs(u-3)<=v-5 || v==0 && u==3
                            || Math.abs(u-6)+Math.abs(v-5)==1) c=a;
                }
                case REFLECTIVE -> {
                    if(j==11 || j==12 || j==17 || j==18) c=a;
                    if(j==13 || j==19) c=b;
                }
                case BANK, SECURITY, STORE, COURIER, CLINIC, EMT -> {
                    if(p==Part.TORSO && f==FRONT && i>=faceW(p,f)-5 && i<faceW(p,f)-2 && j>=6 && j<=8)
                        c=j==6 ? a : b;
                }
                case TIGER -> { if (s.position()!=Apparel.Position.BASE && Math.floorMod(j * 2 + (int) (2.4 * Math.sin(x * .9)), 7) < 2) c = a; }
                case SNAKE, CROC -> c = (x + j) % 4 == 0 || Math.floorMod(x - j, 4) == 0 ? shade(was, .7f) : r < 22 ? mix(was, a, .5f) : was;
                case LEOPARD -> c = r < 16 ? a : r < 27 ? b : was;
                case CAMO -> { int k = Math.floorMod((x / 2) * 5 + (j / 2) * 3 + (x / 3) * (j / 3), 7); c = k < 2 ? a : k == 3 ? b : was; }
                case GINGHAM, CHECK, PLAID -> c = (x / 2 % 2 == 0) == (j / 2 % 2 == 0) ? mix(was, a, .55f) : was;
                case PAISLEY, JACQUARD -> { int k = Math.floorMod(x * 2 + j * 3, 11); c = k == 0 ? a : k == 4 ? mix(was, a, .5f) : was; }
                case PATCHWORK -> c = shade(was, .78f + .11f * Math.floorMod(x / 3 * 7 + j / 4 * 5, 5));
                case GLITTER, DIAMANTE, CRYSTAL -> { if (r < (s.graphic() == Apparel.Graphic.CRYSTAL ? 5 : 13)) c = mix(was, 0xFFFFFFFF, .7f); }
                case LACE -> { if (x % 3 == 0 && j % 2 == 0) c = mix(was, skin, .7f); }
                case TRICOLOR -> { int k = j % 9; c = k == 3 ? a : k == 5 ? b : was; }
                case RIB, TERRY, WOVEN -> { if (x % 2 == 0) c = shade(was, .9f); }
                case WASHED -> c = mix(was, 0xFFECE7DC, Math.max(0, .3f - .02f * Math.abs(j - (from + to) / 2f)));
                case PAINT, PAINT_RIP -> { if (r < 7) c = a; else if (r > 95) c = b; }
                case SCUFF -> { if (r < 11) c = mix(was, 0xFFB9AE9C, .4f); }
                default -> { }
            }
            // Let light travel across the bias of shiny cloth. Keep the highlight
            // on the original dye so a print doesn't wash out into a white stripe.
            if (s.material()==Apparel.Material.SATIN || s.material()==Apparel.Material.SILK
                    || s.material()==Apparel.Material.VELOUR || s.material()==Apparel.Material.PATENT) {
                int bias=Math.floorMod(i*2+j+f*3,17);
                c=shade(c,bias<3 ? 1.12f : bias>=13 ? .92f : 1);
            }
            if (rough > .05f) c = shade(c, 1 + rough * ((r % 9) / 4f - 1));
            set(p, f, i, j, c);
        }
        switch (s.graphic()) {
            case STAIN -> { blot(p, FRONT, 5, from + 9, 2, shade(0xFF000000 | s.rgb(), .7f)); blot(p, FRONT, 2, from + 13, 1, b); }
            case RIP, PAINT_RIP, TORN -> { for (int j : new int[]{from + 9, from + 14}) if (j < to) { rect(p, FRONT, 2, j, 5, j + 1, skin); rect(p, FRONT, 2, j - 1, 5, j, 0xFFE8E4DA); } }
            case CROSS -> { for (int k = 0; k < 3; k++) { set(p, FRONT, 1 + k, from + 5 + k, a); set(p, FRONT, 3 - k, from + 5 + k, a); } }
            case STRIPE, COURT, XYZ, SWAGGYS -> { if (p == Part.R_LEG || p == Part.L_LEG) rect(p, p == Part.R_LEG ? RIGHT : LEFT, 3, from, 5, to, a); }
            case CREASE -> { int m = faceW(p, FRONT) / 2; rect(p, FRONT, m, from + 1, m + 1, to, shade(0xFF000000 | s.rgb(), 1.2f)); }
            case FRAY -> sides(p, to - 1, to, mix(0xFF000000 | s.rgb(), 0xFFF2EFE6, .5f), .1f);
            case ZIP -> { int m = faceW(p, FRONT) / 2; rect(p, FRONT, m, from + 6, m + 1, from + 13, 0xFFC9CCD2); }
            default -> { }
        }
    }

    // Keep the whole drawing on the chest. The old single disc made a sunset,
    // a piece of fruit and the tourist tank indistinguishable from the sidewalk.
    private void print(Part p,int a,int b,int g,String... rows) {
        int x=(faceW(p,FRONT)-rows[0].length())/2;
        for(int j=0;j<rows.length;j++) for(int i=0;i<rows[j].length();i++) {
            char ink=rows[j].charAt(i);
            if(ink!='.') set(p,FRONT,x+i,j+4,ink=='a' ? a : ink=='b' ? b : g);
        }
    }

    /** The bit on the chest. Short words get spelled out, the rest is a picture you can make out across the street. */
    private void badge(Part p, Apparel.Style s, int cloth) {
        int a = 0xFF000000 | s.trim(), b = 0xFF000000 | s.accent(), w = faceW(p, FRONT), cx = w / 2;
        String word = switch (s.graphic()) { case CITY -> "CITY"; case FLYY -> "FLYY"; case XYZ -> "XYZ"; case SWAGGYS -> "SWAG"; default -> ""; };
        if (!word.isEmpty()) { letters(p, FRONT, word, 7, a); rect(p, FRONT, 2, 13, w - 2, 14, b); return; }
        switch (s.graphic()) {
            case ORANGE -> print(p,a,b,0xFF9EC873,
                    ".......gggg..","....gg.ggg...",".....aga.....","...aaabbbaa..","..aabbbbbaba.",
                    "..ababbababb.",".abbbabbbbbba",".abbbbbbbbbba","..abbbbbbbba.","...aabbbbba..",".....aaaaa...");
            case BEACH, SOUVENIR -> print(p,a,b,shade(cloth,.58f),
                    "...gg.ggg....",".gggggg..bb..","...gggg.bbbb.",".gg.g.ggbbbb.","....g...bbbb.",
                    "...g...aabbaa","...g.........","aagggaaa..aaa","..gg....aa...","aggggaaa..aa.");
            case SUN -> print(p,a,b,b,
                    "......a......","..a...a...a..","...a.....a...",".....aaa.....","....aabaa....",
                    "aa..aaaaa..aa","....aaaaa....",".....aaa.....","...a.....a...","..a...a...a..","......a......");
            case WRESTLING -> print(p,a,b,0xFFF4E1BD,
                    "..aa.....aa..","..bbaaaaabb..","..abbbbbba...","..abbaabbba..","..ggbaabbgg..",
                    "...ggbbggg...","...abaabb....","..ggbaabbgg..",".gbbaaaaabbg.","gbbbgggggbbbg","aaggg...gggaa");
            case TIGER -> print(p,a,b,0xFFF6E7CD,
                    "aaa.......aaa","abbaaabaaabba",".abbabababba.",".babbaaabbab.",".abbbaabbbaa.",
                    "..aggbaagga..","..baababaab..","...bggaggb...","...ggaaagg...","....agaga....",".....aaa.....");
            case RADIO -> print(p,a,b,0xFF392D38,
                    "..........a..","........aa...","......aa.....",".ggggggggggg.","gaaaaaaaaaaag",
                    "gabbbagggggag","gabbbabaaabag","gabbbagggggag","gaaaaaaaaaaag",".ggggggggggg.");
            case CRYSTAL -> print(p,a,b,shade(a,.8f),
                    ".....b.......","..aaaabaaaa..",".abggbgbggba.","baggbgggbggab",".aabbbaabbba.",
                    "..a.b...b.a..","...a.b.b.a...","....a.b.a....",".....aba.....","......b......");
            case CLOKKED -> {
                rect(p,FRONT,w-6,6,w-2,8,a);
                rect(p,FRONT,w-5,6,w-3,7,b);
            }
            case HAZARD -> { for (int j = 7; j < 11; j++) for (int i = 2; i < w - 2; i++) set(p, FRONT, i, j, (i + j) / 2 % 2 == 0 ? 0xFF17181B : 0xFFF5D13B); }
            default -> { }
        }
    }

    /** Socks, a watch, whatever's on the wrists, ears and round the body. A sleeve or a boot hides them, same as yours. */
    private void trinkets(Appearance look) {
        var f = look.apparel;
        if (f == Apparel.Fit.EMPTY) return;
        var socks = f.at(Apparel.Position.SOCKS);
        if (socks != null) {
            int kind = Outfit.legs(look).kind(), leg = (look.bare & Appearance.BARE_LEGS) != 0 || kind == Outfit.L_MINI ? 5 : kind == Outfit.L_SHORTS ? 13 : 24;
            int low = 24 - ((look.bare & Appearance.BARE_FEET) != 0 ? 0 : Outfit.shoes(look).rows());
            for (Part p : new Part[]{Part.R_LEG, Part.L_LEG}) if (low > Math.max(leg, 17)) { sides(p, Math.max(leg, 17), low, 0xFF000000 | socks.rgb(), .06f); sides(p, Math.max(leg, 17), Math.max(leg, 17) + 1, shade(0xFF000000 | socks.rgb(), .86f), 0); }
        }
        boolean sleeves = (look.bare & Appearance.BARE_TOP) == 0 && Outfit.top(look).sleeve() == Outfit.SLEEVE_LONG || look.outer == Appearance.OUTER_JACKET;
        var wrist = f.at(Apparel.Position.WRIST); var watch = f.at(Apparel.Position.WATCH);
        if (wrist != null && !sleeves) for (int s = RIGHT; s <= BACK; s++) for (int i = 0; i < faceW(Part.R_ARM, s); i++) set(Part.R_ARM, s, i, 18, 0xFF000000 | ((i & 1) == 0 ? wrist.rgb() : wrist.trim()));
        if (watch != null && !sleeves) {
            int strap = 0xFF000000 | watch.rgb(), m = faceW(Part.L_ARM, LEFT) / 2;
            sides(Part.L_ARM, 18, 19, strap, 0);
            rect(Part.L_ARM, LEFT, m - 1, 17, m + 1, 20, strap); rect(Part.L_ARM, LEFT, m - 1, 18, m + 1, 19, watch.cut() == Apparel.Cut.DIGITAL ? 0xFFB7C4A8 : 0xFFF4F1E6);
        }
        var ears = f.at(Apparel.Position.EARS);
        if (ears != null && look.mask != Appearance.MASK_BALACLAVA) for (int s : new int[]{RIGHT, LEFT}) { int m = faceW(Part.HEAD, s) / 2; set(Part.HEAD, s, m, 11, 0xFFFFFFFF); set(Part.HEAD, s, m, 12, 0xFF000000 | ears.rgb()); }
        var torso = f.at(Apparel.Position.TORSO);
        if (torso != null) {
            int w = faceW(Part.TORSO, FRONT), cx = w / 2, gold = 0xFF000000 | torso.rgb();
            for (int side : new int[]{FRONT, BACK}) for (int j = 0; j < 20; j++) { int off = Math.round((w / 2f - 1) * Math.abs(j - 10) / 10f); set(Part.TORSO, side, cx + off, j, gold); set(Part.TORSO, side, cx - 1 - off, j, (j & 1) == 0 ? gold : shade(gold, .7f)); }
        }
    }

    /** Denim, biker leather, a proper blazer. None of them are pinstriped. */
    private void jacket(Apparel.Style s) {
        Part p = Part.JACKET;
        int c = 0xFF000000 | s.rgb(), dark = shade(c, .72f), light = mix(c, 0xFFF0EBDD, .22f), metal = 0xFFC9CCD2, w = faceW(p, FRONT), h = faceH(p, FRONT), cx = w / 2, th = faceH(p, TOP);
        boolean blazer = s.cut() == Apparel.Cut.BLAZER, biker = s.cut() == Apparel.Cut.BIKER;
        int end = blazer ? h : h - 2;
        for (int f = RIGHT; f <= BACK; f++) for (int j = 0; j < end; j++) for (int i = 0; i < faceW(p, f); i++) set(p, f, i, j, grain(c, p, f, i, j, .05f));
        cap(p, TOP, c, .04f);
        rect(p, TOP, cx - 2, th / 2 - 1, cx + 2, th, 0);
        weave(p, 0, end, s, 0);
        for (int j = 0; j < end; j++) {
            int half = blazer ? (j < 13 ? Math.max(0, 4 - j / 3) : j > 18 ? (j - 18) / 2 : 0) : Math.max(1, 3 - j / 3);
            if (half > 0) { rect(p, FRONT, cx - half, j, cx + half, j + 1, 0); set(p, FRONT, cx - half - 1, j, biker ? metal : dark); set(p, FRONT, cx + half, j, biker ? metal : dark); }
        }
        if (blazer) { set(p, FRONT, cx, 14, 0xFF15161A); rect(p, FRONT, 1, 17, 5, 18, dark); rect(p, FRONT, w - 5, 17, w - 1, 18, dark); }
        else {
            for (int f = RIGHT; f <= BACK; f++) rect(p, f, 0, end - 2, faceW(p, f), end - 1, dark);
            rect(p, FRONT, 1, 7, 4, 8, biker ? metal : light); rect(p, FRONT, w - 4, 7, w - 1, 8, biker ? metal : light);
            rect(p, BACK, 1, 5, w - 1, 6, biker ? dark : light);
        }
        for (Part sl : new Part[]{Part.R_SLEEVE, Part.L_SLEEVE}) {
            Part under = sl == Part.R_SLEEVE ? Part.R_ARM : Part.L_ARM;
            sides(under, 0, 19, c, .018f); cap(under, TOP, c, .018f);
            clear(sl);
            for (int f = RIGHT; f <= BACK; f++) for (int j = 0; j < 19; j++) for (int i = 0; i < faceW(sl, f); i++) set(sl, f, i, j, grain(c, sl, f, i, j, .05f));
            weave(sl, 0, 19, s, 0);
            cap(sl, TOP, c, .04f); sides(sl, 17, 19, dark, .02f);
        }
    }

    /** A stain: dark round the edge, like they dry. */
    private void blot(Part p,int f,int x,int y,int r,int color) {
        for(int j=-r;j<=r;j++) for(int i=-r;i<=r;i++) {
            int d=i*i+j*j;
            if(d<=r*r-((i*3+j*5)&1) && x+i>=0 && x+i<faceW(p,f)) set(p,f,x+i,y+j,d>=(r-1)*(r-1)?shade(color,.9f):mix(color,get(p,f,x+i,y+j),.4f));
        }
    }

    private void plaid(Part p,int rows,int color) {
        for(int f=RIGHT;f<=BACK;f++) for(int x=0;x<faceW(p,f);x++) for(int y=2;y<rows;y++) {
            if(x%6==1 || y%6==1) set(p,f,x,y,shade(color,.52f));
            if(x%6==4 || y%6==4) set(p,f,x,y,mix(color,0xFFFDF6DC,.48f));
        }
    }

    private void arm(Appearance look, Part p, boolean right) {
        Outfit.Top t = Outfit.top(look);
        int skin = 0xFF000000 | look.skinRgb(), top = 0xFF000000 | look.topRgb(), under = companion(top, 1.55f);
        all(p, skin, 0.025f);
        // the sleeve: over an undershirt the undershirt's; else the garment's
        int sleeveCol = t.layer() == Outfit.LAYER_UNDERSHIRT || t.layer() == Outfit.LAYER_OPEN_FRONT ? under : t.layer() == Outfit.LAYER_OVER_TUNIC ? companion(top, 0.7f) : top;
        int sleeve = t.sleeve();
        if (t.layer() == Outfit.LAYER_OVER_TUNIC) sleeve = Outfit.SLEEVE_LONG;
        boolean bare = t.neck() == Outfit.NECK_ONE_SHOULDER && !right;
        int end = bare ? 0 : switch (sleeve) { case Outfit.SLEEVE_SHORT -> 8; case Outfit.SLEEVE_ELBOW -> 13; case Outfit.SLEEVE_LONG -> 20; default -> 0; };
        if (end > 0) { cap(p, TOP, sleeveCol, 0.05f); sides(p, 0, end, sleeveCol, 0.05f); sides(p, end - 1, end, shade(sleeveCol, 0.82f), 0.03f); }
        else if (!bare) { cap(p, TOP, top, 0.05f); sides(p, 0, 2, top, 0.05f); }
        if (t.layer() == Outfit.LAYER_OVER_TUNIC) { cap(p, TOP, top, 0.05f); sides(p, 0, 8, top, 0.05f); sides(p, 7, 8, shade(top, 0.8f), 0.03f); }
        if (t.detail() == Outfit.T_HOOD || t.detail() == Outfit.T_LEATHER) {
            sides(p, 17, 20, shade(top, 0.72f), 0.025f);
            sides(p, 10, 11, shade(top, 0.82f), 0.025f);
        }
        if (t.detail() == Outfit.T_POLO) sides(p, 6, 7, companion(top, 1.2f), 0.02f);
        if (t.detail() == Outfit.T_ROLLED && end > 0) { sides(p, end - 3, end, companion(sleeveCol, 1.25f), 0.03f); sides(p, end - 1, end, shade(sleeveCol, 0.85f), 0.03f); }
        if (t.detail() == Outfit.T_BUTTONS && end >= 20) sides(p, 17, 20, shade(sleeveCol, 0.88f), 0.03f);   // cuffs
        if (t.detail() == Outfit.T_POLICE) {
            // the shoulder patch (gold-edged, on the outer face) and the epaulette along the top
            int f = right ? RIGHT : LEFT, gold = 0xFFE2C25A;
            rect(p, f, 1, 2, faceW(p, f) - 1, 6, 0xFF2E3C6A);
            rect(p, f, 1, 2, faceW(p, f) - 1, 3, gold); rect(p, f, 1, 5, faceW(p, f) - 1, 6, gold);
            cap(p, TOP, shade(sleeveCol, 0.7f), 0.03f);
        }
        if (t.detail() == Outfit.T_TACTICAL) {
            // the department patch high on the outer face, the elbow pads, the cuffs closed
            int f = right ? RIGHT : LEFT, fw = faceW(p, f);
            rect(p, f, 1, 2, fw - 1, 6, 0xFF2E3138); rect(p, f, 1, 2, fw - 1, 3, 0xFF9AA0AA); rect(p, f, 2, 4, fw - 2, 5, 0xFFC8CCD4);
            sides(p, 11, 14, shade(sleeveCol, 0.62f), 0.03f); sides(p, 11, 12, shade(sleeveCol, 0.8f), 0.02f);
            sides(p, 19, 20, shade(sleeveCol, 0.7f), 0.02f);
        }
        switch(look.top) {
            case 23 -> rect(p,right?RIGHT:LEFT,3,0,4,end,0xFFF6F0DB);
            case 24,25 -> sides(p,end-2,end,look.top==24?0xFF232337:0xFFF6F0DB,0);
            case 26 -> { sides(p,8,10,0xFFF6F0DB,0); sides(p,11,12,0xFFF6F0DB,0); }
            case 27 -> { for(int j=6;j<end;j+=4) sides(p,j,j+1,0xFF999BA5,0); }
            case 28 -> sides(p,8,end,0xFFF6F0DB,.04f);
            case 30 -> plaid(p,end,top);
        }
        var cut = look.apparel.at(Apparel.Position.BASE);
        if (cut != null && end > 0) weave(p, 0, end, cut, skin);
        if (cut != null && (cut.cut() == Apparel.Cut.STRAPLESS || cut.cut() == Apparel.Cut.BUSTIER)) { cap(p, TOP, skin, .025f); sides(p, 0, 2, skin, .025f); }
        // the hand: the last pixels, knuckles and a thumb toward the front
        cap(p, BOTTOM, shade(skin, 0.88f), 0.02f);
        darken(p, FRONT, 0, 22, 99, 23, 0.86f);
        darken(p, right ? LEFT : RIGHT, 0, 20, 99, 24, 0.94f);
        // a loose sleeve stands off the arm
        if (t.loose() > 0 && end > 0) {
            Part o = right ? Part.R_SLEEVE : Part.L_SLEEVE;
            for (int f = RIGHT; f <= BACK; f++) { int[] r = face(o, f); for (int j = 0; j < Math.min(end, r[3]); j++) for (int i = 0; i < r[2]; i++) set(o, f, i, j, get(p, f, i, j)); }
            cap(o, TOP, sleeveCol, 0.04f);
        }
    }

    private void leg(Appearance look, Part p, boolean right) {
        Outfit.Legs l = Outfit.legs(look);
        Outfit.Shoes sh = Outfit.shoes(look);
        int skin = 0xFF000000 | look.skinRgb(), shoe = 0xFF000000 | look.shoesRgb();
        int cloth = look.bottom == 20 ? suiting(look.bottomColor) : 0xFF000000 | look.bottomRgb();
        int legsW = faceW(p, FRONT), cxw = legsW / 2;
        // under a skirt or robe the legs wear plain dark hose (or trousers under a split front or overskirt)
        int clothEnd = switch (l.kind()) {
            case Outfit.L_TROUSERS, Outfit.L_DIVIDED, Outfit.L_LEGGINGS -> 24;
            case Outfit.L_SHORTS -> 13;
            case Outfit.L_CROPPED -> 19;
            case Outfit.L_MINI -> 5;
            case Outfit.L_BREECHES -> 14;
            default -> 0;
        };
        int base = l.kind() == Outfit.L_OVERSKIRT || l.detail() == Outfit.D_SPLIT_FRONT ? companion(cloth, 0.55f) : clothEnd == 0 ? shade(cloth, 0.45f) : skin;
        all(p, clothEnd == 0 ? base : skin, 0.03f);
        if (clothEnd == 0) clothEnd = 24;
        int c = clothEnd == 24 && (l.kind() == Outfit.L_OVERSKIRT || l.kind() == Outfit.L_LONG_SKIRT || l.kind() == Outfit.L_PLEATED || l.kind() == Outfit.L_ROBE) ? base : cloth;
        cap(p, TOP, c, 0.05f);
        sides(p, 0, clothEnd, c, 0.05f);
        if (look.bottom == 0) {
            int seam = mix(cloth, 0xFFC19B72, 0.35f);
            int side = right ? RIGHT : LEFT;
            rect(p, side, 1, 0, 2, clothEnd, shade(cloth, 0.74f));
            rect(p, BACK, 1, 2, legsW - 1, 3, seam);
            rect(p, BACK, 2, 6, legsW - 2, 7, seam);
            for (int i = 0; i < 3; i++) set(p, FRONT, right ? i : legsW - i - 1, 3 - i, seam);
            darken(p, FRONT, 1, 9, legsW - 1, 12, 1.11f);
        }
        switch (l.detail()) {
            case Outfit.D_CUFF_ROLL -> { sides(p, clothEnd - 3, clothEnd, companion(cloth, 1.2f), 0.03f); sides(p, clothEnd - 1, clothEnd, shade(cloth, 0.8f), 0.02f); }
            case Outfit.D_SPLIT_HEM -> { int f = right ? RIGHT : LEFT; rect(p, f, cxw - 1, clothEnd - 4, cxw + 1, clothEnd, skin); sides(p, clothEnd - 1, clothEnd, shade(cloth, 0.8f), 0.02f); }
            case Outfit.D_SEAMS -> { int f = right ? RIGHT : LEFT; rect(p, f, cxw - 1, 0, cxw, 24, shade(cloth, 0.8f)); darken(p, FRONT, 0, 11, 99, 13, 0.9f); }
            case Outfit.D_WRAPS -> { for (int j = 10; j < 22; j++) for (int f = RIGHT; f <= BACK; f++) for (int i = 0; i < faceW(p, f); i++) if (((i + j + f * 2) % 4) < 2) set(p, f, i, j, companion(cloth, 1.3f)); }
            case Outfit.D_STRAPS -> { for (int j = 13; j < 22; j += 3) sides(p, j, j + 1, 0xFF4A3420, 0.04f); }
            case Outfit.D_PANELS -> { rect(p, FRONT, 1, 12, legsW - 1, 22, companion(cloth, 0.7f)); rect(p, FRONT, 1, 12, legsW - 1, 13, companion(cloth, 1.25f)); rect(p, FRONT, cxw - 1, 13, cxw, 22, companion(cloth, 1.15f)); }
            case Outfit.D_PINSTRIPE -> {
                // a fine pale stripe every third column, the pressed crease down the front and a turned hem
                int stripe = mix(cloth, 0xFFC9C9C1, 0.21f);
                for (int f = RIGHT; f <= BACK; f++) { int fw = faceW(p, f); for (int i = 1; i < fw; i += 3) for (int j = 0; j < clothEnd; j++) set(p, f, i, j, mix(get(p, f, i, j), stripe, 0.75f)); }
                rect(p, FRONT, cxw, 0, cxw + 1, clothEnd, mix(cloth, 0xFFFFFFFF, 0.08f));
                sides(p, clothEnd - 1, clothEnd, shade(cloth, 0.78f), 0.02f);
            }
            case Outfit.D_CARGO -> {
                // a bellows pocket on the outer thigh, a knee pad, the trouser bloused into the boot
                int f = right ? RIGHT : LEFT, fw = faceW(p, f);
                rect(p, f, 1, 7, fw - 1, 13, shade(cloth, 0.86f)); rect(p, f, 1, 7, fw - 1, 8, shade(cloth, 0.68f)); set(p, f, fw / 2, 8, 0xFF5A5E66);
                rect(p, FRONT, 1, 11, legsW - 1, 15, 0xFF1C1D21); rect(p, FRONT, 2, 12, legsW - 2, 14, 0xFF2C2E34); rect(p, FRONT, 1, 11, legsW - 1, 12, 0xFF3A3D45);
                sides(p, 15, 16, 0xFF15161A, 0.02f);
            }
            case Outfit.D_REINFORCED -> { rect(p, FRONT, 1, 9, legsW - 1, 15, companion(cloth, 0.72f)); rect(p, FRONT, 2, 10, legsW - 2, 14, companion(cloth, 0.82f)); darken(p, FRONT, 0, 2, 99, 3, 0.85f); }
            default -> { }
        }
        if (l.kind() == Outfit.L_TROUSERS && l.detail() == Outfit.D_NONE) darken(p, FRONT, 0, 11, 99, 12, 0.92f);   // the knee's crease
        if (l.kind() == Outfit.L_BREECHES) { sides(p, 12, 14, shade(cloth, 0.75f), 0.03f); }
        if (l.kind() == Outfit.L_SHORTS) sides(p, 12, 13, shade(cloth, 0.8f), 0.02f);
        if (l.kind() == Outfit.L_DIVIDED) darken(p, right ? LEFT : RIGHT, 0, 0, 99, 24, 0.85f);
        int outside=right?RIGHT:LEFT;
        switch(look.bottom) {
            case 22 -> rect(p,outside,3,0,5,24,0xFFF7EEDD);
            case 23,25,26,27 -> {
                int stitch=look.bottom==26?0xFF555660:0xFFC49562;
                rect(p,outside,3,0,4,24,stitch);
                rect(p,BACK,1,2,legsW-1,7,shade(cloth,.78f));
                rect(p,BACK,1,3,legsW-1,4,stitch);
                if(look.bottom==23) for(int y=12;y<23;y++)
                    rect(p,outside,4,y,5+(y-12)/4,y+1,shade(cloth,1.32f));
                if(look.bottom==25) sides(p,17,19,shade(cloth,.72f),.05f);
                if(look.bottom==27) for(int j=right?6:10;j<16;j+=4) {
                    rect(p,FRONT,1,j,legsW-2,j+2,mix(cloth,0xFFF5E5D2,.65f));
                    rect(p,FRONT,2,j,legsW-1,j+1,shade(cloth,.56f));
                }
            }
            case 24 -> {
                rect(p,outside,0,5,7,11,shade(cloth,.75f));
                rect(p,outside,0,5,7,7,shade(cloth,1.22f));
                set(p,outside,3,6,0xFF53422A);
            }
            case 28 -> sides(p,16,19,shade(cloth,.75f),.02f);
            case 29 -> {
                rect(p,outside,3,0,4,11,mix(cloth,0xFFF2EFE6,.6f));
                blot(p,FRONT,right?2:5,6,2,mix(cloth,0xFF6B5638,.5f));
            }
        }
        var cut = look.apparel.at(Apparel.Position.LEGS);
        if (cut != null) {
            weave(p, 0, clothEnd, cut, skin);
            switch (cut.cut()) {
                case CARGO_SHORTS, CARGOS, HIGH_CARGOS -> { int f = right ? RIGHT : LEFT, fw = faceW(p, f); rect(p, f, 1, 7, fw - 1, 12, shade(cloth, .84f)); rect(p, f, 1, 7, fw - 1, 8, shade(cloth, .66f)); }
                case FLARES -> sides(p, 21, 24, shade(cloth, 1.1f), .03f);
                default -> { }
            }
        }
        // loose legs stand off the body
        if (l.loose() > 0 && clothEnd > 0 && Outfit.skirtLength(look) == 0) {
            Part o = right ? Part.R_PANTS : Part.L_PANTS;
            // down to where the shoe begins: over low shoes, tucked into tall boots (never hiding them)
            int rows = Math.min(l.kind() == Outfit.L_DIVIDED ? 22 : clothEnd, 24 - (sh.sandal() ? 1 : sh.rows()));
            for (int f = RIGHT; f <= BACK; f++) { int[] r = face(o, f); for (int j = 0; j < Math.min(rows, r[3]); j++) for (int i = 0; i < r[2]; i++) set(o, f, i, j, get(p, f, i, j)); }
            cap(o, TOP, cloth, 0.04f);
        }
        // the shoes
        int rows = sh.rows();
        int top = 24 - rows;
        if (sh.sandal()) {
            // a sole, the foot bare, straps of the style
            sides(p, 23, 24, shade(shoe, 0.6f), 0.03f);
            cap(p, BOTTOM, shade(shoe, 0.5f), 0.04f);
            switch (sh.style()) {
                case Outfit.S_SANDAL_STRAP -> rect(p, FRONT, 0, 21, legsW, 22, shoe);
                case Outfit.S_SANDAL_CROSS -> { for (int i = 0; i < legsW; i++) { set(p, FRONT, i, 20 + (i * 3 / legsW), shoe); set(p, FRONT, legsW - 1 - i, 20 + (i * 3 / legsW), shoe); } }
                case Outfit.S_SANDAL_ANKLE -> { rect(p, FRONT, 0, 21, legsW, 22, shoe); sides(p, 19, 20, shoe, 0.03f); }
                case Outfit.S_SANDAL_WRAP -> { for (int j = top; j < 23; j += 2) for (int f = RIGHT; f <= BACK; f++) for (int i = 0; i < faceW(p, f); i++) if ((i + j) % 3 == 0) set(p, f, i, j, shoe); }
                case Outfit.S_SANDAL_LACED -> { for (int j = top; j < 23; j += 2) sides(p, j, j + 1, shoe, 0.03f); for (int j = top; j < 23; j += 4) for (int i = 0; i < legsW; i += 2) set(p, FRONT, i, j + 1, shoe); }
                default -> { }
            }
        } else {
            sides(p, top, 24, shoe, 0.05f);
            switch (sh.style()) {
                case Outfit.S_LACES -> { for (int j = top + 1; j < 22; j += 2) { set(p, FRONT, cxw - 1, j, companion(shoe, 1.4f)); set(p, FRONT, cxw, j + 1, companion(shoe, 1.4f)); } rect(p, FRONT, cxw - 1, top, cxw + 1, 22, shade(shoe, 0.78f)); for (int j = top + 1; j < 22; j += 2) { set(p, FRONT, cxw - 1, j, companion(shoe, 1.4f)); set(p, FRONT, cxw, j + 1, companion(shoe, 1.4f)); } }
                case Outfit.S_CUFF -> sides(p, top, top + 3, companion(shoe, 1.3f), 0.04f);
                case Outfit.S_FITTED -> { int f = right ? LEFT : RIGHT; rect(p, f, 0, top, faceW(p, f), 22, shade(shoe, 0.82f)); sides(p, top, top + 1, shade(shoe, 0.7f), 0.02f); rect(p, BACK, 1, 21, legsW - 1, 24, shade(shoe, 0.6f)); }
                case Outfit.S_SOFT -> { for (int j = top + 1; j < 22; j += 3) sides(p, j, j + 1, shade(shoe, 0.85f), 0.03f); }
                case Outfit.S_STRAPS -> { for (int j = top + 2; j < 22; j += 3) { sides(p, j, j + 1, shade(shoe, 0.6f), 0.02f); set(p, right ? RIGHT : LEFT, 1, j, 0xFFC8A040); } }
                case Outfit.S_PANELS -> { rect(p, FRONT, 1, top + 1, legsW - 1, 21, companion(shoe, 1.2f)); rect(p, FRONT, 2, top + 2, legsW - 2, 20, shoe); }
                case Outfit.S_PULL_ON -> { rect(p, BACK, cxw - 1, top, cxw + 1, top + 2, companion(shoe, 1.35f)); rect(p, FRONT, cxw - 1, top, cxw + 1, top + 2, companion(shoe, 1.35f)); }
                case Outfit.S_POINTED -> rect(p, FRONT, cxw - 2, 21, cxw + 2, 23, shade(shoe, 1.15f));
                case Outfit.S_ROUNDED -> rect(p, FRONT, 0, 20, legsW, 23, companion(shoe, 0.75f));
                case Outfit.S_SLIP_ON -> sides(p, top, top + 1, companion(shoe, 1.35f), 0.02f);
                case Outfit.S_BUCKLE -> { rect(p, FRONT, cxw - 1, top, cxw + 1, top + 2, 0xFFC8B060); set(p, FRONT, cxw - 1, top, 0xFF8A7030); }
                default -> { }
            }
            sides(p, top, top + 1, shade(shoe, 0.8f), 0.03f);
            sides(p, 23, 24, shade(shoe, 0.5f), 0.04f);
            if (look.shoes == 8) {
                sides(p, 23, 24, 0xFFD9D6CE, 0.02f);
                rect(p, BACK, 1, 20, legsW - 1, 22, shade(shoe, 0.68f));
                rect(p, FRONT, 1, 22, legsW - 1, 23, 0xFFE8E4D7);
            }
            switch(look.shoes) {
                case 20 -> sides(p,top,top+3,0xFFF1DFC1,.1f);
                case 21 -> { sides(p,top,top+2,0xFFBA323E,.02f); rect(p,outside,1,20,7,22,0xFF333C61); }
                case 22 -> {
                    for(int f=RIGHT;f<=BACK;f++) for(int i=0;i<faceW(p,f);i++)
                        for(int j=top;j<23;j++) if((i+j)%2==0) set(p,f,i,j,0xFFF7F3DB);
                }
                case 23 -> { sides(p,22,24,0xFFDBB681,.02f); rect(p,outside,1,20,6,22,0xFF222430); }
                case 24 -> { sides(p,23,24,0xFFF4EBDD,.01f); rect(p,FRONT,0,22,legsW,23,0xFFF4EBDD); }
                case 25 -> { sides(p,22,23,0xFF5F86B8,.04f); rect(p,outside,1,20,6,22,0xFFD98BA6); rect(p,BACK,1,20,legsW-1,22,0xFFD98BA6); rect(p,FRONT,1,21,3,23,shade(shoe,.66f)); sides(p,23,24,0xFFB9B09C,.05f); }
            }
            cap(p, BOTTOM, shade(shoe, 0.45f), 0.04f);
        }
    }

    // ------------------------------------------------------------------ armor: the outer layer
    private void armor(Armor a) {
        // the outfits' pieces are cloth and leather of their own cut, painted by
        // their look; the rest is armour as before
        if (a.body() != null && a.body().wear != null) garmentTop(a.body());
        if (a.cape() != null && a.cape().wear != null && "overcoat".equals(Garments.shape(a.cape()))) overcoat(a.cape(), a.body());
        if (a.legs() != null && a.legs().wear != null) garmentLegs(a.legs(), a.body());
        if (a.feet() != null && a.feet().wear != null) garmentFeet(a.feet());
        if (a.hands() != null && a.hands().wear != null) garmentHands(a.hands());
        if (a.head() != null && a.head().wear != null) garmentHead(a.head());
        a = new Armor(a.head() != null && a.head().wear != null ? null : a.head(), a.body() != null && a.body().wear != null ? null : a.body(),
                a.legs() != null && a.legs().wear != null ? null : a.legs(), a.feet() != null && a.feet().wear != null ? null : a.feet(), a.hands() != null && a.hands().wear != null ? null : a.hands());
        if (a.body() != null) {
            int c = 0xFF000000 | a.body().color;
            plate(Part.JACKET, 0, 24, c, a.body().tier);
            // the sleeve runs on past the elbow as a vambrace to
            // the wrist, so no band of the shirt's sleeve shows between it and a glove; the couter at the elbow darker
            for (Part sl : new Part[]{Part.R_SLEEVE, Part.L_SLEEVE}) {
                plate(sl, 0, 17, c, a.body().tier);
                sides(sl, 10, 11, shade(c, 0.72f), 0.02f);
                sides(sl, 16, 17, shade(c, 0.8f), 0.02f);
            }
            cap(Part.JACKET, TOP, shade(c, 1.08f), 0.04f);
            cap(Part.R_SLEEVE, TOP, shade(c, 1.1f), 0.04f);
            cap(Part.L_SLEEVE, TOP, shade(c, 1.1f), 0.04f);
            int w = faceW(Part.JACKET, FRONT), cx = w / 2;
            rect(Part.JACKET, FRONT, cx - 2, 0, cx + 2, 2, 0);              // the neck stays open
            int th = faceH(Part.JACKET, TOP);
            rect(Part.JACKET, TOP, cx - 2, th / 2 - 1, cx + 2, th, 0);
            if (metal(a.body()) && !ArmourDesign.of(a.body().tier).pattern().equals("rings")) darken(Part.JACKET, FRONT, cx - 1, 2, cx + 1, 20, 1.18f);   // a ridge down the breastplate
            darken(Part.JACKET, FRONT, 0, 22, w, 24, 0.75f);
        }
        if (a.legs() != null) {
            int c = 0xFF000000 | a.legs().color;
            for (Part p : new Part[]{Part.R_PANTS, Part.L_PANTS}) { plate(p, 0, 18, c, a.legs().tier); cap(p, TOP, c, 0.04f); darken(p, FRONT, 0, 10, 99, 14, 1.2f); darken(p, FRONT, 0, 14, 99, 15, 0.7f); }
            if (a.body() == null) plate(Part.JACKET, 19, 24, c, a.legs().tier);   // tassets over the hips
        }
        if (a.feet() != null) {
            int c = 0xFF000000 | a.feet().color;
            for (Part p : new Part[]{Part.R_PANTS, Part.L_PANTS}) { sides(p, 16, 24, c, 0.05f); sides(p, 16, 17, shade(c, 0.75f), 0.02f); sides(p, 23, 24, shade(c, 0.5f), 0.02f); cap(p, BOTTOM, shade(c, 0.45f), 0.03f); }
        }
        if (a.hands() != null) {
            int c = 0xFF000000 | a.hands().color;
            for (Part p : new Part[]{Part.R_SLEEVE, Part.L_SLEEVE}) { sides(p, 17, 24, c, 0.05f); sides(p, 17, 18, shade(c, 0.75f), 0.02f); cap(p, BOTTOM, shade(c, 0.85f), 0.03f); }
        }
        if (a.head() != null) {
            int c = 0xFF000000 | a.head().color;
            boolean metal = metal(a.head());
            int rows = metal ? 16 : 7;                                         // a full helm, or a cap
            cap(Part.HAT, TOP, shade(c, 1.08f), 0.05f);
            sides(Part.HAT, 0, rows, c, 0.05f);
            if (metal) {
                plate(Part.HAT, 0, rows, c, a.head().tier);
                for (int f = RIGHT; f <= BACK; f++) for (int i = 1; i < faceW(Part.HAT, f); i += 4) set(Part.HAT, f, i, 2, shade(c, 1.35f));   // rivets
                sides(Part.HAT, 4, 5, shade(c, 0.72f), 0.02f);
                rect(Part.HAT, FRONT, 2, 4, 14, 5, shade(c, 0.72f));
                helmFace(a.head().tier, c);                                     // its tier's own face
            } else {
                sides(Part.HAT, rows - 1, rows, shade(c, 0.75f), 0.02f);
            }
        }
    }

    // ------------------------------------------------------------------ garments (0.4.5): cloth and leather by their look
    /** A cloth texel: the colour, a weave's grain, and (by the look) a check, a plain leather sheen or dust. */
    private int cloth(ItemDef d, int c, Part p, int f, int i, int j) {
        int out = grain(c, p, f, i, j, Garments.flag(d, "leather") ? 0.04f : 0.07f);
        int check = Garments.color(d, "check", -1);
        if (check >= 0) {
            boolean a = (i / 4 & 1) == 0, b = (j / 4 & 1) == 0;
            int ck = 0xFF000000 | check;
            out = a && b ? grain(c, p, f, i, j, 0.06f) : a != b ? mix(grain(c, p, f, i, j, 0.06f), ck, 0.62f) : grain(ck, p, f, i, j, 0.08f);
            if (i % 4 == 1 || j % 4 == 1) out = shade(out, 0.9f);
        }
        int dust = Garments.color(d, "dust", -1);
        if (dust >= 0) {
            long h = (seed * 31 + p.ordinal() * 977L + f * 131L + i * 17L + j * 1301L) * 0x9E3779B97F4A7C15L; h ^= h >>> 31;
            float k = (h & 255) / 255f, low = Math.max(0, (j - 8) / 16f);
            if (k < 0.12f + low * 0.25f) out = mix(out, 0xFF000000 | dust, 0.35f + 0.25f * k);
        }
        return out;
    }

    private void fillCloth(ItemDef d, Part p, int j0, int j1, int c) {
        for (int f = RIGHT; f <= BACK; f++) { int w = faceW(p, f), h = faceH(p, f); for (int j = Math.max(0, j0); j < Math.min(h, j1); j++) for (int i = 0; i < w; i++) set(p, f, i, j, cloth(d, c, p, f, i, j)); }
    }

    /** A top: the body and sleeves in its cloth, its collar, opening, pockets, belt or sash, cuffs and hem. */
    private void garmentTop(ItemDef d) {
        int c = 0xFF000000 | d.color, trim = 0xFF000000 | Garments.color(d, "trim", Skin.shade(d.color, 0.7f) & 0xFFFFFF);
        fillCloth(d, Part.JACKET, 0, 24, c);
        cap(Part.JACKET, TOP, shade(c, 1.05f), 0.05f);
        boolean rolled = Garments.flag(d, "rolled");
        for (Part sl : new Part[]{Part.R_SLEEVE, Part.L_SLEEVE}) {
            fillCloth(d, sl, 0, rolled ? 13 : 24, c);
            cap(sl, TOP, shade(c, 1.06f), 0.05f);
            if (rolled) sides(sl, 11, 13, shade(c, 1.18f), 0.03f);                 // the roll above the elbow
            else sides(sl, 21, 24, trim, 0.03f);                                       // the cuff
        }
        int w = faceW(Part.JACKET, FRONT), cx = w / 2, th = faceH(Part.JACKET, TOP);
        // the neck stays open; the collar round it
        rect(Part.JACKET, FRONT, cx - 2, 0, cx + 2, 2, 0);
        rect(Part.JACKET, TOP, cx - 2, th / 2 - 1, cx + 2, th, 0);
        switch (Garments.str(d, "collar", "")) {
            case "high" -> { sides(Part.JACKET, 0, 2, trim, 0.03f); rect(Part.JACKET, FRONT, cx - 2, 0, cx + 2, 1, 0); }
            case "fold" -> { for (int j = 0; j < 7; j++) { set(Part.JACKET, FRONT, cx - 3 - j / 3, j, shade(c, 1.15f)); set(Part.JACKET, FRONT, cx + 2 + j / 3, j, shade(c, 1.15f)); } rect(Part.JACKET, FRONT, cx - 1, 2, cx + 1, 6, 0); }
            case "slit" -> { rect(Part.JACKET, FRONT, cx - 1, 0, cx + 1, 6, 0); for (int j = 0; j < 7; j++) { set(Part.JACKET, FRONT, cx - 2, j, trim); set(Part.JACKET, FRONT, cx + 1, j, trim); } }
            default -> { }
        }
        // an open front over an undershirt (a work jacket worn open)
        int under = Garments.color(d, "under", -1);
        if (under >= 0) for (int j = 2; j < 24; j++) for (int i = cx - 2; i < cx + 2; i++) set(Part.JACKET, FRONT, i, j, grain(0xFF000000 | under, Part.JACKET, FRONT, i, j, 0.05f));
        // a placket and its buttons, or embroidery down the front
        if (Garments.flag(d, "embroidery")) for (int j = 2; j < 22; j++) { set(Part.JACKET, FRONT, cx - 3, j, (j & 1) == 0 ? trim : shade(trim, 0.8f)); set(Part.JACKET, FRONT, cx + 2, j, (j & 1) == 1 ? trim : shade(trim, 0.8f)); }
        else if (under < 0 && !Garments.str(d, "collar", "").equals("slit")) for (int j = 6; j < 22; j++) set(Part.JACKET, FRONT, cx, j, j % 4 == 0 ? shade(trim, 1.3f) : shade(c, 0.82f));
        // pockets on the chest
        if (Garments.flag(d, "pockets")) for (int s = -1; s <= 1; s += 2) {
            int x0 = s < 0 ? 2 : w - 7, x1 = x0 + 5;
            for (int i = x0; i < x1; i++) { set(Part.JACKET, FRONT, i, 7, trim); set(Part.JACKET, FRONT, i, 12, shade(trim, 0.8f)); }
            for (int j = 7; j < 13; j++) { set(Part.JACKET, FRONT, x0, j, trim); set(Part.JACKET, FRONT, x1 - 1, j, trim); }
            for (int i = x0; i < x1; i++) set(Part.JACKET, FRONT, i, 8, shade(c, 0.85f));   // the flap's shadow
        }
        // leather: panel seams and a sheen down the chest; straps across it
        if (Garments.flag(d, "leather")) {
            for (int f = RIGHT; f <= BACK; f++) for (int j = 0; j < 24; j++) { set(Part.JACKET, f, 0, j, shade(c, 0.7f)); }
            for (int j = 4; j < 20; j++) set(Part.JACKET, FRONT, cx - 4, j, shade(c, 1.35f));
        }
        int straps = Garments.color(d, "straps", -1);
        if (straps >= 0) for (int j = 2; j < 20; j++) { int i = 2 + j * (w - 5) / 20; set(Part.JACKET, FRONT, i, j, 0xFF000000 | straps); set(Part.JACKET, FRONT, i + 1, j, 0xFF000000 | straps); }
        // the waist: a belt, or a sash knotted at the side
        int belt = Garments.color(d, "belt", -1), sash = Garments.color(d, "sash", -1);
        if (belt >= 0) { sides(Part.JACKET, 18, 20, 0xFF000000 | belt, 0.03f); rect(Part.JACKET, FRONT, cx - 1, 18, cx + 1, 20, 0xFFB0A070); }
        if (sash >= 0) { sides(Part.JACKET, 17, 20, 0xFF000000 | sash, 0.05f); rect(Part.JACKET, FRONT, w - 4, 17, w - 1, 23, shade(0xFF000000 | sash, 0.85f)); }
        // the hem's band
        sides(Part.JACKET, 23, 24, shade(trim, 0.9f), 0.02f);
        regaliaTop(d, c, trim);
    }

    /**
     * A top's woven pattern over its body and sleeves (brocade, sunbursts, skulls and
     * hourglasses), its emblem on the breast and the back (a rampant griffin, an eclipsed sun), gold buttons down its
     * front, clasps at its collar, and a dark stitched border round a tabard's square-cut edges.
     */
    private void regaliaTop(ItemDef d, int c, int trim) {
        String pattern = Garments.str(d, "pattern", "");
        int pat = Garments.color(d, "patternColor", -1);
        if (pat >= 0) {
            int thread = 0xFF000000 | pat;
            for (Part p : new Part[]{Part.JACKET, Part.R_SLEEVE, Part.L_SLEEVE}) for (int f = RIGHT; f <= BACK; f++) {
                int w = faceW(p, f), h = faceH(p, f);
                for (int j = p == Part.JACKET ? 2 : 0; j < Math.min(h, p == Part.JACKET ? 23 : 21); j++) for (int i = 0; i < w; i++)
                    if (patternTexel(pattern, i + f * 3, j)) set(p, f, i, j, grain(thread, p, f, i, j, 0.04f));
            }
        }
        int w = faceW(Part.JACKET, FRONT), cx = w / 2;
        int ec = 0xFF000000 | Garments.color(d, "emblemColor", 0xE6BE4A);
        switch (Garments.str(d, "emblem", "")) {
            case "griffin" -> { emblem(GRIFFIN, Part.JACKET, FRONT, cx, 5, ec); emblem(GRIFFIN, Part.JACKET, BACK, faceW(Part.JACKET, BACK) / 2, 5, ec); }
            case "eclipse" -> { eclipse(Part.JACKET, FRONT, cx, 10, ec, c); eclipse(Part.JACKET, BACK, faceW(Part.JACKET, BACK) / 2, 10, ec, c); }
            default -> { }
        }
        int buttons = Garments.color(d, "buttons", -1);
        if (buttons >= 0) for (int j = 4; j < 22; j += 3) { set(Part.JACKET, FRONT, cx, j, 0xFF000000 | buttons); set(Part.JACKET, FRONT, cx - 1, j, shade(c, 0.75f)); }
        int clasps = Garments.color(d, "clasps", -1);
        if (clasps >= 0) for (int j = 1; j < 5; j += 2) { set(Part.JACKET, FRONT, cx - 2, j, 0xFF000000 | clasps); set(Part.JACKET, FRONT, cx + 1, j, 0xFF000000 | clasps); set(Part.JACKET, FRONT, cx - 1, j, shade(0xFF000000 | clasps, 0.8f)); set(Part.JACKET, FRONT, cx, j, shade(0xFF000000 | clasps, 0.8f)); }
        int border = Garments.color(d, "border", -1);
        if (border >= 0) {
            int bc = 0xFF000000 | border;
            for (int f : new int[]{FRONT, BACK}) { int fw = faceW(Part.JACKET, f); for (int j = 2; j < 24; j++) { set(Part.JACKET, f, 0, j, bc); set(Part.JACKET, f, fw - 1, j, bc); if ((j & 1) == 0) { set(Part.JACKET, f, 1, j, bc); set(Part.JACKET, f, fw - 2, j, bc); } } for (int i = 0; i < fw; i++) set(Part.JACKET, f, i, 23, bc); }
        }
    }
    /** Whether a texel is thread in a woven pattern (texel scale: the body's faces are about 16 wide and 24 high). */
    static boolean patternTexel(String pattern, int i, int j) {
        return switch (pattern) {
            case "brocade" -> Math.floorMod(i + j, 6) == 0 || Math.floorMod(i - j, 6) == 0;
            case "sunburst" -> { int u = Math.floorMod(i, 8) - 4, v = Math.floorMod(j + (Math.floorDiv(i, 8) & 1) * 4, 8) - 4; yield u == 0 && Math.abs(v) <= 2 || v == 0 && Math.abs(u) <= 2 || Math.abs(u) == 1 && Math.abs(v) == 1; }
            case "skulls" -> {
                int u = Math.floorMod(i, 6), v = Math.floorMod(j + (Math.floorDiv(i, 6) & 1) * 3, 7);
                // a tiny skull (its eyes dark) and an hourglass, by turns
                boolean skull = (Math.floorDiv(j + (Math.floorDiv(i, 6) & 1) * 3, 7) & 1) == 0;
                yield skull ? (v == 1 && u >= 1 && u <= 3 || v == 2 && (u == 1 || u == 3) || v == 3 && u == 2) : (v == 1 || v == 3) && u >= 1 && u <= 3 || v == 2 && u == 2;
            }
            case "bones" -> { int u = Math.floorMod(i, 5), v = Math.floorMod(j, 6); yield u == 2 && v != 0 || v == 0 && u >= 1 && u <= 3; }
            default -> false;
        };
    }
    /** A rampant griffin, 9 x 11 texels. */
    private static final String[] GRIFFIN = {
            "...XX....",
            "..XXXX.X.",
            ".XX.XXXX.",
            "X...XXX..",
            "...XXXX..",
            "..XXXXXX.",
            ".X.XXXX.X",
            "...XXXX.X",
            "...X..X..",
            "..XX...X.",
            "..X....XX"};
    private void emblem(String[] art, Part p, int f, int cx, int top, int c) {
        int w = art[0].length();
        for (int r = 0; r < art.length; r++) for (int k = 0; k < w; k++) if (art[r].charAt(k) == 'X') set(p, f, cx - w / 2 + k, top + r, (r + k) % 4 == 0 ? shade(c, 1.15f) : c);
    }
    /** An eclipsed sun: a dark disc, the silver corona round it, its rays out from behind. */
    private void eclipse(Part p, int f, int cx, int cy, int silver, int dark) {
        for (int y = -5; y <= 5; y++) for (int x = -5; x <= 5; x++) {
            float r = (float) Math.hypot(x, y);
            if (r <= 2.3f) set(p, f, cx + x, cy + y, shade(dark, 0.6f));
            else if (r <= 3.3f) set(p, f, cx + x, cy + y, silver);
            else if (r <= 5.3f && (x == 0 || y == 0 || Math.abs(x) == Math.abs(y))) set(p, f, cx + x, cy + y, shade(silver, 0.9f));
        }
    }

    /** An open coat over whatever is beneath: its sides, back and sleeves, the front left open down the middle. */
    private void overcoat(ItemDef d, ItemDef top) {
        int c = 0xFF000000 | d.color, trim = 0xFF000000 | Garments.color(d, "trim", Skin.shade(d.color, 0.7f) & 0xFFFFFF);
        int w = faceW(Part.JACKET, FRONT), cx = w / 2;
        for (int f = RIGHT; f <= BACK; f++) for (int j = 1; j < 24; j++) for (int i = 0; i < faceW(Part.JACKET, f); i++) {
            if (f == FRONT && Math.abs(i + 0.5f - cx) < 4.5f - j * 0.06f) continue;   // the open front, wider at the chest
            set(Part.JACKET, f, i, j, cloth(d, c, Part.JACKET, f, i, j));
        }
        // the facing down each side of the opening, in the trim
        for (int j = 1; j < 24; j++) { int e = Math.round(4.5f - j * 0.06f); set(Part.JACKET, FRONT, cx - e - 1, j, trim); set(Part.JACKET, FRONT, cx + e, j, trim); }
        sides(Part.JACKET, 0, 1, trim, 0.02f);
        for (Part sl : new Part[]{Part.R_SLEEVE, Part.L_SLEEVE}) { fillCloth(d, sl, 0, 22, c); sides(sl, 19, 22, trim, 0.03f); sides(sl, 22, 24, 0, 0); }
        if (top != null && top.wear != null) rect(Part.JACKET, FRONT, cx - 2, 0, cx + 2, 2, 0);
    }

    /** Legs: trousers (slim, plain or loose, patched, dusty, gathered at the ankle) or the leg under a robe. */
    private void garmentLegs(ItemDef d, ItemDef top) {
        boolean robe = "robe".equals(Garments.shape(d));
        int c = 0xFF000000 | (robe ? Garments.color(d, "under", d.color) : d.color), trim = 0xFF000000 | Garments.color(d, "trim", Skin.shade(d.color, 0.7f) & 0xFFFFFF);
        for (Part p : new Part[]{Part.R_PANTS, Part.L_PANTS}) {
            fillCloth(d, p, 0, 24, c);
            cap(p, TOP, c, 0.04f);
            sides(p, 0, 1, trim, 0.02f);                                                // the waistband
            if ("loose".equals(Garments.str(d, "fit", ""))) { darken(p, FRONT, 0, 6, 1, 24, 0.82f); darken(p, BACK, 0, 6, 1, 24, 0.82f); darken(p, FRONT, faceW(p, FRONT) - 1, 6, faceW(p, FRONT), 24, 0.86f); }
            if ("slim".equals(Garments.str(d, "fit", ""))) for (int j = 2; j < 24; j++) set(p, RIGHT, faceW(p, RIGHT) / 2, j, shade(c, 0.75f));   // the seam down the side
            if (Garments.flag(d, "gathered")) sides(p, 20, 23, shade(c, 0.86f), 0.06f);
            int patches = Garments.color(d, "patches", -1), stitch = Garments.color(d, "stitch", -1);
            if (patches >= 0) for (int k = 0; k < 3; k++) {
                long h = (p.ordinal() * 7L + k * 131L + seed) * 0x9E3779B97F4A7C15L; h ^= h >>> 29;
                int f = new int[]{FRONT, RIGHT, BACK, LEFT}[(int) ((h >>> 8) & 3)], fw = faceW(p, f);
                int pw = 3 + (int) ((h >>> 12) & 1), ph = 3 + (int) ((h >>> 14) & 3), x0 = (int) ((h >>> 16) % Math.max(1, fw - pw)), y0 = 4 + (int) ((h >>> 20) % 14);
                for (int j = y0; j < y0 + ph; j++) for (int i = x0; i < x0 + pw; i++) {
                    boolean edge = j == y0 || j == y0 + ph - 1 || i == x0 || i == x0 + pw - 1;
                    set(p, f, i, j, edge && stitch >= 0 && ((i + j) & 1) == 0 ? 0xFF000000 | stitch : grain(0xFF000000 | patches, p, f, i, j, 0.08f));
                }
            }
        }
        // skeletal embroidery down the legs (the Sepulchral Chausses) and ivory beads round the ankle cuffs
        int legPat = Garments.color(d, "patternColor", -1);
        if (legPat >= 0) for (Part p : new Part[]{Part.R_PANTS, Part.L_PANTS}) for (int f = RIGHT; f <= BACK; f++) {
            int fw = faceW(p, f);
            for (int j = 2; j < 20; j++) for (int i = 0; i < fw; i++) if (patternTexel(Garments.str(d, "pattern", ""), i, j)) set(p, f, i, j, 0xFF000000 | legPat);
        }
        int beads = Garments.color(d, "beads", -1);
        if (beads >= 0) for (Part p : new Part[]{Part.R_PANTS, Part.L_PANTS}) for (int f = RIGHT; f <= BACK; f++) for (int i = 0; i < faceW(p, f); i += 2) { set(p, f, i, 21, 0xFF000000 | beads); set(p, f, i + 1, 21, shade(0xFF000000 | beads, 0.7f)); }
        // braces over the shirt, front and back
        int braces = Garments.color(d, "braces", -1);
        if (braces >= 0) { int w = faceW(Part.JACKET, FRONT); for (int j = 0; j < 19; j++) for (int f : new int[]{FRONT, BACK}) { set(Part.JACKET, f, 3, j, 0xFF000000 | braces); set(Part.JACKET, f, w - 4, j, 0xFF000000 | braces); } }
    }

    /** Boots: up the leg as far as their height, a cuff at the top, laces, a capped toe, the sole. */
    private void garmentFeet(ItemDef d) {
        int c = 0xFF000000 | d.color, rows = Math.max(3, Math.min(20, (int) Garments.num(d, "rows", 10)));
        int sole = 0xFF000000 | Garments.color(d, "sole", 0x1A1410), trim = 0xFF000000 | Garments.color(d, "trim", Skin.shade(d.color, 0.8f) & 0xFFFFFF);
        for (Part p : new Part[]{Part.R_PANTS, Part.L_PANTS}) {
            int top = 24 - rows;
            sides(p, top, 24, c, 0.05f);
            sides(p, top, top + 1, shade(trim, 1.1f), 0.02f);
            if (Garments.flag(d, "heavy")) sides(p, top + 1, top + 2, shade(c, 0.75f), 0.02f);
            sides(p, 23, 24, sole, 0.02f);
            cap(p, BOTTOM, sole, 0.03f);
            int laces = Garments.color(d, "laces", -1), w = faceW(p, FRONT);
            if (laces >= 0) for (int j = top + 2; j < 21; j += 2) { set(p, FRONT, w / 2 - 1, j, 0xFF000000 | laces); set(p, FRONT, w / 2, j + 1, 0xFF000000 | laces); }
            int toe = Garments.color(d, "toe", -1);
            if (toe >= 0) rect(p, FRONT, 0, 20, w, 23, shade(0xFF000000 | toe, 1.05f));
            // slippers: white ermine round the top, a black tail-tip here and there; gold thread over the toes
            if (Garments.color(d, "spots", -1) >= 0) for (int f = RIGHT; f <= BACK; f++) for (int i = 0; i < faceW(p, f); i++) {
                set(p, f, i, top, (i * 5 + f * 3) % 7 == 0 ? 0xFF000000 | Garments.color(d, "spots", 0x18161A) : trim);
                set(p, f, i, top - 1, trim);
            }
            int thread = Garments.color(d, "thread", -1);
            if (thread >= 0) for (int i = 0; i < w; i++) if ((i & 1) == 0) set(p, FRONT, i, 22, 0xFF000000 | thread);
        }
    }

    private void garmentHands(ItemDef d) {
        int c = 0xFF000000 | d.color, trim = 0xFF000000 | Garments.color(d, "trim", Skin.shade(d.color, 0.8f) & 0xFFFFFF);
        // the Golden Falcon Cuff: a broad gold band at the right wrist, engraved with feathers, the falcon's sapphire eyes at its clasp; the hand bare
        if ("cuff".equals(Garments.shape(d))) {
            Part p = Part.R_SLEEVE;
            for (int f = RIGHT; f <= BACK; f++) for (int j = 18; j < 22; j++) for (int i = 0; i < faceW(p, f); i++) set(p, f, i, j, (i + j) % 3 == 0 ? shade(c, 0.78f) : j == 18 ? shade(c, 1.25f) : c);
            int eye = 0xFF000000 | Garments.color(d, "gem", 0x2450D0);
            set(p, FRONT, faceW(p, FRONT) / 2 - 1, 19, eye); set(p, FRONT, faceW(p, FRONT) / 2 + 1, 19, eye);
            set(p, FRONT, faceW(p, FRONT) / 2, 21, shade(c, 0.6f));   // the falcon's hooked beak
            return;
        }
        for (Part p : new Part[]{Part.R_SLEEVE, Part.L_SLEEVE}) { sides(p, 17, 24, c, 0.05f); sides(p, 17, 18, trim, 0.02f); cap(p, BOTTOM, shade(c, 0.9f), 0.03f); }
        // embroidered flowering branches on the backs of the hands, pearls round each wrist
        int bloom = Garments.color(d, "embroidery", -1), leaves = Garments.color(d, "leaves", 0x6E8E3A), pearls = Garments.color(d, "pearls", -1);
        if (bloom >= 0) for (Part p : new Part[]{Part.R_SLEEVE, Part.L_SLEEVE}) { int w = faceW(p, BACK); for (int j = 19; j < 24; j++) set(p, BACK, w / 2, j, 0xFF000000 | leaves); set(p, BACK, w / 2 - 1, 20, 0xFF000000 | bloom); set(p, BACK, w / 2 + 1, 22, 0xFF000000 | bloom); }
        if (pearls >= 0) for (Part p : new Part[]{Part.R_SLEEVE, Part.L_SLEEVE}) for (int f = RIGHT; f <= BACK; f++) for (int i = 0; i < faceW(p, f); i += 2) set(p, f, i, 17, 0xFF000000 | pearls);
    }

    /** A hood (the face open, lined at its edge), a mask (all but the eyes), or a hat's band (its shape is built: Gfx). */
    private void garmentHead(ItemDef d) {
        int c = 0xFF000000 | d.color, trim = 0xFF000000 | Garments.color(d, "trim", Skin.shade(d.color, 0.75f) & 0xFFFFFF);
        int w = faceW(Part.HAT, FRONT), h = faceH(Part.HAT, FRONT);
        switch (Garments.shape(d)) {
            case "hood" -> {
                for (int f = RIGHT; f <= BACK; f++) for (int j = 0; j < h; j++) for (int i = 0; i < faceW(Part.HAT, f); i++) set(Part.HAT, f, i, j, cloth(d, c, Part.HAT, f, i, j));
                cap(Part.HAT, TOP, shade(c, 1.05f), 0.06f);
                int lining = 0xFF000000 | Garments.color(d, "lining", Skin.shade(d.color, 0.5f) & 0xFFFFFF);
                rect(Part.HAT, FRONT, 3, 4, w - 3, h, 0);                                // the face, open
                for (int j = 3; j < h; j++) { set(Part.HAT, FRONT, 2, j, lining); set(Part.HAT, FRONT, w - 3, j, lining); }
                for (int i = 2; i < w - 2; i++) set(Part.HAT, FRONT, i, 3, trim);
                for (int j = 0; j < h; j += 3) { set(Part.HAT, BACK, w / 2, j, shade(c, 0.8f)); }   // the back seam
                // a skillhood: gold piping inside the trimmed edge, and a badge of the trim on the brow
                int piping = Garments.color(d, "piping", -1);
                if (piping >= 0) {
                    int gold = 0xFF000000 | piping;
                    for (int j = 4; j < h; j++) { set(Part.HAT, FRONT, 2, j, gold); set(Part.HAT, FRONT, w - 3, j, gold); }
                    for (int i = 2; i < w - 2; i++) set(Part.HAT, FRONT, i, 2, gold);
                    rect(Part.HAT, FRONT, w / 2 - 1, 0, w / 2 + 1, 2, trim);
                }
            }
            case "mask" -> {
                for (int f = RIGHT; f <= BACK; f++) for (int j = 0; j < h; j++) for (int i = 0; i < faceW(Part.HAT, f); i++) set(Part.HAT, f, i, j, cloth(d, c, Part.HAT, f, i, j));
                cap(Part.HAT, TOP, shade(c, 1.04f), 0.05f);
                rect(Part.HAT, FRONT, 3, 6, w - 3, 9, 0);                                // the eye slit
                for (int i = 2; i < w - 2; i++) { set(Part.HAT, FRONT, i, 5, trim); set(Part.HAT, FRONT, i, 9, trim); }
                for (int j = 10; j < h; j += 2) set(Part.HAT, FRONT, w / 2, j, shade(c, 0.85f));
            }
            case "mining_helmet" -> { sides(Part.HAT, 0, 7, c, 0.05f); cap(Part.HAT, TOP, shade(c, 1.08f), 0.05f); sides(Part.HAT, 6, 7, trim, 0.02f); }
            default -> { }
        }
    }

    private static boolean metal(ItemDef d) { return d.tier != null && (d.tier.metal() || d.tier == Tier.CHAINMAIL); }

    /**
     * Armor over rows j0..j1 of a part. Leather is stitched; every other tier's plates have their own surface by their
     * design (0.4.5, ArmourDesign: stone slabs lashed with cord, bronze scales, mail's rings, iron's bands, blackened
     * plate's rivets, white's flutes, steel's lames, granite hewn in facets, cobalt's chevrons, molten plate cracked to
     * the glow, godly filigree, malevolent shards) - the material told by its look, not only its colour.
     */
    private void plate(Part p, int j0, int j1, int c, Tier tier) {
        ArmourDesign ad = ArmourDesign.of(tier);
        String pat = tier == null ? "leather" : ad.pattern();
        int glow = ad.glow() >= 0 ? 0xFF000000 | ad.glow() : 0xFFFF8A2A, accent = ad.accent() >= 0 ? 0xFF000000 | ad.accent() : shade(c, 1.4f);
        for (int f = RIGHT; f <= BACK; f++) {
            int w = faceW(p, f);
            for (int j = j0; j < Math.min(j1, faceH(p, f)); j++) for (int i = 0; i < w; i++) {
                int r = j - j0;
                long h = (seed + p.ordinal() * 7919L + f * 104729L + (i / 3) * 31L + (r / 3) * 1013L) * 0x9E3779B97F4A7C15L; h ^= h >>> 29;
                int col = switch (pat) {
                    case "leather" -> i == 0 || i == w - 1 || j == j0 || j == j1 - 1 ? shade(c, 0.78f) : grain(c, p, f, i, j, 0.07f);
                    case "rings" -> shade(c, ((i + j) & 1) == 0 ? 1.12f : 0.82f);
                    case "slab" -> { boolean mortar = r % 5 == 4 || (i + (r / 5 % 2) * 3) % 6 == 5; boolean cord = (i + r) % 9 == 0; yield cord ? 0xFF6A5030 : mortar ? shade(c, 0.62f) : grain(c, p, f, i, j, 0.09f); }
                    case "scale" -> { int v = r % 3, u = (i + (r / 3 % 2) * 2) % 4; yield v == 2 || u == 0 ? shade(c, 0.7f) : v == 0 ? shade(c, 1.18f) : grain(c, p, f, i, j, 0.04f); }
                    case "rivets" -> { int band = r % 6; yield band == 0 ? shade(c, 0.6f) : band == 1 && i % 4 == 1 ? shade(c, 1.9f) : grain(shade(c, 0.9f), p, f, i, j, 0.03f); }
                    case "flutes" -> i % 3 == 0 ? shade(c, 1.22f) : i % 3 == 2 ? shade(c, 0.82f) : grain(c, p, f, i, j, 0.02f);
                    case "lames" -> r % 3 == 0 ? shade(c, 0.7f) : r % 3 == 1 ? shade(c, 1.2f) : grain(c, p, f, i, j, 0.03f);
                    case "chisel" -> shade(c, 0.8f + ((h >>> 9) & 7) * 0.05f);
                    case "chevron" -> { int v = (Math.abs(i * 2 - w + 1) / 2 + r) % 6; yield v < 2 ? shade(c, 1.25f) : v == 2 ? shade(c, 0.75f) : grain(c, p, f, i, j, 0.03f); }
                    case "cracks" -> { long k = ((long) (i * 5 + r * 3) ^ (h >>> 20)) % 11; yield k == 0 || (i + r * 2) % 13 == 0 ? glow : grain(shade(c, 0.55f), p, f, i, j, 0.05f); }
                    case "filigree" -> (i + r) % 5 == 0 && (i * r) % 3 == 0 || r % 8 == 0 && i % 2 == 0 ? accent : grain(c, p, f, i, j, 0.02f);
                    case "jagged" -> { int v = (i * 2 + r) % 7; yield v == 0 ? shade(c, 0.6f) : v == 1 ? shade(c, 1.3f) : (i * 3 + r) % 17 == 0 ? glow : grain(c, p, f, i, j, 0.04f); }
                    default -> { int band = r % 6; yield band == 0 ? shade(c, 0.68f) : band == 1 ? shade(c, 1.22f) : grain(c, p, f, i, j, 0.03f); }
                };
                set(p, f, i, j, col);
            }
        }
    }

    /** A metal helm's face by its tier's design: open, a nasal, a mail coif, a Corinthian T, slits, a grill, a sallet, a skull. */
    private void helmFace(Tier tier, int c) {
        ArmourDesign ad = ArmourDesign.of(tier);
        int h = faceH(Part.HAT, FRONT);
        int dark = shade(c, 0.72f);
        switch (ad.visor()) {
            case "coif" -> { for (int f = RIGHT; f <= BACK; f++) for (int j = 0; j < h; j++) for (int i = 0; i < faceW(Part.HAT, f); i++) set(Part.HAT, f, i, j, shade(c, ((i + j) & 1) == 0 ? 1.12f : 0.82f));
                for (int j = 4; j < 15; j++) for (int i = 3; i < 13; i++) { float dx = (i - 7.5f) / 5f, dy = (j - 9.5f) / 6f; if (dx * dx + dy * dy < 1) set(Part.HAT, FRONT, i, j, 0); } }
            case "corinthian" -> { for (int i = 3; i < 13; i++) if (i < 7 || i > 8) { set(Part.HAT, FRONT, i, 6, 0); set(Part.HAT, FRONT, i, 7, 0); } rect(Part.HAT, FRONT, 7, 7, 9, h, 0); for (int j = 7; j < h; j++) { set(Part.HAT, FRONT, 6, j, dark); set(Part.HAT, FRONT, 9, j, dark); } }
            case "tslit" -> { rect(Part.HAT, FRONT, 3, 6, 13, 8, 0); rect(Part.HAT, FRONT, 7, 8, 9, 13, 0); }
            case "grill" -> { for (int j = 6; j < 14; j++) for (int i = 4; i < 12; i++) if ((i & 1) == 0 && (j & 1) == 0) set(Part.HAT, FRONT, i, j, 0); rect(Part.HAT, FRONT, 3, 5, 13, 6, dark); }
            case "slot" -> { rect(Part.HAT, FRONT, 3, 7, 13, 8, 0); rect(Part.HAT, FRONT, 2, 6, 14, 7, dark); rect(Part.HAT, FRONT, 2, 8, 14, 9, dark); }
            case "vslit" -> { for (int i = 3; i < 13; i++) { int j = 6 + Math.abs(i * 2 - 15) / 4; set(Part.HAT, FRONT, i, j, 0); set(Part.HAT, FRONT, i, j + 1, 0); } }
            case "sallet" -> { rect(Part.HAT, FRONT, 3, 6, 13, 8, 0); rect(Part.HAT, FRONT, 3, 11, 13, h, 0); rect(Part.HAT, FRONT, 2, 10, 14, 11, dark); }
            case "skull" -> { rect(Part.HAT, FRONT, 3, 6, 6, 9, 0); rect(Part.HAT, FRONT, 10, 6, 13, 9, 0); rect(Part.HAT, FRONT, 7, 9, 9, 11, 0); for (int i = 4; i < 12; i++) set(Part.HAT, FRONT, i, 12, (i & 1) == 0 ? 0 : shade(c, 1.4f)); }
            case "nasal" -> { rect(Part.HAT, FRONT, 2, 6, 14, 16, 0); rect(Part.HAT, FRONT, 7, 5, 9, 12, shade(c, 1.12f)); }
            default -> rect(Part.HAT, FRONT, 2, 6, 14, 16, 0);
        }
    }
}
