package dark.law;

import dark.ai.Residents;
import java.util.List;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * The chain of command between the forces (gamefixes): patrol officers defer to SWAT, and SWAT to the military. Where
 * more than one force is at the same confrontation, the senior force on scene takes the lead: it gives the commands, it
 * makes the arrest or the entry, and the others hold the perimeter and cover it. Each force also searches and breaches
 * a building in its own way (patrol: knock and announce, pairs from the doorway, no breach; SWAT: stack, breach by
 * method, near and far corners, rear security; military: no announcement, explosive breach, fast clearing, security
 * posted afterwards).
 */
public final class Command {
    private Command() {}

    public enum Force {
        /** Patrol: slow and careful; they do not force a locked door, they call for tactical. */
        PATROL(false, false, 5, true, "Nobody in here.", "Police! Anyone inside? Come out with your hands where I can see them!", "Door's locked. We need tactical up here."),
        /** SWAT: a deliberate dynamic entry, the door breached by ram or shotgun, two to a room, one on rear security. */
        SWAT(true, true, 1.5, true, "Clear!", "Tactical team! Open the door and show me your hands!", "Breaching!"),
        /** Military: no warning, an explosive charge on a barred door, fast clearing, security posted when done. */
        MILITARY(true, true, 0, false, "Room clear.", null, "Charge set! Fire in the hole!");

        /** Forces a locked door; posts rear security at the entrance; how long they announce before going in (s). */
        public final boolean breaches, rearSecurity;
        public final double announce;
        /** Two to a room: the first takes the near corner, the second the far one. */
        public final boolean pairs;
        public final String clearCall, callOut, lockedCall;
        Force(boolean breaches, boolean rearSecurity, double announce, boolean pairs, String clearCall, String callOut, String lockedCall) {
            this.breaches = breaches; this.rearSecurity = rearSecurity; this.announce = announce; this.pairs = pairs;
            this.clearCall = clearCall; this.callOut = callOut; this.lockedCall = lockedCall;
        }
    }

    /** The force a person serves in, or null for anyone who is not law enforcement or military. */
    public static Force force(Rpg g, Npc n) {
        if (n == null) return null;
        if (n.soldier) return Force.MILITARY;
        if (!n.watch()) return null;
        if ("Tactical officer".equals(n.title) || tactical(g, n.id)) return Force.SWAT;
        return Force.PATROL;
    }
    static boolean tactical(Rpg g, long id) {
        if (g.city == null) return false;
        for (String k : g.city.enforcement.rosters.getOrDefault("tactical", List.of())) { Long t = Residents.IDS.get(k); if (t != null && t == id) return true; }
        return false;
    }
    public static int rank(Rpg g, Npc n) { Force f = force(g, n); return f == null ? -1 : f.ordinal(); }

    /**
     * Who leads among these people at a confrontation: the senior force first, then whoever is nearest the subject. A
     * patrol officer who got there first hands over to SWAT when SWAT arrives, as SWAT does to the military.
     */
    public static Npc lead(Rpg g, Iterable<Long> ids, float x, float z) {
        Npc best = null; int br = -2; float bd = Float.MAX_VALUE;
        for (long id : ids) {
            if (!(g.actor(id) instanceof Npc n) || !n.alive) continue;
            int r = rank(g, n); float d = n.distTo(x, z);
            if (r > br || r == br && d < bd) { best = n; br = r; bd = d; }
        }
        return best;
    }
    /** Whether a senior force is on scene within this distance of a point (the junior ones defer to it). */
    public static boolean seniorPresent(Rpg g, Npc n, float x, float z, float within) {
        int mine = rank(g, n);
        for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && rank(g, o) > mine && o.distTo(x, z) < within) return true;
        return false;
    }
    /** The force a team works as: its senior member's (a mixed stack follows the senior force's doctrine). */
    public static Force of(Rpg g, List<Long> team) {
        Force best = null;
        for (long id : team) if (g.actor(id) instanceof Npc n) { Force f = force(g, n); if (f != null && (best == null || f.ordinal() > best.ordinal())) best = f; }
        return best == null ? Force.PATROL : best;
    }
}
