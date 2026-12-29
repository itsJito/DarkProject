package rpg.ui;

import rpg.interact.Lockpicking;

/**
 * (gamefixes 0.0.1.1) The lock as the picker feels it: a full dial round the keyway. The pointer's angle round the lock
 * sets where the pick wants to go; the needle follows it, dragging as it nears the hidden spot. In the spot the needle
 * warms from white to pink and the progress ring fills while it is held; leaving the spot breaks the hold (a flinch, the
 * ring drains, white again). A full ring sets a pin with a pulse; the last opens the lock with a burst.
 *
 * <p>Right button or Escape steps away. Everything eases: the window rises in, the needle's colour and glow follow the
 * spot, the ring's head carries a bright cap, the tension marks round the needle gather as the drag grows.
 */
final class LockpickWindow {
    private LockpickWindow() {}

    /** The window's size, the lock face's radius and the dial's radius (px). */
    static final float W = 460, H = 490, FACE = 86, DIAL = 150;
    static final int WHITE = 0xFFF4F1EC, PINK = 0xFFFF5FA8, ROSE = 0xFFFFB3D4;

    static void draw(Hud hud, Ui2D ui, int w, int h, float dt) {
        var g = hud.g;
        Lockpicking.Attempt t = hud.picking;
        if (!g.player.alive || g.player.restraint != 0 || Lockpicking.refusal(g, g.player) != null || t.lock.removed || t.lock.dist(g.player) > 4) { g.lockpicking.abandon(t); hud.picking = null; return; }
        hud.pickOpenT += dt;
        float[] c = centre(w, h);
        float cx = c[0], cy = c[1];
        // input: where the pointer is round the centre (0 straight up, clockwise)
        float want = Float.isFinite(t.aim) ? t.aim : (float) Math.toDegrees(Math.atan2(ui.mx - cx, cy - ui.my));
        if (ui.rclick && !t.over) { g.lockpicking.abandon(t); hud.picking = null; hud.deviceSound("UI_windowclose", 0.5f); ui.consumed = true; return; }
        int pins0 = t.pins, slips0 = t.interrupted;
        String said = t.over ? null : g.lockpicking.tick(t, dt, want);
        if (said != null) { hud.pickMsg = said; hud.pickMsgT = 0; }
        if (t.pins > pins0) { hud.pickPulse = 1; if (!t.open && g.sfx != null) g.sfx.ui("lock", 0.3f); }
        if (t.interrupted > slips0) { hud.pickShake = 0.3f; if (g.sfx != null) g.sfx.ui("lock", 0.08f); }
        // the needle's warmth eases to the spot (white .. pink), the glow to the drag
        hud.pickWarm += ((t.inSpot || t.open ? 1 : 0) - hud.pickWarm) * Math.min(1, dt * (t.inSpot ? 14 : 9));
        hud.pickShake = Math.max(0, hud.pickShake - dt);
        hud.pickPulse = Math.max(0, hud.pickPulse - dt * 1.6f);
        hud.pickMsgT += dt;
        if (t.over && hud.pickMsgT > 1.3f) {
            if (t.open && t.lock instanceof rpg.objects.Container box && g.ui != null) { hud.picking = null; if (box instanceof rpg.objects.StorageBox b) g.interact.request(g.player, b.body, "box_open"); else g.ui.openContainer(box); return; }
            hud.picking = null; return;
        }
        ui.consumed = true;

        // the window rises and fades in over a quarter second (eased), and fades out once it is over
        float in = ease(Math.min(1, hud.pickOpenT / 0.28f));
        float out = t.over ? 1 - ease(Math.max(0, (hud.pickMsgT - 0.9f) / 0.4f)) : 1;
        float a = in * out;
        float rise = (1 - in) * 24;
        cy += rise;
        float x0 = cx - W / 2, y0 = cy - PLATE_Y;
        ui.rect(0, 0, w, h, Style.fade(0x90000000, a));
        ui.rect(x0 + 3, y0 + 4, W, H, Style.fade(0x60000000, a));
        ui.rect(x0, y0, W, H, Style.fade(0xF40B1017, a));
        ui.rect(x0, y0, W, 38, Style.fade(Cue.HEAD, a)); ui.rect(x0, y0 + 37, W, 1, Style.fade(Cue.RULE, a));
        ui.rect(x0, y0, 4, H, Style.fade(mix(Cue.BLUE, PINK, hud.pickWarm), a));
        String grade = t.difficulty.title;
        float gw = ui.width(ui.menu, grade, 13);
        ui.text(ui.menu, grade, x0 + W - gw - 16, y0 + 11, 13, Style.fade(gradeColor(t.difficulty), a));
        Cue.line(ui, ui.menu, t.lock.name, x0 + 20, y0 + 9, 17, W - gw - 60, Style.fade(Cue.TEXT, a));

        float jx = hud.pickShake > 0 ? (float) Math.sin(hud.now * 80) * 5 * hud.pickShake / 0.3f : 0;
        float lx = cx + jx, ly = cy;
        float warm = hud.pickWarm;
        int needle = mix(WHITE, PINK, warm);

        // the dial: a dark well, ticks every 10 degrees (longer every 90), faint
        ui.disc(lx, ly, DIAL + 20, Style.fade(0xFF15171C, a));
        ui.ring(lx, ly, DIAL + 20, 2, Style.fade(0xFF2A2D35, a));
        for (int d = 0; d < 360; d += 10) {
            double r = Math.toRadians(d);
            float r0 = DIAL + 6, r1 = DIAL + (d % 90 == 0 ? 16 : 11);
            ui.line(lx + (float) Math.sin(r) * r0, ly - (float) Math.cos(r) * r0, lx + (float) Math.sin(r) * r1, ly - (float) Math.cos(r) * r1, d % 90 == 0 ? 2 : 1, Style.fade(0x50D8DCE4, a));
        }
        // the progress ring: a track, then the hold filled clockwise from the needle's own angle, with a bright head
        float ringR = DIAL - 6, ringT = 9;
        ui.ring(lx, ly, ringR, ringT, Style.fade(0xFF23262E, a));
        if (t.progress > 0.002f) {
            double start = Math.toRadians(t.pick) - Math.PI / 2, end = start + t.progress * Math.PI * 2;
            ui.sector(lx, ly, ringR - ringT - 3, ringR + 3, start, end, Style.fade(0x40FF5FA8, a));   // glow
            ui.sector(lx, ly, ringR - ringT, ringR, start, end, Style.fade(mix(ROSE, PINK, warm), a));
            float hx = lx + (float) Math.cos(end) * (ringR - ringT / 2), hy = ly + (float) Math.sin(end) * (ringR - ringT / 2);
            ui.disc(hx, hy, ringT * 0.75f, Style.fade(0xFFFFE6F1, a));
        }
        // a pin set: a pink pulse rippling out from the face
        if (hud.pickPulse > 0) {
            float p = 1 - hud.pickPulse;
            ui.ring(lx, ly, FACE + p * (DIAL + 30 - FACE), 3 + 6 * hud.pickPulse, Style.fade(PINK, a * hud.pickPulse));
        }
        // the lock face: a brushed steel cylinder with the keyway, turned a little by the tension the pick holds
        float tension = t.near * 0.12f + t.progress * 0.25f + (t.open ? 1 : 0) * 0.8f;
        hud.pickTurn += (tension - hud.pickTurn) * Math.min(1, dt * 10);
        double turn = hud.pickTurn * Math.PI / 2;
        ui.disc(lx, ly, FACE + 6, Style.fade(0xFF2E3138, a));
        ui.disc(lx, ly, FACE, Style.fade(0xFF8E939C, a));
        ui.disc(lx, ly, FACE - 7, Style.fade(0xFFA9AEB7, a));
        ui.ring(lx, ly, FACE - 7, 2, Style.fade(0x60FFFFFF, a));
        float kx = (float) Math.sin(turn), ky = -(float) Math.cos(turn);
        ui.line(lx - kx * 8, ly - ky * 8, lx + kx * 40, ly + ky * 40, 8, Style.fade(0xFF14161A, a));
        ui.disc(lx - kx * 12, ly - ky * 12, 11, Style.fade(0xFF14161A, a));
        // the pins: a dot each under the grade, pink when set, the one being worked ringed
        for (int i = 0; i < t.spots.length; i++) {
            float px = cx + (i - (t.spots.length - 1) / 2f) * 22, py = y0 + 58;
            boolean set = i < t.pins;
            ui.disc(px, py, 6.5f, Style.fade(set ? PINK : 0xFF2C2F37, a));
            ui.ring(px, py, 6.5f, 1.5f, Style.fade(set ? ROSE : i == t.pins ? mix(0xFF7A7F8A, PINK, warm) : 0xFF4A4E57, a));
        }
        // the needle: a pick from the keyway out to the dial, its tip a glowing chevron; it trembles with the drag
        float tremble = t.near > 0 && !t.inSpot ? (float) Math.sin(hud.now * 61) * 1.6f * t.near : 0;
        double pr = Math.toRadians(t.pick + tremble);
        float sx = (float) Math.sin(pr), sy = -(float) Math.cos(pr);
        float baseR = 16, tipR = DIAL - ringT - 10;
        ui.line(lx + sx * baseR, ly + sy * baseR, lx + sx * tipR, ly + sy * tipR, 3.5f, Style.fade(needle, a));
        float hx0 = lx + sx * (baseR + 4), hy0 = ly + sy * (baseR + 4);
        ui.line(hx0, hy0, lx + sx * (baseR + 34), ly + sy * (baseR + 34), 9, Style.fade(0xFF3B2F2A, a));   // the grip
        float glow = 0.35f + 0.65f * Math.max(t.near, warm);
        float ox = lx + sx * (DIAL + 2), oy = ly + sy * (DIAL + 2), nx = -sy, ny = sx;
        ui.disc(ox, oy, 12 + 6 * warm, Style.fade(mix(0x30FFFFFF, 0x60FF5FA8, warm), a * glow));
        ui.tri(ox + sx * 12, oy + sy * 12, ox - sx * 6 + nx * 9, oy - sy * 6 + ny * 9, ox - sx * 6 - nx * 9, oy - sy * 6 - ny * 9, Style.fade(needle, a));
        // the drag, shown: tension marks either side of the needle, gathering as it nears the spot
        if (t.near > 0.02f && !t.open) {
            for (int s = -1; s <= 1; s += 2) for (int k = 1; k <= 2; k++) {
                double mr = Math.toRadians(t.pick + s * (9 + k * 6) * (1.5f - t.near));
                float mx = (float) Math.sin(mr), my = -(float) Math.cos(mr);
                ui.line(lx + mx * (DIAL + 7), ly + my * (DIAL + 7), lx + mx * (DIAL + 14), ly + my * (DIAL + 14), 1.5f, Style.fade(needle, a * t.near * (0.7f - k * 0.2f)));
            }
        }
        // opened: a burst of rays from the face
        if (t.open) {
            float p = Math.min(1, hud.pickMsgT / 0.5f);
            for (int i = 0; i < 16; i++) {
                double r = i * Math.PI / 8 + 0.2;
                float r0 = FACE + 8 + p * 40, r1 = r0 + 26 * (1 - p);
                ui.line(lx + (float) Math.cos(r) * r0, ly + (float) Math.sin(r) * r0, lx + (float) Math.cos(r) * r1, ly + (float) Math.sin(r) * r1, 3, Style.fade(PINK, a * (1 - p)));
            }
        }
        // what happened, or how to work it
        boolean news = hud.pickMsg != null && hud.pickMsgT < 1.6f;
        String line = news ? hud.pickMsg : t.inSpot ? "Hold" : t.near > 0.35f ? "Close" : "Turn";
        int col = news ? (t.open ? PINK : 0xFFFFE0A8) : t.inSpot ? ROSE : t.near > 0.35f ? Cue.TEXT : Cue.MUTED;
        ui.text(ui.menu, line, cx - ui.width(ui.menu, line, 16) / 2, y0 + H - 50, 16, Style.fade(col, a));
        String help = "Right-click   Leave";
        ui.text(ui.body, help, cx - ui.width(ui.body, help, 12) / 2, y0 + H - 26, 12, Style.fade(Cue.MUTED, a));
    }

    /** Where the lock's centre is drawn on a screen of a size: the pick's angle is read round it. */
    static float[] centre(int w, int h) { return new float[]{w / 2f, (h - H) / 2f + PLATE_Y}; }
    /** How far down the window the lock's centre sits. */
    static final float PLATE_Y = 262;

    static float ease(float x) { return 1 - (float) Math.pow(1 - x, 3); }
    static int mix(int c0, int c1, float t) {
        t = Math.max(0, Math.min(1, t));
        int a = (int) (((c0 >>> 24) & 255) * (1 - t) + ((c1 >>> 24) & 255) * t), r = (int) (((c0 >> 16) & 255) * (1 - t) + ((c1 >> 16) & 255) * t);
        int gg = (int) (((c0 >> 8) & 255) * (1 - t) + ((c1 >> 8) & 255) * t), b = (int) ((c0 & 255) * (1 - t) + (c1 & 255) * t);
        return a << 24 | r << 16 | gg << 8 | b;
    }
    private static int gradeColor(Lockpicking.Difficulty d) {
        return switch (d) { case NOVICE -> Style.GOOD; case APPRENTICE -> Style.INFO; case ADEPT -> Style.ACCENT; case EXPERT -> Style.WARN; case MASTER -> Style.BAD; };
    }
}
