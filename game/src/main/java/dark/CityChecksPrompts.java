package dark;

import static dark.CityChecks.*;

import dark.klasp.Klasp;
import dark.klasp.Klasp.Slot;
import dark.world.DevCity;
import java.io.File;
import java.util.*;
import rpg.ai.Npc;
import rpg.item.ItemStack;
import rpg.ui.Hud;
import rpg.ui.Ui2D;

/** Everything the game says to you, all of it at once, at every size. CITY_ONLY=promptGallery,promptGalleryNight,promptFlood,promptFit,promptSwitch,promptLabels */
final class CityChecksPrompts {
    private CityChecksPrompts() {}
    /** Pinned to things in the world, or the whole screen: these are allowed to pass under the rest. */
    private static final Set<String> WORLD = Set.of("", "overlays", "city.glyphs", "city.signs", "city.laser", "prompt", "radial", "death", "arrested", "pause", "menu", "dialogue", "offer", "city.map", "frame", "lock");   // the lock dims the whole screen behind it, that ain't a crash
    /** These sit on a panel of their own, so every letter has to be on it. */
    private static final Set<String> SLAB = Set.of("city.talk", "city.klasp", "city.queue", "city.qte", "city.cover", "city.task", "city.custody", "city.needs", "city.fight", "city.dispatch", "target", "sneak", "work", "offer", "dialogue", "menu", "city.range");
    private static final List<String> seen = new ArrayList<>();
    private static String when = "day";

    // ------------------------------------------------------------------ the tape measure
    /** Fills and letters together, by who drew them: left, top, right, bottom. */
    private static Map<String, float[]> measure(int w, int h) {
        var tr = t.ui.trace = new Ui2D.Trace();
        try { rpg.MainAccess.drawGame(g, t.gfx, t.ui, t.hud, w, h, 1 / 60f); } finally { t.ui.trace = null; }
        last = tr;
        var all = new LinkedHashMap<String, float[]>();
        for (var e : tr.fills.entrySet()) all.put(e.getKey(), e.getValue().clone());
        for (var q : tr.words) {
            if (q.alpha() < .1f || q.text().isBlank()) continue;
            float[] b = all.computeIfAbsent(q.from(), k -> new float[]{1e9f, 1e9f, -1e9f, -1e9f});
            b[0] = Math.min(b[0], q.x()); b[1] = Math.min(b[1], q.y()); b[2] = Math.max(b[2], q.x() + q.w()); b[3] = Math.max(b[3], q.y() + q.h());
        }
        all.values().removeIf(b -> b[2] < b[0]);
        return all;
    }
    private static Ui2D.Trace last;
    /** What's wrong with the frame, in words. Nothing: all good. */
    static List<String> faults(int w, int h) {
        var at = measure(w, h); var bad = new ArrayList<String>();
        var ids = at.keySet().stream().filter(k -> !WORLD.contains(k)).toList();
        for (String id : ids) {
            float[] b = at.get(id);
            if (b[0] < -.5f || b[1] < -.5f || b[2] > w + .5f || b[3] > h + .5f) bad.add(id + " runs off the screen " + box(b));
            if (hits(b, new float[]{w / 2f - 14, h / 2f - 14, w / 2f + 14, h / 2f + 14}, 0)) bad.add(id + " covers the crosshair " + box(b));
        }
        for (int i = 0; i < ids.size(); i++) for (int j = i + 1; j < ids.size(); j++)
            if (hits(at.get(ids.get(i)), at.get(ids.get(j)), 1)) bad.add(ids.get(i) + " " + box(at.get(ids.get(i))) + " over " + ids.get(j) + " " + box(at.get(ids.get(j))));
        for (var q : last.words) {
            if (q.alpha() < .1f || q.text().isBlank()) continue;
            float[] b = last.fills.get(q.from());
            if (SLAB.contains(q.from()) && (b == null || q.x() < b[0] - .5f || q.x() + q.w() > b[2] + .5f || q.y() < b[1] - .5f || q.y() + q.h() > b[3] + .5f)) bad.add(q.from() + " spills \"" + q.text() + "\"");
            if (!WORLD.contains(q.from()) && q.text().endsWith("...")) bad.add(q.from() + " cuts \"" + q.text() + "\"");
        }
        return bad;
    }
    private static boolean hits(float[] a, float[] b, float slack) { return a[0] < b[2] - slack && b[0] < a[2] - slack && a[1] < b[3] - slack && b[1] < a[3] - slack; }
    private static String box(float[] b) { return String.format("[%.0f,%.0f %.0fx%.0f]", b[0], b[1], b[2] - b[0], b[3] - b[1]); }
    private static String words(String from) { var b = new StringBuilder(); for (var q : last.words) if (q.from().equals(from) && q.alpha() >= .1f) b.append(b.isEmpty() ? "" : " | ").append(q.text()); return b.toString(); }

    /** A picture at a size of our choosing. */
    private static void shotAt(String name, int w, int h) {
        if (t.shots == null) return;
        rpg.MainAccess.drawGame(g, t.gfx, t.ui, t.hud, w, h, 1 / 60f); rpg.MainAccess.shot(t.gfx, w, h, new File(t.shots, name + ".png"));
    }
    /** One of the gallery: it's really up, it's tidy, and here's a picture. */
    private static void snap(String name, String... up) {
        var bad = faults(t.win.width, t.win.height); var at = measure(t.win.width, t.win.height);
        for (String id : up) { if (!at.containsKey(id)) bad.add(id + " isn't up"); else System.out.println("[Prompts] " + when + " " + name + " " + id + " " + box(at.get(id)) + ": " + words(id)); }
        t.shot("pu-" + when + "-" + name); seen.add(name);
        t.need(when + " " + name + ": up and tidy" + (bad.isEmpty() ? "" : " " + bad), bad.isEmpty());
    }
    private static void scene(String name, Runnable r) {
        try { CityChecks004.relax(); c.notices.queue.clear(); r.run(); }
        catch (RuntimeException e) { e.printStackTrace(System.out); t.need(when + " " + name + " could be set up (" + e + ")", false); }
        finally { t.hud.closeAll(); t.hud.closeDialog(); c.klasp.aimHeld = false; g.reviewCam = null; t.ui.mx = t.ui.my = -50; t.ui.click = t.ui.rclick = false; }
        t.frames(20);
    }

    // ------------------------------------------------------------------ the gallery
    static void promptGallery() { when = "day"; gallery(13); }
    static void promptGalleryNight() { when = "night"; gallery(23); CityChecksEvents.hour(13); }

    private static void ai(boolean on) { g.ui.console.core.set("ai_disabled", on ? "0" : "1"); }
    private static Npc plain() { for (Npc n : g.npcs) if (n.alive && n.loaded && !n.watch() && !n.soldier && n.routine != null && c.recovery != null && !c.recovery.isDowned(n) && c.roles.role(n.id) == dark.role.Roles.Role.CIVILIAN) return n; return null; }
    /** Somebody in front of you on open ground. */
    static float[] stage(Npc n, float gap) {
        float[] p = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 5);
        t.at(p[0], DevCity.FLOOR, p[1], 0); g.controller.camPitch = -.12f;
        for (Npc o : g.npcs) if (o != n && o.alive && Math.hypot(o.x - p[0], o.z - p[1]) < 9) g.teleport(o, p[0] + 26, DevCity.FLOOR, p[1] + 20 + o.id % 9);
        if (n != null) { n.duty = null; n.fightTarget = 0; g.teleport(n, p[0], DevCity.FLOOR, p[1] - gap); n.yaw = n.wantYaw = (float) Math.PI; }
        t.frames(6); return p;
    }

    private static void gallery(double hour) {
        t.section("Prompts, " + when + ": one of everything");
        CityChecksEvents.bind(); CityChecks004.fresh(); CityChecksEvents.hour(hour); ai(false);
        var k = c.klasp; Npc who = plain();
        if (!t.need("somebody to talk to", who != null)) return;
        scene("door", () -> {
            rpg.objects.Door d = null; for (var q : g.objects.doors()) if (!q.locked && !q.open && !q.fenceGate && !q.cellDoor && DevCity.inCity(q.x, q.z)) { d = q; break; }
            toDoor(d); snap("door", "city.klasp");
            d.setLocked(g, true); long owner = d.owner; if (d.owner == 0) d.owner = who.id; t.frames(12); snap("door-locked", "city.klasp"); d.owner = owner; d.setLocked(g, false);
        });
        scene("greet", () -> { k.social.history.remove(who.id); stage(who, 2.2f); k.aimHeld = true; t.frames(14); snap("greet", "city.klasp"); k.press(Slot.POSITIVE); t.frames(12); snap("greet-wait", "city.klasp"); t.frames(90); k.press(Slot.POSITIVE); t.frames(12); snap("talk", "city.klasp"); });
        scene("search", () -> { stage(null, 0); k.aimHeld = true; t.frames(14); snap("aim-nobody"); });
        scene("medic", () -> { Npc m = CityChecks005.res("medic"); k.social.history.remove(m.id); stage(m, 2.2f); k.aimHeld = true; t.frames(14); snap("medic", "city.klasp"); });
        scene("gunpoint", () -> { stage(who, 3.2f); c.loadout.draw(CityChecks004.gun()); t.frames(30); k.aimHeld = true; t.frames(60); snap("gunpoint", "city.klasp", "city.weapon"); });
        scene("fight", () -> { stage(who, 1.3f); k.aimHeld = true; t.frames(12); k.attackPress(); t.frames(16); snap("fight", "city.fight"); k.aimHeld = false; k.swallowAttack = false; who.fightTarget = 0; t.frames(200); });
        scene("till", () -> { var s = c.stores.get("store"); clearWitnesses(DevCity.place("store")); s.drawerOpen = false; var f = furniture("store/Store counter"); t.at(f.x - 1.25f, f.floor, f.z - rpg.render.Props.registerX(f.depth()) - .55f * g.controller.shoulder, -(float) Math.PI / 2);
            g.controller.camPitch = (float) Math.atan2(f.floor + 1.17f - g.player.eyeY() - .15f, 1.25f + rpg.render.Props.registerZ(f.width())); g.controller.syncCamera(); t.frames(12); snap("till", "city.klasp"); });
        scene("counter", () -> { use("store/Store counter"); t.hud.closeAll(); t.frames(14); snap("counter-closed", "city.klasp"); });
        restoreWitnesses();
        scene("atm", () -> { use("plaza/ATM"); t.hud.closeAll(); t.frames(14); snap("atm", "city.klasp"); });
        scene("pickup", () -> {
            float[] p = stage(null, 0); var chips = new ItemStack(dark.item.CityItems.CHIPS, 1, c.me, false, 0); g.state.mint(dark.item.CityItems.CHIPS, 1); var gi = g.objects.drop(chips, p[0], DevCity.FLOOR + .1f, p[1] - 1.1f);
            g.controller.camPitch = -.45f; t.frames(20); snap("pickup", "city.glyphs"); k.press(Slot.POSITIVE); t.frames(6);
        });
        scene("pet", () -> { stage(null, 0); var a = g.animals.spawnNew(rpg.animal.Species.DOG, false, false, g.player.x, g.player.z - .88f, null, 0, 0); a.owner = a.commandBy = g.player.id; a.stayX = a.x; a.stayZ = a.z; a.command = rpg.animal.Animal.Command.STAY; g.controller.snapTo(0); g.controller.camPitch = -.31f; t.frames(18); try { snap("pet", "city.klasp"); } finally { g.animals.remove(a); } });
        scene("smoke", () -> {
            stage(null, 0); var brand = dark.item.CityItems.SPHYNX; g.give(g.player, brand, 1); g.items.perform(g.player, g.player.inv.first(brand), "smoke"); t.frames(170); snap("smoke", "city.klasp");
            k.press(Slot.NEGATIVE); t.frames(80);
        });
        scene("cover", () -> { float[] p = stage(null, 0); int x = (int) Math.floor(p[0]), z = (int) Math.floor(p[1]); g.setBlock(x, DevCity.FLOOR, z - 2, rpg.world.Blocks.STONE); t.at(x + .5f, DevCity.FLOOR, z + .2f, 0); c.cover.toggle(g.player); t.frames(90); try { snap("cover", "city.cover"); } finally { if (c.cover.active()) c.cover.toggle(g.player); c.cover.cancel("checked"); g.setBlock(x, DevCity.FLOOR, z - 2, rpg.world.Blocks.AIR); } });
        scene("sneak", () -> { stage(who, 5); g.controller.in.sneak = true; g.player.sneaking = true; t.frames(20); snap("sneak", "sneak"); g.controller.in.sneak = false; g.player.sneaking = false; });
        scene("wheel", () -> { stage(null, 0); t.hud.radial.openInPlay(); t.hud.radial.pointer(10, -90); t.frames(12); snap("wheel"); t.hud.radial.open = false; });
        scene("lock", () -> {
            rpg.objects.Door d = null; for (var q : g.objects.doors()) if (!q.open && !q.fenceGate && !q.cellDoor && q.owner != 0 && q.owner != g.player.id) { d = q; break; }
            g.give(g.player, rpg.item.Items.LOCKPICK, 1); t.frames(30); boolean was = d.locked; d.setLocked(g, true); toDoor(d); g.lockpicking.start(g.player, d); t.frames(40); snap("lockpick");
            if (t.hud.picking != null) { g.lockpicking.abandon(t.hud.picking); t.hud.picking = null; } d.setLocked(g, was);
        });
        scene("offer", () -> {
            stage(who, 1.6f); who.inv.add(new ItemStack(dark.item.CityItems.DONUT, 1)); g.state.mint(dark.item.CityItems.DONUT, 1);   // they only hand you what heals
            who.offerAgain = -1;
            try { var m = rpg.ai.Brain.class.getDeclaredMethod("offer", Npc.class); m.setAccessible(true); m.invoke(g.ai.brain, who); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            t.frames(20); snap("offer", "offer");
        });
        scene("board", () -> { use("plaza/Notice board"); t.frames(14); snap("notice-board", "dialogue"); });
        scene("bank", () -> { CityChecksEvents.hour(13); atWork("teller"); use("bank/Bank counter"); t.frames(14); snap("bank", "dialogue"); CityChecksEvents.hour(hour); });
        scene("deal", () -> { var d = c.market.dealers.values().stream().findFirst().orElse(null); if (d == null) return; Npc n = c.market.npc(d); stage(n, 1.8f); d.discovered = true; c.services.trade(d); t.frames(14); if (t.hud.dialog != null) snap("deal", "dialogue"); });
        scene("menu", () -> { stage(null, 0); g.give(g.player, dark.item.CityItems.CHIPS, 1); t.hud.toggle(Hud.Scene.INVENTORY); t.frames(20); var in = g.player.inv; int slot = in.first(dark.item.CityItems.CHIPS);
            for (int x = 0; x < in.w && !t.hud.menuOpen(); x++) for (int y = 0; y < in.h && !t.hud.menuOpen(); y++) { float[] at = t.hud.cellOnScreen(in, x + .5f, y + .5f); if (at == null) continue; t.ui.mx = at[0]; t.ui.my = at[1]; t.ui.rclick = true; hud(); t.ui.rclick = false; }
            hud(); hud(); snap("item-menu", "menu"); });
        scene("money", () -> { stage(null, 0); fixture(dark.econ.Money.pocket(c.me), 120); c.notices.money("+$120"); t.frames(24); snap("money", "city.queue", "city.status"); });
        scene("task", () -> { stage(null, 0); String no = c.tasks.start("omar_groceries"); if (no != null) for (var d : c.tasks.defs.values()) if (c.tasks.start(d.id()) == null) break; t.frames(24); snap("task", "city.task", "city.queue"); if (c.tasks.active != null) c.tasks.abandon(); t.frames(12); snap("task-dropped", "city.queue"); });
        scene("refused", () -> { c.tools.take(g.player, dark.tools.Tools.Tool.LOCKPICK);   // with a pick on you it starts pickin', and it should
            rpg.objects.Door d = null; for (var q : g.objects.doors()) if (!q.open && !q.fenceGate && !q.cellDoor && q.owner != 0 && q.owner != g.player.id && DevCity.inCity(q.x, q.z)) { d = q; break; } boolean was = d.locked; d.setLocked(g, true); toDoor(d); k.press(Slot.POSITIVE); t.frames(14); snap("refused", "city.queue", "city.klasp"); d.setLocked(g, was); });
        scene("needs", () -> { stage(null, 0); var n = c.needs; float a = n.hunger, b = n.rest, f = n.fatigue; n.hunger = n.rest = n.fatigue = .97f; t.frames(24); snap("needs", "city.needs", "city.queue"); n.hunger = a; n.rest = b; n.fatigue = f; t.frames(4); });
        scene("warning", () -> { stage(null, 0); c.notices.sceneWarning("Step back"); t.frames(20); snap("warning", "city.queue"); c.notices.clearSceneWarning(); });
        scene("wanted", () -> { stage(null, 0); report(); c.enforcement.devWanted(3); long till = System.nanoTime(); for (int i = 0; i < 260 && c.dispatch.now == null; i++) t.frames(1); t.frames(150); snap("wanted", "city.dispatch", "city.stars"); c.enforcement.devWanted(0); CityChecks004.fresh(); CityChecksEvents.hour(hour); ai(false); });
        scene("range", () -> { c.loadout.draw(CityChecks004.gun()); String no = c.range.start(); t.frames(30);
            // eight to eight, same as the shop: at night there's nobody to pay, so no range
            if (c.trade.open("gunstore")) snap("range", "city.range"); else { t.need(when + " range is shut: " + no, no != null && !c.range.active); snap("range-shut"); } c.range.active = false; });
        scene("mugging", () -> { ai(true); CityChecksEvents.street(340); var r = CityChecksEvents.startMugging(); if (r == null || !CityChecksEvents.until(r, "demand", 45)) throw new IllegalStateException("nobody came"); if (when.equals("day")) CityChecksEvents.hour(13); t.frames(14); snap("mugging", "city.klasp"); k.press(Slot.POSITIVE); t.frames(100); snap("mugging-paid", "city.queue"); r.done = true; c.events.update(0); ai(false); });
        scene("arrest", () -> {
            Npc o = CityChecks005.res("officer"); stage(o, 1.6f); ai(true); c.arrests.player(o, false);
            for (int i = 0; i < 60 * 14 && c.klasp.qte.current == null; i++) t.frames(1);
            t.frames(6); k.press(Slot.POSITIVE); t.frames(3); snap("arrest", "city.qte");
            for (int i = 0; i < 60 * 12 && c.arrests.busy(); i++) { if (i % 5 == 0) k.press(Slot.POSITIVE); t.frames(1); } t.frames(20); snap("broke-free", "city.queue"); CityChecks004.fresh(); CityChecksEvents.hour(hour); ai(false);
        });
        scene("jail", () -> { c.law.devCustody(false, 3); t.frames(120); snap("jail", "city.custody"); c.law.release(); t.frames(24); snap("released", "city.queue"); CityChecksEvents.hour(hour); });
        scene("body", () -> {
            stage(who, 1.3f); ai(true); g.combat.bleedOut(who, c.me); t.frames(60); ai(false); rpg.objects.Corpse b = null; for (var o : g.objects.all()) if (o instanceof rpg.objects.Corpse q && q.body == who.id) b = q; if (b == null) throw new IllegalStateException("no body");
            g.teleport(g.player, b.x + 1.2f, g.player.y, b.z); g.controller.snapTo((float) Math.atan2(1.2f, 0)); t.frames(21); snap("body", "city.klasp"); k.interactHeld = true; k.press(Slot.POSITIVE); t.frames(13); snap("body-hold", "city.klasp"); k.interactHeld = false; t.frames(6);
        });
        CityChecks004.fresh(); ai(true);
    }
    private static void hud() { t.shotUiQuiet(v -> t.hud.draw(v, t.win.width, t.win.height, true, 1 / 60f)); }
    private static void toDoor(rpg.objects.Door d) {
        float[] f = CityChecks004.across(d, 1.3f, 1, d.floor); if (g.vox.solid((int) Math.floor(f[0]), (int) d.floor, (int) Math.floor(f[2]))) f = CityChecks004.across(d, 1.3f, -1, d.floor);
        t.at(f[0], d.floor, f[2], (float) Math.atan2(-(d.x - f[0]), -(d.z - f[2]))); t.frames(10);
    }
    /** Somebody saw you, and says so. */
    private static void report() {
        long id = c.enforcement.newIncidentId("CHECK", 0); c.enforcement.incident(id, "ROBBERY", g.player, g.player.x, g.player.z);
        c.enforcement.reportWith(id, "witness:" + CityChecks005.res("officer").id, c.me, Map.of("weapon", "CROSSBOW"), .95f, 1f);
    }
}
