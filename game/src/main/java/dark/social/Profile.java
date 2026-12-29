package dark.social;

import dark.City;
import dark.Data;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;

/**
 * How you carry yourself, 0 to 100: Professional, Sleazy, Corrupt, Criminal. Nobody has to see it. It ain't a police record and it won't get you arrested.
 * David: five things put it up, one takes it down, a clean day with real work in it. Payin' a fine used to wash it, and so did abusin' the badge, 'cause somebody typed a minus.
 */
public final class Profile {
    public record Event(String reason, float delta, double at, String detail) {}

    private final Rpg g;
    private final City city;
    public float score;
    public final List<Event> history = new ArrayList<>();
    private final String[] names;
    private final float[] thresholds;
    private final Map<String, Float> weights = new LinkedHashMap<>();
    private final float cleanDay;
    /** What the last act against somebody already cost, so one act gets counted once, at its worst. */
    private final Map<Long, double[]> acts = new java.util.HashMap<>();
    private static final double ONE_ACT = 10;
    private long day = -1; private boolean worked, dirty;

    public Profile(Rpg g, City city) {
        this.g = g; this.city = city;
        var m = Data.obj("profile");
        List<Object> tiers = Data.raw(m, "tiers");
        names = new String[tiers.size()]; thresholds = new float[tiers.size()];
        for (int i = 0; i < tiers.size(); i++) { List<?> t = (List<?>) tiers.get(i); names[i] = String.valueOf(t.get(0)); thresholds[i] = ((Number) t.get(1)).floatValue(); }
        Data.obj(m, "weights").forEach((k, v) -> weights.put(k, ((Number) v).floatValue()));
        cleanDay = (float) Data.num(m, "cleanDay", 2);
    }

    public int tierIndex() { int t = 0; for (int i = 0; i < thresholds.length; i++) if (score >= thresholds[i]) t = i; return t; }
    public String tier() { return names[tierIndex()]; }
    public int tierIndexOf(String name) { for (int i = 0; i < names.length; i++) if (names[i].equalsIgnoreCase(name)) return i; return 0; }
    public String[] tiers() { return names; }

    /** Something you did. No price on it, it don't count. */
    public void event(String reason, long victim, String detail) {
        float d = weights.getOrDefault(reason, 0f); if (d <= 0) return; double[] was = victim == 0 ? null : acts.get(victim);
        if (was != null && g.time >= was[1] && g.time - was[1] < ONE_ACT) { float more = d - (float) was[0]; was[1] = g.time; if (more <= 0) return; was[0] = d; d = more; } else if (victim != 0) acts.put(victim, new double[]{d, g.time});
        dirty = true; put(reason, d, detail);
    }
    private void put(String reason, float d, String detail) {
        String before = tier(); score = Math.clamp(score + d, 0, 100); history.add(new Event(reason, d, g.state.minutes, detail)); if (history.size() > 60) history.remove(0);
        g.state.commit("ConductEvent", city.me, 0, dark.world.DevCity.CITY, 0, reason + String.format(" %+.0f", d) + " (" + detail + ")");
        if (!before.equals(tier())) city.notices.post("Profile: " + tier());
    }
    /** Off the law's desk, seen or not. Defendin' yourself is free. Hittin' somebody who can't hit back costs double. */
    public void crime(String kind, boolean innocent, long victim, String detail) {
        if (!innocent) return; boolean blow = kind.equals("ASSAULT") || kind.equals("ARMED_ASSAULT");
        event(blow && g.actor(victim) instanceof rpg.ai.Npc n && (n.restraint != 0 || n.asleep() || n.kneeling || g.time < n.unconsciousUntil || city.recovery.isDowned(n)) ? "HELPLESS" : kind, victim, detail);
    }
    /** Honest work, finished. */
    public void worked() { worked = true; }

    /** Midnight's when it adds up. */
    public void update(float dt) {
        long now = (long) Math.floor(g.state.minutes / 1440); if (day < 0 || now < day) day = now; if (now == day) return;
        if (worked && !dirty && score > 0) put("CLEAN_DAY", -Math.min(cleanDay, score), "a day's honest work"); day = now; worked = dirty = false;
    }
    /** What it was, in words you'd put on a phone. */
    public static String word(String reason) {
        return switch (reason) { case "THEFT", "ROBBERY" -> "Stealing"; case "ASSAULT", "ARMED_ASSAULT" -> "Hurt somebody"; case "ABUSE_OF_AUTHORITY" -> "Abused the badge"; case "HELPLESS" -> "Hurt somebody helpless"; case "MURDER" -> "Killed somebody"; case "CLEAN_DAY" -> "Clean day"; default -> reason; };
    }

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("score", score); m.put("day", day); m.put("worked", worked); m.put("dirty", dirty);
        List<Object> h = new ArrayList<>(); for (Event e : history) h.add(List.of(e.reason(), (double) e.delta(), e.at(), e.detail()));
        m.put("history", h);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        score = (float) Data.num(m, "score", 0); day = (long) Data.num(m, "day", -1); worked = Boolean.TRUE.equals(m.get("worked")); dirty = Boolean.TRUE.equals(m.get("dirty")); acts.clear();
        history.clear();
        for (Object o : (List<Object>) m.getOrDefault("history", List.of())) { List<Object> l = (List<Object>) o; history.add(new Event((String) l.get(0), ((Number) l.get(1)).floatValue(), ((Number) l.get(2)).doubleValue(), (String) l.get(3))); }
    }
}
