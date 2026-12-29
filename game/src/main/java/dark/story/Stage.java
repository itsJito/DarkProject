package dark.story;

import astratto.cam.AstrattoCam;
import astratto.cam.Cinematic;
import astratto.script.Servello;
import astratto.script.Servello.Answer;
import dark.City;
import dark.Data;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import rpg.Rpg;
import rpg.actor.*;
import rpg.ai.Npc;
import rpg.audio.Sfx;
import rpg.item.ItemDef;
import rpg.render.Faces;
import rpg.ui.Ui2D;

/**
 * Hoodie: sets, actors, camera and cards for anything written in AstrattoSkript. data/stages.json has the sets, and all a map
 * brings is one point and a heading for each: PARADISO needs three lines in there and it plays the same scene.
 * Everything on a set is counted from its own middle: how far right, how far away from the camera.
 */
public final class Stage {
    /** Somebody in the scene and what they've been told. */
    static final class Part { final Actor a; boolean walking; float x, z, speed, face, tilt, spin, wide = Float.MAX_VALUE; double got; boolean facing;
        /** Somebody out of the mission who only got borrowed. The town still thinks for them, and they're not ours to send home. */
        boolean guest;
        /** Following what somebody walked for them: x, z and yaw, ten times a second. Or being walked right now: which way, how fast. */
        List<float[]> path; double pathAt; float[] drive; Part(Actor a) { this.a = a; face = a.yaw; } }
    private record Cam(float[] at, float fov) {}
    private record Card(String text, boolean black, double from, double till) {}

    private final Rpg g; final City city; private final Map<String, Object> book;
    final Map<String, Part> cast = new LinkedHashMap<>(); private final List<int[]> laid = new ArrayList<>(); private final Map<String, List<int[]>> up = new LinkedHashMap<>();
    private boolean on, first; private double ended = -9; private float[] origin; private String set; private Map<String, Object> marks = Map.of(), cams = Map.of();
    /** Director mode, while it's open. */
    private Studio studio; private astratto.cam.Director reel; private double reelAt; private float focusNow, softNow, paceNow = 1;
    private Cinematic film; private List<String> leads = List.of(); private Cam from, to; private double moved, moveFor; private Card card; private float black, blackFrom, blackTo; private double blackAt, blackFor;
    private CompletableFuture<float[]> tune; private String tuneName; private long voice; private float fovNow; private double began;
    public static final ItemDef ENVELOPE = prop("story_envelope", "Envelope"), PRICE = prop("story_price", "Five dollars"), STAMP = prop("story_stamp", "Stamp"), CLIPBOARD = prop("story_clipboard", "Clipboard"), LEI = prop("story_lei", "Lei"), BRICKLE = prop("story_brickle", "Brickle");
    private static ItemDef prop(String id, String name) { return new ItemDef(id, name); }

    Stage(Rpg g, City city) {
        this.g = g; this.city = city;
        try (var in = Stage.class.getResourceAsStream("/data/stages.json")) { book = astratto.util.Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8)); }
        catch (java.io.IOException e) { throw new IllegalStateException("data/stages.json: " + e.getMessage(), e); }
    }
    public boolean on() { return on; }
    boolean has(Actor a) { if (a == g.player) return true; for (Part p : cast.values()) if (p.a == a) return true; return false; }
    public Studio studio() { return studio; }
    public boolean editing() { return studio != null; }
    /** Nobody but the cast gets drawn. */
    public boolean empty() { return studio != null && studio.closed; }
    /** What time it looks like. Only the light: moving the real clock would send five hundred people somewhere. */
    public double hour(double real) { return studio != null && studio.hour >= 0 ? studio.hour : real; }
    /** Opens the studio where the player's standing, or says why not. The set's middle is right there and away is where they're looking. */
    public String openStudio() {
        if (on) return "Not in a scene"; if (!g.player.alive || g.player.riding != 0 || g.law.inCustody(g.player) || city.law.state != dark.law.CityLaw.State.FREE) return "Not now";
        begin(); cast.clear(); black = blackTo = blackFrom = 0; origin = new float[]{(float) Math.floor(g.player.x) + .5f, (float) Math.floor(g.player.z) + .5f, Actor.wrap((float) (Math.round(g.controller.camYaw / (Math.PI / 2)) * Math.PI / 2))}; set = "studio"; marks = new LinkedHashMap<>(); cams = Map.of(); float[] n = world(0, -1); film.audience(n[0] - origin[0], n[1] - origin[1]);
        studio = new Studio(g, city, this); return null;
    }
    /** Field of view while a scene has the camera. 0: the player's own. */
    public float fov() { return on ? fovNow : 0; }
    /** Meters to whoever the shot's about, and how soft the rest goes. Long lens, soft background, same as a real one. 0: no scene on. */
    public float focus() { if (focusNow > 0) return focusNow; var s = on && !leads.isEmpty() ? film.shot() : null; if (s == null) return 0; float d = 0; for (String n : leads) { Actor a = part(n).a; d += (float) Math.sqrt((a.x - s.ex()) * (a.x - s.ex()) + (a.eyeY() - s.ey()) * (a.eyeY() - s.ey()) + (a.z - s.ez()) * (a.z - s.ez())); } return Math.max(.5f, d / leads.size()); }
    /** Words on black: not a picture anybody should be grading. */
    public boolean card() { return on ? card != null || black > .2f : g.time - ended < .6; }
    /** What the camera thinks of itself right now. */
    public AstrattoCam.Shot shot() { return on && film != null && !leads.isEmpty() ? film.shot() : null; }
    public float aperture() { return focusNow > 0 ? softNow : fovNow > 40 ? 2 : fovNow > 30 ? 5 : fovNow > 23 ? 9 : 14; }
    public Collection<Actor> actors() { return cast.values().stream().map(p -> p.a).toList(); }
    public String where() { return set; }

    // ------------------------------------------------------------------ on and off
    void begin() { begin(true); }
    /** dark: starts on black, the way a film does. A mission that only borrows the camera doesn't. */
    void begin(boolean dark) { if (on) return; on = true; began = g.time; if (dark) { black = blackFrom = blackTo = 1; blackFor = 0; wide = 1; } wideTo = 1; hurry = skipped = ready = aim = false; near0 = Float.NaN; rolling = -1; cues = List.of(); near = .05f; card = null; fovNow = 0; cast.put("PLAYER", new Part(g.player));
        film = new Cinematic(new AstrattoCam.Sight() {
            public boolean clear(float a, float b, float c, float x, float y, float z) { return g.vox.sight(a, b, c, x, y, z) && g.vox.clear(a, b, c, x, y, z); }
            public boolean solid(float x, float y, float z) { return g.vox.solid((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)); }
        }, 16 / 9f); g.player.vx = g.player.vz = 0; }
    /** Everybody home, everything we built taken down again. Where the player's standing is the script's business. */
    void end() {
        if (!on) return; boolean open = studio != null, cut = hurry; city.banter.scene.cut();
        strike(); for (Part p : cast.values()) { p.a.act = null; p.a.inHand = null; p.a.lei = false; p.a.pitch = 0; if (p.guest) p.a.staged = false; else if (p.a instanceof Npc n) { if (Math.hypot(n.x - g.player.x, n.z - g.player.z) < 45 && !cut && !open) leaving.add(n); else g.ai.discard(n); } }
        film.done(); cast.clear(); bound.clear(); special.clear(); if (g.player.body != 0) g.game.commands().moverInput(g.player.body, 0, 0, 0, 0, 80, 0);
        Sfx.stopMusic(g.game, voice, .8f); voice = 0; g.reviewCam = null; card = null; on = false; hurry = false; follow = null; eye = null; leads = List.of(); from = to = null; ended = g.time; set = null; offset = null; wideTo = 0;
        reel = null; cues = List.of(); focusNow = 0; studio = null; if (cut) { wide = 0; black = blackFrom = 1; blackTo = 0; blackAt = g.time; blackFor = .8f; }
    }
    /** The ones still in the picture when it ends walk out of it like anybody would. */
    private final List<Npc> leaving = new ArrayList<>();
    private void leave() {
        for (var i = leaving.iterator(); i.hasNext(); ) { Npc n = i.next(); float dx = n.x - g.controller.cx, dz = n.z - g.controller.cz, d = (float) Math.hypot(dx, dz); boolean seen = d < 70 && (dx * g.controller.fx + dz * g.controller.fz) / Math.max(.1f, d) > .3f && g.vox.sight(g.controller.cx, g.controller.cy, g.controller.cz, n.x, n.eyeY(), n.z);
            if (!g.npcs.contains(n)) i.remove(); else if (!seen && d > 12) { g.ai.discard(n); i.remove(); } else if (n.staged) { n.staged = false; float x = n.x + dx / Math.max(.1f, d) * 60, z = n.z + dz / Math.max(.1f, d) * 60; n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, x, z, Float.NaN, false, g.time + 90, "on their way"); n.nextThink = 0; } }
    }
    /** The camera, from anybody who isn't a script. */
    void look(astratto.cam.Director.View v) { g.reviewCam = v.eyeLook(); fovNow = v.fov(); focusNow = v.soft() > .01f ? v.focus() : 0; softNow = v.soft(); paceNow = v.pace(); float[] r = g.reviewCam; g.game.commands().listener(r[0], r[1], r[2], (float) Math.atan2(-(r[3] - r[0]), -(r[5] - r[2]))); }
    /** How fast the world goes by. Films made in the studio can slow it down, nothing else in here does. */
    public float pace() { return studio != null ? studio.pace() : reel != null ? paceNow : 1; }
    /** Asks the camera for a shot of somebody, the way a script does, and hands it over as a mark: eye, look and lens. */
    float[] suggest(List<String> who, AstrattoCam.Size size, AstrattoCam.Angle angle) {
        var was = leads; leads = who; try { float[] sun = g.ui == null ? null : g.ui.gfx().toSun; film.light(sun == null || sun[1] < .1f ? null : sun);
            if (!film.cut(subjects(), new Cinematic.Direction(size, angle, Cinematic.Move.STILL, 3), g.time) || film.shot() == null) return null; float[] p = Arrays.copyOf(film.shot().eyeLook(), 7); p[6] = film.shot().fov();
            // it only says which way it's looking. How far off they are is what's sharp
            float dx = p[3] - p[0], dy = p[4] - p[1], dz = p[5] - p[2], l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz), far = 0; for (String n : who) { float[] h = head(n); far += (float) Math.sqrt((h[0] - p[0]) * (h[0] - p[0]) + (h[1] - p[1]) * (h[1] - p[1]) + (h[2] - p[2]) * (h[2] - p[2])) / who.size(); }
            if (l > .01f) { p[3] = p[0] + dx / l * far; p[4] = p[1] + dy / l * far; p[5] = p[2] + dz / l * far; } return p; } finally { leads = was; }
    }
    /** A film's own blocks, put up where this set is. */
    void build(List<?> l) { for (Object x : l) { var r = (List<?>) x; float[] w = world(num(r, 1), num(r, 3)); lay((int) Math.floor(w[0]), (int) Math.floor(floor() + .01f + num(r, 2)), (int) Math.floor(w[1]), block((String) r.get(0))); } }
    float[] head(String who) { Part p = cast.get(who); return p == null ? null : new float[]{p.a.x, p.a.eyeY(), p.a.z}; }
    float[] origin() { return origin; }
    /** The other way round from world(): how far right and how far away that is, on this set. */
    float[] local(float x, float z) { float q = origin[2], s = (float) Math.sin(q), c = (float) Math.cos(q), dx = x - origin[0], dz = z - origin[1]; return new float[]{dx * c - dz * s, -dx * s - dz * c}; }
    void pin(String name, float x, float z, float yaw) { float[] l = local(x, z); marks.put(name, Float.isFinite(yaw) ? List.of(l[0], l[1], (float) Math.toDegrees(Actor.wrap(yaw - origin[2]))) : List.of(l[0], l[1])); }
    Map<String, Object> marks() { return marks; }
    /** One block, remembered, so it comes down again. */
    boolean lay(int x, int y, int z, int id) { int was = g.vox.block(x, y, z); if (was == id) return false; laid.add(new int[]{x, y, z, was, id}); g.plannedEdits = true; try { g.setBlock(x, y, z, id); } finally { g.plannedEdits = false; } return true; }
    List<int[]> laid() { return laid; }
    void quiet() { black = blackTo = blackFrom = 0; card = null; Sfx.stopMusic(g.game, voice, .3f); voice = 0; }
    /** A film from Director mode: its set, its people and its camera, on top of ours. From films/, or from data/films once it's in the game. */
    private Map<String, Object> film(String name) {
        try { var p = java.nio.file.Path.of("films", name + ".json"); if (java.nio.file.Files.isRegularFile(p)) return astratto.util.Json.parseObject(java.nio.file.Files.readString(p));
            try (var in = Stage.class.getResourceAsStream("/data/films/" + name + ".json")) { if (in == null) throw new IllegalStateException("no film called " + name); return astratto.util.Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8)); }
        } catch (java.io.IOException e) { throw new IllegalStateException("film " + name + ": " + e.getMessage(), e); }
    }
    private Map<String, Object> opened = Map.of();
    static List<float[]> path(List<?> l, java.util.function.BiFunction<Float, Float, float[]> to, float turn) { var p = new ArrayList<float[]>(); for (Object o : l) { var q = (List<?>) o; float[] w = to.apply(num(q, 0), num(q, 1)); p.add(new float[]{w[0], w[1], Actor.wrap(num(q, 2) + turn)}); } return p; }
    private void aimCamera(float yaw) { g.controller.camYaw = yaw; g.controller.camPitch = 0; }

    // ------------------------------------------------------------------ the set
    float[] world(float right, float away) { float q = origin[2], s = (float) Math.sin(q), c = (float) Math.cos(q); return new float[]{origin[0] + right * c - away * s, origin[1] - right * s - away * c}; }
    private float[] where(String name) { var here = Data.obj(Data.obj(book, "maps"), rpg.world.WorldMap.active().id); if (here == null || !(here.get(name) instanceof List<?> o)) throw new IllegalStateException("stages.json has no " + name + " for " + rpg.world.WorldMap.active().id); return new float[]{num(o, 0), num(o, 1), (float) Math.toRadians(num(o, 2))}; }
    private void dress(String name) {
        begin(); origin = where(name); set = name; near0 = Float.NaN; float[] n = world(0, -1); film.audience(n[0] - origin[0], n[1] - origin[1]);
        var s = Data.obj(Data.obj(book, "sets"), name); marks = Data.obj(s, "marks"); cams = s.containsKey("cameras") ? Data.obj(s, "cameras") : Map.of(); raise(name);
    }
    /** Builds one without going there, so it's stood by the time the camera is. */
    private void raise(String name) {
        if (up.containsKey(name)) return; float[] was = origin; origin = where(name); var l = new ArrayList<int[]>(); up.put(name, l); Object b = Data.obj(Data.obj(book, "sets"), name).get("blocks"); g.plannedEdits = true;
        try {
            if (b instanceof List<?> all) for (Object x : all) {
                var r = (List<?>) x; int id = block((String) r.get(0));
                for (float i = num(r, 1); i <= num(r, 4); i++) for (float j = num(r, 2); j <= num(r, 5); j++) for (float k = num(r, 3); k <= num(r, 6); k++) {
                    float[] w = world(i, k); int bx = (int) Math.floor(w[0]), bz = (int) Math.floor(w[1]), by = (int) Math.floor(ground(name) + .01f + j);
                    int had = g.vox.block(bx, by, bz); if (had == id) continue; l.add(new int[]{bx, by, bz, had, id}); g.setBlock(bx, by, bz, id);
                }
            }
        } finally { g.plannedEdits = false; if (was != null) origin = was; }
    }
    private final Map<String, Float> grounds = new HashMap<>();
    /** How high it was before we started building on it. */
    private float ground(String name) { return grounds.computeIfAbsent(name, k -> { float[] o = where(k); return rpg.world.Ground.at(o[0], o[1]); }); }
    void strike() { for (String n : List.copyOf(up.keySet()).reversed()) strike(n); down(laid); laid.clear(); grounds.clear(); }
    private void strike(String name) { var l = up.remove(name); if (l != null) down(l); }
    private void down(List<int[]> l) { if (l.isEmpty()) return; g.plannedEdits = true; try { for (int[] b : l.reversed()) g.setBlock(b[0], b[1], b[2], b[3]); } finally { g.plannedEdits = false; } }
    int id(String name) { return block(name); }
    /** Its name in Blocks, or null for something that hasn't got one. */
    String block(int id) { for (var f : rpg.world.Blocks.class.getFields()) try { if (f.getType() == int.class && java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getInt(null) == id && f.getName().equals(f.getName().toUpperCase(Locale.ROOT)) && !f.getName().endsWith("COUNT")) return f.getName(); } catch (ReflectiveOperationException e) { return null; } return null; }
    private static int block(String name) { try { return rpg.world.Blocks.class.getField(name).getInt(null); } catch (ReflectiveOperationException e) { throw new IllegalStateException("stages.json: no block " + name); } }
    private static float num(List<?> l, int i) { return ((Number) l.get(i)).floatValue(); }
    /** x, z and which way to face. Marks can say where to look: a third number, in degrees, 0 is away from the camera, 90 is left. */
    private float[] mark(String name) {
        if (!(marks.get(name) instanceof List<?> l)) return null; float[] w = world(num(l, 0), num(l, 1)); return new float[]{w[0], w[1], l.size() > 2 ? Actor.wrap(origin[2] + (float) Math.toRadians(num(l, 2))) : Float.NaN};
    }
    float[] spot(String name) { Part p = cast.get(name); if (p != null) return new float[]{p.a.x, p.a.z, p.a.yaw}; float[] m = mark(name.toLowerCase(Locale.ROOT)); if (m == null) m = mark(name); if (m == null) throw new IllegalStateException("nobody called " + name + " and no such mark on " + set); return m; }
    float floor() { return set != null && up.containsKey(set) ? ground(set) : rpg.world.Ground.at(origin[0], origin[1]); }
    private Part part(String name) { Part p = cast.get(name); if (p == null) throw new IllegalStateException("nobody called " + name + " in this scene"); return p; }
    void place(Part p, float[] m) { p.walking = false; p.path = null; p.drive = null; p.spin = 0; if (Float.isFinite(m[2])) { p.a.yaw = p.a.aimYaw = p.face = m[2]; } g.teleport(p.a, m[0], rpg.world.Ground.at(m[0], m[1]), m[1]); }

    /** Somebody for a mission: dressed the way stages.json says, or like anybody of their kind when it doesn't know them. */
    Npc dressed(String look, dark.ai.People.Kind k, float x, float z) { for (String n : Data.obj(book, "people").keySet()) if (n.equalsIgnoreCase(look)) { Npc a = hire(null, Data.obj(Data.obj(book, "people"), n), new float[]{x, z}); a.staged = false; return a; } return dark.ai.People.make(g, k, x, z, 0); }
    void dress(Npc n, String look) { var r = Data.obj(Data.obj(book, "people"), look(look)); var on = new LinkedHashMap<String, String>(); Data.obj(r, "wears").forEach((k, v) -> on.put(k, (String) v)); city.wardrobe.dress(n, on); }
    private Actor hire(String name, String look, float[] at) {
        var r = Data.obj(Data.obj(book, "people"), look); if (r == null) throw new IllegalStateException("stages.json has nobody dressed as " + look); return hire(name, r, at);
    }
    Npc hire(String name, Map<String, Object> r, float[] at) {
        var kind = dark.ai.People.Kind.valueOf((String) r.get("kind")); Npc n = dark.ai.People.make(g, kind, at[0], at[1], 0); long seed = Data.lng(r, "seed", 7); boolean her = Boolean.TRUE.equals(r.get("female"));
        if (n.look.female != her || r.containsKey("seed")) { n.look = Appearance.of(rpg.ai.AiSystem.group(n.role), seed, her); n.fitBody(); }
        var on = new LinkedHashMap<String, String>(city.wardrobe.outfit(n.id)); var wear = Data.obj(r, "wears"); if (wear.isEmpty()) { if (on.isEmpty()) System.out.println("[Story] " + name + " came with nothing on"); city.wardrobe.dress(n, on); } else { on.clear();   // a new look comes with nothing on
            for (String s : wear.keySet()) on.put(s, (String) wear.get(s)); city.wardrobe.dress(n, on); }
        if (Boolean.TRUE.equals(r.get("you"))) { n.look = g.player.look.copy(); n.fitBody(); }
        if (name != null) n.name = name; n.staged = true; return n;
    }

    // ------------------------------------------------------------------ what a script can say
    /** Story fills these in: who's behind a number a script is holding, and a number for somebody new. */
    java.util.function.IntFunction<Actor> who = i -> null; java.util.function.ToIntFunction<Actor> number = a -> 0;
    private boolean hurry, skipped, ready; private double rolling = -1; private float[] offset; private final Map<Integer, String> special = new HashMap<>(); private final Map<Part, String> bound = new HashMap<>();
    private List<astratto.cam.Director.Cue> cues = List.of(); private double fired; private float wide, wideTo = 1; private int tint; private float near = .05f; private Follow follow;
    /** The camera on somebody's back. swing goes round them: 0 is behind, 180 in front, and it slides from whatever it was doing before. */
    private static final class Follow { Part p; float far, up, swing, far0, up0, swing0, lens, lens0, yaw = Float.NaN, x, y, z; double at, lasts; Cam was; }
    static float ms(Servello.Call c, int i) { return c.number(i) / 1000; }
    /** Player and all, by number. A name works too, that's what Director mode has. */
    private Part part(Object o) {
        if (o instanceof String n) return part(n); Actor a = who.apply(((Number) o).intValue()); if (a == null) throw new IllegalStateException("nobody's got the number " + o);
        for (Part p : cast.values()) if (p.a == a) return p; Part p = new Part(a); p.guest = true; if (on) cast.put("#" + a.id, p); return p;
    }
    private Part part(Servello.Call c, int i) { return part(c.args()[i]); }
    private String called(Servello.Call c, int i) { Part p = part(c, i); for (var e : cast.entrySet()) if (e.getValue() == p) return e.getKey(); throw new IllegalStateException("they're not in this scene"); }
    /** True once somebody hit skip: the script still runs to its own end, it just doesn't get to show anybody anything. */
    boolean hurry() { return hurry; }
    void skip() { if (!on) return; hurry = skipped = true; follow = null; leads = List.of(); from = to = null; reel = null; card = null; city.banter.scene.cut(); black = blackTo = blackFrom = 1; blackFor = 0; Sfx.stopMusic(g.game, voice, .8f); voice = 0; for (Part p : cast.values()) { p.walking = false; p.path = null; } }
    public float near() { return on ? near : .05f; }
    /** ms on the film's clock. After a skip it's past anything a script could be waiting for. */
    int clock() { return hurry ? 100_000_000 : rolling < 0 ? 0 : (int) ((g.time - rolling) * 1000); }
    /** It's over: nobody wants anything from the screen any more. */
    private boolean over() { return hurry || cues.isEmpty() && reel == null || reel != null && g.time - reelAt >= reel.length(); }

    void teach(Map<String, Servello.Command> does) {
        // the film itself
        does.put("LOAD_CUTSCENE", c -> { begin(); ready = true; skipped = false; rolling = -1; opened = Map.of(); if (has(c.text(0))) open(c.text(0)); return Answer.YES; });
        does.put("HAS_CUTSCENE_LOADED", c -> Answer.of(ready));
        does.put("SET_CUTSCENE_OFFSET", c -> { offset = new float[]{c.number(0), c.number(1), 0}; if (origin == null) origin = offset.clone(); return Answer.YES; });
        does.put("SET_NEAR_CLIP", c -> { near = Math.clamp(c.number(0), .02f, .5f); return Answer.YES; });
        does.put("LOAD_SPECIAL_CHARACTER", c -> { special.put(c.whole(0), look(c.text(1))); return Answer.YES; });
        does.put("HAS_SPECIAL_CHARACTER_LOADED", c -> Answer.of(special.containsKey(c.whole(0))));
        does.put("UNLOAD_SPECIAL_CHARACTER", c -> { special.remove(c.whole(0)); return Answer.YES; });
        does.put("CREATE_CUTSCENE_OBJECT", c -> { String m = c.text(0).toUpperCase(Locale.ROOT); if (!m.startsWith("SPECIAL")) { c.give(1, 0); return Answer.YES; }   // tables and phones come with the set
            String l = special.get(Integer.parseInt(m.substring(7))); if (l == null) throw new IllegalStateException("nobody loaded " + m); c.give(1, enter(l, origin == null ? new float[]{g.player.x, g.player.z, 0} : new float[]{origin[0], origin[1], origin[2]})); return Answer.YES; });
        does.put("SET_CUTSCENE_ANIM", c -> { if (c.whole(0) != 0) bound.put(part(c, 0), c.text(1)); return Answer.YES; });
        does.put("START_CUTSCENE", c -> { begin(); rolling = g.time; roll(); return Answer.YES; });
        does.put("GET_CUTSCENE_TIME", c -> { c.give(0, clock()); return Answer.YES; });
        does.put("HAS_CUTSCENE_FINISHED", c -> Answer.of(over()));
        does.put("WAS_CUTSCENE_SKIPPED", c -> Answer.of(skipped)); does.put("IS_SKIP_CUTSCENE_BUTTON_PRESSED", c -> Answer.of(hurry));
        does.put("SKIP_CUTSCENE_START", c -> Answer.YES); does.put("SKIP_CUTSCENE_END", c -> Answer.YES);
        does.put("CLEAR_CUTSCENE", c -> { end(); return Answer.YES; });
        // where it is
        does.put("SET_AREA_VISIBLE", c -> { String n = c.named(0) ? c.text(0).toLowerCase(Locale.ROOT) : ""; if (n.startsWith("vis_")) n = n.substring(4); if (n.isEmpty() || n.equals("main_map")) { if (!on) strike(); set = null; } else if (Data.obj(Data.obj(book, "maps"), rpg.world.WorldMap.active().id) instanceof Map<?, ?> m && m.get(n) instanceof List<?>) dress(n); else missing("an area called " + n); return Answer.YES; });
        does.put("GET_AREA_VISIBLE", c -> { c.give(0, set == null ? 0 : 1); return Answer.YES; });
        does.put("REQUEST_IPL", c -> { raise(c.text(0).toLowerCase(Locale.ROOT)); return Answer.YES; });
        for (String s : List.of("REMOVE_IPL", "REMOVE_IPL_DISCREETLY")) does.put(s, c -> { strike(c.text(0).toLowerCase(Locale.ROOT)); return Answer.YES; });
        does.put("CARRY_CUTSCENE_TO_AREA", c -> { carry(c.text(0).toLowerCase(Locale.ROOT).replaceFirst("^vis_", ""), part(c, 1)); return Answer.YES; });
        // who's in it
        does.put("CREATE_CUTSCENE_CHAR", c -> { c.give(2, hurry ? 0 : enter(look(c.text(0)), spot(c.text(1)))); return Answer.YES; });
        does.put("SET_CHAR_AT_MARK", c -> { if (gone(c, 0)) return Answer.YES; place(part(c, 0), spot(c.text(1))); return Answer.YES; });
        does.put("LOCATE_CHAR_AT_MARK", c -> { if (hurry) return Answer.YES; float[] m = spot(c.text(1)); Actor a = part(c, 0).a; return Answer.of(Math.hypot(a.x - m[0], a.z - m[1]) <= c.number(2)); });
        does.put("SET_CHAR_OBJ_GOTO_MARK", c -> { Part p = part(c, 0); float[] m = spot(c.text(1)); if (hurry) { if (p.a == g.player) place(p, m); return Answer.YES; } walk(p, m[0], m[1], c.number(2), m[2]); return Answer.YES; });
        does.put("SET_CHAR_OBJ_NO_OBJ", c -> { if (!gone(c, 0)) part(c, 0).walking = false; return Answer.YES; });
        does.put("HAS_CHAR_ARRIVED", c -> Answer.of(hurry || !part(c, 0).walking));
        show(does, "TURN_CHAR_TO_FACE_MARK", c -> face(part(c, 0), spot(c.text(1)))); show(does, "TURN_CHAR_TO_FACE_CHAR", c -> { Actor b = part(c, 1).a; face(part(c, 0), new float[]{b.x, b.z}); });
        show(does, "CHAR_LOOK_AT_CHAR", c -> { Actor b = part(c, 1).a; part(c, 0).a.glance(g.time, b.x, b.z, ms(c, 2)); });
        show(does, "SET_CHAR_HEAD_PITCH", c -> part(c, 0).tilt = (float) Math.toRadians(c.number(1))); show(does, "CHAR_NOD", c -> part(c, 0).a.nodAt = g.time); show(does, "SPIN_CHAR", c -> part(c, 0).spin = (float) (c.number(1) * 2 * Math.PI));
        show(does, "SET_CHAR_MOOD", c -> mood(part(c, 0).a, c.text(1), ms(c, 2))); show(does, "SET_CHAR_ACT", c -> act(part(c, 0).a, c.text(1), ms(c, 2))); show(does, "SET_CHAR_PROP", c -> prop(part(c, 0).a, c.text(1)));
        // talking, same bubbles and voices as the street
        for (var how : Map.of("CHAR_SAY", Npc.Voice.SAY, "CHAR_SHOUT", Npc.Voice.SHOUT, "CHAR_WHISPER", Npc.Voice.WHISPER, "CHAR_THINK", Npc.Voice.THINK).entrySet())
            show(does, how.getKey(), c -> city.banter.scene.say(part(c, 0).a, c.whole(2) == 0 ? null : part(c, 2).a, Words.spoken(c.text(1)), ms(c, 3), how.getValue()));
        show(does, "CHAR_GESTURE", c -> { Actor a = part(c, 0).a; Npc.Reply how; try { how = Npc.Reply.valueOf(c.text(1).toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { throw new IllegalStateException("nobody knows the gesture " + c.text(1)); } city.banter.scene.gesture(a, how); });
        does.put("IS_CHAR_TALKING", c -> Answer.of(!hurry && c.whole(0) != 0 && city.banter.scene.talking(part(c, 0).a)));
        does.put("STOP_CHAR_TALKING", c -> { if (!gone(c, 0)) city.banter.scene.cut(part(c, 0).a); return Answer.YES; });
        // the camera
        show(does, "SET_FIXED_CAMERA", c -> { free(); to = cam(c.text(0)); }); show(does, "MOVE_CAMERA_TO", c -> { Cam w = now(); free(); from = w; to = cam(c.text(0)); moved = g.time; moveFor = Math.max(.01f, ms(c, 1)); });
        show(does, "POINT_CAMERA_AT_CHAR", c -> shoot(List.of(called(c, 0)), c.text(1) + " " + c.text(2) + " " + c.text(3), ms(c, 4))); show(does, "POINT_CAMERA_AT_CHARS", c -> shoot(List.of(called(c, 0), called(c, 1)), c.text(2) + " " + c.text(3) + " " + c.text(4), ms(c, 5)));
        show(does, "FOLLOW_CHAR_WITH_CAMERA", c -> { begin(false); Follow f = new Follow(), o = follow; f.p = part(c, 0); f.far = c.number(1); f.up = c.number(2); f.swing = (float) Math.toRadians(c.number(3)); f.lens = c.number(4); f.lasts = ms(c, 5); f.at = g.time;
            if (o != null && o.p == f.p) { float u = ease(o); f.far0 = mix(o.far0, o.far, u); f.up0 = mix(o.up0, o.up, u); f.swing0 = mix(o.swing0, o.swing, u); f.lens0 = mix(o.lens0, o.lens, u); f.yaw = o.yaw; f.x = o.x; f.y = o.y; f.z = o.z; } else { f.far0 = f.far; f.up0 = f.up; f.swing0 = f.swing; f.lens0 = f.lens; f.x = Float.NaN; f.was = f.lasts > 0 ? now() : null; }
            free(); follow = f; });
        show(does, "SET_FIXED_CAMERA_POSITION", c -> { eye = new float[]{c.number(0), high(c.number(0), c.number(1), c.number(2)), c.number(1)}; });
        show(does, "POINT_CAMERA_AT_POINT", c -> { begin(false); float[] e = eye != null ? eye : new float[]{g.controller.cx, g.controller.cy, g.controller.cz}; Cam w = now(); boolean jump = c.named(3) ? c.text(3).equals("JUMP_CUT") : c.whole(3) == 2; free(); from = jump ? null : w; to = new Cam(new float[]{e[0], e[1], e[2], c.number(0), high(c.number(0), c.number(1), c.number(2)), c.number(1)}, 55); moved = g.time; moveFor = 1.5f; });
        does.put("GET_ACTIVE_CAMERA_COORDINATES", c -> { float[] r = g.reviewCam != null ? g.reviewCam : new float[]{g.controller.cx, g.controller.cy, g.controller.cz}; c.give(0, r[0]); c.give(1, r[2]); c.give(2, r[1]); return Answer.YES; });
        does.put("SET_CAMERA_BEHIND_PLAYER", c -> { aimCamera(g.player.yaw); return Answer.YES; });
        show(does, "MOVE_CAMERA_BEHIND_PLAYER", c -> behind(ms(c, 0)));
        for (String s : List.of("RESTORE_CAMERA", "RESTORE_CAMERA_JUMPCUT")) does.put(s, c -> { free(); eye = null; if (on && !ready) end(); else g.reviewCam = null; return Answer.YES; });
        does.put("SWITCH_WIDESCREEN", c -> { if (c.yes(0)) { begin(false); wideTo = 1; } else { wideTo = 0; if (on && !ready && to == null && follow == null) end(); } return Answer.YES; });
        // what the screen does
        does.put("DO_FADE", c -> { if (hurry) return Answer.YES; blackFrom = black; blackTo = c.whole(1) == 0 ? 1 : 0; blackAt = g.time; blackFor = ms(c, 0); return Answer.YES; });
        does.put("GET_FADING_STATUS", c -> Answer.of(!hurry && g.time < blackAt + blackFor)); does.put("SET_FADING_COLOUR", c -> { tint = c.whole(0) << 16 | c.whole(1) << 8 | c.whole(2); return Answer.YES; });
        show(does, "PRINT_CARD", c -> card(Words.plain(c.text(0)), ms(c, 1)));
        does.put("LOAD_MUSIC", c -> { ready(c.text(0)); return Answer.YES; }); does.put("HAS_MUSIC_LOADED", c -> { ready(c.text(0)); return Answer.of(tune.isDone()); });
        show(does, "START_MUSIC", c -> { if (tune != null && tune.isDone()) voice = Sfx.music(g.game, tune.getNow(null), c.number(0), .05f); });
        does.put("STOP_MUSIC", c -> { Sfx.stopMusic(g.game, voice, ms(c, 0)); voice = 0; return Answer.YES; }); show(does, "PLAY_SOUND", c -> g.sfx.ui(c.text(0), c.number(1)));
    }
    private interface Do { void run(Servello.Call c); }
    /** Something you'd only ever see or hear. Nobody's looking after a skip. */
    private void show(Map<String, Servello.Command> does, String name, Do d) { does.put(name, c -> { if (!hurry) d.run(c); return Answer.YES; }); }
    private boolean gone(Servello.Call c, int i) { return hurry && c.args()[i] instanceof Integer n && n == 0; }
    static float high(float x, float z, float y) { return y <= -99 ? rpg.world.Ground.at(x, z) : y; }
    /** What somebody looks like, from stages.json, however the script spelled it. */
    private String look(String n) { for (String k : Data.obj(book, "people").keySet()) if (k.equalsIgnoreCase(n)) return k; missing("anybody dressed as " + n + ", so it's a worker"); return "worker"; }
    /** Written for another map, or for people we haven't got. Say it once and get on with the scene. */
    private final Set<String> missed = new HashSet<>(); private void missing(String what) { if (missed.add(what)) System.out.println("[Story] stages.json hasn't got " + what); }
    private int enter(String look, float[] at) { begin(); String n = look.toUpperCase(Locale.ROOT); for (int i = 2; cast.containsKey(n); i++) n = look.toUpperCase(Locale.ROOT) + " " + i; Part p = new Part(hire(n, look, at)); if (p.a instanceof Npc x) { x.inv.clear(); x.act = null; } cast.put(n, p); place(p, at); return number.applyAsInt(p.a); }
    /** They're out of the picture. True when they were in it. */
    boolean dismiss(Actor a) { for (var i = cast.entrySet().iterator(); i.hasNext(); ) { Part p = i.next().getValue(); if (p.a == a && a != g.player) { i.remove(); if (!p.guest && a instanceof Npc n) g.ai.discard(n); return !p.guest; } } return false; }
    /** Walks the player somewhere for a script. Outside a scene nobody takes the controls off them, so that's over right away. */
    void send(Actor a, float x, float z, float speed) { if (!on) return; for (Part p : cast.values()) if (p.a == a) { walk(p, x, z, speed, Float.NaN); return; } Part p = new Part(a); p.guest = true; cast.put("#" + a.id, p); walk(p, x, z, speed, Float.NaN); }
    boolean going(Actor a) { if (on && !hurry) for (Part p : cast.values()) if (p.a == a) return p.walking; return false; }
    void walk(Part p, float x, float z, float speed, float face) { p.walking = true; p.x = x; p.z = z; p.speed = speed; p.face = face; p.facing = false; p.wide = Float.MAX_VALUE; p.got = g.time; p.path = null; if (p.guest) p.a.staged = true; }
    private void face(Part p, float[] m) { p.face = (float) Math.atan2(-(m[0] - p.a.x), -(m[1] - p.a.z)); p.facing = true; }
    private void mood(Actor a, String m, float secs) { try { Faces.react(g, a, Faces.Mood.valueOf(m.toUpperCase(Locale.ROOT)), secs); } catch (IllegalArgumentException e) { throw new IllegalStateException("there's no mood called " + m); } }
    void act(Actor a, String what, float secs) {
        if (what.equalsIgnoreCase("none")) { a.actTill = Math.min(a.actTill, g.time + .3); return; } Act k = find(Act.class, what.toUpperCase(Locale.ROOT)); if (k == null) throw new IllegalStateException("nobody knows how to " + what);
        a.actWas = a.actNow(g.time) > .1f ? a.act : null; a.act = k; a.actAt = g.time; a.actTill = g.time + secs;
    }
    private void prop(Actor a, String what) {
        String w = what.toLowerCase(Locale.ROOT); if (w.equals("lei_on")) { a.lei = true; a.inHand = null; return; }
        a.inHand = switch (w) { case "none" -> null; case "envelope" -> ENVELOPE; case "price" -> PRICE; case "stamp" -> STAMP; case "clipboard" -> CLIPBOARD; case "lei" -> LEI; case "brickle" -> BRICKLE; default -> { var s = city.wardrobe.shop.get(w); if (s == null) throw new IllegalStateException("nothing to hold called " + what); yield dark.item.CityItems.garment(s.sku, s.name, s.color); } };
    }
    private void card(String text, float secs) { first = card == null && black > .5f && to == null && leads.isEmpty(); card = new Card(text, true, g.time, g.time + secs); }
    private void ready(String name) { if (tune == null || !name.equals(tuneName)) { tuneName = name; tune = Sfx.prepareMusic(name); } }
    private void shoot(List<String> about, String words, float secs) {
        begin(); leads = about; var size = AstrattoCam.Size.MEDIUM; var angle = AstrattoCam.Angle.ANY; var move = Cinematic.Move.STILL;
        for (String w : words.trim().toUpperCase(Locale.ROOT).split("\\s+")) { var z = find(AstrattoCam.Size.class, w); var a = find(AstrattoCam.Angle.class, w); var m = find(Cinematic.Move.class, w); if (z != null) size = z; else if (a != null) angle = a; else if (m != null) move = m; else throw new IllegalStateException("a shot can't be " + w); }
        float[] sun = g.ui == null ? null : g.ui.gfx().toSun; film.light(sun == null || sun[1] < .1f ? null : sun); var how = new Cinematic.Direction(size, angle, move, secs);
        if (!film.cut(subjects(), how, g.time) && !film.cut(subjects(), new Cinematic.Direction(AstrattoCam.Size.FULL, AstrattoCam.Angle.ANY, Cinematic.Move.STILL, secs), g.time)) System.out.println("[Story] nowhere to film " + about + " from on " + set);
        from = to = null; reel = null; follow = null; focusNow = 0;
    }
    private float[] eye;
    /** Whatever had the camera lets go of it. */
    private void free() { from = to = null; leads = List.of(); follow = null; reel = null; focusNow = 0; }
    /** Where the picture's being taken from this second, whoever's doing it. */
    private Cam now() { if (g.reviewCam != null) return new Cam(g.reviewCam.clone(), fovNow > 0 ? fovNow : 60); var k = g.controller; return new Cam(new float[]{k.cx, k.cy, k.cz, k.cx + k.fx * 6, k.cy + k.fy * 6, k.cz + k.fz * 6}, g.ui == null ? 70 : g.ui.settings.values.fov); }
    /** Slides in behind the player, to the exact spot the game's own camera takes over from. */
    private void behind(float secs) { Cam w = now(); free(); from = w; aim = true; moved = g.time; moveFor = Math.max(.01f, secs); aimCamera(g.player.yaw); wideTo = 0; }
    private boolean aim;
    private Cam ours() { var k = g.controller; aimCamera(turnBy(k.camYaw, g.player.yaw, .06f)); k.syncCamera(); return new Cam(new float[]{k.cx, k.cy, k.cz, k.cx + k.fx * 6, k.cy + k.fy * 6, k.cz + k.fz * 6}, g.ui == null ? 70 : g.ui.settings.values.fov); }
    private static float turnBy(float a, float b, float u) { return Actor.wrap(a + Actor.wrap(b - a) * u); }
    private static float mix(float a, float b, float u) { return a + (b - a) * u; }
    private float ease(Follow f) { float u = f.lasts <= 0 ? 1 : Math.clamp((float) ((g.time - f.at) / f.lasts), 0, 1); return u * u * (3 - 2 * u); }
    private Cam trail(float dt) {
        Follow f = follow; Actor a = f.p.a; float u = ease(f), far = mix(f.far0, f.far, u), up = mix(f.up0, f.up, u), swing = mix(f.swing0, f.swing, u), k = 1 - (float) Math.exp(-dt * 5);
        if (Float.isNaN(f.yaw)) f.yaw = a.yaw; f.yaw = turnBy(f.yaw, a.yaw, 1 - (float) Math.exp(-dt * 1.7f)); if (Float.isNaN(f.x)) { f.x = a.x; f.y = a.y; f.z = a.z; }
        f.x += (a.x - f.x) * k * 1.6f; f.z += (a.z - f.z) * k * 1.6f; f.y += (a.y - f.y) * k;   // it's a man with a camera, not a stick welded to his back
        float q = f.yaw + swing, dx = (float) Math.sin(q), dz = (float) Math.cos(q), hx = f.x, hy = f.y + 1.35f, hz = f.z, ex = f.x + dx * far, ey = f.y + up, ez = f.z + dz * far;
        // something's in the way: come in till it isn't
        for (float t = 1; t > .25f; t -= .08f) { float x = mix(hx, ex, t), y = mix(hy, ey, t), z = mix(hz, ez, t); if (g.vox.clear(hx, hy, hz, x + dx * .3f, y, z + dz * .3f)) { ex = x; ey = y; ez = z; break; } }
        if (Float.isNaN(near0)) near0 = 1; float want = (float) (Math.hypot(ex - hx, ez - hz) / Math.max(.1, far)); near0 += (want - near0) * (want < near0 ? 1 - (float) Math.exp(-dt * 14) : 1 - (float) Math.exp(-dt * 2.5f)); ex = hx + dx * far * near0; ez = hz + dz * far * near0;
        float lead = 1.2f * (float) Math.cos(swing); Cam c = new Cam(new float[]{ex, ey, ez, hx - (float) Math.sin(f.yaw) * lead, hy + .1f, hz - (float) Math.cos(f.yaw) * lead}, mix(f.lens0, f.lens, u));
        return f.was == null || u >= 1 ? c : blend(f.was, c, u);
    }
    private float near0 = Float.NaN;
    private static Cam blend(Cam a, Cam b, float u) { float[] p = new float[6]; for (int i = 0; i < 6; i++) p[i] = mix(a.at[i], b.at[i], u); return new Cam(p, mix(a.fov, b.fov, u)); }
    /** Everything goes on exactly as it was, only it's somewhere else. The two sets have to look the same from where the camera is, and then nobody knows. */
    private void carry(String name, Part p) {
        float[] a = local(p.a.x, p.a.z), t = p.walking ? local(p.x, p.z) : null, o = origin.clone(), f = follow == null ? null : local(follow.x, follow.z); float yaw = p.a.yaw, face = p.face; double vx = p.a.vx, vz = p.a.vz; dress(name); float d = Actor.wrap(origin[2] - o[2]);
        float[] w = world(a[0], a[1]); g.teleport(p.a, w[0], floor(), w[1]); p.a.yaw = p.a.aimYaw = Actor.wrap(yaw + d); p.a.vx = (float) vx; p.a.vz = (float) vz; if (Float.isFinite(face)) p.face = Actor.wrap(face + d); if (t != null) { w = world(t[0], t[1]); p.x = w[0]; p.z = w[1]; p.wide = 9; p.got = g.time; }
        if (f != null) { w = world(f[0], f[1]); follow.x = w[0]; follow.z = w[1]; follow.y = p.a.y; follow.yaw = Actor.wrap(follow.yaw + d); follow.was = null; }
    }
    // a film out of Director mode, played by a mission
    private static boolean has(String name) { return java.nio.file.Files.isRegularFile(java.nio.file.Path.of("films", name + ".json")) || Stage.class.getResource("/data/films/" + name + ".json") != null; }
    @SuppressWarnings("unchecked") private void open(String name) {
        opened = film(name); for (String part : List.of("sets", "maps", "people")) { var from = Data.obj(opened, part); if (from == null) continue; if (part.equals("maps")) from.forEach((map, sets) -> ((Map<String, Object>) Data.obj(book, "maps").computeIfAbsent(map, k -> new LinkedHashMap<String, Object>())).putAll((Map<String, Object>) sets)); else Data.obj(book, part).putAll(from); }
        var sets = Data.obj(opened, "sets"); if (sets != null && !sets.isEmpty()) dress(sets.keySet().iterator().next());
    }
    private void roll() {
        if (!(opened.get("keys") instanceof List<?>) || origin == null) return; var turned = Studio.turn(opened, this::world, origin[2], floor()); reel = new astratto.cam.Director(); reel.load(turned); reelAt = g.time; cues = List.copyOf(reel.cues()); fired = -1; leads = List.of(); from = to = null; follow = null;
        for (var e : bound.entrySet()) for (String n : Data.obj(opened, "people").keySet()) if (n.equalsIgnoreCase(e.getValue())) { cast.values().remove(e.getKey()); cast.put(n, e.getKey()); }
        for (String n : Data.obj(opened, "people").keySet()) { if (!cast.containsKey(n)) cast.put(n, new Part(hire(n, n, spot(n + " start")))); place(cast.get(n), spot(n + " start")); }
    }
    /** One line of a film's timeline. Director mode plays with the same ones. late: how long ago it should've gone off. */
    void cue(astratto.cam.Director.Cue c, double late, Map<String, List<float[]>> paths) {
        Part p = c.who() == null ? null : cast.get(c.who()); if (c.who() != null && p == null) return; float left = (float) Math.max(.1, c.lasts() - late); Object a = c.with().isEmpty() ? "" : c.with().get(0); String s = String.valueOf(a);
        switch (c.what()) {
            case "walk" -> walk(p, ((Number) a).floatValue(), ((Number) c.with().get(1)).floatValue(), ((Number) c.with().get(2)).floatValue(), Float.NaN); case "face" -> { face(p, new float[]{((Number) a).floatValue(), ((Number) c.with().get(1)).floatValue()}); p.walking = false; p.path = null; }
            case "perform" -> { p.path = paths.get(s); p.pathAt = g.time - late; p.walking = false; }
            case "act" -> act(p.a, s, left); case "mood" -> mood(p.a, s, left); case "hold_prop" -> prop(p.a, s); case "nod" -> p.a.nodAt = g.time; case "tilt_head" -> p.tilt = ((Number) a).floatValue(); case "spin" -> p.spin = (float) (((Number) a).floatValue() * 2 * Math.PI);
            case "say_line" -> city.banter.scene.say(p.a, null, s, c.lasts()); case "title_card" -> card(s.replace('\u201C', '"').replace('\u201D', '"'), left); case "sound" -> g.sfx.ui(s, .8f);
            case "fade" -> { blackFrom = black; blackTo = ((Number) a).floatValue(); blackAt = g.time; blackFor = left; } default -> throw new IllegalStateException("a film can't " + c.what());
        }
    }
    /** David: Hoodie, this is me turnin' somebody that's just standin' there, 'cause a neck only goes so far. Anybody walkin' or on your path, I leave alone. */
    public boolean turn(Actor a, float yaw) { if (on) for (Part p : cast.values()) if (p.a == a) { if (!p.walking && p.path == null && p.drive == null && Math.abs(p.spin) < .01f) { p.face = Actor.wrap(yaw); p.facing = true; } return true; } return false; }
    private static <E extends Enum<E>> E find(Class<E> k, String name) { for (E e : k.getEnumConstants()) if (e.name().equals(name)) return e; return null; }
    private List<AstrattoCam.Subject> subjects() {
        var l = new ArrayList<AstrattoCam.Subject>(); for (String n : leads) if (cast.containsKey(n)) l.add(one(n, cast.get(n).a, AstrattoCam.Role.LEAD)); for (var e : cast.entrySet()) if (!leads.contains(e.getKey())) l.add(one(e.getKey(), e.getValue().a, AstrattoCam.Role.EXTRA));
        for (Npc n : g.npcs) if (n.loaded && n.alive && !n.staged && Math.hypot(n.x - origin[0], n.z - origin[1]) < 14) l.add(one("somebody", n, AstrattoCam.Role.EXTRA)); return l;
    }
    private static AstrattoCam.Subject one(String name, Actor a, AstrattoCam.Role r) { return new AstrattoCam.Subject(name, r, a.x, a.y, a.z, Math.max(.4f, a.eyeY() - a.y + .15f), .3f, -(float) Math.sin(a.yaw), -(float) Math.cos(a.yaw)); }
    /** How every shot so far came out, for whoever's checking. */
    public List<Cinematic.Take> takes() { return film == null ? List.of() : film.takes(); }
    private Cam cam(String name) {
        if (!(cams.get(cams.containsKey(name) ? name : name.toLowerCase(Locale.ROOT)) instanceof List<?> l)) throw new IllegalStateException("no camera " + name + " on " + set); float y = floor(); float[] a = world(num(l, 0), num(l, 2)), b = world(num(l, 3), num(l, 5));
        return new Cam(new float[]{a[0], y + num(l, 1), a[1], b[0], y + num(l, 4), b[1]}, num(l, 6));
    }
    private static float u2(float u) { u = Math.clamp(u, 0, 1); return u * u * (3 - 2 * u); }
    private Cam here() {
        if (to == null) return null; if (from == null) return to; float u = Math.clamp((float) ((g.time - moved) / moveFor), 0, 1); u = u * u * (3 - 2 * u);
        float[] p = new float[6]; for (int i = 0; i < 6; i++) p[i] = from.at[i] + (to.at[i] - from.at[i]) * u; return new Cam(p, from.fov + (to.fov - from.fov) * u);
    }

    // ------------------------------------------------------------------ every tick
    void update(float dt) {
        black = blackFor <= 0 ? blackTo : blackFrom + (blackTo - blackFrom) * Math.clamp((float) ((g.time - blackAt) / blackFor), 0, 1); wide += Math.clamp(wideTo - wide, -dt * .9f, dt * .9f); if (!leaving.isEmpty()) leave();
        if (!on) return; if (!g.player.alive) { if (studio != null) studio.close(); else end(); return; }
        if (!cues.isEmpty() && reel != null) { double t = g.time - reelAt; for (var c : cues) if (c.at() > fired && c.at() <= t) { Map<String, List<float[]>> paths = new HashMap<>(); if (c.what().equals("perform") && Data.obj(opened, "paths") instanceof Map<?, ?> m && m.get(c.with().get(0)) instanceof List<?> l) paths.put((String) c.with().get(0), path(l, this::world, origin[2])); cue(c, t - c.at(), paths); } fired = t; } if (studio != null) studio.tick(dt);
        for (Part p : cast.values()) {
            Actor a = p.a; float vx = 0, vz = 0; if (a.body == 0) continue; if (p.guest && a != g.player && !p.walking && p.path == null) { a.staged = false; continue; }
            if (p.drive != null) { vx = p.drive[0]; vz = p.drive[1]; if (vx * vx + vz * vz > .01f) a.turnToward((float) Math.atan2(-vx, -vz), 9, dt); p.face = a.yaw; }
            else if (p.path != null) {
                double at = (g.time - p.pathAt) * 10; int i = (int) at; if (i >= p.path.size() - 1) { float[] l = p.path.getLast(); p.path = null; p.face = l[2]; }
                else { float[] q = p.path.get(i), n = p.path.get(i + 1); float u = (float) (at - i), tx = q[0] + (n[0] - q[0]) * u, tz = q[1] + (n[1] - q[1]) * u; vx = (n[0] - q[0]) * 10 + (tx - a.x) * 4; vz = (n[1] - q[1]) * 10 + (tz - a.z) * 4; a.yaw = Actor.wrap(q[2] + Actor.wrap(n[2] - q[2]) * u); p.face = a.yaw; }
            } else if (p.walking) {
                float dx = p.x - a.x, dz = p.z - a.z, d = (float) Math.hypot(dx, dz);
                if (d < Math.max(.08f, p.speed * dt * 1.2f) || d > p.wide + .6f || g.time - p.got > 1.2) {
                    // Hoodie: anything over nine meters off used to count as going the wrong way. He got off a boat and stood on the pier for five minutes
                    if (d > .8f) { System.out.printf(Locale.ROOT, "[Story] %s got stuck %.1f m short, put there%n", a.name, d); if (!p.guest || a == g.player) { place(p, new float[]{p.x, p.z, p.face}); continue; } }   // as good as there. Walk a guy into a post on purpose and he never gets where he was going
                    p.walking = false; if (Float.isFinite(p.face)) p.facing = true; else p.face = a.yaw; }
                else { if (d < p.wide - .02f) { p.wide = d; p.got = g.time; } vx = dx / d * p.speed; vz = dz / d * p.speed; a.turnToward((float) Math.atan2(-dx, -dz), 9, dt); }
            } else if (Math.abs(p.spin) > .01f) { float step = Math.signum(p.spin) * Math.min(Math.abs(p.spin), Math.max(2.2f, Math.abs(p.spin) * 2.2f) * dt); a.yaw = Actor.wrap(a.yaw + step); p.spin -= step; if (Math.abs(p.spin) <= .01f) p.face = Float.isFinite(p.face) ? p.face : a.yaw; }
            else if (Float.isFinite(p.face)) a.turnToward(p.face, 6, dt);
            a.aimYaw = a.yaw; a.pitch += (p.tilt - a.pitch) * Math.min(1, dt * 9); g.game.commands().moverInput(a.body, vx, vz, 0, 0, 40, 0);
        }
        if (hurry) return;
        if (reel != null) { var v = reel.at(g.time - reelAt, this::head); if (v != null) look(v); }
        Cam c = studio != null || reel != null ? null : follow != null ? trail(dt) : aim && from != null ? blend(from, ours(), Math.clamp(u2((float) ((g.time - moved) / moveFor)), 0, 1)) : here(); if (studio == null && reel == null && c == null && !leads.isEmpty()) { var s = film.frame(subjects(), g.time, dt); if (s != null) c = new Cam(s.eyeLook(), s.fov()); }
        if (c != null) { g.reviewCam = c.at; fovNow = c.fov; float[] r = c.at; g.game.commands().listener(r[0], r[1], r[2], (float) Math.atan2(-(r[3] - r[0]), -(r[5] - r[2]))); }
        if (card != null && g.time > card.till) card = null;
    }

    // ------------------------------------------------------------------ on top of the picture
    public void draw(Ui2D ui, int w, int h) {
        ui.alpha = 1; float s = h / 1080f, bar = 70 * s * (studio == null ? wide * wide * (3 - 2 * wide) : studio.wide() ? 1 : 0);
        if (bar > .5f) { ui.rect(0, 0, w, bar, 0xFF000000); ui.rect(0, h - bar, w, bar, 0xFF000000); }
        if (black > 0) ui.rect(0, 0, w, h, (int) (255 * Math.clamp(black, 0, 1)) << 24 | tint); if (!on) return;
        if (card != null) card(ui, w, h, s); if (studio != null) studio.draw(ui, w, h);
        if (studio == null && ready && !hurry && g.time - began < 6 && g.time > began + 1) ui.flatCentered("Space  Skip", w - 130 * s, h - 48 * s, 24 * s, 0x90F1EBDD);
    }
    /**
     * David's idea of a proper one: somebody telling you gets the frame, somebody talking gets the plain card and the quotes. Closer
     * to square than the screen is, and never dead still. A word with stars round it is the joke, so it's bigger and underlined.
     * "PARADISO. Sunday, 9 a.m." splits at the first full stop when what's after it is small print.
     */
    private void card(Ui2D ui, int w, int h, float s) {
        double t = g.time - card.from; int warm = 0xF1EBDD; float lit = .93f + .05f * (float) Math.sin(t * 23) + .02f * (float) Math.sin(t * 61), a = first ? Math.clamp((float) Math.min(t, card.till - g.time) * 4, 0, 1) : 1;
        ui.rect(0, 0, w, h, 0xFF0A0908); int ink = (int) (255 * Math.clamp(a * lit, 0, 1)) << 24 | warm, thin = (int) (130 * Math.clamp(a * lit, 0, 1)) << 24 | warm;
        float cx = w / 2f + 1.6f * s * (float) Math.sin(t * 5.3), cy = h / 2f + 1.3f * s * (float) Math.sin(t * 7.1 + 1), half = 660 * s, tall = 400 * s; boolean talk = card.text.startsWith("\"");
        if (!talk) {
            float in = 34 * s, line = 2.5f * s; ui.rect(cx - half + in, cy - tall, 2 * (half - in), line, thin); ui.rect(cx - half + in, cy + tall - line, 2 * (half - in), line, thin); ui.rect(cx - half, cy - tall + in, line, 2 * (tall - in), thin); ui.rect(cx + half - line, cy - tall + in, line, 2 * (tall - in), thin);
            for (int x = -1; x < 2; x += 2) for (int y = -1; y < 2; y += 2) for (int n = 0; n < 4; n++) { float z = (4 - n) * 5 * s, px = cx + x * (half - 10 * s - n * 9 * s), py = cy + y * (tall - 10 * s - (3 - n) * 9 * s); ui.rect(px - z / 2, py - z / 2, z, z, thin); }
        }
        int dot = card.text.indexOf(". "); if (!talk && dot > 0 && dot < card.text.length() - 2) {   // the place, a rule, and when
            fit(ui, card.text.substring(0, dot), cx, cy - 120 * s, 122 * s, half * 1.6f, ink); ui.rect(cx - 90 * s, cy + 30 * s, 180 * s, 3 * s, thin); fit(ui, card.text.substring(dot + 2), cx, cy + 62 * s, 50 * s, half * 1.6f, ink); return;
        }
        fit(ui, card.text, cx, cy - 40 * s, (talk ? 66 : 80) * s, half * 1.72f, ink);
    }
    private static void fit(Ui2D ui, String text, float cx, float y, float size, float room, int ink) {
        String[] bits = text.split("\\*", -1); float wide = 0; for (int i = 0; i < bits.length; i++) wide += ui.width(bits[i], size * (i % 2 == 1 ? 1.28f : 1)); if (wide > room) { size *= room / wide; wide = room; }
        float x = cx - wide / 2; for (int i = 0; i < bits.length; i++) { float z = size * (i % 2 == 1 ? 1.28f : 1), l = ui.width(bits[i], z); ui.text(bits[i], x, y - (z - size) * .8f, z, ink); if (i % 2 == 1) ui.rect(x, y + size * 1.1f, l, size * .06f, ink); x += l; }
    }
}
