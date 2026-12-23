package dark.ui;

import rpg.Rpg;
import rpg.objects.Furniture;
import rpg.ui.*;

/** The bedside: how long, and what time that makes it. Drag round the clock, or use the arrows. */
public final class BedScreen implements Screen {
    private static final int INK = 0xF20E1220, FACE = 0xFF1A2138, LINE = 0xFF39456B, MOON = 0xFFF1E3B0, SLEEP = 0xFF7C93E8;
    private final Rpg g; private final Furniture bed;
    public int hours;
    private boolean saved, dragging, leaving;

    public BedScreen(Rpg g, Furniture bed) {
        this.g = g; this.bed = bed;
        double h = g.state.hourOfDay();
        hours = h >= 20 || h < 4 ? Math.max(1, (int) Math.round((7 - h + 24) % 24)) : 8;   // up at seven if it's anything like bedtime
    }
    private static String clock(double h) { h = (h + 24) % 24; int t = (int) Math.round(h * 60) % 1440; return String.format("%02d:%02d", t / 60, t % 60); }
    private void set(int h) { int n = Math.clamp(h, 1, 12); if (n != hours && g.ui != null) g.ui.deviceSound("UI_select", .3f); hours = n; }
    private void sleep() { leaving = true; if (g.ui != null) g.ui.escape(); g.city.smart.sleep(bed, hours * 60); }
    private void save() { saved = new rpg.SaveSystem(g).manual(g.savePath()); if (g.ui != null) g.ui.deviceSound(saved ? "UI_select" : "UI_windowclose", .5f); }
    @Override public boolean closed() { return leaving; }
    @Override public boolean nav(int dx, int dy, boolean confirm, boolean back) {
        if (confirm) { sleep(); return true; }
        if (dx != 0 || dy != 0) { set(hours + (dx != 0 ? dx : -dy)); return true; }
        return false;
    }

    @Override public void draw(Ui2D ui, int w, int h, float dt) {
        ui.rect(0, 0, w, h, 0xA0060812);
        float pw = 480, ph = 560, x = (w - pw) / 2, y = Math.max(12, (h - ph) / 2), cx = x + pw / 2, cy = y + 232, r = 138;
        ui.roundRect(x, y, pw, ph, 20, INK);
        ui.roundRect(x + 1, y + 1, pw - 2, 64, 19, 0x18FFFFFF);
        ui.text(ui.splash, "SLEEP", x + 28, y + 20, 26, 0xFFF0EEE4);
        double now = g.state.hourOfDay(), wake = now + hours;
        ui.right(ui.menu, "Now " + clock(now), x + pw - 28, y + 26, 15, 0xFFA8B0CC);
        // a day round the rim: midnight at the top, the night darker than the rest of it
        ui.disc(cx, cy, r + 16, 0xFF0A0D18);
        ui.disc(cx, cy, r, FACE);
        for (int i = 0; i < 96; i++) {
            double t = i / 4.0, a = t / 24 * Math.PI * 2; float s = (float) Math.sin(a), c = (float) -Math.cos(a);
            boolean in = ((t - now) % 24 + 24) % 24 <= hours, whole = i % 4 == 0;
            ui.line(cx + s * (r + 4), cy + c * (r + 4), cx + s * (r + 13), cy + c * (r + 13), whole ? 3.4f : 2.2f, in ? SLEEP : LINE);
        }
        for (int t = 0; t < 24; t += 6) { double a = t / 24.0 * Math.PI * 2; ui.flatCentered(String.valueOf(t), cx + (float) Math.sin(a) * (r - 20), cy - (float) Math.cos(a) * (r - 20) - 7, 14, 0xFF7E89AE); }
        hand(ui, cx, cy, r - 6, now, 0xFFA8B0CC, 6); hand(ui, cx, cy, r - 6, wake, MOON, 9);
        ui.disc(cx, cy, 82, INK);
        ui.centered(ui.money, hours + (hours == 1 ? " hour" : " hours"), cx, cy - 34, 34, 0xFFF4F1E6);
        ui.centered(ui.menu, "Wake " + clock(wake), cx, cy + 12, 17, MOON);
        // drag the wake mark round
        double mx = ui.mx - cx, my = ui.my - cy, d = Math.hypot(mx, my);
        if (ui.clicked(cx - r - 18, cy - r - 18, 2 * r + 36, 2 * r + 36) && d > 84) dragging = true;
        if (!ui.down) dragging = false;
        if (dragging) set((int) Math.round(((Math.atan2(mx, -my) / (2 * Math.PI) * 24 - now) % 24 + 24) % 24));
        if (ui.scroll != 0) { set(hours + (int) Math.signum(ui.scroll)); ui.scroll = 0; }
        float by = y + ph - 144;
        if (Style.button(ui, "-", x + 28, by, 52, 44, hours > 1)) set(hours - 1);
        if (Style.button(ui, "+", x + pw - 80, by, 52, 44, hours < 12)) set(hours + 1);
        // what it does for you, not a promise of anything else
        float rest = Math.min(1, hours / 7f);
        ui.text(ui.body, "Rest", x + 98, by + 3, 13, 0xFFA8B0CC); ui.right(ui.body, Math.round(rest * 100) + "%", x + pw - 98, by + 3, 13, 0xFFF0EEE4);
        ui.roundRect(x + 98, by + 25, pw - 196, 9, 4.5f, 0xFF283152); ui.roundRect(x + 98, by + 25, Math.max(9, (pw - 196) * rest), 9, 4.5f, SLEEP);
        float fy = y + ph - 74, bw = (pw - 56 - 20) / 3;
        if (Style.button(ui, "Sleep", x + 28, fy, bw, 48, true)) { sleep(); return; }
        if (Style.button(ui, saved ? "Saved" : "Save", x + 38 + bw, fy, bw, 48, !saved)) save();
        if (Style.button(ui, "Close", x + 48 + 2 * bw, fy, bw, 48, true) && g.ui != null) g.ui.escape();
    }
    private static void hand(Ui2D ui, float cx, float cy, float r, double hour, int color, float size) {
        double a = hour / 24 * Math.PI * 2; float s = (float) Math.sin(a), c = (float) -Math.cos(a);
        ui.line(cx + s * 84, cy + c * 84, cx + s * r, cy + c * r, 2.4f, color); ui.disc(cx + s * (r + 14), cy + c * (r + 14), size, color);
    }
}
