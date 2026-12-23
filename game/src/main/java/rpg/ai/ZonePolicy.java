package rpg.ai;

import rpg.world.Places;

/** Routine territory preferences; immediate self-defense is evaluated before these proactive decisions. */
public final class ZonePolicy {
    private ZonePolicy() {}
    /** An outlaw of the wilds - unless they walk with the player now, under the player's word. */
    static boolean outlaw(Npc n) { return n.companionOf == 0 && (n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG || n.role == Npc.Role.THIEF); }
    /** Whether a place is within a routine's reach of home (the city is small enough: always). */
    public static boolean withinReach(Npc n, float x, float z) {
        return true;
    }
    private static boolean onRound(Npc n, float x, float z) {
        for (float[] p : Places.patrol(n.homeJurisdiction)) if (Math.hypot(p[0] - x, p[1] - z) < 2) return true;
        return false;
    }
    /** Sent, not wandering: a live duty, an open case with their name on it, a raid. The line on the map doesn't stop any of those. */
    public static boolean assigned(rpg.Rpg g, Npc n) {
        if (!n.watch() || g.city == null) return false;
        if (n.duty != null && n.duty.until >= g.time || g.city.raids.on(n)) return true;
        for (var c : g.city.apprehension.cases.values()) if (c.officers.contains(n.id)) return true;
        return false;
    }
    public static boolean routineAllowed(Npc n, float x, float z) {
        // one who walks with the player goes where the player
        // goes: a hired sellsword's "wilds only" and a guard's own jurisdiction sent their follow back home at the town gate
        if (n.companionOf != 0) return true;
        // about the house they work for is never out of bounds to its staff: off duty at their post, the leash sent
        // them for a home past the reach of a route, failed, and back to work, over and over
        if (n.employer != null && Math.hypot(x - n.postX, z - n.postZ) < 45) return true;
                String jurisdiction = Places.jurisdiction(x, z);
        return switch (n.role) {
            case MUGGER, THUG -> Places.OUTSIDE.equals(jurisdiction);
            // their own department's patrol round is theirs to walk wherever it runs (it crosses into the town next door)
            case GUARD, OFFICER -> n.homeJurisdiction.equals(jurisdiction) || onRound(n, x, z);
            default -> true;
        };
    }
}
