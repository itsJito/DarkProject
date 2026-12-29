package dark.life;

import dark.City;
import dark.item.CityItems;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;

/** Simon: what's in the glass, what's in the blood, and how long till it's out again. Same sums for everybody, player included. */
public final class Alcohol {
    public enum Step { SOBER, LOOSE, UNSTEADY, GONE }
    /** Where each step starts, where the bartender says no, and how many drinks in three hours he'll pour whatever you look like. */
    public static final double LOOSE = .8, UNSTEADY = 2.5, REFUSED = 3.5, GONE = 4.5; public static final int MOST = 4;
    /** Off the blood in an hour, and how fast a glass gets from the stomach into it (a minute). */
    private static final double WEARS = .8, SOAKS = .08;
    private static final class In { double gut, blood; final ArrayDeque<Double> had = new ArrayDeque<>(); }
    private final Map<Long, In> in = new LinkedHashMap<>();
    private final Rpg g; private final City city; private double last = Double.NaN;
    public Alcohol(Rpg g, City city) { this.g = g; this.city = city; }

    public double level(Actor a) { In i = in.get(a.id); return i == null ? 0 : i.blood; }
    /** Where they're heading once what's in the stomach gets there. */
    public double coming(Actor a) { In i = in.get(a.id); return i == null ? 0 : i.blood + i.gut * takes(a); }
    public Step step(Actor a) { double l = level(a); return l >= GONE ? Step.GONE : l >= UNSTEADY ? Step.UNSTEADY : l >= LOOSE ? Step.LOOSE : Step.SOBER; }
    public int recent(Actor a) { In i = in.get(a.id); int k = 0; if (i != null) for (double at : i.had) if (g.state.minutes - at < 180) k++; return k; }
    public boolean refused(Actor a) { return level(a) >= REFUSED || recent(a) >= MOST; }

    /** Some of a drink down the neck. */
    public void sip(Actor a, double units) { in.computeIfAbsent(a.id, k -> new In()).gut += units; }
    /** Straight to however many he's had, for a check that hasn't got all night. */
    public void at(Actor a, double blood) { In i = in.computeIfAbsent(a.id, k -> new In()); i.gut = 0; i.blood = blood; }
    /** Ordered one. That's the one the bartender counts. */
    public void ordered(Actor a) { var h = in.computeIfAbsent(a.id, k -> new In()).had; h.add(g.state.minutes); while (h.size() > 12) h.poll(); }
    /** Water and a sandwich: the last one goes in slower. It doesn't sober anybody up, whatever they tell you. */
    public static double kilos(Actor a) {
        if (a.look == null) return 75; int b = Math.floorMod(a.look.bodyType, 3);
        return a.look.female ? new double[]{65, 75, 54}[b] : new double[]{80, 98, 62}[b];
    }
    private double takes(Actor a) {
        float hunger = a == g.player ? city.needs.hunger : a instanceof Npc n ? n.hunger : .4f;
        return Math.clamp((hunger > .6f ? 1.3 : hunger < .25f ? .7 : 1) * 75 / kilos(a), .7, 1.25);   // Hoodie: skinny and hungry both counted in full, two drinks put him on the floor
    }

    public void update() {
        double now = g.state.minutes; if (Double.isNaN(last) || now < last) last = now; double d = Math.min(now - last, 1440); last = now;
        for (var e = in.entrySet().iterator(); e.hasNext(); ) {
            var it = e.next(); In i = it.getValue(); Actor a = g.actor(it.getKey()); if (a == null || !a.alive) { if (a != null) a.intoxication = null; e.remove(); continue; }
            for (double left = d; left > 0; left -= 5) { double m = Math.min(5, left), down = Math.min(i.gut, Math.max(SOAKS, i.gut / 20) * m); i.gut -= down; i.blood = Math.max(0, i.blood + down * takes(a) - WEARS / 60 * m); }
            while (!i.had.isEmpty() && now - i.had.peek() > 180) i.had.poll();
            show(a, i.blood); if (i.gut < .001 && i.blood <= 0 && i.had.isEmpty()) e.remove();
        }
    }
    /** What you see of it. Something stronger going on already? Then that's what shows. */
    private void show(Actor a, double blood) {
        var s = a.intoxication; if (s != null && s.drug != null) return;
        if (blood < LOOSE * .6) { if (s != null) s.booze = 0; return; }
        if (s == null) a.intoxication = s = new Intoxication(); s.booze = (float) Math.clamp((blood - .3) / 4.2, 0, 1);
    }

    /** Only whoever's had any. */
    public List<Object> save() { List<Object> o = new ArrayList<>(); in.forEach((id, i) -> o.add(List.of(id, i.gut, i.blood, new ArrayList<>(i.had)))); return o; }
    public void load(Object o) {
        in.clear(); last = Double.NaN; if (!(o instanceof List<?> all)) return;
        for (Object e : all) if (e instanceof List<?> t && t.size() == 4 && t.get(3) instanceof List<?> had) { In i = new In(); i.gut = ((Number) t.get(1)).doubleValue(); i.blood = ((Number) t.get(2)).doubleValue(); for (Object h : had) i.had.add(((Number) h).doubleValue()); in.put(((Number) t.get(0)).longValue(), i); }
    }
}
