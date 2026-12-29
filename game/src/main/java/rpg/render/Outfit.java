package rpg.render;

/**
 * The starting-outfit catalogs as construction data: what each of the twenty tops, twenty legs and twenty shoes
 * is made of. {@link Skin} paints them onto the figure's texture (and its outer layer, for loose cloth), and the
 * renderer hangs what stands off the body - tunic and robe hems, skirts, collars, hoods, flared cuffs, toes - as
 * pieces of their own, so every entry reads as its own garment, not a recolour.
 */
public final class Outfit {
    private Outfit() {}

    // tops ------------------------------------------------------------------------------------------------------------
    public static final int SLEEVE_NONE = 0, SLEEVE_SHORT = 1, SLEEVE_ELBOW = 2, SLEEVE_LONG = 3;
    public static final int NECK_CREW = 0, NECK_V = 1, NECK_HIGH = 2, NECK_COLLAR = 3, NECK_WRAP = 4, NECK_SCOOP = 5, NECK_ONE_SHOULDER = 6;
    public static final int HEM_WAIST = 0, HEM_HIP = 1, HEM_THIGH = 2, HEM_KNEE = 3;
    public static final int LAYER_NONE = 0, LAYER_UNDERSHIRT = 1, LAYER_OVER_TUNIC = 2, LAYER_OPEN_FRONT = 3;
    public static final int T_NONE = 0, T_LACES = 1, T_BUTTONS = 2, T_SASH = 3, T_ROPE = 4, T_HOOD = 5, T_WIDE_CUFFS = 6, T_DRAPE = 7, T_ROLLED = 8, T_POLICE = 9, T_INMATE = 10, T_TACTICAL = 11, T_TEE = 12, T_POLO = 13, T_LEATHER = 14;

    /** A top: sleeve length, neckline, how far the hem falls, a belt, what is layered under or over it, its detail, and how loose it hangs. */
    public record Top(int sleeve, int neck, int hem, boolean belt, int layer, int detail, float loose, boolean fitted) {}

    public static final Top[] TOPS = {
            new Top(SLEEVE_SHORT, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_TEE, 0.08f, false),       // T-shirt
            new Top(SLEEVE_SHORT, NECK_COLLAR, HEM_WAIST, false, LAYER_NONE, T_POLO, 0f, true),       // Polo
            new Top(SLEEVE_LONG, NECK_CREW, HEM_HIP, true, LAYER_NONE, T_NONE, 0.1f, false),            // Belted tunic
            new Top(SLEEVE_LONG, NECK_HIGH, HEM_WAIST, false, LAYER_NONE, T_BUTTONS, 0f, false),       // High-collar shirt
            new Top(SLEEVE_LONG, NECK_SCOOP, HEM_WAIST, false, LAYER_UNDERSHIRT, T_LACES, 0f, true),   // Fitted laced bodice
            new Top(SLEEVE_LONG, NECK_COLLAR, HEM_WAIST, false, LAYER_NONE, T_BUTTONS, 0f, true),      // Tailored fitted shirt
            new Top(SLEEVE_LONG, NECK_WRAP, HEM_WAIST, false, LAYER_NONE, T_SASH, 0f, true),           // Cross-wrapped fitted top
            new Top(SLEEVE_LONG, NECK_HIGH, HEM_WAIST, false, LAYER_NONE, T_NONE, 0f, true),           // High-neck fitted top
            new Top(SLEEVE_LONG, NECK_COLLAR, HEM_WAIST, false, LAYER_NONE, T_LEATHER, 0.12f, false), // Leather jacket
            new Top(SLEEVE_LONG, NECK_V, HEM_WAIST, false, LAYER_UNDERSHIRT, T_BUTTONS, 0f, true),     // Sleeveless waistcoat (over a shirt)
            new Top(SLEEVE_SHORT, NECK_V, HEM_WAIST, false, LAYER_UNDERSHIRT, T_LACES, 0f, false),     // Lace-up vest
            new Top(SLEEVE_LONG, NECK_V, HEM_HIP, false, LAYER_OPEN_FRONT, T_NONE, 0.1f, false),     // Open coat
            new Top(SLEEVE_LONG, NECK_V, HEM_KNEE, false, LAYER_NONE, T_NONE, 0.2f, false),            // Plain robe top
            new Top(SLEEVE_SHORT, NECK_CREW, HEM_HIP, true, LAYER_OVER_TUNIC, T_NONE, 0.1f, false),    // Layered over-tunic
            new Top(SLEEVE_LONG, NECK_CREW, HEM_KNEE, false, LAYER_NONE, T_HOOD, 0.25f, false),        // Monk-style robe top
            new Top(SLEEVE_LONG, NECK_WRAP, HEM_THIGH, false, LAYER_NONE, T_SASH, 0.2f, false),        // Cross-over layered robe top
            new Top(SLEEVE_LONG, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_HOOD, 0.24f, false),       // Hoodie
            new Top(SLEEVE_ELBOW, NECK_CREW, HEM_THIGH, false, LAYER_NONE, T_NONE, 0.35f, false),      // Oversized tunic
            new Top(SLEEVE_LONG, NECK_V, HEM_WAIST, false, LAYER_NONE, T_WIDE_CUFFS, 0.15f, false),    // Wide-sleeved shirt
            new Top(SLEEVE_LONG, NECK_ONE_SHOULDER, HEM_HIP, false, LAYER_NONE, T_DRAPE, 0.1f, false), // Asymmetrical draped top
            // issued garments only (never rolled for a random look, never on a shelf)
            new Top(SLEEVE_SHORT, NECK_COLLAR, HEM_WAIST, false, LAYER_NONE, T_POLICE, 0f, true),      // 20: police duty shirt (badge, patches, duty belt)
            new Top(SLEEVE_SHORT, NECK_V, HEM_WAIST, false, LAYER_NONE, T_INMATE, 0.05f, false),       // 21: inmate jumpsuit top (stencilled back)
            new Top(SLEEVE_LONG, NECK_HIGH, HEM_WAIST, false, LAYER_NONE, T_TACTICAL, 0f, true),       // 22: tactical shirt (shoulder patches, elbow pads)
            new Top(SLEEVE_LONG, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_HOOD, 0.15f, false), // 23 Candy Velour Zip Hoodie
            new Top(SLEEVE_SHORT, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_TEE, 0.0f, true), // 24 Mixtape Ringer Tee
            new Top(SLEEVE_SHORT, NECK_COLLAR, HEM_WAIST, false, LAYER_NONE, T_POLO, 0.05f, false), // 25 Varsity Tipped Polo
            new Top(SLEEVE_ELBOW, NECK_V, HEM_HIP, false, LAYER_NONE, T_NONE, 0.27f, false), // 26 Overtime 07 Jersey
            new Top(SLEEVE_LONG, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_BUTTONS, 0.0f, true), // 27 Static Stripe Henley
            new Top(SLEEVE_LONG, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_NONE, 0.1f, false), // 28 Backstage Layered Tee
            new Top(SLEEVE_SHORT, NECK_SCOOP, HEM_WAIST, false, LAYER_NONE, T_TEE, 0.0f, true), // 29 Sunburst Baby Tee
            new Top(SLEEVE_ELBOW, NECK_COLLAR, HEM_HIP, false, LAYER_NONE, T_BUTTONS, 0.12f, false), // 30 Boardwalk Plaid Shirt
            new Top(SLEEVE_SHORT, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_TEE, 0.1f, false), // 31 Worn-out tee
    };

    // legs ------------------------------------------------------------------------------------------------------------
    public static final int L_TROUSERS = 0, L_SHORTS = 1, L_CROPPED = 2, L_BREECHES = 3, L_LONG_SKIRT = 4, L_OVERSKIRT = 5, L_DIVIDED = 6, L_PLEATED = 7, L_ROBE = 8, L_LEGGINGS = 9, L_MINI = 10;
    public static final int D_NONE = 0, D_CUFF_ROLL = 1, D_SPLIT_HEM = 2, D_DRAWSTRING = 3, D_WRAPS = 4, D_STRAPS = 5, D_PANELS = 6, D_REINFORCED = 7, D_PLEATS = 8,
            D_LAYERED = 9, D_SPLIT_FRONT = 10, D_WRAPPED = 11, D_SEAMS = 12, D_PINSTRIPE = 13, D_CARGO = 14;

    /** Legs: the garment's kind, its detail, how loose it hangs (the outer layer). */
    public record Legs(int kind, int detail, float loose) {}

    public static final Legs[] LEGS = {
            new Legs(L_TROUSERS, D_NONE, 0.05f),        // Straight trousers
            new Legs(L_TROUSERS, D_SEAMS, 0f),          // Fitted trousers
            new Legs(L_TROUSERS, D_NONE, 0.3f),         // Loose trousers
            new Legs(L_TROUSERS, D_DRAWSTRING, 0.15f),  // Drawstring trousers
            new Legs(L_SHORTS, D_NONE, 0.1f),           // Knee-length shorts
            new Legs(L_CROPPED, D_CUFF_ROLL, 0.05f),    // Rolled-cuff cropped trousers
            new Legs(L_CROPPED, D_SPLIT_HEM, 0.1f),     // Split-hem cropped trousers
            new Legs(L_BREECHES, D_NONE, 0.3f),         // Loose knee breeches
            new Legs(L_LONG_SKIRT, D_NONE, 0f),         // Plain long skirt
            new Legs(L_OVERSKIRT, D_NONE, 0f),          // Short overskirt
            new Legs(L_DIVIDED, D_NONE, 0.45f),         // Divided riding skirt
            new Legs(L_PLEATED, D_PLEATS, 0f),          // Pleated skirt
            new Legs(L_ROBE, D_NONE, 0f),               // Plain robe bottom
            new Legs(L_ROBE, D_LAYERED, 0f),            // Layered robe bottom
            new Legs(L_ROBE, D_SPLIT_FRONT, 0f),        // Split-front robe bottom
            new Legs(L_ROBE, D_WRAPPED, 0f),            // Wrapped monk-style bottom
            new Legs(L_LEGGINGS, D_WRAPS, 0f),          // Leg-wrap leggings
            new Legs(L_TROUSERS, D_STRAPS, 0.1f),       // Strapped-shin trousers
            new Legs(L_LEGGINGS, D_PANELS, 0f),         // Panelled greaves-look leggings
            new Legs(L_LEGGINGS, D_REINFORCED, 0f),     // Fitted reinforced-look leggings
            new Legs(L_TROUSERS, D_PINSTRIPE, 0f),      // 20: pinstripe suit trousers (pressed crease)
            new Legs(L_TROUSERS, D_CARGO, 0.08f),       // 21: tactical cargo trousers (thigh pockets, knee pads)
            new Legs(L_TROUSERS, D_DRAWSTRING, 0.16f), // 22 Candy Velour Track Pants
            new Legs(L_TROUSERS, D_SEAMS, 0.15f), // 23 Afterparty Bootcut Jeans
            new Legs(L_SHORTS, D_CARGO, 0.22f), // 24 Freight Cargo Shorts
            new Legs(L_TROUSERS, D_NONE, 0.36f), // 25 Halfpipe Baggy Jeans
            new Legs(L_TROUSERS, D_SEAMS, 0.0f), // 26 Feedback Skinny Jeans
            new Legs(L_TROUSERS, D_NONE, 0.08f), // 27 Tour Distressed Jeans
            new Legs(L_CROPPED, D_CUFF_ROLL, 0.06f), // 28 Seaside Cuffed Capris
            new Legs(L_SHORTS, D_DRAWSTRING, 0.14f), // 29 Worn Track Shorts
    };

    /** Whether the legs garment hangs as a skirt or robe from the hips (a piece of its own), and how long (model pixels). */
    public static float skirtLength(Legs l) {
        return switch (l.kind) { case L_LONG_SKIRT -> 11.2f; case L_ROBE -> l.detail == D_WRAPPED ? 9.5f : 11.6f; case L_PLEATED -> 7.5f; case L_OVERSKIRT -> 5f; default -> 0; };
    }

    // shoes -----------------------------------------------------------------------------------------------------------
    public static final int S_PLAIN = 0, S_LACES = 1, S_CUFF = 2, S_FITTED = 3, S_SOFT = 4, S_STRAPS = 5, S_PANELS = 6, S_PULL_ON = 7, S_POINTED = 8, S_ROUNDED = 9,
            S_SLIP_ON = 10, S_BUCKLE = 11, S_SANDAL_STRAP = 12, S_SANDAL_CROSS = 13, S_SANDAL_ANKLE = 14, S_SANDAL_WRAP = 15, S_SANDAL_LACED = 16;

    /** Shoes: how many texel rows of the leg they rise (24 is the whole leg), and their style. */
    public record Shoes(int rows, int style) {
        public boolean sandal() { return style >= S_SANDAL_STRAP; }
        // A sandal's sole is one row high. The vamp and exposed ankle need more room.
        public int hemRows(boolean barefoot) {
            return barefoot ? 3 : sandal() ? Math.max(3, rows) : rows;
        }
    }

    public static final Shoes[] SHOES = {
            new Shoes(12, S_PLAIN),        // Plain tall boots
            new Shoes(12, S_LACES),        // Laced tall boots
            new Shoes(12, S_CUFF),         // Folded-cuff tall boots
            new Shoes(13, S_FITTED),       // Fitted riding boots
            new Shoes(9, S_SOFT),          // Soft travel boots
            new Shoes(12, S_STRAPS),       // Strapped tall boots
            new Shoes(12, S_PANELS),       // Panelled tall boots
            new Shoes(11, S_PULL_ON),      // Tall pull-on boots
            new Shoes(4, S_LACES),         // Sneakers
            new Shoes(3, S_POINTED),       // Pointed low shoes
            new Shoes(7, S_LACES),       // Work boots
            new Shoes(4, S_LACES),         // Lace-up low shoes
            new Shoes(3, S_SLIP_ON),       // Soft slip-on shoes
            new Shoes(6, S_PLAIN),         // Ankle-height shoes
            new Shoes(3, S_BUCKLE),        // Buckle-detail low shoes
            new Shoes(1, S_SANDAL_STRAP),  // Single-strap sandals
            new Shoes(1, S_SANDAL_CROSS),  // Cross-strap sandals
            new Shoes(5, S_SANDAL_ANKLE),  // Ankle-tie sandals
            new Shoes(6, S_SANDAL_WRAP),   // Open-toe wrap sandals
            new Shoes(12, S_SANDAL_LACED), // High-laced open sandals
            new Shoes(10, S_CUFF), // 20 Lodge Fleece Boots
            new Shoes(7, S_LACES), // 21 Court Two-Tone High-Tops
            new Shoes(4, S_SLIP_ON), // 22 Checker Slip-Ons
            new Shoes(5, S_LACES), // 23 Kickflip Skate Shoes
            new Shoes(4, S_LACES), // 24 Replay Canvas Sneakers
            new Shoes(4, S_LACES), // 25 Worn Classic Runners
    };

    private static final Top TANK = new Top(SLEEVE_NONE, NECK_SCOOP, HEM_WAIST, false, LAYER_NONE, T_NONE, 0f, true);
    private static final Legs SKIRT = new Legs(L_MINI, D_NONE, 0f), SHORT = new Legs(L_SHORTS, D_NONE, .1f);

    /** What they've really got on: a catalog cut, or one of the creator's. */
    public static Top top(rpg.actor.Appearance a) {
        var s = a.apparel.at(rpg.actor.Apparel.Position.BASE);
        if (s == null) return top(a.top);
        return switch (s.cut()) {
            case CREW, RINGER -> new Top(SLEEVE_SHORT, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_TEE, .08f, false);
            case SLIM_TEE, CROP_TEE -> new Top(SLEEVE_SHORT, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_TEE, 0f, true);
            case BOXY_TEE -> new Top(SLEEVE_ELBOW, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_TEE, .27f, false);
            case TANK, CROP_TANK, BUSTIER, SLIP, CRYSTAL_DRESS, STRAPLESS -> TANK;
            case JERSEY -> new Top(SLEEVE_NONE, NECK_V, HEM_HIP, false, LAYER_NONE, T_NONE, .15f, false);
            case CAMP -> new Top(SLEEVE_SHORT, NECK_COLLAR, HEM_WAIST, false, LAYER_NONE, T_BUTTONS, .12f, false);
            case BLOUSE -> new Top(SLEEVE_LONG, NECK_COLLAR, HEM_WAIST, false, LAYER_NONE, T_BUTTONS, .08f, false);
            case SWEATSHIRT -> new Top(SLEEVE_LONG, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_NONE, .2f, false);
            case HOODIE -> TOPS[16];
            case POLO -> TOPS[1];
            case SCRUB, TUNIC -> new Top(SLEEVE_SHORT, NECK_V, HEM_WAIST, false, LAYER_NONE, T_NONE, .12f, false);
            case LAB_COAT -> TOPS[11];
            case DEALER -> TOPS[9];
            case KNIT_DRESS -> new Top(SLEEVE_LONG, NECK_CREW, HEM_WAIST, false, LAYER_NONE, T_NONE, 0f, true);
            default -> top(a.top);
        };
    }
    public static Legs legs(rpg.actor.Appearance a) {
        var s = a.apparel.at(rpg.actor.Apparel.Position.LEGS);
        if (s == null) return legs(a.bottom);
        return switch (s.cut()) {
            case UTILITY_SKIRT, MINI_SKIRT, PENCIL_SKIRT, MAXI_SKIRT -> SKIRT;
            case CUTOFFS, RUN_SHORTS, TRACK_SHORTS, CHINO_SHORTS -> SHORT;
            case CARGO_SHORTS, COURT_SHORTS -> new Legs(L_SHORTS, D_NONE, .22f);
            case JOGGERS -> new Legs(L_TROUSERS, D_DRAWSTRING, .15f);
            case SLIM_JEANS -> new Legs(L_TROUSERS, D_SEAMS, 0f);
            case JEANS, HIGH_JEANS, TROUSERS -> new Legs(L_TROUSERS, D_SEAMS, .1f);
            case CHINOS -> new Legs(L_TROUSERS, D_NONE, .05f);
            case FLARES, RELAXED, CARGOS, HIGH_CARGOS -> new Legs(L_TROUSERS, D_NONE, .2f);
            case WIDE_LEG -> new Legs(L_TROUSERS, D_NONE, .36f);
            default -> legs(a.bottom);
        };
    }
    public static Shoes shoes(rpg.actor.Appearance a) {
        var s = a.apparel.at(rpg.actor.Apparel.Position.SHOES);
        if (s == null) return shoes(a.shoes);
        return switch (s.cut()) {
            case RUNNER, CANVAS_LOW, SNEAKER, RISE_LOW -> new Shoes(4, S_LACES);
            case CANVAS_MID -> new Shoes(6, S_LACES);
            case CANVAS_HIGH, ROOK_HIGH -> new Shoes(7, S_LACES);
            case WORK_BOOT, LOGGER -> new Shoes(8, S_LACES);
            case PLATFORM -> new Shoes(10, S_ROUNDED);
            case SANDAL, DOUBLE_STRAP -> new Shoes(1, S_SANDAL_CROSS);
            case SLIDE -> new Shoes(1, S_SANDAL_STRAP);
            case SLIP_ON -> new Shoes(4, S_SLIP_ON);
            case HORSEBIT -> new Shoes(3, S_BUCKLE);
            case CHELSEA -> new Shoes(8, S_PULL_ON);
            case BROGUE -> new Shoes(3, S_POINTED);
            case STILETTO, PUMP -> new Shoes(5, S_POINTED);
            case KNEE_BOOT -> new Shoes(13, S_FITTED);
            default -> shoes(a.shoes);
        };
    }
    /** How long whatever hangs from the hips is, a dress included. Its colour's in {@link #skirtRgb}. */
    public static float skirtLength(rpg.actor.Appearance a) {
        var dress = a.apparel.at(rpg.actor.Apparel.Position.BASE);
        if (dress != null && dress.dress()) return dress.skirtLength();
        if ((a.bare & rpg.actor.Appearance.BARE_LEGS) != 0) return 0;
        var s = a.apparel.at(rpg.actor.Apparel.Position.LEGS);
        return s != null ? s.skirtLength() : skirtLength(legs(a.bottom));
    }
    public static int skirtRgb(rpg.actor.Appearance a) {
        var dress = a.apparel.at(rpg.actor.Apparel.Position.BASE);
        return dress != null && dress.dress() ? dress.rgb() : a.bottomRgb();
    }

    public static Top top(int i) { return TOPS[Math.floorMod(i, TOPS.length)]; }
    public static Legs legs(int i) { return LEGS[Math.floorMod(i, LEGS.length)]; }
    public static Shoes shoes(int i) { return SHOES[Math.floorMod(i, SHOES.length)]; }
}
