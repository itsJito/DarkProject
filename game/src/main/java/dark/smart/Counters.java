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
        /** How long theirs takes (s, under nought: the usual), and starting on it. False: nothing special, hands on the counter will do. */
        default float makes(Actor who) { return -1; }
        default boolean begin(Npc server, Actor who) { return false; }
        /** Something's being made for the player and he's still stood there. */
        default boolean busy(Actor who) { return false; }
        /** Nobody in front of them. True: they've found something to do. */
        default boolean chores(Npc n) { return false; }
        /** Chris: nobody behind it and nobody coming. Simon, your bar only looked like this. */
        default boolean self() { return false; }
        /** Where along it the work gets done (world x, z). Null: the middle. */
        default float[] at() { return null; }
        /** What they've brought to the counter. Null: this isn't that sort of counter. */
        default List<rpg.item.ItemDef> goods(Actor who) { return null; }
        /** The player's money for what's on the counter. Null: paid. */
        default String charge() { return null; }
    }
    /** How long making one takes, how long they'll stand in line, how long the player's place is kept once it's his (s). */
    private static final float MAKE = 3.6f, PATIENCE = 45, KEPT = 12;
    private static final int LINE = 5;
    /** Not heard from for this long: they've left, however that came about (s). */
    private static final double GONE = 1.5;

    private static final class Ticket { Runnable go; boolean behind; final Actor who; final double at; float longer; double seen, turn = -1, given = -1; float x, z; Ticket(Actor who, double now) { this.who = who; at = seen = now; } }
    /** Something somebody's put down to pay for. */
    public record Laid(rpg.item.ItemDef def, float x, float y, float z) {}
    private static final class Counter {
        final Furniture f; final Serving does; final List<Ticket> line = new ArrayList<>(); Npc server; double made = -1; boolean up; double keep = -1; float[][] lane; int step; List<Laid> laid = List.of(); double heldSince = -1, clearAt = -99, asked = -99; float[] beside; public Actor gone;
        Counter(Furniture f, Serving does) { this.f = f; this.does = does; }
    }
    private final Rpg g; private final City city;
    private final Map<Furniture, Counter> counters = new LinkedHashMap<>();
    public int served, walked;
    public final List<Bar> bars = new ArrayList<>();
    public Bar barOf(String shop) { for (Bar b : bars) if (b.shop.equals(shop)) return b; return null; }
    Counters(Rpg g, City city) { this.g = g; this.city = city; }

    /** Chris: a till that's got its own prompts keeps them. This only does the line. */
    private final Map<String, Furniture> desks = new HashMap<>();
    void open(Furniture f, Checkout till) { counters.put(f, new Counter(f, till)); desks.put(till.shop, f); }
    public Furniture desk(String shop) { return desks.get(shop); }
    /** The player's in the line, and what happens when it's his go. Null: he is. */
    public String join(Furniture f, Runnable go) {
        Counter c = counters.get(f); String why = c.does.shut(); if (why != null) return why;
        int i = place(f, g.player); if (i >= 0) { c.line.get(i).go = go; return null; }
        ahead(c, go); return null;
    }
    /** Somebody's being seen to right now, hands on it, money out. Stood waiting isn't that. */
    private static boolean busy(Counter c) { return !c.line.isEmpty() && (c.step > 0 || c.made >= 0); }
    public boolean busy(Furniture f) { Counter c = counters.get(f); return c != null && busy(c); }
    /** Chris: the player's next, ahead of everybody who's only standing there. I'd be furious too */
    private void ahead(Counter c, Runnable go) { Ticket t = new Ticket(g.player, g.time); t.go = go; t.behind = busy(c); c.keep = -1; c.line.add(t.behind ? 1 : 0, t); }
    void open(Furniture f, String label, Serving does) { counters.put(f, new Counter(f, does)); f.service = new Desk(label); }
    void clear() { for (Counter c : counters.values()) { c.line.clear(); letGo(c); } for (Bar b : bars) b.clear(); }
    /** Whoever's at the front, and how long anybody's been stood in it (s, under nought: they aren't). */
    public Actor front(Furniture f) { Counter c = counters.get(f); return c == null || c.line.isEmpty() ? null : c.line.getFirst().who; }
    public double waited(Furniture f, Actor a) { Counter c = counters.get(f); int i = place(f, a); return i < 0 ? -1 : g.time - c.line.get(i).at; }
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
        if (i < 0) { if (c.line.size() >= LINE) return null; Ticket fresh = new Ticket(n, g.time); fresh.longer = c.line.size() * Math.max(0, c.does.makes(n) + 3); c.line.add(fresh); i = c.line.size() - 1; }   // five deep at a bar, he can count. He knows it takes longer than a coffee
        Ticket t = c.line.get(i); t.seen = g.time;
        if (g.time - t.at > PATIENCE + t.longer && c.made < 0) { leave(f, n); walked++; if (n.distTo(g.player) < 9) g.ai.say(n, c.does.self() ? g.ai.fresh(n, "Forget it.", "What's he doing, applying for a mortgage?") : g.ai.fresh(n, "Forget it.", "I haven't got all day.", "Does anybody work here?")); return null; }
        // Chris: the spot's his when it's empty, not when it's paid for. Till then everybody's one back
        if (i == 0 && !held(c)) { if (t.given < 0) t.given = g.time; return c.beside != null ? c.beside : spot(c, 0); }
        return spot(c, c.line.getFirst().who instanceof Npc && held(c) ? i + 1 : i);
    }
    /** Somebody else's body is on the front spot, or only just off it. */
    private boolean held(Counter c) { return c.heldSince >= 0 || g.time < c.clearAt; }
    /** For the checks: who's stood where the next one should be. Null: nobody. */
    public Actor onSpot(Furniture f) { Counter c = counters.get(f); return c == null || c.line.isEmpty() ? null : onSpot(c, c.line.getFirst().who); }
    private Actor onSpot(Counter c, Actor but) {
        float[] s = spot(c, 0); Actor best = null; double d = CLEAR; for (Actor a : g.actors()) if (a != but && a != c.server && a.alive && !(a instanceof rpg.animal.Animal) && Math.abs(a.y - s[1]) < 1.2) { double q = Math.hypot(a.x - s[0], a.z - s[2]); if (q < d && !behind(c, a)) { d = q; best = a; } } return best;
    }
    private boolean behind(Counter c, Actor a) { float[] o = out(c.f); return (a.x - c.f.x) * o[0] + (a.z - c.f.z) * o[1] < 0; }
    /** Hoodie's rule: clear of it by this much (m), then the next one takes a moment to notice, like people do. */
    private static final float CLEAR = .9f; private static final double CAMPING = 5, LOITER = 2;
    private void spots(Counter c) {
        Actor first = c.line.getFirst().who, on = onSpot(c, first);
        if (on == null) { if (c.heldSince >= 0) { c.heldSince = -1; c.clearAt = g.time + .3 + .3 * g.roll(first.id, (long) g.time); } if (g.time > c.clearAt + 1 && c.made < 0 && c.step == 0) c.beside = null; return; }
        if (c.beside != null) { c.heldSince = -1; c.clearAt = -99; return; }   // going round him
        if (c.heldSince < 0) c.heldSince = g.time; double t = g.time - c.heldSince;
        if (on == g.player) { if (t > CAMPING && first instanceof Npc n) { if (n.speech == null) g.ai.say(n, g.ai.fresh(n, "You done? I'll go round, then.", "Don't mind me.", "Some of us are buying something.")); c.beside = aside(c); } }
        else if (t > LOITER && place(c.f, on) < 0 && on instanceof Npc n && n.duty == null && g.time - c.asked > 4) { c.asked = g.time; clear(n, c.f, out(c.f)); }
    }
    /** Next to the spot, along the counter, if there's room to stand. */
    private float[] aside(Counter c) { float[] s = spot(c, 0), o = out(c.f); for (float by : new float[]{1, -1, 1.4f, -1.4f}) { float[] to = foot(s[0] - o[1] * by, s[1], s[2] + o[0] * by); if (to != null && g.vox.navigation.validLeg(s[0], s[1], s[2], to[0], to[1], to[2], d -> d.open)) return to; } return null; }
    /** For the checks: when he was given the spot (-1: he hasn't been). */
    public double given(Furniture f, Actor a) { Counter c = counters.get(f); int i = place(f, a); return i < 0 ? -1 : c.line.get(i).given; }
    public void leave(Furniture f, Actor a) { Counter c = counters.get(f); if (c == null) return; int i = place(f, a); if (i < 0) return; c.line.remove(i); if (i == 0) letGo(c); if (a instanceof Npc n) n.nextThink = 0; }
    private void letGo(Counter c) { c.beside = null; c.step = 0; c.laid = List.of(); c.made = -1; c.up = false; c.keep = -1; if (c.server != null) { c.server.letGo(g.time); c.server.nextThink = 0; } c.server = null; }

    /** The side the customers stand. Half the counters in town were put down back to front, so the place says, not the furniture. */
    public float[] out(Furniture f) {
        float[] o = f.front(); if (counters.get(f) instanceof Counter m && m.does.self()) return o; for (var p : dark.world.DevCity.PLACES) if (p.inside(f.x, f.z)) { float[] c = p.points.get("customer"); if (c != null && Math.hypot(c[0] - f.x, c[2] - f.z) < 6 && (c[0] - f.x) * o[0] + (c[2] - f.z) * o[1] < 0) return new float[]{-o[0], -o[1]}; } return o;
    }
    private static float half(Furniture f) { return (f.facing % 2 == 0 ? f.depth() : f.width()) / 2; }
    /** Front of the counter first, the rest behind them, out from it a metre each. */
    private float[] spot(Counter c, int i) {
        // laid out fresh whenever somebody starts one, so a moved table doesn't leave them queuing through it
        if (c.lane == null || c.line.size() <= 1 && i == 0) c.lane = lane(c.f);
        if (i < c.lane.length) return c.lane[i];
        Furniture f = c.f; float[] o = out(f); float near = half(f) + .5f, out = near + i * 1.05f;
        for (float side : new float[]{0, .8f, -.8f, 1.6f, -1.6f}) { float x = f.x + o[0] * out - o[1] * side, z = f.z + o[1] * out + o[0] * side; if (g.vox.navigation.validPoint(x, f.floor, z, d -> false)) return new float[]{x, f.floor, z}; }
        // a table in the way: along the counter then, elbow to elbow, like in any bar
        for (int k = i; k < i + 8; k++) { float side = (k % 2 == 0 ? 1 : -1) * (k + 1) / 2 * .95f, x = f.x + o[0] * near - o[1] * side, z = f.z + o[1] * near + o[0] * side; if (g.vox.navigation.validPoint(x, f.floor, z, d -> false)) return new float[]{x, f.floor, z}; }
        return new float[]{f.x + o[0] * near, f.floor, f.z + o[1] * near};
    }
    /** Chris: an actual line. Straight back if there's room, else along the counter, and it only turns a corner when it has to. It used to scatter them round the furniture like dropped change. */
    private float[][] lane(Furniture f) {
        float[] o = out(f); float near = half(f) + .5f; float[] first = null;
        float mid = middle(f), aside = mid > 0 ? mid - .55f : mid < 0 ? mid + .55f : 0;   // beside the till, not nose to nose with it
        for (float by : new float[]{0, .8f, -.8f, 1.6f, -1.6f}) { float side = aside + by, x = f.x + o[0] * near - o[1] * side, z = f.z + o[1] * near + o[0] * side; first = foot(x, f.floor, z); if (first != null) break; }
        if (first == null) return new float[0][];
        float[][] ways = {o, {-o[1], o[0]}, {o[1], -o[0]}}; List<float[]> best = List.of(); float score = -1;
        for (int w = 0; w < ways.length; w++) {
            var l = new ArrayList<float[]>(); l.add(first); int way = w, turns = 0;
            while (l.size() < LINE) {
                float[] at = null; for (int k = 0; k < ways.length && at == null; k++) { int go = (way + k) % ways.length; at = next(l, ways[go]); if (at != null && k > 0) { way = go; turns++; } }
                if (at == null) break; l.add(at);
            }
            float q = l.size() * 10 - turns * 3 - w * .1f; if (q > score) { score = q; best = l; }
        }
        return best.toArray(new float[0][]);
    }
    /** Somewhere to stand there, a step up or down if that's how the ground goes. Paradiso has hills, apparently. */
    private float[] foot(float x, float y, float z) { for (float up : new float[]{0, 1, -1}) if (g.vox.navigation.validPoint(x, y + up, z, d -> false)) return new float[]{x, y + up, z}; return null; }
    private float[] next(List<float[]> l, float[] way) {
        float[] a = l.getLast(); float x = a[0] + way[0] * 1.05f, z = a[2] + way[1] * 1.05f; float[] to = foot(x, a[1], z); float up = to == null ? 0 : Math.max(a[1], to[1]) + .6f;
        if (to == null || !g.vox.clear(a[0], up, a[2], x, up, z)) return null;
        for (float[] b : l) if (Math.hypot(b[0] - x, b[2] - z) < .9) return null;
        return to;
    }
    /** For the checks: where the so-manyth in line stands. */
    public float[] lineSpot(Furniture f, int i) { return spot(counters.get(f), i); }
    /** What they look at while they wait: the back of the next head, or the counter. */
    public float[] ahead(Furniture f, Actor a) { Counter c = counters.get(f); int i = place(f, a); return i < 1 ? new float[]{f.x, f.floor, f.z} : new float[]{c.line.get(i - 1).who.x, f.floor, c.line.get(i - 1).who.z}; }
    /** How far along from the middle the till is. */
    private float middle(Furniture f) { Counter c = counters.get(f); float[] at = c == null ? null : c.does.at(), o = out(f); return at == null ? 0 : -(at[0] - f.x) * o[1] + (at[1] - f.z) * o[0]; }
    /** Where whoever's serving on this one stands. Bar had its own idea, a metre off, and every step she took towards it threw the drink away. */
    public float[] post(Furniture f) { Counter c = counters.get(f); return c == null ? null : behind(c); }
    private float[] behind(Counter c) {
        Furniture f = c.f; float[] o = out(f); float out = half(f) + .5f, mid = middle(f);
        for (float by : new float[]{0, .5f, -.5f, 1, -1, 2, -2}) { float side = mid + by, x = f.x - o[0] * out - o[1] * side, z = f.z - o[1] * out + o[0] * side; if (g.vox.navigation.validPoint(x, f.floor, z, d -> false)) return new float[]{x, f.floor, z}; }
        return null;
    }
    private boolean fit(Npc n) { return n.alive && n.loaded && !n.reacting && n.ragdoll == 0 && n.restraint == 0 && n.fightTarget == 0 && n.fearOf == 0 && n.duty == null && !g.law.inCustody(n); }

    void update() {
        for (Bar b : bars) b.update();
        for (Counter c : counters.values()) {
            if (c.line.isEmpty()) { if (c.server != null) letGo(c); continue; }
            for (Ticket t : List.copyOf(c.line)) {
                boolean him = t.who == g.player;
                if (him && t.who.alive && t.who.restraint == 0 && t.who.ragdoll == 0 && g.player.cs.lastHurt < t.at && Math.hypot(g.player.x - c.f.x, g.player.z - c.f.z) < Math.max(c.f.width(), c.f.depth()) / 2 + 7) t.seen = g.time;
                // Chris: he's talking to you and he hasn't moved. That's not leaving, that's manners
                if (t.who instanceof Npc n && n.alive && g.ui != null && g.ui.dialogWith(n.id)) { float[] s = spot(c, c.line.indexOf(t)); if (n.distTo(s[0], s[2]) < 2) t.seen = g.time; }
                if (!t.who.alive || g.time - t.seen > GONE) { if (dark.ai.Nightlife.trace) System.out.printf(Locale.ROOT, "      (bar) %.1f %s not heard from for %.1f s, out of the line%n", g.time, t.who.name, g.time - t.seen); leave(c.f, t.who); }
            }
            if (c.does.shut() != null) { if (dark.ai.Nightlife.trace) System.out.printf(Locale.ROOT, "      (bar) %.1f %s, everybody out of the line%n", g.time, c.does.shut()); c.line.clear(); letGo(c); }
            if (c.line.isEmpty()) continue;
            Actor first = c.line.getFirst().who; spots(c); if (first == g.player && !held(c) && c.line.getFirst().given < 0) c.line.getFirst().given = g.time;
            if (c.does.self()) { helps(c, c.line.getFirst()); continue; }
            // knocked off in the middle of it: the next one takes over, the line doesn't stand there looking at his back
            if (c.server != null && (!fit(c.server) || !c.does.staff().contains(c.server))) letGo(c);
            if (c.server == null) { float[] at = behind(c); Npc best = null; double d = 30; for (Npc n : c.does.staff()) if (n != first && fit(n) && free(n)) { double q = at == null ? n.distTo(c.f.x, c.f.z) : n.distTo(at[0], at[2]); if (q < d) { d = q; best = n; } } c.server = best; if (best != null) best.nextThink = 0; if (best == null) continue; }
            float[] s = c.beside != null ? c.beside : spot(c, 0), b = behind(c); if (b == null) continue;
            // Chris: whoever's stood at the till works the till. I had two of them side by side, one couldn't get to it and the other wasn't asked. So, a normal shop
            if (c.step == 0 && c.made < 0 && Math.hypot(c.server.x - b[0], c.server.z - b[2]) >= .9) for (Npc n : c.does.staff()) if (n != c.server && n != first && fit(n) && free(n) && n.distTo(b[0], b[2]) < .9) { c.server.nextThink = 0; c.server = n; n.nextThink = 0; break; }
            boolean here = (c.step > 0 || c.made >= 0 || c.up || !held(c)) && Math.hypot(first.x - s[0], first.z - s[2]) < (first != g.player ? .9 : c.line.getFirst().behind ? 1 : 2.6), ready = Math.hypot(c.server.x - b[0], c.server.z - b[2]) < .9;
            if (!ready) { if (dark.ai.Nightlife.trace && c.made >= 0) System.out.printf(Locale.ROOT, "      (bar) %s walked off in the middle of it, %.2f m%n", c.server.name, Math.hypot(c.server.x - b[0], c.server.z - b[2])); c.made = -1; c.step = 0; c.laid = List.of(); continue; }
            if (c.step > 0) { ring(c, first); continue; }
            if (first == g.player) {
                if (c.up) { if (c.does.busy(first)) { face(c, first); continue; } if (g.ui == null || g.ui.screen == null) { served++; leave(c.f, first); } continue; }   // had his go
                if (c.keep < 0) { c.keep = g.time; if (g.time - c.line.getFirst().at > 1.5) city.say("Your turn."); }
                if (here) { c.up = true; face(c, first); Runnable go = c.line.getFirst().go; if (go != null) go.run(); else if (c.does.goods(first) != null) { c.up = false; ring(c, first); } else c.does.player(); } else if (g.time - c.keep > KEPT) leave(c.f, first);
                continue;
            }
            if (!here) continue;
            Npc who = (Npc) first; face(c, who); if (c.does.goods(who) != null) { ring(c, who); continue; }
            if (c.made < 0) { float s0 = c.does.makes(who); c.made = g.time + (s0 < 0 ? MAKE : s0); if (!c.does.begin(c.server, who)) city.smart.reach(c.server, c.f, Actor.Use.TYPE, 0, Furniture.COUNTER_TOP + .06f, .1f, MAKE); }
            else if (g.time >= c.made) {
                boolean ok = c.does.serve(who); if (ok) served++;
                else if (who.speech == null && who.distTo(g.player) < 9) g.ai.say(who, g.ai.fresh(who, "Never mind, then.", "Out of it? Fine."));
                leave(c.f, who); clear(who, c.f, out(c.f));
            }
        }
    }
    /** Chris: down it goes, she rings it up, money across, pick it up, go. It used to be one line of code and the drawer opening by itself, very haunted. */
    private static final double DOWN = SmartObjects.TAKE, RING = 1, STUCK = 4;
    private void ring(Counter c, Actor who) {
        Furniture f = c.f; float[] o = out(f), at = c.does.at(); if (c.step == 0) { c.step = 1; c.made = g.time; put(c, who, o); return; }
        double t = g.time - c.made; c.line.getFirst().seen = g.time; face(c, who);
        // walked off with his shopping, or got dragged off
        if (Math.hypot(who.x - f.x, who.z - f.z) > Math.max(f.width(), f.depth()) / 2 + 1.6 || who.ragdoll != 0 || who.restraint != 0 || who.cs.lastHurt > c.made) { leave(f, who); return; }
        if (c.step == 1 && t >= DOWN) {
            c.step = 2; var l = new ArrayList<Laid>(); float side = side(f, o, who); int k = 0;
            for (var d : c.does.goods(who)) { if (k == 6) break; float s = side + (k % 3 - 1) * .2f, v = .12f + k / 3 * .18f; l.add(new Laid(d, f.x + o[0] * v - o[1] * s, f.floor + Furniture.COUNTER_TOP, f.z + o[1] * v + o[0] * s)); k++; }
            c.laid = l; who.shopping = null; if (g.sfx != null) g.sfx.play("cloth", who.x, f.floor + 1, who.z, .3f);
        } else if (c.step == 2 && t >= DOWN + .3) {
            // cash over: his hand, her hand, and it's paid when they touch
            var x = city.smart.exchange; boolean[] no = {false}; if (x.start(who, c.server, Exchange.Held.CASH, Exchange.Held.NOTHING, () -> { boolean ok = pays(c, who); if (ok) c.step = 4; else no[0] = true; if (no[0]) leave(f, who); return ok; }, () -> leave(f, who))) c.step = 3;
            else if (t > DOWN + STUCK) { if (pays(c, who)) c.step = 4; else leave(f, who); }   // can't reach each other over that counter. She still wants her five bucks
        } else if (c.step == 4 && !city.smart.exchange.on(who)) { c.step = 5; c.made = g.time; if (at != null) c.server.use(g.time, Actor.Use.TYPE, (float) RING, at[0], f.floor + Furniture.COUNTER_TOP + .2f, at[1]); }
        else if (c.step == 5 && t >= RING) {
            // and the bag back
            var d = c.laid.isEmpty() ? null : c.laid.getFirst().def(); if (d != null && city.smart.exchange.start(who, c.server, Exchange.Held.NOTHING, new Exchange.Held(new rpg.item.ItemStack(d, 1), false), () -> true, null)) { c.step = 6; c.laid = List.of(); }
            else if (d == null || t > RING + STUCK) { c.step = 6; c.laid = List.of(); }
        } else if (c.step == 6 && !city.smart.exchange.on(who)) { served++; leave(f, who); if (who instanceof Npc n) clear(n, f, o); }
    }
    private boolean pays(Counter c, Actor who) { String no = who == g.player ? c.does.charge() : c.does.serve((Npc) who) ? null : ""; if (no != null && !no.isEmpty()) city.notices.refuse(no); return no == null; }
    /** Chris: got your change? Move. Out from the counter, or round whoever's behind; he used to get boxed in at the till by the line he'd just been in. */
    private void clear(Npc n, Furniture f, float[] o) {
        float[] door = null; for (var p : dark.world.DevCity.PLACES) if (door == null && p.inside(n.x, n.z) && p.has("door")) door = p.point("door"); float q = (float) Math.PI / 2, s = door != null && -(door[0] - n.x) * o[1] + (door[2] - n.z) * o[0] < 0 ? -1 : 1;
        // sideways, the door's side first. Straight back is where everybody's standing
        for (float way : new float[]{q * s, .7f * q * s, -q * s, -.7f * q * s, .4f * q * s, -.4f * q * s}) for (float far : new float[]{2.2f, 1.5f}) {
            float cs = (float) Math.cos(way), sn = (float) Math.sin(way), dx = o[0] * cs - o[1] * sn, dz = o[0] * sn + o[1] * cs; float[] to = foot(n.x + dx * far, n.y, n.z + dz * far);
            if (to == null || !g.vox.navigation.validLeg(n.x, n.y, n.z, to[0], to[1], to[2], d -> d.open)) continue;
            boolean free = true; for (Actor a : g.actors()) if (a != n && a.alive && Math.hypot(a.x - to[0], a.z - to[2]) < .8) { free = false; break; } if (!free) continue;
            n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, to[0], to[2], Float.NaN, false, g.time + 4, "out of the line"); n.nextThink = 0; return;
        }
    }
    private float side(Furniture f, float[] o, Actor who) { float w = (f.facing % 2 == 0 ? f.width() : f.depth()) / 2 - .35f; return Math.clamp(-(who.x - f.x) * o[1] + (who.z - f.z) * o[0], -w, w); }
    private void put(Counter c, Actor who, float[] o) { float s = side(c.f, o, who); who.use(g.time, Actor.Use.SHELF, SmartObjects.TAKE + .4f, c.f.x + o[0] * .2f - o[1] * s, c.f.floor + Furniture.COUNTER_TOP + .08f, c.f.z + o[1] * .2f + o[0] * s); who.useIn = SmartObjects.TAKE - .03f; }
    /** It's on the counter, so it's not in their hand as well. */
    public boolean laid(Actor a) { for (Counter c : counters.values()) if (!c.laid.isEmpty() && c.line.getFirst().who == a) return true; return false; }
    public List<Laid> onCounters() { List<Laid> l = null; for (Counter c : counters.values()) if (!c.laid.isEmpty()) { if (l == null) l = new ArrayList<>(); l.addAll(c.laid); } return l == null ? List.of() : l; }
    /** Being served this second: stand still for it. */
    public boolean serving(Actor a) { for (Counter c : counters.values()) if (c.step > 0 && !c.line.isEmpty() && c.line.getFirst().who == a) return true; return false; }
    /** In any line, front of it included. */
    public boolean queued(Actor a) { for (Counter c : counters.values()) for (Ticket t : c.line) if (t.who == a) return true; return false; }
    /** No server: the first one up helps himself, and the rest get to watch. */
    private void helps(Counter c, Ticket t) {
        float[] s = c.beside != null ? c.beside : spot(c, 0); boolean him = t.who == g.player, here = (c.made >= 0 || c.up || !held(c)) && Math.hypot(t.who.x - s[0], t.who.z - s[2]) < (him ? 2.6 : .5);
        if (him) {
            if (c.up) { if (!c.does.busy(t.who) && (g.ui == null || g.ui.screen == null)) { served++; leave(c.f, t.who); } return; }
            if (c.keep < 0) { c.keep = g.time; if (g.time - t.at > 1) city.say("Your turn."); }
            if (here) { c.up = true; c.does.player(); } else if (g.time - c.keep > KEPT) leave(c.f, t.who);
            return;
        }
        if (!here) return;
        if (c.made < 0) { c.made = g.time + c.does.makes(t.who); c.does.begin(null, t.who); }
        else if (g.time >= c.made) { served++; leave(c.f, t.who); clear((Npc) t.who, c.f, out(c.f)); }
    }
    private void face(Counter c, Actor who) { c.server.wantYaw = (float) Math.atan2(c.server.x - who.x, c.server.z - who.z); if (who instanceof Npc n) n.wantYaw = (float) Math.atan2(n.x - c.server.x, n.z - c.server.z); }
    private boolean free(Npc n) { for (Counter c : counters.values()) if (c.server == n) return false; return true; }

    /** Somebody's stood there waiting on him. */
    public boolean wanted(Npc n) { for (Counter c : counters.values()) if (c.server == n && !c.line.isEmpty()) return true; return false; }
    /** From the work routine: he's wanted behind a counter, and that's where his feet go. */
    public boolean working(Npc n) {
        for (Counter c : counters.values()) if (c.server == n) {
            float[] b = behind(c); if (b == null) return false;
            if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            if (n.routine != null) n.routine.doing = "serving at the " + c.f.label().toLowerCase(Locale.ROOT);
            if (g.ai.brain().travel(n, b[0], b[1], b[2], false, .4f)) g.ai.desire(n, AiSystem.A_HOLD);
            return true;
        } else if (c.server == null && c.does.chores(n)) return true;
        return false;
    }

    /** What the player sees of it. */
    private final class Desk implements Furniture.Service {
        final String label; Desk(String label) { this.label = label; }
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            if (a != g.player) return List.of();
            if (place(f, a) >= 0) return List.of(Option.on("unqueue", "Leave line", 12, g.cfg.interactRange + 1));
            Counter c = counters.get(f); String why = c.does.shut(); if (why == null && c.does.self() && busy(c)) return List.of();   // his card's in it
            return List.of(Option.when(why == null, c.does.self() ? "svc" : "queue", label, 12, why, g.cfg.interactRange + 1));
        }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            Counter c = counters.get(f);
            if (action.equals("unqueue")) { leave(f, a); return Result.ok(); }
            if (!action.equals(c.does.self() ? "svc" : "queue")) return null;
            String why = c.does.shut(); if (why != null) return Result.no(why);
            if (c.does.self() && busy(c)) return Result.no(null);
            if (place(f, a) < 0) { ahead(c, null); if (c.does.self()) helps(c, c.line.getFirst()); }
            return Result.ok();
        }
    }

    // ------------------------------------------------------------------ the bar
    /** What there is to drink that they can pay for. Null: nothing. */
    public String drink(Npc n, String shop) {
        Stores.Store s = city.stores.get(shop); if (s == null) return null;
        return s.lines.values().stream().filter(l -> l.def() != null && CityItems.drink(l.def()) && !CityItems.cocktail(l.def()) && l.qty > 0 && city.money.tax.total(city.stores.quote(s, n.id, l, 1)) <= city.trade.purse(n))
                .min(Comparator.comparingDouble(l -> g.roll(n.id, l.sku.hashCode()))).map(l -> l.sku).orElse(null);
    }
    /** Who's where in the line, for the log. */
    public String line(Furniture f) {
        Counter c = counters.get(f); if (c == null) return "no counter"; float[] b = behind(c); var s = new StringBuilder(c.server == null ? "nobody serving" : c.server.name + (b == null ? " with nowhere to stand" : String.format(Locale.ROOT, " %.2f m off the spot", c.server.distTo(b[0], b[2]))));
        for (int i = 0; i < c.line.size(); i++) { float[] p = spot(c, i); s.append(String.format(Locale.ROOT, "; %d %s %.2f m off (%.1f, %.1f)", i, c.line.get(i).who.name, c.line.get(i).who.distTo(p[0], p[2]), p[0], p[2])); } return s.append(String.format(Locale.ROOT, "; made in %.1f", c.made - g.time)).toString();
    }
    void bind() {
        counters.clear(); desks.clear();
        bars.clear(); for (String shop : city.stores.stores.keySet()) if (CityFixtures.FURNITURE.get(shop + "/Bar") instanceof Furniture bar) { var b = new Bar(g, city, shop, bar); bars.add(b); open(bar, "Order", b); }   // anywhere with a bar and a stock room
        for (var e : CityFixtures.FURNITURE.entrySet()) if (e.getKey().endsWith("/ATM")) open(e.getValue(), "Bank", new Cashpoint(g, city, e.getValue()));
        for (String shop : city.stores.stores.keySet()) { Furniture till = city.services.tillOf(shop); if (till != null) open(till, new Checkout(g, city, shop, till)); }
    }
}
