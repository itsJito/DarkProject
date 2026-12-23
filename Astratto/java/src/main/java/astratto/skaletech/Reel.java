package astratto.skaletech;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * SKALETECH's slideshow director: the loading screen (and anything else that wants a slow, hypnotic run of layered
 * stills). Each slide is a background layer and a foreground layer with their own independent moves - the back
 * creeping in, out, panning or pivoting like a camera drifting through space, the front sliding, settling or holding
 * against it at its own pace - and slides hand over with a fade, sometimes through a shutter flash or a held beat.
 *
 * Pure timing and geometry, no drawing: ask {@link #frame(double)} for where everything is at a given second and
 * paint the {@link Layer}s it hands back with whatever 2D drawer you've got. Wall-clock driven, so a loader that
 * stalls for half a second just skips ahead instead of slowing the whole show down. Cuts can be pinned to a
 * {@link Beat} so they land on the music.
 */
public final class Reel {

    /** How a slide comes in. */
    public enum Cut { FADE, FLASH, HOLD }

    /** One layer's pose: zoom (1 = just covers), offset as a fraction of the frame, and a perspective pivot (-1..1). */
    public record Pose(float scale, float x, float y, float pivot) {
        Pose lerp(Pose o, float k) { return new Pose(scale + (o.scale - scale) * k, x + (o.x - x) * k, y + (o.y - y) * k, pivot + (o.pivot - pivot) * k); }
    }

    /** A layer's move across its slide, eased so it never lurches at either end. */
    public record Move(Pose from, Pose to) {
        public Pose at(float k) { return from.lerp(to, ease(k)); }
        static float ease(float k) { k = Math.max(0, Math.min(1, k)); return k * k * (3 - 2 * k) * 0.35f + k * 0.65f; }
    }

    /** One slide: which back and front image, how long it shows, how each moves, which side the front stands. */
    public record Slide(int back, int front, double start, double seconds, Move backMove, Move frontMove, Cut cut, int side) {}

    /** What to paint for one layer: image, its four corners (tl, tr, br, bl as x,y pairs), and alpha. */
    public record Layer(int image, boolean front, float[] corners, float alpha) {}

    /** Everything on screen at one moment, back to front, and the flash and black over it all. */
    public record Frame(List<Layer> layers, float flash, float black, int slide) {}

    private final List<Slide> slides = new ArrayList<>();
    private final int backs, fronts;
    private final SplittableRandom rng;
    private final Beat beat;
    /** Seconds of crossfade between slides, and the shutter's hold. */
    public float fade = 1.1f, shutter = 0.18f;
    private int lastFront = -1, lastBack = -1;

    public Reel(int backs, int fronts, long seed, Beat beat) {
        if (backs <= 0) throw new IllegalArgumentException("a reel needs at least one background");
        this.backs = backs; this.fronts = fronts; this.rng = new SplittableRandom(seed); this.beat = beat;
    }

    /** The slide showing at second t, made as the show reaches it (it runs as long as the load does). */
    Slide slideAt(double t) {
        while (slides.isEmpty() || last().start + last().seconds <= t) add();
        for (int i = slides.size() - 1; i >= 0; i--) if (slides.get(i).start <= t) return slides.get(i);
        return slides.get(0);
    }
    private Slide last() { return slides.get(slides.size() - 1); }

    private void add() {
        double start = slides.isEmpty() ? 0 : last().start + last().seconds;
        // six to eight seconds a slide, the cut snapped to the next beat when there's music to keep time with
        double len = 6 + rng.nextDouble() * 2;
        if (beat != null) {
            // Take a full musical phrase when it fits the shot. Snapping a random point
            // to a beat alone can land every subsequent change in the middle of a bar.
            double phrase = beat.period() * beat.phrase;
            double next = beat.offset + Math.ceil((start + 6 - beat.offset) / phrase - 1e-9) * phrase;
            len = next <= start + 8 ? next - start : beat.snap(start + len) - start;
        }
        int back = deal(backDeck, backs, lastBack), front = fronts == 0 ? -1 : deal(frontDeck, fronts, lastFront);
        lastBack = back; lastFront = front;
        int side = slides.size() % 2 == 0 ? 1 : -1;
        Cut cut = slides.isEmpty() ? Cut.FADE : switch (rng.nextInt(5)) { case 0 -> Cut.FLASH; case 1 -> Cut.HOLD; default -> Cut.FADE; };
        slides.add(new Slide(back, front, start, len, backMove(), frontMove(side), cut, side));
    }
    /**
     * The next off a shuffled deck: everyone shows once before anyone shows twice, and a fresh shuffle never opens
     * with the one that closed the last.
     */
    private int deal(java.util.ArrayDeque<Integer> deck, int n, int not) {
        if (n <= 1) return 0;
        if (deck.isEmpty()) {
            List<Integer> all = new ArrayList<>();
            for (int i = 0; i < n; i++) all.add(i);
            for (int i = n - 1; i > 0; i--) { int j = rng.nextInt(i + 1); Integer x = all.get(i); all.set(i, all.get(j)); all.set(j, x); }
            if (all.get(0) == not) { all.add(all.remove(0)); }
            deck.addAll(all);
        }
        return deck.poll();
    }
    private final java.util.ArrayDeque<Integer> backDeck = new java.util.ArrayDeque<>(), frontDeck = new java.util.ArrayDeque<>();

    /** The camera's drift: creep in, pull back (receding), pan one of four ways, or pivot as if turning in space. */
    private Move backMove() {
        float d = 0.035f;
        return switch (rng.nextInt(5)) {
            case 0 -> new Move(new Pose(1.04f, 0, 0, 0), new Pose(1.16f, 0, 0, 0));
            case 1 -> new Move(new Pose(1.18f, 0, 0, 0), new Pose(1.05f, 0, 0, 0));
            case 2 -> { float s = rng.nextBoolean() ? 1 : -1; yield new Move(new Pose(1.12f, -d * s, 0, 0), new Pose(1.12f, d * s, 0, 0)); }
            case 3 -> { float s = rng.nextBoolean() ? 1 : -1; yield new Move(new Pose(1.12f, 0, -d * s * 0.6f, 0), new Pose(1.12f, 0, d * s * 0.6f, 0)); }
            default -> { float s = rng.nextBoolean() ? 1 : -1; yield new Move(new Pose(1.14f, 0.01f * s, 0, -0.06f * s), new Pose(1.1f, -0.01f * s, 0, 0.06f * s)); }
        };
    }

    /** The front's own move, set against the back: a slow lateral slide, a settle in from scale, or a near-hold. */
    private Move frontMove(int side) {
        float home = 0.21f * side;
        return switch (rng.nextInt(3)) {
            case 0 -> new Move(new Pose(1f, home + 0.05f * side, 0.01f, 0), new Pose(1f, home - 0.02f * side, 0, 0));
            case 1 -> new Move(new Pose(1.07f, home, 0.02f, 0), new Pose(0.99f, home - 0.01f * side, 0, 0));
            default -> new Move(new Pose(1.01f, home + 0.012f * side, 0, 0), new Pose(1f, home - 0.008f * side, 0, 0));
        };
    }

    /**
     * Everything at second t for a w x h screen, with each image's own pixel size (backSize/frontSize, [w,h] per index).
     * The back covers the screen at any zoom; the front stands on the bottom edge, its height fronth of the screen's.
     */
    public Frame frame(double t, float w, float h, int[][] backSize, int[][] frontSize, float fronth) {
        Slide s = slideAt(t);
        int si = slides.indexOf(s);
        List<Layer> out = new ArrayList<>(4);
        float flash = 0, black = 0;
        double into = t - s.start;
        Slide prev = si > 0 ? slides.get(si - 1) : null;
        boolean cutting = prev != null && into < fade;
        // the backs first: the outgoing panel keeps drifting under the incoming one as it fades up
        if (cutting && s.cut == Cut.FADE) back(out, prev, (float) ((t - prev.start) / prev.seconds), w, h, backSize, 1);
        float backIn = prev == null ? (float) Math.min(1, t / 0.8) : s.cut == Cut.FADE ? (float) Math.min(1, into / fade) : 1;
        back(out, s, (float) (into / s.seconds), w, h, backSize, backIn);
        // then the figures, staged: the old one steps out early, the new one slides in once its panel has turned
        if (cutting && s.cut == Cut.FADE && frontSize != null) {
            float gone = (float) Math.min(1, into / (fade * 0.45));
            front(out, prev, (float) ((t - prev.start) / prev.seconds), w, h, frontSize, fronth, 1 - gone, -gone);
        }
        if (frontSize != null) {
            double delay = prev == null ? 0.35 : s.cut == Cut.FADE ? fade * 0.4 : 0.12;
            float enter = (float) Math.max(0, Math.min(1, (into - delay) / 0.85));
            front(out, s, (float) (into / s.seconds), w, h, frontSize, fronth, enter, 1 - Move.ease(enter));
        }
        if (cutting && s.cut == Cut.FLASH) flash = (float) Math.max(0, 1 - into / (shutter * 2.2));
        if (cutting && s.cut == Cut.HOLD) black = (float) Math.max(0, 1 - into / (fade * 0.8));
        // with music, the faintest lift of light on every beat, so the drift breathes with the track
        if (beat != null) flash = Math.max(flash, beat.pulse(t) * 0.04f);
        return new Frame(out, flash, black, si);
    }

    /** How far the show is from its nearest cut, in seconds (for anything that should dip out across one). */
    public double fromCut(double t) {
        Slide s = slideAt(t);
        return Math.min(t - s.start, s.start + s.seconds - t);
    }

    private void back(List<Layer> out, Slide s, float k, float w, float h, int[][] bs, float alpha) {
        Pose bp = s.backMove.at(k);
        int[] b = bs[s.back];
        float cover = Math.max(w / b[0], h / b[1]) * bp.scale();
        float bw = b[0] * cover, bh = b[1] * cover;
        float cx = w / 2 + bp.x() * w, cy = h / 2 + bp.y() * h;
        out.add(new Layer(s.back, false, quad(cx - bw / 2, cy - bh / 2, bw, bh, bp.pivot()), alpha));
    }

    /**
     * The figure on its plane. away: 1 = still off to its own side (coming in), -1 = drifting out toward the middle
     * (leaving), 0 = home. It stands on the bottom edge, fronth of the screen tall.
     */
    private void front(List<Layer> out, Slide s, float k, float w, float h, int[][] fs, float fronth, float alpha, float away) {
        if (s.front < 0 || alpha <= 0) return;
        Pose fp = s.frontMove.at(Math.min(1, k));
        int[] f = fs[s.front];
        float fh = h * fronth * fp.scale() * (1 - 0.03f * Math.abs(away)), fw = f[0] * fh / f[1];
        float fx = w / 2 + (fp.x() + 0.06f * away * s.side) * w - fw / 2, fy = h - fh + fp.y() * h + h * 0.02f;
        out.add(new Layer(s.front, true, quad(fx, fy, fw, fh, 0), alpha));
    }

    /** A rectangle with a perspective pivot: one vertical edge stretched, the other squeezed, as a turning camera sees a wall. */
    static float[] quad(float x, float y, float w, float h, float pivot) {
        float l = h * Math.max(0, -pivot) * 0.5f, r = h * Math.max(0, pivot) * 0.5f;
        return new float[]{x, y - l, x + w, y - r, x + w, y + h + r, x, y + h + l};
    }

    /** How many slides have been made so far (testing). */
    public int made() { return slides.size(); }
    public Slide slide(int i) { return slides.get(i); }
}
