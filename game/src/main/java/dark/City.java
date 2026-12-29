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
    public final dark.law.Dispatch dispatch;
    /** Doors forced on the spot by whoever's stacked on them (worked out from routes, not building data). */
    public final dark.law.Breaches breaches;
    public final dark.law.Raids raids;
    public final dark.role.Compounds compounds;
    public final dark.role.Grub grub;
    public final dark.role.Turf turf;
    public final dark.role.Rackets rackets;
    public final dark.role.Contracts contracts;
    public final dark.ai.WindowEscape windows;
    public final dark.econ.Market market;
    public final dark.life.Needs needs;
    public final dark.life.Alcohol alcohol;
    public final dark.life.Habits habits;
    public final dark.ai.Nightlife nightlife;
    public final dark.life.Wardrobe wardrobe;
    public final dark.story.Story story;
    public final dark.property.Leases leases;
    public final dark.property.Storage storage;
    public final dark.econ.Households households;
    public final dark.econ.Trade trade;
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
    public final dark.smart.SmartObjects smart;
    public final dark.law.Roadblocks roadblocks;
    /** What residents carry on them (their Pocket Cash kept near their usual). */
    public final dark.econ.Wallets wallets;
    /** What has happened once and stays happened. */
    public final dark.story.Flags flags = new dark.story.Flags();
    /** The police response to resident suspects, and the records a police employee can read. */
    public final dark.law.Apprehension apprehension;
    public final dark.ai.FloorMind floorMind;
    public final dark.talk.Banter banter;
    /** Taking people in: the player's grapple and resistance window, everyone else's cuffs and the walk to a cell. */
    public final dark.law.Arrests arrests;
    public final dark.law.Records records;
    public final dark.role.FactionOps factionOps;
    public final dark.role.StreetSales streetSales;
    public final dark.law.Narcotics narcotics;
    public final dark.ai.Elapsed elapsed;
    public final dark.econ.Pawn pawn;
    public final dark.role.Roles roles;
    public final dark.role.Tasks tasks;
    public final dark.social.Profile profile;
    public final dark.social.Relations relations;
    public final dark.social.Crew crew;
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
        g.chat.onWarn = notices::warned;
        stores = new Stores(ledger);
        stores.money = money;
        life = new CityLife(g, this);
        law = new dark.law.CityLaw(g, this);
        enforcement = new dark.law.Enforcement(g, this);
        dispatch = new dark.law.Dispatch(g, this);
        breaches = new dark.law.Breaches(g, this);
        raids = new dark.law.Raids(g, this);
        compounds = new dark.role.Compounds(g, this);
        contracts = new dark.role.Contracts(g, this);
        windows = new dark.ai.WindowEscape(g, this);
        market = new dark.econ.Market(g, this);
        if (g.sfx != null) g.sfx.pickupCue = st -> dark.item.CityItems.pickupCue(this, st);
        needs = new dark.life.Needs(g, this);
        habits = new dark.life.Habits(g, this); alcohol = new dark.life.Alcohol(g, this); nightlife = new dark.ai.Nightlife(g, this);
        wardrobe = new dark.life.Wardrobe(g, this);
        leases = new dark.property.Leases(g, this);
        storage = new dark.property.Storage(g, this);
        households = new dark.econ.Households(g, this);
        trade = new dark.econ.Trade(g, this);
        bills = new dark.property.Bills(g, this);
        adversaries = new dark.social.Adversaries(g, this);
        records = new dark.law.Records(g, this);
        apprehension = new dark.law.Apprehension(g, this);
        floorMind = new dark.ai.FloorMind(g, this);
        banter = new dark.talk.Banter(g, this);
        arrests = new dark.law.Arrests(g, this);
        events = new dark.events.Events(g, this);
        melee = new dark.melee.Melee(g, this);
        tools = new dark.tools.Tools(g, this);
        consciousness = new dark.life.Consciousness(g, this);
        k9 = new dark.law.K9(g, this);
        smart = new dark.smart.SmartObjects(g, this);
        money.paid = (r, seller, card) -> smart.paying.settled(r == me ? g.player : g.actor(r), seller, card);
        money.drew = r -> smart.paying.drew(r == me ? g.player : g.actor(r));
        roadblocks = new dark.law.Roadblocks(g, this);
        wallets = new dark.econ.Wallets(g, this);
        factionOps = new dark.role.FactionOps(g, this);
        streetSales = new dark.role.StreetSales(g, this); narcotics = new dark.law.Narcotics(g, this); elapsed = new dark.ai.Elapsed(g, this); grub = new dark.role.Grub(g, this); turf = new dark.role.Turf(g, this); rackets = new dark.role.Rackets(g, this); story = new dark.story.Story(g, this);
        pawn = new dark.econ.Pawn(g, this, "store");
        roles = new dark.role.Roles(g, this);
        tasks = new dark.role.Tasks(g, this);
        profile = new dark.social.Profile(g, this);
        relations = new dark.social.Relations(g, this);
        crew = new dark.social.Crew(g, this);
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
        else money.newcomer(me);
        // a day is 96 minutes of play, and an hour's four of them, noon or midnight
        g.cfg.minutesPerSecond = (float) (Data.num("clock", "gameMinutesPerSecond", 0.25) / 0.5); g.cfg.steadyClock = true;
    }

    /** After the world, its fixtures and its people exist: the businesses' money, the residents' wallets, stock, roles, leases. */
    public void init() {
        openBooks();
        stores.init();
        openDoors();
    }
    /**
     * Howard: a till for every business and a pocket for every resident who hasn't got one. A load asks too: whoever joined the
     * town after that save was made had no wallet at all in it, so nobody could pay them and they couldn't buy a sandwich.
     */
    private void openBooks() {
        for (Map<String, Object> a : Data.list(Data.root(), "accounts")) {
            String id = Data.str(a, "id", "?");
            if (ledger.has(id)) continue;
            ledger.open(id, Data.str(a, "label", id), 0);
            long start = Data.lng(a, "start", 0);
            if (start > 0) ledger.transfer("ext:fixture", id, start, "opening balance", ledger.newEvent());
        }
        for (Map<String, Object> p : Data.list(Data.root(), "residents")) {
            long id = Residents.IDS.getOrDefault(Data.str(p, "key", ""), 0L);
            Npc n = g.actor(id) instanceof Npc npc ? npc : null;
            if (n == null || ledger.has(Money.pocket(id))) continue;
            money.openResident(id, n.name);
            long pocket = Data.lng(p, "pocket", 0), checking = Data.lng(p, "checking", 0);
            if (pocket > 0) ledger.transfer("ext:fixture", Money.pocket(id), pocket, "resident's cash", ledger.newEvent());
            if (checking > 0) ledger.transfer("ext:fixture", Money.checking(id), checking, "resident's bank", ledger.newEvent());
        }
    }
    private void openDoors() {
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
        trade.opening();   // counts heads, so everybody has to be here
        flags.raise("officers.snacks", g.state.minutes);   // the roster was issued theirs
        notices.journal("Arrived in DevCity with $" + money.pocketOf(me) + " cash and $" + money.checkingOf(me) + " in Checking. The notice board on the square lists work.");
        // the short, optional introduction: where things are, nothing forced
        notices.post("Work: notice board, by the ATM");
        notices.post("Room to rent: see Rosa Vega, across the road");
    }

    /** Which resident keeps which counter (the store's manager and clerk share the store). */
    void assignClerks() {
        String[][] at = {{"store", "manager"}, {"diner", "cook"}, {"gunstore", "gunClerk"}, {"clinic", "medic"}, {"jeweler", "jeweler"}};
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
    /** Whose shop that is. Goes by the shop's own building and not the building's name: the jeweler's is called something else. */
    public Stores.Store storeAt(double x, double z) {
        var p = DevCity.placeAt(x, z); if (p == null) return null;
        for (var s : stores.stores.values()) if (!s.machine() && DevCity.placeOrNull(s.id) == p) return s;
        return null;
    }
    public List<Long> staffOf(Stores.Store s) {
        List<Long> l = new java.util.ArrayList<>();
        if (s.clerk != 0) l.add(s.clerk);
        for (var e : Residents.IDS.entrySet()) if (g.actor(e.getValue()) instanceof Npc n && dark.econ.Trade.worksAt(n, s.id) && !l.contains(n.id)) l.add(n.id);   // Alex: Joey waits tables for the family, so no employer on him. Residents got served, you got "Nobody serving"
        return l;
    }

    /** Everything that goes by the clock and not by the second. */
    public void clock() {
        double now = g.state.minutes;
        dark.ai.Routine.today = (int) (now / 1440); dark.ai.Routine.minute = now;
        wardrobe.deliver(now);
        for (var o : stores.deliver(now)) {
            g.state.commit("ImportDelivered", 0, 0, DevCity.CITY, o.event(), o.qty() + " " + o.sku() + " to " + o.store() + " ($" + o.cost() + ")");
            if (stores.get(o.store()) != null && stores.get(o.store()).manager == me) notices.post("Delivered: " + o.qty() + " " + stores.get(o.store()).line(o.sku()).name() + ", " + stores.get(o.store()).name);
        }
        if (now - hourlyAt >= 60) { hourlyAt = now; hourly(); }
        if (dailyAt < 0 || Math.floor(now / 1440) > Math.floor(dailyAt / 1440)) { if (dailyAt >= 0) daily(); dailyAt = now; }
        leases.update();
        bills.update();
        habits.update(); alcohol.update(); nightlife.update();
    }
    public void update(float dt) {
        clock();
        needs.update(dt);
        adversaries.update(dt);
        if (flags.raise("wallets.seeded", g.state.minutes)) wallets.seed();
        events.update(dt);
        melee.update(dt);
        tools.update(dt);
        consciousness.update(dt);
        k9.update(dt);
        smart.update(dt);
        storage.update();
        roadblocks.update();
        life.breaks();
        raids.update();
        compounds.update();
        grub.update();
        turf.update(); rackets.update(); story.update(dt);
        breaches.update(dt);
        apprehension.update(dt);
        banter.update();
        arrests.update(dt);
        contracts.update();
        factionOps.update();
        streetSales.update(); narcotics.update();
        tasks.update(dt);
        law.update(dt);
        enforcement.update(dt);
        dispatch.update();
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
        elapsed.unseen();
        relations.update(dt);
        crew.update(dt);
        roles.updateStoppage();
        roles.updateWord();
        notices.update(dt);
    }

    private void hourly() {
        enforcement.stockCounts();
        stores.autoRestock(g.state.minutes);
        wardrobe.restock(g.state.minutes);
        // what residents carry: low on cash through the waking day, they draw more from their own Checking (dark.econ.Wallets)
        wallets.hourly();
        households.hourly();
    }
    private void daily() {
        // the day's fiscal settlement: tax receipts apportioned 70/30 to the police and civic services, and
        // declared outside appropriations keep the essential budgets at their operating floor
        String fiscal = money.tax.settle();
        if (!fiscal.isEmpty()) g.state.commit("FiscalSettlement", 0, 0, dark.world.DevCity.CITY, 0, fiscal);
        market.restock(); streetSales.nightly(); compounds.resupply();
        stores.dayWages(this);
        trade.review();   // before the owners get their hands in it
        households.daily();
    }

    // ------------------------------------------------------------------ persistence (SaveSystem)
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fixture", Data.version());
        m.put("flags", flags.save());
        m.put("ledger", ledger.save());
        m.put("money", money.save());
        m.put("stores", stores.save());
        m.put("needs", needs.save());
        m.put("habits", habits.save()); m.put("alcohol", alcohol.save()); m.put("nightlife", nightlife.save());
        m.put("wardrobe", wardrobe.save());
        m.put("leases", leases.save());
        m.put("bills", bills.save());
        m.put("households", households.save());
        m.put("trade", trade.save());
        m.put("adversaries", adversaries.save());
        m.put("events", events.save());
        m.put("lost", life.lost.save());
        m.put("melee", melee.save());
        m.put("tools", tools.save());
        m.put("consciousness", consciousness.save());
        m.put("k9", k9.save());
        m.put("smart", smart.save());
        m.put("wallets", wallets.save());
        m.put("apprehension", apprehension.save());
        m.put("factionOps", factionOps.save());
        m.put("compounds", compounds.save()); m.put("turf", turf.save()); m.put("rackets", rackets.save()); m.put("story", story.save());
        m.put("streetSales", streetSales.save()); m.put("narcotics", narcotics.save());
        m.put("contracts", contracts.save());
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
        m.put("crew", crew.save());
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
        section("flags", () -> flags.load((Map<String, Object>) m.getOrDefault("flags", Map.of())));
        if (m.containsKey("officerSnacks")) flags.raise("officers.snacks", g.state.minutes);   // (what saves called it before there were flags)
        section("ledger", () -> ledger.load((Map<String, Object>) m.getOrDefault("ledger", Map.of())));
        section("money", () -> money.load((Map<String, Object>) m.getOrDefault("money", Map.of())));
        // a save from before the government treasury: it is opened (empty) so taxes have somewhere to go
        ledger.open(dark.econ.Tax.TREASURY, "Government treasury", 0);
        ledger.external(dark.econ.Tax.OUTSIDE, "Outside government appropriations");
        openBooks();
        section("stores", () -> stores.load((Map<String, Object>) m.getOrDefault("stores", Map.of())));
        section("needs", () -> needs.load((Map<String, Object>) m.getOrDefault("needs", Map.of())));
        section("habits", () -> habits.load(m.get("habits"))); section("alcohol", () -> alcohol.load(m.get("alcohol")));
        section("nightlife", () -> nightlife.load((Map<String, Object>) m.getOrDefault("nightlife", Map.of())));
        section("wardrobe", () -> wardrobe.load((Map<String, Object>) m.getOrDefault("wardrobe", Map.of())));
        section("leases", () -> leases.load((Map<String, Object>) m.getOrDefault("leases", Map.of())));
        section("bills", () -> bills.load((Map<String, Object>) m.getOrDefault("bills", Map.of())));
        section("households", () -> households.load((Map<String, Object>) m.getOrDefault("households", Map.of())));
        if (!m.containsKey("trade")) section("shelves", stores::openingShelves);   // from here on every save has a trade, so this can't happen twice
        section("trade", () -> trade.load((Map<String, Object>) m.getOrDefault("trade", Map.of())));
        section("adversaries", () -> adversaries.load((Map<String, Object>) m.getOrDefault("adversaries", m.getOrDefault("rivalries", Map.of()))));
        section("wallets", () -> { wallets.load((Map<String, Object>) m.getOrDefault("wallets", Map.of())); flags.raise("wallets.seeded", g.state.minutes); });
        section("events", () -> events.load((Map<String, Object>) m.getOrDefault("events", Map.of())));
        section("lost", () -> life.lost.load(m.get("lost")));
        section("melee", () -> melee.load((Map<String, Object>) m.getOrDefault("melee", Map.of())));
        section("tools", () -> tools.load((Map<String, Object>) m.getOrDefault("tools", Map.of())));
        section("consciousness", () -> consciousness.load((Map<String, Object>) m.getOrDefault("consciousness", Map.of())));
        section("smart", () -> smart.load((Map<String, Object>) m.getOrDefault("smart", Map.of())));
        section("k9", () -> k9.load((Map<String, Object>) m.getOrDefault("k9", Map.of())));
        section("apprehension", () -> apprehension.load((Map<String, Object>) m.getOrDefault("apprehension", Map.of())));
        section("factionOps", () -> factionOps.load((Map<String, Object>) m.getOrDefault("factionOps", Map.of())));
        section("pawn", () -> pawn.load((Map<String, Object>) m.getOrDefault("pawn", Map.of())));
        section("roles", () -> roles.load((Map<String, Object>) m.getOrDefault("roles", Map.of())));
        section("contracts", () -> contracts.load((Map<String, Object>) m.getOrDefault("contracts", Map.of())));
        section("compounds", () -> compounds.load((Map<String, Object>) m.getOrDefault("compounds", Map.of())));
        grub.clear();
        section("turf", () -> turf.load((Map<String, Object>) m.getOrDefault("turf", Map.of())));
        section("rackets", () -> rackets.load((Map<String, Object>) m.getOrDefault("rackets", Map.of())));
        section("story", () -> story.load((Map<String, Object>) m.getOrDefault("story", Map.of())));
        section("streetSales", () -> streetSales.load((Map<String, Object>) m.getOrDefault("streetSales", Map.of())));
        section("narcotics", () -> narcotics.load((Map<String, Object>) m.getOrDefault("narcotics", Map.of())));
        if (flags.raise("officers.snacks", g.state.minutes)) {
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
        dispatch.loaded();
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
        section("crew", () -> crew.load((Map<String, Object>) m.getOrDefault("crew", Map.of())));
        section("social", () -> klasp.social.load((Map<String, Object>) m.getOrDefault("social", Map.of())));
        section("security", () -> security.load((Map<String, Object>) m.getOrDefault("security", Map.of())));
        List<Object> c = (List<Object>) m.getOrDefault("clock", List.of(-1.0, -1.0));
        hourlyAt = ((Number) c.get(0)).doubleValue(); dailyAt = ((Number) c.get(1)).doubleValue();
        services.bind();
        security.bind();
    }
    // ------------------------------------------------------------------ what lasts, and what a load makes up again
    /** What keeps somebody exactly where they are through a save (null: nothing, the clock decides). */
    public String hold(Npc n) {
        if (g.law.inCustody(n)) return "custody";
        if (consciousness.unconscious(n)) return "unconscious";
        if (n.companionOf != 0) return "company";   // David: he's where he was, not teleported up your ass
        var shift = compounds.of(n.id);
        // off the clock with nothing kicking off, he's nobody's but his own. they used to sleep stood up in there
        boolean off = n.routine != null && !n.routine.onShift(g.state.hourOfDay()) && shift != null && shift.mood == dark.role.Compounds.Mood.ROUTINE;
        if (shift != null && !off && shift.site.holds(n.x, n.z)) return "compound";
        if (military.returning(n.id) || military.assigned(n.id)) return "deployed";
        var crew = ems.crewOf(n);
        if (crew != null && crew.patient != 0) return "treating";
        if (tasks.active != null && tasks.active.target == n.id) return "task";
        return null;
    }
    /** Bodies a save keeps however many others there are: somebody with a name, or the reason a case is open. */
    public boolean bodyMatters(Npc n) {
        if (dark.life.Recovery.protectedResident(n)) return true;
        for (var in : enforcement.incidents.values()) if (in.victim == n.id && in.pursuit != dark.law.Enforcement.Pursuit.RESOLVED) return true;
        return false;
    }
    /** What somebody still remembers tomorrow: the cast, everything; a passer-by, crimes and the player, the last few. */
    public List<rpg.ai.Memory> keepsake(Npc n) {
        if (dark.life.Recovery.protectedResident(n)) return n.memories;
        var l = n.memories.stream().filter(m -> m.crime() || m.subject == me || m.victim == me).toList();
        return l.subList(Math.max(0, l.size() - 8), l.size());
    }
    /** Why the player can't save this second, or null. */
    public String saveBlocked() {
        if (arrests.busy()) return "You can't save while an officer has hold of you.";
        if (klasp.qte.active() || melee.grapple.held(g.player) || melee.grapple.holding(g.player)) return "You can't save in the middle of a struggle.";
        return null;
    }
    /** After a load: the facts are back, and everybody goes where the hour and those facts put them. */
    public void repopulate() {
        military.muster();
        recovery.wakeFromLoad();
        settle();
    }
    /** The player slept through hours of it: the town got on with its day, and nobody's stood where they were at bedtime. */
    public void morning() { crew.slept(); military.muster(); settle(); }
    private void settle() {
        var where = new dark.ai.Whereabouts(g, this);
        for (Npc n : new java.util.ArrayList<>(g.npcs)) {
            // clocked off hours ago. the job can let go of him
            if (n.duty != null && n.routine != null && n.duty.kind == rpg.ai.Duty.Kind.EVENT && compounds.of(n.id) != null && n.duty.incident == compounds.of(n.id).id && !n.routine.onShift(g.state.hourOfDay())) n.duty = null;
            if (!n.alive || population.visitors.containsKey(n.id) || hold(n) != null || n.duty != null || n.hunt != null || n.fightTarget != 0) continue;
            if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            where.place(n);
        }
        population.repopulate(where);
    }

    /**
     * One part of a save, read on its own: a part written by an older build that no longer reads is left at its fresh
     * state (and the fault logged to saves/crash-*.txt) instead of stopping the whole load.
     */
    private void section(String name, Runnable load) {
        try { load.run(); }
        catch (RuntimeException e) {
            rpg.Main.crashLog(new IllegalStateException("save section '" + name + "' could not be read and was reset", e), g);
            notices.post("Old save: " + name + " was reset");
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
    /**
     * The name a speaker would actually have for someone, or null when all they've got is a face: the player by
     * acquaintance (reportName); anyone else if they've history (any regard either way), work the same badge, run with
     * the same Family, or are a cop talking about someone on the books. Strangers stay "him", "her", "that guy".
     */
    public String knownName(rpg.ai.Npc speaker, long subject) {
        if (subject == me) return reportName(speaker, subject);
        if (!(g.actor(subject) instanceof rpg.ai.Npc o)) return null;
        if (relations.of(speaker.id, subject) != 0 || relations.of(subject, speaker.id) != 0) return o.name;
        if (speaker.watch() && o.watch()) return o.name;
        if (roles.sameFamily(speaker.id, subject)) return o.name;
        if (speaker.watch() && enforcement.named(subject)) return o.name;
        return null;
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
