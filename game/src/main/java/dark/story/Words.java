package dark.story;

import java.util.*;
import rpg.Rpg;
import rpg.ui.Ui2D;

/** Hoodie: what a mission writes on the screen. One line down the bottom, a big one in the middle, a tip up top, counters on the right. */
final class Words {
    private record Line(String text, double from, double till) { boolean up(double t) { return t >= from && t < till; } }
    /** One of everybody's variables, up on the screen till somebody takes it down. how: TIMER_UP, TIMER_DOWN, COUNTER_DISPLAY_NUMBER or _BAR. */
    record Watch(String of, String how, String label) {}

    private final Rpg g; private final Story story; private Line now, big, tip; private final ArrayDeque<Line> next = new ArrayDeque<>();
    final Map<String, Watch> watching = new LinkedHashMap<>(); private final Map<String, Integer> beeps = new HashMap<>(); private final Map<String, Float> left = new HashMap<>(); private int beeped = -1;
    Words(Rpg g, Story story) { this.g = g; this.story = story; }

    /** What's under each key in missions/text. Hoodie: first take of the new intro, twenty people on a pier all saying "INT_A" to each other. */
    private static final Map<String, String> LINES = new HashMap<>();
    static { try (var in = Words.class.getResourceAsStream("/data/lines.json")) { astratto.util.Json.parseObject(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).forEach((k, v) -> LINES.put(k, v.toString())); } catch (java.io.IOException e) { throw new IllegalStateException(e); } }
    /** Out of somebody's mouth: no quotation marks round it. */
    static String spoken(String s) { s = plain(s); return s.length() > 2 && s.startsWith("\"") && s.endsWith("\"") ? s.substring(1, s.length() - 1) : s; }
    /** Curly quotes to straight ones, and the color marks out of it. */
    static String plain(String s) { s = LINES.getOrDefault(s.toUpperCase(Locale.ROOT), s); return s.replace('\u201C', '"').replace('\u201D', '"').replace('\u2019', '\'').replaceAll("~[a-zA-Z]~", "").strip(); }
    static String with(String s, Object... n) { s = LINES.getOrDefault(s.toUpperCase(Locale.ROOT), s); for (Object x : n) s = s.replaceFirst("~1~", String.valueOf(x)); return plain(s); }

    void print(String s, float secs, boolean waits) { var l = new Line(s, g.time, g.time + secs); if (waits && now != null && now.up(g.time)) next.add(new Line(s, 0, secs)); else { now = l; if (!waits) next.clear(); } }
    void big(String s, float secs) { big = new Line(s, g.time, g.time + secs); }
    void tip(String s) { tip = s == null ? null : new Line(s, g.time, g.time + Math.clamp(2 + s.length() * .07, 4, 12)); }
    /** Just the one, wherever it is. */
    void drop(String s) { if (now != null && now.text.equals(s)) now = null; if (big != null && big.text.equals(s)) big = null; if (tip != null && tip.text.equals(s)) tip = null; next.removeIf(l -> l.text.equals(s)); }
    void clear() { now = big = null; next.clear(); }
    void watch(String of, String how, String label) { watching.put(of, new Watch(of, how, label)); left.remove(of); }
    void unwatch(String of) { watching.remove(of); beeps.remove(of); left.remove(of); }
    void beep(String of, int secs) { beeps.put(of, secs); }
    String line() { return now == null || !now.up(g.time) ? "" : now.text; }

    /** Timers count by themselves, in thousandths, the way a script's own two do. */
    void update(int ms) {
        if (now != null && !now.up(g.time)) now = null; if (now == null && !next.isEmpty()) { var l = next.poll(); now = new Line(l.text, g.time, g.time + l.till); }
        for (var w : List.copyOf(watching.values())) if (w.how.startsWith("TIMER")) {
            int was = story.get(w.of).intValue(), is = Math.max(0, was + (w.how.equals("TIMER_DOWN") ? -ms : ms)); story.set(w.of, is);
            if (w.how.equals("TIMER_DOWN") && beeps.containsKey(w.of) && is / 1000 != was / 1000 && is / 1000 < beeps.get(w.of) && g.sfx != null) g.sfx.ui("ui.tick", .7f);
        }
    }

    void draw(Ui2D ui, int w, int h) {
        double t = g.time; float s = h / 1080f;
        if (now != null && now.up(t)) wrapped(ui, now.text, w / 2f, h - 190 * s, 34 * s, w * .62f, 0xFFF1EBDD);
        if (big != null && big.up(t)) { float a = (float) Math.clamp(Math.min((t - big.from) * 4, (big.till - t) * 2), 0, 1); wrapped(ui, big.text, w / 2f, h * .36f, 84 * s, w * .8f, (int) (255 * a) << 24 | 0xF2D34A); }
        if (tip != null && tip.up(t)) { var l = fold(ui, tip.text, 25 * s, 430 * s); ui.rect(36 * s, 36 * s, 470 * s, (26 + l.size() * 34) * s, 0xC0101214); for (int i = 0; i < l.size(); i++) ui.text(l.get(i), 56 * s, (48 + i * 34) * s, 25 * s, 0xFFF1EBDD); }
        float y = h * .30f;
        for (var x : watching.values()) {
            int n = story.get(x.of).intValue(); String v = x.how.startsWith("TIMER") ? "%d:%02d".formatted(n / 60000, n / 1000 % 60) : String.valueOf(n); float r = w - 60 * s;
            if (!x.label.isEmpty()) ui.text(x.label, r - 300 * s, y, 26 * s, 0xFFF1EBDD);
            if (x.how.endsWith("_BAR")) { ui.rect(r - 130 * s, y + 5 * s, 130 * s, 18 * s, 0xA0000000); ui.rect(r - 128 * s, y + 7 * s, 126 * s * Math.clamp(n, 0, 100) / 100f, 14 * s, 0xFFF2D34A); } else ui.text(v, r - ui.width(v, 30 * s), y - 2 * s, 30 * s, 0xFFF2D34A);
            y += 42 * s;
        }
    }
    private static List<String> fold(Ui2D ui, String text, float size, float room) {
        var out = new ArrayList<String>(); var b = new StringBuilder(); for (String w : text.split(" ")) { if (!b.isEmpty() && ui.width(b + " " + w, size) > room) { out.add(b.toString()); b.setLength(0); } b.append(b.isEmpty() ? "" : " ").append(w); } if (!b.isEmpty()) out.add(b.toString()); return out;
    }
    private static void wrapped(Ui2D ui, String text, float cx, float y, float size, float room, int ink) {
        var l = fold(ui, text, size, room); y -= (l.size() - 1) * size * 1.2f; for (String x : l) { float at = cx - ui.width(x, size) / 2; ui.text(x, at + size * .06f, y + size * .06f, size, ink & 0xFF000000); ui.text(x, at, y, size, ink); y += size * 1.2f; }
    }

    Map<String, Object> save() { var m = new LinkedHashMap<String, Object>(); watching.forEach((k, w) -> m.put(k, List.of(w.how, w.label, beeps.getOrDefault(k, 0)))); return m; }
    void load(Map<String, Object> m) { clear(); tip = null; watching.clear(); beeps.clear(); m.forEach((k, v) -> { var l = (List<?>) v; watching.put(k, new Watch(k, (String) l.get(0), (String) l.get(1))); if (((Number) l.get(2)).intValue() > 0) beeps.put(k, ((Number) l.get(2)).intValue()); }); }
}
