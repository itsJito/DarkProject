package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.world.DevCity;
import rpg.world.Blocks;
import java.util.ArrayList;
import dark.item.Guns;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.ai.Npc;
import rpg.item.ItemStack;

/**
 * Stress checks for the emergency response (gamefixes Last TODO): set-piece incidents run on the live simulation and
 * graded against how real police work them - a measured after-action record rather than a script. Every check prints
 * its numbers, so a regression shows how the response got worse, not only that it did.
 */
final class CityChecksStress {
    private CityChecksStress() {}

    /** The arrest mechanic and the fights around it, each from a fresh scene (CITY_ONLY=allArrest). */
    static void arrestSet() {
        CityChecks004.fresh(); arrestOneStar();
        CityChecks004.fresh(); arrestBeaten();
        CityChecks004.fresh(); npcSubdued();
        CityChecks004.fresh(); npcKnockedOut();
        CityChecks004.fresh(); deadSuspect();
        CityChecks004.fresh(); deathClearsWanted();
        CityChecks004.fresh(); wantedHeat();
        CityChecks004.fresh(); fixesBatch();
        CityChecks004.fresh(); arrestResist();
        CityChecks004.fresh(); arrestComply();
        CityChecks004.fresh(); escortToCell();
        CityChecks004.fresh(); arrestStress();
        CityChecks004.fresh(); resistBreakouts();
        CityChecks004.fresh(); canineRecall();
        CityChecks004.fresh(); emsScenes();
        CityChecks004.fresh(); emsTriage();
        CityChecks004.fresh(); emsWitness();
        CityChecks004.fresh(); familyWord();
        CityChecksHeist.burglary();
        CityChecks004.fresh(); escortStress();
        CityChecks004.fresh(); handContact();
        CityChecks004.fresh(); streetFight();
        CityChecks004.fresh(); armedGroup();
        CityChecks004.fresh(); breachDoctrine();
        CityChecks004.fresh(); takedowns();
        CityChecks004.fresh(); npcTakedowns();
    }
    static void all() {
        CityChecks004.fresh(); civilianShot();
        CityChecks004.fresh(); witnessedKilling();
        CityChecks004.fresh(); fleeingSuspect();
        // these two want a street with nobody else's corpses on it
        CityChecks004.fresh(); murderCase();
        CityChecks004.fresh(); aftermath();
        CityChecks004.fresh(); activeShooter();
        CityChecks004.fresh(); twoIncidents();
        CityChecks004.fresh(); armedGroup();
        CityChecks004.fresh(); shootout();
        CityChecks004.fresh(); swatRaid();
        CityChecks004.fresh(); breachDoctrine();
        CityChecks004.fresh(); streetFight();
        CityChecks004.fresh(); lifeSweep();
        CityChecks004.fresh(); shopTalk();
        CityChecks004.fresh(); handContact();
        CityChecks004.fresh(); arrestOneStar();
        CityChecks004.fresh(); arrestBeaten();
        CityChecks004.fresh(); npcSubdued();
        CityChecks004.fresh(); npcKnockedOut();
        CityChecks004.fresh(); deadSuspect();
        CityChecks004.fresh(); deathClearsWanted();
        CityChecks004.fresh(); arrestResist();
        CityChecks004.fresh(); arrestComply();
        CityChecks004.fresh(); escortToCell();
        CityChecks004.fresh(); arrestStress();
        CityChecks004.fresh(); resistBreakouts();
        CityChecks004.fresh(); canineRecall();
        CityChecks004.fresh(); dogTracksKiller();
        CityChecks004.fresh(); emsScenes();
        CityChecks004.fresh(); emsSameScene();
        CityChecks004.fresh(); emsTriage();
        CityChecks004.fresh(); emsJudgement();
        CityChecksHeist.burglary();
        CityChecks004.fresh(); escortStress();
        CityChecks004.fresh(); gunfireNerves();
        CityChecks004.fresh(); personalSpace();
        CityChecks004.fresh(); strangers();
        CityChecks004.fresh(); fireCrowd();
        CityChecks004.fresh(); spareTime();
        CityChecks004.fresh(); shootoutNight();
    }

    /** A crowd on a street at midday, the player well back (the incident is not about them), the police moved away. */
    static float[] scene(int crowd, List<Npc> people) {
        CityChecksEvents.bind();
        c.loadout.holsterHand(); c.klasp.aimHeld = false;
        CityChecksEvents.hour(13);
        float[] p = CityChecks005.clearSpot(DevCity.spawnX + 34, DevCity.spawnZ + 10, 6, 6);
        g.teleport(g.player, p[0] - 38, DevCity.FLOOR, p[1]); t.frames(4);
        for (int i = 0; i < crowd; i++) {
            double a = i * 2 * Math.PI / crowd;
            float x = p[0] + (float) Math.sin(a) * (3 + i % 3 * 2), z = p[1] + (float) Math.cos(a) * (3 + i % 3 * 2);
            people.add(dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, x, z, 0));
        }
        t.frames(10);
        return p;
    }
    /** The player plants themselves on somebody's toes and stays there: a shuffle, a warning, then they've had it. */
    static void personalSpace() {
        t.section("Stress: standing far too close to a stranger");
        CityChecks.daytime();
        float[] p = CityChecks005.clearSpot(g.player.x + 6, g.player.z + 6, 5, 5);
        Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0], p[1], 0);
        t.frames(30);
        var s = c.life.space; int e0 = s.edged, w0 = s.warned, l0 = s.left, q0 = s.squared;
        double start = g.time, edged = -1, warned = -1, done = -1; List<String> said = new ArrayList<>();
        n.duty = null; g.teleport(n, p[0], DevCity.FLOOR, p[1]);
        for (int i = 0; i < 60 * 45 && done < 0; i++) {
            if (i % 6 == 0 && n.distTo(g.player) > .95f) {   // wherever they shuffle to, right behind them
                float dx = g.player.x - n.x, dz = g.player.z - n.z, d = Math.max(.01f, (float) Math.hypot(dx, dz));
                g.teleport(g.player, n.x + dx / d * .85f, n.y, n.z + dz / d * .85f);
                n.wantYaw = (float) Math.atan2(-(g.player.x - n.x), -(g.player.z - n.z));
            }
            t.frames(1);
            if (n.speech != null && (said.isEmpty() || !said.get(said.size() - 1).equals(n.speech))) said.add(n.speech);
            if (edged < 0 && s.edged > e0) edged = g.time - start;
            if (warned < 0 && s.warned > w0) warned = g.time - start;
            if (s.left > l0 || s.squared > q0) done = g.time - start;
        }
        System.out.printf("    (space) %s, %s: uneasy %.1f s, warned %.1f s, had enough %.1f s, irritation %.2f, said %s%n", n.name, dark.social.Temperament.of(n), edged, warned, done, s.irritation(n), said);
        t.need("they're let off a couple of seconds before it bothers them", edged > 2);
        t.need("uneasy, then a warning, then they've had enough, in that order", edged > 0 && warned > edged && done > warned);
        g.teleport(g.player, p[0] + 25, DevCity.FLOOR, p[1]);
        t.frames(60 * 40);
        t.need("left alone, they calm down (" + String.format("%.2f", s.irritation(n)) + ")", s.irritation(n) < .1f);
    }

    /** Tailing somebody, creeping about, and meeting whoever hurt you last: what people make of it with nobody telling them. */
    static void strangers() {
        t.section("Stress: people notice who's behind them, who's creeping about, and who hurt them");
        CityChecks.daytime();
        var w = c.life.wary; List<String> said = new ArrayList<>();
        // walk in their footsteps, a few seconds back, wherever they happen to be going
        List<Npc> walkers = new ArrayList<>();
        for (Npc n : g.npcs) if (n.alive && n.loaded && !n.combatant() && !n.watch() && n.duty == null && n.routine != null && Math.hypot(n.vx, n.vz) > .8 && !c.ems.onCrew(n)) walkers.add(n);
        double noticed = -1; float most = 0; String who = "-";
        for (Npc n : walkers.subList(0, Math.min(8, walkers.size()))) {
            java.util.ArrayDeque<float[]> steps = new java.util.ArrayDeque<>(); double start = g.time;
            for (int i = 0; i < 60 * 80 && n.alive && n.loaded; i++) {
                if (i % 6 == 0) { steps.add(new float[]{n.x, n.y, n.z}); if (steps.size() > 25) { float[] at = steps.poll(); if (Math.hypot(at[0] - n.x, at[2] - n.z) > 2) g.teleport(g.player, at[0], at[1], at[2]); } }
                t.frames(1);
                if (i % 900 == 899) System.out.printf("      (wary) %s: %s%n", n.name, w.describe(n, g.player));
                if (n.speech != null && !said.contains(n.speech)) said.add(n.speech);
                most = Math.max(most, w.suspicion(n, g.player.id));
                if (noticed < 0 && w.suspicion(n, g.player.id) > 0) { noticed = g.time - start; who = n.name; }
            }
            if (noticed > 0) break;
        }
        System.out.printf("    (wary) %d walkers; %s noticed after %.0f s, suspicion got to %.2f, said %s%n", walkers.size(), who, noticed, most, said);
        t.need("somebody followed round a few corners notices, and not straight away", noticed > 10);
        t.need("and it builds while it carries on (" + String.format("%.2f", most) + ")", most > .25f);
        // creeping about in front of somebody with an officer in earshot
        float[] p = CityChecks005.clearSpot(g.player.x + 6, g.player.z + 6, 5, 5);
        Npc eye = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0], p[1], 0); settle(eye);
        Npc cop = officerNear(p[0] + 9, p[1] + 3); cop.duty = null; cop.hunt = null; g.ai.calm(cop);
        int r0 = w.reported, w0 = w.words; said.clear();
        for (int i = 0; i < 60 * 60 && w.words == w0; i++) {
            if (i % 10 == 0) { g.teleport(g.player, p[0], DevCity.FLOOR, p[1] - 6); eye.wantYaw = eye.yaw = (float) Math.atan2(-(g.player.x - eye.x), -(g.player.z - eye.z)); }
            g.controller.in.sneak = true;
            t.frames(1);
            if (i % 600 == 300) System.out.printf("      (wary) %s, sneaking %s: %s%n", eye.name, g.player.sneaking, w.describe(eye, g.player));
            for (Npc n : List.of(eye, cop)) if (n.speech != null && !said.contains(n.name + ": " + n.speech)) said.add(n.name + ": " + n.speech);
        }
        g.controller.in.sneak = false;
        System.out.printf("    (wary) creeping: suspicion %.2f, reported %d, officer had a word %d, said %s%n", w.suspicion(eye, g.player.id), w.reported - r0, w.words - w0, said);
        t.need("creeping about in plain view gets pointed out to the officer", w.reported > r0);
        t.need("who comes over and has a word", w.words > w0);
        g.teleport(g.player, p[0] - 30, DevCity.FLOOR, p[1]);
        // somebody hurt them. half a minute later there they are again
        Npc hurt = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0], p[1] + 5, 0), did = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 28, p[1] + 5, 0); settle(hurt); settle(did);
        hurt.remember(new rpg.ai.Memory("ASSAULT", did.id, hurt.id, DevCity.CITY, g.state.minutes, 1, "personal", g.state.newEntityId(), 0, "hit them"), 24);
        t.frames(60 * 22);
        float held = w.grievance(hurt, did.id); int c0 = w.confronted, a0 = w.avoided; said.clear();
        for (int i = 0; i < 60 * 15 && w.confronted == c0 && w.avoided == a0; i++) { if (i % 30 == 0) { g.teleport(did, hurt.x + 5, DevCity.FLOOR, hurt.z); hurt.wantYaw = hurt.yaw = (float) Math.atan2(-(did.x - hurt.x), -(did.z - hurt.z)); } t.frames(1); }
        if (hurt.speech != null) said.add(hurt.speech);
        System.out.printf("    (wary) %s, %s: grievance %.2f, confronted %d, avoided %d, said %s%n", hurt.name, dark.social.Temperament.of(hurt), held, w.confronted - c0, w.avoided - a0, said);
        t.need("they hold it against whoever did it (" + String.format("%.2f", held) + ")", held >= .29f);
        t.need("and either have it out or keep well away", w.confronted + w.avoided > c0 + a0);
        // then they see them in cuffs
        t.frames(60 * 21); hurt.duty = null; did.restraint = 1; int g0 = w.gloats; String last = "";
        for (int i = 0; i < 60 * 15 && w.gloats == g0; i++) { if (i % 30 == 0) { g.teleport(did, hurt.x + 5, DevCity.FLOOR, hurt.z); hurt.wantYaw = hurt.yaw = (float) Math.atan2(-(did.x - hurt.x), -(did.z - hurt.z)); } did.restraint = 1; t.frames(1); if (hurt.speech != null) last = hurt.speech; }
        System.out.println("    (wary) seeing them in cuffs: \"" + last + "\"");
        t.need("seeing them in cuffs gets a word out of them", w.gloats > g0);
        did.restraint = 0;
        // a soldier walks past
        int s0 = w.stared; Npc soldier = dark.ai.People.make(g, dark.ai.People.Kind.SOLDIER, p[0] + 4, p[1], 0);
        t.frames(60 * 4);
        t.need("a soldier on the street turns heads (" + (w.stared - s0) + ")", w.stared > s0);
        for (Npc n : List.of(eye, hurt, did, soldier)) if (n.alive) g.ai.discard(n);
        t.frames(60 * 12);
        t.need("nobody walks round with an arrest job for somebody who's gone", g.npcs.stream().noneMatch(n -> n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.APPREHEND && c.apprehension.cases.values().stream().noneMatch(k -> k.officers.contains(n.id))));
    }

    /** One shot in the air on a street with a dozen people on it: who runs, who looks, who couldn't care less, and whether they get over it. */
    static void gunfireNerves() {
        t.section("Stress: a gunshot on a busy street, and everybody's nerves after it");
        CityChecks.daytime();
        g.ui.console.core.set("ai_ignore_player", "1");
        float[] p = CityChecks005.clearSpot(g.player.x + 30, g.player.z + 10, 6, 6);
        final int crowd = 12;
        List<Npc> street = new ArrayList<>();
        for (int i = 0; i < crowd; i++) {
            double a = i * Math.PI * 2 / crowd; float d = i % 3 == 0 ? 9 : i % 3 == 1 ? 16 : 24;
            float[] at = CityChecks005.clearSpot(p[0] + (float) Math.cos(a) * d, p[1] + (float) Math.sin(a) * d, 1, 1);
            Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, at[0], at[1], 0);
            if (n == null) continue;
            street.add(n);
        }
        Npc shooter = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0], p[1], 0);
        t.frames(60);
        var def = rpg.item.Items.find("pistol");
        var gun = new rpg.item.ItemStack(def, 1); gun.charges = 6; g.state.mint(def, 1);
        shooter.eq.set(def.slot, gun); shooter.sheathed = false;
        var m = c.life.motives; int ran = m.ran, looked = m.looked, on = m.carriedOn, came = m.came;
        boolean fired = c.firearms.fire(shooter, 0, 1.3f);
        shooter.sheathed = true;
        t.frames(30);
        float top = 0; int scared = 0;
        for (Npc n : street) { float f = m.fear(n); top = Math.max(top, f); if (f > .05f) scared++;
            System.out.printf("    (nerves) %-12s %-11s %4.0f m: fear %.2f, %s, %s \"%s\"%n", n.name.split(" ")[0], dark.social.Temperament.of(n), n.distTo(p[0], p[1]), f, m.choose(n), n.goal, n.speech == null ? "" : n.speech); }
        t.need("the gun goes off and the street hears it (" + scared + " of " + street.size() + " frightened, worst " + String.format("%.2f", top) + ")", fired && scared >= 8);
        int r = m.ran - ran, l = m.looked - looked, k = m.carriedOn - on;
        // a hard case only runs from what's right on top of them; a soft one doesn't hang about to find out
        long stood = street.stream().filter(n -> dark.social.Temperament.of(n).fight >= .5f && dark.social.Temperament.of(n).flee == 0 && m.fear(n) > .05f && m.fear(n) < .35f && n.goal == rpg.ai.Brain.Goal.HIDE).count();
        long froze = street.stream().filter(n -> dark.social.Temperament.of(n).flee >= .5f && m.fear(n) > .35f && n.goal != rpg.ai.Brain.Goal.HIDE && n.goal != rpg.ai.Brain.Goal.FLEE).count();
        t.need("what they do fits who they are (ran " + r + ", looked " + l + ", carried on " + k + "; hard cases who bolted " + stood + ", soft ones who stood there " + froze + ")", r >= 2 && stood == 0 && froze == 0);
        t.frames(60 * 4);
        long hid = street.stream().filter(n -> n.goal == rpg.ai.Brain.Goal.HIDE || n.goal == rpg.ai.Brain.Goal.FLEE).count();
        int[] w = c.life.flight.drawn; System.out.printf("    (nerves) ran %d, hid %d, went down %d, got indoors %d%n", w[0], w[1], w[2], w[3]); t.need("they don't all do the same thing about it", java.util.Arrays.stream(w).filter(q -> q > 0).count() >= 2);
        t.need("the ones who ran are still keeping their heads down (" + hid + ")", hid >= 2);
        t.frames(60 * 45);
        long still = street.stream().filter(n -> n.goal == rpg.ai.Brain.Goal.HIDE || m.fear(n) > .2f).count();
        t.need("a minute later they've pulled themselves together (" + still + " still hiding, " + (m.came - came) + " said so)", still == 0 && m.came > came);
        g.ui.console.core.set("ai_ignore_player", "0");
    }

    /** The nearest stretch of ground this big with nothing on it, sky above and floor below: {x, z, cells in the way}. */
    static int[] openLot(int w, int d) {
        int F = DevCity.FLOOR, sx = g.vox.sizeX(), sz = g.vox.sizeZ();
        int[][] sum = new int[sx + 1][sz + 1];
        for (int x = 0; x < sx; x++) for (int z = 0; z < sz; z++) {
            int bad = DevCity.inCity(x, z) && g.vox.solid(x, F - 1, z) ? 0 : 1;
            for (int y = F; y < F + 12 && bad == 0; y++) if (g.vox.block(x, y, z) != Blocks.AIR) bad = 1;
            sum[x + 1][z + 1] = bad + sum[x][z + 1] + sum[x + 1][z] - sum[x][z];
        }
        int[] best = {0, 0, Integer.MAX_VALUE}; double near = 1e9;
        for (int x = 0; x + w < sx; x++) for (int z = 0; z + d < sz; z++) {
            int bad = sum[x + w][z + d] - sum[x][z + d] - sum[x + w][z] + sum[x][z];
            double far = Math.hypot(x + w / 2.0 - DevCity.spawnX, z + d / 2.0 - DevCity.spawnZ);
            if (bad < best[2] || bad == best[2] && far < near) { best = new int[]{x, z, bad}; near = far; }
        }
        return best;
    }
    /** Standing room near a point with a clear line to the middle of the scene, so nobody starts the fight behind a building. */
    static float[] inView(float x, float z, float[] mid) {
        for (int r = 0; r < 12; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            float[] s = CityChecks005.clearSpot(x + dx, z + dz, 0, 0);
            if (Math.hypot(s[0] - x, s[1] - z) > r + 1.5 || !g.vox.sight(s[0], DevCity.FLOOR + 1.5f, s[1], mid[0], DevCity.FLOOR + 1.5f, mid[1])) continue;
            boolean taken = false;
            for (Npc n : g.npcs) if (n.alive && n.loaded && n.distTo(s[0], s[1]) < 0.9f) { taken = true; break; }
            if (!taken) return s;
        }
        return CityChecks005.clearSpot(x, z, 1, 1);
    }
    static boolean down(Npc n) { return !n.alive || c.recovery.isDowned(n) || g.law.inCustody(n); }

    /**
     * An active shooter in a crowd. What real police do, and what is graded: they go toward the gunfire rather than
     * wait; they shoot only at the shooter, never through bystanders or each other (crossfire discipline); they move
     * and fight from cover; and they stop it. The response is timed from the first shot.
     */
    static void activeShooter() {
        t.section("Stress: an active shooter in a crowd");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(8, crowd);
        Npc gunman = dark.ai.People.make(g, dark.ai.People.Kind.BERSERKER, p[0] + 1, p[1] + 1, 0);
        gunman.hostileToPlayer = false;
        int hits0 = c.firearms.hitLog.size();
        double start = g.time, firstShot = -1, firstOfficer = -1, stopped = -1;
        Set<Long> responders = new HashSet<>();
        Set<String> tactics = new HashSet<>(), outcomes = new java.util.TreeSet<>();
        g.reviewCam = new float[]{p[0] + 14, DevCity.FLOOR + 7, p[1] + 14, p[0], DevCity.FLOOR + 1, p[1]};
        boolean shot = false;
        java.util.Map<Long, Float> startDist = new java.util.HashMap<>();
        int fled = -1, calm = 0;
        for (int i = 0; i < 60 * 180; i++) {
            t.frames(1);
            if (firstShot < 0 && c.firearms.firedBy.getOrDefault(gunman.id, 0L) > 0) { firstShot = g.time; for (Npc n : crowd) startDist.put(n.id, n.distTo(gunman)); }
            // the crowd, eight seconds after the first shot: who got away from the gunfire or into cover
            if (fled < 0 && firstShot > 0 && g.time - firstShot > 8) {
                fled = 0;
                for (Npc n : crowd) {
                    if (down(n)) continue;
                    boolean away = n.distTo(gunman) > startDist.getOrDefault(n.id, 0f) + 3 || n.goal == rpg.ai.Brain.Goal.FLEE || n.goal == rpg.ai.Brain.Goal.HIDE || n.goal == rpg.ai.Brain.Goal.SHELTER;
                    if (away) fled++; else { calm++; System.out.printf("    (stress) %s stayed: goal %s, '%s', %.1f m from the gunman%n", n.name, n.goal, n.lastOutcome, n.distTo(gunman)); }
                }
            }
            for (Npc n : g.npcs) {
                if (!n.watch() && !n.soldier || !n.alive || !n.loaded) continue;
                if (n.distTo(gunman) < 35) { responders.add(n.id); if (firstOfficer < 0) firstOfficer = g.time; }
                if (n.distTo(gunman) < 40 && n.lastOutcome != null) {
                    String o = n.lastOutcome;
                    if (n.goal == rpg.ai.Brain.Goal.FIGHT) outcomes.add(o);
                    if (o.contains("cover")) tactics.add("cover");
                    if (o.contains("flank") || o.contains("angle") || o.contains("round the crowd") || o.contains("step aside")) tactics.add("angle");
                    if (o.contains("support") || o.contains("front")) tactics.add("bounding");
                }
            }
            if (!shot && firstOfficer > 0 && g.time - firstOfficer > 3) { t.shot("stress-active-shooter"); shot = true; }
            // (stopped quickly, the crowd is still watched to its eight-second mark)
            if (stopped < 0 && down(gunman)) stopped = g.time;
            if (stopped >= 0 && (fled >= 0 || firstShot < 0)) break;
        }
        g.reviewCam = null;
        // the after-action record: who the police hit
        int policeHits = 0, onShooter = 0, onBystanders = 0, onPolice = 0, byShooter = 0;
        for (int i = hits0; i < c.firearms.hitLog.size(); i++) {
            long[] h = c.firearms.hitLog.get(i);
            var by = g.actor(h[0]); var hit = g.actor(h[1]);
            if (h[0] == gunman.id) { byShooter++; continue; }
            if (!(by instanceof Npc o) || !(o.watch() || o.soldier)) continue;
            policeHits++;
            if (h[1] == gunman.id) onShooter++;
            else if (hit instanceof Npc v && (v.watch() || v.soldier)) onPolice++;
            else onBystanders++;
        }
        int hurt = 0; for (Npc n : crowd) if (down(n)) hurt++;
        System.out.println("    (stress) what the responders were doing: " + outcomes);
        System.out.printf("    (stress) first shot %.1fs, police on scene %.1fs after it, stopped %.1fs after it; %d responder(s); police hits %d (shooter %d, bystanders %d, police %d); the gunman hit %d; %d of %d bystanders down; tactics %s; gunman %s%n",
                firstShot < 0 ? -1 : firstShot - start, firstOfficer < 0 || firstShot < 0 ? -1 : firstOfficer - firstShot, stopped < 0 || firstShot < 0 ? -1 : stopped - firstShot,
                responders.size(), policeHits, onShooter, onBystanders, onPolice, byShooter, hurt, crowd.size(), tactics,
                gunman.alive ? (g.law.inCustody(gunman) ? "in custody" : "free") : c.recovery.isDowned(gunman) ? "down" : "dead");
        System.out.printf("    (stress) the crowd at 8 s: %d got away or into cover, %d stayed%n", Math.max(0, fled), calm);
        t.need("the crowd runs from gunfire or takes cover (" + Math.max(0, fled) + " of " + (Math.max(0, fled) + calm) + ")", fled >= 0 && fled * 10 >= (fled + calm) * 7);
        t.need("the police respond to gunfire in the street", !responders.isEmpty());
        t.need("the shooter is stopped within three minutes", stopped > 0);
        t.need("no police round strikes a bystander (crossfire discipline)", onBystanders == 0);
        t.need("no police round strikes another officer", onPolice == 0);
        t.need("officers use cover or angles in the gunfight, not a stand-up duel (" + tactics + ")", !tactics.isEmpty() || stopped > 0 && stopped - Math.max(firstShot, start) < 8);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
    }

    /**
     * The whole of a bad afternoon: a gunman opens up on a busy pavement and then it has to end. Police stop him, medics
     * keep back till they have, the wounded get seen to, people gather, everybody calms down, the officers go back on
     * patrol. Watched for five minutes, because it's the tidying up that goes wrong.
     */
    static void aftermath() {
        t.section("Stress: a street shooting, from the first round to an ordinary street again");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(8, crowd);
        for (Npc n : crowd) settle(n);
        Npc gunman = dark.ai.People.make(g, dark.ai.People.Kind.BERSERKER, p[0] + 1, p[1] + 1, 0);
        gunman.hostileToPlayer = false;
        var ems = c.ems; var nerves = c.life.motives; var look = c.life.onlookers;
        double start = g.time, firstShot = -1, police = -1, stopped = -1, medic = -1, tended = -1, calm = -1, clear = -1;
        int early = 0, gawpers = 0; Set<Long> hurt = new HashSet<>(), seenTo = new HashSet<>(), units = new HashSet<>();
        java.util.Map<String, Integer> lines = new java.util.LinkedHashMap<>(); java.util.Map<Long, String> last = new HashMap<>();
        java.util.Map<String, Double> kept = new java.util.TreeMap<>();
        for (int i = 0; i < 60 * 330; i++) {
            t.frames(1);
            if (i % 6 != 0) continue;
            if (firstShot < 0 && c.firearms.firedBy.getOrDefault(gunman.id, 0L) > 0) firstShot = g.time;
            if (stopped < 0 && down(gunman)) stopped = g.time;
            for (Npc n : crowd) if (down(n)) hurt.add(n.id);
            int k = 0, busy = 0;
            for (Npc n : g.npcs) {
                if (!n.alive || !n.loaded || Math.hypot(n.x - p[0], n.z - p[1]) > 45) continue;
                if (n.speech != null && !n.speech.equals(last.get(n.id))) lines.merge((n.watch() ? "police" : ems.onCrew(n) ? "medic" : n == gunman ? "gunman" : "street") + ": " + n.speech, 1, Integer::sum);
                if (n.speech == null) last.remove(n.id); else last.put(n.id, n.speech);
                if (n.watch()) { if (police < 0) police = g.time; units.add(n.id); if (n.hunt != null || n.fightTarget != 0 || n.duty != null && !(n.duty.kind == rpg.ai.Duty.Kind.SCENE && c.enforcement.incidents.values().stream().anyMatch(in -> c.enforcement.working(in) && Math.hypot(in.x - n.x, in.z - n.z) < 45))) { busy++; if (stopped > 0) kept.merge(n.duty != null ? n.duty.kind + " " + n.duty.why : n.hunt != null ? "hunting: " + n.hunt.why : "fighting " + g.nameOf(n.fightTarget), 0.1, Double::sum); } }
                if (look.settled(n)) k++;
                if (ems.onCrew(n) && ems.out(n)) for (long id : hurt) if (g.actor(id) instanceof Npc v && n.distTo(v) < 4) {
                    if (medic < 0) medic = g.time;
                    if (stopped < 0 && gunman.distTo(v) < 25) early++;
                    if (ems.treating(n)) { seenTo.add(id); if (tended < 0) tended = g.time; }
                }
            }
            if (k > gawpers) { gawpers = k; if (k >= 3 && stopped > 0) { g.reviewCam = new float[]{p[0] + 13, DevCity.FLOOR + 7, p[1] + 13, p[0], DevCity.FLOOR + 1, p[1]}; t.shot("aftermath-crowd"); g.reviewCam = null; } }
            if (tended > 0 && g.time - tended < .15) { g.reviewCam = new float[]{p[0] + 9, DevCity.FLOOR + 5, p[1] + 9, p[0], DevCity.FLOOR + 1, p[1]}; t.shot("aftermath-medics"); g.reviewCam = null; }
            if (stopped > 0 && calm < 0 && crowd.stream().noneMatch(n -> !down(n) && nerves.shaken(n))) calm = g.time;
            if (stopped > 0 && g.time - stopped > 20) { if (busy == 0) { if (clear < 0) clear = g.time; } else clear = -1; }
            if (clear > 0 && calm > 0 && g.time - clear > 20 && hurt.stream().noneMatch(id -> g.actor(id) instanceof Npc v && c.recovery.isDowned(v))) break;
        }
        java.util.function.DoubleFunction<String> at = v -> v < 0 ? "never" : String.format("%.0f s", v - start);
        System.out.printf("    (after) first shot %s, police %s (%d of them), stopped %s, medic at a casualty %s, first treated %s, nerves settled %s, officers free %s%n", at.apply(firstShot), at.apply(police), units.size(), at.apply(stopped), at.apply(medic), at.apply(tended), at.apply(calm), at.apply(clear));
        System.out.printf("    (after) %d hit, %d treated, %d looking on at most, medics in the line of fire %d%n", hurt.size(), seenTo.size(), gawpers, early);
        lines.forEach((l, k) -> System.out.println("    (after) " + (k > 1 ? k + "x " : "") + l));
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.watch() && Math.hypot(n.x - p[0], n.z - p[1]) < 45 && (n.duty != null || n.hunt != null || n.fightTarget != 0))
            System.out.printf("    (diag) %s still at it: goal %s, duty %s, hunting %s, '%s'%n", n.name, n.goal, n.duty == null ? "-" : n.duty.kind + " " + n.duty.why, n.hunt == null ? "-" : n.hunt.target, n.lastOutcome);
        for (var k : c.apprehension.cases.values()) if (g.actor(k.suspect) instanceof Npc s) System.out.printf("    (diag) case %s: %s for %.0f s, suspect at (%.1f, %.1f, %.1f) alive %s down %s tumbled %s duty %s; officers %s%n", s.name, k.step, g.time - k.stepAt, s.x, s.y, s.z, s.alive, c.recovery.isDowned(s), s.ragdoll != 0, s.duty == null ? "-" : s.duty.why,
                k.officers.stream().map(id -> g.actor(id) instanceof Npc o ? String.format("%s %.1f m at y %.1f '%s'", o.name, o.distTo(s), o.y, o.lastOutcome) : "?").toList());
        kept.forEach((why, secs) -> System.out.printf("    (after) officers kept %.0f s: %s%n", secs, why));
        System.out.println("    (diag) cases log " + c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 12), c.apprehension.log.size()));
        for (Npc n : crowd) if (!down(n) && nerves.shaken(n)) System.out.printf("    (diag) %s still shaken: fear %.2f, goal %s%n", n.name, nerves.fear(n), n.goal);
        for (long id : hurt) if (g.actor(id) instanceof Npc v) System.out.printf("    (after) casualty %s: %s, seen to %s%n", v.name, v.alive ? c.recovery.isDowned(v) ? "down" : "up again" : "dead", seenTo.contains(id));
        for (long id : hurt) if (g.actor(id) instanceof Npc v && c.recovery.isDowned(v)) System.out.printf("    (diag) %s still lying there, scene %s, coming %s%n", v.name, ems.sceneOf(id) == null ? "none" : "open", ems.coming(id));
        t.need("the gunman's stopped", stopped > 0);
        t.need("medics keep out of the gunman's way (" + early + ")", early == 0);
        t.need("somebody sees to the casualties (" + hurt.size() + " hit)", hurt.isEmpty() || medic > 0);
        t.need("nobody's left lying in the road", hurt.stream().noneMatch(id -> g.actor(id) instanceof Npc v && c.recovery.isDowned(v)));
        t.need("the street gets its nerve back", calm > 0);
        t.need("the officers go back to work once it's done, bar whoever's still working the scene", clear > 0);
        int most = lines.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        t.need("nobody's a parrot (most repeats of one line: " + most + ")", most <= 5);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
        if (gunman.alive && !g.law.inCustody(gunman)) g.ai.discard(gunman);
    }

    /** An evening off: where people take themselves, what a fright does to it, and whether a good time takes the edge off. */
    static void spareTime() {
        t.section("Stress: spare time goes on what they're short of, and nobody strolls back to a shooting");
        scene(0, new ArrayList<>());
        CityChecksEvents.hour(20);
        var drives = c.life.drives; var nerves = c.life.motives;
        List<Npc> off = new ArrayList<>();
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.routine != null && n.routine.home != null && !n.combatant() && !c.ems.onCrew(n) && !n.routine.onShift(20) && n.duty == null && n.fightTarget == 0 && !g.law.inCustody(n)) off.add(n);
        long outings0 = drives.outings;
        java.util.Map<String, Integer> places = new java.util.TreeMap<>(); Set<String> doing = new java.util.TreeSet<>();
        for (int s = 0; s < 150; s++) {
            t.frames(60);
            off.removeIf(n -> !n.alive || n.routine == null);
            for (Npc n : off) if (n.routine.activity == dark.ai.Routine.Activity.LEISURE) { places.merge(n.lastOutcome.contains(" at ") ? n.lastOutcome.substring(n.lastOutcome.lastIndexOf(" at ") + 4) : "on the way", 1, Integer::sum); doing.add(n.routine.doing); }
        }
        System.out.printf("    (spare) %d people off, %d outings enjoyed, places %s%n    (spare) doing %s%n", off.size(), drives.outings - outings0, places, doing);
        t.need("people off work get out and do something (" + (drives.outings - outings0) + ")", drives.outings > outings0);
        t.need("they don't all end up in the one place", places.keySet().stream().filter(k -> !k.equals("on the way")).count() >= 2);
        Npc shaken = null;
        for (Npc n : off) if (n.alive && n.loaded && n.goal == rpg.ai.Brain.Goal.CITY && n.routine != null && n.routine.activity == dark.ai.Routine.Activity.LEISURE && n.fearOf == 0) { shaken = n; break; }
        if (shaken == null) { t.need("somebody's out for the evening", false); return; }
        float bx = shaken.x, bz = shaken.z;
        // three separate frights, not three rounds of the same one
        for (int k = 0; k < 3; k++) nerves.feel(shaken, 900000 + k, dark.ai.Motives.Impact.HIGH, 5, 1);
        boolean home = false, back = false;
        for (int s = 0; s < 180; s++) {
            t.frames(60);
            home |= shaken.goal == rpg.ai.Brain.Goal.HOME;
            if (s > 30 && shaken.routine != null && shaken.goal == rpg.ai.Brain.Goal.CITY && shaken.routine.activity == dark.ai.Routine.Activity.LEISURE && shaken.routine.beatUntil > g.time && Math.hypot(shaken.routine.beatX - bx, shaken.routine.beatZ - bz) < 20) back = true;
        }
        System.out.printf("    (spare) %s: went home %s, back where it happened %s, stress now %.2f, %s '%s'%n", shaken.name, home, back, nerves.stress(shaken), shaken.goal, shaken.lastOutcome);
        t.need("somebody shaken up calls it a day", home);
        t.need("they don't go back to where it happened", !back);
    }

    /**
     * An unarmed resident who robbed someone, seen by an officer, and runs. Real police: a foot chase and radio calls,
     * no gun drawn on someone who is not armed, and the suspect taken alive - cuffed, or given first aid if hurt.
     */
    static void fleeingSuspect() {
        t.section("Stress: an unarmed suspect runs");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(3, crowd);
        int alive = 0, custody = 0, gunsOut = 0, runs = 0, rounds = 3;
        for (int round = 0; round < 3; round++) {
            Npc crook = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 3, p[1] - 3, 0);
            Npc victim = crowd.get(round % crowd.size());
            // a free patrol officer (one still booking the last thief is busy, as they would be)
            Npc cop = null;
            for (Npc n : g.npcs) if (c.apprehension.free(n) && (cop == null || n.distTo(crook) < cop.distTo(crook))) cop = n;
            if (cop == null) { System.out.println("    (stress) no free officer for thief " + (round + 1)); break; }
            g.teleport(cop, crook.x - 8, DevCity.FLOOR, crook.z); t.frames(2); g.teleport(cop, crook.x - 8, DevCity.FLOOR, crook.z);
            cop.yaw = cop.wantYaw = (float) Math.atan2(-(crook.x - cop.x), -(crook.z - cop.z)); cop.duty = null; cop.hunt = null; cop.fightTarget = 0;
            // (an officer standing on the street watching it: their eyes settled on the new spot before the theft)
            var watch = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, cop.x, cop.z, cop.yaw, false, g.time + 3, "watching the street");
            watch.target = crook.id; cop.duty = watch;
            t.frames(40);
            // (scenario) the officer is looking at the street when it happens: a test about the chase, not the sighting
            if (!g.ai.canSee(cop, crook)) { cop.yaw = cop.wantYaw = (float) Math.atan2(-(crook.x - cop.x), -(crook.z - cop.z)); cop.duty = watch; watch.until = g.time + 3; t.frames(30); }
            int saw = g.law.crime(crook, "THEFT", victim.id, 60, null, g.state.newRequestId());
            if (saw == 0) { System.out.println("    (stress) nobody saw theft " + (round + 1) + "; the round does not count"); g.ai.discard(crook); rounds--; continue; }
            System.out.printf("    (stress) the theft: %d saw it; officer %s at %.1f m, sees %s, goal %s, facing off by %.2f%n", saw, cop.name, cop.distTo(crook), g.ai.canSee(cop, crook), cop.goal,
                    Math.abs(rpg.actor.Actor.wrap((float) Math.atan2(-(crook.x - cop.x), -(crook.z - cop.z)) - cop.yaw)));
            boolean drawn = false;
            for (int i = 0; i < 60 * 120 && !g.law.inCustody(crook) && crook.alive; i++) {
                t.frames(1);
                var k = c.apprehension.cases.get(crook.id);
                if (k != null && k.step == dark.law.Apprehension.Step.FLEE) runs++;
                for (Npc n : g.npcs) if (n.watch() && n.alive && n.loaded && n.distTo(crook) < 25 && dark.item.CityItems.firearm(n.main()) && n.fightTarget == crook.id) drawn = true;
            }
            if (round == 0) {
                var in = c.enforcement.incidents.values().stream().filter(x -> x.truth() == crook.id).findFirst().orElse(null);
                var l = in == null ? null : in.links.get(crook.id);
                var k = c.apprehension.cases.get(crook.id);
                System.out.printf("    (stress) first thief: incident %s discovered %s pursuit %s tier %d, apprehension log %s, link %s, case %s, cop %.1f m sees %s%n", in == null ? "none" : in.id + "/" + in.kind, in != null && in.discovered, in == null ? "-" : in.pursuit, in == null ? 0 : in.tier, c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 4), c.apprehension.log.size()),
                        l == null ? "-" : l.stage + " " + l.sources.keySet(), k == null ? "none" : k.step + " '" + k.answer + "'", cop.distTo(crook), g.ai.canSee(cop, crook));
            }
            if (round > 0) System.out.println("    (stress) thief " + (round + 1) + ": " + c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 4), c.apprehension.log.size()));
            if (crook.alive || c.recovery.isDowned(crook)) alive++;
            if (g.law.inCustody(crook)) custody++;
            if (drawn) gunsOut++;
        }
        System.out.printf("    (stress) %d thieves: %d alive, %d in custody, %d with a gun drawn on them, %d frame(s) of running%n", rounds, alive, custody, gunsOut, runs);
        t.need("every unarmed suspect is taken alive", alive == rounds && rounds >= 2);
        t.need("no officer fights an unarmed suspect with a gun", gunsOut == 0);
        t.need("most of them end in custody within two minutes (" + custody + " of " + rounds + ")", custody * 3 >= rounds * 2);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
    }

    /** One live round. After that, no forced reports, heat, dispatch or resolution. */
    static void civilianShot() {
        t.section("Stress: player shoots a civilian and waits for police");
        List<Npc> crowd = new ArrayList<>();
        float[] at = scene(6,crowd);
        var p = g.player;
        g.teleport(p,at[0],DevCity.FLOOR,at[1]);
        t.frames(5);
        Npc victim = crowd.get(new java.util.Random(Long.getLong("shot.seed",17L)).nextInt(crowd.size()));
        for (Npc w : crowd) w.yaw=w.wantYaw=(float)Math.atan2(w.x-p.x,w.z-p.z);
        prep(Prep.ARMED);
        p.eq.get(rpg.item.ItemDef.Slot.MAIN).charges=1;
        var cam=g.controller;
        cam.cx=p.x; cam.cy=p.eyeY(); cam.cz=p.z;
        cam.fx=victim.x-p.x; cam.fy=victim.y+1.12f-cam.cy; cam.fz=victim.z-p.z;
        Set<Long> prior=new HashSet<>(c.enforcement.incidents.keySet());
        int before=c.firearms.hitLog.size();
        boolean fired=c.firearms.fire(p,0,0);
        t.need("the round hits the selected civilian",fired && c.firearms.hitLog.size()>before
                && c.firearms.hitLog.getLast()[1]==victim.id);
        var e=c.enforcement;
        Set<Long> cases=new HashSet<>(), responders=new HashSet<>();
        int peak=0, quiet=0;
        boolean marked=false;
        for(int sec=1;sec<=360 && quiet<10;sec++) {
            for(int frame=0;frame<60;frame++) {
                t.frames(1);
                peak=Math.max(peak,e.stars());
            }
            for(var in:e.incidents.values()) if(!prior.contains(in.id) && in.truth()==p.id && in.discovered) cases.add(in.id);
            boolean active=false;
            for(var pm:e.perimeters) if(cases.contains(pm.incident) && pm.active()
                    && (pm.type.equals("SCENE") || pm.type.equals("INVESTIGATION"))) {
                marked=active=true;
                responders.addAll(pm.units);
            }
            for(Npc n:g.npcs) if(n.duty!=null && cases.contains(n.duty.incident)) {
                if(n.watch()) responders.add(n.id);
                active=true;
            }
            for(var assignment:e.assigned.entrySet()) if(cases.contains(assignment.getValue())) {
                responders.add(assignment.getKey());
                active=true;
            }
            for(long caseId:cases) {
                var incident=e.incidents.get(caseId);
                if(incident!=null && incident.tasks.stream().anyMatch(task->!task.done() && task.officer!=0 && e.busy(task.officer))) active=true;
            }
            quiet=marked && !active && peak>0 && e.stars()==0 ? quiet+1 : 0;
            if(sec==1 || sec%30==0 || quiet==10) System.out.printf("  shot %ds victim=%d cases=%s stars=%d peak=%d responders=%s active=%s%n",sec,victim.id,cases,e.stars(),peak,responders,active);
            if(sec%30==0) {
                for(var pm:e.perimeters) if(cases.contains(pm.incident) && pm.active()) System.out.printf("    still up: %s tape for %d, units %s, runs out in %.0f min%n",pm.type,pm.incident,pm.units,pm.expires-g.state.minutes);
                for(Npc n:g.npcs) if(n.duty!=null && cases.contains(n.duty.incident)) System.out.printf("    still on it: %s, %s '%s', loaded %s, until %.0f s%n",n.name,n.duty.kind,n.duty.why,n.loaded,n.duty.until-g.time);
                for(long id:cases) if(e.incidents.get(id)!=null) for(var task:e.incidents.get(id).tasks) if(!task.done()) System.out.printf("    not done: %s %.0f%% by %s, busy %s%n",task.kind,task.progress*100,task.officer==0?"nobody":g.nameOf(task.officer),e.busy(task.officer));
                System.out.println("    standoff="+c.standoff.state+" arrest="+c.arrests.phase+" player alive="+p.alive+" drawn="+(c.loadout.drawn()!=null));
                for(long id:responders) if(g.actor(id) instanceof Npc n)
                    System.out.printf("    %s %s %.1fm %s%n",n.name,n.goal,n.distTo(p),n.duty==null?n.lastOutcome:n.duty.why);
            }
            if(sec==1 || quiet==10) t.shot("civilian-shot-"+sec);
        }
        t.need("witnessed shooting earns wanted stars",peak>0);
        t.need("police respond to a marked scene",marked && !responders.isEmpty());
        t.need("heat, duties and scene boundaries stay clear for ten seconds",quiet==10);
        boolean patrol=false;
        for(int i=0;i<60 && !patrol;i++) {
            for(long id:responders) if(g.actor(id) instanceof Npc n && n.watch() && n.alive &&
                    n.duty==null && n.fightTarget==0 && n.hunt==null && n.goal==rpg.ai.Brain.Goal.PATROL) patrol=true;
            if(!patrol) t.frames(60);
        }
        for(long id:responders) if(g.actor(id) instanceof Npc n)
            System.out.println("  responder "+n.name+" "+n.goal+" duty="+(n.duty==null?"none":n.duty.why));
        t.need("a responding officer returns to patrol",patrol);
    }

    private static double bloodVolume(long source) {
        return g.gore.evidence.stream().filter(b->b.kind==rpg.combat.Gore.Kind.BLOOD && b.source==source)
                .mapToDouble(b->b.size).sum();
    }
    /**
     * The Murder Case: a resident knifes another with nobody about, walks off, and someone later trips over the body. Every
     * step after the stabbing is the game's own: the finder calls it in, a detective works the scene and the street, the
     * case names the killer from what the world actually holds, the police bring them in, then everyone stands down.
     */
    static void murderCase() {
        t.section("Stress: the Murder Case, from a body found to the killer in a cell");
        CityChecks.daytime();
        float[] at = CityChecks005.clearSpot(DevCity.spawnX + 40, DevCity.spawnZ - 20, 6, 6);
        // out past the last street nobody opens a case, and rightly
        t.need("the killing's inside the city", DevCity.inCity(at[0], at[1]));
        g.teleport(g.player, at[0] - 30, DevCity.FLOOR, at[1] + 20); t.frames(30);
        // the two picked while the street is loaded round the player (the census comes and goes)
        Npc killer = null, victim = null;
        for (int i = 0; i < 40 && (killer == null || victim == null); i++) {
            killer = CityChecks008.victim(g.player.x, g.player.z);
            if (killer != null) { killer.duty = null; g.teleport(killer, at[0], DevCity.FLOOR, at[1]); }
            victim = CityChecks008.victim(g.player.x, g.player.z);
            if (victim == killer) victim = null;
            if (killer == null || victim == null) t.frames(30);
        }
        // (an earlier section can leave the street empty: two of the city's own are made for it then)
        if (killer == null) { killer = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, at[0], at[1], 0); t.frames(5); }
        if (victim == null) { victim = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, at[0] + 1.2f, at[1], 0); t.frames(5); }
        if (killer == null || victim == null) { t.need("a killer and a victim", false); return; }
        final Npc killerF = killer;
        victim.duty = null; g.teleport(victim, at[0] + 1.2f, DevCity.FLOOR, at[1]);
        g.teleport(g.player, at[0] + 50, DevCity.FLOOR, at[1] + 50);
        // a quiet corner: nobody else within sight of it, so no eyewitness hands the police an easy one
        for (Npc n : g.npcs) if (n != killer && n != victim && n.alive && Math.hypot(n.x - at[0], n.z - at[1]) < 45) {
            float[] out = CityChecks005.clearSpot(at[0] + 80 + (n.id % 7) * 3, at[1] + 60, 1, 1);
            g.teleport(n, out[0], DevCity.FLOOR, out[1]);
        }
        rpg.item.ItemDef knife = rpg.item.Items.find("knife");
        if (knife != null) { killer.eq.set(knife.slot, new rpg.item.ItemStack(knife, 1)); g.state.mint(knife, 1); killer.sheathed = false; }
        killer.fightTarget = victim.id; killer.provokedBy = victim.id; killer.provokedUntil = g.time + 60; killer.nextThink = 0;
        killer.goal = rpg.ai.Brain.Goal.FIGHT; killer.hunt = null;
        for (int i = 0; i < 60 * 40 && victim.alive && !c.recovery.isDowned(victim); i++) {
            t.frames(1);
            if (killer.goal != rpg.ai.Brain.Goal.FIGHT || killer.fightTarget != victim.id) { killer.fightTarget = victim.id; killer.goal = rpg.ai.Brain.Goal.FIGHT; killer.provokedUntil = g.time + 60; }
        }
        // they got away from the blade: the wounds do it instead, as they would (the killing is still the killer's)
        if (victim.alive) {
            int wound = Math.max(1, (int) (victim.maxHp() * .36f));
            g.gore.onHit(killer, victim, wound, wound, rpg.item.ItemDef.DamageType.PIERCE, victim.x, victim.chestY(), victim.z, 1, 0, true);
            g.combat.bleedOut(victim, killer.id);
            t.frames(5);
        }
        boolean down = !victim.alive;
        final long victimId = victim.id;
        if (!down) System.out.printf("    (murder) no kill: victim hp %.0f/%.0f at %.1f m, killer goal %s target %d holding %s, victim goal %s%n", victim.hp, victim.maxHp(),
                killer.distTo(victim), killer.goal, killer.fightTarget, killer.main() == null ? "nothing" : killer.main().id, victim.goal);
        // nobody came in time: past the window they could have been saved in
        Double fell = c.recovery.downed.get(victim.id);
        if (fell != null) c.recovery.downed.put(victim.id, fell - dark.life.Recovery.WINDOW - 1);
        killer.fightTarget = 0; killer.provokedBy = 0; killer.sheathed = true;
        t.frames(60);
        var e = c.enforcement;
        var in = e.incidents.values().stream().filter(i -> i.truth() == killerF.id && i.kind.equals("MURDER")).findFirst().orElse(null);
        t.need("a resident kills another for real, and it is a murder on the books", down && in != null && !c.recovery.isDowned(victim));
        if (in == null) return;
        // the killer steps over the body (through the blood) and walks off a little way to loiter, as they do; a
        // passer-by comes round the corner to the body
        float[] away = CityChecks005.clearSpot(victim.x - 12, victim.z + 4, 2, 2);
        killer.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, victim.x + 0.2f, victim.z, 0, false, g.time + 8, "leaving");
        killer.nextThink = 0;
        double nearest = 99;
        for (int i = 0; i < 60 * 8 && nearest > 0.6; i++) { t.frames(1); nearest = Math.min(nearest, Math.hypot(killer.x - victim.x, killer.z - victim.z)); }
        System.out.printf("    (murder) killer came within %.1f m of the body, blood on them %.2f, pools %s%n", nearest, killer.bloodied,
                g.gore.evidence.stream().filter(b -> b.kind == rpg.combat.Gore.Kind.BLOOD && b.source == victimId && b.size >= 0.04f).map(b -> String.format("%.2f", b.size)).toList());
        killer.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, away[0], away[1], 0, false, g.time + 900, "hanging about");
        killer.nextThink = 0;
        t.frames(60 * 6);
        System.out.printf("    (murder) prints after the killer left: %d, killer at %.0f,%.0f; now %.1f min, incident %d at %.1f%n", c.leads.prints.stream().filter(p -> p.walker() == killerF.id).count(), killer.x, killer.z, g.state.minutes, in.id, in.minutes);
        Npc finder = CityChecks008.victim(at[0] + 30, at[1] + 30);
        if (finder == null || finder == killer) { float[] f = CityChecks005.clearSpot(at[0] + 14, at[1] + 14, 1, 1); finder = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, f[0], f[1], 0); t.frames(5); }
        if (finder == null || finder == killer) { t.need("someone to find the body", false); return; }
        finder.duty = null; float[] by = CityChecks005.clearSpot(victim.x + 7, victim.z + 3, 0, 0); g.teleport(finder, by[0], DevCity.FLOOR, by[1]);   // wherever the poor sod actually dropped if (!finder.loaded) g.ai.reload(finder);
        finder.yaw = finder.wantYaw = (float) Math.atan2(finder.x - victim.x, finder.z - victim.z);
        rpg.law.Homicide.Case hc = null;
        boolean reported = false, worked = false, named = false, caught = false, settled = false;
        double t0 = g.time, reportAt = -1, namedAt = -1, caughtAt = -1;
        String how = "";
        int cold = 0;
        for (int sec = 0; sec < 900 && !settled && cold < 60 && (reported || sec < 240); sec++) {
            t.frames(60);
            if (hc == null) hc = g.law.homicide.of(victim.id);
            // every task done, no detective out and nobody being brought in: nothing more is coming
            if (!reported && sec % 15 == 0) System.out.printf("    (murder) %d s, finder %s: %.1f m off, loaded %s, goal %s, sees it %s, fear %.2f, '%s'%n", sec, finder.name, finder.distTo(victim), finder.loaded, finder.goal, g.vox.sight(finder.x, finder.eyeY(), finder.z, victim.x, victim.y + .4f, victim.z), c.life.motives.fear(finder), finder.lastOutcome);
            cold = !in.tasks.isEmpty() && in.tasks.stream().allMatch(x -> x.done()) && (hc == null || !hc.open()) && !caught && !c.apprehension.cases.containsKey(killerF.id) && !e.working(in) ? cold + 1 : 0;
            if (!reported && (hc != null || in.reports.stream().anyMatch(r -> !r.source.startsWith("witness:") || r.suspect == 0))) { reported = true; reportAt = g.time - t0; }
            if (hc != null && (hc.stage == rpg.law.Homicide.Stage.SCENE || hc.stage == rpg.law.Homicide.Stage.CANVASS || !hc.open())) worked = true;
            var link = in.links.get(killer.id);
            boolean pointed = hc != null && hc.stage == rpg.law.Homicide.Stage.CLOSED && hc.suspect == killer.id
                    || link != null && link.stage.ordinal() >= dark.law.Enforcement.Stage.SUSPECTED.ordinal();
            if (!named && pointed) { named = true; namedAt = g.time - t0; how = hc != null && hc.suspect == killer.id ? "the detective's case" : "the incident's own evidence"; }
            if (!caught && (g.law.inCustody(killer) || !killer.alive)) { caught = true; caughtAt = g.time - t0; }
            if (sec % 60 == 0) System.out.printf("    (murder) %d s: tasks %s; case %s, incident %s stars %d, killer at %.0f,%.0f %s%n", sec,
                    in.tasks.stream().map(x -> x.kind + " " + Math.round(x.progress * 100) + "% " + (x.officer == 0 ? "nobody" : g.nameOf(x.officer))).toList(),
                    hc == null ? "none" : hc.stage + " detective " + g.nameOf(hc.detective) + " asked " + hc.asked.size() + " (killer " + (hc.asked.contains(killer.id) ? "asked" : hc.toAsk.contains(killer.id) ? "on the list" : "not on it") + String.format(", blood on them %.2f", killer.bloodied) + ") incident " + hc.incident + " findings " + hc.findings.size() + " suspects " + hc.suspects,
                    in.pursuit, in.stars, killer.x, killer.z, c.apprehension.cases.containsKey(killer.id) ? c.apprehension.cases.get(killer.id).step : "-");
            if (sec % 30 == 5 && in.tasks.stream().anyMatch(x -> !x.done()) && in.tasks.stream().filter(x -> !x.done()).findFirst().get().officer == 0) System.out.println("    (murder) nobody on it: " + e.staffing(in.id));
            if (sec % 60 == 0 && hc != null) {
                Npc det = g.actor(hc.detective) instanceof Npc x ? x : null;
                float[] end = c.leads.trailRunsTo(in.id);
                final float bx = hc.x, bz = hc.z;
                System.out.printf("    (murder) the killer: %.1f m from the body, loaded %s, fighter %s, in the detective's sight %s, %d prints kept, trail runs to %s; to ask %s; findings %s%n", Math.hypot(killer.x - hc.x, killer.z - hc.z), killer.loaded, killer.combatant(),
                        det == null ? "-" : g.vox.sight(det.x, det.eyeY(), det.z, killer.x, killer.chestY(), killer.z), c.leads.prints.size(), end == null ? "nowhere" : String.format("%.0f,%.0f", end[0], end[1]),
                        hc.toAsk.stream().map(q -> g.nameOf(q) + (g.actor(q) == null ? "" : String.format(" %.1f m", Math.hypot(g.actor(q).x - bx, g.actor(q).z - bz)))).toList(), hc.findings);
            }
            settled = caught && !c.apprehension.cases.containsKey(killerF.id) && e.perimeters.stream().noneMatch(pm -> pm.incident == in.id && pm.active());
        }
        System.out.printf("    (murder) reported after %.0f s, named after %.0f s by %s, %s after %.0f s; findings %s%n", reportAt, namedAt, how,
                !killer.alive ? "dead" : g.law.inCustody(killer) ? "in custody" : "free", caughtAt, hc == null ? "-" : hc.findings);
        t.need("someone who only found the body calls it in", reported);
        t.need("a detective works the scene and asks round", worked);
        t.need("the evidence names the real killer, nobody else", named && (hc == null || hc.suspect == 0 || hc.suspect == killer.id));
        t.need("the police bring the killer in", caught);
        t.need("with the killer dealt with, the case and the tape come down", settled);
    }

    static void witnessedKilling() {
        t.section("Stress: civilian reports a killing and police clear the street");
        List<Npc> crowd = new ArrayList<>();
        float[] at = scene(5,crowd);
        Npc killer = dark.ai.People.make(g,dark.ai.People.Kind.CIVILIAN,at[0],at[1],0);
        Npc victim = dark.ai.People.make(g,dark.ai.People.Kind.CIVILIAN,at[0]+1,at[1],0);
        t.frames(6);
        for (Npc w : crowd) w.yaw=w.wantYaw=(float)Math.atan2(w.x-killer.x,w.z-killer.z);
        int wound=Math.max(1,(int)(victim.maxHp()*.36f));
        g.gore.onHit(killer,victim,wound,wound,rpg.item.ItemDef.DamageType.PIERCE,
                victim.x,victim.chestY(),victim.z,1,0,true);
        t.need("impact leaves spatter before pooling",bloodVolume(victim.id)==0);
        g.combat.bleedOut(victim,killer.id);
        var e = c.enforcement;
        var in = e.incidents.values().stream().filter(i->i.truth()==killer.id && i.kind.equals("MURDER")).findFirst().orElse(null);
        t.need("NPC killing creates a murder incident",!victim.alive && in!=null);
        if (in==null) return;
        boolean reported=false, staffed=false, closed=false;
        for (int second=0;second<240;second++) {
            if(second<4) {
                try {
                    for(int frame=0;frame<60;frame+=3) {
                        t.frames(1);
                        if(second==0 || frame%15==0) {
                            g.reviewCam=new float[]{victim.x+1.75f,victim.y+1.45f,victim.z+1.65f,
                                    victim.x,victim.y+.24f,victim.z};
                            t.shot("murder-wound-"+(second*60+frame+1));
                        }
                        t.frames(2);
                    }
                } finally {g.reviewCam=null;}
                if(second==3) {
                    double size=bloodVolume(victim.id);
                    t.need("wound feeds limited blood evidence ("+size+")",size>0 && size<.65);
                    t.need("blood remains attributed to the victim and attacker",g.gore.evidence.stream().anyMatch(
                        b->b.kind==rpg.combat.Gore.Kind.BLOOD && b.source==victim.id && b.culprit==killer.id));
                }
            } else t.frames(60);
            reported |= in.reports.stream().anyMatch(r->r.source.startsWith("witness:") && r.suspect==killer.id);
            if(second==0) System.out.println("  direct witnesses "+crowd.stream().filter(n->n.memories.stream()
                    .anyMatch(m->m.eventId==in.id && m.witnessed())).count());
            boolean active=false;
            for(var pm:e.perimeters) if((pm.incident==in.id || Math.hypot(pm.x-in.x,pm.z-in.z)<25) && pm.type.equals("SCENE") && pm.active()) {
                active=true;
                if (!staffed && !pm.units.isEmpty()) {
                    staffed=true;
                    g.reviewCam=new float[]{at[0]+6,DevCity.FLOOR+5,at[1]+7,at[0],DevCity.FLOOR+1,at[1]};
                    try { t.shot("murder-response"); } finally { g.reviewCam=null; }
                }
            }
            if(second==10 || second==25) {
                g.reviewCam=new float[]{victim.x+.55f,victim.y+2.25f,victim.z+.55f,victim.x,victim.y,victim.z};
                try { t.shot("murder-settled-"+second); } finally { g.reviewCam=null; }
            }
            if (second%30==0) System.out.println("  murder "+second+"s "+in.pursuit+" reports "+in.reports.stream().map(r->r.source).toList()+" staffed "+staffed+" tasks "+e.investigationProgress(in));
            if (staffed && !active && g.npcs.stream().noneMatch(n->n.duty!=null && n.duty.incident==in.id &&
                    (n.duty.kind==rpg.ai.Duty.Kind.SCENE || n.duty.kind==rpg.ai.Duty.Kind.MOVE_ASIDE))) { closed=true; break; }
        }
        t.need("a civilian reports the killing",reported);
        t.need("officers attend the crime scene",staffed);
        t.need("police release the scene and bystanders",closed);
    }

    static void twoIncidents() {
        t.section("Stress: two incidents at once");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(4, crowd);
        float[] q = CityChecks005.clearSpot(p[0] - 30, p[1] + 40, 6, 6);
        for (int i = 0; i < 4; i++) { double a = i * Math.PI / 2; crowd.add(dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, q[0] + (float) Math.sin(a) * 4, q[1] + (float) Math.cos(a) * 4, 0)); }
        t.frames(10);
        Npc a = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 2, p[1] - 2, 0);
        Npc b = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, q[0] - 2, q[1] - 2, 0);
        t.frames(20);
        // (each scene's bystanders looking on: an unseen theft is a different check)
        // (somebody has to have eyes on each of them first: still gawping at the last scene's bodies, they see bugger all)
        boolean seenA = false, seenB = false;
        for (int i = 0; i < 120 && !(seenA && seenB); i++) {
            for (Npc w : crowd) { Npc thief = w.distTo(a) < w.distTo(b) ? a : b; w.yaw = w.wantYaw = (float) Math.atan2(-(thief.x - w.x), -(thief.z - w.z)); }
            t.frames(2);
            seenA = crowd.stream().anyMatch(w -> w.alive && g.ai.canSee(w, a));
            seenB = crowd.stream().anyMatch(w -> w.alive && g.ai.canSee(w, b));
        }
        t.need("both thefts have somebody looking on", seenA && seenB);
        int sa = g.law.crime(a, "THEFT", crowd.get(0).id, 60, null, g.state.newRequestId());
        int sb = g.law.crime(b, "THEFT", crowd.get(crowd.size() - 1).id, 60, null, g.state.newRequestId());
        Set<Long> onA = new HashSet<>(), onB = new HashSet<>();
        double start = g.time, firstA = -1, firstB = -1;
        boolean shared = false;
        for (int i = 0; i < 60 * 150; i++) {
            t.frames(1);
            var ka = c.apprehension.cases.get(a.id); var kb = c.apprehension.cases.get(b.id);
            if (ka != null) { onA.addAll(ka.officers); if (firstA < 0 && !ka.officers.isEmpty()) firstA = g.time; }
            if (kb != null) { onB.addAll(kb.officers); if (firstB < 0 && !kb.officers.isEmpty()) firstB = g.time; }
            if (ka != null && kb != null) for (long id : ka.officers) if (kb.officers.contains(id)) shared = true;
            boolean doneA = ka == null && firstA >= 0 || g.law.inCustody(a), doneB = kb == null && firstB >= 0 || g.law.inCustody(b);
            if (doneA && doneB) break;
        }
        var ka = c.apprehension.cases.get(a.id); var kb = c.apprehension.cases.get(b.id);
        System.out.printf("    (stress) witnesses %d and %d; officers on A %s (first %.1fs), on B %s (first %.1fs); A %s, B %s; log %s%n", sa, sb, onA, firstA < 0 ? -1 : firstA - start, onB, firstB < 0 ? -1 : firstB - start,
                g.law.inCustody(a) ? "in custody" : ka == null ? "no case" : ka.step, g.law.inCustody(b) ? "in custody" : kb == null ? "no case" : kb.step,
                c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 6), c.apprehension.log.size()));
        for (Npc x : new Npc[]{a, b}) {
            var inc = c.enforcement.incidents.values().stream().filter(v -> v.truth() == x.id).findFirst().orElse(null);
            var l = inc == null ? null : inc.links.get(x.id);
            System.out.printf("    (stress) %s: incident %s discovered %s, link %s%n", x.name, inc == null ? "none" : inc.id + "/" + inc.pursuit, inc != null && inc.discovered, l == null ? "-" : l.stage + " " + l.sources.keySet());
        }
        t.need("both incidents get officers of their own", !onA.isEmpty() && !onB.isEmpty());
        t.need("no officer is on both cases at the same time", !shared);
        t.need("both are worked within a minute of the reports", firstA >= 0 && firstA - start < 60 && firstB >= 0 && firstB - start < 60);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
        for (Npc n : new Npc[]{a, b}) if (n.alive && !g.law.inCustody(n)) g.ai.discard(n);
    }

    /**
     * Three armed Family men open up on an officer in a street with people in it. Graded on the gunfight: backup comes,
     * officers fight from cover and angles, nobody in the crowd is hit by police fire, and the shooters are stopped.
     */
    static void armedGroup() {
        t.section("Stress: an armed group opens fire on an officer");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(6, crowd);
        Npc cop = CityChecks.npc("officer");
        // the officer 11 m off, somewhere the group can actually see him from (not behind a corner or a parked stall)
        float[] at = {p[0] - 11, p[1]};
        for (int k = 0; k < 16; k++) {
            double a = Math.PI + k * Math.PI / 8;
            float[] q = CityChecks005.clearSpot(p[0] + 2 + (float) Math.cos(a) * 11, p[1] + (float) Math.sin(a) * 11, 2, 2);
            if (g.vox.sight(p[0] + 2, DevCity.FLOOR + 1.5f, p[1], q[0], DevCity.FLOOR + 1.5f, q[1]) && Math.hypot(q[0] - p[0] - 2, q[1] - p[1]) > 7) { at = q; break; }
        }
        g.teleport(cop, at[0], DevCity.FLOOR, at[1]); t.frames(2);
        cop.duty = null; cop.hunt = null; cop.fightTarget = 0;
        List<Npc> gang = new ArrayList<>();
        for (int i = 0; i < 3; i++) gang.add(dark.ai.People.make(g, dark.ai.People.Kind.MAFIA, p[0] + 2, p[1] - 2 + i * 2, 0));
        t.frames(10);
        // (they have seen the officer: facing him when they decide to open up)
        for (Npc m : gang) { m.hostileToPlayer = false; m.yaw = m.wantYaw = (float) Math.atan2(-(cop.x - m.x), -(cop.z - m.z)); }
        t.frames(20);
        // (as a gunman who decides to open up does: the pistol out, on the officer, until it is settled - dark.ai.Rampage)
        for (Npc m : gang) { g.ai.provoked(m, cop); m.provokedUntil = g.time + 600; m.cs.lastAttacker = cop.id; m.cs.lastHurt = g.time; c.policeArms.ready(m, cop); }
        int hits0 = c.firearms.hitLog.size();
        double start = g.time, stopped = -1;
        Set<Long> responders = new HashSet<>();
        Set<String> tactics = new HashSet<>();
        g.reviewCam = new float[]{p[0] - 4, DevCity.FLOOR + 9, p[1] + 16, p[0] - 6, DevCity.FLOOR + 1, p[1]};
        boolean shot = false;
        Set<Long> fired = new HashSet<>();
        for (int i = 0; i < 60 * 180; i++) {
            t.frames(1);
            for (Npc m : gang) if (c.policeArms.firedRecently(m)) fired.add(m.id);
            for (Npc n : g.npcs) {
                if (!(n.watch() || n.soldier) || !n.alive || !n.loaded || n.distTo(p[0], p[1]) > 40) continue;
                responders.add(n.id);
                String o = n.lastOutcome;
                if (o == null) continue;
                if (o.contains("cover")) tactics.add("cover");
                if (o.contains("flank") || o.contains("angle") || o.contains("step aside")) tactics.add("angle");
            }
            if (!shot && g.time - start > 8) {
                t.shot("stress-armed-group"); shot = true;
                for (Npc m : gang) System.out.printf("    (stress) %s: goal %s target %s (%.1f m from the officer) outcome '%s' main %s provoked %s sees %s%n", m.name, m.goal, g.nameOf(m.fightTarget), m.distTo(cop), m.lastOutcome, m.main() == null ? "-" : m.main().name, m.provokedBy == cop.id, g.ai.canSee(m, cop));
                System.out.printf("    (stress) officer %s: goal %s target %s, alive %s, custody %s%n", cop.name, cop.goal, g.nameOf(cop.fightTarget), cop.alive, g.law.inCustody(cop));
            }
            // the ones who fired are the shooters: anyone who only drew and ran is not one, and is not graded here
            boolean all = !fired.isEmpty(); for (Npc m : gang) if (fired.contains(m.id) && !down(m)) all = false;
            if (all) { stopped = g.time; break; }
        }
        g.reviewCam = null;
        int onBystanders = 0, onPolice = 0, onGang = 0;
        Set<Long> gangIds = new HashSet<>(); for (Npc m : gang) gangIds.add(m.id);
        for (int i = hits0; i < c.firearms.hitLog.size(); i++) {
            long[] h = c.firearms.hitLog.get(i);
            if (!(g.actor(h[0]) instanceof Npc o) || !(o.watch() || o.soldier)) continue;
            if (gangIds.contains(h[1])) onGang++;
            else if (g.actor(h[1]) instanceof Npc v && (v.watch() || v.soldier)) {
                onPolice++;
                System.out.printf("    (diag) %s's round struck officer %s (%.1f m from the shooter, at %.1f m from the shooter's target, alive %s)%n", o.name, v.name, o.distTo(v),
                        g.actor(o.fightTarget) == null ? -1f : v.distTo(g.actor(o.fightTarget)), v.alive);
            }
            else {
                if (h[5] == 1 || h[2] == h[1] && h[6] == 1) continue;   // had a gun out and was the one being shot at: that's no bystander
                onBystanders++;
                var v = g.actor(h[1]);
                System.out.printf("    (diag) that round: aimed at %s, %.1f m away, at %.2f s, armed threat then %s, hostile then %s%n", h[2] == h[1] ? "them" : g.actor(h[2]) == null ? "nobody" : g.actor(h[2]).name, h[4] / 100f, h[3] / 1000f, h[5] == 1, h[6] == 1);
                System.out.printf("    (diag) %s's round struck %s (%s, %.1f m from the shooter, hostile %s, goal %s)%n", o.name, v == null ? "#" + h[1] : v.name,
                        v instanceof Npc vn ? vn.role : "player", v == null ? -1f : o.distTo(v), v != null && g.ai.hostile(o, v), v instanceof Npc vn ? vn.goal : "-");
            }
        }
        int gangDown = 0; for (Npc m : gang) if (down(m)) gangDown++;
        int copsDown = 0; for (long id : responders) if (g.actor(id) instanceof Npc n && (!n.alive || c.recovery.isDowned(n))) copsDown++;
        System.out.printf("    (stress) %d of the group fired: %s%n", fired.size(), gang.stream().map(m -> m.name + (fired.contains(m.id) ? " fired" : " held") + (down(m) ? ", down" : ", up") + " seen by police " + c.enforcement.named(m.id)).toList());
        System.out.printf("    (stress) %d responder(s), %d down; gang %d of 3 stopped in %.1fs; police hits on the gang %d, bystanders %d, police %d; tactics %s; cases %s%n",
                responders.size(), copsDown, gangDown, stopped < 0 ? -1 : stopped - start, onGang, onBystanders, onPolice, tactics,
                gang.stream().map(m -> { var k = c.apprehension.cases.get(m.id); return k == null ? "-" : k.step + "/" + k.officers.size(); }).toList());
        t.need("backup comes to an officer under fire (" + responders.size() + " on scene)", responders.size() >= 3);
        t.need("no police round strikes a bystander", onBystanders == 0);
        t.need("no police round strikes another officer", onPolice == 0);
        if (stopped < 0) for (Npc m : gang) {
            if (!fired.contains(m.id) || down(m)) continue;
            var k = c.apprehension.cases.get(m.id);
            System.out.printf("    (stress) %s still up at (%.0f, %.0f), goal %s, outcome '%s'; case %s%n", m.name, m.x, m.z, m.goal, m.lastOutcome, k == null ? "none" : k.step + " last known (" + Math.round(k.lastX) + ", " + Math.round(k.lastZ) + ") ring " + k.ring);
            if (k != null) for (long id : k.officers) if (g.actor(id) instanceof Npc o) System.out.printf("      officer %s %.1f m away, sees %s, goal %s '%s'%n", o.name, o.distTo(m), g.ai.canSee(o, m), o.goal, o.lastOutcome);
            for (String l : c.apprehension.log) if (l.contains(m.name)) System.out.println("      " + l);
        }
        t.need("the shooters are stopped within three minutes", stopped > 0);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
    }


    /**
     * Five Family men and five officers meet across a street and shoot it out. Graded on how they fight, not who wins:
     * everybody with a gun fires, both crews get behind things, somebody goes round the side while somebody else keeps
     * the other lot's heads down, the Family runs as a crew rather than five idiots, nobody shoots their own side or a
     * passer-by, and it's over inside three minutes. Every gun in the fight is a different model, so the holds, kicks and
     * pump/bolt/lever work all get a run.
     */
    static void shootout() { shootout("in the afternoon", 13, "Sunny"); }
    /** The same fight with the lights out and the rain coming down: they see less, hit less, and still have to fight like a crew. */
    static void shootoutNight() { shootout("at night in the rain", 23, "Rain"); CityChecksEvents.hour(13); g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3); }
    private static void shootout(String when, double hour, String sky) {
        t.section("Stress: five officers and five Family men shoot it out " + when);
        g.ui.console.core.set("ai_ignore_player", "1");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(0, crowd);
        CityChecksEvents.hour(hour); g.weatherSystem.force(sky, p[0], p[1], 3); t.frames(30);
        String[] copGuns = {"pistol", "carbine_rifle", "pump_shotgun", "heavy_pistol", "service_revolver"};
        String[] famGuns = {"smg", "assault_rifle", "pump_shotgun", "magnum_revolver", "compact_pistol"};
        List<Npc> cops = new ArrayList<>(), family = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            float[] a = inView(p[0] - 11, p[1] - 5 + i * 2.5f, p), b = inView(p[0] + 11, p[1] - 5 + i * 2.5f, p);
            Npc cop = dark.ai.People.make(g, dark.ai.People.Kind.POLICE, a[0], a[1], 0), fam = dark.ai.People.make(g, dark.ai.People.Kind.MAFIA, b[0], b[1], 0);
            kit(cop, copGuns[i]); kit(fam, famGuns[i]);
            cop.duty = null; cop.hunt = null;
            cops.add(cop); family.add(fam);
        }
        t.frames(10);
        // the police are answering a shots-fired call on this crew: they come with their guns out, not their batons
        for (Npc fam : family) c.policeArms.fired(fam);
        // the Family opens up; the police answer
        for (int i = 0; i < 5; i++) {
            Npc fam = family.get(i), cop = cops.get(i);
            fam.hostileToPlayer = false; fam.yaw = fam.wantYaw = (float) Math.atan2(-(cop.x - fam.x), -(cop.z - fam.z));
            g.ai.provoked(fam, cop); fam.provokedUntil = g.time + 600; fam.cs.lastAttacker = cop.id; fam.cs.lastHurt = g.time; c.policeArms.ready(fam, cop);
            g.ai.provoked(cop, fam); cop.cs.lastAttacker = fam.id; cop.cs.lastHurt = g.time; c.policeArms.ready(cop, fam);
        }
        Set<Long> copIds = new HashSet<>(), famIds = new HashSet<>();
        for (Npc n : cops) copIds.add(n.id); for (Npc n : family) famIds.add(n.id);
        int hits0 = c.firearms.hitLog.size();
        Map<String, Set<String>> tactics = Map.of("police", new HashSet<>(), "family", new HashSet<>());
        Set<Long> fired = new HashSet<>();
        Map<String, Integer> shotsBy = new HashMap<>();
        double start = g.time, over = -1;
        int pic = 0;
        g.reviewCam = new float[]{p[0], DevCity.FLOOR + 14, p[1] + 20, p[0], DevCity.FLOOR + 1, p[1]};
        // Sydney under fire: who gets hit, whether the body takes the round (stumbles), comes back up, and moves after
        List<Npc> all = new ArrayList<>(cops); all.addAll(family);
        Map<Long, double[]> hitAt = new HashMap<>();   // id -> {time, x, z} of the latest round taken
        Set<Long> early = new HashSet<>(), hitIds = new HashSet<>(), stumbled = new HashSet<>(), recovered = new HashSet<>(), moved = new HashSet<>(), toCover = new HashSet<>();
        Map<Long, Boolean> wasReacting = new HashMap<>();
        Map<Long, Float> hpWas = new HashMap<>();
        int heavy = 0, light = 0, heavyStumbles = 0, lightStumbles = 0;
        Map<Long, Double> heavyAt = new HashMap<>();
        Set<Long> there = new HashSet<>(); for (Npc n : g.npcs) there.add(n.id);
        Map<Long, Boolean> lastHeavy = new HashMap<>();
        List<double[]> heavyPending = new ArrayList<>();
        int seen = c.firearms.hitLog.size(), reacts0 = (int) g.reactions.started;
        boolean stumbleShot = false;
        for (int i = 0; i < 60 * 180; i++) {
            t.frames(1);
            for (; seen < c.firearms.hitLog.size(); seen++) {
                long v = c.firearms.hitLog.get(seen)[1];
                if (g.actor(v) instanceof Npc hv && all.contains(hv) && hv.alive) {
                    hitIds.add(v); hitAt.put(v, new double[]{g.time, hv.x, hv.z});
                    float took = hpWas.getOrDefault(v, hv.hp) - hv.hp;
                    boolean big = took >= hv.maxHp() * 0.18f && !Boolean.TRUE.equals(wasReacting.get(v)) && g.time - hv.poseAt < 0.45;   // off camera nobody stumbles, there's no pose to take over
                    if (big) { heavy++; heavyPending.add(new double[]{v, g.time}); } else if (!Boolean.TRUE.equals(wasReacting.get(v))) light++;
                    if (big) heavyAt.put(v, g.time);
                    lastHeavy.put(v, g.time - heavyAt.getOrDefault(v, -99.0) < 1);   // a nick on top of a heavy one doesn't make it a nick
                }
            }
            // a heavy round that put them down is a collapse, not a stumble owed: it leaves the count once that's clear
            for (var it = heavyPending.iterator(); it.hasNext(); ) { double[] hp = it.next(); if (g.time - hp[1] < 1.0) continue; it.remove(); if (g.actor((long) hp[0]) instanceof Npc hv && down(hv)) heavy--; }
            for (Npc n : all) {
                boolean r = n.reacting;
                // a body going down (dead, or downed and bleeding) isn't a stumble: that's a collapse, whatever the last round was
                if (r && !Boolean.TRUE.equals(wasReacting.get(n.id)) && hitAt.containsKey(n.id) && g.time - hitAt.get(n.id)[0] < 1.0 && n.alive && !c.recovery.isDowned(n)) {
                    stumbled.add(n.id);
                    if (Boolean.TRUE.equals(lastHeavy.get(n.id))) heavyStumbles++; else { lightStumbles++; System.out.printf("    (diag) %s went over from a light hit: %.1f of %.0f hp left, was at %.1f before, '%s'%n", n.name, n.hp, n.maxHp(), hpWas.getOrDefault(n.id, 0f), n.lastOutcome); }
                    if (!stumbleShot) { closeOn(n); t.frames(1); t.shot("shootout-stumble"); stumbleShot = true; g.reviewCam = new float[]{p[0], DevCity.FLOOR + 14, p[1] + 20, p[0], DevCity.FLOOR + 1, p[1]}; }
                }
                if (Boolean.TRUE.equals(wasReacting.get(n.id)) && !r && n.alive && !c.recovery.isDowned(n)) recovered.add(n.id);
                wasReacting.put(n.id, r);
                hpWas.put(n.id, n.hp);
                double[] h = hitAt.get(n.id);
                if (h != null && n.alive && !c.recovery.isDowned(n) && g.time - h[0] < 5) {
                    if (Math.hypot(n.x - h[1], n.z - h[2]) > 1.2) moved.add(n.id);
                    if (n.lastOutcome != null && n.lastOutcome.contains("cover")) toCover.add(n.id);
                }
            }
            for (Npc n : cops) note(n, "police", tactics, fired, shotsBy);
            for (Npc n : family) note(n, "family", tactics, fired, shotsBy);
            double el = g.time - start;
            if (System.getenv("SHOOTOUT_TRACE") != null && i % 60 == 0) for (Npc n : all) if (!down(n)) {
                rpg.actor.Actor ft = g.actor(n.fightTarget);
                System.out.printf("      [t%3.0f] %-3s %-18s %-15s sh=%s tgt=%s d=%.1f see=%s rl=%.2f shot=%.1f hp=%.0f %s%s '%s'%n", el, cops.contains(n) ? "cop" : "fam", n.name, n.main() == null ? "-" : n.main().id,
                        n.sheathed, ft == null ? "-" : ft.name, ft == null ? 0f : n.distTo(ft), ft != null && g.ai.canSee(n, ft), n.cs.reload, g.time - n.gunShotAt, n.hp, n.goal, n.reacting ? " (knocked about)" : "", n.lastOutcome);
            }
            if (pic == 0 && el > 6) { t.shot("shootout-overview"); pic++; }
            // close in on whoever is shooting from cover or waiting on covering fire: the hold and the kick up close
            if (pic == 1 && el > 14) { Npc s = pick(cops, family); if (s != null) { closeOn(s); t.frames(2); t.shot("shootout-shooter-" + gunName(s)); } pic++; g.reviewCam = new float[]{p[0], DevCity.FLOOR + 14, p[1] + 20, p[0], DevCity.FLOOR + 1, p[1]}; }
            if (pic == 2 && el > 24) { Npc s = pick(family, cops); if (s != null) { closeOn(s); t.frames(2); t.shot("shootout-shooter-" + gunName(s)); } pic++; g.reviewCam = new float[]{p[0], DevCity.FLOOR + 14, p[1] + 20, p[0], DevCity.FLOOR + 1, p[1]}; }
            boolean famDown = family.stream().allMatch(CityChecksStress::down), copsDown = cops.stream().allMatch(CityChecksStress::down);
            // dropped in the opening seconds: they never had the chance to shoot at anything
            if (g.time - start < 4) for (List<Npc> side : List.of(cops, family)) for (Npc n : side) if (down(n) || n.reacting) early.add(n.id);
            if (famDown || copsDown) { over = g.time; break; }
        }
        g.reviewCam = null;
        System.out.printf("    (shootout) triggers held since the start of the run %d, lines refused for somebody far behind %d%n", c.firearms.heldFire, c.firearms.heldFar);
        int friendly = 0, bystanders = 0, across = 0; Set<String> blasts = new HashSet<>();
        for (int i = hits0; i < c.firearms.hitLog.size(); i++) {
            long[] h = c.firearms.hitLog.get(i);
            boolean sCop = copIds.contains(h[0]), sFam = famIds.contains(h[0]);
            if (!sCop && !sFam) continue;
            boolean vCop = copIds.contains(h[1]) || g.actor(h[1]) instanceof Npc v && (v.watch() || v.soldier), vFam = famIds.contains(h[1]) || c.roles.role(h[1]) == dark.role.Roles.Role.MAFIA;   // the rest of the crew comes running
            if (sCop && vCop || sFam && vFam) { friendly++; System.out.printf("    (diag) friendly fire: %s hit %s at %.1f m, t %.1f, after %s, threat %d, hostile %d%n", g.nameOf(h[0]), g.nameOf(h[1]), h[4] / 100f, h[3] / 1000f, h[2] == 0 ? "nobody" : g.nameOf(h[2]), h[5], h[6]); }
            else if (sCop && vFam || sFam && vCop) across++;
            else { if (blasts.add(h[0] + "@" + h[3])) bystanders++; System.out.printf("    (diag) stray: %s hit %s at %.1f m, t %.1f, after %s%s%n", g.nameOf(h[0]), g.nameOf(h[1]), h[4] / 100f, h[3] / 1000f, h[2] == 0 ? "nobody" : g.nameOf(h[2]), g.actor(h[0]) instanceof Npc s ? String.format(", temper %.2f, crazed %s", dark.social.Temperament.of(s).fight, s.berserk) : ""); }   // one pull of a shotgun is one mistake, however many pellets
        }
        long copFired = cops.stream().filter(n -> fired.contains(n.id)).count(), famFired = family.stream().filter(n -> fired.contains(n.id)).count();
        System.out.printf("    (shootout) %s in %.0f s: police fired %d/5, Family %d/5; hits across %d, friendly %d, strays %d%n",
                over < 0 ? "unresolved" : family.stream().allMatch(CityChecksStress::down) ? "Family stopped" : "police down", (over < 0 ? g.time : over) - start, copFired, famFired, across, friendly, bystanders);
        System.out.printf("    (shootout) police tactics %s; Family tactics %s; shots by gun %s%n", tactics.get("police"), tactics.get("family"), shotsBy);
        for (Npc n : cops) System.out.printf("      cop %-18s %-16s %s, '%s'%n", n.name, gunName(n), down(n) ? "down" : "up", n.lastOutcome);
        for (Npc n : family) System.out.printf("      fam %-18s %-16s %s, '%s'%n", n.name, gunName(n), down(n) ? "down" : "up", n.lastOutcome);
        int reacts = (int) (g.reactions.started - reacts0);
        System.out.printf("    (sydney) heavy hits %d (%d stumbled), light hits %d (%d stumbled)%n", heavy, heavyStumbles, light, lightStumbles);
        System.out.printf("    (sydney) %d fighter(s) hit; %d stumbled in Sydney's hands, %d back on their feet, %d moved after the hit, %d went to cover; %d bodies handed to Sydney%n",
                hitIds.size(), stumbled.size(), recovered.size(), moved.size(), toCover.size(), reacts);
        boolean quick = over > 0 && over - start < 10;   // done before half of them were set
        long copMute = cops.stream().filter(n -> !fired.contains(n.id) && !early.contains(n.id)).count(), famMute = family.stream().filter(n -> !fired.contains(n.id) && !early.contains(n.id)).count();
        t.need("everyone who lasts four seconds shoots, bar one a side (police " + copFired + " fired, " + copMute + " never did; Family " + famFired + ", " + famMute + ")", copFired >= 2 && famFired >= 2 && (quick || copMute <= 1 && famMute <= 1));
        t.need("a round that really tears in throws the body: Sydney takes it and they stumble (" + heavyStumbles + " of " + heavy + " heavy hits)", heavy == 0 || heavyStumbles * 2 >= heavy);
        t.need("a graze isn't a stumble: light hits flinch and carry on (" + lightStumbles + " of " + light + " light hits stumbled)", lightStumbles * 5 <= Math.max(5, light));
        t.need("rounds land at all (" + hitIds.size() + " fighter(s) hit)", !hitIds.isEmpty());
        t.need("someone who stumbles and is still in it gets back up (" + recovered.size() + ")", quick || recovered.size() >= 1 || stumbled.stream().noneMatch(id -> g.actor(id) instanceof Npc n && !down(n)));
        long standing = hitIds.stream().filter(id -> g.actor(id) instanceof Npc n && (recovered.contains(id) || n.alive && !c.recovery.isDowned(n))).count();
        t.need("hit and still up, they don't stand there: they move, most of them toward cover (" + moved.size() + " moved, " + toCover.size() + " to cover, of " + standing + ")", standing == 0 || moved.size() * 2 >= standing);
        t.need("both sides fight from cover", tactics.get("police").contains("cover") && tactics.get("family").contains("cover"));
        // going round takes time: a fight that's over in seconds never gets that far
        boolean brief = over > 0 && over - start < 18;
        t.need("somebody goes round the side", brief || tactics.get("police").contains("flank") || tactics.get("family").contains("flank"));
        t.need("somebody keeps the other side's heads down while it happens", brief || tactics.get("police").contains("covering fire") || tactics.get("family").contains("covering fire")
                || tactics.get("police").contains("wait for cover") || tactics.get("family").contains("wait for cover"));
        t.need("the Family fights as a crew (squad orders: " + tactics.get("family") + ")", tactics.get("family").contains("flank") || tactics.get("family").contains("anchor") || tactics.get("family").contains("covering fire"));
        t.need("nobody shoots their own side (" + friendly + ")", friendly == 0);
        long careless = 0; for (int i = hits0; i < c.firearms.hitLog.size(); i++) { long[] h = c.firearms.hitLog.get(i); if (copIds.contains(h[0]) && !famIds.contains(h[1]) && !copIds.contains(h[1]) && c.roles.role(h[1]) != dark.role.Roles.Role.MAFIA && !(g.actor(h[1]) instanceof Npc v && (v.watch() || v.soldier))) careless++; }
        // the police don't get one. a hothead with a machine pistol spraying down a street might
        t.need("no police round strikes a passer-by (" + careless + "), and the Family's barely do (" + bystanders + ")", careless == 0 && bystanders <= 1);
        t.need("rounds land across the street (" + across + ")", across >= 3);
        t.need("it's settled inside three minutes", over > 0);
        for (Npc n : cops) if (n.alive && !g.law.inCustody(n)) g.ai.discard(n);
        for (Npc n : family) if (n.alive && !g.law.inCustody(n)) g.ai.discard(n);
        // the mates who came running as well, or the next check starts in the middle of this one
        for (Npc n : new ArrayList<>(g.npcs)) if (n.alive && n.loaded && n.fightTarget != 0 && !n.watch() && !n.soldier && c.roles.role(n.id) == dark.role.Roles.Role.MAFIA && !g.law.inCustody(n)) { if (there.contains(n.id)) over(n); else g.ai.discard(n); }
        g.ui.console.core.set("ai_ignore_player", "0");
    }
    /** The fight's off, for them and for everybody after them. Calling off just one side gets the other one shot. */
    private static void over(Npc n) {
        for (Npc o : g.npcs) if (o.alive && o.fightTarget == n.id) { o.fightTarget = 0; o.hunt = null; g.ai.calm(o); }
        n.fightTarget = 0; n.hunt = null; g.ai.calm(n);
    }
    /** The clinic's shelf filled: these are about what the crews do, not whether the supplier's turned up. */
    private static void kits() { var k = c.stores.get("clinic").lines.get("trauma_kit"); k.qty = Math.max(k.qty, 8); }
    static String gunName(Npc n) { var m = n.main() == null ? null : Guns.model(n.main()); return m == null ? (n.main() == null ? "empty" : n.main().id) : m.id(); }
    /** What one fighter is doing this frame, filed under their side. */
    private static void note(Npc n, String side, Map<String, Set<String>> tactics, Set<Long> fired, Map<String, Integer> shots) {
        if (g.time - n.gunShotAt < 1e-6 && n.main() != null) shots.merge(n.main().id, 1, Integer::sum);
        if (n.gunShotAt > -50) fired.add(n.id);
        String o = n.lastOutcome;
        var s = tactics.get(side);
        if (g.time - n.coveringAt < 0.1) s.add("covering fire");   // the shooting overwrites what they say they're at
        if (o == null) return;
        if (o.contains("cover") && !o.contains("covering fire") && !o.startsWith("waiting for covering")) s.add("cover");
        if (o.contains("flank")) s.add("flank");
        if (o.contains("covering fire") && o.startsWith("laying")) s.add("covering fire");
        if (o.startsWith("waiting for covering fire")) s.add("wait for cover");
        if (o.contains("assigned line") || o.contains("front") || o.contains("holding the line")) s.add("anchor");
    }
    private static Npc pick(List<Npc> first, List<Npc> second) {
        // the picture is of a gun being fired: someone upright, not reeling, gun in hand, shooting this second
        for (List<Npc> l : List.of(first, second)) for (Npc n : l) if (!down(n) && !n.reacting && dark.item.CityItems.firearm(n.main()) && !n.sheathed && g.time - n.gunShotAt < 0.6) return n;
        for (List<Npc> l : List.of(first, second)) for (Npc n : l) if (!down(n) && n.main() != null && n.lastOutcome != null && n.lastOutcome.contains("cover")) return n;
        for (List<Npc> l : List.of(first, second)) for (Npc n : l) if (!down(n) && n.main() != null) return n;
        return null;
    }
    /** A three-quarter camera off the shooter's gun side. */
    private static void closeOn(Npc n) {
        float fx = -(float) Math.sin(n.yaw), fz = -(float) Math.cos(n.yaw), rx = (float) Math.cos(n.yaw), rz = -(float) Math.sin(n.yaw);
        g.reviewCam = new float[]{n.x + fx * 2.6f + rx * 1.6f, n.y + 1.7f, n.z + fz * 2.6f + rz * 1.6f, n.x + fx * 0.6f, n.y + 1.25f, n.z + fz * 0.6f};
    }
    /** A specific gun in the hand, loaded, with boxes for it in the pack; what they carried goes in the pack. */
    static void kit(Npc n, String id) {
        rpg.item.ItemDef d = rpg.item.Items.find(id);
        ItemStack held = n.eq.get(rpg.item.ItemDef.Slot.MAIN);
        if (held != null) { n.eq.set(rpg.item.ItemDef.Slot.MAIN, null); if (!n.store(held)) { g.state.burn(held.def, held.amount); } }
        ItemStack gun = new ItemStack(d, 1);
        gun.charges = Guns.magazine(gun); gun.origin = g.state.newEntityId();
        n.eq.set(rpg.item.ItemDef.Slot.MAIN, gun); g.state.mint(d, 1);
        rpg.item.ItemDef box = Guns.model(d).ammo();
        if (n.store(new ItemStack(box, 60))) g.state.mint(box, 60);
        n.sheathed = false;
    }

    /**
     * Search and breach by force, and the chain of command (gamefixes). The player is lost inside a shop whose front door
     * is locked. Patrol searches it their way (knock and announce, two together) and does not force the door: they ask for
     * tactical. SWAT comes, takes the building from patrol, announces, breaches and clears it two to a room with one on
     * rear security. At six stars the soldiers take the building from SWAT, who hold the perimeter.
     */
    static void breachDoctrine() {
        t.section("Stress: search and breach by force");
        g.ui.console.core.set("ai_ignore_player", "1");
        var store = DevCity.place("store");
        t.at(store.cx(), DevCity.FLOOR, store.cz(), 0);
        float[] door = c.enforcement.entrance(store);
        rpg.objects.Door front = null;
        for (var d : g.objects.doors()) if (!d.removed && !d.cellDoor && !d.fenceGate && Math.hypot(d.x - door[0], d.z - door[1]) < 2.5) front = d;
        boolean wasLocked = front != null && front.locked;
        if (front != null) { front.setOpen(g, false, null, 0); front.setLocked(g, true); }
        var in = CityChecks005.pursuit(3, "ARMED_ASSAULT");
        in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING; in.searchUntil = g.time + 900;
        // someone else inside, minding their own business: found, they are given commands and sent out to the cordon
        float[] inside = CityChecks005.clearSpot(store.cx() + 1.5f, store.cz() + 1.5f, 1, 1);
        Npc shopper = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, inside[0], inside[1], 0);
        dark.law.Enforcement.Sweep sw = null;
        java.util.Map<dark.law.Command.Force, Double> forces = new java.util.LinkedHashMap<>();
        boolean rearSecurity = false, pairs = false;
        double start = g.time;
        double six = -1;
        Set<Long> stackedUp = new HashSet<>(); double swatIn = -1;
        Boolean inAtEntry = null;   // (was the shopper still inside when the first team went in?)
        for (int i = 0; i < 60 * 480; i++) {
            t.frames(1);
            in.searchUntil = Math.max(in.searchUntil, g.time + 60);
            if (six > 0 && (i % 1800) == 0) {
                float nearest = Float.MAX_VALUE; for (Npc n : g.npcs) if (n.soldier && n.alive) nearest = Math.min(nearest, n.distTo(door[0], door[1]));
                System.out.printf("    (stress) %.0fs after six stars: %d soldier(s) on it, nearest %.0f m from the door, pursuit %s%n", g.time - six, c.military.assignedTo(in.id), nearest, in.pursuit);
            }
            if (six > 0 && g.time - six > 300) break;
            sw = c.enforcement.sweeps.get(in.id);
            if (sw != null) forces.putIfAbsent(sw.force, g.time - start);
            if (sw != null && sw.entered && inAtEntry == null) inAtEntry = store.inside(shopper.x, shopper.z);
            for (Npc n : g.npcs) if (n.duty != null && n.duty.incident == in.id && n.duty.kind == rpg.ai.Duty.Kind.CLEAR) {
                if ("SECURITY".equals(n.duty.room)) rearSecurity = true;
                if ("STACK".equals(n.duty.room) && n.duty.arrived() && !store.inside(n.x, n.z) && n.distTo(door[0], door[1]) < 6) stackedUp.add(n.id);
                for (Npc m : g.npcs) if (m != n && m.duty != null && m.duty.kind == rpg.ai.Duty.Kind.CLEAR && m.duty.incident == in.id && "ASSIGNED".equals(n.duty.room) && m.duty.stack == n.duty.stack && "ASSIGNED".equals(m.duty.room)) pairs = true;
            }
            if (i == 60 * 30) t.shot("stress-breach");
            if (six < 0 && i % 1800 == 0) {
                StringBuilder who = new StringBuilder();
                for (Npc n : g.npcs) if (n.alive && n.watch() && n.duty != null && n.duty.incident == in.id) who.append(String.format("%s %s %s %.1fm '%s' at %.1f,%.1f,%.1f to %.1f,%.1f ok %s fails %d pause %.0f; ", n.name, n.duty.kind, n.duty.room, Math.hypot(n.x - n.duty.x, n.z - n.duty.z), n.lastOutcome, n.x, n.y, n.z, n.duty.x, n.duty.z, g.vox.navigation.validPoint(n.duty.x, DevCity.FLOOR, n.duty.z, d -> !d.locked || d.keeps(n.id)), n.failStreak, n.navPauseUntil - g.time));
                var br = front == null ? null : c.breaches.byDoor.get(front.id);
                System.out.printf("    (diag) %.0fs: sweep %s, tactical %s, breach %s, officers alive %d | %s%n", g.time - start, sw == null ? "none" : sw.force + " stacked " + sw.stacked + " entered " + sw.entered, in.tacticalRequested,
                        br == null ? "none" : br.how + " stacked " + br.stacked.size() + "/" + br.team.size() + " called " + (br.calledAt >= 0) + " at it " + (br.actAt >= 0) + " open " + br.open, g.npcs.stream().filter(n -> n.alive && n.watch()).count(), who);
            }
            if (six > 0) { in.stars = 6; in.peak = 6; in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING; }
            if (sw != null && sw.force == dark.law.Command.Force.SWAT && sw.entered && six < 0) {
                // the next step up while SWAT is inside: six stars, and the soldiers come to take the building over
                System.out.printf("    (stress) SWAT inside the store at %.0fs: %d breach(es), calls %s%n", g.time - start, sw.breaches, sw.calls);
                c.enforcement.devWanted(6);   // (the case confirmed by an officer, with the obligations that come with it)
                in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING;
                six = g.time; swatIn = six - start;
            }
            if (sw != null && sw.force == dark.law.Command.Force.MILITARY && sw.done) break;
        }
        sw = c.enforcement.sweeps.get(in.id);
        System.out.printf("    (stress) forces on the building %s; tactical requested %s; rear security %s, pairs %s; law %s, door %s, case %s %d stars; last sweep %s%n", forces, in.tacticalRequested, rearSecurity, pairs, c.law.state, front == null ? "none" : front.locked ? "locked" : "unlocked", in.pursuit, in.stars,
                sw == null ? "none" : sw.force + " done " + sw.done + ", " + sw.breaches + " breach(es), " + sw.flashbangs + " flashbang(s), " + sw.frags + " grenade(s), calls " + sw.calls);
        t.need("patrol searches the building first, and does not force the locked door: they ask for tactical", forces.containsKey(dark.law.Command.Force.PATROL) && in.tacticalRequested);
        if (front == null || front.locked) {
            StringBuilder others = new StringBuilder();
            for (var o : c.enforcement.incidents.values()) if (o != in && o.stars > 0 && o.pursuit != dark.law.Enforcement.Pursuit.RESOLVED && o.pursuit != dark.law.Enforcement.Pursuit.DORMANT)
                others.append(String.format("[%d %s %d stars %s] ", o.id, o.kind, o.stars, o.pursuit));
            StringBuilder team = new StringBuilder();
            for (Npc n : g.npcs) if (n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CLEAR) team.append(String.format("%s %s %s %s; ", n.name, n.duty.room, n.duty.arrived() ? "there" : String.format("%.0f m off", Math.hypot(n.x - n.duty.x, n.z - n.duty.z)), n.duty.incident == in.id ? "" : "(other case)"));
            System.out.printf("    (diag) breach: sweep %s, other live cases %s, the team %s%n", sw == null ? "none" : sw.force + " stacked " + sw.stacked + " entered " + sw.entered, others, team);
        }
        t.need("SWAT takes the building over from patrol and breaches it", forces.containsKey(dark.law.Command.Force.SWAT) && front != null && !front.locked);
        t.need("they stack up outside the door, not in the bricks (" + stackedUp.size() + ")", stackedUp.size() >= 4);
        t.need(String.format("nobody stands about at the station first (SWAT in at %.0f s)", swatIn), swatIn > 0 && swatIn < 75);
        t.need("SWAT clears two to a room with rear security", pairs && rearSecurity);
        var last = c.enforcement.sweeps.get(in.id);
        System.out.printf("    (stress) the shopper: inside when the team went in %s, ordered out %s, now %s the store%n", inAtEntry, last != null && last.ordered.contains(shopper.id), store.inside(shopper.x, shopper.z) ? "inside" : "outside");
        t.need("nobody but the suspect is left inside: anyone found is ordered out (or has already fled the noise)", !store.inside(shopper.x, shopper.z) && (!Boolean.TRUE.equals(inAtEntry) || last != null && last.ordered.contains(shopper.id) || !shopper.alive || shopper.goal == rpg.ai.Brain.Goal.FLEE || shopper.goal == rpg.ai.Brain.Goal.HIDE || shopper.fearOf != 0));
        g.ai.discard(shopper);
        t.need("a device goes in ahead of the entry team (a flashbang, or the soldiers' grenade)", sw != null && sw.flashbangs + sw.frags >= 1);
        t.need("at six stars the soldiers take the building from SWAT", forces.containsKey(dark.law.Command.Force.MILITARY));
        if (front != null) front.setLocked(g, wasLocked);
        g.ui.console.core.set("ai_ignore_player", "0");
        c.enforcement.devWanted(0);
    }

    /**
     * Two residents come to blows in a street with people about. Graded as real life goes: it is seen and called in, the
     * police come and break it up and take the one who is still swinging (or both), nobody draws a gun on two people
     * fighting with their fists, and nobody dies of it.
     */
    static void streetFight() {
        t.section("Stress: a fistfight in the street");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(5, crowd);
        Npc a = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 1, p[1], 0);
        Npc b = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] - 1, p[1], 0);
        t.frames(10);
        a.yaw = a.wantYaw = (float) Math.atan2(-(b.x - a.x), -(b.z - a.z)); b.yaw = b.wantYaw = (float) Math.atan2(-(a.x - b.x), -(a.z - b.z));
        g.ai.provoked(a, b); g.ai.provoked(b, a);
        int hits0 = c.firearms.hitLog.size();
        double start = g.time, firstBlow = -1, firstOfficer = -1, settled = -1;
        boolean gun = false; String before = "", killed = "";
        int watching = 0; long said0 = c.life.onlookers.lines;
        for (int i = 0; i < 60 * 180; i++) {
            t.frames(1);
            if (i % 30 == 0) {
                int k = 0; for (Npc n : g.npcs) if (c.life.onlookers.watching(n) && n.distTo(a) < 16) k++;
                if (k > watching) { watching = k; if (k >= 2) { g.reviewCam = new float[]{a.x + 8, a.y + 5, a.z + 8, a.x, a.y + 0.8f, a.z}; t.shot("street-fight-crowd"); g.reviewCam = null; } }
            }
            if (killed.isEmpty() && (!a.alive || !b.alive)) killed = before;
            before = String.format("%s hp %.1f out cold %s holding %s; %s hp %.1f out cold %s holding %s", a.name, a.hp, c.consciousness.unconscious(a), a.main() == null ? "nothing" : a.main().name,
                    b.name, b.hp, c.consciousness.unconscious(b), b.main() == null ? "nothing" : b.main().name);
            if (firstBlow < 0 && (a.cs.lastAttacker == b.id || b.cs.lastAttacker == a.id)) firstBlow = g.time;
            for (Npc n : g.npcs) if (n.watch() && n.alive && n.loaded && (n.distTo(a) < 25 || n.distTo(b) < 25)) {
                if (firstOfficer < 0) firstOfficer = g.time;
                if (dark.item.CityItems.firearm(n.main()) && (n.fightTarget == a.id || n.fightTarget == b.id)) gun = true;
            }
            boolean aOut = !a.alive || c.recovery.isDowned(a) || g.law.inCustody(a), bOut = !b.alive || c.recovery.isDowned(b) || g.law.inCustody(b);
            boolean quiet = a.fightTarget != b.id && b.fightTarget != a.id;
            if (firstOfficer > 0 && (g.law.inCustody(a) || g.law.inCustody(b)) && (quiet || aOut && bOut)) { settled = g.time; break; }
        }
        int shots = c.firearms.hitLog.size() - hits0;
        System.out.printf("    (stress) first blow %.1fs, police there %.1fs, settled %.1fs; %s %s, %s %s; police shots that hit %d; log %s%n",
                firstBlow < 0 ? -1 : firstBlow - start, firstOfficer < 0 ? -1 : firstOfficer - start, settled < 0 ? -1 : settled - start,
                a.name, a.alive ? g.law.inCustody(a) ? "in custody" : "free" : "dead", b.name, b.alive ? g.law.inCustody(b) ? "in custody" : "free" : "dead", shots,
                c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 5), c.apprehension.log.size()));
        System.out.printf("    (stress) %d stopped to watch, %d lines from the crowd%n", watching, c.life.onlookers.lines - said0);
        t.need("the two actually fight", firstBlow > 0);
        t.need("the police come to a fight in the street", firstOfficer > 0);
        t.need("nobody draws a gun on a fistfight", !gun);
        if (!killed.isEmpty()) System.out.println("    (stress) the frame before the death: " + killed);
        t.need("both fighters live", (a.alive || c.recovery.isDowned(a)) && (b.alive || c.recovery.isDowned(b)));
        if (settled < 0) for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && (o.distTo(a) < 40 || o.distTo(b) < 40))
            System.out.printf("    (diag) officer %s: %.1f m from %s (sees %s), %.1f m from %s (sees %s); free %s, goal %s, duty %s, '%s'%n", o.name, o.distTo(a), a.name, g.ai.canSee(o, a),
                    o.distTo(b), b.name, g.ai.canSee(o, b), c.apprehension.free(o), o.goal, o.duty == null ? "-" : o.duty.kind + " " + o.duty.why, o.lastOutcome);
        t.need("it ends with an arrest within three minutes", settled > 0);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
        for (Npc n : new Npc[]{a, b}) if (n.alive && !g.law.inCustody(n)) g.ai.discard(n);
    }

    /** Somebody with a day to get on with, rather than a body stood there: borrowed off the nearest resident who has one. */
    static void settle(Npc n) {
        String[] traits = {"nosy", "talkative", "calm", "easygoing", "nervous", "practical"};
        for (Npc o : g.npcs) if (o.routine != null && o.routine.postPlace != null && !o.watch()) {
            var r = new dark.ai.Routine("check:" + n.id, "Local", dark.ai.Routine.Schedule.IDLE, o.routine.postPlace, o.routine.postPoint, null, traits[(int) Math.floorMod(n.id, (long) traits.length)], "");
            r.postX = n.x; r.postY = n.y; r.postZ = n.z; r.home = o.routine.home;
            n.routine = r; return;
        }
    }

    /**
     * A timber shed goes up with people about. Whoever's in the heat gets out of it, some of the rest stop at a sane
     * distance and stare, nobody walks into the flames, and then a man on fire empties the front row.
     */
    static void fireCrowd() {
        t.section("Stress: a shed on fire in the street");
        CityChecks.daytime();
        final int F = DevCity.FLOOR, R = 20;
        int[] lot = openLot(R * 2, R * 2);
        final int cx = lot[0] + R, cz = lot[1] + R;
        System.out.printf("    (fire) lot at %d,%d with %d columns in the way%n", lot[0], lot[1], lot[2]);
        float[] watch = CityChecks005.clearSpot(cx, cz + 17, 1, 1);
        g.teleport(g.player, watch[0], F, watch[1]); g.ui.console.core.set("ai_ignore_player", "1");
        t.frames(60);
        List<int[]> placed = new ArrayList<>();
        List<Npc> crowd = new ArrayList<>();
        var look = c.life.onlookers; var nerves = c.life.motives;
        try {
            g.plannedEdits = true;
            for (int x = cx - 2; x <= cx + 2; x++) for (int z = cz - 2; z <= cz + 2; z++) for (int y = F; y < F + 4; y++) {
                boolean wall = x == cx - 2 || x == cx + 2 || z == cz - 2 || z == cz + 2 || y == F + 3;
                if (!wall) continue;
                placed.add(new int[]{x, y, z, g.vox.block(x, y, z)}); g.setBlock(x, y, z, Blocks.PLANKS);
            }
            g.plannedEdits = false;
            for (int i = 0; i < 10; i++) {   // two right by it, the rest across the way
                double ang = i * Math.PI / 5; float r = i % 5 == 0 ? 6 : 17;
                float[] at = CityChecks005.clearSpot(cx + (float) Math.sin(ang) * r, cz + (float) Math.cos(ang) * r, 0, 0);
                Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, at[0], at[1], 0);
                settle(n); crowd.add(n);
            }
            t.frames(60);
            long said0 = look.lines; int most = 0, cells = 0, tooClose = 0; boolean seen = false; float peak = 0; java.util.Set<Long> heat = new java.util.HashSet<>(), got = new java.util.HashSet<>();
            java.util.Set<String> lines = new java.util.LinkedHashSet<>();
            for (int i = 0; i < 60 * 60; i++) {
                if (i < 600 && i % 30 == 0) g.chemistry.emit(g.player, astratto.bridge.AstrattoNative.CHEM_FIRE, cx, F + .6f, cz + 3.2f, 1.2f, 3, .6f);
                t.frames(1);
                if (i % 15 != 0) continue;
                int burning = 0; for (var cell : g.chemistry.active) if (rpg.world.FireSafety.uncontrolled(cell)) burning++;
                cells = Math.max(cells, burning);
                seen |= look.spectacles.stream().anyMatch(s -> s.kind().equals("fire"));
                int k = 0;
                for (Npc n : crowd) {
                    float d = n.distTo(cx, cz);
                    if (burning > 0 && d < 9) heat.add(n.id);
                    if (heat.contains(n.id) && d > 10) got.add(n.id);
                    if (look.settled(n)) { k++; if (d < 9) tooClose++; }
                    peak = Math.max(peak, nerves.fear(n));
                    if (n.speech != null) lines.add(n.name + ": " + n.speech);
                }
                if (i == 60 * 12) { g.reviewCam = new float[]{cx + 9, F + 4, cz + 12, cx, F + 3, cz}; t.shot("fire-blaze"); g.reviewCam = null; }
                if (k > most) { most = k; if (k >= 2) { g.reviewCam = new float[]{cx + 15, F + 9, cz + 19, cx, F + 1.5f, cz}; t.shot("fire-crowd"); g.reviewCam = null; } }
            }
            System.out.printf("    (fire) %d cells alight at worst; %d stood and watched, %d of %d got out of the heat, worst fear %.2f, %d crowd lines%n", cells, most, got.size(), heat.size(), peak, look.lines - said0);
            for (String l : lines) System.out.println("    (fire) " + l);
            t.need("nobody running from a fire talks as if there's a gunman", lines.stream().noneMatch(l -> l.contains("shooting") || l.contains("find me")));
            t.need("the shed burns (" + cells + ")", cells >= 3);
            t.need("the street notices the fire", seen);
            t.need("people stop to watch it (" + most + ")", most >= 2);
            t.need("nobody watches from inside the heat (" + tooClose + ")", tooClose == 0);
            t.need("whoever was in the heat got out of it (" + got.size() + " of " + heat.size() + ")", got.size() == heat.size());
            // now one of them catches
            Npc lit = null; for (Npc n : crowd) if (n.alive && (lit == null || n.distTo(cx, cz) < lit.distTo(cx, cz))) lit = n;
            if (lit != null) { float[] open = CityChecks005.clearSpot(cx - 4, cz + 11, 4, 4); lit.duty = null; g.teleport(lit, open[0], F, open[1]); t.frames(10); }   // out in the road, where it can be seen
            int ran0 = nerves.ran; float before = 0, after = 0; java.util.Set<String> shouts = new java.util.LinkedHashSet<>(); boolean caught = false;
            for (Npc n : crowd) before = Math.max(before, nerves.fear(n));
            for (int i = 0; i < 60 * 12 && lit != null; i++) {
                if (i < 120 && i % 10 == 0) g.chemistry.emit(g.player, astratto.bridge.AstrattoNative.CHEM_FIRE, lit.x, lit.y + .8f, lit.z, .5f, 3, .4f);
                t.frames(1); caught |= lit.burnSince >= 0;
                for (Npc n : crowd) if (n != lit) { after = Math.max(after, nerves.fear(n)); if (caught && n.speech != null) shouts.add(n.name + ": " + n.speech); }
                if (i == 60) {
                    for (int k = 0; k < 32; k++) {   // from wherever there's nothing in the way
                        float ex = lit.x + (float) Math.sin(k * Math.PI / 8) * 5, ez = lit.z + (float) Math.cos(k * Math.PI / 8) * 5;
                        if (!g.vox.sight(ex, lit.y + 2.2f, ez, lit.x, lit.y + 1, lit.z) || Math.hypot(ex - cx, ez - cz) < 5) continue;
                        boolean blocked = false;
                        for (var o : g.objects.all()) if (!o.removed && Math.hypot(o.x - (ex + lit.x) / 2, o.z - (ez + lit.z) / 2) < (k < 16 ? 1.5 : 0)) { blocked = true; break; }
                        if (!blocked) { g.reviewCam = new float[]{ex, lit.y + 2.2f, ez, lit.x, lit.y + 1, lit.z}; break; }
                    }
                    t.shot("fire-person"); g.reviewCam = null; }
            }
            System.out.printf("    (fire) %s alight %s; fear %.2f to %.2f, %d ran; %s%n", lit == null ? "nobody" : lit.name, caught, before, after, nerves.ran - ran0, shouts);
            t.need("someone catches fire", caught);
            t.need("people who see it are frightened by it", after >= .35f);
        } finally {
            g.reviewCam = null; g.plannedEdits = true;
            for (int[] b : placed) g.setBlock(b[0], b[1], b[2], b[3]);
            g.plannedEdits = false;
            for (Npc n : crowd) if (n.alive) g.ai.discard(n);
            g.ui.console.core.set("ai_ignore_player", "0");
        }
    }

    /**
     * Everyone, for two minutes of an ordinary afternoon: nobody should be stuck - standing still with somewhere to be,
     * their route failing again and again. Lists anyone who is, with what they were trying to do.
     */
    static void lifeSweep() {
        t.section("Stress: two minutes of everyone's afternoon");
        CityChecksEvents.hour(15);
        java.util.Map<Long, float[]> from = new java.util.HashMap<>();
        java.util.Map<Long, Integer> stuckFrames = new java.util.HashMap<>();
        int sampled = 0;
        for (int i = 0; i < 60 * 120; i++) {
            t.frames(1);
            if (i % 60 != 0) continue;
            for (Npc n : g.npcs) {
                if (!n.alive || !n.loaded || g.law.inCustody(n) || c.recovery.isDowned(n)) continue;
                float[] was = from.put(n.id, new float[]{n.x, n.z});
                if (was == null) continue;
                boolean moved = Math.hypot(n.x - was[0], n.z - was[1]) > 0.3;
                // (someone at their post - arrived at a scene, at a desk - is not stuck, whatever the engine's agent last said:
                // only those trying to get somewhere count)
                String o = n.lastOutcome == null ? "" : n.lastOutcome;
                boolean posted = n.duty != null && n.duty.arrivedAt >= 0 || o.contains("holding nearest");   // (settled on a duty: at their post)
                boolean wants = !posted && (n.hasGoalPos || n.failStreak > 2 || o.startsWith("paused") || o.startsWith("on the way") || o.startsWith("heading"));
                if (!moved && wants && (n.stuck || n.failStreak > 2)) stuckFrames.merge(n.id, 1, Integer::sum);
            }
        }
        sampled = from.size();
        List<String> stuck = new ArrayList<>();
        for (var e : stuckFrames.entrySet()) if (e.getValue() >= 20 && g.actor(e.getKey()) instanceof Npc n)
            stuck.add(String.format("%s (%s, '%s', at %.0f,%.0f, streak %d)", n.name, n.goal, n.lastOutcome, n.x, n.z, n.failStreak));
        for (var e : stuckFrames.entrySet()) if (e.getValue() >= 20 && g.actor(e.getKey()) instanceof Npc n) {
            StringBuilder doors = new StringBuilder();
            for (var d : g.objects.doors()) if (!d.removed && (Math.hypot(d.x - n.gx, d.z - n.gz) < 15 || Math.hypot(d.x - n.x, d.z - n.z) < 4)) doors.append(String.format(" [door %.0f,%.0f %s%s%s]", d.x, d.z, d.locked ? "locked" : "unlocked", d.keeps(n.id) ? " theirs" : "", d.open ? " open" : ""));
            System.out.printf("    (diag) %s stuck at %.1f,%.1f,%.1f wanting %.1f,%.1f,%.1f (goal pos %s, legs %s, pause %.1fs)%s%n", n.name, n.x, n.y, n.z, n.gx, n.goalY, n.gz, n.hasGoalPos, n.legs != null, n.navPauseUntil - g.time, doors);
        }
        System.out.println("    (stress) " + sampled + " people followed; stuck for 20 s or more: " + stuck.size() + (stuck.isEmpty() ? "" : " " + stuck.subList(0, Math.min(12, stuck.size()))));
        t.need("almost nobody is stuck in an ordinary afternoon (" + stuck.size() + " of " + sampled + ")", sampled > 50 && stuck.size() * 100 <= sampled * 2);
    }

    /**
     * Two officers at ease near the player talk about a real open case, saying only what its file holds: a theft with a
     * witness who described the thief's top. What they say must match the file, never the private truth.
     */
    static void shopTalk() {
        t.section("Officers talk shop within earshot");
        CityChecks.daytime();   // (on shift: in the evening they are off home to bed)
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(2, crowd);
        Npc thief = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 2, p[1] + 2, 0);
        t.frames(10);
        for (Npc w : crowd) w.yaw = w.wantYaw = (float) Math.atan2(-(thief.x - w.x), -(thief.z - w.z));   // (looking on)
        t.frames(2);
        g.law.crime(thief, "THEFT", crowd.get(0).id, 60, null, g.state.newRequestId());
        // (the witnesses' report comes in its own time: up to forty seconds for the case to be on file)
        dark.law.Enforcement.Incident in = null;
        for (int i = 0; i < 60 * 40 && (in == null || !in.discovered); i++) { t.frames(1); if (i % 30 == 0) in = c.enforcement.incidents.values().stream().filter(v -> v.truth() == thief.id).findFirst().orElse(null); }
        g.ai.discard(thief);
        // two officers the department has not committed: one placed and given the scene (or any call) is swapped for another
        List<Npc> free = new ArrayList<>();
        for (Npc n : g.npcs) if (c.banter.atEase(n) && c.banter.rested(n)) free.add(n);
        float[] spot = CityChecks005.clearSpot(p[0] - 45, p[1], 4, 4);   // (away from the scene, where the crowd's own trouble goes on)
        g.teleport(g.player, spot[0] + 1, DevCity.FLOOR, spot[1] + 7); t.frames(10);   // (the place loaded first, then the two put in it)
        List<Npc> pair = new ArrayList<>();
        while (pair.size() < 2 && !free.isEmpty()) {
            Npc n = free.remove(0);
            g.teleport(n, spot[0] + pair.size() * 1.6f, DevCity.FLOOR, spot[1]); t.frames(2);
            if (c.banter.atEase(n)) pair.add(n);
        }
        if (pair.size() < 2) { t.need("two officers at ease to talk", false); return; }
        int before = c.banter.conversations;
        for (int i = 0; i < 60 * 12 && c.banter.conversations == before; i++) {
            t.frames(1);
            // (standing together at their spots, as two officers stopped on a corner: the talk is what is checked here)
            for (int k = 0; k < 2; k++) { Npc n = pair.get(k); if (n.duty == null || n.duty.kind != rpg.ai.Duty.Kind.EVENT) { n.duty = null; n.hunt = null; n.fightTarget = 0; g.nudge(n, spot[0] + k * 1.6f, spot[1]); } }
        }
        if (c.banter.conversations == before) for (Npc n : pair) System.out.printf("    (diag) %s: at ease %s, goal %s, speech '%s', %.1f m from the player, rested %s%n", n.name, c.banter.atEase(n), n.goal, n.speech, n.distTo(g.player), c.banter.rested(n));
        String said = c.banter.heard.isEmpty() ? "" : c.banter.heard.get(c.banter.heard.size() - 1);
        System.out.println("    (scenario) overheard: " + said + "; case " + (in == null ? "none" : in.kind + " discovered " + in.discovered));
        t.need("two officers at ease within earshot talk about a case", c.banter.conversations > before);
        t.need("what they say is about a case the department holds", said.contains("Anything on that") || in == null || !in.discovered);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
    }

    /**
     * Hand contact on every body and from many approaches (gamefixes: verify hand contact on more NPC body rigs and
     * approach angles): residents of each build, men and women, open a door from either side, square on and from off to
     * either side, near and at arm's length. The rig records how far the hand fell short of the handle at contact.
     */
    static void handContact() {
        t.section("Hand contact across bodies and approaches");
        // last section's trouble stays in last section. nobody's reaching for a handle while he's being shot at
        c.enforcement.devWanted(0); g.ui.console.core.set("ai_ignore_player", "1");
        try { handContacts(); walkThrough(); } finally { g.ui.console.core.set("ai_ignore_player", "0"); g.reviewCam = null; }
    }
    /**
     * Nobody dropped at the handle and told to grab it: they walk up from the street, or from inside, and the game opens
     * the door however it opens doors. A door that moves with no hand on it is a miss, unless they came through at a run.
     */
    private static void walkThrough() {
        List<rpg.objects.Door> pick = new ArrayList<>(); Set<String> names = new HashSet<>();
        for (int pass = 0; pass < 3; pass++) for (var d : g.objects.doors()) {
            if (d.locked || d.cellDoor || d.removed || d.access != null || d.owner != 0 || !DevCity.inCity(d.x, d.z) || pick.contains(d)) continue;
            boolean store = d.label().startsWith("General Store"), pair = d.cells.length == 2 && !d.fenceGate;
            if (pass == 0 ? !store : pass == 1 ? !pair || pick.size() >= 3 : pair || pick.size() >= 4) continue;
            if (pass == 0 && !pick.isEmpty() || !names.add(d.name) || lane(d, 1) == null || lane(d, -1) == null) continue;
            pick.add(d);
        }
        int walked = 0, bare = 0, opened = 0, stuck = 0, clipped = 0; List<String> bad = new ArrayList<>();
        for (var d : pick) for (int side = 1; side >= -1; side -= 2) for (String how : new String[]{"walk", "run", "rifle", "queue"}) {
            float[] from = lane(d, side), to = lane(d, -side);
            boolean street = !covered(from[0], d.floor, from[1]);
            t.at(d.x + 6, d.floor, d.z + 6, 0);
            if (d.open) d.setOpen(g, false, null, 0);
            for (int w = 0; w < 240 && !d.idle(); w++) t.frames(1);
            List<Npc> who = new ArrayList<>(); int many = how.equals("queue") ? 3 : 1;
            float ux = (from[0] - d.x) / (float) Math.hypot(from[0] - d.x, from[1] - d.z), uz = (from[1] - d.z) / (float) Math.hypot(from[0] - d.x, from[1] - d.z);
            for (int i = 0; i < many; i++) {
                Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, from[0] + ux * i * .9f, from[1] + uz * i * .9f, 0);
                n.look.bodyType = walked % 3; n.fitBody(); n.yaw = n.wantYaw = (float) Math.atan2(ux, uz);
                if (how.equals("rifle")) { kit(n, "assault_rifle"); n.sheathed = false; }
                n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, to[0], to[1], Float.NaN, how.equals("run"), g.time + 30, "through a door"); n.duty.within = .7f; n.nextThink = 0;
                who.add(n); walked++;
            }
            g.reviewCam = new float[]{d.x + ux * 2.3f + uz * 1.7f, d.floor + 1.7f, d.z + uz * 2.3f - ux * 1.7f, d.x, d.floor + 1, d.z};
            String name = "door " + d.name + " " + (street ? "street" : "inside") + " " + how;
            t.drawAll = true; var tr = t.motion.track(name, who.get(0), new MotionQa.Limits().pop(9999).torso(1).clip(.04f));
            double start = g.time; boolean was = d.open, hand = false, went = false; float far = 0; int through = 0;
            for (int i = 0; i < 60 * 14; i++) {
                t.frames(1);
                if (d.open && !was) {
                    Npc by = null; for (Npc n : who) if (n.reachKind == rpg.actor.Actor.Reach.HANDLE && g.time - n.grabAt < .05) by = n;
                    Npc first = by; if (first == null) for (Npc n : who) if (first == null || n.distTo(d.x, d.z) < first.distTo(d.x, d.z)) first = n;
                    opened++; hand = by != null; went = true; far = first.distTo(d.x, d.z);
                    t.frames(7); if (how.equals("walk")) t.shot("door-" + pick.indexOf(d) + "-" + (street ? "street" : "inside"));
                    if (!hand && !how.equals("run")) { bare++; bad.add(name + String.format(": no hand, %.2f m off", far)); }
                }
                was = d.open; through = 0;
                for (Npc n : who) if (d.side(n.x, n.z) == -side && n.distTo(d.x, d.z) > 1) through++;
                if (through == many) break;
            }
            var r = tr.report(); t.drawAll = false;
            if (through < many) { stuck++; bad.add(name + ": " + (many - through) + " never got through, '" + who.get(0).lastOutcome + "'"); }
            if (!r.ok()) { clipped++; bad.add(name + " " + r.faults); }
            System.out.printf("    (door) %s (side %d): %s, opened from %.2f m, %.1f s, %d of %d through%n", name, side, !went ? "never opened" : hand ? "hand on it" : "NO HAND", far, g.time - start, through, many);
            for (Npc n : who) g.ai.discard(n);
        }
        for (String b : bad) System.out.println("    (door) fault: " + b);
        System.out.printf("    (door) %d doors, %d openings, %d with no hand on it, %d stuck, %d through the leaf%n", pick.size(), opened, bare, stuck, clipped);
        t.need("four doors to walk through", pick.size() == 4);
        t.need("nobody walks a door open without touching it (" + bare + " did)", opened >= 24 && bare == 0);
        t.need("everybody gets through (" + stuck + " didn't)", stuck == 0);
        t.need("nobody puts a limb through the door (" + clipped + " did)", clipped == 0);
    }
    /** Three metres out from the middle of the doorway, or as far as there's floor. */
    private static float[] lane(rpg.objects.Door d, int side) {
        float[] f = d.front(d.x, d.z); boolean x = Math.abs(f[0] - d.x) < .01f;   // same x: the doorway runs along x
        for (float r : new float[]{3, 2.5f, 2}) { float px = x ? d.x : d.x + side * r, pz = x ? d.z + side * r : d.z; if (g.vox.navigation.validPoint(px, d.floor, pz, q -> false)) return new float[]{px, pz}; }
        return null;
    }
    private static boolean covered(float x, float y, float z) { for (int k = 2; k < 9; k++) if (g.vox.solid((int) Math.floor(x), (int) y + k, (int) Math.floor(z))) return true; return false; }
    private static void handContacts() {
        rpg.objects.Door door = null;
        // (an ordinary door: no staff rule or owner on it - an earlier section can leave a staff door unlocked)
        for (var d : g.objects.doors()) if (!d.locked && !d.open && !d.fenceGate && !d.cellDoor && !d.removed && d.access == null && d.owner == 0 && DevCity.inCity(d.x, d.z) && !d.label().startsWith("Police")) { door = d; break; }
        if (door == null) { t.need("a door to test on", false); return; }
        // (the leaves are only there where the world is loaded: the player goes to the door, and it is shut again if someone came through)
        t.at(door.x + 4, door.floor, door.z + 4, 0); t.frames(20);
        if (door.open) door.setOpen(g, false, null, 0);
        CityChecks.daytime();
        Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, door.x + 3, door.z + 3, 0);
        t.frames(5);
        var why = new java.util.TreeMap<String, Integer>(); int tried = 0, missed = 0, outOfReach = 0; float worst = 0; List<String> misses = new ArrayList<>();
        for (int body = 0; body < 3; body++) for (int sex = 0; sex < 2; sex++) {
            n.look.bodyType = body; n.look.female = sex == 1; n.fitBody();
            System.out.printf("    (stress) hands: body %d %s from %.0f s, %d tried, %d missed, at %s%n", body, sex == 1 ? "f" : "m", g.time, tried, missed, door.label());
            for (int side = -1; side <= 1; side += 2) for (float lateral : new float[]{-0.35f, 0, 0.35f}) for (float dist : new float[]{0.6f, 0.8f, 1.0f}) {
                g.teleport(n, door.x + 4, door.floor, door.z + 4);   // out of the bloody way, or it never shuts and every go waits it out
                if (door.open) door.setOpen(g, false, null, 0);
                for (int w = 0; w < 240 && !door.idle(); w++) t.frames(1);   // shut and still: a leaf still swinging home is a moving handle
                float[] f = door.front(door.x + side * 3, door.z + side * 3);
                float dx = f[0] - door.x, dz = f[1] - door.z, l = (float) Math.max(0.01, Math.hypot(dx, dz));
                float ux = dx / l, uz = dz / l;   // out from the door, toward this side
                float px = door.x + ux * dist - uz * lateral, pz = door.z + uz * dist + ux * lateral;
                g.teleport(n, px, door.floor, pz);
                n.yaw = n.wantYaw = (float) Math.atan2(-(door.x - px), -(door.z - pz));
                n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CORDON, 0, px, pz, n.yaw, false, g.time + 30, "at a door");
                g.reviewCam = new float[]{px + uz * 2.2f + ux * 1.2f, door.floor + 1.6f, pz - ux * 2.2f + uz * 1.2f, door.x, door.floor + 1, door.z};
                // come to a stop first (a spot in the leaf's way puts them a step back; nobody reaches while still moving)
                float lx = Float.NaN, lz = Float.NaN;
                for (int w = 0; w < 40 && !(Math.abs(n.x - lx) < 0.002f && Math.abs(n.z - lz) < 0.002f); w++) { lx = n.x; lz = n.z; t.frames(1); }
                double asked = g.time;
                String then = String.format("asked %.2f,%.2f (put at %.2f,%.2f), door %.2f,%.2f shut and still %s", n.x, n.z, px, pz, door.x, door.z, door.idle());
                boolean near = door.handleWithin(n, 0.78f), against = door.againstLeaf(n), shoved = Math.hypot(n.x - px, n.z - pz) > .3;
                door.setOpen(g, true, n, g.state.newRequestId());
                boolean reached = n.reachKind == rpg.actor.Actor.Reach.HANDLE && n.grabAt == asked;
                t.frames(40);
                if (!reached && outOfReach == 0) System.out.printf("    (diag) no reach at %s (%.0f,%.0f): leaves %d, at %.2f m from the door (placed %.2f off), handle within %s, loaded %s, alive %s%n",
                        door.label(), door.x, door.z, door.leafCount(), Math.hypot(n.x - door.x, n.z - door.z), Math.hypot(n.x - px, n.z - pz), door.handleWithin(n, 0.78f), n.loaded, n.alive);
                if (!reached) {
                    outOfReach++;
                    why.merge((near && !against ? "SHOULD HAVE" : near ? "stood against the leaf" : "handle too far") + (shoved ? ", shoved off the spot" : "") + " (side " + side + ", " + dist + " m)", 1, Integer::sum);
                    continue;
                }
                tried++;
                if (n.grabMissPx > 3.0f) { missed++; misses.add(String.format("body %d %s side %d lateral %.2f at %.1f m: %.1f px short; %s, handle %.2f off", body, sex == 1 ? "f" : "m", side, lateral, dist, n.grabMissPx, then, Math.hypot(n.grabX - n.x, n.grabZ - n.z))); }
                worst = Math.max(worst, n.grabMissPx);
                if (body == 1 && sex == 0 && side == 1 && lateral > 0 && dist > 0.9f) t.shot("hand-contact-heavy-offset");
            }
        }
        why.forEach((k, v) -> System.out.println("    (stress) no reach " + v + ": " + k));
        g.reviewCam = null;
        if (door.open) door.setOpen(g, false, null, 0);
        System.out.printf("    (stress) %d reached for, %d out of reach (no reach made), %d short of the handle by more than a hand's width, worst %.1f px; %s%n", tried, outOfReach, missed, worst, misses.subList(0, Math.min(8, misses.size())));
        t.need("the hand meets the handle on every body and approach it reaches from (" + (tried - missed) + " of " + tried + ")", tried >= 8 && missed == 0);
        g.ai.discard(n);
    }

    // ------------------------------------------------------------------ contextual takedowns
    /** The player's state for a trial: running, crouched, a gun in hand, or none of them. */
    enum Prep { NONE, RUNNING, CROUCHED, ARMED }
    static void prep(Prep how) {
        var p = g.player;
        p.running = p.sprinting = how == Prep.RUNNING;
        p.crouched = p.sneaking = how == Prep.CROUCHED;
        g.controller.in.sprint = how == Prep.RUNNING; g.controller.in.sneak = how == Prep.CROUCHED;
        if (how == Prep.ARMED) {
            // (a pistol in hand, on the item ledger like any other: what was held before is put away, not lost)
            if (p.main() != dark.item.CityItems.PISTOL) {
                var was = p.eq.get(rpg.item.ItemDef.Slot.MAIN);
                if (was != null) { p.eq.set(rpg.item.ItemDef.Slot.MAIN, null); if (!p.store(was)) g.objects.drop(was, p.x, p.y + 0.05f, p.z); }
                p.eq.set(rpg.item.ItemDef.Slot.MAIN, new rpg.item.ItemStack(dark.item.CityItems.PISTOL, 1)); g.state.mint(dark.item.CityItems.PISTOL, 1);
            }
            p.sheathed = false; p.sheatheAt = g.time - 10;
        } else if (p.main() != null && dark.item.CityItems.firearm(p.main())) c.loadout.holsterHand();
    }
    /** Puts the player at (x, z) facing yaw, and the officer 1.2 m off them at the given angle. */
    static void pose(float x, float z, float yaw, dark.law.Arrests.Angle from, Npc o) {
        g.teleport(g.player, x, DevCity.FLOOR, z); g.player.yaw = yaw; g.controller.snapTo(yaw);
        float fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw), rx = (float) Math.cos(yaw), rz = (float) -Math.sin(yaw);
        float ox = switch (from) { case FRONT -> x + fx * 1.2f; case BACK -> x - fx * 1.2f; case RIGHT -> x + rx * 1.2f; case LEFT -> x - rx * 1.2f; };
        float oz = switch (from) { case FRONT -> z + fz * 1.2f; case BACK -> z - fz * 1.2f; case RIGHT -> z + rz * 1.2f; case LEFT -> z - rz * 1.2f; };
        g.teleport(o, ox, DevCity.FLOOR, oz);
        o.yaw = o.wantYaw = (float) Math.atan2(-(x - ox), -(z - oz));
    }
    /**
     * A spot in town where the context calls for the wanted hold: around each building's walls and the open streets,
     * tried at sixteen headings; null if the town has none.
     */
    static float[] spotFor(dark.law.Arrests.Takedown want, boolean surrender, dark.law.Arrests.Angle from, Npc o) {
        List<float[]> anchors = new ArrayList<>();
        for (var pl : DevCity.PLACES) {
            if (!DevCity.inCity(pl.cx(), pl.cz())) continue;
            anchors.add(new float[]{pl.cx(), pl.cz()});
            anchors.add(new float[]{pl.x0 + 1.5f, pl.cz()}); anchors.add(new float[]{pl.x1 - 0.5f, pl.cz()});
            anchors.add(new float[]{pl.cx(), pl.z0 + 1.5f}); anchors.add(new float[]{pl.cx(), pl.z1 - 0.5f});
            anchors.add(new float[]{pl.x1 + 1.7f, pl.cz() + 3}); anchors.add(new float[]{pl.x0 - 0.7f, pl.cz() - 3});
            anchors.add(new float[]{pl.cx() + 2, pl.z1 + 1.7f}); anchors.add(new float[]{pl.cx() - 2, pl.z0 - 0.7f});
            if (anchors.size() > 160) break;
        }
        for (float[] a : anchors) for (int k = 0; k < 16; k += 2) {
            float x = a[0], z = a[1], yaw = (float) (k * Math.PI / 8);
            if (!g.vox.navigation.validPoint(x, DevCity.FLOOR, z, d -> false)) continue;
            pose(x, z, yaw, from, o);
            if (c.arrests.choose(g.player, o, surrender, false).kind == want) return new float[]{x, z, yaw};
        }
        return null;
    }
    /**
     * Contextual takedowns (gamefixes: the arrest mechanic, contextual animations): each kind of hold found where the
     * place calls for it, played through with no resistance to the booking, and checked as staged - pinned to the wall
     * or counter, laid flat and rolled onto the front from whatever angle, turned away from the officer, or left as they
     * stood for the calm default - with the officer (and helpers) in place and a shot of each.
     */
    static void takedowns() {
        t.section("Arrest: contextual takedowns from every angle");
        CityChecks.daytime();
        java.util.Set<dark.law.Arrests.Takedown> staged = java.util.EnumSet.noneOf(dark.law.Arrests.Takedown.class), found = java.util.EnumSet.noneOf(dark.law.Arrests.Takedown.class);
        List<String> bad = new ArrayList<>();
        boolean rolled = true, angles = true, clean = true;
        String holdOnly = System.getenv("TAKEDOWN_ONLY");
        for (Trial tr : TRIALS) {
            if (holdOnly != null && !holdOnly.contains(tr.kind.name())) continue;
            List<Npc> helpers = new ArrayList<>();
            Npc o = stageTrial(tr, helpers);
            if (o == null) { bad.add(tr.kind + " from " + tr.from + ": no such place in town"); continue; }
            found.add(tr.kind);
            float yaw0 = g.player.yaw;
            // a runner is really running: a few strides under their own power before the officer closes
            if (tr.prep == Prep.RUNNING) {
                g.teleport(o, g.player.x + 12, DevCity.FLOOR, g.player.z + 12);   // or he starts without us
                for (int i = 0; i < 25; i++) { g.controller.in.forward = 1; g.controller.in.sprint = true; t.frames(1); }
                pose(g.player.x, g.player.z, g.player.yaw, tr.from, o);
                g.controller.in.forward = 1; g.controller.in.sprint = true;
            }
            c.arrests.player(o, tr.surrender);
            dark.law.Arrests.Staging st = null;
            boolean down = false, shot = false, fallShot = false; float twistStart = 0, twistAtWindow = 9, yawAtWindow = 0, offPin = 0, officerOff = 0, fall0 = 0;
            int landings0 = c.arrests.landings; float sx0 = 0, sz0 = 0, carried = -9;
            for (int i = 0; i < 60 * 25 && c.arrests.busy(); i++) {
                if (c.arrests.phase == dark.law.Arrests.Phase.GRAPPLE && st == null) { st = c.arrests.staging; twistStart = st.twist0; fall0 = st.fallYaw; sx0 = g.player.x; sz0 = g.player.z; prep(Prep.NONE); g.controller.in.forward = 0; }
                if (st != null && st.physical && !fallShot && g.time - st.fellAt > 0.28) {
                    fallShot = true; g.reviewCam = viewOf(g.player, 3.6f, 1.6f);
                    t.shot("takedown-" + tr.kind.name().toLowerCase() + "-" + tr.from.name().toLowerCase() + "-fall"); g.reviewCam = null;
                }
                if (st != null && st.proneFromSydney && carried == -9) carried = (g.player.x - sx0) * (float) -Math.sin(fall0) + (g.player.z - sz0) * (float) -Math.cos(fall0);
                if (c.arrests.phase == dark.law.Arrests.Phase.RESIST && twistAtWindow == 9) {
                    twistAtWindow = g.player.proneTwist; yawAtWindow = g.player.yaw; down = g.player.proneTilt > 0.95f;
                    offPin = st == null ? 9 : (float) Math.hypot(g.player.x - st.x, g.player.z - st.z);
                    officerOff = o.distTo(g.player);
                }
                if (!shot && c.arrests.phase == dark.law.Arrests.Phase.RESIST && g.time - c.arrests.phaseAt > 1.0) {
                    shot = true;
                    g.reviewCam = viewOf(g.player, 3.4f, 1.9f);
                    t.shot("takedown-" + tr.kind.name().toLowerCase() + "-" + tr.from.name().toLowerCase()); g.reviewCam = null;
                    // (review) the same moment from the side and from behind: the arms behind the back read only from there
                    if (holdOnly != null) for (float[] v : new float[][]{{(float) Math.PI / 2, 0}, {(float) Math.PI, 1}}) {
                        float sy = g.player.yaw + v[0];
                        g.reviewCam = new float[]{g.player.x - (float) Math.sin(sy) * 3.0f, g.player.y + 1.6f, g.player.z - (float) Math.cos(sy) * 3.0f, g.player.x, g.player.y + 1.0f, g.player.z};
                        t.shot("takedown-" + tr.kind.name().toLowerCase() + (v[1] == 0 ? "-side" : "-rear")); g.reviewCam = null;
                    }
                }
                t.frames(1);
            }
            String out = c.law.state == dark.law.CityLaw.State.INCARCERATED ? "booked" : c.arrests.lastEnd;
            if (st != null) staged.add(st.kind);
            boolean ok = st != null && st.kind == tr.kind && st.angle == tr.from;
            String pose = "";
            if (st != null) {
                if (st.kind.lying()) {
                    float off = Math.abs(dark.law.Arrests.wrapAngle(st.fallYaw - fall0));
                    pose = String.format("down %s, landed by Sydney %s, carried %.2f m along the drive, lay %.2f off it, twist -> %.2f", down, st.proneFromSydney, carried, off, twistAtWindow);
                    if (!down || Math.abs(twistAtWindow) > 0.05f) rolled = false;
                    // driven away from the officer: Sydney carries the body that way (how it twists as it lands is its own)
                    if (!st.proneFromSydney || carried < 0.15f) angles = false;
                } else if (st.kind == dark.law.Arrests.Takedown.WALL || st.kind == dark.law.Arrests.Takedown.BENT_OVER) {
                    pose = String.format("%.2f m off the pin, facing off by %.2f", offPin, Math.abs(dark.law.Arrests.wrapAngle(yawAtWindow - st.yaw)));
                    if (offPin > 0.3f) ok = false;
                } else if (st.kind == dark.law.Arrests.Takedown.CALM) {
                    pose = String.format("turned %.2f", Math.abs(dark.law.Arrests.wrapAngle(yawAtWindow - yaw0)));
                    if (Math.abs(dark.law.Arrests.wrapAngle(yawAtWindow - yaw0)) > 0.2f) ok = false;
                } else {
                    pose = String.format("facing off by %.2f", Math.abs(dark.law.Arrests.wrapAngle(yawAtWindow - st.yaw)));
                    if (Math.abs(dark.law.Arrests.wrapAngle(yawAtWindow - st.yaw)) > 0.35f) ok = false;
                }
                if (officerOff > 1.1f) ok = false;
            }
            boolean left = g.player.restraint != 0 || g.player.proneTilt > 0 && !out.equals("booked") || c.klasp.qte.active();
            if (!out.equals("booked") || left) clean = false;
            if (c.law.state == dark.law.CityLaw.State.INCARCERATED) c.law.release();
            g.player.proneTilt = 0; g.player.restraintStyle = 0;
            c.enforcement.devWanted(0);
            System.out.printf("    (takedown) %s from %s, %s: staged %s, %s, officer %.2f m, %s%n", tr.kind, tr.from, tr.prep, st, pose, officerOff, out);
            if (!ok) bad.add(tr.kind + " from " + tr.from + " staged as " + st + " (" + pose + ")");
            for (Npc n : helpers) n.duty = null;
            prep(Prep.NONE);
            if (o.alive) { o.duty = null; g.ai.calm(o); }
            t.frames(20);
        }
        System.out.println("    (takedown) issues: " + bad);
        t.need("every one of the eleven holds is found where the place calls for it (" + found.size() + "/11)", found.size() == 11);
        t.need("each is staged as chosen, from the angle the officer came in at, the body put where the hold puts it", bad.isEmpty());
        t.need("every fall to the ground is a physical one (Sydney), carried the way the officer drove it", angles);
        t.need("a suspect taken to the ground is rolled onto the front before the cuffs", rolled);
        t.need("every hold ends in the booking with the body back on its feet and the controls returned", clean);
    }


    /**
     * Breaking out of every hold (gamefixes: the resist mechanic, stress-tested). Each contextual takedown the player can
     * fight is mashed out of at a frantic rate. Graded after each: free, standing, in open space (not left inside a wall
     * or a counter), every control back (they walk off under their own power), the officer thrown off and back on their
     * feet, a star more. Then ten arrests back to back, half fought off and half not, leave nothing behind; and a save made
     * mid-struggle loads to a player who is either free or in the booking, never held with no officer.
     */
    static void resistBreakouts() {
        t.section("Arrest stress: breaking out of every hold");
        CityChecks.daytime();
        List<String> bad = new ArrayList<>(), held = new ArrayList<>();
        int tried = 0, broke = 0;
        for (Trial tr : TRIALS) {
            if (tr.surrender) continue;   // nobody fights a hold they gave themselves up to
            List<Npc> helpers = new ArrayList<>();
            Npc o = stageTrial(tr, helpers);
            if (o == null) continue;
            int stars0 = c.enforcement.stars(), free0 = c.arrests.brokeFree;
            if (tr.prep == Prep.RUNNING) { g.controller.in.forward = 1; g.controller.in.sprint = true; }
            c.arrests.player(o, false);
            double next = 0; boolean window = false;
            for (int i = 0; i < 60 * 25 && c.arrests.busy() && c.arrests.brokeFree == free0; i++) {
                if (c.arrests.phase == dark.law.Arrests.Phase.GRAPPLE) { prep(Prep.NONE); g.controller.in.forward = 0; }
                if (c.arrests.phase == dark.law.Arrests.Phase.RESIST) { window = true; if (g.time >= next) { c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); next = g.time + 1 / 12.0; } }
                t.frames(1);
            }
            tried++;
            String name = tr.kind + " from " + tr.from;
            if (c.arrests.brokeFree == free0) {
                // a hold with officers piled on may be too much even for a frantic mash: it must still end cleanly
                for (int i = 0; i < 60 * 25 && c.arrests.busy(); i++) t.frames(1);
                held.add(name + (window ? "" : " (no window)") + ": " + (c.law.state == dark.law.CityLaw.State.INCARCERATED ? "booked" : c.arrests.lastEnd));
                if (c.law.state == dark.law.CityLaw.State.INCARCERATED) c.law.release();
            } else {
                broke++;
                // the shove plays out, then: on their feet, in the open, their own again
                for (int i = 0; i < 60 * 2 && c.arrests.busy(); i++) t.frames(1);
                t.frames(30);
                var p = g.player;
                int fx = (int) Math.floor(p.x), fy = (int) Math.floor(p.y), fz = (int) Math.floor(p.z);
                boolean standing = p.proneTilt < 0.05f && p.restraint == 0 && p.cs.heldT <= 0.01f && !c.klasp.qte.active() && !c.arrests.busy();
                boolean open = !g.vox.solid(fx, fy, fz) && !g.vox.solid(fx, fy + 1, fz);
                // The arrest camera can finish facing a wall or the fallen officer. Test the
                // movement key along a clear exit without moving the player or any bystander.
                float exit = g.controller.camYaw, best = -1;
                for (int k = 0; k < 16; k++) {
                    float heading = g.controller.camYaw + k * (float) Math.PI / 8;
                    float clearance = 2;
                    for (float step = 0.3f; step <= 1.6f; step += 0.3f) {
                        float x = p.x - step * (float) Math.sin(heading), z = p.z - step * (float) Math.cos(heading);
                        if (!g.vox.navigation.validPoint(x, p.y, z, door -> false)) { clearance = -1; break; }
                        for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-1, 1}) {
                            int bx = (int) Math.floor(x + dx * p.radius), bz = (int) Math.floor(z + dz * p.radius);
                            if (g.vox.solid(bx, fy, bz) || g.vox.solid(bx, fy + 1, bz)) clearance = -1;
                        }
                        for (Npc n : g.npcs) if (n.loaded && n.alive) clearance = Math.min(clearance, n.distTo(x, z));
                    }
                    if (clearance >= 0 && tr.kind == dark.law.Arrests.Takedown.WALL)
                        clearance -= 0.35f * (float) Math.cos(heading - p.yaw);
                    if (clearance > best) { best = clearance; exit = heading; }
                }
                g.controller.camYaw = exit;
                float x0 = p.x, z0 = p.z;
                for (int i = 0; i < 40; i++) { g.controller.in.forward = 1; t.frames(1); }
                g.controller.in.forward = 0;
                float walked = (float) Math.hypot(p.x - x0, p.z - z0);
                if (walked <= 0.6f) {
                    System.out.printf("    [walk] %s (%.2f, %.2f) -> (%.2f, %.2f, %.2f) exit %.2f camera %.2f yaw %.2f cover %s grounded %s%n",
                            name, x0, z0, p.x, p.y, p.z, exit, g.controller.camYaw, p.yaw, c.cover.active(), p.grounded);
                    t.shot("breakout-stalled-" + tr.kind);
                }
                boolean up = false;
                for (int i = 0; i < 60 * 6 && !up; i++) { up = !o.alive || o.ragdoll == 0 && o.cs.staggered <= 0; t.frames(1); }
                int stars1 = c.enforcement.stars();
                String why = (standing ? "" : " not standing free (tilt " + p.proneTilt + ", restraint " + p.restraint + ")") + (open ? "" : " left inside a block")
                        + (walked > 0.6f ? "" : String.format(" walked only %.2f m (clearance %.2f, stagger %.2f, pinned %s, reacting %s, next hold %s)", walked, best, p.cs.staggered, p.pinnedUntil > g.time, p.reacting, c.arrests.phase)) + (up ? "" : " officer still down") + (stars1 == Math.min(6, stars0 + 1) ? "" : " stars " + stars0 + " -> " + stars1);
                if (!why.isEmpty()) bad.add(name + ":" + why);
                if (c.arrests.busy()) c.arrests.reset();
            }
            c.enforcement.devWanted(0);
            for (Npc n : helpers) n.duty = null;
            prep(Prep.NONE); g.controller.in.forward = 0; g.controller.in.sprint = false;
            if (o.alive) { o.duty = null; g.ai.calm(o); o.cs.staggered = 0; }
            g.player.proneTilt = 0; g.player.restraintStyle = 0;
            t.frames(20);
        }
        System.out.printf("    (stress) %d holds fought, %d broken out of; held: %s; issues: %s%n", tried, broke, held, bad);
        t.need("most holds can be fought off with a frantic mash (" + broke + " of " + tried + ")", tried >= 8 && broke >= tried - 2);
        t.need("every breakout leaves the player free on their feet in the open, walking, the officer back up and a star more", bad.isEmpty());
        // ten in a row: nothing left over from one to the next
        List<String> outs = new ArrayList<>();
        for (int k = 0; k < 10; k++) outs.add(arrestOnce(k % 2 == 0 ? 12 : 0, 0, null, null));
        System.out.println("    (stress) ten in a row: " + outs);
        boolean alternating = true;
        for (int k = 0; k < outs.size(); k++) if (!outs.get(k).equals(k % 2 == 0 ? "broke free" : "booked")) alternating = false;
        t.need("ten arrests back to back, fought and not, each ends as it should with nothing left behind", alternating);
        // saved mid-struggle, then loaded: never a player held by nobody
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]);
        c.enforcement.devWanted(2);
        Npc o = officerNear(spot[0] + 2, spot[1] + 2);
        c.arrests.player(o, false);
        for (int i = 0; i < 60 * 15 && c.arrests.phase != dark.law.Arrests.Phase.RESIST && c.arrests.busy(); i++) t.frames(1);
        boolean inWindow = c.arrests.phase == dark.law.Arrests.Phase.RESIST;
        new rpg.SaveSystem(g).save(rpg.SaveSystem.slot("city-resist"));
        new rpg.SaveSystem(g).load(rpg.SaveSystem.slot("city-resist"));
        for (int i = 0; i < 60 * 25 && c.arrests.busy(); i++) t.frames(1);
        var p = g.player;
        boolean booked = c.law.state == dark.law.CityLaw.State.INCARCERATED;
        boolean sane = !c.arrests.busy() && !c.klasp.qte.active() && (booked || p.restraint == 0 && p.proneTilt < 0.05f);
        System.out.printf("    (stress) saved in the window %s; after the load: %s, restraint %d, tilt %.2f, qte %s%n", inWindow, booked ? "booked" : "free", p.restraint, p.proneTilt, c.klasp.qte.active());
        t.need("a save made mid-struggle loads to a player free or booked, never held by nobody", inWindow && sane);
        if (booked) c.law.release();
        c.enforcement.devWanted(0);
        if (o.alive) { o.duty = null; g.ai.calm(o); }
        t.frames(10);
    }

    /**
     * Two SWAT teams hit a Family compound at once, from opposite sides. The compound is plain blocks: a walled yard with
     * a gate each side and crates for cover, a two-room house in the middle with a locked door at each end and an
     * unlocked one between the rooms. Nothing tells anyone where the doors are: each team has to find its way, work out
     * that a locked door is all that's stopping it, stack on it, breach it together and fight room to room. Graded on
     * the stacks, the breaches, getting inside, the talk, the gore, nobody stuck, no friendly fire, and how it ends.
     */
    static void swatRaid() {
        t.section("Stress: two SWAT teams raid a Family compound at once");
        g.ui.console.core.set("ai_ignore_player", "1");
        CityChecksEvents.bind();
        c.loadout.holsterHand(); c.klasp.aimHeld = false;
        CityChecksEvents.hour(13);
        final int F = DevCity.FLOOR, W = 32, D = 24;
        // room for the walls and a team outside either gate, and no more
        int[] lot = openLot(W + 14, D + 2);
        System.out.printf("    (raid) lot at %d,%d with %d columns in the way%n", lot[0], lot[1], lot[2]);
        t.need("there's open ground for a compound (" + lot[2] + " columns in the way at " + lot[0] + "," + lot[1] + ")", lot[2] <= 60);
        if (lot[2] > 60) return;
        final int x0 = lot[0] + 7, z0 = lot[1] + 1;
        // stood off to one side: the ground only loads round the player, and a raid on bare sky makes a poor picture
        float[] watch = CityChecks005.clearSpot(x0 + W / 2f, z0 + D + 22, 1, 1);
        g.teleport(g.player, watch[0], F, watch[1]);
        t.frames(60);
        List<int[]> placed = new ArrayList<>();
        java.util.function.BiConsumer<int[], Integer> put = (p, b) -> { if (g.vox.block(p[0], p[1], p[2]) != b) { placed.add(new int[]{p[0], p[1], p[2], g.vox.block(p[0], p[1], p[2])}); g.setBlock(p[0], p[1], p[2], b); } };
        g.plannedEdits = true;
        // the odd lamp or bush comes down for the raid and goes back up after it
        for (int x = lot[0]; x < lot[0] + W + 14; x++) for (int z = lot[1]; z < lot[1] + D + 2; z++) for (int y = F; y < F + 12; y++) put.accept(new int[]{x, y, z}, Blocks.AIR);
        final int cleared = placed.size();
        // the yard wall, three high, a two-wide gate in the middle of each short side
        for (int x = x0; x < x0 + W; x++) for (int z = z0; z < z0 + D; z++) {
            boolean edge = x == x0 || x == x0 + W - 1 || z == z0 || z == z0 + D - 1;
            boolean gate = (x == x0 || x == x0 + W - 1) && (z == z0 + D / 2 - 1 || z == z0 + D / 2);
            if (edge && !gate) for (int y = F; y < F + 3; y++) put.accept(new int[]{x, y, z}, Blocks.BRICK);
        }
        // the house: 14 by 10, four high, roofed, split into two rooms
        final int hx0 = x0 + 9, hx1 = x0 + 22, hz0 = z0 + 7, hz1 = z0 + 16, split = x0 + 15, dz = z0 + 11;
        for (int x = hx0; x <= hx1; x++) for (int z = hz0; z <= hz1; z++) {
            boolean wall = x == hx0 || x == hx1 || z == hz0 || z == hz1 || x == split;
            if (wall) for (int y = F; y < F + 4; y++) put.accept(new int[]{x, y, z}, Blocks.BRICK);
            put.accept(new int[]{x, F + 4, z}, Blocks.ROOF);
        }
        // crates in the yard: waist-high cover either side of each approach
        int[][] crates = {{x0 + 4, z0 + 7}, {x0 + 4, z0 + 16}, {x0 + 6, z0 + 11}, {x0 + 27, z0 + 7}, {x0 + 27, z0 + 16}, {x0 + 25, z0 + 13}, {x0 + 12, z0 + 3}, {x0 + 19, z0 + 20}};
        for (int[] cr : crates) for (int i = 0; i < 2; i++) put.accept(new int[]{cr[0], F, cr[1] + i}, Blocks.CRATE);
        // the doorways: two cells of air under a lintel, then the doors themselves
        List<rpg.objects.Door> doors = new ArrayList<>();
        int[][] doorX = {{hx0, 1}, {hx1, 1}, {split, 0}};
        String[] names = {"Compound west door", "Compound east door", "Compound inner door"};
        for (int k = 0; k < 3; k++) {
            int dx = doorX[k][0];
            int[][] cells = {{dx, dz}, {dx, dz + 1}};
            for (int[] cl : cells) { put.accept(new int[]{cl[0], F, cl[1]}, Blocks.AIR); put.accept(new int[]{cl[0], F + 1, cl[1]}, Blocks.AIR); }
            var door = new rpg.objects.Door(g.state.newEntityId(), names[k], cells, doorX[k][1] == 1, null, 40, 0, F);
            g.objects.add(door); door.spawn(g);
            doors.add(door);
        }
        g.objects.registerDoors();
        g.plannedEdits = false;
        t.frames(20);
        t.need("the compound stands: " + (placed.size() - cleared) + " blocks, both outer doors locked, the inner one open to whoever's inside", placed.size() - cleared > 400 && doors.get(0).locked && doors.get(1).locked && !doors.get(2).locked);
        // the Family inside, three to a room; two teams of four outside the gates
        String[] famGuns = {"smg", "assault_rifle", "pump_shotgun", "magnum_revolver", "compact_pistol", "pistol"};
        List<Npc> family = new ArrayList<>(), west = new ArrayList<>(), east = new ArrayList<>(), swat = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            float fx = i < 3 ? hx0 + 2.5f + (i % 3) * 1.5f : split + 2.5f + (i % 3) * 2f, fz = hz0 + 2.5f + (i % 3) * 2.2f;
            Npc f = dark.ai.People.make(g, dark.ai.People.Kind.MAFIA, fx, fz, 0);
            kit(f, famGuns[i]); f.duty = null; f.hostileToPlayer = false;
            family.add(f);
        }
        for (int i = 0; i < 4; i++) {
            Npc a = dark.ai.People.make(g, dark.ai.People.Kind.SWAT, x0 - 5, z0 + D / 2 - 2 + i * 1.4f, 0);
            Npc b = dark.ai.People.make(g, dark.ai.People.Kind.SWAT, x0 + W + 4, z0 + D / 2 - 2 + i * 1.4f, 0);
            a.duty = null; a.hunt = null; b.duty = null; b.hunt = null;
            west.add(a); east.add(b);
        }
        kit(west.get(0), "pump_shotgun"); kit(east.get(0), "pump_shotgun");
        swat.addAll(west); swat.addAll(east);
        t.frames(10);
        // they're a known armed crew: shots were fired at officers before the warrant was served
        for (Npc f : family) c.policeArms.fired(f);
        for (int i = 0; i < 4; i++) {
            Npc fw = family.get(i % 3), fe = family.get(3 + i % 3);
            for (Npc[] pair : new Npc[][]{{west.get(i), fw}, {east.get(i), fe}}) {
                Npc s = pair[0], f = pair[1];
                g.ai.provoked(s, f); s.provokedUntil = g.time + 600; s.cs.lastAttacker = f.id; s.cs.lastHurt = g.time; c.policeArms.ready(s, f);
            }
        }
        for (Npc f : family) {
            Npc near = null; for (Npc s : swat) if (near == null || f.distTo(s) < f.distTo(near)) near = s;
            g.ai.provoked(f, near); f.provokedUntil = g.time + 600; f.cs.lastAttacker = near.id; f.cs.lastHurt = g.time; c.policeArms.ready(f, near);
        }
        int hits0 = c.firearms.hitLog.size(), blood0 = (int) g.gore.evidence.stream().filter(e -> e.kind == rpg.combat.Gore.Kind.BLOOD).count();
        int breaches0 = c.breaches.breaches, calls0 = c.breaches.calls.size();
        Set<Long> swatIds = new HashSet<>(), famIds = new HashSet<>();
        for (Npc n : swat) swatIds.add(n.id); for (Npc n : family) famIds.add(n.id);
        Set<Long> inside = new HashSet<>();
        Map<Long, Integer> stuckFrames = new HashMap<>();
        Map<Long, String> lastLine = new HashMap<>();
        Set<String> heard = new java.util.LinkedHashSet<>();
        int maxStackW = 0, maxStackE = 0;
        double start = g.time, over = -1;
        boolean stackShot = false, breachShot = false, insideShot = false;
        g.reviewCam = new float[]{x0 + W / 2f, F + 26, z0 + D + 14, x0 + W / 2f, F, z0 + D / 2f};
        for (int i = 0; i < 60 * 240; i++) {
            t.frames(1);
            double el = g.time - start;
            for (Npc s : swat) {
                if (down(s)) continue;
                if (s.x > hx0 && s.x < hx1 && s.z > hz0 && s.z < hz1) inside.add(s.id);
                if (s.stuck) stuckFrames.merge(s.id, 1, Integer::sum);
                if (s.speech != null && !s.speech.equals(lastLine.get(s.id))) { lastLine.put(s.id, s.speech); heard.add(s.speech); }
            }
            for (Npc f : family) if (!down(f) && f.speech != null && !f.speech.equals(lastLine.get(f.id))) { lastLine.put(f.id, f.speech); heard.add(f.speech); }
            for (var b : new ArrayList<>(c.breaches.byDoor.values())) {
                if (b.door == doors.get(0)) maxStackW = Math.max(maxStackW, b.stacked.size());
                if (b.door == doors.get(1)) maxStackE = Math.max(maxStackE, b.stacked.size());
                if (!stackShot && !b.open && b.stacked.size() >= 2) {
                    stackShot = true;
                    float ox = b.door.x - (b.door == doors.get(0) ? 6 : -6);
                    g.reviewCam = new float[]{ox, F + 3.2f, b.door.z + 5, b.door.x, F + 1, b.door.z};
                    t.frames(1); t.shot("raid-stack");
                    g.reviewCam = new float[]{x0 + W / 2f, F + 26, z0 + D + 14, x0 + W / 2f, F, z0 + D / 2f};
                }
                if (!breachShot && b.open && g.time - b.openedAt < 0.4) {
                    breachShot = true;
                    float ox = b.door.x - (b.door == doors.get(0) ? 5 : -5);
                    g.reviewCam = new float[]{ox, F + 2.6f, b.door.z + 4, b.door.x, F + 1, b.door.z};
                    t.frames(1); t.shot("raid-breach");
                    g.reviewCam = new float[]{x0 + W / 2f, F + 26, z0 + D + 14, x0 + W / 2f, F, z0 + D / 2f};
                }
            }
            if (el > 8 && el < 8.02) t.shot("raid-overview");
            // the timeline: what everybody is doing every five seconds - the approach, the stack, the breach, the rooms
            if (i % 300 == 0) {
                StringBuilder sb = new StringBuilder(String.format("      [raid t%3.0f]", el));
                for (Npc n : swat) if (!down(n)) sb.append(String.format(" S:%s(%s)", n.name.split(" ")[0], n.lastOutcome == null ? "" : n.lastOutcome.length() > 34 ? n.lastOutcome.substring(0, 34) : n.lastOutcome));
                for (Npc n : family) if (!down(n)) sb.append(String.format(" F:%s(%s)", n.name.split(" ")[0], n.lastOutcome == null ? "" : n.lastOutcome.length() > 34 ? n.lastOutcome.substring(0, 34) : n.lastOutcome));
                System.out.println(sb);
                for (Npc n : swat) if (!down(n) && el < 60) {
                    float[] last = c.apprehension.lastPlace(n);
                    rpg.actor.Actor q = n.hunt == null ? g.actor(n.fightTarget) : g.actor(n.hunt.target);
                    System.out.printf("        %s at %.0f,%.0f %s duty %s, thinks %s, after %s; blocked by %s%n", n.name, n.x - x0, n.z - z0, n.goal, n.duty == null ? "-" : n.duty.kind, last == null ? "-" : String.format("%.0f,%.0f", last[0] - x0, last[1] - z0),
                            q == null ? "-" : String.format("%s %.0f,%.0f", q.name, q.x - x0, q.z - z0), c.breaches.inTheWay(n));
                    if (last != null && el < 21) System.out.println("          " + c.breaches.why(n, last[0], n.y, last[1]));
                }
            }
            if (!insideShot && !inside.isEmpty() && family.stream().anyMatch(f -> !down(f))) {
                // looking in through the breached doorway the first team took
                rpg.objects.Door in = doors.get(0).open ? doors.get(0) : doors.get(1);
                float dir = in == doors.get(0) ? 1 : -1;
                if (in.open) {
                    insideShot = true;
                    g.reviewCam = new float[]{in.x - dir * 2.5f, F + 1.9f, in.z + 0.5f, in.x + dir * 6, F + 1, in.z};
                    t.frames(1); t.shot("raid-inside");
                    g.reviewCam = new float[]{x0 + W / 2f, F + 26, z0 + D + 14, x0 + W / 2f, F, z0 + D / 2f};
                }
            }
            if (family.stream().allMatch(CityChecksStress::down) || swat.stream().allMatch(CityChecksStress::down)) { over = g.time; break; }
        }
        t.frames(30);
        g.reviewCam = new float[]{x0 + W / 2f, F + 18, z0 + D + 6, x0 + W / 2f, F, z0 + D / 2f};
        t.frames(1); t.shot("raid-aftermath");
        g.reviewCam = null;
        int friendly = 0, strays = 0, across = 0;
        for (int i = hits0; i < c.firearms.hitLog.size(); i++) {
            long[] h = c.firearms.hitLog.get(i);
            boolean sS = swatIds.contains(h[0]), sF = famIds.contains(h[0]);
            if (!sS && !sF) continue;
            boolean vS = swatIds.contains(h[1]) || g.actor(h[1]) instanceof Npc v && (v.watch() || v.soldier), vF = famIds.contains(h[1]) || c.roles.role(h[1]) == dark.role.Roles.Role.MAFIA;   // patrol turns up to a raid too
            if (sS && vS || sF && vF) { friendly++; System.out.printf("    (diag) friendly fire: %s hit %s at %.1f m, t %.1f, after %s, threat %d, hostile %d%n", g.nameOf(h[0]), g.nameOf(h[1]), h[4] / 100f, h[3] / 1000f, h[2] == 0 ? "nobody" : g.nameOf(h[2]), h[5], h[6]); }
            else if (sS && vF || sF && vS) across++; else { strays++; System.out.printf("    (diag) stray: %s hit %s%n", g.nameOf(h[0]), g.nameOf(h[1])); }
        }
        int blood = (int) g.gore.evidence.stream().filter(e -> e.kind == rpg.combat.Gore.Kind.BLOOD && e.x >= x0 - 4 && e.x <= x0 + W + 4 && e.z >= z0 - 4 && e.z <= z0 + D + 4).count();
        int stuckLong = 0; for (var e : stuckFrames.entrySet()) if (e.getValue() > 60 * 6) { stuckLong++; System.out.printf("    (diag) stuck %.1fs: %s%n", e.getValue() / 60.0, g.nameOf(e.getKey())); }
        long famDown = family.stream().filter(CityChecksStress::down).count(), swatDown = swat.stream().filter(CityChecksStress::down).count();
        System.out.printf("    (raid) %s in %.0f s: Family down %d/6, SWAT down %d/8; breaches %d, stacks W%d E%d, inside %d; hits across %d, friendly %d, strays %d; blood %d (was %d)%n",
                over < 0 ? "unresolved" : famDown == 6 ? "compound taken" : "SWAT repelled", (over < 0 ? g.time : over) - start, famDown, swatDown, c.breaches.breaches - breaches0, maxStackW, maxStackE, inside.size(), across, friendly, strays, blood, blood0);
        System.out.println("    (raid) breach calls " + c.breaches.calls.subList(calls0, c.breaches.calls.size()));
        System.out.println("    (raid) heard " + heard);
        for (Npc n : swat) System.out.printf("      swat %-18s %-14s %s, '%s'%n", n.name, gunName(n), down(n) ? "down" : "up", n.lastOutcome);
        for (Npc n : family) System.out.printf("      fam  %-18s %-14s %s, '%s'%n", n.name, gunName(n), down(n) ? "down" : "up", n.lastOutcome);
        t.need("each team stacks on its own door, two or more on it before it goes (west " + maxStackW + ", east " + maxStackE + ")", maxStackW >= 2 && maxStackE >= 2);
        t.need("both locked doors are breached by the teams themselves (" + (c.breaches.breaches - breaches0) + ")", c.breaches.breaches - breaches0 >= 2 && !doors.get(0).locked && !doors.get(1).locked);
        t.need("the teams get into the house (" + inside.size() + " of 8 inside)", inside.size() >= 4);
        t.need("the compound is taken inside four minutes (" + famDown + "/6 Family down, " + swatDown + " SWAT down)", over >= 0 && famDown == 6);
        t.need("nobody on either side shoots their own (" + friendly + "), and no rounds into anyone else (" + strays + ")", friendly == 0 && strays == 0);
        t.need("the fight is out loud: the stack, the breach, the rooms (" + heard.size() + " different lines)", heard.size() >= 6 && c.breaches.calls.subList(calls0, c.breaches.calls.size()).stream().anyMatch(s -> s.contains("breach") || s.contains("Breach")));
        t.need("blood where people were hit (" + (blood - 0) + " pools in the compound, " + across + " hits)", blood >= Math.max(3, across / 3));
        t.need("nobody stands stuck on the way in (" + stuckLong + " stuck over 6 s)", stuckLong == 0);
        // take it down again: blocks, doors, people
        g.plannedEdits = true;
        for (int k = placed.size() - 1; k >= 0; k--) { int[] p = placed.get(k); g.setBlock(p[0], p[1], p[2], p[3]); }
        g.plannedEdits = false;
        for (var d : doors) { d.setLocked(g, false); d.setOpen(g, true, null, g.state.newRequestId()); d.removed = true; }
        g.ui.console.core.set("ai_ignore_player", "0");
    }

    /**
     * Nobody knows about a body nobody has seen: a casualty out of sight of everyone gets no ambulance on a timer, and
     * the scene's called in by a named bystander or officer once someone does find it.
     */
    static void emsWitness() {
        t.section("EMS: nobody calls in a body nobody has seen");
        CityChecks.daytime();
        for (long id : new ArrayList<>(c.recovery.downed.keySet())) if (g.actor(id) instanceof Npc old) c.recovery.treat(old, null);
        // somewhere out of the way: a victim, everyone else sent well clear
        float[] spot = CityChecks005.clearSpot(g.player.x + 60, g.player.z - 40, 6, 6);
        Npc v = null;
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.routine != null && !dark.life.Recovery.protectedResident(n) && !c.ems.onCrew(n) && !n.watch() && !g.law.inCustody(n)) { v = n; break; }
        if (v == null) { t.need("someone to go down", false); return; }
        v.duty = null;
        g.teleport(v, spot[0], rpg.world.Ground.at(spot[0], spot[1]), spot[1]);
        g.teleport(g.player, spot[0] + 90, DevCity.FLOOR, spot[1] + 90);
        java.util.function.Consumer<Npc> away = n -> { float[] f = CityChecks005.clearSpot(n.x + (n.x > spot[0] ? 70 : -70), n.z, 1, 1); g.teleport(n, f[0], DevCity.FLOOR, f[1]); };
        for (Npc n : g.npcs) if (n != v && n.alive && n.loaded && Math.hypot(n.x - spot[0], n.z - spot[1]) < 45) away.accept(n);
        g.combat.bleedOutNow(v);
        int calls0 = (int) c.ems.scenes.values().stream().filter(s -> s.called).count();
        // the scene stays unknown for well past the time a call would take, while everyone keeps away
        for (int i = 0; i < 12; i++) { t.frames(60); for (Npc n : g.npcs) if (n != v && n.alive && n.loaded && Math.hypot(n.x - spot[0], n.z - spot[1]) < 30) away.accept(n); }
        dark.life.Ems.Scene scene = null;
        for (var s : c.ems.scenes.values()) if (s.casualties.contains(v.id)) scene = s;
        t.need("a casualty nobody has seen is a scene nobody has called in (" + (scene == null ? "no scene" : scene.called ? "called by " + scene.calledBy : "unknown") + ")", scene != null && !scene.called);
        // somebody walks round the corner
        Npc w = null;
        for (Npc n : g.npcs) if (n != v && n.alive && n.loaded && !n.watch() && n.fightTarget == 0 && !c.ems.onCrew(n) && c.roles.record(n.id, dark.role.Roles.Role.MAFIA) == null && !g.law.inCustody(n)) { w = n; break; }
        if (w == null || scene == null) return;
        w.duty = null; g.ai.calm(w);
        g.teleport(w, spot[0] + 6, DevCity.FLOOR, spot[1] + 1);
        for (int i = 0; i < 20 && !scene.called; i++) t.frames(30);
        t.need("found by " + w.name + ", the scene's called in by whoever found it (" + scene.calledBy + ")", scene.called && !scene.calledBy.equals("a caller") && !scene.calledBy.isEmpty());
        System.out.println("    (ems) " + calls0 + " scenes called before; witness " + scene.seenBy + ", called by " + scene.calledBy);
        c.recovery.treat(v, null);
    }

    /**
     * Family work: finishing their test brings no ring and no text; the word waits for one of theirs to find the player
     * with no badge in sight, and is said to the player's face.
     */
    static void familyWord() {
        t.section("The Family passes word in person, never a call out of nowhere");
        CityChecks.daytime();
        dark.role.Roles.Offer fam = null;
        for (var o : c.roles.offers.values()) if (o.role() == dark.role.Roles.Role.MAFIA) fam = o;
        if (fam == null) { t.need("the Family has work to offer", false); return; }
        float[] spot = CityChecks005.clearSpot(g.player.x - 50, g.player.z + 50, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]);
        t.frames(20);
        int unread0 = c.phone.unread();
        Object call0 = c.phone.call;
        c.roles.entryDone(c.me, fam.id());
        t.frames(60);
        t.need("finishing the Family's test brings no call and no text", c.phone.unread() == unread0 && c.phone.call == call0 && c.roles.pendingWord() == 1);
        g.advanceTime(90, "waiting on the Family");
        // keep the Family away for a while: the word waits
        for (Npc n : g.npcs) if (n.alive && n.loaded && c.roles.record(n.id, dark.role.Roles.Role.MAFIA) != null && n.distTo(g.player) < 25) { float[] f = CityChecks005.clearSpot(n.x + 60, n.z, 1, 1); g.teleport(n, f[0], DevCity.FLOOR, f[1]); }
        t.frames(60);
        t.need("the word waits while none of the Family is about (" + c.roles.pendingWord() + " pending, " + (c.phone.unread() - unread0) + " texts)", c.roles.pendingWord() == 1 && c.phone.unread() == unread0);
        // one of theirs, with nobody in uniform round
        Npc m = null;
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.fightTarget == 0 && c.roles.record(n.id, dark.role.Roles.Role.MAFIA) != null && !g.law.inCustody(n)) { m = n; break; }
        if (m == null) { t.need("a Family member to pass it on", false); return; }
        for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && o.distTo(g.player) < 45) { float[] f = CityChecks005.clearSpot(o.x + (o.x > g.player.x ? 70 : -70), o.z, 1, 1); g.teleport(o, f[0], DevCity.FLOOR, f[1]); }
        m.duty = null; m.hunt = null; g.ai.calm(m);
        g.teleport(m, g.player.x + 3, DevCity.FLOOR, g.player.z);
        String said = null;
        // what they said about it, not whatever they said after ("Huh?" at a passing noise overwrote it)
        for (int i = 0; i < 40 && (said == null || !said.contains("club")); i++) { t.frames(15); if (m.speech != null && (said == null || m.speech.contains("club"))) said = m.speech; }
        t.need("one of the Family says it to the player's face (" + m.name + ": \"" + said + "\")", c.roles.pendingWord() == 0 && said != null && said.contains("club"));
        t.need("and still nothing on the phone", c.phone.unread() == unread0);
        c.roles.stages.remove(c.me + ":" + fam.id());
    }

    /**
     * EMS under load (gamefixes: hospitals staffed for several scenes; crews of two; casualties that happen together are
     * one scene; officers call EMS themselves). Five people go down together (two hurt, three dead) with an officer in
     * sight of them, and one more on their own across town. The five are one mass-casualty scene, called in by the
     * officer, worked by three crews; the one alone is a scene of its own with one crew. Every crew moves as a pair, the
     * hurt are treated and the dead collected, and the crews go back to the hospital.
     */
    static void emsScenes() {
        t.section("EMS: crews of two, scenes grouped, officers call it in");
        CityChecks.daytime();
        int crews = c.ems.crews.size();
        t.need("the hospitals are staffed with crews of two (" + crews + " crews, " + c.ems.size() + " staff)", crews >= 3 && c.ems.size() == crews * dark.life.Ems.CREW);
        // whoever the last section left bleeding is nobody's business here
        for (long id : new ArrayList<>(c.recovery.downed.keySet())) if (g.actor(id) instanceof Npc old) c.recovery.treat(old, null);
        for (var old : c.remains.bodies.values()) { old.diedAt = g.state.minutes - dark.life.Remains.GONE_MINUTES - 1; old.phase = dark.life.Remains.Phase.LYING; }
        t.frames(10);
        float[] spot = CityChecks005.clearSpot(g.player.x + 25, g.player.z + 25, 8, 8);
        g.teleport(g.player, spot[0] - 18, DevCity.FLOOR, spot[1]);
        t.frames(30);
        List<Npc> hit = new ArrayList<>();
        for (int k = 0; k < 5; k++) {
            // five different people (the nearest not already taken: nobody is down yet, so the nearest is the same one)
            Npc v = null;
            for (int i = 0; i < 20 && v == null; i++) {
                double near = Double.MAX_VALUE;
                for (Npc n : g.npcs) {
                    if (hit.contains(n) || !n.alive || !n.loaded || n.routine == null || dark.life.Recovery.protectedResident(n) || c.population.visitors.get(n.id) == null || g.law.inCustody(n) || c.ems.onCrew(n) || n.watch() || n.duty != null) continue;
                    double d = Math.hypot(n.x - spot[0], n.z - spot[1]);
                    if (d < near) { near = d; v = n; }
                }
                if (v == null) t.frames(30);
            }
            if (v == null) break;
            hit.add(v);
        }
        if (hit.size() < 5) { t.need("five people to go down together", false); return; }
        Npc o = officerNear(spot[0] + 10, spot[1]);
        o.duty = null; o.hunt = null; g.ai.calm(o);
        float[] op = CityChecks005.clearSpot(spot[0] + 10, spot[1], 1, 1);
        g.teleport(o, op[0], DevCity.FLOOR, op[1]);
        long police0 = c.ems.policeCalls;
        // Selection may advance the clock. Place everyone together only once the roster is complete.
        for (int k = 0; k < hit.size(); k++) {
            Npc v = hit.get(k);
            v.duty = null;
            float vx = spot[0] + (k % 3 - 1) * 2.5f, vz = spot[1] + (k / 3) * 2.5f;
            g.teleport(v, vx, rpg.world.Ground.at(vx, vz), vz);
            if (!v.loaded) g.ai.reload(v);
            g.combat.bleedOutNow(v);
        }
        t.frames(40);
        // three of them past help: dead where they lie
        for (int k = 2; k < 5; k++) { Double at = c.recovery.downed.get(hit.get(k).id); if (at != null) c.recovery.downed.put(hit.get(k).id, at - dark.life.Recovery.WINDOW - 1); }
        // one more, alone, well away
        float[] far = CityChecks005.clearSpot(spot[0] - 120, spot[1] + 60, 3, 3);
        Npc lone = CityChecks008.victim(far[0], far[1]);
        if (lone != null) { lone.duty = null; g.teleport(lone, far[0], rpg.world.Ground.at(far[0], far[1]), far[1]); if (!lone.loaded) g.ai.reload(lone); t.frames(5); g.combat.bleedOutNow(lone);
            // somebody has to see it. nobody walks past, nobody rings, and that's the end of that
            float[] by = CityChecks005.clearSpot(far[0] + 5, far[1], 0, 0); settle(dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, by[0], by[1], 0)); }
        var kits = c.stores.get("clinic").lines.get("trauma_kit");
        System.out.printf("    (stress) clinic had %d kits left%n", kits.qty);
        kits.qty = Math.max(kits.qty, 12);   // this is about the crews, not the supply chain
        int initialKits = kits.qty; long treatedBefore = c.recovery.treated;
        try {
            kits.qty = 0;
            t.run(12);
            t.need("without supplies neither scene starts treatment", kits.qty == 0
                    && c.ems.crews.stream().noneMatch(cr -> cr.careSeconds >= 0)
                    && c.recovery.isDowned(hit.get(0)) && c.recovery.isDowned(hit.get(1)) && c.recovery.isDowned(lone));
        } finally { kits.qty = initialKits; }
        long spent = 0, shelf = kits.qty;   // counted off the shelf one at a time: a delivery turning up halfway isn't a kit un-used
        int maxOn = 0, loneCrews = 0; boolean together = true, mass = false, calledByOfficer = false, oneScene = true; String apart = "";
        List<Long> ids = new ArrayList<>(); for (Npc v : hit) ids.add(v.id);
        int treated = 0, shots = 0; boolean allHandled = false, tended = false;
        boolean resumed = false, loneRecovered = false;
        var responders = new java.util.HashSet<Long>();
        java.util.Map<Integer, double[]> apartSince = new java.util.HashMap<>(); double longestApart = 0;
        for (int i = 0; i < 60 * 420 && !(allHandled && loneRecovered); i++) {
            t.frames(1);
            if (kits.qty < shelf) spent += shelf - kits.qty;
            shelf = kits.qty;
            for (var crew : c.ems.crews) {
                if (crew.scene == 0) continue;
                responders.add(crew.lead);
                responders.add(crew.partner);
                if (!resumed && crew.careSeconds >= 1 && crew.careSeconds < 2) {
                    long patient = crew.patient;
                    double elapsed = crew.careSeconds;
                    var clinic = c.stores.get("clinic");
                    int stock = clinic.stock("trauma_kit");
                    var assignments = c.ems.crews.stream().map(cr -> cr.patient).toList();
                    c.ems.load(c.ems.save());
                    t.need("crews still en route keep their patients", assignments.equals(c.ems.crews.stream().map(cr -> cr.patient).toList()));
                    resumed = true;
                    t.need("EMS restores hands-on time and patient without a second kit",
                            crew.patient == patient && crew.careSeconds == elapsed && clinic.stock("trauma_kit") == stock);
                }
            }
            // the treatment, photographed once both are knelt over the patient (hands on) for a second
            if (shots < 2) for (var cr : c.ems.crews) if (cr.careSeconds > 1.2 + shots * 2.5 && g.actor(cr.lead) instanceof Npc l && l.tending != 0) {
                tended = true;
                g.reviewCam = viewOf(l, 3.2f, 1.5f); t.shot("ems-treatment-" + (shots + 1)); g.reviewCam = null; shots++;
                break;
            }
            if (i % 30 != 0) continue;
            if (i % 1200 == 0) for (Npc v : new Npc[]{hit.get(0), hit.get(1), lone}) if (v != null && !v.alive) {
                String on = "nobody";
                for (var cr : c.ems.crews) if (cr.patient == v.id && g.actor(cr.lead) instanceof Npc l) on = String.format("crew %d, %.1f m off, duty %s, care %.1f", cr.index + 1, l.distTo(v), l.duty == null ? "-" : l.duty.why, cr.careSeconds);
                System.out.printf("      [waiting] %ds %s at (%.1f, %.1f) downed %s, coming: %s%n", i / 60, v.name, v.x, v.z, c.recovery.isDowned(v), on);
            }
            var sc = c.ems.sceneOf(hit.get(0).id);
            if (sc != null) {
                for (long id : ids) if (c.ems.sceneOf(id) != null && c.ems.sceneOf(id) != sc && oneScene) {
                    oneScene = false;
                    for (long q : ids) if (g.actor(q) instanceof Npc v) { var qs = c.ems.sceneOf(q); var b = c.remains.of(v);
                        System.out.printf("      [split] %s at (%.1f, %.1f) alive %s downed %s body %s scene %s%s%n", v.name, v.x, v.z, v.alive, c.recovery.isDowned(v), b == null ? "-" : b.phase, qs == null ? "-" : qs.id, qs == null ? "" : String.format(" (%.1f, %.1f) %d casualties, opened %.0f s ago", qs.x, qs.z, qs.casualties.size(), g.time - qs.openedAt)); }
                }
                mass |= sc.mass;
                calledByOfficer |= sc.reportingOfficer != 0 && g.actor(sc.reportingOfficer) instanceof Npc caller && caller.watch();
                maxOn = Math.max(maxOn, c.ems.crewsOn(sc));
                if (i % 1800 == 0) for (var cr : c.ems.crews) if (cr.patient != 0 && g.actor(cr.patient) instanceof Npc v && g.actor(cr.lead) instanceof Npc l && g.actor(cr.partner) instanceof Npc partner)
                    {
                        float[] torso = g.reactions.torso(v);
                        System.out.printf("      [patient %d] %ds crew %d gaps %.1f/%.1f goal %s/%s lead (%.2f %.2f %.2f) torso %s duty %s outcome %s%n",
                                v.id, i / 60, cr.index, l.distTo(v), partner.distTo(v), l.goal, partner.goal, l.x, l.y, l.z,
                                java.util.Arrays.toString(torso), l.duty == null ? "-" : l.duty.x + "/" + l.duty.z, l.lastOutcome);
                    }
                if (i == 60 * 30) for (var cr : c.ems.crews) if (g.actor(cr.lead) instanceof Npc l) System.out.printf("      [crews at 30 s] crew %d scene %d lead %s duty %s goal %s at %.0f m%n", cr.index + 1, cr.scene, l.name, l.duty == null ? "-" : l.duty.kind + " '" + l.duty.why + "'", l.goal, l.distTo(sc.x, sc.z));
            }
            if (lone != null && c.ems.sceneOf(lone.id) instanceof dark.life.Ems.Scene ls && ls != sc) loneCrews = Math.max(loneCrews, c.ems.crewsOn(ls));
            // a pair: at the patient, the partner is with them
            for (var cr : c.ems.crews) {
                if (cr.scene == 0 || !(g.actor(cr.lead) instanceof Npc l) || !(g.actor(cr.partner) instanceof Npc p) || !p.alive) continue;
                boolean atWork = false;
                for (long id : ids) if (g.actor(id) instanceof Npc v && l.distTo(v) < 2.6f) atWork = true;
                if (!(atWork && l.duty != null && l.duty.arrived() && p.distTo(l) > 4.5f)) { apartSince.remove(cr.index); continue; }
                // still coming is fine, nobody lets a patient bleed while they wait for a mate. three seconds without gaining isn't
                double gap = p.distTo(l); double[] since = apartSince.computeIfAbsent(cr.index, k -> new double[]{g.time, gap});
                if (gap < since[1] - 1) { since[0] = g.time; since[1] = gap; }
                double alone = g.time - since[0];
                longestApart = Math.max(longestApart, alone);
                if (alone > 1 && i % 90 == 0) System.out.printf("      [partner] %.1f s: %s (%.1f %.1f %.1f) v %.2f to (%.1f %.1f %.1f) going (%.1f %.1f) goal %s next %.2f stuck %s agent %d body %d carry %d busy %s speech %s; lead %s (%.1f %.1f) duty %s body phase %s; fight %d ragdoll %d reacting %s hunt %s custody %s duty %s until %.1f%n", alone, p.name, p.x, p.y, p.z, Math.hypot(p.vx, p.vz), p.duty == null ? 0 : p.duty.x, p.duty == null ? 0 : p.duty.y, p.duty == null ? 0 : p.duty.z, p.gx, p.gz, p.goal, p.nextThink - g.time, p.stuck, p.agent, p.body, p.carryBody, p.cs.busy(), p.speech, l.name, l.x, l.z, l.duty == null ? "-" : l.duty.kind + " " + l.duty.why, c.remains.busy(l.id), p.fightTarget, p.ragdoll, p.reacting, p.hunt == null ? "-" : p.hunt.target + " " + p.hunt.why, g.law.inCustody(p), p.duty == null ? "-" : p.duty.kind + " " + p.duty.why, p.duty == null ? 0 : p.duty.until - g.time); if (alone > 1 && i % 90 == 0) System.out.printf("      [partner]   lead: fight %d %s ragdoll %d hunt %s custody %s goal %s%n", l.fightTarget, l.fightTarget == 0 ? "" : g.nameOf(l.fightTarget), l.ragdoll, l.hunt == null ? "-" : l.hunt.target + " " + l.hunt.why, g.law.inCustody(l), l.goal);
                if (alone > 3) { together = false; apart = String.format("%s %.1f m from %s (partner duty %s, goal %s, outcome '%s', loaded %s)", p.name, p.distTo(l), l.name, p.duty == null ? "-" : p.duty.kind + " '" + p.duty.why + "' arrived " + p.duty.arrived(), p.goal, p.lastOutcome, p.loaded); }
            }
            treated = 0; int handled = 0;
            for (int k = 0; k < 5; k++) {
                Npc v = hit.get(k);
                if (k < 2 && v.alive) { treated++; handled++; }
                var b = c.remains.of(v);
                if (k >= 2 && (b == null || b.phase.ordinal() >= dark.life.Remains.Phase.CARRYING.ordinal())) handled++;
            }
            allHandled = handled == 5;
            loneRecovered = lone != null && lone.alive && !c.recovery.isDowned(lone);
        }
        System.out.printf("    (stress) scene: one %s, mass %s, called by the officer %s (%d police calls), up to %d crews; lone scene %d crews; %d treated; apart: %s%n",
                oneScene, mass, calledByOfficer, c.ems.policeCalls - police0, maxOn, loneCrews, treated, apart.isEmpty() ? "-" : apart);
        for (var cr : c.ems.crews) System.out.printf("      [crew %d] scene %d, lead %s, partner %s%n", cr.index + 1, cr.scene, g.nameOf(cr.lead), g.nameOf(cr.partner));
        for (Npc v : hit) {
            var body = c.remains.of(v);
            System.out.printf("      [patient] %s alive=%s down=%s phase=%s unit=%s%n", v.name, v.alive,
                    c.recovery.isDowned(v), body == null ? "-" : body.phase, body == null ? "-" : g.nameOf(body.unit));
        }
        if (!loneRecovered && lone != null) {
            var ls = c.ems.sceneOf(lone.id);
            System.out.printf("      [lone] %s at %.0f,%.0f alive %s downed %s scene %s body %s%n", lone.name, lone.x, lone.z, lone.alive, c.recovery.isDowned(lone), ls == null ? "-" : ls.id, c.remains.of(lone) == null ? "-" : c.remains.of(lone).phase);
            for (var cr : c.ems.crews) for (long id : new long[]{cr.lead, cr.partner}) if (g.actor(id) instanceof Npc m)
                System.out.printf("      [lone] crew %d patient %d %s at %.0f,%.0f goal %s duty %s '%s'%n", cr.index + 1, cr.patient, m.name, m.x, m.z, m.goal, m.duty == null ? "-" : m.duty.why, m.lastOutcome);
        }
        t.need("the five who went down together are one mass-casualty scene", oneScene && mass);
        t.need("an officer at the scene calls EMS in", calledByOfficer && c.ems.policeCalls > police0);
        t.need("the scene gets three crews, not a squad a body", maxOn == dark.life.Ems.MAX_CREWS);
        t.need("the one alone across town is a scene of its own with one crew", lone != null && loneCrews == 1);
        t.need(String.format("crews work in pairs: the partner is at the lead's side at the patient or on their way (longest without closing in %.1f s)", longestApart), together);
        t.need("the hurt are treated and the dead collected", allHandled && treated == 2);
        t.need("the distant patient recovers", loneRecovered);
        t.need("care was interrupted for a save", resumed);
        // the town doesn't stop for this: anybody else patched up meanwhile costs a kit as well
        long patched = c.recovery.treated - treatedBefore + c.ems.crews.stream().filter(cr -> cr.careSeconds >= 0).count();
        t.need("every patient takes exactly one kit across the reload (" + spent + " kits, " + patched + " patients)", patched >= 3 && spent == patched);
        t.need("the medic kneels over the patient with their hands on them while treating", tended);
        if (o.alive) { o.duty = null; g.ai.calm(o); }
        for (int second = 0; second < 240 && !responders.isEmpty(); second++) {
            responders.removeIf(id -> g.actor(id) instanceof Npc n && n.alive && !c.remains.busy(id)
                    && n.duty == null && n.distTo(n.postX, n.postZ) <= 4);
            if (!responders.isEmpty()) t.run(1);
        }
        t.need("every responding medic returns to their hospital post, outstanding " + responders, responders.isEmpty());
    }

    /** Every crew out fetching the dead when somebody goes down alive: one of them drops it and comes. */
    static void emsTriage() {
        t.section("EMS: the living come before the dead");
        kits();
        CityChecks.daytime();
        for (long id : new ArrayList<>(c.recovery.downed.keySet())) if (g.actor(id) instanceof Npc old) c.recovery.treat(old, null);
        for (var old : c.remains.bodies.values()) { old.diedAt = g.state.minutes - dark.life.Remains.GONE_MINUTES - 1; old.phase = dark.life.Remains.Phase.LYING; }
        t.frames(10);
        int crews = c.ems.crews.size();
        float[][] spots = new float[crews + 1][];
        for (int k = 0; k <= crews; k++) spots[k] = CityChecks005.clearSpot(g.player.x - 60 + k * 45, g.player.z + (k % 2 == 0 ? 40 : -40), 2, 2);
        for (int k = 0; k < crews; k++) {
            Npc v = CityChecks008.deadAt(spots[k][0], spots[k][1]);
            if (v == null) { t.need("a body for every crew", false); return; }
            passerBy(spots[k][0], spots[k][1]);
        }
        boolean out = false;
        for (int i = 0; i < 60 * 60 && !out; i++) { t.frames(1); out = c.ems.crews.stream().allMatch(cr -> cr.scene != 0); }
        t.need("every crew is out on the dead", out);
        Npc v = CityChecks008.victim(spots[crews][0], spots[crews][1]);
        if (v == null) { t.need("somebody to go down alive", false); return; }
        v.duty = null; g.teleport(v, spots[crews][0], rpg.world.Ground.at(spots[crews][0], spots[crews][1]), spots[crews][1]);
        t.frames(5); g.combat.bleedOutNow(v);
        passerBy(spots[crews][0], spots[crews][1]);
        double start = g.time, coming = -1;
        for (int i = 0; i < 60 * 240 && !v.alive && c.recovery.isDowned(v); i++) {
            t.frames(1); if (coming < 0 && c.ems.coming(v.id)) coming = g.time - start;
            if (coming < 0 && i % 300 == 0) System.out.println("      (triage) " + (i / 60) + " s: " + c.ems.describe(v));
        }
        System.out.printf("    (triage) %s: crew on the way after %.1f s, alive %s after %.0f s%n", v.name, coming, v.alive, g.time - start);
        t.need("a crew leaves the dead for the living", coming >= 0);
        t.need("and they live", v.alive);
    }

    /** Somebody walking past to see it. Nobody sees it, nobody rings. */
    private static void passerBy(float x, float z) {
        float[] by = CityChecks005.clearSpot(x + 5, z, 0, 0);
        settle(dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, by[0], by[1], 0));
    }
    /** Crews are at one spot fetching the dead when somebody drops right there, still breathing. */
    static void emsSameScene() {
        t.section("EMS: somebody goes down alive where the crews are already collecting the dead");
        kits();
        CityChecks.daytime();
        for (long id : new ArrayList<>(c.recovery.downed.keySet())) if (g.actor(id) instanceof Npc old) c.recovery.treat(old, null);
        for (var old : c.remains.bodies.values()) { old.diedAt = g.state.minutes - dark.life.Remains.GONE_MINUTES - 1; old.phase = dark.life.Remains.Phase.LYING; }
        t.frames(10);
        float[] at = CityChecks005.clearSpot(g.player.x + 30, g.player.z + 30, 6, 6);
        List<Npc> five = new ArrayList<>();
        // somebody taken out of the world halfway through falling over, weapon on the floor
        Npc falls = dark.ai.People.make(g, dark.ai.People.Kind.MUGGER, at[0] + 9, at[1] + 9, 0);
        t.frames(20);
        g.reactions.knockDown(falls, 1, 0, 60, falls.x, falls.chestY(), falls.z);
        t.frames(3);
        var hers = falls.main() == null ? null : falls.eq.get(rpg.item.ItemDef.Slot.MAIN);
        rpg.objects.GroundItem floor = null;
        if (hers != null) { falls.eq.set(rpg.item.ItemDef.Slot.MAIN, null); floor = falls.dropped = g.objects.drop(hers, falls.x + 0.3f, falls.y + 0.05f, falls.z); }
        boolean midFall = falls.reacting && floor != null;
        g.ai.discard(falls);
        t.frames(60 * 8);
        System.out.printf("    (fall) weapon %s, on the floor %s, was falling %s; after: reacting %s, hand %s, floor still there %s%n", hers, floor != null, midFall, falls.reacting, falls.eq.get(rpg.item.ItemDef.Slot.MAIN), floor != null && !floor.removed);
        t.need("someone removed mid-fall doesn't get up and take their weapon with them", midFall && !falls.reacting && falls.eq.get(rpg.item.ItemDef.Slot.MAIN) == null);
        // one of the last lot goes out with a gun in his backpack: it's got to be written off with him
        Npc carrying = CityChecks008.deadAt(at[0] + 3, at[1] + 6);
        if (carrying != null) {
            var pouch = new rpg.item.ItemStack(rpg.item.Items.get("basic_backpack"), 1); var gun = new rpg.item.ItemStack(dark.item.CityItems.PISTOL, 1);
            g.state.mint(pouch.def, 1); g.state.mint(gun.def, 1);
            long owed = g.state.ledger(gun.def.id);
            boolean packed = pouch.inner.add(gun) && carrying.eq.get(rpg.item.ItemDef.Slot.BACK) == null;
            carrying.eq.set(rpg.item.ItemDef.Slot.BACK, pouch);
            var body = c.remains.bodies.get(carrying.id); body.diedAt = g.state.minutes - dark.life.Remains.GONE_MINUTES - 1; body.phase = dark.life.Remains.Phase.LYING;
            t.frames(40);
            t.need("a body's bag goes with everything in it", packed && body.phase == dark.life.Remains.Phase.GONE && g.state.ledger(gun.def.id) == owed - 1);
        }
        for (int k = 0; k < 5; k++) { Npc b = CityChecks008.deadAt(at[0] + (k % 3) * 2.5f - 2.5f, at[1] + (k / 3) * 3); if (b == null) { t.need("five bodies", false); return; } five.add(b); }
        passerBy(at[0], at[1]);
        // a crew's on its way to a body when the last one drops
        boolean busy = false;
        for (int i = 0; i < 60 * 90 && !busy; i++) { t.frames(1); busy = c.ems.crews.stream().anyMatch(cr -> c.ems.sceneOf(five.getFirst().id) != null && cr.scene == c.ems.sceneOf(five.getFirst().id).id && c.remains.busy(cr.lead) && !c.remains.handsFull(cr.lead)); }
        t.need("a crew's been sent for the dead", busy);
        float[] by = CityChecks005.clearSpot(at[0] + 8, at[1] + 6, 1, 1);
        Npc v = CityChecks008.victim(by[0], by[1]);
        if (v == null || five.contains(v)) { t.need("somebody to go down alive", false); return; }
        v.duty = null; g.teleport(v, by[0], rpg.world.Ground.at(by[0], by[1]), by[1]); t.frames(5);
        g.combat.bleedOutNow(v);
        for (var cr : c.ems.crews) System.out.printf("    (same) crew %d scene %d, on a body %s, hands full %s%n", cr.index + 1, cr.scene, c.remains.busy(cr.lead), c.remains.handsFull(cr.lead));
        double start = g.time, coming = -1;
        for (int i = 0; i < 60 * 120 && !v.alive && c.recovery.isDowned(v); i++) { t.frames(1); if (coming < 0 && c.ems.coming(v.id)) coming = g.time - start; }
        System.out.printf("    (same) crew on them after %.1f s, alive %s after %.0f s%n", coming, v.alive, g.time - start);
        t.need("a crew drops the body and goes to them", coming >= 0 && coming < 15);
        t.need("they're saved", v.alive);
    }

    /**
     * EMS judgement: a crew holds back from a casualty while shots are still going off round them and goes in once it's
     * quiet; and a resident shot through the head is called beyond help, bagged, and no kit is wasted on them.
     */
    static void emsJudgement() {
        t.section("EMS: hold back from a hot scene, and know the dead from the dying");
        CityChecks.daytime();
        for (long id : new ArrayList<>(c.recovery.downed.keySet())) if (g.actor(id) instanceof Npc old) c.recovery.treat(old, null);
        float[] at = CityChecks005.clearSpot(g.player.x + 30, g.player.z + 30, 2, 2);
        Npc v = CityChecks008.victim(at[0], at[1]);
        if (v == null) { t.need("somebody to go down", false); return; }
        v.duty = null; g.teleport(v, at[0], rpg.world.Ground.at(at[0], at[1]), at[1]); t.frames(5);
        g.combat.bleedOutNow(v);
        t.frames(5);
        t.need("the casualty is down and can be saved", !v.alive && c.recovery.revivable(v));
        // shooting keeps going round them for a minute: whoever comes stages back from it
        java.util.Set<String> said = new java.util.LinkedHashSet<>();
        double closest = Double.MAX_VALUE; boolean staged = false;
        for (int i = 0; i < 60 * 60 && c.recovery.isDowned(v); i++) {
            if (i % 90 == 0) c.firearms.gunfire.add(new double[]{at[0] + 6, at[1] - 4, g.time});
            t.frames(1);
            for (var cr : c.ems.crews) if (cr.patient == v.id || c.ems.coming(v.id)) {
                if (g.actor(cr.lead) instanceof Npc l && l.loaded) {
                    if (l.speech != null) said.add(l.speech);
                    if (cr.patient == v.id) { closest = Math.min(closest, l.distTo(v)); if (l.duty != null && "waiting for the scene to be made safe".equals(l.duty.why)) staged = true; }
                }
            }
        }
        System.out.printf("    (ems) under fire: closest a medic came %.1f m, staged %b, said %s%n", closest, staged, said);
        t.need("under fire the crew stages back instead of walking into it (closest " + String.format("%.1f", closest) + " m)", staged && closest > 15);
        t.need("and says why", said.stream().anyMatch(x -> x.contains("Hold back") || x.contains("Wait here")));
        // quiet again: they go in and save them
        for (int i = 0; i < 60 * 120 && !v.alive && c.recovery.isDowned(v); i++) t.frames(1);
        System.out.printf("    (ems) quiet: alive %s, downed %s, revivable %s, %s%n", v.alive, c.recovery.isDowned(v), c.recovery.revivable(v), c.ems.describe(v));
        for (var cr : c.ems.crews) if (g.actor(cr.lead) instanceof Npc l) System.out.printf("      crew %d scene %d patient %d care %.1f: %s %.1f m off, duty %s, '%s', on a body %s%n", cr.index + 1, cr.scene, cr.patient, cr.careSeconds, l.name, l.distTo(v), l.duty == null ? "-" : l.duty.why, l.lastOutcome, c.remains.busy(l.id));
        t.need("once it's quiet they go in and the casualty lives", v.alive);
        // beyond help: shot through the head
        float[] at2 = CityChecks005.clearSpot(g.player.x - 30, g.player.z + 30, 2, 2);
        Npc d = CityChecks008.victim(at2[0], at2[1]);
        if (d == null || d == v) { d = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, at2[0], at2[1], 0); settle(d); }   // the street's empty after a gunfight
        if (d == null || d == v) { t.need("somebody beyond help", false); return; }
        d.duty = null; g.teleport(d, at2[0], rpg.world.Ground.at(at2[0], at2[1]), at2[1]); t.frames(5);
        d.cs.lastRanged = true; d.cs.hitPart = 2; d.cs.hitAt = g.time;
        g.combat.bleedOutNow(d);
        t.frames(10);
        var clinic = c.stores.get("clinic");
        int kits = clinic == null ? 0 : clinic.stock("trauma_kit");
        c.remains.reportNear(d.x, d.z, 3);
        boolean called = false; String line = ""; Set<String> overBody = new java.util.LinkedHashSet<>();
        for (int i = 0; i < 60 * 240 && !called; i++) {
            t.frames(1);
            for (var cr : c.ems.crews) for (long m : new long[]{cr.lead, cr.partner})
                if (g.actor(m) instanceof Npc near && near.speech != null && near.distTo(d) < 8 && overBody.add(near.name + ": " + near.speech)) { }
                else if (g.actor(m) instanceof Npc u && u.speech != null && u.distTo(d) < 4 && (u.speech.contains("unsurvivable") || u.speech.contains("head trauma"))) { called = true; line = u.speech; }
        }
        System.out.printf("    (ems) %d bodies still waiting, theirs %s%n", c.remains.bodies.size(), c.remains.of(d) == null ? "none" : c.remains.of(d).phase);
        System.out.printf("    (ems) said over the body: %s; final %s, head gone %s%n", overBody, c.recovery.dead.contains(d.id), g.gore.lost(d, rpg.combat.Gore.Part.HEAD));
        for (var cr : c.ems.crews) if (g.actor(cr.lead) instanceof Npc l) System.out.printf("      crew %d scene %d patient %d: %s %.1f m off, duty %s, '%s', on a body %s%n", cr.index + 1, cr.scene, cr.patient, l.name, l.distTo(d), l.duty == null ? "-" : l.duty.why, l.lastOutcome, c.remains.busy(l.id));
        System.out.printf("    (ems) beyond help: \"%s\", kits %d -> %d%n", line, kits, clinic == null ? 0 : clinic.stock("trauma_kit"));
        t.need("a medic at the body calls it: beyond help (\"" + line + "\")", called && !c.recovery.revivable(d));
        t.need("and no kit is wasted on the dead", clinic == null || clinic.stock("trauma_kit") >= kits);
    }

    static void censusReplacement() {
        t.section("Population: death, arrival and save continuity");
        var pop=c.population;
        t.frames(330);
        var record=pop.visitors.values().stream().filter(v->v.active && g.actor(v.id) instanceof Npc n
                && n.loaded && n.alive).findFirst().orElseThrow();
        var old=(Npc)g.actor(record.id);
        int count=pop.visitors.size();
        g.combat.bleedOut(old);
        t.frames(320);
        t.need("recoverable casualty keeps a place",c.recovery.isDowned(old) && pop.replacement(old.id)==0);
        c.recovery.finish(old);
        t.frames(320);
        long id=pop.replacement(old.id);
        var incoming=pop.visitors.get(id);
        if(!t.need("new person restores census",incoming!=null && id!=old.id && incoming.seed!=record.seed
                && pop.living()==pop.capacity && pop.visitors.size()==count+1)) return;
        var file=java.nio.file.Path.of("build","census-qa.json");
        var saves=new rpg.SaveSystem(g);
        t.need("save the new census",saves.save(file));
        for(int i=0;i<2;i++) {
            t.need("reload census",saves.load(file));
            t.frames(320);
            t.need("same arrival, no duplicate or resurrection",pop.replacement(old.id)==id &&
                    pop.visitors.size()==count+1 && pop.living()==pop.capacity && !g.actor(old.id).alive &&
                    g.actor(id).alive && incoming.name.equals(g.actor(id).name) && pop.visitors.get(id).seed==incoming.seed);
        }
    }

    static void workingStride() {
        t.section("Working dog: walking, sprinting and directional hit volumes");
        CityChecks.daytime();
        float[] at=CityChecks005.clearSpot(DevCity.spawnX,DevCity.spawnZ,4,9);
        g.teleport(g.player,at[0]-3,DevCity.FLOOR,at[1]);
        var dog=g.animals.display(rpg.animal.Species.DOG,false,false,2,at[0],at[1]+7,0);
        dog.working=true;
        g.animals.respawnBody(dog);
        try {
            for(int turn=0;turn<4;turn++) {
                dog.yaw=turn*(float)Math.PI/2;
                float x=(float)Math.cos(dog.yaw),z=-(float)Math.sin(dog.yaw);
                for(float[] sample:new float[][]{{0,.50f,1},{-.54f,.75f,1},{0,.15f,0},{.25f,.16f,1},{0,1.15f,0}}) {
                    float hit=rpg.combat.HitVolumes.ray(g,dog,dog.x+2*x-z*sample[0],dog.y+sample[1],
                            dog.z+2*z+x*sample[0],-x,0,-z,4,.08f);
                    t.need("dog yaw "+turn+" local z,y "+sample[0]+","+sample[1],Float.isFinite(hit)==(sample[2]>0));
                }
            }
            dog.yaw=0;
            for(boolean run:new boolean[]{false,true}) {
                float peak=0;
                for(int frame=1;frame<=60;frame++) {
                    g.animals.puppetTo(dog,at[0],at[1]-8,run);
                    t.frames(1);
                    peak=Math.max(peak,(float)Math.hypot(dog.vx,dog.vz));
                    if(frame%3==1) {
                        g.reviewCam=new float[]{dog.x+1.9f,dog.y+.69f,dog.z,dog.x,dog.y+.42f,dog.z};
                        t.shot(String.format("shepherd-%s-%03d",run?"run":"walk",frame));
                    }
                }
                t.need("working dog "+(run?"run":"walk")+" speed "+peak,run?peak>5:peak>1 && peak<2.5);
            }
        } finally { g.reviewCam=null; g.animals.remove(dog); }
    }

    static void sharedFixtures() {
        t.section("Shared activities on live fixtures");
        int sworn=0,men=0;
        Set<String> names=new HashSet<>();
        for(String roster:List.of("patrol","tactical")) for(String key:c.enforcement.rosters.get(roster)) {
            Npc officer=(Npc)g.actor(dark.ai.Residents.id(key));
            sworn++;
            if(!officer.look.female) men++;
            names.add(officer.name);
        }
        System.out.println("  roster "+men+"/"+sworn+" male, "+names);
        t.need("officer names are distinct on the duty roster",names.size()==sworn);
        var fixtures=g.objects.furniture.stream().filter(f->dark.ai.FixtureActivity.of(f)!=null).toList();
        t.need("at least two dozen shared objects, found "+fixtures.size(),fixtures.size()>=24);
        var f=fixtures.stream().filter(o->o.seat() && o.seatedOn(g)==0 && o.floor==DevCity.FLOOR
                && c.life.scenarios.available(o,g.player)).findFirst().orElseThrow();
        var front=f.front();
        g.teleport(g.player,f.x+front[0]*(f.width()/2+.65f),f.floor,f.z+front[1]*(f.depth()/2+.65f));
        t.frames(3);
        Npc n=dark.ai.People.make(g,dark.ai.People.Kind.CIVILIAN,g.player.x,g.player.z,0);
        t.need("player uses "+f.label(),f.perform(g,g.player,"fixture_break",g.state.newRequestId()).committed());
        t.need("reserved fixture refuses second user",f.perform(g,n,"fixture_break",g.state.newRequestId()).rejected());
        g.teleport(g.player,g.player.x+3,g.player.y,g.player.z);
        t.frames(3);
        t.need("resident uses same object after player leaves",f.perform(g,n,"fixture_break",g.state.newRequestId()).committed());
    }

    /** Low and off to one side of a dog, from whichever side has nothing in the way. */
    private static float[] dogView(rpg.animal.Animal d) {
        for (int k = 0; k < 12; k++) {
            double a = d.yaw + Math.PI / 2 + (k % 2 == 0 ? 0 : Math.PI) + (k / 2) * .3;   // side on: legs, not arse
            float x = d.x + (float) Math.sin(a) * 2.9f, z = d.z + (float) Math.cos(a) * 2.9f;
            if (g.vox.sight(x, d.y + 1.1f, z, d.x, d.y + .5f, d.z) && g.npcs.stream().noneMatch(n -> Math.hypot(n.x - x, n.z - z) < 1.3 || n.alive && n.ragdoll == 0 && Math.hypot(n.x - (x + d.x) / 2, n.z - (z + d.z) / 2) < .9))
                return new float[]{x, d.y + 1.1f, z, d.x, d.y + .4f, d.z};
        }
        return new float[]{d.x + 2, d.y + 3, d.z + 2, d.x, d.y + .4f, d.z};
    }
    /** A resident kills somebody in front of an officer, gets clean away and hides round the back of something. Nobody can see them. A dog doesn't need to. */
    static void dogTracksKiller() {
        t.section("Stress: a killer goes to ground and a police dog tracks them down");
        if (g.law.inCustody(g.player)) c.law.release();
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(4, crowd);
        Npc killer = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0], p[1], 0), victim = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 1.2f, p[1], 0);
        for (Npc n : List.of(killer, victim)) settle(n);
        t.frames(10);
        Npc cop = officerNear(p[0] + 12, p[1]);
        long found0 = c.k9.found, down0 = c.k9.takedowns, sent0 = c.k9.deployed;
        g.combat.bleedOut(victim, killer.id);
        var in = c.enforcement.incidents.values().stream().filter(i -> i.truth() == killer.id && i.kind.equals("MURDER")).findFirst().orElse(null);
        if (!t.need("the killing's on the books", in != null)) return;
        // off on their own two feet, so there's a trail, to somewhere nobody at the scene can see
        float[] hide = null;
        for (int k = 0; k < 48 && hide == null; k++) {
            double a = k * Math.PI / 12; float r = 48 + (k / 24) * 14;
            float[] q = CityChecks005.clearSpot(p[0] + (float) Math.cos(a) * r, p[1] + (float) Math.sin(a) * r, 0, 0);
            if (DevCity.inCity(q[0], q[1]) && !g.vox.sight(p[0], DevCity.FLOOR + 1.6f, p[1], q[0], DevCity.FLOOR + 1, q[1]) && Math.hypot(q[0] - p[0], q[1] - p[1]) > 35) hide = q;
        }
        if (!t.need("there's somewhere to hide", hide != null)) return;
        final Npc k = killer; final float[] spot = hide;
        killer.goal = rpg.ai.Brain.Goal.CITY; killer.fightTarget = 0;
        killer.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, spot[0], spot[1], 0, true, g.time + 900, "getting away");
        killer.nextThink = 0;
        for (int i = 0; i < 60 * 40 && Math.hypot(k.x - spot[0], k.z - spot[1]) > 3; i++) { t.frames(1); }
        System.out.printf("    (dog) %s hiding at (%.0f, %.0f), %.0f m from the body, %.0f s after it%n", k.name, k.x, k.z, Math.hypot(k.x - p[0], k.z - p[1]), g.state.minutes - in.minutes);
        c.enforcement.reportWith(in.id, "officer:" + cop.id, k.id, java.util.Map.of("appearance", dark.law.Enforcement.appearanceOf(k)), 0.95f, 1f);
        double start = g.time, sent = -1, found = -1, held = -1, cuffed = -1; int shots = 0; var phases = new java.util.LinkedHashSet<String>(); java.util.Map<String, Integer> lines = new java.util.LinkedHashMap<>();
        int bystanders = 0;
        for (int i = 0; i < 60 * 300 && cuffed < 0 && k.alive; i++) {
            t.frames(1);
            for (var team : c.k9.teams) if (team.target == k.id) {
                phases.add(team.phase.name());
                if (sent < 0) sent = g.time;
                if (team.phase == dark.law.K9.Phase.TRACK && shots == 0 && g.time - team.since > .5 && Math.hypot(team.dog.vx, team.dog.vz) > 2 && g.npcs.stream().noneMatch(n -> n.alive && n.distTo(team.dog) < 3)) { shots = 1; g.reviewCam = dogView(team.dog); t.shot("dog-tracking"); g.reviewCam = null; }
                if (team.phase == dark.law.K9.Phase.HOLD && g.time - team.since > .5 && shots < 2) { shots = 2; g.reviewCam = dogView(team.dog); t.shot("dog-hold"); g.reviewCam = null; }
            }
            if (found < 0 && c.k9.found > found0) found = g.time;
            if (held < 0 && c.k9.takedowns > down0) held = g.time;
            if (g.law.inCustody(k)) cuffed = g.time;
            if (i % 30 == 0) for (Npc n : g.npcs) if (n.speech != null && n.distTo(k) < 25) lines.merge((n.watch() ? "police" : n == k ? "killer" : "street") + ": " + n.speech, 1, Integer::sum);
            if (i % 1800 == 0) System.out.printf("    (dog) %d s: case %s, teams %s, killer %s '%s'%n", i / 60, c.apprehension.state(k.id), c.k9.teams.stream().map(x -> x.phase + " " + String.format("%.0f m", x.dog.distTo(k))).toList(), k.goal, k.duty == null ? "-" : k.duty.why);
        }
        t.frames(60 * 10);
        java.util.function.DoubleFunction<String> at = v -> v < 0 ? "never" : String.format("%.0f s", v - start);
        System.out.printf("    (dog) sent %s, found %s, had them %s, cuffed %s; phases %s; killer hp %.0f/%.0f; left out %d%n", at.apply(sent), at.apply(found), at.apply(held), at.apply(cuffed), phases, k.hp, k.maxHp(), c.k9.teams.size());
        System.out.println("    (dog) log " + c.apprehension.log.stream().filter(l -> l.contains(k.name)).toList());
        System.out.println("    (dog) heard " + lines.keySet());
        t.need("a dog's sent once the search comes up empty", c.k9.deployed > sent0);
        t.need("it finds them where nobody could see them", found > 0);
        t.need("they're taken alive", cuffed > 0 && k.alive);
        t.need("the dog's called off afterwards", c.k9.teams.stream().noneMatch(x -> x.target == k.id && x.phase != dark.law.K9.Phase.RECALL));
    }

    static void canineRecall() {
        t.section("Police dogs: deployment, recall and handoff");
        var dogs = c.k9;
        var p = g.player;
        if (g.law.inCustody(p)) { c.law.release(); t.frames(10); }   // still in a cell from the last section: nobody sends a dog after that
        officerNear(p.x + 5, p.z);
        var team = dogs.deploy(p, 0, p.x, p.z);
        if (!t.need("a free handler can deploy a working dog", team != null)) return;
        t.frames(5);
        t.need("the working dog has a live mover and agent", team.dog.loaded && team.dog.body != 0 && team.dog.agent != 0);
        var dog=team.dog;
        t.need("deployed K9 runs the shared paw solver",dog.dogClock>0 && dog.dogDrop>0 && dog.working);
        t.need("deployed K9 uses the rib cage volume",Float.isFinite(rpg.combat.HitVolumes.ray(g,dog,
                dog.x,dog.y+2,dog.z,0,-1,0,3,0)));
        var saved = dogs.save();
        p.restraint = 1;
        try { t.frames(2); } finally { p.restraint = 0; }
        t.need("officers taking custody recall the dog", team.phase == dark.law.K9.Phase.RECALL);
        long sent = dogs.deployed;
        dogs.load(saved);
        t.need("loading clears the temporary team and retains dispatch history",
                dogs.deployed == sent && dogs.teams.isEmpty() && !g.animals.all().contains(team.dog));
        var second = dogs.deploy(p, 0, p.x, p.z);
        if (!t.need("handler can redeploy after recall", second != null)) return;
        var handler = (rpg.ai.Npc) g.actor(second.handler);
        var previous = handler.duty;
        try {
            handler.duty = null;
            dogs.update(.016f);
            var pursuit = handler.duty;
            g.animals.remove(second.dog);
            dogs.update(.016f);
            System.out.printf("    (k9) handler %s, phase %s, had duty %s, now %s, teams %d, player held %s/%d, player alive %s%n", handler.name, second.phase, pursuit == null ? "-" : pursuit.why, handler.duty == null ? "-" : handler.duty.kind + " " + handler.duty.why, dogs.teams.size(), g.law.inCustody(p), p.restraint, p.alive);
            t.need("losing the dog releases its handler's pursuit immediately",
                    pursuit != null && handler.duty == null && !dogs.teams.contains(second));
        } finally {
            dogs.load(saved);
            handler.duty = previous;
        }
    }

    /** The takedown trials: each hold, from the angle and in the state that calls for it (surrender, running, crouched, armed, helpers). */
    record Trial(dark.law.Arrests.Takedown kind, dark.law.Arrests.Angle from, Prep prep, boolean surrender, int helpers) {}
    static final List<Trial> TRIALS = List.of(
            new Trial(dark.law.Arrests.Takedown.WALL, dark.law.Arrests.Angle.BACK, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.WALL, dark.law.Arrests.Angle.LEFT, Prep.NONE, true, 0),
            new Trial(dark.law.Arrests.Takedown.BENT_OVER, dark.law.Arrests.Angle.RIGHT, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.TACKLE, dark.law.Arrests.Angle.BACK, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.TACKLE, dark.law.Arrests.Angle.FRONT, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.TACKLE, dark.law.Arrests.Angle.LEFT, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.DIVE, dark.law.Arrests.Angle.BACK, Prep.RUNNING, false, 0),
            new Trial(dark.law.Arrests.Takedown.DIVE, dark.law.Arrests.Angle.FRONT, Prep.RUNNING, false, 0),
            new Trial(dark.law.Arrests.Takedown.KNEEL, dark.law.Arrests.Angle.FRONT, Prep.NONE, true, 0),
            new Trial(dark.law.Arrests.Takedown.CROUCH, dark.law.Arrests.Angle.RIGHT, Prep.CROUCHED, false, 0),
            new Trial(dark.law.Arrests.Takedown.DISARM, dark.law.Arrests.Angle.FRONT, Prep.ARMED, false, 0),
            new Trial(dark.law.Arrests.Takedown.PILE, dark.law.Arrests.Angle.BACK, Prep.NONE, false, 2),
            new Trial(dark.law.Arrests.Takedown.TEAM, dark.law.Arrests.Angle.RIGHT, Prep.NONE, false, 1),
            new Trial(dark.law.Arrests.Takedown.TURN, dark.law.Arrests.Angle.FRONT, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.CALM, dark.law.Arrests.Angle.LEFT, Prep.NONE, true, 0));
    /**
     * Stages a trial: the officer (and any helpers, filled in) posed round the player at a place whose layout calls for the
     * hold, the player prepared and wanted. The officer, or null when the town has no such place.
     */
    static Npc stageTrial(Trial tr, List<Npc> helpers) {
        Npc o = officerNear(g.player.x + 3, g.player.z);
        // helpers: officers nearby for a team hold or a pile (placed before the spot is judged, at the suspect's flank)
        for (Npc n : g.npcs) if (helpers.size() < tr.helpers && n != o && n.alive && n.watch() && !n.soldier) helpers.add(n);
        for (Npc n : g.npcs) if (n != o && !helpers.contains(n) && n.alive && n.watch() && n.distTo(g.player) < 10) { float[] away = CityChecks005.clearSpot(n.x + 40, n.z + 40, 2, 2); g.teleport(n, away[0], DevCity.FLOOR, away[1]); }
        prep(tr.prep);
        float[] at = null;
        if (tr.helpers == 0) at = spotFor(tr.kind, tr.surrender, tr.from, o);
        else {
            // open ground with officers at hand (a pile), or a tight spot with one (a team hold)
            for (int k = 0; k < 60 && at == null; k++) {
                float[] q = CityChecks005.clearSpot(g.player.x + 7 * (k % 7), g.player.z + 7 * (k / 7), tr.kind == dark.law.Arrests.Takedown.PILE ? 6 : 1, tr.kind == dark.law.Arrests.Takedown.PILE ? 6 : 1);
                pose(q[0], q[1], 0, tr.from, o);
                for (int h = 0; h < helpers.size(); h++) g.teleport(helpers.get(h), q[0] + (h == 0 ? 2.5f : -2.5f), DevCity.FLOOR, q[1] + 1.5f);
                if (c.arrests.choose(g.player, o, tr.surrender, false).kind == tr.kind) at = new float[]{q[0], q[1], 0};
            }
            if (at == null) at = spotFor(tr.kind, tr.surrender, tr.from, o);
        }
        if (at == null) return null;
        pose(at[0], at[1], at[2], tr.from, o);
        for (int h = 0; h < helpers.size(); h++) { Npc n = helpers.get(h); n.duty = null; n.hunt = null; g.ai.calm(n); g.teleport(n, at[0] + (h == 0 ? 2.5f : -2.5f), DevCity.FLOOR, at[1] + 1.5f); }
        prep(tr.prep);
        c.enforcement.devWanted(2);
        g.player.hp = g.player.maxHp(); g.player.restraint = 0;
        return o;
    }

    /**
     * A camera on someone, from the side first: the first of sixteen headings whose eye is in the open, sees them, and has
     * nobody standing within a metre of the line to them.
     */
    static float[] viewOf(rpg.actor.Actor p, float dist, float up) {
        for (int k = 0; k < 16; k++) {
            float sy = p.yaw + 0.85f + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * (float) (Math.PI / 8);   // a three-quarter view from the front first
            float cx = p.x - (float) Math.sin(sy) * dist, cy = p.y + up, cz = p.z - (float) Math.cos(sy) * dist;
            if (g.vox.solid((int) Math.floor(cx), (int) Math.floor(cy), (int) Math.floor(cz)) || !g.vox.clear(cx, cy, cz, p.x, p.y + 0.6f, p.z)) continue;
            if (p.tending != 0 && !g.vox.clear(cx, cy, cz, p.tendX, p.tendY + 0.1f, p.tendZ)) continue;
            boolean blocked = false;
            for (Npc n : g.npcs) {
                if (!n.alive || n.distTo(p) < 0.3f || n.distTo(p) > dist + 1) continue;
                float lx = p.x - cx, lz = p.z - cz, ll = (float) Math.hypot(lx, lz), tt = ((n.x - cx) * lx + (n.z - cz) * lz) / (ll * ll);
                if (tt > 0.05f && tt < 0.75f && Math.hypot(cx + lx * tt - n.x, cz + lz * tt - n.z) < 0.7f) { blocked = true; break; }
            }
            if (!blocked) return new float[]{cx, cy, cz, p.x, p.y + 0.6f, p.z};
        }
        float sy = p.yaw + 2.2f;
        return new float[]{p.x - (float) Math.sin(sy) * dist, p.y + up, p.z - (float) Math.cos(sy) * dist, p.x, p.y + 0.6f, p.z};
    }

    /** The streamlined version for residents: the same holds from the place, a struggle shown when they fight it. */
    static void npcTakedowns() {
        t.section("Arrest: contextual holds on residents");
        CityChecks.daytime();
        List<String> seen = new ArrayList<>();
        boolean walked = true, struggled = false, up = true;
        Npc o = officerNear(g.player.x + 3, g.player.z);
        float[] wallAt = spotFor(dark.law.Arrests.Takedown.WALL, true, dark.law.Arrests.Angle.BACK, o);
        float[] openAt = CityChecks005.clearSpot(g.player.x + 20, g.player.z + 20, 6, 6);
        for (int k = 0; k < 2; k++) {
            float[] at = k == 0 ? wallAt : openAt;
            if (at == null) { seen.add("no spot"); continue; }
            Npc s = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, at[0], at[1], 0);
            s.yaw = k == 0 ? at[2] : 0;
            o = officerNear(s.x - (float) -Math.sin(s.yaw) * 1.2f, s.z - (float) -Math.cos(s.yaw) * 1.2f);
            g.teleport(g.player, s.x + 5, DevCity.FLOOR, s.z + 5);
            t.frames(3);
            // the second runs for it first: a resident who fled is taken to the ground
            if (k == 1) s.goal = rpg.ai.Brain.Goal.FLEE;
            g.law.arrest(s, DevCity.CITY, o);
            s.arrestedUntil = g.state.minutes + 600;
            var e = c.arrests.escorts.get(s.id);
            String kind = e == null || e.staging == null ? "none" : e.staging.toString();
            boolean shot = false; float maxTilt = 0;
            for (int i = 0; i < 60 * 12 && e != null && e.stage.equals("CUFFING"); i++) {
                maxTilt = Math.max(maxTilt, s.proneTilt);
                if (s.struggle > 0.3f) struggled = true;
                if (!shot && i == 60 * 2) { shot = true; g.reviewCam = viewOf(s, 3.4f, 1.8f); t.shot("npc-takedown-" + k); g.reviewCam = null; }
                t.frames(1);
            }
            if (e == null || !e.stage.equals("WALKING") && !e.stage.equals("IN") && c.arrests.escorts.containsKey(s.id)) walked = false;
            if (s.proneTilt > 0.05f) up = false;
            seen.add(kind + " (lay " + String.format("%.2f", maxTilt) + ")");
            System.out.printf("    (takedown) resident %d: %s, then %s, standing %s%n", k + 1, kind, e == null ? "-" : e.stage, s.proneTilt <= 0.05f);
            c.arrests.reset();
            g.ai.discard(s);
        }
        t.need("a compliant resident by a wall is cuffed against it " + seen, !seen.isEmpty() && seen.get(0).startsWith("WALL"));
        t.need("a resident who ran is taken to the ground (tackled or dived on) and fights it", seen.size() > 1 && (seen.get(1).startsWith("TACKLE") || seen.get(1).startsWith("DIVE")) && struggled);
        t.need("they are up on their feet and walked off once cuffed", walked && up);
    }

    /** One star, standing still: cop walks up and puts hands on, no baton. */
    static void arrestOneStar() {
        t.section("Arrest: one star, the officer goes hands-on");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        g.ui.console.core.set("ai_ignore_player", "0");
        c.enforcement.devWanted(1);
        Npc o = officerNear(spot[0] + 4, spot[1] + 3);
        if (o == null) { t.need("an officer", false); return; }
        int started = c.arrests.takedownsStarted;
        float hp0 = g.player.hp;
        boolean took = false; String last = "", hitBy = "";
        List<String> trail = new ArrayList<>();
        for (int i = 0; i < 60 * 25 && !took; i++) {
            // only the officer who was put here: keep him on it
            if (o.fightTarget == 0 && o.hunt == null) { o.fightTarget = g.player.id; o.provokedBy = g.player.id; o.provokedUntil = g.time + 30; o.nextThink = 0; }
            float before = g.player.hp;
            t.frames(1);
            took = c.arrests.busy();
            if (g.player.hp < before - 0.01f) hitBy += String.format("%.1f%s ", before - g.player.hp, took ? "@hold" : "") + (g.actor(g.player.cs.lastAttacker) instanceof Npc h ? h.name : "?") + "(" + (h0(g.player.cs.lastAttacker)) + ") ";
            last = o.lastOutcome;
            var of = c.melee.of(o);
            String step = o.lastOutcome + (of != null && of.tech != null ? "/" + of.tech.id : "") + " *" + c.enforcement.stars();
            if (trail.isEmpty() || !trail.get(trail.size() - 1).equals(step)) trail.add(step);
        }
        System.out.println("    (arrest) officer trail: " + trail);
        float hpAtHold = g.player.hp;
        System.out.printf("    (arrest) one star: took hold %s, phase %s, officer '%s', d %.1f, hp %.1f -> %.1f at the hold, hits before it: %s%n", took, c.arrests.phase, last, o.distTo(g.player), hp0, hpAtHold, hitBy);
        t.need("at one star an officer in reach takes hold of the player (a takedown, not a beating)", took && c.arrests.takedownsStarted == started + 1);
        t.need("no blows on the way in", hpAtHold >= hp0 - 0.01f);
        // no struggle: the cuffs and the booking follow
        for (int i = 0; i < 60 * 20 && c.arrests.busy(); i++) t.frames(1);
        t.need("not resisted, it ends in custody", g.law.inCustody(g.player));
        t.need("booked: the stars are gone", !g.law.inCustody(g.player) || c.enforcement.stars() == 0);
        if (g.law.inCustody(g.player)) { c.law.release(); t.frames(10); }
        c.enforcement.devWanted(0);
    }

    /** Two stars, the player beaten down: the officer stops hitting and takes them. */
    static void arrestBeaten() {
        t.section("Arrest: two stars, a beaten player is taken in");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        g.ui.console.core.set("ai_ignore_player", "0");
        c.enforcement.devWanted(2);
        g.player.hp = Math.max(1, g.player.maxHp() * 0.3f);
        Npc o = officerNear(spot[0] + 2.5f, spot[1] + 1);
        if (o == null) { t.need("an officer", false); return; }
        int started = c.arrests.takedownsStarted;
        boolean took = false;
        for (int i = 0; i < 60 * 25 && !took; i++) {
            if (o.fightTarget == 0) { o.fightTarget = g.player.id; o.provokedBy = g.player.id; o.provokedUntil = g.time + 30; o.nextThink = 0; }
            t.frames(1);
            took = c.arrests.busy();
        }
        System.out.printf("    (arrest) beaten: took %s, officer '%s', hp %.0f/%.0f%n", took, o.lastOutcome, g.player.hp, (float) g.player.maxHp());
        t.need("a wanted player beaten down is taken hold of", took && c.arrests.takedownsStarted == started + 1);
        for (int i = 0; i < 60 * 20 && c.arrests.busy(); i++) t.frames(1);
        if (g.law.inCustody(g.player)) { c.law.release(); t.frames(10); }
        c.enforcement.devWanted(0);
    }

    /** A resident fighting an officer, worn down: cuffed, not beaten to death. */
    static void npcSubdued() {
        t.section("Arrest: a resident worn down in a fight with an officer is cuffed");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x + 20, g.player.z + 20, 6, 6);
        Npc s = CityChecks008.victim(spot[0], spot[1]);
        Npc o = officerNear(spot[0] + 1.2f, spot[1]);
        if (s == null || o == null) { t.need("a resident and an officer", false); return; }
        s.duty = null; g.teleport(s, spot[0], DevCity.FLOOR, spot[1]); if (!s.loaded) g.ai.reload(s);
        g.teleport(g.player, spot[0] + 8, DevCity.FLOOR, spot[1] + 8);
        // the resident has just swung at the officer and is spent
        s.hp = Math.max(1, s.maxHp() * 0.25f); s.cs.lastAttack = g.time;
        s.fightTarget = o.id; s.provokedBy = o.id; s.provokedUntil = g.time + 30;
        o.fightTarget = s.id; o.provokedBy = s.id; o.provokedUntil = g.time + 30; o.cs.lastAttacker = s.id; o.cs.lastHurt = g.time; o.nextThink = 0;
        int t0 = c.apprehension.takedowns;
        boolean cuffed = false;
        for (int i = 0; i < 60 * 20 && !cuffed; i++) { t.frames(1); cuffed = g.law.inCustody(s); }
        System.out.printf("    (arrest) resident: cuffed %s, takedowns %d -> %d, hp %.0f, alive %s, officer '%s'%n", cuffed, t0, c.apprehension.takedowns, s.hp, s.alive, o.lastOutcome);
        t.need("the officer takes the worn-down resident into custody, alive", cuffed && s.alive);
    }

    /** Knocked out in front of a cop: the cop cuffs them where they lie. */
    static void npcKnockedOut() {
        t.section("Arrest: a resident knocked out in a fight with an officer is cuffed");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x + 20, g.player.z - 20, 6, 6);
        Npc s = CityChecks008.victim(spot[0], spot[1]);
        Npc o = officerNear(spot[0] + 3, spot[1]);
        if (s == null || o == null) { t.need("a resident and an officer", false); return; }
        s.duty = null; g.teleport(s, spot[0], DevCity.FLOOR, spot[1]); if (!s.loaded) g.ai.reload(s);
        g.teleport(g.player, spot[0] + 8, DevCity.FLOOR, spot[1] + 8);
        s.fightTarget = o.id; s.cs.lastAttack = g.time;
        o.fightTarget = s.id; o.provokedBy = s.id; o.provokedUntil = g.time + 30;
        t.frames(5);
        c.consciousness.knockOut(s, o, 0.5f, 1, 0);
        boolean cuffed = false;
        for (int i = 0; i < 60 * 25 && !cuffed; i++) { t.frames(1); cuffed = g.law.inCustody(s); }
        System.out.printf("    (arrest) knocked out: cuffed %s, out %s, officer %.1f m '%s'%n", cuffed, c.consciousness.unconscious(s), o.distTo(s), o.lastOutcome);
        t.need("the officer cuffs a suspect knocked out in front of them", cuffed);
    }

    /** A suspect shot through the head is dead: nobody revives them to cuff them. */
    static void deadSuspect() {
        t.section("Police: a suspect killed outright is not revived for an arrest");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x - 20, g.player.z + 20, 6, 6);
        Npc s = CityChecks008.victim(spot[0], spot[1]);
        Npc o = officerNear(spot[0] + 3, spot[1]);
        if (s == null || o == null) { t.need("a resident and an officer", false); return; }
        s.duty = null; g.teleport(s, spot[0], DevCity.FLOOR, spot[1]); if (!s.loaded) g.ai.reload(s);
        g.teleport(g.player, spot[0] + 10, DevCity.FLOOR, spot[1] + 10);
        s.fightTarget = o.id; o.fightTarget = s.id; o.provokedBy = s.id; o.provokedUntil = g.time + 30;
        c.apprehension.takeHold(o, s);   // no grounds to cuff yet (fresh): opens nothing
        // a round through the head
        s.cs.lastRanged = true; s.cs.hitPart = 2; s.cs.hitAt = g.time;
        long treated0 = c.recovery.treated;
        g.combat.bleedOutNow(s);
        t.frames(5);
        boolean downed = c.recovery.isDowned(s), dead = !s.alive;
        boolean revived = false, cuffed = false;
        for (int i = 0; i < 60 * 30; i++) { t.frames(1); revived |= s.alive; cuffed |= g.law.inCustody(s); }
        System.out.printf("    (police) dead suspect: downed %s, dead %s, revived %s, cuffed %s, treated %d -> %d%n", downed, dead, revived, cuffed, treated0, c.recovery.treated);
        t.need("a head shot is death, not a downed window", dead && !downed);
        t.need("nobody brings them back to arrest them", !revived && !cuffed && !c.recovery.revivable(s));   // the count is the whole town's, other people get shot too
    }

    /** Dying ends the wanted response: stars to zero, no cop still swinging, and it doesn't snap back at the hospital. */
    static void deathClearsWanted() {
        t.section("Wanted: death clears the response");
        CityChecks.daytime();
        g.ui.console.core.set("ai_ignore_player", "0");
        c.enforcement.devWanted(2);
        Npc o = officerNear(g.player.x + 3, g.player.z + 3);
        if (o != null) { o.fightTarget = g.player.id; o.provokedBy = g.player.id; o.provokedUntil = g.time + 30; }
        int before = c.enforcement.stars();
        c.enforcement.recovered(c.me);
        t.frames(60 * 5);
        int after = c.enforcement.stars();
        boolean swinging = false; for (Npc n : g.npcs) if (n.watch() && n.fightTarget == g.player.id) swinging = true;
        System.out.printf("    (wanted) death: stars %d -> %d, officers on the player %s%n", before, after, swinging);
        t.need("after death the stars are zero and stay zero for a while", before > 0 && after == 0);
        t.need("no officer is still fighting the player", !swinging);
        c.enforcement.devWanted(0);
    }

    /** Search runs out: the tier stays as red heat. At six stars the search running out changes nothing. */
    static void wantedHeat() {
        t.section("Wanted: heat keeps the tier, six stars stays locked");
        CityChecks.daytime();
        g.ui.console.core.set("ai_ignore_player", "1");   // nobody can re-acquire the player
        try {
            c.enforcement.devWanted(3);
            t.frames(5);
            for (var in : c.enforcement.incidents.values()) if (in.links.containsKey(c.me) && in.stars > 0) {
                in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING; in.searchUntil = g.time - 1;
                var l = in.links.get(c.me); if (l.stage.ordinal() < dark.law.Enforcement.Stage.CONFIRMED.ordinal()) l.stage = dark.law.Enforcement.Stage.CONFIRMED;
            }
            t.frames(30);
            int[] h = c.enforcement.hud();
            var ph = dark.law.Enforcement.Phase.values()[h[1]];
            System.out.printf("    (wanted) after the search: %d %s%n", h[0], ph);
            t.need("a search that runs out leaves heat at the same tier (red, nobody responding)", ph == dark.law.Enforcement.Phase.RESIDUAL && h[0] == 3);
            dark.law.Enforcement.Incident hot = null;
            for (var in : c.enforcement.incidents.values()) if (in.links.containsKey(c.me) && in.retained > 0) hot = in;
            t.need("heat lasts an hour a star", hot != null && Math.abs(hot.heatUntil - g.state.minutes - 180) < 5);
            if (hot != null) { hot.heatUntil = g.state.minutes - 1; t.frames(30); }
            System.out.printf("    (wanted) after the heat ran out: phase %s, case %s%n", c.enforcement.phase(), hot == null ? "-" : hot.pursuit);
            t.need("when the heat runs out the stars go, a named case stays dormant", c.enforcement.phase() != dark.law.Enforcement.Phase.RESIDUAL && hot != null && hot.pursuit == dark.law.Enforcement.Pursuit.DORMANT);
            c.enforcement.devWanted(0);
            c.enforcement.devWanted(6);
            t.frames(5);
            for (var in : c.enforcement.incidents.values()) if (in.links.containsKey(c.me) && in.stars > 0) { in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING; in.searchUntil = g.time - 1; }
            t.frames(60 * 3);
            System.out.printf("    (wanted) six stars after the search ran out: %d%n", c.enforcement.stars());
            t.need("six stars does not drop when the search runs out", c.enforcement.stars() == 6);
            c.enforcement.recovered(c.me);
            t.frames(10);
            t.need("death ends the six-star lock and the heat", c.enforcement.stars() == 0 && c.enforcement.hud()[1] != dark.law.Enforcement.Phase.RESIDUAL.ordinal());
        } finally { g.ui.console.core.set("ai_ignore_player", "0"); c.enforcement.devWanted(0); }
    }

    /** Quick asserts for this round's one-line bug fixes. */
    static void fixesBatch() {
        t.section("Fixes: weapon behind the back, K9 allies, crouch binding");
        CityChecks.daytime();
        // a draw behind someone's back goes unnoticed
        float[] spot = CityChecks005.clearSpot(g.player.x + 15, g.player.z - 15, 5, 5);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]);
        Npc v = CityChecks008.victim(spot[0], spot[1] - 2.5f);
        if (v != null) {
            v.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.STANDOFF, 0, spot[0], spot[1] - 2.5f, 0, false, g.time + 10, "standing about");
            g.teleport(v, spot[0], DevCity.FLOOR, spot[1] - 2.5f);
            v.yaw = v.wantYaw = 0;   // facing -z: back to the player
            t.frames(20);
            boolean sees = g.ai.canSee(v, g.player);
            float seen0 = v.armsSeen;
            g.ai.arms.shown(g.player, rpg.ai.Arms.Kind.DRAW);
            t.frames(5);
            System.out.printf("    (fix) behind the back: can see %s, arms seen %.2f -> %.2f, goal %s%n", sees, seen0, v.armsSeen, v.goal);
            t.need("a weapon drawn behind someone's back goes unnoticed", sees || v.armsSeen == seen0);
            v.duty = null;
        } else t.need("a resident to stand there", false);
        // the K9 is on the officers' side
        rpg.animal.Animal dog = null;
        for (var a : g.animals.all()) if (rpg.ai.AiSystem.k9(a)) { dog = a; break; }
        Npc cop = null; for (Npc n : g.npcs) if (n.watch() && n.alive) { cop = n; break; }
        if (dog != null && cop != null) t.need("officers and their K9 are allies", rpg.ai.AiSystem.alliedWatch(cop, dog) && rpg.ai.AiSystem.alliedWatch(dog, cop));
        else System.out.println("    (fix) no K9 on duty to check");
        // nor does one department shoot at another
        Npc other = null; if (cop != null) for (Npc n : g.npcs) if (n.watch() && n.alive && !n.homeJurisdiction.equals(cop.homeJurisdiction)) { other = n; break; }
        t.need("officers of different departments are allies", other != null && rpg.ai.AiSystem.alliedWatch(cop, other) && rpg.ai.AiSystem.alliedWatch(other, cop));
        // a preferences file that traded Crouch onto Turn Around's chord loads back to Left Control
        int ctrlS = 83 | (2 << 16);
        var prefs = rpg.Preferences.from(java.util.Map.of("version", 4, "keys", java.util.Map.of("CROUCH", rpg.Preferences.Action.QUICK_TURN.defaultKey, "QUICK_TURN", ctrlS)));
        System.out.printf("    (fix) crouch %d (want %d), turn around %d (want %d)%n", prefs.keys.get(rpg.Preferences.Action.CROUCH), rpg.Preferences.Action.CROUCH.defaultKey, prefs.keys.get(rpg.Preferences.Action.QUICK_TURN), rpg.Preferences.Action.QUICK_TURN.defaultKey);
        t.need("crouch comes back to Left Control", prefs.keys.get(rpg.Preferences.Action.CROUCH) == rpg.Preferences.Action.CROUCH.defaultKey);
        t.need("turn around comes back to its default", prefs.keys.get(rpg.Preferences.Action.QUICK_TURN) == rpg.Preferences.Action.QUICK_TURN.defaultKey);
    }

    private static String h0(long id) { return g.actor(id) instanceof Npc n && n.main() != null && !n.sheathed ? n.main().id : "fists"; }

    static Npc officerNear(float x, float z) {
        Npc o = g.actor(dark.ai.Residents.id("officer")) instanceof Npc n ? n : null;
        if (o == null) return null;
        // some other section got them shot. a dead officer arrests nobody, and every takedown got skipped without a fucking peep
        if (!o.alive) g.ai.recoverDowned(o, x, DevCity.FLOOR, z);
        o.duty = null; o.hunt = null; o.fightTarget = 0; o.cs.staggered = 0; g.ai.calm(o);
        g.teleport(o, x, DevCity.FLOOR, z); o.nextThink = 0;
        return o;
    }
    /** A review camera on the player and whoever has hold of them, from the front quarter. */
    static void lookAtPlayer() {
        var p = g.player;
        float fx = (float) -Math.sin(p.yaw), fz = (float) -Math.cos(p.yaw), rx = (float) Math.cos(p.yaw), rz = (float) -Math.sin(p.yaw);
        g.reviewCam = new float[]{p.x + fx * 3.2f + rx * 1.6f, p.y + 1.7f, p.z + fz * 3.2f + rz * 1.6f, p.x, p.y + 1.0f, p.z};
    }

    /**
     * The arrest's resistance window, mashed (gamefixes: the arrest and resistance mechanic): the officer closes, takes hold
     * from behind, the window opens on F; pressed fast enough the player breaks free - the officer staggered, the pursuit
     * back on, a star more - and the struggle is in the body while it lasts.
     */
    static void arrestResist() {
        int before = c.arrests.brokeFree;
        t.section("Arrest: resisting by mashing F");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        c.enforcement.devWanted(2);
        int stars0 = c.enforcement.stars();
        Npc o = officerNear(spot[0] + 3, spot[1] + 3);
        if (o == null) { t.need("an officer to make the arrest", false); return; }
        g.ui.console.core.set("ai_ignore_player", "0");
        c.arrests.player(o, false);
        boolean grappled = false, window = false, struggled = false, locked = true, shotRes = false;
        float maxStruggle = 0;
        double pressAt = 0;
        for (int i = 0; i < 60 * 15 && c.arrests.busy(); i++) {
            var ph = c.arrests.phase;
            grappled |= ph == dark.law.Arrests.Phase.GRAPPLE;
            if (ph == dark.law.Arrests.Phase.RESIST) {
                window = true;
                if (g.time >= pressAt) { c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); pressAt = g.time + 0.11; }
                g.controller.in.mainDown = i % 2 == 0;   // trying to swing as well: locked out
                if (g.player.cs.phase != rpg.actor.Actor.Combat.Phase.IDLE) locked = false;
                maxStruggle = Math.max(maxStruggle, g.player.struggle);
                if (g.player.struggle > 0.6f && !shotRes) { shotRes = true; lookAtPlayer(); t.shot("arrest-resisting"); }
            }
            struggled |= g.player.struggle > 0.5f;
            t.frames(1);
        }
        g.controller.in.mainDown = false; g.reviewCam = null;
        int stars1 = c.enforcement.stars();
        System.out.printf("    (stress) resist: grapple %s window %s, struggle peak %.2f, broke free %d, stars %d -> %d, officer staggered %.1f, difficulty x%.2f, law %s%n",
                grappled, window, maxStruggle, c.arrests.brokeFree, stars0, stars1, o.cs.staggered, c.arrests.coefficient, c.law.state);
        t.need("the officer takes hold before the window opens", grappled && window);
        t.need("the struggle shows in the body while F is mashed", struggled);
        t.need("weapons and blows are locked out while held", locked);
        t.need("mashing fast enough breaks the hold: free, the pursuit on, a star more", c.arrests.brokeFree == before + 1 && c.law.state == dark.law.CityLaw.State.FREE && stars1 == Math.min(6, stars0 + 1) && g.player.restraint == 0);
        c.enforcement.devWanted(0);
    }

    /** No input in the window (or compliance): the cuffs go on and the booking follows; surrender takes the same path. */
    static void arrestComply() {
        t.section("Arrest: no resistance, then surrender");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        c.enforcement.devWanted(2);
        Npc o = officerNear(spot[0] + 2, spot[1] - 2);
        if (o == null) { t.need("an officer to make the arrest", false); return; }
        c.arrests.player(o, true);
        boolean cuffShot = false, cuffed = false; float framed = 0;
        for (int i = 0; i < 60 * 15 && c.arrests.busy(); i++) {
            if (c.arrests.phase == dark.law.Arrests.Phase.CUFFING) { cuffed = true; if (!cuffShot) { cuffShot = true; t.frames(10); framed = c.arrests.framing; t.shot("arrest-cuffed-player-camera"); lookAtPlayer(); t.frames(10); t.shot("arrest-cuffed"); } }
            t.frames(1);
        }
        g.reviewCam = null;
        t.need(String.format("the camera turns round to frame the hold side-on (%.2f)", framed), framed > 0.5f);
        System.out.printf("    (stress) comply: cuffed %s, law %s, cell %d, restraint %d, ended %s%n", cuffed, c.law.state, c.law.cell, g.player.restraint, c.arrests.lastEnd);
        t.need("surrendering, with no struggle, the cuffs go on and the booking follows", cuffed && c.law.state == dark.law.CityLaw.State.INCARCERATED && g.player.restraint == 0);
        c.law.release();
    }

    /**
     * Anyone else arrested is cuffed where they stand and walked by the officer to a cell (gamefixes): the walk is real (the
     * prisoner leads, the officer at their shoulder), the cell door opened and locked behind them, and a second prisoner
     * goes to another cell while one is free.
     */
    static void escortToCell() {
        t.section("Arrest: walked to a cell");
        CityChecks.daytime();
        var station = DevCity.place("police");
        float[] rel = station.point("release");
        List<Integer> cells = new ArrayList<>();
        int walked0 = c.arrests.walkedIn;
        boolean shotWalk = false; boolean shotStall = false;
        for (int k = 0; k < 2; k++) {
            float[] spot = CityChecks005.clearSpot(rel[0], rel[2] + 2, 3, 3);
            Npc s = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0], spot[1], 0);
            Npc o = officerNear(spot[0] + 1.2f, spot[1]);
            if (o == null) { t.need("an officer to make the arrest", false); return; }
            g.teleport(g.player, spot[0] + 4, DevCity.FLOOR, spot[1] + 4);
            t.frames(5);
            g.law.arrest(s, DevCity.CITY, o);
            s.arrestedUntil = g.state.minutes + 600;
            var e = c.arrests.escorts.get(s.id);
            boolean cuffedShown = false;
            float sx = s.x, sz = s.z;
            for (int i = 0; i < 60 * 120 && c.arrests.escorts.containsKey(s.id); i++) {
                if (e != null && e.stage.equals("CUFFING") && s.restraint == rpg.actor.Actor.CUFFED && !cuffedShown) { cuffedShown = true; if (k == 0) { g.reviewCam = new float[]{s.x + 2.5f, s.y + 1.7f, s.z + 2.5f, s.x, s.y + 1, s.z}; t.shot("escort-cuffing"); g.reviewCam = null; } }
                if (k == 0 && !shotWalk && e != null && e.stage.equals("WALKING") && g.time - e.since > 3) { shotWalk = true; g.reviewCam = new float[]{s.x + 3, s.y + 1.8f, s.z + 3, s.x, s.y + 1, s.z}; t.shot("escort-walking"); g.reviewCam = null; }
                if (e != null && !shotStall && g.time - e.progressAt() > 20) { shotStall = true; g.reviewCam = new float[]{s.x + 4, s.y + 6, s.z + 4, s.x, s.y + 0.5f, s.z}; t.shot("escort-stalled-" + k); g.reviewCam = null;
                    System.out.printf("    (stress) stalled: suspect (%.1f, %.1f) yaw %.2f legs %s goal (%.1f, %.1f) officer (%.1f, %.1f) %s%n", s.x, s.z, s.yaw, s.legs != null, s.duty == null ? 0 : s.duty.x, s.duty == null ? 0 : s.duty.z, o.x, o.z, s.lastOutcome); }
                if (k == 0 && e != null && i % 300 == 0) System.out.printf("    (trace) %.0f s: suspect (%.1f, %.1f) %s / officer (%.1f, %.1f) %s, lag %.1f, %s%n", g.time, s.x, s.z, s.lastOutcome, o.x, o.z, o.lastOutcome, s.distTo(o), e.trace());
                // the player tags along so the walk stays in sight
                if (g.player.distTo(s) > 9) { float[] back = CityChecks005.clearSpot(s.x + (float) Math.sin(s.yaw) * 5, s.z + (float) Math.cos(s.yaw) * 5, 1, 1); g.teleport(g.player, back[0], DevCity.FLOOR, back[1]); }
                t.frames(1);
            }
            int cell = c.arrests.cellOf.getOrDefault(s.id, -1);
            cells.add(cell);
            float[] cp = station.point("cell" + Math.max(1, cell));
            var door = dark.world.CityFixtures.DOORS.get("police/Cell " + cell + " door");
            System.out.printf("    (stress) escort %d: %s, cell %d, walked %.1f m, in the cell %.2f m from its middle, door %s; %s%n", k + 1, e == null ? "placed directly" : e.stage, cell,
                    Math.hypot(s.x - sx, s.z - sz), Math.hypot(s.x - cp[0], s.z - cp[2]), door == null ? "none" : (door.locked ? "locked" : "unlocked") + (door.open ? " open" : " shut"), c.arrests.log.isEmpty() ? "" : c.arrests.log.get(c.arrests.log.size() - 1));
            if (k == 0) {
                t.need("the cuffs go on where the suspect stands, shown", cuffedShown);
                t.need("the officer walks them in to the cell (not a teleport)", c.arrests.walkedIn == walked0 + 1 && Math.hypot(s.x - cp[0], s.z - cp[2]) < 1.2);
                t.need("the cell is shut and locked behind them", door != null && door.locked && !door.open);
                g.reviewCam = new float[]{cp[0] + 4, DevCity.FLOOR + 1.7f, cp[2] + 1, cp[0], DevCity.FLOOR + 1, cp[2]};
                t.shot("escort-in-cell"); g.reviewCam = null;
            }
        }
        t.need("a second prisoner gets a cell of their own while one is free " + cells, cells.size() == 2 && cells.get(0) > 0 && !cells.get(0).equals(cells.get(1)));
    }

    /**
     * One arrest of the player from a standing start with a given mash rate (presses a second; 0 none), and an optional
     * interruption; returns the outcome ("broke free", "booked", "aborted", "running") and leaves the player free.
     */
    static String arrestOnce(float rate, int extraOfficers, java.util.function.Consumer<Npc> during, float[] coefficient) {
        CityChecks.daytime();
        g.player.hp = g.player.maxHp(); g.player.restraint = 0;
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        c.enforcement.devWanted(2);
        Npc o = officerNear(spot[0] + 2, spot[1] + 2);
        // nobody else close unless asked for: the odds are the scene's, not whoever drifted over from the last one
        for (Npc n : g.npcs) if (n != o && n.alive && n.watch() && n.distTo(g.player) < 12) { n.duty = null; n.hunt = null; float[] away = CityChecks005.clearSpot(n.x + 40, n.z + 40, 2, 2); g.teleport(n, away[0], DevCity.FLOOR, away[1]); }
        List<Npc> more = new ArrayList<>();
        for (Npc n : g.npcs) if (more.size() < extraOfficers && n != o && n.alive && n.watch() && !n.soldier) more.add(n);
        for (int k = 0; k < more.size(); k++) { Npc n = more.get(k); n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CORDON, 0, spot[0] - 2 - k, spot[1] + 3, 0, false, g.time + 60, "backing up"); g.teleport(n, spot[0] - 2 - k, DevCity.FLOOR, spot[1] + 3); n.hunt = null; n.fightTarget = 0; }
        int free0 = c.arrests.brokeFree, booked0 = c.arrests.cuffed;
        c.arrests.player(o, false);
        double next = 0; boolean interrupted = false;
        for (int i = 0; i < 60 * 20 && c.arrests.busy(); i++) {
            if (c.arrests.phase == dark.law.Arrests.Phase.RESIST) {
                if (coefficient != null) coefficient[0] = c.arrests.coefficient;
                if (rate > 0 && g.time >= next) { c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); next = g.time + 1 / rate; }
                if (during != null && !interrupted && g.time - c.arrests.phaseAt > 1) { interrupted = true; during.accept(o); }
            }
            t.frames(1);
        }
        String out = c.arrests.busy() ? "running" : c.arrests.brokeFree > free0 ? "broke free" : c.law.state == dark.law.CityLaw.State.INCARCERATED ? "booked" : c.arrests.cuffed > booked0 ? "cuffed, not booked" : "aborted";
        boolean clean = g.player.restraint == 0 && g.player.cs.heldT <= 0.01f && !c.klasp.qte.active();
        if (!clean) out += " (left restrained)";
        if (c.law.state == dark.law.CityLaw.State.INCARCERATED) c.law.release();
        c.enforcement.devWanted(0);
        for (Npc n : more) { n.duty = null; }
        if (o.alive) { o.duty = null; g.ai.calm(o); o.cs.staggered = 0; }
        t.frames(10);
        return out;
    }

    /**
     * The resistance window under stress (gamefixes: the arrest mechanic must work): mash rates from none to frantic give a
     * clean threshold (slow fails, fast breaks free, never the other way round); more officers and repeated attempts make
     * it harder; the hold broken by the officer going down frees the player with every control back; running from the
     * approach counts as resisting.
     */
    static void arrestStress() {
        t.section("Arrest stress: rates, odds and interruptions");
        float[] rates = {0, 1.5f, 3, 4.5f, 6, 8, 11};
        List<String> outs = new ArrayList<>();
        for (float r : rates) { c.arrests.attempts = 0; outs.add(arrestOnce(r, 0, null, null)); }
        System.out.println("    (stress) presses a second -> outcome: " + java.util.stream.IntStream.range(0, rates.length).mapToObj(i -> rates[i] + "=" + outs.get(i)).toList());
        int firstFree = outs.indexOf("broke free");
        boolean monotonic = firstFree > 0;
        for (int i = 0; i < outs.size(); i++) if (firstFree >= 0 && (i < firstFree ? !outs.get(i).equals("booked") : !outs.get(i).equals("broke free"))) monotonic = false;
        t.need("no input is cuffed and booked; a frantic mash breaks free", outs.get(0).equals("booked") && outs.get(outs.size() - 1).equals("broke free"));
        t.need("the threshold is clean: every rate below it booked, every rate above it free", monotonic);
        t.need("a lazy tap is not enough (1.5 a second is booked)", outs.get(1).equals("booked"));
        // the odds: alone vs three officers close, and a second attempt
        dark.law.Arrests A = c.arrests;
        float[] alone = {0}, crowd = {0}, again = {0};
        A.attempts = 0; arrestOnce(11, 0, null, alone);
        arrestOnce(11, 0, null, again);
        A.attempts = 0; arrestOnce(11, 3, null, crowd);
        System.out.printf("    (stress) difficulty: alone x%.2f, three officers close x%.2f, a second attempt x%.2f%n", alone[0], crowd[0], again[0]);
        t.need("officers close make it harder to break free", crowd[0] > alone[0]);
        t.need("each attempt makes the next harder", again[0] > alone[0]);
        // the officer goes down mid-hold: free, all controls back
        String hit = arrestOnce(0, 0, o -> { o.cs.staggered = 2; }, null);
        System.out.println("    (stress) officer staggered mid-hold -> " + hit);
        t.need("the hold broken from outside frees the player with the controls back", hit.equals("aborted"));
        // running from the approach
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]);
        c.enforcement.devWanted(2);
        int s0 = c.enforcement.stars();
        Npc o = officerNear(spot[0] + 6, spot[1] + 6);
        o.cs.staggered = 0;
        c.arrests.player(o, false);
        t.frames(2);
        float[] far = CityChecks005.clearSpot(spot[0] - 16, spot[1] - 16, 3, 3);
        g.teleport(g.player, far[0], DevCity.FLOOR, far[1]);
        for (int i = 0; i < 60 && c.arrests.busy(); i++) t.frames(1);
        System.out.printf("    (stress) ran from the approach: busy %s, stars %d -> %d%n", c.arrests.busy(), s0, c.enforcement.stars());
        t.need("running from an officer closing in to cuff counts as resisting (a star more)", !c.arrests.busy() && c.enforcement.stars() == Math.min(6, s0 + 1));
        c.enforcement.devWanted(0);
    }

    /**
     * Escorts under load: five arrests near the station in a row. The first three get a cell each, the rest share the least
     * crowded; every prisoner ends in a cell, nobody stays cuffed, every officer is freed. An arrest far from the player is
     * not walked step by step: the prisoner is put in a cell.
     */
    static void escortStress() {
        t.section("Escort stress: five prisoners, three cells");
        CityChecks.daytime();
        var station = DevCity.place("police");
        float[] rel = station.point("release");
        List<Npc> held = new ArrayList<>(); List<Npc> officers = new ArrayList<>();
        Npc[] cops = g.npcs.stream().filter(n -> n.alive && n.watch() && !n.soldier && n.loaded).limit(5).toArray(Npc[]::new);
        if (cops.length < 2) { t.need("officers for the escorts", false); return; }
        double start = g.time;
        for (int k = 0; k < 5; k++) {
            float[] spot = CityChecks005.clearSpot(rel[0] + (k % 3) * 2 - 2, rel[2] + 3 + (k / 3) * 2, 2, 2);
            Npc s = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0], spot[1], 0);
            Npc o = cops[k % cops.length];
            o.duty = null; o.hunt = null; o.fightTarget = 0; g.ai.calm(o);
            g.teleport(o, spot[0] + 1, DevCity.FLOOR, spot[1]);
            g.teleport(g.player, spot[0] + 5, DevCity.FLOOR, spot[1] + 5);
            t.frames(3);
            g.law.arrest(s, DevCity.CITY, o);
            s.arrestedUntil = g.state.minutes + 600;
            held.add(s); officers.add(o);
            // the next arrest a little later, while the first walks are under way
            for (int i = 0; i < 60 * 4; i++) t.frames(1);
        }
        for (int i = 0; i < 60 * 240 && !c.arrests.escorts.isEmpty(); i++) {
            // keep the player near the station so the walks stay in sight
            if (i == 0) { float[] watch = CityChecks005.clearSpot(rel[0] + 9, rel[2] + 9, 1, 1); g.teleport(g.player, watch[0], DevCity.FLOOR, watch[1]); }
            t.frames(1);
        }
        java.util.Map<Integer, Integer> perCell = new java.util.TreeMap<>();
        int inCells = 0, cuffed = 0, busyCops = 0;
        for (Npc s : held) {
            int cell = c.arrests.cellOf.getOrDefault(s.id, -1);
            perCell.merge(cell, 1, Integer::sum);
            if (dark.law.Custody.inBlock(s.x, s.z)) inCells++;
            if (s.restraint != 0) cuffed++;
        }
        for (Npc o : officers) if (o.duty != null && o.duty.kind == rpg.ai.Duty.Kind.ESCORT) busyCops++;
        System.out.printf("    (stress) %.0f s: cells %s, in the block %d of %d, still cuffed %d, officers still escorting %d, walked in %d, placed %d; %s%n",
                g.time - start, perCell, inCells, held.size(), cuffed, busyCops, c.arrests.walkedIn, c.arrests.placedDirect, c.arrests.log.subList(Math.max(0, c.arrests.log.size() - 5), c.arrests.log.size()));
        t.need("every escort finishes within four minutes", c.arrests.escorts.isEmpty());
        t.need("every prisoner ends in the cell block", inCells == held.size());
        t.need("the three cells each get one before any is shared", perCell.size() == 3 && perCell.values().stream().allMatch(v -> v >= 1 && v <= 2));
        t.need("nobody is left cuffed in a cell, and every officer is freed", cuffed == 0 && busyCops == 0);
        t.need("most of them are walked in rather than placed", c.arrests.walkedIn >= 3);
        // far from the player: put in a cell, not simulated
        int placed0 = c.arrests.placedDirect;
        float[] farSpot = CityChecks005.clearSpot(rel[0] + 140, rel[2] + 140, 3, 3);
        Npc s = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, farSpot[0], farSpot[1], 0);
        g.teleport(cops[0], farSpot[0] + 1, DevCity.FLOOR, farSpot[1]);
        t.frames(3);
        g.law.arrest(s, DevCity.CITY, cops[0]); s.arrestedUntil = g.state.minutes + 600;
        for (int i = 0; i < 60 * 3; i++) t.frames(1);
        t.need("an arrest out of the player's sight puts the prisoner straight in a cell", c.arrests.placedDirect > placed0 && dark.law.Custody.inBlock(s.x, s.z));
        for (Npc h : held) { h.arrestedUntil = g.state.minutes; }
        s.arrestedUntil = g.state.minutes;
        t.frames(30);
        held.add(s);
        for (Npc h : held) g.ai.discard(h);
    }
}
