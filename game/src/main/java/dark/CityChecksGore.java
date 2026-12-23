package dark;

import dark.ai.People;
import dark.world.DevCity;
import rpg.ai.Npc;
import rpg.combat.Gore;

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
    private static void body(String name, float x, float z, boolean shove) {
        Npc v = People.make(g, People.Kind.CIVILIAN, x, z, 0); var p = g.player;
        g.teleport(v, x, F, z); v.duty = null; v.yaw = v.wantYaw = 0; t.frames(12);
        for (Npc o : g.npcs) if (o != v && o.alive && o.loaded && Math.hypot(o.x - x, o.z - z) < 12) g.teleport(o, 20.5f, F, 20.5f);
        g.teleport(p, x, F, z - 5); p.yaw = (float) Math.PI; g.controller.snapTo(p.yaw); CityChecks005.arm("pistol"); t.frames(45);
        var s = c.loadout.drawn(); if (s != null) s.charges = dark.item.Guns.magazine(s);
        far(v); t.frames(2); t.reel.roll(name); t.frames(10); float hp = v.hp;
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
