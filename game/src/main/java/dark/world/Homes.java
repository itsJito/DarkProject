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
    private static final int DRESSER = 0, FRIDGE = 1, TV = 2, SEAT = 3, LAMP = 4, STOOL = 5;
    /** What was in the house already and got moved: as it was, as it is. Same number, so a save knows it. */
    private record Move(DevCity.Place place, Furniture was, Furniture now) {}
    private static final java.util.List<Move> MOVES = new java.util.ArrayList<>();
    /** One house, and only in a run with HOMES=1, till it's been looked at. */
    private static boolean wanted(DevCity.Place p) { return "1".equals(System.getenv("HOMES")) && p.id.equals("home_1"); }
    public static boolean ours(long id) { return id >= FIRST && id < FIRST + 50_000; }
    /** Do they live there? They've got a key to the front door, then. */
    public static boolean lives(String place, long who) { var d = CityFixtures.DOORS.get(place + "/Front door"); return d != null && d.keeps(who); }

    static void install(Rpg g) {
        long id = FIRST; MOVES.clear();
        for (DevCity.Place p : DevCity.PLACES) {
            if (p.use != DevCity.Use.HOME) continue;
            long at = id; id += EACH;
            if (wanted(p)) fill(g, p, at);
        }
    }
    private static void fill(Rpg g, DevCity.Place p, long at) {
        // four beds to a room and no floor left over: a dresser, if there's a gap for one, and nothing gets moved for it
        if (!CityFixtures.FURNITURE.containsKey(p.id + "/Table")) { piece(g, p, at + DRESSER, Kind.DRESSER, null, "Dresser", 1, "bed"); return; }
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
        now.name = was.name; now.state = was.state; now.interior = was.interior; swap(g, was, now); MOVES.add(new Move(p, was, now)); return now;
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
                if (d + k * .1 >= score || !spot(g, p, tx, tz, floor) || !spot(g, p, cx, cz, floor) || !spot(g, p, cx + ox, cz + oz, floor)) continue;
                score = d + k * .1; best = new int[]{x, z, f, tx, tz, cx, cz};
            }
        }
        if (best == null) { table.place(g, true); return false; }
        put(g, p, new Furniture(at + FRIDGE, InteriorModel.FRIDGE.kind, best[0], best[1], best[0], best[1], 2, best[2], 0, false, floor), InteriorModel.FRIDGE, "Fridge");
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
    /** For the list: everything stood in every house that hasn't got it yet, till takeBack. Nobody plays like this. */
    public static Map<DevCity.Place, java.util.List<Furniture>> tryOut(Rpg g) {
        var out = new java.util.LinkedHashMap<DevCity.Place, java.util.List<Furniture>>(); long id = FIRST; boolean was = g.plannedEdits; g.plannedEdits = true;
        for (DevCity.Place p : DevCity.PLACES) {
            if (p.use != DevCity.Use.HOME) continue;
            long at = id; id += EACH; if (wanted(p)) continue;
            int n = g.objects.furniture.size(); fill(g, p, at); out.put(p, new java.util.ArrayList<>(g.objects.furniture.subList(n, g.objects.furniture.size())));
        }
        g.plannedEdits = was; return out;
    }
    public static void takeBack(Rpg g, Map<DevCity.Place, java.util.List<Furniture>> tried) {
        boolean was = g.plannedEdits; g.plannedEdits = true;
        MOVES.removeIf(m -> { if (!tried.containsKey(m.place)) return false; swap(g, m.now, m.was); return true; });
        tried.forEach((p, l) -> { for (Furniture f : l) { f.place(g, false); f.removed = true; g.objects.furniture.remove(f); Placing.LOOKS.remove(f); CityFixtures.FURNITURE.remove(p.id + "/" + f.name); } });
        g.plannedEdits = was;
    }
    private static void piece(Rpg g, DevCity.Place p, long id, Kind kind, InteriorModel model, String name, int h, String near) {
        int[] at = SmartFixtures.wall(g, p, new SmartFixtures.Spec(p.id, kind, name, 1, h, 0, near), DevCity.FLOOR);
        if (at == null) { System.out.println("[Homes] no room for a " + name.toLowerCase() + " in " + p.id); return; }
        put(g, p, new Furniture(id, kind, at[0], at[1], at[2], at[3], h, at[4], 0, false, DevCity.FLOOR), model, name);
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

    /** An old save, and there's a fridge now where somebody stood, or where his gun was lying. Once, after the load: over to the middle of the room. */
    public static int clearOut(Rpg g) {
        int moved = 0;
        // whatever was left on the table goes with the table
        for (Move m : MOVES) for (var o : new java.util.ArrayList<>(g.objects.everything()))
            if (!o.removed && o instanceof GroundItem i && in(m.was, i.x, i.y - .3f, i.z, .1f) && i.y > m.was.floor + .5f) {
                if (i.rigid != 0) { g.game.commands().release(i.rigid); i.rigid = 0; }
                i.x += m.now.x - m.was.x; i.z += m.now.z - m.was.z; System.out.println("[Homes] " + i.name + " went with the " + m.now.name.toLowerCase());
            }
        for (Map.Entry<String, Furniture> e : CityFixtures.FURNITURE.entrySet()) {
            Furniture f = e.getValue(); if (!ours(f.id) && MOVES.stream().noneMatch(m -> m.now == f)) continue;
            var p = DevCity.placeOrNull(e.getKey().substring(0, e.getKey().indexOf('/'))); if (p == null || !p.has("inside")) continue;
            float[] to = p.point("inside");
            for (Actor a : g.actors()) {
                if (!a.alive || a instanceof Npc n && n.seatFurniture == f.id || a == g.player && g.city.smart.sitting.on() == f || !in(f, a.x, a.y, a.z, .15f)) continue;
                System.out.println("[Homes] " + a.name + " was in the " + f.name.toLowerCase()); g.teleport(a, to[0], to[1], to[2]); moved++;
            }
            for (var o : new java.util.ArrayList<>(g.objects.everything())) {
                if (o.removed || Ids.fixture(o.id) || !(o instanceof GroundItem || o instanceof Container) || !in(f, o.x, o.y, o.z, o instanceof Corpse ? .3f : .1f)) continue;
                System.out.println("[Homes] " + (o instanceof Corpse ? "a body" : o.name) + " was in the " + f.name.toLowerCase());
                float x = to[0] + (moved % 3 - 1) * .3f, z = to[2] + (moved / 3 % 3 - 1) * .3f; moved++;
                if (o instanceof GroundItem i) { if (i.rigid != 0) { g.game.commands().release(i.rigid); i.rigid = 0; } i.lodged = false; i.vx = i.vy = i.vz = i.wx = i.wy = i.wz = 0; }
                if (o instanceof Corpse c && g.actor(c.body) instanceof Npc dead) {
                    if (dead.ragdoll != 0) { g.game.commands().release(dead.ragdoll); dead.ragdoll = 0; }
                    dead.x = x; dead.y = to[1]; dead.z = z;
                }
                o.x = x; o.y = to[1] + (o instanceof Corpse ? .2f : .05f); o.z = z;
                if (o instanceof Corpse c && g.actor(c.body) instanceof Npc dead) g.ai.ensureCorpsePhysical(dead);
            }
        }
        if (moved > 0) System.out.println("[Homes] moved out from under the furniture: " + moved);
        return moved;
    }
    private static boolean in(Furniture f, float x, float y, float z, float by) { return x > f.x0 - by && x < f.x1 + 1 + by && z > f.z0 - by && z < f.z1 + 1 + by && y > f.floor - .5f && y < f.floor + f.h; }
}
