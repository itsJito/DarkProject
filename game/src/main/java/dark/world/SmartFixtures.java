package dark.world;

import rpg.Ids;
import rpg.Rpg;
import rpg.objects.Furniture;
import rpg.world.Blocks;

/** Finds wall space for the machines, lamps and safes. A piece keeps its number whether or not its room had space, so saves don't shuffle. */
public final class SmartFixtures {
    private SmartFixtures() {}
    /** near: a point of the place to stay close to (null: its middle). */
    record Spec(String place, Furniture.Kind kind, String name, int w, int h, int state, String near) {}
    private static final Spec[] ALL = {
        new Spec("hospital", Furniture.Kind.VENDING, "Vending machine", 1, 2, 0, "reception"),
        new Spec("union", Furniture.Kind.VENDING, "Vending machine", 1, 2, 0, "gather"),
        new Spec("police", Furniture.Kind.VENDING, "Vending machine", 1, 2, 0, "desk"),
        new Spec("diner", Furniture.Kind.JUKEBOX, "Jukebox", 1, 2, 0, "customer"),
        new Spec("clubhouse", Furniture.Kind.JUKEBOX, "Jukebox", 1, 2, 0, "gather"),
        new Spec("clubhouse", Furniture.Kind.DUMBBELLS, "Dumbbells", 1, 1, 0, "gather"),
        new Spec("unit_a", Furniture.Kind.DUMBBELLS, "Dumbbells", 1, 1, 0, "spawn"),
        new Spec("unit_c", Furniture.Kind.DUMBBELLS, "Dumbbells", 1, 1, 0, "spawn"),
        new Spec("unit_a", Furniture.Kind.SAFE, "Safe", 1, 1, 0, "bed"),
        new Spec("unit_b", Furniture.Kind.SAFE, "Safe", 1, 1, 0, "bed"),
        new Spec("unit_c", Furniture.Kind.SAFE, "Safe", 1, 1, 0, "bed"),
        new Spec("unit_d", Furniture.Kind.SAFE, "Safe", 1, 1, 0, "bed"),
        new Spec("unit_e", Furniture.Kind.SAFE, "Safe", 1, 1, 0, "bed"),
        new Spec("unit_a", Furniture.Kind.FLOOR_LAMP, "Floor lamp", 1, 2, 1, "bed"),
        new Spec("unit_b", Furniture.Kind.FLOOR_LAMP, "Floor lamp", 1, 2, 1, "bed"),
        new Spec("unit_c", Furniture.Kind.FLOOR_LAMP, "Floor lamp", 1, 2, 1, "bed"),
        new Spec("unit_d", Furniture.Kind.FLOOR_LAMP, "Floor lamp", 1, 2, 1, "bed"),
        new Spec("unit_e", Furniture.Kind.FLOOR_LAMP, "Floor lamp", 1, 2, 1, "bed"),
        new Spec("clubhouse", Furniture.Kind.FLOOR_LAMP, "Floor lamp", 1, 2, 1, "gather"),
    };

    static void install(Rpg g) {
        long id = Ids.CITY_FIXTURES + 195_000;
        DevCity.Place shop = DevCity.placeOrNull("jeweler");
        if (shop != null) {
            float[] c = shop.point("counter"); int x = (int) c[0], z = (int) c[2];
            add(g, "jeweler", new Furniture(id + 900, Furniture.Kind.JEWEL_CASE, x, z, x + 3, z, 1, shop.point("customer")[2] > z ? 2 : 0, 0, false, DevCity.FLOOR), "Jewelry case");
        }
        for (int i = 0; i < ALL.length; i++) {
            Spec s = ALL[i];
            DevCity.Place p = DevCity.placeOrNull(s.place);
            if (p == null) continue;
            int floor = p.use == DevCity.Use.UNIT && !p.doors.isEmpty() ? p.doors.get(0).floor() : DevCity.FLOOR;
            int[] at = wall(g, p, s, floor);
            if (at == null) { System.out.println("[Smart] no room for a " + s.name.toLowerCase() + " in " + p.name); continue; }
            Furniture f = new Furniture(id + i, s.kind, at[0], at[1], at[2], at[3], s.h, at[4], 0, false, floor);
            f.state = s.state;
            add(g, s.place, f, s.name);
        }
    }
    /** David: same rules for them that ain't in this package. */
    public static int[] wall(Rpg g, DevCity.Place p, Furniture.Kind kind, String name, int h, String near, int floor) { return wall(g, p, new Spec(p.id, kind, name, 1, h, 0, near), floor); }
    public static void put(Rpg g, String place, Furniture f, String name) { add(g, place, f, name); }
    static void add(Rpg g, String place, Furniture f, String name) {
        f.name = name; g.objects.add(f); g.objects.furniture.add(f); f.place(g, true);
        CityFixtures.FURNITURE.put(place + "/" + name, f);
    }

    static final int[][] BACK = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}};
    /** Back to a real wall, a clear way to its front, nobody's doorway or standing spot blocked. {x0, z0, x1, z1, facing} */
    static int[] wall(Rpg g, DevCity.Place p, Spec s, int floor) {
        float[] near = s.near != null && p.has(s.near) ? p.point(s.near) : new float[]{p.cx(), floor, p.cz()};
        int[] best = null; double score = 1e9;
        for (int x = p.x0; x <= p.x1; x++) for (int z = p.z0; z <= p.z1; z++) for (int f = 0; f < 4; f++) {
            int sx = f % 2 == 0 ? 1 : 0, sz = 1 - sx, x1 = x + sx * (s.w - 1), z1 = z + sz * (s.w - 1);
            if (!fits(g, p, x, z, f, s.w, s.h, floor)) continue;
            double d = Math.hypot((x + x1 + 1) / 2.0 - near[0], (z + z1 + 1) / 2.0 - near[2]);
            if (d < score) { score = d; best = new int[]{x, z, x1, z1, f}; }
        }
        return best;
    }
    static boolean fits(Rpg g, DevCity.Place p, int x, int z, int f, int w, int h, int floor) {
        int sx = f % 2 == 0 ? 1 : 0, sz = 1 - sx; boolean fits = true;
            for (int i = 0; fits && i < w; i++) {
                int cx = x + sx * i, cz = z + sz * i, bx = BACK[f][0], bz = BACK[f][1];
                fits = p.inside(cx + .5, cz + .5) && clear(g, cx, cz, floor, h) && g.vox.solid(cx, floor - 1, cz);
                for (int y = 0; fits && y < h; y++) fits = g.vox.solid(cx + bx, floor + y, cz + bz) && !Blocks.glass(g.vox.block(cx + bx, floor + y, cz + bz)) && g.objects.furnitureAt(cx + bx, floor + y, cz + bz) == null;
                for (int k = 1; fits && k <= 2; k++) fits = clear(g, cx - bx * k, cz - bz * k, floor, 2);
                if (fits) for (var d : p.doors) for (int[] c : d.cells()) if (Math.hypot(c[0] - cx, c[1] - cz) < 2.2) fits = false;
                if (fits) for (var other : DevCity.PLACES) if (other != p && other.x1 >= p.x0 && other.x0 <= p.x1) for (var d : other.doors) for (int[] c : d.cells()) if (Math.hypot(c[0] - cx, c[1] - cz) < 1.8) fits = false;
                if (fits) for (float[] pt : p.points.values()) if (Math.abs(pt[1] - floor) < 1 && Math.hypot(pt[0] - cx - .5, pt[2] - cz - .5) < .95) fits = false;
            }
        return fits;
    }
    static boolean clear(Rpg g, int x, int z, int floor, int h) {
        for (int y = 0; y < h; y++) if (g.vox.solid(x, floor + y, z) || g.objects.furnitureAt(x, floor + y, z) != null) return false;
        return true;
    }
}
