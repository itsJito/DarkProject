package rpg.actor;

import astratto.util.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Production clothing definitions shared by the fitting room, residents and game renderer.
 * An ID describes the artwork on a body. It is never a grant, an authority or an owned object.
 */
public final class Apparel {
    private Apparel() {}

    public enum Category { TOPS, BOTTOMS, FOOTWEAR, HEADWEAR, MASKS, EYEWEAR, JEWELRY, WATCHES }

    /** A layer is a Tops subposition. Stable order also used for the optional appearance save tail. */
    public enum Position {
        BASE(Category.TOPS, "top", "Base"), LAYER(Category.TOPS, "outer", "Layer"),
        LEGS(Category.BOTTOMS, "legs", "Bottoms"), SHOES(Category.FOOTWEAR, "shoes", "Shoes"),
        HAT(Category.HEADWEAR, "hat", "Headwear"), MASK(Category.MASKS, "mask", "Masks"),
        EYES(Category.EYEWEAR, "eyes", "Eyewear"), NECK(Category.JEWELRY, "neck", "Neck"),
        SOCKS(Category.FOOTWEAR, "socks", "Socks"), EARS(Category.JEWELRY, "ears", "Ears"),
        WRIST(Category.JEWELRY, "wrist", "Wrist set"), TORSO(Category.JEWELRY, "torso", "Torso"),
        WATCH(Category.WATCHES, "watch", "Watches");

        public final Category category;
        public final String slot, sub;
        Position(Category category, String slot, String sub) { this.category = category; this.slot = slot; this.sub = sub; }
        static Position from(String sub) {
            if (sub.equals("Dress")) return BASE;
            for (Position p : values()) if (p.sub.equals(sub)) return p;
            throw new IllegalArgumentException("Unrecognized clothing subposition " + sub);
        }
    }

    /** Mesh patterns. A family can share its geometry across colorways and conditions. */
    public enum Cut {
        CREW, SLIM_TEE, TANK, CROP_TANK, CAMP, SWEATSHIRT, TRUCKER, SLIP, BIKER, JERSEY, BOXY_TEE, HOODIE,
        POLO, BUSTIER, BLOUSE, BLAZER, KNIT_DRESS, CRYSTAL_DRESS, STRAPLESS, CROP_TEE, RINGER, LAYERED,
        HENLEY, PLAID_SHIRT, OXFORD, FOOTBALL, ZIP_HOODIE, COAT, LEATHER_JACKET, WAISTCOAT, TRACK_SHORTS,
        CUTOFFS, JEANS, RUN_SHORTS, HIGH_JEANS, CARGO_SHORTS, SLIM_JEANS, COURT_SHORTS, JOGGERS, FLARES,
        UTILITY_SKIRT, CARGOS, CHINO_SHORTS, CHINOS, HIGH_CARGOS, MAXI_SKIRT, WIDE_LEG, PENCIL_SKIRT,
        RELAXED, MINI_SKIRT, TROUSERS, SHORTS, CAPRIS, BAGGY_JEANS, BOOTCUTS, RUNNER, CANVAS_HIGH,
        CANVAS_LOW, RISE_LOW, ROOK_HIGH, WORK_BOOT, PLATFORM, SANDAL, SLIDE, CANVAS_MID, SLIP_ON, SNEAKER,
        LOGGER, DOUBLE_STRAP, HORSEBIT, CHELSEA, STILETTO, BROGUE, PUMP, KNEE_BOOT, SKATE, COURT_HIGH,
        FLEECE_BOOT, PENNY, OXFORD_SHOE, CREW_SOCK, CAP, VISOR, FIELD_CAP, BUCKET, SCARF, SUN_HAT, GOALIE,
        BANDANA, BALACLAVA, ROUND, SQUARE, RECTANGLE, WRAP, SHIELD, CAT_EYE, CURVED, NAVIGATOR, WAYFARER,
        BRACELET, DROP, CHARM, CUBAN, BODY_CHAIN, DIAMOND_CHAIN, CURB, DIGITAL, ANALOG, DUTY, DUTY_PANT,
        PEAKED, SHERIFF, TACTICAL, REINFORCED, SERVICE, SERVICE_PANT, INTAKE, SCRUB_PANT, HI_VIS, APRON,
        STRAIGHT, TUNIC, HARD_HAT, DELIVERY, DEALER, SCRUB, LAB_COAT
    }

    public enum Material {
        COTTON, JERSEY, VISCOSE, FLEECE, DENIM, SATIN, LEATHER, MESH, KNIT, LACE, SILK, SUITING, SNAKE,
        PIQUE, POPLIN, VELOUR, WOOL, NYLON, TWILL, TERRY, JACQUARD, CANVAS, RUBBER, METALLIC, SUEDE, PATENT,
        STRAW, RESIN, ACETATE, SILVER, CORD, DIAMOND, GOLD, RIPSTOP;

        /** Fine surface variation in the body atlas, separate from folds and edge stitching. */
        public float grain() {
            return switch (this) {
                case KNIT, PIQUE, WOOL, DENIM, TERRY, STRAW, MESH, CANVAS, RIPSTOP -> .092f;
                case LEATHER, SUEDE, CORD, TWILL, FLEECE, COTTON, JACQUARD -> .058f;
                case GOLD, SILVER, DIAMOND, METALLIC, PATENT, SATIN, SILK, RESIN, ACETATE -> .018f;
                default -> .038f;
            };
        }
    }

    public enum Graphic {
        TORN, STAIN, SOUVENIR, WRESTLING, TRICOLOR, HULA, RADIO, FRAY, NONE, SCUFF, CITY, BEACH, FLYY,
        ORANGE, HAZARD, TIGER, CLOKKED, SWAGGYS, RIB, CRYSTAL, LACE, GLITTER, DIAMANTE, SNAKE, SUN, TAPE,
        SLASH, STRIPE, VARSITY, PLAID, SEVEN, CANDY, PINSTRIPE, PAINT, PAINT_RIP, INSTN, CROSS, PATCHWORK,
        RIP, WASHED, CAMO, COURT, TERRY, XYZ, STUDIO, CARGO, CREASE, ZIP, SLIT, JACQUARD, ROLL, SKINNY,
        STRIFE, PAISLEY, LEOPARD, TENNIS, TWO_TONE, WINGTIP, SV, CROC, CHECK, COLLEGE, GINGHAM, PIPED,
        TROPICA, NARCOS, STRAPPERZ, GENTRIFRIED, WOVEN, CRACK, SKULL, CLEAR, TORTOISE, BRAID, FACET,
        STACKED, PCPD, VPD, OPD, SPD, TCS, PCS, LCS, ACS, SERVICE, REFLECTIVE, EMT, BANK, SECURITY, STORE,
        COURIER, CLINIC, CUSTODY
    }

    public enum Coverage { NONE, LOWER_FACE, EYES_ONLY, FACE }
    public enum Market { T1, T2, T3, ISSUED }

    public record Style(int id, String sku, String name, Position position, Cut cut, Material material,
                        int rgb, int trim, int accent, Graphic graphic, int index, int color,
                        String family, String brand, Market market, long price, String design,
                        List<String> tags, String employer) {
        public String slot() { return position.slot; }
        public String code() { return "CL-" + id; }
        public boolean issued() { return market == Market.ISSUED; }
        public boolean fine() { return market == Market.T3 &&
                (position.category == Category.JEWELRY || position.category == Category.WATCHES); }
        public Coverage coverage() {
            return switch (cut) {
                case BANDANA -> Coverage.LOWER_FACE;
                case GOALIE -> Coverage.FACE;
                case BALACLAVA -> Coverage.EYES_ONLY;
                default -> Coverage.NONE;
            };
        }
        public boolean dress() {
            return switch (cut) {
                case SLIP, KNIT_DRESS, CRYSTAL_DRESS, STRAPLESS -> true;
                default -> false;
            };
        }
        public float skirtLength() {
            return switch (cut) {
                case UTILITY_SKIRT, SLIP -> 4.6f;
                case MINI_SKIRT, STRAPLESS -> 4.1f;
                case KNIT_DRESS, CRYSTAL_DRESS -> 5.1f;
                case PENCIL_SKIRT -> 6.8f;
                case MAXI_SKIRT -> 10.8f;
                default -> 0;
            };
        }
        public boolean openShoe() {
            return switch (cut) {
                case SANDAL, SLIDE, DOUBLE_STRAP, STILETTO, PUMP -> true;
                default -> false;
            };
        }
        /** Eligible branches for world placement. Stock and payment remain with the operator. */
        public List<String> sources() {
            return switch (market) {
                case ISSUED -> List.of();
                case T1 -> List.of("RERUN-01", "RERUN-02", "FAC-048", "FAC-064");
                case T2 -> tags.contains("resort") || tags.contains("athletic")
                        ? List.of("FAC-030", "FAC-064") : List.of("FAC-030");
                case T3 -> fine() ? List.of("FAC-070", "FAC-101")
                        : tags.contains("smart/formal") ? List.of("FAC-011", "FAC-048")
                        : tags.contains("evening") || tags.contains("resort") ? List.of("FAC-011", "FAC-064")
                        : List.of("FAC-011");
            };
        }
    }

    public static Style find(int id) { return Registry.BY_ID.get(id); }
    public static Style named(String sku) { return Registry.BY_SKU.get(sku); }
    public static Style legacy(String exactKey) { return Registry.ALIASES.get(exactKey); }
    public static Collection<Style> all() { return Collections.unmodifiableCollection(Registry.BY_ID.values()); }

    /** Immutable and safe to share with async skin construction, headshots and ragdolls. */
    public static final class Fit {
        public static final Fit EMPTY = new Fit(new Style[Position.values().length]);
        private final Style[] models;
        private final long key;

        private Fit(Style[] models) {
            this.models = models;
            long k = 0;
            for (Style m : models) k = (k ^ (m == null ? 0 : m.id)) * 0x100000001B3L;
            key = k;
        }
        public long key() { return key; }
        public Style at(Position p) { return models[p.ordinal()]; }
        public boolean has(Position p) { return at(p) != null; }
        public boolean cut(Position p, Cut cut) { Style s = at(p); return s != null && s.cut == cut; }

        public static Fit of(Collection<Style> styles) {
            if (styles.isEmpty()) return EMPTY;
            Style[] models = new Style[EMPTY.models.length];
            for (Style s : styles) {
                int i = s.position.ordinal();
                if (models[i] != null) throw new IllegalArgumentException("Duplicate " + s.slot());
                models[i] = s;
            }
            Fit fit = new Fit(models);
            if (fit.refusal() != null) throw new IllegalArgumentException(fit.refusal());
            return fit;
        }
        public String refusal() {
            Style base = at(Position.BASE);
            if (base != null && base.dress() && has(Position.LEGS)) return "Remove the bottoms or the dress first.";
            if (cut(Position.MASK, Cut.GOALIE) && (has(Position.HAT) || has(Position.EYES)))
                return "The hockey mask needs clear space around the head and eyes.";
            return null;
        }
        int[] appendTo(int[] base) {
            if (this == EMPTY) return base;
            int[] v = Arrays.copyOf(base, base.length + models.length);
            for (int i = 0; i < models.length; i++) if (models[i] != null) v[base.length + i] = models[i].id;
            return v;
        }
        static Fit read(int[] data, int offset) {
            if (data.length < offset + EMPTY.models.length) return EMPTY;
            var styles = new EnumMap<Position, Style>(Position.class);
            for (int i = 0; i < EMPTY.models.length; i++) if (data[offset + i] != 0) {
                Style style = find(data[offset + i]);
                if (style != null && style.position.ordinal() == i) styles.put(style.position, style);
            }
            return of(styles.values());
        }
    }

    /** Loaded on first clothing lookup, independent of the active city, save system and GL context. */
    private static final class Registry {
        static final Map<Integer, Style> BY_ID = new LinkedHashMap<>();
        static final Map<String, Style> BY_SKU = new LinkedHashMap<>(), ALIASES = new LinkedHashMap<>();

        static {
            try (var in = Apparel.class.getResourceAsStream("/data/clothing.json")) {
                if (in == null) throw new IllegalStateException("Missing clothing catalog");
                var root = Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                read(root, "catalog", false);
                read(root, "issued", true);
            } catch (IOException e) { throw new IllegalStateException("Cannot load clothing catalog", e); }
        }
        @SuppressWarnings("unchecked")
        private static void read(Map<String, Object> root, String group, boolean issued) {
            for (var row : (List<Map<String, Object>>) root.get(group)) {
                if (issued && !row.containsKey("id")) continue; // standalone equipment or legacy uniform
                int id = number(row, "id");
                var model = (Map<String, Object>) row.get("model");
                if (model == null) throw new IllegalArgumentException("CL-" + id + " has no model");
                var look = issued ? row : (Map<String, Object>) row.get("look");
                String sub = field(row, "sub");
                Style style = new Style(id, field(model, "sku"), field(row, "name"), Position.from(sub),
                        Cut.valueOf(field(model, "cut")), Material.valueOf(field(model, "material")),
                        swatch(look, "swatch"), swatch(model, "trim"), swatch(model, "accent"),
                        Graphic.valueOf(field(model, "graphic")), number(model, "index"), number(model, "color"),
                        issued ? "FAM-" + id : field(row, "family"), issued ? "BR-000" : field(row, "brand"),
                        issued ? Market.ISSUED : Market.valueOf(field(row, "tier")), issued ? 0 : number(row, "price"),
                        field(row, "design"), issued ? List.of("uniform") : List.copyOf((List<String>) row.get("tags")),
                        issued ? field(row, "role") : "");
                if (!issued && style.price <= 0 || style.dress() != sub.equals("Dress")
                        || issued && !style.sku.equals(field(row, "sku")))
                    throw new IllegalArgumentException("Inconsistent definition " + style.code());
                if (BY_ID.putIfAbsent(id, style) != null || BY_SKU.putIfAbsent(style.sku, style) != null)
                    throw new IllegalArgumentException("Duplicate garment " + style.code() + " " + style.sku);
                if (row.get("legacy") instanceof String alias && ALIASES.putIfAbsent(alias, style) != null)
                    throw new IllegalArgumentException("Duplicate migration key " + alias);
            }
        }
        private static String field(Map<String, Object> d, String key) {
            if (d.get(key) instanceof String s && !s.isBlank()) return s;
            throw new IllegalArgumentException("Missing clothing field " + key);
        }
        private static int number(Map<String, Object> d, String key) { return ((Number) d.get(key)).intValue(); }
        private static int swatch(Map<String, Object> d, String key) {
            String rgb = field(d, key);
            if (rgb.length() != 6) throw new IllegalArgumentException("Expected RGB for " + key);
            return Integer.parseInt(rgb, 16);
        }
    }
}
