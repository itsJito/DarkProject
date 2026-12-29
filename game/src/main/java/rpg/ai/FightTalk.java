package rpg.ai;

import java.util.HashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;

/**
 * David: this decides when somebody in a gunfight opens their mouth. What comes out is in data/talk/fight.txt. Chris, your Yakuza had been
 * hollerin' like Kinfolk every time one of theirs dropped, "gang" only ever meant two gangs in here. Four now.
 */
final class FightTalk {
    private final Rpg g;
    private final Map<Long, Boolean> wasDown = new HashMap<>(), wasReeling = new HashMap<>();
    private final Map<Long, Double> spoke = new HashMap<>();
    private double nextScan;
    FightTalk(Rpg g) { this.g = g; }

    void update() {
        if (g.time < nextScan || g.city == null) return;
        nextScan = g.time + 0.25;
        for (Npc n : g.npcs) {
            if (!n.loaded) continue;
            if (n.aiding != 0 && g.time - n.aidingAt > .6) CombatTactics.handsOff(n);
            boolean fighting = n.fightTarget != 0 || g.time - n.gunShotAt < 20;
            boolean down = !n.alive || g.city.recovery.isDowned(n);
            Boolean before = wasDown.put(n.id, down);
            if (fighting || Boolean.TRUE.equals(before)) {
                if (down && Boolean.FALSE.equals(before)) fell(n);
                Boolean reeled = wasReeling.put(n.id, n.reacting);
                if (!down && !n.reacting && Boolean.TRUE.equals(reeled)) back(n);
            }
        }
        if (wasDown.size() > 4000) { wasDown.clear(); wasReeling.clear(); spoke.clear(); }
    }

    /** One of a crew drops: whoever of theirs saw it calls it, by name if they knew them. */
    private void fell(Npc down) {
        if (g.city.raids.on(down)) return;   // the team does its own shouting
        Npc saw = null; float best = 18;
        for (Npc o : g.npcs) if (o != down && o.alive && o.loaded && !g.city.recovery.isDowned(o) && Squads.allied(o, down) && o.distTo(down) < best && g.ai.canSee(o, down)) { saw = o; best = o.distTo(down); }
        if (saw != null) {
            var f = g.city.banter.facts(saw, down);
            if (g.ai.brain.tactics.squads().boss(down) && quiet(saw, 0)) say(saw, "fight.boss", f);
            else if (alone(saw) && quiet(saw, 2)) say(saw, "fight.last", f);
            else if (quiet(saw, 4)) say(saw, "fight.down", f);
        }
        // the other side sees their man fall too
        Actor shooter = g.actor(down.cs.lastAttacker);
        if (shooter instanceof Npc s && s.alive && quiet(s, 5)) {
            boolean last = true;
            for (Npc o : g.npcs) if (o != down && o.alive && o.loaded && !g.city.recovery.isDowned(o) && Squads.allied(o, down) && o.distTo(down) < 25 && o.fightTarget != 0) last = false;
            say(s, last ? "fight.over" : "fight.got", g.city.banter.facts(s, down));
        }
    }
    /** Everybody who came with him is on the floor. */
    private boolean alone(Npc n) {
        int gone = 0;
        for (Npc o : g.npcs) if (o != n && o.loaded && Squads.allied(n, o) && o.distTo(n) < 35) { if (o.alive && !g.city.recovery.isDowned(o)) return false; gone++; }
        return gone >= 2;
    }
    /** Knocked off their feet by a round and back up: it's said through the teeth. */
    private void back(Npc n) {
        if (!shotAt(n) || !quiet(n, 6)) return;
        say(n, "fight.hit", g.city.banter.facts(n, null));
    }

    /** Simon: some guy took a punch, got up and yelled he'd been shot. Somebody has to have fired a damn gun first. */
    private boolean shotAt(Npc n) { for (var o : g.actors()) if (o != n && g.time - o.gunShotAt < 6 && o.distTo(n) < 60) return true; return false; }

    /** Running in to help a partner: by name if they know it. */
    void backing(Npc n, Npc partner) {
        if (!quiet(n, 10)) return;
        say(n, "fight.coming", g.city.banter.facts(n, partner));
    }

    /** Whoever can see him tells the ones who can't. */
    void spotted(Npc n, String what) { if (quiet(n, 3.5)) g.ai.say(n, what); }
    /** A flanker in position. */
    void flanked(Npc n) { if (quiet(n, 8)) say(n, "fight.side", g.city.banter.facts(n, null)); }
    /** Holding and firing so somebody else can move. */
    void covering(Npc n) { n.coveringAt = g.time; if (quiet(n, 7)) say(n, "fight.cover", g.city.banter.facts(n, null)); }
    private void say(Npc n, String when, dark.talk.Facts f) { g.ai.say(n, g.city.banter.line(when, n, f, true)); }

    private boolean quiet(Npc n, double gap) {
        if (n.speech != null) return false;
        Double at = spoke.get(n.id);
        if (at != null && g.time - at < gap) return false;
        spoke.put(n.id, g.time);
        return true;
    }
}
