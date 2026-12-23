package dark;

import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import rpg.ai.Npc;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

/**
 * Chaos rounds: the police, SWAT and Military against scenes put together at random (a seeded fuzzer). Scripted
 * scenarios test what we thought of; these throw combinations at the response nobody wrote a check for - gunmen in a
 * crowd, a group opening up on an officer, a robbery and a shooting at once, the player wanted in the middle of it - in
 * different places, and watch rules that must hold whatever happens:
 * <ul>
 * <li><b>Blue on blue.</b> No officer or soldier hits another.</li>
 * <li><b>Bystanders.</b> No officer or soldier hits a bystander.</li>
 * <li><b>Stuck.</b> Nobody sent somewhere stands still for 25 s short of it.</li>
 * <li><b>Ignored gunfire.</b> No fit officer stays idle 10 s within 30 m of someone shooting.</li>
 * <li><b>Walked away.</b> Every shooter ends the round dead, down, in custody or with a case open on them.</li>
 * <li><b>Abandoned.</b> No case is left with nobody on it while its suspect is free.</li>
 * <li><b>No exceptions.</b></li>
 * </ul>
 * Each violation prints its round's seed: CITY_CHAOS_SEED=s CITY_CHAOS_ROUNDS=1 replays that round exactly.
 * CITY_CHAOS_ROUNDS sets how many rounds (default 6).
 */
final class CityChecksChaos {
    private CityChecksChaos() {}

    enum Kind { GUNMEN_IN_CROWD, GROUP_ON_OFFICER, ROBBERY_AND_SHOOTING, WANTED_PLAYER_AND_GUNMAN }

    /** Guns in trained hands: aimed at the runner, not ahead of them; held for anyone in the line; three rounds to a burst. CITY_ONLY=gunlines. */
    static void gunlines() {
        t.section("Guns: aim, line of fire and bursts");
        CityChecks.daytime();
        CityChecks004.fresh();
        g.ui.console.core.set("ai_disabled", "1");
        Npc cop = null, mark = null, other = null;
        try {
            float[] at = CityChecks005.clearSpot(g.player.x, g.player.z, 3, 12);
            float x = at[0], z = at[1];
            g.teleport(g.player, x + 2.5f, DevCity.FLOOR, z + 11);
            for (Npc n : g.npcs) if (n.alive && Math.abs(n.x - x) < 5 && Math.abs(n.z - z) < 30) { float[] out = CityChecks005.clearSpot(x + 50, z, 1, 1); g.teleport(n, out[0], DevCity.FLOOR, out[1]); }
            cop = dark.ai.People.make(g, dark.ai.People.Kind.SWAT, x, z + 9, 0);
            mark = dark.ai.People.make(g, dark.ai.People.Kind.BERSERKER, x, z - 5, 0);
            other = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, x + 2, z - 1, 0);
            t.frames(20);
            cop.eq.set(rpg.item.ItemDef.Slot.MAIN, new rpg.item.ItemStack(rpg.item.Items.find("burst_rifle"), 1));
            var gun = cop.eq.get(rpg.item.ItemDef.Slot.MAIN); gun.charges = 20;
            cop.fightTarget = mark.id; cop.cs.reload = 0; cop.cs.aim = 1; cop.sheathed = false;
            mark.vx = 5;
            float[] aim = g.combat.leadAim(cop, mark, mark.chestY());
            mark.vx = 0;
            float off = (float) Math.abs(Math.tan(aim[0] - Math.atan2(-(mark.x - cop.x), -(mark.z - cop.z)))) * cop.distTo(mark);
            t.need("a gun is aimed at someone running, not metres ahead of them (" + off + " m off)", off < 0.4f);
            float straight = (float) Math.atan2(-(mark.x - cop.x), -(mark.z - cop.z));
            g.teleport(other, (cop.x + mark.x) / 2, DevCity.FLOOR, (cop.z + mark.z) / 2); t.frames(5);
            t.need("the shot is held while somebody stands in the line", !c.firearms.fire(cop, straight, 0) && gun.charges == 20);
            g.teleport(other, x + 3, DevCity.FLOOR, z + 9); t.frames(5);
            cop.cs.reload = 0;
            cop.sheathed = false; cop.sheatheAt = -999;
            var blocker = c.firearms.unsafeShot(cop, mark);
            t.need("it goes once they're clear" + (blocker == null ? "" : " (" + blocker.name + " at " + Math.round(blocker.x) + "," + Math.round(blocker.z) + ")"), c.firearms.fire(cop, straight, 0.3f));
            // the burst in a civilian's hands: an officer with nobody to shoot puts the gun away halfway through
            t.frames(60);
            other.eq.set(rpg.item.ItemDef.Slot.MAIN, new rpg.item.ItemStack(rpg.item.Items.find("burst_rifle"), 1));
            gun = other.eq.get(rpg.item.ItemDef.Slot.MAIN); gun.charges = 20; other.cs.reload = 0; other.sheathed = false; other.sheatheAt = -999;
            c.firearms.fire(other, 0, 0.5f);
            t.frames(150);
            t.need("a burst is three rounds (" + (20 - gun.charges) + ")", gun.charges == 17);
        } finally {
            g.ui.console.core.set("ai_disabled", "0");
            // a berserker left standing in town ruined every section after this one
            for (Npc n : new Npc[]{cop, mark, other}) if (n != null) g.ai.discard(n);
        }
    }

    static void chaos() {
        t.section("Chaos: random scenes against the police, SWAT and Military");
        int rounds = Integer.parseInt(System.getenv().getOrDefault("CITY_CHAOS_ROUNDS", CityChecks.QUICK ? "2" : "6"));
        long base = Long.parseLong(System.getenv().getOrDefault("CITY_CHAOS_SEED", "7001"));
        Map<String, List<String>> broken = new HashMap<>();
        for (String rule : new String[]{"blue on blue", "bystanders", "stuck", "ignored gunfire", "walked away", "abandoned", "exceptions"}) broken.put(rule, new ArrayList<>());
        for (int r = 0; r < rounds; r++) {
            long seed = base + r;
            CityChecks004.fresh();
            try { round(seed, broken); }
            catch (RuntimeException e) { e.printStackTrace(System.out); broken.get("exceptions").add("seed " + seed + ": " + e); }
            c.enforcement.devWanted(0);
        }
        for (var e : broken.entrySet()) if (!e.getValue().isEmpty()) System.out.println("    (chaos) " + e.getKey() + ": " + e.getValue());
        t.need("no officer or soldier hits another " + broken.get("blue on blue"), broken.get("blue on blue").isEmpty());
        t.need("no officer or soldier hits a bystander " + broken.get("bystanders"), broken.get("bystanders").isEmpty());
        t.need("nobody sent somewhere stands stuck short of it " + broken.get("stuck"), broken.get("stuck").isEmpty());
        t.need("no fit officer stays idle near gunfire " + broken.get("ignored gunfire"), broken.get("ignored gunfire").isEmpty());
        t.need("every shooter ends dead, down, held or wanted " + broken.get("walked away"), broken.get("walked away").isEmpty());
        t.need("no case is left with nobody on it " + broken.get("abandoned"), broken.get("abandoned").isEmpty());
        t.need("no exceptions in " + rounds + " rounds " + broken.get("exceptions"), broken.get("exceptions").isEmpty());
    }

    private static void round(long seed, Map<String, List<String>> broken) {
        Random rng = new Random(seed);
        Kind kind = Kind.values()[rng.nextInt(Kind.values().length)];
        CityChecksEvents.bind();
        c.loadout.holsterHand(); c.klasp.aimHeld = false;
        CityChecksEvents.hour(9 + rng.nextInt(12));
        // somewhere in town: in front of a place picked by the seed
        List<DevCity.Place> places = new ArrayList<>();
        for (DevCity.Place p : DevCity.PLACES) if (p.use != DevCity.Use.PARK && p.use != DevCity.Use.PLAZA && p.x1 - p.x0 < 60) places.add(p);
        DevCity.Place at = places.get(rng.nextInt(places.size()));
        float[] p = CityChecks005.clearSpot(at.cx(), at.z1 + 4, 6, 6);
        g.teleport(g.player, p[0] - 36, DevCity.FLOOR, p[1]); t.frames(4);
        List<Npc> crowd = new ArrayList<>(), shooters = new ArrayList<>();
        int people = 3 + rng.nextInt(6);
        for (int i = 0; i < people; i++) {
            double a = rng.nextDouble() * 2 * Math.PI; float d = 3 + rng.nextFloat() * 6;
            crowd.add(dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + (float) Math.sin(a) * d, p[1] + (float) Math.cos(a) * d, 0));
        }
        t.frames(10);
        Npc cop = CityChecksStress.officerNear(p[0] - 14, p[1]);
        cop.duty = null; cop.hunt = null; cop.fightTarget = 0;
        float[] cp = CityChecks005.clearSpot(p[0] - 12 - rng.nextInt(8), p[1] + rng.nextInt(9) - 4, 1, 1);
        g.teleport(cop, cp[0], DevCity.FLOOR, cp[1]);
        String what = kind + " at " + at.name;
        switch (kind) {
            case GUNMEN_IN_CROWD -> {
                for (int i = 0, n = 1 + rng.nextInt(2); i < n; i++) {
                    Npc m = dark.ai.People.make(g, dark.ai.People.Kind.BERSERKER, p[0] + rng.nextInt(5) - 2, p[1] + rng.nextInt(5) - 2, 0);
                    m.hostileToPlayer = false; shooters.add(m);
                    Npc mark = crowd.get(rng.nextInt(crowd.size()));
                    g.ai.provoked(m, mark); m.provokedUntil = g.time + 600; c.policeArms.ready(m, mark);
                }
            }
            case GROUP_ON_OFFICER -> {
                for (int i = 0, n = 2 + rng.nextInt(2); i < n; i++) {
                    Npc m = dark.ai.People.make(g, dark.ai.People.Kind.MAFIA, p[0] + 2, p[1] - 2 + i * 2, 0);
                    m.hostileToPlayer = false; shooters.add(m);
                }
                t.frames(10);
                for (Npc m : shooters) { m.yaw = m.wantYaw = (float) Math.atan2(-(cop.x - m.x), -(cop.z - m.z)); g.ai.provoked(m, cop); m.provokedUntil = g.time + 600; m.cs.lastAttacker = cop.id; m.cs.lastHurt = g.time; c.policeArms.ready(m, cop); }
            }
            case ROBBERY_AND_SHOOTING -> {
                Npc crook = dark.ai.People.make(g, dark.ai.People.Kind.MUGGER, p[0] + 4, p[1] - 4, 0);
                crook.hostileToPlayer = false;
                Npc victim = crowd.get(0);
                g.teleport(victim, crook.x + 1.2f, DevCity.FLOOR, crook.z);
                g.law.crime(crook, "ROBBERY", victim.id, 40, null, g.state.newRequestId());
                // and a shooting across the street at the same moment
                Npc m = dark.ai.People.make(g, dark.ai.People.Kind.BERSERKER, p[0] - 4, p[1] + 14, 0);
                m.hostileToPlayer = false; shooters.add(m);
                Npc mark = crowd.get(crowd.size() - 1);
                g.ai.provoked(m, mark); m.provokedUntil = g.time + 600; c.policeArms.ready(m, mark);
            }
            case WANTED_PLAYER_AND_GUNMAN -> {
                c.enforcement.devWanted(1 + rng.nextInt(3));
                Npc m = dark.ai.People.make(g, dark.ai.People.Kind.BERSERKER, p[0], p[1], 0);
                m.hostileToPlayer = false; shooters.add(m);
                Npc mark = crowd.get(rng.nextInt(crowd.size()));
                g.ai.provoked(m, mark); m.provokedUntil = g.time + 600; c.policeArms.ready(m, mark);
            }
        }
        System.out.printf("    (chaos) seed %d: %s, %d people, %d shooter(s), officer %s%n", seed, what, crowd.size(), shooters.size(), cop.name);
        Set<Long> lawful = new LinkedHashSet<>();
        Set<Long> bystanders = new LinkedHashSet<>();
        for (Npc n : crowd) bystanders.add(n.id);
        int hits0 = c.firearms.hitLog.size();
        Map<Long, float[]> lastMove = new HashMap<>();   // officer -> {x, z, since}
        Map<Long, Double> idleSince = new HashMap<>();
        Set<String> seen = new LinkedHashSet<>();
        double start = g.time;
        for (int i = 0; i < 60 * 120; i++) {
            t.frames(1);
            if (i % 30 != 0) continue;
            // hits since the round began
            var log = c.firearms.hitLog;
            for (int k = Math.max(hits0, 0); k < log.size(); k++) {
                long[] h = log.get(k);
                if (!(g.actor(h[0]) instanceof Npc s) || !(s.watch() || s.soldier)) continue;
                if (g.actor(h[1]) instanceof Npc v && (v.watch() || v.soldier) && seen.add("bb" + h[0] + ":" + h[1])) broken.get("blue on blue").add("seed " + seed + ": " + s.name + " hit " + v.name);
                if (bystanders.contains(h[1]) && seen.add("by" + h[0] + ":" + h[1])) broken.get("bystanders").add("seed " + seed + ": " + s.name + " hit " + g.nameOf(h[1]));
            }
            hits0 = log.size();
            boolean firing = false;
            for (Npc m : shooters) if (m.alive && c.policeArms.firedRecently(m)) firing = true;
            for (Npc n : g.npcs) {
                if (!n.alive || c.consciousness.unconscious(n)) lastMove.remove(n.id);   // lying there dead isn't being stuck
                if (!(n.watch() || n.soldier) || !n.alive || !n.loaded || n.distTo(p[0], p[1]) > 120 || g.law.inCustody(n)) continue;
                lawful.add(n.id);
                // stuck: sent somewhere, not there, not moving
                if (n.duty != null && !n.duty.arrived() && n.ragdoll == 0) {
                    float[] lm = lastMove.get(n.id);
                    if (lm == null || Math.hypot(n.x - lm[0], n.z - lm[1]) > 0.5f) lastMove.put(n.id, new float[]{n.x, n.z, (float) (g.time - start)});
                    else if (g.time - start - lm[2] > 25 && seen.add("st" + n.id + n.duty.kind))
                        broken.get("stuck").add(String.format("seed %d: %s at (%.1f, %.1f, %.1f) on %s '%s' (%s) bound for %.1f, %.1f, %.1f; goal %s, legs %s, fails %d, paused %.0f s, seat %d, work %b, speed %.1f, hp %.0f, busy %b, fight %d", seed, n.name, n.x, n.y, n.z, n.duty.kind, n.duty.why, n.lastOutcome, n.duty.x, n.duty.y, n.duty.z, n.goal, n.legs == null ? "none" : n.legAt + "/" + n.legs.length, n.failStreak, Math.max(0, n.navPauseUntil - g.time), n.seatFurniture, g.interact.of(n) != null, Math.hypot(n.vx, n.vz), (float) n.hp, n.cs.busy(), n.fightTarget));
                } else lastMove.remove(n.id);
                // idle within 30 m of someone shooting
                boolean near = false;
                for (Npc m : shooters) if (m.alive && n.distTo(m) < 30 && c.policeArms.firedRecently(m)) near = true;
                boolean idle = n.goal == rpg.ai.Brain.Goal.IDLE || n.goal == rpg.ai.Brain.Goal.WANDER || n.goal == rpg.ai.Brain.Goal.SOCIALIZE || n.goal == rpg.ai.Brain.Goal.SLEEP;
                boolean fit = n.hp >= n.maxHp() * 0.25f && n.ragdoll == 0;
                if (firing && near && idle && fit) {
                    idleSince.putIfAbsent(n.id, g.time);
                    if (g.time - idleSince.get(n.id) > 10 && seen.add("ig" + n.id))
                        broken.get("ignored gunfire").add(String.format("seed %d: %s %s (%s)", seed, n.name, n.goal, n.goalReason));
                } else idleSince.remove(n.id);
            }
        }
        // the end of the round: where every shooter and every case stands
        for (Npc m : shooters) {
            boolean done = !m.alive || c.recovery.isDowned(m) || g.law.inCustody(m) || c.apprehension.cases.containsKey(m.id) || c.records.hasWarrant(m.id) || c.records.stars(m.id) > 0;
            boolean fired = false;
            for (long[] h : c.firearms.hitLog) if (h[0] == m.id) fired = true;
            if (!done && (fired || c.policeArms.firedRecently(m)))
                broken.get("walked away").add(String.format("seed %d: %s at (%.0f, %.0f) %s '%s'", seed, m.name, m.x, m.z, m.goal, m.lastOutcome));
        }
        for (var e : c.apprehension.cases.entrySet()) {
            var cs = e.getValue();
            if (!(g.actor(e.getKey()) instanceof Npc s) || !s.alive || g.law.inCustody(s)) continue;
            boolean anyone = false;
            for (long o : cs.officers) if (g.actor(o) instanceof Npc on && on.alive) anyone = true;
            if (!anyone && cs.step != dark.law.Apprehension.Step.SURRENDER)
                broken.get("abandoned").add(String.format("seed %d: %s's case (%s) has nobody on it", seed, s.name, cs.step));
        }
        System.out.printf("    (chaos) seed %d done: %d law in play, %d shooter(s) dead/down/held %d%n", seed, lawful.size(), shooters.size(),
                shooters.stream().filter(m -> !m.alive || c.recovery.isDowned(m) || g.law.inCustody(m)).count());
    }
}
