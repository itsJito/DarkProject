package rpg.ai;

import rpg.Rpg;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * (0.5.1, gamefixes: systems interconnected - death, the household and the day) A death felt by those who lived and
 * worked with the dead. When a townsperson dies, the people who shared their home (the census's) and their place of
 * work learn of it as they would: seeing it happen or the body lie there, the body being found, or - at the latest - by
 * the next morning, when they are missed. Each then carries the loss as a memory ("LOSS", kept with the save): for a
 * day or two they go about with the head down and a slower step, say so when spoken to, and the household go once to
 * stand at the grave. It fades over three days. Outlaws who come back (Bandit, Brute) are mourned by nobody.
 */
public final class Grief {
    private final Rpg g;
    /** The dead already reckoned with (by id), and those not yet told of a death. */
    private final Set<Long> reckoned = new HashSet<>();
    private final List<Pending> pending = new ArrayList<>();
    private double nextLook;
    private boolean primed;

    /** One mourner yet to learn of a death: the dead, how close they were (1 household, 0.5 work), and when it happened (game minutes). */
    private record Pending(long mourner, long dead, float depth, double at, String how) {}

    /** How long a loss is felt (game minutes) and how near (m) one sees a death or a body for oneself. */
    static final double FELT = rpg.Tuning.f("grief.minutes", 4320f);
    static final float SEES = rpg.Tuning.f("grief.sees", 22f);

    Grief(Rpg g) { this.g = g; }

    /** A save has been loaded: the dead in it are taken as already reckoned with (their mourners' memories came with it). */
    public void loaded() { primed = false; reckoned.clear(); pending.clear(); }

    /** Every couple of seconds: new deaths taken in, and the news reaching those it is due to. */
    void update() {
        if (g.time < nextLook) return;
        nextLook = g.time + 2;
        // (a save loaded: everyone already dead is reckoned with - their mourners carry the memory already, or never will)
        if (!primed) { primed = true; for (Npc n : g.npcs) if (!n.alive) reckoned.add(n.id); }
        for (Npc dead : g.npcs) {
            if (dead.alive || !reckoned.add(dead.id) || dead.role == Npc.Role.MUGGER || dead.role == Npc.Role.THUG) continue;
            String home = dead.homeStructure, work = workplace(dead);
            for (Npc o : g.npcs) {
                if (o == dead || !o.alive) continue;
                String oHome = o.homeStructure, oWork = workplace(o);
                float depth = home != null && home.equals(oHome) ? 1f : work != null && work.equals(oWork) && !work.equals(oHome) ? 0.5f : 0f;
                if (depth > 0) pending.add(new Pending(o.id, dead.id, depth, g.state.minutes, depth >= 1 ? "household" : "work"));
            }
        }
        if (pending.isEmpty()) return;
        double now = g.state.minutes;
        for (var it = pending.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (!(g.actor(p.mourner) instanceof Npc m) || !m.alive) { it.remove(); continue; }
            Npc dead = g.actor(p.dead) instanceof Npc d ? d : null;
            boolean seen = dead != null && m.loaded && m.distTo(dead) < SEES && ai().canSee(m, dead);
            boolean found = dead != null && found(dead);
            boolean missed = now >= nextMorning(p.at);
            if (!seen && !found && !missed) continue;
            it.remove();
            told(m, p.dead, p.depth, p.how, seen ? "saw it" : found ? "the body was found" : "they were missed");
        }
    }

    /** The loss taken in: a memory of it (kept with the save), a word in the diary. */
    void told(Npc m, long dead, float depth, String how, String learned) {
        for (Memory k : m.memories) if (k.kind.equals("LOSS") && k.subject == dead) return;
        Memory loss = new Memory("LOSS", dead, dead, m.homeJurisdiction, g.state.minutes, depth, "personal", 0, 0, how);
        m.memories.add(loss);
        m.diary.note(g.state.minutes, "lost " + g.nameOf(dead) + " (" + learned + ")");
        m.nextThink = 0;
    }

    /** How heavily someone carries a loss now, 0..1: the nearest, freshest one - full the first day, then easing away. */
    public static float level(Rpg g, Npc n) {
        float best = 0;
        for (Memory k : n.memories) {
            if (!k.kind.equals("LOSS")) continue;
            double age = g.state.minutes - k.minutes;
            if (age < 0 || age > FELT) continue;
            float fade = age < 1440 ? 1f : (float) (1 - (age - 1440) / (FELT - 1440));
            best = Math.max(best, k.confidence * fade);
        }
        return best;
    }

    /** The loss a person has yet to pay their respects to at the grave (their household's), or null. */
    static Memory unvisited(Rpg g, Npc n) {
        for (Memory k : n.memories) if (k.kind.equals("LOSS") && !k.reported && k.confidence >= 1 && g.state.minutes - k.minutes < FELT) return k;
        return null;
    }

    /** Whose loss weighs on them most now (for what they say), or null. */
    public static String mourned(Rpg g, Npc n) {
        Memory best = null; float bl = 0;
        for (Memory k : n.memories) {
            if (!k.kind.equals("LOSS") || g.state.minutes - k.minutes > FELT) continue;
            if (k.confidence > bl) { bl = k.confidence; best = k; }
        }
        return best == null ? null : g.nameOf(best.subject);
    }

    /** Whether a death is known about: somebody found the body (a memory of the killing, its victim this one), or it has been taken up and buried. */
    private boolean found(Npc dead) {
        if (dead.corpse == 0 && dead.ragdoll == 0) return true;
        for (Npc o : g.npcs) if (o.alive) for (Memory k : o.memories) if (k.kind.equals("MURDER") && k.victim == dead.id) return true;
        return false;
    }

    private double nextMorning(double at) {
        double day = Math.floor(at / 1440) * 1440;
        double morning = day + 7 * 60;
        return at < morning ? morning : morning + 1440;
    }

    private AiSystem ai() { return g.ai; }

    /** The place someone works: the city place their post stands in (null: none, or out in the open). */
    private static String workplace(Npc n) {
        if (!Float.isFinite(n.postX)) return null;
        var p = dark.world.DevCity.placeAt(n.postX, n.postZ);
        return p == null ? null : p.id;
    }
}
