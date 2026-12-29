package rpg.render;

import rpg.objects.Furniture;
import java.util.List;
import static rpg.render.Furnishings.*;

/** The things people actually work: cases, doors that open, lids, lamps. Front is -Z, origin at the middle of the floor cell. */
public final class SmartModels {
    private SmartModels() {}
    /** A door on its hinge: where the hinge is, which way the leaf runs from it (+1 right, -1 left), how far it swings. */
    public record Leaf(String key, float x, float y, float z, int run, float swing, java.util.function.Supplier<Props.Layer[]> model) {
        public Leaf(String key, float x, float z, int run, float swing, java.util.function.Supplier<Props.Layer[]> model) { this(key, x, 0, z, run, swing, model); }
        /** David: run 0 ain't a door, it's a lid. Hinge at the back, front edge comes up. */
        public boolean lid() { return run == 0; }
    }

    private static final int STEEL = 0x59636B, STEEL_DARK = 0x3A4249, STEEL_LIGHT = 0x7C878F, ENAMEL = 0xE6E3D8, INK = 0x1D2126, FELT = 0x27313A, CHROME = 0xC5CBD0;

    private static Props.Layer paint(Meshes.Boxes b) { return new Props.Layer(b, .46f, .12f, 0); }
    private static Props.Layer shine(Meshes.Boxes b) { return new Props.Layer(b, .24f, .85f, 0); }

    // ------------------------------------------------------------------ what's got doors
    public static List<Leaf> leaves(Furniture f) {
        float w = f.facing % 2 == 0 ? f.width() : f.depth(), h = f.h;
        return switch (kind(f)) {
            case "wardrobe" -> {
                float tw = w - .1f, th = Math.min(2.2f, h - .1f);
                yield List.of(new Leaf("wardrobe:l:" + w + ":" + h, -tw / 2 + .02f, -.31f, 1, 1.9f, () -> wardrobeLeaf(tw / 2 - .024f, th, 1)),
                        new Leaf("wardrobe:r:" + w + ":" + h, tw / 2 - .02f, -.31f, -1, 1.9f, () -> wardrobeLeaf(tw / 2 - .024f, th, -1)));
            }
            case "locker" -> {
                int bays = Math.max(1, Math.round(w)); float bay = (w - .08f) / bays;
                var l = new java.util.ArrayList<Leaf>();
                for (int i = 0; i < bays; i++) l.add(new Leaf("locker:" + bay + ":" + h, -w / 2 + .04f + i * bay + .02f, -.32f, 1, 1.95f, () -> lockerLeaf(bay - .04f, lockerTop(h))));
                yield l;
            }
            case "fridge" -> List.of(new Leaf("fridge", -.38f, -.34f, 1, 1.75f, SmartModels::fridgeLeaf));
            case "safe" -> List.of(new Leaf("safe", -.27f, -.3f, 1, 1.9f, SmartModels::safeLeaf));
            default -> StorageModels.leaves(kind(f));
        };
    }
    /** Which of these a piece is drawn as ("" for none of them). */
    public static String kind(Furniture f) {
        if (f.interior == InteriorModel.FRIDGE) return "fridge";
        if (f.interior != null) return "";
        if (f.kind == Furniture.Kind.DRESSER) return f.name != null && f.name.toLowerCase(java.util.Locale.ROOT).contains("locker") ? "locker" : "";
        return kind(f.kind);
    }
    /** By kind alone, before there's a piece to ask. */
    public static String kind(Furniture.Kind kind) {
        return switch (kind) {
            case WARDROBE -> "wardrobe"; case SAFE -> "safe"; case JEWEL_CASE -> "jewels"; case VENDING -> "vending"; case JUKEBOX -> "jukebox";
            case DUMBBELLS -> "dumbbells"; case FLOOR_LAMP -> "lamp";
            case LOCKBOX -> "lockbox"; case FOOTLOCKER -> "footlocker"; case TRUNK -> "trunk"; case CABINET -> "cabinet";
            default -> "";
        };
    }
    public static Props.Layer[] of(Furniture f, float w, float d) {
        if (f.interior == null && f.state != 0) switch (f.kind) {
            case ALARM_PANEL: return alarmPanel(f.state);
            case CCTV_CAMERA: return cctvCamera(f.h, false);
            case FOOTAGE_COMPUTER: return footageComputer(false);
            case SHELVES: return Props.retailShelves(w, d, f.h, rpg.objects.Wreckage.seed(f), 4 - f.state);
            default: break;
        }
        return switch (kind(f)) {
            case "wardrobe" -> wardrobe(w - .1f, Math.min(2.2f, f.h - .1f));
            case "locker" -> locker(w, lockerTop(f.h));
            case "fridge" -> fridge();
            case "safe" -> safe();
            case "jewels" -> jewelCase(w);
            case "vending" -> vending();
            case "jukebox" -> jukebox(f.state == 1);
            case "dumbbells" -> dumbbells();
            case "lamp" -> lamp(f.state != 0);
            default -> StorageModels.of(kind(f), f.state != 0);
        };
    }
    private static float lockerTop(float h) { return Math.min(1.92f, h - .06f); }

    // ------------------------------------------------------------------ wardrobe
    /** Hollow, with a rail in it. It used to be a solid block with doors drawn on. */
    private static Props.Layer[] wardrobe(float w, float h) {
        Meshes.Boxes wd = new Meshes.Boxes(), m = new Meshes.Boxes(), c = new Meshes.Boxes();
        float d = .6f, side = .035f;
        for (int s : new int[]{-1, 1}) wd.rgb(s * (w / 2 - side / 2), h / 2 + .03f, 0, side, h - .06f, d, WALNUT);
        wd.rgb(0, h / 2 + .03f, d / 2 - .012f, w - .02f, h - .06f, .024f, shade(WALNUT, .72f));
        wd.rgb(0, .1f, 0, w, .06f, d, WALNUT_DARK);
        wd.rgb(0, h - .03f, 0, w + .07f, .07f, d + .05f, WALNUT_DARK);
        wd.rgb(0, h + .015f, 0, w + .02f, .03f, d, WALNUT);
        wd.rgb(0, h - .3f, 0, w - .07f, .024f, d - .04f, WALNUT);
        for (int s : new int[]{-1, 1}) for (int t : new int[]{-1, 1}) wd.rgb(s * (w / 2 - .06f), .035f, t * (d / 2 - .06f), .09f, .07f, .09f, WALNUT_DARK);
        m.rgb(0, h - .4f, 0, w - .08f, .026f, .026f, BRASS);
        int[] cloth = {0x34465A, 0x8C3F38, 0xD8D0BC, 0x47604A, 0x2B2B30, 0xB99058, 0x6B5470, 0x7F98A8};
        int n = Math.max(5, Math.round((w - .2f) / .115f));
        for (int i = 0; i < n; i++) {
            float x = -w / 2 + .12f + i * (w - .24f) / (n - 1), len = .62f + .2f * ((i * 5 + 2) % 4) / 3f, top = h - .5f;
            int col = cloth[(i * 3 + 1) % cloth.length];
            m.rgb(x, h - .43f, 0, .008f, .07f, .008f, CHROME);                    // the hook
            wd.rgb(x, top + .012f, 0, .014f, .018f, .4f, OAK);                     // the hanger
            c.rgb(x, top - .03f, 0, .062f, .07f, .4f, col);                        // shoulders
            c.rgb(x, top - .06f - len / 2, 0, .055f, len, .36f, col);
            c.rgb(x, top - .1f - len * .4f, -.186f, .03f, len * .72f, .012f, shade(col, 1.22f)); // placket
            c.rgb(x, top - .06f - len, 0, .058f, .02f, .365f, shade(col, .74f));
        }
        for (int i = 0; i < Math.max(2, (int) (w / .36f)); i++) {                  // shoes along the bottom
            float x = -w / 2 + .2f + i * .34f;
            for (int s : new int[]{-1, 1}) { c.rgb(x + s * .055f, .165f, -.05f, .082f, .055f, .24f, i % 2 == 0 ? 0x2A2320 : 0xC9C2B2); c.rgb(x + s * .055f, .21f, .03f, .078f, .05f, .1f, i % 2 == 0 ? 0x3A302A : 0xDDD7CA); }
        }
        for (int i = 0; i < 3; i++) c.rgb(-w / 2 + .24f + i * .34f, h - .235f + .02f * (i % 2), .02f, .28f, .1f + .04f * (i % 2), .36f, cloth[(i * 2 + 3) % cloth.length]);
        return new Props.Layer[]{wood(wd), metal(m), cloth(c)};
    }
    private static Props.Layer[] wardrobeLeaf(float w, float h, int run) {
        Meshes.Boxes wd = new Meshes.Boxes(), m = new Meshes.Boxes(), glass = new Meshes.Boxes();
        float mid = h / 2 + .03f, tall = h - .22f, x = run * w / 2;
        wd.rgb(x, mid, 0, w, tall, .026f, WALNUT);
        for (int s : new int[]{-1, 1}) wd.rgb(x + s * (w / 2 - .035f), mid, -.018f, .07f, tall, .014f, shade(WALNUT, 1.12f));
        for (float y : new float[]{mid - tall / 2 + .045f, mid - tall * .16f, mid + tall / 2 - .045f}) wd.rgb(x, y, -.018f, w - .12f, .09f, .014f, shade(WALNUT, 1.12f));
        wd.rgb(x, mid - tall * .33f, -.016f, w - .22f, tall * .22f, .008f, shade(WALNUT, .88f));
        wd.rgb(x, mid + tall * .17f, -.016f, w - .22f, tall * .5f, .008f, shade(WALNUT, .88f));
        glass.rgb(x, mid + tall * .1f, .016f, w - .16f, tall * .62f, .006f, 0xA9BCC6);   // a mirror on the inside
        m.rgb(run * (w - .045f), mid - .02f, -.045f, .018f, .17f, .018f, BRASS);
        for (int s : new int[]{-1, 1}) m.rgb(run * (w - .045f), mid - .02f + s * .07f, -.032f, .016f, .018f, .03f, BRASS);
        for (float y : new float[]{mid - tall * .36f, mid + tall * .36f}) m.rgb(0, y, 0, .024f, .09f, .036f, BRASS);
        return new Props.Layer[]{wood(wd), metal(m), glass(glass)};
    }

    // ------------------------------------------------------------------ weapons locker
    private static Props.Layer[] locker(float w, float h) {
        Meshes.Boxes p = new Meshes.Boxes(), in = new Meshes.Boxes(), m = new Meshes.Boxes(), tag = new Meshes.Boxes();
        float d = .62f; int bays = Math.max(1, Math.round(w)); float bay = (w - .08f) / bays;
        p.rgb(0, .05f, .02f, w - .1f, .1f, d - .08f, INK);
        p.rgb(0, h - .02f, 0, w - .04f, .04f, d + .02f, STEEL_DARK);
        p.rgb(0, .12f, 0, w - .08f, .04f, d, STEEL);
        in.rgb(0, h / 2 + .05f, d / 2 - .02f, w - .1f, h - .16f, .02f, FELT);
        for (int i = 0; i <= bays; i++) p.rgb(-w / 2 + .04f + i * bay, h / 2 + .05f, 0, .028f, h - .12f, d, STEEL);
        for (int i = 0; i < bays; i++) {
            float x = -w / 2 + .04f + (i + .5f) * bay;
            p.rgb(x, h - .34f, .02f, bay - .03f, .022f, d - .06f, STEEL_DARK);
            in.rgb(x, .155f, .01f, bay - .05f, .03f, d - .1f, FELT);
            in.rgb(x, .62f, d / 2 - .1f, bay - .06f, .07f, .14f, FELT);            // notches for long guns
            in.rgb(x, 1.18f, d / 2 - .08f, bay - .06f, .06f, .1f, FELT);
            for (int k = -2; k <= 2; k++) { in.rgb(x + k * bay * .17f, 1.225f, d / 2 - .09f, .022f, .04f, .1f, shade(FELT, 1.5f)); in.rgb(x + k * bay * .17f, .67f, d / 2 - .1f, .022f, .04f, .14f, shade(FELT, 1.5f)); }
            for (int k = 0; k < 3; k++) m.rgb(x - bay * .26f + k * bay * .26f, h - .42f, d / 2 - .055f, .014f, .014f, .07f, CHROME); // pistol pegs
            for (int k = 0; k < 2; k++) {                                          // ammunition tins
                in.rgb(x - bay * .2f + k * bay * .4f, h - .255f, .06f, bay * .28f, .12f, .24f, k == 0 ? 0x5C6140 : 0x6E5A3A);
                tag.rgb(x - bay * .2f + k * bay * .4f, h - .25f, -.063f, bay * .16f, .05f, .004f, 0xE0D29A);
            }
        }
        return new Props.Layer[]{paint(p), cloth(in), shine(m), paint(tag)};
    }
    private static Props.Layer[] lockerLeaf(float w, float h) {
        Meshes.Boxes p = new Meshes.Boxes(), m = new Meshes.Boxes(), tag = new Meshes.Boxes();
        float mid = h / 2 + .05f, tall = h - .2f, x = w / 2;
        p.rgb(x, mid, 0, w, tall, .024f, STEEL);
        p.rgb(x, mid, -.014f, w - .1f, tall - .1f, .008f, STEEL_LIGHT);
        p.rgb(x, mid, -.02f, w - .13f, tall - .13f, .006f, STEEL);
        for (int g : new int[]{0, 1}) for (int i = 0; i < 5; i++) {
            float y = g == 0 ? mid + tall / 2 - .17f - i * .034f : mid - tall / 2 + .17f + i * .034f;
            p.rgb(x, y, -.026f, w * .46f, .012f, .012f, INK); p.rgb(x, y + .012f, -.03f, w * .46f, .01f, .014f, STEEL_LIGHT);
        }
        tag.rgb(x, mid + tall * .22f, -.027f, w * .3f, .07f, .008f, 0xE9E4D2); tag.rgb(x, mid + tall * .225f, -.032f, w * .22f, .012f, .004f, 0x36403C);
        m.rgb(w - .1f, mid, -.032f, .07f, .22f, .02f, CHROME); m.rgb(w - .1f, mid + .02f, -.055f, .024f, .13f, .026f, STEEL_DARK);
        m.rgb(w - .1f, mid - .075f, -.045f, .03f, .03f, .01f, BRASS);
        for (float y : new float[]{mid - tall * .38f, mid, mid + tall * .38f}) m.rgb(0, y, -.004f, .026f, .11f, .036f, STEEL_DARK);
        return new Props.Layer[]{paint(p), shine(m), paint(tag)};
    }

    // ------------------------------------------------------------------ fridge
    private static Props.Layer[] fridge() {
        Meshes.Boxes e = new Meshes.Boxes(), in = new Meshes.Boxes(), m = new Meshes.Boxes(), lit = new Meshes.Boxes(), food = new Meshes.Boxes();
        float h = 1.86f, d = .68f;
        for (int s : new int[]{-1, 1}) { e.rgb(s * .385f, h / 2 + .03f, 0, .05f, h - .06f, d, ENAMEL); in.rgb(s * .356f, h / 2 + .04f, -.01f, .01f, h - .16f, d - .08f, 0xF4F4EF); }
        e.rgb(0, h - .03f, 0, .82f, .06f, d, ENAMEL); e.rgb(0, .11f, 0, .82f, .06f, d, ENAMEL);
        e.rgb(0, h / 2, d / 2 - .02f, .8f, h - .06f, .04f, shade(ENAMEL, .86f));
        in.rgb(0, h / 2 + .04f, d / 2 - .045f, .7f, h - .16f, .01f, 0xF4F4EF);
        m.rgb(0, .045f, -.02f, .76f, .07f, d - .06f, INK);
        lit.rgb(0, h - .07f, -.05f, .34f, .02f, .16f, 0xFFF6DC);
        float[] shelf = {.5f, .84f, 1.16f, 1.46f};
        for (float y : shelf) { m.rgb(0, y, -.02f, .7f, .012f, d - .14f, CHROME); m.rgb(0, y + .012f, -d / 2 + .06f, .7f, .026f, .012f, CHROME); }
        in.rgb(0, .29f, -.03f, .68f, .26f, d - .16f, 0xD6E4E4); m.rgb(0, .37f, -d / 2 + .045f, .24f, .02f, .02f, CHROME);
        int[] col = {0xB23A32, 0xE0B040, 0x4F8A50, 0xEDE6D2, 0x7A5030, 0x3C6FA0};
        for (int s = 0; s < 3; s++) for (int k = 0; k < 4 - s % 2; k++) {
            float x = -.24f + k * .165f, tall = .1f + .05f * ((s * 3 + k * 2) % 4), y = shelf[s] + .008f;
            int c = col[(s * 2 + k) % col.length];
            food.rgb(x, y + tall / 2, -.04f, .1f, tall, .13f, c);
            food.rgb(x, y + tall * .52f, -.107f, .085f, tall * .4f, .006f, 0xF3ECD9);
            if (tall > .18f) food.rgb(x, y + tall + .02f, -.04f, .04f, .04f, .05f, 0xE8E4DA);
        }
        food.rgb(-.1f, shelf[3] + .05f, -.02f, .36f, .09f, .22f, 0xE8E2CE); food.rgb(-.1f, shelf[3] + .102f, -.02f, .37f, .016f, .23f, 0x7C9CB8);
        return new Props.Layer[]{paint(e), new Props.Layer(in, .6f, 0, .05f), shine(m), glow(lit, 2.2f), new Props.Layer(food, .7f, 0, 0)};
    }
    private static Props.Layer[] fridgeLeaf() {
        Meshes.Boxes e = new Meshes.Boxes(), m = new Meshes.Boxes(), in = new Meshes.Boxes(), food = new Meshes.Boxes();
        float w = .76f, h = 1.7f, mid = .99f, x = w / 2;
        e.rgb(x, mid, 0, w, h, .06f, ENAMEL); e.rgb(x, mid, -.034f, w - .06f, h - .06f, .01f, shade(ENAMEL, 1.05f));
        m.rgb(x, 1.42f, -.041f, w - .04f, .012f, .006f, 0xB4B2A8);
        m.rgb(w - .08f, 1.1f, -.085f, .028f, .46f, .026f, CHROME); for (int s : new int[]{-1, 1}) m.rgb(w - .08f, 1.1f + s * .21f, -.058f, .03f, .036f, .04f, CHROME);
        m.rgb(.13f, 1.64f, -.043f, .13f, .036f, .008f, CHROME);
        in.rgb(x, mid, .034f, w - .1f, h - .12f, .01f, 0xF4F4EF);
        for (float y : new float[]{.42f, .84f, 1.26f}) {
            in.rgb(x, y, .085f, w - .16f, .02f, .1f, 0xE2E8E8); m.rgb(x, y + .07f, .132f, w - .16f, .014f, .01f, CHROME);
            for (int k = 0; k < 4; k++) food.rgb(.17f + k * .14f, y + .1f + .01f * (k % 2), .085f, .072f, .18f + .03f * (k % 2), .07f, new int[]{0xE9E2D0, 0xC24A38, 0x5C8A4E, 0xD9A53A}[(k + (int) (y * 7)) % 4]);
        }
        // two magnets and a list nobody reads
        food.rgb(.46f, 1.2f, -.042f, .14f, .19f, .003f, 0xF6F1DF); food.rgb(.46f, 1.28f, -.046f, .03f, .03f, .008f, 0xB03A30);
        for (int i = 0; i < 4; i++) food.rgb(.45f, 1.235f - i * .03f, -.045f, .08f - .012f * (i % 3), .006f, .002f, 0x57606A);
        food.rgb(.27f, 1.3f, -.044f, .045f, .045f, .01f, 0x3D7A8C);
        return new Props.Layer[]{paint(e), shine(m), new Props.Layer(in, .6f, 0, .04f), new Props.Layer(food, .7f, 0, 0)};
    }

    // ------------------------------------------------------------------ safe
    private static Props.Layer[] safe() {
        Meshes.Boxes p = new Meshes.Boxes(), in = new Meshes.Boxes(), m = new Meshes.Boxes();
        float w = .66f, h = .78f, d = .6f, t = .06f, y = .06f + h / 2;
        for (int s : new int[]{-1, 1}) p.rgb(s * (w / 2 - t / 2), y, 0, t, h, d, 0x2F3B38);
        for (int s : new int[]{-1, 1}) p.rgb(0, y + s * (h / 2 - t / 2), 0, w, t, d, 0x2F3B38);
        p.rgb(0, y, d / 2 - t / 2, w, h, t, 0x2F3B38);
        p.rgb(0, .06f + h + .006f, 0, w - .08f, .012f, d - .08f, 0x43534E);
        for (int s : new int[]{-1, 1}) for (int q : new int[]{-1, 1}) m.rgb(s * (w / 2 - .08f), .03f, q * (d / 2 - .08f), .09f, .06f, .09f, INK);
        for (int s : new int[]{-1, 1}) { p.rgb(s * (w / 2 - .03f), y, -d / 2 - .004f, .012f, h - .06f, .008f, 0xB08A3A); p.rgb(0, y + s * (h / 2 - .03f), -d / 2 - .004f, w - .06f, .012f, .008f, 0xB08A3A); }
        in.rgb(0, y, d / 2 - t - .005f, w - 2 * t, h - 2 * t, .01f, 0x5A2730); in.rgb(0, .06f + t + .008f, -.02f, w - 2 * t, .016f, d - t - .04f, 0x5A2730);
        m.rgb(0, y + .06f, .02f, w - 2 * t, .016f, d - t - .1f, STEEL_LIGHT);
        for (int i = 0; i < 2; i++) in.rgb(-.12f + i * .2f, y + .1f, .06f, .16f, .06f, .22f, i == 0 ? 0xC9B98E : 0x6B7C6A);   // papers and a ledger
        return new Props.Layer[]{paint(p), cloth(in), shine(m)};
    }
    private static Props.Layer[] safeLeaf() {
        Meshes.Boxes p = new Meshes.Boxes(), m = new Meshes.Boxes(), mark = new Meshes.Boxes();
        float w = .54f, y = .45f, x = w / 2;
        p.rgb(x, y, 0, w, .66f, .07f, 0x36443F); p.rgb(x, y, -.038f, w - .08f, .58f, .008f, 0x2B3733); p.rgb(x, y, .045f, w - .1f, .56f, .03f, STEEL);
        for (int s : new int[]{-1, 1}) { p.rgb(x + s * (w / 2 - .055f), y, -.044f, .009f, .53f, .005f, 0xB08A3A); p.rgb(x, y + s * .263f, -.044f, w - .1f, .009f, .005f, 0xB08A3A); }
        for (int k = -3; k <= 3; k++) { float span = .15f * (float) Math.sqrt(Math.max(0, 1 - k * k / 12.5f)); m.rgb(x - .06f, y + .08f + k * .021f, -.055f, span, .021f, .022f, CHROME); }
        for (int k = 0; k < 10; k++) { double a = k * Math.PI / 5; mark.rgb(x - .06f + (float) Math.sin(a) * .056f, y + .08f + (float) Math.cos(a) * .056f, -.068f, .008f, .008f, .004f, INK); }
        m.rgb(x - .06f, y + .08f, -.075f, .045f, .045f, .03f, STEEL_DARK); mark.rgb(x - .06f, y + .165f, -.05f, .01f, .018f, .01f, 0xD8483A);
        m.rgb(x + .14f, y + .02f, -.06f, .04f, .04f, .04f, STEEL_DARK); m.rgb(x + .14f, y - .03f, -.078f, .026f, .15f, .022f, CHROME);
        for (float by : new float[]{-.2f, 0, .2f}) m.rgb(w - .01f, y + by, .045f, .06f, .035f, .025f, CHROME);     // the bolts
        for (float hy : new float[]{-.22f, .22f}) m.rgb(-.002f, y + hy, -.01f, .036f, .1f, .06f, STEEL_DARK);
        return new Props.Layer[]{paint(p), shine(m), paint(mark)};
    }

    // ------------------------------------------------------------------ jewelry case
    static final float CASE_TOP = 1.04f, TRAY = .8f;
    /** The last layer is the glazing: that's what goes when somebody puts something through it. */
    private static Props.Layer[] jewelCase(float w) {
        Meshes.Boxes wd = new Meshes.Boxes(), m = new Meshes.Boxes(), v = new Meshes.Boxes(), lit = new Meshes.Boxes(), gl = new Meshes.Boxes();
        float tw = w - .08f, d = .62f;
        wd.rgb(0, .05f, .02f, tw - .08f, .1f, d - .1f, INK);
        wd.rgb(0, .42f, 0, tw, .64f, d, MAHOGANY_DARK);
        int panels = Math.max(1, Math.round(w)); float pw = tw / panels;
        for (int i = 0; i < panels; i++) {
            float x = -tw / 2 + (i + .5f) * pw;
            for (int s : new int[]{-1, 1}) { wd.rgb(x, .42f, s * (d / 2 + .006f), pw - .1f, .5f, .012f, MAHOGANY); wd.rgb(x, .42f, s * (d / 2 + .013f), pw - .2f, .4f, .006f, shade(MAHOGANY, 1.16f)); }
            m.rgb(x, .6f, d / 2 + .025f, .09f, .016f, .016f, GILT);                 // the staff's side opens
        }
        wd.rgb(0, .755f, 0, tw + .03f, .03f, d + .03f, MAHOGANY);
        v.rgb(0, TRAY - .015f, 0, tw - .05f, .03f, d - .05f, 0x1E2A44);
        for (int s : new int[]{-1, 1}) {
            for (int t : new int[]{-1, 1}) m.rgb(s * (tw / 2 - .012f), .905f, t * (d / 2 - .012f), .024f, .27f, .024f, GILT);
            m.rgb(0, CASE_TOP, s * (d / 2 - .012f), tw, .024f, .024f, GILT); m.rgb(s * (tw / 2 - .012f), CASE_TOP, 0, .024f, .024f, d, GILT);
            m.rgb(0, .778f, s * (d / 2 - .01f), tw, .016f, .02f, GILT);
        }
        lit.rgb(0, CASE_TOP - .016f, d / 2 - .035f, tw - .1f, .012f, .018f, 0xFFF1CF);
        // glass you see by its edges and what it catches
        for (int i = 0; i < panels; i++) {
            float x = -tw / 2 + (i + .5f) * pw;
            for (int k = 0; k < 4; k++) { gl.rgb(x - pw * .22f + k * .034f, CASE_TOP + .006f, -.16f + k * .05f, .014f, .003f, .06f, 0xE4F0F4); gl.rgb(x + pw * .12f + k * .026f, .86f + k * .034f, -d / 2 + .006f, .01f, .036f, .003f, 0xE4F0F4); }
            gl.rgb(x, CASE_TOP + .004f, -d / 2 + .03f, pw - .08f, .005f, .007f, 0xBFE0DC); gl.rgb(x, .79f, -d / 2 + .004f, pw - .08f, .007f, .005f, 0xBFE0DC);
        }
        return new Props.Layer[]{wood(wd), metal(m), cloth(v), glow(lit, 1.7f), glass(gl)};
    }
    /** What's laid out in it, one for one with the stock: 0 a ring, 1 a chain, 2 an amulet; the stone's colour (0: none). */
    static Props.Layer[] jewels(float w, int[][] pieces) {
        Meshes.Boxes m = new Meshes.Boxes(), v = new Meshes.Boxes(), gem = new Meshes.Boxes();
        float tw = w - .2f; int cols = Math.max(4, Math.round(w * 4));
        for (int i = 0; i < pieces.length && i < cols * 2; i++) {
            float x = -tw / 2 + (i % cols + .5f) * tw / cols, z = i < cols ? -.14f : .1f, y = TRAY; int stone = pieces[i][1];
            if (pieces[i][0] == 0) {
                v.rgb(x, y + .025f, z, .1f, .05f, .09f, 0x7C2436); v.rgb(x, y + .053f, z, .084f, .008f, .074f, 0x93304A);
                for (int k = 0; k < 8; k++) { double a = k * Math.PI / 4; m.rgb(x + (float) Math.cos(a) * .022f, y + .078f + (float) Math.sin(a) * .022f, z, .013f, .013f, .009f, GILT); }
                if (stone != 0) gem.rgb(x, y + .108f, z, .02f, .018f, .018f, stone);
            } else {
                v.rgb(x, y + .07f, z + .035f, .11f, .14f, .05f, 0xE3DCCB); v.rgb(x, y + .155f, z + .035f, .05f, .05f, .04f, 0xE3DCCB);
                for (int k = -4; k <= 4; k++) m.rgb(x + k * .0095f, y + .062f + .0052f * k * k, z + .006f, .011f, .011f, .008f, GILT);
                float drop = pieces[i][0] == 1 ? .016f : .03f;
                m.rgb(x, y + .05f, z + .004f, drop, drop * 1.2f, .01f, GILT);
                if (stone != 0) gem.rgb(x, y + .05f, z - .003f, drop * .62f, drop * .75f, .008f, stone);
            }
            v.rgb(x, y + .008f, z - .075f, .05f, .014f, .003f, 0xF7F2E4);           // the price nobody asks about
        }
        return new Props.Layer[]{shine(m), cloth(v), new Props.Layer(gem, .08f, .1f, .5f)};
    }

    // ------------------------------------------------------------------ vending machine
    private static Props.Layer[] vending() {
        Meshes.Boxes p = new Meshes.Boxes(), in = new Meshes.Boxes(), m = new Meshes.Boxes(), lit = new Meshes.Boxes(), pack = new Meshes.Boxes();
        float h = 1.88f, d = .72f; int red = 0xA8322C;
        p.rgb(0, h / 2 + .04f, .04f, .9f, h - .08f, d - .08f, red); p.rgb(0, h - .02f, 0, .92f, .04f, d, shade(red, .7f)); m.rgb(0, .045f, .02f, .84f, .09f, d - .08f, INK);
        for (int s : new int[]{-1, 1}) p.rgb(s * .435f, h / 2 + .04f, -.33f, .03f, h - .1f, .06f, shade(red, .8f));
        lit.rgb(0, 1.73f, -.338f, .82f, .17f, .02f, 0xFFE9B8); p.rgb(0, 1.73f, -.351f, .6f, .07f, .004f, red);
        for (int k = -4; k <= 4; k++) lit.rgb(k * .062f, 1.73f, -.355f, .034f, .04f, .003f, 0xFFF6E0);
        in.rgb(-.1f, 1.02f, -.318f, .6f, 1.2f, .02f, 0x15181B);
        int[] col = {0xC8423A, 0x3C78A8, 0xE2B13C, 0x4C9160, 0xEFE6D2, 0x8A4B9A};
        for (int row = 0; row < 5; row++) {
            float y = .5f + row * .235f;
            m.rgb(-.1f, y - .012f, -.345f, .58f, .014f, .05f, CHROME); lit.rgb(-.1f, y + .188f, -.334f, .56f, .008f, .01f, 0xFFF3D4);
            for (int c = 0; c < 4; c++) {
                float x = -.31f + c * .14f; int k = col[(row * 2 + c) % col.length];
                boolean can = row < 2;
                pack.rgb(x, y + (can ? .068f : .078f), -.352f, can ? .07f : .1f, can ? .13f : .152f, .035f, k);
                pack.rgb(x, y + .07f, -.371f, can ? .066f : .084f, .046f, .004f, shade(k, 1.4f));
                if (can) m.rgb(x, y + .136f, -.352f, .056f, .008f, .032f, CHROME);
                m.rgb(x, y - .012f, -.372f, .03f, .014f, .004f, 0xF2EDDC);
            }
        }
        for (int s : new int[]{-1, 1}) m.rgb(-.1f + s * .305f, 1.02f, -.352f, .016f, 1.22f, .05f, CHROME);
        in.rgb(.31f, 1.16f, -.34f, .17f, .62f, .02f, 0x23282C); lit.rgb(.31f, 1.4f, -.353f, .12f, .05f, .005f, 0x7CE0A0);
        for (int r = 0; r < 4; r++) for (int c = 0; c < 3; c++) m.rgb(.27f + c * .04f, 1.3f - r * .042f, -.356f, .03f, .03f, .012f, 0xDAD6C8);
        m.rgb(.31f, 1.08f, -.356f, .1f, .05f, .014f, CHROME); in.rgb(.31f, 1.08f, -.365f, .07f, .008f, .004f, 0x050607);
        m.rgb(.31f, .95f, -.356f, .06f, .06f, .014f, CHROME); in.rgb(.31f, .95f, -.365f, .006f, .036f, .004f, 0x050607);
        in.rgb(-.1f, .25f, -.335f, .52f, .2f, .02f, 0x101214); m.rgb(-.1f, .29f, -.352f, .5f, .11f, .012f, STEEL_DARK); m.rgb(-.1f, .245f, -.36f, .5f, .016f, .02f, CHROME);
        return new Props.Layer[]{paint(p), new Props.Layer(in, .5f, .1f, 0), shine(m), glow(lit, 1.5f), new Props.Layer(pack, .5f, 0, .16f)};
    }

    // ------------------------------------------------------------------ jukebox
    private static Props.Layer[] jukebox(boolean on) {
        Meshes.Boxes wd = new Meshes.Boxes(), m = new Meshes.Boxes(), a = new Meshes.Boxes(), b = new Meshes.Boxes(), in = new Meshes.Boxes();
        float d = .56f;
        wd.rgb(0, .06f, 0, .84f, .12f, d, WALNUT_DARK); wd.rgb(0, .5f, .02f, .8f, .8f, d - .06f, WALNUT);
        // the arch, course by course
        for (int k = 0; k < 14; k++) { float u = (k + .5f) / 14, y = .9f + u * .62f, w = .8f * (float) Math.sqrt(Math.max(.02f, 1 - Math.pow(u, 3.1))); wd.rgb(0, y, .03f, w, .0455f, d - .1f, WALNUT); }
        for (int s : new int[]{-1, 1}) { a.rgb(s * .34f, .52f, -.245f, .06f, .74f, .04f, 0xFF8A2A); m.rgb(s * .385f, .52f, -.24f, .018f, .78f, .05f, CHROME); m.rgb(s * .3f, .52f, -.25f, .014f, .74f, .04f, CHROME); }
        for (int k = 0; k <= 16; k++) {
            double t = Math.PI * k / 16; float x = (float) Math.cos(t) * .335f, y = .9f + (float) Math.sin(t) * .52f;
            (k % 4 < 2 ? a : b).rgb(x, y, -.215f, .068f, .068f, .04f, k % 4 < 2 ? 0xFF8A2A : 0xE8436A);
            m.rgb((float) Math.cos(t) * .288f, .9f + (float) Math.sin(t) * .465f, -.225f, .042f, .042f, .03f, CHROME);
        }
        in.rgb(0, 1.06f, -.215f, .5f, .34f, .02f, 0x14100E);
        for (int k = 0; k < 9; k++) { m.rgb(-.18f + k * .045f, 1.03f, -.232f, .008f, .2f, .014f, k == 4 ? GILT : 0x2C2F33); }
        for (int k = -3; k <= 3; k++) in.rgb(0, 1.03f + k * .024f, -.243f, .17f * (float) Math.sqrt(1 - k * k / 12.3f), .024f, .006f, 0x0A0A0B);
        b.rgb(0, 1.03f, -.249f, .05f, .05f, .004f, 0xE8436A);
        in.rgb(0, .82f, -.255f, .54f, .13f, .03f, 0xEDE3C6);
        for (int r = 0; r < 2; r++) for (int c = 0; c < 5; c++) { in.rgb(-.2f + c * .1f, .845f - r * .05f, -.273f, .08f, .03f, .004f, 0xFBF5E2); in.rgb(-.2f + c * .1f, .845f - r * .05f, -.276f, .06f, .005f, .002f, 0xA8322C); }
        for (int k = 0; k < 8; k++) m.rgb(-.19f + k * .054f, .73f, -.275f, .036f, .026f, .03f, 0xEDE8DA);
        in.rgb(0, .42f, -.24f, .5f, .5f, .02f, 0x3A1A18);
        for (int k = -4; k <= 4; k++) m.rgb(k * .054f, .42f, -.256f, .012f, .5f, .014f, CHROME);
        for (int k = 0; k < 3; k++) m.rgb(0, .26f + k * .16f, -.262f, .5f, .012f, .014f, CHROME);
        m.rgb(.22f, .655f, -.262f, .05f, .05f, .012f, CHROME);
        float e = on ? 3.1f : .22f;
        return new Props.Layer[]{wood(wd), shine(m), new Props.Layer(in, .6f, 0, on ? .12f : 0), glow(a, e), glow(b, e)};
    }

    // ------------------------------------------------------------------ dumbbells
    private static Props.Layer[] dumbbells() {
        Meshes.Boxes p = new Meshes.Boxes(), m = new Meshes.Boxes(), r = new Meshes.Boxes();
        for (int s : new int[]{-1, 1}) { p.rgb(s * .43f, .42f, .08f, .05f, .84f, .06f, INK); p.rgb(s * .43f, .03f, 0, .05f, .06f, .6f, INK); p.rgb(s * .43f, .4f, -.06f, .05f, .05f, .26f, INK); p.rgb(s * .43f, .79f, 0, .05f, .05f, .22f, INK); }
        for (float[] row : new float[][]{{.42f, -.1f}, {.81f, .02f}}) {
            for (int s : new int[]{-1, 1}) p.rgb(0, row[0], row[1] + s * .085f, .86f, .035f, .035f, 0xB3402F);
            boolean top = row[0] > .6f; int n = top ? 4 : 3;
            for (int i = 0; i < n; i++) { if (top && i == 1) continue; bell(m, r, -.3f + i * .6f / (n - 1), row[0] + .075f, row[1], top ? .82f : 1.1f, true); }
        }
        return new Props.Layer[]{paint(p), shine(m), new Props.Layer(r, .88f, 0, 0)};
    }
    private static void bell(Meshes.Boxes m, Meshes.Boxes r, float x, float y, float z, float k, boolean alongZ) {
        for (int s : new int[]{-1, 1}) for (int i = 0; i < 2; i++) {
            float o = s * (.075f + i * .032f) * k, big = (i == 0 ? .115f : .092f) * k, t = .03f * k;
            for (float[] q : new float[][]{{big, big * .56f}, {big * .56f, big}, {big * .82f, big * .82f}}) r.rgb(x + (alongZ ? 0 : o), y, z + (alongZ ? o : 0), alongZ ? q[0] : t, q[1], alongZ ? t : q[0], i == 0 ? 0x25282C : 0x33373C);
        }
        m.rgb(x, y, z, alongZ ? .026f : .15f * k, .026f, alongZ ? .15f * k : .026f, CHROME);
    }
    /** One in the fist. */
    static Props.Layer[] dumbbell() { Meshes.Boxes m = new Meshes.Boxes(), r = new Meshes.Boxes(); bell(m, r, 0, 0, 0, .8f, false); return new Props.Layer[]{shine(m), new Props.Layer(r, .88f, 0, 0)}; }
    /** The card, while it's out. */
    static Props.Layer[] card() { Meshes.Boxes b = new Meshes.Boxes(), g = new Meshes.Boxes(); b.rgb(0, 0, 0, .085f, .004f, .054f, 0x1F4B3A); g.rgb(-.022f, .003f, 0, .014f, .002f, .012f, 0xD9B65A); g.rgb(0, .003f, .018f, .06f, .002f, .005f, 0xEDE6D0); return new Props.Layer[]{paint(b), shine(g)}; }

    // ------------------------------------------------------------------ floor lamp
    private static Props.Layer[] lamp(boolean on) {
        Meshes.Boxes m = new Meshes.Boxes(), c = new Meshes.Boxes(), bulb = new Meshes.Boxes();
        for (float[] q : new float[][]{{.32f, .2f}, {.2f, .32f}, {.28f, .28f}}) m.rgb(0, .018f, 0, q[0], .036f, q[1], BRASS);
        m.rgb(0, .05f, 0, .09f, .03f, .09f, BRASS); m.rgb(0, .76f, 0, .026f, 1.42f, .026f, BRASS); m.rgb(0, .92f, 0, .042f, .05f, .042f, BRASS);
        for (int k = 0; k < 7; k++) { float w = .25f + (6 - k) * .026f, y = 1.4f + k * .048f; int col = shade(0xE7D3A6, k == 0 || k == 6 ? .72f : 1); c.rgb(0, y, 0, w, .05f, w * .62f, col); c.rgb(0, y, 0, w * .62f, .05f, w, col); c.rgb(0, y, 0, w * .86f, .05f, w * .86f, col); }
        m.rgb(0, 1.76f, 0, .024f, .05f, .024f, BRASS);
        m.rgb(.11f, 1.3f, 0, .004f, .16f, .004f, BRASS); m.rgb(.11f, 1.21f, 0, .016f, .022f, .016f, BRASS);
        bulb.rgb(0, 1.385f, 0, .18f, .012f, .18f, 0xFFE2A8);
        return new Props.Layer[]{metal(m), new Props.Layer(c, .95f, 0, on ? 1.25f : 0), glow(bulb, on ? 2.6f : 0)};
    }
}
