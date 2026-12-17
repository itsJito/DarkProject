package dark.world;

/** A deterministic sand margin applied before roads and buildings, without consuming the layout RNG. */
public final class Coast {
    private Coast() {}
    @FunctionalInterface public interface Column { void sand(int x, int z); }

    public static void beach(int width, int depth, Column terrain) {
        for (int x = 0; x < width; x++) for (int z = 0; z < depth; z++) {
            int edge = Math.min(Math.min(x, width - 1 - x), Math.min(z, depth - 1 - z));
            if (edge >= 11) continue;
            double reach = 7 + 2.5 * Math.sin(x * .071 + z * .053)
                    + 1.3 * Math.sin(z * .21 - x * .18);
            if (edge < reach) terrain.sand(x, z);
        }
    }
}
