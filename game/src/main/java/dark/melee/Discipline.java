package dark.melee;

/** The fighting types of GDD 4.18.3: data-driven profiles a resident may hold several of, each at its own proficiency. */
public enum Discipline {
    UNTRAINED("Untrained Civilian"), STREET("Street Brawler"), BOXER("Boxer"), KICKBOXER("Kickboxer"), MUAY_THAI("Muay Thai Fighter"),
    KARATE("Karate Practitioner"), TAEKWONDO("Taekwondo Practitioner"), WRESTLER("Wrestler"), JUDO("Judo Practitioner"),
    BJJ("Brazilian Jiu-Jitsu Practitioner"), MMA("Mixed Martial Artist"), POLICE_DT("Police Defensive Tactics Specialist"),
    MILITARY_CC("Military Close Combat Specialist");
    public final String title;
    Discipline(String title) { this.title = title; }

    /** The seven displayed proficiency levels over the continuous value (0..1). */
    public static final String[] LEVELS = {"Untrained", "Novice", "Beginner", "Intermediate", "Advanced", "Expert", "Master"};
    public static String level(float p) { return LEVELS[Math.max(0, Math.min(6, (int) (p * 7)))]; }

    /** How the discipline leans: striking with the hands, kicking, grappling, defending (each 0..1). */
    public float strikes() { return switch (this) { case BOXER -> 1; case STREET, KICKBOXER, MMA -> 0.75f; case MUAY_THAI, KARATE -> 0.65f; case POLICE_DT, MILITARY_CC -> 0.55f; case TAEKWONDO -> 0.35f; default -> 0.25f; }; }
    public float kicks() { return switch (this) { case TAEKWONDO -> 1; case KICKBOXER, MUAY_THAI, KARATE -> 0.85f; case MMA -> 0.6f; case MILITARY_CC -> 0.35f; case POLICE_DT, STREET -> 0.2f; default -> 0.05f; }; }
    public float grapples() { return switch (this) { case WRESTLER, BJJ, JUDO -> 1; case MMA -> 0.8f; case POLICE_DT, MILITARY_CC -> 0.7f; case MUAY_THAI -> 0.55f; case STREET -> 0.4f; default -> 0.1f; }; }
    public float defends() { return switch (this) { case BOXER, MMA -> 0.85f; case KICKBOXER, MUAY_THAI, KARATE, TAEKWONDO -> 0.7f; case POLICE_DT, MILITARY_CC, JUDO, BJJ, WRESTLER -> 0.6f; case STREET -> 0.3f; default -> 0.1f; }; }
}
