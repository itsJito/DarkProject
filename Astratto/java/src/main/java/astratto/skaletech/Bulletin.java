package astratto.skaletech;

/**
 * A radio bulletin: a card that keys up, types itself out while somebody talks, holds long enough to be read and drops
 * off. It is a timeline like the other cards, nothing drawn here: given the seconds since it began it says how far the
 * card has opened, whether the words may run yet, where the lamps are in their flash, how lively the carrier is and how
 * much of it is left. The game says how long the talking takes and draws the numbers in its own colours.
 */
public final class Bulletin {
    /** When things happen, in seconds: the card opens over `open`, the words start at `talkAt`, read time after them is `hold`, and it lets go over `close`. */
    public record Timing(float open, float talkAt, float hold, float close) {
        public static final Timing RADIO = new Timing(.14f, .18f, 1.1f, .18f);
        /** Same card, more time to read a longer one. */
        public Timing reading(int letters) { return new Timing(open, talkAt, hold + letters * .011f, close); }
    }
    /** One moment, every value 0..1 except talk (seconds into the speech, negative before it). */
    public record Frame(float open, float slide, float talk, float left, float right, float carrier, float remain, float out) {}

    public final Timing timing;
    public final float speech;
    public Bulletin(Timing timing, float speech) { this.timing = timing; this.speech = Math.max(0, speech); }

    public float length() { return timing.talkAt() + speech + timing.hold() + timing.close(); }
    public boolean done(float t) { return t >= length(); }
    /** Cut it short from here: how far to jump so that it's just letting go. */
    public float closing() { return length() - timing.close(); }

    public Frame at(float t, boolean reduced) {
        float in = Ending.ease(t / timing.open()), out = 1 - Ending.ease((t - closing()) / timing.close());
        float cycle = (t % .8f) / .8f;
        boolean talking = t >= timing.talkAt() && t < timing.talkAt() + speech;
        float lamps = talking ? 1 : .35f;
        return new Frame(in, reduced ? 0 : (1 - in) + (1 - out) * .6f, t - timing.talkAt(),
                reduced ? .5f : Ending.flashes(cycle, 0) * lamps, reduced ? .5f : Ending.flashes(cycle, .5f) * lamps,
                talking ? 1 : 0, Math.max(0, Math.min(1, 1 - t / closing())), out);
    }
}
