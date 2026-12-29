package rpg.ui;

import java.util.ArrayList;
import java.util.List;

/** The one look everything you're told comes in: a dark square slab with a bar down its side. Bold says what, plain says the rest. */
public final class Cue {
    private Cue() {}
    public static final int INK = 0xE80B1017, HEAD = 0xF0121A24, TEXT = 0xFFEFF3F8, MUTED = 0xFF9BABBC, OFF = 0xFF7A8795, RULE = 0x30FFFFFF;
    public static final int BLUE = 0xFF8FC7FF, GREEN = 0xFF7FD69A, AMBER = 0xFFFFC46B, RED = 0xFFFF6A5C;

    /** Black box, white edge, for whoever can't read gray on a sunset. Settings sets it. */
    public static boolean contrast;
    public static void slab(Ui2D ui, float x, float y, float w, float h, int hue) {
        if (!contrast) ui.rect(x + 3, y + 4, w, h, 0x50000000); else ui.rect(x - 2, y - 2, w + 4, h + 4, TEXT);
        ui.rect(x, y, w, h, contrast ? 0xFF000000 : INK);
        ui.rect(x, y, 4, h, hue);
    }
    /** The strip along the top that carries the title. */
    public static void head(Ui2D ui, float x, float y, float w, float h) { ui.rect(x + 4, y, w - 4, h, HEAD); ui.rect(x + 4, y + h - 1, w - 4, 1, RULE); }
    public static void bar(Ui2D ui, float x, float y, float w, float h, float v, int hue) { ui.rect(x, y, w, h, 0xFF263140); ui.rect(x, y, w * Math.max(0, Math.min(1, v)), h, hue); }
    /** One line of an answer list. True: picked. */
    public static void choice(Ui2D ui, float x, float y, float w, float h, boolean hot) { ui.rect(x, y, w, h, hot ? 0xFF2C3E52 : 0xB01A2430); if (hot) ui.rect(x, y, 3, h, BLUE); }

    /** Sets a line, squeezing it a bit if it has to. Only a hopeless one gets cut. Returns how wide it came out. */
    public static float line(Ui2D ui, Ui2D.Face f, String s, float x, float y, float size, float room, int argb) {
        float z = size(ui, f, s, size, room);
        s = cut(ui, f, s, z, room);
        ui.text(f, s, x, y + (size - z) * .6f, z, argb);
        return ui.width(f, s, z);
    }
    public static float right(Ui2D ui, Ui2D.Face f, String s, float x, float y, float size, float room, int argb) {
        float z = size(ui, f, s, size, room), w = ui.width(f, s, z);
        return line(ui, f, s, x - Math.min(w, room), y, size, room, argb);
    }
    public static float size(Ui2D ui, Ui2D.Face f, String s, float size, float room) { float w = ui.width(f, s, size); return w <= room ? size : Math.max(size * .74f, size * room / w - .01f); }
    public static String cut(Ui2D ui, Ui2D.Face f, String s, float size, float room) {
        if (ui.width(f, s, size) <= room + .5f) return s;
        int end = s.length();
        while (end > 0 && ui.width(f, s.substring(0, end).stripTrailing() + "...", size) > room) end = s.offsetByCodePoints(end, -1);
        return s.substring(0, end).stripTrailing() + "...";
    }
    public static List<String> wrap(Ui2D ui, Ui2D.Face f, String s, float size, float room) {
        var out = new ArrayList<String>();
        for (String para : s.split("\n")) {
            String line = "";
            for (String word : para.split(" ")) {
                String t = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && ui.width(f, t, size) > room) { out.add(line); line = word; } else line = t;
            }
            out.add(line);
        }
        return out;
    }
    /** Can't: a circle with a line through it. */
    public static void no(Ui2D ui, float cx, float cy, float r, int hue) { ui.ring(cx, cy, r, 1.7f, hue); ui.line(cx - r * .66f, cy + r * .66f, cx + r * .66f, cy - r * .66f, 1.7f, hue); }
    /** Watch out. */
    public static void alert(Ui2D ui, float cx, float cy, float r, int hue) {
        ui.tri(cx - r * 1.12f, cy + r * .9f, cx + r * 1.12f, cy + r * .9f, cx, cy - r, hue);
        ui.rect(cx - 1, cy - r * .35f, 2, r * .65f, 0xFF10161E); ui.rect(cx - 1, cy + r * .48f, 2, 2, 0xFF10161E);
    }
    public static void info(Ui2D ui, float cx, float cy, float r, int hue) { ui.ring(cx, cy, r, 1.7f, hue); ui.rect(cx - 1, cy - r * .1f, 2, r * .6f, hue); ui.rect(cx - 1, cy - r * .5f, 2, 2, hue); }
}
