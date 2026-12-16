package dark.econ;

import dark.City;
import dark.Data;
import dark.ai.Residents;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.objects.Container;

/**
 * The illicit commodity market (GDD 14): one repeatable loop - explore, discover a contact, trade, store, resolve the risk.
 * Three fictional commodities (Package A, B, C: one per tier, abstract labels, nothing about real substances), three
 * persistent dealers who are ordinary residents (the alley contact, the street crew, the restaurant), in two districts.
 *
 * <ul>
 * <li>Stock and money are real: each dealer's packages are items in a container, their cash a ledger account; restocking
 * is a declared import paid for from that account. A quote refresh never refills anything.</li>
 * <li>Quotes are parameterised and seeded: reference value x faction and dealer modifiers x a bounded variation per day,
 * a spread that rules out buying and selling back to the same dealer at a profit, and active event modifiers. A quote is
 * a snapshot (id, expiry): a stale quote is refused and a fresh one offered, never silently repriced.</li>
 * <li>Every trade is one atomic transaction: contact, presence, quote, quantity, stock, carrying capacity, funds, the
 * receiving account's cap and a unique request id are all checked before anything moves; a replay changes nothing.
 * Purchases follow the money rule ($1,000 threshold); sale proceeds are Pocket Cash (capped at $10,000, the permitted
 * quantity shown when a sale would overflow it).</li>
 * <li>Carried packages share one capacity (12, 20 with the lining upgrade); the safehouse's storage locker holds 40. Cost
 * basis is a weighted average per commodity and place, carried across transfers unchanged.</li>
 * <li>Events: each day's refresh brings one demand event (a dealer pays more for a commodity for a while) and one supply
 * event (a declared transfer of packages between two dealers). They expire on the world clock and survive a reload.</li>
 * <li>Risk: a trade is an offence like any other (the law's witnesses decide whether anyone saw it). Unseen, nothing
 * follows; seen, it is reported and handled by the city's cases. Death loses carried packages once; an arrest seizes them
 * as evidence.</li>
 * </ul>
 */
public final class Market {
    public record Commodity(String id, String name, int tier, long reference, ItemDef def) {}
    public static final class Dealer {
        public final String key, faction, name; public final List<String> catalog = new ArrayList<>();
        public final Map<String, Double> modifier = new LinkedHashMap<>();
        public boolean revealed, discovered;
        public int district;
        public float knownX, knownZ;
        public long initialFunds;
        public final Map<String, Integer> initialStock = new LinkedHashMap<>();
        Dealer(String key, String faction, String name) { this.key = key; this.faction = faction; this.name = name; }
        public String account() { return "dealer:" + key; }
    }
    public static final class Quote {
        public final long id; public final String dealer, commodity; public final long buy, sell; public final int index; public final double made, expires;
        Quote(long id, String dealer, String commodity, long buy, long sell, int index, double made, double expires) { this.id = id; this.dealer = dealer; this.commodity = commodity; this.buy = buy; this.sell = sell; this.index = index; this.made = made; this.expires = expires; }
    }
    public static final class Event {
        public final long id; public final String type, dealer, commodity, from; public final int units; public final double start, end; public final double factor;
        public boolean notified;
        Event(long id, String type, String dealer, String commodity, String from, int units, double start, double end, double factor) { this.id = id; this.type = type; this.dealer = dealer; this.commodity = commodity; this.from = from; this.units = units; this.start = start; this.end = end; this.factor = factor; }
        public boolean active(double now) { return now >= start && now < end; }
    }
    public record Trade(boolean ok, String message, int permitted) {
        static Trade no(String m) { return new Trade(false, m, -1); }
        static Trade no(String m, int permitted) { return new Trade(false, m, permitted); }
    }

    private final Rpg g;
    private final City city;
    public final Map<String, Commodity> commodities = new LinkedHashMap<>();
    public final Map<String, Dealer> dealers = new LinkedHashMap<>();
    public final Map<String, Double> factionModifier = new LinkedHashMap<>();
    public final Map<Long, Quote> quotes = new LinkedHashMap<>();
    public final List<Event> events = new ArrayList<>();
    /** Weighted-average cost basis per commodity: carried, and in the safehouse locker. */
    public final Map<String, Double> basisCarried = new LinkedHashMap<>(), basisStored = new LinkedHashMap<>();
    public boolean upgraded;
    public int refreshIndex = -1;
    public final long seed;
    final double spread, variation, quoteMinutes, demandFactor;
    public final int capacity, upgradedCapacity, storageCapacity;
    public final long upgradePrice;
    private final Set<Long> requests = new LinkedHashSet<>(), counted = new LinkedHashSet<>();
    private final Set<String> milestones = new LinkedHashSet<>(), messageIds = new LinkedHashSet<>();
    public final List<String> messages = new ArrayList<>();
    private long seq = 1;
    // statistics (from committed trades only)
    public long purchases, sales, unitsBought, unitsSold, expenditure, revenue, realizedProfit, unitsLost, lossBasis;

    public Market(Rpg g, City city) {
        this.g = g; this.city = city;
        var m = Data.obj("market");
        seed = Data.lng(m, "seed", 7319);
        spread = Data.num(m, "spread", 0.3); variation = Data.num(m, "variation", 0.15); quoteMinutes = Data.num(m, "quoteMinutes", 30); demandFactor = Data.num(m, "demandFactor", 1.3);
        capacity = (int) Data.lng(m, "capacity", 12); upgradedCapacity = (int) Data.lng(m, "upgradedCapacity", 20); storageCapacity = (int) Data.lng(m, "storageCapacity", 40);
        upgradePrice = Data.lng(m, "upgradePrice", 300);
        for (Map<String, Object> c : Data.list(m, "commodities")) {
            ItemDef d = new ItemDef(Data.str(c, "id", "?"), Data.str(c, "name", "?"));
            d.value = 0; d.color = (int) Data.lng(c, "color", 0x808080); d.stackable = true;
            d.examine = "A sealed package of " + Data.str(c, "name", "?") + ". No label, no paperwork. Carrying it is an offence if anyone finds it.";
            Items.register(d);
            commodities.put(d.id, new Commodity(d.id, d.name, (int) Data.lng(c, "tier", 1), Data.lng(c, "reference", 50), d));
        }
        Data.obj(m, "factions").forEach((k, v) -> factionModifier.put(k, ((Number) v).doubleValue()));
        for (Map<String, Object> d : Data.list(m, "dealers")) {
            Dealer dl = new Dealer(Data.str(d, "resident", "?"), Data.str(d, "faction", "independent"), Data.str(d, "label", "Contact"));
            for (Object c : Data.raw(d, "catalog")) dl.catalog.add(String.valueOf(c));
            Data.obj(d, "modifier").forEach((k, v) -> dl.modifier.put(k, ((Number) v).doubleValue()));
            Data.obj(d, "stock").forEach((k, v) -> dl.initialStock.put(k, ((Number) v).intValue()));
            dl.initialFunds = Data.lng(d, "funds", 1000);
            dealers.put(dl.key, dl);
        }
    }

    /** The fixture: dealer accounts funded and their starting stock made (both declared), districts from where they work. */
    public void init() {
        city.ledger.external("ext:market", "Outside contraband suppliers");
        for (Dealer d : dealers.values()) {
            city.ledger.open(d.account(), d.name + " (cash)", Residents.IDS.getOrDefault(d.key, 0L));
            if (city.ledger.balance(d.account()) == 0) city.ledger.transfer("ext:fixture", d.account(), d.initialFunds, "dealer's starting cash", city.ledger.newEvent());
            Container c = stash(d);
            if (c.contents.stacks().isEmpty()) for (var e : d.initialStock.entrySet()) { Commodity cm = commodities.get(e.getKey()); if (cm == null) continue; c.contents.add(new ItemStack(cm.def(), e.getValue())); g.state.mint(cm.def(), e.getValue()); }
            if (g.actor(Residents.IDS.getOrDefault(d.key, 0L)) instanceof Npc n && n.routine != null) { d.district = dark.law.Enforcement.district(n.routine.postX, n.routine.postZ); }
        }
        refresh();
    }

    // ------------------------------------------------------------------ dealers: stock, presence, discovery
    /** A dealer's stock: a container nobody else can open (kept with them, never in the street). */
    public Container stash(Dealer d) {
        long owner = Residents.IDS.getOrDefault(d.key, 0L);
        for (var o : g.objects.all()) if (o instanceof Container c && ("stash:" + d.key).equals(c.def)) return c;
        Container c = g.objects.add(new Container(g.state.newEntityId(), "stash:" + d.key, d.name + "'s stock", "vault", 0, -40, 0, 30, owner));
        c.locked = true;
        return c;
    }
    public int stock(Dealer d, String commodity) { return stash(d).contents.count(commodities.get(commodity).def()); }
    public Npc npc(Dealer d) { return g.actor(Residents.IDS.getOrDefault(d.key, 0L)) instanceof Npc n ? n : null; }
    /** Whether the dealer can trade now: alive, free, at work (their schedule), and the player beside them. */
    public String unavailable(Dealer d) {
        Npc n = npc(d);
        if (n == null || !n.alive) return "They aren't around.";
        if (g.law.inCustody(n)) return "They're in custody.";
        if (n.routine != null && !n.routine.onShift(g.state.hourOfDay())) return "They aren't doing business at this hour.";
        if (n.distTo(g.player) > 4.5f) return "You need to be with them.";
        return null;
    }
    public Dealer dealerFor(Npc n) { for (Dealer d : dealers.values()) if (Residents.IDS.getOrDefault(d.key, 0L) == n.id) return d; return null; }
    /**
     * Whether the player may be introduced. An independent contact deals with anyone; a street dealer (independent too,
     * GDD 2.2.2) only with someone known to them - a friend, or someone who already takes contract work; the Family's
     * contact only with a member of the Family.
     */
    public String introRefusal(Dealer d) {
        if (d.faction.equals("independent")) return null;
        if (d.faction.equals("crew")) {
            Npc n = npc(d);
            boolean known = city.roles.has(city.me, dark.role.Roles.Role.INDEPENDENT_CRIMINAL) || n != null && city.relations.of(n.id, city.me) >= 0.3f;
            return known ? null : "They don't know you. (Someone has to vouch for you, or you need to be in the trade.)";
        }
        if (d.faction.equals("mafia") && city.roles.has(city.me, dark.role.Roles.Role.MAFIA)) return null;
        return "They don't know you. (Family members only.)";
    }
    /** An introduction: the contact and where they work are recorded for good (a pin is not a promise they'll be there). */
    public String introduce(Dealer d) {
        if (d.discovered) return null;
        String why = introRefusal(d);
        if (why != null) return why;
        Npc n = npc(d);
        d.discovered = true; d.revealed = true;
        if (n != null && n.routine != null) { d.knownX = n.routine.postX; d.knownZ = n.routine.postZ; }
        g.state.commit("ContactDiscovered", city.me, n == null ? 0 : n.id, DevCity.CITY, 0, d.name);
        message("contact:" + d.key, "New contact: " + d.name + " (" + dark.law.Enforcement.districtName(d.district) + ").");
        return null;
    }
    public int discovered() { int n = 0; for (Dealer d : dealers.values()) if (d.discovered) n++; return n; }

    // ------------------------------------------------------------------ quotes
    /** The day's quotation index (one refresh per game day), and the events it brings (seeded: a reload never rerolls). */
    public void refresh() {
        int idx = (int) Math.floor(g.state.minutes / 1440.0);
        if (idx == refreshIndex) return;
        refreshIndex = idx;
        scheduleEvents(idx);
    }
    double mid(Dealer d, Commodity c, int idx) {
        long h = seed * 0x9E3779B97F4A7C15L ^ idx * 0xC2B2AE3D27D4EB4FL ^ d.key.hashCode() * 31L ^ c.id.hashCode();
        h ^= h >>> 33; h *= 0xFF51AFD7ED558CCDL; h ^= h >>> 33;
        double v = ((h >>> 11) / (double) (1L << 53)) * 2 - 1;
        // (GDD 4.9.2) local control: a dealer in a district the other side holds charges a risk premium
        double turf = city.factionOps == null ? 1 : city.factionOps.quoteModifier(d.faction, d.district);
        return c.reference() * factionModifier.getOrDefault(d.faction, 1.0) * d.modifier.getOrDefault(c.id, 1.0) * turf * (1 + v * variation);
    }
    /** A fixed quote for one interaction: buy (the player pays) and sell (the player receives), event modifiers applied. */
    public Quote quote(Dealer d, String commodity) {
        refresh();
        Commodity c = commodities.get(commodity);
        double mid = mid(d, c, refreshIndex);
        double now = g.state.minutes;
        long buy = Math.max(1, Math.round(mid * (1 + spread / 2)));
        double sellMid = mid * (1 - spread / 2);
        for (Event e : events) if (e.active(now) && e.type.equals("DEMAND") && e.dealer.equals(d.key) && e.commodity.equals(commodity)) sellMid *= e.factor;
        long sell = Math.max(1, Math.min(buy - 1, Math.round(sellMid)));   // never a same-dealer round-trip profit
        Quote q = new Quote(seq++, d.key, commodity, buy, sell, refreshIndex, now, now + quoteMinutes);
        quotes.put(q.id, q);
        while (quotes.size() > 40) quotes.remove(quotes.keySet().iterator().next());
        return q;
    }
    /** The latest quote the player saw from each dealer for each commodity (with its time), for the market overview. */
    public List<Quote> knownQuotes() {
        Map<String, Quote> last = new LinkedHashMap<>();
        for (Quote q : quotes.values()) last.put(q.dealer + "/" + q.commodity, q);
        return new ArrayList<>(last.values());
    }

    // ------------------------------------------------------------------ carrying and storage
    public int carried() { int n = 0; for (Commodity c : commodities.values()) n += g.player.count(c.def()); return n; }
    public int carried(String commodity) { return g.player.count(commodities.get(commodity).def()); }
    public int capacityNow() { return upgraded ? upgradedCapacity : capacity; }
    public Container storage() { var u = city.leases.validSafehouse(); return u == null ? null : u.locker; }
    public int stored() { Container s = storage(); if (s == null) return 0; int n = 0; for (Commodity c : commodities.values()) n += s.contents.count(c.def()); return n; }
    public int stored(String commodity) { Container s = storage(); return s == null ? 0 : s.contents.count(commodities.get(commodity).def()); }

    // ------------------------------------------------------------------ the transaction
    /** The player buys from a dealer: every check first, then money and units move together, once. */
    public Trade buy(Dealer d, long quoteId, int qty, long request) {
        if (requests.contains(request)) return Trade.no("That request was already handled.");
        String v = validate(d, quoteId, qty);
        if (v != null) return Trade.no(v);
        Quote q = quotes.get(quoteId);
        Commodity c = commodities.get(q.commodity);
        if (stock(d, c.id()) < qty) return Trade.no(d.name + " only has " + stock(d, c.id()) + " of " + c.name() + ".", stock(d, c.id()));
        int room = capacityNow() - carried();
        if (qty > room) return Trade.no("You can only carry " + Math.max(0, room) + " more package(s).", Math.max(0, room));
        if (!g.player.canStore(new ItemStack(c.def(), qty))) return Trade.no("Your pack has no room for them.");
        long total = q.buy * qty;
        Money.Route r = city.money.routeFor(total);
        long have = r == Money.Route.POCKET ? city.money.pocketOf(city.me) : city.money.checkingOf(city.me);
        if (have < total) return Trade.no("Not enough " + (r == Money.Route.POCKET ? "Pocket Cash" : "Checking") + " ($" + total + ").");
        // commit: money, then the units, then the record (validated above, so none of these can fail part-way)
        requests.add(request);
        var out = city.money.purchase(city.me, d.account(), total, qty + " " + c.name(), city.ledger.newEvent());
        if (!out.ok()) { requests.remove(request); return Trade.no(out.message()); }
        var taken = stash(d).contents.remove(c.def(), qty);
        int got = 0; for (ItemStack s : taken) got += s.amount;
        g.player.store(new ItemStack(c.def(), got));
        double held = carried(c.id()) - got;
        basisCarried.put(c.id(), (held * basisCarried.getOrDefault(c.id(), 0.0) + total) / Math.max(1, held + got));
        g.state.commit(request, "TradeBuy", city.me, Residents.IDS.getOrDefault(d.key, 0L), DevCity.CITY, q.id, got + " " + c.name() + " for $" + total);
        count(request, () -> { purchases++; unitsBought += qty; expenditure += total; });
        risk(d, total);
        return new Trade(true, "Bought " + qty + " " + c.name() + " for $" + total + ".", qty);
    }
    /** The player sells to a dealer: proceeds are Pocket Cash (capped), the dealer must have the cash, all or nothing. */
    public Trade sell(Dealer d, long quoteId, int qty, long request) {
        if (requests.contains(request)) return Trade.no("That request was already handled.");
        String v = validate(d, quoteId, qty);
        if (v != null) return Trade.no(v);
        Quote q = quotes.get(quoteId);
        Commodity c = commodities.get(q.commodity);
        if (carried(c.id()) < qty) return Trade.no("You only carry " + carried(c.id()) + " of " + c.name() + ".", carried(c.id()));
        long total = q.sell * qty;
        long fundsFor = q.sell <= 0 ? 0 : city.ledger.balance(d.account()) / q.sell;
        if (city.ledger.balance(d.account()) < total) return Trade.no(d.name + " can't afford that many (they can pay for " + fundsFor + ").", (int) fundsFor);
        long room = city.money.pocketMax - city.money.pocketOf(city.me);
        if (total > room) { int ok = (int) Math.max(0, room / q.sell); return Trade.no("Your Pocket Cash can't hold that much ($" + city.money.pocketMax + " limit). You can sell " + ok + ".", ok); }
        if (!stash(d).contents.canAdd(new ItemStack(c.def(), qty))) return Trade.no(d.name + " has no room for them.");
        requests.add(request);
        if (!city.ledger.transfer(d.account(), Money.pocket(city.me), total, "sale: " + qty + " " + c.name(), city.ledger.newEvent())) { requests.remove(request); return Trade.no(city.ledger.lastRefusal); }
        var moved = g.player.takeItems(c.def(), qty);
        for (ItemStack s : moved) stash(d).contents.add(s);
        double basis = basisCarried.getOrDefault(c.id(), 0.0) * qty;
        if (carried(c.id()) == 0) basisCarried.remove(c.id());
        city.notices.money("+$" + total + " Pocket Cash from a sale ($" + city.money.pocketOf(city.me) + ")");
        g.state.commit(request, "TradeSell", city.me, Residents.IDS.getOrDefault(d.key, 0L), DevCity.CITY, q.id, qty + " " + c.name() + " for $" + total);
        long profit = Math.round(total - basis);
        count(request, () -> { sales++; unitsSold += qty; revenue += total; realizedProfit += profit; });
        milestone("first_sale", "Milestone: your first sale.");
        if (realizedProfit >= 500) milestone("profit_500", "Milestone: $500 realised profit.");
        risk(d, total);
        return new Trade(true, "Sold " + qty + " " + c.name() + " for $" + total + ".", qty);
    }
    String validate(Dealer d, long quoteId, int qty) {
        if (d == null) return "No such contact.";
        if (!d.discovered) return "You don't know them.";
        String u = unavailable(d);
        if (u != null) return u;
        if (qty <= 0) return "Pick a quantity of at least one.";
        Quote q = quotes.get(quoteId);
        if (q == null || !q.dealer.equals(d.key)) return "That price isn't on offer.";
        if (g.state.minutes >= q.expires || q.index != (int) Math.floor(g.state.minutes / 1440.0)) return "That price has expired. Ask again for today's price.";
        if (g.law.inCustody(g.player)) return "Not while in custody.";
        return null;
    }
    void count(long request, Runnable r) { if (counted.add(request)) r.run(); }
    /** The risk of a trade: an offence like any other - whether it was seen is up to who was looking (the dealer never tells). */
    void risk(Dealer d, long total) {
        Npc n = npc(d);
        if (n != null) n.friendUntil = g.time + 2;
        g.law.crime(g.player, "DEALING", n == null ? 0 : n.id, (int) Math.min(Integer.MAX_VALUE, total), null, g.state.newRequestId());
    }

    /** The lining upgrade (20 carried instead of 12): bought once from the alley contact through the normal money rule. */
    public String buyUpgrade(Dealer d) {
        if (upgraded) return "You already have it.";
        String u = unavailable(d);
        if (u != null) return u;
        var out = city.money.purchase(city.me, d.account(), upgradePrice, "a jacket with a hidden lining", city.ledger.newEvent());
        if (!out.ok()) return out.message();
        upgraded = true;
        g.state.commit("MarketUpgrade", city.me, 0, DevCity.CITY, 0, "carry capacity " + upgradedCapacity);
        milestone("upgrade", "You can now carry " + upgradedCapacity + " packages.");
        return null;
    }

    /** Moves packages between the pack and the safehouse's storage locker (there, with access, within capacity; basis kept). */
    public String store(String commodity, int qty, boolean in) {
        Container s = storage();
        if (s == null) return "You need a safehouse with a storage locker.";
        if (Math.hypot(g.player.x - s.x, g.player.z - s.z) > 3.5) return "You need to be at your storage locker.";
        if (g.law.inCustody(g.player)) return "Not while in custody.";
        Commodity c = commodities.get(commodity);
        if (qty <= 0) return "Pick a quantity.";
        if (in) {
            if (carried(commodity) < qty) return "You only carry " + carried(commodity) + ".";
            if (stored() + qty > storageCapacity) return "The locker holds " + storageCapacity + " packages (" + (storageCapacity - stored()) + " more).";
            double sb = basisStored.getOrDefault(commodity, 0.0), cb = basisCarried.getOrDefault(commodity, 0.0);
            int had = stored(commodity);
            for (ItemStack st : g.player.takeItems(c.def(), qty)) s.contents.add(st);
            basisStored.put(commodity, (had * sb + qty * cb) / Math.max(1, had + qty));
            if (carried(commodity) == 0) basisCarried.remove(commodity);
        } else {
            if (stored(commodity) < qty) return "There are only " + stored(commodity) + " in the locker.";
            if (carried() + qty > capacityNow()) return "You can only carry " + (capacityNow() - carried()) + " more.";
            double sb = basisStored.getOrDefault(commodity, 0.0), cb = basisCarried.getOrDefault(commodity, 0.0);
            int had = carried(commodity);
            for (ItemStack st : s.contents.remove(c.def(), qty)) if (!g.player.store(st)) g.objects.drop(st, g.player.x, g.player.y + 0.05f, g.player.z);
            basisCarried.put(commodity, (had * cb + qty * sb) / Math.max(1, had + qty));
            if (stored(commodity) == 0) basisStored.remove(commodity);
        }
        g.state.commit("StashTransfer", city.me, 0, DevCity.CITY, 0, qty + " " + c.name() + (in ? " stored" : " taken"));
        return null;
    }

    // ------------------------------------------------------------------ losses (death, arrest)
    /** A death: carried packages are lost, once (an explicit exception to kept possessions). Returns the units lost. */
    public int onDeath(long event) {
        if (!counted.add(-Math.abs(event) - 1)) return 0;
        int n = 0;
        for (Commodity c : commodities.values()) {
            int have = carried(c.id());
            if (have == 0) continue;
            for (ItemStack s : g.player.takeItems(c.def(), have)) g.state.burn(s.def, s.amount);
            unitsLost += have; lossBasis += Math.round(basisCarried.getOrDefault(c.id(), 0.0) * have);
            basisCarried.remove(c.id());
            n += have;
        }
        return n;
    }
    /** An arrest's seizure took these packages into evidence (Evidence.seize): the loss recorded once. */
    public void seized(ItemDef def, int amount) {
        Commodity c = commodities.get(def.id);
        if (c == null) return;
        unitsLost += amount; lossBasis += Math.round(basisCarried.getOrDefault(c.id(), 0.0) * amount);
        basisCarried.remove(c.id());
    }
    public boolean commodity(ItemDef d) { return d != null && commodities.containsKey(d.id); }

    // ------------------------------------------------------------------ events, restock, discovery by proximity
    void scheduleEvents(int idx) {
        List<Dealer> ds = new ArrayList<>(dealers.values());
        if (ds.size() < 2) return;
        double day = idx * 1440.0;
        long h = seed * 31 + idx * 1009L;
        Dealer a = ds.get((int) Math.floorMod(h, ds.size())), b = ds.get((int) Math.floorMod(h + 1, ds.size())), src = null;
        String ca = a.catalog.get((int) Math.floorMod(h, a.catalog.size())), cb = null;
        // the supply event: a commodity the receiving dealer trades that another dealer also holds (seeded choice among them)
        for (int k = 0; k < b.catalog.size() && src == null; k++) {
            String cand = b.catalog.get((int) Math.floorMod((h >> 3) + k, b.catalog.size()));
            for (int j = 0; j < ds.size(); j++) { Dealer o = ds.get((int) Math.floorMod(h + 2 + j, ds.size())); if (o != b && o.catalog.contains(cand)) { src = o; cb = cand; break; } }
        }
        if (src == null) src = b;
        String id1 = "demand:" + idx, id2 = "supply:" + idx;
        if (events.stream().noneMatch(e -> e.id == id1.hashCode())) events.add(new Event(id1.hashCode(), "DEMAND", a.key, ca, null, 0, day + 360, day + 900, demandFactor));
        if (src != b && src.catalog.contains(cb) && events.stream().noneMatch(e -> e.id == id2.hashCode())) events.add(new Event(id2.hashCode(), "SUPPLY", b.key, cb, src.key, 4, day + 480, day + 1200, 1));
        while (events.size() > 12) events.remove(0);
    }
    public void update(float dt) {
        refresh();
        double now = g.state.minutes;
        for (Event e : events) {
            if (!e.active(now) || e.notified) continue;
            e.notified = true;
            if (e.type.equals("SUPPLY")) {
                // a declared transfer between two dealers: the packages move, none are made
                Dealer from = dealers.get(e.from), to = dealers.get(e.dealer);
                Commodity c = commodities.get(e.commodity);
                int move = Math.min(e.units, stock(from, c.id()));
                if (move > 0) { for (ItemStack s : stash(from).contents.remove(c.def(), move)) stash(to).contents.add(s); g.state.commit("MarketTransfer", 0, 0, DevCity.CITY, e.id, move + " " + c.name() + " from " + from.name + " to " + to.name); }
            }
            Dealer d = dealers.get(e.dealer);
            if (d != null && d.discovered) message("event:" + e.id, e.type.equals("DEMAND") ? d.name + " is paying more for " + commodities.get(e.commodity).name() + " for a while." : d.name + " has fresh " + commodities.get(e.commodity).name() + " in.");
        }
        // a contact noticed: close to an undiscovered dealer at work, their marker shows (the introduction is in person)
        for (Dealer d : dealers.values()) {
            if (d.revealed) continue;
            Npc n = npc(d);
            if (n != null && n.alive && n.routine != null && n.routine.onShift(g.state.hourOfDay()) && n.distTo(g.player) < 7 && !g.law.inCustody(n)) {
                d.revealed = true;
                city.notices.post(n.name + " seems to be doing some kind of business here. Talk to them?");
            }
        }
    }
    /** Every few days a dealer short of stock restocks through a declared import, paid from their own cash. */
    public void restock() {
        if (refreshIndex % 3 != 0) return;
        for (Dealer d : dealers.values()) for (var e : d.initialStock.entrySet()) {
            Commodity c = commodities.get(e.getKey());
            int have = stock(d, c.id()), want = e.getValue() - have;
            if (want < e.getValue() / 2) continue;
            long cost = Math.round(c.reference() * 0.5) * want;
            if (city.ledger.balance(d.account()) < cost) continue;
            if (!city.ledger.transfer(d.account(), "ext:market", cost, "import of " + want + " " + c.name(), city.ledger.newEvent())) continue;
            stash(d).contents.add(new ItemStack(c.def(), want));
            g.state.mint(c.def(), want);
            g.state.commit("MarketImport", 0, 0, DevCity.CITY, 0, want + " " + c.name() + " for " + d.name + " ($" + cost + ")");
        }
    }
    void message(String id, String text) { if (!messageIds.add(id)) return; messages.add(g.state.clockText() + " " + text); city.notices.post(text); }
    void milestone(String id, String text) { if (milestones.add(id)) { g.state.commit("Milestone", city.me, 0, DevCity.CITY, 0, id); city.notices.post(text); } }
    public Set<String> milestones() { return milestones; }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> ds = new LinkedHashMap<>();
        for (Dealer d : dealers.values()) ds.put(d.key, List.of(d.revealed, d.discovered, d.knownX, d.knownZ));
        m.put("dealers", ds);
        List<Object> qs = new ArrayList<>(); for (Quote q : quotes.values()) qs.add(List.of(q.id, q.dealer, q.commodity, q.buy, q.sell, q.index, q.made, q.expires));
        m.put("quotes", qs);
        List<Object> es = new ArrayList<>(); for (Event e : events) es.add(List.of(e.id, e.type, e.dealer, e.commodity, e.from == null ? "" : e.from, e.units, e.start, e.end, e.factor, e.notified));
        m.put("events", es);
        m.put("basisCarried", new LinkedHashMap<>(basisCarried)); m.put("basisStored", new LinkedHashMap<>(basisStored));
        m.put("upgraded", upgraded); m.put("index", refreshIndex); m.put("seq", seq);
        m.put("requests", new ArrayList<>(requests)); m.put("counted", new ArrayList<>(counted));
        m.put("milestones", new ArrayList<>(milestones)); m.put("messageIds", new ArrayList<>(messageIds)); m.put("messages", new ArrayList<>(messages));
        m.put("stats", List.of(purchases, sales, unitsBought, unitsSold, expenditure, revenue, realizedProfit, unitsLost, lossBasis));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        if (!m.containsKey("dealers")) return;
        ((Map<String, Object>) m.get("dealers")).forEach((k, v) -> { Dealer d = dealers.get(k); if (d == null) return; List<Object> l = (List<Object>) v; d.revealed = (Boolean) l.get(0); d.discovered = (Boolean) l.get(1); d.knownX = ((Number) l.get(2)).floatValue(); d.knownZ = ((Number) l.get(3)).floatValue(); });
        quotes.clear(); for (Object o : (List<Object>) m.getOrDefault("quotes", List.of())) { List<Object> l = (List<Object>) o; Quote q = new Quote(n(l.get(0)), (String) l.get(1), (String) l.get(2), n(l.get(3)), n(l.get(4)), (int) n(l.get(5)), d(l.get(6)), d(l.get(7))); quotes.put(q.id, q); }
        events.clear(); for (Object o : (List<Object>) m.getOrDefault("events", List.of())) { List<Object> l = (List<Object>) o; String from = (String) l.get(4); Event e = new Event(n(l.get(0)), (String) l.get(1), (String) l.get(2), (String) l.get(3), from.isEmpty() ? null : from, (int) n(l.get(5)), d(l.get(6)), d(l.get(7)), d(l.get(8))); e.notified = (Boolean) l.get(9); events.add(e); }
        basisCarried.clear(); ((Map<String, Object>) m.getOrDefault("basisCarried", Map.of())).forEach((k, v) -> basisCarried.put(k, d(v)));
        basisStored.clear(); ((Map<String, Object>) m.getOrDefault("basisStored", Map.of())).forEach((k, v) -> basisStored.put(k, d(v)));
        upgraded = (Boolean) m.getOrDefault("upgraded", false); refreshIndex = (int) n(m.getOrDefault("index", -1)); seq = n(m.getOrDefault("seq", 1));
        requests.clear(); for (Object o : (List<Object>) m.getOrDefault("requests", List.of())) requests.add(n(o));
        counted.clear(); for (Object o : (List<Object>) m.getOrDefault("counted", List.of())) counted.add(n(o));
        milestones.clear(); for (Object o : (List<Object>) m.getOrDefault("milestones", List.of())) milestones.add(String.valueOf(o));
        messageIds.clear(); for (Object o : (List<Object>) m.getOrDefault("messageIds", List.of())) messageIds.add(String.valueOf(o));
        messages.clear(); for (Object o : (List<Object>) m.getOrDefault("messages", List.of())) messages.add(String.valueOf(o));
        List<Object> s = (List<Object>) m.getOrDefault("stats", List.of(0, 0, 0, 0, 0, 0, 0, 0, 0));
        purchases = n(s.get(0)); sales = n(s.get(1)); unitsBought = n(s.get(2)); unitsSold = n(s.get(3)); expenditure = n(s.get(4)); revenue = n(s.get(5)); realizedProfit = n(s.get(6)); unitsLost = n(s.get(7)); lossBasis = n(s.get(8));
    }
    static long n(Object o) { return ((Number) o).longValue(); }
    static double d(Object o) { return ((Number) o).doubleValue(); }
}
