package rpg.item;

import rpg.skill.Skill;

/** An immutable item definition (content data). Instances are {@link ItemStack}s. */
public final class ItemDef {
    /** Equipment slots (GDD 2.4), with BACK for a backpack and BELT for a pouch: containers worn, each its own grid. */
    public enum Slot { HEAD, BODY, LEGS, FEET, HANDS, MAIN, OFF, AMMO, CAPE, BACK, BELT, RING, NECK }
    public enum Family { NONE, SWORD, AXE, MACE, DAGGER, BOW, SHIELD, PICKAXE, ARMOR, ARROW, TOOL, BAG,
        LONGSWORD, SCIMITAR, WARHAMMER, SPEAR, CLAWS, HALBERD, CROSSBOW, BOLT, THROWN, JEWEL, TORCH }
    public enum DamageType { NONE, SLASH, PIERCE, BLUNT }
    /** What kind of thing it is, for the inventory's tabs and filters. */
    public enum Category { WEAPON, ARMOR, TOOL, RESOURCE, CONSUMABLE, CONTAINER, CURRENCY, MISC }

    public final String id, name;
    public boolean stackable;
    /** (0.5.0) A quest's own thing (a document, a keepsake, a relic): one of it in the world, never sold to a shop as stock. */
    public boolean questItem;
    /** Jewellery: the colour of its stone (0: none). */
    public int gemColor;
    /** Reference value in Gold (G). */
    public int value = 1;
    public Slot slot;
    public Family family = Family.NONE;
    public Tier tier;
    public boolean conductive;
    public Skill reqSkill;
    public int reqLevel;
    /** Weapon: base damage, impact, reach (m), swing time scale; armor: protection and guard; arrows: damage bonus. */
    public float damage, impact, reach = 1.2f, speed = 1f, armor, guard;
    /** Weapon bonuses (GDD 2.4): Strength's (damage of landed hits; the Sword family's is the tier's locked baseline) and Attack's (cadence). */
    public float strengthBonus, attackBonus;
    /** The charges a stack is made with (a lighter's fuel, a magazine's rounds). */
    public int maxCharges;
    /** (0.3.4) Levels of Strength lent for a while by drinking it (ale). */
    public int strengthBoost;
    public DamageType damageType = DamageType.NONE;
    /** Food: HP restored. */
    public int heal;
    /** A body's own weapon (claws, fists): part of it, never a thing to loot, drop or draw in its hand. */
    public boolean natural;
    /** The shape a plain drop is modelled as (LootModels: "pelt", "fang" ...), null for everything else. */
    public String look;
    /**
     * (0.4.5) A garment's look (data/apparel.json via Apparel): the shape it is drawn with and its colours, read by
     * rpg.render.Garments on the body and as the item itself. Null for everything else.
     */
    public java.util.Map<String, Object> wear;
    /** (0.4.5) The outfit a garment belongs to (Apparel's id), or null. */
    public String outfit;
    /** (0.4.5) Every skill level it asks to be worn, where more than one (the Rogue outfit's Agility and Thieving). */
    public java.util.Map<Skill, Integer> reqs = java.util.Map.of();
    /** Every requirement: the extra ones, else the one. */
    public java.util.Map<Skill, Integer> requirements() { return !reqs.isEmpty() ? reqs : reqSkill == null ? java.util.Map.of() : java.util.Map.of(reqSkill, reqLevel); }
    /** Gathering tool power (axes for Woodcutting, pickaxes for Mining). */
    public int toolPower;
    public Skill toolSkill;
    public int color = 0xA0A0A0;
    public String examine = "";
    /** Its footprint in an inventory grid (cells across, cells down, lying straight), and its weight (kg). */
    public int gw = 1, gh = 1;
    public float weight = 0.2f;
    /** A container item's own grid (0: not a container). */
    public int bagW, bagH;

    public ItemDef(String id, String name) { this.id = id; this.name = name; }

    /** Equipment: anything worn or wielded (it has a slot). Everything else is an item (Take All Equipment / Items). */
    public boolean equippable() { return slot != null; }
    /** A weapon held in both hands (a greatsword, a battleaxe), as bows and staffs always are. */
    public boolean twoHand;
    /** (DarkProject) A firearm's handling for the rig: grip 0 not a gun, 1 handgun (carried in one hand, aimed with two), 2 long gun; action how it reloads (GUN_*). */
    public int gunGrip, gunAction;
    public static final int GUN_MAGAZINE_PISTOL = 1, GUN_CYLINDER = 2, GUN_MAGAZINE_LONG = 3, GUN_SHELLS = 4, GUN_BOLT = 5, GUN_BELT = 6;
    /** A thrown weapon's kind (dart, knife, tomahawk, javelin); null for anything else. */
    public String thrown;
    public boolean twoHanded() { return twoHand || family == Family.BOW || family == Family.CROSSBOW; }

    public Category category() {
        if (bagW > 0) return Category.CONTAINER;
        if (id.equals("coins")) return Category.CURRENCY;
        if (heal > 0 || strengthBoost > 0 || id.startsWith("raw_") || id.equals("xp_lamp")) return Category.CONSUMABLE;
        return switch (family) {
            case SWORD, AXE, MACE, DAGGER, BOW, ARROW, LONGSWORD, SCIMITAR, WARHAMMER, SPEAR, CLAWS, HALBERD, CROSSBOW, BOLT, THROWN -> Category.WEAPON;
            case SHIELD, ARMOR -> Category.ARMOR;
            case PICKAXE, TOOL -> Category.TOOL;
            default -> id.endsWith("_ore") || id.endsWith("_bar") || id.endsWith("logs") || id.endsWith("plank") || id.equals("coal") || id.equals("flax")
                    || id.equals("guam") || id.equals("bowstring") || id.equals("arrow_shaft") || id.contains("bones") ? Category.RESOURCE
                    : id.equals("tinderbox") || id.equals("hammer") || id.equals("knife") || id.equals("lockpick") ? Category.TOOL : Category.MISC;
        };
    }

    @Override public String toString() { return name; }

    /**
     * (0.5.0) Takes another definition's look and use (its slot, family, stats, the look it is drawn with) for a unique
     * piece made of it: the Fool's Mantle a cloak like any cloak, in its own colour and name.
     */
    public void copyFrom(ItemDef o) {
        for (java.lang.reflect.Field f : ItemDef.class.getFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || java.lang.reflect.Modifier.isFinal(f.getModifiers())) continue;
            try { f.set(this, f.get(o)); } catch (IllegalAccessException ignored) { }
        }
    }
}
