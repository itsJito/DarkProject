package rpg.combat;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import rpg.Rpg;

/**
 * Jon: blood lying on a floor, as a depth of it in every five centimetres. It piles up where it lands, creeps downhill, stops dead
 * at a wall, joins whatever's already there and goes over an edge a drop at a time. What it means (whose, how old, who slips) is
 * still Gore's evidence; this is only where the stuff actually is.
 */
public final class BloodFlow {
    public static final int N = 20;
    /** Thinner than this (mm) and there's nothing to see. Deeper than PINNED and the edge can't hold it. */
    public static final float FILM = .3f, PINNED = 2.3f;
    /** What one unit of a wound's output comes to, in mm over a cell: as wide as Gore says the pool is, at the depth blood stands. */
    private static final float FULL = .7238f * PINNED * N * N, TICK = .05f;
    private static final int MOST = 220;
    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};

    public static final class Tile {
        public final int x, y, z;
        public final float[] mm = new float[N * N];
        private final float[] change = new float[N * N];
        public double wetAt;
        private double fedAt;
        public int rev;
        private float still, spill;
        private boolean awake;
        private long source, culprit;
        Tile(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
    }
    private final Rpg g;
    private final Map<Long, Tile> tiles = new LinkedHashMap<>();
    private float owed, sweep;
    BloodFlow(Rpg g) { this.g = g; }

    public Iterable<Tile> tiles() { return tiles.values(); }
    public boolean has(Tile t) { return tiles.get(key(t.x, t.y, t.z)) == t; }
    public int awake() { int n = 0; for (Tile t : tiles.values()) if (t.awake) n++; return n; }
    /** All of it, in the same units it was poured in. */
    public double volume() { double v = 0; for (Tile t : tiles.values()) for (float h : t.mm) v += h; return v / FULL; }
    void clear() { tiles.clear(); }

    private static long key(int x, int y, int z) { return (x & 0x3FFFFFL) << 32 | (z & 0x3FFFFFL) << 10 | y & 1023; }
    private boolean open(int x, int y, int z) { return x >= 0 && z >= 0 && x < g.vox.sizeX() && z < g.vox.sizeZ() && !g.vox.solid(x, y, z); }
    private boolean floor(int x, int y, int z) { return y > 0 && g.vox.solid(x, y - 1, z); }
    private Tile tile(int x, int y, int z) {
        Tile t = tiles.get(key(x, y, z));
        if (t != null || !open(x, y, z) || !floor(x, y, z)) return t;
        if (tiles.size() >= MOST) for (Iterator<Tile> it = tiles.values().iterator(); it.hasNext(); ) if (!it.next().awake) { it.remove(); break; }
        if (tiles.size() >= MOST) return null;
        tiles.put(key(x, y, z), t = new Tile(x, y, z));
        return t;
    }
    /** No floor's flat. A millimetre here and there is what gives a pool its shape. */
    private static float bed(int cx, int cz) { return .55f * (float) (Math.sin(cx * .23 + cz * .11) + Math.sin(cz * .29 - cx * .07 + 1.3)) + .25f * (float) Math.sin(cx * .61 + cz * .53); }
    private static float grip(int cx, int cz) { int h = cx * 73856093 ^ cz * 19349663; h ^= h >>> 13; h *= 0x5bd1e995; return .75f + ((h >>> 8) & 255) / 510f; }

    /** Some more of it, here. A lot at once lands as a splash nine millimetres deep and finds its own way from there. */
    void pour(float x, float y, float z, float size, long source, long culprit) {
        if (!(size > 0) || !Float.isFinite(x + y + z + size)) return;
        float total = size * FULL;
        int r = Math.max(0, (int) Math.ceil(Math.sqrt(total / 9 / Math.PI)) - 1), cx = (int) Math.floor(x * N), cz = (int) Math.floor(z * N), fy = Math.round(y);
        var at = new ArrayList<Tile>(); int[] cell = new int[(2 * r + 1) * (2 * r + 1)];
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (dx * dx + dz * dz > r * r) continue;
            Tile t = tile(Math.floorDiv(cx + dx, N), fy, Math.floorDiv(cz + dz, N));
            if (t != null) { cell[at.size()] = Math.floorMod(cz + dz, N) * N + Math.floorMod(cx + dx, N); at.add(t); }
        }
        for (int i = 0; i < at.size(); i++) {
            Tile t = at.get(i);
            t.mm[cell[i]] += total / at.size();
            t.wetAt = t.fedAt = g.time; t.source = source; t.culprit = culprit; t.still = 0; t.awake = true; t.rev++;
        }
    }

    /** The rain, a mop: that much of it left, round there. */
    void thin(float x, float y, float z, float r, float keep) {
        for (Tile t : tiles.values()) if (t.y == Math.round(y) && Math.abs(t.x + .5f - x) < r + .5f && Math.abs(t.z + .5f - z) < r + .5f) {
            for (int i = 0; i < t.mm.length; i++) t.mm[i] *= keep;
            t.rev++;
        }
    }

    void update(float dt) {
        if (tiles.isEmpty()) return;
        owed = Math.min(owed + dt, TICK * 3);
        while (owed >= TICK) { owed -= TICK; step(); }
        if ((sweep += dt) < 2) return;
        sweep = 0;
        // when the record of it's gone (cleaned up, dried to nothing) so is it
        tiles.values().removeIf(t -> {
            for (var e : g.gore.evidence) if (e.kind == Gore.Kind.BLOOD && Math.abs(e.y - t.y) < .6f && Math.hypot(e.x - t.x - .5f, e.z - t.z - .5f) < e.radius(g.time) + 1.6f) return false;
            return true;
        });
    }

    /** How many of the eight round a dry spot are wet: it pulls itself into the gaps and won't stick its neck out. */
    private int wetRound(Tile t, int i, int j) {
        int n = 0;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            int a = i + dx, b = j + dz, ox = Math.floorDiv(a, N), oz = Math.floorDiv(b, N);
            Tile o = ox == 0 && oz == 0 ? t : tiles.get(key(t.x + ox, t.y, t.z + oz));
            if (o != null && o.mm[Math.floorMod(b, N) * N + Math.floorMod(a, N)] >= FILM) n++;
        }
        return n;
    }

    private void step() {
        var busy = new ArrayList<Tile>();
        for (Tile t : tiles.values()) if (t.awake) busy.add(t);
        if (busy.isEmpty()) return;
        var touched = new LinkedHashSet<Tile>(busy);
        for (Tile t : busy) {
            float clot = .0015f + .0005f * (float) Math.max(0, g.time - t.fedAt - 5);         // nothing feeding it: it thickens, and stops
            Tile[] by = new Tile[4];
            for (int d = 0; d < 4; d++) by[d] = tiles.get(key(t.x + DX[d], t.y, t.z + DZ[d]));
            for (int at = 0; at < N * N; at++) {
                float h = t.mm[at];
                if (h < FILM) continue;
                int i = at % N, j = at / N, wx = t.x * N + i, wz = t.z * N + j;
                float top = h + bed(wx, wz), runs = Math.min(1, .03f + h * h / 30);        // thin layers hardly move at all
                for (int d = 0; d < 4; d++) {
                    int a = i + DX[d], b = j + DZ[d], cx = wx + DX[d], cz = wz + DZ[d];
                    boolean out = a < 0 || b < 0 || a >= N || b >= N;
                    Tile o = out ? by[d] : t;
                    int to = Math.floorMod(b, N) * N + Math.floorMod(a, N);
                    float there = o == null ? 0 : o.mm[to];
                    if (there < FILM && (h < PINNED * .7f || h < PINNED * grip(cx, cz) * (1.4f - .14f * wetRound(t, a, b)))) continue;
                    float drop = top - there - bed(cx, cz);
                    if (drop <= .02f) continue;
                    float f = Math.min(h * .2f, .2f * runs * drop);
                    if (f < clot) continue;
                    if (o == null) {
                        int nx = t.x + DX[d], nz = t.z + DZ[d];
                        if (!open(nx, t.y, nz)) continue;                                  // a wall
                        if (!floor(nx, t.y, nz)) {                                         // an edge: it goes over a drop at a time
                            t.change[at] -= f; t.spill += f;
                            if (t.spill > 6) {
                                g.gore.over((cx + .5f) / N, t.y - .02f, (cz + .5f) / N, t.spill / FULL, t.source, t.culprit);
                                t.spill = 0;
                            }
                            continue;
                        }
                        o = by[d] = tile(nx, t.y, nz);
                        if (o == null) continue;
                        o.source = t.source; o.culprit = t.culprit; o.fedAt = t.fedAt;
                    }
                    t.change[at] -= f; o.change[to] += f; touched.add(o);
                }
            }
        }
        for (Tile t : touched) {
            float most = 0;
            for (int i = 0; i < N * N; i++) {
                float c = t.change[i];
                if (c == 0) continue;
                most = Math.max(most, Math.abs(c)); t.mm[i] = Math.max(0, t.mm[i] + c); t.change[i] = 0;
            }
            if (most > 0) { t.rev++; t.awake = true; t.still = 0; t.wetAt = g.time; }
            else if ((t.still += TICK) > 1) t.awake = false;
        }
    }

    /** Depths at the corners of the cells, neighbours included, so there's no seam down the middle of a pool. */
    public float[] corners(Tile t) {
        int w = N + 2;
        float[] cell = new float[w * w], c = new float[(N + 1) * (N + 1)];
        for (int j = -1; j <= N; j++) for (int i = -1; i <= N; i++) {
            int ox = i < 0 ? -1 : i >= N ? 1 : 0, oz = j < 0 ? -1 : j >= N ? 1 : 0;
            Tile o = ox == 0 && oz == 0 ? t : tiles.get(key(t.x + ox, t.y, t.z + oz));
            cell[(j + 1) * w + i + 1] = o == null ? 0 : o.mm[Math.floorMod(j, N) * N + Math.floorMod(i, N)];
        }
        for (int j = 0; j <= N; j++) for (int i = 0; i <= N; i++) { int k = j * w + i; c[j * (N + 1) + i] = (cell[k] + cell[k + 1] + cell[k + w] + cell[k + w + 1]) / 4; }
        return c;
    }
}
