package rpg.ai;

import java.util.HashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;

/**
 * What people in a gunfight shout about what's actually happening to them - not a script, a reading of the fight:
 * one of theirs goes down in front of them, a round takes someone off their feet and they get back up, the other side
 * gives up, the last of them falls. Each line comes from the moment that caused it, said by whoever was there to see it.
 * Police sound like police, the Family like the Family, anyone else like a frightened person with a gun.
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
        if (saw != null && g.ai.brain.tactics.squads().boss(down) && quiet(saw, 0)) g.ai.say(saw, "They got the boss!");
        else if (saw != null && alone(saw) && quiet(saw, 2)) g.ai.say(saw, police(saw) ? "I'm on my own here! Where's my backup?" : pick(down.id, "I'm the last one! Shit, I'm the last one!", "They're all down! It's just me!"));
        else if (saw != null && quiet(saw, 4)) {
            String known = g.city.knownName(saw, down.id), first = known == null ? null : known.split(" ")[0];
            if (first == null) g.ai.say(saw, police(saw) ? "Officer down! Officer down!" : gang(saw) != null ? gang(saw, down.id, new String[]{"They got one of the homies!"}, new String[]{"They got one of us!"}) : family(saw) ? "They hit one of ours!" : "Oh God, somebody's been shot!");
            else g.ai.say(saw, police(saw) ? pick(down.id, "Officer down! Officer down!", "Shots fired, officer hit! We need EMS here now!", "They hit " + first + "! Cover them, cover them!")
                    : gang(saw) != null ? gang(saw, down.id, new String[]{"No! They smoked " + first + "!", first + "! Get up, carnal! Get up!", "They got " + first + "! Light 'em up, homes!"},
                            new String[]{"Nah, nah - they got " + first + "!", first + "! Stay with me, " + first + "!", "They dropped " + first + "! Get back on 'em!"})
                    : family(saw) ? pick(down.id, "They got " + first + "! Make 'em pay!", first + "! Ah, Christ - " + first + "!", "We lost " + first + "! Don't stop shooting!")
                    : pick(down.id, "Oh God, they shot " + first + "!", "Somebody help! " + first + "'s down!"));
        }
        // the other side sees their man fall too
        Actor shooter = g.actor(down.cs.lastAttacker);
        if (shooter instanceof Npc s && s.alive && quiet(s, 5)) {
            boolean last = true;
            for (Npc o : g.npcs) if (o != down && o.alive && o.loaded && !g.city.recovery.isDowned(o) && Squads.allied(o, down) && o.distTo(down) < 25 && o.fightTarget != 0) last = false;
            if (last) g.ai.say(s, police(s) ? pick(s.id, "Suspect down! Hold your fire, hold your fire!", "That's the last of them. Get EMS rolling.") : gang(s) != null ? gang(s, s.id, new String[]{"That's all of 'em! Let's bounce, homes!", "They're down, ese! Vámonos!"}, new String[]{"That's all of 'em! Let's bounce!", "They done. Move, move!"}) : family(s) ? pick(s.id, "That's it, they're done. Let's go, let's go!", "Cops are down. Move!") : "It's over... it's over.");
            else g.ai.say(s, police(s) ? pick(down.id + s.id, "One down!", "Suspect hit!", "Got one!") : gang(s) != null ? gang(s, down.id + s.id, new String[]{"Got that puto!", "One less vato!"}, new String[]{"Got one!", "He down! He down!"}) : family(s) ? pick(down.id + s.id, "Dropped one!", "Got him!") : "I got one!");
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
        if (!quiet(n, 6)) return;
        g.ai.say(n, police(n) ? pick(n.id, "I'm hit, I'm hit - I'm okay!", "Took one! Still in it!") : gang(n) != null ? gang(n, n.id, new String[]{"Ay, cabrón! I'm hit, homes!", "They got me! I'm good, ese, I'm good!"}, new String[]{"Ahh, shit! I'm hit!", "I'm hit, I'm still up!"}) : yakuza(n) ? pick(n.id, "Kuso! Hit... is nothing!", "I still stand! Keep go!") : family(n) ? pick(n.id, "Son of a bitch, I'm hit!", "Ah! It's nothing, keep shooting!") : "I'm shot... I'm shot!");
    }

    /** Running in to help a partner: by name if they know it. */
    void backing(Npc n, Npc partner) {
        if (!quiet(n, 10)) return;
        String known = g.city.knownName(n, partner.id), first = known == null ? "" : ", " + known.split(" ")[0];
        g.ai.say(n, police(n) ? pick(n.id, "Hang on" + first + ", I'm coming to you!", "Shots fired! Moving up!", "I'm on my way over, keep your head down!")
                : gang(n) != null ? gang(n, n.id, new String[]{"Hold on" + first + "! I'm comin', homes!", "Órale, I'm comin'! Stay down, ese!"}, new String[]{"Hold on" + first + ", I got you!", "I'm coming to you! Stay down!"}) : yakuza(n) ? pick(n.id, "Stay down" + first + "! I come!", "Matte" + first + "! I come to you!") : family(n) ? pick(n.id, "Hold on" + first + ", I'm coming!", "They're shooting at us! Come on!", "I'm right behind you!") : "Hold on, I'm coming!");
    }

    /** Whoever can see him tells the ones who can't. */
    void spotted(Npc n, String what) { if (quiet(n, 3.5)) g.ai.say(n, what); }
    /** A flanker in position. */
    void flanked(Npc n) { if (quiet(n, 8)) g.ai.say(n, police(n) ? pick(n.id, "I've got their flank!", "In position on the side!") : gang(n) != null ? gang(n, n.id, new String[]{"I'm on their side, homes!", "Got their side, ese!"}, new String[]{"I'm around the side!", "I got the angle!"}) : yakuza(n) ? pick(n.id, "I am at their side!", "Good angle here!") : family(n) ? pick(n.id, "I'm round the side, I'm round!", "Got an angle on 'em!") : "I'm on the side!"); }
    /** Holding and firing so somebody else can move. */
    void covering(Npc n) { n.coveringAt = g.time; if (quiet(n, 7)) g.ai.say(n, police(n) ? pick(n.id, "Covering! Move!", "I've got you, go!") : gang(n) != null ? gang(n, n.id, new String[]{"Go, homes! I got you!", "Dale, ese! Move!"}, new String[]{"Go! I'm on 'em!", "Move, I got you covered!"}) : yakuza(n) ? pick(n.id, "Go! I shoot, you move!", "Ima da! Go!") : family(n) ? pick(n.id, "Keep their heads down!", "Go, go, I got you!") : "Go! I'll cover you!"); }

    private boolean quiet(Npc n, double gap) {
        if (n.speech != null) return false;
        Double at = spoke.get(n.id);
        if (at != null && g.time - at < gap) return false;
        spoke.put(n.id, g.time);
        return true;
    }
    private boolean police(Npc n) { return n.watch() || n.soldier; }
    private dark.role.Roles.Role gang(Npc n) { var m = g.city.roles.crew(n.id); return m != null && m.role.gang() ? m.role : null; }
    /** A gang's own way of putting it: Los Demonios talk like the corner they grew up on, the Kinfolk like theirs. */
    private String gang(Npc n, long seed, String[] demonios, String[] kinfolk) { return pick(seed, gang(n) == dark.role.Roles.Role.DEMONIOS ? demonios : kinfolk); }
    private boolean yakuza(Npc n) { return g.city.roles.record(n.id, dark.role.Roles.Role.YAKUZA) != null; }
    private boolean family(Npc n) { return g.city.roles.record(n.id, dark.role.Roles.Role.MAFIA) != null; }
    private static String pick(long seed, String... lines) { return lines[(int) Math.floorMod(seed * 2654435761L, lines.length)]; }
}
