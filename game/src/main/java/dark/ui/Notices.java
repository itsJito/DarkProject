package dark.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Chat;
import rpg.Rpg;

/**
 * One event notification queue and the journal behind it (GDD 13.1): wages, purchases, rank, lease, case, needs and new
 * opportunities each show briefly in the queue (critical ones first) and are kept in the phone's journal history.
 */
public final class Notices {
    public enum Kind { MONEY, INFO, CRITICAL }
    public record Note(Kind kind, String text, double at) {}

    private final Rpg g;
    public final Deque<Note> queue = new ArrayDeque<>();
    public final List<String> journal = new ArrayList<>();
    /** The last money event (signed amount and account), shown by the cash readout a few seconds. */
    public String lastMoney = "";
    public double lastMoneyAt = -99;

    public Notices(Rpg g) { this.g = g; }

    public void money(String text) { lastMoney = text; lastMoneyAt = g.time; push(Kind.MONEY, text); }
    public void post(String text) { push(Kind.INFO, text); }
    /** A notice with its own sound in place of the notification sound (a step of a task reached). */
    public void post(String text, String sound) {
        if (g.sfx != null && g.sfx.has("ui." + sound)) { g.sfx.ui(sound, 0.55f); soundAt = g.time; }
        push(Kind.INFO, text);
    }
    private Note sceneWarning;
    public void clearSceneWarning() {
        if (sceneWarning != null) queue.remove(sceneWarning);
        sceneWarning = null;
    }
    public void sceneWarning(String text) {
        clearSceneWarning();
        critical(text);
        sceneWarning = queue.peekFirst();
    }
    public void critical(String text) { push(Kind.CRITICAL, text); }
    /** A line kept in the journal only (no pop-up). */
    public void journal(String text) { journal.add(g.state.clockText() + "  " + text); trim(); }

    private void push(Kind k, String text) {
        Note n = new Note(k, text, g.time);
        if (k == Kind.CRITICAL) queue.addFirst(n); else queue.addLast(n);
        while (queue.size() > 6) queue.pollLast();
        journal.add(g.state.clockText() + "  " + text);
        trim();
        g.chat.add(text, k == Kind.CRITICAL ? Chat.Kind.WARN : Chat.Kind.GAME);
        // the pop-up's own sound: whatever the game shows the player is announced by the notification sound (money has its
        // pickup sound; a task step that asked for its own has already played it)
        if (g.sfx != null && g.time - soundAt > 0.25 && k != Kind.MONEY) { soundAt = g.time; g.sfx.ui("game_notification", k == Kind.CRITICAL ? 0.55f : 0.45f); }
    }
    private double soundAt = -9;
    private void trim() { while (journal.size() > 300) journal.remove(0); }

    /** The queue ages: each note shows about five seconds (critical ones eight). */
    public void update(float dt) {
        queue.removeIf(n -> g.time - n.at() > (n.kind() == Kind.CRITICAL ? 8 : 5));
    }

    public Map<String, Object> save() { Map<String, Object> m = new LinkedHashMap<>(); m.put("journal", new ArrayList<>(journal)); return m; }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) { journal.clear(); for (Object o : (List<Object>) m.getOrDefault("journal", List.of())) journal.add(String.valueOf(o)); queue.clear(); }
}
