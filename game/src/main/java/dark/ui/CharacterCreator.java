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
    public float focusAmount, zoom;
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
        float pw = Math.min(480, w * 0.36f), px = 56, py = 70, ph = h - 140;
        // the figure: dragged anywhere right of the panel, or the turn buttons
        if (ui.click && ui.mx > px + pw + 20) { dragging = true; lastMx = ui.mx; }
        if (!ui.down) dragging = false;
        if (dragging) { turn += (ui.mx - lastMx) * 0.012f; lastMx = ui.mx; }
        if (ui.scroll != 0 && ui.mx > px + pw) zoom = Math.max(0, Math.min(1, zoom + (float) ui.scroll * 0.12f));
        float want = tab == 2 || tab == 3 ? 1 : 0;
        focusAmount += (want - focusAmount) * 0.12f;

        // the panel
        ui.rect(px, py, pw, ph, 0xE00C0D0F);
        ui.rect(px, py, pw, 4, Style.ACCENT);
        ui.text(ui.mission, "CREATE CHARACTER", px + 28, py + 26, 30, Style.TEXT);
        ui.text(ui.legal, "Every look choice is free now. Later changes cost money in town.", px + 28, py + 66, 14, Style.DIM);
        float tw = (pw - 56) / TABS.length;
        for (int i = 0; i < TABS.length; i++) if (Style.tab(ui, TABS[i], px + 28 + i * tw, py + 96, tw - 4, 36, tab == i) && tab != i) { tab = i; row = 0; tabClick(); }
        if (k.tab()) { if (tab == 0) focus = (focus + 1) % 3; else { tab = (tab + 1) % TABS.length; row = 0; } tabClick(); }

        float y = py + 156;
        if (tab == 0) {
            if (k.typed() != null) for (char c : k.typed()) {
                StringBuilder f = fields[focus];
                if (f.length() < MAX && (Character.isLetter(c) || c == ' ' || c == '-' || c == '\'')) { f.append(c); warning = null; }
            }
            if (k.backspace() && fields[focus].length() > 0) fields[focus].setLength(fields[focus].length() - 1);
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
                ui.text(ui.legal, HINTS[i], px + 28, fy + 50, 13, Style.FAINT);
                y += 106;
            }
        } else {
            var list = choices();
            if (row >= list.size()) row = Math.max(0, list.size() - 1);
            if (k.up()) row = (row + list.size() - 1) % Math.max(1, list.size());
            if (k.down()) row = (row + 1) % Math.max(1, list.size());
            for (int i = 0; i < list.size(); i++) {
                Choice c = list.get(i);
                boolean on = row == i;
                float rw = pw - 56, rh = 58;
                if (ui.hover(px + 28, y, rw, rh) && ui.click) row = i;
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
        if (warning != null) ui.text(warning, px + 28, py + ph - 116, 14, Style.BAD);

        // the buttons
        float by = py + ph - 76, bw = (pw - 68) / 2;
        if (Style.button(ui, "Cancel", px + 28, by, bw, 48, true)) { cancelled = true; click(); }
        boolean create = Style.button(ui, "Create", px + 40 + bw, by, bw, 48, true) || k.enter() && (tab != 0 || focus == 2);
        if (k.enter() && tab == 0 && focus < 2) focus++;
        if (create) {
            String why = invalid();
            if (why != null) { warning = why; tab = 0; for (int i = 0; i < 3; i++) if (fields[i].toString().trim().isEmpty()) { focus = i; break; } }
            else { done = true; if (sound != null) sound.accept("NewProfileButton"); }
        }

        // turning the figure by hand
        float cx = px + pw + (w - px - pw) / 2f;
        if (Style.button(ui, "< Turn", cx - 150, h - 96, 130, 40, true)) turn -= 0.6f;
        if (Style.button(ui, "Turn >", cx + 20, h - 96, 130, 40, true)) turn += 0.6f;
        ui.centered(ui.legal, "Drag the figure to turn it. Scroll to zoom.", cx, h - 44, 14, Style.DIM);
        ui.text(ui.legal, "Tab next   Enter create   Esc cancel", px, h - 44, 14, Style.FAINT);
        cursor(ui);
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
