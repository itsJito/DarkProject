package dark.life;

import dark.City;
import dark.Data;
import dark.econ.Money;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Appearance;

/**
 * The resident's clothes and appearance services. Every garment owned is one instance with a stable id,
 * a slot and its colour, held in one wardrobe collection or worn - never both, never copied. Changing clothes happens at
 * an authorised wardrobe (a home the resident can enter) or a store's fitting room and is free; saved outfits are lists of
 * owned garment ids (ten slots), flagged incomplete if a garment is gone. The clothing store sells real, finite stock;
 * the salon and the tattoo counter take payment and a unit of supply before they change anything. Everything goes through
 * the one appearance pipeline the creator uses (rpg.actor.Appearance), so the figure is the same everywhere and after reload.
 */
public final class Wardrobe {
    /** The equipment slots a figure is dressed by; "outer" is worn over the top (a jacket, or a ballistic vest). */
    public static final String[] SLOTS = {"top", "outer", "legs", "shoes", "hat", "mask", "eyes", "neck", "socks", "ears", "wrist", "torso", "watch"};
    public static final String[] TATTOO_IDS = {"rose", "anchor", "dragon", "tribal"};

    /** One owned garment: what it is, where it is now, how it was come by. */
    public static final class Garment {
        public final long id; public final String sku, name, slot; public final int index, color;
        public String provenance; public boolean worn;
        /** A ballistic vest's condition, 0-100 (armour is an item; what it stops wears it, and it keeps that wear). */
        public float condition = 100;
        /** Whether this garment is body armour (it protects the trunk while it has condition left). */
        public boolean armour() { return slot.equals("outer") && index == Appearance.OUTER_VEST && !sku.equals("works_vest"); }
        Garment(long id, String sku, String name, String slot, int index, int color, String provenance) { this.id = id; this.sku = sku; this.name = name; this.slot = slot; this.index = index; this.color = color; this.provenance = provenance; }
    }
    /** A stand-in garment for a free preview of a shelf line (never owned, never saved). */
    public static Garment preview(Stock s) { return new Garment(0, s.sku, s.name, s.slot, s.index, s.color, "preview"); }
    /** A saved look: its name and the garment worn in each slot (0: nothing there). */
    public static final class Outfit {
        public String name; public final Map<String, Long> slots = new LinkedHashMap<>();
        public Outfit(String name) { this.name = name; }
    }
    /** How somebody who saw it would put it: the colour (and a swatch of it), what it is, what it looks like from over there, the state of it, and whether it comes in twos. */
    public record Look(String color, int swatch, String type, String seen, String mark, boolean pair) {
        /** "a scuffed brown leather biker jacket", or "a brown leather jacket" off somebody who wasn't sure. */
        public String words(boolean sure, boolean mark) {
            String w = (sure && mark && !this.mark.isEmpty() ? this.mark + " " : "") + color + " " + (sure ? type : seen);
            return pair ? w : ("aeiou".indexOf(w.charAt(0)) >= 0 ? "an " : "a ") + w;
        }
    }
    /** What a garment looked like, by what it's sold as or what it was handed out as. Null: nobody could tell you. */
    public Look lookOf(String sku) { Look l = issuedLooks.get(sku); if (l != null) return l; Stock s = shop.get(sku); return s == null || s.line == null ? null : looks.get(s.line.id()); }
    public final Map<Integer, Look> looks = new LinkedHashMap<>();
    private final Map<String, Look> issuedLooks = new LinkedHashMap<>();
    private static Look look(Map<String, Object> d) { return new Look(Data.str(d, "color", "dark"), Integer.parseInt(Data.str(d, "swatch", "888888"), 16), Data.str(d, "type", "clothes"), Data.str(d, "seen", "clothes"), Data.str(d, "mark", ""), Data.bool(d, "pair", false)); }
    /** One garment in the catalog: its id for life, what it's called, where it sits in the market, the sticker. */
    public record Line(int id, String name, String tier, long price, String brand, String sub) {
        public String code() { return String.format("CL-%05d", id); }
        /** The dear shiny stuff: one on the shelf, not five. */
        public boolean fine() { return tier.equals("T3") && id >= 70000 && id < 90000; }
    }
    /** Paid for and on the van. sku "" is the salon's supplies. */
    public record Delivery(String sku, int qty, long cost, double due) {}
    /** A garment line on the clothing store's shelf. */
    public static final class Stock {
        public final String sku, name, slot; public final int index, color; public final long price; public int qty; public Line line;
        Stock(String sku, String name, String slot, int index, int color, long price, int qty) { this.sku = sku; this.name = name; this.slot = slot; this.index = index; this.color = color; this.price = price; this.qty = qty; }
    }

    private final Rpg g;
    private final City city;
    public final List<Garment> garments = new ArrayList<>();
    public final List<Outfit> outfits = new ArrayList<>();
    public final Map<String, Stock> shop = new LinkedHashMap<>();
    public int salonSupply;
    /** Everything there is to wear by id, whether or not anybody's drawn it yet. */
    public final Map<Integer, Line> catalog = new LinkedHashMap<>();
    public final List<Delivery> orders = new ArrayList<>();
    private int below = 3, upTo = 5, scarce = 1, salonTo = 12;
    private long salonUnit = 6;
    private double margin = .28;
    private static Map<String, Object> clothing() {
        try (var in = Wardrobe.class.getResourceAsStream("/data/clothing.json")) {
            if (in == null) throw new IllegalStateException("data/clothing.json is missing");
            return astratto.util.Json.parseObject(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException e) { throw new IllegalStateException("data/clothing.json: " + e.getMessage(), e); }
    }
    private int most(Stock s) { return s.line != null && s.line.fine() ? scarce : upTo; }
    /** What the shop pays for one. */
    public long wholesale(Stock s) { return Math.max(1, Math.round(s.price * (1 - margin))); }

    /** Whatever's running low gets ordered, cheapest first, as long as the till covers it. Nothing turns up unpaid. */
    public int restock(double now) {
        int placed = 0;
        if (salonSupply + coming("") <= salonTo / 3 && order("", salonTo - salonSupply - coming(""), salonUnit, "salon supplies", now)) placed++;
        List<Stock> low = new ArrayList<>();
        for (Stock s : shop.values()) if (s.qty + coming(s.sku) < Math.min(below, most(s))) low.add(s);
        low.sort(java.util.Comparator.comparingLong(s -> s.price));
        for (Stock s : low) if (order(s.sku, most(s) - s.qty - coming(s.sku), wholesale(s), s.name, now)) placed++;
        return placed;
    }
    private int coming(String sku) { int n = 0; for (Delivery d : orders) if (d.sku.equals(sku)) n += d.qty; return n; }
    private boolean order(String sku, int n, long each, String what, double now) {
        // can't run to the lot: get what it can
        // and the wages come first
        n = (int) Math.min(n, (city.ledger.balance(salonAccount) - PAYROLL) / each);
        if (n <= 0) return false;
        long cost = each * n;
        if (!city.ledger.transfer(salonAccount, "biz:supplier", cost, "import order: " + n + " " + what, city.ledger.newEvent())) return false;
        if (!city.ledger.transfer("biz:supplier", "ext:imports", Math.round(cost * dark.econ.Stores.IMPORT_SHARE), "outside supplier: " + n + " " + what, city.ledger.newEvent())) {
            city.ledger.transfer("biz:supplier", salonAccount, cost, "order refunded", city.ledger.newEvent());
            return false;
        }
        orders.add(new Delivery(sku, n, cost, now + dark.econ.Stores.DELIVERY_MINUTES));
        return true;
    }
    /** What's due goes on the shelf. */
    public void deliver(double now) {
        for (Delivery d : List.copyOf(orders)) {
            if (d.due > now) continue;
            orders.remove(d);
            Stock s = shop.get(d.sku);
            if (d.sku.isEmpty()) salonSupply += d.qty; else if (s != null) s.qty += d.qty;
            g.state.commit("ImportDelivered", 0, 0, dark.world.DevCity.CITY, 0, d.qty + " " + (s == null ? "salon supplies" : s.name) + " to the clothing store ($" + d.cost + ")");
        }
    }
    public final String salonAccount;
    /** Three days of the stylist. Not to be spent on trousers. */
    private static final long PAYROLL = 500;
    public static final int OUTFIT_SLOTS = 10;
    private long nextId = 1;

    public Wardrobe(Rpg g, City city) {
        this.g = g; this.city = city;
        salonAccount = Data.str(Data.obj("salon"), "account", "biz:clothing");
    }

    /** The clothing store's stock. A new resident owns no clothes: they start in the base underwear. */
    public void init() {
        shop.clear();
        catalog.clear(); orders.clear(); looks.clear(); issuedLooks.clear();
        Map<String, Object> cl = clothing();
        for (Map<String, Object> d : Data.list(cl, "catalog")) {
            Line l = new Line((int) Data.lng(d, "id", 0), Data.str(d, "name", "?"), Data.str(d, "tier", "T1"), Data.lng(d, "price", 0), Data.str(d, "brand", "BR-000"), Data.str(d, "sub", "Base"));
            catalog.put(l.id, l);
            if (Data.obj(d, "look").isEmpty()) throw new IllegalStateException(l.code() + " has no look: nobody could describe it");
            looks.put(l.id, look(Data.obj(d, "look")));
        }
        for (Map<String, Object> d : Data.list(cl, "issued")) issuedLooks.put(Data.str(d, "sku", ""), look(d));
        below = (int) Data.lng(cl, "restockBelow", 3); upTo = (int) Data.lng(cl, "restockTo", 5); scarce = (int) Data.lng(cl, "scarceTo", 1);
        margin = Data.num(cl, "margin", .28); salonTo = (int) Data.lng(cl, "salonTo", 12); salonUnit = Data.lng(cl, "salonUnit", 6);
        for (Map<String, Object> d : Data.list(Data.root(), "garments")) {
            Line l = catalog.get((int) Data.lng(d, "id", 0));
            if (l == null) throw new IllegalStateException(Data.str(d, "sku", "?") + " isn't in the clothing catalog");
            Stock st = new Stock(Data.str(d, "sku", "?"), l.name, Data.str(d, "slot", "top"), (int) Data.lng(d, "index", 0), (int) Data.lng(d, "color", 0), l.price, 0);
            st.line = l; st.qty = Math.min((int) Data.lng(d, "qty", 5), most(st));
            shop.put(st.sku, st);
        }
        // the rest of the catalog. Leslie drew up all of it, the shop only ever had a third of it on the rails
        for (var a : rpg.actor.Apparel.all()) {
            if (a.issued() || shop.containsKey(a.sku())) continue;
            Line l = catalog.get(a.id());
            if (l == null) throw new IllegalStateException(a.code() + " isn't in the clothing catalog");
            Stock st = new Stock(a.sku(), l.name, a.slot(), a.index(), a.color(), l.price, 0);
            st.line = l; st.qty = most(st);
            shop.put(st.sku, st);
        }
        salonSupply = (int) Data.lng(Data.obj("salon"), "supply", 12);
        for (Map<String, Object> d : Data.list(Data.root(), "issuedGarments"))
            issuedDefs.put(Data.str(d, "sku", "?"), new Stock(Data.str(d, "sku", "?"), Data.str(d, "name", "?"), Data.str(d, "slot", "top"), (int) Data.lng(d, "index", 0), (int) Data.lng(d, "color", 0), 0, 0));
        // worth what it sells for, so the pawn shop isn't giving a tenner for a waistcoat
        for (Stock st : shop.values()) dark.item.CityItems.garment(st.sku, st.name, rgb(st.sku, st.color)).value = (int) st.price;
        for (Stock st : issuedDefs.values()) dark.item.CityItems.garment(st.sku, st.name, Appearance.color(st.color));
        rpg.objects.Corpse.clothes = new rpg.objects.Corpse.Clothes() {
            @Override public List<String> worn(Rpg gg, rpg.ai.Npc n) { Map<String, Garment> on = people.get(n.id); return on == null ? List.of() : new ArrayList<>(on.keySet()); }
            @Override public rpg.item.ItemStack take(Rpg gg, rpg.ai.Npc n, String slot) {
                Map<String, Garment> on = people.get(n.id);
                Garment gm = on == null ? null : on.remove(slot);
                if (gm == null) return null;
                project(n.look, on);
                return carried(gm);
            }
        };
        apply();
    }

    // ------------------------------------------------------------------ garments carried as items
    /** A garment as a carried item: its catalog line, with its own colour and shape on the stack. */
    public rpg.item.ItemStack carried(Garment gm) {
        rpg.item.ItemStack s = new rpg.item.ItemStack(dark.item.CityItems.garment(gm.sku, gm.name, Appearance.color(gm.color)), 1);
        s.mods = new java.util.TreeMap<>(Map.of("index", String.valueOf(gm.index), "color", String.valueOf(gm.color), "slot", gm.slot));
        if (gm.armour()) s.mods.put("condition", String.valueOf(Math.round(gm.condition)));
        g.state.mint(s.def, 1);
        return s;
    }
    /**
     * Puts away every garment carried in the pack (at a wardrobe the resident may use): each joins the collection as one
     * owned instance, ready to wear. Returns how many were put away.
     */
    public int putAway() {
        int n = 0;
        for (var grid : g.player.grids())
            for (int i = 0; i < grid.size(); i++) {
                rpg.item.ItemStack s = grid.get(i);
                String sku = s == null ? null : dark.item.CityItems.garmentSku(s.def);
                if (sku == null) continue;
                Stock st = shop.containsKey(sku) ? shop.get(sku) : issuedDefs.get(sku);
                String slot = s.mods != null && s.mods.containsKey("slot") ? s.mods.get("slot") : st == null ? "top" : st.slot;
                int index = s.mods != null && s.mods.containsKey("index") ? Integer.parseInt(s.mods.get("index")) : st == null ? 0 : st.index;
                int color = s.mods != null && s.mods.containsKey("color") ? Integer.parseInt(s.mods.get("color")) : st == null ? 0 : st.color;
                float cond = s.mods != null && s.mods.containsKey("condition") ? Float.parseFloat(s.mods.get("condition")) : 100;
                for (int k = 0; k < s.amount; k++) add(sku, s.def.name, slot, index, color, s.stolen ? "stolen" : "carried").condition = cond;
                grid.set(i, null);
                g.state.burn(s.def, s.amount);
                n += s.amount;
            }
        if (n > 0) g.state.commit("GarmentsPutAway", city.me, 0, dark.world.DevCity.CITY, 0, n + " garment(s)");
        return n;
    }
    /** Garments that are never sold: role uniforms, issued and recalled with the role (real equipped items). */
    public final Map<String, Stock> issuedDefs = new LinkedHashMap<>();
    /** What was worn in each slot a uniform took over (put back on when the uniform is returned). */
    final Map<String, Long> underUniform = new LinkedHashMap<>();

    public Garment add(String sku, String name, String slot, int index, int color, String provenance) {
        Garment gm = new Garment(nextId++, sku, name, slot, index, color, provenance);
        garments.add(gm);
        return gm;
    }
    public Garment byId(long id) { for (Garment gm : garments) if (gm.id == id) return gm; return null; }
    public Garment worn(String slot) { for (Garment gm : garments) if (gm.worn && gm.slot.equals(slot)) return gm; return null; }
    public List<Garment> forSlot(String slot) { List<Garment> l = new ArrayList<>(); for (Garment gm : garments) if (gm.slot.equals(slot)) l.add(gm); return l; }
    public boolean wearingTaken() {
        for (Garment gm : garments) if (gm.worn && gm.provenance.startsWith("taken:")) return true;
        return false;
    }

    /** Move the entire look together, retaining wear on body armour and leaving personal clothes at home. */
    public boolean takeOutfit(rpg.ai.Npc n) {
        var on = people.get(n.id);
        if (on == null || on.isEmpty()) return false;
        for (Garment gm : garments) gm.worn = false;
        for (Garment old : on.values()) {
            Garment gm = add(old.sku, old.name, old.slot, old.index, old.color, "taken:" + n.id);
            gm.condition = old.condition;
            gm.worn = true;
        }
        on.clear();
        project(n.look, on);
        apply();
        return true;
    }
    public boolean owns(String sku) { for (Garment gm : garments) if (gm.sku.equals(sku)) return true; return false; }

    private static java.util.Set<String> old;
    /** The catalog's drawing of it. The first fifty-odd and the uniforms were painted by hand long before, and stay that way. */
    private static rpg.actor.Apparel.Style style(String sku) {
        if (old == null) { var o = new java.util.HashSet<String>(); for (String group : List.of("garments", "issuedGarments")) for (Map<String, Object> d : Data.list(Data.root(), group)) o.add(Data.str(d, "sku", "")); old = o; }
        return old.contains(sku) ? null : rpg.actor.Apparel.named(sku);
    }
    public static int rgb(String sku, int color) { var s = style(sku); return s == null ? Appearance.color(color) : s.rgb(); }
    /** Why it won't go on over what's already on. Null: it will. */
    public String clash(String sku, String slot) {
        var s = style(sku);
        boolean dress = s != null && s.dress(), goalie = s != null && s.cut() == rpg.actor.Apparel.Cut.GOALIE;
        if (dress && worn("legs") != null) return "Take off the trousers first";
        if (slot.equals("legs") && worn("top") != null && style(worn("top").sku) instanceof rpg.actor.Apparel.Style on && on.dress()) return "Take off the dress first";
        if (goalie && (worn("hat") != null || worn("eyes") != null)) return "Take off the hat and glasses first";
        if ((slot.equals("hat") || slot.equals("eyes")) && worn("mask") != null && style(worn("mask").sku) instanceof rpg.actor.Apparel.Style on && on.cut() == rpg.actor.Apparel.Cut.GOALIE) return "Take off the mask first";
        return null;
    }

    /** Puts a garment on (the one in its slot comes off into the collection) and applies the look. */
    public void wear(Garment gm) {
        if (gm == null || clash(gm.sku, gm.slot) != null) return;
        Garment was = worn(gm.slot);
        if (was != null) was.worn = false;
        gm.worn = true;
        apply();
    }
    /** Takes off what is worn in a slot (an empty top, bottom or footwear slot shows the base body in its underwear). */
    public boolean remove(String slot) {
        Garment was = worn(slot);
        if (was == null) return false;
        was.worn = false; apply();
        return true;
    }
    /** The look from what is worn: the one appearance record the figure is drawn from ('s resolver). */
    public void apply() {
        Map<String, Garment> on = new LinkedHashMap<>();
        for (String slot : SLOTS) { Garment gm = worn(slot); if (gm != null) on.put(slot, gm); }
        project(g.player.look, on);
    }
    /**
     * The appearance resolver every humanoid shares (player and residents, both cameras, previews and reloads): the body
     * and grooming stay as they are; each clothing slot shows its equipped garment, or - empty - the base body (bare skin and
     * underwear; no hat, glasses or chain). Nothing else may dress a figure.
     */
    public static void project(Appearance a, Map<String, Garment> on) {
        Garment t = on.get("top"), l = on.get("legs"), s = on.get("shoes");
        a.bare = 0;
        if (t != null) { a.top = t.index; a.topColor = t.color; } else { a.top = 0; a.bare |= Appearance.BARE_TOP; }
        if (l != null) { a.bottom = l.index; a.bottomColor = l.color; } else { a.bottom = 0; a.bare |= Appearance.BARE_LEGS; }
        if (s != null) { a.shoes = s.index; a.shoesColor = s.color; } else { a.shoes = 8; a.bare |= Appearance.BARE_FEET; }
        Garment o = on.get("outer");
        if (o != null) { a.outer = Math.max(Appearance.OUTER_JACKET, o.index); a.outerColor = o.color; } else a.outer = 0;
        a.hat = on.get("hat") == null ? 0 : Math.max(Appearance.HAT_CAP, on.get("hat").index); a.glasses = on.get("eyes") != null ? 1 : 0; a.neck = on.get("neck") != null ? 1 : 0;
        Garment m = on.get("mask");
        if (m != null) { a.mask = Math.max(Appearance.MASK_BALACLAVA, m.index); a.maskColor = m.color; } else a.mask = 0;
        List<rpg.actor.Apparel.Style> fit = new ArrayList<>();
        boolean dress = t != null && style(t.sku) instanceof rpg.actor.Apparel.Style d && d.dress(), goalie = m != null && style(m.sku) instanceof rpg.actor.Apparel.Style k && k.cut() == rpg.actor.Apparel.Cut.GOALIE;
        if (dress) { a.bottom = 0; a.bare |= Appearance.BARE_LEGS; }
        if (goalie) a.hat = a.glasses = 0;
        for (Garment gm : on.values()) {
            var st = style(gm.sku);
            if (st != null && !(dress && gm.slot.equals("legs")) && !(goalie && (gm.slot.equals("hat") || gm.slot.equals("eyes")))) fit.add(st);
        }
        a.apparel = rpg.actor.Apparel.Fit.of(fit);
        a.clamp();
    }

    // ------------------------------------------------------------------ armour (the vest worn, player or resident)
    /** The body armour someone is wearing (null: none). */
    public Garment armour(rpg.actor.Actor a) {
        Garment gm = a == g.player ? worn("outer") : people.getOrDefault(a.id, Map.of()).get("outer");
        return gm != null && gm.armour() ? gm : null;
    }

    // ------------------------------------------------------------------ residents' equipment (the same contract)
    /** Each resident's equipped garments: slot -> garment instance (their own; never shared with the player's). */
    public final Map<Long, Map<String, Garment>> people = new LinkedHashMap<>();
    private long nextPersonGarment = 1_000_000;
    /** Dresses a resident from catalog lines (sku per slot; a missing slot stays empty) and projects their look. */
    public void dress(rpg.ai.Npc n, Map<String, String> skus) {
        Map<String, Garment> on = new LinkedHashMap<>();
        for (var e : skus.entrySet()) {
            String sku = e.getValue(); float cond = 100;
            int at = sku.indexOf('@');
            if (at > 0) { cond = Float.parseFloat(sku.substring(at + 1)); sku = sku.substring(0, at); }
            Stock s = shop.containsKey(sku) ? shop.get(sku) : issuedDefs.get(sku);
            if (s == null || !s.slot.equals(e.getKey())) continue;
            Garment gm = new Garment(nextPersonGarment++, s.sku, s.name, s.slot, s.index, s.color, "resident");
            gm.condition = cond;
            gm.worn = true;
            on.put(s.slot, gm);
        }
        people.put(n.id, on);
        project(n.look, on);
    }
    /** Takes a resident's garment off (confiscated, or a uniform returned): the slot is empty and the figure follows at once. */
    public boolean undress(rpg.ai.Npc n, String slot) {
        Map<String, Garment> on = people.get(n.id);
        if (on == null || on.remove(slot) == null) return false;
        project(n.look, on);
        return true;
    }

    private final Map<Long,Map<String,String>> heldLooks=new LinkedHashMap<>();
    private final Map<String,Long> beforeBooking=new LinkedHashMap<>();

    /** What somebody has on, slot to garment (a copy). */
    public Map<String,String> outfit(long id) { return lines(people.getOrDefault(id,Map.of())); }
    private static Map<String,String> lines(Map<String,Garment> on) {
        Map<String,String> saved=new LinkedHashMap<>();
        on.forEach((slot,gm)->saved.put(slot,gm.armour() && gm.condition<100?gm.sku+"@"+gm.condition:gm.sku));
        return saved;
    }

    public void bookResident(rpg.ai.Npc n) {
        if(heldLooks.containsKey(n.id)) return;
        heldLooks.put(n.id,lines(people.getOrDefault(n.id,Map.of())));
        Map<String,String> uniform=new LinkedHashMap<>();
        for(Stock stock:issuedDefs.values()) if(stock.sku.startsWith("inmate_")) uniform.put(stock.slot,stock.sku);
        dress(n,uniform);
    }

    public void releaseResident(rpg.ai.Npc n) {
        var old=heldLooks.remove(n.id);
        if(old!=null) dress(n,old);
    }

    /** Remove only articles physically worn at intake. Stored outfits remain at home. */
    public void bookPlayer() {
        for(Garment gm:new ArrayList<>(garments)) {
            if(!gm.worn || gm.provenance.equals("issued:INMATE")) continue;
            if(gm.provenance.startsWith("taken:") || gm.provenance.equals("stolen")) {
                var locker=dark.law.Evidence.locker(g).contents;
                var item=carried(gm);
                item.stolen=true;
                if(gm.provenance.startsWith("taken:")) item.owner=Long.parseLong(gm.provenance.substring(6));
                if(!locker.canAdd(item)) locker.growRows(locker.h+4);
                if(locker.add(item)) lose(gm.id,"confiscated at intake");
                else g.state.burn(item.def,item.amount);
            } else {
                beforeBooking.put(gm.slot,gm.id);
                gm.worn=false;
            }
        }
        issue("INMATE");
        apply();
    }

    // ------------------------------------------------------------------ role uniforms (issued, returned)
    /** Issues a role's uniform: real garments, owned by the organisation, put on at once (what was worn goes to the collection). */
    public int issue(String role) {
        int n = 0;
        for (Stock s : issuedDefs.values()) {
            if (!s.sku.startsWith(role.toLowerCase() + "_")) continue;
            boolean have = false;
            for(Garment gm:garments) if(gm.sku.equals(s.sku) && gm.provenance.equals("issued:"+role)) {
                if(role.equals("INMATE") && !gm.worn) wear(gm);
                have=true;
            }
            if (have) continue;
            Garment before = worn(s.slot);
            if (before != null) underUniform.put(s.slot, before.id);
            wear(add(s.sku, s.name, s.slot, s.index, s.color, "issued:" + role));
            n++;
        }
        if (n > 0) g.state.commit("UniformIssued", city.me, 0, dark.world.DevCity.CITY, 0, role);
        return n;
    }
    /** Returns a role's uniform: the garments leave the collection (outfits naming them become incomplete); slots empty. */
    public int recall(String role) {
        int n = 0;
        for (Garment gm : new ArrayList<>(garments)) if (("issued:" + role).equals(gm.provenance)) { garments.remove(gm); n++; }
        // what was worn before the uniform goes back on, if it is still owned (else the slot stays empty)
        var previous=role.equals("INMATE") && !beforeBooking.isEmpty()?beforeBooking:underUniform;
        for (var e : previous.entrySet()) { Garment gm = byId(e.getValue()); if (gm != null && worn(e.getKey()) == null) gm.worn = true; }
        previous.clear();
        if (n > 0) { apply(); g.state.commit("UniformReturned", city.me, 0, dark.world.DevCity.CITY, 0, role); }
        return n;
    }

    /** Where clothes may be changed: an authorised wardrobe (a home the resident has access to) or a fitting room. */
    public String changeRefusal() {
        if (g.law.inCustody(g.player)) return "In custody";
        if (!g.player.alive) return "Not now";
        if (g.player.cs.busy() || g.time - g.player.cs.lastHurt < 6) return "Not in a fight";
        return null;
    }

    // ------------------------------------------------------------------ outfits
    public String saveOutfit(String name, int index) {
        Outfit o = new Outfit(name);
        for (String slot : SLOTS) { Garment gm = worn(slot); if (gm != null) o.slots.put(slot, gm.id); }
        if (index >= 0 && index < outfits.size()) { outfits.set(index, o); return null; }
        if (outfits.size() >= OUTFIT_SLOTS) return "All " + OUTFIT_SLOTS + " outfit slots are in use: overwrite or delete one.";
        outfits.add(o);
        return null;
    }
    /** Whether every garment an outfit names is still owned (sold, confiscated or lost leaves it incomplete). */
    public boolean complete(Outfit o) { for (long id : o.slots.values()) if (byId(id) == null) return false; return true; }
    /** Puts an outfit on, all at once, after checking it can be (an incomplete one is refused, never patched with copies). */
    public String equip(Outfit o) {
        if (!complete(o)) return "\"" + o.name + "\" is missing a garment you no longer own. Repair it by saving it again.";
        // an empty slot in the preset takes off whatever is worn there (A26)
        for (String slot : SLOTS) if (!o.slots.containsKey(slot)) { Garment w = worn(slot); if (w != null) w.worn = false; }
        for (long id : o.slots.values()) { Garment gm = byId(id); Garment was = worn(gm.slot); if (was != null) was.worn = false; gm.worn = true; }
        apply();
        return null;
    }
    public void rename(Outfit o, String name) { o.name = name; }
    public void delete(Outfit o) { outfits.remove(o); }

    // ------------------------------------------------------------------ the clothing store, the salon, the tattoo counter
    /** Buys a garment off the store's shelf (real stock; once; Pocket Cash or Checking by the routing rule). */
    public String buy(String sku, boolean andWear) {
        Stock s = shop.get(sku);
        if (s == null) return "Not sold here";
        if (s.qty <= 0) return s.name + " is sold out.";
        if (!clothingStaffed()) return "Nobody serving";
        if (andWear && clash(sku, s.slot) instanceof String why) return why;
        var out = city.money.retail(city.me, salonAccount, s.price, s.name, city.ledger.newEvent());
        if (!out.ok()) return out.message();
        s.qty--;
        Garment gm = add(s.sku, s.name, s.slot, s.index, s.color, "purchased");
        if (andWear) wear(gm);
        g.state.commit("GarmentBought", city.me, gm.id, dark.world.DevCity.CITY, 0, s.name + " $" + s.price);
        return null;
    }
    /**
     * (developer: "give allclothes") one of every garment line there is - everything the catalog sells and every issued
     * uniform piece - into the player's wardrobe, skipping lines already owned. Returns how many were added.
     */
    public int devAll() {
        int n = 0;
        List<Stock> all = new ArrayList<>(shop.values());
        all.addAll(issuedDefs.values());
        for (Stock s : all) if (!owns(s.sku)) { add(s.sku, s.name, s.slot, s.index, s.color, "developer"); n++; }
        if (n > 0) g.state.commit("GarmentsGranted", city.me, 0, dark.world.DevCity.CITY, 0, n + " garment lines");
        return n;
    }
    /** A hairstyle or a dye: paid, a unit of salon supply used, then the look changed (preview never charges). */
    public String salon(String kind, int id, long price, String name) {
        if (!stylistIn()) return "The stylist isn't in.";
        if (salonSupply <= 0) return "The salon has run out of supplies.";
        var look = g.player.look;
        if (kind.equals("hair") && look.hair == id) return "That's already your style.";
        if (kind.equals("dye") && look.hairColor == id) return "That's already your colour.";
        var out = city.money.retail(city.me, salonAccount, price, name, city.ledger.newEvent());
        if (!out.ok()) return out.message();
        salonSupply--;
        if (kind.equals("hair")) look.hair = id; else look.hairColor = id;
        look.clamp();
        g.state.commit("SalonService", city.me, 0, dark.world.DevCity.CITY, 0, name + " $" + price);
        return null;
    }
    public String tattoo(String id, long price, String name) {
        if (!stylistIn()) return "The tattoo artist isn't in.";
        int bit = 1 << java.util.Arrays.asList(TATTOO_IDS).indexOf(id);
        if (bit <= 0) return "No such design.";
        if ((g.player.look.tattoos & bit) != 0) return "You already have that one.";
        if (salonSupply <= 0) return "The counter has run out of ink.";
        var out = city.money.retail(city.me, salonAccount, price, name, city.ledger.newEvent());
        if (!out.ok()) return out.message();
        salonSupply--;
        g.player.look.tattoos |= bit;
        g.state.commit("Tattooed", city.me, 0, dark.world.DevCity.CITY, 0, name + " $" + price);
        return null;
    }
    public boolean clothingStaffed() { return stylistIn() || serving("lena") || serving("omar"); }
    /** Scissors and needles are Jade's. Lena sells sweaters. */
    public boolean stylistIn() { return serving("stylist") || city.tasks.playerServing("clothing"); }
    public boolean serving(String key) {
        return g.actor(dark.ai.Residents.IDS.getOrDefault(key, 0L)) instanceof rpg.ai.Npc n && n.alive && n.routine != null && n.routine.onShift(g.state.hourOfDay())
                && dark.world.DevCity.place("clothing").inside(n.x, n.z) && !g.law.inCustody(n);
    }

    /** A garment taken (confiscated, lost): removed from the collection for good; outfits naming it become incomplete. */
    public boolean lose(long id, String why) {
        Garment gm = byId(id);
        if (gm == null) return false;
        garments.remove(gm);
        if (gm.worn) apply();
        g.state.commit("GarmentLost", city.me, id, dark.world.DevCity.CITY, 0, gm.name + ": " + why);
        return true;
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> gl = new ArrayList<>();
        for (Garment gm : garments) gl.add(List.of(gm.id, gm.sku, gm.name, gm.slot, gm.index, gm.color, gm.provenance, gm.worn, (double) gm.condition));
        m.put("garments", gl);
        List<Object> ol = new ArrayList<>();
        for (Outfit o : outfits) { Map<String, Object> om = new LinkedHashMap<>(); om.put("name", o.name); om.put("slots", new LinkedHashMap<>(o.slots)); ol.add(om); }
        m.put("outfits", ol);
        Map<String, Object> st = new LinkedHashMap<>(); for (Stock s : shop.values()) st.put(s.sku, s.qty);
        m.put("shop", st);
        m.put("supply", salonSupply);
        m.put("orders", orders.stream().map(d -> (Object) List.of(d.sku, d.qty, d.cost, d.due)).toList());
        m.put("next", nextId);
        Map<String, Object> ppl = new LinkedHashMap<>();
        people.forEach((id,on)->{
            var issued=g.baseline==null?null:g.baseline.person(id);
            var now=lines(on);
            if(issued==null || !now.equals(issued.outfit())) ppl.put(String.valueOf(id),now);
        });
        Map<String,Object> held=new LinkedHashMap<>();
        heldLooks.forEach((id,on)->held.put(String.valueOf(id),new LinkedHashMap<>(on)));
        m.put("heldLooks",held);
        m.put("beforeBooking",new LinkedHashMap<>(beforeBooking));
        m.put("people", ppl);
        m.put("underUniform", new LinkedHashMap<>(underUniform));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        if (!m.containsKey("garments")) return;
        garments.clear(); outfits.clear();
        for (Object o : (List<Object>) m.get("garments")) {
            List<Object> l = (List<Object>) o;
            Garment gm = new Garment(((Number) l.get(0)).longValue(), (String) l.get(1), shop.containsKey((String) l.get(1)) ? shop.get((String) l.get(1)).name : (String) l.get(2), (String) l.get(3), ((Number) l.get(4)).intValue(), ((Number) l.get(5)).intValue(), (String) l.get(6));
            gm.worn = (Boolean) l.get(7);
            if (l.size() > 8) gm.condition = ((Number) l.get(8)).floatValue();
            garments.add(gm);
        }
        for (Object o : (List<Object>) m.getOrDefault("outfits", List.of())) {
            Map<String, Object> om = (Map<String, Object>) o;
            Outfit out = new Outfit((String) om.get("name"));
            ((Map<String, Object>) om.getOrDefault("slots", Map.of())).forEach((k, v) -> out.slots.put(k, ((Number) v).longValue()));
            outfits.add(out);
        }
        ((Map<String, Object>) m.getOrDefault("shop", Map.of())).forEach((k, v) -> { Stock s = shop.get(k); if (s != null) s.qty = ((Number) v).intValue(); });
        salonSupply = (int) Data.lng(m, "supply", salonSupply);
        orders.clear();
        for (Object o : (List<Object>) m.getOrDefault("orders", List.of())) { List<Object> l = (List<Object>) o; orders.add(new Delivery((String) l.get(0), ((Number) l.get(1)).intValue(), ((Number) l.get(2)).longValue(), ((Number) l.get(3)).doubleValue())); }
        nextId = Data.lng(m, "next", nextId);
        apply();
        underUniform.clear();
        ((Map<String, Object>) m.getOrDefault("underUniform", Map.of())).forEach((k, v) -> underUniform.put(k, ((Number) v).longValue()));
        heldLooks.clear();
        beforeBooking.clear();
        ((Map<String,Object>)m.getOrDefault("beforeBooking",Map.of())).forEach((slot,id)->beforeBooking.put(slot,((Number)id).longValue()));
        ((Map<String,Object>)m.getOrDefault("heldLooks",Map.of())).forEach((id,value)->{
            Map<String,String> saved=new LinkedHashMap<>();
            ((Map<String,Object>)value).forEach((slot,sku)->saved.put(slot,String.valueOf(sku)));
            heldLooks.put(Long.parseLong(id),saved);
        });
        // nobody in the save means they're in what they were issued. Anyone who isn't gets changed back
        Map<String, Object> changed = (Map<String, Object>) m.getOrDefault("people", Map.of());
        for (rpg.ai.Npc n : g.npcs) {
            var issued = g.baseline.person(n.id);
            if (issued != null && !changed.containsKey(String.valueOf(n.id)) && !outfit(n.id).equals(issued.outfit())) dress(n, issued.outfit());
        }
        // the rest as saved (a confiscated or returned garment stays off them)
        changed.forEach((k, v) -> {
            if (!(g.actor(Long.parseLong(k)) instanceof rpg.ai.Npc n)) return;
            Map<String, String> on = new LinkedHashMap<>();
            ((Map<String, Object>) v).forEach((slot, sku) -> on.put(slot, String.valueOf(sku)));
            dress(n, on);
        });
    }
}
