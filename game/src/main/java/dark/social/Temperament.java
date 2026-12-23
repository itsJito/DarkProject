package dark.social;

import rpg.ai.Npc;

/**
 * The 19 temperaments every resident is cut from (T01-T19): how ready they are to run, how ready to fight, what they'd
 * rather do when something happens in front of them, and how hard that preference pulls. A disposition is a lean on a
 * choice they're already free to make, not a dice roll every frame and never a permission. Zero fight doesn't stop
 * anyone defending themselves; zero flee doesn't glue them to a lost cause.
 *
 * <p>Nobody rolls a fresh one when they change jobs or join a crew. It comes from the trait they were written with and a
 * seed on their id, so the same person is the same person in every game and across every save, with nothing stored.
 */
public enum Temperament {
    COMPOSED   ("T01", 0.00f, 0.00f, Objective.CONTINUE,  0.12f, Bravery.ORDINARY),
    RESERVED   ("T02", 0.50f, 0.00f, Objective.WITHDRAW,  0.10f, Bravery.ORDINARY),
    ANXIOUS    ("T03", 0.60f, 0.00f, Objective.REPORT,    0.12f, Bravery.CAUTIOUS),
    VOLATILE   ("T04", 0.35f, 0.50f, Objective.CONFRONT,  0.15f, Bravery.RESOLUTE),
    STEADY     ("T05", 0.35f, 0.00f, Objective.OWN_GOAL,  0.10f, Bravery.ORDINARY),
    ASSERTIVE  ("T06", 0.35f, 0.10f, Objective.DEFUSE,    0.12f, Bravery.ORDINARY),
    RESOLUTE   ("T07", 0.00f, 1.00f, Objective.DEFEND,    0.15f, Bravery.RESOLUTE),
    PRAGMATIC  ("T08", 0.25f, 0.00f, Objective.OBSERVE,   0.10f, Bravery.ORDINARY),
    DEFIANT    ("T09", 0.00f, 0.00f, Objective.CONFRONT,  0.12f, Bravery.RESOLUTE),
    PROTECTIVE ("T10", 0.35f, 0.25f, Objective.DEFEND,    0.10f, Bravery.RESOLUTE),
    MEDIATOR   ("T11", 0.35f, 0.25f, Objective.DEFUSE,    0.15f, Bravery.ORDINARY),
    DUTIFUL    ("T12", 0.35f, 0.00f, Objective.CONTINUE,  0.15f, Bravery.ORDINARY),
    UNYIELDING ("T13", 0.00f, 1.00f, Objective.DEFEND,    0.20f, Bravery.RESOLUTE),
    CURIOUS    ("T14", 0.35f, 0.00f, Objective.OBSERVE,   0.15f, Bravery.ORDINARY),
    TIMID      ("T15", 0.75f, 0.00f, Objective.COMPLY,    0.15f, Bravery.CAUTIOUS),
    AVOIDANT   ("T16", 0.75f, 0.00f, Objective.WITHDRAW,  0.18f, Bravery.CAUTIOUS),
    CAUTIOUS   ("T17", 0.70f, 0.00f, Objective.REPORT,    0.10f, Bravery.CAUTIOUS),
    PATIENT    ("T18", 0.35f, 0.05f, Objective.DEFUSE,    0.08f, Bravery.ORDINARY),
    GUARDED    ("T19", 0.35f, 0.05f, Objective.OBSERVE,   0.08f, Bravery.ORDINARY);

    /** What they'd rather do about something happening in front of them, when it's theirs to choose. */
    public enum Objective { CONTINUE, WITHDRAW, REPORT, CONFRONT, OWN_GOAL, DEFUSE, DEFEND, OBSERVE, COMPLY }
    /** How much nerve they bring to danger (0..1). Not a skill. */
    public enum Bravery {
        CAUTIOUS(0.20f), ORDINARY(0.45f), RESOLUTE(0.70f), TRAINED(0.85f);
        public final float factor;
        Bravery(float factor) { this.factor = factor; }
    }

    public final String code;
    public final float flee, fight, bias;
    public final Objective objective;
    public final Bravery bravery;
    Temperament(String code, float flee, float fight, Objective objective, float bias, Bravery bravery) {
        this.code = code; this.flee = flee; this.fight = fight; this.objective = objective; this.bias = bias; this.bravery = bravery;
    }

    /** The temperament a resident was written with. */
    public static Temperament of(Npc n) {
        if (n == null) return COMPOSED;
        String trait = n.routine == null ? "" : n.routine.trait;
        String key = n.routine == null ? "" : n.routine.key;
        // the sworn and the soldiers: the archetypes their training was built on (the person underneath still varies)
        if (n.soldier || key.startsWith("tactical")) return pick(n, RESOLUTE, UNYIELDING);
        if (n.watch()) return pick(n, STEADY, RESERVED, DUTIFUL);
        return pick(n, candidates(trait));
    }
    /** The temperaments a trait word reads as. Anyone written without one can be anybody. */
    static Temperament[] candidates(String trait) {
        return switch (trait) {
            case "cheerful" -> new Temperament[]{MEDIATOR, CURIOUS, ASSERTIVE};
            case "talkative" -> new Temperament[]{MEDIATOR, CURIOUS, ASSERTIVE};
            case "calm" -> new Temperament[]{COMPOSED, PATIENT, STEADY};
            case "quiet" -> new Temperament[]{RESERVED, GUARDED, AVOIDANT};
            case "nosy" -> new Temperament[]{CURIOUS, PRAGMATIC};
            case "easygoing" -> new Temperament[]{COMPOSED, PATIENT, MEDIATOR};
            case "wary" -> new Temperament[]{CAUTIOUS, GUARDED, AVOIDANT};
            case "restless" -> new Temperament[]{VOLATILE, DEFIANT};
            case "practical" -> new Temperament[]{STEADY, PRAGMATIC, DUTIFUL};
            case "nervous" -> new Temperament[]{ANXIOUS, TIMID, CAUTIOUS};
            case "lonely" -> new Temperament[]{RESERVED, ANXIOUS};
            case "generous" -> new Temperament[]{PROTECTIVE, MEDIATOR};
            case "eager" -> new Temperament[]{CURIOUS, ASSERTIVE};
            case "romantic" -> new Temperament[]{MEDIATOR, CURIOUS};
            case "stylish" -> new Temperament[]{ASSERTIVE, PRAGMATIC};
            case "smooth" -> new Temperament[]{PRAGMATIC, ASSERTIVE};
            case "gruff" -> new Temperament[]{DEFIANT, VOLATILE, UNYIELDING};
            case "proud" -> new Temperament[]{ASSERTIVE, UNYIELDING};
            case "sharp" -> new Temperament[]{VOLATILE, PRAGMATIC};
            case "stern" -> new Temperament[]{UNYIELDING, DUTIFUL};
            case "patient" -> new Temperament[]{PATIENT, STEADY};
            case "steady" -> new Temperament[]{STEADY, COMPOSED};
            case "measured" -> new Temperament[]{COMPOSED, PATIENT};
            case "by-the-book" -> new Temperament[]{DUTIFUL};
            case "dutiful" -> new Temperament[]{DUTIFUL, STEADY};
            case "watchful" -> new Temperament[]{GUARDED, RESERVED};
            case "alert" -> new Temperament[]{CAUTIOUS, STEADY};
            case "firm" -> new Temperament[]{UNYIELDING, ASSERTIVE};
            case "disciplined" -> new Temperament[]{RESOLUTE, DUTIFUL};
            case "protective" -> new Temperament[]{PROTECTIVE, RESOLUTE};
            case "timid" -> new Temperament[]{TIMID, AVOIDANT};
            default -> values();
        };
    }
    static Temperament pick(Npc n, Temperament... from) {
        long h = n.id * 0x9E3779B97F4A7C15L; h ^= h >>> 29;
        return from[(int) Math.floorMod(h, from.length)];
    }
    /** Their own small offset on a disposition (+-0.05), seeded on their id; exact zeros and ones stay exact. */
    public float flee(Npc n) { return offset(flee, n, 0x1F); }
    public float fight(Npc n) { return offset(fight, n, 0x2E); }
    static float offset(float v, Npc n, long salt) {
        if (v == 0 || v == 1) return v;
        long h = (n.id ^ salt) * 0xBF58476D1CE4E5B9L; h ^= h >>> 31;
        return Math.max(0, Math.min(1, v + (Math.floorMod(h, 101) - 50) / 1000f));
    }
}
