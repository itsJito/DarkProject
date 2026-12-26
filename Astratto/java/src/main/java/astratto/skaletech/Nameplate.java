package astratto.skaletech;

/** A little name card: slides in, rows drop in one after the other, one mark kicks when somethin' changes. Timing only, the game draws it. */
public final class Nameplate {
    private Nameplate() {}
    private static final float IN = .22f, STEP = .055f, ROW = .16f, KICK = .45f;
    /** 0 off the edge, 1 in place. */
    public static float open(float t, boolean calm) { return calm ? 1 : Ending.ease(t / IN); }
    public static float row(float t, int i, boolean calm) { return calm ? 1 : Ending.ease((t - .08f - i * STEP) / ROW); }
    /** 1 right when it changed, back to 0 in half a second. */
    public static float kick(double since, boolean calm) { return calm || since < 0 || since > KICK ? 0 : 1 - Ending.ease((float) since / KICK); }
}
