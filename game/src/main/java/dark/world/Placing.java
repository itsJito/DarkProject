package dark.world;

import java.util.*;
import rpg.Rpg;
import rpg.objects.Furniture;
import rpg.objects.Furniture.Kind;
import rpg.render.Props;
import rpg.render.SmartModels;
import rpg.world.Facing;

/** Turns every piece the right way round before it's built (Facing does the thinking), and finds any that slipped past. */
public final class Placing {
    private Placing() {}
    private static final Map<String, Integer> FRONTS = new HashMap<>();
    private static final Set<Kind> TABLES = EnumSet.of(Kind.TABLE, Kind.DINING_TABLE, Kind.DESK, Kind.COUNTER, Kind.MAP_TABLE);
    /** What a piece was turned to, for the pieces that belong to something. */
    static final Map<Furniture, float[]> LOOKS = new IdentityHashMap<>();
    /** How many typed facings were wrong this time. */
    public static int turned;

    private static int front(Kind kind, float w, float d, int h) {
        if (kind.failure != null || kind == Kind.RUG || kind == Kind.CHANDELIER) return Facing.NONE;   // the street has its own rules
        return FRONTS.computeIfAbsent(kind + ":" + w + ":" + d + ":" + h, k -> front(Props.furniture(kind, w, d, h, 7)));
    }
    private static int front(Props.Layer[] layers) {
        List<float[]> boxes = new ArrayList<>();
        for (var l : layers) boxes.addAll(l.boxes().list);
        return Facing.front(boxes);
    }
    public static int front(Furniture f) {
        float w = f.facing % 2 == 0 ? f.width() : f.depth(), d = f.facing % 2 == 0 ? f.depth() : f.width();
        if (f.interior != null) return FRONTS.computeIfAbsent("in:" + f.interior, k -> front(f.interior.build()));
        if (!SmartModels.kind(f).isEmpty()) return Facing.FRONT_NEG_Z;
        return front(f.kind, w, d, f.h);
    }
    private static Facing.Room room(Rpg g) { return (x, y, z) -> g.vox.solid(x, y, z) && g.objects.furnitureAt(x, y, z) == null; }

    /** The facing for a piece off the map's list. */
    static int facing(Rpg g, DevCity.Place p, DevCity.Furnish f, Kind kind) {
        boolean across = f.facing() % 2 != 0;
        float w = Math.abs(f.x1() - f.x0()) + 1, d = Math.abs(f.z1() - f.z0()) + 1;
        int now = Facing.solve(room(g), f.x0(), f.z0(), f.x1(), f.z1(), f.floor(), f.h(), front(kind, across ? d : w, across ? w : d, f.h()), f.facing(), look(p, f, kind));
        if (now != f.facing()) { turned++; System.out.println("[Facing] " + p.name + ": " + f.name() + " at " + f.x0() + "," + f.z0() + " turned " + f.facing() + " -> " + now); }
        return now;
    }
    /** The same for the interior modules. */
    static int facing(Rpg g, rpg.render.InteriorModel m, int x, int z, int floor, int asked) {
        return Facing.solve(room(g), x, z, x, z, floor, m.height, FRONTS.computeIfAbsent("in:" + m, k -> front(m.build())), asked, null);
    }
    /** For a piece somebody sets down themselves. */
    public static int facing(Rpg g, Kind kind, int x, int z, int floor, int h) {
        return Facing.solve(room(g), x, z, x, z, floor, h, SmartModels.kind(kind).isEmpty() ? front(kind, 1, 1, h) : Facing.FRONT_NEG_Z, 0, null);   // same rule as front(Furniture), or the check and the builder disagree
    }
    /** A chair looks at its table, a desk at its chair, a till at its clerk. */
    static float[] look(DevCity.Place p, DevCity.Furnish f, Kind kind) {
        float cx = (f.x0() + f.x1() + 1) / 2f, cz = (f.z0() + f.z1() + 1) / 2f;
        if (kind == Kind.COUNTER) {
            if (!p.has("clerk")) return null;
            float[] c = p.point("clerk");
            return Math.hypot(c[0] - cx, c[2] - cz) < 5 ? new float[]{c[0], c[2]} : null;
        }
        boolean chair = kind == Kind.CHAIR || kind == Kind.ARMCHAIR;
        if (!chair && kind != Kind.DESK) return null;
        float[] best = null; double near = 2.4;
        for (DevCity.Furnish o : p.furniture) {
            if (o == f || o.floor() != f.floor()) continue;
            Kind k;
            try { k = Kind.valueOf(o.kind()); } catch (IllegalArgumentException e) { continue; }
            if (chair ? !TABLES.contains(k) : k != Kind.CHAIR && k != Kind.ARMCHAIR) continue;
            float x = Math.clamp(cx, o.x0() + .5f, o.x1() + .5f), z = Math.clamp(cz, o.z0() + .5f, o.z1() + .5f);
            double d = Math.hypot(x - cx, z - cz);
            if (d < near) { near = d; best = new float[]{x, z}; }
        }
        return best;
    }

    /** Everything standing the wrong way round right now. Empty, or somebody broke it. */
    public static List<String> wrong(Rpg g) {
        List<String> out = new ArrayList<>();
        for (Furniture f : g.objects.furniture) {
            if (!f.exists()) continue;
            int now = Facing.solve(room(g), f.x0, f.z0, f.x1, f.z1, f.floor, f.h, front(f), f.facing, LOOKS.get(f));
            if (now != f.facing) out.add(f.name + " at " + f.x0 + "," + f.z0 + " faces " + f.facing + ", should be " + now);
        }
        return out;
    }
}
