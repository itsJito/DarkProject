package rpg.ui;

import java.util.List;
import rpg.Profiles;
import rpg.Profiles.Profile;

/**
 * The front menu (gamefixes: "redesigned main menu screen to be more impressive and clean"): the town at night behind
 * it - a sky running from black to the city's sodium glow, three depths of skyline drifting at their own pace with their
 * windows lit and going dark as the residents come and go, the street glow along the bottom - and over its left side a
 * dark column holding the wordmark and the menu: Continue, New Game, Load Game, Settings, Quit. The selected item slides
 * out beside a blue bar, with a one-line description of it under the list. Load Game lists the saved residents (up to
 * five), each loadable or deletable (asked twice). Keyboard (up, down, enter, escape) and mouse both work.
 */
public final class TitleScreen {
    public enum Choice { NONE, CONTINUE, NEW, QUIT }

    public Choice choice = Choice.NONE;
    public Profile selected;
    private List<Profile> profiles;
    private Profile confirmDelete;
    private java.util.concurrent.CompletableFuture<Void> deletion;
    public java.util.function.Consumer<String> sound;
    public Runnable settings = () -> {};
    private final String version;
    private boolean loading;
    private int cursor;
    private float lastX = Float.NaN, lastY;
    private boolean moved;
    private int hover=-1;

    private void focus(int index,boolean enabled) {
        if(enabled && hover!=index) click("UI_hover");
        hover=index;
        cursor=index;
    }
    private float fade, clock, slide;

    public TitleScreen(String version) { this.version = version; refresh(); cursor = selected == null ? 1 : 0; }

    public void refresh() {
        profiles = Profiles.list();
        if (selected != null) selected = profiles.stream().filter(p -> p.slot == selected.slot).findFirst().orElse(null);
        if (selected == null && !profiles.isEmpty()) selected = profiles.stream().max(java.util.Comparator.comparingLong(p -> p.lastPlayed)).orElse(profiles.get(0));
    }

    public List<Profile> profiles() { return profiles; }
    private void click(String s) { if (sound != null) sound.accept(s); }

    record Item(String label, String about, boolean enabled, Runnable run) {}

    private List<Item> items() {
        boolean any = selected != null, room = profiles.size() < Profiles.MAX;
        return List.of(
                new Item("CONTINUE", any ? "Pick up as " + selected.name + (selected.first.isBlank() ? "" : " (" + selected.first + " " + selected.last + ")") + "." : "No saved resident yet.", any, () -> { choice = Choice.CONTINUE; click("UI_select"); }),
                new Item("NEW GAME", room ? "Create a new resident and move to town." : "All " + Profiles.MAX + " save slots are in use. Delete one under Load Game.", room, () -> { choice = Choice.NEW; click("NewProfileButton"); }),
                new Item("LOAD GAME", profiles.isEmpty() ? "No saved residents." : "Choose one of your saved residents.", !profiles.isEmpty(), () -> { loading = true; cursor = Math.max(0, profiles.indexOf(selected)); click("UIbutton1"); }),
                new Item("SETTINGS", "Display, sound, controls and accessibility.", true, () -> { settings.run(); click("UIbutton1"); }),
                new Item("QUIT", "Leave the game.", true, () -> choice = Choice.QUIT));
    }

    public void draw(Ui2D ui, int w, int h, float dt, boolean enter, boolean escape) { draw(ui, w, h, dt, enter, escape, false, false, false); }

    public void draw(Ui2D ui, int w, int h, float dt, boolean enter, boolean escape, boolean up, boolean down, boolean delete) {
        ui.consumed = false;
        moved = !up && !down && !enter && !delete && !Float.isNaN(lastX) && (ui.mx != lastX || ui.my != lastY);
        lastX = ui.mx; lastY = ui.my;
        if(up || down || enter || escape || ui.click) hover=-1;
        if (deletion != null && deletion.isDone()) { deletion.join(); deletion = null; confirmDelete = null; refresh(); if (profiles.isEmpty()) { loading = false; cursor = 1; } else cursor = Math.min(cursor, profiles.size() - 1); }
        fade = Math.min(1, fade + dt * 1.6f);
        clock += dt;
        backdrop(ui, w, h, clock, fade);
        float x = Math.max(60, w * 0.08f), rowH = 52, mw = Math.min(460, w * 0.34f);
        if (!loading && confirmDelete == null) wordmark(ui, x + 18, h * 0.16f);
        if (confirmDelete != null) confirm(ui, x, h * 0.36f, mw, enter, escape);
        else if (loading) load(ui, x, h * 0.28f, mw, rowH, enter, escape, up, down, delete);
        else {
            List<Item> items = items();
            if (up) cursor = Math.floorMod(cursor - 1, items.size());
            if (down) cursor = Math.floorMod(cursor + 1, items.size());
            float y = h * 0.52f - items.size() * rowH / 2f;
            float top = y;
            if(!ui.hover(x,top,mw,items.size()*rowH) || (ui.my-top)%rowH>=rowH-6) hover=-1;
            slide += ((cursor * rowH) - slide) * Math.min(1, dt * 14);
            // the selection: a soft band and a blue bar that glide to the item
            ui.rect(x, top + slide, mw, rowH - 6, Style.fade(0x22FFFFFF, fade));
            ui.rect(x, top + slide, 4, rowH - 6, Style.fade(Style.ACCENT, fade));
            for (int i = 0; i < items.size(); i++) {
                Item it = items.get(i);
                if (moved && ui.hover(x, y, mw, rowH - 6)) focus(i,it.enabled());
                boolean lit = cursor == i;
                float ts = 26, off = lit ? 14 : 0;
                int col = !it.enabled() ? Style.FAINT : lit ? Style.TEXT : 0xFFC8CCD0;
                ui.text(lit ? ui.menuHover : ui.menu, it.label(), x + 22 + off, y + (rowH - 6 - ts * 1.2f) / 2, ts, Style.fade(col, fade));
                if ((it.enabled() && ui.clicked(x, y, mw, rowH - 6)) || enter && lit && it.enabled()) { cursor = i; it.run().run(); break; }
                y += rowH;
            }
            ui.rect(x, y + 6, mw, 1, Style.fade(0x40FFFFFF, fade));
            ui.text(items.get(cursor).about(), x + 22, y + 20, 16, Style.fade(Style.DIM, fade));
            if (escape) choice = Choice.QUIT;
        }
        ui.text(ui.body, "DarkProject " + version + "    Astratto Engine", x + 18, h - 40, 14, Style.fade(Style.DIM, fade));
        String keys = "Up / Down  Select      Enter  Confirm      Esc  Back";
        ui.text(ui.body, keys, w - 40 - ui.width(ui.body, keys, 14), h - 40, 14, Style.fade(Style.DIM, fade));
        cursor(ui);
    }

    private void load(Ui2D ui, float x, float y0, float mw, float rowH, boolean enter, boolean escape, boolean up, boolean down, boolean delete) {
        ui.text(ui.mission, "LOAD GAME", x + 18, y0 - 70, 34, Style.TEXT);
        int n = profiles.size() + 1;
        if (up) cursor = Math.floorMod(cursor - 1, n);
        if (down) cursor = Math.floorMod(cursor + 1, n);
        float y = y0, lw = Math.min(760, mw + 240);
        if(!ui.hover(x,y0,lw,profiles.size()*(rowH+16)+rowH-6) || (ui.my-y0)%(rowH+16)>=rowH+10) hover=-1;
        for (int i = 0; i < profiles.size(); i++) {
            Profile p = profiles.get(i);
            if (moved && ui.hover(x, y, lw, rowH + 10)) focus(i,true);
            boolean lit = cursor == i;
            if (Style.row(ui, p.name.toUpperCase(), x, y, lw, rowH + 10, lit, true) || enter && lit) { selected = p; choice = Choice.CONTINUE; click("UI_select"); return; }
            String sub = (p.first.isBlank() ? "" : p.first + " " + p.last + "    ") + (p.hasSave() ? "Played " + Profiles.duration(p.playSeconds) + ", " + ago(p.lastPlayed) : "Not yet played");
            ui.text(sub, x + lw - 18 - ui.width(sub, 14), y + (rowH + 10) / 2f - 9, 14, lit ? 0xFF2A2D31 : Style.DIM);
            if (lit && delete) { confirmDelete = p; click("UIbutton2"); }
            y += rowH + 16;
        }
        if (moved && ui.hover(x, y, lw, rowH - 6)) focus(profiles.size(),true);
        if (Style.row(ui, "BACK", x, y, lw, rowH - 6, cursor == profiles.size(), true) || enter && cursor == profiles.size() || escape) { loading = false; cursor = 2; click("UIbutton1"); }
        y += rowH + 12;
        ui.text("Enter to load.  Delete to remove the selected resident.", x + 18, y, 15, Style.DIM);
        if (cursor < profiles.size() && Style.button(ui, "Delete", x + lw - 140, y - 6, 140, 36, true)) { confirmDelete = profiles.get(cursor); click("UIbutton2"); }
    }

    private void confirm(Ui2D ui, float x, float y, float mw, boolean enter, boolean escape) {
        if (deletion != null) { ui.text(ui.mission, "DELETING...", x + 18, y, 30, Style.TEXT); return; }
        ui.text(ui.mission, "DELETE " + confirmDelete.name.toUpperCase() + "?", x + 18, y, 30, Style.TEXT);
        ui.text("The resident and their save are gone for good. This can't be undone.", x + 18, y + 52, 16, Style.DIM);
        if (Style.button(ui, "Delete", x + 18, y + 96, 180, 44, true)) {
            int slot = confirmDelete.slot;
            if (selected == confirmDelete) selected = null;
            deletion = java.util.concurrent.CompletableFuture.runAsync(() -> Profiles.delete(slot));
            click("LogoutProfileButton");
        } else if (Style.button(ui, "Keep", x + 214, y + 96, 180, 44, true) || escape) { confirmDelete = null; click("UIbutton1"); }
    }

    public static void cursor(Ui2D ui) { dark.ui.CharacterCreator.cursor(ui); }

    /** The wordmark: the name in the heaviest face, the release under it in the accent, a short rule between. */
    private void wordmark(Ui2D ui, float x, float y) {
        ui.text(ui.money, "DARK", x, y, 64, Style.fade(Style.TEXT, fade));
        float dw = ui.width(ui.money, "DARK", 64);
        ui.text(ui.money, "PROJECT", x + dw + 4, y, 64, Style.fade(Style.ACCENT, fade));
        ui.rect(x, y + 84, 56, 3, Style.fade(Style.ACCENT, fade));
        ui.text(ui.body, version.toUpperCase(), x + 70, y + 75, 15, Style.fade(Style.DIM, fade));
    }

    /** A stable hash in [0, 1) for the skyline's shapes. */
    private static float h01(int a, int b) {
        int v = a * 73856093 ^ b * 19349663;
        v ^= v >>> 13; v *= 0x5bd1e995; v ^= v >>> 15;
        return (v & 0xFFFFFF) / (float) 0x1000000;
    }

    /**
     * The town at night: the sky in bands, three skyline depths (far ones paler and slower), lit windows that change
     * every so often, a street glow along the bottom, and the left side shaded so the menu reads cleanly.
     */
    static void backdrop(Ui2D ui, int w, int h, float clock, float fade) {
        // the sky: black above, a deep blue, then the sodium haze of the streetlights over the horizon
        int bands = 48;
        for (int i = 0; i < bands; i++) {
            float t = i / (float) (bands - 1);
            int c = mix(mix(0xFF05070B, 0xFF101A2A, Math.min(1, t * 1.6f)), 0xFF3A2A22, Math.max(0, (t - 0.6f) / 0.4f));
            ui.rect(0, (float) Math.floor(h * t * 0.86f), w, (float) Math.ceil(h * 0.86f / bands) + 1, c);
        }
        // a few stars, high up
        for (int i = 0; i < 70; i++) {
            float sx = h01(i, 7) * w, sy = h01(i, 11) * h * 0.4f, tw = 0.5f + 0.5f * (float) Math.sin(clock * (0.6f + h01(i, 3)) + i);
            ui.rect(sx, sy, 2, 2, Style.fade(0xFFFFFFFF, 0.15f + 0.35f * tw * h01(i, 5)));
        }
        float ground = h * 0.86f;
        // the city's glow over the horizon, behind the skyline
        for (int i = 0; i < 40; i++) { float t = i / 39f; ui.rect(0, ground - h * 0.5f + t * h * 0.5f, w, h * 0.5f / 39f + 1, Style.fade(0xFF8A5A3A, 0.22f * t * t)); }
        int[] body = {0xFF2A2E3A, 0xFF161A22, 0xFF08090C};
        int[] lamp = {0x55E8C27A, 0x99F0C878, 0xC8F4CE80};
        float[] lit = {0.30f, 0.22f, 0.14f};
        float[] speed = {3, 7, 13};
        for (int layer = 0; layer < 3; layer++) {
            float unit = w / (18f - layer * 4), drift = (clock * speed[layer]) % (unit * 40);
            float maxH = h * (0.56f - layer * 0.1f);
            for (int k = -2; k < 46; k++) {
                int id = k + (int) Math.floor(drift / unit) ;
                // the near street has gaps between its buildings; the far blocks stand shoulder to shoulder
                if (layer == 2 && h01(id, 97) < 0.3f) continue;
                float bw = unit * (0.7f + 0.6f * h01(id, layer * 31 + 1));
                float bx = k * unit - (drift % unit);
                float bh = maxH * (0.35f + 0.65f * h01(id, layer * 31 + 2));
                if (bx > w + unit) break;
                float top = ground - bh;
                ui.rect(bx, top, bw, bh + 2, body[layer]);
                // a rooftop detail now and then: a water tank or an antenna
                if (h01(id, layer * 31 + 3) > 0.7f) ui.rect(bx + bw * 0.6f, top - 10 - layer * 4, 6 + layer * 2, 10 + layer * 4, body[layer]);
                // windows on a grid; each one on or off by its own hash, re-rolled slowly so the town is lived in
                float cw = 6 + layer * 3, gap = cw * 1.9f;
                int cols = (int) ((bw - gap * 0.6f) / gap), rows = (int) ((bh - gap) / gap);
                long epoch = (long) (clock / 6);
                for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) {
                    float roll = h01(id * 977 + r * 31 + c, layer + (int) ((epoch + (r * 7 + c) % 5) / 5) * 13);
                    if (roll > lit[layer]) continue;
                    // most windows warm, some the cold blue of a television
                    int lc = h01(id * 131 + r, c * 17 + layer) < 0.18f ? (lamp[layer] & 0xFF000000) | 0x9CC4F0 : lamp[layer];
                    ui.rect(bx + gap * 0.6f + c * gap, top + gap * 0.8f + r * gap, cw, cw * 1.3f, lc);
                }
            }
        }
        // the street: dark ground and a warm glow along it
        ui.rect(0, ground, w, h - ground, 0xFF050608);
        for (int i = 0; i < 12; i++) ui.rect(0, ground - 24 + i * 2, w, 2, Style.fade(0xFFF0B060, 0.05f * (1 - i / 12f)));
        // the left shade the menu stands on, falling off to the right
        float col = Math.min(w * 0.55f, 760);
        // whole-pixel strips that abut exactly (overlapping translucent strips showed as stripes)
        int steps = (int) (col / 4);
        for (int i = 0; i < steps; i++) {
            float t = i / (float) (steps - 1);
            ui.rect(i * 4, 0, 4, h, Style.fade(0xFF000000, 0.88f * (1 - t * t * (3 - 2 * t))));
        }
        if (fade < 1) ui.rect(0, 0, w, h, Style.fade(0xFF000000, 1 - fade));
    }
    private static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), gg = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | gg << 8 | bl;
    }

    private static String ago(long at) {
        if (at <= 0) return "never";
        long m = (System.currentTimeMillis() - at) / 60000;
        if (m < 2) return "just now";
        if (m < 60) return m + " min ago";
        if (m < 60 * 24) return (m / 60) + " h ago";
        return (m / (60 * 24)) + " days ago";
    }
}
