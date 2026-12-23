package astratto.skaletech;

/**
 * A music track's beat grid, so SKALETECH's cuts land on the beat: tempo, where the first beat falls, and how many
 * beats make a phrase (cuts snap to phrase boundaries when that's close enough, else to the nearest beat after).
 * Give it the track's own numbers; it doesn't listen to the audio.
 */
public final class Beat {
    public final double bpm, offset;
    public final int phrase;

    public Beat(double bpm, double offset, int phrase) {
        if (bpm <= 0) throw new IllegalArgumentException("bpm must be positive");
        this.bpm = bpm; this.offset = offset; this.phrase = Math.max(1, phrase);
    }

    public double period() { return 60 / bpm; }

    /** The first beat at or after t - a phrase start if one falls within a beat and a half of it. */
    public double snap(double t) {
        double p = period();
        double n = Math.ceil((t - offset) / p - 1e-9);
        double beat = offset + n * p;
        double phr = offset + Math.ceil((t - offset) / (p * phrase) - 1e-9) * p * phrase;
        return phr - beat <= p * 1.5 ? phr : beat;
    }

    /** 1 right on a beat, falling to 0 a fifth of a beat after it: for a pulse that lands on the music. */
    public float pulse(double t) {
        double p = period(), since = ((t - offset) % p + p) % p;
        return (float) Math.max(0, 1 - since / (p * 0.2));
    }
}
