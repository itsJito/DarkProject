package rpg.render;

import rpg.animal.Species;

import astratto.bridge.AstrattoNative;
import astratto.bridge.NativeEngine;
import astratto.bridge.NativeRenderer;
import astratto.bridge.RenderCommands;
import astratto.bridge.Snapshots;
import astratto.math.Mat4;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.lwjgl.system.MemoryUtil;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.Appearance;
import rpg.actor.Body;
import rpg.ai.Brain;
import rpg.ai.Npc;
import rpg.combat.CombatSystem;
import rpg.interact.WorldObject;
import rpg.item.ItemDef;
import rpg.item.ItemDef.Family;
import rpg.item.ItemDef.Slot;
import rpg.item.Tier;
import rpg.objects.Container;
import rpg.objects.Door;
import rpg.objects.Fire;
import rpg.objects.Fixtures;
import rpg.objects.Furniture;
import rpg.objects.GroundItem;
import rpg.objects.Node;
import rpg.render.CharModel.Seg;
import rpg.world.Blocks;
import rpg.world.Places;

/**
 * Describes each frame to the engine's native renderer: the camera, the time of day, the world (the engine meshes and
 * lights it), lights, every character, ragdolls from the engine's snapshot, world objects, projectiles and particles.
 * The 2D layer goes on after.
 *
 * Characters are 32-pixel figures built from their 128 x 128 skins ({@link Skin}, {@link CharModel}) and posed each
 * frame by the {@link Rig}; the striking arm follows the same grip and blade combat makes contact with. Objects -
 * furniture, workstations, doors - are drawn here as their own models ({@link Props}), not as blocks.
 */
public final class Gfx implements AutoCloseable {
    private final NativeRenderer r;
    public final RenderCommands cmd = new RenderCommands(1 << 18);
    private final int box, ball;
    private final java.util.Map<String, int[]> itemMeshes = new java.util.HashMap<>();
    private final Map<String, Integer> meshes = new HashMap<>();
    public final Mat4 view = new Mat4(), proj = new Mat4(), viewProj = new Mat4();
    private final Mat4 m = new Mat4();
    private final float[] m16 = new float[16];
    private final Map<Long, Rig.State> anim = new HashMap<>();
    private final Rig rig = new Rig();
    /** The review's twitch probe (Gallery): whose figure to sample, and its joints as last posed. */
    public long probeId = -1;
    public final float[] probe = new float[21];
    public boolean probeFresh;
    /** Each look-and-armor's figure meshes: [0] the base layer, [1] the outer, per segment. Least recently used goes first. */
    private final LinkedHashMap<Long, int[][]> figures = new LinkedHashMap<>(32, 0.75f, true);
    /** Figures being built on the worker, by key; and what each person was last drawn as (shown until a new one is ready). */
    private final java.util.Map<Long, java.util.concurrent.Future<CharModel>> building = new java.util.HashMap<>();
    private final java.util.Map<Long, int[][]> shown = new java.util.HashMap<>();
    private final java.util.concurrent.ExecutorService builder = java.util.concurrent.Executors.newSingleThreadExecutor(run -> {
        Thread t = new Thread(run, "figure-builder"); t.setDaemon(true); t.setPriority(Thread.NORM_PRIORITY - 1); return t;
    });
    private static final int MAX_FIGURES = 48;
    private final List<float[]> lamps = new ArrayList<>();
    private double clock;
    public NativeRenderer.Stats last;
    public rpg.Preferences menuPreferences = new rpg.Preferences();
    private boolean first = true;
    public int width, height;

    public Gfx(NativeEngine engine, int w, int h) {
        r = NativeRenderer.create(engine, w, h, AstrattoNative.QUALITY_HIGH, 1f);
        if (r == null) throw new IllegalStateException("no native renderer: " + NativeRenderer.createError);
        ByteBuffer atlas = Blocks.atlasPixels(), noise = Blocks.noisePixels();
        int atlasTex, noiseTex;
        try {
            // blocky up close, filtered far off (gamefixes: brick and other fine-patterned faces shimmered at a distance -
            // their mortar lines were sampled a texel at a time from the nearest mip, popping in and out as the view moved)
            atlasTex = r.texture(AstrattoNative.TEX_ARRAY, Blocks.TEX, Blocks.TEX, Blocks.LAYERS,
                    AstrattoNative.TEX_NEAREST | AstrattoNative.TEX_MIN_LINEAR | AstrattoNative.TEX_MIP_LINEAR | AstrattoNative.TEX_ANISOTROPIC
                            | AstrattoNative.TEX_MIPMAP | AstrattoNative.TEX_REPEAT | AstrattoNative.texMaxLevel(5), atlas);
            noiseTex = r.texture(AstrattoNative.TEX_2D, 256, 256, 1, AstrattoNative.TEX_MIPMAP | AstrattoNative.TEX_MIP_LINEAR | AstrattoNative.TEX_REPEAT, noise);
        } finally { MemoryUtil.memFree(atlas); MemoryUtil.memFree(noise); }
        if (!r.worldLook(atlasTex, noiseTex, Blocks.LAYERS, Blocks.renderDefs(), Blocks.renderShapes(), Blocks.STONE, Blocks.palette(), Blocks.layerMaterials(), rpg.world.WorldMap.active().floor, 0, "0".equals(System.getenv("RPG_GROUND_BLEND")) ? null : Blocks.groundRanks()))
            throw new IllegalStateException("world look refused: " + r.lastError());
        box = r.mesh(Meshes.unitBox(), 36);
        // a ball of voxels, a unit across (sparks, embers), white so a tint colours it
        Meshes.Boxes orb = new Meshes.Boxes();
        for (int x = 0; x < 6; x++) for (int y = 0; y < 6; y++) for (int z = 0; z < 6; z++) {
            float cx = (x - 2.5f) / 6, cy = (y - 2.5f) / 6, cz = (z - 2.5f) / 6;
            if (cx * cx + cy * cy + cz * cz <= 0.25f) orb.rgb(cx, cy, cz, 1f / 6, 1f / 6, 1f / 6, 0xFFFFFF);
        }
        ball = r.mesh(orb.vertices(), orb.count());
        if (box == 0) throw new IllegalStateException("mesh refused: " + r.lastError());
    }

    public NativeRenderer renderer() { return r; }

    private int mesh(String key, Supplier<Meshes.Boxes> make) {
        Integer id = meshes.get(key);
        if (id != null) return id;
        Meshes.Boxes b = make.get();
        int h = b.count() == 0 ? 0 : r.mesh(b.vertices(), b.count());
        meshes.put(key, h);
        return h;
    }

    /** A model's layers as meshes (made once per key). */
    /**
     * A layered model's mesh ids, made once per key. (0.3.8, optimisation: every prop drawn every frame built two new
     * strings per layer to look its meshes up, and a new array - several thousand short-lived objects a frame with the
     * house furnished; the ids are kept with the key now, looked up once.)
     */
    private int[] layers(String key, Supplier<Props.Layer[]> make) {
        int[] ids = layerIds.get(key);
        if (ids == null) {
            Props.Layer[] ls = make.get();
            ids = new int[ls.length];
            for (int i = 0; i < ls.length; i++) { Meshes.Boxes b = ls[i].boxes(); ids[i] = b.count() == 0 ? 0 : r.mesh(b.vertices(), b.count()); }
            layerIds.put(key, ids);
            // Only surface parameters are read after upload. Keep the geometry local to the build.
            Surface[] surfaces = new Surface[ls.length];
            for (int i = 0; i < ls.length; i++)
                surfaces[i] = new Surface(ls[i].rough(), ls[i].metal(), ls[i].emissive());
            layerInfo.put(key, surfaces);
        }
        return ids;
    }
    private final Map<String, int[]> layerIds = new HashMap<>();
    private record Surface(float rough, float metal, float emissive) {}
    private final Map<String, Surface[]> layerInfo = new HashMap<>();

    /** Draws a model's layers with the current matrix. */
    private void drawLayers(String key, Supplier<Props.Layer[]> make) {
        drawLayers(key, make, 1);
    }
    private void drawLayers(String key, Supplier<Props.Layer[]> make, float power) {
        int[] ids = layers(key, make);
        Surface[] info = layerInfo.get(key);
        for (int i = 0; i < ids.length; i++) if (ids[i] != 0) put(ids[i], 0, 1, 1, 1, info[i].emissive()*power, 1, info[i].rough(), info[i].metal());
    }

    /** Finds the lamp blocks once (for night lights). */
    /**
     * The lamps by night (0.1.9: lighting, gamefixes): a lantern's warm, low flame-light rather than a white flood - a
     * lamp in a room lights a pool round itself and leaves the corners in shadow (it reached the whole room evenly, so a
     * lamp-lit room at night looked like noon); a street lamp reaches further. The few nearest the eye cast shadows.
     */
    private void lampLights(rpg.world.Voxels vox, boolean day) {
        int rechecks = 0;
        for (float[] l : lamps) {
            // (0.4.4, optimisation: a hitch every five seconds) a few lamps' roofs re-checked a frame, each on its own beat -
            // they all fell due together, hundreds of upward sight lines in one frame
            if (l.length >= 5 && clock >= l[4] && rechecks++ >= LAMP_RECHECKS) l[4] = (float) (clock + 0.1 + Math.floorMod((int) (l[0] * 7 + l[2] * 13), 17) * 0.05);
            // (0.3.3, gamefixes: interiors were black by day) a room's lamps burn all day - their glass glowed at noon
            // and lit nothing, leaving the shops and diners in the dark; the street lamps are lit at dusk. Whether a lamp
            // is under a roof is kept with it (rechecked now and then), not cast for every lamp every frame.
            if ((l.length < 5 || clock >= l[4]) && Math.hypot(l[0] - camX, l[2] - camZ) < fogFar + 40) { boolean r = vox != null && !vox.sight(l[0], l[1] + 0.6f, l[2], l[0], l[1] + 12, l[2]); if (l.length >= 5) { l[3] = r ? 1 : 0; l[4] = (float) (clock + 5 + (Math.abs(l[0] * 7 + l[2]) % 3)); } }
            float near = (float) Math.hypot(l[0] - camX, l[2] - camZ);
            // one past the fog is neither checked nor lit
            if (near > fogFar + 40) continue;
            boolean roofed = l.length >= 5 ? l[3] > 0.5f : vox != null && !vox.sight(l[0], l[1] + 0.6f, l[2], l[0], l[1] + 12, l[2]);
            if (near < fogFar && vox != null && l[1] >= 3 && vox.block((int)l[0], (int)l[1], (int)l[2]) == Blocks.LAMP
                    && vox.block((int)l[0], (int)l[1] - 1, (int)l[2]) == Blocks.FENCE
                    && vox.block((int)l[0], (int)l[1] - 2, (int)l[2]) == Blocks.FENCE
                    && vox.block((int)l[0], (int)l[1] - 3, (int)l[2]) == Blocks.FENCE) {
                m.identity().translate(l[0], l[1], l[2]);
                drawLayers(day ? "street:day" : "street:night", () -> Props.streetFixture(day));
            }
            if (day && (!roofed || near > 48) || !inFog(l[0], l[2], 13)) continue;
            // (0.3.1, gamefixes: visual flickering) every lamp near the eye asks for a shadow; the renderer gives them to
            // the nearest (it took the first three in the map's list, so shadows came and went as the camera moved)
            int flags = near < 30 ? AstrattoNative.LIGHT_SHADOW : 0;
            var at = roofed && rpg.world.WorldMap.active() != null ? dark.world.DevCity.placeAt(l[0], l[2]) : null;   // some rooms bring their own bulbs
            if (roofed && at != null && at.bulb != null) pointLight(l[0], l[1], l[2], 9, at.bulb[0], at.bulb[1], at.bulb[2], flags);
            else if (roofed) pointLight(l[0], l[1], l[2], 9, 4.8f, 3.1f, 1.45f, flags);
            else pointLight(l[0], l[1], l[2], 14, 6.9f, 4.3f, 1.8f, flags);   // (0.3.1) a wider, warmer pool
        }
    }

    public void findLamps(rpg.world.Voxels vox) { findLamps(vox, null); }
    public void findLamps(rpg.world.Voxels vox, Runnable pump) {
        lamps.clear(); windows.clear();
        {
            // the street lamps and every lit ceiling, at whatever storey
            var m = rpg.world.WorldMap.active();
            for (int x = 0; x < m.sizeX; x++) {
                if (pump != null) pump.run();
                for (int z = 0; z < m.sizeZ; z++) for (int y = Places.FLOOR - 1; y < m.sizeY; y++) {
                int b = vox.block(x, y, z);
                if (b == Blocks.LAMP || b == Blocks.SOFT_LAMP) lamps.add(new float[]{x + 0.5f, y + 0.5f, z + 0.5f, 0, -1});
                else if (b == Blocks.STAINED_GLASS) window(vox, x, y, z);
                }
            }
        }
    }

    /**
     * (0.4.2, gamefixes: church glass let no light through) the sunlit windows: each pane of stained glass with a room
     * behind it - the side whose sky is roofed over - and its jewel's colour. By day, the panes nearest the eye cast
     * the sun's light into the room through their colour: a soft tinted pool a step inside, strongest at noon, gone at
     * night. {x, y, z (the pool), r, g, b}.
     */
    private final List<float[]> windows = new ArrayList<>();
    private static final float[][] JEWELS = {{1.0f, 0.42f, 0.38f}, {0.45f, 0.58f, 1.0f}, {1.0f, 0.82f, 0.4f}, {0.5f, 0.95f, 0.55f}, {0.8f, 0.55f, 1.0f}};
    private void window(rpg.world.Voxels vox, int x, int y, int z) {
        if (vox.block(x, y, z) != Blocks.STAINED_GLASS) return;
        // the room's side: open air there, and a roof over it
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            int ix = x + d[0], iz = z + d[1];
            if (vox.block(ix, y, iz) != Blocks.AIR || vox.sight(ix + 0.5f, y + 0.5f, iz + 0.5f, ix + 0.5f, y + 14, iz + 0.5f)) continue;
            float[] c = JEWELS[Math.floorMod(x * 7 + y * 3 + z * 13, JEWELS.length)];
            windows.add(new float[]{x + 0.5f + d[0] * 1.6f, y + 0.2f, z + 0.5f + d[1] * 1.6f, c[0], c[1], c[2]});
            return;
        }
    }
    /** The few sunlit windows nearest the eye, by day (their glow follows the daylight). */
    private void windowLights(float daylight) {
        if (windows.isEmpty() || daylight < 0.15f) return;
        int lit = 0;
        float k = Math.min(1, (daylight - 0.15f) / 0.5f) * WINDOW_GLOW;
        for (float[] w : windows) {
            if (lit >= WINDOW_LIGHTS || Math.hypot(w[0] - camX, w[2] - camZ) > 36) continue;
            pointLight(w[0], w[1], w[2], 4.5f, w[3] * k, w[4] * k, w[5] * k, 0);
            lit++;
        }
    }
    static final float WINDOW_GLOW = rpg.Tuning.f("render.windowGlow", 1.6f);
    /** (0.5.1) How much darker a figure wet through is drawn. */
    /**
     * (0.5.1, Soak) snow settled on someone out in a snowfall: a white cap on the head (not over a hat or a helmet) and a
     * mantle along the tops of the shoulders, thickening as it settles.
     */
    private void snowOn(Actor a, Body b, boolean headless) {
        float depth = 0.5f + 1.4f * a.snowy, k = Math.min(1, a.snowy * 2.5f);
        if (!headless && a.eq.get(Slot.HEAD) == null) {
            m.set(headBase).translate(0, b.head[1] + depth / 2, 0).scale(b.head[0] * (0.74f + 0.32f * k), depth, b.head[2] * (0.74f + 0.32f * k));
            put(box, AstrattoNative.MODEL_NO_SHADOW, 0.93f, 0.95f, 0.98f, 0, 1, 0.95f, 0);
        }
        System.arraycopy(rig.seg[Seg.TORSO.ordinal()], 0, seg.m, 0, 16);
        float wide = b.torso[0] * b.girth + 2 * b.arm[0] * b.limb, deep = b.torso[2] * b.depth;
        m.set(root).mul(seg).translate(0, b.torso[1] + depth / 2 - 0.05f, 0).scale(wide * (0.6f + 0.4f * k), depth * 0.8f, deep * (0.75f + 0.25f * k));
        put(box, AstrattoNative.MODEL_NO_SHADOW, 0.93f, 0.95f, 0.98f, 0, 1, 0.95f, 0);
    }

    /** (0.5.1, Soak) Hair wet through is darker. */
    private static int wetHair(int rgb, float wet) {
        if (wet <= 0.01f) return rgb;
        float k = 1 - 0.38f * wet;
        return ((int) (((rgb >> 16) & 255) * k) << 16) | ((int) (((rgb >> 8) & 255) * k) << 8) | (int) ((rgb & 255) * k);
    }
    /** (0.5.1) How far a headwind blows a cape back (rad per full wind) and how much it flutters in the gusts. */
    static final float CAPE_WIND = rpg.Tuning.f("render.capeWind", 0.45f), CAPE_FLUTTER = rpg.Tuning.f("render.capeFlutter", 0.07f);
    static final float SOAK_DARK = rpg.Tuning.f("render.soakDark", 0.24f), SOAK_SHEEN = rpg.Tuning.f("render.soakSheen", 0.4f);
    static final int LAMP_RECHECKS = rpg.Tuning.i("render.lampRechecks", 12);
    static final int WINDOW_LIGHTS = (int) rpg.Tuning.f("render.windowLights", 10f);

    /** Where the fog bank has swallowed the world (metres from its centre): set by {@link #environment}, used to cull past it. */
    private float fogFar = 400;
    /** (0.4.2) Where the bank begins (m from its centre): past it things are drawn at their lower detail. */
    private float fogNear = 300;
    /** Whether the figure being drawn stands in the fog bank (its small parts left off). */
    private boolean farFigure;
    /** (0.3.7) The fog ring's centre on the ground: the player (the camera where there is no player: the title, the creator). */
    private float fogX, fogZ;
    /** How far past the ring a thing's centre may stand and still be drawn (its own size reaching back in, m). */
    private static final float FOG_PAD = 3;
    /** Whether a point stands inside the fog ring - drawn; past it nothing is (gamefixes: the fog culls what it hides). */
    private boolean inFog(float x, float z, float pad) { return Math.hypot(x - fogX, z - fogZ) < fogFar + pad; }
    /**
     * Hoodie: everybody inside the fog got posed and drawn, half of them behind your back. Out of the picture they're skipped,
     * unless they're close, fighting or a loose body (guns and hands get read off the pose), or their shadow still falls in it.
     */
    private boolean worthDrawing(Rpg g, Npc n) {
        if (g.city != null && g.city.story != null && !n.staged && g.city.story.stage.empty()) return false;   // closed set
        float dx = n.x - camX, dz = n.z - camZ;
        if (SEE_ALL || g.fitting || n.ragdoll != 0 || n.fightTarget != 0 || dx * dx + dz * dz < 100) return true;
        if (view4.sphere(n.x, n.y + 1, n.z, 1.6f)) return true;
        if (toSun[1] < .03f) return false;
        float flat = (float) Math.hypot(toSun[0], toSun[2]), len = Math.min(16, 1.9f * flat / toSun[1]);
        for (float d = 1.5f; d < len + 1.5f; d += 3) if (view4.sphere(n.x - toSun[0] / flat * d, n.y + .3f, n.z - toSun[2] / flat * d, 1.8f)) return true;
        return false;
    }
    /** RPG_SEE_ALL=1: draw the lot like before, to measure against. */
    private static final boolean SEE_ALL = System.getenv("RPG_SEE_ALL") != null;
    private final astratto.math.Frustum view4 = new astratto.math.Frustum();
    /** Where the camera stands (for distance culling). */
    private float camX, camY, camZ;
    /** (0.4.4, profiling) time spent in each stretch of the scene since the counters were last read (ns), and where the last mark was. */
    public final long[] sectNs = new long[12];
    private long sectAt; private int sectK = -1;
    private void sect(int k) { long now = System.nanoTime(); if (sectK >= 0) sectNs[sectK] += now - sectAt; sectK = k; sectAt = now; }
    /** (0.4.4) How far out plants are meshed ahead of the eye (m), and the time a frame may spend meshing them (ns). */
    static final float FOLIAGE_REACH = rpg.Tuning.f("render.foliageReach", 56f);
    static final long FOLIAGE_BUDGET_NS = (long) (rpg.Tuning.f("render.foliageBudgetMs", 2.5f) * 1e6);
    /** (0.4.4) How near the eye a building's furnishings are drawn (m). */
    static final float INTERIOR_DRAW = rpg.Tuning.f("render.interiorDraw", 30f);
    /**
     * (0.4.4, gamefixes: interiors black, the light budget) every point light of the frame, held until it ends: the renderer
     * takes only the first so many it is given (its quality's budget), and a city's street lamps alone filled it
     * before a room's candles were reached - so a lit room near the eye went dark while lamps across the town burned.
     * They go to it nearest the eye first, a shadow-casting light ahead of a plain one at the same distance.
     */
    private float[] lightBuf = new float[12 * 64];
    private int lightCount;
    private Integer[] lightOrder = new Integer[64];
    /** (0.4.5) The water-motion field last sent to the renderer: its corner and the field it came from; its cells. */
    private static final int FIELD_N=128;
    private int fieldX=Integer.MIN_VALUE,fieldZ=Integer.MIN_VALUE;
    private rpg.world.FlowField fieldSent;
    private rpg.combat.BloodWater pigmentSent;
    private int pigmentRevision;
    private final java.nio.ByteBuffer fieldBytes=java.nio.ByteBuffer.allocateDirect(FIELD_N*FIELD_N*4);

    private void pointLight(float x, float y, float z, float radius, float r, float g, float b, int flags) {
        if (!Float.isFinite(x + y + z + radius + r + g + b) || radius <= 0) return;
        if ((lightCount + 1) * 12 > lightBuf.length) lightBuf = java.util.Arrays.copyOf(lightBuf, lightBuf.length * 2);
        int o = lightCount++ * 12;
        lightBuf[o] = x; lightBuf[o + 1] = y; lightBuf[o + 2] = z; lightBuf[o + 3] = radius; lightBuf[o + 4] = r; lightBuf[o + 5] = g; lightBuf[o + 6] = b; lightBuf[o + 7] = flags;
        // its rank: how far its reach falls short of the eye (a light whose pool the eye stands in ranks first)
        float d = (float) Math.sqrt((x - camX) * (x - camX) + (y - camY) * (y - camY) + (z - camZ) * (z - camZ));
        lightBuf[o + 8] = Math.max(0, d - radius * 0.35f) - ((flags & AstrattoNative.LIGHT_SHADOW) != 0 ? 0.5f : 0);
    }
    /** Where the lights that cast shadows last frame stood (x, y, z each). */
    private float[] shadowedAt = new float[0];
    /** How much nearer (m) another light must be to take a shadow from one that has it. */
    private static final float SHADOW_HOLD = 6;
    /**
     * (gamefixes: shadows flickered on the player and the people) The renderer gives its few shadows to the nearest lights
     * that ask; with nothing holding the choice, two lamps at nearly the same distance traded it back and forth as the
     * eye moved, and every figure's shadow blinked out and back. The lights that cast last frame keep theirs until
     * another is clearly nearer, and only as many ask as the quality affords.
     */
    private void steadyShadows(float[] buf) {
        int q = sceneGame == null ? menuPreferences.quality : sceneGame.cfg.quality;
        int budget = q <= 0 ? 0 : q == 1 ? 1 : q == 2 ? 2 : 6, asking = 0;
        float[] rank = new float[lightCount];
        for (int i = 0; i < lightCount; i++) {
            int o = i * 12;
            if (((int) buf[o + 7] & AstrattoNative.LIGHT_SHADOW) == 0) { rank[i] = Float.MAX_VALUE; continue; }
            asking++;
            rank[i] = buf[o + 8];
            for (int k = 0; k + 2 < shadowedAt.length; k += 3) {
                float dx = buf[o] - shadowedAt[k], dy = buf[o + 1] - shadowedAt[k + 1], dz = buf[o + 2] - shadowedAt[k + 2];
                if (dx * dx + dy * dy + dz * dz < 0.36f) { rank[i] -= SHADOW_HOLD; break; }
            }
        }
        if (asking == 0) { shadowedAt = new float[0]; return; }
        Integer[] by = new Integer[lightCount];
        for (int i = 0; i < lightCount; i++) by[i] = i;
        java.util.Arrays.sort(by, (a, b) -> Float.compare(rank[a], rank[b]));
        float[] kept = new float[Math.min(budget, asking) * 3];
        for (int j = 0; j < lightCount; j++) {
            int o = by[j] * 12;
            if (rank[by[j]] == Float.MAX_VALUE) break;
            if (j < budget) {
                kept[j * 3] = buf[o]; kept[j * 3 + 1] = buf[o + 1]; kept[j * 3 + 2] = buf[o + 2];
                buf[o + 8] -= 1000;
                // Use the same stable selection for close contact detail as for the voxel shadows.
                if (q >= AstrattoNative.QUALITY_HIGH && j < 2)
                    buf[o + 7] = (int) buf[o + 7] | AstrattoNative.LIGHT_CONTACT;
            }
            else buf[o + 7] = (int) buf[o + 7] & ~AstrattoNative.LIGHT_SHADOW;
        }
        shadowedAt = kept;
    }
    private void flushLights() {
        if (lightCount == 0) return;
        if (lightOrder.length < lightCount) lightOrder = new Integer[lightCount * 2];
        for (int i = 0; i < lightCount; i++) lightOrder[i] = i;
        final float[] buf = lightBuf;
        steadyShadows(buf);
        java.util.Arrays.sort(lightOrder, 0, lightCount, (a, b) -> Float.compare(buf[a * 12 + 8], buf[b * 12 + 8]));
        for (int k = 0; k < lightCount; k++) { int o = lightOrder[k] * 12; cmd.pointLight(buf[o], buf[o + 1], buf[o + 2], buf[o + 3], buf[o + 4], buf[o + 5], buf[o + 6], (int) buf[o + 7]); }
        lightCount = 0;
    }

    // ------------------------------------------------------------------ the frame
    /** Which way the sun is, as last drawn (y below 0: it's night). */
    public final float[] toSun = {0, 1, 0};
    /** The vertical field of view in degrees (fov_desired). */
    public float fovDeg = 70;
    /** (DarkProject) The aiming magnification (an optic's): the view narrows by it, eased in and out. */
    public float zoom = 1, zoomTarget = 1;
    /** Simon: which way's up, for somebody who's had a few (radians). */
    private float tilt;

    public void camera(float cx, float cy, float cz, float fx, float fy, float fz, int w, int h, float dt) {
        width = w; height = h;
        camX = cx; camY = cy; camZ = cz;
        zoom += (zoomTarget - zoom) * Math.min(1, dt * 12);
        float aspect = w / (float) Math.max(1, h), fov = (float) Math.toRadians(fovDeg / Math.max(1, zoom));
        float l = Math.max(.01f, (float) Math.hypot(fx, fz)), rx = -fz / l, rz = fx / l, off = tilt * .5f; view.lookAt(cx, cy, cz, cx + fx + rx * off * l, cy + fy, cz + fz + rz * off * l, rx * (float) Math.sin(tilt), (float) Math.cos(tilt), rz * (float) Math.sin(tilt));
        // (gamefixes: the fog should help performance) nothing is drawn past the fog bank: the far plane closes in
        // behind it, so the chunks and props beyond are culled rather than drawn and then fogged away
        // (0.3.7) the ring is round the player, so the camera's reach is the ring and the camera's distance from its centre
        // (0.4.1, gamefixes: the fog closer in than the rendering, covering its edge) the world is drawn a margin past the
        // fog bank's far edge, so the bank - not the edge of what is drawn - is what the eye meets; the leaf cards past
        // the nearer part of the view are left off (the engine's LOD: a far crown is its faces)
        float far = Math.max(40, Math.min(400, fogFar + (float) Math.hypot(cx - fogX, cz - fogZ) + RENDER_PAST_FOG));
        proj.perspective(fov, aspect, 0.05f, far);
        viewProj.set(proj).mul(view);
        view4.update(viewProj);
        cmd.camera(view.m, proj.m, proj.m, cx, cy, cz, fx, fy, fz, fov, aspect, 0.05f, far, Math.min(160f, far), dt, first, preparing);
        first = false;
    }

    /**
     * Sun, sky and fog for the time of day (the clock's hour). The sun rises in the east, arcs south and sets in the
     * west; the light runs through a real twilight: blue-grey day haze, a warm horizon and golden light while the sun
     * is low, a cooling dusk, then a deep blue night under the moon (the renderer lights it opposite the sun). The
     * daylight share is the same curve the stealth system reads, so what looks dark is dark to the guards too.
     */
    public float environment(double hour, double time) {   // leaves toSun pointing at the sun
        var weather = sceneGame == null ? null : sceneGame.timeSystem.weather;
        double ang = (hour - 6) / 12.0 * Math.PI;   // 6:00 sunrise, 18:00 sunset
        // A longer coastal twilight keeps the sun on the water at the sunset key.
        float sy = (float) Math.sin(ang);
        if (sceneGame != null && Look.county(Look.countyAt(camX, camZ)).sea())
            sy += 0.115f * (float) Math.pow(Math.max(0, -Math.cos(ang)), 4);
        float sx = (float) Math.cos(ang) * 0.85f, sz = 0.38f;
        float daylight = rpg.ai.Stealth.daylight(hour);
        // how near the sun is to the horizon (dawn and dusk), and how far below it (night)
        float low = (float) Math.exp(-(sy / 0.2f) * (sy / 0.2f));
        float night = clamp01(-sy / 0.35f);
        float dayK = clamp01(sy / 0.35f);
        // the horizon: day haze, a warm band round sunrise and sunset, deep blue at night
        // (0.2.1, gamefixes: flat grey haze) the day's haze a clear soft blue rather than grey; dawn and dusk warm gold-rose
        float hr = 0.53f * dayK + 0.66f * low * (1 - night * 0.7f) + 0.05f * night, hg = 0.64f * dayK + 0.43f * low * (1 - night * 0.7f) + 0.07f * night,
              hb = 0.82f * dayK + 0.33f * low * (1 - night * 0.6f) + 0.15f * night;
        float lift = 1 - 0.55f * night;
        float fogR = clamp01(hr * lift) * 0.9f + 0.03f, fogG = clamp01(hg * lift) * 0.9f + 0.035f, fogB = clamp01(hb * lift) * 0.9f + 0.06f;
        // the county's look (Tropica on the DevMap): the haze is the look's horizon, so the world melts into its own sky
        Look.Key look = Look.at(Look.countyAt(camX, camZ), hour, weather);
        if (sceneGame != null) { fogR = look.horizon()[0] * 0.92f + 0.02f; fogG = look.horizon()[1] * 0.92f + 0.02f; fogB = look.horizon()[2] * 0.92f + 0.03f; }
        // (gamefixes: fog as part of the world, its strength by the hour, never plain white) the mist: heaviest round
        // dawn, when it lies in the low ground, thinning through the morning to a light haze at noon, gathering again
        // at dusk and lying over the night; weather thickens it. The volumetric march tears it into drifting banks near
        // the ground; past the bank the world dissolves into it (and is not drawn at all). Its colour is the sky's own
        // at the horizon, a cool blue-grey by day, gold-grey at dawn, deep blue at night.
        float dawn = (float) Math.exp(-Math.pow((hour - 6.6) / 1.4, 2)), dusk = (float) Math.exp(-Math.pow((hour - 19.4) / 1.3, 2));
        float wfog = weather == null ? 0 : weather.fog;
        // Multiple scattering mutes the sunrise tint in a dense bank.
        float diffuse = .82f*smooth01(wfog);
        float grey = .25f*fogR+.60f*fogG+.15f*fogB;
        fogR+=(grey*.94f-fogR)*diffuse;
        fogG+=(grey-fogG)*diffuse;
        fogB+=(grey*1.09f-fogB)*diffuse;
        // (0.4.6) a sandstorm's ochre, a whiteout's white: the air takes the weather's tint as it thickens
        if (weather != null && (Math.abs(weather.tintR - 1) + Math.abs(weather.tintG - 1) + Math.abs(weather.tintB - 1)) > 0.01f) {
            float k = Math.min(1, weather.fog);
            fogR = clamp01(fogR * (1 + (weather.tintR - 1) * k)); fogG = clamp01(fogG * (1 + (weather.tintG - 1) * k)); fogB = clamp01(fogB * (1 + (weather.tintB - 1) * k));
        }
        if (weather != null && weather.dark > 0) { float k = 1 - 0.55f * weather.dark; fogR *= k; fogG *= k; fogB *= k; }
        // (0.2.1) the noon haze thinner (it washed the near world out), the depth kept by the bank further off
        float mist = 0.0019f + 0.0035f * dawn + 0.0028f * dusk + 0.0045f * night + wfog * 0.012f + wfog * wfog * wfog * 0.03f;
        boolean indoorsScene = sceneGame == null;
        // (0.4.7) under a roof the air of the room, not the weather's: the haze indoors is a fraction of the open air's
        mist *= 1 - INDOOR_MIST_CUT * indoorFill;
        // A nearer complete bank also bounds chunk and prop submission, including dense weather at night.
        // (0.3.7, gamefixes: bring the fog in, a circle round the player, everything past it culled) a ring round the
        // player, nearer than it was - the street and the next house clear, the far side of the town going into it, the
        // world past it not drawn at all - thicker at dawn, dusk, by night and in weather
        // (0.4.6) dense fog, a sandstorm, a whiteout: the bank closes right in (a few dozen metres and the world is gone)
        float bankStart = indoorsScene ? 1e9f : Math.max(FOG_MIN * (1 - 0.6f * wfog * wfog), (FOG_START - 6*dawn - 4*dusk - 8*night - 10*wfog) * (1 - 0.72f * wfog * wfog * wfog)) * reviewFogScale;
        float bankEnd = indoorsScene ? 2e9f : bankStart + (FOG_DEPTH + 6*(1-night)) * reviewFogScale;
        // Keep the second street legible in clear air. Dense weather retains
        // its visibility limit and the same submission cutoff as before.
        if (!indoorsScene && sceneGame.city != null) {
            float clear = (1-wfog)*(1-wfog)*daylight;
            bankStart += 6 * clear;
            bankEnd += 14 * clear;
        }
        fogFar = indoorsScene ? 400 : bankEnd;
        fogNear = indoorsScene ? 300 : bankStart;
        if (sceneGame != null) { fogX = sceneGame.player.x; fogZ = sceneGame.player.z; } else { fogX = camX; fogZ = camZ; }
        // the light itself: golden while the sun is low, moonlit blue at night, white by day
        float tr = 1, tg = 1 - 0.10f * low * (1 - night), tb = 1 - 0.22f * low * (1 - night);
        tr -= 0.18f * night; tg -= 0.08f * night;
        // (0.3.3, gamefixes: interiors were black and crimson by day) a room's daylight: the light that comes in at
        // windows and doors and off the plaster is a soft neutral fill under a roof by day (none at night, when the lamps
        // carry the room), eased in and out as the camera goes under one
        boolean roofedNow = !indoorsScene && sceneGame != null && !sceneGame.vox.sight(camX, camY + 0.2f, camZ, camX, camY + 14, camZ);
        indoorFill += ((roofedNow ? 1 : 0) - indoorFill) * Math.min(1, (float) Math.max(0.001, time - atmosAt) * 2.5f);
        float roomDay = indoorFill * clamp01(daylight) * (1 - 0.6f * (weather == null ? 0 : weather.overcast));
        toSun[0] = sx; toSun[1] = sy; toSun[2] = sz;
        cmd.env(sx, sy, sz, daylight, (float) time, weather==null?0:weather.rain, weather==null?0:weather.wetness, weather==null?0:weather.snowCover, weather==null?0.1f:weather.overcast, weather==null?0:weather.lightning, fogR, fogG, fogB, indoorsScene ? 1f / 300f : mist, bankStart, bankEnd, indoorsScene ? 0 : Math.min(1f, HORIZON_VEIL * (0.08f + 0.92f * smooth01(wfog))) * (1 - INDOOR_MIST_CUT * indoorFill), indoorsScene ? 0 : Math.min(0.98f, SKY_FOG * smooth01((wfog - 0.15f) / 0.75f)), tr * (sceneGame==null?1:sceneGame.timeSystem.tintR), tg * (sceneGame==null?1:sceneGame.timeSystem.tintG), tb * (sceneGame==null?1:sceneGame.timeSystem.tintB), (0.004f + 0.006f * night + wfog * 0.012f) * (sceneGame==null?1:sceneGame.timeSystem.fogScale) + ROOM_DAY * roomDay + ROOM_LAMP * indoorFill, indoorsScene ? Float.NaN : fogX, indoorsScene ? 0 : sceneGame.player.eyeY(), indoorsScene ? 0 : fogZ, (0.05f + 0.03f * low) * (sceneGame == null ? 1f : sceneGame.cfg.bloom),
                0, 0, 0, 0, 0);
        // (0.3.0, gamefixes) the environment preset of the hour, the weather and the roof over the camera: the ambient cube
        // and the grade move with the sky and the fog in one blend
        if (sceneGame != null) {
            // open sea past the map's edge when the county has one: the land is the world's own extent
            boolean sea = Look.county(Look.countyAt(camX, camZ)).sea();
            float wsz = sceneGame.vox == null ? 0 : sceneGame.vox.sizeX(), wsz2 = sceneGame.vox == null ? 0 : sceneGame.vox.sizeZ();
            cmd.sky(look.zenith(), look.horizon(), look.sun(), look.cloudLit(), look.cloudDark(), 1, look.sunStrength(),
                    sea && wsz > 0, rpg.world.Fluids.SEA_LEVEL, new float[]{0, 0, wsz, wsz2}, look.seaShallow(), look.seaDeep());
            // Use the same prevailing wind as foliage and rain, retaining swell in a lull.
            if (sea) cmd.ocean(weather.seaWindX, weather.seaWindZ, 65000, 0.4f, 0.85f, 0.24f,
                    new float[]{1.4f, 0.07f, 0.35f, 4}, 1, 9, null, 0);
        }
        else cmd.sky(look.zenith(), look.horizon(), look.sun(), look.cloudLit(), look.cloudDark(), 0, 1);
        if (sceneGame != null && sceneGame.city != null && !indoorsScene && weather != null) cityClouds(weather);
        atmosphere.apply(cmd, hour, sx, weather, new float[]{fogR, fogG, fogB}, roofedNow, (float) Math.max(0.001, time - atmosAt), sceneGame != null ? look : null);
        atmosAt = time;
        return daylight;
    }

    /** The fog ring by day: where it begins and how deep it is (m from the player); never nearer than FOG_MIN, whatever the weather. */
    // (0.4.9, gamefixes: buildings still seen popping in; a view-distance fog always set, whatever the weather) nearer, and
    // in the data
    static final float FOG_START = rpg.Tuning.f("fog.viewStart", 26), FOG_DEPTH = rpg.Tuning.f("fog.viewDepth", 22), FOG_MIN = rpg.Tuning.f("fog.viewMin", 16);
    /** (0.4.9) How much of the low sky the view fog veils (1: the horizon is the fog's own colour, so what dissolves into it leaves no silhouette). */
    static final float HORIZON_VEIL = rpg.Tuning.f("fog.horizonVeil", 1f);
    /** How much of the room's haze a roof takes away; how much of the sky overhead the thickest weather fog covers. */
    static final float INDOOR_MIST_CUT = rpg.Tuning.f("fog.indoorCut", 0.92f), SKY_FOG = rpg.Tuning.f("fog.skyCover", 0.95f);
    private static float smooth01(float x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }
    /** (0.4.1) How far past the fog bank's far edge the world is still drawn (m): the bank covers the end of the rendering. */
    static final float RENDER_PAST_FOG = rpg.Tuning.f("render.pastFog", 24f);
    /** (0.4.1) The review cameras' fog ring scale (the gallery's high views push the bank back to see a whole town); 1 in play. */
    public static float reviewFogScale = 1;
    private static float clamp01(float v) { return Math.max(0, Math.min(1, v)); }
    /** (0.4.9) How far a chest's lid is up through the opening (the hands take it a moment before it lifts). */
    static float lidRise(float progress) { return smooth01((progress - 0.3f) / 0.6f); }
    /** (0.3.0) The environment presets, and when they were last sent (the blend's clock). */
    public final Atmosphere atmosphere = new Atmosphere();
    private double atmosAt;
    private float indoorFill;
    /** What bounces round a room off its own walls: daylight through the windows, and the bulbs. Without it every ceiling's a coal cellar. */
    public static float ROOM_DAY = rpg.Tuning.f("light.roomDay", .11f), ROOM_LAMP = rpg.Tuning.f("light.roomLamp", .04f);

    private final float[] smoke = new float[32 * 12];

    /** One burning building: middle, top, and how much of it's alight. */
    private static final class Blaze { long id; float x, z, top; int cells; }
    private record Tongue(long id, float x, float y, float z, boolean up) {}
    private final List<Blaze> blazes = new ArrayList<>();
    private final List<Tongue> tongues = new ArrayList<>();
    private List<Snapshots.Chemical> blazeState;
    private double blazeAt;
    static final int TONGUES = 30;
    /** Sorts out what's on fire. Flames come off the faces with air on them; lit in the middle of a solid block they were burning where nobody could see. */
    private void blazes(Rpg g) {
        if (blazeState == g.chemistry.active && g.time < blazeAt) return;
        blazeState = g.chemistry.active; blazeAt = g.time + .5;
        blazes.clear(); tongues.clear();
        List<Snapshots.Chemical> lit = new ArrayList<>();
        for (var c : blazeState) if (rpg.world.FireSafety.uncontrolled(c) && Math.hypot(c.x() - camX, c.z() - camZ) < 110) lit.add(c);
        if (lit.isEmpty()) return;
        for (var c : lit) {
            Blaze in = null;
            for (Blaze b : blazes) if (Math.hypot(b.x - c.x(), b.z - c.z()) < 9) { in = b; break; }
            if (in == null) { if (blazes.size() >= 4) continue; in = new Blaze(); in.id = c.id(); in.x = c.x(); in.z = c.z(); in.top = c.y(); blazes.add(in); }
            in.cells++; in.x += (c.x() - in.x) / in.cells; in.z += (c.z() - in.z) / in.cells; in.top = Math.max(in.top, c.y());
        }
        lit.sort(java.util.Comparator.comparingLong(c -> c.id() * 0x9E3779B97F4A7C15L));   // scattered over the whole fire, and the same ones every frame
        for (float gap = 1.7f; gap > .5f && tongues.size() < TONGUES; gap -= .6f) for (var c : lit) {
            if (tongues.size() >= TONGUES) break;
            int x = (int) Math.floor(c.x()), y = (int) Math.floor(c.y()), z = (int) Math.floor(c.z());
            float fx = x + .5f, fy = y + 1.05f, fz = z + .5f; boolean up = !g.vox.solid(x, y + 1, z);
            if (!up) {
                int best = -1; float near = Float.MAX_VALUE;
                for (int k = 0; k < 4; k++) {
                    int dx = k == 0 ? 1 : k == 1 ? -1 : 0, dz = k == 2 ? 1 : k == 3 ? -1 : 0;
                    if (g.vox.solid(x + dx, y, z + dz)) continue;
                    float d = (float) Math.hypot(x + .5f + dx - camX, z + .5f + dz - camZ);
                    if (d < near) { near = d; best = k; }
                }
                if (best < 0) continue;
                fx += best == 0 ? .62f : best == 1 ? -.62f : 0; fz += best == 2 ? .62f : best == 3 ? -.62f : 0; fy = y + .25f;
            }
            boolean close = false;
            for (Tongue t : tongues) if (t.id() == c.id() || Math.abs(t.x() - fx) < gap && Math.abs(t.y() - fy) < gap && Math.abs(t.z() - fz) < gap) { close = true; break; }
            if (!close) tongues.add(new Tongue(c.id(), fx, fy, fz, up));
        }
    }

    /**
     * Smoke in the air: a soft, billowing volume over every fire, lit from beneath by its glow. The renderer marches the
     * light through them, so a fire's smoke catches the sun and the lamps.
     */
    private void smoke(Rpg g) {
        int n = 0;
        var wind=g.timeSystem.weather;
        float drift=1/(1+(float)Math.hypot(wind.windX,wind.windZ)*.16f);
        float wx=wind.windX*.27f*drift,wz=wind.windZ*.27f*drift;
        for (WorldObject o : g.objects.all()) {
            if (!(o instanceof Fire f) || f.removed || n >= 30 || Math.hypot(f.x-camX,f.z-camZ)>70) continue;
            n = putSmoke(n, f.x+wx*.28f, f.y + 1.3f, f.z+wz*.28f, 0.73f, 1.45f*drift, 0.14f, 0.13f, 0.12f, 0.12f, 0.7f, 0.95f, f.id);
            n = putSmoke(n, f.x+wx, f.y + 2.7f, f.z+wz, 1.23f, 0.58f*drift, 0.21f, 0.20f, 0.19f, 0.0f, 0.9f, 0.9f, f.id + 7);
        }
        // a building on fire puts up one column you can see from the next street: black off the roof, greyer and wider as it goes
        blazes(g);
        for (Blaze b : blazes) {
            float k = Math.min(1, b.cells / 14f);
            for (int i = 0; i < 5 && n < 26; i++) {
                float h = .7f + i * 1.7f + i * i * .32f, grey = .055f + .035f * i;
                n = putSmoke(n, b.x + wx * h * .55f, b.top + h * (.6f + .4f * k), b.z + wz * h * .55f, (.9f + i * .52f) * (.55f + .45f * k), (2.3f - i * .4f) * (.4f + .6f * k), grey, grey * .96f, grey * .92f, i == 0 ? .5f : i == 1 ? .18f : 0, 1.1f, .95f, b.id + i * 13);
            }
        }
        // whatever else is alight - a burning body, a bush, a door - smokes the same way, the camera's nearest first
        int burning = 0;
        for (var chemical : g.chemistry.active) if ((chemical.state() & AstrattoNative.CHEM_BURNING) != 0 && !rpg.world.FireSafety.uncontrolled(chemical) && Math.hypot(chemical.x() - camX, chemical.z() - camZ) < 35 && burning++ < 8) {
            Actor body = g.actor(chemical.id());
            if (body != null) g.chemistry.center(body, burnPosition);
            float x = body == null ? chemical.x() : burnPosition[0], y = body == null ? chemical.y() : burnPosition[1], z = body == null ? chemical.z() : burnPosition[2];
            n = putSmoke(n, x, y + 1.1f, z, 0.75f, 0.45f, 0.26f, 0.25f, 0.24f, 0.1f, 0.8f, 0.95f, chemical.id());
        }
        for(var e:g.wreckage.states.entrySet()) {
            if(n>=32) break;
            float spray=e.getValue().pressure();
            if(spray>0 && g.objects.get(e.getKey()) instanceof Furniture f && Math.hypot(f.x-camX,f.z-camZ)<45)
                n=putSmoke(n,f.x+wx*.35f,f.floor+1.75f*spray,f.z+wz*.35f,.86f,.26f*spray,.82f,.91f,.99f,0,1.6f,.85f,f.id);
        }
        float mist=(1-rpg.ai.Stealth.daylight(g.state.hourOfDay()))*0.6f+g.timeSystem.weather.wetness*0.4f;
        for(var fog:g.timeSystem.fogVolumes)if(mist>0.05f && Math.hypot(fog.x()-camX,fog.z()-camZ)<45)
            n=putSmoke(n,fog.x(),fog.y(),fog.z(),fog.radius(),fog.density()*mist,fog.red(),fog.green(),fog.blue(),0,0.03f,0.4f,71+n);
        for(Actor a:g.actors()) {
            var s=a.smoking;
            if(s==null || s.age<2.2f || s.discarding || Math.hypot(a.x-camX,a.z-camZ)>14) continue;
            if(n>=32) break;
            n=putSmoke(n,a.hand[0],a.hand[1]+.16f,a.hand[2],.17f,.24f,.78f,.81f,.85f,0,.32f,.18f,a.id);
        }
        if (n > 0) cmd.smoke(smoke, n);
        hotMetal(g);
    }

    /**
     * (0.2.1, gamefixes: dual blocks) metal in the heat: an iron block, or the iron half of a two-faced one, glows dull red
     * to orange as the fire beside it heats it - it does not burn, it shows the heat - a thin glowing skin on its metal faces.
     */
    private void hotMetal(Rpg g) {
        int drawn = 0;
        for (var c : g.chemistry.active) {
            if (c.heat() < 0.25f || drawn >= 48 || Math.hypot(c.x() - camX, c.z() - camZ) > 40) continue;
            int bx = (int) Math.floor(c.x()), by = (int) Math.floor(c.y()), bz = (int) Math.floor(c.z());
            int block = g.vox.block(bx, by, bz);
            boolean outerMetal = rpg.world.Blocks.material(rpg.world.Blocks.outerOf(block)) == rpg.world.Blocks.Material.METAL;
            boolean innerMetal = rpg.world.Blocks.dual(block) && rpg.world.Blocks.material(rpg.world.Blocks.innerOf(block)) == rpg.world.Blocks.Material.METAL;
            if (!outerMetal && !innerMetal) continue;
            float k = Math.min(1, (c.heat() - 0.25f) / 1.5f), r = 1.6f + 2.4f * k, gg = 0.25f + 0.9f * k * k, b = 0.05f;
            int in = rpg.world.Blocks.innerDir(block);
            for (int face = 0; face < 4; face++) {
                // the metal faces: every side of an iron block; of a two-faced block, the outside's sides or the inside's one
                boolean innerFace = face == in;
                if (rpg.world.Blocks.dual(block) ? (innerFace ? !innerMetal : !outerMetal) : false) continue;
                int dx = face == 0 ? 1 : face == 1 ? -1 : 0, dz = face == 2 ? 1 : face == 3 ? -1 : 0;
                if (g.vox.opaque(bx + dx, by, bz + dz)) continue;
                m.identity().translate(bx + 0.5f + dx * 0.503f, by + 0.5f, bz + 0.5f + dz * 0.503f).scale(dx != 0 ? 0.004f : 1.0f, 1.0f, dz != 0 ? 0.004f : 1.0f);
                put(box, AstrattoNative.MODEL_NO_SHADOW, r * 0.35f, gg * 0.25f, b, 1.2f + 3.5f * k, 0.45f + 0.4f * k, 0.6f, 0);
                drawn++;
            }
        }
    }


    private int putSmoke(int n, float x, float y, float z, float radius, float density, float r, float gg, float b, float glow, float rise, float swirl, long seed) {
        if (n >= 32) return n;
        float[] v = {x, y, z, radius, density, r, gg, b, glow, rise, swirl, (seed % 97) / 97f};
        System.arraycopy(v, 0, smoke, n * 12, 12);
        return n + 1;
    }

    private String qualitySent = "";
    private float dynScale = 1f;
    private int level;
    private static final float[] LEVELS = {1f, 0.85f, 0.75f, 0.67f, 0.6f, 0.5f};
    private double overT, underT;
    private long lastScaleCheck, lastScaleChange;
    /** (0.4.9) How many times the render scale has changed (the bench reports it). */
    public int scaleChanges;
    private float frameMs = 16;
    static final float SCALE_DOWN_AFTER = rpg.Tuning.f("render.scaleDownAfter", 1.5f), SCALE_UP_AFTER = rpg.Tuning.f("render.scaleUpAfter", 10f), SCALE_COOLDOWN = rpg.Tuning.f("render.scaleCooldown", 12f);

    /** The render scale this frame: fixed (RPG_RENDER_SCALE, or autoScale off), or following the GPU's time. */
    private float scale(Rpg g) {
        float fixed = g.cfg.fixedScale();
        if (fixed > 0) return fixed;
        if (!g.cfg.autoScale) return g.cfg.renderScale;
        long now = System.nanoTime();
        float dt = lastScaleCheck == 0 ? 0 : Math.min(0.1f, (now - lastScaleCheck) / 1e9f);
        lastScaleCheck = now;
        if (last == null || last.gpuMs <= 0) return dynScale;
        float budget = 1000f / Math.max(30, g.cfg.targetFps);
        float gpu = last.gpuMs;
        // (0.4.9) only the GPU's own time is answered by the scale: a frame held up by the game's work (the GPU waiting on
        // it) is no quicker for fewer pixels - it only looked worse, and blurred each time the scale moved
        frameMs += ((dt * 1000) - frameMs) * 0.1f;
        boolean gpuBound = gpu > frameMs * 0.8f;
        if (gpu > budget * 0.9f && gpuBound) { overT += dt; underT = 0; }
        else if (gpu < budget * 0.55f) { underT += dt; overT = 0; }
        else { overT = 0; underT = 0; }
        // a few fixed levels: each change rebuilds the render targets (a stall of its own), so changes are rare - down a
        // level after half a second over the budget, up one only after four seconds with plenty of room
        // the floor: never below 720 lines rendered (at 1440p that is half; at 1080p two-thirds), nor the configured one
        float floor = Math.max(g.cfg.minScale, Math.min(1f, 720f / Math.max(1, lastH)));
        // (0.4.9, gamefixes: the whole world jittery, a blur every few frames) each change rebuilds the targets and the
        // temporal history with them - a raw, jittered frame and then a smear while it settles - so a change waits: down
        // only after a stretch steadily over, up only after a long one well under, and never again within a while of the last
        boolean settled = now - lastScaleChange > SCALE_COOLDOWN * 1e9;
        int was = level;
        if (settled && overT > SCALE_DOWN_AFTER && level < LEVELS.length - 1 && LEVELS[level + 1] >= floor - 1e-3f) { level++; overT = 0; }
        else if (settled && underT > SCALE_UP_AFTER && level > 0 && LEVELS[level - 1] <= g.cfg.renderScale + 1e-3f) { level--; underT = 0; }
        if (level != was) { lastScaleChange = now; scaleChanges++; }
        while (level < LEVELS.length - 1 && LEVELS[level] > g.cfg.renderScale + 1e-3f) level++;
        dynScale = LEVELS[level];
        return dynScale;
    }

    /** The render scale in use (for the interface). */
    public float renderScaleNow() { return dynScale; }

    /**
     * The renderer's quality: the preset, the passes (the lens's when motion blur or depth of field is chosen) and the
     * render scale (below 1 the TAA upscales to the window), sent when any of them changes; and the lens described.
     */
    /** RPG_PASSES_OFF=gtao,ssr,volumetrics,taa,bloom: passes left out, for review captures that isolate one. */
    private static final int PASSES_OFF = passesOff(System.getenv("RPG_PASSES_OFF"));
    private static int passesOff(String names) {
        if (names == null) return 0;
        int off = 0;
        for (String n : names.split(",")) off |= switch (n.trim()) {
            case "gtao" -> AstrattoNative.PASS_GTAO; case "ssr" -> AstrattoNative.PASS_SSR; case "volumetrics" -> AstrattoNative.PASS_VOLUMETRICS;
            case "taa" -> AstrattoNative.PASS_TAA; case "bloom" -> AstrattoNative.PASS_BLOOM; default -> 0;
        };
        return off;
    }
    private void lens(Rpg g) {
        float focus = g.city == null || g.city.story == null ? 0 : g.city.story.stage.focus(); boolean scene = focus > 0;   // Hoodie: a scene picks what's sharp, whatever your settings say
        boolean on = g.cfg.motionBlur || g.cfg.depthOfField || scene;
        int passes = AstrattoNative.PASS_GTAO | AstrattoNative.PASS_SSR | AstrattoNative.PASS_TAA
                | (g.cfg.volumetrics ? AstrattoNative.PASS_VOLUMETRICS : 0) | (g.cfg.bloom > 0.01f ? AstrattoNative.PASS_BLOOM : 0)
                | (g.cfg.motionBlur ? AstrattoNative.PASS_MOTION_BLUR : 0) | (g.cfg.depthOfField || scene ? AstrattoNative.PASS_DEPTH_OF_FIELD : 0);
        passes &= ~PASSES_OFF;
        float scale = scale(g);
        String key = g.cfg.quality + "/" + passes + "/" + scale;
        if (!key.equals(qualitySent)) { cmd.quality(g.cfg.quality, passes, scale); qualitySent = key; }
        if (on) cmd.lens(g.cfg.shutter, focus, scene ? g.city.story.stage.aperture() : g.cfg.aperture, g.cfg.maxBlur);
    }

    /** The game being drawn this frame (for parts drawn from its physics). */
    private Rpg sceneGame;

    public void scene(Rpg g, float dt, double hour) {
        sceneGame = g;
        clock = g.time;
        var gun = g.city.loadout.drawn(); zoomTarget = gun != null && g.controller.aimHeld && !g.player.sheathed ? dark.item.Guns.zoom(gun) : 1;
        // a phone camera's zoom while its viewfinder is up (a bounded field-of-view change, never a move)
        if (g.ui != null && g.ui.screen != null && g.ui.screen.hidesWorldHud()) zoomTarget = Math.max(1, Math.min(4, g.ui.cameraZoom));
        if(clock>=pruneFiguresAt) {
            pruneFiguresAt=clock+2;
            var present=new java.util.HashSet<Long>();for(Actor actor:g.actors())present.add(actor.id);
            shown.keySet().retainAll(present);anim.keySet().retainAll(present);rebuiltAt.keySet().retainAll(present);
            pendingFigure.keySet().retainAll(present);
            shownLook.keySet().retainAll(present);
            var wanted=new java.util.HashSet<Long>(pendingFigure.values());
            building.entrySet().removeIf(entry->{if(wanted.contains(entry.getKey()))return false;entry.getValue().cancel(false);return true;});
        }
        gore = g.gore;
        cmd.world(g.game.world());
        float daylight = environment(g.city == null || g.city.story == null ? hour : g.city.story.stage.hour(hour), g.time);
        var weather=g.timeSystem.weather;
        // plants pressed over where bodies have just walked, springing back (gamefixes: foliage reacts to bodies)
        float[] push=g.foliage.pushBuffer();
        cmd.foliage(weather.windX,weather.windZ,(float)g.time,weather.gust,20,32,weather.snowCover,push,g.foliage.pushers(camX,camZ,push));
        // (0.4.6, gamefixes: rain looked terrible) the precipitation: rain, sleet, snow, hail, sand and drifting snow as
        // world-space layers round the eye (the engine's precipitation pass), stopping on whatever roofs the sky
        precipitation(g, weather);
        lightningBolt(weather);
        // lights: lamps by night, fires, the furnace in flight
        sect(0);
        // the map's only read for lamps once. anything put up or knocked down since says so itself
        for (int[] e : g.lampEdits) {
            lamps.removeIf(l -> (int) l[0] == e[0] && (int) l[1] == e[1] && (int) l[2] == e[2]);
            if (e[3] == Blocks.LAMP || e[3] == Blocks.SOFT_LAMP) lamps.add(new float[]{e[0] + 0.5f, e[1] + 0.5f, e[2] + 0.5f, 0, -1});
        }
        g.lampEdits.clear();
        lampLights(g.vox, daylight >= 0.6f);
        for (var face : dark.world.DevCity.FACADES) {
            float x = face.centerX(), z = face.centerZ();
            if ((camX - x) * face.dz() - (camZ - z) * face.dx() < -0.4f || !inFog(x, z, face.width() * 0.55f)) continue;
            m.identity().translate(x, face.ground(), z).rotateY(face.yaw());
            drawLayers(face.key(), () -> Architecture.build(face));
        }
        windowLights(daylight);
        for (WorldObject o : g.objects.all()) if (o instanceof Fire f) {
            float fl = 0.97f + 0.03f * (float) Math.sin(g.time * 3 + f.id);
            pointLight(f.x, f.y + 0.6f, f.z, 7, 4.5f * fl, 2.2f * fl, 0.6f * fl, 0);
        }
        sect(1);
        smoke(g);
        lens(g);
        chemicalLights(g, dt);
        // (DarkProject) a gun's muzzle flash: a brief hot light at the muzzle
        // (gamefixes: grenade lighting) a blast lights everything round it: a white flash fading through orange
        if (g.city.explosives.blastUntil > g.time) {
            var ex = g.city.explosives;
            float k = (float) ((ex.blastUntil - g.time) / dark.combat.Explosives.BLAST_LIGHT);
            pointLight(ex.blastX, ex.blastY, ex.blastZ, 9 + 7 * k, 12 * k, (4.5f + 4 * k) * k, (0.9f + 2.5f * k * k) * k, AstrattoNative.LIGHT_SHADOW);
        }
        // every muzzle flash and spark still lit, brightest first; the brightest near the camera throws shadows (the
        // shooter's silhouette jumping onto the wall behind is the whole effect)
        float[] lamp = g.ui == null ? null : g.ui.casing.lamp();   // David: his own lamp while the case is open
        if (lamp != null) pointLight(lamp[0], lamp[1], lamp[2], 3.6f, 1.5f * lamp[3], 1.4f * lamp[3], 1.25f * lamp[3], 0);
        g.fx.lights.lit(g.time, camX, camZ, 60, 6, true, (x, y, z, radius, r, gg, b, shadow) -> pointLight(x, y, z, radius, r, gg, b, shadow ? AstrattoNative.LIGHT_SHADOW : 0));
        for (Actor actor : g.actors()) if ((g.chemistry.state(actor.id) & AstrattoNative.CHEM_BURNING) != 0) {
            g.chemistry.center(actor, burnPosition);
            // A bounded real light at the flame, with occlusion, never a lingering source under the last body position.
            pointLight(burnPosition[0],burnPosition[1]+0.15f,burnPosition[2],4,2.8f,1.2f,0.25f,AstrattoNative.LIGHT_SHADOW);
        }
        // (gamefixes: soft grey discs by the campfires at night) the puffs of sprite smoke over fires were the discs - drawn
        // at one grey whatever the hour and drifting at the lens; a fire's smoke is the lit volume over it (smoke()) and
        // nothing else. Ash is lit by what lights the air where it is: the sky, and the fire under it
        float air = 0.07f + 0.93f * daylight, glowR = 0.09f * (1 - daylight), glowG = 0.045f * (1 - daylight), glowB = 0.015f * (1 - daylight);
        int burning = 0;
        for (var chemical : g.chemistry.active) if ((chemical.state() & AstrattoNative.CHEM_BURNING) != 0 && !rpg.world.FireSafety.uncontrolled(chemical) && Math.hypot(chemical.x() - camX, chemical.z() - camZ) < 35 && burning++ < 20) {
            Actor receiver = g.actor(chemical.id());
            if(receiver!=null)g.chemistry.center(receiver,burnPosition);
            float x = receiver == null ? chemical.x() : burnPosition[0], y = receiver == null ? chemical.y() : burnPosition[1], z = receiver == null ? chemical.z() : burnPosition[2];
            // Flame particles follow the moving body emitter on the GPU; smoke drifts in world space.
            if (receiver == null) cmd.emitter(chemical.id(),0,x,y-0.15f,z,0.22f,48,0.1f,0.8f,5.2f,1.7f,0.3f,0,0.8f,0);
            else {
                // it takes a few seconds to go from a sleeve to all of them: legs, middle, shoulders, each its own fire
                float took = (float) Math.max(.35, Math.min(1, receiver.burnSince < 0 ? .35 : .35 + (g.time - receiver.burnSince) * .3));
                for (int k = 0; k < 3; k++)
                    cmd.emitter(chemical.id() + k * 73L, AstrattoNative.EMITTER_ATTACHED_FIRE, x, y - .45f + k * .38f, z, (k == 1 ? .34f : .27f) * (.6f + .4f * took), 44 * took, .2f + .06f * took, .5f, 5.2f, 1.7f, .3f, 0, .95f, 0);
            }
            // (0.3.3, gamefixes: someone on fire looked like popping rocks) a burning body gives off smoke - billows of
            // it, dark and thick off burning cloth, rising and spreading as they go, lit by the sky and the fire under
            // them - and a few embers carried up on the heat that glow and go out. The ash it shed was hard little discs
            // under gravity: they leapt off the body and fell like gravel.
            if (receiver != null) {
                cmd.emitter(chemical.id()+71,1,x,y+0.7f,z,0.28f,7,0.22f,2.6f,0.2f*air+glowR*2,0.19f*air+glowG*2,0.18f*air+glowB*2,0,0.9f,0);
                cmd.emitter(chemical.id()+72,2,x,y+0.25f,z,0.03f,7,0.3f,0.9f,1.0f,0.45f,0.12f,0,1.5f,0);
            }
        }
        blazes(g);
        for (Tongue t : tongues) cmd.emitter(t.id(), 0, t.x(), t.y() + .15f, t.z(), t.up() ? .62f : .46f, 26, t.up() ? .42f : .3f, t.up() ? 1.05f : .8f, 5.4f, 1.75f, .3f, 0, t.up() ? 1.5f : 1.1f, 0);
        for (Blaze b : blazes) {
            float k = Math.min(1, b.cells / 14f), flick = .8f + .13f * (float) Math.sin(g.time * 11 + b.id) + .07f * (float) Math.sin(g.time * 23.7);
            cmd.emitter(b.id + 72, 2, b.x, b.top + .9f, b.z, .045f, 10 + 22 * k, 1.4f, 1.9f, 5f, 1.9f, .35f, 0, 2.6f, 0);
            pointLight(b.x, b.top + 1.4f, b.z, 7 + 8 * k, 6.5f * k * flick, 2.6f * k * flick, .5f * k * flick, 0);
        }
        for (WorldObject object : g.objects.all()) if (object instanceof Fire fire) {
            cmd.emitter(fire.id,0,fire.x,fire.y+0.2f,fire.z,0.2f,28,0.15f,0.85f,5,1.8f,0.3f,0,0.8f,0);
        }
        for (var visual : g.chemistry.visuals) cmd.emitter(visual.id(),visual.kind(),visual.x(),visual.y(),visual.z(),visual.radius(),visual.rate(),0.08f,visual.life(),visual.r(),visual.green(),visual.b(),0,0.8f,0);
        // (0.4.4) only what the renderer takes (one out of range refused the whole frame)
        for(var ripple:g.chemistry.ripples)if(Float.isFinite(ripple.x()+ripple.z()+ripple.radius()+ripple.strength()) && ripple.radius()>0 && ripple.radius()<=rpg.world.Chemistry.RIPPLE_MAX && Math.abs(ripple.strength())<=rpg.world.Chemistry.RIPPLE_STRENGTH)cmd.ripple(ripple.x(),ripple.z(),ripple.radius(),ripple.strength());
        // (0.4.5, gamefixes: flowing water for all water, by itself) the water's motion round the eye - the world's own
        // flow field (rpg.world.FlowField), 128 m square at a metre a cell - sent when the eye has moved on far enough
        // (the renderer keeps it): every river, brook and outflow in sight drifts its own way and churns white below a drop
        {
            var f = g.fluids == null ? null : g.fluids.field;
            var pigment = g.gore == null ? null : g.gore.water;
            int revision = pigment == null ? 0 : pigment.revision;
            int ox=(int)Math.floor(camX/16f)*16-FIELD_N/2,oz=(int)Math.floor(camZ/16f)*16-FIELD_N/2;
            if(ox!=fieldX || oz!=fieldZ || f!=fieldSent || pigment!=pigmentSent || revision!=pigmentRevision){
                fieldX=ox;fieldZ=oz;fieldSent=f;
                pigmentSent=pigment; pigmentRevision=revision;
                for(int z=0;z<FIELD_N;z++)for(int x=0;x<FIELD_N;x++){
                    int at=(z*FIELD_N+x)*4,wx=ox+x,wz=oz+z;
                    float vx=f==null?0:f.vx(wx,wz),vz=f==null?0:f.vz(wx,wz);
                    fieldBytes.put(at,(byte)Math.max(0,Math.min(255,Math.round(128+vx*32))));
                    fieldBytes.put(at+1,(byte)Math.max(0,Math.min(255,Math.round(128+vz*32))));
                    fieldBytes.put(at+2,(byte)(f==null?0:Math.round(f.foam(wx,wz)*255)));
                    fieldBytes.put(at+3,(byte)0);
                }
                boolean dyed = pigment != null && pigment.active();
                if (dyed) pigment.paint(fieldBytes,ox,oz,FIELD_N);
                cmd.waterField(ox,oz,1f,FIELD_N,fieldBytes,dyed);
            }
        }
        // charged water: a cold blue-white light jumping about over the surface (a new place and strength every few
        // frames, never steady), and sparks skittering out across it, fading as the charge spends itself
        for (var c : g.chemistry.charges) {
            float life = (float) Math.max(0, Math.min(1, (c.until() - g.time) / Math.max(0.1, c.until() - c.since())));
            long beat = (long) (g.time * 24);
            for (int k = 0; k < 2; k++) {
                long h = beat * 0x9E3779B97F4A7C15L + k * 0x632BE59BD9B4E019L + (long) (c.since() * 1000);
                h ^= h >>> 29; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 32;
                float ang = (h & 1023) / 1023f * 6.283f, rad = ((h >>> 10) & 1023) / 1023f * c.radius() * 0.8f, flick = 0.35f + ((h >>> 20) & 1023) / 1023f * 0.65f;
                float px = c.x() + (float) Math.cos(ang) * rad, pz = c.z() + (float) Math.sin(ang) * rad;
                float k2 = flick * life * 1.1f;
                pointLight(px, c.y() + 0.12f, pz, c.radius(), 0.45f * k2, 0.75f * k2, 1.5f * k2, 0);
            }
            cmd.emitter((long) (c.since() * 1000) ^ 0x7700000000L, 5, c.x(), c.y() + 0.04f, c.z(), 0.05f, 60 * life, c.radius() * 0.35f, 0.12f, 1.6f, 2.2f, 3.6f, 0, 0.12f, 0);
        }
        sect(2);
        sect(3);
        foliage(g);
        sect(4);
        farms(g);
        fishes(g);
        sect(5);
        fences(g);
        // the animals first (0.3.3): a ridden mount's drawn body is what carries its rider's figure this frame
        if (g.animals != null) for (rpg.animal.Animal an : g.animals.all()) if (an.loaded && (an.alive || an.carcass() && !an.butchered) && an.distTo(camX, camZ) < 70 && inFog(an.x, an.z, FOG_PAD)) animal(an, dt, g.time);
        // characters
        tilt = g.reviewCam != null || g.player == null || g.player.intoxication == null ? 0 : g.player.intoxication.tilt();
        if (g.city != null) for (var bar : g.city.smart.counters.bars) for (var glass : bar.glasses) if (inFog(glass.x, glass.z, 0)) { m.identity().translate(glass.x, glass.y, glass.z); drawItem(glass.def(), 0); }
        if (g.city != null) for (var x : g.city.smart.counters.onCounters()) if (inFog(x.x(), x.z(), 0)) { m.identity().translate(x.x(), x.y(), x.z()); drawItem(x.def(), 0); }
        Actor p = g.player;
        if((g.ui == null || !g.ui.console.invisible) && !(g.city != null && g.city.story != null && g.city.story.stage.editing())) {   // Hoodie: off limits in a scene is not the same as not there
        sect(6);
        shadowProxy(g,p);
        if (p.alive && p.reacting && p.ragdoll != 0 && g.lastBodies.ragdoll(p.ragdoll) != null) {
            ragdoll(g.lastBodies.ragdoll(p.ragdoll), p);
        } else if (p.alive && !(g.city != null && g.city.story != null && g.city.story.invisible()) && (g.controller.through < .55f || g.reviewCam != null)) {   // eye's on the glass: he'd only be lookin' at the inside of his own head
            // (0.2.2) a body asked of Sydney but not in this frame's snapshot yet is still drawn standing - never nothing
            human(p, p.look, dt, p.bedK > 0 ? p.abed : null);
        } else if (g.death.ragdoll != 0) {
            // the player's own body, fallen (gamefixes: the death is watched)
            Snapshots.Ragdoll rd = g.lastBodies.ragdoll(g.death.ragdoll);
            if (rd != null) ragdoll(rd, p);
        }
        }
        for (Npc n : g.npcs) {
            if (g.fitting && inMirror(g.player, n)) continue;
            // (0.3.7) past the fog ring nobody is drawn (they were, every one of them, wherever they were)
            if (!inFog(n.x, n.z, FOG_PAD)) continue;
            // (0.4.2, gamefixes: LOD for what stands near the fog) a figure inside the bank is drawn without its face's
            // small parts - the expression, the eyelids, the hanging hair - which the fog would swallow anyway
            farFigure = Math.hypot(n.x - fogX, n.z - fogZ) > fogNear;
            if (!worthDrawing(g, n)) continue;
            if (n.loaded) shadowProxy(g,n);
            if (n.ragdoll != 0) {
                // a body in Sydney's hands - reeling from a blow, or dead - is drawn as the engine has it
                Snapshots.Ragdoll rd = g.lastBodies.ragdoll(n.ragdoll);
                if (rd != null) { ragdoll(rd, n); continue; }
            }
            if (n.alive && n.loaded) {
                human(n, n.look, dt, sleeping(g, n));
            }
        }
        farFigure = false;
        sect(7);
        for (Actor d : g.dummies) dummy(d, g.time);
        // objects
        // (0.4.4, optimisation: the interiors) what is inside a building - its furniture, chests, stations, doors within -
        // is seen only from close by (through its door and windows, or inside): drawn and lit within a short reach of the
        // eye, not across the whole town to the fog (thousands of pieces behind walls cost every frame)
        float near2 = INTERIOR_DRAW * INTERIOR_DRAW;
        for (WorldObject o : g.objects.all()) {
            if (o.id >= rpg.Ids.CITY_FIXTURES && o.id < rpg.Ids.FIXED_END && !(o instanceof Furniture f && f.kind.failure!=null)) { float dx = o.x - camX, dz = o.z - camZ; if (dx * dx + dz * dz > near2) continue; }
            if (inFog(o.x, o.z, FOG_PAD)) object(g, o, dt);
        }
        sect(8);
        for (CombatSystem.Projectile pr : g.combat.projectiles) projectile(pr);
        chargedWater(g);
        guideCount = 0;
        throwGuide(g);
        // arrows and blades lodged in bodies, where they went in
        // (0.3.8, gamefixes: a javelin stuck in someone hung in the air beside them) drawn from its point back, by where its
        // own model's point is - a javelin's grip is near its middle, not at its butt
        for (Actor a : g.actors()) for (CombatSystem.Stuck st : a.stuck) {
            float[] w = st.world(g, a), dir = {w[3], w[4], w[5]};
            held(st.stack().def, gripBehind(st.stack().def, w, dir), dir, a.yaw, false);
        }
        // clutches being sat: a ring of straw and the eggs in it
        if (g.animals != null) for (var ne : g.animals.nests) {
            if (ne.done) continue;
            m.identity().translate(ne.x, rpg.world.Ground.at(ne.x, ne.z) + 0.04f, ne.z).scale(0.5f, 0.08f, 0.5f); put(box, 0xC8A860, 1, 1f, 0);
            for (int i = 0; i < ne.eggs; i++) { double t = i * 2.4; m.identity().translate(ne.x + (float) Math.cos(t) * 0.12f, rpg.world.Ground.at(ne.x + (float) Math.cos(t) * 0.12f, ne.z + (float) Math.sin(t) * 0.12f) + 0.12f, ne.z + (float) Math.sin(t) * 0.12f).scale(0.07f, 0.09f, 0.07f); put(box, ne.species == Species.DUCK ? 0xD8E0D0 : 0xE8D8BC, 1, 0.6f, 0); }
        }
        flies(g, (float) clock);
        // glass shards: each its own little prism, where its rigid body lies, drawn see-through
        for (rpg.objects.Glass.Shard sh : g.glass.shards) {
            Snapshots.Rigid r = g.lastRigids.body(sh.body);
            if (r == null) continue;
            if (sh.gpu == 0) sh.gpu = upload(sh.mesh);
            r.matrix(m16);
            cmd.model(sh.gpu, AstrattoNative.MODEL_FORWARD, m16, 0.78f, 0.9f, 0.95f, 0.45f, 0, 1, 0.05f, 0);
        }
        if (g.gore != null) { limbs(g); stains(g); }
        sect(9);
        breakableDebris(g);
        furnitureShards(g);
        // the frame's particles and the throw guide's points go in one list (gamefixes: sent apart, the particles replaced
        // the guide whenever anything else was in the air, so the arc vanished in a fight)
        int n = g.fx.pack();
        if (guideCount > 0) {
            if (merged.length < (n + guideCount) * 12) merged = new float[(n + guideCount) * 12];
            System.arraycopy(g.fx.data(), 0, merged, 0, n * 12);
            System.arraycopy(guide, 0, merged, n * 12, guideCount * 12);
            cmd.particles(merged, n + guideCount);
        } else if (n > 0) cmd.particles(g.fx.data(), n);
        sect(10); sectK = -1;
    }

    private int lastH = 1080;
    private boolean firstFrame = true;

    public NativeRenderer.Stats frame(int w, int h) {
        lastH = h;
        flushLights();
        last = r.frame(cmd, w, h);
        // the figure upload cap is a frame's: every frame ends here (the title and the creator never pass through scene)
        uploadsThisFrame = 0;
        if (firstFrame && last != null) {
            System.out.printf("[Load] first rendered frame %.2fs%n", last.cpuMs / 1000);
            firstFrame = false;
        }
        return last;
    }

    // ------------------------------------------------------------------ drawing helpers
    private float[] right(float yaw) { return new float[]{(float) Math.cos(yaw), 0, (float) -Math.sin(yaw)}; }
    private float[] fwd(float yaw) { return new float[]{(float) -Math.sin(yaw), 0, (float) -Math.cos(yaw)}; }

    private static float[] add(float[] a, float[] b, float s) { return new float[]{a[0] + b[0] * s, a[1] + b[1] * s, a[2] + b[2] * s}; }
    private static float[] norm(float[] a) { float l = (float) Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); return l < 1e-6f ? new float[]{0, -1, 0} : new float[]{a[0] / l, a[1] / l, a[2] / l}; }
    private static float[] cross(float[] a, float[] b) { return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }

    /** A box from point a to point b, w wide (across the body) and d deep. */
    private void limb(float[] a, float[] b, float w, float d, float yaw, int rgb, float shade, float rough, float metal) {
        float[] y = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        float len = (float) Math.sqrt(y[0] * y[0] + y[1] * y[1] + y[2] * y[2]);
        if (len < 1e-4f) return;
        y = new float[]{y[0] / len, y[1] / len, y[2] / len};
        float[] rr = right(yaw);
        float dot = rr[0] * y[0] + rr[1] * y[1] + rr[2] * y[2];
        float[] x = {rr[0] - y[0] * dot, rr[1] - y[1] * dot, rr[2] - y[2] * dot};
        if (Math.sqrt(x[0] * x[0] + x[1] * x[1] + x[2] * x[2]) < 0.1f) x = fwd(yaw);
        x = norm(x);
        float[] z = cross(x, y);
        float[] mm = m.m;
        mm[0] = x[0] * w; mm[1] = x[1] * w; mm[2] = x[2] * w; mm[3] = 0;
        mm[4] = y[0] * len; mm[5] = y[1] * len; mm[6] = y[2] * len; mm[7] = 0;
        mm[8] = z[0] * d; mm[9] = z[1] * d; mm[10] = z[2] * d; mm[11] = 0;
        mm[12] = (a[0] + b[0]) / 2; mm[13] = (a[1] + b[1]) / 2; mm[14] = (a[2] + b[2]) / 2; mm[15] = 1;
        put(box, rgb, shade, rough, metal);
    }

    private void shadowProxy(Rpg g, Actor actor) {
        if (actor.distTo(camX,camZ)>24) return;
        long handle=actor==g.player && g.death.active?g.death.ragdoll:actor.ragdoll;
        var body=handle==0?null:g.lastBodies.ragdoll(handle);
        if (body!=null) {
            cmd.shadowBody(body.comX,body.comY-0.25f,body.comZ,actor.radius*1.5f,0.5f);
        } else if (actor instanceof Npc npc && npc.asleep()) {
            cmd.shadowBody(actor.x,actor.y+0.4f,actor.z,actor.radius*1.5f,0.5f);
        } else if (actor.alive) cmd.shadowBody(actor.x,actor.y,actor.z,actor.radius,actor.height*(actor.crouched?Body.CROUCH_HEIGHT:1));
    }

    private static final class FlameLight { long id; float x,y,z,weight; boolean wanted; }
    private final List<FlameLight> flameLights = new ArrayList<>();
    private final List<Snapshots.Chemical> flameCandidates = new ArrayList<>(), flameNeighbors = new ArrayList<>();
    private List<Snapshots.Chemical> flameState;
    private Rpg flameOwner;
    private double nextFlameSelection;
    private float flameCamX, flameCamZ;
    private void chemicalLights(Rpg g, float dt) {
        if (flameOwner!=g) { flameLights.clear();flameState=null;flameOwner=g; }
        // Chemistry changes at four Hz; camera travel can also require a new local selection.
        if (flameState!=g.chemistry.active || g.time>=nextFlameSelection || Math.hypot(camX-flameCamX,camZ-flameCamZ)>2) {
            flameState=g.chemistry.active;nextFlameSelection=g.time+0.25;flameCamX=camX;flameCamZ=camZ;
            flameCandidates.clear();flameNeighbors.clear();
            for (var state : flameState) if ((state.state() & AstrattoNative.CHEM_BURNING) != 0
                    && g.actor(state.id()) == null && Math.hypot(state.x()-camX,state.z()-camZ)<32) flameCandidates.add(state);
            flameCandidates.sort(java.util.Comparator.<Snapshots.Chemical>comparingDouble(source ->
                    Math.hypot(source.x()-camX,source.z()-camZ) - (flameLights.stream().anyMatch(light -> light.id==source.id()) ? 2 : 0)).thenComparingLong(source -> source.id()));
            for (var light:flameLights)light.wanted=false;
            // Keep six stable sources; adjacent burning cells share a source instead of stacking lights.
            for (var source:flameCandidates) {
                if (flameNeighbors.size()>=6)break;
                boolean adjacent=false;
                for (var other:flameNeighbors) if (Math.abs(source.x()-other.x())<2.5f && Math.abs(source.y()-other.y())<2.5f && Math.abs(source.z()-other.z())<2.5f) { adjacent=true;break; }
                if(adjacent)continue;
                flameNeighbors.add(source);
                FlameLight light=flameLights.stream().filter(candidate -> candidate.id==source.id()).findFirst().orElse(null);
                if(light==null && flameLights.size()<8) { light=new FlameLight();light.id=source.id();flameLights.add(light); }
                if(light!=null) { light.wanted=true;light.x=source.x();light.y=source.y();light.z=source.z(); }
            }
        }
        float blend=1-(float)Math.exp(-Math.min(dt,0.1f)*8);
        for(var light:flameLights) {
            light.weight+=((light.wanted?1:0)-light.weight)*blend;
            if(light.weight>0.01f)pointLight(light.x,light.y+0.5f,light.z,3,3*light.weight,1.2f*light.weight,0.2f*light.weight,0);
        }
        flameLights.removeIf(light -> !light.wanted && light.weight<0.01f);
    }

    // ------------------------------------------------------------------ (0.3.2) the kitchen gardens and the orchards
    private final Map<Integer,PlantMesh> fieldMeshes=new HashMap<>();
    private rpg.world.Farming fieldOwner;
    /** The gardens' rows (one mesh a garden, rebuilt when a plot changes stage) and the apples on the trees. */
    private void farms(Rpg g) {
        if (g.farming == null) return;
        if (fieldOwner != g.farming) { for (var e : fieldMeshes.values()) if (e.mesh() != 0) r.release(AstrattoNative.RES_MESH, e.mesh()); fieldMeshes.clear(); fieldOwner = g.farming; }
        for (int f = 0; f < rpg.world.Farming.FIELDS.length; f++) {
            var field = rpg.world.Farming.FIELDS[f];
            if (Math.hypot((field.x0() + field.x1()) / 2f - camX, (field.z0() + field.z1()) / 2f - camZ) > 70) continue;
            PlantMesh cached = fieldMeshes.get(f);
            if (cached == null || cached.version() != g.farming.versions[f]) {
                if (cached != null && cached.mesh() != 0) r.release(AstrattoNative.RES_MESH, cached.mesh());
                cached = new PlantMesh(g.farming.versions[f], upload(FarmModels.field(g.farming, f).vertices()));
                fieldMeshes.put(f, cached);
            }
            if (cached.mesh() == 0) continue;
            float[] o = FarmModels.origin(f);
            m.identity().translate(o[0], o[1], o[2]);
            put(cached.mesh(), AstrattoNative.MODEL_FOLIAGE, 1, 1, 1, 0, 1, 0.9f, 0);
        }
        // apples: a red fruit for each on the tree, hung through the crown where its seed puts it
        for (var t : g.farming.trees) {
            if (t.apples <= 0 || Math.hypot(t.x - camX, t.z - camZ) > 60) continue;
            for (int i = 0; i < t.apples; i++) {
                float[] at = FarmModels.applePlace(t, i);
                m.identity().translate(at[0], at[1], at[2]).scale(0.11f, 0.12f, 0.11f);
                put(box, i % 3 == 0 ? 0xB8261E : i % 3 == 1 ? 0xC8382A : 0xA8301E, 1.05f, 0.55f, 0);
            }
        }
    }

    private record PlantMesh(int version,int mesh) {}


    // ------------------------------------------------------------------ (0.3.5) the fish
    private final java.util.EnumMap<rpg.fishing.FishKind, int[]> fishMesh = new java.util.EnumMap<>(rpg.fishing.FishKind.class);
    private final java.util.EnumMap<rpg.fishing.FishKind, Float> fishHinge = new java.util.EnumMap<>(rpg.fishing.FishKind.class);
    /**
     * The live fish near the eye: each kind's fore-body and tail (FishModels), the body swaying a little against the
     * tail's beat, the tail swung from its hinge by the swim cycle (harder the faster it goes; the whale's flukes beat
     * up and down), a walker of the bed bobbing on its legs, the angler's lure glowing.
     */
    private void fishes(Rpg g) {
        if (g.fishery == null) return;
        for (rpg.fishing.Fish f : g.fishery.live) {
            if (!f.alive) continue;
            float dx = f.x - camX, dz = f.z - camZ;
            if (dx * dx + dz * dz > 48 * 48) continue;
            int[] mesh = fishMesh.computeIfAbsent(f.kind, k -> {
                var parts = FishModels.of(k);
                fishHinge.put(k, parts.hinge());
                return new int[]{upload(parts.body()), parts.tail() == null ? 0 : upload(parts.tail()), parts.glow() == null ? 0 : upload(parts.glow()),
                        k == rpg.fishing.FishKind.SHARK ? upload(FishModels.lowerJaw()) : 0};
            });
            float len = f.length(), sp = f.speed();
            float beat = (float) Math.sin(f.phase), swing = beat * (0.22f + Math.min(0.4f, sp / Math.max(0.2f, len) * 0.12f));
            boolean walker = f.kind.crawler();
            m.identity().translate(f.x, f.y, f.z).rotateY(f.yaw - (walker ? 0 : swing * 0.18f)).rotateX(f.pitch);
            if (walker) m.translate(0, Math.abs(beat) * len * 0.02f, 0);
            m.scale(len, len, len);
            put(mesh[0], AstrattoNative.MODEL_NO_SHADOW, 1, 1, 1, 0, 1, 0.45f, 0.15f);
            if (mesh[2] != 0) { float k = 0.7f + 0.3f * (float) Math.sin(g.time * 2.3 + f.id); int c = f.kind.fin; put(mesh[2], AstrattoNative.MODEL_NO_SHADOW, ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, 2.4f * k, 1, 0.4f, 0); }
            if (mesh[3] != 0) {
                m.translate(0,-.055f,-.35f).rotateX(-f.jaw);
                put(mesh[3], AstrattoNative.MODEL_NO_SHADOW, 1, 1, 1, 0, 1, .45f, .15f);
                m.rotateX(f.jaw).translate(0,.055f,.35f);
            }
            if (mesh[1] != 0) {
                m.translate(0, 0, fishHinge.getOrDefault(f.kind, 0.18f));
                if (f.kind == rpg.fishing.FishKind.WHALE) m.rotateX(swing * 0.8f); else m.rotateY(swing);
                put(mesh[1], AstrattoNative.MODEL_NO_SHADOW, 1, 1, 1, 0, 1, 0.45f, 0.15f);
            }
        }
    }
    private boolean preloading;
    /**
     * (0.3.2, gamefixes: foliage, and anything else we can, loaded before the player spawns) the growth, fences and
     * figures about a point built before the first frame is shown: the plant chunks are made (Foliage.preload) and every
     * mesh for them within sight uploaded at once, rather than one a frame while the player watches them appear.
     */
    /**
     * (0.4.1, gamefixes: the stutter on loading in) the chunks in view about the spawn meshed and lit before the player
     * is shown the world: frames drawn behind the loading screen until the renderer has nothing left to mesh about the
     * eye (or two seconds have gone), so the first seconds of play are not spent catching up.
     */
    public void preloadChunks(Rpg g, float x, float z) { preloadChunks(g, x, z, () -> {}); }
    public void preloadChunks(Rpg g, float x, float z, Runnable pump) {
        int w = width > 0 ? width : 1280, h = height > 0 ? height : 720;
        long until = System.nanoTime() + 20_000_000_000L;
        preparing = true;     // the renderer's loading mode: everything pending meshed at once, the light probes settled
        try {
        float y = rpg.world.Ground.at(x, z) + 1.6f;
        for (int i = 0; i < 240 && System.nanoTime() < until; i++) {
            double a = i * 0.7;
            camera(x, y, z, (float) Math.sin(a), -0.1f, (float) Math.cos(a), w, h, 1 / 60f);
            scene(g, 1 / 60f, g.state.hourOfDay());
            var st = frame(w, h);
            pump.run();
            if (st != null && i > 2 && st.columnsPending == 0) break;
        }
        } finally { preparing = false; }
    }
    /** (0.4.1) Drawing behind the loading screen: the renderer meshes and lights all that is pending in one go. */
    private boolean preparing;

    public void preloadWorld(Rpg g, float x, float z) {
        long t0 = System.nanoTime();
        int chunks = g.foliage.preload(x, z, 3);
        camX = x; camZ = z;
        preloading = true;
        try { foliage(g); for (int i = 0; i < 64; i++) fences(g); } finally { preloading = false; }
        cmd.reset();
        System.out.printf("[Load] growth about the spawn: %d chunks made, %d meshes, %.2fs%n", chunks, plantMeshes.size(), (System.nanoTime() - t0) / 1e9);
    }
    /** (0.4.1) A chunk of growth's meshes, one per height its plants stand at. */
    private record ChunkPlants(int version,int[] meshes,int[] levels){}
    /** (0.4.4) A chunk's plants being put together off the drawing thread. */
    private record PlantJob(int version,java.util.concurrent.Future<float[][]> future,int[] levels){}
    private final Map<Object,PlantJob> plantJobs=new HashMap<>();
    private static final java.util.concurrent.ExecutorService PLANT_POOL=java.util.concurrent.Executors.newSingleThreadExecutor(r0->{Thread t=new Thread(r0,"foliage-meshing");t.setDaemon(true);t.setPriority(Thread.NORM_PRIORITY-1);return t;});
    private final Map<Integer,ChunkPlants> plantMeshes=new HashMap<>();
    private rpg.world.Foliage plantOwner;
    private int plantEpoch;
    private void foliage(Rpg g) {
        if(plantOwner!=g.foliage) {
            for(var entry:plantMeshes.values())for(int mesh:entry.meshes)if(mesh!=0)r.release(AstrattoNative.RES_MESH,mesh);
            plantMeshes.clear();plantOwner=g.foliage;plantEpoch=g.foliage.epoch;
            for(var job:plantJobs.values())job.future.cancel(false);plantJobs.clear();
        } else if(plantEpoch!=g.foliage.epoch) {
            // (0.4.6, gamefixes: running or flying fast, the plants about the player popped out and back) the far chunks the
            // foliage let go of take only their own meshes with them: every mesh was let go of whenever any far chunk was,
            // and everything in sight was built again over the next frames
            plantEpoch=g.foliage.epoch;
            var live=g.foliage.chunks;
            for(var it=plantMeshes.entrySet().iterator();it.hasNext();){var e=it.next();if(!live.containsKey(e.getKey())){for(int mesh:e.getValue().meshes)if(mesh!=0)r.release(AstrattoNative.RES_MESH,mesh);it.remove();}}
            for(var it=plantJobs.entrySet().iterator();it.hasNext();){var e=it.next();if(!live.containsKey(e.getKey())){e.getValue().future.cancel(false);it.remove();}}
        }
        int builds=0;long buildStart=System.nanoTime();
        for(var chunk:g.foliage.chunks.values()) {
            double far=Math.hypot(chunk.x+8-camX,chunk.z+8-camZ);
            if(far>FOLIAGE_REACH)continue;
            ChunkPlants cached=plantMeshes.get(chunk.key);
            // (0.3.2) one new mesh a frame out at the edge; any the camera stands in or beside straight away, so the growth
            // round the player never pops in after they arrive (a changed chunk - a plant burnt - keeps its old mesh a frame)
            // (0.4.4, gamefixes: the stutter) only the chunk underfoot is built at once; the rest within a few milliseconds a
            // frame - walking into new ground built every chunk within 24 m in the same frame (35 ms hitches)
            // (0.4.5, optimisation: the hitch walking into new ground) every chunk in reach has its plants put together off
            // the drawing thread as soon as it is in reach (queuing costs nothing here); what is finished is uploaded within
            // the frame's budget; only a chunk the camera stands in with nothing ready yet (or the load's) is built at once
            if(cached==null || cached.version!=chunk.version) {
                int[] levels=FoliageModels.levels(chunk);
                float[][] verts=null;
                var job=plantJobs.get(chunk.key);
                if(job!=null && job.version!=chunk.version){job.future.cancel(false);plantJobs.remove(chunk.key);job=null;}
                // (0.5.0, gamefixes: massive stuttering - 26 ms walking into new ground) only the load builds a chunk's plants
                // on the drawing thread; in play the ground underfoot is put together off it like the rest and drawn the
                // frame or two after, rather than holding the frame while all its levels are built
                boolean urgent=cached==null && preloading;
                if(job!=null && job.future.isDone() && (urgent || builds++<1 || System.nanoTime()-buildStart<FOLIAGE_BUDGET_NS)){plantJobs.remove(chunk.key);try{verts=job.future.get();levels=job.levels;}catch(Exception ex){verts=null;}}
                else if(urgent && (job==null || preloading)){if(job!=null){job.future.cancel(false);plantJobs.remove(chunk.key);}verts=new float[levels.length][];for(int k=0;k<levels.length;k++)verts[k]=FoliageModels.chunk(chunk,levels[k]);}
                else if(job==null){final var ch=chunk;final int[] lv=levels;plantJobs.put(chunk.key,new PlantJob(chunk.version,PLANT_POOL.submit(()->{float[][] out=new float[lv.length][];for(int k=0;k<lv.length;k++)out[k]=FoliageModels.chunk(ch,lv[k]);return out;}),levels));}
                if(verts!=null){
                    int[] meshes=new int[levels.length];
                    for(int k=0;k<levels.length;k++)meshes[k]=upload(verts[k]);
                    if(cached!=null)for(int old:cached.meshes)if(old!=0)r.release(AstrattoNative.RES_MESH,old);
                    cached=new ChunkPlants(chunk.version,meshes,levels);plantMeshes.put(chunk.key,cached);
                }
            }
            if(cached==null)continue;
            for(int k=0;k<cached.meshes.length;k++){
                if(cached.meshes[k]==0)continue;
                m.identity().translate(chunk.x,cached.levels[k],chunk.z);
                put(cached.meshes[k],AstrattoNative.MODEL_FOLIAGE|AstrattoNative.MODEL_NO_SHADOW,1,1,1,0,1,0.95f,0);
            }
        }
    }

    // ------------------------------------------------------------------ the weather's precipitation (0.4.6)
    private final float[] precipLayers = new float[8 * 20];
    private int precipCount;
    /** One layer of precipitation from the data's settings for its kind, at a strength (0..1); none below a trace. */
    private void precipLayer(rpg.world.WeatherSystem ws, String which, int kind, float strength, float salt, float lengthBoost) {
        if (strength < 0.015f || precipCount >= 8) return;
        var d = ws.render(which);
        java.util.function.BiFunction<String, Float, Float> f = (k, def) -> d.get(k) instanceof Number n ? n.floatValue() : def;
        java.util.List<?> col = d.get("color") instanceof java.util.List<?> l ? l : java.util.List.of(1, 1, 1);
        int at = precipCount * 20;
        float preset = cfgPrecip();
        float[] o = precipLayers;
        o[at] = kind;
        o[at + 1] = Math.max(1, Math.round(f.apply("instances", 8000f) * Math.min(1.4f, strength) * preset));
        o[at + 2] = f.apply("fall", 8f);
        o[at + 3] = f.apply("size", 0.02f);
        o[at + 4] = f.apply("length", 0.4f) + f.apply("lengthRain", 0f) * lengthBoost;
        o[at + 5] = f.apply("tile", 32f);
        o[at + 6] = f.apply("tall", 24f);
        o[at + 7] = f.apply("low", 0f);
        o[at + 8] = f.apply("high", 0f);
        o[at + 9] = 1f;
        if (kind == 0) {
            // Rain has no ground band. Its spare coordinates carry integrated wind drift.
            var weather = sceneGame.timeSystem.weather;
            o[at + 7] = (float) (weather.driftX % o[at + 5]);
            o[at + 8] = (float) (weather.driftZ % o[at + 5]);
        }
        o[at + 10] = f.apply("turbulence", 0f);
        o[at + 11] = d.containsKey("high") ? 1 : 0;
        o[at + 12] = salt;
        for (int k = 0; k < 3; k++) o[at + 13 + k] = col.size() > k && col.get(k) instanceof Number n ? n.floatValue() : 1;
        o[at + 16] = f.apply("alpha", 0.5f) * Math.min(1, 0.45f + strength * 0.75f);
        o[at + 17] = o[at + 18] = o[at + 19] = 0;
        precipCount++;
    }
    /** The share of the precipitation's particles the quality preset affords (low: half). */
    private float cfgPrecip() { int q = sceneGame == null ? 2 : sceneGame.cfg.quality; return q <= 0 ? 0.5f : q == 1 ? 0.75f : 1f; }
    /**
     * (0.4.7, gamefixes: every weather polished) The last bolt of lightning, while it lasts: its channel and forks drawn
     * as one jagged, unbroken line of white-hot light from the cloud to the ground (it was a string of separate glowing
     * beads), broad enough at a distance to be seen, blazing with each pulse of the flash and fading after it.
     */
    private void lightningBolt(astratto.weather.Weather w) {
        if (w.boltPoints < 2 || w.boltAge > BOLT_LIFE) return;
        float fade = 1 - w.boltAge / BOLT_LIFE, pulse = Math.max(w.lightning, 0.25f) * fade;
        float[] p = w.bolt, a = new float[3], b = new float[3];
        for (int i = 1; i < w.boltPoints; i++) {
            a[0] = p[i * 3 - 3]; a[1] = p[i * 3 - 2]; a[2] = p[i * 3 - 1];
            b[0] = p[i * 3]; b[1] = p[i * 3 + 1]; b[2] = p[i * 3 + 2];
            float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
            if (dx * dx + dy * dy + dz * dz > 64) continue;   // one channel's end to the next fork's start: not joined
            float far = (float) Math.hypot(a[0] - camX, a[2] - camZ);
            float width = Math.max(0.08f, far * 0.0022f) * (i < w.boltPoints * 0.75f ? 1 : 0.6f);
            beam(a, b, width, 1.2f, 1.3f, 1.6f, 40 * pulse);
        }
    }
    private static final float BOLT_LIFE = 0.32f;

    private final byte[] skyField = new byte[8 * 16];
    /** Andrew's island clouds over DevCity. One sky for the whole town: it's five hundred metres, not a county. */
    private void cityClouds(astratto.weather.Weather w) {
        // never a bald sky: a nice day still has a few of them going over
        float[] v = {.3f + .7f * w.overcast, Math.max(w.rain, w.snow), w.fog, w.wetness, 0, 0, w.storm, (float) Math.hypot(w.windX, w.windZ) / 20};
        for (int i = 0; i < 16; i++) for (int k = 0; k < 8; k++) skyField[(k < 4 ? 0 : 64) + i * 4 + k % 4] = (byte) Math.round(clamp01(v[k]) * 255);
        float x = sceneGame.vox.sizeX(), z = sceneGame.vox.sizeZ();
        cmd.climate(4, 4, 0, 0, x, z, 170, (float) (w.driftX % 16384), (float) (w.driftZ % 16384), 0, skyField, 0, 0, 0, 0, null);
    }

    private void precipitation(Rpg g, astratto.weather.Weather w) {
        precipCount = 0;
        var ws = g.weatherSystem;
        if (ws == null) return;
        // (0.4.8) never rain and snow together (the engine lets one stop before the other starts); sleet is rain with ice
        precipLayer(ws, "rain", 0, w.rain, 1, w.rain);
        precipLayer(ws, "snow", 1, w.snow, 2, 0);
        precipLayer(ws, "hail", 2, w.hail, 3, 0);
        precipLayer(ws, "sand", 3, w.sand, 4, 0);
        precipLayer(ws, "drift", 3, w.drift, 5, 0);
        precipLayer(ws, "splash", 4, Math.min(1, w.rain + w.hail * 0.8f), 6, 0);
        if (precipCount > 0) cmd.precip(w.windX, w.windZ, (float) (g.time % 4096), 1f, precipLayers, precipCount);
    }

    // ------------------------------------------------------------------ fences (gamefixes: a model, not a block)
    private record FenceMesh(long hash, int[] meshes, Props.Layer[] info) {}
    private final Map<Integer, FenceMesh> fenceMeshes = new HashMap<>();
    private final Map<Integer, Double> fenceChecked = new HashMap<>();
    private int fenceWorld = -1;

    /** What borders a fence cell, for its model: 4 lamp, 3 fence, 2 a wall (anything solid to butt a rail against), 0 open. */
    private static int fenceSide(Rpg g, int x, int y, int z) {
        int b = g.vox.block(x, y, z);
        if (b == Blocks.LAMP) return 4;
        if (b == rpg.world.Blocks.FENCE) return 3;
        return g.vox.solid(x, y, z) && !rpg.world.Blocks.isLeaves(b) && !rpg.world.Blocks.glass(b) ? 2 : 0;
    }

    /** Each nearby column's fences: rebuilt when the fence cells in it change (each column checked about once a second). */
    private void fences(Rpg g) {
        if (fenceWorld != System.identityHashCode(g.vox)) {
            for (var f : fenceMeshes.values()) for (int id : f.meshes()) if (id != 0) r.release(AstrattoNative.RES_MESH, id);
            fenceMeshes.clear(); fenceChecked.clear(); fenceWorld = System.identityHashCode(g.vox);
        }
        int[] built = {0};
        // the lamp posts, rails and fences stand on the street: the chunks about the eye
        int c0 = Math.max(0, (int) Math.floor((camX - 80) / 16)), c1 = (int) Math.floor((camX + 80) / 16), d0 = Math.max(0, (int) Math.floor((camZ - 80) / 16)), d1 = (int) Math.floor((camZ + 80) / 16);
        for (int cx = c0; cx <= c1; cx++) for (int cz = d0; cz <= d1; cz++) fenceChunk(g, cx, cz, Places.FLOOR - 1, Places.FLOOR + 4, cx + cz * 64, built);
    }

    /** One chunk's fences: remade when what stands there has changed (checked once a second, two chunks a frame), drawn. */
    private void fenceChunk(Rpg g, int cx, int cz, int y0, int y1, int key, int[] built) {
        if (Math.hypot(cx * 16 + 8 - camX, cz * 16 + 8 - camZ) > 80) return;
        FenceMesh fm = fenceMeshes.get(key);
        if ((fm == null || clock - fenceChecked.getOrDefault(key, -99.0) > 1) && built[0] < 2) {
            fenceChecked.put(key, clock);
            long hash = 1469598103934665603L;
            for (int x = cx * 16; x < cx * 16 + 16; x++) for (int z = cz * 16; z < cz * 16 + 16; z++) for (int y = y0; y <= y1; y++)
                if (g.vox.block(x, y, z) == rpg.world.Blocks.FENCE) hash = (hash ^ (x * 131071L + z * 8191L + y + (long) (g.chemistry.fenceChar(x, y, z) * 8) * 1000003L)) * 1099511628211L;
            if (fm == null || fm.hash() != hash) {
                built[0]++;
                if (fm != null) for (int id : fm.meshes()) if (id != 0) r.release(AstrattoNative.RES_MESH, id);
                Props.Layer[] ls = Props.fences(cx * 16, cz * 16, y0, y1, (x, y, z) -> fenceSide(g, x, y, z), g.chemistry::fenceChar);
                int[] ids = new int[ls.length];
                for (int i = 0; i < ls.length; i++) { Meshes.Boxes b = ls[i].boxes(); ids[i] = b.count() == 0 ? 0 : r.mesh(b.vertices(), b.count()); }
                fm = new FenceMesh(hash, ids, ls);
                fenceMeshes.put(key, fm);
            }
        }
        if (fm == null) return;
        m.identity().translate(cx * 16, y0, cz * 16);
        for (int i = 0; i < fm.meshes().length; i++) if (fm.meshes()[i] != 0) put(fm.meshes()[i], 0, 1, 1, 1, fm.info()[i].emissive(), 1, fm.info()[i].rough(), fm.info()[i].metal());
    }

    /**
     * (0.5.1, Flies) the flies over a body left lying: tiny dark specks, each darting on its own quick looping path
     * round the body (several crossing loops, so no two take the same track), more of them the longer it has lain.
     */
    private void flies(Rpg g, float t) {
        if (g.flies == null) return;
        for (float[] sw : g.flies.near) {
            int n = 3 + Math.round(sw[3] * 9);
            for (int i = 0; i < n; i++) {
                float ph = sw[4] * 40 + i * 2.39f, w = 2.6f + 1.9f * ((i * 0.618f + sw[4]) % 1f), r = 0.22f + 0.3f * ((i * 0.37f + sw[4] * 3) % 1f);
                float a = t * w + ph;
                float x = sw[0] + (float) (Math.cos(a) * r + 0.06 * Math.sin(t * 17 + i * 3.1));
                float z = sw[2] + (float) (Math.sin(a * 1.31f) * r * 0.85f + 0.06 * Math.cos(t * 19 + i * 1.7));
                float y = sw[1] + 0.14f + 0.4f * (float) (0.5 + 0.5 * Math.sin(a * 0.73f + i)) + 0.04f * (float) Math.sin(t * 23 + i);
                if (!inFog(x, z, 0) || Math.hypot(x - camX, z - camZ) > 22) continue;
                m.identity().translate(x, y, z).rotateY(a).scale(0.04f, 0.024f, 0.028f);
                put(box, AstrattoNative.MODEL_NO_SHADOW, 0.06f, 0.06f, 0.055f, 0, 1, 0.5f, 0);
            }
        }
    }

    private void put(int mesh, int rgb, float shade, float rough, float metal) {
        put(mesh, 0, ((rgb >> 16) & 255) / 255f * shade, ((rgb >> 8) & 255) / 255f * shade, (rgb & 255) / 255f * shade, 0, 1, rough, metal);
    }

    private void put(int mesh, int flags, float r, float g, float b, float emissive, float light, float rough, float metal) {
        if (mesh == 0) return;
        System.arraycopy(m.m, 0, m16, 0, 16);
        cmd.model(mesh, flags, m16, r*charTint, g*charTint, b*charTint, 1, emissive, light, rough, metal);
    }

    /** How much bigger than a person's grip what a hand holds is drawn (a brute's club is a brute's size). */
    private float heldScale = 1;

    /** A held item: its own mesh, from the grip along a direction, flat across the body's right (or facing forward). */
    /**
     * Where to hold a shot so that its point lies on {@code tip}: an arrow or bolt is drawn from its tail; anything else
     * from its own model's grip, which is as far behind the point as the model says.
     */
    private float[] gripBehind(ItemDef d, float[] tip, float[] dir) {
        float back;
        if (d.family == Family.ARROW || d.family == Family.BOLT) back = CombatSystem.ammoLength(d);
        else { ItemModels.Model md = ItemModels.of(d); back = (itemBounds(md)[4] - md.gy()) * ItemModels.VOX; }
        return new float[]{tip[0] - dir[0] * back, tip[1] - dir[1] * back, tip[2] - dir[2] * back};
    }

    /** The phone in the hand: a slim slab in the device's body colour with a lit screen facing the holder. */
    private final Mat4 propBase=new Mat4();
    private void detail(float x,float y,float z,float w,float h,float d,int color) {
        m.set(propBase).translate(x,y,z).scale(w,h,d);
        put(box,color,1,.65f,0);
    }

    /** Thirty-five pounds of steel with two handles. On his back, or in both hands and on its way through your door. */
    private void ramProp(Actor a, Body b) {
        float t = a.entry == Actor.Entry.RAM ? a.entryT(clock) : -1, in = t < 0 ? 0 : Rig.ramHeld(t);
        float[] tm = rig.seg[Seg.TORSO.ordinal()];
        float[] at = world(Rig.point(tm, 0, b.torso[1] * .5f, b.torso[2] * b.depth / 2f + 2.3f)), up = worldDir(dirIn(tm, new float[]{.42f, .9f, 0})), out = worldDir(dirIn(tm, new float[]{0, 0, 1}));
        if (in > 0) {
            float[] r = world(rig.hand[0]), l = world(rig.hand[1]);
            float dx = l[0] - r[0], dy = l[1] - r[1], dz = l[2] - r[2], len = Math.max(.01f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
            float[] side = worldDir(dirIn(tm, new float[]{1, 0, 0}));
            float swing = (float) Math.sin(Math.PI * in) * .22f;   // round the outside of him, not through him
            for (int i = 0; i < 3; i++) {
                float mid = (r[i] + l[i]) * .5f - (i == 1 ? .085f : 0);
                at[i] += (mid - at[i]) * in + side[i] * swing;
                up[i] += ((i == 0 ? dx : i == 1 ? dy * .3f : dz) / len - up[i]) * in;
                out[i] += ((i == 1 ? 1 : 0) - out[i]) * in;
            }
            float ul = Math.max(.01f, (float) Math.sqrt(up[0] * up[0] + up[1] * up[1] + up[2] * up[2]));
            for (int i = 0; i < 3; i++) up[i] /= ul;
        }
        propBase.frame(at, up, out);
        detail(0, 0, 0, .125f, .62f, .125f, 0x24262A);
        detail(0, .335f, 0, .165f, .06f, .165f, 0x3A3D42);
        detail(0, -.315f, 0, .14f, .03f, .14f, 0x3A3D42);
        detail(0, .21f, 0, .131f, .035f, .131f, 0xC7A62B);
        for (int s = -1; s <= 1; s += 2) { detail(0, s * .2f, .085f, .024f, .024f, .06f, 0x55595F); }
        detail(0, 0, .115f, .026f, .43f, .026f, 0x15161A);
        for (int i = 0; i < 3; i++) a.ramNose[i] = at[i] + up[i] * .365f;
    }

    private void paperProp(Npc n,float[] r,float[] l,float yaw) {
        boolean map=n.leisure==Npc.Leisure.MAP;
        float half=map?.24f:.17f;
        for(int sign:new int[]{-1,1}) {
            float turn=map?.12f:.34f;
            propBase.identity().translate((r[0]+l[0])*.5f,(r[1]+l[1])*.5f+.045f,(r[2]+l[2])*.5f)
                    .rotateY(yaw).rotateX(.66f).rotateY(-sign*turn);
            detail(sign*half/2,0,0,half,.235f,.018f,map?0xECE4C4:0x733D31);
            detail(sign*half/2,0,.014f,half-.012f,.215f,.015f,0xF7EBD2);
            if(map) {
                detail(sign*.13f,0,.025f,.038f,.20f,.004f,0x539BB7);
                detail(sign*.062f,.032f,.026f,.067f,.074f,.005f,0x86AB6B);
                detail(sign*.12f,-.04f,.03f,.22f,.012f,.004f,0xD97543);
            } else {
                for(int i=0;i<5;i++) detail(sign*.085f,.068f-i*.028f,.024f,.107f,.007f,.003f,0x77695B);
                detail(sign*.085f,.035f,-.012f,.09f,.053f,.005f,0xD8AB61);
            }
        }
    }

    private void smokingProp(Actor a,int k,float[] grip,float yaw) {
        var s=a.smoking;
        float t=s.age;
        propBase.identity().translate(grip[0],grip[1],grip[2]).rotateY(yaw);
        if(k==1) {
            if(t<1.13f && !s.discarding) {
                m.set(propBase).scale(1.32f,1.32f,1.32f);
                drawItem(s.pack,0);
                for(int i=0;i<Math.min(3,s.left);i++)
                    detail((i-1)*.036f,.138f,0,.018f,.045f,.018f,0xD4A066);
            } else if(t<2.17f && !s.discarding) {
                detail(0,.038f,0,.047f,.108f,.035f,0x445665);
                detail(0,.095f,0,.05f,.024f,.037f,0xBDBFB8);
                if(t>1.52f) detail(0,.135f,0,.021f,.046f+.012f*(float)Math.sin(t*47),.019f,0xFFAD25);
            }
            return;
        }
        if(t<.52f) return;
        float fly=Math.max(0,s.throwTime-.32f);
        float lift=Math.clamp((t-.55f)*1.8f,0,1);
        propBase.translate(.32f*fly,.065f+fly*(.9f-4.905f*fly),-.085f*lift-1.8f*fly)
                .rotateX(-1.44f*lift+fly*12);
        float len=.137f-.095f*s.inhaled/dark.life.Smoking.BURN;
        detail(0,.008f,0,.019f,.046f,.019f,s.rolled?0xE6D3B0:0xBD783E);
        detail(0,.031f+len*.5f,0,.017f,len,.017f,0xF0EFE4);
        if(t>1.68f) detail(0,.032f+len,0,.019f,.014f,.019f,s.pulling?0xFF5B18:0x995235);
    }

    private void phoneProp(Actor a, float[] grip, float[] dir, float yaw) {
        // The receiver rests against the cheek, inside the palm. Keep the screen facing
        // the reader in browsing mode and rotate its plane along the jaw for calls.
        float[] side = right(a.phoneEar ? a.aimYaw : yaw);
        float[] front = fwd(a.phoneEar ? a.aimYaw : yaw);
        float[] at = a.phoneEar ? add(add(grip, side, -.077f), front, .05f) : grip;
        m.frame(at, dir, a.phoneEar ? front : side);
        float ps = heldScale * 1.45f;   // read at the figures' blocky scale (a true-size slab vanishes in the hand)
        m.scale(ps, ps, ps);
        int body = mesh("phone:body", () -> { Meshes.Boxes b = new Meshes.Boxes(); b.add(0, 0.05f, 0, 0.072f, 0.15f, 0.009f); return b; });
        int glass = mesh("phone:screen", () -> { Meshes.Boxes b = new Meshes.Boxes(); b.add(0, 0.05f, 0.0048f, 0.064f, 0.136f, 0.0015f); b.add(0, 0.05f, -0.0048f, 0.064f, 0.136f, 0.0015f); return b; });
        if (a.phoneFlip) {
            // two slabs and a hinge, bent the way it sits in a hand
            put(mesh("phone:flip", () -> {
                Meshes.Boxes b = new Meshes.Boxes();
                b.rgb(0, .012f, 0, .062f, .098f, .012f, 0x5D646D); b.rgb(0, .064f, -.001f, .064f, .013f, .014f, 0xB9BFC7); b.rgb(0, -.034f, -.001f, .062f, .014f, .017f, 0x3D434A);
                b.rgb(0, .118f, -.002f, .062f, .096f, .007f, 0x50565E);
                for (int s : new int[]{-1, 1}) b.rgb(0, .014f, s * .0063f, .052f, .072f, .001f, 0x3C6C94);
                b.rgb(0, .118f, .0018f, .054f, .084f, .001f, 0x0C0F13); b.rgb(0, .118f, -.0058f, .03f, .03f, .001f, 0x16324F);
                return b;
            }), 0xFFFFFF, 1, .3f, .7f);
            if (!a.phoneEar) put(mesh("phone:flipscreen", () -> { Meshes.Boxes b = new Meshes.Boxes(); b.add(0, .12f, .0026f, .043f, .058f, .001f); return b; }), 0x7FB8EA, .7f, .75f, 1f, 0.9f, 1, 0.1f, 0);
            return;
        }
        put(body, a.phoneShell, 1, 0.35f, 0.5f);
        if (a.phoneEar) {
            int rim = mesh("phone:rim", () -> {
                Meshes.Boxes b = new Meshes.Boxes();
                b.rgb(0,.05f,0,.074f,.152f,.006f,0x9399a4);
                for (int s : new int[]{-1,1}) {
                    b.rgb(0,.106f,s*.005f,.047f,.023f,.003f,0x10141b);
                    for (int i : new int[]{-1,1}) b.rgb(.011f*i,.106f,s*.007f,.013f,.013f,.003f,0x405266);
                }
                return b;
            });
            put(rim, 0xffffff, 1, .27f, .48f);
        } else put(glass, 0, 0.55f, 0.75f, 1f, 0.9f, 1, 0.1f, 0);
    }

    private void held(ItemDef d, float[] grip, float[] dir, float yaw, boolean flatToFace) {
        if (d == null) return;
        float[] ref = flatToFace ? fwd(yaw) : right(yaw);
        m.frame(grip, dir, ref);
        if (heldScale != 1) m.scale(heldScale, heldScale, heldScale);
        if (d.family == Family.ARROW || d.family == Family.BOLT) {
            // a nocked arrow is one arrow, not the bundle the inventory holds
            int mesh = mesh("arrow:" + d.color + ":" + d.family, () -> Meshes.arrow(d.color, d.family == Family.BOLT));
            put(mesh, 0xFFFFFF, 1, 0.6f, 0.1f);
            return;
        }
        drawItem(d, 0);
    }

    /**
     * (0.3.0, gamefixes) A torch's flame: a real light at its head - warm, flickering, the player's casting shadows - and
     * the fire itself rising off the rags; while it is being lit, sparks struck at the head and a first small flame.
     */
    private void torchFlame(Actor a, float[] grip, float[] dir) {
        float hx = grip[0] + dir[0] * 0.58f, hy = grip[1] + dir[1] * 0.58f, hz = grip[2] + dir[2] * 0.58f;
        float lighting = a.torchLighting(clock);
        if (!a.torchLit && lighting < 0) return;
        if (!a.torchLit) {
            // striking a light: a spark now and then, and the rags catching over the last third
            if (lighting > 0.25f && ((long) (clock * 30) + a.id) % 7 == 0 && sceneGame != null) sceneGame.fx.trail(hx, hy, hz, 3.5f, 2.4f, 0.8f);
            if (lighting > 0.66f) {
                float k = (lighting - 0.66f) / 0.34f;
                pointLight(hx, hy + 0.1f, hz, 3 + 5 * k, 3.2f * k, 1.7f * k, 0.5f * k, 0);
                cmd.emitter(a.id ^ 0x70C40000L, AstrattoNative.EMITTER_ATTACHED_FIRE, hx, hy + 0.02f, hz, 0.04f, 12 * k, 0.04f, 0.28f, 5, 1.8f, 0.3f, 0, 0.45f, 0);
            }
            return;
        }
        // a flame's flicker: two slow waves and a fast one, never steady, never strobing
        double t = clock + a.id * 0.37;
        float flick = 0.86f + 0.08f * (float) Math.sin(t * 7.1) + 0.05f * (float) Math.sin(t * 13.7 + 1.3) + 0.03f * (float) Math.sin(t * 29.3);
        // (0.4.3) through the eyes the bearer's own head and shoulders would shadow the whole of the ground before them
        int flags = sceneGame != null && a == sceneGame.player  ? AstrattoNative.LIGHT_SHADOW : 0;
        // (a little above the flame, so the bearer's own face is lit warmly, not burnt out)
        pointLight(hx, hy + 0.3f, hz, 9.5f, 2.9f * flick, 1.65f * flick, 0.55f * flick, flags);
        // (attached: the flame rides the torch head - free particles were left hanging in the air behind a walking bearer)
        cmd.emitter(a.id ^ 0x70C40000L, AstrattoNative.EMITTER_ATTACHED_FIRE, hx, hy + 0.02f, hz, 0.06f, 30, 0.05f, 0.32f, 5, 1.8f, 0.3f, 0, 0.55f, 0);
    }

    /** (0.2.2) What is equipped but put away, where it rides on the body (Rig.sheathPlace). */
    private void sheathedItems(Actor a, Body b, boolean mainAway, boolean offAway) {
        float[] tm = rig.seg[Seg.TORSO.ordinal()];
        boolean pack = a.eq.def(Slot.BACK) != null || a.eq.def(Slot.DUFFEL) != null, cape = a.eq.def(Slot.CAPE) != null;
        ItemDef main = mainAway ? a.main() : null, off = offAway ? a.off() : null;
        for (int k = 0; k < 2; k++) {
            ItemDef d = k == 0 ? main : off;
            if (d == null) continue;
            float[][] pl = Rig.sheathPlace(d, k == 0, b, pack, cape);
            float[] grip = world(Rig.point(tm, pl[0][0], pl[0][1], pl[0][2]));
            float[] dir = worldDir(dirIn(tm, pl[1])), side = worldDir(dirIn(tm, pl[2]));
            if (d.family == Family.BOW) { bowAt(d, grip, dir, side); continue; }
            m.frame(grip, dir, side);
            if (heldScale != 1) m.scale(heldScale, heldScale, heldScale);
            drawItem(d, 0);
        }
    }
    /** (DarkProject) Items carried but not equipped that still show on the body: the game layer names them (long guns slung on the back). */
    public static java.util.function.Function<Actor, java.util.List<ItemDef>> slungItems;
    /** (DarkProject) How an individual gun in a hand looks (its attachments and finish): the game layer's look for the stack. */
    public static java.util.function.Function<rpg.item.ItemStack, ItemDef> gunLook;
    /** (DarkProject) Each slung long gun across the back (as a put-away crossbow rides), side by side; a gun already shown put away keeps its place. */
    private void slung(Actor a, Body b, boolean backTaken) {
        java.util.List<ItemDef> items = slungItems.apply(a);
        if (items == null || items.isEmpty()) return;
        float[] tm = rig.seg[Seg.TORSO.ordinal()];
        boolean pack = a.eq.def(Slot.BACK) != null || a.eq.def(Slot.DUFFEL) != null, cape = a.eq.def(Slot.CAPE) != null;
        int k = backTaken ? 1 : 0;
        for (ItemDef d : items) {
            float[][] pl = Rig.sheathPlace(d, true, b, pack, cape);
            // the second gun crosses the first (the other diagonal), just behind it
            float[] grip = world(Rig.point(tm, pl[0][0], pl[0][1], pl[0][2] + 0.45f * k));
            float[] up = k == 0 ? pl[1] : new float[]{-pl[1][0], pl[1][1], pl[1][2]};
            float[] dir = worldDir(dirIn(tm, up)), side = worldDir(dirIn(tm, pl[2]));
            m.frame(grip, dir, side);
            if (heldScale != 1) m.scale(heldScale, heldScale, heldScale);
            drawItem(d, 0);
            if (++k >= 3) break;
        }
    }
    private static float[] dirIn(float[] tm, float[] d) {
        return new float[]{tm[0] * d[0] + tm[4] * d[1] + tm[8] * d[2], tm[1] * d[0] + tm[5] * d[1] + tm[9] * d[2], tm[2] * d[0] + tm[6] * d[1] + tm[10] * d[2]};
    }

    /** Held bows share the inventory geometry; the string joins the limb tips to the actual drawing hand. */
    private void heldBow(ItemDef d, float[] grip, float[] dir, float yaw, float draw, float[] drawingHand) {
        int[] meshes = itemMeshes.computeIfAbsent(d.id + ":limbs", key -> {
            float[][] vertices = VoxMesh.build(HiResItems.bow(d, false));
            return new int[]{upload(vertices[0]), upload(vertices[1])};
        });
        m.frame(grip, dir, fwd(yaw + (float) Math.PI));
        float[] top = bowPoint(7, 38, 0), bottom = bowPoint(7, -38, 0);
        float[] nock = draw > 0 ? drawingHand : bowPoint(7, 0, 0);
        put(meshes[0], 0, 1, 1, 1, 0, 1, 0.3f, 0.9f);
        put(meshes[1], 0, 1, 1, 1, 0, 1, 0.82f, 0);
        bowString(top, nock); bowString(bottom, nock);
    }
    /** A bow slung (its string straight), its plane along a given side. */
    private void bowAt(ItemDef d, float[] grip, float[] dir, float[] side) {
        int[] meshes = itemMeshes.computeIfAbsent(d.id + ":limbs", key -> {
            float[][] vertices = VoxMesh.build(HiResItems.bow(d, false));
            return new int[]{upload(vertices[0]), upload(vertices[1])};
        });
        m.frame(grip, dir, side);
        float[] top = bowPoint(7, 38, 0), bottom = bowPoint(7, -38, 0), nock = bowPoint(7, 0, 0);
        put(meshes[0], 0, 1, 1, 1, 0, 1, 0.3f, 0.9f);
        put(meshes[1], 0, 1, 1, 1, 0, 1, 0.82f, 0);
        bowString(top, nock); bowString(bottom, nock);
    }
    private float[] bowPoint(float x, float y, float z) {
        x *= ItemModels.VOX; y *= ItemModels.VOX; z *= ItemModels.VOX;
        return new float[]{m.m[0] * x + m.m[4] * y + m.m[8] * z + m.m[12],
                m.m[1] * x + m.m[5] * y + m.m[9] * z + m.m[13], m.m[2] * x + m.m[6] * y + m.m[10] * z + m.m[14]};
    }
    private void bowString(float[] a, float[] b) {
        float[] delta = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        float length = (float) Math.sqrt(delta[0] * delta[0] + delta[1] * delta[1] + delta[2] * delta[2]);
        m.frame(new float[]{(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2}, delta, new float[]{1, 0, 0}).scale(0.003f, length, 0.003f);
        put(box, 0xE8E0C8, 1, 0.85f, 0);
    }

    /** An item's own voxel meshes (metal, then the rest), made once. */
    private int[] itemMesh(ItemDef d) {
        int[] mm = itemMeshes.get(d.id);
        if (mm != null) return mm;
        float[][] v = VoxMesh.build(ItemModels.of(d));
        mm = new int[]{upload(v[0]), upload(v[1])};
        itemMeshes.put(d.id, mm);
        return mm;
    }

    /** The far end of a gun's model (its own space, y down the barrel). */
    private final java.util.Map<String, float[]> barrelEnds = new java.util.HashMap<>();
    private float[] barrelEnd(ItemDef d) {
        return barrelEnds.computeIfAbsent(d.id, id -> {
            float far = -99, x = 0, z = 0; int n = 0;
            float[][] v = VoxMesh.build(ItemModels.of(d));
            for (float[] s : v) for (int i = 0; i + 9 < s.length; i += 10) far = Math.max(far, s[i + 1]);
            for (float[] s : v) for (int i = 0; i + 9 < s.length; i += 10) if (s[i + 1] > far - .001f) { x += s[i]; z += s[i + 2]; n++; }
            return n == 0 ? new float[3] : new float[]{x / n, far, z / n};
        });
    }
    /** A held gun with its action where the shot clock has it (the slide back, the pump racked): one mesh per phase. */
    private void drawGun(ItemDef d, int phase) {
        if (phase <= 0) { drawItem(d, 0); return; }
        String key = d.id + "#" + phase;
        int[] mm = itemMeshes.get(key);
        if (mm == null) { float[][] v = VoxMesh.build(ItemModels.phased(d, phase)); mm = new int[]{upload(v[0]), upload(v[1])}; itemMeshes.put(key, mm); }
        put(mm[0], 0, 1, 1, 1, 0, 1, 0.3f, 0.9f);
        put(mm[1], 0, 1, 1, 1, 0, 1, 0.82f, 0);
    }
    /** How much blood is on the thing being drawn (ItemStack.red). */
    private float bladeRed;
    /** Draws an item's model at the current matrix: its metal reflects as metal, the rest does not. */
    private void drawItem(ItemDef d, int flags) {
        int level = bladeRed < .05f ? 0 : bladeRed < .35f ? 1 : bladeRed < .7f ? 2 : 3;
        if (level > 0) {
            // Adam: the steel that's still steel shines, what's covered in him doesn't
            int[] red = itemMeshes.get(d.id + "~" + level);
            if (red == null) { float[][] v = VoxMesh.bloodied(VoxMesh.build(ItemModels.of(d)), level); red = new int[]{upload(v[0]), upload(v[1]), upload(v[2])}; itemMeshes.put(d.id + "~" + level, red); }
            put(red[0], flags, 1, 1, 1, 0, 1, 0.3f, 0.9f);
            put(red[1], flags, 1, 1, 1, 0, 1, 0.82f, 0);
            put(red[2], flags, 1, 1, 1, 0, 1, 0.24f, 0);
            return;
        }
        int[] mm = itemMesh(d);
        put(mm[0], flags, 1, 1, 1, 0, 1, 0.3f, 0.9f);
        put(mm[1], flags, 1, 1, 1, 0, 1, 0.82f, 0);
    }

    private static final ItemDef STRAP = new ItemDef("duffel_strap", "Strap"); static { STRAP.family = Family.BAG; }
    /** A worn container on the torso (the backpack on the back, the pouch at the hip). */
    private void torsoItem(float[] torsoLocal, ItemDef d, float x, float y, float z, float turn, boolean shadowOnly) {
        System.arraycopy(torsoLocal, 0, seg.m, 0, 16);
        m.set(root).mul(seg).translate(x, y, z).rotateY(turn).scale(1 / rpg.actor.Body.PX, 1 / rpg.actor.Body.PX, 1 / rpg.actor.Body.PX);
        drawItem(d, shadowOnly ? AstrattoNative.MODEL_SHADOW_ONLY : 0);
    }

    // ------------------------------------------------------------------ characters
    /**
     * The figure's meshes for a look and what is worn over it (built from its skin once, then kept). 2.5: painting a
     * skin and building its meshes took 10 - 75 ms - a hitch whenever someone new came into view or changed what they
     * wore. They are built on a worker thread now (only the upload is the render thread's); until a new figure is ready
     * the person is drawn as they last were. A figure never seen before at all is built at once (preload() builds the
     * town's while the game loads).
     */
    private int[][] figure(Actor a, Appearance look) {
        long outfit = outfitKey(a, look);
        long key = figureKey(a, outfit);
        // Only injury repaints may reuse the old mesh. Attachments use the new rig this frame.
        boolean changed = shownLook.getOrDefault(a.id, ~outfit) != outfit;
        if (changed) pendingFigure.remove(a.id);
        int[][] f = figures.get(key);
        if (f != null) { if (changed) shownLook.put(a.id, outfit); shown.put(a.id, f); return f; }
        Long pending=pendingFigure.get(a.id);
        if(pending!=null && building.containsKey(pending))key=pending;
        java.util.concurrent.Future<CharModel> job = building.get(key);
        int[][] last = changed ? null : shown.get(a.id);
        // (gamefixes: fights lagged) a body freshly marked again and again in a fight is repainted at most a few times a
        // second - each new mark was a new figure, painted, built and uploaded - and the uploads of a frame are capped:
        // until its turn the figure is drawn as it was a moment ago
        if (job == null && last != null && clock - rebuiltAt.getOrDefault(a.id, -9.0) < (a.alive ? 0.4 : 1.5)) return last;   // (the dead go on bleeding: repainted less often)
        if (job == null) {
            rebuiltAt.put(a.id, clock);
            job = buildFigure(a, look);
            building.put(key, job);pendingFigure.put(a.id,key);
        }
        int[][] old = last;
        if (!job.isDone() && old != null) return old;
        if (old != null && uploadsThisFrame >= 1) return old;
        uploadsThisFrame++;
        CharModel cm;
        try { cm = job.get(); }
        catch (InterruptedException | java.util.concurrent.ExecutionException e) { building.remove(key); throw new IllegalStateException("figure for " + a.name, e); }
        building.remove(key);pendingFigure.remove(a.id);
        f = new int[6][CharModel.SEGS];
        for (int i = 0; i < CharModel.SEGS; i++) { f[0][i] = upload(cm.base[i]); f[1][i] = upload(cm.outer[i]); for (int l = 0; l < 4; l++) if (cm.torn[l][i] != null) f[2 + l][i] = upload(cm.torn[l][i]); }
        figures.put(key, f);
        shownLook.put(a.id, outfit);
        shown.put(a.id,f);
        if (figures.size() > MAX_FIGURES && figures.size() > shown.size()) {
            var pinned = new java.util.HashSet<>(shown.values());
            var iterator=figures.entrySet().iterator();
            while(figures.size()>MAX_FIGURES && iterator.hasNext()) {
                var entry=iterator.next();if(pinned.contains(entry.getValue()))continue;
                for(int[] layer:entry.getValue())for(int id:layer)if(id!=0)r.release(AstrattoNative.RES_MESH,id);
                iterator.remove();
            }
        }
        return f;
    }

    private final java.util.Map<Long,Long> shownLook = new java.util.HashMap<>();
    private final java.util.Map<Long,Long> pendingFigure=new java.util.HashMap<>();
    private final java.util.Map<Long, Double> rebuiltAt = new java.util.HashMap<>();
    private int uploadsThisFrame;
    private double pruneFiguresAt;

    /** Whether the figure for an actor as they look now has been built (the gallery waits on it; play shows the old one meanwhile). */
    public boolean figureReady(Actor a) { return a.look != null && figures.containsKey(figureKey(a, outfitKey(a, a.look))); }

    private static Skin.Armor armorOf(Actor a) { return new Skin.Armor(a.eq.def(Slot.HEAD), a.eq.def(Slot.BODY), a.eq.def(Slot.LEGS), a.eq.def(Slot.FEET), a.eq.def(Slot.HANDS), a.eq.def(Slot.CAPE)); }

    /** A figure's identity without building a string a frame: the look's numbers and the worn pieces, hashed to 64 bits. */
    private static long outfitKey(Actor a, Appearance look) {
        long h = 0x9E3779B97F4A7C15L;
        for (int v : new int[]{look.female ? 1 : 0, look.bodyType, look.skin, look.hair, look.hairColor, look.beard, look.beardColor, look.top, look.topColor, look.bottom, look.bottomColor, look.shoes, look.shoesColor, look.eyeColor, look.hat, look.glasses, look.neck, look.tattoos, look.bare, look.outer, look.outerColor, look.mask, look.maskColor, look.scars | look.face << 3})
            h = (h ^ v) * 0x100000001B3L + 0x632BE59BD9B4E019L;
        h = (h ^ look.apparel.key()) * 0x100000001B3L;
        for (Slot s : ARMOR_SLOTS) { ItemDef d = a.eq.def(s); h = (h ^ (d == null ? 0 : d.id.hashCode())) * 0x100000001B3L + 31; }
        return h;
    }

    /** Adam: which limbs are off, a bit each, and the next six say which of those were burnt off. */
    private int tornOff(Actor a) {
        var w = gore == null ? null : gore.wounds.get(a.id); if (w == null || !w.any() || a instanceof rpg.animal.Animal) return 0;
        int off = 0; for (var p : rpg.combat.Gore.Part.values()) if (w.lost(p) && segsOf(p).length > 0) off |= 1 << p.ordinal() | (w.burnt(p) ? 64 << p.ordinal() : 0);
        return off;
    }
    private long figureKey(Actor a, long h) {
        // blood is this body's own: a bloodied figure is nobody else's (a clean one is shared by everyone who looks alike)
        if (a.blood.any()) h = (h ^ a.id * 0x9E3779B97F4A7C15L ^ (long) a.blood.version << 40) * 0x100000001B3L + 17;
        if(a.injuries.version(a)!=0)h=(h ^ a.id ^ (long)a.injuries.version(a)<<32)*0x100000001B3L;
        int off=tornOff(a); if(off!=0)h=(h ^ a.id * 0x9E3779B97F4A7C15L ^ off * 0x2545F4914F6CDD1DL)*0x100000001B3L;
        return h;
    }

    private static final Slot[] ARMOR_SLOTS = {Slot.HEAD, Slot.BODY, Slot.LEGS, Slot.FEET, Slot.HANDS, Slot.CAPE};

    private java.util.concurrent.Future<CharModel> buildFigure(Actor a, Appearance look) {
        Skin.Armor armor = armorOf(a);
        Appearance copy = look.copy();
        var blood = a.blood.any() ? a.blood.snapshot() : null;
        var injuries = a.injuries.snapshot();
        int severity = a.injuries.severity(a), off = tornOff(a); double at = clock;
        return builder.submit(() -> {
            Skin skin = Skin.paint(copy, armor, blood, at);
            skin.injure(injuries, severity);
            CharModel cm = CharModel.build(skin);
            for (var p : rpg.combat.Gore.Part.values()) if ((off >> p.ordinal() & 1) != 0) cm.tear(skin, segsOf(p)[0], (off >> p.ordinal() + 6 & 1) != 0);
            return cm;
        });
    }

    /** Builds everyone's figure ahead (the town's people as they are now), so none is built mid-play. */
    public void preload(Iterable<? extends Actor> actors) {
        preload(actors, () -> {});
    }
    public void preload(Iterable<? extends Actor> actors, Runnable pump) {
        // Build on the worker while the previous meshes go to the GPU. Bound the queue for large rosters.
        var queue = new java.util.ArrayDeque<Actor>();
        for (Actor a : actors) if (a.look != null) {
            long key = figureKey(a, outfitKey(a, a.look));
            if (!figures.containsKey(key)) building.computeIfAbsent(key, k -> buildFigure(a, a.look));
            queue.add(a);
            if (queue.size() >= 6) uploadFigure(queue.remove(), pump);
        }
        while (!queue.isEmpty()) uploadFigure(queue.remove(), pump);
    }

    private void uploadFigure(Actor actor, Runnable pump) {
        var pending = building.get(figureKey(actor, outfitKey(actor, actor.look)));
        while (pending != null && !pending.isDone()) {
            pump.run();
            java.util.concurrent.locks.LockSupport.parkNanos(400_000L);
        }
        figure(actor, actor.look);
        pump.run();
    }

    private int upload(float[] v) { int n = v.length / 10; return n == 0 ? 0 : r.mesh(v, n); }

    // ------------------------------------------------------------------ animals
    private final java.util.Map<ItemModels.Model, int[]> partMeshes = new java.util.IdentityHashMap<>();
    private final Mat4 body = new Mat4(), seatRest = new Mat4(), seatInv = new Mat4(), seatTmp = new Mat4();

    private int[] partMesh(ItemModels.Model p) {
        int[] mm = partMeshes.get(p);
        if (mm == null) { float[][] v = VoxMesh.build(p); mm = new int[]{upload(v[0]), upload(v[1])}; partMeshes.put(p, mm); }
        return mm;
    }

    private record DamageKey(long actor,ItemModels.Model base,rpg.combat.Gore.Part part) {}
    private record DamageBuild(ItemModels.Model model,float[][] vertices) {}
    private static final class DamageMesh {
        int version;double used;ItemModels.Model shown;java.util.concurrent.Future<DamageBuild> pending;
    }
    private final LinkedHashMap<DamageKey,DamageMesh> damagedParts=new LinkedHashMap<>(32,0.75f,true);
    private rpg.animal.Animal drawnAnimal;
    private ItemModels.Model injuredPart(rpg.animal.Animal animal,ItemModels.Model base,rpg.combat.Gore.Part part) {
        if(animal==null || base==null || !animal.injuries.affects(VoxelInjuries.part(part)) && animal.blood.marks.stream().noneMatch(m->m.scorch() && m.part()==VoxelInjuries.part(part)))return base;
        var key=new DamageKey(animal.id,base,part);var state=damagedParts.computeIfAbsent(key,k->new DamageMesh());state.used=sceneGame.time;
        int version=31*animal.injuries.version(animal)+animal.blood.version;
        if(state.version!=version) {
            if(state.pending!=null)state.pending.cancel(false);
            var cuts=animal.injuries.snapshot();var marks=animal.blood.snapshot();int severity=animal.injuries.severity(animal);state.version=version;
            state.pending=builder.submit(()->{var model=VoxelInjuries.scorch(VoxelInjuries.carve(base,part,cuts,severity),part,marks);return new DamageBuild(model,model==base?null:VoxMesh.build(model));});
        }
        if(state.pending!=null && state.pending.isDone())try {
            var ready=state.pending.get();state.pending=null;
            if(state.shown!=null && state.shown!=base)releasePart(state.shown);
            state.shown=ready.model;
            if(ready.vertices!=null)partMeshes.put(ready.model,new int[]{upload(ready.vertices[0]),upload(ready.vertices[1])});
        }catch(InterruptedException | java.util.concurrent.ExecutionException failure){throw new IllegalStateException("Animal injury mesh",failure);}
        if(damagedParts.size()>96) {
            var iterator=damagedParts.entrySet().iterator();while(iterator.hasNext() && damagedParts.size()>96) {
                var entry=iterator.next();if(sceneGame.time-entry.getValue().used<0.5)continue;
                var stale=entry.getValue();if(stale.pending!=null)stale.pending.cancel(false);
                if(stale.shown!=null && stale.shown!=entry.getKey().base)releasePart(stale.shown);iterator.remove();
            }
        }
        return state.shown==null?base:state.shown;
    }
    private void releasePart(ItemModels.Model model) { int[] meshes=partMeshes.remove(model);if(meshes!=null)for(int mesh:meshes)if(mesh!=0)r.release(AstrattoNative.RES_MESH,mesh); }

    /** Which of the animal being drawn's parts are gone (set per animal by animal()). */
    private boolean[] animalLost = new boolean[rpg.combat.Gore.Part.values().length];

    /** An animal's part, unless it has been taken off - then the raw stump where it joined. */
    private void limb(rpg.combat.Gore.Part which, ItemModels.Model p, float vs, float jx, float jy, float jz, float rx, float ry, float rz) {
        if (p == null) return;
        if (!animalLost[which.ordinal()]) { part(injuredPart(drawnAnimal,p,which), vs, jx, jy, jz, rx, ry, rz); return; }
        var vm = p.vox();
        float w = Math.max(1.2f, Math.min(vm.sx, vm.sz) * 0.9f) * vs;
        m.set(body).translate(jx * vs, jy * vs, jz * vs);
        if (which == rpg.combat.Gore.Part.HEAD || which == rpg.combat.Gore.Part.TAIL) m.rotateX((float) Math.PI / 2);
        m.scale(w, 1, w);
        put(mesh("wound", Meshes::wound), 0xFFFFFF, 1, 0.55f, 0);
    }

    /** An animal whose body physics holds: each figure part drawn on its rigid body (false: none there yet - draw it posed). */
    private boolean ragdollAnimal(rpg.animal.Animal a, float vs) {
        var g0 = sceneGame;
        if (g0 == null) return false;
        animalLost = new boolean[rpg.combat.Gore.Part.values().length];
        boolean any = false;
        for (var p : a.ragdoll.pieces) {
            Snapshots.Rigid r = g0.lastRigids.body(p.body());
            if (r == null) continue;
            r.matrix(m16);
            System.arraycopy(m16, 0, body.m, 0, 16);
            var model = !a.alive && p.part() == rpg.combat.Gore.Part.HEAD ? AnimalModels.of(a.species, a.variant).headClosed : p.model();
            model=injuredPart(a,model,p.part());
            var vm = model.vox();
            part(model, vs, -(vm.sx / 2f - model.gx()), -(vm.sy / 2f - model.gy()), -(vm.sz / 2f - model.gz()), 0, 0, 0);
            any = true;
        }
        return any;
    }

    /** Draws one part at the body's frame: moved to its joint (figure voxels), turned, scaled from mesh units to the figure's. */
    /** (0.3.0) A leg's angle through its cycle: a long sweep back on the ground, a quicker swing forward through the air. */
    /**
     * (0.3.4) How far a leg's lower joint is folded at a point of its stride (0 straight .. 1 fully lifted): it folds
     * through the swing (the hoof picked up and carried forward), most just past the middle of it, and gives a little
     * through the stance as the weight passes over.
     */
    private static float flex(double phase) {
        double u = ((phase / (Math.PI * 2)) % 1 + 1) % 1;
        if (u >= 0.6) return (float) Math.pow(Math.sin((u - 0.6) / 0.4 * Math.PI), 0.8);
        return 0.12f * (float) Math.sin(u / 0.6 * Math.PI);
    }

    private final float[] pawAngles = new float[8];

    /** (0.3.4) A two-part leg: the upper part swung from its joint on the body, the lower hung from the knee (or hock) and folded there. */
    /** The far legs' and the lower leg's share of the light. */
    static final float FAR_LEG = 0.8f, LOWER_LEG = 0.9f;
    private void jointed(rpg.combat.Gore.Part which, AnimalModels.Figure f, boolean front, float vs, float jx, float jy, float jz, float swing, float knee) {
        ItemModels.Model hi = front ? f.legFrontHi : f.legBackHi, lo = front ? f.legFrontLo : f.legBackLo;
        if (animalLost[which.ordinal()]) { limb(which, front ? f.legFront : f.legBack, vs, jx, jy, jz, swing, 0, 0); return; }
        // the far pair sits in the body's shadow and each joint down the leg a shade darker, or four legs of one colour
        // read as a single brown smear under a dog
        var an = drawnAnimal;
        float rx = (float) Math.cos(an.yaw), rz = (float) -Math.sin(an.yaw);
        float far = Math.signum(jx) * (rx * (camX - an.x) + rz * (camZ - an.z)) < 0 ? FAR_LEG : 1;
        float k = vs / ItemModels.VOX;
        m.set(body).translate(jx * vs, jy * vs, jz * vs).rotateX(swing).scale(k, k, k);
        put(partMesh(injuredPart(an, hi, which))[1], 0, far, far, far, 0, 1, 0.9f, 0);
        m.set(body).translate(jx * vs, jy * vs, jz * vs).rotateX(swing).translate(0, -f.kneeAt * vs, 0).rotateX(knee).scale(k, k, k);
        int[] mm = partMesh(injuredPart(an, lo, which));
        float lower = far * LOWER_LEG;
        put(mm[1], 0, lower, lower, lower, 0, 1, 0.9f, 0);
        if(f.paw!=null && drawnAnimal.dogPose && drawnAnimal.lieT<.1f && drawnAnimal.alive) {
            m.set(body).translate(jx*vs,jy*vs,jz*vs).rotateX(swing).translate(0,-f.kneeAt*vs,0)
                    .rotateX(knee).translate(0,-(f.legH-f.kneeAt)*vs,0)
                    .rotateX(-swing-knee-drawnAnimal.dogPitch).scale(k,k,k);
            float paw = far * LOWER_LEG * LOWER_LEG;
            put(partMesh(f.paw)[1],0,paw,paw,paw,0,1,0.9f,0);
        }
    }

    /**
     * (0.4.0) Each leg's place in the cycle (fractions: fore left, fore right, hind left, hind right) for a gait: the walk's
     * four even beats, the trot's diagonals, the canter's three, the gallop's four - the herd's transverse (hind left,
     * hind right, fore left, fore right) or the hunter's rotary (hind left, hind right, fore right, fore left).
     */
    private static float[] footfalls(int gait, boolean hunter) {
        return switch (gait) {
            case 1 -> new float[]{0.25f, 0.75f, 0f, 0.5f};
            case 2 -> new float[]{0f, 0.5f, 0.5f, 0f};
            case 3 -> new float[]{0.66f, 0.33f, 0.33f, 0f};
            default -> hunter ? new float[]{0.62f, 0.5f, 0f, 0.1f} : new float[]{0.55f, 0.45f, 0.1f, 0f};
        };
    }

    private static float stride(double phase) {
        double u = ((phase / (Math.PI * 2)) % 1 + 1) % 1;
        // stance (the hoof on the ground, the leg sweeping back) takes six tenths of the cycle, the swing four
        return (float) (u < 0.6 ? Math.cos(u / 0.6 * Math.PI) : -Math.cos((u - 0.6) / 0.4 * Math.PI));
    }

    /** (0.3.0) A saddle on a horse's back: the seat, pommel and cantle, the flaps, the stirrups, and the saddlebags behind. */
    private void saddle(AnimalModels.Figure f, float vs) {
        // (0.3.6) the saddle's seat, middle and stirrups are Riding's numbers: the rider sits on this very seat, feet in these irons
        float top = f.bh / 2f, sz = -f.bl * rpg.mount.Riding.SADDLE_AHEAD, out = rpg.mount.Riding.STIRRUP_OUT, drop = rpg.mount.Riding.STIRRUP_DROP;
        m.set(body).translate(0, (top + rpg.mount.Riding.SADDLE_SEAT - 0.45f) * vs, sz * vs).scale((f.bw + 0.8f) * vs, 0.9f * vs, 8f * vs); put(box, 0x6A3E22, 1, 0.75f, 0);
        m.set(body).translate(0, (top + 1.1f) * vs, (sz - 3.6f) * vs).scale(3f * vs, 1.4f * vs, 1.2f * vs); put(box, 0x5A3218, 1, 0.75f, 0);
        m.set(body).translate(0, (top + 1.0f) * vs, (sz + 3.6f) * vs).scale((f.bw - 2f) * vs, 1.2f * vs, 1.2f * vs); put(box, 0x5A3218, 1, 0.75f, 0);
        for (int side = -1; side <= 1; side += 2) {
            m.set(body).translate(side * (f.bw / 2f + 0.25f) * vs, (top - 2.4f) * vs, sz * vs).scale(0.4f * vs, 5f * vs, 5.5f * vs); put(box, 0x7A4A2A, 1, 0.8f, 0);
            // the leather from the flap's edge down and out to the iron, and the iron under the foot
            float lx = f.bw / 2f + out * 0.5f + 0.1f, ly = top - drop * 0.55f, lean = (float) Math.atan2(out - 0.5f, drop - 1.2f);
            m.set(body).translate(side * lx * vs, ly * vs, (sz - rpg.mount.Riding.STIRRUP_AHEAD) * vs).rotateZ(side * lean).scale(0.3f * vs, (drop - 0.6f) * vs, 0.7f * vs); put(box, 0x4A2A16, 1, 0.8f, 0);
            m.set(body).translate(side * (f.bw / 2f + out) * vs, (top - drop) * vs, (sz - rpg.mount.Riding.STIRRUP_AHEAD) * vs).scale(1.6f * vs, 0.5f * vs, 1.4f * vs); put(box, 0x8A8A90, 1, 0.4f, 0.8f);
            m.set(body).translate(side * (f.bw / 2f + 0.9f) * vs, (top - 2.2f) * vs, (sz + 7f) * vs).scale(1.6f * vs, 3.6f * vs, 3.6f * vs); put(box, 0x5E3A20, 1, 0.85f, 0);
        }
    }

    private void part(ItemModels.Model p, float vs, float jx, float jy, float jz, float rx, float ry, float rz) {
        if (p == null) return;
        float k = vs / ItemModels.VOX;
        m.set(body).translate(jx * vs, jy * vs, jz * vs).rotateY(ry).rotateX(rx).rotateZ(rz).scale(k, k, k);
        int[] mm = partMesh(p);
        put(mm[1], 0, 1, 1, 1, 0, 1, 0.9f, 0);
    }

    /**
     * An animal, posed from what it is doing: its legs swing in its gait (a walk's diagonal pairs, a gallop's bound, a
     * rabbit's hop, a bird's quick steps and bobbing head), its head goes down to graze or drink and comes up to watch a
     * threat, a bird's wings beat when it runs, a bear or a horse rears to warn, a resting animal lies down, a dead one
     * lies on its side. A baby is the same figure at its stage's scale.
     */
    private float charTint=1;
    private final float[] burnPosition=new float[3];
    private void animal(rpg.animal.Animal a,float dt,double time) {
        float previous=charTint;charTint=1-a.charred*0.86f;var priorAnimal=drawnAnimal;drawnAnimal=a;
        try { animalModel(a,dt,time); } finally { charTint=previous;drawnAnimal=priorAnimal; }
    }
    /**
     * (0.5.0, gamefixes: the snake, modelled, rigged and animated) A snake's segments laid out behind its head along a
     * travelling wave - its sideways sweep growing from the neck back, the wave running down the body as fast as the snake
     * goes, so each part follows the track the head made; at rest it eases into a coil, the head raised a little on top;
     * its tongue flickers out every few seconds; dead, it lies stretched and turns over onto its back.
     */
    private void serpent(rpg.animal.Animal a, AnimalModels.Figure f, float vs, float dt, double time) {
        boolean dead = !a.alive;
        float speed = dead ? 0 : (float) Math.hypot(a.vx, a.vz);
        int n = f.segments.length;
        // the wave travels down the body at the snake's own speed: one wavelength every eight segments
        float wave = 8 * f.segLen;
        if (speed > 0.02f) a.gait += speed / (wave * vs) * (float) Math.PI * 2 * dt;
        float coilWant = !dead && speed < 0.05f && a.atRest ? 1 : 0;
        a.lieT += ((dead ? 1 : coilWant) - a.lieT) * Math.min(1, dt * (dead ? 4 : 1.2f));
        float coil = dead ? 0 : a.lieT, over = dead ? a.lieT : 0;
        a.amp += ((speed > 0.02f ? Math.min(1, speed / 1.2f) : 0.25f) - a.amp) * Math.min(1, dt * 3);
        float[] px = new float[n + 1], pz = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float sArc = i * f.segLen;
            // the wave: no sweep at the head, growing over the first segments
            float grow = Math.min(1, sArc / (f.segLen * 3f));
            float wx = 2.6f * a.amp * grow * (float) Math.sin(sArc / wave * Math.PI * 2 - a.gait), wz = sArc;
            if (dead) { wx = 1.2f * (float) Math.sin(sArc / (wave * 1.6f) * Math.PI * 2 + a.id); }
            // the coil: a flat spiral round a point behind the head, tightening inward
            float r = 3.2f + (n * f.segLen - sArc) * 0.12f, th = sArc / r;
            float cx = -r * (float) Math.sin(th) * 0.9f, cz = r * (1 - (float) Math.cos(th)) + sArc * 0.08f;
            px[i] = wx + (cx - wx) * coil; pz[i] = wz + (cz - wz) * coil;
        }
        body.identity().translate(a.x, a.y, a.z).rotateY(a.yaw);
        if (over > 0) body.translate(0, f.bh * vs * 0.5f * over, 0).rotateZ((float) Math.PI * over).translate(0, -f.bh * vs * 0.5f * over, 0);
        for (int i = 0; i < n; i++) {
            float dx = px[i + 1] - px[i], dz = pz[i + 1] - pz[i];
            float yaw = (float) Math.atan2(dx, dz);
            // the coil's outer turns lie flat; its inner ones sit a little up on the turn below
            float lift = coil * Math.max(0, (i - n * 0.55f) / n) * 2.2f;
            part(f.segments[i], vs, px[i], lift, pz[i], 0, yaw, 0);
        }
        float hy = coil * 1.6f + (dead ? 0 : 0.2f * (float) Math.sin(time * 1.3 + a.id) * (1 - a.amp));
        float headYaw = (float) Math.atan2(px[1] - px[0], pz[1] - pz[0]);
        part(f.head, vs, px[0], hy, pz[0], -0.15f * coil, headYaw, 0);
        // the tongue: out and back in a quick double flick every few seconds
        double tt = (time + a.id * 0.37) % 2.6;
        if (!dead && tt < 0.32 && f.tongue != null) {
            float out = (float) Math.sin(tt / 0.32 * Math.PI) * 3.2f;
            float fx = -(float) Math.sin(headYaw) * (5.6f + out), fz = -(float) Math.cos(headYaw) * (5.6f + out);
            part(f.tongue, vs, px[0] + fx, hy + 0.6f, pz[0] + fz, 0, headYaw + (float) Math.PI, 0);
        }
    }

    private void animalModel(rpg.animal.Animal a, float dt, double time) {
        var sp = a.species;
        var f = AnimalModels.of(sp, a.variant);
        float vs = AnimalModels.PX * a.scale();
        if (f.serpent) { serpent(a, f, vs, dt, time); return; }
        if (a.ragdoll != null && ragdollAnimal(a, vs)) return;
        if(!a.alive && !a.restPose.isEmpty()) {
            for(var entry:a.restPose.entrySet()) {
                if(gore!=null && gore.lost(a,entry.getKey()))continue;
                ItemModels.Model model=switch(entry.getKey()) { case TORSO->f.body;case HEAD->f.headClosed;case TAIL->f.tail;case ARM_L,ARM_R->f.bird?f.wing:f.legFront;case LEG_L,LEG_R->f.bird?f.legFront:f.legBack; };
                if(model==null)continue;model=injuredPart(a,model,entry.getKey());entry.getValue().matrix(body.m);var vm=model.vox();
                part(model,vs,-(vm.sx/2f-model.gx()),-(vm.sy/2f-model.gy()),-(vm.sz/2f-model.gz()),0,0,0);
            }
            return;
        }
        boolean dead = !a.alive;
        float speed = dead ? 0 : (float) Math.hypot(a.vx, a.vz);
        if (dead) { a.amp = 0; a.flap = 0; }
        // the gait: one cycle per two strides, its swing growing with speed
        float legM = Math.max(2, f.legH) * vs;
        float cadence = f.hopper ? Math.min(2, 1.3f + speed * 0.12f) : Math.min(3.2f, speed / (legM * 2.4f) * (f.bird ? 1.6f : 1));
        boolean running = speed > sp.walk * 1.5f * (a.baby ? 0.6f : 1);
        float wantAmp = speed < 0.06f ? 0 : Math.min(running ? 0.62f : 0.42f, speed / (sp.walk * (a.baby ? 0.6f : 1)) * 0.34f);
        // (0.3.0, gamefixes: polished horse animations) a horse's four gaits, each its own footfall pattern and reach
        boolean horseLike = sp == Species.HORSE || sp == Species.DEER;
        // (0.4.0, gamefixes: every animal's walk and run polished) every four-legged animal walks, trots and gallops by its
        // own footfalls now (they all trotted on the spot of a sine): the hunters' gallop the rotary of a running dog or
        // cat - the back flexing, the hind pair driving under the body, the fore pair reaching out - the herd's the lumbering
        // transverse
        boolean hunter = AnimalModels.hunter(sp);
        boolean quad = !f.bird && !f.hopper && (horseLike || f.legFrontHi != null);
        float baby = a.baby ? 0.6f : 1;
        int hg = !quad || speed < 0.06f ? 0 : horseLike ? (speed < sp.walk * 1.6f ? 1 : speed < 4.6f ? 2 : speed < 7.6f ? 3 : 4)
                : speed < sp.walk * 1.35f * baby ? 1 : speed < Math.max(sp.walk * 2.1f, sp.run * 0.55f) * baby ? 2 : 4;
        if (horseLike && hg > 0) wantAmp = switch (hg) { case 1 -> Math.min(0.4f, speed / sp.walk * 0.3f); case 2 -> 0.52f; case 3 -> 0.66f; default -> 0.8f; };
        if (horseLike && hg > 0) cadence = switch (hg) { case 1 -> Math.min(1.1f, 0.55f + speed * 0.3f); case 2 -> 1.35f + speed * 0.08f; case 3 -> 1.6f + speed * 0.05f; default -> Math.min(2.6f, 1.8f + speed * 0.06f); };
        if (quad && !horseLike && hg > 0) {
            float legLen = Math.max(0.25f, f.legH * vs);
            wantAmp = switch (hg) { case 1 -> Math.min(0.42f, speed / (sp.walk * baby) * 0.34f); case 2 -> 0.55f; default -> hunter ? 0.82f : 0.62f; };
            cadence = switch (hg) { case 1 -> speed / (legLen * 2.3f); case 2 -> speed / (legLen * 3.1f); default -> Math.min(3.6f, speed / (legLen * (hunter ? 4.4f : 3.6f))); };
        }
        boolean cat = sp == Species.CAT;
        boolean paws = (cat && hg < 4 || sp == Species.DOG) && !dead && a.grounded
                && a.swimMode == 0 && !a.cs.busy() && !a.rearing;
        float trot = Math.clamp((speed / (sp.walk * baby) - 1.05f) / .65f, 0, 1);
        if (paws && cat) cadence = speed / (legM * PawGait.stride(true,trot));
        // (0.3.6, gamefixes: a horse backing up moonwalked) going backwards the stride runs backwards: each hoof is set
        // down behind and swept forward under the body, the cycle turned round, rather than the forward walk's
        float along = -(a.vx * (float) Math.sin(a.yaw) + a.vz * (float) Math.cos(a.yaw));
        boolean backing = speed > 0.06f && along < -0.5f * speed;
        if (speed > 0.06f && sp!=Species.DOG) a.gait += (backing ? -1 : 1) * cadence * (float) Math.PI * 2 * dt;
        a.amp += (wantAmp - a.amp) * Math.min(1, dt * 8);
        float lieWant = dead ? 1 : a.atRest && speed < 0.2f ? 1 : 0;
        a.lieT += (lieWant - a.lieT) * Math.min(1, dt * (dead ? 6 : 2.2f));
        float lie = a.lieT, amp = a.amp, ph = a.gait;
        // the head: down to the grass or the water, up and round toward a threat, otherwise a slow look about
        float headWant = a.headDown ? (sp == Species.HORSE || sp == Species.COW ? -1.15f : f.bird ? -0.9f : -0.8f) : a.faceThreat ? 0.18f : 0.05f * (float) Math.sin(time * 0.7 + a.id);
        float yawWant = 0;
        if (a.faceThreat) yawWant = Math.max(-0.9f, Math.min(0.9f, Actor.wrap((float) Math.atan2(-(a.threatX - a.x), -(a.threatZ - a.z)) - a.yaw)));
        else if (!a.headDown && speed < 0.1f) yawWant = 0.35f * (float) Math.sin(time * 0.31 + a.id * 1.7);
        if (!dead && sp!=Species.DOG) {
            a.headPitch += (headWant - a.headPitch) * Math.min(1, dt * 5);
            a.headYaw += (yawWant - a.headYaw) * Math.min(1, dt * 4);
        }
        // a strike: crouch in the wind-up, lunge through the active window
        float lunge = 0, crouch = 0;
        if (a.cs.phase == Actor.Combat.Phase.WINDUP) crouch = Math.min(1, a.cs.t / Math.max(0.05f, a.cs.windup));
        else if (a.cs.phase == Actor.Combat.Phase.ACTIVE) lunge = (float) Math.sin(Math.PI * Math.min(1, a.cs.t / Math.max(0.05f, a.cs.active)));
        else if (a.cs.phase == Actor.Combat.Phase.RECOVER) lunge = Math.max(0, 1 - a.cs.t / Math.max(0.05f, a.cs.recover)) * 0.4f;
        float rear = !dead && a.rearing ? 0.5f + 0.5f * (float) Math.sin(Math.min(1, (float) (time - a.goalSince)) * Math.PI / 2) : 0;
        if (!dead && sp == Species.HORSE && a.cs.busy()) {
            float attackRear = a.cs.phase == Actor.Combat.Phase.WINDUP ? crouch * 0.8f
                    : a.cs.phase == Actor.Combat.Phase.ACTIVE ? 0.8f - lunge * 0.35f
                    : 0.45f * (1 - Math.min(1, a.cs.t / Math.max(0.05f, a.cs.recover)));
            rear = Math.max(rear, attackRear);
        }
        // (0.4.0) the bear rises half onto its haunches to swipe, highest as the paw comes down
        if (!dead && sp == Species.BROWN_BEAR && a.cs.busy()) rear = Math.max(rear, 0.3f * crouch + 0.55f * lunge);
        // the body's frame
        float hop = f.hopper ? Math.max(0, (float) Math.sin(ph)) : 0;
        float bob = f.hopper ? hop * hop * 2.6f * Math.min(1, amp * 2.5f) : Math.abs((float) Math.sin(ph)) * 0.6f * amp;
        float gaitPitch = 0;
        if (horseLike && hg > 0) switch (hg) {
            case 1 -> bob = Math.abs((float) Math.sin(ph * 2)) * 0.25f * amp;
            case 2 -> bob = Math.abs((float) Math.sin(ph * 2)) * 1.1f * amp;                       // the trot: two beats, two bounces
            case 3 -> { bob = (0.5f + 0.5f * (float) Math.sin(ph)) * 1.2f * amp; gaitPitch = 0.07f * (float) Math.sin(ph + 0.6f); }   // the canter's rocking-horse
            default -> { bob = (0.5f + 0.5f * (float) Math.sin(ph)) * 1.6f * amp; gaitPitch = 0.05f * (float) Math.sin(ph + 0.9f); }   // the gallop: up in the moment of suspension
        }
        if (quad && !horseLike && hg > 0) switch (hg) {
            case 1 -> bob = Math.abs((float) Math.sin(ph * 2)) * 0.22f * amp;
            case 2 -> bob = Math.abs((float) Math.sin(ph * 2)) * 0.9f * amp;
            // the gallop: up off the ground twice a stride (gathered, then stretched out), the back rocking with it
            default -> { bob = (0.5f + 0.5f * (float) Math.sin(ph * 2 - 0.6f)) * (hunter ? 1.5f : 1.1f) * amp; gaitPitch = (hunter ? 0.13f : 0.07f) * (float) Math.sin(ph + 0.5f); }
        }
        // a straight leg swung through an arc is shorter at its ends: the body rides down to keep the feet on the ground
        float reachDrop = f.bird || f.hopper ? 0 : f.legH * (1 - (float) Math.cos(amp * 0.95f)) * 0.8f;
        float pawWeight = Math.min(1, amp / .31f);
        if (paws) {
            // Leg pivots sit one voxel above the nominal standing height.
            bob = 0;
            reachDrop = 1 + f.legH * (.038f + pawWeight * (.105f +
                    (cat ? .009f : .021f) * (float)Math.cos(2*ph)));
        }
        if(paws && !cat && a.dogPose) {
            bob=0;
            reachDrop=1+a.dogDrop;
            gaitPitch=a.dogPitch;
        }
        float standY = f.bodyY - crouch * 1.2f + bob - reachDrop;
        float lyingY = dead ? f.bw * 0.5f : f.bird ? f.bh * 0.45f : f.bh * 0.5f;
        float y = standY + (lyingY - standY) * lie;
        if (sp!=Species.DOG && a.goal == rpg.animal.Animal.Goal.GROOM && !dead) { a.headYaw = 0.6f * (float) Math.sin(time * 7); a.headPitch = 0.35f + 0.12f * (float) Math.sin(time * 14); }
        float pitch = (f.bird ? 0.05f * (float) Math.sin(ph * 2) * amp : horseLike || quad ? gaitPitch : running ? 0.08f * (float) Math.sin(ph) : 0) - crouch * 0.08f + lunge * 0.12f;
        // (0.4.0) the hunter's strike: down on its haunches through the wind-up, nose low, then up and on through the spring
        if (hunter && !dead) pitch += -0.14f * crouch + (sp == Species.BROWN_BEAR ? 0 : 0.22f * lunge);
        // (0.4.0, gamefixes: contextual reactions to being hit) struck, it is rocked the way the blow went - back on its
        // haunches from in front, over on its side from the flank - and settles, all by how hard it was
        float hitK = 0, hitFwd = 0, hitSide = 0;
        float sinceHit = (float) (time - a.cs.hitAt);
        if (!dead && sinceHit >= 0 && sinceHit < 0.55f) {
            float give = sinceHit < 0.05f ? sinceHit / 0.05f : (float) Math.exp(-(sinceHit - 0.05f) * 8);
            hitK = a.cs.hitForce * (give - (sinceHit > 0.15f ? 0.25f * (float) Math.sin(Math.min(1, (sinceHit - 0.15f) / 0.4f) * Math.PI) : 0));
            hitFwd = -(a.cs.hitDirX * (float) Math.sin(a.yaw) + a.cs.hitDirZ * (float) Math.cos(a.yaw));
            hitSide = a.cs.hitDirX * (float) Math.cos(a.yaw) - a.cs.hitDirZ * (float) Math.sin(a.yaw);
            pitch += -hitFwd * 0.22f * hitK;
        }
        // (0.3.0) in flight a bird's body follows its climb and dive, and leans into its bank
        if (sp.flies && a.flying) pitch -= a.flightPitch * 0.8f;
        if (f.hopper && amp > 0.05f) pitch += 0.12f * (float) Math.sin(ph) * Math.min(1, amp * 3);
        // (0.3.5, gamefixes: duck swimming polished) a duck afloat sits low in the water - the hull half under, its legs
        // out of sight below it - riding a slow heave and roll; feeding, it up-ends: tail to the sky, head under
        boolean paddling = sp == Species.DUCK && a.swimMode != 0 && !dead;
        if (paddling) {
            a.dabble += ((a.headDown ? 1 : 0) - a.dabble) * Math.min(1, dt * 3);
            y = f.bodyY - f.legH - f.bh * 0.08f + 0.22f * (float) Math.sin(time * 1.7 + a.id) + a.dabble * f.bh * 0.25f;
            pitch = 0.04f + 0.03f * (float) Math.sin(time * 1.3 + a.id) - a.dabble * 1.4f;
        }
        body.identity().translate(a.x, a.y, a.z).rotateY(a.yaw);
        if (paddling) body.rotateZ(0.05f * (float) Math.sin(time * 1.1 + a.id * 3));
        if (rear > 0) {
            // up on the hind legs: the body turns about the haunches
            body.translate(0, f.bodyY * vs, f.legB[2] * vs).rotateX(rear * (sp == Species.BROWN_BEAR ? 1.05f : 0.7f)).translate(0, (y - f.bodyY) * vs, -f.legB[2] * vs);
        } else body.translate(0, y * vs, -lunge * sp.reach * 0.6f);
        body.rotateX(pitch);
        if ((sp.flies) && a.flying) body.rotateZ(-a.flightBank * 0.9f);
        if (a.rider != 0 && !dead) {
            // the saddle's movement this frame, for the rider (Animal.seatDelta): drawn body x inverse(standing body)
            seatRest.identity().translate(a.x, a.y, a.z).rotateY(a.yaw).translate(0, f.bodyY * vs, 0);
            seatInv.invert(seatRest);
            seatTmp.set(body).mul(seatInv);
            System.arraycopy(seatTmp.m, 0, a.seatDelta, 0, 16);
            a.seatAt = clock;
        }
        if (dead) body.rotateZ(1.45f * lie);
        if (hitK != 0) body.rotateZ(-hitSide * 0.3f * hitK);
        part(injuredPart(a,f.body,rpg.combat.Gore.Part.TORSO), vs, 0, 0, 0, 0, 0, 0);
        // a part taken off (Gore) is not drawn: a raw stump where it joined
        var wd = gore == null ? null : gore.wounds.get(a.id);
        boolean[] lost = new boolean[rpg.combat.Gore.Part.values().length];
        if (wd != null && wd.any()) for (var gp : rpg.combat.Gore.Part.values()) lost[gp.ordinal()] = wd.lost(gp);
        animalLost = lost;
        // legs (a dead animal's stiff and out; a resting one's folded under it)
        float fold = lie * (dead ? 0 : 1);
        if (f.bird) {
            float stepA = (float) Math.sin(ph) * 0.75f * amp;
            // (0.4.7) a flier aloft tucks its feet up under it
            float hide = fold > 0.6f || a.flying && !dead ? 0 : 1;
            if (paddling) {
                // the feet paddle under the water, one then the other: swept back on the power stroke, folded forward on
                // the return - quicker when it is going somewhere
                double paddle = time * (2.6 + Math.min(6, speed * 9)) + a.id;
                for (int side = -1; side <= 1; side += 2) {
                    float k = (float) Math.sin(paddle + (side < 0 ? 0 : Math.PI));
                    limb(side < 0 ? rpg.combat.Gore.Part.LEG_L : rpg.combat.Gore.Part.LEG_R, f.legFront, vs, f.legF[0] * side * 0.6f, f.legF[1], f.legF[2] + 0.8f, -0.9f + 0.55f * k, 0, 0);
                }
            } else if (hide > 0) for (int side = -1; side <= 1; side += 2) limb(side < 0 ? rpg.combat.Gore.Part.LEG_L : rpg.combat.Gore.Part.LEG_R, f.legFront, vs, f.legF[0] * side * 0.6f, f.legF[1], f.legF[2], stepA * side, 0, 0);
            // wings: tucked, beating when it runs or flees
            if (a.flying && !dead) {
                // (0.4.7, gamefixes: birds that fly) aloft the wings are spread: beaten on the climb and the take-off (a
                // crow's steady rowing, a pigeon's quick clatter, a vulture's few slow heavy strokes), held out flat in
                // the glide, a soarer's tips lifted in a shallow V; the beat's phase runs on so the stroke never jumps
                float rate = sp == Species.VULTURE ? 4.2f : sp == Species.PIGEON ? 15f : 10f;
                a.wingPhase += dt * rate * (0.25f + 0.75f * a.flap);
                // the folded panel laid flat (its depth becomes the wing's chord) and swung out from along the body to
                // straight out from the shoulder (its length the span), then beaten up and down about the body's line
                float stroke = a.flap * (sp == Species.VULTURE ? 0.5f : 0.75f) * (float) Math.sin(a.wingPhase);
                float lift = (sp.soars ? 0.16f : 0.06f) + stroke, sweep = (sp == Species.VULTURE ? 0.05f : 0.22f) * (1 - a.flap * 0.5f);
                float out = (float) Math.PI / 2 - sweep, flat = (float) Math.PI / 2;
                limb(rpg.combat.Gore.Part.ARM_R, f.wing, vs, f.wingAt[0], f.wingAt[1], f.wingAt[2], lift, out, flat);
                limb(rpg.combat.Gore.Part.ARM_L, f.wing, vs, -f.wingAt[0], f.wingAt[1], f.wingAt[2], lift, -out, -flat);
            } else {
                boolean flapping = running || a.goal == rpg.animal.Animal.Goal.FLEE && speed > 0.5f;
                a.flap += ((flapping ? 1 : 0) - a.flap) * Math.min(1, dt * 6);
                float beat = a.flap * (0.25f + 0.85f * Math.abs((float) Math.sin(time * 21 + a.id)));
                limb(rpg.combat.Gore.Part.ARM_R, f.wing, vs, f.wingAt[0], f.wingAt[1], f.wingAt[2], 0, 0, beat);
                limb(rpg.combat.Gore.Part.ARM_L, f.wing, vs, -f.wingAt[0], f.wingAt[1], f.wingAt[2], 0, 0, -beat);
            }
            // the head bobs with each step (a chicken's peck-walk) and dips to feed
            float bobZ = sp == Species.CHICKEN ? (float) Math.sin(ph * 2) * 0.9f * Math.min(1, amp * 3) : 0;
            float peck = !dead && a.headDown && !paddling ? 0.4f * Math.max(0, (float) Math.sin(time * 6 + a.id)) : 0;
            // afloat the neck stays up and the head turns about (the up-ending tips the whole body, not the neck)
            if (paddling) { a.headPitch = 0.08f + 0.05f * (float) Math.sin(time * 0.9 + a.id) - a.dabble * 0.4f; }
            limb(rpg.combat.Gore.Part.HEAD, dead ? f.headClosed : f.head, vs, f.neck[0], f.neck[1] - lie * 1.2f, f.neck[2] + bobZ, a.headPitch - peck, a.headYaw, 0);
        } else {
            float swing = 0.95f * amp;   // amp is already capped (0.42 walk, 0.62 run)
            float fl, fr, bl, br;
            if (f.hopper) {
                float push = Math.max(0, (float) Math.sin(ph)) * Math.min(1, amp * 3);
                fl = fr = 0.5f * push; bl = br = -1.0f * push;
            } else if ((horseLike || quad) && hg > 0) {
                // footfall offsets (fractions of a cycle): walk four even beats (left hind, left fore, right hind, right
                // fore), trot diagonal pairs, canter three beats (right hind; left hind with right fore; left fore), the
                // gallop four beats close-paired with a moment of suspension (a hunter's rotary: the hind pair, then the
                // fore pair, the lead changing sides between them)
                float[] off = footfalls(hg, hunter);
                float tau = (float) Math.PI * 2;
                fl = stride(ph + off[0] * tau) * swing; fr = stride(ph + off[1] * tau) * swing;
                bl = stride(ph + off[2] * tau) * swing; br = stride(ph + off[3] * tau) * swing;
            } else if (running) {
                fl = (float) Math.sin(ph) * swing; fr = (float) Math.sin(ph + 0.5f) * swing;
                bl = (float) Math.sin(ph + Math.PI) * swing; br = (float) Math.sin(ph + Math.PI + 0.5f) * swing;
            } else {
                fl = (float) Math.sin(ph) * swing; br = fl;
                fr = (float) Math.sin(ph + Math.PI) * swing; bl = fr;
            }
            if (dead) { fl = fr = 0.25f; bl = br = -0.25f; }
            fl = fl * (1 - fold) + 1.45f * fold; fr = fr * (1 - fold) + 1.45f * fold;
            bl = bl * (1 - fold) - 1.35f * fold; br = br * (1 - fold) - 1.35f * fold;
            if (rear > 0) { fl += rear * 0.9f; fr += rear * 0.7f; bl -= rear * 0.6f; br -= rear * 0.6f; }
            // (0.3.0) in the air: a jump folds the forelegs up and trails the hind; flying, all four are tucked
            boolean airborne = horseLike && !dead && !a.grounded && a.rider != 0;
            // (0.3.9) flying fast the hind legs stream out behind; slowing to land (the flare) all four reach down for the ground
            float stream = a.flying ? Math.min(1, a.flightSpeed / 16f) : 0, reachDown = a.flying ? Math.max(0, Math.min(1, (6 - a.flightSpeed) / 4f)) : 0;
            if (airborne) {
                float k = a.flying ? 1 : 0.8f;
                fl = fl * (1 - k) + (1.2f - 0.9f * reachDown) * k; fr = fr * (1 - k) + (1.1f - 0.85f * reachDown) * k;
                bl = bl * (1 - k) - (0.7f + 0.45f * stream - 0.5f * reachDown) * k; br = br * (1 - k) - (0.8f + 0.45f * stream - 0.5f * reachDown) * k;
            }
            if (f.legFrontHi != null) {
                // (0.3.4, gamefixes: horse animations 1/5) the legs bend: each knee (fore) folds the cannon back
                // and up as the leg swings through, each hock (hind) folds it forward - higher at the trot and the gallop,
                // a lift at the walk - and gives a touch through the stance as the weight comes over it. Lying down they
                // fold right under; rearing the forelegs paw; in a jump the forelegs tuck tight and the hind trail
                float[] off = footfalls(hg, hunter);
                float lift = switch (hg) { case 0 -> 0; case 1 -> 0.7f; case 2 -> 1.0f; case 3 -> 0.85f; default -> hunter ? 1.15f : 0.95f; } * Math.min(1, amp / 0.4f);
                float tau = (float) Math.PI * 2;
                float kfl = -flex(ph + off[0] * tau) * lift, kfr = -flex(ph + off[1] * tau) * lift;
                float kbl = flex(ph + off[2] * tau) * lift * 0.85f, kbr = flex(ph + off[3] * tau) * lift * 0.85f;
                if (paws) {
                    if(!cat && a.dogPose) System.arraycopy(a.dogLegs,0,pawAngles,0,8);
                    else for (int leg=0; leg<4; leg++)
                        PawGait.solve(pawAngles,leg,cat,ph/(2*(float)Math.PI),trot,
                                f.legH,f.kneeAt,reachDrop-1,pawWeight);
                    fl = pawAngles[0]*(1-fold)+1.45f*fold; kfl=pawAngles[1];
                    fr = pawAngles[2]*(1-fold)+1.45f*fold; kfr=pawAngles[3];
                    bl = pawAngles[4]*(1-fold)-1.35f*fold; kbl=pawAngles[5];
                    br = pawAngles[6]*(1-fold)-1.35f*fold; kbr=pawAngles[7];
                }
                if (dead) { kfl = kfr = -0.15f; kbl = kbr = 0.1f; }
                kfl = kfl * (1 - fold) - 2.35f * fold; kfr = kfr * (1 - fold) - 2.35f * fold;
                kbl = kbl * (1 - fold) + 2.0f * fold; kbr = kbr * (1 - fold) + 2.0f * fold;
                if (rear > 0) { float paw = (float) Math.sin(time * 7 + a.id); kfl -= rear * (1.0f + 0.5f * paw); kfr -= rear * (1.0f - 0.5f * paw); }
                // (0.4.0) the hunter's strike in its legs: the hind folded under it to spring, the fore braced; then the fore
                // pair flung out ahead and the hind driving straight back (the bear's one forepaw raking out and down)
                if (hunter && !dead && (crouch > 0 || lunge > 0)) {
                    if (sp == Species.BROWN_BEAR) {
                        float rake = lunge > 0 ? lunge : crouch * 0.4f;
                        fl += 1.9f * rake - 0.9f * lunge * lunge; kfl -= 1.1f * rake; fr += 0.6f * crouch - 0.2f * lunge;
                    } else {
                        fl += 0.2f * crouch + 0.95f * lunge; fr += 0.2f * crouch + 0.85f * lunge;   // (the fore held upright as the body tips forward)
                        bl += 0.35f * crouch - 0.65f * lunge; br += 0.35f * crouch - 0.6f * lunge;
                        kbl += 0.9f * crouch; kbr += 0.9f * crouch;
                        kfl += 0.25f * lunge; kfr += 0.25f * lunge;
                    }
                }
                // struck: the legs brace against it, spread to the side it was driven to
                if (hitK != 0) { fl -= hitFwd * 0.3f * hitK; fr -= hitFwd * 0.3f * hitK; bl += hitFwd * 0.2f * hitK; br += hitFwd * 0.2f * hitK; kbl += 0.4f * Math.abs(hitK); kbr += 0.4f * Math.abs(hitK); }
                if (airborne) {
                    float k = a.flying ? 1 : 0.8f;
                    kfl = kfl * (1 - k) - (2.0f - 1.5f * reachDown) * k; kfr = kfr * (1 - k) - (1.9f - 1.4f * reachDown) * k;
                    kbl = kbl * (1 - k) + (0.5f - 0.35f * stream) * k; kbr = kbr * (1 - k) + (0.6f - 0.35f * stream) * k;
                }
                jointed(rpg.combat.Gore.Part.ARM_L, f, true, vs, -f.legF[0], f.legF[1], f.legF[2], fl, kfl);
                jointed(rpg.combat.Gore.Part.ARM_R, f, true, vs, f.legF[0], f.legF[1], f.legF[2], fr, kfr);
                jointed(rpg.combat.Gore.Part.LEG_L, f, false, vs, -f.legB[0], f.legB[1], f.legB[2], bl, kbl);
                jointed(rpg.combat.Gore.Part.LEG_R, f, false, vs, f.legB[0], f.legB[1], f.legB[2], br, kbr);
            } else {
            // a lame animal carries the leg it lost the use of: the other three take the step
            limb(rpg.combat.Gore.Part.ARM_L, f.legFront, vs, -f.legF[0], f.legF[1], f.legF[2], fl, 0, 0);
            limb(rpg.combat.Gore.Part.ARM_R, f.legFront, vs, f.legF[0], f.legF[1], f.legF[2], fr, 0, 0);
            limb(rpg.combat.Gore.Part.LEG_L, f.legBack, vs, -f.legB[0], f.legB[1], f.legB[2], bl, 0, 0);
            limb(rpg.combat.Gore.Part.LEG_R, f.legBack, vs, f.legB[0], f.legB[1], f.legB[2], br, 0, 0);
            }
            float headP = sp==Species.DOG && a.dogPose ? a.headPitch : a.headPitch + (rear > 0 ? -0.4f * rear : 0) - lie * (dead ? 0.1f : 0.25f) + (float) Math.sin(ph * 2) * 0.05f * amp;
            // (0.4.0) a hunter at the gallop carries its head low and level; striking, the head goes down and back in the
            // wind-up and drives up and forward into the bite, a hard shake of it as the jaws close (the Dire Wolf's
            // savage); a blow jerks the head away from it
            if (hunter && !dead) {
                if (hg >= 3) headP += -0.12f - (float) Math.sin(ph * 2) * 0.04f * amp;
                if (sp != Species.BROWN_BEAR) headP += -0.32f * crouch + 0.42f * lunge;
                else headP += -0.2f * crouch + 0.25f * lunge;
            }
            if (hitK != 0) headP += -0.3f * Math.abs(hitK) + hitFwd * 0.25f * hitK;
            // a horse's head nods with its walk, holds steady at the trot, and swings down and up with each canter and gallop stride
            if (horseLike && hg > 0) headP += switch (hg) { case 1 -> 0.07f * (float) Math.sin(ph * 2); case 2 -> 0.015f * (float) Math.sin(ph * 2); default -> 0.13f * (float) Math.sin(ph + 1.2f); } + (hg >= 3 ? 0.12f : 0);
            float headY = a.headYaw;
            if (hunter && !dead && lunge > 0.25f) headY += 0.18f * (float) Math.sin(time * 34 + a.id) * lunge;
            if (sp == Species.BROWN_BEAR && !dead && lunge > 0) headY += 0.35f * lunge;
            if (hitK != 0) headY += -hitSide * 0.4f * hitK;
            limb(rpg.combat.Gore.Part.HEAD, dead ? f.headClosed : f.head, vs, f.neck[0], f.neck[1], f.neck[2], headP, headY, 0);
            // the tail: a dog's wag, a cow's switch, a cat's slow curl, a fox's brush streaming when it runs
            float wag = 0, droop = 0.35f;
            switch (sp) {
                case DOG -> { boolean happy = a.owned() && (a.goal == rpg.animal.Animal.Goal.SEEK || time - a.lastSound < 3) || a.goal == rpg.animal.Animal.Goal.FOLLOW; wag = (happy ? 0.7f : 0.15f) * (float) Math.sin(time * (happy ? 16 : 4)); droop = a.goal == rpg.animal.Animal.Goal.FLEE ? 1.1f : -0.5f; }
                case COW, HORSE -> { wag = 0.25f * (float) Math.sin(time * 1.3 + a.id); droop = sp == Species.HORSE ? 0.9f - amp * 0.5f : 1.2f; }
                case CAT, MOUNTAIN_LION -> { wag = 0.35f * (float) Math.sin(time * 0.9 + a.id); droop = sp == Species.CAT ? -0.6f : 0.8f; }
                case FOX, WOLF, COYOTE -> { wag = 0.12f * (float) Math.sin(time * 2 + a.id); droop = running ? 0.15f : 0.75f; }
                case PIG -> { wag = 0.4f * (float) Math.sin(time * 5 + a.id); droop = 0; }
                case DEER -> { boolean bolting = a.goal == rpg.animal.Animal.Goal.FLEE; wag = (bolting ? 0.1f : 0.25f) * (float) Math.sin(time * (bolting ? 9 : 2.2) + a.id); droop = bolting ? -1.0f : 0.55f; }
                default -> { }
            }
            if(!dead && a.companionSpecies()) {
                float reaction=(float)Math.max(0,1-(time-Math.max(a.lastPet,a.lastScold))/2.2);
                if(a.lastPet>a.lastScold) {
                    float greeting=sp==Species.DOG?.78f*(float)Math.sin(time*15):.28f*(float)Math.sin(time*3);
                    wag+=(greeting-wag)*reaction;
                    droop+=(-.94f-droop)*reaction;
                } else {
                    wag*=1-reaction;
                    droop+=(1.15f-droop)*reaction;
                }
            }
            limb(rpg.combat.Gore.Part.TAIL, f.tail, vs, f.tailAt[0], f.tailAt[1], f.tailAt[2], droop * (1 - lie * 0.5f), dead ? 0 : wag, 0);
            if (horseLike && a.saddled && !dead) saddle(f, vs);
        }
        if (!dead && lie < 0.5f) cmd.shadowBody(a.x, a.y, a.z, a.radius, a.height * (1 - lie * 0.5f));
    }

    private final Mat4 mf = new Mat4(), mp = new Mat4(), mb = new Mat4(), mc = new Mat4();
    private float mAlpha = 1, mGlow = 0;
    private boolean mDissolve;

    private static boolean metal(ItemDef d) { return d != null && d.tier != null && (d.tier.metal() || d.tier == Tier.CHAINMAIL); }

    /** The outer layer's material for a segment: whatever armor covers it. */
    private static ItemDef cover(Actor a, Seg s) {
        return switch (s) {
            case HEAD -> a.eq.def(Slot.HEAD);
            case TORSO, R_ARM_UP, L_ARM_UP -> a.eq.def(Slot.BODY);
            case R_ARM_LO, L_ARM_LO -> a.eq.def(Slot.HANDS) != null ? a.eq.def(Slot.HANDS) : a.eq.def(Slot.BODY);
            case R_LEG_UP, L_LEG_UP -> a.eq.def(Slot.LEGS);
            default -> a.eq.def(Slot.FEET) != null ? a.eq.def(Slot.FEET) : a.eq.def(Slot.LEGS);
        };
    }

    /** Where a sleeping NPC lies: the bed under their home, if they are in it; else null. */
    private Furniture sleeping(Rpg g, Npc n) {
        return n.bedK > 0 ? n.abed : null;   // Chris: Beds knows who's in what, and how far in
    }
    private static float easeBed(float k) { k = Math.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
    /** Chris: on his feet, sat on the edge, flat on his back, and everything between. It goes by the hips, that's what you do it with. */
    private void bedRoot(Actor a, Furniture bed, Body b) {
        float back = easeBed(a.bedK / .18f), sit = easeBed((a.bedK - .14f) / .24f), lie = easeBed((a.bedK - .4f) / .4f), yaw = bed.yaw(), fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw), rx = (float) Math.cos(yaw), rz = (float) -Math.sin(yaw);
        float hip = b.hipY() * Body.PX, seat = sit * (1 - lie), up = hip + (Furniture.SEAT - hip) * seat, ox = rx * a.bedOut, oz = rz * a.bedOut, out = (float) Math.atan2(-ox, -oz);
        float half = (Math.abs(rx) * bed.width() + Math.abs(rz) * bed.depth()) / 2, edge = Math.max(.3f, half - .2f), over = a.bedSide * Math.max(.2f, half * .45f);
        float sx = bed.x + ox * edge, sy = bed.floor + Furniture.MATTRESS, sz = bed.z + oz * edge;
        float lx = bed.x + fx * (.94f - hip) + rx * over, ly = bed.floor + Furniture.MATTRESS + b.torso[2] * Body.PX / 2, lz = bed.z + fz * (.94f - hip) + rz * over;
        float hx = a.x + (sx - a.x) * back, hy = a.y + hip + (sy - a.y - hip) * sit, hz = a.z + (sz - a.z) * back;   // back till it's behind his knees, then down. He was sitting on the air next to it
        hx += (lx - hx) * lie; hy += (ly - hy) * lie; hz += (lz - hz) * lie;
        // the short way round from sat to flat
        double from = a.yaw + Actor.wrap(out - a.yaw) * back, h = Math.sqrt(.5);
        double[] p = {0, Math.sin(from / 2), 0, Math.cos(from / 2)}, q = {Math.cos(yaw / 2) * h, Math.sin(yaw / 2) * h, -Math.sin(yaw / 2) * h, Math.cos(yaw / 2) * h};
        double dot = p[1] * q[1] + p[3] * q[3], sign = dot < 0 ? -1 : 1, ang = Math.acos(Math.min(1, Math.abs(dot))), sn = Math.sin(ang), wa = sn < 1e-4 ? 1 - lie : Math.sin((1 - lie) * ang) / sn, wb = (sn < 1e-4 ? lie : Math.sin(lie * ang) / sn) * sign;
        double x = p[0] * wa + q[0] * wb, y = p[1] * wa + q[1] * wb, z = p[2] * wa + q[2] * wb, w = p[3] * wa + q[3] * wb;
        root.identity(); float[] r = root.m;
        r[0] = (float) (1 - 2 * (y * y + z * z)); r[1] = (float) (2 * (x * y + w * z)); r[2] = (float) (2 * (x * z - w * y));
        r[4] = (float) (2 * (x * y - w * z)); r[5] = (float) (1 - 2 * (x * x + z * z)); r[6] = (float) (2 * (y * z + w * x));
        r[8] = (float) (2 * (x * z + w * y)); r[9] = (float) (2 * (y * z - w * x)); r[10] = (float) (1 - 2 * (x * x + y * y));
        r[12] = hx - r[4] * up; r[13] = hy - r[5] * up; r[14] = hz - r[6] * up;
        root.scale(Body.PX, Body.PX, Body.PX);
    }

    private final Mat4 root = new Mat4(), seg = new Mat4(), lap = new Mat4();

    /**
     * Draws a human: the figure posed by the rig at the actor (or lying in a bed), its hair and facial hair, skirt or
     * cape, and what its hands hold. In first person the whole body is drawn but the head (which still throws its
     * shadow): looking down, the player sees their own chest, legs and feet carrying them; and the eyes the rig posed
     * are handed to the camera.
     */
    public void human(Actor a,Appearance look,float dt,Furniture bed) {
        float previous=charTint;charTint=1-a.charred*(a instanceof rpg.animal.Animal ? 0.86f : 0.7f);
        try { humanModel(a,look,dt,bed); } finally { charTint=previous; }
    }
    private void humanModel(Actor a, Appearance look, float dt, Furniture bed) {
        Body b = Body.of(look);
        if (a.poseReset) { anim.remove(a.id); a.poseReset = false; }
        Rig.State st = anim.computeIfAbsent(a.id, k -> new Rig.State());
        rig.chill = sceneGame == null || sceneGame.weatherSystem == null ? 0 : Math.max(0, Math.min(1, (6 - sceneGame.weatherSystem.temperature()) / 10f));
        a.armOff = gore == null ? 0 : (gore.lost(a, rpg.combat.Gore.Part.ARM_R) ? 1 : 0) + (gore.lost(a, rpg.combat.Gore.Part.ARM_L) ? 2 : 0);
        rig.pose(a, st, dt, clock, bed != null);
        if (a.id == probeId) {
            // the review's twitch probe: knees, ankles and hands in figure space (pixels), and the feet in the world
            int k = 0;
            for (Seg s : new Seg[]{Seg.R_LEG_LO, Seg.L_LEG_LO, Seg.R_ARM_LO, Seg.L_ARM_LO}) { float[] m = rig.seg[s.ordinal()]; probe[k++] = m[12]; probe[k++] = m[13]; probe[k++] = m[14]; }
            for (int h = 0; h < 2; h++) { probe[k++] = rig.hand[h][0]; probe[k++] = rig.hand[h][1]; probe[k++] = rig.hand[h][2]; }
            probe[18] = rig.pelvis[1]; probe[19] = rig.debugA; probe[20] = rig.debugB;
            probeFresh = true;
        }
        int[][] fig = figure(a, look);
        float shade = 1 + a.cs.flash * 0.8f;
        if (bed != null) bedRoot(a, bed, b);
        else if (a.riding != 0 && sceneGame != null && sceneGame.animals != null && sceneGame.animals.byId(a.riding) instanceof rpg.animal.Animal mount
                && clock - mount.seatAt < 0.25 && a.mountPhase >= 1) {
            // (0.3.3) in the saddle: carried by the mount's drawn body, so the rider rises, rocks and banks with it
            System.arraycopy(mount.seatDelta, 0, root.m, 0, 16);
            root.translate(a.x, a.y, a.z).rotateY(a.yaw).scale(Body.PX, Body.PX, Body.PX);
        } else if (a.proneTilt > 0.01f) {
            // (dark.law.Arrests) taken down: the figure laid forward about its hips to the ground, face down
            float pivot = 0.95f, k = a.proneTilt, centre = pivot + (0.17f - pivot) * k;
            // a body on its back or side lies a little higher on the shoulder blades and the arm than one face down
            centre += 0.06f * k * (float) Math.abs(Math.sin(a.proneTwist * 0.5f));
            root.identity().translate(a.x, a.y + centre, a.z).rotateY(a.proneYaw).rotateX(-k * 1.53f).rotateY(a.proneTwist).translate(0, -pivot, 0).scale(Body.PX, Body.PX, Body.PX);
        } else if (a.swimTilt > 0.01f || a.swimPose > 0.01f) {
            // (0.3.4) in the water: the figure laid toward the horizontal about its hips (swimming flat out, the swimmer's
            // small box carries it low), or tipped a little forward treading water
            float pivot = 0.95f, centre = pivot + (0.30f - pivot) * a.swimPose;
            root.identity().translate(a.x, a.y + centre, a.z).rotateY(a.yaw).rotateX(-a.swimTilt).translate(0, -pivot, 0).scale(Body.PX, Body.PX, Body.PX);
        } else if (a instanceof Npc sun && sun.leisure==Npc.Leisure.SUNBATHE && sun.alive && sun.restraint==0) {
            float k=sun.leisureBlend*sun.leisureBlend*(3-2*sun.leisureBlend);
            if(k>.45f) {
                propBase.identity().translate(a.x,a.y+.011f,a.z).rotateY(a.yaw);
                detail(0,0,0,1.04f,.018f,2.18f,0x477D91);
                for(float end:new float[]{-.91f,.91f}) detail(0,.01f,end,1.04f,.006f,.09f,0xF0DFB6);
            }
            float angle=k*1.56f;
            float pivot=.88f;
            root.identity().translate(a.x,a.y+pivot*(float)Math.cos(angle)+.225f*k,a.z)
                    .rotateY(a.yaw).rotateX(angle).translate(0,-pivot,0).scale(Body.PX,Body.PX,Body.PX);
        } else root.identity().translate(a.x, a.y, a.z).rotateY(a.yaw).scale(Body.PX, Body.PX, Body.PX);
        if (bed == null) keepPose(a, b);
        if (bed == null) { float[] hw = world(rig.hand[0]); a.hand[0] = hw[0]; a.hand[1] = hw[1]; a.hand[2] = hw[2]; a.handAt = clock; hw = world(rig.hand[1]); System.arraycopy(hw, 0, a.offHand, 0, 3); }
        // a rod's line: from its tip down to a float riding on the water at the spot, bobbing (and dipping as it bites)
        if (bed == null && Rig.fishing(a) == rpg.item.Items.FISHING_ROD && a.working.target instanceof rpg.objects.Node spot) {
            float[] tip = world(new float[]{rig.hand[0][0] + rig.itemDir[0][0] * 34, rig.hand[0][1] + rig.itemDir[0][1] * 34, rig.hand[0][2] + rig.itemDir[0][2] * 34});
            var w = a.working;
            float bite = w.duration - w.t < 0.8f ? 0.06f * (float) Math.sin(clock * 30) - 0.05f : 0;
            float[] bob = {spot.x + (float) Math.sin(a.id) * 0.4f, spot.y - 0.02f + 0.025f * (float) Math.sin(clock * 2.1) + bite, spot.z + (float) Math.cos(a.id) * 0.4f};
            float cast = Math.min(1, w.t / 0.55f);
            if (cast >= 1) {
                limb(tip, bob, 0.009f, 0.009f, 0, 0xF2F0EA, 1, 0.6f, 0);
                m.identity().translate(bob[0], bob[1], bob[2]).scale(0.07f, 0.09f, 0.07f); put(box, 0xD83A2A, 1, 0.5f, 0);
                m.identity().translate(bob[0], bob[1] + 0.06f, bob[2]).scale(0.05f, 0.04f, 0.05f); put(box, 0xF2EFE6, 1, 0.5f, 0);
            }
        }
        if (a instanceof rpg.actor.Player pl) {
            float[] e = world(rig.eye);
            pl.headX = e[0] - a.x; pl.headY = e[1] - a.y; pl.headZ = e[2] - a.z; pl.headYaw = a.yaw; pl.headValid = true;
        }
        boolean[] gone = goneSegs(a);
        for (Seg s : Seg.values()) {
            int flags = 0;
            segMatrix(rig.seg[s.ordinal()]);
            if (gone[s.ordinal()]) { if (isRoot(s)) stump(s, fig, shade); continue; }
            // (0.5.1, Soak) clothes wet through: the body's cloth drawn darker and with a sheen (the face left as it is)
            float wet = s == Seg.HEAD ? 0 : a.wet, dark = 1 - SOAK_DARK * wet, rough = 0.85f - SOAK_SHEEN * wet;
            // (0.5.1, Soak) mud splashed up the legs: the shins caked, the thighs flecked, an earthen brown
            float mud = a.mud <= 0 ? 0 : s == Seg.R_LEG_LO || s == Seg.L_LEG_LO ? a.mud : s == Seg.R_LEG_UP || s == Seg.L_LEG_UP ? a.mud * 0.3f : 0;
            float mr = 1 + 0.05f * mud, mg = 1 - 0.2f * mud, mb = 1 - 0.48f * mud;
            // (0.5.2) rock dust from the mine over the clothes: the chest, the arms and the hands greyed and paled, the legs a little
            float du = a.dust <= 0 || s == Seg.HEAD ? 0 : a.dust * (s == Seg.TORSO || s == Seg.R_ARM_LO || s == Seg.L_ARM_LO ? 1f : s == Seg.R_ARM_UP || s == Seg.L_ARM_UP ? 0.8f : 0.45f);
            if (du > 0) { float lift = 1 + 0.16f * du; mr *= lift * (1 - 0.06f * du); mg *= lift * (1 - 0.09f * du); mb *= lift * (1 - 0.2f * du); }
            float gr = shade * dark * mr, gg = shade * dark * mg, gb = shade * dark * mb, ge = 0;
            boolean masked = s == Seg.HEAD && look.mask == Appearance.MASK_BALACLAVA;
            boolean textile = switch (s) {
                case HEAD -> masked;
                case TORSO -> (look.bare & Appearance.BARE_TOP) == 0;
                case L_LEG_UP, R_LEG_UP -> (look.bare & Appearance.BARE_LEGS) == 0;
                default -> false;
            };
            int weave = AstrattoNative.MODEL_TEXTILE;
            float surface = s == Seg.HEAD && look.mask == 0 ? .65f : rough;
            put(fig[0][s.ordinal()], textile ? flags | weave : flags, gr, gg, gb, ge, 1, surface, 0);
            ItemDef c = cover(a, s);
            boolean met = metal(c);
            boolean jacket = look.outer != 0 && (s == Seg.TORSO || s == Seg.L_ARM_UP || s == Seg.R_ARM_UP ||
                    s == Seg.L_ARM_LO || s == Seg.R_ARM_LO);
            put(fig[1][s.ordinal()], jacket && !met ? flags | weave : flags, gr, gg, gb, ge, 1, met ? 0.42f : rough, met ? 0.65f : 0);
        }
        {
            // hair and facial hair: the head-unit meshes, on the head (8 pixels a side, its middle 4 up from the neck);
            // long hair hangs from the neck down the back and over the shoulders - from the head, so it moves with it
            float[] hm = rig.seg[Seg.HEAD.ordinal()];
            boolean headless = gone[Seg.HEAD.ordinal()];
            if (!headless) {
                System.arraycopy(hm, 0, seg.m, 0, 16); headBase.set(root).mul(seg); tailTurn = a.alive ? (float) Math.atan2(hm[8], hm[10]) : 0;
                headUnits(a, look, b, eyesShut(a, bed != null && a.bedK > .8f) || a.alive && Faces.blinking(a, clock, Faces.mood(sceneGame, a)), false);
            }
            garments(a, look, b);
            if (a.snowy > 0.03f) snowOn(a, b, headless);
            ItemDef cape = a.eq.def(Slot.CAPE);
            // (0.4.5) an overcoat is worn, not hung: its sleeves and body painted (Skin), its long skirts built (garments)
            if (cape != null && "overcoat".equals(Garments.shape(cape))) cape = null;
            if (cape != null) {
                float speed = (float) Math.hypot(a.vx, a.vz);
                // the cape itself (a skillcape in its colours, its emblem on the back), hung from the shoulders and
                // streaming back as the body goes faster
                float sway = -(0.08f + 0.42f * Math.min(1, speed / 6f)) - 0.04f * (float) Math.sin(clock * 2.3 + a.id);
                // (0.5.1, gamefixes: systems interconnected - the wind) out in the open the wind takes it: blown back off the
                // shoulders into a headwind, lifted less from behind, and fluttering with the gusts
                if (sceneGame != null && sceneGame.timeSystem != null && sceneGame.timeSystem.weather != null
                        && sceneGame.vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.eyeY() + 1), (int) Math.floor(a.z)) > 0.6f) {
                    var wd = sceneGame.timeSystem.weather;
                    float head = -(wd.windX * -(float) Math.sin(a.yaw) + wd.windZ * -(float) Math.cos(a.yaw)) / 9.5f;   // + into the face
                    float strength = (float) Math.min(1.4, Math.hypot(wd.windX, wd.windZ) / 9.5f);
                    sway -= CAPE_WIND * Math.max(-0.5f, Math.min(1.2f, head)) + CAPE_FLUTTER * strength * (float) Math.sin(clock * (5.5 + 2 * strength) + a.id * 1.3);
                }
                System.arraycopy(rig.seg[Seg.TORSO.ordinal()], 0, seg.m, 0, 16);
                m.set(root).mul(seg).translate(0, b.torso[1] + 0.2f, b.torso[2] * b.depth / 2f + 0.25f).rotateX(sway).scale(1 / Body.PX, 1 / Body.PX, 1 / Body.PX);
                drawItem(cape, 0);
            }
            // worn containers ride on the body: the backpack on the back, the pouch at the right hip
            ItemDef pack = a.eq.def(Slot.BACK), pouch = a.eq.def(Slot.BELT);
            if (pack != null) torsoItem(rig.seg[Seg.TORSO.ordinal()], pack, 0, b.torso[1] * 0.2f, b.torso[2] * b.depth / 2f + (cape != null ? 0.45f : 0.05f), 0, false);
            // David: the duffel's across his back, or under the backpack if he's got both, strap round the chest
            ItemDef duffel = a.eq.def(Slot.DUFFEL);
            if (duffel != null) {
                float back = b.torso[2] * b.depth / 2f;
                System.arraycopy(rig.seg[Seg.TORSO.ordinal()], 0, seg.m, 0, 16);
                m.set(root).mul(seg).translate(0, pack != null ? -.6f : b.torso[1] * .45f, back + (pack != null ? .5f : .25f)).rotateZ(pack != null ? 0 : .5f).scale(1 / Body.PX, 1 / Body.PX, 1 / Body.PX); drawItem(duffel, 0);
                m.set(root).mul(seg).translate(0, .1f, 0).scale(b.torso[0] * b.girth / 8f / Body.PX * 1.06f, b.torso[1] / 12f / Body.PX * 1.02f, b.torso[2] * b.depth / 4f / Body.PX * 1.12f); drawItem(STRAP, 0);
            }
            // a belt piece (a pouch) at the hip
            if (pouch != null) torsoItem(rig.seg[Seg.TORSO.ordinal()], pouch, -(b.torso[0] * b.girth / 2f + 0.05f), 0.4f, 0, (float) -Math.PI / 2, false);
            // worn arrows ride in a quiver over the right shoulder blade, beside a pack if there is one
            ItemDef ammo = a.eq.def(Slot.AMMO);
            if (ammo != null) torsoItem(rig.seg[Seg.TORSO.ordinal()], ammo, -b.torso[0] * b.girth * 0.28f, b.torso[1] * 0.45f, b.torso[2] * b.depth / 2f + (pack != null ? 0.9f : 0.35f) + (cape != null ? 0.4f : 0), 0.35f, false);
            // jewellery: a necklace lies round the neck and down the breastbone to its pendant
            ItemDef neck = a.eq.def(Slot.NECK);
            if (neck != null) necklace(rig.seg[Seg.TORSO.ordinal()], b, neck);
            if (a.lei) lei(rig.seg[Seg.TORSO.ordinal()], b);
        }
        // (0.2.2) put away, the hands are empty and the weapons ride on the body (sheathed() below)
        boolean inHand = a.inHand(clock), offInHand = a.inHand(clock, 1);
        ItemDef main = Rig.repairing(a)?rpg.item.Items.HAMMER:inHand ? a.main() : null, off = Rig.repairing(a) || !offInHand ? null : a.off();
        var stowed = a.stowing(clock);
        if (stowed != null) main = stowed.def;
        boolean lifting = a.lifting(clock), lifted = lifting && a.lifting.stack == a.eq.get(Slot.MAIN);
        if ((!inHand || !offInHand)) sheathedItems(a, b, !inHand && !a.swapping() && !lifted, !offInHand);
        // on the floor till the fingers close on it, then up with the hand
        if (lifting) {
            if (clock - a.grabAt < Actor.Reach.PICKUP.contact) object(sceneGame, a.lifting, 0);
            else {
                int h = main == null || main.family == Family.BOW ? 0 : 1;
                held(a.lifting.stack.def, world(rig.hand[h]), worldDir(rig.itemDir[h]), a.yaw, false);
            }
        }
        if (slungItems != null) slung(a, b, !inHand && a.main() != null && a.main().family == Family.CROSSBOW);
        if (a.entry == Actor.Entry.RAM && a.entering(clock) || clock < a.ramUntil) ramProp(a, b);
        boolean bow = main != null && main.family == Family.BOW;
        for (int k = 0; k < 2; k++) {
            ItemDef holds = bow ? (k == 1 ? main : null) : k == 0 ? main : off;
            if (gone[(k == 0 ? Seg.R_ARM_LO : Seg.L_ARM_LO).ordinal()]) continue;
            float[] grip = world(rig.hand[k]), dir = worldDir(rig.itemDir[k]);
            float yaw = a.yaw;
            if (k == 0 && holds == null && a.using(clock) > .5f && (a.use == Actor.Use.CURL || a.use == Actor.Use.CARD)) {
                m.identity().translate(grip[0], grip[1], grip[2]).rotateY(yaw);
                if (a.use == Actor.Use.CURL) drawLayers("smart:dumbbell", SmartModels::dumbbell); else drawLayers("smart:card", SmartModels::card);
            }
            if (k == 0 && holds == null && a.use == Actor.Use.COUNT && a.using(clock) > .4f && a.useTill - clock > .38) {
                m.identity().translate(grip[0], grip[1], grip[2]).rotateY(yaw).rotateX(-.45f);
                drawLayers("cash:lift", Props::heldCash);
            }
            if (a.reachKind == Actor.Reach.GIVE && holds == null && a.carryBody == 0 && (a.passing != null || a.passingCash)
                    && k == (main == null || main.family == Family.BOW ? 0 : 1) && clock >= a.grabAt && clock - a.grabAt < Actor.Reach.GIVE.end - .05) {
                m.identity().translate(grip[0], grip[1], grip[2]).rotateY(yaw).rotateX(.12f);
                if (a.passingCash) drawLayers("cash:lift", Props::heldCash); else drawItem(dark.econ.Drug.of(a.passing.def) != null ? DrugModels.look(a.passing) : a.passing.def, 0);
            }
            if (a.reachKind == Actor.Reach.CASH && holds == null && a.carryBody == 0
                    && k == (main == null || main.family == Family.BOW ? 0 : 1)) {
                double elapsed = clock - a.grabAt;
                if (elapsed >= Actor.Reach.CASH.contact && elapsed < Actor.Reach.CASH.end - 0.052f) {
                    float fold = Math.clamp((float)(elapsed - Actor.Reach.CASH.release) * 5, 0, 1);
                    m.identity().translate(grip[0], grip[1], grip[2]).rotateY(yaw).rotateX(0.12f - 1.13f * fold);
                    if(a.receivedLot==null) { if (a.wad) drawLayers("cash:wad", Props::cashWad); else drawLayers("cash:lift", Props::heldCash); }
                    else drawItem(DrugModels.look(a.receivedLot),0);
                }
            }
            if (holds != null && a.carryBody == 0 && clock - a.throwAt >= 0.45 && !(a instanceof Npc n && n.goal == Brain.Goal.AID && clock < n.lootUntil)) {
                // a shield on the forearm: carried face-out at the side; raised in guard (or seen through the eyes) its face
                // turned to the front, where the blows come from
                if (holds.family == Family.SHIELD) {
                    m.frame(grip,dir,worldDir(rig.itemAcross[k]));
                    if(heldScale!=1)m.scale(heldScale,heldScale,heldScale);
                    drawItem(holds,0);
                }
                else if (holds.family == Family.BOW) heldBow(holds, grip, dir, yaw, a.cs.draw, world(rig.hand[0]));
                else if (holds.family == Family.CROSSBOW) {
                    // (0.3.0, gamefixes: crossbows did not display in third person) the prod lies level across the stock
                    // whichever way it points: framed against the body's forward, a crossbow carried pointing ahead had no
                    // side to lie along and was drawn edge-on, a stick in the hands
                    float ax = dir[2], az = -dir[0], al = (float) Math.hypot(ax, az);
                    float[] across = k == 0 && holds.gunGrip != 0 ? worldDir(rig.itemAcross[0]) : al > 1e-3f ? new float[]{ax / al, 0, az / al} : right(yaw);
                    m.frame(grip, dir, across);
                    if (heldScale != 1) m.scale(heldScale, heldScale, heldScale);
                    if (k == 0 && gunLook != null) {
                        var held = stowed == null ? a.eq.get(Slot.MAIN) : stowed;
                        ItemDef gun = gunLook.apply(held);
                        drawGun(gun, GunHolds.phase(holds, a, clock, held));
                        float[] tip = barrelEnd(gun), end = new float[3];
                        m.transformPoint(tip[0], tip[1], tip[2], end);
                        System.arraycopy(end, 0, a.muzzle, 0, 3); System.arraycopy(dir, 0, a.muzzle, 3, 3); a.muzzleAt = clock;
                    }
                    else drawItem(holds, 0);
                }
                else {
                    var on = a.eq.get(k == 0 ? Slot.MAIN : Slot.OFF);
                    bladeRed = on != null && on.def == holds ? on.red : 0;
                    try { held(holds, grip, dir, yaw, true); } finally { bladeRed = 0; }   // carried edge-forward
                }
                if (holds.family == Family.TORCH) torchFlame(a, grip, dir);
                if(k==0 && holds.family==Family.CROSSBOW && sceneGame!=null &&
                        rpg.ai.Stealth.lampOn(sceneGame, a, a.eq.get(Slot.MAIN)) &&
                        (sceneGame.city!=null && sceneGame.city.raids.entryLamp(a) ? sceneGame.city.raids.lampDrawn(a,camX,camY,camZ) : rpg.ai.Stealth.daylight(sceneGame.state.hourOfDay())<.38f)) {
                    var hit=sceneGame.vox.ray(grip[0],grip[1],grip[2],dir[0],dir[1],dir[2],18,false);
                    // whoever's stood in it gets it in the face. nobody, and no wall: it still washes over the road
                    float far=hit.hit ? hit.dist : 11, lx=hit.x+.22f*hit.nx, ly=hit.y+.22f*hit.ny, lz=hit.z+.22f*hit.nz;
                    if(!hit.hit) { lx=grip[0]+dir[0]*far; ly=Math.max(rpg.world.Ground.at(lx,grip[2]+dir[2]*far)+.5f,grip[1]+dir[1]*far-.9f); lz=grip[2]+dir[2]*far; }
                    for(Actor o:sceneGame.actors()) {
                        if(o==a || !o.alive) continue;
                        float ox=o.x-grip[0], oz=o.z-grip[2], along=ox*dir[0]+oz*dir[2];
                        if(along<.8f || along>=far || Math.abs(ox*dir[2]-oz*dir[0])>.6f || Math.abs(grip[1]+dir[1]*along-o.y-1)>1.3f) continue;
                        far=along; lx=o.x-dir[0]*.75f; ly=o.y+1.35f; lz=o.z-dir[2]*.75f;
                    }
                    float power=3.4f/(1+.012f*far*far);
                    pointLight(lx,ly,lz,.75f+.145f*far+(hit.hit ? 0 : 1.6f),power*.88f,power*.94f,power,
                            a==sceneGame.player?AstrattoNative.LIGHT_SHADOW:0);
                }
            }
            if (holds==null && a.smoking!=null) smokingProp(a,k,grip,yaw);
            if (holds==null && a instanceof Npc scribe && scribe.habit==dark.ai.Habits.Habit.NOTES && !scribe.reacting) {
                float nt=(float)(clock-scribe.habitAt);
                if(nt>.4f && nt<scribe.habit.seconds-.45f) {
                    propBase.identity().translate(grip[0],grip[1],grip[2]).rotateY(yaw).rotateX(.62f);
                    if(k==1) { detail(.05f,.15f,-.05f,.19f,.25f,.022f,0x23262B); detail(.05f,.145f,-.034f,.168f,.222f,.014f,0xF1ECDC); for(int i=0;i<5;i++) detail(.035f,.215f-i*.034f,-.0255f,.115f,.007f,.003f,0x5B6472); }
                    else { propBase.rotateZ(.5f); detail(0,.13f,-.03f,.02f,.19f,.02f,0x1D3557); detail(0,.03f,-.03f,.021f,.03f,.021f,0xC9CCD1); }
                }
            }
            if (holds==null && a.drugAction!=null) {
                var action=a.drugAction;
                float phase=action.phase();
                if(phase>.14f && phase<.87f) {
                    propBase.identity().translate(grip[0],grip[1],grip[2]).rotateY(yaw);
                    if(k==1 && (!action.use || phase<.43f)) {
                        m.set(propBase).rotateX(-.4f);
                        drawItem(DrugModels.look(!action.use && phase>=.72f?action.after:action.before),0);
                    } else if(k==0 && action.use && phase>.32f && phase<.72f) {
                        if(action.drug==dark.econ.Drug.WEED && phase>.46f) {
                            propBase.translate(0,.045f,-.035f).rotateZ(1.52f);
                            detail(0,0,0,.026f,.14f,.026f,0xEFE2BE);
                            detail(0,.07f,0,.021f,.012f,.021f,0x61753D);
                        } else {
                            m.set(propBase).translate(0,.046f,-.025f).scale(.67f,.67f,.67f);
                            drawItem(DrugModels.look(action.single),0);
                        }
                    }
                }
            }
            if (k==0 && holds==null && a instanceof Npc guest && guest.leisureBlend>.35f) {
                switch(guest.leisure) {
                    case READ, MAP -> paperProp(guest,grip,world(rig.hand[1]),yaw);
                    case DRINK -> held(rpg.item.Items.WATER_BOTTLE,grip,dir,yaw,true);
                    default -> {}
                }
            }
            // Chris: lunch goes in the other hand while this hand does business
            int spare = a.reachKind == Actor.Reach.GIVE && clock >= a.grabAt && clock - a.grabAt < Actor.Reach.GIVE.end ? 1 : 0;
            if (k == spare && holds == null && a.shopping != null && (a.using(clock) <= 0 || a.use == Actor.Use.SHELF)) held(a.shopping, grip, dir, yaw, true);   // Jim
            if (k == 0 && holds == null && a.phoneUp > 0.4f) phoneProp(a, grip, dir, yaw);
            if (k == spare && holds == null && a.inHand != null && a.phoneUp <= .4f) { boolean glass = dark.item.CityItems.cocktail(a.inHand) && Rig.eating(a) < 0, shown = a.act != null && a.actNow(clock) > .3f && switch (a.act) { case HOLD_UP, SHOW, GIVE, TAKE, SLIP -> true; default -> false; };
                if (shown) { float[] r = right(yaw); m.frame(grip, new float[]{0, 1, 0}, new float[]{-r[0], -r[1], -r[2]}); drawItem(a.inHand, 0); }   // Hoodie: showing you somethin' means you get the front of it, not the edge
                else held(a.inHand, grip, glass ? new float[]{0, 1, 0} : dir, yaw, true); }   // a full glass stays the right way up
            // (0.3.2) a drink in hand at a diner's table (Rig lifts it to the mouth now and then)
            if (k == spare && holds == null && a instanceof Npc diner) {
                // what they're eating, in the hand they're eating it with
                if (Rig.eating(a) >= 0 && a.working.action.equals("eat")) held(dark.item.CityItems.SANDWICH, grip, dir, yaw, true);
                else if (diner.settled() && Rig.dining(diner)) held(rpg.item.Items.WATER_BOTTLE, grip, dir, yaw, true);
                else if (dark.role.Grub.carrying(diner)) held(dark.item.CityItems.PACKAGE, grip, dir, yaw, true);
                else if (dark.ai.Rubbish.carrying(diner)) held(dark.item.CityItems.TRASH_BAG, grip, new float[]{0, 1, 0}, yaw, true);   // Jim: hangs, whichever way his hand's pointing
            }
            ItemDef ammo = a.eq.def(Slot.AMMO);
            if (k == 0 && ammo != null) {
                if (bow && a.cs.draw > 0 && ammo.family == Family.ARROW) held(ammo, grip, dir, yaw, false);
                else if (main != null && main.family == Family.CROSSBOW && a.cs.reload <= 0 && ammo.family == Family.BOLT)
                    held(ammo, add(grip, dir, 0.1f), dir, yaw, false);
            }
            // a ring on the right hand: a glint of gold (and its stone) at the knuckles
            ItemDef ring = k == 0 ? a.eq.def(Slot.RING) : null;
            if (ring != null && (a.eq.def(Slot.HANDS) == null || "cuff".equals(Garments.shape(a.eq.def(Slot.HANDS))))) {
                // (0.5.2) a ring in its own metal (the regalia's gold, platinum or bronze), a signet broader, its bezel larger
                boolean big = "signet".equals(Garments.shape(ring));
                int band = ring.wear != null ? ring.color : 0xE2B640;
                m.identity().translate(grip[0] - dir[0] * 0.03f, grip[1] - dir[1] * 0.03f, grip[2] - dir[2] * 0.03f).rotateY(yaw).scale(big ? 0.06f : 0.05f, big ? 0.04f : 0.03f, big ? 0.06f : 0.05f);
                put(box, band, 1, 0.3f, 0.85f);
                if (ring.gemColor != 0) { float gs = big ? 0.036f : 0.026f; m.identity().translate(grip[0] - dir[0] * 0.03f, grip[1] - dir[1] * 0.03f + (big ? 0.03f : 0.022f), grip[2] - dir[2] * 0.03f).scale(gs, 0.02f, gs); put(box, ring.gemColor, 1.3f, 0.15f, 0.1f); }
            }
        }
    }

    // ------------------------------------------------------------------ gore: lost parts, stumps, severed limbs
    /** Which of a figure's segments are gone (Gore): the head, an arm (both its segments), a leg. */
    private boolean[] goneSegs(Actor a) {
        boolean[] out = new boolean[CharModel.SEGS];
        if (gore == null) return out;
        var w = gore.wounds.get(a.id);
        if (w == null || !w.any()) return out;
        for (var p : rpg.combat.Gore.Part.values()) if (w.lost(p)) for (Seg s : segsOf(p)) out[s.ordinal()] = true;
        return out;
    }

    private static Seg[] segsOf(rpg.combat.Gore.Part p) {
        return switch (p) {
            case HEAD -> new Seg[]{Seg.HEAD};
            case ARM_R -> new Seg[]{Seg.R_ARM_UP, Seg.R_ARM_LO};
            case ARM_L -> new Seg[]{Seg.L_ARM_UP, Seg.L_ARM_LO};
            case LEG_R -> new Seg[]{Seg.R_LEG_UP, Seg.R_LEG_LO};
            case LEG_L -> new Seg[]{Seg.L_LEG_UP, Seg.L_LEG_LO};
            default -> new Seg[0];
        };
    }

    private static boolean isRoot(Seg s) { return s == Seg.HEAD || s == Seg.R_ARM_UP || s == Seg.L_ARM_UP || s == Seg.R_LEG_UP || s == Seg.L_LEG_UP; }

    /**
     * What's left where a part was: a torn few inches of the sleeve or trouser leg still on the joint, raw meat at the
     * end of it (the current matrix is the lost segment's). A neck is only the meat.
     */
    private void stump(Seg s, int[][] fig, float shade) {
        // Adam: the real thing's in with the figure. What's under here only shows for the frame or two until that's built
        if (fig[2][s.ordinal()] != 0) {
            put(fig[2][s.ordinal()], 0, shade, shade, shade, 0, 1, .8f, 0);
            if (fig[3][s.ordinal()] != 0) put(fig[3][s.ordinal()], 0, shade, shade, shade, 0, 1, .85f, 0);
            return;
        }
        float cut = 0, wide = 3.9f;
        if (s != Seg.HEAD) {
            boolean arm = s == Seg.R_ARM_UP || s == Seg.L_ARM_UP;
            float keep = arm ? 0.42f : 0.3f, top = arm ? Body.ARM_TOP : 0, end = arm ? Body.ARM_CUT : -Body.THIGH;
            cut = top + (end - top) * keep; wide = 4.1f;
            stub.set(m);
            m.translate(0, top * (1 - keep), 0).scale(1, keep, 1);
            put(fig[0][s.ordinal()], 0, shade, shade, shade, 0, 1, 0.8f, 0);
            put(fig[1][s.ordinal()], 0, shade, shade, shade, 0, 1, 0.8f, 0);
            m.set(stub).translate(0, cut - 0.35f, 0);
        }
        m.scale(wide, 9, wide);
        put(mesh("wound", Meshes::wound), 0xFFFFFF, 1, 0.3f, 0);
    }
    private final Mat4 stub = new Mat4();

    /** The game's wounds (set by the scene each frame; null in the creator). */
    private rpg.combat.Gore gore;
    /** How many of the game's stains have been laid as decals. */
    private int stainsLaid, sootLaid;

    /** Severed limbs where their rigid bodies lie, each drawn from its owner's own figure. */
    private void limbs(Rpg g) {
        for (var k : g.gore.chunks) {
            Snapshots.Rigid r = g.lastRigids.body(k.body);
            if (r == null) continue;
            r.matrix(m16); System.arraycopy(m16, 0, m.m, 0, 16);
            m.scale(k.w, k.h, k.d);
            put(faceBit(), k.rgb, 1, .35f, 0);
        }
        if (g.city != null) for (var br : g.city.breaches.byDoor.values()) if (br.setAt >= 0 && !br.open) {
            // a strip of something nasty and a little red light
            float[] at = br.chargeAt();
            propBase.identity().translate(at[0], at[1], at[2]).rotateY(at[3]);
            detail(0, 0, 0, .1f, .42f, .04f, 0x4C5038);
            detail(0, .12f, .004f, .15f, .035f, .042f, 0x1C1D1F); detail(0, -.12f, .004f, .15f, .035f, .042f, 0x1C1D1F);
            detail(0, .02f, .028f, .055f, .07f, .022f, 0x202226);
            if (clock * (3 + 5 * Math.min(1, clock - br.setAt)) % 1 < .5) detail(0, .035f, .042f, .014f, .014f, .008f, 0xFF2A1C);
        }
        for (var l : g.gore.limbs) {
            Snapshots.Rigid r = g.lastRigids.body(l.body);
            if (r == null) continue;
            if (l.species != null) {
                // an animal's part: its own figure part, its middle where the rigid body is, and the cut end dark
                var af = AnimalModels.of(l.species, l.variant);
                ItemModels.Model md = switch (l.part) {
                    case HEAD -> af.headClosed; case TAIL -> af.tail;
                    case ARM_R, ARM_L -> af.bird ? af.wing : af.legFront;
                    default -> af.bird ? af.legFront : af.legBack;
                };
                if (md == null) continue;
                r.matrix(m16);
                System.arraycopy(m16, 0, body.m, 0, 16);
                float vs = AnimalModels.PX * l.scale;
                var vm = md.vox();
                part(md, vs, -(vm.sx / 2f - md.gx()), -(vm.sy / 2f - md.gy()), -(vm.sz / 2f - md.gz()), 0, 0, 0);
                m.set(body).translate((md.gx() - vm.sx / 2f) * vs, (md.gy() - vm.sy / 2f) * vs, (md.gz() - vm.sz / 2f) * vs);
                if (l.part == rpg.combat.Gore.Part.HEAD || l.part == rpg.combat.Gore.Part.TAIL) m.rotateX((float) Math.PI / 2);
                m.scale(Math.min(0.3f, vm.sx * vs * 0.75f), 1, Math.min(0.3f, Math.min(vm.sx, vm.sz) * vs * 0.75f));
                put(mesh("wound", Meshes::wound), 0xFFFFFF, 1, 0.55f, 0);
                continue;
            }
            Actor owner = g.actor(l.owner);
            if (owner == null) owner = new Actor(0, "", 0);
            int[][] fig = figure(owner, l.look);
            r.matrix(m16);
            float px = Body.PX;
            Seg[] segs = segsOf(l.part);
            if (l.part == rpg.combat.Gore.Part.HEAD) {
                // the head's segment stands up from the neck: the box's centre is half a head above it
                System.arraycopy(m16, 0, root.m, 0, 16);
                m.set(root).translate(0, -l.length / 2, 0).scale(px, px, px);
                put(fig[0][Seg.HEAD.ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, 0.85f, 0);
                put(fig[1][Seg.HEAD.ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, 0.85f, 0);
                headBase.set(m);
                headFace(owner, l.look, Body.of(l.look), true, false);
                if (fig[4][Seg.HEAD.ordinal()] != 0) { m.set(root).translate(0, -l.length / 2, 0).scale(px, px, px); put(fig[4][Seg.HEAD.ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, .7f, 0); continue; }
                m.set(root).translate(0, -l.length / 2 - 0.004f, 0).scale(0.24f, 1, 0.24f);
                put(mesh("wound", Meshes::wound), 0xFFFFFF, 1, 0.55f, 0);
                continue;
            }
            // a limb hangs down from its top joint: upper segment from the box's top, the lower one where it ends
            float upper = (l.part == rpg.combat.Gore.Part.ARM_R || l.part == rpg.combat.Gore.Part.ARM_L ? Body.UPPER_ARM : Body.THIGH) * px;
            System.arraycopy(m16, 0, root.m, 0, 16);
            // only what isn't still on him: the tear's at the top of the box
            if (fig[4][segs[0].ordinal()] != 0) {
                float top = l.length / 2 - Stump.at(segs[0]) * px;
                m.set(root).translate(0, top, 0).scale(px, px, px);
                for (int k = 4; k < 6; k++) if (fig[k][segs[0].ordinal()] != 0) put(fig[k][segs[0].ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, 0.85f, 0);
                m.set(root).translate(0, top - upper, 0).scale(px, px, px);
                for (int k = 0; k < 2; k++) if (fig[k][segs[1].ordinal()] != 0) put(fig[k][segs[1].ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, 0.85f, 0);
                continue;
            }
            m.set(root).translate(0, l.length / 2, 0).scale(px, px, px);
            put(fig[0][segs[0].ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, 0.85f, 0);
            put(fig[1][segs[0].ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, 0.85f, 0);
            m.set(root).translate(0, l.length / 2 - upper, 0).scale(px, px, px);
            put(fig[0][segs[1].ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, 0.85f, 0);
            put(fig[1][segs[1].ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, 0.85f, 0);
            // the cut end
            m.set(root).translate(0, l.length / 2 + 0.004f, 0).scale(0.22f, 1, 0.22f);
            put(mesh("wound", Meshes::wound), 0xFFFFFF, 1, 0.55f, 0);
        }
    }

    /**
     * Blood on the world's faces: the engine's decal layer (only its dynamic marks - the city lays out no static
     * grime), fed each new stain the game makes. Pools on the floor and spatter on walls are lit and shadowed as the
     * surface they lie on.
     */
    private astratto.decal.Decals decals;
    private int marksLaid;
    /** A pool's skin as last built: rebuilt while it's moving, left alone when it isn't. */
    private static final class Skinned { int mesh, rev = -1; double at; }
    private final java.util.Map<rpg.combat.BloodFlow.Tile, Skinned> bloodSkins = new java.util.IdentityHashMap<>();

    private void liquidBlood(Rpg g) {
        var flow = g.gore.flow;
        for (var it = bloodSkins.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (flow.has(e.getKey())) continue;
            if (e.getValue().mesh != 0) r.release(AstrattoNative.RES_MESH, e.getValue().mesh);
            it.remove();
        }
        int builds = 6;
        for (var t : flow.tiles()) {
            if (Math.abs(t.x - camX) > 32 || Math.abs(t.z - camZ) > 32) continue;
            Skinned s = bloodSkins.computeIfAbsent(t, k -> new Skinned());
            if (s.rev != t.rev && builds > 0 && (g.time - s.at > .1 || g.time < s.at || s.rev < 0)) {
                builds--;
                float[] v = BloodSurface.mesh(flow.corners(t));
                if (s.mesh != 0) r.release(AstrattoNative.RES_MESH, s.mesh);
                s.mesh = v == null ? 0 : upload(v); s.rev = t.rev; s.at = g.time;
            }
            if (s.mesh == 0) continue;
            float dry = Math.min(1, Math.max(0, (float) ((g.time - t.wetAt) / rpg.combat.Gore.WET)));
            m.identity().translate(t.x, t.y + .002f, t.z).scale(1, 1 - .78f * dry, 1);
            put(s.mesh, 0, .62f - .24f * dry, 1, 1, 0, 1, .3f + .58f * dry * dry, 0);      // Jon: shiny, not a mirror
        }
    }

    private void stains(Rpg g) {
        liquidBlood(g);
        if (decals == null) {
            decals = new astratto.decal.Decals();
            final Rpg game = g;
            decals.attach(new astratto.decal.Decals.Source() {
                public int width() { return rpg.world.WorldMap.active().sizeX; }
                public int depth() { return rpg.world.WorldMap.active().sizeZ; }
                public int height() { return rpg.world.WorldMap.active().sizeY; }
                public int kind(int x, int y, int z) { return 0; }
                public boolean open(int x, int y, int z) { return !game.vox.solid(x, y, z); }
                public int skyLight(int x, int y, int z) { return Math.round(game.vox.skyLight(x, y, z) * 15); }
                public int top(int x, int z) { for (int y = rpg.world.WorldMap.active().sizeY - 1; y >= 0; y--) if (game.vox.block(x, y, z) != 0) return y; return 0; }
                public float wear(int x, int z) { return 0; }
                public int version(int cx, int cz) { return 0; }
            });
            decals.density = 0;
            decals.initNative(r);
        }
        var gore = g.gore;
        int fresh = gore.stainCount - stainsLaid;
        int from = Math.max(0, gore.stains.size() - fresh);
        for (int i = from; i < gore.stains.size(); i++) {
            var st = gore.stains.get(i);
            // fresh blood is bright, and darkens a little with each layer on the same spot
            decals.add(astratto.decal.DecalAtlas.BLOOD, st.x(), st.y(), st.z(), st.nx(), st.ny(), st.nz(), st.size(), st.rot(), 1800, st.size() < .06f ? 0x5A0808 : 0x780B0A, 0.92f);   // Adam: it was paint red. What's thin has dried already
        }
        stainsLaid = gore.stainCount;
        // soot where fire has been on the world's surfaces
        var chem = g.chemistry;
        int newSoot = Math.min(chem.soot.size(), chem.sootCount - sootLaid);
        var it = chem.soot.descendingIterator();
        for (int i = 0; i < newSoot && it.hasNext(); i++) { var st = it.next(); if (Math.hypot(st.x() - camX, st.z() - camZ) > 28) continue; decals.add(astratto.decal.DecalAtlas.SCORCH, st.x(), st.y(), st.z(), st.nx(), st.ny(), st.nz(), st.size(), st.rot(), 3600, 0x140F0C, 0.45f + (st.rot() % 1f) * 0.4f); }
        sootLaid = chem.sootCount;
        // bullet holes, as the rounds leave them (the far ones never laid: nobody sees a hole 40 m off)
        int newMarks = Math.min(gore.marks.size(), gore.markCount - marksLaid);
        var mi = gore.marks.descendingIterator();
        for (int i = 0; i < newMarks && mi.hasNext(); i++) { var m = mi.next(); if (Math.hypot(m.x() - camX, m.z() - camZ) > 40) continue; decals.add(m.kind(), m.x(), m.y(), m.z(), m.nx(), m.ny(), m.nz(), m.size(), m.rot(), m.life(), m.tint(), m.alpha()); }
        marksLaid = gore.markCount;
        for (int[] c; (c = chem.gone.poll()) != null; ) decals.detach(c[0], c[1], c[2]);
        prints(g);
        decals.snow = g.timeSystem.weather.snowCover;
        // (0.5.1) rain washes the open ground: blood, soot and prints out under the sky run out faster in it
        float decalDt = (float) Math.max(0, Math.min(1, g.time - decals.time));
        decals.rain(g.timeSystem.weather.rain, decalDt);
        decals.time = (float) g.time;
        decals.frame(cmd);
    }

    /**
     * (0.4.8, gamefixes: footsteps in the snow and the puddles, each its own) every print the figures laid this frame,
     * pressed into the ground as it is: in lying snow a shadowed hollow (never buried by it: a print's tint is given a
     * negative alpha) lasting until the snow is renewed; on soaked open ground a dark wet sole that dries off; in mud a
     * deep brown print, in sand a faint one; (0.5.1) from a muddy foot a brown sole on boards or stone. Rock, boards and
     * turf in dry weather keep none from a clean foot.
     */
    private void prints(Rpg g) {
        var w = g.timeSystem.weather;
        for (float[] p; (p = Prints.poll()) != null; ) {
            if (Math.hypot(p[0] - camX, p[2] - camZ) > 40) continue;
            int bx = (int) Math.floor(p[0]), by = (int) Math.floor(p[1] - 0.05f), bz = (int) Math.floor(p[2]);
            int below = g.vox.block(bx, by, bz);
            if (below == rpg.world.Blocks.AIR || below == rpg.world.Blocks.WATER || rpg.world.Blocks.objectCell(below)) continue;
            boolean open = g.vox.skyLight(bx, by + 1, bz) > 0.7f;
            int kind = p[4] > 0.5f ? astratto.decal.DecalAtlas.HOOFPRINT : astratto.decal.DecalAtlas.FOOTPRINT;
            float size = p[4] > 0.5f ? 0.3f : 0.4f, rot = -p[3];
            float top = by + 1.0f;
            if (open && w.snowCover > 0.18f && below != rpg.world.Blocks.STAIRS)
                decals.add(kind, p[0], top, p[2], 0, 1, 0, size, rot, rpg.Tuning.f("weather.snowPrintLife", 1200), 0x6E7E9C, -0.62f * Math.min(1, w.snowCover * 1.6f));
            else if (open && w.wetness > 0.35f && rpg.world.Blocks.material(below) != rpg.world.Blocks.Material.WOOD)
                decals.add(kind, p[0], top, p[2], 0, 1, 0, size, rot, rpg.Tuning.f("weather.wetPrintLife", 100), 0x060504, 0.7f * Math.min(1, w.wetness));
            else if (below == rpg.world.Blocks.MUD)
                decals.add(kind, p[0], top, p[2], 0, 1, 0, size, rot, 600, 0x2A1C12, 0.62f);
            else if (below == rpg.world.Blocks.SAND)
                decals.add(kind, p[0], top, p[2], 0, 1, 0, size, rot, 240, 0x6A5A3A, 0.32f);
            // (0.5.1, Soak) feet caked from the wet fields leave muddy soles on a clean floor or a paved street
            else if (p[5] > 0.15f && below != rpg.world.Blocks.STAIRS && rpg.world.Blocks.material(below) != rpg.world.Blocks.Material.EARTH
                    && rpg.world.Blocks.material(below) != rpg.world.Blocks.Material.FOLIAGE && rpg.world.Blocks.material(below) != rpg.world.Blocks.Material.SAND)
                decals.add(kind, p[0], top, p[2], 0, 1, 0, size, rot, rpg.Tuning.f("weather.mudPrintLife", 900), 0x3A2616, 0.55f * Math.min(1, p[5] * 1.4f));
        }
    }

    /** The current matrix: the figure's root times a segment's matrix (figure space, pixels). */
    private void segMatrix(float[] local) {
        System.arraycopy(local, 0, seg.m, 0, 16);
        m.set(root).mul(seg);
    }

    /**
     * The throw guide (gamefixes): a white, glowing, dotted line in the world along the very path the throw will fly
     * (ThrowSolver), dots evenly spaced and fading from full to 40% toward its end, with a ring where it lands - white,
     * or red when the way is blocked or the landing too close. It is drawn as the world is: hills and walls hide it.
     */
    private final float[] guide = new float[12 * 160];
    private float[] merged = new float[12 * 256];
    private void throwGuide(Rpg game) {
        Actor actor = game.player;
        float[] eye = {camX, camY, camZ};
        if (!rpg.combat.CombatSystem.aimThrow(game, actor, eye)) return;
        var plan = actor.throwPlan;
        if (plan.count < 2) return;
        // dots every 0.22 m along the cut path (the "tiled" dotted line), alpha 1.0 down to 0.4
        float total = 0;
        for (int i = 1; i < plan.count; i++) total += dist(plan.points[i - 1], plan.points[i]);
        int n = 0;
        float along = 0, next = 0.35f;   // the first dots would sit in the hand
        for (int i = 1; i < plan.count && n < 150; i++) {
            float[] p0 = plan.points[i - 1], p1 = plan.points[i];
            float seg = dist(p0, p1);
            while (next <= along + seg && n < 150) {
                float t = seg <= 0 ? 0 : (next - along) / seg, fade = 1 - 0.6f * (next / Math.max(0.01f, total));
                int o = n * 12;
                guide[o] = p0[0] + (p1[0] - p0[0]) * t; guide[o + 1] = p0[1] + (p1[1] - p0[1]) * t; guide[o + 2] = p0[2] + (p1[2] - p0[2]) * t;
                guide[o + 3] = 0.045f;
                guide[o + 4] = 2.4f; guide[o + 5] = 2.4f; guide[o + 6] = 2.4f; guide[o + 7] = fade;
                guide[o + 8] = 0; guide[o + 9] = 2; guide[o + 10] = 0; guide[o + 11] = 0.5f;
                n++; next += 0.22f;
            }
            along += seg;
        }
        // the landing: a flat ring on what it strikes, and a bright point at its heart
        boolean bad = plan.blocked || plan.tooClose;
        float r = bad ? 3.2f : 2.6f, gr = bad ? 0.35f : 2.6f, b = bad ? 0.3f : 2.6f;
        int o = n * 12;
        guide[o] = plan.landing[0]; guide[o + 1] = plan.landing[1] + 0.03f; guide[o + 2] = plan.landing[2]; guide[o + 3] = 0.32f;
        guide[o + 4] = r; guide[o + 5] = gr; guide[o + 6] = b; guide[o + 7] = 1; guide[o + 8] = 0; guide[o + 9] = 4; guide[o + 10] = 0.05f; guide[o + 11] = 0.3f;
        n++; o = n * 12;
        guide[o] = plan.landing[0]; guide[o + 1] = plan.landing[1] + 0.05f; guide[o + 2] = plan.landing[2]; guide[o + 3] = 0.09f;
        guide[o + 4] = r; guide[o + 5] = gr; guide[o + 6] = b; guide[o + 7] = 1; guide[o + 8] = 0; guide[o + 9] = 2; guide[o + 10] = 0; guide[o + 11] = 0.7f;
        n++;
        guideCount = n;
    }
    /** How many of the guide's points this frame (sent with the frame's other particles: one particle list a frame). */
    private int guideCount;
    private static float dist(float[] a, float[] b) { return (float) Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2])); }

    /** The engine takes this many bits to a portrait and not one more. */
    private static final int PORTRAIT_PARTS = 32;
    private final int[] portraitMeshes = new int[PORTRAIT_PARTS], portraitColors = new int[PORTRAIT_PARTS];
    private final float[][] portraitMatrices = new float[PORTRAIT_PARTS][16];
    private final Mat4 portraitRoot = new Mat4(), portraitHead = new Mat4();
    private int portraitCount;

    /** The actual NPC head geometry, rendered directly into a small native UI viewport. */
    public void portrait(Actor npc, float x, float y, float w, float h, double now, float alpha) { portrait(npc, x, y, w, h, now, alpha, true); }
    /** The same head, still (no idle sway) when it stands in a list: a contact picture rather than someone talking. */
    public void portrait(Actor npc, float x, float y, float w, float h, double now, float alpha, boolean alive) {
        if (npc == null) return;
        Appearance look = npc.look; Body b = npc.plan();
        portraitCount = 0;
        portraitRoot.identity().translate(0, alive ? 0.012f * (float) Math.sin(now * 2.1) : 0, 0)
                .rotateY(alive ? 0.16f + 0.08f * (float) Math.sin(now * 1.2) : 0.22f).rotateX(-0.06f)
                .translate(0, -4 * Body.PX, 0).scale(Body.PX, Body.PX, Body.PX);
        int[][] figure = figure(npc, look);
        portraitPart(figure[0][Seg.HEAD.ordinal()], portraitRoot, 0xFFFFFF);
        portraitPart(figure[1][Seg.HEAD.ordinal()], portraitRoot, 0xFFFFFF);
        portraitHead.set(portraitRoot).translate(0, b.head[1] / 2f, 0).scale(b.head[0], b.head[1], b.head[2]);
        if (showHair(npc, look)) {
            int tint = wetHair(Appearance.hairColor(look.hairColor), npc.wet);
            portraitPart(crown(look), portraitHead, tint);
            portraitPart(fall(look), portraitHead.translate(0, -0.5f, 0), tint);
            portraitHead.set(portraitRoot).translate(0, b.head[1] / 2f, 0).scale(b.head[0], b.head[1], b.head[2]);
        }
        if (look.hat==Appearance.HAT_HARD) {
            portraitPart(mesh("hardhat",HairMeshes::hardHat),portraitHead,0xFFFFFF);
        } else if (look.hat == Appearance.HAT_HELMET) {
            boolean military = look.outerColor == 5 && look.outer == Appearance.OUTER_VEST || look.topColor == 5 && look.top == 22;
            portraitPart(mesh("helmet:" + military, () -> HairMeshes.helmet(military)), portraitHead, 0xFFFFFF);
        }
        if (look.mask == 0) portraitPart(features(look), portraitHead, look.skinRgb());
        if (showBeard(look)) portraitPart(beardMesh(look), portraitHead, Appearance.hairColor(look.beardColor));
        var mood=Faces.mood(sceneGame,npc); int mouth=alive && npc.speechTrack!=null?npc.speechTrack.mouth(clock):0;
        float[] face = Faces.now(sceneGame, npc, clock, mouth);
        if (alive && look.mask != Appearance.MASK_BALACLAVA) Faces.draw(face, look.skinRgb(), Appearance.hairColor(look.hairColor), look.female, FaceShape.of(look), look.mask == 0, look.glasses == 0, now, (bx, by, bz, bw, bh, bd, tip, rgb) -> {
            if (bh > 0) portraitPart(faceBit(), portraitBit.set(portraitHead).translate(bx, by, bz).rotateZ(tip).scale(bw, bh, bd), rgb);
        });
        if(look.glasses == 0 && (eyesShut(npc,false)||alive && Faces.blinking(npc,now,mood)))portraitPart(mesh("lids:"+look.skinRgb()+":"+look.female+look.face,()->Meshes.eyelids(look.skinRgb(),look.female,FaceShape.of(look))),portraitHead,0xFFFFFF);
        cmd.portrait(x, y, w, h, portraitMeshes, portraitMatrices, portraitColors, portraitCount, alpha);
    }

    // Fitted hats replace the crown. Painted roots and the length below the neck remain.
    private static boolean showHair(Actor actor, Appearance look) {
        var head = actor.eq.def(Slot.HEAD);
        return look.hair != 0 && look.hat != Appearance.HAT_POLICE && look.hat != Appearance.HAT_TOWN && look.mask != Appearance.MASK_BALACLAVA && look.hat != Appearance.HAT_HELMET && look.hat!=Appearance.HAT_HARD
                && (head == null || Garments.onHair(head));
    }

    private static boolean showBeard(Appearance look) {
        return !look.female && look.beard > 1 && look.mask == 0;
    }

    private int crown(Appearance look) {
        if (look.hat != 0) return HairMeshes.hasFall(look.hair) ? mesh("underCap:" + look.hair, () -> HairMeshes.underCap(look.hair)) : 0;
        return mesh("hair:" + look.female + ":" + look.hair, () -> Meshes.hair(look.female, look.hair));
    }

    private int fall(Appearance look) {
        if (!HairMeshes.hasFall(look.hair)) return 0;
        return mesh("hairhang:" + look.female + ":" + look.hair, () -> Meshes.hairHang(look.female, look.hair));
    }

    private int beardMesh(Appearance look) {
        int face = look.face; boolean her = look.female; return mesh("beard:" + look.beard + ":" + face + her, () -> Meshes.beard(look.beard, FaceShape.of(her, face)));
    }

    private final Mat4 portraitBit = new Mat4();
    private int faceBit() { return mesh("facebit", () -> { var bit = new Meshes.Boxes(); bit.rgb(0, 0, 0, 1, 1, 1, 0xFFFFFF); return bit; }); }

    private void portraitPart(int mesh, Mat4 matrix, int color) {
        if (mesh == 0 || portraitCount >= PORTRAIT_PARTS) return;
        portraitMeshes[portraitCount] = mesh; portraitColors[portraitCount] = color;
        System.arraycopy(matrix.m, 0, portraitMatrices[portraitCount], 0, 16);
        portraitCount++;
    }

    private final Mat4 headBase = new Mat4(), tailBase = new Mat4();
    /** How far the head's turned from the shoulders under it. */
    private float tailTurn;

    /**
     * What sits on a head, drawn from the head's matrix in headBase (figure pixels, the neck joint at the origin): the hair
     * (and its fall down the back, a layer of the head) unless a helmet hides it, the beard, and - shut - the eyelids.
     * Shared by the living figure and the dead body, so a corpse keeps its hair and lies with its eyes closed.
     */
    private void headUnits(Actor a, Appearance look, Body b, boolean shut, boolean shadowOnly) {
        headFace(a, look, b, shut, shadowOnly);
    }

    /** Head-attached details also follow a severed head, whose eyes stay closed. */
    private int features(Appearance look) {
        boolean glasses = look.glasses != 0;
        int face = look.face; boolean her = look.female; return mesh("features:" + her + ":" + glasses + face, () -> Meshes.features(her, glasses, FaceShape.of(her, face)));
    }

    private void headFace(Actor a, Appearance look, Body b, boolean shut, boolean shadowOnly) {
        int hairRgb = wetHair(Appearance.hairColor(look.hairColor), a.wet);
        if (showHair(a, look)) {
            unit(headBase, b.head[1] / 2f, b, crown(look), hairRgb, shadowOnly);
            // Simon, a tail don't turn like it's nailed on. Look over your shoulder and it slides off behind it, it don't go through your collarbone
            float slide = look.hair == 14 ? .5f * (float) (Math.sin(tailTurn) * Math.sin(tailTurn)) : 0;
            if (slide > .01f) { float up = b.head[1] * .5f, out = b.head[2] * .6f; tailBase.set(headBase).translate(0, up, out).rotateY(-tailTurn).rotateX(-slide).rotateY(tailTurn).translate(0, -up, -out); }
            unit(slide > .01f ? tailBase : headBase, 0, b, fall(look), hairRgb, shadowOnly);
        }
        if (showBeard(look)) unit(headBase, b.head[1] / 2f, b, beardMesh(look), Appearance.hairColor(look.beardColor), shadowOnly);
        if (look.hat==Appearance.HAT_HARD) {
            unit(headBase,b.head[1]/2f,b,mesh("hardhat",HairMeshes::hardHat),0xFFFFFF,shadowOnly);
        } else if (look.hat == Appearance.HAT_HELMET) {
            boolean military = look.outerColor == 5 && look.outer == Appearance.OUTER_VEST || look.topColor == 5 && look.top == 22;
            unit(headBase, b.head[1] / 2f, b, mesh("helmet:" + military, () -> HairMeshes.helmet(military)), 0xFFFFFF, shadowOnly);
        }
        if (farFigure) return;
        if (look.mask == 0) unit(headBase, b.head[1] / 2f, b, features(look), look.skinRgb(), shadowOnly);
        if (a.alive && !shadowOnly) {
            int mouth=a.speechTrack!=null ? a.speechTrack.mouth(clock) : 0;
            float[] face = Faces.now(sceneGame, a, clock, mouth);
            if (look.mask != Appearance.MASK_BALACLAVA && !Faces.blank(face)) {
                float up = b.head[1] / 2f;
                Faces.draw(face, look.skinRgb(), Appearance.hairColor(look.hairColor), look.female, FaceShape.of(look), look.mask == 0, look.glasses == 0, clock, (bx, by, bz, bw, bh, bd, tip, rgb) -> {
                    m.set(headBase).translate(0, up, 0).scale(b.head[0], b.head[1], b.head[2]).translate(bx, by, bz).rotateZ(tip).scale(bw, bh, bd);
                    put(faceBit(), rgb, 1, .9f, 0);
                });
            }
        }
        if (shut && !shadowOnly && look.glasses == 0) {
            int skin = look.skinRgb();
            unit(headBase, b.head[1] / 2f, b, mesh("lids:" + skin + ":" + look.female + look.face, () -> Meshes.eyelids(skin, look.female, FaceShape.of(look))), 0xFFFFFF, false);
        }
    }

    private void unit(Mat4 base, float up, Body b, int mesh, int rgb, boolean shadowOnly) {
        if (mesh == 0) return;
        m.set(base).translate(0, up, 0).scale(b.head[0], b.head[1], b.head[2]);
        put(mesh, shadowOnly ? AstrattoNative.MODEL_SHADOW_ONLY : 0, ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, 0, 1, 0.9f, 0);
    }

    /** The review's switch: every figure drawn with its eyes shut (RPG_FIGURE_SHUT in the figures gallery). */
    public static boolean reviewShut;

    /** Sleeping eyes, or a 0.1-second blink on each person's own three-to-six-second rhythm. */
    private boolean eyesShut(Actor a, boolean asleep) {
        if (asleep || reviewShut) return true;
        long h = a.id * 0x9E3779B97F4A7C15L;
        double period = 3.0 + ((h >>> 40) & 1023) / 1023.0 * 3.0;
        double phase = (clock + ((h >>> 20) & 1023) / 1023.0 * period) % period;
        return phase < 0.11 || (((h >>> 12) & 3) == 0 && phase > 0.24 && phase < 0.34);
    }

    /** Hoodie: flowers, all the way round and down the front. */
    private void lei(float[] torsoLocal, Body b) {
        System.arraycopy(torsoLocal, 0, seg.m, 0, 16); float top = b.torso[1], rx = b.torso[0] * b.girth * .5f - .9f, rz = b.torso[2] * b.depth / 2f + .55f; int[] ink = {0xF2628F, 0xFFF3E6, 0xF7C23C, 0xE8407A, 0xFFF3E6};
        for (int i = 0; i < 26; i++) { double q = i * Math.PI * 2 / 26; float x = rx * (float) Math.sin(q), z = -rz * (float) Math.cos(q), front = Math.max(0, (float) Math.cos(q)), y = top - .35f - 3.1f * front * front, w = .95f + .12f * (i % 3); m.set(root).mul(seg).translate(x, y, z).rotateZ(i * .7f).scale(w, w, w * .75f); put(box, ink[i % 5], 1, .85f, 0); }
    }
    /** A worn necklace on the torso (pixels): a chain in a V from either side of the neck to the pendant on the breastbone. */
    private void necklace(float[] torsoLocal, Body b, ItemDef d) {
        if (Garments.shape(d).equals("insignia")) { insignia(torsoLocal, b, d); return; }
        boolean dodgy = d.id.equals("dodgy_necklace"), amulet = d.id.endsWith("_amulet");
        int chain = dodgy ? 0x6A4A2C : 0xE2B640;
        float top = b.torso[1], front = -b.torso[2] * b.depth / 2f - 0.9f, half = 1.7f, drop = amulet ? 3.2f : 2.6f;
        System.arraycopy(torsoLocal, 0, seg.m, 0, 16);
        for (int s = -1; s <= 1; s += 2) {
            float x0 = s * half, y0 = top - 0.1f, x1 = 0, y1 = top - drop;
            float len = (float) Math.hypot(x1 - x0, y1 - y0), ang = (float) Math.atan2(y1 - y0, x1 - x0);
            m.set(root).mul(seg).translate((x0 + x1) / 2, (y0 + y1) / 2, front).rotateZ(ang).scale(len, 0.28f, 0.28f);
            put(box, chain, 1, dodgy ? 0.9f : 0.3f, dodgy ? 0 : 0.85f);
        }
        if (dodgy) {
            for (int k = -1; k <= 1; k++) { m.set(root).mul(seg).translate(k * 0.7f, top - drop + 0.5f - Math.abs(k) * 0.5f, front - 0.05f).scale(0.3f, 0.7f, 0.3f); put(box, 0xEDE6D0, 1, 0.8f, 0); }
            return;
        }
        float ps = amulet ? 1.1f : 0.75f;
        m.set(root).mul(seg).translate(0, top - drop - ps * 0.45f, front - 0.08f).scale(ps, ps * (amulet ? 1f : 1.2f), 0.35f);
        put(box, d.gemColor != 0 && !amulet ? d.gemColor : chain, 1, 0.25f, d.gemColor != 0 && !amulet ? 0.1f : 0.85f);
        if (amulet && d.gemColor != 0) { m.set(root).mul(seg).translate(0, top - drop - ps * 0.45f, front - 0.27f).scale(0.5f, 0.5f, 0.1f); put(box, d.gemColor, 1, 0.2f, 0.1f); }
    }

    /**
     * The parts of a cosmetic outfit that stand off the body (catalogs, {@link Outfit}): hems of tunics and robe
     * tops, skirts and robes, collars, a hood, flared cuffs, a drape, the toes of shoes. A skirt is two panels, front and
     * back, hung from the hips; each swings out as far as the legs inside it reach, so a stride never pushes a knee
     * through the cloth. Armor covering the body or legs hides what it covers.
     */
    private void garments(Actor a, Appearance look, Body b) {
        Outfit.Top t = Outfit.top(look);
        Outfit.Legs l = Outfit.legs(look);
        float[] tm = rig.seg[Seg.TORSO.ordinal()];
        int top = look.topRgb(), cloth = Outfit.skirtRgb(look);
        boolean bodyArmor = a.eq.def(Slot.BODY) != null, legArmor = a.eq.def(Slot.LEGS) != null;
        float tw = b.torso[0] * b.girth, td = b.torso[2] * b.depth;
        // how far forward and back the thighs swing (radians), for the panels
        float fwd = 0, back = 0;
        for (Seg s : new Seg[]{Seg.R_LEG_UP, Seg.L_LEG_UP}) {
            float ang = thighAngle(rig.seg[s.ordinal()], tm);   // the bone's +y runs knee to hip: forward thigh tips +y back
            fwd = Math.max(fwd, ang); back = Math.max(back, -ang);
        }
        if (ragdollCloth) { fwd = Math.min(fwd, 0.5f); back = Math.min(back, 0.5f); }
        float hipW = Math.max(tw, b.hipX() * 2 + b.leg[0] * b.limb) + 0.9f, hipD = Math.max(td, b.leg[2] * b.limb) + 0.9f;
        // the legs: skirts and robes
        float skirt = legArmor ? 0 : Outfit.skirtLength(look);   // (DarkProject) no skirt over an empty bottom slot
        if (skirt > 0) {
            int c = cloth;
            float flare = l.kind() == Outfit.L_PLEATED ? 0.6f : l.kind() == Outfit.L_ROBE ? 0.45f : 0.35f;
            var dress = look.apparel.at(rpg.actor.Apparel.Position.BASE);
            var style = dress != null && dress.dress() ? dress : look.apparel.at(rpg.actor.Apparel.Position.LEGS);
            int panel = box;
            if (style != null) {
                panel = mesh("skirt:" + style.id(), () -> ApparelMesh.panel(style));
                c = 0xFFFFFF; // the panel carries its own colours, including the hem
                flare = switch (style.cut()) {
                    case PENCIL_SKIRT, KNIT_DRESS, CRYSTAL_DRESS -> -.22f;
                    case MAXI_SKIRT -> .64f;
                    default -> .16f;
                };
            }
            float[] waist=tm;
            if (panel!=box && !ragdollCloth) {
                // Both knees come up together when somebody sits down. Tip the whole
                // skirt across the lap before the individual pleats follow each leg.
                float common=Math.min(thighPitch(rig.seg[Seg.R_LEG_UP.ordinal()],tm),
                                      thighPitch(rig.seg[Seg.L_LEG_UP.ordinal()],tm));
                if (common>.22f) {
                    float tilt=Math.min(1.6f,common)*Math.min(1,(common-.22f)/.55f);
                    System.arraycopy(tm,0,lap.m,0,16);
                    waist=lap.rotateX(tilt).m;
                }
            }
            panels(waist, hipW + flare, hipD + flare, skirt, fwd, back, c, l.kind() == Outfit.L_PLEATED, l.detail() == Outfit.D_SPLIT_FRONT, panel);
            if (l.detail() == Outfit.D_LAYERED) panels(tm, hipW + flare + 0.5f, hipD + flare + 0.5f, skirt * 0.55f, fwd, back, Skin.mix(0xFF000000 | cloth, 0xFFF0EBDD, 0.35f) & 0xFFFFFF, false, false);
            if (l.detail() == Outfit.D_WRAPPED) hangBox(tm, -hipW * 0.25f, 0.2f, -hipD / 2 - 0.05f, hipW * 0.55f, skirt * 0.9f, 0.3f, 0.12f + fwd, (Skin.shade(0xFF000000 | cloth, 0.8f) & 0xFFFFFF), 1);
        }
        // the top's hem below the waist: a tunic's, a long vest's, a robe top's (none over an empty top slot)
        if (!bodyArmor && look.outer == 0 && (look.bare & Appearance.BARE_TOP) == 0) {
            float hem = switch (t.hem()) { case Outfit.HEM_HIP -> 3.4f; case Outfit.HEM_THIGH -> 6.5f; case Outfit.HEM_KNEE -> 11.2f; default -> 0; };
            if (t.hem()==Outfit.HEM_HIP && (look.top==26 || look.apparel.cut(rpg.actor.Apparel.Position.BASE, rpg.actor.Apparel.Cut.JERSEY))) {
                // A ball jersey hangs straight off the shirt. Keep the side vents
                // open so the front and back can ride up independently on a stride.
                float w = Math.max(hipW-.25f, (tw+.5f+b.hips*.9f)*(1+.39f*t.loose()));
                float d = Math.max(hipD-.25f, (td+.5f+b.hips*.6f)*(1+.37f*t.loose()));
                hangBox(tm,0,.11f,0,w,1.13f,d,0,top,.96f);
                hangBox(tm,0,.12f,-d/2,w,1.8f,.24f,Math.min(fwd,1.15f),top,.92f);
                hangBox(tm,0,.12f,d/2,w,1.98f,.24f,-Math.min(back,1.15f),top,.9f);
            } else if (hem > 0) {
                float out = 0.4f + t.loose() * 0.9f + (skirt > 0 ? 0.5f : 0);
                panels(tm, hipW + out, hipD + out, hem, fwd, back, top, false, t.layer() == Outfit.LAYER_OPEN_FRONT);
                if (t.belt() || t.detail() == Outfit.T_ROPE) hangBox(tm, 0, 1.2f, 0, tw + 0.5f, 0.9f, td + 0.5f, 0, 0x4A3420, 1);
            }
            switch (t.neck()) {
                case Outfit.NECK_HIGH -> hangBox(tm, 0, b.torso[1] + 1.4f, 0, 4.8f, 1.6f, Math.min(td, 4f) + 0.6f, 0, top, 0.95f);
                default -> { }
            }
            if (t.detail() == Outfit.T_HOOD && a.eq.def(Slot.HEAD) == null && !HairMeshes.hasFall(look.hair)) {
                float width = Math.min(tw, 6.5f), y = b.torso[1], z = td / 2;
                int fold = Skin.shade(top, 0.76f) & 0xFFFFFF;
                hangBox(tm, 0, y + 0.65f, z + 0.52f, width, 2.45f, 1.36f, 0.12f, fold, 1);
                hangBox(tm, 0, y - 1.55f, z + 0.43f, width * 0.78f, 1.35f, 1.15f, 0.18f, top, 1);
                hangBox(tm, 0, y - 2.71f, z + 0.36f, width * 0.45f, 0.71f, 0.92f, 0.20f, fold, 1);
                hangBox(tm, 0, y + 0.85f, z + 1.14f, width, 0.72f, 0.53f, 0.12f, top, 1);
            }
            if (t.detail() == Outfit.T_DRAPE) {
                System.arraycopy(tm, 0, seg.m, 0, 16);
                m.set(root).mul(seg).translate(0, b.torso[1] * 0.55f, -td / 2 - 0.3f).rotateZ(0.75f).scale(tw * 1.25f, 1.6f, 0.5f);
                put(box, (Skin.shade(0xFF000000 | top, 0.85f) & 0xFFFFFF), 1, 0.9f, 0);
            }
            if (t.detail() == Outfit.T_WIDE_CUFFS) for (Seg s : new Seg[]{Seg.R_ARM_LO, Seg.L_ARM_LO}) {
                System.arraycopy(rig.seg[s.ordinal()], 0, seg.m, 0, 16);
                m.set(root).mul(seg).translate(0, -3.4f, 0).scale(b.arm[0] * b.limb + 1.6f, 2.4f, b.arm[2] * b.limb + 1.6f);
                put(box, top, 0.95f, 0.9f, 0);
            }
        }
        wornPieces(a, b, tm, tw, td, hipW, hipD, skirt, fwd, back);
        armourPieces(a, b, tm, tw, td);
        // (0.5.2) pointed slippers (the Marquess's): the toe drawn out to a point, gold thread over it
        ItemDef feet = a.eq.def(Slot.FEET);
        if (Garments.flag(feet, "pointed")) for (Seg s : new Seg[]{Seg.R_LEG_LO, Seg.L_LEG_LO}) {
            System.arraycopy(rig.seg[s.ordinal()], 0, seg.m, 0, 16);
            float lw = b.leg[0] * b.limb, ld = b.leg[2] * b.limb;
            m.set(root).mul(seg).translate(0, -Body.SHIN + 0.4f, -ld / 2 - 0.75f).scale(lw * 0.6f, 0.8f, 1.5f);
            put(box, feet.color, 1, 0.85f, 0);
            m.set(root).mul(seg).translate(0, -Body.SHIN + 0.85f, -ld / 2 - 0.85f).scale(lw * 0.3f, 0.12f, 0.9f);
            put(box, Garments.color(feet, "thread", 0xE6BE4A), 1, 0.4f, 0.6f);
        }

    }

    /**
     * (0.4.5, gamefixes: the clothing update) What an outfit's pieces build off the body, from their look (Garments): a
     * top's hem and collar, a robe's skirts (with the hem's trim showing beneath), an open coat's long skirts, a hood's
     * cowl, and a hat's brim and crown, a fez and its tassel, a cap's peak, a mining helmet's dome, brim and lamp.
     */
    private void wornPieces(Actor a, Body b, float[] tm, float tw, float td, float hipW, float hipD, float skirt, float fwd, float back) {
        ItemDef top = a.eq.def(Slot.BODY), legs = a.eq.def(Slot.LEGS), head = a.eq.def(Slot.HEAD), coat = a.eq.def(Slot.CAPE);
        if (Garments.is(legs) && Garments.shape(legs).equals("robe")) {
            float len = (float) Garments.num(legs, "length", 11.6);
            int c = legs.color, trim = Garments.color(legs, "trim", Skin.shade(legs.color, 0.7f) & 0xFFFFFF);
            panels(tm, hipW + 0.45f, hipD + 0.45f, len, fwd, back, trim, false, false);
            panels(tm, hipW + 0.55f, hipD + 0.55f, len - 0.7f, fwd, back, c, false, false);
        }
        if (Garments.is(top)) {
            float hem = (float) Garments.num(top, "hem", 0);
            boolean robe = Garments.is(legs) && Garments.shape(legs).equals("robe");
            if (hem > 0) {
                float out = 0.45f + ("loose".equals(Garments.str(top, "fit", "")) ? 0.3f : 0) + (robe ? 0.6f : 0);
                panels(tm, hipW + out, hipD + out, hem, fwd, back, top.color, false, Garments.color(top, "under", -1) >= 0);
            }
            int light = Skin.shade(top.color, 1.12f) & 0xFFFFFF;
            // (0.5.2) wide sleeves finished with brocade at the wrist (the Dawncourt Cassock)
            if ("wide".equals(Garments.str(top, "cuffs", ""))) for (Seg s : new Seg[]{Seg.R_ARM_LO, Seg.L_ARM_LO}) {
                System.arraycopy(rig.seg[s.ordinal()], 0, seg.m, 0, 16);
                int trim = Garments.color(top, "trim", light);
                m.set(root).mul(seg).translate(0, -3.2f, 0).scale(b.arm[0] * b.limb + 1.7f, 2.6f, b.arm[2] * b.limb + 1.7f);
                put(box, top.color, 0.97f, 0.9f, 0);
                m.set(root).mul(seg).translate(0, -4.4f, 0).scale(b.arm[0] * b.limb + 1.8f, 0.45f, b.arm[2] * b.limb + 1.8f);
                put(box, trim, 1, 0.5f, 0.4f);
            }
            switch (Garments.str(top, "collar", "")) {
                case "fold" -> { hangBox(tm, -1.7f, b.torso[1] + 0.45f, -td / 2 - 0.2f, 1.7f, 1.7f, 0.4f, -0.4f, light, 1); hangBox(tm, 1.7f, b.torso[1] + 0.45f, -td / 2 - 0.2f, 1.7f, 1.7f, 0.4f, -0.4f, light, 1); }
                case "high" -> hangBox(tm, 0, b.torso[1] + 1.3f, 0, 4.6f, 1.4f, Math.min(td, 4f) + 0.6f, 0, Garments.color(top, "trim", top.color), 0.95f);
                default -> { }
            }
        }
        if (Garments.is(coat) && Garments.shape(coat).equals("overcoat")) {
            float len = (float) Garments.num(coat, "length", 12.5);
            int c = coat.color, trim = Garments.color(coat, "trim", Skin.shade(coat.color, 0.7f) & 0xFFFFFF);
            boolean robe = Garments.is(legs) && Garments.shape(legs).equals("robe");
            float out = 0.9f + (robe ? 0.6f : 0);
            if (Garments.num(coat, "layers", 1) > 1) panels(tm, hipW + out - 0.15f, hipD + out - 0.15f, len + 0.6f, fwd, back, trim, false, true);
            panels(tm, hipW + out, hipD + out, len, fwd, back, c, false, true);
            hangBox(tm, 0, b.torso[1] + 0.35f, td / 2 + 0.15f, tw + 0.6f, 1.2f, 0.5f, 0, trim, 1);   // the collar behind the neck
        }
        if (!Garments.is(head)) return;
        int c = head.color, trim = Garments.color(head, "trim", Skin.shade(head.color, 0.75f) & 0xFFFFFF);
        float hw = b.head[0], hh = b.head[1], hd = b.head[2];
        switch (Garments.shape(head)) {
            case "hood", "mask" -> {
                // the cowl over the shoulders, and the hood's fall down the back
                hangBox(tm, 0, b.torso[1] + 0.45f, 0.5f, tw + 0.35f, 1.1f, td + 0.7f, 0, Skin.shade(c, 0.92f) & 0xFFFFFF, 1);
                // (0.5.0) a hanging cape covers the hood's fall (it poked out through a skillcape)
                ItemDef hung = a.eq.def(Slot.CAPE);
                boolean caped = hung != null && !"overcoat".equals(Garments.shape(hung));
                if (Garments.shape(head).equals("hood") && !caped) hangBox(tm, 0, b.torso[1] + 0.9f, td / 2 + 0.55f, Math.min(tw, 6f), 3.4f, 0.6f, 0.18f, Skin.shade(c, 0.85f) & 0xFFFFFF, 1);
                headBox(0, hh + 0.35f, 0.9f, hw * 0.45f, 0.7f, hd * 0.55f, Skin.shade(c, 1.04f) & 0xFFFFFF, 0, 0.95f);   // the hood's peak
            }
            case "mining_helmet" -> {
                headBox(0, hh + 0.25f, 0, hw + 1.6f, 2.6f, hd + 1.6f, c, 0, 0.55f);
                headBox(0, hh + 1.75f, 0, hw * 0.72f, 0.9f, hd * 0.72f, Skin.shade(c, 1.06f) & 0xFFFFFF, 0, 0.55f);
                headBox(0, hh + 2.05f, 0, 0.9f, 0.5f, hd + 1.0f, Skin.shade(c, 1.15f) & 0xFFFFFF, 0, 0.5f);       // the ridge
                headBox(0, hh - 1.0f, 0, hw + 3.0f, 0.35f, hd + 3.0f, Skin.shade(c, 0.85f) & 0xFFFFFF, 0, 0.6f);  // the brim
                headBox(0, hh - 1.0f, -hd / 2 - 1.9f, hw * 0.9f, 0.35f, 1.4f, Skin.shade(c, 0.85f) & 0xFFFFFF, 0, 0.6f);
                headBox(0, hh + 0.55f, -hd / 2 - 1.05f, 1.6f, 1.6f, 0.8f, 0x3A3A3E, 0.8f, 0.35f);                 // the lamp
                int lamp = Garments.color(head, "lamp", 0xF2D27A);
                m.set(headBase).translate(0, hh + 0.55f, -hd / 2 - 1.5f).scale(1.0f, 1.0f, 0.15f);
                put(box, 0, ((lamp >> 16) & 255) / 255f, ((lamp >> 8) & 255) / 255f, (lamp & 255) / 255f, 0.6f, 1, 0.3f, 0);
            }
            case "fez" -> {
                int band = Garments.color(head, "band", -1), tassel = Garments.color(head, "tassel", 0x1A1A1A);
                headBox(0, hh + 0.95f, 0.2f, hw * 0.66f, 2.6f, hd * 0.66f, c, 0, 0.9f);
                headBox(0, hh + 2.3f, 0.2f, hw * 0.6f, 0.15f, hd * 0.6f, Skin.shade(c, 0.8f) & 0xFFFFFF, 0, 0.9f);
                if (band >= 0) headBox(0, hh - 0.2f, 0.2f, hw * 0.68f, 0.5f, hd * 0.68f, band, 0.3f, 0.5f);
                float sw = (float) Math.sin(clock * 2.1 + a.id) * 0.12f + Math.min(0.5f, (float) Math.hypot(a.vx, a.vz) * 0.08f);
                m.set(headBase).translate(0, hh + 2.35f, 0.2f).rotateX(sw).translate(hw * 0.22f, 0, 0).rotateZ(-1.2f).translate(0, -1.0f, 0).scale(0.25f, 2.0f, 0.25f);
                put(box, tassel, 1, 0.9f, 0);
                m.set(headBase).translate(0, hh + 2.35f, 0.2f).rotateX(sw).translate(hw * 0.22f + 1.7f, -0.7f, 0).scale(0.55f, 0.8f, 0.55f);
                put(box, Skin.shade(tassel, 1.2f) & 0xFFFFFF, 1, 0.9f, 0);
            }
            case "straw_hat" -> {
                int weave = Garments.color(head, "weave", Skin.shade(c, 0.85f) & 0xFFFFFF), band = Garments.color(head, "band", 0x7A4A2A);
                headBox(0, hh - 0.35f, 0, hw + 7.0f, 0.32f, hd + 7.0f, c, 0, 1);
                headBox(0, hh - 0.6f, 0, hw + 8.2f, 0.3f, hd + 8.2f, weave, 0, 1);       // the brim's turned-down edge
                headBox(0, hh + 1.0f, 0, hw + 1.3f, 2.6f, hd + 1.3f, c, 0, 1);
                headBox(0, hh + 2.35f, 0, hw + 0.5f, 0.3f, hd + 0.5f, weave, 0, 1);
                headBox(0, hh + 0.05f, 0, hw + 1.45f, 0.65f, hd + 1.45f, band, 0, 0.9f);
            }
            case "cap" -> {
                headBox(0, hh - 0.15f, 0, hw + 0.7f, 1.9f, hd + 0.7f, c, 0, 0.95f);
                headBox(0, hh + 0.85f, 0, hw * 0.75f, 0.4f, hd * 0.75f, Skin.shade(c, 1.08f) & 0xFFFFFF, 0, 0.95f);
                m.set(headBase).translate(0, hh - 1.0f, -hd / 2 - 1.1f).rotateX(-0.18f).scale(hw * 0.82f, 0.28f, 2.3f);
                put(box, trim, 1, 0.9f, 0);
                headBox(0, hh - 1.0f, 0, hw + 0.75f, 0.3f, hd + 0.75f, trim, 0, 0.9f);
            }
            default -> { }
        }
    }

    /**
     * (0.4.5, gamefixes: every equipment tier its own look) What a tier's armour builds off the body by its design
     * (ArmourDesign): its pauldrons (slab, round, layered, spiked, flared), its helm's crest (a ridge, a plume, horns,
     * wings, a crown, spikes) and a glow behind the visor where its plates are lit from within, its knee guards.
     */
    private void armourPieces(Actor a, Body b, float[] tm, float tw, float td) {
        ItemDef body = a.eq.def(Slot.BODY), legs = a.eq.def(Slot.LEGS), head = a.eq.def(Slot.HEAD);
        if (body != null && body.tier != null && body.wear == null) {
            ArmourDesign ad = ArmourDesign.of(body.tier);
            int c = Skin.shade(body.color, 1.12f) & 0xFFFFFF, light = Skin.shade(body.color, 1.35f) & 0xFFFFFF;
            float mt = body.tier.metal() ? 0.75f : 0, ro = body.tier.metal() ? 0.4f : 0.85f;
            for (int s = -1; s <= 1; s += 2) {
                float x = s * (tw / 2 + 0.9f), y = b.torso[1] - 0.4f;
                switch (ad.pauldron()) {
                    case "slab" -> torsoBox(tm, x, y, 0, 3.8f, 2.4f, td + 1.8f, 0, c, ro, mt);
                    case "round" -> { torsoBox(tm, x, y, 0, 3.9f, 2.0f, td + 1.6f, 0, c, ro, mt); torsoBox(tm, x, y + 1.0f, 0, 3.0f, 0.8f, td + 0.9f, 0, light, ro, mt); }
                    case "layered" -> { for (int k = 0; k < 3; k++) torsoBox(tm, x + s * k * 0.35f, y + 0.4f - k * 0.95f, 0, 4.0f - k * 0.35f, 1.0f, td + 1.6f - k * 0.25f, s * 0.15f, k % 2 == 0 ? c : light, ro, mt); }
                    case "spiked" -> { torsoBox(tm, x, y, 0, 3.8f, 2.0f, td + 1.6f, 0, c, ro, mt); for (int k = -1; k <= 1; k++) torsoBox(tm, x + s * 0.6f, y + 1.9f, k * 1.4f, 0.7f, 2.2f, 0.7f, s * -0.4f, light, ro, mt); }
                    case "flared" -> { torsoBox(tm, x + s * 0.4f, y + 0.3f, 0, 4.4f, 0.7f, td + 2.2f, s * -0.45f, c, ro, mt); torsoBox(tm, x + s * 1.4f, y + 0.85f, 0, 1.8f, 0.55f, td + 2.6f, s * -0.6f, ad.accent() >= 0 ? ad.accent() : light, ro, mt); }
                    default -> { }
                }
            }
        }
        if (legs != null && legs.tier != null && legs.wear == null) {
            ArmourDesign ad = ArmourDesign.of(legs.tier);
            int c = legs.color, dark = Skin.shade(c, 0.72f) & 0xFFFFFF;
            float mt = legs.tier.metal() ? 0.75f : 0, ro = legs.tier.metal() ? 0.4f : 0.85f;
            if (!ad.knee().equals("none")) for (Seg sg : new Seg[]{Seg.R_LEG_LO, Seg.L_LEG_LO}) {
                System.arraycopy(rig.seg[sg.ordinal()], 0, seg.m, 0, 16);
                float lw = b.leg[0] * b.limb, ld = b.leg[2] * b.limb;
                switch (ad.knee()) {
                    case "slab" -> limbBox(0, -0.4f, -ld / 2 - 0.35f, lw + 0.9f, 2.0f, 0.8f, 0, c, ro, mt);
                    case "round" -> { limbBox(0, -0.35f, -ld / 2 - 0.3f, lw + 0.5f, 1.6f, 0.7f, 0, c, ro, mt); limbBox(0, -0.35f, -ld / 2 - 0.6f, lw * 0.5f, 0.9f, 0.4f, 0, Skin.shade(c, 1.15f) & 0xFFFFFF, ro, mt); }
                    case "spiked" -> { limbBox(0, -0.35f, -ld / 2 - 0.3f, lw + 0.5f, 1.6f, 0.7f, 0, c, ro, mt); limbBox(0, -0.2f, -ld / 2 - 0.95f, 0.45f, 0.45f, 1.0f, 0, dark, ro, mt); }
                    case "fan" -> { limbBox(0, -0.35f, -ld / 2 - 0.3f, lw + 0.5f, 1.5f, 0.7f, 0, c, ro, mt); for (int s = -1; s <= 1; s += 2) limbBox(s * (lw / 2 + 0.45f), -0.3f, -0.1f, 0.35f, 1.7f, ld * 0.8f, 0, ad.accent() >= 0 ? ad.accent() : dark, ro, mt); }
                    default -> { }
                }
            }
        }
        if (head != null && head.tier != null && head.wear == null && head.tier.metal()) {
            ArmourDesign ad = ArmourDesign.of(head.tier);
            float hw = b.head[0], hh = b.head[1], hd = b.head[2];
            int c = head.color, dark = Skin.shade(c, 0.72f) & 0xFFFFFF, light = Skin.shade(c, 1.15f) & 0xFFFFFF;
            switch (ad.crest()) {
                case "ridge" -> headBox(0, hh + 0.45f, 0.1f, 0.8f, 0.9f, hd + 0.4f, light, 0.75f, 0.4f);
                case "plume" -> { headBox(0, hh + 0.45f, 0.1f, 0.8f, 0.9f, hd + 0.2f, light, 0.75f, 0.4f);
                    m.set(headBase).translate(0, hh + 1.5f, 1.2f).rotateX(0.5f).scale(0.9f, 2.6f, hd * 0.75f); put(box, 0x9A1C1C, 1, 0.95f, 0); }
                case "horns" -> { for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 4; k++) {
                    m.set(headBase).translate(s * (hw / 2 + 0.6f + k * 0.8f), hh - 1.2f + k * 1.25f, 0.2f + k * 0.35f).rotateZ(s * (-1.0f + k * 0.42f)).scale(1.3f - k * 0.25f, 1.6f, 1.3f - k * 0.25f);
                    put(box, k == 3 ? 0xF0E2BC : 0xD8C8A0, 1, 0.6f, 0); } }
                case "wings" -> { for (int s = -1; s <= 1; s += 2) { m.set(headBase).translate(s * (hw / 2 + 0.3f), hh - 0.2f, 0.6f).rotateZ(s * -0.7f).rotateY(s * 0.35f).scale(0.3f, 2.6f, 1.8f); put(box, light, 1, 0.35f, 0.8f); } }
                case "crown" -> { for (int k = 0; k < 8; k++) { double an = k * Math.PI / 4; m.set(headBase).translate((float) Math.cos(an) * (hw / 2 + 0.2f), hh + 0.55f, (float) Math.sin(an) * (hd / 2 + 0.2f)).scale(0.6f, 1.2f, 0.6f);
                    put(box, ad.accent() >= 0 ? ad.accent() : light, 1, 0.3f, 0.9f); } headBox(0, hh + 0.05f, 0, hw + 0.6f, 0.4f, hd + 0.6f, ad.accent() >= 0 ? ad.accent() : light, 0.9f, 0.3f); }
                case "spikes" -> { for (int k = -2; k <= 2; k++) { m.set(headBase).translate(0, hh + 0.9f - Math.abs(k) * 0.25f, k * 1.3f).scale(0.5f, 1.9f - Math.abs(k) * 0.35f, 0.5f); put(box, dark, 1, 0.45f, 0.7f); } }
                default -> { }
            }
            // a glow behind the visor (molten plate, the malevolent)
            if (ad.glow() >= 0) {
                int gl = ad.glow();
                m.set(headBase).translate(0, hh * 0.58f, -hd / 2 + 0.25f).scale(hw * 0.7f, 0.5f, 0.1f);
                put(box, 0, ((gl >> 16) & 255) / 255f, ((gl >> 8) & 255) / 255f, (gl & 255) / 255f, 1.4f, 1, 0.5f, 0);
            }
        }
    }

    /** A box on the torso (model pixels in the torso's frame), turned about z. */
    void torsoBox(float[] torsoLocal, float x, float y, float z, float w, float h, float d, float rotZ, int rgb, float rough, float metal) {
        System.arraycopy(torsoLocal, 0, seg.m, 0, 16);
        m.set(root).mul(seg).translate(x, y, z).rotateZ(rotZ).scale(w, h, d);
        put(box, rgb, 1, rough, metal);
    }

    /** A box on the limb whose frame is in seg (model pixels from its joint). */
    void limbBox(float x, float y, float z, float w, float h, float d, float rotX, int rgb, float rough, float metal) {
        m.set(root).mul(seg).translate(x, y, z).rotateX(rotX).scale(w, h, d);
        put(box, rgb, 1, rough, metal);
    }

    /** A box on the head (model pixels from the head's pivot at the neck). */
    void headBox(float x, float y, float z, float w, float h, float d, int rgb, float metal, float rough) {
        m.set(headBase).translate(x, y, z).scale(w, h, d);
        put(box, rgb, 1, rough, metal);
    }

    /** (0.5.2) The renderer's clock (s), for the regalia's sway. */
    double clock() { return clock; }

    /** (0.4.5) An outfit's insignia: a cord round the neck and a disc at the breastbone with its mark. */
    private void insignia(float[] torsoLocal, Body b, ItemDef d) {
        int cord = Garments.color(d, "cord", 0x2A2230), mark = Garments.color(d, "mark", 0x5B2C7A);
        float top = b.torso[1], front = -b.torso[2] * b.depth / 2f - 0.9f, half = 1.6f, drop = 2.9f;
        System.arraycopy(torsoLocal, 0, seg.m, 0, 16);
        for (int s = -1; s <= 1; s += 2) {
            float x0 = s * half, y0 = top - 0.1f, x1 = 0, y1 = top - drop;
            float len = (float) Math.hypot(x1 - x0, y1 - y0), ang = (float) Math.atan2(y1 - y0, x1 - x0);
            m.set(root).mul(seg).translate((x0 + x1) / 2, (y0 + y1) / 2, front).rotateZ(ang).scale(len, 0.24f, 0.24f);
            put(box, cord, 1, 0.9f, 0);
        }
        m.set(root).mul(seg).translate(0, top - drop - 0.6f, front - 0.08f).scale(1.3f, 1.3f, 0.3f);
        put(box, d.color, 1, 0.3f, 0.8f);
        m.set(root).mul(seg).translate(0, top - drop - 0.6f, front - 0.26f).scale(0.35f, 0.95f, 0.08f);
        put(box, mark, 1, 0.6f, 0);
        m.set(root).mul(seg).translate(0, top - drop - 0.6f, front - 0.26f).scale(0.95f, 0.35f, 0.08f);
        put(box, mark, 1, 0.6f, 0);
    }

    /** A skirt (or a hem) as a front and a back panel hung from the hips, each tipped out as far as the thighs swing. */
    /**
     * A hem or a skirt: a ring of overlapping strips round the hips, each hanging from the waist and pushed out by the
     * thigh on its side - the front strips when that leg steps forward, the back ones when it swings back - with a
     * little flare for loose cloth, so the cloth moves with the stride instead of swinging as two boards (and shows no
     * corner at the hip). Pleated cloth alternates light and dark strips; a split front leaves the front strip out.
     */
    private void panels(float[] torsoLocal, float w, float d, float len, float fwd, float back, int rgb, boolean pleats, boolean splitFront) {
        panels(torsoLocal, w, d, len, fwd, back, rgb, pleats, splitFront, box);
    }

    private void panels(float[] torsoLocal, float w, float d, float len, float fwd, float back, int rgb, boolean pleats, boolean splitFront, int panel) {
        float[] qr = rig.seg[Seg.R_LEG_UP.ordinal()], ql = rig.seg[Seg.L_LEG_UP.ordinal()];
        float angR = thighAngle(qr, torsoLocal), angL = thighAngle(ql, torsoLocal);   // + the thigh forward
        int n = 12;
        float rx = w / 2, rz = d / 2, circ = (float) (Math.PI * (3 * (rx + rz) - Math.sqrt((3 * rx + rz) * (rx + 3 * rz))));
        float flare = 0.05f + Math.max(0, (w - 8) * 0.012f);
        float r0 = ((rgb >> 16) & 255) / 255f, g0 = ((rgb >> 8) & 255) / 255f, b0 = (rgb & 255) / 255f;
        // each strip's push first, then smoothed round the ring so neighbours lean together (cloth, not a fringe)
        float[] outs = new float[n], pxs = new float[n], pzs = new float[n], nxs = new float[n], nzs = new float[n];
        for (int i = 0; i < n; i++) {
            double th = (i + 0.5) * 2 * Math.PI / n;
            float px = (float) Math.cos(th) * rx, pz = (float) Math.sin(th) * rz;
            float nx = (float) Math.cos(th) / rx, nz = (float) Math.sin(th) / rz, nl = (float) Math.hypot(nx, nz);
            nx /= nl; nz /= nl;
            float nf = -nz, leg = px >= 0 ? angR : angL;
            float out = flare + Math.max(0, leg) * Math.max(0, nf) * 1.05f + Math.max(0, -leg) * Math.max(0, -nf) * 1.05f;
            out += Math.abs(angR - angL) * 0.18f * (1 - Math.abs(nf));
            outs[i] = Math.min(out, 1.05f); pxs[i] = px; pzs[i] = pz; nxs[i] = nx; nzs[i] = nz;
        }
        for (int pass = 0; pass < 3; pass++) {
            float[] t = outs.clone();
            for (int i = 0; i < n; i++) outs[i] = 0.25f * t[(i + n - 1) % n] + 0.5f * t[i] + 0.25f * t[(i + 1) % n];
        }
        for (int i = 0; i < n; i++) {
            float px = pxs[i], pz = pzs[i], nx = nxs[i], nz = nzs[i], nf = -nz, out = outs[i];
            if (splitFront && nf > 0.93f) continue;
            float yaw = (float) Math.atan2(nx, nz);
            // (gamefixes: the cloth looked bad) wide enough to close the ring at the hem, not only at the waist: a strip
            // as narrow as the waist's share opened into a fringe of slits the further it swung out
            float stripW = Math.max(circ / n * 1.35f, (circ + 2 * (float) Math.PI * len * (float) Math.sin(out)) / n * 1.15f);
            System.arraycopy(torsoLocal, 0, seg.m, 0, 16);
            m.set(root).mul(seg).translate(px, 0.8f, pz).rotateY(yaw).rotateX(-out).translate(0, -len / 2, 0).scale(stripW, len, 0.6f);
            float sh = (nf > 0 ? 1f : 0.93f) * (pleats && i % 2 == 1 ? 0.9f : 1f);
            put(panel, 0, r0 * sh, g0 * sh, b0 * sh, 0, 1, 0.9f, 0);
        }
    }

    /**
     * (0.3.5, gamefixes: cloth glitched on a sneaking figure and on a carried body) how far a thigh swings forward (+) or
     * back (-) of the torso it hangs from, in radians - read in the torso's own frame, not the figure's: a figure bent
     * over to sneak, or a body slung over a shoulder, had its thighs read against the world's upright, and its skirt and
     * hem flung out flat. Held to what cloth hanging from the hips can follow (a crouch's knees drape it, not lift it).
     */
    private static float thighAngle(float[] thigh, float[] torso) {
        return Math.clamp(thighPitch(thigh,torso),-.75f,1f);
    }

    private static float thighPitch(float[] thigh, float[] torso) {
        float yl = (float) Math.sqrt(torso[4] * torso[4] + torso[5] * torso[5] + torso[6] * torso[6]), zl = (float) Math.sqrt(torso[8] * torso[8] + torso[9] * torso[9] + torso[10] * torso[10]);
        float up = (thigh[4] * torso[4] + thigh[5] * torso[5] + thigh[6] * torso[6]) / Math.max(1e-4f, yl);
        float back = (thigh[4] * torso[8] + thigh[5] * torso[9] + thigh[6] * torso[10]) / Math.max(1e-4f, zl);
        return (float) Math.atan2(back, up);
    }

    /** A box hung from a point on the torso frame: its top there, tilted about the frame's x, w x len x d pixels. */
    void hangBox(float[] torsoLocal, float x, float y, float z, float w, float len, float d, float tilt, int rgb, float shade) {
        System.arraycopy(torsoLocal, 0, seg.m, 0, 16);
        m.set(root).mul(seg).translate(x, y, z).rotateX(tilt).translate(0, -len / 2, 0).scale(w, len, d);
        put(box, rgb, shade, 0.9f, 0);
    }

    /** A point in figure space (pixels) to the world, through the root. */
    private float[] world(float[] p) { float[] o = new float[3]; root.transformPoint(p[0], p[1], p[2], o); return o; }
    private float[] worldDir(float[] d) { float[] o = new float[3]; root.transformDir(d[0], d[1], d[2], o); return norm(o); }

    /** A target dummy: post, sack body, arms; it rocks when struck. */
    private void dummy(Actor d, double t) {
        float wob = d.cs.flash * (float) Math.sin(t * 30) * 0.2f;
        float[] base = {d.x, d.y, d.z};
        float[] top = {d.x + wob * 0.6f, d.y + 1.55f, d.z};
        limb(base, add(base, new float[]{0, 1, 0}, 0.4f), 0.12f, 0.12f, d.yaw, 0x6A4A2A, 1, 0.9f, 0);
        limb(add(base, new float[]{0, 1, 0}, 0.4f), top, 0.42f, 0.32f, d.yaw, 0xC8B080, 1 + d.cs.flash, 0.95f, 0);
        if (d.eq.def(Slot.BODY) != null) limb(add(base, new float[]{0, 1, 0}, 0.75f), add(top, new float[]{0, 1, 0}, -0.15f), 0.46f, 0.36f, d.yaw, d.eq.def(Slot.BODY).color, 1, 0.4f, 0.7f);
        float[] R = right(d.yaw);
        limb(add(add(top, R, -0.5f), new float[]{0, 1, 0}, -0.3f), add(add(top, R, 0.5f), new float[]{0, 1, 0}, -0.3f), 0.08f, 0.08f, d.yaw, 0x6A4A2A, 1, 0.9f, 0);
        limb(add(top, new float[]{0, 1, 0}, 0.05f), add(top, new float[]{0, 1, 0}, 0.3f), 0.26f, 0.24f, d.yaw, 0xD8C090, 1, 0.95f, 0);
    }

    /** The figure's pose as Sydney's fifteen joint points (world), kept on the actor: what a physical reaction starts from. */
    private void keepPose(Actor a, Body b) {
        if (a.posePts == null) a.posePts = new float[AstrattoNative.RD_PARTICLES * 3];
        float[] tm = rig.seg[Seg.TORSO.ordinal()], hm = rig.seg[Seg.HEAD.ordinal()];
        putPose(a, AstrattoNative.RD_PELVIS, new float[]{tm[12], tm[13], tm[14]});
        putPose(a, AstrattoNative.RD_NECK, new float[]{hm[12], hm[13], hm[14]});
        putPose(a, AstrattoNative.RD_HEAD, new float[]{hm[12] + hm[4] * 5, hm[13] + hm[5] * 5, hm[14] + hm[6] * 5});
        for (int k = 0; k < 2; k++) {
            // k 0: the right side, 1: the left (the rig's order); the API's points are left first
            float[] up = rig.seg[(k == 0 ? Seg.R_ARM_UP : Seg.L_ARM_UP).ordinal()], lo = rig.seg[(k == 0 ? Seg.R_ARM_LO : Seg.L_ARM_LO).ordinal()];
            int sh = k == 0 ? AstrattoNative.RD_R_SHOULDER : AstrattoNative.RD_L_SHOULDER;
            putPose(a, sh, new float[]{up[12], up[13], up[14]});
            putPose(a, sh + 1, new float[]{lo[12], lo[13], lo[14]});
            putPose(a, sh + 2, rig.hand[k]);
            float[] th = rig.seg[(k == 0 ? Seg.R_LEG_UP : Seg.L_LEG_UP).ordinal()], sn = rig.seg[(k == 0 ? Seg.R_LEG_LO : Seg.L_LEG_LO).ordinal()];
            int hp = k == 0 ? AstrattoNative.RD_R_HIP : AstrattoNative.RD_L_HIP;
            putPose(a, hp, new float[]{th[12], th[13], th[14]});
            putPose(a, hp + 1, new float[]{sn[12], sn[13], sn[14]});
            putPose(a, hp + 2, new float[]{sn[12] - sn[4] * Body.SHIN, sn[13] - sn[5] * Body.SHIN, sn[14] - sn[6] * Body.SHIN});
        }
        a.poseAt = clock;
        a.poseX=a.x; a.poseY=a.y; a.poseZ=a.z; a.poseYaw=a.yaw;
    }

    private void putPose(Actor a, int i, float[] figurePoint) { float[] w = world(figurePoint); a.posePts[i * 3] = w[0]; a.posePts[i * 3 + 1] = w[1]; a.posePts[i * 3 + 2] = w[2]; }

    /** A dead NPC: their own figure's segments laid between the ragdoll's particles as the engine has them. */
    /**
     * (0.2.2, gamefixes: fire did not char people or the dead) a body in Sydney's hands - a burning person rolling on the
     * ground, a corpse - darkens with its burns as a standing figure does; burnt through, nearly black.
     */
    /** Whether the garments are being hung on a body in Sydney's hands (world-frame segments). */
    private boolean ragdollCloth;
    private void ragdoll(Snapshots.Ragdoll rd, Actor n) {
        float ch = n.charred;
        // (a corpse burnt where it lay is charred through its own object as well)
        if (!n.alive && n instanceof Npc np && sceneGame != null && sceneGame.objects.get(np.corpse) instanceof rpg.objects.Corpse c) ch = Math.max(ch, Math.max(c.charred, c.decay * 0.22f));
        float previous = charTint; charTint = 1 - ch * 0.8f;
        try { ragdollModel(rd, n); } finally { charTint = previous; }
    }
    private void ragdollModel(Snapshots.Ragdoll rd, Actor n) {
        int[][] fig = figure(n, n.look);
        // A fallen or carried body's shoulders define its frame; world yaw loses roll and pitch.
        int ls = AstrattoNative.RD_L_SHOULDER * 3, rs = AstrattoNative.RD_R_SHOULDER * 3;
        float[] rr = norm(new float[]{rd.p[rs] - rd.p[ls], rd.p[rs + 1] - rd.p[ls + 1], rd.p[rs + 2] - rd.p[ls + 2]});
        Object[][] bones = {
                {Seg.TORSO, AstrattoNative.RD_PELVIS, AstrattoNative.RD_NECK, true}, {Seg.HEAD, AstrattoNative.RD_NECK, AstrattoNative.RD_HEAD, true},
                {Seg.L_ARM_UP, AstrattoNative.RD_L_SHOULDER, AstrattoNative.RD_L_ELBOW, false}, {Seg.L_ARM_LO, AstrattoNative.RD_L_ELBOW, AstrattoNative.RD_L_WRIST, false},
                {Seg.R_ARM_UP, AstrattoNative.RD_R_SHOULDER, AstrattoNative.RD_R_ELBOW, false}, {Seg.R_ARM_LO, AstrattoNative.RD_R_ELBOW, AstrattoNative.RD_R_WRIST, false},
                {Seg.L_LEG_UP, AstrattoNative.RD_L_HIP, AstrattoNative.RD_L_KNEE, false}, {Seg.L_LEG_LO, AstrattoNative.RD_L_KNEE, AstrattoNative.RD_L_ANKLE, false},
                {Seg.R_LEG_UP, AstrattoNative.RD_R_HIP, AstrattoNative.RD_R_KNEE, false}, {Seg.R_LEG_LO, AstrattoNative.RD_R_KNEE, AstrattoNative.RD_R_ANKLE, false}};
        boolean[] gone = goneSegs(n);
        for (Object[] bn : bones) {
            Seg s = (Seg) bn[0];
            if (gone[s.ordinal()]) continue;
            int a = (int) bn[1], c = (int) bn[2];
            float[] p0 = {rd.p[a * 3], rd.p[a * 3 + 1], rd.p[a * 3 + 2]}, p1 = {rd.p[c * 3], rd.p[c * 3 + 1], rd.p[c * 3 + 2]};
            boolean up = (boolean) bn[3];
            float[] y = norm(up ? new float[]{p1[0] - p0[0], p1[1] - p0[1], p1[2] - p0[2]} : new float[]{p0[0] - p1[0], p0[1] - p1[1], p0[2] - p1[2]});
            float d = rr[0] * y[0] + rr[1] * y[1] + rr[2] * y[2];
            float[] x = norm(new float[]{rr[0] - y[0] * d, rr[1] - y[1] * d, rr[2] - y[2] * d});
            float[] z = cross(x, y);
            float px = Body.PX;
            float[] mm = m.m;
            mm[0] = x[0] * px; mm[1] = x[1] * px; mm[2] = x[2] * px; mm[3] = 0;
            mm[4] = y[0] * px; mm[5] = y[1] * px; mm[6] = y[2] * px; mm[7] = 0;
            mm[8] = z[0] * px; mm[9] = z[1] * px; mm[10] = z[2] * px; mm[11] = 0;
            mm[12] = p0[0]; mm[13] = p0[1]; mm[14] = p0[2]; mm[15] = 1;
            put(fig[0][s.ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, 0.9f, 0);
            put(fig[1][s.ordinal()], 0, 0.9f, 0.9f, 0.9f, 0, 1, 0.9f, 0);
            if (s == Seg.HEAD) headBase.set(m);
            System.arraycopy(mm, 0, rig.seg[s.ordinal()], 0, 16);
        }
        // (0.3.3, gamefixes: combat reactions) the clothes go with the body: a skirt, a robe's hem, a collar and the toes
        // of the shoes vanished the instant a blow handed someone to Sydney - the segments' frames are the world's here,
        // so the root is the identity and the hang of the cloth is held to its standing range
        if (!gone[Seg.TORSO.ordinal()] && n.look != null) {
            root.identity(); ragdollCloth = true;
            try { garments(n, n.look, Body.of(n.look)); } finally { ragdollCloth = false; }
        }
        // the hair stays on the head, and the dead lie with their eyes closed (the living, reeling, still blink)
        if (!gone[Seg.HEAD.ordinal()]) headUnits(n, n.look, Body.of(n.look), !n.alive || eyesShut(n, false), false);
        // a body in Sydney's hands still holds what it held, at the wrist along the forearm - living, or dead until the
        // weapon is taken from it
        {
            ItemDef main = n.main(), off = n.off();
            boolean bow = main != null && main.family == Family.BOW;
            for (int k = 0; k < 2; k++) {
                ItemDef holds = bow ? (k == 1 ? main : null) : k == 0 ? main : off;
                if (holds == null || gone[(k == 0 ? Seg.R_ARM_LO : Seg.L_ARM_LO).ordinal()]) continue;
                int el = k == 0 ? AstrattoNative.RD_R_ELBOW : AstrattoNative.RD_L_ELBOW, wr = el + 1;
                float[] grip = {rd.p[wr * 3], rd.p[wr * 3 + 1], rd.p[wr * 3 + 2]};
                float[] fore = norm(new float[]{grip[0] - rd.p[el * 3], grip[1] - rd.p[el * 3 + 1], grip[2] - rd.p[el * 3 + 2]});
                // a blade held out along the forearm, a shield across it
                held(holds, new float[]{grip[0] + fore[0] * 0.06f, grip[1] + fore[1] * 0.06f, grip[2] + fore[2] * 0.06f}, fore, rd.yaw, holds.family == Family.SHIELD);
            }
        }
    }

    // ------------------------------------------------------------------ objects
    private void object(Rpg g,WorldObject o,float dt) {
        float previous=charTint;charTint=1-o.charred*0.86f;
        try { objectModel(g,o,dt); } finally { charTint=previous; }
    }
    /**
     * (0.3.8) A crate, a box, a barrel or a sign as it lies (its rigid body's pose) and as it is now: its mesh is remade
     * from its own voxels whenever a blow has taken some away.
     */
    private void breakable(Rpg g, rpg.objects.Breakable b) {
        if (b.broken) return;
        if (b.gpu == 0 && b.gpuMetal == 0 || b.gpuVersion != b.version) {
            if (b.gpu != 0) r.release(AstrattoNative.RES_MESH, b.gpu);
            if (b.gpuMetal != 0) r.release(AstrattoNative.RES_MESH, b.gpuMetal);
            float[][] v = VoxMesh.build(new ItemModels.Model(b.vox, b.form.sx / 2f, b.form.sy / 2f, b.form.sz / 2f));
            b.gpuMetal = upload(v[0]); b.gpu = upload(v[1]); b.gpuVersion = b.version;
        }
        Snapshots.Rigid rb = b.fit == null ? g.lastRigids.body(b.body) : null;
        if (rb != null) rb.matrix(m.m);
        else { looseItemPose.x = b.x; looseItemPose.y = b.y; looseItemPose.z = b.z; looseItemPose.qw = b.qw; looseItemPose.qx = b.qx; looseItemPose.qy = b.qy; looseItemPose.qz = b.qz; looseItemPose.matrix(m.m); }
        float k = rpg.objects.Breakable.VOXEL / ItemModels.VOX;
        m.scale(k, k, k);
        if (b.gpuMetal != 0) put(b.gpuMetal, 0, 1, 1, 1, 0, 1, 0.35f, 0.85f);
        if (b.gpu != 0) put(b.gpu, 0, 1, 1, 1, 0, 1, 0.86f, 0);
    }

    /** (0.3.8) A furnishing with parts knocked off it: its own mesh of what is left, remade when a blow takes more. */
    private void wreckedFurniture(Rpg g, Furniture fu, rpg.objects.Wreckage.State ws) {
        Props.Layer[] ls = rpg.objects.Wreckage.model(fu);
        if (ws.gpu == null || ws.gpuVersion != ws.version) {
            if (ws.gpu != null) for (int id : ws.gpu) if (id != 0) r.release(AstrattoNative.RES_MESH, id);
            ls = g.wreckage.remaining(fu);
            ws.gpu = new int[ls.length];
            for (int i = 0; i < ls.length; i++) {
                if (ls[i].boxes().count()==0) continue;
                float[] vertices=ls[i].boxes().vertices();
                if(ws.street!=null) vertices=ws.street.mesh(fu.kind,vertices);
                ws.gpu[i]=r.mesh(vertices,vertices.length/10);
            }
            ws.gpuVersion = ws.version;
        }
        boolean off=ws.street!=null && (ws.powerCut() || fu.kind.light()!=null && rpg.ai.Stealth.daylight(g.state.hourOfDay())>.45f);
        for (int i=0;i<ws.gpu.length;i++) if(ws.gpu[i]!=0) {
            float tint=off && ls[i].emissive()>0 ? .23f : 1;
            put(ws.gpu[i],0,tint,tint,tint,off?0:ls[i].emissive(),1,ls[i].rough(),ls[i].metal());
        }
    }

    /** (0.3.8) The parts knocked off the furniture, each where its body lies. */
    private void furnitureShards(Rpg g) {
        if (g.wreckage == null) return;
        for(int id:g.wreckage.freed) r.release(AstrattoNative.RES_MESH,id);
        g.wreckage.freed.clear();
        for(var e:g.wreckage.states.entrySet()) {
            var s=e.getValue().street;
            if(s==null || s.body==0) continue;
            var rb=g.lastRigids.body(s.body);
            if(rb==null || !(g.objects.get(e.getKey()) instanceof Furniture f)) continue;
            rb.matrix(m.m);
            m.translate(0,-s.centre,0);
            wreckedFurniture(g,f,e.getValue());
        }
        for (rpg.objects.Wreckage.Shard s : g.wreckage.shards) {
            Snapshots.Rigid rb = g.lastRigids.body(s.body);
            if (rb == null) continue;
            rb.matrix(m.m);
            m.scale(s.sx, s.sy, s.sz);
            int rgb = Math.round(s.r * 255) << 16 | Math.round(s.gr * 255) << 8 | Math.round(s.b * 255);
            put(box, rgb, 1, s.rough, s.metal);
        }
    }

    /** (0.3.8) The boards of the broken ones where they fell, and the meshes of the gone let go. */
    private void breakableDebris(Rpg g) {
        if (g.breakables == null) return;
        for (int id : g.breakables.freed) r.release(AstrattoNative.RES_MESH, id);
        g.breakables.freed.clear();
        float k = rpg.objects.Breakable.VOXEL / ItemModels.VOX;
        for (rpg.objects.Breakables.Piece p : g.breakables.debris) {
            Snapshots.Rigid rb = g.lastRigids.body(p.body);
            if (rb == null) continue;
            if (p.gpu == 0 && p.gpuMetal == 0) { float[][] v = VoxMesh.build(new ItemModels.Model(p.vox, p.cx, p.cy, p.cz)); p.gpuMetal = upload(v[0]); p.gpu = upload(v[1]); }
            rb.matrix(m.m);
            m.scale(k, k, k);
            if (p.gpuMetal != 0) put(p.gpuMetal, 0, 1, 1, 1, 0, 1, 0.35f, 0.85f);
            if (p.gpu != 0) put(p.gpu, 0, 1, 1, 1, 0, 1, 0.86f, 0);
        }
    }

    /**
     * (0.3.8) The light a furnishing gives: candles and chandeliers burn in a room all day (as its lamps do), a fire in its
     * grate only while it has wood - and the fire itself, flames off the logs. The nearest few cast shadows.
     */
    /** A piece's model key and seed (its kind, size and look), made once. */
    private static void furnitureKey(Furniture fu) {
        fu.drawSeed = rpg.objects.Wreckage.seed(fu);
        fu.drawKey = "furn:" + rpg.objects.Wreckage.modelKey(fu);
    }
    /**
     * (0.4.4, optimisation: the stutter walking into town) every piece of furniture's model made before play: each kind,
     * size and look was built the first time it came into view - a frame of forty or fifty milliseconds each time.
     */
    public void prewarmFurniture(Rpg g) { prewarmFurniture(g, () -> {}); }
    public void prewarmFurniture(Rpg g, Runnable pump) {
        long t0 = System.nanoTime(); int made = 0;
        for (Furniture fu : g.objects.furniture) {
            if (fu.drawKey == null) furnitureKey(fu);
            if (layerIds.containsKey(fu.drawKey)) continue;
            layers(fu.drawKey, () -> rpg.objects.Wreckage.model(fu));
            made++; pump.run();
        }
        System.out.printf("[Load] %d furniture models made in %.2fs%n", made, (System.nanoTime() - t0) / 1e9);
    }

    /** Doors on their hinges and whatever's laid out inside. Leaves the matrix where it found it. */
    private void smartParts(Furniture fu, float w) {
        if (fu.leaves == null) fu.leaves = SmartModels.leaves(fu);
        if (fu.leaves.isEmpty() && fu.display == null) return;
        float open = fu.swing(clock), yaw = fu.yaw();
        for (SmartModels.Leaf l : fu.leaves) {
            m.identity().translate(fu.x, fu.floor, fu.z).rotateY(yaw).translate(l.x(), l.y(), l.z());
            if (l.lid()) m.rotateX(l.swing() * open); else m.rotateY(l.run() * l.swing() * open);
            drawLayers("leaf:" + l.key(), l.model());
        }
        m.identity().translate(fu.x, fu.floor, fu.z).rotateY(yaw);
        if (fu.display != null) drawLayers(fu.displayKey, () -> SmartModels.jewels(w, fu.display));
    }

    private static final float[] SCREEN = {5.5f, .7f, 1.1f, 1.9f, 1.05f};
    private void furnitureLight(Rpg g, Furniture fu) {
        float[] l = fu.kind.light();
        if (fu.interior == InteriorModel.TV && fu.state == 1) l = SCREEN;   // Jim: the telly, blue on the wall opposite and out of the window
        if (l == null || !inFog(fu.x, fu.z, 10)) return;
        if ((fu.kind == Furniture.Kind.FLOOR_LAMP || fu.kind == Furniture.Kind.JUKEBOX) && fu.state == 0) return;
        if (fu.kind.failure != null) {
            if (rpg.ai.Stealth.daylight((float) g.state.hourOfDay()) > .45f) return;
            var state = g.wreckage.states.get(fu.id);
            if (state != null && state.powerCut()) return;
            float reach = fu.kind == Furniture.Kind.STREET_LIGHT ? 1.23f : 0;
            pointLight(fu.x-reach*(float)Math.sin(fu.yaw()),fu.floor+l[4],fu.z-reach*(float)Math.cos(fu.yaw()),
                    l[0],l[1],l[2],l[3],Math.hypot(fu.x-camX,fu.z-camZ)<24 ? AstrattoNative.LIGHT_SHADOW : 0);
            return;
        }
        // (0.4.6, gamefixes: a broken chandelier still lit the room) a broken light gives none; one knocked about gives less
        // (its candles gone with the parts that held them)
        var wr = g.wreckage == null ? null : g.wreckage.states.get(fu.id);
        float whole = wr == null ? 1 : wr.wrecked ? 0 : 1 - wr.gone.cardinality() / (float) Math.max(1, wr.hp.length);
        if (whole < 0.6f) return;
        if (whole < 1) l = new float[]{l[0] * whole, l[1] * whole, l[2] * whole, l[3] * whole, l[4]};
        float y = fu.floor + (l[4] < 0 ? fu.h + l[4] : l[4]);
        float flick = 0.9f + 0.07f * (float) Math.sin(clock * 9.1 + fu.id) + 0.03f * (float) Math.sin(clock * 23.7 + fu.id * 3);
        if (fu.kind == Furniture.Kind.FIREPLACE) {
            if (fu.fuel <= 0) return;
            float k = Math.min(1, fu.fuel / 30f);
            float fx = fu.x - (float) Math.sin(fu.yaw()) * -0.08f, fz = fu.z - (float) Math.cos(fu.yaw()) * -0.08f;
            cmd.emitter(fu.id ^ 0x46495245L, AstrattoNative.EMITTER_ATTACHED_FIRE, fx, fu.floor + 0.22f, fz, 0.12f, 30 * k, 0.12f, 0.45f, 5, 1.8f, 0.3f, 0, 0.5f, 0);
            flick *= 0.85f + 0.15f * (float) Math.sin(clock * 5.3 + fu.id);
            pointLight(fx, y, fz, l[0] * (0.6f + 0.4f * k), l[1] * flick * k, l[2] * flick * k, l[3] * flick * k, (float) Math.hypot(fu.x - camX, fu.z - camZ) < 14 ? AstrattoNative.LIGHT_SHADOW : 0);
            return;
        }
        // a sconce's flame stands out from its wall, not at the cell's middle
        float lx = fu.x, lz = fu.z;
        if (l == SCREEN) { lx += fu.front()[0] * .6f; lz += fu.front()[1] * .6f; }
        if (fu.kind == Furniture.Kind.SCONCE) { lx += (float) Math.sin(fu.yaw()) * 0.3f; lz += (float) Math.cos(fu.yaw()) * 0.3f; }
        pointLight(lx, y, lz, l[0], l[1] * flick, l[2] * flick, l[3] * flick, fu.kind == Furniture.Kind.CHANDELIER && (float) Math.hypot(fu.x - camX, fu.z - camZ) < 12 ? AstrattoNative.LIGHT_SHADOW : 0);
    }

    private final java.util.Map<ItemModels.Model,int[]> itemBounds=new java.util.IdentityHashMap<>();
    private int[] itemBounds(ItemModels.Model model){return itemBounds.computeIfAbsent(model,m->astratto.voxel.VoxRaster.bounds(m.vox()));}
    private final Snapshots.Rigid looseItemPose=new Snapshots.Rigid();
    private void objectModel(Rpg g, WorldObject o, float dt) {
        if (o instanceof rpg.objects.Breakable b) { breakable(g, b); return; }
        if(o instanceof GroundItem gi && gi.rotation!=null) {
            var model=ItemModels.of(gi.stack.def);int[] bounds=itemBounds(model);float unit=ItemModels.VOX;
            looseItemPose.x=gi.x;looseItemPose.y=gi.y;looseItemPose.z=gi.z;looseItemPose.qw=gi.rotation[0];looseItemPose.qx=gi.rotation[1];looseItemPose.qy=gi.rotation[2];looseItemPose.qz=gi.rotation[3];looseItemPose.matrix(m.m);
            m.translate(-((bounds[0]+bounds[3])*0.5f-model.gx())*unit,-((bounds[1]+bounds[4])*0.5f-model.gy())*unit,-((bounds[2]+bounds[5])*0.5f-model.gz())*unit);
            drawItem(gi.stack.def,0);
        } else if (o instanceof GroundItem gi && gi.dir != null) {
            // one arrow, bolt or thrown blade - or a weapon fallen from a dead hand - exactly as it lies: lodged where it
            // struck, or as its body came to rest
            float len = CombatSystem.lyingLength(gi.stack.def);
            ItemDef ld = gi.stack.def;
            if (ld.family == Family.ARROW || ld.family == Family.BOLT || ld.family == Family.THROWN) held(ld, gripBehind(ld, new float[]{gi.x + gi.dir[0] * len / 2, gi.y + gi.dir[1] * len / 2, gi.z + gi.dir[2] * len / 2}, gi.dir), gi.dir, gi.id * 1.7f, false);
            else {
                // a fallen weapon lies centred on its own model's middle
                ItemModels.Model md = ItemModels.of(ld);
                int[] bb = itemBounds(md);
                float back = ((bb[1] + bb[4]) * 0.5f - md.gy()) * ItemModels.VOX;
                held(ld, new float[]{gi.x - gi.dir[0] * back, gi.y - gi.dir[1] * back, gi.z - gi.dir[2] * back}, gi.dir, gi.id * 1.7f, false);
            }
        } else if (o instanceof GroundItem gi) {
            // the item's own model on the ground: long things lie down, the rest stand on their base
            ItemDef d = DrugModels.look(gi.stack);
            ItemModels.Model md = ItemModels.of(d);
            int[] bb = itemBounds(md);
            float v = ItemModels.VOX, cx = (bb[0] + bb[3]) / 2f, cy = (bb[1] + bb[4]) / 2f, cz = (bb[2] + bb[5]) / 2f;
            // (0.5.2) anything three voxels deep or less lies flat (a garment, a sash, a chain laid down stood on its edge
            // like a board), on the ground rather than sunk into it - a flat thing's lowest layer was under the grass
            boolean lies = (bb[4] - bb[1]) > 1.5f * Math.max(bb[3] - bb[0], bb[5] - bb[2]) || (bb[5] - bb[2]) <= 3;
            m.identity().translate(gi.x, gi.y - (lies ? 0.012f : 0.04f), gi.z).rotateY(gi.id * 1.7f);
            if (lies) m.rotateX((float) (-Math.PI / 2)).translate(-(cx - md.gx()) * v, -(cy - md.gy()) * v, -(bb[2] - md.gz()) * v);
            else m.translate(-(cx - md.gx()) * v, -(bb[1] - md.gy()) * v, -(cz - md.gz()) * v);
            drawItem(d, 0);
        } else if (o instanceof Fire f) {
            for (int i = 0; i < 3; i++) { m.identity().translate(f.x, f.y + 0.06f, f.z).rotateY(i * 1.05f).scale(0.6f, 0.1f, 0.1f); put(box, 0x5A3A20, 0.6f, 0.9f, 0); }
        } else if (o instanceof Furniture fu) {
            if(!fu.exists()) return;
            float w = fu.facing % 2 == 0 ? fu.width() : fu.depth(), d = fu.facing % 2 == 0 ? fu.depth() : fu.width();
            // (0.4.7) a chair drawn out from its table as far as it stands
            float pulled = fu.pull * Furniture.CHAIR_PULL;
            m.identity().translate(fu.x + (float) Math.sin(fu.yaw()) * pulled, fu.floor, fu.z + (float) Math.cos(fu.yaw()) * pulled).rotateY(fu.yaw());
            var ws = g.wreckage == null ? null : g.wreckage.states.get(fu.id);
            if (ws != null && (ws.street!=null || !ws.gone.isEmpty())) wreckedFurniture(g, fu, ws);
            // (0.3.8, optimisation) its key made once, not every frame
            else {
                if (fu.drawKey == null) furnitureKey(fu);
                float power = fu.kind.failure==Furniture.Kind.Failure.MAST && fu.kind.light()!=null
                        && rpg.ai.Stealth.daylight(g.state.hourOfDay())>.45f ? 0 : 1;
                if (fu.lots != null && Math.hypot(fu.x - camX, fu.z - camZ) < 45) {   // Chris: a line at a time, so a gap costs one small model and not a whole new shelf
                    String size = w + "x" + d + "x" + fu.h + "/" + fu.lots.length; drawLayers("shelf:" + size, () -> Props.shopShelf(w, d, fu.h, fu.lots.length));
                    for (int i = 0; i < fu.lots.length; i++) { int at = i, k = fu.lots[i]; if (k > 0) drawLayers("lot:" + size + ":" + i + ":" + k, () -> Props.shopLot(w, d, fu.h, fu.lots.length, at, k)); }
                } else drawLayers(fu.drawKey, () -> rpg.objects.Wreckage.model(fu),power);
                smartParts(fu, w);
                if (fu.covered > .01f && fu.kind == Furniture.Kind.BED) { m.identity().translate(fu.x, fu.floor, fu.z).rotateY(fu.yaw()).translate(0, 0, -.96f).scale(1, 1, easeBed(fu.covered)); drawLayers("quilt:" + rpg.objects.Wreckage.seed(fu), () -> Props.quilt(rpg.objects.Wreckage.seed(fu))); }
                int visible = fu.visibleBundles(g.time);
                if (visible >= 0) {
                    float slide = fu.drawerExtension(g.time);
                    if (slide > 0.001f) {
                        m.translate(Props.registerX(w), Furniture.COUNTER_TOP + 0.015f, Props.registerZ(d) + 0.32f * (1 - slide));
                        drawLayers("store:drawer:" + visible, () -> Props.drawer(visible));
                    }
                }
            }
            furnitureLight(g, fu);
        } else if (o instanceof Door door) {
            doorLeaves(g, door, dt);
            var sign = door.fascia;
            if (sign != null) {
                m.identity().translate(door.x, door.floor + door.height + 1.48f, door.z)
                        .rotateY(sign.yaw()).translate(0, 0, -0.61f);
                drawLayers("fascia:" + sign.name() + ":" + sign.width() + ":" + sign.color() + ":" + sign.hours(),
                        () -> Props.fascia(sign));
            }
        } else if (o instanceof Container c && c.kind.equals("trough")) {
            // a long plank trough on legs; the grain in it rises and falls with the feed people put in
            float fx = c.x, fz = c.z, fl = rpg.world.Ground.at(c.x, c.z);
            m.identity().translate(fx, fl + 0.32f, fz).scale(2.2f, 0.08f, 0.62f); put(box, 0x7A5634, 1, 0.85f, 0);
            for (int sd = -1; sd <= 1; sd += 2) {
                m.identity().translate(fx, fl + 0.45f, fz + sd * 0.29f).scale(2.2f, 0.3f, 0.06f); put(box, 0x8A6440, 1, 0.85f, 0);
                m.identity().translate(fx + sd * 1.08f, fl + 0.45f, fz).scale(0.06f, 0.3f, 0.62f); put(box, 0x8A6440, 1, 0.85f, 0);
                for (int e = -1; e <= 1; e += 2) { m.identity().translate(fx + sd * 0.95f, fl + 0.14f, fz + e * 0.24f).scale(0.1f, 0.28f, 0.1f); put(box, 0x5A3E24, 1, 0.9f, 0); }
            }
            int feed = c.contents.count(rpg.item.Items.ANIMAL_FEED);
            if (feed > 0) { float lvl = Math.min(1, feed / 6f); m.identity().translate(fx, fl + 0.37f + lvl * 0.16f, fz).scale(2.08f, 0.04f + lvl * 0.04f, 0.5f); put(box, 0xD8B860, 1, 0.95f, 0); }
        } else if (o instanceof Container c && c.kind.equals("nest")) {
            // a straw-lined box against the barn wall, its eggs on show
            m.identity().translate(c.x, rpg.world.Ground.at(c.x, c.z) + 0.18f, c.z).scale(0.7f, 0.36f, 0.55f); put(box, 0x8A6A44, 1, 0.85f, 0);
            m.identity().translate(c.x, rpg.world.Ground.at(c.x, c.z) + 0.37f, c.z).scale(0.58f, 0.04f, 0.44f); put(box, 0xD8C078, 1, 1f, 0);
            int eggs = c.contents.count(rpg.item.Items.EGG);
            for (int i = 0; i < Math.min(6, eggs); i++) { m.identity().translate(c.x - 0.18f + (i % 3) * 0.18f, rpg.world.Ground.at(c.x - 0.18f + (i % 3) * 0.18f, c.z - 0.08f + (i / 3) * 0.16f) + 0.43f, c.z - 0.08f + (i / 3) * 0.16f).scale(0.09f, 0.12f, 0.09f); put(box, 0xEFE6D0, 1, 0.6f, 0); }
        } else if(o instanceof rpg.objects.FishingNet) {
            m.identity().translate(o.x,o.y+0.08f,o.z);
            drawLayers("deployed-lake-net",Props::fishingNet);
        } else if(o instanceof rpg.objects.Trap trap) {
            boolean armed=trap.caught==0 && trap.contents.has(rpg.item.Items.SNARE,1);
            m.identity().translate(o.x,o.y+0.012f,o.z);
            drawLayers("deployed-snare:"+armed,()->Props.snare(armed));
        } else if (o instanceof rpg.objects.Corpse) {
            // a body is searched where it lies: the body itself is the container, so nothing is drawn over it
        } else if (o instanceof Container c) {
            if (c.kind.equals("claim") || c.kind.equals("escrow") || c.kind.equals("evidence") || c.kind.equals("vault")) return;
            {
                // (0.4.9) one of the five chests, its lid on its hinge: lifted as someone opens it (with their hands on
                // it), up while its contents are open on the screen, let down again after
                float yaw = c.kind.equals("cargo") ? 0 : c.yaw;
                float base = Float.isFinite(c.floorY) ? c.floorY : rpg.world.Ground.at(c.x, c.z);
                int style = c.style();
                float want = 0;
                for (Actor a : g.actors()) if (a.working != null && a.working.target == c && a.working.action.equals("openchest")) want = Math.max(want, lidRise(a.working.progress()));
                if (g.ui != null && g.ui.container == c && g.ui.win == rpg.ui.Hud.Win.CONTAINER) want = 1;
                float step = dt * (want > c.lid ? 6f : 2.4f);
                c.lid = want > c.lid ? Math.min(want, c.lid + Math.max(step, (want - c.lid) * 0.5f)) : Math.max(want, c.lid - step);
                m.identity().translate(c.x, base, c.z).rotateY(yaw);
                drawLayers("chest:" + style + ":" + c.locked, () -> Props.chestBody(style, c.locked));
                if (c.lid > 0.05f && !c.contents.isEmpty()) { m.identity().translate(c.x, base, c.z).rotateY(yaw); drawLayers("chest-hoard", Props::chestHoard); }
                float open = c.lid * c.lid * (3 - 2 * c.lid) * 1.85f;
                m.identity().translate(c.x, base, c.z).rotateY(yaw).translate(0, Props.CHEST_BODY, Props.CHEST_HALF_D).rotateX(open);
                drawLayers("chest-lid:" + style, () -> Props.chestLid(style));
            }
        } else if (o instanceof Fixtures.Terminal) {
            m.identity().translate(o.x, rpg.world.Ground.at(o.x, o.z) + 0.6f, o.z).scale(0.7f, 1.2f, 0.5f); put(box, 0x30343A, 1, 0.4f, 0.5f);
            m.identity().translate(o.x, rpg.world.Ground.at(o.x, o.z + 0.26f) + 1.0f, o.z + 0.26f).scale(0.55f, 0.4f, 0.02f); put(box, 0, 0.3f, 1f, 0.6f, 2.5f, 1, 0.2f, 0);
        } else if (o instanceof Fixtures.Cabinet) {
            m.identity().translate(o.x, rpg.world.Ground.at(o.x, o.z) + 1f, o.z).scale(1.6f, 2f, 0.5f); put(box, 0x6A6E74, 1, 0.5f, 0.6f);
            for (int i = 0; i < 4; i++) { m.identity().translate(o.x - 0.55f + i * 0.37f, rpg.world.Ground.at(o.x - 0.55f + i * 0.37f, o.z + 0.3f) + 1.1f, o.z + 0.3f).scale(0.06f, 1.2f, 0.06f); put(box, 0xC0C4CC, 1, 0.3f, 0.9f); }
        } else if (o instanceof Fixtures.Kiosk) {
            m.identity().translate(o.x, rpg.world.Ground.at(o.x, o.z - 0.3f) + 1.3f, o.z - 0.3f).scale(1.6f, 1.0f, 0.1f); put(box, 0, 0.9f, 0.75f, 0.3f, 1.2f, 1, 0.5f, 0);
        } else if (o instanceof Fixtures.Stall st) {
            int n = st.goods.count(rpg.item.Items.BREAD);
            for (int i = 0; i < n; i++) { m.identity().translate(o.x - 0.8f + i * 0.4f, rpg.world.Ground.at(o.x - 0.8f + i * 0.4f, o.z) + Furniture.COUNTER_TOP + 0.08f, o.z).scale(0.3f, 0.15f, 0.2f); put(box, 0xD8A860, 1, 0.8f, 0); }
        } else if (o instanceof Node nd && nd.kind == Node.Kind.FISH) {
            if ((int) (g.time * 3 + nd.id) % 4 == 0) cmd.emitter(nd.id+0x300000000L,8,nd.x,nd.y,nd.z,0.05f,5,0.3f,0.5f,0.6f,0.85f,1,0,0.8f,0);
        }
    }

    /**
     * A door's leaves, each where its rigid body is on its hinge (the physics world's pose, blended between steps): the
     * leaf model runs from its hinge edge (x = 0) to its free edge, so it is drawn half a leaf back from the body's middle.
     */
    private void doorLeaves(Rpg g, Door d, float dt) {
        boolean paired = d.leaf.length >= 2;
        String key = d.cellDoor ? "cell-door:" + d.height : d.fenceGate ? "fencegate" : "door:" + d.height + ":" + d.locked + (paired ? ":pair" : "");
        for (int i = 0; i < d.leaf.length; i++) {
            Snapshots.Rigid r = g.lastRigids.body(d.leaf[i]);
            if (r == null) continue;
            r.matrix(m16);
            System.arraycopy(m16, 0, m.m, 0, 16);
            float leafW = d.leafWidth, h = d.height - 0.04f, rap = (float) (g.time - d.rapAt);
            if (rap >= 0 && rap < .2f) m.translate(0, 0, .022f * (1 - rap / .2f) * (float) Math.sin(rap * 75));
            m.translate(-leafW / 2, -h / 2 - 0.02f, 0).scale(leafW, 1, 1);
            drawLayers(key, () -> d.cellDoor ? Props.cellDoorLeaf(d.height) : d.fenceGate ? Props.fenceGateLeaf() : Props.doorLeaf(d.height, d.locked, paired));
        }
    }

    /**
     * Lightning loose in water (gamefixes: electricity on water did not show): jagged blue-white arcs crawl out across the
     * surface from where it struck, forking as they go, struck afresh every few frames and shrinking back as the charge
     * spends itself; under them the water glows (the flickering lights above).
     */
    private void chargedWater(Rpg g) {
        for (var c : g.chemistry.charges) {
            float life = (float) Math.max(0, Math.min(1, (c.until() - g.time) / Math.max(0.1, c.until() - c.since())));
            if (life <= 0) continue;
            java.util.Random jag = new java.util.Random((long) (g.time * 20) * 31 + (long) (c.since() * 1000));
            int arcs = 4 + (int) (life * 5);
            float reach = c.radius() * (0.45f + 0.55f * life), y = c.y() + 0.03f;
            for (int k = 0; k < arcs; k++) {
                double ang = jag.nextDouble() * Math.PI * 2;
                float[] a = {c.x(), y, c.z()};
                int segs = 6;
                for (int s = 0; s < segs; s++) {
                    float step = reach / segs * (0.7f + jag.nextFloat() * 0.6f);
                    ang += (jag.nextFloat() - 0.5f) * 1.3f;
                    float[] b = {a[0] + (float) Math.cos(ang) * step, y + jag.nextFloat() * 0.03f, a[2] + (float) Math.sin(ang) * step};
                    float w = (0.028f * (1 - s / (float) segs) + 0.008f) * (0.6f + 0.4f * life);
                    beam(a, b, w, 1.2f, 1.7f, 2.8f, 7 * life + 2);
                    if (jag.nextFloat() < 0.35f) {
                        double fa = ang + (jag.nextBoolean() ? 1 : -1) * (0.5 + jag.nextFloat());
                        float[] br = {b[0] + (float) Math.cos(fa) * step * 0.7f, y, b[2] + (float) Math.sin(fa) * step * 0.7f};
                        beam(b, br, w * 0.6f, 1.1f, 1.5f, 2.4f, 4 * life + 1);
                    }
                    a = b;
                }
            }
        }
    }

    /** A glowing beam laid from a to b, width wide: a lightning channel, an arc over charged water. */
    private void beam(float[] a, float[] b, float width, float r, float g, float bl, float glow) {
        float[] y = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        float len = (float) Math.sqrt(y[0] * y[0] + y[1] * y[1] + y[2] * y[2]);
        if (len < 1e-4f) return;
        y = new float[]{y[0] / len, y[1] / len, y[2] / len};
        float[] x = norm(cross(y, Math.abs(y[1]) > 0.9f ? new float[]{1, 0, 0} : new float[]{0, 1, 0})), z = cross(x, y);
        float[] mm = m.m;
        mm[0] = x[0] * width; mm[1] = x[1] * width; mm[2] = x[2] * width; mm[3] = 0;
        mm[4] = y[0] * len; mm[5] = y[1] * len; mm[6] = y[2] * len; mm[7] = 0;
        mm[8] = z[0] * width; mm[9] = z[1] * width; mm[10] = z[2] * width; mm[11] = 0;
        mm[12] = (a[0] + b[0]) / 2; mm[13] = (a[1] + b[1]) / 2; mm[14] = (a[2] + b[2]) / 2; mm[15] = 1;
        put(box, AstrattoNative.MODEL_NO_SHADOW, r, g, bl, glow, 1, 0.3f, 0);
    }


    private void projectile(CombatSystem.Projectile p) {
        float l = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz);
        if (l < 1e-3f) return;
        float[] d = {p.vx / l, p.vy / l, p.vz / l};
        if (p.ammo != null && (p.ammo.def.family == Family.ARROW || p.ammo.def.family == Family.BOLT)) {
            float length = p.ammo.def.family == Family.BOLT ? 0.45f : 0.85f;
            held(p.ammo.def, new float[]{p.x - d[0] * length, p.y - d[1] * length, p.z - d[2] * length}, d, 0, false);
            return;
        }
        if (p.ammo != null && p.ammo.def.family == Family.THROWN) {
            // a thrown weapon tumbles end over end about the axis across its flight (javelins fly nearly true)
            float spin = p.ammo.def.thrown.equals("javelin") ? p.angle * 0.08f : p.angle;
            float kx = -d[2], kz = d[0], kl = (float) Math.max(1e-4, Math.hypot(kx, kz));
            float[] up = norm3(new float[]{-(kz / kl) * d[1], (kz / kl) * d[0] - (kx / kl) * d[2], (kx / kl) * d[1]});
            float c = (float) Math.cos(spin), s = (float) Math.sin(spin);
            float[] t = {d[0] * c + up[0] * s, d[1] * c + up[1] * s, d[2] * c + up[2] * s};
            float half = p.ammo.def.thrown.equals("javelin") ? 0.9f : 0.2f;
            held(p.ammo.def, new float[]{p.x - t[0] * half, p.y - t[1] * half, p.z - t[2] * half}, t, 0, false);
            return;
        }
        limb(new float[]{p.x - d[0] * 0.7f, p.y - d[1] * 0.7f, p.z - d[2] * 0.7f}, new float[]{p.x, p.y, p.z}, 0.025f, 0.025f, 0, 0xB08050, 1, 0.8f, 0);
    }
    private static float[] norm3(float[] v) { float l = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); return l < 1e-6f ? new float[]{0, 1, 0} : new float[]{v[0] / l, v[1] / l, v[2] / l};
    }

    // ------------------------------------------------------------------ the creator's stage
    /** Stood between the camera and somebody, or near as. */
    private boolean inMirror(Actor who, Actor n) {
        float dx = camX - who.x, dz = camZ - who.z, l2 = dx * dx + dz * dz; if (l2 < .01f) return false;
        float t = ((n.x - who.x) * dx + (n.z - who.z) * dz) / l2;
        return t > .1f && t < 1.25f && Math.hypot(n.x - who.x - dx * t, n.z - who.z - dz * t) < 1.3;
    }
    /** The creator's preview: the figure on the debug plaza, the camera circling it. */
    public void creator(Preview preview, Appearance look, float turn, int w, int h, float dt, double time) {
        clock = time;
        // the camera stands still in front of the figure (the figure itself turns, dragged or slowly on its own): the whole
        // figure, or in on the face (focus 1); aimed a little to the figure's side so it stands in the free space right
        // of the creator's panel
        float f = Math.max(0, Math.min(1, preview.focus)), low = preview.aim < 0 ? Math.min(1, -preview.aim) : 0;
        float dist = (2.9f + (1.75f - 2.9f) * f) * (1 - 0.35f * preview.zoom), eye = 1.25f + (1.6f - 1.25f) * f, at = 0.95f + (1.45f - 0.95f) * f;
        // the shoes: down at the feet
        eye += (0.55f - eye) * low; at += (0.25f - at) * low;
        float cx = preview.x + 0.3f * dist / 2.9f, cz = preview.z + dist, cy = preview.y + eye;
        float side = 0.62f * dist / 2.9f;
        if (preview.license) {
            float tan = (float) Math.tan(Math.toRadians(fovDeg / Math.max(1, zoom)) * .5);
            dist = (2.12f - .96f * f) / tan * (1 - .18f * preview.zoom);
            cx = preview.x;
            at = .93f + .62f * f;
            cy = preview.y + at;
            cz = preview.z + dist;
            side = .40f * w / Math.max(1f, h) * tan * dist;
        }
        float fx = preview.x - side - cx, fy = (preview.y + at) - cy, fz = preview.z - cz, l = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        camera(cx, cy, cz, fx / l, fy / l, fz / l, w, h, dt);
        cmd.world(preview.world);
        sceneGame = null;
        environment(preview.studio ? 12 : 9.5, time);
        if (preview.studio) studioLights(preview);
        preview.actor.look = look;
        preview.actor.x = preview.x; preview.actor.y = preview.y; preview.actor.z = preview.z;
        preview.actor.yaw = Actor.wrap((float) Math.atan2(cx - preview.x, cz - preview.z) + (float) Math.PI + turn);
        // the eyes look where the body faces (unset, the head turned as far as it could toward an old heading)
        preview.actor.aimYaw = preview.actor.yaw; preview.actor.pitch = 0;
        preview.actor.fitBody();
        human(preview.actor, look, dt, null);
    }

    /**
     * The creator's studio lights: a soft key from the front right, a cool fill from the left, a rim light behind the
     * figure that separates it from the backdrop, and an even wash over the backdrop itself.
     */
    private void studioLights(Preview p) {
        cmd.quality(menuPreferences.quality, AstrattoNative.PASS_GTAO | AstrattoNative.PASS_TAA | AstrattoNative.PASS_BLOOM, menuPreferences.renderScale);
        pointLight(p.x + 2.4f, p.y + 2.8f, p.z + 3.0f, 9, 2.6f, 2.45f, 2.25f, AstrattoNative.LIGHT_SHADOW);
        pointLight(p.x - 2.8f, p.y + 1.9f, p.z + 2.2f, 7, 0.75f, 0.85f, 1.05f, 0);
        pointLight(p.x + 0.4f, p.y + 2.6f, p.z - 2.2f, 6, 1.4f, 1.45f, 1.6f, 0);
        pointLight(p.x, p.y + 4.5f, rpg.world.TitleStage.Z0 + 3.5f, 14, 0.9f, 0.9f, 0.92f, 0);
    }

    /** The front menu draws over a plain black screen: the camera is parked in the studio and nothing is lit. */
    public void title(Preview preview, Appearance look, int w, int h, float dt, double time) {
        clock = time;
        camera(preview.x, preview.y + 1.6f, preview.z + 4, 0, 0, -1, w, h, dt);
        cmd.world(preview.world);
        sceneGame = null;
        environment(0, time);
    }

    /** What the creator shows: the figure, where it stands, in which world. */
    public static final class Preview {
        public long world;
        public boolean studio, license;
        public float x, y, z;
        /** 0: the whole figure; 1: in on the face. */
        public float focus;
        /** Which way the closer look goes: below 0 down to the feet (the shoes), above 0 up to the face; and the wheel's zoom (0..1). */
        public float aim, zoom;
        public final Actor actor = new Actor(0, "Preview", 0);
    }

    /** The clip-space scratch of {@link #project} (the engine writes x, y and depth; callers want two). */
    private final float[] ndc = new float[3];
    /**
     * World point to screen pixels {x, y} (out needs two floats; 0.4.2: the engine writes three, and a two-float array
     * crashed the developer display); false when behind the camera.
     */
    public boolean project(float x, float y, float z, float[] out) {
        float w = viewProj.project(x, y, z, ndc);
        if (w <= 0.05f) return false;
        out[0] = (ndc[0] * 0.5f + 0.5f) * width;
        out[1] = (1 - (ndc[1] * 0.5f + 0.5f)) * height;
        return true;
    }

    /** The engine's dashcam (EXSTRESS), pointed at whatever this draws. */
    public astratto.exstress.Recorder exstress(int w, int h, java.io.File out, int megabytes) { return new astratto.exstress.Recorder(r, w, h, out, megabytes); }
    public ByteBuffer pixels(int w, int h) {
        ByteBuffer px = MemoryUtil.memAlloc(w * h * 4);
        if (!r.readPixels(0, 0, w, h, px)) { MemoryUtil.memFree(px); throw new IllegalStateException("read back refused: " + r.lastError()); }
        return px;
    }

    @Override public void close() { r.close(); cmd.free(); }
}
