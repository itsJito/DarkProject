package dark.econ;

import dark.Data;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.item.ItemDef;
import rpg.item.Items;

/**
 * DevCity's shops and their real stock: each store has its own lines - a quantity on the shelf, a price, a
 * supplier cost - and its own account. A sale moves stock and money together or not at all; a shop with nothing on the
 * shelf cannot sell. Restocking is an explicit import: the store pays the warehouse, the warehouse pays its outside
 * supplier, and the goods arrive at the store's loading bay as a scheduled delivery event some game minutes later.
 */
public final class Stores {
    public static final class Line {
        public final String sku; public long price; public final long base, cost; public int qty;
        // Simon: the bar's five cost it 18 to 24 percent of what they go for. That's what trade guides say bars aim at (Toast, BinWise), not a study
        Line(String sku, long price, long cost, int qty) { this.sku = sku; this.price = this.base = price; this.cost = cost; this.qty = qty; }
        public ItemDef def() { return Items.find(sku); }
        public String name() { ItemDef d = def(); return d == null ? sku : d.name; }
    }
    /** An import on its way: what, how many, what it cost, when it lands, its event id. */
    public record Order(String store, String sku, int qty, long cost, double dueMinute, long event) {}

    public static final class Store {
        public final String id, name, account, supplier;
        public final boolean licensed;
        /** Nobody behind it: it takes the money itself. */
        public boolean machine() { return id.startsWith("vend"); }
        public final int restockBelow, restockTo;
        public final Map<String, Line> lines = new LinkedHashMap<>();
        /** Who runs the counter (0: nobody assigned), and the player's management rights if any. */
        public long clerk, manager;
        public long sales, revenue, importsCost;
        // Earmarked part of the business balance. A withdrawal never refills from reserves.
        public final int[] drawer = new int[5];
        public boolean drawerOpen;
        /** Split the opening float once. Each nonempty compartment is one pickup.
         * Bounds leave enough room for the remainder without changing business funds. */
        void openingFloat(long balance) {
            java.util.Arrays.fill(drawer, 0);
            int left = (int)Math.clamp(balance, 0L, 3000L);
            int count = Math.min(drawer.length, (left + 749) / 750);
            var random = new java.util.Random(31L * id.hashCode() + left);
            for (int i = 0; i < count; i++) {
                int remaining = count - i - 1;
                int min = Math.max(1, left - 1000 * remaining);
                int max = Math.min(1000, left - remaining);
                drawer[i] = random.nextInt(min, max + 1);
                left -= drawer[i];
            }
        }

        public void depositCash(long dollars) {
            // A new sale starts a separate bundle while there is an empty compartment.
            for (int i = bundles(); i < drawer.length && dollars > 0; i++) {
                drawer[i] = (int)Math.min(1000, dollars);
                dollars -= drawer[i];
            }
            for (int i = 0; i < drawer.length && dollars > 0; i++) {
                int add = (int)Math.min(1000 - drawer[i], dollars);
                drawer[i] += add;
                dollars -= add;
            }
        }
        public void reconcileDrawer(long funds) {
            for (int i = 0; i < drawer.length; i++) {
                drawer[i] = (int)Math.clamp(drawer[i], 0L, Math.min(1000L, Math.max(0L, funds)));
                funds -= drawer[i];
            }
        }
        public int bundles() {
            int n = 0;
            while (n < drawer.length && drawer[n] > 0) n++;
            return n;
        }
        Store(String id, String name, String account, String supplier, boolean licensed, int below, int to) {
            this.id = id; this.name = name; this.account = account; this.supplier = supplier; this.licensed = licensed; this.restockBelow = below; this.restockTo = to;
        }
        /** Its share of what the town eats, in hundredths (0: not a food shop). */
        public int feeds;
        /** Platefuls sold since midnight, and what a normal day comes to lately. */
        double today, pace;
        public Line line(String sku) { return lines.get(sku); }
        public int stock(String sku) { Line l = lines.get(sku); return l == null ? 0 : l.qty; }
    }

    public final Map<String, Store> stores = new LinkedHashMap<>();
    public final List<Order> orders = new ArrayList<>();
    public final List<Order> delivered = new ArrayList<>();
    private final Ledger ledger;
    /** The supplier's margin over its import cost (the rest goes off the island to the outside supplier). */
    public static final double IMPORT_SHARE = 0.8;
    public static final double DELIVERY_MINUTES = 90;

    /** Somebody in to sign for it and put it out. */
    public java.util.function.Predicate<String> manned = id -> true;
    public java.util.function.LongPredicate officer = id -> false;
    public final int officerDiscount = (int)Math.min(100, Math.max(0, Data.lng("officerMeals","discountPercent",20)));
    public boolean discounted(Store s, long buyer) {
        return Data.raw(Data.obj("officerMeals"),"venues").contains(s.id) && officer.test(buyer);
    }
    public long quote(Store s, long buyer, Line l, int n) {
        long gross = l.price * n;
        if (!discounted(s,buyer) || !dark.item.CityItems.NUTRITION.containsKey(l.sku)) return gross;
        return Math.max(n, Math.round(gross * (100-officerDiscount) / 100.0));
    }

    public Stores(Ledger ledger) { this.ledger = ledger; }

    /** Builds every store from the fixture. */
    public void init() {
        stores.clear();
        Map<String, Object> all = Data.obj("stores");
        for (var e : all.entrySet()) {
            @SuppressWarnings("unchecked") Map<String, Object> d = (Map<String, Object>) e.getValue();
            String acct = Data.str(d, "account", "");
            Ledger.Account a = ledger.get(acct);
            Store s = new Store(e.getKey(), a == null ? e.getKey() : a.label, acct, Data.str(d, "supplier", "biz:supplier"), Data.bool(d, "licensed", false),
                    (int) Data.lng(d, "restockBelow", 3), (int) Data.lng(d, "restockTo", 10));
            for (Map<String, Object> l : Data.list(d, "stock")) s.lines.put(Data.str(l, "sku", "?"), new Line(Data.str(l, "sku", "?"), Data.lng(l, "price", 1), Data.lng(l, "cost", 1), (int) Data.lng(l, "qty", 0)));
            s.feeds = (int) Data.lng(d, "feeds", 0);
            s.openingFloat(ledger.balance(acct));
            stores.put(s.id, s);
        }
    }
    public Store get(String id) { return stores.get(id); }
    /** Alex: a save from before people did their own shopping has a dozen sandwiches for the whole town. It gets the shelves a new town starts with, once, or two days of famine. */
    public void openingShelves() {
        for (var e : Data.obj("stores").entrySet()) {
            Store s = stores.get(e.getKey()); if (s == null || s.feeds <= 0 || s.manager != 0) continue;   // the player's own shelves are the player's business
            @SuppressWarnings("unchecked") Map<String, Object> d = (Map<String, Object>) e.getValue();
            for (Map<String, Object> l : Data.list(d, "stock")) { Line x = s.line(Data.str(l, "sku", "?")); if (x != null && staple(x)) x.qty = Math.max(x.qty, (int) Data.lng(l, "qty", 0)); }
        }
    }

    /** The player's own shop in the leased storefront: its own lines (empty until stock is ordered), its own account. */
    public Store addPlayerStore(String id, String name, String account, long manager) {
        if (stores.containsKey(id)) return stores.get(id);
        Store s = new Store(id, name, account, "biz:supplier", false, 0, 0);
        s.manager = manager;
        for (String[] l : new String[][]{{"sandwich", "5", "4"}, {"soda", "3", "1"}, {"coffee", "5", "4"}, {"flowers", "20", "10"}}) s.lines.put(l[0], new Line(l[0], Long.parseLong(l[1]), Long.parseLong(l[2]), 0));
        stores.put(id, s);
        return s;
    }
    /** Hires a willing resident to keep a store's counter (an employment agreement: pay, tasks, the post). */
    public String hire(String storeId, rpg.ai.Npc n, dark.City city) {
        Store s = stores.get(storeId);
        if (s == null) return "Shop's closed";
        if (s.clerk != 0) return city.g.nameOf(s.clerk) + " already works there.";
        if (n.routine == null) return n.name + " isn't looking for work.";
        if (city.relations.of(n.id, city.me) < 0.1f && !n.routine.trait.equals("generous")) return n.name + " doesn't know you well enough to work for you.";
        s.clerk = n.id;
        var place = dark.world.DevCity.place(storeId.equals("storefront") ? "commercial" : storeId);
        float[] at = place.point(place.has("counter") ? "counter" : "manage");
        n.routine.postX = at[0]; n.routine.postZ = at[2]; n.routine.postY = at[1];
        city.roles.hire(n.id, dark.role.Roles.Role.SERVICE_WORKER, storeId);
        workers.put(n.id, storeId);
        city.g.state.commit("Hired", city.me, n.id, dark.world.DevCity.CITY, 0, n.name + " at " + s.name + " for $" + WAGE + " a day");
        return null;
    }
    public static final long WAGE = 120;
    /** who -> store, for the player's hired workers. */
    public final java.util.Map<Long, String> workers = new java.util.LinkedHashMap<>();
    /** The residents' money rules (wage claims and withholding, sales tax); set by the city. */
    public Money money;
    /** What the player's businesses owe a worker in wages (gross, before the income tax withheld at payment). */
    public long owed(long worker) { String st = workers.get(worker); Store s = st == null ? null : stores.get(st); return s == null || money == null ? 0 : money.wagesOwed(s.account, worker); }
    /**
     * A day's wage for every hired worker, owed by the business as a gross wage claim: earned under the worker's Union
     * standing that day (the snapshot stays with the claim), withheld and paid when the owner pays wages.
     */
    public void dayWages(dark.City city) {
        long due = 0;
        for (var e : workers.entrySet()) {
            Store s = stores.get(e.getValue());
            if (s == null) continue;
            long w = city.roles.unionGross(e.getKey(), WAGE);
            money.owe(s.account, e.getKey(), WAGE, w, Money.Route.CHECKING, "wages from " + s.name);
            due += w;
        }
        if (!workers.isEmpty()) city.notices.post("Wages due: $" + due);
    }
    /** Pays the wages a business owes its staff, as far as its account allows (income tax withheld from each). */
    public String payWorkers(String storeId, dark.City city) {
        Store s = stores.get(storeId);
        if (s == null) return "No shop.";
        long paid = 0, tax0 = money.tax.incomeCollected, left = 0;
        for (var e : workers.entrySet()) {
            if (!storeId.equals(e.getValue())) continue;
            paid += money.settleWages(s.account, e.getKey());
            left += money.wagesOwed(s.account, e.getKey());
        }
        if (paid == 0 && left == 0) return "No wages owed";
        long withheld = money.tax.incomeCollected - tax0;
        city.say("Paid $" + paid + " in wages ($" + withheld + " income tax withheld)." + (left > 0 ? " $" + left + " is still owed: put money into the business." : ""));
        return null;
    }

    /** What a sale of n of a line comes to (one transaction's final total). */
    public long total(Store s, String sku, int n) { Line l = s.line(sku); return l == null ? 0 : l.price * n; }

    /** Takes n off the shelf for a sale already paid (the caller moved the money in the same step). False if there are not n. */
    public boolean take(Store s, String sku, int n) {
        return take(s,sku,n,total(s,sku,n));
    }
    public boolean take(Store s, String sku, int n, long subtotal) {
        Line l = s.line(sku);
        if (l == null || l.qty < n || n <= 0) return false;
        l.qty -= n; s.sales += n; s.revenue += subtotal; if (s.feeds > 0 && staple(l)) s.today += plate(l) * n;
        return true;
    }

    /** An NPC buys n from a store with their own Pocket Cash: stock and money together, or neither. */
    public String npcBuy(Store s, long buyer, String sku, int n) {
        Line l = s.line(sku);
        if (l == null || l.qty < n) return "out of stock";
        long subtotal = quote(s,buyer,l,n), tax = money == null ? 0 : money.tax.sales(subtotal);
        if (ledger.balance(Money.pocket(buyer)) < subtotal + tax) return "cannot afford it";
        if (!ledger.transfer(Money.pocket(buyer), s.account, subtotal, "sale: " + n + " " + l.name() + " at " + s.name, ledger.newEvent())) return ledger.lastRefusal;
        // the same 3% sales tax as anyone pays (the rules apply to NPCs too)
        if (tax > 0) { ledger.transfer(Money.pocket(buyer), Tax.TREASURY, tax, "sales tax: " + l.name(), ledger.newEvent()); money.tax.collected("sales", l.name() + " at " + s.name, subtotal, tax); }
        s.depositCash(subtotal);
        take(s, sku, n, subtotal);
        if (money != null) money.paid.by(buyer, s.account, false);
        return null;
    }

    /**
     * Places an import order for a line: the store pays the supplier the supplier's cost now, the supplier pays its
     * outside source, and the goods land later. Refused if the store cannot pay (no stock is invented).
     */
    public String order(Store s, String sku, int n, double nowMinute) { return order(s, sku, n, nowMinute, DELIVERY_MINUTES); }
    /** What n of a line cost wholesale. Food's seven tenths of what it sells for, rounded once for the lot. */
    public static long cost(Line l, int n) { return dark.item.CityItems.NUTRITION.containsKey(l.sku) ? (l.base * n * 70 + 50) / 100 : l.cost * n; }
    /** Something you'd call a meal. */
    static boolean staple(Line l) { return dark.item.CityItems.filling(l.sku); }
    /** How much of a plateful one of these is. A sandwich is three fifths. */
    static double plate(Line l) { return dark.item.CityItems.NUTRITION.getOrDefault(l.sku, 0f) / dark.item.CityItems.PLATE; }
    private int coming(Store s, Line l) { int n = 0; for (Order o : orders) if (o.store().equals(s.id) && o.sku().equals(l.sku)) n += o.qty(); return n; }
    public static final int PORTIONS = 4, DAYS = 3, BATCH = 500;
    /**
     * Howard: midnight, somebody counts the shelves. Three days of dinners for everyone who eats here, less what's on the
     * shelf, on the van and in the cupboards at home, here by tomorrow night. It used to wait for four sandwiches and then
     * order ten. For a whole bloody town.
     */
    private int wanted;
    private int target(Store s, Line l, int lines) { return (int) Math.ceil(wanted * share(s) / lines / plate(l)); }
    /** Alex: the town's food goes where the town eats. Fixed shares had the diner sold out by eight while the shop sat on a mountain of sandwiches. */
    private double share(Store s) { double all = 0; for (Store o : stores.values()) if (o.feeds > 0) all += o.pace; return all <= 0 ? s.feeds / 100.0 : s.pace / all; }
    /** Midnight: today goes into the average. Day one starts from what the shop was built to feed. */
    private void pace(int mouths) { for (Store s : stores.values()) if (s.feeds > 0) { if (s.pace <= 0) s.pace = mouths * (PORTIONS - 1) * s.feeds / 100.0; s.pace = s.pace * .75 + s.today * .25; s.today = 0; } }
    /** Day one's shelves, by the midnight sum. It's what the town starts with, like the money in the tills: nobody's billed for it. The restaurant's never run out, so it keeps the shelf it was given. */
    void opening() {
        for (Store s : stores.values()) {
            if (s.feeds <= 0 || s.manager != 0 || s.id.equals("restaurant")) continue;
            var food = food(s); for (Line l : food) l.qty = Math.max(l.qty, target(s, l, food.size()));
        }
    }
    private List<Line> food(Store s) { List<Line> food = new ArrayList<>(); for (Line l : s.lines.values()) if (staple(l)) food.add(l); return food; }
    /** A shift behind the counter, or on your feet with a tray. */
    public static long shift(String shop) { return shop.equals("diner") || shop.equals("restaurant") ? 150 : 165; }
    /** Not a dinner on the shelf and none on the way. */
    public boolean empty(Store s) { if (s.feeds <= 0) return false; for (Line l : food(s)) if (l.qty + coming(s, l) > 0) return false; return true; }
    /** In platefuls. The cupboards are full of sandwiches, so they don't count for one each. */
    void expect(int mouths, int cupboards) { wanted = Math.max(0, mouths * PORTIONS * DAYS - (int) (cupboards * dark.item.CityItems.NUTRITION.get("sandwich") / dark.item.CityItems.PLATE)); }
    /** What it'd still cost to fill that till's shelves. Nobody gets a share of the business out of the food money. */
    long shelfMoney(String account) {
        long bill = 0;
        for (Store s : stores.values()) if (s.feeds > 0 && s.account.equals(account)) { var food = food(s); for (Line l : food) bill += cost(l, Math.max(0, target(s, l, food.size()) - l.qty - coming(s, l))); }
        return bill;
    }
    /** Shelf, van and till of every food shop. */
    String count() {
        StringBuilder out = new StringBuilder();
        for (Store s : stores.values()) { if (s.feeds <= 0) continue; int shelf = 0, van = 0, full = 0; var food = food(s); for (Line l : food) { shelf += l.qty; van += coming(s, l); full += target(s, l, food.size()); } out.append(s.id).append(" shelf ").append(shelf).append(" van ").append(van).append(" of ").append(full).append(" $").append(ledger.balance(s.account)).append("; "); }
        return out.toString();
    }
    public int review(double nowMinute, int mouths, int cupboards, java.util.function.ToLongFunction<String> kept) {
        int placed = 0; expect(mouths, cupboards); pace(mouths);
        for (Store s : stores.values()) {
            if (s.feeds <= 0 || s.manager != 0) continue;
            List<Line> food = food(s);
            if (food.isEmpty()) continue;
            long bill = 0; int[] need = new int[food.size()];
            for (int i = 0; i < need.length; i++) { Line l = food.get(i); need[i] = Math.max(0, target(s, l, food.size()) - l.qty - coming(s, l)); bill += cost(l, need[i]); }
            long funds = ledger.balance(s.account) - kept.applyAsLong(s.account);
            if (bill <= 0 || funds <= 0) continue;
            // short of money, everything gets cut the same: half of each beats a shop with nothing but bowls
            double part = Math.min(1, funds / (double) bill);
            for (int i = 0; i < need.length; i++)
                for (int n = (int) (need[i] * part); n > 0; n -= BATCH) if (order(s, food.get(i).sku, Math.min(BATCH, n), nowMinute, 1440) == null) placed++;
        }
        return placed;
    }
    private String order(Store s, String sku, int n, double nowMinute, double lead) {
        Line l = s.line(sku);
        if (l == null || n <= 0) return "nothing to order";
        long cost = cost(l, n);
        if (ledger.balance(s.account) < cost) return s.name + " cannot afford the order ($" + cost + ")";
        long ev = ledger.newEvent();
        if (!ledger.transfer(s.account, s.supplier, cost, "import order: " + n + " " + l.name() + " for " + s.name, ev)) return ledger.lastRefusal;
        long outside = Math.round(cost * IMPORT_SHARE);
        if (!ledger.transfer(s.supplier, "ext:imports", outside, "outside supplier: " + n + " " + l.name(), ledger.newEvent())) {
            // the supplier could not pass it on: the order is undone, whole
            ledger.transfer(s.supplier, s.account, cost, "order refunded", ledger.newEvent());
            return "the supplier could not place the order";
        }
        s.importsCost += cost;
        orders.add(new Order(s.id, sku, n, cost, nowMinute + lead, ev));
        return null;
    }

    /** Lands every order that is due: its goods on the shelf (the delivery event). Returns those delivered now. */
    public List<Order> deliver(double nowMinute) {
        List<Order> now = new ArrayList<>();
        for (Order o : new ArrayList<>(orders)) {
            if (o.dueMinute() > nowMinute) continue;
            Store s = stores.get(o.store());
            if (s != null && s.manager == 0 && !manned.test(s.id)) continue;   // stays on the van till they're in
            Line l = s == null ? null : s.line(o.sku());
            if (l != null) l.qty += o.qty();
            orders.remove(o); delivered.add(o); now.add(o);
            if (delivered.size() > 200) delivered.remove(0);
        }
        return now;
    }

    /** The automatic manager of an NPC-run store: lines below their mark are reordered up to it (when the till can pay). */
    public int autoRestock(double nowMinute) {
        int placed = 0;
        for (Store s : stores.values()) {
            if (s.manager != 0) continue; // the player runs it: their own orders
            for (Line l : s.lines.values()) {
                if (s.feeds > 0 && staple(l)) continue; // that's the midnight count's job
                int coming = coming(s, l);
                if (l.qty + coming < s.restockBelow && order(s, l.sku, s.restockTo - l.qty - coming, nowMinute) == null) placed++;
            }
        }
        return placed;
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> st = new LinkedHashMap<>();
        for (Store s : stores.values()) {
            Map<String, Object> d = new LinkedHashMap<>();
            Map<String, Object> q = new LinkedHashMap<>(), p = new LinkedHashMap<>();
            for (Line l : s.lines.values()) { q.put(l.sku, l.qty); p.put(l.sku, l.price); }
            d.put("drawer", java.util.Arrays.stream(s.drawer).boxed().toList());
            d.put("drawerOpen", s.drawerOpen);
            d.put("qty", q); d.put("price", p); d.put("clerk", s.clerk); d.put("manager", s.manager); d.put("sales", s.sales); d.put("revenue", s.revenue); d.put("imports", s.importsCost); if (s.pace > 0) { d.put("pace", s.pace); d.put("today", s.today); }
            st.put(s.id, d);
        }
        m.put("stores", st);
        List<Object> o = new ArrayList<>();
        for (Order x : orders) o.add(List.of(x.store(), x.sku(), x.qty(), x.cost(), x.dueMinute(), x.event()));
        m.put("orders", o);
        Map<String, Object> w = new LinkedHashMap<>(); workers.forEach((k, v) -> w.put(String.valueOf(k), v)); m.put("workers", w);
        if (stores.containsKey("storefront")) { Store sf = stores.get("storefront"); m.put("storefront", List.of(sf.manager)); }
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        if (m.get("storefront") instanceof List<?> sf) addPlayerStore("storefront", "Your storefront", "biz:storefront", ((Number) sf.get(0)).longValue());
        workers.clear();
        ((Map<String, Object>) m.getOrDefault("workers", Map.of())).forEach((k, v) -> workers.put(Long.parseLong(k), String.valueOf(v)));
        // an older save's wage book (worker -> dollars owed) becomes the businesses' gross wage claims
        ((Map<String, Object>) m.getOrDefault("owed", Map.of())).forEach((k, v) -> {
            long who = Long.parseLong(k); Store s = stores.get(workers.getOrDefault(who, ""));
            if (s != null && money != null) money.owe(s.account, who, ((Number) v).longValue(), ((Number) v).longValue(), Money.Route.CHECKING, "wages from " + s.name);
        });
        Map<String, Object> st = (Map<String, Object>) m.getOrDefault("stores", Map.of());
        for (var e : st.entrySet()) {
            Store s = stores.get(e.getKey());
            if (s == null) continue;
            Map<String, Object> d = (Map<String, Object>) e.getValue();
            if (d.get("qty") instanceof Map<?, ?> had) for (Line l : s.lines.values()) if (dark.item.CityItems.COCKTAILS.containsKey(l.sku) && !had.containsKey(l.sku)) l.qty = 0;   // Simon: an old save never had a bar. It orders its rum like anybody else
            ((Map<String, Object>) d.getOrDefault("qty", Map.of())).forEach((k, v) -> { Line l = s.line(k); if (l != null) l.qty = ((Number) v).intValue(); });
            ((Map<String, Object>) d.getOrDefault("price", Map.of())).forEach((k, v) -> { Line l = s.line(k); if (l != null) l.price = ((Number) v).longValue(); });
            if (d.get("drawer") instanceof List<?> amounts) {
                java.util.Arrays.fill(s.drawer, 0);
                int slot = 0;
                for (Object amount : amounts) {
                    if (slot == s.drawer.length) break;
                    if (amount instanceof Number n && n.longValue() > 0)
                        s.drawer[slot++] = (int)Math.min(n.longValue(), 1000);
                }
            } else s.openingFloat(ledger.balance(s.account));
            s.drawerOpen = Data.bool(d, "drawerOpen", false);
            s.reconcileDrawer(ledger.balance(s.account));
            s.clerk = Data.lng(d, "clerk", 0); s.manager = Data.lng(d, "manager", 0); s.sales = Data.lng(d, "sales", 0); s.revenue = Data.lng(d, "revenue", 0); s.importsCost = Data.lng(d, "imports", 0); s.pace = d.get("pace") instanceof Number n ? n.doubleValue() : 0; s.today = d.get("today") instanceof Number n ? n.doubleValue() : 0;
        }
        orders.clear();
        for (Object o : (List<Object>) m.getOrDefault("orders", List.of())) {
            List<Object> l = (List<Object>) o;
            orders.add(new Order((String) l.get(0), (String) l.get(1), ((Number) l.get(2)).intValue(), ((Number) l.get(3)).longValue(), ((Number) l.get(4)).doubleValue(), ((Number) l.get(5)).longValue()));
        }
    }
}
