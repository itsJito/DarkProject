package dark.ai;

/**
 * A DevCity resident's day as the fixture gives it: who they are in the town (their primary role and rank),
 * where they work and live, the shape of their schedule, their personality and their short ambition - and the errand they
 * are on now. The brain's reactive layer (danger, crime, the law) is unchanged; this is what fills the rest of the day.
 */
public final class Routine {
    public enum Schedule { CONSTRUCTION, SHOP, OFFICE, POLICE, PATROL, CLINIC, LATE, STREET, IDLE }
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
    public String home;
    /** An ambient visitor's category (LOCAL, TOURIST, VAGRANT), or null for a resident. */
    public String visitor;
    public rpg.animal.Species pet;
    public double nextWalk;
    public Activity activity = Activity.HOME;
    public String doing = "";
    /** Where the current errand leads, and when it was taken up. */
    public float goX = Float.NaN, goY, goZ;
    public double since;
    /** A meal being bought: the store and what. */
    public String mealStore, mealSku;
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

    public Routine(String key, String title, Schedule schedule, String postPlace, String postPoint, String employer, String trait, String ambition) {
        this.key = key; this.title = title; this.schedule = schedule; this.postPlace = postPlace; this.postPoint = postPoint; this.employer = employer; this.trait = trait; this.ambition = ambition;
    }

    /** The working hours of a schedule: {start, end} in hours of the day. */
    public double[] hours() {
        return switch (schedule) {
            case CONSTRUCTION -> new double[]{7, 19};
            case SHOP -> new double[]{8, 18};
            case OFFICE -> new double[]{9, 19};
            case POLICE, PATROL -> new double[]{7, 19};
            case CLINIC -> new double[]{7, 19};
            case LATE -> new double[]{12, 23};
            case STREET -> new double[]{14, 24};
            case IDLE -> new double[]{10, 16};
        };
    }
    public boolean onShift(double hour) { double[] h = hours(); return hour >= h[0] && hour < h[1]; }
    /** Bedtime: the hours they sleep (a little later for the night owls). */
    public boolean bedtime(double hour) {
        double sleep = schedule == Schedule.LATE || schedule == Schedule.STREET ? 1 : 23, wake = schedule == Schedule.LATE || schedule == Schedule.STREET ? 9 : 6.5;
        return sleep > wake ? hour >= sleep || hour < wake : hour >= sleep && hour < wake;
    }
}
