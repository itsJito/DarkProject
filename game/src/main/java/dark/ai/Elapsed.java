package dark.ai;

import dark.City;
import dark.item.CityItems;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * What everybody did while the player was asleep, locked up or otherwise not looking. Time goes by in short steps, in
 * order: they clock in, get paid, buy their dinner out of their own pocket and go to bed, and the shops, the taxman and
 * the landlord get every hour and every day they're owed. Three nights in a cell used to pay the town for one.
 */
public final class Elapsed {
    /** One step (game minutes), and the shortest skip worth living through. */
    public static final double STEP = 10, SHORTEST = 20;
    /** What one person got up to: minutes at each thing, and the meals and shifts that were paid for. */
    public static final class Life { public int work, sleep, leisure, meals, homeMeals, shifts; public final BitSet worked = new BitSet(), slept = new BitSet(), out = new BitSet(), ate = new BitSet(); }
    public final Map<Long, Life> lives = new HashMap<>();
    public long steps;
    /** Shuffles everybody's luck. The checks live the same month twice with it. */
    public long salt;
    private final Rpg g; private final City city;
    public Elapsed(Rpg g, City city) { this.g = g; this.city = city; }

    /** Moves the clock on and everything that runs by it. */
    public void run(double minutes) {
        double left = minutes;
        while (left > 1e-6) {
            double d = Math.min(STEP, left); left -= d;
            double hour0 = Math.floor(g.state.minutes / 60);
            g.state.minutes += d; steps++;
            city.clock();
            boolean hour = Math.floor(g.state.minutes / 60) != hour0;
            if (hour) { city.streetSales.quietHour(); }
            for (Npc n : g.npcs) live(n, d);
        }
    }

    private void live(Npc n, double d) {
        Routine r = n.routine;
        if (!n.alive || n.dummy) return;
        n.hunger = Math.min(1, n.hunger + (float) d / 900f);
        if (r == null || g.law.inCustody(n) || city.recovery.isDowned(n)) { if (n.hunger > .55f) n.hunger -= .45f; return; }
        int day = (int) (g.state.minutes / 1440); double h = g.state.hourOfDay();
        Life l = lives.computeIfAbsent(n.id, k -> new Life());
        if (r.visitor == null && r.bedtime(h)) { l.sleep += (int) d; l.slept.set(day); n.fatigue = Math.max(0, n.fatigue - (float) d / 300f); return; }
        n.fatigue = Math.min(1, n.fatigue + (float) d / 1920f);
        boolean shift = r.working(h) && r.visitor == null && !city.roles.striking(n.id);
        if (n.hunger > .55f) eat(n, r, l, day);
        if (shift) {
            l.work += (int) d; l.worked.set(day); r.workedMinutes += d;
            if (r.employer != null && r.paidDay != day && r.workedMinutes >= 240) { city.life.payShift(n, r, day); l.shifts++; }
        } else { l.leisure += (int) d; l.out.set(day); n.social = Math.max(0, n.social - (float) d / 240f); }
    }
    /** Bought if there's somewhere open and he can pay. Otherwise it's whatever's in the cupboard. */
    private void eat(Npc n, Routine r, Life l, int day) {
        l.ate.set(day);
        // the crowd doesn't all land on the same counter: some of them packed a sandwich
        var s = g.roll(n.id + salt, (long) (g.state.minutes / 60)) < .6 ? city.life.shopFor(n) : null; String sku = s == null ? null : CityLife.mealSku(s, n);
        if (sku != null && city.stores.npcBuy(s, n.id, sku, 1) == null) { l.meals++; n.hunger = Math.max(0, n.hunger - Math.max(.45f, CityItems.NUTRITION.getOrDefault(sku, .3f) * 1.5f)); return; }
        l.homeMeals++; city.households.groceries(n); n.hunger = Math.max(0, n.hunger - .45f);
    }
}
