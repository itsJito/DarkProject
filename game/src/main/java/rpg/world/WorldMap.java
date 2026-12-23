package rpg.world;

/**
 * The map a session is played on (DevCity, built by dark.world.DevCity) and what every shared system asks of it: how big
 * the world is, where the ground stands and where a new character wakes. The map that was built last is the active one.
 */
public final class WorldMap {
    /** The id saved with a game. */
    public final String id;
    public final String title;
    /** The world's cells: x (west to east), y (up), z (north to south on screen; the map's south is +z). */
    public final int sizeX, sizeY, sizeZ;
    /** The highest cell of still water, and the street's floor height. */
    public final int sea, floor;
    /** Where a new character is set down, and which way they face (the camera's yaw). */
    public final float spawnX, spawnZ, spawnYaw;

    private WorldMap(String id, String title, int sizeX, int sizeY, int sizeZ, int sea, int floor, float spawnX, float spawnZ, float spawnYaw) {
        this.id = id; this.title = title; this.sizeX = sizeX; this.sizeY = sizeY; this.sizeZ = sizeZ;
        this.sea = sea; this.floor = floor; this.spawnX = spawnX; this.spawnZ = spawnZ; this.spawnYaw = spawnYaw;
    }

    private static volatile WorldMap active;

    /** The map the last world was built from. */
    public static WorldMap active() { return active; }

    /** Makes a freshly built map the active one. */
    public static WorldMap activate(String id, String title, int sizeX, int sizeY, int sizeZ, int sea, float spawnX, float spawnZ, float spawnYaw) {
        WorldMap m = new WorldMap(id, title, sizeX, sizeY, sizeZ, sea, sea + 1, spawnX, spawnZ, spawnYaw);
        active = m;
        return m;
    }

    @FunctionalInterface
    public interface Ground { float height(float x, float z); }
    private Ground ground;

    /** Optional polygonal ground for a session. It belongs to this map only. */
    public void ground(Ground surface) { ground = surface; }

    public static float standY(float x, float z) {
        WorldMap map = active;
        return map == null || map.ground == null ? Places.FLOOR : map.ground.height(x,z);
    }
}
