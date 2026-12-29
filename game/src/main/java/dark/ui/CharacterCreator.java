package dark.ui;

import rpg.actor.Appearance;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * Character creation. Tabs down a dark panel on the left: Identity (first name, last name and nickname, all required),
 * Body (sex, build, skin tone, walk), Face (eye colour, facial hair and its colour) and Hair (style and colour). Every look
 * choice here is free - this is the one time it costs nothing; later changes go through the salon in town as usual, and
 * tattoos are only ever done at the tattoo counter. The figure stands in the studio to the right and turns only when the player drags it or uses
 * the turn buttons. Clothing is not chosen here: every resident starts in the base underwear and buys clothes in town.
 * Create validates the names (trimmed, non-empty; duplicates allowed); Cancel or Esc creates nothing.
 */
public final class CharacterCreator {
    public static final int MAX = 16;
    public static final String[] TABS = {"Identity", "Body", "Face", "Hair"};
    public static final String[] LABELS = {"First name", "Last name", "Nickname"};
    public static final String[] HINTS = {"Your legal first name, used on formal records.", "Your legal last name, used on formal records.", "What everyone in town calls you."};
    public final StringBuilder[] fields = {new StringBuilder(), new StringBuilder(), new StringBuilder()};
    public final Appearance look = startingLook();
    /** The walk chosen (one of Gait.Style.PLAYER). */
    public rpg.actor.Gait.Style walk = rpg.actor.Gait.Style.CIVILIAN;
    public int tab, focus, row;
    public boolean done, cancelled;
    /** The figure's turn (radians), set only by the player. */
    public float turn;
    /** 0 the whole figure, 1 in on the face (eased toward what the open tab is about). */
    public float focusAmount = 1, zoom;
    public java.awt.image.BufferedImage portrait;
    private static final int OCEAN = 0xFF113F50, GOLD = 0xFFFFB85F, PAPER = 0xFFFFF3D9;

    public static java.awt.Rectangle photo(int w, int h) {
        int height = Math.max(1, (int) Math.min(h * .52f, w * .43f));
        int width = Math.max(1, (int) (height * .80f));
        return new java.awt.Rectangle((int) (w * .70f) - width / 2, (h - height) / 2, width, height);
    }

    private static void fit(Ui2D ui, Ui2D.Face face, String text, float x, float y, float width, float size, int color) {
        ui.text(face, text, x, y, Math.min(size, width / Math.max(.001f, ui.width(face, text, 1))), color);
    }

    private void license(Ui2D ui, int w, int h) {
        var p = photo(w, h);
        float cx = w * .70f, left = w * .46f, width = w * .48f;
        int navy = 0xFF0D202B;
        ui.rect(0, 0, w, p.y, navy);
        ui.rect(0, p.y + p.height, w, h - p.y - p.height, navy);
        ui.rect(0, p.y, p.x, p.height, navy);
        ui.rect(p.x + p.width, p.y, w - p.x - p.width, p.height, navy);
        float top = h * .075f, bottom = h * .89f;
        ui.rect(left, top, width, p.y - top, PAPER);
        ui.rect(left, p.y, p.x - left, p.height, PAPER);
        ui.rect(p.x + p.width, p.y, left + width - p.x - p.width, p.height, PAPER);
        ui.rect(left, p.y + p.height, width, bottom - p.y - p.height, PAPER);
        int[] colors = {0xFFE76758, GOLD, 0xFFE7CF5D, 0xFF46AA9E, 0xFF387790};
        for (int i = 0; i < colors.length; i++) {
            ui.rect(left, top + i * 3, width, 3, colors[i]);
            ui.rect(left + i * width * .2f, bottom - 5, width * .2f, 5, colors[i]);
        }
        ui.flatCentered(ui.splash, "STATE OF PARADISO", cx, top + h * .035f, Math.min(w * .035f, h * .056f), OCEAN);
        ui.flatCentered(ui.menu, "D R I V E R ' S    L I C E N S E", cx, top + h * .108f, Math.min(18, h * .021f), OCEAN);
        ui.border(p.x - 3, p.y - 3, p.width + 6, p.height + 6, 3, OCEAN);
        float flank = p.x - left;
        for (int i = 0; i < 5; i++) {
            float radius = flank * (.39f - .056f * i);
            ui.ring(left + flank / 2, h * .50f, radius, Math.max(2, flank * .045f), colors[i]);
        }
        ui.rect(left, h * .5f, flank - 4, flank * .41f, PAPER);
        for (int i = 0; i < 3; i++) ui.rect(left + flank * (.1f + i * .08f), h * .50f + 7 * i, flank * (.8f - i * .16f), 3, OCEAN);
        float right = p.x + p.width + flank * .12f;
        fit(ui, ui.menu, "EYES", right, h * .42f, flank * .78f, 13, OCEAN);
        fit(ui, ui.mission, Appearance.EYE_NAMES[look.eyeColor], right, h * .42f + 18, flank * .78f, 19, OCEAN);
        fit(ui, ui.menu, "SEX", right, h * .53f, flank * .78f, 13, OCEAN);
        fit(ui, ui.mission, look.female ? "F" : "M", right, h * .53f + 18, flank * .78f, 19, OCEAN);
        String name = (last().isBlank() ? "LAST" : last().toUpperCase()) + ", " + (first().isBlank() ? "FIRST" : first().toUpperCase());
        ui.flatCentered(ui.mission, name, cx, h * .775f, Math.min(h * .041f, width * .89f / ui.width(ui.mission, name, 1)), OCEAN);
        ui.flatCentered(ui.menu, done ? "PHOTO CAPTURED" : "LIVE PREVIEW", cx, h * .835f, 14, OCEAN);
    }

    private boolean dragging;
    private float lastMx;
    private String warning;
    public java.util.function.Consumer<String> sound;

    /** The default starting body: an unremarkable base look in the base underwear (every slot empty). */
    public static Appearance startingLook() {
        Appearance a = new Appearance();
        a.female = false; a.bodyType = 0; a.skin = 3; a.eyeColor = 1; a.hair = 2; a.hairColor = 1; a.beard = 0; a.beardColor = 1;
        a.bare = Appearance.BARE_TOP | Appearance.BARE_LEGS | Appearance.BARE_FEET;
        return a;
    }
    public String first() { return fields[0].toString().trim(); }
    public String last() { return fields[1].toString().trim(); }
    public String nickname() { return fields[2].toString().trim(); }

    /** Null when the three names are acceptable. */
    public String invalid() {
        for (int i = 0; i < 3; i++) if (fields[i].toString().trim().isEmpty()) return LABELS[i] + " is required.";
        return null;
    }

    /** One adjustable line of the Body and Hair tabs. */
    public record Choice(String label, int count, java.util.function.IntSupplier get, java.util.function.IntConsumer set, java.util.function.IntFunction<String> name, int[] swatches) {}

    public java.util.List<Choice> choices() {
        java.util.List<Choice> l = new java.util.ArrayList<>();
        if (tab == 1) {
            l.add(new Choice("Sex", 2, () -> look.female ? 1 : 0, v -> { look.female = v == 1; if (look.female) look.beard = 0; }, v -> v == 1 ? "Female" : "Male", null));
            l.add(new Choice("Build", Appearance.BODY_TYPES, () -> look.bodyType, v -> look.bodyType = v, v -> Appearance.bodyNames(look.female)[v], null));
            l.add(new Choice("Skin tone", Appearance.SKIN_TONES, () -> look.skin, v -> look.skin = v, v -> "Tone " + (v + 1), Appearance.SKIN));
            var walks = rpg.actor.Gait.Style.PLAYER;
            l.add(new Choice("Walk", walks.length, () -> java.util.Arrays.asList(walks).indexOf(walk), v -> walk = walks[v], v -> rpg.actor.Gait.Style.PLAYER_NAMES[v], null));
        } else if (tab == 2) {
            l.add(new Choice("Face", Appearance.FACES, () -> look.face, v -> look.face = v, v -> rpg.render.FaceShape.of(look.female, v).name(), null));
            l.add(new Choice("Eye colour", Appearance.EYE_COLORS, () -> look.eyeColor, v -> look.eyeColor = v, v -> Appearance.EYE_NAMES[v], Appearance.EYES));
            if (!look.female) {
                l.add(new Choice("Facial hair", Appearance.BEARDS, () -> look.beard, v -> look.beard = v, v -> Appearance.BEARD_NAMES[v], null));
                if (look.beard > 0) l.add(new Choice("Facial hair colour", Appearance.HAIR_COLORS, () -> look.beardColor, v -> look.beardColor = v, v -> Appearance.HAIR_NAMES[v], Appearance.HAIR));
            }
        } else if (tab == 3) {
            l.add(new Choice("Hairstyle", Appearance.HAIRSTYLES, () -> look.hair, v -> look.hair = v, v -> Appearance.HAIRSTYLE_NAMES[v], null));
            l.add(new Choice("Hair colour", Appearance.HAIR_COLORS, () -> look.hairColor, v -> { if (look.beardColor == look.hairColor) look.beardColor = v; look.hairColor = v; }, v -> Appearance.HAIR_NAMES[v], Appearance.HAIR));
        }
        return l;
    }

    /** The keys the creator reads this frame. */
    public record Keys(java.util.Collection<Character> typed, boolean backspace, boolean enter, boolean tab, boolean up, boolean down, boolean left, boolean right) {}

    public void draw(Ui2D ui, int w, int h, Keys k) {
        ui.consumed = false;
        license(ui, w, h);
        float pw = w * .39f, px = w * .035f, py = h * .075f, ph = h * .815f;
        // the figure: dragged anywhere right of the panel, or the turn buttons
        if (!done && ui.click && ui.mx > px + pw + 20) { dragging = true; lastMx = ui.mx; }
        if (!ui.down || done) dragging = false;
        if (dragging) { turn += (ui.mx - lastMx) * 0.012f; lastMx = ui.mx; }
        if (!done && ui.scroll != 0 && ui.mx > px + pw) zoom = Math.max(0, Math.min(1, zoom + (float) ui.scroll * 0.12f));
        float want = tab == 1 ? 0 : 1;
        focusAmount += (want - focusAmount) * 0.12f;

        ui.rect(px, py, pw, ph, 0xFF152F3D);
        ui.rect(px, py, pw, 4, GOLD);
        fit(ui, ui.menu, "PARADISO    /    DMV", px + 28, py + 16, pw - 56, 14, GOLD);
        fit(ui, ui.splash, "License application", px + 28, py + 38, pw - 56, 32, PAPER);
        float tw = (pw - 56) / TABS.length;
        for (int i = 0; i < TABS.length; i++) if (Style.tab(ui, TABS[i], px + 28 + i * tw, py + 85, tw - 4, 36, tab == i) && tab != i) { tab = i; row = 0; tabClick(); }
        if (k.tab()) { if (tab == 0 && focus < 2) focus++; else { tab = (tab + 1) % TABS.length; row = 0; } tabClick(); }

        float y = py + 136;
        if (tab == 0) {
            if (k.typed() != null) for (char c : k.typed()) {
                StringBuilder f = fields[focus];
                if (f.length() < MAX && (Character.isLetter(c) || c == ' ' || c == '-' || c == '\'')) { f.append(c); warning = null; ui.cue("click_list"); } else ui.cue("menu_error");
            }
            if (k.backspace() && fields[focus].length() > 0) { fields[focus].setLength(fields[focus].length() - 1); ui.cue("click_list"); }
            if (k.up() || k.down()) ui.cue("list_hover");
            if (k.up()) focus = (focus + 2) % 3;
            if (k.down()) focus = (focus + 1) % 3;
            boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
            for (int i = 0; i < 3; i++) {
                ui.text(LABELS[i].toUpperCase(), px + 28, y, 13, focus == i ? Style.ACCENT : Style.DIM);
                float fy = y + 22, fw = pw - 56;
                if (ui.clicked(px + 28, fy, fw, 42)) focus = i;
                boolean on = focus == i;
                ui.rect(px + 28, fy, fw, 42, on ? 0x40FFFFFF : 0x1CFFFFFF);
                ui.rect(px + 28, fy + 40, fw, 2, on ? Style.ACCENT : 0x30FFFFFF);
                String text = fields[i].toString();
                ui.text(text, px + 40, fy + 9, 20, Style.TEXT);
                if (on && blink) ui.rect(px + 41 + ui.width(text, 20), fy + 9, 2, 24, Style.TEXT);
                if (ph >= 530) fit(ui, ui.body, HINTS[i], px + 28, fy + 46, fw, 13, Style.DIM);
                y += Math.min(106, (ph - 234) / 3);
            }
        } else {
            var list = choices();
            if (row >= list.size()) row = Math.max(0, list.size() - 1);
            if (k.up() || k.down()) ui.cue("list_hover");
            if (k.up()) row = (row + list.size() - 1) % Math.max(1, list.size());
            if (k.down()) row = (row + 1) % Math.max(1, list.size());
            for (int i = 0; i < list.size(); i++) {
                Choice c = list.get(i);
                boolean on = row == i;
                float rw = pw - 56, rh = Math.min(62, (ph - 234) / 4 - 8);
                if (ui.hover(px + 28, y, rw, rh) && ui.click) { row = i; ui.touched(); }
                ui.rect(px + 28, y, rw, rh, on ? 0x30FFFFFF : 0x12FFFFFF);
                if (on) ui.rect(px + 28, y, 3, rh, Style.ACCENT);
                ui.text(c.label().toUpperCase(), px + 42, y + 8, 12, on ? Style.ACCENT : Style.DIM);
                int v = c.get().getAsInt();
                String name = c.name().apply(v);
                float vx = px + 42;
                if (c.swatches() != null) { ui.rect(vx, y + 28, 18, 18, 0xFF000000 | c.swatches()[v]); ui.border(vx, y + 28, 18, 18, 1, 0x60FFFFFF); vx += 28; }
                ui.text(name, vx, y + 26, 18, Style.TEXT);
                ui.text(ui.legal, (v + 1) + " / " + c.count(), px + 28 + rw - 150, y + 8, 12, Style.FAINT);
                boolean leftHit = arrow(ui, px + 28 + rw - 92, y + 20, false), rightHit = arrow(ui, px + 28 + rw - 46, y + 20, true);
                int step = (leftHit || on && k.left() ? -1 : 0) + (rightHit || on && k.right() ? 1 : 0);
                if (step != 0) { c.set().accept(Math.floorMod(v + step, c.count())); click(); }
                y += rh + 8;
            }
        }
        if (warning != null) ui.text(warning, px + 28, py + ph - 96, 14, Style.BAD);

        // the buttons
        float by = py + ph - 76, bw = (pw - 68) / 2;
        if (Style.button(ui, "Cancel", px + 28, by, bw, 48, true)) { cancelled = true; if (sound != null) sound.accept("cancel"); }
        boolean create = Style.button(ui, "Take photo", px + 40 + bw, by, bw, 48, true) || k.enter() && (tab != 0 || focus == 2);
        if (k.enter() && tab == 0 && focus < 2) { focus++; ui.cue("list_hover"); }
        if (create) {
            String why = invalid();
            if (why != null) { warning = why; tab = 0; if (sound != null) sound.accept("menu_error"); for (int i = 0; i < 3; i++) if (fields[i].toString().trim().isEmpty()) { focus = i; break; } }
            else { done = true; if (sound != null) sound.accept("NewProfileButton"); }
        }

        float cx = w * .70f;
        float foot = h * .915f;
        if (Style.button(ui, "<", cx - 166, foot, 48, 34, true)) turn -= .6f;
        if (Style.button(ui, ">", cx + 118, foot, 48, 34, true)) turn += .6f;
        ui.flatCentered(ui.menu, "Drag to turn  /  Scroll to zoom", cx, foot + 8, 14, PAPER);
        fit(ui, ui.body, "Tab to advance    /    Esc to cancel", px, foot + 8, pw, 15, PAPER);
        if (!done) cursor(ui);
    }

    private boolean arrow(Ui2D ui, float x, float y, boolean right) {
        boolean hv = ui.hover(x, y, 36, 28);
        ui.rect(x, y, 36, 28, hv ? 0xF0F4F4F2 : 0x30FFFFFF);
        int col = hv ? 0xFF0C0D0F : Style.TEXT;
        float mx = x + 18, my = y + 14;
        if (right) ui.tri(mx - 5, my - 7, mx + 6, my, mx - 5, my + 7, col); else ui.tri(mx + 5, my - 7, mx + 5, my + 7, mx - 6, my, col);
        return ui.clicked(x, y, 36, 28);
    }

    /** The pointer, drawn by the interface itself (the system cursor is hidden while the game has the window). */
    public static void cursor(Ui2D ui) {
        ui.tri(ui.mx, ui.my, ui.mx, ui.my + 18, ui.mx + 12, ui.my + 13, 0xFF000000);
        ui.tri(ui.mx + 1, ui.my + 2, ui.mx + 1, ui.my + 15, ui.mx + 10, ui.my + 12, 0xFFFFFFFF);
    }
    private void click() { if (sound != null) sound.accept("UIbutton1"); }
    private void tabClick() { if (sound != null) sound.accept("menu_tab_switch"); }
}
