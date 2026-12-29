package dark;

import dark.ai.People;
import dark.world.DevCity;
import rpg.ai.Npc;
import rpg.combat.Gore;
import java.util.ArrayList;
import java.util.List;

import static astratto.bridge.AstrattoNative.*;
import static dark.CityChecks.*;

/** Jon: one body at a time, filmed from where you'd be standing and again from close enough to smell it. Watch it, then read the numbers. */
final class CityChecksGore {
    private CityChecksGore() {}
    private static final int F = DevCity.FLOOR;

    private static int[] lot(String what) {
        t.section(what);
        CityChecksEvents.bind(); CityChecksEvents.hour(13);
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        int[] lot = CityChecksStress.openLot(14, 14);
        g.ui.console.core.set("ai_disabled", "1");
        t.frames(20);
        return lot;
    }
    private static void cleared() {
        g.ui.console.core.set("ai_disabled", "0");
        c.loadout.holsterHand(); g.reviewCam = null; g.controller.aimHeld = false;
        c.enforcement.pardon(c.me, "scenario reset");
    }
    /** Jon: no leg wound anywhere in here. One in the belly, one shoved over: they fall like they always did */
    static void bodyFall() {
        int[] lot = lot("Gore: falling with two good legs");
        body("belly", lot[0] + 8f, lot[1] + 7.5f, false);
        body("shoved", lot[0] + 3f, lot[1] + 7.5f, true);
        cleared();
    }
    /** Shot in the leg while he's getting out of a chair */
    static void chairFall() {
        lot("Gore: shot getting out of a chair");
        g.ui.console.core.set("ai_disabled", "0"); halfUp("chair", 0, 0, -1);
        cleared();
    }
    /** Adam: one round in at the front and out at the back, one that only grazes him. By day close enough to see into it, from where you'd be standing, and again at night. */
    static void woundFilm() {
        int[] lot = lot("Gore: a wound, up close and from the street");
        float x = lot[0] + 6f, z = lot[1] + 6f, high = F + 1.17f;
        for (boolean night : new boolean[]{false, true}) {
            if (night) CityChecksEvents.hour(22.5);
            String when = night ? "night" : "day";
            Npc v = People.make(g, People.Kind.CIVILIAN, x, z, 0); g.teleport(v, x, F, z); v.duty = null; v.yaw = v.wantYaw = 0; g.teleport(g.player, x + 3, F, z - 3); t.frames(30);
            for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 12) g.teleport(o, 20.5f, F, 20.5f);
            // enough health that one point is a scratch, and turned a bit: nobody ever stands square to the gun
            v.skills.setLevel(rpg.skill.Skill.HEALTH, 40); v.hp = v.maxHp(); if (night) v.yaw = v.wantYaw = .35f;
            float in = v.plan().torso[2] * v.plan().depth / 2f * rpg.actor.Body.PX;
            // the lens: in his face, over your shoulder, behind him
            float[] close = {x + .42f, high + .12f, z - .95f, x, high - .08f, z}, street = {x + 1.3f, F + 1.65f, z - 3.1f, x, F + 1f, z}, back = {x - .42f, high + .12f, z + 1f, x, high - .08f, z};
            g.reviewCam = close; t.frames(6); float[] clean = cost(); t.reel.roll("wound " + when); t.frames(20);
            g.gore.onHit(g.player, v, Math.round(v.maxHp() * .2f), rpg.item.ItemDef.DamageType.PIERCE, x - .06f, high, z - in, 0, 1, false);
            v.hp = v.maxHp() * .8f; t.reel.mark("hit"); t.frames(30); t.shot("wound-" + when + "-half-second");
            g.gore.onHit(g.player, v, 1, rpg.item.ItemDef.DamageType.PIERCE, x + .08f, high - .2f, z - in, 0, 1, false);
            t.frames(210); t.shot("wound-" + when + "-4s");
            g.reviewCam = street; t.frames(3); t.shot("wound-" + when + "-street-4s"); t.frames(400); t.shot("wound-" + when + "-street-11s");
            g.reviewCam = close; t.frames(30); t.shot("wound-" + when + "-11s"); g.reviewCam = back; t.frames(30); t.shot("wound-" + when + "-exit");
            t.cut(); g.reviewCam = close; t.frames(10); float[] hurt = cost(); System.out.printf("    (cost) %s: clean gpu %.2f cpu %.2f ms, shot gpu %.2f cpu %.2f ms, shaders %s%n", when, clean[0], clean[1], hurt[0], hurt[1], System.getenv("ASTRATTO_SHADERS") == null ? "the jar's" : "trial");
            var marks = v.blood.marks; System.out.printf("    (gore) %s: %d marks, holes %d, bleed %.2f; %s%n", when, marks.size(), v.injuries.snapshot().size(), g.gore.of(v).bleed, marks.stream().map(m -> String.format("part %d face %d cap %.1f soaked %.1f ran %.1f", m.part(), m.face(), m.cap(), m.radius(), m.run())).toList());
            t.need(when + ": a hole in, a hole out and a graze", v.injuries.snapshot().size() == 3);
            t.need(when + ": the hole pours, the graze doesn't", marks.stream().anyMatch(m -> m.run() > 2) && marks.stream().anyMatch(m -> m.cap() < rpg.actor.Blood.POURS && m.run() == 0));
            g.gore.healed(v); g.ai.discard(v);
        }
        cleared();
    }
    /** An arm off, then a leg: the end that's left on them and the end on the road, from three metres and from half of one, day and night. */
    static void stumpFilm() {
        int[] lot = lot("Gore: what's left of an arm"); float x = lot[0] + 6f;
        for (boolean night : new boolean[]{false, true}) {
            if (night) CityChecksEvents.hour(22.5); String when = night ? "night" : "day";
            // a clean bit of road each, or he starts off in the last one's blood
            float z = lot[1] + (night ? 25f : 15f), d = 1, face = 0;
            Npc v = People.make(g, People.Kind.CIVILIAN, x, z, 0); g.teleport(v, x, F, z); v.duty = null; v.yaw = v.wantYaw = face; g.teleport(g.player, x + 1.7f * d, F, z - 4 * d); t.frames(30);
            for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 12) g.teleport(o, 20.5f, F, 20.5f);
            g.ui.console.core.set("ai_disabled", "1"); v.skills.setLevel(rpg.skill.Skill.HEALTH, 40); v.hp = v.maxHp(); v.yaw = v.wantYaw = face;
            float[] far = {x + 1f * d, F + 1.5f, z - 2.85f * d, x + .15f * d, F + .95f, z}; int before = g.gore.limbs.size();
            g.reviewCam = far; t.frames(10); t.reel.roll("stump " + when); t.frames(15); g.gore.sever(v, rpg.combat.Gore.Part.ARM_R, d, .2f * d, g.player); t.reel.mark("arm"); t.frames(12); t.shot("stump-" + when + "-3m");
            t.frames(50); t.shot("stump-" + when + "-hand"); t.need(when + ": his face says so", rpg.render.Faces.mood(g, v) == rpg.render.Faces.Mood.HURT);
            float[] at = shoulder(v); g.reviewCam = new float[]{at[0] + .95f * d, at[1] + .3f, at[2] - .75f * d, at[0] - .1f * d, at[1] + .05f, at[2]}; t.frames(3); t.shot("stump-" + when + "-eye"); t.frames(20);
            at = shoulder(v); g.reviewCam = new float[]{at[0] + .6f * d, at[1] - .3f, at[2] - .35f * d, at[0], at[1], at[2]}; t.frames(3); t.shot("stump-" + when + "-low"); t.frames(20);
            end(when + "-arm"); g.reviewCam = far; t.frames(10); g.gore.sever(v, rpg.combat.Gore.Part.LEG_L, -1, -.2f, g.player); t.reel.mark("leg"); t.frames(150); t.shot("stump-" + when + "-leg-3m"); end(when + "-leg"); t.cut();
            t.need(when + ": both of them on the road", g.gore.limbs.size() == before + 2);
            t.need(when + ": and not on him", g.gore.lost(v, rpg.combat.Gore.Part.ARM_R) && g.gore.lost(v, rpg.combat.Gore.Part.LEG_L));
            g.ui.console.core.set("ai_disabled", "0"); g.gore.healed(v); g.ai.discard(v);
        }
        cleared();
    }
    /** Three people it hurts, right in their faces, by day and by night: one slit an eye, please. */
    static void painFace() {
        int[] lot = lot("Gore: does it hurt"); float x = lot[0] + 6f, z = lot[1] + 6f;
        for (boolean night : new boolean[]{false, true}) {
            if (night) CityChecksEvents.hour(22.5); String when = night ? "night" : "day"; Npc[] who = new Npc[3];
            for (int i = 0; i < 3; i++) { who[i] = People.make(g, People.Kind.CIVILIAN, x + i * .8f - .8f, z, 0); g.teleport(who[i], x + i * .8f - .8f, F, z); who[i].duty = null; who[i].yaw = who[i].wantYaw = 0; }
            g.teleport(g.player, x, F, z - 3); g.ui.console.core.set("ai_disabled", "1");
            for (int i = 0; i < 3; i++) { g.reviewCam = new float[]{who[i].x, F + 1.62f, z - .95f, who[i].x, F + 1.6f, z}; for (int k = 0; k < 40; k++) { for (Npc n : who) n.cs.lastHurt = g.time; t.frames(1); } t.shot("pain-" + when + "-" + (i + 1)); }
            t.need(when + ": all three of them feel it", java.util.Arrays.stream(who).allMatch(n -> rpg.render.Faces.mood(g, n) == rpg.render.Faces.Mood.HURT));
            g.ui.console.core.set("ai_disabled", "0"); for (Npc n : who) g.ai.discard(n);
        }
        cleared();
    }
    /** Face to face the knife hand is opposite his left arm, and that is what it goes into, six times out of six. This far over, it is opposite his belly. */
    private static final float BESIDE = .33f;
    /** Walks up to him and does it. A mugger, or the knife goes straight through: two ordinary people are on the same side until one of them starts it. */
    private static boolean stab(Npc v, Npc k) {
        float face = v.yaw;
        float was = v.hp;
        for (int i = 0; i < 240 && v.hp >= was; i++) { k.yaw = k.wantYaw = (float) Math.PI; v.yaw = v.wantYaw = face; if (!k.cs.busy()) g.combat.attack(k, false, rpg.actor.Actor.Combat.Move.THRUST); t.frames(1); }
        return v.hp < was;
    }
    /**
     * Two people face to face, one with a knife. The film and the dry run both use this one, or the dry run proves nothing about the film.
     * Freezing the minds doesn't stop the legs: whoever was wandering goes on wandering. So they're told to stand still first.
     */
    private static Npc[] knifeScene(float x, float at, float beside) { return knifeScene(x, at, beside, 1, 0); }
    private static Npc[] knifeScene(float x, float at, float beside, float gap, float turned) {
        g.ui.console.core.set("ai_disabled", "1");
        Npc v = People.make(g, People.Kind.CIVILIAN, x, at, 0), k = People.make(g, People.Kind.CIVILIAN, x + beside, at - gap, 0); v.duty = k.duty = null; k.team = 3;
        var knife = new rpg.item.ItemStack(rpg.item.Items.find("knife"), 1); k.eq.set(knife.def.slot, knife); g.state.mint(knife.def, 1); k.sheathed = false;
        g.teleport(g.player, x + 5, F, at - 4);
        for (Npc o : g.npcs) if (o != v && o != k && o.alive && o.loaded && Math.hypot(o.x - x, o.z - at) < 12) g.teleport(o, 20.5f, F, 20.5f);
        for (Npc n : new Npc[]{v, k}) g.ai.desire(n, rpg.ai.AiSystem.A_IDLE);
        t.frames(20); g.teleport(v, x, F, at); g.teleport(k, x + beside, F, at - gap); v.yaw = v.wantYaw = turned; k.yaw = k.wantYaw = (float) Math.PI; t.frames(10);
        v.skills.setLevel(rpg.skill.Skill.HEALTH, 40); v.hp = v.maxHp(); g.gore.of(v);
        return new Npc[]{v, k};
    }
    private static rpg.item.ItemStack knife(Npc k) { return k.eq.get(rpg.item.ItemDef.Slot.MAIN); }
    private static void knifeOver(Npc v, Npc k) { g.gore.healed(v); g.ai.discard(v); g.ai.discard(k); g.ui.console.core.set("ai_disabled", "0"); t.frames(5); }
    static void stabDry() {
        int[] lot = lot("Gore: does the knife hit"); float x = lot[0] + 6f, z = lot[1] + 6f; int body = 0, bent = 0, back = 0;
        int arm = 0, armOk = 0, face = 0, faceOk = 0, of = 12; var rnd = new java.util.Random(24);
        for (int n = 0; n < of; n++) {
            // no two alike. Six from the same spot were one stab, six times
            float beside = .2f + .26f * rnd.nextFloat(), gap = .85f + .3f * rnd.nextFloat(), turned = (rnd.nextFloat() - .5f) * .9f, up = (rnd.nextFloat() - .5f) * .3f;
            float at = z + (n % 2) * 6; Npc[] two = knifeScene(x, at, beside, gap, turned); two[1].pitch = up; Npc v = two[0], k = two[1]; float apart = (float) Math.hypot(v.x - k.x, v.z - k.z), full = v.hp;
            double t0 = g.time; boolean hit = stab(v, k); double in = g.time; float zs = v.z, xs = v.x;
            var mark = v.blood.marks.stream().filter(m -> m.kind() == rpg.actor.Blood.STAB).findFirst().orElse(null); if (hit && mark != null && mark.part() == rpg.actor.Blood.TORSO) body++;
            boolean inArm = hit && mark != null && (mark.part() == rpg.actor.Blood.R_ARM || mark.part() == rpg.actor.Blood.L_ARM); if (inArm) arm++; boolean inHead = hit && mark != null && mark.part() == rpg.actor.Blood.HEAD; if (inHead) face++;
            var out = new StringBuilder(); for (double when : new double[]{.3, 1}) { while (g.time - in < when) t.frames(1);
                out.append(String.format(java.util.Locale.ROOT, " %.1f s: back %.2f m, hand %.2f%s%s;", when, v.z - zs, v.clutch, v.clutchBoth ? " both" : "", (g.time < v.kneesUntil ? ", knees" : "") + (g.time - v.armHitAt < v.armFor ? ", arm " + v.armHit + " held" : ""))); }
            float went = (float) Math.hypot(v.x - xs, v.z - zs); if (v.foldAt > 0) bent++; if (v.foldAt > 0 && went > .12f) back++; if (inArm && v.armHitAt > 0 && went > .06f) armOk++; if (inHead && v.clutch > .9f && went > .06f) faceOk++;
            System.out.printf(java.util.Locale.ROOT, "    (stab) %d: hit %b after %.2f s, apart %.2f, %s, took %.0f of %.0f, depth %.2f, bleeding %.2f, blade %.2f;%s%n", n + 1, hit, in - t0, apart, mark == null ? "no stab mark" : String.format(java.util.Locale.ROOT, "%.2f beside, turned %.2f, aimed %.2f, part %d face %d at %.2f/%.2f", beside, turned, up, mark.part(), mark.face(), mark.u(), mark.v()), full - v.hp, full, v.foldDeep, g.gore.of(v).bleed, knife(k) == null ? 0 : knife(k).red, out);
            knifeOver(v, k);
        }
        t.need("the knife finds him every time, in the body (" + body + "), the face (" + face + ") or the arm he's got in the way (" + arm + "), of " + of, body + arm + face == of);
        t.need("in the face: hands to it and half a step (" + faceOk + " of " + face + ")", faceOk == face);
        t.need("an arm gets snatched away (" + armOk + " of " + arm + ")", armOk == arm);
        t.need("in the body he folds over it (" + bent + " of " + body + ") and goes back a step (" + back + ")", bent == body && back == body);
        cleared();
    }
    /** Two men, a knife each, to the end: ten times with the folding over and ten without. If the first stab decides it more often than it used to, he's bent too long. */
    /** A real fight, provoked and then left to them. It's over when one's dead, out cold or off. FIGHTS: how many each way. */
    static void knifeFights() {
        int[] lot = lot("Gore: who wins a knife fight"); float x = lot[0] + 6f, z = lot[1] + 6f; int of = Integer.parseInt(System.getenv().getOrDefault("FIGHTS", "10")); float[] mean = new float[2]; int[] firsts = new int[2];
        g.ui.console.core.set("ai_disabled", "0");     // lot() freezes everybody. I left it on once and got two statues with knives
        for (int way = 0; way < 2; way++) {
            String how = way == 0 ? "folding" : "not folding"; rpg.combat.Gore.FOLDS = way == 0; int first = 0, done = 0; float took = 0;
            try {
                for (int n = 0; n < of; n++) {
                    // the first ten were all opened by the same man, so 'the first to stab won' only said he was better off. Now they take turns: who stands where, and who gets provoked first
                    int north = n & 1, angry = n >> 1 & 1;
                    Npc[] two = {People.make(g, People.Kind.MUGGER, x, z - 2.5f * (north == 0 ? 0 : 1), 0), People.make(g, People.Kind.MUGGER, x, z - 2.5f * (north == 1 ? 0 : 1), 0)}; float[] was = new float[2]; int[] hits = new int[2]; int hitFirst = -1, lost = -1; double t0, off = 0; float shut = 0; String end = "still at it";
                    for (int i = 0; i < 2; i++) { Npc m = two[i]; m.duty = null; m.team = 3 + i; g.teleport(m, x, F, z - 2.5f * (i == north ? 0 : 1)); var knife = new rpg.item.ItemStack(rpg.item.Items.find("knife"), 1); m.eq.set(knife.def.slot, knife); g.state.mint(knife.def, 1); m.sheathed = false;
                        m.skills.setLevel(rpg.skill.Skill.HEALTH, 40); m.hp = was[i] = m.maxHp(); g.gore.of(m); }
                    for (Npc o : g.npcs) if (o != two[0] && o != two[1] && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 14) g.teleport(o, 20.5f, F, 20.5f);
                    g.teleport(g.player, x + 9, F, z); t0 = g.time; g.ai.provoked(two[angry], two[1 - angry]); g.ai.provoked(two[1 - angry], two[angry]);
                    while (lost < 0 && g.time - t0 < 25) {
                        t.frames(1);
                        for (int i = 0; i < 2; i++) { if (two[i].hp < was[i] - .5f) { hits[1 - i]++; if (hitFirst < 0) hitFirst = 1 - i; } was[i] = two[i].hp; }
                        for (int i = 0; i < 2; i++) if (!two[i].alive || g.city.consciousness.unconscious(two[i])) { lost = i; end = two[i].alive ? "out cold" : "dead"; }
                        int gone = two[0].goal == rpg.ai.Brain.Goal.FLEE ? 0 : two[1].goal == rpg.ai.Brain.Goal.FLEE ? 1 : -1; off = gone < 0 ? 0 : off + g.lastDt; if (lost < 0 && off > 1) { lost = gone; end = "ran"; }
                    }
                    float s = (float) (g.time - t0); if (lost >= 0) { done++; took += s; if (hitFirst == 1 - lost) first++; }
                    System.out.printf(java.util.Locale.ROOT, "    (fight) %s %d: %.1f s, %s, north %d, provoked %d, first stab by %d, lost by %d, hits %d/%d, hp %.0f/%.0f, goals %s/%s, on each other %b/%b, %.1f m apart, knives %b/%b%n", how, n + 1, s, end, north, angry, hitFirst, lost, hits[0], hits[1], two[0].hp, two[1].hp, two[0].goal, two[1].goal,
                        two[0].fightTarget == two[1].id, two[1].fightTarget == two[0].id, Math.hypot(two[0].x - two[1].x, two[0].z - two[1].z), knife(two[0]) != null && !two[0].sheathed, knife(two[1]) != null && !two[1].sheathed);
                    for (Npc m : two) { g.gore.healed(m); g.ai.discard(m); } t.frames(5);
                }
            } finally { rpg.combat.Gore.FOLDS = true; }
            mean[way] = took / Math.max(1, done); firsts[way] = first;
            System.out.printf(java.util.Locale.ROOT, "    (fight) %s: %d of %d decided, %.1f s each, the first to stab won %d%n", how, done, of, mean[way], first);
            t.need(how + ": the fights got decided (" + done + " of " + of + ")", done >= of * .8f);
        }
        cleared();
    }
    /** He's got his knife back and he doesn't stay to look. His mind's frozen for the film, so somebody has to walk him. */
    private static void leaves(Npc k, double since) { if (since > .55 && since < 1.7 && k.body != 0) g.game.commands().moverPlace(k.body, k.x, k.y, k.z, .5f, 0, -1.3f); }
    /** What comes out of a shoulder, two seconds of it, from straight in front, so it goes across the picture. */
    static void jetFilm() { int[] lot = lot("Gore: what comes out"); jet(lot, ""); CityChecksEvents.hour(22.5); jet(lot, " night"); }
    private static void jet(int[] lot, String when0) {
        float x = lot[0] + 6f, z = lot[1] + 8f;
        Npc v = People.make(g, People.Kind.CIVILIAN, x, z, 0); v.duty = null; g.ai.desire(v, rpg.ai.AiSystem.A_IDLE); t.frames(20); g.teleport(v, x, F, z); v.yaw = v.wantYaw = 0; g.teleport(g.player, x + 5, F, z - 5);
        for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 12) g.teleport(o, 20.5f, F, 20.5f);
        v.skills.setLevel(rpg.skill.Skill.HEALTH, 40); v.hp = v.maxHp();
        g.reviewCam = new float[]{x + .75f, F + 1.05f, z - 1.9f, x + .55f, F + .95f, z}; t.frames(8); t.reel.roll("jet" + when0); t.frames(6);
        g.gore.sever(v, rpg.combat.Gore.Part.ARM_R, 1, .2f, g.player); t.reel.mark("arm"); double t0 = g.time;
        for (double when : new double[]{.1, .25, .7, 1.4, 2}) { while (g.time - t0 < when) t.frames(1); t.shot("jet-" + when0.trim() + when + "s"); }
        t.cut(); t.need("it's his arm that's off", g.gore.lost(v, rpg.combat.Gore.Part.ARM_R)); g.gore.healed(v); g.ai.discard(v); cleared();
    }
    /** Chris: the same walk twice, once healthy, once with a bullet's worth missing out of his right leg. */
    static void limpFilm() {
        int[] lot = lot("Gore: a bad leg"); float x = lot[0] + 6f; float[] pace = new float[2], bob = new float[2], held = new float[2]; float z0 = lot[1] + 12f; Npc v = People.make(g, People.Kind.CIVILIAN, x, z0, 0);   // same guy both times, everybody's got their own pace
        for (int go = 0; go < 3; go++) {
            int k = Math.max(0, go - 1);   // first go doesn't count, he stands there till his head's been switched on once
            g.teleport(v, x, F, z0); v.duty = null; v.yaw = v.wantYaw = 0;
            for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z0) < 16) g.teleport(o, 20.5f, F, 20.5f);
            g.teleport(g.player, x + 7, F, z0); v.skills.setLevel(rpg.skill.Skill.HEALTH, 10); v.hp = v.maxHp();
            if (k == 1) { v.hp = v.maxHp() * .7f; g.gore.of(v).hurt[rpg.combat.Gore.Part.LEG_R.ordinal()] = .3f; }
            t.frames(10); v.gx = x; v.gy = F; v.gz = z0 - 11; v.hasGoalPos = true; g.game.commands().agentGoal(v.agent, x, F, z0 - 11); g.ai.desire(v, rpg.ai.AiSystem.A_GOTO);
            g.ui.console.core.set("ai_disabled", "0");   // the pace comes from the mind's own tick. switched off he strolls on a shot leg
            t.reel.roll(go == 0 ? "warming up" : k == 0 ? "healthy" : "limp"); float lo = 9, hi = 0, wasR = 0, wasL = 0; int right = 0, left = 0, n = 0; float from = 0; double at = 0;
            for (int i = 0; i < (go == 0 ? 240 : 420); i++) {
                g.reviewCam = new float[]{v.x + 1.5f, F + 1.15f, v.z - 2.1f, v.x, F + .82f, v.z - .1f}; v.nextThink = g.time + 9; v.waitUntil = 0; v.goal = rpg.ai.Brain.Goal.RETURN; v.spawnX = x; v.spawnZ = z0 - 11; t.frames(1); float[] j = v.posePts; if (j == null || i < 60 || v.z < z0 - 10 || n == 0 && Math.abs(v.vz) < .5f) continue;
                if (n++ == 0) { from = v.z; at = g.time; } float hip = j[RD_PELVIS * 3 + 1] - v.y, r = j[RD_R_ANKLE * 3 + 2], l = j[RD_L_ANKLE * 3 + 2], quick = 1.3f * (float) g.lastDt; lo = Math.min(lo, hip); hi = Math.max(hi, hip); if (n > 1 && Math.abs(l - wasL) > quick) right++; if (n > 1 && Math.abs(r - wasR) > quick) left++; wasR = r; wasL = l;   // one foot's travelling, so he's stood on the other
                if (n > 1) pace[k] = (float) ((from - v.z) / (g.time - at));
            }
            System.out.printf(java.util.Locale.ROOT, "    (limp) %s: hp %.1f of %.1f, leg %.2f, on the figure %s%n", k == 0 ? "healthy" : "limp", v.hp, v.maxHp(), g.gore.of(v).hurt[rpg.combat.Gore.Part.LEG_R.ordinal()], v.injury == null ? "nothing" : java.util.Arrays.toString(v.injury));
            bob[k] = hi - lo; held[k] = right / (float) Math.max(1, left); t.cut(); g.ui.console.core.set("ai_disabled", "1"); g.gore.healed(v); t.frames(5);
        }
        g.ai.discard(v); System.out.printf(java.util.Locale.ROOT, "    (limp) pace %.2f then %.2f m/s, hips move %.3f then %.3f m, time on the right leg against the left %.2f then %.2f%n", pace[0], pace[1], bob[0], bob[1], held[0], held[1]);
        t.need("he walks both times", pace[0] > .8f && pace[1] > .5f); t.need("slower on a bad leg", pace[1] > .3f && pace[1] < pace[0] * .95f); t.need("and off it as quick as he can", held[1] < held[0] * .8f); t.need("and he drops onto it", bob[1] > bob[0] * 1.3f); cleared();
    }
    /** Chris: two people flat out on the crossing, a crowd, two shots in the air. Whoever trips, trips. Nobody's pushed. */
    static void streetTrip() {
        int[] lot = lot("Gore: running through a scene"); float x = lot[0] + 7f, z = lot[1] + 4f; int was = g.gore.trips; float sec = -1; CityChecksMelee.dressed(); CityChecks005.arm("pistol"); int rounds = 0;
        for (int round = 0; round < 6 && g.gore.trips == was; round++) {
            rounds++; g.ui.console.core.set("ai_disabled", "1"); List<Npc> crowd = new ArrayList<>(), down = new ArrayList<>();
            for (int i = 0; i < 3; i++) { Npc o = People.make(g, People.Kind.CIVILIAN, x + (i - 1) * 1.3f, z, 0); g.teleport(o, x + (i - 1) * 1.3f, F, z); down.add(o); }
            for (int i = 0; i < 14; i++) { float cx = x + (i % 7 - 3) * .75f, cz = z + 4.5f + i / 7 * 1.1f; Npc o = People.make(g, People.Kind.CIVILIAN, cx, cz, 0); g.teleport(o, cx, F, cz); crowd.add(o); }
            t.frames(10); for (Npc o : down) c.consciousness.knockOut(o, null, 1, 1, 0); g.teleport(g.player, x, F, z + 9.5f); g.player.yaw = 0; g.controller.snapTo(0); t.frames(110);
            g.ui.console.core.set("ai_disabled", "0"); t.frames(20); g.reviewCam = new float[]{x + 2.2f, F + 3.4f, z - 4.6f, x, F + .4f, z - .4f}; t.reel.roll("street " + rounds);
            g.controller.aimHeld = true; g.player.cs.aim = 1; g.controller.camPitch = 1; for (int i = 0; i < 300; i++) { if (i == 10 || i == 40) { g.player.cs.reload = 0; g.controller.fx = 0; g.controller.fy = .8f; g.controller.fz = -.6f; g.combat.shootCrossbow(g.player, 0, 1); } t.frames(1); if (sec < 0 && g.gore.trips > was) { sec = i / 60f; t.reel.mark("trips"); } }
            g.controller.aimHeld = false; int ran = 0; for (Npc o : crowd) if (o.goal == rpg.ai.Brain.Goal.FLEE || o.goal == rpg.ai.Brain.Goal.HIDE) ran++; t.cut(); System.out.printf(java.util.Locale.ROOT, "    (street) round %d: %d of %d running, %d trips, first at %.2f s%n", rounds, ran, crowd.size(), g.gore.trips - was, sec);
            crowd.addAll(down); for (Npc o : crowd) { g.gore.healed(o); g.reactions.cancel(o); g.ai.discard(o); } t.frames(10);
        }
        t.need("somebody goes over on their own", g.gore.trips > was); cleared();
    }
    /** Chris: people going over while they're wide awake. Where are the hands when the face gets there? HANDS=0 for how it was. */
    static void tripFilm() {
        int[] lot = lot("Gore: going over"); float x = lot[0] + 6f;
        for (String how : new String[]{"barged", "tripped", "slipped"}) {
            float z0 = lot[1] + 11f; Npc v = People.make(g, People.Kind.CIVILIAN, x, z0, 0); g.teleport(v, x, F, z0); v.duty = null; v.yaw = v.wantYaw = 0;
            for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z0) < 16) g.teleport(o, 20.5f, F, 20.5f);
            g.teleport(g.player, x + 7, F, z0); v.hp = v.maxHp(); t.frames(10);
            v.gx = x; v.gy = F; v.gz = z0 - 9; v.hasGoalPos = true; g.game.commands().agentGoal(v.agent, x, F, z0 - 9); g.ai.desire(v, rpg.ai.AiSystem.A_GOTO); t.frames(70); float cz = v.z - .7f;
            g.reviewCam = new float[]{x + 2.7f, F + 1.15f, cz - .5f, x, F + .6f, cz - .3f}; t.reel.roll(how); t.frames(8);
            if (how.equals("barged")) g.reactions.barged(v, 0, -1, 110);
            else if (how.equals("tripped")) g.reactions.tripped(v);
            else { g.reactions.struck(v, 0, .15f, -1, 100, 40, v.x, v.y + .08f, v.z); g.game.commands().ragdollControl(v.ragdoll, CONTROL_COLLAPSE, 1); }
            t.reel.mark("going"); float hands = 9, face = 9, first = -1, palm = -1, chest = -1, nose = -1; int bracing = 0; double t0 = g.time;
            for (int i = 0; i < 260; i++) {
                t.frames(1); var b = v.ragdoll == 0 ? null : g.lastBodies.ragdoll(v.ragdoll); if (b == null) continue; if (b.activity == 1) bracing++; float w = Math.min(b.p[RD_L_WRIST * 3 + 1], b.p[RD_R_WRIST * 3 + 1]) - F, h = b.p[RD_HEAD * 3 + 1] - F;
                float at = (float) (g.time - t0), top = b.p[RD_NECK * 3 + 1] - F; if (palm < 0 && w < .13f) palm = at; if (chest < 0 && top < .26f) chest = at; if (nose < 0 && h < .3f) nose = at;
                if (first < 0 && h < .55f) { first = (float) (g.time - t0); hands = w; face = h; }
            }
            t.cut(); System.out.printf(java.util.Locale.ROOT, "    (trip) %s: head at %.2f m after %.2f s, lowest hand at %.2f by then, SYDNEY braced for %d frames, up again %s; palms %.2f s, chest %.2f s, face %.2f s%n", how, face, first, hands, bracing, v.ragdoll == 0, palm, chest, nose);
            t.need(how + ": he goes down", first > 0); t.need(how + ": hands get there before his face", hands < .22f); t.need(how + ": palms, then the chest, and the face not first", palm > 0 && (chest < 0 || palm + .1f < chest) && (nose < 0 || nose > palm + .12f)); g.reactions.cancel(v); g.ai.discard(v); t.frames(5);
        }
        cleared();
    }
    static void stabFilm() {
        int[] lot = lot("Gore: a knife in the belly"); float x = lot[0] + 6f, z = lot[1] + 6f;
        // front at 3 m, front close, half from his side, and one the arm catches
        for (int n = 0; n < 4; n++) {
            boolean near = n == 1, arm = n == 3; String view = new String[]{"3m", "close", "side", "arm"}[n]; float at = z + (n % 2) * 6; Npc[] two = arm ? knifeScene(x, at, .28f, 1, -.11f) : knifeScene(x, at, n == 2 ? .15f : BESIDE, 1, n == 2 ? .9f : 0); if (arm) two[1].pitch = -.14f; Npc v = two[0], k = two[1]; var knife = knife(k);
            // his free side, and low: he folds over it, so from eye height all there is to see is the back of his head
            g.reviewCam = near ? new float[]{x - 1f, F + .52f, at - .85f, x, F + .74f, at + .1f} : new float[]{x - 2.5f, F + 1.62f, at - 1.6f, x, F + .85f, at + .1f};
            t.frames(5); t.reel.roll("stab " + view); t.need(view + ": the knife's clean before", knife != null && knife.red == 0);
            boolean hit = stab(v, k); double t0 = g.time; if (hit) t.reel.mark("in"); t.need(view + ": he got him", hit);
            for (double when : n < 2 ? new double[]{.3, .5, 1, 2, 4} : new double[]{.3, 1, 2.5}) { while (g.time - t0 < when) { leaves(k, g.time - t0); t.frames(1); } t.shot("stab-" + view + "-" + when + "s"); }
            if (hit) { t.need(view + ": it's on the knife", knife.red > .4f); boolean held = v.clutch >= 1 || v.armHitAt > t0 - 1; System.out.printf(java.util.Locale.ROOT, "    (stab) film %s: belly or face %.2f, arm %d%n", view, v.clutch, v.armHitAt > 0 ? v.armHit : 0); t.need(view + ": and there's a hand on it", held); }
            float[] tip = k.hand; g.reviewCam = new float[]{tip[0] - .75f, tip[1] + .28f, tip[2] + .3f, tip[0], tip[1], tip[2] + .12f}; t.frames(3); t.shot("stab-" + view + "-blade"); t.cut();
            knifeOver(v, k);
        }
        cleared();
    }
    /**
     * The lab's own falls, played by two people next to each other: the engine as it is on the left, the other one on the right.
     * Every point is out of fall_lab's dump, nothing here is simulated. FALLS: the folder with NAME-old.txt and NAME-new.txt.
     */
    /** Which engine this run is really on. Windows won't let anybody write to a library that's in use, so that's how we know it's this file and not just the one we asked for. */
    /** Adam: reads the file the game really loaded, not the one somebody says it loaded. ENGINE_SHA: how it's supposed to start */
    private static boolean engine() throws java.io.IOException {
        var f = java.nio.file.Path.of(astratto.bridge.AstrattoNative.path()); String sha, want = System.getenv().getOrDefault("ENGINE_SHA", "");
        try { sha = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(f))); } catch (java.security.NoSuchAlgorithmException e) { throw new java.io.IOException(e); }
        System.out.println("    (engine) loaded " + f + " sha256 " + sha); return want.isBlank() || t.need("this runs on the engine it's meant to, " + want, sha.startsWith(want));
    }
    private static final int RATE = 240;
    static void replayFilm() throws java.io.IOException {
        engine();
        int[] lot = lot("Falls out of the lab, old next to new"); float x = lot[0] + 6f, z = lot[1] + 6f;
        var dir = java.nio.file.Path.of(System.getenv().getOrDefault("FALLS", "build/keep/fall-replay"));
        Npc[] who = new Npc[2];
        for (int k = 0; k < 2; k++) { who[k] = People.make(g, People.Kind.CIVILIAN, x + (k == 0 ? 1.3f : -1.3f), z, 0); g.teleport(who[k], x + (k == 0 ? 1.3f : -1.3f), F, z); who[k].duty = null; }
        who[1].look = who[0].look; g.teleport(g.player, x + 5, F, z - 6); g.ui.console.core.set("ai_disabled", "1");
        for (Npc o : g.npcs) if (o != who[0] && o != who[1] && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 14) g.teleport(o, 20.5f, F, 20.5f);
        // FALL_LIST: "name from to;name from to"
        String[][] falls = java.util.Arrays.stream(System.getenv().getOrDefault("FALL_LIST", "broken-walking 0 4;broken-running 6.5 9;ordinary-chest 0 3.5;ordinary-walking 0 5").split(";")).map(l -> l.trim().split(" ")).toArray(String[][]::new);
        final long[] fake = {Long.MAX_VALUE - 71, Long.MAX_VALUE - 72}; final int[] at = {0}; var film = new java.util.ArrayList<java.util.List<float[]>>();
        t.undress = () -> { for (Npc n : who) { n.ragdoll = 0; n.alive = true; } };
        t.dress = () -> {
            if (film.size() < 2) return;
            for (int k = 0; k < 2; k++) {
                float[] row = film.get(k).get(Math.min(at[0], film.get(k).size() - 1)), first = film.get(k).get(0); var rd = new astratto.bridge.Snapshots.Ragdoll(); rd.handle = fake[k]; rd.state = 5;
                for (int i = 0; i < rd.p.length; i += 3) { rd.p[i] = row[i + 2] - first[2 + RD_PELVIS * 3] + who[k].x; rd.p[i + 1] = row[i + 3] - 4 + F; rd.p[i + 2] = row[i + 4] - first[4 + RD_PELVIS * 3] + who[k].z; }
                if (g.lastBodies.ragdoll(rd.handle) == null) { g.lastBodies = with(g.lastBodies, rd); }
                who[k].ragdoll = rd.handle; who[k].alive = false;
            }
        };
        try {
            // name, from and to in seconds. Normal speed, all of it
            for (String[] c : falls) {
                film.clear();
                for (String end : new String[]{"old", "new"}) { var rows = new java.util.ArrayList<float[]>(); var lines = java.nio.file.Files.readAllLines(dir.resolve(c[0] + "-" + end + ".txt"));
                    // Adam: I once showed Hoodie two falls at 60 steps a second and called it our game
                    if (!lines.getFirst().trim().equals("rate " + RATE)) { t.need(c[0] + "-" + end + " ran at " + RATE + " steps a second, like the game (it says: " + lines.getFirst().split(" ")[0] + ")", false); return; }
                    for (String l : lines.subList(1, lines.size())) { String[] f = l.trim().split(" "); float[] v = new float[f.length]; for (int i = 0; i < f.length; i++) v[i] = Float.parseFloat(f[i]); rows.add(v); } film.add(rows); }
                at[0] = Math.round(Float.parseFloat(c[1]) * 60); int to = Math.round(Float.parseFloat(c[2]) * 60); float mid = 0; for (var rows : film) mid += (rows.get(Math.min(at[0] + 60, rows.size() - 1))[4 + RD_PELVIS * 3] - rows.get(0)[4 + RD_PELVIS * 3]) / 2;
                g.reviewCam = new float[]{x, F + 1.9f, z + mid - 4.6f, x, F + .5f, z + mid}; t.frames(4); t.reel.roll(c[0] + " at " + RATE); t.reel.mark("ours left, the other right, " + RATE + " steps/s");
                while (at[0] < to) { t.frames(1); at[0]++; }
                t.shot("replay-" + c[0]);
                // how they end up, each one big
                for (int k = 0; k < 2; k++) {
                    var rows = film.get(k); float[] last = rows.get(Math.min(at[0], rows.size() - 1)), first = rows.get(0); int o = 2 + RD_PELVIS * 3;
                    float bx = last[o] - first[o] + who[k].x, bz = last[o + 2] - first[o + 2] + who[k].z, out = k == 0 ? 1.5f : -1.5f;
                    g.reviewCam = new float[]{bx + out, F + 1.15f, bz - 1.5f, bx, F + .25f, bz}; t.frames(3); t.shot("end-" + c[0] + (k == 0 ? "-ours-" : "-other-") + RATE);
                }
                t.cut();
            }
            t.need(falls.length + " falls out of the lab played through", film.size() == 2);
        } finally { t.dress = null; t.undress.run(); t.undress = null; g.ui.console.core.set("ai_disabled", "0"); for (Npc n : who) g.ai.discard(n); }
        cleared();
    }
    private static astratto.bridge.Snapshots.Bodies with(astratto.bridge.Snapshots.Bodies b, astratto.bridge.Snapshots.Ragdoll rd) {
        var out = new astratto.bridge.Snapshots.Bodies(); out.movers.addAll(b.movers); out.ragdolls.addAll(b.ragdolls); out.ragdolls.add(rd); out.softBodies.addAll(b.softBodies); out.vehicles.addAll(b.vehicles); return out;
    }
    /** Half a metre off the torn end of the last thing that came off. */
    /** Where his right shoulder really is. He's bent double, it isn't where it was when he stood. */
    private static float[] shoulder(Npc v) { int j = RD_R_SHOULDER * 3; return v.posePts == null ? new float[]{v.x, v.y + 1.2f, v.z} : new float[]{v.posePts[j], v.posePts[j + 1], v.posePts[j + 2]}; }
    private static void end(String name) {
        var cut = g.gore.limbs.get(g.gore.limbs.size() - 1); var b = g.lastRigids.body(cut.body); if (b == null) return;
        float[] m = new float[16]; b.matrix(m); float ex = b.x + m[4] * cut.length / 2, ey = b.y + m[5] * cut.length / 2, ez = b.z + m[6] * cut.length / 2, l = Math.max(.1f, (float) Math.hypot(m[4], m[6]));
        g.reviewCam = new float[]{ex + m[4] / l * .42f + m[6] / l * .18f, ey + .28f, ez + m[6] / l * .42f - m[4] / l * .18f, ex, ey, ez}; t.frames(3); t.shot("stump-" + name + "-end"); t.frames(25);
    }
    /** The middle one of 90 frames, card and processor. Averages lie the moment anything hiccups */
    private static float[] cost() {
        float[] gpu = new float[90], cpu = new float[90];
        for (int i = 0; i < 90; i++) { t.frames(1); var st = t.gfx.last; gpu[i] = st == null ? 0 : st.gpuMs; cpu[i] = st == null ? 0 : st.cpuMs; }
        java.util.Arrays.sort(gpu); java.util.Arrays.sort(cpu); return new float[]{gpu[45], cpu[45]};
    }
    /** Adam: two people shot dead standing up, whatever engine's loaded. For how the dead go down and how they come to rest. */
    static void deathFilm() {
        int[] lot = lot("Gore: shot dead"); dying = true;
        try { body("death a", lot[0] + 8f, lot[1] + 7.5f, false); body("death b", lot[0] + 3f, lot[1] + 7.5f, false); } finally { dying = false; }
        cleared();
    }
    private static boolean dying;
    private static void body(String name, float x, float z, boolean shove) {
        Npc v = People.make(g, People.Kind.CIVILIAN, x, z, 0); var p = g.player;
        g.teleport(v, x, F, z); v.duty = null; v.yaw = v.wantYaw = 0; t.frames(12);
        for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 12) g.teleport(o, 20.5f, F, 20.5f);
        g.teleport(p, x, F, z - 5); p.yaw = (float) Math.PI; g.controller.snapTo(p.yaw); CityChecks005.arm("pistol"); t.frames(45);
        var s = c.loadout.drawn(); if (s != null) s.charges = dark.item.Guns.magazine(s);
        if (dying) v.hp = 2; far(v); t.frames(2); t.reel.roll(name); t.frames(10); float hp = v.hp;
        if (shove) g.reactions.knockDown(v, 0, 1, 110, v.x, v.y + 1.1f, v.z);
        else for (int i = 0; i < 60 && v.alive && v.hp >= hp; i++) {
            var eye = g.controller; float[] j = v.posePts; if (j == null) { t.frames(1); continue; }
            float[] at = new float[3]; for (int k = 0; k < 3; k++) at[k] = j[RD_PELVIS * 3 + k] * .65f + j[RD_NECK * 3 + k] * .35f;
            float lx = at[0] - eye.cx, ly = at[1] - eye.cy, lz = at[2] - eye.cz, l = (float) Math.sqrt(lx * lx + ly * ly + lz * lz), yaw = (float) Math.atan2(-lx, -lz), pitch = (float) Math.atan2(ly, Math.hypot(lx, lz));
            eye.camYaw = yaw; eye.camPitch = pitch; if (i < 4) { t.frames(1); continue; }
            p.yaw = yaw; p.cs.aim = 1; p.cs.reload = 0; eye.fx = lx / l; eye.fy = ly / l; eye.fz = lz / l; eye.aimHeld = true; g.combat.shootCrossbow(p, yaw, pitch); t.frames(1);
        }
        t.reel.mark("hit"); float down = -1, up = -1, x0 = v.x, z0 = v.z, far = 0; int last = -1; var states = new StringBuilder();
        for (int i = 1; i <= 540; i++) {
            far(v); t.frames(1); var b = v.ragdoll == 0 ? null : g.lastBodies.ragdoll(v.ragdoll); int st = b == null ? -1 : b.state;
            if (st != last) { states.append(String.format(" %d@%.2f", st, i / 60f)); last = st; }
            if (b == null) { if (down > 0 && up < 0) up = i / 60f; continue; }
            if (down < 0 && b.p[RD_PELVIS * 3 + 1] - F < .3f) down = i / 60f;
            if (up < 0) far = Math.max(far, (float) Math.hypot(b.p[RD_PELVIS * 3] - x0, b.p[RD_PELVIS * 3 + 2] - z0));
        }
        t.cut(); boolean leg = g.gore.legShot(v);
        System.out.printf("    (fall) %-7s hit in %s, hp %.0f of %.0f, hips down after %.2f s, went %.2f m, own feet again after %.2f s, states%s%n", name, g.gore.of(v).last, v.hp, v.maxHp(), down, far, up, states);
        t.need(name + ": nothing wrong with his legs", !leg); t.need(name + ": " + (shove ? "he went over" : "the round went in"), shove ? down > 0 : v.hp < hp);
        g.gore.healed(v); v.blood.clear(); if (!v.alive) g.ai.recoverDowned(v, 16.5f, F, 16.5f); else { g.reactions.cancel(v); g.teleport(v, 16.5f, F, 16.5f); }
        v.hp = v.maxHp(); g.ai.discard(v); c.enforcement.pardon(c.me, "scenario reset");
    }

    /** One man, one round through the thigh. He's hurt, not dead. Then the same with nothing left in him. */
    static void oneFall() {
        int[] lot = lot("Gore: one man, one bullet");
        // a take each: close enough to wince, then from where you'd be standing. fresh ground every time
        thigh("thigh", lot[0] + 8f, lot[1] + 7.5f, false, true);
        cam = true; thigh("thigh side", lot[0] + 3f, lot[1] + 7.5f, false, true); cam = false;
        // shot halfway up again: off the road, off one knee. The chair's in chairFall
        halfUp("rising", lot[0] + 8f, lot[1] + 6f, .32f);
        halfUp("one knee", lot[0] + 3f, lot[1] + 6f, .75f);
        cleared();
    }

    /** Aim down the middle of each bit of leg from all round: what does the game say got hit? */
    private static void filing(float x, float z) {
        Npc v = People.make(g, People.Kind.CIVILIAN, x, z, 0);
        g.teleport(v, x, F, z); v.duty = null; v.yaw = v.wantYaw = 0;
        g.teleport(g.player, x, F, z - 5); g.player.yaw = (float) Math.PI; g.controller.snapTo(g.player.yaw); near(v); t.frames(20);
        String[] stand = {"standing", "crouched", "bent over"}, from = {"front", "right", "back", "left"}, bit = {"upper thigh", "mid thigh", "lower thigh", "knee", "shin", "belly"};
        int wrong = 0, all = 0;
        for (int st = 0; st < 3; st++) {
            v.crouched = st == 1; near(v); t.frames(25);
            float[] p = v.posePts;
            if (p == null) { System.out.println("    (fall) filing: no pose to shoot at, " + stand[st]); continue; }
            if (st == 2) for (int j : new int[]{RD_HEAD, RD_NECK, RD_L_SHOULDER, RD_L_ELBOW, RD_L_WRIST, RD_R_SHOULDER, RD_R_ELBOW, RD_R_WRIST}) {
                // folded forward at the hips by hand, 70 degrees: he won't hold it for us
                float fx = -(float) Math.sin(v.yaw), fz = -(float) Math.cos(v.yaw), dx = p[j * 3] - p[RD_PELVIS * 3], dy = p[j * 3 + 1] - p[RD_PELVIS * 3 + 1], dz = p[j * 3 + 2] - p[RD_PELVIS * 3 + 2], f = dx * fx + dz * fz;
                float nf = f * .342f + dy * .94f, ny = dy * .342f - f * .94f;
                p[j * 3] += (nf - f) * fx; p[j * 3 + 1] += ny - dy; p[j * 3 + 2] += (nf - f) * fz;
            }
            for (int b = 0; b < bit.length; b++) {
                var row = new StringBuilder();
                for (int d = 0; d < 4; d++) for (int leg = 0; leg < 2; leg++) {
                    if (d == 1 && leg == 0 || d == 3 && leg == 1 || b == 5 && leg == 1) continue;      // from the side the near one's in the way
                    int hip = leg == 0 ? RD_L_HIP : RD_R_HIP, knee = leg == 0 ? RD_L_KNEE : RD_R_KNEE, ankle = leg == 0 ? RD_L_ANKLE : RD_R_ANKLE;
                    int a = b == 5 ? RD_PELVIS : b == 4 ? knee : hip, c = b == 5 ? RD_NECK : b == 4 ? ankle : knee; float k = new float[]{.2f, .5f, .8f, 1, .5f, .35f}[b];
                    float ax = p[a * 3] + (p[c * 3] - p[a * 3]) * k, ay = p[a * 3 + 1] + (p[c * 3 + 1] - p[a * 3 + 1]) * k, az = p[a * 3 + 2] + (p[c * 3 + 2] - p[a * 3 + 2]) * k;
                    float w = v.yaw + new float[]{0, -1.5708f, 3.1416f, 1.5708f}[d], ox = ax - (float) Math.sin(w) * 4, oz = az - (float) Math.cos(w) * 4, rx = (ax - ox) / 4, rz = (az - oz) / 4;
                    float hit = rpg.combat.HitVolumes.ray(g, v, ox, ay, oz, rx, 0, rz, 8, .08f);
                    var got = Float.isFinite(hit) ? g.gore.partAt(v, ox + rx * hit, ay, oz + rz * hit) : null;
                    boolean ok = b == 5 ? got == Gore.Part.TORSO || (d == 1 || d == 3 || st > 0) && (got == Gore.Part.ARM_L || got == Gore.Part.ARM_R) : got == (leg == 0 ? Gore.Part.LEG_L : Gore.Part.LEG_R);
                    all++; if (!ok) wrong++;
                    row.append(' ').append(from[d]).append(b == 5 ? "" : leg == 0 ? " L" : " R").append('=').append(got).append(ok ? "" : String.format(" WRONG (%.2f m short of it)", 4 - hit));
                }
                System.out.printf("    (fall) filed %-9s %-11s%s%n", stand[st], bit[b], row);
            }
        }
        System.out.printf("    (fall) filed wrong: %d of %d%n", wrong, all);
        v.crouched = false; g.ai.discard(v);
    }

    private static boolean cam;
    static float[] aimed;
    /** Jon: he was getting up when the round went in. He doesn't finish getting up. chest: how high his neck has to be before he's shot, -1: out of a chair instead */
    private static void halfUp(String name, float x, float z, float chest) {
        Npc v = null; var p = g.player; CityChecks005.arm("pistol"); boolean chair = chest < 0; float[] stand = null;
        if (chair) {
            int tried = 0;
            for (var q : g.objects.furniture) {
                if (v != null || tried > 25) break; if (q.kind != rpg.objects.Furniture.Kind.CHAIR || q.sitter != 0 || !q.exists()) continue; tried++;
                float[] by = g.ai.brain.seating.beside(q); if (by == null) continue; Npc o = People.make(g, People.Kind.CIVILIAN, by[0], by[1], 0); o.duty = null;
                for (int k = 0; k < 300 && v == null; k++) { if (!o.seated) g.teleport(o, by[0], q.floor, by[1]); if (g.ai.brain.seating.sitOn(o, q) && o.seatDown && g.time - o.seatSince > 2.5) v = o; t.frames(1); }
                if (v != null && (stand = spot(v, q.floor)) == null) { System.out.printf("    (fall) chair at %.1f,%.1f: no three metres free either side%n", v.x, v.z); v = null; }
                if (v == null) g.ai.discard(o);
            }
            if (!t.need(name + ": somebody's sat on one", v != null)) return;
        } else {
            v = People.make(g, People.Kind.CIVILIAN, x, z, 0); g.teleport(v, x, F, z); v.duty = null; v.yaw = v.wantYaw = 0;
            for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 12) g.teleport(o, 20.5f, F, 20.5f);
            g.teleport(p, x + 1.8f, F, z - 2.2f); t.frames(45);
            g.reactions.knockDown(v, 0, 1, 110, v.x, v.y + 1.1f, v.z);
        }
        float floor = chair ? v.seatY : v.y;
        if (!t.need(name + ": a spot to film from", CityChecksReel.film(name, astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.THREE_QUARTER, java.util.List.of(v), java.util.List.of()))) return;
        CityChecksReel.hold(true);
        if (chair) {
            g.teleport(p, stand[0], floor, stand[1]); p.yaw = (float) Math.atan2(-(v.x - stand[0]), -(v.z - stand[1])); g.controller.snapTo(p.yaw);
            for (int k = 0; k < 40 && Math.hypot(g.controller.cx - p.x, g.controller.cz - p.z) > 4; k++) t.frames(1); t.frames(5);
            System.out.printf("    (fall) chair: he's at %.2f,%.2f, I'm at %.2f,%.2f, eye at %.2f,%.2f%n", v.x, v.z, p.x, p.z, g.controller.cx, g.controller.cz);
        }
        var s = c.loadout.drawn(); if (s != null) s.charges = dark.item.Guns.magazine(s);
        float at = -1; int was = -1;
        for (int i = 0; i < 900 && at < 0; i++) {
            var b = v.ragdoll == 0 ? null : g.lastBodies.ragdoll(v.ragdoll);
            if (chair) { if (i == 10) g.ai.brain.seating.stand(v); if (i > 10 && v.riseSince >= 0 && g.time - v.riseSince > .12 && v.posePts != null) at = v.posePts[RD_NECK * 3 + 1] - floor; }
            else if (b != null && b.state == 4 && b.p[RD_NECK * 3 + 1] - floor > chest) { at = b.p[RD_NECK * 3 + 1] - floor; was = b.state; }
            if (at < 0) t.frames(1);
        }
        if (!t.need(name + ": caught him halfway", at > 0)) { t.cut(); return; }
        // no lining it up: he's only halfway for a third of a second
        // Adam: and up on the sights. Without aimHeld every one of these scenes was firing from the hip and praying, that's who shot the floor
        var eye = g.controller; float hp = v.hp;
        for (int i = 0; i < 12 && v.hp >= hp; i++) {
            var b = v.ragdoll == 0 ? null : g.lastBodies.ragdoll(v.ragdoll); float[] q = b != null ? b.p : v.posePts;
            float hx = (q[RD_R_HIP * 3] + q[RD_R_KNEE * 3]) / 2, hy = (q[RD_R_HIP * 3 + 1] + q[RD_R_KNEE * 3 + 1]) / 2, hz = (q[RD_R_HIP * 3 + 2] + q[RD_R_KNEE * 3 + 2]) / 2;
            if (chair && q != null) {      // the shin on my side: his arms don't hang that low
                int kn = RD_R_KNEE, an = RD_R_ANKLE; if (Math.hypot(q[RD_L_KNEE * 3] - eye.cx, q[RD_L_KNEE * 3 + 2] - eye.cz) < Math.hypot(q[kn * 3] - eye.cx, q[kn * 3 + 2] - eye.cz)) { kn = RD_L_KNEE; an = RD_L_ANKLE; }
                hx = q[kn * 3] * .6f + q[an * 3] * .4f; hy = q[kn * 3 + 1] * .6f + q[an * 3 + 1] * .4f; hz = q[kn * 3 + 2] * .6f + q[an * 3 + 2] * .4f;
            }
            float lx = hx - eye.cx, ly = hy - eye.cy, lz = hz - eye.cz, l = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
            float yaw = (float) Math.atan2(-lx, -lz), pitch = (float) Math.atan2(ly, Math.hypot(lx, lz)); eye.camYaw = yaw; eye.camPitch = pitch; p.yaw = yaw; p.cs.aim = 1; p.cs.reload = 0;
            eye.fx = lx / l; eye.fy = ly / l; eye.fz = lz / l; eye.aimHeld = true; g.combat.shootCrossbow(p, yaw, pitch); t.frames(1);
        }
        t.reel.mark("hit"); boolean leg = v.hp < hp && g.gore.legShot(v);
        System.out.printf("    (fall) %s: %s, he's at %.2f,%.2f,%.2f facing %.2f, gun at %.2f,%.2f,%.2f pointing %.2f,%.2f,%.2f%n", name, v.hp < hp ? "hit in " + g.gore.of(v).last : "missed him", v.x, v.y, v.z, v.yaw, eye.cx, eye.cy, eye.cz, eye.fx, eye.fy, eye.fz); float down = -1, hipTop = 0; int up = 0;
        for (int i = 1; i <= 360; i++) {
            t.frames(1); var b = v.ragdoll == 0 ? null : g.lastBodies.ragdoll(v.ragdoll); float hips = b == null ? Float.NaN : b.p[RD_PELVIS * 3 + 1] - floor; if (down < 0 && hips < .3f) down = i / 60f;
            if (i >= 120) { if (b != null) hipTop = Math.max(hipTop, hips); if (b == null || b.state != 3) up++; }
            if (i % 30 == 0) System.out.println(b == null ? String.format("    (fall) %-10s %.1f s: on his own feet, never went down", name, i / 60f) : String.format("    (fall) %-10s %.1f s: state %d, hips %.2f m up", name, i / 60f, b.state, hips));
        }
        t.cut(); System.out.printf("    (fall) %s: neck at %.2f m when he's shot, state then %d, hips down after %.2f s%n", name, at, was, down);
        t.need(name + ": it was a leg shot", leg);
        t.need(String.format("%s: down again and stays there (hips %.2f m at most after 2 s, %d frames not lying)", name, hipTop, up), hipTop < .3f && up == 0);   // Jon: back to .20 the day the hurt pose is in the engine
        g.gore.healed(v); v.blood.clear(); g.reactions.cancel(v); g.teleport(v, 16.5f, F, 16.5f); v.hp = v.maxHp(); g.ai.discard(v); c.enforcement.pardon(c.me, "scenario reset");
    }
    /** Adam: the leg shot for real, no lab: hip and knee, standing and on the move, one of them till he's back on his feet, and one in the belly to hold it against. */
    static void legFilm() throws java.io.IOException {
        if (!engine()) return;
        int[] lot = lot("Gore: shot in the leg, in the game"); float x = lot[0] + 7f, z = lot[1] + 7f;
        leg("hip standing", x, z, .2f, false, false); leg("knee standing", x, z, .9f, false, true);
        leg("hip walking", x, z, .2f, true, false); leg("knee walking", x, z, .9f, true, false);
        body("belly", x, z, false);
        cleared();
    }
    /** along: 0 is the hip, 1 the knee. walks: he's coming at you. rises: wait for him to get up and film that too */
    private static int retry;
    private static void leg(String name, float x, float z, float along, boolean walks, boolean rises) {
        float z0 = walks ? z + 4 : z; var p = g.player; var eye = g.controller; Npc v = People.make(g, People.Kind.CIVILIAN, x, z0, 0);
        g.teleport(v, x, F, z0); v.duty = null; v.yaw = v.wantYaw = 0; t.frames(12);
        for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 12) g.teleport(o, 20.5f, F, 20.5f);
        g.teleport(p, x, F, z - 5); p.yaw = (float) Math.PI; eye.snapTo(p.yaw); CityChecks005.arm("pistol"); t.frames(45);
        var s = c.loadout.drawn(); if (s != null) s.charges = dark.item.Guns.magazine(s);
        far(v); t.frames(2); t.reel.roll(name); t.frames(10);
        // his mind's off, his legs aren't: they go where they're told
        if (walks) { v.gx = x; v.gy = F; v.gz = z - 4; v.hasGoalPos = true; g.game.commands().agentGoal(v.agent, x, F, z - 4); g.ai.desire(v, rpg.ai.AiSystem.A_GOTO); for (int i = 0; i < 240 && v.z > z + 1; i++) { far(v); t.frames(1); } }
        float hp = v.hp, speed = 0; long was = c.firearms.shots;
        for (int i = 0; i < 60 && v.alive && v.hp >= hp; i++) {
            far(v); float[] j = v.posePts; if (j == null) { t.frames(1); continue; } float[] l = new float[3];
            for (int k = 0; k < 3; k++) l[k] = j[RD_R_HIP * 3 + k] * (1 - along) + j[RD_R_KNEE * 3 + k] * along - (k == 0 ? eye.cx : k == 1 ? eye.cy : eye.cz);
            float len = (float) Math.sqrt(l[0] * l[0] + l[1] * l[1] + l[2] * l[2]), yaw = (float) Math.atan2(-l[0], -l[2]), pitch = (float) Math.atan2(l[1], Math.hypot(l[0], l[2])); eye.camYaw = yaw; eye.camPitch = pitch;
            if (i < 4) { t.frames(1); continue; }
            // one bullet's luck. two hundred down the same line, spread and all, says whether the leg's where it's drawn
            if (i == 4) { int leg = 0, trunk = 0, other = 0; float cone = dark.item.Guns.spread(s, true);
                for (int q = 0; q < 200; q++) { double off = Math.sqrt((q + .5) / 200) * cone, ang = q * 2.39996; float cu = (float) (Math.cos(ang) * off), cv = (float) (Math.sin(ang) * off), fl = (float) Math.hypot(l[0], l[2]);
                    float ux = l[0] / len - l[2] / fl * cu, uy = l[1] / len + cv, uz = l[2] / len + l[0] / fl * cu, un = (float) Math.sqrt(ux * ux + uy * uy + uz * uz); ux /= un; uy /= un; uz /= un;
                    float d = rpg.combat.HitVolumes.ray(g, v, eye.cx, eye.cy, eye.cz, ux, uy, uz, 12, .08f); var on = Float.isFinite(d) ? g.gore.partAt(v, eye.cx + ux * d, eye.cy + uy * d, eye.cz + uz * d) : null;
                    if (on == rpg.combat.Gore.Part.LEG_R || on == rpg.combat.Gore.Part.LEG_L) leg++; else if (on == rpg.combat.Gore.Part.TORSO) trunk++; else other++; }
                System.out.printf(java.util.Locale.ROOT, "    (leg) %s: 200 rounds in a %.3f cone from %.1f m: %d leg, %d trunk, %d other%n", name, cone, len, leg, trunk, other); 
                // no luck in this one: dead straight, down from the hip, where does the leg start?
                float from = 1; for (int q = 0; q <= 50; q++) { float w = q / 50f; float[] m = new float[3]; for (int k = 0; k < 3; k++) m[k] = j[RD_R_HIP * 3 + k] * (1 - w) + j[RD_R_KNEE * 3 + k] * w - (k == 0 ? eye.cx : k == 1 ? eye.cy : eye.cz);
                    float n = (float) Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]), d = rpg.combat.HitVolumes.ray(g, v, eye.cx, eye.cy, eye.cz, m[0] / n, m[1] / n, m[2] / n, 12, .08f);
                    if (Float.isFinite(d) && g.gore.partAt(v, eye.cx + m[0] / n * d, eye.cy + m[1] / n * d, eye.cz + m[2] / n * d) == rpg.combat.Gore.Part.LEG_R) { from = w; break; } }
                System.out.printf(java.util.Locale.ROOT, "    (leg) %s: the leg starts %.0f%% of the way down the thigh%n", name, from * 100); t.need(name + ": the leg starts at the hip", from <= .12f); }
            speed = (float) Math.hypot(v.vx, v.vz); p.yaw = yaw; p.cs.aim = 1; p.cs.reload = 0; eye.fx = l[0] / len; eye.fy = l[1] / len; eye.fz = l[2] / len; eye.aimHeld = true; g.combat.shootCrossbow(p, yaw, pitch); t.frames(1);
        }
        // a pistol throws sixteen centimetres at this range and the hip's seven away: some of them are honest gut shots. This is about legs, so start over
        if (v.hp < hp && !g.gore.legShot(v) && g.gore.of(v).last == rpg.combat.Gore.Part.TORSO && retry < 5) {
            System.out.printf("    (leg) %s: that one went high, again%n", name); eye.aimHeld = false; t.cut(); g.gore.healed(v); v.blood.clear(); g.reactions.cancel(v); g.teleport(v, 16.5f, F, 16.5f); v.hp = v.maxHp(); g.ai.discard(v); c.enforcement.pardon(c.me, "scenario reset"); t.frames(7);
            retry++; leg(name, x, z, along, walks, rises); return;
        }
        t.need(name + ": and it doesn't take all day (" + retry + " went high)", retry < 5); retry = 0;
        t.reel.mark("hit"); boolean hit = v.hp < hp, shot = hit && g.gore.legShot(v); long shots = c.firearms.shots - was; eye.aimHeld = false;
        float down = -1, high = 0; int last = -9; var states = new StringBuilder();
        for (int i = 1; i <= 360; i++) {
            far(v); t.frames(1); var b = v.ragdoll == 0 ? null : g.lastBodies.ragdoll(v.ragdoll); int st = b == null ? -1 : b.state; float hips = b == null ? .9f : b.p[RD_PELVIS * 3 + 1] - F;
            if (st != last) { states.append(String.format(" %d@%.2f", st, i / 60f)); last = st; } if (down < 0 && hips < .3f) down = i / 60f; if (i > 150) high = Math.max(high, hips);
        }
        t.shot("leg-" + name.replace(' ', '-')); near(v); t.frames(20); t.shot("leg-" + name.replace(' ', '-') + "-near"); t.cut();
        System.out.printf("    (leg) %-13s %d shots, hit in %s, hp %.0f of %.0f, he was doing %.2f m/s, hips down after %.2f s, %.2f m at most after 2.5 s, states%s%n", name, shots, g.gore.of(v).last, v.hp, v.maxHp(), speed, down, high, states);
        t.need(name + ": it was his leg", shot); t.need(name + ": down and staying there", down > 0 && high < .3f); if (walks) t.need(name + ": he was walking", speed > .8f);
        if (rises && v.alive) {
            for (int i = 0; i < 2400 && g.gore.legShot(v); i++) t.frames(1);
            t.reel.roll(name + " gets up"); float up = -1, air = 0; states.setLength(0); last = -9;
            for (int i = 1; i <= 540; i++) {
                far(v); t.frames(1); var b = v.ragdoll == 0 ? null : g.lastBodies.ragdoll(v.ragdoll); int st = b == null ? -1 : b.state;
                if (st != last) { states.append(String.format(" %d@%.2f", st, i / 60f)); last = st; } if (b == null) { if (up < 0) up = i / 60f; }
                else if (b.state == 4) air = Math.max(air, Math.min(b.p[RD_L_ANKLE * 3 + 1], b.p[RD_R_ANKLE * 3 + 1]) - F);
            }
            t.shot("leg-" + name.replace(' ', '-') + "-up"); t.cut();
            System.out.printf("    (leg) %s: own feet after %.2f s, his lower ankle never more than %.2f m up on the way, states%s%n", name, up, air, states); t.need(name + ": he got up again", up > 0);
            // Chris: and off home on it. the real bullet, not one I typed in
            g.ui.console.core.set("ai_disabled", "0"); t.reel.roll(name + " walks off"); float went = 0, bad = 0; double from = 0;
            for (int i = 0; i < 300; i++) {
                v.nextThink = g.time + 9; v.waitUntil = 0; v.goal = rpg.ai.Brain.Goal.RETURN; v.spawnX = x; v.spawnZ = z + 9; g.reviewCam = new float[]{v.x - 1.5f, F + 1.15f, v.z + 2.1f, v.x, F + .82f, v.z}; t.frames(1);
                float sp = (float) Math.hypot(v.vx, v.vz); if (sp > .5f) { went += sp; from++; } if (v.injury != null) bad = Math.max(bad, v.injury[rpg.combat.Gore.Part.LEG_R.ordinal()]);
            }
            t.cut(); g.ui.console.core.set("ai_disabled", "1"); System.out.printf(java.util.Locale.ROOT, "    (leg) %s: walks off at %.2f m/s, leg still %.2f hurt, hp %.1f%n", name, went / Math.max(1, from), bad, v.hp);
            if (from <= 60) System.out.printf(java.util.Locale.ROOT, "    (leg) %s: stood there. %s, goal %s, duty %s, legs %s at %d, held %.1f, back till %.1f of %.1f, near %.1f %.1f from %.1f %.1f, he's at %.1f %.1f for %.1f %.1f, reacting %s, stagger %.1f, down %s%n", name, v.lastOutcome, v.goal, v.duty, v.legs == null ? "none" : v.legs.length, v.legAt, v.held, v.backTill, g.time, v.nearTX, v.nearTZ, v.nearPX, v.nearPZ, v.x, v.z, v.spawnX, v.spawnZ, v.reacting, v.cs.staggered, v.wentDown);
            t.need(name + ": and he's limping on it", from > 60 && bad > .12f);
        }
        g.gore.healed(v); v.blood.clear(); if (!v.alive) g.ai.recoverDowned(v, 16.5f, F, 16.5f); else { g.reactions.cancel(v); g.teleport(v, 16.5f, F, 16.5f); }
        v.hp = v.maxHp(); g.ai.discard(v); c.enforcement.pardon(c.me, "scenario reset");
    }
    /** Somewhere to shoot from: out to his side, two and a bit metres off, three metres of bare floor behind it, no other chair in the way. Null if there isn't one. */
    private static float[] spot(Npc v, float floor) {
        for (float a : new float[]{1.57f, -1.57f, 1.3f, -1.3f, 1.8f, -1.8f}) {
            float dx = (float) -Math.sin(v.yaw + a), dz = (float) -Math.cos(v.yaw + a); boolean free = true;
            for (float d = .8f; d <= 3.2f && free; d += .2f) {
                float x = v.x + dx * d, z = v.z + dz * d; for (float up : new float[]{.3f, 1.1f, 1.8f}) if (g.vox.solid((int) Math.floor(x), (int) Math.floor(floor + up), (int) Math.floor(z))) free = false;
                for (var q : g.objects.furniture) if (q.exists() && q.id != v.seatFurniture && Math.abs(q.floor - floor) < 1 && Math.hypot(q.x - x, q.z - z) < .7) free = false;
            }
            if (free) return new float[]{v.x + dx * 2.2f, v.z + dz * 2.2f};
        }
        return null;
    }

    private static void thigh(String name, float x, float z, boolean dies, boolean close) {
        Npc v = People.make(g, People.Kind.CIVILIAN, x, z, 0);
        g.teleport(v, x, F, z); v.duty = null; v.yaw = v.wantYaw = 0; t.frames(12);
        for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 12) g.teleport(o, 20.5f, F, 20.5f);
        var p = g.player;
        g.teleport(p, x, F, z - 5); p.yaw = (float) Math.PI; g.controller.snapTo(p.yaw);
        CityChecks005.arm("pistol"); t.frames(45);
        var s = c.loadout.drawn(); if (s != null) s.charges = dark.item.Guns.magazine(s);
        if (cam) { } else if (close) near(v); else far(v);
        t.frames(2);
        if (!cam) t.reel.roll(name);
        else if (!CityChecksReel.film(name, astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.SIDE, java.util.List.of(v), java.util.List.of())) { System.out.println("    (fall) AstrattoCam found nowhere to stand"); return; }
        else { g.teleport(p, x, F, z - 5); p.yaw = (float) Math.PI; g.controller.snapTo(p.yaw); t.frames(4); }   // it walked the shooter round behind the lens
        if (dies) v.hp = 1;
        long was = c.firearms.shots; float hp = v.hp;
        // his right thigh, not the gap between them
        for (int i = 0; i < 60 && v.alive && v.hp >= hp; i++) {
            var eye = g.controller;
            float[] j = v.posePts; if (j == null) { t.frames(1); continue; }
            // halfway down the thigh, off his own joints. .38 of his height was his hip, and that is what kept getting shot
            float tx = (j[RD_R_HIP * 3] + j[RD_R_KNEE * 3]) / 2, ty = (j[RD_R_HIP * 3 + 1] + j[RD_R_KNEE * 3 + 1]) / 2, tz = (j[RD_R_HIP * 3 + 2] + j[RD_R_KNEE * 3 + 2]) / 2;
            float yaw = (float) Math.atan2(-(tx - eye.cx), -(tz - eye.cz)), pitch = (float) Math.atan2(ty - eye.cy, Math.hypot(tx - eye.cx, tz - eye.cz));
            eye.camYaw = yaw; eye.camPitch = pitch;
            if (i < 4) { t.frames(1); continue; }
            p.yaw = yaw; p.cs.aim = 1; p.cs.reload = 0;
            // the round goes down the camera's line, and that's last frame's until we say otherwise
            float lx = tx - eye.cx, ly = ty - eye.cy, lz = tz - eye.cz, ll = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
            eye.fx = lx / ll; eye.fy = ly / ll; eye.fz = lz / ll; aimed = new float[]{tx, ty, tz, eye.fx, eye.fy, eye.fz};
            eye.aimHeld = true; g.combat.shootCrossbow(p, yaw, pitch);
            t.frames(1);
        }
        long shots = c.firearms.shots - was;
        t.reel.mark("hit");
        var hole = c.firearms.recent.peekLast();
        if (hole != null && aimed != null) {
            float hx = hole.x() + hole.dx() * hole.length(), hy = hole.y() + hole.dy() * hole.length(), hz = hole.z() + hole.dz() * hole.length(), wx = aimed[0] - hx, wy = aimed[1] - hy, wz = aimed[2] - hz, along = wx * hole.dx() + wy * hole.dy() + wz * hole.dz();
            System.out.printf("    (fall) aimed at the middle of the right thigh, passed %.3f m from it, stopped %.2f m short of it%n", Math.sqrt(Math.max(0, wx * wx + wy * wy + wz * wz - along * along)), along);
        }
        long wall = System.nanoTime(), tick0 = t.tickNs, draw0 = t.drawNs;
        System.out.printf("    (fall) %-10s straight after the shot: hit in %s, state %s%n", name, g.gore.of(v).last, v.ragdoll == 0 ? "on his own feet" : String.valueOf(v.reacting));
        float low = 99, rose = 0, still = -1, lx = 0, lz = 0; double start = g.time;
        for (int i = 1; i <= 300; i++) {
            if (cam) { } else if (close) near(v); else far(v);
            t.frames(1);
            var b = v.ragdoll == 0 ? null : g.lastBodies.ragdoll(v.ragdoll);
            if (b == null) continue;
            low = Math.min(low, b.comY); rose = Math.max(rose, b.comY - low);
            float moved = (float) Math.hypot(b.comX - lx, b.comZ - lz); lx = b.comX; lz = b.comZ;
            if (moved > .002f) still = -1; else if (still < 0) still = (float) (g.time - start);
        }
        System.out.printf("    (fall) %-10s %.1f ms a frame: world %.1f, drawing %.1f%n", name, (System.nanoTime() - wall) / 3e8, (t.tickNs - tick0) / 3e8, (t.drawNs - draw0) / 3e8);
        t.cut();
        System.out.printf("    (fall) %-10s %d shots, alive %b, hp %.0f of %.0f, still at %.2f s, rose %.2f m, bleed %.2f, hit in %s%n", name, shots, v.alive, v.hp, v.maxHp(), still, rose, g.gore.of(v).bleed, g.gore.of(v).last);
        if (!dies) t.need("shot through the thigh, he's still on the floor five seconds on", v.ragdoll != 0);
        t.need(name + ": the round went in and he went down", shots > 0 && v.hp < hp && (v.ragdoll != 0 || !v.alive));
        g.gore.healed(v); v.blood.clear();
        if (!v.alive) g.ai.recoverDowned(v, 16.5f, F, 16.5f); else { g.reactions.cancel(v); g.teleport(v, 16.5f, F, 16.5f); }
        v.hp = v.maxHp(); g.ai.discard(v);
        c.enforcement.pardon(c.me, "scenario reset");
    }

    private static float[] at(Npc v) { var b = v.ragdoll == 0 ? null : g.lastBodies.ragdoll(v.ragdoll); return b == null ? new float[]{v.x, v.y + .9f, v.z} : new float[]{b.comX, b.comY, b.comZ}; }
    /** over your shoulder, more or less */
    private static void far(Npc v) { float[] o = at(v); g.reviewCam = new float[]{v.x + 2.4f, F + 1.65f, v.z - 3.6f, o[0], Math.max(F + .35f, o[1] - .1f), o[2]}; }
    private static void near(Npc v) { float[] o = at(v); g.reviewCam = new float[]{o[0] + 1.25f, Math.max(F + .8f, o[1] + .35f), o[2] - 1.15f, o[0], o[1], o[2]}; }
}
