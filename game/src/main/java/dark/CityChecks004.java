package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.ai.Residents;
import dark.item.CityItems;
import java.util.ArrayList;
import java.util.List;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.objects.Door;

/**
 * Alpha 0.0.0.4's acceptance checks: doors and sight, holstering and the hotbar, reloads, KLASP, cover, the police's
 * arms and reactions, the map's heat, gore, foliage, NPC activity and the shop screens. Same session and rules as
 * CityChecks: actions go through the game's own systems; where a check sets up a scenario it says so.
 */
final class CityChecks004 {
    private CityChecks004() {}

    static void all() {
        // each section starts from a clean scenario: the sections before these (a pursuit, a gang fight) leave the player
        // wanted, hurt or dead, which is not what these checks are about
        fresh(); doors();
        fresh(); holster();
        fresh(); reloads();
        fresh(); hotbar();
        promptTransitions();
        fresh(); klasp();
        fresh(); klaspGlass();
        fresh(); security();
        fresh(); coverInput();
        fresh(); cover();
        fresh(); police();
        emergencyCalls();
        sceneControl();
        fresh(); gore();
        fresh(); shelves();
        fresh(); spots();
        fresh(); audio();
        fresh(); melee();
        fresh(); weatherResponse();
        fresh(); life();
        fresh(); uniforms();
        fresh(); counters();
    }

    static void baseReview() {
        fresh();
        var place=dark.world.DevCity.place("military");
        float[] at=place.point("door");
        t.at(at[0]-4,CF,at[2],-(float)Math.PI/2);
        t.run(2); t.shot("base-gate");
        t.at(at[0]+12,CF,at[2],0);
        t.run(1); t.shot("base-yard");
        int present=0;
        for (Npc n:g.npcs) if (n.loaded && n.routine!=null && n.routine.key.startsWith("military:") && !n.watch()) present++;
        t.need("all 50 service posts present without police authority ("+present+")",present==50);
    }

    static void donuts() {
        fresh();
        var donut=CityItems.DONUT;
        int sworn=0, supplied=0;
        for (var entry:Residents.IDS.entrySet()) if (dark.ai.PoliceArms.sworn(entry.getKey())) {
            sworn++;
            if (npc(entry.getKey()).inv.count(donut)==2) supplied++;
        }
        t.need("each sworn officer starts with two donuts ("+supplied+"/"+sworn+")",sworn>0 && supplied==sworn);
        var shop=c.stores.get("store");
        var diner=c.stores.get("diner");
        var officer=npc("officer");
        t.need("both counters offer a two-dollar donut",shop.line("donut").price==2 && diner.line("donut").price==2);
        t.need("discount applies to diner coffee and meals only for officers",
                c.stores.quote(diner,officer.id,diner.line("coffee"),1)==4 &&
                c.stores.quote(diner,officer.id,diner.line("burger"),1)==10 &&
                c.stores.quote(diner,c.me,diner.line("coffee"),1)==5 &&
                c.stores.quote(shop,officer.id,shop.line("coffee"),1)==5);
        long cash=c.money.pocketOf(officer.id), sales=diner.revenue;
        t.need("officer pricing reaches the ledger and receipts",c.stores.npcBuy(diner,officer.id,"coffee",1)==null
                && c.money.pocketOf(officer.id)==cash-4 && diner.revenue==sales+4 && c.ledger.reconcile()==null);
        officer.hunger=0.7f; officer.hp=officer.maxHp()-2;
        officer.nextThink=0;
        t.run(3);

        t.need("snacking consumes one donut and restores health and hunger",officer.inv.count(donut)==1 &&
                Math.abs(officer.hunger-0.52f)<0.02f && officer.hp>=officer.maxHp()-1);
        var screen=new dark.ui.CounterScreen(g,"diner");
        g.ui.openScreen(screen); screen.selected="donut";
        t.frames(16); t.shot("donut-diner"); g.ui.closeAll();
    }

    static void medicalResponse() {
        fresh();
        var ph=c.phone;
        var service=dark.phone.Emergency.Service.EMS;
        var site=dark.world.DevCity.place("court").point("hangout");
        float x=site[0],z=site[2];
        t.at(x,CF,z,0);
        Object beforeLines=ph.save().get("emergency");
        ph.dialEmergency(service,line -> {});
        ph.decline();
        t.run(2);
        t.need("canceling before connection never sends a unit", ph.emergency.active(service)==null);
        var medic=npc("medic");
        var patient=npc("theo");
        g.teleport(medic,x,CF,z-5); g.teleport(patient,x+1,CF,z);
        t.frames(3);
        g.combat.bleedOutNow(patient);
        int kits=c.stores.get("clinic").stock("trauma_kit");
        ph.dialEmergency(service,line -> {});
        g.teleport(g.player,x+4,CF,z+4);
        t.run(2);
        t.need("EMS accepts a call near a downed resident",ph.emergency.active(service)!=null);
        ph.decline();
        t.run(9);
        System.out.printf("    EMS patient alive=%b downed=%b distance=%.2f kits=%d->%d duty=%s goal=%s%n",
                patient.alive,c.recovery.isDowned(patient),medic.distTo(patient),kits,c.stores.get("clinic").stock("trauma_kit"),
                medic.duty==null ? "none" : medic.duty.why,medic.goal);
        t.need("EMS treats the patient at the scene using one clinic kit",patient.alive && !c.recovery.isDowned(patient)
                && c.stores.get("clinic").stock("trauma_kit")==kits-1);
        t.need("a successful response does not advance the quiet-call dialogue", ph.emergency.active(service)==null
                && java.util.Objects.equals(beforeLines,ph.save().get("emergency")));
    }

    static void emergencyCalls() {
        fresh();
        var ph=c.phone;
        ph.decline();
        g.ui.closeAll();
        var site=dark.world.DevCity.place("court").point("hangout");
        float x=site[0], z=site[2];
        t.at(x,CF,z,0);
        for (var service:dark.phone.Emergency.Service.values()) {
            var unit=npc(service==dark.phone.Emergency.Service.POLICE ? "officer2" : "medic");
            if (service==dark.phone.Emergency.Service.POLICE) {
                for (String key:c.enforcement.rosters.get("patrol")) {
                    var patrol=npc(key);
                    if (patrol.alive && !c.enforcement.busy(patrol.id) && !g.law.inCustody(patrol)) { unit=patrol; break; }
                }
            }
            g.teleport(unit,x,CF,z-5);
            unit.vx=unit.vz=0;
            unit.duty=null; unit.hunt=null;
            g.teleport(g.player,x,CF,z);
            g.player.cs.lastHurt=-99;
            t.frames(8);
            c.services.phone();
            t.frames(75);
            if (!(g.ui.screen instanceof dark.ui.PhoneScreen screen)) { t.need("open emergency contacts",false); return; }
            screen.openApp("contacts");
            t.frames(14);
            t.shot("emergency-contacts-"+service);
            screen.nav(0,0,true,false);
            screen.nav(0,service.ordinal(),false,false);
            t.frames(16);
            t.shot("emergency-"+service);
            screen.nav(0,0,true,false);
            g.teleport(g.player,x+5,CF,z+4);
            t.run(2); t.frames(32);
            var call=ph.emergency.active(service);
            t.need(service+" receives the dial location even if the caller moves", call!=null && Math.hypot(call.x()-x,call.z()-z)<0.5);
            t.shot("emergency-connected-"+service);
            ph.decline(); g.ui.closeAll();
            t.need("closing the phone releases its dialog and screen", g.ui.screen==null && c.services.sink==null);
            if (call==null) continue;
            var responder=(Npc)g.actor(call.unit());
            var data=ph.save(); ph.load(data);
            t.need("dispatch survives hanging up and reload", ph.emergency.active(service)!=null && responder.duty!=null && responder.duty.incident==call.id());
            t.run(6);
            if (Math.hypot(responder.x-x,responder.z-z)>=2.5) System.out.printf("      (diag) %s goal %s why %s duty %s ragdoll %d loaded %b asleep %b seat %d downed %b carried %b at (%.1f, %.1f) target (%.1f, %.1f) speed %.2f%n", responder.name, responder.goal, responder.goalReason, responder.duty==null?"none":responder.duty.kind+"/"+responder.duty.why, responder.ragdoll, responder.loaded, responder.asleep(), responder.seatFurniture, c.recovery.isDowned(responder), g.carrying!=null && g.carrying.busy(responder), responder.x, responder.z, x, z, Math.hypot(responder.vx,responder.vz));
            t.need(service+" reaches the call location ("+responder.name+", "+responder.lastOutcome+")",Math.hypot(responder.x-x,responder.z-z)<2.5);
            for (int i=0; i<150 && ph.emergency.active(service)!=null; i++) t.frames(6);
            t.need(service+" closes a quiet call in person ("+responder.speech+")", responder.speech!=null &&
                    (responder.speech.contains("prank call") || responder.speech.contains("I tried")));
            t.shot("emergency-closed-"+service);
            t.need("a quiet call closes without inventing a case",ph.emergency.active(service)==null && !c.enforcement.activelyPursued());
        }
    }

    static void sceneControl() {
        fresh(); relax();
        float[] point = dark.world.DevCity.place("court").point("hangout");
        float x = (int)point[0]+0.5f, z = (int)point[2]+0.5f;
        t.at(x, CF, z+3, 0);
        Npc officer = npc("officer"), passer = npc("grace");
        g.teleport(officer, x, CF, z);
        g.teleport(passer, x+1, CF, z+2);
        CityChecks008.place(officer,x,z);
        CityChecks008.place(passer,x+1,z+2);
        passer.vx=passer.vz=officer.vx=officer.vz=0;
        passer.legs=null;
        officer.legs=null;
        officer.goal=rpg.ai.Brain.Goal.IDLE;
        officer.nextThink=g.time+1;
        passer.goal=rpg.ai.Brain.Goal.IDLE;
        passer.nextThink=g.time+1;
        officer.aware.remove(passer.id);
        boolean rear=true;
        for (Npc observer:java.util.List.of(officer,passer)) {
            float yaw=observer.yaw;
            observer.aware.remove(g.player.id);
            for (int turn=0;turn<100;turn++) {
                observer.yaw=(float)Math.atan2(observer.x-g.player.x,observer.z-g.player.z);
                rear &= g.ai.canSee(observer,g.player);
                observer.yaw+=(float)Math.PI;
                rear &= !g.ai.canSee(observer,g.player);
            }
            observer.yaw=yaw;
        }
        t.need("patrol and civilian vision follow 200 immediate turns at close range",rear);
        officer.yaw = officer.wantYaw = (float)Math.PI;
        var e = c.enforcement;
        var in = e.incident(e.newIncidentId("VANDALISM", 0), "VANDALISM", null, x, z);
        e.anonymous(in.id, "court");
        in.tasks.get(0).officer = officer.id;
        var scene = e.perimeters.stream().filter(pm -> pm.incident == in.id && pm.type.equals("SCENE")).findFirst().orElseThrow();
        // Allow a full crowd scan and a retry after a missed visual sample.
        t.run(1);
        for (int i=0; i<24 && passer.duty==null; i++) t.frames(6);
        t.need("an investigator physically staffs the reported scene", scene.units.contains(officer.id));
        t.need("a bystander receives a destination beyond the perimeter ("+passer.goal+", "+passer.lastOutcome+", visible="+g.ai.canSee(officer,passer)+", duty="+(passer.duty==null?"none":passer.duty.kind)+")", passer.duty != null
                && passer.duty.kind == rpg.ai.Duty.Kind.MOVE_ASIDE && Math.hypot(passer.duty.x-x,passer.duty.z-z)>scene.r);
        t.need("the first warning carries no charge", scene.warnings==1 && !scene.charged);
        t.shot("scene-01-warning");
        t.at(x, CF, z+10, 0);
        t.run(1);
        t.need("leaving resets the warning sequence", scene.warnings==0);
        t.at(x, CF, z+3, 0);
        // After the player steps away the investigator scans the area until they see the return.
        for (int i=0; i<100 && scene.warnings==0; i++) t.frames(6);
        double first = g.time;
        t.need("returning starts again with warning one", scene.warnings==1);
        for (int i=0; i<130 && scene.warnings<3; i++) t.frames(6);
        t.need("three warnings allow time to comply", scene.warnings==3 && !scene.charged && g.time-first>=9.9);
        t.shot("scene-02-cleared");
        t.need("the bystander walks out of the scene", Math.hypot(passer.x-x,passer.z-z)>scene.r);
        t.run(4);
        t.need("the final warning includes a grace period", !scene.charged);
        t.run(2);
        t.need("continued obstruction produces its own witnessed incident", scene.charged &&
                e.incidents.values().stream().anyMatch(other -> other.id != in.id && other.kind.equals("OBSTRUCTION")
                        && other.links.containsKey(c.me)) && !in.links.containsKey(c.me));
        in.pursuit=dark.law.Enforcement.Pursuit.RESOLVED;
        for (var pm:e.perimeters) {
            var record=e.incidents.get(pm.incident);
            if (record==in || record!=null && record.kind.equals("OBSTRUCTION")) pm.status="CLEARED";
        }
        officer.duty=null;
        fresh();
    }

    /**
     * A clean scenario: the player alive and well (a death in progress is seen through to the respawn, as a player would),
     * no open case against them, nobody fighting them, the gun holstered, at the plaza in daylight.
     */
    static void fresh() {
        // Release held inputs left by the previous scenario before spawning a new participant.
        var input=g.controller.in;
        input.clearEdges();
        input.forward=input.strafe=0;
        input.sprint=input.sneak=input.jumpHeld=input.guardHeld=input.mainDown=input.offDown=input.interactHeld=false;
        c.cover.cancel("scenario reset");
        c.klasp.aimHeld=false;
        if (g.death.active) { for (int i = 0; i < 60 * 8 && !g.death.choosing(); i++) t.frames(1); g.death.proceed(); t.frames(20); }
        if (!g.player.alive) { var p = g.player; p.alive = true; p.diedAt = -1; p.restore(); p.cs.cancel(); p.cs.lastAttacker = 0; if (g.gore != null) g.gore.healed(p); }
        // these sections start a free resident: a sentence or an escape left over from the jail sections is ended the
        // way the game ends one (released: the custody record closed, the player at the station's door)
        c.standoff.reset("scenario reset");
        // Chris: and the copper gets off his back. He'd start the next one face down with somebody still cuffing him
        c.arrests.reset(); { var p = g.player; p.proneTilt = 0; p.restraintBlend = 0; p.restraintStyle = 0; p.cs.staggered = 0; if (p.ragdoll != 0) g.reactions.cancel(p); }
        if (c.law.state != dark.law.CityLaw.State.FREE) c.law.release();
        for (var cs : c.law.casesAgainst(c.me)) cs.status = "CLOSED";
        g.player.hp = g.player.maxHp();
        c.enforcement.pardon(c.me, "scenario reset");
        // and the town forgets what the last section's checks did: the witnesses' accounts (which would otherwise be
        // reported on and re-open the case), the tip-offs, the grudges, the eye kept on the player
        for (Npc n : g.npcs) {
            // (whoever the last section's checks struck has the blow behind them: an officer seeing them would otherwise
            // step in for a fight that ended a section ago)
            if (n.cs.lastAttacker == g.player.id) { n.cs.lastAttacker = 0; n.cs.lastHurt = -99; }
            for (var m : n.memories) if (m.crime() && m.subject == g.player.id) m.settled = true;
            // (killings seen are what make a resident run from the player: the last section's are forgotten with the rest)
            n.memories.removeIf(m -> m.kind.equals("MURDER") && m.subject == g.player.id);
            if (n.fearOf == g.player.id) { n.fearOf = 0; if (n.goal == rpg.ai.Brain.Goal.FLEE || n.goal == rpg.ai.Brain.Goal.HIDE) { n.goal = rpg.ai.Brain.Goal.IDLE; n.nextThink = 0; } }
            n.tip = null; n.hostileToPlayer = false;
            // (an investigation of the last section's shooting, still being walked, would keep its officer off her round)
            if (n.investigation != null || n.goal == rpg.ai.Brain.Goal.SEARCH) { n.investigation = null; if (n.goal == rpg.ai.Brain.Goal.SEARCH) { n.goal = rpg.ai.Brain.Goal.IDLE; n.nextThink = 0; } }
            if (n.watchTarget == g.player.id) n.watchUntil = -999;
            if (n.fightTarget == g.player.id || n.provokedBy(g.player.id, g.time) || n.goal == rpg.ai.Brain.Goal.WATCH || n.goal == rpg.ai.Brain.Goal.REPORT_CRIME) { n.fightTarget = 0; n.provokedBy = 0; n.provokedUntil = -1; n.goal = rpg.ai.Brain.Goal.IDLE; n.nextThink = 0; }
        }
        c.armsWatch.stage = 0; c.armsWatch.calledAt = -999;
        // (and the grudges the last section's checks gave people: no adversary walks up mid-way through another section)
        c.adversaries.cancelCurrent("scenario reset"); c.adversaries.load(java.util.Map.of());
        g.controller.in.offDown = false;
        if (c.cover.active()) c.cover.toggle(g.player);
        relax();
        settleScenes();
        CityChecks.daytime();
        t.frames(10);
    }

    /**
     * (0.0.0.8) The last sections' dead are now dead for good (the downed die after 30 s) and their scenes are real: closed
     * here, their bodies taken by time, and the officers and medics working them released, so each section starts in a
     * quiet town as it did when the downed all recovered.
     */
    static void settleScenes() {
        var e = c.enforcement;
        for (var in : e.incidents.values()) in.pursuit = dark.law.Enforcement.Pursuit.RESOLVED;
        for (var pm : e.perimeters) pm.status = "CLEARED";
        for (var b : c.remains.bodies.values()) b.diedAt = g.state.minutes - dark.life.Remains.GONE_MINUTES - 1;
        t.frames(3);
        // the blood and parts the last section left (a stain found by a passing officer is a search of its own)
        if (g.gore != null) g.gore.evidence.clear();
        c.forensics.load(java.util.Map.of());
        c.ems.load(java.util.Map.of());   // the crews back at the hospital, no scene open
        for (Npc n : g.npcs) if (n.hunt != null) { n.hunt = null; n.nextThink = 0; }
        for (Npc n : g.npcs) if ((n.watch() || n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.RECOVER_BODY) && n.duty != null) { n.duty = null; n.nextThink = 0; }
        if (g.carrying != null) g.carrying.dropAll();
    }

    static Npc npc(String key) { return CityChecks.npc(key); }
    static String sku(Npc n, String slot) { var on = c.wardrobe.people.get(n.id); var gm = on == null ? null : on.get(slot); return gm == null ? "-" : gm.sku; }
    /** A resident stood 'dist' metres before the player, facing them (or turned away), photographed over the player's shoulder. */
    static void pose(Npc n, float dist, boolean back, String shot) {
        float yaw = g.player.yaw, nx = g.player.x - (float) Math.sin(yaw) * dist, nz = g.player.z - (float) Math.cos(yaw) * dist;
        g.teleport(n, nx, g.player.y, nz);
        n.yaw = n.wantYaw = (float) Math.atan2(-(g.player.x - nx), -(g.player.z - nz)) + (back ? (float) Math.PI : 0);
        n.vx = n.vz = 0;
        g.controller.camPitch = -0.08f; g.controller.syncCamera();
        t.frames(8);
        t.shot(shot);
    }

    /**
     * the uniforms and the tailored outfit, each assembled from separate garments in their own slots - the
     * city's navy police, the town's brown and tan, the tactical team's charcoal with helmet and ballistic vest, and the
     * pinstripe suit sold piece by piece. The vest is armour: a real item with its own condition that what it stops wears
     * down, that comes off a body with its wear and that the player's armour bar then reads.
     */
    /** The diner's and the General Store's counters: the menu screen, a sale through it, stock and cash together. */
    static void counters() {
        t.section("004 Shop counters");
        CityChecks.daytime();
        cleanSlate();
        long need = 200 - c.money.pocketOf(c.me);
        if (need > 0) c.money.pay(CityChecks.FUNDS, c.me, need, dark.econ.Money.Route.POCKET, "lunch money", c.ledger.newEvent(), false);
        for (String id : new String[]{"diner", "store"}) {
            var st = c.stores.get(id);
            // the counter's staff at their post (a shift's start)
            if (!c.staffed(st)) for (long sid : c.staffOf(st)) if (g.actor(sid) instanceof Npc n && n.routine != null) { g.teleport(n, n.routine.postX, n.routine.postY, n.routine.postZ); t.frames(3); break; }
            t.at(id, "counter", 0);
            c.services.shop(id);
            boolean screen = g.ui.win == rpg.ui.Hud.Win.SCREEN && g.ui.screen instanceof dark.ui.CounterScreen;
            t.need("the " + st.name + " counter opens its own menu screen", screen);
            if (!screen) continue;
            var cs = (dark.ui.CounterScreen) g.ui.screen;
            // (what residents bought for lunch is gone: a line still on the shelf)
            String sku = id.equals("diner") ? "burger" : "sandwich";
            if (st.stock(sku) <= 0) for (var ln : st.lines.values()) if (ln.qty > 0 && ln.def() != null) { sku = ln.sku; break; }
            cs.selected = sku;
            t.frames(6);
            t.shot("city-64-counter-" + id);
            int stock0 = st.stock(sku), have0 = g.player.count(st.line(sku).def()); long p0 = c.money.pocketOf(c.me);
            String why = cs.press("Buy");
            if (why != null) for (long sid : c.staffOf(st)) if (g.actor(sid) instanceof Npc sn) System.out.printf("    (diag) %s staff %s goal %s why %s at (%.1f, %.1f) shift %s outcome %s%n", id, sn.name, sn.goal, sn.goalReason, sn.x, sn.z, sn.routine != null && sn.routine.onShift(g.state.hourOfDay()), sn.lastOutcome);
            t.need("bought at the " + st.name + " counter through the screen: one off the shelf, paid in Pocket Cash, in the pocket (" + why + ")",
                    why == null && st.stock(sku) == stock0 - 1 && c.money.pocketOf(c.me) == p0 - c.stores.quote(st, c.me, st.line(sku), 1) && g.player.count(st.line(sku).def()) == have0 + 1);
            t.frames(4);
            t.shot("city-64-counter-" + id + "-bought");
            g.ui.escape(); t.frames(2);
        }
        // the purchases in the pockets, on the inventory screen
        g.ui.toggle(rpg.ui.Hud.Scene.INVENTORY); t.frames(75);   // (HUD time moves on drawn frames: the fade in done)
        t.need("the inventory opens", g.ui.scene == rpg.ui.Hud.Scene.INVENTORY);
        t.shot("city-65-inventory");
        g.ui.toggle(rpg.ui.Hud.Scene.INVENTORY); t.frames(2);
        cleanSlate();
    }

    static void uniforms() {
        t.section("004 Uniforms and armour");
        CityChecks.daytime();
        var w = c.wardrobe;
        g.ui.console.core.set("ai_disabled", "1");
        try {
            boolean swat = true;
            for (String k : new String[]{"tactical1", "tactical2", "tactical3", "tactical4", "tactical5", "tactical6", "tactical7", "tactical8", "tactical9", "tactical10"}) {
                Npc n = npc(k);
                swat &= sku(n, "top").equals("swat_shirt") && sku(n, "legs").equals("swat_trousers") && sku(n, "shoes").equals("swat_boots")
                        && sku(n, "hat").equals("swat_helmet") && sku(n, "outer").equals("swat_vest")
                        && n.look.outer == rpg.actor.Appearance.OUTER_VEST && n.look.hat == rpg.actor.Appearance.HAT_HELMET;
            }
            t.need("the tactical team wear their issue as five garments: tactical shirt, cargo trousers, boots, helmet and a ballistic vest", swat);
            Npc town = npc("townOfficer"), city = npc("officer");
            t.need("the town's officers wear their own department's uniform, told apart from the city's by trousers and cap (" + sku(town, "top") + " / " + sku(city, "top") + ", hats " + sku(town, "hat") + " " + town.look.hat + " / " + sku(city, "hat") + " " + city.look.hat + ")",
                    sku(town, "top").equals("town_police_shirt") && sku(town, "hat").equals("town_police_cap") && sku(city, "top").equals("law_enforcement_shirt")
                            && town.look.bottomColor != city.look.bottomColor && town.look.hat == rpg.actor.Appearance.HAT_TOWN && city.look.hat == rpg.actor.Appearance.HAT_POLICE);
            // the pinstripe outfit: four separate lines on the clothing store's shelf, bought and worn one by one
            java.util.Map<String, dark.life.Wardrobe.Garment> was = new java.util.LinkedHashMap<>();
            for (String sl : dark.life.Wardrobe.SLOTS) if (w.worn(sl) != null) was.put(sl, w.worn(sl));
            // (the stylist at the till for the purchase, as at the start of a shift)
            if (!w.clothingStaffed()) CityChecks.atWork("stylist");
            standIn("clothing", "counter");
            // (the outfit costs $790 before sales tax: money paid into the pocket for it, as a real payout)
            long cost = 0; for (String sk : new String[]{"dress_shirt_white", "pinstripe_jacket_charcoal", "pinstripe_trousers_charcoal", "oxfords_black"}) cost += c.money.tax.total(w.shop.get(sk).price);
            long need = cost - c.money.pocketOf(c.me);
            if (need > 0) c.money.pay(CityChecks.FUNDS, c.me, need, dark.econ.Money.Route.POCKET, "outfit money", c.ledger.newEvent(), false);
            StringBuilder why = new StringBuilder();
            for (String sk : new String[]{"dress_shirt_white", "pinstripe_jacket_charcoal", "pinstripe_trousers_charcoal", "oxfords_black"}) { String r = w.buy(sk, true); if (r != null) why.append(sk).append(": ").append(r).append("; "); }
            var look = g.player.look;
            t.need("the pinstripe outfit is four garments bought and worn: shirt, the jacket over it, trousers, shoes (" + why + ")", why.length() == 0
                    && look.top == 5 && look.outer == rpg.actor.Appearance.OUTER_JACKET && look.bottom == 20 && look.shoes == 11
                    && w.worn("top").sku.equals("dress_shirt_white") && w.worn("outer").sku.equals("pinstripe_jacket_charcoal"));
            var bare = look.copy(); bare.outer = 0;
            t.need("the jacket is drawn on the figure's outer shell (the shirt still shows at the open lapels)", !java.util.Arrays.equals(rpg.render.Skin.paint(look, null).px, rpg.render.Skin.paint(bare, null).px));
            // the outfit from the front: the camera brought round for the picture only
            var court = CityChecks005.clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 4, 6);
            t.at(court[0], CF, court[1], 0);
            float cy0 = g.controller.camYaw, cp0 = g.controller.camPitch;
            g.controller.camYaw = cy0 + (float) Math.PI - 0.35f; g.controller.camPitch = -0.1f; g.controller.syncCamera(); t.frames(8);
            t.shot("city-63-uniform-pinstripe");
            g.controller.camYaw = cy0; g.controller.camPitch = cp0; g.controller.syncCamera();
            // the departments, photographed
            Npc sw = npc("tactical1");
            pose(sw, 2.6f, false, "city-63-uniform-swat-front");
            pose(sw, 2.6f, true, "city-63-uniform-swat-back");
            pose(town, 2.6f, false, "city-63-uniform-town-police");
            pose(city, 2.6f, false, "city-63-uniform-city-police");
            // armour: the vest stops most of a handgun round and wears by what it stops
            var vest = w.armour(sw);
            float share = vest == null ? 1 : c.ballistics.armored(sw, 1f, dark.item.Guns.model("pistol"));
            t.need("a ballistic vest stops most of a handgun round to the trunk and is worn by it (" + String.format("%.2f", share) + " through, condition " + (vest == null ? "-" : Math.round(vest.condition)) + ")",
                    vest != null && share < 0.4f && vest.condition < 100);
            float wear = vest == null ? 0 : vest.condition;
            // taken off the body: carried with its wear, put away and worn by the player - the armour bar is that vest
            var carried = rpg.objects.Corpse.clothes.take(g, sw, "outer");
            t.need("the vest comes off as an item of its own, and the officer no longer wears it", carried != null && w.armour(sw) == null && sw.look.outer == 0);
            boolean stored = carried != null && g.player.store(carried);
            w.putAway();
            dark.life.Wardrobe.Garment mine = null; for (var gm : w.forSlot("outer")) if (gm.armour()) mine = gm;
            if (mine != null) w.wear(mine);
            t.need("put on, the player's armour is that vest's condition (" + Math.round(c.loadout.armor()) + " of " + Math.round(wear) + ")", stored && mine != null && Math.abs(c.loadout.armor() - wear) < 1.01f && g.player.look.outer == rpg.actor.Appearance.OUTER_VEST);
            for (int i = 0; i < 40 && c.loadout.armor() > 0; i++) c.ballistics.armored(g.player, 1f, dark.item.Guns.model("carbine_rifle"));
            float through = c.ballistics.armored(g.player, 1f, dark.item.Guns.model("pistol"));
            t.need("shot through, the vest is still worn but stops nothing", mine != null && mine.condition == 0 && w.worn("outer") == mine && through == 1f);
            // put things back: the officer's vest, the player's own clothes
            java.util.Map<String, String> issue = new java.util.LinkedHashMap<>();
            for (var e : w.people.get(sw.id).entrySet()) issue.put(e.getKey(), e.getValue().sku);
            issue.put("outer", "swat_vest");
            w.dress(sw, issue);
            for (String sl : dark.life.Wardrobe.SLOTS) w.remove(sl);
            for (var gm : was.values()) w.wear(gm);
        } finally { g.ui.console.core.set("ai_disabled", "0"); }
    }
    /** Stands the player 'dist' metres in front of a resident (where they look), facing them; the AI keeps running. */
    static void faceNpc(Npc n, float dist) {
        float a = n.yaw, sx = n.x - (float) Math.sin(a) * dist, sz = n.z - (float) Math.cos(a) * dist;
        if (g.vox.solid((int) Math.floor(sx), (int) Math.floor(n.y + 0.5f), (int) Math.floor(sz))) { sx = n.x + dist; sz = n.z; }
        if (g.vox.solid((int) Math.floor(sx), (int) Math.floor(n.y + 0.5f), (int) Math.floor(sz))) { sx = n.x - dist; sz = n.z; }
        g.teleport(g.player, sx, n.y, sz);
        g.controller.snapTo((float) Math.atan2(-(n.x - sx), -(n.z - sz)));
        g.controller.camPitch = -0.05f;
        t.frames(4);
    }
    /** Holsters and relaxes: nothing in hand, the hands put away (KLASP's holstered state). */
    static void relax() {
        if (c.loadout.drawn() != null) c.loadout.holsterHand();
        if (g.player.main() != null && !CityItems.firearm(g.player.main())) g.combat.sheathe(g.player, true);
        g.player.sheathed = true;
        g.player.cs.lastHurt = -99; g.player.armsUsedAt = -99;
        c.klasp.aimHeld = false; c.klasp.swallowAttack = false;
        t.frames(2);
    }
    /** A gun for the checks: the first carried one (the loadout sections before this give one), else a pistol issued here. */
    static ItemStack gun() {
        for (ItemStack s : c.loadout.slots()) if (s != null) return s;
        ItemStack p = new ItemStack(CityItems.PISTOL, 1, c.me, false, g.state.newRequestId());
        g.state.mint(CityItems.PISTOL, 1);
        p.charges = CityItems.GUNS.get(p.def.id).magazine();
        c.loadout.slot(p);
        System.out.println("    (scenario) a pistol was issued for the checks");
        return byOrigin(p.origin);
    }
    /** A carried gun found again by its serial (the holster stores the stack itself, a copy each time it goes in). */
    static ItemStack byOrigin(long origin) { for (ItemStack s : c.loadout.carried()) if (s.origin == origin) return s; return null; }

    /** The point straight through a door's middle, d metres to one side of its line (side +1 or -1), at height y. */
    static float[] across(Door d, float dist, int side, float y) { return across(d, dist, side, y, 0); }
    /** The same, moved 'lateral' metres along the door's line from its middle. */
    static float[] across(Door d, float dist, int side, float y, float lateral) {
        float cx = 0, cz = 0;
        for (int[] cell : d.cells) { cx += cell[0] + 0.5f; cz += cell[1] + 0.5f; }
        cx /= d.cells.length; cz /= d.cells.length;
        return d.alongXAxis() ? new float[]{cx + lateral, y, cz + side * dist} : new float[]{cx + side * dist, y, cz + lateral};
    }

    /** Doors hang square in their walls (gamefixes: the sideways door at 243 4 330) and a shut one stops sight (AI saw through doors). */
    static void doors() {
        t.section("004 Doors and sight");
        Door at = null;
        List<Door> city = new ArrayList<>();
        for (Door d : g.objects.doors()) {
            if (d.fenceGate || d.cellDoor || !dark.world.DevCity.inCity(d.x, d.z)) continue;
            city.add(d);
            for (int[] cell : d.cells) if (Math.abs(cell[0] - 243) <= 1 && cell[1] == 330) at = d;
        }
        t.need("the door at 243 4 330 exists (the house front door, cell " + (at == null ? "-" : at.cells[0][0] + "," + at.cells[0][1]) + ")", at != null);
        int crooked = 0, seeThrough = 0, checked = 0;
        List<String> bad = new ArrayList<>();
        for (Door d : city) {
            // square in its wall: the cells either side of the doorway along its line are wall, across it are not both wall
            int x = d.cells[0][0], z = d.cells[0][1], y = d.floor + 1;
            boolean ax = d.alongXAxis();
            boolean wallAlong = ax ? g.vox.solid(x - 1, y, z) || g.vox.solid(x + d.cells.length, y, z) : g.vox.solid(x, y, z - 1) || g.vox.solid(x, y, z + d.cells.length);
            boolean wallAcross = ax ? g.vox.solid(x, y, z - 1) && g.vox.solid(x, y, z + 1) : g.vox.solid(x - 1, y, z) && g.vox.solid(x + 1, y, z);
            if (!wallAlong || wallAcross) { crooked++; if (bad.size() < 6) bad.add("crooked " + x + "," + z); }
            if (d.open) continue;
            // shut: a sight line straight through the doorway's middle, at waist and at eye height, gets nothing through
            boolean through = false;
            float w = d.cells.length * 0.5f - 0.15f;
            for (float h : new float[]{0.4f, 1.0f, 1.6f}) for (float lat : new float[]{-w, 0, w}) {
                float[] a = across(d, 1.4f, 1, d.floor + h, lat), b = across(d, 1.4f, -1, d.floor + h, lat);
                if (g.vox.solid((int) Math.floor(a[0]), (int) Math.floor(a[1]), (int) Math.floor(a[2])) || g.vox.solid((int) Math.floor(b[0]), (int) Math.floor(b[1]), (int) Math.floor(b[2]))) continue;
                if (g.vox.seeThrough(a[0], a[1], a[2], b[0], b[1], b[2]) > 0) through = true;
            }
            checked++;
            if (through) { seeThrough++; if (bad.size() < 6) bad.add("see-through " + x + "," + z); }
        }
        if (!bad.isEmpty()) System.out.println("    doors: " + bad);
        t.need("every city door hangs square in its wall (" + crooked + " of " + city.size() + " crooked)", crooked == 0);
        t.need("no shut door can be seen through (" + seeThrough + " of " + checked + ")", seeThrough == 0 && checked > 0);
        if (at != null) {
            // the 243 4 330 door: from outside it, with the leaf shut, a resident behind it is not seen
            boolean shut = !at.open;
            float[] a = across(at, 1.4f, 1, at.floor + 1.6f), b = across(at, 1.4f, -1, at.floor + 1.6f);
            t.need("the door at 243 4 330 blocks sight while shut", !shut || g.vox.seeThrough(a[0], a[1], a[2], b[0], b[1], b[2]) == 0);
            // the AI itself: a resident on one side of the door, the player on the other, face to face - shut, unseen;
            // open, seen (the whole sight test, not only the voxels: a door is an object as well as a doorway)
            Npc watcher = npc("contact");
            if (watcher.seatFurniture != 0 || Float.isFinite(watcher.seatX)) g.ai.brain.seating.stand(watcher);
            for (int i = 0; i < 120 && watcher.riseSince >= 0; i++) t.frames(1);
            if (at.open) { at.setOpen(g, false, null, g.state.newRequestId()); t.frames(40); }
            float[] in = across(at, 2.2f, -1, at.floor), out = across(at, 2.2f, 1, at.floor);
            g.teleport(watcher, in[0], at.floor, in[2]);
            watcher.yaw = watcher.wantYaw = (float) Math.atan2(-(out[0] - in[0]), -(out[2] - in[2]));
            t.at(out[0], at.floor, out[2], (float) Math.atan2(-(in[0] - out[0]), -(in[2] - out[2])));
            watcher.yaw = watcher.wantYaw = (float) Math.atan2(-(out[0] - in[0]), -(out[2] - in[2]));
            float shutExp = g.ai.stealth.exposure(watcher, g.player);
            boolean shutSees = g.ai.canSee(watcher, g.player);
            at.setOpen(g, true, null, g.state.newRequestId()); t.frames(60);
            watcher.yaw = watcher.wantYaw = (float) Math.atan2(-(g.player.x - watcher.x), -(g.player.z - watcher.z));
            float openExp = g.ai.stealth.exposure(watcher, g.player);
            System.out.printf("    (scenario) %s behind the door: exposure shut %.2f, open %.2f (leaf %.2f rad)%n", watcher.name, shutExp, openExp, at.angle.length == 0 ? 0 : at.angle[0]);
            t.need("a resident behind the shut door does not see the player in front of it", shutExp == 0 && !shutSees);
            t.need("with the door open, the same resident does", openExp > 0);
            at.setOpen(g, false, null, g.state.newRequestId()); t.frames(30);
        }
    }

    // ------------------------------------------------------------------ holstering, the selector, fists
    /** Holstering or choosing an empty slot leaves bare fists (gamefixes); a holstered gun is never reloaded. */
    static void holster() {
        t.section("004 Holster and fists");
        var p = g.player;
        ItemStack gun = gun();
        t.need("a gun is drawn from its slot", c.loadout.draw(gun) == null && c.loadout.drawn() == gun);
        c.loadout.holsterKey();
        t.need("the holster key puts the gun away and leaves bare fists", c.loadout.drawn() == null && p.main() == null && p.sheathed);
        long serial = gun.origin;
        t.need("the gun is back in its slot", c.loadout.slots().stream().anyMatch(s -> s != null && s.origin == serial));
        gun = byOrigin(serial);
        // relaxed fists come up with the first punch: no separate draw step
        g.controller.in.mainDown = true; t.frames(2); g.controller.in.mainDown = false; t.frames(30);
        t.need("relaxed fists come up on the first press (no draw step)", !p.sheathed);
        // the selector: an empty slot is fists
        c.loadout.draw(byOrigin(serial));
        int empty = -1; var slots = c.loadout.slots();
        for (int i = 0; i < slots.size(); i++) if (slots.get(i) == null) { empty = i; break; }
        if (empty >= 0) {
            g.ui.radial.selector.pick(empty);
            t.need("choosing an empty selector slot holsters the gun (fists)", c.loadout.drawn() == null && p.main() == null);
        } else t.need("(every selector slot is full: the empty-slot pick is not testable here)", true);
        relax();
        t.need("the number keys are the hotbar, never a gun", c.loadout.drawn() == null && hotkeyDrawsNothing());
    }
    static boolean hotkeyDrawsNothing() { for (int k = 0; k < 5; k++) { g.ui.hotkey(k); if (c.loadout.drawn() != null) return false; } return true; }

    static int cells(rpg.actor.Actor a, rpg.item.ItemDef d) { int k = 0; for (var grid : a.grids()) for (ItemStack s : grid.stacks()) if (s.def == d) k++; return k; }
    /** Reloads: never while holstered; interrupted before the magazine seats nothing moves; the sound matches the gun. */
    static void reloads() {
        t.section("004 Reloads");
        var p = g.player;
        ItemStack gun = gun();
        var st = CityItems.GUNS.get(gun.def.id);
        if (!p.has(st.ammo(), 30)) { p.store(new ItemStack(st.ammo(), 60)); g.state.mint(st.ammo(), 60); System.out.println("    (scenario) rounds given for the checks"); }
        c.loadout.draw(gun); t.frames(30);
        gun.charges = Math.max(0, st.magazine() - 4);
        int charges0 = gun.charges, boxes0 = p.count(st.ammo());
        long serial = gun.origin;
        c.loadout.holsterHand(); t.frames(2); gun = byOrigin(serial);
        c.firearms.reloadRequest(p);
        t.need("a holstered gun is not reloaded", !c.firearms.reloading() && gun.charges == charges0 && p.count(st.ammo()) == boxes0);
        c.loadout.draw(gun); t.frames(30); gun = byOrigin(serial);
        c.firearms.reloadRequest(p);
        t.need("a drawn gun starts reloading", c.firearms.reloading());
        t.frames(6);
        c.loadout.holsterHand(); t.frames(120); gun = byOrigin(serial);
        t.need("holstered before the magazine seats: no rounds moved", gun.charges == charges0 && p.count(st.ammo()) == boxes0);
        c.loadout.draw(gun); t.frames(30); gun = byOrigin(serial);
        c.firearms.reloadRequest(p); t.frames(300); gun = byOrigin(serial);
        t.need("a reload only takes the 4 that were missing", gun.charges == st.magazine() && p.count(st.ammo()) == boxes0 - 4);
        // two in his pocket, gun dry: two go in, no more
        int rest = p.count(st.ammo()) - 2; p.takeItems(st.ammo(), rest); g.state.burn(st.ammo(), rest); gun.charges = 0;
        c.firearms.reloadRequest(p); t.frames(300); gun = byOrigin(serial);
        t.need("two rounds left load two (" + gun.charges + ")", gun.charges == 2 && p.count(st.ammo()) == 0);
        g.give(p, st.ammo(), 60); t.need("sixty rounds take one cell", cells(p, st.ammo()) == 1);
        g.give(p, st.ammo(), 1); t.need("the sixty-first starts a new stack", cells(p, st.ammo()) == 2);
        String snd = dark.combat.Firearms.reloadSound(dark.item.Guns.model(gun.def));
        t.need("the reload sound matches the mechanism (" + snd + ")", g.sfx == null || g.sfx.has(snd));
        relax();
    }

    /** The hotbar: carried, usable, non-firearm references on 1-5; a firearm is refused; a used-up stack clears. */
    static void hotbar() {
        t.section("004 Hotbar");
        var p = g.player;
        ItemStack bat = new ItemStack(CityItems.BAT, 1, c.me, false, g.state.newRequestId());
        g.state.mint(CityItems.BAT, 1);
        t.need("a bat is carried for the check", p.store(bat));
        ItemStack carried = null; for (var grid : p.grids()) for (var st : grid.stacks()) if (st.def == CityItems.BAT) carried = st;
        t.need("a carried melee weapon can be assigned", carried != null && c.hotbar.assign(0, carried) == null);
        t.need("a firearm is refused (it uses the selector)", c.hotbar.refusal(gun()) != null);
        g.ui.hotkey(0);
        t.need("its key equips it", p.main() == CityItems.BAT);
        g.ui.hotkey(0);
        t.need("pressed again while worn, it stays in hand", p.main() == CityItems.BAT);
        ItemStack soda = new ItemStack(CityItems.SODA, 1, c.me, false, 0);
        g.state.mint(CityItems.SODA, 1);
        p.store(soda);
        ItemStack s2 = null; for (var grid : p.grids()) for (var st : grid.stacks()) if (st.def == CityItems.SODA) s2 = st;
        c.hotbar.assign(1, s2);
        g.ui.hotkey(1); t.frames(4);
        c.hotbar.reconcile();
        t.need("a stack used up leaves its slot (no phantom item)", c.hotbar.get(1) == null || c.hotbar.get(1).amount > 0 && p.count(CityItems.SODA) > 0);
        // put the bat away for what follows
        var main = p.eq.get(rpg.item.ItemDef.Slot.MAIN);
        if (main != null && main.def == CityItems.BAT) { p.eq.set(rpg.item.ItemDef.Slot.MAIN, null); p.store(main); }
        c.hotbar.clear(0);
        relax();
    }

    // ------------------------------------------------------------------ KLASP (K01-K06)
    static void movingPrompt() {
        fresh();
        relax();
        var k = c.klasp;
        Npc resident = npc("grace");
        var slot = dark.klasp.Klasp.Slot.POSITIVE;
        float[] court = dark.world.DevCity.place("court").point("hangout");
        t.at(court[0], CF, court[2], 0);
        float x = g.player.x, z = g.player.z - 2.6f;
        try {
            c.enforcement.devWanted(2);
            g.teleport(resident, x, CF, z);
            k.aimHeld = true;
            t.frames(5);
            boolean stable = true, clean = true, reacquired = true;
            int observed = 0;
            for (int i = 0; i < 360; i++) {
                if (i % 6 == 0) g.teleport(resident, x + 1.25f * (float)Math.sin(i / 40f), CF, z);
                t.frames(1);
                if (k.restricted()) break;
                observed++;
                stable &= k.locked == resident && k.bound(slot) != null && k.targetOf(slot) == resident;
                if (i == 12) k.press(slot);
                if (i == 20 || i == 170 || i == 330) t.shot("wanted-prompt-" + i);
                if (i % 60 == 40) {
                    long before = k.executed;
                    g.ui.win = rpg.ui.Hud.Win.SCREEN;
                    k.update(0);
                    k.press(slot);
                    clean &= k.executed == before && k.bound(slot) == null;
                    g.ui.win = rpg.ui.Hud.Win.NONE;
                    k.update(0);
                    clean &= k.locked == null && !k.targeting;
                    k.aimHeld = false;
                    k.update(0);
                    k.aimHeld = true;
                    k.update(0);
                    reacquired &= k.locked == resident;
                }
            }
            t.need("moving social target during pursuit (" + observed + " frames)", observed == 360 && stable && stars() > 0);
            t.need("closed windows leave no stale action", clean);
            t.need("fresh input after each modal exit reacquires the resident", reacquired);
        } finally {
            g.ui.win = rpg.ui.Hud.Win.NONE;
            c.enforcement.devWanted(0);
            relax();
        }
    }

    static void promptTransitions() {
        fresh();
        CityChecks.daytime();
        var k = c.klasp;
        var positive = dark.klasp.Klasp.Slot.POSITIVE;
        Npc grace = npc("grace");
        try {
            for (int wanted : new int[]{0, 2}) {
                relax();
                faceNpc(grace, 2.2f);
                c.enforcement.devWanted(wanted);
                k.aimHeld = true;
                t.frames(6);
                String tag = " [wanted " + wanted + "]";
                t.need("wanted state established" + tag, stars() == wanted);
                t.need("social target acquired" + tag, k.locked == grace && k.bound(positive) != null);
                t.shot("prompt-" + wanted);
                long before = k.executed;
                k.aimHeld = false; // input is delivered before the simulation tick
                k.press(positive);
                t.need("release and interact together cannot act on a stale lock" + tag, k.executed == before);
                k.update(0);
                k.aimHeld = true;
                k.update(0);
                t.need("immediate re-press reacquires the resident" + tag, k.locked == grace);
                t.frames(6);
                before = k.executed;
                g.ui.win = rpg.ui.Hud.Win.SCREEN;
                k.press(positive);
                t.need("screen owns input before the next tick" + tag, k.executed == before);
                k.update(0);
                if (g.ui.open() != null) CityChecks.close();
                g.ui.win = rpg.ui.Hud.Win.NONE;
                k.update(0);
                t.need("held aim cannot leak through a closed screen" + tag, !k.targeting && k.locked == null);
                k.aimHeld = false;
                k.update(0);
                k.aimHeld = true;
                k.update(0);
                t.need("fresh aim after a screen locks immediately" + tag, k.locked == grace);
            }
        } finally {
            g.ui.win = rpg.ui.Hud.Win.NONE;
            c.enforcement.devWanted(0);
            relax();
        }
    }

    static void klasp() {
        t.section("004 KLASP");
        CityChecks.daytime();
        var k = c.klasp;
        relax();
        Npc grace = npc("grace");
        faceNpc(grace, 2.2f);
        // K01: hold aim holstered -> a social lock, no draw; release clears it
        k.aimHeld = true; t.frames(4);
        t.need("K01 holding aim holstered targets the resident in view", k.targeting && k.locked == grace);
        t.need("K01 targeting never draws a weapon", c.loadout.drawn() == null && g.player.sheathed);
        t.need("K01 the prompt shows Greet, Antagonize", k.bound(dark.klasp.Klasp.Slot.POSITIVE) != null && k.bound(dark.klasp.Klasp.Slot.POSITIVE).id().equals("greet")
                && k.bound(dark.klasp.Klasp.Slot.NEGATIVE) != null && k.bound(dark.klasp.Klasp.Slot.NEGATIVE).id().equals("antagonize"));
        t.shot("city-40-klasp-locked");
        k.aimHeld = false; t.frames(3);
        t.need("K01 releasing aim clears the lock", !k.targeting && k.locked == null);
        // K06: greet -> a spoken reply, no menu; then Talk opens the conversation
        faceNpc(grace, 2.2f);
        k.aimHeld = true; t.frames(4);
        String knownBefore = c.reportName(grace, c.me);
        k.press(dark.klasp.Klasp.Slot.POSITIVE); t.frames(2);
        boolean accepted = k.social.last.endsWith("-> engaged");
        t.need("the direct response takes priority over ambient chatter",k.social.of(grace).lastLine.equals(grace.speech));
        t.frames(24); t.shot("city-18-greeting");
        String expectedName = accepted ? g.player.name : knownBefore;
        t.need("only an accepted introduction supplies a new nickname", java.util.Objects.equals(expectedName, c.reportName(grace, c.me)));
        k.social.load(k.social.save());
        t.need("the introduction outcome survives a social history reload", java.util.Objects.equals(expectedName, c.reportName(grace, c.me)));
        t.need("K06 a greeting is answered in the world, not in a menu (" + k.social.last + ")", g.ui.open() == null && k.social.last.contains("greet"));
        t.frames(90);
        var pos = k.bound(dark.klasp.Klasp.Slot.POSITIVE);
        t.need("K06 once greeted, the positive action is Talk", pos != null && pos.id().equals("talk"));
        k.press(dark.klasp.Klasp.Slot.POSITIVE); t.frames(2);
        t.need("Talk while locked on opens the conversation (" + k.social.last + ")", g.ui.open() != null);
        t.need("the conversation takes the KLASP rows: its replies and nothing else", !k.socialActions.isEmpty() && k.socialActions.stream().allMatch(a -> a.id().startsWith("reply:")));
        t.shot("city-41-klasp-talk");
        CityChecks.close();
        // antagonize, then provoke: a warm resident takes offence; Defuse calms it
        // (scenario: a grudge an earlier section left her with is settled first - this is about a fresh slight)
        if (c.adversaries.current != null) c.adversaries.cancelCurrent("test scenario: a fresh encounter");
        if (grace.duty != null && grace.duty.kind == rpg.ai.Duty.Kind.ADVERSARY) grace.duty = null;
        k.aimHeld = false; t.frames(80); faceNpc(grace, 2.2f); k.aimHeld = true; t.frames(4);
        // (the prompt shows Antagonize greyed while the last exchange's cooldown runs: pressed once it is available)
        for (int i = 0; i < 600; i++) { var b = k.bound(dark.klasp.Klasp.Slot.NEGATIVE); if (b != null && b.enabled()) break; t.frames(1); }
        k.press(dark.klasp.Klasp.Slot.NEGATIVE); t.frames(90);
        var neg = k.bound(dark.klasp.Klasp.Slot.NEGATIVE);
        t.need("K06 after antagonizing, the negative action is Provoke ("+k.social.last+", "+grace.goal+" "+(grace.duty==null?"":grace.duty.kind+" '"+grace.duty.why+"'")+", locked "+(k.locked==null?"none":k.locked.name)+", neg "+(neg==null?"none":neg.id())+", "+grace.distTo(g.player)+" m)",
                k.locked==grace && neg != null && neg.id().equals("provoke"));
        k.press(dark.klasp.Klasp.Slot.NEGATIVE); t.frames(27); t.shot("city-18-provoked"); t.frames(63);
        t.need("K06 a provoked resident is annoyed with the player; Defuse is offered", k.social.heated(grace) && k.bound(dark.klasp.Klasp.Slot.POSITIVE) != null && k.bound(dark.klasp.Klasp.Slot.POSITIVE).id().equals("defuse"));
        t.need("K06 one provocation is no automatic fight", grace.fightTarget != g.player.id);
        k.press(dark.klasp.Klasp.Slot.POSITIVE); t.frames(4);
        t.need("K06 Defuse calms them", !k.social.heated(grace));
        k.aimHeld = false; t.frames(2);
        // different people take it differently: the nervous regular leaves, the calm medic does not rise to it
        Npc contact = npc("contact"), medic = npc("medic");
        faceNpc(contact, 2.2f); k.aimHeld = true; t.frames(4);
        boolean lockedContact = k.locked == contact;
        k.press(dark.klasp.Klasp.Slot.NEGATIVE); t.frames(2);
        String a = k.social.last;
        k.aimHeld = false; t.frames(2);
        CityChecks.atWork("medic");   // at their post, not wedged behind whatever they were seeing to
        faceNpc(medic, 2.2f); k.aimHeld = true; t.frames(4);
        boolean lockedMedic = k.locked == medic;
        if (!lockedMedic) System.out.printf("    (diag) medic at %.1f,%.1f, player %.1f,%.1f, locked %s, sight %s%n", medic.x, medic.z, g.player.x, g.player.z, k.locked == null ? "nobody" : k.locked.name,
                g.vox.sight(g.player.x, g.player.eyeY(), g.player.z, medic.x, medic.eyeY(), medic.z));
        k.press(dark.klasp.Klasp.Slot.NEGATIVE); t.frames(2);
        String b = k.social.last;
        k.aimHeld = false; t.frames(2);
        t.need("K06 responses depend on the person (" + a + " / " + b + ", contact locked " + lockedContact + ", medic locked " + lockedMedic + ", " + medic.goal + " " + medic.routine.doing + " " + String.format("%.1f m", medic.distTo(g.player)) + ")", lockedContact && lockedMedic && b.contains("defused") && !a.substring(a.indexOf("->") + 1).equals(b.substring(b.indexOf("->") + 1)));
        // K02: a door and a loose item show direct prompts and work without aim
        relax();
        Door door = null;
        for (Door d : g.objects.doors()) if (!d.locked && !d.open && !d.fenceGate && !d.cellDoor && dark.world.DevCity.inCity(d.x, d.z)) { door = d; break; }
        if (door != null) {
            float[] front = across(door, 1.3f, 1, door.floor);
            if (g.vox.solid((int) Math.floor(front[0]), door.floor, (int) Math.floor(front[2]))) front = across(door, 1.3f, -1, door.floor);
            t.at(front[0], door.floor, front[2], (float) Math.atan2(-(door.x - front[0]), -(door.z - front[2])));
            t.frames(4);
            t.need("K02 a door shows a direct prompt without aim (" + (k.direct == null ? "none" : k.direct.label()) + ")", k.direct == door && !k.directActions.isEmpty());
            t.shot("city-42-klasp-door");
            k.press(dark.klasp.Klasp.Slot.POSITIVE); t.frames(30);
            t.need("K02 F opens it", door.open);
        }
        // a loose item: the pickup glyph and F takes it
        relax();
        int floorY=dark.world.DevCity.FLOOR;
        int pickupX=0, pickupZ=0;
        boolean found=false;
        search: for(int radius=0;radius<=8;radius++) {
            for(int dx=-radius;dx<=radius;dx++) for(int dz=-radius;dz<=radius;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=radius) continue;
                int x=228+dx,z=246+dz;
                if(!clearApproach(x,floorY,z) || !clearApproach(x,floorY,z-1)) continue;
                pickupX=x; pickupZ=z; found=true; break search;
            }
        }
        t.need("clear floor for the pickup and the player",found);
        if(!found) return;
        g.teleport(g.player,pickupX+.5f,floorY,pickupZ+.5f);
        g.controller.snapTo(0); t.frames(3);
        float fx=g.player.x, fz=g.player.z-1.1f;
        ItemStack chips = new ItemStack(CityItems.CHIPS, 1, c.me, false, 0);
        g.state.mint(CityItems.CHIPS, 1);
        var dropped = g.objects.drop(chips, fx, dark.world.DevCity.FLOOR + 0.1f, fz);
        g.controller.camPitch = -0.45f;
        t.frames(20);
        boolean glyph = false; for (var gi : k.glyphItems()) if (gi.stack == chips || gi.stack.def == CityItems.CHIPS) glyph = true;
        t.need("a loose item in reach shows a pickup glyph", glyph);
        t.need("K02 it is the direct candidate", k.direct instanceof rpg.objects.GroundItem gi && gi.stack.def == CityItems.CHIPS);
        t.shot("city-43-klasp-glyph");
        int chips0 = g.player.count(CityItems.CHIPS);
        k.press(dark.klasp.Klasp.Slot.POSITIVE); t.frames(6);
        t.need("K02 F takes it", g.player.count(CityItems.CHIPS) == chips0 + 1);
        // K05: nothing in front, nothing happens
        long ex = k.executed;
        g.controller.camPitch = 0.6f; t.frames(4);
        boolean ran = k.press(dark.klasp.Klasp.Slot.SPECIAL);
        t.need("K05 a press with nothing bound does nothing", !ran && k.executed == ex);
        // K04: an explicit draw from social focus, no same-press shot (scenario: a booking the provoke/defuse exchange
        // above may have led to is ended first - this is about the draw)
        if (g.law.inCustody(g.player)) { System.out.println("    (scenario) in custody before K04 (" + c.law.state + ", " + Math.round(g.law.sentenceRemaining()) + " min): released"); c.law.release(); t.frames(10); }
        // (scenario) the K06 provocation can leave Grace with a grudge she is walking over to settle; this is about the draw
        if (grace.duty != null && grace.duty.kind == rpg.ai.Duty.Kind.ADVERSARY) { c.adversaries.cancelCurrent("test scene"); grace.duty = null; grace.goal = rpg.ai.Brain.Goal.IDLE; }
        long serial = gun().origin;
        c.loadout.draw(byOrigin(serial)); t.frames(30); relax();
        faceNpc(grace, 2.5f); k.aimHeld = true; t.frames(4);
        long shots = c.firearms.shots;
        // the attack button while locked is the opener, never a draw of the preferred sidearm
        var before = c.loadout.drawn();
        long openers = c.melee.openers, rejected = c.melee.rejected;
        boolean thrown = k.locked != null && k.attackPress();
        g.controller.in.mainDown = false; t.frames(30);
        t.need("K04 the attack button while locked throws the opener or refuses it with a reason (" + (thrown ? "thrown" : "refused") + ")",
                thrown ? c.melee.openers == openers + 1 : c.melee.rejected > rejected);
        t.need("K04 never a draw of the last gun on that press", c.loadout.drawn() == before);
        t.need("K04 no shot on the same press", c.firearms.shots == shots);
        t.frames(4);
        k.aimHeld = false; relax();
    }

    /** A clear voxel can still contain a prop with its own collision shape. */
    private static boolean clearApproach(int x,int floor,int z) {
        if(!g.vox.solid(x,floor-1,z) || g.vox.solid(x,floor,z) || g.vox.solid(x,floor+1,z)) return false;
        for(var f:g.objects.furniture) {
            if(f.floor==floor && x>=f.x0 && x<=f.x1 && z>=f.z0 && z<=f.z1) return false;
        }
        return true;
    }

    /** Nothing is used through glass (gamefixes): an item behind a window is neither a candidate nor taken. */
    static void klaspGlass() {
        t.section("004 KLASP and glass");
        var k = c.klasp;
        relax();
        int f = dark.world.DevCity.FLOOR;
        int[] win = null;
        outer:
        for (int x = 200; x < 300; x++) for (int z = 200; z < 300; z++) {
            int b = g.vox.view().block(x, f + 1, z);
            if (b != rpg.world.Blocks.GLASS && b != rpg.world.Blocks.WHITE_GLASS && b != rpg.world.Blocks.LIGHT_BLUE_GLASS && b != rpg.world.Blocks.STAINED_GLASS) continue;
            for (int[] d : new int[][]{{1, 0}, {0, 1}}) {
                boolean clearA=clearApproach(x+d[0],f,z+d[1]);
                boolean clearB=clearApproach(x-d[0],f,z-d[1]);
                if (clearA && clearB) { win = new int[]{x, z, d[0], d[1]}; break outer; }
            }
        }
        t.need("a window in the city to test against", win != null);
        if (win == null) return;
        float wx = win[0] + 0.5f, wz = win[1] + 0.5f;
        float px = wx + win[2] * 1.1f, pz = wz + win[3] * 1.1f, ix = wx - win[2] * 0.8f, iz = wz - win[3] * 0.8f;
        ItemStack soda = new ItemStack(CityItems.SODA, 1, c.me, false, 0);
        g.state.mint(CityItems.SODA, 1);
        g.objects.drop(soda, ix, f + 1.05f, iz);
        t.at(px, f, pz, (float) Math.atan2(-(ix - px), -(iz - pz)));
        g.controller.camPitch = -0.2f; t.frames(10);
        boolean candidate = k.direct instanceof rpg.objects.GroundItem gi && gi.stack == soda;
        boolean glyph = false; for (var gi : k.glyphItems()) if (gi.stack == soda) glyph = true;
        int before = g.player.count(CityItems.SODA);
        k.press(dark.klasp.Klasp.Slot.POSITIVE); t.frames(4);
        t.need("an item behind glass is not offered (no prompt, no glyph)", !candidate && !glyph);
        t.need("an item behind glass is not taken", g.player.count(CityItems.SODA) == before);
        relax();
        g.teleport(g.player,wx+win[2]*.93f,f,wz+win[3]*.93f);
        g.player.yaw=(float)Math.atan2(win[2],win[3]);
        g.controller.snapTo(g.player.yaw);
        t.frames(8);
        t.need("the player can punch toward a pane",c.melee.attack(g.player,false,g.player.yaw,0,0));
        t.frames(48);
        t.need("knuckle contact breaks the window",!rpg.world.Blocks.glass(g.vox.block(win[0],f+1,win[1])));
        t.shot("glass-punch19");
    }

    // ------------------------------------------------------------------ building security (B06)
    static dark.property.Security.Building bld(String place) { return c.security.buildings.get(place); }
    /** An offence by the player where they stand (the law's own path: witnesses, the incident, the cameras, the alarm). */
    static long offend(String kind, long victim) {
        long before = c.enforcement.incidents.keySet().stream().mapToLong(Long::longValue).max().orElse(0);
        g.law.crime(g.player, kind, victim, 10, null, 0);
        return c.enforcement.incidents.keySet().stream().mapToLong(Long::longValue).filter(k -> k > before).max().orElse(-1);
    }
    static void standIn(String place, String point) {
        var p = dark.world.DevCity.place(place);
        float[] at = p.point(point);
        t.at(at[0], at[1], at[2], 0);
        t.frames(3);
    }
    /** A clear cell inside a place beside a piece (facing it is in reach and in sight). */
    static float[] inside(rpg.objects.Furniture f, String place) {
        var p = dark.world.DevCity.place(place);
        int[][] around = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, 1}, {-1, 1}, {1, -1}};
        for (int[] d : around) {
            int x = f.x0 + d[0], z = f.z0 + d[1];
            if (!p.inside(x + 0.5, z + 0.5) || g.vox.solid(x, f.floor, z) || g.vox.solid(x, f.floor + 1, z) || !g.vox.solid(x, f.floor - 1, z)) continue;
            return new float[]{x + 0.5f, z + 0.5f};
        }
        return CityChecks.beside(f);
    }
    static boolean cameraSource(long incident) {
        var in = c.enforcement.incidents.get(incident);
        if (in == null) return false;
        for (var l : in.links.values()) for (String src : l.sources.keySet()) if (src.startsWith("camera:")) return true;
        return false;
    }
    static void security() {
        t.section("004 Security");
        CityChecks.daytime();
        var sec = c.security;
        relax();
        // installation: the catalog's profiles, each device where it can do its job
        t.need("ten buildings have security installed", sec.buildings.size() == 10);
        boolean camsOk = true, recOk = true, panelsOk = true;
        for (var b : sec.buildings.values()) {
            if (b.hasCctv && (b.cameras.isEmpty() || b.recorder == null)) { camsOk = b.cameras.isEmpty() ? false : camsOk; recOk = b.recorder == null ? false : recOk; System.out.println("    " + b.place + ": cameras " + b.cameras.size() + " recorder " + b.recorder); }
            if (b.panel == null) {
                panelsOk = false;
                var pl = dark.world.DevCity.place(b.place);
                for (var d : pl.doors) { StringBuilder sb = new StringBuilder(); for (int[] cc : d.cells()) sb.append(cc[0]).append(',').append(cc[1]).append(' '); System.out.println("    " + b.place + ": no panel; door " + d.name() + " floor " + d.floor() + " cells " + sb + " bounds " + pl); }
            }
            for (var cam : b.cameras) {
                float[] w = dark.world.DevCity.place(b.place).point(cam.watches);
                if (!g.vox.sight(cam.ex, cam.ey, cam.ez, w[0], dark.world.DevCity.FLOOR + 1.2f, w[2])) { camsOk = false; System.out.println("    " + cam.label() + " at " + b.place + " cannot see its point"); }
            }
        }
        t.need("every CCTV building has its cameras, each seeing the point it covers", camsOk);
        t.need("every CCTV building has a footage computer", recOk);
        t.need("every secured building has a panel by its door", panelsOk);
        t.need("B06 the diner is alarm-only, the clothing store CCTV-only", bld("diner").cameras.isEmpty() && bld("diner").hasAlarm && !bld("clothing").hasAlarm && !bld("clothing").cameras.isEmpty());
        // the devices in the world (screenshots: the camera on its wall, the computer, the panel)
        var store = bld("store");
        var cam1 = store.cameras.get(0);
        // stand a few metres out along the camera's view, facing it, the view tilted up to its corner
        float vx = cam1.ex + cam1.lx * 4.5f - cam1.lz * 1.2f, vz = cam1.ez + cam1.lz * 4.5f + cam1.lx * 1.2f;
        t.at(vx, dark.world.DevCity.FLOOR, vz, (float) Math.atan2(-(cam1.ex - vx), -(cam1.ez - vz)) + 0.32f);
        g.controller.camPitch = 0.42f; t.frames(10);
        t.shot("city-44-security-camera");
        if (store.recorder != null) {
            var f = store.recorder;
            float[] st = inside(f, "store");
            t.at(st[0], f.floor, st[1], (float) Math.atan2(-(f.x - st[0]), -(f.z - st[1])));
            g.controller.camPitch = -0.15f; t.frames(8);
            t.need("the footage computer offers Review (KLASP direct)", c.klasp.direct == f && !c.klasp.directActions.isEmpty() && c.klasp.directActions.get(0).label().equals("Review"));
            t.shot("city-45-footage-computer");
        }
        // capture: a theft at the register is recorded by the camera that covers it, and the store's alarm goes off
        long manager = Residents.id("manager");
        standIn("store", "register");
        int recs0 = store.records.size();
        long theft = offend("THEFT", manager);
        t.need("an offence in view of a camera is recorded on its building's tape", store.records.size() > recs0 && store.records.get(store.records.size() - 1).incident == theft);
        var rec = store.records.get(store.records.size() - 1);
        t.need("a record holds what could be seen, never a name", rec.subject == g.player.id && !rec.clothing.isEmpty() && !rec.build.isEmpty() && !rec.clothing.contains(g.player.name) && !rec.build.contains(g.player.name));
        t.need("the store's alarm raised its alert", store.alert(g.time));
        var in = c.enforcement.incidents.get(theft);
        t.need("the alarm tells the police where and what, not who", in != null && in.discovered && in.reports.stream().anyMatch(r -> r.source.startsWith("alarm:") && r.suspect == 0));
        t.need("the investigation will review the recordings", in != null && in.tasks.stream().anyMatch(x -> x.kind.equals("Review recordings")));
        // the panel: the alert silenced (a confirmed change through the security service)
        var panel = new dark.ui.SecurityScreens.Panel(g, store);
        float[] ps = inside(store.panel, "store");
        t.at(ps[0], dark.world.DevCity.FLOOR, ps[1], (float) Math.atan2(-(store.panel.x - ps[0]), -(store.panel.z - ps[1])));
        g.controller.camPitch = 0.1f; t.frames(6);
        t.shot("city-46a-alarm-panel-wall");
        g.ui.openScreen(panel); t.frames(4);
        t.need("the panel's screen stays open while the player stands at it", g.ui.screen == panel);
        t.shot("city-46-security-panel");
        String silenced = panel.press("silence");
        t.need("the panel silences the alert (" + silenced + ", alert " + store.alert(g.time) + ")", silenced == null && !store.alert(g.time));
        g.ui.escape(); t.frames(2);
        // deletion before collection: the clip is gone for review; the investigation's task finds nothing to take
        var screen = new dark.ui.SecurityScreens.Recorder(g, store);
        float[] rs = inside(store.recorder, "store");
        t.at(rs[0], dark.world.DevCity.FLOOR, rs[1], (float) Math.atan2(-(store.recorder.x - rs[0]), -(store.recorder.z - rs[1])));
        g.ui.openScreen(screen); t.frames(4);
        t.need("the footage screen stays open while the player stands at the computer", g.ui.screen == screen);
        t.shot("city-47-footage-list");
        t.need("an uncollected clip can be erased at the computer", screen.eraseNow(rec.id) == null && rec.state == dark.property.Security.RecState.DELETED);
        t.frames(4);
        t.shot("city-48-footage-erased");
        g.ui.escape(); t.frames(2);
        t.need("an erased clip cannot be collected", !sec.collect(rec, "test") && !cameraSource(theft));
        // collection first: the staff review takes the clip into the case; erasing it later takes nothing back
        standIn("store", "register");
        long theft2 = offend("THEFT", manager);
        var rec2 = store.records.get(store.records.size() - 1);
        t.need("a second offence is recorded", rec2.incident == theft2);
        t.need("the staff are due to review the tape", store.reviewAt > 0);
        g.ui.closeAll();
        t.run(sec.reviewSeconds + 3);
        t.need("the staff review collected the clip into the case (a camera source)", rec2.state == dark.property.Security.RecState.ACQUIRED && cameraSource(theft2));
        var scr2 = new dark.ui.SecurityScreens.Recorder(g, store);
        t.at(rs[0], dark.world.DevCity.FLOOR, rs[1], 0);
        g.ui.openScreen(scr2); t.frames(2);
        t.need("a collected clip can still be erased locally", scr2.eraseNow(rec2.id) == null);
        g.ui.escape();
        t.need("erasing it does not take back what the police have", cameraSource(theft2));
        // disabled and damaged cameras record nothing; a damaged one stays damaged when the panel turns them on
        var p2 = new dark.ui.SecurityScreens.Panel(g, store);
        t.need("the panel switches the cameras off", p2.press("cctv") == null && !store.cctvOn);
        standIn("store", "register");
        int n0 = store.records.size();
        offend("THEFT", manager);
        t.need("with the cameras off, nothing is recorded", store.records.size() == n0);
        p2.press("cctv");
        t.need("the panel switches them back on", store.cctvOn && sec.state(cam1) == dark.property.Security.DeviceState.OPERATIONAL);
        // shoot the camera out
        ItemStack gun = byOrigin(gun().origin);
        c.loadout.draw(gun); t.frames(30); gun = c.loadout.drawn();
        float[] eye = {g.player.x, g.player.eyeY(), g.player.z};
        long hits0 = c.firearms.furnitureHits;
        for (int i = 0; i < 6 && sec.state(cam1) != dark.property.Security.DeviceState.DAMAGED; i++) {
            float dx = cam1.ex - eye[0], dy = cam1.ey - 0.05f - eye[1], dz = cam1.ez - 0.1f * (float) Math.cos(cam1.f.yaw()) - eye[2];
            float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            c.firearms.round(g.player, gun, eye[0], eye[1], eye[2], dx / l, dy / l, dz / l, 40, 30, dark.item.Guns.model(gun.def));
            t.frames(2);
        }
        if (c.firearms.furnitureHits == hits0) { float dx = cam1.ex - eye[0], dy = cam1.ey - 0.05f - eye[1], dz = cam1.ez - eye[2]; float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz); var vh = g.vox.ray(eye[0], eye[1], eye[2], dx / l, dy / l, dz / l, l + 1, false); Object[] wr = g.wreckage.ray(eye[0], eye[1], eye[2], dx / l, dy / l, dz / l, l + 1); System.out.printf("    (diag) gun=%s state=%s dist=%.1f wall=%s at %.1f furniture=%s placed=%s%n", gun, sec.state(cam1), l, vh.hit ? vh.bx + "," + vh.by + "," + vh.bz : "-", vh.dist, wr == null ? "-" : ((rpg.objects.Furniture) wr[0]).kind + "@" + wr[1], cam1.f.placed); }
        t.need("gunfire hits the camera (" + (c.firearms.furnitureHits - hits0) + " hits)", c.firearms.furnitureHits > hits0);
        t.need("a shot-out camera is damaged", sec.state(cam1) == dark.property.Security.DeviceState.DAMAGED);
        t.shot("city-49-camera-shot");
        relax();
        // the other camera may still see the register; only the damaged one must stay silent
        int fromCam1 = (int) store.records.stream().filter(r -> r.camera == cam1.f.id).count();
        offend("THEFT", manager);
        t.need("a damaged camera records nothing, enabled or not", store.records.stream().filter(r -> r.camera == cam1.f.id).count() == fromCam1);
        // the repair: booked, paid from the business, then the camera is whole and recording again
        long spent0 = sec.spent;
        t.frames(2);
        t.need("a repair is booked for the damaged camera", store.repairAt > 0);
        g.advanceTime(sec.repairMinutes + 5, "the test waits for the repair");
        t.frames(4);
        t.need("the repair restored the camera and was paid for by the store", sec.state(cam1) == dark.property.Security.DeviceState.OPERATIONAL && sec.spent == spent0 + sec.repairCost);
        CityChecks.daytime();
        // B06: alarm-only and CCTV-only buildings behave independently
        var diner = bld("diner"); var clothing = bld("clothing");
        standIn("diner", "counter");
        offend("VANDALISM", Residents.id("cook"));
        t.need("B06 an alarm-only building alerts and records nothing (alert " + diner.alert(g.time) + ", on " + diner.alarmOn + ", records " + diner.records.size() + ", at " + g.player.x + "," + g.player.z + ")", diner.alert(g.time) && diner.records.isEmpty());
        standIn("clothing", "counter");
        int cl0 = clothing.records.size();
        offend("THEFT", Residents.id("stylist"));
        t.need("B06 a CCTV-only building records and raises no alert", clothing.records.size() > cl0 && !clothing.alert(g.time));
        // retention: a day later the tape has gone round
        var old = clothing.records.get(clothing.records.size() - 1);
        g.advanceTime(sec.retentionMinutes + 10, "the test lets a day pass");
        t.frames(3);
        t.need("after a day of retention the clip is taped over (unless already collected)", old.state == dark.property.Security.RecState.EXPIRED || old.state == dark.property.Security.RecState.ACQUIRED);
        // the world remembers: the tape and the switches survive a save and a load
        store.alarmOn = false;
        var saved = sec.save();
        int total = 0; for (var b : sec.buildings.values()) total += b.records.size();
        store.alarmOn = true;
        sec.load(saved);
        int after = 0; for (var b : sec.buildings.values()) after += b.records.size();
        t.need("the tapes and the panel settings survive a save and load", after == total && !store.alarmOn && rec.state == dark.property.Security.RecState.DELETED || after == total && !store.alarmOn);
        store.alarmOn = true;
        standIn("store", "register");
        g.ui.console.core.set("ai_ignore_player", "1");
        try {
            long unseen = offend("THEFT", manager);
            var scene = c.enforcement.incidents.get(unseen);
            t.need("invisible player produces no CCTV clip or identifying report",
                    scene != null && sec.recordsOf(unseen).isEmpty()
                            && scene.reports.stream().noneMatch(report -> report.suspect == c.me));
        } finally {
            g.ui.console.core.set("ai_ignore_player", "0");
        }
        // nothing about pressing a key raises stars: an unauthorized change unseen is no case
        System.out.println("    security log: " + sec.log.subList(Math.max(0, sec.log.size() - 6), sec.log.size()));
        relax();
    }

    // ------------------------------------------------------------------ cover (gamefixes: any 1-2 high block, round corners)
    static final int CF = dark.world.DevCity.FLOOR;
    /** Clears a working area of the court: air above the floor, nothing left from before. */
    static void clearArea(int x0, int z0, int x1, int z1) { for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = CF; y < CF + 4; y++) g.setBlock(x, y, z, 0); }
    /** Aims at a body's chest from wherever the camera is now (the aim button held), and fires up to n rounds; true on a hit. */
    static boolean shootAt(ItemStack gun, Npc target, int n) {
        float hp0 = target.hp; long hits0 = c.firearms.hits;
        for (int i = 0; i < n; i++) {
            gun.charges = Math.max(gun.charges, 3); g.player.cs.reload = 0;
            for (int k = 0; k < 12; k++) {   // the view settles on the target (lean and pop-up move the camera)
                float dx = target.x - g.controller.cx, dy = target.chestY() - g.controller.cy, dz = target.z - g.controller.cz;
                g.controller.camYaw = (float) Math.atan2(-dx, -dz);
                g.controller.camPitch = (float) Math.atan2(dy, Math.hypot(dx, dz));
                t.frames(1);
            }
            c.firearms.fire(g.player, g.controller.camYaw, g.controller.camPitch);
            t.frames(2);
            if (c.firearms.hits > hits0 || target.hp < hp0) return true;
        }
        return false;
    }
    static Npc holdTarget(float x, float z) {
        Npc n = npc("theo");
        if (!n.alive) g.ai.recoverDowned(n, x, CF, z);
        g.teleport(n, x, CF, z);
        n.arrestedUntil = g.state.minutes + 600;   // held where he stands (a custody hold keeps him still)
        n.hp = n.maxHp();
        return n;
    }
    static void enterCover(float px, float pz, float yaw) {
        if (c.cover.active()) c.cover.toggle(g.player);
        c.cover.approach = null;
        t.at(px, CF, pz, yaw);
        c.cover.toggle(g.player);
        for (int i = 0; i < 90 && !c.cover.active(); i++) t.frames(1);
        t.frames(6);
    }
    /** Slides along the cover (the strafe key) until the end on one side (+1 right of the wall's view, -1 left). */
    static void slideToEnd(int side) {
        var sp = c.cover.spot;
        for (int i = 0; i < 120; i++) {
            float lim = side > 0 ? sp.right() - 0.08f : -sp.left() + 0.08f;
            if (side > 0 ? c.cover.along >= lim : c.cover.along <= lim) break;
            // camera-relative: the wall's tangent (-nz, nx) as strafe/forward for the current camera yaw
            float tx = -sp.nz() * side, tz = sp.nx() * side, s = (float) Math.sin(g.controller.camYaw), co = (float) Math.cos(g.controller.camYaw);
            g.controller.in.forward = -s * tx - co * tz; g.controller.in.strafe = co * tx - s * tz;
            t.frames(1);
        }
        g.controller.in.forward = 0; g.controller.in.strafe = 0;
        t.frames(4);
    }
    static void coverInput() {
        CityChecks.daytime();
        relax();
        var keys = new astratto.platform.Input();
        var prefs = new rpg.Preferences();
        var tap = new rpg.Preferences.CoverTap();
        int alt = prefs.keys.get(rpg.Preferences.Action.COVER);
        int back = prefs.keys.get(rpg.Preferences.Action.BACK);
        keys.inject(alt, true); keys.inject(back, true); keys.endFrame();
        boolean chord = tap.poll(prefs, keys, 0.016f, false);
        keys.inject(back, false); keys.inject(alt, false); keys.endFrame();
        t.need("quick turn cannot also enter cover", !chord && !tap.poll(prefs, keys, 0.016f, false));
        keys.inject(alt, true); keys.endFrame();
        t.need("cover waits for release", !tap.poll(prefs, keys, 0.016f, false));
        keys.inject(alt, false); keys.endFrame();
        t.need("an open screen cancels a pending tap", !tap.poll(prefs, keys, 0.016f, true));
        float[] court = dark.world.DevCity.place("court").point("hangout");
        int x = (int)Math.floor(court[0]), z = (int)Math.floor(court[2]);
        clearArea(x - 6, z - 6, x + 6, z + 6);
        g.setBlock(x, CF, z - 2, rpg.world.Blocks.STONE);
        t.at(x + 0.5f, CF, z + 1.2f, 0);
        var in = g.controller.in;
        try {
            in.sprint = true; in.forward = 1;
            keys.inject(alt, true); keys.inject(alt, false); keys.endFrame();
            boolean enter = tap.poll(prefs, keys, 0.08f, false);
            t.need("a tap entirely between frames reaches the cover binding", enter);
            if (enter) c.cover.toggle(g.player);
            for (int frame = 1; frame <= 70; frame++) {
                t.frames(1);
                if (frame % 3 == 1) t.shot("cover-entry-" + frame);
            }
            t.need("low cover applies a crouch", g.player.sneaking && !g.player.sprinting);
            t.need("running to cover stays attached while sprint remains held", c.cover.active());
            t.shot("cover-input-sprint");
            in.sprint = false; in.forward = 0; t.frames(6);
            in.sprint = true; in.strafe = 1; t.frames(2);
            t.need("a fresh sprint leaves cover", !c.cover.active() && c.cover.approach == null);
        } finally {
            in.sprint = false; in.forward = in.strafe = 0;
            c.cover.cancel("test cleanup");
            g.setBlock(x, CF, z - 2, 0);
        }
    }

    /** Standalone court fixture. The player must be supported throughout a slide and a lean. */
    static void coverTerrain() {
        var court = dark.world.DevCity.place("court").point("hangout");
        int x = (int)court[0], z = (int)court[2];
        clearArea(x - 5, z - 3, x + 5, z + 4);
        for (int dx = -4; dx <= 4; dx++)
            for (int dy = 0; dy < 2; dy++)
                g.setBlock(x + dx, CF + dy, z, rpg.world.Blocks.BRICK);
        int ground = g.vox.block(x + 2, CF-1, z+1);
        g.setBlock(x + 2, CF-1, z+1, 0);
        g.setBlock(x - 2, CF+1, z+1, rpg.world.Blocks.CONCRETE);
        enterCover(x+0.5f, z+2.45f, 0);
        var wall = c.cover.spot;
        t.need("the court wall is reachable", wall != null && wall.cz() == z);
        if (wall != null) {
            t.need("the ledge and overhang bound the slide", wall.leftCells() == 1 && wall.rightCells() == 1);
            slideToEnd(-1);
            t.need("a drop is not an open corner", c.cover.active() && c.cover.corner() == 0 && g.player.x < x + 2);
            t.shot("cover-ledge");
            g.setBlock(x + 2, CF-1, z+1, ground);
            g.setBlock(x - 2, CF+1, z+1, 0);
            t.frames(2);
            t.need("restoring the footing reopens the wall", c.cover.active() && c.cover.spot.leftCells() + c.cover.spot.rightCells() == 8);
            if (c.cover.active()) {
                int sx = (int)g.player.x;
                int saved = g.vox.block(sx, CF-1, z+1);
                g.setBlock(sx, CF-1, z+1, 0);
                t.frames(2);
                t.need("removing support cancels cover after the voxel update", !c.cover.active());
                g.setBlock(sx, CF-1, z+1, saved);
            }
        }
        c.cover.cancel("end terrain check");
    }

    static void cover() {
        t.section("004 Cover");
        CityChecks.daytime();
        relax();
        float[] court = dark.world.DevCity.place("court").point("hangout");
        int ox = (int) Math.floor(court[0]), oz = (int) Math.floor(court[2]);
        clearArea(ox - 8, oz - 14, ox + 8, oz + 4);
        // Let the player recover from earlier collisions before attempting the draw.
        t.at(ox+.5f,CF,oz+1.2f,0);
        for(int i=0; i<180 && (g.player.reacting || g.player.ragdoll!=0); i++) t.frames(1);
        ItemStack issued=gun();
        String reason=c.loadout.draw(issued);
        t.frames(30);
        ItemStack gun=c.loadout.drawn();
        t.need("cover shooter retained the issued firearm"+(reason==null?"":" ("+reason+")"),
                gun!=null && issued!=null && gun.origin==issued.origin);
        if(gun==null || issued==null || gun.origin!=issued.origin) return;
        // 1: a single block one high - low cover, aimed fire over it hits a man beyond
        g.setBlock(ox, CF, oz - 2, rpg.world.Blocks.STONE);
        Npc target = holdTarget(ox + 0.5f, oz - 11.5f);
        t.frames(4);
        enterCover(ox + 0.5f, oz + 1.2f, 0);
        t.need("a single block one high is cover (low)", c.cover.active() && c.cover.spot.low());
        t.frames(60);
        float settledX = g.player.x, settledZ = g.player.z, drift = 0;
        for (int frame = 0; frame < 60; frame++) {
            t.frames(1);
            drift = Math.max(drift, (float) Math.hypot(g.player.x - settledX, g.player.z - settledZ));
        }
        t.need("idle cover settles without repeated corrective steps (drift " + drift + " m)", c.cover.active() && drift < 0.12f);
        g.controller.in.offDown = true;
        t.need("aimed fire from behind a one-high block hits the man beyond it", shootAt(gun, target, 4));
        t.shot("city-50-cover-low-aim");
        g.controller.in.offDown = false; t.frames(10);
        t.need("blind fire from low cover leaves over the top (the block takes none)", g.vox.block(ox, CF, oz - 2) == rpg.world.Blocks.STONE);
        c.cover.toggle(g.player);
        g.setBlock(ox, CF, oz - 2, 0);
        // 2: a single block two high - tall cover; leaning out past its edge, aimed fire hits a man off to the side
        g.setBlock(ox, CF, oz - 2, rpg.world.Blocks.STONE); g.setBlock(ox, CF + 1, oz - 2, rpg.world.Blocks.STONE);
        target = holdTarget(ox + 3.5f, oz - 11.5f);
        t.frames(4);
        enterCover(ox + 0.5f, oz + 1.2f, 0);
        t.need("a single block two high is cover (tall)", c.cover.active() && !c.cover.spot.low());
        slideToEnd(+1);
        g.controller.in.offDown = true;
        boolean hit2 = shootAt(gun, target, 4);
        t.shot("city-51-cover-pillar-lean");
        t.need("leaning out from a two-high pillar, aimed fire hits a man past its edge", hit2);
        g.controller.in.offDown = false; t.frames(6);
        t.need("the pillar takes none of the rounds", g.vox.block(ox, CF + 1, oz - 2) == rpg.world.Blocks.STONE && g.vox.block(ox, CF, oz - 2) == rpg.world.Blocks.STONE);
        c.cover.toggle(g.player);
        g.setBlock(ox, CF, oz - 2, 0); g.setBlock(ox, CF + 1, oz - 2, 0);
        // 3: round the corner of a wall three high and five wide - the man stands past its left end
        for (int x = ox - 2; x <= ox + 2; x++) for (int y = CF; y < CF + 3; y++) g.setBlock(x, y, oz - 2, rpg.world.Blocks.BRICK);
        target = holdTarget(ox - 5.5f, oz - 9.5f);
        t.frames(4);
        enterCover(ox + 0.5f, oz + 1.2f, 0);
        t.need("a wall is tall cover", c.cover.active() && !c.cover.spot.low());
        var ws = c.cover.spot;
        int toward = (target.x - ws.lineX()) * ws.tx() + (target.z - ws.lineZ()) * ws.tz() > 0 ? 1 : -1;   // the end nearer the man
        slideToEnd(toward);
        t.need("sliding along the wall reaches its end", toward > 0 ? c.cover.along >= ws.right() - 0.2f : c.cover.along <= -ws.left() + 0.2f);
        g.controller.in.offDown = true;
        boolean hit3 = shootAt(gun, target, 4);
        t.shot("city-52-cover-corner");
        t.need("round a corner: aimed fire from the wall's end hits the man past it", hit3);
        g.controller.in.offDown = false; t.frames(6);
        t.need("leaning out exposes the body past the edge (cover is not immunity)", Math.abs(c.cover.along) > (toward > 0 ? ws.rightEdge() : -ws.leftEdge()));
        // from the middle of the wall nothing goes through it: the muzzle stays behind the wall and the wall takes it
        g.controller.in.offDown = false; t.frames(10);
        g.controller.in.forward = 0; g.controller.in.strafe = 0;
        int mid = 0; for (int i = 0; i < 40 && Math.abs(c.cover.along) > 0.4f; i++) { var sp = c.cover.spot; float tx = -sp.nz() * -toward, tz = sp.nx() * -toward, s0 = (float) Math.sin(g.controller.camYaw), co = (float) Math.cos(g.controller.camYaw); g.controller.in.forward = -s0 * tx - co * tz; g.controller.in.strafe = co * tx - s0 * tz; t.frames(1); mid++; }
        g.controller.in.forward = 0; g.controller.in.strafe = 0; t.frames(3);
        t.need("in the middle of tall cover there is no corner to lean round", c.cover.corner() == 0 && c.cover.muzzle(g.player) == null);
        g.teleport(g.player, g.player.x, g.player.y, g.player.z);
        t.need("relocation immediately clears cover and its camera lean", !c.cover.active() && c.cover.approach == null && c.cover.lean() == 0);
        for (int x = ox - 2; x <= ox + 2; x++) for (int y = CF; y < CF + 3; y++) g.setBlock(x, y, oz - 2, 0);
        // the hold released
        target.arrestedUntil = 0;
        relax();
    }

    // ------------------------------------------------------------------ police arms and drawn weapons (gamefixes)
    static int stars() { return c.enforcement.hud()[0]; }
    static boolean carries(Npc n, String id) {
        if (n.eq.get(rpg.item.ItemDef.Slot.MAIN) != null && n.eq.get(rpg.item.ItemDef.Slot.MAIN).def.id.equals(id)) return true;
        for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (s.def.id.equals(id)) return true;
        return false;
    }
    static String inHand(Npc n) { var s = n.eq.get(rpg.item.ItemDef.Slot.MAIN); return s == null ? "nothing" : s.def.id; }
    /** An officer stood still in the open, a few metres in front of the player, facing them. */
    static Npc officerAhead(String key, float dist) {
        Npc o = npc(key);
        if (!o.alive) g.ai.recoverDowned(o, g.player.x, CF, g.player.z);
        float[] court = dark.world.DevCity.place("court").point("hangout");
        // up out of any chair first (a seated body is set back where it stood when it rises)
        if (o.seatFurniture != 0 || Float.isFinite(o.seatX)) g.ai.brain.seating.stand(o);
        for (int i = 0; i < 120 && o.riseSince >= 0; i++) t.frames(1);
        o.goal = rpg.ai.Brain.Goal.IDLE; o.fightTarget = 0; o.arrestedUntil = 0;
        // a fresh officer: no lead left over from an earlier scenario to turn away and follow up
        o.investigation = null; o.aware.clear();
        o.hunger = Math.min(o.hunger, 0.3f); o.fatigue = Math.min(o.fatigue, 0.3f);   // (and fed and rested: not about to leave for lunch)
        g.teleport(o, court[0], CF, court[2] - dist);
        t.frames(3);
        // the player stands where the officer can see them in the open (the first heading with a clear line and room to
        // stand), and the officer turns to them - whichever way the beat last had her facing, which could be a wall
        float px = o.x, pz = o.z + dist;
        for (int k = 0; k < 16; k++) {
            double h = k * Math.PI / 8;
            float cx = o.x + (float) Math.sin(h) * dist, cz = o.z + (float) Math.cos(h) * dist;
            int bx = (int) Math.floor(cx), bz = (int) Math.floor(cz), by = (int) Math.floor(CF);
            boolean room = !g.vox.solid(bx, by, bz) && !g.vox.solid(bx, by + 1, bz) && g.vox.solid(bx, by - 1, bz);
            if (room && g.vox.seeThrough(o.x, o.eyeY(), o.z, cx, CF + 1.3f, cz, 4) > 0.9f) { px = cx; pz = cz; break; }
        }
        o.yaw = o.wantYaw = (float) Math.atan2(-(px - o.x), -(pz - o.z));
        t.at(px, CF, pz, (float) Math.atan2(-(o.x - px), -(o.z - pz)));
        // the player has walked up to them: an officer on her beat stops a moment for someone who comes up to her
        o.lookAt = g.player.id; o.lookUntil = g.time + 4;
        g.controller.camPitch = 0;
        for (int i = 0; i < 30 && !g.ai.canSee(o, g.player); i++) t.frames(1);
        return o;
    }
    static void cleanSlate() {
        relax();
        g.controller.in.offDown = false;
        c.enforcement.pardon(c.me, "scenario reset");
        // the officers who were after the player stand down with the case
        for (Npc n : g.npcs) if (n.watch() && n.fightTarget == g.player.id) { n.fightTarget = 0; n.goal = rpg.ai.Brain.Goal.IDLE; n.nextThink = 0; }
        c.armsWatch.stage = 0; c.armsWatch.calledAt = -999;
        t.frames(10);
    }
    static void police() {
        t.section("004 Police arms and drawn weapons");
        CityChecks.daytime();
        cleanSlate();
        Npc o0 = npc("officer"); if (o0.goal == rpg.ai.Brain.Goal.FIGHT) { o0.goal = rpg.ai.Brain.Goal.IDLE; o0.fightTarget = 0; }
        c.policeArms.update(); t.frames(35); c.policeArms.update();
        // what they carry: real items, issued at fixture time
        boolean officers = true;
        for (String k : new String[]{"officer", "officer2", "townOfficer", "townOfficer2", "reserve1"}) officers &= carries(npc(k), "nightstick") && carries(npc(k), "pistol");
        t.need("every patrol officer carries a baton and a service pistol", officers);
        t.need("the sergeant carries a pump shotgun as well", carries(npc("sergeant"), "pump_shotgun") && carries(npc("sergeant"), "pistol"));
        boolean swat = true;
        for (String k : new String[]{"tactical1", "tactical2", "tactical3", "tactical4", "tactical5", "tactical6", "tactical7", "tactical8", "tactical9", "tactical10"}) swat &= carries(npc(k), "carbine_rifle");
        t.need("the tactical team carries carbines", swat);
        t.need("prison staff carry a baton only", carries(npc("prisonGuard"), "nightstick") && !carries(npc("prisonGuard"), "pistol"));
        t.need("on patrol the baton is in hand, not a gun", inHand(npc("officer")).equals("nightstick"));
        // escalation follows the threat, not the stars
        Npc o = officerAhead("officer", 8);
        t.need("an unarmed suspect is no lethal threat", !c.policeArms.lethal(g.player));
        c.policeArms.ready(o, g.player);
        t.need("against an unarmed suspect the baton stays in hand", inHand(o).equals("nightstick"));
        long serial = gun().origin;
        c.loadout.draw(byOrigin(serial)); t.frames(20);
        t.need("a suspect with a gun out is a lethal threat", c.policeArms.lethal(g.player));
        c.policeArms.ready(o, g.player);
        t.need("against a gun the officer draws the pistol", inHand(o).equals("pistol"));
        Npc sg = npc("sergeant");
        c.policeArms.ready(sg, g.player);
        t.need("the sergeant answers it with the shotgun", inHand(sg).equals("pump_shotgun"));
        relax();
        t.need("a holstered gun is no lethal threat (no shot fired lately)", !c.policeArms.lethal(g.player));
        c.policeArms.update(); t.frames(40); c.policeArms.update();
        t.need("the threat gone, the pistol goes back and the baton comes out", inHand(o).equals("nightstick") && carries(o, "pistol"));
        t.need("the sergeant's shotgun goes back in the pack", inHand(sg).equals("nightstick") && carries(sg, "pump_shotgun"));
        // an officer's firearm really fires and reloads from carried ammunition (the pistol brought out the way it is in
        // the street, at a gun shown; the test rounds go off at once, before anyone answers them, and the gun is put away after)
        c.loadout.draw(byOrigin(serial)); t.frames(20);
        c.policeArms.ready(o, g.player);
        o.goal = rpg.ai.Brain.Goal.IDLE; o.fightTarget = 0;
        ItemStack sidearm = o.eq.get(rpg.item.ItemDef.Slot.MAIN);
        var st = CityItems.GUNS.get("pistol");
        int boxes = o.count(st.ammo());
        long shots0 = c.firearms.shots;
        o.sheathed = false; o.cs.reload = 0;
        boolean fired = g.combat.shootCrossbow(o, o.yaw, 1.2f);   // (into the sky: nobody stands in the line)
        t.need("an officer's pistol fires (one round from its magazine)", fired && c.firearms.shots == shots0 + 1 && sidearm.charges == st.magazine() - 1);
        sidearm.charges = 0; o.cs.reload = 0;
        g.combat.shootCrossbow(o, o.yaw, 1.2f);
        t.need("empty, the officer reloads from what he carries (magazine full, that many rounds gone, the gun busy meanwhile)", sidearm.charges == st.magazine() && o.count(st.ammo()) == boxes - st.magazine() && o.cs.reload > 0.5f);
        // Hoodie, same thing with the pump: it's shells out his pocket now, not a box a pull
        c.policeArms.ready(sg, g.player); sg.goal = rpg.ai.Brain.Goal.IDLE; sg.fightTarget = 0; ItemStack pump = sg.eq.get(rpg.item.ItemDef.Slot.MAIN); var shells = CityItems.GUNS.get("pump_shotgun"); int had = sg.count(shells.ammo());
        sg.sheathed = false; sg.cs.reload = 0; if (t.need("the pump's in his hands", pump != null && pump.def.id.equals("pump_shotgun"))) { pump.charges = 0; g.combat.shootCrossbow(sg, sg.yaw, 1.2f); int in = pump.charges, left = sg.count(shells.ammo()); t.need("the sergeant loads real shells (" + in + " in, " + had + " to " + left + ")", in > 0 && in <= shells.magazine() && had - left == in); }
        cleanSlate(); c.policeArms.update(); t.frames(40); c.policeArms.update();
        // put away after a warning: settled, no star
        o = officerAhead("officer2", 7);
        long settled0 = c.armsWatch.settled;
        c.loadout.draw(byOrigin(serial)); t.frames(30);
        g.controller.snapTo((float) Math.PI / 2); t.frames(5);
        t.need("warned again on a fresh draw", c.armsWatch.stage == 1);
        relax(); t.frames(20);
        t.need("put away after the warning: settled, the officer acknowledges it and no star", c.armsWatch.stage == 0 && c.armsWatch.settled == settled0 + 1 && stars() == 0);
        t.frames(60 * 14);
        t.need("and nothing follows later", stars() == 0);
        cleanSlate();
        // a weapon held in view of an officer: told to put it away, a last warning, then the offence (1 star)
        o = officerAhead("officer", 7);
        long w0 = c.armsWatch.warnings, held0 = c.armsWatch.heldCalls;
        c.loadout.draw(byOrigin(serial)); t.frames(30);
        g.controller.snapTo((float) Math.PI / 2); t.frames(5);   // looking away: held, not aimed
        t.need("an officer who sees a gun out tells the player to put it away", c.armsWatch.stage == 1 && c.armsWatch.warnings == w0 + 1 && stars() == 0);
        Npc warner = (Npc) g.actor(c.armsWatch.officer);
        t.need("the order is said aloud (not drowned out by an idle remark)", warner != null && warner.speech != null && warner.speech.contains("gun away"));
        t.shot("city-53-police-warning");
        t.frames(60 * 7);
        if (c.armsWatch.stage != 2 && warner != null) System.out.printf("    (diag) last warning: stage=%d stars=%d officer=%s goal=%s why=%s sees=%s dist=%.1f watch=%d/%.1f armsAge=%.1f%n", c.armsWatch.stage, stars(), warner.name, warner.goal, warner.goalReason, g.ai.canSee(warner, g.player), warner.distTo(g.player), warner.watchTarget, warner.watchUntil - g.time, g.time - warner.armsAt);
        t.need("still out after the first warning: a last warning", c.armsWatch.stage == 2 && stars() == 0);
        t.frames(60 * 7);
        t.frames(60);
        t.need("still out after the last warning: the offence is called and the pursuit opens at one star", c.armsWatch.heldCalls == held0 + 1 && stars() == 1);
        // the suspect keeps the gun out (not pointed): held at gunpoint - the pistol drawn and on them, no shot
        java.util.function.LongSupplier policeShots = () -> { long s = 0; for (Npc n : g.npcs) if (n.watch()) s += c.firearms.firedBy.getOrDefault(n.id, 0L); return s; };
        long npcShots0 = policeShots.getAsLong(); var firedBefore = new java.util.HashMap<>(c.firearms.firedBy);
        boolean drew = false;
        for (int i = 0; i < 60 * 5; i++) { t.frames(1); drew |= inHand(o).equals("pistol"); if (i == 150) t.shot("city-55-police-gunpoint"); }
        t.need("a suspect who keeps a gun out is held at gunpoint: the officer draws the pistol", drew);
        if (policeShots.getAsLong() != npcShots0) for (var e : c.firearms.firedBy.entrySet()) if (!e.getValue().equals(firedBefore.get(e.getKey()))) System.out.println("    (diag) fired: " + (g.actor(e.getKey()) == null ? e.getKey() : g.actor(e.getKey()).name) + " x" + (e.getValue() - firedBefore.getOrDefault(e.getKey(), 0L)));
        t.need("and the police do not fire while the gun is not used (no automatic lethal force)", policeShots.getAsLong() == npcShots0);
        cleanSlate();
        // aimed at an officer: one star at once, no warnings
        o = officerAhead("townOfficer2", 9);
        long aim0 = c.armsWatch.aimedCalls;
        c.loadout.draw(byOrigin(serial)); t.frames(25);
        c.armsWatch.stage = 0;
        g.controller.in.offDown = true;
        for (int i = 0; i < 40 && c.armsWatch.aimedCalls == aim0; i++) {
            // an officer on her beat keeps walking: the player steps back into where she is looking
            if (!g.ai.canSee(o, g.player)) { float px = o.x - (float) Math.sin(o.yaw) * 6, pz = o.z - (float) Math.cos(o.yaw) * 6; t.at(px, CF, pz, (float) Math.atan2(-(o.x - px), -(o.z - pz))); }
            float dx = o.x - g.controller.cx, dy = o.chestY() - g.controller.cy, dz = o.z - g.controller.cz;
            g.controller.camYaw = (float) Math.atan2(-dx, -dz); g.controller.camPitch = (float) Math.atan2(dy, Math.hypot(dx, dz));
            t.frames(1);
        }
        t.need("a gun pointed at an officer is called at once (no warning first)", c.armsWatch.aimedCalls == aim0 + 1);
        for (int i = 0; i < 30 && stars() == 0; i++) t.frames(1);
        t.need("and the pursuit opens at one star (the officer's own fire is no offence)", stars() == 1);
        t.shot("city-54-police-aimed");
        // keeping it pointed at the officer: a standoff (dark.law.Standoff) - ordered to lower it, then, alone and the
        // gun still up after the fixed time, the officer fires (the other officers kept away: the lone officer's case)
        for (Npc other : g.npcs) if (other.watch() && other != o) { g.teleport(other, dark.world.DevCity.CITY0 + 6, CF, dark.world.DevCity.CITY0 + 6); other.duty = null; other.hunt = null; }
        long npcShots1 = c.firearms.shots;
        int shotAtFrame = -1;
        for (int i = 0; i < 60 * 25 && shotAtFrame < 0; i++) {
            float dx = o.x - g.controller.cx, dy = o.chestY() - g.controller.cy, dz = o.z - g.controller.cz;
            g.controller.camYaw = (float) Math.atan2(-dx, -dz); g.controller.camPitch = (float) Math.atan2(dy, Math.hypot(dx, dz));
            g.player.hp = g.player.maxHp();
            t.frames(1);
            if (c.firearms.shots > npcShots1) shotAtFrame = i;
        }
        System.out.printf("    (scenario) officer goal %s, in hand %s, first shot after %d frames; standoff %s %s started %d, outcome '%s', officer '%s' sees %s, d %.1f%n", o.goal, inHand(o), shotAtFrame,
                c.standoff.active(), c.standoff.state, c.standoff.started, c.standoff.outcome, o.lastOutcome, g.ai.canSee(o, g.player), o.distTo(g.player));
        t.need("a gun kept pointed at an officer is answered with fire after the standoff's fixed time, not before (" + String.format("%.1f s", shotAtFrame / 60f) + ")",
                shotAtFrame >= 0 && shotAtFrame / 60f >= dark.law.Standoff.DEADLINE_ONE - 2 && inHand(o).equals("pistol"));
        t.shot("city-56-police-fires");
        g.controller.in.offDown = false;
        g.player.hp = g.player.maxHp();
        cleanSlate();
        // a civilian's call brings an officer, who then does the same
        t.need("no stars left over", stars() == 0);
    }

    // ------------------------------------------------------------------ gore: destroyed, not only detached (gamefixes)
    static void gore() {
        t.section("004 Gore: parts destroyed by overwhelming force");
        var G = g.gore;
        float[] court = dark.world.DevCity.place("court").point("hangout");
        Npc v = holdTarget(court[0], court[2] - 4);
        t.frames(5);
        float max = v.maxHp();
        // the rule, exactly: how far past the tearing threshold the blow went decides between detached and destroyed
        G.healed(v);
        long sev0 = G.severs, obl0 = G.obliterated; int limbs0 = G.limbs.size();
        G.tear = 1;
        G.onHit(g.player, v, 1, max * 0.12f, rpg.item.ItemDef.DamageType.PIERCE, v.x, v.eyeY(), v.z, 0, -1, true);
        G.tear = 0;
        t.need("a charge that only just kills takes the head off whole (a part left lying)", G.lost(v, rpg.combat.Gore.Part.HEAD) && G.obliterated == obl0 && G.limbs.size() == limbs0 + 1);
        G.healed(v); t.frames(2);
        limbs0 = G.limbs.size();
        G.tear = 1;
        G.onHit(g.player, v, 1, max * 1.5f, rpg.item.ItemDef.DamageType.PIERCE, v.x, v.eyeY(), v.z, 0, -1, true);
        G.tear = 0;
        t.need("an overwhelming charge destroys the head: gone, nothing left lying", G.lost(v, rpg.combat.Gore.Part.HEAD) && G.obliterated == obl0 + 1 && G.limbs.size() == limbs0);
        G.healed(v); t.frames(2);
        long sev1 = G.severs;
        G.onHit(g.player, v, 1, max * 1.5f, rpg.item.ItemDef.DamageType.PIERCE, v.x, v.eyeY(), v.z, 0, -1, true);
        t.need("a round that does not tear (a pistol) takes nothing off, however hard", !G.lost(v, rpg.combat.Gore.Part.HEAD) && G.severs == sev1);
        G.healed(v); t.frames(2);
        // in play: a sergeant's shotgun fired point blank at a man's head
        Npc sg = npc("sergeant");
        if (sg.seatFurniture != 0 || Float.isFinite(sg.seatX)) g.ai.brain.seating.stand(sg);
        for (int i = 0; i < 120 && sg.riseSince >= 0; i++) t.frames(1);
        g.teleport(sg, v.x, CF, v.z + 1.6f);
        t.frames(3);
        c.policeArms.fired(v);
        c.policeArms.ready(sg, v);
        ItemStack sh = sg.eq.get(rpg.item.ItemDef.Slot.MAIN);
        t.need("the sergeant has the shotgun in hand", sh != null && sh.def.id.equals("pump_shotgun"));
        t.at(v.x + 5.5f, CF, v.z + 0.3f, (float) Math.atan2(5.5f, 0.3f));
        g.controller.camYaw += 0.32f; g.controller.camPitch = -0.12f;   // the man left of the player's body, in clear view
        v.hp = Math.max(1, v.maxHp() * 0.2f);
        v.arrestedUntil = 0;   // (a man in custody is not shot)
        long obl1 = G.obliterated, sev2 = G.severs;
        float yaw = (float) Math.atan2(-(v.x - sg.x), -(v.z - sg.z)), pitch = (float) Math.atan2(v.eyeY() - sg.eyeY(), Math.hypot(v.x - sg.x, v.z - sg.z));
        sg.yaw = sg.wantYaw = yaw; sg.sheathed = false; sg.cs.reload = 0; sg.cs.aim = 1;
        long fh0 = c.firearms.hits, sh0 = c.firearms.shots; float hpb = v.hp;
        boolean ok = false;
        for (int i = 0; i < 90 && !ok; i++) {   // the gun comes up first (arms ready), then the trigger
            v.vx = v.vz = 0; v.nextThink = g.time + 1;   // (he stands where he is for the shot)
            g.teleport(sg, v.x, CF, v.z + 1.6f);
            yaw = (float) Math.atan2(-(v.x - sg.x), -(v.z - sg.z)); pitch = (float) Math.atan2(v.eyeY() - sg.eyeY(), Math.hypot(v.x - sg.x, v.z - sg.z));
            sg.yaw = sg.wantYaw = yaw; sg.sheathed = false;
            sg.goal = rpg.ai.Brain.Goal.FIGHT; sg.fightTarget = v.id;   // (in a fight with him: the gun stays out)
            c.policeArms.ready(sg, v);
            ok = g.combat.shootCrossbow(sg, yaw, pitch);
            if (!ok) t.frames(1);
        }
        t.frames(2);
        // on the victim, not the bloody crowd
        for (Npc o : g.npcs) if (o != v && o != sg && o.alive && o.loaded && Math.hypot(o.x - v.x, o.z - v.z) < 9) g.teleport(o, v.x + 22, CF, v.z + 14);
        // the fog's a ring round the player: leave them on the far side of town and all you photograph is fog
        System.out.printf("    (gore) the player was %.0f m off%n", g.player.distTo(v));
        g.teleport(g.player, v.x + 6, CF, v.z + .5f);
        // from a side that isn't inside a fucking wall
        t.drawAll = true;
        for (int k = 0; k < 16; k++) {
            float ang = 2.45f + k * .3927f, rx = v.x + (float) Math.sin(ang) * 2.7f, rz = v.z + (float) Math.cos(ang) * 2.7f;
            g.reviewCam = new float[]{rx, CF + 1.7f, rz, v.x, CF + .9f, v.z};
            if (!g.vox.solid((int) Math.floor(rx), (int) Math.floor(CF + 1.7f), (int) Math.floor(rz)) && g.vox.sight(rx, CF + 1.7f, rz, v.x, CF + 1.2f, v.z)) break;
        }
        System.out.printf("    (gore) victim at %.1f %.1f %.1f, floor %d, camera %.1f %.1f%n", v.x, v.y, v.z, CF, g.reviewCam[0], g.reviewCam[2]);
        t.frames(3);
        t.shot("city-57-gore-destroyed");
        t.frames(8);
        t.shot("city-58-gore-after");
        t.frames(70); t.shot("city-58-gore-down"); g.reviewCam = null; t.drawAll = false;
        System.out.printf("    (scenario) point-blank shotgun: target %s, head lost %s, destroyed %d, detached %d%n", v.alive ? "alive" : "dead", G.lost(v, rpg.combat.Gore.Part.HEAD), G.obliterated - obl1, (G.severs - sev2) - (G.obliterated - obl1));
        t.need("a point-blank shotgun blast to the head destroys it", G.obliterated > obl1 && G.lost(v, rpg.combat.Gore.Part.HEAD));
        // put back as they were
        c.policeArms.forget(v.id);
        c.policeArms.update(); t.frames(30); c.policeArms.update();
        G.healed(v);
        g.ai.recoverDowned(v, court[0], CF, court[2] - 4);
        v.arrestedUntil = 0;
        c.enforcement.pardon(c.me, "scenario reset");
    }

    // ------------------------------------------------------------------ broken shelves break into pieces (gamefixes)
    static void shelves() {
        t.section("004 Broken furniture breaks into pieces");
        var shelf = dark.world.CityFixtures.FURNITURE.get("store/Store shelves");
        t.need("the store's shelves to test with", shelf != null && shelf.exists());
        if (shelf == null) return;
        var W = g.wreckage;
        int shards0 = W.shards.size(), wrecked0 = W.wrecked;
        float cx = shelf.x, cy = shelf.floor + Math.max(1, shelf.h) * 0.5f, cz = shelf.z;
        float[] st = inside(shelf, "store");
        // stepped back a couple of metres (into the aisle) to see the whole of it
        { float ox = st[0] - shelf.x, oz = st[1] - shelf.z, ol = (float) Math.max(0.01, Math.hypot(ox, oz));
          for (float back = 2.5f; back > 0; back -= 0.5f) { float bx = st[0] + ox / ol * back, bz = st[1] + oz / ol * back;
            if (!g.vox.solid((int) Math.floor(bx), dark.world.DevCity.FLOOR, (int) Math.floor(bz)) && !g.vox.solid((int) Math.floor(bx), dark.world.DevCity.FLOOR + 1, (int) Math.floor(bz))) { st = new float[]{bx, bz}; break; } } }
        t.at(st[0], dark.world.DevCity.FLOOR, st[1], (float) Math.atan2(-(cx - st[0]), -(cz - st[1])));
        g.controller.camPitch = -0.1f;
        float ddx = cx - st[0], ddz = cz - st[1], dl = (float) Math.max(0.01, Math.hypot(ddx, ddz));
        for (int i = 0; i < 400 && W.wrecked == wrecked0; i++) {
            Object[] hit = W.ray(st[0], cy, st[1], ddx / dl, 0, ddz / dl, 8);
            if (hit == null) hit = W.ray(cx, cy + 3, cz, 0, -1, 0, 6);
            if (hit == null) break;
            W.strike(shelf, (int) hit[2], cx, cy, cz, 30, ddx / dl, 0, ddz / dl, rpg.item.ItemDef.DamageType.BLUNT, null);
        }
        t.frames(3);
        t.need("battered long enough, the shelves come apart", W.wrecked > wrecked0);
        float biggest = 0; int pieces = 0, i = 0;
        for (var sh : W.shards) { if (i++ < shards0) continue; pieces++; biggest = Math.max(biggest, Math.max(sh.sx, Math.max(sh.sy, sh.sz))); }
        System.out.printf("    (scenario) %d pieces, the largest %.2f m%n", pieces, biggest);
        t.need("they break into pieces no longer than " + rpg.objects.Wreckage.MAX_PIECE + " m (no whole panels or boards thrown out)", pieces > 0 && biggest <= rpg.objects.Wreckage.MAX_PIECE + 0.01f);
        t.frames(4);
        t.shot("city-59-shelves-breaking");
        t.frames(40);
        t.shot("city-59-shelves-broken");
        W.restore(shelf);
        t.need("put back for the rest of the run", shelf.exists() && !W.damaged(shelf));
    }

    // ------------------------------------------------------------------ reported spots (gamefixes: 187 4 191, 239 4 239)
    /** The interface sound set (Asset Queue) and the store alarm's bell: every bank loads, and a pickup's cue follows its kind. */
    static void audio() {
        t.section("004 Interface sounds");
        if (g.sfx == null) { t.need("a sound system to test with", false); return; }
        java.util.List<String> missing = new java.util.ArrayList<>();
        for (String f : new String[]{"gui_down", "gui_switch", "gui_up", "map_popup", "text_popup", "wanted_identifieradded", "foodpickup",
                "illegalpickup", "menu_error", "menu_info", "menu_select", "moneypickup", "weaponpickup", "checkpoint", "game_notification",
                "click_list", "inventory_moveitem", "menu_tab_switch", "open_map", "phone_ring", "textmessage1", "wantedheat_text", "deathmusic", "pausemenu_open", "pausemenu_close", "initial_login"}) if (!g.sfx.has("ui." + f)) missing.add(f);
        t.need("all twenty-six interface recordings load (" + (missing.isEmpty() ? "none missing" : "missing " + missing) + ")", missing.isEmpty());
        t.need("the alarm bell loads (security.alarm)", g.sfx.has("security.alarm"));
        java.util.function.Function<rpg.item.ItemDef, String> cue = d -> CityItems.pickupCue(c, new rpg.item.ItemStack(d, 1));
        rpg.item.ItemStack hot = new rpg.item.ItemStack(CityItems.SODA, 1); hot.markStolen(1);
        System.out.println("    (scenario) pistol " + cue.apply(gun().def) + ", rounds " + cue.apply(CityItems.PISTOL_AMMO) + ", bat " + cue.apply(CityItems.BAT)
                + ", cash " + cue.apply(rpg.item.Items.COINS) + ", soda " + cue.apply(CityItems.SODA) + ", hot goods " + cue.apply(CityItems.HOT_GOODS)
                + ", a stolen soda " + CityItems.pickupCue(c, hot));
        t.need("weapons and ammunition pick up with the weapon sound", "weaponpickup".equals(cue.apply(gun().def)) && "weaponpickup".equals(cue.apply(CityItems.PISTOL_AMMO)) && "weaponpickup".equals(cue.apply(CityItems.BAT)));
        t.need("cash with the money sound, food with the food sound", "moneypickup".equals(cue.apply(rpg.item.Items.COINS)) && "foodpickup".equals(cue.apply(CityItems.SODA)));
        t.need("contraband and anything stolen with the illegal sound (it outranks the item's kind)", "illegalpickup".equals(cue.apply(CityItems.HOT_GOODS)) && "illegalpickup".equals(CityItems.pickupCue(c, hot)));
        t.need("the city routes pickups through the cue", g.sfx.pickupCue != null);
        // the gun sound audit: every bank a gun calls on exists, each action cycles with its own sound, and each reload's
        // recording is fitted to the reload (it ends when the gun is ready, not after)
        java.util.List<String> gunMissing = new java.util.ArrayList<>(), misfit = new java.util.ArrayList<>();
        for (var m : dark.item.Guns.MODELS.values()) {
            for (String b : new String[]{m.sound(), dark.combat.Firearms.reloadSound(m), "gun.draw", "gun.dry", m.sound() + ".suppressed"}) if (!g.sfx.has(b) && !gunMissing.contains(b)) gunMissing.add(b);
            if (m.mode() == dark.item.Guns.Mode.PUMP || m.mode() == dark.item.Guns.Mode.BOLT) { String cy = dark.combat.Firearms.cycleSound(m); if (!g.sfx.has(cy) && !gunMissing.contains(cy)) gunMissing.add(cy); }
            if (m.cls().reload != dark.item.Guns.Reload.SHELLS) {
                float len = dark.combat.Firearms.RELOAD_SECONDS.get(dark.combat.Firearms.reloadSound(m)), heard = len / dark.combat.Firearms.reloadRate(m, m.reload());
                if (heard > m.reload() * 1.12f) misfit.add(m.id() + " " + String.format("%.2f/%.2f", heard, m.reload()));
            }
        }
        t.need("every gun's shot, reload, draw and cycle sound exists (" + (gunMissing.isEmpty() ? "none missing" : "missing " + gunMissing) + ")", gunMissing.isEmpty());
        t.need("a bolt rifle works its bolt, a lever gun its lever, a shotgun its pump", "gun.bolt".equals(dark.combat.Firearms.cycleSound(dark.item.Guns.model(rpg.item.Items.find("rifle"))))
                && "gun.lever".equals(dark.combat.Firearms.cycleSound(dark.item.Guns.model(rpg.item.Items.find("lever_carbine")))) && "gun.pump".equals(dark.combat.Firearms.cycleSound(dark.item.Guns.model(rpg.item.Items.find("pump_shotgun")))));
        t.need("no reload sound runs on after the gun is ready (" + (misfit.isEmpty() ? "all fitted" : misfit) + ")", misfit.isEmpty());
        // the wanted cue: heard on each star gained
        Npc o = officerAhead("officer", 7);
        long played0 = g.sfx.played;
        // Supply the witnessed offence directly. This check exercises the cue
        // after a report, while the warning scenario exercises acquiring sight.
        g.law.witnessedBrandishing(o, o.id, g.state.newRequestId());
        t.frames(10);
        t.need("a star gained is heard (" + stars() + " stars, " + (g.sfx.played - played0) + " sounds played)", stars() > 0 && g.sfx.played > played0);
        cleanSlate();
    }

    /** One melee blow with a weapon in the player's hand, at a resident in front: how long it took, the damage, the shove. */
    /** The nearest street-level spot from (x, z) with floor underfoot and nothing solid (or furniture) up to head height within r metres. */
    static float[] openGround(float x, float z, int r) {
        int fy = (int) Math.floor(CF);
        for (int ring = 0; ring < 40; ring++) for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
            int cx = (int) Math.floor(x) + dx, cz = (int) Math.floor(z) + dz;
            boolean ok = g.vox.solid(cx, fy - 1, cz);
            for (int ax = -r; ax <= r && ok; ax++) for (int az = -r; az <= r && ok; az++)
            { ok = g.vox.solid(cx + ax, fy - 1, cz + az);   // floor all round, not a drop beside it
                for (int ay = 0; ay <= 2 && ok; ay++) ok = !g.vox.solid(cx + ax, fy + ay, cz + az) && g.objects.furnitureAt(cx + ax, fy + ay, cz + az) == null; }
            if (ok) return new float[]{cx + 0.5f, cz + 0.5f};
        }
        return null;
    }
    static float[] blow(Npc v, rpg.actor.Actor.Combat.Move move, String shotPrefix) {
        var p = g.player;
        // a clean exchange: neither is mid-blow, reeling or guarding, and the target is not fighting back
        p.cs.cancel(); p.cs.staggered = 0; p.cs.blocking = false; p.reacting = false;
        v.cs.cancel(); v.cs.staggered = 0; v.cs.blocking = false; v.fightTarget = 0; v.goal = rpg.ai.Brain.Goal.IDLE; v.hunt = null;
        v.provokedUntil = 0; if (v.cs.lastAttacker == p.id) v.cs.lastAttacker = 0; v.arrestedUntil = 0;
        // (a hard blow can throw them up onto something: back on the street, where the player stands)
        if (Math.abs(v.y - CF) > 0.1f) { g.teleport(v, v.x, CF, v.z); v.vx = v.vz = 0; t.frames(1); }
        c.enforcement.pardon(c.me, "scenario reset");
        t.frames(2);
        v.hp = v.maxHp(); p.stamina = p.maxStamina(); p.sheathed = false; p.sheatheAt = g.time - 5; p.armsUsedAt = g.time - 5;
        // square up to them where they stand now, at the weapon's reach
        // (beside a counter or a wall the spot in front may be taken: the next way round them is tried, so the blow is
        // always thrown from within the weapon's reach)
        { float d = Math.min(1.2f, p.main() == null ? 0.9f : p.main().reach * 0.85f), yaw0 = (float) Math.atan2(-(v.x - p.x), -(v.z - p.z));
          float reach = p.main() == null ? 1 : p.main().reach;
          for (int k = 0; k < 8; k++) {
              float yaw = yaw0 + (float) (k * Math.PI / 4);
              float sx = v.x + (float) Math.sin(yaw) * d, sz = v.z + (float) Math.cos(yaw) * d;
              t.at(sx, CF, sz, yaw); g.controller.camPitch = 0; v.wantYaw = yaw + (float) Math.PI; t.frames(1);
              if (Math.hypot(v.x - p.x, v.z - p.z) < reach * 0.95f) break;
          }
          // (the placement lets the world settle a moment: faced again at where they stand now)
          g.controller.snapTo((float) Math.atan2(-(v.x - p.x), -(v.z - p.z))); g.controller.camPitch = 0; t.frames(1); }

        // the sparring ground kept clear: nobody else stands in a wide swing's arc (a bat caught a bystander at the elbow)
        for (Npc o : g.npcs) if (o != v && o.alive && (Math.hypot(o.x - v.x, o.z - v.z) < 3 || Math.hypot(o.x - p.x, o.z - p.z) < 3)) {
            float ax = o.x - v.x, az = o.z - v.z, l = Math.max(0.1f, (float) Math.hypot(ax, az));
            g.teleport(o, v.x + ax / l * 6, o.y, v.z + az / l * 6); o.vx = o.vz = 0;
        }
        t.frames(1);
        float hp0 = v.hp, x0 = v.x, y0 = v.y, z0 = v.z; double t0 = g.time; float px0 = p.x, pz0 = p.z;
        long sounds0 = g.sfx == null ? 0 : g.sfx.played;
        p.sheathed = false; p.sheatheAt = g.time - 5; p.throwAt = -9;
        boolean began = g.combat.attack(p, false, move);
        if (!began) System.out.printf("      (diag) refused: sheathed %s ready %s alive %s busy %s phase %s blocking %s reacting %s carrying %s traversal %s stamina %.0f main %s%n", p.sheathed, g.combat.armsReady(p), p.alive, p.cs.busy(), p.cs.phase, p.cs.blocking, p.reacting, g.carrying.busy(p), g.traversal.busy(p), p.stamina, p.main());
        float landX = x0, landZ = z0;

        for (int i = 0; i < 150 && began && p.cs.phase != rpg.actor.Actor.Combat.Phase.IDLE; i++) {
            // the target stands its ground until the blow lands (the AI would otherwise walk it out of reach); then it is free
            if (v.hp >= hp0) { g.teleport(v, x0, y0, z0); v.vx = v.vz = 0; v.nextThink = g.time + 1; v.cs.blocking = false; v.cs.dodgeT = 0; v.cs.iframes = 0; if (v.cs.phase != rpg.actor.Actor.Combat.Phase.IDLE) v.cs.cancel(); } else if (landX == x0 && landZ == z0) { landX = v.x; landZ = v.z; }
            if (shotPrefix != null && (i == 1 || i == 4 || i == 7 || i == 10 || i == 13)) {
                // photographed from the side, the camera turned only for the picture (the swing follows the camera)
                float cy0 = g.controller.camYaw, cp0 = g.controller.camPitch;
                g.controller.camYaw = cy0 + 1.35f; g.controller.camPitch = -0.12f; g.controller.syncCamera();
                t.shot(shotPrefix + "-f" + String.format("%02d", i));
                g.controller.camYaw = cy0; g.controller.camPitch = cp0; g.controller.syncCamera();
            }
            t.frames(1);
        }
        double took = g.time - t0;
        if (hp0 <= v.hp) System.out.printf("      (diag) no damage: began %s, distance %.2f, reach %.2f, height apart %.2f, player phase %s, target goal %s%n", began, Math.hypot(v.x - p.x, v.z - p.z), p.main() == null ? 0 : p.main().reach, v.y - p.y, p.cs.phase, v.goal);
        t.frames(6);
        float moved = hp0 > v.hp ? (float) Math.hypot(v.x - x0, v.z - z0) : 0;
        return new float[]{began ? 1 : 0, (float) took, hp0 - v.hp, moved, g.sfx == null ? 0 : g.sfx.played - sounds0};
    }

    /** The five melee weapons each fight in their own way (gamefixes: every melee weapon must feel different). */
    static void melee() {
        t.section("004 Melee weapons");
        CityChecks.daytime();
        cleanSlate();
        ItemDef[] ws = {CityItems.KNIFE, CityItems.NIGHTSTICK, CityItems.POOL_CUE, CityItems.BAT, CityItems.AXE};
        java.util.Set<String> signatures = new java.util.HashSet<>();
        float[] cycle = new float[ws.length];
        boolean styled = true;
        for (int i = 0; i < ws.length; i++) {
            var st = rpg.combat.MeleeStyle.of(ws[i]);
            if (st == null) { styled = false; continue; }
            cycle[i] = st.light()[0] + st.light()[1] + st.light()[2];
            signatures.add(java.util.Arrays.toString(st.light()) + java.util.Arrays.toString(st.pattern()) + st.swing() + st.swingPitch() + st.layer());
        }
        t.need("each of the five melee weapons has its own style (" + signatures.size() + " distinct)", styled && signatures.size() == ws.length);
        boolean ordered = true;
        for (int i = 1; i < ws.length; i++) ordered &= cycle[i] > cycle[i - 1];
        t.need("from the knife to the axe each light blow takes longer: knife, baton, cue, bat, axe " + java.util.Arrays.toString(cycle), ordered);
        // the combos, read from the move selection itself
        java.util.Map<String, String> combos = new java.util.LinkedHashMap<>();
        // sparring on open ground (the partner is brought to wherever the player stands): a bat's wide swing next to a
        // wall meets the wall first, and a step off a kerb drops the player out of reach
        { float[] open = openGround(g.player.x, g.player.z, 3); if (open != null) { t.at(open[0], CF, open[1], g.player.yaw); t.frames(2); } }
        Npc v = officerAhead("contact", 1.1f);
        v.hp = v.maxHp();
        // a sparring check: every mind is held still (the target stands, nobody answers the blows), the bodies and the
        // combat itself run as ever
        g.ui.console.core.set("ai_disabled", "1");
        java.util.Map<String, float[]> heavies = new java.util.LinkedHashMap<>();
        for (ItemDef d : ws) {
            ItemStack w = new ItemStack(d, 1); g.state.mint(d, 1);
            g.player.eq.set(ItemDef.Slot.MAIN, w); g.player.sheathed = false;
            g.player.cs.combo = 0;
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < 4; k++) sb.append(rpg.combat.CombatSystem.lightMove(g.player, false)).append(k < 3 ? " " : "");
            combos.put(d.id, sb.toString());
            g.player.cs.combo = 0;
            // a heavy blow at reach, the swing photographed on frames 1, 4, 7, 10, 13
            officerAhead("contact", Math.min(1.2f, d.reach * 0.85f));
            // The four light inputs above are deliberately exercised too; reset their damage and flinch before measuring
            // the heavy move so one weapon's combo cannot leave the shared sparring partner down for the next weapon.
            v.restore(); v.alive = true; v.reacting = false; v.fightTarget = 0; v.cs.cancel(); v.cs.staggered = 0;
            v.cs.iframes = 0; v.cs.dodgeT = 0; v.cs.hitstop = 0; v.cs.lastHurt = -99;
            boolean shoot = d == CityItems.BAT || d == CityItems.POOL_CUE;
            float[] r = blow(v, rpg.actor.Actor.Combat.Move.HEAVY, shoot ? "city-62-melee-" + d.id : null);
            heavies.put(d.id, r);
            System.out.printf("    (scenario) %-10s combo [%s]  heavy: began %s, %.2f s, %.1f damage, moved %.2f m, %d sounds%n", d.id, combos.get(d.id), r[0] > 0, r[1], r[2], r[3], (int) r[4]);
            if (g.player.eq.get(ItemDef.Slot.MAIN) == w) { g.player.eq.set(ItemDef.Slot.MAIN, null); g.state.burn(d, 1); }
            c.enforcement.pardon(c.me, "scenario reset");
        }
        t.need("the knife slashes twice and then stabs", combos.get("knife").startsWith("LIGHT_R LIGHT_L THRUST"));
        t.need("the pool cue jabs with its tip twice, then sweeps", combos.get("pool_cue").startsWith("THRUST THRUST LIGHT_R"));
        t.need("the bat and the baton swing forehand and backhand", combos.get("bat").startsWith("LIGHT_R LIGHT_L") && combos.get("nightstick").startsWith("LIGHT_R LIGHT_L"));
        boolean all = true; for (float[] r : heavies.values()) all &= r[0] > 0 && r[2] > 0;
        t.need("every weapon's heavy blow lands and does damage", all);
        t.need("a heavy bat swing takes far longer than a heavy knife stab", heavies.get("bat")[1] > heavies.get("knife")[1] * 1.5f);
        t.need("the bat's blow rings: its own sound on top of the body's (" + (int) heavies.get("bat")[4] + " sounds vs the knife's " + (int) heavies.get("knife")[4] + ")", heavies.get("bat")[4] > heavies.get("knife")[4]);
        // the cue is fragile: a hard blow can snap it (the item gone, accounted for)
        long snapped0 = g.combat.snapped;
        ItemStack cue = new ItemStack(CityItems.POOL_CUE, 1); g.state.mint(CityItems.POOL_CUE, 1);
        g.player.eq.set(ItemDef.Slot.MAIN, cue);
        int swings = 0;
        for (; swings < 40 && g.combat.snapped == snapped0; swings++) { officerAhead("contact", 1.2f); blow(v, rpg.actor.Actor.Combat.Move.HEAVY, null); c.enforcement.pardon(c.me, "scenario reset"); }
        boolean gone = g.player.eq.get(ItemDef.Slot.MAIN) == null;
        if (!gone && g.player.eq.get(ItemDef.Slot.MAIN) == cue) { g.player.eq.set(ItemDef.Slot.MAIN, null); g.state.burn(CityItems.POOL_CUE, 1); }
        t.need("a pool cue can snap on a hard blow, and is gone from the hand (" + swings + " heavy blows)", g.combat.snapped > snapped0 && gone);
        t.need("the knife, the bat and the axe never snap", rpg.combat.MeleeStyle.of(CityItems.KNIFE).snap() == 0 && rpg.combat.MeleeStyle.of(CityItems.BAT).snap() == 0 && rpg.combat.MeleeStyle.of(CityItems.AXE).snap() == 0);
        g.ui.console.core.set("ai_disabled", "0");
        v.hp = v.maxHp(); v.fightTarget = 0; v.goal = rpg.ai.Brain.Goal.IDLE;
        cleanSlate();
    }

    /**
     * Nobody stands around (gamefixes): the city runs a hundred seconds at mid-morning and each resident is sampled every
     * second. Anyone awake, free and not seated, talking, asleep or in custody must not keep one spot (within 0.6 m) for
     * longer than a beat allows; the workplaces stay staffed while their people move between stations.
     */
    static void weatherResponse() {
        t.section("009 Weather and routines");
        fresh();
        CityChecks.daytime();
        var wx=g.timeSystem.weather;
        float rain=wx.rain;
        var visitor=g.npcs.stream().filter(n->n.loaded && n.alive && n.routine!=null && n.routine.visitor!=null
                && !n.watch() && !n.combatant() && n.duty==null && n.hunt==null && !n.asleep()).findFirst().orElse(null);
        t.need("an awake visitor is available",visitor!=null);
        if (visitor==null) return;
        float x=visitor.x,y=visitor.y,z=visitor.z;
        float[] at=dark.world.DevCity.place("court").point("hangout");
        try {
            g.teleport(visitor,at[0],CF,at[2]);
            wx.rain=1;
            g.ai.brain().think(visitor);
            t.need("a visitor outdoors considers shelter in heavy rain "+visitor.scores,
                    visitor.scores.stream().anyMatch(s->s.contains("SHELTER")));
            Npc patrol=npc("officer");
            g.ai.brain().think(patrol);
            t.need("rain leaves patrol on duty",patrol.scores.stream().noneMatch(s->s.contains("SHELTER")));
        } finally {
            wx.rain=rain;
            g.teleport(visitor,x,y,z);
            visitor.nextThink=0;
        }
    }

    static void life() {
        t.section("004 Residents keep busy");
        CityChecks.daytime();
        cleanSlate();
        // well away, so the player draws no one's attention
        float[] home = dark.world.DevCity.place("court").point("hangout");
        t.at(home[0] + 60, CF, home[2] + 60, 0);
        java.util.Map<Long, float[]> anchor = new java.util.HashMap<>();
        java.util.Map<Long, Double> since = new java.util.HashMap<>(), longest = new java.util.HashMap<>();
        java.util.Map<Long, String> longestDoing = new java.util.HashMap<>();
        int samples = 0, staffedSamples = 0, staffedOk = 0;
        java.util.Set<String> unstaffedSeen = new java.util.HashSet<>();
        long beats0 = c.life.workBeats + c.life.leisureBeats;
        int duration = Math.max(100, Integer.getInteger("city.residentSeconds", 100));
        System.out.printf("    Visitor seed %d, sampling %d seconds%n", Long.getLong("city.visitorSeed", 0x50505L), duration);
        for (int sec = 0; sec < duration; sec++) {
            if (duration == 100) t.frames(60);
            else t.run(1);
            samples++;
            for (Npc n : g.npcs) {
                if (!n.alive || !n.loaded || n.routine == null || n.asleep() || g.law.inCustody(n)) { anchor.remove(n.id); continue; }   // offstage: nobody sees them stand
                boolean excused = n.seatFurniture != 0 || Float.isFinite(n.seatX) || n.goal == rpg.ai.Brain.Goal.SLEEP || n.goal == rpg.ai.Brain.Goal.SOCIALIZE
                        || n.goal == rpg.ai.Brain.Goal.HELD || n.speechUntil > g.time || n.goal == rpg.ai.Brain.Goal.WATCH;
                float[] a = anchor.get(n.id);
                if (excused || a == null || Math.hypot(n.x - a[0], n.z - a[1]) > 0.6f) { anchor.put(n.id, new float[]{n.x, n.z}); since.put(n.id, g.time); continue; }
                double still = g.time - since.get(n.id);
                if (still > longest.getOrDefault(n.id, 0.0)) {
                    // A visitor can depart before the sample finishes. Capture the observation
                    // at its peak so departed visitors count and later activity cannot overwrite it.
                    longest.put(n.id, still);
                    String detail = n.name + " (" + n.goal + " / " + n.routine.doing + ")";
                    if (still > 95) detail += String.format(" %d s at (%.1f, %.1f, %.1f), beat '%s' to (%.1f, %.1f), post %s, outcome %s",
                            Math.round(still), n.x, n.y, n.z, n.routine.beat, n.routine.beatX, n.routine.beatZ, n.routine.postPlace, n.lastOutcome);
                    longestDoing.put(n.id, detail);
                }
            }
            for (String id : new String[]{"store", "diner"}) {
                var st = c.stores.get(id); if (st == null) continue; staffedSamples++;
                if (c.staffed(st)) { staffedOk++; continue; }
                if (unstaffedSeen.add(id)) for (long sid : c.staffOf(st)) if (g.actor(sid) instanceof Npc sn) System.out.printf("    (diag) %s unstaffed at %.1fh: %s goal %s doing '%s' at (%.1f, %.1f) inside %s shift %s outcome %s%n", id, (double) g.state.hourOfDay(), sn.name, sn.goal, sn.routine == null ? "-" : sn.routine.doing, sn.x, sn.z, dark.world.DevCity.place(id.equals("store") ? "store" : id).inside(sn.x, sn.z), sn.routine != null && sn.routine.onShift(g.state.hourOfDay()), sn.lastOutcome);
            }
        }
        java.util.List<String> idlers = new java.util.ArrayList<>();
        double worst = 0; String worstWho = "-";
        for (var e : longest.entrySet()) {
            if (e.getValue() > worst) { worst = e.getValue(); worstWho = longestDoing.get(e.getKey()); }
            if (e.getValue() > 95) idlers.add(longestDoing.get(e.getKey()));
        }
        System.out.printf("    (scenario) %d residents sampled %d times; longest still %.0f s: %s; %d beats taken%n", longest.size(), samples, worst, worstWho, c.life.workBeats + c.life.leisureBeats - beats0);
        if (!idlers.isEmpty()) System.out.println("    (scenario) stood about: " + idlers);
        // the patrol officer's round takes her out of the station and round the whole beat, the town's corner included
        Npc patrol = npc("officer2");
        var station = dark.world.DevCity.place("police");
        boolean outside = false; java.util.Set<Integer> reached = new java.util.HashSet<>();
        // (each point reached moves the round on: counted from the index, as the outcome line is soon replaced by the next leg's)
        // (her round from the start of a shift: fed and with no old search on her hands)
        patrol.hunger = 0; patrol.fatigue = 0; patrol.hunt = null; patrol.nextThink = 0;
        int lastIndex = patrol.patrolIndex;
        for (int k = 0; k < 240 && reached.size() < 3; k++) {
            t.frames(30);
            boolean out = !station.inside(patrol.x, patrol.z);
            if (out) outside = true;
            if (patrol.patrolIndex != lastIndex) { if (out) reached.add(patrol.patrolIndex); lastIndex = patrol.patrolIndex; }
        }
        if (reached.size() < 2) System.out.printf("    (diag) patrol: %s goal %s why %s at (%.1f, %.1f) inside %s index %d outcome %s goal at (%.1f, %.1f) fail %d%n", patrol.name, patrol.goal, patrol.goalReason, patrol.x, patrol.z, station.inside(patrol.x, patrol.z), patrol.patrolIndex, patrol.lastOutcome, patrol.gx, patrol.gz, patrol.failStreak);
        t.need("the patrol officer leaves the station and walks her round (" + reached.size() + " points reached outside)", outside && reached.size() >= 2);
        t.need("no resident keeps one spot for more than a beat (" + idlers.size() + " stood over 95 s)", idlers.isEmpty());
        t.need("residents move between beats: workplace stations, seats, strolls (" + (c.life.workBeats + c.life.leisureBeats - beats0) + ")", c.life.workBeats + c.life.leisureBeats - beats0 >= 20);
        t.need("the store and the diner stay staffed while their people move about (" + staffedOk + "/" + staffedSamples + ")", staffedOk == staffedSamples);
    }

    static void spots() {
        t.section("004 Reported spots");
        CityChecks.daytime();
        // the building at 187 4 191: views all round for the reflections
        String[] dirs = {"n", "e", "s", "w"};
        for (int k = 0; k < 4; k++) {
            t.at(187.5f, dark.world.DevCity.FLOOR, 191.5f, k * (float) Math.PI / 2);
            g.controller.camPitch = 0.05f;
            t.frames(40);
            t.shot("city-60-reflect-" + dirs[k]);
        }
        // the leaves at 239 4 239: a body walking into them is stopped
        int lx = 239, lz = 239, fy = dark.world.DevCity.FLOOR;
        int b = g.vox.block(lx, fy, lz);
        System.out.printf("    (scenario) block at 239 4 239: %d (%s)%n", b, rpg.world.Blocks.material(b));
        t.need("the leaves at 239 4 239 are solid to a body", g.vox.solid(lx, fy, lz));
        // walk into them from two metres off: the body stops at their face
        t.at(lx + 0.5f, fy, lz + 2.6f, 0);
        for (int i = 0; i < 90; i++) { g.controller.in.forward = 1; t.frames(1); }
        g.controller.in.forward = 0; t.frames(3);
        System.out.printf("    (scenario) walked into them: stopped at z %.2f (their face at %d)%n", g.player.z, lz + 1);
        t.need("walking into them, the body stops at their face", g.player.z >= lz + 1 + g.player.radius - 0.05f);
        t.shot("city-61-leaves");
    }
}
