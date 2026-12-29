package dark.econ;

import dark.City;
import dark.ai.Residents;
import dark.ai.Routine;
import dark.role.Roles;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * Everybody else's money. They do their hours, somebody real pays them for it, the landlord takes his cut every week.
 * What's left goes over a counter (Trade). It all goes from one account to another, so when a till runs dry
 * somebody goes without.
 */
public final class Households {
    public static final String OWNERS = "ext:owners";
    static final double WEEK = 7 * 1440;
    /** Hours on the job before it counts as a day's work. */
    static final int HOURS = 4;
    private static final Set<String> CLUB = Set.of("clubhouse");
    /** One tenant: when it's next due, and what he's behind by. */
    public static final class Rent { public double due; public long owed, paid; public int missed; }
    /** A day's pay: who's good for it, how much before tax, and whether the taxman sees it. */
    public record Pay(String from, long gross, boolean taxed, String what) {}

    private final Rpg g; private final City city;
    public final Map<Long, Rent> rents = new LinkedHashMap<>();
    private final Map<Long, Integer> hours = new HashMap<>();
    private final Map<String, Long> floats = new LinkedHashMap<>();
    private double overheadsAt = -1;
    public long groceries, wentWithout, wages, rentPaid, spent, overheads, takings;

    public Households(Rpg g, City city) {
        this.g = g; this.city = city;
        city.ledger.external(OWNERS, "Overheads and owners' share");
        for (String[] a : FIRMS) { city.ledger.open(a[0], a[1], 0); }
        for (var a : dark.Data.list(dark.Data.root(), "accounts")) floats.put(dark.Data.str(a, "id", ""), dark.Data.lng(a, "start", 0));
    }

    /** Who the rest of the town works for. */
    private static final String[][] FIRMS = {{"biz:shops", "High street shops"}, {"biz:offices", "Offices"}};
    private static String firm(Npc n) { return !n.routine.key.startsWith("visitor:") ? null : n.routine.schedule == Routine.Schedule.SHOP ? FIRMS[0][0] : FIRMS[1][0]; }
    /** Everybody with rent to pay. */
    private List<Long> tenants() { List<Long> l = new ArrayList<>(Residents.IDS.values()); for (Npc n : city.population.settled()) l.add(n.id); return l; }
    private boolean about(Npc n) { return n.alive && !n.dummy && n.routine != null && !g.law.inCustody(n) && !city.recovery.isDowned(n) && city.ledger.has(Money.checking(n.id)); }

    /** Everybody who lives here for keeps: the town, the ambulance crews and the garrison. */
    private List<Npc> people() { List<Npc> l = new ArrayList<>(); for (Npc n : g.npcs) if (about(n) && n.routine.visitor == null) l.add(n); return l; }
    private static boolean soldier(Npc n) { return n.routine.key.startsWith("military:"); }
    private static boolean crew(Roles.Role r) { return r.gang() || r == Roles.Role.YAKUZA; }

    /** Who turned up this hour. Tills with no trade of their own get the passing kind. */
    public void hourly() {
        fund();
        double h = g.state.hourOfDay();
        for (Npc n : people()) if (n.routine.onShift(h) && !city.roles.striking(n.id)) {
            hours.merge(n.id, 1, Integer::sum); outside(n);
            // there's a machine in the corridor and it's a long bloody shift
            String vend = "vend_" + n.routine.postPlace; var m = city.stores.get(vend);
            if (m != null && g.roll(n.id + city.elapsed.salt, (long) (g.state.minutes / 60) + 77) < .12) for (var l : m.lines.values()) if (l.qty > 0) { city.trade.sell(n, vend, l.sku, 1); break; }
        }
    }
    /** Work done for somebody off the island, by the hour somebody was actually there to do it. */
    private void outside(Npc n) {
        String to = switch (n.routine.job()) { case "teller" -> "biz:bank"; case "jeweler" -> "biz:jeweler"; case "supplier" -> "biz:supplier"; default -> null; };
        if (to != null) city.ledger.transfer("ext:contracts", to, 28, to.equals("biz:bank") ? "keeping outside accounts" : to.equals("biz:jeweler") ? "outside repair work" : "outside freight", city.ledger.newEvent());
    }

    public static final String RESERVE = "gov:reserve";
    /** What the public payroll comes to on a day: the lot of them, or just whoever's down to work it. */
    private long commitment(String budget, int day) {
        long t = 0;
        for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null && n.routine.visitor == null && city.ledger.has(Money.checking(n.id)) && (day < 0 || !n.routine.rests(day))) { Pay p = pay(n); if (p != null && p.from.equals(budget)) t += city.roles.unionGross(n.id, p.gross); }
        return budget.equals(Tax.CIVIC) ? t + 3L * city.military.living() * ration() : t;
    }
    /** What a plateful costs before anybody makes a penny on it. A sandwich isn't a plateful, so it's one and a bit. */
    private long ration() { var s = city.stores.get("store"); double c = 0; if (s != null) for (var l : s.lines.values()) if (dark.item.CityItems.filling(l.sku)) { double p = Stores.cost(l, 100) / 100.0 / Stores.plate(l); if (c == 0 || p < c) c = p; } return Math.round(c); }
    /** Howard: the army marches on its stomach, and now it pays for it. Shipped in, so that money's gone. */
    private void rations() {
        long due = city.trade.rations * ration();
        if (due > 0 && city.ledger.transfer(Tax.CIVIC, "ext:imports", due, "the army's food", city.ledger.newEvent())) city.trade.rations = 0;
    }
    /** Once ever: three days of the lot put by, and the first day's money. */
    private void fund() {
        if (!city.flags.raise("public.funded", g.state.minutes)) return;
        city.ledger.open(RESERVE, "Protected reserve", 0);
        city.money.tax.appropriate(RESERVE, 3 * (commitment(Tax.POLICE, -1) + commitment(Tax.CIVIC, -1) + city.money.tax.dailyAppropriation), "three-day protected reserve");
        appropriate((int) (g.state.minutes / 1440));
    }
    private void appropriate(int day) { for (String b : new String[]{Tax.POLICE, Tax.CIVIC}) city.money.tax.appropriate(b, commitment(b, day), "payroll"); }

    /** What a day of whatever it is they do is worth. Shop staff on a rota get theirs at the end of the shift. */
    public Pay pay(Npc n) {
        Routine r = n.routine; String firm = firm(n); if (firm != null) return new Pay(firm, firm.equals(FIRMS[0][0]) ? Stores.shift("") : dark.Data.lng("population", "officeShift", 165), true, "a day's work");
        if (r.employer != null && city.stores.get(r.employer) != null) return null;
        if (r.employer != null && city.ledger.has("biz:" + r.employer)) return new Pay("biz:" + r.employer, 165, true, "shift wages");   // the salon isn't on the shop list, and nobody noticed they never got paid
        Roles.Role role = city.roles.role(n.id); var m = city.roles.record(n.id, role); int rank = m == null ? 0 : m.rank;
        String t = n.title == null ? "" : n.title.toLowerCase(Locale.ROOT);
        if (role == Roles.Role.LAW_ENFORCEMENT) {
            if (m != null && m.suspended) return null;
            long w = t.contains("undersheriff") ? 460 : t.contains("deputy") ? 320 : t.contains("sheriff") ? 600 : new long[]{240, 300, 380, 460, 600}[Math.clamp(rank, 0, 4)];
            return new Pay(Tax.POLICE, w, true, "police pay");
        }
        if (soldier(n)) return new Pay(Tax.CIVIC, switch (n.title) { case "General" -> 550; case "Captain" -> 420; case "Sergeant" -> 340; case "Corporal" -> 290; default -> 250; }, true, "army pay");
        if (r.key.startsWith("ems:")) return new Pay(Tax.CIVIC, t.contains("paramedic") ? 245 : 240, true, "ambulance pay");
        if (role == Roles.Role.MEDICAL_RESPONDER) return new Pay(Tax.CIVIC, 257, true, "hospital pay");
        if (t.contains("construction")) return new Pay(Tax.CIVIC, 225, true, "public works");
        if (crew(role)) return new Pay("org:" + role.name().toLowerCase(Locale.ROOT), 60 + 20L * rank, false, "his cut");
        if (role == Roles.Role.MAFIA) {
            boolean club = CLUB.contains(r.postPlace) || !t.contains("waiter");   // the restaurant's their front. It pays its waiters, they pay their own
            long w = t.contains("bartender") ? 155 : t.contains("driver") ? 175 : t.contains("dealer") ? 200 : t.contains("doorman") ? 190 : t.contains("waiter") || t.contains("ma") && rank == 1 ? 150 : 165;
            return new Pay(club ? "org:mafia" : "biz:restaurant", w, true, club ? "club wages" : "restaurant wages");
        }
        if (role == Roles.Role.INDEPENDENT_CRIMINAL) return new Pay("ext:contracts", 60, false, "odd jobs");
        if (r.schedule == Routine.Schedule.IDLE) return t.contains("retiree") ? new Pay(Wallets.HOUSEHOLDS, 60, false, "pension") : new Pay("ext:contracts", 60, true, "freelance work");
        String till = t.contains("teller") ? "biz:bank" : t.contains("jeweler") ? "biz:jeweler" : t.contains("gunstore") ? "biz:gunstore" : t.contains("store manager") ? "biz:store"
                : t.contains("stylist") || t.contains("shop assistant") ? city.wardrobe.salonAccount : t.contains("warehouse") ? "biz:supplier" : t.contains("landlord") ? "biz:landlord" : "ext:contracts";
        return new Pay(till, till.equals("biz:bank") ? 205 : 165, true, "a day's work");
    }

    /** Midnight. Everybody who did their day gets paid for it, by whoever owes it. */
    public void daily() {
        takings();
        List<Npc> on = new ArrayList<>();
        for (Npc n : people()) {
            long id = n.id; Pay p = pay(n);
            if (p == null || hours.getOrDefault(id, 0) < HOURS) continue;
            on.add(n);
        }
        for (Npc n : on) {
            Pay p = pay(n);
            // a finished shift's a finished job for somebody off the island, and that pays a bit over the wage
            if (firm(n) != null) city.ledger.transfer("ext:contracts", firm(n), city.roles.unionGross(n.id, p.gross) + 10, "work for firms off the island", city.ledger.newEvent());
            if (p.taxed) wages += city.money.wage(p.from, n.id, p.gross, city.roles.unionGross(n.id, p.gross), Money.Route.CHECKING, p.what, city.ledger.newEvent()).settled();
            else if (city.money.pay(p.from, n.id, p.gross, Money.Route.CHECKING, p.what, city.ledger.newEvent(), true).ok()) wages += p.gross;
        }
        hours.clear(); rations();
        appropriate((int) (g.state.minutes / 1440));
        rent(); overheads();
    }

    /** What the crews and the club bring in from people this town never meets. Nobody out there working, nothing in the pot. */
    private void takings() {
        for (long id : Residents.IDS.values()) {
            if (!(g.actor(id) instanceof Npc n) || !about(n) || hours.getOrDefault(id, 0) < HOURS) continue;
            Roles.Role role = city.roles.role(id); boolean club = role == Roles.Role.MAFIA && CLUB.contains(n.routine.postPlace);
            if (!crew(role) && !club) continue;
            String pot = "org:" + role.name().toLowerCase(Locale.ROOT); long in = club ? 210 : 95;
            if (city.ledger.has(pot) && city.ledger.transfer(club ? "ext:sales" : "ext:market", pot, in, club ? "club takings" : "trade across town", city.ledger.newEvent())) takings += in;
        }
    }

    /** A bed in a shared house, or a front door of your own if the job runs to it. */
    public long rentOf(Npc n) {
        Pay p = pay(n);
        return n.routine.home.startsWith("home_") && (p == null || p.gross >= 150) ? 300 : 180;
    }
    /** A couple of days' food ($). */
    private static final long DINNERS = 40;
    /** Rent's weekly, each on their own day. Behind on it, they get chased every night until it's square. */
    private void rent() {
        double now = g.state.minutes;
        for (long id : tenants()) {
            if (!(g.actor(id) instanceof Npc n) || !n.alive || n.routine == null || n.routine.home == null || !city.ledger.has(Money.checking(id)) || "landlord".equals(n.routine.key)) continue;
            Rent r = rents.get(id);
            if (r == null) { r = new Rent(); r.due = now + (1 + Math.floorMod(id, 7)) * 1440; rents.put(id, r); continue; }
            while (now >= r.due) { r.owed += rentOf(n); r.due += WEEK; }
            // behind on the rent or not, nobody hands over their last dinner. The landlord took Tasha's, and she didn't eat for two days
            long give = Math.min(r.owed, Math.max(0, city.money.checkingOf(id) - DINNERS));
            if (give > 0 && city.ledger.transfer(Money.checking(id), "biz:landlord", give, "rent", city.ledger.newEvent())) { r.owed -= give; r.paid += give; rentPaid += give; }
            if (r.owed > 0) r.missed++;
        }
    }

    /** Once a week the owners take what the business doesn't need, and the landlord pays for the lights. */
    private void overheads() {
        double now = g.state.minutes;
        if (overheadsAt < 0) { overheadsAt = now + WEEK; return; }
        if (now < overheadsAt) return;
        overheadsAt += WEEK; split();
        // what's left of the taxes goes on vests, fuel and bandages, not under a mattress
        for (String b : new String[]{Tax.POLICE, Tax.CIVIC}) {
            long over = city.ledger.balance(b) - commitment(b, -1) - city.money.tax.policeFloor;
            if (over > 0 && city.ledger.transfer(b, "ext:imports", over, "equipment and upkeep", city.ledger.newEvent())) overheads += over;
        }
        Set<String> homes = new HashSet<>();
        for (long id : tenants()) if (g.actor(id) instanceof Npc n && n.alive && n.routine != null && n.routine.home != null) homes.add(n.routine.home);
        long power = 0, city$ = 0;
        for (String h : homes) { boolean big = h.startsWith("home_"); power += big ? 30 : 17; city$ += big ? 15 : 9; }
        bill("biz:utility", power, "power and water"); bill(Tax.TREASURY, city$, "waste and property service");
        for (String[] f : FIRMS) { long over = city.ledger.balance(f[0]); if (over > 0 && city.ledger.transfer(f[0], OWNERS, over, "overheads and owners' share", city.ledger.newEvent())) overheads += over; }
        Map<String, Long> payroll = payroll();
        for (var e : floats.entrySet()) {
            String k = e.getKey();
            if (!k.startsWith("biz:") || k.equals("biz:storefront") || !city.ledger.has(k)) continue;
            boolean mine = false; for (var s : city.stores.stores.values()) if (s.account.equals(k) && s.manager == city.me) mine = true;
            long spare = city.ledger.balance(k) - Math.max(1000, e.getValue()) - payroll.getOrDefault(k, 0L) - owedBy(k) - city.stores.shelfMoney(k);
            if (!mine && spare > 0 && city.ledger.transfer(k, OWNERS, spare, "overheads and owners' share", city.ledger.newEvent())) overheads += spare;
        }
    }
    /** A fat pot gets split. Nobody joined for the healthcare. */
    private void split() {
        for (Roles.Role role : Roles.Role.values()) {
            String pot = "org:" + role.name().toLowerCase(Locale.ROOT);
            if (!crew(role) && role != Roles.Role.MAFIA || !city.ledger.has(pot)) continue;
            List<Npc> in = new ArrayList<>(); for (Npc n : people()) if (city.roles.role(n.id) == role) in.add(n);
            long spare = city.ledger.balance(pot) - Math.max(1000, floats.getOrDefault(pot, 0L)), each = in.isEmpty() ? 0 : spare / in.size();
            if (each > 0) for (Npc n : in) city.money.pay(pot, n.id, each, Money.Route.CHECKING, "the week's split", city.ledger.newEvent(), true);
        }
    }
    /** Three days' wages stay in the till before anybody takes a penny out. */
    private Map<String, Long> payroll() {
        Map<String, Long> payroll = new HashMap<>();
        for (Npc n : people()) { Pay p = pay(n); if (p != null) payroll.merge(p.from, 3 * city.roles.unionGross(n.id, p.gross), Long::sum); else if (n.routine.employer != null && city.stores.get(n.routine.employer) != null) payroll.merge(city.stores.get(n.routine.employer).account, 3 * city.roles.unionGross(n.id, Stores.shift(n.routine.employer)), Long::sum); }
        return payroll;
    }
    /** What a till can't touch: those wages, and any it's behind on. */
    long kept(String till) { return payroll().getOrDefault(till, 0L) / 3 + owedBy(till); }
    private static final String RESTAURANT = "biz:restaurant", CLUB_POT = "org:mafia";
    public long familyPut;
    /**
     * Howard: the Family's restaurant doesn't make a penny, so the club carries it: tomorrow's wages and the next lot of
     * food, not a dollar more, and only while the club's got it.
     */
    void familyMoney() {
        if (!city.ledger.has(RESTAURANT) || !city.ledger.has(CLUB_POT)) return;
        long wages = kept(RESTAURANT), want = wages + city.stores.shelfMoney(RESTAURANT) - city.ledger.balance(RESTAURANT), put = Math.min(want, city.ledger.balance(CLUB_POT));
        if (put > 0 && city.ledger.transfer(CLUB_POT, RESTAURANT, put, "the Family's money for its restaurant", city.ledger.newEvent())) { familyPut += put; if (city.trade.diary != null) System.out.printf("    (shop) day %d: the Family puts $%d in the restaurant, $%d left in the pot%n", (int) (g.state.minutes / 1440), put, city.ledger.balance(CLUB_POT)); }
    }
    private long owedBy(String till) { long t = 0; for (var c : city.money.claims) if (till.equals(c.source)) t += c.amount; return t; }
    private void bill(String to, long amount, String why) {
        long pay = Math.min(amount, city.ledger.balance("biz:landlord"));
        if (pay > 0) city.ledger.transfer("biz:landlord", to, pay, why, city.ledger.newEvent());
    }

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>(), r = new LinkedHashMap<>(), h = new LinkedHashMap<>();
        rents.forEach((k, v) -> r.put(String.valueOf(k), List.of(v.due, v.owed, v.paid, v.missed))); hours.forEach((k, v) -> h.put(String.valueOf(k), v));
        m.put("rents", r); m.put("hours", h); m.put("overheads", overheadsAt); return m;
    }
    @SuppressWarnings("unchecked") public void load(Map<String, Object> m) {
        rents.clear(); hours.clear(); overheadsAt = dark.Data.num(m, "overheads", -1);
        for (var e : ((Map<String, Object>) m.getOrDefault("rents", Map.of())).entrySet()) {
            var l = (List<Object>) e.getValue(); Rent r = new Rent();
            r.due = ((Number) l.get(0)).doubleValue(); r.owed = ((Number) l.get(1)).longValue(); r.paid = ((Number) l.get(2)).longValue(); r.missed = ((Number) l.get(3)).intValue(); rents.put(Long.parseLong(e.getKey()), r);
        }
        for (var e : ((Map<String, Object>) m.getOrDefault("hours", Map.of())).entrySet()) hours.put(Long.parseLong(e.getKey()), ((Number) e.getValue()).intValue());
    }
}
