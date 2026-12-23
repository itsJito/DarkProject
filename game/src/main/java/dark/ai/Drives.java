package dark.ai;

import java.util.HashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * What somebody's short of when nobody's making them do anything: a bit of fun, a bit of company, or some bloody peace
 * and quiet. It picks where their spare time goes. Somebody starved of a laugh heads for the court, somebody lonely goes
 * where the people are, and somebody who's just watched a man get shot stays well away from where it happened.
 */
public final class Drives {
    /** Fun wanted: a tenth more every two hours without any, and what a proper go at something takes off it. */
    static final float FUN_PER_HOUR = .05f, FUN_DONE = .35f;
    /** Nobody goes home over nothing: how rattled it takes. */
    static final float HAD_ENOUGH = .15f;
    /** How long a place stays bad news (s), and how far round it (m). */
    static final double BAD_PLACE = 600, BAD_REACH = 45;

    static final class Want { float fun; double at; float badX = Float.NaN, badZ; double badAt = -9999; }

    private final Rpg g;
    private final Map<Long, Want> wants = new HashMap<>();
    /** For the checks. */
    public long outings;

    Drives(Rpg g) { this.g = g; }

    public void forget() { wants.clear(); }

    private Want want(Npc n) {
        Want w = wants.computeIfAbsent(n.id, id -> { Want fresh = new Want(); fresh.fun = Math.floorMod(id * 31, 10) / 20f; fresh.at = g.state.minutes; return fresh; });
        double passed = g.state.minutes - w.at;
        if (passed > 0) w.fun = Math.min(1, w.fun + (float) (passed / 60) * FUN_PER_HOUR);
        w.at = g.state.minutes;
        return w;
    }
    public float fun(Npc n) { return want(n).fun; }
    /** Did something for its own sake. */
    public void enjoyed(Npc n) { Want w = want(n); w.fun = Math.max(0, w.fun - FUN_DONE); outings++; }
    /** Something went badly wrong here in front of them. */
    public void badPlace(Npc n, float x, float z) { Want w = want(n); w.badX = x; w.badZ = z; w.badAt = g.time; }
    public boolean avoids(Npc n, float x, float z) {
        Want w = wants.get(n.id);
        return w != null && g.time >= w.badAt && g.time - w.badAt < BAD_PLACE && Math.hypot(w.badX - x, w.badZ - z) < BAD_REACH;
    }

    /** How good a place looks to them now. {@code active}: there's something to do there. {@code people}: who's about. */
    static float appeal(float fun, float social, float stress, boolean active, int people, float distance, boolean avoid) {
        float crowd = Math.min(4, people) / 4f;
        return (active ? .6f : .2f) * fun + .5f * social * crowd - .8f * stress * crowd - distance / 700 - (avoid ? 2 : 0);
    }

    /** The place that suits them best, bar the one they're sick of ({@code not}, -1 for none). */
    int spot(Npc n, String[] spots, int not, int day) {
        int best = -1; float most = -Float.MAX_VALUE;
        float stress = g.city.life.motives.stress(n);
        for (int i = 0; i < spots.length; i++) {
            if (i == not) continue;
            String[] s = spots[i].split(":");
            var place = dark.world.DevCity.placeOrNull(s[0]);
            if (place == null || !place.has(s[1])) continue;
            float[] at = place.point(s[1]);
            int people = 0;
            for (Npc o : g.npcs) if (o != n && o.alive && o.routine != null && Math.hypot(o.x - at[0], o.z - at[2]) < 12) people++;
            float score = appeal(fun(n), n.social, stress, s[0].startsWith("court") || s[0].startsWith("park"), people,
                    (float) Math.hypot(n.x - at[0], n.z - at[2]), avoids(n, at[0], at[2]))
                    + .45f * (float) g.roll(n.id * 31 + day, i * 17L + n.routine.beats);   // people aren't spreadsheets
            if (score > most) { most = score; best = i; }
        }
        return best;
    }
}
