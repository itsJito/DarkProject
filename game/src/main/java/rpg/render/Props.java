package rpg.render;

import java.util.Random;
import rpg.objects.Furniture;

/**
 * The models of the test map's objects - furniture, workstations, door leaves - built from coloured boxes, in metres, with
 * the footprint's middle on the floor at the origin and the front toward -z. Each model is a few layers, one per
 * material (wood, metal, something glowing), drawn untinted.
 */
public final class Props {
    private Props() {}

    /** One material's boxes. */
    public record Layer(Meshes.Boxes boxes, float rough, float metal, float emissive) {}

    private static Layer wood(Meshes.Boxes b) { return new Layer(b, 0.82f, 0, 0); }
    private static Layer metal(Meshes.Boxes b) { return new Layer(b, 0.38f, 0.75f, 0); }
    private static Layer glow(Meshes.Boxes b, float e) { return new Layer(b, 0.9f, 0, e); }
    private static Layer stone(Meshes.Boxes b) { return new Layer(b, 0.92f, 0, 0); }

    // ------------------------------------------------------------------ torches, traps, fences, nets
    /** A wall torch in an iron sconce: the bracket against the wall (at +z), the shaft, the pitch-soaked head. */
    public static Layer[] torch() {
        Meshes.Boxes iron = new Meshes.Boxes(), wood = new Meshes.Boxes(), head = new Meshes.Boxes();
        iron.rgb(0, 0, 0.05f, 0.16f, 0.22f, 0.04f, 0x2E2E32);
        iron.rgb(0, 0.06f, -0.04f, 0.06f, 0.04f, 0.16f, 0x3A3A40);
        iron.rgb(0, 0.1f, -0.1f, 0.1f, 0.03f, 0.1f, 0x3A3A40);
        wood.rgb(0, 0.12f, -0.1f, 0.05f, 0.42f, 0.05f, 0x5A3E22);
        head.rgb(0, 0.33f, -0.1f, 0.08f, 0.1f, 0.08f, 0x2A1A10);
        head.rgb(0, 0.38f, -0.1f, 0.06f, 0.04f, 0.06f, 0xF0A030);
        return new Layer[]{metal(iron), wood(wood), glow(head, 1.2f)};
    }

    /**
     * A trap in the floor (gamefixes: traps were invisible until found). Every plate shows to a careful eye: a square
     * set proud of the floor in darker, newer stone, its seam cut clean, a ring of holes for the spikes or, under a
     * loose stone, rubble and a crack in the floor beneath the bad roof. Found, it is marked as an adventurer marks one
     * - a scratched red cross on the plate and chalk round it; disarmed, it is wedged with a wooden peg.
     * state: 0 hidden, 1 found, 2 disarmed; kind: 0 spikes, 1 falling rock.
     */
    public static Layer[] trapPlate(int state, int kind) {
        Meshes.Boxes b = new Meshes.Boxes(), dark = new Meshes.Boxes(), mark = new Meshes.Boxes(), wood = new Meshes.Boxes();
        if (kind == 2) {
            // a hunter's snare: a loop of rope laid flat in the leaves, its tail run to a peg driven in beside it; found,
            // a strip of red cloth tied to the peg; cut, the loop lies open
            Meshes.Boxes rope = new Meshes.Boxes(), leaf = new Meshes.Boxes();
            int n = 12;
            for (int i = 0; i < n; i++) {
                if (state == 2 && i < 2) continue;
                double a = i * Math.PI * 2 / n;
                rope.rgb((float) Math.cos(a) * 0.22f, 0.012f, (float) Math.sin(a) * 0.22f, 0.07f, 0.02f, 0.07f, 0xB09A6A);
            }
            for (int i = 0; i < 4; i++) rope.rgb(0.26f + i * 0.06f, 0.014f, 0, 0.07f, 0.02f, 0.025f, 0xA89062);
            wood.rgb(0.52f, 0.1f, 0, 0.05f, 0.22f, 0.05f, 0x5A3E22);
            java.util.Random r = new java.util.Random(7);
            for (int i = 0; i < 9; i++) leaf.rgb((r.nextFloat() - 0.5f) * 0.6f, 0.02f, (r.nextFloat() - 0.5f) * 0.6f, 0.09f, 0.01f, 0.06f, shadeRgb(0x6A5A2A, 0.8f + r.nextFloat() * 0.4f));
            if (state >= 1) mark.rgb(0.52f, 0.2f, 0.035f, 0.08f, 0.05f, 0.01f, 0xC02A1E);
            return new Layer[]{wood(rope), wood(wood), new Layer(leaf, 0.95f, 0, 0), glow(mark, 0.25f)};
        }
        boolean wedged = state == 2;
        dark.rgb(0, 0.006f, 0, 0.7f, 0.012f, 0.7f, 0x1E1C1A);                                  // the clean-cut seam round it
        b.rgb(0, 0.02f, 0, 0.6f, 0.03f, 0.6f, wedged ? 0x5A5A56 : 0x6A665E);                     // the plate, set proud
        b.rgb(0, 0.04f, 0, 0.46f, 0.012f, 0.46f, wedged ? 0x4A4A46 : 0x777268);
        if (kind == 0) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) dark.rgb(x * 0.15f, 0.047f, z * 0.15f, 0.05f, 0.006f, 0.05f, 0x121110);   // the spike holes
        else {
            dark.rgb(0.08f, 0.047f, -0.05f, 0.34f, 0.006f, 0.025f, 0x141312); dark.rgb(-0.1f, 0.047f, 0.08f, 0.025f, 0.006f, 0.28f, 0x141312);   // cracked
            for (int i = 0; i < 5; i++) b.rgb(-0.42f + i * 0.2f, 0.05f, (i % 2 == 0 ? 0.42f : -0.4f), 0.09f, 0.08f, 0.08f, 0x6E6A62);        // fallen grit
        }
        if (state >= 1) {
            // found: a red cross scratched across it, chalk at its corners
            for (int s2 = -1; s2 <= 1; s2 += 2) for (int i = -3; i <= 3; i++) mark.rgb(i * 0.06f, 0.05f, s2 * i * 0.06f, 0.06f, 0.006f, 0.035f, 0xB02A1E);
            for (int cx = -1; cx <= 1; cx += 2) for (int cz = -1; cz <= 1; cz += 2) { mark.rgb(cx * 0.4f, 0.014f, cz * 0.34f, 0.16f, 0.006f, 0.03f, 0xE8E4D8); mark.rgb(cx * 0.34f, 0.014f, cz * 0.4f, 0.03f, 0.006f, 0.16f, 0xE8E4D8); }
        }
        if (wedged) { wood.rgb(0.2f, 0.06f, 0.2f, 0.18f, 0.06f, 0.07f, 0x6A4A2A); wood.rgb(-0.18f, 0.06f, -0.2f, 0.07f, 0.06f, 0.18f, 0x5E4224); }
        return new Layer[]{stone(b), new Layer(dark, 1, 0, 0), state >= 1 ? glow(mark, 0.25f) : stone(mark), wood(wood)};
    }
    /** The spikes that come up through a sprung plate. */
    public static Layer[] trapSpikes() {
        Meshes.Boxes b = new Meshes.Boxes();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if ((x + z) % 2 == 0) { b.rgb(x * 0.11f, 0.25f, z * 0.11f, 0.035f, 0.5f, 0.035f, 0x8A8C92); b.rgb(x * 0.11f, 0.52f, z * 0.11f, 0.02f, 0.06f, 0.02f, 0xB0B2B8); }
        return new Layer[]{metal(b)};
    }
    /** The rock that falls from a cracked roof. */
    public static Layer[] trapRocks() {
        Meshes.Boxes b = new Meshes.Boxes();
        Random r = new Random(11);
        for (int i = 0; i < 5; i++) { float s = 0.18f + r.nextFloat() * 0.2f; b.rgb((r.nextFloat() - 0.5f) * 0.5f, r.nextFloat() * 0.3f, (r.nextFloat() - 0.5f) * 0.5f, s, s, s, shadeRgb(0x7A7A74, 0.8f + r.nextFloat() * 0.3f)); }
        return new Layer[]{stone(b)};
    }

    /** What stands beside a fence cell: 4 lamp, 3 more fence (or bars), 2 a wall it butts against, 0 nothing. */
    public interface FenceSides { int at(int x, int y, int z); }
    /** How charred a fence cell is, 0 .. 1. */
    public interface FenceChar { float at(int x, int y, int z); }

    /**
     * The fences of one 16 x 16 column of the world as a model (gamefixes: fences were plain blocks). A fence cell is a
     * squared post with a cap, and split rails - two weathered boards - out to each neighbour that is fence or wall;
     * a lone cell is a post. Fence stacked on fence (the jail fronts) is iron bars instead: square uprights a hand
     * apart, banded top and bottom, joined to the bars beside them. Coordinates are from the column's corner.
     */
    public static Layer[] fences(int x0, int z0, int y0, int y1, FenceSides sides) { return fences(x0, z0, y0, y1, sides, (x, y, z) -> 0); }
    /** The same with the fire's work on it: each cell's wood darkened toward char by how much of it has burnt. */
    public static Layer[] fences(int x0, int z0, int y0, int y1, FenceSides sides, FenceChar burnt) {
        Meshes.Boxes wood = new Meshes.Boxes(), iron = new Meshes.Boxes();
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) for (int y = y0; y <= y1; y++) {
            if (sides.at(x, y, z) != 3) continue;
            float cx = x - x0 + 0.5f, cz = z - z0 + 0.5f, by = y - y0;
            // bars where fence is stacked on fence - and the odd cell beside such bars (over a cell's door) joins them
            boolean bars = stacked(sides, x, y, z) || stacked(sides, x + 1, y, z) || stacked(sides, x - 1, y, z) || stacked(sides, x, y, z + 1) || stacked(sides, x, y, z - 1);
            long h = (x * 73856093L) ^ (z * 19349663L) ^ (y * 83492791L);
            float k = 0.92f + (h >>> 8 & 15) / 15f * 0.16f;
            // Street light supports share collision cells with stacked fence bars.
            if (bars) {
                int above = y + 1;
                while (above < y + 3 && sides.at(x, above, z) == 3) above++;
                if (sides.at(x, above, z) == 4 && sides.at(x, above - 2, z) == 3
                        && sides.at(x, above - 3, z) == 3) continue;
            }
            if (bars) {
                // iron bars: the uprights along whichever way the bars run, the bands at the cell's top and bottom
                boolean alongX = sides.at(x + 1, y, z) == 3 || sides.at(x - 1, y, z) == 3 || !(sides.at(x, y, z + 1) == 3 || sides.at(x, y, z - 1) == 3);
                for (int i = 0; i < 4; i++) {
                    float o = -0.375f + i * 0.25f;
                    iron.rgb(alongX ? cx + o : cx, by + 0.5f, alongX ? cz : cz + o, 0.055f, 1, 0.055f, shadeRgb(0x4A4C52, k));
                }
                boolean top = sides.at(x, y + 1, z) != 3, bottom = sides.at(x, y - 1, z) != 3 && sides.at(x, y - 1, z) != 2;
                if (top) iron.rgb(cx, by + 0.94f, cz, alongX ? 1 : 0.09f, 0.08f, alongX ? 0.09f : 1, 0x3A3C42);
                if (bottom) iron.rgb(cx, by + 0.06f, cz, alongX ? 1 : 0.09f, 0.08f, alongX ? 0.09f : 1, 0x3A3C42);
                iron.rgb(cx, by + 0.5f, cz, alongX ? 1 : 0.07f, 0.05f, alongX ? 0.07f : 1, 0x44464C);
                continue;
            }
            // the post, a little sunk at its foot; its cap (charred as far as the fire has got: the top first, as flames climb)
            float ch = burnt.at(x, y, z);
            wood.rgb(cx, by + 0.5f, cz, 0.2f, 1.0f, 0.2f, charred(shadeRgb(0x6A4A2E, k), ch));
            wood.rgb(cx, by + 1.02f, cz, 0.25f, 0.06f, 0.25f, charred(shadeRgb(0x7E5C3A, k), Math.min(1, ch * 1.4f)));
            wood.rgb(cx, by + 0.04f, cz, 0.26f, 0.08f, 0.26f, charred(shadeRgb(0x4A3420, k), ch * 0.7f));
            // rails toward every neighbour that is fence, or a wall to butt against
            for (int[] d : dirs) {
                if (sides.at(x + d[0], y, z + d[1]) == 0) continue;
                for (int r = 0; r < 2; r++) {
                    float ry = by + (r == 0 ? 0.36f : 0.76f), sag = (h >>> (12 + r * 3) & 3) * 0.008f;
                    int board = charred(shadeRgb(r == 0 ? 0x8C6640 : 0x96704A, k * (0.96f + r * 0.05f)), Math.min(1, ch * (r == 0 ? 0.9f : 1.25f)));
                    float mx = cx + d[0] * 0.25f, mz = cz + d[1] * 0.25f;
                    wood.rgb(mx, ry - sag, mz, d[0] != 0 ? 0.5f : 0.06f, 0.12f, d[1] != 0 ? 0.5f : 0.06f, board);
                }
            }
        }
        return new Layer[]{wood(wood), metal(iron)};
    }
    private static boolean stacked(FenceSides sides, int x, int y, int z) { return sides.at(x, y, z) == 3 && (sides.at(x, y + 1, z) == 3 || sides.at(x, y - 1, z) == 3); }
    /** Wood darkened toward char: by half its fire the grain is brown-black, burnt through it is soot with a grey of ash. */
    private static int charred(int rgb, float c) {
        if (c <= 0) return rgb;
        c = Math.min(1, c);
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        float t = c * c * (3 - 2 * c);
        return (int) (r + (30 - r) * t) << 16 | (int) (g + (25 - g) * t) << 8 | (int) (b + (21 - b) * t);
    }
    private static int shadeRgb(int rgb, float k) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * k)), g = Math.min(255, (int) (((rgb >> 8) & 255) * k)), b = Math.min(255, (int) ((rgb & 255) * k));
        return r << 16 | g << 8 | b;
    }

    /** Deployed fishing gear: floats, stakes and a submerged mesh, rather than a storage chest. */
    public static Layer[] fishingNet() {
        Meshes.Boxes frame=new Meshes.Boxes(),rope=new Meshes.Boxes();
        for(int side:new int[]{-1,1}) {
            frame.rgb(side*0.52f,0.18f,0,0.055f,0.7f,0.055f,0x6B5034);
            frame.rgb(side*0.4f,0.02f,0,0.11f,0.08f,0.1f,0xAD8D58);
        }
        for(int row=0;row<7;row++)rope.rgb(0,-row*0.07f,0,1,0.012f,0.012f,0x6C7355);
        for(int col=0;col<11;col++)rope.rgb((col-5)*0.1f,-0.21f,0,0.012f,0.44f,0.012f,0x83856A);
        rope.rgb(0,0.04f,0,1.04f,0.025f,0.025f,0xBAA87B);
        return new Layer[]{wood(frame),new Layer(rope,0.94f,0,0)};
    }

    /** A grounded stake and a thin loop with a visible trigger and tether. */
    public static Layer[] snare(boolean armed) {
        Meshes.Boxes wood=new Meshes.Boxes(),cord=new Meshes.Boxes();
        wood.rgb(-0.24f,0.1f,0,0.045f,0.2f,0.045f,0x785537);
        wood.rgb(0.03f,0.03f,0,0.16f,0.045f,0.04f,0xB18A52);
        for(int step=0;step<24;step++) {
            double angle=step*Math.PI*2/24;
            cord.rgb((float)Math.cos(angle)*0.18f,armed?0.09f:0.018f,(float)Math.sin(angle)*0.18f,
                0.035f,0.014f,0.028f,0xAB9769);
        }
        cord.rgb(-0.14f,0.035f,0,0.22f,0.014f,0.014f,0x8A7957);
        return new Layer[]{wood(wood),new Layer(cord,0.96f,0,0)};
    }

    // ------------------------------------------------------------------ furniture
    public static Layer[] furniture(Furniture.Kind kind, float w, float d, int h, int seed) {
        return switch (kind) {
            case TABLE -> seed >= Furnishings.LAID ? Furnishings.laid(wood(table(w, d, Furniture.TABLE_TOP)), w, d, seed - Furnishings.LAID) : new Layer[]{wood(table(w, d, Furniture.TABLE_TOP))};
            case COUNTER -> new Layer[]{wood(counter(w, d))};
            case CRATE -> new Layer[]{wood(crate())};
            case BOOKCASE -> new Layer[]{wood(bookcase(h, seed))};
            case SLAB -> new Layer[]{stone(cellSlab(w, d))};
            case BED -> new Layer[]{wood(bedFrame()), new Layer(bedding(seed), 0.95f, 0, 0)};
            case TARGET -> new Layer[]{wood(targetStand(w)), new Layer(targetFace(), 0.95f, 0, 0)};
            case HEADSTONE -> new Layer[]{stone(headstone(seed)), new Layer(graveMound(seed), 0.97f, 0, 0)};
            case BENCH -> new Layer[]{wood(bench(w, d))};
            // (0.3.8) the house furnishings (Furnishings): h is the cells it stands in - a hung piece's room height
            case CHAIR -> Furnishings.chair(seed);
            case ARMCHAIR -> Furnishings.armchair(seed);
            case SOFA -> Furnishings.sofa(w, seed);
            case STOOL -> Furnishings.stool();
            case DINING_TABLE -> Furnishings.diningTable(w, d, seed);
            case DESK -> Furnishings.desk(w, seed);
            case WARDROBE -> Furnishings.wardrobe(w, h);
            case DRESSER -> Furnishings.dresser(w, seed);
            case NIGHTSTAND -> Furnishings.nightstand(seed);
            case SIDEBOARD -> Furnishings.sideboard(w, seed);
            case CLOCK -> Furnishings.clock();
            case CUPBOARD -> Furnishings.cupboard(w, h, seed);
            case SHELVES -> Furnishings.shelves(w, h, seed);
            case WINE_RACK -> Furnishings.wineRack(w, h, seed);
            case FOURPOSTER -> Furnishings.fourPoster(w, d, seed);
            case BATHTUB -> Furnishings.bathtub(w);
            case FIREPLACE -> Furnishings.fireplace(w, seed);
            case CHANDELIER -> Furnishings.chandelier(h);
            case RUG -> Furnishings.rug(w, d, seed);
            case PAINTING -> Furnishings.painting(w, h, seed);
            case MIRROR -> Furnishings.mirror();
            case WEAPON_RACK -> Furnishings.weaponRack(seed);
            case POT_RACK -> Furnishings.potRack(w);
            case PLANTER -> Furnishings.planter(seed);
            case BUST -> Furnishings.bust(seed);
            case SCONCE -> Furnishings.sconce();
            case BARREL -> Furnishings.barrel(seed);
            case KEG -> Furnishings.keg(seed);
            case LECTERN -> Furnishings.lectern(seed);
            case CRADLE -> Furnishings.cradle(seed);
            case COAT_RACK -> Furnishings.coatRack(seed);
            case GLOBE -> Furnishings.globe(seed);
            case TOOL_RACK -> Furnishings.toolRack(w, seed);
            case MAP_TABLE -> Furnishings.mapTable(w, d, seed);
            case DISPLAY_CABINET -> Furnishings.displayCabinet(w, h, seed);
            case FOLDING_SCREEN -> Furnishings.foldingScreen(w, seed);
            case SACKS -> Furnishings.sacks(w, seed);
            case COFFIN -> Furnishings.coffin(w, d, seed);
            case TROPHY_HEAD -> Furnishings.trophyHead(seed);
            case NOTICE_BOARD -> Furnishings.noticeBoard(w, seed);
            case JEWELLERY_STAND -> Furnishings.jewelleryStand(seed);
            case WORKBENCH -> Furnishings.workbench(w, seed);
            case CCTV_CAMERA -> Furnishings.cctvCamera(h);
            case FOOTAGE_COMPUTER -> Furnishings.footageComputer();
            case ALARM_PANEL -> Furnishings.alarmPanel();
            case CREMATOR -> Furnishings.crematory(w, d);
            case STREET_LIGHT, LAMP_POST, TRAFFIC_LIGHT, CROSSING_LIGHT, BUS_STOP, HYDRANT, PARKING_METER, STREET_SIGN, NEWS_BOX, PHONE_BOOTH, TRASH_CAN, WHEEL_BIN, DUMPSTER, WOOD_FENCE, GARDEN_FENCE, CHAIN_LINK, METAL_FENCE, ROAD_BARRIER -> StreetModels.make(kind);
        };
    }

    static Layer[] streetFixture(boolean day) {
        Meshes.Boxes casing = new Meshes.Boxes();
        int steel = 0x344344, edge = 0x596665;
        casing.rgb(0, 0.54f, 0, 1.12f, 0.10f, 1.12f, steel);
        casing.rgb(0, 0.64f, 0, 0.86f, 0.10f, 0.86f, edge);
        casing.rgb(0, 0.73f, 0, 0.54f, 0.08f, 0.54f, steel);
        casing.rgb(0, -0.54f, 0, 1.04f, 0.12f, 1.04f, steel);
        casing.rgb(0, -0.64f, 0, 0.82f, 0.08f, 0.82f, edge);
        casing.rgb(0, -2, 0, 0.22f, 2.72f, 0.22f, steel);
        casing.rgb(0, -0.78f, 0, 0.46f, 0.24f, 0.46f, steel);
        casing.rgb(0, -0.94f, 0, 0.31f, 0.09f, 0.31f, 0xAF9361);
        casing.rgb(0, -2.85f, 0, 0.47f, 0.44f, 0.47f, steel);
        casing.rgb(0, -2.60f, 0, 0.50f, 0.066f, 0.50f, edge);
        casing.rgb(0, -2.51f, 0, 0.32f, 0.12f, 0.32f, steel);
        // Frosted glass covers the emissive voxel while the street circuit is off.
        if (day) {
            casing.rgb(0, 0, 0, 1.014f, 1.008f, 1.014f, 0xA7B6B5);
            for (int side : new int[]{-1, 1}) {
                casing.rgb(side*0.514f, 0, 0, 0.026f, 1, 0.041f, steel);
                casing.rgb(0, 0, side*0.514f, 0.041f, 1, 0.026f, steel);
            }
        }
        for (int x : new int[]{-1,1}) for (int z : new int[]{-1,1})
            casing.rgb(x*0.49f, 0, z*0.49f, 0.072f, 1, 0.072f, steel);
        casing.rgb(0, 0.23f, 0, 1.053f, 0.052f, 1.053f, edge);
        casing.rgb(0, -3.30f, 0, 1.04f, 0.40f, 1.04f, steel);
        casing.rgb(0, -3.08f, 0, 1.055f, 0.06f, 1.055f, edge);
        return new Layer[]{new Layer(casing, 0.52f, 0.32f, 0)};
    }

    /** A recognisable late-1990s/early-2000s ATM: molded cabinet, recessed CRT, tactile keypad, card reader and cash slot. */
    public static Layer[] atm() {
        Meshes.Boxes shell = new Meshes.Boxes(), glass = new Meshes.Boxes(), controls = new Meshes.Boxes(), label = new Meshes.Boxes();
        shell.rgb(0, 0.78f, 0, 0.74f, 1.56f, 0.52f, 0x929C99); // painted steel cabinet
        shell.rgb(0, 1.56f, -0.015f, 0.78f, 0.08f, 0.56f, 0xD1CEC0);
        // Seamed cabinet doors and the two side returns keep the machine from reading as a plain block at street distance.
        shell.rgb(-0.371f, 0.78f, -0.01f, 0.012f, 1.43f, 0.45f, 0x8D918A);
        shell.rgb(0.371f, 0.78f, -0.01f, 0.012f, 1.43f, 0.45f, 0x8D918A);
        shell.rgb(0.31f, 0.82f, -0.278f, 0.018f, 1.28f, 0.012f, 0xA5A69B);
        shell.rgb(-0.31f, 0.82f, -0.278f, 0.018f, 1.28f, 0.012f, 0xA5A69B);
        shell.rgb(0, 0.14f, -0.273f, 0.48f, 0.22f, 0.018f, 0x77766F); // plinth
        shell.rgb(0, 0.14f, -0.29f, 0.36f, 0.08f, 0.018f, 0x444744);
        shell.rgb(0, 1.20f, -0.274f, 0.61f, 0.49f, 0.025f, 0x333A3D); // CRT bezel
        shell.rgb(-0.21f, 0.521f, -0.282f, 0.12f, 0.16f, 0.025f, 0x5D6060); // card reader
        shell.rgb(-0.21f, 0.521f, -0.302f, 0.075f, 0.022f, 0.012f, 0x141819);
        shell.rgb(0.20f, 0.38f, -0.282f, 0.18f, 0.10f, 0.024f, 0x343536); // cash shutter
        shell.rgb(0.20f, 0.39f, -0.301f, 0.12f, 0.025f, 0.012f, 0x111516);
        shell.rgb(0.20f, 0.325f, -0.286f, 0.14f, 0.012f, 0.012f, 0xB7B5A8); // satin lip below the cash aperture
        shell.rgb(0.21f, 0.51f, -0.289f, 0.13f, 0.012f, 0.01f, 0xB9B7A9); // receipt slot
        for (int vent = 0; vent < 5; vent++) {
            shell.rgb(-0.22f + vent * 0.11f, 0.19f, -0.286f, 0.055f, 0.008f, 0.008f, 0x343A39);
        }
        glass.rgb(0, 1.20f, -0.294f, 0.50f, 0.36f, 0.012f, 0x27515A); // green phosphor
        glass.rgb(0, 1.365f, -0.307f, 0.45f, 0.012f, 0.006f, 0xC5C9A9); // status/header line
        panelText(glass, "WELCOME", 0, 1.285f, -0.308f, 0.38f, 0xE5EBBA);
        panelText(glass, "BANKING", 0, 1.175f, -0.308f, 0.39f, 0xCBE3C2);
        glass.rgb(0, 1.08f, -0.308f, 0.45f, 0.008f, 0.006f, 0x78ABA0);
        // Six physical selection keys flank the on-screen choices, as on period bank terminals.
        for (int row = 0; row < 3; row++) {
            float y = 1.29f - row * 0.09f;
            controls.rgb(-0.316f, y, -0.293f, 0.025f, 0.026f, 0.018f, 0xC5C1B3);
            controls.rgb(0.316f, y, -0.293f, 0.025f, 0.026f, 0.018f, 0xC5C1B3);
        }
        shell.rgb(-0.085f, 0.776f, -0.278f, 0.316f, 0.316f, 0.032f, 0x343E43);
        shell.rgb(0.155f, 0.78f, -0.278f, 0.144f, 0.288f, 0.038f, 0x728180);
        for (int line = 0; line < 5; line++)
            controls.rgb(0.155f, 0.858f - 0.028f * line, -0.3f, 0.09f, 0.009f, 0.009f, 0x384044);
        // Tactile 3 x 4 keypad with dedicated cancel, clear and enter keys.
        for (int row = 0; row < 4; row++) for (int col = 0; col < 3; col++) {
            float x = -0.19f + col * 0.105f, y = 0.88f - row * 0.073f;
            int color = row == 3 && col == 0 ? 0xA84A40 : row == 3 && col == 1 ? 0xC39A45 : row == 3 ? 0x668365 : 0xD4D0C2;
            controls.rgb(x, y, -0.303f, 0.069f, 0.044f, 0.029f, color);
        }
        controls.rgb(-0.21f, 0.568f, -0.302f, 0.045f, 0.014f, 0.016f, 0xB78335); // chip card slot indicator
        label.rgb(0, 1.54f, -0.313f, 0.79f, 0.165f, 0.055f, 0x204853);
        int[][] name = {{14,17,31,17,17}, {31,4,4,4,4}, {17,27,21,17,17}};
        for (int i = 0; i < 3; i++) for (int row = 0; row < 5; row++) for (int col = 0; col < 5; col++)
            if ((name[i][row] & (16 >> col)) != 0)
                glass.rgb((1 - i) * 0.15f + (2 - col) * 0.021f, 1.54f + (2 - row) * 0.022f, -0.345f,
                        0.021f, 0.022f, 0.012f, 0xFFF1D1);
        return new Layer[]{new Layer(shell, 0.52f, 0.16f, 0), new Layer(glass, 0.28f, 0.08f, 0.18f), new Layer(controls, 0.48f, 0.18f, 0), new Layer(label, 0.7f, 0.05f, 0)};
    }

    /** A compact late-1990s retail till with a raised customer display, keypad and cash drawer. */
    public static Layer[] cashRegister(float w) {
        Meshes.Boxes base = new Meshes.Boxes(), trim = new Meshes.Boxes(), display = new Meshes.Boxes(), keys = new Meshes.Boxes();
        float span = Math.max(0.7f, Math.min(1.25f, w - 0.18f));
        base.rgb(0, 0.18f, 0, span, 0.34f, 0.46f, 0x394143); // sturdy till body
        base.rgb(0, 0.09f, -0.025f, span * 0.9f, 0.10f, 0.48f, 0x252B2D); // drawer face
        base.rgb(0, 0.10f, -0.275f, 0.12f, 0.025f, 0.018f, 0xB68A45); // drawer latch
        base.rgb(0, 0.51f, 0.15f, 0.10f, 0.34f, 0.075f, 0x343A3C);
        trim.rgb(0, 0.35f, -0.02f, span * 0.94f, 0.028f, 0.418f, 0xA89E89);
        base.rgb(0, 0.70f, 0.145f, 0.44f, 0.24f, 0.10f, 0x1C2829);
        for (int side : new int[]{-1, 1}) {
            display.rgb(0, 0.70f, 0.145f + side * 0.052f, 0.37f, 0.16f, 0.012f, 0x123D36);
            panelText(display, "0.00", 0, 0.70f, 0.145f + side * 0.06f, side * -0.245f, 0xB6FFC9);
        }
        // Continuous keypad bed with raised keys, receipt roll and flush scanner.
        base.rgb(0, 0.383f, -0.05f, span * 0.46f, 0.055f, 0.325f, 0x293232);
        for (int row = 0; row < 4; row++) for (int col = 0; col < 5; col++) {
            int color = col == 4 ? (row == 0 ? 0x61907C : row == 3 ? 0xB45142 : 0xBFA26A)
                    : col == 0 ? 0x758388 : 0xE6DECA;
            keys.rgb((col - 2) * span * 0.085f, 0.428f, -0.16f + row * 0.074f,
                    span * 0.072f, 0.038f, 0.061f, color);
        }
        float printer = -span * 0.35f, scanner = -printer;
        base.rgb(scanner, 0.38f, 0, span * 0.195f, 0.047f, 0.24f, 0x22292A);
        display.rgb(scanner, 0.406f, 0, span * 0.15f, 0.007f, 0.185f, 0x662F33);
        display.rgb(scanner, 0.411f, 0, span * 0.14f, 0.005f, 0.012f, 0xEC5942);
        base.rgb(printer, 0.43f, 0.03f, span * 0.19f, 0.15f, 0.26f, 0x424F50);
        base.rgb(printer, 0.508f, 0.03f, span * 0.16f, 0.012f, 0.04f, 0x172223);
        keys.rgb(printer, 0.584f, 0.03f, span * 0.13f, 0.15f, 0.012f, 0xF4EDD9);
        for (int line = 0; line < 3; line++)
            keys.rgb(printer, 0.62f - line * 0.031f, 0.022f, span * 0.093f, 0.009f, 0.006f, 0x746E62);
        return new Layer[]{new Layer(base, 0.58f, 0.12f, 0), wood(trim), new Layer(display, 0.35f, 0.05f, 0.14f), new Layer(keys, 0.48f, 0.12f, 0)};
    }

    /** The general-store checkout: counter carcass with a working till model raised onto its customer side. */
    public static float registerX(float w) { return Math.max(0, w * 0.2f - 0.1f); }
    public static float registerZ(float d) { return -d * 0.12f; }

    public static Layer[] storeCounter(float w, float d) {
        Layer[] till = cashRegister(w);
        java.util.List<Layer> layers = new java.util.ArrayList<>();
        Meshes.Boxes cabinet = counter(w, d);
        Meshes.Boxes laminate = new Meshes.Boxes();
        float top = Furniture.COUNTER_TOP;
        laminate.rgb(0, top - 0.019f, 0, w + 0.012f, 0.045f, d + 0.012f, 0xB2A394);
        int bays = Math.max(1, Math.round((w - 0.16f) / 0.75f));
        float bay = (w - 0.16f) / bays;
        for (int i = 0; i < bays; i++) {
            float x = (i + 0.5f) * bay - bays * bay / 2;
            laminate.rgb(x, top * 0.51f, -d / 2 + 0.089f, bay - 0.025f, top - 0.28f, 0.045f, 0x567273);
        }
        laminate.rgb(0, top - 0.10f, -d / 2 + 0.089f, w - 0.13f, 0.032f, 0.052f, 0xB6A789);
        layers.add(wood(cabinet));
        layers.add(new Layer(laminate, 0.78f, 0, 0));
        float sx = Math.min(0.76f, Math.max(0.5f, (w - 0.2f) / 1.0f)), sy = 0.46f, sz = Math.min(0.8f, Math.max(0.55f, (d - 0.12f) / 0.7f));
        float ox = registerX(w), oy = Furniture.COUNTER_TOP + 0.015f, oz = registerZ(d);
        for (Layer layer : till) {
            Meshes.Boxes mounted = new Meshes.Boxes();
            for (float[] b : layer.boxes().list) {
                float[] c = b.clone(); c[0] = ox + c[0] * sx; c[1] = oy + c[1] * sy; c[2] = oz + c[2] * sz;
                c[3] *= sx; c[4] *= sy; c[5] *= sz; mounted.list.add(c);
            }
            layers.add(new Layer(mounted, layer.rough(), layer.metal(), layer.emissive()));
        }
        return layers.toArray(Layer[]::new);
    }

    static Layer[] heldCash() {
        Meshes.Boxes notes = new Meshes.Boxes();
        notes.rgb(0, 0, -0.092f, 0.145f, 0.043f, 0.222f, 0x80A17C);
        notes.rgb(0, 0.023f, -0.092f, 0.132f, 0.005f, 0.201f, 0x517958);
        notes.rgb(0, 0.026f, -0.092f, 0.110f, 0.004f, 0.186f, 0x9FB78D);
        notes.rgb(0, 0, -0.135f, 0.148f, 0.059f, 0.05f, 0xEADDB6);
        return new Layer[]{new Layer(notes, 0.88f, 0, 0)};
    }

    /** Local origin is the register base. One cached mesh per count, translated as a unit. */
    static Layer[] drawer(int bundles) {
        float ox = 0, oy = 0, oz = 0;
        Meshes.Boxes tray = new Meshes.Boxes();
        tray.rgb(ox, oy + 0.026f, oz - 0.35f, 0.79f, 0.035f, 0.31f, 0x24292B);
        tray.rgb(ox, oy + 0.055f, oz - 0.51f, 0.82f, 0.09f, 0.03f, 0x424B4B);
        tray.rgb(ox, oy + 0.055f, oz - 0.53f, 0.14f, 0.02f, 0.02f, 0xC79D5F);
        for (int i = 0; i <= 5; i++) {
            float x = ox + (i - 2.5f) * 0.154f;
            tray.rgb(x, oy + 0.065f, oz - 0.35f, 0.012f, 0.05f, 0.29f, 0x59605B);
            if (i >= bundles) continue;
            tray.rgb(x + 0.077f, oy + 0.078f, oz - 0.35f, 0.13f, 0.065f, 0.235f, 0x80A17C);
            tray.rgb(x + 0.077f, oy + 0.111f, oz - 0.35f, 0.117f, 0.004f, 0.22f, 0x517958);
            tray.rgb(x + 0.077f, oy + 0.114f, oz - 0.35f, 0.099f, 0.004f, 0.192f, 0x9FB78D);
            tray.rgb(x + 0.077f, oy + 0.118f, oz - 0.35f, 0.132f, 0.009f, 0.055f, 0xEADDB6);
        }
        return new Layer[]{new Layer(tray, 0.72f, 0, 0)};
    }

    private static void panelText(Meshes.Boxes panel, String text, float x, float y, float z, float width, int color) {
        raisedText(panel, text, x, y, z, width, 0.006f, 0.005f, color);
    }

    private static void raisedText(Meshes.Boxes lettering, String text, float x, float y, float z,
                                   float width, float limit, float depth, int color) {
        var image = new java.awt.image.BufferedImage(24 * text.length() + 8, 32, java.awt.image.BufferedImage.TYPE_BYTE_BINARY);
        var pen = image.createGraphics();
        pen.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 21));
        pen.setColor(java.awt.Color.WHITE);
        int columns = pen.getFontMetrics().stringWidth(text);
        pen.drawString(text, 0, 23);
        pen.dispose();
        float unit = Math.min(limit, Math.abs(width) / Math.max(1, columns));
        for (int row = 0; row < image.getHeight(); row++) {
            int start = -1;
            for (int i = 0; i <= columns; i++) {
                if (i < columns && (image.getRGB(i, row) & 255) != 0) {
                    if (start < 0) start = i;
                } else if (start >= 0) {
                    lettering.rgb(x + Math.signum(width) * (columns - start - i) * unit / 2, y + (15 - row) * unit, z,
                            (i - start) * unit, unit, depth, color);
                    start = -1;
                }
            }
        }
    }

    /** Raised lettering on an enamel fascia. Build horizontal runs once per cached mesh. */
    static Layer[] fascia(rpg.objects.Door.Fascia sign) {
        float width = sign.width();
        Meshes.Boxes frame = new Meshes.Boxes(), lettering = new Meshes.Boxes();
        frame.rgb(0, 0, 0, width, 0.92f, 0.24f, 0x252F31);
        frame.rgb(0, 0, -0.134f, width - 0.09f, 0.83f, 0.04f, sign.color());
        for (int side : new int[]{-1, 1}) {
            frame.rgb(0, side * 0.42f, -0.158f, width - 0.06f, 0.028f, 0.025f, 0xC7A370);
            frame.rgb(side * (width / 2 - 0.16f), 0, -0.166f, 0.044f, 0.40f, 0.036f, 0xE6C597);
        }
        frame.rgb(0, -0.52f, -0.33f, width + 0.18f, 0.14f, 0.88f, sign.color());
        frame.rgb(0, -0.55f, -0.78f, width + 0.18f, 0.035f, 0.025f, 0xF1CC89);
        lettering.rgb(0, -0.603f, -0.55f, width - 0.38f, 0.026f, 0.075f, 0xFFE6BC);
        raisedText(lettering, sign.name().toUpperCase(java.util.Locale.ROOT), 0, 0, -0.19f, width - 0.78f,
                0.036f, 0.075f, 0xFFF3D9);
        return new Layer[]{new Layer(frame, 0.65f, 0.12f, 0), new Layer(lettering, 0.46f, 0, 0.34f)};
    }

    /** Powder-coated retail shelving with grouped cartons, bottles and cans. */
    public static Layer[] retailShelves(float w, float d, int h, int seed) {
        Meshes.Boxes frame = new Meshes.Boxes();
        Meshes.Boxes stock = new Meshes.Boxes();
        float width = w - 0.15f, depth = Math.min(0.84f, d - 0.1f), height = Math.min(1.92f, h - 0.06f);
        int bays = Math.max(1, Math.round(width / 0.96f));
        float bay = width / bays;
        int[] colours = {0xBD604B, 0x95B5A0, 0xD5AB56, 0x7E9FB7, 0xC4A886, 0xA98DA6};
        for (int i = 0; i <= bays; i++) {
            float x = i * bay - width / 2;
            frame.rgb(x, height / 2, 0, 0.044f, height, depth, 0x657579);
        }
        // Framed end displays with contrasting price cards and sample packs.
        for (int side : new int[]{-1, 1}) {
            float edge = side * (width / 2 + 0.027f);
            int accent = colours[Math.floorMod(seed + side, colours.length)];
            frame.rgb(edge, height * 0.56f, 0, 0.014f, height * 0.79f, depth * 0.88f, 0x314952);
            frame.rgb(edge + side * 0.01f, height * 0.87f, 0, 0.012f, height * 0.12f, depth * 0.84f, accent);
            for (int row = 0; row < 3; row++) {
                float y = height * (0.24f + row * 0.20f);
                frame.rgb(edge + side * 0.02f, y, 0, 0.048f, 0.043f, depth * 0.79f, 0xC5BCA7);
                for (int col = -1; col <= 1; col++) {
                    float z = col * depth * 0.25f;
                    int color = colours[Math.floorMod(seed + row * 3 + col, colours.length)];
                    stock.rgb(edge + side * 0.022f, y+0.14f, z, 0.03f, 0.24f, depth*0.214f, color);
                    stock.rgb(edge + side * 0.04f, y+0.18f, z, 0.009f, 0.05f, depth*0.16f, 0xF7E5B9);
                    stock.rgb(edge + side * 0.04f, y+0.10f, z, 0.009f, 0.028f, depth*0.10f, 0x343D40);
                }
            }
        }
        for (int tier = 0; tier < 4; tier++) {
            float y = 0.13f + tier * (height - 0.39f) / 3.5f;
            frame.rgb(0, y, 0, width, 0.045f, depth, 0x949590);
            for (int side : new int[]{-1, 1}) {
                frame.rgb(0, y - 0.012f, side * depth / 2, width, 0.06f, 0.024f, 0x5A7478);
                for (int i = 0; i < bays; i++) {
                    float mid = (i + 0.5f) * bay - width / 2;
                    int variant = Math.floorMod(seed + i * 7 + tier * tier + side, colours.length);
                    int count = tier % 3 == 0 ? 3 : 4;
                    float step = (bay - 0.12f) / count;
                    float tall = tier % 3 == 0 ? 0.24f : tier % 3 == 1 ? 0.16f : 0.20f;
                    float z = side * depth * 0.26f;
                    for (int j = 0; j < count; j++) {
                        if (j == count - 1 && (i + tier + seed) % 4 == 0) continue;
                        float x = mid + (j + 0.5f - count / 2f) * step;
                        float packDepth = depth * 0.24f;
                        float face = z + side * (packDepth / 2 + 0.003f);
                        float bodyWidth = step * (tier == 2 ? 0.61f : 0.80f);
                        float lift = y + 0.023f;
                        int label = variant % 2 == 0 ? 0xF6E4BD : 0x253C43;
                        stock.rgb(x, lift + tall / 2, z, bodyWidth, tall, packDepth, colours[variant]);
                        if (tier == 0 || tier == 3) {
                            stock.rgb(x, lift + tall * 0.77f, face, bodyWidth * 0.94f, 0.036f, 0.006f, label);
                            stock.rgb(x, lift + tall * 0.43f, face, bodyWidth * 0.42f, 0.067f, 0.007f, colours[(variant + 2) % colours.length]);
                            stock.rgb(x, lift + 0.022f, face, bodyWidth * 0.7f, 0.009f, 0.007f, label);
                        } else {
                            stock.rgb(x, lift + tall * 0.54f, face, bodyWidth, tall * 0.34f, 0.006f, label);
                            stock.rgb(x, lift + tall * 0.54f, face + side * 0.005f, bodyWidth * 0.56f, 0.013f, 0.006f, colours[variant]);
                        }
                        if (tier % 3 == 1) {
                            stock.rgb(x, y + 0.026f + tall, z, step * 0.72f, 0.012f, packDepth, 0xB6AEA0);
                        } else if (tier % 3 == 2) {
                            stock.rgb(x, y + 0.04f + tall, z, step * 0.36f, 0.038f, packDepth * 0.58f, colours[variant]);
                            stock.rgb(x, y + 0.066f + tall, z, step * 0.4f, 0.016f, packDepth * 0.63f, 0xDAD3B7);
                        }
                    }
                    frame.rgb(mid, y - 0.012f, side * (depth / 2 + 0.015f),
                            Math.min(0.13f, bay * 0.18f), 0.028f, 0.006f, 0xDAD3B7);
                }
            }
        }
        return new Layer[]{new Layer(frame, 0.72f, 0.04f, 0), new Layer(stock, 0.92f, 0, 0)};
    }

    /** (0.3.2) A plain plank bench: a thick seat on two splayed trestle legs with a stretcher between them. */
    private static Meshes.Boxes bench(float w, float d) {
        Meshes.Boxes b = new Meshes.Boxes();
        boolean alongX = w >= d;
        float len = Math.max(w, d) - 0.12f, wide = 0.34f, top = Furniture.SEAT;
        if (alongX) b.rgb(0, top - 0.03f, 0, len, 0.06f, wide, 0x9A6E40); else b.rgb(0, top - 0.03f, 0, wide, 0.06f, len, 0x9A6E40);
        for (float end : new float[]{-len / 2 + 0.16f, len / 2 - 0.16f}) {
            float ex = alongX ? end : 0, ez = alongX ? 0 : end;
            if (alongX) b.rgb(ex, (top - 0.06f) / 2, ez, 0.07f, top - 0.06f, wide - 0.06f, 0x7A5432);
            else b.rgb(ex, (top - 0.06f) / 2, ez, wide - 0.06f, top - 0.06f, 0.07f, 0x7A5432);
        }
        if (alongX) b.rgb(0, 0.14f, 0, len - 0.36f, 0.05f, 0.05f, 0x6A4A2A); else b.rgb(0, 0.14f, 0, 0.05f, 0.05f, len - 0.36f, 0x6A4A2A);
        return b;
    }

    private static Meshes.Boxes cellSlab(float w, float d) {
        Meshes.Boxes boxes = new Meshes.Boxes();
        boxes.rgb(0, 0.43f, 0, w - 0.08f, 0.24f, d - 0.08f, 0x75766D);
        for (float end : new float[]{-0.65f, 0.65f}) boxes.rgb(0, 0.16f, end, w - 0.24f, 0.32f, 0.24f, 0x5C5F59);
        // A few worn courses break the slab's silhouette without per-frame or per-voxel geometry work.
        for (int i = 0; i < 5; i++) boxes.rgb(0, 0.554f, (i - 2) * 0.35f, w - 0.14f, 0.008f, 0.32f, i % 2 == 0 ? 0x818177 : 0x777B70);
        return boxes;
    }

    /**
     * A weathered headstone (the cell's middle, facing -z): a slab with a rounded top built in stepped courses, a carved
     * cross or panel on its face, moss low on its sides - or, now and then, a stone cross on a plinth; each its own from its seed.
     */
    static Meshes.Boxes headstone(int seed) { return headstone(seed, 0, false); }

    private static Meshes.Boxes headstone(int seed, int honor, boolean cracked) {
        Meshes.Boxes b = new Meshes.Boxes();
        long h = seed * 0x9E3779B97F4A7C15L;
        int tone = honor > 0 ? 0xE4E0D6 : honor < 0 ? 0x34383C : new int[]{0x8E8C86, 0x9A958B, 0x7F8086, 0xA39C8F}[(int) ((h >>> 40) & 3)];
        int dark = honor > 0 ? 0xC8A040 : honor < 0 ? 0x1A1C1E : Skin.shade(0xFF000000 | tone, 0.72f) & 0xFFFFFF, moss = 0x5E6E3A;
        float w = 0.5f + ((h >>> 20) & 7) * 0.02f, ht = 0.62f + ((h >>> 24) & 7) * 0.035f, d = 0.13f, z0 = 0.06f;
        boolean cross = honor == 0 && ((h >>> 30) & 3) == 0;
        if (cross) {
            b.span(-0.2f, 0, z0 - 0.08f, 0.2f, 0.14f, z0 + d + 0.08f, dark);
            b.span(-0.07f, 0.14f, z0, 0.07f, ht + 0.12f, z0 + d, tone);
            b.span(-0.25f, ht - 0.2f, z0, 0.25f, ht - 0.07f, z0 + d, tone);
        } else {
            b.span(-w / 2 - 0.03f, 0, z0 - 0.03f, w / 2 + 0.03f, 0.08f, z0 + d + 0.03f, dark);                 // its foot in the earth
            b.span(-w / 2, 0.08f, z0, w / 2, ht - 0.08f, z0 + d, tone);                                          // the slab
            b.span(-w / 2 + 0.05f, ht - 0.08f, z0, w / 2 - 0.05f, ht - 0.02f, z0 + d, tone);                      // the rounded top, in courses
            b.span(-w / 2 + 0.13f, ht - 0.02f, z0, w / 2 - 0.13f, ht + 0.03f, z0 + d, tone);
            // the carving on its face: a cross over lines of lettering
            b.span(-0.025f, ht - 0.25f, z0 - 0.006f, 0.025f, ht - 0.07f, z0, dark);
            b.span(-0.08f, ht - 0.16f, z0 - 0.006f, 0.08f, ht - 0.12f, z0, dark);
            for (int i = 0; i < 3; i++) b.span(-w / 2 + 0.1f, ht - 0.36f - i * 0.07f, z0 - 0.005f, w / 2 - 0.1f - (i == 2 ? 0.1f : 0), ht - 0.34f - i * 0.07f, z0, dark);
        }
        if (cracked) {
            // a crack running down from the shoulder, and the lettering struck through
            for (int i = 0; i < 6; i++) b.span(w / 2 - 0.08f - i * 0.045f, ht - 0.1f - i * 0.08f, z0 - 0.007f, w / 2 - 0.05f - i * 0.045f, ht - 0.02f - i * 0.08f, z0, 0x0E0F10);
            b.span(-w / 2 + 0.08f, ht - 0.43f, z0 - 0.009f, w / 2 - 0.08f, ht - 0.41f, z0, 0x8A2A20);
        }
        if (honor != 0) return b;
        // moss creeping up from the ground on the shaded side
        b.span(cross ? -0.08f : -w / 2 - 0.004f, 0.08f, z0 + d * 0.3f, cross ? -0.07f : -w / 2 + 0.01f, 0.22f + ((h >>> 33) & 3) * 0.04f, z0 + d + 0.004f, moss);
        b.span(cross ? -0.2f : -w / 2 - 0.03f, 0.08f, z0 + d + 0.03f, cross ? 0.05f : -w / 2 + 0.12f, 0.1f, z0 + d + 0.035f, moss);
        return b;
    }

    /** The grave in front of a headstone: a low mound of turned earth with a few tufts. */
    static Meshes.Boxes graveMound(int seed) {
        Meshes.Boxes b = new Meshes.Boxes();
        long h = seed * 0x632BE59BD9B4E019L;
        b.span(-0.36f, 0, -1.0f, 0.36f, 0.07f, 0.0f, 0x5C4632);
        b.span(-0.3f, 0.07f, -0.92f, 0.3f, 0.12f, -0.08f, 0x664E38);
        for (int i = 0; i < 4; i++) {
            float x = -0.28f + ((h >>> (i * 8)) & 63) / 63f * 0.56f, z = -0.9f + ((h >>> (i * 8 + 4)) & 63) / 63f * 0.8f;
            b.span(x, 0.1f, z, x + 0.04f, 0.17f, z + 0.04f, 0x5E7A34);
        }
        return b;
    }

    static Meshes.Boxes table(float w, float d, float top) {
        Meshes.Boxes b = new Meshes.Boxes();
        int topC = 0xA87A4A, apron = 0x8A5E34, leg = 0x7A5230;
        b.span(-w / 2 + 0.02f, top - 0.06f, -d / 2 + 0.02f, w / 2 - 0.02f, top, d / 2 - 0.02f, topC);
        b.span(-w / 2 + 0.02f, top - 0.065f, -d / 2 + 0.03f, w / 2 - 0.02f, top - 0.06f, d / 2 - 0.03f, 0x946638);   // the top's edge, darker underneath
        float ix = w / 2 - 0.1f, iz = d / 2 - 0.1f;
        b.span(-ix, top - 0.16f, -iz - 0.03f, ix, top - 0.06f, -iz + 0.0f, apron); b.span(-ix, top - 0.16f, iz, ix, top - 0.06f, iz + 0.03f, apron);
        b.span(-ix - 0.03f, top - 0.16f, -iz, -ix, top - 0.06f, iz, apron); b.span(ix, top - 0.16f, -iz, ix + 0.03f, top - 0.06f, iz, apron);
        for (float sx : new float[]{-1, 1}) for (float sz : new float[]{-1, 1}) b.span(sx * ix - 0.04f, 0, sz * iz - 0.04f, sx * ix + 0.04f, top - 0.06f, sz * iz + 0.04f, leg);
        if (w > 1.6f) for (float sz : new float[]{-1, 1}) b.span(-0.04f, 0, sz * iz - 0.04f, 0.04f, top - 0.06f, sz * iz + 0.04f, leg);
        if (d > 1.6f) for (float sx : new float[]{-1, 1}) b.span(sx * ix - 0.04f, 0, -0.04f, sx * ix + 0.04f, top - 0.06f, 0.04f, leg);
        return b;
    }

    static Meshes.Boxes counter(float w, float d) {
        Meshes.Boxes b = new Meshes.Boxes();
        float top = Furniture.COUNTER_TOP;
        b.span(-w / 2 + 0.04f, 0.08f, -d / 2 + 0.12f, w / 2 - 0.04f, top - 0.06f, d / 2 - 0.06f, 0x6A4426);   // the body
        b.span(-w / 2 + 0.07f, 0, -d / 2 + 0.16f, w / 2 - 0.07f, 0.08f, d / 2 - 0.08f, 0x4A2E18);            // kick plinth
        b.span(-w / 2, top - 0.06f, -d / 2, w / 2, top, d / 2, 0xA57A4C);                                      // the top, overhanging
        for (float x = -w / 2 + 0.06f; x <= w / 2 - 0.05f; x += 0.5f) b.span(x, 0.1f, -d / 2 + 0.105f, x + 0.05f, top - 0.08f, -d / 2 + 0.125f, 0x7E5530);   // panel stiles
        b.span(-w / 2 + 0.05f, top - 0.18f, -d / 2 + 0.105f, w / 2 - 0.05f, top - 0.14f, -d / 2 + 0.125f, 0x7E5530);
        b.span(-w / 2 + 0.05f, 0.14f, -d / 2 + 0.105f, w / 2 - 0.05f, 0.18f, -d / 2 + 0.125f, 0x7E5530);
        b.span(-w / 2 + 0.1f, 0.55f, d / 2 - 0.06f, w / 2 - 0.1f, 0.58f, d / 2 - 0.02f, 0x8A6038);           // a shelf on the keeper's side
        return b;
    }

    static Meshes.Boxes crate() {
        Meshes.Boxes b = new Meshes.Boxes();
        int body = 0xA0784A, frame = 0x6E4A28;
        b.span(-0.42f, 0.02f, -0.42f, 0.42f, 0.86f, 0.42f, body);
        float o = 0.45f, t = 0.07f;
        for (float sx : new float[]{-1, 1}) for (float sz : new float[]{-1, 1}) b.span(sx * o - (sx > 0 ? t : 0), 0, sz * o - (sz > 0 ? t : 0), sx * o + (sx < 0 ? t : 0), 0.9f, sz * o + (sz < 0 ? t : 0), frame);
        for (float y : new float[]{0, 0.9f - t}) {
            b.span(-o, y, -o, o, y + t, -o + t, frame); b.span(-o, y, o - t, o, y + t, o, frame);
            b.span(-o, y, -o, -o + t, y + t, o, frame); b.span(o - t, y, -o, o, y + t, o, frame);
        }
        for (float y : new float[]{0.3f, 0.58f}) { b.span(-o + t, y, -0.425f, o - t, y + 0.015f, -0.42f, 0x7E5832); b.span(-o + t, y, 0.42f, o - t, y + 0.015f, 0.425f, 0x7E5832); }
        return b;
    }

    static Meshes.Boxes bookcase(int h, int seed) {
        Meshes.Boxes b = new Meshes.Boxes();
        float top = h - 0.02f;
        int wood = 0x7A5230, dark = 0x5A3A20;
        b.span(-0.48f, 0, -0.3f, -0.43f, top, 0.3f, wood); b.span(0.43f, 0, -0.3f, 0.48f, top, 0.3f, wood);
        b.span(-0.48f, 0, 0.26f, 0.48f, top, 0.3f, dark);
        b.span(-0.48f, top - 0.05f, -0.3f, 0.48f, top, 0.3f, wood);
        Random r = new Random(seed);
        int[] covers = {0x962828, 0x285090, 0x327840, 0xA08232, 0x5A3270, 0x7A5A3A, 0x2A2A30};
        for (float y = 0; y < top - 0.3f; y += 0.42f) {
            b.span(-0.43f, y, -0.3f, 0.43f, y + 0.05f, 0.26f, wood);
            float x = -0.42f;
            while (x < 0.38f) {
                float bw = 0.04f + r.nextFloat() * 0.05f, bh = 0.22f + r.nextFloat() * 0.12f;
                if (r.nextFloat() < 0.12f) { x += 0.06f; continue; }
                b.span(x, y + 0.05f, -0.22f, Math.min(0.42f, x + bw), y + 0.05f + bh, 0.24f, covers[r.nextInt(covers.length)]);
                x += bw + 0.005f;
            }
        }
        return b;
    }

    static Meshes.Boxes bedFrame() {
        Meshes.Boxes b = new Meshes.Boxes();
        int wood = 0x7E5432, dark = 0x5E3C22;
        b.span(-0.48f, 0.18f, -0.98f, -0.43f, 0.38f, 0.98f, wood); b.span(0.43f, 0.18f, -0.98f, 0.48f, 0.38f, 0.98f, wood);   // rails
        b.span(-0.48f, 0, -1.0f, 0.48f, 0.5f, -0.94f, wood);                                                          // the foot board
        b.span(-0.5f, 0, 0.92f, 0.5f, 0.95f, 1.0f, wood);                                                             // the head board
        b.span(-0.5f, 0.95f, 0.9f, 0.5f, 1.0f, 1.0f, dark);
        for (float sx : new float[]{-1, 1}) { b.span(sx * 0.46f - 0.04f, 0, -0.98f, sx * 0.46f + 0.04f, 0.58f, -0.9f, dark); b.span(sx * 0.46f - 0.045f, 0, 0.9f, sx * 0.46f + 0.045f, 1.05f, 1.0f, dark); }
        b.span(-0.43f, 0.3f, -0.94f, 0.43f, 0.36f, 0.92f, 0x6A4628);                                                  // slats
        // Recessed panels and a lighter cap distinguish the low footboard at room scale.
        for (int i = -1; i <= 1; i++) {
            float x = i * 0.275f;
            b.rgb(x, 0.27f, -1.004f, 0.246f, 0.29f, 0.012f, dark);
            b.rgb(x, 0.27f, -1.012f, 0.214f, 0.254f, 0.012f, 0x966844);
            b.rgb(x, 0.785f, 0.912f, 0.244f, 0.25f, 0.02f, 0x8D603C);
        }
        b.rgb(0, 0.504f, -0.976f, 0.87f, 0.04f, 0.106f, 0xAF8050);
        b.rgb(0, 0.974f, 0.896f, 0.9f, 0.025f, 0.018f, 0xBD935F);
        return b;
    }

    static Meshes.Boxes bedding(int seed) {
        Meshes.Boxes b = new Meshes.Boxes();
        int[] blankets = {0x7A8AA8, 0xA84A3A, 0x4A7A4A, 0xB8A060, 0x6A4A7A};
        int blanket = blankets[Math.floorMod(seed, blankets.length)];
        b.span(-0.44f, 0.36f, -0.93f, 0.44f, 0.52f, 0.91f, 0xE8E2D2);                                                 // mattress
        b.span(-0.46f, 0.4f, -0.95f, 0.46f, Furniture.MATTRESS, 0.32f, blanket);                                       // blanket, turned down
        b.span(-0.46f, 0.53f, 0.26f, 0.46f, 0.565f, 0.36f, 0xF0ECE0);
        b.span(-0.32f, 0.52f, 0.5f, 0.32f, 0.63f, 0.86f, 0xF4F2EC);                                                    // pillow
        for (float z : new float[]{-0.82f, -0.75f, 0.20f}) {
            float band = z == -0.75f ? 0.015f : 0.036f;
            b.rgb(0, Furniture.MATTRESS + 0.001f, z, 0.926f, 0.004f, band, 0xD7CFB7);
            for (int side : new int[]{-1, 1})
                b.rgb(side * 0.461f, 0.476f, z, 0.004f, 0.151f, band, 0xCDC5AF);
        }
        for (int side : new int[]{-1, 1}) {
            b.rgb(side * 0.461f, 0.428f, -0.31f, 0.004f, 0.012f, 1.25f, 0xE3DBC8);
            b.rgb(side * 0.325f, 0.571f, 0.68f, 0.023f, 0.052f, 0.332f, 0xD3CEBF);
        }
        return b;
    }

    static Meshes.Boxes targetStand(float w) {
        Meshes.Boxes b = new Meshes.Boxes();
        int wood = 0x7A5230;
        for (float sx : new float[]{-1, 1}) { b.span(sx * 0.62f - 0.05f, 0, 0.0f, sx * 0.62f + 0.05f, 1.7f, 0.1f, wood); b.span(sx * 0.62f - 0.06f, 0, -0.35f, sx * 0.62f + 0.06f, 0.08f, 0.4f, wood); }
        b.span(-0.68f, 1.55f, 0.0f, 0.68f, 1.63f, 0.1f, wood);
        b.span(-0.68f, 0.3f, 0.0f, 0.68f, 0.38f, 0.1f, wood);
        return b;
    }

    /** The boss: straw, then the painted rings stepping out toward the archer, each a disc of thin slices. */
    static Meshes.Boxes targetFace() {
        Meshes.Boxes b = new Meshes.Boxes();
        float cy = 1.0f, zBack = -0.2f;   // the painted face sits at the front of its cells, where arrows strike
        disc(b, 0.9f, cy, zBack - 0.24f, zBack, 0xC8A860);
        float[] radii = {0.9f, 0.72f, 0.54f, 0.36f, 0.18f};
        int[] colors = {0xF0ECE2, 0xC82828, 0xF0ECE2, 0xC82828, 0xE6C828};
        for (int i = 0; i < radii.length; i++) disc(b, radii[i], cy, zBack - 0.25f - i * 0.006f, zBack - 0.24f, colors[i]);
        return b;
    }

    private static void disc(Meshes.Boxes b, float r, float cy, float z0, float z1, int rgb) {
        int n = Math.max(4, Math.round(r * 18));
        for (int k = 0; k < n; k++) {
            float y0 = -r + 2 * r * k / n, y1 = -r + 2 * r * (k + 1) / n, ym = (y0 + y1) / 2;
            float hw = (float) Math.sqrt(Math.max(0, r * r - ym * ym));
            b.span(-hw, cy + y0, z0, hw, cy + y1, z1, rgb);
        }
    }

    // ------------------------------------------------------------------ chests
    /** (0.4.9) How many chest designs there are. */
    public static final int CHEST_STYLES = 5;
    /** (0.4.9) The names of the chest designs. */
    public static final String[] CHEST_NAMES = {"oak strongbox", "domed travelling chest", "noble's chest", "pine trunk", "iron-bound coffer"};
    /** The height of a chest's body (m) - where its lid's hinge sits - and its half depth (the hinge at the back, +z). */
    public static final float CHEST_BODY = 0.5f, CHEST_HALF_D = 0.3f;

    /**
     * (0.4.9, gamefixes: redesign the chest, five kinds of it, rigged so the lids open) a chest's body, front toward -z,
     * standing on its floor: an oak strongbox strapped in iron; a domed travelling chest in leather with brass at its
     * corners; a noble's chest of dark walnut banded in gold, a carved panel on its front; a plain pine trunk with rope
     * handles; an iron-bound coffer studded and banded, a great padlock. Inside each, a dark lining (the noble's red),
     * seen when the lid is up. The lid is its own model (chestLid), hinged along the body's back top edge.
     */
    public static Layer[] chestBody(int style, boolean locked) {
        Meshes.Boxes wood = new Meshes.Boxes(), metal = new Meshes.Boxes(), cloth = new Meshes.Boxes();
        float w = 0.45f, d = CHEST_HALF_D, h = CHEST_BODY;
        int body = switch (style) { case 1 -> 0x6A4428; case 2 -> 0x3E2618; case 3 -> 0xC49A62; case 4 -> 0x4A3624; default -> 0x7A5232; };
        int trim = switch (style) { case 1 -> 0xC8A050; case 2 -> 0xD8B04A; case 4 -> 0x3A3A40; default -> 0x454548; };
        int lining = style == 2 ? 0x8A1E24 : 0x2A1E16;
        // the walls, a little thick, the floor of it within, the lining
        wood.span(-w, 0.04f, -d, w, h, -d + 0.04f, body); wood.span(-w, 0.04f, d - 0.04f, w, h, d, body);
        wood.span(-w, 0.04f, -d, -w + 0.04f, h, d, body); wood.span(w - 0.04f, 0.04f, -d, w, h, d, body);
        wood.span(-w, 0.04f, -d, w, 0.09f, d, shadeRgb(body, 0.85f));
        cloth.span(-w + 0.04f, 0.09f, -d + 0.04f, w - 0.04f, 0.1f, d - 0.04f, lining);
        cloth.span(-w + 0.04f, 0.1f, -d + 0.04f, w - 0.04f, h - 0.02f, -d + 0.045f, lining);
        // the boards: a line between each, front and sides (the pine trunk's and the oak's)
        if (style == 0 || style == 3) for (float y = 0.17f; y < h; y += 0.13f) { wood.span(-w - 0.002f, y, -d - 0.002f, w + 0.002f, y + 0.012f, -d + 0.01f, shadeRgb(body, 0.7f)); wood.span(-w - 0.002f, y, -d, -w + 0.01f, y + 0.012f, d, shadeRgb(body, 0.7f)); wood.span(w - 0.01f, y, -d, w + 0.002f, y + 0.012f, d, shadeRgb(body, 0.7f)); }
        // the plinth it stands on (feet at the corners for the noble's)
        if (style == 2) for (float x : new float[]{-w + 0.05f, w - 0.05f}) for (float z : new float[]{-d + 0.05f, d - 0.05f}) wood.span(x - 0.05f, 0, z - 0.05f, x + 0.05f, 0.05f, z + 0.05f, 0x2A1A10);
        else wood.span(-w - 0.01f, 0, -d - 0.01f, w + 0.01f, 0.05f, d + 0.01f, shadeRgb(body, 0.75f));
        switch (style) {
            case 0 -> { for (float x : new float[]{-0.28f, 0.28f}) { metal.span(x - 0.035f, 0.02f, -d - 0.012f, x + 0.035f, h, -d, trim); metal.span(x - 0.035f, 0.02f, d, x + 0.035f, h, d + 0.012f, trim); metal.span(x - 0.035f, 0, -d - 0.012f, x + 0.035f, 0.02f, d + 0.012f, trim); } }
            case 1 -> { // brass caps at the corners, studs along the edges
                for (float x : new float[]{-w, w - 0.07f}) for (float z : new float[]{-d - 0.01f, d - 0.06f}) metal.span(x - 0.005f, 0.02f, z, x + 0.075f, 0.12f, z + 0.07f, trim);
                for (float x = -w + 0.08f; x < w - 0.05f; x += 0.09f) metal.span(x, h - 0.04f, -d - 0.01f, x + 0.02f, h - 0.02f, -d, trim);
                for (float x : new float[]{-w - 0.02f, w + 0.005f}) metal.span(x, 0.26f, -0.07f, x + 0.015f, 0.3f, 0.07f, 0x2A2A2E);   // the side handles
            }
            case 2 -> { // gold bands at the foot and the top, a carved panel on the front
                metal.span(-w - 0.006f, 0.06f, -d - 0.006f, w + 0.006f, 0.09f, d + 0.006f, trim);
                metal.span(-w - 0.006f, h - 0.04f, -d - 0.006f, w + 0.006f, h - 0.01f, d + 0.006f, trim);
                wood.span(-0.3f, 0.14f, -d - 0.012f, 0.3f, 0.4f, -d, 0x4E3220);
                wood.span(-0.26f, 0.18f, -d - 0.018f, 0.26f, 0.36f, -d - 0.012f, 0x5E3E28);
                metal.span(-0.06f, 0.24f, -d - 0.024f, 0.06f, 0.3f, -d - 0.018f, trim);
            }
            case 3 -> { // rope handles at the ends
                for (float x : new float[]{-w - 0.03f, w}) { cloth.span(x, 0.3f, -0.1f, x + 0.03f, 0.33f, 0.1f, 0xB89A6A); cloth.span(x, 0.24f, -0.1f, x + 0.03f, 0.33f, -0.07f, 0xB89A6A); cloth.span(x, 0.24f, 0.07f, x + 0.03f, 0.33f, 0.1f, 0xB89A6A); }
            }
            case 4 -> { // heavy bands, riveted, round every face
                for (float x : new float[]{-0.36f, 0f, 0.36f}) { metal.span(x - 0.045f, 0.02f, -d - 0.015f, x + 0.045f, h, -d, trim); metal.span(x - 0.045f, 0.02f, d, x + 0.045f, h, d + 0.015f, trim);
                    for (float y = 0.1f; y < h; y += 0.12f) metal.span(x - 0.012f, y, -d - 0.025f, x + 0.012f, y + 0.024f, -d - 0.015f, 0x606068); }
                metal.span(-w - 0.015f, 0.02f, -d - 0.015f, w + 0.015f, 0.08f, d + 0.015f, trim);
            }
            default -> { }
        }
        // the hasp on the front's top edge; a lock plate, or a padlock hung from it when it is locked
        metal.span(-0.05f, h - 0.11f, -d - 0.02f, 0.05f, h - 0.01f, -d, style == 2 || style == 1 ? trim : 0x505058);
        if (locked || style == 4) { metal.span(-0.045f, h - 0.2f, -d - 0.05f, 0.045f, h - 0.11f, -d - 0.02f, 0xB89838); metal.span(-0.03f, h - 0.11f, -d - 0.04f, 0.03f, h - 0.08f, -d - 0.03f, 0x6A6A70); }
        return new Layer[]{wood(wood), metal(metal), wood(cloth)};
    }

    /** (0.4.9) A chest's lid, its hinge at the origin (the body's back top edge), lying forward along -z: flat or domed by the design. */
    public static Layer[] chestLid(int style) {
        Meshes.Boxes wood = new Meshes.Boxes(), metal = new Meshes.Boxes(), cloth = new Meshes.Boxes();
        float w = 0.46f, d = CHEST_HALF_D * 2 + 0.02f;
        int body = switch (style) { case 1 -> 0x6A4428; case 2 -> 0x3E2618; case 3 -> 0xC49A62; case 4 -> 0x4A3624; default -> 0x7A5232; };
        int trim = switch (style) { case 1 -> 0xC8A050; case 2 -> 0xD8B04A; case 4 -> 0x3A3A40; default -> 0x454548; };
        if (style == 1) {
            // the dome: stepped in five bands from the front edge over to the back, its leather studded
            for (int i = 0; i < 5; i++) {
                float z0 = -d + i * d / 5, z1 = z0 + d / 5, mid = (z0 + z1) / 2 + d / 2;
                float top = 0.04f + 0.16f * (float) Math.sqrt(Math.max(0, 1 - (mid / (d / 2)) * (mid / (d / 2))));
                wood.span(-w, 0, z0, w, top, z1, shadeRgb(body, 0.95f + i * 0.02f));
                metal.span(-w - 0.006f, top - 0.01f, z0, -w + 0.06f, top + 0.004f, z1, trim); metal.span(w - 0.06f, top - 0.01f, z0, w + 0.006f, top + 0.004f, z1, trim);
            }
            metal.span(-0.04f, -0.02f, -d - 0.012f, 0.04f, 0.1f, -d, trim);
        } else {
            float th = style == 4 ? 0.12f : style == 2 ? 0.11f : 0.09f;
            wood.span(-w, 0, -d, w, th, 0, body);
            wood.span(-w + 0.04f, th, -d + 0.04f, w - 0.04f, th + 0.02f, -0.04f, shadeRgb(body, 1.08f));   // a raised panel
            if (style == 0) for (float x : new float[]{-0.28f, 0.28f}) metal.span(x - 0.035f, -0.002f, -d - 0.012f, x + 0.035f, th + 0.012f, 0.004f, trim);
            if (style == 4) for (float x : new float[]{-0.36f, 0f, 0.36f}) { metal.span(x - 0.045f, -0.002f, -d - 0.015f, x + 0.045f, th + 0.015f, 0.004f, trim); for (float z = -d + 0.06f; z < -0.04f; z += 0.12f) metal.span(x - 0.012f, th + 0.015f, z, x + 0.012f, th + 0.028f, z + 0.024f, 0x606068); }
            if (style == 2) { metal.span(-w - 0.006f, th - 0.02f, -d - 0.006f, w + 0.006f, th + 0.005f, 0.006f, trim); metal.span(-0.08f, th + 0.02f, -d * 0.62f, 0.08f, th + 0.035f, -d * 0.38f, trim); }
            if (style == 3) wood.span(-w, th - 0.01f, -d * 0.55f, w, th + 0.005f, -d * 0.5f, shadeRgb(body, 0.7f));
            metal.span(-0.04f, -0.08f, -d - 0.016f, 0.04f, th, -d, style == 2 ? trim : 0x505058);   // the hasp's tongue
        }
        cloth.span(-w + 0.04f, -0.008f, -d + 0.04f, w - 0.04f, 0, -0.04f, style == 2 ? 0x8A1E24 : 0x2A1E16);   // its lining
        return new Layer[]{wood(wood), metal(metal), wood(cloth)};
    }

    /** (0.4.9) What shows in an open chest that holds something: a heap of goods and a glint of coin. */
    public static Layer[] chestHoard() {
        Meshes.Boxes b = new Meshes.Boxes(), gold = new Meshes.Boxes();
        b.span(-0.3f, 0.1f, -0.16f, -0.02f, 0.26f, 0.16f, 0x8A6A4A);
        b.span(0.02f, 0.1f, -0.14f, 0.3f, 0.2f, 0.12f, 0x6A5A7A);
        gold.span(-0.1f, 0.2f, -0.12f, 0.12f, 0.26f, 0.08f, 0xE0B848);
        gold.span(-0.04f, 0.26f, -0.06f, 0.06f, 0.29f, 0.03f, 0xF0CC60);
        return new Layer[]{wood(b), metal(gold)};
    }

    // ------------------------------------------------------------------ doors
    /** Iron bars, a braced frame, strap hinges and a visible lock, at the ordinary hinge's exact dimensions. */
    public static Layer[] cellDoorLeaf(int height) {
        Meshes.Boxes bars = new Meshes.Boxes();
        for (float x : new float[]{0.045f, 0.955f}) bars.span(x - 0.045f, 0.02f, -0.055f, x + 0.045f, height - 0.02f, 0.055f, 0x454B52);
        for (float y : new float[]{0.08f, height * 0.45f, height - 0.08f}) bars.span(0, y - 0.04f, -0.045f, 1, y + 0.04f, 0.045f, 0x58616A);
        for (int i = 1; i < 6; i++) bars.span(i / 6f - 0.025f, 0.1f, -0.025f, i / 6f + 0.025f, height - 0.1f, 0.025f, 0x65717B);
        for (float y : new float[]{0.3f, height - 0.3f}) bars.span(0, y - 0.075f, -0.075f, 0.22f, y + 0.075f, 0.075f, 0x353B43);
        bars.span(0.8f, 1.05f, -0.09f, 0.98f, 1.3f, 0.09f, 0x353B43);
        bars.span(0.87f, 1.13f, -0.101f, 0.9f, 1.2f, -0.09f, 0x11151A);
        return new Layer[]{metal(bars)};
    }
    /** A door leaf from its hinge (at the origin) along +x, one metre wide and as tall as the doorway. */
    /**
     * (0.2.2, gamefixes) A fence-gate leaf (x 0..1 from the hinge, y up from the ground, a block high): a stile at
     * either end, the fence's two weathered rails at its heights, a diagonal brace from the hinge's foot to the latch
     * side's top that keeps it from sagging, and an iron latch and strap hinges.
     */
    public static Layer[] fenceGateLeaf() {
        Meshes.Boxes w = new Meshes.Boxes(), m = new Meshes.Boxes();
        w.span(0.0f, 0.04f, -0.05f, 0.1f, 0.94f, 0.05f, 0x6A4A2E);              // the hanging stile
        w.span(0.88f, 0.04f, -0.05f, 0.98f, 0.9f, 0.05f, 0x6E4E30);             // the latch stile
        w.span(0.1f, 0.3f, -0.035f, 0.88f, 0.42f, 0.035f, 0x8C6640);            // the rails, as the fence's
        w.span(0.1f, 0.7f, -0.035f, 0.88f, 0.82f, 0.035f, 0x96704A);
        w.span(0.1f, 0.06f, -0.03f, 0.88f, 0.14f, 0.03f, 0x7E5A38);             // a kick board at the foot
        // the brace: a run of short boards climbing from the hinge's foot to the far top, between the rails
        for (int i = 0; i < 7; i++) {
            float x = 0.14f + i * 0.105f, y = 0.14f + i * 0.08f;
            w.span(x, y, -0.028f, x + 0.12f, y + 0.12f, 0.028f, 0x83603C);
        }
        for (float y : new float[]{0.32f, 0.72f}) m.span(0.0f, y, -0.06f, 0.26f, y + 0.07f, 0.06f, 0x3A3A40);   // strap hinges
        m.span(0.9f, 0.56f, -0.075f, 0.99f, 0.62f, 0.075f, 0x2E2E32);           // the latch bar
        return new Layer[]{wood(w), metal(m)};
    }

    public static Layer[] doorLeaf(float height, boolean locked) { return doorLeaf(height, locked, false); }
    /**
     * (0.4.7, gamefixes: double doors did not touch, a gap down the middle) a leaf of a pair runs right to its free edge,
     * with a meeting stile lapped over its partner's, so the two shut flush.
     */
    public static Layer[] doorLeaf(float height, boolean locked, boolean paired) {
        Meshes.Boxes w = new Meshes.Boxes(), m = new Meshes.Boxes();
        w.span(0.02f, 0, -0.05f, paired ? 1.0f : 0.98f, height - 0.02f, 0.05f, 0x8A5E34);
        if (paired) w.span(0.97f, 0.02f, -0.058f, 1.012f, height - 0.04f, -0.05f, 0x6A4426);
        for (float x = 0.25f; x < 0.95f; x += 0.24f) { w.span(x, 0.02f, -0.052f, x + 0.012f, height - 0.04f, -0.05f, 0x6A4426); w.span(x, 0.02f, 0.05f, x + 0.012f, height - 0.04f, 0.052f, 0x6A4426); }
        int band = locked ? 0x3A3A40 : 0x4A4A50;
        for (float y : new float[]{0.25f, height - 0.35f}) { m.span(0.02f, y, -0.058f, 0.9f, y + (locked ? 0.1f : 0.06f), -0.05f, band); m.span(0.02f, y, 0.05f, 0.9f, y + (locked ? 0.1f : 0.06f), 0.058f, band); }
        if (locked) m.span(0.72f, height * 0.45f, -0.07f, 0.9f, height * 0.45f + 0.2f, 0.07f, 0xC8A040);   // the lock plate
        m.span(0.82f, height * 0.48f, -0.1f, 0.88f, height * 0.48f + 0.04f, 0.1f, 0x2A2A2A);                // the handle, both sides
        return new Layer[]{wood(w), metal(m)};
    }
}
