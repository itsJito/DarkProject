package astratto.console;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import astratto.bridge.AstrattoNative;
import org.lwjgl.system.MemoryUtil;
import static org.lwjgl.system.MemoryUtil.*;

/**
 * The developer console, which lives in the engine's C++ ({@code native/src/console}): commands, variables, aliases, binds,
 * scripts, history, Tab and the window. This is only the handle on it for anything written in Java. A game registers its own
 * commands with {@link #cmd} and {@link #var}, passes on the keyboard with {@link #input}, and paints what {@link #draw} says.
 * Everything runs on the thread that calls it, and only then: shut, it costs nothing.
 */
public final class DevConsole {
    /** A console variable. The engine has the real one, this copy is so a game can read it a thousand times a frame. */
    public static final class Var {
        public final String name, def, help; public String value; final Consumer<Var> changed;
        Var(String name, String def, String help, Consumer<Var> changed) { this.name = name; this.def = value = def; this.help = help; this.changed = changed; }
        public float f() { try { return Float.parseFloat(value); } catch (NumberFormatException e) { return 0; } }
        public int i() { return Math.round(f()); }
        public boolean on() { return f() != 0; }
    }
    /** Whoever can put a box and some words on the screen. */
    public interface Painter { void box(float x, float y, float w, float h, int argb); void words(String text, float x, float y, float size, int argb); }

    public static final int TEXT = 0xFFE6E6E0, ECHO = 0xFFB8C8D8, WARN = 0xFFFFB050, ERR = 0xFFFF6A5A, GOOD = 0xFF9AE07A, DIM = 0xFF9A9A94;
    private static final int COMMAND = 1, CHANGED = 2, RAN = 3, OFFER = 4;

    private final long console, io, view;
    private final Map<String, Consumer<String[]>> cmds = new TreeMap<>();
    private final Map<String, Var> vars = new TreeMap<>();
    private final Map<String, Function<String, List<String>>> completers = new TreeMap<>();
    /** Key name (lower case, as the host names its keys) to command line. A copy, looked at every frame. */
    public final Map<String, String> binds = new LinkedHashMap<>();
    public boolean open;
    /** Where scripts are read from and the config written. */
    public Path cfgDir = Path.of("cfg"); private Path told;
    /** Told of every command line run (name, the whole line): a host may log it. */
    public BiConsumer<String, String> onRun;
    /** Told when the console opens or closes (a host may play a sound, pause, release the mouse). */
    public Consumer<Boolean> onToggle;

    public DevConsole(String engineName, String engineVersion, String nativeInfo) {
        if (!AstrattoNative.hasConsole()) throw new IllegalStateException("this engine library has no console in it (interface 2.12), " + AstrattoNative.reason());
        ByteBuffer a = memUTF8(engineName + " " + engineVersion), b = memUTF8(nativeInfo == null ? "" : nativeInfo);
        try { console = AstrattoNative.consoleCreate(memAddress(a), memAddress(b)); } finally { memFree(a); memFree(b); }
        if (console == NULL) throw new IllegalStateException("no memory for a console");
        long i = io = nmemCallocChecked(1, AstrattoNative.SIZEOF_CONSOLE_IO), v = view = nmemCallocChecked(1, AstrattoNative.SIZEOF_CONSOLE_VIEW), c = console; memPutInt(io, AstrattoNative.SIZEOF_CONSOLE_IO); memPutInt(view, AstrattoNative.SIZEOF_CONSOLE_VIEW);
        CLEANER.register(this, () -> { AstrattoNative.consoleDestroy(c); nmemFree(i); nmemFree(v); });
        var("console_filter", "", "Show only console lines containing this text (empty: all).");
    }
    private static final java.lang.ref.Cleaner CLEANER = java.lang.ref.Cleaner.create();
    private interface With { int go(long text); }
    private static int with(String s, With w) { ByteBuffer b = memUTF8(s); try { return w.go(memAddress(b)); } finally { MemoryUtil.memFree(b); } }

    // ------------------------------------------------------------------ what there is to type
    public Var var(String name, String def, String help) { return var(name, def, help, null); }
    public Var var(String name, String def, String help, Consumer<Var> changed) { Var v = new Var(name, def, help, changed); vars.put(low(name), v); with(name, n -> with(def, d -> with(help, h -> AstrattoNative.consoleVariable(console, n, d, h)))); return v; }
    public void cmd(String name, String help, Consumer<String[]> run) { cmds.put(low(name), run); with(name, n -> with(help, h -> AstrattoNative.consoleCommand(console, n, h))); }
    /** A completer for a command's first argument: given what has been typed of it, the candidates. */
    public void completer(String cmd, Function<String, List<String>> c) { completers.put(low(cmd), c); }
    public Var get(String name) { return vars.get(low(name)); }
    public float f(String name) { Var v = get(name); return v == null ? 0 : v.f(); }
    public boolean on(String name) { Var v = get(name); return v != null && v.on(); }
    public void set(String name, String value) { Var v = get(name); if (v == null) return; with(name, n -> with(value, x -> AstrattoNative.consoleSet(console, n, x))); changed(v, value); }
    private static void changed(Var v, String value) { v.value = value; if (v.changed != null) v.changed.accept(v); }
    private static String low(String s) { return s.toLowerCase(Locale.ROOT); }

    // ------------------------------------------------------------------ running
    /** Runs a line (several commands may be separated by ';'). From the prompt it is echoed and remembered. */
    public void run(String line, boolean typed) { folder(); pump(with(line, l -> AstrattoNative.consoleRun(console, l, typed ? 1 : 0))); }
    /** A key was pressed in play: its bind, if any. */
    public void key(String name) { folder(); pump(with(name, n -> AstrattoNative.consoleKey(console, n))); }
    /** The startup scripts, if there are any (cfg/config.cfg, then cfg/autoexec.cfg). */
    public void autoexec() { folder(); pump(AstrattoNative.consoleStartup(console)); }
    private void folder() { if (cfgDir.equals(told)) return; told = cfgDir; with(cfgDir.toString(), p -> AstrattoNative.consoleFolder(console, p)); }
    /** Does what the engine hands over until that line's done. Copies first: a command may well run another one in here. */
    private void pump(int mark) {
        if (mark < 0) return;
        while (AstrattoNative.consoleNext(console, mark, io) == 0) {
            int event = memGetInt(io + 4); if (event == 0) break; String name = memUTF8(memGetAddress(io + 8)), line = memUTF8(memGetAddress(io + 16));
            switch (event) {
                case COMMAND -> {
                    String[] a = new String[memGetInt(io + 24)]; long at = memGetAddress(io + 32); for (int i = 0; i < a.length; i++) a[i] = memUTF8(memGetAddress(at + 8L * i));
                    try { cmds.get(low(name)).accept(a); } catch (RuntimeException e) { print(name + ": " + e.getMessage(), ERR); }
                    if (onRun != null) onRun.accept(name, line);
                }
                case CHANGED -> { Var v = get(name); if (v != null) changed(v, line); }
                case RAN -> { if (onRun != null) onRun.accept(name, line); }
                case OFFER -> { var c = completers.get(name); String l = c == null ? "" : String.join("\n", c.apply(line)); with(l, x -> AstrattoNative.consoleOffer(console, x)); }
                default -> { }
            }
        }
        binds.clear(); for (String l : list(2)) { int t = l.indexOf('\t'); if (t > 0) binds.put(l.substring(0, t), l.substring(t + 1)); }
    }
    public void print(String s, int color) { with(String.valueOf(s), t -> AstrattoNative.consolePrint(console, t, color)); }

    // ------------------------------------------------------------------ the window
    public void toggle() { open = AstrattoNative.consoleToggle(console) == 1; if (onToggle != null) onToggle.accept(open); }
    public void close() { if (open) toggle(); }
    /** The keyboard while it's open: what was typed, and which of the keys that aren't letters. */
    public void input(String typed, boolean enter, boolean backspace, boolean up, boolean down, boolean tab, int page) {
        if (typed.isEmpty() && !enter && !backspace && !up && !down && !tab && page == 0) return;
        folder(); int keys = (enter ? 1 : 0) | (backspace ? 2 : 0) | (up ? 4 : 0) | (down ? 8 : 0) | (tab ? 16 : 0); pump(with(typed, t -> AstrattoNative.consoleInput(console, t, keys, page)));
    }
    /** Every frame. The engine lays it out, somebody with a brush paints it. */
    public void draw(Painter p, float w, float h, float dt) {
        memPutFloat(view + 4, w); memPutFloat(view + 8, h); memPutFloat(view + 12, dt); if (AstrattoNative.consoleDraw(console, view) != 0) return;
        int n = memGetInt(view + 16); long at = memGetAddress(view + 24);
        for (int i = 0; i < n; i++, at += AstrattoNative.SIZEOF_CONSOLE_PAINT) { float x = memGetFloat(at), y = memGetFloat(at + 4), ww = memGetFloat(at + 8), hh = memGetFloat(at + 12); int c = memGetInt(at + 16); long t = memGetAddress(at + 24); if (t == NULL) p.box(x, y, ww, hh, c); else p.words(memUTF8(t), x, y, hh, c); }
    }

    // ------------------------------------------------------------------ asking
    private List<String> list(int what) { long t = AstrattoNative.consoleText(console, what); var l = new ArrayList<String>(); if (t != NULL) for (String s : memUTF8(t).split("\n")) if (!s.isEmpty()) l.add(s); return l; }
    public List<String> names() { return list(0); }
    /** The names the prompt's first word could become. */
    public List<String> matches() { return list(1); }
    public String inputText() { long t = AstrattoNative.consoleText(console, 4); return t == NULL ? "" : memUTF8(t); }
    /** A line of the scrollback, 0 the newest, null past the oldest. */
    public String line(int back) { long t = AstrattoNative.consoleLine(console, back); return t == NULL ? null : memUTF8(t); }
    public boolean isVar(String name) { return vars.containsKey(low(name)); }

    // ------------------------------------------------------------------ helpers for a game's own commands
    public String suggestion(String name) { String best = null; int bd = 3; for (String c : names()) { int d = distance(c, name); if (d < bd) { bd = d; best = c; } } return best == null ? "" : " - did you mean '" + best + "'?"; }
    public static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1]; for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) { cur[0] = i; for (int j = 1; j <= b.length(); j++) cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1)); int[] t = prev; prev = cur; cur = t; }
        return prev[b.length()];
    }
    public static String join(String[] a, int from) { return String.join(" ", java.util.Arrays.copyOfRange(a, Math.min(from, a.length), a.length)); }
    public static float num(String s, float def) { try { return Float.parseFloat(s); } catch (NumberFormatException e) { return def; } }
}
