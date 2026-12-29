package rpg.interact;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.item.Items;
import rpg.objects.Container;
import rpg.objects.Door;
import rpg.skill.Skill;

/**
 * Lockpicking (gamefixes 0.0.1.1) - hidden sweet spots round a full circle, found by feel and held.
 *
 * <p>The pick is turned round the whole lock by the mouse. Somewhere on the 360 degrees is a hidden sweet spot; nearing
 * it the pick drags (it follows the hand ever more slowly - the resistance is the clue), and inside it the indicator turns
 * from white to pink and a progress ring fills for as long as the angle is held. Leaving the spot interrupts it: the
 * ring empties and the indicator is white again. A full ring sets that pin; a harder lock has more pins, each its own
 * hidden spot, before it opens.
 *
 * <ul>
 *   <li>sweet spot, degrees: Novice 26, Apprentice 19, Adept 14, Expert 10, Master 7 (x 0.85 + 0.5 x Thieving / 100)</li>
 *   <li>hold, seconds: 0.9, 1.1, 1.3, 1.5, 1.8</li>
 *   <li>pins: 1, 1, 2, 2, 3</li>
 *   <li>the drag begins 3.5 spot-widths out and grows toward the spot</li>
 * </ul>
 * A lockpick is a tool (dark.tools): it does not wear or break. Anyone else, and a game without a screen, works a lock
 * through by the same rules at a careful hand's pace ({@link #work}).
 */
public final class Lockpicking {
    private final Rpg g;
    public Lockpicking(Rpg g) { this.g = g; }

    // ------------------------------------------------------------------ the rules
    /** A lock's grade: its sweet spot's width (degrees), how long it must be held (s), and how many pins it has. */
    public enum Difficulty {
        NOVICE("Novice", 1, 26, 0.9f, 1), APPRENTICE("Apprentice", 2, 19, 1.1f, 1), ADEPT("Adept", 3, 14, 1.3f, 2), EXPERT("Expert", 4, 10, 1.5f, 2), MASTER("Master", 5, 7, 1.8f, 3);
        public final String title; public final int rank, pins; public final float width, hold;
        Difficulty(String title, int rank, float width, float hold, int pins) { this.title = title; this.rank = rank; this.width = width; this.hold = hold; this.pins = pins; }
        /** A lock's grade from the Thieving level it was built against (its lock level). */
        public static Difficulty of(int lockLevel) {
            return lockLevel < 10 ? NOVICE : lockLevel < 25 ? APPRENTICE : lockLevel < 45 ? ADEPT : lockLevel < 70 ? EXPERT : MASTER;
        }
    }
    /** How far out of the spot the drag is felt (spot widths), the slowest the pick follows the hand in it (share), and the free follow rate (1/s). */
    public static final float DRAG_REACH = 3.5f, DRAG_MIN = 0.16f, FOLLOW = 22;
    /** How fast a ring that is let go empties (share a second). */
    public static final float DRAIN = 5;

    public static float width(Difficulty d, int skill) { return d.width * (0.85f + 0.5f * Math.min(100, skill) / 100f); }
    /** Shortest angle between two angles, degrees (-180..180). */
    public static float delta(float a, float b) { float d = (a - b) % 360; if (d > 180) d -= 360; if (d < -180) d += 360; return d; }

    // ------------------------------------------------------------------ an attempt
    /** One go at one lock: its hidden spots, where the pick is, the ring's progress and the pins set. */
    public static final class Attempt {
        public final Actor who;
        public final rpg.interact.WorldObject lock;
        public final Difficulty difficulty;
        public final int skill;
        public final float[] spots;
        public final float width;
        /** The pick's angle (degrees, 0 straight up, clockwise), the share of the hold done, and how near the spot it is (0 far .. 1 in it). */
        public float pick, progress, near;
        public boolean inSpot, open, over;
        public int pins;
        /** Times a pin's hold was broken off by leaving the spot. */
        public int interrupted;
        boolean tampered;
        public String outcome;
        /** Where a hand other than the pointer wants the pick (a stick, a scripted hand), degrees; NaN: the pointer. */
        public float aim = Float.NaN;
        Attempt(Actor who, rpg.interact.WorldObject lock, Difficulty d, int skill, float[] spots) {
            this.who = who; this.lock = lock; this.difficulty = d; this.skill = skill; this.spots = spots; this.width = Lockpicking.width(d, skill);
        }
        /** The spot of the pin being worked. */
        public float spot() { return spots[Math.min(pins, spots.length - 1)]; }
    }

    /** Whether something can be picked: a locked door or a locked container. */
    public static boolean locked(rpg.interact.WorldObject o) { return o instanceof Door d ? d.locked : o instanceof Container c && c.locked; }
    public static int lockLevel(rpg.interact.WorldObject o) { return o instanceof Door d ? d.lockLevel : o instanceof Container c ? c.lockLevel : 1; }

    /** Why this actor cannot set to work on a lock (null: they can). In the city a lockpick is a tool in the kit. */
    public static String refusal(Rpg g, Actor a) {
        if (g.city != null) return g.city.tools.refusal(a, dark.tools.Tools.Tool.LOCKPICK);
        return a.has(Items.LOCKPICK, 1) ? null : "Needs lockpick";
    }

    /** Sets to work on a lock: its hidden spots rolled for this attempt, apart from each other. */
    public Attempt begin(Actor a, rpg.interact.WorldObject lock) { return begin(a, lock, Difficulty.of(lockLevel(lock))); }
    /** An attempt at a given grade (a lock's own, or one set for it: a safe's dial, a gate's padlock). */
    public Attempt begin(Actor a, rpg.interact.WorldObject lock, Difficulty d) {
        int skill = a.skills.level(Skill.THIEVING);
        long seed = g.state.newRequestId();
        float[] spots = new float[d.pins];
        for (int i = 0; i < spots.length; i++) {
            float s;
            int tries = 0;
            do { s = (float) (g.roll(seed + i * 977L + tries, lock.id ^ a.id) * 360); tries++; }
            while (tries < 12 && i > 0 && Math.abs(delta(s, spots[i - 1])) < 60);
            spots[i] = s;
        }
        Attempt t = new Attempt(a, lock, d, skill, spots);
        // the pick goes in at the bottom of the keyway's turn, well away from the first spot's drag
        t.pick = spots[0] + 180;
        g.state.commit("LockpickBegun", a.id, lock.id, lock.jurisdiction(), 0, String.format("%s, %s lock", lock.name, d.title.toLowerCase()));
        return t;
    }

    /**
     * A moment of an attempt: the pick follows the hand toward an angle (dragging near the spot), and in the spot the
     * hold counts on. Returns what happened: null, or a word for it.
     */
    public String tick(Attempt t, float dt, float want) {
        if (t.over) return null;
        if (!locked(t.lock)) { t.over = true; t.outcome = "Already open"; return t.outcome; }
        if (!t.tampered) { t.tampered = true; tamper(t); }
        if (g.city != null && t.lock instanceof rpg.objects.StorageBox b) { t.who.yaw = (float) Math.atan2(t.who.x - b.x, t.who.z - b.z); g.city.storage.atLock(t.who, b); }
        float off = Math.abs(delta(t.pick, t.spot())), half = t.width / 2;
        // the drag: free far out, heavier the nearer the spot (the hand feels it before it sees it)
        float reach = half + t.width * DRAG_REACH;
        t.near = off <= half ? 1 : off >= reach ? 0 : 1 - (off - half) / (reach - half);
        float follow = FOLLOW * (1 - (1 - DRAG_MIN) * (float) Math.pow(t.near, 0.7));
        float d = delta(want, t.pick);
        t.pick = (t.pick + d * Math.min(1, follow * dt) + 360) % 360;
        off = Math.abs(delta(t.pick, t.spot()));
        boolean was = t.inSpot;
        t.inSpot = off <= half;
        if (t.inSpot) {
            t.progress = Math.min(1, t.progress + dt / t.difficulty.hold);
            if (t.progress >= 1) {
                t.pins++; t.progress = 0; t.inSpot = false;
                if (t.pins >= t.spots.length) { opened(t); return t.outcome; }
                if (g.sfx != null) g.sfx.play("lock", t.lock.x, t.lock.y, t.lock.z, 0.35f, 1.4f, 6);
                return (t.spots.length - t.pins) + " to go";
            }
        } else {
            if (was && t.progress > 0.05f) t.interrupted++;
            t.progress = Math.max(0, t.progress - DRAIN * dt);
        }
        return null;
    }

    /** The first touch of the pick: it is lock-breaking now (on someone else's lock, a crime as the law sees one). */
    private void tamper(Attempt t) {
        long owner = t.lock.owner;
        if (owner != 0 && owner != t.who.id && !(t.lock instanceof Container c && !c.isTheft(t.who))) {
            var ev = g.state.commit("LockTampered", t.who.id, t.lock.id, t.lock.jurisdiction(), 0, t.lock.name);
            g.law.crime(t.who, "LOCKPICKING", owner, 0, t.lock, ev.id());
        }
    }

    private void letGo(Attempt t) { if (g.city != null && t.lock instanceof rpg.objects.StorageBox) g.city.storage.letGo(t.who); }
    private void opened(Attempt t) {
        t.open = true; t.over = true; letGo(t);
        if (t.lock instanceof Door d) d.setLocked(g, false); else if (t.lock instanceof Container c) c.locked = false;
        g.state.commit("LockPicked", t.who.id, t.lock.id, t.lock.jurisdiction(), 0, String.format("%s (%s, %d pins, %d slips)", t.lock.name, t.difficulty.title.toLowerCase(), t.pins, t.interrupted));
        if (g.sfx != null) g.sfx.play("lock", t.lock.x, t.lock.y, t.lock.z, 0.7f);
        t.outcome = "Open";
    }

    /**
     * Someone sets to pick a lock (a door's, a container's): the player at the lock's own window, worked by their hands;
     * anyone else - and a game with no screen - works it through at once ({@link #work}).
     */
    public Result start(Actor a, rpg.interact.WorldObject lock) {
        if (!locked(lock)) return Result.no("Not locked");
        String why = refusal(g, a);
        if (why != null) return Result.no(why);
        Attempt t = begin(a, lock);
        if (a == g.player && g.ui != null) { g.ui.openLockpick(t); return Result.started(); }
        work(t);
        if (a == g.player) g.chat.say(t.open ? "You pick the lock." : t.outcome);
        return t.open ? Result.ok() : Result.no(t.outcome);
    }

    /** Gives an attempt up (the player stepped away, or let go of it). */
    public void abandon(Attempt t) { letGo(t); if (!t.over) { t.over = true; t.outcome = "Stopped"; } }

    // ------------------------------------------------------------------ hands that work by themselves
    /**
     * An attempt worked through without a player's hands: the pick swept round slowly until the drag is felt, then eased
     * toward where it is heaviest and held there - as a careful hand would. Returns the seconds it took.
     */
    public float work(Attempt t) {
        final float step = 1 / 30f;
        float time = 0, want = t.pick;
        int pin = -1;
        while (!t.over && time < 120) {
            if (t.pins != pin) { pin = t.pins; want = t.pick; }
            // sweeping: 140 degrees a second until the drag shows, then homing on the heaviest drag
            if (t.near <= 0) want += 140 * step;
            else {
                float probe = t.pick;
                float l = nearAt(t, probe - 2), r = nearAt(t, probe + 2);
                want = probe + (r > l ? 4 : r < l ? -4 : 0);
            }
            tick(t, step, want);
            time += step;
        }
        if (!t.over) abandon(t);
        return time;
    }
    private static float nearAt(Attempt t, float angle) {
        float off = Math.abs(delta(angle, t.spot())), half = t.width / 2, reach = half + t.width * DRAG_REACH;
        return off <= half ? 1 + (half - off) / half : off >= reach ? 0 : 1 - (off - half) / (reach - half);
    }
}
