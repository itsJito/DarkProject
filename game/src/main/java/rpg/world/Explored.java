package rpg.world;

import java.util.BitSet;
import java.util.Map;
import rpg.Rpg;

/**
 * (0.5.2, gamefixes: the map has a fog of war, and only uncovers where the player has actually been; the minimap is not
 * touched) The land the player has seen, in cells of {@link #CELL} metres over the overworld: each step uncovers a round
 * of ground about them - wider from a hilltop, where one sees farther - and it stays uncovered. Kept in the save. The
 * world map draws the rest under fog, and keeps the towns' names and the places marked there hidden under it until
 * the player has been.
 */
public final class Explored {
    /** A cell's side (m). */
    public static final int CELL = 4;
    /** How far round the player the ground is uncovered (m), and how much farther from high ground (m per m above the sea, at most). */
    static final float SIGHT = rpg.Tuning.f("map.revealRadius", 44f), HILL = rpg.Tuning.f("map.revealPerHeight", 0.5f), HILL_MOST = rpg.Tuning.f("map.revealHillMost", 40f);
    private final Rpg g;
    public final int side;
    private final BitSet seen;
    /** Bumped whenever a cell is uncovered (the map's fog redrawn when it moves on). */
    public int version;
    private float lastX = Float.NaN, lastZ;
    private double nextAt;

    public Explored(Rpg g) {
        this.g = g;
        WorldMap map = WorldMap.active();
        side = (Math.max(map.sizeX, map.sizeZ) + CELL - 1) / CELL;
        seen = new BitSet(side * side);
    }

    public boolean seen(float x, float z) {
        int cx = (int) Math.floor(x / CELL), cz = (int) Math.floor(z / CELL);
        return cx >= 0 && cz >= 0 && cx < side && cz < side && seen.get(cz * side + cx);
    }
    public boolean cell(int cx, int cz) { return cx >= 0 && cz >= 0 && cx < side && cz < side && seen.get(cz * side + cx); }
    /** The share of the land uncovered (0..1). */
    public float share() { return seen.cardinality() / (float) (side * side); }

    /** Four times a second, or as soon as the player has gone a few metres: the ground round them uncovered. */
    public void update() {
        if (g.player == null || !g.player.alive) return;
        float x = g.player.x, z = g.player.z;
        if (g.time < nextAt && Float.isFinite(lastX) && Math.hypot(x - lastX, z - lastZ) < 2) return;
        nextAt = g.time + 0.25;
        lastX = x; lastZ = z;
        // underground (a basement, a tunnel) the land above is not seen
        if (g.player.y < rpg.world.Ground.at(x, z) - 3) return;
        WorldMap map = WorldMap.active();
        float r = SIGHT + Math.max(0, Math.min(HILL_MOST, (g.player.y - map.sea) * HILL));
        reveal(x, z, r);
    }

    /** Uncovers the cells within r of (x, z). */
    public void reveal(float x, float z, float r) {
        int c0 = (int) Math.floor((x - r) / CELL), c1 = (int) Math.floor((x + r) / CELL), r0 = (int) Math.floor((z - r) / CELL), r1 = (int) Math.floor((z + r) / CELL);
        boolean any = false;
        for (int cz = Math.max(0, r0); cz <= Math.min(side - 1, r1); cz++) for (int cx = Math.max(0, c0); cx <= Math.min(side - 1, c1); cx++) {
            float mx = cx * CELL + CELL / 2f - x, mz = cz * CELL + CELL / 2f - z;
            if (mx * mx + mz * mz > r * r) continue;
            int k = cz * side + cx;
            if (!seen.get(k)) { seen.set(k); any = true; }
        }
        if (any) version++;
    }

    public Map<String, Object> save() {
        return Map.of("side", side, "cells", java.util.Base64.getEncoder().encodeToString(seen.toByteArray()));
    }
    public void load(Map<String, Object> m) {
        seen.clear();
        version++;
        lastX = Float.NaN;
        if (m == null || !(m.get("cells") instanceof String s) || !(m.get("side") instanceof Number n) || n.intValue() != side) return;
        try { seen.or(BitSet.valueOf(java.util.Base64.getDecoder().decode(s))); } catch (IllegalArgumentException e) { seen.clear(); }
    }
}
