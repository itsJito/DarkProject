package dark.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Chat;
import rpg.Rpg;

/**
 * What the game tells you, a few at a time, worst first. A note only runs out while you can actually see it, so nothing
 * goes by behind the phone. The journal keeps the lot.
 */
public final class Notices {
    /** In the order they get to push in: danger, "you can't", news, money. */
    public enum Kind { CRITICAL, NO, INFO, MONEY }
    public static final int ROOM = 3;
    public static final class Note {
        private final Kind kind; private final String text; private final double at;
        private int times = 1; private float left; private boolean up;
        /** Where the HUD has it, and how faded in. NaN: not placed yet. */
        float y = Float.NaN, show;
        Note(Kind kind, String text, double at) { this.kind = kind; this.text = text; this.at = at; left = life(); }
        public Kind kind() { return kind; }
        public String text() { return text; }
        public double at() { return at; }
        public int times() { return times; }
        public boolean up() { return up; }
        public float left() { return left; }
        /** Long enough to read it. */
        private float life() { float read = 1.7f + text.length() * .05f; return switch (kind) { case CRITICAL -> Math.max(5.5f, read + 2.5f); case NO -> Math.max(2.4f, read); case INFO -> Math.max(3.4f, read + .6f); case MONEY -> 3; }; }
        /** How long it's still worth saying. */
        private float keeps() { return switch (kind) { case CRITICAL -> 120; case NO -> 1.5f; case INFO -> 30; case MONEY -> 12; }; }
    }
    private static final Comparator<Note> ORDER = Comparator.comparing(Note::kind).thenComparingDouble(Note::at);

    private final Rpg g;
    public final Deque<Note> queue = new ArrayDeque<>();
    public final List<String> journal = new ArrayList<>();
    /** The last money event (signed amount and account), shown by the cash readout a few seconds. */
    public String lastMoney = "";
    public double lastMoneyAt = -99;

    public Notices(Rpg g) { this.g = g; }

    public void money(String text) { lastMoney = text; lastMoneyAt = g.time; push(Kind.MONEY, text, true); }
    public void post(String text) { push(Kind.INFO, text, true); }
    private Note emptyGun;
    public void outOfRounds(String ammo) {
        String message = "Out of rounds: " + ammo;
        if (emptyGun != null && !emptyGun.text().equals(message)) queue.remove(emptyGun);
        emptyGun = push(Kind.INFO, message, true);
    }
    /** A notice with its own sound in place of the notification sound (a step of a task reached). */
    public void post(String text, String sound) {
        if (g.sfx != null && g.sfx.has("ui." + sound)) { g.sfx.ui(sound, 0.55f); soundAt = g.time; }
        push(Kind.INFO, text, true);
    }
    private Note sceneWarning;
    public void clearSceneWarning() {
        if (sceneWarning != null) queue.remove(sceneWarning);
        sceneWarning = null;
    }
    public void sceneWarning(String text) {
        clearSceneWarning();
        sceneWarning = push(Kind.CRITICAL, text, true);
    }
    public void critical(String text) { push(Kind.CRITICAL, text, true); }
    /** You tried, you can't, here's why. Only ever the latest one. */
    public void refuse(String text) { if (text != null && !text.isBlank()) push(Kind.NO, text, true); }
    /** The same, already in the log. */
    public void warned(String text) { if (text != null && !text.isBlank()) push(Kind.NO, text, false); }
    /** A line kept in the journal only (no pop-up). */
    public void journal(String text) { journal.add(g.state.clockText() + "  " + text); trim(); }

    private Note push(Kind k, String text, boolean log) {
        text = tidy(text);
        if (log) g.chat.add(text, k == Kind.CRITICAL || k == Kind.NO ? Chat.Kind.WARN : Chat.Kind.GAME);
        for (Note o : queue) if (o.kind == k && o.text.equals(text)) { if (k != Kind.NO) o.times++; o.left = o.life(); chime(k); return o; }
        if (k == Kind.NO) queue.removeIf(o -> o.kind == Kind.NO);
        Note n = new Note(k, text, g.time);
        queue.addLast(n);
        if (k != Kind.NO) journal(text);
        chime(k);
        return n;
    }
    /** One sentence doesn't need its full stop. */
    static String tidy(String s) { s = s.strip(); return s.endsWith(".") && !s.endsWith("..") && s.indexOf(". ") < 0 ? s.substring(0, s.length() - 1) : s; }
    // whatever pops up is heard once; money has its own pickup sound, and a task step has already played one
    private void chime(Kind k) {
        if (g.sfx == null || k == Kind.MONEY || g.time - soundAt <= 0.25) return;
        soundAt = g.time;
        if (k == Kind.NO) g.sfx.ui("fail", 0.4f); else g.sfx.ui("game_notification", k == Kind.CRITICAL ? 0.55f : 0.45f);
    }
    private double soundAt = -9;
    private void trim() { while (journal.size() > 300) journal.remove(0); }

    /** On screen now, top to bottom. */
    public List<Note> showing() { var l = new ArrayList<Note>(); for (Note n : queue) if (n.up) l.add(n); l.sort(ORDER); return l; }
    /** Nothing's read through a phone or an open bag. */
    private boolean seen() { var h = g.ui; return h == null || h.scene == rpg.ui.Hud.Scene.WORLD && h.win != rpg.ui.Hud.Win.SCREEN && g.player.alive && g.reviewCam == null; }

    public void update(float dt) {
        if (!seen()) { queue.removeIf(n -> n.kind == Kind.NO); return; }
        int waiting = 0; for (Note n : queue) if (!n.up) waiting++;
        float pace = waiting > 2 ? 1.6f : 1;
        for (Note n : queue) if (n.up) n.left -= dt * (n == sceneWarning ? 1 : pace);
        queue.removeIf(n -> n.up ? n.left <= 0 : g.time - n.at > n.keeps());
        var line = new ArrayList<>(queue); line.sort(ORDER);
        int up = 0; for (Note n : line) if (n.up) up++;
        for (Note n : line) {
            if (n.up) continue;
            if (up >= ROOM) {
                // something worse is waiting: the least of what's up steps back and gets its turn later
                Note least = null; for (Note o : line) if (o.up) least = o;
                if (least == null || least.kind.compareTo(n.kind) <= 0 || n.kind.compareTo(Kind.NO) > 0) break;
                least.up = false; least.show = 0; least.y = Float.NaN; least.left = Math.max(least.left, 1.6f); up--;
            }
            n.up = true; up++;
        }
    }

    public Map<String, Object> save() { Map<String, Object> m = new LinkedHashMap<>(); m.put("journal", new ArrayList<>(journal)); return m; }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) { journal.clear(); for (Object o : (List<Object>) m.getOrDefault("journal", List.of())) journal.add(String.valueOf(o)); queue.clear(); }
}
