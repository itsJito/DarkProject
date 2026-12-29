package rpg.audio;

import astratto.audio.Codecs;
import astratto.bridge.AstrattoNative;
import astratto.game.Game;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import rpg.actor.Actor;
import rpg.world.Blocks;

/**
 * The game's sounds, played through the engine's mixer: positional ones in the world (occluded and reverberated by the
 * engine) and interface ones on the UI bus. Recorded sounds come from the game's resources (sounds/), each a bank of
 * variations picked at random and pitched a little, so nothing repeats exactly:
 *
 * <ul>
 *   <li>ui/ - the interface, quests, trading, loot, the level-up fanfare (the game's own recordings)</li>
 *   <li>voice/ - human voices: the only recorded voices the game has are its death cries, male and female; a hurt
 * grunt is the start of one, cut short and pitched (dialogue uses separate synthetic voices)</li>
 *   <li>foley/ - footsteps by surface (grass, earth, stone, wood, cloth), impacts by material, doors, cloth, coins</li>
 *   <li>sfx/, swish/ - blades, swings, stones and wood</li>
 *   <li>outdoorambience.ogg - the outdoor ambience, looped</li>
 * </ul>
 * See sounds/CREDITS.txt for recording sources and individual licenses. Dialogue is synthesized separately from recorded effects.
 */
public final class Sfx {
    static final int RATE = 44100;
    private final Game game;
    private final Map<String, List<Long>> banks = new HashMap<>();
    private final Random rnd = new Random(9);
    public int played, loaded;
    private long ambience;

    private static Sfx shared;
    /** One sound bank per engine (the character creator plays through it before the game world exists). */
    public static synchronized Sfx shared(Game game) {
        if (shared == null || shared.game != game) {
            if (warming != null) warming.join();   // (what the background pass has not decoded yet would be decoded twice)
            shared = new Sfx(game);
        }
        return shared;
    }

    /**
     * The bank for an interface click: only once the recordings are decoded (gamefixes: the game nearly choked when a
     * profile was deleted - the title's first click built the whole bank, decoding every recording, for five seconds on
     * the frame). Before that, the click is silent.
     */
    public static synchronized Sfx ready(Game game) {
        if (shared != null && shared.game == game) return shared;
        return warming != null && warming.isDone() ? shared(game) : null;
    }

    // ------------------------------------------------------------------ decoding ahead
    /** Every recording decoded once, by path (and how much of it is kept), shared by every bank built after. */
    private static final java.util.concurrent.ConcurrentHashMap<String, float[]> decoded = new java.util.concurrent.ConcurrentHashMap<>();
    private static java.util.concurrent.CompletableFuture<Void> warming;
    /** A decode-only pass (no engine): it walks the same list of recordings and only fills {@link #decoded}. */
    private final List<java.util.concurrent.Future<?>> decodes;
    private final java.util.concurrent.ExecutorService decoders;

    /** Starts decoding every recording on background threads (at launch), so building a bank later costs no decoding. */
    public static synchronized void warm() {
        if (warming != null) return;
        warming = java.util.concurrent.CompletableFuture.runAsync(() -> {
            int n = Math.max(1, Runtime.getRuntime().availableProcessors() - 2);
            var pool = java.util.concurrent.Executors.newFixedThreadPool(n, r -> { Thread t = new Thread(r, "sfx-decode"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
            try {
                Sfx pass = new Sfx(null, pool);
                for (var f : pass.decodes) try { f.get(); } catch (Exception e) { /* reported where it failed */ }
            } finally { pool.shutdown(); }
        });
    }

    /**
     * Hoodie: a hidden test run spent a minute and a half opening gunshots nobody was going to hear, 800 files one by one. The
     * folder gets listed once: a file still has to be there, it's just silence. CITY_SOUND=1 for a check that cares what's in them.
     */
    private static final boolean DEAF = System.getenv("CITY_ONLY") != null && System.getenv("CITY_SOUND") == null;
    private static java.util.Set<String> shelf;
    /** Every recording's path under sounds/, or nothing if they're packed in a jar. */
    private static synchronized java.util.Set<String> shelf() {
        if (shelf != null) return shelf;
        shelf = new java.util.HashSet<>(); var at = Sfx.class.getResource("/sounds"); if (at == null || !"file".equals(at.getProtocol())) return shelf;
        try { var root = java.nio.file.Path.of(at.toURI()); try (var all = java.nio.file.Files.walk(root)) { all.forEach(p -> shelf.add(root.relativize(p).toString().replace('\\', '/'))); } }
        catch (IOException | java.net.URISyntaxException e) { shelf.clear(); }
        return shelf;
    }
    private static float[] decode(String path, float maxSeconds) throws IOException, Codecs.Failure {
        if (DEAF && !shelf().isEmpty()) return shelf().contains(path) ? new float[RATE / 10] : null;
        String key = path + "@" + maxSeconds;
        float[] w = decoded.get(key);
        if (w == null) {
            try (InputStream in = Sfx.class.getResourceAsStream("/sounds/" + path)) {
                if (in == null) return null;
                w = Codecs.decode(in.readAllBytes(), path, maxSeconds).mono();
            }
            decoded.put(key, w);
        }
        return w.clone();
    }

    public Sfx(Game game) { this(game, null); }

    private Sfx(Game game, java.util.concurrent.ExecutorService decoders) {
        this.game = game;
        this.decoders = decoders;
        this.decodes = decoders == null ? null : new ArrayList<>();
        // ---- recorded: the world
        bank("step.grass", "foley/footstep_grass_00", 5);
        bank("step.earth", "foley/footstep0", 10);
        bank("step.stone", "foley/footstep_concrete_00", 5);
        bank("step.wood", "foley/footstep_wood_00", 5);
        bank("step.cloth", "foley/footstep_carpet_00", 5);
        bank("step.snow", "foley/footstep_snow_00", 5);
        // (0.4.6) the other halves of the layered footfalls: a splash for wading and mud, a shod hoof's ring, a board's knock
        bank("step.water", "elements/water", 3, ".ogg", 1);
        one("story.horn", "story/ship_horn.ogg", 0); bank("stamp", "foley/bookPlace", 3, ".ogg", 1);
        bank("step.metal", "foley/impactMetal_light_00", 5);
        bank("step.plank", "foley/impactPlank_medium_00", 5);
        // combat (gamefixes: recorded swings and impacts). Bare-handed swings keep the swish pack; weapons swing with
        // the recorded blades and hafts of "Medieval sound effects - Weapon Textures" (CC0); flesh, steel and shields
        // are struck with 0 A.D.'s recorded impacts (Wildfire Games, CC BY-SA 3.0)
        bank("swing", "swish/swish-", 13, ".wav", 1);
        for (String w : new String[]{"katana", "sabre", "seax"}) bank("swing.blade", "combat/swing_" + w + "_0", 6, ".ogg", 1);
        bank("swing.dagger", "combat/swing_dagger_0", 6, ".ogg", 1);
        bank("swing.heavy", "combat/swing_axe_0", 7, ".ogg", 1);
        bank("hit", "foley/impactPunch_medium_00", 5);
        bank("heavyhit", "foley/impactPunch_heavy_00", 5);
        for (String f : new String[]{"fleshimp_10", "fleshimp_11", "fleshimp_12"}) one("hit.blunt", "combat/" + f + ".ogg", 0);
        for (String f : new String[]{"fleshstab_01", "fleshstab_02", "fleshstab_03", "fleshimp_10", "fleshimp_11"}) one("hit.blade", "combat/" + f + ".ogg", 0);
        for (String f : new String[]{"10", "11", "11b", "12", "12b", "13a", "14a", "15", "15a", "16", "17a", "18", "19a"}) one("block", "combat/swordhit_" + f + ".ogg", 0);
        for (String f : new String[]{"10a", "12", "13b", "16a", "16b", "17", "19"}) one("parry", "combat/swordhit_" + f + ".ogg", 0);
        numbered("shield.wood", "combat/shield_wood_", 15);
        numbered("shield.metal", "combat/shield_metal_", 15);
        bank("throw", "combat/jav_attack_0", 4, ".ogg", 1);
        // (DarkProject) a grenade going off: recorded CC0 blasts (see CREDITS.txt)
        bank("explosion", "explosion/blast_", 4, ".wav", 1); bank("explosion", "explosion/boom_", 2, ".ogg", 1);
        bank("draw", "combat/draw_katana_0", 4, ".ogg", 1); bank("draw", "combat/draw_sabre_0", 4, ".ogg", 1); bank("draw", "combat/draw_dagger_0", 3, ".ogg", 1);
        bank("sheath", "combat/sheath_sabre_0", 4, ".ogg", 1); bank("sheath", "combat/sheath_seax_0", 3, ".ogg", 2);
        bank("plate", "foley/impactPlate_medium_00", 5);
        bank("wood.light", "foley/impactWood_light_00", 5);
        bank("wood", "foley/impactWood_medium_00", 5);
        bank("wood.heavy", "foley/impactWood_heavy_00", 5);
        bank("plank", "foley/impactPlank_medium_00", 5);
        bank("metal.light", "foley/impactMetal_light_00", 5);
        bank("soft", "foley/impactSoft_medium_00", 5);
        bank("soft.heavy", "foley/impactSoft_heavy_00", 5);
        bank("generic", "foley/impactGeneric_light_00", 5);
        // glass: recorded panes breaking (Minetest Game, CC BY 3.0, see CREDITS) and a recorded tap on glass
        one("glass.light", "glass/tap.ogg", 0);
        for (int i = 1; i <= 3; i++) one("glass.break", "glass/break_" + i + ".ogg", 0);
        bank("mine", "foley/impactMining_00", 5);
        bank("chop", "foley/chop", 1, ".ogg", -1);
        bank("door", "foley/doorOpen_", 2, ".ogg", 1);
        bank("door.close", "foley/doorClose_", 4, ".ogg", 1);
        bank("creak", "foley/creak", 3, ".ogg", 1);
        bank("cloth", "foley/cloth", 4, ".ogg", 1);
        bank("coins", "foley/handleCoins", 1, ".ogg", -1);
        bank("coins", "foley/handleCoins2", 1, ".ogg", -1);
        bank("pickup", "foley/handleSmallLeather", 1, ".ogg", -1);
        bank("pickup", "foley/handleSmallLeather2", 1, ".ogg", -1);
        bank("drop", "foley/dropLeather", 1, ".ogg", -1);
        bank("lock", "sfx/lock_0", 3, ".ogg", 1);
        bank("book", "foley/bookFlip", 3, ".ogg", 1);
        bank("stone", "sfx/stones_0", 4, ".ogg", 1);
        // a body falling (a ragdoll striking the ground): dklon's recorded body hits (CC BY 3.0)
        numberedWav("body.fall", "foley/bodyfall_", 5);
        bank("stones", "sfx/stones_0", 4, ".ogg", 1);
        // ---- recorded: the animals (gamefixes: every species heard). Long field recordings are cut into their separate
        // calls by loudness (see calls()), so a pond of ducks or a pack's howling becomes a bank of single cries.
        bank("animal.cow", "animal/cow_", 4, ".ogg", 1); calls("animal.cow", "animal/cow_field.ogg", 4, 0.6f, 3.5f);
        calls("animal.chicken", "animal/henhouse.ogg", 8, 0.15f, 1.6f); calls("animal.chicken", "animal/hens_lay.ogg", 8, 0.15f, 1.6f); calls("animal.chicken", "animal/hen_lays.ogg", 6, 0.15f, 1.6f);
        one("animal.rooster", "animal/rooster_1.ogg", 0); one("animal.rooster", "animal/rooster_2.ogg", 0);
        calls("animal.chicken.alarm", "animal/hen_annoyed.ogg", 4, 0.1f, 1.5f);
        calls("animal.pig", "animal/pig_grunt_1.ogg", 2, 0.1f, 1.2f); calls("animal.pig", "animal/pig_grunt_2.ogg", 2, 0.1f, 1.2f); calls("animal.pig", "animal/pig_grunt_3.ogg", 2, 0.1f, 1.2f);
        calls("animal.pig.alarm", "animal/pig_grumpy_1.ogg", 4, 0.2f, 2.5f); calls("animal.pig.alarm", "animal/pig_grumpy_2.ogg", 3, 0.2f, 2.5f);
        one("animal.horse", "animal/horse_breath.ogg", 0); one("animal.horse", "animal/horse_nicker.ogg", 0);
        for (int i = 1; i <= 5; i++) one("animal.horse.alarm", "animal/horse_neigh_" + i + ".ogg", 0);
        for (String sh : new String[]{"2343", "2344", "2345", "2348", "2349"}) one("animal.sheep", "animal/sheep_" + sh + ".ogg", 0);
        calls("animal.dog", "animal/dog_bark_1.ogg", 4, 0.08f, 1.0f); calls("animal.dog", "animal/dog_bark_2.ogg", 2, 0.08f, 1.0f); calls("animal.dog", "animal/dog_barks.ogg", 6, 0.08f, 1.0f);
        calls("animal.dog.hurt", "animal/dog_bark_2.ogg", 2, 0.08f, 0.6f);
        one("animal.cat", "animal/cat_meow_1.ogg", 0); one("animal.cat", "animal/cat_meow_2.ogg", 0); calls("animal.cat", "animal/cat_meow_3.ogg", 4, 0.2f, 2f);
        calls("animal.cat.growl", "animal/cat_growl.ogg", 3, 0.3f, 3f); one("animal.cat.growl", "animal/cat_roar.ogg", 0);
        // (0.4.9) the rat's squeaks (qubodup, CC0)
        bank("animal.rat", "animal/rat_squeak_", 3, ".ogg", 1); bank("animal.rat.hurt", "animal/rat_squeak_", 3, ".ogg", 1); pitch.put("animal.rat.hurt", 1.3f);
        // (0.3.6, gamefixes: the cougar's sound was the word spoken, not the animal) the mountain lion's yowl is a cat's, from a
        // bigger throat (house-cat yowls recorded at night, pitched down); its warning and its pain a big cat's snarling growl
        for (int i = 1; i <= 5; i++) one("animal.lion", "animal/lion_call_" + i + ".ogg", 0);
        for (int i = 1; i <= 4; i++) one("animal.lion.growl", "animal/lion_growl_" + i + ".ogg", 0);
        // (0.3.5, gamefixes: ducks and deer their own sound) mallard quacks (xeno-canto XC62258; British Library W1CDR0001518)
        // (0.4.7) the flying birds' calls (made for the game: a crow's caw, a pigeon's coo, a vulture's hiss)
        for (int i = 1; i <= 3; i++) one("animal.crow", "animal/crow_caw_" + i + ".ogg", 0);
        for (int i = 1; i <= 2; i++) one("animal.pigeon", "animal/pigeon_coo_" + i + ".ogg", 0);
        for (int i = 1; i <= 2; i++) one("animal.vulture", "animal/vulture_hiss_" + i + ".ogg", 0);
        one("animal.duck", "animal/duck_quack_1.ogg", 0);
        for (int i = 1; i <= 6; i++) one("animal.duck", "animal/duck_call_" + i + ".ogg", 0);
        // (0.3.4) the deer: an alarm snort (a horse's breath, pitched up and short), and a thin bleat when hurt
        // a deer's alarm is the roe buck's bark; hurt, the red deer's call (both recorded in the wild)
        for (int i = 1; i <= 4; i++) one("animal.deer", "animal/deer_bark_" + i + ".ogg", 0);
        for (int i = 1; i <= 4; i++) one("animal.deer.hurt", "animal/deer_call_" + i + ".ogg", 0);
        // (0.5.0, gamefixes: new animals) the goat's bleat, the bison's grunt, the alligator's bellow and hiss, the snake's
        // rattle - each cut from a field recording; the moose's, a red deer's roar taken down to a bull's depth (CREDITS.txt)
        for (int i = 1; i <= 4; i++) one("animal.goat", "animal/goat_bleat_" + i + ".ogg", 0);
        for (int i = 1; i <= 3; i++) one("animal.bison", "animal/bison_grunt_" + i + ".ogg", 0);
        for (int i = 1; i <= 2; i++) one("animal.alligator", "animal/gator_bellow_" + i + ".ogg", 0);
        one("animal.alligator", "animal/gator_hiss_1.ogg", 0);
        for (int i = 1; i <= 3; i++) one("animal.snake", "animal/snake_rattle_" + i + ".ogg", 0);
        for (int i = 1; i <= 3; i++) one("animal.moose", "animal/moose_call_" + i + ".ogg", 0);
        // the whale's blow at the surface; the mountain lion's own call; the fox's bark; a canid's growl for the wolf
        for (int i = 1; i <= 2; i++) one("animal.whale", "animal/whale_blow_" + i + ".ogg", 0);
        // (0.3.8, gamefixes: one wolf sounded like a pack) each call is one wolf's howl, not slices of a pack's chorus
        for (int i = 1; i <= 2; i++) one("animal.wolf", "animal/wolf_howl_" + i + ".ogg", 0);
        for (int i = 1; i <= 2; i++) one("animal.wolf.growl", "animal/wolf_growl_" + i + ".ogg", 0);
        calls("animal.coyote", "animal/coyotes_pack.ogg", 8, 0.4f, 5f);
        calls("animal.bear", "animal/bear_vocal.mp3", 10, 0.3f, 4f); calls("animal.bear", "animal/bear_roar.mp3", 3, 0.4f, 4f);
        calls("animal.rabbit.hurt", "animal/cat_meow_2.ogg", 1, 0.05f, 1f);
        for (int i = 1; i <= 3; i++) one("animal.fox.death", "animal/fox_death" + i + ".ogg", 0);
        for (int i = 1; i <= 3; i++) one("animal.fox", "animal/fox_bark_" + i + ".ogg", 0);
        pitch.put("animal.rabbit.hurt", 1.7f); pitch.put("animal.dog.hurt", 1.25f); 
        // ---- recorded: voices (death cries only; hurt is the first moment of one)
        for (HumanVoice voice : HumanVoice.values()) for (String recording : voice.recordings) {
            one(voice.deathBank, recording, 0);
            one(voice.hurtBank, recording, 0.32f);

        }
        if(game!=null) for(int v=0;v<8;v++) for(int k=0;k<8;k++)
            registerShot("speech."+v+"."+k,syllable(v,k));
        if(game!=null) dark.phone.Tones.all(RATE).forEach((n, pcm) -> registerShot("ui." + n, pcm));
        // ---- recorded: the interface (the game's own)
        for (String f : new String[]{"AchievementMenuClose", "AchievementMenuOpen", "ContainerOpen", "FishReelIn", "FishingHooked", "LogoutProfileButton",
                "LootCoinSmall", "MenuScreenOpen", "NewProfileButton", "QuestActivate", "QuestActivate2", "QuestComplete", "QuestFailed", "QuestMenuOpen",
                "SpellBookCloseA", "UI_Trading_ItemSelect", "UI_hover", "UI_select", "UI_windowclose", "UIbutton1", "UIbutton2"})
            one("ui." + f, "ui/" + f + ".ogg", 0);
        // (DarkProject) the city's interface set (the project's own recordings, ui/city/): menu moves, confirmations, an
        // error, information, the map, a text prompt, the wanted level rising and pickups by kind. The older interface
        // banks the screens already call are pointed at them, so every screen speaks with the same voice.
        for (String f : new String[]{"gui_down", "gui_switch", "gui_up", "map_popup", "text_popup", "wanted_identifieradded", "foodpickup",
                "illegalpickup", "menu_error", "menu_info", "menu_select", "moneypickup", "weaponpickup", "checkpoint", "game_notification",
                "click_list", "inventory_moveitem", "menu_tab_switch", "open_map", "phone_ring", "textmessage1", "wantedheat_text", "deathmusic", "pausemenu_open", "pausemenu_close", "initial_login"})
            one("ui." + f, "ui/city/" + f + ".wav", 0);
        for(String cue : new String[]{"back","button_hover","cancel","click_list","error","list_hover",
                "move_inventory","place_inventory","select","sub_menu"})
            one("ui.master."+cue,"ui/master/"+cue+".wav",0);
        alias("ui.UI_hover", "ui.gui_switch"); alias("ui.UI_Trading_ItemSelect", "ui.gui_switch");
        alias("ui.UI_select", "ui.menu_select"); alias("ui.UIbutton1", "ui.menu_select"); alias("ui.NewProfileButton", "ui.menu_select");
        alias("ui.UI_windowclose", "ui.gui_down"); alias("ui.LogoutProfileButton", "ui.gui_down"); alias("ui.SpellBookCloseA", "ui.gui_down");
        alias("ui.MenuScreenOpen", "ui.gui_up"); alias("ui.GUI_SWITCH_TAB", "ui.menu_tab_switch"); alias("ui.ContainerOpen", "ui.gui_up");
        alias("ui.UIbutton2", "ui.menu_error"); alias("ui.LootCoinSmall", "ui.moneypickup");
        // (DarkProject) a building's alarm: an electric bell ringing (BigSoundBank #1925, CC0), four seconds of it, rung again before it ends
        one("security.alarm", "foley/alarm_bell.ogg", 4);
        one("thunder","elements/thunder.ogg",6);
        one("crackle", "elements/fire.ogg", 2);
        for (int i = 1; i <= 3; i++) one("splash", "elements/water" + i + ".ogg", 0);
        // archery (gamefixes: proper bow and crossbow sounds): the longbow's and the recurve's own releases and draws, a
        // crossbow's shot and its cocking, arrows and bolts passing - all "Medieval sound effects - Weapon Textures" (CC0);
        // arrows striking wood, stone, earth, flesh and armour are 0 A.D.'s (Wildfire Games, CC BY-SA 3.0)
        bank("bow", "archery/longbow_shoot_0", 6, ".ogg", 1); bank("bow", "archery/recurve_shoot_0", 6, ".ogg", 1);
        bank("crossbow", "archery/crossbow_0", 6, ".ogg", 1);
        // Build once from recorded takes. One spatial voice per round, even with a suppressor.
        for (var mix : FirearmMix.values()) for (int take = 0; take < mix.takes; take++) {
            String primary = "firearms/" + mix.source + "_" + take + ".wav";
            String quiet = "firearms/" + mix.hush + "_" + (take % 2) + ".wav";
            String second = mix.under == null ? null : "firearms/" + mix.under + "_" + take + ".wav";
            if (game == null) { ahead(primary, 0); ahead(quiet, 0); if (second != null) ahead(second, 0); continue; }
            try {
                float[] raw = decode(primary, 0), suppressed = decode(quiet, 0), under = second == null ? null : decode(second, 0);
                if (raw == null || suppressed == null || second != null && under == null) throw new IOException("Missing firearm recording " + primary);
                float[] own = trimLead(raw); String key = "gun." + mix.name;
                guns.add(key); guns.add(key + ".in"); float[] shot = mix.report(own, under == null ? null : trimLead(under)); registerShot(key, shot); registerShot(key + ".in", FirearmMix.inside(shot));
                if (mix.quiet > 0) registerShot(key + ".suppressed", mix.quiet(own, trimLead(suppressed)));
            } catch (IOException | Codecs.Failure e) {
                System.err.println("[sfx] " + mix.name + ": " + e.getMessage());
            }
        }
        one("gun.reload.pistol", "firearms/reload_pistol.wav", 0); one("gun.reload.smg", "firearms/reload_smg.wav", 0);
        one("gun.reload.rifle", "firearms/reload_rifle.wav", 0); one("gun.reload.revolver", "firearms/reload_revolver.wav", 0);
        one("gun.reload.mg", "firearms/reload_mg.wav", 0); one("gun.reload.shell", "firearms/shell_load.wav", 0);
        // a gun drawn (its mechanism readied), a bolt worked and a lever thrown: BigSoundBank's gun mechanism recordings (CC0)
        bank("gun.draw", "firearms/draw_", 2, ".ogg", 0); alias("gun.drop", "step.metal"); bank("gun.bolt", "firearms/bolt_", 2, ".ogg", 0); alias("gun.lever", "gun.bolt");
        one("gun.shell", "firearms/shell_load.wav", 0); one("gun.pump", "firearms/shotgun_pump.wav", 0); one("gun.dry", "firearms/dry_fire.wav", 0);
        // off the old film tapes: the same guns from down the block, rounds going by, brass on the floor. CREDITS.txt says which
        for (String k : new String[]{"pistol", "rifle", "shotgun"}) tapes("gun.far." + k, "far_" + k);
        tapes("bullet.pass", "pass"); tapes("bullet.crack", "crack"); tapes("impact.ricochet", "rico"); tapes("gun.case", "case");
        tapes("gun.dry", "dry_rifle"); tapes("gun.dry.revolver", "dry_revolver"); tapes("gun.bolt", "boltwork"); tapes("gun.shell", "shellin"); tapes("gun.draw", "slidework");
        banks.remove("gun.lever"); tapes("gun.lever", "leverwork"); if (!has("gun.lever")) alias("gun.lever", "gun.bolt");
        // a round striking: the arrow-strike recordings of stone, wood and metal, already in the game
        numbered("bullet.hard", "archery/arrow_stone_", 12); numbered("bullet.wood", "archery/arrow_wood_", 12); numbered("bullet.metal", "archery/arrow_metal_", 12);
        // bullet strikes by surface, from recorded impact packs in sounds/impacts/ (see CREDITS.txt): concrete_01.ogg and on.
        // whatever isn't there just isn't loaded, and the strike falls back to the arrow banks above till it is
        for (String m : new String[]{"concrete", "dirt", "glass", "water", "soft", "metal", "wood", "flesh", "ricochet"})
            for (int i = 1; i <= 16; i++) for (String ext : new String[]{".ogg", ".wav"}) one("impact." + m, "impacts/" + m + "_" + String.format("%02d", i) + ext, 0);
        bank("crossbow.load", "archery/crossbow_cock_0", 3, ".ogg", 1); bank("crossbow.load", "archery/crossbow_load_0", 4, ".ogg", 1);
        bank("bow.draw", "archery/bow_draw_0", 6, ".ogg", 1); bank("bow.draw", "archery/recurve_draw_0", 6, ".ogg", 1);
        bank("bow.nock", "archery/nock_0", 4, ".ogg", 1);
        bank("arrow.fly", "archery/arrow_pass_0", 4, ".ogg", 1); bank("arrow.fly", "archery/bolt_pass_0", 3, ".ogg", 1);
        numbered("arrow.wood", "archery/arrow_wood_", 12);
        numbered("arrow.stone", "archery/arrow_stone_", 12);
        numbered("arrow.earth", "archery/arrow_dirt_", 12);
        numbered("arrow.metal", "archery/arrow_metal_", 12);
        bank("arrow.flesh", "archery/arrow_flesh_0", 6, ".ogg", 1);
        alias("zap", "metal.light"); alias("click", "ui.menu_select"); alias("fail", "ui.menu_error");
        alias("eat", "cloth"); alias("bless", "ui.QuestComplete");
        // (0.2.2) the sheathe: a blade drawn rings out; one put away is the leather and the belt taking it
        alias("unsheathe", "draw"); bank("sheathe", "foley/beltHandle", 2, ".ogg", 1); bank("sheathe", "foley/clothBelt", 1, ".ogg", -1);
        bank("cast", "sfx/spell_0", 2, ".ogg", 1); alias("fire", "crackle"); if (!banks.containsKey("body.fall")) alias("body.fall", "soft.heavy");
        alias("rope", "wood.light");   // a snare snapping shut
        if (System.getenv("RPG_SFX_REPORT") != null) {
            java.util.TreeMap<String, Integer> t = new java.util.TreeMap<>();
            for (var e : banks.entrySet()) if (e.getKey().startsWith("animal.")) t.put(e.getKey(), e.getValue().size());
            System.out.println("[sfx] animal banks " + t);
        }
    }

    // ------------------------------------------------------------------ loading
    /** n variations: prefix + 0..n-1 (from 0, or from 1 with first = 1) + extension; first = -1: the prefix is the whole stem. */
    private void bank(String name, String prefix, int n, String ext, int first) {
        if (first < 0) { one(name, prefix + ext, 0); return; }
        for (int i = 0; i < n; i++) one(name, prefix + (i + first) + ext, 0);
    }
    private void bank(String name, String prefix, int n) { bank(name, prefix, n, ".ogg", 0); }
    /** n variations numbered from 01 (prefix + 01 .. nn + .ogg). */
    private void numbered(String name, String prefix, int n) { for (int i = 1; i <= n; i++) one(name, prefix + String.format("%02d", i) + ".ogg", 0); }

    private void numberedWav(String name, String prefix, int n) { for (int i = 1; i <= n; i++) one(name, prefix + String.format("%02d", i) + ".wav", 0); }

    /** One recording into a bank; maxSeconds > 0 keeps only its start (a hurt grunt from a death cry). */
    private void one(String name, String path, float maxSeconds) {
        if (game == null) { ahead(path, maxSeconds); return; }
        try {
            float[] raw = decode(path, maxSeconds);
            if (raw == null) return;
            float[] w = trimLead(raw);
            if (maxSeconds > 0) fade(w, 0.06f);
            long h = game.engine().createSound(w, 1, RATE);
            if (h != 0) { banks.computeIfAbsent(name, k -> new ArrayList<>()).add(h); loaded++; }
        } catch (IOException | Codecs.Failure e) {
            System.err.println("[sfx] could not load " + path + ": " + e.getMessage());
        }
    }

    /** A per-bank pitch (a sound borrowed from a smaller throat: the lion's growl is a cat's, an octave down). */
    private final Map<String, Float> pitch = new HashMap<>();
    public float pitchOf(String name) { return pitch.getOrDefault(name, 1f); }

    /**
     * A field recording cut into its separate calls: the loud stretches (above a share of the recording's own peak,
     * judged over 20 ms windows), each from a little before it starts to a little after it ends, between a shortest
     * and a longest length, faded at both ends. At most max calls, the loudest first.
     */
    /** In the decode-only pass: one recording decoded on a background thread. */
    private void ahead(String path, float maxSeconds) {
        decodes.add(decoders.submit(() -> {
            try { decode(path, maxSeconds); } catch (IOException | Codecs.Failure e) { System.err.println("[sfx] could not load " + path + ": " + e.getMessage()); }
        }));
    }

    private void calls(String name, String path, int max, float minLen, float maxLen) {
        if (game == null) { ahead(path, 0); return; }
        float[] w;
        try {
            w = decode(path, 0);
            if (w == null) return;
        } catch (IOException | Codecs.Failure e) { System.err.println("[sfx] could not load " + path + ": " + e.getMessage()); return; }
        int win = RATE / 50, nWin = w.length / win;
        if (nWin < 2) return;
        float[] env = new float[nWin];
        float peak = 0;
        for (int i = 0; i < nWin; i++) { double e = 0; for (int k = 0; k < win; k++) { float v = w[i * win + k]; e += v * v; } env[i] = (float) Math.sqrt(e / win); peak = Math.max(peak, env[i]); }
        if (peak <= 1e-4f) return;
        // judged against the recording's loud end (its 95th percentile), not its single loudest instant
        float[] sorted = env.clone();
        java.util.Arrays.sort(sorted);
        float p95 = Math.max(peak * 0.08f, sorted[(int) (sorted.length * 0.95f)]);
        float on = Math.min(peak * 0.5f, p95 * 0.5f), off = on * 0.4f;
        List<int[]> found = new ArrayList<>();
        int start = -1, quiet = 0;
        for (int i = 0; i < nWin; i++) {
            if (start < 0) { if (env[i] >= on) { start = i; quiet = 0; } continue; }
            quiet = env[i] < off ? quiet + 1 : 0;
            boolean tooLong = (i - start) * win > maxLen * RATE;
            if (quiet >= 6 || tooLong || i == nWin - 1) {
                int end = i - (tooLong ? 0 : quiet);
                if ((end - start) * win >= minLen * RATE) found.add(new int[]{start, end});
                start = -1;
            }
        }
        // a short recording of one call (or one too continuous to cut) is used whole
        if (found.isEmpty()) found.add(new int[]{0, nWin});
        // the loudest calls first
        found.sort((x, y) -> Float.compare(loudest(env, y), loudest(env, x)));
        for (int i = 0; i < Math.min(max, found.size()); i++) {
            int a0 = Math.max(0, found.get(i)[0] * win - RATE / 25), a1 = Math.min(w.length, found.get(i)[1] * win + RATE / 8);
            float[] c = java.util.Arrays.copyOfRange(w, a0, a1);
            int fi = Math.min(c.length / 4, RATE / 100);
            for (int k = 0; k < fi; k++) c[k] *= k / (float) fi;
            fade(c, Math.min(0.08f, c.length / (float) RATE / 4));
            // level each call to the same loudness (a far cry in the recording is not a quiet animal)
            float pk = 0; for (float v : c) pk = Math.max(pk, Math.abs(v));
            if (pk > 1e-4f) { float k = 0.8f / pk; for (int j = 0; j < c.length; j++) c[j] *= k; }
            make(name, c);
            loaded++;
        }
    }

    private static float loudest(float[] env, int[] r) { float m = 0; for (int i = r[0]; i < r[1]; i++) m = Math.max(m, env[i]); return m; }

    static float[] syllable(int profile,int k) {
        // Each register has neutral, projected, warm and gravelly delivery.
        int tone=profile/2;
        int length=switch(tone) { case 1 -> 34; case 2 -> 47; case 3 -> 43; default -> 40; };
        float[] pcm=new float[RATE*(length+k*3)/1000];
        double low=0, phase=0, hz=((profile&1)==0?137:207)+k*6;
        hz*=switch(tone) { case 1 -> .94; case 2 -> 1.06; case 3 -> .86; default -> 1; };
        var noise=new java.util.Random(127+k);
        for(int i=0;i<pcm.length;i++) {
            double u=(double)i/(pcm.length-1);
            phase+=2*Math.PI*hz*(1.05-.1*u)/RATE;
            double voiced=Math.sin(phase+.78*Math.sin(phase*2))+.42*Math.sin(phase*(3+k%3))
                    +.23*Math.sin(phase*(6+k%5));
            double burst=(noise.nextDouble()-.5)*Math.exp(-u*25);
            if (tone==1) voiced+=.32*Math.sin(phase*5);
            if (tone==2) voiced=.8*voiced+.24*Math.sin(phase);
            if (tone==3) voiced+=.24*Math.sin(phase*.5)+.13*(noise.nextDouble()-.5);
            low+=(tone==1?.46:tone==2?.22:.32)*(voiced+burst-low);
            pcm[i]=(float)(.43*low*Math.min(1,Math.min(u*8,(1-u)*3)));
        }
        return pcm;
    }

    public void letter(Actor a,SpeechTrack.Beat beat) {
        int tone=Math.floorMod(a.id*17+3,4);
        if(a instanceof rpg.ai.Npc n) {
            if(n.watch()) tone=1;
            else if(n.routine!=null) {
                String post=n.routine.postPlace;
                if("diner".equals(post) || "restaurant".equals(post) || n.routine.schedule==dark.ai.Routine.Schedule.SHOP) tone=2;
                else if(n.routine.schedule==dark.ai.Routine.Schedule.CONSTRUCTION) tone=3;
            }
        }
        int profile=tone*2+(a.look.female?1:0);
        voice("speech."+profile+"."+beat.slice(),a.x,a.y+a.height*.88f,a.z,beat.gain()*(1+.6f*dark.life.Intoxication.loose(a)),beat.pitch());
    }

    /** The same voices, in your ear off a radio instead of out of somebody's mouth. */
    public void radio(SpeechTrack.Beat beat) {
        Long s = pick("speech.3." + beat.slice()); if (s == null) return;
        long v = game.reserve(AstrattoNative.KIND_VOICE);
        game.commands().voicePlay(v, s, AstrattoNative.BUS_UI, 0, beat.gain() * .8f, beat.pitch() * .97f, 0, 0, 0, 0, 0, 0);
        played++;
    }

    private void registerShot(String key, float[] samples) {
        long h = game.engine().createSound(samples, 1, RATE);
        if (h != 0) { banks.computeIfAbsent(key, k -> new ArrayList<>()).add(h); loaded++; }
    }

    /** Remove rumble and lift the body without flattening the leading transient or amplifying room noise. */
    static void weight(float[] w) {
        float dc = 0, body = 0, presence = 0;
        for (int i = 0; i < w.length; i++) {
            dc += .005f * (w[i] - dc);
            float clean = w[i] - dc;
            body += .032f * (clean - body);
            presence += .31f * (clean - presence);
            w[i] = clean + .85f * body + .28f * (clean - presence);
        }
    }

    /**
     * The silence a recording opens with, cut (keeping 5 ms before the sound): several recordings (the 0 A.D. bow
     * releases among them) open with over a second of room tone, so the twang came a second after the arrow left.
     */
    static float[] trimLead(float[] w) {
        float peak = 0;
        for (float v : w) peak = Math.max(peak, Math.abs(v));
        if (peak <= 1e-4f) return w;
        float on = peak * 0.05f;
        int i = 0;
        while (i < w.length && Math.abs(w[i]) < on) i++;
        int from = Math.max(0, i - RATE / 200);
        if (from < RATE / 100) return w;
        float[] out = java.util.Arrays.copyOfRange(w, from, w.length);
        int f = Math.min(out.length, RATE / 200);
        for (int k = 0; k < f; k++) out[k] *= k / (float) f;
        return out;
    }

    private static void fade(float[] w, float seconds) {
        int n = Math.min(w.length, (int) (seconds * RATE));
        for (int i = 0; i < n; i++) w[w.length - 1 - i] *= i / (float) n;
    }

    private void make(String name, float[] wave) {
        if (game == null) return;
        long h = game.engine().createSound(wave, 1, RATE);
        if (h != 0) banks.computeIfAbsent(name, k -> new ArrayList<>()).add(h);
    }

    private void alias(String name, String recorded) { var bank = banks.get(recorded); if (bank != null) banks.put(name, bank); }

    public boolean has(String name) { return banks.containsKey(name); }
    /** (0.4.8) One recording added to a bank by name (a bank built from data: the rain's drops). */
    public void bankFile(String name, String file) { if (game != null) one(name, file, 0); }

    private Long pick(String name) {
        List<Long> b = banks.get(name);
        if (b == null || b.isEmpty()) return null;
        return b.get(rnd.nextInt(b.size()));
    }

    // ------------------------------------------------------------------ playing
    /** A sound in the world, heard from where it happened. */
    public void play(String name, float x, float y, float z, float gain) { play(name, x, y, z, gain, 0.94f + rnd.nextFloat() * 0.12f, 28); }

    /** The ones everybody else shuts up for. Not with a can on. */
    private final java.util.Set<String> guns = new java.util.HashSet<>();
    /** firearms/name_0.wav and up, as many as there are. */
    private void tapes(String bank, String name) { for (int i = 0; i < 12 && Sfx.class.getResource("/sounds/firearms/" + name + "_" + i + ".wav") != null; i++) one(bank, "firearms/" + name + "_" + i + ".wav", 0); if (bank.startsWith("gun.far.")) guns.add(bank); }
    /** Rounds from this one get there before the bang does. */
    public static boolean fast(String gun) { for (var m : FirearmMix.values()) if (gun.startsWith("gun." + m.name)) return m.crack; return false; }
    /** Told every sound asked for, by name (checks listen with it; null in play). */
    public java.util.function.Consumer<String> tap;
    public void play(String name, float x, float y, float z, float gain, float pitch, float range) { voiceOf(name, x, y, z, gain, pitch, range); }
    /** As play, handing back the voice (0: nothing played) so it can be cut short: a gun chokes its own last report. */
    public long voiceOf(String name, float x, float y, float z, float gain, float pitch, float range) {
        if (tap != null) tap.accept(name);
        Long s = pick(name);
        if (s == null) return 0;
        long v = game.reserve(AstrattoNative.KIND_VOICE);
        game.commands().voicePlay(v, s, AstrattoNative.BUS_SFX, AstrattoNative.VOICE_POSITIONAL | AstrattoNative.VOICE_OCCLUDE | AstrattoNative.VOICE_REVERB | (guns.contains(name) ? AstrattoNative.VOICE_LOUD : 0),
                gain, pitch, 0, x, y, z, range, 0);
        played++;
        return v;
    }
    /** Fades a playing voice out over fade seconds (too short clicks; 20-30 ms is a clean cut). */
    public void cut(long voice, float fade) { if (voice != 0) { game.commands().voiceStop(voice, fade); cuts++; } }
    /** Voices cut short (checks). */
    public int cuts;

    /** A voice in the world (the voice bus): a body's cry. */
    public void voice(String name, float x, float y, float z, float gain, float pitch) {
        Long s = pick(name);
        if (s == null) return;
        long v = game.reserve(AstrattoNative.KIND_VOICE);
        game.commands().voicePlay(v, s, AstrattoNative.BUS_VOICE, AstrattoNative.VOICE_POSITIONAL | AstrattoNative.VOICE_OCCLUDE | AstrattoNative.VOICE_REVERB,
                gain, pitch, 0, x, y, z, 32, 0);
        played++;
    }

    /** A person dying: one of the recorded death cries for their sex, from the head, pitched a little for each throat. */
    public void deathCry(Actor a) {
        float pitch = 0.95f + (float) ((a.id * 0x9E3779B97F4A7C15L >>> 40) % 1000) / 1000f * 0.1f;
        voice(HumanVoice.of(a).deathBank, a.x, a.eyeY(), a.z, 1f, pitch);
    }

    /** A person hurt by a real blow: the opening of a death cry, cut short (only when not already crying out). */
    public void hurtCry(Actor a, double now) {
        if (now - a.lastCry < 0.9) return;
        a.lastCry = now;
        float pitch = 0.95f + (float) ((a.id * 0x9E3779B97F4A7C15L >>> 40) % 1000) / 1000f * 0.1f;
        voice(HumanVoice.of(a).hurtBank, a.x, a.eyeY(), a.z, 0.75f, pitch * 1.04f);
    }

    /** (DarkProject) Which interface sound a picked-up stack makes (set by the city: weapon, money, food, illegal); null: the plain pickup. */
    public java.util.function.Function<rpg.item.ItemStack, String> pickupCue;

    /** The sound of the player taking something into their inventory: the cue its kind calls for, or the plain pickup. */
    public void pickup(rpg.item.ItemStack s, float gain) {
        String cue = pickupCue == null || s == null ? null : pickupCue.apply(s);
        ui(cue != null && has("ui." + cue) ? "ui." + cue : "pickup", gain);
    }

    /** An interface sound. */
    /** The last interface sounds asked for, by name (the checks). */
    public final java.util.ArrayDeque<String> recentUi = new java.util.ArrayDeque<>();
    /** Menu actions use the master bank. Diegetic controls keep their own recordings. */
    public void menu(String name,float gain) {
        String cue=switch(name) {
            case "UI_hover" -> "button_hover";
            case "list_hover" -> "list_hover";
            case "UI_select","NewProfileButton","menu_select" -> "select";
            case "UIbutton1","MenuScreenOpen","ContainerOpen","GUI_SWITCH_TAB","menu_tab_switch","open_map","pausemenu_open" -> "sub_menu";
            case "UI_windowclose","pausemenu_close","back","SpellBookCloseA" -> "back";
            case "LogoutProfileButton","cancel" -> "cancel";
            case "UIbutton2","menu_error" -> "error";
            case "UI_Trading_ItemSelect","inventory_moveitem" -> "move_inventory";
            case "place_inventory","click_list" -> name;
            default -> null;
        };
        if(cue!=null && has("ui.master."+cue)) playUi(name,"ui.master."+cue,gain);
        else ui(name,gain);
    }
    /** How many interface sounds have been asked for. */
    public int uiPlayed;
    public void ui(String name, float gain) { playUi(name,name,gain); }
    private void playUi(String event,String name,float gain) {
        uiPlayed++;
        recentUi.addLast(event); while (recentUi.size() > 24) recentUi.removeFirst();
        Long s = pick(name.startsWith("ui.") || banks.containsKey(name) ? name : "ui." + name);
        if (s == null) s = pick(name);
        if (s == null) return;
        long v = game.reserve(AstrattoNative.KIND_VOICE);
        game.commands().voicePlay(v, s, AstrattoNative.BUS_UI, 0, gain, 1, 0, 0, 0, 0, 0, 0);
        played++;
    }


    // ------------------------------------------------------------------ combat: which recording for which blow
    /** The swing of a weapon through the air: a blade's ring, a dagger's flick, a haft's heavier rush; fists swish. */
    public static String swingOf(rpg.item.ItemDef w) {
        if (w == null || w.natural) return "swing";
        return switch (w.family) {
            case SWORD, SCIMITAR, LONGSWORD -> "swing.blade";
            case DAGGER -> "swing.dagger";
            case AXE, MACE, WARHAMMER, HALBERD, SPEAR, PICKAXE, TOOL -> "swing.heavy";
            default -> "swing";
        };
    }

    /** A blow landing on a body: a cut or a stab sounds of flesh opening, a blunt one of a body struck; fists are punches. */
    public static String hitOf(rpg.item.ItemDef.DamageType type, boolean bare, boolean heavy) {
        if (bare) return heavy ? "heavyhit" : "hit";
        return type == rpg.item.ItemDef.DamageType.BLUNT ? "hit.blunt" : "hit.blade";
    }

    /** A blow stopped by a guard: on a shield, wood or metal by what it is made of; on a blade, steel on steel. */
    public static String blockOf(rpg.item.ItemDef guard) {
        if (guard == null) return "block";
        if (guard.family == rpg.item.ItemDef.Family.SHIELD) return guard.id.startsWith("wooden") || guard.id.startsWith("stone") ? "shield.wood" : "shield.metal";
        return "block";
    }

    /** An arrow, bolt or thrown weapon striking the world: into wood, earth, or glancing off stone and metal. */
    public static String arrowOn(int block) {
        return switch (surface(block)) { case "wood" -> "arrow.wood"; case "earth", "grass", "cloth" -> "arrow.earth"; default -> "arrow.stone"; };
    }

    /** The ambience bed, looped on the ambience bus (once); its level is the soundscape's (ambienceLevel). */
    public void ambience(String file, float gain) {
        if (ambience != 0) return;
        one("ambience", file, 0);
        Long s = pick("ambience");
        if (s == null) return;
        ambience = game.reserve(AstrattoNative.KIND_VOICE);
        // (0.4.8, gamefixes: outside not muffled when inside) the open air's bed: the mixer dulls it through the walls
        game.commands().voicePlay(ambience, s, AstrattoNative.BUS_AMBIENCE, AstrattoNative.VOICE_LOOP | AstrattoNative.VOICE_OUTDOOR, gain, 1, 0, 0, 0, 0, 0, 0);
    }

    /** (0.4.2) The ambience bed's level now (sent only when it moves). */
    public void ambienceLevel(float gain) {
        if (ambience == 0 || Math.abs(gain - ambienceSent) < 0.004f) return;
        ambienceSent = gain;
        game.commands().voiceSet(ambience, AstrattoNative.SET_GAIN, gain, 1, 0, 0, 0, 0, 0);
    }
    private float ambienceSent = -1;

    /**
     * (0.4.7) A looped bed of its own on the ambience bus (a weather's: the rain, the wind), started silent; its level is
     * set with {@link #loopLevel}. The file is loaded the first time it is asked for. 0 if it could not be.
     */
    public long loop(String name, String file) { return loop(name, file, true); }
    /** (0.4.8) A looped bed; an outdoor one (the weather's) is muffled by the mixer while the listener is indoors. */
    public long loop(String name, String file, boolean outdoor) {
        if (game == null) return 0;
        if (!banks.containsKey(name)) one(name, file, 0);
        Long s = pick(name);
        if (s == null) return 0;
        long v = game.reserve(AstrattoNative.KIND_VOICE);
        game.commands().voicePlay(v, s, AstrattoNative.BUS_AMBIENCE, AstrattoNative.VOICE_LOOP | (outdoor ? AstrattoNative.VOICE_OUTDOOR : 0), 0, 1, 0, 0, 0, 0, 0, 0);
        return v;
    }
    /**
     * A music track decoded off the main thread (started early, so it's ready when it's wanted). Kept whole and with its
     * lead: a beat grid counts from the file's first sample, and trimming the silence would knock every cut off the beat.
     */
    public static java.util.concurrent.CompletableFuture<float[]> prepareMusic(String path) { return prepareMusic(path, 0); }
    public static java.util.concurrent.CompletableFuture<float[]> prepareMusic(String path, double cueSeconds) {
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                float[] pcm = decode(path, 0);
                int cue = (int)Math.round(cueSeconds * RATE);
                return pcm == null || cue <= 0 || cue >= pcm.length ? pcm : java.util.Arrays.copyOfRange(pcm, cue, pcm.length);
            }
            catch (IOException | Codecs.Failure e) { System.err.println("[sfx] could not load music " + path + ": " + e.getMessage()); return null; }
        });
    }
    /** Starts a decoded track looping on the music bus, fading in over fadeIn seconds. 0 if it couldn't. */
    public static long music(Game game, float[] pcm, float gain, float fadeIn) {
        if (game == null || pcm == null || pcm.length == 0) return 0;
        long h = game.engine().createSound(pcm, 1, RATE);
        if (h == 0) return 0;
        long v = game.reserve(AstrattoNative.KIND_VOICE);
        game.commands().voicePlay(v, h, AstrattoNative.BUS_MUSIC, AstrattoNative.VOICE_LOOP, gain, 1, 0, 0, 0, 0, 0, fadeIn);
        return v;
    }
    /** Fades a music voice out and stops it. */
    public static void stopMusic(Game game, long voice, float fade) { if (game != null && voice != 0) game.commands().voiceStop(voice, fade); }
    /** (0.4.7) A looped bed's level now. */
    public void loopLevel(long voice, float gain) { if (voice != 0) game.commands().voiceSet(voice, AstrattoNative.SET_GAIN, gain, 1, 0, 0, 0, 0, 0); }

    /**
     * A footfall: what it sounds like depends on what the foot came down on, and how hard (0..1). (0.4.6, gamefixes: foley
     * to match every material) each kind of ground its own layered sound from the data - gravel the stone and the earth
     * together, mud a squelch under the earth, a board's knock, a shod hoof's ring on the cobbles - with a splash laid over
     * a step in shallow water and the crunch of settled snow over open ground; quieter than before.
     */
    public void footstep(Actor a, float force) {
        int below = a.y > 0 ? blockBelow(a) : 0;
        boolean hooves = a instanceof rpg.animal.Animal an && (an.species == rpg.animal.Species.HORSE);
        String surface = surface(below);
        java.util.Map<String, Object> fs = FOOTSTEPS;
        java.util.Map<String, Object> who = obj(fs, hooves ? "hooves" : "feet");
        float base = num(who, "gain", 0.09f) + num(who, "force", 0.17f) * force, range = num(who, "range", 15) + 8 * force, tone = num(who, "pitch", 1f);
        float pitch = (0.92f + rnd.nextFloat() * 0.16f) * tone;
        Object layers = hooves && obj(fs, "hoofSurfaces").containsKey(surface) ? obj(fs, "hoofSurfaces").get(surface) : obj(fs, "surfaces").get(surface);
        if (!(layers instanceof java.util.List<?> l) || l.isEmpty()) { play("step." + surface, a.x, a.y + 0.05f, a.z, base, pitch, range); return; }
        for (Object o : l) if (o instanceof java.util.Map<?, ?> m) layer(m, a, base, pitch, range);
        if (wading.test(a)) layer(obj(fs, "wading"), a, base, pitch, range);
        else if (snowy.test(a) && !surface.equals("snow")) layer(obj(fs, "snowCover"), a, base, pitch, range);
    }
    private void layer(java.util.Map<?, ?> m, Actor a, float base, float pitch, float range) {
        Object bank = m.get("bank");
        if (!(bank instanceof String b)) return;
        float gain = base * (m.get("gain") instanceof Number n ? n.floatValue() : 1), p = pitch * (m.get("pitch") instanceof Number n ? n.floatValue() : 1);
        play(b, a.x, a.y + 0.05f, a.z, gain, p, range);
    }
    /** Whether an actor's feet are in water up to the shins, and whether it walks on open ground the snow lies on (the game's). */
    public java.util.function.Predicate<Actor> wading = a -> false, snowy = a -> false;
    /** (0.4.6) The footfalls' data (audio.json "footsteps"); (0.4.7) the animals' calls ("voices"). */
    private static final java.util.Map<String, Object> FOOTSTEPS = readSection("footsteps"), VOICES = readSection("voices");
    @SuppressWarnings("unchecked")
    private static java.util.Map<String, Object> readSection(String key) {
        try (var in = Sfx.class.getResourceAsStream("/data/audio.json")) {
            if (in == null) return java.util.Map.of();
            var m = astratto.util.Json.parseObject(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            return m.get(key) instanceof java.util.Map<?, ?> f ? (java.util.Map<String, Object>) f : java.util.Map.of();
        } catch (Exception e) { return java.util.Map.of(); }
    }
    /** (0.4.7) An animal call's {volume, reach, gap} (audio.json "voices", else its "_default"). */
    public static float[] voice(String key) {
        java.util.Map<String, Object> v = obj(VOICES, key), d = obj(VOICES, "_default");
        return new float[]{num(v, "volume", num(d, "volume", 0.6f)), num(v, "reach", num(d, "reach", 26)), num(v, "gap", num(d, "gap", 6))};
    }
    @SuppressWarnings("unchecked")
    private static java.util.Map<String, Object> obj(java.util.Map<?, ?> m, String k) { return m.get(k) instanceof java.util.Map<?, ?> v ? (java.util.Map<String, Object>) v : java.util.Map.of(); }
    private static float num(java.util.Map<?, ?> m, String k, float d) { return m.get(k) instanceof Number n ? n.floatValue() : d; }

    /** What an actor stands on (the game hands this over: the voxel world is not this class's). */
    public java.util.function.ToIntFunction<Actor> ground = a -> 0;
    private int blockBelow(Actor a) { return ground.applyAsInt(a); }

    /** The family of sound a block makes underfoot: its material's (Blocks.material). */
    public static String surface(int block) {
        if (block == Blocks.GRASS || block == Blocks.HEATH || block == Blocks.DRY_GRASS) return "grass";
        if (block == Blocks.MUD || block == Blocks.CLAY) return "mud";
        if (block == Blocks.GRAVEL) return "gravel";
        if (block == Blocks.ICE) return "ice";
        if (Blocks.isLeaves(block)) return "leaves";
        return switch (Blocks.material(block)) {
            case FOLIAGE -> "leaves";
            case STRAW -> "straw";
            case EARTH -> "earth";
            case SAND -> "sand";
            case WOOD -> "wood";
            case CLOTH -> "cloth";
            case METAL -> "metal";
            case GLASS -> "glass";
            case COAL -> "coal";
            case ICE -> "ice";
            case WATER -> "water";
            default -> "stone";
        };
    }

}
