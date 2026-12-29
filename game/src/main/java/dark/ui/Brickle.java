package dark.ui;

import dark.phone.Phone;
import dark.phone.Tones;
import java.util.ArrayList;
import java.util.List;
import rpg.ui.Ui2D;

/**
 * The Brickle: two slabs of metal and a hinge. The lid swings up off the keypad, little clock on the outside, proper
 * screen on the inside, and the keys are cut out of one sheet with blue light coming up through the gaps.
 */
final class Brickle {
    /** The lid and the base, in their own units; the glass set into the lid; the display's own dots. */
    static final float W = 360, LID = 476, BASE = 500, GX = 42, GY = 72, GW = 276, GH = 345, DOTS_W = 176, DOTS_H = 220;
    static final float TS = 1.8f, DOT = 3;
    static final int TW = (int) (W * TS), LH = (int) (LID * TS), BH = (int) (BASE * TS), SW = (int) (DOTS_W * DOT), SH = (int) (DOTS_H * DOT);
    static final double OPEN = .62, CLOSE = .42;
    /** Which way it was folded: 0 shut to 1 open. */
    private static final int LIT = 0xFF3A86C4;

    record Key(String id, float x, float y, float w, float h) {}
    static final List<Key> KEYS = new ArrayList<>();
    static {
        KEYS.add(new Key("softL", 26, 26, 92, 42)); KEYS.add(new Key("menu", 134, 22, 92, 40)); KEYS.add(new Key("softR", 242, 26, 92, 42));
        KEYS.add(new Key("web", 26, 78, 72, 48)); KEYS.add(new Key("clear", 262, 78, 72, 48));
        KEYS.add(new Key("send", 26, 136, 72, 52)); KEYS.add(new Key("end", 262, 136, 72, 52));
        String k = Tones.KEYS;
        for (int i = 0; i < 12; i++) KEYS.add(new Key(String.valueOf(k.charAt(i)), 26 + (i % 3) * 104, 204 + (i / 3) * 52, 100, 48));
    }
    private static final String[] LETTERS = {"", "abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz", "", "+", ""};
    static final float RX = 180, RY = 130, RING = 56, HUB = 24;

    private final PhoneScreen p;
    private int lidTex, coverTex, baseTex, lcd;
    private float[] lidAt, baseAt;
    String pressed = ""; double pressedAt = -9, touchedAt;
    private boolean snapped, shut; double toneAt = -9;
    /** Numbers punched in on the idle screen. */
    String dialled = "";
    boolean menu;

    Brickle(PhoneScreen p) { this.p = p; touchedAt = p.hud.now; }

    void press(String key) { pressed = key; pressedAt = touchedAt = p.hud.now; }
    void sound(String n, float gain) { if (p.dev().keyTones || !n.matches("brickle\\.([0-9]|star|hash|key|nav|select|back)")) p.hud.deviceSound(n, gain); }

    // ------------------------------------------------------------------ keys
    /** A key on the thing itself, whoever's finger it was. */
    void key(String k) {
        press(k);
        var v = p.top(); boolean home = v.kind == PhoneScreen.Kind.HOME, idle = home && !menu;
        if (p.city.phone.call != null && v.kind == PhoneScreen.Kind.CALL) {
            boolean ringing = p.city.phone.call.state == Phone.CallState.RINGING;
            if (ringing && (k.equals("send") || k.equals("softL"))) { sound("brickle.send", .6f); p.city.phone.accept(); }
            else if (k.equals("end") || k.equals("softR") || k.equals("clear")) { sound("brickle.end", .6f); p.city.phone.decline(); p.pop(); }
            else if (k.length() == 1) sound(Tones.of(k.charAt(0)), .4f);
            return;
        }
        switch (k) {
            case "up" -> p.nav(0, -1, false, false); case "down" -> p.nav(0, 1, false, false);
            case "left" -> p.nav(-1, 0, false, false); case "right" -> p.nav(1, 0, false, false);
            case "ok" -> p.nav(0, 0, true, false);
            case "softL" -> { if (idle && dialled.isEmpty()) p.openApp("contacts"); else p.nav(0, 0, false, true); }
            case "softR" -> { if (idle && dialled.isEmpty()) p.openApp("messages"); else if (idle) dial(); else p.nav(0, 0, true, false); }
            case "menu" -> { while (!p.atHome()) p.pop(); menu = true; dialled = ""; sound("brickle.select", .5f); }
            case "web" -> { sound("brickle.key", .5f); p.openApp("town"); }
            case "clear" -> p.nav(0, 0, false, true);
            case "send" -> { if (!idle) sound("brickle.key", .5f); else if (dialled.isEmpty()) p.openApp("contacts"); else dial(); }
            case "end" -> { sound("brickle.end", .5f); if (p.atHome() && !menu && dialled.isEmpty()) p.close(); else { p.home(); menu = false; dialled = ""; } }
            default -> { sound(Tones.of(k.charAt(0)), .5f); if (idle && dialled.length() < 12) dialled += k; }
        }
    }
    private void dial() {
        String n = dialled; dialled = "";
        if (n.equals("911")) { sound("brickle.send", .6f); p.emergency(); }
        else { sound("brickle.error", .6f); p.city.notices.post("That number isn't in service."); }
    }
    /** The home screen's keys. */
    boolean nav(PhoneScreen.View v, int dx, int dy, boolean ok) {
        if (dx != 0) press(dx < 0 ? "left" : "right"); if (dy != 0) press(dy < 0 ? "up" : "down"); if (ok) press("ok");
        if (!menu) {
            if (ok && !dialled.isEmpty()) dial();
            else if (ok) { menu = true; v.focus = 0; sound("brickle.select", .5f); }
            else if (dx != 0) p.openApp(dx < 0 ? "contacts" : "messages");
            else if (dy != 0) p.openApp(dy < 0 ? "camera" : "map");
            return true;
        }
        int n = Phone.APPS.length;
        if (dx != 0) v.focus = Math.floorMod(v.focus + dx, n);
        if (dy != 0) v.focus = Math.floorMod(v.focus + dy * 3, n);
        if (dx != 0 || dy != 0) sound("brickle.nav", .5f);
        if (ok) p.openApp(Phone.APPS[v.focus]);
        return true;
    }
    /** Back out of a number, then the menu. False: nothing left to back out of, shut it. */
    boolean back() {
        press("clear");
        if (!dialled.isEmpty()) { dialled = dialled.substring(0, dialled.length() - 1); sound("brickle.key", .5f); return true; }
        if (menu) { menu = false; sound("brickle.back", .5f); return true; }
        return false;
    }

    // ------------------------------------------------------------------ the thing itself
    /** Returns false once it's shut and gone. */
    boolean draw(Ui2D ui, int w, int h, double opened, double closing) {
        double now = p.hud.now;
        float k = closing >= 0 ? 1 - (float) Math.min(1, (now - closing) / CLOSE) : (float) Math.min(1, (now - opened) / OPEN);
        if (closing >= 0 && k <= 0) return false;
        // up out of the pocket first, then the thumb goes under the lid
        float rise = ease(k / .42f), swing = clamp((k - .26f) / .68f); swing = closing >= 0 ? swing * swing : back(swing);
        if (closing < 0 && !snapped && k > .2f) { snapped = true; p.hud.deviceSound("brickle.open", .65f); }
        if (closing >= 0 && !shut) { shut = true; p.hud.deviceSound("brickle.close", .7f); }
        var c = p.city.phone.call;
        if (c != null && c.state == Phone.CallState.DIALING && now > toneAt) { toneAt = now + 3.2; p.hud.deviceSound("brickle.ringback", .35f); }
        p.g.player.phoneUp = Math.min(1, k * 1.15f); p.g.player.phoneShell = 0x50565E; p.g.player.phoneFlip = true;
        if (lidTex == 0) { lidTex = ui.targetTexture(TW, LH); coverTex = ui.targetTexture(TW, LH); baseTex = ui.targetTexture(TW, BH); lcd = ui.targetTexture(SW, SH); }
        ui.alpha = 1;
        float lit = now - touchedAt < 14 ? 1 : Math.max(.28f, 1 - (float) (now - touchedAt - 14) / 1.5f);
        if (closing >= 0) lit *= k;
        lit *= clamp((swing - .35f) / .4f);
        float back = lit; lit *= .55f + .225f * p.dev().bright;
        ui.beginTarget(lcd, 0xFF05070A); display(ui, lit); ui.endTarget(lcd);
        ui.beginTarget(lidTex, 0); lid(ui); ui.rectTex(lcd, GX * TS, GY * TS, GW * TS, GH * TS, 0, 1, 1, 0, 0xFFFFFFFF); glass(ui); ui.endTarget(lidTex);
        if (swing < .55f) { ui.beginTarget(coverTex, 0); cover(ui); ui.endTarget(coverTex); }
        ui.beginTarget(baseTex, 0); base(ui, back); ui.endTarget(baseTex);

        // hinge in the middle. the base lies back towards you a bit, so it's shorter and wider at the bottom
        float s = h * .90f / (LID + BASE * .86f), pw = W * s, ph = LID * s, bh = BASE * .86f * s;
        float cx = w - pw * .5f - w * .042f, hy = h - bh - h * .03f + (1 - rise) * h * .62f;
        float roll = (float) Math.toRadians(-3.2 - (1 - rise) * 9 + (closing < 0 ? Math.sin(now * 1.3) * .25 : 0));
        baseAt = place(new float[][]{{-pw / 2, -2}, {pw / 2, -2}, {pw * .53f, bh}, {-pw * .53f, bh}}, cx, hy, roll);
        double th = Math.PI * .96 * swing;   // 0 lying on the keys, half turn and it's stood up
        float y = (float) -Math.cos(th), near = (float) Math.sin(th) * .24f, half = pw / 2 * (y < 0 || swing < .5f ? 1 + near + .02f * (1 - swing) : 1 + near * .8f - .025f);
        float edge = -y * ph * (y < 0 ? .86f : 1);
        boolean inside = th > Math.PI / 2;
        float[] open = place(new float[][]{{-half, edge}, {half, edge}, {pw / 2, 0}, {-pw / 2, 0}}, cx, hy, roll);
        shadow(ui, baseTex, baseAt, 0xFF565C64);
        ui.warp(baseTex, baseAt, 0xFFFFFFFF, 12, true);
        if (Math.abs(edge) > 3) {
            if (inside) { lidAt = open; shadow(ui, lidTex, open, 0xFF565C64); ui.warp(lidTex, open, shade(.72f + .28f * (float) Math.sin(th - Math.PI / 2)), 12, true); }
            else {
                // seen from outside its top edge is the hinge
                float[] out = place(new float[][]{{-pw / 2, 0}, {pw / 2, 0}, {half, edge}, {-half, edge}}, cx, hy, roll);
                lidAt = null; shadow(ui, coverTex, out, 0xFF4E545C); ui.warp(coverTex, out, shade(1 - .3f * (float) Math.sin(th)), 12, true);
            }
        }
        hinge(ui, cx, hy, pw, s, roll);
        ui.alpha = rise;
        String hint = p.top().kind == PhoneScreen.Kind.HOME ? menu ? "Arrows  Move     Enter  Open     Backspace  Back" : "Enter  Menu     Arrows  Shortcuts     Backspace  Put away" : "Arrows  Move     Enter  Select     Backspace  Back";
        ui.right(ui.notify, hint, cx - pw * .56f - 18, h - h * .035f - 18, 14, 0xE0FFFFFF);
        ui.alpha = 1;
        return true;
    }
    private static float[] place(float[][] c, float cx, float cy, float roll) { float a = (float) Math.cos(roll), b = (float) Math.sin(roll); float[] o = new float[8]; for (int i = 0; i < 4; i++) { o[i * 2] = cx + c[i][0] * a - c[i][1] * b; o[i * 2 + 1] = cy + c[i][0] * b + c[i][1] * a; } return o; }
    private static float[] moved(float[] f, float dx, float dy) { float[] o = f.clone(); for (int i = 0; i < 4; i++) { o[i * 2] += dx; o[i * 2 + 1] += dy; } return o; }
    private static void shadow(Ui2D ui, int tex, float[] at, int edge) {
        for (int i = 3; i >= 1; i--) ui.warp(tex, moved(at, 6 + i * 5, 9 + i * 5), Math.max(5, 24 - i * 5) << 24, 1, true);
        for (int i = 5; i >= 1; i--) ui.warp(tex, moved(at, -i * .9f, i * .8f), edge, 1, true);
    }
    private static int shade(float v) { int x = Math.round(255 * clamp(v)); return 0xFF000000 | x << 16 | x << 8 | x; }
    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
    private static float ease(float t) { t = clamp(t); return 1 - (1 - t) * (1 - t) * (1 - t); }
    /** Springs past the stop and settles. */
    private static float back(float t) { float u = 1 - t; return clamp(1 - u * u * u) + (t > .8f && t < 1 ? .025f * (float) Math.sin((t - .8f) / .2f * Math.PI) : 0); }

    /** Brushed metal: a fall of light down it and the grain across. */
    private static void metal(Ui2D ui, float x, float y, float w, float h, float r, int hi, int lo) {
        ui.roundRect(x, y, w, h, r, PhoneScreen.mix(hi, lo, .5f));
        int n = 40; float in = r * .3f;
        for (int i = 0; i < n; i++) {
            float yy = y + h * i / n, d = Math.min(yy - y, y + h - yy - h / n), cut = d < r ? r - (float) Math.sqrt(Math.max(0, r * r - (r - d) * (r - d))) : 0;
            ui.rect(x + cut, yy, w - cut * 2, h / n + 1, PhoneScreen.mix(hi, lo, i / (float) (n - 1)));
        }
        for (int i = 0; i < h; i += 3) { float d = Math.min(i, h - i), cut = d < r ? r - (float) Math.sqrt(Math.max(0, r * r - (r - d) * (r - d))) : 0; ui.rect(x + cut, y + i, w - cut * 2, 1, (i * 37 % 11 < 5 ? 0x0CFFFFFF : 0x0A000000)); }
    }
    private void hinge(Ui2D ui, float cx, float hy, float pw, float s, float roll) {
        float hh = 13 * s, a = (float) Math.cos(roll), b = (float) Math.sin(roll);
        for (int i = 0; i < 12; i++) {
            float t = i / 11f, y = -hh + 2 * hh * t, v = .35f + .65f * (float) Math.pow(Math.sin(Math.PI * Math.min(1, t * .85f + .12f)), 1.5); int c = PhoneScreen.mix(0xFF3A3F47, 0xFFD9DEE4, v);
            for (float[] q : new float[][]{{-.5f, -.36f}, {-.35f, .35f}, {.36f, .5f}}) { float x0 = q[0] * pw, x1 = q[1] * pw; ui.line(cx + x0 * a - y * b, hy + x0 * b + y * a, cx + x1 * a - y * b, hy + x1 * b + y * a, 2 * hh / 11 + 1, c); }
        }
    }

    private void cover(Ui2D ui) {
        float s = TS;
        metal(ui, 0, 0, W * s, LID * s, 30 * s, 0xFF6B727B, 0xFF33383F);
        ui.roundRect(12 * s, 26 * s, 336 * s, 2 * s, s, 0x30FFFFFF);
        // lens, and the little clock under it
        ui.disc(180 * s, 78 * s, 26 * s, 0xFFB9BFC7); ui.disc(180 * s, 78 * s, 23 * s, 0xFF15181D); ui.disc(180 * s, 78 * s, 13 * s, 0xFF06080B); ui.ring(180 * s, 78 * s, 14 * s, 1.5f * s, 0xFF3B4350); ui.disc(174 * s, 72 * s, 4 * s, 0x90A8C8FF);
        ui.roundRect(92 * s, 122 * s, 176 * s, 132 * s, 14 * s, 0xFF0B0E12); ui.roundRect(108 * s, 136 * s, 144 * s, 104 * s, 4 * s, 0xFF16324F);
        for (int i = 0; i < 10; i++) ui.rect(108 * s, (136 + i * 10.4f) * s, 144 * s, 10.4f * s, 0x05FFFFFF * (10 - i) & 0x2FFFFFFF);
        var c = p.city.phone.call; int n = p.city.phone.unread(); boolean ring = c != null && c.state == Phone.CallState.RINGING;
        if (ring) { ui.flatCentered(ui.body, "Call", 180 * s, 160 * s, 15 * s, 0xFFA9CFF2); ui.flatCentered(ui.mission, c.name, 180 * s, 186 * s, fit(ui, ui.mission, c.name, 24 * s, 134 * s), 0xFFE4F2FF); }
        else { ui.flatCentered(ui.mission, clock(), 180 * s, 158 * s, 38 * s, 0xFFE4F2FF); String line = n > 0 ? n + " new" : day(); ui.flatCentered(ui.body, line, 180 * s, 208 * s, fit(ui, ui.body, line, 14 * s, 136 * s), n > 0 ? 0xFFFFE08A : 0xFFA9CFF2); } bars(ui, 114 * s, 142 * s, s, 0xFFCFE6FF); battery(ui, 226 * s, 142 * s, s, 0xFFCFE6FF);
        ui.disc(180 * s, 372 * s, 36 * s, 0xFF2B3036); ui.disc(180 * s, 371 * s, 33 * s, 0xFF565D66); ui.ring(180 * s, 371 * s, 33 * s, 2 * s, 0x60FFFFFF); logo(ui, 180 * s, 371 * s, 20 * s, 0xFFC4CAD1);
    }
    /** A brick. Obviously. */
    private static void logo(Ui2D ui, float cx, float cy, float r, int c) {
        float w = r * 1.7f, h = r * .42f, g = r * .12f;
        for (int row = -1; row <= 1; row++) { float y = cy + row * (h + g) - h / 2; if (row == 0) { ui.rect(cx - w / 2, y, w * .24f, h, c); ui.rect(cx - w * .22f, y, w * .44f, h, c); ui.rect(cx + w * .26f, y, w * .24f, h, c); } else { ui.rect(cx - w / 2, y, w * .47f, h, c); ui.rect(cx + w * .03f, y, w * .47f, h, c); } }
    }
    private void lid(Ui2D ui) {
        float s = TS;
        metal(ui, 0, 0, W * s, LID * s, 30 * s, 0xFF666D76, 0xFF3B4047);
        ui.roundRect(8 * s, 8 * s, 344 * s, 452 * s, 24 * s, 0xFF20252B); ui.roundRect(10 * s, 10 * s, 340 * s, 448 * s, 22 * s, 0xFF0C0F13);
        for (int i = 0; i < 26; i++) ui.rect(12 * s, (32 + i * 4) * s, 336 * s, 4 * s, (26 - i) / 3 << 24 | 0xFFFFFF);
        // earpiece
        ui.roundRect(138 * s, 26 * s, 84 * s, 13 * s, 6.5f * s, 0xFF8B929B); ui.roundRect(140 * s, 28 * s, 80 * s, 9 * s, 4.5f * s, 0xFF07090B);
        for (int i = 0; i < 12; i++) ui.rect((145 + i * 6) * s, 30 * s, 3 * s, 5 * s, 0xFF343A42);
        ui.rect((GX - 2) * s, (GY - 2) * s, (GW + 4) * s, (GH + 4) * s, 0xFF2A3037);
        ui.flatCentered(ui.menu, "B R I C K L E", 180 * s, 428 * s, 15 * s, 0xFFC8CED6);
    }
    private void glass(Ui2D ui) {
        float s = TS;
        // a streak of whatever light's about
        for (int i = 0; i < 30; i++) { float a = i / 30f, y0 = GY + GH * .55f * a, x1 = GX + GW * (.95f - .85f * a); ui.rect(GX * s, y0 * s, (x1 - GX) * s, GH * .55f / 30 * s + 1, 0x09FFFFFF); }
    }

    private void base(Ui2D ui, float lit) {
        float s = TS; double now = p.hud.now;
        metal(ui, 0, 0, W * s, BASE * s, 30 * s, 0xFF5D646D, 0xFF2F343A);
        ui.roundRect(12 * s, 14 * s, 336 * s, 404 * s, 18 * s, 0xFF1C2025);
        // light first, then the sheet laid over it with the gaps left out
        int glow = PhoneScreen.mix(0xFF2B4256, LIT, lit);
        ui.roundRect(14 * s, 16 * s, 332 * s, 400 * s, 16 * s, glow);
        for (Key k : KEYS) plate(ui, k, s, lit, now);
        // the ring
        ui.disc(RX * s, RY * s, (RING + 9) * s, 0xFFB4BAC2); ui.disc(RX * s, RY * s, (RING + 4) * s, glow);
        ui.disc(RX * s, RY * s, (RING + 2) * s, 0xFF5B626B);
        for (String d : new String[]{"up", "down", "left", "right"}) {
            float dx = d.equals("left") ? -1 : d.equals("right") ? 1 : 0, dy = d.equals("up") ? -1 : d.equals("down") ? 1 : 0, r = 41, x = RX + dx * r, y = RY + dy * r; float on = held(d, now);
            if (on > 0) ui.disc(x * s, y * s, 15 * s, Math.round(90 * on) << 24 | 0x2F6FA8);
            ui.tri((x + dx * 6 - dy * 5) * s, (y + dy * 6 - dx * 5) * s, (x + dx * 6 + dy * 5) * s, (y + dy * 6 + dx * 5) * s, (x + dx * 11) * s, (y + dy * 11) * s, PhoneScreen.mix(0xFFB9C1CA, 0xFFB8E0FF, lit));
        }
        ui.disc(RX * s, RY * s, (HUB + 3) * s, glow); float on = held("ok", now); ui.disc(RX * s, RY * s, HUB * s, PhoneScreen.mix(0xFFD3D8DE, 0xFF7FA6CC, on)); ui.disc(RX * s, RY * s, 4.5f * s, PhoneScreen.mix(0xFF4B5561, 0xFF1E78C8, lit));
        // the chin, where the aerial is
        ui.roundRect(6 * s, 428 * s, 348 * s, 62 * s, 24 * s, 0xFF3D434A); for (int i = 0; i < 12; i++) ui.roundRect(8 * s, (430 + i * 1.6f) * s, 344 * s, (58 - i * 3.2f) * s, 22 * s, 0x08FFFFFF);
        ui.rect(30 * s, 426 * s, 300 * s, 2 * s, 0x50000000); ui.roundRect(172 * s, 474 * s, 16 * s, 4 * s, 2 * s, 0xFF20252B);
        logo(ui, 180 * s, 452 * s, 12 * s, 0xFFAAB1BA);
    }
    private float held(String k, double now) { return pressed.equals(k) ? clamp(1 - (float) (now - pressedAt) / .16f) : 0; }
    private void plate(Ui2D ui, Key k, float s, float lit, double now) {
        float on = held(k.id, now), x = k.x * s, y = (k.y + on) * s, w = k.w * s, h = k.h * s, cx = x + w / 2, cy = y + h / 2; boolean digit = k.id.length() == 1;
        int hi = PhoneScreen.mix(0xFF727982, 0xFF4E6F90, on), lo = PhoneScreen.mix(0xFF454B53, 0xFF35506C, on), ink = PhoneScreen.mix(0xFFC6CDD5, 0xFFBFE3FF, lit);
        for (int i = 0; i < 8; i++) ui.roundRect(x, y + h * i / 8, w, h - h * i / 8, 5 * s, PhoneScreen.mix(hi, lo, i / 7f));
        ui.rect(x + 4 * s, y + s, w - 8 * s, s, 0x38FFFFFF); ui.rect(x + 4 * s, y + h - 2 * s, w - 8 * s, s, 0x28000000);
        switch (k.id) {
            case "softL", "softR" -> { ui.roundRect(cx - 15 * s, cy - 2 * s, 30 * s, 4 * s, 2 * s, ink); }
            case "menu" -> { for (int i = -1; i <= 1; i++) ui.roundRect(cx - 13 * s, cy + i * 7 * s - 1.5f * s, 26 * s, 3 * s, 1.5f * s, ink); }
            case "web" -> { ui.ring(cx, cy, 12 * s, 2 * s, ink); ui.line(cx - 12 * s, cy, cx + 12 * s, cy, 2 * s, ink); ui.line(cx, cy - 12 * s, cx, cy + 12 * s, 2 * s, ink); for (int q : new int[]{-1, 1}) { ui.line(cx, cy - 11 * s, cx + q * 6 * s, cy, 1.6f * s, ink); ui.line(cx + q * 6 * s, cy, cx, cy + 11 * s, 1.6f * s, ink); } }
            case "clear" -> ui.flatCentered(ui.menu, "CLR", cx, cy - 9 * s, 17 * s, ink);
            case "send" -> handset(ui, cx, cy, s, PhoneScreen.mix(0xFF5FA873, 0xFF5BE58A, lit), false);
            case "end" -> handset(ui, cx, cy, s, PhoneScreen.mix(0xFFB86060, 0xFFFF6A60, lit), true);
            default -> {
                int i = Tones.KEYS.indexOf(k.id.charAt(0)); boolean word = !LETTERS[i].isEmpty();
                ui.flatCentered(ui.mission, k.id, cx - (word ? 17 : 0) * s, cy - (k.id.equals("*") ? 9 : 15) * s, 29 * s, ink);
                if (word) ui.text(ui.body, LETTERS[i], cx + 1 * s, cy - 7 * s, 14.5f * s, ink);
            }
        }
    }
    private static void handset(Ui2D ui, float cx, float cy, float s, int c, boolean down) {
        float y = cy + (down ? 2 : 0) * s, t = 6 * s;
        if (down) { ui.line(cx - 13 * s, y - 1 * s, cx + 13 * s, y - 1 * s, t, c); ui.roundRect(cx - 17 * s, y - 3 * s, 9 * s, 11 * s, 2 * s, c); ui.roundRect(cx + 8 * s, y - 3 * s, 9 * s, 11 * s, 2 * s, c); }
        else { ui.line(cx - 9 * s, y - 9 * s, cx + 9 * s, y + 9 * s, t, c); ui.disc(cx - 9 * s, y - 9 * s, 6 * s, c); ui.disc(cx + 9 * s, y + 9 * s, 6 * s, c); }
    }

    // ------------------------------------------------------------------ the display, in its own 176 x 220
    private String clock() { int m = (int) Math.floor(p.g.state.hourOfDay() * 60) % 1440, h = m / 60 % 12; return (h == 0 ? 12 : h) + ":" + String.format("%02d", m % 60); }
    private String day() { return p.g.state.dateText().replaceAll(", \\d+$", ""); }
    private static void bars(Ui2D ui, float x, float y, float s, int c) { ui.line(x, y, x + 6 * s, y, 1.2f * s, c); ui.line(x + 3 * s, y, x + 3 * s, y + 9 * s, 1.2f * s, c); for (int i = 0; i < 4; i++) ui.rect(x + (8 + i * 3) * s, y + (7 - i * 2.2f) * s, 2 * s, (2 + i * 2.2f) * s, c); }
    private static void battery(Ui2D ui, float x, float y, float s, int c) { ui.border(x, y + s, 16 * s, 8 * s, s, c); ui.rect(x + 16 * s, y + 3 * s, 2 * s, 4 * s, c); for (int i = 0; i < 3; i++) ui.rect(x + (2 + i * 4.4f) * s, y + 3 * s, 3.4f * s, 4 * s, c); }

    private void display(Ui2D ui, float lit) {
        if (lit <= .02f) return;
        float d = DOT; var v = p.top(); p.clearTargets();
        boolean home = v.kind == PhoneScreen.Kind.HOME;
        if (home) wall(ui, d); else ui.rect(0, 0, SW, SH, PAPER);
        if (v.kind == PhoneScreen.Kind.TEXT) thread(ui, v, d);
        // status strip
        ui.rect(0, 0, SW, 14 * d, NAVY);
        bars(ui, 4 * d, 3 * d, d, 0xFFFFFFFF); battery(ui, 154 * d, 2 * d, d, 0xFFFFFFFF);
        if (p.city.phone.unread() > 0) { ui.border(130 * d, 3 * d, 12 * d, 8 * d, d, 0xFFFFE08A); ui.line(130 * d, 3 * d, 136 * d, 8 * d, d, 0xFFFFE08A); ui.line(142 * d, 3 * d, 136 * d, 8 * d, d, 0xFFFFE08A); }
        if (!home || menu) ui.flatCentered(ui.body, clock(), SW / 2f, 1.5f * d, 10 * d, 0xFFFFFFFF);
        String l = "Back", r = "Select";
        switch (v.kind) {
            case HOME -> { if (menu) { grid(ui, v, d); l = "Exit"; } else { idle(ui, d); l = dialled.isEmpty() ? "Contacts" : "Delete"; r = dialled.isEmpty() ? "Messages" : "Call"; } }
            case CALL -> { call(ui, d); boolean ring = p.city.phone.call != null && p.city.phone.call.state == Phone.CallState.RINGING; l = ring ? "Answer" : ""; r = ring ? "Ignore" : "End"; }
            case GALLERY -> { photos(ui, v, d); r = "View"; }
            case PHOTO -> { photo(ui, v, d); r = v.confirming ? "Yes" : "Delete"; l = v.confirming ? "No" : "Back"; }
            case TEXT -> { header(ui, v.title, d); r = ""; }
            default -> { list(ui, v, d); if (v.rows.isEmpty() || v.rows.get(Math.min(v.focus, v.rows.size() - 1)).action() == null) r = ""; }
        }
        // soft keys, and the menu mark between them
        ui.rect(0, 203 * d, SW, 17 * d, NAVY); l = l.toUpperCase(); r = r.toUpperCase();
        ui.text(ui.body, l, 4 * d, 205.5f * d, 10 * d, 0xFFFFFFFF); ui.text(ui.body, r, SW - 4 * d - ui.width(ui.body, r, 10 * d), 205.5f * d, 10 * d, 0xFFFFFFFF);
        for (int i = 0; i < 3; i++) ui.rect(84 * d, (207.5f + i * 3) * d, 8 * d, 1.5f * d, 0xFFB9D7F2);
        // the dots
        for (int x = 0; x < DOTS_W; x++) ui.rect(x * d, 0, 1, SH, 0x0C000000); for (int y = 0; y < DOTS_H; y++) ui.rect(0, y * d, SW, 1, 0x0C000000);
        if (lit < 1) ui.rect(0, 0, SW, SH, Math.round(215 * (1 - lit)) << 24);
    }
    private static float fit(Ui2D ui, Ui2D.Face f, String t, float size, float room) { float w = ui.width(f, t, size); return w > room ? size * room / w : size; }

    /** Swooshes. It was 2007, everything had swooshes. */
    private void wall(Ui2D ui, float d) {
        int[] c = Phone.BRICKLE_WALLS[Math.floorMod(p.dev().wallpaper, Phone.BRICKLE_WALLS.length)];
        for (int i = 0; i < 55; i++) ui.rect(0, i * 4 * d, SW, 4 * d + 1, PhoneScreen.mix(c[0], c[1], i / 54f));
        double t = 1.4;
        for (int band = 0; band < 3; band++) for (int i = 0; i < 44; i++) {
            double u = i / 43.0, y = 128 + band * 17 - 74 * Math.sin(u * 2.5 + band * .35 + .2 + Math.sin(t + band) * .06), thick = (10 + 26 * u) * (1 - band * .2);
            double u1 = (i + 1) / 43.0, y1 = 128 + band * 17 - 74 * Math.sin(u1 * 2.5 + band * .35 + .2 + Math.sin(t + band) * .06), thick1 = (10 + 26 * u1) * (1 - band * .2);
            float x0 = (float) u * SW, x1 = (float) u1 * SW, a = (float) y * d, b = (float) y1 * d;
            ui.quad(0, new float[]{x0, a, x1, b, x1, b + (float) thick1 * d, x0, a + (float) thick * d}, new float[8], (band == 1 ? 0x48 : 0x34) << 24 | (c[2 + band % 2] & 0xFFFFFF), 0);
            ui.quad(0, new float[]{x0, a, x1, b, x1, b + d, x0, a + d}, new float[8], 0x70FFFFFF, 0);
        }
    }
    private void idle(Ui2D ui, float d) {
        if (!dialled.isEmpty()) {
            ui.rect(8 * d, 60 * d, 160 * d, 62 * d, PAPER); ui.border(8 * d, 60 * d, 160 * d, 62 * d, d, 0xFF2C5680); ui.text(ui.body, "Number", 14 * d, 63 * d, 11 * d, 0xFF45617C);
            ui.text(ui.mission, dialled, 14 * d, 84 * d, fit(ui, ui.mission, dialled, 26 * d, 144 * d), 0xFF0C2036); return;
        }
        ui.flatCentered(ui.mission, clock(), SW / 2f, 32 * d, 27 * d, 0xFFFFFFFF);
        ui.flatCentered(ui.body, day(), SW / 2f, 63 * d, 11 * d, 0xFFFFFFFF);
        // what each side of the ring does
        String[] a = {"camera", "map", "contacts", "messages"}; float[][] at = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}}; float cx = SW / 2f, cy = 146 * d;
        for (int i = 0; i < 4; i++) { float x = cx + at[i][0] * 31 * d - 11 * d, y = cy + at[i][1] * 27 * d - 11 * d; PhoneScreen.glyph(ui, a[i], x + 4 * d, y + 4 * d, 14 * d, 0xFFFFFFFF); }
        ui.ring(cx, cy, 6 * d, 1.5f * d, 0xC0FFFFFF);
        int n = p.city.phone.unread(); if (n > 0) ui.flatCentered(ui.body, n + (n == 1 ? " new message" : " new messages"), cx, 187 * d, 11.5f * d, 0xFFFFE9A8);
    }
    private static final int PAPER = 0xFFF3F6F9, NAVY = 0xFF1B3F66, BAR = 0xFF2F6DB0;
    private static void header(Ui2D ui, String t, float d) { ui.rect(0, 14 * d, SW, 18 * d, PAPER); ui.rect(0, 31 * d, SW, d, NAVY); ui.text(ui.mission, t, 5 * d, 16.5f * d, fit(ui, ui.mission, t, 12.5f * d, 166 * d), 0xFF10202F); }
    private void grid(Ui2D ui, PhoneScreen.View v, float d) {
        ui.rect(0, 14 * d, SW, 190 * d, PAPER); int un = p.badge(Phone.APPS[v.focus]); header(ui, PhoneScreen.label(Phone.Model.BRICKLE, Phone.APPS[v.focus]) + (un > 0 ? " (" + un + ")" : ""), d);
        for (int i = 0; i < 6; i++) {
            boolean on = i == v.focus; float cx = (31 + (i % 3) * 57) * d, cy = (76 + (i / 3) * 76) * d, r = (on ? 20 : 16) * d;
            p.aim(i, cx - 28 * d, cy - 34 * d, 56 * d, 68 * d);
            if (on) { ui.rect(cx - 27 * d, cy - 29 * d, 54 * d, 58 * d, 0xFFD5E4F3); ui.border(cx - 27 * d, cy - 29 * d, 54 * d, 58 * d, d, BAR); }
            icon(ui, Phone.APPS[i], cx, cy, r);
        }
    }
    /** Little pictures, two colours each. That's your lot. */
    private static void icon(Ui2D ui, String a, float x, float y, float r) {
        int k = 0xFF1B2B3C; float t = Math.max(2, r * .1f);
        switch (a) {
            case "contacts" -> { ui.rect(x - r * .75f, y - r * .9f, r * 1.5f, r * 1.8f, k); ui.rect(x - r * .75f + t, y - r * .9f + t, r * 1.5f - 2 * t, r * 1.8f - 2 * t, 0xFFE0A34A); ui.rect(x - r * .5f, y - r * .9f, t, r * 1.8f, k); ui.disc(x + r * .12f, y - r * .25f, r * .24f, k); ui.rect(x - r * .25f, y + r * .12f, r * .74f, r * .36f, k); for (int i = 0; i < 4; i++) ui.rect(x - r * .92f, y - r * .7f + i * r * .42f, r * .3f, t, 0xFF6C7A88); }
            case "messages" -> { ui.rect(x - r, y - r * .68f, r * 2, r * 1.36f, k); ui.rect(x - r + t, y - r * .68f + t, r * 2 - 2 * t, r * 1.36f - 2 * t, 0xFFF7E9B8); ui.line(x - r + t, y - r * .62f, x, y + r * .14f, t, k); ui.line(x + r - t, y - r * .62f, x, y + r * .14f, t, k); }
            case "map" -> { for (int i = 0; i < 3; i++) { float l = x - r * .95f + i * r * .634f, q = (i % 2 == 0 ? 0 : r * .18f), w = (i % 2 == 0 ? r * .18f : -r * .18f); ui.quad(0, new float[]{l, y - r * .75f + q, l + r * .634f, y - r * .75f + q + w, l + r * .634f, y + r * .62f + q + w, l, y + r * .62f + q}, new float[8], i % 2 == 0 ? 0xFF7DB56B : 0xFF5F9A50, 0); } ui.line(x - r * .8f, y + r * .35f, x + r * .1f, y - r * .15f, t, 0xFFF4F1D0); ui.line(x + r * .1f, y - r * .15f, x + r * .75f, y - r * .35f, t, 0xFFF4F1D0); ui.disc(x + r * .1f, y - r * .15f, r * .17f, 0xFFC8392F); }
            case "town" -> { ui.rect(x - r * .9f, y - r * .35f, r * .8f, r * 1.25f, k); ui.rect(x - r * .1f, y - r * .95f, r, r * 1.85f, k); ui.rect(x - r * .9f + t, y - r * .35f + t, r * .8f - 2 * t, r * 1.25f - 2 * t, 0xFFB9C4CF); ui.rect(x - r * .1f + t, y - r * .95f + t, r - 2 * t, r * 1.85f - 2 * t, 0xFF7E9DBE); for (int i = 0; i < 6; i++) ui.rect(x + r * (.12f + i % 2 * .34f), y - r * .62f + i / 2 * r * .42f, r * .18f, r * .2f, 0xFFF7E9B8); }
            case "camera" -> { ui.rect(x - r, y - r * .5f, r * 2, r * 1.3f, k); ui.rect(x - r * .5f, y - r * .75f, r * .7f, r * .3f, k); ui.rect(x - r + t, y - r * .5f + t, r * 2 - 2 * t, r * 1.3f - 2 * t, 0xFF9AA6B2); ui.disc(x, y + r * .15f, r * .47f, k); ui.disc(x, y + r * .15f, r * .34f, 0xFF4D86BF); ui.rect(x + r * .6f, y - r * .3f, r * .2f, r * .16f, 0xFFF7E9B8); }
            default -> { for (int i = 0; i < 8; i++) { double q = i * Math.PI / 4; ui.line(x, y, x + (float) Math.cos(q) * r * .95f, y + (float) Math.sin(q) * r * .95f, r * .34f, k); } ui.disc(x, y, r * .7f, k); ui.disc(x, y, r * .7f - t, 0xFF9AA6B2); ui.disc(x, y, r * .27f, k); ui.disc(x, y, r * .27f - t * .6f, PAPER); }
        }
    }
    private float big() { return p.dev().largeTiles ? 1.22f : 1; }
    private void list(Ui2D ui, PhoneScreen.View v, float d) {
        boolean tabs = "tabs".equals(v.text); header(ui, tabs ? "" : v.title, d);
        if (tabs) { ui.flatCentered(ui.mission, PhoneScreen.TOWN_TABS[v.tab], SW / 2f, 16 * d, 13.5f * d, 0xFFFFFFFF); for (int q : new int[]{-1, 1}) { float ax = SW / 2f + q * 80 * d, ay = 23 * d; ui.tri(ax - q * 4 * d, ay - 4.5f * d, ax - q * 4 * d, ay + 4.5f * d, ax + q * 2 * d, ay, 0xFFFFFFFF); } }
        float y = 34, x = 5, room = 166, f = big(); int ink = 0xFF10202F, dim = 0xFF4C647C;
        if (!tabs && !v.text.isEmpty()) y += ui.wrap(v.text, x * d, y * d, room * d, 10.5f * f * d, dim) / d + 4;
        // the one you're on opens up to show the rest of it
        int n = v.rows.size(), first = 0, from = 0;
        // a town page starts with what it has to say, all of it if that's all there is
        if (tabs && n > 0 && v.rows.get(0).action() == null) {
            String say = clip(ui, v.rows.get(0).label(), 11 * f * d, room * d, n == 1 || v.focus == 0 ? 11 : 6); float th = lines(ui, say, 11 * f * d, room * d) * 14.3f * f + 5;
            ui.wrap(say, x * d, (y + 3) * d, room * d, 11 * f * d, ink); y += th + 2; from = 1; if (n > 1) ui.rect(0, y * d - d, SW, d, 0x60204060);
        }
        for (first = Math.min(v.focus, Math.max(0, n - 1)); first > from; first--) { float h = 0; for (int i = first - 1; i <= v.focus && i < n; i++) h += tall(ui, v, i, d); if (y + h > 202) break; }
        for (int i = Math.max(first, from); i < n; i++) {
            var r = v.rows.get(i); boolean on = i == v.focus; float h = tall(ui, v, i, d); if (y + Math.min(h, 20 * f) > 203) break;
            p.aim(i, 0, y * d, SW, h * d);
            if (on) { ui.rect(0, y * d, SW, h * d, BAR); }
            float in = 0;
            float wide = room - in - (r.badge() > 0 ? 14 : 0); int fg = on ? 0xFFFFFFFF : r.action() == null ? dim : ink;
            if (on && !fits(ui, r.label(), wide, d * f, d)) ui.wrap(r.label(), (x + in) * d, (y + 2) * d, wide * d, 12 * f * d, fg); else ui.text(ui.body, cut(ui, r.label(), 12 * f * d, wide * d), (x + in) * d, (y + 3) * d, 12 * f * d, fg);
            // what it's set to, if there's room for it on the line
            if (!on && r.face() == 0 && r.sub() != null && r.badge() == 0 && !r.sub().contains("\n")) { float sw = ui.width(ui.body, r.sub(), 10 * f * d); if (ui.width(ui.body, r.label(), 12 * f * d) + sw + 8 * d < wide * d) ui.text(ui.body, r.sub(), (x + room) * d - sw, (y + 4.5f) * d, 10 * f * d, dim); }
            if (on && r.sub() != null) ui.wrap(r.sub(), (x + in) * d, (y + h - 3 - lines(ui, r.sub(), 10 * f * d, wide * d) * 12.2f * f) * d, wide * d, 10 * f * d, 0xFFDCEEFF);
            if (r.badge() > 0) { float ex = (x + room - 12) * d, ey = (y + 6) * d; int ec = on ? 0xFFFFFFFF : NAVY; ui.border(ex, ey, 12 * d, 8 * d, d, ec); ui.line(ex, ey, ex + 6 * d, ey + 5 * d, d, ec); ui.line(ex + 12 * d, ey, ex + 6 * d, ey + 5 * d, d, ec); }
            y += h;
        }
        if (n > 5) { float th = Math.max(12, 168f * 5 / n), ty = 34 + (168 - th) * v.focus / Math.max(1, n - 1); ui.rect(173 * d, 34 * d, 3 * d, 168 * d, 0x30204060); ui.rect(173 * d, ty * d, 3 * d, th * d, 0xFF2F78BE); }
    }
    /** What it says, when it came, next. */
    private void thread(Ui2D ui, PhoneScreen.View v, float d) {
        float f = big(), y = 36 * d - v.scroll, size = 11.5f * f * d;
        if (v.text.isEmpty()) { ui.text(ui.body, "No messages", 5 * d, y, size, 0xFF4C647C); return; }
        for (String m : v.text.split("\\n\\n")) {
            int k = m.indexOf('\n'); String when = k < 0 ? "" : m.substring(0, k).replaceAll(" \\(Day \\d+\\)", ""), body = k < 0 ? m : m.substring(k + 1);
            y += ui.wrap(body, 5 * d, y, 166 * d, size, 0xFF10202F); ui.text(ui.body, when, 5 * d, y, 9.5f * f * d, 0xFF4C647C); y += 15 * f * d;
            ui.rect(5 * d, y, 166 * d, 1, 0x60204060); y += 4 * d;
        }
    }
    /** That many lines and no more. */
    private static String clip(Ui2D ui, String s, float size, float room, int most) {
        if (lines(ui, s, size, room) <= most) return s;
        String[] w = s.split(" "); StringBuilder b = new StringBuilder(); for (String q : w) { if (lines(ui, b + " " + q + "...", size, room) > most) break; if (b.length() > 0) b.append(' '); b.append(q); }
        return b + "...";
    }
    private static boolean fits(Ui2D ui, String s, float wide, float t, float d) { return ui.width(ui.body, s, 12 * t) <= wide * d; }
    private static int lines(Ui2D ui, String s, float size, float room) { int n = 1; float x = 0, sp = ui.width(ui.body, " ", size); for (String part : s.split("\n", -1)) { if (x > 0) { n++; x = 0; } for (String w : part.split(" ")) { float ww = ui.width(ui.body, w, size); if (x > 0 && x + ww > room) { n++; x = 0; } x += ww + sp; } } return n; }
    private float tall(Ui2D ui, PhoneScreen.View v, int i, float d) {
        var r = v.rows.get(i); float f = big(); if (i != v.focus) return 20 * f;
        float wide = 166 - (r.badge() > 0 ? 14 : 0);
        return 20 * f + (fits(ui, r.label(), wide, d * f, d) ? 0 : (lines(ui, r.label(), 12 * f * d, wide * d) - 1) * 14.6f * f) + (r.sub() == null ? 0 : lines(ui, r.sub(), 10 * f * d, wide * d) * 12.2f * f + 2);
    }
    private static String cut(Ui2D ui, String s, float size, float room) { if (ui.width(ui.body, s, size) <= room) return s; int n = s.length(); while (n > 2 && ui.width(ui.body, s.substring(0, n) + "...", size) > room) n--; return s.substring(0, n).trim() + "..."; }
    private void call(Ui2D ui, float d) {
        var c = p.city.phone.call; if (c == null) return;
        ui.rect(0, 14 * d, SW, 190 * d, PAPER);
        boolean live = c.state == Phone.CallState.CONNECTED; ui.flatCentered(ui.body, switch (c.state) { case RINGING -> "Incoming call"; case DIALING -> "Calling" + ".".repeat(1 + (int) (p.hud.now * 2) % 3); case CONNECTED -> String.format("%d:%02d", (int) (p.g.time - c.since) / 60, (int) (p.g.time - c.since) % 60); }, SW / 2f, 24 * d, 13 * d, 0xFF10202F);
        ui.disc(SW / 2f, 86 * d, 22 * d, live || (p.hud.now * 2) % 2 < 1 ? BAR : 0xFF8FB2D6); handset(ui, SW / 2f, 86 * d, d * 1.1f, 0xFFFFFFFF, false);
        ui.flatCentered(ui.mission, c.name, SW / 2f, 146 * d, fit(ui, ui.mission, c.name, 17 * d, 160 * d), 0xFF10202F);
    }
    private void photos(Ui2D ui, PhoneScreen.View v, float d) {
        var l = p.dev().photos; int n = l.size(); header(ui, "Pictures  " + n + "/" + Phone.PHOTO_SLOTS, d);
        if (n == 0) ui.text(ui.body, "Empty", 5 * d, 37 * d, 12 * d, 0xFF4C647C);
        int top = Math.max(0, v.focus - 7);
        for (int i = top; i < n && i < top + 8; i++) { float y = (33 + (i - top) * 20) * d; boolean on = i == v.focus; p.aim(i, 0, y, SW, 20 * d); if (on) ui.rect(0, y, SW, 20 * d, BAR); ui.text(ui.body, String.format("Picture %02d", i + 1), 5 * d, y + 3 * d, 12 * d, on ? 0xFFFFFFFF : 0xFF10202F); String w = l.get(i).taken().replaceAll(".* (\\d+:\\d+).*", "$1"); ui.text(ui.body, w, 171 * d - ui.width(ui.body, w, 10 * d), y + 4.5f * d, 10 * d, on ? 0xFFDCEEFF : 0xFF4C647C); }
    }
    /** Held up in front of you: the bit of the world behind the display is the picture. Handy, that. */
    float[] hole = {0, 0, 1, 1};
    void viewfinder(Ui2D ui, int w, int h, float zoom, boolean selfie) {
        if (lidTex == 0) return;   // hasn't been out of the pocket yet
        float s = TS, k = h * .74f / (GH * s), lx = w / 2f - TW * k / 2, ly = h * .5f - (GY + GH / 2) * s * k, d = DOT * GW * TS / SW * k;
        ui.beginTarget(lidTex, 0); lid(ui); ui.endTarget(lidTex);
        float x0 = GX * s, y0 = GY * s, x1 = x0 + GW * s, y1 = y0 + GH * s, sx = lx + x0 * k, sy = ly + y0 * k, gw = GW * s * k, gh = GH * s * k;
        ui.rect(0, 0, sx, h, 0xD0000000); ui.rect(sx + gw, 0, w - sx - gw, h, 0xD0000000); ui.rect(sx, 0, gw, sy, 0xD0000000); ui.rect(sx, sy + gh, gw, h - sy - gh, 0xD0000000);
        for (float[] q : new float[][]{{0, 0, TW, y0}, {0, y1, TW, LH}, {0, y0, x0, y1}, {x1, y0, TW, y1}}) ui.rectTex(lidTex, lx + q[0] * k, ly + q[1] * k, (q[2] - q[0]) * k, (q[3] - q[1]) * k, q[0] / TW, 1 - q[1] / LH, q[2] / TW, 1 - q[3] / LH, 0xFFFFFFFF);
        hole = new float[]{sx / w, (sy + 14 * d) / h, gw / w, (gh - 31 * d) / h};
        ui.rect(sx, sy, gw, 14 * d, NAVY); ui.rect(sx, sy + gh - 17 * d, gw, 17 * d, NAVY); bars(ui, sx + 4 * d, sy + 3 * d, d, 0xFFFFFFFF); battery(ui, sx + gw - 22 * d, sy + 2 * d, d, 0xFFFFFFFF);
        ui.flatCentered(ui.body, p.dev().photos.size() + "/" + Phone.PHOTO_SLOTS + "   " + (selfie ? "Self" : "Rear") + (p.lens == 0 ? "" : "   " + PhoneScreen.LENS[p.lens]) + String.format("   %.1fx", zoom), sx + gw / 2, sy + 1.5f * d, 10 * d, 0xFFFFFFFF);
        ui.text(ui.body, "BACK", sx + 4 * d, sy + gh - 14.5f * d, 10 * d, 0xFFFFFFFF); ui.text(ui.body, "CAPTURE", sx + gw - 4 * d - ui.width(ui.body, "CAPTURE", 10 * d), sy + gh - 14.5f * d, 10 * d, 0xFFFFFFFF);
        for (float q = 0; q < gw; q += d) ui.rect(sx + q, sy, 1, gh, 0x0C000000); for (float q = 0; q < gh; q += d) ui.rect(sx, sy + q, gw, 1, 0x0C000000);
        ui.right(ui.notify, "Enter  Capture     Up / Down  Zoom     Left  Selfie     Right  Filter     Backspace  Back", w - 24, h - 32, 14, 0xE0FFFFFF);
    }
    private void photo(Ui2D ui, PhoneScreen.View v, float d) {
        ui.rect(0, 14 * d, SW, 190 * d, 0xFF0B141E); header(ui, v.photo.taken().replaceAll(" \\(Day \\d+\\)", ""), d); int tex = p.thumb(ui, v.photo); float w = 168 * d, h = w * v.photo.h() / v.photo.w(); if (h > 150 * d) { h = 150 * d; w = h * v.photo.w() / v.photo.h(); }
        if (tex != 0) ui.rectTex(tex, (SW - w) / 2, 117 * d - h / 2, w, h, 0, 0, 1, 1, 0xFFFFFFFF);
        if (v.confirming) { ui.roundRect(18 * d, 92 * d, 140 * d, 34 * d, 4 * d, 0xF0102A44); ui.flatCentered(ui.mission, "Delete it?", SW / 2f, 101 * d, 15 * d, 0xFFFFFFFF); }
    }

    // ------------------------------------------------------------------ fingers
    void mouse(Ui2D ui) {
        if (!ui.click || ui.consumed) return;
        float[] a = lidAt == null ? null : Ui2D.unwarp(lidAt, ui.mx, ui.my), b = baseAt == null ? null : Ui2D.unwarp(baseAt, ui.mx, ui.my);
        if (b != null) {
            float x = b[0] * W, y = b[1] * BASE, dx = x - RX, dy = y - RY, r = (float) Math.hypot(dx, dy); String hit = null;
            if (r < HUB + 3) hit = "ok"; else if (r < RING + 6) hit = Math.abs(dx) > Math.abs(dy) ? dx < 0 ? "left" : "right" : dy < 0 ? "up" : "down";
            else for (Key k : KEYS) if (x >= k.x && x < k.x + k.w && y >= k.y && y < k.y + k.h) hit = k.id;
            if (hit != null) key(hit);
        } else if (a != null) { float x = (a[0] * W - GX) / GW * SW, y = (a[1] * LID - GY) / GH * SH; if (y > 203 * DOT) key(x < SW * .4f ? "softL" : x > SW * .6f ? "softR" : "menu"); else { touchedAt = p.hud.now; p.touch(x, y); } }
        else return;
        ui.consumed = true; ui.touched();
    }
    void release(Ui2D ui) { for (int t : new int[]{lidTex, coverTex, baseTex, lcd}) if (t != 0) ui.release(t); lidTex = coverTex = baseTex = lcd = 0; }
}
