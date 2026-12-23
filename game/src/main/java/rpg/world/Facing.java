package rpg.world;

import java.util.List;

/**
 * Nobody types a facing and gets believed any more. The model's own geometry says which side is its front, the room
 * says which way that side can go, and the typed number only breaks ties.
 * One file, no imports from the game: copy it into the next project and give it a Room.
 *
 * Quarter turns: 0 faces -z, 1 faces -x, 2 faces +z, 3 faces +x (rotateY by a quarter turn each, for a front on local -z).
 */
public final class Facing {
    private Facing() {}

    /** What's solid in the building itself: walls and windows, not furniture. */
    public interface Room { boolean solid(int x, int y, int z); }

    public static final int NONE = 0, FRONT_NEG_Z = -1, FRONT_POS_Z = 1;
    public static final int[][] DIR = {{0, -1}, {-1, 0}, {0, 1}, {1, 0}};
    /** Which way the front points at this many quarter turns. */
    public static int[] dir(int facing, int front) { return DIR[Math.floorMod(front == FRONT_POS_Z ? facing + 2 : facing, 4)]; }

    // ------------------------------------------------------------------ the model
    private static final int N = 48;

    /**
     * Which local side is the front. Drawers, screens and handles all go on the side people see and nobody dresses the
     * back, so photograph both sides flat and take the busier one. A backrest or a wall bracket leans the weight to the back.
     * boxes: {cx, cy, cz, sx, sy, sz, r, g, b} or {.., shade}. NONE if it's the same both ways round.
     */
    public static int front(List<float[]> boxes) {
        if (boxes.isEmpty()) return NONE;
        double lean = 0, mass = 0; float half = 0, top = 0;
        for (float[] b : boxes) {
            double y = b[1] + b[4] / 2, m = b[3] * b[4] * b[5] * y * y;
            lean += m * b[2]; mass += m;
            half = Math.max(half, Math.abs(b[0]) + b[3] / 2); top = Math.max(top, b[1] + b[4] / 2);
        }
        double score = Math.log((detail(boxes, -1, half, top) + .02) / (detail(boxes, 1, half, top) + .02)) + (mass > 0 ? lean / mass : 0);
        return score > .14 ? FRONT_NEG_Z : score < -.14 ? FRONT_POS_Z : NONE;
    }
    private static double detail(List<float[]> boxes, int side, float half, float top) {
        int[] rgb = new int[N * N]; float[] near = new float[N * N];
        java.util.Arrays.fill(rgb, -1); java.util.Arrays.fill(near, 1e9f);
        for (float[] b : boxes) {
            float d = -(side * b[2] + b[5] / 2);
            int c = b.length > 8 ? (int) (b[6] * 255) << 16 | (int) (b[7] * 255) << 8 | (int) (b[8] * 255) : (int) (b[6] * 255) * 0x10101;
            for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
                float u = ((i + .5f) / N * 2 - 1) * half, v = (j + .5f) / N * top;
                if (Math.abs(u - b[0]) > b[3] / 2 || Math.abs(v - b[1]) > b[4] / 2 || d >= near[j * N + i]) continue;
                near[j * N + i] = d; rgb[j * N + i] = c;
            }
        }
        int edges = 0, seen = 0;
        for (int j = 0; j < N - 1; j++) for (int i = 0; i < N - 1; i++) {
            int k = j * N + i;
            if (rgb[k] < 0) continue;
            seen++;
            for (int q : new int[]{k + 1, k + N}) if (rgb[q] >= 0 && (apart(rgb[k], rgb[q]) > 18 || Math.abs(near[k] - near[q]) > .03f)) edges++;
        }
        return seen == 0 ? 0 : edges / (double) seen;
    }
    private static int apart(int a, int b) { return Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a & 255) - (b & 255)); }

    // ------------------------------------------------------------------ the room
    /**
     * The quarter turns that make sense there: back to something solid, front to the open, turned to whatever it belongs
     * to (at: {x, z}, or null). A long piece only ever turns end for end, so it still fits its cells.
     */
    public static int solve(Room room, int x0, int z0, int x1, int z1, int floor, int h, int front, int asked, float[] at) {
        if (front == NONE) return asked;
        int best = asked; double most = score(room, x0, z0, x1, z1, floor, h, front, asked, at) + .3;   // a tie goes to whoever typed it
        for (int f = 0; f < 4; f++) {
            if (x1 - x0 != z1 - z0 && (f - asked) % 2 != 0) continue;
            double s = score(room, x0, z0, x1, z1, floor, h, front, f, at);
            if (s > most) { most = s; best = f; }
        }
        return best;
    }
    private static double score(Room room, int x0, int z0, int x1, int z1, int floor, int h, int front, int f, float[] at) {
        int[] d = dir(f, front);
        double s = 0; int n = 0;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean lead = d[0] > 0 ? x == x1 : d[0] < 0 ? x == x0 : d[1] > 0 ? z == z1 : z == z0;
            if (!lead) continue;
            n++;
            int deep = d[0] != 0 ? x1 - x0 + 1 : z1 - z0 + 1;
            for (int y = floor; y < floor + h; y++) {
                if (room.solid(x - d[0] * deep, y, z - d[1] * deep)) s += 2.0 / h;
                for (int k = 1; k <= 2; k++) { if (room.solid(x + d[0] * k, y, z + d[1] * k)) { s -= (k == 1 ? 3.0 : 1.0) / h; break; } }
            }
        }
        s /= n;
        if (at != null) {
            double ax = at[0] - (x0 + x1 + 1) / 2.0, az = at[1] - (z0 + z1 + 1) / 2.0, l = Math.hypot(ax, az);
            if (l > .01) s += 6 * (ax * d[0] + az * d[1]) / l;
        }
        return s;
    }
}
