package dark.story;

import astratto.bridge.AstrattoNative;
import astratto.script.Servello;
import astratto.script.Servello.Answer;
import dark.City;
import dark.Data;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.item.*;

/**
 * Hoodie: everything written in AstrattoSkript gets played from here. main.ask comes from src/main/missions, through KMPYLR,
 * every time you compile. The numbers from 0100 up are ours: name and number in missions/commands.json, what it does in here,
 * in {@link Stage} (sets, cast, camera, talking), in {@link Hired} (people and their orders) or in {@link Words} (what's on the screen).
 * Miss one out and the game says so when it loads, not halfway through somebody's mission.
 */
public final class Story {
    /** Something on the radar for a mission: a spot, or somebody to keep up with. */
    private static final class Blip { String icon; float x, z; long on; int show = 3; }
    private record Pickup(long item) {}
    private record Box(int script, float x0, float z0, float x1, float z1) { boolean has(float x, float z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1; } }

    private final Rpg g; private final City city; public final Stage stage; final Words words; final Hired hired;
    private final Map<Integer, Servello.Command> commands = new HashMap<>(); private final Map<Integer, String> names = new HashMap<>(); private final Set<String> told = new HashSet<>();
    private Servello vm; private int scene; private float owed; private boolean finishing;
    /** What the last script told you to do, and what's gone wrong so far. */
    public String objective = ""; public final List<String> faults = new ArrayList<>(); public final List<String> log = new ArrayList<>();
    // everything a script's got a number for. 1 is always the player
    private final Map<Integer, Object> held = new LinkedHashMap<>(); private int next = 2;
    /** What a script switched and has to switch back. If it falls over halfway, it gets switched back for it. */
    private final Map<String, Integer> owes = new LinkedHashMap<>();
    private boolean control = true, seen = true, ignored; private int most = 9; private float crowd = 1, speed = 1; private final List<Box> empty = new ArrayList<>(); private double emptied = -99;

    public Story(Rpg g, City city) {
        this.g = g; this.city = city; stage = new Stage(g, city); words = new Words(g, this); hired = new Hired(g, city, this); stage.who = this::actor; stage.number = this::number;
        var does = new HashMap<String, Servello.Command>(); stage.teach(does); hired.teach(does); teach(does);
        try (var in = Story.class.getResourceAsStream("/data/commands.json"); var ask = Story.class.getResourceAsStream("/data/main.ask")) {
            var table = astratto.util.Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            for (String name : table.keySet()) {
                if (name.startsWith("_")) continue; var d = Data.obj(table, name); int code = Integer.parseInt((String) d.get("code"), 16); var how = does.remove(name); names.put(code, name);
                if (how == null && d.get("later") instanceof String what) how = missing(name, what, Boolean.TRUE.equals(d.get("cond")));
                if (how == null) throw new IllegalStateException("missions/commands.json has " + name + " and nobody's written it"); commands.put(code, how);
            }
            if (!does.isEmpty()) throw new IllegalStateException("not in missions/commands.json: " + new TreeSet<>(does.keySet()));
            if (AstrattoNative.hasScripts()) { vm = new Servello(ask.readAllBytes()); start(); } else System.out.println("[Story] this engine can't run scripts, no missions and no intro");
        } catch (IOException e) { throw new IllegalStateException("the scripts wouldn't load: " + e.getMessage(), e); }
    }
    /** A mission can ask for something Paradiso hasn't got, a car, a train. It says so once, answers no, and the mission goes on. */
    private Servello.Command missing(String name, String what, boolean asks) {
        return c -> { if (told.add(name)) System.out.println("[Story] " + name + ": the game has no " + what + " yet"); for (int i = 0; i < c.args().length; i++) if (c.args()[i] == null) c.give(i, 0); return asks ? Answer.NO : Answer.YES; };
    }
    private void start() { for (String n : List.of("player1", "scplayer")) if (vm.has(n)) vm.set(n, 1); }

    // ------------------------------------------------------------------ numbers
    Actor actor(int n) { return n == 1 ? g.player : held.get(n) instanceof Long id ? g.actor(id) : null; }
    int number(Actor a) { if (a == g.player) return 1; for (var e : held.entrySet()) if (e.getValue() instanceof Long id && id == a.id) return e.getKey(); return hold(a.id); }
    void forget(int n) { held.remove(n); }
    private int hold(Object o) { held.put(next, o); return next++; }
    private <T> T held(Servello.Call c, int i, Class<T> k) { Object o = held.get(c.whole(i)); return k.isInstance(o) ? k.cast(o) : null; }
    private void owe(Servello.Call c, String what, boolean yes) { if (yes) owes.put(what, c.script()); else owes.remove(what); }

    // ------------------------------------------------------------------ what a script can say
    private void teach(Map<String, Servello.Command> does) {
        // there's nothing to wait for: the world and everybody's clothes are already in
        for (String s : List.of("SWITCH_STREAMING", "LOAD_SPECIAL_MODEL", "REQUEST_MODEL", "MARK_MODEL_AS_NO_LONGER_NEEDED", "LOAD_ALL_MODELS_NOW", "LOAD_SCENE", "LOAD_SCENE_IN_DIRECTION", "LOAD_MISSION_TEXT", "REMOVE_ANIMATION", "HAS_MODEL_LOADED", "HAS_ANIMATION_LOADED", "REQUEST_ANIMATION", "SET_GANG_WARS_ACTIVE")) does.put(s, c -> Answer.YES);
        // the player
        does.put("SET_PLAYER_CONTROL", c -> { control = c.yes(1); owe(c, "control", !control); return Answer.YES; });
        does.put("SET_PLAYER_VISIBLE", c -> { seen = c.yes(1); owe(c, "seen", !seen); return Answer.YES; });
        for (String s : List.of("SET_EVERYONE_IGNORE_PLAYER", "SET_POLICE_IGNORE_PLAYER")) does.put(s, c -> { ignored = c.yes(1); owe(c, "ignored", ignored); return Answer.YES; });
        does.put("MAKE_PLAYER_SAFE_FOR_CUTSCENE", c -> { control = false; ignored = true; owe(c, "control", true); owe(c, "ignored", true); return Answer.YES; });
        does.put("ADD_SCORE", c -> { int n = c.whole(1); if (n > 0) { var o = city.money.pay("civ:errands", city.me, n, dark.econ.Money.Route.POCKET, "a job done", city.ledger.newEvent(), true); if (o.ok()) city.notices.money("+$" + o.moved()); } return Answer.YES; });
        does.put("UNDRESS_CHAR", c -> { Actor a = hired.who(c, 0); String look = c.text(1); if (a == g.player) for (String s : List.of("outer", "top", "legs", "shoes", "hat", "eyes", "mask")) city.wardrobe.remove(s); else if (a instanceof Npc n) stage.dress(n, look); return Answer.YES; });
        does.put("DRESS_CHAR", c -> Answer.YES);
        does.put("IS_PLAYER_WEARING", c -> Answer.of(city.wardrobe.garments.stream().anyMatch(x -> x.worn && x.sku.equalsIgnoreCase(c.text(1)))));
        // the law
        does.put("CLEAR_WANTED_LEVEL", c -> { city.enforcement.devWanted(0); return Answer.YES; }); does.put("ALTER_WANTED_LEVEL", c -> { city.enforcement.devWanted(Math.min(most, c.whole(1))); return Answer.YES; });
        does.put("ALTER_WANTED_LEVEL_NO_DROP", c -> { if (city.enforcement.stars() < c.whole(1)) city.enforcement.devWanted(Math.min(most, c.whole(1))); return Answer.YES; });
        does.put("SET_MAX_WANTED_LEVEL", c -> { most = c.whole(0); return Answer.YES; }); does.put("IS_WANTED_LEVEL_GREATER", c -> Answer.of(city.enforcement.stars() > c.whole(1)));
        does.put("GET_RANDOM_COP_IN_AREA", c -> { Npc best = null; for (Npc n : g.npcs) if (n.loaded && n.alive && n.watch() && in(n, c.number(0), c.number(1), c.number(3), c.number(4)) && (best == null || n.distTo(g.player) < best.distTo(g.player))) best = n; c.give(9, best == null ? -1 : number(best)); return Answer.YES; });
        // the world
        does.put("SET_TIME_OF_DAY", c -> { double now = g.state.hourOfDay() * 60, want = c.whole(0) * 60 + c.whole(1); g.advanceTime(((want - now) % 1440 + 1440) % 1440, "a mission needed it to be then"); return Answer.YES; });
        does.put("FORCE_WEATHER_NOW", c -> { String w = switch (c.whole(0)) { case 0 -> "Sunny"; case 1 -> "Clouds"; case 2 -> "Rain"; case 3 -> "Thunderstorm"; case 4 -> "Dense Fog"; default -> throw new IllegalStateException("there's no weather " + c.whole(0)); }; g.weatherSystem.force(w, g.player.x, g.player.z, 48); owe(c, "weather", true); return Answer.YES; });
        does.put("RELEASE_WEATHER", c -> { weather(); owes.remove("weather"); return Answer.YES; });
        does.put("SET_PED_DENSITY_MULTIPLIER", c -> { crowd = c.number(0); owe(c, "crowd", crowd != 1); emptied = g.time; return Answer.YES; });
        does.put("SET_TIME_SCALE", c -> { speed = Math.clamp(c.number(0), .1f, 1); owe(c, "speed", speed != 1); return Answer.YES; });
        does.put("SHAKE_CAM", c -> { if (g.fx != null) g.fx.shake = Math.max(g.fx.shake, Math.min(1.4f, c.number(0) / 100)); return Answer.YES; });
        for (String s : List.of("ADD_EXPLOSION", "ADD_EXPLOSION_VARIABLE_SHAKE")) does.put(s, c -> { city.explosives.detonate(0, Items.find("grenade"), c.number(0), Stage.high(c.number(0), c.number(1), c.number(2)) + .1f, c.number(1)); return Answer.YES; });
        does.put("SET_ZONE_GANG_STRENGTH", c -> Answer.YES);
        // the radar
        does.put("ADD_BLIP_FOR_COORD", c -> { c.give(3, blip("", c.number(0), c.number(1), 0)); return Answer.YES; }); does.put("ADD_BLIP_FOR_CHAR", c -> { c.give(1, blip("", 0, 0, hired.who(c, 0).id)); return Answer.YES; });
        for (String s : List.of("ADD_SPRITE_BLIP_FOR_CONTACT_POINT", "ADD_SHORT_RANGE_SPRITE_BLIP_FOR_COORD", "ADD_SHORT_RANGE_SPRITE_BLIP_FOR_CONTACT_POINT")) does.put(s, c -> { c.give(4, blip(c.text(3), c.number(0), c.number(1), 0)); return Answer.YES; });
        does.put("ADD_BLIP_FOR_PICKUP", c -> { var p = held(c, 0, Pickup.class); var o = p == null ? null : g.objects.get(p.item); c.give(1, o == null ? 0 : blip("", o.x, o.z, 0)); return Answer.YES; });
        does.put("REMOVE_BLIP", c -> { if (held.get(c.whole(0)) instanceof Blip) held.remove(c.whole(0)); return Answer.YES; }); does.put("DOES_BLIP_EXIST", c -> Answer.of(held(c, 0, Blip.class) != null));
        does.put("CHANGE_BLIP_DISPLAY", c -> { var b = held(c, 0, Blip.class); if (b != null) b.show = switch (c.text(1)) { case "NEITHER" -> 0; case "MARKER_ONLY" -> 1; case "BLIP_ONLY" -> 2; default -> 3; }; return Answer.YES; }); does.put("SET_BLIP_AS_FRIENDLY", c -> Answer.YES);
        // things to pick up
        for (String s : List.of("CREATE_PICKUP", "CREATE_PICKUP_WITH_AMMO")) does.put(s, c -> { int at = c.args().length - 4; ItemDef d = Items.find(c.text(0).toLowerCase(Locale.ROOT)); if (d == null) throw new IllegalStateException("nothing to pick up called " + c.text(0)); var st = new ItemStack(d, 1); var gun = dark.item.CityItems.GUNS.get(d.id); if (gun != null) { st.charges = gun.magazine(); st.origin = g.state.newEntityId(); } g.state.mint(d, 1); c.give(c.args().length - 1, hold(new Pickup(g.objects.drop(st, c.number(at), Stage.high(c.number(at), c.number(at + 1), c.number(at + 2)) + .3f, c.number(at + 1)).id))); return Answer.YES; });
        does.put("HAS_PICKUP_BEEN_COLLECTED", c -> { var p = held(c, 0, Pickup.class); return Answer.of(p != null && g.objects.get(p.item) == null); });
        does.put("REMOVE_PICKUP", c -> { var p = held(c, 0, Pickup.class); if (p != null && g.objects.get(p.item) instanceof rpg.objects.GroundItem o) { g.state.burn(o.stack.def, o.stack.amount); o.removed = true; } held.remove(c.whole(0)); return Answer.YES; });
        // the screen
        does.put("PRINT_NOW", c -> print(c, false, 0)); does.put("PRINT", c -> print(c, true, 0)); does.put("PRINT_WITH_NUMBER_NOW", c -> print(c, false, 1)); does.put("PRINT_BIG", c -> { if (!stage.hurry()) words.big(Words.plain(c.text(0)), Stage.ms(c, 1)); return Answer.YES; }); does.put("PRINT_WITH_NUMBER_BIG", c -> { if (!stage.hurry()) words.big(Words.with(c.text(0), c.args()[1]), Stage.ms(c, 2)); return Answer.YES; });
        does.put("PRINT_HELP", c -> { if (!stage.hurry()) words.tip(Words.plain(c.text(0))); return Answer.YES; }); does.put("CLEAR_HELP", c -> { words.tip(null); return Answer.YES; }); does.put("CLEAR_PRINTS", c -> { words.clear(); return Answer.YES; }); does.put("CLEAR_THIS_PRINT", c -> { words.drop(Words.plain(c.text(0))); return Answer.YES; });
        does.put("SET_OBJECTIVE", c -> { objective = Words.plain(c.text(0)); if (!objective.isEmpty()) g.chat.add(objective, rpg.Chat.Kind.GAME); return Answer.YES; });
        does.put("DISPLAY_ONSCREEN_COUNTER_WITH_STRING", c -> { words.watch(c.text(0), c.text(1), Words.plain(c.text(2))); return Answer.YES; }); does.put("DISPLAY_ONSCREEN_TIMER_WITH_STRING", c -> { words.watch(c.text(0), c.text(1), Words.plain(c.text(2))); return Answer.YES; });
        for (String s : List.of("CLEAR_ONSCREEN_COUNTER", "CLEAR_ONSCREEN_TIMER")) does.put(s, c -> { words.unwatch(c.text(0)); return Answer.YES; }); does.put("SET_TIMER_BEEP_COUNTDOWN_TIME", c -> { words.beep(c.text(0), c.whole(1)); return Answer.YES; });
        // keeping score
        does.put("REGISTER_MISSION_GIVEN", c -> Answer.YES); does.put("REGISTER_MISSION_PASSED", c -> { city.flags.raise("mission passed: " + Words.plain(c.text(0)), g.state.minutes); return Answer.YES; }); does.put("PLAYER_MADE_PROGRESS", c -> Answer.YES); does.put("PLAY_MISSION_PASSED_TUNE", c -> { g.sfx.ui("ui.gui_switch", .9f); return Answer.YES; });
        // where people are
        does.put("IS_PLAYER_IN_AREA_2D", c -> Answer.of(in(hired.who(c, 0), c.number(1), c.number(2), c.number(3), c.number(4)))); does.put("IS_CHAR_IN_AREA_2D", does.get("IS_PLAYER_IN_AREA_2D"));
        does.put("IS_PLAYER_IN_AREA_3D", c -> { Actor a = hired.who(c, 0); return Answer.of(in(a, c.number(1), c.number(2), c.number(4), c.number(5)) && a.y >= Math.min(c.number(3), c.number(6)) - .5f && a.y <= Math.max(c.number(3), c.number(6)) + .5f); }); does.put("IS_CHAR_IN_AREA_3D", does.get("IS_PLAYER_IN_AREA_3D"));
        for (String s : List.of("LOCATE_PLAYER_ANY_MEANS_3D", "LOCATE_PLAYER_ON_FOOT_3D", "LOCATE_CHAR_ANY_MEANS_3D")) does.put(s, c -> near(c, false, true)); does.put("LOCATE_STOPPED_PLAYER_ON_FOOT_3D", c -> near(c, true, true));
        for (String s : List.of("LOCATE_CHAR_ON_FOOT_2D", "LOCATE_CHAR_ANY_MEANS_2D")) does.put(s, c -> near(c, false, false)); does.put("LOCATE_STOPPED_CHAR_ON_FOOT_2D", c -> near(c, true, false));
        for (String s : List.of("LOCATE_PLAYER_ANY_MEANS_CHAR_3D", "LOCATE_CHAR_ANY_MEANS_CHAR_3D")) does.put(s, c -> { Actor a = hired.who(c, 0), b = hired.who(c, 1); return Answer.of(Math.abs(a.x - b.x) <= c.number(2) && Math.abs(a.z - b.z) <= c.number(3) && Math.abs(a.y - b.y) <= c.number(4)); }); does.put("LOCATE_CHAR_ANY_MEANS_CHAR_2D", c -> { Actor a = hired.who(c, 0), b = hired.who(c, 1); return Answer.of(Math.abs(a.x - b.x) <= c.number(2) && Math.abs(a.z - b.z) <= c.number(3)); });
        does.put("IS_POINT_ON_SCREEN", c -> Answer.of(onScreen(c.number(0), Stage.high(c.number(0), c.number(1), c.number(2)) + 1, c.number(1)))); does.put("IS_CHAR_ON_SCREEN", c -> { Actor a = hired.who(c, 0); return Answer.of(onScreen(a.x, a.y + 1, a.z)); });
        does.put("IS_AREA_OCCUPIED", c -> { if (c.yes(8)) for (Actor a : g.actors()) if (a.alive && in(a, c.number(0), c.number(1), c.number(3), c.number(4))) return Answer.YES; return Answer.NO; });
        // sums
        does.put("SIN", c -> { c.give(1, (float) Math.sin(Math.toRadians(c.number(0)))); return Answer.YES; }); does.put("COS", c -> { c.give(1, (float) Math.cos(Math.toRadians(c.number(0)))); return Answer.YES; });
        does.put("GENERATE_RANDOM_FLOAT_IN_RANGE", c -> { c.give(2, c.number(0) + (c.number(1) - c.number(0)) * (float) Math.random()); return Answer.YES; }); does.put("GET_DISTANCE_BETWEEN_COORDS_2D", c -> { c.give(4, (float) Math.hypot(c.number(0) - c.number(2), c.number(1) - c.number(3))); return Answer.YES; }); does.put("SAVE_INT_TO_DEBUG_FILE", c -> { System.out.println("[Story] a script says " + c.whole(0)); return Answer.YES; });
    }
    private Answer print(Servello.Call c, boolean waits, int numbers) { if (stage.hurry()) return Answer.YES; words.print(numbers == 0 ? Words.plain(c.text(0)) : Words.with(c.text(0), c.args()[1]), Stage.ms(c, 1 + numbers), waits); return Answer.YES; }
    private static boolean in(Actor a, float x0, float z0, float x1, float z1) { return a.x >= Math.min(x0, x1) && a.x <= Math.max(x0, x1) && a.z >= Math.min(z0, z1) && a.z <= Math.max(z0, z1); }
    /** x y [z], then how far off is still there, then whether there's something in the street to walk into. */
    private Answer near(Servello.Call c, boolean stopped, boolean high) {
        Actor a = hired.who(c, 0); int r = high ? 4 : 3; float x = c.number(1), z = c.number(2), y = high ? Stage.high(x, z, c.number(3)) : rpg.world.Ground.at(x, z); if (c.yes(c.args().length - 1)) ring(x, y, z, Math.max(.6f, c.number(r)));
        return Answer.of(Math.abs(a.x - x) <= c.number(r) && Math.abs(a.z - z) <= c.number(r + 1) && (!high || Math.abs(a.y - y) <= Math.max(1, c.number(r + 2))) && (!stopped || Math.hypot(a.vx, a.vz) < .25));
    }
    /** A ring of light on the ground, so you know where they want you. */
    private void ring(float x, float y, float z, float r) { if (g.fx == null || Math.hypot(g.player.x - x, g.player.z - z) > 60) return; r = Math.min(r, 2); for (int i = 0; i < 3; i++) { double q = g.time * 2.4 + i * Math.PI * 2 / 3; g.fx.trail(x + (float) Math.cos(q) * r, y + .15f + .5f * (float) (.5 + .5 * Math.sin(q * 1.7)), z + (float) Math.sin(q) * r, 1, .8f, .25f); } }
    private boolean onScreen(float x, float y, float z) { var k = g.controller; float[] r = g.reviewCam; float ex = r != null ? r[0] : k.cx, ey = r != null ? r[1] : k.cy, ez = r != null ? r[2] : k.cz, fx = r != null ? r[3] - r[0] : k.fx, fy = r != null ? r[4] - r[1] : k.fy, fz = r != null ? r[5] - r[2] : k.fz, l = (float) Math.sqrt(fx * fx + fy * fy + fz * fz), dx = x - ex, dy = y - ey, dz = z - ez, d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz); return d < 90 && (dx * fx + dy * fy + dz * fz) / Math.max(.01f, d * l) > .72f && g.vox.sight(ex, ey, ez, x, y, z); }
    private int blip(String icon, float x, float z, long on) { var b = new Blip(); b.icon = icon.isEmpty() ? "" : "radar_" + icon.toLowerCase(Locale.ROOT).replaceFirst("^radar_(sprite_)?", ""); b.x = x; b.z = z; b.on = on; return hold(b); }
    /** Every spot a mission's marked: x and z. The radar puts its own dot there. */
    public List<float[]> marks() { var l = new ArrayList<float[]>(); for (Object o : held.values()) if (o instanceof Blip b && b.show >= 2) { Actor a = b.on == 0 ? null : g.actor(b.on); if (b.on != 0 && (a == null || !a.alive)) continue; l.add(new float[]{a == null ? b.x : a.x, a == null ? b.z : a.z}); } return l; }
    private void weather() { g.weatherSystem.cycles.values().forEach(c -> c.until = Math.min(c.until, g.state.minutes)); }

    // ------------------------------------------------------------------ what the rest of the game asks
    public boolean ready() { return vm != null; }
    /** A scene's got the camera and the player. */
    public boolean playing() { return stage.on() && !stage.editing(); }
    /** Whoever a scene's moving about: nobody else thinks for them. */
    public boolean directs(Actor a) { return stage.on() && stage.has(a) || a == g.player && !control; }
    /** Nobody bothers the player, police or anybody. */
    public boolean ignored() { return ignored; }
    public boolean invisible() { return !seen; }
    public float speed() { return speed; }
    /** Bullets, fire, explosions, bumps, fists: whether a mission said this one doesn't feel it. */
    public boolean proof(Actor v, Actor by, int kind) { return hired.proof(v, by, kind); }
    /** Somewhere a mission wants clear. The town's people go on with their day, they just aren't in the shot. */
    public boolean keepsOut(Npc n) {
        if (n.staged || hired.ours(n) || n.companionOf != 0) return false; for (Box b : empty) if (b.has(n.x, n.z)) return true;
        if (crowd < 1 && Math.floorMod(n.id * 2654435761L, 100) >= crowd * 100) return true;
        return g.time - emptied < 25 && !n.loaded && n.distTo(g.player) < 45 && onScreen(n.x, n.y + 1, n.z);   // nobody pops up in front of you the second it's over
    }
    void empty(int script, float x0, float z0, float x1, float z1) { if (stage.on()) { empty.add(new Box(script, x0, z0, x1, z1)); owes.put("empty", script); } for (Npc n : List.copyOf(g.npcs)) if (n.loaded && n.x >= x0 && n.x <= x1 && n.z >= z0 && n.z <= z1 && keepsOut(n)) { n.duty = null; g.ai.unload(n); } emptied = g.time; }

    /** Starts a script at its label. A scene takes the picture straight away, so you never see the town for a frame first. */
    public boolean play(String label) {
        if (vm == null || stage.on()) return false;
        try { scene = vm.start(label); } catch (IllegalStateException e) { fault(e.getMessage()); return false; }
        stage.begin(); return true;
    }
    /** Starts one that's not a scene, next to whatever's running. */
    public int run(String label) { return vm == null ? 0 : vm.start(label); }
    public Number get(String name) { return vm.get(name); }
    public void set(String name, Number n) { vm.set(name, n); }

    /** Seen it. The script runs to its own end without showing you, so you wind up where it leaves you and it gets to clean up after itself. */
    public void skip() {
        if (!playing() || finishing) return; stage.skip(); words.clear(); finishing = true;
        try { for (int i = 0; i < 400 && stage.on(); i++) { tick(i < 40 ? 1 : 500); } } finally { finishing = false; }
        if (stage.on()) { fault("the scene didn't finish after a skip"); if (vm != null && scene != 0) vm.stop(scene); settle(scene, true); } scene = 0;
    }
    /** The player died, or got booked. Missions drop what they're doing and go to clean up. */
    public void interrupted() { if (vm != null && vm.interrupt() > 0) words.clear(); }

    private boolean out = false;
    public void update(float dt) {
        if (vm == null) return; boolean down = !g.player.alive || g.law.inCustody(g.player); if (down && !out) interrupted(); out = down;
        stage.update(dt); hired.update(dt); if (!control && !stage.on() && g.player.body != 0) g.game.commands().moverInput(g.player.body, 0, 0, 0, 0, 60, 0);
        if (most < 6 && city.enforcement.stars() > most) city.enforcement.devWanted(most);
        for (Npc n : List.copyOf(g.npcs)) if ((!empty.isEmpty() || crowd < 1) && n.loaded && keepsOut(n)) { n.duty = null; g.ai.unload(n); }
        owed += dt * 1000; int ms = (int) owed; if (ms < 1) return; owed -= ms; words.update(ms); tick(ms);
    }
    private void tick(int ms) { try { vm.tick(ms, commands, this::news); } catch (RuntimeException e) { fault(e.toString()); if (stage.on()) { if (scene != 0) vm.stop(scene); settle(scene, true); } } }
    private void news(Servello.News n) {
        if (n.what() == Servello.What.FAULT) fault(n.text()); else { log.add(n.what() + " " + n.text()); if (log.size() > 40) log.removeFirst(); }
        if (n.what() != Servello.What.BEGAN) settle(n.script(), n.what() == Servello.What.FAULT);
    }
    /** A script's gone. Whatever it switched off and never got back to goes back on. */
    private void settle(int script, boolean broke) {
        if (script == scene || broke && scene == 0) { if (playing()) stage.end(); scene = 0; }
        for (var i = owes.entrySet().iterator(); i.hasNext(); ) { var e = i.next(); if (e.getValue() != script && !broke) continue; i.remove(); switch (e.getKey()) { case "control" -> control = true; case "seen" -> seen = true; case "ignored" -> ignored = false; case "weather" -> weather(); case "crowd" -> { crowd = 1; emptied = g.time; } case "speed" -> speed = 1; case "empty" -> { empty.removeIf(b -> b.script == script || broke); emptied = g.time; } default -> { } } }
    }
    private void fault(String what) { for (var e : names.entrySet()) what = what.replace("command %04X:".formatted(e.getKey()), e.getValue() + ":"); faults.add(what); System.out.println("[Story] " + what); }

    @SuppressWarnings("unchecked") public Map<String, Object> save() {
        if (stage.editing()) stage.studio().close(); skip(); var m = new LinkedHashMap<String, Object>(); if (vm == null) return m; m.put("scripts", Base64.getEncoder().encodeToString(vm.save())); m.put("objective", objective);
        var l = new LinkedHashMap<String, Object>(); held.forEach((n, o) -> { switch (o) { case Long id -> l.put("" + n, List.of("who", id)); case Pickup p -> l.put("" + n, List.of("item", p.item)); case Blip b -> l.put("" + n, List.of("blip", b.icon, b.x, b.z, b.on, b.show)); default -> { } } });
        m.put("held", l); m.put("next", next); m.put("hired", hired.save()); m.put("words", words.save()); m.put("most", most); m.put("owes", new LinkedHashMap<String, Object>(owes)); m.put("switched", List.of(control, seen, ignored, crowd, speed)); return m;
    }
    @SuppressWarnings("unchecked") public void load(Map<String, Object> m) {
        if (stage.editing()) stage.studio().close(); skip(); objective = m.get("objective") instanceof String s ? s : ""; held.clear(); owes.clear(); empty.clear(); next = m.get("next") instanceof Number n ? n.intValue() : 2; most = m.get("most") instanceof Number n ? n.intValue() : 9;
        control = seen = true; ignored = false; crowd = speed = 1; if (m.get("switched") instanceof List<?> l) { control = (Boolean) l.get(0); seen = (Boolean) l.get(1); ignored = (Boolean) l.get(2); crowd = ((Number) l.get(3)).floatValue(); speed = ((Number) l.get(4)).floatValue(); }
        ((Map<String, Object>) m.getOrDefault("owes", Map.of())).forEach((k, v) -> { if (!k.equals("empty")) owes.put(k, ((Number) v).intValue()); });
        ((Map<String, Object>) m.getOrDefault("held", Map.of())).forEach((k, v) -> { var l = (List<Object>) v; int n = Integer.parseInt(k); switch ((String) l.get(0)) { case "who" -> held.put(n, ((Number) l.get(1)).longValue()); case "item" -> held.put(n, new Pickup(((Number) l.get(1)).longValue())); default -> { var b = new Blip(); b.icon = (String) l.get(1); b.x = ((Number) l.get(2)).floatValue(); b.z = ((Number) l.get(3)).floatValue(); b.on = ((Number) l.get(4)).longValue(); b.show = ((Number) l.get(5)).intValue(); held.put(n, b); } } });
        hired.load((Map<String, Object>) m.getOrDefault("hired", Map.of()));
        if (vm != null && m.get("scripts") instanceof String s && !vm.restore(Base64.getDecoder().decode(s))) fault("the scripts in that save wouldn't load, they start over"); words.load((Map<String, Object>) m.getOrDefault("words", Map.of())); if (vm != null) start(); out = !g.player.alive;
    }
    /** Somebody else's scripts instead of ours, for the checks. reopen() gets ours back. */
    public void open(byte[] ask) { skip(); if (vm != null) vm.close(); held.clear(); settle(scene, true); hired.load(Map.of()); words.load(Map.of()); objective = ""; for (int i = 0x7E00; i < 0x7E08; i++) { String n = "command %04X".formatted(i); commands.putIfAbsent(i, missing(n, n, true)); } vm = new Servello(ask); start(); }
    public void reopen() { try (var in = Story.class.getResourceAsStream("/data/main.ask")) { open(in.readAllBytes()); } catch (IOException e) { throw new IllegalStateException(e); } }
    public void close() { if (vm != null) { vm.close(); vm = null; } }
}
