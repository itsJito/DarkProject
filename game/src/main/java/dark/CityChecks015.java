package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.law.Enforcement;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.ai.Npc;
import rpg.animal.Animal;
import rpg.animal.Species;

/** The 0.0.1.5 bug list. Every one of these failed on the old code first, or it has no business being here. */
final class CityChecks015 {
    private CityChecks015() {}

    static void all() {
        CityChecks004.fresh(); visitorLeaves();
        CityChecks004.fresh(); dryFire();
        CityChecks004.fresh(); petDog();
        CityChecks004.fresh(); heatIcons();
        CityChecks004.fresh(); fineRefused();
        CityChecks004.fresh(); militaryEngages();
    }

    /** A person dropped off the street in the middle of a scene used to take the whole damn game with them. */
    static void visitorLeaves() {
        t.section("0.0.1.5: someone leaves the street mid-scene");
        CityChecks.daytime();
        Npc n = CityChecks.npc("omar");
        var r = n.routine;
        c.life.scenarios.reset();
        r.nextWalk = g.time; r.beatUntil = -1; n.nextThink = g.time; r.doing = "";
        float[] at = DevCity.place(r.postPlace).point("walk1");
        g.teleport(g.player, at[0] + 10, at[1], at[2] + 6);
        boolean busy = false;
        for (int i = 0; i < 300 && !busy; i++) { g.timeSystem.weather.rain = 0; t.frames(6); busy = r.doing != null && r.doing.startsWith("walking the "); }
        t.need("someone is in the middle of a scene", busy);
        String died = null;
        n.routine = null;
        try { t.frames(3); } catch (RuntimeException e) { died = e.toString(); } finally { n.routine = r; }
        t.need("their routine going away mid-scene doesn't crash the game (" + died + ")", died == null);
        if (died != null) c.life.scenarios.reset();
    }

    /** Every gun in the shop, empty, no ammo, trigger held and hammered. */
    static void dryFire() {
        t.section("0.0.1.5: hammering the trigger on an empty gun");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 3, 4);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        g.ui.console.core.set("ai_ignore_player", "1");
        List<String> broke = new ArrayList<>();
        int pulls = 0; long shots0 = c.firearms.shots;
        try {
            for (String model : dark.item.CityItems.GUNS.keySet()) {
                var gun = CityChecks005.arm(model);
                if (gun == null) { broke.add(model + ": never drawn"); continue; }
                var box = dark.item.CityItems.GUNS.get(model).ammo();
                if (box != null && g.player.count(box) > 0) { int k = g.player.count(box); g.player.takeItems(box, k); g.state.burn(box, k); }
                gun.charges = 0;
                try {
                    for (int f = 0; f < 150; f++) {
                        g.controller.in.offDown = f > 40;
                        g.controller.in.mainDown = f < 75 ? f % 4 < 2 : f % 30 != 0;
                        if (g.controller.in.mainDown) pulls++;
                        t.frames(1);
                    }
                } catch (RuntimeException e) { broke.add(model + ": " + e); }
                g.controller.in.mainDown = g.controller.in.offDown = false;
                if (gun.charges != 0) broke.add(model + ": ended with " + gun.charges + " rounds");
            }
        } finally { g.controller.in.mainDown = g.controller.in.offDown = false; g.ui.console.core.set("ai_ignore_player", "0"); }
        System.out.printf("    (dry) %d guns, trigger down %d frames, notices waiting %d, broke %s%n", dark.item.CityItems.GUNS.size(), pulls, c.notices.queue.size(), broke);
        t.need("no gun breaks on an empty magazine " + broke, broke.isEmpty());
        t.need("an empty gun fires nothing", c.firearms.shots == shots0);
        long emptyNotices=c.notices.queue.stream().filter(note->note.text().startsWith("Out of rounds:")).count();
        t.need("only one ammunition warning at a time ("+emptyNotices+")",emptyNotices<=1);
    }

    /** Standing next to somebody's dog isn't a crime. Kicking it is. */
    static void petDog() {
        t.section("0.0.1.5: dogs leave people alone");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 4);
        Npc owner = CityChecks.npc("omar");
        for (boolean owned : new boolean[]{true, false}) {
            g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]);
            Animal dog = g.animals.spawnNew(Species.DOG, false, false, spot[0] + 1.1f, spot[1], null, 0, 0);
            if (owned) dog.owner = owner.id;
            float hp = g.player.hp; int aggressive = 0;
            Set<String> why = new HashSet<>();
            for (int i = 0; i < 60 * 12; i++) {
                if (i % 20 == 0 && dog.distTo(g.player) > 1.6f) g.teleport(g.player, dog.x + 1.1f, DevCity.FLOOR, dog.z);
                t.frames(1);
                if (dog.goal == Animal.Goal.DEFEND && dog.other == g.player.id) { aggressive++; why.add(dog.reason); }
            }
            String kind = owned ? "somebody's pet" : "a stray";
            System.out.printf("    (dog) %s: went for the player %d frames, hp %.1f -> %.1f, %s, now %s '%s'%n", kind, aggressive, hp, g.player.hp, why, dog.goal, dog.reason);
            t.need(kind + " doesn't go for someone just standing near it", aggressive == 0 && g.player.hp >= hp - 0.01f);
            dog.cs.lastAttacker = g.player.id; dog.cs.lastHurt = g.time; dog.fear = 1; dog.threat = g.player.id; dog.threatSeen = g.time; dog.nextThink = 0;
            boolean answered = false;
            for (int i = 0; i < 90 && !answered; i++) { t.frames(1); answered = dog.goal == Animal.Goal.DEFEND || dog.goal == Animal.Goal.FLEE; }
            t.need(kind + " still answers being hurt", answered);
            g.animals.remove(dog);
            g.player.hp = g.player.maxHp();
        }
    }

    /** One case pushed past its search, with or without anything useful in the file. */
    private static Enforcement.Incident cooled(String kind, int stars, boolean described) {
        var e = c.enforcement;
        long id = e.newIncidentId(kind, c.me);
        var in = e.incident(id, kind, g.player, g.player.x, g.player.z);
        e.reportWith(id, "witness:1", c.me, Map.of(), 0.5f, 1f);
        var l = in.links.get(c.me);
        l.stage = Enforcement.Stage.SUSPECTED;
        l.desc.clear();
        if (described) l.desc.put("slot:top", "nothing_like_it");
        in.discovered = true; in.pursuit = Enforcement.Pursuit.DORMANT; in.stars = 0; in.retained = stars;
        in.heatUntil = g.state.minutes + 600;
        return in;
    }

    /** The GDD's own numbers: two stars end at the county line, three don't, and one crime warms a district once. */
    static void countyLine() {
        t.section("The county line"); CityChecks.daytime(); g.ui.console.core.set("ai_ignore_player", "1"); var e = c.enforcement; float[] home = {g.player.x, g.player.z};
        float line = dark.world.DevCity.BORDER, z = dark.world.DevCity.road(3);
        try {
            for (int stars : new int[]{2, 3, 5}) {
                e.pardon(c.me, "check"); e.perimeters.clear(); g.teleport(g.player, line - 30, dark.world.DevCity.FLOOR, z); t.frames(200); e.devWanted(stars); t.frames(5);
                t.need(stars + " stars on the city side", e.hud()[0] == stars);
                g.teleport(g.player, line + 30, dark.world.DevCity.FLOOR, z); t.frames(60); t.need(stars + ": a second over the line changes nothing", e.hud()[0] == stars); t.frames(180); int there = e.hud()[0];
                t.need(stars + (stars < 3 ? ": the other county's got nothing on them (" : ": it comes over the line with them (") + there + ")", stars < 3 ? there == 0 : there == stars); if (stars < 4) t.shot("county-" + stars);
                g.teleport(g.player, line - 30, dark.world.DevCity.FLOOR, z); t.frames(240); t.need(stars + ": and it's waiting back home (" + e.hud()[0] + ")", e.hud()[0] == stars);
            }
            e.pardon(c.me, "check"); e.devHeat(0, false); int d = Enforcement.district(g.player.x, g.player.z); long id = e.newIncidentId("ASSAULT", c.me); var in = e.incident(id, "ASSAULT", g.player, g.player.x, g.player.z);
            for (int i = 1; i <= 6; i++) e.reportWith(id, "witness:" + (900000 + i), 0, Map.of(), .6f, 1f);
            t.need(String.format(java.util.Locale.ROOT, "six calls, one crime, %.1f heat", e.heat[d]), Math.abs(e.heat[d] - 5 * in.tier) < .2);
            e.devHeat(50, false); g.advanceTime(120, "two hours"); t.frames(3); t.need(String.format(java.util.Locale.ROOT, "two hours later it's %.1f", e.heat[d]), Math.abs(e.heat[d] - 40) < 1.5);
            e.pardon(c.me, "check"); id = e.newIncidentId("THEFT", c.me); in = e.incident(id, "THEFT", g.player, g.player.x, g.player.z); e.reportWith(id, "witness:900011", c.me, Map.of(), .3f, 1f); var l = in.links.get(c.me);
            t.need(".30 is nobody yet (" + l.stage + ")", l.stage.ordinal() < Enforcement.Stage.SUSPECTED.ordinal()); e.reportWith(id, "witness:900012", c.me, Map.of(), .35f, 1f); t.need(".55 is a person of interest (" + l.stage + ")", l.stage.ordinal() < Enforcement.Stage.SUSPECTED.ordinal());
            e.reportWith(id, "witness:900013", c.me, Map.of(), .4f, 1f); t.need(".73 is a suspect (" + l.stage + ")", l.stage == Enforcement.Stage.SUSPECTED);
        } finally { e.pardon(c.me, "check"); g.ui.console.core.set("ai_ignore_player", "0"); g.teleport(g.player, home[0], dark.world.DevCity.FLOOR, home[1]); }
    }

    /** Yakuza, Demonios, Kinfolk: in at the bottom, and up all five ranks, on foot and through the people themselves. */
    static void crewCareers() {
        t.section("Three more careers"); CityChecks.daytime(); g.ui.console.core.set("ai_ignore_player", "1"); var R = c.roles; c.profile.score = Math.min(c.profile.score, -40);
        for (var role : new dark.role.Roles.Role[]{dark.role.Roles.Role.YAKUZA, dark.role.Roles.Role.DEMONIOS, dark.role.Roles.Role.KINFOLK}) {
            var o = R.offerFor(role); String lo = role.name().toLowerCase(); if (!t.need(role + " can be joined", o != null)) continue; long boss = dark.ai.Residents.id(o.giver());
            R.discover(c.me, o.id(), "the check"); String why = R.eligibility(c.me, o); t.need(role + ": eligible (" + why + ", profile " + c.profile.tier() + ")", why == null);
            work(o.entry()); t.need(role + ": the trial gets an offer", R.stage(c.me, o.id()) == dark.role.Roles.Stage.OFFERED); t.need(role + ": in", R.accept(c.me, o.id()) == null && R.rankName(c.me, role).equals(R.ranks(role)[0]));
            t.need(role + ": and the others are shut (" + R.incompatible(c.me, dark.role.Roles.Role.MAFIA) + ")", R.incompatible(c.me, dark.role.Roles.Role.MAFIA) != null);
            int[] duties = {0, 3, 6, 10, 15};
            for (int rank = 1; rank < 5; rank++) {
                t.need(role + ": no free ride to " + R.ranks(role)[rank], R.promotionReady(c.me, role) != null);
                while (R.record(c.me, role).duties < duties[rank] - (rank == 1 ? 1 : 0)) { if (rank == 1) work(lo + "_duty"); else R.dutyDone(c.me, role); }
                if (rank == 1) work(lo + "_duty"); String ms = R.milestoneFor(c.me, role); work(ms); String no = R.promote(c.me, boss, role); t.need(role + ": " + c.tasks.defs.get(ms).title() + ", " + R.rankName(c.me, role) + " (" + no + ")", no == null && R.record(c.me, role).rank == rank);
            }
            t.need(role + ": runs it", R.orgs.get(o.org()).leader == c.me); t.need(role + ": and can walk away", R.resign(c.me, role) == null && R.record(c.me, role) == null && R.orgs.get(o.org()).leader != c.me);
        }
        g.ui.console.core.set("ai_ignore_player", "0");
    }
    /** Does a task for real: walks up to whoever it is, stands where it says. */
    private static void work(String id) {
        String no = c.tasks.start(id); if (!t.need("start " + id + " (" + no + ")", no == null)) return; int steps = c.tasks.active.def.steps().size(), last = -1;
        for (int f = 0; f < 60 * 90 && c.tasks.active != null; f++) {
            if (c.tasks.active.step != last || f % 60 == 0) { last = c.tasks.active.step; var s = c.tasks.active.current(); float[] at = c.tasks.waypoint(); if (at == null) break; float off = s != null && s.kind().equals("meet") ? 1.4f : 0;
                if (s != null && s.to() != null && g.actor(dark.ai.Residents.id(s.to())) instanceof rpg.ai.Npc n) { g.teleport(g.player, n.x + (float) Math.sin(n.yaw) * off, n.y, n.z + (float) Math.cos(n.yaw) * off); g.player.yaw = rpg.actor.Actor.wrap(n.yaw + (float) Math.PI); } else g.teleport(g.player, at[0], at[1], at[2]); t.frames(4); if (c.tasks.active != null && c.tasks.active.step != last && s != null && s.kind().equals("meet") && last == steps - 2) t.shot("crew-" + id); }
            t.frames(1);
        }
        if (c.tasks.active != null) { t.need(id + " finished (stuck at " + c.tasks.label() + ")", false); c.tasks.abandon(); }
    }

    static void heatIcons() {
        t.section("0.0.1.5: heat icons say what the police really have");
        CityChecks.daytime();
        g.ui.console.core.set("ai_ignore_player", "1");
        try {
            c.enforcement.pardon(c.me, "check"); c.enforcement.perimeters.clear();
            cooled("ASSAULT", 2, true);
            int[] h = c.enforcement.hud();
            t.need("heat keeps its tier", h[0] == 2 && h[1] == Enforcement.Phase.RESIDUAL.ordinal());
            var rows = c.enforcement.identifiers();
            System.out.println("    (heat) described: " + rows);
            t.need("an unnamed suspect with a description is red heat", c.enforcement.heatDescribed());
            t.need("heat still lists what they have (changed outfit reads as clear)", rows.stream().anyMatch(r -> r.key().equals("outfit") && r.state().equals("CLEAR")));
            t.frames(80); t.shot("015-heat-described");
            c.enforcement.pardon(c.me, "check");
            cooled("ASSAULT", 2, false);
            t.need("nothing usable in the file is black and red heat", !c.enforcement.heatDescribed());
            t.frames(80); t.shot("015-heat-unknown");
            for (int stars : new int[]{1, 3, 6}) {
                c.enforcement.pardon(c.me, "check"); c.enforcement.devWanted(stars);
                double left = c.enforcement.incidents.values().stream().filter(x -> x.stars == stars).mapToDouble(x -> x.searchUntil - g.time).max().orElse(0);
                t.need(stars + " stars are searched for " + stars * 30 + " s (" + Math.round(left) + ")", Math.abs(left - stars * 30) < 1);
            }
            c.enforcement.pardon(c.me, "check");
            cooled("ASSAULT", 2, false);
            // two cases: the big one they know sod all about, the small one they do
            c.enforcement.perimeters.clear();   // the six-star mess above left a scene right here
            cooled("THEFT", 1, true);
            t.need("the stars describe the case they count, not some other file", c.enforcement.hud()[0] == 2 && !c.enforcement.heatDescribed());
        } finally { c.enforcement.pardon(c.me, "check"); c.enforcement.perimeters.clear(); g.ui.console.core.set("ai_ignore_player", "0"); }
    }

    /** A petty theft an officer saw, as the report path leaves it: case, citation, street bounty. */
    static void cite(Npc officer) {
        long id = c.enforcement.newIncidentId("THEFT", c.me);
        c.enforcement.incident(id, "THEFT", g.player, g.player.x, g.player.z);
        c.enforcement.reportWith(id, "officer:" + officer.id, c.me, Map.of("appearance", "x"), 0.95f, 1f);
        var cs = c.law.openCase(c.me); cs.charges.add("theft"); cs.fine += 100;
        g.law.setBounty(g.player, DevCity.CITY, 100);
    }
    private static boolean refuse(Npc o) {
        for (int i = 0; i < 60 * 12; i++) {
            if (t.hud.open() != null && t.hud.open().standoff) break;
            if (i % 60 == 0) { g.teleport(o, g.player.x + 1.3f, DevCity.FLOOR, g.player.z); o.yaw = o.wantYaw = (float) Math.atan2(-(g.player.x - o.x), 0); }
            if (g.law.halt(o, g.player) == null) t.frames(1);
        }
        var d = t.hud.open();
        if (d == null) return false;
        for (var ch : new ArrayList<>(d.choices)) if (ch.label().startsWith("Not now") || ch.label().startsWith("Refuse")) { g.ui.closeDialog(); ch.action().run(); return true; }
        return false;
    }

    static void fineRefused() {
        t.section("0.0.1.5: refusing a fine, then refusing another");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 5, 5);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        Npc o = CityChecksStress.officerNear(spot[0] + 1.3f, spot[1]);
        long owed0 = c.enforcement.bounty(c.me);
        cite(o);
        t.need("the officer asks and the player refuses", refuse(o));
        t.frames(60);
        System.out.printf("    (fine) after the first no: stars %d, phase %s, owed %d, officer %s '%s'%n", c.enforcement.hud()[0], c.enforcement.phase(), c.enforcement.bounty(c.me) - owed0, o.goal, o.lastOutcome);
        t.need("the wanted level and the heat are gone", c.enforcement.hud()[0] == 0 && c.enforcement.phase() == Enforcement.Phase.NONE);
        t.need("the fine isn't", c.enforcement.bounty(c.me) - owed0 == 100);
        boolean nagged = false;
        for (int i = 0; i < 60 * 15; i++) { t.frames(1); if (t.hud.open() != null && t.hud.open().standoff || o.fightTarget == g.player.id || c.arrests.busy()) nagged = true; }
        t.need("nobody comes back about that one", !nagged && c.enforcement.hud()[0] == 0);
        var saved = c.save(); var street = g.law.save();
        g.law.load(street); c.load(saved); t.frames(5);
        cite(o);
        t.need("a second fine is refused", refuse(o));
        boolean chased = false, held = false;
        for (int i = 0; i < 60 * 40 && !held; i++) {
            t.frames(1);
            if (o.fightTarget == g.player.id) chased = true;
            held = c.arrests.busy() || g.law.inCustody(g.player);
        }
        System.out.printf("    (fine) after the second no: stars %d, chased %s, held %s, officer %s '%s'%n", c.enforcement.hud()[0], chased, held, o.goal, o.lastOutcome);
        t.need("the second no is an arrest (and it survives a reload)", held);
        for (int i = 0; i < 60 * 25 && c.arrests.busy(); i++) t.frames(1);
        t.need("and it sticks: custody", g.law.inCustody(g.player));
        if (g.law.inCustody(g.player)) { c.law.release(); t.frames(10); }
    }

    /** Six stars with the player shooting, then six stars with empty hands. */
    static void militaryEngages() {
        t.section("0.0.1.5: six stars, the Military turns up and fights");
        CityChecks.daytime();
        var base = DevCity.place("military");
        for (boolean armed : new boolean[]{true, false}) {
            CityChecks004.fresh();
            float[] spot = CityChecks005.clearSpot(armed ? DevCity.spawnX : base.cx(), armed ? DevCity.spawnZ : base.cz() + 70, 5, 5);
            t.at(spot[0], DevCity.FLOOR, spot[1], 0);
            if (armed) CityChecks005.arm("pistol");
            else c.loadout.holsterHand();
            g.ui.console.god = true;   // the police kill the tester long before the army's crossed town. that's their job, not this check's
            c.enforcement.devWanted(6);
            t.frames(90);
            t.need("six stars gets an army, even with the last lot still walking home (" + c.military.deployed() + ")", c.military.deployed() >= 30);
            long shots0 = soldierShots(), hits0 = c.firearms.hitLog.size(), engaged0 = c.military.engagements, contacts0 = c.military.contacts;
            double start = g.time, seen = -1, fired = -1; int most = 0, covering = 0;
            int laidOff = 0; Set<String> ownSide = new HashSet<>(); boolean onPlayer = false;
            for (int i = 0; i < 60 * 150; i++) {
                if (c.enforcement.stars() == 0 && laidOff++ == 0) {
                    System.out.printf("    (military) six stars gone at %.0fs: alive %s, death %s, law %s, arrests %s%n", g.time - start, g.player.alive, g.death.active, c.law.state, c.arrests.phase);
                    var log = g.state.all(); for (var e : log.subList(Math.max(0, log.size() - 14), log.size())) System.out.println("      " + e.line());
                    break;
                }
                g.player.hp = g.player.maxHp(); g.player.stamina = 100;
                if (armed && i % 120 == 0 && !dark.item.CityItems.firearm(g.player.main())) {
                    // the police got here first and took it off him. the army's owed a man with a gun
                    System.out.printf("    (military) %.0fs: the gun's gone (holding %s, sheathed %s, drawn %s, restraint %d); another one%n", g.time - start, g.player.main() == null ? "nothing" : g.player.main().id, g.player.sheathed, c.loadout.drawn() != null, g.player.restraint);
                    g.player.restraint = 0; CityChecks005.arm("pistol");
                }
                if (armed && i % 120 == 0) { var gun = c.loadout.drawn(); if (gun != null) { gun.charges = 3; g.player.cs.reload = 0; c.firearms.fire(g.player, g.controller.camYaw, 1.2f); } }
                if (c.arrests.busy()) c.arrests.reset();
                t.frames(1);
                most = Math.max(most, c.military.deployed());
                for (Npc n : c.military.roster()) if (n.alive && n.fightTarget != 0) {
                    if (n.fightTarget == g.player.id) onPlayer = true;
                    else if (g.actor(n.fightTarget) instanceof Npc o && (o.soldier || o.watch())) ownSide.add(n.name + " at " + o.name);
                }
                if (seen < 0 && c.military.contacts > contacts0) seen = g.time - start;
                if (fired < 0 && soldierShots() > shots0) for (Npc n : c.military.roster()) if (n.fightTarget != 0) { System.out.printf("    (military) first shot: %s at %s, goal %s '%s', provoked by %s, %.0f m from the player%n", n.name, g.nameOf(n.fightTarget), n.goal, n.lastOutcome, g.nameOf(n.provokedBy), n.distTo(g.player)); break; }
                if (fired < 0 && soldierShots() > shots0) fired = g.time - start;
                if (i % 60 == 0) for (Npc n : c.military.roster()) if (n.duty != null && "holding the suspect for the police".equals(n.duty.why)) covering++;
                if (i % 1800 == 0) report(g.time - start);
                if (armed ? fired >= 0 && g.time - start > fired + 15 : covering > 12) break;
            }
            report(g.time - start);
            long shots = soldierShots() - shots0; int struck = 0;
            for (int i = (int) hits0; i < c.firearms.hitLog.size(); i++) { long[] h = c.firearms.hitLog.get(i); if (h[1] == g.player.id && g.actor(h[0]) instanceof Npc s && s.soldier) struck++; }
            System.out.printf("    (military) %s: %d deployed, contact at %.0fs, first shot at %.0fs, %d shots, %d hits, %d engagements, covering samples %d, stars %d%n", armed ? "armed" : "unarmed", most, seen, fired, shots, struck, c.military.engagements - engaged0, covering, c.enforcement.stars());
            t.need("no soldier turns on a cop or another soldier " + ownSide, ownSide.isEmpty());
            if (armed) t.need("the line keeps shooting (" + shots + " rounds)", shots >= 10);
            t.need("soldiers deploy and find the " + (armed ? "shooter" : "suspect"), most > 0 && seen >= 0);
            if (armed) {
                t.need("they shoot back, and hit", shots > 0 && struck > 0);
                t.need(String.format("within 20 s of seeing him, not a minute (%.0f s)", fired - seen), fired >= 0 && seen >= 0 && fired - seen < 20);
            }
            else t.need("empty hands are held at gunpoint, not shot", covering > 0 && !onPlayer && struck == 0);
            t.shot("015-military-" + (armed ? "armed" : "unarmed"));
            c.enforcement.devWanted(0);
            g.ui.console.god = false;
        }
        g.player.hp = g.player.maxHp();
    }
    private static long soldierShots() { long s = 0; for (Npc n : c.military.roster()) s += c.firearms.firedBy.getOrDefault(n.id, 0L); return s; }
    private static void report(double at) {
        Npc near = null; int loaded = 0, rifles = 0;
        for (Npc n : c.military.roster()) {
            if (!n.alive || c.military.issued.get(n.id) == null) continue;
            if (n.loaded) loaded++;
            if (n.main() != null && n.main().id.equals(dark.law.Military.RIFLE)) rifles++;
            if (near == null || n.distTo(g.player) < near.distTo(g.player)) near = n;
        }
        System.out.printf("    (military) %.0fs: %d assigned, %d loaded, %d with rifles out; stars %d%s%n", at, c.military.deployed(), loaded, rifles, c.enforcement.stars(),
                near == null ? "" : String.format("; nearest %s %.0f m, sees %s, goal %s '%s', duty %s '%s' arrived %s, target %s, at (%.0f, %.0f)", near.name, near.distTo(g.player), g.ai.canSee(near, g.player), near.goal, near.lastOutcome, near.duty == null ? "-" : near.duty.kind, near.duty == null ? "-" : near.duty.why, near.duty != null && near.duty.arrived(), g.nameOf(near.fightTarget), near.x, near.z));
    }
}
