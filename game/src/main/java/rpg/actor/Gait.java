package rpg.actor;

/**
 * How a human body steps at a ground speed: one model shared by the figure (its stride cycle), the footfall sounds and
 * the noise a body makes. Three gaits blend into one another (gamefixes, Human Walk System): a walk of long, unhurried
 * strides with both feet down between them, a run with a moment in the air each step, and a sprint of quick, driving
 * strides. Cadence is set by the stride a leg of this figure can take, not by speed alone: the figure's legs are short
 * for its height (12 of its 32 pixels). A run gains speed through longer flight, rather than forcing the entire
 * animation to cycle faster than the feet and arms can read. Sound and presentation use this same model.
 */
public final class Gait {
    private Gait() {}

    /** Below this ground speed (m/s) a figure is standing, not walking. */
    public static final float STILL = 0.25f;
    /** Where a walk has fully become a run (m/s): between them the stride blends. */
    public static final float WALK_TOP = 2.6f, RUN_FROM = 3.5f;
    /** Model pixels: knee bend at a walk, the hips' pendulum drop, and the extra crouch when sneaking. */
    public static final float WALK_BEND = 0.45f, PENDULUM = 0.4f, SNEAK_CROUCH = 4.4f;   // (0.1.8: a taller walk and run - knees soft, not folded)

    /** 0 at a walk, 1 at a run and faster. */
    public static float runShare(float speed) { return Math.max(0, Math.min(1, (speed - WALK_TOP) / (RUN_FROM - WALK_TOP))); }

    /** Comfortable half-span of a planted leg in model pixels, shared with the rig's foot targeting. */
    public static float halfReach(boolean sneaking) {
        // Deep crouching needs short steps; full standing reach straightened the trailing leg along the floor.
        if (sneaking) return 4.5f;
        float leg = Body.THIGH + Body.SHIN - 0.15f;
        // (0.1.9) the reach is judged at the bottom of the stride, where the hips dip a pixel and a half whatever the
        // standing height: judged at the taller walk's standing hips, a planted leg could not span a walking step at
        // the half-second cadence, and the walk lost its double support
        float hip = Body.LEGS - 0.35f - Math.max(WALK_BEND + PENDULUM, 1.5f);
        return (float) Math.sqrt(Math.max(0, leg * leg - hip * hip)) * 0.95f;
    }

    /** Stride cycles per second (two steps a cycle). */
    public static float cadence(float speed, boolean sneaking) {
        if (speed < 0.05f) return 0;
        // Preferred walk step: 0.42 m plus a fifth of the speed, shortened below if leg reach requires it.
        // Running cadence (0.1.9) suits this figure's short legs: 1.9 cycles/s at 4 m/s, up to 2 (a half-second cycle,
        // the quickest a loop may be) - at the old 1.45 a jog's step was over twice the leg, and every stride a lunge.
        // (0.2.0, gamefixes: the sprint still bounded) a sprint quickens the legs past the half-second loop - the rule
        // that holds for every other cycle - to three a second at full pace: about a body-length and a half a stride,
        // driven, not long floating bounds.
        float walk = Math.max(0.6f, speed / (2 * (0.42f + 0.2f * Math.min(speed, WALK_TOP))));
        // Walking retains double support without stretching a planted leg beyond its reach.
        walk = Math.max(walk, speed * 0.55f / (2 * halfReach(sneaking) * Body.PX));
        // (0.2.1, gamefixes: the run looked worse than ever) quicker again: at 2 cycles a second a 4.6 m/s jog still took
        // 1.1 m steps on 0.68 m legs - a lunge each stride, the hips dropping to reach it. 2.4 at a jog (0.95 m steps)
        // to 3.3 at a full sprint keeps the step within what the leg can span with a short flight between
        // (0.2.3, gamefixes: the run and jog 2/10) quicker still at a jog - 2.8 a second at 4.6 m/s, 0.82 m steps a
        // little over the leg, a light run with a short flight instead of a split on bent knees
        float run = 2.6f + (speed - 4f) * 0.35f;
        float k = runShare(speed);
        // (0.3.2, gamefixes: the sprint's legs cycled too fast) a sprint no longer quickens the legs past a jog's: at 3.5
        // cycles a second (seven steps) the legs blurred like a cartoon's. It holds at the jog's beat - 2.8 at full pace,
        // under six steps a second - and gains its speed in the stride, a step a little over four legs long with a real
        // flight between (kept under three metres a cycle: longer, and the sprint floats)
        return Math.min(2.85f - 0.05f * sprintShare(speed), Math.max(0.6f, walk * (1 - k) + Math.max(1.6f, run) * k));
    }

    /** 0 at a jog, 1 at a full sprint: how far past the half-second loop the legs may go. */
    public static float sprintShare(float speed) { return Math.max(0, Math.min(1, (speed - 4.8f) / 3.4f)); }

    /** Ground contact per cycle. At a run the contact shortens to fit the leg's reachable span; the rest is flight. */
    public static float stance(float speed, boolean sneaking) {
        float k = runShare(speed);
        float run = 0.32f - 0.12f * Math.max(0, Math.min(1, (speed - 4f) / 4f));
        float duty = 0.55f * (1 - k) + run * k;
        return speed < 0.05f ? duty : Math.min(duty, 2 * halfReach(sneaking) * Body.PX * cadence(speed, sneaking) / speed);
    }

    /**
     * (.x locomotion sets; gamefixes: walks per NPC type) How a kind of person carries themselves on foot - the
     * same stride clock and footfalls (so the sound stays with the feet), a different body over it: the lean of the
     * trunk, the head's carriage, how far and how bent the arms swing and how wide they hang, the hips' sway and the
     * shoulders' counter-turn, how soft the knees are. Strongest at a walk; a run is a run whoever runs.
     */
    public enum Style {
        //            lean    head   swing elbow  sway  twist  armOut bend
        CIVILIAN(     0.00f,  0.00f, 1.00f, 0.00f, 1.00f, 1.00f, 0.00f, 0.00f),
        /** Upright and measured: square shoulders, a short, controlled arm swing, little hip. */
        POLICE(      -0.04f,  -0.03f, 0.66f, 0.18f, 0.60f, 0.68f, 0.70f, 0.00f),
        /** Tactical: weight forward, knees soft, arms in close and bent, the trunk quiet over the hips. */
        SWAT(         0.15f, -0.10f, 0.35f, 0.75f, 0.40f, 0.40f, 0.95f, 0.70f),
        /** Swagger: carried back a touch, a wide, loose arm swing, the shoulders rolling with each step. */
        THUG(        -0.05f, -0.05f, 1.40f, 0.25f, 1.65f, 1.85f, 1.15f, 0.18f),
        /** Neat and brisk: a small, tidy swing, the elbows bent, the arms in at the sides. */
        CLERK(        0.035f, 0.05f, 0.62f, 0.45f, 0.75f, 0.80f,-0.20f, 0.00f),
        /** Unhurried, looking about: a relaxed swing and an easy sway. */
        TOURIST(     -0.015f,-0.06f, 1.00f, 0.05f, 1.25f, 1.10f, 0.20f, 0.00f),
        /** Worn down: hunched, head low, the arms hardly swinging, a shuffling, swaying step on bent knees. */
        VAGRANT(      0.20f,  0.28f, 0.32f, 0.35f, 1.45f, 0.55f, 0.10f, 0.70f),
        // the player's own walks, chosen at character creation (gamefixes: Regular, Masculine, Feminine, Swagger, Posh);
        // Regular is CIVILIAN
        /** Masculine (shown to players under that name): a slouched, bouncing roll - shoulders forward, knees loose, one arm swinging wide and low. */
        GANGSTER(     0.06f,  0.05f, 1.20f, 0.12f, 1.45f, 1.65f, 1.00f, 0.35f),
        /** Feminine: upright and light, the hips swinging, the arms close in and the elbows soft. */
        FEMININE(    -0.02f, -0.03f, 0.88f, 0.28f, 1.90f, 0.70f,-0.20f, 0.00f),
        /** Swagger: chest out and chin up, a big rolling shoulder and a loose, wide arm swing. */
        SWAGGER(     -0.05f, -0.06f, 1.35f, 0.20f, 1.55f, 1.95f, 1.10f, 0.10f),
        /** Posh: tall, chin a touch up, tidy swing, quiet hips. Not a robot. */
        POSH(        -0.035f,-0.05f, 0.72f, 0.12f, 0.60f, 0.62f, 0.08f, 0.00f),
        // the crews. nobody mistakes one for another from across the street
        //                                                                         run: lean  swing   out   elbow  rest: lean  head  hip   bop
        /** The Family: unhurried, straight-backed, the suit doing the talking. Runs like it's beneath him. */
        MAFIA(       -0.045f,-0.05f, 0.74f, 0.16f, 0.62f, 0.72f, 0.30f, 0.00f,          -0.09f,-0.28f,-0.10f, 0.22f,      -0.03f,-0.05f, 0.00f, 0.0f),
        /** Demonios: chest out, chin up, arms carried wide like the pavement's his. Runs low and hard. */
        DEMONIOS(    -0.11f, -0.10f, 1.12f, 0.32f, 1.15f, 1.45f, 1.55f, 0.28f,           0.11f, 0.14f, 0.55f,-0.10f,      -0.08f,-0.11f, 0.02f, 0.0f),
        /** Kinfolk: loose, a dip in every other step, one shoulder dropped. Runs tall and easy. */
        KINFOLK(      0.01f,  0.03f, 1.42f, 0.10f, 1.75f, 1.95f, 0.75f, 0.22f,          -0.02f, 0.22f, 0.15f,-0.26f,      -0.02f, 0.02f, 0.07f, 1.0f),
        /** Yakuza: dead level, chin down a hair, hands that hardly move. Runs in a straight line and doesn't look round. */
        YAKUZA(       0.015f, 0.05f, 0.46f, 0.10f, 0.42f, 0.44f, 0.06f, 0.04f,           0.05f,-0.12f,-0.06f, 0.30f,       0.01f, 0.05f, 0.00f, 0.0f);
        /** The five walks a player can choose, in the creator's order. */
        public static final Style[] PLAYER = {CIVILIAN, GANGSTER, FEMININE, SWAGGER, POSH};
        public static final String[] PLAYER_NAMES = {"Regular", "Masculine", "Feminine", "Swagger", "Posh"};
        /** A player's chosen walk read back from a save or profile (anything else is Regular). */
        public static Style player(String name) { for (Style s : PLAYER) if (s.name().equals(name)) return s; return CIVILIAN; }
        public final float lean, head, swing, elbow, sway, twist, armOut, bend;
        /** What's left of it at a run, and stood still; bop is the dip in the walk. */
        public final float runLean, runSwing, runOut, runElbow, restLean, restHead, restRoll, bop;
        Style(float lean, float head, float swing, float elbow, float sway, float twist, float armOut, float bend) { this(lean, head, swing, elbow, sway, twist, armOut, bend, 0, 0, 0, 0, 0, 0, 0, 0); }
        Style(float lean, float head, float swing, float elbow, float sway, float twist, float armOut, float bend,
              float runLean, float runSwing, float runOut, float runElbow, float restLean, float restHead, float restRoll, float bop) {
            this.runLean = runLean; this.runSwing = runSwing; this.runOut = runOut; this.runElbow = runElbow;
            this.restLean = restLean; this.restHead = restHead; this.restRoll = restRoll; this.bop = bop;
            this.lean = lean; this.head = head; this.swing = swing; this.elbow = elbow; this.sway = sway; this.twist = twist; this.armOut = armOut; this.bend = bend;
        }
    }

    /**
     * (gamefixes: at least five animation variations per NPC type) five ways of carrying the same kind of walk, each
     * person keeping one for life (by id): the base carriage, brisk, loose, stiff and heavy. Each adjusts the style's
     * posture - lean, head, arm swing, hip sway, shoulder twist, arm spread, knee bend, elbow - never the cadence, which
     * stays in step with the footstep and noise clock.
     */
    public enum Variant {
        //          lean    head    swing  sway   twist  armOut  bend   elbow
        BASE(       0.00f,  0.00f,  1.00f, 1.00f, 1.00f,  0.00f, 0.00f, 0.00f),
        BRISK(      0.035f, -0.03f, 1.15f, 0.85f, 0.90f, -0.10f, 0.00f, 0.12f),
        LOOSE(     -0.02f,  0.02f,  1.20f, 1.35f, 1.25f,  0.30f, 0.08f,-0.05f),
        STIFF(     -0.03f, -0.04f,  0.72f, 0.70f, 0.65f, -0.05f,-0.04f, 0.08f),
        HEAVY(      0.05f,  0.07f,  0.85f, 1.25f, 0.85f,  0.20f, 0.15f, 0.05f);
        public final float lean, head, swing, sway, twist, armOut, bend, elbow;
        Variant(float lean, float head, float swing, float sway, float twist, float armOut, float bend, float elbow) {
            this.lean = lean; this.head = head; this.swing = swing; this.sway = sway; this.twist = twist; this.armOut = armOut; this.bend = bend; this.elbow = elbow;
        }
        /** A person's own variant (stable by id); the player keeps the walk they chose. */
        public static Variant of(long id) { return id == 0 ? BASE : values()[(int) Math.floorMod(id * 0x9E3779B97F4A7C15L >>> 33, 5L)]; }
    }

    /** Footfalls a second (two a cycle). */
    public static float steps(float speed, boolean sneaking) { return 2 * cadence(speed, sneaking); }
}
