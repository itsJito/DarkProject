package dark.econ;

import dark.Data;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import rpg.ai.Npc;

/**
 * One deal being argued over (GDD 4.8.4). What they'd really settle for is worked out from the day's price and who they are,
 * once, and stays in here. Same deal, same answers, however often it's opened. Nothing moves till Market.close.
 */
public final class Haggle {
    public enum Move { COUNTER("Offer"), QUANTITY("Amount"), PITCH("Quality"), SWEETEN("Sweeten"), BUNDLE("Add"), FIRM("Hold firm"), STANDARD("Accept"), TAKE("Take"), WALK("Walk away"); public final String label; Move(String l) { label = l; } }
    public enum Reaction { ACCEPT, COUNTER, WAVER, OFFENDED, WALK }
    public enum Band { EAGER, COMFORTABLE, STRETCHING, INSULTED }
    public record Line(String commodity, String name, int units, String measure, String grade) {}
    public record Choice(Move move, String label, String why, List<Integer> args, List<String> argNames) { public boolean open() { return why == null; } }
    public record Round(Move move, int arg, Reaction reaction, Band band, int tell) {}
    public record View(Npc npc, String who, boolean buying, boolean phone, List<Line> lines, long standard, long counter, long ask, int patience, int patienceMax, int interest, int trust, Band band, String sweetener, boolean over, long agreed) {}
    static final class Part { final String commodity; int units; Part(String c, int n) { commodity = c; units = n; } }

    /** Chris: Hoodie, every number that's a matter of taste is in drugs.json under "haggle". Argue with that. */
    static int rule(String key, int or) { return (int) Data.lng(Drug.rules(), key, or); }

    private final Market market; final Market.Dealer dealer; final long seed; final int day;
    final boolean buying, phone, bold;
    final List<Part> parts = new ArrayList<>();
    private final List<Round> rounds = new ArrayList<>();
    /** Percent in the player's favour, whichever way the goods are going. What they'd give, before anything he says moves it. */
    private final int gives; private final double jitter;
    /** What they had on them when it started. They can want it all they like. */
    private final long budget;
    private final int patienceMax;
    private int patience, interest = 50, counter, ask = NONE, resized;
    private boolean pitched, bundled;
    /** 0 nothing, 1 a free one, 2 something off next time. */
    int sweet;
    long standard, agreed;
    boolean over, closed;
    private static final int NONE = Integer.MIN_VALUE;

    Haggle(Market market, Market.Dealer dealer, String commodity, int units, boolean buying, boolean phone, int day, long seed, float regard, int leans, long budget) {
        this.market = market; this.dealer = dealer; this.buying = buying; this.phone = phone; this.day = day; this.seed = seed; this.budget = budget;
        parts.add(new Part(commodity, units));
        int least = rule("patienceMin", 3), most = rule("patienceMax", 6), low = rule("givesMin", 6), high = rule("givesMax", 20);
        patienceMax = patience = phone ? rule("patiencePhone", 2) : least + (int) (roll(1) * (most - least + 1));
        bold = roll(2) < .5;
        gives = (int) Math.round(low + roll(3) * (high - low) + Math.clamp(regard, -1, 1) * rule("givesTrust", 8)) + leans;
        jitter = (roll(4) * 2 - 1) * rule("jitter", 3);
        price();
    }
    private double roll(int salt) {
        long h = seed ^ salt * 0x9E3779B97F4A7C15L; h ^= h >>> 33; h *= 0xFF51AFD7ED558CCDL; h ^= h >>> 33; h *= 0xC4CEB9FE1A85EC53L; h ^= h >>> 33;
        return (h >>> 11) / (double) (1L << 53);
    }
    /** The ordinary price of what's on the table. Fixed when it's put there, not when it's paid. */
    void price() { standard = market.standard(this); }

    // ------------------------------------------------------------------ what they think
    private int most() { return buying ? rule("buyMax", 35) : rule("sellMax", 40); }
    /** How far they'd go right now. Private, and it stays private: no getter, no log line, no "just for the panel". */
    private double limit() {
        int bulk = 0; for (Part p : parts) bulk = Math.max(bulk, Drug.of(market.commodities.get(p.commodity).def()).tier(p.units) - 1);
        double g = gives + jitter + bulk * rule("givesBulk", 2) + (interest - 50) * .1 + (pitched ? rule("givesPitch", 5) : 0) + (sweet > 0 ? rule("givesSweet", 4) : 0);
        if (!buying) g = Math.min(g, budget * 100.0 / standard - 100);
        return Math.clamp(g, 0, most());
    }
    private Band band(int x) { double room = limit() - x; return room >= rule("eager", 8) ? Band.EAGER : room >= 0 ? Band.COMFORTABLE : room >= -rule("insult", 14) ? Band.STRETCHING : Band.INSULTED; }
    private long dollars(int x) {
        double p = standard * (buying ? 100 - x : 100 + x) / 100.0;
        // the edges round inwards, so it's never a dollar past what's allowed
        long d = Math.round(p); return buying ? Math.max(d, (long) Math.ceil(standard * (100 - most()) / 100.0)) : Math.min(d, (long) Math.floor(standard * (100 + most()) / 100.0));
    }

    // ------------------------------------------------------------------ the panel's side of it
    public View view() {
        List<Line> l = new ArrayList<>();
        for (Part p : parts) { var c = market.commodities.get(p.commodity); l.add(new Line(p.commodity, c.name(), p.units, Drug.of(c.def()).measure(p.units), market.gradeOf(this, p))); }
        Npc n = market.npc(dealer); int trust = n == null ? 50 : Math.clamp(Math.round(50 + 50 * market.regard(dealer)), 0, 100);
        return new View(n, dealer.name, buying, phone, List.copyOf(l), standard, dollars(counter), ask == NONE ? 0 : dollars(ask), patience, patienceMax, interest, trust,
                rounds.isEmpty() ? null : rounds.getLast().band(), sweet == 1 ? "Free unit" : sweet == 2 ? rule("tokenPercent", 5) + "% off next time" : null, over, agreed);
    }
    public List<Round> rounds() { return List.copyOf(rounds); }
    /** Null: still on. Otherwise why it isn't. */
    public String interrupted() { return over ? null : market.interrupted(this); }

    public List<Choice> moves() {
        List<Choice> l = new ArrayList<>(); String done = over ? "Done" : null;
        List<Integer> steps = new ArrayList<>(); List<String> says = new ArrayList<>(); int step = rule("step", 5);
        for (int x = step; x <= most(); x += step) if (x > counter) { steps.add(buying ? -x : x); says.add((buying ? "-" : "+") + x + "%  $" + dollars(x)); }
        l.add(new Choice(Move.COUNTER, Move.COUNTER.label, done != null ? done : steps.isEmpty() ? "That's the limit" : null, steps, says));
        List<Integer> sizes = new ArrayList<>(); List<String> sized = new ArrayList<>(); Part first = parts.getFirst(); int room = market.available(this, first.commodity) - (sweet == 1 ? 1 : 0); Drug drug = Drug.of(market.commodities.get(first.commodity).def());
        for (int n : new int[]{1, 2, 3, 5, 10, 20, 40}) if (n != first.units && n <= room) { sizes.add(n); sized.add(drug.measure(n)); }
        l.add(new Choice(Move.QUANTITY, Move.QUANTITY.label, done != null ? done : resized >= 2 ? "Make your mind up" : sizes.isEmpty() ? "That's all there is" : null, sizes, sized));
        if (!phone) {
            l.add(new Choice(Move.PITCH, Move.PITCH.label, done != null ? done : pitched ? "Already said" : market.pitch(this), List.of(), List.of()));
            List<Integer> gifts = new ArrayList<>(); List<String> named = new ArrayList<>(); if (!buying && market.available(this, first.commodity) > first.units) { gifts.add(1); named.add("Free unit"); } gifts.add(2); named.add(rule("tokenPercent", 5) + "% off next time");
            l.add(new Choice(Move.SWEETEN, Move.SWEETEN.label, done != null ? done : sweet > 0 ? "One's enough" : null, gifts, named));
            List<Integer> also = new ArrayList<>(); List<String> what = new ArrayList<>(); for (int i = 0; i < dealer.catalog.size(); i++) { String id = dealer.catalog.get(i); if (!id.equals(first.commodity) && market.available(this, id) > 0) { also.add(i); what.add(market.commodities.get(id).name()); } }
            l.add(new Choice(Move.BUNDLE, Move.BUNDLE.label, done != null ? done : bundled ? "Already did" : also.isEmpty() ? "Nothing to add" : null, also, what));
            l.add(new Choice(Move.FIRM, Move.FIRM.label, done != null ? done : ask == NONE ? "Offer first" : null, List.of(), List.of()));
        }
        l.add(new Choice(Move.STANDARD, Move.STANDARD.label, done, List.of(), List.of("$" + standard)));
        l.add(new Choice(Move.TAKE, Move.TAKE.label, done != null ? done : counter <= 0 ? "No offer yet" : null, List.of(), List.of("$" + dollars(counter))));
        l.add(new Choice(Move.WALK, Move.WALK.label, done, List.of(), List.of()));
        return l;
    }
    /** What the player does, and what they say to it. Null: he can't do that. */
    public Round make(Move move, int arg) {
        Choice c = null; for (Choice x : moves()) if (x.move() == move) c = x;
        if (c == null || !c.open() || interrupted() != null || !c.args().isEmpty() && !c.args().contains(arg)) return null;
        switch (move) {
            case STANDARD -> { return deal(move, arg, 0); }
            case TAKE -> { return deal(move, arg, counter); }
            case WALK -> { over = true; market.walked(this, true); return say(move, arg, Reaction.WALK, ask == NONE ? 0 : ask); }
            case COUNTER -> { ask = Math.abs(arg); if (ask <= limit()) return deal(move, arg, ask); return no(move, arg, band(ask) == Band.INSULTED); }
            // saying it again louder. Works on some people
            case FIRM -> { interest = Math.clamp(interest + (bold ? 10 : -10), 0, 100); if (ask <= limit()) return deal(move, arg, ask); return no(move, arg, false); }
            case QUANTITY -> { parts.getFirst().units = arg; resized++; price(); }
            case PITCH -> pitched = true;
            case SWEETEN -> { sweet = arg; interest = Math.min(100, interest + 10); }
            case BUNDLE -> { bundled = true; interest = Math.min(100, interest + 5); parts.add(new Part(dealer.catalog.get(arg), 1)); price(); }
        }
        // that changed what's on the table, not the price he wants. They think about it, they don't jump on it
        return say(move, arg, Reaction.WAVER, ask == NONE ? counter : ask);
    }
    private Round deal(Move move, int arg, int x) { over = true; agreed = dollars(x); return say(move, arg, Reaction.ACCEPT, x); }
    private Round no(Move move, int arg, boolean insulted) {
        patience -= insulted ? 2 : 1; if (insulted) interest = Math.max(0, interest - 15);
        if (patience <= 0) { patience = 0; over = true; market.walked(this, false); return say(move, arg, Reaction.WALK, ask); }
        if (insulted) return say(move, arg, Reaction.OFFENDED, ask);
        // some of the way towards him, never past what they'd really do and never backwards
        int to = (int) Math.floor(Math.min(limit(), counter + Math.max(1, (Math.min(ask, limit()) - counter) * (.3 + .3 * roll(20 + rounds.size())))));
        if (to <= counter || move == Move.FIRM && !bold) return say(move, arg, Reaction.WAVER, ask);
        counter = to; return say(move, arg, Reaction.COUNTER, ask);
    }
    /** Off his face he reads theirs wrong, one step up or down. Once, when it's said, so looking twice doesn't help him. */
    private Band seen(Band b) { double off = roll(200 + rounds.size()) - market.misreads(); if (off >= 0) return b; int to = b.ordinal() + (roll(300 + rounds.size()) < .5 ? -1 : 1), top = Band.values().length - 1; return Band.values()[to < 0 ? 1 : to > top ? top - 1 : to]; }
    private Round say(Move move, int arg, Reaction r, int x) { Round o = new Round(move, arg, r, phone ? null : seen(band(x)), (int) (roll(100 + rounds.size()) * 1_000_000)); rounds.add(o); return o; }

    // ------------------------------------------------------------------ kept
    Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>(); List<Object> ps = new ArrayList<>(), rs = new ArrayList<>();
        for (Part p : parts) ps.add(List.of(p.commodity, p.units));
        for (Round r : rounds) rs.add(List.of(r.move.name(), r.arg, r.reaction.name(), r.band == null ? "" : r.band.name(), r.tell));
        m.put("dealer", dealer.key); m.put("seed", String.valueOf(seed)); m.put("day", day); m.put("buying", buying); m.put("phone", phone); m.put("gives", gives); m.put("budget", budget); m.put("parts", ps); m.put("rounds", rs);
        m.put("state", List.of(patience, interest, counter, ask == NONE ? 0 : ask, resized, sweet, standard, agreed)); m.put("flags", List.of(pitched, bundled, over, ask != NONE));
        return m;
    }
    @SuppressWarnings("unchecked")
    Haggle(Market market, Market.Dealer dealer, Map<String, Object> m) {
        this.market = market; this.dealer = dealer; seed = Long.parseLong((String) m.get("seed")); day = (int) Market.n(m.get("day")); buying = (Boolean) m.get("buying"); phone = (Boolean) m.get("phone"); gives = (int) Market.n(m.get("gives")); budget = Market.n(m.get("budget"));
        int least = rule("patienceMin", 3), most = rule("patienceMax", 6); patienceMax = phone ? rule("patiencePhone", 2) : least + (int) (roll(1) * (most - least + 1)); bold = roll(2) < .5; jitter = (roll(4) * 2 - 1) * rule("jitter", 3);
        for (Object o : (List<Object>) m.get("parts")) { var l = (List<Object>) o; parts.add(new Part((String) l.get(0), (int) Market.n(l.get(1)))); }
        for (Object o : (List<Object>) m.get("rounds")) { var l = (List<Object>) o; String b = (String) l.get(3); rounds.add(new Round(Move.valueOf((String) l.get(0)), (int) Market.n(l.get(1)), Reaction.valueOf((String) l.get(2)), b.isEmpty() ? null : Band.valueOf(b), (int) Market.n(l.get(4)))); }
        var s = (List<Object>) m.get("state"); var f = (List<Object>) m.get("flags");
        patience = (int) Market.n(s.get(0)); interest = (int) Market.n(s.get(1)); counter = (int) Market.n(s.get(2)); ask = (Boolean) f.get(3) ? (int) Market.n(s.get(3)) : NONE; resized = (int) Market.n(s.get(4)); sweet = (int) Market.n(s.get(5)); standard = Market.n(s.get(6)); agreed = Market.n(s.get(7));
        pitched = (Boolean) f.get(0); bundled = (Boolean) f.get(1); over = (Boolean) f.get(2);
    }
    @Override public String toString() { return String.format(Locale.ROOT, "%s %s, standard $%d, theirs $%d, patience %d of %d, %s", buying ? "buying from" : "selling to", dealer.name, standard, dollars(counter), patience, patienceMax, over ? agreed > 0 ? "agreed $" + agreed : "walked" : "open"); }
}
