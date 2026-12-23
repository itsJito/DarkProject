package dark.role;

import dark.City;
import dark.econ.Money;
import dark.econ.Trade;
import dark.item.CityItems;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.objects.Container;

/**
 * Howard: a crew that works till eleven at night has to eat something. When the crate's nearly out of food, one of them
 * who isn't busy gets cash off the club, walks to the store, buys what it'll run to, and carries it back. Real food, real
 * money: he gets nicked on the way, it's gone with him, and the next one goes. Club's skint? They go hungry.
 */
public final class Grub {
    public static final String ERRAND = "getting food in for the crew";
    /** How much of the pot goes on sandwiches at most, how many one person carries, and how long a trip can take (game minutes). */
    private static final int SHARE = 4, ARMFUL = 12;
    private static final double TOO_LONG = 120, AGAIN = 20;
    /** Metres on foot in a game minute. */
    private static final double PACE = 4;
    private static final class Run { long who, cash; int step, got; double at, since; }
    private final Rpg g; private final City city;
    private final Map<Long, Run> runs = new HashMap<>(); private final Map<Long, Double> next = new HashMap<>();
    private double looked = -1;
    /** For the checks. */
    public int sent, home, lost, skint; public final List<String> told = new ArrayList<>();
    /** By crew: trips, and what they cost the club after the change. */
    public final Map<String, long[]> spent = new TreeMap<>();
    public final Map<String, Long> opened = new TreeMap<>();
    public Grub(Rpg g, City city) { this.g = g; this.city = city; }

    /** On the way back with it: what the hand shows. Only a look, there's no parcel in his pockets for a copper to find. */
    public static boolean carrying(Npc n) { return n.duty != null && ERRAND.equals(n.duty.why) && !foods(n).isEmpty(); }
    public boolean running(long who) { for (Run r : runs.values()) if (r.who == who) return true; return false; }
    private static boolean food(ItemDef d) { return CityItems.NUTRITION.getOrDefault(d.id, 0f) >= .25f; }
    public int left(Compounds.Operation op) {
        int k = 0; for (Container c : op.site.stores) if (!c.removed) for (ItemStack s : c.contents.stacks()) if (s != null && food(s.def)) k += s.amount;
        return k;
    }
    private Compounds.Operation at(Npc n) { return n.routine == null || !n.routine.working(g.state.hourOfDay()) ? null : city.compounds.of(n.id); }
    /** At work, and there's something in the crate. */
    public boolean has(Npc n) { var op = at(n); return op != null && op.life == Compounds.Life.OPERATING && !running(n.id) && left(op) > 0; }
    public boolean take(Npc n) {
        if (!has(n)) return false;
        for (Container c : at(n).site.stores) if (!c.removed) for (ItemStack s : c.contents.stacks()) if (s != null && food(s.def)) { ItemDef d = s.def; if (c.contents.remove(d, 1) == null) continue; g.state.burn(d, 1); return true; }
        return false;
    }
    public void clear() { runs.clear(); next.clear(); }

    /** Every half second watched, every step skipped. */
    public void update() {
        if (!city.trade.away) { if (g.time < looked) return; looked = g.time + .5; }
        for (var s : city.compounds.sites) if (s.op != null) { if (s.op.operator != null) opened.putIfAbsent(pot(s.op), city.ledger.balance(pot(s.op))); Run r = runs.get(s.op.id); if (r == null) send(s.op); else go(s.op, r); }
    }
    private void send(Compounds.Operation op) {
        double now = g.state.minutes, h = g.state.hourOfDay();
        if (op.life != Compounds.Life.OPERATING || op.operator == null || now < next.getOrDefault(op.id, 0d) || op.mood != Compounds.Mood.ROUTINE || op.hit != null || h > 19 || !city.trade.open("store")) return;
        int left = left(op); if (left >= Math.max(2, op.staff.size() / 2)) return;
        String pot = pot(op); var line = line(); if (!city.ledger.has(pot) || line == null) return;
        List<Npc> free = new ArrayList<>(); int in = 0;
        for (long id : op.staff) if (g.actor(id) instanceof Npc n && fit(n) && n.routine != null && n.routine.working(h)) {
            boolean here = !n.loaded || city.trade.away || op.site.holds(n.x, n.z) && op.quiet(n); if (!here) continue;
            in++; if ((op.job == null || op.job.worker != id) && n.fightTarget == 0 && g.time >= n.routine.eatingUntil && (!n.loaded || city.trade.away || op.graft(n))) free.add(n);
        }
        // somebody stays and minds the place
        if (free.isEmpty() || in < 2) return;
        var store = city.stores.get("store"); int want = Math.min(Math.min(ARMFUL, op.staff.size() * 2 - left), line.qty); long most = city.ledger.balance(pot) / SHARE;
        Npc n = free.get((int) Math.floorMod((long) (now / 1440) * 7 + op.id, (long) free.size()));
        while (want > 1 && cost(store, n, line, want) > most) want--;
        if (want < 2) { skint++; next.put(op.id, now + 240); return; }
        Run r = new Run(); r.who = n.id; r.cash = cost(store, n, line, want); r.got = want; r.since = now; r.at = now + walk(op) / PACE;
        if (!city.ledger.transfer(pot, Money.pocket(n.id), r.cash, "cash for the crew's food", city.ledger.newEvent())) return;
        runs.put(op.id, r); sent++; long[] t = spent.computeIfAbsent(pot, k -> new long[2]); t[0]++; t[1] += r.cash; op.note(now, n.name + " went out for food, $" + r.cash);
    }
    private void go(Compounds.Operation op, Run r) {
        double now = g.state.minutes; Npc n = g.actor(r.who) instanceof Npc x ? x : null;
        if (n == null || !fit(n) || now - r.since > TOO_LONG || op.life == Compounds.Life.WITHDRAWN) { done(op, r, now + AGAIN); lost++; op.note(now, (n == null ? "somebody" : n.name) + " never came back with the food"); return; }
        float[] till = Trade.till("store"); Container c = shelf(op); if (till == null || c == null) { done(op, r, now + 240); return; }
        if (n.loaded && !city.trade.away) {
            if (n.fightTarget != 0 || n.hunt != null || n.reacting || n.fearOf != 0) return;   // busy staying alive. The food can wait
            float x = r.step == 0 ? till[0] : c.x, y = r.step == 0 ? till[1] : op.site.floor, z = r.step == 0 ? till[2] : c.z;
            if (Math.hypot(n.x - x, n.z - z) > 1.9) {
                if (n.duty == null || !n.duty.why.equals(ERRAND) || Math.hypot(n.duty.x - x, n.duty.z - z) > .5) {
                    if (n.duty != null && n.duty.incident != op.id) return;   // the police want a word, or somebody does
                    n.duty = new Duty(Duty.Kind.EVENT, op.id, x, y, z, false, g.time + 600, ERRAND); n.duty.within = 1.4f; n.nextThink = 0;
                }
                r.at = Math.max(r.at, now + Math.hypot(n.x - x, n.z - z) / PACE); return;
            }
        } else if (now < r.at) return;
        if (r.step == 0) {
            // nobody sees a sandwich buy itself
            if (!n.loaded && !city.trade.away && Math.hypot(till[0] - g.player.x, till[2] - g.player.z) < 60) { r.at = now + 5; return; }
            var line = line(); long had = city.money.pocketOf(n.id); int want = line == null ? 0 : Math.min(r.got, line.qty);
            Trade.No why = want == 0 ? Trade.No.SOLD_OUT : city.trade.sell(n, "store", line.sku, want);
            if (why != null) { back(op, n, r.cash); told.add(n.name + " " + why); done(op, r, now + 60); if (n.duty != null && n.duty.why.equals(ERRAND)) n.duty = null; return; }
            back(op, n, r.cash - (had - city.money.pocketOf(n.id)));
            ItemDef d = rpg.item.Items.find(line.sku); r.got = 0; for (int k = 0; k < want; k++) if (n.store(new ItemStack(d, 1))) { g.state.mint(d, 1); r.got++; }
            r.step = 1; r.at = now + walk(op) / PACE; r.cash = 0;
            if (n.loaded && !city.trade.away && n.speech == null) g.ai.say(n, g.ai.fresh(n, "That's the lads fed.", "Keep the bag."));
        } else {
            int put = 0; for (ItemDef d : foods(n)) for (int k = n.count(d); k > 0; k--) { ItemStack one = new ItemStack(d, 1); boolean in = false; for (Container q : op.site.stores) if (!q.removed && q.contents.add(one)) { in = true; break; } if (!in) break; n.takeItems(d, 1); put++; }
            home++; op.note(now, n.name + " came back with " + put + " to eat"); told.add(n.name + " put down " + put);
            if (n.duty != null && n.duty.why.equals(ERRAND)) { n.duty = null; n.nextThink = 0; }
            done(op, r, now + 60);
        }
    }
    private static Set<ItemDef> foods(Npc n) { Set<ItemDef> s = new LinkedHashSet<>(); for (ItemStack i : n.inv.stacks()) if (i != null && food(i.def)) s.add(i.def); return s; }
    private void done(Compounds.Operation op, Run r, double when) { runs.remove(op.id); next.put(op.id, when); }
    /** The change goes back in the pot. */
    private void back(Compounds.Operation op, Npc n, long change) { change = Math.min(change, city.money.pocketOf(n.id)); if (change > 0 && city.ledger.transfer(Money.pocket(n.id), pot(op), change, "change from the crew's food", city.ledger.newEvent())) spent.computeIfAbsent(pot(op), k -> new long[2])[1] -= change; }
    private boolean fit(Npc n) { return n.alive && !g.law.inCustody(n) && n.restraint == 0 && !city.recovery.isDowned(n) && !city.apprehension.surrendered(n.id); }
    private static String pot(Compounds.Operation op) { return "org:" + op.operator.name().toLowerCase(Locale.ROOT); }
    private Container shelf(Compounds.Operation op) { for (Container c : op.site.stores) if (!c.removed) return c; return null; }
    private double walk(Compounds.Operation op) { float[] t = Trade.till("store"); return t == null ? 0 : (Math.abs(t[0] - op.site.cx()) + Math.abs(t[2] - op.site.cz())); }
    private dark.econ.Stores.Line line() {
        dark.econ.Stores.Line best = null; var s = city.stores.get("store");
        if (s != null) for (var l : s.lines.values()) if (l.qty > 0 && CityItems.NUTRITION.getOrDefault(l.sku, 0f) >= .25f && rpg.item.Items.find(l.sku) != null && (best == null || l.price < best.price)) best = l;
        return best;
    }
    private long cost(dark.econ.Stores.Store s, Npc n, dark.econ.Stores.Line l, int k) { return city.money.tax.total(city.stores.quote(s, n.id, l, k)); }
}
