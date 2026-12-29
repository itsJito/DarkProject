package rpg.objects;

import astratto.bridge.AstrattoNative;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.item.ItemDef;
import rpg.render.Props;
import rpg.world.Places;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A furnishing is built of parts - legs, a top,
 * a drawer front, a cushion, a candle, a canopy - and a blow lands on the part it meets, as it is modelled. Each part
 * takes what its material and its size allow (cloth and thin wood little, a stout post or iron or stone a great deal);
 * a part that gives is knocked off and flies as a piece of its own, and enough of the thing gone and the rest comes
 * apart. A wrecked piece of furniture is gone from where it stood (its cells too, so its bed or its table is no more),
 * and the world keeps it so: what is knocked off it, and whether it was wrecked, is saved.
 */
public final class Wreckage {
    /** The share of a piece's bulk that, gone, brings the rest down. */
    public static final float COLLAPSE = 0.42f;
    public static final float DEBRIS_LIFE = 120;
    public static final int MAX_DEBRIS = 220;

    /** What is left of a piece of furniture: the parts gone, each part's toughness left, and the version (for the mesh). */
    public static final class State {
        public final BitSet gone = new BitSet();
        public float[] hp;
        public int version;
        public boolean wrecked, reported;
        public StreetDamage street;
        public float pressure() { return street==null?0:Math.min(1,street.jet/6); }
        public boolean powerCut() { return wrecked || !gone.isEmpty() || street!=null && street.stress>=.45f; }
        /** The renderer's mesh ids for this state, and the version they were made at. */
        public int[] gpu;
        public int gpuVersion = -1;
    }

    /** A part knocked off: its body, its size and colour, and how its material takes the light. */
    public static final class Shard {
        public long body;
        public final float sx, sy, sz, r, gr, b, rough, metal;
        public final double born;
        Shard(long body, float sx, float sy, float sz, float r, float gr, float b, float rough, float metal, double born) {
            this.body = body; this.sx = sx; this.sy = sy; this.sz = sz; this.r = r; this.gr = gr; this.b = b; this.rough = rough; this.metal = metal; this.born = born;
        }
    }

    /** One part of a model, flattened from its layers: {cx, cy, cz, sx, sy, sz, r, g, b, layer}. */
    record Part(float cx, float cy, float cz, float sx, float sy, float sz, float r, float g, float b, int layer) {
        float volume() { return Math.max(1e-5f, sx * sy * sz); }
    }

    private final Rpg g;
    public final Map<Long, State> states = new HashMap<>();
    public final ArrayDeque<Shard> shards = new ArrayDeque<>();
    /** Mesh ids no longer drawn, for the renderer to let go. */
    public final List<Integer> freed = new ArrayList<>();
    private final Random rnd = new Random(0x3A7E);
    private static final Map<String, Props.Layer[]> MODELS = new HashMap<>();
    private static final Map<String, Part[]> PARTS = new HashMap<>();
    public int wrecked;

    public Wreckage(Rpg g) { this.g = g; g.vox.furnitureCells = this::occupied; }

    /** The cells the standing, breakable furniture occupies (its collision), kept as pieces come and go. */
    private final java.util.HashSet<Long> cells = new java.util.HashSet<>();
    private int cellsFor = -1, cellsWrecked = -1;
    /** Whether a cell is a breakable piece of furniture's own (a blow passes into it to meet the piece). */
    public boolean occupied(long key) {
        if (cellsFor != g.objects.furniture.size() || cellsWrecked != wrecked) {
            cells.clear();
            for (Furniture f : g.objects.furniture) {
                if (!f.exists() || !breakable(f.kind) || f.kind.block == rpg.world.Blocks.AIR) continue;
                State st = states.get(f.id);
                if (st != null && st.wrecked) continue;
                for (int x = f.x0; x <= f.x1; x++) for (int z = f.z0; z <= f.z1; z++) for (int y = 0; y < Math.max(1, f.h); y++) cells.add(rpg.world.Voxels.cellKey(x, f.floor + y, z));
            }
            cellsFor = g.objects.furniture.size(); cellsWrecked = wrecked;
        }
        return cells.contains(key);
    }

    /** Whether a kind of furnishing can be broken (the built-in, the graves and the shops' counters cannot). */
    public static boolean breakable(Furniture.Kind k) {
        return switch (k) { case HEADSTONE, SLAB, TARGET, COUNTER, RUG -> false; default -> true; };
    }

    /** The model a piece is drawn with (the renderer's own, so a blow meets what is seen). */
    public static synchronized Props.Layer[] model(Furniture f) {
        float w = f.facing % 2 == 0 ? f.width() : f.depth(), d = f.facing % 2 == 0 ? f.depth() : f.width();
        return MODELS.computeIfAbsent(modelKey(f), k -> {
            if (f.interior != null && f.interior != rpg.render.InteriorModel.FRIDGE) return f.interior.build(f.state);
            Props.Layer[] smart = rpg.render.SmartModels.of(f, w, d);
            if (smart != null) return smart;
            return switch (special(f)) {
                case "atm" -> Props.atm();
                case "register" -> Props.cashRegister(w);
                case "store counter" -> Props.storeCounter(w, d);
                case "store shelves" -> Props.retailShelves(w, d, f.h, seed(f));
                default -> Props.furniture(f.kind, w, d, f.h, seed(f));
            };
        });
    }

    private static String special(Furniture f) {
        String name = f.name == null ? "" : f.name.toLowerCase(java.util.Locale.ROOT);
        if (name.contains("register") || name.contains("till")) return "register";
        return switch (name) {
            case "atm", "store counter", "store shelves" -> name;
            default -> "";
        };
    }

    public static String modelKey(Furniture f) {
        float w = f.facing % 2 == 0 ? f.width() : f.depth();
        float d = f.facing % 2 == 0 ? f.depth() : f.width();
        return f.kind + ":" + f.interior + ":" + special(f) + ":" + w + "x" + d + "x" + f.h + ":" + seed(f) + (f.state == 0 ? "" : "s" + f.state) + rpg.render.SmartModels.kind(f);
    }
    /** The seed a piece's look is varied by (as the renderer chooses it). */
    public static int seed(Furniture f) {
        boolean own = switch (f.kind) {
            case BED, BOOKCASE, HEADSTONE, PAINTING, RUG, FOURPOSTER, ARMCHAIR, SOFA, PLANTER, SHELVES, WINE_RACK, CUPBOARD, WEAPON_RACK -> true;
            default -> false;
        };
        return (own ? (int) (f.id % 6) : 0) + (f.plain ? rpg.render.Furnishings.PLAIN : 0)
                + (f.laid ? rpg.render.Furnishings.LAID + (int)(f.id % 4) : 0);
    }
    static synchronized Part[] parts(Furniture f) {
        float w = f.facing % 2 == 0 ? f.width() : f.depth(), d = f.facing % 2 == 0 ? f.depth() : f.width();
        String key = modelKey(f);
        return PARTS.computeIfAbsent(key, k -> {
            List<Part> out = new ArrayList<>();
            Props.Layer[] ls = model(f);
            for (int li = 0; li < ls.length; li++) for (float[] b : ls[li].boxes().list) {
                float r = b.length > 7 ? b[6] : b[6], gg = b.length > 7 ? b[7] : b[6], bb = b.length > 7 ? b[8] : b[6];
                out.add(new Part(b[0], b[1], b[2], b[3], b[4], b[5], r, gg, bb, li));
            }
            return out.toArray(new Part[0]);
        });
    }

    /** Its state (made on the first blow). */
    public State of(Furniture f) {
        return states.computeIfAbsent(f.id, k -> {
            State s = new State();
            Part[] ps = parts(f);
            Props.Layer[] ls = model(f);
            s.hp = new float[ps.length];
            for (int i = 0; i < ps.length; i++) s.hp[i] = toughness(ps[i], ls[ps[i].layer()]);
            return s;
        });
    }

    /** How much blow a part takes: its bulk (its thinnest side most), by its material - cloth, wood, metal, stone. */
    static float toughness(Part p, Props.Layer l) {
        float thin = Math.min(p.sx(), Math.min(p.sy(), p.sz())), bulk = (float) Math.cbrt(p.volume());
        float k = l.metal() > 0.5f ? 3.5f : l.rough() >= 0.95f ? 0.4f : l.rough() <= 0.1f ? 0.3f : l.emissive() > 0 ? 0.2f : l.rough() >= 0.45f && l.rough() <= 0.55f ? 4f : 1f;
        return Math.max(0.25f, (thin * 12 + bulk * 6) * k);
    }

    // ------------------------------------------------------------------ the frame: world <-> the model's own space
    private static float[] toLocal(Furniture f, float x, float y, float z) {
        float yaw = f.yaw(), c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
        float dx = x - f.x, dz = z - f.z;
        // the inverse of rotateY(yaw): x' = c x - s z, z' = s x + c z
        return new float[]{c * dx - s * dz, y - f.floor, s * dx + c * dz};
    }
    private static float[] dirLocal(Furniture f, float x, float y, float z) {
        float yaw = f.yaw(), c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
        return new float[]{c * x - s * z, y, s * x + c * z};
    }
    static float[] toWorld(Furniture f, float x, float y, float z) {
        float yaw = f.yaw(), c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
        return new float[]{f.x + c * x + s * z, f.floor + y, f.z - s * x + c * z};
    }

    /** What a ray meets first among the standing furniture within limit: {furniture, distance, part} or null. */
    public Object[] ray(float ox, float oy, float oz, float dx, float dy, float dz, float limit) {
        Object[] best = null;
        float bestT = limit;
        // only the furniture about the line: every swing of every fighter tried
        // every piece in the world (thousands on the large map) every frame of the swing
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz), reach = len < 1e-6f ? 0 : limit / len;
        for (rpg.interact.WorldObject near : g.objects.near(ox + dx * reach * 0.5f, oz + dz * reach * 0.5f, limit * 0.5f + 3)) {
            if (!(near instanceof Furniture f) || !f.exists() || !breakable(f.kind)) continue;
            float half = Math.max(f.width(), f.depth()) * 0.75f + f.h;
            float cx = f.x - ox, cy = f.floor + f.h * 0.5f - oy, cz = f.z - oz;
            float along = cx * dx + cy * dy + cz * dz;
            if (along < -half || along > bestT + half || cx * cx + cy * cy + cz * cz - along * along > half * half) continue;
            State st = states.get(f.id);
            if (st != null && st.wrecked) continue;
            float[] o = toLocal(f, ox, oy, oz), d = dirLocal(f, dx, dy, dz);
            Part[] ps = parts(f);
            for (int i = 0; i < ps.length; i++) {
                if (st != null && st.gone.get(i)) continue;
                Part p = ps[i];
                float t = slab(o, d, p.cx() - p.sx() / 2 - 0.01f, p.cy() - p.sy() / 2 - 0.01f, p.cz() - p.sz() / 2 - 0.01f, p.cx() + p.sx() / 2 + 0.01f, p.cy() + p.sy() / 2 + 0.01f, p.cz() + p.sz() / 2 + 0.01f, bestT);
                if (t < bestT) { bestT = t; best = new Object[]{f, t, i}; }
            }
        }
        return best;
    }
    private static float slab(float[] o, float[] d, float x0, float y0, float z0, float x1, float y1, float z1, float limit) {
        float t0 = 0, t1 = limit;
        float[] lo = {x0, y0, z0}, hi = {x1, y1, z1};
        for (int k = 0; k < 3; k++) {
            if (Math.abs(d[k]) < 1e-7f) { if (o[k] < lo[k] || o[k] > hi[k]) return Float.MAX_VALUE; continue; }
            float a = (lo[k] - o[k]) / d[k], b = (hi[k] - o[k]) / d[k];
            t0 = Math.max(t0, Math.min(a, b)); t1 = Math.min(t1, Math.max(a, b));
            if (t0 > t1) return Float.MAX_VALUE;
        }
        return t0;
    }

    // ------------------------------------------------------------------ blows
    /**
     * A blow lands on a part at a world point: damage in hit points, the way it went, its kind (a point goes deep and
     * narrow, a club wide), and who. The parts it reaches take it by distance; the ones that give fly off.
     */
    public void strike(Furniture f, int part, float px, float py, float pz, float damage, float dx, float dy, float dz, ItemDef.DamageType type, Actor by) {
        if (!f.exists() || !breakable(f.kind) || damage <= 0) return;
        State st = of(f);
        if (st.wrecked) return;
        Part[] ps = parts(f);
        Props.Layer[] ls = model(f);
        float[] lp = toLocal(f, px, py, pz);
        if(f.kind.failure!=null && f.kind.failure!=Furniture.Kind.Failure.TIMBER) {
            streetHit(f,st,part,lp,damage,dx,dy,dz,type,by);
            return;
        }
        boolean point = type == ItemDef.DamageType.PIERCE, blunt = type == null || type == ItemDef.DamageType.BLUNT || type == ItemDef.DamageType.NONE;
        float radius = point ? 0.06f : blunt ? 0.16f + damage * 0.015f : 0.1f + damage * 0.01f;
        int lost = 0;
        for (int i = 0; i < ps.length; i++) {
            if (st.gone.get(i)) continue;
            Part p = ps[i];
            // the distance from the point struck to this part's box
            float ex = Math.max(0, Math.abs(lp[0] - p.cx()) - p.sx() / 2), ey = Math.max(0, Math.abs(lp[1] - p.cy()) - p.sy() / 2), ez = Math.max(0, Math.abs(lp[2] - p.cz()) - p.sz() / 2);
            float dist = (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
            if (i != part && dist > radius) continue;
            float k = i == part ? 1 : 1 - dist / (radius + 1e-4f);
            st.hp[i] -= damage * k * (i == part ? 1 : 0.6f);
            if (st.hp[i] <= 0) { knockOff(f, st, i, ps[i], ls[ps[i].layer()], dx, dy, dz, 1 + damage * 0.08f); lost++; }
        }
        if (g.sfx != null) {
            Props.Layer l = ls[ps[Math.max(0, Math.min(ps.length - 1, part))].layer()];
            String sound = l.metal() > 0.5f ? "block" : l.rough() >= 0.95f ? "soft.light" : l.rough() <= 0.1f ? "glass.light" : "wood";
            g.sfx.play(g.sfx.has(sound) ? sound : "wood", px, py, pz, Math.min(0.8f, 0.3f + damage * 0.05f));
        }
        if (g.fx != null && lost > 0) g.fx.chips(px, py, pz, Math.min(12, 2 + lost * 2));
        g.noise(by, px, py, pz, 5 + damage, 0.4f);
        if (lost > 0) {
            st.version++;
            if (gone(st, ps) >= COLLAPSE) wreck(f, st, ps, ls, dx, dy, dz, by);
            else { damaged(f, by); reshape(f, st); }
        }
    }

    /** What of a cell (m³) the parts still standing must fill for it to stay solid: a few legs or a rail do not. */
    static final float CELL_HELD = 0.015f;
    /**
     * What is left of a piece decides its cells: a cell
     * whose parts are all knocked off (or that holds no more than a leg or two) is open to walk and shoot through,
     * where it stayed solid as the whole piece until the last of it came down.
     */
    void reshape(Furniture f, State st) {
        if (f.kind.block == rpg.world.Blocks.AIR || !f.exists()) return;
        Part[] ps = parts(f);
        for (int x = f.x0; x <= f.x1; x++) for (int z = f.z0; z <= f.z1; z++) for (int y = 0; y < f.h; y++) {
            // the cell's box in the piece's own frame (a quarter turn keeps it square to the axes)
            float[] a = toLocal(f, x, f.floor + y, z), b = toLocal(f, x + 1, f.floor + y + 1, z + 1);
            float lx0 = Math.min(a[0], b[0]), lx1 = Math.max(a[0], b[0]), ly0 = Math.min(a[1], b[1]), ly1 = Math.max(a[1], b[1]), lz0 = Math.min(a[2], b[2]), lz1 = Math.max(a[2], b[2]);
            float held = 0;
            for (int i = 0; i < ps.length && held < CELL_HELD; i++) {
                if (st.gone.get(i)) continue;
                Part p = ps[i];
                float ox = Math.min(lx1, p.cx() + p.sx() / 2) - Math.max(lx0, p.cx() - p.sx() / 2);
                float oy = Math.min(ly1, p.cy() + p.sy() / 2) - Math.max(ly0, p.cy() - p.sy() / 2);
                float oz = Math.min(lz1, p.cz() + p.sz() / 2) - Math.max(lz0, p.cz() - p.sz() / 2);
                if (ox > 0 && oy > 0 && oz > 0) held += ox * oy * oz;
            }
            g.setBlock(x, f.floor + y, z, held >= CELL_HELD ? f.kind.block : rpg.world.Blocks.AIR);
        }
        cellsFor = -1;
    }
    /** Whether a cell of a piece still stands (for checks). */
    public boolean cellStands(Furniture f, int x, int y, int z) { return g.vox.block(x, f.floor + y, z) == f.kind.block; }

    /** The share of its bulk gone. */
    private static float gone(State st, Part[] ps) {
        float all = 0, out = 0;
        for (int i = 0; i < ps.length; i++) { all += ps[i].volume(); if (st.gone.get(i)) out += ps[i].volume(); }
        return all <= 0 ? 0 : out / all;
    }

    /** The largest piece a broken part leaves (m along any side): a board or a panel breaks into lengths, not whole. */
    public static final float MAX_PIECE = 0.45f;
    /** At most this many pieces from one part. */
    static final int MAX_SPLIT = 10;

    /**
     * A part gives: it flies off along the blow. A long board, an upright or a panel does not fly off whole - a shelf's
     * back panel was thrown out as one two-metre slab - but breaks into lengths no longer than MAX_PIECE, each a body of
     * its own, the pieces together the part's own bulk.
     */
    private void knockOff(Furniture f, State st, int i, Part p, Props.Layer l, float dx, float dy, float dz, float force) {
        st.gone.set(i);
        if (p.volume() < 2e-5f || g.game == null) return;
        int nx = Math.max(1, (int) Math.ceil(p.sx() / MAX_PIECE)), ny = Math.max(1, (int) Math.ceil(p.sy() / MAX_PIECE)), nz = Math.max(1, (int) Math.ceil(p.sz() / MAX_PIECE));
        float px = p.sx() / nx, py = p.sy() / ny, pz = p.sz() / nz;
        // a big panel would be dozens of lengths: a handful fly as bodies, the rest splinters into chips
        int cellsN = nx * ny * nz, keep = Math.min(cellsN, MAX_SPLIT), stride = Math.max(1, cellsN / keep), made = 0;
        int start = cellsN > keep ? rnd.nextInt(stride) : 0;
        for (int k = start; k < cellsN && made < keep; k += stride, made++) {
            int ix = k % nx, iy = (k / nx) % ny, iz = k / (nx * ny);
            float cx = p.cx() - p.sx() / 2 + px * (ix + 0.5f), cy = p.cy() - p.sy() / 2 + py * (iy + 0.5f), cz = p.cz() - p.sz() / 2 + pz * (iz + 0.5f);
            piece(f, cx, cy, cz, px, py, pz, p, l, dx, dy, dz, force);
        }
        if (cellsN > keep && g.fx != null) { float[] c = toWorld(f, p.cx(), p.cy(), p.cz()); g.fx.chips(c[0], c[1], c[2], Math.min(14, cellsN - keep)); }
    }
    private void piece(Furniture f, float lx, float ly, float lz, float sx, float sy, float sz, Part p, Props.Layer l, float dx, float dy, float dz, float force) {
        float[] c = toWorld(f, lx, ly, lz);
        float sp = (0.6f + rnd.nextFloat() * 1.4f) * Math.min(3, force);
        float yaw = f.yaw(), qw = (float) Math.cos(yaw / 2), qy = (float) Math.sin(yaw / 2);
        long body = g.game.reserve(AstrattoNative.KIND_RIGID);
        float mass = Math.max(0.05f, sx * sy * sz * (l.metal() > 0.5f ? 3000 : l.rough() <= 0.55f && l.rough() >= 0.45f ? 2400 : 600));
        g.game.commands().rigidCreate(body, AstrattoNative.SHAPE_BOX, AstrattoNative.RIGID_DEBRIS | AstrattoNative.RIGID_YIELD,
                Math.max(0.01f, sx / 2), Math.max(0.01f, sy / 2), Math.max(0.01f, sz / 2), mass, c[0], c[1], c[2], qw, 0, qy, 0,
                dx * sp + (rnd.nextFloat() - 0.5f), 0.6f + rnd.nextFloat() * 1.2f + Math.max(0, dy) * sp, dz * sp + (rnd.nextFloat() - 0.5f),
                (rnd.nextFloat() - 0.5f) * 8, (rnd.nextFloat() - 0.5f) * 8, (rnd.nextFloat() - 0.5f) * 8, 0.7f, 0.15f, l.rough()<=.1f || l.emissive()>0 ? Glass.MATERIAL_GLASS : Breakables.MATERIAL_WOOD, null);
        shards.addLast(new Shard(body, sx, sy, sz, p.r(), p.g(), p.b(), l.rough(), l.metal(), g.time));
        while (shards.size() > MAX_DEBRIS) release(shards.pollFirst());
    }

    /** It comes apart: every part that is left flies, its cells go, what it was is gone from the world. */
    private void wreck(Furniture f, State st, Part[] ps, Props.Layer[] ls, float dx, float dy, float dz, Actor by) {
        for (int i = 0; i < ps.length; i++) if (!st.gone.get(i)) knockOff(f, st, i, ps[i], ls[ps[i].layer()], dx * 0.5f, dy, dz * 0.5f, 0.8f);
        st.wrecked = true; st.version++;
        f.place(g, false);
        f.placed = false;
        wrecked++;
        if (g.city != null) g.city.storage.spill(f);
        if (g.sfx != null) { g.sfx.play("wood.heavy", f.x, f.floor + 0.5f, f.z, 0.9f, 0.95f, 26); g.sfx.play("wood", f.x, f.floor + 0.5f, f.z, 0.7f, 1.2f, 20); }
        if (g.fx != null) g.fx.chips(f.x, f.floor + 0.5f, f.z, 16);
        g.noise(by, f.x, f.floor + 0.5f, f.z, 16, 0.8f);
        var ev = g.state.commit("FurnitureWrecked", by == null ? 0 : by.id, f.id, f.jurisdiction(), 0, f.kind.title);
        if (by != null && theirs(f, by) && !Places.OUTSIDE.equals(f.jurisdiction())) g.law.crime(by, "VANDALISM", 0, 8, null, ev.id());
    }

    private final java.util.Set<Long> reported = new java.util.HashSet<>();
    /** Jim: somebody else's. What stands in a shop is the shop's, name on it or not: you could take a bat to every counter in town and it wasn't a crime. */
    private boolean theirs(Furniture f, Actor by) {
        if (f.owner != 0) return f.owner != by.id;
        var s = g.city == null ? null : g.city.storeAt(f.x, f.z);
        if (s == null || by.id == s.manager || g.city.staffOf(s).contains(by.id)) return false;   // everybody on the payroll, on shift or not
        // a round that went wide while he was fighting for his life isn't a grudge against the counter
        Actor foe = by instanceof rpg.ai.Npc n && n.fightTarget != 0 ? g.actor(n.fightTarget) : by.cs.lastAttacker != 0 && g.time - by.cs.lastHurt < 8 ? g.actor(by.cs.lastAttacker) : null;
        return foe == null || g.law == null || g.law.unlawful(by, foe);
    }
    private void damaged(Furniture f, Actor by) {
        if (by == null || !theirs(f, by) || Places.OUTSIDE.equals(f.jurisdiction()) || !reported.add(f.id)) return;
        var ev = g.state.commit("FurnitureDamaged", by.id, f.id, f.jurisdiction(), 0, f.kind.title);
        g.law.crime(by, "VANDALISM", 0, 3, null, ev.id());
    }

    /** Old pieces cleared away. */
    private void streetHit(Furniture f,State st,int index,float[] point,float damage,
                           float dx,float dy,float dz,ItemDef.DamageType type,Actor by) {
        if(st.street==null) st.street=new StreetDamage();
        StreetDamage s=st.street;
        Part[] parts=parts(f);
        boolean glazing=index>=0 && index<parts.length && (parts[index].layer()==1 || parts[index].layer()==2);
        if(glazing && (st.hp[index]-=damage)<=0) {
            knockOff(f,st,index,parts[index],model(f)[parts[index].layer()],dx,dy,dz,.6f);
            if(g.sfx!=null) g.sfx.play("glass.light",f.x,f.floor+point[1],f.z,.65f);
        }
        boolean failed=(!glazing || damage>35) && s.hit(f.kind,point,dirLocal(f,dx,dy,dz),
                glazing?damage*.25f:damage,type);
        st.version++;
        if(g.sfx!=null && !glazing) g.sfx.play("block",f.x,f.floor+point[1],f.z,.6f);
        g.noise(by,f.x,f.floor+point[1],f.z,5+damage,.4f);
        if(!failed) { damaged(f,by); return; }
        st.wrecked=true;
        wrecked++;
        f.place(g,false);
        if(f.kind==Furniture.Kind.HYDRANT) s.jet=35;
        g.state.commit("FurnitureWrecked",by==null?0:by.id,f.id,f.jurisdiction(),0,f.kind.title);
        if(g.game==null) return;
        // The assembly retains its welded parts and existing dents. Approximate
        // the collision hull by the main body, excluding the lamp overhang.
        float mass=StreetDamage.mass(f.kind);
        float w=.05f,h=.05f,d=.05f;
        for(Part p:parts) {
            w=Math.max(w,Math.abs(p.cx())+p.sx()/2);
            h=Math.max(h,p.cy()+p.sy()/2);
            d=Math.max(d,Math.abs(p.cz())+p.sz()/2);
        }
        if(f.kind.failure==Furniture.Kind.Failure.MAST) { w=.14f; d=.14f; }
        float speed=Math.min(5,damage*2/mass);
        float spin=Math.min(5,1+speed*Math.abs(point[1]-h*.5f)*6/(h*h));
        s.body=g.game.reserve(AstrattoNative.KIND_RIGID);
        s.centre=h*.5f;
        s.born=g.time;
        g.game.commands().rigidCreate(s.body,AstrattoNative.SHAPE_BOX,AstrattoNative.RIGID_DEBRIS,
                w,s.centre,d,mass,f.x,f.floor+s.centre+.02f,f.z,
                (float)Math.cos(f.yaw()/2),0,(float)Math.sin(f.yaw()/2),0,
                dx*speed,Math.max(0,dy)*speed,dz*speed,dz*spin,0,-dx*spin,
                f.kind==Furniture.Kind.DUMPSTER?.24f:.65f,.08f,AstrattoNative.MATERIAL_OTHER,null);
    }

    public void impact(float x,float y,float z,float dx,float dy,float dz,float impulse) {
        for(var object:g.objects.near(x,z,3)) {
            if(!(object instanceof Furniture f) || f.kind.failure==null || !f.exists()
                    || x<f.x0-.05f || x>f.x1+1.05f || z<f.z0-.05f || z>f.z1+1.05f
                    || y<f.floor || y>f.floor+f.h) continue;
            strike(f,-1,x,y,z,Math.min(300,impulse*.18f),dx,dy,dz,ItemDef.DamageType.BLUNT,null);
            break;
        }
    }

    private void push(Actor a,Furniture f,float dt,float pressure) {
        if(!a.alive || a.body==0 || a.y<f.floor-.25f || a.y>f.floor+4) return;
        float x=a.x-f.x,z=a.z-f.z;
        float spread=.82f+.09f*(a.y-f.floor);
        float k=1-(x*x+z*z)/(spread*spread);
        if(k<=0) return;
        // A broad central column entrains bodies. Outflow pushes them
        // sideways as they approach the edge or rise into the spray.
        float j=80*dt*pressure*(float)Math.sqrt(k)*(1-(a.y-f.floor)*.20f);
        g.game.commands().bodyImpulse(a.body,a.x,a.y,a.z,x*j*34,j*55,z*j*34);
    }

    private void updateStreet(float dt) {
        for(var e:states.entrySet()) {
            StreetDamage s=e.getValue().street;
            if(s==null) continue;
            if(s.body!=0 && g.time-s.born>DEBRIS_LIFE) { g.game.commands().release(s.body); s.body=0; }
            if(s.jet<=0 || !(g.objects.get(e.getKey()) instanceof Furniture f)) continue;
            s.jet=Math.max(0,s.jet-dt);
            float pressure=Math.min(1,s.jet/6);
            if(g.fx!=null && Math.hypot(g.player.x-f.x,g.player.z-f.z)<65)
                g.fx.hydrant(f.x,f.floor+.1f,f.z,pressure,dt);
            push(g.player,f,dt,pressure);
            for(var n:g.npcs) if(n.loaded) push(n,f,dt,pressure);
        }
    }

    private void dispose(State s) {
        if(s.street!=null && s.street.body!=0 && g.game!=null) g.game.commands().release(s.street.body);
        if(s.gpu!=null) for(int id:s.gpu) if(id!=0) freed.add(id);
    }
    public void update(float dt) {
        updateStreet(dt);
        while (!shards.isEmpty() && g.time - shards.peekFirst().born > DEBRIS_LIFE) release(shards.pollFirst());
        for (var it = shards.iterator(); it.hasNext(); ) { Shard s = it.next(); var r = g.lastRigids.body(s.body); if (r != null && r.y < -4) { release(s); it.remove(); } }
    }

    /** Jim: the loose piece nearest here, {x, y, z}. Null: floor's clean. */
    public float[] piece(double x, double z, double within) { Shard s = nearest(x, z, within); if (s == null) return null; var r = g.lastRigids.body(s.body); return new float[]{r.x, r.y, r.z}; }
    /** Somebody's picked it up. */
    public void pickUp(double x, double z, double within) { Shard s = nearest(x, z, within); if (s != null) { shards.remove(s); release(s); } }
    private Shard nearest(double x, double z, double within) {
        Shard best = null; double d = within;
        for (Shard s : shards) { var r = s.body == 0 ? null : g.lastRigids.body(s.body); if (r == null) continue; double q = Math.hypot(r.x - x, r.z - z); if (q < d) { d = q; best = s; } }
        return best;
    }
    private void release(Shard s) { if (s != null && s.body != 0 && g.game != null) { g.game.commands().release(s.body); s.body = 0; } }

    /** A piece's mesh is remade from what is left of it: its parts not knocked off, by layer. */
    public Props.Layer[] remaining(Furniture f) {
        State st = states.get(f.id);
        Props.Layer[] ls = model(f);
        if (st == null || st.gone.isEmpty()) return ls;
        Part[] ps = parts(f);
        Props.Layer[] out = new Props.Layer[ls.length];
        for (int li = 0; li < ls.length; li++) {
            rpg.render.Meshes.Boxes b = new rpg.render.Meshes.Boxes();
            out[li] = new Props.Layer(b, ls[li].rough(), ls[li].metal(), ls[li].emissive());
        }
        for (int i = 0; i < ps.length; i++) {
            if (st.gone.get(i)) continue;
            Part p = ps[i];
            int rgb = Math.round(p.r() * 255) << 16 | Math.round(p.g() * 255) << 8 | Math.round(p.b() * 255);
            out[p.layer()].boxes().rgb(p.cx(), p.cy(), p.cz(), p.sx(), p.sy(), p.sz(), rgb);
        }
        return out;
    }

    /**
     * every broken piece of
     * furniture whole again where it stood - a chandelier back on its chain, its candles lit - and the splinters gone.
     * Returns how many were mended.
     */
    public int restoreAll() {
        int n = 0;
        for (var e : states.entrySet()) {
            State s = e.getValue();
            if (s.street==null && s.gone.isEmpty() && !s.wrecked) continue;
            if (g.objects.get(e.getKey()) instanceof Furniture f) { f.placed = true; f.place(g, true); }
            n++;
        }
        states.values().forEach(this::dispose);
        states.clear();
        cellsFor = -1;
        while (!shards.isEmpty()) release(shards.pollFirst());
        wrecked = 0;
        return n;
    }

    /** One piece mended where it stood (a funded repair): whole again, its cells back. False if it was not damaged. */
    public boolean restore(Furniture f) {
        State s = states.remove(f.id);
        if (s == null || s.street==null && s.gone.isEmpty() && !s.wrecked) return false;
        f.placed = true; f.place(g, true);
        cellsFor = -1;
        dispose(s);
        if(s.wrecked) wrecked=Math.max(0,wrecked-1);
        f.drawKey = null;
        return true;
    }
    /** Whether a piece has lost any part (or been wrecked outright). */
    public boolean damaged(Furniture f) { State s = states.get(f.id); return s != null && (s.street!=null || s.wrecked || !s.gone.isEmpty()); }

    // ------------------------------------------------------------------ the world remembers
    public Map<String, Object> save() {
        Map<String, Object> m = new HashMap<>();
        for (var e : states.entrySet()) {
            State s = e.getValue();
            if (s.street==null && s.gone.isEmpty() && !s.wrecked) continue;
            Map<String, Object> o = new HashMap<>();
            o.put("gone", s.gone.stream().mapToObj(Integer::toString).reduce((a, b) -> a + "," + b).orElse(""));
            o.put("wrecked", s.wrecked);
            if(s.reported) o.put("reported",true);
            if(s.street!=null) {
                o.put("stress",s.street.stress);
                o.put("jet",s.street.jet);
                List<List<Float>> hits=new ArrayList<>();
                for(float[] hit:s.street.hits) {
                    List<Float> values=new ArrayList<>();
                    for(float v:hit) values.add(v);
                    hits.add(values);
                }
                o.put("dents",hits);
            }
            m.put(Long.toString(e.getKey()), o);
        }
        return m;
    }

    public void load(Map<String, Object> m) {
        states.values().forEach(this::dispose);
        states.clear();
        wrecked=0;
        cellsFor=-1;
        if (m == null) return;
        for (var e : m.entrySet()) {
            long id;
            try { id = Long.parseLong(e.getKey()); } catch (NumberFormatException x) { continue; }
            if (!(g.objects.get(id) instanceof Furniture f) || !(e.getValue() instanceof Map<?, ?> o)) continue;
            State s = of(f);
            Object gone = o.get("gone");
            if (gone instanceof String str && !str.isEmpty()) for (String k : str.split(",")) { try { int i = Integer.parseInt(k.trim()); s.gone.set(i); s.hp[Math.min(i, s.hp.length - 1)] = 0; } catch (NumberFormatException ignored) { } }
            s.wrecked = Boolean.TRUE.equals(o.get("wrecked"));
            s.reported = Boolean.TRUE.equals(o.get("reported"));
            if(f.kind.failure!=null && o.get("dents") instanceof List<?> dents) {
                s.street=new StreetDamage();
                if(o.get("stress") instanceof Number v) s.street.stress=v.floatValue();
                if(o.get("jet") instanceof Number v) s.street.jet=v.floatValue();
                for(Object row:dents) if(row instanceof List<?> a && a.size()==8) {
                    float[] hit=new float[8];
                    for(int i=0;i<8;i++) hit[i]=((Number)a.get(i)).floatValue();
                    s.street.hits.add(hit);
                }
            }
            if (s.wrecked) { wrecked++; f.place(g, false); f.placed = false; }
            else if (s.street==null && !s.gone.isEmpty()) reshape(f, s);
            s.version++;
        }
    }
}
