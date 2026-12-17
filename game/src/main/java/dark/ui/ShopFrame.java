package dark.ui;

import dark.City;
import java.util.List;
import java.util.function.Supplier;
import rpg.Rpg;
import rpg.ui.Screen;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * The shared layout of DarkProject's shop screens (the gunstore, the clothes shop, the wardrobe): a full-screen dark sheet
 * with the shop's name and the resident's Pocket Cash and Checking across the top, tabs under it, a scrolling list on the
 * left (grouped under headers), a preview of the selected entry on the right and the actions along the bottom, with the
 * last action's result beside them. Each screen supplies its tabs, rows, preview and actions; this draws and routes them.
 */
public abstract class ShopFrame implements Screen {
    /** One list entry: a key, its label, the text on its right (a price, "Owned"), a header row, enabled, an icon. */
    public record Row(String key, String label, String right, boolean header, boolean enabled, int rightColor, String icon) {
        public static Row header(String label) { return new Row(null, label, "", true, false, 0, null); }
        public static Row of(String key, String label, String right) { return new Row(key, label, right, false, true, Style.DIM, null); }
    }
    /** One action button: its label, what it does (returns a refusal, or null when done), whether it can be pressed. */
    public record Action(String label, Supplier<String> run, boolean enabled) {}

    protected final Rpg g;
    protected final City city;
    protected final String title;
    public int tab;
    public String selected;
    protected float scroll;
    private record TabState(String key, float scroll) {}
    private final java.util.Map<Integer, TabState> positions = new java.util.HashMap<>();

    public void selectTab(int next) {
        if (next == tab || next < 0 || next >= tabs().length) return;
        positions.put(tab, new TabState(selected, scroll));
        tab = next;
        var prev = positions.get(next);
        selected = prev == null ? null : prev.key();
        scroll = prev == null ? 0 : prev.scroll();
        message = "";
    }
    /** The last action's outcome: its words and whether it went through. */
    public String message = ""; public boolean messageOk = true;
    protected double messageAt = -99, now;

    protected ShopFrame(Rpg g, String title) { this.g = g; this.city = g.city; this.title = title; }

    protected abstract String[] tabs();
    protected abstract List<Row> rows();
    protected abstract void preview(Ui2D ui, float x, float y, float w, float h, Row r);
    protected abstract List<Action> actions(Row r);
    protected String subtitle() { return ""; }
    /** Whether the world shows through the middle of the screen (the clothes screens show the resident themselves). */
    protected boolean seeThrough() { return false; }

    /** Whether the first entry is selected when nothing is (a screen that previews on the resident waits for a choice). */
    protected boolean autoSelect() { return true; }
    protected Row selectedRow(List<Row> rows) {
        for (Row r : rows) if (!r.header() && r.key().equals(selected)) return r;
        if (!autoSelect()) return null;
        for (Row r : rows) if (!r.header()) { selected = r.key(); return r; }
        return null;
    }
    /** A row's own picture drawn in place of an atlas icon (an item's rendered icon); false when it has none. */
    protected boolean rowIcon(Ui2D ui, Row r, float x, float y, float s, boolean on) { return false; }
    /** What the preview panel says while nothing is selected. */
    protected void emptyPreview(Ui2D ui, float x, float y, float w, float h) {
        ui.wrap(nothingSelected(), x + 24, y + 28, w - 48, 16, Style.DIM);
    }
    protected String nothingSelected() { return "Nothing here."; }
    protected void result(String refusal, String done) {
        messageOk = refusal == null; message = refusal == null ? done : refusal; messageAt = now;
        if (g.ui != null) g.ui.sound(refusal == null ? "UI_select" : "UI_windowclose", 0.5f);
    }

    /** The accent colour of this shop (its tab underline, selection stripe and headings); the house blue by default. */
    protected int accent() { return Style.ACCENT; }
    /** A short word over the shop's name (what kind of place it is), or none. */
    protected String kicker() { return ""; }

    @Override public void draw(Ui2D ui, int w, int h, float dt) {
        now += dt;
        boolean clear = seeThrough();
        int acc = accent();
        float m = Math.max(40, w * 0.035f);
        // the sheet: the header band lit a little from the top, the body darker; a see-through screen keeps its middle open
        float headH = 164, footH = 104;
        for (int i = 0; i < 16; i++) { float k = i / 15f; ui.rect(0, headH * i / 16f, w, headH / 16f + 1, mix(0xFF161A1F, 0xFF0B0C0E, k)); }
        if (!clear) ui.rect(0, headH, w, h - headH, 0xFF0B0C0E);
        ui.rect(0, h - footH, w, footH, 0xFF0B0C0E);
        // the header: a kicker, the name with an accent rule before it, the subtitle, the money in two chips
        String kick = kicker();
        ui.rect(m, 30, 5, 40, acc);
        if (!kick.isEmpty()) ui.text(ui.body, kick.toUpperCase(), m + 20, 14, 12, acc);
        ui.text(ui.mission, title.toUpperCase(), m + 20, 28, 40, Style.TEXT);
        String cash = "$" + String.format("%,d", city.money.pocketOf(city.me)), chk = "$" + String.format("%,d", city.money.checkingOf(city.me));
        float cw = Math.max(ui.width(ui.money, cash, 28), ui.width(ui.body, "POCKET CASH", 11)) + 36, kw = Math.max(ui.width(ui.money, chk, 28), ui.width(ui.body, "CHECKING", 11)) + 36;
        float kx = w - m - kw, cx = kx - 10 - cw;
        // the subtitle keeps clear of the money: a size down if it must, then cut at a word with an ellipsis
        String sub = subtitle();
        if (!sub.isEmpty()) {
            float room = cx - (m + 20) - 28, size = 15;
            while (size > 13 && ui.width(ui.body, sub, size) > room) size -= 0.5f;
            if (ui.width(ui.body, sub, size) > room) {
                String cut = sub;
                while (cut.contains(" ") && ui.width(ui.body, cut + "...", size) > room) cut = cut.substring(0, cut.lastIndexOf(' '));
                sub = cut.replaceAll("[;,.:]$", "") + "...";
            }
            ui.text(ui.body, sub, m + 20, 80, size, Style.DIM);
        }
        chip(ui, cx, 22, cw, 70, "POCKET CASH", cash, Style.CASH);
        chip(ui, kx, 22, kw, 70, "CHECKING", chk, Style.CHECKING);
        ui.rect(m, 108, w - 2 * m, 1, 0x26FFFFFF);
        // the tabs
        String[] tabs = tabs();
        float tx = m;
        for (int i = 0; i < tabs.length; i++) {
            float tw = Math.max(150, ui.width(ui.menu, tabs[i], 15) + 40);
            if (tab(ui, tabs[i], tx, 118, tw, 38, tab == i, acc) && tab != i) { rpg.Breadcrumbs.add(title + ": tab " + tabs[i]); selectTab(i); }
            tx += tw + 6;
        }
        // the list: a card with a hairline edge; each group under its heading with how many lines it holds
        List<Row> rows = rows();
        Row sel = selectedRow(rows);
        float lx = m, ly = 172, lw = Math.min(480, w * 0.34f), lh = h - ly - footH - 8;
        panel(ui, lx, ly, lw, lh, clear ? 0xEC0D0F12 : 0xFF111317);
        float content = 0; for (Row r : rows) content += r.header() ? 38 : 42;
        if (ui.hover(lx, ly, lw, lh) && ui.scroll != 0) { scroll -= (float) ui.scroll * 42; ui.scroll = 0; }
        scroll = Math.max(0, Math.min(Math.max(0, content - lh + 12), scroll));
        float yy = ly + 6 - scroll;
        int zebra = 0;
        for (int ri = 0; ri < rows.size(); ri++) {
            Row r = rows.get(ri);
            float rh = r.header() ? 38 : 42;
            if (r.header()) zebra = 0;
            if (yy + rh > ly && yy < ly + lh) {
                float cy0 = Math.max(ly, yy), cy1 = Math.min(ly + lh, yy + rh);
                if (r.header()) {
                    if (yy >= ly && yy + 30 <= ly + lh) {
                        int count = 0; for (int k = ri + 1; k < rows.size() && !rows.get(k).header(); k++) count++;
                        ui.text(ui.body, r.label().toUpperCase(), lx + 18, yy + 14, 12, acc);
                        ui.right(ui.body, String.valueOf(count), lx + lw - 18, yy + 14, 12, Style.FAINT);
                        ui.rect(lx + 18, yy + 33, lw - 36, 1, 0x1CFFFFFF);
                    }
                } else if (yy >= ly - 2 && yy + rh <= ly + lh + 2) {
                    boolean on = r.key().equals(selected), hv = ui.hover(lx, cy0, lw, cy1 - cy0);
                    if (on) { ui.rect(lx + 6, yy + 1, lw - 12, rh - 2, 0xF4F4F4F2); ui.rect(lx + 6, yy + 1, 4, rh - 2, acc); }
                    else if (hv) ui.rect(lx + 6, yy + 1, lw - 12, rh - 2, 0x1AFFFFFF);
                    else if ((zebra & 1) == 1) ui.rect(lx + 6, yy + 1, lw - 12, rh - 2, 0x07FFFFFF);
                    float ix = lx + 20;
                    if (rowIcon(ui, r, ix, yy + 5, 32, on)) ix += 42;
                    else if (r.icon() != null) { ui.img(r.icon(), ix, yy + 5, 32, on ? 0xFF0C0D0F : r.enabled() ? 0xFFFFFFFF : 0x80FFFFFF); ix += 42; }
                    int col = !r.enabled() ? Style.FAINT : on ? 0xFF0C0D0F : Style.TEXT;
                    var face = on ? ui.menuHover : ui.menu;
                    float available = lx + lw - 24 - ix - (r.right().isEmpty() ? 0 : ui.width(ui.body, r.right(), 14) + 12);
                    String label = r.label();
                    if (ui.width(face, label, 15) > available) {
                        int end = label.length();
                        while (end > 0 && ui.width(face, label.substring(0, end) + "...", 15) > available)
                            end = label.offsetByCodePoints(end, -1);
                        label = label.substring(0, end) + "...";
                    }
                    ui.text(face, label, ix, yy + 12, 15, col);
                    if (!r.right().isEmpty()) ui.right(ui.body, r.right(), lx + lw - 20, yy + 13, 14, on ? 0xFF2A2C30 : r.rightColor());
                    if (ui.clicked(lx, cy0, lw, cy1 - cy0) && !on) { selected = r.key(); rpg.Breadcrumbs.add(title + ": select " + r.key()); message = ""; if (g.ui != null) g.ui.sound("click_list", 0.4f); }
                }
            }
            if (!r.header()) zebra++;
            yy += rh;
        }
        // (the list fades out under its edges when it scrolls, and a slim thumb shows where in it the view is)
        if (scroll > 1) for (int i = 0; i < 10; i++) ui.rect(lx + 1, ly + 1 + i * 2, lw - 2, 2, ((int) (0xC0 * (1 - i / 10f)) << 24) | 0x0D0F12);
        if (content > lh) {
            for (int i = 0; i < 10; i++) ui.rect(lx + 1, ly + lh - 1 - (i + 1) * 2, lw - 2, 2, ((int) (0xC0 * (1 - i / 10f)) << 24) | 0x0D0F12);
            float bar = Math.max(28, lh * lh / content);
            ui.roundRect(lx + lw - 7, ly + 6 + (lh - 12 - bar) * scroll / Math.max(1, content - lh + 12), 3, bar, 1.5f, 0x70FFFFFF);
        }
        // the preview
        float px = lx + lw + 24, pw = w - m - px;
        if (clear) { pw = Math.min(440, w * 0.28f); px = w - m - pw; }
        panel(ui, px, ly, pw, lh, clear ? 0xEC0D0F12 : 0xFF111317);
        ui.rect(px + 1, ly + 1, pw - 2, 3, acc);
        if (sel != null) {
            try { preview(ui, px, ly, pw, lh, sel); }
            catch (RuntimeException e) { rpg.Main.crashLog(new IllegalStateException(title + " preview of " + sel.key() + " on tab " + tab, e), g); ui.text(ui.body, "Preview unavailable.", px + 24, ly + 24, 16, Style.DIM); }
        }
        else emptyPreview(ui, px, ly, pw, lh);
        // the footer: the actions on the right, the last result as a note on the left (or the key to leave)
        float by = h - 78;
        ui.rect(0, h - footH, w, 1, 0x22FFFFFF);
        float bx = w - m;
        List<Action> acts = sel == null ? List.of() : actions(sel);
        if (Style.button(ui, "Close", bx - 140, by, 140, 46, true)) { if (g.ui != null) g.ui.escape(); return; }
        bx -= 152;
        for (int i = acts.size() - 1; i >= 0; i--) {
            Action a = acts.get(i);
            float bw = Math.max(170, ui.width(ui.menu, a.label(), 15) + 48);
            if (primary(ui, a.label(), bx - bw, by, bw, 46, a.enabled(), i == acts.size() - 1, acc)) { rpg.Breadcrumbs.add(title + ": press " + a.label() + " on " + sel.key()); String why = a.run().get(); result(why, a.label() + ": done."); if (why == null) onDone(a); }
            bx -= bw + 12;
        }
        if (!message.isEmpty() && now - messageAt < 8) {
            int c = messageOk ? Style.GOOD : Style.BAD;
            float fade = (float) Math.min(1, (8 - (now - messageAt)) / 0.6);
            float mw = Math.min(bx - m - 24, ui.width(ui.body, message, 15) + 52);
            ui.roundRect(m, by + 2, mw, 42, 6, ((int) (0x30 * fade) << 24) | (c & 0xFFFFFF));
            ui.rect(m, by + 2, 4, 42, ((int) (0xFF * fade) << 24) | (c & 0xFFFFFF));
            ui.disc(m + 22, by + 23, 5, ((int) (0xFF * fade) << 24) | (c & 0xFFFFFF));
            ui.text(ui.body, message, m + 36, by + 14, 15, ((int) (0xFF * fade) << 24) | ((messageOk ? 0xFFC8F0C4 : 0xFFFFC0B8) & 0xFFFFFF));
        } else {
            float kx2 = keycap(ui, "Esc", m, by + 10);
            ui.text(ui.body, "Close", kx2 + 10, by + 15, 14, Style.DIM);
        }
    }

    // ------------------------------------------------------------------ the frame's pieces
    /** Between two opaque colours. */
    protected static int mix(int a, int b, float k) {
        int r = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k), gg = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k), bl = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return 0xFF000000 | r << 16 | gg << 8 | bl;
    }
    /** A panel: a filled card, its hairline edge and a faint lift along the top. */
    protected static void panel(Ui2D ui, float x, float y, float w, float h, int fill) {
        ui.rect(x, y, w, h, fill);
        ui.border(x, y, w, h, 1, 0x1EFFFFFF);
        ui.rect(x + 1, y + 1, w - 2, 1, 0x14FFFFFF);
    }
    /** A money chip: a small capital label over the amount, in its colour, right-aligned in a dark rounded card. */
    private static void chip(Ui2D ui, float x, float y, float w, float h, String label, String value, int color) {
        ui.roundRect(x, y, w, h, 8, 0x16FFFFFF);
        ui.rect(x + 12, y + h - 4, w - 24, 2, (color & 0xFFFFFF) | 0x90000000);
        ui.right(ui.body, label, x + w - 18, y + 9, 11, Style.FAINT);
        ui.right(ui.money, value, x + w - 18, y + 26, 28, color);
    }
    /** A tab: lit while on, its underline in the shop's accent. */
    private static boolean tab(Ui2D ui, String label, float x, float y, float w, float h, boolean on, int acc) {
        boolean hv = ui.hover(x, y, w, h);
        if (on) ui.rect(x, y, w, h, 0x24FFFFFF); else if (hv) ui.rect(x, y, w, h, 0x12FFFFFF);
        if (on) ui.rect(x, y + h - 3, w, 3, acc);
        ui.flatCentered(on || hv ? ui.menuHover : ui.menu, label, x + w / 2, y + (h - Style.BODY * 1.2f) / 2, Style.BODY, on ? Style.TEXT : hv ? 0xFFDADDE0 : Style.DIM);
        return ui.clicked(x, y, w, h);
    }
    /** An action button: the main one (the last, nearest Close) filled in the accent, the rest the plain dark kind. */
    private static boolean primary(Ui2D ui, String label, float x, float y, float w, float h, boolean enabled, boolean main, int acc) {
        if (!main || !enabled) return Style.button(ui, label, x, y, w, h, enabled);
        boolean hv = ui.hover(x, y, w, h);
        ui.rect(x, y, w, h, hv ? 0xFFF4F4F2 : acc);
        ui.rect(x, y + h - 3, w, 3, hv ? 0x30000000 : 0x40000000);
        float ts = Math.min(Style.BODY + 1, h - 10);
        ui.flatCentered(ui.menuHover, label, x + w / 2, y + (h - ts * 1.2f) / 2, ts, 0xFF0C0D0F);
        return ui.clicked(x, y, w, h);
    }
    /** A key drawn as a keycap; returns where it ends. */
    protected static float keycap(Ui2D ui, String key, float x, float y) {
        float kw = Math.max(30, ui.width(ui.body, key, 12) + 18);
        ui.roundRect(x, y, kw, 26, 5, 0x30FFFFFF);
        ui.rect(x + 3, y + 23, kw - 6, 2, 0x30000000);
        ui.flatCentered(ui.menuHover, key, x + kw / 2, y + 6, 12, Style.TEXT);
        return x + kw;
    }

    /** Presses the named action button for the selected entry, as a click would (null when it went through). */
    public String press(String label) {
        Row r = selectedRow(rows());
        if (r != null) for (Action a : actions(r)) if (a.label().equals(label)) {
            if (!a.enabled()) return label + " is not available.";
            String why = a.run().get(); result(why, label + ": done."); if (why == null) onDone(a); return why;
        }
        return "No " + label + " button here.";
    }
    /** After an action went through (a screen may change its message or selection). */
    protected void onDone(Action a) {}

    // ------------------------------------------------------------------ shared preview pieces
    /** A labelled statistic bar (0..1), with an optional preview value shown as a lighter extension or a red cut. */
    protected static void stat(Ui2D ui, String label, float x, float y, float w, float now, float preview) {
        ui.text(ui.body, label, x, y, 14, Style.DIM);
        float bx = x + 150, bw = w - 150 - 44;
        float a = Math.max(0, Math.min(1, now)), b = Math.max(0, Math.min(1, preview));
        ui.roundRect(bx, y + 4, bw, 10, 3, 0x2CFFFFFF);
        if (Math.min(a, b) > 0) ui.roundRect(bx, y + 4, Math.max(6, bw * Math.min(a, b)), 10, 3, Style.TEXT);
        if (b > a) ui.rect(bx + bw * a, y + 4, bw * (b - a), 10, Style.GOOD);
        else if (a > b) ui.rect(bx + bw * b, y + 4, bw * (a - b), 10, Style.BAD);
        // tenths marked across the trough, and the figure out of ten beside it
        for (int i = 1; i < 10; i++) ui.rect(bx + bw * i / 10f, y + 4, 1, 10, 0x500B0C0E);
        int shown = Math.round(b * 100);
        ui.right(ui.body, String.valueOf(shown), x + w, y + 1, 13, b > a ? Style.GOOD : a > b ? Style.BAD : Style.TEXT);
    }
}
