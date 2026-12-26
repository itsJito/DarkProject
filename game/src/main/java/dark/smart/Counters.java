package dark.smart;

import dark.City;
import dark.econ.Stores;
import dark.econ.Trade;
import dark.item.CityItems;
import dark.world.CityFixtures;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.AiSystem;
import rpg.ai.Npc;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.objects.Furniture;

/**
 * Jim: anything with somebody behind it and a line in front of it. One queue, one of the staff, one customer at a time, and
 * the player waits like the rest. What gets served is up to whoever opens the counter; this only knows whose turn it is.
 */
public final class Counters {
    /** What this counter does for whoever's turn it is. */
    public interface Serving {
        /** Null: open. Else why not. */
        String shut();
        /** Who could be stood behind it right now. */
        List<Npc> staff();
        /** A resident's order, once it's been made: money and goods together, or neither (false). */
        boolean serve(Npc customer);
        /** The player's turn, with somebody stood in front of him. */
        void player();
    }
    /** How long making one takes, how long they'll stand in line, how long the player's place is kept once it's his (s). */
    private static final float MAKE = 3.6f, PATIENCE = 45, KEPT = 12;
    private static final int LINE = 5;
    /** Not heard from for this long: they've left, however that came about (s). */
    private static final double GONE = 1.5;

    private static final class Ticket { final Actor who; final double at; double seen, turn = -1; float x, z; Ticket(Actor who, double now) { this.who = who; at = seen = now; } }
    private static final class Counter {
        final Furniture f; final Serving does; final List<Ticket> line = new ArrayList<>(); Npc server; double made = -1; boolean up; double keep = -1;
        Counter(Furniture f, Serving does) { this.f = f; this.does = does; }
    }
    private final Rpg g; private final City city;
    private final Map<Furniture, Counter> counters = new LinkedHashMap<>();
    public int served, walked;
    Counters(Rpg g, City city) { this.g = g; this.city = city; }

    void open(Furniture f, String label, Serving does) { counters.put(f, new Counter(f, does)); f.service = new Desk(label); }
    void clear() { for (Counter c : counters.values()) { c.line.clear(); letGo(c); } }
    public boolean counter(Furniture f) { return counters.containsKey(f); }
    public boolean room(Furniture f, Actor a) { Counter c = counters.get(f); return c != null && (c.line.size() < LINE || place(f, a) >= 0); }
    /** 0 is at the front, -1 isn't in it. */
    public int place(Furniture f, Actor a) { Counter c = counters.get(f); if (c != null) for (int i = 0; i < c.line.size(); i++) if (c.line.get(i).who == a) return i; return -1; }
    public Npc server(Furniture f) { Counter c = counters.get(f); return c == null ? null : c.server; }
    /** Why nobody's getting served. Null: they are. */
    public String why(Furniture f) { Counter c = counters.get(f); return c == null ? "not a counter" : c.does.shut(); }
    public boolean shut(Furniture f) { Counter c = counters.get(f); return c == null || c.does.shut() != null; }

    /** Their spot in the line, asked for again every time they think about it. Null: full, shut, or they've had enough. */
    public float[] wait(Npc n, Furniture f) {
        Counter c = counters.get(f); if (c == null || c.does.shut() != null) return null;
        int i = place(f, n);
        if (i < 0) { if (c.line.size() >= LINE) return null; c.line.add(new Ticket(n, g.time)); i = c.line.size() - 1; }
        Ticket t = c.line.get(i); t.seen = g.time;
        if (g.time - t.at > PATIENCE && c.made < 0) { leave(f, n); walked++; if (n.distTo(g.player) < 9) g.ai.say(n, g.ai.fresh(n, "Forget it.", "I haven't got all day.", "Does anybody work here?")); return null; }
        return spot(c, i);
    }
    public void leave(Furniture f, Actor a) { Counter c = counters.get(f); if (c == null) return; int i = place(f, a); if (i < 0) return; c.line.remove(i); if (i == 0) letGo(c); }
    private void letGo(Counter c) { c.made = -1; c.up = false; c.keep = -1; if (c.server != null) { c.server.letGo(g.time); c.server.nextThink = 0; } c.server = null; }

    private static float half(Furniture f) { return (f.facing % 2 == 0 ? f.depth() : f.width()) / 2; }
    /** Front of the counter first, the rest behind them, out from it a metre each. */
    private float[] spot(Counter c, int i) {
        Furniture f = c.f; float[] o = f.front(); float out = half(f) + .5f + i * 1.05f;
        for (float side : new float[]{0, .8f, -.8f, 1.6f, -1.6f}) { float x = f.x + o[0] * out - o[1] * side, z = f.z + o[1] * out + o[0] * side; if (g.vox.navigation.validPoint(x, f.floor, z, d -> false)) return new float[]{x, f.floor, z}; }
        return new float[]{f.x + o[0] * (half(f) + .5f), f.floor, f.z + o[1] * (half(f) + .5f)};
    }
    private float[] behind(Counter c) {
        Furniture f = c.f; float[] o = f.front(); float out = half(f) + .5f;
        for (float side : new float[]{0, 1, -1, 2, -2}) { float x = f.x - o[0] * out - o[1] * side, z = f.z - o[1] * out + o[0] * side; if (g.vox.navigation.validPoint(x, f.floor, z, d -> false)) return new float[]{x, f.floor, z}; }
        return null;
    }
    private boolean fit(Npc n) { return n.alive && n.loaded && !n.reacting && n.ragdoll == 0 && n.restraint == 0 && n.fightTarget == 0 && n.fearOf == 0 && n.duty == null && !g.law.inCustody(n); }

    void update() {
        for (Counter c : counters.values()) {
            if (c.line.isEmpty()) { if (c.server != null) letGo(c); continue; }
            for (Ticket t : List.copyOf(c.line)) {
                boolean him = t.who == g.player;
                if (him && t.who.alive && t.who.restraint == 0 && t.who.ragdoll == 0 && g.player.cs.lastHurt < t.at && Math.hypot(g.player.x - c.f.x, g.player.z - c.f.z) < Math.max(c.f.width(), c.f.depth()) / 2 + 7) t.seen = g.time;
                if (!t.who.alive || g.time - t.seen > GONE) leave(c.f, t.who);
            }
            if (c.does.shut() != null) { c.line.clear(); letGo(c); }
            if (c.line.isEmpty()) continue;
            Actor first = c.line.getFirst().who;
            // knocked off in the middle of it: the next one takes over, the line doesn't stand there looking at his back
            if (c.server != null && (!fit(c.server) || !c.does.staff().contains(c.server))) letGo(c);
            if (c.server == null) { Npc best = null; double d = 30; for (Npc n : c.does.staff()) if (n != first && fit(n) && free(n)) { double q = n.distTo(c.f.x, c.f.z); if (q < d) { d = q; best = n; } } c.server = best; if (best != null) best.nextThink = 0; if (best == null) continue; }
            float[] s = spot(c, 0), b = behind(c); if (b == null) continue;
            boolean here = Math.hypot(first.x - s[0], first.z - s[2]) < (first == g.player ? 2.6 : .9), ready = Math.hypot(c.server.x - b[0], c.server.z - b[2]) < .9;
            if (!ready) { c.made = -1; continue; }
            if (first == g.player) {
                if (c.up) { if (g.ui == null || g.ui.screen == null) { served++; leave(c.f, first); } continue; }   // had his go
                if (c.keep < 0) { c.keep = g.time; city.say("Your turn."); }
                if (here) { c.up = true; face(c, first); c.does.player(); } else if (g.time - c.keep > KEPT) leave(c.f, first);
                continue;
            }
            if (!here) continue;
            Npc who = (Npc) first; face(c, who);
            if (c.made < 0) { c.made = g.time + MAKE; city.smart.reach(c.server, c.f, Actor.Use.TYPE, 0, Furniture.COUNTER_TOP + .06f, .1f, MAKE); }
            else if (g.time >= c.made) {
                boolean ok = c.does.serve(who); if (ok) served++;
                else if (who.distTo(g.player) < 9) g.ai.say(who, g.ai.fresh(who, "Never mind, then.", "Out of it? Fine."));
                leave(c.f, who);
            }
        }
    }
    private void face(Counter c, Actor who) { c.server.wantYaw = (float) Math.atan2(c.server.x - who.x, c.server.z - who.z); if (who instanceof Npc n) n.wantYaw = (float) Math.atan2(n.x - c.server.x, n.z - c.server.z); }
    private boolean free(Npc n) { for (Counter c : counters.values()) if (c.server == n) return false; return true; }

    /** From the work routine: he's wanted behind a counter, and that's where his feet go. */
    public boolean working(Npc n) {
        for (Counter c : counters.values()) if (c.server == n) {
            float[] b = behind(c); if (b == null) return false;
            if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            if (n.routine != null) n.routine.doing = "serving at the " + c.f.label().toLowerCase(Locale.ROOT);
            if (g.ai.brain().travel(n, b[0], b[1], b[2], false, .4f)) g.ai.desire(n, AiSystem.A_HOLD);
            return true;
        }
        return false;
    }

    /** What the player sees of it. */
    private final class Desk implements Furniture.Service {
        final String label; Desk(String label) { this.label = label; }
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            if (a != g.player) return List.of();
            if (place(f, a) >= 0) return List.of(Option.on("unqueue", "Leave line", 12, g.cfg.interactRange + 1));
            Counter c = counters.get(f); String why = c.does.shut(); if (why == null && c.line.size() >= LINE) why = "Full";
            return List.of(Option.when(why == null, "queue", label, 12, why, g.cfg.interactRange + 1));
        }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            Counter c = counters.get(f);
            if (action.equals("unqueue")) { leave(f, a); return Result.ok(); }
            if (!action.equals("queue")) return null;
            String why = c.does.shut(); if (why != null) return Result.no(why);
            if (c.line.size() >= LINE) return Result.no("Full");
            if (place(f, a) < 0) { c.line.add(new Ticket(a, g.time)); if (c.line.size() > 1) city.say("In line, " + (c.line.size() - 1) + " ahead."); }
            return Result.ok();
        }
    }

    // ------------------------------------------------------------------ the bar
    /** A drink over the bar of a place that already sells them: its shelf, its till, its staff. */
    Serving bar(String shop) {
        return new Serving() {
            private Stores.Store s() { return city.stores.get(shop); }
            @Override public String shut() { return s() == null || !city.trade.open(shop) ? "Closed" : staff().isEmpty() ? "Nobody serving" : null; }
            @Override public List<Npc> staff() { var l = new ArrayList<Npc>(); var p = DevCity.placeOrNull(shop); for (long id : city.staffOf(s())) if (g.actor(id) instanceof Npc n && fit(n) && n.routine != null && n.routine.onShift(g.state.hourOfDay()) && p != null && p.inside(n.x, n.z)) l.add(n); return l; }
            @Override public boolean serve(Npc n) {
                String sku = drink(n, shop); if (sku == null || city.trade.sell(n, shop, sku, 1) != null) return false;
                n.hunger = Math.max(0, n.hunger - CityItems.NUTRITION.getOrDefault(sku, 0f));
                if (n.routine != null) { var seat = g.ai.brain().seatNear(n, n.x, n.y, n.z, 12, true); n.routine.beatSeat = seat == null ? 0 : seat.id; n.routine.beatX = Float.NaN; n.routine.eatingUntil = g.time + 16; n.routine.lastDrink = g.state.minutes; }
                g.state.commit("NpcDrink", n.id, 0, DevCity.CITY, 0, n.name + " had a " + sku + " at the bar");
                return true;
            }
            @Override public void player() { if (g.ui != null) g.ui.openScreen(new dark.ui.CounterScreen(g, shop)); }
        };
    }
    /** What there is to drink that they can pay for. Null: nothing. */
    public String drink(Npc n, String shop) {
        Stores.Store s = city.stores.get(shop); if (s == null) return null;
        return s.lines.values().stream().filter(l -> l.def() != null && CityItems.drink(l.def()) && l.qty > 0 && city.money.tax.total(city.stores.quote(s, n.id, l, 1)) <= city.trade.purse(n))
                .min(Comparator.comparingDouble(l -> g.roll(n.id, l.sku.hashCode()))).map(l -> l.sku).orElse(null);
    }
    void bind() {
        counters.clear();
        Furniture bar = CityFixtures.FURNITURE.get("restaurant/Bar"); if (bar != null) open(bar, "Order", bar("restaurant"));
    }
}
