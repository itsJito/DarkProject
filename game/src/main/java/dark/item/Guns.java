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
 * shells loaded one at a time). Each class takes its own set of part slots - a pistol gets slides and a magwell, a
 * shotgun a tube and a saddle, a sniper almost nothing - and each part says what it does to the gun.
 * <p>Each gun is an individual instance (an ItemStack): its fitted parts, slot by slot, and its finish live on that
 * instance ({@link ItemStack#mods}), saved with it and drawn on it, so modifying one gun never touches another.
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

    /** What a weapon light needs on each class that has a rail to earn first. */
    private static final Map<GunClass, String> lightNeeds = new java.util.EnumMap<>(GunClass.class);
    // ------------------------------------------------------------------ attachments
    /**
     * A part: which slot it takes, what it costs, which classes it fits (and anything else it needs fitted first), and
     * what it does to the gun. Multipliers sit at 1 when the part leaves a stat alone; spread under 1 is tighter, handling
     * under 1 is quicker (reloads, recovery), rate under 1 fires faster. Game balance, not a claim about real guns.
     */
    public record Part(String id, String slot, String name, int price, String effect, java.util.Set<GunClass> classes, List<String> requires,
                       float damage, float range, float spread, float aimSpread, float hipSpread, float recoil, float handling, float rate,
                       float magazine, int magAdd, float noise, float zoom) {
    }
    public static final Map<String, Part> PARTS = new LinkedHashMap<>();
    /** The slots in the order the Modify screen lists them. */
    public static final List<String> SLOTS = List.of("barrel", "frame", "slide", "handguard", "grip", "foregrip", "stock", "irons", "optic",
            "light", "laser", "magazine", "magwell", "muzzle", "trigger", "bolt", "saddle", "tube");
    public static String slotName(String slot) {
        return switch (slot) {
            case "irons" -> "Iron sights"; case "tube" -> "Magazine tube";
            default -> Character.toUpperCase(slot.charAt(0)) + slot.substring(1);
        };
    }
    private static final class P {
        final String id, slot, name; final int price; String effect = ""; final java.util.Set<GunClass> cls = java.util.EnumSet.noneOf(GunClass.class);
        List<String> req = List.of();
        float dmg = 1, range = 1, spread = 1, aim = 1, hip = 1, recoil = 1, hand = 1, rate = 1, mag = 1, noise = 1, zoom = 0; int magAdd = 0;
        P(String id, String slot, String name, int price) { this.id = id; this.slot = slot; this.name = name; this.price = price; }
        P on(GunClass... c) { cls.addAll(List.of(c)); return this; }
        P says(String e) { effect = e; return this; }
        void done() {
            PARTS.put(id, new Part(id, slot, name, price, effect, java.util.Collections.unmodifiableSet(cls), req, dmg, range, spread, aim, hip, recoil, hand, rate, mag, magAdd, noise, zoom));
            ItemDef d = new ItemDef("att_" + id, name);
            d.value = price; d.color = 0x2A2C30; d.examine = "A firearm part (" + slotName(slot).toLowerCase() + "). " + effect + ". Fitted at the Gunstore counter.";
            d.gw = 1; d.gh = 1; d.weight = 0.3f;
            Items.register(d);
        }
    }
    static {
        // what each class takes. Handguns get slides, never stocks, foregrips or bolts; SMGs and assault rifles never get
        // slides, pistol frames, flared magwells or competition triggers; snipers skip foregrips, lights, frames, slides,
        // magwells and triggers; shotguns skip optics, foregrips, bolts, slides and triggers (tube, light, stock, the odd
        // choke); machine guns get no light pistol bits, slides, magwells or stealth kit
        GunClass PI = GunClass.PISTOL, RE = GunClass.REVOLVER, SM = GunClass.SMG, SG = GunClass.SHOTGUN, AR = GunClass.ASSAULT_RIFLE,
                SR = GunClass.SMALL_RIFLE, TR = GunClass.TACTICAL_RIFLE, SN = GunClass.SNIPER_RIFLE, MG = GunClass.MACHINE_GUN;
        // barrels: reach against handling
        { var p = new P("long_barrel", "barrel", "Long barrel", 350).on(PI, RE, SM, SG, AR, SR, TR, SN, MG).says("Range +15%, slower handling"); p.range = 1.15f; p.hand = 1.12f; p.done(); }
        { var p = new P("short_barrel", "barrel", "Short barrel", 300).on(PI, RE, SM, SG, AR, SR, TR).says("Quicker handling, range -15%"); p.range = 0.85f; p.hand = 0.88f; p.done(); }
        // the pistol's own: frame, slides, magwell
        { var p = new P("tac_frame", "frame", "Tactical frame", 280).on(PI).says("A railed frame that takes a weapon light. A touch quicker to handle"); p.hand = 0.97f; p.done(); }
        { var p = new P("ported_slide", "slide", "Ported slide", 320).on(PI).says("Less muzzle flip, better accuracy"); p.spread = 0.92f; p.recoil = 0.85f; p.done(); }
        { var p = new P("light_slide", "slide", "Lightened slide", 260).on(PI).says("Quicker handling and follow-up shots, a little less steady"); p.hand = 0.9f; p.rate = 0.92f; p.spread = 1.04f; p.done(); }
        { var p = new P("flared_magwell", "magwell", "Flared magwell", 180).on(PI).says("Faster magazine changes"); p.hand = 0.88f; p.done(); }
        // the rifle handguard: what foregrips and lights bolt to
        { var p = new P("tac_handguard", "handguard", "Tactical handguard", 300).on(AR, SR, TR).says("A railed handguard that takes a foregrip and a light"); p.hand = 0.98f; p.done(); }
        // grips, foregrips, stocks
        { var p = new P("rubber_grip", "grip", "Rubber grip", 120).on(PI, RE).says("A surer hold: better accuracy"); p.spread = 0.95f; p.recoil = 0.92f; p.done(); }
        { var p = new P("ergo_grip", "grip", "Ergonomic grip", 160).on(SM, AR, SR, TR, SN, MG).says("Quicker handling"); p.hand = 0.95f; p.done(); }
        { var p = new P("vertical_grip", "foregrip", "Vertical foregrip", 220).on(SM, AR, SR, TR, MG).says("Less recoil, slightly slower handling"); p.recoil = 0.82f; p.spread = 0.94f; p.hand = 1.04f; p.done(); }
        { var p = new P("angled_grip", "foregrip", "Angled foregrip", 220).on(SM, AR, SR, TR, MG).says("Quicker handling"); p.hand = 0.92f; p.recoil = 0.94f; p.done(); }
        { var p = new P("padded_stock", "stock", "Padded stock", 240).on(SM, SG, AR, SR, TR, SN, MG).says("Steadier: less recoil and spread, slower to bring round"); p.recoil = 0.85f; p.spread = 0.94f; p.hand = 1.05f; p.done(); }
        { var p = new P("folding_stock", "stock", "Folding stock", 260).on(SM, SG, AR, SR).says("Quick to handle, less steady"); p.hand = 0.86f; p.spread = 1.08f; p.recoil = 1.1f; p.done(); }
        // sights
        { var p = new P("match_irons", "irons", "Match iron sights", 150).on(PI, RE, SM, SG, AR, SR, TR, MG).says("Better aimed accuracy, a slight zoom"); p.aim = 0.9f; p.zoom = 1.1f; p.done(); }
        { var p = new P("reddot", "optic", "Red-dot sight", 250).on(PI, RE, SM, AR, SR, TR, MG).says("Aimed spread -20%, slight magnification, sight view"); p.aim = 0.8f; p.zoom = 1.35f; p.done(); }
        { var p = new P("holo", "optic", "Holographic sight", 400).on(SM, AR, SR, TR, MG).says("Aimed spread -25%, quick to pick up, sight view"); p.aim = 0.75f; p.zoom = 1.4f; p.hand = 0.98f; p.done(); }
        { var p = new P("prism", "optic", "4x prism scope", 520).on(AR, SR, TR).says("Aimed spread -35%, 2x magnification, sight view"); p.aim = 0.65f; p.zoom = 2.0f; p.hand = 1.04f; p.done(); }
        { var p = new P("scope", "optic", "Telescopic scope", 600).on(SR, TR).says("Aimed spread -40%, 2.5x magnification, sight view"); p.aim = 0.6f; p.zoom = 2.5f; p.hand = 1.06f; p.done(); }
        { var p = new P("hp_scope", "optic", "High-power scope", 900).on(SN).says("Replaces the fixed scope: more magnification, tighter aim"); p.aim = 0.85f; p.zoom = -1.35f; p.hand = 1.05f; p.done(); }
        // the underbarrel: the light and the laser each have their own mount
        { var p = new P("flashlight", "light", "Weapon light", 300).on(PI, SM, SG, AR, SR, TR, MG).says("Lights up what it points at. Toggle while aiming"); p.hand = 1.03f; p.done(); }
        { var p = new P("laser", "laser", "Laser sight", 300).on(PI, RE, SM, AR, SR, TR).says("Hip-fire spread -25%; a visible dot where it points"); p.hip = 0.75f; p.done(); }
        // magazines: capacity, nothing else
        { var p = new P("ext_mag", "magazine", "Extended magazine", 300).on(PI, SM, AR, SR, TR, SN).says("Capacity +50%"); p.mag = 1.5f; p.done(); }
        { var p = new P("drum_mag", "magazine", "Drum magazine", 650).on(SM, AR).says("Capacity doubled"); p.mag = 2f; p.done(); }
        { var p = new P("tube_ext", "tube", "Tube extension", 260).on(SG).says("Two more shells in the tube"); p.magAdd = 2; p.done(); }
        { var p = new P("shell_saddle", "saddle", "Shell saddle", 140).on(SG).says("Spare shells on the receiver: quicker reloads"); p.hand = 0.85f; p.done(); }
        // muzzles
        { var p = new P("suppressor", "muzzle", "Suppressor", 900).on(PI, SM, AR, SR, TR, SN).says("Heard at under half the distance, less recoil, range -10%"); p.noise = 0.45f; p.recoil = 0.9f; p.spread = 0.96f; p.hand = 1.06f; p.range = 0.9f; p.done(); }
        { var p = new P("compensator", "muzzle", "Compensator", 350).on(PI, SM, AR, TR, MG).says("Less recoil, louder"); p.recoil = 0.8f; p.noise = 1.1f; p.done(); }
        { var p = new P("choke", "muzzle", "Full choke", 450).on(SG).says("A tighter pattern that carries further"); p.spread = 0.7f; p.range = 1.12f; p.done(); }
        // triggers and bolts
        { var p = new P("comp_trigger", "trigger", "Competition trigger", 300).on(PI, RE, SR, TR).says("Quicker follow-up shots, slightly better accuracy"); p.rate = 0.88f; p.spread = 0.97f; p.done(); }
        { var p = new P("match_bolt", "bolt", "Match bolt", 380).on(SN, SR, TR).says("Better accuracy, cycles a touch slower"); p.spread = 0.88f; p.rate = 1.05f; p.done(); }
        { var p = new P("heavy_bolt", "bolt", "Heavy bolt", 420).on(AR, MG).says("Slower rate of fire, steadier on target"); p.rate = 1.12f; p.recoil = 0.82f; p.done(); }
        // a pistol's light rides the tactical frame's rail; a rifle's the tactical handguard's
        lightNeeds.put(PI, "tac_frame"); lightNeeds.put(AR, "tac_handguard"); lightNeeds.put(SR, "tac_handguard"); lightNeeds.put(TR, "tac_handguard");
    }
    public static ItemDef partItem(String id) { return Items.find("att_" + id); }
    /** What a part needs fitted first on this class (the light's rail depends on the gun). */
    public static List<String> requires(Model m, Part p) {
        if (p.slot().equals("light") && lightNeeds.containsKey(m.cls())) return List.of(lightNeeds.get(m.cls()));
        if (p.slot().equals("foregrip") && lightNeeds.get(m.cls()) != null && lightNeeds.get(m.cls()).equals("tac_handguard")) return List.of("tac_handguard");
        return p.requires();
    }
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
        return new GunModels.Spec(true, rec, barrel, 0, cylinder ? GunModels.FEED_CYLINDER : GunModels.FEED_BOX, 0, false, false, false, false, false, metal, grip, null, false, false, false, -1, false, null, Map.of());
    }
    private static GunModels.Spec longGun(int rec, int barrel, int stock, int feed, int feedLen, boolean pump, boolean twin, boolean handle, boolean bipod, boolean scope, int metal, int furn) {
        return new GunModels.Spec(false, rec, barrel, stock, feed, feedLen, pump, twin, handle, bipod, scope, metal, furn, null, false, false, false, -1, false, null, Map.of());
    }
    /** Every class eats its own. A pistol round in a rifle is a paperweight. */
    public static ItemDef rounds(GunClass c) {
        return switch (c) {
            case PISTOL -> CityItems.PISTOL_AMMO; case REVOLVER -> CityItems.MAGNUM_AMMO; case SMG -> CityItems.SMG_AMMO;
            case SHOTGUN -> CityItems.SHOTGUN_SHELLS; case ASSAULT_RIFLE -> CityItems.RIFLE_AMMO; case SMALL_RIFLE -> CityItems.SMALL_RIFLE_AMMO;
            case TACTICAL_RIFLE -> CityItems.TACTICAL_RIFLE_AMMO; case SNIPER_RIFLE -> CityItems.SNIPER_RIFLE_AMMO; case MACHINE_GUN -> CityItems.MACHINE_GUN_AMMO;
        };
    }
    private static void model(String id, String name, GunClass cls, Mode mode, float damage, float range, float interval, int magazine,
                              int pellets, float spreadDeg, float recoilDeg, float reload, int price, String icon, String sound, float zoom, String examine, GunModels.Spec look) {
        MODELS.put(id, new Model(id, name, cls, mode, damage, range, interval, magazine, rounds(cls), pellets, (float) Math.toRadians(spreadDeg), (float) Math.toRadians(recoilDeg), reload, price, icon, sound, zoom, examine, look));
    }
    static void init() {
        if (!MODELS.isEmpty()) return;
        // Pistols: magazine-fed handguns
        model("compact_pistol", "M19", GunClass.PISTOL, Mode.SEMI, 2.0f, 30, 0.28f, 12, 1, 2.6f, 2.0f, 1.3f, 550, "weapon_ceramicpistol", "gun.compact_pistol", 1.15f, "A small, light semi-automatic. Easy to conceal.", hand(14, 2, false, BLACK, POLY));
        model("pistol", "KX-17", GunClass.PISTOL, Mode.SEMI, 2.4f, 36, 0.26f, 17, 1, 2.0f, 1.8f, 1.2f, 1300, "weapon_combatpistol", "gun.pistol", 1.15f, "A full-size service semi-automatic. Concealable.", hand(17, 3, false, BLACK, POLY));
        model("heavy_pistol", "Ronin 45", GunClass.PISTOL, Mode.SEMI, 3.0f, 40, 0.3f, 10, 1, 1.6f, 2.6f, 1.3f, 3100, "weapon_pistol", "gun.heavy_pistol", 1.15f, "A large-calibre semi-automatic. Hits hard, kicks hard.", hand(19, 3, false, 0x8C9098, 0x4A3A2E));
        // Revolvers: cylinder-fed; the cylinder is emptied and refilled as a whole, slower than a magazine
        model("snub_revolver", "Model 36", GunClass.REVOLVER, Mode.SEMI, 2.8f, 24, 0.5f, 5, 1, 3.0f, 3.2f, 2.2f, 600, "weapon_pistol", "gun.snub_revolver", 1.1f, "A short-barrelled five-shot revolver.", hand(13, 1, true, PARK, WOOD));
        model("service_revolver", "Marshal .44", GunClass.REVOLVER, Mode.SEMI, 3.6f, 36, 0.5f, 6, 1, 2.0f, 3.6f, 2.3f, 1438, "weapon_pistol", "gun.service_revolver", 1.15f, "A six-shot double-action revolver.", hand(15, 5, true, BLACK, WOOD));
        model("magnum_revolver", "Regent .50", GunClass.REVOLVER, Mode.SEMI, 4.8f, 44, 0.6f, 6, 1, 1.6f, 5.0f, 2.3f, 3000, "weapon_pistol", "gun.magnum_revolver", 1.2f, "A long-barrelled magnum. Devastating and slow.", hand(17, 8, true, 0xA0A4AC, 0x2A2420));
        // SMGs: compact automatics (longarms: not an extra concealed pistol)
        model("micro_smg", "M11", GunClass.SMG, Mode.AUTO, 1.3f, 24, 0.07f, 30, 1, 4.2f, 1.4f, 1.6f, 825, "weapon_microsmg", "gun.micro_smg", 1.15f, "A machine pistol: very fast, hard to hold on target.", longGun(14, 4, GunModels.STOCK_NONE, GunModels.FEED_BOX, 7, false, false, false, false, false, BLACK, POLY));
        model("smg", "KP-9", GunClass.SMG, Mode.AUTO, 1.5f, 30, 0.075f, 30, 1, 3.2f, 1.2f, 1.7f, 1550, "weapon_smg", "gun.smg", 1.2f, "A submachine gun with a folding stock.", longGun(16, 8, GunModels.STOCK_FRAME, GunModels.FEED_CURVED, 8, false, false, false, false, false, BLACK, POLY));
        model("combat_pdw", "Viper 45", GunClass.SMG, Mode.AUTO, 1.8f, 34, 0.08f, 30, 1, 2.6f, 1.1f, 1.7f, 3350, "weapon_combatpdw", "gun.combat_pdw", 1.2f, "A personal defence weapon: compact, controllable.", longGun(17, 9, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 8, false, false, false, false, false, POLY, POLY));
        // Shotguns: pellets; shells loaded one at a time (the double-barrel breaks open and takes two)
        model("pump_shotgun", "Model 580", GunClass.SHOTGUN, Mode.PUMP, 0.8f, 22, 0.85f, 6, 8, 6.5f, 6.0f, 0.55f, 700, "weapon_pumpshotgun", "gun.pump_shotgun", 1.1f, "A pump-action shotgun. Each shell a fistful of pellets.", longGun(14, 24, GunModels.STOCK_WOOD, GunModels.FEED_TUBE, 0, true, false, false, false, false, BLACK, WOOD));
        model("twin_tube_shotgun", "KSG-12", GunClass.SHOTGUN, Mode.PUMP, 0.85f, 24, 0.75f, 12, 9, 6.0f, 5.6f, 0.5f, 1625, "weapon_combatshotgun", "gun.twin_tube_shotgun", 1.1f, "A bullpup pump-action shotgun fed from twin magazine tubes.", longGun(14, 20, GunModels.STOCK_SOLID, GunModels.FEED_TWIN_TUBE, 0, true, false, false, false, false, POLY, POLY));
        model("auto_shotgun", "Raijin 12", GunClass.SHOTGUN, Mode.SEMI, 0.9f, 26, 0.3f, 10, 9, 5.6f, 5.0f, 0.5f, 3825, "weapon_autoshotgun", "gun.auto_shotgun", 1.1f, "A semi-automatic shotgun: a shell as fast as the trigger.", longGun(16, 20, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 6, false, false, false, false, false, POLY, POLY));
        // Assault rifles: general-purpose automatic rifles
        model("assault_rifle", "M14A", GunClass.ASSAULT_RIFLE, Mode.AUTO, 2.6f, 60, 0.11f, 30, 1, 2.0f, 1.6f, 2.2f, 1250, "weapon_assaultrifle", "gun.assault_rifle", 1.3f, "A select-fire rifle with a curved magazine.", longGun(18, 18, GunModels.STOCK_WOOD, GunModels.FEED_CURVED, 9, false, false, false, false, false, BLACK, WOOD));
        model("carbine_rifle", "KR-56", GunClass.ASSAULT_RIFLE, Mode.AUTO, 2.8f, 64, 0.1f, 30, 1, 1.7f, 1.4f, 2.0f, 2075, "weapon_assaultsmg", "gun.carbine_rifle", 1.3f, "A modern carbine with a railed handguard.", longGun(18, 16, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 9, false, false, false, false, false, POLY, POLY));
        model("battle_rifle", "Ronin 762", GunClass.ASSAULT_RIFLE, Mode.AUTO, 3.2f, 70, 0.11f, 30, 1, 1.5f, 1.8f, 2.0f, 3700, "weapon_assaultrifle", "gun.battle_rifle", 1.35f, "A heavier full-power rifle. Slower, harder hitting.", longGun(20, 20, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 8, false, false, true, false, false, PARK, TAN));
        // Small rifles: light carbines, quicker to handle
        model("light_carbine", "Tora 556", GunClass.SMALL_RIFLE, Mode.SEMI, 2.6f, 58, 0.12f, 30, 1, 1.5f, 1.0f, 1.5f, 2550, "weapon_assaultsmg", "gun.light_carbine", 1.3f, "A short, light semi-automatic carbine.", longGun(15, 14, GunModels.STOCK_FRAME, GunModels.FEED_BOX, 6, false, false, false, false, false, BLACK, POLY));
        model("lever_carbine", "C17", GunClass.SMALL_RIFLE, Mode.PUMP, 2.8f, 52, 0.55f, 8, 1, 1.6f, 2.4f, 2.6f, 900, "weapon_sniperrifle", "gun.lever_carbine", 1.3f, "A lever-action carbine loaded through the side gate, round by round.", longGun(14, 18, GunModels.STOCK_WOOD, GunModels.FEED_TUBE, 0, false, false, false, false, false, PARK, WOOD));
        model("survival_carbine", "KC-36", GunClass.SMALL_RIFLE, Mode.SEMI, 2.4f, 54, 0.14f, 30, 1, 1.8f, 1.1f, 1.6f, 1888, "weapon_assaultsmg", "gun.survival_carbine", 1.25f, "A takedown carbine with a skeleton stock.", longGun(13, 14, GunModels.STOCK_FRAME, GunModels.FEED_BOX, 5, false, false, false, false, false, 0x4A4E44, POLY));
        // Tactical rifles: precision semi-automatics and burst rifles
        model("marksman_rifle", "MR-21", GunClass.TACTICAL_RIFLE, Mode.SEMI, 3.6f, 80, 0.38f, 10, 1, 1.0f, 2.6f, 2.3f, 900, "weapon_sniperrifle", "gun.marksman_rifle", 1.6f, "A precise semi-automatic rifle.", longGun(18, 24, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 6, false, false, false, false, false, TAN, TAN));
        model("burst_rifle", "Adler 762", GunClass.TACTICAL_RIFLE, Mode.BURST, 3.2f, 72, 0.08f, 20, 1, 1.1f, 1.3f, 2.1f, 1888, "weapon_assaultrifle", "gun.burst_rifle", 1.4f, "Three rounds per trigger pull, then a pause.", longGun(18, 18, GunModels.STOCK_SOLID, GunModels.FEED_CURVED, 8, false, false, false, false, false, POLY, POLY));
        model("dmr", "TRX-308", GunClass.TACTICAL_RIFLE, Mode.SEMI, 4.2f, 92, 0.32f, 20, 1, 0.7f, 2.4f, 2.2f, 2550, "weapon_sniperrifle", "gun.dmr", 1.6f, "A long semi-automatic for precise shots at range.", longGun(20, 28, GunModels.STOCK_WOOD, GunModels.FEED_BOX, 6, false, false, false, true, false, BLACK, WOOD));
        // Sniper rifles: built-in optics, long range
        model("rifle", "Model 710", GunClass.SNIPER_RIFLE, Mode.BOLT, 4.6f, 110, 1.1f, 5, 1, 0.5f, 4.0f, 2.6f, 950, "weapon_sniperrifle", "gun.rifle", 2.5f, "A bolt-action long gun with a fixed scope. Carried slung on the back, where everyone can see it.", longGun(16, 30, GunModels.STOCK_WOOD, GunModels.FEED_NONE, 0, false, false, false, false, true, BLACK, WOOD));
        model("semi_sniper", "Falken 338", GunClass.SNIPER_RIFLE, Mode.SEMI, 5.2f, 120, 0.6f, 8, 1, 0.5f, 3.8f, 2.6f, 2150, "weapon_sniperrifle", "gun.semi_sniper", 2.8f, "A self-loading sniper rifle with a fixed scope.", longGun(20, 30, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 6, false, false, false, true, true, POLY, POLY));
        model("heavy_sniper", "SRX-50", GunClass.SNIPER_RIFLE, Mode.BOLT, 7.5f, 140, 1.2f, 5, 1, 0.4f, 6.5f, 3.0f, 3975, "weapon_heavysniper", "gun.heavy_sniper", 3.2f, "An anti-materiel rifle. Each shot shakes the ground.", longGun(22, 34, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 6, false, false, false, true, true, PARK, POLY));
        // Machine guns: sustained fire, heavy recoil, slow handling
        model("light_mg", "KM-46", GunClass.MACHINE_GUN, Mode.AUTO, 2.5f, 60, 0.085f, 100, 1, 3.4f, 2.0f, 4.0f, 12625, "weapon_assaultsmg", "gun.light_mg", 1.2f, "A belt-fed light machine gun with a box magazine.", longGun(20, 20, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 7, false, false, true, true, false, BLACK, POLY));
        model("combat_mg", "Raijin MG", GunClass.MACHINE_GUN, Mode.AUTO, 2.9f, 66, 0.09f, 150, 1, 3.2f, 2.2f, 4.4f, 15250, "weapon_assaultrifle", "gun.combat_mg", 1.2f, "A general-purpose machine gun: a hundred and fifty rounds before a long reload.", longGun(22, 22, GunModels.STOCK_SOLID, GunModels.FEED_BOX, 9, false, false, true, true, false, PARK, TAN));
        model("drum_mg", "M82", GunClass.MACHINE_GUN, Mode.AUTO, 2.2f, 52, 0.08f, 50, 1, 4.4f, 2.2f, 4.2f, 10000, "weapon_tommygun", "gun.drum_mg", 1.15f, "A drum-fed automatic with a wooden stock.", longGun(18, 16, GunModels.STOCK_WOOD, GunModels.FEED_DRUM, 0, false, false, false, false, false, BLACK, WOOD));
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
    public static String mod(ItemStack s, String key) { return mods(s).get(key); }
    public static void setMod(ItemStack s, String key, String value) {
        mods(s);
        if (value == null) { if (s.mods != null) { s.mods.remove(key); if (s.mods.isEmpty()) s.mods = null; } return; }
        if (s.mods == null) s.mods = new java.util.TreeMap<>();
        s.mods.put(key, value);
    }
    /** Whether a part's slot exists on this model and the part fits it: the class rules, then the model's own build. */
    public static boolean compatible(Model m, Part p) {
        if (m == null || p == null || !p.classes().contains(m.cls())) return false;
        var look = m.look();
        return switch (p.slot()) {
            case "optic" -> look.builtInScope() == p.id().equals("hp_scope");          // a fixed scope only swaps for a better one
            case "magazine" -> m.cls().reload == Reload.MAGAZINE && look.feed() != GunModels.FEED_TUBE && look.feed() != GunModels.FEED_NONE
                    && !(p.id().equals("drum_mag") && look.feed() == GunModels.FEED_DRUM);
            case "tube" -> look.feed() == GunModels.FEED_TUBE || look.feed() == GunModels.FEED_TWIN_TUBE;
            case "barrel" -> !(p.id().equals("short_barrel") && look.barrel() <= 2);   // a snub is as short as it gets
            default -> true;
        };
    }
    /** The slots this model has at all (an absent slot never shows). */
    public static List<String> slots(Model m) {
        List<String> l = new ArrayList<>();
        for (String slot : SLOTS) for (Part p : PARTS.values()) if (p.slot().equals(slot) && compatible(m, p)) { l.add(slot); break; }
        return l;
    }
    /** The parts that fit one slot of this model. */
    public static List<Part> parts(Model m, String slot) {
        List<Part> l = new ArrayList<>();
        for (Part p : PARTS.values()) if (p.slot().equals(slot) && compatible(m, p)) l.add(p);
        return l;
    }
    /** What a part still needs fitted with it on this gun (its prerequisites that aren't on already). Empty when none. */
    public static List<Part> missing(Model m, Map<String, String> mods, Part p) {
        List<Part> l = new ArrayList<>();
        for (String r : requires(m, p)) { Part q = PARTS.get(r); if (q != null && !r.equals(mods.get(q.slot()))) l.add(q); }
        return l;
    }
    /** The fitted parts that hang off whatever is in this slot now (taking it off means taking them off with it). */
    public static List<Part> dependents(Model m, Map<String, String> mods, String slot) {
        List<Part> l = new ArrayList<>();
        String there = mods.get(slot);
        if (there == null) return l;
        for (var e : mods.entrySet()) { Part q = PARTS.get(e.getValue()); if (q != null && q.slot().equals(e.getKey()) && requires(m, q).contains(there)) l.add(q); }
        return l;
    }
    /** The class's slots in words. */
    public static String compatibility(GunClass c) {
        java.util.Set<String> l = new java.util.LinkedHashSet<>();
        for (Part p : PARTS.values()) if (p.classes().contains(c)) l.add(slotName(p.slot()).toLowerCase());
        return l.isEmpty() ? "nothing" : String.join(", ", l);
    }

    // ------------------------------------------------------------------ the effective profile
    /**
     * Everything the gun does as built, base model and fitted parts folded once: the shot, the spread, the recoil, how it
     * handles, how fast it cycles, what it holds, how loud it is and how far the sights pull in. Combat, sound and the card
     * all read this one thing, so what the counter shows is what the gun does.
     */
    public record Profile(float damage, float range, float spreadHip, float spreadAim, float recoil, float handling, float interval,
                          int magazine, float noise, float zoom) {}
    public static Profile profile(ItemStack s) { return profileOf(model(s.def), mods(s)); }
    public static Profile profileOf(Model m, Map<String, String> mods) {
        float dmg = 1, range = 1, spread = 1, aim = 1, hip = 1, recoil = 1, hand = 1, rate = 1, mag = 1, noise = 1;
        int magAdd = 0;
        float zoom = m.zoom();
        for (var e : mods.entrySet()) {
            Part p = PARTS.get(e.getValue());
            if (p == null || !p.slot().equals(e.getKey()) || !compatible(m, p)) continue;
            dmg *= p.damage(); range *= p.range(); spread *= p.spread(); aim *= p.aimSpread(); hip *= p.hipSpread(); recoil *= p.recoil();
            hand *= p.handling(); rate *= p.rate(); mag *= p.magazine(); magAdd += p.magAdd(); noise *= p.noise();
            if (p.zoom() < 0) zoom = m.zoom() * -p.zoom(); else if (p.zoom() > 0) zoom = Math.max(zoom, p.zoom());
        }
        float base = m.spread() * spread;
        float loud = switch (m.cls()) { case PISTOL, SMG -> 40; case REVOLVER -> 48; case SHOTGUN -> 55; case SNIPER_RIFLE, MACHINE_GUN -> 75; default -> 60; };
        return new Profile(m.damage() * dmg, m.range() * range, base * hip, base * 0.55f * aim, m.recoil() * recoil, hand, m.interval() * rate,
                Math.max(1, Math.round(m.magazine() * mag) + magAdd), loud * noise, zoom);
    }
    /** The instance's fitted parts, with older saves brought up to date (the light had to share the laser's mount, and a
     *  paid "upgrade" level existed). Never null. */
    public static Map<String, String> mods(ItemStack s) {
        if (s == null || s.mods == null) return Map.of();
        if ("flashlight".equals(s.mods.get("laser"))) { s.mods.remove("laser"); s.mods.put("light", "flashlight"); }
        s.mods.remove("upgrade");
        if (s.mods.isEmpty()) { s.mods = null; return Map.of(); }
        return s.mods;
    }
    public static float damage(ItemStack s) { return profile(s).damage(); }
    public static float range(ItemStack s) { return profile(s).range(); }
    /** The spread of a shot (radians), hip or aimed. */
    public static float spread(ItemStack s, boolean aimed) { var p = profile(s); return aimed ? p.spreadAim() : p.spreadHip(); }
    /** How loud a shot is (the radius it is heard at). */
    public static float noise(ItemStack s) { return profile(s).noise(); }
    public static float zoom(ItemStack s) { return profile(s).zoom(); }
    /** What's on top to look through: the optic's id, "scope" for one built on. Null: irons, and nobody sticks his eye behind those. */
    public static String glass(ItemStack s) { Model m = s == null ? null : model(s.def.id); if (m == null) return null; String o = mod(s, "optic"); return o != null ? o : m.look().builtInScope() ? "scope" : null; }
    /** What this gun holds as built (an extended magazine, a longer tube), or the item's own count for anything else. */
    public static int magazine(ItemStack s) { return model(s.def) == null ? s.def.maxCharges : profile(s).magazine(); }
    public static boolean suppressed(ItemStack s) { return "suppressor".equals(mod(s, "muzzle")); }
    /** Whether a weapon light is fitted. */
    public static boolean hasLight(ItemStack s) { return "flashlight".equals(mod(s, "light")); }
    public static String sound(ItemStack s) { return model(s.def).sound() + (suppressed(s) ? ".suppressed" : ""); }

    // ------------------------------------------------------------------ the card: four bars out of ten
    private static float[] calib;
    /** Damage, Accuracy, Handling and Range out of ten, on one scale across the whole catalogue. Display only: combat never reads it. */
    public static float[] card(Model m, Map<String, String> mods) {
        if (calib == null) {
            float[] c = {Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE};
            for (Model x : MODELS.values()) {
                float[] r = raw(x, profileOf(x, Map.of()));
                for (int i = 0; i < 4; i++) { c[2 * i] = Math.min(c[2 * i], r[i]); c[2 * i + 1] = Math.max(c[2 * i + 1], r[i]); }
            }
            calib = c;
        }
        float[] r = raw(m, profileOf(m, mods)), out = new float[4];
        // the catalogue's extremes land at 1 and 9.5, leaving parts room to push past either end
        for (int i = 0; i < 4; i++) out[i] = Math.max(0, Math.min(10, 1 + 8.5f * (r[i] - calib[2 * i]) / Math.max(1e-4f, calib[2 * i + 1] - calib[2 * i])));
        return out;
    }
    private static float[] raw(Model m, Profile p) {
        return new float[]{(float) Math.log(p.damage() * m.pellets()), (float) -Math.log(p.spreadAim() + p.recoil() * 0.3f),
                (float) -Math.log(m.reload() * p.handling() + p.recoil() * 4), (float) Math.log(p.range())};
    }
    public static String fireStyle(Model m) {
        return switch (m.mode()) { case AUTO -> "Automatic"; case BURST -> "Three-round burst"; case PUMP -> m.cls() == GunClass.SHOTGUN ? "Pump action" : "Lever action"; case BOLT -> "Bolt action"; default -> "Semi-automatic"; };
    }
    /** A made-up calibre label for the card. Not a second ammunition pool: the class decides the ammo. */
    public static String calibre(Model m) {
        return switch (m.cls()) {
            case PISTOL -> m.id().equals("heavy_pistol") ? ".45" : "9mm";
            case REVOLVER -> m.id().equals("magnum_revolver") ? ".50 Magnum" : m.id().equals("snub_revolver") ? ".38" : ".44 Magnum";
            case SMG -> m.id().equals("combat_pdw") ? ".45" : "9mm";
            case SHOTGUN -> "12 gauge";
            case ASSAULT_RIFLE -> m.id().equals("battle_rifle") ? "7.62mm" : "5.56mm";
            case SMALL_RIFLE -> m.id().equals("lever_carbine") ? ".30-30" : "5.56mm";
            case TACTICAL_RIFLE, MACHINE_GUN -> "7.62mm";
            case SNIPER_RIFLE -> m.id().equals("heavy_sniper") ? ".50" : ".338";
        };
    }
    // ------------------------------------------------------------------ the look of an instance
    private static final Map<String, ItemDef> VARIANTS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Map<String, String>> VARIANT_MODS = new java.util.concurrent.ConcurrentHashMap<>();
    /** The definition to draw for this instance: the model's own, or a look variant with its attachments and finish. */
    public static ItemDef visual(ItemStack s) {
        if (s == null) return null;
        if (model(s.def) == null || mods(s).isEmpty()) return s.def;
        StringBuilder k = new StringBuilder(s.def.id).append('@');
        for (var e : s.mods.entrySet()) k.append(e.getKey()).append('=').append(e.getValue()).append(';');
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
        // the parts that change the gun's shape: a longer or shorter barrel, a folding stock, a longer magazine or a drum
        String barrel = mods.get("barrel"), mag = mods.get("magazine");
        int bl = b.barrel() + ("long_barrel".equals(barrel) ? (b.handgun() ? 2 : 5) : "short_barrel".equals(barrel) ? (b.handgun() ? -1 : -4) : 0);
        int stock = "folding_stock".equals(mods.get("stock")) ? GunModels.STOCK_FRAME : b.stock();
        int feed = "drum_mag".equals(mag) && !b.handgun() ? GunModels.FEED_DRUM : b.feed();
        int feedLen = "ext_mag".equals(mag) && !b.handgun() ? b.feedLen() + 3 : b.feedLen();
        return new GunModels.Spec(b.handgun(), b.receiver(), Math.max(1, bl), stock, feed, feedLen, b.pump(), b.twin(), b.handle(), b.bipod(), b.builtInScope(),
                b.metal(), b.furniture(), mods.get("optic"), "suppressor".equals(mods.get("muzzle")), "laser".equals(mods.get("laser")), "flashlight".equals(mods.get("light")) || "flashlight".equals(mods.get("laser")), f.color(), f.camo(),
                m.id(), mods);
    }
}
