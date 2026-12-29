package dark.econ;

import dark.City;
import dark.ai.Residents;
import dark.ai.Routine;
import dark.item.CityItems;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Brain;
import rpg.ai.Npc;

/**
 * Howard: buying things. One till, one set of questions, asked in the same order whether anybody's watching or not: is it
 * open, is somebody serving, is there any left, can they pay. A no gets counted, and whoever got it does something about it.
 */
public final class Trade {
    public enum No { SHUT, NOBODY, SOLD_OUT, BROKE }
    /** One shop's book: what went, when, and who got turned away for what. */
    public static final class Book { public int sold; public long money; public final int[] hours = new int[24]; public final int[][] no = new int[No.values().length][24]; public final Set<Long> buyers = new HashSet<>(); public final List<Set<Long>> turned = List.of(new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>()); }
    public enum Want { GROCERIES, DINNER, CLOTHES, TREAT }
    /** Something somebody means to go out and buy today. */
    public static final class Errand { public Want want; public String shop; public double at; public long budget; public int tries; public double since = Double.NaN; int day, shutAt = -1; }

    /** A bag of shopping, and when it's time for another (portions). */
    static final int BAG = 5, LOW = 3;
    /** How long they give it before trying again, and how long they stay off a shop that let them down (game minutes). */
    static final double LATER = 120, HUNGRY = 60, SULK = 240;
    public static final String HOME = "home";
    /** Shops with people in them, who have to be in to take a delivery. */
    private static final Set<String> MANNED = Set.of("diner", "restaurant", "store", "jeweler", "gunstore");

    private final Rpg g; private final City city;
    public final Map<String, Book> books = new TreeMap<>();
    /** What the ones who got a no did next. */
    public final Map<String, Integer> next = new TreeMap<>();
    /** Portions in the cupboard at home, once it's not what they started with. */
    private final Map<Long, Integer> larder = new HashMap<>();
    /** The last day each of them did their shopping. */
    private final Map<Long, Integer> done = new HashMap<>();
    private final Map<Long, Errand> plans = new HashMap<>();
    private final Map<Long, Double> again = new HashMap<>();
    /** Who's off which shops, and until when. All of them, or they spend the evening walking between two locked doors. */
    private final Map<Long, Map<String, Double>> off = new HashMap<>();
    /** Who ate or didn't, when and where. Only kept when somebody's asked for it. */
    public record Bite(double minute, long who, String what, boolean fed) {}
    public List<Bite> diary;
    /** Every sale while the diary's open, for the checks. */
    public record Sale(double minute, long who, String shop, String sku, int qty, long money) {}
    public final List<Sale> sales = new ArrayList<>();
    /** Every no while the diary's open: what they'd have liked, and how many real meals were still on the shelf. */
    public record Refusal(double minute, long who, String shop, No why, String sku, int meals, long most) {}
    public final List<Refusal> refusals = new ArrayList<>();
    /** Alex: everybody who fancied something that day, and why it came to nothing (null: they set off for it). Soldiers used to vanish from the count here. */
    public record Wish(int day, long who, Want want, String why) {}
    public final List<Wish> wishes = new ArrayList<>();
    private void wish(Npc n, Want want, String why) { if (diary != null) wishes.add(new Wish(day(), n.id, want, why)); }
    /** By the rota: somebody down to be behind that counter at that hour, and able to be. */
    public boolean manned(String shop, double at) {
        var s = city.stores.get(shop);
        for (Npc n : g.npcs) if ((worksAt(n, shop) || s != null && s.clerk == n.id && n.routine != null) && n.alive && !g.law.inCustody(n) && !city.recovery.isDowned(n) && !city.roles.striking(n.id) && !n.routine.rests(day()) && at >= n.routine.hours()[0] && at < n.routine.hours()[1]) return true;
        return false;
    }
    private void bite(Npc n, String what, boolean fed) { if (fed) last.put(n.id, g.state.minutes); if (diary != null) diary.add(new Bite(g.state.minutes, n.id, what, fed)); }
    /** A donut on the beat. Goes in the diary, or it looks like they ate thin air. */
    public void snack(Npc n) { bite(n, "snack", true); }
    /** Time's being skipped: nobody's legs move, so on shift has to do for stood there. */
    public boolean away;
    /** What the last sale came to, before tax. */
    private long sum;

    public Trade(Rpg g, City city) {
        this.g = g; this.city = city;
        city.stores.manned = id -> !MANNED.contains(id) || open(id) && serving(id);
    }

    private double hour() { return g.state.hourOfDay(); }
    private int day() { return (int) (g.state.minutes / 1440); }
    private double roll(Npc n, long k) { return g.roll(n.id + city.elapsed.salt, k); }
    private void then(String what) { next.merge(what, 1, Integer::sum); }

    // ------------------------------------------------------------------ the shop
    public static double[] hours(String shop) {
        return switch (shop) { case "restaurant", "diner" -> new double[]{7, 22}; case "clubhouse" -> new double[]{15.6, 22}; default -> shop.startsWith("vend") ? new double[]{0, 24} : new double[]{8, 20}; };
    }
    public boolean open(String shop) { double[] h = hours(shop); return hour() >= h[0] && hour() < h[1]; }
    static DevCity.Place place(String shop) { return DevCity.placeOrNull(shop.equals("storefront") ? "commercial" : shop); }
    /** Where a customer stands. */
    public static float[] till(String shop) {
        var p = place(shop); if (p == null) return null;
        for (String k : new String[]{"customer", "counter", "clerk", "manage", "door"}) if (p.has(k)) return p.point(k);
        return null;
    }
    public static boolean worksAt(Npc n, String shop) {
        Routine r = n.routine;
        return r != null && r.visitor == null && (shop.equals(r.employer) || shop.equals("restaurant") && shop.equals(r.postPlace) && !"office".equals(r.postPoint));
    }
    /** Somebody who can take the money, there to take it. Not in bed, not in a cell, not on the floor, not on a picket. */
    public boolean serving(String shop) {
        if (shop.startsWith("vend") || !away && city.tasks.playerServing(shop)) return true;
        var s = city.stores.get(shop);
        if (s != null && s.clerk != 0 && g.actor(s.clerk) instanceof Npc n && behind(n, shop)) return true;
        for (long id : Residents.IDS.values()) if (g.actor(id) instanceof Npc n && worksAt(n, shop) && behind(n, shop)) return true;
        return false;
    }
    private boolean behind(Npc n, String shop) {
        Routine r = n.routine; var p = place(shop);
        if (!n.alive || r == null || p == null || g.law.inCustody(n) || city.recovery.isDowned(n) || city.roles.striking(n.id) || !r.working(hour())) return false;
        if (away) return hour() >= r.hours()[0];
        return p.inside(n.x, n.z) && n.goal != Brain.Goal.SLEEP && n.goal != Brain.Goal.FLEE && n.goal != Brain.Goal.FIGHT;
    }

    // ------------------------------------------------------------------ the sale
    /** Sells some of a thing to somebody, or says why not. */
    public No sell(Npc n, String shop, String sku, int qty) {
        Book b = books.computeIfAbsent(shop, k -> new Book()); No why = ask(n, shop, sku, qty); int h = (int) hour();
        if (why != null) { if (diary != null) { int left = 0; var at = city.stores.get(shop); if (at != null) for (var l : at.lines.values()) if (CityItems.filling(l.sku)) left += l.qty; refusals.add(new Refusal(g.state.minutes, n.id, shop, why, sku, left, purse(n))); } b.no[why.ordinal()][h]++; b.turned.get(why.ordinal()).add(n.id); } else { b.buyers.add(n.id); b.sold += qty; b.money += sum; b.hours[h] += qty; if (diary != null) sales.add(new Sale(g.state.minutes, n.id, shop, sku, qty, sum)); }
        return why;
    }
    private No ask(Npc n, String shop, String sku, int qty) {
        if (!open(shop)) return No.SHUT;
        if (!serving(shop)) return No.NOBODY;
        Stores.Store s = city.stores.get(shop); String account, what; dark.life.Wardrobe.Stock rail = null;
        if (shop.equals("clothing")) {
            rail = sku == null ? null : city.wardrobe.shop.get(sku);
            if (rail == null || rail.qty < qty) return No.SOLD_OUT;
            sum = rail.price * qty; account = city.wardrobe.salonAccount; what = rail.name;
        } else {
            var line = s == null || sku == null ? null : s.line(sku);
            if (line == null || line.qty < qty) return No.SOLD_OUT;
            sum = city.stores.quote(s, n.id, line, qty); account = s.account; what = qty + " " + line.name() + " at " + s.name;
        }
        var paid = city.money.retail(n.id, account, sum, what, city.ledger.newEvent());
        if (!paid.ok()) return No.BROKE;
        if (rail != null) rail.qty -= qty;
        else { city.stores.take(s, sku, qty, sum); if (Money.pocket(n.id).equals(paid.account())) s.depositCash(sum); }
        return null;
    }

    // ------------------------------------------------------------------ eating
    private static boolean army(Npc n) { return n.routine != null && n.routine.key.startsWith("military:"); }
    /** The army feeds its own. */
    private static boolean fed(Npc n) { return n.routine == null || n.routine.key.startsWith("military:"); }
    /** Dinners the base has dished up and not paid for yet. */
    int rations;
    /** Howard: only here for the day. No cupboard, so it's a counter or nothing. They used to eat eighty-odd dinners a day nobody cooked. */
    private static boolean guest(Npc n) { return n.routine != null && n.routine.visitor != null; }
    /** Mouths to feed, and what they've got in. */
    private int[] heads() {
        int mouths = 0, in = 0;
        for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null && !n.routine.key.startsWith("military:")) { mouths++; if (!fed(n)) in += larder(n); }
        return new int[]{mouths, in};
    }
    /** Alex: a new town opens with the same three days of food the midnight count keeps it at. The first van takes two nights, and the shop was bare by the second one. */
    public void opening() { int[] h = heads(); city.stores.expect(h[0], h[1]); city.stores.opening(); }
    /** Midnight at the food shops: how many mouths, what's already in the cupboards, and off goes the order. */
    public void review() {
        int[] h = heads();
        city.stores.expect(h[0], h[1]); city.households.familyMoney();
        city.stores.review(g.state.minutes, h[0], h[1], city.households::kept);
        if (diary != null) System.out.println("    (shop) midnight, day " + day() + ": " + city.stores.count());
    }
    public int larder(Npc n) { return guest(n) ? 0 : larder.getOrDefault(n.id, 1 + (int) Math.floorMod(n.id * 31, 3L)); }
    /** What they've got on them, or in the bank if that's more. */
    public long purse(Npc n) { return Math.max(city.money.pocketOf(n.id), city.money.checkingOf(n.id)); }
    public boolean sulking(Npc n, String shop) { return g.state.minutes < off.getOrDefault(n.id, Map.of()).getOrDefault(shop, 0d); }
    /** Time to eat? Properly hungry, yes. Otherwise at mealtimes, if there's room for a plateful, or with a bare cupboard and the last kitchen about to shut. */
    public boolean peckish(Npc n) {
        if (n.hunger > .55f) return true;
        Routine r = n.routine; if (n.hunger < CityItems.PLATE || r == null) return false;
        double h = hour(); if (r.visitor == null && r.bedtime(h)) return false;
        if (mealtime(n, h) && g.state.minutes - last.getOrDefault(n.id, -1e9) > SITTING) return true;
        return h >= 20 && h < 22 && !guest(n) && !army(n) && larder(n) == 0;
    }
    /** When they last had anything, and how long before they'd sit down to another (game minutes). */
    private final Map<Long, Double> last = new HashMap<>();
    private static final double SITTING = 180;
    /** Alex: breakfast, lunch and dinner, everybody at their own time. People eat because it's one o'clock, not because they're about to fall over. */
    private boolean mealtime(Npc n, double h) {
        // the army eats in two sittings, half an hour apart: there's twenty-four chairs
        if (army(n)) { double from = city.military.sitting(n.id) * .5 + roll(n, 4242) * .3; for (double at : new double[]{6.75, 12, 18}) if (h >= at + from && h < at + from + .5) return true; return false; }
        double own = roll(n, 4242) * 1.25;
        for (double at : new double[]{6.75, 12, 18}) if (h >= at + own && h < at + own + 1.25) return true;
        return false;
    }
    /** Where the next meal's coming from: a shop, what's in the cupboard, or nowhere (null) for now. */
    public String meal(Npc n) {
        if (g.state.minutes < again.getOrDefault(n.id, 0d)) return null;
        boolean in = larder(n) > 0 || fed(n) || city.grub.has(n);
        // the crowd doesn't all land on the same counter: some of them packed a sandwich
        if (!in || roll(n, day() * 8L + (int) (hour() / 4) + 900_000) < .6) { var s = city.life.shopFor(n); if (s != null) return s.id; }
        if (in) return HOME;
        again.put(n.id, g.state.minutes + HUNGRY); then(guest(n) ? "visitor: nowhere open, or skint: stayed hungry an hour" : "nothing in and nowhere open: stayed hungry an hour");
        return null;
    }
    /** For the checks: something in the cupboard. */
    public void stock(Npc n, int k) { larder.merge(n.id, k, Integer::sum); }
    /** Something out of the cupboard. */
    public boolean eatIn(Npc n) {
        // sandwiches: one, or two if they're empty enough. The army dishes up a proper plate
        float one = CityItems.NUTRITION.get("sandwich"), food = CityItems.PLATE; boolean two = n.hunger > one * 2;
        if (city.grub.take(n)) { food = two && city.grub.take(n) ? one * 2 : one; then("meal: off the crew's shelf"); }
        else if (!fed(n)) { int k = larder(n); if (k <= 0) return false; int e = two && k > 1 ? 2 : 1; larder.put(n.id, k - e); food = one * e; then("meal: out of the cupboard"); }
        else { then("meal: the army's"); rations++; }
        n.hunger = Math.max(0, n.hunger - food); bite(n, HOME, true);
        return true;
    }
    /** One meal, bought and eaten. */
    public No eatOut(Npc n, String shop, String sku) {
        // a sandwich doesn't fill anybody who's properly hungry. Two do
        var line = sku == null || city.stores.get(shop) == null ? null : city.stores.get(shop).line(sku); float one = CityItems.NUTRITION.getOrDefault(sku, 0f);
        int qty = line != null && one < CityItems.PLATE && n.hunger > one * 2 && line.qty > 1 && city.money.tax.total(city.stores.quote(city.stores.get(shop), n.id, line, 2)) <= purse(n) ? 2 : 1;
        No why = sell(n, shop, sku, qty);
        bite(n, shop + (why == null ? "" : " " + why), why == null);
        if (why == null) { fill(n, sku, qty); return null; }
        letDown(n, shop); then("meal: turned away, looked elsewhere");
        return why;
    }
    /** Stuck on the way in. How far short says whether it's the queue or the road. */
    public void gaveUp(Npc n, String shop, double left) { letDown(n, shop); then("meal: gave up " + (left < 6 ? "in the crowd at the counter of the " : "on the way to the ") + shop); }
    /** Got nothing out of that shop. Not going back there for a bit. */
    public void letDown(Npc n, String shop) { off.computeIfAbsent(n.id, k -> new HashMap<>()).put(shop, g.state.minutes + SULK); }
    private static void fill(Npc n, String sku, int qty) { n.hunger = Math.max(0, n.hunger - CityItems.NUTRITION.getOrDefault(sku, 0f) * qty); }
    /** Something they fancy off the board that's still on, and a proper meal if there is one. */
    public String dish(Stores.Store s, Npc n, long most) {
        if (s == null) return null;
        String pick = null; double best = 9;
        for (var l : s.lines.values()) {
            float food = CityItems.NUTRITION.getOrDefault(l.sku, 0f);
            if (l.qty <= 0 || food < .1f || city.money.tax.total(city.stores.quote(s, n.id, l, 1)) > most) continue;
            double q = (food < .15f ? 2 : 0) + roll(n, day() * 16L + 10 + l.sku.hashCode() * 17L); if (q < best) { best = q; pick = l.sku; }
        }
        return pick;
    }
    /** Whether they could buy anything there if the shelves were full. People know what things cost. */
    public boolean affords(Stores.Store s, Npc n) {
        for (var l : s.lines.values()) if (CityItems.NUTRITION.getOrDefault(l.sku, 0f) >= .1f && city.money.tax.total(city.stores.quote(s, n.id, l, 1)) <= purse(n)) return true;
        return false;
    }

    // ------------------------------------------------------------------ errands
    /** What they're off to buy right now, if it's time. */
    public Errand errand(Npc n) {
        if (fed(n) && !army(n) || guest(n) || n.id == city.me || !city.ledger.has(Money.checking(n.id)) || done.getOrDefault(n.id, -1) == day()) return null;
        Errand e = plans.get(n.id);
        if (e == null || e.day != day()) { plans.put(n.id, e = plan(n)); if (e.want != null) wish(n, e.want, null); }
        if (e.want != null && !away && e.shutAt != day() && hour() >= hours(e.shop)[1] && hour() < hours(e.shop)[1] + .5) { e.shutAt = day(); city.life.reactions.shut(n, e.shop); }   // Hoodie, they walk all that way, it shuts, and they just forgot about it. Now they get to swear
        if (e.want == null || hour() < e.at || hour() >= hours(e.shop)[1]) return null;
        return n.routine.working(hour()) || n.routine.bedtime(hour()) ? null : e;
    }
    private Errand plan(Npc n) {
        Errand e = new Errand(); e.day = day(); long k = day() * 16L;
        boolean green = army(n);
        // most of them can't be arsed
        if (green && roll(n, k + 9) > (n.routine.rests(day()) ? .6 : .25)) return e;
        if (!green && larder(n) < LOW) { e.want = Want.GROCERIES; e.shop = "store"; }
        else {
            // what they keep back is the rent and a week's dinners
            var rent = city.households.rents.get(n.id);
            e.budget = Math.min(400, Math.round((city.money.checkingOf(n.id) - 400 - (rent == null ? 0 : rent.owed)) * .4));
            if (e.budget < 15) return e;
            double r = roll(n, k);
            if (r < .45) { e.want = Want.DINNER; e.shop = "restaurant"; }
            else if (r < .85) { e.want = Want.CLOTHES; e.shop = "clothing"; }
            else { e.want = Want.TREAT; e.shop = r < .95 || city.roles.role(n.id) == dark.role.Roles.Role.CIVILIAN ? "jeweler" : "gunstore"; }
        }
        // an hour it's open and they're not at work
        double[] h = hours(e.shop);
        // Howard: nothing in? you stop at the shop on the way home, not after dinner when it's about to shut
        if (e.want == Want.GROCERIES && !green) for (double at = h[0] + .25; at < h[1] - .75; at += .25) if (n.routine.working(at - .25) && free(n, at) && free(n, at + .5)) { e.at = at + roll(n, k) * .25; return e; }
        for (int i = 1; i < 9; i++) { double at = h[0] + .2 + roll(n, k + i) * (h[1] - h[0] - 1.4); if (free(n, at) && free(n, at + .7) && (!green || out(at) < PASSES)) { e.at = at; return e; } }
        if (green) { boolean any = false; for (double at = h[0]; at < h[1] - .5; at += .25) any |= free(n, at); wish(n, e.want, any ? "too many out already" : "on duty all the hours it's open"); e.want = null; return e; }
        for (double at = h[0]; at < h[1] - .5; at += .25) if (free(n, at)) { e.at = at; return e; }
        // seven till seven and the store shuts at eight: they take a few dinners home from the diner, or they never have a crumb in
        if (e.want == Want.GROCERIES) { h = hours(e.shop = "diner"); for (double at = h[1] - .75; at > h[0]; at -= .25) if (free(n, at)) { e.at = Math.max(at - 1, h[0]); while (!free(n, e.at)) e.at += .25; return e; } }
        wish(n, e.want, "at work all the hours it's open"); then(e.want + ": at work all the hours it's open"); e.want = null;
        return e;
    }
    /** Howard: soldiers let out of the gate at the same time, about an hour's walk and shop each. A base never empties. */
    static final int PASSES = 6;
    public int out(double at) {
        int k = 0;
        for (Npc n : city.military.roster()) { Errand e = plans.get(n.id); if (e != null && e.day == day() && e.want != null && Math.abs(e.at - at) < 1 && done.getOrDefault(n.id, -1) != day()) k++; }
        return k;
    }
    /** For the checks: when each of them means to be at that shop today. Under nought: been, or given up. */
    public Map<Long, Double> meaning(String shop) { Map<Long, Double> m = new TreeMap<>(); plans.forEach((k, e) -> { if (e.day == day() && e.want != null && e.shop.equals(shop)) m.put(k, done.getOrDefault(k, -1) == day() ? -e.at : e.at); }); return m; }
    /** The ones out in the street this minute. */
    public int passes() {
        int k = 0;
        for (Npc n : city.military.roster()) { Errand e = plans.get(n.id); if (e != null && e.day == day() && e.want != null && hour() >= e.at && hour() < e.at + 1.5) k++; }
        return k;
    }
    private static boolean free(Npc n, double at) { return !n.routine.working(at) && !n.routine.bedtime(at); }
    /** They're at the till. Bought, or what they do instead. */
    public No buy(Npc n, Errand e) {
        e.since = Double.NaN;
        var s = city.stores.get(e.shop); String sku = null; int qty = 1;
        switch (e.want) {
            case GROCERIES -> {
                Stores.Line food = null;
                if (s != null) for (var l : s.lines.values()) if (l.qty > 0 && CityItems.filling(l.sku) && (food == null || l.price < food.price)) food = l;
                if (food != null) { sku = food.sku; qty = Math.min(BAG, food.qty); while (qty > 1 && city.money.tax.total(food.price * qty) > purse(n)) qty--; }
            }
            case DINNER -> sku = dish(s, n, Math.min(e.budget, purse(n)));
            case CLOTHES -> {
                double best = 9;
                for (var x : city.wardrobe.shop.values()) { if (x.qty <= 0 || city.money.tax.total(x.price) > e.budget) continue; double q = roll(n, day() * 1000L + (x.line == null ? x.index : x.line.id())) / Math.sqrt(x.price); if (q < best) { best = q; sku = x.sku; } }
            }
            case TREAT -> {
                Stores.Line pick = null;
                if (s != null) for (var l : s.lines.values()) if (l.qty > 0 && city.money.tax.total(l.price) <= e.budget && (pick == null || l.price > pick.price)) pick = l;
                // nothing in the case under two hundred dollars isn't the shop's fault
                if (pick == null) { done.put(n.id, day()); then("TREAT: just looking, too dear"); return No.BROKE; }
                sku = pick.sku;
            }
        }
        No why = sell(n, e.shop, sku, qty);
        if (why == null) {
            if (e.want == Want.GROCERIES) { larder.put(n.id, larder(n) + qty); city.households.groceries += sum; city.life.lost.armful.took(n, sku, qty); /* Hoodie, he carries it home now. Simon */ } else city.households.spent += sum;
            if (e.want == Want.CLOTHES || e.want == Want.TREAT) city.life.belongings.bought(n, e.shop, sku);   // Simon: paid for a coat, got a coat
            if (e.want == Want.DINNER) { fill(n, sku, 1); bite(n, e.shop, true); }
            done.put(n.id, day());
            return null;
        }
        if (e.want == Want.DINNER && e.shop.equals("restaurant")) { e.shop = "diner"; then("DINNER: tried the diner instead"); return why; }
        if (why != No.BROKE && e.tries++ == 0 && hour() + LATER / 60 < hours(e.shop)[1] - .5 && free(n, hour() + LATER / 60)) { e.at = hour() + LATER / 60; then(e.want + ": came back later"); return why; }
        done.put(n.id, day()); then(e.want + ": gave it up for the day");
        if (e.want == Want.GROCERIES) city.households.wentWithout++;
        return why;
    }
    /** Couldn't get there. Another day. */
    public void drop(Npc n, Errand e) { done.put(n.id, day()); then(e.want + ": never got there"); }

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>(), l = new LinkedHashMap<>(), d = new LinkedHashMap<>();
        larder.forEach((k, v) -> l.put(String.valueOf(k), v)); done.forEach((k, v) -> { if (v == day()) d.put(String.valueOf(k), v); });
        m.put("larder", l); m.put("done", d); m.put("rations", rations); return m;
    }
    @SuppressWarnings("unchecked") public void load(Map<String, Object> m) {
        rations = ((Number) m.getOrDefault("rations", 0)).intValue(); larder.clear(); done.clear(); plans.clear(); again.clear(); off.clear();
        ((Map<String, Object>) m.getOrDefault("larder", Map.of())).forEach((k, v) -> larder.put(Long.parseLong(k), ((Number) v).intValue()));
        ((Map<String, Object>) m.getOrDefault("done", Map.of())).forEach((k, v) -> done.put(Long.parseLong(k), ((Number) v).intValue()));
    }
}
