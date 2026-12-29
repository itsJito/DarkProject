package rpg;

import astratto.util.Json;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.lwjgl.glfw.GLFW.*;

/** Machine preferences are separate from character saves. Missing/new keys keep their defaults. */
public final class Preferences {
    public enum Action {
        FORWARD("Forward", GLFW_KEY_W), BACK("Backward", GLFW_KEY_S), LEFT("Left", GLFW_KEY_A), RIGHT("Right", GLFW_KEY_D),
        SPRINT("Sprint", GLFW_KEY_LEFT_SHIFT), CROUCH("Crouch", GLFW_KEY_LEFT_CONTROL), JUMP("Jump / climb", GLFW_KEY_SPACE),
        INTERACT("Interact / positive action", GLFW_KEY_F), NEGATIVE("Negative action", GLFW_KEY_E), SPECIAL("Special action", GLFW_KEY_G), CAMERA("Switch shoulder", GLFW_KEY_V), MAP("Map", GLFW_KEY_M), INVENTORY("Inventory", GLFW_KEY_TAB),
        SHEATHE("Holster", GLFW_KEY_X), ATTACK("Fire / attack / carry", astratto.platform.Input.MOUSE_OFFSET), GUARD("Aim / target (hold)", astratto.platform.Input.MOUSE_OFFSET + 1),
        QUICK_TURN("Turn around", GLFW_KEY_S | GLFW_MOD_ALT << 16), JOG("Toggle jogging", GLFW_KEY_CAPS_LOCK),
        RELOAD("Reload", GLFW_KEY_R), WEAPON_WHEEL("Weapon selector (hold)", GLFW_KEY_Q), COVER("Take cover (tap)", GLFW_KEY_LEFT_ALT), FOCUS("Focus", GLFW_KEY_Z), WEAPON_LIGHT("Weapon light (aiming)", GLFW_KEY_L), SIGHT_VIEW("Sight view (aiming)", GLFW_KEY_T),
        PHONE("Phone", GLFW_KEY_UP), SHOW_HUD("Show HUD (hold)", GLFW_KEY_H), SAVE("Quicksave", GLFW_KEY_F5), LOAD("Quickload", GLFW_KEY_F6),
        SCREENSHOT("Screenshot", GLFW_KEY_F12), FULLSCREEN("Toggle fullscreen", GLFW_KEY_ENTER | GLFW_MOD_ALT << 16),
        CONSOLE("Developer console", GLFW_KEY_GRAVE_ACCENT),
        AI_INSPECTOR("AI inspector", GLFW_KEY_F9), STATE_INSPECTOR("State inspector", GLFW_KEY_F10), TELEMETRY("Performance overlay", GLFW_KEY_F11),
        INSPECT_PREVIOUS("Previous inspected NPC", GLFW_KEY_PAGE_UP), INSPECT_NEXT("Next inspected NPC", GLFW_KEY_PAGE_DOWN),
        HOTBAR_1("Hotbar 1", GLFW_KEY_1), HOTBAR_2("Hotbar 2", GLFW_KEY_2), HOTBAR_3("Hotbar 3", GLFW_KEY_3),
        HOTBAR_4("Hotbar 4", GLFW_KEY_4), HOTBAR_5("Hotbar 5", GLFW_KEY_5),
        MENU("Pause / close menu", GLFW_KEY_ESCAPE), ROTATE("Rotate held inventory item", GLFW_KEY_R, 1),
        DROP("Drop weapon (in the selector)", GLFW_KEY_G, 2), CONFIRM("Confirm / continue", GLFW_KEY_ENTER, 1), NAV_UP("Menu / console up", GLFW_KEY_UP, 1), NAV_DOWN("Menu / console down", GLFW_KEY_DOWN, 1),
        NAV_LEFT("Menu / phone left", GLFW_KEY_LEFT, 1), NAV_RIGHT("Menu / phone right", GLFW_KEY_RIGHT, 1),
        BACKSPACE("Delete previous character", GLFW_KEY_BACKSPACE, 1), COMPLETE("Console completion", GLFW_KEY_TAB, 1),
        CHOICE_1("Menu choice 1", GLFW_KEY_1, 1), CHOICE_2("Menu choice 2", GLFW_KEY_2, 1), CHOICE_3("Menu choice 3", GLFW_KEY_3, 1),
        CHOICE_4("Menu choice 4", GLFW_KEY_4, 1), CHOICE_5("Menu choice 5", GLFW_KEY_5, 1), CHOICE_6("Menu choice 6", GLFW_KEY_6, 1),
        CHOICE_7("Menu choice 7", GLFW_KEY_7, 1), CHOICE_8("Menu choice 8", GLFW_KEY_8, 1), CHOICE_9("Menu choice 9", GLFW_KEY_9, 1), CHOICE_0("Menu choice 10", GLFW_KEY_0, 1),
        // fight keys, only live mid-fight
        FIGHT_HEAVY("Fight: heavy attack", GLFW_KEY_E, 5), FIGHT_GUARD("Fight: guard (hold) / evade (press + direction)", GLFW_KEY_R, 5),
        FIGHT_GRAPPLE("Fight: grapple / reversal", GLFW_KEY_G, 5), FIGHT_POSITION("Fight: change position (in a hold)", GLFW_KEY_LEFT_CONTROL, 5),
        FIGHT_STRUGGLE("Fight: struggle free (held: press repeatedly)", GLFW_KEY_F, 5);
        public final String title; public final int defaultKey, context;
        /** The controls Settings lists, in order. */
        public static java.util.List<Action> listed() { return java.util.List.of(values()); }
        Action(String title, int key) { this(title, key, 0); }
        Action(String title, int key, int context) { this.title = title; defaultKey = key; this.context = context; }
    }
    public final Map<Action, Integer> keys = new java.util.EnumMap<>(Action.class);
    public float master = 1, sfx = 1, voice = 1, ambience = 0.8f, ui = 0.8f, music = 0.8f;
    public float sensitivity = 1, fov = 70, renderScale = 1;
    public int quality = 1, targetFps = 60;
    public boolean fullscreen, vsync = true, autoScale = true, reducedMotion, subtitles = true, invertY, toggleCrouch, toggleSprint, toggleAim, hudAlways, highContrast;
    /** (0.4.0) The bloom's strength (0..2, 1 as authored), the depth of field (0 off, 1 subtle, 2 cinematic), the volumetric light. */
    public float bloom = 1f;
    public int depthOfField = 0;
    public boolean volumetrics = true;
    /** (DarkProject) The interface text size (0.8 to 1.6): DevCity's HUD, its prompts and lists scale with it. */
    public float textScale = 1f;
    /**
     * The settings format: 2 (Alpha 0.0.0.2) moved Crouch to Left Control; 3 (Alpha 0.0.0.3) moved cover to Left Alt and the
     * phone to Up Arrow; 4 (Alpha 0.0.0.4) laid out KLASP - F interact and positive, E negative, G special - and moved
     * Holster to X; 5 (Alpha 0.0.1.3) gave the fistfight its keys and repaired Crouch and Turn Around where an older
     * save had traded them onto each other's chords.
     */
    public static final int VERSION = 5;
    public int version = VERSION;
    public Preferences() { for (Action a : Action.values()) keys.put(a, a.defaultKey); }

    /** Keyboard and mouse chords are stored as a key plus GLFW modifier bits; legacy key-only saves still work. */
    public boolean bind(Action action, int binding) {
        int key = binding & 0xffff, mods = binding >>> 16;
        boolean mouse = key >= astratto.platform.Input.MOUSE_OFFSET && key <= astratto.platform.Input.MOUSE_OFFSET + GLFW_MOUSE_BUTTON_LAST;
        if ((!mouse && (key < GLFW_KEY_SPACE || key > GLFW_KEY_LAST)) || (key == GLFW_KEY_ESCAPE && action != Action.MENU) || (mods & ~15) != 0) return false;
        int previous = keys.get(action);
        for (Action a : Action.values()) if (a != action && a.context == action.context && keys.get(a) == binding) keys.put(a, previous);
        keys.put(action, binding); return true;
    }
    static boolean valid(Action action, int binding) {
        int key = binding & 0xffff, mods = binding >>> 16;
        boolean mouse = key >= astratto.platform.Input.MOUSE_OFFSET && key <= astratto.platform.Input.MOUSE_OFFSET + GLFW_MOUSE_BUTTON_LAST;
        return (mouse || key >= GLFW_KEY_SPACE && key <= GLFW_KEY_LAST) && (key != GLFW_KEY_ESCAPE || action == Action.MENU) && (mods & ~15) == 0;
    }
    public static boolean modifier(int key) { return key >= GLFW_KEY_LEFT_SHIFT && key <= GLFW_KEY_RIGHT_SUPER; }
    public static int modifiers(astratto.platform.Input in) {
        return (in.keyDown(GLFW_KEY_LEFT_SHIFT) || in.keyDown(GLFW_KEY_RIGHT_SHIFT) ? GLFW_MOD_SHIFT : 0)
                | (in.keyDown(GLFW_KEY_LEFT_CONTROL) || in.keyDown(GLFW_KEY_RIGHT_CONTROL) ? GLFW_MOD_CONTROL : 0)
                | (in.keyDown(GLFW_KEY_LEFT_ALT) || in.keyDown(GLFW_KEY_RIGHT_ALT) ? GLFW_MOD_ALT : 0)
                | (in.keyDown(GLFW_KEY_LEFT_SUPER) || in.keyDown(GLFW_KEY_RIGHT_SUPER) ? GLFW_MOD_SUPER : 0);
    }
    public boolean down(astratto.platform.Input in, Action a) {
        int binding = keys.get(a), mods = binding >>> 16;
        return in.keyDown(binding & 0xffff) && (modifiers(in) & mods) == mods;
    }
    public boolean pressed(astratto.platform.Input in, Action a) {
        if (!down(in, a)) return false;
        int binding = keys.get(a), mods = binding >>> 16;
        if (in.keyPressed(binding & 0xffff)) return true;
        int[] bits = {GLFW_MOD_SHIFT, GLFW_MOD_CONTROL, GLFW_MOD_ALT, GLFW_MOD_SUPER};
        int[] left = {GLFW_KEY_LEFT_SHIFT, GLFW_KEY_LEFT_CONTROL, GLFW_KEY_LEFT_ALT, GLFW_KEY_LEFT_SUPER};
        int[] right = {GLFW_KEY_RIGHT_SHIFT, GLFW_KEY_RIGHT_CONTROL, GLFW_KEY_RIGHT_ALT, GLFW_KEY_RIGHT_SUPER};
        for (int i = 0; i < bits.length; i++) if ((mods & bits[i]) != 0 && (in.keyPressed(left[i]) || in.keyPressed(right[i]))) return true;
        return false;
    }
    /** A tap is resolved on release, after chords using the same key get first refusal.
     * GLFW may deliver both edges in a single poll when a frame takes longer than a tap. */
    public static final class CoverTap {
        private boolean pending;
        private float held;

        public boolean poll(Preferences prefs, astratto.platform.Input in, float dt, boolean blocked) {
            int binding = prefs.keys.get(Action.COVER);
            int key = binding & 0xffff;
            boolean tap = in.keyPressed(key) && in.keyReleased(key)
                    && (modifiers(in) & (binding >>> 16)) == (binding >>> 16);
            if (blocked || chord(prefs, in, Action.QUICK_TURN, key) || chord(prefs, in, Action.FULLSCREEN, key)) {
                pending = false;
                return false;
            }
            if (tap || prefs.pressed(in, Action.COVER)) { pending = true; held = 0; }
            if (!pending) return false;
            if (in.keyReleased(key)) {
                pending = false;
                return held <= 0.6f;
            }
            held += dt;
            if (held > 0.6f || !prefs.down(in, Action.COVER)) pending = false;
            return false;
        }

        private boolean chord(Preferences prefs, astratto.platform.Input in, Action action, int key) {
            if (prefs.pressed(in, action)) return true;
            int binding = prefs.keys.get(action);
            // Alt may have been released by the time the input queue is read.
            return (key == GLFW_KEY_LEFT_ALT || key == GLFW_KEY_RIGHT_ALT)
                    && ((binding >>> 16) & GLFW_MOD_ALT) != 0
                    && in.keyPressed(binding & 0xffff);
        }
    }

    public boolean released(astratto.platform.Input in, Action a) {
        int binding = keys.get(a);
        return in.keyReleased(binding & 0xffff);
    }
    public String label(Action action) { return keyLabel(keys.get(action)); }
    public static String keyLabel(int binding) {
        int key = binding & 0xffff, mods = binding >>> 16;
        String name = key >= astratto.platform.Input.MOUSE_OFFSET ? "Mouse " + (key - astratto.platform.Input.MOUSE_OFFSET + 1)
                : key >= GLFW_KEY_F1 && key <= GLFW_KEY_F25 ? "F" + (key - GLFW_KEY_F1 + 1)
                : switch (key) {
                    case GLFW_KEY_SPACE -> "Space"; case GLFW_KEY_TAB -> "Tab"; case GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> "Enter";
                    case GLFW_KEY_ESCAPE -> "Esc"; case GLFW_KEY_BACKSPACE -> "Backspace"; case GLFW_KEY_DELETE -> "Del"; case GLFW_KEY_INSERT -> "Ins";
                    case GLFW_KEY_HOME -> "Home"; case GLFW_KEY_END -> "End";
                    case GLFW_KEY_LEFT_CONTROL, GLFW_KEY_RIGHT_CONTROL -> "Ctrl";
                    case GLFW_KEY_LEFT_SHIFT, GLFW_KEY_RIGHT_SHIFT -> "Shift";
                    case GLFW_KEY_LEFT_ALT, GLFW_KEY_RIGHT_ALT -> "Alt";
                    case GLFW_KEY_LEFT_SUPER, GLFW_KEY_RIGHT_SUPER -> "Super";
                    case GLFW_KEY_CAPS_LOCK -> "Caps Lock"; case GLFW_KEY_PAGE_UP -> "Page Up"; case GLFW_KEY_PAGE_DOWN -> "Page Down";
                    case GLFW_KEY_UP -> "Up"; case GLFW_KEY_DOWN -> "Down"; case GLFW_KEY_LEFT -> "Left"; case GLFW_KEY_RIGHT -> "Right";
                    default -> key >= 32 && key <= 96 ? String.valueOf((char)key) : "Key " + key;
                };
        return ((mods & GLFW_MOD_CONTROL) != 0 ? "Ctrl+" : "") + ((mods & GLFW_MOD_ALT) != 0 ? "Alt+" : "")
                + ((mods & GLFW_MOD_SHIFT) != 0 ? "Shift+" : "") + ((mods & GLFW_MOD_SUPER) != 0 ? "Super+" : "") + name;
    }

    public void apply(Config c) {
        c.quality = quality; c.targetFps = targetFps; c.renderScale = renderScale; c.autoScale = autoScale; if (reducedMotion) c.motionBlur = false;
        c.bloom = bloom; c.volumetrics = volumetrics;
        c.dofMode = depthOfField; c.depthOfField = depthOfField > 0;
        // subtle: a small aperture, only what is well behind the focus softens; cinematic: a wide one, the blur generous
        c.aperture = depthOfField == 2 ? 9f : 3.2f; c.maxBlur = depthOfField == 2 ? 14f : 7f;
    }
    public void mix(astratto.bridge.CommandBuffer commands) { commands.audioMix(master, false, new float[]{sfx, music, voice, ambience, ui}, 0); }
    public Map<String, Object> data() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String name : new String[]{"master", "sfx", "voice", "ambience", "ui", "music", "sensitivity", "fov", "renderScale", "quality", "targetFps", "fullscreen", "vsync", "autoScale", "reducedMotion", "subtitles", "invertY", "toggleCrouch", "toggleSprint", "toggleAim", "hudAlways", "highContrast",
                "bloom", "depthOfField", "volumetrics", "textScale", "version"}) {
            try { m.put(name, getClass().getField(name).get(this)); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        }
        Map<String, Object> bindings = new LinkedHashMap<>(); keys.forEach((a, k) -> bindings.put(a.name(), k)); m.put("keys", bindings); return m;
    }
    public static Preferences from(Map<String, Object> m) {
        Preferences p = new Preferences();
        for (var entry : m.entrySet()) try {
            var f = Preferences.class.getField(entry.getKey()); Object v = entry.getValue();
            if (f.getType() == float.class && v instanceof Number n && Float.isFinite(n.floatValue())) f.setFloat(p, n.floatValue());
            else if (f.getType() == int.class && v instanceof Number n) f.setInt(p, n.intValue());
            else if (f.getType() == boolean.class && v instanceof Boolean b) f.setBoolean(p, b);
        } catch (ReflectiveOperationException ignored) { }
        p.master = clamp(p.master, 0, 1); p.sfx = clamp(p.sfx, 0, 1); p.voice = clamp(p.voice, 0, 1); p.ambience = clamp(p.ambience, 0, 1); p.ui = clamp(p.ui, 0, 1); p.music = clamp(p.music, 0, 1);
        p.sensitivity = clamp(p.sensitivity, 0.1f, 4); p.fov = clamp(p.fov, 50, 110); p.renderScale = clamp(p.renderScale, 0.5f, 1); p.quality = Math.max(0, Math.min(3, p.quality)); p.targetFps = Math.max(30, Math.min(144, p.targetFps));
        p.bloom = clamp(p.bloom, 0, 2); p.depthOfField = Math.max(0, Math.min(2, p.depthOfField)); p.textScale = clamp(p.textScale, 0.8f, 1.6f);
        Object bindings = m.get("keys");
        if (bindings instanceof Map<?, ?> map) {
            // load as-is (binding one by one cascaded swaps), then settle clashes
            for (Action a : Action.values()) if (map.get(a.name()) instanceof Number n && valid(a, n.intValue())) p.keys.put(a, n.intValue());
            for (Action a : Action.values()) for (Action b : Action.values())
                if (b.ordinal() > a.ordinal() && a.context == b.context && p.keys.get(a).equals(p.keys.get(b))) p.keys.put(b, b.defaultKey);
            if (map.get("QUICK_WHEEL") instanceof Number n && !map.containsKey("WEAPON_WHEEL")) p.bind(Action.WEAPON_WHEEL, n.intValue());   // renamed in format 4
        }
        if (!(m.get("version") instanceof Number)) p.version = 1;
        if (p.version < 2) {
            // Crouch is Left Control by default (Alpha 0.0.0.2): an older save's crouch key moves there, and whatever held
            // Left Control goes back to its own default
            for (Action a : Action.values()) if (a != Action.CROUCH && a.context == Action.CROUCH.context && p.keys.get(a) == Action.CROUCH.defaultKey) p.keys.put(a, a.defaultKey);
            p.keys.put(Action.CROUCH, Action.CROUCH.defaultKey);
        }
        if (p.version < 3) {
            for (Action a : Action.values()) if (a != Action.COVER && a.context == Action.COVER.context && p.keys.get(a) == Action.COVER.defaultKey) p.keys.put(a, a.defaultKey);
            p.keys.put(Action.COVER, Action.COVER.defaultKey);
            // the phone moved to Up Arrow
            for (Action a : Action.values()) if (a != Action.PHONE && a.context == Action.PHONE.context && p.keys.get(a) == Action.PHONE.defaultKey) p.keys.put(a, a.defaultKey);
            p.keys.put(Action.PHONE, Action.PHONE.defaultKey);
        }
        if (p.version < 4) {
            // KLASP: F, E and G take their semantic slots and Holster moves off F; anything else bound to one of
            // those keys goes back to its own default
            for (Action k : new Action[]{Action.INTERACT, Action.NEGATIVE, Action.SPECIAL, Action.SHEATHE}) {
                for (Action a : Action.values()) if (a != k && a.context == k.context && p.keys.get(a) == k.defaultKey) p.keys.put(a, a.defaultKey);
                p.keys.put(k, k.defaultKey);
            }
        }
        if (p.version < 5) {
            // old saves swapped Crouch onto Turn Around's chord. put both back.
            int crouch = p.keys.get(Action.CROUCH);
            if (crouch != Action.CROUCH.defaultKey && ((crouch >>> 16) != 0 || (crouch & 0xffff) == (Action.QUICK_TURN.defaultKey & 0xffff)) || (p.keys.get(Action.QUICK_TURN) >>> 16 & GLFW_MOD_CONTROL) != 0) {
                for (Action a : Action.values()) if (a != Action.CROUCH && a.context == 0 && p.keys.get(a) == Action.CROUCH.defaultKey) p.keys.put(a, a.defaultKey);
                p.keys.put(Action.CROUCH, Action.CROUCH.defaultKey);
                p.keys.put(Action.QUICK_TURN, Action.QUICK_TURN.defaultKey);
            }
        }
        p.version = VERSION;
        return p;
    }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
    public static Preferences load(Path path) { try { return from(Json.parseObject(Files.readString(path))); } catch (java.io.IOException | RuntimeException e) { return new Preferences(); } }
    public void save(Path path) {
        try { Files.createDirectories(path.toAbsolutePath().getParent()); Path temp = path.resolveSibling(path.getFileName() + ".tmp"); Files.writeString(temp, Json.write(data())); Files.move(temp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        catch (java.io.IOException e) { System.err.println("Could not save preferences: " + e.getMessage()); }
    }
}
