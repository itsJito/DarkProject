package dark.melee;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * A resident's persistent combat profile (GDD 4.18.3): the disciplines they know and how well, their competencies, and
 * their fighting habits. Generated once from the resident's stable id (generator version {@link #VERSION}), so streaming,
 * a reload or a change of clothes never regenerates a different fighter; what training and fights add since is kept on
 * top ({@link #gained}) and saved. Personality decides whether someone fights; this decides how well.
 */
public final class Profile {
    public static final int VERSION = 1;
    public final long id;
    public final Map<Discipline, Float> skill = new EnumMap<>(Discipline.class);
    /** Competencies (0..1): striking, kicking, grappling, defence, footwork, reaction, composure, ground. */
    public float striking, kicking, grappling, defence, footwork, reaction, composure, ground;
    /** Habits (0..1): how much they press, how much they wait to counter, how much they like to clinch. */
    public float pressure, counters, clinch;
    /** Southpaw: the right side leads. */
    public boolean southpaw;
    /** Experience earned since generation, per discipline (training, fights), saved. */
    public final Map<Discipline, Float> gained = new EnumMap<>(Discipline.class);

    Profile(long id) { this.id = id; }

    /** The best proficiency they have among the given disciplines (0..1). */
    public float best(java.util.Set<Discipline> ds) {
        float b = 0;
        for (var e : skill.entrySet()) if (ds.contains(e.getKey())) b = Math.max(b, e.getValue() + gained.getOrDefault(e.getKey(), 0f));
        return Math.min(1, b);
    }
    /** Overall proficiency: the best discipline, with a little from the others. */
    public float overall() {
        float best = 0, sum = 0;
        for (var e : skill.entrySet()) { float v = e.getValue() + gained.getOrDefault(e.getKey(), 0f); best = Math.max(best, v); sum += v; }
        return Math.min(1, best + 0.1f * (sum - best));
    }
    public Discipline main() {
        Discipline m = Discipline.UNTRAINED; float b = -1;
        for (var e : skill.entrySet()) if (e.getValue() > b) { b = e.getValue(); m = e.getKey(); }
        return m;
    }

    /**
     * Generates a profile from what the world knows of someone (their id, their line of work, their build): most people
     * have little or no training; police and soldiers have their service's training (at their own level, not granted by the
     * uniform); street criminals have fought; a few anywhere have trained in a sport.
     */
    public static Profile generate(long id, String work, boolean female, float fitness) {
        Profile p = new Profile(id);
        Random r = new Random(id * 0x9E3779B97F4A7C15L + VERSION);
        Discipline main;
        float level;
        switch (work == null ? "" : work) {
            case "police" -> { main = Discipline.POLICE_DT; level = 0.25f + 0.45f * r.nextFloat(); }
            case "military" -> { main = Discipline.MILITARY_CC; level = 0.35f + 0.45f * r.nextFloat(); }
            case "criminal" -> { main = Discipline.STREET; level = 0.2f + 0.5f * r.nextFloat(); }
            default -> {
                float roll = r.nextFloat();
                Discipline[] sport = {Discipline.BOXER, Discipline.KICKBOXER, Discipline.MUAY_THAI, Discipline.KARATE, Discipline.TAEKWONDO, Discipline.WRESTLER, Discipline.JUDO, Discipline.BJJ, Discipline.MMA};
                if (roll < 0.55f) { main = Discipline.UNTRAINED; level = 0.05f + 0.15f * r.nextFloat(); }
                else if (roll < 0.78f) { main = Discipline.STREET; level = 0.1f + 0.35f * r.nextFloat(); }
                else { main = sport[r.nextInt(sport.length)]; level = 0.15f + 0.6f * r.nextFloat() * r.nextFloat() + 0.25f * r.nextFloat(); }
            }
        }
        p.skill.put(main, Math.min(1, level));
        // a second string for some (a boxer who wrestled at school, an officer who boxes)
        if (main != Discipline.UNTRAINED && r.nextFloat() < 0.3f) {
            Discipline second = Discipline.values()[1 + r.nextInt(Discipline.values().length - 1)];
            if (second != main) p.skill.put(second, level * (0.3f + 0.4f * r.nextFloat()));
        }
        // everyone can throw an untrained punch
        p.skill.putIfAbsent(Discipline.UNTRAINED, 0.1f);
        float strikes = 0, kicks = 0, grapples = 0, defends = 0;
        for (var e : p.skill.entrySet()) {
            strikes = Math.max(strikes, e.getValue() * (0.4f + 0.6f * e.getKey().strikes()));
            kicks = Math.max(kicks, e.getValue() * e.getKey().kicks());
            grapples = Math.max(grapples, e.getValue() * (0.25f + 0.75f * e.getKey().grapples()));
            defends = Math.max(defends, e.getValue() * (0.3f + 0.7f * e.getKey().defends()));
        }
        float jitter = 0.08f;
        p.striking = clamp(strikes + jitter * (r.nextFloat() - 0.5f));
        p.kicking = clamp(kicks + jitter * (r.nextFloat() - 0.5f));
        p.grappling = clamp(grapples + jitter * (r.nextFloat() - 0.5f));
        p.defence = clamp(defends + jitter * (r.nextFloat() - 0.5f));
        p.ground = clamp(p.grappling * (main == Discipline.BJJ ? 1.2f : 0.8f));
        p.footwork = clamp(0.5f * (strikes + kicks) + 0.15f * fitness + jitter * (r.nextFloat() - 0.5f));
        p.reaction = clamp(0.2f + 0.6f * p.overall() + 0.2f * (r.nextFloat() - 0.5f));
        p.composure = clamp(0.25f + 0.55f * p.overall() + 0.3f * (r.nextFloat() - 0.5f));
        p.pressure = r.nextFloat(); p.counters = clamp(p.defence * r.nextFloat() * 1.4f); p.clinch = clamp(p.grappling * (0.5f + r.nextFloat()));
        p.southpaw = r.nextFloat() < 0.12f;
        return p;
    }
    static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

    Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (var e : gained.entrySet()) m.put(e.getKey().name(), e.getValue());
        return m;
    }
    void load(Map<String, Object> m) {
        gained.clear();
        for (var e : m.entrySet()) try { gained.put(Discipline.valueOf(e.getKey()), ((Number) e.getValue()).floatValue()); } catch (IllegalArgumentException ignored) {}
    }
}
