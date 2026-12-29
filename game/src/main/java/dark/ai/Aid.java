package dark.ai;

import dark.City;
import dark.life.Ems;
import dark.social.Temperament;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.render.Faces;

/**
 * Simon: somebody's bleeding on the pavement and one person out of ten gets on their knees in it. They ring it in, keep
 * their hands on the hole, and don't fuck off until the medics have him or he's sat up asking what day it is.
 */
public final class Aid {
    public enum Step { COMING, HOLDING, HANDED_OVER }
    public static final class Help {
        public final Npc by, who; public final boolean bleeding; public final double since;
        public Step step = Step.COMING; double at, talk; boolean rang, late;
        /** Seconds with their hands on it. */
        public double held;
        Help(Npc by, Npc who, boolean bleeding, double now) { this.by = by; this.who = who; this.bleeding = bleeding; since = at = now; }
    }
    private static final String WHY = "helping somebody who's hurt";
    /** How far off anybody bothers (m), and how kind you've got to be. */
    static final float NEAR = 16, KIND = .25f;

    private final Rpg g; private final City city;
    public final Map<Long, Help> helps = new LinkedHashMap<>();
    private double nextLook;
    /** When each of them hit the deck. You hear that, whichever way you're walking. */
    private final Map<Long, Double> thud = new java.util.HashMap<>(); static final float HEARD = 13;
    /** For the checks. */
    public int came, stayed, thanked, lost; public static boolean trace;

    Aid(Rpg g, City city) { this.g = g; this.city = city; }
    public void forget() { for (Help h : helps.values()) let(h.by); helps.clear(); thud.clear(); nextLook = 0; }
    public Help of(Npc n) { for (Help h : helps.values()) if (h.by == n) return h; return null; }

    /** Down but not done: something a pair of hands can still fix. */
    public boolean saveable(Npc v) { return v != null && (city.recovery.revivable(v) || v.alive && city.consciousness.unconscious(v)); }
    /** Whoever did it is still stood there, or it's still going off. Kind isn't stupid. */
    private boolean safe(Npc v) {
        if (city.firearms.shotsNear(v.x, v.z, 30, 12) > 0) return false;
        for (Actor a : g.actors()) if (a != v && a.alive && a.distTo(v) < 12 && (a instanceof Npc m && m.loaded && m.fightTarget != 0 && !m.watch() || a.id == v.cs.lastAttacker && a.main() != null && !a.main().natural && !a.sheathed)) return false;
        return true;
    }
    /** What it takes to go over there: some nerve, some heart, and not being scared out of your mind. */
    float want(Npc n, Npc v) {
        Temperament t = Temperament.of(n);
        return .15f + .35f * t.bravery.factor + (t.objective == Temperament.Objective.DEFEND || t.objective == Temperament.Objective.DEFUSE ? .15f : 0) + .4f * city.relations.of(n.id, v.id)
                - .35f * city.life.motives.fear(n) - .3f * t.flee(n) + .1f * ((float) g.roll(n.id, v.id) - .5f);
    }
    /** From the shock of it straight onto their knees. False: somebody's on it, or there's nothing to be done. */
    public boolean take(Npc n, Npc v) {
        if (!saveable(v) || helps.containsKey(v.id) || of(n) != null || !safe(v)) return false;
        Help h = new Help(n, v, !v.alive, g.time); helps.put(v.id, h); came++;
        city.life.onlookers.leave(n); city.life.scenarios.interrupt(n);
        walk(h); say(n, h.bleeding ? new String[]{"Hold on! I'm coming!", "Move, let me through!"} : new String[]{"Hey! You alright?", "They're out cold. Give them some room."});
        g.state.commit("AidStarted", n.id, v.id, rpg.world.Places.jurisdiction(v.x, v.z), 0, n.name + " goes to help " + v.name);
        if (trace) System.out.printf(java.util.Locale.ROOT, "      (aid) %.1f %s (%s, wants to %.2f) goes to %s, %s, %.1f m off%n", g.time, n.name, Temperament.of(n), want(n, v), v.name, h.bleeding ? "bleeding out" : "out cold", n.distTo(v));
        return true;
    }
    private void walk(Help h) {
        Npc n = h.by, v = h.who; float dx = n.x - v.x, dz = n.z - v.z, d = Math.max(.1f, (float) Math.hypot(dx, dz)), x = v.x + dx / d * .85f, z = v.z + dz / d * .85f;
        if (n.duty != null && WHY.equals(n.duty.why)) { if (Math.hypot(n.duty.x - x, n.duty.z - z) > .5) { n.duty.x = x; n.duty.z = z; n.duty.arrivedAt = -1; } return; }
        n.duty = new Duty(Duty.Kind.EVENT, 0, x, z, Float.NaN, true, g.time + 400, WHY); n.duty.within = .5f; n.duty.target = v.id; n.legs = null; n.hasGoalPos = false; n.nextThink = 0;
    }
    /** On the wound with their weight behind it, or just a hand on somebody who's out cold. */
    private void hands(Help h) {
        Npc n = h.by, v = h.who; n.tending = v.id; n.tendStyle = h.bleeding ? Actor.TEND_PRESS : Actor.TEND_SIT; n.tendX = v.x; n.tendY = v.y + .24f; n.tendZ = v.z; n.wantYaw = (float) Math.atan2(n.x - v.x, n.z - v.z);
    }
    private void let(Npc n) { n.tending = 0; if (n.duty != null && WHY.equals(n.duty.why)) n.duty = null; n.nextThink = 0; }

    public void update(float dt) {
        if (g.time >= nextLook) { nextLook = g.time + 1; look(); }
        for (Help h : new ArrayList<>(helps.values())) if (!step(h, dt)) { helps.remove(h.who.id); let(h.by); }
    }
    /** Flat on the floor's not hiding. Eyes on them, or close enough to hear the thud. */
    private boolean sees(Npc n, Npc v) {
        return g.vox.sight(n.x, n.eyeY(), n.z, v.x, v.y + .4f, v.z) && (n.distTo(v) < 5 || n.distTo(v) < HEARD && g.time - thud.getOrDefault(v.id, -99.0) < 5 || Math.abs(Actor.wrap((float) Math.atan2(n.x - v.x, n.z - v.z) - n.yaw)) < 1.4f);
    }
    /** For the checks: what everybody near had on that was better than helping. */
    private void why(Npc v) {
        for (Npc n : g.npcs) if (n != v && n.loaded && n.distTo(v) <= NEAR) System.out.printf(java.util.Locale.ROOT, "      (aid) %.1f not %s (%s), %.1f m: civilian %b, free %b, sees %b, watching %b, wants %.2f, fear %.2f, duty %s, goal %s%n", g.time, n.name, Temperament.of(n), n.distTo(v),
                city.alarm.civilian(n), city.life.quarrels.free(n), sees(n, v), city.life.onlookers.watching(n), want(n, v), city.life.motives.fear(n), n.duty == null ? "-" : n.duty.why, n.goal);
    }
    private void look() {
        if (city.recovery.downed.isEmpty() && !city.consciousness.anyone()) { thud.clear(); return; }
        thud.keySet().removeIf(id -> !(g.actor(id) instanceof Npc v && saveable(v)));
        for (Npc v : g.npcs) {
            if (!v.loaded || !saveable(v) || helps.containsKey(v.id) || medic(v) != null || v.watch()) continue;
            if (!safe(v)) { if (trace) System.out.printf(java.util.Locale.ROOT, "      (aid) %.1f not safe round %s%n", g.time, v.name); continue; }
            if (thud.putIfAbsent(v.id, g.time) == null) for (Npc n : g.npcs) if (n != v && n.loaded && n.distTo(v) < HEARD && city.alarm.civilian(n) && g.vox.sight(n.x, n.eyeY(), n.z, v.x, v.y + .4f, v.z)) { n.lookAt = v.id; n.lookUntil = g.time + 3; }
            Npc best = null; float most = KIND;
            for (Npc n : g.npcs) {
                if (n == v || !n.loaded || n.distTo(v) > NEAR || n.id == v.cs.lastAttacker || !city.alarm.civilian(n) || !city.life.quarrels.free(n) || !sees(n, v) && !city.life.onlookers.watching(n)) continue;
                float w = want(n, v) - n.distTo(v) * .004f; if (w > most) { most = w; best = n; }
            }
            if (best != null) take(best, v); else if (trace) why(v);
        }
    }
    /** Somebody in uniform with a bag, close enough to hand over to. */
    private Npc medic(Npc v) { for (Ems.Crew c : city.ems.crews) if (c.patient == v.id && g.actor(c.lead) instanceof Npc m && m.alive && m.loaded && m.distTo(v) < 3) return m; return null; }

    private boolean step(Help h, float dt) {
        Npc n = h.by, v = h.who;
        if (!n.alive || !n.loaded || n.ragdoll != 0 || n.restraint != 0 || n.fightTarget != 0 || n.fearOf != 0 || n.duty == null || !WHY.equals(n.duty.why)) { say("gave it up", h); return false; }
        boolean back = v.alive && !city.consciousness.unconscious(v);
        if (back) { thanks(h); return false; }
        if (!saveable(v)) {
            lost++; if (h.held > 1) { say(n, "No. No, I had them. I had them.", "Come on. Come on! ...God."); n.sobUntil = g.time + 3; city.life.motives.rattle(n); }
            say("lost them", h); return false;
        }
        if (g.time - h.since > 260) return false;
        switch (h.step) {
            case COMING -> {
                walk(h);
                if (n.distTo(v) < 1.45f && Math.hypot(n.vx, n.vz) < .4) { h.step = Step.HOLDING; h.at = g.time; h.talk = g.time + 4; hands(h); Faces.react(g, n, Faces.Mood.AFRAID, 6); say(n, h.bleeding ? new String[]{"Okay. Okay, I've got you. I'm pressing on it.", "Stay with me. Look at me, stay with me."} : new String[]{"Hey. Hey! Can you hear me?", "Come on, wake up."}); }
                else if (g.time - h.since > 25) { say("couldn't get there", h); return false; }
            }
            case HOLDING -> {
                hands(h); h.held += dt; if (h.bleeding) city.recovery.press(v);
                if (h.bleeding && !h.rang && g.time - h.at > 2.5) { h.rang = true; city.ems.callAt(v.x, v.z, 8, n.name); say(n, "I need an ambulance! They're bleeding!", "Ambulance, now! Somebody's hurt!"); }
                else if (g.time > h.talk) { h.talk = g.time + 9 + 5 * g.roll(n.id, (long) g.time); chatter(h); }
                if (medic(v) != null) {
                    h.step = Step.HANDED_OVER; h.at = g.time; stayed++; n.tending = 0;
                    say(n, h.held > 20 ? "Still breathing. I kept pressure on it." : "Over here! They're breathing!"); say("handed over", h);
                    float dx = n.x - v.x, dz = n.z - v.z, d = Math.max(.1f, (float) Math.hypot(dx, dz));
                    n.duty = new Duty(Duty.Kind.EVENT, 0, v.x + dx / d * 2.6f, v.z + dz / d * 2.6f, Float.NaN, false, g.time + 60, WHY); n.duty.target = v.id; n.duty.within = .6f; n.nextThink = 0;
                }
            }
            case HANDED_OVER -> { if (g.time - h.at > 40) return false; }
        }
        return true;
    }
    private void chatter(Help h) {
        if (!h.bleeding) { say(h.by, "Give them a second. They're breathing.", "Don't move them.", "Anybody see what happened?"); return; }
        if (g.time - h.at > 40 && !h.late && !city.ems.coming(h.who.id)) { h.late = true; say(h.by, "Where the hell is that ambulance?", "How long does it take?!"); return; }
        say(h.by, city.ems.coming(h.who.id) ? new String[]{"They're coming. You hear me? They're coming.", "Nearly here. Hang on."} : new String[]{"Don't close your eyes.", "Keep breathing. That's it.", "I'm not going anywhere."});
    }
    /** They're back. What they think of each other from now on is the whole point. */
    private void thanks(Help h) {
        Npc n = h.by, v = h.who; if (h.held < 1) return;
        thanked++; boolean saved = h.bleeding;
        city.relations.nudge(v.id, n.id, saved ? .45f : .2f, saved ? "stayed with them till the medics came" : "looked after them when they were out cold"); city.relations.nudge(n.id, v.id, .15f, "helped them up off the street");
        v.wantYaw = (float) Math.atan2(v.x - n.x, v.z - n.z);
        say(v, saved ? new String[]{"You stayed. Thank you.", "Was that you? With your hands on it?"} : new String[]{"What... what happened?", "Why am I on the ground?"});
        say(n, saved ? new String[]{"Take it easy, alright?", "You scared the hell out of me."} : new String[]{"You were out cold. Take it slow.", "Easy. Don't get up too fast."});
        g.state.commit("AidGiven", n.id, v.id, rpg.world.Places.jurisdiction(v.x, v.z), 0, String.format(java.util.Locale.ROOT, "%s stayed with %s for %.0f s", n.name, v.name, h.held)); say("back on their feet", h);
    }
    private void say(String how, Help h) { if (trace) System.out.printf(java.util.Locale.ROOT, "      (aid) %.1f %s and %s: %s after %.0f s, hands on for %.0f%n", g.time, h.by.name, h.who.name, how, g.time - h.since, h.held); }
    private void say(Npc n, String... lines) { String l = g.ai.fresh(n, lines); if (l != null) g.ai.reply(n, l); }
}
