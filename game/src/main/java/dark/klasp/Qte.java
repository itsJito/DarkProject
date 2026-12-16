package dark.klasp;

import rpg.Rpg;

/**
 * Quick-time events. One at a time; while one is open, the KLASP positive key (F by default, whatever it is bound to) is
 * the QTE's and does nothing else. Every QTE defaults to that key. A QTE counts discrete presses (edges, never a held key):
 * each press adds to a meter that drains on its own, and the owner reads the meter against its threshold when the window
 * closes or as soon as it fills. Accessibility: the {@link #assist} setting scales every press (1 = as designed).
 */
public final class Qte {
    public enum Kind { MASH }

    public static final class Event {
        public final String id, prompt;
        public final Kind kind;
        public final double opened, closes;
        /** What one press adds, how fast the meter drains (per second), and where it succeeds. */
        public final float perPress, decay, threshold;
        public float meter;
        public int presses;
        /** Presses inside the last second (the HUD's rhythm cue and the owner's read of how hard they are trying). */
        public double[] recent = new double[16];
        public int recentAt;
        public boolean done, succeeded;
        Event(String id, String prompt, Kind kind, double opened, double closes, float perPress, float decay, float threshold) {
            this.id = id; this.prompt = prompt; this.kind = kind; this.opened = opened; this.closes = closes;
            this.perPress = perPress; this.decay = decay; this.threshold = threshold;
        }
        public float progress() { return Math.min(1, meter / threshold); }
        /** Presses per second over the last second. */
        public int rate(double now) { int n = 0; for (double t : recent) if (now - t < 1) n++; return n; }
    }

    private final Rpg g;
    public Event current;
    /** Accessibility multiplier on every press. */
    public float assist = 1;
    public long opened, won, lost;

    public Qte(Rpg g) { this.g = g; }

    public boolean active() { return current != null && !current.done; }

    /** Opens a mash window; replaces nothing if one is already open (returns the open one). */
    public Event mash(String id, String prompt, double seconds, float perPress, float decay, float threshold) {
        if (active()) return current;
        current = new Event(id, prompt, Kind.MASH, g.time, g.time + seconds, perPress, decay, threshold);
        java.util.Arrays.fill(current.recent, -99);
        opened++;
        return current;
    }

    /** A press of the QTE key (routed here by KLASP while a QTE is open). */
    public void press() {
        Event e = current;
        if (e == null || e.done) return;
        e.presses++;
        e.recent[e.recentAt++ % e.recent.length] = g.time;
        e.meter += e.perPress * assist;
        if (e.meter >= e.threshold) { e.done = true; e.succeeded = true; won++; }
    }

    public void update(float dt) {
        Event e = current;
        if (e == null || e.done) return;
        e.meter = Math.max(0, e.meter - e.decay * dt);
        if (g.time >= e.closes) { e.done = true; e.succeeded = e.meter >= e.threshold; if (e.succeeded) won++; else lost++; }
    }

    /** The owner takes the finished result and clears it. */
    public Event take(String id) {
        if (current == null || !current.id.equals(id) || !current.done) return null;
        Event e = current; current = null; return e;
    }
    /** Called off (the owner's sequence ended some other way). */
    public void cancel(String id) { if (current != null && current.id.equals(id)) current = null; }
}
