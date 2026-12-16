package rpg.world;

import astratto.bridge.NativeEngine;

/**
 * The character creator's studio, in a render world of its own (it never edits the playable map): a plain concrete floor
 * running into a pale backdrop wall, dark side walls, and the figure standing in the middle under studio lights
 * (Gfx.studioLights). Nothing else in it competes with the character.
 */
public final class TitleStage {
    private TitleStage() {}

    /** The room's walls (inclusive), its height and where the figure stands. */
    public static final int X0 = 4, X1 = 26, Z0 = 24, Z1 = 44, HEIGHT = 11;
    public static final float STAND_X = 15.5f, STAND_Z = 30.5f;

    public static long build(NativeEngine engine) {
        int sx = 32, sy = 48, sz = 64, f = Places.FLOOR;
        byte[] cells = new byte[sx * sy * sz];
        class Put { void at(int x, int y, int z, int b) { if (x >= 0 && x < sx && z >= 0 && z < sz && y >= 0 && y < sy) cells[(x * sz + z) * sy + y] = (byte) b; }
                    void box(int x0, int y0, int z0, int x1, int y1, int z1, int b) { for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) at(x, y, z, b); } }
        Put p = new Put();
        p.box(X0 - 1, f - 2, Z0 - 1, X1 + 1, f + HEIGHT + 1, Z1 + 1, Blocks.CONCRETE);
        p.box(X0 + 1, f, Z0 + 1, X1 - 1, f + HEIGHT - 1, Z1 - 1, Blocks.AIR);
        // the floor and the backdrop: one pale surface behind and under the figure
        p.box(X0 + 1, f - 1, Z0 + 1, X1 - 1, f - 1, Z1 - 1, Blocks.SIDEWALK);
        p.box(X0 + 1, f, Z0, X1 - 1, f + HEIGHT - 1, Z0, Blocks.PLASTER);
        long world = engine.createWorld(sx, sy, sz, Blocks.STONE, cells, null, astratto.bridge.AstrattoNative.WORLD_LIGHT);
        if (world == 0) throw new IllegalStateException("the studio was refused: " + engine.lastError());
        return world;
    }
}
