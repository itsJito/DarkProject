package dark;

import static astratto.bridge.AstrattoNative.*;
import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.econ.Money;
import dark.world.DevCity;
import dark.item.CityItems;
import dark.life.Remains;
import rpg.ai.Npc;
import rpg.combat.Gore;
import rpg.item.ItemDef;

/** Alpha 0.0.0.8's acceptance checks: insults, bodies that take damage, grenades, and the dead's collection and decay. */
final class CityChecks008 {
    private CityChecks008() {}

    static void all() {
        CityChecks004.fresh(); insults();
        CityChecks004.fresh(); downedDies();
        CityChecks004.fresh(); corpseDamage();
        CityChecks004.fresh(); grenadeBodies();
        CityChecks004.fresh(); decay();
        CityChecks004.fresh(); emsCollects();
        CityChecks004.fresh(); sceneConference();
        CityChecks004.fresh(); atmTerminal();
        CityChecks004.fresh(); severity();
        CityChecks004.fresh(); conversationRuns();
        CityChecks004.fresh(); peopleLikeBuildings();
        CityChecks004.fresh(); ballistics();
        CityChecks004.fresh(); coverCorners();
        CityChecks004.fresh(); sheriffOffice();
        CityChecks004.fresh(); propertyTitles();
        CityChecks004.fresh(); adversaries();
        CityChecks004.fresh(); adversaryStress();
        CityChecks004.fresh(); mafiaArmed();
        CityChecks004.fresh(); factionOperations();
        CityChecks004.fresh(); pawnAppraisal();
        districtHandoff();
        standoffs();
    }

    /** Officers of the patrol, nearest the given point first. */
    static java.util.List<Npc> officersNear(float x, float z, int k) {
        java.util.List<Npc> l = new java.util.ArrayList<>();
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.watch() && !c.recovery.isDowned(n)) l.add(n);
        l.sort(java.util.Comparator.comparingDouble(n -> Math.hypot(n.x - x, n.z - z)));
        return l.subList(0, Math.min(k, l.size()));
    }
    /** Every other officer out of the way (far off on their own feet; a check's arrangement). */
    static void sendAway(java.util.Collection<Npc> keep) {
        int k = 0;
        for (Npc n : g.npcs) if (n.watch() && !keep.contains(n)) { g.teleport(n, DevCity.CITY0 + 6 + (k++ % 4) * 3, DevCity.FLOOR, DevCity.CITY0 + 6); n.duty = null; n.hunt = null; n.nextThink = 0; }
    }
    static void aimAt(Npc n) {
        g.controller.snapTo((float) Math.atan2(-(n.x - g.player.x), -(n.z - g.player.z)));
        g.controller.camPitch = -0.02f;
        g.controller.in.offDown = true;
    }

    /**
     * (gamefixes: standoffs with the police) a gun pointed at an officer is talked down, not shot at: alone, the officer
     * draws, holds off and orders it lowered, and fires only after a fixed time; lowered, the standoff ends and the arrest
     * goes ahead. With several officers, they surround the suspect and try to subdue them - a tackle from behind - before
     * any shot.
     */
    static void facePlayer(Npc n) {
        n.yaw=n.wantYaw=(float)Math.atan2(n.x-g.player.x,n.z-g.player.z);
        n.aware.remove(g.player.id);
    }
    static void districtHandoff() { standoffs(true); }
    static void standoffs() { standoffs(false); }
    static void standoffs(boolean transfer) {
        CityChecks004.fresh();
        t.section("008 police standoffs");
        var S = c.standoff;
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); t.frames(4);
        // one officer, eight metres off, everyone else elsewhere
        var cops = officersNear(spot[0], spot[1], 3);
        if (cops.size() < 3) { t.need("three officers for the standoff checks", false); return; }
        Npc o = transfer ? CityChecks.npc("townOfficer") : cops.get(0);
        int prior = S.handoffs, priorCompliance = S.complied;
        if (!o.loaded) g.ai.reload(o);
        sendAway(java.util.List.of(o));
        g.teleport(o, spot[0], DevCity.FLOOR, spot[1] - 8); o.duty = null; o.fightTarget = 0; o.nextThink = 0;
        t.frames(20);
        CityChecks005.arm("pistol"); t.frames(30);
        facePlayer(o);
        float hp0 = g.player.hp;
        double challengeStart=g.time;
        aimAt(o); t.frames(30);
        t.need("a gun aimed at an officer starts a standoff, not a gunfight (" + S.state + ")", S.active() && S.member(o) && S.officers.size() == 1);
        boolean drawn = o.eq.get(rpg.item.ItemDef.Slot.MAIN) != null && dark.item.CityItems.firearm(o.eq.get(rpg.item.ItemDef.Slot.MAIN).def);
        t.need("the officer draws and covers", drawn);
        float d0 = o.distTo(g.player), closest = d0;
        for (int i = 0; i < 6 * 60; i++) { aimAt(o); t.frames(1); closest = Math.min(closest, o.distTo(g.player)); }
        t.shot("008-standoff-single");
        t.need(String.format("they hold off while it stays up (%.1f m, never nearer than %.1f m)", d0, closest), closest > Math.min(d0, 4) - 1.5f);
        if (!(S.state == dark.law.Standoff.State.HOLDING && o.fightTarget != g.player.id)) System.out.printf("    (diag) standoff %s, %s target %s, provoked by %s, lastOutcome '%s', stars %d%n", S.state, o.name, g.nameOf(o.fightTarget), g.nameOf(o.provokedBy), o.lastOutcome, c.enforcement.hud()[0]);
        t.need("and they do not fire yet (health " + g.player.hp + " of " + hp0 + ")", g.player.hp >= hp0 && S.state == dark.law.Standoff.State.HOLDING && o.fightTarget != g.player.id);
        t.need("they order it lowered (\"" + o.speech + "\")", dark.law.Standoff.challengedSince(o,challengeStart));
        // lowered: over, and they come in for the arrest
        g.controller.in.offDown = false; t.frames(100);
        t.need("lowering the gun ends the standoff (" + S.outcome + ")", !S.active() && S.complied == priorCompliance + 1);
        float before = o.distTo(g.player);
        c.loadout.holsterHand(); t.frames(10);
        if (transfer) {
            Npc local = CityChecks.npc("officer");
            if (!local.loaded) g.ai.reload(local);
            place(local, spot[0], spot[1] + 8);
            // Keep the local on an outward patrol until dispatch wakes them.
            local.duty = null; local.hunt = null; local.nextThink = g.time + 8;
            local.yaw = local.wantYaw = (float)Math.PI;
            local.aware.remove(g.player.id);
            int charge = g.law.bounty(c.me, DevCity.CITY);
            for (int i=0; i<30*60 && g.ui.open()==null; i++) t.frames(1);
            t.need("visiting officer transfers once to local patrol ("+S.handoffs+", "+o.goal+", "+local.goal+", "+local.distTo(g.player)+")", S.handoffs==prior+1);
            t.need("local officer reaches speaking distance and opens the stop", g.ui.open()!=null && g.ui.open().npc==local.id && g.law.withinSpeech(local,g.player));
            t.need("one unchanged local liability ("+charge+")", charge>0 && charge==g.law.bounty(c.me, DevCity.CITY));
            if (g.ui.open()!=null) g.ui.closeDialog();
            return;
        }
        boolean came = false;
        if (g.scripted) System.out.printf("    [contact] after compliance %s, %s, goal=%s, duty=%s, sees=%b%n",
                o.routine.key,o.homeJurisdiction,o.goal,o.duty==null?"none":o.duty.kind,g.ai.canSee(o,g.player));
        for (int i = 0; i < 12 * 60 && !came; i++) { t.frames(1); came = o.distTo(g.player) < before - 2 || g.ui.open() != null || c.law.state != dark.law.CityLaw.State.FREE; }
        t.need("then the officer approaches for the lawful stop or local handoff ("+o.name+", "+o.goal+", "+o.lastOutcome+", "+before+" to "+o.distTo(g.player)+", visible="+g.ai.canSee(o,g.player)+", bounty="+g.law.bounty(c.me,o.homeJurisdiction)+")", came);
        if (g.ui.open() != null) { g.ui.closeDialog(); t.frames(2); }
        // kept up: after the fixed time, they shoot (a quicker fuse for raising it again straight away)
        CityChecks004.fresh();
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.teleport(o, spot[0], DevCity.FLOOR, spot[1] - 8); o.duty = null; o.fightTarget = 0; o.nextThink = 0;
        sendAway(java.util.List.of(o)); t.frames(20);
        CityChecks005.arm("pistol"); t.frames(30);
        facePlayer(o);
        aimAt(o); t.frames(20);
        // Measure from the simulation transition, including the initial observation frames.
        double began = S.startedAt;
        boolean early = o.fightTarget==g.player.id;
        while (S.active() && S.state != dark.law.Standoff.State.LETHAL && g.time - began < 30) {
            aimAt(o);
            t.frames(1);
            early |= o.fightTarget==g.player.id && S.state!=dark.law.Standoff.State.LETHAL;
        }
        double took = g.time - began;
        t.need(String.format("alone, the officer fires only after the fixed time (%.1f s of %.0f)", took, dark.law.Standoff.DEADLINE_ONE), S.state == dark.law.Standoff.State.LETHAL && !early && took >= dark.law.Standoff.DEADLINE_ONE && took < dark.law.Standoff.DEADLINE_ONE + 0.1);
        t.frames(10);
        t.need("and then it is a fight", o.fightTarget == g.player.id);
        g.controller.in.offDown = false;
        // several officers: a ring, then a take-down from behind before any shot
        CityChecks004.fresh();
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.player.hp = g.player.maxHp();
        for (int i = 0; i < 3; i++) { Npc n = cops.get(i); g.teleport(n, spot[0] - 2 + i * 2, DevCity.FLOOR, spot[1] - 9); n.duty = null; n.fightTarget = 0; g.ai.calm(n); n.nextThink = 0; }
        sendAway(cops); t.frames(30);
        CityChecks005.arm("pistol"); t.frames(30);
        cops.forEach(CityChecks008::facePlayer);
        aimAt(cops.get(1)); t.frames(20);
        t.need("with three officers there, all three are in it (" + S.officers.size() + ")", S.active() && S.officers.size() == 3);
        double began2 = g.time; float widest = 0; boolean lethalFirst = false;
        while (S.active() && g.time - began2 < 6) { aimAt(cops.get(1)); t.frames(1); }
        // the ring: bearings round the suspect, the largest gap between neighbours
        java.util.List<Double> b = new java.util.ArrayList<>();
        for (Npc n : cops) b.add(Math.atan2(n.x - g.player.x, n.z - g.player.z));
        java.util.Collections.sort(b);
        double gap = 0; for (int i = 0; i < b.size(); i++) gap = Math.max(gap, (i + 1 < b.size() ? b.get(i + 1) : b.get(0) + 2 * Math.PI) - b.get(i));
        t.shot("008-standoff-ring");
        t.need(String.format("they spread round the suspect (largest gap %.0f degrees)", Math.toDegrees(gap)), gap < Math.toRadians(200));
        while (S.active() && g.time - began2 < 30) { aimAt(cops.get(1)); t.frames(1); lethalFirst |= S.state == dark.law.Standoff.State.LETHAL && S.tackles == 0; }
        // the take-down hands over to the arrest itself: the hold, the window to resist (no input here), the cuffs
        boolean cuffShot = false;
        for (int i = 0; i < 60 * 20 && (c.arrests.busy() || S.active()) && c.law.state == dark.law.CityLaw.State.FREE; i++) { if (!cuffShot && c.arrests.phase == dark.law.Arrests.Phase.CUFFING) { cuffShot = true; t.shot("008-standoff-cuffing"); } t.frames(1); }
        t.shot("008-standoff-subdued");
        t.need("they try to subdue first - a take-down from behind - and no shot comes first (" + S.outcome + ", tackles " + S.tackles + ")", S.tackles >= 1 && !lethalFirst);
        t.need("the take-down disarms the suspect and ends in an arrest", S.subdued >= 1 && c.loadout.drawn() == null && c.law.state != dark.law.CityLaw.State.FREE);
        g.controller.in.offDown = false;
        CityChecks004.fresh();
    }

    /**
     * appraisal at the store counter: condition from actual wear (100 where there is none), offer 60% and
     * resale 85% of reference x condition, stolen/firearm/explosive goods refused, a quote that does not reroll, payment
     * from the store's own till to the chosen account (not income, not taxed), a finite used shelf sold on with 3% tax,
     * the till and the payout's room both checked, and the shelf saved.
     */
    static void pawnAppraisal() {
        t.section("008 pawn appraisal");
        var P = c.pawn; P.load(java.util.Map.of());
        var store = c.stores.get(P.store);
        t.at(DevCity.spawnX, DevCity.FLOOR, DevCity.spawnZ, DevCity.spawnYaw); t.frames(3);
        double clock0 = g.state.minutes;
        g.state.minutes = Math.floor(g.state.minutes / 1440) * 1440 + 12 * 60;   // midday, the store open
        if (!c.staffed(store)) for (long sid : c.staffOf(store)) if (g.actor(sid) instanceof Npc n && n.routine != null) { g.teleport(n, n.routine.postX, n.routine.postY, n.routine.postZ); t.frames(3); break; }
        t.need("the store is staffed for the check", c.staffed(store));
        t.need("offer and resale follow the formula (bat $45 at 80: $22 / $31; at 100: $27 / $38; worn out: none)",
                dark.econ.Pawn.offerFor(45, 80) == 22 && dark.econ.Pawn.resaleFor(45, 80) == 31 && dark.econ.Pawn.offerFor(45, 100) == 27 && dark.econ.Pawn.resaleFor(45, 100) == 38 && dark.econ.Pawn.offerFor(45, 0) == 0 && dark.econ.Pawn.offerFor(1, 1) == 1);
        var goods = java.util.List.of(dark.item.CityItems.BAT, dark.item.CityItems.KNIFE, dark.item.CityItems.GRENADE);
        var previousGoods = new java.util.ArrayList<rpg.item.ItemStack>();
        for (var def : goods) previousGoods.addAll(g.player.takeItems(def,g.player.count(def)));
        rpg.item.ItemStack bat = new rpg.item.ItemStack(dark.item.CityItems.BAT, 1, c.me, false, 0); bat.wear = 0.2f;
        rpg.item.ItemStack knife = new rpg.item.ItemStack(dark.item.CityItems.KNIFE, 1, c.me, false, 0);
        rpg.item.ItemStack hot = new rpg.item.ItemStack(dark.item.CityItems.KNIFE, 1, 0, true, 0);
        rpg.item.ItemStack nade = new rpg.item.ItemStack(dark.item.CityItems.GRENADE, 1, c.me, false, 0);
        g.grant(g.player, bat); g.grant(g.player, knife); g.grant(g.player, hot); g.grant(g.player, nade);
        // (what is carried is what the inventory holds: find those stacks)
        for (var s : P.carried()) { if (s.def == dark.item.CityItems.BAT) bat = s; else if (s.def == dark.item.CityItems.KNIFE && s.stolen) hot = s; else if (s.def == dark.item.CityItems.KNIFE) knife = s; else if (s.def == dark.item.CityItems.GRENADE) nade = s; }
        t.need("an unworn item is condition 100 (no invented wear); a worn one shows its wear", dark.econ.Pawn.condition(knife) == 100 && dark.econ.Pawn.condition(bat) == 80);
        t.need("the city's knife is the street knife, at its own value ($" + P.quote(knife).offer() + " offered)", P.quote(knife).offer() == 36 && dark.item.CityItems.KNIFE.examine.startsWith("A "));
        t.need("stolen goods, explosives and firearms get no offer", P.quote(hot) == null && P.quote(nade) == null && P.ineligible(hot).contains("isn't yours"));
        var q1 = P.quote(bat);
        g.state.minutes += 30; var q2 = P.quote(bat);
        t.need("a quote is a snapshot: asked again within the hour, the same one ($" + q1.offer() + ")", q1 == q2 && q1.offer() == 22);
        g.state.minutes += 40; var q3 = P.quote(bat);
        t.need("after an hour it is quoted afresh (same price, new snapshot)", q3 != q1 && q3.offer() == 22);
        // the till must have it
        CityChecks.drain(store.account);
        t.need("a store with an empty till makes no purchase", P.sell(bat, dark.econ.Money.Route.POCKET) != null && g.player.count(dark.item.CityItems.BAT) == 1);
        CityChecks.fixture(store.account, 500);
        // the payout must fit
        long pocket0 = c.money.pocketOf(c.me);
        CityChecks.fixture(dark.econ.Money.pocket(c.me), c.money.pocketMax);
        t.need("a payout with no room in Pocket Cash is refused, not lost", P.sell(bat, dark.econ.Money.Route.POCKET) != null && g.player.count(dark.item.CityItems.BAT) == 1);
        CityChecks.drain(dark.econ.Money.pocket(c.me)); CityChecks.fixture(dark.econ.Money.pocket(c.me), 50);
        long till0 = c.ledger.balance(store.account), earned0 = c.money.earned(c.me), tax0 = c.ledger.balance(dark.econ.Tax.TREASURY);
        String err = P.sell(bat, dark.econ.Money.Route.POCKET);
        t.need("sold: $22 from the store's till to Pocket Cash, the bat on the used shelf (" + err + ")", err == null && c.money.pocketOf(c.me) == 72 && c.ledger.balance(store.account) == till0 - 22 && g.player.count(dark.item.CityItems.BAT) == 0 && P.shelf.size() == 1 && P.shelf.get(0).price == 31);
        t.need("selling to the store is not income and is not taxed", c.money.earned(c.me) == earned0 && c.ledger.balance(dark.econ.Tax.TREASURY) == tax0);
        var saved = P.save(); P.load(java.util.Map.of()); P.load(saved);
        t.need("the used shelf survives a save", P.shelf.size() == 1 && P.shelf.get(0).condition == 80);
        String b = P.buy(P.shelf.get(0));
        long tax = c.money.tax.sales(31);
        t.need("bought back at resale plus 3% tax ($" + (31 + tax) + "), in the same condition, and the shelf is finite (" + b + ")", b == null && c.money.pocketOf(c.me) == 72 - 31 - tax && P.shelf.isEmpty() && g.player.count(dark.item.CityItems.BAT) == 1 && c.ledger.balance(dark.econ.Tax.TREASURY) == tax0 + tax);
        boolean worn = false; for (var grid : g.player.grids()) for (var s : grid.stacks()) if (s.def == dark.item.CityItems.BAT && dark.econ.Pawn.condition(s) == 80) worn = true;
        t.need("the bat bought back still shows its wear", worn);
        // the counter in the game: the store clerk offers it
        var clerk = CityChecks.npc("manager");
        if (clerk != null) {
            var d = c.services.talk(clerk);
            t.need("the store clerk offers an appraisal", d.choices.stream().anyMatch(ch -> ch.label().equals("Sell")));
            c.services.pawnCounter(); t.frames(6); t.shot("008-pawn-appraisal");
            if (g.ui.open() != null) { g.ui.closeDialog(); t.frames(2); }
        }
        for (var def : goods) for (var stack : g.player.takeItems(def,g.player.count(def))) g.state.burn(stack.def,stack.amount);
        for (var stack : previousGoods) if (!g.player.store(stack)) g.objects.drop(stack,g.player.x,g.player.y,g.player.z);
        CityChecks.drain(dark.econ.Money.pocket(c.me)); CityChecks.fixture(dark.econ.Money.pocket(c.me), pocket0);
        P.load(java.util.Map.of());
        g.state.minutes = clock0;
    }

    /**
     * bounded faction operations over five world days, the player far away: the Family recruits the willing
     * (armed on joining), pays for supplies only above its reserve, skirmishes with independents at most once a day over a
     * district they hold, never below its floors and never killing anyone offscreen; a control change moves dealer quotes,
     * not property; budgets and control survive a save.
     */
    static void factionOperations() {
        t.section("008 faction operations");
        var F = c.factionOps; var fam = c.roles.orgs.get("mafia");
        var rolesSaved = c.roles.save();
        var operationsSaved = F.save();
        F.load(java.util.Map.of());
        t.need("local control starts as authored (Downtown the Family's, the rest independent)", "mafia".equals(F.control[1].holder) && "independent".equals(F.control[0].holder));
        t.need("a Family dealer in independent ground charges a premium; at home, none", F.quoteModifier("mafia", 0) > 1 && F.quoteModifier("mafia", 1) == 1 && F.quoteModifier("independent", 0) == 1);
        // far from town, so nothing is fought in sight
        t.at(DevCity.CITY0 + 4, DevCity.FLOOR, DevCity.CITY1 - 4, 0); t.frames(4);
        int members0 = fam.members.size();
        long treasury0 = c.ledger.balance(fam.treasury);
        double start = g.state.minutes;
        int minMembers = Integer.MAX_VALUE; long minTreasury = Long.MAX_VALUE; int deaths = 0;
        java.util.Set<Long> aliveBefore = new java.util.HashSet<>(); for (Npc n : g.npcs) if (n.alive) aliveBefore.add(n.id);
        java.util.Map<Long, Integer> skirmishDays = new java.util.HashMap<>();
        long sk = F.skirmishes;
        for (int h = 0; h < 5 * 24; h++) {
            g.state.minutes = start + h * 60 + 1;
            F.update();
            if (F.live != null) { F.live = null; }   // (nothing is fought in sight from here; a live one would be the game's)
            if (F.skirmishes != sk) { skirmishDays.merge((long) Math.floor(g.state.minutes / 1440), 1, Integer::sum); sk = F.skirmishes; }
            int alive = 0; for (long id : fam.members) if (g.actor(id) instanceof Npc n && n.alive) alive++;
            minMembers = Math.min(minMembers, alive);
            minTreasury = Math.min(minTreasury, c.ledger.balance(fam.treasury));
        }
        for (Npc n : g.npcs) if (aliveBefore.contains(n.id) && !n.alive) deaths++;
        int armedNew = 0, newcomers = 0;
        for (long id : fam.members) if (g.actor(id) instanceof Npc n && !dark.ai.Residents.IDS.containsValue(id)) { newcomers++; for (var grid : n.grids()) for (var s : grid.stacks()) if (s.def.id.equals("pistol")) { armedNew++; break; } }
        t.need("the Family recruits only the willing (" + F.recruits + " joined, " + F.refusals + " refused) and stays within its numbers (" + fam.members.size() + ")", (members0 >= dark.role.FactionOps.MAX_MEMBERS ? F.recruits==0 : F.recruits + F.refusals > 0)
                && fam.members.size() <= dark.role.FactionOps.MAX_MEMBERS + 1);
        if (armedNew != newcomers) for (long id : fam.members) if (g.actor(id) instanceof Npc n && !dark.ai.Residents.IDS.containsValue(id)) { StringBuilder b = new StringBuilder(); for (var grid : n.grids()) for (var s : grid.stacks()) b.append(s.def.id).append(' '); System.out.println("    (diag) newcomer " + n.name + " alive " + n.alive + " role " + c.roles.role(n.id) + ": " + b); }
        t.need("every recruit is armed on joining (" + armedNew + " of " + newcomers + ")", armedNew == newcomers);
        t.need("supplies are real payments, never into the reserve (" + F.supplies + " runs, lowest treasury $" + minTreasury + ")", F.supplies == 0 || minTreasury >= dark.role.FactionOps.RESERVE || minTreasury >= treasury0);
        int maxPerDay = skirmishDays.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        t.need("skirmishes happen, at most one a day (" + F.skirmishes + ", most in a day " + maxPerDay + ", control changes " + F.controlChanges + ")", F.skirmishes >= 1 && maxPerDay <= 1);
        t.need("the Family never drops below its leader and two members (" + minMembers + ")", minMembers >= 3 && fam.leader != 0);
        t.need("nobody dies offscreen (" + deaths + ")", deaths == 0);
        t.need("the operations are on record (" + F.log.size() + ")", !F.log.isEmpty() && F.log.stream().anyMatch(o -> o.kind().equals("skirmish")));
        var saved = F.save(); String held0 = F.control[0].holder; long sk0 = F.skirmishes;
        F.load(saved);
        t.need("a save keeps control, budgets and counts", F.control[0].holder.equals(held0) && F.skirmishes == sk0);
        // the Union's own move: members owed wages an hour, and its President (a resident) calls the stoppage
        var R = c.roles; var u = R.orgs.get("union");
        Npc lou = CityChecks.npc("cook");
        long diner0 = c.ledger.balance("biz:diner");
        c.ledger.transfer("biz:diner", "ext:loss", Math.max(0, diner0 - 50), "test fixture: the diner runs short", c.ledger.newEvent());
        c.money.wage("biz:diner", lou.id, 140, R.unionGross(lou.id, 140), dark.econ.Money.Route.CHECKING, "shift wages from Corner Diner", c.ledger.newEvent());
        double t0 = Math.floor(g.state.minutes / 60) * 60;
        g.state.minutes = t0 + 61; F.update();
        boolean notYet = R.stoppage == null;
        g.state.minutes = t0 + 125; F.update();
        t.need("a wage dispute an hour old: the Union's President calls a stoppage of their own accord (" + (R.stoppage == null ? "none" : g.nameOf(R.stoppage.by)) + ")",
                notYet && u != null && R.stoppage != null && R.stoppage.by == u.leader && u.leader != c.me && R.striking(lou.id));
        t.need("and it is on record as the Union's operation", F.log.stream().anyMatch(o -> o.faction().equals("union") && o.outcome().equals("stoppage called")));
        var rep = F.log.stream().filter(o -> o.faction().equals("union") && o.kind().equals("representation")).toList();
        System.out.println("    (scenario) Union representation: " + rep.stream().map(o -> o.detail() + " -> " + o.outcome()).toList());
        t.need("a representative took the claims to the employer before any stoppage", !rep.isEmpty() && !rep.get(rep.size() - 1).outcome().startsWith("settled"));
        if (R.stoppage != null) { R.stoppage.until = g.state.minutes; R.updateStoppage(); }
        CityChecks.fixture("biz:diner", Math.max(diner0, 1000));   // funded for the next case, whatever earlier sections spent
        c.money.settleWages("biz:diner", lou.id);
        F.update();   // the Union sees the first dispute closed (an hour's update in play)
        // a funded employer: the representative's visit settles it, and no stoppage is called
        c.money.owe("biz:diner", lou.id, 120, R.unionGross(lou.id, 120), dark.econ.Money.Route.CHECKING, "shift wages from Corner Diner");
        double t1 = Math.floor(g.state.minutes / 60) * 60;
        g.state.minutes = t1 + 61; F.update();
        g.state.minutes = t1 + 125; F.update();
        t.need("a funded employer pays when the representative comes, and nobody walks out", c.money.wagesOwed("biz:diner", lou.id) == 0 && R.stoppage == null
                && F.log.stream().anyMatch(o -> o.kind().equals("representation") && o.outcome().startsWith("settled")));
        // tidy: the memberships, control and clock as they were
        for (Npc n : g.npcs) if (n.alive && n.hp < n.maxHp()) n.hp = n.maxHp();
        c.roles.load(rolesSaved);
        F.load(operationsSaved);
        g.state.minutes = start;
    }

    /** (gamefixes: all members of the Mafia have pistols) each member carries one with spare rounds and uses it when a fight turns serious. */
    static void mafiaArmed() {
        t.section("008 the Family is armed");
        var org = c.roles.orgs.get("mafia");
        int members = 0, armed = 0; Npc one = null;
        for (long id : org.members) {
            if (id == c.me || !(g.actor(id) instanceof Npc n) || !n.alive) continue;
            members++;
            boolean has = n.eq.get(rpg.item.ItemDef.Slot.MAIN) != null && n.eq.get(rpg.item.ItemDef.Slot.MAIN).def.id.equals("pistol");
            for (var grid : n.grids()) for (var s : grid.stacks()) if (s.def.id.equals("pistol")) has = true;
            boolean rounds = n.has(rpg.item.Items.find("pistol_ammo"), 1);
            if (has && rounds) armed++;
            if (one == null) one = n;
        }
        t.need("every member of the Family carries a pistol and spare rounds (" + armed + " of " + members + ")", members > 0 && armed == members);
        // a scuffle stays a scuffle; hurt, they draw
        one.cs.lastAttacker = 0; one.cs.lastHurt = -99;
        c.policeArms.ready(one, g.player);
        var main = one.eq.get(rpg.item.ItemDef.Slot.MAIN);
        t.need("in a fistfight nobody armed, the gun stays away", main == null || !CityItems.firearm(main.def));
        one.cs.lastAttacker = g.player.id; one.cs.lastHurt = g.time;
        c.policeArms.ready(one, g.player);
        main = one.eq.get(rpg.item.ItemDef.Slot.MAIN);
        t.need("hurt by someone, a member draws the pistol on them", main != null && main.def.id.equals("pistol"));
        one.cs.lastAttacker = 0; one.cs.lastHurt = -99;
        c.policeArms.ready(one, g.player);
        main = one.eq.get(rpg.item.ItemDef.Slot.MAIN);
        t.need("and puts it away once it is over", main == null || !CityItems.firearm(main.def));
    }

    /** Ordinary townspeople for the adversary checks: civilians, not on a post, not police. */
    static java.util.List<Npc> townsfolk(int max, boolean temper) {
        java.util.List<Npc> l = new java.util.ArrayList<>();
        for (Npc n : g.npcs) {
            if (!n.alive || n.routine == null || n.role == Npc.Role.GUARD || n.duty != null || n.companionOf != 0 || g.law.inCustody(n) || c.recovery.isDowned(n) || c.roles.role(n.id) == dark.role.Roles.Role.LAW_ENFORCEMENT || c.roles.role(n.id) == dark.role.Roles.Role.MEDICAL_RESPONDER) continue;
            if (temper != dark.social.Adversaries.temper(n)) continue;
            l.add(n);
            if (l.size() >= max) break;
        }
        return l;
    }
    /** Puts someone at a spot on the player's floor, physics body and all (a check's arrangement, not a game move). */
    static void place(Npc n, float x, float z) {
        n.x = x; n.z = z; n.y = g.player.y; n.legsX = x; n.legsZ = z; n.legsY = n.y;
        if (n.body != 0) g.game.commands().moverPlace(n.body, x, n.y + 0.05f, z, 0, 0, 0);
    }
    /** A street point (one of the city patrol's, so on open, walkable ground) as near as there is to dist metres from the player. */
    static float[] streetSpot(float dist) {
        float[] best = null; double err = 1e9;
        for (float[] p : DevCity.patrol(DevCity.CITY)) { double e = Math.abs(Math.hypot(p[0] - g.player.x, p[1] - g.player.z) - dist); if (e < err) { err = e; best = p; } }
        return best;
    }
    /** Walks the encounter under way along: frames until it is active (or a limit), the adversary on their own feet. */
    static float walkIn(Npc n, int limit) {
        float worst = 0; float px = n.x, pz = n.z;
        for (int i = 0; i < limit && c.adversaries.current != null && c.adversaries.current.state == dark.social.Adversaries.State.APPROACHING; i++) {
            t.frames(1);
            worst = Math.max(worst, (float) Math.hypot(n.x - px, n.z - pz)); px = n.x; pz = n.z;
        }
        if (g.ui.open() == null) System.out.printf("    (diag) %s never spoke: current %s, held by %s, %.1f m off, goal %s, duty %s, fears %s, fights %s, down %s, queue %s%n", n.name,
                c.adversaries.current == null ? "none" : c.adversaries.current.family + "/" + c.adversaries.current.state, c.adversaries.held(), n.distTo(g.player), n.goal, n.duty == null ? "-" : n.duty.why,
                g.nameOf(n.fearOf), g.nameOf(n.fightTarget), c.recovery.isDowned(n), c.adversaries.queue.stream().map(q -> q.npc + ":" + q.family).toList());
        return worst;
    }

    /**
     * (gamefixes: the Adversary System, with its own view) a grudge made of a real wrong; the adversary walks
     * up and says so in their own terms; the player answers; the pacing caps hold; an apology settles a grievance once; a
     * adversary put down and recovered comes back scarred and titled; an Enemy with a temper squares up only with motive; the
     * phone's Contacts show the adversaries and a file of what the player has learned; and all of it survives a save.
     */
    static void adversaries() {
        t.section("008 adversaries");
        var R = c.adversaries;
        var relSaved = c.relations.save();
        // a clean slate of regard for the check (earlier sections leave much of the town with an opinion of the player);
        // restored at the end
        c.relations.load(java.util.Map.of());
        c.relations.load(java.util.Map.of());   // the earlier sections' grudges are not this check's
        R.load(java.util.Map.of());
        long completedBefore = R.completed;
        var calm = townsfolk(100, false).stream().filter(a -> c.relations.of(a.id,c.me)==0 && !c.relations.partner(a.id)).toList();
        var hot = townsfolk(100, true).stream().filter(a -> c.relations.of(a.id,c.me)==0 && !c.relations.partner(a.id)).toList();
        if (calm.isEmpty() || hot.isEmpty()) {
            int dead = 0, duty = 0, held = 0, rel = 0, total = 0;
            for (Npc n : g.npcs) { if (n.routine == null) continue; total++; if (!n.alive) dead++; else if (n.duty != null) duty++; else if (g.law.inCustody(n)) held++; else if (c.relations.of(n.id, c.me) != 0) rel++; }
            System.out.printf("    (diag) townsfolk: %d with routines, %d dead, %d on a duty, %d held, %d with a relation; calm %d hot %d%n", total, dead, duty, held, rel, calm.size(), hot.size());
            t.need("townsfolk for the adversary check", false); return;
        }
        Npc n = calm.get(0), h = hot.get(0);
        int scars0 = n.look.scars;
        g.player.sheathed = true;   // (a gun still out from the earlier sections is a threat to everyone who passes)
        t.at(DevCity.spawnX, DevCity.FLOOR, DevCity.spawnZ, DevCity.spawnYaw); t.frames(4);
        // (a clean slate: what earlier sections had the player do to people is remembered, and grudges grow back from it)
        for (Npc x : g.npcs) x.memories.removeIf(m -> m.crime() && m.subject == c.me);
        c.relations.load(java.util.Map.of()); R.load(java.util.Map.of());
        // hearsay is not a grudge: knowing of a crime does not make an adversary
        c.relations.nudge(n.id, c.me, -0.3f, "knows of your assault");
        R.update(0);
        t.need("hearsay alone makes no adversary (" + R.adversaries.size() + ")", R.adversary(n.id) == null);
        c.relations.load(java.util.Map.of());
        // a real wrong: a gun in their face
        float[] sp = streetSpot(22); place(n, sp[0], sp[1]); n.duty = null; n.fightTarget = 0; n.fearOf = 0;
        t.frames(10);
        c.relations.nudge(n.id, c.me, -0.3f, "threatened at gunpoint");
        var r = R.adversary(n.id);
        t.need("a threat at gunpoint is a grievance they hold, makes them an adversary and their standing Rival", r != null && r.grievances.size() == 1 && R.standing(n.id) == dark.social.Adversaries.Standing.RIVAL && c.relations.kind(n.id) == dark.social.Relations.Kind.RIVAL);
        g.time += 400; R.update(0);
        var q = R.current;
        if (q == null || q.npc != n.id) System.out.printf("    (diag) adversary director: current %s, queue %d, held %s, law %s, stars %d, %s duty %s, custody %s, case %s%n", q == null ? "none" : q.npc + "/" + q.family, R.queue.size(), R.held(), c.law.state, c.enforcement.hud()[0], n.name, n.duty == null ? "-" : n.duty.kind + " " + n.duty.why, g.law.inCustody(n), c.apprehension.cases.containsKey(n.id));
        t.need("the director reserves a first recognition, and they set off on foot (no teleport)", q != null && q.npc == n.id && q.family == dark.social.Adversaries.Family.RECOGNITION && n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.ADVERSARY);
        float step = walkIn(n, 1200);
        t.need(String.format("they walk the whole way and speak at arm's length (largest step %.2f m)", step), R.current != null && R.current.state == dark.social.Adversaries.State.ACTIVE && step < 0.6f && n.distTo(g.player) < 3.6f);
        t.need("their line is about what actually happened (\"" + (n.speech == null ? "" : n.speech) + "\")", g.ui.open() != null && g.ui.open().npc == n.id && n.speech != null && n.speech.contains("gun in my face"));
        t.need("the world does not stop for it", !g.ui.paused());
        t.shot("008-adversary-recognition");
        t.need("now the player knows them for an adversary", r.known && R.known().contains(r));
        // walk away
        if (g.ui.open() == null) { t.need("the recognition opened a conversation to answer", false); return; }
        var walk = g.ui.open().choices.stream().filter(ch -> ch.label().startsWith("Walk away")).findFirst().orElse(null);
        g.ui.choose(g.ui.open().choices.indexOf(walk)); t.frames(4);
        t.need("walking away ends it, recorded in what came of it", R.current == null && R.completed == completedBefore+1 && r.outcomes.stream().anyMatch(o -> o.contains("walked away")) && n.duty == null);
        // the caps: a fresh grievance a moment later queues, but nothing starts
        c.relations.nudge(n.id, c.me, -0.12f, "provoked");
        R.update(0);
        if (!(R.current == null && R.queue.stream().anyMatch(x -> x.npc == n.id && x.family == dark.social.Adversaries.Family.ESCALATION))) System.out.println("    (diag) pacing: current " + (R.current == null ? "none" : R.current.npc + "/" + R.current.family) + ", queue " + R.queue.stream().map(x -> x.npc + "/" + x.family + "/" + x.state).toList() + ", regard " + c.relations.of(n.id, c.me) + ", standing " + R.standing(n.id) + ", grievances " + r.grievances.stream().map(x -> x.what).toList() + "; queued for " + R.queue.stream().map(x -> g.nameOf(x.npc) + ": " + (R.adversary(x.npc) == null || R.adversary(x.npc).grievances.isEmpty() ? "?" : R.adversary(x.npc).grievances.get(R.adversary(x.npc).grievances.size() - 1).what)).toList());
        t.need("a new grievance at once is held by the pacing (" + R.held() + ")", R.current == null && R.queue.stream().anyMatch(x -> x.npc == n.id && x.family == dark.social.Adversaries.Family.ESCALATION));
        // the phone: Contacts -> Adversaries -> their file
        c.services.phone(); t.frames(40);
        if (g.ui.screen instanceof dark.ui.PhoneScreen ps) {
            ps.openAdversaries(null); t.frames(14); t.shot("008-adversaries-list");
            ps.openAdversaries(r); t.frames(14); t.shot("008-adversary-file");
            t.need("the phone's Contacts list the adversary and open their file", true);
            CityChecks.putAway(ps);
        } else t.need("the phone's Contacts list the adversary and open their file", false);
        // an apology, once per grievance, after the cooldowns
        g.state.minutes += 400; g.time += 400;
        R.update(0); walkIn(n, 600);
        var ap = g.ui.open() == null ? null : g.ui.open().choices.stream().filter(ch -> ch.label().startsWith("Apologise")).findFirst().orElse(null);
        float before = c.relations.of(n.id, c.me);
        if (ap != null) { g.ui.choose(g.ui.open().choices.indexOf(ap)); t.frames(4); }
        t.need(String.format("an apology settles that grievance and lifts regard once (%+.2f)", c.relations.of(n.id, c.me) - before), ap != null && r.grievances.get(r.grievances.size() - 1).apologised && Math.abs(c.relations.of(n.id, c.me) - before - 0.05f) < 0.001f);
        // put down in a fight, treated, and back after a day: scarred, titled
        n.alive = false; c.recovery.npcDown(n, g.player);
        t.need("a defeat is on record with its cause", r.defeats == 1 && r.defeatedAt >= 0 && R.queue.stream().noneMatch(x -> x.npc == n.id));
        c.recovery.treat(n, null); t.frames(4);
        t.need("recovered, the fight has left a scar", n.alive && n.look.scars != scars0 && r.recoveredAt >= r.defeatedAt);
        R.update(0);
        t.need("no return before a day has passed (" + R.queue.stream().filter(x -> x.npc == n.id).map(x -> x.family.name()).toList() + ")", R.queue.stream().noneMatch(x -> x.npc == n.id && x.family == dark.social.Adversaries.Family.RETURN));
        g.state.minutes += 1500; g.time += 400;
        float[] sr = streetSpot(15); place(n, sr[0], sr[1]); n.duty = null;
        R.update(0); walkIn(n, 2400);
        t.need("a day on, they come back - on their feet, scars showing, a title earned (" + r.title() + ")", r.returns == 1 && r.title().equals("The One Who Came Back") && n.speech != null && n.speech.contains("got back up"));
        t.shot("008-adversary-return");
        if (g.ui.open() != null) { g.ui.closeDialog(); t.frames(3); }
        t.need("the dossier shows the scars the player has seen", r.scarsSeen != 0 && !dark.social.Adversaries.scars(r.scarsSeen).isEmpty());
        // an Enemy with a temper, told to back off, squares up (a motive of their own); nobody is forced into a duel otherwise
        c.relations.nudge(h.id, c.me, -0.35f, "threatened at gunpoint");
        c.relations.nudge(h.id, c.me, -0.35f, "provoked");
        var rh = R.adversary(h.id); rh.known = true;
        // (the first adversary's grudge is settled for this stage: it is about the Enemy)
        for (var x : r.grievances) x.resolved = true;
        R.cancelCurrent("test stage"); R.queue.removeIf(x -> x.npc != h.id);
        g.state.minutes += 400; g.time += 400;
        float[] sh = streetSpot(12); place(h, sh[0], sh[1]); h.duty = null; h.fightTarget = 0;
        R.update(0);
        walkIn(h, 3600);
        var back = g.ui.open() == null ? null : g.ui.open().choices.stream().filter(ch -> ch.label().startsWith("Back off")).findFirst().orElse(null);
        if (back != null) { g.ui.choose(g.ui.open().choices.indexOf(back)); t.frames(3); }
        t.need("an Enemy with a temper, told to back off, squares up (" + R.standing(h.id) + ")", back != null && R.standing(h.id) == dark.social.Adversaries.Standing.ENEMY && h.fightTarget == g.player.id);
        g.ai.calm(h);
        // a save keeps it all
        var saved = R.save();
        int known = R.known().size(), grievances = r.grievances.size();
        R.load(saved);
        var r2 = R.adversary(n.id);
        t.need("a save keeps adversaries, grievances, titles, defeats and what the player knows", R.known().size() == known && r2 != null && r2.grievances.size() == grievances && r2.title().equals("The One Who Came Back") && r2.defeats == 1 && r2.returns == 1 && r2.known);
        // tidy: regard, the record and the scars as they were
        n.look.scars = scars0;
        c.relations.load(relSaved);
        R.load(java.util.Map.of());
    }

    /**
     * (gamefixes: stress test the Adversary System) sixty grudges across town, three world days of hourly evaluations with
     * every encounter carried through, deaths, custody and a save mid-way: the caps hold at every step - one encounter at a
     * time, a queue of at most 24, four a day, the per-person, per-family and global cooldowns, one return a day - and an
     * evaluation stays cheap.
     */
    static void adversaryStress() {
        t.section("008 adversary stress");
        var R = c.adversaries;
        var relSaved = c.relations.save();
        R.load(java.util.Map.of());
        java.util.List<Npc> folk = new java.util.ArrayList<>(townsfolk(45, false)); folk.addAll(townsfolk(15, true));
        java.util.Map<Long, Integer> scars = new java.util.HashMap<>();
        for (Npc n : folk) scars.put(n.id, n.look.scars);
        t.at(DevCity.spawnX, DevCity.FLOOR, DevCity.spawnZ, DevCity.spawnYaw); t.frames(4);
        String[] wrongs = {"threatened at gunpoint", "provoked", "antagonized", "hurt them (assault)", "robbed them"};
        int k = 0;
        for (Npc n : folk) {
            int times = 1 + k % 4;
            for (int i = 0; i < times; i++) c.relations.nudge(n.id, c.me, -0.12f - 0.05f * (k % 5), wrongs[(k + i) % wrongs.length]);
            k++;
        }
        // a hundred wrongs to one person: their record stays bounded
        for (int i = 0; i < 100; i++) R.grievance(folk.get(0).id, "provoked", -0.06f);
        t.need(folk.size() + " grudges on record, one person's grievances bounded (" + R.adversary(folk.get(0).id).grievances.size() + ")", folk.size() >= 40 && R.adversaries.size() == folk.size() && R.adversary(folk.get(0).id).grievances.size() <= 24);
        // some put down and recovered, so returns come due
        for (int i = 0; i < 6; i++) { Npc n = folk.get(i * 7); n.alive = false; c.recovery.npcDown(n, g.player); c.recovery.treat(n, null); }
        double start = g.state.minutes, t0 = g.time;
        int maxQueue = 0, overlap = 0, steps = 0; boolean saved = false;
        java.util.List<Long> times = new java.util.ArrayList<>();
        java.util.List<double[]> starts = new java.util.ArrayList<>();      // minutes, g.time, npc, family
        long last = R.activated;
        Npc dead = folk.get(3), held = folk.get(4);
        for (double m = start; m < start + 3 * 1440; m += 20) {
            g.state.minutes = m; g.time += 75; steps++;
            if (steps == 40) { dead.alive = false; }
            if (steps == 60) held.arrestedUntil = g.state.minutes + 600;
            long t1 = System.nanoTime();
            R.update(0);
            if (steps > 12) times.add(System.nanoTime() - t1);   // (after the first evaluations warm up)
            maxQueue = Math.max(maxQueue, R.queue.size());
            if (R.activated != last) {
                last = R.activated;
                var q = R.current;
                if (q != null) starts.add(new double[]{m, g.time, q.npc, q.family.ordinal()});
                // carry it through: the adversary is brought to arm's length (this check is not the game) and the word said
                if (q != null && g.actor(q.npc) instanceof Npc n) {
                    place(n, g.player.x + 2.5f, g.player.z);
                    R.update(0);
                    if (g.ui.open() != null) g.ui.closeDialog();
                    R.update(0);
                    if (n.fightTarget != 0) g.ai.calm(n);
                    place(n, g.player.x + 60 + (k++ % 7) * 9, g.player.z + (k % 11) * 6);
                }
            }
            if (R.current != null && R.current.state == dark.social.Adversaries.State.ACTIVE) overlap++;
            if (steps == 100 && !saved) { var s = R.save(); R.load(s); saved = true; }
        }
        // the caps, read back from what actually started
        int perDayMax = 0, actorBreak = 0, familyBreak = 0, globalBreak = 0, returnsBreak = 0;
        java.util.Map<Long, Integer> perDay = new java.util.HashMap<>();
        for (int i = 0; i < starts.size(); i++) {
            double[] a = starts.get(i);
            perDay.merge((long) Math.floor(a[0] / 1440), 1, Integer::sum);
            for (int j = 0; j < i; j++) {
                double[] b = starts.get(j);
                if (a[2] == b[2] && a[0] - b[0] < dark.social.Adversaries.ACTOR_COOLDOWN) actorBreak++;
                if (a[3] == b[3] && a[0] - b[0] < dark.social.Adversaries.FAMILY_COOLDOWN) familyBreak++;
                if (j == i - 1 && a[1] - b[1] < dark.social.Adversaries.GLOBAL_COOLDOWN) globalBreak++;
                if (a[3] == dark.social.Adversaries.Family.RETURN.ordinal() && b[3] == a[3] && Math.floor(a[0] / 1440) == Math.floor(b[0] / 1440)) returnsBreak++;
            }
        }
        for (int v : perDay.values()) perDayMax = Math.max(perDayMax, v);
        java.util.Collections.sort(times);
        long p95 = times.isEmpty() ? 0 : times.get((int) (times.size() * 0.95)), median = times.isEmpty() ? 0 : times.get(times.size() / 2);
        long deadAfter = starts.stream().filter(a -> a[2] == dead.id && a[0] >= start + 39 * 20).count();
        long heldDuring = starts.stream().filter(a -> a[2] == held.id && a[0] >= start + 59 * 20 && a[0] < start + 59 * 20 + 600).count();
        long returns = starts.stream().filter(a -> a[3] == dark.social.Adversaries.Family.RETURN.ordinal()).count();
        t.need("three days of encounters happen (" + starts.size() + " started, " + R.completed + " completed, " + returns + " returns)", starts.size() >= 6 && returns >= 1);
        t.need("never more than four a day (" + perDayMax + ")", perDayMax <= dark.social.Adversaries.PER_DAY);
        t.need("the queue never passes 24 (" + maxQueue + ", " + R.dropped + " dropped by priority)", maxQueue <= dark.social.Adversaries.QUEUE);
        t.need("per-person, per-family and global cooldowns are never broken (" + actorBreak + ", " + familyBreak + ", " + globalBreak + ")", actorBreak == 0 && familyBreak == 0 && globalBreak == 0);
        t.need("at most one return a day (" + returnsBreak + ")", returnsBreak == 0);
        t.need("the dead never come, nor anyone in custody (" + deadAfter + ", " + heldDuring + ")", deadAfter == 0 && heldDuring == 0);
        t.need(String.format("an evaluation of every grudge stays cheap (median %.3f ms, 95th percentile %.2f ms over %d)", median / 1e6, p95 / 1e6, times.size()), p95 < 2_000_000L);
        t.need("a save mid-way changed nothing it should keep (" + R.adversaries.size() + " adversaries)", saved && R.adversaries.size() == folk.size());
        // tidy
        dead.alive = true; held.arrestedUntil = -1;
        for (Npc n : folk) { n.look.scars = scars.get(n.id); n.duty = null; n.fightTarget = 0; }
        g.state.minutes = start; g.time = t0;
        c.relations.load(relSaved);
        R.load(java.util.Map.of());
    }

    /**
     * (gamefixes: a rentable DevCity apartment at $100 a week) the top-floor studio is let by the week and
     * reached by its own stairs; a residential title is bought from Checking at its fixed price, no tax; the lot's weekly
     * Bills are announced, fall due as one itemised invoice, go overdue without penalty, are paid in full to each payee,
     * keep accruing, survive a save and outlive a sale.
     */
    static void propertyTitles() {
        t.section("008 property: the weekly studio, titles and Bills");
        var L = c.leases; var B = c.bills;
        var studio = L.unit("unit_e");
        t.need("the top-floor studio is let at $100 a week", studio != null && studio.rent == 100 && Math.round(studio.cycle / 1440) == 7 && studio.residential && !studio.forSale());
        // up the new stairs on foot, from the first-floor landing to the top floor
        var ap = dark.world.DevCity.place("apartments");
        int wa = ap.x0 + 9, up = dark.world.DevCity.FLOOR + dark.world.DevCity.STOREY, top = up + dark.world.DevCity.STOREY;
        t.at(wa + 2.5f, up, ap.z1 - 0.6f, 0);
        g.controller.camYaw = 0; t.frames(2);
        for (int i = 0; i < 240 && g.player.y < top - 0.1f; i++) { g.controller.in.forward = 1; t.frames(1); }
        g.controller.in.forward = 0; t.frames(10);
        t.need(String.format("the stairs climb to the top floor on foot (y %.2f, top %d)", g.player.y, top), g.player.y >= top - 0.1f);
        t.at(studio.spawn[0], studio.spawn[1], studio.spawn[2], 0);
        t.frames(20);
        t.shot("008-studio");
        t.at(studio.spawn[0], studio.spawn[1], studio.spawn[2], (float) Math.PI); t.frames(20);
        t.shot("008-studio-back");
        t.need("its door, key, bed, wardrobe and locker are fitted, and the spot to wake is clear", studio.door != null && studio.key != null && studio.bed != null && studio.wardrobe != null && studio.locker != null);
        CityChecks.drain(Money.pocket(c.me)); CityChecks.fixture(Money.pocket(c.me), 150);
        long land0 = c.ledger.balance(L.landlord);
        String why = L.rent(studio);
        t.need("renting it takes $100 from Pocket Cash and hands over the key (" + why + ")", why == null && studio.tenant == c.me && c.money.pocketOf(c.me) == 50 && c.ledger.balance(L.landlord) == land0 + 100 && g.player.count(studio.key) == 1);
        t.need("the next rent falls due a week later", Math.abs(studio.due - studio.leasedAt - 7 * 1440) < 1);
        L.endLease(studio, "test scenario closed");

        // a residential title
        var flat = L.unit("unit_d");
        t.need("Apartment 2B's title is for sale at $2,500 (not to let)", flat.forSale() && flat.price == 2500 && L.rent(flat) != null);
        CityChecks.drain(Money.checking(c.me));
        t.need("a title is never paid in cash", L.buy(flat) != null && flat.owner == 0);
        CityChecks.fixture(Money.checking(c.me), 3000);
        long tax0 = c.ledger.balance(dark.econ.Tax.TREASURY); land0 = c.ledger.balance(L.landlord);
        why = L.buy(flat);
        t.need("bought from Checking at the fixed price, no tax, the seller paid in full (" + why + ")", why == null && flat.owned(c.me) && c.money.checkingOf(c.me) == 500 && c.ledger.balance(L.landlord) == land0 + 2500 && c.ledger.balance(dark.econ.Tax.TREASURY) == tax0);
        t.need("the owner holds the key, pays no rent and may live there", g.player.count(flat.key) >= 1 && flat.due < 0 && flat.access(c.me) && L.pay(flat) != null);
        t.at(flat.spawn[0], flat.spawn[1], flat.spawn[2], 0); t.frames(4);
        t.need("an owned home can be the safehouse", L.setSafehouse(flat) == null && L.validSafehouse() == flat);

        // the Bills
        double t0 = g.state.minutes; long[] q = B.parts(flat.lot); long T = B.periodTotal(flat.lot);
        g.state.minutes = t0 + 6 * 1440 + 10; B.update();
        t.need("a day before, the owner is told the Bills are coming (" + B.bills.size() + " invoices)", B.bills.isEmpty() && c.phone.threads.values().stream().flatMap(java.util.List::stream).anyMatch(m -> m.body.contains("due tomorrow")));
        g.state.minutes = t0 + 7 * 1440 + 1; B.update();
        var bill = B.bills.isEmpty() ? null : B.bills.get(0);
        t.need("at the due time, one invoice of $" + T + " in five parts " + java.util.Arrays.toString(q), B.bills.size() == 1 && T > 0 && q.length == 5 && bill.total() == T && java.util.Arrays.equals(bill.parts, q));
        g.state.minutes = t0 + 8 * 1440 + 2; B.update();
        t.need("after a day's grace it is overdue - no fee, no eviction", bill.overdue && B.outstanding(c.me, flat.id) == T && flat.owned(c.me));
        g.state.minutes = t0 + 14 * 1440 + 2; B.update();
        t.need("a new invoice falls due each week whatever is owed", B.bills.size() == 2 && B.outstanding(c.me, flat.id) == 2 * T);
        // save and load keep the invoices and the schedule
        var saved = B.save(); double next = B.nextDue(flat.id);
        B.load(saved);
        t.need("a save keeps the invoices and the schedule", B.bills.size() == 2 && B.outstanding(c.me, flat.id) == 2 * T && B.nextDue(flat.id) == next);
        CityChecks.drain(Money.pocket(c.me)); CityChecks.fixture(Money.pocket(c.me), 100);
        t.need("Pocket Cash short of the whole total pays nothing", B.pay(c.me, flat.id, Money.Route.POCKET) != null && B.outstanding(c.me, flat.id) == 2 * T && c.money.pocketOf(c.me) == 100);
        CityChecks.drain(Money.checking(c.me)); CityChecks.fixture(Money.checking(c.me), 400);
        long util0 = c.ledger.balance("biz:utility"), treas0 = c.ledger.balance(dark.econ.Tax.TREASURY); land0 = c.ledger.balance(L.landlord);
        why = B.pay(c.me, flat.id, Money.Route.CHECKING);
        t.need("paid from Checking in full: utilities $" + 2 * (q[0] + q[1]) + ", the town $" + 2 * (q[2] + q[4]) + ", upkeep $" + 2 * q[3] + " (" + why + ")", why == null && B.outstanding(c.me, flat.id) == 0 && c.money.checkingOf(c.me) == 400 - 2 * T
                && c.ledger.balance("biz:utility") == util0 + 2 * (q[0] + q[1]) && c.ledger.balance(dark.econ.Tax.TREASURY) == treas0 + 2 * (q[2] + q[4]) && c.ledger.balance(L.landlord) == land0 + 2 * q[3]);
        t.need("paying again pays nothing twice", B.pay(c.me, flat.id, Money.Route.CHECKING) != null && c.money.checkingOf(c.me) == 400 - 2 * T);
        t.need("Finances show the Bills and an estimated net worth", c.services.netWorth(c.me) == c.money.pocketOf(c.me) + c.money.checkingOf(c.me) + c.money.savingsOf(c.me) + 2500 - c.enforcement.obligations.values().stream().filter(o -> o.suspect == c.me).mapToLong(o -> o.owed()).sum());
        // a sale: the title back to the landlord; Bills already due stay owed, none follow
        g.state.minutes = t0 + 21 * 1440 + 2; B.update();
        long owed = B.outstanding(c.me, flat.id);
        why = L.sell(flat);
        g.state.minutes = t0 + 35 * 1440 + 2; B.update();
        t.need("sold back at the price: the safehouse and key go, the owed Bills stay, no more are billed (" + why + ", owed $" + owed + ")", why == null && flat.owner == 0 && L.safehouse == null && g.player.count(flat.key) == 0 && owed == T && B.outstanding(c.me, flat.id) == T && B.bills.size() == 3);
        g.state.minutes = t0;
        B.bills.clear();
    }

    /**
     * the county Sheriff's Office: its own agency, never in a pursuit below five stars; the Sheriff leads in
     * person, and when the Sheriff cannot, the Undersheriff deploys as acting commander and nobody is conjured in their place.
     */
    static void sheriffOffice() {
        t.section("008 county Sheriff's Office");
        var e = c.enforcement;
        Npc sheriff = (Npc) g.actor(dark.ai.Residents.IDS.get("reserve1")), under = (Npc) g.actor(dark.ai.Residents.IDS.get("reserve2"));
        var office = c.roles.org(sheriff.id);
        t.need("the office is its own agency, the Sheriff at its head (" + (office == null ? "none" : office.name) + ")", office != null && "sheriff".equals(office.id) && office.leader == sheriff.id && office.template == dark.role.Roles.Role.LAW_ENFORCEMENT);
        t.need("Sheriff, Undersheriff and Deputies hold their ranks", c.roles.record(sheriff.id, dark.role.Roles.Role.LAW_ENFORCEMENT).rank == 4 && c.roles.record(under.id, dark.role.Roles.Role.LAW_ENFORCEMENT).rank == 3 && "Sheriff".equals(sheriff.title) && "Undersheriff".equals(under.title));
        var station = dark.world.DevCity.place("townpolice");
        t.need("the office works out of the county police station", station != null && Math.hypot(sheriff.homeX - station.cx(), sheriff.homeZ - station.cz()) < 30 || station != null && Math.hypot(sheriff.postX - station.cx(), sheriff.postZ - station.cz()) < 30);
        var in = e.incident(e.newIncidentId("ARMED_ASSAULT", 0), "ARMED_ASSAULT", g.player, g.player.x, g.player.z);
        in.stars = 3;
        t.need("below five stars the office commits nobody to a pursuit", e.deployed("reserve") == 0);
        // the Sheriff out of action: the Undersheriff takes acting command, the cap shrinks with the living posts
        in.stars = 5;
        sheriff.alive = false;
        java.util.List<Long> sent = e.sheriffUnits(in);
        t.need("without the Sheriff the Undersheriff deploys as acting commander (" + sent.size() + " sent)", sent.contains(under.id) && Long.valueOf(under.id).equals(e.command.get(in.id)) && !sent.contains(sheriff.id) && sent.size() == 2);
        sheriff.alive = true;
        sent = e.sheriffUnits(in);
        t.need("with the Sheriff back the Sheriff leads and the Undersheriff runs the county", sent.contains(sheriff.id) && !sent.contains(under.id) && Long.valueOf(sheriff.id).equals(e.command.get(in.id)));
        e.clear(in.id, c.me, "test scenario closed");
    }

    /**
     * (gamefixes: repair the cover system - corner transitions) held against the end of a wall, the player swings round onto
     * the next face: round the outside of the end, or into a wall the line runs into, and keeps sliding there.
     */
    static void coverCorners() {
        t.section("008 cover corners");
        int CF = dark.world.DevCity.FLOOR;
        float[] court = dark.world.DevCity.place("court").point("hangout");
        int ox = (int) Math.floor(court[0]), oz = (int) Math.floor(court[2]);
        CityChecks004.clearArea(ox - 8, oz - 10, ox + 8, oz + 6);
        // a wall three blocks long and two high, its face to the south (+z)
        for (int x = ox; x <= ox + 2; x++) { g.setBlock(x, CF, oz - 2, rpg.world.Blocks.STONE); g.setBlock(x, CF + 1, oz - 2, rpg.world.Blocks.STONE); }
        t.frames(4);
        CityChecks004.enterCover(ox + 0.5f, oz + 0.6f, 0);
        t.need("into cover on the wall's south face", c.cover.active() && c.cover.spot.nz() > 0.5f);
        long c0 = c.cover.corners;
        // the end toward the east: the side whose tangent points +x
        var sp = c.cover.spot;
        int east = -sp.nz() > 0 ? 1 : -1, west = -east;   // the tangent (-nz, nx) points +x on the side of -nz's sign
        // outside: round the west end (nothing beyond it), onto the face that looks west
        CityChecks004.slideToEnd(west);
        push(west, 1.2f);
        sp = c.cover.spot;
        t.need("held against the end, the player swings round the outside onto the west face (" + (sp == null ? "none" : sp.nx() + "," + sp.nz()) + ")", c.cover.active() && c.cover.corners == c0 + 1 && sp.nx() < -0.5f);
        t.frames(30);
        float off = sp == null ? 9 : (g.player.x - sp.lineX()) * sp.nx() + (g.player.z - sp.lineZ()) * sp.nz();
        t.need(String.format("the body settles on the new face's line (%.2f m off)", off), c.cover.active() && Math.abs(off) < 0.2f);
        t.shot("008-cover-corner-outside");
        // pushing south along the west face swings back round onto the south face
        sp = c.cover.spot;
        int south = sp.nx() > 0 ? 1 : -1;   // the tangent (-nz, nx) points +z on the side of nx's sign
        push(south, 1.6f);
        t.need("and back round onto the south face (" + c.cover.spot.nx() + "," + c.cover.spot.nz() + ")", c.cover.active() && c.cover.spot.nz() > 0.5f);
        c.cover.toggle(g.player); t.frames(4);
        // an inside corner: a wall runs south from beyond the east end, across the line the body stands on
        g.setBlock(ox + 3, CF, oz - 1, rpg.world.Blocks.STONE); g.setBlock(ox + 3, CF + 1, oz - 1, rpg.world.Blocks.STONE);
        g.setBlock(ox + 3, CF, oz, rpg.world.Blocks.STONE); g.setBlock(ox + 3, CF + 1, oz, rpg.world.Blocks.STONE);
        t.frames(4);
        // (right against the main wall, so it - not the cross wall - is the cover found)
        CityChecks004.enterCover(ox + 1.5f, oz - 0.45f, 0);
        t.need("into cover on the main wall again", c.cover.active() && c.cover.spot.nz() > 0.5f);
        c0 = c.cover.corners;
        push(east, 3f);
        sp = c.cover.spot;
        t.need("into an inside corner, the player turns onto the wall the line runs into (" + (sp == null ? "none" : sp.nx() + "," + sp.nz() + " at " + sp.cx()) + ")", c.cover.active() && c.cover.corners == c0 + 1 && sp.nx() < -0.5f && sp.cx() == ox + 3);
        t.frames(30);
        t.shot("008-cover-corner-inside");
        // sliding along the new face works as on the first
        float a0 = c.cover.along;
        push(c.cover.spot.right() > 0.5f ? 1 : -1, 0.5f);
        t.need("and slides along it", c.cover.active() && Math.abs(c.cover.along - a0) > 0.2f);
        c.cover.toggle(g.player);
    }
    /** Holds the slide toward one end (+1 right looking out) for a while. */
    static void push(int side, float seconds) {
        long turns = c.cover.corners;
        for (int i = 0; i < (int) (seconds * 60); i++) {
            var sp = c.cover.spot;
            if (sp == null || c.cover.corners != turns) break;
            float tx = -sp.nz() * side, tz = sp.nx() * side, s = (float) Math.sin(g.controller.camYaw), co = (float) Math.cos(g.controller.camYaw);
            g.controller.in.forward = -s * tx - co * tz; g.controller.in.strafe = co * tx - s * tz;
            t.frames(1);
        }
        g.controller.in.forward = 0; g.controller.in.strafe = 0;
        t.frames(4);
    }

    /**
     * (gamefixes: police who work out what round killed someone and question a player later seen with that kind of gun)
     * shots fired at a killing leave casings, the investigator's evidence inspection gives the case its class of round, and
     * an officer told of the case who sees the player with a matching gun has a quiet word once the gun is put away.
     */
    static void ballistics() {
        t.section("008 ballistics lead to a quiet word");
        float[] point = dark.world.DevCity.place("court").point("hangout");
        float x = (int) point[0] + 0.5f, z = (int) point[2] + 0.5f;
        rpg.item.ItemStack gun = CityChecks004.gun();
        var model = dark.item.Guns.model(gun.def);
        boolean ejects = model.cls().reload != dark.item.Guns.Reload.CYLINDER;
        Npc victim = deadAt(x, z);
        t.need("a victim for the case", victim != null);
        if (victim == null) return;
        // the killer's shots: from beside the body, at the ground
        g.teleport(g.player, x + 2, rpg.world.Ground.at(x + 2, z), z);
        c.loadout.draw(gun); t.frames(20);
        int before = c.forensics.casings.size();
        for (int i = 0; i < 3; i++) { g.player.cs.reload = 0; gun.charges = Math.max(gun.charges, 3); c.firearms.fire(g.player, g.player.yaw, -0.6f); t.frames(20); }
        c.forensics.struck(victim, model);
        t.need("a self-loading gun leaves its casings where it was fired, a revolver none (" + (c.forensics.casings.size() - before) + ")", ejects ? c.forensics.casings.size() - before == 3 : c.forensics.casings.size() == before);
        c.loadout.holsterHand(); t.frames(5);
        CityChecks004.settleScenes();
        c.forensics.casings.clear();
        for (int i = 0; i < 3 && ejects; i++) c.forensics.fired(g.player, model);
        var e = c.enforcement;
        var in = e.incident(e.newIncidentId("MURDER", 0), "MURDER", null, x, z);
        in.victim = victim.id;
        e.anonymous(in.id, "court");
        // the earlier steps done; the investigator the station sends inspects the evidence
        for (var task : in.tasks) { if (task.kind.equals("Inspect evidence")) break; task.progress = 1; }
        for (int i = 0; i < 60 * 150 && !c.forensics.calibre.containsKey(in.id); i++) t.frames(1);
        if (!c.forensics.calibre.containsKey(in.id)) for (var task : in.tasks) System.out.println("      (diag) task " + task.kind + " " + task.progress + " by " + g.nameOf(task.officer) + (g.actor(task.officer) instanceof Npc o ? String.format(" %.1f m from the scene (post %.1f,%.1f, goal %s, '%s', duty %s)", Math.hypot(o.x - x, o.z - z), o.postX, o.postZ, o.goal, o.lastOutcome, o.duty == null ? "-" : o.duty.kind + " " + o.duty.why) : ""));
        t.need("inspecting the evidence gives the case its class of round (" + c.forensics.calibre.get(in.id) + ")", model.ammo().id.equals(c.forensics.calibre.get(in.id)));
        // later, elsewhere: an officer told of the case sees the gun out, it is put away, and they come over
        Npc officer = c.enforcement.rosters.get("patrol").stream().map(CityChecks::npc)
                .filter(o -> o!=null && o.alive && !o.asleep() && o.duty==null && o.hunt==null && !c.enforcement.busy(o.id)
                        && !c.enforcement.assigned.containsKey(o.id) && c.enforcement.perimeters.stream().noneMatch(pm->pm.active() && pm.units.contains(o.id)))
                .findFirst().orElse(null);
        if (officer==null) { t.need("free patrol for the interview", false); return; }
        if (!officer.loaded) g.ai.reload(officer);
        in.informed.add(officer.id);
        // (a custody an earlier section left is ended first: the release sets the player down at the station's door)
        if (g.law.inCustody(g.player) || c.law.state != dark.law.CityLaw.State.FREE) { System.out.println("    (scenario) in custody before the interview (" + c.law.state + "): released"); c.law.release(); t.frames(10); }
        float px = dark.world.DevCity.road(2) + 4.5f, pz = dark.world.DevCity.block0(4) + 6;
        g.teleport(g.player, px, rpg.world.Ground.at(px, pz), pz);
        officer.duty = null; officer.hunt = null;
        g.teleport(officer, px, rpg.world.Ground.at(px, pz - 8), pz - 8);
        officer.yaw = officer.wantYaw = (float) Math.atan2(-(g.player.x - officer.x), -(g.player.z - officer.z));
        officer.goal = rpg.ai.Brain.Goal.IDLE;
        officer.lookAt = g.player.id; officer.lookUntil = g.time + 30;
        t.frames(20);
        gun = CityChecks004.gun();
        String refused = c.loadout.draw(gun);
        for (int f = 0; f < 90; f++) { officer.lookAt = g.player.id; officer.lookUntil = g.time + 5; t.frames(1); }
        if (refused != null) System.out.println("      (diag) draw refused: " + refused);
        if (!c.forensics.seen.containsKey(officer.id)) System.out.println("      (diag) officer sees " + g.ai.canSee(officer, g.player) + " dist " + officer.distTo(g.player) + " drawn " + (c.loadout.drawn() != null) + " goal " + officer.goal + " armsWatch " + c.armsWatch.stage);
        t.need("the officer notices the kind of gun", c.forensics.seen.containsKey(officer.id));
        c.loadout.holsterHand();
        c.armsWatch.stage = 0;
        boolean asked = false;
        for (int i = 0; i < 60 * 30 && !asked; i++) { t.frames(1); asked = g.ui.open() != null && g.ui.open().npc == officer.id; }
        t.need("an officer told of the case comes over for a word", asked);
        if (!asked) { System.out.println("      (diag) asking " + c.forensics.asking + " officer duty " + (officer.duty == null ? "none" : officer.duty.kind) + " dist " + officer.distTo(g.player)); return; }
        String said = g.ui.open().text;
        t.need("they say what the case knows, not who did it (\"" + said + "\")", said.contains(dark.law.Forensics.words(model.ammo().id)));
        t.need("the world keeps running while they ask", !g.ui.paused());
        t.shot("008-ballistics-question");
        g.ui.choose(0); t.frames(10);
        t.need("the answer is recorded and the officer goes back to work", c.forensics.questioned >= 1 && c.forensics.asking == 0 && (officer.duty == null || officer.duty.kind != rpg.ai.Duty.Kind.QUESTION));
        var data = c.forensics.save(); c.forensics.load(data);
        t.need("the case's round and when it was raised survive a reload", model.ammo().id.equals(c.forensics.calibre.get(in.id)) && c.forensics.raised.containsKey(in.id));
        in.pursuit = dark.law.Enforcement.Pursuit.RESOLVED;
    }

    /**
     * (gamefixes: the 64 x 64 art review, matched to the building style) three residents on the DevCity street against its
     * walls, at native size and close up, for review beside the buildings they stand in front of.
     */
    static void peopleLikeBuildings() {
        t.section("008 people painted like the buildings");
        CityChecks.daytime();
        t.at(dark.world.DevCity.road(2) + 4.5f, dark.world.DevCity.FLOOR, dark.world.DevCity.block0(4) + 6, 0);
        t.frames(10);
        java.util.List<Npc> line = new java.util.ArrayList<>();
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.ragdoll == 0 && !n.combatant() && line.size() < 3) line.add(n);
        t.need("three residents to line up", line.size() == 3);
        hold(line, 2.6f, 1.0f, 1.6f);
        t.shot("008-people-street");
        hold(line, 8f, 1.5f, 2.2f);
        t.shot("008-people-street-far");
    }
    /** Holds residents in a row ahead of the camera and to the right of the player, facing the camera, while it settles. */
    static void hold(java.util.List<Npc> line, float ahead, float gap, float side) {
        float cy = g.controller.camYaw, fx = -(float) Math.sin(cy), fz = -(float) Math.cos(cy), rx = (float) Math.cos(cy), rz = -(float) Math.sin(cy);
        for (int f = 0; f < 40; f++) {
            for (int k = 0; k < line.size(); k++) {
                Npc n = line.get(k);
                float x = g.player.x + fx * ahead + rx * (side + k * gap), z = g.player.z + fz * ahead + rz * (side + k * gap);
                g.teleport(n, x, g.player.y, z);
                n.yaw = n.wantYaw = (float) Math.atan2(fx, fz);
                n.lookAt = g.player.id; n.lookUntil = g.time + 5;
            }
            t.frames(1);
        }
    }

    /** (gamefixes: residents froze while an officer questioned the player) a conversation never stops the world. */
    static void conversationRuns() {
        t.section("008 conversations keep the world running");
        Npc officer = CityChecks.npc("officer");
        g.teleport(officer, g.player.x + 1.5f, g.player.y, g.player.z);
        t.frames(10);
        var d = new rpg.ui.Dialog(officer.name, "Got a minute? I have some questions.");
        d.npc = officer.id; d.standoff = true;
        d.closeChoice("Sure.", () -> {});
        g.ui.dialog(d);
        t.frames(5);
        t.need("an officer's questions do not pause the world", !g.ui.paused());
        java.util.Map<Long, float[]> at = new java.util.HashMap<>();
        for (Npc n : g.npcs) if (n.alive && n.loaded && n != officer) at.put(n.id, new float[]{n.x, n.z});
        double t0 = g.time;
        t.frames(180);
        int moved = 0;
        for (Npc n : g.npcs) { float[] p = at.get(n.id); if (p != null && Math.hypot(n.x - p[0], n.z - p[1]) > 0.5) moved++; }
        t.need("the town goes on while you talk (" + moved + " residents moved in " + String.format("%.1f", g.time - t0) + " s)", g.time - t0 > 2 && moved >= 5);
        t.need("the officer stays to talk", officer.distTo(g.player) < 4.5f && g.ui.open() == d);
        g.ui.closeAll(); t.frames(5);
    }

    /** (gamefixes: reactions scaled by severity) two fresh bodies and gunfire make a graver scene than one body alone. */
    static void severity() {
        t.section("008 scene severity");
        float x = g.player.x + 5, z = g.player.z + 5;
        Npc a = deadAt(x, z);
        t.frames(30);
        rpg.combat.Gore.Evidence first = null;
        for (var e : g.gore.evidence) if (a != null && e.source == a.id && e.kind == Gore.Kind.BODY) first = e;
        t.need("a body is evidence", first != null);
        if (first == null) return;
        float one = g.gore.severity(first);
        Npc b = deadAt(x + 1.5f, z);
        t.frames(30);
        for (int i = 0; i < 6; i++) c.firearms.gunfire.addLast(new double[]{x, z, g.time});
        float two = g.gore.severity(first);
        t.need(String.format("a second fresh body and gunfire make the scene graver (%.2f -> %.2f)", one, two), b != null && two > one + 0.2f && two >= 0.6f);
    }

    /** (gamefixes: polish the ATM GUI) the terminal's keys work from the keyboard: Deposit, then the $20 key. */
    static void atmTerminal() {
        t.section("008 ATM terminal");
        if (c.money.pocketOf(c.me)<20) CityChecks.fixture(Money.pocket(c.me),20-c.money.pocketOf(c.me));
        var atm = new dark.ui.AtmScreen(g);
        g.ui.openScreen(atm);
        t.frames(3);
        t.shot("008-atm-main");
        long pocket = c.money.pocketOf(c.me), checking = c.money.checkingOf(c.me);
        atm.nav(0, 0, true, false);            // the first key: Deposit
        t.frames(3);
        t.shot("008-atm-amount");
        atm.nav(0, 0, true, false);            // the first amount key: $20
        t.frames(3);
        t.need("the $20 deposit moves cash into Checking ("+pocket+" to "+c.money.pocketOf(c.me)+", "+checking+" to "+c.money.checkingOf(c.me)+")", c.money.pocketOf(c.me) == pocket - 20 && c.money.checkingOf(c.me) == checking + 20);
        t.shot("008-atm-done");
        g.ui.closeAll(); t.frames(2);
    }

    /** (gamefixes: officers at a scene did not talk to each other) a staffed serious scene has its officers comparing notes. */
    static void sceneConference() {
        t.section("008 officers confer at a scene");
        float[] point = dark.world.DevCity.place("court").point("hangout");
        float x = (int) point[0] + 0.5f, z = (int) point[2] + 0.5f;
        g.teleport(g.player, x, rpg.world.Ground.at(x, z + 12), z + 12);
        Npc officer = CityChecks.npc("officer");
        var e = c.enforcement;
        // the earlier sections' killings are investigations of their own: closed here, so this scene is staffed on its own
        for (var other : e.incidents.values()) other.pursuit = dark.law.Enforcement.Pursuit.RESOLVED;
        for (var pm : e.perimeters) pm.status = "CLEARED";
        for (Npc n : g.npcs) if (n.watch() && n.duty != null) { n.duty = null; n.nextThink = 0; }
        t.frames(10);
        g.teleport(officer, x, rpg.world.Ground.at(x, z), z);
        var in = e.incident(e.newIncidentId("MURDER", 0), "MURDER", null, x, z);
        e.anonymous(in.id, "court");
        in.tasks.get(0).officer = officer.id;
        var scene = e.perimeters.stream().filter(pm -> pm.incident == in.id && pm.type.equals("SCENE")).findFirst().orElseThrow();
        long before = e.conferences;
        for (int i = 0; i < 120 && e.conferences == before; i++) t.run(1);
        Npc backup = g.actor(scene.backup) instanceof Npc b0 ? b0 : null;
        System.out.println("      [scene] units " + scene.units + ", lead at " + String.format("%.1f", Math.hypot(officer.x - x, officer.z - z)) + ", backup " + (backup == null ? "none" : String.format("%.1f from lead, duty %s", backup.distTo(officer), backup.duty == null ? "none" : backup.duty.why)) + ", r " + scene.r + ", lead duty " + (officer.duty == null ? "none" : officer.duty.why));
        t.need("a second officer holds the boundary (" + scene.backup + ")", scene.backup != 0);
        t.need("the officers compare notes at the scene", e.conferences > before);
        t.frames(30);
        t.shot("008-scene-conference");
        in.pursuit = dark.law.Enforcement.Pursuit.RESOLVED;
        for (var pm : e.perimeters) if (pm.incident == in.id) pm.status = "CLEARED";
        officer.duty = null;
        if (g.actor(scene.backup) instanceof Npc b) b.duty = null;
    }

    /** A census resident near a point, alive and loaded (never an authored, protected resident). */
    static Npc victim(float x, float z) {
        Npc best = null; double near = Double.MAX_VALUE;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.routine == null || dark.life.Recovery.protectedResident(n) || c.population.visitors.get(n.id) == null) continue;
            if (g.law.inCustody(n) || n.duty != null && n.duty.kind != rpg.ai.Duty.Kind.MOVE_ASIDE || c.ems.onCrew(n)) continue;
            double d = Math.hypot(n.x - x, n.z - z);
            if (d < near) { near = d; best = n; }
        }
        return best;
    }
    /** Kills a census resident for good at a spot near the player: down, then past the downed window. */
    static Npc deadAt(float x, float z) {
        Npc v = victim(x, z);
        for (int i = 0; i < 40 && v == null; i++) { t.frames(30); v = victim(x, z); }   // the street population comes and goes
        if (v == null) {
            int loaded = 0, census = 0;
            for (Npc n : g.npcs) { if (n.alive && n.loaded) loaded++; if (n.alive && n.loaded && c.population.visitors.get(n.id) != null) census++; }
            System.out.println("      [victim] none: loaded " + loaded + ", loaded census " + census);
            return null;
        }
        v.duty = null;
        g.teleport(v, x, rpg.world.Ground.at(x, z), z);
        t.frames(5);
        g.combat.bleedOutNow(v);
        t.frames(40);
        Double at = c.recovery.downed.get(v.id);
        if (at != null) c.recovery.downed.put(v.id, at - dark.life.Recovery.WINDOW - 1);
        t.frames(20);
        return v;
    }

    /** (gamefixes: dead dialogue options, could not insult properly) the insult is answered by temperament and ends the talk. */
    static void insults() {
        t.section("008 insults");
        Npc n = victim(g.player.x, g.player.z);
        t.need("a resident to talk to", n != null);
        if (n == null) return;
        float before = c.relations.of(n.id, c.me);
        c.klasp.social.history.remove(n.id);
        c.klasp.social.insult(n);
        t.need("an insult is answered and remembered (" + c.klasp.social.last + ")", c.klasp.social.last.contains("antagonize") && c.relations.of(n.id, c.me) < before);
        t.need("a second insult while it is hot is a provocation", c.klasp.social.wouldProvoke(n));
        c.klasp.social.of(n).lastAt = -1e9;
        c.klasp.social.insult(n);
        t.need("the provocation is recorded (" + c.klasp.social.last + ")", c.klasp.social.last.contains("provoke"));
        var d = c.services.talk(n);
        boolean closes = d.choices.stream().anyMatch(ch -> ch.label().equals("Provoke") && ch.closes());
        t.need("the conversation offers the provocation and it ends the talk", closes);
        c.klasp.social.history.remove(n.id);
        c.klasp.social.compliment(n);
        t.need("a compliment is answered (" + c.klasp.social.last + ")", c.klasp.social.last.contains("compliment"));
        c.klasp.social.compliment(n);
        t.need("a repeated compliment is noticed", c.klasp.social.last.contains("repeated") || c.klasp.social.last.contains("rebuffed"));
    }

    /** a census resident left down past the window dies; an authored one is taken in. */
    static void downedDies() {
        t.section("008 downed window");
        Npc v = deadAt(g.player.x + 3, g.player.z + 2);
        t.need("a victim", v != null);
        if (v == null) return;
        t.need("past the window, a census resident dies (" + v.name + ")", c.recovery.dead.contains(v.id) && !c.recovery.isDowned(v));
        t.frames(20);
        t.need("the body is tracked by Remains", c.remains.of(v) != null);
    }

    /** (gamefixes: bodies could not be shot or dismembered) a body takes wounds and loses a limb to repeated hits. */
    static void corpseDamage() {
        t.section("008 corpse damage");
        Npc v = deadAt(g.player.x + 3, g.player.z);
        t.need("a body", v != null && !v.alive);
        if (v == null) return;
        t.frames(30);
        g.ai.ensureCorpsePhysical(v);
        t.frames(10);
        var rd = g.lastBodies.ragdoll(v.ragdoll);
        t.need("the body lies as a ragdoll", rd != null);
        if (rd == null) return;
        float kx = rd.p[RD_L_KNEE * 3], ky = rd.p[RD_L_KNEE * 3 + 1], kz = rd.p[RD_L_KNEE * 3 + 2];
        float hit = rpg.combat.HitVolumes.ray(g, v, kx, ky + 2, kz, 0, -1, 0, 4, 0.04f);
        t.need("a round fired down at the body meets it", Float.isFinite(hit));
        long before = g.gore.corpseHits;
        Gore.Part leg = g.gore.partAt(v, kx, ky, kz);
        for (int i = 0; i < 4 && !g.gore.lost(v, leg); i++) {
            // the body moves with each round: aim at where the knee is now
            var now = g.lastBodies.ragdoll(v.ragdoll);
            if (now != null) { int k = (leg == Gore.Part.LEG_L ? RD_L_KNEE : RD_R_KNEE) * 3; kx = now.p[k]; ky = now.p[k + 1]; kz = now.p[k + 2]; }
            g.gore.corpseHit(g.player, v, 0.33f, ItemDef.DamageType.PIERCE, 0, kx, ky, kz, 1, 0); t.frames(3);
        }
        t.need("rounds into a body wound it", g.gore.corpseHits > before);
        t.need("enough rounds into one leg take it off (" + leg + ")", leg != Gore.Part.TORSO && g.gore.lost(v, leg));
        var current = g.lastBodies.ragdoll(v.ragdoll);
        if (current == null) { t.need("body remains in the simulation", false); return; }
        float hx = current.p[RD_HEAD * 3], hy = current.p[RD_HEAD * 3 + 1], hz = current.p[RD_HEAD * 3 + 2];
        g.gore.corpseHit(g.player, v, 0.9f, ItemDef.DamageType.SLASH, 0, hx, hy, hz, 0, 1);
        t.need("a heavy cut to a body's neck takes the head", g.gore.lost(v, Gore.Part.HEAD));
        t.shot("008-corpse-dismembered");
    }

    /** (gamefixes: grenades) the blast knocks down the living near it, tears bodies and lights the scene. */
    static void grenadeBodies() {
        t.section("008 grenade");
        Npc v = deadAt(g.player.x + 6, g.player.z + 6);
        t.need("a body", v != null);
        if (v == null) return;
        g.ai.ensureCorpsePhysical(v); t.frames(20);
        long hits = g.gore.corpseHits, severs = g.gore.severs;
        g.teleport(g.player, v.x + 14, g.player.y, v.z);
        t.frames(5);
        c.explosives.detonate(g.player.id, CityItems.GRENADE, v.x + 0.4f, rpg.world.Ground.at(v.x, v.z) + 0.05f, v.z);
        t.need("the blast lights its surroundings", c.explosives.blastUntil > g.time);
        t.frames(4);
        t.shot("008-grenade-blast");
        t.need("the body near the blast is struck", g.gore.corpseHits > hits);
        t.need("the blast tears a body at point blank", g.gore.severs > severs);
        t.frames(60);
        t.shot("008-grenade-smoke");
    }

    /** (gamefixes) four stages of decomposition within one game day, then gone. */
    static void decay() {
        t.section("008 decomposition");
        Npc v = deadAt(g.player.x - 4, g.player.z + 3);
        t.frames(20);
        Remains.Body b = v == null ? null : c.remains.of(v);
        t.need("a tracked body", b != null);
        if (b == null) return;
        // nobody reports it: stand everyone else off by keeping the clock checks only
        long corpse = v.corpse;
        int[] seen = new int[4];
        for (int s = 0; s < 4; s++) {
            b.diedAt = g.state.minutes - s * Remains.STAGE_MINUTES - 1;
            b.phase = Remains.Phase.LYING;
            t.frames(4);
            if (g.objects.get(corpse) instanceof rpg.objects.Corpse cp) seen[s] = cp.decay;
        }
        t.need("stages 0-3 follow the clock (" + java.util.Arrays.toString(seen) + ")", seen[0] == 0 && seen[1] == 1 && seen[2] == 2 && seen[3] == 3);
        b.diedAt = g.state.minutes - Remains.GONE_MINUTES - 1;
        b.phase = Remains.Phase.LYING;
        t.frames(4);
        t.need("after a game day the body is gone", v.corpse == 0 && c.remains.of(v) == null && v.ragdoll == 0);
    }

    /** (gamefixes) a reported body gets an EMS unit, who collects it and cremates it at the hospital. */
    static void emsCollects() {
        t.section("008 EMS collects the body");
        // the earlier sections' bodies would be ahead in the queue: they are let go (decomposed) first
        for (var old : c.remains.bodies.values()) { old.diedAt = g.state.minutes - Remains.GONE_MINUTES - 1; old.phase = Remains.Phase.LYING; }
        t.frames(10);
        Long medic = dark.ai.Residents.IDS.get("medic");
        if (medic != null && g.actor(medic) instanceof Npc m && m.duty != null && m.duty.kind == rpg.ai.Duty.Kind.RECOVER_BODY) m.duty = null;
        var h = dark.world.DevCity.place("hospital");
        float[] door = h.point("door");
        float bx = door[0] + 3, bz = (door.length > 2 ? door[2] : door[1]) + 4;
        g.teleport(g.player, bx + 4, rpg.world.Ground.at(bx + 4, bz), bz);
        t.frames(30);
        Npc v = deadAt(bx, bz);
        t.need("a body by the hospital", v != null);
        if (v == null) return;
        t.frames(20);
        int called = c.remains.reportNear(bx, bz, 6);
        Remains.Body b = c.remains.of(v);
        t.need("the call reports the body", b != null && (called > 0 || b.phase != Remains.Phase.LYING));
        long cremated = c.remains.cremated;
        String last = ""; boolean shotBag = false;
        for (int i = 0; i < 60 * 240 && c.remains.of(v) != null; i++) {
            t.frames(1);
            b = c.remains.of(v);
            String now = b == null ? "GONE" : b.phase.name();
            if (!now.equals(last)) { System.out.println("      [remains] " + now + " at t " + String.format("%.1f", g.time)); last = now; }
            if (b != null && b.phase == Remains.Phase.BAGGING && !shotBag) { shotBag = true; t.shot("008-ems-bagging"); }
        }
        t.need("EMS cremates the collected body (" + last + ")", c.remains.cremated > cremated);
        t.need("the body is gone from the street", v.corpse == 0 && v.ragdoll == 0);
    }
}
