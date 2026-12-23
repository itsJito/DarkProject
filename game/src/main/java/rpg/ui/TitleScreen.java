package rpg.ui;

import java.util.List;
import rpg.Profiles;
import rpg.Profiles.Profile;

/** Profile selection over the Paradiso coastline. Menu and save actions share mouse and keyboard focus. */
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
        if(enabled && hover!=index) click(loading?"list_hover":"UI_hover");
        hover=index;
        cursor=index;
    }
    private float fade, slide;
    private static final int SUN = 0xFFFFAF68, FOAM = 0xFFFFF1DE;
    private java.util.concurrent.CompletableFuture<java.awt.image.BufferedImage> art =
            java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try (var input = TitleScreen.class.getResourceAsStream("/ui/MainMenu.png")) {
                    return javax.imageio.ImageIO.read(input);
                } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
            });
    private int texture;
    private float aspect;
    public void free(Ui2D ui) { ui.release(texture); texture = 0; }


    public TitleScreen(String version) { this.version = version; refresh(); cursor = selected == null ? 1 : 0; }

    public void refresh() {
        profiles = Profiles.list();
        if (selected != null) selected = profiles.stream().filter(p -> p.slot == selected.slot).findFirst().orElse(null);
        if (selected == null && !profiles.isEmpty()) selected = profiles.stream().max(java.util.Comparator.comparingLong(p -> p.lastPlayed)).orElse(profiles.get(0));
    }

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
        backdrop(ui, w, h);
        float x = Math.max(32, w * .073f), rowH = Math.min(62, h * .065f), mw = Math.min(490, w * .32f);
        if (!loading && confirmDelete == null) wordmark(ui, x, h * .105f, mw, h);
        else ui.rect(0, 0, w, h, 0xAA070610);
        if (confirmDelete != null) confirm(ui, x, h * 0.36f, mw, enter, escape);
        else if (loading) load(ui, x, h * 0.21f, Math.min(w - x * 2 - 240, mw), Math.min(rowH, h * .085f - 16), enter, escape, up, down, delete);
        else {
            List<Item> items = items();
            if (up || down) ui.cue("UI_hover");
            if (up) cursor = Math.floorMod(cursor - 1, items.size());
            if (down) cursor = Math.floorMod(cursor + 1, items.size());
            float y = h * 0.52f - items.size() * rowH / 2f;
            float top = y;
            if(!ui.hover(x,top,mw,items.size()*rowH) || (ui.my-top)%rowH>=rowH-6) hover=-1;
            slide += ((cursor * rowH) - slide) * Math.min(1, dt * 14);
            float band = rowH - 6;
            ui.rect(x, top + slide, mw, band, Style.fade(SUN, fade));
            ui.tri(x + mw, top + slide, x + mw + band * .34f, top + slide, x + mw, top + slide + band, Style.fade(SUN, fade));
            for (int i = 0; i < items.size(); i++) {
                Item it = items.get(i);
                if (moved && ui.hover(x, y, mw, rowH - 6)) focus(i,it.enabled());
                boolean lit = cursor == i;
                float ts = Math.min(28, rowH * .50f), off = lit ? 12 : 0;
                int col = Math.abs(slide - i * rowH) < rowH * .5f ? 0xFF231626 : it.enabled() ? FOAM : 0xFF9A8B98;
                ui.text(lit ? ui.splash : ui.menu, it.label(), x + 22 + off, y + (rowH - 6 - ts * 1.2f) / 2, ts, Style.fade(col, fade));
                if (!it.enabled()) { ui.denied(x, y, mw, rowH - 6); if (enter && lit) ui.cue("menu_error"); }
                if ((it.enabled() && ui.clicked(x, y, mw, rowH - 6)) || enter && lit && it.enabled()) { cursor = i; it.run().run(); break; }
                y += rowH;
            }
            ui.rect(x, y + 6, mw, 1, Style.fade(0x40FFFFFF, fade));
            ui.wrap(items.get(cursor).about(), x + 10, y + 17, mw, 16, Style.fade(FOAM, fade));
            if (escape) choice = Choice.QUIT;
        }
        ui.text(ui.menu, version.toUpperCase() + "    /    ASTRATTO ENGINE", x, h - 40, 13, Style.fade(FOAM, fade));
        String keys = "Up / Down  Select      Enter  Confirm      Esc  Back";
        ui.text(ui.body, keys, w - x - ui.width(ui.body, keys, 14), h - 40, 14, Style.fade(FOAM, fade));
        cursor(ui);
    }

    private void load(Ui2D ui, float x, float y0, float mw, float rowH, boolean enter, boolean escape, boolean up, boolean down, boolean delete) {
        ui.text(ui.mission, "LOAD GAME", x + 18, y0 - 70, 34, Style.TEXT);
        int n = profiles.size() + 1;
        if (up || down) ui.cue("list_hover");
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
        if (Style.row(ui, "BACK", x, y, lw, rowH - 6, cursor == profiles.size(), true) || enter && cursor == profiles.size() || escape) { loading = false; cursor = 2; click("back"); }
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
        } else if (Style.button(ui, "Keep", x + 214, y + 96, 180, 44, true) || escape) { confirmDelete = null; click("cancel"); }
    }

    public static void cursor(Ui2D ui) { dark.ui.CharacterCreator.cursor(ui); }

    private void wordmark(Ui2D ui, float x, float y, float width, float h) {
        float size = Math.min(h * .097f, width / ui.width(ui.splash, "PROJECT", 1));
        for (int i = 2; i >= 0; i--) {
            float shift = i * size * .045f;
            int shadow = i == 2 ? 0xFF602C69 : 0xFFBD476B;
            ui.text(ui.splash, "DARK", x + shift, y + shift, size, Style.fade(i == 0 ? FOAM : shadow, fade));
            ui.text(ui.splash, "PROJECT", x + shift, y + size * .85f + shift, size, Style.fade(i == 0 ? SUN : shadow, fade));
        }
    }

    private void backdrop(Ui2D ui, int w, int h) {
        if (texture == 0 && art != null && art.isDone()) {
            var image = art.join();
            texture = ui.texture(image);
            aspect = image.getWidth() / (float) image.getHeight();
            art = null;
        }
        ui.rect(0, 0, w, h, 0xFF08060C);
        if (texture == 0) return;
        // At narrow aspects preserve the sunset and the city on the right.
        float u = Math.min(1, w / (h * aspect)), v = Math.min(1, h * aspect / w);
        ui.rectTex(texture, 0, 0, w, h, 1 - u, (1 - v) * .6f, 1, .6f + .4f * v, Style.fade(0xFFFFFFFF, fade));
        for (int i = 0; i < 64; i++) {
            float t = i / 64f;
            ui.rect(w * .60f * t, 0, w * .60f / 64, h, Style.fade(0xFF100915, .77f * (1 - t * t)));
            ui.rect(0, h * (1 - .22f * (t + 1f / 64)), w, .22f * h / 64, Style.fade(0xFF08060C, .9f * (1 - t)));
        }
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
