package dark.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import dark.City;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.ai.Memory;
import rpg.ai.Npc;
import rpg.combat.Gore;

/**
 * How bad a scene looks, and what the people who come upon it do about it (gamefixes: escalate fear, reporting and the
 * law's response by visible blood, fresh or multiple bodies, gunfire and the severity of the violence).
 *
 * <p>A scene is what is actually on the ground: blood (by how much), the dead (fresh ones count more) and shots fired
 * there lately. Its severity sorts it into three steps, and each resident who can actually see it takes it in once at the
 * step they saw. What taking it in looks like, and what they do after, is {@link Shock}'s job.
 * Police, soldiers, medics and anyone already fighting are not witnesses here; the law reads the same scene its own way.
 */
public final class Alarm {
    public enum Step { NONE, UNEASY, ALARMED, PANICKED }
    /** How far a scene's evidence is gathered (m), how far a resident notices it (m), how far a scream carries (m). */
    static final float GATHER = 6, NOTICE = 16, SCREAM = 14;
    /** Severity thresholds for each step. */
    static final float ALARMED = 3, PANICKED = 6.5f;
    /** Seconds between looks; how recent gunfire counts (s); how long a dead body counts as fresh (game minutes). */
    static final float EVERY = 0.5f;
    static final double SHOTS = 90, FRESH = 30;

    /** A scene as it stands: where, how bad, and what makes it so. */
    public record Scene(float x, float y, float z, float blood, int bodies, int fresh, int limbs, int shots, float severity, long about) {
        public Step step() { return severity >= PANICKED ? Step.PANICKED : severity >= ALARMED ? Step.ALARMED : severity > 0.4f ? Step.UNEASY : Step.NONE; }
    }

    private final Rpg g;
    private final City city;
    private float clock;
    /** The step each resident last reacted at, per scene cell (so a worse scene is reacted to again; the same one is not). */
    final Map<Long, Map<Long, Step>> reacted = new HashMap<>();
    public int uneasy, alarmed, panicked, reports;
    public final Shock shock;
    public final List<Scene> lastScenes = new ArrayList<>();

    public Alarm(Rpg g, City city) { this.g = g; this.city = city; shock = new Shock(g, city); }

    public void update(float dt) {
        shock.update(dt);
        clock += dt;
        if (clock < EVERY) return;
        clock = 0;
        if (reacted.size() > 3000) reacted.clear();
        lastScenes.clear();
        lastScenes.addAll(scenes());
        for (Scene s : lastScenes) if (s.step() != Step.NONE) witnesses(s);
    }

    /** The scenes on the ground now: blood and bodies gathered into clusters, with the shots fired round each lately. */
    public List<Scene> scenes() {
        List<Scene> out = new ArrayList<>();
        if (g.gore == null) return out;
        // the dead lie where they fell; blood where it was spilt (a seed keeps the body itself, never its id in a float)
        record Seed(float x, float y, float z, boolean body, boolean fresh, long from) {}
        List<Seed> seeds = new ArrayList<>();
        for (Npc n : g.npcs) {
            if (n.alive || !n.loaded) continue;
            var b = city.remains.of(n);
            // the ambulance may still save him, but nobody on the pavement knows that. He looks as dead as the next one
            boolean down = city.recovery.isDowned(n);
            if (down || b != null && b.phase.ordinal() <= dark.life.Remains.Phase.ASSIGNED.ordinal()) seeds.add(new Seed(n.x, n.y, n.z, true, down || g.state.minutes - b.diedAt < FRESH, n.id));
        }
        for (Gore.Evidence e : g.gore.evidence) if (e.kind == Gore.Kind.LIMB || e.kind == Gore.Kind.BLOOD && e.size >= 0.25f) seeds.add(new Seed(e.x, e.y, e.z, false, false, e.source));
        boolean[] used = new boolean[seeds.size()];
        for (int i = 0; i < seeds.size(); i++) {
            if (used[i]) continue;
            Seed c = seeds.get(i);
            float blood = 0; int bodies = 0, fresh = 0, limbs = 0; long about = c.from();
            for (int j = i; j < seeds.size(); j++) {
                Seed o = seeds.get(j);
                if (used[j] || Math.hypot(o.x() - c.x(), o.z() - c.z()) > GATHER) continue;
                used[j] = true;
                if (o.body()) {
                    bodies++;
                    if (about == 0) about = o.from();
                    if (o.fresh()) fresh++;
                }
            }
            for (Gore.Evidence e : g.gore.evidence) if (Math.hypot(e.x - c.x(), e.z - c.z()) <= GATHER) { if (e.kind == Gore.Kind.BLOOD) blood += e.size; else if (e.kind == Gore.Kind.LIMB) limbs++; }
            int shots = city.firearms.shotsNear(c.x(), c.z(), 30, SHOTS);
            float severity = Math.min(3, blood * 0.8f) + bodies * 3 + fresh * 1.5f + Math.min(2, limbs) * 3 + (bodies + (blood > 0.5f ? 1 : 0) > 0 ? Math.min(4, shots) * 0.9f : 0);
            out.add(new Scene(c.x(), c.y(), c.z(), blood, bodies, fresh, limbs, shots, severity, about));
        }
        return out;
    }

    /** Everyone who sees the scene from where they stand, reacting at the step they see (once per step). */
    public void witnesses(Scene s) {
        long cell = ((long) Math.floor(s.x() / GATHER) << 32) ^ ((long) Math.floor(s.z() / GATHER) & 0xFFFFFFFFL);
        Step step = s.step();
        for (Npc n : g.npcs) {
            if (!civilian(n) || n.fearOf != 0) continue;
            double d = Math.hypot(n.x - s.x(), n.z - s.z());
            if (d > NOTICE || !looking(n, s)) continue;
            Map<Long, Step> mine = reacted.computeIfAbsent(n.id, k -> new HashMap<>());
            Step before = mine.getOrDefault(cell, Step.NONE);
            if (before.ordinal() >= step.ordinal()) continue;
            mine.put(cell, step);
            // whoever did it knows, and so does anybody whose own blood it is
            if (s.about() == n.id || city.policeArms.firedRecently(n) || did(n, s)) continue;
            if (city.roles.tight(n.id)) { count(step); keepWalking(n, s); } else if (!shock.see(n, s, step)) mine.put(cell, before);
        }
    }

    /** Whether a resident sees the scene: in front of them and with a clear line to it. */
    boolean looking(Npc n, Scene s) {
        float dx = s.x() - n.x, dz = s.z() - n.z;
        double d = Math.max(0.01, Math.hypot(dx, dz));
        double fx = -Math.sin(n.yaw), fz = -Math.cos(n.yaw);
        if ((dx * fx + dz * fz) / d < 0.15) return false;   // behind them, or as good as
        // and in the dark they walk straight past it
        if (g.ai.stealth.light(s.x(), s.y() + 0.2f, s.z()) * 1.5f < 0.18f && d > 2) return false;
        return g.vox.sight(n.x, n.eyeY(), n.z, s.x(), s.y() + 0.3f, s.z());
    }
    private boolean did(Npc n, Scene s) {
        for (Gore.Evidence e : g.gore.evidence) if (e.culprit == n.id && Math.hypot(e.x - s.x(), e.z - s.z()) <= GATHER) return true;
        return false;
    }

    /** Somebody ordinary, with nothing better to do than notice. */
    boolean civilian(Npc n) {
        return n.alive && n.loaded && !n.asleep() && !n.watch() && !n.soldier && !n.combatant() && n.fightTarget == 0 && n.role != Npc.Role.MEDIC
                && n.companionOf == 0 && (n.duty == null || shock.listening(n)) && n.restraint == 0 && !g.law.inCustody(n) && !city.ems.onCrew(n);
    }
    void count(Step s) { switch (s) { case UNEASY -> uneasy++; case ALARMED -> alarmed++; case PANICKED -> panicked++; default -> { } } }

    /** One of a crew: seen it, not said it, not stopping. */
    private void keepWalking(Npc n, Scene s) {
        // nobody plays it cool with his hands up, or while it's still going off
        if (n.speech == null && !city.apprehension.surrendered(n.id) && city.firearms.shotsNear(n.x, n.z, 45, 12) == 0)
            g.ai.say(n, s.bodies() > 0 ? "There's a body here. We were never here." : n.id % 2 == 0 ? "Not our problem. Walk." : "I didn't see nothing.");
        n.remember(new Memory(s.bodies() > 0 ? "FOUND_BODY" : "SAW_BLOOD", 0, s.about(), DevCity.CITY, g.state.minutes, 2, "saw", 0, 0, s.bodies() > 0 ? "found a body" : "saw a lot of blood"), Npc.MEMORIES);
    }

    /** Somebody's call about a find got through: the open case nearest it hears of it, and so does whoever collects the dead. */
    void reported(Npc n, Memory m) {
        Gore.Evidence at = null;
        for (Gore.Evidence e : g.gore.evidence) if (e.id == m.eventId || at == null && e.source == m.victim && m.victim != 0) at = e;
        float x = at == null ? n.x : at.x, z = at == null ? n.z : at.z;
        dark.law.Enforcement.Incident best = null; double near = 40;
        for (var in : city.enforcement.incidents.values()) {
            double d = Math.hypot(in.x - x, in.z - z);
            if (in.pursuit != dark.law.Enforcement.Pursuit.RESOLVED && d < near && g.state.minutes - in.minutes < 240) { near = d; best = in; }
        }
        Scene now = null;
        for (Scene s : lastScenes) if (Math.hypot(s.x() - x, s.z() - z) <= GATHER) now = s;
        boolean urgent = now != null && now.step() == Step.PANICKED;
        if (best != null) {
            city.enforcement.anonymous(best.id, urgent ? "a resident panicking at a scene" : "a resident who came upon a scene");
            if (urgent) city.enforcement.escalate(best, now.severity(), x, z);
        }
        city.remains.reportNear(x, z, GATHER);
        reports++;
    }

    /** The worst step anywhere right now (for the checks and the developer display). */
    public Step worst() { Step w = Step.NONE; for (Scene s : lastScenes) if (s.step().ordinal() > w.ordinal()) w = s.step(); return w; }
}
