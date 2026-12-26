package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.world.DevCity;
import rpg.ai.Npc;
import rpg.item.ItemDef;

/** Alpha 0.0.1.0's acceptance checks: the console's city spawns, the whole wardrobe, the deployed Military and phone heads. */
final class CityChecks010 {
    private CityChecks010() {}

    static void all() { core(); CityChecksEvents.all(); CityChecksStress.all(); }
    /** The 0.0.1.0 sections of their own (the events and stress sets are run after them). */
    static void core() {
        CityChecks004.fresh(); phonePortraits();
        CityChecks004.fresh(); spawnKinds();
        CityChecks004.fresh(); allClothes();
        CityChecks004.fresh(); militaryDeploy();
        CityChecks004.fresh(); unseenBehind();
        CityChecks004.fresh(); everyoneTalks();
        CityChecks004.fresh(); streetLife();
        mainMenu();
        CityChecks004.fresh(); leads();
        CityChecks004.fresh(); leadStops();
        walkVariety();
        mafiaArmed();
        CityChecks004.fresh(); alarmSteps();
        CityChecks004.fresh(); clippingSheet();
        CityChecks004.fresh(); garrison();
    }

    /** (gamefixes: soldiers stood idle on a grid) the base by day: gate guards, perimeter patrols, a working rotation. */
    static void garrison() {
        t.section("010 garrison life");
        var M = c.military;
        CityChecks.at(10);   // mid-morning: no muster, no meal - the rotation's hours
        var base = DevCity.place("military");
        t.at(base.point("gather")[0], DevCity.FLOOR, base.point("gather")[2], (float) (Math.PI / 2));
        for (int i = 0; i < 8; i++) { M.dispatch(null); t.frames(40); }
        java.util.Map<String, Integer> by = new java.util.TreeMap<>();
        for (var e : M.activity.values()) by.merge(e, 1, Integer::sum);
        System.out.println("    (scenario) at " + g.state.clockText() + ": " + by);
        t.need("two soldiers keep the gate", by.getOrDefault("gate", 0) == 2);
        t.need("four walk the perimeter", by.getOrDefault("patrol", 0) == 4);
        t.need("the rest work a rotation, not one grid (" + by.size() + " kinds of work)", by.size() >= 4);
        Npc walker = null; for (Npc n : M.roster()) if ("patrol".equals(M.activity.get(n.id))) { walker = n; break; }
        float px = walker.postX, pz = walker.postZ;
        g.teleport(walker, px, DevCity.FLOOR, pz);
        for (int i = 0; i < 6; i++) { M.dispatch(null); t.frames(30); }
        if (walker.postX == px && walker.postZ == pz) System.out.printf("    (diag) walker %s loaded %s at %.1f,%.1f post %.1f,%.1f (was %.1f,%.1f) duty %s act %s%n", walker.name, walker.loaded, walker.x, walker.z, walker.postX, walker.postZ, px, pz, walker.duty == null ? "-" : walker.duty.kind, M.activity.get(walker.id));
        t.need("a patrol moves on to its next waypoint on arrival", walker.postX != px || walker.postZ != pz);
        int home = 0; for (Npc n : M.roster()) if (Math.hypot(n.homeX - n.routine.postX, n.homeZ - n.routine.postZ) > 2) home++;
        t.need("every soldier's home is a bunk in the barracks", home == M.size());
        t.frames(600);
        float[] gt = base.point("gather");
        g.reviewCam = new float[]{gt[0] - 6, DevCity.FLOOR + 12, gt[2] + 22, gt[0] + 14, DevCity.FLOOR, gt[2]};
        t.frames(3); t.shot("010-garrison");
        g.reviewCam = null;
    }

    /**
     * (gamefixes: clothing and facial hair clipping) a line-up of the hardest combinations - beards under hoods, collars,
     * masks and chains; hats over hair; eyewear; the SWAT, Military and police issue - captured front, side and close for
     * review at native size.
     */
    static void clippingSheet() {
        t.section("010 clipping sheet");
        String[][] looks = {
                {"top=hoodie_black", "hat=cap_black", "legs=joggers_grey", "shoes=sneakers_red", "beard=10", "hair=5"},
                {"top=coat_camel", "eyes=shades", "legs=chinos_tan", "shoes=boots_brown", "beard=5", "hair=9"},
                {"top=jacket_leather", "mask=bandana", "legs=jeans_black", "shoes=boots_brown", "beard=8", "hair=2"},
                {"top=dress_shirt_white", "outer=pinstripe_jacket_charcoal", "neck=gold_chain", "legs=pinstripe_trousers_charcoal", "shoes=oxfords_black", "beard=15", "hair=7"},
                {"top=tee_red", "mask=balaclava", "legs=jeans_black", "shoes=sneakers_red", "beard=11", "hair=12"},
                {"top=law_enforcement_shirt", "hat=law_enforcement_cap", "legs=law_enforcement_trousers", "shoes=law_enforcement_boots", "beard=9", "hair=3"},
                {"top=swat_shirt", "outer=swat_vest", "hat=swat_helmet", "legs=swat_trousers", "shoes=swat_boots", "beard=6", "hair=4"},
                {"top=military_shirt", "outer=military_vest", "hat=military_helmet", "eyes=shades", "legs=military_trousers", "shoes=military_boots", "beard=2", "hair=11"}};
        float[] pl = DevCity.place("plaza").point("gather");
        float[] sp = CityChecks005.clearSpot(pl[0], pl[2] + 4, 6, 7);
        float x0 = sp[0] - 4.2f, z = sp[1] - 3;
        sp = new float[]{sp[0], 0, sp[1]};
        t.at(sp[0], DevCity.FLOOR, z + 7, 0);
        CityChecks.daytime();
        java.util.List<Npc> who = new java.util.ArrayList<>();
        for (Npc n : g.npcs) if (n.alive && n.loaded && !n.watch() && !n.soldier && c.roles.org(n.id) == null && n.routine != null && n.routine.visitor == null) { who.add(n); if (who.size() == looks.length) break; }
        java.util.Map<Long, java.util.Map<String, String>> before = new java.util.HashMap<>();
        boolean dressed = true;
        for (int i = 0; i < looks.length; i++) {
            Npc n = who.get(i);
            before.put(n.id, new java.util.LinkedHashMap<>());
            var worn = c.wardrobe.people.get(n.id);
            if (worn != null) worn.forEach((slot, gm) -> before.get(n.id).put(slot, gm.sku));
            java.util.Map<String, String> skus = new java.util.LinkedHashMap<>();
            for (String kv : looks[i]) {
                String[] p = kv.split("=");
                if (p[0].equals("beard")) { n.look.beard = Integer.parseInt(p[1]); n.look.beardColor = n.look.hairColor; }
                else if (p[0].equals("hair")) n.look.hair = Integer.parseInt(p[1]);
                else skus.put(p[0], p[1]);
            }
            c.wardrobe.dress(n, skus);
            dressed &= c.wardrobe.people.get(n.id).size() == skus.size();
            g.teleport(n, x0 + i * 1.2f, DevCity.FLOOR, z);
            n.yaw = (float) Math.PI; n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CORDON, 0, n.x, n.z, (float) Math.PI, false, g.time + 120, "standing for a picture");
            n.nextThink = 0;
        }
        t.need("every look in the sheet dresses fully", dressed);
        t.frames(20);
        for (Npc n : who) { n.yaw = n.wantYaw = (float) Math.PI; n.speech = null; }
        g.reviewCam = new float[]{sp[0], DevCity.FLOOR + 1.7f, z + 5.2f, sp[0], DevCity.FLOOR + 1.1f, z};
        t.frames(1); t.shot("010-clip-front");
        g.reviewCam = new float[]{x0 + 1.8f, DevCity.FLOOR + 1.75f, z + 1.6f, x0 + 1.8f, DevCity.FLOOR + 1.55f, z};
        t.frames(3); t.shot("010-clip-close-a");
        g.reviewCam = new float[]{x0 + 6.6f, DevCity.FLOOR + 1.75f, z + 1.6f, x0 + 6.6f, DevCity.FLOOR + 1.55f, z};
        t.frames(3); t.shot("010-clip-close-b");
        for (Npc n : who) { n.yaw = (float) (Math.PI / 2); n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CORDON, 0, n.x, n.z, (float) (Math.PI / 2), false, g.time + 120, "standing for a picture"); }
        t.frames(20);
        for (Npc n : who) { n.yaw = n.wantYaw = (float) (Math.PI / 2); n.speech = null; }
        g.reviewCam = new float[]{sp[0], DevCity.FLOOR + 1.7f, z + 5.2f, sp[0], DevCity.FLOOR + 1.1f, z};
        t.frames(1); t.shot("010-clip-side");
        // the rest of the sixteen facial-hair presets, bareheaded and face on, close up (gamefixes: facial hair clipping)
        int[] rest = {1, 3, 4, 7, 12, 13, 14, 10};
        for (int i = 0; i < who.size(); i++) {
            Npc n = who.get(i);
            n.look.beard = rest[i]; n.look.beardColor = n.look.hairColor;
            var w = c.wardrobe.people.get(n.id);
            java.util.Map<String, String> bare = new java.util.LinkedHashMap<>();
            if (w != null) w.forEach((slot, gm) -> { if (!slot.equals("hat") && !slot.equals("mask") && !slot.equals("eyes")) bare.put(slot, gm.sku); });
            c.wardrobe.dress(n, bare);
            n.yaw = (float) Math.PI; n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CORDON, 0, n.x, n.z, (float) Math.PI, false, g.time + 120, "standing for a picture");
        }
        t.frames(20);
        for (Npc n : who) { n.yaw = n.wantYaw = (float) Math.PI; n.speech = null; }
        g.reviewCam = new float[]{x0 + 1.8f, DevCity.FLOOR + 1.75f, z + 1.6f, x0 + 1.8f, DevCity.FLOOR + 1.55f, z};
        t.frames(3); t.shot("010-beards-a");
        g.reviewCam = new float[]{x0 + 6.6f, DevCity.FLOOR + 1.75f, z + 1.6f, x0 + 6.6f, DevCity.FLOOR + 1.55f, z};
        t.frames(3); t.shot("010-beards-b");
        // the helmets: the tactical team's and the Military's, shells over the head rather than caps painted on it
        java.util.List<Npc> kit = new java.util.ArrayList<>();
        kit.add(dark.ai.People.make(g, dark.ai.People.Kind.SWAT, x0 + 1.2f, z + 2.4f, 0));
        kit.add(dark.ai.People.make(g, dark.ai.People.Kind.SOLDIER, x0 + 2.4f, z + 2.4f, 0));
        t.frames(5);
        for (Npc n : kit) { g.teleport(n, n == kit.get(0) ? x0 + 1.2f : x0 + 2.4f, DevCity.FLOOR, z + 2.4f); n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CORDON, 0, n.x, n.z, (float) (Math.PI * 1.2), false, g.time + 60, "standing for a picture"); n.hunt = null; n.nextThink = 0; }
        t.frames(20);
        for (Npc n : kit) { n.yaw = n.wantYaw = (float) (Math.PI * 1.2); n.speech = null; }
        g.reviewCam = new float[]{x0 + 2.6f, DevCity.FLOOR + 1.85f, z + 4.4f, x0 + 1.8f, DevCity.FLOOR + 1.5f, z + 2.4f};
        t.frames(2); t.shot("010-helmets");
        for (Npc n : kit) g.ai.discard(n);
        g.reviewCam = null;
        // as they were
        for (Npc n : who) { n.duty = null; var b = before.get(n.id); if (b != null && !b.isEmpty()) c.wardrobe.dress(n, b); }
    }

    /**
     * (gamefixes: reactions escalate with visible blood, bodies, gunfire and severity) a little blood makes a passer-by
     * uneasy; a lot makes them back off and call it in; blood with gunfire sets off panic - a scream that sends those
     * nearby running too - and the open case's scene is widened.
     */
    static void alarmSteps() {
        t.section("010 scene severity");
        var A = c.alarm;
        c.firearms.gunfire.clear();   // the earlier sections' shots are not this scene's
        g.gore.evidence.removeIf(e -> e.kind == rpg.combat.Gore.Kind.BLOOD);   // nor their blood (an earlier gunfight's trail across town)
        float[] sp = DevCity.place("plaza").point("gather");
        float x = sp[0] + 3, z = sp[2] + 10;
        CityChecksEvents.jump(13);   // whatever ran before this left it dark, and nobody sees blood in the dark
        // the player well away, so nothing they do enters into it
        t.at(sp[0] - 30, DevCity.FLOOR, sp[2] - 30, 0);
        java.util.List<Npc> folk = new java.util.ArrayList<>();
        for (Npc n : g.npcs) if (n.alive && n.loaded && !n.watch() && !n.soldier && !n.combatant() && n.companionOf == 0 && c.roles.org(n.id) == null && !n.asleep()) { folk.add(n); }
        // somebody who'd scream, or there's no scream to hear
        var loud = java.util.List.of(dark.social.Temperament.ANXIOUS, dark.social.Temperament.TIMID, dark.social.Temperament.CAUTIOUS, dark.social.Temperament.VOLATILE, dark.social.Temperament.CURIOUS, dark.social.Temperament.MEDIATOR);
        folk.sort(java.util.Comparator.comparingInt(n -> { int k = loud.indexOf(dark.social.Temperament.of(n)); return k < 0 ? 99 : k; }));
        Npc w = folk.get(0), other = folk.get(1);
        java.util.function.BiConsumer<Npc, float[]> stand = (n, at) -> { g.teleport(n, at[0], DevCity.FLOOR, at[1]); n.duty = null; n.fearOf = 0; n.yaw = at[2]; n.speech = null; };
        // the witness 7 m south of the spot, facing it (yaw 0 faces -z); the other behind them facing away
        stand.accept(w, new float[]{x, z + 7, 0});
        stand.accept(other, new float[]{x + 2, z + 16, (float) Math.PI});
        int u0 = A.uneasy;
        g.gore.pool(x, z, 0.7f, other.id, 0);
        A.update(1); t.run(3);
        System.out.println("    (scenario) scenes " + A.lastScenes + "; witness says " + w.speech);
        t.need("a little blood makes a passer-by uneasy", A.uneasy > u0 && A.worst() == dark.ai.Alarm.Step.UNEASY && w.fearOf == 0);
        var in = c.enforcement.incident(c.enforcement.newIncidentId("ASSAULT", 0), "ASSAULT", other, x, z);
        c.enforcement.anonymous(in.id, "a fight");
        for (int i = 0; i < 5; i++) g.gore.pool(x + 1.2f * (i - 2), z - 1, 0.9f, other.id, 0);
        stand.accept(w, new float[]{x, z + 7, 0});
        int a0 = A.alarmed, r0 = A.reports, d0 = A.shock.ran + A.shock.froze + A.shock.stared + A.shock.helped + A.shock.rang; A.update(1); boolean early = A.reports > r0;
        for (int i = 0; i < 40 && A.reports == r0; i++) t.run(1);
        System.out.println("    (scenario) worst " + A.worst() + "; witness says " + w.speech);
        t.need("a lot of blood alarms them, and it takes them a moment", A.alarmed > a0 && !early);
        t.need("and somebody does something about it", A.reports > r0 || A.shock.ran + A.shock.froze + A.shock.stared + A.shock.helped + A.shock.rang > d0);
        t.need("the same scene is not reacted to twice", !reactsAgain(A, w));
        for (int i = 0; i < 4; i++) c.firearms.gunfire.add(new double[]{x, z, g.time});
        stand.accept(w, new float[]{x, z + 7, 0});
        stand.accept(other, new float[]{x + 2, z + 16, (float) Math.PI});
        int p0 = A.panicked, h0 = A.shock.heard, s0 = A.shock.screams, e0 = c.enforcement.escalations; A.update(1); t.run(5);
        System.out.println("    (scenario) worst " + A.worst() + "; witness says " + w.speech + "; the one behind fears " + other.fearOf);
        System.out.printf("    (scenario) %s is %s, %d screamed, %d heard one; %s behind is %.1f m off, goal %s, duty %s, busy with something %b%n", w.name, dark.social.Temperament.of(w), A.shock.screams - s0, A.shock.heard - h0, other.name, other.distTo(w), other.goal, other.duty == null ? "none" : other.duty.why, A.shock.busy(other));
        System.out.printf("    (scenario) in %s's head: %s; fears %d, duty %s, goal %s%n", w.name, A.shock.of(w), w.fearOf, w.duty == null ? "none" : w.duty.why, w.goal);
        t.need("blood with gunfire sets off panic", A.panicked > p0 && A.worst() == dark.ai.Alarm.Step.PANICKED);
        t.need("a scream reaches whoever's near, seen or not", A.shock.screams > s0 && A.shock.heard > h0);
        for (int i = 0; i < 40 && c.enforcement.escalations == e0; i++) t.run(1);
        t.need("the open case's scene is widened and secured", c.enforcement.escalations > e0);
        // shots two streets away and blood at his feet: he doesn't wait for them to finish first
        Npc third = folk.get(2); float[] far = DevCity.place("plaza").point("gather"); float qx = far[0] - 9, qz = far[2] - 9; for (Npc n : g.npcs) if (!folk.contains(n) && n.alive && n.loaded && !n.dummy && n.routine != null && n.routine.pet == null && !n.watch() && !n.soldier && c.roles.crew(n.id) == null && n.fearOf == 0 && n.duty == null && n.restraint == 0 && !n.asleep() && !A.shock.busy(n)) { third = n; break; }   // the others have had their fill of this street
        stand.accept(third, new float[]{qx, qz + 6, 0}); for (int i = 0; i < 5; i++) g.gore.pool(qx + 1.2f * (i - 2), qz, .9f, other.id, 0);
        double t0 = g.time, took = -1; int fired = 0; A.update(1);
        for (int i = 0; i < 60 * 7 && took < 0; i++) { if (i % 12 == 0) { c.firearms.gunfire.add(new double[]{qx, qz - 34, g.time}); fired++; } t.frames(1); String of = A.shock.of(third); if (of.startsWith("REALISE") || of.startsWith("SEARCH") || third.fearOf != 0) took = g.time - t0; }
        System.out.printf("    (scenario) shots 40 m off, %d of them: %s has it after %.1f s; %s%n", fired, third.name, took, A.shock.of(third));
        t.need("shots two streets off don't hold him up", took >= 0 && took < 5);
        CityChecks.daytime();
        t.at(x - 7, DevCity.FLOOR, z + 13, 0);
        g.reviewCam = new float[]{x - 6, DevCity.FLOOR + 4, z + 12, x, DevCity.FLOOR + 0.5f, z + 4};
        t.frames(20); t.shot("010-scene-panic");
        g.reviewCam = null;
        c.enforcement.pardon(c.me, "test over");
    }
    private static boolean reactsAgain(dark.ai.Alarm A, Npc w) { int a = A.alarmed; w.fearOf = 0; A.update(1); return A.alarmed > a; }

    /** (gamefixes: every Mafia member carries a pistol) every living member of every Family, the player excepted. */
    static void mafiaArmed() {
        t.section("010 the Family armed");
        int members = 0, armed = 0;
        for (var o : c.roles.orgs.values()) {
            if (o.template != dark.role.Roles.Role.MAFIA) continue;
            for (long id : o.members) {
                if (id == c.me || !(g.actor(id) instanceof Npc n) || !n.alive) continue;
                members++;
                boolean has = n.eq.get(rpg.item.ItemDef.Slot.MAIN) != null && n.eq.get(rpg.item.ItemDef.Slot.MAIN).def.id.equals("pistol");
                for (var grid : n.grids()) for (var st : grid.stacks()) if (st.def.id.equals("pistol")) has = true;
                if (has) armed++;
            }
        }
        System.out.printf("    (scenario) %d of %d Family members carry a pistol%n", armed, members);
        t.need("every Mafia member carries a pistol (" + armed + "/" + members + ")", members > 0 && armed == members);
    }

    /** (gamefixes: at least five animation variations per NPC type, five player walks) every kind of walker in town shows all five carriages. */
    static void walkVariety() {
        t.section("010 walk variety");
        java.util.Map<rpg.actor.Gait.Style, java.util.Set<rpg.actor.Gait.Variant>> seen = new java.util.EnumMap<>(rpg.actor.Gait.Style.class);
        java.util.Map<rpg.actor.Gait.Style, Integer> people = new java.util.EnumMap<>(rpg.actor.Gait.Style.class);
        for (Npc n : g.npcs) {
            var gs = n.gaitStyle == null ? rpg.actor.Gait.Style.CIVILIAN : n.gaitStyle;
            seen.computeIfAbsent(gs, k -> java.util.EnumSet.noneOf(rpg.actor.Gait.Variant.class)).add(rpg.actor.Gait.Variant.of(n.id));
            people.merge(gs, 1, Integer::sum);
        }
        System.out.println("    (scenario) walkers by kind " + people + "; carriages " + seen);
        boolean all = true;
        for (var e : seen.entrySet()) if (people.get(e.getKey()) >= 12 && e.getValue().size() < 5) all = false;
        t.need("every kind of walker with a dozen or more people shows all five carriages", all);
        t.need("the player has five walks to choose from", rpg.actor.Gait.Style.PLAYER.length == 5);
    }

    /**
     * (gamefixes: officers communicate what they know through what they ask and say) a fresh wound after a nearby
     * assault, shoes like a scene's prints and an answer witnesses contradict each bring an officer over for a word; an
     * officer passing close hints that a witness placed the player; a large deposit after a linked theft corroborates it.
     */
    static void leadStops() {
        t.section("010 police leads in person");
        var F = c.forensics; var L = c.leads;
        L.load(java.util.Map.of());
        float[] sp = DevCity.place("plaza").point("gather");
        float x = sp[0] + 4, z = sp[2] + 8;
        t.at(x, DevCity.FLOOR, z, 0);
        Npc officer = null; for (Npc n : g.npcs) if (n.alive && n.watch() && n.loaded) { officer = n; break; }
        Npc victim = null; for (Npc n : g.npcs) if (n.alive && !n.watch() && n.loaded && c.roles.org(n.id) == null) { victim = n; break; }
        java.util.function.Consumer<Npc> near = o -> { g.teleport(o, g.player.x, DevCity.FLOOR, g.player.z - 7); o.duty = null; o.hunt = null; o.fightTarget = 0; o.yaw = (float) Math.PI; o.aware.remove(g.player.id); };
        // a wound after an assault nearby
        var a = c.enforcement.incident(c.enforcement.newIncidentId("ASSAULT", 0), "ASSAULT", victim, x + 20, z);
        a.victim = officer.id == victim.id ? 0 : victim.id;
        c.enforcement.anonymous(a.id, "a fight");
        near.accept(officer);
        g.player.hp = g.player.maxHp() * 0.5f;
        t.frames(2);
        boolean wound = F.leads() && F.askingWhy == dark.law.Forensics.Why.WOUND && F.asking == officer.id;
        System.out.println("    (scenario) wound stop by " + g.nameOf(F.asking) + ": " + officer.speech);
        t.need("an officer asks about a fresh wound after a nearby assault", wound);
        officer.duty = null; F.asking = 0; F.askingCase = 0;
        g.player.hp = g.player.maxHp();
        // shoes like the prints
        var b = c.enforcement.incident(c.enforcement.newIncidentId("ASSAULT", 0), "ASSAULT", victim, x - 30, z);
        c.enforcement.anonymous(b.id, "a body");
        b.informed.add(officer.id);
        g.player.look.shoes = 3; g.player.look.bare &= ~rpg.actor.Appearance.BARE_FEET;
        L.footwear.put(b.id, dark.law.Leads.sole(g.player));
        near.accept(officer);
        boolean shoes = F.leads() && F.askingWhy == dark.law.Forensics.Why.SHOES;
        System.out.println("    (scenario) shoe stop: " + officer.speech);
        t.need("an informed officer asks about shoes like the scene's prints", shoes);
        officer.duty = null; F.asking = 0; F.askingCase = 0;
        // a witness placed the player: hinted, not said
        var w = c.enforcement.incident(c.enforcement.newIncidentId("THEFT", 0), "THEFT", g.player, x + 40, z + 10);
        c.enforcement.reportWith(w.id, "witness:" + victim.id, c.me, java.util.Map.of(), 0.45f, 0.8f);
        w.informed.add(officer.id);
        var link = w.links.get(c.me);
        System.out.println("    (scenario) theft link stage " + link.stage);
        g.teleport(officer, g.player.x, DevCity.FLOOR, g.player.z - 3); officer.speech = null; officer.duty = null; officer.yaw = (float) Math.PI;
        int r0 = L.remarks;
        L.remark();
        System.out.println("    (scenario) remark: " + officer.speech);
        t.need("an officer passing close hints a witness placed the player", L.remarks > r0 && officer.speech != null);
        t.need("the hint never confirms an identification", link.stage.ordinal() < dark.law.Enforcement.Stage.CONFIRMED.ordinal());
        // the bank: a large deposit within a day of a theft the player is linked to
        int d0 = L.depositLeads;
        L.deposit(1200);
        L.bank();
        t.need("a large deposit after a linked theft corroborates it", L.depositLeads > d0 && link.sources.containsKey("bank:deposits"));
        int d1 = L.depositLeads;
        var other = c.enforcement.incident(c.enforcement.newIncidentId("THEFT", 0), "THEFT", victim, x + 60, z);
        c.enforcement.anonymous(other.id, "a stock count");
        L.bank();
        t.need("the bank is never the first lead against anyone", L.depositLeads == d1 && !other.links.containsKey(c.me));
        c.enforcement.pardon(c.me, "test over");
    }

    /**
     * (gamefixes: evidence-driven police) physical leads: a walk through blood leaves a trail of prints whose sole and
     * direction the inspection reads; blood that is not the victim's goes to the laboratory and names a bleeder once
     * custody puts a profile on file; a call with the victim shows in the carrier records; an officer seeing the same
     * shoes counts it; the leads keep across a save.
     */
    static void leads() {
        t.section("010 police leads");
        var L = c.leads;
        L.load(java.util.Map.of());   // earlier sections leave their own prints about the plaza
        float[] sp = DevCity.place("plaza").point("gather");
        float x = sp[0] + 6, z = sp[2] + 6;
        t.at(x, DevCity.FLOOR, z, 0);
        Npc victim = null;
        for (Npc n : g.npcs) if (n.alive && !n.watch() && n.loaded && c.roles.org(n.id) == null) { victim = n; break; }
        var in = c.enforcement.incident(c.enforcement.newIncidentId("ASSAULT", 0), "ASSAULT", g.player, x, z);
        in.victim = victim.id;
        g.gore.pool(x, z, 0.7f, victim.id, g.player.id);
        g.gore.pool(x - 2.5f, z + 1.5f, 0.4f, g.player.id, victim.id);
        t.frames(15);
        int p0 = L.printsLeft;
        g.teleport(g.player, x, DevCity.FLOOR, z);
        t.frames(15);
        for (int i = 1; i <= 12; i++) { g.teleport(g.player, x + i * 0.8f, DevCity.FLOOR, z); t.frames(14); }
        System.out.printf("    (scenario) prints left %d, sole %s%n", L.printsLeft - p0, dark.law.Leads.sole(g.player));
        t.need("walking through blood leaves a trail of prints", L.printsLeft - p0 >= 4);
        t.need("the soles dry after a few strides", L.printsLeft - p0 <= 10);
        c.phone.carrier.add(new dark.phone.Phone.Carrier(victim.id, in.minutes - 30, false));
        c.enforcement.anonymous(in.id, "a call about a fight");
        Npc officer = null; for (Npc n : g.npcs) if (n.alive && n.watch()) { officer = n; break; }
        String said = L.examine(in, officer.id);
        System.out.println("    (scenario) the inspection notes: " + said);
        t.need("the inspection reads the trail's sole and direction", dark.law.Leads.sole(g.player).equals(L.footwear.get(in.id)) && said != null && said.contains("east"));
        t.need("blood that is not the victim's is sampled", L.foreignBlood.contains(in.id));
        t.need("a call with the victim shows in the carrier records", L.callLeads >= 1 && in.links.containsKey(c.me) && in.links.get(c.me).sources.containsKey("records:carrier"));
        var link = in.links.get(c.me);
        t.need("phone records alone never confirm an identity", link.stage.ordinal() < dark.law.Enforcement.Stage.CONFIRMED.ordinal());
        g.teleport(officer, g.player.x + 4, DevCity.FLOOR, g.player.z);
        float[] fit = L.fit(in, officer, 0.18f, 0.12f);
        t.need("an officer near the player counts the same shoes", fit[0] > 0 && fit[1] >= 0.18f);
        var saved = L.save();
        L.load(saved);
        t.need("the leads keep across a save", dark.law.Leads.sole(g.player).equals(L.footwear.get(in.id)) && L.foreignBlood.contains(in.id));
        int m0 = L.profileMatches;
        L.profile(c.me);
        t.frames(15);
        t.need("custody's profile lets the laboratory name the bleeder", L.profileMatches > m0 && in.links.get(c.me).sources.containsKey("lab:blood"));
        g.reviewCam = new float[]{x + 4, DevCity.FLOOR + 5.5f, z + 4.5f, x + 4, DevCity.FLOOR, z};
        t.frames(3); t.shot("010-bloody-prints");
        g.reviewCam = null;
        c.enforcement.pardon(c.me, "test over");
    }

    /** (gamefixes: redesigned main menu) the front menu over the night town, every item present, drawn and captured. */
    static void mainMenu() {
        t.section("010 main menu");
        var menu = new rpg.ui.TitleScreen(rpg.Main.VERSION);
        int w = t.win.width, h = t.win.height;
        for (int i = 0; i < 30; i++) { final int k = i; t.shotUiQuiet(ui -> menu.draw(ui, w, h, k == 0 ? 0.2f : 1 / 30f, false, false)); }
        t.need("the menu stays on its screen (nothing chosen by drawing it)", menu.choice == rpg.ui.TitleScreen.Choice.NONE);
        t.shotUiQuiet(ui -> menu.draw(ui, w, h, 1 / 30f, false, false, false, true, false));
        for (int i = 0; i < 20; i++) t.shotUiQuiet(ui -> menu.draw(ui, w, h, 1 / 30f, false, false));
        t.shotUi("010-main-menu", ui -> menu.draw(ui, w, h, 1 / 30f, false, false));
        // Park over Settings, move down by keyboard and confirm without touching the pointer.
        for (int frame = 0; frame < 4; frame++) {
            final int step = frame;
            t.shotUiQuiet(ui -> {
                ui.mx = Math.max(60, w * .08f) + 30;
                ui.my = h * .52f + 46;
                menu.draw(ui, w, h, 1 / 30f, step == 3, false, false, step == 1, false);
            });
        }
        menu.free(t.ui);
        t.need("a stationary pointer cannot undo keyboard selection", menu.choice == rpg.ui.TitleScreen.Choice.QUIT);
    }

    /**
     * (gamefixes: the DevMap must not feel like a ghost town) by day the streets fill to the raised target, and visitors
     * move on from stop to stop through the town rather than standing at one door.
     */
    static void streetLife() {
        t.section("010 street life");
        var P = c.population;
        CityChecks.daytime();
        var map = rpg.world.WorldMap.active();
        float bx = map.sizeX - 4.5f, bz = map.sizeZ - 4.5f;
        t.at(bx, rpg.world.Ground.at(bx, bz), bz, (float) Math.PI);
        for (int i = 0; i < 60; i++) { P.evaluate(); t.frames(1); }
        int present = 0; for (int k : P.present()) present += k;
        t.need("by day " + present + " visitors are out (target " + P.target() + ")", present >= Math.min(60, P.target()) && P.target() > 50);
        dark.ai.Population.Visitor v = null;
        for (var x : P.visitors.values()) if (x.active && !x.pinned) { v = x; break; }
        String from = v == null ? "" : v.zone;
        boolean moved = v != null && g.actor(v.id) instanceof Npc n && P.moveOn(n);
        t.need("a visitor moves on to another stop (" + from + " -> " + (v == null ? "?" : v.zone) + ")", moved && !v.zone.equals(from) && ((Npc) g.actor(v.id)).routine.postPlace.equals(v.zone));
        float[] pz = DevCity.place("plaza").point("gather");
        g.teleport(g.player, pz[0] + 2, DevCity.FLOOR, pz[2] + 14);
        t.frames(600);
        g.reviewCam = new float[]{pz[0] - 14, DevCity.FLOOR + 6, pz[2] + 22, pz[0] + 6, DevCity.FLOOR + 1, pz[2] - 6};
        t.frames(3); t.shot("010-street-life-plaza");
        g.reviewCam = null;
    }

    /**
     * (gamefixes: dead dialogue options; insults through KLASP Social) every person, whether they keep a daily routine
     * or have just been made, holds the city's conversation: small talk, a compliment, an insult that lands.
     */
    static void everyoneTalks() {
        t.section("010 conversation for everyone");
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); t.frames(4);
        g.ui.console.run("spawn civilian", false);
        Npc n = g.npcs.get(g.npcs.size() - 1);
        rpg.ui.Dialog d = g.dialogue.talk(n);
        java.util.List<String> labels = d.choices.stream().map(rpg.ui.Dialog.Choice::label).toList();
        t.need("a newly made person offers the city's conversation (" + labels + ")", n.routine == null
                && labels.contains("How are you doing?") && labels.contains("Pay them a compliment.") && labels.stream().anyMatch(l -> l.contains("(insult)")));
        boolean fantasy = labels.stream().anyMatch(l -> l.contains("Heard anything interesting") || l.contains("Any advice") || l.contains("Come with me"));
        t.need("no leftover choices from the old dialogue", !fantasy);
        float before = c.relations.of(n.id, c.me);
        d.choices.stream().filter(ch -> ch.label().equals("Insult")).findFirst().orElseThrow().action().run();
        t.frames(5);
        t.need("an insult lowers their regard and draws a reply (" + String.format("%.2f -> %.2f", before, c.relations.of(n.id, c.me)) + ", \"" + n.speech + "\")",
                c.relations.of(n.id, c.me) < before && n.speech != null);
        d.choices.stream().filter(ch -> ch.label().equals("Chat")).findFirst().orElseThrow().action().run();
        t.need("small talk works without a routine", true);
        standDown(n);
    }

    /**
     * (gamefixes: NPCs could see behind them) someone facing away does not see a player who sneaks up behind them and
     * draws a gun; once they turn round, they do.
     */
    static void unseenBehind() {
        t.section("010 unseen from behind");
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 6, 8);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); t.frames(4);
        Npc cop = CityChecks008.officersNear(g.player.x, g.player.z, 1).get(0);
        CityChecks008.sendAway(java.util.List.of(cop));
        CityChecks008.place(cop, g.player.x, g.player.z - 1.6f);
        // facing away from the player (the face is -sin/-cos of the yaw): north, the player to the south
        float away = (float) Math.atan2(0, 1);
        cop.yaw = cop.wantYaw = away;
        cop.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CORDON, 0, cop.x, cop.z, away, false, g.time + 60, "watching the street");
        cop.duty.arrivedAt = g.time; cop.nextThink = 0;
        cop.aware.remove(g.player.id);
        t.frames(20);
        g.controller.in.sneak = true;
        ItemDef pistolDef = rpg.item.Items.find("pistol");
        g.give(g.player, pistolDef, 1);
        t.frames(3);   // (the loadout holsters a gun taken into the pack on its next update)
        rpg.item.ItemStack gun = null;
        for (var s : c.loadout.slots()) if (s != null && s.def == pistolDef) gun = s;
        long warned = c.armsWatch.warnings;
        String why = gun == null ? "no pistol in the holster" : c.loadout.draw(gun);
        if (why != null) System.out.println("    draw refused: " + why);
        for (int i = 0; i < 240; i++) t.frames(1);
        var w = cop.aware.get(g.player.id);
        float level = w == null ? 0 : w.level;
        t.need("an officer facing away does not see a gun drawn behind them (awareness " + String.format("%.2f", level) + ", warnings +" + (c.armsWatch.warnings - warned) + ")",
                gun != null && c.loadout.drawn() != null && c.armsWatch.warnings == warned && level < rpg.ai.Stealth.ALERT && !g.ai.canSee(cop, g.player));
        t.shot("010-behind-unseen");
        // turned round, the same officer sees it at once
        float toward = (float) Math.atan2(cop.x - g.player.x, cop.z - g.player.z);
        cop.duty.faceYaw = toward; cop.yaw = cop.wantYaw = toward;
        for (int i = 0; i < 180 && c.armsWatch.warnings == warned; i++) t.frames(1);
        t.need("facing the player, the officer sees the gun and warns", c.armsWatch.warnings > warned);
        g.controller.in.sneak = false;
        cop.duty = null;
    }

    /** (gamefixes: faces on the phone looked ghost-like) the heads on the phone draw solid, front faces only. */
    static void phonePortraits() {
        t.section("010 phone portraits");
        c.services.phone(); t.frames(40);
        if (g.ui.screen instanceof dark.ui.PhoneScreen ps) {
            ps.openApp("contacts"); t.frames(20); t.shot("010-phone-contacts");
            ps.openAdversaries(null); t.frames(20); t.shot("010-phone-adversaries");
            t.need("the phone opens its people lists", true);
            CityChecks.putAway(ps);
        } else t.need("the phone opens its people lists", false);
    }

    /** (gamefixes: spawnlist used the old fantasy kinds) the console makes the city's own kinds of people. */
    static void spawnKinds() {
        t.section("010 console spawns");
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); t.frames(4);
        int before = g.npcs.size();
        String[] kinds = {"civilian", "tourist", "vagrant", "police", "swat", "medic", "soldier", "mafia", "hustler", "mugger"};
        java.util.Map<String, Npc> made = new java.util.LinkedHashMap<>();
        for (String k : kinds) {
            g.ui.console.run("spawn " + k, false);
            made.put(k, g.npcs.get(g.npcs.size() - 1));
        }
        t.need("every city kind spawns (" + (g.npcs.size() - before) + " of " + kinds.length + ")", g.npcs.size() - before == kinds.length);
        Npc cop = made.get("police");
        t.need("a spawned officer is sworn, uniformed and armed", cop.watch() && cop.count(rpg.item.Items.find("pistol")) > 0 && c.wardrobe.people.get(cop.id) != null && c.wardrobe.people.get(cop.id).values().stream().anyMatch(gm -> gm.sku.contains("police") || gm.sku.startsWith("law_enforcement")));
        Npc swat = made.get("swat");
        t.need("a spawned tactical officer carries a carbine", swat.count(rpg.item.Items.find("carbine_rifle")) > 0);
        Npc fam = made.get("mafia");
        t.need("a spawned Family associate joins the Mafia in a suit with a pistol", c.roles.role(fam.id) == dark.role.Roles.Role.MAFIA && fam.count(rpg.item.Items.find("pistol")) > 0 && c.wardrobe.people.get(fam.id).values().stream().anyMatch(gm -> gm.sku.startsWith("pinstripe")));
        Npc soldier = made.get("soldier");
        t.need("a spawned soldier is in field gear with a rifle", soldier.soldier && soldier.combatant() && soldier.count(rpg.item.Items.find("assault_rifle")) > 0 && c.wardrobe.people.get(soldier.id).containsKey("hat"));
        t.need("a spawned mugger is after the player", made.get("mugger").hostileToPlayer);
        t.frames(30); t.shot("010-spawned-kinds");
        // the berserker: turns on whoever is nearest, draws and opens fire
        for (Npc n : made.values()) standDown(n);
        float[] far = CityChecks005.clearSpot(DevCity.spawnX + 20, DevCity.spawnZ, 4, 6);
        Npc victim = null;
        for (Npc n : g.npcs) if (n.alive && n.loaded && !n.watch() && n.routine != null && n.routine.visitor == null) { victim = n; break; }
        long chosen = c.rampage.targetsChosen;
        g.ui.console.run("spawn berserker", false);
        Npc gunman = g.npcs.get(g.npcs.size() - 1);
        t.need("a berserker is armed and on a rampage", gunman.berserk && gunman.hostileToPlayer && (gunman.count(rpg.item.Items.find("pistol")) > 0 || gunman.count(rpg.item.Items.find("pump_shotgun")) > 0));
        if (victim != null) {
            CityChecks008.place(victim, gunman.x + 3, gunman.z);
            CityChecks008.place(gunman, gunman.x, gunman.z);
            g.teleport(g.player, far[0], DevCity.FLOOR, far[1]);
            gunman.yaw = gunman.wantYaw = (float) Math.atan2(gunman.x - victim.x, gunman.z - victim.z);
        }
        t.frames(120);
        var held = gunman.main();
        t.need("the berserker picks a target and draws (" + (held == null ? "nothing" : held.id) + ", " + (c.rampage.targetsChosen - chosen) + " targets chosen)", c.rampage.targetsChosen > chosen && held != null && dark.item.CityItems.firearm(held));
        t.shot("010-berserker");
        standDown(gunman);
    }

    /**
     * A person a check spawned, stood down rather than deleted (deleting a person orphans what they carry and what others
     * remember of them): calmed, no longer hostile or on a rampage, sent to stand out of the way at the map's far edge.
     */
    static void standDown(Npc n) {
        n.berserk = false; n.hostileToPlayer = false; n.fightTarget = 0; n.hunt = null; n.duty = null; n.fearOf = 0;
        g.ai.calm(n);
        var map = rpg.world.WorldMap.active();
        float x = map.sizeX - 8 - (n.id % 12), z = 8 + (n.id % 9);
        g.teleport(n, x, rpg.world.Ground.at(x, z), z);
        n.postX = x; n.postZ = z; n.postY = n.y; n.homeX = x; n.homeZ = z;
        n.nextThink = 0;
    }

    /** (gamefixes) 'give allclothes' puts one of every garment line in the wardrobe. */
    static void allClothes() {
        t.section("010 give allclothes");
        g.ui.console.run("give allclothes", false);
        java.util.Set<String> owned = new java.util.HashSet<>();
        for (var gm : c.wardrobe.garments) owned.add(gm.sku);
        java.util.Set<String> lines = new java.util.HashSet<>(c.wardrobe.shop.keySet());
        lines.addAll(c.wardrobe.issuedDefs.keySet());
        lines.removeAll(owned);
        t.need("every garment line is now owned (" + lines.size() + " missing)", lines.isEmpty());
        int size = c.wardrobe.garments.size();
        g.ui.console.run("give allclothes", false);
        t.need("a second call adds nothing", c.wardrobe.garments.size() == size);
    }

    /**
     * (gamefixes: fix the Military) six stars deploy soldiers with rifles and field gear from the armory, in
     * assault teams that bound toward the last contact and a containment ring; an armed suspect in sight is engaged, and on
     * recall the kit goes back to the armory.
     */
    static void militaryDeploy() {
        t.section("010 Military deployment");
        CityChecks.daytime();   // the contact check is about the rifle, not seeing in the dark
        var M = c.military;
        int rifles = M.armory.getOrDefault(dark.law.Military.RIFLE, 0);
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); t.frames(4);
        c.enforcement.devWanted(6);
        for (int i = 0; i < 40; i++) c.enforcement.update(1 / 60f);
        t.frames(10);
        t.need("six stars deploy 35 soldiers (" + M.deployed() + ")", M.deployed() == 35);
        int issuedRifles = (int) M.issued.values().stream().filter(l -> l.contains(dark.law.Military.RIFLE)).count();
        t.need("the armory issues one rifle each and keeps count (" + issuedRifles + " issued, " + M.armory.get(dark.law.Military.RIFLE) + " left of " + rifles + ")",
                issuedRifles == Math.min(35, rifles) && M.armory.get(dark.law.Military.RIFLE) == rifles - issuedRifles);
        long pursuing = M.roster().stream().filter(n -> n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.PURSUE).count();
        long ring = M.roster().stream().filter(n -> n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CORDON).count();
        t.need("assault teams advance while others hold the ring (" + pursuing + " advancing, " + ring + " in the ring)", pursuing >= 16 && ring >= 12);
        Npc helmeted = M.roster().stream().filter(n -> M.issued.containsKey(n.id)).findFirst().orElse(null);
        t.need("deployed soldiers wear helmet and vest", helmeted != null && c.wardrobe.people.get(helmeted.id).containsKey("hat") && c.wardrobe.people.get(helmeted.id).containsKey("outer"));
        // an armed suspect in sight: engaged with the rifle (the scene is the soldier's: the patrol already on the player
        // is sent off, and the player is whole, so a nightstick doesn't end the check before the soldier looks)
        for (Npc n : g.npcs) if (n.alive && n.watch() && !n.soldier && n.distTo(g.player) < 40) {
            n.duty = null; n.hunt = null; n.fightTarget = 0; g.ai.calm(n);
            float[] away = CityChecks005.clearSpot(n.x + (n.x > g.player.x ? 60 : -60), n.z, 2, 2); g.teleport(n, away[0], DevCity.FLOOR, away[1]);
        }
        g.player.hp = g.player.maxHp();
        g.give(g.player, rpg.item.Items.find("pistol"), 1);
        g.items.equipFirst(g.player, rpg.item.Items.find("pistol"), rpg.item.ItemDef.Slot.MAIN, g.state.newRequestId());
        g.player.sheathed = false;
        Npc first = M.roster().stream().filter(n -> M.issued.containsKey(n.id)).min(java.util.Comparator.comparingDouble(n -> n.distTo(g.player))).orElseThrow();
        CityChecks008.place(first, g.player.x + 10, g.player.z);
        first.yaw = first.wantYaw = (float) Math.atan2(first.x - g.player.x, first.z - g.player.z);
        first.aware.remove(g.player.id);
        // (the arrangement: their advance is re-planned from where they now stand, toward the last contact)
        first.duty = null; first.nextThink = 0;
        long contacts = M.contacts;
        for (int i = 0; i < 90; i++) { t.frames(1); c.enforcement.update(1 / 60f); if (first.fightTarget == g.player.id) break; }
        // (the rifle comes up a beat after the decision: given a second and a half)
        for (int i = 0; i < 90 && first.fightTarget == g.player.id && (first.main() == null || !first.main().id.equals(dark.law.Military.RIFLE)); i++) { t.frames(1); c.enforcement.update(1 / 60f); }
        if (first.main() == null) { StringBuilder kit = new StringBuilder(); for (var grid : first.grids()) for (var st : grid.stacks()) kit.append(st.def.id).append(' '); System.out.println("    (diag) soldier " + first.name + " carries: " + kit + "; sheathed " + first.sheathed + ", issued " + M.issued.get(first.id)); }
        var held = first.main();
        t.need("a soldier who sees an armed suspect reports contact and engages with the rifle (" + (held == null ? "nothing" : held.id) + ", contacts +" + (M.contacts - contacts)
                + ", target " + first.fightTarget + ", loaded " + first.loaded + ", sees " + g.ai.canSee(first, g.player) + ", " + String.format("%.1f m", first.distTo(g.player)) + ", goal " + first.goal + ")",
                M.contacts > contacts && first.fightTarget == g.player.id && held != null && held.id.equals(dark.law.Military.RIFLE));
        t.shot("010-military-contact");
        // recall: the authorization ends, soldiers stop fighting and hand the kit back at their posts
        // (the check's own pistol taken back out of the world: off the ledger with it)
        var lent = g.player.eq.get(rpg.item.ItemDef.Slot.MAIN);
        if (lent != null) { g.player.eq.set(rpg.item.ItemDef.Slot.MAIN, null); g.state.burn(lent.def, lent.amount); }
        c.enforcement.devWanted(0);
        for (int i = 0; i < 10; i++) c.enforcement.update(1 / 60f);
        t.need("recall ends the fight (" + M.deployed() + " still deployed)", M.deployed() == 0 && first.fightTarget != g.player.id);
        for (Npc n : M.roster()) if (M.returning(n.id)) CityChecks008.place(n, n.postX, n.postZ);
        for (int i = 0; i < 20; i++) { t.frames(2); c.enforcement.update(1 / 60f); }
        t.need("kits are returned to the armory (" + M.armory.get(dark.law.Military.RIFLE) + " of " + rifles + " rifles, " + M.issued.size() + " outstanding)", M.issued.isEmpty() && M.armory.get(dark.law.Military.RIFLE) == rifles);
    }
}
