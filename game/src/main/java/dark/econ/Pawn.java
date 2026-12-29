package dark.econ;

import dark.City;
import dark.item.CityItems;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.item.Inventory;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;

/**
 * Appraisal and used goods at the store counter: the store buys supported goods the player lawfully owns and
 * sells them on from a finite used shelf.
 * <ul>
 * <li>Condition is 0-100 from the item's actual wear; an item with no wear simulation is 100 (wear is never invented).</li>
 * <li>Offer = R(reference x condition/100 x 60/100); resale base = R(reference x condition/100 x 85/100); at least $1 for
 * an eligible item in any condition above zero. Condition zero, firearms, ammunition and explosives, contraband, quest
 * items, natural finds and anything stolen or someone else's get no offer.</li>
 * <li>A quote is a snapshot: the same figure until it is used, the item changes hands, or an hour passes. It is not rerolled
 * by asking again.</li>
 * <li>Buying from a resident is acquisition of used stock: not wages, not taxed. Selling it on is lawful retail with 3% tax.
 * The store pays from its own till account and must have the money; the payout goes to Pocket Cash or Checking as chosen,
 * and must fit there. Nothing is bought back on a promise, and nothing is taken from storage the player cannot reach.</li>
 * </ul>
 */
public final class Pawn {
    public static final double OFFER = 0.60, RESALE = 0.85, QUOTE_MINUTES = 60;
    public static final int SHELF = 24;
    public record Quote(ItemStack stack, int amount, int condition, long offer, long resale, double expires) {}
    /** A used item on the shelf: what it is, how many, its condition and its resale price. */
    public static final class Used { public final String item; public int amount; public final int condition; public final long price;
        /** Simon: whose it was and who brought it, 0 when it's legit. The shop doesn't say. Neither should you. */
        public long from, by;
        Used(String item, int amount, int condition, long price) { this.item = item; this.amount = amount; this.condition = condition; this.price = price; } }

    private final Rpg g;
    private final City city;
    public final String store;
    public final List<Used> shelf = new ArrayList<>();
    private final Map<ItemStack, Quote> quotes = new IdentityHashMap<>();
    public long bought, sold, paidOut, takenIn;

    public Pawn(Rpg g, City city, String store) { this.g = g; this.city = city; this.store = store; }

    String account() { var s = city.stores.get(store); return s == null ? "biz:store" : s.account; }

    /** 0-100 from actual wear; 100 where the item has none. */
    public static int condition(ItemStack s) { return Math.max(0, Math.min(100, (int) Math.round(100 * (1 - Math.max(0, Math.min(1, s.wear)))))); }
    public static long round(double v) { return Math.round(v); }
    public static long offerFor(int reference, int condition) { if (condition <= 0 || reference <= 0) return 0; return Math.max(1, round(reference * condition / 100.0 * OFFER)); }
    public static long resaleFor(int reference, int condition) { if (condition <= 0 || reference <= 0) return 0; return Math.max(1, round(reference * condition / 100.0 * RESALE)); }

    /** Why the store will not make an offer for this, or null. */
    public String ineligible(ItemStack s) {
        if (s == null || s.amount <= 0) return "Nothing to appraise.";
        ItemDef d = s.def;
        if (CityItems.firearm(d)) return "Firearms go through the gun counter.";
        if (d == CityItems.GRENADE || d == CityItems.STICKY_BOMB || CityItems.AMMO.contains(d.id)) return "The store won't deal in that.";
        if (city.market.commodities.containsKey(d.id)) return "The store won't touch that.";
        if (d.questItem || d.natural) return "Not something the store buys.";
        if (s.stolen || s.owner != 0 && s.owner != city.me) return "The store won't buy what isn't yours.";
        if (s.inner != null && !s.inner.isEmpty()) return "Empty it first.";
        if (d.value <= 0) return "It isn't worth anything to the store.";
        if (condition(s) <= 0) return "It's too worn to sell.";
        return null;
    }
    /** What the player carries that the store would look at (eligible or not, so the refusals can be read). */
    public List<ItemStack> carried() {
        List<ItemStack> l = new ArrayList<>();
        for (Inventory inv : g.player.grids()) for (int i = 0; i < inv.size(); i++) if (inv.get(i) != null) l.add(inv.get(i));
        return l;
    }
    /** The quote for a carried stack: the snapshot if one stands, a new one otherwise; null when ineligible. */
    public Quote quote(ItemStack s) {
        if (ineligible(s) != null) { quotes.remove(s); return null; }
        Quote q = quotes.get(s);
        if (q != null && q.amount == s.amount && g.state.minutes < q.expires) return q;
        int c = condition(s);
        q = new Quote(s, s.amount, c, offerFor(s.def.value, c) * s.amount, resaleFor(s.def.value, c), g.state.minutes + QUOTE_MINUTES);
        quotes.put(s, q);
        return q;
    }

    /** Sells a carried stack to the store at its standing quote, paid to the chosen account. Null on success, else why not. */
    public String sell(ItemStack s, Money.Route route) {
        if (!city.staffed(city.stores.get(store))) return "Nobody is serving.";
        String why = ineligible(s);
        if (why != null) return why;
        Quote q = quote(s);
        Inventory from = null; int at = -1;
        for (Inventory inv : g.player.grids()) for (int i = 0; i < inv.size(); i++) if (inv.get(i) == s) { from = inv; at = i; }
        if (from == null) return "You no longer have it.";
        if (shelfCount() + 1 > SHELF && find(s.def.id, q.condition) == null) return "The store has no room for more used stock.";
        long have = city.ledger.balance(account());
        if (have < q.offer) return "The store can't afford it right now ($" + have + " in the till).";
        long room = city.money.room(city.me, route);
        if (room < q.offer) return route == Money.Route.POCKET ? "You can't carry another $" + q.offer + "." : "You have no Checking account to pay it into.";
        String what = (s.amount > 1 ? s.amount + " " : "") + s.def.name;
        var out = city.money.pay(account(), city.me, q.offer, route, "sold " + what + " to the store", city.ledger.newEvent(), false);
        if (!out.ok()) return out.message();
        from.set(at, null);
        // the shelf keeps counted stock, not items: the unit leaves the item ledger here and is minted again if bought
        g.state.burn(s.def, s.amount);
        Used u = find(s.def.id, q.condition);
        if (u == null) shelf.add(new Used(s.def.id, s.amount, q.condition, q.resale)); else u.amount += s.amount;
        quotes.remove(s);
        bought++; paidOut += q.offer;
        g.state.commit("PawnAcquired", city.me, 0, DevCity.CITY, 0, what + " (condition " + q.condition + ") for $" + q.offer);
        return null;
    }
    /**
     * Simon: a resident with something to sell. Hoodie, this is the hole you asked for. Straight clerks send the hot stuff packing
     * four times in five, bent ones once in five. Paid from the till into whoever's account, null when it's done; he takes it out of his own coat.
     */
    public String consign(rpg.ai.Npc who, ItemStack s, String payTo) {
        var shop = city.stores.get(store); if (shop == null) return "No shop."; ItemDef d = s.def;
        if (CityItems.firearm(d) || d == CityItems.GRENADE || d == CityItems.STICKY_BOMB || CityItems.AMMO.contains(d.id) || city.market.commodities.containsKey(d.id) || d.questItem || d.natural || d.value <= 0 || s.inner != null && !s.inner.isEmpty() || condition(s) <= 0) return "Not something the store buys.";
        if (s.stolen) { var t = dark.social.Temperament.of(g.actor(shop.clerk) instanceof rpg.ai.Npc c ? c : null); boolean straight = t == dark.social.Temperament.DUTIFUL || t.objective == dark.social.Temperament.Objective.REPORT || t.objective == dark.social.Temperament.Objective.DEFEND; if (g.roll(who.id * 113 + d.id.hashCode(), g.state.day()) < (straight ? dark.events.Housebreak.STRAIGHT : dark.events.Housebreak.BENT)) return "Not without a receipt."; }
        if (shelf.size() >= SHELF) return "The store has no room for more used stock.";
        int c = condition(s); long pay = offerFor(d.value, c) * s.amount; if (city.ledger.balance(account()) < pay || !city.ledger.transfer(account(), payTo, pay, "used " + d.name + " over the counter", city.ledger.newEvent())) return "The store can't afford it right now.";
        g.state.burn(d, s.amount); Used u = new Used(d.id, s.amount, c, resaleFor(d.value, c)); if (s.stolen) { u.from = s.owner; u.by = who.id; } shelf.add(u); bought++; paidOut += pay;
        g.state.commit("PawnAcquired", who.id, 0, DevCity.CITY, 0, d.name + " (condition " + c + ") for $" + pay); return null;
    }
    /** Buys one used item off the shelf: the resale price plus 3% sales tax, the usual way to pay. */
    public String buy(Used u) {
        if (!city.staffed(city.stores.get(store))) return "Nobody is serving.";
        if (u == null || u.amount <= 0 || !shelf.contains(u)) return "That's gone.";
        ItemDef d = Items.find(u.item);
        if (d == null) return "That's gone.";
        ItemStack it = new ItemStack(d, 1, city.me, false, 0);
        it.wear = 1 - u.condition / 100f;
        if (!g.player.canStoreAll(List.of(it))) return "You have no room for it.";
        var out = city.money.retail(city.me, account(), u.price, "used " + d.name, city.ledger.newEvent());
        if (!out.ok()) return out.message();
        if (out.account().equals(Money.pocket(city.me))) city.stores.get(store).depositCash(u.price);
        g.grant(g.player, it);
        if (--u.amount <= 0) shelf.remove(u);
        sold++; takenIn += u.price;
        g.state.commit("PawnSold", city.me, 0, DevCity.CITY, 0, "used " + d.name + " $" + u.price);
        return null;
    }
    int shelfCount() { int n = 0; for (Used u : shelf) n += 1; return n; }
    Used find(String item, int condition) { for (Used u : shelf) if (u.from == 0 && u.item.equals(item) && u.condition == condition) return u; return null; }
    public static String name(Used u) { ItemDef d = Items.find(u.item); return d == null ? u.item : d.name; }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> l = new ArrayList<>(); for (Used u : shelf) l.add(List.of(u.item, u.amount, u.condition, u.price, u.from, u.by));
        m.put("shelf", l);
        m.put("counts", List.of(bought, sold, paidOut, takenIn));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        shelf.clear(); quotes.clear();
        for (Object o : (List<Object>) m.getOrDefault("shelf", List.of())) { List<Object> l = (List<Object>) o; Used u = new Used(String.valueOf(l.get(0)), ((Number) l.get(1)).intValue(), ((Number) l.get(2)).intValue(), ((Number) l.get(3)).longValue()); u.from = ((Number) l.get(4)).longValue(); u.by = ((Number) l.get(5)).longValue(); shelf.add(u); }
        List<Object> c = (List<Object>) m.getOrDefault("counts", List.of(0, 0, 0, 0));
        bought = ((Number) c.get(0)).longValue(); sold = ((Number) c.get(1)).longValue(); paidOut = ((Number) c.get(2)).longValue(); takenIn = ((Number) c.get(3)).longValue();
    }
}
