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

/** Finite resident stock and funds, daily quotes and witnessed exchanges. */
public final class Market {
    public record Commodity(String id, String name, int tier, long reference, ItemDef def) {}
    public static final class Dealer {
        public final String key, faction, name; public final List<String> catalog = new ArrayList<>();
        public final Map<String, Double> modifier = new LinkedHashMap<>();
        public boolean revealed, discovered;
        public double bargainUntil;
        public int tokens;
        public String accepted="";
        public int discount, acceptedUnits;
        public int district;
        public float knownX, knownZ;
        public long initialFunds;
        public final Map<String, Integer> initialStock = new LinkedHashMap<>();
        Dealer(String key, String faction, String name) { this.key = key; this.faction = faction; this.name = name; }
        public String account() { return "dealer:" + key; }
    }
    public static final class Quote {
        public final long id; public final String dealer, commodity; public final long buy, sell; public final int index; public final double made, expires;
        private final double ask, bid;
        Quote(long id,String dealer,String commodity,double ask,double bid,int index,double made,double expires) {
            this.id=id; this.dealer=dealer; this.commodity=commodity;
            this.ask=ask; this.bid=bid; this.buy=Math.max(1,Math.round(ask)); this.sell=Math.max(1,Math.round(bid));
            this.index=index; this.made=made; this.expires=expires;
        }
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
    private boolean upgraded; // Saved for compatibility with pre-grid jackets.
    public int refreshIndex = -1;
    public final long seed;
    final double spread, variation, demandFactor;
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
        spread = Data.num(m, "spread", 0.3); variation = Data.num(m, "variation", 0.15); demandFactor = Data.num(m, "demandFactor", 1.3);
        for (Map<String, Object> c : Drug.listed()) {
            ItemDef d = new ItemDef(Data.str(c, "id", "?"), Data.str(c, "name", "?"));
            d.value = 0; d.color = (int) Data.lng(c, "color", 0x808080); d.stackable = true;
            d.examine = "Controlled substance. Possession is illegal.";
            d = Items.register(d);
            commodities.put(d.id, new Commodity(d.id, d.name, (int) Data.lng(c, "risk", 1), Math.round(Drug.of(d).value(1)), d));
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
            if (c.contents.stacks().isEmpty()) for (var e : d.initialStock.entrySet()) { Commodity cm = commodities.get(e.getKey()); if (cm == null) continue; c.contents.add(Drug.lot(cm.def(),e.getValue(),d.faction)); g.state.mint(cm.def(), e.getValue()); }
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
        if (n == null || !n.alive || !n.loaded) return "They aren't around.";
        if (!g.player.alive || n.fightTarget!=0 || n.hostileToPlayer || n.asleep() || n.goal==rpg.ai.Brain.Goal.FLEE || n.goal==rpg.ai.Brain.Goal.HIDE || n.reacting || g.player.reacting || n.restraint!=0 || g.player.restraint!=0) return "Business interrupted.";
        if(g.player.drugAction!=null || g.player.smoking!=null) return "Free your hands first.";
        if (g.law.inCustody(n)) return "They're in custody.";
        if (n.routine != null && !n.routine.onShift(g.state.hourOfDay())) return "They aren't doing business at this hour.";
        if (n.distTo(g.player) > 4.5f || !g.vox.sight(n.x,n.eyeY(),n.z,g.player.x,g.player.eyeY(),g.player.z)) return "You need to be with them.";
        return null;
    }
    public Dealer dealerFor(Npc n) { for (Dealer d : dealers.values()) if (Residents.IDS.getOrDefault(d.key, 0L) == n.id) return d; return null; }
    /**
     * Whether the player may be introduced. An independent contact deals with anyone; a street dealer (independent too,
     *) only with someone known to them - a friend, or someone who already takes contract work; the Family's
     * contact accepts a member of the Family or someone with their trust.
     */
    public String introRefusal(Dealer d) {
        if (d.faction.equals("independent")) return null;
        if (d.faction.equals("crew")) {
            Npc n = npc(d);
            boolean known = city.roles.has(city.me, dark.role.Roles.Role.INDEPENDENT_CRIMINAL) || n != null && city.relations.of(n.id, city.me) >= 0.3f;
            return known ? null : "They don't know you. (Someone has to vouch for you, or you need to be in the trade.)";
        }
        if (d.faction.equals("mafia") && (city.roles.has(city.me,dark.role.Roles.Role.MAFIA)
                || npc(d)!=null && city.relations.of(npc(d).id,city.me)>=.6f)) return null;
        return "They don't know you. (You need a Family introduction or their trust.)";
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
        message("contact:" + d.key, "New contact: " + d.name + ", " + dark.law.Enforcement.districtName(d.district));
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
    /** Chris: a fifth either way. It said a quarter, Hoodie, and nobody could tell me who picked that. */
    static final double DRIFT = .2;
    double mid(Dealer d, Commodity c, int idx) {
        long h = seed * 0x9E3779B97F4A7C15L ^ idx * 0xC2B2AE3D27D4EB4FL ^ d.key.hashCode() * 31L ^ c.id.hashCode();
        h ^= h >>> 33; h *= 0xFF51AFD7ED558CCDL; h ^= h >>> 33;
        double v = ((h >>> 11) / (double) (1L << 53)) * 2 - 1;
        // local control: a dealer in a district the other side holds charges a risk premium
        double turf = city.factionOps == null ? 1 : city.factionOps.quoteModifier(d.faction, d.district);
        return c.reference() * factionModifier.getOrDefault(d.faction, 1.0) * d.modifier.getOrDefault(c.id, 1.0) * turf * (1 + Math.round(v * variation * 10000)/10000.0);
    }
    /** A fixed quote for one interaction: buy (the player pays) and sell (the player receives), event modifiers applied. */
    public Quote quote(Dealer d, String commodity) {
        refresh();
        Commodity c = commodities.get(commodity);
        double mid = c.reference()*Math.clamp(mid(d,c,refreshIndex)/c.reference(),1-DRIFT,1+DRIFT);
        double now = g.state.minutes;
        double buy = mid * (1 + spread / 2);
        double sellMid = mid * (1 - spread / 2);
        for (Event e : events) if (e.active(now) && e.type.equals("DEMAND") && e.dealer.equals(d.key) && e.commodity.equals(commodity)) sellMid *= e.factor;
        double sell=Math.min(c.reference()*(1+DRIFT)*(1-spread/2),sellMid);
        Quote q = new Quote(seq++, d.key, commodity, buy, sell, refreshIndex, now, (refreshIndex+1)*1440.0);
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
    public int freeCells() { return g.player.grids().stream().mapToInt(rpg.item.Inventory::freeSlots).sum(); }
    public Container storage() { var u = city.leases.validSafehouse(); return u == null ? null : u.locker; }
    public int stored() { Container s = storage(); if (s == null) return 0; int n = 0; for (Commodity c : commodities.values()) n += s.contents.count(c.def()); return n; }
    public int stored(String commodity) { Container s = storage(); return s == null ? 0 : s.contents.count(commodities.get(commodity).def()); }

    public long total(Quote q,int qty,boolean buying,int discount) {
        Commodity c=commodities.get(q.commodity);
        double scale=worth(q,qty,buying)/c.reference();
        return Math.max(1,Math.round(scale*(buying?q.ask:q.bid)*(100-discount)/100.0));
    }
    /** What's actually going across, grade and all. If there isn't that much there, it's priced as ordinary. */
    private double worth(Quote q,int qty,boolean buying) {
        Commodity c=commodities.get(q.commodity); Drug drug=Drug.of(c.def());
        if(qty>(buying?stock(dealers.get(q.dealer),c.id()):carried(c.id()))) return drug.value(qty);
        return drug.value(preview(dealers.get(q.dealer),c,qty,buying));
    }
    public int payable(Dealer d,Quote q) {
        long room=Math.min(city.ledger.balance(d.account()), city.money.pocketMax-city.money.pocketOf(city.me));
        int lo=0, hi=carried(q.commodity);
        while(lo<hi) {
            int mid=lo+(hi-lo+1)/2;
            if(total(q,mid,false,0)<=room) lo=mid; else hi=mid-1;
        }
        return lo;
    }
    public List<ItemStack> preview(Dealer d,Commodity c,int qty,boolean buying) {
        if(buying) return stash(d).contents.copy().remove(c.def(),qty);
        List<ItemStack> lots=new ArrayList<>();
        for(var grid:g.player.grids()) {
            int n=Math.min(qty,grid.count(c.def()));
            if(n>0) lots.addAll(grid.copy().remove(c.def(),n));
            qty-=n;
        }
        return lots;
    }
    public void bargaining(Dealer d) {
        if(g.state.minutes<d.bargainUntil) return;
        d.bargainUntil=Math.min(g.state.minutes+60,(refreshIndex+1)*1440.0);
        d.tokens=3; d.accepted=""; d.discount=0;
    }
    public boolean propose(Dealer d,Quote q,int units,int discount) {
        if(validate(d,q.id,units)!=null || stock(d,q.commodity)<units || discount!=5 && discount!=10) return false;
        bargaining(d);
        if(d.tokens<=0) return false;
        d.tokens--;
        if(city.relations.of(npc(d).id,city.me)<(discount==5?.25f:.60f)) return false;
        d.accepted=q.commodity; d.acceptedUnits=units; d.discount=discount;
        return true;
    }
    public int discount(Dealer d,Quote q,int units) {
        return g.state.minutes<d.bargainUntil && d.accepted.equals(q.commodity) && units==d.acceptedUnits?d.discount:0;
    }

    /** The player buys from a dealer: every check first, then money and units move together, once. */
    public Trade buy(Dealer d, long quoteId, int qty, long request) {
        if (requests.contains(request)) return Trade.no("That request was already handled.");
        String v = validate(d, quoteId, qty);
        if (v != null) return Trade.no(v);
        Quote q = quotes.get(quoteId);
        Commodity c = commodities.get(q.commodity);
        if (stock(d, c.id()) < qty) return Trade.no(d.name + " only has " + stock(d, c.id()) + " of " + c.name() + ".", stock(d, c.id()));
        if (!g.player.canStoreAll(preview(d,c,qty,true))) return Trade.no("Your pack has no room for them.");
        long total = total(q,qty,true,discount(d,q,qty));
        if(city.money.pocketOf(city.me)<total) return Trade.no("Not enough Cash ($"+total+").");
        if(city.ledger.balance(d.account())+total>city.money.pocketMax) return Trade.no("Their cash pocket is full.");
        return bought(d,c,qty,total,q.id,request);
    }
    /** Paid and handed over. Everything that could stop it has been looked at by now. */
    private Trade bought(Dealer d, Commodity c, int qty, long total, long from, long request) {
        if(!city.ledger.transfer(Money.pocket(city.me),d.account(),total,"purchase: "+c.name(),city.ledger.newEvent()))
            return Trade.no(city.ledger.lastRefusal);
        requests.add(request);
        d.accepted="";
        var taken = stash(d).contents.remove(c.def(), qty);
        int got = 0; for (ItemStack s : taken) got += s.amount;
        for(ItemStack lot:taken) g.player.store(lot);
        double held = carried(c.id()) - got;
        basisCarried.put(c.id(), (held * basisCarried.getOrDefault(c.id(), 0.0) + total) / Math.max(1, held + got));
        g.state.commit(request, "TradeBuy", city.me, Residents.IDS.getOrDefault(d.key, 0L), DevCity.CITY, from, got + " " + c.name() + " for $" + total);
        count(request, () -> { purchases++; unitsBought += qty; expenditure += total; });
        exchange(d,c,qty,taken.get(0),true);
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
        long total=total(q,qty,false,0);
        int allowed=payable(d,q);
        if(qty>allowed) return Trade.no("Cash limit. You can sell "+allowed+".",allowed);
        if(!stash(d).contents.canAddAll(preview(d,c,qty,false))) return Trade.no("Their pack is full.");
        return sold(d,c,qty,total,q.id,request);
    }
    private Trade sold(Dealer d, Commodity c, int qty, long total, long from, long request) {
        requests.add(request);
        if (!city.ledger.transfer(d.account(), Money.pocket(city.me), total, "sale: " + qty + " " + c.name(), city.ledger.newEvent())) { requests.remove(request); return Trade.no(city.ledger.lastRefusal); }
        var moved = g.player.takeItems(c.def(), qty);
        for (ItemStack s : moved) stash(d).contents.add(s);
        double basis = basisCarried.getOrDefault(c.id(), 0.0) * qty;
        if (carried(c.id()) == 0) basisCarried.remove(c.id());
        city.notices.money("+$" + total + " Sale");
        g.state.commit(request, "TradeSell", city.me, Residents.IDS.getOrDefault(d.key, 0L), DevCity.CITY, from, qty + " " + c.name() + " for $" + total);
        long profit = Math.round(total - basis);
        count(request, () -> { sales++; unitsSold += qty; revenue += total; realizedProfit += profit; });
        milestone("first_sale", "Milestone: first sale");
        if (realizedProfit >= 500) milestone("profit_500", "Milestone: $500 profit");
        exchange(d,c,qty,moved.get(0),false);
        return new Trade(true, "Sold " + qty + " " + c.name() + " for $" + total + ".", qty);
    }
    // ------------------------------------------------------------------ haggling
    /** Deals being argued over, when they'll next argue, how many there have been, and what he's promised them off the next one. */
    private final Map<String, Haggle> talks = new LinkedHashMap<>();
    private final Map<String, Double> cool = new LinkedHashMap<>();
    private final Map<String, Integer> argued = new LinkedHashMap<>(), promised = new LinkedHashMap<>();
    private static String deal(Dealer d, String commodity, boolean buying) { return d.key + "/" + commodity + "/" + (buying ? "buy" : "sell"); }

    /** Why there's no arguing with them about that. Null: go ahead. */
    public String refusal(Dealer d, String commodity, boolean buying) {
        if (d == null) return "No such contact."; if (!d.discovered) return "You don't know them.";
        if (!d.catalog.contains(commodity)) return "They don't deal in that.";
        String why = unavailable(d); if (why != null) return why; if (g.law.inCustody(g.player)) return "Not while in custody.";
        refresh(); Haggle h = talks.get(deal(d, commodity, buying)); if (h != null && h.day == refreshIndex) return null;
        double till = Math.max(cool.getOrDefault(d.key, 0.0), cool.getOrDefault(deal(d, commodity, buying), 0.0));
        if (g.state.minutes < till) return "Not again so soon.";
        if ((buying ? stock(d, commodity) : carried(commodity)) <= 0) return buying ? "Sold out" : "You've got none.";
        return null;
    }
    /** The deal they were on already, or a new one. Null: see refusal. */
    double misreads() { return city.habits.misreads(g.player); }
    public Haggle haggle(Dealer d, String commodity, int units, boolean buying) {
        if (refusal(d, commodity, buying) != null) return null;
        String key = deal(d, commodity, buying); Haggle h = talks.get(key);
        // Chris: came back with better stuff than he left with. Same argument, same patience, but it's priced on what's there now
        if (h != null && h.day == refreshIndex) { if (!h.over && standard(h) != h.standard) h.price(); return h; }
        int most = buying ? stock(d, commodity) : carried(commodity), n = Math.clamp(units, 1, Math.min(most, Drug.of(commodities.get(commodity).def()).maxUnits()));
        long s = seed * 31 + key.hashCode(); s = s * 31 + refreshIndex; s = s * 31 + argued.getOrDefault(key, 0);
        h = new Haggle(this, d, commodity, n, buying, false, refreshIndex, s, regard(d), leans(d, commodity, buying), city.ledger.balance(d.account())); talks.put(key, h); return h;
    }
    /** Chris: David, two things they'd never say out loud. They can get it from somebody else, and how badly they need it themselves. */
    public int leans(Dealer d, String commodity, boolean buying) {
        int by = 0; boolean rival = false; for (Dealer o : dealers.values()) if (o != d && o.discovered && o.catalog.contains(commodity) && stock(o, commodity) > 0 && npc(o) instanceof Npc n && n.alive && !g.law.inCustody(n)) rival = true;
        if (rival) by += buying ? Haggle.rule("givesRival", 4) : -Haggle.rule("givesRival", 4);
        if (!buying && npc(d) instanceof Npc n && city.habits.need(n, Drug.of(commodities.get(commodity).def())) >= 60) by += Haggle.rule("givesHooked", 25);
        return by;
    }
    float regard(Dealer d) { Npc n = npc(d); return n == null ? 0 : city.relations.of(n.id, city.me); }
    int available(Haggle h, String commodity) { return h.buying ? stock(h.dealer, commodity) : carried(commodity); }
    long standard(Haggle h) {
        double v = 0; for (var p : h.parts) v += total(quote(h.dealer, p.commodity), p.units, h.buying, 0);
        int off = promised.getOrDefault(h.dealer.key, 0); return Math.max(1, Math.round(v * (100 + (h.buying ? off : -off)) / 100.0));
    }
    private List<ItemStack> lots(Haggle h, Haggle.Part p) { int n = Math.min(p.units, available(h, p.commodity)); return n <= 0 ? List.of() : preview(h.dealer, commodities.get(p.commodity), n, h.buying); }
    String gradeOf(Haggle h, Haggle.Part p) { Drug.Grade g = null; for (ItemStack s : lots(h, p)) { if (g != null && g != Drug.grade(s)) return "Mixed"; g = Drug.grade(s); } return g == null ? "" : g.title; }
    /** Talking up his own, or down theirs. It's in front of both of them, so it has to be true. */
    String pitch(Haggle h) {
        for (ItemStack s : lots(h, h.parts.getFirst())) { var q = Drug.grade(s); if (h.buying ? q.compareTo(Drug.Grade.STANDARD) >= 0 : q.compareTo(Drug.Grade.FINE) < 0) return h.buying ? "Nothing wrong with it" : "Not good enough"; }
        return null;
    }
    String interrupted(Haggle h) {
        if (h.day != (int) Math.floor(g.state.minutes / 1440.0)) return "That was yesterday's price.";
        if (!h.phone) { String why = unavailable(h.dealer); if (why != null) return why; } if (g.law.inCustody(g.player)) return "Not while in custody.";
        for (var p : h.parts) if (available(h, p.commodity) < p.units) return "There isn't that much any more.";
        return null;
    }
    private void finished(Haggle h) { String key = deal(h.dealer, h.parts.getFirst().commodity, h.buying); talks.remove(key); argued.merge(key, 1, Integer::sum); cool.put(key, g.state.minutes + Haggle.rule("cooldown", 60)); }
    /** Somebody's had enough. He walks off, that's a bit rude. They run out of patience with a seller, that's worse. */
    void walked(Haggle h, boolean him) {
        finished(h); cool.put(h.dealer.key, g.state.minutes + Haggle.rule("cooldown", 60)); Npc n = npc(h.dealer); if (n == null) return;
        if (him || !h.buying) city.relations.nudge(n.id, city.me, him ? -.01f : -.03f, "walked away from a deal");
    }
    /**
     * Chris: David, call this one when they've agreed. Both hands go out, and close() runs when they touch. told gets what
     * came of it. Somebody backs out or gets shot halfway: nothing's moved and the deal's still on the table.
     */
    public void shake(Haggle h, java.util.function.Consumer<Trade> told) {
        Npc n = h == null ? null : npc(h.dealer); var all = h == null ? List.<ItemStack>of() : lots(h, h.parts.getFirst()); long req = g.state.newRequestId();
        if (n == null || h.phone || all.isEmpty() || city.smart.instant) { told.accept(close(h, req)); return; }
        var goods = dark.smart.Exchange.Held.of(all.getFirst()); var cash = dark.smart.Exchange.Held.CASH;
        if (!city.smart.exchange.start(g.player, n, h.buying ? cash : goods, h.buying ? goods : cash, () -> { Trade t = close(h, req); told.accept(t); return t.ok(); }, () -> told.accept(Trade.no("Deal's off.")))) told.accept(close(h, req));
    }
    /** Shaken on: the money and all of it across, or none of it. */
    public Trade close(Haggle h, long request) {
        if (requests.contains(request)) return Trade.no("That request was already handled.");
        if (h == null || !h.over || h.agreed <= 0 || h.closed) return Trade.no("Nothing's agreed.");
        String why = interrupted(h); if (why != null) return Trade.no(why); Dealer d = h.dealer; long price = h.agreed;
        if (standard(h) != h.standard) { finished(h); h.closed = true; return Trade.no("Not the same goods any more."); }
        List<ItemStack> all = new ArrayList<>(); List<int[]> moves = new ArrayList<>();
        for (var p : h.parts) { int free = h.sweet == 1 && p == h.parts.getFirst() ? 1 : 0; if (available(h, p.commodity) < p.units + free) return Trade.no("There isn't that much any more."); all.addAll(preview(d, commodities.get(p.commodity), p.units + free, h.buying)); moves.add(new int[]{p.units + free}); }
        long from = h.buying ? city.money.pocketOf(city.me) : city.ledger.balance(d.account()), to = h.buying ? city.ledger.balance(d.account()) : city.money.pocketOf(city.me);
        if (from < price) return Trade.no(h.buying ? "Not enough Cash ($" + price + ")." : "They haven't got $" + price + "."); if (to + price > city.money.pocketMax) return Trade.no(h.buying ? "Their cash pocket is full." : "You can't carry that much cash.");
        if (h.buying ? !g.player.canStoreAll(all) : !stash(d).contents.canAddAll(all)) return Trade.no(h.buying ? "Your pack has no room for them." : "Their pack is full.");
        // Chris: a price for each thing in it, so the books work. Whatever doesn't divide goes on the last one, same as every bar tab I've ever split
        double whole = 0; double[] each = new double[h.parts.size()]; for (int i = 0; i < each.length; i++) { var p = h.parts.get(i); whole += each[i] = total(quote(d, p.commodity), p.units, h.buying, 0); }
        long left = price; for (int i = 0; i < each.length; i++) {
            Commodity c = commodities.get(h.parts.get(i).commodity); long share = i == each.length - 1 ? left : Math.min(left - (each.length - 1 - i), Math.max(1, Math.round(price * each[i] / whole))); left -= share;
            Trade t = h.buying ? bought(d, c, moves.get(i)[0], share, 0, i == 0 ? request : g.state.newRequestId()) : sold(d, c, moves.get(i)[0], share, 0, i == 0 ? request : g.state.newRequestId());
            if (!t.ok()) return t;
        }
        h.closed = true; finished(h); if (h.sweet == 2) promised.put(d.key, Haggle.rule("tokenPercent", 5)); else promised.remove(d.key);
        if (!h.buying) { orders++; if (milestones.add("order:" + d.key + ":" + h.day)) city.relations.nudge(npc(d).id, city.me, .05f, "a deal that went right"); }
        return new Trade(true, (h.buying ? "Bought for $" : "Sold for $") + price + ".", 0);
    }

    String validate(Dealer d, long quoteId, int qty) {
        if (d == null) return "No such contact.";
        if (!d.discovered) return "You don't know them.";
        if (qty <= 0) return "Pick a quantity of at least one.";
        Quote q = quotes.get(quoteId);
        if (q == null || !q.dealer.equals(d.key) || !d.catalog.contains(q.commodity)) return "That price isn't on offer.";
        if (g.state.minutes >= q.expires || q.index != (int) Math.floor(g.state.minutes / 1440.0)) return "That price has expired. Ask again for today's price.";
        String u = unavailable(d);
        if (u != null) return u;
        if (g.law.inCustody(g.player)) return "Not while in custody.";
        return null;
    }
    void count(long request, Runnable r) { if (counted.add(request)) r.run(); }
    /** Animate committed custody only. The transient hand prop never awards an item. */
    private void exchange(Dealer d,Commodity c,int qty,ItemStack lot,boolean buying) {
        Npc n=npc(d);
        var p=g.player;
        float x=(p.x+n.x)*.5f, y=(p.chestY()+n.chestY())*.5f-.18f, z=(p.z+n.z)*.5f;
        if(!city.smart.exchange.on(n)) {
            n.wantYaw=(float)Math.atan2(n.x-p.x,n.z-p.z);
            p.reach(g.time,rpg.actor.Actor.Reach.CASH,x,y,z);
            n.reach(g.time,rpg.actor.Actor.Reach.CASH,x,y,z);
            (buying?p:n).receivedLot=lot.copyWhole();
        }
        int witnesses=g.law.crime(p,"DEALING",n.id,Drug.of(c.def()).fine*Drug.of(c.def()).multiplier(qty),null,g.state.newRequestId());
        boolean police=false;
        if(witnesses>0) for(Npc w:g.npcs) if(w.watch() && w.distTo(n)<9 && g.ai.canSee(n,w)) { police=true; break; }
        if(police)
            g.ai.say(n,"Police. We're done talking.");
        else if(stock(d,c.id())==0) g.ai.say(n,"That was the last of it.");
        else if(!buying) g.ai.say(n,"Count's right. We're square.");
        else if(Drug.grade(lot).compareTo(Drug.Grade.FINE)>=0) g.ai.say(n,"That's the good stuff.");
        else g.ai.say(n,"All yours.");
    }

    public long orders;
    public void completedOrder(Dealer d,Quote q,int qty) {
        orders++;
        String credit="order:"+d.key+":"+q.index;
        if(milestones.add(credit)) city.relations.nudge(npc(d).id,city.me,.05f,"fulfilled a customer order");
        g.state.commit("OrderCompleted",city.me,npc(d).id,DevCity.CITY,q.id,
            qty+" "+commodities.get(q.commodity).name());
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
            double sb = basisStored.getOrDefault(commodity, 0.0), cb = basisCarried.getOrDefault(commodity, 0.0);
            int had = stored(commodity);
            if(!s.contents.canAddAll(preview(null,c,qty,false))) return "No room in this locker.";
            for (ItemStack st : g.player.takeItems(c.def(), qty)) s.contents.add(st);
            basisStored.put(commodity, (had * sb + qty * cb) / Math.max(1, had + qty));
            if (carried(commodity) == 0) basisCarried.remove(commodity);
        } else {
            if (stored(commodity) < qty) return "There are only " + stored(commodity) + " in the locker.";
            double sb = basisStored.getOrDefault(commodity, 0.0), cb = basisCarried.getOrDefault(commodity, 0.0);
            int had = carried(commodity);
            if(!g.player.canStoreAll(s.contents.copy().remove(c.def(),qty))) return "No room in your pack.";
            for (ItemStack st : s.contents.remove(c.def(), qty)) g.player.store(st);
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
    /** A stash off the street in one go: whoever's lowest on it pays over the odds till they've got some more. */
    public boolean short_(String commodity, int units) {
        Commodity c = commodities.get(commodity);
        if (c == null || units <= 0) return false;
        Dealer low = null;
        for (Dealer d : dealers.values()) if (d.catalog.contains(commodity) && (low == null || stock(d, commodity) < stock(low, commodity))) low = d;
        if (low == null) return false;
        for (Event e : events) if (e.type.equals("DEMAND") && e.dealer.equals(low.key) && e.commodity.equals(commodity) && e.active(g.state.minutes)) return false;
        events.add(new Event(("raid:" + g.state.tick + commodity).hashCode(), "DEMAND", low.key, commodity, null, 0, g.state.minutes, g.state.minutes + 1440, demandFactor));
        while (events.size() > 12) events.remove(0);
        return true;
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
        if (events.stream().noneMatch(e -> e.id == id1.hashCode())) events.add(new Event(id1.hashCode(), "DEMAND", a.key, ca, null, 0, day, day + 1440, demandFactor));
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
                if (move > 0 && stash(to).contents.canAddAll(preview(from,c,move,true))) { for (ItemStack s : stash(from).contents.remove(c.def(), move)) stash(to).contents.add(s); g.state.commit("MarketTransfer", 0, 0, DevCity.CITY, e.id, move + " " + c.name() + " from " + from.name + " to " + to.name); }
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
                city.notices.post("Dealing here: " + city.klasp.nameOf(n));
            }
        }
    }
    /** Every few days a dealer short of stock restocks through a declared import, paid from their own cash. */
    public void restock() {
        if (refreshIndex % 3 != 0) return;
        for (Dealer d : dealers.values()) for (var e : d.initialStock.entrySet()) {
            Commodity c = commodities.get(e.getKey());
            int have = stock(d, c.id()), want = e.getValue() - have;
            if (want < e.getValue() / 2 || !stash(d).contents.canAdd(Drug.lot(c.def(),want,d.faction))) continue;
            long cost = Math.round(c.reference() * 0.5) * want;
            if (city.ledger.balance(d.account()) < cost) continue;
            if (!city.ledger.transfer(d.account(), "ext:market", cost, "import of " + want + " " + c.name(), city.ledger.newEvent())) continue;
            stash(d).contents.add(Drug.lot(c.def(),want,d.faction));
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
        for (Dealer d : dealers.values()) ds.put(d.key, List.of(d.revealed, d.discovered, d.knownX, d.knownZ,d.bargainUntil,d.tokens,d.accepted,d.discount,d.acceptedUnits));
        m.put("dealers", ds);
        List<Object> qs = new ArrayList<>(); for (Quote q : quotes.values()) qs.add(List.of(q.id, q.dealer, q.commodity, q.ask, q.bid, q.index, q.made, q.expires));
        m.put("quotes", qs);
        List<Object> es = new ArrayList<>(); for (Event e : events) es.add(List.of(e.id, e.type, e.dealer, e.commodity, e.from == null ? "" : e.from, e.units, e.start, e.end, e.factor, e.notified));
        m.put("events", es);
        m.put("basisCarried", new LinkedHashMap<>(basisCarried)); m.put("basisStored", new LinkedHashMap<>(basisStored));
        m.put("upgraded", upgraded); m.put("index", refreshIndex); m.put("seq", seq);
        m.put("requests", new ArrayList<>(requests)); m.put("counted", new ArrayList<>(counted));
        m.put("milestones", new ArrayList<>(milestones)); m.put("messageIds", new ArrayList<>(messageIds)); m.put("messages", new ArrayList<>(messages));
        m.put("orders",orders);
        List<Object> hs = new ArrayList<>(); for (Haggle h : talks.values()) hs.add(h.save()); m.put("haggling", hs); m.put("cool", new LinkedHashMap<>(cool)); m.put("argued", new LinkedHashMap<>(argued)); m.put("promised", new LinkedHashMap<>(promised));
        m.put("stats", List.of(purchases, sales, unitsBought, unitsSold, expenditure, revenue, realizedProfit, unitsLost, lossBasis));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        if (!m.containsKey("dealers")) return;
        ((Map<String, Object>) m.get("dealers")).forEach((k, v) -> { Dealer d = dealers.get(k); if (d == null) return; List<Object> l = (List<Object>) v; d.revealed = (Boolean) l.get(0); d.discovered = (Boolean) l.get(1); d.knownX = ((Number) l.get(2)).floatValue(); d.knownZ = ((Number) l.get(3)).floatValue();
            d.bargainUntil=0; d.tokens=0; d.accepted=""; d.discount=0; d.acceptedUnits=0;
            if(l.size()>=9) {
                d.bargainUntil=d(l.get(4)); d.tokens=(int)n(l.get(5)); d.accepted=(String)l.get(6);
                d.discount=(int)n(l.get(7)); d.acceptedUnits=(int)n(l.get(8));
            } });
        quotes.clear(); for (Object o : (List<Object>) m.getOrDefault("quotes", List.of())) { List<Object> l = (List<Object>) o; Quote q = new Quote(n(l.get(0)), (String) l.get(1), (String) l.get(2), d(l.get(3)), d(l.get(4)), (int) n(l.get(5)), d(l.get(6)), d(l.get(7))); quotes.put(q.id, q); }
        events.clear(); for (Object o : (List<Object>) m.getOrDefault("events", List.of())) { List<Object> l = (List<Object>) o; String from = (String) l.get(4); Event e = new Event(n(l.get(0)), (String) l.get(1), (String) l.get(2), (String) l.get(3), from.isEmpty() ? null : from, (int) n(l.get(5)), d(l.get(6)), d(l.get(7)), d(l.get(8))); e.notified = (Boolean) l.get(9); events.add(e); }
        basisCarried.clear(); ((Map<String, Object>) m.getOrDefault("basisCarried", Map.of())).forEach((k, v) -> basisCarried.put(k, d(v)));
        basisStored.clear(); ((Map<String, Object>) m.getOrDefault("basisStored", Map.of())).forEach((k, v) -> basisStored.put(k, d(v)));
        upgraded = (Boolean) m.getOrDefault("upgraded", false); refreshIndex = (int) n(m.getOrDefault("index", -1)); seq = n(m.getOrDefault("seq", 1));
        requests.clear(); for (Object o : (List<Object>) m.getOrDefault("requests", List.of())) requests.add(n(o));
        counted.clear(); for (Object o : (List<Object>) m.getOrDefault("counted", List.of())) counted.add(n(o));
        milestones.clear(); for (Object o : (List<Object>) m.getOrDefault("milestones", List.of())) milestones.add(String.valueOf(o));
        messageIds.clear(); for (Object o : (List<Object>) m.getOrDefault("messageIds", List.of())) messageIds.add(String.valueOf(o));
        messages.clear(); for (Object o : (List<Object>) m.getOrDefault("messages", List.of())) messages.add(String.valueOf(o));
        talks.clear(); cool.clear(); argued.clear(); promised.clear();
        ((Map<String, Object>) m.getOrDefault("cool", Map.of())).forEach((k, v) -> cool.put(k, d(v))); ((Map<String, Object>) m.getOrDefault("argued", Map.of())).forEach((k, v) -> argued.put(k, (int) n(v))); ((Map<String, Object>) m.getOrDefault("promised", Map.of())).forEach((k, v) -> promised.put(k, (int) n(v)));
        for (Object o : (List<Object>) m.getOrDefault("haggling", List.of())) { Map<String, Object> x = (Map<String, Object>) o; Dealer dl = dealers.get((String) x.get("dealer")); if (dl == null) continue; Haggle h = new Haggle(this, dl, x); talks.put(deal(dl, h.parts.getFirst().commodity, h.buying), h); }
        List<Object> s = (List<Object>) m.getOrDefault("stats", List.of(0, 0, 0, 0, 0, 0, 0, 0, 0));
        orders=n(m.getOrDefault("orders",0)); purchases = n(s.get(0)); sales = n(s.get(1)); unitsBought = n(s.get(2)); unitsSold = n(s.get(3)); expenditure = n(s.get(4)); revenue = n(s.get(5)); realizedProfit = n(s.get(6)); unitsLost = n(s.get(7)); lossBasis = n(s.get(8));
    }
    static long n(Object o) { return ((Number) o).longValue(); }
    static double d(Object o) { return ((Number) o).doubleValue(); }
}
