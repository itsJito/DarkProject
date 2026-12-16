package dark.world;

import java.util.List;

/** An outer wall in cell coordinates. The local x axis follows the wall, negative z points outside. */
public record BuildingFace(int x, int z, int dx, int dz, int width, int ground, int height,
                           int floors, int wall, boolean retail, String key) {
    public static void addShell(List<BuildingFace> out, int x0, int z0, int x1, int z1,
                                int ground, int height, int floors, int wall, boolean retail) {
        int w = x1 - x0 + 1, d = z1 - z0 + 1;
        int start = out.size();
        for (int i = 0; i < 4; i++) {
            int dx = i == 0 ? 1 : i == 2 ? -1 : 0;
            int dz = i == 1 ? 1 : i == 3 ? -1 : 0;
            int x = i == 1 || i == 2 ? x1 : x0, z = i >= 2 ? z1 : z0;
            out.add(new BuildingFace(x, z, dx, dz, dx == 0 ? d : w, ground, height,
                    floors, wall, retail, "elevation:" + (start + i)));
        }
    }

    public float centerX() { return x + 0.5f + (width - 1) * dx * 0.5f + dz * 0.5f; }
    public float centerZ() { return z + 0.5f + (width - 1) * dz * 0.5f - dx * 0.5f; }
    public float yaw() { return (float)Math.atan2(-dz, dx); }
}
