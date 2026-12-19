package dark;

import dark.ai.CityLife;
import dark.ai.Residents;
import dark.econ.Ledger;
import dark.econ.Money;
import dark.econ.Stores;
import dark.item.CityItems;
import dark.world.DevCity;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Chat;
import rpg.Rpg;
import rpg.ai.Npc;

/**
 * DarkProject's game layer on DevCity: the systems the town is made of - one ledger for every dollar, the residents'
 * accounts and their rules, the shops' real stock and imports, the residents' days, roles and organisations, property,
 * needs and wardrobe, the law's cases and custody, conduct, loadout and death - sharing one clock, one set of people and one
 * save. Rpg owns it on the DevCity map and calls {@link #update} once a tick.
 */
public final class City {
    public final Rpg g;
    public final Ledger ledger = new Ledger();
    public final Money money;
    public final Stores stores;
    public final CityLife life;
    public final dark.law.CityLaw law;
    public final dark.law.Enforcement enforcement;
    public final dark.econ.Market market;
    public final dark.life.Needs needs;
    public final dark.life.Wardrobe wardrobe;
    public final dark.property.Leases leases;
    public final dark.property.Bills bills;
    public final dark.social.Adversaries adversaries;
    /** Random events and the robberies both ways (dark.events). */
    public final dark.events.Events events;
    /** Melee combat: profiles, techniques and the fights under way. */
    public final dark.melee.Melee melee;
    /** Tools (a kit apart from the pockets, kept through death and arrest): the lockpick. */
    public final dark.tools.Tools tools;
    /** Residents conscious, knocked out or dead: knockouts in fights, coming round. */
    public final dark.life.Consciousness consciousness;
    /** Police dogs: K9 teams sent to escalated or lost foot pursuits, tracking by scent. */
    public final dark.law.K9 k9;
    /** What residents carry on them (their Pocket Cash kept near their usual). */
    public final dark.econ.Wallets wallets;
    private boolean walletsSeeded;
    /** The police response to resident suspects, and the records a police employee can read. */
    public final dark.law.Apprehension apprehension;
    public final dark.law.ShopTalk shopTalk;
    /** Taking people in: the player's grapple and resistance window, everyone else's cuffs and the walk to a cell. */
    public final dark.law.Arrests arrests;
    public final dark.law.Records records;
    public final dark.role.FactionOps factionOps;
    public final dark.econ.Pawn pawn;
    public final dark.role.Roles roles;
    public final dark.role.Tasks tasks;
    public final dark.social.Profile profile;
    public final dark.social.Relations relations;
    public final dark.combat.Loadout loadout;
    /** The five-slot hotbar: carried, usable, non-firearm stack references on the number keys. */
    public final Hotbar hotbar;
    /** KLASP: the single contextual interaction layer - direct candidate, social lock, semantic slots. */
    public final dark.klasp.Klasp klasp;
    /** Building security: cameras, footage computers, alarms and their panels. */
    public final dark.property.Security security;
    /** The police answer to a weapon out in the street (warned, then an offence; pointed at an officer, at once). */
    public final dark.law.ArmsWatch armsWatch;
    public final dark.law.Standoff standoff;
    /** The police armoury in use: baton by default, a firearm against a lethal threat. */
    public final dark.ai.PoliceArms policeArms;
    public final dark.combat.Firearms firearms;
    public final dark.combat.Focus focus;
    public final dark.combat.Cover cover;
    public final dark.phone.Phone phone;
    public final dark.combat.Gunsmith gunsmith;
    public final dark.combat.Explosives explosives;
    public final dark.combat.RangeTraining range;
    public final dark.life.Recovery recovery;
    public final dark.life.Remains remains;
    public final dark.life.Ems ems;
    /** Ballistic traces and the police questions they lead to (gamefixes). */
    public final dark.law.Forensics forensics;
    public final dark.law.Leads leads;
    /** Lines waiting to be spoken in answer: {speaker id, line, when}. */
    public final java.util.List<Object[]> sceneReplies = new java.util.ArrayList<>();
    /** The ambient population: visitors who come and go. */
    public final dark.ai.Population population;
    /** Gunmen on a rampage (console spawn): who each turns on next. */
    public final dark.ai.Rampage rampage;
    public final dark.ai.Alarm alarm;
    public final dark.law.Military military;
    public final dark.ui.Notices notices;
    /** The damage model every hit in DevCity goes through (no levels or dice). */
    public final dark.combat.Ballistics ballistics;
    public final dark.Services services;
    /** DevCity's HUD (set when the interface is made; null in a run without one). */
    public dark.ui.CityHud hud;
    public dark.ui.CityHud ui() { return hud; }
    /** The player's resident id. */
    public final long me;
    private double hourlyAt = -1, dailyAt = -1;

    /** The wanted level last heard (its rise plays the cue). */
    private int starsHeard;
    public City(Rpg g) {
        this.g = g;
        CityItems.init();
        me = g.player.id;
        ledger.clock = () -> g.state.minutes;
        for (String[] e : new String[][]{{"ext:fixture", "Starting fixture"}, {"ext:imports", "Outside suppliers"}, {dark.econ.Tax.OUTSIDE, "Outside government appropriations"},
                {"ext:contracts", "Outside contracts"}, {"ext:loss", "Lost for good"}, {"ext:sales", "Outside buyers"}}) ledger.external(e[0], e[1]);
        money = new Money(ledger);
        money.playerId = me;
        money.tax.clock = () -> g.state.minutes;
        ledger.open(dark.econ.Tax.TREASURY, "Government treasury", 0);
        notices = new dark.ui.Notices(g);
        money.notice = s -> notices.money(s);
        g.chat.onWarn = notices::post;
        stores = new Stores(ledger);
        stores.money = money;
        life = new CityLife(g, this);
        law = new dark.law.CityLaw(g, this);
        enforcement = new dark.law.Enforcement(g, this);
        market = new dark.econ.Market(g, this);
        if (g.sfx != null) g.sfx.pickupCue = st -> dark.item.CityItems.pickupCue(this, st);
        needs = new dark.life.Needs(g, this);
        wardrobe = new dark.life.Wardrobe(g, this);
        leases = new dark.property.Leases(g, this);
        bills = new dark.property.Bills(g, this);
        adversaries = new dark.social.Adversaries(g, this);
        records = new dark.law.Records(g, this);
        apprehension = new dark.law.Apprehension(g, this);
        shopTalk = new dark.law.ShopTalk(g, this);
        arrests = new dark.law.Arrests(g, this);
        events = new dark.events.Events(g, this);
        melee = new dark.melee.Melee(g, this);
        tools = new dark.tools.Tools(g, this);
        consciousness = new dark.life.Consciousness(g, this);
        k9 = new dark.law.K9(g, this);
        wallets = new dark.econ.Wallets(g, this);
        factionOps = new dark.role.FactionOps(g, this);
        pawn = new dark.econ.Pawn(g, this, "store");
        roles = new dark.role.Roles(g, this);
        tasks = new dark.role.Tasks(g, this);
        profile = new dark.social.Profile(g, this);
        relations = new dark.social.Relations(g, this);
        loadout = new dark.combat.Loadout(g, this);
        hotbar = new Hotbar(g, this);
        klasp = new dark.klasp.Klasp(g, this);
        security = new dark.property.Security(g, this);
        armsWatch = new dark.law.ArmsWatch(g, this);
        standoff = new dark.law.Standoff(g, this);
        policeArms = new dark.ai.PoliceArms(g, this);
        rpg.render.Gfx.slungItems = loadout::slung;
        rpg.actor.PlayerController.automatic = d -> { var m = dark.item.Guns.model(d); return m != null && m.mode() == dark.item.Guns.Mode.AUTO; };
        rpg.render.Gfx.gunLook = s -> s == null ? null : dark.item.Guns.visual(s);
        firearms = new dark.combat.Firearms(g, this);
        ballistics = new dark.combat.Ballistics(g, this);
        g.combat.damageModel = ballistics;
        focus = new dark.combat.Focus(g, this);
        cover = new dark.combat.Cover(g, this);
        phone = new dark.phone.Phone(g, this);
        gunsmith = new dark.combat.Gunsmith(g, this);
        explosives = new dark.combat.Explosives(g, this);
        range = new dark.combat.RangeTraining(g, this);
        recovery = new dark.life.Recovery(g, this);
        remains = new dark.life.Remains(g, this);
        ems = new dark.life.Ems(g, this);
        forensics = new dark.law.Forensics(g, this);
        leads = new dark.law.Leads(g, this);
        money.deposited = (who, amount) -> { if (who == me) leads.deposit(amount); };
        military = new dark.law.Military(this);
        population = new dark.ai.Population(g, this);
        rampage = new dark.ai.Rampage(g, this);
        alarm = new dark.ai.Alarm(g, this);
        services = new dark.Services(g, this);
        // the player: a new resident with the fixture's starting money, declared as fixture income, not earned
        money.openResident(me, g.player.name);
        var m = Data.obj("money");
        // $100 Pocket Cash and $0 Checking
        long pocket = Data.lng(m, "startPocket", 100), checking = Data.lng(m, "startChecking", 0);
        if (pocket > 0) ledger.transfer("ext:fixture", Money.pocket(me), pocket, "starting cash", ledger.newEvent());
        if (checking > 0) ledger.transfer("ext:fixture", Money.checking(me), checking, "starting Checking", ledger.newEvent());
        // one in-game day is thirty active minutes (the inherited calendar averages half a game minute a second)
        g.cfg.minutesPerSecond = (float) (Data.num("clock", "gameMinutesPerSecond", 0.8) / 0.5);
    }

    /** After the world, its fixtures and its people exist: the businesses' money, the residents' wallets, stock, roles, leases. */
    public void init() {
        for (Map<String, Object> a : Data.list(Data.root(), "accounts")) {
            String id = Data.str(a, "id", "?");
            ledger.open(id, Data.str(a, "label", id), 0);
            long start = Data.lng(a, "start", 0);
            if (start > 0) ledger.transfer("ext:fixture", id, start, "opening balance", ledger.newEvent());
        }
        for (Map<String, Object> p : Data.list(Data.root(), "residents")) {
            long id = Residents.IDS.getOrDefault(Data.str(p, "key", ""), 0L);
            Npc n = g.actor(id) instanceof Npc npc ? npc : null;
            if (n == null) continue;
            money.openResident(id, n.name);
            long pocket = Data.lng(p, "pocket", 0), checking = Data.lng(p, "checking", 0);
            if (pocket > 0) ledger.transfer("ext:fixture", Money.pocket(id), pocket, "resident's cash", ledger.newEvent());
            if (checking > 0) ledger.transfer("ext:fixture", Money.checking(id), checking, "resident's bank", ledger.newEvent());
        }
        stores.init();
        assignClerks();
        wardrobe.init();
        Residents.dressAll(g, wardrobe);
        leases.init();
        roles.init();
        stores.officer = id -> {
            var record = roles.record(id,dark.role.Roles.Role.LAW_ENFORCEMENT);
            if (record != null) return !record.suspended;
            return g.actor(id) instanceof Npc n && n.watch() && n.routine != null && dark.ai.PoliceArms.sworn(n.routine.key);
        };
        tasks.init();
        services.bind();
        security.bind();
        phone.grantStarter();
        law.init();
        market.init();
        military.initialize();
        ems.initialize();
        population.initialize();
        notices.journal("Arrived in DevCity with $" + money.pocketOf(me) + " cash and $" + money.checkingOf(me) + " in Checking. The notice board on the square lists work.");
        // the short, optional introduction: where things are, nothing forced
        notices.post("Work is on the notice board. The ATM is beside it.");
        notices.post("Rent a room from Rosa Vega across the road.");
    }

    /** Which resident keeps which counter (the store's manager and clerk share the store). */
    void assignClerks() {
        String[][] at = {{"store", "manager"}, {"diner", "cook"}, {"gunstore", "gunClerk"}, {"clinic", "medic"}};
        for (String[] a : at) { Stores.Store s = stores.get(a[0]); if (s != null && Residents.IDS.containsKey(a[1])) s.clerk = Residents.id(a[1]); }
    }

    /** Whether a store's counter is served now: its clerk (or another of its staff) at work behind it, or the player on shift there. */
    public boolean staffed(Stores.Store s) {
        if (s == null) return false;
        if (tasks.playerServing(s.id)) return true;
        String place = s.id.equals("clinic") ? "hospital" : s.id.equals("storefront") ? "commercial" : s.id;
        var p = DevCity.placeOrNull(place);
        for (long staff : staffOf(s)) {
            if (!(g.actor(staff) instanceof Npc n) || !n.alive || n.routine == null || p == null) continue;
            if (n.routine.onShift(g.state.hourOfDay()) && p.inside(n.x, n.z) && !g.law.inCustody(n) && n.goal != rpg.ai.Brain.Goal.FLEE && n.goal != rpg.ai.Brain.Goal.FIGHT) return true;
        }
        return false;
    }
    public List<Long> staffOf(Stores.Store s) {
        List<Long> l = new java.util.ArrayList<>();
        if (s.clerk != 0) l.add(s.clerk);
        for (var e : Residents.IDS.entrySet()) if (g.actor(e.getValue()) instanceof Npc n && n.routine != null && s.id.equals(n.routine.employer) && !l.contains(n.id)) l.add(n.id);
        return l;
    }

    public void update(float dt) {
        double now = g.state.minutes;
        for (var o : stores.deliver(now)) {
            g.state.commit("ImportDelivered", 0, 0, DevCity.CITY, o.event(), o.qty() + " " + o.sku() + " to " + o.store() + " ($" + o.cost() + ")");
            if (stores.get(o.store()) != null && stores.get(o.store()).manager == me) notices.post("Delivery arrived: " + o.qty() + " " + stores.get(o.store()).line(o.sku()).name() + " at the " + stores.get(o.store()).name + ".");
        }
        if (now - hourlyAt >= 60) { hourlyAt = now; hourly(); }
        if (now - dailyAt >= 1440) { if (dailyAt >= 0) daily(); dailyAt = now; }
        needs.update(dt);
        leases.update();
        bills.update();
        adversaries.update(dt);
        if (!walletsSeeded) { walletsSeeded = true; wallets.seed(); }
        events.update(dt);
        melee.update(dt);
        tools.update(dt);
        consciousness.update(dt);
        k9.update(dt);
        apprehension.update(dt);
        shopTalk.update();
        arrests.update(dt);
        factionOps.update();
        tasks.update(dt);
        law.update(dt);
        enforcement.update(dt);
        market.update(dt);
        dark.life.Intoxication.tick(g.player,dt);
        if(g.player.drugAction!=null) g.player.drugAction.tick(g,g.player,dt);
        profile.update(dt);
        firearms.update(dt);
        loadout.update(dt);
        services.updateRegister();
        klasp.update(dt);
        klasp.social.update(dt);
        security.update(dt);
        armsWatch.update(dt);
        standoff.update();
        policeArms.update();
        rampage.update();
        // the wanted level rising is heard, once for each star gained
        { int stars = enforcement.hud()[0]; if (stars > starsHeard) wantedCue(); starsHeard = stars; }
        cover.update(dt);
        phone.update(dt);
        explosives.update(dt);
        range.update();
        recovery.update(dt);
        remains.update(dt);
        ems.update(dt);
        alarm.update(dt);
        forensics.update(dt);
        leads.update(dt);
        // replies spoken a moment after the line they answer (officers comparing notes at a scene)
        for (var it = sceneReplies.iterator(); it.hasNext(); ) {
            Object[] r = it.next();
            if (g.time < (double) r[2]) continue;
            it.remove();
            if (g.actor((long) r[0]) instanceof rpg.ai.Npc n && n.alive && n.loaded) g.ai.say(n, (String) r[1]);
        }
        population.update(dt);
        relations.update(dt);
        roles.updateStoppage();
        notices.update(dt);
    }

    private void hourly() {
        enforcement.stockCounts();
        stores.autoRestock(g.state.minutes);
        // the restaurant and the warehouse do outside business (declared contracts) that keeps their tills turning over
        if (ledger.balance("biz:supplier") < 2000) ledger.transfer("ext:contracts", "biz:supplier", 120, "outside wholesale contracts", ledger.newEvent());
        if (ledger.balance("biz:restaurant") < 3000) ledger.transfer("ext:sales", "biz:restaurant", 90, "evening trade (visitors)", ledger.newEvent());
        // what residents carry: low on cash through the waking day, they draw more from their own Checking (dark.econ.Wallets)
        wallets.hourly();
    }
    private void daily() {
        // the day's fiscal settlement: tax receipts apportioned 70/30 to the police and civic services, and
        // declared outside appropriations keep the essential budgets at their operating floor
        String fiscal = money.tax.settle();
        if (!fiscal.isEmpty()) g.state.commit("FiscalSettlement", 0, 0, dark.world.DevCity.CITY, 0, fiscal);
        market.restock();
        stores.dayWages(this);
        for (long id : Residents.IDS.values()) if (g.actor(id) instanceof Npc n && n.routine != null && n.routine.employer == null && !n.routine.schedule.equals(dark.ai.Routine.Schedule.IDLE))
            money.pay("ext:contracts", id, 60, Money.Route.CHECKING, "day's income", ledger.newEvent(), true);
    }

    // ------------------------------------------------------------------ persistence (SaveSystem)
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fixture", Data.version());
        m.put("officerSnacks", true);
        m.put("ledger", ledger.save());
        m.put("money", money.save());
        m.put("stores", stores.save());
        m.put("needs", needs.save());
        m.put("wardrobe", wardrobe.save());
        m.put("leases", leases.save());
        m.put("bills", bills.save());
        m.put("adversaries", adversaries.save());
        m.put("events", events.save());
        m.put("melee", melee.save());
        m.put("tools", tools.save());
        m.put("consciousness", consciousness.save());
        m.put("k9", k9.save());
        m.put("wallets", wallets.save());
        m.put("apprehension", apprehension.save());
        m.put("factionOps", factionOps.save());
        m.put("pawn", pawn.save());
        m.put("roles", roles.save());
        m.put("tasks", tasks.save());
        m.put("law", law.save());
        m.put("enforcement", enforcement.save());
        m.put("market", market.save());
        legalName();
        m.put("identity", List.of(first, last));
        m.put("walk", g.player.gaitStyle == null ? "CIVILIAN" : g.player.gaitStyle.name());
        m.put("profile", profile.save());
        m.put("relations", relations.save());
        m.put("loadout", loadout.save());
        m.put("focus", focus.save());
        m.put("range", range.save());
        m.put("recovery", recovery.save());
        m.put("remains", remains.save());
        m.put("works",life.works.save());
        m.put("ems", ems.save());
        m.put("forensics", forensics.save());
        m.put("leads", leads.save());
        m.put("military", military.save());
        m.put("population", population.save());
        m.put("notices", notices.save());
        m.put("phone", phone.save());
        m.put("hotbar", hotbar.save());
        m.put("social", klasp.social.save());
        m.put("security", security.save());
        m.put("clock", List.of(hourlyAt, dailyAt));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        section("ledger", () -> ledger.load((Map<String, Object>) m.getOrDefault("ledger", Map.of())));
        section("money", () -> money.load((Map<String, Object>) m.getOrDefault("money", Map.of())));
        // a save from before the government treasury: it is opened (empty) so taxes have somewhere to go
        ledger.open(dark.econ.Tax.TREASURY, "Government treasury", 0);
        ledger.external(dark.econ.Tax.OUTSIDE, "Outside government appropriations");
        section("stores", () -> stores.load((Map<String, Object>) m.getOrDefault("stores", Map.of())));
        section("needs", () -> needs.load((Map<String, Object>) m.getOrDefault("needs", Map.of())));
        section("wardrobe", () -> wardrobe.load((Map<String, Object>) m.getOrDefault("wardrobe", Map.of())));
        section("leases", () -> leases.load((Map<String, Object>) m.getOrDefault("leases", Map.of())));
        section("bills", () -> bills.load((Map<String, Object>) m.getOrDefault("bills", Map.of())));
        section("adversaries", () -> adversaries.load((Map<String, Object>) m.getOrDefault("adversaries", m.getOrDefault("rivalries", Map.of()))));
        section("wallets", () -> { wallets.load((Map<String, Object>) m.getOrDefault("wallets", Map.of())); walletsSeeded = true; });
        section("events", () -> events.load((Map<String, Object>) m.getOrDefault("events", Map.of())));
        section("melee", () -> melee.load((Map<String, Object>) m.getOrDefault("melee", Map.of())));
        section("tools", () -> tools.load((Map<String, Object>) m.getOrDefault("tools", Map.of())));
        section("consciousness", () -> consciousness.load((Map<String, Object>) m.getOrDefault("consciousness", Map.of())));
        section("k9", () -> k9.load((Map<String, Object>) m.getOrDefault("k9", Map.of())));
        section("apprehension", () -> apprehension.load((Map<String, Object>) m.getOrDefault("apprehension", Map.of())));
        section("factionOps", () -> factionOps.load((Map<String, Object>) m.getOrDefault("factionOps", Map.of())));
        section("pawn", () -> pawn.load((Map<String, Object>) m.getOrDefault("pawn", Map.of())));
        section("roles", () -> roles.load((Map<String, Object>) m.getOrDefault("roles", Map.of())));
        if (!m.containsKey("officerSnacks")) {
            for (var entry : Residents.IDS.entrySet()) {
                if (!dark.ai.PoliceArms.sworn(entry.getKey()) || !(g.actor(entry.getValue()) instanceof Npc n) || !n.alive) continue;
                int missing=2-n.inv.count(dark.item.CityItems.DONUT);
                if (missing>0) g.give(n,dark.item.CityItems.DONUT,missing);
            }
            if (roles.has(me,dark.role.Roles.Role.LAW_ENFORCEMENT) && !g.player.has(dark.item.CityItems.DONUT,1))
                g.give(g.player,dark.item.CityItems.DONUT,2);
        }
        section("tasks", () -> tasks.load((Map<String, Object>) m.getOrDefault("tasks", Map.of())));
        section("law", () -> law.load((Map<String, Object>) m.getOrDefault("law", Map.of())));
        section("enforcement", () -> enforcement.load((Map<String, Object>) m.getOrDefault("enforcement", Map.of())));
        section("market", () -> market.load((Map<String, Object>) m.getOrDefault("market", Map.of())));
        List<Object> id = (List<Object>) m.getOrDefault("identity", List.of());
        if (id.size() == 2) { first = String.valueOf(id.get(0)); last = String.valueOf(id.get(1)); }
        g.player.gaitStyle = rpg.actor.Gait.Style.player(String.valueOf(m.getOrDefault("walk", g.profile != null ? g.profile.walk : "CIVILIAN")));
        section("profile", () -> profile.load((Map<String, Object>) m.getOrDefault("profile", Map.of())));
        section("relations", () -> relations.load((Map<String, Object>) m.getOrDefault("relations", Map.of())));
        section("loadout", () -> loadout.load((Map<String, Object>) m.getOrDefault("loadout", Map.of())));
        section("focus", () -> focus.load((Map<String, Object>) m.getOrDefault("focus", Map.of())));
        section("range", () -> range.load((Map<String, Object>) m.get("range")));
        section("recovery", () -> recovery.load((Map<String, Object>) m.getOrDefault("recovery", Map.of())));
        section("remains", () -> remains.load((Map<String, Object>) m.getOrDefault("remains", Map.of())));
        section("works", () -> life.works.load((Map<String,Object>)m.getOrDefault("works",Map.of())));
        section("ems", () -> ems.load((Map<String, Object>) m.getOrDefault("ems", Map.of())));
        section("forensics", () -> forensics.load((Map<String, Object>) m.getOrDefault("forensics", Map.of())));
        section("leads", () -> leads.load((Map<String, Object>) m.getOrDefault("leads", Map.of())));
        section("military", () -> military.load((Map<String, Object>) m.getOrDefault("military", Map.of())));
        section("population", () -> population.load((Map<String, Object>) m.getOrDefault("population", Map.of())));
        section("notices", () -> notices.load((Map<String, Object>) m.getOrDefault("notices", Map.of())));
        section("phone", () -> phone.load((Map<String, Object>) m.getOrDefault("phone", Map.of())));
        section("hotbar", () -> hotbar.load((List<Object>) m.getOrDefault("hotbar", List.of())));
        section("social", () -> klasp.social.load((Map<String, Object>) m.getOrDefault("social", Map.of())));
        section("security", () -> security.load((Map<String, Object>) m.getOrDefault("security", Map.of())));
        List<Object> c = (List<Object>) m.getOrDefault("clock", List.of(-1.0, -1.0));
        hourlyAt = ((Number) c.get(0)).doubleValue(); dailyAt = ((Number) c.get(1)).doubleValue();
        services.bind();
        security.bind();
    }
    /**
     * One part of a save, read on its own: a part written by an older build that no longer reads is left at its fresh
     * state (and the fault logged to saves/crash-*.txt) instead of stopping the whole load.
     */
    private void section(String name, Runnable load) {
        try { load.run(); }
        catch (RuntimeException e) {
            rpg.Main.crashLog(new IllegalStateException("save section '" + name + "' could not be read and was reset", e), g);
            notices.post("Part of this save (" + name + ") was from an older version and was reset.");
        }
    }

    /** The resident's legal identity: first and last name for formal records; the nickname is the everyday name. */
    public String first = "", last = "";
    public String legalName() {
        if (first.isBlank() && g.profile != null && !g.profile.first.isBlank()) { first = g.profile.first; last = g.profile.last; }
        return first.isBlank() ? g.player.name : first + " " + last;
    }
    public String nickname() { return g.player.name; }

    /** A suspect record, an overheard description and a personal introduction are distinct.
     * A civilian recognizing a face alone does not supply a name for a spoken report. */
    public String reportName(rpg.ai.Npc speaker, long subject) {
        if (subject != me) return g.nameOf(subject);
        if (speaker.watch()) return enforcement.named(me) ? legalName() : null;
        boolean acquainted = klasp.social.introduced(speaker)
                || speaker.knowsPlayer && relations.kind(speaker.id) != dark.social.Relations.Kind.STRANGER;
        return acquainted ? nickname() : null;
    }
    /** A formal record's name: the legal name with the nickname as an alias. */
    public String formalName() { String l = legalName(); return l.equals(nickname()) ? l : l + " (alias \"" + nickname() + "\")"; }

    /** A line to the player in the chat, as the inherited systems speak. */
    public void say(String s) { g.chat.add(s, Chat.Kind.GAME); }
    /**
     * The wanted cue (Asset Queue: WANTEDHEAT_TEXT): a star gained, a heat identifier picked up, or word of more heat or
     * wanted on the player (seen, reported, a warrant, a resisted arrest). One at a time: a star and its notice landing
     * together sound once.
     */
    public void wantedCue() {
        if (g.sfx == null || g.time - wantedCueAt < 0.4) return;
        wantedCueAt = g.time;
        g.sfx.ui("wantedheat_text", 0.6f);
    }
    private double wantedCueAt = -9;
}
