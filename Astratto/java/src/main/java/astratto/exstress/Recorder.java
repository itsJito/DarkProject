package astratto.exstress;

import astratto.bridge.NativeRenderer;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.lwjgl.system.MemoryUtil;

/**
 * EXSTRESS: the dashcam. Films what the renderer already drew into memory, small, with facts pinned to every picture, and
 * writes one file a take when the take's cut. Call {@link #frame} after each drawn frame; it keeps one in {@link #step()}.
 * Long takes: once the memory's full, quiet stretches get spaced out evenly, further and further apart, while anything
 * within {@link #KEEP} seconds of a mark goes last. The facts are never thinned, only pictures.
 * Hoodie: the pictures live outside the Java heap, or the garbage collector chokes on them and we end up filming that.
 */
public final class Recorder implements AutoCloseable {
    public static final int W = 800, H = 450, MAGIC = 0x45585333;   // EXS3. EXS1 had no framing, EXS2 no movement; bump it when the layout changes, or old films turn to soup
    public static final double KEEP = 3;
    /** Something in the shot: what it is, what it's at, the speed it claims and the speed it really covered ground (-1: no idea). */
    public record Fact(String who, String doing, float claimed, float covered, float x, float z) {}
    private static final class Frame { double t; String note; List<Fact> facts; volatile boolean done; boolean blank; float framed = -1; String why = ""; byte[] thumb; ByteBuffer jpg; }

    private final NativeRenderer from; private final int w, h; private final File out; private final long budget;
    private final List<Frame> take = new ArrayList<>(); private final BlockingQueue<ByteBuffer> spare = new ArrayBlockingQueue<>(6);
    private final ExecutorService lab = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "exstress"); t.setDaemon(true); return t; });
    private final AtomicLong held = new AtomicLong(); private final ThreadLocal<ImageWriter> pen = ThreadLocal.withInitial(() -> ImageIO.getImageWritersByFormatName("jpeg").next());
    private String name, note = ""; private int tick, thinned, blanks; private long grabNs;

    /** @param out the one file every take ends up in; whatever was there before goes. @param megabytes the most the pictures may take up. */
    public Recorder(NativeRenderer from, int w, int h, File out, int megabytes) {
        this.from = from; this.w = w; this.h = h; this.out = out.getAbsoluteFile(); budget = (long) megabytes << 20;
        this.out.getParentFile().mkdirs(); this.out.delete();
    }
    public boolean rolling() { return name != null; }
    /** Pictures a second, picked per take by name. The game steps sixty, so it's 20 or 30: anything else comes out uneven. */
    public static final int SLOW = 20, FAST = 30;
    public java.util.function.ToIntFunction<String> rate = take -> SLOW;
    private int step = 60 / SLOW;
    /** One picture in this many frames, on the take that's rolling. */
    public int step() { return step; }
    /** This take at this rate, whatever the house rules say. */
    public void roll(String what, int fps) { roll(what); step = 60 / (fps >= FAST ? FAST : SLOW); }
    public void roll(String what) { cut(); name = what; step = 60 / (rate.applyAsInt(what) >= FAST ? FAST : SLOW); note = ""; tick = thinned = 0; grabNs = 0; while (spare.size() < 6) spare.add(MemoryUtil.memAlloc(w * h * 4)); }
    /** Pins a word to the next picture and keeps the seconds round it whole. */
    public void mark(String s) { if (rolling()) note += (note.isEmpty() ? "" : "; ") + s; }
    /** True if the frame just drawn is one to keep, so nobody gathers facts for nothing. */
    public boolean due() { return rolling() && tick % step == 0; }
    public void frame(double time, List<Fact> facts) { frame(time, facts, null); }
    /** @param shot AstrattoCam's opinion of the camera this was drawn from, or null: bad framing gets flagged in the review. */
    public void frame(double time, List<Fact> facts, astratto.cam.AstrattoCam.Shot shot) {
        if (!rolling() || tick++ % step != 0) return;
        long t0 = System.nanoTime(); Frame f = new Frame(); f.t = time; f.note = note; f.facts = facts; note = ""; if (shot != null) { f.framed = shot.score(); f.why = shot.why(); }
        try {
            ByteBuffer px = spare.take(); px.clear();
            if (!from.readPixels(0, 0, w, h, px)) { spare.add(px); throw new IllegalStateException("read back refused: " + from.lastError()); }
            take.add(f);
            lab.execute(() -> {
                try { byte[] b = squash(px, f); ByteBuffer m = MemoryUtil.memAlloc(b.length); m.put(b).flip(); f.jpg = m; held.addAndGet(b.length); }
                catch (IOException | RuntimeException e) { System.err.println("exstress dropped a picture: " + e); }
                finally { f.done = true; spare.add(px); }
            });
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        if (held.get() > budget) thin();
        grabNs += System.nanoTime() - t0;
    }
    /**
     * Drops whichever picture will be missed least until a quarter of the room's free: the one whose going leaves the shortest hole.
     * A hole next to a mark counts twenty times over, so the moment stays whole unless the rest is down to a picture every second.
     * Nothing ever vanishes completely, which the last version managed with the first seven seconds of a film.
     */
    private void thin() {
        double now = take.getLast().t; long enough = budget * 3 / 4; var marks = new TreeSet<Double>(); var on = new ArrayList<Frame>();
        for (Frame f : take) { if (!f.note.isEmpty()) marks.add(f.t); if (f.done && f.jpg != null) on.add(f); }
        int n = on.size(); if (n < 3) return; int[] l = new int[n], r = new int[n], v = new int[n]; for (int i = 0; i < n; i++) { l[i] = i - 1; r[i] = i + 1; }
        record Go(double cost, int i, int v) {} var q = new PriorityQueue<Go>(Comparator.comparingDouble(Go::cost));
        java.util.function.IntConsumer ask = i -> {
            Frame f = on.get(i); if (l[i] < 0 || r[i] >= n || f.t > now - 2 || !f.note.isEmpty()) return;
            Double m = marks.floor(f.t + KEEP); double hole = on.get(r[i]).t - on.get(l[i]).t; q.add(new Go(m != null && m > f.t - KEEP ? hole * 20 : hole, i, ++v[i]));
        };
        for (int i = 0; i < n; i++) ask.accept(i);
        for (Go g; held.get() > enough && (g = q.poll()) != null; ) { int i = g.i; if (g.v != v[i]) continue; drop(on.get(i)); thinned++; r[l[i]] = r[i]; l[r[i]] = l[i]; ask.accept(l[i]); ask.accept(r[i]); }
    }
    private void drop(Frame f) { if (f.jpg == null) return; held.addAndGet(-f.jpg.remaining()); MemoryUtil.memFree(f.jpg); f.jpg = null; }
    /** Ends the take and writes it. A run that gets killed only loses the take it was on. */
    public void cut() {
        if (!rolling()) return;
        String n = name; name = null; if (take.isEmpty()) return;
        try {
            for (Frame f : take) while (!f.done) Thread.sleep(1);
            long bytes = held.get(); int kept = 0; blanks = 0; for (Frame f : take) if (f.blank) blanks++;
            try (var o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(out, true), 1 << 20))) {
                o.writeInt(MAGIC); o.writeUTF(n); o.writeInt(take.size());
                byte[] was = null;
                for (Frame f : take) {
                    int moved = 0; if (was != null && f.thumb != null) for (int i = 0; i < was.length; i++) if (Math.abs((f.thumb[i] & 255) - (was[i] & 255)) > 2) moved++; if (was == null || f.thumb == null) moved = -1; was = f.thumb;
                    o.writeShort(moved); o.writeDouble(f.t); o.writeInt(f.jpg == null ? 0 : f.jpg.remaining()); o.writeBoolean(f.blank); o.writeFloat(f.framed); o.writeUTF(f.why); o.writeUTF(f.note); o.writeShort(f.facts.size());
                    for (Fact q : f.facts) { o.writeUTF(q.who); o.writeUTF(q.doing); o.writeFloat(q.claimed); o.writeFloat(q.covered); o.writeFloat(q.x); o.writeFloat(q.z); }
                }
                for (Frame f : take) if (f.jpg != null) { byte[] b = new byte[f.jpg.remaining()]; f.jpg.get(f.jpg.position(), b); o.write(b); kept++; }
            }
            System.out.printf("    (exstress) %s: %.1f s, %d pictures kept, %d thinned, %d blank, %d MB, %.1f ms a picture%n", n, take.getLast().t - take.getFirst().t, kept, thinned, blanks, bytes >> 20, grabNs / 1e6 / take.size());
        } catch (IOException e) { System.out.println("    (exstress) lost " + n + ": " + e); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        for (Frame f : take) drop(f); take.clear(); held.set(0);
    }
    /** How many pictures in the last take had bugger all in them: haze, sky, a wall against the lens, a black screen. */
    public int blanks() { return blanks; }
    /** Under this there's nothing to look at. */
    public static final double BLANK = 1;
    /** How much there is to see under the skyline. The sky always has clouds in it, so it doesn't get a vote. */
    public static double detail(BufferedImage im) {
        int bw = im.getWidth() / 100, bh = im.getHeight() / 56; double sum = 0;
        for (int y = 25; y < 56; y++) { int was = 0; for (int x = 0; x < 100; x++) { int s = 0, n = 0; for (int v = 0; v < bh; v += 2) for (int u = 0; u < bw; u += 2) { int c = im.getRGB(x * bw + u, y * bh + v); s += (c >> 16 & 255) + 2 * (c >> 8 & 255) + (c & 255); n += 4; } s = s * 16 / n; if (x > 0) sum += Math.abs(s - was) / 16.0; was = s; } }
        return sum / 3069;
    }
    @Override public void close() { cut(); lab.shutdown(); try { lab.awaitTermination(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } for (ByteBuffer b; (b = spare.poll()) != null; ) MemoryUtil.memFree(b); }

    /** Fifty by twenty-eight in grey: enough to tell whether anything moved without opening the picture again. */
    private static byte[] thumb(int[] im) {
        byte[] b = new byte[1400]; for (int y = 0; y < 28; y++) for (int x = 0; x < 50; x++) { int s = 0; for (int v = 0; v < 16; v++) for (int u = 0; u < 16; u++) { int c = im[(y * 16 + v) * W + x * 16 + u]; s += (c >> 16 & 255) + 2 * (c >> 8 & 255) + (c & 255); } b[y * 50 + x] = (byte) (s / 1024); }
        return b;
    }
    /** Shrinks it and turns it the right way up: the card hands it over arse first. */
    private byte[] squash(ByteBuffer px, Frame f) throws IOException {
        var im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); int[] to = ((DataBufferInt) im.getRaster().getDataBuffer()).getData();
        // Hoodie, this read six million bytes a picture one at a time and the whole game stood there waiting for it. A row at once now, same sums
        var in = px.duplicate().order(java.nio.ByteOrder.LITTLE_ENDIAN).clear().asIntBuffer(); int[] row = new int[w], r = new int[W], g = new int[W], b = new int[W], n = new int[W];
        for (int y = 0; y < H; y++) {
            int y0 = y * h / H, y1 = Math.max(y0 + 1, (y + 1) * h / H); Arrays.fill(r, 0); Arrays.fill(g, 0); Arrays.fill(b, 0); Arrays.fill(n, 0);
            for (int v = y0; v < y1; v++) {
                in.get((h - 1 - v) * w, row);
                for (int x = 0; x < W; x++) { int x0 = x * w / W, x1 = Math.max(x0 + 1, (x + 1) * w / W); for (int u = x0; u < x1; u++) { int c = row[u]; r[x] += c & 255; g[x] += c >> 8 & 255; b[x] += c >> 16 & 255; } n[x] += x1 - x0; }
            }
            for (int x = 0; x < W; x++) to[y * W + x] = r[x] / n[x] << 16 | g[x] / n[x] << 8 | b[x] / n[x];
        }
        f.blank = detail(im) < BLANK && f.facts.stream().noneMatch(q -> q.who().equals("@seen") && q.doing().equals("card")); f.thumb = thumb(to);
        ImageWriter j = pen.get(); var q = j.getDefaultWriteParam(); q.setCompressionMode(ImageWriteParam.MODE_EXPLICIT); q.setCompressionQuality(.85f);
        var o = new ByteArrayOutputStream(1 << 16); try (var s = new MemoryCacheImageOutputStream(o)) { j.setOutput(s); j.write(null, new IIOImage(im, null, null), q); } return o.toByteArray();
    }
}
