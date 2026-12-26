package rpg.ai;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.world.Places;

/**
 * Arms shown in the open (gamefixes: NPCs react to the player swinging a weapon, loosing arrows or casting in a town or
 * near it - each kind of person in their own way). A swing is seen; a shot  is seen, or heard from closer by.
 * Each witness keeps how often they have seen it lately (it fades over a minute), and what they do follows who they are
 * and how close it came:
 * <ul>
 * <li>the police warn, then keeps an eye on the player, and after a third display gives a last warning in person;</li>
 * <li>an officer or a hunter is unimpressed and says so; a priest or medic asks for peace; a scholar wants to see more
 *     of the fire;</li>
 * <li>a thief or a fence wants none of it and slips off;</li>
 * <li>a brute or a bandit takes a blade swung within reach as a challenge;</li>
 * <li>anyone else flinches and backs off from it close by, stares from further off, and after the third display shouts
 *     for the guard, who comes to watch.</li>
 * </ul>
 * Nothing here is a crime: blows that land, and what follows them, are the law's.
 *
 * <p>(0.2.2, gamefixes: the sheathe system) A weapon drawn is arms shown too, more quietly: in a town or city everyone
 * but the police should go with their weapons sheathed. Drawing one in the street is noticed; carrying it drawn is noticed
 * the longer it goes on (the police tell the bearer to put it away, and keeps an eye on them; townsfolk keep clear); a
 * swing or a shot is the stronger matter above. Putting it away settles it, and the police say so.
 */
public final class Arms {
    public enum Kind { SWING, SHOT, DRAW }
    private final Rpg g;
    private final AiSystem ai;
    private double rumorAt = -999;

    Arms(Rpg g, AiSystem ai) { this.g = g; this.ai = ai; }

    /** Someone showed arms: a weapon swung, drawn or fired. Only the player's are answered. */
    public void shown(Actor who, Kind kind) {
        if (who != g.player || !who.alive || g.notarget()) return;
        boolean town = !Places.OUTSIDE.equals(Places.jurisdiction(who.x, who.z));
        if (kind == Kind.DRAW && !town) return;   // outside the city limits a drawn weapon is nobody's business
        // a draw or a swing makes no real noise: if they can't see it, they don't know (no eyes in the back of the head)
        float sight = kind == Kind.SWING || kind == Kind.DRAW ? 12 : 18, hearing = kind == Kind.SWING || kind == Kind.DRAW ? 0 : kind == Kind.SHOT ? 9 : 12;
        int startled = 0;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.asleep() || n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.HELD) continue;
            float d = n.distTo(who);
            if (d > sight) continue;
            // aimed at them is a fight, which combat and the law answer
            if (who.cs.lastAttacker == n.id || n.cs.lastAttacker == who.id && g.time - n.cs.lastHurt < 10) continue;
            boolean seen = ai.canSee(n, who);
            if (!seen && d > hearing) continue;
            // how often lately (fading over a minute)
            n.armsSeen = (float) (n.armsSeen * Math.exp(-(g.time - n.armsAt) / 60.0)) + (kind == Kind.DRAW ? 0.5f : 1);
            n.armsAt = g.time; n.armsKind = kind;
            if (react(n, who, kind, d, seen, town)) startled++;
        }
        if (startled > 0 && town && g.time - rumorAt > 300) {
            rumorAt = g.time;
            ai.rumors.arms(kind == Kind.SHOT ? "firing a gun in the street" : "waving a weapon about in the street");
        }
    }

    private double carriedCheckAt;

    /**
     * A weapon carried drawn through a town (checked twice a second): each person who can see it keeps count of how long,
     * and past a few seconds - and again after a while - answers it as a display of arms, a drawn weapon's way.
     */
    public void tick() {
        Actor p = g.player;
        if (g.time - carriedCheckAt < 0.5) return;
        float dt = (float) Math.min(1, g.time - carriedCheckAt);
        carriedCheckAt = g.time;
        if (!p.alive || g.notarget() || Places.OUTSIDE.equals(Places.jurisdiction(p.x, p.z)) || !g.combat.drawn(p)) {
            for (Npc n : g.npcs) n.drawnFor = 0;
            return;
        }
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.asleep() || n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.HELD || n.distTo(p) > 10 || !ai.canSee(n, p)) { n.drawnFor = Math.max(0, n.drawnFor - dt); continue; }
            n.drawnFor += dt;
            if (n.drawnFor < 5) continue;
            n.drawnFor = -20;   // (answered: the next word on it comes after a good while longer)
            n.armsSeen = (float) (n.armsSeen * Math.exp(-(g.time - n.armsAt) / 60.0)) + 1;
            n.armsAt = g.time; n.armsKind = Kind.DRAW;
            react(n, p, Kind.DRAW, n.distTo(p), true, true);
        }
    }


    /** One witness's answer; true if it was more than a glance. */
    private boolean react(Npc n, Actor p, Kind kind, float d, boolean seen, boolean town) {
        if (kind == Kind.DRAW) return seen && drawnAnswer(n, p, d, town);
        int times = (int) n.armsSeen;
        boolean quiet = g.time - n.armsSaidAt < 6;
        String word;
        switch (n.role) {
            case GUARD, OFFICER -> {
                if (!town || !n.homeJurisdiction.equals(Places.jurisdiction(p.x, p.z))) return false;
                n.watchTarget = p.id; n.watchUntil = g.time + (times >= 3 ? 40 : 20); n.nextThink = 0;
                word = times >= 3 ? "Last warning. Put it away, or you're spending the night in a cell."
                        : kind == Kind.SHOT ? "Who's shooting out here?" : "Put that away before somebody gets hurt.";
            }
            case MEDIC -> word = "Easy. Nobody needs to get hurt here.";
            case MUGGER -> {
                if (kind == Kind.SWING && d < 5 && seen) { n.fightTarget = p.id; n.goal = Brain.Goal.FIGHT; n.nextThink = 0; word = "You want a fight? You've got one."; }
                else word = times >= 2 ? "Keep waving that about." : "Cute. Real cute.";
            }
            default -> {
                // townsfolk: close by they flinch and get away from it; further off they stop and stare
                float close = kind == Kind.SHOT ? 6 : 4;
                if (d < close) {
                    n.fearOf = p.id; n.fearX = p.x; n.fearZ = p.z; n.fearSeenAt = g.time - 6; n.hideSet = false; n.nextThink = 0;
                    word = "Whoa! Keep that away from me!";
                } else {
                    if (seen) n.wantYaw = (float) Math.atan2(-(p.x - n.x), -(p.z - n.z));
                    word = kind == Kind.SHOT ? "Were those gunshots?" : "Is that a fight?";
                }
                if (times >= 3 && town) { word = tight(n) ? "You're bringing heat down here. Knock it off." : "Somebody call the cops! They're waving a weapon around!"; callGuard(n, p); }
            }
        }
        if (!quiet && word != null && !word.isEmpty()) { ai.say(n, word); n.armsSaidAt = g.time; }
        n.lastOutcome = "saw " + p.name + (kind == Kind.SHOT ? " fire a shot" : " swing a weapon");
        return true;
    }

    /** A weapon drawn, or carried drawn, in a town: everyone but the police should have theirs sheathed. */
    private boolean drawnAnswer(Npc n, Actor p, float d, boolean town) {
        int times = (int) n.armsSeen;
        boolean quiet = g.time - n.armsSaidAt < 8;
        String word;
        switch (n.role) {
            case GUARD, OFFICER -> { return false; }   // the city's police answer it themselves (dark.law.ArmsWatch)
            case MEDIC -> word = pick(n, "Hey - put that away. Nobody needs to get hurt.", "Whoa. I'm just here to help people. Put it away.");
            case MUGGER -> word = d < 5 ? "Going to use that, or just wave it about?" : null;
            // someone the player employs knows their boss is armed: they ask, they do not hide
            default -> {
                if (n.employer != null && p == g.player) { n.wantYaw = (float) Math.atan2(-(p.x - n.x), -(p.z - n.z)); word = pick(n, "Expecting trouble?", "Something going on, boss?", "Say the word if you need a hand."); break; }
                if (d < 3) { n.fearOf = p.id; n.fearX = p.x; n.fearZ = p.z; n.fearSeenAt = g.time - 9; n.hideSet = false; n.nextThink = 0; }
                else n.wantYaw = (float) Math.atan2(-(p.x - n.x), -(p.z - n.z));
                word = times >= 3 ? tight(n) ? "You're bringing heat down here. Put it away." : "Somebody call the cops - they won't put that away!" : pick(n, "Why's that out?", "Put that away, would you? You're scaring people.", "Whoa - easy with that thing!");
                if (times >= 3 && town) callGuard(n, p);
            }
        }
        if (!quiet && word != null) { ai.say(n, word); n.armsSaidAt = g.time; }
        n.lastOutcome = "saw " + p.name + " with a weapon drawn in town";
        return true;
    }

    private static String pick(Npc n, String... lines) { return lines[(int) Math.floorMod(n.id + n.conversations, (long) lines.length)]; }

    private boolean tight(Npc n) { return g.city != null && g.city.roles.tight(n.id); }
    /** A shout for the police: the nearest officer of the place within earshot comes to keep an eye on the player. */
    private void callGuard(Npc caller, Actor p) {
        if (tight(caller)) return;   // Simon: nobody in a crew fetches a cop. Ever
        Npc best = null; float bd = 30;
        for (Npc o : g.npcs) if (o.alive && o.loaded && o.watch() && o.homeJurisdiction.equals(Places.jurisdiction(p.x, p.z)) && o.distTo(caller) < bd) { best = o; bd = o.distTo(caller); }
        if (best == null || best.goal == Brain.Goal.FIGHT) return;
        best.watchTarget = p.id; best.watchUntil = g.time + 40; best.nextThink = 0;
    }
}
