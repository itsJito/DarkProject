package rpg.skill;

import java.util.ArrayList;
import java.util.List;

/**
 * An actor's fixed ability profile (combat, fitness and trade aptitudes), set from fixture data and never earned: nobody
 * gains experience or levels. Stored on the inherited XP scale so older saves still load.
 */
public final class Skills {
    private final long[] xp = new long[Skill.COUNT];

    /**
     * (0.3.4, gamefixes: ale) Levels lent for a while (a drink of ale: five of Strength), ebbing a level at a time: the
     * level read everywhere is the earned one plus what is left of the loan. It is never XP, and never kept.
     */
    private final float[] boost = new float[Skill.COUNT];
    private boolean boosted;

    public long xp(Skill s) { return xp[s.ordinal()]; }
    public int level(Skill s) { return XpTable.levelFor(xp[s.ordinal()]) + (boosted ? (int) Math.ceil(boost[s.ordinal()] - 1e-4f) : 0); }
    /** The level earned, without anything lent. */
    public int baseLevel(Skill s) { return XpTable.levelFor(xp[s.ordinal()]); }
    /** Lends levels: a second drink tops the loan back up rather than stacking past it. */
    public void boost(Skill s, float levels) { boost[s.ordinal()] = Math.max(boost[s.ordinal()], levels); boosted = true; }
    public float boost(Skill s) { return boost[s.ordinal()]; }
    public boolean boosted() { return boosted; }
    /** The loan ebbs: so many levels a second. */
    public void ebb(float dt, float perSecond) {
        if (!boosted) return;
        boolean any = false;
        for (int i = 0; i < boost.length; i++) if (boost[i] > 0) { boost[i] = Math.max(0, boost[i] - dt * perSecond); any |= boost[i] > 0; }
        boosted = any;
    }
    /** Debug: sets a skill to exactly the start of a level. */
    public void setLevel(Skill s, int level) { xp[s.ordinal()] = XpTable.xpFor(Math.max(1, Math.min(XpTable.MAX_LEVEL, level))); }
    public void setXp(Skill s, long v) { xp[s.ordinal()] = Math.max(0, Math.min(XpTable.MAX_XP, v)); }

    public int totalLevel() { int t = 0; for (Skill s : Skill.ALL) t += level(s); return t; }

    /**
     * Combat level, exactly:
     * <pre>
     * Base   = (Defense + Health) / 4
     * Melee  = (13 / 40) * (Attack + Strength)
     * Ranged = (13 / 40) * floor(Marksmanship * 3 / 2)
     * CombatLevel = floor(Base + max(Melee, Ranged))
     * </pre>
     * evaluated in whole numbers (everything times 40) so no floating-point rounding can land on the wrong side of an
     * integer: a new character (Health 10, the rest 1) is level 3; every combat skill at 100 is 115.
     */
    /** The highest combat level there is: every combat skill at 100. */
    public static final int MAX_COMBAT = combatLevel(100, 100, 100, 100, 100);

    public int combatLevel() { return combatLevel(level(Skill.ATTACK), level(Skill.STRENGTH), level(Skill.DEFENSE), level(Skill.HEALTH), level(Skill.ARCHERY)); }

    public static int combatLevel(int attack, int strength, int defense, int health, int archery) {
        long base40 = 10L * (defense + health);                              // Base x 40
        long melee40 = 13L * (attack + strength), ranged40 = 13L * (archery * 3 / 2);
        return (int) ((base40 + Math.max(melee40, ranged40)) / 40);
    }

    public long[] raw() { return xp.clone(); }
    public void load(long[] values) { for (int i = 0; i < Skill.COUNT && i < values.length; i++) setXp(Skill.ALL[i], values[i]); }

}
