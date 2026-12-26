package dark.ui;

import dark.City;
import dark.item.CityItems;
import dark.item.Guns;
import java.util.*;
import rpg.Rpg;
import rpg.item.ItemStack;
import rpg.objects.Container;
import rpg.ui.Screen;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * The armory: a gun locker laid out like one. Your four carry slots down the left (two sidearms, two longarms, empty ones
 * shown as the space they are), the locker's rack in the middle with every stored gun hung on it, and the picked gun
 * blown up on the right with whose it is, what's in it and what's bolted to it. Every gun wears its ownership colour and
 * says it in words too: blue is yours and registered, white is somebody else's or nobody's.
 *
 * <p>Mouse or keys: arrows move (left/right hops between you and the rack), Enter takes or stores, Tab swaps sides, I
 * opens the locker's other belongings, Esc leaves. Stacks are held by identity, so two of the same model never get mixed.
 */
public final class LockerScreen implements Screen {
    private final Rpg g;
    private final City city;
    private final Container locker;
    private final String title;
    private final GunstoreScreen catalogue;

    /** Which side has the pick: 0 the rack (in storage), 1 your carry slots, 2 the locker's other belongings. */
    public int tab;
    private int rackPick, slotPick;
    private float glowX, glowY, glowW, glowH;       // the selection frame, eased to where the pick is
    private double now, flashAt = -9, messageAt = -99;
    private ItemStack flashed;
    public String message = ""; public boolean messageOk = true;

    static final int BLUE = 0xFF4FA3FF, WHITE = 0xFFE8EAEC, ACC = 0xFFE8A43C;
    static final String[] SLOT_NAMES = {"Sidearm", "Sidearm", "Longarm", "Longarm"};

    public Container locker() { return locker; }
    public LockerScreen(Rpg g, Container locker, String title) {
        this.g = g; this.city = g.city; this.locker = locker; this.title = title;
        catalogue = new GunstoreScreen(g);
    }

    // ------------------------------------------------------------------ what's where
    List<ItemStack> rack() {
        List<ItemStack> l = new ArrayList<>();
        for (ItemStack s : locker.contents.stacks()) if (CityItems.firearm(s.def)) l.add(s);
        return l;
    }
    List<ItemStack> belongings() {
        List<ItemStack> l = new ArrayList<>();
        for (ItemStack s : locker.contents.stacks()) if (!CityItems.firearm(s.def)) l.add(s);
        return l;
    }
    ItemStack picked() {
        if (tab == 0) { var r = rack(); return r.isEmpty() ? null : r.get(Math.min(rackPick, r.size() - 1)); }
        if (tab == 1) return city.loadout.slots().get(slotPick);
        return null;
    }
    /** Whose it is, as a colour and a word: owned and registered blue, everything else white. */
    String ownership(ItemStack s) {
        if (city.loadout.owns(city.me, s)) return "Owned";
        if (city.loadout.issued.containsKey(s.origin)) return "Issued";
        return "Unowned";
    }
    int colourOf(ItemStack s) { return ownership(s).equals("Owned") ? BLUE : WHITE; }
    String registration(ItemStack s) {
        return switch (ownership(s)) {
            case "Owned" -> city.loadout.registeredLocker(s) == locker ? "Registered to this locker. Lost or seized, it comes back here."
                    : "Registered to your " + city.loadout.registeredLocker(s).name + ". Lost or seized, it goes back there.";
            case "Issued" -> "Department issue. It goes back when you leave the job.";
            default -> "Not registered to you. Lose it and it's gone for good.";
        };
    }

    // ------------------------------------------------------------------ actions
    public void selectTab(int next) { if (next >= 0 && next <= 2) { tab = next; message = ""; } }
    /** Presses an action as a click would: null when it went through, otherwise why not. */
    public String press(String label) {
        ItemStack s = picked();
        String why = switch (label) {
            case "Take" -> s == null || tab != 0 ? "Pick a gun on the rack first." : city.loadout.retrieve(s, locker);
            case "Store" -> s == null || tab != 1 ? "Pick one of your carried guns first." : city.loadout.store(s, locker);
            case "Open inventory" -> { g.ui.closeAll(); g.ui.openContainer(locker); yield null; }
            default -> "No " + label + " button here.";
        };
        result(why, why != null || s == null ? "" : label.equals("Take") ? s.def.name + " taken." : label.equals("Store") ? s.def.name + " stored." : "");
        if (why == null && s != null) { flashed = s; flashAt = now; follow(s); }
        return why;
    }
    /** After a move, the pick follows the gun to where it went. */
    void follow(ItemStack s) {
        var r = rack();
        int i = indexOf(r, s);
        if (i >= 0) { tab = 0; rackPick = i; return; }
        var sl = city.loadout.slots();
        int j = indexOf(sl, s);
        if (j >= 0) { tab = 1; slotPick = j; }
    }
    /** Where this gun is in a list, by its serial: a container stores a copy of what's put in it, so the object itself moves on. */
    static int indexOf(List<ItemStack> l, ItemStack s) {
        for (int i = 0; i < l.size(); i++) { ItemStack o = l.get(i); if (o == s || o != null && s != null && s.origin != 0 && o.origin == s.origin && o.def == s.def) return i; }
        return -1;
    }
    void result(String why, String done) {
        messageOk = why == null; message = why == null ? done : why; messageAt = now;
        if (g.ui != null) g.ui.sound(why == null ? "UI_select" : "UI_windowclose", 0.5f);
    }
    String primary() { return tab == 0 ? "Take" : tab == 1 ? "Store" : "Open inventory"; }

    @Override public boolean nav(int dx, int dy, boolean confirm, boolean back) {
        if (back) return false;
        if (confirm) { press(primary()); return true; }
        if (dx != 0) {
            // left is you, right is the rack; the belongings line sits under the rack
            if (dx < 0 && tab != 1) tab = 1; else if (dx > 0 && tab == 1) tab = 0;
            else if (tab == 0) rackPick = Math.max(0, Math.min(rack().size() - 1, rackPick + dx));
            return true;
        }
        if (dy != 0) {
            if (tab == 1) slotPick = Math.floorMod(slotPick + dy, 4);
            else if (tab == 0) {
                int n = rack().size(), next = rackPick + dy * cols;
                if (next >= n) tab = 2; else rackPick = Math.max(0, next);
            } else if (dy < 0) tab = 0;
            return true;
        }
        return false;
    }
    private int cols = 3;      // how many tiles across the rack is, as last drawn
    private int firstRow;      // the top row of the rack in view
    /** The gun picked right now (for checks). */
    public ItemStack pickedGun() { return picked(); }

    // ------------------------------------------------------------------ drawing
    @Override public void draw(Ui2D ui, int w, int h, float dt) {
        now += dt;
        float in = (float) Math.min(1, now / 0.22);                 // a quick fade and rise on opening
        float ease = 1 - (1 - in) * (1 - in), rise = (1 - ease) * 18;
        backdrop(ui, w, h);
        float m = Math.max(36, w * 0.03f);
        header(ui, w, m, rise);
        float top = 150 + rise, foot = 96, colH = h - top - foot - 10;
        float lw = Math.max(300, Math.min(400, w * 0.25f)), pw = Math.max(380, Math.min(520, w * 0.32f));
        float lx = m, rx = w - m - pw, cx = lx + lw + 20, cw = rx - 20 - cx;
        carried(ui, lx, top, lw, colH);
        rackWall(ui, cx, top, cw, colH);
        detail(ui, rx, top, pw, colH);
        footer(ui, w, h, m, foot);
        // the selection frame slides between picks instead of jumping
        float k = 1 - (float) Math.exp(-dt * 18);
        if (glowW > 0) {
            ui.border(glowX - 3, glowY - 3, glowW + 6, glowH + 6, 2, ACC);
            ui.border(glowX - 6, glowY - 6, glowW + 12, glowH + 12, 1, 0x40E8A43C);
        }
        glowX += (tx - glowX) * k; glowY += (ty - glowY) * k; glowW += (tw - glowW) * k; glowH += (th - glowH) * k;
        if (in < 1) ui.rect(0, 0, w, h, ((int) (0xFF * (1 - ease)) << 24) | 0x07080A);
    }
    private float tx, ty, tw, th;
    void target(float x, float y, float w, float h) {
        tx = x; ty = y; tw = w; th = h;
        if (glowW == 0) { glowX = x; glowY = y; glowW = w; glowH = h; }
    }

    /** Brushed steel, dark, with a cold light falling from the top and the corners gone to black. */
    void backdrop(Ui2D ui, int w, int h) {
        for (int i = 0; i < 24; i++) ui.rect(0, h * i / 24f, w, h / 24f + 1, ShopFrame.mix(0xFF1A1E24, 0xFF08090B, i / 23f));
        for (int y = 0; y < h; y += 3) ui.rect(0, y, w, 1, (y / 3 % 5 == 0 ? 0x07 : 0x03) << 24 | 0xFFFFFF);
        for (int i = 0; i < 10; i++) { float k = i / 10f; ui.roundRect(w * (0.2f + 0.3f * k) - w * 0.3f, -h * 0.5f + h * 0.25f * k, w * (1.2f - 0.6f * k), h * (0.9f - 0.5f * k), 300, 0x05B4D2FF); }
        for (int i = 0; i < 14; i++) { float t = 14 - i; ui.border(-t * 8, -t * 8, w + t * 16, h + t * 16, 9, (int) (0x0E + i * 0.6f) << 24); }
    }

    void header(Ui2D ui, int w, float m, float rise) {
        float y = 26 + rise;
        ui.rect(m, y + 4, 5, 44, ACC);
        ui.text(ui.body, "ARMORY", m + 20, y - 10, 12, ACC);
        float size = Math.min(34, Math.max(120, w - 2 * m - 715) / ui.width(ui.splash, title.toUpperCase(), 1));
        ui.text(ui.splash, title.toUpperCase(), m + 20, y + 4, size, 0xFFE9E6DA);
        // the lock: secured, and whose it is
        float bx = m + 26 + ui.width(ui.splash, title.toUpperCase(), size) + 22, by = y + 12;
        ui.roundRect(bx, by, 150, 30, 15, 0x2A6CC264);
        lockIcon(ui, bx + 18, by + 15, Style.GOOD);
        ui.text(ui.body, "SECURED", bx + 34, by + 8, 13, 0xFFB7E6B1);
        ui.text(ui.body, locker.owner == city.me ? "Registered to you, opened with your key" : "You don't hold this locker's key", m + 20, y + 54, 14, Style.DIM);
        // the meters: carry slots by class, and how much rack is left
        var slots = city.loadout.slots();
        int side = 0, longs = 0; for (int i = 0; i < 4; i++) if (slots.get(i) != null) { if (i < 2) side++; else longs++; }
        int used = locker.contents.size() - locker.contents.freeSlots(), cap = locker.contents.size();
        float mx = w - m;
        mx = meter(ui, mx, y + 6, "LOCKER SPACE", used + " / " + cap, used / (float) Math.max(1, cap), used >= cap ? Style.BAD : Style.TEXT);
        mx = meter(ui, mx - 18, y + 6, "LONGARMS", longs + " / 2", longs / 2f, longs >= 2 ? Style.WARN : Style.TEXT);
        meter(ui, mx - 18, y + 6, "SIDEARMS", side + " / 2", side / 2f, side >= 2 ? Style.WARN : Style.TEXT);
        ui.rect(m, 124 + rise, w - 2 * m, 1, 0x22FFFFFF);
    }
    /** A labelled count with a thin fill under it, right-aligned at x; returns its left edge. */
    float meter(Ui2D ui, float x, float y, String label, String value, float fill, int colour) {
        float mw = Math.max(ui.width(ui.money, value, 26), ui.width(ui.body, label, 11)) + 32, left = x - mw;
        ui.roundRect(left, y, mw, 66, 8, 0x14FFFFFF);
        ui.right(ui.body, label, x - 16, y + 9, 11, Style.FAINT);
        ui.right(ui.money, value, x - 16, y + 25, 26, colour);
        ui.rect(left + 14, y + 58, mw - 28, 3, 0x22FFFFFF);
        ui.rect(left + 14, y + 58, (mw - 28) * Math.min(1, fill), 3, colour == Style.TEXT ? ACC : colour);
        return left;
    }
    static void lockIcon(Ui2D ui, float cx, float cy, int c) {
        ui.ring(cx, cy - 4, 5, 2, c);
        ui.rect(cx - 7, cy - 3, 14, 10, 0xFF000000 | c);
        ui.rect(cx - 1, cy, 2, 4, 0xFF0B0C0E);
    }

    /** Your four slots, each a card: the gun side on, its name, whose it is and what's in it. Empty slots are dashed. */
    void carried(Ui2D ui, float x, float y, float w, float h) {
        ui.text(ui.body, "ON YOU", x + 2, y, 12, tab == 1 ? ACC : Style.FAINT);
        ui.right(ui.body, city.loadout.carried().size() + " of 4 carried", x + w - 2, y, 12, Style.FAINT);
        float cy = y + 24, gap = 10, ch = Math.min(150, (h - 24 - gap * 3 - 26) / 4);
        var slots = city.loadout.slots();
        for (int i = 0; i < 4; i++) {
            if (i == 2) { ui.rect(x, cy + 2, w, 1, 0x18FFFFFF); cy += 12; }
            ItemStack s = slots.get(i);
            boolean on = tab == 1 && slotPick == i, hv = ui.hover(x, cy, w, ch);
            if (ui.clicked(x, cy, w, ch)) { tab = 1; slotPick = i; message = ""; if (g.ui != null) g.ui.sound("click_list", 0.4f); }
            if (s == null) {
                ui.roundRect(x, cy, w, ch, 8, hv ? 0x12FFFFFF : 0x08FFFFFF);
                dashed(ui, x + 6, cy + 6, w - 12, ch - 12, 0x30FFFFFF);
                ui.flatCentered(ui.menu, "Empty " + SLOT_NAMES[i].toLowerCase() + " slot", x + w / 2, cy + ch / 2 - 9, 14, Style.FAINT);
            } else {
                card(ui, s, x, cy, w, ch, on, hv, "SLOT " + (i + 1) + "  /  " + SLOT_NAMES[i].toUpperCase());
            }
            if (on) target(x, cy, w, ch);
            cy += ch + gap;
        }
    }
    /** A gun card: a lit well with the gun in it, the ownership stripe down the edge, the name, the tag and the rounds. */
    void card(Ui2D ui, ItemStack s, float x, float y, float w, float h, boolean on, boolean hv, String kicker) {
        var model = Guns.model(s.def);
        int own = colourOf(s);
        float flash = (float) Math.max(0, 1 - (now - flashAt) / 0.6) * (s == flashed ? 1 : 0);
        ui.roundRect(x, y, w, h, 8, on ? 0xF0181C22 : hv ? 0xE8151820 : 0xE0101318);
        if (flash > 0) ui.roundRect(x, y, w, h, 8, ((int) (0x50 * flash) << 24) | (ACC & 0xFFFFFF));
        ui.rect(x, y + 8, 4, h - 16, own);
        ui.text(ui.body, kicker, x + 18, y + 10, 11, Style.FAINT);
        // the well the gun sits in
        float wx = x + 16, wy = y + 28, ww = w - 32, wh = h - 70;
        ui.roundRect(wx, wy, ww, wh, 6, 0x60000000);
        for (int i = 0; i < 5; i++) { float k = 1 - i / 5f; ui.roundRect(wx + ww * (0.5f - 0.4f * k), wy + wh * (0.5f - 0.4f * k), ww * 0.8f * k, wh * 0.8f * k, 20 * k, 0x06FFFFFF); }
        catalogue.gunSide(ui, model, s.mods == null ? Map.of() : s.mods, wx, wy + 4, ww, wh, 0.82f, 0.8f, 1f);
        // name, the tag and the rounds along the bottom
        float by = y + h - 34;
        String name = fit(ui, s.def.name, w - 150, 15);
        ui.text(ui.menuHover, name, x + 18, by + 4, 15, Style.TEXT);
        tag(ui, ownership(s), x + w - 16, by + 2, own);
        pips(ui, s.charges, model.magazine(), x + 18, by + 24, w - 36);
    }
    /** The ownership tag: the colour as a dot and the word in it. Right-aligned at x. */
    static void tag(Ui2D ui, String word, float x, float y, int c) {
        float tw = ui.width(ui.body, word.toUpperCase(), 11) + 30;
        ui.roundRect(x - tw, y, tw, 20, 10, (c & 0xFFFFFF) | 0x26000000);
        ui.disc(x - tw + 11, y + 10, 4, c);
        ui.text(ui.body, word.toUpperCase(), x - tw + 20, y + 4, 11, c);
    }
    /** Rounds as a strip of ticks (a magazine you can read at a glance); past 30 it's a bar. */
    static void pips(Ui2D ui, int have, int mag, float x, float y, float w) {
        mag = Math.max(1, mag);
        if (mag <= 30) {
            float pw = Math.min(8, (w - (mag - 1) * 2f) / mag);
            for (int i = 0; i < mag; i++) ui.rect(x + i * (pw + 2), y, pw, 4, i < have ? 0xFFE9D9A6 : 0x26FFFFFF);
        } else {
            ui.rect(x, y, w, 4, 0x26FFFFFF);
            ui.rect(x, y, w * Math.min(1, have / (float) mag), 4, 0xFFE9D9A6);
        }
    }
    static void dashed(Ui2D ui, float x, float y, float w, float h, int c) {
        for (float d = 0; d < w; d += 12) { ui.rect(x + d, y, Math.min(6, w - d), 1, c); ui.rect(x + d, y + h - 1, Math.min(6, w - d), 1, c); }
        for (float d = 0; d < h; d += 12) { ui.rect(x, y + d, 1, Math.min(6, h - d), c); ui.rect(x + w - 1, y + d, 1, Math.min(6, h - d), c); }
    }
    static String fit(Ui2D ui, String s, float room, float size) {
        if (ui.width(ui.menuHover, s, size) <= room) return s;
        while (s.length() > 1 && ui.width(ui.menuHover, s + "...", size) > room) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    /** The locker's rack: a pegboard back, a lamp over it, every stored gun hung on its own hooks. */
    void rackWall(Ui2D ui, float x, float y, float w, float h) {
        var guns = rack();
        ui.text(ui.body, "IN THE LOCKER", x + 2, y, 12, tab == 0 ? ACC : Style.FAINT);
        ui.right(ui.body, guns.size() == 1 ? "1 firearm" : guns.size() + " firearms", x + w - 2, y, 12, Style.FAINT);
        float by = y + 24, bh = h - 24 - 64;
        // the back of the locker: steel frame, pegboard, a strip light along the top throwing a cone down it
        ui.roundRect(x, by, w, bh, 10, 0xFF0E1115);
        ui.border(x, by, w, bh, 2, 0xFF2A3038);
        for (int i = 0; i < 14; i++) ui.rect(x + 8, by + 8 + (bh - 16) * i / 14f, w - 16, (bh - 16) / 14f + 1, ShopFrame.mix(0xFF1C222A, 0xFF0F1216, i / 13f));
        for (float gx = x + 22; gx < x + w - 14; gx += 20) for (float gy = by + 30; gy < by + bh - 12; gy += 20) ui.disc(gx, gy, 1.6f, 0x1CFFFFFF);
        ui.rect(x + 24, by + 10, w - 48, 4, 0xFFE8F0FF);
        for (int i = 0; i < 10; i++) { float k = i / 10f; ui.rect(x + 24 - 20 * k, by + 14 + i * 6, w - 48 + 40 * k, 6, ((int) (0x16 * (1 - k)) << 24) | 0xDDE8FF); }
        if (guns.isEmpty()) {
            ui.flatCentered(ui.menu, "The rack is empty", x + w / 2, by + bh / 2 - 22, 18, Style.DIM);
            ui.flatCentered(ui.body, "Pick a gun you carry and store it here.", x + w / 2, by + bh / 2 + 6, 14, Style.FAINT);
        } else {
            cols = w > 760 ? 3 : w > 480 ? 2 : 1;
            int rows = (guns.size() + cols - 1) / cols;
            float pad = 18, gw = (w - pad * (cols + 1)) / cols, gh = Math.max(120, Math.min(170, (bh - 40 - pad * rows) / Math.max(1, rows)));
            int shown = Math.max(1, (int) ((bh - 52) / (gh + pad)));
            rackPick = Math.min(rackPick, guns.size() - 1);
            // a whole row at a time: the wheel moves it, and the pick's row always stays on the board
            if (ui.hover(x, by, w, bh) && ui.scroll != 0) {
                int step = -(int) Math.signum(ui.scroll);
                firstRow += step; tab = 0; rackPick = Math.max(0, Math.min(guns.size() - 1, rackPick + step * cols)); ui.scroll = 0;
            }
            if (tab == 0) { int pr = rackPick / cols; if (pr < firstRow) firstRow = pr; if (pr >= firstRow + shown) firstRow = pr - shown + 1; }
            firstRow = Math.max(0, Math.min(Math.max(0, rows - shown), firstRow));
            if (firstRow > 0) ui.flatCentered(ui.body, "^  " + firstRow * cols + " more above", x + w / 2, by + 18, 12, Style.FAINT);
            int below = guns.size() - (firstRow + shown) * cols;
            if (below > 0) ui.flatCentered(ui.body, "v  " + below + " more below", x + w / 2, by + bh - 20, 12, Style.FAINT);
            for (int i = firstRow * cols; i < Math.min(guns.size(), (firstRow + shown) * cols); i++) {
                float gx = x + pad + (i % cols) * (gw + pad), gy = by + 38 + (i / cols - firstRow) * (gh + pad);
                boolean on = tab == 0 && rackPick == i, hv = ui.hover(gx, gy, gw, gh);
                if (ui.clicked(gx, gy, gw, gh)) { tab = 0; rackPick = i; message = ""; if (g.ui != null) g.ui.sound("click_list", 0.4f); }
                // two hooks the gun hangs from
                ui.rect(gx + gw * 0.3f - 2, gy - 6, 4, 12, 0xFF59616C); ui.rect(gx + gw * 0.7f - 2, gy - 6, 4, 12, 0xFF59616C);
                card(ui, guns.get(i), gx, gy, gw, gh, on, hv, CityItemsLabel(guns.get(i)));
                if (on) target(gx, gy, gw, gh);
            }
        }
        // the rest of what's in there, on a shelf of its own
        float sy = by + bh + 10;
        boolean on = tab == 2, hv = ui.hover(x, sy, w, 54);
        if (ui.clicked(x, sy, w, 54)) { tab = 2; message = ""; }
        ui.roundRect(x, sy, w, 54, 8, on ? 0xF0181C22 : hv ? 0xE8151820 : 0xE0101318);
        var other = belongings();
        String line = other.isEmpty() ? "Nothing else stored" : summary(other);
        ui.text(ui.body, "OTHER BELONGINGS", x + 18, sy + 9, 11, Style.FAINT);
        ui.text(ui.menu, fit(ui, line, w - 220, 14), x + 18, sy + 26, 14, other.isEmpty() ? Style.FAINT : Style.TEXT);
        ui.right(ui.body, "Ammunition, supplies, gear", x + w - 18, sy + 28, 12, Style.FAINT);
        if (on) target(x, sy, w, 54);
    }
    static String CityItemsLabel(ItemStack s) { return Guns.model(s.def).cls().label.toUpperCase(); }
    static String summary(List<ItemStack> l) {
        Map<String, Integer> n = new LinkedHashMap<>();
        for (ItemStack s : l) n.merge(s.def.name, s.amount, Integer::sum);
        List<String> parts = new ArrayList<>();
        n.forEach((k, v) -> parts.add(v > 1 ? v + " x " + k : k));
        return String.join(",  ", parts);
    }

    /** The picked gun up close, in its case, with everything about it. */
    void detail(Ui2D ui, float x, float y, float w, float h) {
        ShopFrame.panel(ui, x, y + 24, w, h - 24, 0xF0101318);
        ui.rect(x + 1, y + 25, w - 2, 3, ACC);
        ItemStack s = picked();
        float px = x + 24, pw = w - 48;
        if (s == null) {
            String why = tab == 2 ? "Ammunition, supplies and anything else you keep in here. Open the inventory to move it." :
                    tab == 1 ? "This slot is empty. Pick a gun on the rack to take it." : "Nothing on the rack. Store a gun to see it here.";
            ui.text(ui.heading, tab == 2 ? "Other belongings" : "Nothing selected", px, y + 52, 22, Style.TEXT);
            ui.wrap(why, px, y + 88, pw, 15, Style.DIM);
            return;
        }
        var model = Guns.model(s.def);
        int own = colourOf(s);
        catalogue.gunPreview(ui, model, s.mods == null ? Map.of() : s.mods, px, y + 46, pw, Math.min(200, h * 0.3f));
        float ty = y + 46 + Math.min(200, h * 0.3f) + 18;
        ui.text(ui.splash, s.def.name, px, ty, Math.min(26, (pw - 94) / ui.width(ui.splash, s.def.name, 1)), 0xFFE9E6DA);
        ui.text(ui.body, model.cls().label.toUpperCase() + "   /   TIER " + Guns.tier(model) + "   /   SERIAL " + String.format("%06d", Math.floorMod(s.origin, 1_000_000)), px, ty + 36, 12, Style.FAINT);
        tag(ui, ownership(s), px + pw, ty + 4, own);
        ty += 62;
        ui.roundRect(px, ty, pw, 40, 6, (own & 0xFFFFFF) | 0x14000000);
        ui.rect(px, ty, 3, 40, own);
        ui.wrap(registration(s), px + 14, ty + 6, pw - 24, 13, own == BLUE ? 0xFFBCD9FF : Style.DIM);
        ty += 54;
        ui.text(ui.body, "LOADED", px, ty, 11, Style.FAINT);
        ui.right(ui.money, s.charges + " / " + Guns.profile(s).magazine(), px + pw, ty - 4, 20, s.charges > 0 ? Style.TEXT : Style.BAD);
        pips(ui, s.charges, model.magazine(), px, ty + 22, pw);
        ty += 40;
        ui.text(ui.body, "FITTED", px, ty, 11, Style.FAINT);
        float fitted = ui.wrap(GunstoreScreen.fittedLine(s), px, ty + 18, pw, 14, Style.DIM);
        ty += 26 + fitted;
        if (y + h - ty > 150) catalogue.stats(ui, model, s, s, px, ty, pw);
    }

    void footer(Ui2D ui, int w, int h, float m, float foot) {
        ui.rect(0, h - foot, w, foot, 0xF0090A0C);
        ui.rect(0, h - foot, w, 1, 0x22FFFFFF);
        float by = h - 72, bx = w - m;
        if (Style.button(ui, "Close", bx - 130, by, 130, 46, true)) { if (g.ui != null) g.ui.escape(); return; }
        bx -= 142;
        String main = primary();
        ItemStack s = picked();
        boolean can = tab == 2 || s != null && (tab == 0 ? city.loadout.room(s.def) == null : true);
        float bw = Math.max(170, ui.width(ui.menu, main, 15) + 56);
        boolean hv = ui.hover(bx - bw, by, bw, 46);
        ui.rect(bx - bw, by, bw, 46, !can ? 0x30FFFFFF : hv ? 0xFFF4F4F2 : ACC);
        ui.flatCentered(ui.menuHover, main, bx - bw / 2, by + 13, 16, can ? 0xFF0C0D0F : Style.FAINT);
        if (ui.clicked(bx - bw, by, bw, 46)) press(main);
        // why Take won't go: no room for another of that kind
        if (tab == 0 && s != null && !can && now - messageAt >= 6) {
            String reason = city.loadout.room(s.def);
            ui.text(ui.body, reason, m, by + 15, Math.min(15, (bx - bw - m - 12) / ui.width(ui.body, reason, 1)), Style.WARN);
            return;
        }
        if (!message.isEmpty() && now - messageAt < 6) {
            int c = messageOk ? Style.GOOD : Style.BAD;
            float fade = (float) Math.min(1, (6 - (now - messageAt)) / 0.6);
            ui.disc(m + 8, by + 23, 5, ((int) (0xFF * fade) << 24) | (c & 0xFFFFFF));
            ui.text(ui.body, message, m + 22, by + 14, 15, ((int) (0xFF * fade) << 24) | ((messageOk ? 0xFFC8F0C4 : 0xFFFFC0B8) & 0xFFFFFF));
        } else {
            float kx = m;
            kx = hint(ui, kx, by + 10, "Arrows", "Move");
            kx = hint(ui, kx + 22, by + 10, "Enter", main);
            hint(ui, kx + 22, by + 10, "Esc", "Close");
        }
    }
    static float hint(Ui2D ui, float x, float y, String key, String what) {
        float e = ShopFrame.keycap(ui, key, x, y);
        ui.text(ui.body, what, e + 10, y + 5, 14, Style.DIM);
        return e + 10 + ui.width(ui.body, what, 14);
    }
}
