package rpg.ui;

import rpg.Rpg;
import rpg.actor.Player;

/**
 * The attaché inventory: TAB opens one modal screen - the player's grids on the left (InventoryPanel) and, on
 * the right, the resident: legal name and nickname, health and armor, needs, the three accounts, legal status,
 * memberships and employment, and what is worn. A container being looked into (a locker) shows beside the grids.
 */
final class Panels {
    private Panels() { }

    static void register(Hud hud) {
        hud.add(new Frame(hud));
        hud.add(new Resident(hud));
        hud.add(hud.inventory);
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

    // ------------------------------------------------------------------ the resident: the authoritative character read-out
    static final class Resident extends Panel {
        int page;
        static final String[] PAGES = {"Status", "Standing", "Worn"};
        Resident(Hud h) { super("resident", 470, 452); }
        @Override public void draw(Ui2D ui, float x, float y) {
            Rpg g = hud.g;
            Player p = g.player;
            var c = g.city;
            ui.text(ui.menu, c == null ? p.name : c.legalName(), x, y - 2, 24, Style.TEXT);
            ui.text(ui.notes, "\"" + p.name + "\"", x, y + 26, 15, Style.DIM);
            float tw = pw / PAGES.length;
            for (int i = 0; i < PAGES.length; i++) if (Style.tab(ui, PAGES[i], x + i * tw, y + 52, tw - 4, 30, page == i) && live && page != i) { page = i; hud.sound("UIbutton1", 0.35f); }
            float ry = y + 98;
            if (c == null) return;
            switch (page) {
                case 0 -> {
                    bar(ui, "Health", p.hp / Math.max(1, p.maxHp()), String.format("%.0f / %.0f", p.hp, p.maxHp()), Style.HP, x, ry); ry += 34;
                    float armor = c.loadout.armor();
                    bar(ui, "Armor", armor / 100f, String.format("%.0f", armor), Style.ARMOR, x, ry); ry += 34;
                    bar(ui, "Stamina", p.stamina / Math.max(1, p.maxStamina()), String.format("%.0f%%", 100 * p.stamina / Math.max(1, p.maxStamina())), Style.STAMINA, x, ry); ry += 42;
                    title(ui, "Needs", x, ry); ry += 28;
                    row(ui, "Hunger", c.needs.label(c.needs.hunger), x, ry, c.needs.hunger >= c.needs.critical ? Style.BAD : Style.TEXT); ry += 24;
                    row(ui, "Rest", c.needs.label(c.needs.rest), x, ry, c.needs.rest >= c.needs.critical ? Style.BAD : Style.TEXT); ry += 24;
                    int sev = p.injuries.severity(p);
                    row(ui, "Injuries", sev == 0 ? "None" : sev <= 2 ? "Minor" : sev <= 5 ? "Wounded" : "Severe", x, ry, sev == 0 ? Style.TEXT : Style.BAD); ry += 36;
                    title(ui, "Money", x, ry); ry += 28;
                    row(ui, "Cash", money(c.money.pocketOf(c.me)), x, ry, Style.CASH); ry += 24;
                    row(ui, "Checking", c.money.checkingOpen(c.me) ? money(c.money.checkingOf(c.me)) : "Not open", x, ry, Style.CHECKING); ry += 24;
                    long sv = c.money.savingsOf(c.me);
                    row(ui, "Savings", c.money.savingsUnlocked(c.me) ? money(sv) : "Not open", x, ry, Style.TEXT);
                }
                case 1 -> {
                    title(ui, "Legal status", x, ry); ry += 28;
                    long owed = c.enforcement.bounty(c.me);
                    int warrants = c.enforcement.warrantsAgainst(c.me);
                    row(ui, "Warrants", warrants == 0 ? "None known" : warrants + " outstanding", x, ry, warrants == 0 ? Style.GOOD : Style.BAD); ry += 24;
                    row(ui, "Fines owed", owed == 0 ? "None" : money(owed), x, ry, owed == 0 ? Style.TEXT : Style.BAD); ry += 24;
                    row(ui, "Custody", c.law.state.name().charAt(0) + c.law.state.name().substring(1).toLowerCase(), x, ry, Style.TEXT); ry += 36;
                    title(ui, "Memberships", x, ry); ry += 28;
                    var ms = c.roles.memberships(c.me);
                    if (ms.isEmpty()) { ui.text("None. Opportunities appear on your phone.", x, ry, 14, Style.FAINT); ry += 24; }
                    for (String m : ms) { ui.text(m, x, ry, 15, Style.TEXT); ry += 24; }
                    ry += 12;
                    title(ui, "Employment", x, ry); ry += 28;
                    String job = c.roles.employment(c.me);
                    ui.text(job, x, ry, 15, job.startsWith("None") ? Style.FAINT : Style.TEXT); ry += 36;
                    title(ui, "Social profile", x, ry); ry += 28;
                    row(ui, "Standing", c.profile.tier(), x, ry, Style.TEXT);
                }
                default -> {
                    title(ui, "Clothing", x, ry); ry += 28;
                    String[] names = {"Top", "Over", "Legs", "Shoes", "Hat", "Mask", "Eyewear", "Neck"};
                    for (int i = 0; i < dark.life.Wardrobe.SLOTS.length; i++) {
                        var gm = c.wardrobe.worn(dark.life.Wardrobe.SLOTS[i]);
                        String v = gm == null ? "Empty" : gm.armour() ? gm.name + " (" + Math.round(gm.condition) + "%)" : gm.name;
                        row(ui, names[i], v, x, ry, gm == null ? Style.FAINT : gm.armour() && gm.condition < 30 ? Style.BAD : Style.TEXT); ry += 24;
                    }
                    ry += 12;
                    title(ui, "Firearms", x, ry); ry += 28;
                    var slots = c.loadout.slots();
                    String[] labels = {"Sidearm 1", "Sidearm 2", "Long gun 1", "Long gun 2"};
                    for (int i = 0; i < slots.size() && i < 4; i++) { var s = slots.get(i); row(ui, labels[i], s == null ? "Empty" : s.def.name, x, ry, s == null ? Style.FAINT : Style.TEXT); ry += 24; }
                }
            }
        }
        private void bar(Ui2D ui, String label, float f, String value, int col, float x, float y) {
            ui.text(label, x, y, 14, Style.DIM);
            ui.text(value, x + pw - ui.width(value, 14), y, 14, Style.TEXT);
            Style.bar(ui, x, y + 21, pw, 5, Math.max(0, Math.min(1, f)), col);
        }
        private void row(Ui2D ui, String label, String value, float x, float y, int col) {
            ui.text(label, x, y, 14, Style.DIM);
            ui.text(value, x + 150, y, 14, col);
        }
        static String money(long v) { return "$" + String.format("%,d", v); }
    }
}
