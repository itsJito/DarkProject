package dark.ui;

import dark.econ.Money;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import rpg.Rpg;
import rpg.ui.Screen;
import rpg.ui.Ui2D;

/**
 * A 2000s street ATM, drawn as the machine itself (gamefixes: polish the ATM GUI): a brushed fascia with the bank's
 * header, a green CRT screen set between two columns of four function keys whose labels the screen prints beside them,
 * and below it the steel keypad (digits, Cancel, Clear, Enter) for any amount, the card slot and the cash dispenser.
 * Every key works with the mouse, the arrow keys and Confirm, and the keypad types an amount of its own. Money only
 * ever moves through Money; the screen shows the outcome it reports.
 */
public final class AtmScreen implements Screen {
    private static final int FASCIA = 0xFF2B3134, FASCIA_HI = 0xFF4A5357, BEZEL = 0xFF111517, LCD = 0xFF0E2219, LCD_EDGE = 0xFF2F4A37;
    private static final int PHOSPHOR = 0xFF8BEE9E, MUTED = 0xFF66AE74, DIM = 0xFF3F7A4C, KEY = 0xFF9AA3A6, KEY_DARK = 0xFF5D6569;
    private enum Mode { MAIN, AMOUNT }
    private enum Action { DEPOSIT, WITHDRAW, TO_SAVINGS, FROM_SAVINGS }
    private record Key(String label, boolean enabled, Runnable run) {}
    private final Rpg g;
    /** The keys drawn this frame, in focus order: the left column, the right column, then the keypad. */
    private final List<Key> keys = new ArrayList<>();
    private Mode mode = Mode.MAIN;
    private Action action;
    private String message = "PLEASE SELECT A TRANSACTION";
    private final StringBuilder typed = new StringBuilder();
    private int focus;
    private double flashUntil;

    public AtmScreen(Rpg g) { this.g = g; }
    private Money money() { return g.city.money; }
    private long me() { return g.city.me; }

    private void choose(Action a) {
        action = a; mode = Mode.AMOUNT; focus = 0; typed.setLength(0);
        message = switch (a) {
            case DEPOSIT -> "DEPOSIT INTO CHECKING";
            case WITHDRAW -> "WITHDRAW FROM CHECKING";
            case TO_SAVINGS -> "TRANSFER CHECKING TO SAVINGS";
            case FROM_SAVINGS -> "TRANSFER SAVINGS TO CHECKING";
        };
        sound("UI_select");
    }
    private long available() {
        if (action == null) return 0;
        return switch (action) {
            case DEPOSIT -> money().pocketOf(me());
            case WITHDRAW, TO_SAVINGS -> money().checkingOf(me());
            case FROM_SAVINGS -> money().savingsOf(me());
        };
    }
    private void transact(long amount) {
        if (action == null || amount <= 0) { message = "ENTER AN AMOUNT"; return; }
        Money.Outcome o = switch (action) {
            case DEPOSIT -> money().deposit(me(), amount);
            case WITHDRAW -> money().withdraw(me(), amount);
            case TO_SAVINGS -> money().toSavings(me(), amount);
            case FROM_SAVINGS -> money().fromSavings(me(), amount);
        };
        message = o.message().toUpperCase(Locale.ROOT);
        flashUntil = g.time + (o.ok() ? 1.2 : 0);
        back();
        sound(o.ok() ? "UI_select" : "UI_windowclose");
    }
    private void back() { mode = Mode.MAIN; action = null; focus = 0; typed.setLength(0); }
    private void sound(String s) { if (g.ui != null) g.ui.sound(s, 0.45f); }
    private void digit(int d) { if (typed.length() < 6 && !(typed.length() == 0 && d == 0)) { typed.append(d); sound("UI_select"); } }

    @Override public void draw(Ui2D ui, int w, int h, float dt) {
        keys.clear();
        ui.rect(0, 0, w, h, 0xC6000000);
        float cw = Math.min(1000, w - 48), ch = Math.min(720, h - 40), x = (w - cw) / 2, y = (h - ch) / 2;
        // the fascia: a brushed steel face with a lit bank header across the top
        ui.roundRect(x - 8, y - 8, cw + 16, ch + 16, 18, 0xFF181C1E);
        ui.roundRect(x, y, cw, ch, 12, FASCIA);
        for (int i = 0; i < 16; i++) ui.rect(x + 8, y + 60 + i * (ch - 80) / 16f, cw - 16, 1, 0x0CFFFFFF);
        ui.roundRect(x + 14, y + 12, cw - 28, 40, 6, 0xFF0F3B5C);
        ui.rect(x + 14, y + 48, cw - 28, 4, 0xFFE2B43A);
        ui.text(ui.menu, "PARADISO COMMUNITY BANK", x + 30, y + 22, 17, 0xFFF2F4F2);
        ui.right(ui.body, "24 HOUR BANKING", x + cw - 30, y + 25, 13, 0xFFBFD3E2);

        // the screen in its bezel, between the two columns of function keys
        float side = 108, sx = x + side, sy = y + 72, sw = cw - 2 * side, sh = Math.min(360, ch * 0.52f);
        ui.roundRect(sx - 12, sy - 12, sw + 24, sh + 24, 10, BEZEL);
        ui.roundRect(sx, sy, sw, sh, 6, LCD);
        ui.border(sx, sy, sw, sh, 2, LCD_EDGE);
        for (int i = 0; i < 40; i++) ui.rect(sx + 2, sy + 2 + i * (sh - 4) / 40f, sw - 4, 1, 0x0A8BEE9E);
        if (g.time < flashUntil) ui.rect(sx, sy, sw, sh, 0x148BEE9E);
        float pad = 22, tx = sx + pad, ty = sy + 14;
        ui.text(ui.menu, "WELCOME, " + g.player.name.toUpperCase(Locale.ROOT), tx, ty, 15, PHOSPHOR);
        ui.right(ui.body, String.format("%02d:%02d", (int) g.state.hourOfDay(), (int) (g.state.hourOfDay() % 1 * 60)), sx + sw - pad, ty + 1, 13, MUTED);
        ui.rect(tx, ty + 24, sw - 2 * pad, 1, 0x665DAD70);

        String[] labels = new String[8]; boolean[] on = new boolean[8]; Runnable[] runs = new Runnable[8];
        if (mode == Mode.MAIN) {
            boolean savings = money().savingsUnlocked(me());
            put(labels, on, runs, 0, "DEPOSIT", true, () -> choose(Action.DEPOSIT));
            put(labels, on, runs, 1, "WITHDRAWAL", true, () -> choose(Action.WITHDRAW));
            put(labels, on, runs, 2, "TO SAVINGS", savings, () -> choose(Action.TO_SAVINGS));
            put(labels, on, runs, 3, "FROM SAVINGS", savings, () -> choose(Action.FROM_SAVINGS));
            long claims = money().claimsOf(me());
            if (claims > 0) put(labels, on, runs, 4, "COLLECT $" + String.format("%,d", claims), true, () -> {
                long got = money().collectClaims(me());
                message = got > 0 ? "$" + String.format("%,d", got) + " PAID INTO CHECKING" : "NO ROOM FOR THE WAITING FUNDS";
                flashUntil = g.time + (got > 0 ? 1.2 : 0);
            });
            put(labels, on, runs, 7, "EJECT CARD", true, () -> { if (g.ui != null) g.ui.escape(); });
            // the balances, in the middle of the screen
            float bx = tx + 170, bw = sw - 2 * pad - 340, by = ty + 44;
            balance(ui, "POCKET CASH", "$" + String.format("%,d", money().pocketOf(me())), bx, by, bw);
            balance(ui, "CHECKING", "$" + String.format("%,d", money().checkingOf(me())), bx, by + 66, bw);
            balance(ui, "SAVINGS", savings ? "$" + String.format("%,d", money().savingsOf(me())) : "NOT OPEN", bx, by + 132, bw);
        } else {
            long max = available();
            long[] presets = {20, 50, 100, 250, 500, 1000};
            for (int i = 0; i < 6; i++) { long a = presets[i]; put(labels, on, runs, i < 3 ? i : i + 1, "$" + String.format("%,d", a), a <= max, () -> transact(a)); }
            put(labels, on, runs, 3, "CANCEL", true, this::back);
            put(labels, on, runs, 7, "ALL  $" + String.format("%,d", max), max > 0, () -> transact(max));
            float bx = tx + 170, bw = sw - 2 * pad - 340, by = ty + 44;
            ui.centered(ui.menu, message, bx + bw / 2, by, 15, PHOSPHOR);
            ui.centered(ui.body, "AVAILABLE  $" + String.format("%,d", max), bx + bw / 2, by + 30, 13, MUTED);
            // the amount typed on the keypad, in its box
            ui.roundRect(bx + 10, by + 66, bw - 20, 54, 4, 0xFF0A1A12);
            ui.border(bx + 10, by + 66, bw - 20, 54, 1, DIM);
            boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
            String amt = typed.length() == 0 ? (blink ? "$_" : "$") : "$" + String.format("%,d", Long.parseLong(typed.toString())) + (blink ? "_" : "");
            ui.centered(ui.mission, amt, bx + bw / 2, by + 77, 28, PHOSPHOR);
            ui.centered(ui.body, "TYPE AN AMOUNT AND PRESS ENTER, OR CHOOSE ONE", bx + bw / 2, by + 132, 11, MUTED);
            ui.centered(ui.body, "CHECKING LIMIT $" + String.format("%,d", money().checkingCap(me())) + "   /   CASH LIMIT $" + String.format("%,d", money().pocketMax), bx + bw / 2, by + 154, 11, DIM);
        }
        // the status line along the bottom of the screen
        ui.rect(tx, sy + sh - 40, sw - 2 * pad, 1, 0x445DAD70);
        if (mode == Mode.MAIN) ui.centered(ui.body, message, sx + sw / 2, sy + sh - 30, 13, g.time < flashUntil ? PHOSPHOR : 0xFFB4D7B6);
        else ui.centered(ui.body, "PRESS CANCEL TO RETURN", sx + sw / 2, sy + sh - 30, 12, MUTED);

        // the function keys: four each side, each with its label printed on the screen beside it
        for (int i = 0; i < 8; i++) {
            boolean left = i < 4;
            float ky = sy + 18 + (i % 4) * (sh - 70) / 4f + (sh - 70) / 8f - 20;
            float kx = left ? x + 22 : x + cw - 22 - 66;
            if (labels[i] != null) {
                int col = on[i] ? PHOSPHOR : DIM;
                if (left) { ui.text(ui.menu, "<  " + labels[i], tx, ky + 12, 14, col); }
                else ui.right(ui.menu, labels[i] + "  >", sx + sw - pad, ky + 12, 14, col);
            }
            fdk(ui, kx, ky, 66, 40, labels[i] != null && on[i], labels[i] == null ? null : runs[i], labels[i] == null ? "" : labels[i]);
        }

        // below the screen: the keypad, the card slot and the cash dispenser
        float py = sy + sh + 30, kw = 62, kh = 40, kg = 8, kx0 = x + cw / 2 - (3 * kw + 2 * kg) / 2 - 90;
        ui.roundRect(kx0 - 14, py - 12, 3 * kw + 2 * kg + 28 + kw + kg, 4 * kh + 3 * kg + 24, 8, 0xFF1D2224);
        String[] pad3 = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", ""};
        boolean amount = mode == Mode.AMOUNT;
        for (int i = 0; i < pad3.length; i++) {
            if (pad3[i].isEmpty()) continue;
            int d = Integer.parseInt(pad3[i]);
            keypad(ui, kx0 + (i % 3) * (kw + kg), py + (i / 3) * (kh + kg), kw, kh, pad3[i], KEY, amount, () -> digit(d));
        }
        float cx = kx0 + 3 * (kw + kg);
        keypad(ui, cx, py, kw, kh, "CANCEL", 0xFFC0392B, true, () -> { if (mode == Mode.AMOUNT) back(); else if (g.ui != null) g.ui.escape(); });
        keypad(ui, cx, py + kh + kg, kw, kh, "CLEAR", 0xFFD4A82A, amount, () -> typed.setLength(0));
        keypad(ui, cx, py + 2 * (kh + kg), kw, kh * 2 + kg, "ENTER", 0xFF27AE60, amount && typed.length() > 0, () -> transact(Long.parseLong(typed.toString())));
        // card slot (lit while the card is in) and the dispenser shutter
        float rx = x + cw / 2 + 120, rw = cw / 2 - 160;
        ui.text(ui.body, "CARD", rx, py - 4, 11, 0xFFB8C2C6);
        ui.roundRect(rx, py + 14, rw, 22, 4, 0xFF0B0E10);
        ui.rect(rx + 10, py + 23, rw - 20, 4, 0xFF46D36A);
        ui.text(ui.body, "CASH", rx, py + 56, 11, 0xFFB8C2C6);
        ui.roundRect(rx, py + 74, rw, 52, 5, 0xFF0B0E10);
        ui.rect(rx + 8, py + 82, rw - 16, 36, 0xFF1A2023);
        for (int i = 0; i < 5; i++) ui.rect(rx + 8, py + 86 + i * 7, rw - 16, 1, 0xFF2C3438);
        ui.text(ui.body, "COVER THE KEYPAD WHEN ENTERING YOUR PIN", x + 28, y + ch - 26, 11, 0xFF8C979B);
        ui.right(ui.body, "ESC  EJECT CARD", x + cw - 28, y + ch - 26, 11, 0xFF8C979B);
    }

    private static void put(String[] l, boolean[] on, Runnable[] r, int i, String label, boolean enabled, Runnable run) { l[i] = label; on[i] = enabled; r[i] = run; }
    private static void balance(Ui2D ui, String label, String value, float x, float y, float w) {
        ui.text(ui.body, label, x, y, 12, MUTED);
        ui.right(ui.mission, value, x + w, y + 14, 26, PHOSPHOR);
        ui.rect(x, y + 52, w, 1, 0x245DAD70);
    }
    /** A function key at the side of the screen: a raised steel button with a groove; blank keys do nothing. */
    private void fdk(Ui2D ui, float x, float y, float w, float h, boolean enabled, Runnable run, String label) {
        int index = keys.size();
        boolean focused = index == focus, hot = ui.hover(x, y, w, h);
        ui.roundRect(x, y + 3, w, h, 6, 0xFF15191B);
        ui.roundRect(x, y, w, h, 6, hot && enabled ? 0xFFB7C0C3 : enabled ? KEY : KEY_DARK);
        ui.rect(x + 8, y + h / 2 - 1, w - 16, 3, enabled ? 0xFF6C7478 : 0xFF4A5154);
        if (focused) ui.border(x - 3, y - 3, w + 6, h + 6, 2, PHOSPHOR);
        keys.add(new Key(label, enabled, run));
        if (enabled && run != null && ui.clicked(x, y, w, h)) { focus = index; run.run(); }
    }
    /** A keypad key: steel with its legend; the coloured function keys are filled with their colour. */
    private void keypad(Ui2D ui, float x, float y, float w, float h, String label, int color, boolean enabled, Runnable run) {
        int index = keys.size();
        boolean focused = index == focus, hot = ui.hover(x, y, w, h);
        boolean fn = color != KEY;
        ui.roundRect(x, y + 3, w, h, 5, 0xFF111416);
        int face = fn ? (enabled ? color : 0xFF4C5356) : (enabled ? (hot ? 0xFFC9D0D2 : KEY) : KEY_DARK);
        ui.roundRect(x, y, w, h, 5, face);
        ui.centered(ui.menu, label, x + w / 2, y + h / 2 - (fn ? 6 : 9), fn ? 11 : 18, fn ? 0xFFF4F4F4 : enabled ? 0xFF1A1E20 : 0xFF3C4245);
        if (focused) ui.border(x - 3, y - 3, w + 6, h + 6, 2, PHOSPHOR);
        keys.add(new Key(label, enabled, run));
        if (enabled && ui.clicked(x, y, w, h)) { focus = index; run.run(); }
    }

    @Override public boolean escape() { if (mode == Mode.AMOUNT) { back(); return true; } return false; }
    @Override public boolean nav(int dx, int dy, boolean confirm, boolean back) {
        if (back) { if (mode == Mode.AMOUNT) { back(); return true; } return false; }
        int n = Math.max(1, keys.size());
        // up and down walk a column of function keys; left and right cross to the other column (and on to the keypad)
        if (dy != 0) focus = Math.floorMod(focus + dy, n);
        if (dx != 0) focus = Math.floorMod(focus + dx * 4, n);
        if (confirm && focus >= 0 && focus < keys.size()) { Key k = keys.get(focus); if (k.enabled() && k.run() != null) k.run().run(); }
        return true;
    }
}
