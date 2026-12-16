package dark.ui;

import dark.City;
import java.util.Random;
import rpg.Rpg;
import rpg.ui.Screen;
import rpg.ui.Style;
import rpg.ui.Ui2D;

/**
 * The State Prison workshop (GDD 6.4): sort workshop pieces into their matching bins for 60 active seconds. The required
 * count, the mistakes and the prospective credit are always shown. Passing (80% correct with the minimum sorted) credits
 * 120 seconds off the sentence, once per session; active time served while working counts either way. The relaxed pace
 * removes the per-piece timer (no reaction-speed pressure) and keeps the same session length and requirements.
 */
public final class PrisonLaborScreen implements Screen {
    public static final float SESSION = 60f, PIECE_TIME = 3f, PASS = 0.8f;
    public static final int REQUIRED = 15;
    static final String[] KINDS = {"Bolts", "Gears", "Brackets"};
    static final int[] COLORS = {0xFFB8BCC4, 0xFFD9A441, 0xFF6F8FB8};

    private final Rpg g;
    private final City city;
    private final Random rnd;
    public final long reward;
    public boolean relaxed;
    public float elapsed, pieceAge;
    public int piece, sorted, correct, mistakes;
    public boolean finished, credited;
    String result = "";

    public PrisonLaborScreen(Rpg g) {
        this.g = g; this.city = g.city;
        this.reward = g.state.newRequestId();
        this.rnd = new Random(reward);
        this.relaxed = g.ui != null && g.ui.settings != null && g.ui.settings.values.reducedMotion;
        piece = rnd.nextInt(KINDS.length);
    }

    /** Sorts the current piece into a bin (the mouse, or a test). */
    public void sort(int bin) {
        if (finished) return;
        sorted++;
        if (bin == piece) correct++; else mistakes++;
        next();
    }
    void next() { piece = rnd.nextInt(KINDS.length); pieceAge = 0; }
    public float accuracy() { return sorted == 0 ? 0 : correct / (float) sorted; }
    public boolean passing() { return sorted >= REQUIRED && accuracy() >= PASS; }

    /** Advances the session by active time: the sentence is served meanwhile (the world is paused behind the screen). */
    public void tick(float dt) {
        if (finished) return;
        float step = Math.min(dt, SESSION - elapsed);
        elapsed += step;
        city.law.serve(step);
        if (!relaxed) { pieceAge += step; if (pieceAge >= PIECE_TIME) { sorted++; mistakes++; next(); } }
        if (elapsed >= SESSION || city.law.state != dark.law.CityLaw.State.INCARCERATED) finish();
    }
    void finish() {
        finished = true;
        boolean pass = passing();
        credited = city.law.laborDone(reward, pass);
        result = pass ? "Passed: " + correct + " of " + sorted + " sorted correctly. " + (credited ? city.law.laborCredit + " seconds credited." : "")
                : "Not passed: " + correct + " of " + sorted + " correct (" + REQUIRED + " sorted at 80% needed). Time worked still counts.";
    }

    @Override public void draw(Ui2D ui, int w, int h, float dt) {
        tick(dt);
        ui.rect(0, 0, w, h, 0xF00A0B0D);
        float cx = w / 2f;
        ui.centered(ui.mission, "PRISON WORKSHOP", cx, 70, 34, Style.TEXT);
        ui.centered(ui.body, "Sort each piece into its bin. " + REQUIRED + " sorted at 80% correct earns 120 seconds off your sentence.", cx, 116, 16, Style.DIM);
        String left = String.format("%d s", (int) Math.ceil(SESSION - elapsed));
        ui.centered(ui.money, left, cx, 160, 30, elapsed > SESSION - 10 ? Style.WARN : Style.TEXT);
        stat(ui, "Sorted", sorted + " / " + REQUIRED, cx - 330, 210);
        stat(ui, "Mistakes", String.valueOf(mistakes), cx - 110, 210);
        stat(ui, "Accuracy", sorted == 0 ? "-" : Math.round(accuracy() * 100) + "%", cx + 110, 210);
        stat(ui, "Credit", passing() ? "120 s" : "0 s", cx + 330, 210);
        float py = h * 0.42f;
        if (!finished) {
            ui.rect(cx - 90, py - 70, 180, 140, 0xFF15171B);
            drawPiece(ui, cx, py, piece);
            if (!relaxed) ui.rect(cx - 90, py + 74, 180 * Math.max(0, 1 - pieceAge / PIECE_TIME), 5, Style.ACCENT);
            float bw = 220, gap = 30, bx = cx - (bw * 3 + gap * 2) / 2, by = h * 0.62f;
            for (int i = 0; i < KINDS.length; i++) {
                if (Style.button(ui, KINDS[i], bx + i * (bw + gap), by, bw, 64, true)) sort(i);
                ui.rect(bx + i * (bw + gap) + 8, by + 8, 6, 48, COLORS[i]);
            }
        } else {
            ui.centered(ui.body, result, cx, py, 20, credited ? Style.GOOD : Style.WARN);
        }
        if (Style.button(ui, relaxed ? "Relaxed pace: on" : "Relaxed pace: off", 40, h - 80, 240, 44, !finished)) relaxed = !relaxed;
        if (Style.button(ui, finished ? "Close" : "Stop", w - 200, h - 80, 160, 44, true)) { if (!finished) finish(); if (g.ui != null) g.ui.escape(); }
    }
    void stat(Ui2D ui, String k, String v, float cx, float y) {
        ui.centered(ui.body, k.toUpperCase(), cx, y, 13, Style.FAINT);
        ui.centered(ui.money, v, cx, y + 22, 24, Style.TEXT);
    }
    /** A bolt (a shaft and head), a gear (a toothed ring) or a bracket (an L), drawn plainly. */
    static void drawPiece(Ui2D ui, float cx, float cy, int k) {
        int c = COLORS[k];
        switch (k) {
            case 0 -> { ui.rect(cx - 30, cy - 34, 60, 18, c); ui.rect(cx - 10, cy - 16, 20, 56, c); for (int i = 0; i < 5; i++) ui.rect(cx - 13, cy - 8 + i * 10, 26, 3, 0xFF8A8E96); }
            case 1 -> { for (int i = 0; i < 8; i++) { double a = i * Math.PI / 4; ui.rect(cx + (float) Math.cos(a) * 34 - 7, cy + (float) Math.sin(a) * 34 - 7, 14, 14, c); } ui.rect(cx - 28, cy - 28, 56, 56, c); ui.rect(cx - 10, cy - 10, 20, 20, 0xFF15171B); }
            default -> { ui.rect(cx - 36, cy - 36, 18, 72, c); ui.rect(cx - 36, cy + 18, 72, 18, c); ui.rect(cx - 31, cy - 26, 8, 8, 0xFF15171B); ui.rect(cx + 20, cy + 23, 8, 8, 0xFF15171B); }
        }
    }
    @Override public void onClose() { if (!finished) finish(); }
}
