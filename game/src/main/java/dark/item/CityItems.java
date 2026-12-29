package dark.item;

import rpg.item.ItemDef;
import rpg.item.Items;

/**
 * DevCity's items: food and drink, first aid, the clinic's supply, the firearms (dark.item.Guns: nine classes,
 * three models each) and their ammunition, melee weapons and a grenade, a
 * stash bag, and the parcels carried for errands and illicit work. Registered beside the inherited items so the inventory,
 * the hands and the save system treat them like any other. Clothing is not here: garments are owned instances in the
 * resident's wardrobe (dark.life.Wardrobe), applied through the appearance pipeline.
 */
public final class CityItems {
    private CityItems() {}

    public enum Gun { HANDGUN, LONG_GUN }
    /** How much of a hunger meter (0..1) a food takes away. */
    public static final java.util.Map<String, Float> NUTRITION = new java.util.HashMap<>();
    /** Firearm stats by item id: carry family, damage (in health points before scaling), range, seconds between shots, magazine (from dark.item.Guns). */
    public record GunStats(Gun kind, float damage, float range, float interval, int magazine, ItemDef ammo) {}
    public static final java.util.Map<String, GunStats> GUNS = new java.util.HashMap<>();

    /** A plate of food, how much of an empty stomach it fills, and minutes from full to starving: three plates a day and a bit over. */
    public static final float PLATE = .25f, STARVE = 1920;
    /** Awake till dropping, and flat out till rested (game minutes). Hoodie: on screen they got knackered three times faster than off it. */
    public static final float TIRES = 1200, SLEEPS = 240;
    /** What a plate does for you once it's all gone: health, stamina and Focus out of 100, and what it helps along for two minutes (h, s, f, n for quiet feet). */
    public record Meal(int hp, int stamina, int focus, String helps) {}
    private static final Meal PLAIN = new Meal(0, 0, 0, "");
    public static final java.util.Map<String, Meal> MEALS = java.util.Map.of("apple", new Meal(5, 0, 0, ""), "coffee", new Meal(0, 15, 10, "sf"), "empanada", new Meal(15, 0, 0, ""), "sandwich", new Meal(20, 0, 0, ""),
            "big_bowl", new Meal(30, 0, 0, ""), "vegan_bowl", new Meal(30, 20, 15, "hsf"), "taco_meal", new Meal(35, 25, 0, "hsn"), "burger_meal", new Meal(40, 30, 20, "hsf"));
    /** Not on the diner's board: whatever the old item says, a tenth a point. */
    public static Meal meal(ItemDef d) { Meal m = MEALS.get(d.id); return m != null ? m : d.heal > 0 ? new Meal(d.heal * 10, 0, 0, "") : PLAIN; }
    /** Real food, not a snack: a sandwich or better. */
    public static boolean filling(String sku) { return NUTRITION.getOrDefault(sku, 0f) >= .15f; }

    private static ItemDef def(String id, String name, int value, int color, String examine) {
        // an id the inherited table already has (the knife) is the city's item from here on: its value, colour and
        // description are the city's, not the old crafting tool's
        ItemDef d = Items.register(new ItemDef(id, name));
        d.value = value; d.color = color; d.examine = examine;
        return d;
    }
    private static ItemDef food(String id, String name, int value, int heal, float hunger, int color, String examine) {
        ItemDef d = def(id, name, value, color, examine);
        d.heal = heal; d.stackable = true; d.maxStack = 5;   // five to a cell, like the design says
        NUTRITION.put(id, hunger);
        return d;
    }

    private static ItemDef pack(String brand,int color) {
        ItemDef d=def("cigarettes_"+brand.toLowerCase(java.util.Locale.ROOT), brand+" cigarettes", 6, color,
                "A pack of 12. Hold Smoke to take a drag. Each second costs 1 health.");
        d.maxCharges=12;
        d.stackable=false;
        return d;
    }
    public static final ItemDef TRASH_BAG = def("trash_bag", "Trash bag", 0, 0x24262B, "Three dinners, tied in a knot.");
    public static final ItemDef SPHYNX=pack("Sphynx",0x174B70), WOLFE=pack("Wolfe",0xAA303F), GAZELLE=pack("Gazelle",0x18785D);
    public static final java.util.List<ItemDef> PACKS=java.util.List.of(SPHYNX,WOLFE,GAZELLE);

    public static final ItemDef SANDWICH = food("sandwich", "Sandwich", 5, 2, 0.15f, 0xE0B070, "A wrapped deli sandwich.");
    public static final ItemDef SODA = food("soda", "Soda", 3, 0, 0.08f, 0xC03030, "A cold can of soda.");
    public static final ItemDef COFFEE = food("coffee", "Coffee", 5, 0, 0.05f, 0x5A3A22, "Hot coffee in a paper cup. Eases tiredness a little.");
    /** Simon: the bar's five, what's in them (units), and the glass that's left. */
    public static final java.util.Map<String, Float> COCKTAILS = new java.util.LinkedHashMap<>();
    public static final ItemDef MAI_TAI = cocktail("mai_tai", "Mai Tai", 14, 1.6f, 0xD06A1E, "Two rums, lime and almond. Short glass, long evening.");
    public static final ItemDef BLUE_PARADISO = cocktail("blue_paradiso", "Blue Paradiso", 13, 1.2f, 0x1787EA, "Rum, pineapple and something blue. Comes with its own umbrella.");
    public static final ItemDef LAVA_FLOW = cocktail("lava_flow", "Lava Flow", 12, 1.0f, 0xF0563F, "Coconut, pineapple and rum, with strawberry running up it.");
    public static final ItemDef MOJITO = cocktail("mojito", "Mojito", 11, 1.0f, 0xB2DD8C, "Rum, lime, soda and half a mint bush.");
    public static final ItemDef DAIQUIRI = cocktail("daiquiri", "Daiquiri", 10, 1.2f, 0xE4EFA0, "Rum, lime and sugar, up. No umbrella, don't ask.");
    public static final ItemDef SHAKER = def("bar_shaker", "Cocktail shaker", 0, 0xC6CBD2, "Behind the bar, where it lives."), BAR_CLOTH = def("bar_cloth", "Bar cloth", 0, 0xE8E4D8, "It was white once.");
    private static ItemDef cocktail(String id, String name, int value, float units, int color, String examine) {
        ItemDef d = food(id, name, value, 0, .04f, color, examine); d.stackable = false; d.maxStack = 1; COCKTAILS.put(id, units); def(id + "_empty", "Empty glass", 0, 0xCFE2E8, "Somebody enjoyed that."); return d;
    }
    public static boolean cocktail(ItemDef d) { return d != null && COCKTAILS.containsKey(d.id); }
    public static final ItemDef CHIPS = food("chips", "Bag of chips", 3, 0, 0.12f, 0xE8C040, "Salted potato chips.");
    public static final ItemDef DONUT = food("donut", "Strawberry donut", 2, 1, 0.1f, 0xF5769F, "A golden ring with strawberry icing and rainbow sprinkles.");
    public static final ItemDef BURGER = food("burger", "Burger", 12, 3, 0.25f, 0xB06A30, "A diner burger with fries.");
    public static final ItemDef MEAL = food("meal", "Diner meal", 16, 4, 0.25f, 0xC89060, "A hot plate from the diner.");
    public static final ItemDef APPLE = food("apple", "Apple", 1, 1, 0.05f, 0xC23A2E, "A red apple.");
    public static final ItemDef EMPANADA = food("empanada", "Empanada", 5, 2, 0.1f, 0xD9A24E, "Hot pastry. Mind the first bite.");
    public static final ItemDef BIG_BOWL = food("big_bowl", "Big Bowl", 9, 3, 0.25f, 0xB5793A, "A big bowl of the lot.");
    public static final ItemDef VEGAN_BOWL = food("vegan_bowl", "Vegan Big Bowl", 11, 3, 0.25f, 0x6E9A48, "A big bowl, no meat, more money.");
    public static final ItemDef TACO_MEAL = food("taco_meal", "Taco Meal", 12, 3, 0.25f, 0xDDA63C, "Taco and a drink.");
    public static final ItemDef BURGER_MEAL = food("burger_meal", "Burger Meal", 14, 4, 0.25f, 0xA9602C, "A burger, and everything that comes with it.");
    public static final ItemDef BANDAGE = def("bandage", "Bandage", 15, 0xF0F0E8, "Stops bleeding and restores a little health.");
    public static final ItemDef FLOWERS = def("flowers", "Bouquet", 18, 0xE070A0, "A bouquet of flowers. A thoughtful gift.");
    public static final ItemDef PET_FOOD = def("pet_food", "Pet food", 6, 0xA07040, "A tin of pet food.");
    public static final ItemDef TRAUMA_KIT = def("trauma_kit", "Trauma kit", 40, 0xD03838, "Clinic stock: what a medical responder uses to bring a downed person round.");
    public static final ItemDef PACKAGE = def("package", "Parcel", 0, 0xB08A5A, "A taped parcel to deliver.");
    public static final ItemDef HOT_GOODS = def("hot_goods", "Hot goods", 0, 0x606878, "A box of goods with no paperwork. Someone is waiting for it.");
    /** What goes into a batch and what comes out of the other kind. Boxes. Nobody needs to know what's in them. */
    public static final ItemDef SEALED_SUPPLIES = crated(def("sealed_supplies", "Sealed supplies", 60, 0x8A7B5C, "A sealed crate with no label. Somebody paid for this."));
    public static final ItemDef COMPONENT_LOT = crated(def("component_lot", "Component lot", 180, 0x6C7480, "A sealed lot of parts. Worth something to the right person."));
    private static ItemDef crated(ItemDef d) { d.gw = 2; d.gh = 2; d.weight = 4; d.stackable = false; return d; }
    public static final ItemDef STASH_BAG = stash();
    // melee weapons: carried in the grid, wielded in the hand
    public static final ItemDef KNIFE = melee("knife", "Knife", 60, ItemDef.Family.DAGGER, rpg.item.Tier.STEEL, 9, 8, 0.8f, 0.85f, ItemDef.DamageType.PIERCE, 1, 3, "A folding utility knife. Quick and quiet.");
    public static final ItemDef BAT = melee("bat", "Baseball Bat", 45, ItemDef.Family.MACE, null, 11, 26, 1.25f, 1.1f, ItemDef.DamageType.BLUNT, 1, 3, "An aluminium baseball bat.");
    public static final ItemDef POOL_CUE = melee("pool_cue", "Pool Cue", 30, ItemDef.Family.MACE, null, 8, 18, 1.4f, 1.0f, ItemDef.DamageType.BLUNT, 1, 4, "A wooden pool cue.");
    public static final ItemDef AXE = melee("axe", "Axe", 70, ItemDef.Family.AXE, rpg.item.Tier.STEEL, 12, 24, 1.1f, 1.15f, ItemDef.DamageType.SLASH, 1, 3, "A steel-headed axe.");
    public static final ItemDef NIGHTSTICK = melee("nightstick", "Baton", 40, ItemDef.Family.MACE, rpg.item.Tier.IRON, 8, 20, 1.0f, 1.0f, ItemDef.DamageType.BLUNT, 1, 3, "A police baton.");
    /*
     * each has its own way of being used (rpg.combat.MeleeStyle):
     * the knife slashes twice and stabs, fast and close, and barely moves a body; the baton is quick forehand and
     * backhand strikes whose heavy blow takes the legs out; the bat is slow, wide and committed, rings on contact and
     * throws a body; the pool cue jabs with its tip at the longest reach, sweeps on a heavy blow, and can snap; the axe
     * chops, slowest of all, and bites deep.
     */
    static {
        rpg.actor.Actor.Combat.Move R = rpg.actor.Actor.Combat.Move.LIGHT_R, L = rpg.actor.Actor.Combat.Move.LIGHT_L, T = rpg.actor.Actor.Combat.Move.THRUST;
        style(KNIFE, new float[]{0.07f, 0.07f, 0.13f}, new float[]{0.24f, 0.09f, 0.3f}, new rpg.actor.Actor.Combat.Move[]{R, L, T}, "swing.dagger", 1.15f, null, 1f, 1.0f, 0.6f, 0);
        style(NIGHTSTICK, new float[]{0.11f, 0.08f, 0.17f}, new float[]{0.28f, 0.12f, 0.32f}, new rpg.actor.Actor.Combat.Move[]{R, L}, "swing", 0.85f, "hit", 0.8f, 1.6f, 1.0f, 0);
        style(BAT, new float[]{0.24f, 0.13f, 0.34f}, new float[]{0.5f, 0.18f, 0.55f}, new rpg.actor.Actor.Combat.Move[]{R, L}, "swing.heavy", 0.85f, "metal.light", 1.35f, 1.5f, 1.8f, 0);
        style(POOL_CUE, new float[]{0.12f, 0.09f, 0.2f}, new float[]{0.34f, 0.15f, 0.4f}, new rpg.actor.Actor.Combat.Move[]{T, T, R}, "swing", 1.3f, "wood.light", 1.2f, 1.0f, 0.8f, 0.18f);
        style(AXE, new float[]{0.28f, 0.14f, 0.38f}, new float[]{0.55f, 0.2f, 0.6f}, new rpg.actor.Actor.Combat.Move[]{R, L}, "swing.heavy", 0.72f, "wood", 0.75f, 1.3f, 1.2f, 0);
        BAT.twoHand = true; POOL_CUE.twoHand = true; AXE.twoHand = true;   // swung with both hands
        rpg.render.ItemModels.custom = d -> { var own = rpg.render.StreetWeapons.of(d.id); if (own == null) own = rpg.render.CityGoods.of(d.id); return own != null ? own : rpg.render.Folded.of(d); };   // drawn as the modern things they are
    }
    private static void style(ItemDef d, float[] light, float[] heavy, rpg.actor.Actor.Combat.Move[] pattern, String swing, float swingPitch, String layer, float layerPitch, float impact, float shove, float snap) {
        d.speed = 1f;   // the style's timings are the weapon's own
        rpg.combat.MeleeStyle.register(d.id, new rpg.combat.MeleeStyle(light, heavy, pattern, swing, swingPitch, layer, layerPitch, impact, shove, snap));
    }
    // a throwable explosive: a fuse, a blast
    public static final ItemDef GRENADE = explosive("grenade", "Grenade", 12000, 0x4A5A30, "A fragmentation grenade. Thrown, it goes off three seconds later wherever it lies.");
    public static final ItemDef STICKY_BOMB = explosive("sticky_bomb", "Sticky Bomb", 16000, 0x5A3A2A, "An adhesive explosive. Thrown, it sticks to the first thing it touches and goes off on its fuse.");
    public static final ItemDef PAINT_KIT = def("paint_kit", "Gun paint kit", 40, 0x5A6A3A, "The Gunstore's refinishing supplies: one is used for each gun repainted.");
    public static final ItemDef PISTOL_AMMO = ammo("pistol_ammo", "Pistol rounds", 20, 30, "Loose pistol rounds.");
    public static final ItemDef MAGNUM_AMMO = ammo("magnum_ammo", "Revolver rounds", 30, 18, "Loose revolver cartridges.");
    public static final ItemDef SHOTGUN_SHELLS = ammo("shotgun_shells", "Shotgun shells", 25, 12, "Loose shotgun shells.");
    public static final ItemDef RIFLE_AMMO = ammo("rifle_ammo", "Assault rifle rounds", 35, 30, "Loose assault rifle rounds.");
    public static final ItemDef SMG_AMMO = ammo("smg_ammo", "SMG rounds", 25, 30, "Loose SMG rounds.");
    public static final ItemDef SMALL_RIFLE_AMMO = ammo("small_rifle_ammo", "Small rifle rounds", 30, 30, "Loose small rifle rounds.");
    public static final ItemDef TACTICAL_RIFLE_AMMO = ammo("tactical_rifle_ammo", "Tactical rifle rounds", 40, 20, "Loose tactical rifle rounds.");
    public static final ItemDef SNIPER_RIFLE_AMMO = ammo("sniper_rifle_ammo", "Sniper rifle rounds", 50, 10, "Loose sniper rifle rounds.");
    public static final ItemDef MACHINE_GUN_AMMO = ammo("machine_gun_ammo", "Machine gun rounds", 45, 60, "Loose machine gun rounds.");
    /** What the gun counter stocks, one box per class of gun. */
    public static final java.util.List<String> AMMO = java.util.List.of("pistol_ammo", "magnum_ammo", "smg_ammo", "shotgun_shells", "rifle_ammo", "small_rifle_ammo", "tactical_rifle_ammo", "sniper_rifle_ammo", "machine_gun_ammo");
    static { Guns.init(); for (Guns.Model m : Guns.MODELS.values()) register(m); }
    public static final ItemDef PISTOL = Items.find("pistol");
    public static final ItemDef RIFLE = Items.find("rifle");


    private static void register(Guns.Model m) {
        Gun kind = m.cls().carry;
        ItemDef d = gun(m.id(), m.name(), m.price(), 0x2A2C30, kind, m.examine() + " (" + m.cls().label + ")");
        d.maxCharges = m.magazine();
        d.gunGrip = kind == Gun.HANDGUN ? 1 : 2;
        d.gunAction = switch (m.cls()) {
            case PISTOL -> ItemDef.GUN_MAGAZINE_PISTOL; case REVOLVER -> ItemDef.GUN_CYLINDER; case SHOTGUN -> m.look().feed() == rpg.render.GunModels.FEED_BOX ? ItemDef.GUN_MAGAZINE_LONG : ItemDef.GUN_SHELLS;
            case SNIPER_RIFLE -> m.mode() == Guns.Mode.BOLT ? ItemDef.GUN_BOLT : ItemDef.GUN_MAGAZINE_LONG;
            case MACHINE_GUN -> m.look().feed() == rpg.render.GunModels.FEED_DRUM ? ItemDef.GUN_MAGAZINE_LONG : ItemDef.GUN_BELT;
            case SMALL_RIFLE -> m.look().feed() == rpg.render.GunModels.FEED_TUBE ? ItemDef.GUN_SHELLS : ItemDef.GUN_MAGAZINE_LONG; default -> ItemDef.GUN_MAGAZINE_LONG; };
        GUNS.put(m.id(), new GunStats(kind, m.damage(), m.range(), m.interval(), m.magazine(), m.ammo()));
    }
    private static ItemDef gun(String id, String name, int value, int color, Gun kind, String examine) {
        ItemDef d = def(id, name, value, color, examine);
        d.slot = ItemDef.Slot.MAIN; d.family = ItemDef.Family.CROSSBOW; d.twoHand = false;   // held as the crossbow is (both hands, the crossbow pose); twoHand would be a sword grip
        d.reach = 1.0f; d.damage = 0.3f; d.impact = 4; d.damageType = ItemDef.DamageType.BLUNT;
        d.gw = kind == Gun.LONG_GUN ? 5 : 2; d.gh = 2; d.weight = kind == Gun.LONG_GUN ? 3.6f : 0.9f;
        return d;
    }
    private static ItemDef melee(String id, String name, int value, ItemDef.Family f, rpg.item.Tier t, float dmg, float impact, float reach, float speed, ItemDef.DamageType type, int gw, int gh, String examine) {
        ItemDef d = def(id, name, value, t == null ? 0x8A8E96 : t.color, examine);
        d.slot = ItemDef.Slot.MAIN; d.family = f; d.tier = t; d.damage = dmg * rpg.combat.CombatMath.HP_SCALE; d.impact = impact; d.reach = reach; d.speed = speed; d.damageType = type;
        d.reqSkill = rpg.skill.Skill.ATTACK; d.reqLevel = 0; d.guard = f == ItemDef.Family.DAGGER ? 0.3f : 0.45f; d.gw = gw; d.gh = gh; d.weight = 0.8f;
        return d;
    }
    private static ItemDef explosive(String id, String name, int value, int color, String examine) {
        ItemDef d = def(id, name, value, color, examine);
        d.slot = ItemDef.Slot.MAIN; d.family = ItemDef.Family.THROWN; d.thrown = id.equals("sticky_bomb") ? "sticky" : "grenade"; d.stackable = true; d.maxStack = 2; d.gw = 1; d.gh = 2; d.damage = 0; d.reqLevel = 0; d.weight = 0.4f;
        return d;
    }
    /** The HUD icon for a held melee weapon or explosive (null when none). */
    public static String meleeIcon(ItemDef d) {
        if (d == null) return null;
        return switch (d.id) { case "knife" -> "weapon_knife"; case "bat" -> "weapon_bat"; case "pool_cue" -> "weapon_poolcue"; case "axe" -> "weapon_battleaxe"; case "nightstick" -> "weapon_nightstick"; case "grenade", "sticky_bomb" -> "weapon_grenade"; default -> null; };
    }
    /** One of these is one round, Chris. Price is for the box, and the box is how many come in it. */
    private static ItemDef ammo(String id, String name, int price, int box, String examine) {
        ItemDef d = def(id, name, Math.max(1, Math.round((float) price / box)), 0x9A7A3A, examine); d.box = box;
        d.stackable = true;
        d.maxStack = 60; return d;
    }
    private static ItemDef stash() {
        ItemDef d = def("stash_bag", "Duffel bag", 60, 0x30343A, "Holds more than it looks. No guns. You die with it, it's gone.");
        d.family = ItemDef.Family.BAG; d.slot = ItemDef.Slot.DUFFEL; d.bagW = 6; d.bagH = 5; d.gw = 4; d.gh = 3;
        return d;
    }
    public static boolean drink(ItemDef d) { return d == SODA || d == COFFEE || cocktail(d); }
    /**
     * The interface cue for picking a stack up (rpg.audio.Sfx.pickup): anything the police would seize (stolen goods, hot
     * goods, street commodities) is illegal; a weapon or its ammunition is a weapon; cash is money; food and drink are food.
     */
    public static String pickupCue(dark.City city, rpg.item.ItemStack s) {
        ItemDef d = s.def;
        if (s.stolen || d == HOT_GOODS || city != null && city.market.commodity(d)) return "illegalpickup";
        if (firearm(d) || d.slot == ItemDef.Slot.MAIN && d.damage > 0 || d.id.endsWith("_ammo") || d == SHOTGUN_SHELLS || d.id.equals("grenade") || d.id.equals("sticky_bomb")) return "weaponpickup";
        if (d == rpg.item.Items.COINS) return "moneypickup";
        if (NUTRITION.containsKey(d.id) || d.heal > 0) return "foodpickup";
        return null;
    }
    public static boolean firearm(ItemDef d) { return d != null && GUNS.containsKey(d.id); }
    /** The HUD icon for a gun (its model's). */
    public static String icon(ItemDef d) { Guns.Model m = Guns.model(d); return m == null ? "weapon_unarmed" : m.icon(); }
    public static Gun gunClass(ItemDef d) { GunStats s = d == null ? null : GUNS.get(d.id); return s == null ? null : s.kind(); }
    /**
     * A garment as a carried item (a garment is one owned instance): taken off a body or out of a container it is
     * carried in the pack until put away in a wardrobe, where it joins the collection and can be worn. One definition
     * per catalog line; the instance's own provenance travels on the stack.
     */
    public static ItemDef garment(String sku, String name, int color) {
        ItemDef d = Items.find("garment_" + sku);
        if (d != null) return d;
        d = def("garment_" + sku, name, 10, color, "Clothing. Put it away in a wardrobe to wear it.");
        d.gw = 2; d.gh = 2; d.weight = 0.3f;
        return d;
    }
    public static String garmentSku(ItemDef d) { return d != null && d.id.startsWith("garment_") ? d.id.substring(8) : null; }
    /** Loads the class so its items are registered (called at session start). */
    public static void init() { }
}
