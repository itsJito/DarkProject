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
 * there lately. Its severity sorts it into three steps, and each resident who sees it reacts once at the step they saw:
 * <ol>
 * <li><b>Uneasy</b> (some blood): they stop and look, say so, and remember it - a story to tell, nothing more.</li>
 * <li><b>Alarmed</b> (a body, a lot of blood, or blood and gunfire): they back away from it, say someone should call the
 *     police, and the call is made: an open case nearby gets the report, otherwise the police hear of the body.</li>
 * <li><b>Panicked</b> (several bodies, or a body with gunfire): they scream and run; anyone close enough to hear the
 *     scream runs too; the open case's scene is widened and secured, and the call goes in as urgent.</li>
 * </ol>
 * Police, soldiers, medics and anyone already fighting are not witnesses here; the law reads the same scene through its
 * own tasks. Every reaction comes from something the resident can see from where they stand.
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
    public record Scene(float x, float y, float z, float blood, int bodies, int fresh, int shots, float severity, long anchor) {
        public Step step() { return severity >= PANICKED ? Step.PANICKED : severity >= ALARMED ? Step.ALARMED : severity > 0.4f ? Step.UNEASY : Step.NONE; }
    }

    private final Rpg g;
    private final City city;
    private float clock;
    /** The step each resident last reacted at, per scene cell (so a worse scene is reacted to again; the same one is not). */
    final Map<Long, Map<Long, Step>> reacted = new HashMap<>();
    public int uneasy, alarmed, panicked, reports, screams;
    public final List<Scene> lastScenes = new ArrayList<>();

    public Alarm(Rpg g, City city) { this.g = g; this.city = city; }

    public void update(float dt) {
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
        record Seed(float x, float y, float z, dark.life.Remains.Body body) {}
        List<Seed> seeds = new ArrayList<>();
        for (Npc n : g.npcs) {
            if (n.alive || !n.loaded) continue;
            var b = city.remains.of(n);
            if (b != null && b.phase.ordinal() <= dark.life.Remains.Phase.ASSIGNED.ordinal()) seeds.add(new Seed(n.x, n.y, n.z, b));
        }
        for (Gore.Evidence e : g.gore.evidence) if (e.kind == Gore.Kind.BLOOD && e.size >= 0.25f) seeds.add(new Seed(e.x, e.y, e.z, null));
        boolean[] used = new boolean[seeds.size()];
        for (int i = 0; i < seeds.size(); i++) {
            if (used[i]) continue;
            Seed c = seeds.get(i);
            float blood = 0; int bodies = 0, fresh = 0; long anchor = c.body() == null ? 0 : c.body().npc;
            for (int j = i; j < seeds.size(); j++) {
                Seed o = seeds.get(j);
                if (used[j] || Math.hypot(o.x() - c.x(), o.z() - c.z()) > GATHER) continue;
                used[j] = true;
                if (o.body() != null) {
                    bodies++;
                    if (anchor == 0) anchor = o.body().npc;
                    if (g.state.minutes - o.body().diedAt < FRESH) fresh++;
                }
            }
            for (Gore.Evidence e : g.gore.evidence) if (e.kind == Gore.Kind.BLOOD && Math.hypot(e.x - c.x(), e.z - c.z()) <= GATHER) blood += e.size;
            int shots = city.firearms.shotsNear(c.x(), c.z(), 30, SHOTS);
            float severity = Math.min(3, blood * 0.8f) + bodies * 3 + fresh * 1.5f + (bodies + (blood > 0.5f ? 1 : 0) > 0 ? Math.min(4, shots) * 0.9f : 0);
            out.add(new Scene(c.x(), c.y(), c.z(), blood, bodies, fresh, shots, severity, anchor));
        }
        return out;
    }

    /** Everyone who sees the scene from where they stand, reacting at the step they see (once per step). */
    public void witnesses(Scene s) {
        long cell = ((long) Math.floor(s.x() / GATHER) << 32) ^ ((long) Math.floor(s.z() / GATHER) & 0xFFFFFFFFL);
        Step step = s.step();
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.asleep() || n.watch() || n.soldier || n.combatant() || n.fightTarget != 0 || n.role == Npc.Role.MEDIC) continue;
            if (n.companionOf != 0 || n.duty != null || g.law.inCustody(n)) continue;
            double d = Math.hypot(n.x - s.x(), n.z - s.z());
            if (d > NOTICE || !looking(n, s)) continue;
            Map<Long, Step> mine = reacted.computeIfAbsent(n.id, k -> new HashMap<>());
            Step before = mine.getOrDefault(cell, Step.NONE);
            if (before.ordinal() >= step.ordinal()) continue;
            mine.put(cell, step);
            react(n, s, step);
        }
    }

    /** Whether a resident sees the scene: in front of them and with a clear line to it. */
    boolean looking(Npc n, Scene s) {
        float dx = s.x() - n.x, dz = s.z() - n.z;
        double d = Math.max(0.01, Math.hypot(dx, dz));
        double fx = -Math.sin(n.yaw), fz = -Math.cos(n.yaw);
        if ((dx * fx + dz * fz) / d < -0.1) return false;   // behind them
        return g.vox.sight(n.x, n.eyeY(), n.z, s.x(), s.y() + 0.3f, s.z());
    }

    void react(Npc n, Scene s, Step step) {
        String where = DevCity.CITY;
        float off = (float) Math.hypot(n.x - s.x(), n.z - s.z());
        city.life.motives.feel(n, s.anchor() != 0 ? s.anchor() : Float.floatToIntBits(s.x()), step == Step.PANICKED ? Motives.Impact.HIGH : step == Step.ALARMED ? Motives.Impact.MEDIUM : Motives.Impact.MEDIUM_LOW, off, 1);
        switch (step) {
            case UNEASY -> {
                uneasy++;
                n.yaw = (float) Math.atan2(-(s.x() - n.x), -(s.z() - n.z));
                say(n, pick(n, "Is that blood?", "Somebody got hurt here.", "Oh God. That's blood.", "That's not paint, is it.", "Mind where you step.", "What the hell happened here?", "That's fresh. That's still wet."));
                n.remember(new Memory("SAW_BLOOD", 0, 0, where, g.state.minutes, 1, "saw", 0, 0, "saw blood on the ground"), 24);
            }
            case ALARMED -> {
                alarmed++;
                if (city.roles.tight(n.id)) { keepWalking(n, s); break; }
                if (temperamental(n, s)) break;
                fear(n, s, 0);
                say(n, s.bodies() > 0 ? pick(n, "Oh my God. Someone call the police!", "Are they - are they dead?", "Somebody call 911!") : pick(n, "That's a lot of blood. I'm calling the cops.", "Something bad happened here."));
                n.remember(new Memory(s.bodies() > 0 ? "FOUND_BODY" : "SAW_BLOOD", 0, s.anchor(), where, g.state.minutes, 2, "saw", 0, 0, s.bodies() > 0 ? "found a body" : "saw a lot of blood"), 24);
                report(n, s, false);
            }
            case PANICKED -> {
                panicked++;
                fear(n, s, 0);
                if (city.roles.tight(n.id)) { keepWalking(n, s); break; }
                say(n, s.bodies() > 0 ? pick(n, "Run! Everybody run!", "Oh God, oh God - they're dead!", "Get out of here!")
                        : pick(n, "Somebody's shooting! Run!", "Get down! Get out of here!", "Oh God - all that blood. Run!"));
                n.remember(new Memory("FOUND_BODY", 0, s.anchor(), where, g.state.minutes, 3, "saw", 0, 0, "saw a massacre"), 48);
                report(n, s, true);
                // the scream carries: anyone near enough to hear it runs too, without needing to see why
                screams++;
                for (Npc o : g.npcs) {
                    if (o == n || !o.alive || !o.loaded || o.watch() || o.soldier || o.combatant() || o.duty != null || o.companionOf != 0) continue;
                    if (o.distTo(n) > SCREAM || o.fearOf != 0 && g.time - o.fearSeenAt < 10) continue;
                    fear(o, s, 2);
                }
            }
            default -> { }
        }
    }

    /** One of a crew: seen it, not said it, not stopping. */
    private void keepWalking(Npc n, Scene s) {
        // nobody plays it cool with his hands up, or while it's still going off
        if (!city.apprehension.surrendered(n.id) && n.fightTarget == 0 && city.firearms.shotsNear(n.x, n.z, 45, 12) == 0)
            say(n, s.bodies() > 0 ? "There's a body here. We were never here." : pick(n, "Not our problem. Walk.", "I didn't see nothing."));
        n.remember(new Memory(s.bodies() > 0 ? "FOUND_BODY" : "SAW_BLOOD", 0, s.anchor(), DevCity.CITY, g.state.minutes, 2, "saw", 0, 0, s.bodies() > 0 ? "found a body" : "saw a lot of blood"), 24);
    }

    /** How many found a scene and did what their temperament leans to, by objective (for the checks). */
    public final java.util.EnumMap<dark.social.Temperament.Objective, Integer> leanings = new java.util.EnumMap<>(dark.social.Temperament.Objective.class);
    /**
     * Someone comes on blood or a body and does what they're like, not what everyone does: the worried ring it in and
     * back off (the old default), the avoidant walk away and keep out of it, the nosy and the pragmatic stand and look
     * before they call, the protective go over to see if anyone can be helped, the hotheads get angry, and the
     * unflappable just call it in. True when handled here.
     */
    boolean temperamental(Npc n, Scene s) {
        var tp = dark.social.Temperament.of(n);
        var o = tp.objective;
        String where = DevCity.CITY;
        boolean body = s.bodies() > 0;
        Memory seen = new Memory(body ? "FOUND_BODY" : "SAW_BLOOD", 0, s.anchor(), where, g.state.minutes, 2, "saw", 0, 0, body ? "found a body" : "saw a lot of blood");
        float dx = s.x() - n.x, dz = s.z() - n.z, d = (float) Math.max(0.1, Math.hypot(dx, dz));
        // what comes out is theirs. What they do about it splits further down
        java.util.function.UnaryOperator<String> own = l -> dark.social.Ways.line(n, "scene", l);
        switch (o) {
            case WITHDRAW -> {
                say(n, own.apply(pick(n, "I didn't see anything.", "Not my business. Not my business.", "I'm getting out of here.")));
                n.remember(seen, 24);
                fear(n, s, 0);
            }
            case OBSERVE -> {
                n.yaw = n.wantYaw = (float) Math.atan2(-dx, -dz);
                n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, n.x + dx / d * lean(tp, d), n.z + dz / d * lean(tp, d), n.yaw, false, g.time + (tp == dark.social.Temperament.CURIOUS ? 11 : 6), "staring at a scene");
                say(n, own.apply(body ? pick(n, "Is that... is that a body?", "Hey. Hey, is that guy okay?", "Jesus. Look at that.") : pick(n, "That's not paint.", "Huh. That's a lot of blood.", "Something went down here.")));
                n.remember(seen, 24);
                if (tp != dark.social.Temperament.GUARDED) report(n, s, false);   // he saw it. He's not saying he saw it
            }
            case DEFEND, DEFUSE -> {
                if (body) {
                    float stop = Math.max(0, d - 2.5f);
                    n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, n.x + dx / d * stop, n.z + dz / d * stop, Float.NaN, tp == dark.social.Temperament.PROTECTIVE || tp == dark.social.Temperament.ASSERTIVE, g.time + (tp == dark.social.Temperament.PATIENT || tp == dark.social.Temperament.RESOLUTE ? 25 : 10), "going to check on someone");
                    say(n, own.apply(pick(n, "Hey - hey, are you okay?", "Can you hear me? Hang on!", "Somebody help me here!")));
                } else say(n, own.apply(pick(n, "Is someone hurt? Hello?", "Anyone need help?", "Whose blood is this?")));
                n.remember(seen, 24);
                report(n, s, false);
            }
            case CONFRONT -> {
                say(n, own.apply(pick(n, "Who the hell did this?!", "Somebody's gonna pay for this.", "Are you kidding me? Here?")));
                n.remember(seen, 24);
                report(n, s, false);
            }
            case CONTINUE, OWN_GOAL -> {
                say(n, own.apply(pick(n, "Okay. Okay. I'm calling it in.", "Stay calm. Calling the police.", "Right. 911, then.")));
                n.remember(seen, 24);
                report(n, s, false);
            }
            default -> { return false; }   // REPORT and COMPLY: the frightened default
        }
        leanings.merge(o, 1, Integer::sum);
        return true;
    }

    /** The nosy one goes for a better look. The other two are fine from here. */
    private static float lean(dark.social.Temperament t, float d) { return t == dark.social.Temperament.CURIOUS ? Math.max(0, d - 3) : 0; }
    /** Away from the scene: fear of what lies there (the body, or the person who bled). */
    void fear(Npc n, Scene s, float lag) {
        if (n.fightTarget != 0 && g.time < n.provokedUntil) return;   // in a fight of their own: no running from its noise
        // nor from their own work: the one who did the shooting (or whose blood it is) does not run screaming from it - what
        // they do next is theirs (fight, get away, hide from the police), not a bystander's panic
        if (s.anchor() == n.id || city.policeArms.firedRecently(n)) return;
        n.fearOf = s.anchor() != 0 ? s.anchor() : n.id;
        n.fearX = s.x(); n.fearZ = s.z(); n.fearSeenAt = g.time - lag; n.hideSet = false; n.nextThink = 0;
    }

    /** The call: the open case nearest the scene hears of it; a body with no case is reported to the dead's own record. */
    void report(Npc n, Scene s, boolean urgent) {
        if (city.roles.tight(n.id)) return;
        dark.law.Enforcement.Incident best = null; double near = 40;
        for (var in : city.enforcement.incidents.values()) {
            if (in.pursuit == dark.law.Enforcement.Pursuit.RESOLVED) continue;
            double d = Math.hypot(in.x - s.x(), in.z - s.z());
            if (d < near && g.state.minutes - in.minutes < 240) { near = d; best = in; }
        }
        // A witness of the attack can describe it on the same emergency call. Someone
        // who only discovered the body must never learn the attacker's identity here.
        boolean identified=false;
        for (Memory m:List.copyOf(n.memories)) {
            if (!"MURDER".equals(m.kind) || !rpg.ai.Brain.canReport(g,n,m)) continue;
            var incident=city.enforcement.incidents.get(m.eventId);
            if (incident==null || incident.pursuit==dark.law.Enforcement.Pursuit.RESOLVED
                    || Math.hypot(incident.x-s.x(),incident.z-s.z())>GATHER
                    || g.state.minutes-incident.minutes>FRESH) continue;
            Npc officer=g.ai.lawmanTo(m.jurisdiction,n);
            if (officer==null) continue;
            g.law.report(n,m,officer,true);
            if (m.reported) {
                best=incident;
                reports++;
                identified=true;
                break;
            }
        }
        if (best != null) {
            if (!identified && city.enforcement.anonymous(best.id, urgent ? "a resident panicking at a scene" : "a resident who came upon a scene")) reports++;
            if (urgent) city.enforcement.escalate(best, s.severity(), s.x(), s.z());
        }
        if (s.bodies() > 0) reports += city.remains.reportNear(s.x(), s.z(), GATHER) > 0 ? 1 : 0;
    }

    void say(Npc n, String line) { if (n.speech == null && g.ai != null) g.ai.say(n, line); }
    static String pick(Npc n, String... lines) { return lines[(int) Math.floorMod(n.id, (long) lines.length)]; }

    /** The worst step anywhere right now (for the checks and the developer display). */
    public Step worst() { Step w = Step.NONE; for (Scene s : lastScenes) if (s.step().ordinal() > w.ordinal()) w = s.step(); return w; }
}
