package rpg.ui;

/** The dark frame the map sits in. Your pockets got their own screen now: CaseScreen. */
final class Panels {
    private Panels() { }

    static void register(Hud hud) {
        hud.add(new Frame(hud));
    }

    static abstract class Panel extends Fragment {
        final float pw, ph;
        Panel(String id, float pw, float ph) { super(id); this.pw = pw; this.ph = ph; fadeIn = 0.12f; fadeOut = 0.12f; }
        @Override public float width() { return pw; }
        @Override public float height() { return ph; }
        /** A section heading: small capitals over a hairline the panel's width. */
        void title(Ui2D ui, String t, float x, float y) { title(ui, t, x, y, pw); }
        void title(Ui2D ui, String t, float x, float y, float w) { ui.text(ui.body, t.toUpperCase(), x, y - 2, 14, Style.ACCENT); Style.rule(ui, x, y + 17, w); }
        /** An inset section behind a group of rows. */
        static void sheet(Ui2D ui, float x, float y, float w, float h) { ui.rect(x, y, w, h, 0x38000000); }
    }

    // ------------------------------------------------------------------ the frame: a dark card, its title and the close button
    static final class Frame extends Panel {
        Frame(Hud h) { super("frame", Hud.FW, Hud.FH); }
        @Override public float width() { return hud.frameWidth(); }
        @Override public float height() { return hud.frameHeight(); }
        @Override public void draw(Ui2D ui, float x, float y) {
            float pw = width(), ph = height();
            ui.rect(0, 0, hud.w, hud.h, 0xB0060708);   // the world steps back behind the screen
            // a soft shadow under the card, then the card itself, solid so nothing of the street shows through the text
            for (int i = 0; i < 6; i++) { float k = (6 - i) * 4; ui.roundRect(x - k, y - k + 6, pw + 2 * k, ph + 2 * k, 10 + k, 0x0C000000); }
            ui.rect(x, y, pw, ph, 0xF5121418);
            // the header: a lit band with the accent along its top and a hairline under it
            for (int i = 0; i < 8; i++) ui.rect(x, y + 3 + i * 6, pw, 6, Style.fade(0xFF1C2028, 1 - i / 9f));
            ui.rect(x, y, pw, 3, Style.ACCENT);
            ui.rect(x, y + 52, pw, 1, 0x22FFFFFF);
            ui.border(x, y, pw, ph, 1, 0x1EFFFFFF);
            // (the container has its own window, named there: this frame is always the player's own)
            String t = hud.scene == Hud.Scene.MAP ? "MAP" : "INVENTORY";
            ui.text(ui.mission, t, x + 18, y + 12, 26, Style.TEXT);
            // the close hint as keycaps: the key, "or", Esc
            String key = hud.settings.values.label(hud.scene == Hud.Scene.MAP ? rpg.Preferences.Action.MAP : rpg.Preferences.Action.INVENTORY);
            float kx = x + pw - 54;
            kx = keycapLeft(ui, "Close", kx, y + 18, Style.DIM, false);
            kx = keycapLeft(ui, "Esc", kx - 8, y + 16, Style.TEXT, true);
            kx = keycapLeft(ui, "or", kx - 6, y + 18, Style.FAINT, false);
            keycapLeft(ui, key, kx - 6, y + 16, Style.TEXT, true);
            if (Style.button(ui, "x", x + pw - 40, y + 12, 28, 28, true)) hud.go(Hud.Scene.WORLD);
        }
    }

    /** Draws a word (as a keycap when cap) ending at right; returns where it begins. */
    static float keycapLeft(Ui2D ui, String word, float right, float y, int color, boolean cap) {
        float tw = ui.width(ui.body, word, 13);
        if (!cap) { ui.text(ui.body, word, right - tw, y, 13, color); return right - tw; }
        float w = dark.ui.KeyGlyphs.width(word, 24);
        dark.ui.KeyGlyphs.draw(ui, word, right - w, y - 3, 24, ((color >>> 24) & 255) / 255f, true);
        return right - w;
    }
}
