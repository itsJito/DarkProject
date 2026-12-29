package dark.world;

import astratto.bridge.AstrattoNative;
import astratto.bridge.CommandBuffer;
import astratto.bridge.NativeEngine;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.world.Blocks;
import rpg.world.Places;
import rpg.world.WorldMap;

import static rpg.world.Blocks.*;

/**
 * DarkProject's 500 x 500 prototype map, shared by two places with their own police: DevCity and DevTown. A square
 * street grid - nine roads every 48 blocks, eight by eight blocks of 40 - fills [CITY0, CITY1) on both axes. The west
 * five columns of blocks are DevCity, urban and dense (towers at the centre, offices and shopfronts everywhere else);
 * the east three, past the boundary road, are DevTown, residential and suburban (detached houses with lawns, parks, a
 * hangout, its own police station). Outside the ring road is unpoliced wilderness. The ground is flat at the test map's floor height (the first cell a body stands in is
 * {@link #FLOOR}), so the inherited systems that assume a floor keep working.
 * <p>
 * The functional places of the prototype stand round the public square at the centre of the grid; every other
 * block is filled by a seeded generator (taller toward the centre, houses with yards at the edge, a few parks), so no
 * corner of the city is empty. Every place's walls, doors and named anchor points are recorded in {@link #PLACES} for
 * the systems that put fixtures and people in them (dark.world.CityFixtures, dark.ai.CityLife).
 */
public final class DevCity {
    private DevCity() {}

    /** The map's size, height and walking floor (the ground's top blocks are at FLOOR - 1). */
    public static final int S = 500, H = 48, FLOOR = rpg.world.Places.FLOOR;
    /** The street grid: road k runs over [GRID0 + PERIOD k, + ROAD) on each axis; the blocks lie between. */
    public static final int GRID0 = 54, PERIOD = 48, ROAD = 8, BLOCKS = 8, BLOCK = PERIOD - ROAD, WALK = 3;
    public static final int CITY0 = GRID0, CITY1 = GRID0 + PERIOD * BLOCKS + ROAD;
    /** A storey: three cells of room and a slab. */
    public static final int STOREY = 4;
    public static final String CITY = "DevCity", TOWN = "DevTown";
    /** The block column where DevTown begins (its blocks are bx >= TOWN_BX); the boundary is the middle of the road before it. */
    public static final int TOWN_BX = 5, BORDER = GRID0 + PERIOD * TOWN_BX + ROAD / 2;

    public static int road(int k) { return GRID0 + PERIOD * k; }
    /** The first cell of block i (on either axis); the block runs BLOCK cells from there. */
    public static int block0(int i) { return road(i) + ROAD; }
    /** Inside the street grid (DevCity or DevTown: the policed area). */
    public static boolean inCity(double x, double z) { return x >= CITY0 && x < CITY1 && z >= CITY0 && z < CITY1; }
    /** Inside DevTown's part of the grid. */
    public static boolean inTown(double x, double z) { return inCity(x, z) && x >= BORDER; }
    public static String jurisdiction(double x, double z) { return !inCity(x, z) ? Places.OUTSIDE : x >= BORDER ? TOWN : CITY; }
    /** A police department's patrol round. */
    public static float[][] patrol(String jurisdiction) { return (TOWN.equals(jurisdiction) ? TOWN_PATROL : PATROL).toArray(new float[0][]); }
    /** Whether a cell is on a road's asphalt (the grid's roads, not the sidewalks). */
    public static boolean onRoad(int x, int z) { return inCity(x, z) && (Math.floorMod(x - GRID0, PERIOD) < ROAD || Math.floorMod(z - GRID0, PERIOD) < ROAD); }

    /**
     * The walking graph's fixed points: every crossing of the street grid (at the middle of both roads) and one way out
     * past the ring road on each side; linked crossing to neighbouring crossing along the roads, each way out to the
     * crossing it leaves from. Doorways join it at runtime (rpg.ai.Waypoints.doors).
     */
    public static final float[][] WAYPOINTS;
    public static final int[][] LINKS;
    static {
        int n = BLOCKS + 1, mid = n / 2;
        java.util.List<float[]> pts = new java.util.ArrayList<>();
        java.util.List<int[]> links = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) for (int k = 0; k < n; k++) {
            pts.add(new float[]{road(i) + ROAD / 2f, road(k) + ROAD / 2f});
            int at = i * n + k;
            if (i > 0) links.add(new int[]{at - n, at});
            if (k > 0) links.add(new int[]{at - 1, at});
        }
        float out = 18, c = road(mid) + ROAD / 2f;
        float[][] exits = {{CITY0 - out, c}, {CITY1 + out, c}, {c, CITY0 - out}, {c, CITY1 + out}};
        int[] from = {0 * n + mid, (n - 1) * n + mid, mid * n, mid * n + n - 1};
        for (int e = 0; e < 4; e++) { links.add(new int[]{from[e], pts.size()}); pts.add(exits[e]); }
        WAYPOINTS = pts.toArray(new float[0][]);
        LINKS = links.toArray(new int[0][]);
    }

    // ------------------------------------------------------------------ places
    public enum Use { PLAZA, STORE, COMMERCIAL, SUPPLIER, APARTMENTS, UNIT, POLICE, HOSPITAL, GUNSTORE, CLOTHING, DINER, RESTAURANT, CLUBHOUSE, HOME, SHOP, OFFICE, PARK, COMPOUND }

    /** One door: its cells (x, z) on its floor. */
    public record DoorSpec(String name, int[][] cells, int floor, boolean locked, String placeId) {}
    /** One piece of furniture to stand in a place (Furniture.Kind by name; facing 0..3; floor is the cell it stands in). */
    public record Furnish(String kind, String name, int x0, int z0, int x1, int z1, int h, int facing, int floor, String placeId, boolean late) {
        Furnish(String kind, String name, int x0, int z0, int x1, int z1, int h, int facing, int floor, String placeId) { this(kind, name, x0, z0, x1, z1, h, facing, floor, placeId, false); }
    }

    /** A place: its walls' footprint (inclusive), storeys, its doors, its furniture and its named points. */
    public static final class Place {
        public final String id;
        public String name;
        public final Use use;
        public final int x0, z0, x1, z1, storeys;
        boolean extension;
        /** What's screwed into its ceiling: r, g, b. Null: the same bulb as everybody. */
        public float[] bulb;
        public final List<DoorSpec> doors = new ArrayList<>();
        public final List<Furnish> furniture = new ArrayList<>();
        public final Map<String, float[]> points = new LinkedHashMap<>();
        Place(String id, String name, Use use, int x0, int z0, int x1, int z1, int storeys) {
            this.id = id; this.name = name; this.use = use; this.x0 = x0; this.z0 = z0; this.x1 = x1; this.z1 = z1; this.storeys = storeys;
        }
        /** Whether a point is inside the walls (on any storey). */
        public boolean inside(double x, double z) { return x > x0 && x < x1 + 1 && z > z0 && z < z1 + 1; }
        public float[] point(String key) { float[] p = points.get(key); if (p == null) throw new IllegalArgumentException(id + " has no point " + key); return p; }
        public boolean has(String key) { return points.containsKey(key); }
        public float cx() { return (x0 + x1 + 1) / 2f; }
        public float cz() { return (z0 + z1 + 1) / 2f; }
        @Override public String toString() { return name + " [" + x0 + "," + z0 + " - " + x1 + "," + z1 + "]"; }
    }

    public static final List<Place> PLACES = new ArrayList<>();
    private static final Map<String, Place> BY_ID = new LinkedHashMap<>();
    public static Place place(String id) { Place p = BY_ID.get(id); if (p == null) throw new IllegalArgumentException("no place " + id); return p; }
    public static Place placeOrNull(String id) { return BY_ID.get(id); }
    /** The place whose walls hold a point (the innermost, so a unit inside the apartments is found before the building). */
    public static Place placeAt(double x, double z) {
        Place best = null;
        for (Place p : PLACES) if (p.use != Use.PLAZA && p.use != Use.PARK && p.inside(x, z) && (best == null || (p.x1 - p.x0) * (p.z1 - p.z0) < (best.x1 - best.x0) * (best.z1 - best.z0))) best = p;
        return best;
    }
    public static List<Place> of(Use use) { List<Place> l = new ArrayList<>(); for (Place p : PLACES) if (p.use == use) l.add(p); return l; }

    /** Where a new resident arrives (by a notice board, an ATM and the rentable rooms), and which way they face. */
    public static float spawnX, spawnZ, spawnYaw;
    public static final List<BuildingFace> FACADES = new ArrayList<>();
    /** The street lamps' cells (x, z) - for the minimap and the night. */
    public static final List<int[]> LAMPS = new ArrayList<>();
    /** The patrol round the police walk: the square, the store, the apartments, the side streets. */
    public static final List<float[]> PATROL = new ArrayList<>();
    /** DevTown's police round: its avenues and the residential streets. */
    public static final List<float[]> TOWN_PATROL = new ArrayList<>();

    // ------------------------------------------------------------------ the build
    private static byte[] built;
    /** The map's cells (index (x * S + z) * H + y), laid out once per run and reused (the layout is deterministic). */
    public static synchronized byte[] cells() {
        if (built == null) {
            PLACES.clear(); BY_ID.clear(); FACADES.clear(); LAMPS.clear(); PATROL.clear(); TOWN_PATROL.clear();
            built = new Builder().all();
        }
        return built;
    }

    /** Builds DevCity in the engine and makes it the active map. */
    public static long build(NativeEngine e) {
        if (!e.blockTable(Blocks.engineDefs())) throw new IllegalStateException("block table refused: " + e.lastError());
        long t0 = System.nanoTime();
        byte[] c = cells();
        long world = e.createWorld(S, H, S, STONE, c, null, AstrattoNative.WORLD_LIGHT);
        if (world == 0) throw new IllegalStateException("DevCity was refused by the engine: " + e.lastError());
        CommandBuffer b = new CommandBuffer(256);
        b.pristineSave();
        if (!e.edit(world, b)) throw new IllegalStateException("DevCity's pristine copy was refused: " + e.lastError());
        b.free();
        WorldMap.activate("devcity", CITY, S, H, S, FLOOR - 1, spawnX, spawnZ, spawnYaw);
        System.out.printf("[Load] DevCity laid out, made and lit in %.2fs (%d places)%n", (System.nanoTime() - t0) / 1e9, PLACES.size());
        return world;
    }

    // ------------------------------------------------------------------ the builder
    static final class Builder {
        final byte[] c = new byte[S * S * H];
        final java.util.Random rnd = new java.util.Random(0xDA2C17L);
        int homes;

        void set(int x, int y, int z, int b) { if (x >= 0 && x < S && z >= 0 && z < S && y >= 0 && y < H) c[(x * S + z) * H + y] = (byte) b; }
        int get(int x, int y, int z) { return x >= 0 && x < S && z >= 0 && z < S && y >= 0 && y < H ? c[(x * S + z) * H + y] & 0xFF : AIR; }
        void fill(int x0, int y0, int z0, int x1, int y1, int z1, int b) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) set(x, y, z, b);
        }
        void ground(int x, int z, int top) { set(x, FLOOR - 1, z, top); }

        byte[] all() {
            // bedrock and earth under everything, grass on top
            for (int x = 0; x < S; x++) for (int z = 0; z < S; z++) {
                for (int y = 0; y < FLOOR - 2; y++) set(x, y, z, STONE);
                set(x, FLOOR - 2, z, DIRT);
                set(x, FLOOR - 1, z, GRASS);
            }
            wilderness();
            if (rpg.render.Look.county(rpg.render.Look.countyAt(0, 0)).sea()) {
                Coast.beach(S, S, (x, z) -> {
                    ground(x, z, SAND);
                    set(x, FLOOR - 2, z, SAND);
                    int rim = Math.min(Math.min(x,z),Math.min(S-1-x,S-1-z));
                    if (rim < 2) set(x,FLOOR-1,z,WATER);
                    if (rim == 0) { set(x,FLOOR-2,z,WATER); set(x,FLOOR-3,z,SAND); }
                    clearAbove(x, z);
                });
            }
            streets();
            landmarks();
            for (int bx = 0; bx < BLOCKS; bx++) for (int bz = 0; bz < BLOCKS; bz++) if (!taken[bx][bz]) filler(bx, bz);
            for (var a : dark.role.Compounds.placements("devcity")) compound(a);
            bank();
            jeweler();
            lamps();
            patrol();
            militaryBase();
            // Find a continuous strip of dry sand with room for a reclining body.
            for (int z=S/2;z<S-12;z++) {
                boolean clear=true;
                for(int dz=-8;dz<=8;dz++) for(int x=3;x<=6;x++)
                    if(get(x,FLOOR-1,z+dz)!=SAND || get(x,FLOOR,z+dz)!=AIR) clear=false;
                if(!clear) continue;
                Place beach=place("beach","Beach",Use.PARK,3,z-8,7,z+8,0);
                for(int i=0;i<3;i++) pt(beach,"walk"+i,6.5f,z-6.5f+i*6);
                // Leave the waterfront clear and shelter the inland end of the walk.
                fill(3,FLOOR+3,z+6,6,FLOOR+3,z+8,CONCRETE);
                for(int side:new int[]{3,6}) fill(side,FLOOR,z+8,side,FLOOR+2,z+8,FENCE);
                for(int i=0;i<3;i++) pt(beach,"shelter"+i,3.5f+i*1.5f,z+6.5f);
                pt(beach,"map",6.5f,z-1.5f);
                pt(beach,"selfie",3.5f,z+3.5f);
                pt(beach,"gather",5.5f,z+.5f);
                pt(beach,"focus",.5f,z+.5f);
                pt(beach,"chat0",5.5f,z+3.5f);
                pt(beach,"chat1",5.5f,z+5.5f);
                pt(beach,"view",3.5f,z+1.5f);
                pt(beach,"sun0",4.5f,z-5.5f);
                pt(beach,"sun1",4.5f,z-2.5f);
                pt(beach,"pause",4.5f,z+7.5f);
                break;
            }
            return c;
        }

        // ---------------------------------------------------------- streets
        void streets() {
            for (int x = CITY0; x < CITY1; x++) for (int z = CITY0; z < CITY1; z++) {
                int mx = Math.floorMod(x - GRID0, PERIOD), mz = Math.floorMod(z - GRID0, PERIOD);
                boolean rx = mx < ROAD, rz = mz < ROAD;
                if (rx || rz) {
                    int b = ASPHALT;
                    if (rx && !rz) {
                        // a north-south road: the double centre line dashed down the middle, crosswalks by the junctions
                        if (mz >= ROAD + 1 && mz < ROAD + 3) b = CROSSWALK;
                        else if (mz >= PERIOD - 3 && mz < PERIOD - 1) b = CROSSWALK;
                        else if ((mx == 3 || mx == 4) && Math.floorMod(z, 6) < 4) b = LINE_Z;
                    } else if (rz && !rx) {
                        if (mx >= ROAD + 1 && mx < ROAD + 3) b = CROSSWALK;
                        else if (mx >= PERIOD - 3 && mx < PERIOD - 1) b = CROSSWALK;
                        else if ((mz == 3 || mz == 4) && Math.floorMod(x, 6) < 4) b = LINE_X;
                    }
                    ground(x, z, b);
                } else {
                    // the sidewalk round each block's edge
                    int ix = mx - ROAD, iz = mz - ROAD;
                    if (ix < WALK || ix >= BLOCK - WALK || iz < WALK || iz >= BLOCK - WALK) ground(x, z, SIDEWALK);
                }
            }
            // a grass verge and a kerb of sidewalk round the outside of the ring road
            for (int x = CITY0 - 2; x < CITY1 + 2; x++) for (int z = CITY0 - 2; z < CITY1 + 2; z++)
                if (!inCity(x, z)) ground(x, z, SIDEWALK);
        }

        /** Street lamps along every sidewalk, every 12 cells, a post with a lamp on it. */
        void lamps() {
            for (int k = 0; k <= BLOCKS; k++) {
                int r = road(k);
                for (int along = CITY0; along < CITY1; along += 12) {
                    for (int side : new int[]{r - 1, r + ROAD}) {
                        streetLamp(side, along, true); streetLamp(along, side, false);
                    }
                }
            }
        }
        // Preserve the view down the approach to public entrances and the pedestrian path.
        void streetLamp(int x, int z, boolean alongZ) {
            for (int offset : new int[]{0, 3, -3, 5, -5}) {
                int px = x + (alongZ ? 0 : offset), pz = z + (alongZ ? offset : 0);
                if (onRoad(px, pz) || get(px, FLOOR - 1, pz) != SIDEWALK || get(px, FLOOR, pz) != AIR) continue;
                boolean obstructs = false;
                for (Place place : PLACES) {
                    if (place.doors.isEmpty()) continue;
                    int[] cell = place.doors.get(0).cells()[0];
                    int across = Math.abs(alongZ ? cell[0] - px : cell[1] - pz);
                    int along = Math.abs(alongZ ? cell[1] - pz : cell[0] - px);
                    if (across < 9 && along < 4) { obstructs = true; break; }
                }
                if (obstructs) continue;
                for (int[] post : LAMPS)
                    if (Math.abs(post[0] - px) + Math.abs(post[1] - pz) < 5) { obstructs = true; break; }
                if (!obstructs) { lamp(px, pz); return; }
            }
        }

        void lamp(int x, int z) {
            if (!inCity(x, z) && !(x >= CITY0 - 2 && x < CITY1 + 2 && z >= CITY0 - 2 && z < CITY1 + 2)) return;
            if (onRoad(x, z) || get(x, FLOOR, z) != AIR || get(x, FLOOR - 1, z) != SIDEWALK) return;
            // not in a doorway's apron
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (get(x + dx, FLOOR, z + dz) == AIR && get(x + dx, FLOOR + 2, z + dz) != AIR && get(x + dx, FLOOR + 3, z + dz) != AIR) return;
            // CityFixtures installs the destructible post after the doors and interiors.
            LAMPS.add(new int[]{x, z});
        }

        void patrol() {
            int a = road(3) + 4, b = road(5) + 4;
            PATROL.add(new float[]{a + 0.5f, a + 0.5f});
            PATROL.add(new float[]{road(4) + 4.5f, a + 0.5f});
            PATROL.add(new float[]{b + 0.5f, a + 0.5f});
            PATROL.add(new float[]{b + 0.5f, road(4) + 4.5f});
            PATROL.add(new float[]{b + 0.5f, b + 0.5f});
            PATROL.add(new float[]{road(4) + 4.5f, b + 0.5f});
            PATROL.add(new float[]{a + 0.5f, b + 0.5f});
            PATROL.add(new float[]{road(2) + 4.5f, road(4) + 4.5f});
            PATROL.add(new float[]{a + 0.5f, road(4) + 4.5f});
            // DevTown's: up its west avenue, across the north, down the east side, back along the south
            int w = road(TOWN_BX + 1) + 4, e = road(BLOCKS - 1) + 4;
            TOWN_PATROL.add(new float[]{w + 0.5f, road(4) + 4.5f});
            TOWN_PATROL.add(new float[]{w + 0.5f, road(2) + 4.5f});
            TOWN_PATROL.add(new float[]{e + 0.5f, road(2) + 4.5f});
            TOWN_PATROL.add(new float[]{e + 0.5f, road(6) + 4.5f});
            TOWN_PATROL.add(new float[]{w + 0.5f, road(6) + 4.5f});
        }

        // ---------------------------------------------------------- wilderness
        void wilderness() {
            // a pond in the west woods, a meadow in the east, forest everywhere else outside the ring
            for (int x = 0; x < S; x++) for (int z = 0; z < S; z++) {
                if (x >= CITY0 - 3 && x < CITY1 + 3 && z >= CITY0 - 3 && z < CITY1 + 3) continue;
                double n = noise(x * 0.05, z * 0.05);
                if (n > 0.72) ground(x, z, PODZOL);
                else if (n < 0.2) ground(x, z, DRY_GRASS);
            }
            pond(24, 250, 13, 9);
            pond(470, 120, 9, 12);
            for (int k = 0; k < 2600; k++) {
                int x = rnd.nextInt(S), z = rnd.nextInt(S);
                if (x >= CITY0 - 6 && x < CITY1 + 6 && z >= CITY0 - 6 && z < CITY1 + 6) continue;
                if (x < 3 || z < 3 || x > S - 4 || z > S - 4) continue;
                if (get(x, FLOOR - 1, z) == WATER || get(x, FLOOR, z) != AIR) continue;
                if (x > 452 && z > 300 && z < 420) { if (rnd.nextInt(6) == 0) set(x, FLOOR, z, BERRY_BUSH); continue; } // the east meadow
                double r = rnd.nextDouble();
                if (r < 0.62) tree(x, z, rnd.nextInt(3));
                else if (r < 0.82) { if (get(x, FLOOR, z) == AIR) set(x, FLOOR, z, BERRY_BUSH); }
                else if (r < 0.9) boulder(x, z);
            }
            // a dirt trail from the west gate of the ring road round to the pond
            for (int x = 30; x < CITY0 - 2; x++) { int z = 250 + (int) Math.round(Math.sin(x * 0.12) * 4); for (int w = -1; w <= 1; w++) { ground(x, z + w, DIRT); clearAbove(x, z + w); } }
        }
        void clearAbove(int x, int z) { for (int y = FLOOR; y < FLOOR + 9; y++) { int b = get(x, y, z); if (b != AIR) set(x, y, z, AIR); } }
        void pond(int cx, int cz, int rx, int rz) {
            for (int x = cx - rx - 2; x <= cx + rx + 2; x++) for (int z = cz - rz - 2; z <= cz + rz + 2; z++) {
                double d = Math.pow((x - cx) / (double) rx, 2) + Math.pow((z - cz) / (double) rz, 2);
                if (d < 1) { set(x, FLOOR - 1, z, WATER); set(x, FLOOR - 2, z, WATER); set(x, FLOOR - 3, z, SAND); }
                else if (d < 1.5) ground(x, z, SAND);
            }
        }
        void tree(int x, int z, int kind) {
            int log = kind == 0 ? OAK_LOG : kind == 1 ? SPRUCE_LOG : BIRCH_LOG, leaves = kind == 0 ? OAK_LEAVES : kind == 1 ? PINE_LEAVES : LEAVES;
            int h = 4 + rnd.nextInt(3);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (get(x + dx, FLOOR, z + dz) != AIR && Math.abs(dx) + Math.abs(dz) < 2) return;
            for (int y = 0; y < h; y++) set(x, FLOOR + y, z, log);
            int r = kind == 1 ? 2 : 2;
            for (int dy = -1; dy <= 2; dy++) {
                int rr = kind == 1 ? Math.max(0, r - Math.max(0, dy)) : (dy == 2 ? 1 : r);
                for (int dx = -rr; dx <= rr; dx++) for (int dz = -rr; dz <= rr; dz++) {
                    if (Math.abs(dx) == rr && Math.abs(dz) == rr && rnd.nextBoolean()) continue;
                    int yy = FLOOR + h - 1 + dy;
                    if (get(x + dx, yy, z + dz) == AIR) set(x + dx, yy, z + dz, leaves);
                }
            }
            set(x, FLOOR + h + 1 + (kind == 1 ? 1 : 0), z, leaves);
        }
        void boulder(int x, int z) {
            int b = rnd.nextBoolean() ? STONE : GRANITE;
            set(x, FLOOR, z, b);
            if (rnd.nextBoolean()) set(x + 1, FLOOR, z, b);
            if (rnd.nextInt(3) == 0) set(x, FLOOR + 1, z, b);
        }
        static double noise(double x, double z) {
            double v = 0, amp = 1, sum = 0;
            for (int o = 0; o < 3; o++) { v += amp * smooth(x, z, o); sum += amp; amp *= 0.5; x *= 2; z *= 2; }
            return v / sum;
        }
        static double smooth(double x, double z, int o) {
            int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
            double fx = x - xi, fz = z - zi;
            fx = fx * fx * (3 - 2 * fx); fz = fz * fz * (3 - 2 * fz);
            double a = hash(xi, zi, o), b = hash(xi + 1, zi, o), c = hash(xi, zi + 1, o), d = hash(xi + 1, zi + 1, o);
            return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
        }
        static double hash(int x, int z, int o) {
            long h = x * 0x9E3779B97F4A7C15L + z * 0xC2B2AE3D27D4EB4FL + o * 0x165667B19E3779F9L;
            h ^= h >>> 31; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 29;
            return (h >>> 11) * 0x1.0p-53;
        }

        // ---------------------------------------------------------- buildings
        final boolean[][] taken = new boolean[BLOCKS][BLOCKS];
        /** The buildable lot of block (bx, bz), inside its sidewalk: {x0, z0, x1, z1} inclusive. */
        static int[] lot(int bx, int bz) { return new int[]{block0(bx) + WALK, block0(bz) + WALK, block0(bx) + BLOCK - WALK - 1, block0(bz) + BLOCK - WALK - 1}; }

        Place place(String id, String name, Use use, int x0, int z0, int x1, int z1, int storeys) {
            Place p = new Place(id, name, use, x0, z0, x1, z1, storeys);
            PLACES.add(p); BY_ID.put(id, p);
            return p;
        }
        static void pt(Place p, String key, float x, float z) { p.points.put(key, new float[]{x, FLOOR, z}); }
        static void pt(Place p, String key, float x, float y, float z) { p.points.put(key, new float[]{x, y, z}); }
        static void furnish(Place p, String kind, String name, int x0, int z0, int x1, int z1, int h, int facing) { p.furniture.add(new Furnish(kind, name, x0, z0, x1, z1, h, facing, FLOOR, p.id)); }
        static void furnishUp(Place p, int floor, String kind, String name, int x0, int z0, int x1, int z1, int h, int facing) { p.furniture.add(new Furnish(kind, name, x0, z0, x1, z1, h, facing, floor, p.id)); }

        /**
         * A building's shell: walls (inclusive footprint) of a material, its storeys, windows two cells tall on every
         * storey every other cell, a slab between storeys (lamps let into the ceiling), a flat gravel roof with a parapet.
         * The ground floor is floored with the given block. Interior partitions are added after.
         */
        void shell(int x0, int z0, int x1, int z1, int storeys, int wall, int glass, int floor, boolean shopfront) {
            BuildingFace.addShell(FACADES, x0, z0, x1, z1, FLOOR, STOREY, storeys, wall, shopfront);
            int top = FLOOR + storeys * STOREY - 1;
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
                set(x, FLOOR - 1, z, edge ? wall : floor);
                for (int y = FLOOR; y <= top; y++) set(x, y, z, edge ? wall : AIR);
                for (int s = 1; s <= storeys; s++) set(x, FLOOR + s * STOREY - 1, z, edge ? wall : CONCRETE);
                // the roof over the top storey's ceiling: gravel, a parapet round it
                set(x, top + 1, z, edge ? wall : GRAVEL);
                if (edge) set(x, top + 2, z, wall);
            }
            for (int s = 0; s < storeys; s++) {
                int y0 = FLOOR + s * STOREY;
                for (int x = x0 + 1; x < x1; x++) for (int z : new int[]{z0, z1}) window(x, y0, z, x - x0, x1 - x0, glass, s == 0 && shopfront);
                for (int z = z0 + 1; z < z1; z++) for (int x : new int[]{x0, x1}) window(x, y0, z, z - z0, z1 - z0, glass, s == 0 && shopfront);
                // ceiling lights
                for (int x = x0 + 3; x < x1 - 1; x += 5) for (int z = z0 + 3; z < z1 - 1; z += 5) set(x, y0 + STOREY - 1, z, LAMP);
            }
        }
        void window(int x, int y0, int z, int along, int len, int glass, boolean shopfront) {
            if (along <= 0 || along >= len) return;
            if (shopfront) { if (along > 1 && along < len - 1) { set(x, y0 + 1, z, glass); set(x, y0 + 2, z, glass); set(x, y0, z, glass); } return; }
            if (along % 2 == 0 && along > 1 && along < len - 1) { set(x, y0 + 1, z, glass); set(x, y0 + 2, z, glass); }
        }
        /** A doorway in a wall, two cells tall: its cells (x, z) - the gap is cut here; the Door object is made by the fixtures. */
        int[][] doorway(Place p, String name, int x, int z, int dx, int dz, int width, boolean locked) { return doorwayAt(p, name, x, z, dx, dz, width, locked, FLOOR); }
        int[][] doorwayAt(Place p, String name, int x, int z, int dx, int dz, int width, boolean locked, int floor) {
            int[][] cells = new int[width][];
            for (int i = 0; i < width; i++) {
                int cx = x + dx * i, cz = z + dz * i;
                cells[i] = new int[]{cx, cz};
                set(cx, floor, cz, AIR); set(cx, floor + 1, cz, AIR);
                set(cx, floor + 2, cz, get(cx, floor + 3, cz) == AIR ? CONCRETE : get(cx, floor + 2, cz) == AIR ? CONCRETE : get(cx, floor + 2, cz));
            }
            if (p != null) p.doors.add(new DoorSpec(name, cells, floor, locked, p.id));
            return cells;
        }
        /**
         * A façade's entrance on a building nobody enters (decorative façades are scenery, never advertised as
         * enterable): the wall runs on unbroken - no door that looks usable and is not, no door block's collision standing
         * out from the wall.
         */
        void sealedEntrance(int x, int z, int dx, int dz, int width, int wall) {
            for (int i = 0; i < width; i++) { set(x + dx * i, FLOOR, z + dz * i, wall); set(x + dx * i, FLOOR + 1, z + dz * i, wall); }
        }
        /** An inside wall on the ground floor from (x0, z0) to (x1, z1) - one row or column - full storey height. */
        void partition(int x0, int z0, int x1, int z1, int block) { partitionAt(x0, z0, x1, z1, block, FLOOR); }
        void partitionAt(int x0, int z0, int x1, int z1, int block, int floor) { fill(x0, floor, z0, x1, floor + 2, z1, block); }
        /** A flight of stairs up one storey from (x, z), rising toward (dx, dz): footing under each step, the slab cut above. */
        void stairs(int x, int z, int dx, int dz, int width, int floor) {
            for (int i = 0; i < STOREY; i++) for (int w = 0; w < width; w++) {
                int sx = x + dx * i + (dz != 0 ? w : 0), sz = z + dz * i + (dx != 0 ? w : 0);
                if (i > 0) fill(sx, floor, sz, sx, floor + i - 1, sz, CONCRETE);
                set(sx, floor + i, sz, STAIRS);
                for (int y = floor + i + 1; y <= floor + i + 3; y++) set(sx, y, sz, AIR);
            }
        }

        // ---------------------------------------------------------- the landmarks
        /** The east meadow connects to the end of the cross street without moving existing lots. */
        void militaryBase() {
            int west = CITY1 + 6, east = S - 8, mid = GRID0 + 6 * PERIOD + ROAD / 2;
            int north = mid - 24, south = mid + 24;
            Place base = place("military", "Military Base", Use.OFFICE, west, north, east, south, 0);
            for (int x = CITY1; x <= east; x++) for (int z = north; z <= south; z++) {
                if (x < west && Math.abs(z-mid) > 4) continue;
                clearAbove(x,z);
                ground(x,z, Math.abs(z-mid) < 4 ? ASPHALT : CONCRETE);
                if (x == east || x == west && Math.abs(z-mid)>3 || z==north || z==south)
                    fill(x,FLOOR,z,x,FLOOR+1,z,IRON_BARS);
            }
            pt(base, "door", west+.5f, mid+.5f);
            pt(base, "gather", west+10.5f, mid+.5f);
            for (int side : new int[]{-1,1}) {
                int z0 = side < 0 ? north+2 : south-9;
                shell(west+4,z0,east-4,z0+7,1,CONCRETE,LIGHT_BLUE_GLASS,FLOOR_TILE,false);
                int front = side < 0 ? z0+7 : z0;
                for (int dx : new int[]{10, 28}) {
                    fill(west+dx,FLOOR,front,west+dx+1,FLOOR+2,front,AIR);
                    fill(west+dx-1,FLOOR+3,front-side,west+dx+2,FLOOR+3,front-side,IRON_BLOCK);
                }
                for (int i=0;i<25;i++) {
                    int x=west+4+(i%9)*4, z=mid+side*(5+i/9*3);
                    if (i%9 >= 6 && i < 9) { x = west+6+(i%9-6)*4; z = mid+side*7; }   // these three would be stood in the soup
                    pt(base,"post"+(i+(side>0?25:0)),x+.5f,z+.5f);
                }
            }
            // (gamefixes: the base's own life) bunks inside both barracks, the gate's two guard points, the patrol's
            // waypoints along the fence and the road, and the yard on the road strip where the vehicles would stand
            for (int side : new int[]{-1,1}) {
                int z0 = side < 0 ? north+2 : south-9;
                for (int k=0;k<26;k++) pt(base,"bunk"+(k+(side>0?26:0)),west+6+(k%13)*2.6f+.5f,z0+(k<13?2:5)+.5f);
            }
            pt(base,"gate0",west+1.5f,mid-2.5f); pt(base,"gate1",west+1.5f,mid+3.5f);
            float[][] loop = {{west+3,mid},{east-2,mid},{east-2,north+1},{west+2,north+1},{west+2,mid-1},{east-2,mid+1},{east-2,south-1},{west+2,south-1},{west+2,mid+1}};
            for (int k=0;k<loop.length;k++) pt(base,"patrol"+k,loop[k][0]+.5f,loop[k][1]+.5f);
            for (int k=0;k<12;k++) pt(base,"yard"+k,west+12+(k%6)*2.4f+.5f,mid+(k<6?-2:2)+.5f);
            mess(base, east-14, mid);
        }
        /** Alex: somewhere for the army to sit down. The dead end of the base road, roofed over: four tables, four to a table, and every chair's got its own way in past the end of the table. Nobody has to climb behind anybody: a way in from the road and one from each barracks. */
        void mess(Place base, int x, int mid) {
            shell(x, mid-6, x+10, mid+6, 1, CONCRETE, LIGHT_BLUE_GLASS, FLOOR_TILE, false);
            fill(x, FLOOR, mid-1, x, FLOOR+2, mid+1, AIR);
            for (int side : new int[]{-6, 6}) fill(x+5, FLOOR, mid+side, x+5, FLOOR+2, mid+side, AIR);
            furnish(base, "COUNTER", "Serving counter", x+9, mid-1, x+9, mid+1, 1, 3);
            for (int side : new int[]{-1, 1}) for (int at : new int[]{x+2, x+6}) {
                int row = mid+side*4;
                furnish(base, "TABLE", "Mess table", at, row, at+1, row, 1, 0);
                for (int k = 0; k < 2; k++) { furnish(base, "CHAIR", "Mess chair", at+k, row-1, at+k, row-1, 1, 2); furnish(base, "CHAIR", "Mess chair", at+k, row+1, at+k, row+1, 1, 0); }
            }
            pt(base, "mess", x+1.5f, mid+.5f);
        }

        /**
         * A lot for somebody's compound. The building itself goes up when the game starts; this is the yard round it and
         * where its people stand. Done after the filler so nobody else's house moves.
         */
        void compound(dark.role.Compounds.Placement a) {
            int[] l = lot(a.bx(), a.bz());
            PLACES.removeIf(p -> { boolean ours = p.x0 >= l[0] && p.x1 <= l[2] && p.z0 >= l[1] && p.z1 <= l[3]; if (ours) BY_ID.remove(p.id); return ours; });
            FACADES.removeIf(f -> f.x() >= l[0] - 1 && f.x() <= l[2] + 1 && f.z() >= l[1] - 1 && f.z() <= l[3] + 1);
            for (int x = l[0]; x <= l[2]; x++) for (int z = l[1]; z <= l[3]; z++) {
                for (int y = FLOOR; y < H; y++) set(x, y, z, AIR);
                ground(x, z, (x + z) % 11 == 0 ? CONCRETE : GRAVEL);
            }
            int w = a.rows()[0].length(), d = a.rows().length, x0 = a.x0(), z0 = a.z0(), x1 = x0 + w - 1, z1 = z0 + d - 1;
            for (int x = x0 - 2; x <= x1 + 2; x++) for (int z = z0 - 2; z <= z1 + 2; z++) if (x >= l[0] && x <= l[2] && z >= l[1] && z <= l[3]) ground(x, z, CONCRETE);
            // fence round the edge, left open wherever a door looks out
            boolean[] gapX = new boolean[S], gapZ = new boolean[S];
            for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (a.rows()[z].charAt(x) == 'D') {
                if (z == 0 || z == d - 1) for (int k = -2; k <= 2; k++) gapX[x0 + x + k] = true; else for (int k = -2; k <= 2; k++) gapZ[z0 + z + k] = true;
            }
            for (int x = l[0]; x <= l[2]; x++) if (!gapX[x]) for (int z : new int[]{l[1], l[3]}) { set(x, FLOOR, z, FENCE); set(x, FLOOR + 1, z, FENCE); }
            for (int z = l[1]; z <= l[3]; z++) if (!gapZ[z]) for (int x : new int[]{l[0], l[2]}) { set(x, FLOOR, z, FENCE); set(x, FLOOR + 1, z, FENCE); }
            Place p = place(a.place(), a.title(), Use.COMPOUND, x0, z0, x1, z1, 1);
            int k = 0;
            for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (a.rows()[z].charAt(x) == 'P') pt(p, "p" + k++, x0 + x + .5f, z0 + z + .5f);
            for (int z = 0; z < d && !p.has("door"); z++) for (int x = 0; x < w; x++) if (a.rows()[z].charAt(x) == 'D') { pt(p, "door", x0 + x + .5f + (x == 0 ? -2 : x == w - 1 ? 2 : 0), z0 + z + .5f + (z == 0 ? -2 : z == d - 1 ? 2 : 0)); break; }
            // the pavement past the gate, where anybody with something to sell stands
            float[] dr = p.point("door"); float ox = Math.signum(dr[0] - (x0 + x1 + 1) / 2f), oz = Math.signum(dr[2] - (z0 + z1 + 1) / 2f);
            boolean side = dr[0] < x0 || dr[0] > x1 + 1;
            pt(p, "corner", side ? (ox > 0 ? l[2] + 2.5f : l[0] - 1.5f) : dr[0] + 2, side ? dr[2] + 2 : (oz > 0 ? l[3] + 2.5f : l[1] - 1.5f));
        }

        void landmarks() {
            plaza(3, 3);
            generalStore(4, 3);
            apartments(3, 4);
            police(2, 3);
            hospital(3, 2);
            gunsAndClothes(4, 4);
            restaurant(2, 4);
            warehouse(2, 2);
            park(1, 6, "West Park");
            // DevTown
            clubhouse(5, 5);
            unionHall(5, 2);
            townPolice(6, 3);
            statePrison(6, 4);
            park(6, 1, "North Park"); park(6, 6, "East Park");
        }

        void plaza(int bx, int bz) {
            taken[bx][bz] = true;
            int x0 = block0(bx), z0 = block0(bz), x1 = x0 + BLOCK - 1, z1 = z0 + BLOCK - 1;
            Place p = place("plaza", "DevCity Plaza", Use.PLAZA, x0, z0, x1, z1, 0);
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                int ix = x - x0, iz = z - z0;
                boolean border = ix < WALK || iz < WALK || ix >= BLOCK - WALK || iz >= BLOCK - WALK;
                ground(x, z, border || ix % 8 == 0 || iz % 8 == 0 ? SIDEWALK : FLAGSTONE);
            }
            int cx = x0 + BLOCK / 2, cz = z0 + BLOCK / 2;
            // the fountain: a stone basin of water with a column in the middle
            for (int x = cx - 4; x <= cx + 3; x++) for (int z = cz - 4; z <= cz + 3; z++) {
                boolean rim = x == cx - 4 || x == cx + 3 || z == cz - 4 || z == cz + 3;
                if (rim) set(x, FLOOR, z, STONE_BRICKS);
                else { set(x, FLOOR - 1, z, WATER); set(x, FLOOR - 2, z, STONE_BRICKS); }
            }
            fill(cx - 1, FLOOR - 1, cz - 1, cx, FLOOR + 1, cz, STONE_BRICKS);
            set(cx - 1, FLOOR + 2, cz - 1, LAMP);
            // four planters with trees, grass round them
            for (int[] q : new int[][]{{x0 + 8, z0 + 8}, {x1 - 8, z0 + 8}, {x0 + 8, z1 - 8}, {x1 - 8, z1 - 8}}) {
                for (int x = q[0] - 2; x <= q[0] + 2; x++) for (int z = q[1] - 2; z <= q[1] + 2; z++) ground(x, z, GRASS);
                for (int x = q[0] - 2; x <= q[0] + 2; x++) for (int z = q[1] - 2; z <= q[1] + 2; z++) if (Math.abs(x - q[0]) == 2 || Math.abs(z - q[1]) == 2) set(x, FLOOR, z, HEDGE);
                tree(q[0], q[1], 0);
            }
            // benches facing the fountain
            furnish(p, "BENCH", "Bench", cx - 2, cz - 8, cx + 1, cz - 8, 1, 2);
            furnish(p, "BENCH", "Bench", cx - 2, cz + 7, cx + 1, cz + 7, 1, 0);
            furnish(p, "BENCH", "Bench", cx - 8, cz - 2, cx - 8, cz + 1, 1, 1);
            furnish(p, "BENCH", "Bench", cx + 7, cz - 2, cx + 7, cz + 1, 1, 3);
            // the notice board (opportunities) and a street ATM on the square's south-east, where a new resident arrives
            pt(p, "notice", x1 - 6.5f, z1 - 4.5f);
            pt(p, "atm", x1 - 3.5f, z1 - 8.5f);
            // A meeting point beside the basin, clear of the stone centre column.
            pt(p, "fountain", cx + .5f, cz + 4.5f);
            pt(p, "gather", cx - 6, cz + 6);
            promenade(p, cx, cz, true);
            spawnX = x1 - 4.5f; spawnZ = z1 - 5.0f;
            spawnYaw = (float) Math.atan2(-(cx - spawnX), -(cz - spawnZ));
        }

        void generalStore(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            int x0 = l[0] + 1, z0 = l[1] + 2, x1 = x0 + 22, z1 = z0 + 20;
            Place p = place("store", "General Store", Use.STORE, x0, z0, x1, z1, 1);
            shell(x0, z0, x1, z1, 1, BRICK, GLASS, FLOOR_TILE, true);
            // The shopfront has a continuous concrete lintel and a light parapet
            // coping. Return both courses at the corners to frame the street face.
            int lintel = FLOOR + STOREY - 1;
            int coping = lintel + 2;
            for (int z = z0; z <= z1; z++) {
                set(x0, lintel, z, CONCRETE);
                set(x0, coping, z, WHITE_ASHLAR);
            }
            for (int x = x0 + 1; x <= x0 + 3; x++) {
                for (int z : new int[]{z0, z1}) {
                    set(x, lintel, z, CONCRETE);
                    set(x, coping, z, WHITE_ASHLAR);
                }
            }
            int dz = z0 + 9;
            doorway(p, "General Store door", x0, dz, 0, 1, 2, false);
            // the stockroom across the back, its own door, and the service door out to the loading bay
            partition(x1 - 6, z0 + 1, x1 - 6, z1 - 1, CONCRETE);
            int stockDoorZ = z0 + 3;
            doorway(p, "Stockroom door", x1 - 6, stockDoorZ, 0, 1, 1, true);
            doorway(p, "Service door", x1, z1 - 4, 0, 1, 1, true);
            furnish(p, "COUNTER", "Store counter", x0 + 3, z0 + 2, x0 + 3, z0 + 6, 1, 1);
            for (int a = 0; a < 3; a++) {
                int sx = x0 + 7 + a * 4;
                furnish(p, "SHELVES", "Store shelves", sx, sx == x1 - 7 ? stockDoorZ + 1 : z0 + 3, sx, z0 + 8, 2, 1);
                furnish(p, "SHELVES", "Store shelves", sx, z0 + 12, sx, z0 + 17, 2, 1);
            }
            furnish(p, "SHELVES", "Stockroom shelves", x1 - 2, z0 + 2, x1 - 1, z0 + 8, 2, 3);
            furnish(p, "CRATE", "Crates", x1 - 3, z1 - 3, x1 - 2, z1 - 2, 1, 0);
            pt(p, "counter", x0 + 2.0f, z0 + 4.5f);
            pt(p, "clerk", x0 + 2.0f, z0 + 4.5f);
            pt(p, "register", x0 + 3.5f, z0 + 4.5f);
            pt(p, "customer", x0 + 5.0f, z0 + 4.5f);
            pt(p, "atm", x0 + 1.5f, z1 - 2.5f);
            pt(p, "stock", x1 - 2.5f, z0 + 5.5f);
            pt(p, "dock", x1 + 2.5f, z1 - 3.5f);
            pt(p, "aisle", x0 + 9.5f, z0 + 10.5f);
            pt(p, "door", x0 - 1.5f, dz + 1f);
            // the vacant storefront for lease south of the store
            int cz0 = z1 + 3, cz1 = l[3];
            Place u = place("commercial", "Vacant Storefront", Use.COMMERCIAL, x0, cz0, x1 - 6, cz1, 1);
            shell(x0, cz0, x1 - 6, cz1, 1, STUCCO, GLASS, PARQUET, true);
            doorway(u, "Storefront door", x0, cz0 + 3, 0, 1, 2, true);
            furnish(u, "COUNTER", "Shop counter", x0 + 4, cz0 + 2, x0 + 4, cz0 + 5, 1, 1);
            furnish(u, "SHELVES", "Empty shelves", x1 - 8, cz0 + 1, x1 - 7, cz0 + 4, 2, 3);
            pt(u, "counter", x0 + 3.0f, cz0 + 3.5f);
            pt(u, "manage", x0 + 5.5f, cz0 + 3.5f);
            pt(u, "door", x0 - 1.5f, cz0 + 4f);
            // the supplier's loading bay behind the store (an import arrives here)
            Place dock = place("dock", "Store Loading Bay", Use.SUPPLIER, x1 + 1, z0, l[2], z1, 0);
            for (int x = x1 + 1; x <= l[2]; x++) for (int z = z0; z <= z1; z++) ground(x, z, CONCRETE);
            pt(dock, "drop", x1 + 3.5f, z1 - 3.5f);
        }

        void apartments(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            int x0 = l[0] + 1, z0 = l[1] + 1, x1 = l[2] - 1, z1 = z0 + 22;
            Place p = place("apartments", "DevCity Apartments", Use.APARTMENTS, x0, z0, x1, z1, 3);
            shell(x0, z0, x1, z1, 3, BRICK, GLASS, PARQUET, false);
            int mid = (x0 + x1) / 2;
            doorway(p, "Apartments entrance", mid, z0, 1, 0, 2, false);
            // the lobby in the middle, a unit either side, the landlord's desk, the stairs at the back
            int wa = x0 + 9, wb = x1 - 9;
            partition(wa, z0 + 1, wa, z1 - 1, PLASTER);
            partition(wb, z0 + 1, wb, z1 - 1, PLASTER);
            furnish(p, "DESK", "Landlord's desk", mid - 3, z0 + 5, mid - 1, z0 + 5, 1, 2);
            furnish(p, "PLANTER", "Potted plant", wa + 1, z0 + 1, wa + 1, z0 + 1, 1, 0);
            furnish(p, "SOFA", "Lobby sofa", wb - 3, z0 + 9, wb - 1, z0 + 9, 1, 2);
            pt(p, "landlord", mid - 2f, z0 + 4.2f);
            pt(p, "desk", mid - 2f, z0 + 6.8f);
            pt(p, "lobby", mid + 0.5f, z0 + 8.5f);
            pt(p, "door", mid + 1f, z0 - 1.5f);
            stairs(mid - 1, z1 - 2, 0, -1, 3, FLOOR);
            // the two ground-floor units and two upstairs, each with a bed, a wardrobe, a locker and a safehouse marker
            unit(p, "unit_a", "Apartment 1A", x0 + 1, z0 + 1, wa - 1, z1 - 1, wa, z0 + 4, FLOOR, true);
            unit(p, "unit_b", "Apartment 1B", wb + 1, z0 + 1, x1 - 1, z1 - 1, wb, z0 + 4, FLOOR, false);
            int up = FLOOR + STOREY;
            partitionAt(wa, z0 + 1, wa, z1 - 1, PLASTER, up);
            partitionAt(wb, z0 + 1, wb, z1 - 1, PLASTER, up);
            unit(p, "unit_c", "Apartment 2A", x0 + 1, z0 + 1, wa - 1, z1 - 1, wa, z0 + 4, up, true);
            unit(p, "unit_d", "Apartment 2B", wb + 1, z0 + 1, x1 - 1, z1 - 1, wb, z0 + 4, up, false);
            pt(p, "upstairs", mid + 0.5f, up, z0 + 8.5f);
            // the top floor: a second flight from the first-floor landing (beside the first, never over it) and one small
            // studio let cheaply by the week, the rest of the floor the building's own store rooms
            int top = up + STOREY;
            stairs(wa + 1, z1 - 2, 0, -1, 3, up);
            partitionAt(wa, z0 + 1, wa, z1 - 1, PLASTER, top);
            partitionAt(wb, z0 + 1, wb, z1 - 1, PLASTER, top);
            unit(p, "unit_e", "Apartment 3A", x0 + 1, z0 + 1, wa - 1, z1 - 1, wa, z0 + 4, top, true);
            pt(p, "topfloor", mid + 0.5f, top, z0 + 8.5f);
            // a courtyard behind
            for (int x = x0; x <= x1; x++) for (int z = z1 + 2; z <= l[3]; z++) ground(x, z, (x + z) % 7 == 0 ? FLAGSTONE : GRASS);
            tree(x0 + 4, l[3] - 3, 0); tree(x1 - 4, l[3] - 3, 0);
        }
        /** A rentable unit: walls given (inclusive interior), its door in the partition at (dx, dz), furniture by side. */
        void unit(Place building, String id, String name, int ix0, int iz0, int ix1, int iz1, int doorX, int doorZ, int floor, boolean west) {
            Place u = place(id, name, Use.UNIT, ix0 - (west ? 1 : 0), iz0 - 1, ix1 + (west ? 0 : 1), iz1 + 1, 1);
            doorwayAt(u, name + " door", doorX, doorZ, 0, 1, 1, true, floor);
            int bedX = west ? ix0 : ix1 - 1;
            furnishUp(u, floor, "BED", "Bed", bedX, iz1 - 3, bedX + 1, iz1 - 1, 1, west ? 3 : 1);
            furnishUp(u, floor, "NIGHTSTAND", "Nightstand", bedX, iz1 - 4, bedX, iz1 - 4, 1, west ? 1 : 3);
            furnishUp(u, floor, "WARDROBE", "Wardrobe", west ? ix0 : ix1, iz0 + 6, west ? ix0 : ix1, iz0 + 7, 2, west ? 1 : 3);
            furnishUp(u, floor, "DRESSER", "Storage locker", west ? ix0 : ix1, iz0 + 9, west ? ix0 : ix1, iz0 + 9, 2, west ? 1 : 3);
            furnishUp(u, floor, "TABLE", "Table", (ix0 + ix1) / 2, iz0 + 11, (ix0 + ix1) / 2, iz0 + 11, 1, 0);
            furnishUp(u, floor, "RUG", "Rug", ix0 + 2, iz0 + 13, ix1 - 2, iz0 + 15, 1, 0);
            float wx = west ? ix0 + 1.3f : ix1 - 0.3f;
            pt(u, "wardrobe", wx, floor, iz0 + 7.0f);
            pt(u, "locker", wx, floor, iz0 + 9.5f);
            pt(u, "bed", west ? bedX + 2.4f : bedX - 0.4f, floor, iz1 - 1.5f);
            pt(u, "spawn", (ix0 + ix1 + 1) / 2f, floor, iz0 + 4.5f);
            pt(u, "manage", west ? doorX - 1.5f : doorX + 1.5f, floor, doorZ + 1.5f);
            pt(u, "door", west ? doorX + 1.5f : doorX - 0.5f, floor, doorZ + 0.5f);
        }

        void police(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            int x0 = l[0] + 1, z0 = l[1] + 1, x1 = l[2], z1 = l[3] - 3;
            Place p = place("police", "DevCity Police Department", Use.POLICE, x0, z0, x1, z1, 2);
            shell(x0, z0, x1, z1, 2, CONCRETE, LIGHT_BLUE_GLASS, FLOOR_TILE, false);
            int dz = z0 + 12;
            doorway(p, "Police station doors", x1, dz, 0, 1, 2, false);
            // the lobby and front desk by the doors; the booking hall; the cell block along the west wall
            int lobbyW = x1 - 11, cellE = x0 + 9;
            partition(lobbyW, z0 + 1, lobbyW, z1 - 1, CONCRETE);
            doorway(p, "Booking door", lobbyW, dz + 6, 0, 1, 1, true);
            furnish(p, "COUNTER", "Front desk", x1 - 6, dz - 3, x1 - 6, dz + 4, 1, 1);
            furnish(p, "CHAIR", "Waiting chair", x1 - 2, z0 + 2, x1 - 2, z0 + 2, 1, 2);
            furnish(p, "CHAIR", "Waiting chair", x1 - 3, z0 + 2, x1 - 3, z0 + 2, 1, 2);
            furnish(p, "PLANTER", "Potted plant", x1 - 1, z1 - 1, x1 - 1, z1 - 1, 1, 0);
            pt(p, "desk", x1 - 4.5f, dz + 1f);
            pt(p, "deskOfficer", x1 - 7.5f, dz + 1f);
            pt(p, "door", x1 + 1.5f, dz + 1f);
            // the sergeant's office in the lobby's south end
            partition(lobbyW + 1, z1 - 8, x1 - 1, z1 - 8, CONCRETE);
            doorway(p, "Sergeant's office door", x1 - 3, z1 - 8, 1, 0, 1, true);
            furnish(p, "DESK", "Sergeant's desk", lobbyW + 3, z1 - 4, lobbyW + 5, z1 - 4, 1, 0);
            furnish(p, "BOOKCASE", "Case files", lobbyW + 1, z1 - 2, lobbyW + 1, z1 - 1, 2, 1);
            pt(p, "sergeant", lobbyW + 4.5f, z1 - 2.8f);
            // booking: a desk, the evidence lockers, the duty lockers
            furnish(p, "DESK", "Booking desk", cellE + 4, dz - 2, cellE + 4, dz + 1, 1, 1);
            furnish(p, "DISPLAY_CABINET", "Evidence lockers", lobbyW - 1, z0 + 1, lobbyW - 1, z0 + 3, 2, 3);
            furnish(p, "WARDROBE", "Duty lockers", lobbyW - 1, z1 - 3, lobbyW - 1, z1 - 2, 2, 3);
            pt(p, "booking", cellE + 3.0f, dz - 0.5f);
            pt(p, "evidence", lobbyW - 1.6f, z0 + 2.5f);
            pt(p, "duty", lobbyW - 1.6f, z1 - 2.0f);
            // the cell block: three cells behind bars, the guard's post, the common area with its tables
            partition(cellE, z0 + 1, cellE, z1 - 1, CONCRETE);
            doorway(p, "Cell block door", cellE, dz + 2, 0, 1, 1, true);
            int[] cz = {z0 + 1, z0 + 6, z0 + 11};
            for (int i = 0; i < cz.length; i++) {
                int a = cz[i], b = a + 3;
                // the wall to the next cell: from the back wall to the bars only (gamefixes: NPCs stood around - running on
                // across the corridor it sealed the guard's post and the common area off from the cell block door)
                fill(x0 + 1, FLOOR, b + 1, x0 + 5, FLOOR + 2, b + 1, CONCRETE);
                fill(x0 + 5, FLOOR, a, x0 + 5, FLOOR + 2, b, IRON_BARS);                      // the bars along the front
                doorwayAt(p, "Cell " + (i + 1) + " door", x0 + 5, a + 1, 0, 1, 1, true, FLOOR);
                furnish(p, "SLAB", "Cell bunk", x0 + 1, a, x0 + 2, a, 1, 2);
                pt(p, "cell" + (i + 1), x0 + 3.0f, a + 2.0f);
                pt(p, "cellGate" + (i + 1), x0 + 5.5f, a + 1.5f);
                pt(p, "cellOut" + (i + 1), x0 + 7.0f, a + 1.5f);
            }
            int common = z0 + 17;
            furnish(p, "TABLE", "Mess table", x0 + 2, common + 2, x0 + 4, common + 3, 1, 0);
            furnish(p, "BENCH", "Mess bench", x0 + 2, common + 1, x0 + 4, common + 1, 1, 2);
            furnish(p, "CHAIR", "Guard's chair", cellE - 2, common - 2, cellE - 2, common - 2, 1, 3);
            pt(p, "guard", cellE - 2.5f, common - 1f);
            pt(p, "common", x0 + 3.5f, common + 5.5f);
            // the maintenance hatch at the back of the common area (the designed way out): a vent onto the yard
            set(x0, FLOOR, z1 - 2, IRON_BARS);
            pt(p, "hatch", x0 + 1.2f, z1 - 1.5f);
            pt(p, "yard", x0 - 2.5f, z1 - 1.5f);
            pt(p, "release", x1 + 2.5f, dz - 2f);
            // the yard behind the station
            for (int x = l[0]; x < x0; x++) for (int z = z0; z <= l[3]; z++) ground(x, z, GRAVEL);
            for (int x = x0; x <= x1; x++) for (int z = z1 + 1; z <= l[3]; z++) ground(x, z, GRAVEL);
        }

        void hospital(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            int x0 = l[0] + 1, z0 = l[1] + 1, x1 = l[2] - 1, z1 = l[3];
            Place p = place("hospital", "DevCity Hospital", Use.HOSPITAL, x0, z0, x1, z1, 2);
            shell(x0, z0, x1, z1, 2, WHITE_ASHLAR, LIGHT_BLUE_GLASS, FLOOR_TILE, false);
            int mid = (x0 + x1) / 2;
            doorway(p, "Hospital doors", mid, z1, 1, 0, 2, false);
            // reception by the doors, the ward behind, the secure room in the corner
            partition(x0 + 1, z1 - 9, x1 - 1, z1 - 9, PLASTER);
            doorway(p, "Ward doors", mid, z1 - 9, 1, 0, 2, false);
            furnish(p, "COUNTER", "Reception desk", mid - 5, z1 - 5, mid - 2, z1 - 5, 1, 0);
            furnish(p, "CHAIR", "Waiting chair", mid + 4, z1 - 2, mid + 4, z1 - 2, 1, 3);
            furnish(p, "CHAIR", "Waiting chair", mid + 4, z1 - 3, mid + 4, z1 - 3, 1, 3);
            pt(p, "reception", mid - 3.5f, z1 - 6.5f);
            pt(p, "respawn", mid + 1f, z1 - 3.5f);
            pt(p, "door", mid + 1f, z1 + 1.5f);
            for (int i = 0; i < 4; i++) {
                int bxx = x0 + 9 + i * 5;
                furnish(p, "BED", "Hospital bed", bxx, z0 + 1, bxx + 1, z0 + 3, 1, 2);
                pt(p, "bed" + (i + 1), bxx + 1f, z0 + 4.6f);
            }
            furnish(p, "SHELVES", "Medical supply cabinet", x1 - 1, z0 + 6, x1 - 1, z0 + 9, 2, 3);
            pt(p, "supply", x1 - 1.8f, z0 + 7.5f);
            pt(p, "medic", mid + 0.5f, z0 + 8.5f);
            // the secure room (custody recovery): bars and a locked door
            fill(x0 + 7, FLOOR, z0 + 1, x0 + 7, FLOOR + 2, z0 + 7, IRON_BARS);
            fill(x0 + 1, FLOOR, z0 + 8, x0 + 6, FLOOR + 2, z0 + 8, CONCRETE);
            doorwayAt(p, "Secure room door", x0 + 7, z0 + 4, 0, 1, 1, true, FLOOR);
            furnish(p, "BED", "Secure bed", x0 + 1, z0 + 1, x0 + 2, z0 + 3, 1, 2);
            pt(p, "secure", x0 + 4f, z0 + 5f);
            // the crematory (dark.life.Remains): a walled room west of the ward, its door off the ward, the retort inside
            int cz0 = z0 + 9, cz1 = Math.min(z1 - 10, cz0 + 6);
            fill(x0 + 7, FLOOR, cz0, x0 + 7, FLOOR + 2, cz1, CONCRETE);
            fill(x0 + 1, FLOOR, cz1 + 1, x0 + 6, FLOOR + 2, cz1 + 1, CONCRETE);
            doorwayAt(p, "Crematory door", x0 + 7, cz0 + 2, 0, 1, 1, false, FLOOR);
            furnish(p, "CREMATOR", "Cremation retort", x0 + 1, cz0 + 3, x0 + 3, cz0 + 4, 3, 1);
            pt(p, "crematory", x0 + 5f, cz0 + 3.5f);
            // a little garden out front
            for (int x = l[0]; x < x0; x++) for (int z = l[1]; z <= l[3]; z++) ground(x, z, GRASS);
        }

        void gunsAndClothes(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            // the gunstore on the north-west corner
            int gx0 = l[0] + 1, gz0 = l[1] + 1, gx1 = gx0 + 15, gz1 = gz0 + 13;
            Place g = place("gunstore", "Gunstore", Use.GUNSTORE, gx0, gz0, gx1, gz1, 1);
            shell(gx0, gz0, gx1, gz1, 1, CONCRETE, GLASS, FLAGSTONE, false);
            doorway(g, "Gunstore door", gx0, gz0 + 6, 0, 1, 2, false);
            furnish(g, "COUNTER", "Gun counter", gx0 + 5, gz0 + 2, gx0 + 5, gz0 + 11, 1, 1);
            furnish(g, "WEAPON_RACK", "Gun rack", gx1 - 1, gz0 + 2, gx1 - 1, gz0 + 5, 2, 3);
            furnish(g, "DISPLAY_CABINET", "Display case", gx1 - 1, gz0 + 8, gx1 - 1, gz0 + 10, 2, 3);
            // three doors, three lockers. The first keeps its old number, the new two get late ones so saves don't shuffle
            for (int i = 0; i < 3; i++) g.furniture.add(new Furnish("DRESSER", "Gun locker " + (i + 1), gx0 + 1 + i, gz1 - 1, gx0 + 1 + i, gz1 - 1, 2, 0, FLOOR, g.id, i > 0));
            pt(g, "clerk", gx0 + 7.0f, gz0 + 6.5f);
            pt(g, "clerk2", gx0 + 7.0f, gz0 + 9.0f);
            pt(g, "counter", gx0 + 3.6f, gz0 + 6.5f);
            pt(g, "locker", gx0 + 2.5f, gz1 - 2.0f);
            pt(g, "door", gx0 - 1.5f, gz0 + 7f);
            // the Gunstore's range: the walled alley behind it, a backstop at the west end, a target in front of it, the
            // shooting line thirteen metres back (range training:'s early combat training opportunity)
            int rz0 = gz1 + 1, rz1 = gz1 + 3;
            Place r = place("range", "Gunstore Range", Use.PARK, gx0, rz0, gx1 + 2, rz1, 0);
            fill(gx0, FLOOR, rz0, gx0, FLOOR + 3, rz1, CONCRETE);
            for (int x = gx0 + 1; x <= gx1 + 2; x++) for (int z = rz0; z <= rz1; z++) ground(x, z, x == gx0 + 14 ? CROSSWALK : CONCRETE);
            furnish(r, "TARGET", "Range target", gx0 + 1, rz0 + 1, gx0 + 1, rz0 + 2, 2, 3);
            pt(r, "target", gx0 + 1.5f, rz0 + 2f);
            pt(r, "line", gx0 + 14.5f, rz0 + 1.5f);
            // the diner on the north-east corner
            int dx0 = gx1 + 3, dz0 = gz0, dx1 = l[2], dz1 = gz1;
            Place d = place("diner", "Corner Diner", Use.DINER, dx0, dz0, dx1, dz1, 1);
            shell(dx0, dz0, dx1, dz1, 1, TERRACOTTA, GLASS, CHECKER_TILE, true);
            doorway(d, "Diner door", (dx0 + dx1) / 2, dz0, 1, 0, 2, false);
            furnish(d, "COUNTER", "Diner counter", dx0 + 2, dz1 - 3, dx1 - 2, dz1 - 3, 1, 0);
            furnish(d, "STOOL", "Stool", dx0 + 3, dz1 - 4, dx0 + 3, dz1 - 4, 1, 0);
            furnish(d, "STOOL", "Stool", dx0 + 5, dz1 - 4, dx0 + 5, dz1 - 4, 1, 0);
            furnish(d, "DINING_TABLE", "Booth table", dx0 + 1, dz0 + 2, dx0 + 2, dz0 + 3, 1, 0);
            furnish(d, "DINING_TABLE", "Booth table", dx1 - 2, dz0 + 2, dx1 - 1, dz0 + 3, 1, 0);
            pt(d, "cook", (dx0 + dx1) / 2f + 0.5f, dz1 - 1.5f);
            pt(d, "counter", (dx0 + dx1) / 2f + 0.5f, dz1 - 4.6f);
            pt(d, "chat0", dx0 + 2.5f, dz0 + 4.5f);
            pt(d, "chat1", dx0 + 4.5f, dz0 + 4.5f);
            pt(d, "view", dx1 - 2.5f, dz0 + 4.5f);
            pt(d, "indoors", dx0 + 3.5f, dz0 + 4.5f);
            pt(d, "seat", dx0 + 3.5f, dz0 + 4.5f);
            pt(d, "door", (dx0 + dx1) / 2f + 1f, dz0 - 1.5f);
            // the clothing store and salon along the south of the block
            int cx0 = l[0] + 1, cz0 = gz1 + 4, cx1 = l[2], cz1 = l[3];
            Place c2 = place("clothing", "Clothing & Salon", Use.CLOTHING, cx0, cz0, cx1, cz1, 1);
            shell(cx0, cz0, cx1, cz1, 1, STUCCO, GLASS, PARQUET, true);
            doorway(c2, "Clothing store door", cx0, cz0 + 6, 0, 1, 2, false);
            furnish(c2, "COUNTER", "Shop counter", cx0 + 4, cz0 + 1, cx0 + 4, cz0 + 4, 1, 1);
            for (int i = 0; i < 3; i++) furnish(c2, "COAT_RACK", "Clothes rail", cx0 + 9 + i * 4, cz0 + 7, cx0 + 9 + i * 4, cz0 + 7, 2, 0);
            furnish(c2, "DISPLAY_CABINET", "Accessories case", cx0 + 9, cz1 - 1, cx0 + 11, cz1 - 1, 2, 0);
            // the fitting room booth, the salon chair with its mirror, the tattoo counter
            partition(cx1 - 5, cz0 + 1, cx1 - 5, cz0 + 4, PLASTER);
            partition(cx1 - 4, cz0 + 4, cx1 - 3, cz0 + 4, PLASTER);
            furnish(c2, "MIRROR", "Fitting room mirror", cx1 - 1, cz0 + 2, cx1 - 1, cz0 + 2, 2, 3);
            furnish(c2, "ARMCHAIR", "Salon chair", cx1 - 3, cz1 - 3, cx1 - 3, cz1 - 3, 1, 0);
            furnish(c2, "MIRROR", "Salon mirror", cx1 - 3, cz1 - 1, cx1 - 3, cz1 - 1, 2, 0);
            furnish(c2, "DESK", "Tattoo counter", cx1 - 9, cz1 - 1, cx1 - 7, cz1 - 1, 1, 0);
            pt(c2, "clerk", cx0 + 2.5f, cz0 + 2.5f);
            pt(c2, "floor", cx0 + 2.5f, cz0 + 4.2f);
            pt(c2, "floor2", cx0 + 2.5f, cz0 + 5.8f);
            pt(c2, "counter", cx0 + 5.6f, cz0 + 2.5f);
            pt(c2, "fitting", cx1 - 2.5f, cz0 + 2.5f);
            pt(c2, "salon", cx1 - 2.5f, cz1 - 4.6f);
            pt(c2, "stylist", cx1 - 4.6f, cz1 - 2.5f);
            pt(c2, "tattoo", cx1 - 7.5f, cz1 - 2.6f);
            pt(c2, "door", cx0 - 1.5f, cz0 + 7f);
        }

        /**
         * The State Prison: a walled compound in DevTown for tier 4-6 bookings. Intake (booking desk, the property
         * room, release processing) at the gate; a secure door into the block: four barred cells, the mess and the guard's
         * post, the labour workshop with its laundry cart by the loading door (the designed way out), a reserve muster.
         */
        void statePrison(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            for (int x = l[0]; x <= l[2]; x++) for (int z = l[1]; z <= l[3]; z++) ground(x, z, GRAVEL);
            int x0 = l[0] + 3, z0 = l[1] + 3, x1 = l[2] - 2, z1 = l[3] - 7;
            Place p = place("prison", "State Prison", Use.POLICE, x0, z0, x1, z1, 1);
            shell(x0, z0, x1, z1, 1, STONE_BRICKS, IRON_BARS, CONCRETE, false);
            int dz = z0 + 6;
            doorway(p, "Prison gate", x0, dz, 0, 1, 2, false);
            // intake: booking, the property room, release processing
            int intakeE = x0 + 9;
            partition(intakeE, z0 + 1, intakeE, z1 - 1, CONCRETE);
            doorway(p, "Secure door", intakeE, dz, 0, 1, 1, true);
            furnish(p, "COUNTER", "Intake desk", x0 + 4, z0 + 2, x0 + 4, z0 + 5, 1, 1);
            furnish(p, "DISPLAY_CABINET", "Property room", x0 + 1, z1 - 3, x0 + 1, z1 - 1, 2, 1);
            furnish(p, "DESK", "Release desk", x0 + 6, z1 - 2, x0 + 7, z1 - 2, 1, 0);
            pt(p, "booking", x0 + 2.5f, z0 + 3.5f);
            pt(p, "storage", x0 + 2.6f, z1 - 2.0f);
            pt(p, "intakeGuard", x0 + 5.5f, z0 + 3.5f);
            pt(p, "door", x0 - 1.5f, dz + 1f);
            pt(p, "release", x0 - 2.5f, dz - 2f);
            // the block: four cells along the north wall behind bars
            int barZ = z0 + 5;
            fill(intakeE + 1, FLOOR, barZ, x1 - 1, FLOOR + 2, barZ, IRON_BARS);
            for (int i = 0; i < 4; i++) {
                int a = intakeE + 1 + i * 5, b = a + 3;
                if (i < 3) fill(b + 1, FLOOR, z0 + 1, b + 1, FLOOR + 2, barZ - 1, CONCRETE);
                doorwayAt(p, "Cell " + (i + 1) + " door", a + 1, barZ, 1, 0, 1, true, FLOOR);
                furnish(p, "SLAB", "Cell bunk", a, z0 + 1, a + 1, z0 + 1, 1, 0);
                pt(p, "cell" + (i + 1), a + 2.0f, z0 + 3.0f);
                set(a + 2, FLOOR + STOREY - 1, z0 + 2, LAMP);
            }
            // the mess and the guard's post; the workshop and the laundry cart by the loading door
            furnish(p, "TABLE", "Mess table", intakeE + 3, barZ + 4, intakeE + 6, barZ + 5, 1, 0);
            furnish(p, "BENCH", "Mess bench", intakeE + 3, barZ + 3, intakeE + 6, barZ + 3, 1, 2);
            furnish(p, "CHAIR", "Guard's chair", intakeE + 2, z1 - 2, intakeE + 2, z1 - 2, 1, 2);
            furnish(p, "TABLE", "Workshop bench", x1 - 7, z1 - 3, x1 - 4, z1 - 2, 1, 0);
            furnish(p, "SHELVES", "Sorting bins", x1 - 1, z1 - 5, x1 - 1, z1 - 2, 2, 3);
            furnish(p, "CRATE", "Laundry cart", x1 - 2, barZ + 2, x1 - 2, barZ + 2, 1, 0);
            doorway(p, "Loading door", x1 - 4, z1, 1, 0, 2, true);
            pt(p, "common", intakeE + 5.0f, barZ + 7.0f);
            pt(p, "mess", intakeE + 4.5f, barZ + 2.4f);
            pt(p, "guard", intakeE + 2.5f, z1 - 3.0f);
            pt(p, "labor", x1 - 5.5f, z1 - 4.0f);
            pt(p, "laundry", x1 - 2.5f, barZ + 3.5f);
            pt(p, "loading", x1 - 3.0f, z1 + 3.0f);
            pt(p, "muster", x0 - 2.0f, z1 + 4.0f);
            // the compound wall
            for (int x = l[0]; x <= l[2]; x++) { fill(x, FLOOR, l[1], x, FLOOR + 3, l[1], STONE_BRICKS); fill(x, FLOOR, l[3], x, FLOOR + 3, l[3], STONE_BRICKS); }
            for (int z = l[1]; z <= l[3]; z++) { if (Math.abs(z - dz) > 1) fill(l[0], FLOOR, z, l[0], FLOOR + 3, z, STONE_BRICKS); fill(l[2], FLOOR, z, l[2], FLOOR + 3, z, STONE_BRICKS); }
            for (int x = l[0]; x < x0; x++) for (int w = -1; w <= 1; w++) ground(x, dz + w, SIDEWALK);
        }

        /**
         * The Union Hall in DevTown: the Union's headquarters. A reception desk where the steward keeps the
         * members' claims, a meeting room of tables and chairs with the notice board, and the President's office behind
         * its own door at the back.
         */
        void unionHall(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            int x0 = l[0] + 2, z0 = l[1] + 2, x1 = x0 + 17, z1 = z0 + 15;
            Place p = place("union", "Union Hall", Use.CLUBHOUSE, x0, z0, x1, z1, 2);
            shell(x0, z0, x1, z1, 2, BRICK, GLASS, PARQUET, false);
            int dz = z0 + 7;
            doorway(p, "Hall doors", x0, dz, 0, 1, 2, false);
            furnish(p, "COUNTER", "Reception desk", x0 + 4, z0 + 3, x0 + 4, z0 + 5, 1, 1);
            furnish(p, "NOTICE_BOARD", "Notice board", x0 + 1, z1 - 2, x0 + 2, z1 - 2, 2, 0);
            // the meeting room: two tables with chairs either side
            for (int i = 0; i < 2; i++) {
                int tz = z0 + 9 + i * 3;
                furnish(p, "TABLE", "Meeting table", x0 + 6, tz, x0 + 8, tz, 1, 0);
                furnish(p, "CHAIR", "Chair", x0 + 6, tz - 1, x0 + 6, tz - 1, 1, 0);
                furnish(p, "CHAIR", "Chair", x0 + 8, tz + 1, x0 + 8, tz + 1, 1, 2);
            }
            // the President's office, behind a partition with its own door
            partition(x0 + 12, z0 + 1, x0 + 12, z1 - 1, PLASTER);
            doorway(p, "President's office door", x0 + 12, dz, 0, 1, 1, true);
            furnish(p, "DESK", "Office desk", x1 - 3, dz - 1, x1 - 3, dz + 1, 1, 3);
            furnish(p, "ARMCHAIR", "Office chair", x1 - 2, dz, x1 - 2, dz, 1, 3);
            furnish(p, "BOOKCASE", "Files", x1 - 1, z0 + 2, x1 - 1, z0 + 3, 2, 3);
            pt(p, "counter", x0 + 2.5f, z0 + 4.5f);
            pt(p, "steward", x0 + 5.5f, z0 + 4.5f);
            pt(p, "meeting", x0 + 9.5f, z0 + 10.5f);
            pt(p, "office", x0 + 14.5f, dz + 0.5f);
            pt(p, "president", x1 - 1.5f, dz + 2.5f);
            pt(p, "door", x0 - 1.5f, dz + 1f);
            for (int x = l[0]; x < x0; x++) for (int z = l[1]; z <= l[3]; z++) ground(x, z, CONCRETE);
        }

        void restaurant(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            int x0 = l[0] + 1, z0 = l[1] + 1, x1 = l[2], z1 = z0 + 21;
            Place p = place("restaurant", "Restaurant", Use.RESTAURANT, x0, z0, x1, z1, 2); p.bulb = new float[]{2.9f, 2.4f, 1.85f};   // warm white. The old ones drowned the lot in mustard
            shell(x0, z0, x1, z1, 2, STONE_BRICKS, GLASS, PARQUET, false);
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = FLOOR; y < FLOOR + 2 * STOREY; y++) if (get(x, y, z) == LAMP) set(x, y, z, ((x - x0) / 5 + (z - z0) / 5) % 2 == 0 ? SOFT_LAMP : get(x + 1, y, z));   // every other one. Eight bulbs on one plate of pasta
            int dz = z0 + 10;
            doorway(p, "Restaurant doors", x1, dz, 0, 1, 2, false);
            for (int i = 0; i < 3; i++) for (int j = 0; j < 2; j++) if (i < 2 || j > 0) /* Hoodie, there was one a metre off the bar. Two people drinking and nobody could get past */ furnish(p, "DINING_TABLE", "Dining table", x1 - 14 + i * 4, z0 + 3 + j * 11, x1 - 13 + i * 4, z0 + 4 + j * 11, 1, 0);
            furnish(p, "COUNTER", "Bar", x1 - 3, z0 + 2, x1 - 3, z0 + 6, 1, 3);
            furnish(p, "WINE_RACK", "Wine rack", x1 - 1, z0 + 2, x1 - 1, z0 + 4, 2, 3);
            pt(p, "host", x1 - 2.0f, dz + 3.5f);
            pt(p, "counter", x1 - 1.5f, z0 + 5.8f);
            pt(p, "customer", x1 - 4.2f, z0 + 5.5f);
            pt(p, "door", x1 + 1.5f, dz + 1f);
            pt(p, "dining", x1 - 10f, dz + 1f);
            // the back office: the sponsor's desk and the safe
            partition(x0 + 9, z0 + 1, x0 + 9, z1 - 1, PLASTER);
            doorway(p, "Office door", x0 + 9, dz, 0, 1, 1, true);
            furnish(p, "DESK", "Office desk", x0 + 3, dz - 1, x0 + 5, dz - 1, 1, 0);
            furnish(p, "ARMCHAIR", "Office chair", x0 + 4, dz - 3, x0 + 4, dz - 3, 1, 2);
            furnish(p, "PAINTING", "Painting", x0 + 1, dz + 2, x0 + 1, dz + 2, 2, 1);
            pt(p, "boss", x0 + 4.5f, dz - 2.5f);
            pt(p, "office", x0 + 4.5f, dz + 1.5f);
            pt(p, "safe", x0 + 1.6f, z0 + 2.5f);
            // the alley behind (the independent contact keeps here)
            Place alley = place("alley", "Back Alley", Use.PARK, x0, z1 + 1, x1, l[3], 0);
            for (int x = x0; x <= x1; x++) for (int z = z1 + 1; z <= l[3]; z++) ground(x, z, GRAVEL);
            set(x0 + 4, FLOOR, l[3] - 1, CRATE); set(x0 + 5, FLOOR, l[3] - 1, CRATE); set(x0 + 4, FLOOR + 1, l[3] - 1, CRATE);
            set(x1 - 3, FLOOR, z1 + 2, IRON_BLOCK); set(x1 - 4, FLOOR, z1 + 2, IRON_BLOCK);
            pt(alley, "contact", x0 + 8.5f, l[3] - 2.5f);
        }

        void warehouse(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            int x0 = l[0] + 1, z0 = l[1] + 2, x1 = l[2] - 2, z1 = l[3] - 4;
            Place p = place("warehouse", "Supply Warehouse", Use.SUPPLIER, x0, z0, x1, z1, 2);
            shell(x0, z0, x1, z1, 2, IRON_BLOCK, GLASS, CONCRETE, false);
            // one tall open floor: the slab between storeys taken out
            fill(x0 + 1, FLOOR + STOREY - 1, z0 + 1, x1 - 1, FLOOR + STOREY - 1, z1 - 1, AIR);
            int dz = z0 + 10;
            doorway(p, "Loading door", x0, dz, 0, 1, 3, false);
            for (int i = 0; i < 4; i++) furnish(p, "SHELVES", "Pallet racking", x0 + 6 + i * 5, z0 + 2, x0 + 6 + i * 5, z0 + 8, 2, 1);
            for (int i = 0; i < 3; i++) furnish(p, "CRATE", "Crates", x0 + 6 + i * 6, z1 - 4, x0 + 7 + i * 6, z1 - 3, 1, 0);
            furnish(p, "DESK", "Dispatch desk", x1 - 4, dz, x1 - 4, dz + 2, 1, 3);
            furnish(p,"WORKBENCH","Public works bench",x0+3,dz+5,x0+5,dz+5,1,0);
            furnish(p,"TOOL_RACK","Repair tools",x0+4,dz+6,x0+4,dz+6,2,0);
            furnish(p,"CRATE","Replacement parts",x0+6,dz+5,x0+6,dz+5,1,0);
            pt(p,"works",x0+4.5f,dz+4.5f);
            pt(p, "dispatcher", x1 - 2.5f, dz + 1.5f);
            pt(p, "desk", x1 - 5.6f, dz + 1.5f);
            pt(p, "door", x0 - 1.5f, dz + 1.5f);
            pt(p, "stock", x0 + 8.5f, z0 + 5.5f);
            for (int x = l[0]; x <= l[2]; x++) for (int z = l[1]; z <= l[3]; z++) if (get(x, FLOOR, z) == AIR && get(x, FLOOR - 1, z) == GRASS) ground(x, z, CONCRETE);
            // the yard behind: stacked pallets and a plank barricade, low wooden cover that gunfire and blasts break apart
            int yz = z1 + 2;
            for (int i = 0; i < 3; i++) { int px = x0 + 4 + i * 7; fill(px, FLOOR, yz, px + 1, FLOOR + (i == 1 ? 1 : 0), yz + 1, PLANKS); }
            fill(x1 - 3, FLOOR, yz + 1, x1, FLOOR, yz + 1, TARRED_PLANKS);
            pt(p, "yard", x0 + 8.5f, yz + 3.5f);
        }

        void clubhouse(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            // the court: asphalt, painted lines, a chain fence round it, a hoop at each end
            int cx0 = l[0] + 1, cz0 = l[1] + 1, cx1 = cx0 + 16, cz1 = l[3] - 1;
            Place court = place("court", "Basketball Court", Use.PARK, cx0, cz0, cx1, cz1, 0);
            for (int x = cx0; x <= cx1; x++) for (int z = cz0; z <= cz1; z++) {
                boolean line = x == cx0 + 1 || x == cx1 - 1 || z == cz0 + 1 || z == cz1 - 1 || z == (cz0 + cz1) / 2;
                ground(x, z, line ? CROSSWALK : ASPHALT);
                if (x == cx0 || x == cx1 || z == cz0 || z == cz1) { if (!(z == cz0 && Math.abs(x - (cx0 + cx1) / 2) <= 1)) fill(x, FLOOR, z, x, FLOOR + 1, z, IRON_BARS); }
            }
            for (int z : new int[]{cz0 + 2, cz1 - 2}) { int hx = (cx0 + cx1) / 2; fill(hx, FLOOR, z, hx, FLOOR + 2, z, FENCE); set(hx, FLOOR + 3, z, IRON_BLOCK); }
            pt(court, "gather", cx1-4.5f, (cz0+cz1)/2f);
            pt(court, "pause", cx1-4.5f, (cz0+cz1)/2f-4);
            pt(court, "hangout", (cx0 + cx1) / 2f, (cz0 + cz1) / 2f);
            // Keep the playing surface free. Gather along the east sideline.
            int mid = (cz0 + cz1) / 2;
            pt(court, "chat0", cx1 - 2.5f, mid - 1.5f);
            pt(court, "chat1", cx1 - 2.5f, mid + .5f);
            pt(court,"map",cx1-5.5f,mid+2.5f);
            pt(court,"selfie",cx1-2.5f,mid-4.5f);
            pt(court, "view", cx1 - 2.5f, mid + 3.5f);
            pt(court, "focus", cx0 + 8.5f, mid + .5f);
            // the hustlers' spot at the court's edge
            pt(court, "sideline", cx0 + 3.5f, cz0 + 4.5f);
            // the Family's social club (the Italian Mafia's headquarters): a bar, the card table, the boss's
            // corner office
            int x0 = cx1 + 3, z0 = l[1] + 1, x1 = l[2], z1 = z0 + 14;
            Place p = place("clubhouse", "Social Club", Use.CLUBHOUSE, x0, z0, x1, z1, 1);
            shell(x0, z0, x1, z1, 1, STONE_BRICKS, GLASS, PARQUET, false);
            doorway(p, "Club door", x0, z0 + 6, 0, 1, 2, false);
            // (facility table) a public room round the bar, a private meeting room, the office and a storeroom
            partition(x0 + 6, z0 + 1, x0 + 6, z0 + 4, PLASTER); partition(x0 + 1, z0 + 5, x0 + 6, z0 + 5, PLASTER);
            doorway(p, "Meeting room door", x0 + 4, z0 + 5, 1, 0, 1, true);
            partition(x1 - 6, z0 + 1, x1 - 6, z0 + 5, PLASTER); partition(x1 - 6, z0 + 5, x1 - 1, z0 + 5, PLASTER);
            doorway(p, "Office door", x1 - 4, z0 + 5, 1, 0, 1, true);
            partition(x1 - 4, z1 - 4, x1 - 4, z1 - 1, PLASTER); partition(x1 - 4, z1 - 4, x1 - 1, z1 - 4, PLASTER);
            doorway(p, "Storeroom door", x1 - 4, z1 - 2, 0, 1, 1, true);
            furnish(p, "TABLE", "Meeting table", x0 + 2, z0 + 2, x0 + 4, z0 + 2, 1, 0);
            furnish(p, "CHAIR", "Chair", x0 + 3, z0 + 3, x0 + 3, z0 + 3, 1, 2);
            furnish(p, "CHAIR", "Chair", x0 + 3, z0 + 1, x0 + 3, z0 + 1, 1, 0);
            furnish(p, "CRATE", "Crates", x1 - 2, z1 - 2, x1 - 1, z1 - 1, 1, 0);
            furnish(p, "SHELVES", "Storeroom shelves", x1 - 3, z1 - 1, x1 - 3, z1 - 1, 2, 0);
            furnish(p, "COUNTER", "Bar", x0 + 2, z1 - 3, x0 + 5, z1 - 3, 1, 0);
            furnish(p, "WINE_RACK", "Wine rack", x0 + 1, z1 - 1, x0 + 3, z1 - 1, 2, 0);
            furnish(p, "TABLE", "Bar table", x0 + 9, z1 - 2, x0 + 9, z1 - 2, 1, 0);
            furnish(p, "CHAIR", "Chair", x0 + 8, z1 - 2, x0 + 8, z1 - 2, 1, 1);
            furnish(p, "CHAIR", "Chair", x0 + 10, z1 - 2, x0 + 10, z1 - 2, 1, 3);
            furnish(p, "TABLE", "Card table", x0 + 5, z0 + 9, x0 + 6, z0 + 10, 1, 0);
            furnish(p, "CHAIR", "Chair", x0 + 4, z0 + 9, x0 + 4, z0 + 9, 1, 1);
            furnish(p, "CHAIR", "Chair", x0 + 7, z0 + 10, x0 + 7, z0 + 10, 1, 3);
            furnish(p, "SOFA", "Leather sofa", x1 - 1, z0 + 6, x1 - 1, z0 + 8, 1, 3);
            furnish(p, "DESK", "Office desk", x1 - 4, z0 + 2, x1 - 2, z0 + 2, 1, 0);
            furnish(p, "ARMCHAIR", "Office chair", x1 - 3, z0 + 1, x1 - 3, z0 + 1, 1, 2);
            furnish(p, "PAINTING", "Painting", x1 - 1, z0 + 3, x1 - 1, z0 + 3, 2, 3);
            pt(p, "boss", x1 - 2.5f, z0 + 3.5f);
            pt(p, "office", x1 - 1.5f, z0 + 4.0f);
            pt(p, "bar", x0 + 3.5f, z1 - 4.5f); pt(p, "customer", x0 + 3.5f, z1 - 4.2f); pt(p, "counter", x0 + 4.5f, z1 - 1.5f);   // anybody can have a drink. Past the bar's a different conversation
            pt(p, "meeting", x0 + 5.0f, z0 + 3.0f);
            pt(p, "card", x0 + 5.5f, z0 + 8.4f);
            pt(p, "storage", x1 - 2.5f, z1 - 2.6f);
            pt(p, "door", x0 - 1.5f, z0 + 7f);
        }

        /**
         * The DevTown Police Department: a smaller station than the city's - the front desk and waiting area, the duty
         * room with its lockers, the chief's office. Its officers patrol DevTown; prisoners are transferred to the
         * cell block at the DevCity station.
         */
        void townPolice(int bx, int bz) {
            taken[bx][bz] = true;
            int[] l = lot(bx, bz);
            for (int x = l[0]; x <= l[2]; x++) for (int z = l[1]; z <= l[3]; z++) ground(x, z, GRASS);
            int x0 = l[0] + 4, z0 = l[1] + 6, x1 = l[2] - 4, z1 = z0 + 18;
            Place p = place("townpolice", "DevTown Police Department", Use.POLICE, x0, z0, x1, z1, 1);
            shell(x0, z0, x1, z1, 1, STUCCO, LIGHT_BLUE_GLASS, FLOOR_TILE, false);
            int dz = z0 + 8;
            doorway(p, "Station doors", x0, dz, 0, 1, 2, false);
            // the desk faces the doors; the duty room behind a partition; the chief's office in the corner
            int wall = x0 + 12;
            partition(wall, z0 + 1, wall, z1 - 1, PLASTER);
            doorway(p, "Duty room door", wall, z1 - 4, 0, 1, 1, false);
            furnish(p, "COUNTER", "Front desk", x0 + 6, dz - 3, x0 + 6, dz + 4, 1, 3);
            furnish(p, "CHAIR", "Waiting chair", x0 + 1, z0 + 1, x0 + 1, z0 + 1, 1, 1);
            furnish(p, "CHAIR", "Waiting chair", x0 + 2, z0 + 1, x0 + 2, z0 + 1, 1, 1);
            furnish(p, "PLANTER", "Potted plant", x0 + 1, z1 - 1, x0 + 1, z1 - 1, 1, 0);
            furnish(p, "WARDROBE", "Duty lockers", x1 - 1, z0 + 1, x1 - 1, z0 + 3, 2, 3);
            furnish(p, "TABLE", "Briefing table", wall + 4, dz, wall + 6, dz + 1, 1, 0);
            partition(wall + 1, z1 - 6, x1 - 1, z1 - 6, PLASTER);
            doorway(p, "Chief's office door", x1 - 3, z1 - 6, 1, 0, 1, true);
            furnish(p, "DESK", "Chief's desk", wall + 3, z1 - 3, wall + 5, z1 - 3, 1, 0);
            pt(p, "desk", x0 + 4.5f, dz + 1f);
            pt(p, "deskOfficer", x0 + 7.5f, dz + 1f);
            pt(p, "guard", wall + 3.5f, dz + 3.5f);
            pt(p, "duty", x1 - 1.6f, z0 + 2.5f);
            pt(p, "door", x0 - 1.5f, dz + 1f);
            // a flagpole on the lawn, a path to the street
            for (int x = l[0]; x < x0; x++) for (int w = 0; w < 2; w++) ground(x, dz + w, SIDEWALK);
            fill(x0 - 4, FLOOR, z0 + 2, x0 - 4, FLOOR + 5, z0 + 2, FENCE);
            tree(l[0] + 3, l[3] - 3, 0); tree(l[2] - 3, l[3] - 3, 0);
        }

        void park(int bx, int bz, String name) {
            taken[bx][bz] = true;
            int x0 = block0(bx), z0 = block0(bz), x1 = x0 + BLOCK - 1, z1 = z0 + BLOCK - 1;
            Place p = place("park_" + bx + "_" + bz, name, Use.PARK, x0, z0, x1, z1, 0);
            for (int x = x0 + WALK; x <= x1 - WALK; x++) for (int z = z0 + WALK; z <= z1 - WALK; z++) {
                int ix = x - x0, iz = z - z0;
                boolean path = Math.abs(ix - iz) <= 1 || Math.abs(ix - (BLOCK - 1 - iz)) <= 1 || Math.abs(ix - BLOCK / 2) <= 1;
                ground(x, z, path ? GRAVEL : GRASS);
            }
            for (int k = 0; k < 18; k++) {
                int x = x0 + WALK + 2 + rnd.nextInt(BLOCK - 2 * WALK - 4), z = z0 + WALK + 2 + rnd.nextInt(BLOCK - 2 * WALK - 4);
                if (get(x, FLOOR - 1, z) == GRASS) tree(x, z, rnd.nextInt(3) == 0 ? 2 : 0);
            }
            for (int k = 0; k < 4; k++) {
                int x = x0 + BLOCK / 2 + 2, z = z0 + 8 + k * 7;
                if (get(x, FLOOR, z) == AIR) furnish(p, "BENCH", "Park bench", x, z, x, z + 1, 1, 3);
            }
            pt(p, "gather", x0 + BLOCK / 2f, z0 + BLOCK / 2f);
            promenade(p,x0+BLOCK/2,z0+BLOCK/2,false);
        }

        void promenade(Place p, int x, int z, boolean square) {
            for (int i=0;i<3;i++) {
                int d=(i-1)*5;
                pt(p,"walk"+i,x+.5f+(square?d:0),z+.5f+(square?5:d));
            }
            pt(p,"map",x+(square?2.5f:.5f),z+(square?4.5f:2.5f));
            pt(p,"selfie",x+4.5f,z+(square?7.5f:-4.5f));
            pt(p,"pause",x+2.5f,z+(square?6.5f:-2.5f));
            pt(p,"chat0",x-2.5f,z+(square?5.5f:.5f));
            pt(p,"chat1",x-.5f,z+(square?5.5f:.5f));
            pt(p,"view",x+3.5f,z+(square?4.5f:3.5f));
            pt(p,"focus",x+.5f,z+.5f);
            int sx=x-5, sz=z+(square?5:0);
            fill(sx-2,FLOOR,sz-1,sx+1,FLOOR+2,sz+1,AIR);
            fill(sx-2,FLOOR+3,sz-1,sx+1,FLOOR+3,sz+1,CONCRETE);
            for(int dx:new int[]{-2,1}) fill(sx+dx,FLOOR,sz-1,sx+dx,FLOOR+2,sz-1,STONE_BRICKS);
            for(int i=0;i<3;i++) pt(p,"shelter"+i,sx-1.5f+i*1.5f,sz+.5f);
        }

        // ---------------------------------------------------------- the rest of the city
        static final int[] WALLS = {BRICK, CONCRETE, STUCCO, PLASTER, STONE_BRICKS, WHITE_ASHLAR, LIMESTONE_BRICKS, TERRACOTTA, BRICK, CONCRETE, SANDSTONE};
        static final int[] GLASSES = {GLASS, LIGHT_BLUE_GLASS, GLASS, WHITE_GLASS};

        void filler(int bx, int bz) {
            int[] l = lot(bx, bz);
            if (bx >= TOWN_BX) { houses(bx, bz, l); return; }   // DevTown: residential throughout
            double ring = Math.max(Math.abs(bx - 3), Math.abs(bz - 3.5));
            // two to four buildings, each facing the street on its side of the block, alleys between them
            int split = rnd.nextInt(3);
            List<int[]> parts = new ArrayList<>();
            int mx = (l[0] + l[2]) / 2, mz = (l[1] + l[3]) / 2;
            if (split == 0) { parts.add(new int[]{l[0], l[1], mx - 1, l[3], 0}); parts.add(new int[]{mx + 2, l[1], l[2], l[3], 1}); }
            else if (split == 1) { parts.add(new int[]{l[0], l[1], l[2], mz - 1, 2}); parts.add(new int[]{l[0], mz + 2, l[2], l[3], 3}); }
            else { parts.add(new int[]{l[0], l[1], mx - 1, mz - 1, 0}); parts.add(new int[]{mx + 2, l[1], l[2], mz - 1, 2}); parts.add(new int[]{l[0], mz + 2, mx - 1, l[3], 3}); parts.add(new int[]{mx + 2, mz + 2, l[2], l[3], 1}); }
            for (int[] q : parts) {
                // DevCity is urban to its edge: towers at the centre, never under three storeys
                int storeys = ring < 1 ? 5 + rnd.nextInt(3) : ring < 2 ? 4 + rnd.nextInt(3) : 3 + rnd.nextInt(2);
                building(q[0], q[1], q[2], q[3], q[4], storeys);
            }
            // the alley between: gravel, a dumpster or two
            for (int x = l[0]; x <= l[2]; x++) for (int z = l[1]; z <= l[3]; z++) if (get(x, FLOOR, z) == AIR && get(x, FLOOR - 1, z) == GRASS) ground(x, z, GRAVEL);
            if (rnd.nextBoolean()) { set(mx, FLOOR, mz, IRON_BLOCK); set(mx + 1, FLOOR, mz, IRON_BLOCK); }
        }

        /** One city building in a part of a lot, its front on the side named by face (0 west, 1 east, 2 north, 3 south). */
        void building(int x0, int z0, int x1, int z1, int face, int storeys) {
            int wall = WALLS[rnd.nextInt(WALLS.length)], glass = GLASSES[rnd.nextInt(GLASSES.length)];
            boolean shop = rnd.nextInt(3) == 0;
            shell(x0, z0, x1, z1, storeys, wall, glass, PARQUET, shop);
            int dx = face == 0 ? x0 : face == 1 ? x1 : (x0 + x1) / 2, dz = face == 2 ? z0 : face == 3 ? z1 : (z0 + z1) / 2;
            boolean alongZ = face <= 1;
            // the first few buildings near the centre are homes for the residents (a real door, a bed); the rest are sealed
            double fromCentre = Math.hypot((x0 + x1) / 2.0 - 250, (z0 + z1) / 2.0 - 250);
            if (homes < 22 && fromCentre < 160 && !shop) {
                homes++;
                Place h = place("home_" + homes, "Residence", Use.HOME, x0, z0, x1, z1, storeys);
                doorway(h, "Front door", dx, dz, alongZ ? 0 : 1, alongZ ? 1 : 0, 1, true);
                int bx = face == 1 ? x0 + 1 : x1 - 2, bz = face == 3 ? z0 + 1 : z1 - 3;
                furnish(h, "BED", "Bed", bx, bz, bx + 1, bz + 2, 1, face == 1 ? 3 : 1);
                furnish(h, "WARDROBE", "Wardrobe", face == 1 ? x0 + 1 : x1 - 1, face == 3 ? z1 - 1 : z0 + 1, face == 1 ? x0 + 1 : x1 - 1, face == 3 ? z1 - 1 : z0 + 1, 2, face == 1 ? 1 : 3);
                furnish(h, "TABLE", "Table", (x0 + x1) / 2, (z0 + z1) / 2, (x0 + x1) / 2, (z0 + z1) / 2, 1, 0);
                pt(h, "bed", bx + 0.5f + (face == 1 ? 1.9f : -0.9f), bz + 1.5f);
                boolean hx = face != 1, hz = face != 3;   // which corner the bed's in
                rooms(x0, z0, x1, z1, hx, hz, face);
                pt(h, "inside", (x0 + x1) / 2f + (hx ? -1.5f : 1.5f), (z0 + z1) / 2f + (hz ? -1.5f : 1.5f));
                pt(h, "door", dx + 0.5f + (face == 0 ? -1.5f : face == 1 ? 1.5f : 0), dz + 0.5f + (face == 2 ? -1.5f : face == 3 ? 1.5f : 0));
            } else {
                String id=(shop?"shop_":"office_")+x0+"_"+z0;
                Place work=place(id,shop?"Shop":"Office",shop?Use.SHOP:Use.OFFICE,x0,z0,x1,z1,storeys);
                work.extension=true;
                doorway(work,"Entrance",dx,dz,alongZ?0:1,alongZ?1:0,1,false);
                pt(work,"door",dx+.5f,dz+.5f);
                for(int k=0;k<4;k++) {
                    int x=x0+2+3*k;
                    pt(work,(shop?"stock":"desk")+k,x+.5f,z0+2.5f);
                }
            }
            // a rooftop air unit or a water tank
            int top = FLOOR + storeys * STOREY + 1;
            if (rnd.nextBoolean()) set((x0 + x1) / 2, top, (z0 + z1) / 2, IRON_BLOCK);
            else if (x1 - x0 > 6) { int tx = x0 + 2, tz = z0 + 2; fill(tx, top, tz, tx + 1, top + 1, tz + 1, TARRED_PLANKS); }
        }

        /** Bedroom walled off round the bed, and the long houses get one more wall, so the kitchen ain't the lobby of a bus station. Sizes only, so it goes wherever the house goes. */
        void rooms(int x0, int z0, int x1, int z1, boolean hx, boolean hz, int face) {
            int wx = off(x0, x1, hx, 7), wz = off(z0, z1, hz, 7);
            partition(wx, hz ? wz : z0 + 1, wx, hz ? z1 - 1 : wz, PLASTER);
            partition(hx ? wx : x0 + 1, wz, hx ? x1 - 1 : wx, wz, PLASTER);
            int gap = hz ? wz + 2 : wz - 3; fill(wx, FLOOR, gap, wx, FLOOR + 1, gap + 1, AIR);
            boolean alongX = x1 - x0 > z1 - z0; int len = Math.max(x1 - x0, z1 - z0); if (len < 24) return;
            // door in the short side: the front room's by the door. Door in the long side: it's the end the bed ain't at
            boolean deep = alongX == (face <= 1), high = deep ? face == 1 || face == 3 : !(alongX ? hx : hz);
            int at = alongX ? off(x0, x1, high, deep ? 13 : 11) : off(z0, z1, high, deep ? 13 : 11), mid = alongX ? (z0 + z1) / 2 : (x0 + x1) / 2;
            if (alongX) { partition(at, z0 + 1, at, z1 - 1, PLASTER); fill(at, FLOOR, mid - 1, at, FLOOR + 1, mid + 1, AIR); }
            else { partition(x0 + 1, at, x1 - 1, at, PLASTER); fill(mid - 1, FLOOR, at, mid + 1, FLOOR + 1, at, AIR); }
        }
        /** So far in from that end, nudged one if it'd run into a window. Nobody ends a wall on a window. */
        private int off(int a, int b, boolean high, int d) { if (((high ? b - a - d : d) & 1) == 0) d--; return high ? b - d : a + d; }

        /** The office nearest the square is the bank: same walls, same desks, a counter with somebody behind it. */
        void bank() {
            Place plaza = BY_ID.get("plaza"), best = null;
            for (Place p : PLACES)
                if (p.extension && p.use == Use.OFFICE && p.x1 - p.x0 >= 12 && p.z1 - p.z0 >= 12
                        && (best == null || Math.hypot(p.cx() - plaza.cx(), p.cz() - plaza.cz()) < Math.hypot(best.cx() - plaza.cx(), best.cz() - plaza.cz()))) best = p;
            if (best == null) return;
            best.name = "Island Trust";
            BY_ID.put("bank", best);   // its own id stays as it was, saves know it by that
            int d = best.doors.get(0).cells()[0][1] == best.z0 ? -1 : 1, x = best.x0 + 4, z = d > 0 ? best.z0 + 5 : best.z1 - 5;
            pt(best, "counter", x, z);
            pt(best, "teller", x + 3f, z + .5f - d * 1.3f);
            pt(best, "teller2", x + 1.2f, z + .5f - d * 1.3f);
            pt(best, "customer", x + 3f, z + .5f + d * 1.7f);
        }

        /** The shop nearest the square sells jewelry: a long case for a counter, somebody behind it. */
        void jeweler() {
            Place plaza = BY_ID.get("plaza"), best = null;
            for (Place p : PLACES)
                if (p.extension && p.use == Use.SHOP && p.x1 - p.x0 >= 10 && p.z1 - p.z0 >= 10
                        && (best == null || Math.hypot(p.cx() - plaza.cx(), p.cz() - plaza.cz()) < Math.hypot(best.cx() - plaza.cx(), best.cz() - plaza.cz()))) best = p;
            if (best == null) return;
            best.name = "Fool's Fortune";
            BY_ID.put("jeweler", best);
            int d = best.doors.get(0).cells()[0][1] == best.z0 ? -1 : 1, x = best.x0 + 4, z = d > 0 ? best.z0 + 5 : best.z1 - 5;
            pt(best, "counter", x, z);
            pt(best, "clerk", x + 2f, z + .5f - d * 1.3f);
            pt(best, "clerk2", x + .4f, z + .5f - d * 1.3f);
            pt(best, "customer", x + 2f, z + .5f + d * 1.5f);
        }

        /** DevTown's streets: detached houses with lawns, a hedge, a path to the door. */
        void houses(int bx, int bz, int[] l) {
            int n = 0;
            for (int hx = l[0]; hx + 12 <= l[2] + 1; hx += 17) for (int hz = l[1]; hz + 12 <= l[3] + 1; hz += 17) {
                for (int x = hx; x < hx + 15 && x <= l[2]; x++) for (int z = hz; z < hz + 15 && z <= l[3]; z++) ground(x, z, GRASS);
                int x0 = hx + 2, z0 = hz + 2, x1 = x0 + 9, z1 = z0 + 8;
                int wall = WALLS[rnd.nextInt(WALLS.length)];
                int levels=rnd.nextBoolean()?1:2;
                shell(x0,z0,x1,z1,levels,wall,GLASS,PARQUET,false);
                boolean west=hx-l[0]<l[2]-hx, north=hz-l[1]<l[3]-hz;
                boolean side=Math.min(hx-l[0],l[2]-hx)<Math.min(hz-l[1],l[3]-hz);
                int dx=side?(west?x0:x1):x0+4, dz=side?z0+4:(north?z0:z1);
                Place home=place("town_"+x0+"_"+z0,"Residence",Use.HOME,x0,z0,x1,z1,levels);
                home.extension=true;
                doorway(home,"Front door",dx,dz,side?0:1,side?1:0,1,true);
                pt(home,"door",dx+.5f,dz+.5f);
                pt(home,"inside",x0+4.5f,z0+4.5f);
                for(int k=0;k<4;k++) {
                    boolean left=(k&1)==0;
                    int x=x0+(left?1:7), z=z0+(k<2?1:5);
                    String suffix=k==0?"":String.valueOf(k+1);
                    furnish(home,"BED","Bed"+suffix,x,z,x+1,z+2,1,left?3:1);
                    pt(home,"bed"+suffix,x+(left?2.5f:-.5f),z+1.5f);
                }
                furnish(home,"WARDROBE","Wardrobe",x0+5,z0+1,x0+5,z0+1,2,2);
                if (rnd.nextInt(3) == 0) tree(hx + 13 < l[2] ? hx + 13 : hx, hz + 13 < l[3] ? hz + 13 : hz, 0);
                n++;
            }
            for (int x = l[0]; x <= l[2]; x++) for (int z = l[1]; z <= l[3]; z++) if (get(x, FLOOR - 1, z) == GRASS && get(x, FLOOR, z) == AIR && rnd.nextInt(90) == 0) set(x, FLOOR, z, BERRY_BUSH);
        }
    }
}
