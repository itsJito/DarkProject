package astratto.fx;

import astratto.decal.DecalAtlas;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * What a round does to what it hits, as data: the marks it leaves (decals, layered) and what it throws (debris sprays,
 * sparks), worked out from the surface, the round's energy and the angle it came in at. No drawing and no game rules -
 * the game lays the stamps on its decal layer and fires the sprays from its particle system.
 *
 * The tricks that sell it:
 *  - A hole is never one decal. Under the dark crater goes a ring of freshly exposed material - paler than the face
 *    (paint and grime chipped off concrete, raw grain under varnish) - and over brittle stuff, fractures. Three cheap
 *    quads read as a crater with depth.
 *  - Steel takes a dent and a heat bloom: a short-lived orange stamp over the permanent dark mark, so a fresh hit
 *    glows and cools in a second or two.
 *  - Debris doesn't puff up evenly: it leaves along a cone between the surface's normal and the round's reflection,
 *    so a grazing shot rakes grit along the wall and a square one blows it straight back at the shooter.
 *  - Glass spiderwebs on a hit it survives (the web drawn bright, so it catches light) and only gives way to a
 *    second round or a heavy one.
 *  - Everything scales with the square root of energy: a rifle's hole is bigger and its cloud thicker, but never
 *    cartoonishly so.
 */
public final class Strikes {
    private Strikes() {}

    public enum Surface { MASONRY, METAL, WOOD, GLASS, EARTH, SOFT, WATER }

    /** A decal to lay: kind, metres across, tint (multiplies the picture), alpha, seconds it lasts, its turn. */
    public record Stamp(int kind, float size, int tint, float alpha, float life, float rot) {}

    /**
     * Debris thrown: a cone around (dx, dy, dz) spread wide (radians), count bits at speed m/s, this colour and size;
     * dust drifts and hangs, grit flies and falls.
     */
    public record Spray(float dx, float dy, float dz, float spread, int count, float speed, int rgb, float size, boolean dust) {}

    /** All of it for one hit, plus sparks (bright, for steel and stone) and whether a pane gives way. */
    public record Strike(List<Stamp> stamps, List<Spray> sprays, int sparks, boolean shatter) {}

    /**
     * One round hitting a surface: travelling (ix, iy, iz), the face's normal (nx, ny, nz), energy (the round's damage;
     * ~10 a light pistol, ~40 a rifle), cracked: the pane already carries a web, seed: varies the look.
     */
    /** Whether a round puts a pane through: one already webbed always goes; a fresh pane takes a heavy round to. */
    /** How wide a pistol round's web spreads over a pane (m). */
    public static final float WEB = 0.9f;
    public static boolean shatters(float energy, boolean cracked) { return cracked || Math.sqrt(Math.max(0, energy) / 16f) > 1.6f; }

    public static Strike of(Surface s, float ix, float iy, float iz, float nx, float ny, float nz, float energy, boolean cracked, long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        float e = (float) Math.sqrt(Math.max(1, energy) / 16f);          // 1 = a service pistol
        float dot = ix * nx + iy * ny + iz * nz;
        // the reflection off the face, and how square-on the hit was (1 = square, 0 = a skim)
        float rx = ix - 2 * dot * nx, ry = iy - 2 * dot * ny, rz = iz - 2 * dot * nz, square = Math.min(1, Math.abs(dot));
        // debris leaves between the normal and the reflection: the more glancing the hit, the more it follows the round
        float bx = nx * (0.35f + 0.65f * square) + rx * (1 - square * 0.6f), by = ny * (0.35f + 0.65f * square) + ry * (1 - square * 0.6f) + 0.25f, bz = nz * (0.35f + 0.65f * square) + rz * (1 - square * 0.6f);
        float bl = (float) Math.sqrt(bx * bx + by * by + bz * bz) + 1e-6f;
        bx /= bl; by /= bl; bz /= bl;
        List<Stamp> st = new ArrayList<>(4);
        List<Spray> sp = new ArrayList<>(3);
        float rot = (float) (r.nextDouble() * Math.PI * 2);
        // stamp sizes are whole pictures; the crater fills about a quarter of its one, so a pistol's hole reads near 10 cm
        float hole = 0.1f * Math.max(0.6f, Math.min(2, e));
        int sparks = 0;
        boolean shatter = false;
        switch (s) {
            case MASONRY -> {
                st.add(new Stamp(DecalAtlas.SCORCH, hole * 5.4f, 0xFFFFFF, 0.42f, 1500, rot));
                st.add(new Stamp(DecalAtlas.SPALL, hole * 4.6f, 0xD8D2C6, 0.9f, 1500, rot));
                st.add(new Stamp(DecalAtlas.BULLET, hole * 3.6f, 0xFFFFFF, 0.97f, 1500, rot));
                if (e > 1.3f) st.add(new Stamp(DecalAtlas.WALL_CRACK, hole * 5f, 0x5A5650, 0.45f, 1500, rot));
                sp.add(new Spray(bx, by, bz, 0.55f, Math.round(7 * e), 3.2f * e, 0x8C877E, 0.03f, false));
                sp.add(new Spray(bx, by, bz, 0.9f, Math.round(4 + 3 * e), 1.1f, 0xA8A298, 0.35f * e, true));
                sparks = r.nextInt(3);
            }
            case METAL -> {
                st.add(new Stamp(DecalAtlas.SCORCH, hole * 4.2f, 0xFFFFFF, 0.5f, 1500, rot));
                st.add(new Stamp(DecalAtlas.BULLET, hole * 2.9f, 0xC8D0D8, 0.95f, 1500, rot));
                st.add(new Stamp(DecalAtlas.GLOW, hole * 4.6f, 0xFF7A1A, 0.9f, 1.6f, rot));
                sp.add(new Spray(rx, ry + 0.1f, rz, 0.45f, Math.round(2 * e), 5f, 0x6C7078, 0.02f, false));
                sparks = Math.round(8 + 6 * e * (1.4f - square));            // a skim off steel sprays the most
            }
            case WOOD -> {
                // the splinter tear runs with the grain: up and down a wall, along a board on the floor
                st.add(new Stamp(DecalAtlas.SCORCH, hole * 4.6f, 0xFFFFFF, 0.4f, 1500, rot));
                st.add(new Stamp(DecalAtlas.SPLINTER, hole * 5f, 0xF6E0B8, 0.95f, 1500, Math.abs(ny) > 0.7f ? rot : 0));
                st.add(new Stamp(DecalAtlas.BULLET, hole * 3.4f, 0x9A7450, 0.95f, 1500, rot));
                sp.add(new Spray(bx, by, bz, 0.6f, Math.round(9 * e), 3.6f * e, 0xD0A26A, 0.045f, false));
                sp.add(new Spray(bx, by, bz, 1.0f, 3, 0.8f, 0xB89870, 0.18f * e, true));
            }
            case GLASS -> {
                shatter = shatters(energy, cracked);
                if (!shatter) {
                    st.add(new Stamp(DecalAtlas.GLASS_WEB, WEB * Math.max(0.8f, Math.min(1.3f, e)), 0xF4FAFF, 0.9f, 900, rot));
                    st.add(new Stamp(DecalAtlas.BULLET, hole * 2.2f, 0xFFFFFF, 0.85f, 900, rot));
                }
                sp.add(new Spray(ix, iy - 0.2f, iz, 0.5f, shatter ? Math.round(22 * e) : 6, shatter ? 3.4f : 2.4f, 0xCFE6F0, 0.035f, false));
                sp.add(new Spray(-ix, -iy + 0.3f, -iz, 0.6f, shatter ? 10 : 3, 1.6f, 0xCFE6F0, 0.03f, false));
            }
            case EARTH -> {
                st.add(new Stamp(DecalAtlas.MUD, hole * 5f, 0x3A2C1E, 0.7f, 900, rot));
                st.add(new Stamp(DecalAtlas.BULLET, hole * 3.8f, 0x60503C, 0.85f, 900, rot));
                // a squib of dirt: straight up and back, the way a round kicks the ground
                sp.add(new Spray(nx * 0.4f + bx * 0.3f, 1, nz * 0.4f + bz * 0.3f, 0.35f, Math.round(10 * e), 4.2f * e, 0x5A4632, 0.05f, false));
                sp.add(new Spray(0, 1, 0, 0.8f, Math.round(5 + 3 * e), 1.3f, 0x7A6650, 0.45f * e, true));
            }
            case SOFT -> sp.add(new Spray(bx, by, bz, 1f, Math.round(4 * e), 1f, 0x9A9080, 0.2f, true));
            case WATER -> { }
        }
        return new Strike(st, sp, sparks, shatter);
    }
}
