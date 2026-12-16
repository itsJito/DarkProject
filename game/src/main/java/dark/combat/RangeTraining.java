package dark.combat;

import dark.City;
import dark.world.DevCity;
import java.util.LinkedHashMap;
import java.util.Map;
import rpg.Rpg;

/**
 * The Gunstore's range training (GDD 16.10, 17): the early in-world combat training opportunity, open to any resident.
 * Booked at the Gunstore's screen, it starts on the range's shooting line with a minute on the clock; rounds that strike
 * the range target count, scored by how near the centre they land. Ten hits before time runs out passes, and the first
 * pass unlocks Focus. The session ends early if the resident leaves the range. The best score is kept.
 */
public final class RangeTraining {
    public static final int HITS = 10, PRICE = 100;
    public static final float TIME = 60f;
    private final Rpg g;
    private final City city;
    public boolean active;
    public int hits, score, best, passes;
    public double endsAt;
    public String lastResult = "";

    public RangeTraining(Rpg g, City city) { this.g = g; this.city = city; }

    /** Books and starts a session: paid at the counter, a carried gun required. */
    public String start() {
        if (active) return "A session is already running.";
        if (city.loadout.carried().isEmpty()) return "Bring a gun of your own: buy one, or fetch one from your locker.";
        var s = city.stores.get("gunstore");
        if (s == null || !city.staffed(s)) return "Nobody is at the counter to run the range.";
        var out = city.money.retail(city.me, s.account, PRICE, "range training", city.ledger.newEvent());
        if (!out.ok()) return out.message();
        DevCity.Place r = DevCity.place("range");
        float[] line = r.point("line");
        g.teleport(g.player, line[0], DevCity.FLOOR, line[2]);
        if (g.controller != null) g.controller.snapTo((float) (Math.PI / 2));   // facing west, down the lane
        active = true; hits = 0; score = 0; endsAt = g.time + TIME;
        g.state.commit("RangeTrainingStarted", city.me, 0, DevCity.CITY, 0, "Gunstore Range");
        city.notices.post("Range training: " + HITS + " hits on the target in " + (int) TIME + " seconds. Draw your gun and fire.");
        return null;
    }

    /** A round struck the world here: a hit if it is the range target (Firearms tells every impact). */
    public void struck(int bx, int by, int bz, float x, float y, float z) {
        if (!active || g.vox.block(bx, by, bz) != rpg.world.Blocks.TARGET) return;
        DevCity.Place r = DevCity.place("range");
        if (!r.inside(bx, bz)) return;
        float[] c = r.point("target");
        float off = (float) Math.hypot(z - c[2], y - (DevCity.FLOOR + 1.2f));
        int points = off < 0.25f ? 10 : off < 0.5f ? 7 : off < 0.8f ? 4 : 2;
        hits++; score += points;
        city.notices.post("Hit " + hits + "/" + HITS + "  (+" + points + ")");
        if (hits >= HITS) finish(true);
    }

    public void update() {
        if (!active) return;
        DevCity.Place r = DevCity.place("range");
        if (g.time >= endsAt) finish(false);
        else if (!r.inside(g.player.x, g.player.z) || !g.player.alive) { active = false; lastResult = "Range training abandoned."; city.notices.post(lastResult); }
    }

    void finish(boolean passed) {
        active = false;
        best = Math.max(best, score);
        if (passed) {
            passes++;
            boolean first = !city.focus.unlocked;
            if (first) city.focus.unlock();
            lastResult = "Range training passed: score " + score + " (best " + best + ")." + (first ? " You've learned Focus." : "");
        } else lastResult = "Time's up: " + hits + "/" + HITS + " hits, score " + score + ". Book again at the counter.";
        city.notices.post(lastResult);
        g.state.commit("RangeTrainingEnded", city.me, 0, DevCity.CITY, 0, lastResult);
    }

    public float timeLeft() { return active ? (float) Math.max(0, endsAt - g.time) : 0; }

    public Map<String, Object> save() { Map<String, Object> m = new LinkedHashMap<>(); m.put("best", (double) best); m.put("passes", (double) passes); return m; }
    public void load(Map<String, Object> m) { if (m == null) return; best = ((Number) m.getOrDefault("best", 0.0)).intValue(); passes = ((Number) m.getOrDefault("passes", 0.0)).intValue(); }
}
