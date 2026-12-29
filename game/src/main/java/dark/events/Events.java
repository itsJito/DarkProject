package dark.events;

import dark.City;
import dark.Data;
import dark.klasp.Klasp;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;

/**
 * Random events (gamefixes: the street comes to the player). A director that decides when something happens to the
 * player and what: every few seconds, if the pacing allows it, it rolls; when the roll comes up it weighs every kind of
 * event the world could produce right now and starts one. Each kind is its own system - its own eligibility (cash on
 * the player, dark streets, no police about), its own weight, its own cast and its own outcomes - so new kinds plug in
 * by implementing {@link Kind} and being registered here.
 *
 * <p>A run that is under way can involve residents: while it does, the player answers it through KLASP (the run offers
 * the actions on the people it involves, and the person confronting the player presents them without the aim button
 * held). Runs the player starts themselves (a hold-up at gunpoint) live here too, so both directions of a robbery share
 * one code path, one record and one save.
 *
 * <p>Pacing (all in {@code events} in darkproject.json): a roll every {@code checkSeconds} of play with chance
 * {@code chance}; at least {@code minGapMinutes} world minutes between random events; at most {@code perDay} a day; none
 * in the first {@code graceMinutes} of a new life in the city. Each kind has its own cooldown on top.
 */
public final class Events {
    /** A kind of random event the director may start. */
    public interface Kind {
        String id();
        /** Why it cannot happen now (null: it can). */
        String held(Events ev);
        /** How likely it is now against the other kinds (0: not now). */
        float weight(Events ev);
        /** Starts it, or null when the world gave it no way to begin (nobody to cast, nowhere to come from). */
        Run start(Events ev);
        /** World minutes before this kind may happen again. */
        double cooldown();
        /** A run saved mid-way, picked up again on load (or brought to a close). */
        Run resume(Events ev, Map<String, Object> m);
    }

    /** One event under way. */
    public abstract static class Run {
        public final String kind;
        public final long id;
        /** Started by the director (paced), not by the player. */
        public final boolean random;
        public final double startedAt;
        public String phase = "start";
        public String outcome;
        public boolean done;
        protected double phaseAt;
        protected Run(String kind, long id, boolean random, double now) { this.kind = kind; this.id = id; this.random = random; this.startedAt = now; this.phaseAt = now; }
        protected void phase(String p, double now) { if (!p.equals(phase)) { phase = p; phaseAt = now; } }
        public abstract void update(float dt);
        /** Whether this run involves a resident (their KLASP actions come from here while it does). */
        public abstract boolean involves(Npc n);
        /** The actions it offers on someone it involves; null leaves them to the ordinary social actions. */
        public List<Klasp.Action> actions(Npc n) { return null; }
        /** An action carried out on someone it involves: true if the run took it. */
        public boolean perform(Npc n, String action) { return false; }
        /** Whoever is putting a choice to the player right now (shown without the aim button), or null. */
        public Npc presenting() { return null; }
        /** The prompt's second line while it presents. */
        public String subtitle() { return ""; }
        /** Whether the player may lawfully use force on this actor now (a robber in the act). */
        public boolean threatens(Actor a) { return false; }
        /** What happened, for the record (the outcome says how it ended). */
        public String detail() { return ""; }
        public long npc() { return 0; }
        public Map<String, Object> save() { return new LinkedHashMap<>(Map.of("kind", kind, "id", id, "phase", phase)); }
        protected void end(String outcome) { if (!done) { this.outcome = outcome; done = true; } }
    }

    /** A finished event, as the record keeps it. */
    public record Entry(long id, String kind, boolean random, long npc, double minutes, String outcome, String detail) {}

    final Rpg g;
    final City city;
    public final Map<String, Kind> kinds = new LinkedHashMap<>();
    public final List<Run> runs = new ArrayList<>();
    public final List<Entry> history = new ArrayList<>();
    public final Map<String, Integer> outcomes = new TreeMap<>();
    final Map<String, Double> lastOf = new HashMap<>();
    /** Somebody asked for this one by hand. */
    boolean forced;
    /** Off for the acceptance checks of other systems (the checks of events start them by hand). */
    public boolean enabled;
    public final double checkSeconds, chance, minGapMinutes, graceMinutes;
    public final int perDay;
    private double nextRoll = -1, lastRandomMinutes = -1e9;
    private long rolls;
    public int started, rolled;
    public String lastHeld = "";

    public final Mugging mugging;
    public final Holdup holdup;
    public final Burglary burglary;
    /** Simon: broke people robbing other people. The player's just somebody who might be stood there. */
    public final Stickup stickup;
    public final Housebreak housebreak;

    public Events(Rpg g, City city) {
        this.g = g; this.city = city;
        var cfg = Data.obj("events");
        enabled = Data.bool(cfg, "enabled", true);
        checkSeconds = Data.num(cfg, "checkSeconds", 30);
        chance = Data.num(cfg, "chance", 0.18);
        minGapMinutes = Data.num(cfg, "minGapMinutes", 180);
        graceMinutes = Data.num(cfg, "graceMinutes", 60);
        perDay = (int) Data.lng(cfg, "perDay", 3);
        mugging = new Mugging(g, city, Data.obj(cfg, "mugging"));
        holdup = new Holdup(g, city);
        burglary = new Burglary(g, city);
        stickup = new Stickup(g, city); housebreak = new Housebreak(g, city);
        register(mugging);
        register(burglary);
    }
    public void register(Kind k) { kinds.put(k.id(), k); }

    // ------------------------------------------------------------------ the director
    /** Why no random event may start now (null: one may). */
    public String held() {
        var p = g.player;
        if (!enabled) return "disabled";
        for (Run r : runs) if (r.random) return "an event is under way";
        if (!p.alive) return "the player is down";
        if (g.state.minutes < graceMinutes) return "a fresh start";
        if (g.state.minutes - lastRandomMinutes < minGapMinutes) return "too soon after the last";
        int today = 0; double day = Math.floor(g.state.minutes / 1440);
        for (Entry e : history) if (e.random() && Math.floor(e.minutes() / 1440) == day) today++;
        if (today >= perDay) return "enough for one day";
        if (g.ui != null && g.ui.modal()) return "the player is busy";
        if (g.law.inCustody(p) || city.law.custodial()) return "the player is in custody";
        if (g.time - p.cs.lastHurt < 20 || g.time - p.cs.lastAttack < 20) return "the player is in a fight";
        if (city.enforcement.hud()[0] > 0) return "the player is wanted";
        if (city.adversaries.current != null) return "an encounter is under way";
        if (city.forensics != null && city.forensics.asking()) return "an officer is talking to the player";
        return null;
    }
    /** Why a kind cannot start now: the director's pacing, its own cooldown, its own conditions. */
    public String heldKind(Kind k) {
        if (k == mugging && g.state.minutes < 1440) return "first day in town";
        Double last = lastOf.get(k.id());
        if (last != null && g.state.minutes - last < k.cooldown()) return "cooling down";
        return k.held(this);
    }

    public void update(float dt) {
        for (Run r : new ArrayList<>(runs)) {
            if (!r.done) r.update(dt);
            if (r.done) finish(r);
        }
        if (enabled) { stickup.look(); housebreak.look(); }
        // everybody else's hands get this from the AI, the player hasn't got one
        var p = g.player; float up = g.time < p.handsUpUntil && p.alive ? 1 : 0; p.handsUp += (up - p.handsUp) * Math.min(1, dt * (up > p.handsUp ? 9 : 2.5f));
        if (nextRoll < 0) nextRoll = g.time + checkSeconds;
        if (g.time < nextRoll) return;
        nextRoll = g.time + checkSeconds;
        String why = held();
        lastHeld = why == null ? "" : why;
        if (why != null) return;
        rolled++;
        if (g.roll(rolls++, 0xE7E475L) >= chance) return;
        Kind pick = pick();
        if (pick != null) begin(pick);
    }
    /** A kind by weight among those that may start now. */
    Kind pick() {
        List<Kind> can = new ArrayList<>(); List<Float> w = new ArrayList<>(); float total = 0;
        for (Kind k : kinds.values()) {
            if (heldKind(k) != null) continue;
            float x = Math.max(0, k.weight(this));
            if (x <= 0) continue;
            can.add(k); w.add(x); total += x;
        }
        if (can.isEmpty()) return null;
        double r = g.roll(rolls++, 0xC0FFEEL) * total;
        for (int i = 0; i < can.size(); i++) { r -= w.get(i); if (r <= 0) return can.get(i); }
        return can.get(can.size() - 1);
    }
    Run begin(Kind k) {
        Run r = k.start(this);
        if (r == null) return null;
        runs.add(r);
        started++;
        lastOf.put(k.id(), g.state.minutes);
        if (r.random) lastRandomMinutes = g.state.minutes;
        g.state.commit("EventStarted", r.npc(), city.me, dark.world.DevCity.CITY, r.id, k.id());
        return r;
    }
    /** Starts a kind now whatever the pacing (the console, the checks); the reason it could not, or null. */
    public String force(String kind) {
        Kind k = kinds.get(kind);
        if (k == null) return "no such event: " + kind;
        String why = k.held(this);
        if (why != null) return why;
        forced = true; try { return begin(k) == null ? "nowhere for it to begin" : null; } finally { forced = false; }
    }
    /** A run the player started (a hold-up): it is recorded and saved with the rest, outside the pacing. */
    public void add(Run r) { runs.add(r); started++; g.state.commit("EventStarted", r.npc(), city.me, dark.world.DevCity.CITY, r.id, r.kind); }
    void finish(Run r) {
        runs.remove(r);
        String out = r.outcome == null ? "ended" : r.outcome;
        history.add(new Entry(r.id, r.kind, r.random, r.npc(), g.state.minutes, out, r.detail()));
        if (history.size() > 80) history.remove(0);
        outcomes.merge(r.kind + ":" + out, 1, Integer::sum);
        g.state.commit("EventEnded", r.npc(), city.me, dark.world.DevCity.CITY, r.id, r.kind + ": " + out);
    }
    public Run active(String kind) { for (Run r : runs) if (r.kind.equals(kind) && !r.done) return r; return null; }

    // ------------------------------------------------------------------ KLASP
    /** The run that involves a resident, or null. */
    public Run of(Npc n) { if (n == null) return null; for (Run r : runs) if (!r.done && r.involves(n)) return r; return null; }
    /** The resident putting a choice to the player now (their actions show without holding aim). */
    public Npc presenting() { for (Run r : runs) { if (r.done) continue; Npc n = r.presenting(); if (n != null && n.alive && n.loaded && n.distTo(g.player) <= 6) return n; } return null; }
    public String subtitle(Npc n) { Run r = of(n); return r == null ? "" : r.subtitle(); }
    public List<Klasp.Action> actions(Npc n) { Run r = of(n); return r == null ? null : r.actions(n); }
    public boolean perform(Npc n, String action) { Run r = of(n); return r != null && r.perform(n, action); }

    /** A resident taken into custody: what they took from the player in an event goes back (restitution). */
    public long restitution(Npc n) { city.life.belongings.restitution(n); return mugging.restitution(n) + stickup.restitution(n); }

    // ------------------------------------------------------------------ save
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> h = new ArrayList<>();
        for (Entry e : history) h.add(List.of(e.id(), e.kind(), e.random(), e.npc(), e.minutes(), e.outcome(), e.detail()));
        m.put("history", h);
        m.put("outcomes", new LinkedHashMap<>(outcomes));
        m.put("last", new LinkedHashMap<>(lastOf));
        m.put("lastRandom", lastRandomMinutes);
        m.put("rolls", rolls);
        List<Object> rs = new ArrayList<>();
        for (Run r : runs) if (!r.done) rs.add(r.save());
        m.put("runs", rs);
        m.put("mugging", mugging.saveKind());
        m.put("burglary", burglary.saveKind());
        m.put("stickup", stickup.save()); m.put("housebreak", housebreak.save()); m.put("losses", city.life.belongings.save()); m.put("marks", city.life.reactions.save());
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        history.clear(); outcomes.clear(); lastOf.clear(); runs.clear();
        for (Object o : (List<Object>) m.getOrDefault("history", List.of())) {
            List<Object> l = (List<Object>) o;
            history.add(new Entry(((Number) l.get(0)).longValue(), (String) l.get(1), (Boolean) l.get(2), ((Number) l.get(3)).longValue(), ((Number) l.get(4)).doubleValue(), (String) l.get(5), (String) l.get(6)));
        }
        for (var e : ((Map<String, Object>) m.getOrDefault("outcomes", Map.of())).entrySet()) outcomes.put(e.getKey(), ((Number) e.getValue()).intValue());
        for (var e : ((Map<String, Object>) m.getOrDefault("last", Map.of())).entrySet()) lastOf.put(e.getKey(), ((Number) e.getValue()).doubleValue());
        lastRandomMinutes = ((Number) m.getOrDefault("lastRandom", -1e9)).doubleValue();
        rolls = ((Number) m.getOrDefault("rolls", 0)).longValue();
        mugging.loadKind((Map<String, Object>) m.getOrDefault("mugging", Map.of()));
        burglary.loadKind((Map<String, Object>) m.getOrDefault("burglary", Map.of()));
        stickup.load(m.get("stickup")); housebreak.load(m.get("housebreak")); city.life.belongings.load(m.get("losses")); city.life.reactions.load(m.get("marks"));
        for (Object o : (List<Object>) m.getOrDefault("runs", List.of())) {
            Map<String, Object> rm = (Map<String, Object>) o;
            String kind = String.valueOf(rm.get("kind"));
            Run r = kind.equals(Holdup.KIND) ? holdup.resume(rm) : kinds.containsKey(kind) ? kinds.get(kind).resume(this, rm) : null;
            if (r != null) runs.add(r);
        }
        nextRoll = -1;
    }
}
