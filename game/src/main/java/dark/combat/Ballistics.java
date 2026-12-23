package dark.combat;

import dark.City;
import dark.item.CityItems;
import dark.item.Guns;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.combat.CombatMath;
import rpg.combat.CombatSystem;
import rpg.combat.Gore;
import rpg.item.ItemDef;
import rpg.item.ItemStack;

/**
 * DevCity's damage model (gamefixes: no RPG damage arithmetic). A hit takes a share of the victim's health that
 * depends only on what struck them and where - never on levels, skills or dice:
 * <ul>
 * <li>a round to the head kills, whatever fired it;</li>
 * <li>a round to the trunk takes its calibre's share (a pistol about a third, a rifle nearly half, a hunting rifle two
 *     thirds), less past half the gun's effective range; body armour covers the trunk only, stops most of a handgun round
 *     and less of a rifle's, and wears down as it does;</li>
 * <li>arms and legs take a little over half the trunk's share;</li>
 * <li>a shotgun's charge is its pellets, each a small share, so it is murderous close up and weak at distance, and close
 *     up it tears off the part it kills (as a blast does);</li>
 * <li>melee weapons take their own share, doubled to the head.</li>
 * </ul>
 * Everyone is equally fragile: shares are of the victim's own maximum, so a police officer and a passer-by fall alike.
 */
public final class Ballistics implements CombatSystem.DamageModel {
    /** Share of health per point of a gun's listed damage (a KX-17's 2.4 is about a third). */
    public static final float SHARE_PER_DAMAGE = 0.14f;
    public static final float ARM = 0.55f, LEG = 0.65f, MELEE_HEAD = 2f, FIST = 0.07f;
    /** Pellets within this many metres of the muzzle hit at full force and can tear. */
    public static final float SHOTGUN_CLOSE = 6f;

    private final Rpg g;
    private final City city;
    public long headshots, torn;
    /** Fist damage share for the next resolve. -1 = unset. */
    public float meleeShare = -1;

    public Ballistics(Rpg g, City city) { this.g = g; this.city = city; }

    @Override public float damage(Actor a, Actor v, float potential, ItemDef.DamageType type, CombatSystem.Projectile proj, float px, float py, float pz) {
        float max = v.maxHp();
        Gore.Part part = g.gore != null ? g.gore.partAt(v, px, py, pz) : Gore.Part.TORSO;
        ItemStack weapon = proj == null ? null : proj.weapon;
        float dist = (float) Math.hypot(a.x - v.x, a.z - v.z);
        if (weapon != null && CityItems.firearm(weapon.def)) {
            Guns.Model m = Guns.model(weapon.def);
            if (m == null) return 0;
            float share = Guns.damage(weapon) * SHARE_PER_DAMAGE * falloff(m, Guns.range(weapon), dist);
            boolean shotgun = m.cls() == Guns.GunClass.SHOTGUN;
            if (part == Gore.Part.HEAD) {
                if (!shotgun || dist <= SHOTGUN_CLOSE * 2.5f) { headshots++; return v.hp + max; }   // a head shot is fatal
                share *= 3;                                                                             // a stray pellet at range
            }
            share *= limb(part);
            if (part == Gore.Part.TORSO) share = armored(v, share, m);
            return share * max;
        }
        if (weapon != null && weapon.def.family == ItemDef.Family.THROWN) {
            // a blast: the explosive hands over its share at this distance (already weighed by range and cover)
            return potential * max * (part == Gore.Part.HEAD ? 1.5f : 1);
        }
        if (proj != null) return potential * CombatMath.HP_SCALE / 40f * max * limb(part);   // anything else thrown or shot
        // a fistfight action supplies its own health value for this one contact (dark.melee.Rules):
        // pre-defense share of a full body, a little more to the head, a little less to a limb
        if (meleeShare >= 0) {
            float s = meleeShare; meleeShare = -1;
            return s * max * (part == Gore.Part.HEAD ? 1.25f : part == Gore.Part.TORSO ? 1 : 0.8f);
        }
        // melee: the weapon's own weight of blow, the fist a light one; heavier to the head
        ItemDef w = !a.inHand(g.time, a.cs.offHand ? 1 : 0) ? null : a.cs.offHand ? a.off() : a.main();
        float share = w == null || w.natural || w.family == ItemDef.Family.SHIELD ? FIST : w.damage / CombatMath.HP_SCALE / 40f;
        share *= part == Gore.Part.HEAD ? MELEE_HEAD : part == Gore.Part.TORSO ? 1 : 0.7f;
        return share * max;
    }

    /** Force left in a round at a distance: full to half the effective range, then down to a third at the range's end. */
    static float falloff(Guns.Model m, float range, float dist) {
        if (m.cls() == Guns.GunClass.SHOTGUN) return dist <= SHOTGUN_CLOSE ? 1 : Math.max(0.15f, 1 - (dist - SHOTGUN_CLOSE) / Math.max(1, range - SHOTGUN_CLOSE) * 0.85f);
        float half = range * 0.5f;
        return dist <= half ? 1 : Math.max(0.35f, 1 - (dist - half) / Math.max(1, half) * 0.65f);
    }
    static float limb(Gore.Part p) {
        return switch (p) { case ARM_R, ARM_L -> ARM; case LEG_R, LEG_L -> LEG; default -> 1; };
    }
    /**
     * The trunk behind body armour (coverage and condition): the vest actually worn - the player's or a
     * resident's, the same garment either way - stops most of a handgun round and less of a rifle's, and wears by what it
     * stops. A worn-out vest is worn still, and stops nothing.
     */
    public float armored(Actor v, float share, Guns.Model m) {
        var vest = city.wardrobe.armour(v);
        if (vest == null || vest.condition <= 0) return share;
        float stop = switch (m.cls()) { case PISTOL, REVOLVER, SMG -> 0.8f; case SHOTGUN -> 0.7f; case SNIPER_RIFLE -> 0.35f; default -> 0.5f; };
        float stopped = share * stop * Math.min(1, vest.condition / 40f);
        vest.condition = Math.max(0, vest.condition - stopped * 100);
        if (v == g.player && vest.condition <= 0) city.notices.post("Vest destroyed");
        return share - stopped;
    }

    /** How readily a gun's round tears a part off a body it kills (shotguns close up). */
    public static float tear(Guns.Model m, float dist) {
        return m != null && m.cls() == Guns.GunClass.SHOTGUN && dist <= SHOTGUN_CLOSE ? 1 : 0;
    }
}
