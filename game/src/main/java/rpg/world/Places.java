package rpg.world;

/**
 * Where things are in the city: the street floor's height, whose jurisdiction a point lies in, and each police
 * department's patrol round (both read from DevCity's own layout).
 */
public final class Places {
    private Places() { }

    /** The street's floor level (blocks) and a standard door's height. */
    public static final int FLOOR = 4, DOOR_HEIGHT = 2;
    /** The jurisdiction of ground no department polices: outside the city limits. */
    public static final String OUTSIDE = "OUTSIDE";

    /**
     * A piece of furniture as placed: its kind, the cells it covers (inclusive), its height in blocks, the way it faces
     * (quarter turns: 0 has its front toward -z, 1 toward -x, turning anticlockwise seen from above) and its owner (0: nobody's).
     */
    public record Piece(String kind, int x0, int z0, int x1, int z1, int h, int facing, long owner) {}

    public static String jurisdiction(double x, double z) { return dark.world.DevCity.jurisdiction(x, z); }
    public static float[][] patrol(String jurisdiction) { return dark.world.DevCity.patrol(jurisdiction); }
}
