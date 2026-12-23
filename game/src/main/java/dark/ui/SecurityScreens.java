package dark.ui;

import dark.City;
import dark.property.Security;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.ui.Screen;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * The security devices' screens: the alarm panel (installed capabilities, enable and disable with a
 * confirmation, silence an alert) and the footage computer (a VHS-style clip list with camera and time labels, a preview
 * of what the record holds, and a confirmed erase). Both are modal; every change goes through {@link Security}, which
 * owns the device state - the screens only show it and ask.
 */
public final class SecurityScreens {
    private SecurityScreens() {}

    static final int CARD = 0xF4101317, EDGE = 0x22FFFFFF, OK = 0xFF6FCF7A, WARN = 0xFFE8B24A, BAD = 0xFFE5574A, DIMMED = 0xFF7D848D;

    static void sound(Rpg g, boolean ok) { if (g.ui != null) g.ui.deviceSound(ok ? "UI_select" : "UI_windowclose", 0.5f); }
    /** A small status chip: a coloured dot and its word in a rounded well. */
    static float chip(Ui2D ui, String word, float x, float y, int color) {
        float w = ui.width(ui.menu, word, 12) + 30;
        ui.roundRect(x, y, w, 24, 12, (color & 0x00FFFFFF) | 0x26000000);
        ui.disc(x + 12, y + 12, 4, color);
        ui.text(ui.menu, word, x + 21, y + 5, 12, color);
        return w;
    }

    // ------------------------------------------------------------------ the alarm panel
    public static final class Panel implements Screen {
        final Rpg g; final City city; final Security.Building b;
        /** The change waiting for its confirmation: "alarm", "cctv" or "silence" (null when none), and its value. */
        String pending; boolean pendingOn;
        String message = ""; boolean messageOk = true; double messageAt = -99, now;
        int focus;

        public Panel(Rpg g, Security.Building b) { this.g = g; this.city = g.city; this.b = b; }

        List<String[]> controls() {
            List<String[]> l = new ArrayList<>();
            if (b.alert(g.time)) l.add(new String[]{"silence", "Silence the alert", "1"});
            if (b.hasAlarm) l.add(new String[]{"alarm", b.alarmOn ? "Disarm the alarm" : "Arm the alarm", b.alarmOn ? "0" : "1"});
            if (b.hasCctv) l.add(new String[]{"cctv", b.cctvOn ? "Switch the cameras off" : "Switch the cameras on", b.cctvOn ? "0" : "1"});
            return l;
        }
        void ask(String[] c) { pending = c[0]; pendingOn = c[2].equals("1"); if (g.ui != null) g.ui.deviceSound("UIbutton2", 0.4f); }
        void confirm() {
            if (pending == null) return;
            String why = city.security.set(g.player, b, pending, pendingOn);
            messageOk = why == null; messageAt = now;
            message = why != null ? why : switch (pending) {
                case "silence" -> "Alert silenced.";
                case "alarm" -> pendingOn ? "Alarm armed." : "Alarm disarmed.";
                default -> pendingOn ? "Cameras recording." : "Cameras switched off.";
            };
            pending = null;
            sound(g, why == null);
        }

        @Override public void draw(Ui2D ui, int w, int h, float dt) {
            now += dt;
            ui.rect(0, 0, w, h, 0xB0050607);
            float cw = 660, ch = 250 + 46 * (b.hasAlarm ? 1 : 0) + 46 * (b.hasCctv ? 1 : 0) + 30 * b.cameras.size() + (pending != null ? 64 : 0);
            float x = (w - cw) / 2, y = (h - ch) / 2;
            ui.roundRect(x - 1, y - 1, cw + 2, ch + 2, 14, EDGE);
            ui.roundRect(x, y, cw, ch, 13, CARD);
            float m = 28, cx = x + m, iw = cw - 2 * m;
            // the header: what it is, where, and its preset
            ui.text(ui.menu, (b.hasAlarm && b.hasCctv ? "SECURITY PANEL" : b.hasAlarm ? "ALARM PANEL" : "CCTV PANEL"), cx, y + 22, 12, 0xFF7DB9E8);
            ui.text(ui.mission, b.name, cx, y + 40, 26, Style.TEXT);
            String level = b.level.toUpperCase() + " SECURITY";
            float lw = ui.width(ui.menu, level, 11) + 22;
            ui.roundRect(x + cw - m - lw, y + 24, lw, 22, 11, 0x26FFFFFF);
            ui.text(ui.menu, level, x + cw - m - lw + 11, y + 29, 11, 0xFFC9CED6);
            // the display: the system's state at a glance (text and colour both)
            float dy = y + 86;
            boolean alert = b.alert(g.time);
            int lcd = alert ? ((int) (now * 2.5) % 2 == 0 ? 0xFF5A1612 : 0xFF3A0E0C) : 0xFF0F2A1C;
            ui.roundRect(cx, dy, iw, 52, 8, lcd);
            ui.border(cx, dy, iw, 52, 1, alert ? 0x60FF6A5A : 0x406FCF7A);
            String state = alert ? "ALERT  -  " + dark.law.Enforcement.offenceWord(city, b.alertKind).toUpperCase()
                    : (!b.hasAlarm || b.alarmOn) && (!b.hasCctv || b.cctvOn) ? "SYSTEM READY" : "PARTLY DISARMED";
            ui.text(ui.money, state, cx + 18, dy + 13, 22, alert ? 0xFFFF8A7A : 0xFF8BEFA8);
            if (!alert) ui.right(ui.body, clock(), cx + iw - 16, dy + 18, 15, 0xA08BEFA8);
            // the capabilities and their controls
            float ry = dy + 70;
            List<String[]> ctl = controls();
            focus = Math.max(0, Math.min(focus, ctl.size() - 1));
            if (b.hasAlarm) { row(ui, cx, ry, iw, "Alarm", b.alarmOn ? "ARMED" : "DISARMED", b.alarmOn ? OK : WARN, find(ctl, "alarm"), ctl); ry += 46; }
            if (b.hasCctv) { row(ui, cx, ry, iw, "Cameras", b.cctvOn ? "RECORDING" : "OFF", b.cctvOn ? OK : WARN, find(ctl, "cctv"), ctl); ry += 46; }
            if (alert) {
                String[] s = find(ctl, "silence");
                if (s != null && Style.button(ui, s[1], x + cw - m - 200, dy + 8, 184, 36, pending == null)) ask(s);
            }
            // each camera: its label and its state
            if (!b.cameras.isEmpty()) {
                ui.rect(cx, ry + 2, iw, 1, 0x18FFFFFF);
                ry += 12;
                for (Security.Camera c : b.cameras) {
                    var st = city.security.state(c);
                    ui.text(ui.body, c.label(), cx + 4, ry + 4, 14, Style.TEXT);
                    String word = switch (st) { case OPERATIONAL -> "Operational"; case DISABLED -> "Off"; case DAMAGED -> "Damaged"; };
                    int col = switch (st) { case OPERATIONAL -> OK; case DISABLED -> DIMMED; case DAMAGED -> BAD; };
                    float tw = ui.width(ui.menu, word, 12) + 30;
                    chip(ui, word, cx + iw - tw, ry, col);
                    ry += 30;
                }
            }
            // the confirmation, asked before anything changes
            if (pending != null) {
                ry += 8;
                ui.roundRect(cx, ry, iw, 50, 8, 0x30E8B24A);
                String q = switch (pending) { case "silence" -> "Silence the alert?"; case "alarm" -> pendingOn ? "Arm the alarm?" : "Disarm the alarm?"; default -> pendingOn ? "Switch the cameras on?" : "Switch the cameras off?"; };
                ui.text(ui.menu, q, cx + 16, ry + 16, 15, 0xFFF4D79A);
                if (Style.button(ui, "Confirm", cx + iw - 236, ry + 7, 112, 36, true)) confirm();
                if (Style.button(ui, "Cancel", cx + iw - 116, ry + 7, 108, 36, true)) { pending = null; if (g.ui != null) g.ui.deviceSound("UI_windowclose", 0.4f); }
                ry += 56;
            }
            // the footer: the result, the access note, the way out
            float fy = y + ch - 40;
            ui.rect(cx, fy - 10, iw, 1, 0x18FFFFFF);
            if (!message.isEmpty() && now - messageAt < 6) ui.text(ui.body, message, cx, fy + 2, 14, messageOk ? OK : BAD);
            else if (!city.security.authorized(g.player, b)) ui.text(ui.body, "You don't work here: changing anything is interference.", cx, fy + 2, 13, WARN);
            else ui.text(ui.body, "Authorized: you work here.", cx, fy + 2, 13, DIMMED);
            ui.right(ui.body, "Esc to close", x + cw - m, fy + 2, 13, DIMMED);
        }
        String[] find(List<String[]> l, String id) { for (String[] c : l) if (c[0].equals(id)) return c; return null; }
        void row(Ui2D ui, float x, float y, float w, String label, String word, int col, String[] control, List<String[]> all) {
            ui.text(ui.menu, label, x + 4, y + 10, 16, Style.TEXT);
            chip(ui, word, x + 120, y + 7, col);
            if (control != null) {
                boolean focused = all.indexOf(control) == focus;
                if (Style.button(ui, control[1], x + w - 220, y + 2, 220, 36, pending == null)) ask(control);
                if (focused && pending == null) ui.border(x + w - 222, y, 224, 40, 1.5f, 0x707DB9E8);
            }
        }
        String clock() {
            double h = g.state.hourOfDay();
            int hh = (int) h, mm = (int) ((h - hh) * 60);
            return String.format("%02d:%02d", hh, mm);
        }
        @Override public boolean escape() { if (pending != null) { pending = null; return true; } return false; }
        @Override public boolean nav(int dx, int dy, boolean confirmKey, boolean back) {
            if (back) return escape();
            if (pending != null) { if (confirmKey) confirm(); return true; }
            List<String[]> ctl = controls();
            if (dy != 0 && !ctl.isEmpty()) { focus = Math.floorMod(focus + dy, ctl.size()); return true; }
            if (confirmKey && !ctl.isEmpty()) { ask(ctl.get(Math.min(focus, ctl.size() - 1))); return true; }
            return false;
        }
        @Override public boolean closed() { return b.panel == null || !b.panel.placed || g.player.distTo(b.panel.x, b.panel.z) > 4.5f; }
        /** Asks for and confirms a change, as the buttons would (null when it went through). Tests use it. */
        public String press(String id) {
            for (String[] c : controls()) if (c[0].equals(id)) { ask(c); confirm(); return messageOk ? null : message; }
            return "No such control.";
        }
    }

    // ------------------------------------------------------------------ the footage computer
    public static final class Recorder implements Screen {
        final Rpg g; final City city; final Security.Building b;
        long selected = -1; int seenRevision;
        boolean confirmErase;
        String message = ""; boolean messageOk = true; double messageAt = -99, now;
        float scroll;

        public Recorder(Rpg g, Security.Building b) { this.g = g; this.city = g.city; this.b = b; this.seenRevision = b.revision; }

        List<Security.Record> clips() {
            List<Security.Record> l = new ArrayList<>();
            for (int i = b.records.size() - 1; i >= 0; i--) { var r = b.records.get(i); if (r.state != Security.RecState.EXPIRED) l.add(r); }
            return l;
        }
        Security.Record sel(List<Security.Record> l) {
            for (var r : l) if (r.id == selected) return r;
            if (!l.isEmpty()) { selected = l.get(0).id; return l.get(0); }
            return null;
        }
        static String status(Security.Record r) {
            return switch (r.state) {
                case AVAILABLE -> "ON TAPE"; case DELIVERED -> "ON TAPE - SENT LIVE"; case ACQUIRED -> "ON TAPE - COPY TAKEN";
                case DELETED -> "ERASED"; case EXPIRED -> "TAPED OVER";
            };
        }
        /** A moment as the deck stamps it: the weekday (the game's own calendar) and the time. */
        String time(double minutes) {
            int m = (int) (minutes % 1440);
            int back = (int) Math.floor(g.state.minutes / 1440) - (int) Math.floor(minutes / 1440);
            String day = rpg.state.WorldState.WEEKDAYS[Math.floorMod(g.state.weekday() - back, 7)].substring(0, 3).toUpperCase();
            return day + " " + String.format("%02d:%02d", m / 60, m % 60);
        }
        void erase(Security.Record r) {
            if (!confirmErase) { confirmErase = true; message = "Erase this clip? Press Erase again to confirm."; messageOk = true; messageAt = now; if (g.ui != null) g.ui.deviceSound("UIbutton2", 0.4f); return; }
            confirmErase = false;
            boolean known = r.state == Security.RecState.DELIVERED || r.state == Security.RecState.ACQUIRED;
            String why = city.security.delete(g.player, b, r.id, seenRevision);
            seenRevision = b.revision;
            messageOk = why == null; messageAt = now;
            message = why != null ? why : known ? "Erased from the tape. The copy the police already have stays with them." : "Clip erased.";
            sound(g, why == null);
        }

        @Override public void draw(Ui2D ui, int w, int h, float dt) {
            now += dt;
            ui.rect(0, 0, w, h, 0xFF040506);
            // the monitor: a rounded tube face, blue-black, scan lines and a soft vignette
            float m = Math.max(36, w * 0.03f), sx = m, sy = m, sw = w - 2 * m, sh = h - 2 * m - 70;
            ui.roundRect(sx - 10, sy - 10, sw + 20, sh + 20, 26, 0xFF1A1B1D);
            ui.roundRect(sx, sy, sw, sh, 20, 0xFF0C1622);
            for (float ly = sy + 2; ly < sy + sh - 2; ly += 3) ui.rect(sx + 6, ly, sw - 12, 1, 0x0EFFFFFF);
            for (int i = 0; i < 6; i++) ui.border(sx + i * 3, sy + i * 3, sw - i * 6, sh - i * 6, 3, 0x14000000);
            // the on-screen display: mode, recording light, the clock
            float ox = sx + 34, oy = sy + 26;
            osd(ui, "PLAY", ox, oy, 26);
            ui.tri(ox + ui.width(ui.money, "PLAY", 26) + 14, oy + 6, ox + ui.width(ui.money, "PLAY", 26) + 14, oy + 26, ox + ui.width(ui.money, "PLAY", 26) + 30, oy + 16, 0xFFF2F2F2);
            String clock = time(g.state.minutes) + String.format(":%02d", (int) (now * 7) % 60);
            float cw = ui.width(ui.money, clock, 24);
            osd(ui, clock, sx + sw - 34 - cw, oy, 24);
            boolean recording = false; for (var c : b.cameras) if (city.security.state(c) == Security.DeviceState.OPERATIONAL) recording = true;
            float recW = ui.width(ui.money, "REC", 24), recX = sx + sw - 34 - cw - 28 - recW;
            if (recording && (int) (now * 1.6) % 2 == 0) ui.disc(recX - 16, oy + 15, 8, 0xFFFF3030);
            if (recording) osd(ui, "REC", recX, oy, 24);
            osd(ui, b.name.toUpperCase(), ox, oy + 40, 16);
            // the clip index (left) and the selected clip (right)
            List<Security.Record> clips = clips();
            Security.Record r = sel(clips);
            float lx = ox, ly = oy + 80, lw = Math.min(560, sw * 0.46f), lh = sh - (ly - sy) - 40;
            osd(ui, "CLIP INDEX  (" + clips.size() + ")", lx, ly, 15);
            ly += 30; lh -= 30;
            ui.rect(lx, ly, lw, 1, 0x50FFFFFF);
            float rowH = 44, content = clips.size() * rowH;
            if (ui.hover(lx, ly, lw, lh) && ui.scroll != 0) { scroll -= (float) ui.scroll * rowH; ui.scroll = 0; }
            scroll = Math.max(0, Math.min(Math.max(0, content - lh), scroll));
            float yy = ly + 4 - scroll;
            int n = clips.size();
            for (var c : clips) {
                if (yy >= ly - 1 && yy + rowH <= ly + lh + 1) {
                    boolean on = c.id == selected, gone = c.state == Security.RecState.DELETED;
                    if (on) ui.rect(lx, yy, lw, rowH - 4, 0xF0E8ECF0);
                    else if (ui.hover(lx, yy, lw, rowH - 4)) ui.rect(lx, yy, lw, rowH - 4, 0x18FFFFFF);
                    int col = on ? 0xFF0C1622 : gone ? 0x70FFFFFF : 0xFFF2F2F2;
                    ui.text(ui.money, String.format("%02d", n), lx + 10, yy + 9, 18, col);
                    ui.text(ui.menu, c.cameraLabel, lx + 52, yy + 4, 14, col);
                    ui.text(ui.body, time(c.minutes) + "   " + dark.law.Enforcement.offenceWord(city, c.kind).toUpperCase(), lx + 52, yy + 22, 12, on ? 0xFF33404E : gone ? 0x50FFFFFF : 0xB0FFFFFF);
                    ui.right(ui.menu, status(c), lx + lw - 10, yy + 13, 11, on ? 0xFF33404E : gone ? 0x60FF8A7A : c.state == Security.RecState.AVAILABLE ? 0xC08BEFA8 : 0xC0F4D79A);
                    if (ui.clicked(lx, yy, lw, rowH - 4) && !on) { selected = c.id; confirmErase = false; message = ""; if (g.ui != null) g.ui.deviceSound("click_list", 0.4f); }
                }
                yy += rowH; n--;
            }
            if (clips.isEmpty()) osd(ui, "NO RECORDINGS", lx, ly + 20, 18);
            // the frame
            float px = lx + lw + 36, pw = sx + sw - 34 - px, ph = Math.min(lh * 0.6f, pw * 0.5625f), py = oy + 110;
            frame(ui, px, py, pw, ph, r);
            if (r != null) {
                float ty = py + ph + 22;
                line(ui, "SUBJECT", r.state == Security.RecState.DELETED ? "-" : r.build, px, ty); ty += 28;
                line(ui, "HEAD", r.state == Security.RecState.DELETED ? "-" : r.head, px, ty); ty += 28;
                line(ui, "CLOTHING", r.state == Security.RecState.DELETED ? "-" : r.clothing, px, ty); ty += 28;
                line(ui, "WEAPON", r.state == Security.RecState.DELETED ? "-" : r.weapon == null ? "none visible" : r.weapon.toLowerCase(), px, ty); ty += 28;
                line(ui, "CLARITY", r.state == Security.RecState.DELETED ? "-" : Math.round(r.confidence * 100) + "%", px, ty);
            }
            // the deck's controls, under the monitor
            float by = h - m - 52;
            double pos = r == null ? 0 : (r.minutes % 1440) * 60 + now % 60;   // the tape's position: the clip's time of day
            ui.text(ui.money, String.format("%02d:%02d:%02d", (int) (pos / 3600) % 24, (int) (pos / 60) % 60, (int) pos % 60), m + 6, by + 10, 22, 0xFF6FE38A);
            ui.text(ui.menu, "SP", m + 140, by + 15, 13, 0xA06FE38A);
            if (!message.isEmpty() && now - messageAt < 7) ui.text(ui.body, message, m + 190, by + 14, 15, messageOk ? 0xFFF4D79A : BAD);
            else if (!city.security.authorized(g.player, b)) ui.text(ui.body, "You don't work here: erasing footage is interference.", m + 190, by + 14, 14, WARN);
            else ui.text(ui.legal, "Up / Down to choose a clip. Esc to close", m + 190, by + 14, 14, Style.FAINT);
            boolean canErase = r != null && r.local();
            if (Style.button(ui, "Close", w - m - 130, by, 130, 44, true)) { if (g.ui != null) g.ui.escape(); return; }
            if (Style.button(ui, confirmErase ? "Confirm erase" : "Erase clip", w - m - 130 - 12 - 190, by, 190, 44, canErase) && r != null) erase(r);
        }
        static void osd(Ui2D ui, String s, float x, float y, float size) {
            ui.text(ui.money, s, x + 2, y + 2, size, 0xC0000000);
            ui.text(ui.money, s, x, y, size, 0xFFF2F2F2);
        }
        static void line(Ui2D ui, String k, String v, float x, float y) {
            ui.text(ui.menu, k, x, y, 12, 0x90FFFFFF);
            ui.text(ui.body, v, x + 110, y - 2, 16, 0xFFF2F2F2);
        }
        /** The clip's frame: a grey picture with a figure where the record says one stood, the camera and time burnt in. */
        void frame(Ui2D ui, float x, float y, float w, float h, Security.Record r) {
            ui.rect(x - 2, y - 2, w + 4, h + 4, 0xFF000000);
            if (r == null || r.state == Security.RecState.DELETED) {
                ui.rect(x, y, w, h, 0xFF1E3A8A);   // the deck's blue screen
                ui.flatCentered(ui.money, r == null ? "NO SIGNAL" : "ERASED", x + w / 2, y + h / 2 - 14, 28, 0xFFF2F2F2);
                return;
            }
            // a room in greys: floor, back wall, a shelf line
            ui.rect(x, y, w, h, 0xFF4A4E52);
            ui.rect(x, y + h * 0.58f, w, h * 0.42f, 0xFF3A3D40);
            ui.rect(x, y + h * 0.3f, w, 3, 0xFF5E6266);
            ui.rect(x + w * 0.06f, y + h * 0.36f, w * 0.3f, h * 0.2f, 0xFF55595D);
            // the figure: build and clarity shape it; a weapon in hand is drawn if one was seen
            float clar = r.confidence, fx = x + w * 0.58f, fh = h * (r.build.startsWith("tall") ? 0.62f : r.build.startsWith("slight") ? 0.5f : 0.56f), fy = y + h * 0.9f - fh;
            int body = 0xFF000000 | (int) (0x22 + 0x30 * (1 - clar)) * 0x010101;
            ui.roundRect(fx - fh * 0.09f, fy, fh * 0.18f, fh * 0.18f, fh * 0.06f, body);                 // head
            ui.rect(fx - fh * 0.14f, fy + fh * 0.2f, fh * 0.28f, fh * 0.38f, body);                     // torso
            ui.rect(fx - fh * 0.2f, fy + fh * 0.22f, fh * 0.06f, fh * 0.32f, body);                      // arms
            ui.rect(fx + fh * 0.14f, fy + fh * 0.22f, fh * 0.06f, fh * 0.32f, body);
            ui.rect(fx - fh * 0.13f, fy + fh * 0.58f, fh * 0.11f, fh * 0.42f, body);                     // legs
            ui.rect(fx + fh * 0.02f, fy + fh * 0.58f, fh * 0.11f, fh * 0.42f, body);
            if (r.weapon != null) ui.rect(fx + fh * 0.17f, fy + fh * 0.5f, fh * 0.16f, fh * 0.05f, 0xFF101010);
            // tape noise: a little more the less clear it is, and a tracking band rolling down
            java.util.Random rnd = new java.util.Random((long) (now * 24) * 31 + r.id);
            int specks = (int) (90 + 260 * (1 - clar));
            for (int i = 0; i < specks; i++) ui.rect(x + rnd.nextFloat() * w, y + rnd.nextFloat() * h, 1 + rnd.nextFloat() * 3, 1, rnd.nextBoolean() ? 0x30FFFFFF : 0x30000000);
            float band = (float) ((now * 0.18) % 1.0) * (h + 40) - 20;
            if (band > 0 && band < h - 8) ui.rect(x, y + band, w, 8, 0x18FFFFFF);
            for (float ly = y; ly < y + h; ly += 3) ui.rect(x, ly, w, 1, 0x12000000);
            osd(ui, "CAM " + r.cameraNumber, x + 14, y + 12, 18);
            osd(ui, time(r.minutes), x + w - 14 - ui.width(ui.money, time(r.minutes), 16), y + h - 30, 16);
        }

        @Override public boolean escape() { if (confirmErase) { confirmErase = false; message = ""; return true; } return false; }
        @Override public boolean nav(int dx, int dy, boolean confirmKey, boolean back) {
            if (back) return escape();
            List<Security.Record> l = clips();
            if (dy != 0 && !l.isEmpty()) {
                int i = 0; for (int k = 0; k < l.size(); k++) if (l.get(k).id == selected) i = k;
                i = Math.floorMod(i + dy, l.size()); selected = l.get(i).id; confirmErase = false; message = "";
                return true;
            }
            if (confirmKey) { var r = sel(l); if (r != null && r.local()) erase(r); return true; }
            return false;
        }
        @Override public boolean closed() { return b.recorder == null || !b.recorder.placed || g.player.distTo(b.recorder.x, b.recorder.z) > 4.5f; }
        /** Erases a clip as the button would, confirmation included (null when it went through). Tests use it. */
        public String eraseNow(long id) {
            selected = id;
            for (var r : clips()) if (r.id == id) { confirmErase = true; erase(r); return messageOk ? null : message; }
            return "No such clip.";
        }
    }
}
