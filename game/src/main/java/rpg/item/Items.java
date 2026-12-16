package rpg.item;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.item.ItemDef.DamageType;
import rpg.item.ItemDef.Family;
import rpg.item.ItemDef.Slot;
import rpg.skill.Skill;

/**
 * Every item definition in the test map's content set. Stats are tuning data derived from tier power, not balance.
 * Requirement mapping (the GDD fixes swords to Strength and armor to Defense; the rest is prototype configuration):
 * swords Strength; axes, maces, daggers Attack; armor, helmets, shields Defense; bows Marksmanship.
 */
public final class Items {
    private Items() {}

    private static final Map<String, ItemDef> BY_ID = new LinkedHashMap<>();

    public static ItemDef get(String id) {
        ItemDef d = BY_ID.get(id);
        if (d == null) throw new IllegalArgumentException("no item " + id);
        return d;
    }
    public static ItemDef find(String id) { return BY_ID.get(id); }
    /** (DarkProject) An item another game layer defines (dark.item.CityItems), registered beside the inherited ones. */
    public static ItemDef register(ItemDef d) {
        if (BY_ID.containsKey(d.id)) return BY_ID.get(d.id);
        BY_ID.put(d.id, d);
        return d;
    }
    public static Collection<ItemDef> all() { return BY_ID.values(); }

    private static ItemDef def(String id, String name, int value, int color, String examine) {
        ItemDef d = new ItemDef(id, name);
        d.value = value; d.color = color; d.examine = examine;
        if (BY_ID.put(id, d) != null) throw new IllegalStateException("duplicate item " + id);
        return d;
    }
    private static ItemDef stack(String id, String name, int value, int color, String examine) { ItemDef d = def(id, name, value, color, examine); d.stackable = true; return d; }

    /** A tool held in the hand to work a gathering spot (gamefixes: the right tool, wielded and used). */
    private static ItemDef tool(String id, String name, int value, int color, String examine, Skill skill) {
        ItemDef d = def(id, name, value, color, examine);
        d.slot = Slot.MAIN; d.family = Family.TOOL; d.toolSkill = skill; d.toolPower = 1; d.reach = 1.2f;
        d.damage = 0.2f; d.impact = 4; d.damageType = DamageType.BLUNT;
        return d;
    }
    private static ItemDef torch() {
        ItemDef d = def("torch", "Torch", 6, 0x6A4628, "A pitch-soaked torch. Wield it and raise it (the guard key) to light it.");
        d.slot = Slot.MAIN; d.family = Family.TORCH; d.reach = 0.9f; d.speed = 1f;
        d.damage = 1.5f * rpg.combat.CombatMath.HP_SCALE; d.impact = 8; d.damageType = DamageType.BLUNT;
        return d;
    }
    private static ItemDef garment(String id, String name, Slot slot) {
        ItemDef item=def(id,name,25,0xA89476,"A fitted linen garment."); item.slot=slot;item.family=Family.ARMOR;
        item.reqSkill=Skill.DEFENSE;item.reqLevel=1;item.armor=0.5f;return item;
    }
    private static ItemDef bones(String id, String name, int value, int color, String examine, int xp) { return def(id, name, value, color, examine); }
    private static ItemDef food(String id, String name, int value, int heal, int color) { ItemDef d = def(id, name, value, color, "Restores " + heal + " HP."); d.heal = heal; return d; }

    // ------------------------------------------------------------------ resources and tools
    public static final ItemDef COINS = stack("coins", "Cash", 1, 0x6E9A5A, "Loose bills and change. Picked up, it goes in your pocket.");
    public static final ItemDef LOGS = def("logs", "Logs", 4, 0x8A6034, "Logs cut from a tree.");
    public static final ItemDef OAK_LOGS = def("oak_logs", "Oak logs", 10, 0x9C7444, "Logs cut from an oak.");
    public static final ItemDef WILLOW_LOGS = def("willow_logs", "Willow logs", 16, 0x7A7040, "Logs cut from a willow.");
    // the other timbers a tree surgeon or a sawmill handles
    public static final ItemDef PALM_LOGS = def("palm_logs", "Palm logs", 22, 0xC0A070, "Fibrous logs from an oasis palm.");
    public static final ItemDef ACACIA_LOGS = def("acacia_logs", "Acacia logs", 26, 0xC87A3C, "Hard logs from a flat-topped acacia, orange at the heart.");
    public static final ItemDef DEADWOOD_LOGS = def("deadwood_logs", "Deadwood logs", 30, 0x9A8C78, "Dry grey logs from a tree long dead. They burn hot and fast.");
    public static final ItemDef CYPRESS_LOGS = def("cypress_logs", "Cypress logs", 38, 0xB08A5C, "Fragrant logs from a tall cypress.");
    /**
     * (0.5.2) Every wood that burns, by the Firemaking level it takes and the experience a fire of it gives - the old
     * three were named one by one in the tinderbox's code, so a new wood could not be lit at all.
     */
    public static final java.util.Map<ItemDef, int[]> WOODS = new java.util.LinkedHashMap<>();
    static {
        WOODS.put(LOGS, new int[]{1, 40}); WOODS.put(OAK_LOGS, new int[]{15, 60}); WOODS.put(WILLOW_LOGS, new int[]{30, 90});
        WOODS.put(PALM_LOGS, new int[]{35, 105}); WOODS.put(ACACIA_LOGS, new int[]{40, 120}); WOODS.put(DEADWOOD_LOGS, new int[]{45, 140});
        WOODS.put(CYPRESS_LOGS, new int[]{50, 160});
    }
    public static final ItemDef COPPER_ORE = def("copper_ore", "Copper ore", 5, 0xC07040, "Ore with copper in it.");
    public static final ItemDef TIN_ORE = def("tin_ore", "Tin ore", 5, 0xA8A8A0, "Ore with tin in it.");
    public static final ItemDef STONE_BLOCK = def("stone_block", "Quarry stone block", 9, 0x92928A, "Usable masonry cut from a supported quarry face.");
    public static final ItemDef CLAY = def("clay", "Clay", 5, 0x9C7258, "Workable clay from a dry bank.");
    public static final ItemDef CLOTH = def("cloth_roll", "Cloth", 12, 0xB6A78C, "A roll of finished cloth for a tailor's patterns.");
    // (0.3.5, gamefixes: the textile industry) the fibres and every stage they pass through on their way to cloth:
    // sorted, washed and carded; spun; woven; fulled; dyed; finished
    public static final ItemDef SHEARS = tool("shears", "Shears", 90, 0x9A9AA0, "Wield them to shear a sheep of its fleece.", Skill.HARVESTING);
    public static final ItemDef COTTON = def("cotton", "Cotton", 14, 0xF4F2EC, "Cotton bolls picked from the plant: seed and fibre together.");
    public static final ItemDef COTTON_SEEDS = stack("cotton_seeds", "Cotton seeds", 3, 0xD8C8A8, "Sow them in a garden plot to grow cotton.");
    public static final ItemDef CLEAN_WOOL = def("clean_wool", "Clean wool", 60, 0xF6F2E6, "Wool sorted, washed and carded: ready to spin.");
    public static final ItemDef CLEAN_COTTON = def("clean_cotton", "Clean cotton", 20, 0xFAF8F2, "Cotton picked free of its seed and carded.");
    public static final ItemDef YARN = stack("yarn", "Woollen yarn", 40, 0xE8DCC0, "Spun wool, wound for the loom.");
    public static final ItemDef COTTON_THREAD = stack("cotton_thread", "Cotton thread", 15, 0xF0EEE6, "Spun cotton, wound for the loom.");
    public static final ItemDef LINEN_THREAD = stack("linen_thread", "Linen thread", 8, 0xC8BC9A, "Spun flax, wound for the loom.");
    public static final ItemDef LOOM_CLOTH = def("loom_cloth", "Loom-state cloth", 70, 0xD8CCAC, "Cloth straight off the loom: loose and oily, to be fulled.");
    public static final ItemDef FULLED_CLOTH = def("fulled_cloth", "Fulled cloth", 90, 0xCCC0A0, "Cloth washed, trodden and shrunk tight: ready to dye or to finish.");
    public static final ItemDef DYED_CLOTH = def("dyed_cloth", "Dyed cloth", 110, 0x9A3A3A, "Fulled cloth dyed a deep berry red. It wants finishing.");
    public static final ItemDef FINE_CLOTH = def("fine_cloth", "Fine cloth", 160, 0xA84040, "Dyed cloth sheared and pressed: the finest cloth there is to buy.");
    public static final ItemDef CLOTH_HOOD = garment("cloth_hood", "Linen hood", Slot.HEAD);
    public static final ItemDef CLOTH_TUNIC = garment("cloth_tunic", "Linen tunic", Slot.BODY);
    public static final ItemDef IRON_ORE = def("iron_ore", "Iron ore", 17, 0x7A5A48, "Ore with iron in it.");
    public static final ItemDef COAL = def("coal", "Coal", 22, 0x222226, "Fuel for smelting steel.");
    public static final ItemDef BRONZE_BAR = def("bronze_bar", "Bronze bar", 12, 0xB0703A, "A bar of bronze.");
    public static final ItemDef IRON_BAR = def("iron_bar", "Iron bar", 28, 0x6E6E72, "A bar of iron.");
    public static final ItemDef STEEL_BAR = def("steel_bar", "Steel bar", 50, 0x9CA4AE, "A bar of steel.");
    // (0.3.7, gamefixes: the Mining overhaul) the rest of the ladder: what is dug, and the bar it is smelted into (rpg.item.Minerals)
    public static final ItemDef WROUGHT_IRON_ORE = def("wrought_iron_ore", "Wrought iron ore", 11, 0x6A5E58, "Ore that smelts into soft wrought iron: drawn into rings for chainmail.");
    public static final ItemDef GRANITE_BLOCK = def("granite_block", "Granite block", 60, 0x8A847C, "A block of granite broken from the rock.");
    public static final ItemDef WROUGHT_IRON_BAR = def("wrought_iron_bar", "Wrought iron bar", 20, 0x8A8F96, "A bar of wrought iron.");
    public static final ItemDef RAW_SHRIMP = def("raw_shrimp", "Raw shrimp", 3, 0xC89080, "Needs cooking.");
    public static final ItemDef SHRIMP = food("shrimp", "Shrimp", 6, 3, 0xE8A070);
    public static final ItemDef RAW_CRAB = def("raw_crab", "Raw crab", 14, 0xB04A30, "Needs cooking.");
    public static final ItemDef CRAB = food("crab", "Crab meat", 26, 8, 0xE07A50);
    public static final ItemDef RAW_TROUT = def("raw_trout", "Raw trout", 12, 0x9AA0A8, "Needs cooking.");
    public static final ItemDef TROUT = food("trout", "Trout", 20, 7, 0xC08A60);
    public static final ItemDef BURNT_FISH = def("burnt_fish", "Burnt fish", 1, 0x302820, "Oops.");
    public static final ItemDef BREAD = food("bread", "Bread", 8, 5, 0xD8A860);
    public static final ItemDef BERRIES = food("berries", "Redberries", 4, 2, 0xC02030);
    public static final ItemDef GUAM = def("guam", "Guam leaf", 8, 0x50A040, "A common herb.");
    public static final ItemDef FLAX = def("flax", "Flax", 3, 0xB8B070, "Spun into bowstrings.");
    public static final ItemDef BOWSTRING = def("bowstring", "Bowstring", 8, 0xE0E0C8, "For stringing bows.");
    public static final ItemDef PLANK = def("plank", "Plank", 10, 0xB08850, "Sawn timber.");
    public static final ItemDef OAK_PLANK = def("oak_plank", "Oak plank", 24, 0xC09858, "Sawn oak.");
    // animal products (GDD 2.7 catalog: Meat 38, Rawhide 105, Wool 45, Egg 9, Milk 18, Feather 3, Animal Feed 15; simple cooked food 55)
    public static final ItemDef RAW_MEAT = def("raw_meat", "Raw meat", 38, 0xB8463C, "Needs cooking.");
    public static final ItemDef COOKED_MEAT = food("cooked_meat", "Cooked meat", 55, 6, 0x8A4A2A);
    public static final ItemDef BURNT_MEAT = def("burnt_meat", "Burnt meat", 1, 0x2E2420, "Charred through.");
    public static final ItemDef RAWHIDE = def("rawhide", "Rawhide", 105, 0xA8805A, "An untanned hide.");
    public static final ItemDef WOOL = def("wool", "Wool", 45, 0xEDE8DA, "Shorn from a sheep.");
    public static final ItemDef EGG = def("egg", "Egg", 9, 0xEFE6D0, "A hen's egg.");
    public static final ItemDef MILK = def("milk", "Bucket of milk", 18, 0xF4F2EC, "Fresh cow's milk.");
    public static final ItemDef FEATHER = stack("feather", "Feather", 3, 0xF2F0EA, "Light and soft.");
    public static final ItemDef ANIMAL_FEED = def("animal_feed", "Animal feed", 15, 0xC8A858, "A sack of grain for livestock.");
    public static final ItemDef BONES = bones("bones", "Bones", 2, 0xE8E4D8, "An animal's bones, picked clean. A dog will thank you for them.", 0);
    public static final ItemDef BIG_BONES = bones("big_bones", "Big bones", 6, 0xF0ECE0, "A big animal's bones, picked clean. A dog will thank you for them.", 0);
    public static final ItemDef RARE_FOSSIL = def("rare_fossil", "Rare fossil", 750, 0xA89878, "A stone slab: a tiny raptor skeleton in amber, leaf marks pressed all around it.");
    public static final ItemDef POT = def("pot", "Pot", 1, 0x9A5A3A, "An empty clay pot.");
    public static final ItemDef BUCKET = def("bucket", "Bucket", 2, 0x9A7246, "An empty wooden bucket. Fill it at water, or milk a cow into it.");
    public static final ItemDef BUCKET_OF_WATER = def("bucket_of_water", "Bucket of water", 6, 0x4A7AB0, "A bucket full of water. Empty it on a fire to put it out.");
    public static final ItemDef ARROW_SHAFT = stack("arrow_shaft", "Arrow shaft", 1, 0xA88050, "Needs a head.");
    public static final ItemDef TINDERBOX = def("tinderbox", "Tinderbox", 2, 0x806040, "Lights fires.");
    public static final ItemDef HAMMER = def("hammer", "Hammer", 4, 0x707070, "For smithing and building.");
    /** (0.3.0, gamefixes) a torch: wielded, lit with the guard button (no tinderbox needed), it lights the way - and sets light to what it strikes. */
    public static final ItemDef TORCH = torch();
    /** (0.3.0) a saddle: put on a tamed horse, it can be steered - and it carries saddlebags. */
    public static final ItemDef SADDLE = def("saddle", "Saddle", 60, 0x6A3E22, "A leather riding saddle with saddlebags. Put it on a tamed horse to ride it properly.");
    public static final ItemDef SNARE = def("snare", "Rabbit snare", 12, 0x8D7852, "A reusable snare for real wildlife crossings.");
    public static final ItemDef KNIFE = def("knife", "Knife", 3, 0xB0B0B8, "For crafting.");
    public static final ItemDef FISHING_ROD = tool("fishing_rod", "Fishing rod", 5, 0x806040, "Wield it and cast at a fishing spot for trout.", Skill.FISHING);
    public static final ItemDef FISHING_NET = tool("small_fishing_net", "Small fishing net", 5, 0xB8A878, "Wield it and cast it at a fishing spot for shrimp.", Skill.FISHING);
    public static final ItemDef CRAB_CAGE = tool("crab_cage", "Crab cage", 12, 0x8A6A44, "Wield it and set it at a fishing spot for crabs.", Skill.FISHING);
    /** (0.3.5) The gear for the bigger catches (GDD 3.7 fishing methods): the harpoon for the great fish of the deep, the pot for lobster, and bait for the rod. */
    public static final ItemDef HARPOON = tool("harpoon", "Harpoon", 460, 0x8A8A90, "Wield it at a fishing spot to take the big fish: tuna, swordfish, sharks, eels, marlin and whales.", Skill.FISHING);
    public static final ItemDef LOBSTER_POT = tool("lobster_pot", "Lobster pot", 430, 0x7A5A3A, "Wield it and set it on the sea bed at a fishing spot for lobster.", Skill.FISHING);
    public static final ItemDef FISHING_BAIT = stack("fishing_bait", "Fishing bait", 4, 0x9A7050, "Worms and scraps. On a rod's hook, the fish come to it sooner; one is used for each fish landed.");
    static {
        // (0.3.5, gamefixes: all the fish added) a raw catch and a cooked dish for every kind of fish there is (the
        // shrimp, crab and trout were already here)
        for (rpg.fishing.FishKind k : rpg.fishing.FishKind.values()) {
            if (k == rpg.fishing.FishKind.STARFISH) { def("starfish", "Starfish", k.value(), k.back, "A starfish from the sea bed. Not for eating; collectors and apothecaries buy them."); continue; }
            String raw = "raw_" + k.stem();
            if (BY_ID.containsKey(raw)) continue;
            def(raw, "Raw " + k.title.toLowerCase(), k.value(), k.back, "Needs cooking.");
            food(k.stem(), k == rpg.fishing.FishKind.WHALE ? "Whale steak" : k.title, Math.round(k.value() * 1.8f), k.heal(), k.belly);
        }
    }
    public static final ItemDef LOCKPICK = def("lockpick", "Lockpick", 20, 0x909098, "For locks that are not yours.");
    public static final ItemDef SEALED_LETTER = def("sealed_letter", "Sealed letter", 0, 0xE8DCB0, "A test-quest delivery.");
    public static final ItemDef SHED_KEY = def("shed_key", "Shed key", 0, 0xC0A040, "Opens the skill shed's locked store.");

    // ------------------------------------------------------------------ ranged
    public static final ItemDef SHORTBOW = bow("shortbow", "Shortbow", 1, 10, 30, 0x9A7040);
    public static final ItemDef OAK_BOW = bow("oak_shortbow", "Oak shortbow", 15, 16, 80, 0xB08A50);
    public static final ItemDef WILLOW_BOW = bow("willow_shortbow", "Willow shortbow", 30, 24, 160, 0x8A8048);
    public static final ItemDef BRONZE_ARROWS = arrows("bronze_arrows", "Bronze arrows", 1, 4, 1, 0xB0703A);
    public static final ItemDef IRON_ARROWS = arrows("iron_arrows", "Iron arrows", 15, 9, 3, 0x6E6E72);
    /** Alcohol and tobacco (GDD 3.5: content tags for low-Honor corpse loot; their effects are open): an ale warms, a pipe's worth of tobacco is a trade good. */
    /**
     * (0.3.4, gamefixes: ale and the glass bottle) Ale comes in a stoppered glass bottle: drunk, it lends the drinker five
     * levels of Strength that ebb away over a few minutes (Skills.boost), and leaves the bottle. The diners brew it from
     * barley and hops with a bottle of water; an empty bottle is filled at any water's edge, or thrown - it breaks where
     * it lands, and the crash draws whoever hears it to look.
     */
    public static final ItemDef ALE = def("ale", "Ale", 8, 0xB07A2A, "A stoppered bottle of brown ale. It puts some strength in the arm for a while.");
    public static final ItemDef GLASS_BOTTLE = stack("glass_bottle", "Glass bottle", 3, 0x9AC8B0, "An empty glass bottle. Fill it at water, or throw it: it breaks loudly where it lands.");
    public static final ItemDef WATER_BOTTLE = def("bottle_of_water", "Bottle of water", 4, 0x7AB8D8, "A glass bottle of clear water, for brewing.");
    static { GLASS_BOTTLE.slot = Slot.MAIN; GLASS_BOTTLE.family = Family.THROWN; GLASS_BOTTLE.thrown = "bottle"; GLASS_BOTTLE.reqSkill = Skill.ARCHERY; GLASS_BOTTLE.reqLevel = 1;
        GLASS_BOTTLE.damage = 1.2f * rpg.combat.CombatMath.HP_SCALE; GLASS_BOTTLE.impact = 6; GLASS_BOTTLE.damageType = DamageType.BLUNT; GLASS_BOTTLE.speed = 0.8f; ALE.strengthBoost = 5; }
    public static final ItemDef BARLEY = stack("barley", "Barley", 3, 0xD8B860, "A sheaf of ripe barley, for the brewer.");
    public static final ItemDef HOPS = stack("hops", "Hops", 4, 0x9AC060, "Green hop cones, bitter and sticky. They flavour ale.");
    public static final ItemDef BARLEY_SEEDS = stack("barley_seeds", "Barley seeds", 2, 0xC8B070, "A twist of barley seed. Sow it in a tilled plot.");
    public static final ItemDef HOP_SEEDS = stack("hop_seeds", "Hop seeds", 3, 0x7A9050, "A twist of hop seed. Sow it in a tilled plot.");
    /** (0.3.4, gamefixes: the duck and the deer) what they give when butchered: their own meat, a buck's antlers. */
    public static final ItemDef RAW_VENISON = def("raw_venison", "Raw venison", 48, 0xA0342E, "Needs cooking.");
    public static final ItemDef VENISON = food("venison", "Venison", 70, 8, 0x7A3A22);
    public static final ItemDef RAW_DUCK = def("raw_duck", "Raw duck", 30, 0xD88A7A, "Needs cooking.");
    public static final ItemDef ROAST_DUCK = food("roast_duck", "Roast duck", 44, 6, 0xA8622A);
    public static final ItemDef ANTLER = def("antler", "Antler", 60, 0xD8C8A8, "A deer's antler, branched and hard as bone.");
    /**
     * (0.3.2, gamefixes: apples, carrots and cabbage) what the farms and orchards grow: eaten raw they restore a little,
     * fed to a horse they are a treat; the seeds go back into a tilled plot; a kitchen cooks them into a stew
     * and mulls apples into hot cider.
     */
    public static final ItemDef APPLE = food("apple", "Apple", 4, 2, 0xC8302A);
    public static final ItemDef CARROT = food("carrot", "Carrot", 3, 2, 0xE87A22);
    public static final ItemDef CABBAGE = food("cabbage", "Cabbage", 6, 3, 0x7AAA4A);
    // (0.3.7, gamefixes: the Harvesting overhaul) the rest of the kitchen garden, and the seed for each
    public static final ItemDef POTATO = food("potato", "Potato", 4, 2, 0xB8955A);
    public static final ItemDef ONION = food("onion", "Onion", 5, 2, 0xC8A04A);
    public static final ItemDef TOMATO = food("tomato", "Tomato", 8, 3, 0xD23A26);
    public static final ItemDef SWEETCORN = food("sweetcorn", "Sweetcorn", 12, 4, 0xF0CC3A);
    public static final ItemDef POTATO_SEEDS = stack("potato_seeds", "Seed potatoes", 2, 0xA8854A, "Small seed potatoes. Sow them in a tilled plot.");
    public static final ItemDef ONION_SEEDS = stack("onion_seeds", "Onion seeds", 3, 0x4A4034, "A twist of onion seed. Sow it in a tilled plot.");
    public static final ItemDef TOMATO_SEEDS = stack("tomato_seeds", "Tomato seeds", 4, 0xD8C890, "A twist of tomato seed. Sow it in a tilled plot.");
    public static final ItemDef SWEETCORN_SEEDS = stack("sweetcorn_seeds", "Sweetcorn seeds", 6, 0xE8C040, "A twist of sweetcorn kernels. Sow them in a tilled plot.");
    public static final ItemDef CARROT_SEEDS = stack("carrot_seeds", "Carrot seeds", 2, 0xC8A060, "A twist of carrot seed. Sow it in a tilled plot.");
    public static final ItemDef CABBAGE_SEEDS = stack("cabbage_seeds", "Cabbage seeds", 3, 0x8A7050, "A twist of cabbage seed. Sow it in a tilled plot.");
    public static final ItemDef VEGETABLE_STEW = food("vegetable_stew", "Vegetable stew", 16, 7, 0xA8702A);
    public static final ItemDef HOT_CIDER = food("hot_cider", "Hot cider", 9, 3, 0xD89A3A);
    public static final ItemDef TOBACCO = def("pipe_tobacco", "Pipe tobacco", 18, 0x6A4A28, "A twist of dark pipe tobacco. Worth something to the right buyer.");

    // ------------------------------------------------------------------ tier equipment
    public static final List<ItemDef> TIER_GEAR = new ArrayList<>();

    static {
        for (Tier t : Tier.values()) {
            String k = t.name().toLowerCase();
            int p = t.power;
            if (t.armour()) armor(def(k + "_helm", t.title + " helm", 20 * p * p, t.color, t.title + " head armor."), Slot.HEAD, t, 1.5f * p + 1);
            if (t.armour()) armor(def(k + "_body", t.title + " body", 50 * p * p, t.color, t.title + " body armor."), Slot.BODY, t, 4f * p + 2);
            if (t.armour()) armor(def(k + "_legs", t.title + " legs", 35 * p * p, t.color, t.title + " leg armor."), Slot.LEGS, t, 2.5f * p + 1);
            // every tier carries all thirteen melee families and the five ranged ones (GDD 2.4: tier labels are progression
            // categories - a Stone spear is a knapped-stone one); Chainmail makes no shields
            // the heft: the heavy late metals are a hair slower in the hand
            float heft = 1f + Math.max(0, p - 6) * 0.006f;
            weapon(def(k + "_sword", t.title + " sword", 30 * p * p, t.color, "A " + t.title.toLowerCase() + " sword. Quick, one-handed."), Family.SWORD, t, t.requirement, 6 + 5 * p, 10 + 4 * p, 1.25f, heft, DamageType.SLASH);
            ItemDef great = def(k + "_2hsword", t.title + " 2h sword", 55 * p * p, t.color, "A " + t.title.toLowerCase() + " greatsword: two hands, long reach, a slow and heavy cut.");
            weapon(great, Family.SWORD, t, t.requirement, 9 + 7.5f * p, 20 + 6 * p, 1.7f, heft, DamageType.SLASH);
            great.twoHand = true;
            // a woodcutting axe: one hand, a short haft, made for felling (gamefixes); a battleaxe is the fighting one
            weapon(def(k + "_axe", t.title + " axe", 18 * p * p, t.color, "A woodcutting axe: one-handed, for felling trees."), Family.AXE, t, t.requirement, 4 + 3 * p, 12 + 3 * p, 1.0f, heft, DamageType.SLASH);
            ItemDef battle = def(k + "_battleaxe", t.title + " battleaxe", 48 * p * p, t.color, "A two-handed " + t.title.toLowerCase() + " battleaxe: brutal, slow, and no use on a tree.");
            weapon(battle, Family.AXE, t, t.requirement, 9 + 7 * p, 26 + 7 * p, 1.45f, heft, DamageType.SLASH);
            battle.twoHand = true;
            weapon(def(k + "_mace", t.title + " mace", 26 * p * p, t.color, "Good against armor."), Family.MACE, t, t.requirement, 5 + 4.5f * p, 22 + 6 * p, 1.15f, heft, DamageType.BLUNT);
            weapon(def(k + "_dagger", t.title + " dagger", 14 * p * p, t.color, "Short and quick."), Family.DAGGER, t, t.requirement, 4 + 3.5f * p, 6 + 2 * p, 0.8f, heft, DamageType.PIERCE);
            weapon(def(k + "_pickaxe", t.title + " pickaxe", 22 * p * p, t.color, "Mines rock: the better the metal, the faster."), Family.PICKAXE, t, t.requirement, 4 + 3 * p, 12 + 3 * p, 1.15f, heft, DamageType.PIERCE);
            weapon(def(k + "_longsword", t.title + " longsword", 40 * p * p, t.color, "A long, one-handed blade: reach for a little speed."), Family.LONGSWORD, t, t.requirement, 7 + 5.6f * p, 12 + 4.5f * p, 1.5f, heft * 1.1f, DamageType.SLASH);
            weapon(def(k + "_scimitar", t.title + " scimitar", 32 * p * p, t.color, "A curved blade, quick and wicked."), Family.SCIMITAR, t, t.requirement, 5.5f + 4.8f * p, 9 + 3.5f * p, 1.2f, heft * 0.88f, DamageType.SLASH);
            weapon(def(k + "_warhammer", t.title + " warhammer", 36 * p * p, t.color, "A heavy hammer that staggers whatever it hits."), Family.WARHAMMER, t, t.requirement, 6 + 5.2f * p, 30 + 8 * p, 1.2f, heft * 1.25f, DamageType.BLUNT);
            ItemDef spear = def(k + "_spear", t.title + " spear", 30 * p * p, t.color, "A long spear: keep them at its point.");
            weapon(spear, Family.SPEAR, t, t.requirement, 6.5f + 5 * p, 12 + 4 * p, 2.0f, heft * 1.05f, DamageType.PIERCE);
            spear.twoHand = true;
            weapon(def(k + "_claws", t.title + " claws", 28 * p * p, t.color, "Blades over the knuckles: close, fast, vicious."), Family.CLAWS, t, t.requirement, 4.5f + 4 * p, 6 + 2 * p, 0.6f, heft * 0.75f, DamageType.SLASH);
            ItemDef hal = def(k + "_halberd", t.title + " halberd", 50 * p * p, t.color, "An axe-blade and a spike on a long pole: the longest reach there is.");
            weapon(hal, Family.HALBERD, t, t.requirement, 9 + 7 * p, 24 + 7 * p, 2.3f, heft * 1.3f, DamageType.SLASH);
            hal.twoHand = true;
            // ranged: a crossbow (bolts), and four thrown weapons that go from the stack in the hand
            ItemDef xb = def(k + "_crossbow", t.title + " crossbow", 40 * p * p, t.color, "Loads a bolt, aims, looses: slow to reload, hard-hitting.");
            xb.slot = Slot.MAIN; xb.family = Family.CROSSBOW; xb.tier = t; xb.reqSkill = Skill.ARCHERY; xb.reqLevel = t.requirement;
            xb.damage = (8 + 4 * p) * rpg.combat.CombatMath.HP_SCALE; xb.impact = 16 + 4 * p; xb.damageType = DamageType.PIERCE; xb.reach = 0.9f;
            TIER_GEAR.add(xb);
            String[][] thrown = {{"dart", "darts", "A stack of darts: quick little throws."}, {"knife", "throwing knives", "Balanced throwing knives."},
                    {"tomahawk", "tomahawks", "Throwing axes: they bite deep."}, {"javelin", "javelins", "Javelins: heavy, far-flying."}};
            float[][] tstats = {{1.5f, 0.6f, 4}, {2.4f, 0.8f, 6}, {3.6f, 1.15f, 12}, {4.6f, 1.35f, 16}};
            for (int i = 0; i < 4; i++) {
                ItemDef th = stack(k + "_" + thrown[i][0], t.title + " " + thrown[i][1], Math.max(1, 2 * p * p * (i + 1) / 2), t.color, thrown[i][2]);
                th.slot = Slot.MAIN; th.family = Family.THROWN; th.thrown = thrown[i][0]; th.tier = t; th.reqSkill = Skill.ARCHERY; th.reqLevel = t.requirement;
                th.damage = (tstats[i][0] + tstats[i][0] * 0.55f * p) * rpg.combat.CombatMath.HP_SCALE; th.speed = tstats[i][1]; th.impact = tstats[i][2] + 2 * p; th.damageType = i >= 2 ? DamageType.SLASH : DamageType.PIERCE;
                if (i == 3) th.damageType = DamageType.PIERCE;
                TIER_GEAR.add(th);
            }
            ItemDef bolts = stack(k + "_bolts", t.title + " bolts", Math.max(1, p), t.color, "Crossbow bolts.");
            bolts.slot = Slot.AMMO; bolts.family = Family.BOLT; bolts.tier = t; bolts.reqSkill = Skill.ARCHERY; bolts.reqLevel = t.requirement; bolts.damage = (3 + 2.5f * p) * rpg.combat.CombatMath.HP_SCALE; bolts.damageType = DamageType.PIERCE;
            TIER_GEAR.add(bolts);
            if (find(k + "_arrows") == null) {
                ItemDef ar = arrows(k + "_arrows", t.title + " arrows", t.requirement, 2 + 2.2f * p, Math.max(1, p), t.color);
                ar.tier = t;
            } else find(k + "_arrows").tier = t;
            if (t.ordinal() <= Tier.STEEL.ordinal()) {
                // brutal arrows: blunt-headed, heavy-hitting, Wooden to Steel only (GDD 2.4)
                ItemDef br = arrows(k + "_brutal_arrows", t.title + " brutal arrows", t.requirement, 3 + 2.6f * p, Math.max(1, p * 2), t.color);
                br.tier = t; br.damageType = DamageType.BLUNT; br.examine = "Heavy, blunt-headed arrows that knock the wind out of things.";
            }
            if (!t.shields()) continue;
            ItemDef sh = def(k + "_shield", t.title + " shield", 40 * p * p, t.color, t == Tier.WOODEN ? "A plank shield." : "Raise it to block.");
            sh.slot = Slot.OFF; sh.family = Family.SHIELD; sh.tier = t; sh.reqSkill = Skill.DEFENSE; sh.reqLevel = t.requirement;
            sh.armor = t == Tier.WOODEN ? 2 : 2f * p + 1; sh.guard = t == Tier.WOODEN ? 0.6f : 0.72f;
            TIER_GEAR.add(sh);
        }
        // the brutal and the plain arrows of every tier are made above; the bronze and iron ones are the originals
        // tools carry their power for gathering, and their tier gates it by the gathering skill
        for (ItemDef d : BY_ID.values()) {
            if (d.family == Family.AXE && d.tier != null && !d.twoHand) { d.toolPower = d.tier.power; d.toolSkill = Skill.WOODCUTTING; d.reqSkill = Skill.WOODCUTTING; }
            if (d.family == Family.PICKAXE && d.tier != null) { d.toolPower = d.tier.power; d.toolSkill = Skill.MINING; d.reqSkill = Skill.MINING; }
        }
        ItemDef boots = def("leather_boots", "Leather boots", 6, 0x6A4424, "Sturdy boots."); boots.slot = Slot.FEET; boots.family = Family.ARMOR; boots.armor = 1; boots.reqSkill = Skill.DEFENSE; boots.reqLevel = 1;
        ItemDef gloves = def("leather_gloves", "Leather gloves", 6, 0x7A5030, "Sturdy gloves."); gloves.slot = Slot.HANDS; gloves.family = Family.ARMOR; gloves.armor = 1; gloves.reqSkill = Skill.DEFENSE; gloves.reqLevel = 1;
        // worn containers: each a grid of its own (GDD 2.4 Backpack slot; gamefixes: equipped containers add separate grids)
        ItemDef pack = def("basic_backpack", "Basic backpack", 650, 0x7A5A34, "A leather backpack: a second grid on your back.");
        pack.slot = Slot.BACK; pack.family = Family.BAG; pack.bagW = 8; pack.bagH = 6;
        ItemDef pouch = def("leather_pouch", "Leather pouch", 60, 0x8A6A40, "A belt pouch: a small grid at your hip.");
        pouch.slot = Slot.BELT; pouch.family = Family.BAG; pouch.bagW = 4; pouch.bagH = 2;
        ItemDef sack = def("sack", "Sack", 25, 0xB8A070, "A rough sack: carried, it holds a grid of its own.");
        sack.family = Family.BAG; sack.bagW = 5; sack.bagH = 4;
        jewellery();
        shapes();
    }

    /**
     * Jewellery (GDD 2.4 Ring and Necklace slots, 2.7 references): gold worked in a mould at the crafting table, set
     * with a cut gem or plain. Worn, a ring or a necklace is worth carrying and worth stealing, and is what a high-Honor
     * corpse is likelier to hold (GDD 3.5); the one with a stated use is the dodgy necklace, a thief's charm.
     */
    private static void jewellery() {
        def("gold_bar", "Gold bar", 1800, 0xE8C048, "A bar of gold. Moulded at a crafting table, it becomes jewellery.");
        tool("ring_mould", "Ring mould", 75, 0x8A8680, "Gold poured into it makes a ring.", Skill.CRAFTING);
        tool("necklace_mould", "Necklace mould", 85, 0x8A8680, "Gold poured into it makes a necklace.", Skill.CRAFTING);
        tool("amulet_mould", "Amulet mould", 85, 0x8A8680, "Gold poured into it makes an amulet.", Skill.CRAFTING);
        tool("chisel", "Chisel", 12, 0x9A9AA0, "For cutting gems.", Skill.CRAFTING);
        // the gems (gamefixes): id, name, colour, uncut and cut base prices, and what a cut one looks like up close;
        // the first four are the ones set in jewellery
        Object[][] gems = {{"sapphire", "Sapphire", 0x2A55D8, 360, 346, "An oval sapphire, royal blue below and sky blue at the top."},
                {"emerald", "Emerald", 0x22A050, 624, 547, "A chunky green emerald with a shining table."},
                {"ruby", "Ruby", 0xC81830, 1111, 970, "A crimson teardrop with a pink star glowing inside it."},
                {"diamond", "Diamond", 0xE8F4FF, 3019, 6314, "A round white diamond with an icy blue heart."},
                {"onyx", "Onyx", 0x141216, 5300, 5350, "A polished jet-black sphere of onyx."}};
        for (Object[] g : gems) {
            String id = (String) g[0], nm = (String) g[1];
            int col = (int) g[2];
            def("uncut_" + id, "Uncut " + nm.toLowerCase(), (int) g[3], col, "A rough " + nm.toLowerCase() + ". A chisel would bring out its colour.");
            def(id, nm, (int) g[4], col, (String) g[5]);
        }
        // amethyst comes out of the rock as a cluster (1 x 2) and is chiselled down to the single crystal; both are priced alike
        def("amethyst_cluster", "Amethyst cluster", 7819, 0x7A3AB0, "A jagged cluster of purple crystal, dark veins running through it. A chisel would free a clean crystal.");
        def("amethyst", "Amethyst", 7819, 0x7A3AB0, "A jagged purple crystal with dark veins pulsing through it.");
        gems = java.util.Arrays.copyOf(gems, 4);
        jewel("gold_ring", "Gold ring", Slot.RING, 210, 0xE8C048, 0, "A plain gold band.");
        jewel("gold_necklace", "Gold necklace", Slot.NECK, 290, 0xE8C048, 0, "A fine gold chain.");
        jewel("gold_amulet", "Gold amulet", Slot.NECK, 320, 0xE8C048, 0, "A gold amulet on a chain.");
        for (Object[] g : gems) {
            String id = (String) g[0], nm = (String) g[1];
            int col = (int) g[2], val = (int) g[4];
            jewel(id + "_ring", nm + " ring", Slot.RING, 210 + val, 0xE8C048, col, "A gold ring set with a " + nm.toLowerCase() + ".");
            jewel(id + "_necklace", nm + " necklace", Slot.NECK, 290 + val, 0xE8C048, col, "A gold chain with a " + nm.toLowerCase() + " pendant.");
            jewel(id + "_amulet", nm + " amulet", Slot.NECK, 320 + val, 0xE8C048, col, "A gold amulet with a " + nm.toLowerCase() + " at its heart.");
        }
        ItemDef dodgy = jewel("dodgy_necklace", "Lucky chain", Slot.NECK, 1800, 0x7A5A34, 0xE8E0C8, "A cheap chain with a lucky charm on it. A pickpocket swears by it: a fumbled lift sometimes goes unnoticed.");
        dodgy.reqSkill = Skill.THIEVING; dodgy.reqLevel = 20;
    }

    private static ItemDef jewel(String id, String name, Slot slot, int value, int metal, int gem, String examine) {
        ItemDef d = def(id, name, value, metal, examine);
        d.slot = slot; d.family = Family.JEWEL; d.gemColor = gem;
        return d;
    }

    public static final ItemDef BACKPACK = get("basic_backpack"), POUCH = get("leather_pouch"), SACK = get("sack");

    /**
     * Every item's footprint in a grid (cells across x down, lying straight) and its weight in kg: an item's bulk and
     * its weight both matter (gamefixes). Long things are long (a sword is one cell by four, a fishing rod one by five),
     * broad things broad (body armor three by three), small things one cell.
     */
    private static void shapes() {
        Object[][] table = {
                {"coins", 1, 1, 0f}, {"logs", 3, 1, 2.5f}, {"oak_logs", 3, 1, 3f}, {"willow_logs", 3, 1, 2.8f},
                {"palm_logs", 3, 1, 2.6f}, {"acacia_logs", 3, 1, 3.2f}, {"deadwood_logs", 3, 1, 2.0f}, {"cypress_logs", 3, 1, 2.9f},                 {"copper_ore", 1, 1, 2f}, {"tin_ore", 1, 1, 2f}, {"iron_ore", 1, 1, 2.4f}, {"coal", 1, 1, 1.5f},
                {"bronze_bar", 2, 1, 1.5f}, {"iron_bar", 2, 1, 1.8f}, {"steel_bar", 2, 1, 1.8f},
                {"wrought_iron_ore", 1, 1, 2.2f}, {"granite_block", 2, 2, 6f},                                 {"wrought_iron_bar", 2, 1, 1.7f},                                 {"raw_shrimp", 1, 1, 0.1f}, {"shrimp", 1, 1, 0.1f}, {"raw_trout", 2, 1, 0.5f}, {"trout", 2, 1, 0.4f}, {"burnt_fish", 2, 1, 0.3f},
                {"bread", 2, 1, 0.4f}, {"berries", 1, 1, 0.1f}, {"guam", 1, 1, 0.05f}, {"flax", 1, 2, 0.1f}, {"bowstring", 1, 1, 0.02f},
                {"plank", 4, 1, 3f}, {"oak_plank", 4, 1, 4f}, {"bones", 2, 1, 0.5f}, {"big_bones", 3, 1, 1.5f}, {"arrow_shaft", 1, 2, 0.01f},
                {"tinderbox", 1, 1, 0.2f}, {"torch", 1, 2, 0.7f}, {"saddle", 3, 2, 6f}, {"hammer", 1, 2, 0.8f}, {"knife", 1, 2, 0.3f}, {"fishing_rod", 1, 5, 0.6f}, {"small_fishing_net", 2, 2, 0.5f}, {"crab_cage", 2, 2, 1.6f},
                {"raw_crab", 1, 1, 0.4f}, {"crab", 1, 1, 0.3f}, {"lockpick", 1, 1, 0.05f},
                {"sealed_letter", 1, 1, 0.02f}, {"xp_lamp", 2, 1, 0.8f}, {"shed_key", 1, 1, 0.1f},
                {"shortbow", 1, 4, 0.9f}, {"oak_shortbow", 1, 4, 1f}, {"willow_shortbow", 1, 4, 1f}, {"bronze_arrows", 1, 3, 0.03f}, {"iron_arrows", 1, 3, 0.03f},
                                {"leather_boots", 2, 2, 1.2f}, {"leather_gloves", 2, 1, 0.4f},
                {"basic_backpack", 3, 3, 1.4f}, {"leather_pouch", 2, 1, 0.3f}, {"sack", 2, 2, 0.4f},
                {"ale", 1, 2, 0.6f}, {"glass_bottle", 1, 2, 0.35f}, {"bottle_of_water", 1, 2, 0.8f}, {"barley", 1, 2, 0.2f}, {"hops", 1, 1, 0.1f},
                {"raw_venison", 2, 1, 0.7f}, {"venison", 2, 1, 0.6f}, {"raw_duck", 2, 1, 0.6f}, {"roast_duck", 2, 1, 0.5f}, {"antler", 2, 2, 0.8f},
                {"raw_meat", 2, 1, 0.5f}, {"cooked_meat", 2, 1, 0.4f}, {"burnt_meat", 2, 1, 0.3f}, {"rawhide", 2, 2, 2.5f}, {"wool", 1, 1, 0.3f},
                {"egg", 1, 1, 0.06f}, {"milk", 2, 2, 2f}, {"feather", 1, 1, 0.005f}, {"animal_feed", 2, 2, 5f},
                {"pot", 2, 2, 0.6f}, {"bucket", 2, 2, 0.9f}, {"bucket_of_water", 2, 2, 2.4f},
                {"rare_fossil", 2, 3, 7f},
                {"amethyst_cluster", 1, 2, 0.12f}, {"amethyst", 1, 1, 0.05f}};
        for (Object[] r : table) { ItemDef d = find((String) r[0]); if (d == null) continue; d.gw = (int) r[1]; d.gh = (int) r[2]; d.weight = (float) r[3]; }
        // (0.3.5) every catch by its size: a sardine one cell by two, a tuna four by two, a shark's side of meat four by three
        for (rpg.fishing.FishKind k : rpg.fishing.FishKind.values()) {
            if (k == rpg.fishing.FishKind.SHRIMP || k == rpg.fishing.FishKind.CRAB || k == rpg.fishing.FishKind.TROUT) continue;
            int[] c = k.cells();
            ItemDef raw = k.raw(), cooked = k.cooked();
            raw.gw = c[0]; raw.gh = c[1]; raw.weight = k.weight();
            if (cooked != null) { cooked.gw = c[0]; cooked.gh = c[1]; cooked.weight = k.weight() * 0.8f; }
        }
        for (Object[] r : new Object[][]{{"shears", 1, 2, 0.4f}, {"cotton", 1, 1, 0.1f}, {"cotton_seeds", 1, 1, 0.01f}, {"clean_wool", 1, 1, 0.25f}, {"clean_cotton", 1, 1, 0.08f},
                {"yarn", 1, 1, 0.1f}, {"cotton_thread", 1, 1, 0.05f}, {"linen_thread", 1, 1, 0.05f}, {"loom_cloth", 2, 2, 1.0f}, {"fulled_cloth", 2, 2, 0.9f}, {"dyed_cloth", 2, 2, 0.9f}, {"fine_cloth", 2, 2, 0.8f}})
            { ItemDef d = find((String) r[0]); d.gw = (int) r[1]; d.gh = (int) r[2]; d.weight = (float) r[3]; }
        for (Object[] r : new Object[][]{{"harpoon", 1, 6, 2.2f}, {"lobster_pot", 3, 3, 2.4f}, {"fishing_bait", 1, 1, 0.02f}}) { ItemDef d = find((String) r[0]); d.gw = (int) r[1]; d.gh = (int) r[2]; d.weight = (float) r[3]; }
        for (ItemDef d : BY_ID.values()) {
            d.conductive = d.tier != null && d.tier != Tier.WOODEN && d.tier != Tier.STONE || d.family == Family.JEWEL;
            if (d.tier == null) continue;
            float metal = d.tier != null && d.tier.metal() ? 1f + d.tier.power * 0.08f : 0.5f;
            switch (d.family) {
                case SWORD -> { d.gw = 1; d.gh = d.twoHand ? 5 : 4; d.weight = (d.twoHand ? 3.2f : 1.4f) * metal; }
                case LONGSWORD -> { d.gw = 1; d.gh = 5; d.weight = 1.8f * metal; }
                case SCIMITAR -> { d.gw = 1; d.gh = 4; d.weight = 1.3f * metal; }
                case WARHAMMER -> { d.gw = 2; d.gh = 3; d.weight = 2.8f * metal; }
                case SPEAR -> { d.gw = 1; d.gh = 6; d.weight = 2.2f * metal; }
                case CLAWS -> { d.gw = 2; d.gh = 2; d.weight = 0.9f * metal; }
                case HALBERD -> { d.gw = 1; d.gh = 6; d.weight = 3.8f * metal; }
                case CROSSBOW -> { d.gw = 3; d.gh = 3; d.weight = 3.2f; }
                case THROWN -> { d.gw = 1; d.gh = d.thrown.equals("javelin") ? 4 : 2; d.weight = d.thrown.equals("javelin") ? 0.8f : d.thrown.equals("tomahawk") ? 0.6f : 0.08f; }
                case BOLT, ARROW -> { d.gw = 1; d.gh = 3; d.weight = 0.03f; }
                case AXE -> { d.gw = 1; d.gh = d.twoHand ? 4 : 2; d.weight = (d.twoHand ? 3.4f : 1.3f) * metal; }
                case MACE -> { d.gw = 2; d.gh = 3; d.weight = 2.2f * metal; }
                case DAGGER -> { d.gw = 1; d.gh = 2; d.weight = 0.5f * metal; }
                case PICKAXE -> { d.gw = 3; d.gh = 2; d.weight = 2.4f * metal; }
                case SHIELD -> { d.gw = 2; d.gh = 2; d.weight = 5f * metal; }
                case ARMOR -> {
                    if (d.slot == null) break;
                    switch (d.slot) {
                        case HEAD -> { d.gw = 2; d.gh = 2; d.weight = d.tier != null && d.tier.metal() ? 2.5f * metal : 0.8f; }
                        case BODY -> { d.gw = 3; d.gh = 3; d.weight = d.tier == Tier.CHAINMAIL ? 9f : d.tier != null && d.tier.metal() ? 14f * metal : 4f; }
                        case LEGS -> { d.gw = 2; d.gh = 3; d.weight = d.tier != null && d.tier.metal() ? 8f * metal : 3f; }
                        case CAPE -> { d.gw = 2; d.gh = 3; d.weight = 1.5f; }
                        default -> { }
                    }
                }
                default -> { }
            }
        }
    }

    public static final ItemDef WOODEN_SWORD = get("wooden_sword");

    /** Retired gear names resolve only during save conversion; they are not active catalog entries. */
    public static String canonicalSavedId(String id) {
        return switch (id) {
            case "rusty_sword" -> "iron_sword";
            default -> id;
        };
    }
    public static ItemDef saved(String id) {
        id=canonicalSavedId(id);
        ItemDef d = find(id);
        if (d == null && id.startsWith("leather_")) d = find("stone_" + id.substring(8));
        return d;
    }

    private static String hex(int rgb) { return String.format("%06X", rgb & 0xFFFFFF); }

    public static ItemDef tierItem(Tier t, String kind) { return find(t.name().toLowerCase() + "_" + kind); }

    private static void weapon(ItemDef d, Family f, Tier t, int req, float dmg, float impact, float reach, float speed, DamageType type) {
        d.slot = Slot.MAIN; d.family = f; d.tier = t; d.damage = dmg * rpg.combat.CombatMath.HP_SCALE; d.impact = impact; d.reach = reach; d.speed = speed; d.damageType = type;
        d.reqSkill = f == Family.SWORD || f == Family.LONGSWORD ? Skill.STRENGTH : Skill.ATTACK;
        // the bonuses: a sword's Strength bonus is the tier's (GDD 2.4, locked); other families take a share of it by
        // their nature (open in the GDD); the Attack bonus favours the quick families
        if (t != null) {
            float fam = switch (f) { case SWORD -> 1f; case LONGSWORD -> 1.05f; case SCIMITAR -> 0.9f; case DAGGER -> 0.45f; case CLAWS -> 0.55f; case MACE -> 1.1f; case WARHAMMER -> 1.2f;
                case AXE -> 0.95f; case SPEAR -> 0.95f; case HALBERD -> 1.15f; case PICKAXE -> 0.55f; default -> 0.8f; };
            d.strengthBonus = t.swordStrength * fam;
            d.attackBonus = switch (f) { case DAGGER, CLAWS -> 12; case SCIMITAR -> 10; case SWORD -> 8; case LONGSWORD -> 6; case SPEAR -> 5; case AXE -> 3; case MACE -> 2; case WARHAMMER, HALBERD -> 1; default -> 4; } + t.power * 0.5f;
        }
        d.reqLevel = req;
        d.guard = f == Family.DAGGER || f == Family.CLAWS ? 0.3f : f == Family.SPEAR || f == Family.HALBERD || f == Family.LONGSWORD ? 0.55f : 0.45f;
        TIER_GEAR.add(d);
    }

    private static void armor(ItemDef d, Slot s, Tier t, float armor) {
        d.slot = s; d.family = Family.ARMOR; d.tier = t; d.reqSkill = Skill.DEFENSE; d.reqLevel = t.requirement; d.armor = armor;
        TIER_GEAR.add(d);
    }

    private static ItemDef bow(String id, String name, int req, float dmg, int value, int color) {
        ItemDef d = def(id, name, value, color, "Fires arrows.");
        d.slot = Slot.MAIN; d.family = Family.BOW; d.reqSkill = Skill.ARCHERY; d.reqLevel = req; d.damage = dmg * rpg.combat.CombatMath.HP_SCALE; d.impact = 8 + dmg / 2; d.damageType = DamageType.PIERCE;
        return d;
    }

    private static ItemDef arrows(String id, String name, int req, float dmg, int value, int color) {
        ItemDef d = stack(id, name, value, color, "Ammunition for bows.");
        d.slot = Slot.AMMO; d.family = Family.ARROW; d.reqSkill = Skill.ARCHERY; d.reqLevel = req; d.damage = dmg * rpg.combat.CombatMath.HP_SCALE; d.damageType = DamageType.PIERCE;
        return d;
    }



    // (0.4.5, gamefixes: the clothing update) the outfits' pieces, from data/apparel.json
    // (0.5.0) the creature skills' things (pelts, remains, binding tools), from their data (rpg.skill.Creatures)
    static { rpg.skill.Creatures.registerItems(d -> { if (BY_ID.put(d.id, d) != null) throw new IllegalStateException("duplicate item " + d.id); return d; }, BY_ID::get); }
}
