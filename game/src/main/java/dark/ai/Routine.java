package dark.ai;

/**
 * A DevCity resident's day as the fixture gives it: who they are in the town (their primary role and rank),
 * where they work and live, the shape of their schedule, their personality and their short ambition - and the errand they
 * are on now. The brain's reactive layer (danger, crime, the law) is unchanged; this is what fills the rest of the day.
 */
public final class Routine {
    public enum Schedule { CONSTRUCTION, SHOP, OFFICE, POLICE, PATROL, CLINIC, LATE, STREET, IDLE, BANK }
    public enum Activity { WORK, EAT, LEISURE, SOCIAL, SLEEP, HOME, ERRAND }

    public final String key, title, trait, ambition;
    public final Schedule schedule;
    /** The place and point they work at (place id, point key), and its position. */
    /** Where they are posted (a visitor's changes as they move on through the town). */
    public String postPlace, postPoint;
    /** A visitor: since when they have been at their current stop. */
    public double zoneSince;
    public float postX, postY, postZ;
    /** The store or business that employs them (wages), if any. */
    public final String employer;
    /** The home place id (a residence or an apartment unit). */
    public String home, bedName="Bed";
    /** An ambient visitor's category (LOCAL, TOURIST, VAGRANT), or null for a resident. */
    public String visitor;
    public rpg.animal.Species pet;
    public double nextWalk;
    /** When a smoker starts gasping for the next one. */
    public double nextSmoke;
    /** Had a drink last break: this one's for reading. */
    public boolean drank;
    public Activity activity = Activity.HOME;
    public String doing = "";
    /** Where the current errand leads, and when it was taken up. */
    public float goX = Float.NaN, goY, goZ;
    public double since;
    /** A meal being bought: the store and what. */
    public String mealStore, mealSku;
    /** Where the next meal's coming from, and when to ask again. */
    public String mealAt; public double mealAsk;
    /** The shelf they're having a look at on the way to the counter (0: none, -1: seen enough). */
    public transient long mealShelf; public transient double mealShelfTill;
    /** Time the current meal route began failing, so an inaccessible shop cannot pin the errand indefinitely. */
    public double mealTravelSince = Double.NaN;
    /** When they last were paid for a shift (game day) and the shift minutes worked today. */
    public int paidDay = -1;
    public double workedMinutes;
    /** The leisure spot picked for this evening. */
    public int leisureSpot = -1;
    public int leisureDay = -1;
    /** A visitor who has encountered a cordon finishes the detour before trying again. */
    public double detourUntil;
    /** The game day the contact last pocketed something. */
    public int theftDay = -1;
    /**
     * The beat (gamefixes: NPCs stood around): what they are doing within their errand right now and until when - at work
     * the station of their workplace they are seeing to, at leisure a seat, a stroll or another spot. Each lasts a while
     * and gives way to the next, so nobody keeps one spot for hours.
     */
    public String beat = "";
    public float beatX = Float.NaN, beatZ, beatYaw;
    public double beatUntil = -1, beatSince = -1;
    /** The seat a leisure beat sits on (0: none). */
    public long beatSeat;
    /** Beats taken (for the checks). */
    public int beats;
    public double lastSnack = -100;
    /** Food in hand until then, and how close the last walk to it got (so only getting nowhere counts as getting nowhere). */
    public double eatingUntil = -1;
    /** The day they last had a wash on. */
    public transient int washedOn = -1;
    /** When dinner came off the cooker, and when they started for it. */
    /** The last time they had a drink over a bar (game minutes). */
    public transient double lastDrink = -1e9;
    public transient double cookedAt = -99, cookFrom = -1, fridgeFrom = -1;
    /** When they last thought about a break on a long job. */
    transient double breakAsk;
    public float mealNearest = Float.MAX_VALUE;
    /** Where they'd got to when that was last looked at, and when they set off. */
    transient float mealX, mealZ; transient double mealOut;
    /** 0 to 1, theirs for life: how early they turn up and how late they hang on. Without it the whole town moved like a bloody drill squad. */
    private final double early, late;

    public Routine(String key, String title, Schedule schedule, String postPlace, String postPoint, String employer, String trait, String ambition) {
        this.key = key; this.title = title; this.schedule = schedule; this.postPlace = postPlace; this.postPoint = postPoint; this.employer = employer; this.trait = trait; this.ambition = ambition;
        long h = key.hashCode() * 0x9E3779B97F4A7C15L; h ^= h >>> 29; h *= 0xBF58476D1CE4E5B9L;
        early = (h >>> 40 & 1023) / 1023.0; late = (h >>> 52 & 1023) / 1023.0;
        drank = (h >>> 33 & 1) == 0;
    }

    /** The errand under way, dropped: who they are and where they work and live stays. */
    public void forget() {
        activity = Activity.HOME; doing = beat = ""; goX = beatX = Float.NaN; beatUntil = beatSince = -1; beatSeat = 0;
        mealStore = mealSku = null; mealTravelSince = Double.NaN; leisureSpot = leisureDay = -1; detourUntil = 0; eatingUntil = -1; mealNearest = Float.MAX_VALUE; zoneSince = 0; lastSnack = -100;
    }

    /** Today's number, by the town clock. */
    public static int today;
    /** The town clock (game minutes), and how long they've been told to stand where they are: nobody eats out, shops or sleeps off a guard. */
    public static double minute; public double standTo = -1;
    public boolean standing() { return minute < standTo; }
    /** For whoever works nights: when they turn in instead (h, under nought: like everybody else). */
    public double sleepFrom = -1;
    static final double SLEEP = 7.5;
    /** The only one who can do the job: no days off, poor sod. And one of a pair of watches (0: works the whole day). */
    public boolean alone = true; public int watch;
    /** On the way to a chair in the mess, and when to give up on it. */
    public double messBy = -1;
    /** What time their shift starts on each day of the rota (under nought: a day off), and where they come in on it. */
    public double[] rota; public int slot;
    /** Hoodie: a week with real days off in it. What days they work, Sunday first (null: the old way). */
    public boolean[] week;
    /** A standard shift (h). */
    public static final double SHIFT = 6.4;
    private double start(int day) { return rota[Math.floorMod(day + slot, rota.length)]; }
    /** Two days off in seven, back to back, not everybody's at once. Nobody skives on the very first day. */
    public boolean rests(int day) { if (week != null) return day > 0 && !week[Math.floorMod(day, 7)]; if (rota != null) return start(day) < 0; if (alone || visitor != null || schedule == Schedule.IDLE || day <= 0) return false; int k = Math.floorMod(day + (int) (early * 1023) % 7, 7); return k < 2; }

    /** Which job it is, whoever's doing it: gunClerk, gunClerk2 and gunClerk3 all sell guns. */
    public String job() { return key.replaceAll("\\d+$", ""); }
    /** The working hours of a schedule: {start, end} in hours of the day. */
    public double[] hours() {
        if (rota != null) { double at = start(today); for (int d = 1; at < 0 && d < rota.length; d++) at = start(today + d); return new double[]{at, at + SHIFT}; }
        if (watch != 0) return watch == 1 ? new double[]{7, 13.4} : new double[]{12.6, 19};
        return switch (schedule) {
            case CONSTRUCTION -> new double[]{7, 19};
            case SHOP -> new double[]{8, 18};
            case OFFICE -> new double[]{9, 17};
            case BANK -> new double[]{9, 17};
            case POLICE, PATROL -> new double[]{7, 19};
            case CLINIC -> new double[]{7, 19};
            case LATE -> new double[]{12, 23};
            case STREET -> new double[]{14, 24};
            case IDLE -> new double[]{10, 16};
        };
    }
    /** At work: in by the posted hour and not gone before the end of it. The slack only ever adds, so a shop's never left empty. */
    /** How long their walk to work takes (h), and how early they like to be on top of it. */
    public double walk = 0;
    static final double WALK_MOST = 2;
    public boolean onShift(double hour) { if (standing()) return true; if (rests(today)) return false; double[] h = hours(); return hour >= h[0] - Math.min(WALK_MOST, walk) - early * 0.3 && hour < Math.min(24, h[1] + late * 0.6); }
    /** On the clock for real: idling in a park keeps hours too, but nobody's paying for it. */
    public boolean working(double hour) { return schedule != Schedule.IDLE && onShift(hour); }
    /** Bedtime: the hours they sleep (a little later for the night owls). */
    public boolean bedtime(double hour) {
        if (standing()) return false;
        if (sleepFrom >= 0) return ((hour - sleepFrom - late * .3) % 24 + 24) % 24 < SLEEP;
        double sleep = schedule == Schedule.LATE || schedule == Schedule.STREET ? 1 : 23, wake = schedule == Schedule.LATE || schedule == Schedule.STREET ? 9 : 6.5;
        sleep += late * 0.8 - 0.1; wake -= 0.15 + early * 0.6; double[] on = hours(); if (schedule != Schedule.IDLE && on[0] < 10) wake = Math.min(wake, on[0] - Math.min(WALK_MOST, walk) - early * 0.3 - 0.4);   // up before the earliest anyone clocks in
        return sleep > wake ? hour >= sleep || hour < wake : hour >= sleep && hour < wake;
    }
}
