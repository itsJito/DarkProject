package dark.social;

import dark.City;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;

/**
 * Simon: the ones who can't stand each other, and you've got nothing to do with it. Somebody got robbed, got flattened, lost a
 * building, and they remember who. Same eleven kinds of meeting as yours minus the ones that need you, same clock, one at a time.
 */
public final class Feuds {
    /** Something the one did to the other. */
    public record Wrong(double minutes, String tag, String what) {}
    /** a can't stand b. Whether b feels the same is b's business, and another one of these. */
    public static final class Feud {
        public final long a, b; public final List<Wrong> wrongs = new ArrayList<>(); public float weight; public double weighedAt = -1, met = -1, beatenAt = -1; public int times, beaten, won; public boolean over;
        Feud(long a, long b) { this.a = a; this.b = b; }
        public Wrong last() { return wrongs.isEmpty() ? null : wrongs.getLast(); }
    }
    /** The one going on now, how, and since when. */
    public record Meeting(Feud f, Adversaries.Family family, double since, boolean arrived) {}
    private static final int MOST = 120; private static final float NEAR = 60; private static final double PAIR = 360, HOUR = 60, WALK = 75;
    private final Rpg g; private final City city;
    public final Map<String, Feud> feuds = new LinkedHashMap<>(); public Meeting now; public final Map<Adversaries.Family, Integer> had = new EnumMap<>(Adversaries.Family.class); public final List<String> log = new ArrayList<>();
    private double last = -1e9, look; private long hour = Long.MIN_VALUE; private String line;
    /** For the checks: no waiting an hour between two of them. */
    public boolean eager;
    Feuds(Rpg g, City city) { this.g = g; this.city = city; }

    private static String key(long a, long b) { return a + ">" + b; }
    public Feud of(long a, long b) { return feuds.get(key(a, b)); }
    private Npc npc(long id) { return g.actor(id) instanceof Npc n && n.alive ? n : null; }

    // ------------------------------------------------------------------ what starts it
    /** b did something to a, and a was there for it. Twice inside five minutes is the same thing told twice. */
    public void wrong(long a, long b, String tag, String what, float weight) {
        if (a == b || a == city.me || b == city.me || npc(a) == null || npc(a).watch() || npc(a).soldier) return;
        Feud f = feuds.computeIfAbsent(key(a, b), k -> new Feud(a, b)); double m = g.state.minutes; if (f.last() != null && m - f.last().minutes < 5) return;
        f.wrongs.add(new Wrong(m, tag, what)); if (f.wrongs.size() > 8) f.wrongs.removeFirst(); f.over = false; if (tag.equals("beat")) { f.beaten++; f.beatenAt = m; } weigh(f, weight);
        if (feuds.size() > MOST) feuds.values().stream().filter(x -> x != f && (now == null || now.f != x)).min(Comparator.comparingDouble(this::significance)).ifPresent(x -> feuds.remove(key(x.a, x.b)));
        g.state.commit("FeudGrievance", a, b, dark.world.DevCity.CITY, 0, g.nameOf(a) + " about " + g.nameOf(b) + ": " + what);
    }
    private void weigh(Feud f, float add) { f.weight = Math.min(100, significance(f) + add); f.weighedAt = g.state.minutes; }
    /** Same sums as yours: a good week, then two a day off, and never under twenty while it's still open. */
    public float significance(Feud f) { float w = f.weight - (f.weighedAt < 0 ? 0 : (float) (Math.max(0, g.state.minutes - f.weighedAt - Adversaries.KEEPS) / 1440) * Adversaries.FADE); return Math.clamp(w, f.over ? 0 : Adversaries.OPEN_FLOOR, 100); }
    /** A row's over, whoever started it. */
    public void ended(Npc a, Npc b, boolean madeUp, Npc loser, boolean fought) {
        if (madeUp) { for (Feud f : new Feud[]{of(a.id, b.id), of(b.id, a.id)}) if (f != null) { f.over = true; weigh(f, Adversaries.MADE_UP); } return; }
        if (!fought || loser == null) return; Npc w = loser == a ? b : a; wrong(loser.id, w.id, "beat", "you put me on the floor", Adversaries.BEATEN); Feud f = of(w.id, loser.id); if (f != null) { f.won++; weigh(f, Adversaries.BEAT_YOU); }
    }

    // ------------------------------------------------------------------ what it calls for
    public Adversaries.Family family(Feud f) {
        Npc a = npc(f.a); if (a == null || f.over || f.last() == null) return null; double m = g.state.minutes; float r = city.relations.of(f.a, f.b);
        if (f.beatenAt >= 0 && f.met < f.beatenAt) return m - f.beatenAt >= Adversaries.RETURN_AFTER ? Adversaries.Family.RETURN : null;
        if (f.times == 0) return Adversaries.Family.RECOGNITION;
        if (m - f.last().minutes > 5 * 1440 && (r > -.3f || Temperament.of(a).objective == Temperament.Objective.DEFUSE)) return Adversaries.Family.RECONCILIATION;
        if (r <= Adversaries.ENEMY) return f.times >= 2 && Adversaries.temper(a) ? Adversaries.Family.AMBUSH : Adversaries.Family.CONFRONTATION;
        return Adversaries.Family.ESCALATION;
    }
    private float score(Feud f, float d) { return .4f * significance(f) / 100 + .25f + .2f * (d < 25 ? 1 : .5f) + .15f * (f.times == 0 ? 1 : .5f); }
    void update() {
        if (now != null) { step(); return; } if (g.time < look) return; look = g.time + 1; long h = (long) Math.floor(g.state.minutes / 60);
        boolean fresh = h != hour; hour = h; if (!eager && g.state.minutes - last < HOUR) return;
        Feud best = null, off = null; float top = -1, far = -1;
        for (Feud f : feuds.values()) {
            if (f.over || !eager && f.met >= 0 && g.state.minutes - f.met < PAIR) continue; Npc a = npc(f.a), b = npc(f.b); if (a == null || b == null || family(f) == null) continue; float d = a.distTo(b);
            if (a.loaded && b.loaded) { if (d < NEAR && city.life.quarrels.free(a) && city.life.quarrels.free(b)) { float s = score(f, d); if (s > top) { top = s; best = f; } } }
            else if (fresh && !a.loaded && !b.loaded && d < 200) { float s = score(f, d); if (s > far) { far = s; off = f; } }
        }
        if (best != null) begin(best); else if (off != null) away(off);
    }
    private void begin(Feud f) {
        Npc a = npc(f.a), b = npc(f.b); last = g.state.minutes; now = new Meeting(f, family(f), g.time, false);
        a.duty = new Duty(Duty.Kind.ADVERSARY, 0, b.x, b.z, Float.NaN, now.family == Adversaries.Family.AMBUSH, g.time + WALK, "a word with " + b.name); a.nextThink = 0; note(f, "goes over, " + Math.round(a.distTo(b)) + " m");
    }
    private void drop(String why) { Npc a = npc(now.f.a); if (a != null && a.duty != null && a.duty.kind == Duty.Kind.ADVERSARY) { a.duty = null; a.nextThink = 0; } note(now.f, why); now = null; }
    private void step() {
        Npc a = npc(now.f.a), b = npc(now.f.b); if (a == null || b == null) { drop("one of them's gone"); return; }
        if (now.arrived) { if (city.life.quarrels.of(a) == null) now = null; return; }
        if (a.duty == null || a.duty.kind != Duty.Kind.ADVERSARY || a.fearOf != 0 || a.fightTarget != 0 || !city.life.quarrels.free(b)) { drop("something else came up"); return; }
        if (g.time - now.since > WALK) { drop("never caught up"); return; }
        float d = a.distTo(b); a.duty.x = b.x + (a.x - b.x) / Math.max(.1f, d) * 1.3f; a.duty.z = b.z + (a.z - b.z) / Math.max(.1f, d) * 1.3f; a.duty.arrivedAt = -1; if (d < 4) { b.lookAt = a.id; b.lookUntil = g.time + 1; } if (d > 2.4f) return;
        a.duty = null; a.nextThink = 0; Feud f = now.f; Wrong w = f.last(); var fam = now.family; f.met = g.state.minutes; f.times++; had.merge(fam, 1, Integer::sum);
        line = city.banter.line("rival." + fam.name().toLowerCase(Locale.ROOT), a, city.banter.facts(a, b).with("why", w.tag).with("what", Adversaries.cap(w.what)).with("place", w.tag.equals("turf") ? w.what.replaceFirst("^you took ", "") : "that place"), true);
        var row = city.life.quarrels.start(a, b, dark.ai.Quarrels.Why.BLOOD); row.open = line;
        if (fam == Adversaries.Family.AMBUSH) { row.heatA = 1.1f; row.turns = 3; } else if (fam == Adversaries.Family.RECONCILIATION) { row.heatA = .05f; row.heatB = .1f; row.turns = 2; }
        now = new Meeting(f, fam, now.since, true); note(f, fam + ": " + line); g.state.commit("FeudEncounter", f.a, f.b, dark.world.DevCity.CITY, 0, fam.name().toLowerCase(Locale.ROOT));
    }
    /** Nobody's looking, so nobody bleeds for it: somebody backs down, both of them know who. */
    private void away(Feud f) {
        Npc a = npc(f.a), b = npc(f.b); double p = Math.clamp(.5 + .2 * (ready(a) - ready(b)) + .15 * (support(a) - support(b)), .1, .9); boolean won = g.roll(f.a * 31 + f.b, (long) (g.state.minutes / 60)) < p;
        last = f.met = g.state.minutes; f.times++; Npc up = won ? a : b, down = won ? b : a; city.relations.nudge(down.id, up.id, -.05f, "backed down from them"); if (won) f.won++; weigh(f, 0);
        g.state.commit("FeudAway", f.a, f.b, dark.world.DevCity.CITY, 0, down.name + " backed down from " + up.name); note(f, "out of sight, " + down.name + " backs down");
    }
    private static double ready(Npc n) { return (n.hp / Math.max(1.0, n.maxHp()) + (n.combatant() ? .75 : .5) + (n.eq.get(rpg.item.ItemDef.Slot.MAIN) != null ? 1 : .5)) / 3; }
    private double support(Npc n) { var o = city.roles.org(n.id); if (o == null) return 0; int k = 0; for (long id : o.members) if (id != n.id && g.actor(id) instanceof Npc x && x.alive && x.distTo(n) < 60) k++; return Math.min(4, k) / 4.0; }
    private void note(Feud f, String s) { log.add(g.state.clockText() + " " + g.nameOf(f.a) + " and " + g.nameOf(f.b) + ": " + s); if (log.size() > 200) log.removeFirst(); if (dark.ai.Quarrels.trace) System.out.println("      (feud) " + log.getLast()); }

    List<Object> save() { List<Object> l = new ArrayList<>(); for (Feud f : feuds.values()) { List<Object> w = new ArrayList<>(); for (Wrong x : f.wrongs) w.add(List.of(x.minutes, x.tag, x.what)); l.add(List.of(f.a, f.b, w, List.of(f.weight, f.weighedAt, f.met, f.beatenAt, f.times, f.beaten, f.won), f.over)); } return l; }
    void load(Object from) {
        feuds.clear(); now = null; last = -1e9; hour = Long.MIN_VALUE; look = 0; if (!(from instanceof List<?> l)) return;
        for (Object o : l) { List<?> x = (List<?>) o; Feud f = new Feud(((Number) x.get(0)).longValue(), ((Number) x.get(1)).longValue()); for (Object y : (List<?>) x.get(2)) { List<?> w = (List<?>) y; f.wrongs.add(new Wrong(((Number) w.get(0)).doubleValue(), String.valueOf(w.get(1)), String.valueOf(w.get(2)))); }
            List<?> n = (List<?>) x.get(3); f.weight = ((Number) n.get(0)).floatValue(); f.weighedAt = ((Number) n.get(1)).doubleValue(); f.met = ((Number) n.get(2)).doubleValue(); f.beatenAt = ((Number) n.get(3)).doubleValue(); f.times = ((Number) n.get(4)).intValue(); f.beaten = ((Number) n.get(5)).intValue(); f.won = ((Number) n.get(6)).intValue(); f.over = (Boolean) x.get(4); feuds.put(key(f.a, f.b), f); }
    }
}
