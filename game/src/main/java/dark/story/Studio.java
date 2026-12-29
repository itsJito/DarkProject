package dark.story;

import static org.lwjgl.glfw.GLFW.*;

import astratto.cam.AstrattoCam;
import astratto.cam.Director;
import astratto.platform.Input;
import astratto.util.Json;
import astratto.weather.Weather;
import dark.City;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiFunction;
import rpg.Rpg;
import rpg.actor.*;
import rpg.ai.Npc;
import rpg.render.Faces;
import rpg.ui.*;

/**
 * Hoodie: AstrattoCam's Director mode, the part you sit in. Four rooms, one timeline: build the set, cast it, direct everybody,
 * cut it. Click somebody and it lists what they can do. Hit Perform and you walk them yourself while the film rolls.
 * Everything's kept from the middle of the set, so a film made here plays on any map with room for it. Closing always saves.
 */
public final class Studio {
    private enum Room { SET, CAST, DIRECT, CUT }
    private record Item(String label, Runnable go) {}
    private static final String[] BLOCKS = {"PLANKS", "BRICK", "STONE", "GLASS", "LAMP", "LOG", "LEAVES", "GRASS", "DIRT", "TABLE"};
    static final Path FILMS = Path.of("films");

    private final Rpg g; private final City city; private final Stage stage;
    public final Director film = new Director();
    /** Who they are, where they start, and what somebody walked for them. All of it in the world until it's saved. */
    private final Map<String, Map<String, Object>> people = new LinkedHashMap<>(); private final Map<String, float[]> home = new LinkedHashMap<>(); private final Map<String, List<float[]>> paths = new LinkedHashMap<>();
    private final ArrayDeque<String> lately = new ArrayDeque<>(); private final Map<String, Object> sky;
    public boolean closed; public double hour = -1;
    private Room room = Room.CAST; private double head, before; private boolean playing, clean, bars = true, through;
    private float ex, ey, ez, yaw, pitch, fov = 50; private boolean flying;
    private String who, taking, field, typed = ""; private java.util.function.Consumer<String> typedInto; private Director.Key key; private Director.Cue cue;
    private List<Item> menu; private float menuX, menuY; private String asking; private java.util.function.Consumer<float[]> asked; private int brush = -1;
    private List<float[]> take; private double takeAt, sampled; private float right, ahead; private boolean run; private int w = 1920, h = 1080; private String note = ""; private double noteTill;

    Studio(Rpg g, City city, Stage stage) {
        this.g = g; this.city = city; this.stage = stage; sky = g.weatherSystem.save(); var c = g.controller; ex = c.cx; ey = c.cy; ez = c.cz; yaw = c.camYaw; pitch = c.camPitch;
        film.name = "film-" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("MMdd-HHmmss")); frame();
    }

    // ------------------------------------------------------------------ what the rest of the game asks
    public boolean flying() { return flying; }
    boolean wide() { return clean || bars && through; }
    float pace() { if (!playing) return 1; var v = film.at(head, stage::head); return v == null ? 1 : v.pace(); }
    public double playhead() { return head; }
    public boolean rolling() { return playing; }
    /** Saves it, sends everybody home and takes the set down. */
    public void close() { if (!people.isEmpty() || !film.keys().isEmpty() || !stage.laid().isEmpty()) save(); stage.quiet(); g.weatherSystem.load(sky); stage.end(); }

    // ------------------------------------------------------------------ the cast
    /** Somebody new. "you" is whoever's playing. */
    public String cast(String kind, float x, float z) {
        var r = new LinkedHashMap<String, Object>(); boolean you = kind.equals("you"); r.put("kind", you ? "CIVILIAN" : kind.toUpperCase(Locale.ROOT)); r.put("seed", 1 + Math.floorMod(System.nanoTime() / 1000, 9000)); if (you) r.put("you", true);
        lately.remove(kind); lately.addFirst(kind); if (lately.size() > 10) lately.removeLast();
        String base = you ? "You" : kind.charAt(0) + kind.substring(1).toLowerCase(Locale.ROOT), name = base; for (int i = 2; people.containsKey(name); i++) name = base + " " + i;
        people.put(name, r); home.put(name, new float[]{x, z, (float) Math.atan2(-(ex - x), -(ez - z))}); enter(name); who = name; return name;
    }
    private void enter(String n) { float[] at = home.get(n); var r = people.get(n); var npc = stage.hire(n, r, at); if (!r.containsKey("wears")) r.put("wears", new LinkedHashMap<String, Object>(stage.city.wardrobe.outfit(npc.id)));   // what they came in is what they wear, every take
        var p = new Stage.Part(npc); stage.cast.put(n, p); stage.place(p, at); }
    /** Same part, different person: next face, the other sex, another job. */
    private void recast(String n, String what, Object is) { people.get(n).put(what, is); people.get(n).remove("wears"); var p = stage.cast.remove(n); float[] at = {p.a.x, p.a.z, p.a.yaw}; if (p.a instanceof Npc o) g.ai.discard(o); enter(n); stage.place(stage.cast.get(n), at); }
    public void dismiss(String n) { film.drop(n, stage::head); key = null; cue = null; var p = stage.cast.remove(n); if (p != null && p.a instanceof Npc o) g.ai.discard(o); people.remove(n); home.remove(n); if (n.equals(who)) who = null; }

    // ------------------------------------------------------------------ the timeline
    public void cue(String n, String what, double lasts, Object... with) { film.add(cue = new Director.Cue(head, lasts, n, what, List.of(with))); key = null; if (!playing) fire(cue, 0); }
    /** A mark for the camera, right where it's standing. */
    public void mark(Director.Blend in) { float[] d = ahead(1); film.add(key = new Director.Key(head, ex, ey, ez, ex + d[0] * 4, ey + d[1] * 4, ez + d[2] * 4, fov, 0, 0, 1, in, null, null)); cue = null; }
    public boolean shot(List<String> about, AstrattoCam.Size size, AstrattoCam.Angle angle) {
        float[] p = stage.suggest(about, size, angle); if (p == null) { say("Nowhere to film that from"); return false; }
        film.add(key = new Director.Key(head, p[0], p[1], p[2], p[3], p[4], p[5], p[6], size == AstrattoCam.Size.WIDE ? 0 : 5, 0, 1, Director.Blend.CUT, null, null)); cue = null; through = true; return true;
    }
    public void play() { if (head >= film.length() - .05) seek(0); else seek(head); playing = true; before = head - 1e-4; }
    public void stop() { if (!playing) return; playing = clean = false; if (take != null) wrap(); for (var p : stage.cast.values()) { p.walking = false; p.path = null; p.drive = null; p.face = p.a.yaw; } stage.quiet(); }
    /** Puts everybody where they'd be by then. Straight lines and paths, so there's nothing to run through first. */
    public void seek(double t) {
        head = Math.max(0, t); before = head; stage.quiet();
        for (String n : people.keySet()) { var p = stage.cast.get(n); if (p == null) continue; p.a.act = null; p.a.inHand = null; p.tilt = 0; float[] at = where(n, head); if (Math.hypot(p.a.x - at[0], p.a.z - at[1]) > .05 || Math.abs(Actor.wrap(p.a.yaw - at[2])) > .02) stage.place(p, at); }
        for (var c : film.cues()) { if (c.at() > head) break; if (c.what().equals("hold_prop") || !c.what().equals("say_line") && !c.what().equals("sound") && c.at() + c.lasts() > head) fire(c, head - c.at()); }
        if (!playing) for (var p : stage.cast.values()) { p.walking = false; p.path = null; }
    }
    public float[] where(String n, double t) {
        float[] at = home.get(n).clone();
        for (var c : film.cues()) {
            if (c.at() > t) break; if (!n.equals(c.who())) continue;
            if (c.what().equals("walk")) { float x = f(c, 0), z = f(c, 1), d = (float) Math.hypot(x - at[0], z - at[1]), u = d < .01f ? 1 : (float) Math.min(1, (t - c.at()) * f(c, 2) / d); at = new float[]{at[0] + (x - at[0]) * u, at[1] + (z - at[1]) * u, d < .01f ? at[2] : (float) Math.atan2(-(x - at[0]), -(z - at[1]))}; }
            else if (c.what().equals("perform")) { var l = paths.get((String) c.with().get(0)); at = l.get((int) Math.min(l.size() - 1, (t - c.at()) * 10)).clone(); }
            else if (c.what().equals("face")) { float dx = f(c, 0) - at[0], dz = f(c, 1) - at[1]; at[2] = (float) Math.atan2(-dx, -dz); }
        }
        return at;
    }
    private static float f(Director.Cue c, int i) { return ((Number) c.with().get(i)).floatValue(); }
    private void fire(Director.Cue c, double late) {
        var p = c.who() == null ? null : stage.cast.get(c.who()); if (c.who() != null && p == null) return; float left = (float) Math.max(.1, c.lasts() - late);
        switch (c.what()) {
            case "walk" -> { if (playing) { p.walking = true; p.path = null; p.x = f(c, 0); p.z = f(c, 1); p.speed = f(c, 2); p.face = Float.NaN; p.wide = Float.MAX_VALUE; p.got = g.time; } }
            case "perform" -> { if (playing && !c.who().equals(taking)) { p.path = paths.get((String) c.with().get(0)); p.pathAt = g.time - late; p.walking = false; } }
            case "face" -> { p.face = (float) Math.atan2(-(f(c, 0) - p.a.x), -(f(c, 1) - p.a.z)); p.walking = false; p.path = null; }
            default -> stage.cue(c, late, paths);
        }
    }

    /** You're them until you stop: same keys you walk with. */
    public void perform(String n) { if (people.get(n) == null) return; seek(head); for (var c : List.copyOf(film.cues())) if (n.equals(c.who()) && c.at() + c.lasts() > head && (c.what().equals("walk") || c.what().equals("perform"))) film.swap(c, null); taking = n; yaw = where(n, head)[2]; pitch = -.12f; take = new ArrayList<>(); takeAt = head; sampled = -1; playing = true; before = head - 1e-4; }
    /** Puts the free camera somewhere, and what room you're in. */
    public void stand(float x, float y, float z, float yaw, float pitch, float fov) { ex = x; ey = y; ez = z; this.yaw = yaw; this.pitch = pitch; this.fov = fov; through = false; frame(); }
    public void go(String to, String somebody) { room = Room.valueOf(to); menu = null; who = somebody; }
    public void menuFor(String n, float x, float y) { menuX = x; menuY = y; person(n); }
    /** Plays with nothing on top of it. */
    public void watch() { seek(0); play(); clean = true; }
    /** Which way they're being walked, seen from the camera. */
    public void steer(float r, float a, boolean fast) { right = r; ahead = a; run = fast; }
    private void wrap() {
        String n = taking; var l = take; take = null; taking = null; steer(0, 0, false); if (l.size() < 3) return; String id = n + " " + Long.toString(System.nanoTime() / 1000000 % 1000000, 36); paths.put(id, List.copyOf(l));
        film.add(cue = new Director.Cue(takeAt, (l.size() - 1) / 10.0, n, "perform", List.of(id))); key = null; seek(takeAt); say("Got it");
    }

    void tick(float dt) {
        if (playing) {
            head += dt; for (var c : film.cues()) if (c.at() > before && c.at() <= head) fire(c, head - c.at()); before = head;
            if (take != null) {
                var p = stage.cast.get(taking); if (p == null) { stop(); return; }
                float cy = view()[3], s = (float) Math.sin(cy), c = (float) Math.cos(cy), v = run ? 4.4f : 1.6f, l = Math.max(1, (float) Math.hypot(right, ahead)); p.drive = new float[]{(-s * ahead + c * right) / l * v, (-c * ahead - s * right) / l * v};
                while (sampled < head - takeAt) { take.add(new float[]{p.a.x, p.a.z, p.a.yaw}); sampled = take.size() / 10.0; } if (take.size() > 1800) stop();
            } else if (head >= film.length()) { head = film.length(); stop(); }
        }
        frame();
    }
    private void frame() {
        var me = take == null ? null : stage.head(taking); if (me != null) { float[] d = ahead(1); float back = 3.6f; for (; back > .8f; back -= .2f) if (g.vox.sight(me[0], me[1] + .35f, me[2], me[0] - d[0] * back, me[1] + .35f - d[1] * back, me[2] - d[2] * back)) break; float x = me[0] - d[0] * back, y = me[1] + .35f - d[1] * back, z = me[2] - d[2] * back; stage.look(new Director.View(x, y, z, x + d[0] * 4, y + d[1] * 4, z + d[2] * 4, 60, 0, 1, 4)); return; }
        var v = playing || through ? film.at(head, stage::head) : null; if (v == null) { float[] d = ahead(1); v = new Director.View(ex, ey, ez, ex + d[0] * 4, ey + d[1] * 4, ez + d[2] * 4, fov, 0, 1, 4); } stage.look(v); }
    private float[] ahead(float l) { float c = (float) Math.cos(pitch); return new float[]{-(float) Math.sin(yaw) * c * l, (float) Math.sin(pitch) * l, -(float) Math.cos(yaw) * c * l}; }
    /** x, y, z, yaw, pitch and lens of the picture you're looking at. */
    private float[] view() { float[] r = g.reviewCam; float dx = r[3] - r[0], dy = r[4] - r[1], dz = r[5] - r[2]; return new float[]{r[0], r[1], r[2], (float) Math.atan2(-dx, -dz), (float) Math.atan2(dy, Math.hypot(dx, dz)), stage.fov()}; }

    // ------------------------------------------------------------------ hands
    /** Real time, not the film's, or you'd fly in slow motion. */
    public void keys(Input in, float dt, int w, int h) {
        this.w = w; this.h = h;
        if (field != null) {
            for (char c : in.typed) if (c >= 32 && typed.length() < 90) typed += c; if (in.keyPressed(GLFW_KEY_BACKSPACE) && !typed.isEmpty()) typed = typed.substring(0, typed.length() - 1);
            if (in.keyPressed(GLFW_KEY_ENTER) || in.keyPressed(GLFW_KEY_KP_ENTER)) { var to = typedInto; String t = typed.trim(); field = null; if (!t.isEmpty()) to.accept(t); } else if (in.keyPressed(GLFW_KEY_ESCAPE)) field = null; flying = false; return;
        }
        boolean ctrl = in.keyDown(GLFW_KEY_LEFT_CONTROL) || in.keyDown(GLFW_KEY_RIGHT_CONTROL); float a = axis(in, GLFW_KEY_W, GLFW_KEY_S), r = axis(in, GLFW_KEY_D, GLFW_KEY_A);
        if (in.keyPressed(GLFW_KEY_ESCAPE)) { if (menu != null) menu = null; else if (asked != null) { asked = null; brush = -1; } else if (brush >= 0) brush = -1; else if (playing) stop(); else { close(); return; } }
        if (in.keyPressed(GLFW_KEY_SPACE)) { if (playing) stop(); else play(); }
        if (take != null) { steer(r, a, in.keyDown(GLFW_KEY_LEFT_SHIFT)); flying = true; yaw = Actor.wrap(yaw - (float) in.dx * .0025f); pitch = Math.clamp(pitch - (float) in.dy * .0025f, -1.2f, .9f); return; }
        if (playing) { flying = false; return; }
        if (ctrl && in.keyPressed(GLFW_KEY_Z)) { if (film.undo()) forget(); } else if (ctrl && in.keyPressed(GLFW_KEY_Y)) { if (film.redo()) forget(); } else if (ctrl && in.keyPressed(GLFW_KEY_S)) save();
        if (in.keyPressed(GLFW_KEY_K)) mark(film.keys().isEmpty() ? Director.Blend.CUT : Director.Blend.SMOOTH);
        if (in.keyPressed(GLFW_KEY_DELETE)) delete();
        flying = in.mouseDown(GLFW_MOUSE_BUTTON_RIGHT); if (!flying) return;
        if (through && g.reviewCam != null) { float[] v = view(); ex = v[0]; ey = v[1]; ez = v[2]; yaw = v[3]; pitch = v[4]; fov = v[5]; through = false; }   // grab it out of the shot you were in
        menu = null; yaw = Actor.wrap(yaw - (float) in.dx * .0025f * fov / 60); pitch = Math.clamp(pitch - (float) in.dy * .0025f * fov / 60, -1.5f, 1.5f); fov = Math.clamp(fov - (float) in.scroll * 2, 8, 90);
        if (ctrl) return; float v = (in.keyDown(GLFW_KEY_LEFT_SHIFT) ? 16 : 5) * dt; float[] d = ahead(1); float up = axis(in, GLFW_KEY_E, GLFW_KEY_Q);
        ex += (d[0] * a + (float) Math.cos(yaw) * r) * v; ey += (d[1] * a + up) * v; ez += (d[2] * a - (float) Math.sin(yaw) * r) * v;
        float ox = stage.origin()[0], oz = stage.origin()[1], far = (float) Math.hypot(ex - ox, ez - oz); if (far > 60) { ex = ox + (ex - ox) * 60 / far; ez = oz + (ez - oz) * 60 / far; }   // past that nobody's loaded in
    }
    private static float axis(Input in, int up, int down) { return (in.keyDown(up) ? 1 : 0) - (in.keyDown(down) ? 1 : 0); }
    private void forget() { key = null; cue = null; seek(head); }
    private void delete() { if (key != null) film.swap(key, null); else if (cue != null) film.swap(cue, null); else return; forget(); }
    private void say(String s) { note = s; noteTill = g.time + 3; }
    private void ask(String label, String is, java.util.function.Consumer<String> to) { menu = null; field = label; typed = is; typedInto = to; }
    private void pick(String label, java.util.function.Consumer<float[]> to) { menu = null; asking = label; asked = to; }

    private float[] ray(float mx, float my) {
        float[] v = view(); float t = (float) Math.tan(Math.toRadians(v[5]) / 2), sx = (mx / w * 2 - 1) * t * w / h, sy = (1 - my / h * 2) * t, cy = (float) Math.cos(v[3]), s = (float) Math.sin(v[3]), cp = (float) Math.cos(v[4]), sp = (float) Math.sin(v[4]);
        float x = -s * cp + cy * sx + s * sp * sy, y = sp + cp * sy, z = -cy * cp - s * sx + cy * sp * sy, l = (float) Math.sqrt(x * x + y * y + z * z); return new float[]{v[0], v[1], v[2], x / l, y / l, z / l};
    }
    /** Whoever's under the pointer. Closest one wins, not the one behind him. */
    public String at(float mx, float my) {
        float[] r = ray(mx, my); String best = null; float near = 1e9f;
        for (var e : stage.cast.entrySet()) { var a = e.getValue().a; for (float up = .3f; up < 1.9f; up += .3f) { float x = a.x - r[0], y = a.y + up - r[1], z = a.z - r[2], along = x * r[3] + y * r[4] + z * r[5]; if (along > .2f && along < near && x * x + y * y + z * z - along * along < .09f) { near = along; best = e.getKey(); } } }
        return best;
    }

    // ------------------------------------------------------------------ the menus
    private void open(List<Item> l) { menu = l; }
    private List<Item> each(Collection<String> names, java.util.function.Consumer<String> go) { var l = new ArrayList<Item>(); for (String n : names) l.add(new Item(nice(n), () -> { menu = null; go.accept(n); })); return l; }
    private static String nice(String s) { s = s.replace('_', ' ').toLowerCase(Locale.ROOT); return Character.toUpperCase(s.charAt(0)) + s.substring(1); }
    private static List<String> names(Enum<?>[] e) { return Arrays.stream(e).map(Enum::name).toList(); }
    private void person(String n) {
        who = n; var l = new ArrayList<Item>();
        l.add(new Item("Perform", () -> { menu = null; perform(n); })); l.add(new Item("Walk", () -> pick("Walk to", p -> walk(n, p[0], p[2], 1.5f)))); l.add(new Item("Run", () -> pick("Run to", p -> walk(n, p[0], p[2], 4.2f)))); l.add(new Item("Face", () -> pick("Face", p -> cue(n, "face", .5, p[0], p[2]))));
        l.add(new Item("Act", () -> open(each(names(Act.values()), a -> cue(n, "act", 3, a))))); l.add(new Item("Mood", () -> open(each(names(Faces.Mood.values()), a -> cue(n, "mood", 4, a))))); l.add(new Item("Say", () -> ask("Line", "", t -> cue(n, "say_line", Math.max(1.5, t.length() * .07), t)))); l.add(new Item("Hold", () -> open(each(List.of("none", "envelope", "price"), a -> cue(n, "hold_prop", .1, a)))));
        l.add(new Item("Shoot", () -> open(each(names(AstrattoCam.Size.values()), s -> shot(List.of(n), AstrattoCam.Size.valueOf(s), AstrattoCam.Angle.ANY))))); l.add(new Item("Look", () -> open(looks(n)))); l.add(new Item("Move", () -> pick("Starts at", p -> { float[] at = home.get(n); at[0] = p[0]; at[1] = p[2]; seek(head); }))); l.add(new Item("Remove", () -> { menu = null; dismiss(n); })); open(l);
    }
    private List<Item> looks(String n) { var r = people.get(n); if (r.containsKey("you")) return List.of(new Item("That's you", () -> menu = null)); return List.of(new Item("Next", () -> recast(n, "seed", Json.lng(r, "seed", 7) + 1)), new Item("Man", () -> recast(n, "female", false)), new Item("Woman", () -> recast(n, "female", true)), new Item("Job", () -> open(each(names(dark.ai.People.Kind.values()), k -> recast(n, "kind", k))))); }
    public void walk(String n, float x, float z, float speed) { float[] at = where(n, head); cue(n, "walk", Math.max(.2, Math.hypot(x - at[0], z - at[1]) / speed), x, z, speed); }

    // ------------------------------------------------------------------ the picture on top
    void draw(Ui2D ui, int w, int h) {
        this.w = w; this.h = h; if (clean) return; float s = 1; int left = 190, line = 36, rows = 1 + people.size(), bottom = Math.min(rows, 5) * line + 44, top = h - bottom;
        if (take != null) { ui.disc(34, 34, 9, 0xFFE0483C); ui.shadow(ui.heading, taking, 52, 22, 20, Style.TEXT); return; }
        Style.card(ui, 0, 0, w, 40); float x = 8; for (Room r : Room.values()) { if (Style.tab(ui, nice(r.name()), x, 4, 84, 32, room == r)) { room = r; menu = null; brush = -1; } x += 88; }
        ui.centered(ui.heading, film.name, w / 2f, 9, 17, Style.TEXT); x = w - 8; for (String b : List.of("Close", "Save", "Open", "Name")) { x -= 80; if (Style.button(ui, b, x, 6, 74, 28, true)) switch (b) { case "Close" -> { close(); return; } case "Save" -> save(); case "Name" -> ask("Name", film.name, t -> film.name = t.replaceAll("[^A-Za-z0-9 _-]", "")); default -> { menuX = x; menuY = 40; open(each(films(), this::load)); } } }
        boolean over = ui.my < 40 || ui.my > top || ui.mx < left; Style.card(ui, 0, 44, left - 6, top - 50); side(ui, 8, 52, left - 22, top - 60); strip(ui, 0, top, w, bottom, line);
        for (var e : stage.cast.entrySet()) if (e.getKey().equals(who)) { float[] p = on(e.getValue().a.x, e.getValue().a.y + 2.05f, e.getValue().a.z); if (p != null) ui.centered(ui.prompt, e.getKey(), p[0], p[1], 14, Style.TEXT); }
        if (menu != null) list(ui); else if (field != null) { Style.card(ui, w / 2f - 260, h / 2f - 40, 520, 80); ui.text(ui.menu, field, w / 2f - 244, h / 2f - 32, 14, Style.DIM); ui.text(ui.body, typed + (g.time % 1 < .5 ? "|" : ""), w / 2f - 244, h / 2f - 4, 17, Style.TEXT); }
        else if (!over && !playing && ui.click && !ui.consumed) click(ui.mx, ui.my, ui);
        String say = asked != null ? asking : g.time < noteTill ? note : null; if (say != null) ui.centered(ui.prompt, say, w / 2f, 52, 18, Style.TEXT);
    }
    private void click(float mx, float my, Ui2D ui) {
        menuX = mx; menuY = my; float[] r = ray(mx, my); var hit = g.vox.ray(r[0], r[1], r[2], r[3], r[4], r[5], 60, false); if (hit != null && !hit.hit) hit = null; String n = at(mx, my);
        if (asked != null) { float[] p = n != null ? stage.head(n) : hit == null ? null : new float[]{r[0] + r[3] * hit.dist, r[1] + r[4] * hit.dist, r[2] + r[5] * hit.dist}; if (p == null) return; var to = asked; asked = null; to.accept(p); return; }
        if (brush >= 0 && hit != null) { if (brush == BLOCKS.length) stage.lay(hit.bx, hit.by, hit.bz, 0); else stage.lay(hit.bx + hit.nx, hit.by + hit.ny, hit.bz + hit.nz, stage.id(BLOCKS[brush])); return; }
        if (n != null) { person(n); return; } if (hit == null || hit.ny != 1) { who = null; return; } final float gx = r[0] + r[3] * hit.dist, gz = r[2] + r[5] * hit.dist; var l = new ArrayList<Item>();
        if (who != null) { String him = who; l.add(new Item("Walk here", () -> { menu = null; walk(him, gx, gz, 1.5f); })); l.add(new Item("Run here", () -> { menu = null; walk(him, gx, gz, 4.2f); })); }
        l.add(new Item("Cast", () -> open(each(kinds(), k -> cast(k, gx, gz))))); open(l);
    }
    /** The ones you've been using come first. */
    private List<String> kinds() { var l = new LinkedHashSet<>(lately); l.add("you"); l.addAll(names(dark.ai.People.Kind.values())); return List.copyOf(l); }
    private void list(Ui2D ui) {
        int each = Math.max(1, (h - 120) / 26), cols = (menu.size() + each - 1) / each; float x = Math.min(menuX, w - cols * 150 - 6), y = Math.max(44, Math.min(menuY, h - Math.min(each, menu.size()) * 26 - 10)); var l = menu; boolean in = ui.hover(x, y, cols * 150, Math.min(each, l.size()) * 26); Style.card(ui, x, y, cols * 150, Math.min(each, l.size()) * 26);
        for (int i = 0; i < l.size(); i++) if (Style.tab(ui, l.get(i).label, x + i / each * 150, y + i % each * 26, 150, 26, false)) { l.get(i).go.run(); return; } if (ui.click && !ui.consumed && !in) menu = null;
    }
    /** Where that is on the screen, or null if it's behind you. */
    public float[] on(float x, float y, float z) { float[] v = view(); float dx = x - v[0], dy = y - v[1], dz = z - v[2], s = (float) Math.sin(v[3]), c = (float) Math.cos(v[3]), sp = (float) Math.sin(v[4]), cp = (float) Math.cos(v[4]), f = -s * dx - c * dz, r = c * dx - s * dz, d = f * cp + dy * sp, u = dy * cp - f * sp; if (d < .1f) return null; float t = (float) Math.tan(Math.toRadians(v[5]) / 2); return new float[]{w / 2f + r / d / t * h / 2f, h / 2f - u / d / t * h / 2f}; }

    private float sy; private boolean row(Ui2D ui, String s, float x, float w, boolean on) { boolean hit = Style.tab(ui, s, x, sy, w, 25, on); sy += 27; return hit; }
    private void side(Ui2D ui, float x, float y, float w, float h) {
        sy = y; float half = w / 2;
        switch (room) {
            case SET -> {
                for (int i = 0; i <= BLOCKS.length; i++) { if (Style.tab(ui, i == BLOCKS.length ? "Erase" : nice(BLOCKS[i]), x + i % 2 * half, sy, half, 25, brush == i)) brush = brush == i ? -1 : i; if (i % 2 == 1) sy += 27; } sy += 34;
                String t = hour < 0 ? "Now" : "%02d:%02d".formatted((int) hour, (int) (hour % 1 * 60)); ui.text(ui.menu, "Time", x, sy, 13, Style.DIM); ui.right(ui.body, t, x + w, sy, 13, Style.TEXT); sy += 20; float u = slide(ui, x, w, (float) (Math.max(0, hour) / 24)); if (u >= 0) hour = u * 23.99; if (row(ui, "Real time", x, w, hour < 0)) hour = -1; sy += 8;
                if (row(ui, "Weather", x, w, false)) { menuX = x + w; menuY = sy; open(each(g.weatherSystem.presets.keySet(), n -> g.weatherSystem.force(n, stage.origin()[0], stage.origin()[1], 24))); } if (row(ui, "Closed set", x, w, closed)) closed = !closed;
            }
            case CAST -> { for (String n : List.copyOf(people.keySet())) if (row(ui, n, x, w, n.equals(who))) { menuX = x + w; menuY = sy - 27; person(n); } if (row(ui, "+ Cast", x, w, false)) { menuX = x + w; menuY = sy - 27; open(each(kinds(), k -> pick("Where", p -> cast(k, p[0], p[2])))); } }
            case DIRECT -> {
                if (who != null) ui.text(ui.heading, who, x, sy, 15, Style.TEXT); sy += 26;
                for (var s : AstrattoCam.Size.values()) if (row(ui, nice(s.name()), x, w, false)) { if (who == null) say("Pick somebody"); else { menuX = x + w; menuY = sy - 27; open(each(names(AstrattoCam.Angle.values()), a -> shot(List.of(who), s, AstrattoCam.Angle.valueOf(a)))); } }
                if (row(ui, "Everybody", x, w, false) && !people.isEmpty()) shot(List.copyOf(people.keySet()), AstrattoCam.Size.WIDE, AstrattoCam.Angle.ANY); sy += 10; if (row(ui, "Mark (K)", x, w, false)) mark(film.keys().isEmpty() ? Director.Blend.CUT : Director.Blend.SMOOTH);
            }
            case CUT -> { if (row(ui, "+ Title", x, w, false)) ask("Title", "", t -> cue(null, "title_card", 2.5, t)); if (row(ui, "+ Fade out", x, w, false)) cue(null, "fade", 1, 1f); if (row(ui, "+ Fade in", x, w, false)) cue(null, "fade", 1, 0f); if (row(ui, "Bars", x, w, bars)) bars = !bars; sy += 10; if (key != null) camera(ui, x, w); else if (cue != null) timing(ui, x, w); }
        }
    }
    private float slide(Ui2D ui, float x, float w, float u) { Style.bar(ui, x, sy, w, 10, u, 0xFFF4F4F2); boolean on = ui.down && ui.hover(x, sy - 4, w, 18); sy += 18; return on ? Math.clamp((ui.mx - x) / w, 0, 1) : -1; }
    private boolean dial(Ui2D ui, String name, float x, float w, float is, float from, float to, java.util.function.Function<Float, Director.Key> with) { ui.text(ui.menu, name, x, sy, 13, Style.DIM); ui.right(ui.body, "%.1f".formatted(is), x + w, sy, 13, Style.TEXT); sy += 18; float u = slide(ui, x, w, (is - from) / (to - from)); if (u < 0 || !ui.click) return false; var k = with.apply(from + u * (to - from)); film.swap(key, k); key = k; through = true; return true; }
    /** One mark: lens, focus, shake, how fast the world goes, how you get there, and who it sticks to. */
    private void camera(Ui2D ui, float x, float w) {
        var k = key; if (dial(ui, "Lens", x, w, k.fov(), 8, 90, v -> set(k, v, k.soft(), k.shake(), k.pace(), k.in(), k.ride(), k.watch())) || dial(ui, "Blur", x, w, k.soft(), 0, 16, v -> set(k, k.fov(), v, k.shake(), k.pace(), k.in(), k.ride(), k.watch())) || dial(ui, "Shake", x, w, k.shake(), 0, 3, v -> set(k, k.fov(), k.soft(), v, k.pace(), k.in(), k.ride(), k.watch())) || dial(ui, "Speed", x, w, k.pace(), .1f, 2, v -> set(k, k.fov(), k.soft(), k.shake(), v, k.in(), k.ride(), k.watch()))) return;
        for (var b : Director.Blend.values()) if (row(ui, nice(b.name()), x, w, k.in() == b)) { change(set(k, k.fov(), k.soft(), k.shake(), k.pace(), b, k.ride(), k.watch())); return; }
        if (row(ui, k.watch() == null ? "Watch" : "Watch: " + k.watch(), x, w, k.watch() != null)) { if (k.watch() != null) change(set(k, k.fov(), k.soft(), k.shake(), k.pace(), k.in(), k.ride(), null)); else { menuX = x + w; menuY = sy; open(each(people.keySet(), n -> change(set(k, k.fov(), k.soft(), k.shake(), k.pace(), k.in(), k.ride(), n)))); } }
        if (row(ui, k.ride() == null ? "Ride" : "Ride: " + k.ride(), x, w, k.ride() != null)) { if (k.ride() != null) change(ride(k, null)); else { menuX = x + w; menuY = sy; open(each(people.keySet(), n -> change(ride(k, n)))); } }
        if (row(ui, "Delete", x, w, false)) delete();
    }
    private void change(Director.Key k) { film.swap(key, k); key = k; through = true; }
    private static Director.Key set(Director.Key k, float fov, float soft, float shake, float pace, Director.Blend in, String ride, String watch) { return new Director.Key(k.at(), k.x(), k.y(), k.z(), k.lx(), k.ly(), k.lz(), fov, soft, shake, pace, in, ride, watch); }
    /** Lets go of one person and takes hold of another without the camera moving an inch. */
    Director.Key ride(Director.Key k, String n) {
        float[] o = k.ride() == null ? new float[3] : headAt(k.ride(), k.at()), t = n == null ? new float[3] : headAt(n, k.at()); float x = o[0] - t[0], y = o[1] - t[1], z = o[2] - t[2];
        return new Director.Key(k.at(), k.x() + x, k.y() + y, k.z() + z, k.lx() + x, k.ly() + y, k.lz() + z, k.fov(), k.soft(), k.shake(), k.pace(), k.in(), n, k.watch());
    }
    private float[] headAt(String n, double t) { float[] p = where(n, t); var a = stage.cast.get(n).a; return new float[]{p[0], a.eyeY(), p[1]}; }
    private void timing(Ui2D ui, float x, float w) {
        ui.text(ui.heading, nice(cue.what()), x, sy, 15, Style.TEXT); sy += 24; if (cue.what().equals("walk") || cue.what().equals("perform")) { if (row(ui, "Delete", x, w, false)) delete(); return; }
        ui.text(ui.menu, "Length", x, sy, 13, Style.DIM); ui.right(ui.body, "%.1f".formatted(cue.lasts()), x + w, sy, 13, Style.TEXT); sy += 18; float u = slide(ui, x, w, (float) cue.lasts() / 12); if (u >= 0 && ui.click) { var c = new Director.Cue(cue.at(), Math.max(.1, u * 12), cue.who(), cue.what(), cue.with()); film.swap(cue, c); cue = c; } if (row(ui, "Delete", x, w, false)) delete();
    }

    private Object dragged; private float grab;
    private void strip(Ui2D ui, float x, float y, float w, float h, int line) {
        Style.card(ui, x, y, w, h); float bx = 8; if (Style.button(ui, playing ? "Stop" : "Play", bx, y + 6, 70, 26, true)) { if (playing) stop(); else play(); } if (Style.button(ui, "Watch", bx + 76, y + 6, 70, 26, !playing)) watch(); if (Style.button(ui, "Undo", bx + 152, y + 6, 60, 26, film.canUndo())) { film.undo(); forget(); } if (Style.button(ui, "Redo", bx + 218, y + 6, 60, 26, film.canRedo())) { film.redo(); forget(); } if (Style.button(ui, through ? "Film" : "Free", bx + 284, y + 6, 60, 26, true)) through = !through;
        ui.right(ui.body, "%.1f / %.1f".formatted(head, film.length()), w - 12, y + 10, 15, Style.TEXT); float tx = 130, tw = w - tx - 14, ty = y + 40; double span = Math.max(20, film.length() * 1.15); float per = (float) (tw / span);
        for (int i = 0; i <= span; i += span > 60 ? 10 : 5) ui.rect(tx + i * per, ty, 1, h - 40, 0x22FFFFFF); var names = new ArrayList<String>(); names.add(null); names.addAll(people.keySet());
        Object under = null; int shown = Math.min(names.size(), 5), from = who == null ? 0 : Math.max(0, names.indexOf(who) - shown + 1);
        for (int i = 0; i < shown; i++) {
            String n = names.get(i == 0 ? 0 : i + from); float ry = ty + i * line; if (i % 2 == 1) ui.rect(0, ry, w, line, 0x0CFFFFFF); ui.text(ui.menu, n == null ? "Camera" : n, 10, ry + 10, 13, n != null && n.equals(who) ? Style.TEXT : Style.DIM);
            for (var c : film.cues()) if (Objects.equals(c.who(), n)) { float cx = tx + (float) c.at() * per, cw = Math.max(6, (float) c.lasts() * per); float ly = ry + (switch (c.what()) { case "walk", "perform", "face", "act" -> 1; default -> 18; }); boolean hv = ui.hover(cx, ly, cw, 17); ui.rect(cx, ly + 1, cw - 1, 15, c == cue ? 0xFFF4F4F2 : hv ? 0xC05AA8F0 : 0x905AA8F0); String t = c.what().equals("say_line") || c.what().equals("title_card") || c.what().equals("act") || c.what().equals("mood") ? nice(String.valueOf(c.with().get(0))) : nice(c.what()); if (cw > 40) ui.text(ui.body, fit(ui, t, cw - 8), cx + 4, ly + 1, 12, c == cue ? 0xFF0C0D0F : Style.TEXT); if (hv) under = c; }
            if (n == null) for (var k : film.keys()) { float kx = tx + (float) k.at() * per; boolean hv = ui.hover(kx - 8, ry, 16, 18); ui.disc(kx, ry + 9, 6, k == key ? 0xFFF4F4F2 : k.in() == Director.Blend.CUT ? 0xFFE0A03C : 0xFF6CC264); if (hv) under = k; }
        }
        float hx = tx + (float) head * per; ui.rect(hx - 1, ty - 4, 2, h - 38, 0xFFE0483C); if (playing || field != null) return;
        if (ui.click && !ui.consumed && menu == null && ui.hover(tx - 8, ty - 4, tw + 16, h - 38)) { dragged = under == null ? this : under; if (under instanceof Director.Key k) { key = k; cue = null; seek(k.at()); through = true; room = Room.CUT; } else if (under instanceof Director.Cue c) { cue = c; key = null; who = c.who(); room = Room.CUT; } grab = ui.mx; }
        double t = Math.clamp((ui.mx - tx) / per, 0, span); if (dragged == this && ui.down) { if (Math.abs(t - head) > .01) seek(t); }
        if (!ui.down) { if (dragged != null && dragged != this && Math.abs(ui.mx - grab) > 4) { if (dragged instanceof Director.Key k) { film.swap(k, key = ride(k, null).at(t)); if (k.ride() != null) key = swapIn(key, ride(key, k.ride())); } else if (dragged instanceof Director.Cue c) film.swap(c, cue = c.at(Math.max(0, c.at() + (ui.mx - grab) / per))); seek(head); } dragged = null; }
    }
    private Director.Key swapIn(Director.Key was, Director.Key is) { film.swap(was, is); return is; }
    private static String fit(Ui2D ui, String s, float w) { while (s.length() > 1 && ui.width(ui.body, s, 12) > w) s = s.substring(0, s.length() - 1); return s; }

    // ------------------------------------------------------------------ the file
    private static List<String> films() { if (!Files.isDirectory(FILMS)) return List.of("none"); try (var l = Files.list(FILMS)) { var n = l.map(p -> p.getFileName().toString()).filter(p -> p.endsWith(".json")).map(p -> p.substring(0, p.length() - 5)).sorted().toList(); return n.isEmpty() ? List.of("none") : n; } catch (java.io.IOException e) { return List.of("none"); } }
    /** films/NAME.json, and films/NAME.skript next to it that plays the thing from a mission. */
    public Path save() {
        if (film.name.isBlank()) film.name = "untitled"; film.name = film.name.replace(' ', '_'); float[] o = stage.origin(); float floor = stage.floor(); String set = film.name.replace(' ', '_').toLowerCase(Locale.ROOT);
        var m = turn(film.save(), (x, z) -> stage.local(x, z), -o[2], -floor); String script = skript(set); var marks = new LinkedHashMap<String, Object>(stage.marks()); home.forEach((n, p) -> { float[] l = stage.local(p[0], p[1]); marks.put(n + " start", List.of(l[0], l[1], (float) Math.toDegrees(Actor.wrap(p[2] - o[2])))); });
        var blocks = new ArrayList<Object>(); for (int[] b : stage.laid()) { float[] l = stage.local(b[0] + .5f, b[2] + .5f); int i = Math.round(l[0]), j = Math.round(b[1] - floor), k = Math.round(l[1]); String n = stage.block(b[4]); if (n != null) blocks.add(List.of(n, i, j, k, i, j, k)); }
        var ps = new LinkedHashMap<String, Object>(); paths.forEach((id, l) -> { if (film.cues().stream().anyMatch(c -> c.what().equals("perform") && c.with().get(0).equals(id))) ps.put(id, l.stream().map(q -> { float[] p = stage.local(q[0], q[1]); return (Object) List.of(p[0], p[1], Actor.wrap(q[2] - o[2])); }).toList()); });
        m.put("people", new LinkedHashMap<String, Object>(people)); m.put("sets", Map.of(set, Map.of("marks", marks, "blocks", blocks))); m.put("maps", Map.of(rpg.world.WorldMap.active().id, Map.of(set, List.of(o[0], o[1], Math.toDegrees(o[2]))))); m.put("paths", ps); m.put("hour", hour); m.put("closed", closed);
        try { Files.createDirectories(FILMS); Path to = FILMS.resolve(film.name + ".json"), part = FILMS.resolve(film.name + ".part"); Files.writeString(part, Json.write(m)); Files.move(part, to, StandardCopyOption.REPLACE_EXISTING); Files.writeString(FILMS.resolve(film.name + ".skript"), script); say("Saved"); return to; }
        catch (java.io.IOException e) { say("Couldn't save it: " + e.getMessage()); return null; }
    }
    @SuppressWarnings("unchecked")
    public void load(String name) {
        try {
            var p = FILMS.resolve(name + ".json"); if (!Files.isRegularFile(p)) return; var m = Json.parseObject(Files.readString(p)); stop(); for (String n : List.copyOf(people.keySet())) dismiss(n); stage.strike(); paths.clear(); float[] o = stage.origin(); BiFunction<Float, Float, float[]> to = stage::world;
            var set = Json.obj(Json.obj(m, "sets"), Json.obj(m, "sets").keySet().iterator().next()); stage.build(Json.list(set, "blocks")); Json.obj(m, "paths").forEach((id, l) -> paths.put(id, Stage.path((List<?>) l, to, o[2]))); film.load(turn(m, to, o[2], stage.floor()));
            var marks = Json.obj(set, "marks"); Json.obj(m, "people").forEach((n, r) -> { var l = (List<Number>) marks.get(n + " start"); float[] at = to.apply(l.get(0).floatValue(), l.get(1).floatValue()); people.put(n, (Map<String, Object>) r); home.put(n, new float[]{at[0], at[1], Actor.wrap((float) Math.toRadians(l.get(2).floatValue()) + o[2])}); enter(n); });
            hour = Json.num(m, "hour", -1); closed = Json.bool(m, "closed", false); who = null; key = null; cue = null; through = true; seek(0);
        } catch (java.io.IOException | RuntimeException e) { say("Couldn't open " + name + ": " + e.getMessage()); }
    }
    /** A film's marks and cues moved from one place to another: to does the ground, angle everything that's a direction. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> turn(Map<String, Object> m, BiFunction<Float, Float, float[]> to, float angle, float up) {
        var out = new LinkedHashMap<String, Object>(); out.put("name", Json.str(m, "name", "untitled")); var ks = new ArrayList<Object>(); var cs = new ArrayList<Object>(); float[] zero = to.apply(0f, 0f);
        for (Object x : Json.list(m, "keys")) { var k = new LinkedHashMap<>((Map<String, Object>) x); boolean ride = k.get("ride") != null; for (String s : List.of("eye", "look")) { var l = (List<Number>) k.get(s); float[] p = to.apply(l.get(0).floatValue(), l.get(2).floatValue()); k.put(s, List.of(p[0] - (ride ? zero[0] : 0), l.get(1).floatValue() + (ride ? 0 : up), p[1] - (ride ? zero[1] : 0))); } ks.add(k); }
        for (Object x : Json.list(m, "cues")) { var c = new LinkedHashMap<>((Map<String, Object>) x); var l = (List<Object>) c.get("with"); if (c.get("what").equals("walk") || c.get("what").equals("face")) { var n = new ArrayList<>(l); float[] p = to.apply(((Number) l.get(0)).floatValue(), ((Number) l.get(1)).floatValue()); n.set(0, p[0]); n.set(1, p[1]); c.put("with", n); } cs.add(c); }
        out.put("keys", ks); out.put("cues", cs); return out;
    }
    /** The mission that plays it. Everybody and everything they do is in the json, so all this has to do is start it, wait, and tidy up. */
    private String skript(String set) {
        String name = set.replaceAll("[^a-z0-9_]", "_"); if (!Character.isLetter(name.charAt(0))) name = "film_" + name;
        return """
            MISSION_START
            // Made in Director mode. The json goes in data/films, this goes in src/main/missions.
            SCRIPT_NAME %1$s

            // Mission start stuff
            GOSUB mission_start_%1$s
            GOSUB mission_cleanup_%1$s
            MISSION_END

            {
            // ****************************************Mission Start************************************
            mission_start_%1$s:
            flag_player_on_mission = 1
            SET_PLAYER_CONTROL player1 OFF
            SET_EVERYONE_IGNORE_PLAYER player1 TRUE
            SWITCH_WIDESCREEN ON

            LOAD_CUTSCENE %2$s
            WHILE NOT HAS_CUTSCENE_LOADED
            	WAIT 0
            ENDWHILE
            START_CUTSCENE
            DO_FADE 300 FADE_IN
            WHILE NOT HAS_CUTSCENE_FINISHED
            	WAIT 0
            ENDWHILE
            RETURN

            // ****************************************Mission cleanup**********************************
            mission_cleanup_%1$s:
            flag_player_on_mission = 0
            SWITCH_WIDESCREEN OFF
            RESTORE_CAMERA
            CLEAR_CUTSCENE
            SET_EVERYONE_IGNORE_PLAYER player1 FALSE
            SET_PLAYER_CONTROL player1 ON
            RETURN
            }
            """.formatted(name, film.name.replace(' ', '_'));
    }
}
