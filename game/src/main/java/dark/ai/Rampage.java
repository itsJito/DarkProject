package dark.ai;

import dark.City;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;

/**
 * Gunmen on a rampage (console "spawn berserker"): an angry, armed person who turns on whoever is nearest and in sight,
 * the player or anyone else, and keeps going until killed, downed or taken into custody. Nothing is scripted beyond the
 * choice of target: the shooting, the panic it causes, the reports and the police response all run through the ordinary
 * fight, gunfire, witness and dispatch systems.
 */
public final class Rampage {
    private final Rpg g;
    private final City city;
    private double nextAt;
    /** How far a berserker looks for someone to attack (m). */
    static final float REACH = 35;
    public long targetsChosen;

    public Rampage(Rpg g, City city) { this.g = g; this.city = city; }

    /** Twice a second: every berserker without a living target in sight picks the nearest person they can see. */
    public void update() {
        if (g.time < nextAt) return;
        nextAt = g.time + 0.5;
        for (Npc n : g.npcs) {
            if (!n.berserk || !n.alive || !n.loaded || n.ragdoll != 0 || g.law.inCustody(n) || city.recovery.isDowned(n)) continue;
            Actor cur = g.actor(n.fightTarget);
            if (cur != null && cur.alive && !g.law.inCustody(cur) && n.distTo(cur) < REACH && g.ai.canSee(n, cur)) continue;
            Actor best = null;
            float bd = REACH;
            for (Actor a : g.actors()) {
                if (a == n || !a.alive || a.dummy || a instanceof rpg.animal.Animal || g.law.inCustody(a)) continue;
                if (a instanceof Npc m && (!m.loaded || m.berserk || city.recovery.isDowned(m))) continue;
                float d = n.distTo(a);
                if (d < bd && g.ai.canSee(n, a)) { best = a; bd = d; }
            }
            if (best == null) continue;
            g.ai.provoked(n, best);
            n.provokedUntil = g.time + 600;
            city.policeArms.ready(n, best);
            targetsChosen++;
            if (n.speech == null) g.ai.say(n, LINES[(int) Math.floorMod(n.id + targetsChosen, LINES.length)]);
        }
    }

    static final String[] LINES = {"Nobody walks away!", "You did this to me!", "Get down! All of you!", "I'm done talking!", "Who's next?"};
}
