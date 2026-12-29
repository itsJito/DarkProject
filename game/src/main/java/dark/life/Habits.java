package dark.life;

import dark.City;
import dark.Data;
import dark.econ.Drug;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;

/**
 * What anybody's on, how long it's got left, what it does to them, and how badly they need the next one (GDD 4.8.13).
 * The player and residents alike. Every number is in data/drugs.json under "use".
 */
public final class Habits {
    /** What a drug can change. All of them multiply what's already there. */
    public enum Stat { REGEN, DRAIN, SPRINT, STAMINA, SPREAD, REACTION, STAGGER, HURT, SPEED, FOCUS, SOCIAL }
    /** A dose, or the bill for it. */
    private static final class On {
        final Drug drug; final boolean crash; double left, total; float k; int doses = 1;
        On(Drug d, boolean crash, double minutes, float k) { drug = d; this.crash = crash; left = total = minutes; this.k = k; }
    }
    private static final class Person { final List<On> on = new ArrayList<>(); final double[] need = new double[Drug.values().length], had = new double[Drug.values().length]; double load, scared, minute; }

    /** Chris: he's awake eight minutes and the town's had two hours. Everything in here is town time, so sleeping it off works. */
    private static final double TOWN = 15;
    private final Map<Long, Person> people = new LinkedHashMap<>();
    private final Rpg g; private final City city; private double last = Double.NaN;
    public Habits(Rpg g, City city) { this.g = g; this.city = city; }

    private static Map<String, Object> rule(Drug d) { return Data.obj(Drug.use(), d.name()); }
    private static double graded(Drug.Grade q, String what) { return Data.num(Data.obj(Data.obj(Drug.use(), "grades"), q.name()), what, 1); }

    /** One of them, this good, gone down. */
    public void use(Actor a, Drug d, int quality) {
        if (Double.isNaN(last)) last = g.state.minutes;   // Chris: the clock starts when it goes down, not whenever somebody next looks at it
        Person p = people.computeIfAbsent(a.id, k -> new Person()); var r = rule(d); var q = Drug.Grade.at(quality); double minutes = Data.num(r, "minutes", 8) * TOWN; float k = (float) graded(q, "effect");
        p.on.removeIf(o -> o.crash && o.drug == d); On on = null; for (On o : p.on) if (o.drug == d) on = o;
        // another one starts the clock again and shows more. It doesn't do more
        if (on == null) p.on.add(new On(d, false, minutes, k)); else { p.on.remove(on); p.on.add(on); on.left = on.total = minutes; on.k = Math.max(on.k, k); on.doses = Math.min(3, on.doses + 1); }
        p.need[d.ordinal()] = Math.min(100, p.need[d.ordinal()] + Data.num(r, "need", 0) * graded(q, "need")); p.had[d.ordinal()] = g.state.minutes;
        work(a, p); if (a == g.player) city.notices.post(Data.str(r, "name", ""));
        // what the body's got to deal with. Used to it, and it takes a bit less notice
        var over = Data.obj(Drug.use(), "overload"); p.load += d.risk * Data.num(over, "perRisk", 5) * graded(q, "load") * (1 - p.need[d.ordinal()] / 100 * Data.num(over, "tolerance", .5));
        // Chris: down like anybody else goes down. Simon's medics come or they don't, I'm not writing him a second ambulance
        if (p.load > Data.num(over, "room", 90) && a.alive) { overdoses++; g.state.commit("Overdose", a.id, a.id, rpg.world.Places.jurisdiction(a.x, a.z), 0, a.name + ": " + d.formal); g.combat.environmentalDamage(a, (int) Math.ceil(a.hp), "Overdose"); }
    }
    public long overdoses;
    /** How much of what they can take they've had, 1 is the edge. */
    public double full(Actor a) { Person p = people.get(a.id); return p == null ? 0 : p.load / Data.num(Data.obj(Drug.use(), "overload"), "room", 90); }
    /** Hooked and gone without: how bad, 0 for not. Two days if it's bad, one if it's worse. */
    private float sick(Person p) {
        float worst = 0; for (Drug d : Drug.values()) { double n = p.need[d.ordinal()], dry = (g.state.minutes - p.had[d.ordinal()]) / 1440; if (n >= 85 && dry >= 1) worst = Math.max(worst, 1.5f); else if (n >= 60 && dry >= 2) worst = Math.max(worst, 1); }
        return worst;
    }
    /** Acid: the walls had opinions. Town minutes of it left, 0 for keeping it together. */
    public double panicking(Actor a) { Person p = people.get(a.id); return p == null ? 0 : p.scared; }
    /** How often he gets somebody's face wrong, 0 to 1. */
    public double misreads(Actor a) { Person p = people.get(a.id); double worst = 0; if (p != null) for (On o : p.on) if (!o.crash) worst = Math.max(worst, Data.num(rule(o.drug), "misread", 0) / 100 * o.k); return Math.min(1, worst); }
    /** Chris: once a played minute, does it turn on him. Residents get away from whoever's nearest. He just gets the shakes, I can't make the player run. Believe me, I asked */
    private void nerve(Actor a, Person p, double d) {
        if (p.scared > 0) { p.scared = Math.max(0, p.scared - d); if (p.scared <= 0) p.minute = 0; return; }
        for (On o : p.on) { double risk = o.crash ? 0 : Data.num(rule(o.drug), "panic", 0) / 100 * o.k; if (risk <= 0) continue;
            p.minute += d; if (p.minute < TOWN) return; p.minute -= TOWN; if (g.roll(a.id, (long) (g.state.minutes * 7)) >= risk) return;
            p.scared = Data.num(rule(o.drug), "panicMinutes", .5) * TOWN; g.state.commit("DrugPanic", a.id, 0, rpg.world.Places.jurisdiction(a.x, a.z), 0, a.name + ": " + o.drug.formal);
            if (a instanceof rpg.ai.Npc n) { Actor near = null; if (n.loaded) for (Actor b : g.actors()) if (b != n && b.alive && Math.abs(b.y - n.y) < 2 && n.distTo(b) < 8 && (near == null || n.distTo(b) < n.distTo(near))) near = b; if (near != null) g.ai.scare(n, near); }
            return; }
        p.minute = 0;
    }
    public boolean withdrawn(Actor a) { Person p = people.get(a.id); return p != null && sick(p) > 0; }
    /** How hooked, 0 to 100. */
    public double need(Actor a, Drug d) { Person p = people.get(a.id); return p == null ? 0 : p.need[d.ordinal()]; }
    /** Played minutes left of it. 0: not on it. */
    public double left(Actor a, Drug d) { Person p = people.get(a.id); if (p != null) for (On o : p.on) if (!o.crash && o.drug == d) return o.left / TOWN; return 0; }
    public boolean crashing(Actor a, Drug d) { Person p = people.get(a.id); if (p != null) for (On o : p.on) if (o.crash && o.drug == d) return true; return false; }
    /** What to call it on the screen, the newest first: the name and the played minutes left. */
    public record Showing(String name, double minutes, boolean crash) {}
    public List<Showing> showing(Actor a) {
        Person p = people.get(a.id); if (p == null) return List.of(); List<Showing> l = new ArrayList<>();
        if (sick(p) > 0) l.add(new Showing("Withdrawal", 0, true)); if (p.scared > 0) l.add(new Showing("Panic", p.scared / TOWN, true));
        for (On o : p.on) l.addFirst(new Showing(o.crash ? "Crash" : Data.str(rule(o.drug), "name", ""), o.left / TOWN, o.crash)); return l;
    }

    public void update() {
        double now = g.state.minutes; if (Double.isNaN(last) || now < last) last = now; double d = now - last; last = now;
        for (var it = people.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next(); Person p = e.getValue(); Actor a = g.actor(e.getKey()); if (a == null) { it.remove(); continue; }
            if (!a.alive) { p.on.clear(); p.load = p.scared = p.minute = 0; work(a, p); continue; }
            nerve(a, p, d); p.load = Math.max(0, p.load - d * Data.num(Data.obj(Drug.use(), "overload"), "fades", .5));
            for (double todo = d; todo > 0 && !p.on.isEmpty(); ) {
                double step = todo; for (On o : p.on) step = Math.min(step, o.left); List<On> after = new ArrayList<>();
                for (var i = p.on.iterator(); i.hasNext(); ) {
                    On o = i.next(); o.left -= step; if (o.left > 1e-6) continue; i.remove(); var crash = Data.obj(rule(o.drug), "crash"); double m = Data.num(crash, "minutes", 0) * TOWN;
                    if (!o.crash && m > 0) after.add(new On(o.drug, true, m, 1));
                    if (a == g.player) city.notices.post(!o.crash && m > 0 ? "Coming down" : "Worn off");
                }
                p.on.addAll(after); todo -= Math.max(step, 1e-6);
            }
            boolean none = p.on.isEmpty(); for (Drug x : Drug.values()) { int i = x.ordinal(); if (p.need[i] <= 0) continue; none = false; if (now - p.had[i] > 1440) p.need[i] = Math.max(0, p.need[i] - Data.num(rule(x), "fades", 1) * d / 1440); }
            work(a, p); if (none && p.load <= 0 && p.scared <= 0) it.remove();
        }
    }

    /** All of it on top of each other, onto the body it belongs to. */
    private void work(Actor a, Person p) {
        float[] s = null; On top = null;
        for (On o : p.on) {
            if (!o.crash) top = o; var does = o.crash ? Data.obj(Data.obj(rule(o.drug), "crash"), "does") : Data.obj(rule(o.drug), "does");
            for (var e : does.entrySet()) { if (s == null) { s = new float[Stat.values().length]; java.util.Arrays.fill(s, 1); } s[Stat.valueOf(e.getKey()).ordinal()] *= 1 + ((Number) e.getValue()).floatValue() / 100 * o.k; }
        }
        float ill = sick(p); if (ill > 0) { if (s == null) { s = new float[Stat.values().length]; java.util.Arrays.fill(s, 1); } for (var e : Data.obj(Drug.use(), "withdrawal").entrySet()) s[Stat.valueOf(e.getKey()).ordinal()] *= 1 + ((Number) e.getValue()).floatValue() / 100 * ill; }
        if (p.scared > 0) { if (s == null) { s = new float[Stat.values().length]; java.util.Arrays.fill(s, 1); } for (var e : Data.obj(Drug.use(), "panic").entrySet()) if (e.getValue() instanceof Number v) s[Stat.valueOf(e.getKey()).ordinal()] *= 1 + v.floatValue() / 100; }
        a.drugs = s; if (a.stamina > a.maxStamina()) a.stamina = a.maxStamina();
        var i = a.intoxication; if (top == null) { if (i != null && i.drug != null) i.level = 0; return; }
        if (i == null) a.intoxication = i = new Intoxication(); i.drug = top.drug;
        // hits him, settles, tails off
        double in = (top.total - top.left) / TOWN; float full = top.doses > 1 ? 1 : .52f;
        i.level = (float) (full * (in < 1 ? 1 : in < 2 ? 1 - .35 * (in - 1) : .65) * Math.min(1, top.left / (top.total * .15)));
    }

    public List<Object> save() {
        List<Object> l = new ArrayList<>();
        people.forEach((id, p) -> {
            List<Object> on = new ArrayList<>(), need = new ArrayList<>(); for (On o : p.on) on.add(List.of(o.drug.name(), o.crash, o.left, o.total, (double) o.k, o.doses));
            for (Drug d : Drug.values()) if (p.need[d.ordinal()] > 0) need.add(List.of(d.name(), p.need[d.ordinal()], p.had[d.ordinal()])); l.add(List.of(id, on, need, p.load, p.scared));
        });
        return l;
    }
    public void load(Object from) {
        for (Actor a : g.actors()) { a.drugs = null; if (a.intoxication != null && a.intoxication.drug != null) a.intoxication = null; }
        people.clear(); last = Double.NaN; if (!(from instanceof List<?> l)) return;
        for (Object x : l) if (x instanceof List<?> t && t.size() == 5 && t.get(1) instanceof List<?> on && t.get(2) instanceof List<?> need) {
            Person p = new Person(); p.load = num(t.get(3)); p.scared = num(t.get(4)); people.put(((Number) t.get(0)).longValue(), p);
            for (Object y : on) if (y instanceof List<?> o) { On n = new On(Drug.valueOf((String) o.get(0)), (Boolean) o.get(1), num(o.get(3)), (float) num(o.get(4))); n.left = num(o.get(2)); n.doses = (int) num(o.get(5)); p.on.add(n); }
            for (Object y : need) if (y instanceof List<?> o) { int i = Drug.valueOf((String) o.get(0)).ordinal(); p.need[i] = num(o.get(1)); p.had[i] = num(o.get(2)); }
        }
    }
    private static double num(Object o) { return ((Number) o).doubleValue(); }
}
