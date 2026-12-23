package dark.ui;

import dark.property.Leases;
import rpg.Rpg;
import rpg.objects.Container;
import rpg.ui.*;

/** The safe with its door open: cash on one shelf, whatever else on the other. */
public final class SafeScreen implements Screen {
    private static final int BODY = 0xFF25302D, EDGE = 0xFF3D4C47, GOLD = 0xFFC9A04A, VELVET = 0xFF46202A, NOTE = 0xFF7FA878, PAPER = 0xFFEDE8D8;
    private final Rpg g; private final Leases.Unit unit; private final Container items;
    private final StringBuilder typed = new StringBuilder();
    private String message = ""; private boolean ok;
    private boolean leaving;

    public SafeScreen(Rpg g, Leases.Unit unit, Container items) { this.g = g; this.unit = unit; this.items = items; }
    private long inside() { return g.city.ledger.balance(dark.smart.SmartObjects.safe(unit.id)); }
    private long carried() { return g.city.money.pocketOf(g.city.me); }
    private long amount() { return typed.isEmpty() ? 0 : Long.parseLong(typed.toString()); }
    private void type(String s) { if (typed.length() + s.length() <= 7 && !(typed.isEmpty() && s.startsWith("0"))) typed.append(s); click(); }
    private void click() { if (g.ui != null) g.ui.deviceSound("UIbutton2", .35f); }
    /** In is positive. */
    public String move(long n) {
        String why = g.city.smart.bank(unit, n);
        ok = why == null; message = ok ? "$" + String.format("%,d", Math.abs(n)) + (n > 0 ? " in" : " out") : why;
        if (ok) typed.setLength(0);
        if (g.ui != null) g.ui.sound(ok ? "LootCoinSmall" : "UI_windowclose", .5f);
        return why;
    }
    @Override public boolean closed() { return leaving; }

    @Override public void draw(Ui2D ui, int w, int h, float dt) {
        ui.rect(0, 0, w, h, 0xB0070909);
        float pw = Math.min(860, w - 32), ph = Math.min(560, h - 24), x = (w - pw) / 2, y = (h - ph) / 2;
        ui.roundRect(x - 10, y - 10, pw + 20, ph + 20, 20, 0xFF161D1B); ui.roundRect(x, y, pw, ph, 14, BODY);
        ui.border(x + 12, y + 12, pw - 24, ph - 24, 2, GOLD);
        for (int i = 0; i < 4; i++) ui.disc(i % 2 == 0 ? x + 24 : x + pw - 24, i < 2 ? y + 24 : y + ph - 24, 5, EDGE);
        ui.text(ui.splash, "SAFE", x + 40, y + 30, 28, PAPER); ui.right(ui.menu, unit.name, x + pw - 40, y + 38, 15, 0xFFA9B5AF);
        // the shelf: a banded stack for every bit of it, ten at most
        float lx = x + 36, ly = y + 80, lw = pw * .5f - 48, lh = ph - 116;
        ui.roundRect(lx, ly, lw, lh, 8, VELVET); ui.border(lx, ly, lw, lh, 2, 0x50000000);
        for (int i = 0; i < 9; i++) ui.rect(lx + 2, ly + 2 + i * 6, lw - 4, 6, (0x40 - i * 7) << 24);
        long in = inside(); int stacks = in <= 0 ? 0 : (int) Math.clamp(Math.ceil(in / 500.0), 1, 15);
        float shelf = ly + lh * .6f; ui.rect(lx, shelf, lw, 7, 0xFF7C878A); ui.rect(lx, shelf + 7, lw, 4, 0x60000000);
        for (int i = 0; i < stacks; i++) {
            float sx = lx + 26 + i % 5 * (lw - 52) / 5, sw = (lw - 52) / 5 - 8, sy = shelf - 20 - i / 5 * 21;
            ui.roundRect(sx, sy, sw, 20, 2, NOTE); for (int k = 1; k < 5; k++) ui.rect(sx, sy + k * 4, sw, 1, 0x38203820); ui.rect(sx + sw * .38f, sy, sw * .24f, 20, 0xFFE8DDB4);
        }
        if (stacks == 0) ui.centered(ui.body, "Empty", lx + lw / 2, shelf - 34, 15, 0x90FFFFFF);
        ui.centered(ui.money, "$" + String.format("%,d", in), lx + lw / 2, ly + 22, 38, 0xFFF3E7BE);
        int n = items.contents.stacks().size();
        var things = items.contents.stacks();
        for (int i = 0; i < Math.min(5, n); i++) if (g.ui != null) g.ui.itemIcon(ui, things.get(i), lx + 20 + i * (lw - 40) / 5, shelf + 22, (lw - 40) / 5 - 6, 52, 1);
        if (Style.button(ui, n == 0 ? "Items" : "Items (" + n + ")", lx + 20, ly + lh - 60, lw - 40, 44, true) && g.ui != null) { leaving = true; g.ui.escape(); g.ui.openContainer(items); return; }
        // the count
        float rx = x + pw * .5f + 12, rw = pw * .5f - 48;
        ui.text(ui.body, "Cash on you", rx, ly + 2, 13, 0xFFA9B5AF); ui.right(ui.money, "$" + String.format("%,d", carried()), rx + rw, ly - 4, 20, Style.CASH);
        ui.roundRect(rx, ly + 30, rw, 58, 6, 0xFF111715); ui.border(rx, ly + 30, rw, 58, 1, EDGE);
        ui.right(ui.money, "$" + String.format("%,d", amount()), rx + rw - 18, ly + 42, 30, typed.isEmpty() ? 0xFF66736D : PAPER);
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "C", "0", "00"};
        float ky = ly + 98, kh = Math.min(50, (lh - 98 - 118) / 4 - 6), kw = (rw - 16) / 3;
        for (int i = 0; i < 12; i++) if (Style.button(ui, keys[i], rx + i % 3 * (kw + 8), ky + i / 3 * (kh + 6), kw, kh, true)) { if (keys[i].equals("C")) { typed.setLength(0); click(); } else type(keys[i]); }
        float by = ly + lh - 104, bw = (rw - 8) / 2;
        long a = amount();
        if (Style.button(ui, a == 0 ? "All in" : "Put in", rx, by, bw, 46, carried() > 0)) move(a == 0 ? carried() : a);
        if (Style.button(ui, a == 0 ? "All out" : "Take out", rx + bw + 8, by, bw, 46, in > 0)) move(-(a == 0 ? Math.min(in, g.city.money.pocketMax - carried()) : a));
        if (!message.isEmpty()) ui.text(ui.body, message, rx, by + 66, 14, ok ? Style.GOOD : Style.BAD);
        if (Style.button(ui, "Close", rx + rw - 110, by + 56, 110, 40, true) && g.ui != null) g.ui.escape();
    }
}
