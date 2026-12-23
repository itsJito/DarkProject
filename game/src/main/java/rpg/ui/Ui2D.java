package rpg.ui;

import astratto.bridge.AstrattoNative;
import astratto.bridge.NativeRenderer;
import astratto.bridge.RenderCommands;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import org.lwjgl.stb.STBTTAlignedQuad;
import org.lwjgl.stb.STBTTBakedChar;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.stb.STBTruetype.*;

/**
 * The 2D layer drawn by the engine's renderer: coloured and textured quads in pixels, batched per texture, text from a
 * TrueType font baked once into a texture, and the atlas of provided icons. Also the mouse as the UI
 * sees it (position, clicks, whether the UI took the click).
 */
public final class Ui2D {
    private static final int FIRST = 32, COUNT = 224;   // printable ASCII and Latin-1 (accented names: "Maître d'")
    private RenderCommands cmd;
    private float[] v = new float[36 * 512];
    private int n, tex;
    public final int parchment;

    /** A typeface baked once into its own texture (printable ASCII and Latin-1). */
    public static final class Face {
        final float bake;
        final int texture, tw, th;
        final STBTTBakedChar.Buffer chars;
        final float[] advance = new float[COUNT];
        final float baseline;
        Face(float bake, int texture, int tw, int th, STBTTBakedChar.Buffer chars, float baseline) { this.bake = bake; this.texture = texture; this.tw = tw; this.th = th; this.chars = chars; this.baseline = baseline; }
    }
    /**
     * The interface's type: one family, Helvetica Neue, each weight where it belongs (gamefixes). Medium is the body face
     * (sub-menu descriptions, settings and most panel text); Black the money counter and the wanted level; Black Italic the
     * DEAD / ARRESTED splash; Heavy mission titles and "Mission Passed"; Heavy Italic the action prompts; Bold the main
     * menu's items and Bold Italic their hover/selected state; Regular location names; Italic in-game notes; Light dialogue;
     * Light Italic phone notifications and NPC texts; Thin Italic the weapon wheel's ammo counts; Ultra Light loading tips
     * and legal text; Ultra Light Italic the end credits.
     */
    public final Face body, money, splash, mission, prompt, menu, menuHover, location, notes, dialogue, notify, ammo, legal, credits;
    /** Older names some panels still use: headings set as mission titles, compact text as the body face, the speech bubbles as dialogue. */
    public final Face heading, chat, combat, comic, comicBold;
    private Face face;
    /** Switches the face text is set in; returns the one it replaces (put it back after). */
    public Face use(Face f) { Face was = face; face = f == null ? body : f; return was; }
    /** Text in another face, the current one restored after. */
    public float text(Face f, String s, float x, float y, float size, int argb) { Face was = use(f); try { return text(s, x, y, size, argb); } finally { use(was); } }
    public float width(Face f, String s, float size) { Face was = use(f); try { return width(s, size); } finally { use(was); } }
    public void centered(Face f, String s, float cx, float y, float size, int argb) { Face was = use(f); try { centered(s, cx, y, size, argb); } finally { use(was); } }
    public void flatCentered(Face f, String s, float cx, float y, float size, int argb) { Face was = use(f); try { flatCentered(s, cx, y, size, argb); } finally { use(was); } }
    public float shadow(Face f, String s, float x, float y, float size, int argb) { Face was = use(f); try { return shadow(s, x, y, size, argb); } finally { use(was); } }
    /** Right-aligned text ending at x (its shadow under it). */
    public float right(Face f, String s, float x, float y, float size, int argb) { Face was = use(f); try { float w = width(s, size); shadow(s, x - w, y, size, argb); return w; } finally { use(was); } }
    public float mx, my;
    public boolean click, rclick, down, released, consumed;
    /** Everything drawn is faded by this (a fragment's fade in and out). */
    public float alpha = 1;
    /** The provided icon art (assets to add/Icons), by name. */
    public Atlas atlas;
    public double scroll;

    public final int engineLogo;
    private static int image(NativeRenderer renderer, String path) {
        try (var stream = Ui2D.class.getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException("Missing branding asset " + path);
            var image = javax.imageio.ImageIO.read(stream); java.nio.ByteBuffer rgba = org.lwjgl.system.MemoryUtil.memAlloc(image.getWidth()*image.getHeight()*4);
            try { for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++) { int c=image.getRGB(x,y);rgba.put((byte)(c>>16)).put((byte)(c>>8)).put((byte)c).put((byte)(c>>>24)); } rgba.flip();return renderer.texture(astratto.bridge.AstrattoNative.TEX_2D,image.getWidth(),image.getHeight(),1,0,rgba); }
            finally { org.lwjgl.system.MemoryUtil.memFree(rgba); }
        } catch (java.io.IOException e) { throw new IllegalStateException("Could not load " + path,e); }
    }

    private final NativeRenderer renderer;
    /** A texture made from an image at run time (a phone photo's thumbnail); release it with {@link #release}. */
    public int texture(java.awt.image.BufferedImage image) { return texture(image, false); }
    /** The same, keeping the image's own transparency when keepAlpha (drawn art: a keycap glyph's rounded corners and shadow). */
    public int texture(java.awt.image.BufferedImage image, boolean keepAlpha) {
        java.nio.ByteBuffer rgba = org.lwjgl.system.MemoryUtil.memAlloc(image.getWidth() * image.getHeight() * 4);
        try {
            // a row at a time: a pixel-by-pixel getRGB costs tens of milliseconds on a full-screen picture
            int[] row = new int[image.getWidth()];
            for (int y = 0; y < image.getHeight(); y++) {
                image.getRGB(0, y, row.length, 1, row, 0, row.length);
                for (int c : row) rgba.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (keepAlpha ? c >>> 24 : 255));
            }
            rgba.flip();
            return renderer.texture(astratto.bridge.AstrattoNative.TEX_2D, image.getWidth(), image.getHeight(), 1, 0, rgba);
        } finally { org.lwjgl.system.MemoryUtil.memFree(rgba); }
    }
    /** A texture from RGBA bytes already packed (a worker can do the packing; only the upload is on this thread). */
    public int texture(int w, int h, java.nio.ByteBuffer rgba) { return renderer.texture(astratto.bridge.AstrattoNative.TEX_2D, w, h, 1, 0, rgba); }
    public void release(int texture) { if (texture != 0) renderer.release(astratto.bridge.AstrattoNative.RES_TEXTURE, texture); }

    /** An empty texture to draw interface into (an offscreen target, API 2.14): w x h pixels, linear filtered. */
    public int targetTexture(int w, int h) { return renderer.texture(astratto.bridge.AstrattoNative.TEX_2D, w, h, 1, 0, null); }
    /** Interface drawn after this goes into the target texture (its own pixels, top-left origin), cleared to argb first. */
    public void beginTarget(int texture, int argb) {
        flush();
        if (cmd != null) cmd.uiTarget(texture, true, ((argb >> 16) & 255) / 255f, ((argb >> 8) & 255) / 255f, (argb & 255) / 255f, ((argb >>> 24) & 255) / 255f);
        tex = -1;
    }
    /** Back to the window after {@link #beginTarget}. */
    public void endTarget(int texture) { flush(); if (cmd != null) cmd.uiTarget(texture, false, 0, 0, 0, 0); tex = -1; }

    /**
     * A texture laid on any four-cornered face (clockwise from top-left, in pixels) with a true perspective mapping: the face
     * is cut into a grid and each vertex placed by the homography from the unit square, so a tilted screen shows no seam
     * along a diagonal. flipV: the texture is an offscreen target (its rows are stored bottom-up).
     */
    public void warp(int texture, float[] c, int argb, int grid, boolean flipV) {
        double[] h = homography(c);
        int n = Math.max(1, grid);
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            float[] xy = new float[8], uv = new float[8];
            float[][] st = {{i / (float) n, j / (float) n}, {(i + 1) / (float) n, j / (float) n}, {(i + 1) / (float) n, (j + 1) / (float) n}, {i / (float) n, (j + 1) / (float) n}};
            for (int k = 0; k < 4; k++) {
                double u = st[k][0], w = st[k][1], d = h[6] * u + h[7] * w + 1;
                xy[k * 2] = (float) ((h[0] * u + h[1] * w + h[2]) / d); xy[k * 2 + 1] = (float) ((h[3] * u + h[4] * w + h[5]) / d);
                uv[k * 2] = st[k][0]; uv[k * 2 + 1] = flipV ? 1 - st[k][1] : st[k][1];
            }
            quad(texture, xy, uv, argb, 0);
        }
    }
    /** The projective map taking the unit square's corners (0,0) (1,0) (1,1) (0,1) to the quad's. */
    static double[] homography(float[] c) {
        double x0 = c[0], y0 = c[1], x1 = c[2], y1 = c[3], x2 = c[4], y2 = c[5], x3 = c[6], y3 = c[7];
        double sx = x0 - x1 + x2 - x3, sy = y0 - y1 + y2 - y3;
        double g = 0, hh = 0;
        double dx1 = x1 - x2, dx2 = x3 - x2, dy1 = y1 - y2, dy2 = y3 - y2;
        if (Math.abs(sx) > 1e-9 || Math.abs(sy) > 1e-9) {
            double den = dx1 * dy2 - dx2 * dy1;
            g = (sx * dy2 - dx2 * sy) / den; hh = (dx1 * sy - sx * dy1) / den;
        }
        return new double[]{x1 - x0 + g * x1, x3 - x0 + hh * x3, x0, y1 - y0 + g * y1, y3 - y0 + hh * y3, y0, g, hh};
    }
    /** Where a point of the unit square lands on a four-cornered face (the same mapping {@link #warp} draws with). */
    public static float[] warpPoint(float[] c, float u, float w) {
        double[] h = homography(c); double d = h[6] * u + h[7] * w + 1;
        return new float[]{(float) ((h[0] * u + h[1] * w + h[2]) / d), (float) ((h[3] * u + h[4] * w + h[5]) / d)};
    }
    /** The inverse: a point on the face back to the unit square (pointer hit-testing on a tilted screen), or null when outside. */
    public static float[] unwarp(float[] c, float x, float y) {
        double[] h = homography(c);
        double a = h[0], b = h[1], cc = h[2], d = h[3], e = h[4], f = h[5], gg = h[6], hh = h[7];
        // solve [a-gx b-hx; d-gy e-hy] [u w] = [x-c; y-f]
        double m00 = a - gg * x, m01 = b - hh * x, m10 = d - gg * y, m11 = e - hh * y, r0 = x - cc, r1 = y - f;
        double det = m00 * m11 - m01 * m10;
        if (Math.abs(det) < 1e-12) return null;
        double u = (r0 * m11 - m01 * r1) / det, w = (m00 * r1 - r0 * m10) / det;
        return u < 0 || u > 1 || w < 0 || w > 1 ? null : new float[]{(float) u, (float) w};
    }

    public Ui2D(NativeRenderer r) {
        renderer = r;
        engineLogo = image(r, "/astratto/astrattoenginelogo.png");
        Face medium = bake(r, resource("HelveticaNeueMedium.otf"), 26f);
        body = medium != null ? medium : bake(r, fallbackFont(), 22f);
        money = orElse(bake(r, resource("HelveticaNeueBlack.otf"), 56f), body);
        splash = orElse(bake(r, resource("HelveticaNeueBlackItalic.otf"), 96f), money);
        mission = orElse(bake(r, resource("HelveticaNeueHeavy.otf"), 48f), body);
        prompt = orElse(bake(r, resource("HelveticaNeueHeavyItalic.otf"), 30f), body);
        menu = orElse(bake(r, resource("HelveticaNeueBold.otf"), 40f), body);
        menuHover = orElse(bake(r, resource("HelveticaNeueBoldItalic.otf"), 40f), menu);
        location = orElse(bake(r, resource("HelveticaNeueRoman.otf"), 40f), body);
        notes = orElse(bake(r, resource("HelveticaNeueItalic.ttf"), 26f), body);
        dialogue = orElse(bake(r, resource("HelveticaNeueLight.otf"), 28f), body);
        notify = orElse(bake(r, resource("HelveticaNeueLightItalic.otf"), 26f), dialogue);
        ammo = orElse(bake(r, resource("HelveticaNeueThinItalic.otf"), 34f), body);
        legal = orElse(bake(r, resource("HelveticaNeueUltraLight.otf"), 30f), body);
        credits = orElse(bake(r, resource("HelveticaNeueUltraLightItalic.otf"), 34f), legal);
        heading = mission; chat = body; combat = money; comic = dialogue; comicBold = body;
        face = body;
        atlas = new Atlas(r);
        // the panel sheet (kept under its old name, "parchment"): a flat near-black with the faintest grain, so a large
        // panel never bands
        ByteBuffer paper = MemoryUtil.memAlloc(128 * 128 * 4);
        try {
            for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
                int hash = x * 374761393 + y * 668265263;
                hash = (hash ^ (hash >>> 13)) * 1274126177; hash ^= hash >>> 16;
                int shade = 14 + ((hash >>> 29) & 1);
                paper.put((byte) shade).put((byte) (shade + 1)).put((byte) (shade + 3)).put((byte) 236);
            }
            paper.flip(); parchment = r.texture(AstrattoNative.TEX_2D, 128, 128, 1, AstrattoNative.TEX_REPEAT, paper);
        } finally { MemoryUtil.memFree(paper); }
    }

    private static Face orElse(Face f, Face fallback) { return f != null ? f : fallback; }
    private static byte[] resource(String name) {
        try (InputStream in = Ui2D.class.getResourceAsStream("/ui/fonts/" + name)) { return in == null ? null : in.readAllBytes(); } catch (Exception e) { return null; }
    }
    private static byte[] fallbackFont() {
        byte[] data = null;
        try (InputStream in = Ui2D.class.getResourceAsStream("/astratto/resources/fonts/DejaVuSans.ttf")) { if (in != null) data = in.readAllBytes(); } catch (Exception ignored) { }
        for (String p : new String[]{"C:/Windows/Fonts/verdana.ttf", "C:/Windows/Fonts/arial.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"}) {
            if (data != null) break;
            try { data = Files.readAllBytes(Path.of(p)); } catch (Exception ignored) { }
        }
        if (data == null) throw new IllegalStateException("no font found");
        return data;
    }

    /** Bakes a face's printable ASCII and Latin-1 into its own texture at a pixel height (null: the file could not be read as a font). */
    private static Face bake(NativeRenderer r, byte[] data, float px) {
        if (data == null) return null;
        ByteBuffer ttf = MemoryUtil.memAlloc(data.length).put(data).flip();
        try {
            // the smallest square sheet that holds every glyph at this size
            for (int size = 512; size <= 2048; size *= 2) {
                ByteBuffer bitmap = MemoryUtil.memCalloc(size * size);
                STBTTBakedChar.Buffer chars = STBTTBakedChar.malloc(COUNT);
                try {
                    int rows = stbtt_BakeFontBitmap(ttf, px, bitmap, size, size, FIRST, chars);
                    if (rows == 0) { chars.free(); return null; }
                    if (rows < 0) { chars.free(); continue; }
                    float baseline = px * 0.8f;
                    try (MemoryStack st = MemoryStack.stackPush()) {
                        var info = org.lwjgl.stb.STBTTFontinfo.malloc(st);
                        if (stbtt_InitFont(info, ttf)) {
                            int[] asc = {0}, desc = {0}, gap = {0};
                            stbtt_GetFontVMetrics(info, asc, desc, gap);
                            baseline = asc[0] * stbtt_ScaleForPixelHeight(info, px);
                        }
                    }
                    ByteBuffer rgba = MemoryUtil.memAlloc(size * size * 4);
                    for (int i = 0; i < size * size; i++) { byte c = bitmap.get(i); rgba.put(c).put((byte) 255).put((byte) 255).put((byte) 255); }
                    rgba.flip();
                    Face f = new Face(px, r.texture(AstrattoNative.TEX_2D, size, size, 1, 0, rgba), size, size, chars, baseline);
                    for (int i = 0; i < COUNT; i++) f.advance[i] = chars.get(i).xadvance();
                    MemoryUtil.memFree(rgba);
                    return f;
                } finally { MemoryUtil.memFree(bitmap); }
            }
            return null;
        } finally { MemoryUtil.memFree(ttf); }
    }

    public void begin(RenderCommands c) { cmd = c; n = 0; tex = -1; if (trace != null) trace.clear(); }

    /** Where everything landed this frame, by who drew it (the checks read it; null in play). */
    public Trace trace;
    public static final class Trace {
        /** A run of text as it was set. */
        public record Words(String from, String text, float x, float y, float w, float h, float alpha) {}
        public String from = "";
        public final java.util.List<Words> words = new java.util.ArrayList<>();
        /** Left, top, right, bottom of the fills each one drew, letters not counted. */
        public final java.util.Map<String, float[]> fills = new java.util.LinkedHashMap<>();
        private boolean letters;
        public void clear() { from = ""; words.clear(); fills.clear(); }
        void fill(float[] xy, float a) {
            if (letters || a < .04f) return;
            float[] b = fills.computeIfAbsent(from, k -> new float[]{1e9f, 1e9f, -1e9f, -1e9f});
            for (int i = 0; i < 4; i++) { b[0] = Math.min(b[0], xy[i * 2]); b[1] = Math.min(b[1], xy[i * 2 + 1]); b[2] = Math.max(b[2], xy[i * 2]); b[3] = Math.max(b[3], xy[i * 2 + 1]); }
        }
    }
    public void end() { flush(); feedback(); }

    // ------------------------------------------------------------------ what it sounds like
    /** Where interface sounds go, and how many have been played so far. */
    public interface Voice { void cue(String name, boolean device); int count(); }
    public Voice voice;
    /** The pointer's locked away for looking about: nothing's being hovered over. */
    public boolean quiet;
    /** A handset or a cash machine: it beeps like one. */
    public boolean device;
    /** Everything pressable drawn since this was set (the checks). */
    public java.util.List<float[]> spots;
    private boolean hit, denied; private int hot, lastHot, heard; private String cue;
    /** Something was pressed that doesn't go through clicked(). */
    public void touched() { hit = true; }
    /** Moved about with the keys. */
    public void cue(String name) { cue = name; }
    /** Pressed something that's switched off. */
    public void denied(float x, float y, float w, float h) { if (spots != null) spots.add(new float[]{x, y, w, h, 0}); if (click && !consumed && hover(x, y, w, h)) denied = true; }
    /** Whatever got pressed or passed over this frame makes a noise, unless the screen already made a better one. */
    private void feedback() {
        int now = quiet ? 0 : hot, was = lastHot; lastHot = now;
        String s = hit ? "menu_select" : denied ? "menu_error" : cue != null ? cue : now != 0 && now != was ? "list_hover" : null;
        // keys get read before the frame opens, so this runs from one end() to the next
        hit = denied = false; hot = 0; cue = null;
        if (voice == null) return;
        if (s != null && voice.count() == heard) voice.cue(s, device);
        heard = voice.count();
    }

    public void flush() {
        if (n > 0 && cmd != null) cmd.quads(tex, v, n);
        n = 0;
    }

    private void vert(int k, float x, float y, float u, float vv, int argb, float mode) {
        int o = k * 9;
        v[o] = x; v[o + 1] = y; v[o + 2] = u; v[o + 3] = vv;
        v[o + 4] = ((argb >> 16) & 255) / 255f; v[o + 5] = ((argb >> 8) & 255) / 255f; v[o + 6] = (argb & 255) / 255f; v[o + 7] = ((argb >>> 24) & 255) / 255f * alpha; v[o + 8] = mode;
    }

    private int slot(int texture) {
        if (texture != tex) { flush(); tex = texture; }
        if ((n + 1) * 36 > v.length) { flush(); }
        return n++;
    }

    /** A quad from four corners (clockwise from top-left), textured or not. */
    public void quad(int texture, float[] xy, float[] uv, int argb, float mode) {
        if (trace != null) trace.fill(xy, (argb >>> 24) / 255f * alpha);
        int q = slot(texture);
        for (int i = 0; i < 4; i++) vert(q * 4 + i, xy[i * 2], xy[i * 2 + 1], uv[i * 2], uv[i * 2 + 1], argb, mode);
    }

    public void rect(float x, float y, float w, float h, int argb) {
        quad(0, new float[]{x, y, x + w, y, x + w, y + h, x, y + h}, new float[]{0, 0, 1, 0, 1, 1, 0, 1}, argb, 0);
    }

    public void rectTex(int texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb) {
        quad(texture, new float[]{x, y, x + w, y, x + w, y + h, x, y + h}, new float[]{u0, v0, u1, v0, u1, v1, u0, v1}, argb, 0);
    }

    public void border(float x, float y, float w, float h, float t, int argb) {
        rect(x, y, w, t, argb); rect(x, y + h - t, w, t, argb); rect(x, y, t, h, argb); rect(x + w - t, y, t, h, argb);
    }

    public void line(float x0, float y0, float x1, float y1, float t, int argb) {
        float dx = x1 - x0, dy = y1 - y0, l = (float) Math.hypot(dx, dy);
        if (l < 1e-3f) return;
        float nx = -dy / l * t / 2, ny = dx / l * t / 2;
        quad(0, new float[]{x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x0 - nx, y0 - ny}, new float[]{0, 0, 1, 0, 1, 1, 0, 1}, argb, 0);
    }

    /** A filled triangle. */
    public void tri(float x0, float y0, float x1, float y1, float x2, float y2, int argb) {
        quad(0, new float[]{x0, y0, x1, y1, x2, y2, x2, y2}, new float[]{0, 0, 0, 0, 0, 0, 0, 0}, argb, 0);
    }

    /** A filled rectangle with rounded corners of radius r. */
    public void roundRect(float x, float y, float w, float h, float r, int argb) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        rect(x + r, y, w - 2 * r, h, argb);
        rect(x, y + r, r, h - 2 * r, argb); rect(x + w - r, y + r, r, h - 2 * r, argb);
        float[][] corners = {{x + r, y + r, (float) Math.PI}, {x + w - r, y + r, (float) (Math.PI * 1.5)}, {x + w - r, y + h - r, 0}, {x + r, y + h - r, (float) (Math.PI * 0.5)}};
        int seg = 6;
        for (float[] c : corners) for (int i = 0; i < seg; i++) {
            double a0 = c[2] + i * Math.PI / 2 / seg, a1 = c[2] + (i + 1) * Math.PI / 2 / seg;
            tri(c[0], c[1], c[0] + (float) Math.cos(a0) * r, c[1] + (float) Math.sin(a0) * r, c[0] + (float) Math.cos(a1) * r, c[1] + (float) Math.sin(a1) * r, argb);
        }
    }

    /** A filled disc (a fan of slim quads). */
    public void disc(float cx, float cy, float r, int argb) {
        int seg = 28;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            quad(0, new float[]{cx, cy, cx, cy, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r},
                    new float[]{0, 0, 0, 0, 0, 0, 0, 0}, argb, 0);
        }
    }

    public void ring(float cx, float cy, float r, float t, int argb) {
        int seg = 40;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            quad(0, new float[]{cx + c0 * r, cy + s0 * r, cx + c1 * r, cy + s1 * r, cx + c1 * (r - t), cy + s1 * (r - t), cx + c0 * (r - t), cy + s0 * (r - t)}, new float[]{0, 0, 0, 0, 0, 0, 0, 0}, argb, 0);
        }
    }

    /** A slice of a ring between two radii and two angles (radians, 0 along +x, clockwise on the screen). */
    public void sector(float cx, float cy, float r0, float r1, double a0, double a1, int argb) {
        int seg = Math.max(2, (int) Math.ceil(Math.abs(a1 - a0) / (Math.PI / 24)));
        for (int i = 0; i < seg; i++) {
            double b0 = a0 + (a1 - a0) * i / seg, b1 = a0 + (a1 - a0) * (i + 1) / seg;
            float c0 = (float) Math.cos(b0), s0 = (float) Math.sin(b0), c1 = (float) Math.cos(b1), s1 = (float) Math.sin(b1);
            quad(0, new float[]{cx + c0 * r1, cy + s0 * r1, cx + c1 * r1, cy + s1 * r1, cx + c1 * r0, cy + s1 * r0, cx + c0 * r0, cy + s0 * r0}, new float[]{0, 0, 0, 0, 0, 0, 0, 0}, argb, 0);
        }
    }


    // ------------------------------------------------------------------ text
    public float width(String s, float size) {
        Face f = face;
        float sc = size / f.bake, w = 0;
        for (int i = 0; i < s.length(); i++) { int c = s.charAt(i) - FIRST; if (c < 0 || c >= COUNT) c = '?' - FIRST; w += f.advance[c]; }
        return w * sc;
    }

    public float text(String s, float x, float y, float size, int argb) {
        if (s == null) return 0;
        Face f = face;
        float sc = size / f.bake;
        if (trace != null) { trace.words.add(new Trace.Words(trace.from, s, x, y, width(s, size), size, (argb >>> 24) / 255f * alpha)); trace.letters = true; }
        try (MemoryStack st = MemoryStack.stackPush()) {
            STBTTAlignedQuad q = STBTTAlignedQuad.malloc(st);
            float[] px = {0}, py = {0};
            for (int i = 0; i < s.length(); i++) {
                int c = s.charAt(i);
                if (c < FIRST || c >= FIRST + COUNT) c = '?';
                stbtt_GetBakedQuad(f.chars, f.tw, f.th, c - FIRST, px, py, q, true);
                float x0 = x + q.x0() * sc, y0 = y + (q.y0() + f.baseline) * sc, x1 = x + q.x1() * sc, y1 = y + (q.y1() + f.baseline) * sc;
                if (x1 > x0) quad(f.texture, new float[]{x0, y0, x1, y0, x1, y1, x0, y1}, new float[]{q.s0(), q.t0(), q.s1(), q.t0(), q.s1(), q.t1(), q.s0(), q.t1()}, argb, 1);
            }
            return px[0] * sc;
        } finally { if (trace != null) trace.letters = false; }
    }

    /** Text with a one-pixel soft shadow under it. */
    public float shadow(String s, float x, float y, float size, int argb) {
        text(s, x + 1, y + 1, size, (Math.min(255, ((argb >>> 24) & 255)) * 3 / 4) << 24);
        return text(s, x, y, size, argb);
    }

    public void centered(String s, float cx, float y, float size, int argb) { shadow(s, cx - width(s, size) / 2, y, size, argb); }

    /** Centred text whose shadow fades with it (a plain shadow is always solid black, which shows before its text does). */
    public void centeredFade(String s, float cx, float y, float size, int argb) {
        float x = cx - width(s, size) / 2;
        int a = argb >>> 24;
        if (a == 0) return;
        text(s, x + 1, y + 1, size, (a * 7 / 8) << 24);
        text(s, x, y, size, argb);
    }

    /** Word-wrapped text; returns the height used. */
    public float wrap(String s, float x, float y, float maxW, float size, int argb) {
        float lh = size * 1.3f, cy = y;
        for (String para : s.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                String trial = line.length() == 0 ? word : line + " " + word;
                if (width(trial, size) > maxW && line.length() > 0) { shadow(line.toString(), x, cy, size, argb); cy += lh; line = new StringBuilder(word); }
                else line = new StringBuilder(trial);
            }
            shadow(line.toString(), x, cy, size, argb);
            cy += lh;
        }
        return cy - y;
    }

    /** One of the provided icons, fitted (aspect kept) into a size x size box. */
    public void img(String name, float x, float y, float size, int argb) {
        Atlas.Sprite sp = atlas.get(name);
        if (sp == null) return;
        float sc = size / Math.max(sp.w(), sp.h()), dw = sp.w() * sc, dh = sp.h() * sc;
        rectTex(atlas.texture, x + (size - dw) / 2, y + (size - dh) / 2, dw, dh, sp.u0(), sp.v0(), sp.u1(), sp.v1(), argb);
    }

    /** One of the provided icons fitted (aspect kept) into a w x h box, centred in it: icons of any shape share one footprint. */
    public void imgFit(String name, float x, float y, float w, float h, int argb) {
        Atlas.Sprite sp = atlas.get(name);
        if (sp == null) return;
        float sc = Math.min(w / sp.w(), h / sp.h()), dw = sp.w() * sc, dh = sp.h() * sc;
        rectTex(atlas.texture, x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, sp.u0(), sp.v0(), sp.u1(), sp.v1(), argb);
    }

    /** Plain text with no shadow, centred on a point (the flat style). */
    public void flatCentered(String s, float cx, float y, float size, int argb) { text(s, cx - width(s, size) / 2, y, size, argb); }

    // ------------------------------------------------------------------ the mouse
    /** This frame's click is the second of a double click. */
    public boolean doubleClick;

    public boolean hover(float x, float y, float w, float h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    /** Not the big click-anywhere ones, just things you'd point at. */
    private void over(float x, float y, float w, float h) { if (w * h < 200000 && hover(x, y, w, h)) hot = java.util.Objects.hash(Math.round(x), Math.round(y), Math.round(w)) | 1; }
    /** Whether a left click landed here this frame (and takes it). */
    public boolean clicked(float x, float y, float w, float h) {
        over(x, y, w, h);
        if (spots != null) spots.add(new float[]{x, y, w, h, 1});
        if (click && !consumed && hover(x, y, w, h)) { consumed = hit = true; return true; }
        return false;
    }
    public boolean rclicked(float x, float y, float w, float h) {
        if (rclick && !consumed && hover(x, y, w, h)) { consumed = hit = true; return true; }
        return false;
    }

    /** A flat button (Style.button). */
    public boolean button(String label, float x, float y, float w, float h, boolean enabled) { return Style.button(this, label, x, y, w, h, enabled); }

    public void free() { for (Face f : new java.util.LinkedHashSet<>(java.util.List.of(body, money, splash, mission, prompt, menu, menuHover, location, notes, dialogue, notify, ammo, legal, credits))) f.chars.free(); }
}
