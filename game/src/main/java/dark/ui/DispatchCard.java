package dark.ui;

import dark.law.Dispatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ui.Fragment;
import rpg.ui.Ui2D;

/**
 * The police radio, top left, out of the way of everything you're shooting at. It types while they talk, the words that
 * matter light up in the colour they're about, and the little figure gets dressed as they describe it.
 */
final class DispatchCard extends Fragment {
    private static final float W = 432, PAD = 14, HEAD = 30, FIG = 74, SIZE = 15, LINE = 20;
    private static final int INK = 0xE80B1017, INK2 = 0xF0121A24, RED = 0xFF3B3B, BLUE = 0x3D7BFF, TEXT = 0xFFEFF3F8, MUTED = 0xFF8FA0B3;
    private final Rpg g;
    private Dispatch.Call laid; private final List<int[]> lines = new ArrayList<>();
    DispatchCard(Rpg g) { super("city.dispatch"); this.g = g; fadeIn = .05f; fadeOut = .05f; }
    private Dispatch.Call call() { return g.city.dispatch.now; }
    @Override protected boolean active() { return call() != null && g.player.alive && hud.scene == rpg.ui.Hud.Scene.WORLD && hud.win == rpg.ui.Hud.Win.NONE && hud.dialog == null; }
    @Override public float width() { return W; }
    @Override public float height() { Dispatch.Call c = call(); return c == null || laid != c ? 150 : tall(c); }
    private boolean drawn(Dispatch.Call c) { return c.figure.containsKey("head") || c.figure.containsKey("top") || c.figure.containsKey("legs"); }
    private float tall(Dispatch.Call c) { return Math.max(drawn(c) ? 134 : 0, HEAD + 12 + lines.size() * LINE + 14); }

    private void lay(Ui2D ui, Dispatch.Call c) {
        laid = c; lines.clear();
        float room = W - PAD * 2 - (drawn(c) ? FIG : 0); int from = 0, gap = -1;
        for (int i = 0; i <= c.text.length(); i++) {
            if (i < c.text.length() && c.text.charAt(i) != ' ') continue;
            if (ui.width(ui.body, c.text.substring(from, i), SIZE) > room && gap > from) { lines.add(new int[]{from, gap}); from = gap + 1; }
            gap = i;
        }
        lines.add(new int[]{from, c.text.length()});
    }

    @Override public void draw(Ui2D ui, float x, float y) {
        Dispatch.Call c = call(); if (c == null || c.card == null) return;
        if (laid != c) lay(ui, c);
        boolean calm = hud.settings != null && hud.settings.values.reducedMotion;
        var f = c.card.at((float) (g.time - c.start), calm);
        float a = ui.alpha, h = tall(c), oh = HEAD + (h - HEAD) * f.open() * f.out();
        ui.alpha = a * Math.min(f.open() * 1.6f, 1) * f.out();
        x -= f.slide() * 18;   // in from the side, never off the glass
        // the slab, and a light bar down the side of it
        ui.rect(x + 3, y + 4, W, oh, 0x50000000);
        ui.rect(x, y, W, oh, INK); ui.rect(x, y, W, HEAD, INK2);
        ui.rect(x, y, 4, oh / 2, argb(RED, .35f + .65f * f.left())); ui.rect(x, y + oh / 2, 4, oh / 2, argb(BLUE, .35f + .65f * f.right()));
        ui.rect(x + 4, y, 60, HEAD, argb(RED, .10f * f.left())); ui.rect(x + 4, y, 60, HEAD, argb(BLUE, .14f * f.right()));
        ui.rect(x, y + HEAD - 1, W, 1, 0x30FFFFFF);
        ui.text(ui.menu, c.dept.toUpperCase() + " DISPATCH", x + PAD + 2, y + 8, 14, TEXT);
        String tag = switch (c.kind) { case REPORT -> c.tier >= 4 ? "PRIORITY 1" : c.tier >= 2 ? "PRIORITY 2" : "NEW CALL"; case UPDATE -> "UPDATE"; case NAMED -> "ID"; case CONTACT -> "VISUAL"; case LOST -> "LOST"; case RAISE -> "UPGRADE"; case CLEAR -> "CODE 4"; };
        int hue = switch (c.kind) { case CLEAR -> 0xFF7FD69A; case LOST, UPDATE, NAMED -> 0xFFFFC46B; default -> c.tier >= 2 ? 0xFFFF6A5C : 0xFF8FC7FF; };
        float tw = ui.width(ui.menu, tag, 11);
        ui.rect(x + W - PAD - tw - 12, y + 7, tw + 12, 17, hue & 0x30FFFFFF); ui.text(ui.menu, tag, x + W - PAD - tw - 6, y + 9, 11, hue);
        wave(ui, x + W - PAD - tw - 84, y + HEAD / 2, f.carrier(), hue, calm);
        if (oh < h * .9f) { ui.alpha = a; return; }
        // the words, as they're said
        int read = c.read(g.time); float ty = y + HEAD + 10;
        for (int[] l : lines) {
            if (read <= l[0]) break;
            float tx = x + PAD + 2; int at = l[0], end = Math.min(read, l[1]);
            while (at < end) {
                Dispatch.Mark m = null; int stop = end;
                for (var q : c.marks) if (q.from() <= at && at < q.to()) m = q; else if (q.from() > at) stop = Math.min(stop, q.from());
                if (m != null) stop = Math.min(end, m.to());
                String s = c.text.substring(at, stop);
                tx += m == null ? put(ui, s, tx, ty, TEXT) : put(ui, s, tx, ty, legible(m.rgb()));
                at = stop;
            }
            if (read < c.text.length() && read <= l[1] && (calm || g.time * 3 % 1 < .6)) ui.rect(tx + 2, ty + 3, 7, SIZE - 2, 0xC0FFFFFF);
            ty += LINE;
        }
        if (drawn(c)) figure(ui, c, x + W - PAD - FIG / 2 + 6, y + HEAD + 10, read);
        ui.rect(x + 4, y + h - 2, (W - 4) * f.remain(), 2, hue & 0x90FFFFFF);
        ui.alpha = a;
    }
    private float put(Ui2D ui, String s, float x, float y, int col) { ui.text(ui.body, s, x, y, SIZE, col); return ui.width(ui.body, s, SIZE); }
    /** Black jeans in black on black is no use to anybody. */
    private static int legible(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255; float lum = .3f * r + .59f * g + .11f * b;
        if (lum < 135) { float k = (135 - lum) / (255 - lum); r += (255 - r) * k; g += (255 - g) * k; b += (255 - b) * k; }
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
    private static int argb(int rgb, float a) { return Math.round(255 * Math.max(0, Math.min(1, a))) << 24 | rgb; }
    /** Somebody's got the button held down. */
    private void wave(Ui2D ui, float x, float cy, float on, int col, boolean calm) {
        for (int i = 0; i < 16; i++) {
            double t = g.time * 9 + i * 1.7;
            float v = calm ? .45f * on : on * (float) Math.abs(Math.sin(t) * Math.sin(t * .37 + i) * .9 + .1), k = 2 + v * 15;
            ui.rect(x + i * 4, cy - k / 2, 2, k, on > 0 ? col : 0x50FFFFFF);
        }
    }
    /** Dressed from the description, in the order it comes out. What nobody saw is just an outline. */
    private void figure(Ui2D ui, Dispatch.Call c, float cx, float y, int read) {
        Map<String, Dispatch.Part> p = c.figure;
        float k = 1; int none = 0x38FFFFFF;
        int skin = col(c, "head", read), top = col(c, p.containsKey("outer") ? "outer" : "top", read), legs = col(c, "legs", read), shoes = col(c, "shoes", read);
        String tt = p.containsKey("outer") ? p.get("outer").type() : p.containsKey("top") ? p.get("top").type() : "", lt = p.containsKey("legs") ? p.get("legs").type() : "";
        boolean bareArms = tt.contains("tee") || tt.contains("t-shirt") || tt.contains("tank") || tt.contains("jersey") || tt.contains("polo") || tt.contains("short-sleeve") || tt.contains("waistcoat"), shorts = lt.contains("shorts") || lt.contains("cutoffs") || lt.contains("skirt");
        // head
        block(ui, cx - 9, y, 18, 18, skin, none);
        if (skin != 0) {
            if (p.containsKey("hair")) { ui.rect(cx - 9, y, 18, 5, 0xFF000000 | p.get("hair").rgb()); ui.rect(cx - 9, y + 5, 3, 4, 0xFF000000 | p.get("hair").rgb()); }
            ui.rect(cx - 5, y + 8, 3, 3, 0xE0101418); ui.rect(cx + 2, y + 8, 3, 3, 0xE0101418);
        }
        int hat = col(c, "hat", read), eyes = col(c, "eyes", read), mask = col(c, "mask", read);
        if (hat != 0) { ui.rect(cx - 10, y - 3, 20, 7, hat); ui.rect(cx - 13, y + 3, 26, 2, hat); }
        if (eyes != 0) { ui.rect(cx - 7, y + 7, 6, 4, eyes); ui.rect(cx + 1, y + 7, 6, 4, eyes); ui.rect(cx - 9, y + 8, 18, 1, eyes); }
        if (mask != 0) { boolean all = !p.get("mask").type().contains("bandana"); if (all) { ui.rect(cx - 9, y, 18, 7, mask); ui.rect(cx - 9, y + 11, 18, 7, mask); } else ui.rect(cx - 9, y + 11, 18, 8, mask); }
        // body, arms
        float by = y + 19;
        block(ui, cx - 9, by, 18, 27, top, none);
        for (int s = -1; s <= 1; s += 2) {
            float ax = s < 0 ? cx - 17 : cx + 10;
            if (bareArms && top != 0) { block(ui, ax, by, 7, 9, top, none); block(ui, ax, by + 9, 7, 18, skin, none); }
            else { block(ui, ax, by, 7, 23, top, none); block(ui, ax, by + 23, 7, 4, skin, none); }
        }
        if (p.containsKey("outer") && p.containsKey("top") && col(c, "top", read) != 0) ui.rect(cx - 3, by, 6, 20, col(c, "top", read));
        if (tt.contains("hood") && top != 0) ui.rect(cx - 10, by - 2, 20, 4, shade(top));
        // legs, feet
        float ly = by + 28;
        for (int s = -1; s <= 1; s += 2) {
            float lx = s < 0 ? cx - 9 : cx + 1;
            if (shorts && legs != 0) { block(ui, lx, ly, 8, 11, legs, none); block(ui, lx, ly + 11, 8, 12, skin, none); } else block(ui, lx, ly, 8, 23, legs, none);
            block(ui, lx - (s < 0 ? 1 : 0), ly + 23, 9, 5, shoes, none);
        }
        if (p.containsKey("weapon") && col(c, "weapon", read) != 0) { ui.rect(cx + 14, by + 24, 13, 4, 0xFFFF5148); ui.rect(cx + 14, by + 27, 4, 6, 0xFFFF5148); }
    }
    private static int shade(int c) { return 0xFF000000 | (c >> 17 & 127) << 16 | (c >> 9 & 127) << 8 | (c >> 1 & 127); }
    private void block(Ui2D ui, float x, float y, float w, float h, int c, int none) {
        if (c == 0) { ui.border(x, y, w, h, 1, none); return; }
        ui.rect(x, y, w, h, c); ui.rect(x, y, w, 1, 0x30FFFFFF); ui.rect(x + w - 2, y, 2, h, 0x28000000); ui.border(x, y, w, h, 1, 0x40FFFFFF);
    }
    /** The part's colour once they've said it, with a flash as it lands. 0: not said, or not seen. */
    private int col(Dispatch.Call c, String part, int read) {
        var p = c.figure.get(part); if (p == null) return 0;
        for (var m : c.marks) if (m.part().equals(part)) return read >= m.to() ? 0xFF000000 | p.rgb() : 0;
        return 0;
    }
}
