package rpg.ui;

import astratto.skaletech.Beat;
import astratto.skaletech.Reel;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

/**
 * The loading screen, on SKALETECH: the city's crews one at a time over coloured panels, the back drifting like a
 * camera through space while the figure slides against it on its own plane, slides handing over with fades and the
 * odd shutter flash. Tips along the bottom, a thin line for how far the load's got, a spinner that never stops.
 *
 * The load runs on this same thread, so the loader calls {@link #pump} between its steps; a pump draws a frame if
 * one's due. Everything moves off the wall clock, so a slow step shows as a skip, never a slow-motion stall. The
 * pictures decode on a worker while the first frames show; each goes to the GPU the first time it's wanted and comes
 * off it in {@link #free}.
 */
public final class LoadingScreen {
    /** The pictures, as tools/skaletech-sync.py lists them in reel.json: add art to the queue, run it, done. */
    /** Each background's panel corners (tl, tr, br, bl as fractions of the picture), from reel.json. */
    static final java.util.Map<String, float[]> PANELS = new java.util.HashMap<>();
    static final String[] BACKS, FRONTS;
    static {
        String[][] r = index();
        BACKS = r[0]; FRONTS = r[1];
    }
    private static String[][] index() {
        try (var in = LoadingScreen.class.getResourceAsStream("/ui/skaletech/reel.json")) {
            if (in == null) throw new IllegalStateException("ui/skaletech/reel.json is missing: run tools/skaletech-sync.py");
            var m = astratto.util.Json.parseObject(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            if (m.get("panels") instanceof java.util.Map<?, ?> pm) for (var e : pm.entrySet()) {
                var l = (java.util.List<?>) e.getValue();
                float[] c = new float[8];
                for (int i = 0; i < 8; i++) c[i] = ((Number) l.get(i)).floatValue();
                PANELS.put(String.valueOf(e.getKey()), c);
            }
            return new String[][]{names(m.get("backs")), names(m.get("fronts"))};
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    private static String[] names(Object o) { return ((java.util.List<?>) o).stream().map(String::valueOf).toArray(String[]::new); }
    /** How many figures the reel has (checks). */
    public static int figures() { return FRONTS.length; }
    public static int panels() { return BACKS.length; }
    /** Pictures that never decoded (checks). */
    public int missing() {
        int n = 0;
        for (var group : java.util.List.of(backImg, frontImg)) for (var f : group) if (f.join() == null) n++;
        return n;
    }
    /** How many lines a tip takes on the panel (checks). */
    public int tipLines(String tip) {
        float ts = BH * 0.088f, room = BW - (20 + ui.width(ui.mission, "TIP", ts * 0.78f) + ts * 1.1f) - 20, x = 0;
        int lines = 1;
        Ui2D.Face was = ui.use(ui.body);
        try {
            for (String word : tip.split(" ")) {
                float w = ui.width(ui.body, word + " ", ts);
                if (x + w > room) { lines++; x = 0; }
                x += w;
            }
        } finally { ui.use(was); }
        return lines;
    }
    private static final long FRAME = 1_000_000_000L / 60;
    private long deadline;
    private int frames, late;
    private long worst;
    private String worstStage = "";
    private boolean reducedMotion;
    private double lastProgress;

    private final Ui2D ui;
    private final Reel reel;
    private final String[] tips;
    private long started = System.nanoTime();
    private final int[][] backSize = new int[BACKS.length][], frontSize = new int[FRONTS.length][];
    private final int[] backTex = new int[BACKS.length], frontTex = new int[FRONTS.length];
    /** A decoded picture, packed to RGBA bytes off the main thread, waiting for the GPU. */
    record Pic(int w, int h, ByteBuffer rgba, boolean bright) {}
    private final CompletableFuture<Pic>[] backImg, frontImg;
    private long lastPump;
    private double closeAt = -1;
    private float progress, shown;
    private String stage = "";

    @SuppressWarnings("unchecked")
    public LoadingScreen(Ui2D ui, String[] tips, long seed, Beat beat) {
        this.ui = ui;
        // shuffled, or every short load shows the same damn tip
        var deck = new java.util.ArrayList<>(java.util.List.of(tips));
        java.util.Collections.shuffle(deck, new java.util.Random(seed));
        this.tips = deck.toArray(String[]::new);
        this.reel = new Reel(BACKS.length, FRONTS.length, seed, beat);
        backImg = new CompletableFuture[BACKS.length];
        frontImg = new CompletableFuture[FRONTS.length];
        // the first slide's pair decode first, so the opening frame never waits on the other nine
        Reel.Slide first = firstSlide();
        backImg[first.back()] = decode("back/" + BACKS[first.back()]);
        frontImg[first.front()] = decode("front/" + FRONTS[first.front()]);
        for (int i = 0; i < BACKS.length; i++) if (backImg[i] == null) backImg[i] = decode("back/" + BACKS[i]);
        for (int i = 0; i < FRONTS.length; i++) if (frontImg[i] == null) frontImg[i] = decode("front/" + FRONTS[i]);
    }

    private Reel.Slide firstSlide() {
        reel.frame(0, 16, 9, fill(BACKS.length), fill(FRONTS.length), 0.9f);
        return reel.slide(0);
    }
    private static int[][] fill(int n) { int[][] a = new int[n][]; for (int i = 0; i < n; i++) a[i] = new int[]{16, 9}; return a; }

    /** How bright a colour looks (0-1): white words on a lime wall can't be read for shit. */
    private static float light(int rgb) {
        float sum = 0; float[] w = {0.2126f, 0.7152f, 0.0722f};
        for (int i = 0; i < 3; i++) { float v = (rgb >> 16 - i * 8 & 255) / 255f; sum += w[i] * (v <= 0.04045f ? v / 12.92f : (float) Math.pow((v + 0.055f) / 1.055f, 2.4)); }
        return sum;
    }
    private static CompletableFuture<Pic> decode(String name) {
        return CompletableFuture.supplyAsync(() -> {
            try (var in = LoadingScreen.class.getResourceAsStream("/ui/skaletech/" + name + ".png")) {
                BufferedImage b = in == null ? null : javax.imageio.ImageIO.read(in);
                if (b == null) return null;
                ByteBuffer rgba = org.lwjgl.system.MemoryUtil.memAlloc(b.getWidth() * b.getHeight() * 4);
                int[] row = new int[b.getWidth()];
                for (int y = 0; y < b.getHeight(); y++) {
                    b.getRGB(0, y, row.length, 1, row, 0, row.length);
                    for (int c : row) rgba.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
                }
                rgba.flip();
                return new Pic(b.getWidth(), b.getHeight(), rgba, light(b.getRGB(b.getWidth() / 2, b.getHeight() / 2)) > 0.55f);
            } catch (java.io.IOException e) { return null; }
        });
    }

    // Upload one layer per menu frame, prioritising the opening pair.
    public void prime() {
        Reel.Slide first = reel.slide(0);
        if (backTex[first.back()] == 0 && tex(backImg, backTex, first.back(), false) != 0) return;
        if (frontTex[first.front()] == 0 && tex(frontImg, frontTex, first.front(), true) != 0) return;
        for (int i = 0; i < backTex.length; i++) if (backTex[i] == 0 && tex(backImg, backTex, i, false) != 0) return;
        for (int i = 0; i < frontTex.length; i++) if (frontTex[i] == 0 && tex(frontImg, frontTex, i, true) != 0) return;
    }

    public boolean openingReady() {
        var first = reel.slide(0);
        return backImg[first.back()].isDone() && frontImg[first.front()].isDone();
    }

    public void start(boolean reducedMotion) {
        this.reducedMotion = reducedMotion;
        deadline = started = System.nanoTime();
        lastPump = 0;
    }

    /** What the load is doing now (a word or two) and how far along it is, 0-1. */
    public void stage(String what, float done) { if (what != null) stage = what; progress = Math.max(progress, Math.min(1, done)); }

    /** Draws and shows a frame if one's due. Call it between the load's steps; it's cheap when not due. */
    public boolean pump(rpg.render.Gfx gfx, astratto.platform.Window win) {
        long now = System.nanoTime();
        if (now < deadline) return false;
        // Advance a fixed cadence. A late frame must not move every future deadline.
        deadline = now + FRAME - (now - deadline) % FRAME;
        if (lastPump != 0) {
            long gap = now - lastPump;
            if (gap > worst) { worst = gap; worstStage = stage; }
            if (gap > 50_000_000L) late++;
            if (gap > 90_000_000L && Boolean.getBoolean("load.trace"))
                System.out.printf("[Load] %.0f ms gap at %s %.1f%%%n", gap / 1e6, stage, progress * 100);
        }
        frames++;
        lastPump = now;
        win.poll();
        ui.begin(gfx.cmd);
        draw(win.width, win.height);
        ui.end();
        gfx.frame(win.width, win.height);
        win.swap();
        return true;
    }

    /** One frame of the screen at the current second. */
    public void draw(float w, float h) { draw(w, h, (System.nanoTime() - started) / 1e9); }
    /** Waits for every picture to decode (checks and screenshots; play never waits). */
    public void ready() { for (var f : backImg) f.join(); for (var f : frontImg) f.join(); }
    /** The slide showing at second t, for checks. */
    public Reel.Slide slideAt(double t) { return reel.slide(reel.frame(t, 1600, 900, fill(BACKS.length), fill(FRONTS.length), 0.92f).slide()); }
    /** One frame of the screen at second t of the show. */
    public void draw(float w, float h, double t) {
        ui.rect(0, 0, w, h, 0xFF05060A);
        // sizes stand in until a picture's decoded; a layer whose picture isn't ready is skipped for that frame
        for (int i = 0; i < BACKS.length; i++) size(backImg[i], backSize, i, 1672, 941);
        for (int i = 0; i < FRONTS.length; i++) size(frontImg[i], frontSize, i, 1086, 1448);
        Reel.Frame f = reel.frame(t, w, h, backSize, frontSize, 0.92f);
        Reel.Slide now = reel.slide(f.slide());
        // the words dip out across each cut and come back with the new slide, on the side its figure isn't
        // (in: only once the outgoing figure is gone from that side; out: a half second before the cut)
        double into = t - now.start(), left = now.start() + now.seconds() - t;
        float footA = (float) Math.max(0, Math.min(1, Math.min((into - 0.6) / 0.5, (left - 0.05) / 0.45)));
        float blockA = t < 1 ? (float) Math.min(1, t / 0.6) : footA;
        Reel.Layer ownBack = null;
        for (Reel.Layer l : f.layers()) if (!l.front()) ownBack = l;
        boolean blockDone = false;
        for (Reel.Layer l : f.layers()) {
            if (l.front() && !blockDone) { blockDone = true; if (ownBack != null) block(ownBack, now, f.slide(), blockA); }
            int tex = l.front() ? tex(frontImg, frontTex, l.image(), true) : tex(backImg, backTex, l.image(), false);
            if (tex == 0) continue;
            int a = Math.round(255 * Math.max(0, Math.min(1, l.alpha())));
            if (a == 0) continue;
            float[] uv = {0, 0, 1, 0, 1, 1, 0, 1};
            if (l.front()) {
                // its shadow thrown on the panel behind: the figure reads as standing off the wall, not pasted on it
                float[] c = l.corners().clone();
                float dx = w * 0.012f, dy = h * 0.008f;
                for (int i = 0; i < 8; i += 2) { c[i] += dx; c[i + 1] += dy; }
                // (falls off faster than the figure: a half-faded figure mustn't show its shadow through itself)
                int sa = Math.round(110 * (a / 255f) * (a / 255f) * (a / 255f));
                if (sa > 0) ui.quad(tex, c, uv, sa << 24, 0);
            }
            ui.quad(tex, l.corners(), uv, a << 24 | 0xFFFFFF, 0);
        }
        if (!blockDone && ownBack != null) block(ownBack, now, f.slide(), blockA);
        if (!reducedMotion) sheen(w, h, t, now);
        vignette(w, h);
        if (f.black() > 0) ui.rect(0, 0, w, h, Math.round(255 * Math.min(1, f.black())) << 24);
        if (!reducedMotion && f.flash() > 0) ui.rect(0, 0, w, h, Math.round(235 * Math.min(1, f.flash())) << 24 | 0xFFF6EC);
        foot(w, h, t);
        if (closeAt >= 0) ui.rect(0, 0, w, h, Math.round(255 * (float) Math.max(0, Math.min(1, (t - closeAt) / 0.35))) << 24);
    }

    /** The load's done: the screen sinks to black over the next third of a second. */
    public void close() { closeAt = (System.nanoTime() - started) / 1e9; }

    private void size(CompletableFuture<Pic> img, int[][] known, int i, int dw, int dh) {
        if (known[i] == null) known[i] = new int[]{dw, dh};
        Pic p = img.getNow(null);
        if (p != null) { known[i][0] = p.w(); known[i][1] = p.h(); }
    }
    private int tex(CompletableFuture<Pic>[] img, int[] texs, int i, boolean alpha) {
        if (texs[i] != 0) return texs[i];
        Pic p = img[i].getNow(null);
        if (p == null || p.rgba() == null) return 0;
        int id = ui.texture(p.w(), p.h(), p.rgba());
        if (id != 0) {
            img[i] = CompletableFuture.completedFuture(new Pic(p.w(), p.h(), null, p.bright()));
            org.lwjgl.system.MemoryUtil.memFree(p.rgba());
            texs[i] = id;
        }
        return id;
    }

    /** Edges sunk into the dark, the foot deepest where the words sit. */
    private void vignette(float w, float h) {
        int steps = 48;
        for (int i = 0; i < steps; i++) {
            float k = 1 - i / (float) steps;
            int a = Math.round(150 * k * k);
            float bh = h * 0.34f / steps;
            ui.rect(0, h - (i + 1) * bh, w, bh, a << 24);
            float sw = w * 0.1f / steps;
            int e = Math.round(90 * k * k) << 24;
            ui.rect(i * sw, 0, sw, h, e);
            ui.rect(w - (i + 1) * sw, 0, sw, h, e);
            ui.rect(0, i * h * 0.08f / steps, w, h * 0.08f / steps, Math.round(80 * k * k) << 24);
        }
    }

    /** A soft band of light crossing the panel once a slide, slow, the way light slides over glass. */
    private void sheen(float w, float h, double t, Reel.Slide s) {
        float k = (float) ((t - s.start()) / s.seconds());
        float cx = -0.3f * w + k * 1.6f * w, band = w * 0.16f;
        int steps = 16;
        for (int i = 0; i < steps; i++) {
            float u = (i + 0.5f) / steps * 2 - 1, a = 0.055f * (1 - u * u);
            float x0 = cx + u * band, x1 = x0 + band * 2f / steps, lean = h * 0.35f;
            ui.quad(0, new float[]{x0 + lean, 0, x1 + lean, 0, x1 - lean, h, x0 - lean, h}, new float[]{0, 0, 1, 0, 1, 1, 0, 1}, Math.round(255 * a) << 24 | 0xFFFFFF, 0);
        }
    }

    // ------------------------------------------------------------------ the block printed on the panel
    private static final int BW = 1400, BH = 600;
    private int blockTex, blockTip = -1;

    /**
     * The wordmark, a rule, the city's name and the slide's tip, laid on the panel itself: drawn flat into a texture
     * once a slide, then warped onto the open half of that slide's panel through the background's own transform - so
     * it tilts with the panel, rides the camera's drift with it, and never strays off the panel's edge or onto the
     * figure, whatever the art's shape. The panel's corners come from reel.json (measured off the art by the sync tool).
     */
    private void block(Reel.Layer back, Reel.Slide s, int slide, float alpha) {
        int a = Math.round(255 * Math.max(0, Math.min(1, alpha)));
        if (a < 6) return;
        float[] p = PANELS.get(BACKS[s.back()]);
        if (p == null) return;
        int tip = slide % tips.length;
        if (blockTex == 0) blockTex = ui.targetTexture(BW, BH);
        Pic wall = backImg[s.back()].getNow(null);
        boolean bright = wall != null && wall.bright();
        int key = tip * 2 + (bright ? 1 : 0);
        if (blockTip != key) { paintBlock(tips[tip], bright); blockTip = key; }
        // the open half, in the panel's own coordinates (0-1 across, 0-1 down), kept off the edges and the middle
        float s0 = s.side() > 0 ? 0.09f : 0.52f, s1 = s0 + 0.4f;
        float[] c0 = onPanel(back, p, s0, 0.5f), c1 = onPanel(back, p, s1, 0.5f);
        float wide = (float) Math.hypot(c1[0] - c0[0], c1[1] - c0[1]);
        float[] top0 = onPanel(back, p, s0, 0), bot0 = onPanel(back, p, s0, 1);
        float tall = (float) Math.hypot(bot0[0] - top0[0], bot0[1] - top0[1]);
        float span = wide * BH / BW / Math.max(1, tall), t0 = 0.47f - span / 2, t1 = t0 + span;
        float[] tl = onPanel(back, p, s0, t0), tr = onPanel(back, p, s1, t0), br = onPanel(back, p, s1, t1), bl = onPanel(back, p, s0, t1);
        ui.warp(blockTex, new float[]{tl[0], tl[1], tr[0], tr[1], br[0], br[1], bl[0], bl[1]}, a << 24 | 0xFFFFFF, 6, true);
    }

    /** A point on the panel (u across, v down, in the panel's own corners) to the screen, through the back layer's quad. */
    private static float[] onPanel(Reel.Layer back, float[] p, float u, float v) {
        // the panel's corners are fractions of the picture; bilinear across them, then across the layer's screen quad
        float px = lerp2(p[0], p[2], p[4], p[6], u, v), py = lerp2(p[1], p[3], p[5], p[7], u, v);
        float[] c = back.corners();
        return new float[]{lerp2(c[0], c[2], c[4], c[6], px, py), lerp2(c[1], c[3], c[5], c[7], px, py)};
    }
    private static float lerp2(float tl, float tr, float br, float bl, float u, float v) {
        float top = tl + (tr - tl) * u, bot = bl + (br - bl) * u;
        return top + (bot - top) * v;
    }

    /** The block, flat, into its texture. */
    private void paintBlock(String tip, boolean bright) {
        int ink = bright ? 0xFF15121A : 0xFFF4F4F2, second = bright ? 0xFFFFFFFF : 0xFFF2C14E, mark = bright ? 0xFF15121A : 0xFFF2C14E;
        ui.beginTarget(blockTex, 0x00000000);
        float size = BH * 0.27f;
        float unit = (ui.width(ui.splash, "DARK", 100) + 32 + ui.width(ui.splash, "PROJECT", 100)) / 100;
        size = Math.min(size, BW * 0.94f / unit);
        float dw = ui.width(ui.splash, "DARK", size), gap = size * 0.32f, x = 14, y = 10;
        for (int i = 3; i >= 1; i--) {
            int sa = Math.round(255 * (bright ? 0.75f : 0.2f) / i);
            if (!bright) ui.text(ui.splash, "DARK", x + i * 3, y + i * 4, size, sa << 24);
            ui.text(ui.splash, "PROJECT", x + dw + gap + i * 3, y + i * 4, size, sa << 24);
        }
        ui.text(ui.splash, "DARK", x, y, size, ink);
        ui.text(ui.splash, "PROJECT", x + dw + gap, y, size, second);
        float ry = y + size * 1.1f, rw = BW * 0.2f, rh = Math.max(5, size * 0.055f);
        ui.rect(x + 6, ry, rw, rh, mark);
        float cs = size * 0.26f;
        spaced("PARADISO", x + 6 + rw + size * 0.25f, ry + rh / 2 - cs * 0.6f, cs, cs * 0.34f, ink);
        // the tip: a gold tag, then the line itself, wrapped to the block
        float ts = BH * 0.088f, ty = ry + size * 0.6f, tag = ui.width(ui.mission, "TIP", ts * 0.78f);
        ui.rect(x + 6, ty + ts * 0.08f, tag + ts * 0.6f, ts * 1.04f, mark);
        ui.text(ui.mission, "TIP", x + 6 + ts * 0.3f, ty + ts * 0.16f, ts * 0.78f, bright ? 0xFFFFFFFF : 0xFF15121A);
        Ui2D.Face was = ui.use(ui.body);
        try { ui.wrap(tip, x + 6 + tag + ts * 1.1f, ty, BW - (x + 6 + tag + ts * 1.1f) - 20, ts, ink); } finally { ui.use(was); }
        ui.endTarget(blockTex);
    }

    /** Letter-spaced caps. */
    private void spaced(String s, float x, float y, float size, float track, int argb) {
        for (int i = 0; i < s.length(); i++) { String c = s.substring(i, i + 1); ui.text(ui.mission, c, x, y, size, argb); x += ui.width(ui.mission, c, size) + track; }
    }

    /** The spinner fixed in the bottom-right corner, and the progress line along the foot. */
    private void foot(float w, float h, double t) {
        float size = Math.max(18, h / 44f), pad = w * 0.04f;
        // the spinner never moves and never stops: it's the one thing that says the game hasn't hung
        float cx = w - pad - size * 0.6f, cy = h - h * 0.07f;
        double spin = t * 4.2;
        ui.ring(cx, cy, size * 0.62f, size * 0.14f, 0x40FFFFFF);
        ui.sector(cx, cy, size * 0.48f, size * 0.76f, spin, spin + 1.9, 0xFFF2C14E);
        String word = stage.isEmpty() ? "LOADING" : stage.toUpperCase(java.util.Locale.ROOT);
        float ws = size * 0.66f, ww = ui.width(ui.mission, word, ws);
        ui.text(ui.mission, word, cx - size * 1.25f - ww + 1, cy - ws * 0.55f + 1, ws, 0x90000000);
        ui.text(ui.mission, word, cx - size * 1.25f - ww, cy - ws * 0.55f, ws, 0xE6F4F4F2);
        // the progress line, eased so it glides rather than jumps between steps
        shown += (progress - shown) * (1 - (float) Math.exp(-12 * Math.max(0, t - lastProgress)));
        lastProgress = t;
        float lh = Math.max(3, h / 300f);
        ui.rect(0, h - lh, w, lh, 0x30FFFFFF);
        ui.rect(0, h - lh, w * shown, lh, 0xFFF2C14E);
    }

    /** Takes the pictures off the GPU. */
    public void free() {
        if (frames > 0) System.out.printf("[Load] reel %d frames, %.1f fps, %d over 50 ms, longest %.1f ms (%s)%n",
                frames, frames * 1e9 / (System.nanoTime() - started), late, worst / 1e6, worstStage);
        ui.release(blockTex); blockTex = 0; blockTip = -1;
        // the packed bytes nobody uploaded (a short load never reaches every slide) go back too
        for (var group : java.util.List.of(backImg, frontImg)) for (var fut : group) fut.thenAccept(p -> { if (p != null && p.rgba() != null) org.lwjgl.system.MemoryUtil.memFree(p.rgba()); });
        for (int i = 0; i < backTex.length; i++) { ui.release(backTex[i]); backTex[i] = 0; }
        for (int i = 0; i < frontTex.length; i++) { ui.release(frontTex[i]); frontTex[i] = 0; }
    }
}
