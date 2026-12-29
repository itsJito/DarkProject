package dark.melee;

import java.util.EnumSet;
import java.util.Set;

/**
 * One melee technique: what the body does through the five phases of an action - anticipation, commitment,
 * active contact, follow-through and recovery - as keyed poses, with what it needs (reach, room, proficiency) and what it
 * does (the striking limb, damage, impact). Techniques are data: the controller picks among them by context; nothing in
 * the controller names one.
 *
 * <p>Poses are in the figure's own units (Body.PX, about 5.6 cm) and frame. A hand key is {out, up, back} from its own
 * shoulder: out is away from the body's middle on that side (negative crosses it), back is behind the shoulder (negative
 * is out in front). A foot key is {out, up, back} from the hip line on that side, the sole's height above the ground.
 * The keys are at five moments: 0 the guard, {@link #keyT}[1] chambered, [2] contact, [3] follow-through, 1 the guard.
 * The lead side is the left (an orthodox stance); a southpaw is the mirror.
 */
public final class Technique {
    public enum Family { JAB, CROSS, HOOK, UPPERCUT, BODY, OVERHAND, ELBOW, KNEE, LOW_KICK, BODY_KICK, HIGH_KICK, FRONT_KICK, SPINNING, SHOVE, PUSH, SLAP, COUNTER, GROUND, GRAPPLE }
    public enum Limb { LEAD_HAND, REAR_HAND, LEAD_FOOT, REAR_FOOT, LEAD_KNEE, REAR_KNEE, BOTH_HANDS }
    /** The target's state the technique is for. */
    public enum Against { STANDING, DOWN, CLINCHED }

    public final String id, name;
    public final Family family;
    public final Limb limb;
    public final boolean heavy;
    public Against against = Against.STANDING;
    /** Seconds from start to the guard again (an untrained body takes longer: Profile). */
    public final float seconds;
    /** The five key moments (0, chamber, contact, follow-through, 1). */
    public final float[] keyT;
    /** Body-centre distance it lands at: closest, ideal, furthest (m); and how far the body travels into it (m). */
    public float near = 0.45f, ideal = 0.85f, far = 1.15f, advance = 0;
    /** Clear room it needs around the body (m): a spinning kick needs more than a short elbow. */
    public float room = 0.6f;
    /** Least proficiency to use it (0 untrained .. 1 master), in its disciplines' striking, kicking or grappling. */
    public float needs = 0;
    /** Which disciplines know it, and how much it is favoured by the male / female default repertoires. */
    public Set<Discipline> disciplines = EnumSet.allOf(Discipline.class);
    public float male = 1, female = 1;
    /** What follows it well in a combination (families, any of which flows on from where this one ends). */
    public Set<Family> flowsTo = EnumSet.noneOf(Family.class);
    /** The keyed pose: [key][channel]. Channels: see {@link Pose}. */
    public final float[][] keys = new float[5][Pose.N];

    Technique(String id, String name, Family family, Limb limb, boolean heavy, float seconds, float chamber, float contact, float follow) {
        this.id = id; this.name = name; this.family = family; this.limb = limb; this.heavy = heavy; this.seconds = seconds;
        this.keyT = new float[]{0, chamber, contact, follow, 1};
        for (float[] k : keys) System.arraycopy(Pose.GUARD, 0, k, 0, Pose.N);
    }
    /** Whether the limb is a leg (kicks and knees): the stance foot must be planted to throw it. */
    public boolean leg() { return limb == Limb.LEAD_FOOT || limb == Limb.REAR_FOOT || limb == Limb.LEAD_KNEE || limb == Limb.REAR_KNEE; }
    public boolean lead() { return limb == Limb.LEAD_HAND || limb == Limb.LEAD_FOOT || limb == Limb.LEAD_KNEE; }
    /** The contact window: from a little before the contact key to a little after (fractions of the action). */
    /**
     * The ranges from the pose itself: how far forward of the body's centre the striking point is at contact (for a
     * 1.8 m body), plus the step into it, is where the target's front is met - the ideal centre-to-centre distance is that
     * and a little of the target's own depth. Near and far either side. Called once for every standing technique, so a
     * key re-authored moves its range with it.
     */
    void calibrate() {
        if (against == Against.DOWN) return;
        if (fist()) { ideal = gap() + advance; near = Math.max(.4f, gap() - .35f); far = ideal + .35f; return; }
        float[] k = keys[2];
        float px = rpg.actor.Body.PX, reach;
        if (leg()) {
            int foot = lead() ? Pose.LEAD_FOOT : Pose.REAR_FOOT;
            reach = -k[foot + 2] * px;
            if (limb == Limb.LEAD_KNEE || limb == Limb.REAR_KNEE) reach = reach * 0.6f + 0.12f;
        } else {
            int hand = lead() ? Pose.LEAD_HAND : Pose.REAR_HAND;
            reach = -k[hand + 2] * px + (float) Math.sin(k[Pose.LEAN]) * 0.55f + 0.06f;   // the fist past the wrist
            if (family == Family.ELBOW) reach -= 0.05f;
        }
        ideal = reach + advance + 0.12f;      // the target's front a body-depth short of its centre, met a little inside
        near = Math.max(0.3f, ideal - 0.3f);
        far = ideal + 0.18f;
    }

    /** Chris: how the fist gets there, which decides where on him it lands and how the elbow goes. */
    enum Shape { STRAIGHT, HOOK, RISING, OVER }
    Shape shape() {
        return switch (family) { case HOOK, SLAP, ELBOW -> Shape.HOOK; case UPPERCUT -> Shape.RISING; case OVERHAND -> Shape.OVER;
            case BODY -> lead() ? Shape.HOOK : Shape.STRAIGHT; case COUNTER -> id.equals("check_hook") ? Shape.HOOK : id.contains("uppercut") ? Shape.RISING : Shape.STRAIGHT; default -> Shape.STRAIGHT; };
    }
    /** One fist, somebody standing. The rest still use the old sweep. */
    boolean fist() { return !leg() && limb != Limb.BOTH_HANDS && family != Family.ELBOW && against == Against.STANDING; }
    boolean body() { return family == Family.BODY || limb == Limb.BOTH_HANDS || leg() && family != Family.HIGH_KICK; }
    /** Centre to centre when it lands with the arm nearly straight. Stand closer than this and you're hugging him, which is all we ever did. */
    float gap() {
        if (gap > 0) return gap;
        float[] k = keys[2]; float px = rpg.actor.Body.PX, arm = switch (shape()) { case HOOK -> lead() ? .40f : .46f; case RISING -> .41f; case OVER -> .29f; default -> body() ? .35f : .35f; };
        float deep = switch (shape()) { case HOOK -> body() ? .14f : .12f; case RISING -> .17f; default -> body() ? .19f : .28f; };
        if (family == Family.PUSH || family == Family.SHOVE) return gap = .92f;   // hands on him inside a metre, however far back it started
        return gap = (lead() ? 6 : -6) * px * (float) Math.sin(k[Pose.TWIST]) + .5f * (float) Math.sin(k[Pose.LEAN]) + k[Pose.SHIFT] * px + arm + deep - .04f;   // a thumb closer than the sums say, or half of them just brush him
    }
    private float gap;

    public float contactFrom() { return keyT[2] - 0.35f * (keyT[2] - keyT[1]); }
    public float contactTo() { return keyT[2] + 0.25f * (keyT[3] - keyT[2]); }

    // ------------------------------------------------------------------ authoring helpers (Techniques uses them)
    Technique at(int key, int channel, float... v) { System.arraycopy(v, 0, keys[key], channel, v.length); return this; }
    /** The same value of a channel at several keys. */
    Technique hold(int channel, float v, int... at) { for (int k : at) keys[k][channel] = v; return this; }
    Technique range(float near, float ideal, float far) { this.near = near; this.ideal = ideal; this.far = far; return this; }
    Technique advance(float m) { this.advance = m; return this; }
    Technique room(float m) { this.room = m; return this; }
    Technique needs(float p) { this.needs = p; return this; }
    Technique by(Discipline... d) { this.disciplines = EnumSet.copyOf(java.util.List.of(d)); return this; }
    Technique sexes(float male, float female) { this.male = male; this.female = female; return this; }
    Technique flows(Family... f) { this.flowsTo = EnumSet.copyOf(java.util.List.of(f)); return this; }
    Technique against(Against a) { this.against = a; return this; }
}
