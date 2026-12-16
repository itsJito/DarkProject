package rpg.ui;

/**
 * Shared interface colours and typography. Flat near-black panels
 * with square corners and no frame ornament, white Helvetica Neue lettering, one cool blue accent for what is selected,
 * green for money and cash, and thin hairlines where a panel needs structure. Every fragment draws with these.
 */
public final class Style {
    private Style() { }

    public static final int CARD = 0xE60C0D0F, CARD_HI = 0xF0181A1D, WELL = 0x90000000, EDGE = 0x26FFFFFF, EDGE_HI = 0x66FFFFFF,
            TEXT = 0xFFF4F4F2, DIM = 0xFFB4B8BC, FAINT = 0xFF767C82, ACCENT = 0xFF7DB9E8, ACCENT_BG = 0x337DB9E8,
            GOOD = 0xFF6CC264, BAD = 0xFFE0483C, WARN = 0xFFF0A23C, INFO = 0xFF7DB9E8, MAGIC = 0xFF9A9AE8,
            HP = 0xFFD23C34, STAMINA = 0xFFE8C850, FAITH = 0xFF4FA6A8, MANA = 0xFF5470C0;
    /** Money colours (GDD 13.1): Pocket Cash green, Checking blue. */
    public static final int CASH = 0xFF72C866, CHECKING = 0xFF5AA8F0, ARMOR = 0xFF5AA8F0;
    /** Kept for panels that still name the old frame colours: a dark line, a hairline and its lit edge. */
    public static final int RIM = 0xFF000000, GOLD = 0x40FFFFFF, GOLD_LIT = 0x80FFFFFF;
    /** NPCs on the minimap and over their heads. */
    public static final int NPC = 0xFFFFFFFF, NPC_HOSTILE = 0xFFE0483C, MONSTER = 0xFFB01818;
    public static final int ALLY = 0xFF6CC264;
    public static final float BODY = 14, SMALL = 12, TITLE = 18;

    /** A panel: a flat dark sheet, a faint lift along its top edge. */
    public static void card(Ui2D ui, float x, float y, float w, float h) {
        ui.rect(x, y, w, h, CARD);
        ui.rect(x, y, w, Math.min(2, h), 0x18FFFFFF);
    }

    /** A hairline round a panel. */
    public static void trim(Ui2D ui, float x, float y, float w, float h) { ui.border(x, y, w, h, 1, EDGE); }

    /** A sunken well (a slot, a grid, a field): a darker inset. */
    public static void well(Ui2D ui, float x, float y, float w, float h) {
        ui.rect(x, y, w, h, WELL);
        ui.border(x, y, w, h, 1, 0x14FFFFFF);
    }

    /** A heading's hairline. */
    public static void rule(Ui2D ui, float x, float y, float w) { ui.rect(x, y, w, 1, 0x40FFFFFF); }

    /** A slim bar with its fill in a dark trough; the share is clamped. */
    public static void bar(Ui2D ui, float x, float y, float w, float h, float share, int color) {
        ui.rect(x, y, w, h, 0x90000000);
        float s = Math.max(0, Math.min(1, share));
        ui.rect(x, y, w * s, h, color);
    }

    /** A flat button: dark at rest, filled with the accent under the pointer (bold lettering, italic when lit). True when clicked. */
    public static boolean button(Ui2D ui, String label, float x, float y, float w, float h, boolean enabled) {
        boolean hv = enabled && ui.hover(x, y, w, h);
        ui.rect(x, y, w, h, !enabled ? 0x60202226 : hv ? 0xF0F4F4F2 : 0xD0202328);
        if (!hv) ui.rect(x, y + h - 2, w, 2, enabled ? 0x30FFFFFF : 0x10FFFFFF);
        float ts = Math.min(BODY + 1, h - 10);
        ui.flatCentered(hv ? ui.menuHover : ui.menu, label, x + w / 2, y + (h - ts * 1.2f) / 2, ts, !enabled ? FAINT : hv ? 0xFF0C0D0F : TEXT);
        return enabled && ui.clicked(x, y, w, h);
    }

    /** A tab: its label, underlined in the accent while on. */
    public static boolean tab(Ui2D ui, String label, float x, float y, float w, float h, boolean on) {
        boolean hv = ui.hover(x, y, w, h);
        if (on) ui.rect(x, y, w, h, 0x30FFFFFF); else if (hv) ui.rect(x, y, w, h, 0x18FFFFFF);
        if (on) ui.rect(x, y + h - 3, w, 3, ACCENT);
        ui.flatCentered(on || hv ? ui.menuHover : ui.menu, label, x + w / 2, y + (h - BODY * 1.2f) / 2, BODY, on ? TEXT : hv ? 0xFFDADDE0 : DIM);
        return ui.clicked(x, y, w, h);
    }

    /** A menu row (the title menu, the pause menu): bold white text, a full-width bar behind it while selected. */
    public static boolean row(Ui2D ui, String label, float x, float y, float w, float h, boolean selected, boolean enabled) {
        boolean hv = enabled && ui.hover(x, y, w, h);
        boolean lit = selected || hv;
        if (lit) ui.rect(x, y, w, h, enabled ? 0xF0F4F4F2 : 0x40FFFFFF);
        float ts = Math.min(26, h * 0.56f);
        ui.text(lit ? ui.menuHover : ui.menu, label, x + 18, y + (h - ts * 1.2f) / 2, ts, !enabled ? FAINT : lit ? 0xFF0C0D0F : TEXT);
        return enabled && ui.clicked(x, y, w, h);
    }

    public static int fade(int argb, float a) { return ((int) (((argb >>> 24) & 255) * Math.max(0, Math.min(1, a)))) << 24 | (argb & 0xFFFFFF); }
}
