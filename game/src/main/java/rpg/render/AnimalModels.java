package rpg.render;

import astratto.render.Tex;
import astratto.voxel.VoxModel;
import java.util.HashMap;
import java.util.Map;
import rpg.animal.Species;

/**
 * The fourteen animals as posable voxel figures (gamefixes: a baby is the same model at half scale). Each is
 * built from parts - body, head (with its ears, horns, comb or bill), four legs (two for a bird, with a hopper's long
 * hind legs), a tail, a bird's wings - each its own voxel model with a pivot where it joins, at the same voxel size as
 * people (1.8 m / 32). Coats are painted voxel by voxel: a cow's patches, a fox's white chest and black socks, a
 * mallard's green head, a tabby's stripes; variants change the coat, never the species.
 *
 * <p>Model axes: x to the animal's right, y up, -z forward. All lengths in voxels.
 */
public final class AnimalModels {
    private AnimalModels() { }

    /** One voxel, in metres (the figure's scale; the meshes are built at {@link ItemModels#VOX} and scaled up). */
    public static final float PX = 1.8f / 32f;

    /** A built figure: its parts and where they join the body (voxels, from the body's centre). */
    public static final class Figure {
        public ItemModels.Model body, head, headClosed, tail, legFront, legBack, wing;
        /**
         * a long-legged hoofed animal's legs in two: the upper leg (forearm,
         * gaskin) and the lower (cannon, fetlock and hoof), joined at the knee (fore) and the hock (hind), so the joint can
         * fold as the leg swings; how long the upper part is (voxels). Null for the rest.
         */
        public ItemModels.Model legFrontHi, legFrontLo, legBackHi, legBackLo, paw;
        public float kneeAt;
        /** Body size (W across, H tall, L long) and where its centre stands above the ground. */
        public float bw, bh, bl, bodyY;
        public float legH, legW;
        /** Joints: front legs (x, y, z), back legs, the neck (where the head hinges), the tail. */
        public float[] legF, legB, neck, tailAt, wingAt;
        public boolean bird, hopper;
        /** The snake: its body in segments (head end first), each segLen voxels long, and its tongue. */
        public boolean serpent;
        public ItemModels.Model[] segments;
        public ItemModels.Model tongue;
        public int segLen;
    }

    private static final Map<String, Figure> CACHE = new HashMap<>();

    public static synchronized Figure of(Species s, int variant) {
        return CACHE.computeIfAbsent(s + ":" + coat(s, variant), k -> build(s, coat(s, variant)));
    }

    /** How many coats a species has (variants beyond wrap round). */
    static int coat(Species s, int variant) {
        // the white bison is rare: one coat in forty
        if (s == Species.BISON) return Math.floorMod(variant, 40) == 7 ? 1 : 0;
        int n = coats(s);
        return Math.floorMod(variant, n);
    }

    /** how many looks a species has. */
    public static int coats(Species s) { return switch (s) { case DOG, CAT -> 5; case COW, HORSE, CHICKEN, DEER, GOAT, SNAKE -> 3; case PIG, SHEEP, DUCK, MOOSE, BISON -> 2; default -> 1; }; }
    /** The name of a dog's or a cat's kind (its breed), or null. */
    public static String breed(Species s, int variant) {
        int v = coat(s, variant);
        if (s == Species.DOG) return new String[]{"hound", "mastiff", "shepherd dog", "terrier", "sighthound"}[v];
        if (s == Species.CAT) return new String[]{"ginger tabby", "black cat", "tuxedo cat", "pointed cat", "grey longhair"}[v];
        return null;
    }

    static int c(int rgb) { return 0xFF000000 | rgb; }
    /** A hair-by-hair variation on a colour, fixed per voxel. */
    static int fur(int rgb, int x, int y, int z, float amount) {
        int h = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);
        float k = 1 + ((h >>> 8 & 255) / 255f - 0.5f) * amount;
        return c(Tex.shade(rgb, k) & 0xFFFFFF);
    }

    /** A coat: a colour per voxel of a part (which part, where in it, the part's size). */
    interface Coat { int at(String part, int x, int y, int z, int sx, int sy, int sz); }

    // ------------------------------------------------------------------ building
    private static Figure build(Species s, int v) {
        return switch (s) {
            case COW -> quad(s, v, 14, 12, 22, 10, 4, 8, 8, 8, 3, cowCoat(v));
            case SHEEP -> quad(s, v, 14, 12, 18, 8, 3, 5, 6, 6, 2, sheepCoat(v));
            case PIG -> quad(s, v, 12, 10, 18, 5, 3, 7, 7, 6, 2, pigCoat(v));
            case HORSE -> quad(s, v, 11, 11, 26, 15, 4, 5, 6, 7, 5, horseCoat(v));
            // a compact, deep-chested body on long slender legs, a
            // short wedge of a head carried high on a thin upright neck
            case DEER -> quad(s, v, 7, 9, 14, 17, 2, 5, 5, 4, 3, deerCoat(v));
            // five dogs: a hound, a mastiff, a shepherd dog, a terrier, a sighthound - each built to its kind
            case DOG -> switch (v) {
                case 1 -> quad(s, v, 8, 8, 14, 7, 3, 7, 6, 5, 2, dogCoat(v));
                case 2 -> quad(s, v, 6, 7, 14, 8, 2, 5, 5, 5, 4, dogCoat(v));
                case 3 -> quad(s, v, 5, 5, 9, 4, 2, 4, 4, 4, 2, dogCoat(v));
                case 4 -> quad(s, v, 5, 6, 14, 10, 2, 4, 4, 6, 4, dogCoat(v));
                default -> quad(s, v, 6, 7, 13, 7, 2, 5, 5, 5, 3, dogCoat(v));
            };
            // and five cats: a ginger tabby, a black cat, a tuxedo, a pointed cat (slender, dark at its points), a grey longhair
            case CAT -> switch (v) {
                case 3 -> quad(s, v, 4, 5, 11, 6, 2, 4, 4, 3, 1, catCoat(v));
                case 4 -> quad(s, v, 6, 6, 10, 5, 2, 5, 4, 3, 1, catCoat(v));
                default -> quad(s, v, 5, 5, 10, 5, 2, 4, 4, 3, 1, catCoat(v));
            };
            case FOX -> quad(s, v, 5, 6, 11, 6, 2, 5, 4, 4, 3, foxCoat());
            case COYOTE -> quad(s, v, 6, 7, 13, 8, 2, 5, 5, 5, 4, coyoteCoat());
            case WOLF -> quad(s, v, 7, 8, 15, 8, 3, 6, 6, 6, 4, wolfCoat());
            case MOUNTAIN_LION -> quad(s, v, 7, 7, 16, 7, 3, 6, 5, 5, 2, lionCoat());
            case BROWN_BEAR -> quad(s, v, 16, 13, 22, 8, 6, 9, 8, 8, 3, bearCoat());
            case RABBIT -> hopper(s, v);
            case CHICKEN, DUCK -> bird(s, v);
            case CROW, PIGEON, VULTURE -> wildBird(s, v);
            // the hills' goat - lean, long-legged for its size; the moose - tall on stilts of
            // legs, short in the body, a hump at the withers; the bison - the forequarters massive and shaggy, low behind;
            // the alligator - flat and long on short legs set out to the sides; the snake - no legs at all
            case GOAT -> quad(s, v, 8, 9, 15, 9, 2, 4, 5, 5, 3, goatCoat(v));
            case MOOSE -> quad(s, v, 12, 14, 24, 22, 4, 6, 7, 7, 7, mooseCoat(v));
            case BISON -> quad(s, v, 15, 15, 24, 11, 5, 8, 8, 6, 3, bisonCoat(v));
            case ALLIGATOR -> quad(s, v, 10, 5, 26, 3, 3, 7, 4, 5, 10, gatorCoat());
            case SNAKE -> serpent(v);
        };
    }

    /**
     * A four-legged figure: a body (rounded at the edges), legs under its corners, a head on the front (a snout of so
     * many voxels, the species' ears and horns), a tail behind.
     */
    private static Figure quad(Species s, int v, int bw, int bh, int bl, int legH, int legW, int hw, int hh, int hl, int snout, Coat coat) {
        Figure f = new Figure();
        f.bw = bw; f.bh = bh; f.bl = bl; f.legH = legH; f.legW = legW;
        f.bodyY = legH + bh / 2f - (s == Species.SHEEP ? 1.5f : 1);
        // body: a box with its long edges rounded off (fluffier for a sheep, a hump for a bear)
        VoxModel b = new VoxModel(bw, bh, bl);
        float round = s == Species.SHEEP ? 3.2f : s == Species.BROWN_BEAR ? 3f : Math.min(bw, bh) * 0.28f;
        for (int x = 0; x < bw; x++) for (int y = 0; y < bh; y++) for (int z = 0; z < bl; z++) {
            float ex = Math.max(0, Math.abs(x + 0.5f - bw / 2f) - (bw / 2f - round)), ey = Math.max(0, Math.abs(y + 0.5f - bh / 2f) - (bh / 2f - round));
            float ez = Math.max(0, Math.abs(z + 0.5f - bl / 2f) - (bl / 2f - round * 0.8f));
            if (ex * ex + ey * ey + ez * ez * 0.6f > round * round) continue;
            if (horseLike(s) || s == Species.MOUNTAIN_LION || s == Species.DOG || s == Species.WOLF || s == Species.COYOTE || s == Species.FOX || s == Species.CAT) {
                // a tucked waist: the belly rises toward the hind legs
                float t = (z + 0.5f) / bl;
                if (y < bh * 0.28f * Math.max(0, t - 0.45f) * 2.2f) continue;
            }
            b.set(x, y, z, coat.at("body", x, y, z, bw, bh, bl));
        }
        if (s == Species.BROWN_BEAR) for (int x = 3; x < bw - 3; x++) for (int z = 3; z < 9; z++) b.set(x, bh - 1, z, coat.at("body", x, bh - 1, z, bw, bh, bl));
        // a moose's withers stand in a hump; an alligator's back carries rows of raised scutes
        if (s == Species.MOOSE || s == Species.ALLIGATOR) {
            VoxModel hb = new VoxModel(bw, bh + 2, bl);
            for (int x = 0; x < bw; x++) for (int y = 0; y < bh; y++) for (int z = 0; z < bl; z++) { int c0 = b.get(x, y, z); if (c0 != 0) hb.set(x, y, z, c0); }
            if (s == Species.MOOSE) for (int x = 3; x < bw - 3; x++) for (int z = 2; z < 9; z++) {
                hb.set(x, bh, z, coat.at("body", x, bh, z, bw, bh, bl));
                if (z > 3 && z < 8 && x > 3 && x < bw - 4) hb.set(x, bh + 1, z, coat.at("body", x, bh + 1, z, bw, bh, bl));
            }
            else for (int z = 1; z < bl - 1; z++) for (int x : new int[]{bw / 2 - 2, bw / 2 + 1}) if (z % 2 == 0 && b.get(x, bh - 1, z) != 0) hb.set(x, bh, z, coat.at("scute", x, 0, z, bw, 1, bl));
            b = hb;
        }
        // the Dire Wolf's mane over its shoulders: a ruff standing out from the front of the body, and a fringe
        // hanging under the chest and down the belly
        if (s == Species.BISON) {
            VoxModel big = new VoxModel(bw + 2, bh + 2, bl);
            for (int x = 0; x < bw; x++) for (int y = 0; y < bh; y++) for (int z = 0; z < bl; z++) { int c0 = b.get(x, y, z); if (c0 != 0) big.set(x + 1, y + 1, z, c0); }
            int maneZ = Math.round(bl * (s == Species.BISON ? 0.5f : 0.42f));
            for (int z = 0; z < maneZ; z++) for (int x = 0; x < bw + 2; x++) for (int y = 0; y < bh + 2; y++) {
                if (big.get(x, y, z) != 0) continue;
                // a voxel beside the body there: the ruff (thinning toward the back)
                boolean touches = false;
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) { int nx = x + d[0], ny = y + d[1]; if (nx > 0 && ny > 0 && nx < bw + 1 && ny < bh + 1 && b.get(nx - 1, ny - 1, z) != 0) touches = true; }
                if (!touches || z > maneZ - 3 && ((x * 7 + y * 3 + z) % 3 == 0)) continue;
                big.set(x, y, z, coat.at("mane", x, y, z, bw + 2, bh + 2, maneZ));
            }
            for (int z = 2; z < bl - 6; z++) for (int x = 2; x < bw; x++) {
                int drop = z < maneZ ? 2 : z < bl * 0.62f ? 1 : 0;
                if (drop > 0 && (x + z) % 4 != 0) for (int y = 0; y < drop; y++) if (big.get(x, y, z) == 0) big.set(x, y, z, coat.at("mane", x, 0, z, bw, 1, bl));
            }
            b = big;
            f.body = new ItemModels.Model(b, (bw + 2) / 2f, (bh + 2) / 2f, bl / 2f);
        }
        if (s != Species.BISON) f.body = new ItemModels.Model(b, bw / 2f, bh / 2f, bl / 2f);
        // legs: a column, a darker hoof or paw at the foot
        VoxModel lf = leg(s, legH, legW, coat, true), lb = leg(s, legH, legW, coat, false);
        f.legFront = new ItemModels.Model(lf, legW / 2f, legH, legW / 2f);
        f.legBack = new ItemModels.Model(lb, legW / 2f, legH, legW / 2f);
        // every four-legged animal tall enough to show it
        // has a jointed leg: the hoofed ones' knee and hock a little above the middle; the hunters' (who walk on their toes)
        // the hock and the wrist lower, a long upper leg over a short lower one
        if (horseLike(s) || s == Species.DOG || legH >= 5 && !s.equals(Species.RABBIT)) {
            int knee = Math.round(legH * (hunter(s) ? 0.42f : 0.52f));
            f.kneeAt = legH - knee;
            if(s==Species.DOG) {
                VoxModel paw=new VoxModel(legW,1,legW+1);
                paw.box(0,0,0,legW-1,0,legW,lf.get(0,0,0));
                f.paw=new ItemModels.Model(paw,legW*.5f,0,legW*.5f+1);
            }
            f.legFrontHi = new ItemModels.Model(slice(lf, knee, legH), legW / 2f, legH - knee, legW / 2f);
            f.legFrontLo = new ItemModels.Model(slice(lf, 0, knee), legW / 2f, knee, legW / 2f);
            f.legBackHi = new ItemModels.Model(slice(lb, knee, legH), legW / 2f, legH - knee, legW / 2f);
            f.legBackLo = new ItemModels.Model(slice(lb, 0, knee), legW / 2f, knee, legW / 2f);
        }
        float inX = bw / 2f - legW / 2f - (s == Species.BROWN_BEAR ? 1 : 0.5f);
        f.legF = new float[]{inX, -bh / 2f + 2, -bl / 2f + legW / 2f + 1.5f};
        f.legB = new float[]{inX, -bh / 2f + 2, bl / 2f - legW / 2f - 1.5f};
        // the head, on its neck
        f.head = head(s, v, hw, hh, hl, snout, coat);
        f.headClosed = closeEyes(f.head, (horseLike(s) ? 7 : 1) + hh - Math.max(2, hh / 3), snout + 2, 2, hw + 1);
        if (s == Species.DOG) {
            // The profile eyes alone disappear in a frontal view. Continue the sockets
            // around the cheek and keep a separate closed lid for resting animals.
            int eyeY = 1 + hh - Math.max(2, hh / 3);
            for (int x : new int[]{3,hw}) {
                f.head.vox().set(x,eyeY,snout+1,c(0x9B6433));
                f.headClosed.vox().set(x,eyeY,snout+1,c(0x302520));
            }
        }
        f.neck = horseLike(s) ? new float[]{0, bh / 2f - 1, -bl / 2f + 4} : new float[]{0, bh / 2f - hh * 0.35f + (s == Species.PIG ? -1 : 1), -bl / 2f + 1};
        f.tail = s == Species.DOG || s == Species.CAT ? breedTail(s, v, coat) : tail(s, coat);
        f.tailAt = new float[]{0, bh / 2f - (s == Species.PIG ? 2 : 1.5f), bl / 2f - 0.5f};
        return f;
    }

    /** The hunters: they walk on their toes, gallop with a flexing back and spring to bite (or, the bear, rear to swipe). */
    public static boolean hunter(Species s) {
        return switch (s) { case WOLF, FOX, COYOTE, DOG, CAT, MOUNTAIN_LION, BROWN_BEAR -> true; default -> false; };
    }

    /** Rows y0 (inclusive) to y1 (exclusive) of a part, as a part of their own. */
    private static VoxModel slice(VoxModel src, int y0, int y1) {
        VoxModel m = new VoxModel(src.sx, y1 - y0, src.sz);
        for (int x = 0; x < src.sx; x++) for (int y = y0; y < y1; y++) for (int z = 0; z < src.sz; z++) m.set(x, y - y0, z, src.get(x, y, z));
        return m;
    }

    private static VoxModel leg(Species s, int legH, int legW, Coat coat, boolean front) {
        VoxModel l = new VoxModel(legW, legH, legW);
        boolean hoof = s == Species.COW || s == Species.SHEEP || s == Species.PIG || s == Species.GOAT || s == Species.MOOSE || s == Species.BISON || horseLike(s);
        for (int y = 0; y < legH; y++) for (int x = 0; x < legW; x++) for (int z = 0; z < legW; z++) {
            int col = coat.at(front ? "legF" : "legB", x, y, z, legW, legH, legW);
            if (y == 0) col = hoof ? c(s == Species.PIG ? 0x6A4A40 : 0x2A2420) : c(Tex.shade(col & 0xFFFFFF, 0.75f));
            if (hoof && y == 1) col = c(horseLike(s) ? 0x3A3028 : Tex.shade(col & 0xFFFFFF, 0.85f));
            l.set(x, y, z, col);
        }
        // the haunch is thicker at the top for a big animal
        return l;
    }

    /** The head: a block with a snout in front, eyes, a nose, and the species' ears, horns, mane. Pivot: where the neck joins (its back-bottom). */
    private static ItemModels.Model head(Species s, int v, int hw, int hh, int hl, int snout, Coat coat) {
        boolean horse = horseLike(s), deer = s == Species.DEER;
        int neckL = deer ? 3 : horse ? 6 : 0;
        // room about the skull for what grows off it: a bull moose's palms, a goat's swept horns, a bison's beard
        int room = s == Species.MOOSE ? 18 : s == Species.BISON ? 4 : s == Species.GOAT ? 2 : 0, tall = s == Species.MOOSE ? 9 : s == Species.GOAT ? 4 : s == Species.BISON ? 3 : 0, low = s == Species.MOOSE ? 4 : s == Species.BISON || s == Species.GOAT ? 3 : 0;
        int sx = hw + 4 + room, sy = hh + (horse ? 13 : 6) + tall + low, sz = hl + snout + neckL + 2 + (s == Species.GOAT ? 3 : 0);
        VoxModel m = new VoxModel(sx, sy, sz);
        int ox = 2 + room / 2, oy = (deer ? 7 : horse ? 7 : 1) + low, oz = 1;   // where the skull's box starts (back-bottom-left); a deer carries its head high
        int back = oz + hl + snout + neckL;      // z of the back of the skull (+z is backward)
        // the skull
        for (int x = 0; x < hw; x++) for (int y = 0; y < hh; y++) for (int z = 0; z < hl; z++) {
            boolean corner = (x == 0 || x == hw - 1) && (y == hh - 1 || y == 0) && (z == 0 || z == hl - 1);
            if (corner && hw > 4) continue;
            m.set(ox + x, oy + y, oz + snout + z, coat.at("head", x, y, z, hw, hh, hl));
        }
        // the snout (narrower and lower), its nose
        int snw = Math.max(2, hw - (s == Species.PIG ? 1 : deer ? 3 : s == Species.COW || horse || s == Species.BROWN_BEAR ? 2 : 3)), snh = Math.max(2, hh - (s == Species.PIG ? 2 : hh / 2));
        int sx0 = ox + (hw - snw) / 2;
        for (int x = 0; x < snw; x++) for (int y = 0; y < snh; y++) for (int z = 0; z < snout; z++) {
            // a deer's muzzle tapers to a fine dark nose, with a pale band behind it
            if (deer && z == 0 && y == snh - 1) continue;
            m.set(sx0 + x, oy + y, oz + z, deer && z == 1 && y < snh - 1 ? c(0xEEE6D8) : coat.at("snout", x, y, z, snw, snh, snout));
        }
        if (deer) {
            // the skull's wedge: the cheeks cut back toward the muzzle, the forehead narrowing
            for (int y = 0; y < hh; y++) { m.set(ox, oy + y, oz + snout, 0); m.set(ox + hw - 1, oy + y, oz + snout, 0); }
            m.set(ox + 1, oy + hh - 1, oz + snout, 0); m.set(ox + hw - 2, oy + hh - 1, oz + snout, 0);
        }
        int nose = deer ? 0x141210 : switch (s) { case PIG -> 0xE89A98; case COW -> 0xE4A8A0; case SHEEP -> 0x2A2420; case HORSE -> 0x3A3430; case CAT -> 0xE08890; default -> 0x1A1614; };
        if (snout > 0) {
            for (int x = 0; x < snw; x++) for (int y = snh - (s == Species.PIG ? snh : 1); y < snh; y++) if (s == Species.PIG || x > 0 && x < snw - 1 || snw <= 2) m.set(sx0 + x, oy + y, oz, c(nose));
            if (s == Species.PIG) { m.set(sx0 + 1, oy + snh / 2, oz, c(0x6A3A3A)); m.set(sx0 + snw - 2, oy + snh / 2, oz, c(0x6A3A3A)); }
        } else m.set(ox + hw / 2, oy + 1, oz, c(nose));
        // eyes: dark, a glint (a deer's are large and set to the side, ringed pale)
        int ey = oy + hh - Math.max(2, hh / 3);
        if (deer) for (int side : new int[]{0, hw - 1}) { m.set(ox + side, ey, oz + snout + 2, c(0x141010)); m.set(ox + side, ey + 1, oz + snout + 2, c(0x2A2220)); m.set(ox + side, ey - 1, oz + snout + 2, c(0xEEE6D8)); }
        for (int side : new int[]{0, hw - 1}) {
            m.set(ox + side, ey, oz + snout + 1, c(s == Species.CAT ? (v % 5 == 1 ? 0xD8B828 : v % 5 == 3 ? 0x4A7ED0 : 0x8A9A2A) : s == Species.MOUNTAIN_LION ? 0x7A8A2A : s == Species.WOLF ? 0x8A7A30 : 0x141010));
            if (hl > 4) m.set(ox + side, ey + 1, oz + snout + 1, c(Tex.shade(coat.at("head", 0, hh - 1, 1, hw, hh, hl) & 0xFFFFFF, 0.8f)));
        }
        // ears
        int earC = coat.at("ear", 0, 0, 0, 1, 1, 1);
        int top = oy + hh, ez = oz + snout + hl - 2;
        switch (s) {
            case CAT -> {
                // pointed ears, a little larger on the slender pointed cat, tufted and set wide on the longhair
                int eh = v % 5 == 3 ? 3 : 2, wide = v % 5 == 4 ? 1 : 0;
                for (int side : new int[]{ox - wide, ox + hw - 2 + wide}) for (int y = 0; y < eh; y++) for (int x = 0; x < 2 - (y == eh - 1 ? 1 : 0); x++)
                    m.set(Math.max(0, Math.min(sx - 1, side + x + (side <= ox ? 0 : (y == eh - 1 ? 1 : 0)))), top + y, ez, y == 0 ? earC : c(Tex.shade(earC & 0xFFFFFF, 0.8f)));
            }
            case FOX, COYOTE, WOLF -> {
                int eh = 3;
                for (int side : new int[]{ox, ox + hw - 2}) for (int y = 0; y < eh; y++) for (int x = 0; x < 2 - (y == eh - 1 ? 1 : 0); x++)
                    m.set(side + x + (side == ox ? 0 : (y == eh - 1 ? 1 : 0)), top + y, ez, y == 0 ? earC : c(Tex.shade(earC & 0xFFFFFF, 0.8f)));
            }
            case DOG -> {
                // a hound's long ears hanging to the jaw; a mastiff's small folded ones; a shepherd's tall and pricked; a
                // terrier's tipped over at the top; a sighthound's folded back along its neck
                int breed = v % 5;
                for (int side : new int[]{ox - 1, ox + hw}) {
                    int in = side < ox ? 1 : -1;
                    switch (breed) {
                        case 0 -> { for (int y = 0; y < 4; y++) { m.set(side, top - 1 - y, ez, earC); m.set(side, top - 1 - y, ez - 1, earC); } }
                        case 1 -> { m.set(side, top - 1, ez, earC); m.set(side, top - 2, ez, earC); }
                        case 2 -> { for (int y = 0; y < 3; y++) { m.set(side + in, top + y, ez, earC); if (y < 2) m.set(side + in, top + y, ez + 1, earC); } }
                        case 3 -> { m.set(side + in, top, ez, earC); m.set(side + in, top + 1, ez, earC); m.set(side + in * 2, top + 1, ez - 1, earC); }
                        default -> { m.set(side + in, top, ez + 1, earC); m.set(side + in, top, Math.min(sz - 1, ez + 2), earC); }
                    }
                }
            }
            case MOUNTAIN_LION, BROWN_BEAR -> { for (int side : new int[]{ox, ox + hw - 2}) m.box(side, top, ez, side + 1, top, ez, earC); }
            case DEER -> {
                // big ears set out to the sides, white within
                for (int side : new int[]{-1, 1}) {
                    int ex = side < 0 ? ox - 1 : ox + hw;
                    for (int y = 0; y < 3; y++) m.set(ex + side * (y / 2), top - 1 + y, ez, y == 1 ? c(0xEEE6D8) : earC);
                }
                // a buck's antlers: a beam up and back off each side of the crown, out and forward tines along it
                if (v == 1) {
                    int an = c(0xD8C8A0), tip = c(0xF0E6CC);
                    for (int side : new int[]{-1, 1}) {
                        int bx = side < 0 ? ox + 1 : ox + hw - 2;
                        for (int i = 0; i < 7; i++) {
                            int px = bx + side * (i / 2), py = top + i, pz = ez + 1 + i / 3;
                            m.set(px, py, pz, i == 6 ? tip : an);
                            if (i == 2 || i == 4) { m.set(px, py + 1, pz - 1, an); m.set(px, py + 2, pz - 2, tip); }
                        }
                    }
                }
            }
            case HORSE -> {
                for (int side : new int[]{ox, ox + hw - 1}) { m.set(side, top, ez, earC); m.set(side, top + 1, ez, earC); }
                // the mane down the neck
                int mane = coat.at("mane", 0, 0, 0, 1, 1, 1);
                for (int z = 0; z < neckL + 3; z++) for (int y = 0; y < 2; y++) m.set(ox + hw / 2, top - z * (oy - 1) / (neckL + 3) - y + 1, ez + z, mane);
            }
            case COW, SHEEP, PIG -> {
                for (int side : new int[]{ox - 1, ox + hw}) { m.set(side, top - 2, ez, earC); m.set(side, top - 3, ez - (s == Species.PIG ? 1 : 0), earC); }
                if (s == Species.COW) for (int side : new int[]{ox, ox + hw - 1}) { m.set(side, top, ez - 1, c(0xE8E0C8)); m.set(side + (side == ox ? -1 : 1), top + 1, ez - 1, c(0xD8D0B8)); }
                if (s == Species.SHEEP) for (int x = 0; x < hw; x++) for (int z = 0; z < 3; z++) m.set(ox + x, top, ez - z + 1, coat.at("body", x, 0, z, hw, 1, 3));   // the wool cap
            }
            case GOAT -> {
                // ears out to the side; horns rising off the crown and sweeping back in a curve; a beard under the chin
                for (int side : new int[]{ox - 1, ox + hw}) { m.set(side, top - 1, ez, earC); m.set(side + (side < ox ? -1 : 1), top - 1, ez, earC); }
                int horn = coat.at("horn", 0, 0, 0, 1, 1, 1);
                for (int side : new int[]{ox, ox + hw - 1}) for (int i = 0; i < 6; i++) {
                    int py = top + Math.min(i, 3), pz = ez - 1 + i;
                    if (pz >= sz || py >= sy) break;
                    m.set(side, py, pz, i == 5 ? c(Tex.shade(horn & 0xFFFFFF, 0.8f)) : horn);
                }
                int beard = coat.at("beard", 0, 0, 0, 1, 1, 1);
                for (int y = 1; y <= 3; y++) for (int x = hw / 2 - 1; x <= hw / 2; x++) m.set(ox + x, oy - y, oz + snout - 1 + y / 2, beard);
            }
            case MOOSE -> {
                // long ears; the bell hanging from the throat; a bull's palmate antlers - a beam out each side of the
                // crown widening into a flat, tined palm
                for (int side : new int[]{ox - 1, ox + hw}) for (int y = 0; y < 3; y++) m.set(side + (side < ox ? -y / 2 : y / 2), top - 1 + y, ez, earC);
                int bell = coat.at("bell", 0, 0, 0, 1, 1, 1);
                for (int y = 1; y <= 4; y++) for (int x = hw / 2 - 1; x <= hw / 2; x++) m.set(ox + x, oy - y, oz + snout + hl - 2 - (y > 2 ? 1 : 0), bell);
                if (v == 1) {
                    // the beam: out from the crown and a little up; the palm: a broad flat blade, two voxels thick, rising
                    // and widening outward; its upper edge cut into tines, the brow tine forward
                    int an = c(0xC8B48C), dk = c(0xA8946C), tip = c(0xEADFC4);
                    for (int side : new int[]{-1, 1}) {
                        int bx = side < 0 ? ox : ox + hw - 1;
                        for (int i = 1; i <= 2; i++) { m.set(bx + side * i, top, ez, an); m.set(bx + side * i, top, ez - 1, an); }
                        for (int i = 0; i < 8; i++) {
                            int px = bx + side * (3 + i);
                            if (px < 0 || px >= sx) continue;
                            int lo = top + (i < 2 ? 0 : 1), hi = top + 2 + Math.min(i, 5) - (i > 6 ? 1 : 0);
                            for (int py = lo; py <= hi && py < sy; py++) for (int pz = ez - 2; pz <= ez; pz++) m.set(px, py, pz, (px + py + pz) % 4 == 0 ? dk : an);
                            if (i % 2 == 1 && hi + 2 < sy) { m.set(px, hi + 1, ez - 1, an); m.set(px, hi + 2, ez - 1, tip); }
                        }
                        int bt = bx + side * 3;
                        if (bt >= 0 && bt < sx) { m.set(bt, top + 1, ez - 3, an); m.set(bt, top + 2, ez - 4, tip); }
                    }
                }
            }
            case BISON -> {
                // short black horns curving up from the sides of a broad brow; a shaggy beard under the jaw; a mat of hair on the crown
                int horn = c(0x1E1A16);
                for (int side : new int[]{-1, 1}) {
                    int bx = side < 0 ? ox - 1 : ox + hw;
                    m.set(bx, top - 2, ez - 1, horn); m.set(bx + side, top - 1, ez - 1, horn); m.set(bx + side, top, ez - 1, horn); m.set(bx, top + 1, ez - 1, c(0x3A3430));
                }
                int beard = coat.at("mane", 0, 0, 0, 1, 1, 1);
                for (int y = 1; y <= 3; y++) for (int x = 1; x < hw - 1; x++) if ((x + y) % 3 != 0) m.set(ox + x, oy - y, oz + snout + y / 2, beard);
                for (int x = -1; x <= hw; x++) for (int z = 0; z < hl; z++) if (ox + x >= 0 && ox + x < sx) { m.set(ox + x, top, oz + snout + z, beard); if (z > 1 && (x + z) % 2 == 0 && top + 1 < sy) m.set(ox + x, top + 1, oz + snout + z, beard); }
                for (int side : new int[]{ox - 1, ox + hw}) m.set(side, top - 3, ez, earC);
            }
            case ALLIGATOR -> {
                // the eyes raised on the top of the skull; teeth showing along the jaw's edge; nostrils at the tip
                for (int side : new int[]{ox + 1, ox + hw - 2}) { m.set(side, top, oz + snout + 1, c(0x3A4A22)); m.set(side, top, oz + snout + 2, c(0xC8A030)); }
                for (int z = 1; z < snout; z += 2) for (int side : new int[]{sx0, sx0 + snw - 1}) m.set(side, oy, oz + z, c(0xE8E4D4));
                m.set(sx0 + 1, oy + snh - 1, oz, c(0x1A1E10)); m.set(sx0 + snw - 2, oy + snh - 1, oz, c(0x1A1E10));
            }
            default -> { }
        }
        if (deer) {
            // a deer's neck: slender (narrower than the head), rising steeply from the shoulders, a pale throat under it
            int nc = coat.at("head", 1, 2, 2, hw, hh, hl);
            for (int z = 0; z < neckL + 2; z++) {
                int yTop = oy + hh - 1 - z * 2, yBot = Math.max(1, oy - z * (oy - 1) / (neckL + 1));
                for (int x = 1; x < hw - 1; x++) for (int y = yBot; y <= Math.max(yBot, yTop); y++)
                    m.set(ox + x, y, oz + snout + hl + z - 1, y <= yBot + 1 && z < neckL ? c(0xE4D8C4) : fur(nc & 0xFFFFFF, x, y, z, 0.07f));
            }
        } else if (horse) {
            // the neck: from the skull's back down and back to the shoulders
            int nc = coat.at("head", 0, 0, 0, hw, hh, hl);
            for (int z = 0; z < neckL + 1; z++) {
                int yBase = oy - z * (oy - 1) / (neckL + 1);
                for (int x = 0; x < hw; x++) for (int y = 0; y < hh; y++) m.set(ox + x, yBase + y, oz + snout + hl + z - 1, fur(nc & 0xFFFFFF, x, y, z, 0.08f));
            }
        }
        // pivot: the neck's base (the back of the head, low) - for a horse, the bottom of its neck
        float pz = horse ? oz + snout + hl + neckL - 0.5f : back - 0.5f, py = horse ? 1.5f : oy + hh * 0.35f;
        return new ItemModels.Model(m, ox + hw / 2f, py, pz);
    }

    /**
     * A dog's or a cat's tail by its kind: the hound's carried up and tipped white, the mastiff's short and thick,
     * the shepherd's long and bushy, the terrier's a short stub held up, the sighthound's long and thin; a cat's long
     * and slender, the longhair's a thick plume.
     */
    private static ItemModels.Model breedTail(Species s, int v, Coat coat) {
        int tc = coat.at("tail", 0, 0, 0, 1, 1, 1), tip = coat.at("tip", 0, 0, 0, 1, 1, 1);
        int breed = v % 5;
        VoxModel m;
        if (s == Species.CAT) {
            if (breed == 4) {
                int len = 9;
                m = new VoxModel(3, 3, len);
                for (int z = 0; z < len; z++) m.box(0, 0, z, 2, 2, z, z >= len - 1 ? tip : fur(tc & 0xFFFFFF, 0, 0, z, 0.18f));
                return new ItemModels.Model(m, 1.5f, 1.5f, 0.5f);
            }
            int len = breed == 3 ? 10 : 9;
            m = new VoxModel(2, 2, len);
            for (int z = 0; z < len; z++) m.box(0, 0, z, 0, 0, z, z >= len - 2 ? tip : fur(tc & 0xFFFFFF, 0, 0, z, 0.15f));
            return new ItemModels.Model(m, 0.5f, 0.5f, 0.5f);
        }
        switch (breed) {
            case 1 -> { m = new VoxModel(2, 2, 4); m.box(0, 0, 0, 1, 1, 3, tc); return new ItemModels.Model(m, 1, 1, 0.5f); }
            case 2 -> { m = new VoxModel(3, 3, 9); for (int z = 0; z < 9; z++) m.box(z < 2 ? 1 : 0, z < 2 ? 1 : 0, z, z < 2 ? 1 : 2, z < 2 ? 1 : 2, z, fur((z >= 7 ? tip : tc) & 0xFFFFFF, 0, 0, z, 0.15f)); return new ItemModels.Model(m, 1.5f, 1.5f, 0.5f); }
            case 3 -> { m = new VoxModel(2, 2, 3); m.box(0, 0, 0, 1, 1, 2, tc); return new ItemModels.Model(m, 1, 1, 0.5f); }
            case 4 -> { m = new VoxModel(1, 1, 9); m.box(0, 0, 0, 0, 0, 8, tc); return new ItemModels.Model(m, 0.5f, 0.5f, 0.5f); }
            default -> { m = new VoxModel(2, 2, 7); m.box(0, 0, 0, 1, 1, 5, tc); m.box(0, 0, 6, 1, 1, 6, tip); return new ItemModels.Model(m, 1, 1, 0.5f); }
        }
    }

    private static ItemModels.Model tail(Species s, Coat coat) {
        int tc = coat.at("tail", 0, 0, 0, 1, 1, 1), tip = coat.at("tip", 0, 0, 0, 1, 1, 1);
        VoxModel m;
        switch (s) {
            case FOX, WOLF, COYOTE -> {
                int len = s == Species.FOX ? 9 : 9, w = s == Species.FOX ? 4 : 3;
                m = new VoxModel(w + 1, 4, len + 1);
                for (int z = 0; z < len; z++) { float r = (float) Math.sin(Math.PI * (z + 1) / (len + 1)) * w / 2f + 0.6f; for (int x = 0; x <= w; x++) for (int y = 0; y < 4; y++) if (Math.hypot(x - w / 2f, y - 1.5f) <= r) m.set(x, y, z, z >= len - 2 ? tip : fur(tc & 0xFFFFFF, x, y, z, 0.15f)); }
                return new ItemModels.Model(m, w / 2f + 0.5f, 2, 0.5f);
            }
            case CAT, MOUNTAIN_LION -> {
                int len = s == Species.CAT ? 9 : 12;
                m = new VoxModel(2, 2, len);
                for (int z = 0; z < len; z++) m.box(0, 0, z, s == Species.CAT ? 0 : 1, s == Species.CAT ? 0 : 1, z, z >= len - 2 ? tip : fur(tc & 0xFFFFFF, 0, 0, z, 0.15f));
                return new ItemModels.Model(m, 0.5f, 0.5f, 0.5f);
            }
            case DOG -> { m = new VoxModel(2, 2, 6); m.box(0, 0, 0, 1, 1, 5, tc); m.box(0, 0, 5, 1, 1, 5, tip); return new ItemModels.Model(m, 1, 1, 0.5f); }
            case HORSE -> {
                m = new VoxModel(3, 3, 12);
                for (int z = 0; z < 12; z++) m.box(0, 0, z, 2, 2, z, fur(tip & 0xFFFFFF, 0, 0, z, 0.2f));
                return new ItemModels.Model(m, 1.5f, 1.5f, 0.5f);
            }
            case COW -> { m = new VoxModel(1, 1, 11); m.box(0, 0, 0, 0, 0, 8, tc); m = new VoxModel(3, 3, 11); m.box(1, 1, 0, 1, 1, 8, tc); m.box(0, 0, 8, 2, 2, 10, tip); return new ItemModels.Model(m, 1.5f, 1.5f, 0.5f); }
            case PIG -> {
                m = new VoxModel(3, 3, 4);
                int[][] curl = {{1, 1, 0}, {1, 2, 1}, {2, 2, 2}, {2, 1, 3}, {1, 0, 3}};
                for (int[] p : curl) m.set(p[0], p[1], p[2], tc);
                return new ItemModels.Model(m, 1.5f, 1, 0.5f);
            }
            case SHEEP -> { m = new VoxModel(4, 4, 4); m.sphere(2, 2, 2, 2, tc); return new ItemModels.Model(m, 2, 2, 1); }
            case BROWN_BEAR -> { m = new VoxModel(3, 3, 3); m.box(0, 0, 0, 2, 2, 2, tc); return new ItemModels.Model(m, 1.5f, 1.5f, 0.5f); }
            case DEER -> {
                // the short flag of a tail: brown above, white beneath (raised when it bolts)
                m = new VoxModel(3, 2, 4);
                m.box(0, 1, 0, 2, 1, 3, tc); m.box(0, 0, 0, 2, 0, 3, tip);
                return new ItemModels.Model(m, 1.5f, 1.5f, 0.5f);
            }
            case GOAT -> { m = new VoxModel(2, 3, 2); m.box(0, 0, 0, 1, 1, 1, tc); m.box(0, 2, 1, 1, 2, 1, tip); return new ItemModels.Model(m, 1, 1, 0.5f); }
            case MOOSE -> { m = new VoxModel(2, 2, 3); m.box(0, 0, 0, 1, 1, 2, tc); return new ItemModels.Model(m, 1, 1.5f, 0.5f); }
            case BISON -> {
                // a thin tail with a dark tuft at its end
                m = new VoxModel(3, 3, 9);
                for (int z = 0; z < 6; z++) m.set(1, 1, z, tc);
                m.box(0, 0, 6, 2, 2, 8, tip);
                return new ItemModels.Model(m, 1.5f, 1.5f, 0.5f);
            }
            case ALLIGATOR -> {
                // the great tail: as broad as the hips where it starts, flattened side to side as it tapers, a row of scutes
                // along each side of its top that close into one ridge toward the tip
                int len = 24;
                m = new VoxModel(9, 7, len);
                for (int z = 0; z < len; z++) {
                    float t = z / (float) len, hw2 = 4.2f * (1 - t * 0.85f), hh2 = 2.6f * (1 - t * 0.6f);
                    for (int x = 0; x < 9; x++) for (int y = 0; y < 6; y++) {
                        float dx = (x + 0.5f - 4.5f) / Math.max(0.6f, hw2), dy = (y + 0.5f - 2.2f) / Math.max(0.6f, hh2);
                        if (dx * dx + dy * dy > 1) continue;
                        m.set(x, y, z, coat.at(y < 1 ? "belly" : "body", x, y, z, 9, 6, len));
                    }
                    if (z % 2 == 0 && z < len - 2) {
                        int ty = Math.min(6, Math.round(2.2f + hh2));
                        if (z < len * 0.5f) { m.set(3, ty, z, coat.at("scute", 3, 0, z, 9, 1, len)); m.set(5, ty, z, coat.at("scute", 5, 0, z, 9, 1, len)); }
                        else m.set(4, ty, z, coat.at("scute", 4, 0, z, 9, 1, len));
                    }
                }
                return new ItemModels.Model(m, 4.5f, 2.6f, 0.5f);
            }
            default -> { m = new VoxModel(3, 3, 3); m.sphere(1.5f, 1.5f, 1.5f, 1.6f, tc); return new ItemModels.Model(m, 1.5f, 1.5f, 0.5f); }
        }
    }

    // ------------------------------------------------------------------ (0.5.0) the snake
    /**
     * The snake: no legs, a body of segments that winds behind the head (Gfx lays them out along a travelling wave, or
     * coils them at rest), each a little slimmer toward the tail; a flat, wedge-shaped head with eyes at its sides and a
     * forked tongue that flickers out. Three coats: a banded snake, an olive grass snake, a diamond-backed viper.
     */
    private static Figure serpent(int v) {
        Figure f = new Figure();
        f.serpent = true;
        int n = 16, seg = 3;
        f.segments = new ItemModels.Model[n];
        int base = v == 0 ? 0x4A3A28 : v == 1 ? 0x5A6A2E : 0x8A7450, belly = v == 1 ? 0xD8D0A0 : 0xD8C8A0, mark = v == 0 ? 0xD8C890 : v == 1 ? 0x2E3A18 : 0x3A2A1A;
        for (int i = 0; i < n; i++) {
            float t = i / (float) (n - 1);
            int w = Math.max(1, Math.round(5 - t * 3.6f)), h = Math.max(1, Math.round(4 - t * 2.4f));
            VoxModel sm = new VoxModel(w, h, seg);
            for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) for (int z = 0; z < seg; z++) {
                boolean edge = (x == 0 || x == w - 1) && (y == 0 || y == h - 1) && w > 2 && h > 2;
                if (edge) continue;
                int col;
                if (y == 0 && h > 1) col = belly;
                else if (v == 0) col = (i * seg + z) % 6 < 2 ? mark : base;
                else if (v == 1) col = (x == w / 2 && y == h - 1) ? mark : base;
                else col = Math.abs(x - w / 2) + Math.abs(((i * seg + z) % 6) - 3) <= 2 && y >= h - 2 ? mark : base;
                sm.set(x, y, z, fur(col, x + i * 7, y, z, 0.08f));
            }
            f.segments[i] = new ItemModels.Model(sm, w / 2f, 0, 0);
        }
        f.segLen = seg;
        VoxModel h = new VoxModel(5, 3, 6);
        for (int x = 0; x < 5; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 6; z++) {
            float wz = z < 2 ? 1.0f + z * 0.7f : 2.5f;
            if (Math.abs(x + 0.5f - 2.5f) > wz || y == 2 && (z < 1 || x == 0 || x == 4)) continue;
            h.set(x, y, z, fur(y == 0 ? belly : base, x, y, z, 0.06f));
        }
        h.set(0, 1, 2, c(0x141010)); h.set(4, 1, 2, c(0x141010)); h.set(0, 1, 3, c(0xB8A030)); h.set(4, 1, 3, c(0xB8A030));
        f.head = new ItemModels.Model(h, 2.5f, 0, 5.5f);
        f.headClosed = f.head;
        VoxModel tg = new VoxModel(3, 1, 4);
        tg.set(1, 0, 0, c(0xB82838)); tg.set(1, 0, 1, c(0xB82838)); tg.set(0, 0, 2, c(0xB82838)); tg.set(2, 0, 2, c(0xB82838)); tg.set(0, 0, 3, c(0xA02030)); tg.set(2, 0, 3, c(0xA02030));
        f.tongue = new ItemModels.Model(tg, 1.5f, 0, 0);
        f.bw = 5; f.bh = 4; f.bl = n * seg; f.legH = 0; f.legW = 1; f.bodyY = 0;
        f.legF = new float[]{0, 0, 0}; f.legB = new float[]{0, 0, 0}; f.neck = new float[]{0, 0, 0}; f.tailAt = new float[]{0, 0, 0};
        return f;
    }


    // ------------------------------------------------------------------ the rabbit: a hopper
    private static Figure hopper(Species s, int v) {
        Coat coat = (part, x, y, z, sx, sy, sz) -> {
            if (part.equals("tail") || part.equals("tip")) return c(0xF4F0E8);
            if (part.equals("ear")) return c(0xA88A70);
            boolean belly = part.equals("body") && y < 2 || part.equals("snout") && y == 0;
            return belly ? fur(0xE8DCCC, x, y, z, 0.06f) : fur(0x9A7A5C, x, y, z, 0.12f);
        };
        Figure f = new Figure();
        f.hopper = true;
        f.bw = 5; f.bh = 5; f.bl = 7; f.legH = 3; f.legW = 2;
        f.bodyY = 3 + 2.5f - 0.5f;
        VoxModel b = new VoxModel(5, 6, 8);
        b.sphere(2.5f, 3, 4.6f, 3.1f, 1); b.sphere(2.5f, 3.4f, 2.4f, 2.4f, 1);
        for (int x = 0; x < 5; x++) for (int y = 0; y < 6; y++) for (int z = 0; z < 8; z++) if (b.get(x, y, z) != 0) b.set(x, y, z, coat.at("body", x, y, z, 5, 6, 8));
        f.body = new ItemModels.Model(b, 2.5f, 3, 4);
        VoxModel fl = new VoxModel(1, 3, 2); fl.box(0, 0, 0, 0, 2, 1, coat.at("legF", 0, 1, 0, 1, 3, 2));
        f.legFront = new ItemModels.Model(fl, 0.5f, 3, 1);
        VoxModel hl = new VoxModel(2, 3, 5); hl.box(0, 0, 0, 1, 1, 4, coat.at("legB", 0, 2, 0, 2, 3, 5)); hl.box(0, 2, 2, 1, 2, 4, coat.at("legB", 0, 2, 0, 2, 3, 5));
        f.legBack = new ItemModels.Model(hl, 1, 3, 3);
        f.legF = new float[]{1.2f, -2, -2.5f};
        f.legB = new float[]{1.6f, -1.5f, 1.8f};
        VoxModel h = new VoxModel(4, 10, 5);
        h.box(0, 0, 1, 3, 3, 4, 1);
        for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) for (int z = 1; z < 5; z++) h.set(x, y, z, coat.at("head", x, y, z, 4, 4, 4));
        h.box(1, 0, 0, 2, 1, 0, coat.at("snout", 0, 1, 0, 2, 2, 1)); h.set(1, 1, 0, c(0xD89090)); h.set(2, 1, 0, c(0xD89090));
        h.set(0, 2, 2, c(0x141010)); h.set(3, 2, 2, c(0x141010));
        for (int y = 4; y < 10; y++) { h.set(0, y, 3, y > 5 ? c(0xD8B0A0) : c(0x9A7A5C)); h.set(3, y, 3, y > 5 ? c(0xD8B0A0) : c(0x9A7A5C)); h.set(0, y, 4, c(0x8A6A4E)); h.set(3, y, 4, c(0x8A6A4E)); }
        f.head = new ItemModels.Model(h, 2, 1, 4.5f);
        f.headClosed = closeEyes(f.head, 2, 2, 0, 3);
        f.neck = new float[]{0, 2, -3};
        VoxModel t = new VoxModel(2, 2, 2); t.box(0, 0, 0, 1, 1, 1, c(0xF4F0E8));
        f.tail = new ItemModels.Model(t, 1, 1, 0.5f);
        f.tailAt = new float[]{0, 1, 4};
        return f;
    }

    // ------------------------------------------------------------------ birds
    private static Figure bird(Species s, int v) {
        boolean duck = s == Species.DUCK;
        Figure f = new Figure();
        f.bird = true;
        int body, belly, wingC, headC, beak = duck ? 0xE8A030 : 0xE8C040, legC = duck ? 0xE88A30 : 0xE8B840;
        if (duck) {
            if (v == 0) { body = 0x8A8A86; belly = 0x7A5A44; wingC = 0x6A6A68; headC = 0x1E5A2E; }       // a mallard drake
            else { body = 0x8A6A4A; belly = 0x9A7A58; wingC = 0x6A503A; headC = 0x7A5A3E; }             // a brown duck
        } else {
            if (v == 0) { body = 0xF0ECE4; belly = 0xE8E2D8; wingC = 0xE2DCD0; headC = 0xF0ECE4; }       // white
            else if (v == 1) { body = 0xA8642E; belly = 0x8A4A22; wingC = 0x7A4220; headC = 0xC07838; }  // red-brown
            else { body = 0x2A2A2C; belly = 0x343438; wingC = 0x1E2A28; headC = 0x2A2A2C; }             // black
        }
        f.bw = 5; f.bh = 6; f.bl = duck ? 9 : 7; f.legH = duck ? 3 : 4; f.legW = 1;
        f.bodyY = f.legH + 2.5f;
        int bl = (int) f.bl;
        VoxModel b = new VoxModel(5, 7, bl + 3);
        for (int x = 0; x < 5; x++) for (int y = 0; y < 7; y++) for (int z = 0; z < bl + 3; z++) {
            float dx = (x - 2) / 2.6f, dy = (y - 3) / 3.2f, dz = (z - bl / 2f) / (bl / 2f + 0.4f);
            if (dx * dx + dy * dy + dz * dz > 1) continue;
            b.set(x, y, z, y < 3 ? fur(belly, x, y, z, 0.08f) : fur(body, x, y, z, 0.08f));
        }
        // the tail: a chicken's raised fan, a duck's short flat point (with the drake's curl)
        for (int i = 0; i < (duck ? 2 : 4); i++) for (int x = 1; x < 4; x++) b.set(x, duck ? 4 + i / 2 : 4 + i, bl + (duck ? i : i / 2), fur(duck && v == 0 ? 0x2A2A2A : wingC, x, i, 0, 0.1f));
        if (duck && v == 0) b.set(2, 6, bl + 1, c(0x1A1A1A));
        f.body = new ItemModels.Model(b, 2.5f, 3, bl / 2f);
        // legs: thin, with the foot forward
        VoxModel l = new VoxModel(1, (int) f.legH + 1, 3);
        for (int y = 1; y <= f.legH; y++) l.set(0, y, 1, c(legC));
        l.box(0, 0, 0, 0, 0, 2, c(legC));
        f.legFront = new ItemModels.Model(l, 0.5f, f.legH + 1, 1.5f);
        f.legBack = f.legFront;
        f.legF = new float[]{1, -2.2f, 0.5f};
        f.legB = f.legF;
        // the head on its neck: comb and wattle, or the duck's flat bill
        // a small head (a third of the body's width) on a short neck as thick as the head
        VoxModel h = new VoxModel(3, 8, 7);
        int sk0 = duck ? 2 : 2, sk1 = duck ? 5 : 4;
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) for (int z = sk1 - 1; z <= sk1; z++)
            h.set(x, y, z, fur(duck && y < 2 ? (v == 0 && y == 1 ? 0xF0F0EC : body) : headC, x, y, z, 0.06f));   // the neck (a drake's white collar)
        for (int x = 0; x < 3; x++) for (int y = 3; y < 6; y++) for (int z = sk0; z <= sk1; z++) h.set(x, y, z, fur(headC, x, y, z, duck ? 0.12f : 0.05f));
        h.set(0, 4, sk0 + 1, c(0x101010)); h.set(2, 4, sk0 + 1, c(0x101010));
        if (duck) { h.box(0, 3, 0, 2, 3, 1, c(beak)); h.box(1, 4, 0, 1, 4, 1, c(beak)); }
        else {
            h.set(1, 4, 1, c(beak)); h.set(1, 3, 1, c(Tex.shade(beak, 0.85f)));
            for (int z = sk0; z <= sk1; z++) h.set(1, 6 + (z % 2 == 0 ? 0 : 1) - (z == sk1 ? 1 : 0), z, c(0xD02A28));   // the comb
            h.set(1, 2, sk0, c(0xD02A28)); h.set(1, 1, sk0, c(0xC02424));                                              // the wattle
        }
        f.head = new ItemModels.Model(h, 1.5f, 0.5f, sk1 + 0.5f);
        f.headClosed = closeEyes(f.head, 4, sk0 + 1, 0, 2);
        f.neck = new float[]{0, 2, -bl / 2f + 1.2f};
        // wings: a flat panel each side, pivoting at the shoulder
        VoxModel w = new VoxModel(1, 4, bl - 2);
        for (int y = 0; y < 4; y++) for (int z = 0; z < bl - 2; z++) if (y + z / 2 < 6) w.set(0, y, z, fur(z > bl - 5 ? Tex.shade(wingC, 0.8f) : wingC, 0, y, z, 0.1f));
        if (duck && v == 0) for (int z = 3; z < 5; z++) w.set(0, 1, z, c(0x3A4AA8));   // the speculum
        f.wing = new ItemModels.Model(w, 0.5f, 3.5f, 0.5f);
        f.wingAt = new float[]{2.4f, 1.5f, -bl / 2f + 1.5f};
        f.tail = null;
        f.tailAt = new float[]{0, 0, 0};
        return f;
    }

    /**
     * the birds that fly, on the same rig as the farm's (a body,
     * a head on its neck, two legs, two wings that the rig spreads and beats in flight, and the ragdoll's parts): a crow
     * all glossy black with a heavy black bill and a fanned tail; a pigeon blue-grey with dark wing bars and a green and
     * purple sheen down its neck; a vulture dark brown and broad-winged, a pale ruff at the base of a long bare neck and a
     * bald pink-grey head with a hooked ivory bill. The wings are long panels, layered at the trailing edge, the vulture's
     * with its primaries fingered at the tip.
     */
    private static Figure wildBird(Species s, int v) {
        Figure f = new Figure();
        f.bird = true;
        boolean crow = s == Species.CROW, pigeon = s == Species.PIGEON, vulture = s == Species.VULTURE;
        int body = crow ? 0x16161C : pigeon ? (v % 2 == 0 ? 0x8A929E : 0x7A808A) : 0x3A2A22;
        int belly = crow ? 0x1E1E26 : pigeon ? 0x9AA2AE : 0x2E221C;
        int wingC = crow ? 0x121218 : pigeon ? 0x7E8692 : 0x2A1E18;
        int headC = crow ? 0x141418 : pigeon ? 0x6E7684 : 0xC89A94;
        int beak = crow ? 0x18181A : pigeon ? 0x3A3434 : 0xE6DCC0, legC = crow ? 0x202024 : pigeon ? 0xC04A54 : 0x8A8A80;
        f.bw = vulture ? 8 : 5; f.bh = vulture ? 8 : 5; f.bl = vulture ? 12 : crow ? 8 : 7; f.legH = vulture ? 4 : crow ? 3 : 2; f.legW = 1;
        f.bodyY = f.legH + f.bh / 2f;
        int bw = (int) f.bw, bh = (int) f.bh, bl = (int) f.bl;
        VoxModel b = new VoxModel(bw, bh + 1, bl + 5);
        for (int x = 0; x < bw; x++) for (int y = 0; y < bh; y++) for (int z = 0; z < bl + 2; z++) {
            float dx = (x - (bw - 1) / 2f) / (bw / 2f + 0.1f), dy = (y - (bh - 1) / 2f) / (bh / 2f + 0.2f), dz = (z - bl / 2f) / (bl / 2f + 0.4f);
            if (dx * dx + dy * dy + dz * dz > 1) continue;
            b.set(x, y, z, y < bh / 2 - 1 ? fur(belly, x, y, z, 0.07f) : fur(body, x, y, z, 0.07f));
        }
        // the tail: a crow's fan, a pigeon's dark-banded square, a vulture's short broad wedge
        int tl = vulture ? 4 : crow ? 4 : 3;
        for (int z = 0; z < tl; z++) for (int x = 1; x < bw - 1; x++) {
            int c = pigeon && z == tl - 1 ? 0x2E3038 : wingC;
            b.set(x, bh / 2 + (crow ? 0 : 0), bl + z, fur(c, x, z, 0, 0.08f));
            if (crow && z == tl - 1) { b.set(0, bh / 2, bl + z, c(wingC)); b.set(bw - 1, bh / 2, bl + z, c(wingC)); }
        }
        f.body = new ItemModels.Model(b, (bw - 1) / 2f + 0.5f, bh / 2f, bl / 2f);
        // legs: thin, the foot's toes forward
        VoxModel l = new VoxModel(1, (int) f.legH + 1, 3);
        for (int y = 1; y <= f.legH; y++) l.set(0, y, 1, c(legC));
        l.box(0, 0, 0, 0, 0, 2, c(legC));
        f.legFront = new ItemModels.Model(l, 0.5f, f.legH + 1, 1.5f);
        f.legBack = f.legFront;
        f.legF = new float[]{bw / 2f - 1.5f, -bh / 2f + 0.5f, 0.5f};
        f.legB = f.legF;
        // the head on its neck
        int hw = vulture ? 4 : 3, neckLen = vulture ? 5 : 2;
        VoxModel h = new VoxModel(hw, neckLen + 6, 8);
        int z0 = 2, z1 = 4;
        for (int y = 0; y < neckLen; y++) for (int x = 0; x < hw; x++) for (int z = z1 - 1; z <= z1; z++) {
            int c = vulture ? (y < 2 ? 0xE8E0D0 : 0xB08884) : pigeon ? ((x + y) % 2 == 0 ? 0x4A8A6A : 0x7A4A8A) : body;   // the ruff, the bare neck; the pigeon's sheen
            h.set(x, y, z, fur(c, x, y, z, 0.06f));
        }
        for (int x = 0; x < hw; x++) for (int y = neckLen; y < neckLen + 3; y++) for (int z = z0; z <= z1; z++) h.set(x, y, z, fur(headC, x, y, z, 0.05f));
        h.set(0, neckLen + 2, z0 + 1, c(0x0C0C0C)); h.set(hw - 1, neckLen + 2, z0 + 1, c(0x0C0C0C));
        int mid = hw / 2;
        if (crow) { h.box(mid, neckLen + 1, 0, mid, neckLen + 2, 1, c(beak)); h.set(mid, neckLen + 1, z0 - 1, c(beak)); }
        else if (pigeon) { h.set(mid, neckLen + 1, 1, c(beak)); h.set(mid, neckLen + 2, z0 - 1, c(0xE8E4E0)); }
        else { h.box(mid - 1, neckLen + 1, 0, mid, neckLen + 2, 1, c(beak)); h.set(mid, neckLen, 0, c(Tex.shade(beak, 0.8f))); }
        f.head = new ItemModels.Model(h, hw / 2f, 0.5f, z1 + 0.5f);
        f.headClosed = closeEyes(f.head, neckLen + 2, z0 + 1, 0, hw - 1);
        f.neck = new float[]{0, bh / 2f - 1, -bl / 2f + 1.2f};
        // the wings: long panels along the body at rest (spread and beaten by the rig in flight), layered at the trailing
        // edge; a vulture's broad, its primaries fingered
        int wl = bl + (vulture ? 6 : 3), wd = vulture ? 6 : 4;
        VoxModel w = new VoxModel(1, wd, wl);
        for (int y = 0; y < wd; y++) for (int z = 0; z < wl; z++) {
            if (y + z / 3 > wd + 2) continue;
            if (vulture && z > wl - 4 && y % 2 == 1) continue;   // the fingered primaries
            int c = z > wl - 5 ? Tex.shade(wingC, 0.75f) : y == 0 ? Tex.shade(wingC, 1.15f) : wingC;
            if (pigeon && (z == 4 || z == 6) && y < 2) c = 0x2E3038;   // the wing bars
            w.set(0, y, z, fur(c, 0, y, z, 0.08f));
        }
        f.wing = new ItemModels.Model(w, 0.5f, wd - 0.5f, 0.5f);
        f.wingAt = new float[]{bw / 2f, bh / 2f - 0.5f, -bl / 2f + 1.5f};
        f.tail = null;
        f.tailAt = new float[]{0, 0, 0};
        return f;
    }

    private static ItemModels.Model closeEyes(ItemModels.Model head, int eyeY, int eyeZ, int... eyeX) {
        VoxModel original = head.vox(), closed = new VoxModel(original.sx, original.sy, original.sz);
        for (int x = 0; x < original.sx; x++) for (int y = 0; y < original.sy; y++) for (int z = 0; z < original.sz; z++) closed.set(x, y, z, original.get(x, y, z));
        for (int x : eyeX) {
            int coat = original.get(x, eyeY, eyeZ + 1);
            if (coat == 0) coat = original.get(x, eyeY + 1, eyeZ);
            closed.set(x, eyeY, eyeZ, c(Tex.shade(coat & 0xFFFFFF, 0.85f)));
        }
        return new ItemModels.Model(closed, head.gx(), head.gy(), head.gz());
    }

    // ------------------------------------------------------------------ coats
    private static Coat cowCoat(int v) {
        int base = v == 1 ? 0x6A4026 : v == 2 ? 0x2A2420 : 0xF2EEE6, patch = v == 0 ? 0x221E1C : v == 1 ? 0xF0EAE0 : 0xF2EEE6;
        return (part, x, y, z, sx, sy, sz) -> {
            switch (part) {
                case "snout": return y == sy - 1 ? c(0xE4A8A0) : fur(0xE8D8CC, x, y, z, 0.05f);
                case "ear": return c(base == 0xF2EEE6 ? 0x2A2420 : base);
                case "tail": return c(base);
                case "tip": return c(0x2A2420);
                default: { }
            }
            int h = ((x / 4) * 31 + (y / 3) * 17 + (z / 5) * 13 + v * 7) % 7;
            boolean spot = v != 2 && (h == 0 || h == 3) && !(part.equals("legF") || part.equals("legB")) || (part.startsWith("leg") && v == 1 && y < 5);
            if (v == 2 && part.equals("head") && x > 1 && x < sx - 2 && y > 1) spot = true;   // a black cow's white face
            return fur(spot ? patch : base, x, y, z, 0.07f);
        };
    }

    private static Coat sheepCoat(int v) {
        int wool = v == 0 ? 0xEDE8DA : 0x5A4E44, face = 0x2A2420;
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "body" -> fur(wool, x, y, z, 0.18f);
            case "head", "snout", "ear" -> fur(face, x, y, z, 0.1f);
            case "legF", "legB" -> fur(y > sy - 3 ? wool : face, x, y, z, 0.1f);
            default -> c(wool);
        };
    }

    private static Coat pigCoat(int v) {
        int skin = v == 0 ? 0xE8A8A0 : 0x3A3236;
        return (part, x, y, z, sx, sy, sz) -> {
            if (v == 1 && part.equals("body") && z > sz / 3 && z < sz * 2 / 3) return fur(0xE8A8A0, x, y, z, 0.05f);   // a saddleback's band
            return fur(skin, x, y, z, 0.06f);
        };
    }

    /** The long-necked, hoofed build (a horse - and a deer, lighter). */
    static boolean horseLike(Species s) { return s == Species.HORSE || s == Species.DEER; }

    /**
     * A deer's coat by its variant (set from the animal at birth: 0 a doe, 1 a buck, 2 a
     * fawn): warm red-brown above, a paler fawn flank, the belly, throat, the inside of the ears and the underside of the
     * tail white, a dark muzzle; a buck is darker over the shoulders; a fawn is dappled with white spots down its back.
     */
    private static Coat deerCoat(int v) {
        int back = v == 1 ? 0x7A5030 : 0x9A6A40, flank = v == 1 ? 0x9A6A40 : 0xB4844E, belly = 0xEEE6D8;
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "body" -> {
                if (y < 2) yield fur(belly, x, y, z, 0.05f);
                // the white rump patch round the tail
                if (z >= sz - 2 && y >= sy * 0.3f && y < sy - 1 && x > 0 && x < sx - 1) yield fur(0xF2ECE0, x, y, z, 0.04f);
                boolean spot = v == 2 && y >= sy - 3 && (x * 7 + z * 13 + y * 3) % 9 == 0 && x > 0 && x < sx - 1;
                yield spot ? c(0xF4EEE2) : fur(y > sy * 0.6f ? back : flank, x, y, z, 0.07f);
            }
            case "head" -> fur(y == 0 && z >= 1 && z < 3 && x > 0 && x < sx - 1 ? belly : flank, x, y, z, 0.06f);   // a pale throat patch (the neck takes the flank)
            case "snout" -> fur(y >= sy - 1 ? 0x2A2420 : Tex.shade(flank, 0.9f), x, y, z, 0.05f);
            case "ear" -> c(Tex.shade(flank, 0.92f));
            case "legF", "legB" -> fur(Tex.shade(flank, 0.9f), x, y, z, 0.06f);
            case "tail" -> c(back);
            case "tip" -> c(belly);
            default -> fur(flank, x, y, z, 0.06f);
        };
    }



    private static Coat horseCoat(int v) {
        int coat = v == 0 ? 0x7A4A26 : v == 1 ? 0x2E2420 : 0xC8C0B4, mane = v == 2 ? 0x8A8278 : 0x1E1814;
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "mane", "tip", "tail" -> c(mane);
            case "ear" -> c(Tex.shade(coat, 0.85f));
            case "snout" -> fur(v == 2 ? 0x8A8278 : Tex.shade(coat, 0.8f), x, y, z, 0.05f);
            case "legF", "legB" -> fur(y < 4 && v == 0 ? 0x1E1814 : coat, x, y, z, 0.06f);
            case "head" -> fur(v == 0 && x > 1 && x < sx - 2 && y > sy - 3 ? 0xF0EAE0 : coat, x, y, z, 0.06f);   // a blaze
            default -> fur(coat, x, y, z, 0.06f);
        };
    }

    /** The five dogs' coats: a tricolour hound, a fawn mastiff with a black mask, a black-and-tan shepherd, a white
     * terrier with tan patches, a grey sighthound brindled darker. */
    private static Coat dogCoat(int v) {
        int breed = v % 5;
        return (part, x, y, z, sx, sy, sz) -> switch (breed) {
            case 1 -> switch (part) {   // the mastiff: fawn, the muzzle and ears black
                case "snout", "ear" -> fur(0x221C18, x, y, z, 0.05f);
                case "tip", "tail" -> c(0xC69A62);
                case "head" -> fur(z < 2 ? 0x2E2620 : 0xC69A62, x, y, z, 0.08f);
                case "body" -> fur(y < 2 ? 0xD8B488 : 0xC69A62, x, y, z, 0.08f);
                default -> fur(0xC69A62, x, y, z, 0.08f);
            };
            case 2 -> switch (part) {   // the shepherd: tan, a black saddle and a dark muzzle
                case "snout" -> fur(0x2A2420, x, y, z, 0.06f);
                case "ear" -> c(0x2A2420);
                case "tip" -> c(0x2A2420);
                case "tail" -> c(0x3A2E26);
                case "body" -> fur(y >= sy - 3 && z > 1 && z < sz - 1 ? 0x2A2420 : 0xB07A3E, x, y, z, 0.1f);
                case "head" -> fur(y >= sy - 2 ? 0x3A2E26 : 0xB07A3E, x, y, z, 0.08f);
                default -> fur(y > sy * 0.6f ? 0xA06E36 : 0xC08A4C, x, y, z, 0.08f);
            };
            case 3 -> switch (part) {   // the terrier: white and wiry, tan patches on the head and the back
                case "ear", "tip" -> c(0xA8743E);
                case "tail" -> c(0xF0EAE0);
                case "head" -> fur((x + z) % 5 < 2 && y > 1 ? 0xA8743E : 0xF0EAE0, x, y, z, 0.16f);
                case "body" -> fur(y > sy - 3 && z > sz / 3 && z < sz - 2 ? 0xA8743E : 0xF0EAE0, x, y, z, 0.18f);
                default -> fur(0xF0EAE0, x, y, z, 0.16f);
            };
            case 4 -> switch (part) {   // the sighthound: grey, finely brindled, pale beneath
                case "snout" -> fur(0x7A7672, x, y, z, 0.06f);
                case "ear" -> c(0x5A5654);
                case "tip", "tail" -> c(0x6E6A66);
                case "body" -> fur(y < 2 ? 0xC8C2BA : ((x + z * 3) % 4 == 0 ? 0x5E5A56 : 0x86827C), x, y, z, 0.08f);
                default -> fur(0x86827C, x, y, z, 0.08f);
            };
            default -> switch (part) {  // the hound: tricolour - tan, a black saddle, white legs, chest and tail tip
                case "snout" -> fur(0xF0E6D4, x, y, z, 0.05f);
                case "ear" -> c(0x8A5428);
                case "tip" -> c(0xF6F0E6);
                case "tail" -> c(0x2A2420);
                case "body" -> fur(y < sy / 3 || z < 3 && y < sy - 2 ? 0xF0E6D4 : y >= sy - 3 && z > 2 && z < sz - 2 ? 0x2A2420 : 0xA06A34, x, y, z, 0.1f);
                case "legF", "legB" -> fur(y < 3 ? 0xF0E6D4 : 0xA06A34, x, y, z, 0.1f);
                default -> fur(0xA06A34, x, y, z, 0.08f);
            };
        };
    }

    /** The five cats' coats: a ginger tabby, all black, a black-and-white tuxedo, cream with dark points, a grey longhair. */
    private static Coat catCoat(int v) {
        int breed = v % 5;
        return (part, x, y, z, sx, sy, sz) -> {
            switch (breed) {
                case 1 -> { return part.equals("snout") && y == 0 ? fur(0x3A3434, x, y, z, 0.06f) : fur(0x221E1E, x, y, z, 0.06f); }
                case 2 -> {
                    boolean white = part.equals("snout") || part.equals("body") && (y < 2 || z < 2 && y < sy - 1) || (part.equals("legF") || part.equals("legB")) && y < 2 || part.equals("tip");
                    return fur(white ? 0xF2EEE8 : 0x1E1C1C, x, y, z, 0.06f);
                }
                case 3 -> {
                    boolean point = part.equals("ear") || part.equals("snout") || part.equals("tail") || part.equals("tip") || (part.equals("legF") || part.equals("legB")) && y < 3 || part.equals("head") && z < 2;
                    return fur(point ? 0x4A3428 : part.equals("body") && y < 2 ? 0xF4ECDC : 0xE6D8BE, x, y, z, 0.05f);
                }
                case 4 -> {
                    if (part.equals("tip")) return c(0xA4A09C);
                    boolean belly = part.equals("body") && y < 2 || part.equals("snout");
                    return fur(belly ? 0xC8C4C0 : 0x7C7876, x, y, z, 0.2f);
                }
                default -> {
                    if (part.equals("ear")) return c(Tex.shade(0xD88A40, 0.85f));
                    if (part.equals("tip")) return c(Tex.shade(0xD88A40, 0.6f));
                    if (part.equals("tail")) return c(0xD88A40);
                    boolean stripe = (z % 3 == 0) && y > sy / 3;
                    boolean white = part.equals("snout") || part.equals("body") && y < 2;
                    return fur(white ? 0xF0E8DC : stripe ? Tex.shade(0xD88A40, 0.68f) : 0xD88A40, x, y, z, 0.08f);
                }
            }
        };
    }

    private static Coat foxCoat() {
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "snout" -> fur(y < sy - 1 ? 0xF4EEE4 : 0xD86A28, x, y, z, 0.05f);
            case "ear" -> c(0x2A1E18);
            case "tip" -> c(0xF6F2EA);
            case "tail" -> c(0xD06A26);
            case "legF", "legB" -> fur(y < sy * 0.6f ? 0x221A16 : 0xC85E22, x, y, z, 0.06f);
            case "body" -> fur(y < 2 && z < sz / 2 ? 0xF4EEE4 : 0xD06A26, x, y, z, 0.12f);
            default -> fur(0xD06A26, x, y, z, 0.1f);
        };
    }

    private static Coat coyoteCoat() {
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "snout" -> fur(0xD8C0A0, x, y, z, 0.06f);
            case "ear" -> c(0x9A7A58);
            case "tip" -> c(0x2A2420);
            case "tail" -> c(0xA08868);
            case "body" -> fur(y < 2 ? 0xE0D0B8 : y > sy - 2 ? 0x7A6A58 : 0xA88C6C, x, y, z, 0.15f);
            default -> fur(0xA88C6C, x, y, z, 0.12f);
        };
    }

    private static Coat wolfCoat() {
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "snout" -> fur(0xD8D4CC, x, y, z, 0.06f);
            case "ear" -> c(0x4A4844);
            case "tip" -> c(0x2A2826);
            case "tail" -> c(0x7A7670);
            case "body" -> fur(y < 2 ? 0xD8D4CC : y > sy - 3 ? 0x4E4C48 : 0x8A8680, x, y, z, 0.16f);
            case "head" -> fur(y < 2 ? 0xD8D4CC : 0x6A6660, x, y, z, 0.12f);
            default -> fur(0x8A8680, x, y, z, 0.12f);
        };
    }

    private static Coat lionCoat() {
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "snout" -> fur(y == 0 ? 0xF0E8DC : 0xE8D8C0, x, y, z, 0.05f);
            case "ear" -> c(0x4A3424);
            case "tip" -> c(0x2A1E18);
            case "tail" -> c(0xB08858);
            case "body" -> fur(y < 2 ? 0xE8DCC8 : 0xB8905E, x, y, z, 0.08f);
            default -> fur(0xB08858, x, y, z, 0.08f);
        };
    }


    private static Coat bearCoat() {
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "snout" -> fur(0x8A6A4A, x, y, z, 0.08f);
            case "ear" -> c(0x3A2818);
            default -> fur(y > sy - 3 && part.equals("body") ? 0x6A4A2C : 0x523620, x, y, z, 0.18f);
        };
    }

    // ------------------------------------------------------------------ (0.5.0) the new animals' coats
    /** A goat's coat: 0 a white goat, 1 a brown-and-black hill goat, 2 a pied one; horns grey, a beard darker. */
    private static Coat goatCoat(int v) {
        int main = v == 0 ? 0xE8E2D4 : v == 1 ? 0x6A4A30 : 0xE0D8C8, patch = v == 1 ? 0x2A2420 : 0x4A3A2C;
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "horn" -> c(0x8A8478);
            case "beard" -> c(v == 0 ? 0xD8D0C0 : 0x2A2420);
            case "snout" -> fur(y >= sy - 1 ? 0x2A2420 : Tex.shade(main, 0.95f), x, y, z, 0.05f);
            case "ear" -> c(Tex.shade(main, 0.9f));
            case "tip", "tail" -> c(Tex.shade(main, 0.85f));
            case "legF", "legB" -> fur(v == 1 ? patch : main, x, y, z, 0.08f);
            default -> {
                boolean pied = v == 2 && ((x / 3 + z / 4 + y / 3) % 3 == 0);
                boolean stripe = v == 1 && part.equals("body") && x == sx / 2 && y >= sy - 2;
                yield fur(pied || stripe ? patch : main, x, y, z, 0.1f);
            }
        };
    }
    /** A moose's coat: near-black over the back and hump, browner on the flanks, pale grey-brown legs; the bell dark. */
    private static Coat mooseCoat(int v) {
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "snout" -> fur(0x4A3626, x, y, z, 0.06f);
            case "ear" -> c(0x3A2A1E);
            case "bell" -> c(0x2A1E16);
            case "legF", "legB" -> fur(y < sy * 0.6f ? 0xA8988A : 0x5A4636, x, y, z, 0.07f);
            case "tail", "tip" -> c(0x3A2A1E);
            default -> fur(y > sy * 0.6f ? 0x2E241C : 0x4E3A2A, x, y, z, 0.1f);
        };
    }
    /** A bison's coat: dark brown hindquarters, a great shaggy mane over the front in tawny-brown locks; 1 the rare white. */
    private static Coat bisonCoat(int v) {
        boolean white = v == 1;
        int hind = white ? 0xE8E2D8 : 0x4A3424, mane = white ? 0xF2EEE6 : 0x6E4E30, dark = white ? 0xC8C0B4 : 0x2A1C12;
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "mane" -> {
                int h = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);
                yield fur(((h >>> 7) & 3) == 0 ? dark : mane, x, y, z, 0.14f);
            }
            case "snout" -> fur(white ? 0xB8B0A4 : 0x1E1610, x, y, z, 0.05f);
            case "ear", "tip" -> c(dark);
            case "tail" -> c(hind);
            case "legF" -> fur(mane, x, y, z, 0.12f);
            case "legB" -> fur(hind, x, y, z, 0.08f);
            case "head" -> fur(dark, x, y, z, 0.1f);
            default -> fur(z < sz * 0.5f ? mane : hind, x, y, z, 0.12f);
        };
    }
    /** An alligator's hide: dark olive-black, its scutes raised and darker, the belly pale and smooth. */
    private static Coat gatorCoat() {
        return (part, x, y, z, sx, sy, sz) -> switch (part) {
            case "scute" -> c(0x1A1E12);
            case "belly" -> fur(0xC8C4A0, x, y, z, 0.05f);
            case "snout" -> fur(y == 0 ? 0xB8B490 : 0x323A20, x, y, z, 0.07f);
            case "ear", "tail", "tip" -> c(0x2A3018);
            case "legF", "legB" -> fur(0x2E3420, x, y, z, 0.08f);
            default -> fur(y < 1 ? 0xC8C4A0 : ((x + z) % 3 == 0 ? 0x262C1A : 0x343C22), x, y, z, 0.08f);
        };
    }
}
