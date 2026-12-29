package rpg.ui;

/**
 * The held weapon wheel: the Weapon Selector key held opens it in the middle of the screen, the pointer's
 * direction from the centre picks a slice - a small ring in the middle cancels - and letting the key go takes the pick.
 * The game layer supplies the slices ({@link Selector}: in DevCity the two sidearm and two longarm slots); without a
 * selector the wheel does not open.
 */
public final class RadialWheel extends Fragment {
    static final float R = 222, INNER = 63, DEAD = 30;
    /** Open in play (the key held). */
    public boolean open;
    /** The pointer, from the wheel's centre (moved by the mouse's own motion; the cursor may be locked). */
    float px, py;
    private double openedAt;

    /** A game layer's selector: how many slices there are, how they are drawn, and what a pick does. */
    public interface Selector {
        int slices();
        void draw(Ui2D ui, float cx, float cy, float r, int hovered, float grow);
        /** The slice picked on release (-1: the centre, cancelled - nothing changes). */
        void pick(int slice);
        /** The Drop key over a slice (-1: the centre, nothing). */
        default void drop(int slice) {}
        default void cycle(int slice, int step) {}
        default void fit(int slice, String part) {}
    }
    public Selector selector;

    RadialWheel(Hud h) { super("radial"); hud = h; fadeIn = 0.08f; fadeOut = 0.12f; h.add(this); }

    @Override protected boolean active() { return open; }
    @Override public float width() { return R * 2 + 40; }
    @Override public float height() { return R * 2 + 40; }

    public void scroll(double delta) {
        if (open && delta != 0) selector.cycle(slice(px, py, DEAD, selector.slices()), delta > 0 ? -1 : 1);
    }

    public void openInPlay() { if (open || selector == null) return; open = true; px = py = 0; openedAt = hud.now; hud.deviceSound("UI_hover", 0.3f); }
    /** The mouse moved while the wheel is open (pixels). */
    public void pointer(float dx, float dy) {
        if (!open) return;
        int prior = slice(px, py, DEAD, selector.slices());
        px += dx; py += dy;
        int next = slice(px, py, DEAD, selector.slices());
        if (next >= 0 && next != prior) hud.deviceSound("UI_hover", .18f);
        float l = (float) Math.hypot(px, py);
        if (l > R) { px *= R / l; py *= R / l; }
    }
    /** The key let go: the slice under the pointer is taken. */
    public void release() {
        if (!open) return;
        open = false;
        if (selector != null) selector.pick(slice(px, py, DEAD, selector.slices()));
    }

    /** The Drop key while open: the slice under the pointer is dropped (the wheel closes; nothing is drawn on release). */
    public void drop() {
        if (!open || selector == null) return;
        int s = slice(px, py, DEAD, selector.slices());
        if (s < 0) return;
        open = false;
        selector.drop(s);
    }

    /** On or off with a part, for the gun under the pointer. The wheel stays up so you can see it happen. */
    public void fit(String part) { int s = open && selector != null ? slice(px, py, DEAD, selector.slices()) : -1; if (s >= 0) selector.fit(s, part); }

    /** The slice a point (from the centre) falls in, for a wheel of n slices with the first centred straight up; -1 inside the dead zone. */
    public static int slice(float x, float y, float dead, int n) {
        if (Math.hypot(x, y) < dead) return -1;
        double a = Math.atan2(x, -y);                       // 0 straight up, growing clockwise
        if (a < 0) a += Math.PI * 2;
        return (int) Math.floor((a + Math.PI / n) / (Math.PI * 2 / n)) % n;
    }

    @Override public void draw(Ui2D ui, float x, float y) {
        if (!open || selector == null) return;
        float cx = x + width() / 2, cy = y + height() / 2;
        float grow = Math.min(1, (float) (hud.now - openedAt) / 0.1f);
        int hovered = slice(px, py, DEAD, selector.slices());
        ui.rect(0, 0, hud.w, hud.h, Style.fade(0x98040810, grow));
        selector.draw(ui, cx, cy, Math.min(R, Math.min(hud.w * .46f, hud.h * .365f)) * (1 - .08f * (1-grow) * (1-grow)), hovered, grow);
        if (hovered >= 0) {
            // the pointer's direction: a notch on the hub's rim
            float l = Math.max(1, (float) Math.hypot(px, py));
            ui.line(cx + px / l * (INNER - 6), cy + py / l * (INNER - 6), cx + px / l * (INNER + 6), cy + py / l * (INNER + 6), 3, 0xFFFF709B);
        }
    }
}
