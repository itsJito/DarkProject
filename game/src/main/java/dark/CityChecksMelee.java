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
 * Fists (A45): every technique thrown at a sparring partner, framed side-on and shot at its contact,
 * graded by MotionQa; combinations from real presses; a timed guard opening a counter; ground strikes at someone down; and
 * two residents fighting through the same controller. Every fighting animation is graded by MotionQa. CITY_ONLY=fists.
 */
final class CityChecksMelee {
    private CityChecksMelee() {}

    static Npc partner;
    private static float[] ring;

    /** Nobody fights in his underpants. Not on film. */
    static void dressed() {
        String[][] kit = {{"tee_white", "top"}, {"jeans_blue", "legs"}, {"sneakers_white", "shoes"}};
        for (String[] k : kit) if (c.wardrobe.worn(k[1]) == null) { var line = c.wardrobe.shop.get(k[0]); c.wardrobe.wear(c.wardrobe.garments.stream().filter(x -> x.sku.equals(k[0])).findFirst().orElseGet(() -> c.wardrobe.add(k[0], line.name, k[1], line.index, line.color, "film"))); }
    }
    /** The player and a sparring partner squared up on open ground, the partner still (no AI), the camera side-on. */
    static void squareUp(float gap) {
        var p = g.player;
        // Reuse a clear ring for each bout. Repeated offsets eventually went through a wall.
        if (ring == null) ring = CityChecks005.clearSpot(p.x, p.z, 4, 4);
        float[] spot = ring;
        g.teleport(p, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        p.yaw = 0; p.sheathed = false; dressed();
        if (partner == null || !partner.alive) partner = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0], spot[1] - gap, 0);
        // whoever wandered in stands there like a post once the AI's off, shoving both fighters sideways
        if (g.animals != null) for (var a : g.animals.all()) if (a.alive && Math.hypot(a.x - spot[0], a.z - spot[1]) < 5) {
            float[] out = CityChecks005.clearSpot(spot[0] - 14, spot[1] + 14, 1, 1);
            g.teleport(a, out[0], DevCity.FLOOR, out[1]);
        }
        for (Npc n : g.npcs) if (n != partner && n.alive && Math.hypot(n.x - spot[0], n.z - spot[1]) < 5) {
            float[] out = CityChecks005.clearSpot(spot[0] + 14, spot[1] + 14, 1, 1);
            g.teleport(n, out[0], DevCity.FLOOR, out[1]);
        }
        partner.duty = null; partner.hunt = null; g.ai.calm(partner);
        g.teleport(partner, spot[0], DevCity.FLOOR, spot[1] - gap);
        partner.yaw = (float) Math.PI; partner.wantYaw = partner.yaw;
        partner.hp = partner.maxHp(); p.hp = p.maxHp(); p.stamina = p.maxStamina(); partner.stamina = partner.maxStamina();
        g.reviewCam = new float[]{spot[0] + 3.2f, DevCity.FLOOR + 1.5f, spot[1] - gap / 2, spot[0], DevCity.FLOOR + 1.1f, spot[1] - gap / 2};
    }

    /** Who got shoved off their mark, and everything close enough to have done it. */
    private static void jostled(float gap, float ideal) {
        StringBuilder near = new StringBuilder();
        for (Npc n : g.npcs) if (n != partner && Math.hypot(n.x - ring[0], n.z - ring[1]) < 3) near.append(String.format(" %s (%.1f,%.1f alive %b loaded %b ragdoll %d)", n.name, n.x, n.z, n.alive, n.loaded, n.ragdoll));
        if (g.animals != null) for (var a : g.animals.all()) if (Math.hypot(a.x - ring[0], a.z - ring[1]) < 3) near.append(String.format(" %s (%.1f,%.1f alive %b)", a.species, a.x, a.z, a.alive));
        System.out.printf("    (diag) gap %.2f for %.2f; ring %.2f,%.2f player %.2f,%.2f partner %.2f,%.2f; near:%s%n", gap, ideal, ring[0], ring[1], g.player.x, g.player.z, partner.x, partner.z, near);
    }
    /** The limits a striker is held to: a fast, snapping action, so a high pop allowance, but clean of walls and joints. */
    static MotionQa.Limits striker() { return new MotionQa.Limits().pop(1400).clip(0.02f).torso(0.03f).life(0.1f); }
    /** The one struck: reeling or knocked off their feet (lying gets the takedown's allowances). */
    static MotionQa.Limits struck(boolean lying) { return new MotionQa.Limits().pop(lying ? 1600 : 1100).clip(lying ? 0.15f : 0.03f).knee(lying ? 1 : 0.03f).torso(0.03f).life(lying ? 0.05f : 0); }
    static void grade(MotionQa.Track tr, List<String> faults) { var r = tr.report(); if (!r.ok()) faults.add(tr.name + " " + r.faults); }

    /** Chris: one punch at a time, from the side and from behind the player's shoulder, then two strangers left to it. CITY_ONLY=fightFilm */
    static void fightFilm() {
        t.section("Melee: the basic exchange on film"); CityChecks.daytime(); CityChecks004.fresh(); ring = null; Melee m = c.melee;
        String only = System.getenv().getOrDefault("FIGHT_VIEWS", "side,player,npcs");
        for (String view : new String[]{"side", "player"}) if (only.contains(view)) {
            g.ui.console.core.set("ai_disabled", "1");
            for (String beat : System.getenv().getOrDefault("FIGHT_BEATS", view.equals("side") ? "jab,heavy,drop" : "jab,heavy,block,taken,dodge,answer,push,drop").split(",")) {
                squareUp(1.15f); frame(view); t.frames(30); boolean theirs = beat.startsWith("taken") || beat.equals("dodge") || beat.equals("answer"), push = beat.equals("push"); if (push) g.teleport(partner, ring[0], DevCity.FLOOR, ring[1] - 1.28f); int slips = m.evades;
                m.focus(g.player, 0); t.frames(10); t.reel.roll(beat + " " + view); t.frames(12);
                var a = theirs ? partner : g.player; var v = theirs ? g.player : partner; float hp = v.hp, gap = a.distTo(v);
                var tr = t.motion.track(beat + " " + view + " striker", a, striker()); var tv = t.motion.track(beat + " " + view + " struck", v, struck(false));
                if (beat.equals("block")) { m.fighter(v).target = a.id; for (int i = 0; i < 20; i++) { m.focus(g.player, 0); m.guard(v, true); t.frames(1); } }   // a player squaring up doesn't look away for a third of a second first
                if (beat.equals("drop")) m.fighter(v).balance = 5;
                t.reel.mark(beat); boolean threw = push ? m.opener(a, v) : m.force(a, v, Techniques.byId(beat.contains("heavy") || beat.equals("drop") ? "overhand" : theirs || beat.equals("block") ? "cross" : "jab"));
                Melee.Fighter f = m.of(a); double at = g.time; boolean on = false;
                float hit = 0; int tokens = 0; float near = 9, tightest = 9, fx = -(float) Math.sin(a.yaw), fz = -(float) Math.cos(a.yaw), offLine = 0; for (int i = 0; i < (beat.equals("drop") ? 330 : 100); i++) {
                    if (!on && m.strikeNow(a) instanceof float[] w && v.posePts != null) { int h = astratto.bridge.AstrattoNative.RD_HEAD * 3; near = Math.min(near, (float) Math.hypot(w[0] - v.posePts[h] - v.x + v.poseX, w[2] - v.posePts[h + 2] - v.z + v.poseZ)); }
                    if (beat.equals("block")) m.guard(v, true);
                    if ((beat.equals("dodge") || beat.equals("answer")) && i == 4) m.evade(v, 1, 0);
                    // slip it and hit him back. further out than it was, so prove he can still reach
                    if (beat.equals("answer") && i == 22) { hit = a.hp; tokens = m.counters; m.attack(v, false, v.yaw, 0, 0); }
                    t.frames(1); double since = g.time - at; if (beat.equals("dodge") && since > .5 && since < .95) { tightest = Math.min(tightest, a.distTo(v)); offLine = Math.max(offLine, Math.abs((v.x - a.x) * fz - (v.z - a.z) * fx)); }
                    if (!on && f != null && (f.clean || f.blocked)) { on = true; if (push) t.need(String.format("the hands land inside a metre (%.2f)", a.distTo(v)), a.distTo(v) <= 1.005f); t.reel.mark("contact"); System.out.printf(java.util.Locale.ROOT, "    (fight) %s %s: %s contact at %.3f s, %.2f m from %.2f, hp %.1f -> %.1f%n", beat, view, f.clean ? "clean" : "blocked", g.time - at, a.distTo(v), gap, hp, v.hp); }
                }
                System.out.printf(java.util.Locale.ROOT, "    (fight) %s %s: gap after %.2f m, fist got within %.2f of the head%n", beat, view, a.distTo(v), near);
                if (beat.equals("dodge")) { System.out.printf(java.util.Locale.ROOT, "    (fight) dodge %s: %.2f m at the tightest after it, %.2f off his line%n", view, tightest, offLine); t.need("dodge " + view + ": off the line and out of his armpit", tightest >= 1.05f && offLine >= .55f); }
                if (beat.equals("answer")) { m.guard(v, false); t.cut(); System.out.printf(java.util.Locale.ROOT, "    (fight) answer: %.1f to %.1f, %d counter, %.2f m apart after%n", hit, a.hp, m.counters - tokens, a.distTo(v)); t.need("slip, answer, and it lands", m.counters > tokens && a.hp < hit); continue; }
                m.guard(v, false); t.cut(); tr.report(); tv.report(); t.need(beat + " " + view + (beat.equals("dodge") ? ": he slips it" : ": thrown and it connects"), threw && (beat.equals("dodge") ? m.evades > slips && !on : on));
            }
        }
        g.ui.console.core.set("ai_disabled", "0"); g.reviewCam = null;
        if (only.contains("npcs")) brawl(Integer.parseInt(System.getenv().getOrDefault("FIGHT_SECONDS", "10")));
        partner = null;
    }
    private static void frame(String view) {
        float x = ring[0], z = ring[1] - .57f; g.reviewCam = view.equals("side") ? new float[]{x + 2.5f, DevCity.FLOOR + 1.45f, z, x, DevCity.FLOOR + 1.12f, z} : null;
    }
    private static Npc[] pair() {
        Npc[] two = new Npc[2]; for (int i = 0; i < 2; i++) { Npc n = two[i] = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, ring[0] + (i == 0 ? -1f : 1f), ring[1], 0); n.duty = null; n.hostileToPlayer = false; for (var s : new rpg.item.ItemDef.Slot[]{rpg.item.ItemDef.Slot.MAIN, rpg.item.ItemDef.Slot.OFF}) n.eq.set(s, null); }
        return two;
    }
    /** Chris: three pairs, no names, no sound, shuffled. Whoever's watching says which is which, the key's in a file nobody opens first. */
    static void temperFilm() {
        t.section("Melee: who's who"); CityChecks.daytime(); CityChecks004.fresh(); ring = null; Melee m = c.melee; g.ui.console.core.set("ai_ignore_player", "1");
        List<Integer> order = new ArrayList<>(List.of(0, 1, 2)); java.util.Collections.shuffle(order); String[] who = {"pushy", "quiet", "patient"}; StringBuilder key = new StringBuilder(); int shown = 0;
        for (int k : order) {
            Npc[] two = matched(k, 1.6f); g.ui.console.core.set("ai_disabled", "0"); t.frames(5); g.ai.provoked(two[0], two[1]); g.ai.provoked(two[1], two[0]);
            boolean seen = CityChecksReel.film("pair " + ++shown, astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, List.of(two[0], two[1]), List.of());
            t.need("pair " + shown + ": somewhere to stand", seen); t.frames(720); if (seen) t.cut(); key.append(shown).append(' ').append(who[k]).append('\n'); for (Npc n : two) { g.ai.calm(n); g.ai.discard(n); } t.frames(10);
        }
        try { java.nio.file.Files.writeString(java.nio.file.Path.of(System.getenv().getOrDefault("TEMPER_KEY", "build/logs/temper-key.txt")), key); } catch (java.io.IOException e) { t.need("the key got written", false); }
        g.ui.console.core.set("ai_ignore_player", "0"); partner = null;
    }
    private static final float[][] TEMPERS = {{.95f, 0}, {.05f, 0}, {.5f, .6f}};
    private static Npc[] matched(int k, float gap) {
        squareUp(1.2f); g.teleport(partner, ring[0] + 20, DevCity.FLOOR, ring[1] + 20); g.teleport(g.player, ring[0], DevCity.FLOOR, ring[1] + 7); Npc[] two = pair(); Melee m = c.melee;
        for (int i = 0; i < 2; i++) { var p = m.profile(two[i]); p.pressure = TEMPERS[k][0]; p.counters = TEMPERS[k][1]; p.skill.put(dark.melee.Discipline.BOXER, .6f); p.striking = p.footwork = .6f; p.defence = .5f; p.grappling = p.clinch = .1f; g.teleport(two[i], ring[0] + (i == 0 ? -gap : gap) / 2, DevCity.FLOOR, ring[1]); two[i].yaw = two[i].wantYaw = i == 0 ? -(float) Math.PI / 2 : (float) Math.PI / 2; }
        return two;
    }
    /** Chris: same two bodies, different tempers. If you can't tell them apart from the numbers the player won't either. */
    static void tempers() {
        t.section("Melee: pushy, quiet, patient"); CityChecks.daytime(); CityChecks004.fresh(); ring = null; Melee m = c.melee; g.ui.console.core.set("ai_disabled", "0"); g.ui.console.core.set("ai_ignore_player", "1");
        int rounds = Integer.parseInt(System.getenv().getOrDefault("TEMPER_ROUNDS", "8")); float[][] got = new float[3][]; String[] who = {"pushy", "quiet", "patient"};
        for (int k = 0; k < Integer.parseInt(System.getenv().getOrDefault("TEMPER_KINDS", "3")); k++) {
            int starts = 0, answers = 0, tokens = 0, hits = 0, falls = m.knockdowns, slips = m.evades; double last = -9; Npc lastBy = null; int[] seen = new int[2]; boolean[] landed = new boolean[2];
            got[k] = new float[6]; StringBuilder each = new StringBuilder();
            for (int round = 0; round < rounds; round++) {
                Npc[] two = matched(k, 1.6f);
                int thrown = m.thrown.values().stream().mapToInt(Integer::intValue).sum(), countered = m.counters; g.ai.provoked(two[0], two[1]); g.ai.provoked(two[1], two[0]);
                last = -9; lastBy = null; for (int i = 0; i < 2; i++) seen[i] = m.fighter(two[i]).serial;
                for (int i = 0; i < 480; i++) {
                    t.frames(1); boolean on = true;
                    // an exchange starts when nobody's thrown for a second. his first go after one of the other's is an answer
                    for (int w = 0; w < 2; w++) { var f = m.fighter(two[w]); if (f.serial != seen[w]) { seen[w] = f.serial; landed[w] = false; if (f.fam == dark.melee.Rules.Fam.COUNTER) tokens++; if (g.time - last > 1) starts++; else if (lastBy != two[w]) answers++; last = g.time; lastBy = two[w]; } if (f.clean && !landed[w]) { landed[w] = true; hits++; } }
                    for (Npc n : two) on &= n.alive && n.ragdoll == 0 && n.goal == rpg.ai.Brain.Goal.FIGHT; if (on) got[k][5]++; got[k][1] += two[0].distTo(two[1]) / (480 * rounds);
                    for (Npc n : two) { if ("wait for theirs".equals(n.lastOutcome)) got[k][2]++; if ("let them get up".equals(n.lastOutcome)) got[k][3]++; }
                }
                int swung = m.thrown.values().stream().mapToInt(Integer::intValue).sum() - thrown; got[k][0] += swung; each.append(' ').append(swung); got[k][4] += m.counters - countered; for (Npc n : two) { g.ai.calm(n); g.ai.discard(n); } t.frames(10);
            }
            System.out.printf(java.util.Locale.ROOT, "    (tempers) %s, pair by pair:%s%n", who[k], each);
            System.out.printf(java.util.Locale.ROOT, "    (tempers) %s: %d starts, %d answers of which %d counters, %d clean, %d falls, %d slips, %.2f thrown a second while both up%n", who[k], starts, answers, tokens, hits, m.knockdowns - falls, m.evades - slips, got[k][0] / Math.max(1, got[k][5] / 60));
            System.out.printf(java.util.Locale.ROOT, "    (tempers) %s: %.0f thrown in %d s, %.2f m apart, waiting %.0f frames, letting him up %.0f, %.0f counters, both up and at it %.1f s%n", who[k], got[k][0], 8 * rounds, got[k][1], got[k][2], got[k][3], got[k][4], got[k][5] / 60);
        }
        g.ui.console.core.set("ai_ignore_player", "0"); partner = null; if (got[2] == null) return;
        t.need("the pushy ones throw more than the quiet ones (" + (int) got[0][0] + " to " + (int) got[1][0] + ")", got[0][0] > got[1][0] * 1.25f);
        t.need("only the patient ones wait for it", got[2][2] > 60 && got[0][2] == 0 && got[1][2] == 0);
        t.need("the pushy ones never wait for him to get up", got[0][3] == 0);
    }
    /** Chris: a dozen coppers put down hard. The gun goes, unless it was in the holster. */
    static void gunSlips() {
        t.section("Reactions: the gun leaves the hand"); CityChecks.daytime(); CityChecks004.fresh(); ring = null; squareUp(1.2f); g.ui.console.core.set("ai_disabled", "1"); g.teleport(partner, ring[0] + 20, DevCity.FLOOR, ring[1] + 20);
        int gone = 0, held = 0, kept = 0, fell = 0; String[] how = {"knocked out", "thrown over", "holstered"};
        for (int k = 0; k < 3; k++) for (int i = 0; i < 6; i++) {
            Npc n = dark.ai.People.make(g, dark.ai.People.Kind.POLICE, ring[0], ring[1], 0); n.duty = null; n.eq.set(rpg.item.ItemDef.Slot.MAIN, new rpg.item.ItemStack(rpg.item.Items.find("pistol"), 1)); g.teleport(n, ring[0], DevCity.FLOOR, ring[1]); t.frames(25);
            n.sheathed = k == 2; n.sheatheAt = -99; n.cs.hitPart = 1; if (k == 0 || k == 2) c.consciousness.knockOut(n, g.player, 1, 0, 1); g.reactions.struck(n, 0, .1f, 1, 160, 1, n.x, n.y + 1.4f, n.z); boolean down = false;
            for (int f = 0; f < 110; f++) { t.frames(1); down |= n.wentDown; }
            boolean has = n.eq.get(rpg.item.ItemDef.Slot.MAIN) != null; if (down) { fell++; if (k == 2) { if (has) kept++; } else if (has) held++; else gone++; }
            System.out.printf("    (gun) %s %d: %s, %s (holstered now " + n.sheathed + ")%n", how[k], i, down ? "went down" : "stayed up", has ? "still has it" : n.dropped != null ? "on the floor" : "not in the hand, not on the floor"); g.ai.discard(n); t.frames(5);
        }
        partner = null; g.ui.console.core.set("ai_disabled", "0");
        t.need("they actually go down (" + fell + " of 18)", fell >= 14); t.need("a drawn gun's mostly gone (" + gone + " gone, " + held + " kept)", gone >= held * 4); t.need("a holstered one stays put (" + kept + ")", kept >= 4);
    }
    /** Two strangers, one grudge, nobody's hand on the wheel. */
    private static void brawl(int seconds) {
        squareUp(1.2f); Melee m = c.melee; g.ui.console.core.set("ai_ignore_player", "1");
        Npc[] two = pair();
        g.teleport(partner, ring[0] + 20, DevCity.FLOOR, ring[1] + 20); g.teleport(g.player, ring[0], DevCity.FLOOR, ring[1] + 7);
        for (int i = 0; i < 2; i++) { two[i].yaw = two[i].wantYaw = i == 0 ? -(float) Math.PI / 2 : (float) Math.PI / 2; g.teleport(two[i], ring[0] + (i == 0 ? -1f : 1f), DevCity.FLOOR, ring[1]); }
        t.frames(20); int thrown = m.thrown.values().stream().mapToInt(Integer::intValue).sum(), landed = m.landed.values().stream().mapToInt(Integer::intValue).sum();
        g.ai.provoked(two[0], two[1]); g.ai.provoked(two[1], two[0]);
        boolean seen = CityChecksReel.film("strangers", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, List.of(two[0], two[1]), List.of());
        t.frames(60 * seconds); if (seen) t.cut(); g.ui.console.core.set("ai_ignore_player", "0");
        thrown = m.thrown.values().stream().mapToInt(Integer::intValue).sum() - thrown; landed = m.landed.values().stream().mapToInt(Integer::intValue).sum() - landed;
        System.out.printf(java.util.Locale.ROOT, "    (fight) strangers: %d thrown, %d clean, %.2f m apart at the end%n", thrown, landed, two[0].distTo(two[1]));
        t.need("somewhere to film them from", seen); t.need("strangers trade punches (" + thrown + ")", thrown > 1); for (Npc n : two) { g.ai.calm(n); g.ai.discard(n); }
    }

    static void postFightKlasp() {
        t.section("KLASP: held target recovers after melee disengagement");
        CityChecks004.fresh();
        c.loadout.holsterHand();
        var p = g.player;
        squareUp(6);
        try {
            t.need("an unarmed attack starts", c.melee.attack(p, false, p.yaw, 0, 0));
            c.klasp.aimHeld = true;
            g.controller.in.offDown = true;
            t.frames(15);
            t.need("social targeting stays off during a strike", !c.klasp.targeting);
            t.frames(150);
            t.need("held aim returns to social targeting after recovery", p.sheathed && !c.melee.inFight(p) && c.klasp.targeting);
            t.shot("klasp-after-fight");
        } finally {
            g.controller.in.offDown = false;
            c.klasp.aimHeld = false;
            g.reviewCam = null;
        }
    }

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
                tv.physics = ground;   // standing: the drawn rig. mixing rig and ragdoll samples reads as a 20% "stretch"
                boolean ok = m.force(g.player, partner, x);
                if (!ok) { faults.add(x.id + ": could not be thrown"); tr.report(); tv.report(); continue; }
                Melee.Fighter f = m.of(g.player);
                boolean shot = false;
                float reach = 0, closest = 9, low = 9, gap = (float) Math.hypot(partner.x - g.player.x, partner.z - g.player.z);
                for (int i = 0; i < 90 && f.tech != null; i++) {
                    t.frames(1);
                    float[] sp = m.strikeNow(g.player);
                    if (sp != null) {
                        float fx = (float) -Math.sin(g.player.yaw), fz = (float) -Math.cos(g.player.yaw);
                        reach = Math.max(reach, (sp[0] - g.player.x) * fx + (sp[2] - g.player.z) * fz);
                        closest = Math.min(closest, (float) Math.hypot(sp[0] - partner.x, sp[2] - partner.z)); low = Math.min(low, sp[1] - g.player.y);
                    }
                    if (!shot && f.tech != null && f.s() >= x.keyT[2]) { shot = true; if (shots++ < 40) t.shot("melee-" + x.id); }
                }
                t.frames(20);
                grade(tr, faults);
                grade(tv, faults);
                boolean hit = m.landed.getOrDefault(x.id, 0) > landed0;
                System.out.printf("    (reach) %-16s gap %.2f  reach %.2f  closest to their centre %.2f, %.2f off the ground  ideal %.2f  %s%n", x.id, gap, reach, closest, low, x.ideal, hit ? "landed" : "MISSED");
                if (!hit) { missedTech.add(x.id); jostled(gap, x.ideal); }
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
            // guard (R) goes up just before the active window and stays up through the contact
            for (int i = 0; i < 60 && pf.tech != null && pf.t < pf.W - 0.04f; i++) t.frames(1);
            g.controller.in.guardPress = true; g.controller.in.guardHeld = true; t.frames(1);
            for (int i = 0; i < 40 && pf.tech != null && !pf.blocked && !pf.clean; i++) t.frames(1);
            g.controller.in.guardHeld = false;
            System.out.printf("    (melee) timed guard: blocked %s clean %s, my token %s%n", pf.blocked, pf.clean, m.of(g.player) != null && m.of(g.player).tokenOn == partner.id);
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
    /**
     * Fight soak: a pile of resident brawls at once, left to run, every oddity tallied and ranked into
     * build/logs/fight-soak.tsv. Logic-only by default (fast). CITY_SOAK_QA=1 draws every frame and blames
     * MotionQa pose faults on whatever move was out. CITY_SOAK_PAIRS, CITY_SOAK_SECONDS, CITY_SOAK_ROUNDS. CITY_ONLY=fightSoak.
     */
    static void fightSoak() {
        t.section("Melee: fight soak (many brawls, ranked oddities)");
        CityChecks.daytime();
        CityChecks004.fresh();
        int pairs = Integer.parseInt(System.getenv().getOrDefault("CITY_SOAK_PAIRS", "6"));
        int seconds = Integer.parseInt(System.getenv().getOrDefault("CITY_SOAK_SECONDS", CityChecks.QUICK ? "20" : "40"));
        int rounds = Integer.parseInt(System.getenv().getOrDefault("CITY_SOAK_ROUNDS", CityChecks.QUICK ? "2" : "3"));
        boolean qa = "1".equals(System.getenv("CITY_SOAK_QA"));
        Melee m = c.melee;
        var thrown0 = new java.util.HashMap<>(m.thrown); var landed0 = new java.util.HashMap<>(m.landed); var whiff0 = new java.util.HashMap<>(m.whiffed);
        int rejected0 = m.rejected, kd0 = m.knockdowns, parries0 = m.parries, guarded0 = m.guarded, evades0 = m.evades, combos0 = m.combos;
        long holds0 = m.grapple.holds, timeouts0 = m.grapple.timeouts, ko0 = c.consciousness.knockouts;
        // oddity -> count, and a sample of who/where for each
        java.util.Map<String, Integer> odd = new java.util.TreeMap<>();
        java.util.Map<String, String> where = new java.util.HashMap<>();
        java.util.function.BiConsumer<String, String> flag = (k, w) -> { odd.merge(k, 1, Integer::sum); where.putIfAbsent(k, w); };
        // first sighting of each oddity gets a side-on picture of that pair
        java.util.Set<String> pictured = new java.util.HashSet<>();
        java.util.function.BiConsumer<String, Npc[]> picture = (k, pr) -> {
            if (pictured.size() >= 8 || !pictured.add(k)) return;
            Npc a = pr[0], b = pr[1];
            float mx = (a.x + b.x) / 2, mz = (a.z + b.z) / 2, dx = b.x - a.x, dz = b.z - a.z, l = Math.max(0.1f, (float) Math.hypot(dx, dz));
            float y = Math.min(a.y, b.y);
            // the player (ignored by everyone) goes along, so the world round the bout is streamed in and out of the fog
            g.teleport(g.player, mx - dz / l * 5f, y, mz + dx / l * 5f);
            t.frames(2);
            g.reviewCam = new float[]{mx - dz / l * 3.4f, y + 1.5f, mz + dx / l * 3.4f, mx, y + 1.0f, mz};
            t.shot("soak-" + k.replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", ""));
            g.reviewCam = null;
        };
        int bouts = 0, settled = 0, frames = 0;
        g.ui.console.core.set("ai_ignore_player", "1");
        t.drawAll = qa;
        try {
            for (int round = 0; round < rounds; round++) {
                List<Npc[]> ring = new ArrayList<>();
                for (int k = 0; k < pairs; k++) {
                    float[] spot = CityChecks005.clearSpot(g.player.x + 30 + (k % 3) * 14, g.player.z + 30 + (k / 3) * 14 + round * 50, 4, 4);
                    Npc a = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0] - 0.9f, spot[1], 0);
                    Npc b = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0] + 0.9f, spot[1], 0);
                    for (Npc x : new Npc[]{a, b}) { x.duty = null; x.hunt = null; x.hp = x.maxHp(); x.stamina = x.maxStamina(); x.sheathed = true; }
                    a.fightTarget = b.id; b.fightTarget = a.id;
                    a.provokedBy = b.id; b.provokedBy = a.id; a.provokedUntil = b.provokedUntil = g.time + seconds + 30;
                    a.cs.lastAttacker = b.id; b.cs.lastAttacker = a.id; a.nextThink = b.nextThink = 0;
                    ring.add(new Npc[]{a, b}); bouts++;
                }
                java.util.Map<Long, Double> idleSince = new java.util.HashMap<>(), apartSince = new java.util.HashMap<>();
                java.util.Map<Long, java.util.TreeMap<Double, String>> tl = new java.util.HashMap<>();
                java.util.Map<Long, MotionQa.Track> tracks = new java.util.HashMap<>();
                double t0 = g.time;
                if (qa) for (Npc[] pr : ring) for (Npc x : pr) tracks.put(x.id, t.motion.track("soak " + x.name, x, striker()));
                java.util.Set<Long> done = new java.util.HashSet<>();
                for (int f = 0; f < 60 * seconds; f++) {
                    t.frames(1); frames++;
                    for (Npc[] pr : ring) {
                        Npc a = pr[0], b = pr[1];
                        String tag = a.name + " v " + b.name + String.format(" @%.0fs", g.time - t0);
                        boolean over = !a.alive || !b.alive || c.consciousness.unconscious(a) || c.consciousness.unconscious(b) || a.fightTarget != b.id && b.fightTarget != a.id;
                        if (over) { if (done.add(a.id)) settled++; continue; }
                        float d = a.distTo(b);
                        boolean standing = a.ragdoll == 0 && b.ragdoll == 0 && m.grapple.of(a) == null && m.grapple.of(b) == null;
                        if (standing && d < 0.32f) { flag.accept("bodies overlapping (< 0.32 m)", tag); picture.accept("overlap", pr); }
                        if (Math.abs(a.y - b.y) > 0.9f && standing) picture.accept("height", pr);
                        if (Math.abs(a.y - b.y) > 0.9f && standing) flag.accept("fighters at different heights (> 0.9 m)", tag + String.format(" y %.2f/%.2f react %s/%s ground %.2f/%.2f", a.y, b.y, a.reacting, b.reacting, rpg.world.Ground.at(a.x, a.z), rpg.world.Ground.at(b.x, b.z)));
                        for (Npc x : pr) {
                            var fx = m.of(x);
                            if (fx != null && fx.tech != null) tl.computeIfAbsent(x.id, k -> new java.util.TreeMap<>()).put(g.time, fx.tech.id);
                            boolean acting = fx != null && (fx.tech != null || x.cs.blocking) || x.ragdoll != 0 || x.reacting || m.grapple.of(x) != null;
                            if (acting || d > 2.5f) idleSince.remove(x.id);
                            else { idleSince.putIfAbsent(x.id, g.time); if (g.time - idleSince.get(x.id) > 3) { flag.accept("idle in reach > 3 s (no swing, no guard)", tag + " " + x.name); picture.accept("idle", pr); idleSince.put(x.id, g.time); } }
                            if (x.cs.blocking && fx != null && fx.tech == null) { /* guard held: fine */ }
                            if (x.stamina < 1 && fx != null && fx.tech == null && !x.cs.blocking && d < 1.5f) flag.accept("gassed in reach and not guarding", tag + " " + x.name);
                        }
                        if (d > 5) { apartSince.putIfAbsent(a.id, g.time); if (g.time - apartSince.get(a.id) > 5) { flag.accept("drifted apart > 5 m for 5 s", tag); apartSince.put(a.id, g.time); } }
                        else apartSince.remove(a.id);
                        if (!Float.isFinite(a.x) || !Float.isFinite(b.x)) flag.accept("position NaN", tag);
                    }
                }
                for (var e : tracks.entrySet()) {
                    var r = e.getValue().report();
                    if (r.ok()) continue;
                    var line = tl.get(e.getKey());
                    double when = r.t0 + r.popAt;
                    var hit = line == null ? null : line.floorEntry(when);
                    String tech = hit != null && when - hit.getKey() < 1.2 ? hit.getValue() : "(between moves)";
                    for (String fault : r.faults) if (!fault.startsWith("too few frames")) flag.accept("pose: " + fault.replaceAll("[0-9.]+", "#") + " during " + tech, r.name);
                }
                // clean up the round
                for (Npc[] pr : ring) for (Npc x : pr) { x.fightTarget = 0; x.provokedUntil = 0; g.ai.calm(x); }
                t.frames(30);
            }
        } finally { t.drawAll = false; g.ui.console.core.set("ai_ignore_player", "0"); }
        // per move: thrown, landed, whiffed
        java.util.Set<String> techs = new java.util.TreeSet<>(m.thrown.keySet());
        StringBuilder tsv = new StringBuilder("kind\tkey\tcount\tsample\n");
        for (String id : techs) {
            int th = m.thrown.getOrDefault(id, 0) - thrown0.getOrDefault(id, 0), la = m.landed.getOrDefault(id, 0) - landed0.getOrDefault(id, 0), wh = m.whiffed.getOrDefault(id, 0) - whiff0.getOrDefault(id, 0);
            if (th == 0) continue;
            tsv.append(String.format("move\t%s\t%d\tlanded %d, whiffed %d (%.0f%%)%n", id, th, la, wh, 100f * wh / th));
            if (th >= 5 && wh > th * 0.6f) flag.accept("move whiffs most of the time: " + id, th + " thrown, " + wh + " missed");
        }
        var ranked = new ArrayList<>(odd.entrySet()); ranked.sort((x, y) -> y.getValue() - x.getValue());
        for (var e : ranked) tsv.append("oddity\t").append(e.getKey()).append('\t').append(e.getValue()).append('\t').append(where.get(e.getKey())).append('\n');
        try { java.nio.file.Files.writeString(java.nio.file.Path.of("build/logs/fight-soak.tsv"), tsv); } catch (java.io.IOException ignored) {}
        System.out.printf("    (soak) %d bouts, %d settled, %.0f fight-seconds; combos %d, parries %d, guarded %d, evades %d, knockdowns %d, KOs %d, holds %d (%d timed out), rejected %d%n",
                bouts, settled, frames / 60f * 1, m.combos - combos0, m.parries - parries0, m.guarded - guarded0, m.evades - evades0, m.knockdowns - kd0, c.consciousness.knockouts - ko0, m.grapple.holds - holds0, m.grapple.timeouts - timeouts0, m.rejected - rejected0);
        for (var e : ranked) System.out.printf("    (soak) %4d  %s   e.g. %s%n", e.getValue(), e.getKey(), where.get(e.getKey()));
        int overlap = odd.getOrDefault("bodies overlapping (< 0.32 m)", 0), nan = odd.getOrDefault("position NaN", 0);
        t.need("brawls actually trade blows (moves thrown and landed)", !techs.isEmpty() && m.landed.values().stream().mapToInt(Integer::intValue).sum() > landed0.values().stream().mapToInt(Integer::intValue).sum());
        t.need("no NaN positions", nan == 0);
        // a feature counted zero is a dead feature
        t.need("residents defend themselves (guards, parries or evades happen)", m.guarded - guarded0 + m.parries - parries0 + m.evades - evades0 > 0);
        t.need("fighters chain combinations", m.combos - combos0 > 0);
        t.need("nobody ends up standing on someone else", odd.getOrDefault("fighters at different heights (> 0.9 m)", 0) == 0);
        t.need("bodies rarely overlap (< 1% of pair-frames)", overlap < frames * pairs / 100);
        t.need("nobody stands in reach doing nothing for long (few idle flags)", odd.getOrDefault("idle in reach > 3 s (no swing, no guard)", 0) <= bouts / 2);
    }

    /** The fight numbers: stamina up front, guard soaks 70%, a fresh guard parries, openers by distance. CITY_ONLY=meleeRules. */
    /** Chris: what it costs and how fast it's back, off him and not out of the file (GDD 4.18.3.6, 6.4.2). */
    static void fightNumbers() {
        t.section("Fighting: what it costs (GDD 4.18.3.6, 6.4.2)"); CityChecks.daytime(); CityChecks004.fresh(); g.ui.console.core.set("ai_disabled", "1"); ring = null; Melee m = c.melee; var p = g.player;
        try {
            squareUp(.9f); t.frames(10); p.sheathed = true; m.focus(p, 0); p.stamina = p.maxStamina(); float had = p.stamina; boolean on = m.grabKey(p); t.need("a hold from 0.9 m costs 20 (" + (had - p.stamina) + ")", on && Math.abs(had - p.stamina - 20) < .1); m.grapple.release(p); t.frames(5);
            squareUp(1.15f); t.frames(10); p.sheathed = true; m.focus(p, 0); double gap = p.distTo(partner); p.stamina = p.maxStamina(); had = p.stamina; on = m.grabKey(p); t.need(String.format(java.util.Locale.ROOT, "from %.2f m: no hold, no charge (%.1f)", gap, had - p.stamina), gap > 1 && !m.grapple.holding(p) && had - p.stamina < .1); m.grapple.release(p); t.frames(5);
            squareUp(1.4f); t.frames(10); p.stamina = p.maxStamina(); had = p.stamina; double t0 = g.time; boolean went = m.evade(p, 1, 0); float paid = had - p.stamina; int f = 0; while (m.of(p) != null && m.of(p).evading(g.time) && f++ < 120) t.frames(1); t.need(String.format(java.util.Locale.ROOT, "a slip costs 15 (%.1f) and takes 0.35 s (%.2f)", paid, g.time - t0), went && Math.abs(paid - 15) < .1 && Math.abs(g.time - t0 - .35) < .04);
            squareUp(1.4f); t.frames(10); p.cs.regenDelay = 0; p.cs.blocking = false; p.stamina = 20; t0 = g.time; t.frames(60); double back = (p.stamina - 20) / (g.time - t0), should = 10 * (1 + p.agility() * .006); t.need(String.format(java.util.Locale.ROOT, "breath back at %.1f a second, %.1f for his agility", back, should), Math.abs(back - should) < .6);
            var me = m.of(p); if (t.need("he's in a fight", me != null)) { p.stamina = p.maxStamina(); me.balance = 40; me.balanceHitAt = g.time; t0 = g.time; t.frames(48); float early = me.balance; while (g.time - t0 < 1.1) t.frames(1); float from = me.balance; double t1 = g.time; t.frames(60); t.need(String.format(java.util.Locale.ROOT, "balance waits a second (%.1f), then comes back at %.1f a second", early, (me.balance - from) / (g.time - t1)), Math.abs(early - 40) < .1 && Math.abs((me.balance - from) / (g.time - t1) - 15) < 1); }
        } finally { g.ui.console.core.set("ai_disabled", "0"); partner = null; }
    }
    static void meleeRules() {
        t.section("Melee: the rules (stamina, guard, parry, openers)");
        CityChecks.daytime();
        CityChecks004.fresh();
        g.ui.console.core.set("ai_disabled", "1");
        ring = null;
        Melee m = c.melee;
        Technique jab = Techniques.byId("jab");
        // stamina is paid at commitment
        squareUp(jab.ideal);
        t.frames(10);
        float st0 = g.player.stamina;
        m.force(g.player, partner, jab);
        float paid = st0 - g.player.stamina;
        var f = m.of(g.player);
        System.out.printf("    (rules) jab: paid %.1f stamina, windup %.2f active %.2f recovery %.2f%n", paid, f.W, f.A, f.R);
        t.need("a light costs 8 stamina on commitment", Math.abs(paid - 8) < 0.5f);
        t.need("a light is on the 0.15/0.10/0.30 clock (within the skill spread)", f.W >= 0.13f && f.W <= 0.17f && Math.abs(f.A - 0.10f) < 1e-3f && f.R >= 0.26f && f.R <= 0.34f);
        for (int i = 0; i < 60 && f.busy(); i++) t.frames(1);
        float clean = partner.maxHp() - partner.hp;
        // a guard up a while: no parry, 70% of it soaked
        squareUp(jab.ideal);
        m.guard(partner, true); m.of(partner).guardAt = g.time - 1;
        t.frames(5);
        int guarded0 = m.guarded;
        m.force(g.player, partner, jab);
        for (int i = 0; i < 60 && m.of(g.player).busy(); i++) { m.guard(partner, true); t.frames(1); }
        float through = partner.maxHp() - partner.hp;
        System.out.printf("    (rules) clean %.2f, guarded %.2f (%d guarded)%n", clean, through, m.guarded - guarded0);
        t.need("a clean jab hurts", clean > 0);
        t.need("a frontal guard takes the hit and lets about 30% through", m.guarded == guarded0 + 1 && through > 0 && through < clean * 0.45f);
        m.guard(partner, false);
        // a guard raised right as it lands: parry, and the defender holds a counter
        squareUp(jab.ideal);
        t.frames(5);
        int parries0 = m.parries;
        m.force(g.player, partner, jab);
        boolean raised = false;
        for (int i = 0; i < 60 && m.of(g.player).busy(); i++) {
            var pf = m.of(g.player);
            if (!raised && pf.t >= pf.W - 0.05f) { m.guard(partner, true); raised = true; }
            t.frames(1);
        }
        t.need("a guard raised just before a punch lands parries it", m.parries == parries0 + 1);
        m.guard(partner, false);
        // openers
        squareUp(0.6f);
        partner.yaw = (float) Math.PI; t.frames(3);
        String near = m.openerFor(g.player, partner);
        squareUp(0.9f); t.frames(3);
        String mid = m.openerFor(g.player, partner);
        squareUp(1.6f); t.frames(3);
        String far = m.openerFor(g.player, partner);
        System.out.printf("    (rules) openers: 0.6 m %s, 0.9 m %s, 1.6 m %s%n", near, mid, far);
        t.need("openers by distance: slap close, push at arm's length, nothing out of reach", "opening_slap".equals(near) && "opening_push".equals(mid) && far == null);
        g.reviewCam = null;
        g.ui.console.core.set("ai_disabled", "0");
        partner = null;
    }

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
        long recentSubject=CityChecks.npc("grace").id, oldSubject=CityChecks.npc("omar").id;
        partner.remember(new rpg.ai.Memory("ASSAULT", recentSubject, partner.id, "City", g.state.minutes - 30, 1, "witnessed", 0, 0, "a recent thing"), 24);
        partner.remember(new rpg.ai.Memory("THEFT", oldSubject, partner.id, "City", g.state.minutes - 600, 1, "witnessed", 0, 0, "an old thing"), 24);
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
        boolean recent = partner.memories.stream().anyMatch(m -> m.subject == recentSubject && "a recent thing".equals(m.detail)), old = partner.memories.stream().anyMatch(m -> m.subject == oldSubject && "an old thing".equals(m.detail));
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
        partner.hp = Math.min(partner.hp, partner.maxHp() * dark.combat.Ballistics.FIST * 0.4f);   // the fall tops them up to 1
        float beforeStomp = partner.hp;
        t.need("the second fall leaves the partner unconscious and vulnerable", k.unconscious(partner) && partner.cs.iframes <= 0);
        g.combat.resolve(g.player, partner, 5, 5, rpg.item.ItemDef.DamageType.BLUNT, null, partner.x, partner.y + 0.3f, partner.z, "stomp", false);
        t.frames(10);
        t.need("a blow on someone out cold goes through (DEAD), HP " + beforeStomp + " -> " + partner.hp + " / " + partner.maxHp(), k.state(partner) == dark.life.Consciousness.State.DEAD);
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
        if (g.death.active) g.death.proceed();
        else if (!p.alive) c.recovery.playerProceed();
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
                // the strike ate most of the 2 s: let go, take a fresh hold for the takedown
                long esc0 = gr.escapes, to0 = gr.timeouts;
                boolean still = gr.holding(g.player);
                if (still) gr.shove(g.player);
                squareUp(0.8f);
                if (rear) { partner.yaw = 0; partner.wantYaw = 0; }
                t.frames(10);
                m.grabKey(g.player);
                t.frames(5);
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
                System.out.printf("    (grapple) %s: %s, thrown %.2f m along the direction, partner ragdoll %s; hold after the strike %s (escapes %d, timeouts %d)%n", way, kind, moved, partner.ragdoll != 0, still, gr.escapes - esc0, gr.timeouts - to0);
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
