package dark;

import static dark.CityChecks.*;

import dark.world.DevCity;
import java.util.*;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.objects.GroundItem;

/** Things that got reported, so they don't come back. CITY_ONLY=gunOffTheFloor,musicPlays */
final class CityChecksReported {
    private CityChecksReported() {}

    /** Shoot a man and his gun's yours: how long till it can be picked up, looking at it from where you'd stand. */
    static void gunOffTheFloor() {
        t.section("Reported: picking up a gun somebody just dropped");
        g.ui.console.core.set("ai_disabled", "1");
        int tried = 0, got = 0; double worst = 0; List<String> bad = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            float[] q = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 4);
            Npc n = dark.ai.People.make(g, i % 2 == 0 ? dark.ai.People.Kind.DEMONIOS : dark.ai.People.Kind.POLICE, q[0], q[1], 0);
            var was = n.eq.get(ItemDef.Slot.MAIN); if (was == null || !dark.item.CityItems.firearm(was.def)) { if (was != null) g.state.burn(was.def, was.amount); var gun = new rpg.item.ItemStack(dark.item.CityItems.PISTOL, 1); n.eq.set(ItemDef.Slot.MAIN, gun); g.state.mint(gun.def, 1); }
            n.sheathed = false; double a = i * Math.PI / 4; g.teleport(g.player, q[0] + (float) Math.sin(a) * 1.5f, DevCity.FLOOR, q[1] + (float) Math.cos(a) * 1.5f); g.player.sheathed = true; t.frames(20);
            Set<Long> old = new HashSet<>(); for (var o : g.objects.near(q[0], q[1], 8)) old.add(o.id);
            g.combat.bleedOut(n, g.player.id); double fell = g.time, lay = -1; GroundItem gun = null; boolean ok = false; String why = "never dropped";
            while (g.time - fell < 6 && !ok) {
                t.frames(2);
                if (gun == null) for (var o : g.objects.near(q[0], q[1], 8)) if (o instanceof GroundItem gi && !old.contains(gi.id) && dark.item.CityItems.firearm(gi.stack.def)) { gun = gi; lay = g.time; break; }
                if (gun == null) continue;
                if (gun.removed) { ok = true; break; }
                // walk up to it if it skidded off, eyes on it
                float dx = gun.x - g.player.x, dz = gun.z - g.player.z; double d = Math.hypot(dx, dz);
                g.controller.snapTo((float) Math.atan2(-dx, -dz)); g.controller.in.forward = d > 1.2 ? 1 : 0;
                var act = c.klasp.direct; why = (act == null ? "nothing" : act.getClass().getSimpleName()) + (gun != null && !g.player.canStore(gun.stack) ? " (bag full)" : "") + " prompted, " + String.format("%.1f m", d);
                if (act != null) why += " [" + act.label() + (act == gun ? ", the gun" : ", want " + gun.stack.def.name) + ", y " + String.format("%.2f", act.ay()) + ", " + c.klasp.directActions + ", reach: " + (act instanceof rpg.interact.WorldObject w ? w.reach(g, g.player, g.cfg.interactRange) : "-") + "]";
                if (act instanceof GroundItem) why += " press " + c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE) + " refused " + c.klasp.refused + " " + g.interact.of(g.player);
            }
            g.controller.in.forward = 0; double took = lay < 0 ? 9 : g.time - lay; tried++;
            if (ok) { got++; worst = Math.max(worst, took); } else bad.add(n.name + ": " + why);
            System.out.printf("      (reported) %s, body and gun: %s after %.1f s%n", n.name, ok ? "taken" : "NOT taken (" + why + ")", took);
            for (var o : g.objects.near(q[0], q[1], 8)) if (o instanceof GroundItem gi && !old.contains(gi.id) && !gi.removed) { gi.vanish(g); g.state.burn(gi.stack.def, gi.stack.amount); }
            for (var bag : g.player.grids()) for (int k = 0; k < bag.size(); k++) { var it = bag.get(k); if (it != null && it.def.slot == ItemDef.Slot.MAIN) { bag.set(k, null); g.state.burn(it.def, it.amount); } }
            var mine = g.player.eq.get(ItemDef.Slot.MAIN); if (mine != null) { g.player.eq.set(ItemDef.Slot.MAIN, null); g.state.burn(mine.def, mine.amount); }
            g.ai.discard(n); t.frames(10);
        }
        t.need("every gun comes up off the floor (" + got + " of " + tried + " " + bad + ")", got == tried);
        System.out.println("      (reported) the body would have had the prompt " + c.klasp.overBody + " times");
        t.need("and straight away (" + String.format("%.1f", worst) + " s at worst)", worst < 2);
    }
    /** The loading track at everybody's normal settings: does anything come out of the speakers? */
    static void musicPlays() {
        t.section("Reported: the loading music");
        var p = new rpg.Preferences(); p.mix(g.game.commands());
        float[] pcm = rpg.audio.Sfx.prepareMusic("music/paradise_loading.ogg", 28.2).join();
        t.need("the track's there", pcm != null && pcm.length > 100000);
        long v = rpg.audio.Sfx.music(g.game, pcm, .75f, .2f); float peak = 0;
        for (int i = 0; i < 90; i++) { t.frames(1); try { Thread.sleep(15); } catch (InterruptedException e) { break; } peak = Math.max(peak, g.game.engine().audioStats().busPeak[1]); }
        rpg.audio.Sfx.stopMusic(g.game, v, .1f);
        t.need("and you can hear it (peak " + String.format("%.3f", peak) + ")", peak > .02f);
        p.music = 0; t.need("the slider's its own", p.music == 0 && p.ui > 0);
    }
    /** Type it in the console and you're gone: not drawn, not fought, not looked at. */
    static void goneIsGone() {
        t.section("Reported: invisible means invisible");
        var core = g.ui.console.core; core.set("ai_ignore_player", "0"); g.state.minutes = Math.floor(g.state.minutes / 1440) * 1440 + 13 * 60;
        float[] q = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 6, 6); g.teleport(g.player, q[0], DevCity.FLOOR, q[1]); core.run("immortal", true);
        List<Npc> on = new ArrayList<>(); var kinds = List.of(dark.ai.People.Kind.DEMONIOS, dark.ai.People.Kind.POLICE, dark.ai.People.Kind.CIVILIAN, dark.ai.People.Kind.KINFOLK);
        for (int i = 0; i < 4; i++) { double a = i * Math.PI / 2; Npc n = dark.ai.People.make(g, kinds.get(i), q[0] + (float) Math.sin(a) * 3, q[1] + (float) Math.cos(a) * 3, 0); if (i != 2) { n.provokedBy = g.player.id; n.provokedUntil = g.time + 60; n.fightTarget = g.player.id; } on.add(n); }
        t.frames(60); int before = 0; for (Npc n : g.npcs) if (n.fightTarget == g.player.id) before++;
        float dx = 0, dz = 4.5f; g.reviewCam = new float[]{q[0] + dx, DevCity.FLOOR + 2.4f, q[1] + dz, 0, -.32f, -1}; t.frames(3); t.shot("invisible-0-off");
        double off = g.time; core.run("invisible", true); t.need("the command's on", g.notarget()); t.frames(3); t.shot("invisible-1-on");
        t.need("they were on you before (" + before + ")", before > 0);
        int fights = 0, knows = 0, stares = 0, frames = 0; float hp = g.player.hp;
        for (int i = 0; i < 600; i++) {
            t.frames(1); frames++;
            for (Npc n : g.npcs) { if (!n.loaded) continue; if (n.fightTarget == g.player.id || n.hunt != null && n.hunt.target == g.player.id) fights++; var w = n.aware.get(g.player.id); if (g.ai.canSee(n, g.player) || w != null && (w.level > 0 || w.seenAt >= off || w.heardAt >= off)) knows++; if (n.lookAt == g.player.id && n.lookUntil > g.time) stares++; }
            if (i == 200) t.shot("invisible-2-later");
        }
        t.need("nobody fights or hunts you (" + fights + ")", fights == 0); t.need("nobody knows you're there (" + knows + ")", knows == 0); t.need("nobody looks at you (" + stares + ")", stares == 0); t.need("nobody hurts you", g.player.hp >= hp - .01f);
        core.run("invisible", true); t.need("and back again", !g.notarget()); t.frames(5); t.shot("invisible-3-back");
        g.reviewCam = null; core.run("immortal", true); for (Npc n : on) g.ai.discard(n);
    }
}
