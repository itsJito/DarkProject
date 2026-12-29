package dark.ai;

import dark.City;
import dark.econ.Trade;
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
        double left = minutes; city.trade.away = true;
        try { while (left > 1e-6) {
            double d = Math.min(STEP, left); left -= d;
            double hour0 = Math.floor(g.state.minutes / 60);
            g.state.minutes += d; steps++;
            city.clock();
            boolean hour = Math.floor(g.state.minutes / 60) != hour0;
            if (hour) { city.streetSales.quietHour(); }
            city.population.turnOver(); city.grub.update(); city.turf.update(); city.rackets.update(); if (city.events.enabled) city.events.housebreak.skipped(d);
            for (Npc n : g.npcs) { live(n, d); mend(n, d); }
        } } finally { city.trade.away = false; unseenAt.clear(); }
    }
    /** When everybody off the map last had some time pass, and whose turn it is. */
    private final Map<Long, Double> unseenAt = new HashMap<>(); private int turn;
    /** The longest this has ever held up a frame (ms), and how many steps it's done. */
    public final java.util.List<String> slow = new java.util.ArrayList<>();
    public double unseenWorst; public long unseenSteps;
    /**
     * Howard: whoever's off the map gets hungry and tired, and does their shift, like the rest. They used to stop dead:
     * fifty soldiers, not one of them peckish in three hours. One a frame, so nobody notices them doing it.
     */
    public void unseen() {
        long gc = gc(); long at = System.nanoTime(); double now = g.state.minutes; int count = g.npcs.size();
        for (int looked = 0, did = 0; looked < Math.min(count, 25) && did < 1; looked++) {
            turn = (turn + 1) % count; Npc n = g.npcs.get(turn);
            if (n.loaded || !n.alive || n.dummy) { if (n.loaded) unseenAt.remove(n.id); continue; }
            double last = unseenAt.getOrDefault(n.id, now), d = now - last;
            if (d < 0 || !unseenAt.containsKey(n.id)) { unseenAt.put(n.id, now); continue; }
            if (d < STEP) continue;
            // fallen behind (somebody's run the clock up): it still goes in ten-minute bites, or they'd sleep through dinner
            for (int k = 0; k < 6 && d >= STEP; k++, d -= STEP) { live(n, STEP); last += STEP; unseenSteps++; }
            unseenAt.put(n.id, last); did++;
        }
        double took = (System.nanoTime() - at) / 1e6; unseenWorst = Math.max(unseenWorst, took);
        if (took > 1) slow.add(String.format("%.1f ms at step %d, %s", took, unseenSteps, g.npcs.get(turn).name) + (g.npcs.get(turn).routine == null ? " (indoors)" : " (" + g.npcs.get(turn).routine.title + ")") + (gc() > gc ? ", " + (gc() - gc) + " ms of it the bin men" : ""));
    }
    /** Cuts and bruises, at the pace they heal at when time isn't being skipped. Sleeping on it did nothing at all. */
    private void mend(Npc n, double minutes) {
        if (!n.alive || n.dummy || n.hp >= n.maxHp() || city.recovery.isDowned(n) || g.time - n.cs.lastHurt <= 8) return;
        n.hp = (float) Math.min(n.maxHp(), n.hp + n.maxHp() * .004 * minutes / g.minuteRate());
    }

    /** Milliseconds the memory's been tidied for, all told: that stops everybody, whoever's turn it was. */
    private static long gc() { long t = 0; for (var b : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) t += Math.max(0, b.getCollectionTime()); return t; }
    private void live(Npc n, double d) {
        Routine r = n.routine;
        if (!n.alive || n.dummy) return;
        n.hunger = Math.min(1, n.hunger + (float) d / dark.item.CityItems.STARVE);
        if (r == null || g.law.inCustody(n) || city.recovery.isDowned(n)) { if (n.hunger > .55f) n.hunger -= dark.item.CityItems.PLATE; return; }
        int day = (int) (g.state.minutes / 1440); double h = g.state.hourOfDay();
        Life l = lives.computeIfAbsent(n.id, k -> new Life());
        if (r.visitor == null && r.bedtime(h)) { if (city.trade.away && !l.slept.get(day)) city.life.belongings.night(n); l.sleep += (int) d; l.slept.set(day); n.fatigue = Math.max(0, n.fatigue - (float) d / dark.item.CityItems.SLEEPS); return; }
        n.fatigue = Math.min(1, n.fatigue + (float) d / dark.item.CityItems.TIRES);
        boolean shift = r.working(h) && r.visitor == null && !city.roles.striking(n.id);
        // a copper with a donut in his pocket has the donut, watched or not
        if (n.hunger > .55f && n.watch() && n.duty == null && n.inv.has(dark.item.CityItems.DONUT, 1)) {
            var d1 = dark.item.CityItems.DONUT; n.takeItems(d1, 1); g.state.burn(d1, 1); n.hunger = Math.max(0, n.hunger - dark.item.CityItems.NUTRITION.get(d1.id)); r.lastSnack = g.time; city.trade.snack(n);
        }
        if (city.trade.peckish(n)) eat(n, l, day);
        if (shift) {
            l.work += (int) d; l.worked.set(day); r.workedMinutes += d;
            if (r.employer != null && r.paidDay != day && r.workedMinutes >= 240) { city.life.payShift(n, r, day); l.shifts++; }
        } else { city.nightlife.skipped(n, h); shop(n, h); l.leisure += (int) d; l.out.set(day); n.social = Math.max(0, n.social - (float) d / 240f); }
    }
    /** Same shops, same questions as when they're watched. Nowhere to go and nothing in: they stay hungry. */
    private void eat(Npc n, Life l, int day) {
        for (int k = 0; k < 4; k++) {
            String at = city.trade.meal(n); if (at == null) { walking.remove(n.id); return; }
            if (at.equals(Trade.HOME)) walking.remove(n.id); else if (k == 0 && !there(n, at)) return;
            if (at.equals(Trade.HOME)) { if (city.trade.eatIn(n)) { l.homeMeals++; l.ate.set(day); } return; }
            if (city.trade.eatOut(n, at, city.trade.dish(city.stores.get(at), n, city.trade.purse(n))) == null) { l.meals++; l.ate.set(day); return; }
        }
    }
    /** When whoever's off to eat gets to the counter. Watched they have to walk it, so skipped they do too. */
    private final Map<Long, Double> walking = new HashMap<>();
    /** The player's near enough to that till to see nobody stood at it. */
    private boolean watched(float[] till) { return !city.trade.away && g.player != null && Math.hypot(till[0] - g.player.x, till[2] - g.player.z) < 60; }
    private boolean there(Npc n, String shop) {
        Double when = walking.get(n.id); float[] till = Trade.till(shop); if (till == null) return true;
        // somebody's watching that counter: go there in person, or go somewhere else
        if (watched(till)) { walking.remove(n.id); if (!city.population.callIn(n, till)) city.trade.letDown(n, shop); return false; }
        if (when == null) {
            Routine r = n.routine; boolean post = r.visitor != null || r.working(g.state.hourOfDay());
            walking.put(n.id, g.state.minutes + Math.hypot(till[0] - (post ? r.postX : n.homeX), till[2] - (post ? r.postZ : n.homeZ)) * WALK * g.minuteRate() / 60); return false;
        }
        if (g.state.minutes < when) return false;
        walking.remove(n.id); return true;
    }
    /** Seconds on foot for every metre there is on the map, corners and all. */
    private static final double WALK = 1.0;
    private static boolean r(Npc n) { return n.routine.key.startsWith("military:"); }
    /** At the till when they'd have got there on foot. */
    private void shop(Npc n, double h) {
        var e = city.trade.errand(n); if (e == null) return;
        // time isn't being skipped: a soldier goes on his own two feet, where anybody can see him
        if (!city.trade.away && r(n)) { if (!n.loaded) g.ai.reload(n); return; }
        float[] at = Trade.till(e.shop); if (at == null || h < e.at + Math.hypot(at[0] - n.homeX, at[2] - n.homeZ) * WALK * g.minuteRate() / 60) return;
        if (watched(at)) city.population.callIn(n, at); else city.trade.buy(n, e);
    }
}
