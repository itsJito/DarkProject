package astratto.bridge;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.lwjgl.system.MemoryUtil;

/**
 * Astratto Engine: one frame's description for the native renderer - a camera, an environment, lights, model instances,
 * particles, 2D quads - written here and handed over whole in {@link NativeRenderer#frame}. Each record is the C structure
 * of the same name ({@code astratto_rcmd_*}). Nothing is drawn when a method here is called: the renderer reads the batch
 * during the frame call and keeps none of it.
 */
public final class RenderCommands {
    private ByteBuffer buf;
    private int records;

    public RenderCommands(int capacity) { buf = MemoryUtil.memAlloc(Math.max(1024, capacity)).order(ByteOrder.nativeOrder()); }
    public RenderCommands() { this(1 << 16); }

    /**
     * Opt in for this frame to world-space atmosphere. The caller supplies two width × depth RGBA8 maps
     * (cover/rain/mist/wet and elevation/uplift/storm/wind speed divided by 20 m/s) followed by a square array
     * of precipitation landing heights in metres. Drift is integrated in metres, independent of the camera.
     */
    public void climate(int width,int depth,float x,float z,float spanX,float spanZ,float peak,
                        float driftX,float driftZ,float rainbow,byte[] maps,
                        int roofSize,float roofX,float roofZ,float roofSpan,float[] roof) {
        if (width<1 || width>512 || depth<1 || depth>512 || maps.length!=8*width*depth ||
                !(spanX>0 && spanZ>0 && peak>0) || roofSize<0 || roofSize>256 ||
                (roofSize>0 && (!(roofSpan>0) || roof==null || roof.length<roofSize*roofSize)))
            throw new IllegalArgumentException("atmosphere fields");
        head(27,72+maps.length+roofSize*roofSize*4);
        buf.putInt(width).putInt(depth).putInt(roofSize).putInt(0);
        buf.putFloat(x).putFloat(z).putFloat(1/spanX).putFloat(1/spanZ);
        buf.putFloat(driftX).putFloat(driftZ).putFloat(peak).putFloat(rainbow);
        buf.putFloat(roofX).putFloat(roofZ).putFloat(roofSize>0 ? 1/roofSpan : 0).putFloat(0);
        buf.put(maps);
        if (roofSize>0) {
            buf.asFloatBuffer().put(roof,0,roofSize*roofSize);
            buf.position(buf.position()+roofSize*roofSize*4);
        }
    }

    private void room(int bytes) {
        if (buf.remaining() >= bytes) return;
        buf = MemoryUtil.memRealloc(buf, Math.max(buf.capacity() * 2, buf.position() + bytes)).order(ByteOrder.nativeOrder());
    }
    private RenderCommands head(int type, int bytes) { room(bytes); buf.putInt(type).putInt(bytes); records++; return this; }
    private void put16(float[] m) { for (int i = 0; i < 16; i++) buf.putFloat(m[i]); }

    /** Draw a set of indexed scene meshes with common world-space material fields for this frame. */
    public void surfaces(int tint, int material, int coast, int detail, float x, float z, float spanX, float spanZ,
                         int[] meshes, int count, int flags) {
        if (count < 0 || count > meshes.length || !(spanX > 0 && spanZ > 0)) throw new IllegalArgumentException("surface fields");
        head(26, Math.addExact(48, Math.multiplyExact(4, count)));
        buf.putInt(tint).putInt(material).putInt(coast).putInt(detail);
        buf.putFloat(x).putFloat(z).putFloat(1 / spanX).putFloat(1 / spanZ).putInt(count).putInt(flags);
        for (int i = 0; i < count; i++) buf.putInt(meshes[i]);
    }

    /**
     * The camera: view, projection and the first-person viewmodel's projection (column-major), where it is and the way it
     * looks, its vertical field of view and aspect, near and far planes, how far the world is drawn, the frame's dt, and
     * whether the view jumped (no history to blend with).
     */
    public void camera(float[] view, float[] proj, float[] viewmodelProj, float x, float y, float z, float fx, float fy, float fz,
                       float fovY, float aspect, float near, float far, float viewDistance, float dt, boolean reset) {
        camera(view, proj, viewmodelProj, x, y, z, fx, fy, fz, fovY, aspect, near, far, viewDistance, dt, reset, false);
    }

    /** As above; prepare: a loading screen - the world is meshed and its light settled as fast as it can be. */
    public void camera(float[] view, float[] proj, float[] viewmodelProj, float x, float y, float z, float fx, float fy, float fz,
                       float fovY, float aspect, float near, float far, float viewDistance, float dt, boolean reset, boolean prepare) {
        head(AstrattoNative.RCMD_CAMERA, 256);
        put16(view); put16(proj); put16(viewmodelProj);
        buf.putFloat(x).putFloat(y).putFloat(z).putFloat(fx).putFloat(fy).putFloat(fz);
        buf.putFloat(fovY).putFloat(aspect).putFloat(near).putFloat(far).putFloat(viewDistance).putFloat(dt);
        buf.putInt(reset ? 1 : 0).putInt(prepare ? 1 : 0);
    }

    /** A quality preset ({@code QUALITY_*}), the passes that are on ({@code PASS_*}) and the render scale; kept until changed. */
    /** A GPU emitter, with recorded simulation state supplied by the caller, never CPU particle readback. */
    public void ripple(float x,float z,float radius,float strength) { head(AstrattoNative.RCMD_RIPPLE,24); buf.putFloat(x).putFloat(z).putFloat(radius).putFloat(strength); }
    /**
     * (2.12) The water's motion round the eye, kept until the next is sent: n x n cells from (x0, z0), cell metres each,
     * row by row along x, four bytes a cell - the flow along x and z (128 + 32 per m/s), whitewater, open water (0..255).
     */
    public void waterField(float x0,float z0,float cell,int n,java.nio.ByteBuffer cells) {
        waterField(x0,z0,cell,n,cells,false);
    }
    /** With dye enabled the fourth channel carries suspended pigment concentration. */
    public void waterField(float x0,float z0,float cell,int n,java.nio.ByteBuffer cells,boolean dye) {
        int bytes=n*n*4;
        head(AstrattoNative.RCMD_WATER_FIELD,8+20+bytes); buf.putFloat(x0).putFloat(z0).putFloat(cell).putInt(n).putInt(dye?1:0);
        for(int i=0;i<bytes;i++)buf.put(cells.get(i));
    }
    /**
     * (2.13) This frame's precipitation: the wind (m/s), the weather's clock, the light's scale, and its layers - each
     * 20 floats: kind (0 rain, 1 snow, 2 hail, 3 dust, 4 splash), instances, fall, size, streak length, tile width, tile
     * height, ground band low, high, wind share, turbulence, ground (1/0), seed salt, r, g, b, alpha, then three spare.
     */
    public void precip(float windX, float windZ, float time, float light, float[] layers, int count) {
        head(AstrattoNative.RCMD_PRECIP, 8 + 8 + 16 + count * 80); buf.putInt(count).putInt(0);
        buf.putFloat(windX).putFloat(windZ).putFloat(time).putFloat(light);
        for (int i = 0; i < count * 20; i++) buf.putFloat(layers[i]);
    }
    /** Kind EMITTER_ATTACHED_FIRE retains the emitter translation for the life of each flame. */
    public void emitter(long id, int kind, float x, float y, float z, float size, float rate, float spread, float life, float r, float g, float b, float vx, float vy, float vz) {
        head(AstrattoNative.RCMD_EMITTER,80); buf.putLong(id);
        buf.putFloat(x).putFloat(y).putFloat(z).putFloat(size);
        buf.putFloat(r).putFloat(g).putFloat(b).putFloat(0.85f);
        buf.putFloat(vx).putFloat(vy).putFloat(vz).putFloat(life);
        buf.putFloat(rate).putFloat(kind).putFloat(spread).putFloat((float)(id & 65535));
    }

    public void quality(int preset, int passes, float renderScale) { head(AstrattoNative.RCMD_QUALITY, 24).buf.putInt(preset).putInt(passes).putFloat(renderScale).putInt(0); }

    /** 2.4: the lens, for {@code PASS_MOTION_BLUR} and {@code PASS_DEPTH_OF_FIELD}: the share of the frame the shutter is open,
     *  the focus (m; 0 = what is in the middle of the screen), the aperture and the widest blur (thousandths of the screen's height). */
    public void lens(float shutter, float focus, float aperture, float maxBlur) { head(AstrattoNative.RCMD_LENS, 24).buf.putFloat(shutter).putFloat(focus).putFloat(aperture).putFloat(maxBlur); }

    /** 2.4: smoke, dust, steam in the air this frame: each 12 floats (x, y, z, radius, density, r, g, b, glow, rise, swirl, seed), up to 32. */
    public void smoke(float[] volumes, int count) {
        head(AstrattoNative.RCMD_SMOKE, 16 + count * 48).buf.putInt(count).putInt(0);
        for (int i = 0; i < count * 12; i++) buf.putFloat(volumes[i]);
    }

    /** What the frame is lit and fogged by (see {@code astratto_rcmd_env}); fogOriginX NaN measures fog from the camera. */
    public void env(float sunX, float sunY, float sunZ, float daylight, float time, float rain, float wet, float snow, float overcast, float lightning,
                    float fogR, float fogG, float fogB, float fogDensity, float wallStart, float wallEnd, float skyHorizon, float skyZenith,
                    float tintR, float tintG, float tintB, float ambientFloor, float fogOriginX, float fogOriginY, float fogOriginZ, float bloom) {
        env(sunX, sunY, sunZ, daylight, time, rain, wet, snow, overcast, lightning, fogR, fogG, fogB, fogDensity, wallStart, wallEnd, skyHorizon, skyZenith,
                tintR, tintG, tintB, ambientFloor, fogOriginX, fogOriginY, fogOriginZ, bloom, 0, 0, 0, 0, 0);
    }

    /** (0.4.7) The same, with the world's edge {x0, z0, x1, z1}: the fog bank closes over the last edgeBand metres to it, and the sky past it (edgeBand 0: none). */
    public void env(float sunX, float sunY, float sunZ, float daylight, float time, float rain, float wet, float snow, float overcast, float lightning,
                    float fogR, float fogG, float fogB, float fogDensity, float wallStart, float wallEnd, float skyHorizon, float skyZenith,
                    float tintR, float tintG, float tintB, float ambientFloor, float fogOriginX, float fogOriginY, float fogOriginZ, float bloom,
                    float edgeX0, float edgeZ0, float edgeX1, float edgeZ1, float edgeBand) {
        head(AstrattoNative.RCMD_ENV, 136);
        buf.putFloat(sunX).putFloat(sunY).putFloat(sunZ).putFloat(daylight).putFloat(time).putFloat(rain).putFloat(wet).putFloat(snow).putFloat(overcast).putFloat(lightning);
        buf.putFloat(fogR).putFloat(fogG).putFloat(fogB).putFloat(fogDensity).putFloat(wallStart).putFloat(wallEnd).putFloat(skyHorizon).putFloat(skyZenith);
        buf.putFloat(tintR).putFloat(tintG).putFloat(tintB).putFloat(ambientFloor).putFloat(fogOriginX).putFloat(fogOriginY).putFloat(fogOriginZ).putFloat(bloom);
        buf.putFloat(edgeX0).putFloat(edgeZ0).putFloat(edgeX1).putFloat(edgeZ1).putFloat(edgeBand).putFloat(0);
    }

    /** A light: where, how far it reaches, its colour (radiance per unit albedo), flags ({@code LIGHT_*}) and for a spot its direction and cone. */
    public void light(float x, float y, float z, float radius, float r, float g, float b, int flags, float dx, float dy, float dz, float cosOuter) {
        head(AstrattoNative.RCMD_LIGHT, 56).buf.putFloat(x).putFloat(y).putFloat(z).putFloat(radius).putFloat(r).putFloat(g).putFloat(b).putInt(flags)
                .putFloat(dx).putFloat(dy).putFloat(dz).putFloat(cosOuter);
    }
    public void pointLight(float x, float y, float z, float radius, float r, float g, float b, int flags) { light(x, y, z, radius, r, g, b, flags, 0, -1, 0, -1); }

    /** A model instance: a mesh made with {@link NativeRenderer#mesh}, flags ({@code MODEL_*}), its matrix, tint, emission, light, roughness, metalness. */
    public void model(int mesh, int flags, float[] matrix, float r, float g, float b, float a, float emissive, float light, float roughness, float metallic) {
        head(AstrattoNative.RCMD_MODEL, 112).buf.putInt(mesh).putInt(flags);
        put16(matrix);
        buf.putFloat(r).putFloat(g).putFloat(b).putFloat(a).putFloat(emissive).putFloat(light).putFloat(roughness).putFloat(metallic);
    }

    /** Particles: count x 12 floats (x y z size, r g b a, rotation kind age seed) from data. */
    public void particles(float[] data, int count) {
        head(AstrattoNative.RCMD_PARTICLES, 16 + count * 48).buf.putInt(count).putInt(0);
        for (int i = 0; i < count * 12; i++) buf.putFloat(data[i]);
    }

    /** 2D quads in pixels from the top-left: count x 4 vertices of x y u v r g b a mode (mode 1: alpha from the texture's red). Texture 0 is white. */
    public void quads(int texture, float[] vertices, int count) {
        head(AstrattoNative.RCMD_QUADS, 16 + count * 144).buf.putInt(texture).putInt(count);
        for (int i = 0; i < count * 36; i++) buf.putFloat(vertices[i]);
    }

    /**
     * (API 2.14) An offscreen UI target: with on, the quads that follow draw into the 2D texture (made with no pixels)
     * in its own pixels from the top-left, cleared to the colour first; without, back to the window. Ordered among UI batches.
     */
    public void uiTarget(int texture, boolean on, float r, float g, float b, float a) {
        head(AstrattoNative.RCMD_UI_TARGET, 32).buf.putInt(texture).putInt(on ? 1 : 0).putFloat(r).putFloat(g).putFloat(b).putFloat(a);
    }

    /** A small 3D viewport, ordered among UI batches; reuses existing GPU meshes without CPU readback. */
    public void portrait(float x, float y, float w, float h, int[] meshes, float[][] matrices, int[] colors, int count, float alpha) {
        if (count < 0 || count > 32 || count > meshes.length || count > matrices.length || count > colors.length) throw new IllegalArgumentException("portrait count");
        head(AstrattoNative.RCMD_PORTRAIT, 32 + count * 84).buf.putInt(count).putInt(0).putFloat(x).putFloat(y).putFloat(w).putFloat(h);
        for (int i = 0; i < count; i++) {
            buf.putInt(meshes[i]); put16(matrices[i]);
            int rgb = colors[i];
            buf.putFloat(((rgb >> 16) & 255) / 255f).putFloat(((rgb >> 8) & 255) / 255f).putFloat((rgb & 255) / 255f).putFloat(alpha);
        }
    }

    /** One axis-aligned 2D rectangle, coloured (and textured when texture is not 0). */
    public void rect(int texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, float r, float g, float b, float a, int mode) {
        head(AstrattoNative.RCMD_QUADS, 16 + 144).buf.putInt(texture).putInt(1);
        float[][] c = {{x, y, u0, v0}, {x + w, y, u1, v0}, {x + w, y + h, u1, v1}, {x, y + h, u0, v1}};
        for (float[] v : c) buf.putFloat(v[0]).putFloat(v[1]).putFloat(v[2]).putFloat(v[3]).putFloat(r).putFloat(g).putFloat(b).putFloat(a).putFloat(mode);
    }

    /** Screen grading 0..1: death drains colour, hurt reddens the edges, infection greens them, a flash whitens, bile blurs. */
    public void grading(float death, float hurt, float infection, float flash, float bile) {
        head(AstrattoNative.RCMD_GRADING, 32).buf.putFloat(death).putFloat(hurt).putFloat(infection).putFloat(flash).putFloat(bile).putFloat(0);
    }

    /**
     * API 2.9: an environment preset's light and grade - the six-axis ambient (+x, -x, +y, -y, +z, -z, linear rgb each,
     * 18 floats), the exposure multiplier, saturation and contrast (1 = unchanged) and a tint. Kept until sent again.
     */
    public void atmos(float[] cube, float exposure, float saturation, float contrast, float tintR, float tintG, float tintB) {
        head(AstrattoNative.RCMD_ATMOS, 8 + 24 * 4);
        for (int i = 0; i < 18; i++) buf.putFloat(i < cube.length ? cube[i] : 0);
        buf.putFloat(exposure).putFloat(saturation).putFloat(contrast).putFloat(tintR).putFloat(tintG).putFloat(tintB);
    }

    /**
     * API 2.15: the sky's look - zenith, horizon, the sun's tint, the clouds' lit and shaded colours (sRGB 0..1), how much it
     * replaces the built-in sky (0..1) and the sun's strength against the built-in. Kept until sent again.
     */
    public void sky(float[] zenith, float[] horizon, float[] sun, float[] cloudLit, float[] cloudDark, float weight, float sunStrength) {
        sky(zenith, horizon, sun, cloudLit, cloudDark, weight, sunStrength, false, 0, new float[4], new float[3], new float[3]);
    }

    /** The same, with open sea at seaLevel everywhere outside the land {x0, z0, x1, z1}, shallow by the shore and deep out. */
    public void sky(float[] zenith, float[] horizon, float[] sun, float[] cloudLit, float[] cloudDark, float weight, float sunStrength,
                    boolean sea, float seaLevel, float[] land, float[] seaShallow, float[] seaDeep) {
        head(AstrattoNative.RCMD_SKY, 8 + 29 * 4);
        for (float[] c : new float[][]{zenith, horizon, sun, cloudLit, cloudDark}) buf.putFloat(c[0]).putFloat(c[1]).putFloat(c[2]);
        buf.putFloat(weight).putFloat(sunStrength).putFloat(sea ? 1 : 0).putFloat(seaLevel);
        buf.putFloat(land[0]).putFloat(land[1]).putFloat(land[2]).putFloat(land[3]);
        buf.putFloat(seaShallow[0]).putFloat(seaShallow[1]).putFloat(seaShallow[2]).putFloat(seaDeep[0]).putFloat(seaDeep[1]).putFloat(seaDeep[2]);
    }

    /**
     * API 2.16: the FFT ocean - wind (m/s), fetch (m), swell 0..1, chop, foam, the shelf {depth at the edge, slope out,
     * slope up the beach, reach into the land}, surf height and period (s), and up to 8 hulls of 8 floats
     * {x, z, heading x, heading z, length, beam, draft, speed}.
     */
    public void ocean(float windX, float windZ, float fetch, float swell, float chop, float foam, float[] shelf, float surf, float surfPeriod, float[] hulls, int hullCount) {
        int n = Math.min(8, Math.max(0, hullCount));
        head(AstrattoNative.RCMD_OCEAN, 8 + 12 * 4 + 8 + 64 * 4);
        buf.putFloat(windX).putFloat(windZ).putFloat(fetch).putFloat(swell).putFloat(chop).putFloat(foam);
        buf.putFloat(shelf[0]).putFloat(shelf[1]).putFloat(shelf[2]).putFloat(shelf[3]).putFloat(surf).putFloat(surfPeriod);
        buf.putInt(n).putInt(0);
        for (int i = 0; i < 64; i++) buf.putFloat(i < n * 8 && hulls != null && i < hulls.length ? hulls[i] : 0);
    }

    /** An upright capsule that shadows local lights (a person in a car's headlights). */
    public void shadowBody(float x, float y, float z, float radius, float height) { head(AstrattoNative.RCMD_SHADOW_BODY, 32).buf.putFloat(x).putFloat(y).putFloat(z).putFloat(radius).putFloat(height).putFloat(0); }

    /**
     * 2.1: draw the FOLIAGE layers this frame: the wind (m/s), its clock and gusts, the distances over which plants sink
     * away, snow, and up to 8 pushers (x, z, radius, y each, in push[0 .. pushCount * 4)).
     */
    public void foliage(float windX, float windZ, float time, float gust, float fadeStart, float fadeEnd, float snow, float[] push, int pushCount) {
        head(AstrattoNative.RCMD_FOLIAGE, 168).buf.putFloat(windX).putFloat(windZ).putFloat(time).putFloat(gust).putFloat(fadeStart).putFloat(fadeEnd).putFloat(snow);
        int n = Math.max(0, Math.min(8, pushCount));
        buf.putInt(n);
        for (int i = 0; i < 32; i++) buf.putFloat(push != null && i < n * 4 && i < push.length ? push[i] : 0);
    }

    /** 2.1: draw the PROP layers this frame, out to these distances (and into the shadows out to the second). */
    public void props(float drawDistance, float shadowDistance) { head(AstrattoNative.RCMD_PROPS, 16).buf.putFloat(drawDistance).putFloat(shadowDistance); }

    /**
     * 2.1: draw the DECAL layers this frame, with the decal texture array (and the array linings come from, 0 = the
     * world's atlas), fading out between the two distances, under snow; plus this frame's marks: count vertices of 10
     * floats from verts (six a quad).
     */
    public void decals(int texture, int atlas, float fadeStart, float fadeEnd, float snow, float[] verts, int count) {
        head(AstrattoNative.RCMD_DECALS, 32 + count * 40).buf.putInt(texture).putInt(atlas).putFloat(fadeStart).putFloat(fadeEnd).putFloat(snow).putInt(count);
        for (int i = 0; i < count * 10; i++) buf.putFloat(verts[i]);
    }

    /** The engine world to draw (0: none this frame). */
    public void world(long world) { head(AstrattoNative.RCMD_WORLD, 16).buf.putLong(world); }

    /** No world: the window cleared to a colour (menus); quads are drawn over it. */
    public void clear(float r, float g, float b, float a) { head(AstrattoNative.RCMD_CLEAR, 24).buf.putFloat(r).putFloat(g).putFloat(b).putFloat(a); }

    public int bytes() { return buf.position(); }
    public int records() { return records; }
    long address() { return MemoryUtil.memAddress0(buf); }
    public void reset() { buf.clear(); records = 0; }
    public void free() { if (buf != null) { MemoryUtil.memFree(buf); buf = null; } }
}
