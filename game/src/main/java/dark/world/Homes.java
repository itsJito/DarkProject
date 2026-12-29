package dark.world;

import java.util.Map;
import rpg.Ids;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.objects.Corpse;
import rpg.objects.Furniture;
import rpg.objects.Furniture.Kind;
import rpg.objects.GroundItem;
import rpg.objects.Container;
import rpg.render.InteriorModel;

/**
 * Jim: what's in a house besides a bed. Somewhere to keep things, a fridge, a telly and a chair to watch it from.
 * Its own row of numbers, one block per house in the order they stand, so a house without room for something shifts nobody.
 */
public final class Homes {
    private Homes() {}
    public static final long FIRST = Ids.CITY_FIXTURES + 300_000; private static final int EACH = 10;
    private static final int DRESSER = 0, FRIDGE = 1, TV = 2, SEAT = 3, LAMP = 4, STOOL = 5, STOVE = 6;
    public static boolean ours(long id) { return id >= FIRST && id < FIRST + 50_000; }
    /** Do they live there? They've got a key to the front door, then. */
    public static boolean lives(String place, long who) { var d = CityFixtures.DOORS.get(place + "/Front door"); return d != null && d.keeps(who); }

    static void install(Rpg g) {
        long id = FIRST;
        for (DevCity.Place p : DevCity.PLACES) {
            if (p.use != DevCity.Use.HOME) continue;
            long at = id; id += EACH;
            fill(g, p, at);
        }
    }
    private static void fill(Rpg g, DevCity.Place p, long at) {
        // David: four beds to a room and no floor left over. A cooker first, then the fridge, then the dresser, and none of it goes in if it walls somebody up
        if (!CityFixtures.FURNITURE.containsKey(p.id + "/Table")) {
            squeeze(g, p, at + STOVE, InteriorModel.RANGE.kind, InteriorModel.RANGE, "Stove", 1, "inside");
            Furniture hob = CityFixtures.FURNITURE.get(p.id + "/Stove"); if (hob != null) beside(g, p, at + FRIDGE, hob);
            if (!CityFixtures.FURNITURE.containsKey(p.id + "/Fridge")) squeeze(g, p, at + FRIDGE, InteriorModel.FRIDGE.kind, InteriorModel.FRIDGE, "Fridge", 2, "inside");
            squeeze(g, p, at + DRESSER, Kind.DRESSER, null, "Dresser", 1, "bed"); return;
        }
        telly(g, p, at);
        // the bed stays where it is, there's people asleep in it. Everything else in the bedroom comes to the bed
        piece(g, p, at + DRESSER, Kind.DRESSER, null, "Dresser", 1, "bed");
        Furniture robe = CityFixtures.FURNITURE.get(p.id + "/Wardrobe");
        if (robe != null && p.has("bed")) {
            float[] bed = p.point("bed"); robe.place(g, false);
            int[] to = SmartFixtures.wall(g, p, new SmartFixtures.Spec(p.id, robe.kind, robe.name, 1, robe.h, 0, "bed"), robe.floor); robe.place(g, true);
            if (to != null && Math.hypot(to[0] + .5 - bed[0], to[1] + .5 - bed[2]) < Math.hypot(robe.x - bed[0], robe.z - bed[2]) - 1) move(g, p, robe, to[0], to[1], to[4]);
        }
        if (!kitchen(g, p, at)) piece(g, p, at + FRIDGE, InteriorModel.FRIDGE.kind, InteriorModel.FRIDGE, "Fridge", 2, p.has("inside") ? "inside" : null);
        lamp(g, p, at + LAMP);
    }
    private static Furniture move(Rpg g, DevCity.Place p, Furniture was, int x, int z, int facing) {
        was.place(g, false);
        var now = new Furniture(was.id, was.kind, x, z, x, z, was.h, facing, was.owner, false, was.floor);
        now.name = was.name; now.state = was.state; now.interior = was.interior; swap(g, was, now); return now;
    }
    private static void swap(Rpg g, Furniture out, Furniture in) {
        out.place(g, false); out.removed = true; in.removed = false;
        g.objects.unlist(java.util.List.of(out)); g.objects.get(0);   // one out and one in is the same count, and then the index never notices
        g.objects.add(in); g.objects.furniture.set(g.objects.furniture.indexOf(out), in); in.place(g, true);
        for (var e : CityFixtures.FURNITURE.entrySet()) if (e.getValue() == out) e.setValue(in);
    }
    /** The fridge in a corner a good way from the bed, the table by it against the wall, and a chair at the table. False: there's no table, or no room for one. */
    private static boolean kitchen(Rpg g, DevCity.Place p, long at) {
        Furniture table = CityFixtures.FURNITURE.get(p.id + "/Table"); if (table == null || !p.has("bed")) return false;
        int floor = DevCity.FLOOR; float[] bed = p.point("bed"); Furniture tv = CityFixtures.FURNITURE.get(p.id + "/Tv"); int[] best = null; double score = 1e9;
        table.place(g, false);
        for (int x = p.x0; x <= p.x1; x++) for (int z = p.z0; z <= p.z1; z++) for (int f = 0; f < 4; f++) {
            if (!SmartFixtures.fits(g, p, x, z, f, 1, 2, floor)) continue;
            int ox = -SmartFixtures.BACK[f][0], oz = -SmartFixtures.BACK[f][1], sx = Math.abs(oz), sz = Math.abs(ox);
            double corner = Math.min(x - p.x0, p.x1 - x) + Math.min(z - p.z0, p.z1 - z), d = corner * 2 - Math.min(9, Math.hypot(x + .5 - bed[0], z + .5 - bed[2])) - (tv == null ? 0 : Math.min(6, Math.hypot(x + .5 - tv.x, z + .5 - tv.z)));
            if (d >= score) continue;
            for (int side = -1; side <= 1; side += 2) for (int k = 2; k <= 3; k++) {
                int tx = x + sx * side * k, tz = z + sz * side * k, cx = tx + ox, cz = tz + oz;   // along the wall from it, the chair on the room's side
                int hx = x - sx * side, hz = z - sz * side; if (!SmartFixtures.fits(g, p, hx, hz, f, 1, 1, floor)) continue;   // David: cooker on the other side. A kitchen with no cooker is a cupboard, Jim
                if (d + k * .1 >= score || !spot(g, p, tx, tz, floor) || !spot(g, p, cx, cz, floor) || !spot(g, p, cx + ox, cz + oz, floor)) continue;
                score = d + k * .1; best = new int[]{x, z, f, tx, tz, cx, cz, hx, hz};
            }
        }
        if (best == null) { table.place(g, true); return false; }
        put(g, p, new Furniture(at + FRIDGE, InteriorModel.FRIDGE.kind, best[0], best[1], best[0], best[1], 2, best[2], 0, false, floor), InteriorModel.FRIDGE, "Fridge");
        put(g, p, new Furniture(at + STOVE, InteriorModel.RANGE.kind, best[7], best[8], best[7], best[8], 1, best[2], 0, false, floor), InteriorModel.RANGE, "Stove");
        Furniture now = move(g, p, table, best[3], best[4], table.facing);
        Furniture chair = new Furniture(at + STOOL, Kind.CHAIR, best[5], best[6], best[5], best[6], 1, (best[2] + 2) % 4, 0, false, floor);
        Placing.LOOKS.put(chair, new float[]{now.x, now.z}); put(g, p, chair, null, "Chair");
        return true;
    }
    /** Nothing on it, not in a doorway and not where somebody's meant to stand. */
    private static boolean spot(Rpg g, DevCity.Place p, int x, int z, int floor) {
        if (!p.inside(x + .5, z + .5) || !SmartFixtures.clear(g, x, z, floor, 2)) return false;
        for (var d : p.doors) for (int[] c : d.cells()) if (Math.hypot(c[0] - x, c[1] - z) < 2.2) return false;
        for (float[] pt : p.points.values()) if (Math.abs(pt[1] - floor) < 1 && Math.hypot(pt[0] - x - .5, pt[2] - z - .5) < .95) return false;
        return true;
    }
    /** At the side of the armchair, whichever side's further from the middle of the room. */
    private static void lamp(Rpg g, DevCity.Place p, long id) {
        Furniture chair = CityFixtures.FURNITURE.get(p.id + "/Armchair"); if (chair == null) return;
        int sx = chair.facing % 2 == 0 ? 1 : 0, sz = 1 - sx; int[] best = null; double far = -1;
        for (int k = -1; k <= 1; k += 2) { int x = chair.x0 + sx * k, z = chair.z0 + sz * k; double d = Math.hypot(x + .5 - p.cx(), z + .5 - p.cz()); if (d > far && spot(g, p, x, z, DevCity.FLOOR)) { far = d; best = new int[]{x, z}; } }
        if (best == null) { System.out.println("[Homes] no room for a lamp in " + p.id); return; }
        Furniture f = new Furniture(id, Kind.FLOOR_LAMP, best[0], best[1], best[0], best[1], 2, chair.facing, 0, false, DevCity.FLOOR); f.state = 1;
        put(g, p, f, null, "Floor lamp");
    }
    private static void piece(Rpg g, DevCity.Place p, long id, Kind kind, InteriorModel model, String name, int h, String near) {
        int[] at = SmartFixtures.wall(g, p, new SmartFixtures.Spec(p.id, kind, name, 1, h, 0, near), DevCity.FLOOR);
        if (at == null) { System.out.println("[Homes] no room for a " + name.toLowerCase() + " in " + p.id); return; }
        put(g, p, new Furniture(id, kind, at[0], at[1], at[2], at[3], h, at[4], 0, false, DevCity.FLOOR), model, name);
    }
    /** In, look at the floor, and back out if somebody can't get to their bed no more. */
    private static boolean keep(Rpg g, DevCity.Place p, Furniture f, InteriorModel model, String name, int cut) {
        put(g, p, f, model, name); if (cutOff(g, p) <= cut) return true;
        f.place(g, false); f.removed = true; g.objects.unlist(java.util.List.of(f)); g.objects.furniture.remove(f); CityFixtures.FURNITURE.remove(p.id + "/" + name); return false;
    }
    private static void squeeze(Rpg g, DevCity.Place p, long id, Kind kind, InteriorModel model, String name, int h, String near) {
        int cut = cutOff(g, p); int[] at = SmartFixtures.wall(g, p, new SmartFixtures.Spec(p.id, kind, name, 1, h, 0, near), DevCity.FLOOR);
        if (at == null || !keep(g, p, new Furniture(id, kind, at[0], at[1], at[2], at[3], h, at[4], 0, false, DevCity.FLOOR), model, name, cut)) System.out.println("[Homes] no room for a " + name.toLowerCase() + " in " + p.id);
    }
    private static void beside(Rpg g, DevCity.Place p, long id, Furniture hob) {
        int sx = hob.facing % 2 == 0 ? 1 : 0, sz = 1 - sx, cut = cutOff(g, p);
        for (int k = -1; k <= 1; k += 2) { int x = hob.x0 + sx * k, z = hob.z0 + sz * k; if (SmartFixtures.fits(g, p, x, z, hob.facing, 1, 2, DevCity.FLOOR) && keep(g, p, new Furniture(id, InteriorModel.FRIDGE.kind, x, z, x, z, 2, hob.facing, 0, false, DevCity.FLOOR), InteriorModel.FRIDGE, "Fridge", cut)) return; }
    }
    /** Free floor nobody can walk to from the middle of the room, and a lot more if one of the spots by the beds went with it. */
    private static int cutOff(Rpg g, DevCity.Place p) {
        float[] in = p.point("inside"); var seen = new java.util.HashSet<Long>(); var next = new java.util.ArrayDeque<int[]>(); next.add(new int[]{(int) Math.floor(in[0]), (int) Math.floor(in[2])});
        while (!next.isEmpty()) {
            int[] q = next.poll(); if (!p.inside(q[0] + .5, q[1] + .5) || !SmartFixtures.clear(g, q[0], q[1], DevCity.FLOOR, 2) || !seen.add((long) q[0] << 32 | q[1] & 0xFFFFFFFFL)) continue;
            for (int[] b : SmartFixtures.BACK) next.add(new int[]{q[0] + b[0], q[1] + b[1]});
        }
        int cut = 0; for (int x = p.x0 + 1; x < p.x1; x++) for (int z = p.z0 + 1; z < p.z1; z++) if (SmartFixtures.clear(g, x, z, DevCity.FLOOR, 2) && !seen.contains((long) x << 32 | z & 0xFFFFFFFFL)) cut++;
        for (var e : p.points.entrySet()) if (e.getKey().startsWith("bed") && !seen.contains((long) (int) Math.floor(e.getValue()[0]) << 32 | (int) Math.floor(e.getValue()[2]) & 0xFFFFFFFFL)) cut += 100;
        return cut;
    }
    private static void put(Rpg g, DevCity.Place p, Furniture f, InteriorModel model, String name) { f.interior = model; SmartFixtures.add(g, p.id, f, name); }

    /** The telly on a wall and the chair straight across from it, two to four metres off. No chair, no telly. */
    private static void telly(Rpg g, DevCity.Place p, long id) {
        int h = InteriorModel.TV.height, floor = DevCity.FLOOR; int[] best = null; double score = 1e9;
        for (int x = p.x0; x <= p.x1; x++) for (int z = p.z0; z <= p.z1; z++) for (int f = 0; f < 4; f++) {
            if (!SmartFixtures.fits(g, p, x, z, f, 1, h, floor)) continue;
            int ox = -SmartFixtures.BACK[f][0], oz = -SmartFixtures.BACK[f][1];
            for (int k = 2; k <= 4; k++) {
                int sx = x + ox * k, sz = z + oz * k; if (!seat(g, p, sx, sz, floor)) continue;
                boolean open = true; for (int i = 1; i < k; i++) open &= SmartFixtures.clear(g, x + ox * i, z + oz * i, floor, 2); if (!open) continue;
                double d = Math.abs(k - 3) * 3 + Math.hypot(x + .5 - p.cx(), z + .5 - p.cz()); if (d < score) { score = d; best = new int[]{x, z, f, sx, sz}; }
            }
        }
        if (best == null) { System.out.println("[Homes] nowhere to watch telly in " + p.id); return; }
        Furniture tv = new Furniture(id + TV, InteriorModel.TV.kind, best[0], best[1], best[0], best[1], h, best[2], 0, false, floor);
        put(g, p, tv, InteriorModel.TV, "Tv");
        Furniture chair = new Furniture(id + SEAT, InteriorModel.LOUNGE.kind, best[3], best[4], best[3], best[4], 1, (best[2] + 2) % 4, 0, false, floor);
        Placing.LOOKS.put(chair, new float[]{tv.x, tv.z});
        put(g, p, chair, InteriorModel.LOUNGE, "Armchair");
    }
    /** Room for the chair and to walk all the way round it, and not on anybody's spot. */
    private static boolean seat(Rpg g, DevCity.Place p, int x, int z, int floor) {
        for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) if (!p.inside(x + i + .5, z + k + .5) || !SmartFixtures.clear(g, x + i, z + k, floor, 2)) return false;
        for (var d : p.doors) for (int[] c : d.cells()) if (Math.hypot(c[0] - x, c[1] - z) < 2.5) return false;
        for (float[] pt : p.points.values()) if (Math.abs(pt[1] - floor) < 1 && Math.hypot(pt[0] - x - .5, pt[2] - z - .5) < 1.1) return false;
        return true;
    }
}
