package dark.social;

import dark.City;
import dark.Data;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;

/**
 * The Social Profile (GDD 7.1): how the player conducts themselves - Professional, Sleazy, Corrupt, Criminal - from a
 * persistent conduct score built of reason-coded events. It is not a criminal record and not reputation: an unwitnessed
 * act changes it without telling anyone, and it never justifies an arrest. Self-defence and proportionate force do not
 * count; attacks on innocents, finishing the downed, abuse of authority and rampages do. It improves slowly through
 * sustained clean conduct, never by payment.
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
    private final float recovery;
    /** Recent violent acts (for a rampage). */
    private final List<Double> violence = new ArrayList<>();

    public Profile(Rpg g, City city) {
        this.g = g; this.city = city;
        var m = Data.obj("profile");
        List<Object> tiers = Data.raw(m, "tiers");
        names = new String[tiers.size()]; thresholds = new float[tiers.size()];
        for (int i = 0; i < tiers.size(); i++) { List<?> t = (List<?>) tiers.get(i); names[i] = String.valueOf(t.get(0)); thresholds[i] = ((Number) t.get(1)).floatValue(); }
        Data.obj(m, "weights").forEach((k, v) -> weights.put(k, ((Number) v).floatValue()));
        recovery = (float) Data.num(m, "recoveryPerGameHour", 0.6);
    }

    public int tierIndex() { int t = 0; for (int i = 0; i < thresholds.length; i++) if (score >= thresholds[i]) t = i; return t; }
    public String tier() { return names[tierIndex()]; }
    public int tierIndexOf(String name) { for (int i = 0; i < names.length; i++) if (names[i].equalsIgnoreCase(name)) return i; return 0; }
    public String[] tiers() { return names; }

    /** An event of conduct: a weighted reason (from the fixture), or an explicit delta when the weight is not a table entry. */
    public void event(String reason, float delta, String detail) {
        float d = weights.containsKey(reason) && delta >= 0 ? weights.get(reason) : delta;
        if (d == 0) return;
        String before = tier();
        score = Math.max(-20, score + d);
        history.add(new Event(reason, d, g.state.minutes, detail));
        if (history.size() > 60) history.remove(0);
        g.state.commit("ConductEvent", city.me, 0, dark.world.DevCity.CITY, 0, reason + String.format(" %+.0f", d) + " (" + detail + ")");
        if (!before.equals(tier())) city.notices.post("Your Social Profile is now " + tier() + ".");
    }

    /** A crime of the player's (from the law, witnessed or not): weighed if against an innocent; violence counted toward a rampage. */
    public void crime(String kind, boolean innocent, String detail) {
        if (!innocent) return;   // self-defence, an outlaw, someone who struck first: not unnecessary
        event(kind, 0, detail);
        if (kind.equals("ASSAULT") || kind.equals("ARMED_ASSAULT") || kind.equals("MURDER")) {
            violence.add(g.time);
            violence.removeIf(t -> g.time - t > 90);
            if (violence.size() >= 4) { event("RAMPAGE", 0, "indiscriminate violence"); violence.clear(); }
        }
    }

    /** Slow recovery through sustained conduct: a little each clean game hour, nothing while in custody or wanted. */
    public void update(float dt) {
        if (score <= 0 || g.law.inCustody(g.player) || !city.law.casesAgainst(city.me).isEmpty()) return;
        double lastBad = history.isEmpty() ? -1e9 : history.get(history.size() - 1).at();
        if (g.state.minutes - lastBad < 120) return;
        score = Math.max(0, score - (float) (recovery * dt * g.minuteRate() / 60.0));
    }

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("score", score);
        List<Object> h = new ArrayList<>(); for (Event e : history) h.add(List.of(e.reason(), (double) e.delta(), e.at(), e.detail()));
        m.put("history", h);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        score = (float) Data.num(m, "score", 0);
        history.clear();
        for (Object o : (List<Object>) m.getOrDefault("history", List.of())) { List<Object> l = (List<Object>) o; history.add(new Event((String) l.get(0), ((Number) l.get(1)).floatValue(), ((Number) l.get(2)).doubleValue(), (String) l.get(3))); }
    }
}
