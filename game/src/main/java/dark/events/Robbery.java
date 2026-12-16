package dark.events;

import dark.City;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;

/**
 * What a robbery is, whoever does it to whomever (a mugger to the player, the player to a resident at gunpoint): the
 * hand-over as the bodies show it, the cash as the ledger moves it, and the offence as the law records it. The robber
 * and the robbed are any two people; nothing here knows which one is the player.
 */
final class Robbery {
    private Robbery() {}

    /**
     * The hand-over, staged over a second and a half: the giver goes into a pocket, then holds the notes out halfway
     * between them at chest height, and the taker's hand comes to meet it. Call {@link #pass} at the moment the hands meet.
     */
    static final double POCKET = 0, OFFER = 0.75, MEET = 0.95, DONE = 1.6;

    /** The giver's hand to their own hip pocket. */
    static void pocket(Rpg g, Actor giver) {
        float sx = (float) Math.cos(giver.yaw), sz = (float) -Math.sin(giver.yaw);   // their right
        giver.reach(g.time, Actor.Reach.PICKUP, giver.x + sx * 0.22f, giver.y + 0.85f, giver.z + sz * 0.22f);
    }
    /** The notes held out halfway, and the other's hand reaching for them a beat later. */
    static void offer(Rpg g, Actor giver, Actor taker) {
        float mx = (giver.x + taker.x) / 2, mz = (giver.z + taker.z) / 2, my = Math.min(giver.y, taker.y) + 1.05f;
        giver.reach(g.time, Actor.Reach.CASH, mx, my, mz);
        taker.reach(g.time + (MEET - OFFER), Actor.Reach.CASH, mx, my, mz);
    }
    /** Each turns to the other. */
    static void face(Actor a, Actor b) {
        float yaw = (float) Math.atan2(-(b.x - a.x), -(b.z - a.z));
        if (a instanceof Npc n) n.wantYaw = yaw; else a.yaw = yaw;
    }
    /** The cash moves: every dollar the giver has in their pocket (nothing from an account). Returns how much. */
    static long pass(City city, Actor giver, Actor taker, String reason) {
        return city.money.hand(giver.id, taker.id, Long.MAX_VALUE / 4, reason, city.ledger.newEvent());
    }
    /** The offence on the books: a robbery (attempted or done), with the victim in it; returns the incident's event id. */
    static void offence(Rpg g, Actor robber, Actor victim, long amount) {
        g.law.crime(robber, "ROBBERY", victim.id, (int) Math.min(Integer.MAX_VALUE, amount), null, g.state.newRequestId());
    }
    /** How many people (not the two of them) are near enough to see it. */
    static int onlookers(Rpg g, Actor a, Actor b, float r) {
        int c = 0;
        for (Npc n : g.npcs) if (n != a && n != b && n.alive && n.loaded && !n.dummy && n.distTo(a) < r) c++;
        return c;
    }
    /**
     * An officer on their feet within {@code r} of someone with a clear line between them: anyone there can see a
     * uniform in plain view, whichever way the officer happens to be facing.
     */
    static Npc officerNear(Rpg g, Actor of, float r) {
        for (Npc n : g.npcs) {
            if (!n.watch() || !n.alive || !n.loaded || g.law.inCustody(n) || n.distTo(of) >= r) continue;
            if (g.vox.sight(n.x, n.eyeY(), n.z, of.x, of.eyeY(), of.z)) return n;
        }
        return null;
    }
}
