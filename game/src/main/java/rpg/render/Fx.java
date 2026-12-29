package rpg.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Presentation-only effects (they never change game state): particles handed to the engine's renderer each frame -
 * level-up fireworks, sparks, blood, flames and smoke, splashes trails - and floating text over the world
 * (damage, XP, "Blocked!"), plus camera shake.
 */
public final class Fx {
    static final class P {
        float x, y, z, vx, vy, vz, size, r, g, b, a, life, age, gravity, drag, seed;
        /** The shader draws a drop out by its speed. This makes it think it is faster: a stream is drawn longer than a drip. */
        float drawn = 1;
        /** A stream comes apart on the way down: a few drops drink the rest. How big this one ends up; 0: it was never in a stream. */
        float tears;
        /** How lit the spot it's in is; under zero until it's been looked up. */
        float lit = -1;
        int kind;
        /** a drop of water: it lands without a stain. */
        boolean water;
    }
    public record Floating(String text, float x, float y, float z, int color, double born, float rise) {
        public boolean near(float px, float py, float pz) {
            float dx = x - px, dy = y - py, dz = z - pz;
            return dx * dx + dy * dy + dz * dz <= 18 * 18;
        }
    }

    private final List<P> ps = new ArrayList<>();
    public final List<Floating> floating = new ArrayList<>();
    final Random rnd = new Random(5);
    public float shake;
    /** Brief lights (muzzle flashes, sparks off steel): the renderer lights the live ones. */
    public final astratto.fx.LightPulses lights = new astratto.fx.LightPulses();
    public double now;
    private float[] data = new float[12 * 1024];

    /** Where the ground is under a point (the game sets it): liquid drops land there and leave a splat. */
    public interface Ground { float below(float x, float y, float z); }
    public Ground ground;
    /** How much light falls at a point, 0..1. Blood isn't a goddamn glowstick: in the dark it's dark. */
    public interface Light { float at(float x, float y, float z); }
    public Light light;
    private int frame;
    /** Drops, puddles and mist take the light of where they are; the rest of the kinds make their own or are over in a blink. */
    private float lit(P p, int i) {
        // smoke and dust take the light they're in: a puff off a gun at midnight isn't a bloody snowball. Anything
        // brighter than white is a flame, and lights itself
        boolean murk = p.kind == 1 && p.r <= 1.05f && p.g <= 1.05f;
        if (light == null || !murk && (p.kind < 8 || p.kind > 10)) return 1;
        if (p.lit < 0 || ((i + frame) & 15) == 0) p.lit = Math.max(0.08f, light.at(p.x, p.y + 0.1f, p.z));
        return p.lit;
    }
    private int splats;
    /** Blood's colour in flight and once it lies: a deep red, darker when it has dried. */
    static final float BR = 0.32f, BG = 0.012f, BB = 0.016f;
    /** Jon: blood falls as fast as the man it came out of. At half that it hung in the air next to him like red confetti. */
    static final float FALL = 22;

    public void update(float dt) {
        java.util.List<P> landed = null;
        for (Iterator<P> it = ps.iterator(); it.hasNext(); ) {
            P p = it.next();
            p.age += dt;
            if (p.age >= p.life) { if (p.kind == 10) splats--; it.remove(); continue; }
            p.vy -= p.gravity * dt;
            float k = (float) Math.exp(-p.drag * dt);
            p.vx *= k; p.vy *= k; p.vz *= k;
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt;
            // a drop that meets the ground bursts into a splat
            if (p.kind == 9 && p.vy < 0 && ground != null) {
                float gy = ground.below(p.x, p.y + 0.3f, p.z);
                if (Float.isFinite(gy) && p.y <= gy + 0.01f) {
                    it.remove();
                    if (p.water) continue;
                    if (landed == null) landed = new java.util.ArrayList<>();
                    p.y = gy; landed.add(p);
                }
            }
        }
        if (landed != null) for (P p : landed) splat(p);
        floating.removeIf(f -> now - f.born() > 1.6);
        shake = Math.max(0, shake - dt * 3f);
    }

    /** The live particles as the renderer's 12-float records; returns the count. */
    public int pack() {
        int n = Math.min(ps.size(), 1024);
        frame++;
        if (data.length < n * 12) data = new float[n * 12];
        for (int i = 0; i < n; i++) {
            P p = ps.get(i);
            float t = p.age / p.life;
            int o = i * 12;
            data[o] = p.x; data[o + 1] = p.y; data[o + 2] = p.z; data[o + 3] = p.size * (p.kind == 1 ? 1 + t * 1.5f : 1);
            float l = lit(p, i); if (p.tears > 0) l = Math.max(l, .42f);   // Chris: wet things catch whatever light there is. unlit it was a black wire
            data[o + 4] = p.r * l; data[o + 5] = p.g * l; data[o + 6] = p.b * l; data[o + 7] = p.a;
            data[o + 8] = p.seed * 6.28f; data[o + 9] = p.kind; data[o + 10] = t; data[o + 11] = p.seed;
            // a liquid drop carries its velocity instead (the shader draws it along it): x in the rotation, y in
            // the alpha, z in the seed
            if (p.kind == 9) {
                float d = p.drawn;
                if (p.tears > 0) { float u = Math.clamp((p.age - .06f) / .14f, 0, 1); data[o + 3] *= 1 + (p.tears - 1) * u; d += (2 - d) * u; }
                data[o + 8] = p.vx * d; data[o + 7] = p.vy * d; data[o + 11] = p.vz * d; }
        }
        return n;
    }
    public float[] data() { return data; }

    P add(int kind, float x, float y, float z, float vx, float vy, float vz, float size, float r, float g, float b, float a, float life, float gravity, float drag) {
        P p = new P();
        p.kind = kind; p.x = x; p.y = y; p.z = z; p.vx = vx; p.vy = vy; p.vz = vz; p.size = size; p.r = r; p.g = g; p.b = b; p.a = a;
        p.life = life; p.gravity = gravity; p.drag = drag; p.seed = rnd.nextFloat();
        if (ps.size() < 4000) ps.add(p);
        return p;
    }

    float s() { return rnd.nextFloat() * 2 - 1; }


    /**
     * Something landing in water (gamefixes: bigger, livelier splashes): the harder and heavier, the bigger - a crown of
     * drops thrown up and out round the hole it makes, a jet climbing out of the middle when it went in hard, and
     * white foam left spreading on the surface.
     */
    public void splash(float x, float surface, float z, float energy, float radius) {
        energy = Math.max(0.5f, Math.min(12, energy));
        int crown = (int) (24 + energy * 14 + radius * 30);
        float out = 1.2f + energy * 0.28f, up = 1.6f + energy * 0.55f;
        for (int i = 0; i < crown; i++) {
            float a = rnd.nextFloat() * 6.283f, r = radius * (0.6f + rnd.nextFloat() * 0.5f), sp = out * (0.6f + rnd.nextFloat() * 0.6f);
            add(8, x + (float) Math.cos(a) * r, surface + 0.02f, z + (float) Math.sin(a) * r, (float) Math.cos(a) * sp, up * (0.55f + rnd.nextFloat() * 0.6f), (float) Math.sin(a) * sp,
                    0.03f + rnd.nextFloat() * 0.035f, 0.66f, 0.8f, 0.92f, 0.9f, 0.6f + rnd.nextFloat() * 0.5f, 9.8f, 0.35f);
        }
        if (energy > 4.5f) {
            // the jet: water closing over the hole and thrown straight back up
            int jet = (int) (energy * 6);
            for (int i = 0; i < jet; i++)
                add(8, x + s() * 0.12f, surface + 0.05f, z + s() * 0.12f, s() * 0.35f, energy * (0.55f + rnd.nextFloat() * 0.35f), s() * 0.35f,
                        0.045f + rnd.nextFloat() * 0.03f, 0.7f, 0.82f, 0.94f, 0.9f, 0.8f + rnd.nextFloat() * 0.4f, 9.8f, 0.2f);
        }
        // the foam: white, low, spreading and thinning on the surface
        int foam = (int) (18 + energy * 6);
        for (int i = 0; i < foam; i++) {
            float a = rnd.nextFloat() * 6.283f, sp = 0.4f + rnd.nextFloat() * (0.5f + energy * 0.08f);
            add(1, x + (float) Math.cos(a) * radius * 0.5f, surface + 0.04f, z + (float) Math.sin(a) * radius * 0.5f, (float) Math.cos(a) * sp, 0.02f, (float) Math.sin(a) * sp,
                    0.09f + rnd.nextFloat() * 0.06f, 1.2f, 1.25f, 1.3f, 0.55f, 1.1f + rnd.nextFloat() * 0.8f, 0, 1.6f);
        }
    }

    public void sparks(float x, float y, float z, int n) {
        for (int i = 0; i < n; i++) add(2, x, y, z, s() * 4, rnd.nextFloat() * 4, s() * 4, 0.05f, 6, 4, 1.5f, 1, 0.35f + rnd.nextFloat() * 0.25f, 12, 1);
    }

    /** A spent case thrown out of the ejection port, off to the shooter's right: brass, or a red shotgun hull. */
    public void casing(float x, float y, float z, float rx, float rz, boolean shell) {
        float k = 1.5f + rnd.nextFloat() * 0.9f;
        add(2, x, y, z, rx * k + s() * 0.3f, 1.3f + rnd.nextFloat() * 0.9f, rz * k + s() * 0.3f, shell ? 0.035f : 0.022f,
                shell ? 0.72f : 0.86f, shell ? 0.14f : 0.66f, shell ? 0.12f : 0.3f, 1, 0.9f + rnd.nextFloat() * 0.5f, 16, 0.5f);
    }
    /** Wood chips flying from an axe's bite: small square splinters, the colour of fresh wood. */
    public void chips(float x, float y, float z, int n) { chips(x, y, z, n, 0.85f, 0.62f, 0.38f, 0.05f); }
    /**
     * Debris thrown in a cone round (dx, dy, dz): grit that flies and falls, or dust that drifts and hangs. Each bit
     * leaves at its own speed and angle in the cone, so the spray has a shape rather than a burst.
     */
    public void spray(float x, float y, float z, float dx, float dy, float dz, float spread, int n, float speed, int rgb, float size, boolean dust) {
        float r = ((rgb >> 16) & 255) / 255f, gr = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
        for (int i = 0; i < n; i++) {
            float vx = dx + s() * spread, vy = dy + s() * spread, vz = dz + s() * spread;
            float l = (float) Math.sqrt(vx * vx + vy * vy + vz * vz) + 1e-6f, v = speed * (0.45f + rnd.nextFloat() * 0.9f) / l, k = 0.85f + rnd.nextFloat() * 0.3f;
            if (dust) add(1, x + s() * 0.05f, y + s() * 0.05f, z + s() * 0.05f, vx * v, vy * v, vz * v, size * (0.5f + rnd.nextFloat() * 0.7f), r * k, gr * k, b * k, 0.24f, 1.2f + rnd.nextFloat() * 1.4f, -0.05f, 2.2f);
            else add(2, x, y, z, vx * v, vy * v, vz * v, size * (0.6f + rnd.nextFloat() * 0.8f), r * k, gr * k, b * k, 1, 0.45f + rnd.nextFloat() * 0.5f, 16, 0.6f);
        }
    }
    /** Chips of any colour and size: grit off stone, shards off a window. */
    public void chips(float x, float y, float z, int n, float r, float gr, float b, float size) {
        for (int i = 0; i < n; i++) { float k = 0.85f + rnd.nextFloat() * 0.3f; add(2, x, y, z, s() * 3, 1 + rnd.nextFloat() * 2.5f, s() * 3, size * (0.6f + rnd.nextFloat() * 0.8f), r * k, gr * k, b * k, 1, 0.5f + rnd.nextFloat() * 0.4f, 16, 0.6f); }
    }

    /** Flesh and bone torn apart by a blast or a point-blank charge: dark red chunks thrown hard, falling and bouncing. */
    public void gibs(float x, float y, float z, float dx, float dz, int n) {
        for (int i = 0; i < n; i++) {
            float sp = 2.5f + rnd.nextFloat() * 3.5f, bone = rnd.nextFloat() < 0.18f ? 1 : 0;
            // wet, and it doesn't fucking glow
            add(9, x + s() * 0.08f, y + s() * 0.08f, z + s() * 0.08f, dx * sp + s() * 2.6f, 1.2f + rnd.nextFloat() * 3f, dz * sp + s() * 2.6f,
                    0.012f + rnd.nextFloat() * 0.016f, bone > 0 ? 0.86f : 0.42f + rnd.nextFloat() * 0.12f, bone > 0 ? 0.8f : 0.05f, bone > 0 ? 0.7f : 0.04f, 1, 1.4f + rnd.nextFloat() * 1.2f, 16, 0.5f);
        }
    }

    /**
     * a splash of blood from a blow: a few heavy
     * gouts and a spray of smaller drops, each a liquid drop stretched along its flight (it occludes, it does not glow),
     * thinning as they spread; they fall, and where they land they splat.
     */
    public void blood(float x, float y, float z, float dx, float dz) {
        // fine: a few heavier drops and many small ones, thrown hard so they draw out into
        // streaks - the old drops were the size of cherries and read as red balls
        for (int i = 0; i < 10; i++) {
            boolean gout = i < 2;
            float spread = gout ? 0.7f : 1.5f, speed = gout ? 2.2f : 3.0f + rnd.nextFloat() * 1.8f;
            liquid(x + s() * 0.04f, y + s() * 0.04f, z + s() * 0.04f, dx * speed + s() * spread, 0.5f + rnd.nextFloat() * (gout ? 1.2f : 2.2f), dz * speed + s() * spread,
                    gout ? .012f + rnd.nextFloat()*.006f : .004f + rnd.nextFloat()*.006f, 1.4f + rnd.nextFloat() * 0.6f);
        }
    }

    /** A fine mist of blood hanging a moment in the air where a heavy blow landed (soft, occluding, quickly gone). */
    public void bloodMist(float x, float y, float z, float dx, float dz, float amount) {
        int n = Math.min(9,Math.round(amount*9));   // a breath of it, not balloons
        for (int i = 0; i < n; i++) add(8, x + s() * 0.1f, y + s() * 0.1f, z + s() * 0.1f, dx * 2.2f + s() * 0.5f, 0.1f + rnd.nextFloat() * 0.4f, dz * 2.2f + s() * 0.5f, 0.012f + rnd.nextFloat() * 0.01f, BR * .8f, BG, BB, 0.32f, 0.12f + rnd.nextFloat() * 0.12f, 9, 2.5f);
    }

    /** One frame of an artery letting go: fine drops close enough together that they draw as a thread, not a string of beads. */
    public void jet(float x, float y, float z, float dx, float dz, float from, float to, float dt) {
        // Adam: every drop used to pick its own direction, so it came out as red confetti. One stream, one direction, waving a bit the way a hose does.
        // And a drop that came out earlier in the frame has already been falling that long. Forget that and every frame's lot hangs crooked,
        // with ten centimetres of nothing up to the next one: beads on a string. The small wobble in speed is what tears it into drops further down
        float n = dt * 850 * (.4f + (from + to) / 2); int k = (int) (n + rnd.nextFloat()); topJet *= (float) Math.exp(-dt / 1.2f); double t0 = jetClock; jetClock += dt;
        for (int i = 0; i < k; i++) {
            float back = (i + rnd.nextFloat()) / k * dt, hard = to + (from - to) * back / dt; double t = t0 + dt - back;
            // the pressure's gone: it comes in spits, not as one long shoelace
            float weak = Math.clamp((.95f - hard / Math.max(.05f, from > to ? topJet = Math.max(topJet, from) : topJet)) / .4f, 0, 1); if (Math.sin(t * 61) * .6 + Math.sin(t * 97 + 1) * .4 < weak * 1.5f - 1) continue;
            float wave = (float) (Math.sin(t * 23) * .09 + Math.sin(t * 41 + 1) * .04), lift = (float) Math.sin(t * 31 + 2) * .1f, sp = 2.7f * hard * (1 + .03f * (float) Math.sin(t * 119) + .02f * (float) Math.sin(t * 195 + 2)),
                    vx = (dx - dz * wave) * sp, vy = (1.9f + lift) * sp / 2.7f, vz = (dz + dx * wave) * sp;
            P p = liquid(x + vx * back, y + vy * back - FALL * back * back / 2, z + vz * back, vx, vy - FALL * back, vz, .0075f + rnd.nextFloat() * .0012f, 1.6f);
            p.r *= .7f; p.drawn = 6; p.tears = rnd.nextFloat() < .22f ? 1.5f + rnd.nextFloat() * .9f : .5f + rnd.nextFloat() * .3f;
        }
    }
    private double jetClock; private float topJet;

    /** One drop falling from a wound: a drop of blood, lengthening as it falls, splatting where it lands. */
    public void drip(float x, float y, float z) {
        liquid(x + s() * 0.012f, y, z + s() * 0.012f, s() * 0.04f, -0.4f, s() * 0.04f, 0.006f + rnd.nextFloat() * 0.004f, 2.5f);
    }

    /** A drop of water running off wet clothes: pale, falling, gone where it lands. */
    public void hydrant(float x,float y,float z,float pressure,float dt) {
        for(int i=0;i<(int)(dt*260+rnd.nextFloat());i++) {
            P p=add(9,x+s()*.07f,y,z+s()*.07f,s()*.84f,(9+rnd.nextFloat()*2)*pressure,s()*.84f,
                    .016f+rnd.nextFloat()*.018f,.63f,.82f,.93f,.82f,2.1f,11,.26f);
            p.water=true;
        }
    }

    public void waterDrop(float x, float y, float z) {
        P p = add(9, x + s() * 0.03f, y, z + s() * 0.03f, s() * 0.04f, -0.3f, s() * 0.04f, 0.008f + rnd.nextFloat() * 0.004f, 0.62f, 0.68f, 0.74f, 1, 2.5f, 11, 0.3f);
        if (p != null) p.water = true;
    }

    /** A drop of liquid in flight (blood's colour), its velocity carried to the renderer so it is drawn along it. */
    private P liquid(float x, float y, float z, float vx, float vy, float vz, float size, float life) {
        float shade = 0.85f + rnd.nextFloat() * 0.3f;
        return add(9, x, y, z, vx, vy, vz, size, BR * shade, BG * shade, BB * shade, 1, life, FALL, 0.3f);
    }

    /** A drop landed: a splat on the ground, bigger for a bigger or faster drop, a few specks thrown round it. */
    private void splat(P p) {
        if (splats >= 260) return;
        float speed = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz);
        float size = Math.min(0.22f, p.size * (1.6f + speed * 0.25f));
        P s = add(10, p.x, p.y + 0.012f + rnd.nextFloat() * 0.004f, p.z, 0, 0, 0, size, BR * 0.9f, BG, BB, 1, 9 + rnd.nextFloat() * 5, 0, 0);
        if (s != null) splats++;
    }



    public void trail(float x, float y, float z, float r, float g, float b) { add(2, x, y, z, s() * 0.3f, s() * 0.3f, s() * 0.3f, 0.12f, r, g, b, 1, 0.35f, 0, 2); }

    /**
     * what a footfall throws up from the
     * ground it lands on: a low curl of dust off dry earth or sand (more for a run), a spatter of water off soaked open
     * ground in the rain, a powder of snow where it lies - each in the ground's own colour, hugging the ground and quickly
     * gone. kind 0 dust, 1 wet, 2 snow; force 0..1.
     */
    public void footfall(float x, float y, float z, int kind, float r, float g, float b, float force) {
        int n = (int) (2 + force * (kind == 1 ? 7 : 6));
        for (int i = 0; i < n; i++) {
            if (kind == 1) add(8, x + s() * 0.15f, y + 0.02f, z + s() * 0.15f, s() * 0.9f * force, 0.8f + rnd.nextFloat() * 1.1f * force, s() * 0.9f * force,
                    0.012f + rnd.nextFloat() * 0.01f, 0.62f, 0.72f, 0.82f, 0.85f, 0.35f + rnd.nextFloat() * 0.2f, 9.8f, 0.2f);
            else add(1, x + s() * 0.18f, y + 0.04f, z + s() * 0.18f, s() * 0.6f * force, 0.18f + rnd.nextFloat() * 0.35f * force, s() * 0.6f * force,
                    (kind == 2 ? 0.07f : 0.09f) + rnd.nextFloat() * 0.07f * force, r, g, b, kind == 2 ? 0.75f : 0.38f, 0.7f + rnd.nextFloat() * 0.6f, kind == 2 ? 0.8f : 0.05f, 1.2f);
        }
    }

    /**
     * a rock breaks: a cloud of grey dust billowing out and up from it, and lumps
     * of the rock itself - the ore's colour among the grey - thrown clear and falling.
     */
    public void rockBreak(float x, float y, float z, int oreRgb) {
        float or = (oreRgb >> 16 & 255) / 255f, og = (oreRgb >> 8 & 255) / 255f, ob = (oreRgb & 255) / 255f;
        for (int i = 0; i < 22; i++) add(1, x + s() * 0.45f, y + rnd.nextFloat() * 0.6f, z + s() * 0.45f, s() * 1.4f, 0.3f + rnd.nextFloat() * 0.9f, s() * 1.4f, 0.45f + rnd.nextFloat() * 0.3f, 0.6f, 0.58f, 0.55f, 0.55f, 1.2f + rnd.nextFloat() * 0.9f, 0, 1.6f);
        for (int i = 0; i < 26; i++) {
            boolean ore = i % 3 == 0;
            float g = 0.42f + rnd.nextFloat() * 0.2f;
            add(2, x + s() * 0.3f, y + 0.2f + rnd.nextFloat() * 0.5f, z + s() * 0.3f, s() * 3.4f, 1.5f + rnd.nextFloat() * 3.2f, s() * 3.4f, 0.06f + rnd.nextFloat() * 0.07f,
                    ore ? or : g, ore ? og : g, ore ? ob : g * 1.04f, 1, 0.7f + rnd.nextFloat() * 0.6f, 16, 0.5f);
        }
    }

    /**
     * A breath on the cold air from a mouth at (x, y, z) facing (fx, fz): a few pale wisps pushed out ahead,
     * spreading and gone in a second or so; thicker the colder it is, quicker and fuller when the breather is hard at it.
     * It leaves the lips at the breather's own pace (vx, vz) and falls behind as the air slows it.
     */
    public void breath(float x, float y, float z, float fx, float fz, float vx, float vz, float cold, float effort) {
        int n = 4 + Math.round(effort * 3);
        float push = 0.5f + effort * 0.6f;
        for (int i = 0; i < n; i++) {
            float k = i / (float) n;   // (the first of it out further, the last still at the lips)
            add(1, x + fx * 0.04f * k + s() * 0.03f, y + s() * 0.03f, z + fz * 0.04f * k + s() * 0.03f, vx + fx * push * (1.2f - k * 0.6f) + s() * 0.1f, 0.05f + rnd.nextFloat() * 0.07f, vz + fz * push * (1.2f - k * 0.6f) + s() * 0.1f,
                    0.07f + rnd.nextFloat() * 0.03f + effort * 0.02f, 0.93f, 0.95f, 0.98f, 0.3f * cold + 0.12f, 1.0f + rnd.nextFloat() * 0.5f, -0.04f, 1.6f);
        }
    }

    /**
     * A grenade's blast in its stages: the white-hot core and the fireball rolling up out of it (gone in under half a
     * second), a pale shock ring racing along the ground, embers and hot fragments thrown hard, lumps of the ground in its
     * own colour, a skirt of dust pushed out along the floor, and the dark smoke column that hangs for several seconds
     * after. A scorch is left where it went off. Camera shake falls off with the viewer's distance (cam).
     */
    public void explosion(float x, float y, float z, float radius, int groundRgb, float camDist) {
        float gr = (groundRgb >> 16 & 255) / 255f, gg = (groundRgb >> 8 & 255) / 255f, gb = (groundRgb & 255) / 255f;
        // the core flash: very bright, tiny life
        for (int i = 0; i < 4; i++) add(1, x + s() * 0.15f, y + 0.3f + rnd.nextFloat() * 0.3f, z + s() * 0.15f, s() * 0.6f, 0.4f, s() * 0.6f, 0.35f + rnd.nextFloat() * 0.2f, 6, 4.2f, 1.6f, 1, 0.09f + rnd.nextFloat() * 0.04f, 0, 2);
        // the fireball: hot orange billows expanding and rising, cooling as they go
        for (int i = 0; i < 34; i++) {
            float a = rnd.nextFloat() * 6.283f, sp = 1.6f + rnd.nextFloat() * 2.8f, heat = 0.55f + rnd.nextFloat() * 0.45f;
            boolean sooty = i % 4 == 0;   // the fireball's dark edges: soot rolling through the flame
            add(1, x + s() * 0.3f, y + 0.25f + rnd.nextFloat() * 0.5f, z + s() * 0.3f, (float) Math.cos(a) * sp, 1.0f + rnd.nextFloat() * 2.4f, (float) Math.sin(a) * sp,
                    0.32f + rnd.nextFloat() * 0.3f, sooty ? 0.35f : 2.6f * heat, sooty ? 0.18f : 0.95f * heat, sooty ? 0.08f : 0.18f * heat, sooty ? 0.8f : 0.92f, 0.3f + rnd.nextFloat() * 0.35f, -1.5f, 3.2f);
        }
        // the shock ring on the ground
        add(4, x, y + 0.04f, z, 0, 0, 0, radius * 0.4f, 0.9f, 0.8f, 0.65f, 0.6f, 0.18f, 0, 0);
        // embers and hot fragments
        for (int i = 0; i < 46; i++) add(2, x, y + 0.3f, z, s() * 11, 2 + rnd.nextFloat() * 9, s() * 11, 0.035f + rnd.nextFloat() * 0.03f, 8, 4.2f, 1.2f, 1, 0.5f + rnd.nextFloat() * 0.9f, 14, 0.7f);
        // the ground thrown up: lumps in the ground's colour and darker soot, falling back
        for (int i = 0; i < 34; i++) {
            boolean soot = i % 3 == 0; float sh = 0.7f + rnd.nextFloat() * 0.3f;
            add(2, x + s() * 0.4f, y + 0.15f, z + s() * 0.4f, s() * 6.5f, 3 + rnd.nextFloat() * 6, s() * 6.5f, 0.05f + rnd.nextFloat() * 0.09f,
                    soot ? 0.1f : gr * sh, soot ? 0.09f : gg * sh, soot ? 0.08f : gb * sh, 1, 1.1f + rnd.nextFloat() * 1.0f, 18, 0.35f);
        }
        // the dust skirt along the floor
        for (int i = 0; i < 24; i++) {
            float a = i / 24f * 6.283f, sp = 4.5f + rnd.nextFloat() * 2.5f;
            add(1, x + (float) Math.cos(a) * 0.4f, y + 0.15f, z + (float) Math.sin(a) * 0.4f, (float) Math.cos(a) * sp, 0.25f + rnd.nextFloat() * 0.4f, (float) Math.sin(a) * sp,
                    0.5f + rnd.nextFloat() * 0.3f, gr * 0.9f + 0.1f, gg * 0.9f + 0.1f, gb * 0.9f + 0.1f, 0.55f, 1.6f + rnd.nextFloat() * 1.2f, 0, 2.6f);
        }
        // the smoke column: dark, rising slowly, hanging for seconds
        for (int i = 0; i < 44; i++) {
            float k = i / 44f, d = 0.1f + rnd.nextFloat() * 0.12f;
            add(1, x + s() * 0.9f, y + 0.3f + k * 1.6f, z + s() * 0.9f, s() * 0.8f, 0.5f + rnd.nextFloat() * 1.6f, s() * 0.8f,
                    0.45f + rnd.nextFloat() * 0.55f, d, d * 0.95f, d * 0.9f, 0.6f, 4.5f + rnd.nextFloat() * 4f, -0.12f, 0.6f);
        }
        // the scorch it leaves (a dark stain, longer lived than blood's)
        add(10, x, y + 0.014f, z, 0, 0, 0, Math.min(1.6f, radius * 0.25f), 0.045f, 0.04f, 0.035f, 1, 90, 0, 0);
        shake = Math.max(shake, Math.max(0, 1.4f - camDist / 30f));
    }

    /** A short warm bloom and a few wisps that drift up at different speeds. */
    /** (dx, dy, dz): down the barrel. heat: how much of a gun it is, a pistol is 1. */
    public void shotBloom(float x, float y, float z, float dx, float dy, float dz, float heat, int count) {
        float scale = count > 1 ? 1f : 0.45f;
        // a star at the end of the barrel and a tongue of it going the way the round went
        add(6,x+dx*.05f,y+dy*.05f,z+dz*.05f,0,0,0,(.20f+.05f*rnd.nextFloat())*scale*heat,5f,3.1f,1.2f,scale,0.05f,0,0);
        for (int i=1; i<=(count>1?3:1); i++) {
            float k=(.07f+.10f*i)*heat;
            add(6,x+dx*k,y+dy*k,z+dz*k,dx*1.5f,dy*1.5f,dz*1.5f,(.15f-.03f*i)*scale*heat,4.6f,2.3f-.3f*i,.7f,.85f*scale,0.042f,0,0);
        }
        for (int i=0; i<count; i++)
            add(2,x,y,z,s()*1.7f,s()*1.4f,s()*1.7f,0.018f+rnd.nextFloat()*0.016f,
                    5f,2.4f+rnd.nextFloat(),0.65f,0.9f,0.07f+rnd.nextFloat()*0.09f,3,2);
        float drift=s()*0.24f;
        for (int i=0; i<4; i++)
            add(1,x+s()*0.10f,y+s()*0.06f,z+s()*0.10f,drift+s()*0.34f,0.23f+rnd.nextFloat()*0.5f,s()*0.4f,
                    0.07f+i*0.035f,0.50f,0.51f,0.53f,0.13f*scale,0.40f+i*0.16f,0,1);
    }

    public void cigarette(float x,float y,float z,float dx,float dz,boolean breath) {
        float size=breath?.11f:.052f;
        add(1,x,y,z,dx+s()*.034f,.23f+rnd.nextFloat()*.11f,dz+s()*.034f,
                size,.79f,.84f,.89f,breath?.31f:.32f,1.35f+rnd.nextFloat()*.65f,-.04f,.22f);
    }

    public void puff(float x, float y, float z) {
        for (int i = 0; i < 8; i++) add(1, x + s() * 0.3f, y, z + s() * 0.3f, s() * 0.5f, 0.6f, s() * 0.5f, 0.4f, 0.55f, 0.52f, 0.48f, 0.5f, 1.4f, 0, 0.8f);
    }

    public void text(String t, float x, float y, float z, int color) { floating.add(new Floating(t, x, y, z, color, now, 0.9f)); }
}
