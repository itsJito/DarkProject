package dark.melee;

/** Fistfight numbers. The table rules, the animations just follow it. Health/balance are out of 100. */
public final class Rules {
    private Rules() {}

    /** Move families. */
    public enum Fam {
        //            windup active recover reach  health balance stamina
        PUSH(          .18f, .10f, .32f, 1.00f,  0,  15,  4),
        SLAP(          .12f, .08f, .30f, 0.70f,  0,   6,  4),
        LIGHT(         .15f, .10f, .30f, 1.20f, 10,  12,  8),
        HEAVY(         .30f, .15f, .50f, 1.20f, 20,  30, 18),
        COUNTER(       .12f, .08f, .30f, 1.20f, 12,  18,  8),
        SHOVE(         .20f, .10f, .40f, 1.00f,  1,  30,  8),
        KICK(          .28f, .12f, .45f, 1.20f, 14,  22, 12),
        TACKLE(        .35f, .12f, .50f, 1.00f,  5,  35, 20),
        HELD(          .18f, .08f, .28f, 0.90f,  8,  10,  6),
        SURFACE(       .20f, .10f, .25f, 0.90f, 12,  25,  6);
        public final float windup, active, recovery, reach, health, balance, stamina;
        Fam(float w, float a, float r, float reach, float health, float balance, float stamina) {
            this.windup = w; this.active = a; this.recovery = r; this.reach = reach; this.health = health; this.balance = balance; this.stamina = stamina;
        }
        public float total() { return windup + active + recovery; }
        /** Push or slap. No damage, just starts shit. */
        public boolean opener() { return this == PUSH || this == SLAP; }
    }

    /** Which row a technique uses. */
    public static Fam fam(Technique x) {
        if (x.family == Technique.Family.PUSH) return Fam.PUSH;
        if (x.family == Technique.Family.SLAP) return Fam.SLAP;
        if (x.family == Technique.Family.SHOVE) return Fam.SHOVE;
        if (x.family == Technique.Family.COUNTER) return Fam.COUNTER;
        if (x.leg()) return Fam.KICK;
        return x.heavy ? Fam.HEAVY : Fam.LIGHT;
    }

    // --- defence
    /** Guard: 120 degree front cone, cost per hit, what still gets through. */
    public static final float GUARD_COS = 0.5f, GUARD_COST = 5, GUARD_HEALTH = 0.30f, GUARD_BALANCE = 0.5f;
    /** Parry: guard up this late before a punch lands, feet planted. */
    public static final float PARRY_WINDOW = 0.10f, PARRY_COST = 5;
    /** Evade: cost, time, distance. No i-frames. */
    public static final float EVADE_COST = 15, EVADE_TIME = 0.35f, EVADE_SIDE = 0.55f, EVADE_BACK = 0.7f;
    /** Counter window, and how late a guard can go up and still earn one. */
    public static final float COUNTER_WINDOW = 0.35f, LATE_GUARD = 0.20f;

    // --- chains and buffers
    /** Input buffer. */
    public static final float BUFFER = 0.15f;
    /** Clean hit: next move can start this early. */
    public static final float CHAIN = 0.12f;
    /** Whiff penalty. Chain dies. */
    public static final float MISS_PENALTY = 0.15f;

    // --- balance, falls and knockouts
    public static final float BALANCE_MAX = 100, BALANCE_REGEN = 14, BALANCE_REGEN_DELAY = 1.0f, GETUP_BALANCE = 15;
    /** Out of balance and under this much health: lights out. */
    public static final float KO_HEALTH = 0.15f;

    // --- spacing and disengagement
    public static final float SPACING_MIN = 1.1f, SPACING_MAX = 1.6f, DISENGAGE_RANGE = 3, DISENGAGE_SECONDS = 2;

    // --- starting styles
    public enum Style {
        INEXPERIENCED(.40f, 1, 0.15f, 0.05f),
        PRESSURE(.25f, 3, 0.25f, 0.10f),
        DEFENSIVE(.20f, 2, 0.55f, 0.05f),
        GRAPPLER(.30f, 2, 0.30f, 0.45f);
        /** Reaction time, max combo, guard habit, grab habit. */
        public final float reaction, guard, grab; public final int combo;
        Style(float reaction, int combo, float guard, float grab) { this.reaction = reaction; this.combo = combo; this.guard = guard; this.grab = grab; }
    }
    /** How this person fights, from their profile. */
    public static Style style(Profile p) {
        Discipline main = p.main();
        if (main == Discipline.UNTRAINED || p.overall() < 0.25f) return Style.INEXPERIENCED;
        if (p.clinch > 0.55f || p.grappling > 0.6f) return Style.GRAPPLER;
        if (p.defence > 0.6f && p.footwork > 0.45f) return Style.DEFENSIVE;
        return Style.PRESSURE;
    }
}
