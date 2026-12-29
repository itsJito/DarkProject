package dark.life;

import dark.City;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;

/**
 * A resident's state of being: CONSCIOUS, UNCONSCIOUS (knocked out) or DEAD.
 *
 * <p>A fight with bare hands ends in a knockout, not a killing. The blow that would finish someone, or a clean shot to
 * the head of someone already hurt, puts them out cold. They drop limp where they stand and lie there, out of everything
 * (they do not think, see, hear or answer), for a time set by how hard and how often they were hit. Then they come round:
 * up off the ground slowly, groggy for a while (no fight in them). The blow takes the last two hours with it
 * ({@link #AMNESIA_MINUTES}): what they saw, heard, were told and meant to report in that time is gone - the knockout
 * itself and whoever did it included. What others saw is theirs, and kept.
 *
 * <p>Someone knocked out can still be hurt. A blow on an unconscious body is not a knockout again: it goes through, and
 * the resident can be brought down for good (Recovery's downed, then dead). DEAD covers both the downed and the finished:
 * neither moves or speaks; the downed may still be revived by a medic.
 */
public final class Consciousness {
    public enum State { CONSCIOUS, UNCONSCIOUS, DEAD }

    private final Rpg g;
    private final City city;
    /** The knocked out: id -> the spell. */
    final Map<Long, Out> out = new LinkedHashMap<>();
    /** Groggy after coming round: id -> until when. */
    final Map<Long, Double> groggy = new LinkedHashMap<>();
    public long knockouts, cameRound;
    /** How long a knockout lasts (s): the base, more for a harder blow, more again for each earlier knockout today. */
    public static final float OUT_MIN = 14, OUT_MAX = 75, GROGGY = 20;
    /** How much a knockout takes from the memory: the last two game hours. */
    public static final double AMNESIA_MINUTES = 2 * 60;
    public long forgotten;

    public Consciousness(Rpg g, City city) { this.g = g; this.city = city; }

    static final class Out {
        final long by; final double since; double until; int times;
        Out(long by, double since, double until) { this.by = by; this.since = since; this.until = until; }
    }

    public State state(Actor a) {
        if (a == null || !a.alive) return State.DEAD;
        return out.containsKey(a.id) ? State.UNCONSCIOUS : State.CONSCIOUS;
    }
    public boolean anyone() { return !out.isEmpty(); }
    public boolean unconscious(Actor a) { return a != null && a.alive && out.containsKey(a.id); }
    public boolean groggy(Actor a) { Double u = groggy.get(a.id); return u != null && g.time < u; }
    /** Seconds until someone knocked out comes round (0 if they are not out). */
    public float remaining(Actor a) { Out o = out.get(a.id); return o == null ? 0 : (float) Math.max(0, o.until - g.time); }

    /**
     * Whether a bare-handed blow about to be dealt knocks its target out instead of finishing them: a resident, awake,
     * the blow enough to take the last of their strength (or, struck in the head while already hurt, a clean shot).
     */
    public boolean wouldKnockOut(Actor a, Actor v, float dealt, boolean head) {
        if (!(v instanceof Npc n) || !n.alive || unconscious(n) || n.dummy) return false;
        if (dealt >= v.hp - 1e-3f) return true;
        if (!head || dealt <= 0) return false;
        // the chin: the more hurt they already are, and the bigger the blow against what they have left, the likelier
        float hurt = 1 - v.hp / Math.max(1, v.maxHp()), share = dealt / Math.max(1f, v.hp);
        float composure = city.melee.profile(v).composure;
        float chance = Math.max(0, (hurt - 0.35f) * 0.9f) * (0.5f + share) * (1.15f - 0.5f * composure);
        return g.roll(v.id * 977 + (long) (g.time * 1000), a.id) < Math.min(0.6f, chance);
    }

    /** Puts someone out cold: limp on the ground, everything stopped, for a spell set by how hard it was (s). */
    public void knockOut(Npc n, Actor by, float severity, float dx, float dz) {
        if (!n.alive || n.dummy) return;
        Out was = out.get(n.id);
        int times = was == null ? 0 : was.times;
        float seconds = Math.min(OUT_MAX, OUT_MIN + 30 * Math.max(0, Math.min(1, severity)) + 12 * times);
        Out o = new Out(by == null ? 0 : by.id, g.time, g.time + seconds);
        o.times = times + 1;
        out.put(n.id, o);
        n.unconsciousUntil = o.until;
        knockouts++;
        // everything they were doing stops: the fight, the walk, the talk, what was in their hands goes with them
        n.cs.cancel(); n.cs.blocking = false;
        n.cs.iframes = n.cs.dodgeT = 0;
        n.fightTarget = 0; n.hunt = null; n.hasGoalPos = false;
        g.interact.cancel(n, "knocked out");
        g.reactions.knockDown(n, dx, dz, 45f + 35f * severity, n.x - dx * 0.1f, n.y + n.height * 0.75f, n.z - dz * 0.1f);
        if (g.fx != null) g.fx.text("Knocked out", n.x, n.y + n.height + 0.5f, n.z, 0xFFFFC040);
        g.state.commit("KnockedOut", by == null ? 0 : by.id, n.id, rpg.world.Places.jurisdiction(n.x, n.z), 0,
                n.name + " knocked out" + (by == null ? "" : " by " + by.name) + String.format(" (%.0f s)", seconds));
        // whoever did it, and anyone watching who was fighting alongside, leaves an unconscious body be
        // cop was fighting them? cop cuffs them where they lie
        Npc officer = null;
        for (Actor a : g.actors()) if (a instanceof Npc m && m.fightTarget == n.id) {
            if (m.watch() && m.alive && !n.watch() && (officer == null || m.distTo(n) < officer.distTo(n))) officer = m;
            m.fightTarget = 0; m.nextThink = 0;
        }
        if (officer == null && by instanceof Npc bo && bo.watch() && !n.watch()) officer = bo;
        if (officer != null) city.apprehension.subdued(n, officer, "knocked out");
        if (by == g.player) city.adversaries.defeated(n, "a fight");
        forget(n, AMNESIA_MINUTES);
    }

    /**
     * Wipes the last stretch of someone's memory (game minutes): every account, rumor and grudge from it; what they had
     * noticed and were looking into; whoever they were squared up to or afraid of; the gun an officer saw on the player.
     */
    public int forget(Npc n, double minutes) {
        double since = g.state.minutes - minutes;
        int before = n.memories.size();
        n.memories.removeIf(m -> m.minutes >= since);
        int lost = before - n.memories.size();
        lost += n.aware.size();
        n.aware.clear();
        n.questioned.clear();
        n.investigation = null;
        n.provokedBy = 0; n.provokedUntil = -1; n.fearOf = 0;
        n.lookAt = 0; n.lookUntil = -1;
        // real seconds that stand for those game minutes (the clock's own rate now)
        double seconds = minutes / Math.max(1e-6, g.minuteRate());
        Object[] saw = city.forensics.seen.get(n.id);
        if (saw != null && saw.length > 1 && saw[1] instanceof Number at && at.doubleValue() >= g.time - seconds) city.forensics.seen.remove(n.id);
        forgotten += lost;
        g.state.commit("MemoryLost", 0, n.id, rpg.world.Places.jurisdiction(n.x, n.z), 0, String.format("%s loses the last %.0f hours (%d things)", n.name, minutes / 60, lost));
        return lost;
    }

    public void update(float dt) {
        if (out.isEmpty() && groggy.isEmpty()) return;
        List<Long> woke = new ArrayList<>();
        for (var e : out.entrySet()) {
            Actor a = g.actor(e.getKey());
            if (!(a instanceof Npc n) || !n.alive) { woke.add(e.getKey()); continue; }
            Out o = e.getValue();
            n.unconsciousUntil = o.until;   // the body is held down by the reactions while this is ahead
            // Simon: out cold, and she got up and stood there like a bus stop. The body does that by itself unless it's told
            if (n.ragdoll != 0 && g.time < o.until) g.game.commands().ragdollControl(n.ragdoll, astratto.bridge.AstrattoNative.CONTROL_STAY_DOWN, 1);
            if (g.time >= o.until) { woke.add(n.id); comeRound(n, o); }
        }
        for (long id : woke) out.remove(id);
        groggy.values().removeIf(u -> g.time > u);
    }

    /** Coming round: slowly up, groggy for a while, with no memory of what happened (nor of the hours before it). */
    void comeRound(Npc n, Out o) {
        n.unconsciousUntil = -1;
        cameRound++;
        groggy.put(n.id, g.time + GROGGY);
        n.cs.staggered = 1.2f;
        n.stamina = Math.min(n.stamina, n.maxStamina() * 0.3f);
        n.nextThink = 0;
        g.state.commit("CameRound", o.by, n.id, rpg.world.Places.jurisdiction(n.x, n.z), 0, n.name + " comes round");
        // the hours lost stay lost: anything noticed while out cold is not kept either
        n.aware.clear();
    }

    /** Someone who died while knocked out is no longer out (the dead are DEAD). */
    /** Brings someone round sooner (smelling salts, a medic, a check): out for at most this long more (s). */
    public void wakeIn(Actor a, double seconds) { Out o = out.get(a.id); if (o != null) o.until = Math.min(o.until, g.time + seconds); }

    public void died(Actor a) { out.remove(a.id); groggy.remove(a.id); a.unconsciousUntil = -1; }

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (var e : out.entrySet()) {
            Out o = e.getValue();
            m.put(String.valueOf(e.getKey()), List.of(o.by, Math.max(1, o.until - g.time), o.times));
        }
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        out.clear(); groggy.clear();
        for (var e : m.entrySet()) {
            var l = (List<Object>) e.getValue();
            long id = Long.parseLong(e.getKey());
            Out o = new Out(((Number) l.get(0)).longValue(), g.time, g.time + ((Number) l.get(1)).doubleValue());
            o.times = ((Number) l.get(2)).intValue();
            out.put(id, o);
            // the body is put down again where it lies
            if (g.actor(id) instanceof Npc n && n.alive) { n.unconsciousUntil = o.until; g.reactions.knockDown(n, 0, 1, 60, n.x, n.y + 1.5f, n.z); }
        }
    }
}
