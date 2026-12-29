package rpg.actor;

import java.util.Random;

/**
 * A human's look (the creator's fields and limits): sex, one of three body silhouettes, one of twelve realistic
 * skin tones, one of twenty hairstyles per sex, one of twenty facial-hair presets, twenty cosmetic tops, twenty legs and
 * twenty shoes, with ten natural hair colours (shared by head and facial hair) and twenty-four garment colours. The
 * numbers stored are the stable selection ids, from zero. Purely cosmetic: nothing here touches a skill, an
 * attribute, an equipment slot or the rules.
 */
public final class Appearance {
    /** Tops and legs a random look can have: the uniforms and tailoring (police, inmate, tactical, pinstripe) sit after these. */
    public static final int EVERYDAY_TOPS = 20, EVERYDAY_BOTTOMS = 20, EVERYDAY_SHOES = 20;
    /** Hat styles (look.hat): 0 none, 1 a cap, 2 the city police peaked cap, 3 a tactical helmet, 4 the town police cap. */
    public static final int HAT_CAP = 1, HAT_POLICE = 2, HAT_HELMET = 3, HAT_TOWN = 4, HAT_HARD = 5, HATS = 6;
    /** What is worn over the top (look.outer): 0 nothing, 1 a tailored suit jacket, 2 a ballistic vest (armour). */
    public static final int OUTER_JACKET = 1, OUTER_VEST = 2, OUTERS = 3;
    public static final int SKIN_TONES = 12, HAIRSTYLES = 16, BEARDS = 16, TOPS = 32, BOTTOMS = 30, SHOES = 26, COLORS = 24, HAIR_COLORS = 10, BODY_TYPES = 3, EYE_COLORS = 8;
    /** The body silhouettes (visual only): Masculine, Heavy, Skinny. */
    public static final int MASCULINE = 0, HEAVY = 1, SKINNY = 2;

    /** Canonical clothing IDs augment the creator indices. Empty on legacy character sheets. */
    public Apparel.Fit apparel = Apparel.Fit.EMPTY;
    public boolean female;
    /**
     * Accessories and tattoos, painted over the figure by the minimal overlay in Skin: a cap, dark
     * glasses, a chain at the neck (0 none, else worn), and the tattoos owned (a bit per design, dark.life.Wardrobe.TATTOOS).
     */
    public int hat, glasses, neck, tattoos;
    /** scars a fight left, a bit per mark (1 brow, 2 cheek, 4 chin): earned, never chosen. */
    public int scars;
    /** Which of the five faces, his or hers ({@link rpg.render.FaceShape}). */
    public int face;
    public static final int FACES = 5;
    /**
     * The mask worn: its own slot, independent of headwear and eyewear (0 none, MASK_BALACLAVA covering the
     * head but the eyes, MASK_BANDANA the face from the nose down) and its colour.
     */
    public int mask, maskColor;
    public static final int MASKS = 3, MASK_BALACLAVA = 1, MASK_BANDANA = 2;
    /** The outer garment's style (OUTER_*) and colour. */
    public int outer, outerColor;
    /** Empty clothing slots, drawn as the base body in its underwear: 1 top, 2 bottom, 4 footwear. */
    public int bare;
    public static final int BARE_TOP = 1, BARE_LEGS = 2, BARE_FEET = 4;
    public int bodyType = MASCULINE, skin = 3, hair = 1, hairColor = 2, beard = 0, beardColor = 2, top = 0, topColor = 16, bottom = 0, bottomColor = 9, shoes = 0, shoesColor = 16, eyeColor = 1;

    /** Twelve realistic skin tones, light to deep (their own catalog; never garment colours). */
    public static final int[] SKIN = {0xF6D9C4, 0xF1C9A5, 0xE8B58E, 0xDDA27A, 0xD09068, 0xC07E58, 0xAD6B47, 0x98593A, 0x8A5035, 0x774530, 0x653A29, 0x54301F};
    /** H01-H10: the ten natural hair colours (reference swatches). */
    public static final int[] HAIR = {0x342A26, 0x39271F, 0x68452E, 0x9B7451, 0x79402D, 0x8D3723, 0xBE6030, 0xCE9464, 0xAA9167, 0xE4C78F};
    /** The sole authored creator starting point; randomisation remains optional. */
    public static Appearance henric() {
        Appearance a = new Appearance(); a.female = false; a.bodyType = 0; a.skin = 0; a.hair = 0; a.hairColor = a.beardColor = 1;
        a.beard = 9; a.top = 8; a.topColor = 5; a.bottom = 1; a.bottomColor = 16; a.shoes = 10; a.shoesColor = 23; a.eyeColor = 5; return a;
    }

    /** E01-E08: the eye colours (gamefixes: the player's own to choose), darkest to palest. */
    public static final int[] EYES = {0x2E1C10, 0x5A3A20, 0x7A5A2A, 0x9A6A24, 0x4A7A3A, 0x3A6AA8, 0x6A7078, 0x86A6CC};
    public static final String[] EYE_NAMES = {"Dark Brown", "Brown", "Hazel", "Amber", "Green", "Blue", "Grey", "Pale Blue"};
    public static int eyeColor(int index) { return EYES[Math.floorMod(index, EYE_COLORS)]; }
    /** The colour a look saved before eyes could be chosen had (it followed from skin, hair and top). */
    private static int oldEyes(int skin, int hairColor, int top) { return new int[]{1, 2, 5, 4, 6}[Math.floorMod(skin * 3 + hairColor + top, 5)]; }
    public static final String[] HAIR_NAMES = {"Black", "Dark Brown", "Medium Brown", "Light Brown", "Chestnut", "Auburn", "Natural Red", "Strawberry Blonde", "Dark Blonde", "Light Blonde"};
    /** C01-C24: the twenty-four starting-clothes colours (reference swatches). */
    public static final int[] PALETTE = {0xD12C36, 0xF08424, 0xEAD43A, 0x9ACF34, 0x278B49, 0x707837, 0x1A827B, 0x35BEDA, 0x3570D6, 0x283B7B, 0x793DAF, 0xB69EE3,
            0xC83F9F, 0xEF97C3, 0xED6C5C, 0x7E2A45, 0x73442F, 0xAD5331, 0xC9A12D, 0xC69A6D, 0xD8C4A3, 0x898C92, 0xF4F2E8, 0x1B1C20};
    public static final String[] BODY_NAMES = {"Masculine", "Heavy", "Skinny"};
    /** A woman's builds: never muscular (gamefixes); the same three ids drawn as her own silhouettes. */
    public static final String[] BODY_NAMES_FEMALE = {"Average", "Curvy", "Slender"};
    public static String[] bodyNames(boolean female) { return female ? BODY_NAMES_FEMALE : BODY_NAMES; }

    /** the hairstyle catalog, the same for every resident (0 Bald is the default). */
    public static final String[] HAIRSTYLE_NAMES = {"Bald", "Clipped Short", "Combed Back", "Combed Forward", "Conservative Part", "Corn Rows",
            "Curly Short", "Fade", "Flat Top", "Long and Straight", "Long and Wavy", "Medium Dreads", "Messy", "Pompadour", "Ponytail", "Small Afro"};
    /** the facial-hair catalog (0 Clean Shaven is the default). */
    public static final String[] BEARD_NAMES = {"Clean Shaven", "5 O'Clock Shadow", "Balbo", "Chevron", "Chin Strap", "Full Beard", "Full Goatee",
            "Handlebar Mustache", "Hollywoodian", "Horseshoe", "Long Beard", "Mutton Chops", "Pencil Mustache", "Short Goatee", "Soul Patch", "Trimmed Beard"};
    public String hairName() { return HAIRSTYLE_NAMES[Math.floorMod(hair, HAIRSTYLES)]; }

    public int skinRgb() { return SKIN[Math.floorMod(skin, SKIN_TONES)]; }
    /** A garment colour by its id (C01 = 0). */
    /** A cloth colour back in range. Gang purple sits past the shop's palette and stays put (it used to come out green). */
    static int cloth(int i) { return i == 28 ? i : Math.floorMod(i, COLORS); }
    // Issued cloth swatches stay outside the civilian palette and its seeded rolls.
    public static int color(int index) {
        return switch(index) {
            case 24 -> 0x82BEE5;
            case 25 -> 0x243E72;
            case 26 -> 0x28573F;
            case 27 -> 0x888F98;
            case 28 -> 0x3F1F68;   // dark purple, nobody's idea of the palette's bright one
            default -> PALETTE[Math.floorMod(index,COLORS)];
        };
    }
    public static String department(int index) {
        return switch(index) { case 25 -> "RPD"; case 26 -> "SPD"; case 27 -> "VPD"; default -> "PCPD"; };
    }
    /** A natural hair colour by its id (H01 = 0). */
    public static int hairColor(int index) { return HAIR[Math.floorMod(index, HAIR_COLORS)]; }

    // the catalog's own dye where there is one, else the creator's palette
    private int dye(Apparel.Position p, int index) { Apparel.Style s = apparel.at(p); return s != null ? s.rgb() : color(index); }
    public int topRgb() { return dye(Apparel.Position.BASE, topColor); }
    public int bottomRgb() { return dye(Apparel.Position.LEGS, bottomColor); }
    public int shoesRgb() { return dye(Apparel.Position.SHOES, shoesColor); }
    public int outerRgb() { return dye(Apparel.Position.LAYER, outerColor); }
    public int maskRgb() { return dye(Apparel.Position.MASK, maskColor); }

    public Appearance copy() {
        Appearance a = new Appearance();
        a.apparel = apparel;
        a.female = female; a.bodyType = bodyType; a.skin = skin; a.hair = hair; a.hairColor = hairColor; a.beard = beard; a.beardColor = beardColor;
        a.top = top; a.topColor = topColor; a.bottom = bottom; a.bottomColor = bottomColor; a.shoes = shoes; a.shoesColor = shoesColor; a.eyeColor = eyeColor;
        a.hat = hat; a.glasses = glasses; a.neck = neck; a.tattoos = tattoos; a.bare = bare; a.outer = outer; a.outerColor = outerColor; a.mask = mask; a.maskColor = maskColor; a.scars = scars; a.face = face;
        return a;
    }


    /**
     * A random look; {@code female} fixes the sex when the person already has one (a named townsman is a man whatever
     * the dice say: his face, his body and the voice he dies with all follow from it), or null to roll it too.
     */
    public static Appearance random(long seed, Boolean female) {
        Random r = new Random(seed);
        Appearance a = new Appearance();
        boolean rolled = r.nextBoolean();
        a.female = female != null ? female : rolled; a.bodyType = r.nextInt(BODY_TYPES); a.skin = r.nextInt(SKIN_TONES);
        a.hair = r.nextInt(10) == 0 ? 0 : 1 + r.nextInt(HAIRSTYLES - 1);
        a.hairColor = r.nextInt(HAIR_COLORS);
        a.beard = a.female || r.nextInt(3) == 0 ? 0 : r.nextInt(BEARDS); a.beardColor = a.hairColor;
        a.top = r.nextInt(EVERYDAY_TOPS); a.topColor = r.nextInt(COLORS);
        a.bottom = r.nextInt(EVERYDAY_BOTTOMS); a.bottomColor = r.nextInt(COLORS); a.shoes = r.nextInt(EVERYDAY_SHOES); a.shoesColor = r.nextInt(COLORS);
        a.eyeColor = r.nextInt(EYE_COLORS);
        a.face = r.nextInt(FACES);   // last on purpose, or everybody in town wakes up with different trousers
        return a;
    }

    /**
     * the groups people dress by.
     * Each has its own styles of top, legs and shoes and its own palette; within them every member rolls their own -
     * and their own face, build, skin, hair and beard. A group reads as a group; no two of it are twins.
     */
    public enum Group {
        //               tops                     top colours              legs                 leg colours        shoes               shoe colours
        TOWNSFOLK(null, null, null, null, null, null),
        WATCH(of(2, 5, 13, 1), of(8, 9, 21, 9), of(0, 1, 17), of(9, 23, 21), of(0, 1, 3, 5), of(16, 23)),
        BOUNTY_HUNTER(of(9, 10, 11, 13, 2), of(16, 17, 5, 23, 15, 21), of(1, 16, 17, 18, 19), of(16, 23, 5, 21), of(1, 3, 5, 6, 2), of(16, 23, 17)),
        OUTLAW(of(0, 9, 16, 17, 19, 10), of(5, 15, 16, 17, 23, 21), of(2, 3, 5, 6, 16), of(16, 23, 5, 19), of(4, 7, 10, 13), of(16, 23, 19)),
        KNIGHT(of(3, 5, 13), of(9, 22, 0, 18, 21), of(1, 17, 18, 19), of(23, 21, 9), of(0, 3, 6), of(23, 16)),
        LABOURER(of(0, 1, 2, 16, 17), of(19, 20, 16, 6, 5, 21, 17), of(0, 2, 3, 5, 7), of(16, 19, 21, 23, 5), of(8, 10, 11, 13, 4), of(16, 19, 23)),
        MERCHANT(of(5, 8, 13, 18, 3), of(0, 1, 10, 12, 4, 7, 15, 18), of(0, 1, 10), of(23, 9, 16, 21), of(9, 11, 14, 8), of(23, 16)),
        CLERGY(of(12, 14, 15, 13), of(22, 20, 21, 9, 15), of(12, 13, 15, 14), of(22, 20, 21, 23), of(15, 16, 12, 8), of(16, 19));
        final int[] tops, topColors, bottoms, bottomColors, shoes, shoeColors;
        Group(int[] tops, int[] topColors, int[] bottoms, int[] bottomColors, int[] shoes, int[] shoeColors) {
            this.tops = tops; this.topColors = topColors; this.bottoms = bottoms; this.bottomColors = bottomColors; this.shoes = shoes; this.shoeColors = shoeColors;
        }
        private static int[] of(int... v) { return v; }
    }

    /** A member of a group: their own face, build and hair, and their own pick of the group's dress. */
    public static Appearance of(Group group, long seed, Boolean female) {
        Appearance a = random(seed, female);
        if (group == null || group.tops == null) return a;
        Random r = new Random(seed * 0x9E3779B97F4A7C15L + group.ordinal());
        a.top = pick(r, group.tops); a.topColor = pick(r, group.topColors);
        a.bottom = pick(r, group.bottoms); a.bottomColor = pick(r, group.bottomColors);
        a.shoes = pick(r, group.shoes); a.shoesColor = pick(r, group.shoeColors);
        // the top and the legs of one person never the very same colour (a group's palette is small)
        if (a.bottomColor == a.topColor && group.bottomColors.length > 1) a.bottomColor = group.bottomColors[(java.util.Arrays.binarySearch(sorted(group.bottomColors), a.bottomColor) + 1) % group.bottomColors.length];
        return a;
    }
    private static int pick(Random r, int[] from) { return from[r.nextInt(from.length)]; }
    private static int[] sorted(int[] v) { int[] c = v.clone(); java.util.Arrays.sort(c); return c; }

    public int[] toArray() { return apparel.appendTo(new int[]{female ? 1 : 0, bodyType, skin, hair, hairColor, beard, beardColor, top, topColor, bottom, bottomColor, shoes, shoesColor, eyeColor, hat, glasses, neck, tattoos, bare, outer, outerColor, mask, maskColor, scars | face << 3}); }
    public static Appearance fromArray(int[] v) {
        Appearance a = new Appearance();
        if (v == null || v.length < 13) return a;
        a.female = v[0] == 1; a.bodyType = v[1]; a.skin = v[2]; a.hair = v[3]; a.hairColor = v[4]; a.beard = v[5]; a.beardColor = v[6];
        a.top = v[7]; a.topColor = v[8]; a.bottom = v[9]; a.bottomColor = v[10]; a.shoes = v[11]; a.shoesColor = v[12];
        a.eyeColor = v.length > 13 ? v[13] : oldEyes(a.skin, a.hairColor, a.top);
        if (v.length > 17) { a.hat = v[14]; a.glasses = v[15]; a.neck = v[16]; a.tattoos = v[17]; }
        if (v.length > 18) a.bare = v[18] & 7;
        if (v.length > 20) { a.outer = v[19]; a.outerColor = v[20]; }
        if (v.length > 23) { a.scars = v[23] & 7; a.face = v[23] >> 3; }
        if (v.length > 22) { a.mask = v[21]; a.maskColor = v[22]; }
        else { a.hair = LEGACY_HAIR[Math.floorMod(a.hair, 20)]; if (a.female && v[3] == 2) a.hair = 9; a.beard = LEGACY_BEARD[Math.floorMod(a.beard, 20)]; }
        a.apparel = Apparel.Fit.read(v, 24);
        a.clamp();
        return a;
    }

    /**
     * (migration) Looks saved before the 1.2.1.2 catalogs (twenty styles each, no mask slot) map explicitly onto
     * the nearest catalog entry; the missing mask slot is empty and unknown facial hair is Clean Shaven.
     */
    private static final int[] LEGACY_HAIR = {0, 1, 1, 12, 2, 6, 4, 3, 3, 14, 14, 12, 9, 10, 14, 14, 14, 11, 7, 13};
    private static final int[] LEGACY_BEARD = {0, 1, 1, 15, 5, 10, 5, 10, 13, 6, 13, 2, 12, 3, 7, 9, 3, 11, 0, 11};

    public void clamp() {
        bodyType = Math.floorMod(bodyType, BODY_TYPES); skin = Math.floorMod(skin, SKIN_TONES); hair = Math.floorMod(hair, HAIRSTYLES);
        face = Math.floorMod(face, FACES);
        beard = female ? 0 : Math.floorMod(beard, BEARDS); top = Math.floorMod(top, TOPS); bottom = Math.floorMod(bottom, BOTTOMS); shoes = Math.floorMod(shoes, SHOES);
        hairColor = Math.floorMod(hairColor, HAIR_COLORS); beardColor = Math.floorMod(beardColor, HAIR_COLORS); if (top!=20 || topColor<24 || topColor>27) topColor = cloth(topColor);
        bottomColor = cloth(bottomColor); shoesColor = cloth(shoesColor); eyeColor = Math.floorMod(eyeColor, EYE_COLORS);
        hat = Math.floorMod(hat, HATS); mask = Math.floorMod(mask, MASKS); maskColor = cloth(maskColor); outer = Math.floorMod(outer, OUTERS); outerColor = cloth(outerColor);
    }
}
