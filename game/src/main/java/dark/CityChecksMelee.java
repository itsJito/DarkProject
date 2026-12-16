package dark;

import dark.melee.Melee;
import dark.melee.Technique;
import dark.melee.Techniques;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import rpg.ai.Npc;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

/**
 * Fists (GDD 4.18.3, A45): every technique thrown at a sparring partner, framed side-on and shot at its contact,
 * graded by MotionQa; combinations from real presses; a timed guard opening a counter; ground strikes at someone down; and
 * two residents fighting through the same controller. Every fighting animation is graded by MotionQa. CITY_ONLY=fists.
 */
final class CityChecksMelee {
    private CityChecksMelee() {}

    static Npc partner;
    private static float[] ring;

    /** The player and a sparring partner squared up on open ground, the partner still (no AI), the camera side-on. */
    static void squareUp(float gap) {
        var p = g.player;
        // Reuse a clear ring for each bout. Repeated offsets eventually went through a wall.
        if (ring == null) ring = CityChecks005.clearSpot(p.x, p.z, 4, 4);
        float[] spot = ring;
        g.teleport(p, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        p.yaw = 0; p.sheathed = false;
        if (partner == null || !partner.alive) partner = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0], spot[1] - gap, 0);
        partner.duty = null; partner.hunt = null; g.ai.calm(partner);
        g.teleport(partner, spot[0], DevCity.FLOOR, spot[1] - gap);
        partner.yaw = (float) Math.PI; partner.wantYaw = partner.yaw;
        partner.hp = partner.maxHp(); p.hp = p.maxHp(); p.stamina = p.maxStamina(); partner.stamina = partner.maxStamina();
        g.reviewCam = new float[]{spot[0] + 3.2f, DevCity.FLOOR + 1.5f, spot[1] - gap / 2, spot[0], DevCity.FLOOR + 1.1f, spot[1] - gap / 2};
    }

    /** The limits a striker is held to: a fast, snapping action, so a high pop allowance, but clean of walls and joints. */
    static MotionQa.Limits striker() { return new MotionQa.Limits().pop(1400).clip(0.02f).torso(0.03f).life(0.1f); }
    /** The one struck: reeling or knocked off their feet (lying gets the takedown's allowances). */
    static MotionQa.Limits struck(boolean lying) { return new MotionQa.Limits().pop(lying ? 1600 : 1100).clip(lying ? 0.15f : 0.03f).knee(lying ? 1 : 0.03f).torso(0.03f).life(0.05f); }
    static void grade(MotionQa.Track tr, List<String> faults) { var r = tr.report(); if (!r.ok()) faults.add(tr.name + " " + r.faults); }

    static void fists() {
        t.section("Melee: contextual techniques, combinations, counters, the ground");
        CityChecks.daytime();
        CityChecks004.fresh();
        g.ui.console.core.set("ai_disabled", "1");
        ring = null;
        Melee m = c.melee;
        List<String> faults = new ArrayList<>(), missedTech = new ArrayList<>();
        int shots = 0;
        t.drawAll = true;
        try {
            // ---- every standing technique, one at a time, at its own ideal range
            // ---- the stance first: squared up, then the guard held tight
            squareUp(1.1f);
            t.frames(12);
            m.focus(g.player, 0);
            var stance = t.motion.track("melee stance", g.player, striker().life(0.02f));
            for (int i = 0; i < 90; i++) { m.focus(g.player, 0); t.frames(1); }
            t.shot("melee-stance");
            grade(stance, faults);
            var guard = t.motion.track("melee guard", g.player, striker().life(0.02f));
            g.combat.setBlock(g.player, true);
            for (int i = 0; i < 90; i++) { m.focus(g.player, 0); t.frames(1); }
            t.shot("melee-guard");
            g.combat.setBlock(g.player, false);
            grade(guard, faults);
            // ---- every technique, one at a time, at its own ideal range: the striker and the one struck both graded
            for (Technique x : Techniques.ALL) {
                boolean ground = x.against == Technique.Against.DOWN;
                squareUp(ground ? 0.75f : x.ideal);
                t.frames(12);
                if (ground) { g.reactions.knockDown(partner, 0, -1, 110, partner.x, partner.y + 1.2f, partner.z); partner.unconsciousUntil = g.time + 6; t.frames(45); }
                long landed0 = m.landed.getOrDefault(x.id, 0);
                var tr = t.motion.track("melee " + x.id, g.player, striker());
                var tv = t.motion.track("melee " + x.id + " (struck)", partner, struck(ground));
                tv.physics = true;
                boolean ok = m.force(g.player, partner, x);
                if (!ok) { faults.add(x.id + ": could not be thrown"); tr.report(); tv.report(); continue; }
                Melee.Fighter f = m.of(g.player);
                boolean shot = false;
                float reach = 0, closest = 9, gap = (float) Math.hypot(partner.x - g.player.x, partner.z - g.player.z);
                for (int i = 0; i < 90 && f.tech != null; i++) {
                    t.frames(1);
                    float[] sp = m.strikeNow(g.player);
                    if (sp != null) {
                        float fx = (float) -Math.sin(g.player.yaw), fz = (float) -Math.cos(g.player.yaw);
                        reach = Math.max(reach, (sp[0] - g.player.x) * fx + (sp[2] - g.player.z) * fz);
                        closest = Math.min(closest, (float) Math.hypot(sp[0] - partner.x, sp[2] - partner.z));
                    }
                    if (!shot && f.tech != null && f.s() >= x.keyT[2]) { shot = true; if (shots++ < 40) t.shot("melee-" + x.id); }
                }
                t.frames(20);
                grade(tr, faults);
                grade(tv, faults);
                boolean hit = m.landed.getOrDefault(x.id, 0) > landed0;
                System.out.printf("    (reach) %-16s gap %.2f  reach %.2f  closest to their centre %.2f  ideal %.2f  %s%n", x.id, gap, reach, closest, x.ideal, hit ? "landed" : "MISSED");
                if (!hit) missedTech.add(x.id);
                partner.unconsciousUntil = -1;
                for (int i = 0; i < 60 * 6 && partner.ragdoll != 0; i++) t.frames(1);
            }
            System.out.println("    (melee) thrown " + m.thrown + "; landed " + m.landed + "; missed " + missedTech);
            t.need("every technique is clean to MotionQa's limits " + faults, faults.isEmpty());
            t.need("every technique thrown at its own range lands " + missedTech, missedTech.isEmpty());

            // ---- combinations from presses: four quick clicks, each kept for the follow-through of the last
            squareUp(0.95f);
            t.frames(10);
            int combos0 = m.combos;
            var combo = t.motion.track("melee combination", g.player, striker());
            List<String> seq = new ArrayList<>();
            for (int k = 0; k < 4; k++) {
                g.controller.in.mainDown = true; t.frames(3); g.controller.in.mainDown = false;
                for (int i = 0; i < 16; i++) { t.frames(1); var f = m.of(g.player); if (f != null && f.tech != null && (seq.isEmpty() || !seq.get(seq.size() - 1).equals(f.tech.id + "#" + f.combo))) seq.add(f.tech.id + "#" + f.combo); }
            }
            for (int i = 0; i < 90 && m.of(g.player) != null && m.of(g.player).busy(); i++) t.frames(1);
            grade(combo, faults);
            System.out.println("    (melee) four presses: " + seq);
            t.need("presses chain into a combination (" + (m.combos - combos0) + " chained)", m.combos - combos0 >= 2);
            long distinct = seq.stream().map(s -> s.substring(0, s.indexOf('#'))).distinct().count();
            t.need("a combination varies its techniques (" + distinct + " different)", distinct >= 2);

            // ---- a timed guard against the partner's blow opens a counter
            squareUp(0.9f);
            t.frames(10);
            int counters0 = m.counters;
            m.force(partner, g.player, Techniques.byId("cross"));
            Melee.Fighter pf = m.of(partner);
            for (int i = 0; i < 60 && pf.tech != null && pf.s() < pf.tech.keyT[2] - 0.12f; i++) t.frames(1);
            g.controller.in.offDown = true; t.frames(4);
            g.controller.in.offDown = false;
            for (int i = 0; i < 40 && pf.tech != null; i++) t.frames(1);
            g.controller.in.mainDown = true; t.frames(3); g.controller.in.mainDown = false;
            String countered = "";
            for (int i = 0; i < 20; i++) { t.frames(1); var f = m.of(g.player); if (f != null && f.tech != null) countered = f.tech.id; }
            for (int i = 0; i < 60 && m.of(g.player).busy(); i++) t.frames(1);
            System.out.println("    (melee) after the timed guard: " + countered);
            t.need("a guard raised just before a blow lands opens a counter, and the next attack is one (" + countered + ")", m.counters > counters0);

            // ---- someone down: the attack is a ground strike
            squareUp(0.7f);
            t.frames(10);
            g.reactions.knockDown(partner, 0, -1, 110, partner.x, partner.y + 1.2f, partner.z);
            t.frames(40);
            g.controller.in.mainDown = true; t.frames(3); g.controller.in.mainDown = false;
            String ground = "";
            for (int i = 0; i < 20; i++) { t.frames(1); var f = m.of(g.player); if (f != null && f.tech != null) ground = f.tech.id; }
            if (!ground.isEmpty()) t.shot("melee-ground");
            for (int i = 0; i < 60 && m.of(g.player).busy(); i++) t.frames(1);
            System.out.println("    (melee) at someone down: " + ground);
            Technique gt = Techniques.byId(ground);
            t.need("at someone on the ground the attack is a ground strike (" + ground + ")", gt != null && gt.against == Technique.Against.DOWN);
            t.frames(200);
            t.need("every fighting animation is clean to MotionQa's limits " + faults, faults.isEmpty());
        } finally {
            t.drawAll = false; g.reviewCam = null;
            g.ui.console.core.set("ai_disabled", "0");
        }

        // ---- two residents fighting each other go through the same controller
        int thrown0 = m.thrown.values().stream().mapToInt(Integer::intValue).sum();
        squareUp(1.2f);
        // Mutual provocation makes residents stand their ground. Use unarmed locals.
        Npc first = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, partner.x, partner.z, 0);
        Npc other = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, partner.x + 1.2f, partner.z, 0);
        g.teleport(partner, partner.x + 30, DevCity.FLOOR, partner.z + 30);
        partner = first;
        for (Npc n : new Npc[]{first, other}) {
            n.hostileToPlayer = false;
            n.duty = null;
            for (var slot : new rpg.item.ItemDef.Slot[]{rpg.item.ItemDef.Slot.MAIN, rpg.item.ItemDef.Slot.OFF}) {
                var item = n.eq.get(slot);
                if (item == null) continue;
                n.eq.set(slot, null);
                g.objects.drop(item, n.x, n.y, n.z + 3);
            }
        }
        first.yaw = first.wantYaw = -(float) Math.PI / 2;
        other.yaw = other.wantYaw = (float) Math.PI / 2;
        g.reviewCam = null;
        partner.hp = partner.maxHp();
        g.teleport(g.player, g.player.x + 8, DevCity.FLOOR, g.player.z + 8);
        g.ai.provoked(partner, other);
        g.ai.provoked(other, partner);
        boolean npcSwung = false;
        t.drawAll = true;
        g.reviewCam = new float[]{partner.x + 3.5f, DevCity.FLOOR + 1.6f, partner.z, partner.x + 0.6f, DevCity.FLOOR + 1.1f, partner.z};
        var ta = t.motion.track("melee resident fight (a)", partner, striker().life(0.05f));
        var tb = t.motion.track("melee resident fight (b)", other, striker().life(0.05f));
        for (int i = 0; i < 60 * 20 && !npcSwung; i++) { t.frames(1); npcSwung = m.thrown.values().stream().mapToInt(Integer::intValue).sum() > thrown0; }
        t.frames(60 * 4);
        for (Npc n : new Npc[]{first, other})
            System.out.printf("    (sparring) %s goal %s target %d provoked %d loaded %s AI disabled %s outcome %s%n",
                    n.name, n.goal, n.fightTarget, n.provokedBy, n.loaded, g.aiDisabled(), n.lastOutcome);
        t.shot("melee-residents");
        List<String> npcFaults = new ArrayList<>();
        grade(ta, npcFaults); grade(tb, npcFaults);
        t.drawAll = false; g.reviewCam = null;
        t.need("two residents fighting are clean to MotionQa's limits " + npcFaults, npcFaults.isEmpty());
        System.out.println("    (melee) two residents: " + partner.name + " (" + m.profile(partner).main().title + ", " + dark.melee.Discipline.level(m.profile(partner).overall()) + ") and " + other.name + " (" + m.profile(other).main().title + ")");
        t.need("two residents fighting throw techniques through the melee controller", npcSwung);
        g.ai.calm(partner); g.ai.calm(other);
        partner = null;
    }

    /**
     * Knockouts (conscious, unconscious, dead): a fistfight's finishing blow puts the loser out cold, not dead; they lie
     * limp, think nothing, answer nothing; the last two hours go from their memory; they come round groggy; a blow on
     * someone out cold goes through. CITY_ONLY=knockout.
     */
    static void knockout() {
        t.section("Knockouts: conscious, unconscious, dead");
        CityChecks.daytime();
        CityChecks004.fresh();
        ring = null;
        var k = c.consciousness;
        squareUp(Techniques.byId("cross").ideal);
        // Settle the freshly spawned mover before contact. Keep the partner at the mark
        // during the wind-up so a civilian fleeing an earlier attempt cannot invalidate this case.
        partner.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.STANDOFF, 0, partner.x, partner.z,
                partner.yaw, false, g.time + 2, "waiting for the blow");
        t.frames(12);
        partner.remember(new rpg.ai.Memory("ASSAULT", 4242, partner.id, "City", g.state.minutes - 30, 1, "witnessed", 0, 0, "a recent thing"), 24);
        partner.remember(new rpg.ai.Memory("THEFT", 4243, partner.id, "City", g.state.minutes - 600, 1, "witnessed", 0, 0, "an old thing"), 24);
        t.need("someone standing is CONSCIOUS", k.state(partner) == dark.life.Consciousness.State.CONSCIOUS);
        partner.hp = 0.6f;
        long ko0 = k.knockouts;
        t.drawAll = true;
        var fall = t.motion.track("knockout (striker)", g.player, striker());
        for (int i = 0; i < 6 && k.knockouts == ko0; i++) {
            c.melee.force(g.player, partner, Techniques.byId("cross"));
            for (int f = 0; f < 60 && c.melee.of(g.player).busy(); f++) t.frames(1);
            t.frames(5);
        }
        partner.duty = null;
        t.frames(40);
        t.shot("knockout");
        var kr = fall.report();
        t.need("the knockout punch is clean to MotionQa " + kr.faults, kr.ok());
        System.out.println("    (ko) " + partner.name + ": " + k.state(partner) + ", hp " + partner.hp + ", out for " + k.remaining(partner) + " s, memories " + partner.memories.size());
        t.need("the finishing punch knocks out, not kills", partner.alive && k.state(partner) == dark.life.Consciousness.State.UNCONSCIOUS);
        t.need("out cold, the body is down (ragdoll held)", partner.ragdoll != 0 && partner.unconsciousUntil > g.time);
        t.need("out cold, they see nothing", !g.ai.canSee(partner, g.player));
        boolean recent = partner.memories.stream().anyMatch(m -> m.subject == 4242), old = partner.memories.stream().anyMatch(m -> m.subject == 4243);
        t.need("the last two hours are forgotten, older memories kept", !recent && old);
        // still down well past an ordinary fall
        t.frames(60 * 8);
        t.need("still down 8 s later", partner.ragdoll != 0 && k.unconscious(partner));
        // coming round
        k.wakeIn(partner, 0.5);
        for (int i = 0; i < 60 * 12 && (partner.ragdoll != 0 || k.unconscious(partner)); i++) t.frames(1);
        t.drawAll = false; g.reviewCam = null;
        t.need("they come round and get up, groggy", partner.alive && !k.unconscious(partner) && partner.ragdoll == 0 && k.groggy(partner));
        // a body out cold can still be finished
        // Even a limb hit must be lethal after the regeneration during the fall.
        partner.hp = partner.maxHp() * dark.combat.Ballistics.FIST * 0.4f;
        k.knockOut(partner, g.player, 0.5f, 0, -1);
        t.frames(30);
        g.combat.resolve(g.player, partner, 5, 5, rpg.item.ItemDef.DamageType.BLUNT, null, partner.x, partner.y + 0.3f, partner.z, "stomp", false);
        t.frames(10);
        t.need("a blow on someone out cold goes through (DEAD)", k.state(partner) == dark.life.Consciousness.State.DEAD);
        partner = null;
    }

    /**
     * The lockpick tool: refused without one (KLASP shows it unavailable), kept through death and arrest, out of reach in
     * custody; the 360-degree ring opens a lock (worked by hand and by the careful search); the window drawn. CITY_ONLY=lockpick.
     */
    static void lockpick() {
        t.section("Tools: the lockpick");
        CityChecks.daytime();
        CityChecks004.fresh();
        var p = g.player;
        var tools = c.tools;
        tools.take(p, dark.tools.Tools.Tool.LOCKPICK);
        rpg.objects.Door door = null;
        for (var o : g.objects.all()) if (o instanceof rpg.objects.Door d && !d.open && d.owner != 0 && d.owner != p.id) { door = d; break; }
        t.need("a door to try", door != null);
        if (door == null) return;
        door.setLocked(g, true);
        g.teleport(p, door.x + 1.2f, DevCity.FLOOR, door.z + 1.2f);
        t.frames(10);
        var opts = door.options(g, p);
        var pick = opts.stream().filter(o -> o.id().equals("lockpick")).findFirst().orElse(null);
        t.need("without a lockpick the option is there but unavailable, saying a lockpick is needed (" + (pick == null ? "none" : pick.reason()) + ")",
                pick != null && !pick.enabled() && pick.reason() != null && pick.reason().toLowerCase().contains("lockpick"));
        // a lockpick found as an item goes into the kit
        g.give(p, rpg.item.Items.LOCKPICK, 1);
        t.frames(60);
        t.need("a lockpick picked up goes into the tool kit", tools.owns(p, dark.tools.Tools.Tool.LOCKPICK) && p.count(rpg.item.Items.LOCKPICK) == 0);
        // the careful search opens every grade
        for (var d : rpg.interact.Lockpicking.Difficulty.values()) {
            door.setLocked(g, true);
            var at = g.lockpicking.begin(p, door, d);
            float secs = g.lockpicking.work(at);
            System.out.printf("    (lockpick) %s: %d pins, %.1f deg, opened %s in %.1f s%n", d.title, at.spots.length, at.width, at.open, secs);
            t.need(d.title + " lock opens to a careful hand", at.open && !door.locked);
        }
        door.setLocked(g, true);
        var slip = g.lockpicking.begin(p, door, rpg.interact.Lockpicking.Difficulty.values()[0]);
        slip.pick = slip.spot();
        for (int i = 0; i < 12; i++) g.lockpicking.tick(slip, 1f / 60, slip.spot());
        float partial = slip.progress;
        for (int i = 0; i < 30; i++) g.lockpicking.tick(slip, 1f / 60, slip.spot() + 120);
        t.need("losing the angle drains progress and keeps the lock shut",
                partial > 0 && !slip.inSpot && slip.progress == 0 && slip.interrupted == 1 && door.locked);
        g.lockpicking.abandon(slip);
        // by hand: the window up, the needle swept round to the spot and held, the ring filling pink
        door.setLocked(g, true);
        g.lockpicking.start(p, door);
        var at = g.ui.picking;
        t.need("the lock window opens", at != null);
        if (at != null) {
            float want = at.pick; boolean shotPink = false;
            for (int i = 0; i < 60 * 25 && !at.over; i++) {
                float spot = at.spot();
                float d = rpg.interact.Lockpicking.delta(spot, want);
                want += Math.max(-4, Math.min(4, d));
                at.aim = want;
                t.frames(1);
                if (!shotPink && at.progress > 0.5f) { shotPink = true; t.shot("lockpick-ring"); }
            }
            t.need("worked by hand, the ring fills and the lock opens", at.open && !door.locked);
            t.frames(90);
        }
        door.setLocked(g, true);
        g.lockpicking.start(p, door);
        var interrupted = g.ui.picking;
        p.restraint = rpg.actor.Actor.HELD;
        try { t.frames(1); } finally { p.restraint = 0; }
        t.need("being restrained cancels an open lockpick window", interrupted != null && interrupted.over && g.ui.picking == null && door.locked);
        // tools are kept through death and arrest, but out of reach in custody
        p.hp = 0; g.combat.bleedOutNow(p);
        t.frames(30);
        if (!p.alive && g.ui != null) { c.recovery.playerProceed(); }
        t.frames(30);
        t.need("the lockpick is kept through death", tools.owns(p, dark.tools.Tools.Tool.LOCKPICK));
        g.law.arrest(p, DevCity.CITY, null);
        t.frames(30);
        t.need("in custody the lockpick is held (owned, not usable)", tools.owns(p, dark.tools.Tools.Tool.LOCKPICK) && !tools.has(p, dark.tools.Tools.Tool.LOCKPICK));
        c.law.release();
        t.frames(10);
        t.need("released, the lockpick is back in hand", tools.has(p, dark.tools.Tools.Tool.LOCKPICK));
    }

    /**
     * Grappling through the controls alone: locked on, the grab key takes hold (front clinch, or rear from behind); the
     * attack alone strikes in the hold, with a direction it is a takedown that way; the let-go key shoves off; held by a
     * resident, the break-free key worked fast gets loose. Holds and takedowns graded by MotionQa. CITY_ONLY=grapple.
     */
    static void grapple() {
        t.section("Grappling: grab, strike, takedowns, let go, break free");
        CityChecks.daytime();
        CityChecks004.fresh();
        var m = c.melee; var gr = m.grapple;
        List<String> faults = new ArrayList<>();
        t.drawAll = true;
        g.ui.console.core.set("ai_disabled", "1");
        try {
            for (String way : new String[]{"front W", "front S", "front D", "rear W"}) {
                boolean rear = way.startsWith("rear");
                squareUp(0.8f);
                if (rear) { partner.yaw = 0; partner.wantYaw = 0; }   // facing away: taken from behind
                t.frames(10);
                partner.hp = partner.maxHp();
                g.player.sheathed = true;   // fists down: the grab key works on whoever is locked on regardless
                m.focus(g.player, 0);
                var tp = t.motion.track("grapple " + way + " (holder)", g.player, striker());
                var tv = t.motion.track("grapple " + way + " (held)", partner, struck(true));
                boolean took = m.grabKey(g.player);
                t.need(way + ": the grab key takes hold " + (rear ? "from behind" : "face to face") + ", fists up", took && gr.holding(g.player) && gr.of(g.player).rear == rear && !g.player.sheathed);
                t.need(way + ": in the hold the fight owns the action keys (not KLASP)", m.fightKeys(g.player));
                t.frames(30);
                if (way.equals("front W")) t.shot("grapple-clinch");
                if (way.equals("rear W")) t.shot("grapple-rear");
                // a strike in the hold (attack alone)
                float hp0 = partner.hp;
                m.attack(g.player, false, g.player.yaw, 0, 0);
                for (int i = 0; i < 40; i++) t.frames(1);
                t.need(way + ": the attack alone strikes in the hold", partner.hp < hp0);
                // attack with a direction: a takedown that way
                float fx = (float) -Math.sin(g.player.yaw), fz = (float) -Math.cos(g.player.yaw);
                float dx = way.endsWith("W") ? fx : way.endsWith("S") ? -fx : -fz, dz = way.endsWith("W") ? fz : way.endsWith("S") ? -fz : fx;
                float px = partner.x, pz = partner.z;
                m.attack(g.player, false, g.player.yaw, dx, dz);
                String kind = gr.of(g.player) == null ? "" : gr.of(g.player).kind;
                boolean shot = false;
                for (int i = 0; i < 60 && gr.holding(g.player); i++) { t.frames(1); if (!shot && gr.of(g.player) != null && gr.of(g.player).actT > 0.35f) { shot = true; t.shot("grapple-" + way.replace(' ', '-')); } }
                for (int i = 0; i < 50; i++) t.frames(1);
                float moved = (partner.x - px) * dx + (partner.z - pz) * dz;
                System.out.printf("    (grapple) %s: %s, thrown %.2f m along the direction, partner ragdoll %s%n", way, kind, moved, partner.ragdoll != 0);
                t.need(way + ": attack with the direction is a takedown that way (" + kind + ")", !gr.holding(g.player) && partner.ragdoll != 0 && moved > 0.2f);
                grade(tp, faults); grade(tv, faults);
                for (int i = 0; i < 60 * 6 && partner.ragdoll != 0; i++) t.frames(1);
            }
            // let go: the release key shoves off
            squareUp(0.8f); t.frames(10); m.focus(g.player, 0);
            m.grabKey(g.player); t.frames(20);
            m.releaseKey(g.player); t.frames(30);
            t.need("the let-go key ends the hold with a shove", !gr.holding(g.player) && gr.shoves > 0);
            // held by a resident: the break-free key worked fast gets loose; idle, it does not
            squareUp(0.8f); t.frames(10);
            partner.hp = partner.maxHp();
            var hold = gr.take(partner, g.player);
            t.need("a resident takes hold of the player", hold != null && gr.held(g.player));
            t.need("held, the fight keys are live", m.fightKeys(g.player));
            int escapes0 = (int) gr.escapes;
            var th = t.motion.track("grapple held (player)", g.player, struck(false));
            for (int i = 0; i < 60 * 6 && gr.held(g.player); i++) { if (i % 5 == 0) m.breakFreeKey(g.player); t.frames(1); }
            grade(th, faults);
            t.need("pressing break free fast gets loose", gr.escapes > escapes0 && !gr.held(g.player));
            t.need("every grapple animation is clean to MotionQa's limits " + faults, faults.isEmpty());
        } finally {
            t.drawAll = false; g.reviewCam = null;
            g.ui.console.core.set("ai_disabled", "0");
            for (var x : new ArrayList<>(gr.grips)) gr.grips.remove(x);
        }
    }
}
