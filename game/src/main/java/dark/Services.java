package dark;

import dark.ai.Residents;
import dark.econ.Money;
import dark.econ.Stores;
import dark.item.CityItems;
import dark.life.Wardrobe;
import dark.property.Leases;
import dark.role.Roles;
import dark.role.Tasks;
import dark.world.CityFixtures;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.objects.Furniture;
import rpg.ui.Dialog;

/**
 * DevCity's contextual interactions: one dispatcher binds every service point to the furniture the map put
 * there - the ATMs, the notice board, the shop counters and shelves, the gun counter and the lockers, the wardrobes and the
 * home management, the fitting room, the salon chair and the tattoo counter, the storefront's books, the jail's mess table
 * and hatch - and builds every resident's conversation. Each opens one reusable list (the inherited dialogue box); every
 * choice goes through the city's systems, which validate it again and explain any refusal.
 */
public final class Services {
    private final Rpg g;
    private final City city;

    public Services(Rpg g, City city) { this.g = g; this.city = city; }

    // ------------------------------------------------------------------ binding
    record Svc(String label, java.util.function.Supplier<String> refusal, Runnable open, boolean solo) implements Furniture.Service {
        @Override public boolean alone(Furniture f, String action) { return solo; }
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            if (a != g.player) return List.of();
            String why = why(g, f);
            return List.of(Option.when(why == null, "svc", label, 12, why, g.cfg.interactRange + 0.4f));
        }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            if (!action.equals("svc")) return null;
            String why = why(g, f);
            if (why != null) return Result.no(why);
            // asked again once the hands get there: the clerk can walk out, or the lot can get shot to bits, in between
            g.city.smart.work(f, () -> { String no = why(g, f); if (no != null) g.city.notices.refuse(no); else open.run(); });
            return Result.ok();
        }
        private String why(Rpg g, Furniture f) { return g.city.smart.wrecked(f) ? "Broken" : refusal == null ? null : refusal.get(); }
    }
    void bind(String key, String label, java.util.function.Supplier<String> refusal, Runnable open) {
        Furniture f = CityFixtures.FURNITURE.get(key);
        if (f != null) f.service = new Svc(label, refusal, open, false);
    }
    /** Room for one: machines, lockers, a chair. Counters aren't, you talk over those. */
    private void solo(String key, String label, java.util.function.Supplier<String> refusal, Runnable open) {
        Furniture f = CityFixtures.FURNITURE.get(key);
        if (f != null) f.service = new Svc(label, refusal, open, true);
    }

    public void bind() {
        bind("bank/Bank counter", "Bank", this::noTeller, this::bank);
        bind("plaza/Notice board", "Read", null, this::noticeBoard);
        bind("diner/Diner counter", "Order", () -> staffedOr("diner"), () -> shop("diner"));
        // the shelves can be pocketed from, the till emptied: real store losses, seen or not (A04, A12)
        // Chris: any shop with shelves has a till on its counter, wherever somebody puts it down. It only knew the one on this map
        for (String shop : city.stores.stores.keySet()) {
            Furniture till = null; boolean racks = false;
            for (var e : CityFixtures.FURNITURE.entrySet()) if (e.getKey().startsWith(shop + "/")) {
                Furniture f = e.getValue(); if (f.kind == Furniture.Kind.COUNTER && till == null) till = f; if (f.kind != Furniture.Kind.SHELVES || !f.name.startsWith("Store shelves")) continue;
                racks = true; f.service = new Svc("Steal", () -> city.stores.get(shop).stock("sandwich") + city.stores.get(shop).stock("soda") > 0 ? null : "The shelf is bare.", () -> shoplift(shop), false);
            }
            if (racks && till != null) till.service = new Register(new Svc("Shop", () -> staffedOr(shop), () -> shop(shop), false), shop);
        }
        bind("gunstore/Gun counter", "Shop", () -> staffedOr("gunstore"), this::gunCounter);
        for (int i = 1; i <= dark.combat.Loadout.LOCKERS; i++) { int k = i; solo("gunstore/Gun locker " + k, "Open", null, () -> gunLocker(city.loadout.gunstoreLocker(k), "Gun Locker " + k)); }
        bind("clothing/Shop counter", "Shop", () -> city.wardrobe.clothingStaffed() ? null : "Nobody serving", () -> clothes(false));
        solo("clothing/Fitting room mirror", "Try on", null, () -> wardrobeMenu(true));
        solo("clothing/Salon chair", "Haircut", () -> city.wardrobe.stylistIn() ? null : "The stylist isn't in.", this::salon);
        bind("clothing/Tattoo counter", "Tattoos", () -> city.wardrobe.stylistIn() ? null : "The artist isn't in.", this::tattoos);
        bind("hospital/Medical supply cabinet", "Check", null, () -> say("Medical supplies", "Trauma kits in stock: " + city.stores.get("clinic").stock("trauma_kit") + ". Only medical responders on a call take them."));
        bind("police/Front desk", "Talk", null, () -> frontDesk(DevCity.CITY, "officer"));
        bind("townpolice/Front desk", "Talk", null, () -> frontDesk(DevCity.TOWN, "townOfficer"));
        bind("police/Mess table", "Eat", () -> city.law.state == dark.law.CityLaw.State.INCARCERATED ? null : "Meals are for inmates.", this::jailMeal);
        bind("police/Maintenance hatch", "Loosen", () -> city.law.state == dark.law.CityLaw.State.INCARCERATED ? null : "A sturdy vent grate.", this::hatch);
        bind("prison/Mess table", "Eat", () -> city.law.state == dark.law.CityLaw.State.INCARCERATED && city.law.facility.equals("prison") ? null : "Meals are for inmates.", this::jailMeal);
        bind("prison/Workshop bench", "Work", () -> city.law.state == dark.law.CityLaw.State.INCARCERATED && city.law.facility.equals("prison") ? null : "The inmates' workshop.", () -> result(city.law.startLabor(), null));
        bind("prison/Laundry cart", "Inspect", () -> city.law.state == dark.law.CityLaw.State.INCARCERATED && city.law.facility.equals("prison") ? null : "A cart of prison laundry.", this::laundry);
        bind("prison/Intake desk", "Talk", null, this::prisonDesk);
        bind("commercial/Shop counter", "Manage", () -> city.leases.unit("commercial") != null && city.leases.unit("commercial").tenant == city.me ? null : "You don't lease this storefront.", this::storefront);
        bind("warehouse/Dispatch desk", "Deal", null, this::warehouse);
        bind("clubhouse/Office desk", "Books", () -> city.roles.can(city.me, Roles.Role.MAFIA, "distribution") ? null : "Private. The Boss's desk.", this::treasury);
        bind("clubhouse/Card table", "Sit in", () -> city.roles.has(city.me, Roles.Role.MAFIA) ? null : "A private card game. Members only.", this::familyTable);
        bind("union/Reception desk", "Talk", () -> city.roles.has(city.me, Roles.Role.UNION) ? null : "Members' business. Ask the steward about joining.", this::unionDesk);
        bind("union/Notice board", "Read", null, this::unionBoard);
        for (Leases.Unit u : city.leases.units.values()) {
            if (u.wardrobe != null) u.wardrobe.service = new Svc("Change", () -> access(u), () -> homeMenu(u), true);
            Furniture locker = CityFixtures.FURNITURE.get(u.id + "/Storage locker");
            if (locker != null) locker.service = new Svc("Open", () -> access(u), () -> unitLocker(u), true);
            if (u.bed != null) u.bed.service = new BedSvc(u);
        }
        doorAccess();
        city.smart.bind();
        city.storage.bind();
    }
    final class Register implements Furniture.Service {
        final Furniture.Service shop;
        final String id;
        Register(Furniture.Service shop, String id) { this.shop = shop; this.id = id; }
        @Override public boolean alone(Furniture f, String action) { return shop.alone(f, action); }

        /** Chris: only there while he's holding something he hasn't paid for. */
        private List<Option> pay(Actor actor, Furniture f, List<Option> was) {
            if (actor == g.player && city.smart.counters.place(f, actor) >= 0) return List.of(Option.on("unqueue", "Leave line", 16, g.cfg.interactRange + 1));
            if (actor != g.player || city.smart.shelves.basket(actor, id) == 0) return was;
            String why = city.smart.wrecked(f) ? "Broken" : staffedOr(id);
            var l = new ArrayList<>(was); l.add(Option.when(why == null, "pay", "Pay", 16, why, g.cfg.interactRange + .4f)); return l;
        }
        boolean focused(Furniture f) {
            float w = f.facing % 2 == 0 ? f.width() : f.depth();
            float d = f.facing % 2 == 0 ? f.depth() : f.width();
            float u = rpg.render.Props.registerX(w), v = rpg.render.Props.registerZ(d);
            float cos = (float)Math.cos(f.yaw()), sin = (float)Math.sin(f.yaw());
            float x = f.x + u * cos + v * sin, z = f.z - u * sin + v * cos;
            float y = f.floor + Furniture.COUNTER_TOP + 0.17f;
            var p = g.player;
            float dx = x - p.x, dy = y - p.eyeY(), dz = z - p.z;
            float range = (float)Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (range > 2.15f) return false;
            // Project onto the camera ray in model space. Keep the same tolerance at every zoom.
            var cam = g.controller;
            float t = (x - cam.cx) * cam.fx + (y - cam.cy) * cam.fy + (z - cam.cz) * cam.fz;
            float rx = cam.cx + cam.fx * t - x, rz = cam.cz + cam.fz * t - z;
            if (t <= 0 || Math.abs(rx * cos - rz * sin) > 0.60f
                    || Math.abs(rx * sin + rz * cos) > (f.drawerBundles >= 0 ? 0.56f : 0.36f)
                    || Math.abs(cam.cy + cam.fy * t - y) > 0.32f) return false;
            var hit = g.vox.ray(p.x, p.eyeY(), p.z, dx, dy, dz, range, false, false);
            return !hit.hit || hit.dist >= range - 0.18f;
        }

        @Override public List<Option> options(Rpg game, Actor actor, Furniture f) {
            if (actor != g.player || !focused(f)) return pay(actor, f, shop.options(game, actor, f));
            var store = city.stores.get(id);
            if (!store.drawerOpen) {
                var list = new ArrayList<>(pay(actor, f, shop.options(game, actor, f)));
                list.add(Option.on("openTill", "Open till", 6, g.cfg.interactRange));
                return list;
            }
            var list = new ArrayList<Option>();
            if (store.bundles() > 0) list.add(Option.on("grabCash", "Steal cash", 18, g.cfg.interactRange));
            list.add(Option.on("closeTill", "Close till", 6, g.cfg.interactRange));
            return list;
        }

        @Override public Result perform(Rpg game, Actor actor, Furniture f, String action, long req) {
            if (action.equals("pay")) {
                if (actor != g.player || city.smart.wrecked(f)) return Result.no("Broken");
                if (city.smart.shelves.basket(actor, id) == 0) return Result.no("Nothing to pay for");
                String no = city.smart.instant ? city.smart.shelves.pay(id) : city.smart.counters.join(f, null); return no == null ? Result.ok() : Result.no(no);
            }
            if (action.equals("unqueue")) { city.smart.counters.leave(f, actor); return Result.ok(); }
            // Chris: the menu waits its turn as well. You could order over somebody's shoulder with the clerk out in the stockroom
            if (action.equals("svc") && actor == g.player && !city.smart.instant) { String no = city.smart.counters.join(f, () -> shop(id)); return no == null ? Result.ok() : Result.no(no); }
            if (!action.equals("openTill") && !action.equals("grabCash") && !action.equals("closeTill"))
                return shop.perform(game, actor, f, action, req);
            if (actor != g.player || !focused(f)) return Result.no("Face the till");
            var store = city.stores.get(id);
            if (store.drawerOpen == action.equals("openTill")) return Result.no("Too late");
            String why = till(actor, f, store, action);
            return why == null ? Result.ok() : Result.no(why);
        }
    }

    /**
     * The till, worked by anyone stood at it (the player through the register's options, a robber through their run):
     * "openTill", "grabCash" (one bundle into their pocket) or "closeTill", with the hand going to the drawer or the
     * bundle and the drawer moving with it. Null when done, otherwise why not.
     */
    public String till(Actor actor, Furniture f, Stores.Store store, String action) {
        int cashSlot = store.bundles() - 1;
        if (action.equals("grabCash")) {
            if (!store.drawerOpen) return "Till's shut";
            String why = grabCash(actor, store, f);
            if (why != null) return why;
        } else store.drawerOpen = action.equals("openTill");
        float u = rpg.render.Props.registerX(f.facing % 2 == 0 ? f.width() : f.depth());
        float v = rpg.render.Props.registerZ(f.facing % 2 == 0 ? f.depth() : f.width());
        if (action.equals("grabCash")) {
            // Aim at the original slot even when pocket capacity leaves a partial bundle.
            f.reach(actor, g.time, Actor.Reach.CASH, u + (cashSlot - 2) * 0.154f,
                    Furniture.COUNTER_TOP + 0.135f, v - 0.35f);
        } else {
            f.reach(actor, g.time, store.drawerOpen ? Actor.Reach.DRAWER_PULL : Actor.Reach.DRAWER_PUSH,
                    u, Furniture.COUNTER_TOP + 0.07f, v - 0.53f);
        }
        f.animateDrawer(g.time, actor.reachKind);
        syncDrawer(f, store);
        return null;
    }
    /** A store's till (its register furniture), or null where the store has none. */
    public Furniture tillOf(String store) {
        for (var e : CityFixtures.FURNITURE.entrySet()) if (e.getValue().service instanceof Register r && r.id.equals(store)) return e.getValue();
        return null;
    }
    /** The shop this one's working in right now, if it's got a till they could open (null: no shop, or no till). */
    public Stores.Store minding(rpg.ai.Npc n) {
        for (var f : CityFixtures.FURNITURE.values()) if (f.service instanceof Register r) {
            var s = city.stores.get(r.id); var p = DevCity.placeOrNull(r.id);
            if (s != null && p != null && p.inside(n.x, n.z) && city.staffOf(s).contains(n.id)) return s;
        }
        return null;
    }
    /** One bundle out of the drawer and into the clerk's hand. It's still the shop's money till somebody takes it off them. */
    public long lift(Actor clerk, Furniture f, Stores.Store s) {
        s.reconcileDrawer(city.ledger.balance(s.account));
        int slot = s.bundles() - 1;
        if (slot < 0) return 0;
        long got = s.drawer[slot];
        s.drawer[slot] = 0;
        f.reach(clerk, g.time, Actor.Reach.CASH, rpg.render.Props.registerX(f.facing % 2 == 0 ? f.width() : f.depth()) + (slot - 2) * 0.154f,
                Furniture.COUNTER_TOP + 0.135f, rpg.render.Props.registerZ(f.facing % 2 == 0 ? f.depth() : f.width()) - 0.35f);
        f.animateDrawer(g.time, clerk.reachKind);
        syncDrawer(f, s);
        return got;
    }
    /** It didn't leave the shop after all. */
    public void putBack(Stores.Store s, long held) { if (held > 0) s.depositCash(held); }
    /** Handed over at gunpoint: what they can carry goes, the rest goes back in the drawer. Returns what went. */
    public long handOver(Stores.Store s, long held) {
        long room = Math.max(0, city.money.pocketMax - city.money.pocketOf(city.me)), take = Math.min(held, room);
        var paid = take <= 0 ? null : city.money.pay(s.account, city.me, take, Money.Route.POCKET, "the " + s.name + "'s till, at gunpoint", city.ledger.newEvent(), false);
        long went = paid != null && paid.ok() ? paid.moved() : 0;
        putBack(s, held - went);
        robbedAt.put(s.id, g.state.minutes);
        g.state.commit("RegisterRobbed", city.me, s.clerk, DevCity.CITY, 0, "$" + went + " handed over at the " + s.name);
        return went;
    }
    /**
     * Where someone stands to work a till: level with the register, a step off the counter - on its drawer's side first
     * (the staff's), then the customers' (where the drawer side has no floor to stand on).
     */
    public float[] tillStand(Furniture f) {
        float w = f.facing % 2 == 0 ? f.width() : f.depth(), d = f.facing % 2 == 0 ? f.depth() : f.width();
        float u = rpg.render.Props.registerX(w);
        float cos = (float) Math.cos(f.yaw()), sin = (float) Math.sin(f.yaw());
        for (float v : new float[]{rpg.render.Props.registerZ(d) - 0.95f, rpg.render.Props.registerZ(d) + 0.95f}) {
            float x = f.x + u * cos + v * sin, z = f.z - u * sin + v * cos;
            if (g.vox.navigation.validPoint(x, f.floor, z, door -> true)) return new float[]{x, z};
        }
        return new float[]{f.x, f.z};
    }

    void syncDrawer(Furniture f, Stores.Store store) {
        store.reconcileDrawer(city.ledger.balance(store.account));
        int count = store.drawerOpen ? store.bundles() : -1;
        if (f.drawerBundles != count) { f.drawerBundles = count; f.drawKey = null; }
    }

    public void updateRegister() {
        Furniture f = CityFixtures.FURNITURE.get("store/Store counter");
        if (f != null && f.service instanceof Register register) syncDrawer(f, city.stores.get(register.id));
    }
    /** Pockets an item off a store's shelf: the stock goes, the store's manager is the victim, whoever sees it remembers. */
    public String shoplift(String storeId) {
        Stores.Store s = city.stores.get(storeId);
        for (String sku : new String[]{"sandwich", "soda", "chips", "coffee", "donut"}) {
            Stores.Line l = s.line(sku);
            if (l == null || l.qty <= 0 || l.def() == null) continue;
            l.qty--;
            ItemStack item = new ItemStack(l.def(), 1, s.clerk, true, 0);
            g.state.mint(l.def(), 1);
            if (!g.player.store(item)) g.objects.drop(item, g.player.x, g.player.y, g.player.z);
            Furniture shelf = null; for (var e : CityFixtures.FURNITURE.entrySet()) if (e.getKey().startsWith("store/Store shelves")) { shelf = e.getValue(); break; }
            int seen = g.law.crime(g.player, "THEFT", s.clerk, (int) l.price, shelf, g.state.newRequestId());
            g.state.commit("Shoplifted", city.me, 0, DevCity.CITY, 0, l.name() + " from " + s.name + (seen > 0 ? " (seen)" : " (unseen)"));
            city.say("You slip a " + l.name().toLowerCase() + " into your pocket.");
            return null;
        }
        return "Nothing to take";
    }
    /** When (world minutes) each store's till was last robbed: the staff will not serve the robber for a day after. */
    final java.util.Map<String, Double> robbedAt = new java.util.HashMap<>();
    static final double REFUSE_AFTER_ROBBERY = 24 * 60;
    /** Why the staff will not sell to the player right now: a robbery in progress (a weapon out at the counter) or just past. */
    String refusal(Stores.Store s) {
        Double at = robbedAt.get(s.id);
        if (at != null && g.state.minutes - at < REFUSE_AFTER_ROBBERY) return "They won't serve you";
        if (city.loadout.drawn() != null && !g.player.sheathed) return "Put the gun away";
        return null;
    }
    /** Whether they're already on the books for holding this place up, just now. */
    private boolean sameJob(Actor a, Stores.Store s) {
        for (var in : city.enforcement.incidents.values()) if (in.kind.equals("ROBBERY") && in.truth() == a.id && (in.victim == s.clerk || in.victim == s.manager) && g.state.minutes - in.minutes < 15) return true;
        return false;
    }
    private String grabCash(Actor a, Stores.Store s, Furniture f) {
        s.reconcileDrawer(city.ledger.balance(s.account));
        int slot = s.bundles() - 1;
        if (slot < 0) return "Till's empty";
        long who = a == g.player ? city.me : a.id;
        long take = Math.min(s.drawer[slot], city.money.pocketMax - city.money.pocketOf(who));
        if (take <= 0) return "Pockets full";
        var out = city.money.pay(s.account, who, take, Money.Route.POCKET, "cash from the " + s.name + "'s till", city.ledger.newEvent(), false);
        if (!out.ok()) return out.message();
        s.drawer[slot] -= (int)out.moved();
        // a gun out makes it a robbery, and it's the one robbery however many handfuls it takes
        boolean armed = a.main() != null && !a.sheathed && dark.item.CityItems.firearm(a.main());
        int seen = armed && sameJob(a, s) ? 0 : g.law.crime(a, armed ? "ROBBERY" : "THEFT", s.clerk, (int) out.moved(), f, g.state.newRequestId());
        g.state.commit("RegisterRobbed", who, 0, DevCity.CITY, 0, "$" + out.moved() + " from " + s.name + (seen > 0 ? " (seen)" : " (unseen)"));
        if (a == g.player) robbedAt.put(s.id, g.state.minutes);
        return null;
    }
    String access(Leases.Unit u) { return u.access(city.me) ? null : "Not your home"; }
    String staffedOr(String store) { return city.staffed(city.stores.get(store)) ? null : "Nobody serving"; }

    /** A unit's bed: the tenant and roommates sleep in it (sleeping advances only the world clock, never jail time). */
    final class BedSvc implements Furniture.Service {
        final Leases.Unit u;
        BedSvc(Leases.Unit u) { this.u = u; }
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) { return List.of(); }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            if (!action.equals("sleep") || a != g.player || city.smart.instant || !u.access(a.id) || f.sleepRefusal(g, a) != null) return null;
            city.smart.work(f, () -> g.ui.openScreen(new dark.ui.BedScreen(g, f)));
            return Result.ok();
        }
        @Override public String sleepRefusal(Rpg g, Actor a, Furniture f) { return u.access(a.id) ? "" : "Not your bed"; }
    }

    // ------------------------------------------------------------------ dialog helpers
    /** Where pages go instead of a dialog while the phone shows them (null: as a dialog). */
    public java.util.function.Consumer<Dialog> sink;
    void open(Dialog d) { if (sink != null) sink.accept(d); else if (g.ui != null) g.ui.dialog(d); }
    /** The first page an action would open, taken instead of shown (the phone draws it itself). */
    public Dialog capture(Runnable action) {
        var was = sink; Dialog[] got = {null};
        sink = d -> { if (got[0] == null) got[0] = d; };
        try { action.run(); } finally { sink = was; }
        return got[0];
    }
    // the town portal's read models, for the phone
    public void opportunitiesView() { opportunities(); }
    public void journalView() { journal(); }
    public void financesView() { finances(); }
    public void characterView() { character(); }
    public void legalView() { legal(); }
    public void marketPage() { if (city.market.discovered() > 0) marketView(); else open(new Dialog("Market", "No market contacts yet.")); }
    public void dutyView() { duty(); }
    /** A line spoken on a call, as a page (in the phone when it's open, otherwise a dialog). */
    public void phonePage(String who, String line) { open(new Dialog(who, line).closeChoice("Hang up", () -> city.phone.decline())); }
    /** What a contact says when called. */
    public String phoneLine(Npc n) { return dark.ai.GangTalk.say(g, n, city.relations.kind(n.id) == dark.social.Relations.Kind.STRANGER ? "Hello? Who's this?" : "Hey. What's up?") + " " + dark.ai.GangTalk.say(g, n, smallTalk(n)); }
    private void result(String refusal, String ok, Runnable then) { result(refusal, ok); if (refusal == null) then.run(); }
    public void show(Dialog d) { open(d); }
    public void say(String who, String text) {
        Npc n = city.klasp.social.talkingTo();
        if (n != null && n.name.equals(who)) { tell(n, text); return; }
        open(new Dialog(who, text).closeChoice("Close", () -> {}));
    }
    public void result(String refusal, String ok) { if (refusal != null) city.notices.refuse(refusal); else if (ok != null) city.notices.post(ok); }   // the chat box is gone, sayin' it there was talkin' to nobody

    // ------------------------------------------------------------------ the ATM
    public void atm() {
        // In the world, the cabinet opens its own period terminal. Dialogs remain the phone and
        // headless/test fallback, while every transfer still uses Money's authoritative account rules.
        if (sink == null && g.ui != null) { g.ui.openScreen(new dark.ui.AtmScreen(g)); return; }
        long me = city.me; var m = city.money;
        String text = balances();
        if (!m.checkingOpen(me)) { say("ATM", text + "   No account on this card. The teller at Island Trust opens one, 9 to 5."); return; }
        Dialog d = new Dialog("ATM", text);
        d.choice("Deposit", () -> amounts("Deposit", m.pocketOf(me), a -> m.deposit(me, a), this::atm));
        d.choice("Withdraw", () -> amounts("Withdraw", m.checkingOf(me), a -> m.withdraw(me, a), this::atm));
        if (m.savingsUnlocked(me)) d.choice("To Savings", () -> amounts("To Savings", m.checkingOf(me), a -> m.toSavings(me, a), this::atm));
        if (m.claimsOf(me) > 0) d.choice("Collect $" + m.claimsOf(me), () -> { long got = m.collectClaims(me); if (got == 0) city.notices.refuse("Wallet full"); atm(); });
        d.closeChoice("Done", () -> {});
        open(d);
    }
    private String balances() {
        long me = city.me; var m = city.money;
        return "Cash $" + m.pocketOf(me) + " (max $" + m.pocketMax + ")   Checking " + (m.checkingOpen(me) ? "$" + m.checkingOf(me) : "not open")
                + "   Savings " + (m.savingsUnlocked(me) ? "$" + m.savingsOf(me) : "not open") + (m.claimsOf(me) > 0 ? "   Waiting payments $" + m.claimsOf(me) : "") + (m.owes(me) > 0 ? "   Fees owed $" + m.owes(me) : "");
    }
    void amounts(String verb, long max, java.util.function.LongFunction<Money.Outcome> op, Runnable back) {
        Dialog d = new Dialog(verb, "Choose an amount (available $" + max + ").");
        for (long a : new long[]{20, 50, 100, 250, 500, 1000, 5000}) if (a <= max) d.choice(verb + " $" + a, () -> { done(op.apply(a)); back.run(); });
        if (max > 0) d.choice(verb + " all ($" + max + ")", () -> { done(op.apply(max)); back.run(); });
        d.choice("Back", back);
        open(d);
    }
    private void done(Money.Outcome o) { result(o.ok() ? null : o.message(), o.ok() ? o.message() : null); }

    // ------------------------------------------------------------------ the bank
    /** Why nobody's serving at the bank, or null. */
    String noTeller() {
        double hour = g.state.hourOfDay();
        if (hour < 9 || hour >= 17) return "Open 9 to 5";
        var p = DevCity.placeOrNull("bank");
        boolean in = p != null && Residents.IDS.values().stream().anyMatch(id -> g.actor(id) instanceof Npc n && n.routine != null && n.routine.job().equals("teller") && n.alive && n.routine.onShift(hour) && p.inside(n.x, n.z) && !g.law.inCustody(n)
                && n.goal != rpg.ai.Brain.Goal.FLEE && n.goal != rpg.ai.Brain.Goal.HIDE && n.goal != rpg.ai.Brain.Goal.FIGHT);
        return in ? null : "Nobody serving";
    }
    void bank() {
        long me = city.me; var m = city.money;
        Dialog d = new Dialog("Island Trust", balances());
        if (!m.checkingOpen(me)) d.choice("Open Checking, $" + m.checkingFee, () -> confirm("Open Checking?", "A one-time $" + m.checkingFee + " fee, in cash. No limit on the balance and nothing to pay after that.", () -> m.openChecking(me)));
        else {
            d.choice("Deposit", () -> amounts("Deposit", m.pocketOf(me), a -> m.deposit(me, a), this::bank));
            d.choice("Withdraw", () -> amounts("Withdraw", m.checkingOf(me), a -> m.withdraw(me, a), this::bank));
            if (!m.savingsUnlocked(me)) d.choice("Open Savings, $" + m.savingsOpening, () -> confirm("Open Savings?", "$" + m.savingsOpening + " moves over from Checking and stays yours. Nobody can touch Savings, and you can't spend straight from it. Taking money out is done here, at the counter.", () -> m.openSavings(me)));
            else {
                d.choice("To Savings", () -> amounts("To Savings", m.checkingOf(me), a -> m.toSavings(me, a), this::bank));
                d.choice("From Savings", () -> amounts("From Savings", m.savingsOf(me), a -> m.fromSavings(me, a), this::bank));
            }
        }
        if (m.owes(me) > 0) d.choice("Fees $" + m.owes(me), () -> settle(this::bank));
        if (m.claimsOf(me) > 0 && m.checkingOpen(me)) d.choice("Collect $" + m.claimsOf(me), () -> { if (m.collectClaims(me) == 0) city.notices.refuse("Wallet full"); bank(); });
        d.closeChoice("Done", () -> {});
        open(d);
    }
    private void confirm(String title, String text, java.util.function.Supplier<Money.Outcome> op) {
        Dialog d = new Dialog(title, text);
        d.choice("Confirm", () -> { String no = noTeller(); if (no != null) city.notices.refuse(no); else { done(op.get()); bank(); } });
        d.choice("Not now", this::bank);
        open(d);
    }
    /** Unpaid fees, off Checking: all of it or as much as they fancy. */
    private void settle(Runnable back) { long me = city.me; var m = city.money; amounts("Pay", Math.min(m.owes(me), m.checkingOf(me)), a -> m.payDebts(me, a), back); }

    // ------------------------------------------------------------------ the notice board
    void noticeBoard() {
        Dialog d = new Dialog("Notice board", "Work and opportunities posted on the square. Speak to the person named to take one up.");
        for (Roles.Offer o : city.roles.offers.values()) if (o.discover().contains("notice")) {
            Roles.Stage st = city.roles.stage(city.me, o.id());
            d.choice(o.role().title() + ": " + o.obligations() + " - " + city.roles.giverName(o) + (st == null ? "" : " [" + st.name().toLowerCase() + "]"), () -> { city.roles.discover(city.me, o.id(), "the notice board"); noticeBoard(); });
        }
        d.choice("Odd jobs", () -> city.notices.post("Odd jobs: Omar at the fountain, Lena at the diner"));
        d.choice("Rooms to rent", () -> city.notices.post("Apartments: south of the square"));
        d.closeChoice("Done", () -> {});
        open(d);
    }

    // ------------------------------------------------------------------ shops
    // KLASP's specials open the same counters a staffed service point does (one commerce path)
    public void openStore(String storeId) { shop(storeId); }
    public void openGunCounter() { gunCounter(); }
    public void openClothes() { clothes(false); }

    void shop(String storeId) {
        Stores.Store s = city.stores.get(storeId);
        // the counter's own screen (the menu, the item, the sale); a dialog only where there is no screen to show it on
        if (sink == null && g.ui != null) { g.ui.openScreen(new dark.ui.CounterScreen(g, storeId)); return; }
        Dialog d = new Dialog(s.name, "What'll it be? (Cash $" + city.money.pocketOf(city.me) + ")");
        for (Stores.Line l : s.lines.values()) {
            if (l.def() == null) continue;
            d.choice(l.name() + " - $" + city.stores.quote(s, city.me, l, 1) + (l.qty > 0 ? " (" + l.qty + " left)" : " (sold out)"), () -> { result(buy(s, l.sku, 1), null); shop(storeId); });
        }
        d.closeChoice("Done", () -> {});
        open(d);
    }
    /** A personal purchase off a store's shelf: stock and money together, or neither. */
    public String buy(Stores.Store s, String sku, int n) {
        Stores.Line l = s.line(sku);
        if (l == null) return "Not sold here.";
        if (!s.machine() && !city.staffed(s)) return "Nobody serving";
        String refused = s.machine() ? null : refusal(s);
        if (refused != null) return refused;
        if (city.enforcement.restricted(s.id)) return "Closed by police";
        if (l.qty < n) return l.name() + " is sold out.";
        ItemDef d = l.def();
        if (CityItems.firearm(d)) { String room = city.loadout.room(d); if (room != null) return room + " (or have it kept in your Gunstore Locker)"; }
        long total = city.stores.quote(s, city.me, l, n);
        var out = city.money.retail(city.me, s.account, total, n + " " + l.name(), city.ledger.newEvent());
        if (!out.ok()) return out.message();
        if (out.account().equals(Money.pocket(city.me))) s.depositCash(total);
        city.stores.take(s, sku, n, total);
        if (CityItems.firearm(d)) for (int i = 0; i < n; i++) city.loadout.bought(d);
        else g.give(g.player, d, n * d.box);
        g.state.commit("Purchase", city.me, 0, DevCity.CITY, 0, n + " " + l.name() + " at " + s.name + " $" + total);
        return null;
    }
    /** the store's appraisal: each thing carried, its condition and the store's offer, or why there is none. */
    void pawnCounter() {
        var P = city.pawn;
        java.util.List<String> labels = new java.util.ArrayList<>(); java.util.List<Runnable> acts = new java.util.ArrayList<>();
        for (ItemStack s : P.carried()) {
            String why = P.ineligible(s);
            String label = (s.amount > 1 ? s.amount + " x " : "") + s.def.name;
            if (why != null) { if (!s.stolen && s.def.value > 0 && !CityItems.firearm(s.def) && labels.size() < 12) { labels.add(label + " - " + why); acts.add(this::pawnCounter); } continue; }
            var q = P.quote(s);
            labels.add(label + " (condition " + q.condition() + ") - offer $" + q.offer()); acts.add(() -> pawnSale(s));
        }
        Dialog d = new Dialog("Appraisal", labels.isEmpty() ? "You have nothing the store would buy."
                : "The store pays 60% of what something's worth in the condition it's in. Offers stand for an hour. (Till $" + city.ledger.balance(city.stores.get(P.store).account) + ")");
        for (int i = 0; i < labels.size(); i++) d.choice(labels.get(i), acts.get(i));
        d.closeChoice("Never mind", () -> {});
        open(d);
    }
    void pawnSale(ItemStack s) {
        var q = city.pawn.quote(s);
        if (q == null) { pawnCounter(); return; }
        Dialog d = new Dialog("Sell " + s.def.name + "?", "$" + q.offer() + " for " + (s.amount > 1 ? s.amount + " " : "the ") + s.def.name + ". How do you want it paid?");
        d.choice("Cash", () -> { result(city.pawn.sell(s, Money.Route.POCKET), "You sell the " + s.def.name.toLowerCase() + " for $" + q.offer() + "."); pawnCounter(); });
        d.choice("Checking", () -> { result(city.pawn.sell(s, Money.Route.CHECKING), "You sell the " + s.def.name.toLowerCase() + " for $" + q.offer() + "."); pawnCounter(); });
        d.closeChoice("Keep it", () -> {});
        open(d);
    }
    /** The used shelf: finite, each at its resale price plus sales tax. */
    void usedShelf() {
        Dialog d = new Dialog("Used goods", "Secondhand, as it comes. Sales tax is added at the till.");
        for (var u : new java.util.ArrayList<>(city.pawn.shelf))
            d.choice(dark.econ.Pawn.name(u) + " (condition " + u.condition + ") - $" + u.price + (u.amount > 1 ? "  (" + u.amount + " left)" : ""), () -> { result(city.pawn.buy(u), "You buy the used " + dark.econ.Pawn.name(u).toLowerCase() + "."); if (!city.pawn.shelf.isEmpty()) usedShelf(); });
        d.closeChoice("Done", () -> {});
        open(d);
    }
    void gunCounter() {
        // a temporary local restriction after a significant incident: the gun counter closes for a while
        if (city.enforcement.restricted("gunstore")) { open(new Dialog("Gunstore", "Closed by police order after a serious incident. Try again in a couple of hours.").closeChoice("OK", () -> {})); return; }
        // the Gunstore's own screen: buy, ammunition, modify and finish
        if (g.ui != null) g.ui.openScreen(new dark.ui.GunstoreScreen(g));
    }
    void gunLocker(rpg.objects.Container locker, String title) {
        int back = city.loadout.reclaim(locker);
        if (back > 0) city.notices.post(back == 1 ? "Returned: 1 gun" : "Returned: " + back + " guns");
        if(g.ui!=null) g.ui.openScreen(new dark.ui.LockerScreen(g,locker,title));
    }

    // ------------------------------------------------------------------ clothes, salon, tattoos, wardrobe
    /** The clothing store's rails, on the clothes screen (the counter and the fitting room alike). */
    void clothes(boolean wear) { if (g.ui != null) g.ui.openScreen(new dark.ui.ClothesScreen(g, true)); }
    /** The wardrobe at home (or the fitting room in the store): the clothes screen. */
    void wardrobeMenu(boolean fitting) {
        String why = city.wardrobe.changeRefusal();
        if (why != null) { city.notices.refuse(why); return; }
        if (!fitting) { int put = city.wardrobe.putAway(); if (put > 0) city.notices.post("Put away: " + put + (put == 1 ? " garment" : " garments")); }
        if (g.ui != null) g.ui.openScreen(new dark.ui.ClothesScreen(g, fitting));
    }
    static final String[] NAMES = {"Everyday", "Work", "Night out", "Weekend", "Smart", "Casual", "Sporty", "Low profile", "Formal", "Favourite"};
    public static String nextName(String was) { for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equals(was)) return NAMES[(i + 1) % NAMES.length]; return NAMES[0]; }
    void salon() {
        var sal = Data.obj("salon");
        Dialog d = new Dialog("Salon", "Supplies left: " + city.wardrobe.salonSupply + ". (Your hair now: " + g.player.look.hairName() + ")");
        for (var h : Data.list(sal, "hairstyles")) { int id = (int) Data.lng(h, "id", 0); long price = Data.lng(h, "price", 25); String name = Data.str(h, "name", "?");
            d.choice("Haircut: " + name + " - $" + price, () -> { result(city.wardrobe.salon("hair", id, price, "haircut (" + name + ")"), "The stylist gets to work. New look: " + name + "."); salon(); }); }
        for (var h : Data.list(sal, "dyes")) { int id = (int) Data.lng(h, "id", 0); long price = Data.lng(h, "price", 30); String name = Data.str(h, "name", "?");
            d.choice("Dye: " + name + " - $" + price, () -> { result(city.wardrobe.salon("dye", id, price, "hair dye (" + name + ")"), "Your hair is now " + name.toLowerCase() + "."); salon(); }); }
        d.closeChoice("Done", () -> {});
        open(d);
    }
    void tattoos() {
        Dialog d = new Dialog("Tattoo counter", "Designs go on bare skin and last for good.");
        for (var t : Data.list(Data.obj("salon"), "tattoos")) { String id = Data.str(t, "id", "?"), name = Data.str(t, "name", "?"); long price = Data.lng(t, "price", 80);
            d.choice(name + " - $" + price, () -> { result(city.wardrobe.tattoo(id, price, name + " tattoo"), "It stings, but it looks great: " + name + "."); tattoos(); }); }
        d.closeChoice("Done", () -> {});
        open(d);
    }

    public void jewelry() {
        if (!city.staffed(city.stores.get("jeweler"))) { city.notices.refuse("Nobody serving"); return; }
        if (g.ui != null) g.ui.openScreen(new dark.ui.JewelryScreen(g));
    }

    // ------------------------------------------------------------------ home
    void homeMenu(Leases.Unit u) {
        var L = city.leases;
        Dialog d = new Dialog(u.name, (u.owned(city.me) ? "You own this home." + (city.bills.nextDue(u.id) > 0 ? " Bills next due " + Leases.clock(city.bills.nextDue(u.id)) + "." : "") + (city.bills.outstanding(city.me, u.id) > 0 ? " $" + city.bills.outstanding(city.me, u.id) + " owed in Bills." : "") + " "
                : u.tenant == city.me ? L.standing(u) + " " : "You live here with the tenant's permission. ")
                + (u.id.equals(L.safehouse) ? "This is your safehouse." : "") + " Wake after a death at: " + (L.wake == Leases.Wake.SAFEHOUSE ? "safehouse" : "hospital") + ".");
        d.choice("Clothes", () -> wardrobeMenu(false));
        if (u.tenant == city.me) {
            if (!u.id.equals(L.safehouse)) d.choice("Set safehouse", () -> { result(L.setSafehouse(u), u.name + " is now your safehouse."); homeMenu(u); });
            else d.choice("Clear safehouse", () -> { L.clearSafehouse(); homeMenu(u); });
            d.choice(L.wake == Leases.Wake.SAFEHOUSE ? "Wake: Safehouse" : "Wake: Hospital", () -> { L.wake = L.wake == Leases.Wake.SAFEHOUSE ? Leases.Wake.HOSPITAL : Leases.Wake.SAFEHOUSE; homeMenu(u); });
            if (!u.owned(city.me)) d.choice("Pay rent $" + u.rent, () -> { result(L.pay(u), "Rent paid until " + Leases.clock(u.due) + "."); homeMenu(u); });
            d.choice("Furnish", () -> furnish(u));
            for (long rm : u.roommates) d.choice("Evict " + g.nameOf(rm).split(" ")[0], () -> { if (g.actor(rm) instanceof Npc n) result(L.revoke(u, n), n.name + " will find somewhere else."); homeMenu(u); });
        }
        d.closeChoice("Done", () -> {});
        open(d);
    }
    void furnish(Leases.Unit u) {
        Dialog d = new Dialog("Furnish " + u.name, "Delivered by the General Store. Pieces in place: " + u.furnished.size() + "/4.");
        for (Leases.Piece p : Leases.CATALOG) d.choice(p.name() + " - $" + p.price(), () -> { result(city.leases.furnish(u, p), "The " + p.name().toLowerCase() + " is delivered."); furnish(u); });
        d.choice("Back", () -> homeMenu(u));
        open(d);
    }
    void unitLocker(Leases.Unit u) {
        if (u.locker == null) return;
        if (u.locker.owner != city.me) u.locker.owner = u.tenant;
        var sh = city.leases.validSafehouse();
        if (sh == u && (city.market.carried() > 0 || city.market.stored() > 0)) { packageLocker(u); return; }
        gunLocker(u.locker, u.name + " storage locker");
    }
    /** The safehouse locker's package shelf: store or take packages, the locker's capacity shown; then the rest. */
    void packageLocker(Leases.Unit u) {
        var mk = city.market;
        Dialog d = new Dialog(u.name + " storage locker", "Packages stored: " + mk.stored() + ". Free inventory cells: " + mk.freeCells() + ".");
        for (var c : mk.commodities.values()) {
            int have = mk.carried(c.id()), in = mk.stored(c.id());
            if (have > 0) d.choice("Store " + have + " " + c.name(), () -> { result(mk.store(c.id(), have, true), "Stored."); packageLocker(u); });
            if (in > 0) d.choice("Take " + in + " " + c.name() + " (" + in + " here)", () -> { result(mk.store(c.id(), in, false), "Taken."); packageLocker(u); });
        }
        d.choice("Guns and other belongings", () -> gunLocker(u.locker, u.name + " storage locker"));
        d.closeChoice("Close", () -> {});
        open(d);
    }

    void trade(dark.econ.Market.Dealer dealer) {
        new dark.ui.HaggleBoard(g, city, dealer, this::open).browse(true);
    }

    /** The phone's market view: reference values, the quotes you've seen (with times), contacts, events, results. */
    void marketView() {
        var mk = city.market;
        StringBuilder b = new StringBuilder();
        for (var c : mk.commodities.values()) b.append(c.name()).append(" ref. $").append(c.reference()).append("   ");
        b.append("\nCarried ").append(mk.carried()).append(", stored ").append(mk.stored());
        b.append("\nOrders completed ").append(mk.orders).append("   Bought ").append(mk.unitsBought).append(" ($").append(mk.expenditure).append("), sold ").append(mk.unitsSold).append(" ($").append(mk.revenue).append("), profit $").append(mk.realizedProfit).append(", lost ").append(mk.unitsLost);
        Dialog d = new Dialog("Market", b.toString());
        for (var dl : mk.dealers.values()) if (dl.discovered) d.choice("Contact: " + dl.name + " - " + dark.law.Enforcement.districtName(dl.district) + " (" + Math.round(dl.knownX) + ", " + Math.round(dl.knownZ) + ")", this::marketView);
        for (var q : mk.knownQuotes()) { var dl = mk.dealers.get(q.dealer); if (dl != null && dl.discovered) d.choice(String.format("%s @ %s: buy $%d / sell $%d (day %d)", mk.commodities.get(q.commodity).name(), dl.name, q.buy, q.sell, q.index + 1), this::marketView); }
        for (int i = mk.messages.size() - 1; i >= Math.max(0, mk.messages.size() - 6); i--) d.choice(mk.messages.get(i), this::marketView);
        back(d); open(d);
    }

    // ------------------------------------------------------------------ police, jail
    /** A police department's front desk: fines paid, surrender, recruitment (DevTown's sends its prisoners to DevCity's cells). */
    void frontDesk(String department, String officerKey) {
        var cases = city.law.casesAgainst(city.me);
        Dialog d = new Dialog(department + " Police - front desk", cases.isEmpty() ? "Nothing on file for you. Need something?" : "You have " + cases.size() + " open case(s)." + (DevCity.TOWN.equals(department) ? " Custody is served at the DevCity station." : ""));
        for (var c : cases) if (c.custody == 0 && c.fine > 0) d.choice("Fine $" + c.fine + ", " + String.join(", ", c.charges), () -> {
            Npc desk = Residents.IDS.containsKey(officerKey) && g.actor(Residents.id(officerKey)) instanceof Npc n ? n : null;
            Result r = desk == null ? Result.no("No one to take it.") : city.law.payFine(g.player, desk, g.state.newRequestId());
            result(r.rejected() ? r.reason() : null, "Fine paid. Case closed.");
        });
        for (var c : cases) if (c.custody > 0) d.choice("Turn yourself in", () -> { Npc desk = Residents.IDS.containsKey(officerKey) && g.actor(Residents.id(officerKey)) instanceof Npc n ? n : null; g.law.arrest(g.player, DevCity.CITY, desk); });
        if (city.money.owes(city.me) > 0) d.choice("Fees $" + city.money.owes(city.me), () -> settle(() -> frontDesk(department, officerKey)));
        d.choice("Join the force", () -> city.roles.discover(city.me, "police_job", "the front desk"));
        d.closeChoice("Done", () -> {});
        open(d);
    }
    /**
     * The staff and members' doors (access zones): each locked door names who it lets through. A refusal says
     * whose door it is, so a closed door is a fact about the place rather than a dead end.
     */
    void doorAccess() {
        java.util.function.BiConsumer<String, java.util.function.Function<rpg.actor.Actor, String>> rule = (key, f) -> {
            var d = CityFixtures.DOORS.get(key);
            if (d != null) { d.access = f; d.admits = id -> { var a = g.actor(id); return a != null && f.apply(a) == null; }; }
        };
        java.util.function.Function<rpg.actor.Actor, String> police = a -> member(a, Roles.Role.LAW_ENFORCEMENT) || a instanceof Npc n && (n.role == Npc.Role.OFFICER || n.role == Npc.Role.GUARD) ? null : "Police only";
        java.util.function.Function<rpg.actor.Actor, String> medical = a -> member(a, Roles.Role.MEDICAL_RESPONDER) || member(a, Roles.Role.LAW_ENFORCEMENT) ? null : "Staff only";
        for (String k : new String[]{"police/Booking door", "police/Sergeant's office door", "police/Cell block door", "townpolice/Chief's office door", "prison/Secure door", "prison/Loading door"}) rule.accept(k, police);
        rule.accept("hospital/Secure room door", medical);
        rule.accept("store/Stockroom door", a -> staff(a, "store") ? null : "Staff only");
        rule.accept("store/Service door", a -> staff(a, "store") ? null : "Staff only");
        rule.accept("union/President's office door", a -> member(a, Roles.Role.UNION) ? null : "Members only");
        rule.accept("restaurant/Office door", a -> member(a, Roles.Role.MAFIA) ? null : "Family only");
        // the social club's back rooms are the Family's own (built locked, they had no rule: the boss was shut out of his office)
        rule.accept("clubhouse/Office door", a -> member(a, Roles.Role.MAFIA) ? null : "Family only");
        rule.accept("clubhouse/Meeting room door", a -> member(a, Roles.Role.MAFIA) ? null : "Members only");
        rule.accept("clubhouse/Storeroom door", a -> member(a, Roles.Role.MAFIA) ? null : "Members only");
    }
    private boolean member(rpg.actor.Actor a, Roles.Role r) {
        if (a == g.player) return city.roles.has(city.me, r);
        return a instanceof Npc n && city.roles.has(n.id, r);
    }
    private boolean staff(rpg.actor.Actor a, String store) {
        var s = city.stores.get(store);
        if (s == null) return false;
        long id = a == g.player ? city.me : a.id;
        return s.clerk == id || s.manager == id || member(a, Roles.Role.SERVICE_WORKER) || member(a, Roles.Role.MERCHANT);
    }
    void jailMeal() {
        if (city.ledger.balance("pub:police") >= 5) city.ledger.transfer("pub:police", "ext:imports", 5, "jail meal", city.ledger.newEvent());
        city.needs.hunger = Math.max(0, city.needs.hunger - dark.item.CityItems.PLATE);
        city.say("You eat the jail food. It's filling, at least.");
    }
    /** The prison's designed way out: workshop duty gets an inmate near the cart that leaves by the loading door. */
    void laundry() {
        boolean duty = city.law.laborSessions > 0;
        Dialog d = new Dialog("Laundry cart", duty ? "The cart goes out through the loading door when it's full. Hiding under the sheets would take nerve - if the guard checks it, more time is added." : "Only inmates on workshop duty are let near the cart. Work a session in the workshop first.");
        if (duty) d.choice("Hide (risky)", () -> result(city.law.startEscape(), null));
        d.closeChoice("Leave it", () -> {});
        open(d);
    }
    void prisonDesk() {
        var law = city.law;
        String text = law.state == dark.law.CityLaw.State.INCARCERATED && law.facility.equals("prison")
                ? "Sentence left: " + (int) Math.ceil(law.sentenceLeft / 60) + " active minutes. Workshop credit so far: " + (int) law.credited + " s. Sleep earns no time off here."
                : "State Prison intake. Visitors aren't admitted past this desk.";
        Dialog d = new Dialog("State Prison - intake", text);
        d.closeChoice("Done", () -> {});
        open(d);
    }
    void hatch() {
        Dialog d = new Dialog("Maintenance hatch", "The grate's screws are loose. Working it free would take a while - and the guard looks over now and then. If you're caught, more time is added.");
        d.choice("Loosen it (risky)", () -> result(city.law.startEscape(), null));
        d.closeChoice("Leave it", () -> {});
        open(d);
    }

    // ------------------------------------------------------------------ business
    void storefront() {
        var s = city.stores.get("storefront");
        long till = city.ledger.balance("biz:storefront");
        Dialog d = new Dialog("Storefront", "Business account $" + till + ". " + (s == null ? "No stock lines yet." : stockLine(s)) + (s != null && s.manager == city.me ? "" : ""));
        if (s == null) d.choice("Open for business", () -> { openStorefront(); storefront(); });
        else {
            d.choice("Order stock", () -> orderMenu(s));
            d.choice("Set prices", () -> priceMenu(s));
            d.choice("Hire a worker", this::hireMenu);
            d.choice("Pay wages", () -> { result(payWorker(), null); storefront(); });
            d.choice("Invest $200", () -> { if (city.ledger.transfer(Money.pocket(city.me), "biz:storefront", 200, "owner's investment", city.ledger.newEvent())) city.say("Invested $200."); else city.notices.critical(city.ledger.lastRefusal); storefront(); });
            d.choice("Take profit", () -> { long take = Math.max(0, till - 200); if (take <= 0) city.notices.refuse("No profit yet"); else city.money.pay("biz:storefront", city.me, take, Money.Route.CHECKING, "business profit", city.ledger.newEvent(), true); storefront(); });
        }
        d.closeChoice("Done", () -> {});
        open(d);
    }
    String stockLine(Stores.Store s) { List<String> l = new ArrayList<>(); for (var x : s.lines.values()) l.add(x.name() + " " + x.qty + "@$" + x.price); return "Stock: " + String.join(", ", l) + ". Sales: " + s.sales + " ($" + s.revenue + ")."; }
    void openStorefront() {
        if (city.stores.get("storefront") != null) return;
        city.stores.addPlayerStore("storefront", "Your storefront", "biz:storefront", city.me);
        city.notices.post("Shop open: order stock, hire a worker");
    }
    void orderMenu(Stores.Store s) {
        Dialog d = new Dialog("Order stock", "Cost from the warehouse; delivery in about an hour and a half of game time. Business account $" + city.ledger.balance(s.account) + ".");
        for (var l : s.lines.values()) d.choice("Order 6 " + l.name() + " ($" + dark.econ.Stores.cost(l, 6) + ")", () -> { String why = city.stores.order(s, l.sku, 6, g.state.minutes); result(why, "Ordered. It will be delivered to the storefront."); orderMenu(s); });
        d.choice("Back", this::storefront);
        open(d);
    }
    void priceMenu(Stores.Store s) {
        Dialog d = new Dialog("Prices", "Merchants keep 20-35% over cost as a rule.");
        for (var l : s.lines.values()) { d.choice(l.name() + ": $" + l.price + " -> $" + (l.price + 1), () -> { l.price++; priceMenu(s); }); if (l.price > l.cost) d.choice(l.name() + ": $" + l.price + " -> $" + (l.price - 1), () -> { l.price--; priceMenu(s); }); }
        d.choice("Back", this::storefront);
        open(d);
    }
    void hireMenu() {
        Dialog d = new Dialog("Hire", "A worker keeps the counter on your storefront's shifts for $" + Stores.WAGE + " a day from the business account ($"
                + (Stores.WAGE + Math.round(Stores.WAGE * Roles.UNION_SHARE)) + " for a Union member, who earns 5% more; " + (int) (city.money.tax.incomeBp / 100) + "% income tax is withheld from either).");
        for (var e : Residents.IDS.entrySet()) if (g.actor(e.getValue()) instanceof Npc n && n.alive && city.roles.role(n.id) == Roles.Role.CIVILIAN)
            d.choice("Offer the job to " + n.name, () -> { result(city.stores.hire("storefront", n, city), n.name + " accepts and will keep your counter."); storefront(); });
        d.choice("Back", this::storefront);
        open(d);
    }
    String payWorker() { return city.stores.payWorkers("storefront", city); }
    void warehouse() {
        Dialog d = new Dialog("Supply Warehouse", "Gus runs imports for every shop in town. Stock in transit: " + city.stores.orders.size() + " order(s).");
        for (var o : city.stores.orders) d.choice(o.qty() + " " + o.sku() + " for " + o.store() + " (arrives " + Leases.clock(o.dueMinute()) + ")", () -> warehouse());
        d.closeChoice("Done", () -> {});
        open(d);
    }
    /** The Family's books at the social club (the Boss manages the organisation's own treasury, never anyone else's accounts). */
    void treasury() {
        var org = city.roles.org(city.me, Roles.Role.MAFIA);
        long t = city.ledger.balance(org.treasury);
        Dialog d = new Dialog(org.name + " - books", "Treasury $" + t + ". Distributions pay members from the treasury.");
        for (long m : org.members) if (m != city.me) d.choice("Pay " + g.nameOf(m) + " a $100 distribution", () -> { if (city.ledger.transfer(org.treasury, Money.pocket(m), 100, "distribution", city.ledger.newEvent())) city.say("Paid."); else city.notices.critical(city.ledger.lastRefusal); treasury(); });
        d.choice("Take your own $200 distribution", () -> { city.money.pay(org.treasury, city.me, 200, Money.Route.POCKET, "distribution", city.ledger.newEvent(), true); treasury(); });
        d.choice("Affiliate the Family with the diner", () -> result(city.roles.affiliate("diner"), "The diner now pays its dues to the Family."));
        d.closeChoice("Done", () -> {});
        open(d);
    }
    /** The Family's card table: its local priority (a control marker, 2.4.2) and the member's crew helper. */
    void familyTable() {
        var org = city.roles.org(city.me, Roles.Role.MAFIA);
        Dialog d = new Dialog(org.name, "Local priority: " + (org.territory == null ? "none" : DevCity.place(org.territory).name) + ". Business affiliation: " + (org.affiliation == null ? "none" : DevCity.place(org.affiliation).name)
                + ". Crew helper: " + (org.helper == 0 ? "none" : g.nameOf(org.helper)) + ". A marker sets where the Family's people work; it owns nothing.");
        d.choice("Make the basketball court the Family's priority", () -> result(city.roles.claimTerritory("court"), "The Family's people will work the court."));
        d.choice("Make the back alley the Family's priority", () -> result(city.roles.claimTerritory("alley"), "The Family's people will work the alley."));
        crewOrders(d);
        d.closeChoice("Done", () -> {});
        open(d);
    }
    /** The orders a commanding member may give their crew helper (2.2.6: follow, hold a post, deliver). */
    void crewOrders(Dialog d) {
        var org = city.roles.org(city.me);
        if (org == null || org.helper == 0) return;
        d.choice("Helper: follow me", () -> result(city.roles.command("follow", 0, null), "Your helper falls in behind you."));
        d.choice("Helper: keep watch at the court", () -> result(city.roles.command("staff", 0, "court"), "Your helper heads off to keep watch at the court."));
        d.choice("Helper: stand down", () -> result(city.roles.command("dismiss", 0, null), "Your helper stands down."));
    }
    /**
     * The Union Hall's reception desk: the treasury as members see it, the agreement's terms, and the
     * member's own standing. Representation and collective action are coordinated through the officers' missions.
     */
    void unionDesk() {
        var org = city.roles.org(city.me, Roles.Role.UNION);
        if (org == null) { say("Union Hall", "Members' business."); return; }
        var R = city.roles;
        int members = 0; for (long id : org.members) if (R.has(id, Roles.Role.UNION)) members++;
        Dialog d = new Dialog(org.name, "Members: " + members + ". Treasury: $" + city.ledger.balance(org.treasury) + ". No dues are taken from pay.");
        d.choice("The wage agreement: active members earn 5% more gross pay on eligible work, paid by the employer.", this::unionDesk);
        d.choice("Your standing: " + R.rankName(city.me, Roles.Role.UNION) + ", approval " + R.approval(city.me, Roles.Role.UNION) + (R.unionWage(city.me) ? ", earning the Union rate" : ", not earning the Union rate (suspended)"), this::unionDesk);
        // representation (Shop Steward and up): members' unpaid wage claims, taken to the employer
        var claims = R.memberClaims();
        if (R.can(city.me, Roles.Role.UNION, "represent")) {
            if (claims.isEmpty()) d.choice("Members' wage claims: none outstanding.", this::unionDesk);
            for (var c : claims) d.choice("Press " + R.payerName(c.source) + " to pay " + g.nameOf(c.resident) + " the $" + c.amount + " owed", () -> { result(R.represent(c), null); unionDesk(); });
        }
        // the President: assistance from the treasury, and a stoppage against an employer in a wage dispute
        if (R.can(city.me, Roles.Role.UNION, "treasury"))
            for (var c : claims) if (c.resident != city.me) d.choice("Assist " + g.nameOf(c.resident) + " from the treasury ($" + Math.min(100, c.amount) + ")", () -> { result(R.assist(c, 100), null); unionDesk(); });
        if (R.can(city.me, Roles.Role.UNION, "collective_action")) {
            if (R.stoppage != null) d.choice("Stoppage at the " + city.stores.get(R.stoppage.store).name + ": " + R.stoppage.participants.size() + " out until their wages are paid", this::unionDesk);
            else for (String st : R.disputes()) d.choice("Call a stoppage at the " + city.stores.get(st).name + " (willing members only)", () -> { result(R.callStoppage(st), null); unionDesk(); });
        }
        crewOrders(d);
        d.closeChoice("Done", () -> {});
        open(d);
    }
    void unionBoard() {
        say("Union notice board", "THE UNION - DevCity and DevTown. Every worker deserves fair pay. Members earn 5% more gross on eligible work, funded by the employer. No dues. Ask the steward at the desk about joining - you'll need a job first.");
    }

    // ------------------------------------------------------------------ the phone: one list, read-only finances, no teleports
    /** The phone: the active device comes out, unless it can't now (combat, pursuit, custody). */
    public void phone() {
        if (g.ui != null && g.ui.screen instanceof dark.ui.PhoneScreen) {
            if (g.ui.win==rpg.ui.Hud.Win.SCREEN) return;
            g.ui.closeAll();
        }
        String why = city.phone.blocked();
        if (why != null) { city.notices.refuse(why); return; }
        if (g.player.cs.draw > 0 || city.loadout.drawn() != null) city.loadout.holsterHand();
        if (city.hud != null) city.hud.moneyRequested = true;
        if (g.ui != null) g.ui.openScreen(new dark.ui.PhoneScreen(g, city, g.ui));
    }
    void back(Dialog d) { d.choice("Back", this::phone); }

    /** The electronics counter: the phones at their prices; a new one is bought, the old one kept. */
    void electronics() {
        var ph = city.phone;
        Dialog d = new Dialog("Electronics", "Phones. Your current phone stays yours; switch devices in Settings.");
        for (var m : dark.phone.Phone.Model.values()) {
            long owned = ph.devices.stream().filter(x -> x.model == m).count();
            d.choice(m.title + "  $" + String.format("%,d", m.price) + (owned > 0 ? "  (you own " + owned + ")" : ""), () -> {
                String why = ph.buy(m);
                if (why != null) city.notices.refuse(why); else city.notices.post("Bought: " + m.title);
                electronics();
            });
        }
        d.closeChoice("Done", () -> {});
        open(d);
    }

    /**
     * The Legal panel: what the resident has been told - their warrants, the fines they owe (payable from Checking,
     * a legal payment), the history of their cases, where officers are known to be searching, and each district's Heat in
     * words. Hidden evidence, undiscovered incidents and officers' positions never appear. An officer also sees the
     * department's open cases (authorised access).
     */
    void legal() {
        var e = city.enforcement;
        StringBuilder b = new StringBuilder();
        final String nl = "\n";
        b.append(city.formalName()).append(nl).append("Outstanding fines (bounty): $").append(e.bounty(city.me));
        int[] stars = e.hud();
        if (stars[0] > 0) b.append(nl).append("Police response: ").append(e.hudLabel());
        for (var w : e.warrantsFor(city.me)) b.append(nl).append("Warrant ").append(w.id).append(": ").append(w.status.toLowerCase().replace('_', ' '));
        for (String s : e.knownSearchAreas()) b.append(nl).append(s);
        for (int i = 0; i < dark.law.Enforcement.DISTRICTS.length; i++) b.append(i == 0 ? nl + "Heat: " : ", ").append(dark.law.Enforcement.DISTRICTS[i]).append(" ").append(e.heatWord(i));
        b.append(nl).append(String.format("Notoriety: %.0f (police), %.0f (public)", e.notorietyInstitutional, e.notorietyPublic));
        Dialog d = new Dialog("Legal", b.toString());
        for (var o : e.obligationsFor(city.me)) {
            if (o.kind.equals("FINE") && o.status.equals("OUTSTANDING"))
                d.choice("Pay fine " + o.id + " ($" + (o.amount - o.paid) + " owed) from Checking", () -> { String r = e.pay(o.id, g.state.newRequestId()); if (r != null) city.notices.refuse(r); else city.notices.post("Fine paid"); legal(); });
            else d.choice((o.kind.equals("FINE") ? "Fine $" + o.amount : "Custody " + o.amount + " min") + " - " + o.status.toLowerCase(), this::legal);
        }
        d.choice("Case history", () -> { Dialog h = new Dialog("Case history", e.history.isEmpty() ? "Nothing on record." : ""); var hs = e.history; for (int i = hs.size() - 1; i >= Math.max(0, hs.size() - 12); i--) h.choice(hs.get(i), this::legal); h.choice("Back", this::legal); open(h); });
        if (city.roles.has(city.me, Roles.Role.LAW_ENFORCEMENT)) d.choice("Department cases (Duty access)", () -> {
            Dialog h = new Dialog("Department cases", "Open incidents the department knows of.");
            for (var in : e.incidents.values()) {
                if (!in.discovered || in.pursuit == dark.law.Enforcement.Pursuit.RESOLVED) continue;
                StringBuilder s = new StringBuilder("#" + in.id + " " + city.law.offence(in.kind).label() + " (" + dark.law.Enforcement.districtName(in.district) + ", " + in.pursuit.name().toLowerCase() + ")");
                for (var l : in.links.values()) if (!l.cleared) s.append(" - ").append(g.nameOf(l.suspect)).append(": ").append(l.stage.name().toLowerCase().replace('_', ' '));
                h.choice(s.toString(), this::legal);
            }
            h.choice("Back", this::legal); open(h);
        });
        back(d); open(d);
    }
    void opportunities() {
        Dialog d = new Dialog("Opportunities", "What you've heard about. Roles are taken up in person, never from here.");
        for (Roles.Offer o : city.roles.known(city.me)) {
            Roles.Stage st = city.roles.stage(city.me, o.id());
            String why = city.roles.eligibility(city.me, o);
            d.choice(o.role().title() + " - " + city.roles.giverName(o) + " [" + st.name().toLowerCase() + "]" + (why == null ? "" : " - " + why), () -> say(o.role().title(), "Pay: " + o.pay() + ". " + o.obligations() + ". See " + city.roles.giverName(o) + "."));
        }
        city.contracts.opportunities(d, this::opportunities);
        if (city.roles.known(city.me).isEmpty()) d.choice("Nothing yet. Read the notice board on the square, or talk to people.", this::opportunities);
        back(d); open(d);
    }
    /**
     * net worth, as an estimate: cash carried, Checking and Savings, the fixed price of each title held, less
     * Bills owed and outstanding fines. Leases, issued equipment, stolen goods and other people's money are not counted;
     * unpriced personal items count as nothing. It can be negative.
     */
    public long netWorth(long me) {
        var m = city.money;
        long w = m.pocketOf(me) + m.checkingOf(me) + m.savingsOf(me);
        for (Leases.Unit u : city.leases.ownedBy(me)) w += u.price;
        w -= city.bills.outstanding(me, null);
        for (var o : city.enforcement.obligations.values()) if (o.suspect == me) w -= o.owed();
        w -= m.owes(me);
        for (Leases.Unit u : city.leases.units.values()) if (u.tenant == me || u.owned(me)) w += city.ledger.balance(dark.smart.SmartObjects.safe(u.id));
        return w;
    }
    void finances() {
        var m = city.money; long me = city.me;
        Dialog d = new Dialog("Finances (read-only: transfers are at an ATM or the bank)", "Cash $" + m.pocketOf(me) + " / $" + m.pocketMax + "   Checking " + (m.checkingOpen(me) ? "$" + m.checkingOf(me) : "not open")
                + "   Savings " + (m.savingsUnlocked(me) ? "$" + m.savingsOf(me) : "not open") + (m.owes(me) > 0 ? "   Fees owed $" + m.owes(me) : "") + "   Earned so far $" + m.earned(me)
                + "   Income tax withheld $" + m.taxWithheld + "   Sales tax paid $" + m.salesTaxPaid);
        d.choice("Pay: " + m.payLabel(), () -> { m.nextPay(); finances(); });
        for (Money.Debt x : m.debts) if (x.resident == me) d.choice("Owed: " + x.reason + ", $" + x.owed() + " of $" + x.amount + " left", this::finances);
        // each wage: base pay, the Union adjustment, gross, the 6% withheld, net and its payment status
        for (int i = m.receipts.size() - 1, k = 0; i >= 0 && k < 5; i--, k++) {
            var w = m.receipts.get(i);
            d.choice(w.reason() + ": base $" + w.base() + (w.union() > 0 ? " + Union $" + w.union() : "") + " = $" + (w.base() + w.union()) + " gross, $" + w.tax() + " tax, $" + w.net() + " net (" + w.status() + ")", this::finances);
        }
        int shown = 0;
        var log = city.ledger.log();
        for (int i = log.size() - 1; i >= 0 && shown < 8; i--) {
            var e = log.get(i);
            boolean in = e.to().startsWith("res:" + me + ":"), out = e.from().startsWith("res:" + me + ":");
            if (!in && !out) continue;
            if (in && out) continue;
            d.choice((in ? "+$" : "-$") + e.amount() + "  " + e.reason(), this::finances);
            shown++;
        }
        for (Leases.Unit u : city.leases.leasedBy(me)) if (!u.owned(me)) d.choice("Rent: " + u.name + " $" + u.rent + " due " + Leases.clock(u.due), this::finances);
        // Bills per owned lot: owed, overdue, next due and its breakdown
        for (Leases.Unit u : city.leases.ownedBy(me)) {
            long owed = city.bills.outstanding(me, u.id);
            boolean late = city.bills.unpaid(u.id).stream().anyMatch(b -> b.overdue && b.payer == me);
            long[] parts = city.bills.parts(u.lot);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length; i++) sb.append(i == 0 ? "" : ", ").append(city.bills.components.get(i)).append(" $").append(parts[i]);
            d.choice("Bills: " + u.name + (owed > 0 ? " $" + owed + " owed" + (late ? " (overdue)" : "") : " paid up") + ", next $" + city.bills.periodTotal(u.lot) + " due " + Leases.clock(city.bills.nextDue(u.id)) + " (" + sb + ")", this::finances);
        }
        d.choice(String.format("Net worth (an estimate, not money to spend): $%,d", netWorth(me)), this::finances);
        back(d); open(d);
    }
    void character() {
        var n = city.needs; var p = city.profile;
        Dialog d = new Dialog(g.player.name, "Hunger " + n.label(n.hunger) + "   Rest " + n.label(n.rest) + "   Fatigue " + n.label(n.fatigue) + "   Social Profile: " + p.tier());
        int shown = 0;
        for (int i = p.history.size() - 1; i >= 0 && shown < 5; i--, shown++) { var e = p.history.get(i); d.choice(String.format("%+.0f  %s", e.delta(), e.detail()), this::character); }
        for (var o : city.wardrobe.outfits) d.choice("Outfit: " + o.name + (city.wardrobe.complete(o) ? "" : " (incomplete)"), this::character);
        for (String r : city.law.record) d.choice(r, this::character);
        back(d); open(d);
    }
    void duty() {
        var mm = city.roles.member(city.me);
        Dialog d = new Dialog("Duty", mm.records.isEmpty() ? "You hold no memberships or jobs. Opportunities are on your phone." : "Each membership keeps its own rank, duties and approval.");
        if (city.tasks.active != null) { d.choice("Current: " + city.tasks.active.def.title() + " - " + city.tasks.label(), this::duty); d.choice("Abandon the current task", () -> { city.tasks.abandon(); duty(); }); }
        city.contracts.duty(d, this::duty);
        for (var m : mm.records) {
            var r = m.role;
            String ready = city.roles.promotionReady(city.me, r);
            d.choice(r.title() + ": " + city.roles.rankName(city.me, r) + "  /  " + m.duties + " duties" + (r.faction() ? "  /  approval " + city.roles.approval(city.me, r) : "") + "  -  " + (ready == null ? "ready for promotion" : ready), this::duty);
            for (var t : city.tasks.duties(r)) d.choice("   " + t.title() + " (" + payText(t) + ") - ask " + city.roles.superiorName(city.me, r), this::duty);
            String ms = city.roles.milestoneFor(city.me, r);
            if (ms != null && city.tasks.defs.get(ms) != null) d.choice("   Promotion mission: " + city.tasks.defs.get(ms).title() + " - ask " + city.roles.superiorName(city.me, r), this::duty);
        }
        if (city.roles.has(city.me, Roles.Role.LAW_ENFORCEMENT)) for (var cs : city.law.cases) if (cs.open() && cs.suspect != city.me) d.choice("Open case " + cs.id + ": " + g.nameOf(cs.suspect) + " - " + String.join(", ", cs.charges), this::duty);
        if (city.roles.has(city.me, Roles.Role.LAW_ENFORCEMENT)) {
            // the department's actual budget, as its staff see it; the public receipts for its senior officers
            var tx = city.money.tax;
            d.choice("Department budget: $" + city.ledger.balance(dark.econ.Tax.POLICE) + " (tax allocations $" + tx.allocatedPolice + " to date, outside appropriations as needed)", this::duty);
            if (city.roles.record(city.me, Roles.Role.LAW_ENFORCEMENT).rank >= 3)
                d.choice("Public receipts: income tax $" + tx.incomeCollected + ", sales tax $" + tx.salesCollected + ", fines $" + tx.fines + "; $" + tx.unallocated + " awaiting allocation (70% police, 30% civic)", this::duty);
        }
        if (city.roles.has(city.me, Roles.Role.LAW_ENFORCEMENT)) {
            var en = city.enforcement;
            for (var in : en.incidents.values()) {
                if (!in.discovered || in.tasks.isEmpty() || en.investigationProgress(in) >= 1 || in.pursuit == dark.law.Enforcement.Pursuit.RESOLVED) continue;
                String next = in.tasks.stream().filter(tk -> !tk.done()).map(tk -> tk.kind + (tk.officer == 0 ? " (unassigned)" : " - " + g.nameOf(tk.officer))).findFirst().orElse("");
                long areas = en.perimeters.stream().filter(pm -> pm.incident == in.id && pm.active()).count();
                d.choice("Investigation " + in.id + ": " + city.law.offence(in.kind).label() + " in " + dark.law.Enforcement.districtName(in.district) + "  /  " + Math.round(en.investigationProgress(in) * 100) + "%  /  next: " + next + (areas > 0 ? "  /  " + areas + " perimeter(s)" : ""), this::duty);
            }
        }
        if (city.roles.has(city.me, Roles.Role.MEDICAL_RESPONDER) && city.recovery.callTarget() != null) d.choice("Call: " + city.recovery.callTarget().name + " is down", this::duty);
        back(d); open(d);
    }
    void journal() {
        Dialog d = new Dialog("Journal", "The latest of what has happened to you.");
        city.contracts.missions(d, this::journal);
        var j = city.notices.journal;
        for (int i = j.size() - 1; i >= Math.max(0, j.size() - 12); i--) d.choice(j.get(i), this::journal);
        back(d); open(d);
    }

    // ------------------------------------------------------------------ the residents' conversations
    public Dialog talk(Npc n) {
        var rel = city.relations;
        var r = n.routine;
        String greet = greeting(n);
        Dialog d = new Dialog(n.name + " - " + (r == null ? n.title : r.title), greet);
        d.npc = n.id;
        // their role's offers: discover, the entry task, accept or decline, duties, promotion
        for (Roles.Offer o : city.roles.offers.values()) if (Residents.IDS.getOrDefault(o.giver(), -1L) == n.id) offerChoices(d, n, o);
        city.contracts.talk(d, n); city.rackets.talk(d, n);
        // what they sell
        switch (r == null ? "" : r.key) {
            case "manager", "employee", "employee2", "employee3" -> { d.choice("Buy", () -> shop("store")); d.choice("Phones", this::electronics); d.choice("Sell", this::pawnCounter); if (!city.pawn.shelf.isEmpty()) d.choice("Used goods", this::usedShelf); }
            case "cook", "cook2", "cook3", "cook4" -> d.choice("Order food", () -> shop("diner"));
            case "gunClerk", "gunClerk2", "gunClerk3" -> d.choice("Guns", this::gunCounter);
            case "jeweler", "jeweler2", "jeweler3" -> d.choice("Jewelry", this::jewelry);
            case "stylist" -> { d.choice("Clothes", () -> clothes(false)); d.choice("Haircut", this::salon); d.choice("Tattoos", this::tattoos); }
            case "teller", "teller2", "teller3" -> d.choice("Banking", () -> result(noTeller(), null, this::bank));
            case "landlord" -> landlordChoices(d);
            case "omar" -> { if (city.wardrobe.serving("omar")) d.choice("Clothes", () -> clothes(false)); errand(d, n, "errand"); }
            case "lena" -> { if (city.wardrobe.serving("lena")) d.choice("Clothes", () -> clothes(false)); errand(d, n, "errand2"); }
            case "unionSteward" -> d.choice("The Union", () -> { city.roles.discover(city.me, "union_intro", "Mika at the Union Hall"); tell(n, "We stand up for working people. Members get paid better than the rest - the bosses cover it, not you. If you've got a job, talk to Mr. Arai in the back."); });
            case "gangMember" -> d.choice("Any news?", () -> { city.roles.discover(city.me, "illicit_work", "Tasha"); tell(n, "Nobody runs me. You want cash work, Kip in the alley behind the restaurant pays for deliveries."); });
            case "mafiaMember" -> d.choice("The owner?", () -> { if (rel.of(n.id, city.me) >= 0.3f || city.profile.tierIndex() >= 1) { city.roles.discover(city.me, "mafia_intro", "a word from Sal"); tell(n, "The boss might have a use for someone like you. Ask at the social club."); } else tell(n, "He's busy. Enjoy your meal."); });
            case "grace" -> d.choice("Gossip", () -> { city.roles.discover(city.me, "illicit_work", "Grace's gossip"); tell(n, "That Kip boy in the alley behind the restaurant? Pays cash for 'deliveries'. Nothing good, mark my words."); });
            default -> { }
        }
        // ask one of a crew how you get in. They send you up to whoever runs it, if they like you or you've got a name
        var crew = R(n); if (crew != null && crew.syndicate() && crew != Roles.Role.MAFIA) { var o = city.roles.offerFor(crew);
            if (o != null && Residents.IDS.getOrDefault(o.giver(), -1L) != n.id && city.roles.record(city.me, crew) == null && city.roles.stage(city.me, o.id()) == null) d.choice("Who runs this?", () -> {
                if (rel.of(n.id, city.me) >= .2f || city.profile.tierIndex() >= 1) { city.roles.discover(city.me, o.id(), "a word from " + n.name); tell(n, g.nameOf(Residents.id(o.giver())) + ". Say " + n.name.split(" ")[0] + " sent you."); } else tell(n, "Don't know you. Ask me again when I do."); }); }
        // a market contact: the introduction in person, then business
        var dealer = city.market.dealerFor(n);
        if (dealer != null && dealer.revealed) {
            if (!dealer.discovered) d.choice("For sale?", () -> { String why = city.market.introduce(dealer); if (why != null) tell(n, why.startsWith("They don't") ? "Don't know you. Keep walking." : why); else { tell(n, "Keep it quiet and we'll get along. Come find me when I'm around."); trade(dealer); } });
            else d.choice("Business", () -> trade(dealer));
        }
        // the police on duty: grounds-based powers
        if (city.roles.has(city.me, Roles.Role.LAW_ENFORCEMENT) && city.roles.role(n.id) != Roles.Role.LAW_ENFORCEMENT) {
            String grounds = city.law.groundsAgainst(n);
            d.choice(grounds == null ? "Arrest (no grounds)" : "Arrest", () -> result(city.law.officerArrest(n), null));
            d.choice(grounds == null ? "Fine (no grounds)" : "Fine", () -> result(city.law.officerFine(n), "Fine issued."));
        }
        // the relationship: one conversation (it counts as time spent together), a compliment, an insult
        d.choice("Chat", () -> { if (rel.chat(n) == null) tell(n, smallTalk(n)); else tell(n, city.banter.line("done", n, g.player, true)); });
        d.choice("Compliment", () -> city.klasp.social.compliment(n));
        if (g.player.has(CityItems.FLOWERS, 1)) d.choice("Give flowers", () -> result(rel.gift(n, CityItems.FLOWERS), null));
        var kind = rel.kind(n.id);
        if (kind == dark.social.Relations.Kind.FRIEND || kind == dark.social.Relations.Kind.CLOSE_FRIEND) d.choice("Ask out", () -> { String why = rel.askOut(n); if (why == null) { tell(n, "I'd really like that."); city.notices.post("New partner: " + n.name); } else if (why.startsWith("You're")) city.notices.refuse(why); else if (rel.of(n.id, city.me) < 0.55f) tell(n, "Me? You barely know me. That's sweet, though."); else tell(n, "I'm not looking for that. Sorry."); });
        Leases.Unit home = city.leases.home(city.me);
        if (home != null && home.tenant == city.me && !home.roommates.contains(n.id) && (kind == dark.social.Relations.Kind.CLOSE_FRIEND || kind == dark.social.Relations.Kind.PARTNER || rel.of(n.id, city.me) >= 0.6f))
            d.choice("Invite home", () -> result(city.leases.invite(home, n), n.name + " moves in. They'll let themselves in from now on."));
        if (city.roles.can(city.me, "recruit") && city.roles.org(city.me) != null && city.roles.org(city.me).helper == 0) d.choice("Recruit", () -> { String why = city.roles.recruit(n); if (why != null) city.notices.refuse(why); else { tell(n, "Sure. I'm in."); city.notices.post("Hired: " + n.name); } });
        if (city.roles.org(city.me) != null && city.roles.org(city.me).helper == n.id) {
            d.choice("Follow me", () -> order(n, "follow", 0, "Right behind you."));
            d.choice("Parcel to Omar", () -> order(n, "deliver", Residents.id("omar"), "I'll get it to Omar."));
            d.choice("Stand down", () -> order(n, "dismiss", 0, "Sure thing."));
        }
        company(d, n);
        d.closeChoice(city.klasp.social.wouldProvoke(n) ? "Provoke" : "Insult", () -> city.klasp.social.insult(n));
        d.closeChoice("Goodbye", () -> {});
        return d;
    }
    private void tell(Npc n, String... lines) { city.klasp.social.tell(n, lines); }
    /** David: askin' somebody along, payin' what you owe, sendin' 'em home. */
    private void company(Dialog d, Npc n) {
        var crew = city.crew; long owed = crew.owed(n);
        if (owed > 0) d.choice("Pay $" + owed, () -> tell(n, crew.settle(n) ? "We're good. Thanks." : "You don't have it on you."));
        if (crew.has(n)) { d.closeChoice("Go home", () -> crew.leave(n, "sent home", "Alright. This was good. See you.")); return; }
        if (n.watch() || n.soldier) return;
        d.choice("Join me", () -> {
            String no = crew.no(n); if (no != null) { tell(n, no); return; }
            long price = crew.price(n); if (price == 0) { crew.join(n); tell(n, "Sure, why not. Lead the way."); return; }
            Dialog q = new Dialog(d.speaker, "My time's $" + price + " an hour. First one up front."); q.npc = n.id;
            q.closeChoice("Pay $" + price, () -> tell(n, city.money.pocketOf(city.me) < price ? "Show me the money first." : crew.join(n) ? "Deal. Where are we going?" : "You know what, never mind.")); q.closeChoice("No thanks", () -> tell(n, "Suit yourself."));
            show(q);
        });
    }
    private void order(Npc n, String what, long to, String yes) { String why = city.roles.command(what, to, null); if (why != null) city.notices.refuse(why); else tell(n, yes); }
    /** A task's pay as offered: its range, the Union rate where it applies, or that it is unpaid (a nonmonetary duty). */
    String payText(Tasks.Def t) {
        if (t.payMax() <= 0) return "unpaid";
        boolean union = t.role().legitimateWork() && city.roles.unionWage(city.me);
        return "$" + t.payMin() + "-" + t.payMax() + (union ? " +5% Union rate" : "");
    }
    void errand(Dialog d, Npc n, String task) {
        Tasks.Def def = city.tasks.defs.get(task);
        if (city.tasks.active != null && city.tasks.active.def == def) return;
        d.choice("Odd job, $" + def.payMin() + "-" + def.payMax(), () -> result(city.tasks.start(task), null));
    }
    void offerChoices(Dialog d, Npc n, Roles.Offer o) {
        var R = city.roles;
        Roles.Stage st = R.stage(city.me, o.id());
        var rec = R.record(city.me, o.role());
        if (rec != null && rec.org.equals(o.org() == null ? "" : o.org())) {
            if (rec.suspended) return;   // nothing to ask while suspended (the reason is in the Town app's Character tab)
            for (Tasks.Def t : city.tasks.duties(o.role())) d.choice(t.title() + ", " + payText(t), () -> result(city.tasks.start(t.id()), null));
            String ms = R.milestoneFor(city.me, o.role());
            Tasks.Def mt = ms == null ? null : city.tasks.defs.get(ms);
            if (mt != null) d.choice("Promotion mission", () -> result(city.tasks.start(mt.id()), null));
            String ready = R.promotionReady(city.me, o.role());
            d.choice("Get promoted", () -> result(R.promote(city.me, n.id, o.role()), null));
            d.choice("Resign", () -> result(R.resign(city.me, o.role()), null));
            return;
        }
        if (st == null || st == Roles.Stage.DECLINED || st == Roles.Stage.RESIGNED || st == Roles.Stage.DISMISSED) {
            if (st == Roles.Stage.DISMISSED) return;
            d.choice("Any work?", () -> { R.discover(city.me, o.id(), "talking to " + n.name); tell(n, pitch(o)); });
            return;
        }
        if (st == Roles.Stage.DISCOVERED || st == Roles.Stage.ELIGIBLE) {
            String why = R.eligibility(city.me, o);
            Tasks.Def entry = city.tasks.entryFor(o);
            if (why == null && entry != null) d.choice("Trial: " + entry.title(), () -> result(city.tasks.start(entry.id()), null));
            return;
        }
        if (st == Roles.Stage.OFFERED) {
            d.choice("Hear offer", () -> {
                Dialog off = new Dialog(n.name, "Here's the deal. You in?");
                // the fine print's for the card, ain't nobody readin' a contract out loud
                off.sheet = new String[][]{{"Job", o.role().title() + ", " + R.ranks(o.role())[0]}, {"Pay", o.pay()}, {"Duties", o.obligations()}, {"Rules out", R.conflicts(city.me, o)}};
                off.npc = n.id;
                off.choice("Accept", () -> result(R.accept(city.me, o.id()), null));
                off.choice("Decline", () -> { R.decline(city.me, o.id()); tell(n, "Okay. No hard feelings."); });
                open(off);
            });
        }
    }
    void landlordChoices(Dialog d) {
        var L = city.leases;
        List<Leases.Unit> vacant = new ArrayList<>();
        for (Leases.Unit u : L.units.values()) {
            if (!u.residential || u.owner != 0) continue;
            if (u.tenant == 0 && !u.forSale()) vacant.add(u);
            else if (u.tenant == city.me) d.choice("Rent $" + u.rent + ": " + u.name, () -> result(L.pay(u), "Paid until " + Leases.clock(u.due) + "."));
        }
        if (!vacant.isEmpty()) d.choice("Rent a room", () -> {
            Dialog r = new Dialog("Rooms to let", "Rent is paid in cash, on the day it falls due.");
            for (Leases.Unit u : vacant) r.choice(u.name + " - $" + u.rent + " every " + days(u.cycle), () -> result(L.rent(u), "You sign the lease on " + u.name + "."));
            r.closeChoice("Never mind", () -> {});
            open(r);
        });
        // titles for sale at a fixed price, the Bills on owned property, and selling a title back
        if (!L.forSale().isEmpty()) d.choice("Buy property", () -> {
            Dialog r = new Dialog("Property for sale", "A fixed price, paid from Checking, no tax. Owners pay no rent, only the lot's Bills.");
            for (Leases.Unit u : L.forSale()) r.choice(u.name + " - $" + u.price + " (Bills $" + city.bills.periodTotal(u.lot) + " every " + days(city.bills.cycle) + ")", () -> result(L.buy(u), "The title to " + u.name + " is yours."));
            r.closeChoice("Never mind", () -> {});
            open(r);
        });
        for (Leases.Unit u : L.ownedBy(city.me)) {
            long owed = city.bills.outstanding(city.me, u.id);
            if (owed > 0) d.choice("Bills $" + owed + ": " + u.name, () -> payBills(u));
            d.choice("Sell $" + u.price + ": " + u.name, () -> {
                Dialog r = new Dialog("Sell " + u.name + "?", "$" + u.price + " to your Checking. Anything left in its locker is held here for you; Bills already due stay owed.");
                r.choice("Sell it", () -> result(L.sell(u), "You sell " + u.name + "."));
                r.closeChoice("Keep it", () -> {});
                open(r);
            });
        }
        Leases.Unit shop = L.unit("commercial");
        if (shop != null && shop.tenant == 0 && (city.roles.offerAccepted(city.me, "merchant_lease") || city.roles.has(city.me, Roles.Role.MERCHANT))) d.choice("Lease storefront, $" + shop.rent, () -> result(L.rent(shop), "You sign the lease on the storefront."));
        if (L.reclaim != null && L.reclaim.owner == city.me && !L.reclaim.contents.isEmpty()) d.choice("Collect my things", () -> city.notices.post("Returned: " + L.reclaimAll() + " items"));
    }
    static String days(double minutes) { long d = Math.round(minutes / 1440); return d == 7 ? "week" : d + " days"; }
    /** The Bills on one owned lot: each invoice itemised, then the account chosen and the whole total confirmed. */
    void payBills(Leases.Unit u) {
        var B = city.bills;
        var due = new ArrayList<dark.property.Bills.Bill>();
        for (var b : B.unpaid(u.id)) if (b.payer == city.me) due.add(b);
        long total = 0; for (var b : due) total += b.total();
        StringBuilder sb = new StringBuilder();
        for (var b : due) {
            sb.append(Leases.clock(b.due)).append(b.overdue ? " (overdue)" : "").append(": ");
            for (int i = 0; i < b.parts.length; i++) sb.append(i == 0 ? "" : ", ").append(B.components.get(i)).append(" $").append(b.parts[i]);
            sb.append(". ");
        }
        final long sum = total;
        Dialog d = new Dialog("Bills for " + u.name + " - $" + sum, sb.toString().trim());
        d.choice("Cash", () -> result(B.pay(city.me, u.id, dark.econ.Money.Route.POCKET), "Bills for " + u.name + " paid ($" + sum + ")."));
        d.choice("Checking", () -> result(B.pay(city.me, u.id, dark.econ.Money.Route.CHECKING), "Bills for " + u.name + " paid ($" + sum + ")."));
        d.closeChoice("Not now", () -> {});
        open(d);
    }
    private Roles.Role R(Npc n) { return city.roles.role(n.id); }
    String pitch(Roles.Offer o) {
        return switch (o.role()) {
            case SERVICE_WORKER -> "I could use another pair of hands. Do a trial shift and the job's yours.";
            case MERCHANT -> "The storefront next to the store is free. Show me a real business plan and it's yours to lease.";
            case MEDICAL_RESPONDER -> "We're always short-handed. Learn the basics with me first.";
            case LAW_ENFORCEMENT -> "We take applications. Pass the qualification walk and we'll talk.";
            case INDEPENDENT_CRIMINAL -> "Maybe. I've got a box that needs to go somewhere quiet. No questions.";
            case UNION -> "Glad to hear it. Help one of our members with a pay claim first, so you know what we do.";
            case DEMONIOS -> "You want in? Then do something for the crew first. We'll see who you are.";
            case KINFOLK -> "We look out for each other here. Show me you can do that, then we talk.";
            case YAKUZA -> "Trust is built slowly. Do one small thing, and do it properly.";
            case MAFIA -> "Perhaps. Do a small errand for the Family, and do it quietly.";
            default -> "Maybe.";
        };
    }
    String greeting(Npc n) {
        var rel = city.relations;
        var kind = rel.kind(n.id);
        boolean known = false; for (var m : n.memories) if (m.subject == city.me && m.crime() && m.confidence >= 0.45f) known = true;
        if (known) return "I know what you did. Make it quick.";
        if (city.profile.tierIndex() >= 3 && kind != dark.social.Relations.Kind.PARTNER && kind != dark.social.Relations.Kind.CLOSE_FRIEND && trait(n).equals("nosy")) return "People talk about you, you know. None of it good.";
        return switch (kind) {
            case PARTNER -> "Hey, you. I was hoping I'd see you.";
            case CLOSE_FRIEND -> "There you are, " + city.nickname() + "! How's it going?";
            case FRIEND -> "Good to see you, " + city.nickname() + ".";
            case DISLIKED -> "Oh. It's you.";
            case RIVAL -> "What do you want, " + city.nickname() + "?";
            case ENEMY -> "You've got some nerve, " + city.nickname() + ".";
            case ACQUAINTANCE -> "Oh, hi again, " + city.nickname() + ".";
            default -> "Hi. I don't think we've met - I'm " + n.name.split(" ")[0] + ".";
        };
    }
    String smallTalk(Npc n) { return city.banter.line("how", n, g.player, true); }
    /** A resident's temperament ("" for someone with no daily routine, such as a person just arrived). */
    static String trait(Npc n) { return n.routine == null || n.routine.trait == null ? "" : n.routine.trait; }
}
