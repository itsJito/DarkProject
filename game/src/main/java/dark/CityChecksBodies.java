package dark;

import dark.ai.People;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.List;
import rpg.ai.Npc;
import rpg.combat.Gore;
import rpg.world.Blocks;

import static dark.CityChecks.*;

/** People getting killed for real, by real guns, and what the body does about it. Photographed on the way down. */
final class CityChecksBodies {
    private CityChecksBodies() {}
    private static float sx, sz;
    private static final int F = DevCity.FLOOR;

    /** Every face there is, on a man, a woman and you, and that they slide from one to the next instead of jumping. */
    static void twentyFaces() {
        t.section("Stress: twenty faces");
        CityChecksEvents.bind(); CityChecksEvents.hour(12);
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        g.ui.console.core.set("ai_disabled", "1");
        c.loadout.holsterHand();
        var all = rpg.render.Faces.Mood.values();
        t.need("a resting face and twenty more (" + (all.length - 1) + ")", all.length == 21);
        String twins = "", nearest = ""; float least = 99;
        for (var a : all) for (var b : all) if (a.ordinal() < b.ordinal()) {
            float d = rpg.render.Faces.apart(a, b);
            if (d < least) { least = d; nearest = a + " and " + b; }
            if (d < 1.6f) twins += a + "/" + b + " ";
        }
        t.need("no two of them the same (closest: " + nearest + ", " + String.format("%.2f", least) + ") " + twins, twins.isEmpty());
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 4);
        Npc man = null, woman = null;
        for (int i = 0; i < 40 && (man == null || woman == null); i++) {
            Npc n = People.make(g, People.Kind.CIVILIAN, spot[0], spot[1], 0);
            if (n.look.glasses == 0 && n.look.mask == 0 && n.look.hat == 0 && (n.look.female ? woman == null : man == null)) { n.duty = null; n.memories.clear(); if (n.look.female) woman = n; else man = n; } else g.ai.discard(n);
        }
        g.teleport(man, spot[0] - .42f, F, spot[1]); g.teleport(woman, spot[0] + .42f, F, spot[1]);
        g.teleport(g.player, spot[0] + 1.26f, F, spot[1]); g.controller.snapTo(0); g.player.yaw = 0;
        man.yaw = man.wantYaw = woman.yaw = woman.wantYaw = 0;
        g.reviewCam = new float[]{spot[0] + .42f, F + 1.66f, spot[1] - 2.15f, spot[0] + .42f, F + 1.6f, spot[1]};
        t.frames(20);
        float jump = 0; String jumpy = "";
        for (var m : all) {
            for (var who : new rpg.actor.Actor[]{man, woman, g.player}) rpg.render.Faces.react(g, who, m, 3);
            float[] last = man.face == null ? null : man.face.clone();
            for (int f = 0; f < 66; f++) {
                t.frames(1);
                if (last != null && man.face != null) for (int i = 0; i < 4; i++) { float d = Math.abs(man.face[i] - last[i]) / (i < 2 ? .1f : .9f); if (d > jump) { jump = d; jumpy = m.name(); } }
                last = man.face == null ? null : man.face.clone();
                if (f == 3 && m == rpg.render.Faces.Mood.HAPPY) t.shot("face-halfway-to-happy");
            }
            t.shot("face-" + String.format("%02d", m.ordinal()) + "-" + m.name().toLowerCase());
        }
        t.need("they slide, they don't snap (most in a frame: " + String.format("%.0f%%", jump * 100) + ", " + jumpy + ")", jump < .5f && jump > 0);
        g.ai.discard(man); g.ai.discard(woman); g.reviewCam = null; g.player.emote = -1;
        g.ui.console.core.set("ai_disabled", "0");
    }
    static void bodiesFall() {
        t.section("Stress: how people go down");
        CityChecksEvents.bind(); CityChecksEvents.hour(13);
        g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
        int[] lot = CityChecksStress.openLot(22, 16);
        g.ui.console.core.set("ai_disabled", "1");
        List<int[]> placed = new ArrayList<>();
        g.plannedEdits = true;
        for (int x = lot[0]; x < lot[0] + 22; x++) for (int z = lot[1]; z < lot[1] + 16; z++) for (int y = F - 1; y < F + 6; y++) {
            int b = y == F - 1 ? Blocks.CONCRETE : Blocks.AIR, dz = z - lot[1];
            if (x >= lot[0] + 15 && x < lot[0] + 19 && y >= F && y < F + Math.min(3, Math.max(0, dz - 8))) b = Blocks.CONCRETE;      // steps, going up away from the street
            if (x >= lot[0] + 1 && x < lot[0] + 6 && dz == 11 && y >= F && y < F + 4) b = Blocks.BRICK;                                // a wall to be shot against
            int was = g.vox.block(x, y, z);
            if (was != b) { placed.add(new int[]{x, y, z, was}); g.setBlock(x, y, z, b); }
        }
        g.plannedEdits = false;
        t.frames(20);
        sx = lot[0] + 10.5f; sz = lot[1] + 9.5f;
        List<String> odd = new ArrayList<>();
        Npc v;
        v = body(sx, F, sz); go(v, "head", "pistol", 5, .94f, 0, odd);
        v = body(sx, F, sz); go(v, "chest", "pistol", 5, .7f, 0, odd);
        v = body(sx, F, sz); go(v, "rifle", "assault_rifle", 7, .7f, 0, odd);
        v = body(sx, F, sz); go(v, "shotgun", "pump_shotgun", 2.4f, .68f, 0, odd);
        v = body(sx, F, sz); go(v, "running", "pistol", 6, .7f, 4.6f, odd);
        v = body(lot[0] + 3.5f, F, lot[1] + 10.3f); go(v, "wall", "assault_rifle", 6, .7f, 0, odd);
        v = body(lot[0] + 16.9f, F + 2, lot[1] + 10.5f); go(v, "steps", "pistol", 6, .7f, 0, odd);
        v = body(sx, F, sz); go(v, "bled", null, 5, 0, 0, odd);
        t.need("nobody's thrown about, floats, or dies standing up: " + odd, odd.isEmpty());
        // a leg gone: down, and down for good
        v = body(sx, F, sz);
        cam(v);
        g.gore.sever(v, Gore.Part.LEG_L, .3f, 1, g.player);
        for (int i = 1; i <= 100; i++) { t.frames(1); if (i == 8 || i == 24 || i == 50 || i == 100) t.shot("body-leg-" + i); }
        t.need("lose a leg and you're on the floor (" + String.format("%.2f", head(v)) + " m)", head(v) < .8f);
        v.hp = v.maxHp(); g.gore.of(v).bleed = .05f; t.frames(420);
        t.need("and you don't hop back up", v.alive && v.reacting && head(v) < 1.0f);
        cam(v); t.shot("body-leg-later");
        clear(v);
        g.ui.console.core.set("ai_disabled", "0");
        g.plannedEdits = true;
        for (int k = placed.size() - 1; k >= 0; k--) { int[] q = placed.get(k); g.setBlock(q[0], q[1], q[2], q[3]); }
        g.plannedEdits = false;
        c.loadout.holsterHand(); g.reviewCam = null;
        c.enforcement.pardon(c.me, "scenario reset");
    }
    private static Npc body(float x, float y, float z) {
        Npc n = People.make(g, People.Kind.CIVILIAN, x, z, 0);
        g.teleport(n, x, y, z); n.duty = null; n.yaw = n.wantYaw = 0;
        t.frames(12);
        return n;
    }
    private static void clear(Npc n) {
        g.gore.healed(n); n.blood.clear();
        if (!n.alive) g.ai.recoverDowned(n, 16.5f, F, 16.5f); else { g.reactions.cancel(n); g.teleport(n, 16.5f, F, 16.5f); }
        n.hp = n.maxHp(); g.ai.discard(n);
        c.enforcement.pardon(c.me, "scenario reset");
    }
    private static void cam(Npc n) {
        for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && Math.hypot(o.x - n.x, o.z - n.z) < 9) g.teleport(o, 20.5f, F, 20.5f);
        g.reviewCam = new float[]{n.x + 2.1f, n.y + 1.45f, n.z - 1.9f, n.x, n.y + .55f, n.z + .35f};
    }
    private static float head(Npc n) { var b = n.ragdoll == 0 ? null : g.lastBodies.ragdoll(n.ragdoll); return b == null ? 9 : b.p[1] - g.vox.groundY(b.p[0], b.p[1] + .3f, b.p[2]); }

    private static void go(Npc v, String name, String gun, float away, float at, float run, List<String> odd) {
        var p = g.player;
        g.teleport(p, v.x, F, v.z - away); p.yaw = (float) Math.PI; g.controller.snapTo(p.yaw);
        if (gun != null) { CityChecks005.arm(gun); t.frames(45); var s = c.loadout.drawn(); if (s != null) s.charges = dark.item.Guns.magazine(s); }
        cam(v);
        if (run > 0) for (int i = 0; i < 24; i++) { v.vx = 0; v.vz = -run; t.frames(1); g.teleport(v, v.x, v.y, v.z - run / 60f); v.vz = -run; }
        cam(v);
        v.hp = 1;
        long was = c.firearms.shots;
        if (gun == null) g.combat.bleedOut(v);
        else for (int i = 0; i < 60 && v.alive; i++) {
            // (the round goes where the camera looks)
            var eye = g.controller;
            float yaw = (float) Math.atan2(-(v.x - eye.cx), -(v.z - eye.cz)), pitch = (float) Math.atan2(v.y + v.height * at - eye.cy, Math.hypot(v.x - eye.cx, v.z - eye.cz));
            eye.camYaw = yaw; eye.camPitch = pitch;
            if (i < 4) { t.frames(1); continue; }
            p.yaw = yaw; p.cs.aim = 1; p.cs.reload = 0;
            g.combat.shootCrossbow(p, yaw, pitch);
            t.frames(1);
        }
        if (v.alive) { odd.add(name + ": still alive after " + (c.firearms.shots - was) + " shots"); clear(v); return; }
        float low = 99, rose = 0, still = -1, lx = 0, lz = 0; double start = g.time;
        for (int i = 1; i <= 330; i++) {
            t.frames(1);
            if (i == 6 || i == 16 || i == 28 || i == 50 || i == 180) t.shot("body-" + name + "-" + i);
            var b = v.ragdoll == 0 ? null : g.lastBodies.ragdoll(v.ragdoll);
            if (b == null) continue;
            low = Math.min(low, b.comY); rose = Math.max(rose, b.comY - low);
            float moved = (float) Math.hypot(b.comX - lx, b.comZ - lz); lx = b.comX; lz = b.comZ;
            if (moved > .002f) still = -1; else if (still < 0) still = (float) (g.time - start);
        }
        System.out.printf("    (body) %-8s still at %.2f s, head %.2f m up, rose %.2f m, slid %.2f m%n", name, still, head(v), rose, Math.hypot(lx - v.x, lz - v.z));
        if (rose > .3f) odd.add(name + " rose " + rose);
        if (still < 0) odd.add(name + " never stops moving");
        if (head(v) > .6f && !name.equals("wall") && !name.equals("steps")) odd.add(name + " ended with the head " + head(v) + " m up");
        clear(v);
    }
}
