package astratto.skaletech;

/**
 * An ending card: the screen that lands when a run of play stops dead - a death, an arrest, a mission blown. It is a
 * timeline, nothing drawn here: given the seconds since it began, it says how hard the colour soaks in from the edges,
 * how far the letterbox has closed, where any side lights are in their flash, how far the title has come into register
 * and how much of the rule beneath it is drawn. The game draws those numbers in its own colours; the look of every
 * ending is one Scheme and one Timing.
 *
 * Two pulses drive the edges: a HEART (lub-dub, slowing as the card goes on: a death) and a WIGWAG (a light bar's
 * paired strobes, one side then the other: the police). Under reduced motion the pulses hold steady and nothing slides.
 */
public final class Ending {
    public enum Pulse { NONE, HEART, WIGWAG }

    /** The colours, all 0xRRGGBB: the title, its split ghost, the band behind it, the rule, the edge soak, the wash over the frame, the side lights. */
    public record Scheme(int face, int accent, int band, int rule, int edge, int wash, int light, int lightOff, int sub) {}

    /**
     * When things happen, in seconds from the start: the letterbox and the first soak close over `settle`; the title
     * comes in at `titleAt` over `titleIn`; the card holds to `end` and lets go over `fadeOut` (0: it never lets go on its
     * own - a death hands over when the game is ready).
     */
    public record Timing(float settle, float titleAt, float titleIn, float end, float fadeOut, Pulse pulse, float washMax, float edgeReach) {}

    /** One moment of the card, every value 0..1 unless said. */
    public record Frame(float letterbox, float edge, float edgeReach, float wash, float title, float split, float rule,
                        float sub, float left, float right, float out) {
        public boolean titled() { return title > 0; }
    }

    public final Scheme scheme;
    public final Timing timing;

    public Ending(Scheme scheme, Timing timing) { this.scheme = scheme; this.timing = timing; }

    /** Red: the blood going out of it. The fall under a closing letterbox, a heart slowing at the edges, then the word. */
    public static Ending death(float fall, float freeze) {
        return new Ending(new Scheme(0xF2E6E2, 0xB80F12, 0x3A0004, 0xC4161C, 0x6A0000, 0x1A0003, 0, 0, 0xD7A8A4),
                new Timing(fall, fall + freeze, 0.3f, 0, 0, Pulse.HEART, 0.38f, 0.32f));
    }

    /** Blue: the lights going round. The cuffs under a light bar's wig-wag, the frame going cold, then the word. */
    public static Ending arrest(float cuff, float hold) {
        return new Ending(new Scheme(0xEAF2FF, 0x3D7BFF, 0x020A1E, 0x5C95FF, 0x061633, 0x050C1C, 0x1E5BFF, 0xB01020, 0xA9C3F0),
                new Timing(0.9f, cuff * 0.55f, 0.3f, cuff + hold, 0.5f, Pulse.WIGWAG, 0.42f, 0.3f));
    }

    public Frame at(float t, boolean reduced) {
        Timing m = timing;
        float settle = ease(t / m.settle());
        float title = ease((t - m.titleAt()) / (reduced ? 0.4f : m.titleIn()));
        float out = m.end() <= 0 ? 1 : 1 - ease((t - m.end() + m.fadeOut()) / m.fadeOut());
        float left = 0, right = 0, edge, reach = m.edgeReach();
        switch (m.pulse()) {
            case HEART -> {
                float beat = reduced ? 0 : heart(t, 0.55f + t * 0.35f) * (1 - title * 0.7f);
                edge = 0.35f * settle + 0.3f * beat + 0.25f * title;
                reach += 0.08f * beat;
            }
            case WIGWAG -> {
                float cycle = (t % 0.9f) / 0.9f;
                left = reduced ? 0.4f : flashes(cycle, 0f);
                right = reduced ? 0.4f : flashes(cycle, 0.5f);
                edge = 0.45f * settle + 0.25f * title;
            }
            default -> edge = 0.4f * settle + 0.2f * title;
        }
        return new Frame((reduced ? 1 : settle) * out, edge * out, reach, m.washMax() * title * out, title * out,
                reduced ? 0 : 1 - title, ease((title - 0.25f) / 0.75f) * out, ease((title - 0.4f) / 0.6f) * out,
                left * settle * out, right * settle * out, out);
    }

    /** Whether the card is over (never, for one with no end of its own). */
    public boolean done(float t) { return timing.end() > 0 && t >= timing.end(); }

    /** A heartbeat at time t with a beat every period seconds: the sharp lub and the softer dub after it. */
    public static float heart(float t, float period) {
        float p = (t % period) / period;
        float lub = (float) Math.exp(-Math.pow((p - 0.05f) / 0.05f, 2)), dub = 0.6f * (float) Math.exp(-Math.pow((p - 0.22f) / 0.06f, 2));
        return Math.min(1, lub + dub);
    }

    /** A light bar's pair of strobes inside one cycle, starting at offset. */
    public static float flashes(float cycle, float offset) {
        float p = (cycle - offset + 1) % 1;
        float a = (float) Math.exp(-Math.pow((p - 0.06f) / 0.045f, 2)), b = (float) Math.exp(-Math.pow((p - 0.2f) / 0.045f, 2));
        return Math.min(1, a + b);
    }

    static float ease(float t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }
}
