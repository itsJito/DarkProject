package rpg.ui;

import rpg.Preferences;
import static org.lwjgl.glfw.GLFW.*;

/** Four short, stable settings pages. Changes apply immediately; Escape cancels a binding or returns to play. */
public final class SettingsPanel {
    private final java.util.function.Consumer<Preferences> applier;
    private final boolean persistent;
    private Runnable beforeShow = () -> {};
    public Preferences values;
    public boolean open;
    private int tab, controlsPage, modifierCandidate = -1;
    private Preferences.Action binding;
    private static final java.nio.file.Path PATH = java.nio.file.Path.of("saves", "preferences.json");
    public Runnable displayChanged = () -> {};
    /** The tab-switch sound (the HUD's; silent on the title screen's copy). */
    public Runnable tabSound = () -> {};
    public SettingsPanel(Hud hud) {
        this(hud.g.scripted ? new Preferences() : Preferences.load(PATH), p -> {
            p.apply(hud.g.cfg); p.mix(hud.g.game.commands()); hud.gfx.fovDeg = p.fov; hud.console.core.set("sensitivity", String.valueOf(p.sensitivity));
        }, !hud.g.scripted);
        beforeShow = hud::closeAll;
        tabSound = () -> hud.sound("menu_tab_switch", 0.45f);
    }
    public SettingsPanel(Preferences initial, java.util.function.Consumer<Preferences> apply, boolean persistent) {
        values = initial; applier = apply; this.persistent = persistent; apply();
    }
    public boolean capturingKey() { return binding != null; }
    public void keyInput(astratto.platform.Input input) {
        if (binding == null) return;
        if (input.keyPressed(GLFW_KEY_ESCAPE)) { binding = null; modifierCandidate = -1; return; }
        int mods = Preferences.modifiers(input);
        for (int button = 0; button <= GLFW_MOUSE_BUTTON_LAST; button++) if (input.mousePressed(button)
                && values.bind(binding, astratto.platform.Input.MOUSE_OFFSET + button | mods << 16)) { binding = null; modifierCandidate = -1; changed(); return; }
        for (int key = GLFW_KEY_SPACE; key <= GLFW_KEY_LAST; key++) if (input.keyPressed(key)) {
            if (Preferences.modifier(key)) { modifierCandidate = key; continue; }
            if (values.bind(binding, key | mods << 16)) { binding = null; modifierCandidate = -1; changed(); return; }
        }
        if (modifierCandidate >= 0 && input.keyReleased(modifierCandidate) && values.bind(binding, modifierCandidate)) {
            binding = null; modifierCandidate = -1; changed();
        }
    }
    public void show() { beforeShow.run(); open = true; }
    public void page(int i) { tab = i; }
    public void showControls(int page) { show(); tab = 2; controlsPage = Math.max(0,page); }
    private static int controlColumns(float width) { return width < 800 ? 1 : 2; }
    private static int controlsPerPage(float width, float height) { return Math.max(1, (int)((height - (height < 500 ? 240 : 310)) / 39)) * controlColumns(width); }
    public static int controlPageCount(int width, int height) {
        int perPage=controlsPerPage(Math.min(920,width-40),Math.min(650,height-40));
        return (Preferences.Action.listed().size()+perPage-1)/perPage;
    }
    public boolean escape() { if (!open) return false; binding = null; open = false; changed(); return true; }
    private void apply() { applier.accept(values); }
    private void changed() { apply(); displayChanged.run(); if (persistent) values.save(PATH); }

    public void draw(Ui2D ui, int width, int height) {
        float w = Math.min(920, width - 40), h = Math.min(650, height - 40), x = (width - w) / 2, y = (height - h) / 2;
        boolean compact = tab == 2 && h < 500;
        ui.rect(0, 0, width, height, 0xB5101418); ui.rectTex(ui.parchment, x, y, w, h, 0, 0, w / 128, h / 128, 0xFFFFFFFF); ui.border(x, y, w, h, 1, Style.ACCENT);
        ui.text(ui.body, "SETTINGS", x + 28, y + 18, 32, 0xFFFFFFFF);
        if (!compact) ui.text("Tune your display, sound and controls", x + 28, y + 57, 13, Style.DIM);
        String[] tabs = {"Display", "Audio", "Controls", "Accessibility"};
        for (int i = 0; i < tabs.length; i++) { float tx = x + 28 + i * (w - 56) / 4; if (ui.button(tabs[i], tx, y + (compact ? 52 : 88), (w - 64) / 4, 32, true)) { if (tab != i) tabSound.run(); tab = i; binding = null; } if (i == tab) ui.rect(tx, y + (compact ? 86 : 122), (w - 64) / 4, 2, Style.ACCENT); }
        float lx = x + 36, rx = x + w - 290, yy = y + (compact ? 96 : 146);
        // (0.4.9, gamefixes: the settings did not scale - the Display page ran down under "Done") the pages' rows are laid
        // in the room between the tabs and the footer: in two columns when the panel is wide enough and one would not
        // fit, and scrolled (the wheel, a bar at the side) when even that does not; nothing is drawn under the footer
        float top = yy, bottom = y + h - (compact ? 60 : 92);
        java.util.List<RowFn> rows = new java.util.ArrayList<>();
        if (tab == 0) {
            rows.add((ax, arx, ay) -> { if (row(ui, "Display mode", values.fullscreen ? "Fullscreen" : "Windowed", ax, arx, ay)) { values.fullscreen = !values.fullscreen; changed(); } });
            rows.add((ax, arx, ay) -> { if (row(ui, "Vertical sync", yes(values.vsync), ax, arx, ay)) { values.vsync = !values.vsync; changed(); } });
            rows.add((ax, arx, ay) -> { if (row(ui, "Graphics quality", new String[]{"Low", "Medium", "High", "Ultra"}[values.quality], ax, arx, ay)) { values.quality = (values.quality + 1) % 4; changed(); } });
            rows.add((ax, arx, ay) -> { if (row(ui, "Performance budget", values.targetFps + " FPS", ax, arx, ay)) { values.targetFps = values.targetFps == 30 ? 60 : values.targetFps == 60 ? 120 : 30; changed(); } });
            rows.add((ax, arx, ay) -> { if (row(ui, "Dynamic resolution", yes(values.autoScale), ax, arx, ay)) { values.autoScale = !values.autoScale; changed(); } });
            rows.add((ax, arx, ay) -> values.renderScale = slider(ui, "Resolution scale", values.renderScale, 0.5f, 1, ax, arx, ay));
            rows.add((ax, arx, ay) -> values.fov = slider(ui, "Field of view", values.fov, 50, 110, ax, arx, ay));
            rows.add((ax, arx, ay) -> values.textScale = slider(ui, "Text size", values.textScale, 0.8f, 1.6f, ax, arx, ay));
            // (0.4.0, gamefixes: bloom and depth of field in the settings)
            rows.add((ax, arx, ay) -> { float bloom = slider(ui, "Bloom", values.bloom, 0, 2, ax, arx, ay); if (bloom != values.bloom) { values.bloom = bloom; apply(); } });
            rows.add((ax, arx, ay) -> { if (row(ui, "Depth of field", new String[]{"Off", "Subtle", "Cinematic"}[values.depthOfField], ax, arx, ay)) { values.depthOfField = (values.depthOfField + 1) % 3; changed(); } });
            rows.add((ax, arx, ay) -> { if (row(ui, "Volumetric lighting", yes(values.volumetrics), ax, arx, ay)) { values.volumetrics = !values.volumetrics; changed(); } });
        } else if (tab == 1) {
            rows.add((ax, arx, ay) -> values.master = slider(ui, "Master volume", values.master, 0, 1, ax, arx, ay));
            rows.add((ax, arx, ay) -> values.music = slider(ui, "Music", values.music, 0, 1, ax, arx, ay));
            rows.add((ax, arx, ay) -> values.sfx = slider(ui, "Effects", values.sfx, 0, 1, ax, arx, ay));
            rows.add((ax, arx, ay) -> values.voice = slider(ui, "Voices", values.voice, 0, 1, ax, arx, ay));
            rows.add((ax, arx, ay) -> values.ambience = slider(ui, "Ambience", values.ambience, 0, 1, ax, arx, ay));
            rows.add((ax, arx, ay) -> values.ui = slider(ui, "Interface", values.ui, 0, 1, ax, arx, ay));
            rows.add((ax, arx, ay) -> ui.text("Output: system default device / stereo", ax, ay + 8, 13, Style.DIM));
        } else if (tab == 2) {
            values.sensitivity = slider(ui, "Mouse sensitivity", values.sensitivity, 0.1f, 4, lx, rx, yy); yy += compact ? 40 : 46;
            int columns=controlColumns(w), perPage = controlsPerPage(w,h);
            var listed = Preferences.Action.listed();
            int pages = (listed.size() + perPage - 1) / perPage;
            controlsPage = Math.clamp(controlsPage, 0, pages - 1);
            int first = controlsPage * perPage, end = Math.min(first + perPage, listed.size());
            for (int i = first; i < end; i++) {
                var a = listed.get(i); int row = i - first;
                float col = row % columns * (w - 72) / columns, cy = yy + row / columns * 39;
                ui.text(a.title, lx + col, cy + 7, 12, Style.TEXT);
                if (ui.button(binding == a ? "Key or chord..." : values.label(a), lx + col + (w - 72) / columns - 165, cy, 145, 30, true)) { binding = a; modifierCandidate = -1; }
            }
            float py = y + h - (compact ? 106 : 144);
            if (ui.button("Previous", lx, py, 120, 28, controlsPage > 0)) { controlsPage--; binding = null; }
            ui.centered("Page " + (controlsPage + 1) + " / " + pages, x + w / 2, py + 6, 13, Style.DIM);
            if (ui.button("Next", x + w - 156, py, 120, 28, controlsPage + 1 < pages)) { controlsPage++; binding = null; }
            ui.text("Hold modifiers, then press a key or mouse button. Escape cancels capture.", lx, y + h - (compact ? 70 : 106), 12, Style.DIM);
        } else {
            rows.add((ax, arx, ay) -> { if (row(ui, "Reduced camera motion", yes(values.reducedMotion), ax, arx, ay)) { values.reducedMotion = !values.reducedMotion; changed(); } });
            rows.add((ax, arx, ay) -> { if (row(ui, "World speech captions", yes(values.subtitles), ax, arx, ay)) { values.subtitles = !values.subtitles; changed(); } });
            rows.add((ax, arx, ay) -> { if (row(ui, "Invert vertical look", yes(values.invertY), ax, arx, ay)) { values.invertY = !values.invertY; changed(); } });
            rows.add((ax, arx, ay) -> { if (row(ui, "Crouch input", values.toggleCrouch ? "Toggle" : "Hold", ax, arx, ay)) { values.toggleCrouch = !values.toggleCrouch; changed(); } });
            rows.add((ax, arx, ay) -> { if (row(ui, "Sprint input", values.toggleSprint ? "Toggle" : "Hold", ax, arx, ay)) { values.toggleSprint = !values.toggleSprint; changed(); } });
        }
        if (!rows.isEmpty()) layRows(ui, rows, x, w, lx, top, bottom);
        if (!compact) ui.text("Changes apply immediately", lx, y + h - 76, 12, Style.DIM);
        lastTab = tab;
        if (ui.button("Restore defaults", lx, y + h - 50, 180, 31, true)) { values = new Preferences(); binding = null; changed(); }
        if (ui.button("Done", x + w - 190, y + h - 50, 154, 31, true)) escape();
    }
    /** One row of a page drawn at a label's x, its control's x and its top. */
    private interface RowFn { void draw(float x, float rx, float y); }
    static final float ROW_H = 45;
    private float scroll;
    private int lastTab = -1;
    /** (0.4.9) The rows laid between top and bottom: one column, two when one would overflow and there is width, scrolled beyond that. */
    private void layRows(Ui2D ui, java.util.List<RowFn> rows, float x, float w, float lx, float top, float bottom) {
        if (tab != lastTab) scroll = 0;
        float avail = bottom - top;
        int n = rows.size();
        int cols = n * ROW_H > avail && w >= 820 ? 2 : 1;
        int perCol = (n + cols - 1) / cols;
        float colW = (w - 72) / cols, content = perCol * ROW_H - (ROW_H - 31);
        float most = Math.max(0, content - avail);
        if (most > 0 && ui.hover(x, top, w, avail) && ui.scroll != 0) { scroll -= ui.scroll * ROW_H; ui.scroll = 0; }
        scroll = Math.max(0, Math.min(most, scroll));
        for (int i = 0; i < n; i++) {
            int c = i / perCol, r = i % perCol;
            float ry = top + r * ROW_H - scroll;
            if (ry < top - 0.5f || ry + 31 > bottom + 0.5f) continue;
            float ax = lx + c * colW;
            rows.get(i).draw(ax, ax + colW - 262, ry);
        }
        if (most > 0) {
            // the bar: where the page is, and how much of it shows
            float bx = x + w - 20, frac = avail / content;
            ui.rect(bx, top, 4, avail, 0x40000000);
            ui.rect(bx, top + (avail - avail * frac) * (scroll / most), 4, avail * frac, Style.ACCENT);
        }
    }
    /** (0.4.9, tests) The rows' layout for a window: {columns, rows a column, content height, room}. */
    public static float[] layoutFor(int rows, int width, int height) {
        float w = Math.min(920, width - 40), h = Math.min(650, height - 40);
        float avail = (h - 92) - 146;
        int cols = rows * ROW_H > avail && w >= 820 ? 2 : 1;
        int perCol = (rows + cols - 1) / cols;
        return new float[]{cols, perCol, perCol * ROW_H - (ROW_H - 31), avail};
    }
    private static String yes(boolean value) { return value ? "On" : "Off"; }
    private static boolean row(Ui2D ui, String label, String value, float x, float rx, float y) { ui.text(label, x, y + 7, 14, Style.TEXT); return ui.button(value, rx, y, 250, 31, true); }
    private float slider(Ui2D ui, String label, float value, float min, float max, float x, float rx, float y) {
        ui.text(label, x, y + 7, 14, Style.TEXT);
        if (ui.button("-", rx, y, 35, 31, true)) { value = Math.max(min, value - (max - min) / 10); setSlider(label, value); changed(); }
        ui.flatCentered(String.format(java.util.Locale.ROOT, "%.2f", value), rx + 125, y + 7, 14, Style.ACCENT);
        ui.rect(rx + 50, y + 28, 150, 2, Style.DIM); ui.rect(rx + 50, y + 28, 150 * (value - min) / (max - min), 2, Style.ACCENT);
        if (ui.button("+", rx + 215, y, 35, 31, true)) { value = Math.min(max, value + (max - min) / 10); setSlider(label, value); changed(); }
        return value;
    }
    private void setSlider(String label, float value) {
        switch (label) { case "Master volume" -> values.master = value; case "Music" -> values.music = value; case "Effects" -> values.sfx = value; case "Voices" -> values.voice = value; case "Ambience" -> values.ambience = value; case "Interface" -> values.ui = value; case "Resolution scale" -> values.renderScale = value; case "Field of view" -> values.fov = value; case "Mouse sensitivity" -> values.sensitivity = value; default -> throw new IllegalArgumentException(label); }
    }
}
