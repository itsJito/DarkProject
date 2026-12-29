package rpg.audio;

import astratto.util.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Simon: every gun's sound comes out of data/gunsounds.json. This used to fade the tail out, put two echoes and more bass on
 * top, and everything came out like a kazoo in a drainpipe. Now it's the recording. Howard, John: flip a switch in the file
 * and you've got the old step back by itself.
 */
final class FirearmMix {
    static final class Switches { boolean fade, echo, bass, pitch; }
    static final Switches on = new Switches();
    private static final List<FirearmMix> ALL = new ArrayList<>();
    static {
        try (var in = FirearmMix.class.getResourceAsStream("/data/gunsounds.json")) {
            if (in == null) throw new IllegalStateException("data/gunsounds.json is missing");
            Map<?, ?> all = Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8)), s = (Map<?, ?>) all.get("switches");
            on.fade = yes(s, "fade"); on.echo = yes(s, "echo"); on.bass = yes(s, "bass"); on.pitch = yes(s, "pitch");
            for (var e : ((Map<?, ?>) all.get("guns")).entrySet()) ALL.add(new FirearmMix((String) e.getKey(), (Map<?, ?>) e.getValue()));
        } catch (IOException e) { throw new IllegalStateException("data/gunsounds.json: " + e.getMessage(), e); }
    }
    static List<FirearmMix> values() { return ALL; }
    private static boolean yes(Map<?, ?> m, String k) { return Boolean.TRUE.equals(m.get(k)); }
    private static double num(Object o) { return ((Number) o).doubleValue(); }

    final String name, source, under, hush;
    final float underGain, quiet, lows, highs;
    final int takes;
    final double rate, decay;
    final boolean crack;
    private FirearmMix(String name, Map<?, ?> m) {
        this.name = name; source = (String) m.get("close"); takes = (int) num(m.get("takes"));
        var u = (List<?>) m.get("under"); under = u == null ? null : (String) u.get(0); underGain = u == null ? 0 : (float) num(u.get(1));
        var w = (List<?>) m.get("was"); rate = num(w.get(0)); decay = num(w.get(1));
        hush = m.get("hush") instanceof String h ? h : "suppressed";   // which gun with a can on it. Howard, pistol rounds got their own now, it was one .22 for the whole wall
        quiet = m.get("quiet") == null ? 0 : (float) num(m.get("quiet")); crack = yes(m, "crack");
        var t = (List<?>) m.get("tone"); lows = t == null ? 1 : (float) Math.pow(10, num(t.get(0)) / 20); highs = t == null ? 1 : (float) Math.pow(10, num(t.get(1)) / 20);
    }

    static final float LOUD = .94f;
    private static int top(float[] w) { int at = 0; for (int i = 0; i < w.length; i++) if (Math.abs(w[i]) > Math.abs(w[at])) at = i; return at; }
    private static float[] level(float[] w, float to) { float p = Math.abs(w[top(w)]), k = to / Math.max(.001f, p); for (int i = 0; i < w.length; i++) w[i] *= k; return w; }
    /** Two real guns fired at once, lined up on the bang. Doing it any other way sounds like two guys who can't count. */
    static float[] layer(float[] a, float[] b, float gain) {
        if (b == null) return a;
        int pa = top(a), pb = top(b); float k = gain * Math.abs(a[pa]) / Math.max(.001f, Math.abs(b[pb])); if (a[pa] * b[pb] < 0) k = -k;
        float[] out = new float[Math.max(a.length, b.length - pb + pa)];
        for (int i = 0; i < out.length; i++) { int j = i - pa + pb; out[i] = (i < a.length ? a[i] : 0) + (j >= 0 && j < b.length ? b[j] * k : 0); }
        return out;
    }

    /** Seventeen real guns, twenty-seven on the shelf. This is what keeps the twins apart. */
    private float[] tone(float[] w) {
        float low = 0, mid = 0; for (int i = 0; i < w.length; i++) { low += .0281f * (w[i] - low); mid += .3f * (w[i] - mid); w[i] += (lows - 1) * low + (highs - 1) * (w[i] - mid); }
        return w;
    }

    /** The loud one. Left alone unless somebody's flipped a switch. */
    float[] report(float[] own, float[] second) {
        float[] w = tone(layer(own, second, underGain).clone());
        if (on.bass) Sfx.weight(w);
        return level(on.fade || on.echo || on.pitch ? old(w) : w, LOUD);
    }
    /** The same shot in a room. Every one of these was recorded in a field, so the field gets cut off and the room we're in does the rest. */
    static float[] inside(float[] shot) {
        int at = top(shot), hold = Sfx.RATE / 25, n = Math.min(shot.length, at + (int) (Sfx.RATE * .45f)); float[] w = Arrays.copyOf(shot, n);
        for (int i = at + hold; i < n; i++) w[i] *= (float) Math.exp(-(i - at - hold) / (Sfx.RATE * .06)) * Math.min(1, (n - i) / (Sfx.RATE * .02f));
        return w;
    }
    /**
     * With a can on it. No loud shot hiding underneath any more, that's what gave it away. It's the suppressed recording, and if
     * the round's faster than sound, the crack: a few milliseconds off the front of this gun's own recording, everything under
     * 1.5 kHz gone. Hoodie, that crack's a stand-in till we've got a real one.
     */
    float[] quiet(float[] own, float[] muffled) {
        float[] out = level(tone(muffled.clone()), 1);
        if (crack) {
            int from = Math.max(0, top(own) - Sfx.RATE / 500), n = Math.min(Sfx.RATE / 60, own.length - from), at = top(out); float[] c = new float[n]; float low = 0, low2 = 0;
            for (int i = 0; i < n; i++) { low += .193f * (own[from + i] - low); float h = own[from + i] - low; low2 += .193f * (h - low2); c[i] = (h - low2) * (float) Math.exp(-i / (Sfx.RATE * .004)) * Math.min(1, (n - i) / (Sfx.RATE * .002f)); }
            level(c, .8f); int start = Math.max(0, at - Sfx.RATE / 500); for (int i = 0; i < n && start + i < out.length; i++) out[start + i] += c[i];
        }
        return level(out, LOUD * (float) Math.pow(10, -quiet / 20));
    }

    /** The old fade, echoes and speed change, only for whoever wants to hear what was wrong. */
    private float[] old(float[] report) {
        double speed = on.pitch ? rate : 1; int count = (int) ((report.length - 1) / speed); if (on.fade) count = (int) Math.min(count, decay * Sfx.RATE * 2.5);
        float[] out = new float[count]; int near = (int) (Sfx.RATE * (.019 + .011 * decay)), far = (int) (Sfx.RATE * (.061 + .029 * decay)); float reflection = 0, distant = 0; double roll = Math.exp(-1 / (decay * Sfx.RATE)), envelope = 1;
        for (int i = 0; i < count; i++) {
            double pos = i * speed; int k = (int) pos; float dry = report[k] + (report[k + 1] - report[k]) * (float) (pos - k);
            reflection += .34f * ((i >= near ? out[i - near] : 0) - reflection); distant += .16f * ((i >= far ? out[i - far] : 0) - distant);
            out[i] = (float) ((dry * envelope + (on.echo ? .18f * reflection - .105f * distant : 0)) * (on.fade ? Math.min(1, (count - i) / (Sfx.RATE * .035)) : 1)); if (on.fade) envelope *= roll;
        }
        return out;
    }
}
