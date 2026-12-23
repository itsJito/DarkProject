package dark.ui;

import dark.econ.Stores;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.item.ItemStack;
import rpg.objects.Furniture;
import rpg.ui.*;

/** The front of the machine. Pick it off the glass or key its code; it drops, you've got it. */
public final class VendingScreen implements Screen {
    private static final int RED = 0xFFA8322C, RED_DARK = 0xFF74211D, GLASS = 0xFF14181B, STEEL = 0xFF9AA3A8, LCD = 0xFF10261A, GREEN = 0xFF86EEA0, CARD = 0xFFF2EBD8;
    private final Rpg g; private final String store; private final Furniture machine;
    private String typed = "", message = "MAKE A CHOICE";
    private int focus; private float fall = 9; private Stores.Line falling;

    public VendingScreen(Rpg g, String store, Furniture machine) { this.g = g; this.store = store; this.machine = machine; }
    private Stores.Store store() { return g.city.stores.get(store); }
    private List<Stores.Line> lines() { return new ArrayList<>(store().lines.values()); }
    private static String code(int i) { return (char) ('A' + i / 3) + String.valueOf(i % 3 + 1); }
    private long price(Stores.Line l) { return g.city.money.tax.total(g.city.stores.quote(store(), g.city.me, l, 1)); }
    private void key(String k) {
        if (g.ui != null) g.ui.deviceSound("UIbutton2", .4f);
        typed = typed.length() >= 2 ? k : typed + k;
        message = typed;
        if (typed.length() < 2) return;
        for (int i = 0; i < lines().size(); i++) if (code(i).equals(typed)) { buy(i); return; }
        message = "NO SUCH CODE"; typed = "";
    }
    /** Null when it dropped. */
    public String buy(int i) {
        if (i < 0 || i >= lines().size() || fall < .8f) return "Wait.";
        Stores.Line l = lines().get(i);
        focus = i; typed = "";
        String why = g.city.services.buy(store(), l.sku, 1);
        if (why == null) { g.city.smart.fell(machine); falling = l; fall = 0; message = "THANK YOU"; if (g.sfx != null) g.sfx.play("metal.light", machine.x, machine.floor + .4f, machine.z, .6f); }
        else message = l.qty <= 0 ? "SOLD OUT" : why.startsWith("Not enough") ? "NOT ENOUGH " + g.city.money.payLabel().toUpperCase() : why.toUpperCase();
        if (g.ui != null) g.ui.deviceSound(why == null ? "UI_select" : "UI_windowclose", .5f);
        return why;
    }
    @Override public boolean nav(int dx, int dy, boolean confirm, boolean back) {
        if (confirm) { buy(focus); return true; }
        if (dx == 0 && dy == 0) return false;
        focus = Math.clamp(focus + dx + dy * 3, 0, lines().size() - 1); return true;
    }

    @Override public void draw(Ui2D ui, int w, int h, float dt) {
        fall += dt;
        ui.rect(0, 0, w, h, 0xB4080606);
        float ph = Math.min(700, h - 20), pw = Math.min(760, w - 24), x = (w - pw) / 2, y = (h - ph) / 2;
        ui.roundRect(x - 6, y - 6, pw + 12, ph + 12, 20, RED_DARK); ui.roundRect(x, y, pw, ph, 14, RED);
        ui.roundRect(x + 18, y + 16, pw - 36, 58, 8, 0xFFFFE6B0); ui.roundRect(x + 22, y + 20, pw - 44, 50, 6, 0xFFFFF3D6);
        ui.centered(ui.splash, "PARADISE SNACKS", x + pw / 2, y + 30, 28, RED);
        List<Stores.Line> ls = lines(); if (ls.isEmpty()) return;
        int rows = (ls.size() + 2) / 3;
        float side = 190, gx = x + 22, gy = y + 90, gw = pw - side - 44, gh = ph - 200, cw = gw / 3, rh = gh / rows;
        ui.roundRect(gx - 6, gy - 6, gw + 12, gh + 12, 6, STEEL); ui.rect(gx, gy, gw, gh, GLASS);
        for (int r = 0; r < rows; r++) for (int k = 0; k < 14; k++) ui.rect(gx, gy + r * rh + k * 5, gw, 5, ((26 - k * 2) << 24) | 0xFFF0C8);
        for (int i = 0; i < ls.size(); i++) {
            Stores.Line l = ls.get(i); if (l.def() == null) continue;
            float bx = gx + i % 3 * cw, by = gy + i / 3 * rh, icon = Math.min(cw - 44, rh - 74), ix = bx + (cw - icon) / 2, iy = by + 14;
            boolean over = ui.hover(bx, by, cw, rh), on = over || focus == i;
            if (on) { ui.rect(bx + 3, by + 3, cw - 6, rh - 6, 0x20FFFFFF); ui.border(bx + 3, by + 3, cw - 6, rh - 6, 2, 0xFFFFD98A); }
            if (g.ui != null && l.qty > 0) { if (l.qty > 1) g.ui.itemIcon(ui, new ItemStack(l.def(), 1), ix + 9, iy - 7, icon, icon, .42f); g.ui.itemIcon(ui, new ItemStack(l.def(), 1), ix, iy, icon, icon, 1); }
            else ui.centered(ui.menu, "SOLD OUT", bx + cw / 2, iy + icon / 2 - 8, 14, 0xFFE0705E);
            for (int k = 0; k < 7; k++) ui.ring(bx + cw * .5f + (k - 3) * 11, by + rh - 52, 7, 1.6f, 0xFF69737A);
            ui.rect(bx + 2, by + rh - 44, cw - 4, 5, STEEL);
            ui.roundRect(bx + 10, by + rh - 36, cw - 20, 27, 4, CARD);
            ui.text(ui.menu, code(i), bx + 18, by + rh - 31, 15, RED); ui.right(ui.menu, "$" + price(l), bx + cw - 18, by + rh - 31, 15, 0xFF26211C);
            if (ui.clicked(bx, by, cw, rh)) buy(i);
        }
        for (int k = 0; k < 3; k++) ui.line(gx + 30 + k * 16, gy + gh * .45f, gx + 120 + k * 16, gy + 6, 5 - k, 0x0EFFFFFF);
        // the tray, and whatever's on its way down to it
        float ty = y + ph - 92; ui.roundRect(gx, ty, gw, 72, 8, 0xFF1A1D20); ui.roundRect(gx + 8, ty + 8, gw - 16, 34, 5, 0xFF3A4148); ui.centered(ui.body, "PUSH", gx + gw / 2, ty + 17, 13, 0xFFB9C2C8);
        if (falling != null && fall < 2.2f && g.ui != null) { float u = Math.min(1, fall / .5f); g.ui.itemIcon(ui, new ItemStack(falling.def(), 1), gx + gw / 2 - 30, gy + gh - 130 + (ty + 4 - gy - gh + 130) * u * u, 60, 60, 1); }
        // the business side
        float sx = x + pw - side + 4, sw = side - 26;
        ui.roundRect(sx, gy - 6, sw, ph - 110, 8, 0xFF2A2F33); ui.border(sx, gy - 6, sw, ph - 110, 1, 0x40FFFFFF);
        ui.roundRect(sx + 12, gy + 8, sw - 24, 64, 5, LCD); ui.centered(ui.menu, fit(ui, message, sw - 36), sx + sw / 2, gy + 20, 14, GREEN);
        long cash = g.city.money.pocketOf(g.city.me); boolean card = g.city.money.payWith == dark.econ.Money.Route.CHECKING;
        ui.centered(ui.body, "$" + String.format("%,d", card ? g.city.money.checkingOf(g.city.me) : cash), sx + sw / 2, gy + 45, 14, 0xFF5CA874);
        String[] keys = {"A", "B", "C", "1", "2", "3"}; float kw = (sw - 40) / 3, ky = gy + 86;
        for (int i = 0; i < 6; i++) if (Style.button(ui, keys[i], sx + 12 + i % 3 * (kw + 8), ky + i / 3 * 48, kw, 42, true)) key(keys[i]);
        ky += 108; ui.roundRect(sx + 30, ky, sw - 60, 34, 4, STEEL); ui.rect(sx + 42, ky + 15, sw - 84, 4, 0xFF08090A);
        ui.disc(sx + sw / 2, ky + 62, 15, STEEL); ui.rect(sx + sw / 2 - 1.5f, ky + 53, 3, 18, 0xFF08090A);
        float py = gy - 6 + ph - 110 - 104;
        if (Style.button(ui, g.city.money.payLabel(), sx + 12, py, sw - 24, 40, true)) { g.city.money.nextPay(); if (g.ui != null) g.ui.deviceSound("UI_select", .4f); }
        if (Style.button(ui, "Close", sx + 12, py + 48, sw - 24, 40, true) && g.ui != null) g.ui.escape();
    }
    private static String fit(Ui2D ui, String s, float w) { while (s.length() > 3 && ui.width(ui.menu, s, 14) > w) s = s.substring(0, s.length() - 1); return s; }
}
