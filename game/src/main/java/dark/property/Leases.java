package dark.property;

import dark.City;
import dark.Data;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.objects.Container;
import rpg.objects.Door;
import rpg.objects.Furniture;

/**
 * Rented property: the apartments' four units and the vacant storefront. Each unit has a stable id, an owner
 * (the landlord), a tenant, a time rent is due, an access list (the tenant, roommates), its door and key, a storage locker,
 * its furnishings and a spawn marker. Rent is a recurring obligation paid to the landlord; missed, the tenant is told,
 * given one day's grace, then the lease ends - access and the key go, the locker's contents move to the landlord's
 * reclaim storage, never destroyed or copied - and a safehouse there is cleared. One residential unit at a time may be the
 * resident's safehouse, where they choose to wake after a death.
 * <p>Two units carry a title for sale (5.x): a fixed-price, tax-exempt transfer paid from Checking to the
 * seller. An owner pays no rent to themselves; the lot's weekly Bills ({@link Bills}) take its place.
 */
public final class Leases {
    public static final class Unit {
        public final String id, name;
        public final boolean residential;
        public final long rent;
        /** How often the rent falls due (world minutes): the building's cycle unless the unit is let by the week. */
        public final double cycle;
        public long tenant;
        /** The title: 0 while the landlord holds it; its fixed price and lot class if it is for sale at all. */
        public long owner; public double acquiredAt; public long price; public String lot;
        public double due = -1, leasedAt;
        public boolean warned, told;   // told: the day before. warned: it's late
        public final Set<Long> roommates = new LinkedHashSet<>();
        public Door door;
        public ItemDef key;
        public Container locker;
        public Furniture bed, wardrobe;
        public final List<Furniture> furnished = new ArrayList<>();
        public float[] spawn;
        Unit(String id, String name, boolean residential, long rent, double cycle) { this.id = id; this.name = name; this.residential = residential; this.rent = rent; this.cycle = cycle; }
        /** A title the landlord sells rather than lets. */
        public boolean forSale() { return price > 0; }
        public boolean owned(long who) { return owner != 0 && owner == who; }
        public DevCity.Place place() { return DevCity.place(id); }
        public boolean access(long who) { return tenant == who || owned(who) || roommates.contains(who); }
    }
    public enum Wake { HOSPITAL, SAFEHOUSE }

    private final Rpg g;
    private final City city;
    public final Map<String, Unit> units = new LinkedHashMap<>();
    public final long rent, lease;
    public final double cycleMinutes, graceMinutes;
    public final String landlord;
    /** The resident's one safehouse (a unit id, null none) and where they choose to wake after a death. */
    public String safehouse;
    public Wake wake = Wake.HOSPITAL;
    /** What an eviction moved out of a locker, held by the landlord for the former tenant to reclaim. */
    public Container reclaim;
    public long rentPaid, evictions;

    public Leases(Rpg g, City city) {
        this.g = g; this.city = city;
        var p = Data.obj("property");
        rent = Data.lng(p, "rentPerCycle", 180); lease = Data.lng(p, "leasePerCycle", 600);
        cycleMinutes = Data.num(p, "cycleDays", 3) * 1440; graceMinutes = Data.num(p, "graceDays", 1) * 1440;
        landlord = Data.str(p, "landlordAccount", "biz:landlord");
    }

    /** The units as the fixtures made them (CityFixtures registers each unit's door, key, locker, bed and wardrobe). */
    public Unit unit(String id) { return units.get(id); }
    public Unit register(String id, String name, boolean residential) {
        return units.computeIfAbsent(id, k -> {
            // a unit with its own terms (data property.rents: the top-floor studio is let by the week)
            var own = Data.obj(Data.obj(Data.obj("property"), "rents"), id);
            Unit u = own.isEmpty() ? new Unit(id, name, residential, residential ? rent : lease, cycleMinutes)
                    : new Unit(id, name, residential, Data.lng(own, "rent", rent), Data.num(own, "cycleDays", cycleMinutes / 1440) * 1440);
            var t = Data.obj(Data.obj(Data.obj("property"), "titles"), id);
            if (!t.isEmpty()) { u.price = Data.lng(t, "price", 0); u.lot = Data.str(t, "lot", residential ? "standard_residence" : "standard_commercial"); }
            return u;
        });
    }

    public void init() {
        if (reclaim == null) {
            float[] at = DevCity.place("apartments").point("desk");
            reclaim = g.objects.add(new Container(g.state.newEntityId(), "reclaim", "Reclaimed possessions", "vault", at[0], dark.world.DevCity.FLOOR, at[2], 60, 0));
            reclaim.locked = true;
        }
    }

    public List<Unit> leasedBy(long who) { List<Unit> l = new ArrayList<>(); for (Unit u : units.values()) if (u.tenant == who) l.add(u); return l; }
    public Unit home(long who) { for (Unit u : units.values()) if (u.residential && u.access(who)) return u; return null; }
    /** The unit a point is in (on its floor), if any. */
    public Unit at(float x, float y, float z) {
        for (Unit u : units.values()) {
            var p = u.place();
            float floor = u.spawn == null ? DevCity.FLOOR : u.spawn[1];
            if (p.inside(x, z) && y >= floor - 0.6f && y < floor + 3.2f) return u;
        }
        return null;
    }

    // ------------------------------------------------------------------ renting
    /** Rents a unit to the resident: the first cycle paid now, the key handed over. */
    public String rent(Unit u) {
        if (u.owned(city.me)) return "Already yours";
        if (u.forSale() && u.residential) return u.name + " is for sale, not to let.";
        if (u.tenant != 0) return u.tenant == city.me ? "Already rented" : "Taken";
        if (!u.residential && city.roles.has(city.me, dark.role.Roles.Role.MERCHANT) == false && !city.roles.offerAccepted(city.me, "merchant_lease"))
            return "Merchants only: ask the landlord";
        var out = city.money.purchase(city.me, landlord, u.rent, (u.residential ? "rent, " : "lease, ") + u.name, city.ledger.newEvent());
        if (!out.ok()) return out.message();
        u.tenant = city.me; u.leasedAt = g.state.minutes; u.due = g.state.minutes + u.cycle; u.warned = u.told = false;
        if (u.key != null) g.give(g.player, u.key, 1);
        if (u.locker != null) u.locker.owner = city.me;
        rentPaid += u.rent;
        g.state.commit("LeaseStarted", city.me, 0, DevCity.CITY, 0, u.name + " $" + u.rent + " per " + (int) Math.round(u.cycle / 1440) + " days");
        city.notices.post("Rented: " + u.name + ", key in your pack");
        return null;
    }
    /** Pays the next cycle's rent ahead (up to one cycle ahead of the due date). */
    public String pay(Unit u) {
        if (u.owned(city.me)) return "No rent: it's yours";
        if (u.tenant != city.me) return "Not your lease";
        if (u.due - g.state.minutes > u.cycle) return "Paid until " + clock(u.due);
        var out = city.money.purchase(city.me, landlord, u.rent, "rent, " + u.name, city.ledger.newEvent());
        if (!out.ok()) return out.message();
        u.due += u.cycle; u.warned = u.told = false; rentPaid += u.rent;
        g.state.commit("RentPaid", city.me, 0, DevCity.CITY, 0, u.name + " to " + clock(u.due));
        return null;
    }
    /** A roommate who no longer lives at the player's unit goes back to sleeping in their own bed. */
    private void rehome(rpg.ai.Npc n) {
        if (n.routine != null && n.routine.home != null && DevCity.placeOrNull(n.routine.home) != null && DevCity.place(n.routine.home).has("bed")) {
            float[] bed = DevCity.place(n.routine.home).point("bed"); n.homeX = bed[0]; n.homeZ = bed[2]; n.homeY = bed[1];
        }
    }
    /** Everyone sharing the unit moves out with the lease or the title (they kept walking home to a door that no longer let them in). */
    private void moveOut(Unit u) { for (long id : u.roommates) if (g.actor(id) instanceof rpg.ai.Npc n) rehome(n); u.roommates.clear(); }
    /** Ends a lease by choice (the same as an eviction, without the grace: possessions to reclaim storage). */
    public void endLease(Unit u, String why) {
        if (u.tenant == 0 || u.owned(u.tenant)) return;   // an owner holds no lease to end
        long was = u.tenant;
        u.tenant = 0; u.due = -1; moveOut(u);
        if (u.door != null) u.door.owner = 0;
        if (u.key != null) removeKeys(u.key);
        if (u.locker != null) {
            empty(u.locker); empty(city.storage.in(u.id));
            reclaim.owner = was; u.locker.owner = 0;
        }
        if (u.id.equals(safehouse)) { safehouse = null; city.notices.critical("Safehouse lost: " + u.name); }
        evictions++;
        g.state.commit("LeaseEnded", was, 0, DevCity.CITY, 0, u.name + ": " + why);
        if (was == city.me) city.notices.critical("Lease ended: " + u.name + ", " + why + ". The landlord has your things");
    }
    /** David: everythin' they had in there goes to the landlord's shelf, and the shelf gets longer 'fore anything hits the floor. */
    private void empty(Container from) {
        if (from == null) return;
        for (int i = 0; i < from.contents.size(); i++) {
            ItemStack s = from.contents.get(i); if (s == null) continue; from.contents.set(i, null);
            if (!reclaim.contents.canAdd(s)) reclaim.contents.growRows(reclaim.contents.h + 6);
            if (!reclaim.contents.add(s)) g.objects.drop(s, reclaim.x, reclaim.y, reclaim.z);
        }
    }
    private void removeKeys(ItemDef key) {
        int n = g.player.count(key);
        if (n > 0) { g.player.takeItems(key, n); g.state.burn(key, n); }
        for (var o : g.objects.all()) if (o instanceof Container c && c.contents.count(key) > 0) { int k = c.contents.count(key); c.contents.remove(key, k); g.state.burn(key, k); }
    }
    /** What the landlord holds for the resident, handed back (to the pack; what will not fit is dropped at their feet). */
    public int reclaimAll() {
        if (reclaim == null || reclaim.owner != city.me) return 0;
        int n = 0;
        for (int i = 0; i < reclaim.contents.size(); i++) { ItemStack s = reclaim.contents.get(i); if (s == null) continue; reclaim.contents.set(i, null); if (!g.player.store(s)) g.objects.drop(s, g.player.x, g.player.y, g.player.z); n++; }
        return n;
    }

    // ------------------------------------------------------------------ titles (5.x)
    /** Unit names a title can be bought for, and those owned. */
    public List<Unit> forSale() { List<Unit> l = new ArrayList<>(); for (Unit u : units.values()) if (u.forSale() && u.owner == 0) l.add(u); return l; }
    public List<Unit> ownedBy(long who) { List<Unit> l = new ArrayList<>(); for (Unit u : units.values()) if (u.owned(who)) l.add(u); return l; }
    /**
     * Buys a unit's title at its fixed price: from Checking only (a title purchase never takes cash), tax-exempt, the
     * whole price to the seller or nothing. The buyer moves in as owner - the key, the locker and the bed are theirs, no
     * rent falls due - and the lot's Bills start a week from now.
     */
    public String buy(Unit u) {
        if (!u.forSale()) return u.name + " isn't for sale.";
        if (u.owner != 0) return u.owned(city.me) ? "You already own " + u.name + "." : u.name + " has been sold.";
        if (u.tenant != 0 && u.tenant != city.me) return u.name + " is let to someone else.";
        if (!u.residential && !city.roles.has(city.me, dark.role.Roles.Role.MERCHANT) && !city.roles.offerAccepted(city.me, "merchant_lease"))
            return "Merchants only: ask the landlord";
        if (!city.money.checkingOpen(city.me)) return "Needs a Checking account";
        long have = city.money.checkingOf(city.me);
        if (have < u.price) return "The title to " + u.name + " is $" + u.price + ", paid from Checking (you have $" + have + ").";
        long ev = city.ledger.newEvent();
        if (!city.ledger.transfer(dark.econ.Money.checking(city.me), landlord, u.price, "title purchase: " + u.name, ev)) return city.ledger.lastRefusal;
        u.owner = city.me; u.acquiredAt = g.state.minutes;
        u.tenant = city.me; u.due = -1; u.warned = false;   // the owner lives there on title, not on a lease
        if (u.key != null && g.player.count(u.key) == 0) g.give(g.player, u.key, 1);
        if (u.locker != null) u.locker.owner = city.me;
        city.bills.acquired(u);
        g.state.commit("TitleTransferred", city.me, 0, DevCity.CITY, 0, u.name + " $" + u.price + " from " + landlord);
        city.notices.post("Bought: " + u.name + ", bills every " + (int) Math.round(city.bills.cycle / 1440) + " days", "checkpoint");
        return null;
    }
    /** Sells the title back to the landlord at the same fixed price (to Checking); what is in the locker stays the seller's to collect. */
    public String sell(Unit u) {
        if (!u.owned(city.me)) return "Not yours";
        if (!city.ledger.has(landlord) || city.ledger.balance(landlord) < u.price) return "The landlord can't afford to buy " + u.name + " back right now.";
        if (!city.money.checkingOpen(city.me)) return "Needs a Checking account";
        if (!city.ledger.transfer(landlord, dark.econ.Money.checking(city.me), u.price, "title sale: " + u.name, city.ledger.newEvent())) return city.ledger.lastRefusal;
        city.bills.transferred(u);   // what was billed stays owed; nothing more is billed to the seller
        u.owner = 0;
        endTitle(u);
        g.state.commit("TitleTransferred", 0, 0, DevCity.CITY, 0, u.name + " $" + u.price + " back to " + landlord);
        return null;
    }
    /** The former owner leaves as a tenant would (possessions held for them, the key and any safehouse gone). */
    private void endTitle(Unit u) {
        long was = u.tenant;
        u.tenant = 0; u.due = -1; moveOut(u);
        if (u.door != null) u.door.owner = 0;
        if (u.key != null) removeKeys(u.key);
        if (u.locker != null) {
            empty(u.locker); empty(city.storage.in(u.id));
            reclaim.owner = was; u.locker.owner = 0;
        }
        if (u.id.equals(safehouse)) { safehouse = null; city.notices.critical("Safehouse lost: " + u.name); }
    }

    // ------------------------------------------------------------------ roommates
    /** Invites a resident to share a unit: they must be willing (a friend who wants a home); access, not ownership. */
    public String invite(Unit u, rpg.ai.Npc n) {
        if (u.tenant != city.me) return "Not your home";
        if (!u.residential) return "Not a home";
        if (u.roommates.contains(n.id)) return n.name + " already lives there.";
        if (!city.relations.willingRoommate(n)) return n.name + " isn't ready to move in with you.";
        u.roommates.add(n.id);
        if (u.door != null) u.door.owner = n.id;   // they let themselves in
        if (u.spawn != null) { n.homeX = u.spawn[0]; n.homeZ = u.spawn[2] + 1.5f; n.homeY = u.spawn[1]; }
        g.state.commit("RoommateInvited", city.me, n.id, DevCity.CITY, 0, n.name + " into " + u.name);
        return null;
    }
    public String revoke(Unit u, rpg.ai.Npc n) {
        if (!u.roommates.remove(n.id)) return n.name + " doesn't live there.";
        if (u.door != null && u.door.owner == n.id) u.door.owner = 0;
        rehome(n);
        g.state.commit("RoommateRevoked", city.me, n.id, DevCity.CITY, 0, n.name + " out of " + u.name);
        return null;
    }

    // ------------------------------------------------------------------ safehouse
    public String setSafehouse(Unit u) {
        if (!u.residential) return "Homes only";
        if (u.tenant != city.me) return "Your own home only";
        Unit here = at(g.player.x, g.player.y, g.player.z);
        if (here != u) return "Go inside first";
        if (u.spawn == null || !spawnClear(u)) return "Bed's blocked";
        safehouse = u.id;
        g.state.commit("SafehouseSet", city.me, 0, DevCity.CITY, 0, u.name);
        return null;
    }
    public void clearSafehouse() { if (safehouse != null) g.state.commit("SafehouseCleared", city.me, 0, DevCity.CITY, 0, safehouse); safehouse = null; }
    /** The safehouse if he can wake there right now. Lost the place: it's off the books. Somethin' parked on the spot: that's just tonight, hospital, and it's still his. */
    public Unit validSafehouse() {
        if (safehouse == null) return null;
        Unit u = units.get(safehouse);
        if (u == null || u.tenant != city.me || u.spawn == null) { clearSafehouse(); return null; }
        return spawnClear(u) ? u : null;
    }
    boolean spawnClear(Unit u) {
        int x = (int) Math.floor(u.spawn[0]), y = (int) Math.floor(u.spawn[1]), z = (int) Math.floor(u.spawn[2]);
        return !g.vox.solid(x, y, z) && !g.vox.solid(x, y + 1, z) && g.vox.solid(x, y - 1, z);
    }

    // ------------------------------------------------------------------ furnishing
    public record Piece(String kind, String name, long price) {}
    public static final Piece[] CATALOG = {new Piece("ARMCHAIR", "Armchair", 120), new Piece("PLANTER", "Potted plant", 50), new Piece("PAINTING", "Framed print", 80),
            new Piece("BOOKCASE", "Bookcase", 160), new Piece("SOFA", "Sofa", 350), new Piece("DESK", "Desk", 140)};
    /** Buys a piece of furniture delivered into the unit (the store sells and delivers it; it stands where there is room). */
    public String furnish(Unit u, Piece p) {
        if (u.tenant != city.me) return "Your own home only";
        if (u.furnished.size() >= 4) return u.name + " has no room for more furniture.";
        float[] spot = freeSpot(u);
        if (spot == null) return "No clear floor";
        var out = city.money.retail(city.me, "biz:store", p.price, p.name + " (delivered)", city.ledger.newEvent());
        if (!out.ok()) return out.message();
        int x = (int) spot[0], z = (int) spot[2], floor = (int) spot[1];
        Furniture f = new Furniture(g.state.newEntityId(), Furniture.Kind.valueOf(p.kind), x, z, x, z, p.kind.equals("BOOKCASE") ? 2 : 1, dark.world.Placing.facing(g, Furniture.Kind.valueOf(p.kind), x, z, floor, p.kind.equals("BOOKCASE") ? 2 : 1), city.me, false, floor);
        f.name = p.name;
        g.objects.add(f); g.objects.furniture.add(f);
        f.place(g, true);
        u.furnished.add(f);
        g.state.commit("Furnished", city.me, f.id, DevCity.CITY, 0, p.name + " in " + u.name + " $" + p.price);
        return null;
    }
    float[] freeSpot(Unit u) {
        var pl = u.place();
        float floor = u.spawn == null ? DevCity.FLOOR : u.spawn[1];
        int fy = (int) floor;
        for (int z = pl.z0 + 2; z < pl.z1 - 1; z++) for (int x = pl.x0 + 2; x < pl.x1 - 1; x++) {
            if (g.vox.solid(x, fy, z) || g.vox.solid(x, fy + 1, z) || g.objects.furnitureAt(x, fy, z) != null) continue;
            if (Math.abs(x + 0.5f - u.spawn[0]) < 1.6f && Math.abs(z + 0.5f - u.spawn[2]) < 1.6f) continue;
            boolean wall = g.vox.solid(x - 1, fy, z) || g.vox.solid(x + 1, fy, z) || g.vox.solid(x, fy, z - 1) || g.vox.solid(x, fy, z + 1);
            if (wall) return new float[]{x, fy, z};
        }
        return null;
    }

    // ------------------------------------------------------------------ the clock
    public void update() {
        double now = g.state.minutes;
        for (Unit u : units.values()) {
            if (u.tenant == 0 || u.due < 0) continue;
            if (!u.told && now >= u.due - 1440 && now < u.due) {
                u.told = true; if (u.tenant == city.me) city.phone.message("rentsoon:" + u.id + ":" + (long) u.due, city.phone.residentName("landlord", "Landlord"), "Rent for " + u.name + " is due tomorrow ($" + u.rent + ").");
            }
            if (now >= u.due && !u.warned) {
                u.warned = true;
                g.state.commit("RentMissed", u.tenant, 0, DevCity.CITY, 0, u.name);
                if (u.tenant == city.me) { city.notices.critical("Rent overdue: " + u.name); city.phone.message("rent:" + u.id + ":" + (long) u.due, city.phone.residentName("landlord", "Landlord"), "Rent for " + u.name + " is overdue ($" + u.rent + "). Pay me within a day or the lease ends."); }
            }
            if (now >= u.due + graceMinutes) endLease(u, "rent unpaid");
        }
    }

    /** What he's lookin' at with this place: next due, or how much is late and when it's over. */
    public String standing(Unit u) { return g.state.minutes < u.due ? "Rent paid until " + clock(u.due) + "." : "$" + u.rent + " rent overdue. Pay by " + clock(u.due + graceMinutes) + "."; }
    public static String clock(double minutes) {
        int day = (int) (minutes / 1440); double h = (minutes % 1440) / 60;
        return "day " + (day + 1) + " " + String.format("%02d:%02d", (int) h, (int) (h % 1 * 60));
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> us = new LinkedHashMap<>();
        for (Unit u : units.values()) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("tenant", u.tenant); d.put("due", u.due); d.put("at", u.leasedAt); d.put("warned", u.warned); d.put("told", u.told);
            d.put("owner", u.owner); d.put("acquired", u.acquiredAt);
            d.put("roommates", new ArrayList<>(u.roommates));
            List<Object> f = new ArrayList<>(); for (Furniture fu : u.furnished) f.add(List.of(fu.kind.name(), fu.name, fu.x0, fu.z0, fu.floor));
            d.put("furnished", f);
            us.put(u.id, d);
        }
        m.put("units", us);
        m.put("safehouse", safehouse == null ? "" : safehouse);
        m.put("wake", wake.name());
        m.put("paid", rentPaid); m.put("evictions", evictions);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        Map<String, Object> us = (Map<String, Object>) m.getOrDefault("units", Map.of());
        for (var e : us.entrySet()) {
            Unit u = units.get(e.getKey());
            if (u == null) continue;
            Map<String, Object> d = (Map<String, Object>) e.getValue();
            u.tenant = Data.lng(d, "tenant", 0); u.due = Data.num(d, "due", -1); u.leasedAt = Data.num(d, "at", 0); u.warned = Data.bool(d, "warned", false); u.told = Data.bool(d, "told", false);
            u.owner = Data.lng(d, "owner", 0); u.acquiredAt = Data.num(d, "acquired", 0);
            u.roommates.clear(); for (Object o : (List<Object>) d.getOrDefault("roommates", List.of())) u.roommates.add(((Number) o).longValue());
            for (long rm : u.roommates) if (g.actor(rm) instanceof rpg.ai.Npc n && u.spawn != null) { n.homeX = u.spawn[0]; n.homeZ = u.spawn[2] + 1.5f; n.homeY = u.spawn[1]; }
            if (u.door != null) u.door.owner = u.roommates.isEmpty() ? 0 : u.roommates.iterator().next();
            for (Furniture f : u.furnished) { f.place(g, false); f.removed = true; }
            u.furnished.clear();
            for (Object o : (List<Object>) d.getOrDefault("furnished", List.of())) {
                List<Object> l = (List<Object>) o;
                int x = ((Number) l.get(2)).intValue(), z = ((Number) l.get(3)).intValue(), floor = ((Number) l.get(4)).intValue();
                Furniture f = new Furniture(g.state.newEntityId(), Furniture.Kind.valueOf((String) l.get(0)), x, z, x, z, l.get(0).equals("BOOKCASE") ? 2 : 1, dark.world.Placing.facing(g, Furniture.Kind.valueOf((String) l.get(0)), x, z, floor, l.get(0).equals("BOOKCASE") ? 2 : 1), u.tenant, false, floor);
                f.name = (String) l.get(1);
                g.objects.add(f); g.objects.furniture.add(f); f.place(g, true); u.furnished.add(f);
            }
        }
        // the landlord's reclaim store was made again by the load (same id): hold the new one
        for (var o : g.objects.all()) if (o instanceof Container c && "reclaim".equals(c.def)) reclaim = c;
        String s = Data.str(m, "safehouse", "");
        safehouse = s.isEmpty() ? null : s;
        try { wake = Wake.valueOf(Data.str(m, "wake", "HOSPITAL")); } catch (IllegalArgumentException ex) { wake = Wake.HOSPITAL; }
        rentPaid = Data.lng(m, "paid", 0); evictions = Data.lng(m, "evictions", 0);
    }
}
