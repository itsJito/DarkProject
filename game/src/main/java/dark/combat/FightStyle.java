package dark.combat;

import dark.Data;
import java.util.HashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;

/**
 * How someone handles a gunfight, from who they are: the levers in darkproject.json's "fightStyles" (aim, cover, flank,
 * flee, suppress) per kind of person - SWAT, soldiers, patrol, the Family, street hoods, and ordinary citizens who
 * happen to be armed. Tune the data, not the code. Decisions that use a lever roll it per person and per few seconds
 * (seeded, so a replay goes the same way), so a crew isn't five clones doing the same thing on the same frame.
 */
public final class FightStyle {
    public record Profile(String kind, float spread, float cover, float flank, float flee, float suppress) {}
    private static final Map<String, Profile> PROFILES = new HashMap<>();
    private FightStyle() {}

    static Profile load(String kind) {
        return PROFILES.computeIfAbsent(kind, k -> {
            var m = Data.obj(Data.obj("fightStyles"), k);
            return new Profile(k, (float) Data.num(m, "spread", 1), (float) Data.num(m, "cover", 0.7), (float) Data.num(m, "flank", 0.4),
                    (float) Data.num(m, "flee", 0.5), (float) Data.num(m, "suppress", 0.4));
        });
    }

    /** Which profile someone fights by. */
    public static Profile of(Rpg g, Npc n) {
        dark.law.Command.Force f = dark.law.Command.force(g, n);
        if (f == dark.law.Command.Force.SWAT) return load("swat");
        if (f == dark.law.Command.Force.MILITARY) return load("military");
        if (f == dark.law.Command.Force.PATROL) return load("patrol");
        if (g.city != null && g.city.roles.record(n.id, dark.role.Roles.Role.MAFIA) != null) return load("family");
        if (g.city != null && g.city.roles.record(n.id, dark.role.Roles.Role.YAKUZA) != null) return load("yakuza");
        if (g.city != null && g.city.roles.crew(n.id) != null) return load("gang");
        if (n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG || n.berserk) return load("street");
        return load("citizen");
    }

    /** The multiplier on a weapon's spread for this shooter. Untrained hands shake worse the more it hurts. */
    public static float spread(Rpg g, Actor a) {
        if (!(a instanceof Npc n)) return 1f;
        Profile p = of(g, n);
        float k = p.spread();
        if (n.squadPost == rpg.ai.SquadPlan.Post.MARKSMAN && n.sneaking && g.time - n.squadAt < 1) k *= .6f;   // on a knee, not going anywhere
        if (dark.law.Command.force(g, n) == null) k *= 1f + 0.5f * (1f - Math.max(0f, n.hp) / Math.max(1f, n.maxHp()));
        return k;
    }

    /** A seeded roll against a lever for this person, fresh every few seconds. */
    public static boolean roll(Rpg g, Npc n, float lever, int salt) {
        long bucket = (long) (g.time / 4);
        long h = (n.id * 0x9E3779B97F4A7C15L) ^ (bucket * 0xBF58476D1CE4E5B9L) ^ (salt * 0x94D049BB133111EBL);
        h ^= h >>> 31; h *= 0xD6E8FEB86659FD93L; h ^= h >>> 29;
        return ((h >>> 11) & 0xFFFF) / 65536f < lever;
    }

    /**
     * Whether they break off now: hurt past what they'll take (the flee lever sets how far - a SWAT officer fights on
     * to the last, a citizen runs at a graze), or most of their crew down around them.
     */
    public static boolean breaks(Rpg g, Npc n, Actor foe) {
        Profile p = of(g, n);
        if (p.flee() <= 0) return false;
        float hurt = 1f - Math.max(0f, n.hp) / Math.max(1f, n.maxHp());
        if (hurt > 1f - p.flee() * 0.6f) return true;
        int crew = 0, down = 0;
        for (Npc o : g.npcs) {
            if (o == n || !o.loaded || o.distTo(n) > 25 || !rpg.ai.Squads.crew(n, o)) continue;
            crew++;
            if (!o.alive || g.city != null && g.city.recovery.isDowned(o)) down++;
        }
        return crew >= 2 && down / (float) crew > 1f - p.flee() * 0.7f;
    }
}
