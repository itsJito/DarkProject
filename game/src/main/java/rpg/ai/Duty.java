package rpg.ai;

/**
 * A dispatched police assignment: where to go, how, and what to do there, owned by the case that
 * gave it. A RESPOND is an urgent call (an alarm, a report): the officer acknowledges, runs to the scene by navigation and,
 * there, looks over it before the investigation takes over. A CORDON holds a point on a search perimeter, watching outward
 * along the street for the description. A CLEAR is a tactical team member's room in a building sweep: go to its door,
 * stack, enter and check it. The assignment ends when the case releases it or it expires; nothing in it reads the
 * suspect's position - only the case's last acquired observation put the point where it is.
 */
public final class Duty {
    public enum Kind { RESPOND, CORDON, CLEAR, SCENE, MOVE_ASIDE, RETURN_POST, CHECK_CALL, TREAT, RECOVER_BODY, QUESTION, ADVERSARY, STANDOFF, FOLLOW_UP, PURSUE,
        /** (dark.events) a part in an event: walking up to someone, holding still for them, getting away. */
        EVENT,
        /** (dark.law.Apprehension) an officer closing on a resident suspect, or on where they were last placed. */
        APPREHEND,
        /** (dark.law.Arrests) walking a cuffed prisoner to a cell - the officer's duty and the prisoner's. */
        ESCORT }
    public final Kind kind;
    public final long incident;
    /** The point, the way to face once there (NaN: look round), and the reason (for the inspector and the trace). */
    public float x, z, faceYaw, y = Float.NaN;
    public final String why;
    public boolean run;
    /** Who the duty is about (faced once there): the player, a suspect; 0 for none. */
    public long target;
    /** David: this one's only standin' there talkin'. His hands are free. */
    public boolean idle;
    public double until, focusUntil, arrivedAt = -1;
    /** For a building sweep: the room's state (unknown, assigned, investigated, unavailable) and its order in the stack. */
    public String room = "ASSIGNED";
    public int stack;
    /** What a sweep member calls out when their room is clear (their force's words); null for the default. */
    public String call;
    /** How close counts as there (metres; 0: the kind's own): work at a fixture - a panel, a till, a lock - wants it close. */
    public float within;
    /** How far short they had to stop when there was no way to the point itself (0: they got there). */
    public float shortBy;

    public Duty(Kind kind, long incident, float x, float z, float faceYaw, boolean run, double until, String why) {
        this.kind = kind; this.incident = incident; this.x = x; this.z = z; this.faceYaw = faceYaw; this.run = run; this.until = until; this.why = why;
    }
    public boolean arrived() { return arrivedAt >= 0; }
}
