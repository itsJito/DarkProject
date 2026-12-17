package dark.item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.render.GunModels;

/**
 * The firearms: nine gun classes, three base models in each, every one a data record of how it fires -
 * fire mode, damage, range, rate, magazine, ammunition, pellets, spread, recoil and reload - and of how it looks. Each
 * class declares its carry family (sidearm or longarm), its reload behaviour (a magazine swapped, a revolver's cylinder,
 * shells loaded one at a time) and its attachment compatibility table.
 * <p>Each gun the resident owns is an individual instance (an ItemStack): its fitted optic, muzzle device and laser, its
 * upgrade level and its finish are kept on that instance ({@link ItemStack#mods}), saved with it and drawn on it, so
 * modifying one gun never changes another of the same model.
 */
public final class Guns {
    private Guns() {}

    public enum Mode { SEMI, AUTO, BURST, PUMP, BOLT }
    public enum Reload { MAGAZINE, CYLINDER, SHELLS }
    /** The nine classes: carry family, reload behaviour and what may be fitted. */
    public enum GunClass {
        PISTOL("Pistols", CityItems.Gun.HANDGUN, Reload.MAGAZINE, true, false, true, true),
        REVOLVER("Revolvers", CityItems.Gun.HANDGUN, Reload.CYLINDER, false, false, false, true),
        SMG("SMGs", CityItems.Gun.LONG_GUN, Reload.MAGAZINE, true, false, true, true),
        SHOTGUN("Shotguns", CityItems.Gun.LONG_GUN, Reload.SHELLS, true, false, false, true),
        ASSAULT_RIFLE("Assault Rifles", CityItems.Gun.LONG_GUN, Reload.MAGAZINE, true, true, true, true),
        SMALL_RIFLE("Small Rifles", CityItems.Gun.LONG_GUN, Reload.MAGAZINE, true, true, true, true),
        TACTICAL_RIFLE("Tactical Rifles", CityItems.Gun.LONG_GUN, Reload.MAGAZINE, true, true, true, true),
        SNIPER_RIFLE("Sniper Rifles", CityItems.Gun.LONG_GUN, Reload.MAGAZINE, false, false, true, false),
        MACHINE_GUN("Machine Guns", CityItems.Gun.LONG_GUN, Reload.MAGAZINE, true, false, false, false);
        public final String label; public final CityItems.Gun carry; public final Reload reload;
        public final boolean redDot, scope, suppressor, laser;
        GunClass(String label, CityItems.Gun carry, Reload reload, boolean redDot, boolean scope, boolean suppressor, boolean laser) {
            this.label = label; this.carry = carry; this.reload = reload; this.redDot = redDot; this.scope = scope; this.suppressor = suppressor; this.laser = laser;
        }
    }

    /** A model's record: how it fires (damage per round or pellet, metres, seconds between shots, rounds; spread and recoil in radians) and its look. */
    public record Model(String id, String name, GunClass cls, Mode mode, float damage, float range, float interval, int magazine,
                        ItemDef ammo, int pellets, float spread, float recoil, float reload, int price, String icon, String sound,
                        float zoom, String examine, GunModels.Spec look) {}

    public static final Map<String, Model> MODELS = new LinkedHashMap<>();

    // ------------------------------------------------------------------ attachments, the upgrade, finishes
    public record Part(String id, String slot, String name, int price, String effect) {}
    public static final Map<String, Part> PARTS = new LinkedHashMap<>();
    static {
        part("reddot", "optic", "Red-dot sight", 250, "Steadier aim (spread -20% aimed), slight magnification");
        part("scope", "optic", "Telescopic scope", 600, "Magnified aim (2.5x), spread -40% aimed");
        part("suppressor", "muzzle", "Suppressor", 900, "Quieter shots heard at less than half the distance; damage -5%");
        part("laser", "laser", "Laser sight", 300, "Hip-fire spread -25%; a visible dot where it points");
    }
    private static void part(String id, String slot, String name, int price, String effect) {
        PARTS.put(id, new Part(id, slot, name, price, effect));
        ItemDef d = new ItemDef("att_" + id, name);
        d.value = price; d.color = 0x2A2C30; d.examine = "A firearm attachment (" + slot + "). " + effect + ". Fitted at the Gunstore.";
        d.gw = 1; d.gh = 1; d.weight = 0.3f;
        Items.register(d);
    }
    public static ItemDef partItem(String id) { return Items.find("att_" + id); }
    /** The one paid statistical upgrade (match barrel and trigger work): levels 0 to 2. */
    public static final int UPGRADE_MAX = 2;
    public static final int[] UPGRADE_PRICE = {0, 400, 800};
    public static final String UPGRADE_NAME = "Match barrel and trigger";
    /** Finishes: the factory finish, two colours and one camouflage. */
    public record Finish(String id, String name, int color, boolean camo, int price) {}
    public static final List<Finish> FINISHES = List.of(
            new Finish("factory", "Factory finish", -1, false, 0),
            new Finish("silver", "Brushed silver", 0x9EA2AA, false, 150),
            new Finish("olive", "Olive drab", 0x4E5A34, false, 150),
            new Finish("woodland", "Woodland camo", -1, true, 250));
    public static Finish finish(String id) { for (Finish f : FINISHES) if (f.id().equals(id)) return f; return FINISHES.get(0); }

    // ------------------------------------------------------------------ the models
    private static final int BLACK = 0x26282C, PARK = 0x34383C, WOOD = 0x6A4628, POLY = 0x2A2C30, TAN = 0x8A7A5A;
    private static GunModels.Spec hand(int rec, int barrel, boolean cylinder, int metal, int grip) {
        return new GunModels.Spec(true, rec, barrel, 0, cylinder ? GunModels.FEED_CYLINDER : GunModels.FEED_BOX, 0, false, false, false, false, false, metal, grip, null, false, false, -1, false);
    }
    private static GunModels.Spec longGun(int rec, int barrel, int stock, int feed, int feedLen, boolean pump, boolean twin, boolean handle, boolean bipod, boolean scope, int metal, int furn) {
        return new GunModels.Spec(false, rec, barrel, stock, feed, feedLen, pump, twin, handle, bipod, scope, metal, furn, null, false, false, -1, false);
    }
    private static void model(String id, String name, GunClass cls, Mode mode, float damage, float range, float interval, int magazine, ItemDef ammo,
                              int pellets, float spreadDeg, float recoilDeg, float reload, int price, String icon, String sound, float zoom, String examine, GunModels.Spec look) {
        MODELS.put(id, new Model(id, name, cls, mode, damage, range, interval, magazine, ammo, pellets, (float) Math.toRadians(spreadDeg), (float) Math.toRadians(recoilDeg), reload, price, icon, sound, zoom, examine, look));
    }
    static void init(ItemDef pistolAmmo, ItemDef magnum, ItemDef shells, ItemDef rifle) {
        if (!MODELS.isEmpty()) return;
        // Pistols: magazine-fed handguns
        model("compact_pistol", "M19", GunClass.PISTOL, Mode.SEMI, 2.0f, 30, 0.28f, 12, pistolAmmo, 1, 2.6f, 2.0f, 1.3f, 550, "weapon_ceramicpistol", "gun.compact_pistol", 1.15f, "A small, light semi-automatic. Easy to conceal.", hand(14, 2, false, BLACK, POLY));
        model("pistol", "KX-17", GunClass.PISTOL, Mode.SEMI, 2.4f, 36, 0.26f, 17, pistolAmmo, 1, 2.0f, 1.8f, 1.2f, 1300, "weapon_combatpistol", "gun.pistol", 1.15f, "A full-size service semi-automatic. Concealable.", hand(17, 3, false, BLACK, POLY));
        model("heavy_pistol", "Ronin 45", GunClass.PISTOL, Mode.SEMI, 3.0f, 40, 0.3f, 10, pistolAmmo, 1, 1.6f, 2.6f, 1.3f, 3100, "weapon_pistol", "gun.heavy_pistol", 1.15f, "A large-calibre semi-automatic. Hits hard, kicks hard.", hand(19, 3, false, 0x8C9098, 0x4A3A2E));
        // Revolvers: cylinder-fed; the cylinder is emptied and refilled as a whole, slower than a magazine
        model("snub_revolver", "Model 36", GunClass.REVOLVER, Mode.SEMI, 2.8f, 24, 0.5f, 5, magnum, 1, 3.0f, 3.2f, 2.2f, 600, "weapon_pistol", "gun.snub_revolver", 1.1f, "A short-barrelled five-shot revolver.", hand(13, 1, true, PARK, WOOD));
        model("service_revolver", "Marshal .44", GunClass.REVOLVER, Mode.SEMI, 3.6f, 36, 0.5f, 6, magnum, 1, 2.0f, 3.6f, 2.3f, 1438, "weapon_pistol", "gun.service_revolver", 1.15f, "A six-shot double-action revolver.", hand(15, 5, true, BLACK, WOOD));
        model("magnum_revolver", "Regent .50", GunClass.REVOLVER, Mode.SEMI, 4.8f, 44, 0.6f, 6, magnum, 1, 1.6f, 5.0f, 2.3f, 3000, "weapon_pistol", "gun.magnum_revolver", 1.2f, "A long-barrelled magnum. Devastating and slow.", hand(17, 8, true, 0xA0A4AC, 0x2A2420));
        // SMGs: compact automatics (longarms: not an extra concealed pistol)
        model("micro_smg", "M11", GunClass.SMG, Mode.AUTO, 1.3f, 24, 0.07f, 30, pistolAmmo, 1, 4.2f, 1.4f, 1.6f, 825, "weapon_microsmg", "gun.micro_smg", 1.15f, "A machine pistol: very fast, hard to hold on target.", longGun(14, 4, GunModels.STOCK_NONE, GunModels.FEED_BOX, 7, false, false, false, false, false, BLACK, POLY));
        model("smg", "KP-9", GunClass.SMG, Mode.AUTO, 1.5f, 30, 0.075f, 30, pistolAmmo, 1, 3.2f, 1.2f, 1.7f, 1550, "weapon_smg", "gun.smg", 1.2f, "A submachine gun with a folding stock.", longGun(16, 8, GunModels.STOCK_FRAME, GunModels.FEED_CURVED, 8, false, false, false, false, false, BLACK, POLY));
        model("combat_pdw", "Viper 45", GunClass.SMG, Mode.AUTO, 1.8f, 34, 0.08f, 30, pistolAmmo, 1, 2.6f, 1.1f, 1.7f, 3350, "weapon_combatpdw", "gun.combat_pdw", 1.2f, "A personal defence weapon: compact, controllable.", longGun(17, 9, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 8, false, false, false, false, false, POLY, POLY));
        // Shotguns: pellets; shells loaded one at a time (the double-barrel breaks open and takes two)
        model("pump_shotgun", "Model 580", GunClass.SHOTGUN, Mode.PUMP, 0.8f, 22, 0.85f, 6, shells, 8, 6.5f, 6.0f, 0.55f, 700, "weapon_pumpshotgun", "gun.pump_shotgun", 1.1f, "A pump-action shotgun. Each shell a fistful of pellets.", longGun(14, 24, GunModels.STOCK_WOOD, GunModels.FEED_TUBE, 0, true, false, false, false, false, BLACK, WOOD));
        model("twin_tube_shotgun", "KSG-12", GunClass.SHOTGUN, Mode.PUMP, 0.85f, 24, 0.75f, 12, shells, 9, 6.0f, 5.6f, 0.5f, 1625, "weapon_combatshotgun", "gun.twin_tube_shotgun", 1.1f, "A bullpup pump-action shotgun fed from twin magazine tubes.", longGun(14, 20, GunModels.STOCK_SOLID, GunModels.FEED_TWIN_TUBE, 0, true, false, false, false, false, POLY, POLY));
        model("auto_shotgun", "Raijin 12", GunClass.SHOTGUN, Mode.SEMI, 0.9f, 26, 0.3f, 10, shells, 9, 5.6f, 5.0f, 0.5f, 3825, "weapon_autoshotgun", "gun.auto_shotgun", 1.1f, "A semi-automatic shotgun: a shell as fast as the trigger.", longGun(16, 20, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 6, false, false, false, false, false, POLY, POLY));
        // Assault rifles: general-purpose automatic rifles
        model("assault_rifle", "M14A", GunClass.ASSAULT_RIFLE, Mode.AUTO, 2.6f, 60, 0.11f, 30, rifle, 1, 2.0f, 1.6f, 2.2f, 1250, "weapon_assaultrifle", "gun.assault_rifle", 1.3f, "A select-fire rifle with a curved magazine.", longGun(18, 18, GunModels.STOCK_WOOD, GunModels.FEED_CURVED, 9, false, false, false, false, false, BLACK, WOOD));
        model("carbine_rifle", "KR-56", GunClass.ASSAULT_RIFLE, Mode.AUTO, 2.8f, 64, 0.1f, 30, rifle, 1, 1.7f, 1.4f, 2.0f, 2075, "weapon_assaultsmg", "gun.carbine_rifle", 1.3f, "A modern carbine with a railed handguard.", longGun(18, 16, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 9, false, false, false, false, false, POLY, POLY));
        model("battle_rifle", "Ronin 762", GunClass.ASSAULT_RIFLE, Mode.AUTO, 3.2f, 70, 0.11f, 30, rifle, 1, 1.5f, 1.8f, 2.0f, 3700, "weapon_assaultrifle", "gun.battle_rifle", 1.35f, "A heavier full-power rifle. Slower, harder hitting.", longGun(20, 20, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 8, false, false, true, false, false, PARK, TAN));
        // Small rifles: light carbines, quicker to handle
        model("light_carbine", "Tora 556", GunClass.SMALL_RIFLE, Mode.SEMI, 2.6f, 58, 0.12f, 30, rifle, 1, 1.5f, 1.0f, 1.5f, 2550, "weapon_assaultsmg", "gun.light_carbine", 1.3f, "A short, light semi-automatic carbine.", longGun(15, 14, GunModels.STOCK_FRAME, GunModels.FEED_BOX, 6, false, false, false, false, false, BLACK, POLY));
        model("lever_carbine", "C17", GunClass.SMALL_RIFLE, Mode.PUMP, 2.8f, 52, 0.55f, 8, rifle, 1, 1.6f, 2.4f, 2.6f, 900, "weapon_sniperrifle", "gun.lever_carbine", 1.3f, "A lever-action carbine loaded through the side gate, round by round.", longGun(14, 18, GunModels.STOCK_WOOD, GunModels.FEED_TUBE, 0, false, false, false, false, false, PARK, WOOD));
        model("survival_carbine", "KC-36", GunClass.SMALL_RIFLE, Mode.SEMI, 2.4f, 54, 0.14f, 30, rifle, 1, 1.8f, 1.1f, 1.6f, 1888, "weapon_assaultsmg", "gun.survival_carbine", 1.25f, "A takedown carbine with a skeleton stock.", longGun(13, 14, GunModels.STOCK_FRAME, GunModels.FEED_BOX, 5, false, false, false, false, false, 0x4A4E44, POLY));
        // Tactical rifles: precision semi-automatics and burst rifles
        model("marksman_rifle", "MR-21", GunClass.TACTICAL_RIFLE, Mode.SEMI, 3.6f, 80, 0.38f, 10, rifle, 1, 1.0f, 2.6f, 2.3f, 900, "weapon_sniperrifle", "gun.marksman_rifle", 1.6f, "A precise semi-automatic rifle.", longGun(18, 24, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 6, false, false, false, false, false, TAN, TAN));
        model("burst_rifle", "Adler 762", GunClass.TACTICAL_RIFLE, Mode.BURST, 3.2f, 72, 0.08f, 20, rifle, 1, 1.1f, 1.3f, 2.1f, 1888, "weapon_assaultrifle", "gun.burst_rifle", 1.4f, "Three rounds per trigger pull, then a pause.", longGun(18, 18, GunModels.STOCK_SOLID, GunModels.FEED_CURVED, 8, false, false, false, false, false, POLY, POLY));
        model("dmr", "TRX-308", GunClass.TACTICAL_RIFLE, Mode.SEMI, 4.2f, 92, 0.32f, 20, rifle, 1, 0.7f, 2.4f, 2.2f, 2550, "weapon_sniperrifle", "gun.dmr", 1.6f, "A long semi-automatic for precise shots at range.", longGun(20, 28, GunModels.STOCK_WOOD, GunModels.FEED_BOX, 6, false, false, false, true, false, BLACK, WOOD));
        // Sniper rifles: built-in optics, long range
        model("rifle", "Model 710", GunClass.SNIPER_RIFLE, Mode.BOLT, 4.6f, 110, 1.1f, 5, rifle, 1, 0.5f, 4.0f, 2.6f, 950, "weapon_sniperrifle", "gun.rifle", 2.5f, "A bolt-action long gun with a fixed scope. Carried slung on the back, where everyone can see it.", longGun(16, 30, GunModels.STOCK_WOOD, GunModels.FEED_NONE, 0, false, false, false, false, true, BLACK, WOOD));
        model("semi_sniper", "Falken 338", GunClass.SNIPER_RIFLE, Mode.SEMI, 5.2f, 120, 0.6f, 8, rifle, 1, 0.5f, 3.8f, 2.6f, 2150, "weapon_sniperrifle", "gun.semi_sniper", 2.8f, "A self-loading sniper rifle with a fixed scope.", longGun(20, 30, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 6, false, false, false, true, true, POLY, POLY));
        model("heavy_sniper", "SRX-50", GunClass.SNIPER_RIFLE, Mode.BOLT, 7.5f, 140, 1.2f, 5, rifle, 1, 0.4f, 6.5f, 3.0f, 3975, "weapon_heavysniper", "gun.heavy_sniper", 3.2f, "An anti-materiel rifle. Each shot shakes the ground.", longGun(22, 34, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 6, false, false, false, true, true, PARK, POLY));
        // Machine guns: sustained fire, heavy recoil, slow handling
        model("light_mg", "KM-46", GunClass.MACHINE_GUN, Mode.AUTO, 2.5f, 60, 0.085f, 100, rifle, 1, 3.4f, 2.0f, 4.0f, 12625, "weapon_assaultsmg", "gun.light_mg", 1.2f, "A belt-fed light machine gun with a box magazine.", longGun(20, 20, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 7, false, false, true, true, false, BLACK, POLY));
        model("combat_mg", "Raijin MG", GunClass.MACHINE_GUN, Mode.AUTO, 2.9f, 66, 0.09f, 150, rifle, 1, 3.2f, 2.2f, 4.4f, 15250, "weapon_assaultrifle", "gun.combat_mg", 1.2f, "A general-purpose machine gun: a hundred and fifty rounds before a long reload.", longGun(22, 22, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 9, false, false, true, true, false, PARK, TAN));
        model("drum_mg", "M82", GunClass.MACHINE_GUN, Mode.AUTO, 2.2f, 52, 0.08f, 50, rifle, 1, 4.4f, 2.2f, 4.2f, 10000, "weapon_tommygun", "gun.drum_mg", 1.15f, "A drum-fed automatic with a wooden stock.", longGun(18, 16, GunModels.STOCK_WOOD, GunModels.FEED_DRUM, 0, false, false, false, false, false, BLACK, WOOD));
        MAKER.put("compact_pistol", "Hawthorne Arms"); TIER.put("compact_pistol", 1);
        MAKER.put("pistol", "Kessler Defense"); TIER.put("pistol", 2);
        MAKER.put("heavy_pistol", "Shinrai Industries"); TIER.put("heavy_pistol", 3);
        MAKER.put("snub_revolver", "Hawthorne Arms"); TIER.put("snub_revolver", 1);
        MAKER.put("service_revolver", "Hawthorne Arms"); TIER.put("service_revolver", 2);
        MAKER.put("magnum_revolver", "Kessler Defense"); TIER.put("magnum_revolver", 3);
        MAKER.put("micro_smg", "Hawthorne Arms"); TIER.put("micro_smg", 1);
        MAKER.put("smg", "Kessler Defense"); TIER.put("smg", 2);
        MAKER.put("combat_pdw", "Shinrai Industries"); TIER.put("combat_pdw", 3);
        MAKER.put("pump_shotgun", "Hawthorne Arms"); TIER.put("pump_shotgun", 1);
        MAKER.put("twin_tube_shotgun", "Kessler Defense"); TIER.put("twin_tube_shotgun", 2);
        MAKER.put("auto_shotgun", "Shinrai Industries"); TIER.put("auto_shotgun", 3);
        MAKER.put("assault_rifle", "Hawthorne Arms"); TIER.put("assault_rifle", 1);
        MAKER.put("carbine_rifle", "Kessler Defense"); TIER.put("carbine_rifle", 2);
        MAKER.put("battle_rifle", "Shinrai Industries"); TIER.put("battle_rifle", 3);
        MAKER.put("light_carbine", "Shinrai Industries"); TIER.put("light_carbine", 3);
        MAKER.put("lever_carbine", "Hawthorne Arms"); TIER.put("lever_carbine", 1);
        MAKER.put("survival_carbine", "Kessler Defense"); TIER.put("survival_carbine", 2);
        MAKER.put("marksman_rifle", "Hawthorne Arms"); TIER.put("marksman_rifle", 1);
        MAKER.put("burst_rifle", "Kessler Defense"); TIER.put("burst_rifle", 2);
        MAKER.put("dmr", "Shinrai Industries"); TIER.put("dmr", 3);
        MAKER.put("rifle", "Hawthorne Arms"); TIER.put("rifle", 1);
        MAKER.put("semi_sniper", "Kessler Defense"); TIER.put("semi_sniper", 2);
        MAKER.put("heavy_sniper", "Shinrai Industries"); TIER.put("heavy_sniper", 3);
        MAKER.put("light_mg", "Kessler Defense"); TIER.put("light_mg", 2);
        MAKER.put("combat_mg", "Shinrai Industries"); TIER.put("combat_mg", 3);
        MAKER.put("drum_mg", "Hawthorne Arms"); TIER.put("drum_mg", 1);
        rpg.render.ItemModels.gunSpec = Guns::spec;
    }

    /** Each model's manufacturer and internal progression tier (shown in the Gunstore, never as a rarity). */
    public static final Map<String, String> MAKER = new java.util.HashMap<>();
    public static final Map<String, Integer> TIER = new java.util.HashMap<>();
    public static String maker(Model m) { return MAKER.getOrDefault(m.id(), ""); }
    public static int tier(Model m) { return TIER.getOrDefault(m.id(), 1); }
    public static Model model(ItemDef d) { return d == null ? null : MODELS.get(base(d.id)); }
    public static Model model(String id) { return MODELS.get(id); }
    static String base(String id) { int at = id.indexOf('@'); return at < 0 ? id : id.substring(0, at); }

    // ------------------------------------------------------------------ an instance's state
    public static String mod(ItemStack s, String key) { return s == null || s.mods == null ? null : s.mods.get(key); }
    public static int upgrade(ItemStack s) { String u = mod(s, "upgrade"); return u == null ? 0 : Integer.parseInt(u); }
    public static void setMod(ItemStack s, String key, String value) {
        if (value == null) { if (s.mods != null) { s.mods.remove(key); if (s.mods.isEmpty()) s.mods = null; } return; }
        if (s.mods == null) s.mods = new java.util.TreeMap<>();
        s.mods.put(key, value);
    }
    /** Whether a part may be fitted to a model (the class's compatibility table; a built-in scope takes no other optic). */
    public static boolean compatible(Model m, Part p) {
        return switch (p.id()) {
            case "reddot" -> m.cls().redDot && !m.look().builtInScope();
            case "scope" -> m.cls().scope && !m.look().builtInScope();
            case "suppressor" -> m.cls().suppressor;
            case "laser" -> m.cls().laser;
            default -> false;
        };
    }
    /** The class's whole compatibility table, in words (every class declares it, supported or not). */
    public static String compatibility(GunClass c) {
        List<String> l = new ArrayList<>();
        l.add("Red-dot " + (c.redDot ? "yes" : "no")); l.add("Scope " + (c.scope ? "yes" : c == GunClass.SNIPER_RIFLE ? "built in" : "no"));
        l.add("Suppressor " + (c.suppressor ? "yes" : "no")); l.add("Laser " + (c.laser ? "yes" : "no"));
        return String.join(", ", l);
    }

    // ------------------------------------------------------------------ effective statistics
    public static float damage(ItemStack s) { Model m = model(s.def); return m.damage() * (1 + 0.08f * upgrade(s)) * ("suppressor".equals(mod(s, "muzzle")) ? 0.95f : 1); }
    public static float range(ItemStack s) { Model m = model(s.def); return m.range() * (1 + 0.1f * upgrade(s)); }
    /** The spread of a shot (radians): hip or aimed; a laser tightens the hip, an optic the aim; blind fire from cover is worse still. */
    public static float spread(ItemStack s, boolean aimed) { return spreadOf(model(s.def), s.mods == null ? Map.of() : s.mods, aimed); }
    public static float spreadOf(Model m, Map<String, String> mods, boolean aimed) {
        String up = mods.get("upgrade");
        float k = 1 - 0.12f * (up == null ? 0 : Integer.parseInt(up));
        String optic = m.look().builtInScope() ? "scope" : mods.get("optic");
        if (aimed) { k *= 0.55f; if ("reddot".equals(optic)) k *= 0.8f; if ("scope".equals(optic)) k *= 0.6f; }
        else { k *= 1.4f; if ("laser".equals(mods.get("laser"))) k *= 0.75f; }
        return m.spread() * k;
    }
    /** How loud a shot is (the radius it is heard at). */
    public static float noise(ItemStack s) {
        Model m = model(s.def);
        float base = switch (m.cls()) { case PISTOL, SMG -> 40; case REVOLVER -> 48; case SHOTGUN -> 55; case SNIPER_RIFLE, MACHINE_GUN -> 75; default -> 60; };
        return "suppressor".equals(mod(s, "muzzle")) ? base * 0.45f : base;
    }
    /** The aiming magnification (camera zoom): the optic's, or the gun's own sights. */
    public static float zoom(ItemStack s) {
        Model m = model(s.def);
        String optic = mod(s, "optic");
        if (m.look().builtInScope()) return m.zoom();
        if ("scope".equals(optic)) return 2.5f;
        if ("reddot".equals(optic)) return Math.max(m.zoom(), 1.35f);
        return m.zoom();
    }
    public static String sound(ItemStack s) { return model(s.def).sound() + ("suppressor".equals(mod(s, "muzzle")) ? ".suppressed" : ""); }

    // ------------------------------------------------------------------ the look of an instance
    private static final Map<String, ItemDef> VARIANTS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Map<String, String>> VARIANT_MODS = new java.util.concurrent.ConcurrentHashMap<>();
    /** The definition to draw for this instance: the model's own, or a look variant with its attachments and finish. */
    public static ItemDef visual(ItemStack s) {
        if (s == null) return null;
        if (s.mods == null || model(s.def) == null) return s.def;
        StringBuilder k = new StringBuilder(s.def.id).append('@');
        for (var e : s.mods.entrySet()) if (!e.getKey().equals("upgrade")) k.append(e.getKey()).append('=').append(e.getValue()).append(';');
        String key = k.toString();
        if (key.endsWith("@")) return s.def;
        return VARIANTS.computeIfAbsent(key, kk -> {
            VARIANT_MODS.put(kk, new java.util.TreeMap<>(s.mods));
            ItemDef v = new ItemDef(kk, s.def.name);
            v.family = s.def.family; v.slot = s.def.slot; v.gw = s.def.gw; v.gh = s.def.gh; v.color = s.def.color; v.value = s.def.value;
            return v;
        });
    }
    /** The model description for a definition (a base model or a look variant). */
    static GunModels.Spec spec(ItemDef d) {
        Model m = MODELS.get(base(d.id));
        if (m == null) return null;
        return spec(m, VARIANT_MODS.getOrDefault(d.id, Map.of()));
    }
    public static GunModels.Spec spec(Model m, Map<String, String> mods) {
        GunModels.Spec b = m.look();
        Finish f = finish(mods.getOrDefault("finish", "factory"));
        return new GunModels.Spec(b.handgun(), b.receiver(), b.barrel(), b.stock(), b.feed(), b.feedLen(), b.pump(), b.twin(), b.handle(), b.bipod(), b.builtInScope(),
                b.metal(), b.furniture(), mods.get("optic"), "suppressor".equals(mods.get("muzzle")), "laser".equals(mods.get("laser")), f.color(), f.camo());
    }
}
