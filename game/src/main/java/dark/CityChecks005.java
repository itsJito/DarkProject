package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import java.util.Map;
import dark.item.CityItems;
import dark.world.DevCity;
import rpg.ai.Npc;

/**
 * Alpha 0.0.0.5's acceptance checks. Each section starts from a clean scene (CityChecks004.fresh) and puts the systems it
 * checks through their real paths; the screenshots go to build/city-shots with the rest.
 */
final class CityChecks005 {
    private CityChecks005() {}

    static void all() {
        CityChecks004.fresh(); hudLayout();
        CityChecks004.fresh(); policeDeath();
        CityChecks004.fresh(); breakout();
        CityChecks004.fresh(); alarmResponse();
        CityChecks004.fresh(); searchCordon();
        CityChecks004.fresh(); swatSweep();
        CityChecks004.fresh(); hairCatalog();
        CityChecks004.fresh(); maskSlot();
        CityChecks004.fresh(); gunHandling();
        CityChecks004.fresh(); selectorDrop();
        CityChecks004.fresh(); lootScreens();
        CityChecks004.fresh(); wreckCollision();
        CityChecks004.fresh(); mafiaRoster();
        CityChecks004.fresh(); population();
        CityChecks004.fresh(); gaitStyles();
        CityChecks004.fresh(); idleStances();
        CityChecks004.fresh(); swatTeams();
    }

    /** two police stations, each with a five-member SWAT team; a tier 4 response sends the team nearest the incident. */
    static void swatTeams() {
        t.section("005 SWAT teams");
        java.util.List<String> keys = new java.util.ArrayList<>();
        for (Object o : dark.Data.raw(dark.Data.obj(dark.Data.obj(dark.Data.root(), "enforcement"), "rosters"), "tactical")) keys.add(String.valueOf(o));
        int city = 0, town = 0; boolean kit = true;
        for (String k : keys) {
            Npc n = res(k);
            if (n == null) { kit = false; continue; }
            if (DevCity.TOWN.equals(n.homeJurisdiction)) town++; else city++;
            kit &= CityChecks004.carries(n, "carbine_rifle") && n.gaitStyle == rpg.actor.Gait.Style.SWAT;
        }
        t.need("two stations, a five-member SWAT team at each (" + city + " DevCity, " + town + " DevTown)", keys.size() == 10 && city == 5 && town == 5);
        t.need("every SWAT officer is armed with a carbine and moves as SWAT", kit);
        g.ui.console.core.set("ai_disabled", "1");
        var p = DevCity.place("police");
        float[] at = p.point("door");
        g.teleport(g.player, at[0], DevCity.FLOOR, at[2]);
        var in = pursuit(4, "ARMED_ASSAULT");
        c.enforcement.dispatch();
        int sent = 0, sentTown = 0;
        for (String k : keys) { Npc n = res(k); if (n != null && c.enforcement.assigned.containsKey(n.id)) { sent++; if (DevCity.TOWN.equals(n.homeJurisdiction)) sentTown++; } }
        t.need("a 4-star response in DevCity sends the DevCity team only (" + sent + " sent, " + sentTown + " from DevTown)", sent == 5 && sentTown == 0);
        c.enforcement.devWanted(0);
        g.ui.console.core.set("ai_disabled", "0");
    }

    static Npc res(String key) { return dark.ai.Residents.IDS.containsKey(key) && g.actor(dark.ai.Residents.id(key)) instanceof Npc n ? n : null; }

    /** A pursuit case against the player: seen by an officer, contact made, at the given tier. */
    static dark.law.Enforcement.Incident pursuit(int tier, String kind) {
        long id = c.enforcement.newIncidentId("CHECK", 0);
        var in = c.enforcement.incident(id, kind, g.player, g.player.x, g.player.z);
        Npc o = res("officer");
        c.enforcement.reportWith(id, "officer:" + o.id, c.me, Map.of("appearance", dark.law.Enforcement.appearanceOf(g.player)), 0.9f, 1f);
        in.pursuit = dark.law.Enforcement.Pursuit.PURSUING; in.stars = tier; in.peak = Math.max(in.peak, tier); in.hadContact = true; in.lastContact = g.time;
        in.lastX = g.player.x; in.lastZ = g.player.z;
        return in;
    }

    /**
     * Killed by the police (gamefixes: the player was put in jail instead of dying): an officer's killing blow is a death,
     * seen through ragdoll, freeze and DEAD, and only then, with the pursuit active, recovered into custody.
     */
    static void policeDeath() {
        t.section("005 Death by the police");
        Npc o = res("officer");
        pursuit(3, "ASSAULT");
        g.player.cs.lastAttacker = o.id;
        g.combat.bleedOut(g.player, o.id);
        t.need("an officer's killing blow kills (no arrest in its place)", !g.player.alive && g.death.active && c.law.state == dark.law.CityLaw.State.FREE);
        t.need("the killer is remembered", g.death.killer == o.id);
        t.frames(20);
        t.need("the body falls first (ragdoll, no grey yet)", g.death.active && !g.death.frozen() && g.death.grade() == 0);
        t.shot("005-death-ragdoll");
        int f = 0; while (g.death.active && !g.death.frozen() && f++ < 400) t.frames(1);
        t.frames(40);
        t.need("then the frame freezes and drains to black and white", g.death.frozen() && g.death.grade() > 0.95f);
        t.frames(30);
        t.need("then DEAD is shown", g.death.splash());
        t.shot("005-death-dead");
        f = 0; while (g.death.active && f++ < 600) t.frames(1);
        t.need("the presentation runs to its end by itself", !g.death.active && g.player.alive);
        t.need("died during an active pursuit: recovered into custody, after dying", c.law.state == dark.law.CityLaw.State.INCARCERATED);
        c.law.release(); t.frames(5);
    }

    /**
     * Breaking out (gamefixes: escaping just put the player back in the cell): leaving the facility's grounds by any way is
     * a real escape - a fugitive with the unserved time kept; unseen, the police learn of it at the headcount.
     */
    static void breakout() {
        t.section("005 Breakout");
        g.ui.console.core.set("ai_disabled", "1");
        g.law.arrest(g.player, dark.world.DevCity.CITY, res("officer"));
        t.frames(5);
        t.need("booked into custody", c.law.state == dark.law.CityLaw.State.INCARCERATED);
        double left = c.law.sentenceLeft;
        t.frames(10);
        t.need("KLASP is live in custody", !c.klasp.restricted());
        var p = c.law.facilityPlace();
        for (Npc n : g.npcs) if (n.watch() && p.inside(n.x, n.z)) g.teleport(n, p.x0 - 30, dark.world.DevCity.FLOOR, p.z0 - 30);
        t.at(p.x1 + 6, dark.world.DevCity.FLOOR, p.cz(), 0);
        t.frames(10);
        t.need("leaving the facility is an escape: a fugitive, not walked back", c.law.state == dark.law.CityLaw.State.FUGITIVE && !p.inside(g.player.x, g.player.z));
        t.need("the unserved time is kept", Math.abs(c.law.sentenceLeft - left) < 30);
        t.need("unseen, nobody knows yet", c.law.discoverAt > 0);
        for (int i = 0; i < 60 * 48 && c.law.discoverAt > 0; i++) t.frames(1);
        t.need("the headcount finds the cell empty and the search begins", c.law.discoverAt < 0 && g.npcs.stream().anyMatch(n -> n.hunt != null && n.hunt.target == c.me));
        g.ui.console.core.set("ai_disabled", "0");
        c.law.release(); t.frames(5);
    }

    /** An alarm (gamefixes: cops didn't run to alarms): the nearest free officer acknowledges and runs there. */
    static void alarmResponse() {
        t.section("005 Alarm response");
        CityChecks.daytime();
        var b = c.security.buildings.get("store");
        var store = dark.world.DevCity.place("store");
        long id = c.enforcement.newIncidentId("CHECK", 0);
        c.enforcement.incident(id, "THEFT", null, store.cx(), store.cz());
        b.alertUntil = -1;
        c.security.after(id, "THEFT", store.cx(), store.cz(), java.util.List.of());
        Npc r = null;
        for (Npc n : g.npcs) if (n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.RESPOND && n.duty.incident == id) r = n;
        t.need("an officer is dispatched to the alarm", r != null);
        if (r == null) return;
        t.need("the response is urgent: run", r.duty.run);
        float d0 = (float) Math.hypot(r.x - r.duty.x, r.z - r.duty.z);
        boolean ran = false;
        for (int i = 0; i < 60 * 40 && r.duty != null && !r.duty.arrived(); i++) { t.frames(1); if (r.goal == rpg.ai.Brain.Goal.DUTY && r.vx * r.vx + r.vz * r.vz > 16) ran = true; }
        if (!ran) System.out.printf("    (diag) alarm responder %s goal %s duty %s run %s arrived %s speed %.2f loaded %s%n", r.name, r.goal, r.duty == null ? "none" : r.duty.kind, r.duty != null && r.duty.run, r.duty != null && r.duty.arrived(), Math.hypot(r.vx, r.vz), r.loaded);
        t.need("they run there (" + String.format("%.0f m away", d0) + ")", ran || d0 < 6 || !r.loaded);
        t.need("they arrive, look over the scene, then search round it", r.duty == null || r.duty.arrived());
        t.shot("005-alarm-response");
    }

    /**
     * Lost contact (gamefixes: cops didn't search properly or set perimeters): the response splits - searchers fan out
     * from the last sighting while the rest hold a cordon ring facing out.
     */
    static void searchCordon() {
        t.section("005 Search and cordon");
        var in = pursuit(5, "ARMED_ASSAULT");
        in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING; in.searchUntil = g.time + 120;
        g.ui.console.core.set("ai_ignore_player", "1");
        t.frames(30);
        long cordon = g.npcs.stream().filter(n -> n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CORDON && n.duty.incident == in.id).count();
        long search = g.npcs.stream().filter(n -> n.hunt != null && n.hunt.target == c.me && n.hunt.reach > 16).count();
        t.need("a cordon is set on the search perimeter (" + cordon + " posts)", cordon >= 2);
        t.need("searchers fan out from the last sighting over a wide area (" + search + ")", search >= 2);
        var pm = c.enforcement.perimeters.stream().filter(p -> p.incident == in.id && p.type.equals("SEARCH") && !p.units.isEmpty()).findFirst().orElse(null);
        t.need("the search perimeter records its units", pm != null);
        boolean outward = g.npcs.stream().filter(n -> n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CORDON).allMatch(n -> {
            float fx = (float) -Math.sin(n.duty.faceYaw), fz = (float) -Math.cos(n.duty.faceYaw);
            return fx * (n.duty.x - in.lastX) + fz * (n.duty.z - in.lastZ) > 0; });
        t.need("cordon posts face out from the search", outward);
        // Reserve units deploy from their real station. Give them time to travel
        // within the active search and count physical arrival at the assigned post.
        long posted = 0;
        double arrivalDeadline = in.searchUntil;
        while (g.time < arrivalDeadline && posted == 0 && in.pursuit == dark.law.Enforcement.Pursuit.SEARCHING) {
            for (int frame = 0; frame < 30; frame++) g.game.tick(1 / 60f);
            posted = g.npcs.stream().filter(n -> n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CORDON
                    && n.duty.incident == in.id && n.duty.arrived()
                    && Math.hypot(n.x - n.duty.x, n.z - n.duty.z) <= 1.5).count();
        }
        if (posted == 0) for (Npc n : g.npcs) {
            if (n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CORDON && n.duty.incident == in.id)
                System.out.printf("    (cordon) %s %.1f m from post, %s, %s, loaded %s, action %s, route %d, failures %d%n",
                        n.name, Math.hypot(n.x - n.duty.x, n.z - n.duty.z), n.goal,
                        n.lastOutcome, n.loaded, n.nativeAction, n.routeCells, n.failStreak);
        }
        t.need("units reach their cordon posts (" + posted + ")", posted >= 1);
        t.shot("005-search-cordon");
        g.ui.console.core.set("ai_ignore_player", "0");
    }

    /** SWAT clear the building the suspect was last seen in; then the unidentified case closes and forgets them. */
    static void accessChange() { sweepScenario(true); }
    static void swatSweep() { sweepScenario(false); }
    private static void sweepScenario(boolean testAccess) {
        t.section("005 SWAT building sweep");
        g.ui.console.core.set("ai_ignore_player", "1");
        var store = dark.world.DevCity.place("store");
        t.at(store.cx(), dark.world.DevCity.FLOOR, store.cz(), 0);
        var in = pursuit(4, "ARMED_ASSAULT");
        in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING; in.searchUntil = g.time + 400;
        t.frames(10);
        var sw = c.enforcement.sweeps.get(in.id);
        t.need("a tactical team is tasked to clear the building last seen in", sw != null && sw.rooms.size() >= 2);
        if (sw == null) { g.ui.console.core.set("ai_ignore_player", "0"); return; }
        long stacking = g.npcs.stream().filter(n -> n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CLEAR).count();
        t.need("the team stacks at the entrance first (" + stacking + ")", stacking >= 2 && !sw.stacked);
        boolean interrupted=false, recovered=false;
        for (int i=0;i<300 && !sw.done;i++) {
            t.run(1);
            if (i==39) t.shot("005-swat-sweep");
            if (interrupted || !sw.stacked) continue;
            for (Npc n:g.npcs) {
                var duty=n.duty;
                if (duty==null || duty.incident!=in.id || duty.kind!=rpg.ai.Duty.Kind.CLEAR || !"ASSIGNED".equals(duty.room)) continue;
                // rooms are cleared in pairs: the partner already on it stays; at most one more is sent, never a crowd
                long before=g.npcs.stream().filter(o->o!=n && o.duty!=null && o.duty.incident==in.id
                        && o.duty.kind==rpg.ai.Duty.Kind.CLEAR && o.duty.stack==duty.stack && "ASSIGNED".equals(o.duty.room)).count();
                n.duty=null;
                interrupted=true;
                c.enforcement.dispatch();
                long after=g.npcs.stream().filter(o->o.duty!=null && o.duty!=duty && o.duty.incident==in.id
                        && o.duty.kind==rpg.ai.Duty.Kind.CLEAR && o.duty.stack==duty.stack).count();
                recovered=after>=1 && after<=before+1;
                if (!recovered) System.out.println("    (diag) room "+duty.stack+": "+before+" partner(s) before, "+after+" owner(s) after");
                break;
            }
        }
        t.need("interrupted room work stays owned: the pair partner, or one new owner, never a crowd",recovered);
        int inspected=java.util.Collections.frequency(sw.state,"INVESTIGATED");
        t.need("the search finishes with actual visits ("+inspected+" inspected, "+(sw.rooms.size()-inspected)+" unavailable)",
                sw.done && sw.remaining()==0 && inspected>0);
        if (testAccess) {
            var door=g.objects.doors().stream().filter(d->store.inside(d.x,d.z) && d.name.equals("Stockroom door")).findFirst().orElseThrow();
            var missed=new java.util.ArrayList<Integer>();
            for (int i=0;i<sw.rooms.size();i++) if (sw.state.get(i).equals("UNAVAILABLE")) missed.add(i);
            float stock=store.point("stock")[0];
            boolean behind=missed.stream().allMatch(i->(sw.rooms.get(i)[0]-door.x)*(stock-door.x)>0);
            t.need("unvisited points are confined to the locked stockroom "+missed,(door.locked || door.relock) && behind && !missed.isEmpty());
            boolean locked=door.locked, temporary=door.relock;
            try {
                door.relock=false;
                door.setLocked(g,false);
                for (int index:missed) {
                    float[] r=sw.rooms.get(index);
                    float[] origin=store.point("aisle");
                    var route=g.vox.navigation.route(origin[0],origin[1],origin[2],r[0],origin[1],r[1],d->!d.locked,false,sw.commander,null,g.time);
                    System.out.printf("    [route] point %d, length %d, unlocked=%b%n",index,route==null ? -1 : route.length,!door.locked);
                }
                t.run(2);
                t.need("new access reopens only the unvisited objectives",!sw.done &&
                        java.util.Collections.frequency(sw.state,"INVESTIGATED")==inspected);
                for (int i=0;i<missed.size()*95 && !sw.done;i++) t.run(1);
                int total=java.util.Collections.frequency(sw.state,"INVESTIGATED");
                t.need("all accessible points physically inspected after access changes ("+total+"/"+sw.rooms.size()+")",
                        sw.done && total==sw.rooms.size());
                t.shot("009-access-restored");
            } finally { door.relock=temporary; door.setLocked(g,locked); }
        }
        long me = c.me;
        in.links.get(me).desc.remove("appearance");
        in.links.get(me).stage = dark.law.Enforcement.Stage.SUSPECTED;
        in.searchUntil = g.time - 1;
        t.frames(10);
        // the search ends in heat first (black/red: nothing usable on them), and the case closes when that heat runs out
        t.need("search over, no identity: heat holds the tier (black/red), the case still open", c.enforcement.phase() == dark.law.Enforcement.Phase.RESIDUAL && !c.enforcement.heatDescribed() && in.links.get(me) != null);
        in.heatUntil = g.state.minutes - 1;
        t.frames(10);
        t.need("lost without an identity: closed unidentified, no stars, nothing kept", in.links.get(me) == null && c.enforcement.hud()[0] == 0 && c.enforcement.closed.contains(in.id + "#" + me));
        t.need("a late report can't reopen it", !c.enforcement.reportWith(in.id, "witness:12345", me, Map.of(), 0.9f, 0.9f));
        g.ui.console.core.set("ai_ignore_player", "0");
    }

    /**
     * The HUD's corners: the wanted stars at the very top right with the case's identifiers under them, the status stack
     * below; the equipped weapon and its rounds at the bottom right, with the KLASP prompt above it and never over it.
     */
    static void hudLayout() {
        t.section("005 HUD layout");
        g.ui.console.core.set("ai_disabled", "1");
        // someone to aim at: the nearest resident who isn't police
        Npc who = null;
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.role != Npc.Role.GUARD && n.role != Npc.Role.OFFICER && (who == null || n.distTo(g.player) < who.distTo(g.player))) who = n;
        t.need("a resident to aim at", who != null);
        // dressed for it: a hat, a top and trousers from the store's lines (given for the scenario, then worn)
        for (String sl : new String[]{"hat", "top", "legs", "shoes"}) if (c.wardrobe.worn(sl) == null)
            for (var st : c.wardrobe.shop.values()) if (st.slot.equals(sl)) { c.wardrobe.wear(c.wardrobe.add(st.sku, st.name, st.slot, st.index, st.color, "scenario")); break; }
        System.out.println("    (scenario) the player was dressed for the checks");
        // a case against the player with a sighted report: the garments worn at the time become its identifiers
        long id = c.enforcement.newIncidentId("CHECK", 0);
        var in = c.enforcement.incident(id, "ASSAULT", g.player, g.player.x, g.player.z);
        c.enforcement.reportWith(id, "witness:" + who.id, c.me, Map.of(), 0.6f, 0.9f);
        in.pursuit = dark.law.Enforcement.Pursuit.PURSUING; in.stars = 3; in.hadContact = true; in.lastContact = g.time;
        t.frames(3);
        var rows = c.enforcement.identifiers();
        t.need("the displayed case carries its five identifier rows: identity, accomplice, outfit, weapon, CCTV (" + rows.size() + ")",
                rows.stream().map(dark.law.Enforcement.IdRow::key).toList().equals(java.util.List.of("id", "associate", "outfit", "weapon", "cctv")));
        t.need("the outfit worn at the time is a known identifier, matching what is worn now", rows.stream().anyMatch(r -> r.key().equals("outfit") && r.state().equals("MATCH")));
        // the gun drawn, aimed at the resident: the weapon block and the at-gunpoint KLASP prompt both up
        var gun = CityChecks004.gun();
        c.loadout.draw(gun); t.frames(30);
        // the resident brought into the open street in front of the player (the AI is held still)
        float sx = dark.world.DevCity.spawnX, sz = dark.world.DevCity.spawnZ;
        t.at(sx, dark.world.DevCity.FLOOR, sz, 0);
        g.teleport(who, sx, dark.world.DevCity.FLOOR, sz - 3.2f);
        who.yaw = (float) Math.PI; g.controller.snapTo(0); t.frames(4);
        g.controller.camPitch = -0.12f;
        c.klasp.aimHeld = true; t.frames(90);
        var hud = c.hud;
        t.need("KLASP offers an armed action at the resident", !c.klasp.armedActions.isEmpty());
        t.need("the weapon block is showing", hud.weaponShown() > 0.99f);
        // the prompt panel's bottom edge (from the screen's bottom) clears the weapon block's top edge
        float promptBottom = 84 + hud.liftForPrompts(), weaponTop = 20 + 56 + 58;
        t.need("the KLASP prompt sits above the weapon block (" + promptBottom + " >= " + weaponTop + ")", promptBottom >= weaponTop + 4);
        t.shot("005-hud-armed-prompt");
        // the clothes changed: the OUTFIT identifier no longer matches what they see
        for (String sl : dark.law.Enforcement.ID_SLOTS) if (c.wardrobe.worn(sl) != null) c.wardrobe.remove(sl);
        t.need("a changed outfit shows as no longer matching", c.enforcement.identifiers().stream().anyMatch(r -> r.key().equals("outfit") && r.state().equals("CLEAR")));
        // holstered and targeting: the social prompt, with the weapon block faded and the prompt dropped back down
        c.klasp.aimHeld = false; CityChecks004.relax(); t.frames(400);
        CityChecks004.faceNpc(who, 2.4f);
        c.klasp.aimHeld = true; t.frames(90);
        t.shot("005-hud-social-prompt");
        c.klasp.aimHeld = false; CityChecks004.relax();
        c.enforcement.incidents.remove(id);
        g.ui.console.core.set("ai_disabled", "0");
    }

    /** the sixteen hairstyles and sixteen facial-hair presets, lined up on residents for review. */
    static void hairCatalog() {
        t.section("005 Hair catalog");
        g.ui.console.core.set("ai_disabled", "1");
        t.need("sixteen hairstyles and sixteen facial-hair presets, named as authored",
                rpg.actor.Appearance.HAIRSTYLES == 16 && rpg.actor.Appearance.BEARDS == 16 && rpg.actor.Appearance.HAIRSTYLE_NAMES[0].equals("Bald") && rpg.actor.Appearance.BEARD_NAMES[0].equals("Clean Shaven"));
        java.util.List<Npc> row = new java.util.ArrayList<>();
        for (Npc n : g.npcs) if (n.alive && !n.watch() && row.size() < 4) row.add(n);
        float[] spot = clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 4, 6);
        float px = spot[0], pz = spot[1];
        java.util.Map<Npc, rpg.actor.Appearance> was = new java.util.HashMap<>();
        for (Npc n : row) was.put(n, n.look.copy());
        for (int pass = 0; pass < 8; pass++) {
            boolean beard = pass >= 4;
            for (int i = 0; i < row.size(); i++) {
                Npc n = row.get(i);
                int k = (pass % 4) * 4 + i;
                n.look.female = !beard && (k % 3 == 2); n.look.hat = 0; n.look.glasses = 0; n.look.neck = 0;
                n.look.hair = beard ? 1 : k; n.look.beard = beard ? k : 0; n.look.hairColor = 1 + i % 3; n.look.beardColor = n.look.hairColor;
                g.teleport(n, px - 1.35f + i * 0.9f, dark.world.DevCity.FLOOR, pz);
                n.yaw = 0.35f * (i - 1.5f); n.vx = n.vz = 0;
            }
            g.teleport(g.player, px, dark.world.DevCity.FLOOR, pz + 30);
            float eye = dark.world.DevCity.FLOOR + 1.75f;
            g.reviewCam = new float[]{px, eye + 0.1f, pz - 2.7f, px, eye - 0.15f, pz};
            t.frames(8);
            for (Npc n : row) { n.vx = n.vz = 0; }
            t.shot("005-" + (beard ? "beard" : "hair") + "-" + (pass % 4));
        }
        g.reviewCam = null;
        for (var e : was.entrySet()) { var l = e.getKey().look; var o = e.getValue(); l.female = o.female; l.hair = o.hair; l.beard = o.beard; l.hairColor = o.hairColor; l.beardColor = o.beardColor; l.hat = o.hat; l.glasses = o.glasses; l.neck = o.neck; }
        g.ui.console.core.set("ai_disabled", "0");
    }

    /** The nearest open ground to a point: a w-by-d patch of floor with nothing standing on it (for staged review shots). */
    static float[] clearSpot(float x, float z, int w, int d) {
        int fl = dark.world.DevCity.FLOOR;
        for (int r = 0; r < 60; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            int x0 = (int) x + dx, z0 = (int) z + dz; boolean ok = true;
            for (int i = -w; i <= w && ok; i++) for (int j = -d; j <= d && ok; j++) for (int y = fl; y < fl + 4 && ok; y++)
                if (g.vox.solid(x0 + i, y, z0 + j) || !g.vox.solid(x0 + i, fl - 1, z0 + j)) ok = false;
            if (ok) return new float[]{x0 + 0.5f, z0 + 0.5f};
        }
        return new float[]{x, z};
    }

    /**
     * The mask slot (gamefixes): its own slot beside headwear and eyewear, worn through the ordinary wardrobe,
     * hiding the face from witnesses (a description, never a legal identity) and showing as the MASK identifier.
     */
    static void maskSlot() {
        t.section("005 Mask slot");
        g.ui.console.core.set("ai_disabled", "1");
        var w = c.wardrobe;
        t.need("masks are their own wardrobe slot", java.util.Arrays.asList(dark.life.Wardrobe.SLOTS).contains("mask"));
        var bal = w.add("balaclava", "Balaclava", "mask", 1, 23, "scenario");
        var cap = w.add("cap_black", "Black cap", "hat", 1, 23, "scenario");
        w.wear(bal); w.wear(cap);
        t.frames(3);
        t.need("a balaclava is worn with a cap at once (the slots are independent)", w.worn("mask") == bal && w.worn("hat") == cap && g.player.look.mask == rpg.actor.Appearance.MASK_BALACLAVA);
        t.need("the mask survives a save of the look", rpg.actor.Appearance.fromArray(g.player.look.toArray()).mask == rpg.actor.Appearance.MASK_BALACLAVA);
        Npc o = res("officer");
        long id = c.enforcement.newIncidentId("CHECK", 0);
        var in = c.enforcement.incident(id, "ASSAULT", g.player, g.player.x, g.player.z);
        c.enforcement.reportWith(id, "witness:" + o.id, c.me, Map.of("appearance", dark.law.Enforcement.appearanceOf(g.player)), 0.9f, 1f);
        var l = in.links.get(c.me);
        t.need("a witness can't record a masked face", l != null && !l.desc.containsKey("appearance") && "balaclava".equals(l.desc.get("slot:mask")));
        t.need("so the case can't become a legal identity on it", l != null && l.stage.ordinal() < dark.law.Enforcement.Stage.CONFIRMED.ordinal());
        float[] spot = clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 3, 4);
        g.teleport(g.player, spot[0], dark.world.DevCity.FLOOR, spot[1]); g.player.yaw = 0; t.frames(2);
        float eye = dark.world.DevCity.FLOOR + 1.6f;
        g.reviewCam = new float[]{spot[0] + 0.3f, eye, spot[1] - 1.6f, spot[0], eye - 0.1f, spot[1]};
        t.frames(40); t.shot("005-mask-balaclava");
        var ban = w.add("bandana", "Bandana", "mask", 2, 3, "scenario");
        w.remove("hat"); w.wear(ban); t.frames(40); t.shot("005-mask-bandana");
        t.need("a bandana replaces the balaclava in the same slot", w.worn("mask") == ban && g.player.look.mask == rpg.actor.Appearance.MASK_BANDANA);
        w.remove("mask"); t.frames(2);
        t.need("taking it off leaves the slot empty and the face bare", w.worn("mask") == null && g.player.look.mask == 0);
        g.reviewCam = null;
        g.ui.console.core.set("ai_disabled", "0");
    }

    /** A gun of a model put in the player's hand with one round left and a box of rounds to reload from. */
    static rpg.item.ItemStack arm(String model) {
        for (var s : new java.util.ArrayList<>(c.loadout.carried())) {
            int i = -1; var h = c.loadout.holster();
            for (int k = 0; k < h.contents.size(); k++) if (h.contents.get(k) == s) i = k;
            if (i >= 0) h.contents.set(i, null);
            // Scenario replacement consumes its old fixture through the conservation
            // ledger, including the gun in hand; it must not silently delete an item.
            g.state.burn(s.def, s.amount);
            c.loadout.registry.remove(s.origin);
        }
        g.player.eq.set(rpg.item.ItemDef.Slot.MAIN, null);
        var def = rpg.item.Items.find(model);
        var st = CityItems.GUNS.get(def.id);
        rpg.item.ItemStack gs = new rpg.item.ItemStack(def, 1, c.me, false, g.state.newRequestId());
        g.state.mint(def, 1); gs.charges = 1;
        c.loadout.registry.put(gs.origin, "gunstore");
        c.loadout.holster().contents.add(gs);
        if (st.ammo() != null) { g.state.mint(st.ammo(), 60); g.player.store(new rpg.item.ItemStack(st.ammo(), 60)); }
        rpg.item.ItemStack held = null; for (var s : c.loadout.carried()) if (s.origin == gs.origin) held = s;
        c.loadout.draw(held); t.frames(30);
        return c.loadout.drawn();
    }

    /**
     * Gun handling (gamefixes): a handgun carried in one hand and aimed with two; each mechanism's own reload, frame by
     * frame (shots on threes: frames 1, 4, 7, 10, ...), driven from the reload's clock rather than every shot's.
     */
    static void gunHandling() {
        t.section("005 Gun handling");
        g.ui.console.core.set("ai_disabled", "1");
        float[] spot = clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 3, 4);
        g.teleport(g.player, spot[0], dark.world.DevCity.FLOOR, spot[1]); g.controller.snapTo(0); g.player.yaw = 0;
        float eye = dark.world.DevCity.FLOOR + 1.3f;
        // from the front, a little to the support side: both hands in view
        g.reviewCam = new float[]{spot[0] - 0.9f, eye + 0.3f, spot[1] - 2.6f, spot[0], eye - 0.2f, spot[1]};
        var gun = arm("pistol");
        t.need("a pistol is in hand", gun != null && gun.def.gunGrip == 1 && gun.def.gunAction == rpg.item.ItemDef.GUN_MAGAZINE_PISTOL);
        g.player.cs.aim = 0; c.klasp.aimHeld = false; t.frames(30);
        t.shot("005-gun-pistol-carry");
        g.controller.in.offDown = true; t.frames(40);
        t.shot("005-gun-pistol-aim");
        g.controller.in.offDown = false; t.frames(30);
        String[] models = {"pistol", "service_revolver", "smg", "pump_shotgun", "auto_shotgun", "assault_rifle", "lever_carbine", "dmr", "rifle", "light_mg", "drum_mg"};
        if (System.getenv("GUN_ONLY") != null) models = new String[]{System.getenv("GUN_ONLY")};
        for (String m : models) {
            gun = arm(m);
            if (gun == null) { t.need(m + " drawn", false); continue; }
            c.firearms.reloadRequest(g.player);
            float total = g.player.gunReloadTime;
            t.need(m + ": a reload starts on its own clock (" + String.format("%.2f s", total) + ")", total > 0.3f && g.player.gunReloadU(g.time) >= 0);
            int frames = Math.round(total * 60), shot = 0;
            for (int f = 1; f <= frames && shot < 8; f++) {
                t.frames(1);
                // frames on threes across the whole reload (1, 4, 7, ...): eight evenly spaced through it
                if (f == 1 + Math.round((frames - 2) * shot / 7f)) { t.shot("005-reload-" + m + "-" + shot); shot++; }
            }
            t.frames(30);
            t.need(m + ": loaded when the reload ends", gun.charges > 1 || c.loadout.drawn() != null && c.loadout.drawn().charges > 1);
        }
        g.reviewCam = null;
        g.ui.console.core.set("ai_disabled", "0");
    }

    /**
     * The selector's Drop: a stowed gun is drawn, then dropped; the same instance lies on the ground with
     * its rounds; an owned gun leaves a last-known marker, and opening its registered locker brings it back.
     */
    static void weaponDown19() {
        t.section("Witnessed firearm surrender");
        var p=g.player;
        var officer=CityChecksStress.officerNear(p.x+1.1f,p.z);
        officer.yaw=officer.wantYaw=(float)Math.PI/2;
        officer.watchTarget=p.id;
        officer.watchUntil=g.time+10;
        c.policeArms.fired(p);
        t.need("recent shooter initially treated as lethal",c.policeArms.lethal(p));
        c.policeArms.weaponDown(p,true);
        t.need("visible surrender permits nonlethal response",!c.policeArms.lethal(p));
        var gun=arm("pistol");
        long serial=gun.origin;
        t.need("drawing again restores threat",c.policeArms.lethal(p));
        c.loadout.knockedFromHand("test");
        officer.watchTarget=0;
        officer.fightTarget=0;
        t.frames(70);
        var locker=dark.law.Evidence.locker(g);
        t.need("officer secures one firearm in evidence",locker.contents.stacks().stream().filter(s->s.origin==serial).count()==1);
        t.need("no duplicate remains on street",g.objects.all().stream().noneMatch(o->o instanceof rpg.objects.GroundItem gi && gi.exists() && gi.stack.origin==serial));
    }

    static void selectorDrop() {
        t.section("005 Selector drop");
        g.ui.console.core.set("ai_disabled", "1");
        var gun = arm("pistol");
        long serial = gun.origin; int rounds = gun.charges;
        c.loadout.holsterHand(); t.frames(10);
        var slot = c.loadout.slots().get(0);
        t.need("the gun is stowed in its selector slot", slot != null && slot.origin == serial && c.loadout.drawn() == null);
        t.need("dropping it is accepted", c.loadout.dropFromWheel(slot) == null);
        t.frames(6);
        t.need("a stowed gun is drawn before it is let go", c.loadout.drawn() != null && c.loadout.drawn().origin == serial);
        boolean lowered = false;
        for (int i = 0; i < 90 && c.loadout.drawn() != null; i++) { t.frames(1); if (g.player.gunDrop > 0.3f) lowered = true; }
        t.need("the drop animation plays before the commit", lowered);
        rpg.objects.GroundItem lying = null;
        for (var o : g.objects.all()) if (o instanceof rpg.objects.GroundItem gi && gi.exists() && gi.stack.origin == serial) lying = gi;
        t.need("the same instance is on the ground, its rounds kept", lying != null && lying.stack.charges == rounds && c.loadout.carried().stream().noneMatch(s -> s.origin == serial));
        t.need("an owned gun leaves a last-known marker", c.loadout.dropped.containsKey(serial));
        var locker = c.loadout.gunstoreLocker();
        int back = c.loadout.reclaim(locker);
        boolean inLocker = locker.contents.stacks().stream().anyMatch(s -> s.origin == serial);
        t.need("opening the registered locker reclaims it: in the locker, gone from the street, the marker cleared", back == 1 && inLocker && !lying.exists() && !c.loadout.dropped.containsKey(serial));
        t.need("nothing was duplicated", g.objects.all().stream().noneMatch(o -> o instanceof rpg.objects.GroundItem gi && gi.exists() && gi.stack.origin == serial));
        g.ui.console.core.set("ai_disabled", "0");
    }
    /**
     * Loot screens (gamefixes): each kind of container has its own look - a body, a crate, a shelf, a cash drawer - and
     * while one is open KLASP is suspended (no prompts, no direct actions), coming back once it closes.
     */
    static void lootScreens() {
        t.section("005 Loot screens");
        g.ui.console.core.set("ai_disabled", "1");
        Npc who = null; for (Npc n : g.npcs) if (n.alive && !n.watch() && n.distTo(g.player) < 60) { who = n; break; }
        String[][] kinds = {{"crate", "Wooden crate"}, {"shelf", "Storage shelf"}, {"register", "Cash register"}};
        for (String[] k : kinds) {
            var box = g.objects.add(new rpg.objects.Container(g.state.newEntityId(), k[0], k[1], "chest", g.player.x + 1, g.player.y, g.player.z, 12, 0));
            box.contents.add(new rpg.item.ItemStack(CityItems.CHIPS, 2));
            g.state.mint(CityItems.CHIPS, 2);
            g.ui.openContainer(box); t.frames(20);
            t.need(k[1] + ": shown as " + k[0], g.ui.win == rpg.ui.Hud.Win.CONTAINER && rpg.ui.Hud.lookOf(box).equals(k[0].toUpperCase()));
            t.need(k[1] + ": KLASP suspended while it is open", c.klasp.directActions.isEmpty() && c.klasp.armedActions.isEmpty() && !c.klasp.targeting);
            t.shot("005-loot-" + k[0]);
            g.ui.closeAll(); t.frames(10);
        }
        if (who != null) {
            g.ui.console.core.set("ai_disabled", "0");
            g.combat.bleedOut(who, c.me); t.frames(60);
            rpg.objects.Corpse body = null;
            for (var o : g.objects.all()) if (o instanceof rpg.objects.Corpse cp && cp.body == who.id) body = cp;
            t.need("a body to search", body != null);
            if (body != null) {
                g.ui.console.core.set("ai_disabled", "1");
                g.teleport(g.player, body.x + 1.2f, g.player.y, body.z); g.controller.snapTo((float) Math.atan2(1.2f, 0)); t.frames(5);
                t.frames(16);
                t.shot("005-loot-prompt");
                g.ui.openContainer(body); t.frames(20);
                t.need("the body stays open while searched", g.ui.win == rpg.ui.Hud.Win.CONTAINER);
                t.need("a body is shown as one", rpg.ui.Hud.lookOf(body).equals("BODY"));
                t.shot("005-loot-body");
                g.ui.closeAll(); t.frames(10);
            }
        }
        g.ui.console.core.set("ai_disabled", "0");
    }
    /**
     * Broken things' collision (gamefixes: destroyed models still collided as if whole): a crate with a side staved in
     * collides only with what is left of it, not its whole box; a piece of furniture wrecked leaves no cells behind, and
     * mended has them all back.
     */
    static void wreckCollision() {
        t.section("005 Broken things' collision");
        float[] at = clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 2, 2);
        var crate = g.breakables.place(new rpg.objects.Breakable(g.state.newEntityId(), rpg.objects.Breakable.Form.CRATE, at[0], rpg.world.Ground.at(at[0], at[1]) + rpg.objects.Breakable.Form.CRATE.hy() + 0.02f, at[1], 0, 0));
        t.frames(30);
        var F = rpg.objects.Breakable.Form.CRATE;
        float hx0 = rpg.objects.Breakables.half(crate)[0];
        t.need("whole, the crate's body is its whole box", crate.fit == null && Math.abs(hx0 - F.hx()) < 1e-4f);
        // its +x side staved in, a blow at a time across the face
        for (int i = 0; i < 200 && !crate.broken && (crate.fit == null || crate.fit[3] == F.sx - 1); i++) {
            int n = (F.sy + 1) / 2, vy = Math.min(F.sy - 1, (i % n) * 2), vz = Math.min(F.sz - 1, ((i / n) % ((F.sz + 1) / 2)) * 2);
            g.breakables.strike(crate, F.sx - 1, vy, vz, 3.5f, -1, 0, 0, rpg.item.ItemDef.DamageType.BLUNT, 0, null);
            if (i % 8 == 0) t.frames(1);
        }
        t.frames(10);
        float[] h = rpg.objects.Breakables.half(crate);
        System.out.printf("    (scenario) crate %.0f%% left, broken %s, body half-width %.2f of %.2f m%n", crate.integrity() * 100, crate.broken, h[0], F.hx());
        t.need("a side staved in, it stands", !crate.broken);
        t.need("and its body is only what is left of it", h[0] < F.hx() - 0.01f);
        var r = g.lastRigids.body(crate.body);
        t.need("its body is where what is left of it is", r != null && Math.abs(r.y - crate.y - rpg.objects.Breakables.offset(crate)[1]) < 0.3f);
        float cy = crate.y;
        g.reviewCam = new float[]{crate.x + 2.2f, cy + 1.1f, crate.z + 1.6f, crate.x, cy, crate.z}; t.frames(3);
        t.shot("005-crate-staved");
        g.reviewCam = null;
        g.breakables.breakApart(crate, crate.x, crate.y, crate.z, 1, 0, 0, 1, null);
        // furniture wrecked: its cells go; mended: they are back
        var W = g.wreckage;
        rpg.objects.Furniture f = null;
        for (var fu : g.objects.furniture) if (fu.exists() && rpg.objects.Wreckage.breakable(fu.kind) && fu.kind.block != rpg.world.Blocks.AIR && !W.damaged(fu)) { f = fu; break; }
        t.need("a piece of furniture to wreck", f != null);
        if (f == null) return;
        int cells = (f.x1 - f.x0 + 1) * (f.z1 - f.z0 + 1) * f.h;
        for (int i = 0; i < 400 && !(W.damaged(f) && W.states.get(f.id).wrecked); i++)
            W.strike(f, -1, f.x0 + 0.5f, f.floor + 0.2f + (i % (f.h * 5)) * 0.2f, f.z0 + 0.5f, 10, 1, 0, 0, rpg.item.ItemDef.DamageType.BLUNT, null);
        t.frames(3);
        int standing = 0;
        for (int cx = f.x0; cx <= f.x1; cx++) for (int cz = f.z0; cz <= f.z1; cz++) for (int y = 0; y < f.h; y++) if (W.cellStands(f, cx, y, cz)) standing++;
        t.need("wrecked, the " + f.kind.title + " leaves no cells behind", W.states.get(f.id).wrecked && standing == 0);
        W.restore(f); t.frames(3);
        int back = 0;
        for (int cx = f.x0; cx <= f.x1; cx++) for (int cz = f.z0; cz <= f.z1; cz++) for (int y = 0; y < f.h; y++) if (W.cellStands(f, cx, y, cz)) back++;
        t.need("mended, every cell is solid again", back == cells);
    }
    /**
     * The Family's founding roster: ten residents - one Boss, an Underboss, two Capos, three Soldiers and
     * three Associates - every one a real resident at a real post; the social club holds a public room, a private
     * meeting room, an office and a storeroom; the Family's records name no one in their logic.
     */
    static void mafiaRoster() {
        t.section("005 The Family's founding roster");
        var org = c.roles.orgs.get("mafia");
        t.need("the Family has its records", org != null);
        if (org == null) return;
        java.util.Set<Long> all = new java.util.LinkedHashSet<>(org.members); all.add(org.leader);
        int[] byRank = new int[5];
        for (long id : all) if (c.roles.has(id, dark.role.Roles.Role.MAFIA)) {
            String rk = c.roles.rankName(id, dark.role.Roles.Role.MAFIA);
            int i = java.util.List.of(c.roles.ranks(dark.role.Roles.Role.MAFIA)).indexOf(rk);
            if (i >= 0) byRank[i]++;
        }
        System.out.printf("    (scenario) %d members: associates %d, soldiers %d, capos %d, underboss %d, boss %d%n", all.size(), byRank[0], byRank[1], byRank[2], byRank[3], byRank[4]);
        int joined = Math.toIntExact(c.factionOps.recruits);
        t.need("ten founders plus "+joined+" recorded recruits", all.size() == 10 + joined);
        t.need("one Boss, one Underboss, two Capos, three Soldiers, three founding Associates plus recruits", java.util.Arrays.equals(byRank, new int[]{3 + joined, 3, 2, 1, 1}));
        t.need("the Boss leads it from the social club", g.actor(org.leader) instanceof Npc b && b.routine != null && b.routine.postPlace.equals("clubhouse") && b.routine.postPoint.equals("boss"));
        var club = DevCity.place("clubhouse");
        boolean rooms = true;
        for (String pt : new String[]{"bar", "card", "meeting", "office", "boss", "storage"}) {
            float[] at = club.point(pt);
            int x = (int) Math.floor(at[0]), z = (int) Math.floor(at[2]);
            boolean open = !g.vox.solid(x, DevCity.FLOOR, z) && !g.vox.solid(x, DevCity.FLOOR + 1, z);
            if (!open) { rooms = false; System.out.println("    (scenario) blocked: " + pt); }
        }
        t.need("its rooms (bar, card table, meeting room, office, storeroom) are open to stand in", rooms);
        boolean posted = true;
        for (long id : all) if (g.actor(id) instanceof Npc n) {
            if (n.routine == null) { posted = false; continue; }
            int x = (int) Math.floor(n.routine.postX), z = (int) Math.floor(n.routine.postZ);
            if (g.vox.solid(x, DevCity.FLOOR, z)) { posted = false; System.out.println("    (scenario) post blocked: " + n.name); }
        }
        t.need("every member has a post they can stand at", posted);
        // each walks to their post from the club's door (the navigation reaches every room)
        boolean reached = true;
        float[] door = club.point("door");
        java.util.Set<Long> cells = new java.util.HashSet<>();
        for (int[] cl : g.vox.navigation.reach(door[0], DevCity.FLOOR, door[2], 20000)) cells.add((long) cl[0] << 32 | cl[2]);
        for (long id : all) if (g.actor(id) instanceof Npc n && n.routine.postPlace.equals("clubhouse")) {
            long k = (long) (int) Math.floor(n.routine.postX) << 32 | (int) Math.floor(n.routine.postZ);
            if (!cells.contains(k)) { reached = false; System.out.println("    (scenario) no way to " + n.routine.postPoint); }
        }
        t.need("every room of the club is reachable from its door", reached);
        CityChecks.daytime();
        for (long id : all) if (g.actor(id) instanceof Npc n && n.routine.postPlace.equals("clubhouse")) g.teleport(n, n.routine.postX, n.routine.postY, n.routine.postZ);
        t.frames(30);
        CityChecks.look("clubhouse", "door", "card"); t.shot("005-club-room");
        CityChecks.look("clubhouse", "bar", "meeting"); t.shot("005-club-meeting");
    }
    /**
     * The ambient population: the streets fill to the hour's target - at most two arrivals an evaluation,
     * never where the player sees or hears, split 18 : 9 : 3 - with no faction personnel among them and the residents
     * untouched; a visitor drawn into something is pinned and leaves the quota; by night the crowd thins out of sight;
     * the records keep across a save.
     */
    static void population() {
        t.section("005 The ambient population");
        var P = c.population;
        System.out.println("    "+P.report());
        t.need("every NPC slot has a living person or a recorded casualty", P.living()+P.vacancies()==500 && P.capacity==500
                && g.npcs.stream().map(n -> n.id).distinct().count()==500);
        long census = P.visitors.size();
        int residents = 0; for (Npc n : g.npcs) if (n.routine != null && n.routine.visitor == null) residents++;
        CityChecks.daytime();
        // Keep optional departures out of view while checking the settled mix.
        // The exact target is achievable only when presentation is unreserved.
        float priorX = g.player.x, priorY = g.player.y, priorZ = g.player.z, priorYaw = g.controller.camYaw;
        var map = rpg.world.WorldMap.active();
        float bx = map.sizeX - 4.5f, bz = map.sizeZ - 4.5f;
        t.at(bx, rpg.world.Ground.at(bx, bz), bz, (float) Math.PI);
        t.need("the map gives pedestrian zones", P.zones().size() >= 5);
        int target = P.target();
        t.need("by day the target is " + dark.ai.Population.DAY_TARGET + " (or what the zones hold)", target == Math.min(dark.ai.Population.DAY_TARGET, P.zones().stream().mapToInt(z -> z.capacity()).sum()));
        t.need("the mix at the normal target is 18 locals, 9 tourists, 3 vagrants", java.util.Arrays.equals(P.mix(30), new int[]{18, 9, 3}));
        boolean paced = true, hidden = true;
        int before = sum(P.present());
        for (int i = 0; i < 60; i++) {
            int a0 = P.admitted;
            P.evaluate();
            if (P.admitted - a0 > dark.ai.Population.PER_EVALUATION) paced = false;
            for (var v : P.visitors.values()) if (v.active && v.arrived == g.state.minutes && g.actor(v.id) instanceof Npc n && P.seen(n.x, n.y, n.z)) hidden = false;
            t.frames(2);
        }
        int[] now = P.present();
        System.out.printf("    (scenario) %d zones, target %d; present: locals %d, tourists %d, vagrants %d; deferrals %s%n", P.zones().size(), target, now[0], now[1], now[2], P.deferrals);
        if (sum(now) < target) {
            java.util.Map<String, Integer> why = new java.util.TreeMap<>();
            for (var v : P.visitors.values()) if (v.pinned && g.actor(v.id) instanceof Npc n) why.merge(String.valueOf(P.involvement(n)) + (P.seen(n.x, n.y, n.z) ? " (seen)" : ""), 1, Integer::sum);
            int idle = 0; for (var v : P.visitors.values()) if (!v.active && !v.pinned && !v.archived) idle++;
            System.out.println("      (diag) pinned by reason " + why + "; idle pool " + idle + " of " + P.visitors.size());
        }
        t.need("they arrive, no more than " + dark.ai.Population.PER_EVALUATION + " at a time", (sum(now) > before || before >= target) && paced);
        t.need("filled to the hour's target", sum(now) == target);
        int[] want = P.mix(target);
        t.need("in the hour's mix", java.util.Arrays.equals(now, want));
        t.need("nobody appears in view or within earshot", hidden);
        boolean civilians = true;
        for (var v : P.visitors.values()) if (g.actor(v.id) instanceof Npc n && (c.roles.org(n.id) != null || n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER)) civilians = false;
        t.need("no faction personnel among them", civilians);
        int residentsNow = 0; for (Npc n : g.npcs) if (n.routine != null && n.routine.visitor == null) residentsNow++;
        t.need("the residents are all still here (visitors are added, never instead)", residentsNow == residents);
        // they go about the town: a few frames on, some are on their way or at their zone
        t.frames(240);
        int busy = 0; for (var v : P.visitors.values()) if (v.active && g.actor(v.id) instanceof Npc n && n.routine != null && !n.routine.doing.isEmpty()) busy++;
        t.need("they go about their visit", busy > 0);
        // drawn into something: the player gets to know one, and they are pinned
        dark.ai.Population.Visitor pick = null;
        for (var v : P.visitors.values()) if (v.active && !v.pinned) { pick = v; break; }
        c.relations.nudge(pick.id, c.me, 0.4f, "test: a conversation");
        P.evaluate();
        t.need("a visitor the player has dealings with is pinned as a resident", pick.pinned && g.actor(pick.id) != null);
        long activeVisitors = P.visitors.values().stream().filter(v -> v.active).count();
        long activePinned = P.visitors.values().stream().filter(v -> v.active && v.pinned).count();
        t.need("involved visitors leave the ambient quota", sum(P.present()) + activePinned == activeVisitors && sum(P.present()) <= target);
        // the evening: the crowd thins, out of sight
        g.advanceTime(((22 - g.state.hourOfDay()) + 24) % 24 * 60, "the test waits for the evening");
        g.reviewCam = null;
        int d0 = P.departed;
        for (int i = 0; i < 40; i++) { P.evaluate(); t.frames(2); }
        int night = sum(P.present());
        System.out.printf("    (scenario) by night: %d present, %d departed; pinned %s%n", night, P.departed - d0, pick.pinned);
        t.need("by night they thin to the night's target", night == P.target() && P.target() == Math.min(dark.ai.Population.NIGHT_TARGET, P.zones().stream().mapToInt(z -> z.capacity()).sum()));
        t.need("the promoted visitor stays", g.actor(pick.id) != null);
        t.need("offstage residents retain their identity and money", P.visitors.values().stream().anyMatch(v ->
                !v.active && !v.archived && v.arrived > 0 && g.actor(v.id) instanceof Npc n && !n.loaded
                && c.ledger.balance(dark.econ.Money.pocket(v.id)) >= 0));
        t.need("the street rotation never allocates new identities", P.visitors.size() == census && P.living()+P.vacancies()==P.capacity);
        // the records across a save
        var saved = P.save();
        int active = sum(P.present()), records = P.visitors.size();
        P.load(saved);
        P.repopulate(new dark.ai.Whereabouts(g, c));   // the streets are filled after a load, not by it
        boolean same = P.visitors.size() == records && sum(P.present()) == active
                && P.visitors.values().stream().filter(v -> v.active).allMatch(v -> g.actor(v.id) instanceof Npc n && n.name.equals(v.name));
        t.frames(5);
        t.need("a reload keeps every record and the same people present", same);
        t.at(priorX, priorY, priorZ, priorYaw);
        t.shot("005-population");
    }
    static int sum(int[] a) { int s = 0; for (int x : a) s += x; return s; }
    /**
     * Walks per kind of person (gamefixes, locomotion sets): each style walked by the same body past a side camera,
     * shot on threes once the stride has settled - the carriage differs (lean, head, swing, sway) on the same feet.
     */
    static void gaitStyles() {
        t.section("005 Walks per kind of person");
        g.ui.console.core.set("ai_disabled", "1");
        float[] at = clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 2, 14);
        String only = System.getenv("GAIT_ONLY");
        boolean moved = true;
        for (var style : rpg.actor.Gait.Style.values()) {
            if (only != null && !only.contains(style.name())) continue;
            g.player.gaitStyle = style;
            g.player.running = false; g.player.sprinting = false;
            t.at(at[0] + 1, DevCity.FLOOR, at[1] + 0.5f, (float) Math.PI);   // facing +z
            t.frames(20);
            float z0 = g.player.z;
            for (int i = 0; i < 70; i++) {
                g.controller.in.forward = 1; g.controller.in.sprint = false;
                var p = g.player;
                g.reviewCam = new float[]{p.x + 3.3f, p.y + 1.25f, p.z + 3.0f, p.x, p.y + 0.85f, p.z};
                t.frames(1);
                if (i >= 40 && (i - 40) % 3 == 0 && i < 52) t.shot("005-gait-" + style.name().toLowerCase() + "-" + (i - 40) / 3);
            }
            g.controller.in.forward = 0;
            if (g.player.z - z0 < 1.5f) moved = false;
            t.frames(10);
        }
        g.reviewCam = null;
        g.player.gaitStyle = rpg.actor.Gait.Style.CIVILIAN;
        t.need("each style walks the same feet forward", moved);
        // the town's people carry the style of their work
        Npc swat = c.law == null ? null : g.actor(dark.ai.Residents.IDS.getOrDefault("tactical1", 0L)) instanceof Npc n ? n : null;
        Npc boss = g.actor(dark.ai.Residents.IDS.getOrDefault("mafiaBoss", 0L)) instanceof Npc n2 ? n2 : null;
        Npc clerk = g.actor(dark.ai.Residents.IDS.getOrDefault("employee", 0L)) instanceof Npc n3 ? n3 : null;
        Npc cop = g.actor(dark.ai.Residents.IDS.getOrDefault("officer", 0L)) instanceof Npc n4 ? n4 : null;
        t.need("the tactical team walks as SWAT, officers as police, the Family with a swagger, clerks brisk",
                swat != null && swat.gaitStyle == rpg.actor.Gait.Style.SWAT && cop != null && cop.gaitStyle == rpg.actor.Gait.Style.POLICE
                && boss != null && boss.gaitStyle == rpg.actor.Gait.Style.MAFIA && clerk != null && clerk.gaitStyle == rpg.actor.Gait.Style.CLERK);
        g.ui.console.core.set("ai_disabled", "0");
    }

    /**
     * Idle stances per kind of person (gamefixes: five contextual variations per NPC type): each kind has five of its
     * own over time, officers keep a hand near the belt and the radio, the cold sends civilian hands to pockets and mouth.
     */
    static void idleStances() {
        t.section("005 Idle stances per kind of person");
        var rig = new rpg.render.Rig();
        boolean five = true, police = true, cold = false;
        StringBuilder sb = new StringBuilder();
        for (var style : rpg.actor.Gait.Style.values()) {
            Npc probe = new Npc(9000 + style.ordinal(), "probe", Npc.Role.CITIZEN, "", 0, 0);
            probe.gaitStyle = style;
            java.util.Set<Integer> seen = new java.util.TreeSet<>();
            for (int k = 0; k < 60; k++) seen.add(rig.stance(probe, k * 23.0 + 1));
            sb.append(style).append(seen).append(' ');
            if (seen.size() < 5) five = false;
            if (style == rpg.actor.Gait.Style.POLICE && (!seen.contains(6) || !seen.contains(3))) police = false;
        }
        rig.chill = 1;
        Npc probe = new Npc(9100, "probe", Npc.Role.CITIZEN, "", 0, 0);
        for (int k = 0; k < 20; k++) { int s = rig.stance(probe, k * 23.0 + 1); if (s == 8) cold = true; }
        System.out.println("    (stances) " + sb);
        t.need("every kind of person has at least five idle stances of its own", five);
        t.need("officers rest a hand on the belt and speak into the radio", police);
        t.need("in the freezing cold, people blow into their hands", cold);
        // seen: one of each kind standing about in a row
        g.ui.console.core.set("ai_disabled", "1");
        float[] at = clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 12, 9);
        java.util.List<Npc> row = new java.util.ArrayList<>();
        var kinds = new dark.ai.People.Kind[]{dark.ai.People.Kind.POLICE, dark.ai.People.Kind.SWAT, dark.ai.People.Kind.CIVILIAN, dark.ai.People.Kind.TOURIST, dark.ai.People.Kind.VAGRANT, dark.ai.People.Kind.MUGGER, dark.ai.People.Kind.MAFIA, dark.ai.People.Kind.DEMONIOS, dark.ai.People.Kind.KINFOLK};
        for (int i = 0; i < kinds.length; i++) { Npc n = dark.ai.People.make(g, kinds[i], at[0] + (kinds.length - 1 - i) * 1.6f, at[1], 0); n.yaw = 0; row.add(n); }
        t.at(at[0] + 4, DevCity.FLOOR, at[1] - 14, 0);
        for (int f = 0; f < 3; f++) {
            for (int i = 0; i < 60 * 4; i++) { for (Npc n : row) { n.yaw = 0; n.wantYaw = 0; } t.frames(1); }
            g.reviewCam = new float[]{at[0] + 4, DevCity.FLOOR + 1.5f, at[1] - 6.5f, at[0] + 4, DevCity.FLOOR + 1.0f, at[1]};
            t.frames(1);
            t.shot("005-idle-stances-" + f);
            g.time += 23;
        }
        g.reviewCam = null;
        for (Npc n : row) g.ai.discard(n);
        g.ui.console.core.set("ai_disabled", "0");
    }
}
