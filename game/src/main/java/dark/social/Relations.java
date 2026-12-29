package dark.social;

import dark.City;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * Relationships: persistent and directional - how one resident regards another, not a shared number. Talk,
 * favours, gifts, shared time and kept promises raise it; insults, conflict and wrongdoing a resident saw or heard lower
 * it. Acquaintance, friendship and rivalry follow from it; romance and cohabitation need both sides willing - the NPC's
 * own regard and their personality decide, never ownership. A resident's regard colours what they will do for the player.
 */
public final class Relations {
    public enum Kind { STRANGER, ACQUAINTANCE, FRIEND, CLOSE_FRIEND, PARTNER, DISLIKED, RIVAL, ENEMY }

    private final Rpg g;
    private final City city;
    /** from -> to -> regard in [-1, 1]. */
    private final Map<Long, Map<Long, Float>> regard = new LinkedHashMap<>();
    /** Mutual romance (both ids, the lower first). */
    public final List<long[]> partners = new ArrayList<>();
    private final Map<Long, Double> talkedAt = new LinkedHashMap<>(), giftAt = new LinkedHashMap<>();
    public final List<String> log = new ArrayList<>();

    public Relations(Rpg g, City city) { this.g = g; this.city = city; }

    public float of(long from, long to) { Map<Long, Float> m = regard.get(from); return m == null ? 0 : m.getOrDefault(to, 0f); }
    /**
     * Pairs who have dealt with each other directly (a greeting, a favour, wages, a delivery, a threat): "a:b" with a < b.
     * Regard coloured only by what someone has heard (a crime known of) is not a dealing.
     */
    private final java.util.Set<String> dealt = new java.util.LinkedHashSet<>();
    public boolean dealtWith(long a, long b) { return dealt.contains(Math.min(a, b) + ":" + Math.max(a, b)); }
    public void nudge(long from, long to, float d, String why) {
        if (from == to) return;
        boolean direct = why == null || !why.startsWith("knows of your");
        // being nice while you're on something. Works better on some of it than you'd like
        if (direct && d > 0 && g.actor(to) instanceof rpg.actor.Actor who) d *= who.drug(dark.life.Habits.Stat.SOCIAL);
        if (direct) dealt.add(Math.min(from, to) + ":" + Math.max(from, to));
        // a first-hand wrong to someone is a grievance they hold; hearsay alone is not
        if (direct && d < 0 && to == city.me && city.adversaries != null) city.adversaries.grievance(from, why, d);
        // Simon: they hold it against each other too, not only against you
        if (direct && d <= -.25f && to != city.me && from != city.me && city.adversaries != null && why != null) city.adversaries.feuds.wrong(from, to, Adversaries.tag(why), Adversaries.about(why), 15);
        float v = Math.max(-1, Math.min(1, of(from, to) + d));
        regard.computeIfAbsent(from, k -> new LinkedHashMap<>()).put(to, v);
        if (Math.abs(d) >= 0.05f) { log.add(g.state.clockText() + " " + g.nameOf(from) + " -> " + g.nameOf(to) + String.format(" %+.2f (%s)", d, why)); if (log.size() > 200) log.remove(0); }
    }
    public Kind kind(long npc) {
        if (partner(npc)) return Kind.PARTNER;
        float v = of(npc, city.me);
        // the negative labels: Disliked at -10, Rival at -25, Enemy at -60 (regard here runs -1..1)
        return v <= Adversaries.ENEMY ? Kind.ENEMY : v <= Adversaries.RIVAL ? Kind.RIVAL : v <= Adversaries.DISLIKED ? Kind.DISLIKED : v >= 0.75f ? Kind.CLOSE_FRIEND : v >= 0.45f ? Kind.FRIEND : v >= 0.1f ? Kind.ACQUAINTANCE : Kind.STRANGER;
    }
    public boolean partner(long npc) { for (long[] p : partners) if (p[0] == Math.min(npc, city.me) && p[1] == Math.max(npc, city.me)) return true; return false; }

    // ------------------------------------------------------------------ what the player can do
    static String trait(Npc n) { return n.routine == null ? "" : n.routine.trait; }

    public String chat(Npc n) {
        double last = talkedAt.getOrDefault(n.id, -1e9);
        if (g.time - last < 45) return n.name + " has said all they want to for now.";
        talkedAt.put(n.id, g.time);
        float d = trait(n).equals("lonely") || trait(n).equals("talkative") || trait(n).equals("nosy") ? 0.12f : trait(n).equals("gruff") || trait(n).equals("wary") ? 0.04f : 0.08f;
        if (city.profile.tierIndex() >= 3 && knowsCriminal(n)) d -= 0.06f;
        nudge(n.id, city.me, d, "a chat");
        nudge(city.me, n.id, 0.05f, "a chat");
        return null;
    }
    public String compliment(Npc n) {
        float d = trait(n).equals("proud") || trait(n).equals("stylish") || trait(n).equals("romantic") ? 0.1f : 0.05f;
        nudge(n.id, city.me, d, "a compliment");
        return null;
    }
    /** A gift handed over (an item from the pack - flowers are best): regard rises with its worth. */
    public String gift(Npc n, rpg.item.ItemDef d) {
        if (!g.player.has(d, 1)) return "You don't have that.";
        if (g.time - giftAt.getOrDefault(n.id, -1e9) < 120) return n.name + " has had a gift from you recently.";
        g.player.takeItems(d, 1).forEach(s -> { s.owner = n.id; if (!n.store(s)) g.state.burn(s.def, s.amount); });
        giftAt.put(n.id, g.time);
        float v = d == dark.item.CityItems.FLOWERS ? (trait(n).equals("romantic") ? 0.3f : 0.18f) : Math.min(0.15f, 0.02f + d.value / 300f);
        nudge(n.id, city.me, v, "a gift (" + d.name + ")");
        g.ai.say(n, d == dark.item.CityItems.FLOWERS ? "For me? That's lovely." : "Oh - thank you.");
        return null;
    }
    /** A romance needs both: the player asks; the NPC agrees only if they regard the player highly and are open to it. */
    public String askOut(Npc n) {
        if (partner(n.id)) return "You're already together.";
        if (!partners.isEmpty()) return "You're already with someone.";
        float v = of(n.id, city.me);
        boolean open = !trait(n).equals("by-the-book") && !trait(n).equals("gruff") && !city.roles.role(n.id).syndicate();
        if (!open || v < 0.6f) { nudge(n.id, city.me, -0.04f, "an awkward moment"); return n.name + (v < 0.6f ? " smiles but says they don't know you well enough." : " isn't interested."); }
        partners.add(new long[]{Math.min(n.id, city.me), Math.max(n.id, city.me)});
        nudge(n.id, city.me, 0.1f, "said yes");
        g.state.commit("Romance", city.me, n.id, dark.world.DevCity.CITY, 0, "mutual");
        return null;
    }
    public boolean willingRoommate(Npc n) { return partner(n.id) || of(n.id, city.me) >= 0.6f; }
    public boolean willingRecruit(Npc n) { return of(n.id, city.me) >= 0.4f || trait(n).equals("restless") && of(n.id, city.me) >= 0.2f; }
    /** Why a helper turns an order down (ability, schedule, loyalty), or null when they take it on. */
    public String declines(Npc h, String order) {
        if (of(h.id, city.me) < 0.2f) return "they don't owe you that much";
        if (h.routine != null && h.routine.bedtime(g.state.hourOfDay()) && !order.equals("follow")) return "it's the middle of the night";
        if (h.hp < h.maxHp() * 0.4f) return "they're hurt";
        return null;
    }
    boolean knowsCriminal(Npc n) { for (var m : n.memories) if (m.subject == city.me && m.crime() && m.confidence >= 0.45f) return true; return false; }

    public void update(float dt) {
        if ((g.state.tick & 63) != 0) return;
        int count = 0;
        for (Npc n : g.npcs) for (var m : n.memories) if (m.subject == city.me && m.crime()) {
            count++;
            String key = n.id + ":" + m.eventId;
            // done to them, it is their own grievance; done to someone else, it is what they know of the player
            if (counted.add(key)) nudge(n.id, city.me, m.kind.equals("MURDER") ? -0.6f : m.kind.equals("ASSAULT") ? -0.35f : -0.15f,
                    m.victim == n.id ? (m.kind.equals("THEFT") ? "robbed them" : "hurt them (" + m.kind.toLowerCase() + ")") : "knows of your " + m.kind.toLowerCase());
        }
    }
    private final java.util.Set<String> counted = new java.util.LinkedHashSet<>();

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> r = new ArrayList<>();
        regard.forEach((from, to) -> to.forEach((t, v) -> r.add(List.of(from, t, (double) v))));
        m.put("regard", r);
        List<Object> p = new ArrayList<>(); for (long[] x : partners) p.add(List.of(x[0], x[1]));
        m.put("partners", p);
        m.put("counted", new ArrayList<>(counted));
        m.put("dealt", new ArrayList<>(dealt));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        regard.clear(); partners.clear(); counted.clear(); dealt.clear();
        for (Object o : (List<Object>) m.getOrDefault("regard", List.of())) { List<Object> l = (List<Object>) o; regard.computeIfAbsent(((Number) l.get(0)).longValue(), k -> new LinkedHashMap<>()).put(((Number) l.get(1)).longValue(), ((Number) l.get(2)).floatValue()); }
        for (Object o : (List<Object>) m.getOrDefault("partners", List.of())) { List<Object> l = (List<Object>) o; partners.add(new long[]{((Number) l.get(0)).longValue(), ((Number) l.get(1)).longValue()}); }
        for (Object o : (List<Object>) m.getOrDefault("counted", List.of())) counted.add(String.valueOf(o));
        if (m.containsKey("dealt")) for (Object o : (List<Object>) m.get("dealt")) dealt.add(String.valueOf(o));
        // an older save kept no dealings: any regard there was is taken as one (nobody is released by loading)
        else regard.forEach((from, to) -> to.forEach((t, v) -> { if (v != 0) dealt.add(Math.min(from, t) + ":" + Math.max(from, t)); }));
    }
}
