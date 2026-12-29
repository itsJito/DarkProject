package astratto.script;

import astratto.bridge.AstrattoNative;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.function.Consumer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * SERVELLO from Java: loads a main.ask and plays it. The machine's in the engine (native/src/script), this only carries
 * things back and forth. A game gives it one {@link Command} per number in its command table and calls {@link #tick}.
 */
public final class Servello implements AutoCloseable {
    public enum Answer { NO, YES, HOLD; public static Answer of(boolean yes) { return yes ? YES : NO; } }
    /** What a command came with. Numbers are Integer or Float, texts are String, and null is a variable it's supposed to fill in. */
    public record Call(int script, int op, Object... args) {
        public String text(int i) { return (String) args[i]; }
        public float number(int i) { return ((Number) args[i]).floatValue(); }
        public int whole(int i) { return ((Number) args[i]).intValue(); }
        public boolean yes(int i) { return whole(i) != 0; }
        /** A name or a number, whichever it was. */
        public boolean named(int i) { return args[i] instanceof String; }
        /** Puts something in the variable that's there. */
        public void give(int i, Number n) { args[i] = n; }
    }
    /** Does it, and says yes, no, or HOLD when it isn't done. Held ones get asked again every tick until they are. */
    public interface Command { Answer run(Call c); }
    public enum What { FAULT, BEGAN, ENDED, FAILED }
    public record News(What what, int script, String text) {}

    private long script; private final ByteBuffer io = MemoryUtil.memCalloc(AstrattoNative.SIZEOF_SCRIPT_IO).order(ByteOrder.nativeOrder());

    public Servello(byte[] ask) {
        if (!AstrattoNative.hasScripts()) { MemoryUtil.memFree(io); throw new IllegalStateException("this engine can't run scripts" + (AstrattoNative.reason().isEmpty() ? ", it's older than 2.13" : ": " + AstrattoNative.reason())); }
        ByteBuffer b = MemoryUtil.memAlloc(Math.max(1, ask.length)); b.put(0, ask);
        try (MemoryStack st = MemoryStack.stackPush()) { ByteBuffer d = data(st, MemoryUtil.memAddress(b), ask.length), why = st.calloc(8, 4); script = AstrattoNative.scriptCreate(MemoryUtil.memAddress(d), MemoryUtil.memAddress(why)); }
        finally { MemoryUtil.memFree(b); }
        if (script == 0) { MemoryUtil.memFree(io); throw new IllegalArgumentException("that's not an .ask file, or it's damaged"); }
        io.putInt(0, AstrattoNative.SIZEOF_SCRIPT_IO);
    }
    private static ByteBuffer data(MemoryStack st, long at, long bytes) { return st.calloc(8, AstrattoNative.SIZEOF_SCRIPT_DATA).order(ByteOrder.nativeOrder()).putLong(0, at).putLong(8, bytes); }
    private long live() { if (script == 0) throw new IllegalStateException("this script's closed"); return script; }
    private static void ok(int status, String what) { if (status < 0) throw new IllegalStateException(what + " (" + status + ")"); }

    /** Starts at a label, next tick. Its number, for {@link #stop}. */
    public int start(String label) { try (MemoryStack st = MemoryStack.stackPush()) { int id = AstrattoNative.scriptStart(live(), MemoryUtil.memAddress(st.UTF8(label))); ok(id, "can't start " + label); return id; } }
    public boolean stop(int which) { return AstrattoNative.scriptStop(live(), which) == 0; }

    /** The player died or got arrested: every mission drops what it's doing and goes to clean up. How many did. */
    public int interrupt() { return AstrattoNative.scriptInterrupt(live()); }

    /** One tick, all the way to nobody wanting anything. */
    public void tick(int ms, Map<Integer, Command> commands, Consumer<News> news) {
        io.putInt(4, Math.max(1, ms)).putInt(8, -1); long at = MemoryUtil.memAddress(io);
        while (true) {
            ok(AstrattoNative.scriptRun(live(), at), "the script wouldn't run"); int event = io.getInt(12), who = io.getInt(16);
            if (event == 0) return;
            if (event != 1) { news.accept(new News(What.values()[event - 2], who, MemoryUtil.memUTF8(io.getLong(32)))); continue; }
            int op = io.getInt(20); Object[] a = new Object[io.getInt(24)];
            for (int i = 0, o = 40; i < a.length; i++, o += 16) a[i] = switch (io.getInt(o)) { case 1 -> io.getInt(o + 4); case 2 -> io.getFloat(o + 4); case 3 -> null; default -> MemoryUtil.memUTF8(io.getLong(o + 8)); };
            Command c = commands.getOrDefault(op, q -> { throw new IllegalStateException("nobody does that one"); });
            Answer r; boolean[] out = new boolean[a.length]; for (int i = 0; i < a.length; i++) out[i] = a[i] == null;
            // a command that blows up takes its own script with it and nobody else's. Left alone it'd be asked again every tick for good
            try { r = c.run(new Call(who, op, a)); } catch (RuntimeException e) { if (script == 0) return; AstrattoNative.scriptStop(script, who); io.putInt(8, -1); news.accept(new News(What.FAULT, who, String.format("command %04X: %s", op, e.getMessage() == null ? e : e.getMessage()))); if (script == 0) return; continue; }
            if (script == 0) return; io.putInt(8, r.ordinal());
            for (int i = 0, o = 40; i < a.length; i++, o += 16) if (out[i] && a[i] instanceof Number n) { if (n instanceof Float || n instanceof Double) io.putInt(o, 2).putFloat(o + 4, n.floatValue()); else io.putInt(o, 1).putInt(o + 4, n.intValue()); }   // a command may have loaded a save and closed us
        }
    }

    public boolean has(String name) { try (MemoryStack st = MemoryStack.stackPush()) { return AstrattoNative.scriptGet(live(), MemoryUtil.memAddress(st.UTF8(name)), MemoryUtil.memAddress(st.calloc(8, 16))) == 0; } }
    public Number get(String name) {
        try (MemoryStack st = MemoryStack.stackPush()) { ByteBuffer v = st.calloc(8, 16).order(ByteOrder.nativeOrder()); ok(AstrattoNative.scriptGet(live(), MemoryUtil.memAddress(st.UTF8(name)), MemoryUtil.memAddress(v)), "no script uses " + name); return v.getInt(0) == 2 ? (Number) v.getFloat(4) : (Number) v.getInt(4); }
    }
    public void set(String name, Number n) {
        try (MemoryStack st = MemoryStack.stackPush()) {
            ByteBuffer v = st.calloc(8, 16).order(ByteOrder.nativeOrder()); if (n instanceof Float || n instanceof Double) v.putInt(0, 2).putFloat(4, n.floatValue()); else v.putInt(0, 1).putInt(4, n.intValue());
            ok(AstrattoNative.scriptSet(live(), MemoryUtil.memAddress(st.UTF8(name)), MemoryUtil.memAddress(v)), "no script uses " + name);
        }
    }
    public byte[] save() {
        try (MemoryStack st = MemoryStack.stackPush()) { ByteBuffer d = data(st, 0, 0); ok(AstrattoNative.scriptSave(live(), MemoryUtil.memAddress(d)), "the script wouldn't save"); byte[] b = new byte[(int) d.getLong(8)]; MemoryUtil.memByteBuffer(d.getLong(0), b.length).get(b); return b; }
    }
    /** False when it's no save, or damaged; then nothing's changed. */
    public boolean restore(byte[] saved) {
        ByteBuffer b = MemoryUtil.memAlloc(Math.max(1, saved.length)); b.put(0, saved);
        try (MemoryStack st = MemoryStack.stackPush()) { return AstrattoNative.scriptRestore(live(), MemoryUtil.memAddress(data(st, MemoryUtil.memAddress(b), saved.length))) == 0; } finally { MemoryUtil.memFree(b); }
    }
    @Override public void close() { if (script != 0) { AstrattoNative.scriptDestroy(script); script = 0; MemoryUtil.memFree(io); } }
}
