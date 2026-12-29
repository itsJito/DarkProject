package dark;

import static dark.CityChecks.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import rpg.ui.Screen;
import rpg.ui.Ui2D;

/** Press everything, listen for a noise. CITY_ONLY=uiSounds */
final class CityChecksUi {
    private CityChecksUi() {}
    private static int cues; private static String last;
    private static int noise() { return cues + (g.sfx == null ? 0 : g.sfx.uiPlayed); }

    static void uiSounds() {
        t.section("Interface: everything you can press makes a noise");
        Ui2D ui = t.ui; var was = ui.voice; var ran = new int[2];
        ui.voice = new Ui2D.Voice() {
            @Override public void cue(String n, boolean device) { cues++; last = n; }
            @Override public int count() { return g.sfx == null ? 0 : g.sfx.uiPlayed; }
        };
        float mx = ui.mx, my = ui.my;
        try {
            var title = new rpg.ui.TitleScreen[1];
            every("title", () -> { title[0] = new rpg.ui.TitleScreen("check"); title[0].settings = () -> { }; return v -> title[0].draw(v, W(), H(), 1 / 60f, false, false); }, ran);
            for (int k = 0; k < 3; k++) { int tab = k; every("settings " + k, () -> { var s = new rpg.ui.SettingsPanel(rpg.Preferences.load(java.nio.file.Path.of("build", "no-such-preferences.json")), p -> { }, false); s.show(); s.page(tab); return v -> s.draw(v, W(), H()); }, ran); }
            var none = new dark.ui.CharacterCreator.Keys(List.of(), false, false, false, false, false, false, false);
            for (int k = 0; k < 4; k++) { int tab = k; every("licence " + k, () -> { var f = new dark.ui.CharacterCreator(); f.tab = tab; return v -> f.draw(v, W(), H(), none); }, ran); }
            every("pause", () -> { g.ui.closeAll(); rpg.MainAccess.pause(t.win, g); settle(90); return hud(); }, ran, 2);
            g.ui.closeDialog();
            var store = c.security.buildings.get("store"); var u = c.leases.units.get("unit_a");
            var screens = new java.util.LinkedHashMap<String, Supplier<Screen>>();
            screens.put("cash machine", () -> new dark.ui.AtmScreen(g));
            screens.put("counter", () -> new dark.ui.CounterScreen(g, "store"));
            screens.put("clothes", () -> new dark.ui.ClothesScreen(g, false));
            screens.put("guns", () -> new dark.ui.GunstoreScreen(g));
            screens.put("jewelry", () -> new dark.ui.JewelryScreen(g));
            screens.put("alarm panel", () -> new dark.ui.SecurityScreens.Panel(g, store));
            screens.put("recorder", () -> new dark.ui.SecurityScreens.Recorder(g, store));
            if (u != null && u.bed != null) screens.put("bed", () -> new dark.ui.BedScreen(g, u.bed));
            for (var e : screens.entrySet()) every(e.getKey(), () -> { g.ui.closeAll(); g.ui.openScreen(e.getValue().get()); settle(3); return hud(); }, ran);
        } finally { ui.voice = was; ui.spots = null; ui.mx = mx; ui.my = my; ui.click = false; g.ui.closeAll(); }
        System.out.println("[Ui] " + ran[0] + " things pressed, " + ran[1] + " switched-off ones");
    }

    private static int W() { return t.win.width; }
    private static int H() { return t.win.height; }
    private static java.util.function.Consumer<Ui2D> hud() { return v -> g.ui.draw(v, W(), H(), true, 1 / 60f); }
    private static void settle(int n) { for (int i = 0; i < n; i++) frame(hud()); }
    private static void frame(java.util.function.Consumer<Ui2D> paint) { t.shotUiQuiet(paint); }

    private static void every(String name, Supplier<java.util.function.Consumer<Ui2D>> open, int[] ran) { every(name, open, ran, 99); }
    /** A fresh one for each press: half of them close it. */
    private static void every(String name, Supplier<java.util.function.Consumer<Ui2D>> open, int[] ran, int most) {
        Ui2D ui = t.ui;
        ui.click = false; ui.mx = ui.my = -50;
        var paint = open.get(); frame(paint);
        ui.spots = new ArrayList<>(); frame(paint);
        List<float[]> spots = ui.spots; ui.spots = null;
        var silent = new StringBuilder(); int n = 0, hovers = 0;
        for (float[] s : spots) {
            if (n >= most) break;
            float x = s[0] + s[2] / 2, y = s[1] + s[3] / 2;
            if (x < 0 || y < 0 || x > W() || y > H()) continue;
            ui.click = false; ui.mx = ui.my = -50;
            paint = open.get(); frame(paint); frame(paint);
            int h0 = noise(); ui.mx = x; ui.my = y; frame(paint); if (noise() > h0) hovers++;
            int k0 = noise(); ui.click = true; frame(paint); ui.click = false;
            n++; ran[s[4] > 0 ? 0 : 1]++;
            if (noise() == k0) silent.append(String.format("(%.0f,%.0f %.0fx%.0f) ", s[0], s[1], s[2], s[3]));
        }
        t.need(name + ": all " + n + " make a noise when pressed, " + hovers + " when pointed at" + (silent.isEmpty() ? "" : ", silent: " + silent), n > 0 && silent.isEmpty());
    }

    /** Stand by the hinge and open it. The door used to go through your arm. CITY_ONLY=lockerHinge */
    static void lockerHinge() {
        t.section("Gun locker: from the hinge side"); CityChecksEvents.bind(); c.loadout.holsterHand(); c.smart.instant = false; g.ui.console.core.set("ai_disabled", "1");
        try {
            for (int k = 1; k <= dark.combat.Loadout.LOCKERS; k += 2) {
                var f = furniture("gunstore/Gun locker " + k); float cs = (float) Math.cos(f.yaw()), sn = (float) Math.sin(f.yaw()), u = k == 1 ? -.28f : -.45f, v = -.95f; g.ui.closeAll(); t.frames(40);
                t.at(f.x + u * cs + v * sn, f.floor, f.z - u * sn + v * cs, f.yaw() + (float) Math.PI); t.frames(12);
                g.reviewCam = new float[]{f.x + 1.5f * cs - 2f * sn, f.floor + 1.7f, f.z - 1.5f * sn - 2f * cs, f.x, f.floor + 1.05f, f.z}; g.interact.request(g.player, f, "svc"); int w = 0;
                while (g.ui.screen == null && w++ < 200) { t.frames(1); if (w % 12 == 0) t.shot("hinge-" + k + "-" + w / 12); }
                float along = (g.player.x - f.x) * cs - (g.player.z - f.z) * sn; t.need(String.format("locker %d opens (%d frames)", k, w), g.ui.screen instanceof dark.ui.LockerScreen); t.need(String.format("he's by the handle, not the hinge (%.2f)", along), along > 0);
                g.reviewCam = null;
            }
        } finally { g.reviewCam = null; g.ui.closeAll(); c.smart.instant = true; g.ui.console.core.set("ai_disabled", "0"); }
    }
    /** Three doors, three lockers. Open one and only that one swings. CITY_ONLY=gunLockers */
    static void gunLockers() {
        t.section("Gun lockers: one at a time");
        CityChecksEvents.bind(); c.loadout.holsterHand(); c.smart.instant = false; g.ui.console.core.set("ai_disabled", "1");
        var ids = new java.util.HashSet<Long>();
        try {
            for (int k = 1; k <= dark.combat.Loadout.LOCKERS; k++) {
                var f = furniture("gunstore/Gun locker " + k); ids.add(f.id); t.need("locker " + k + "'s number outlives a load (" + f.id + ")", rpg.Ids.fixture(f.id));
                g.ui.closeAll(); t.frames(60); float[] at = {f.x, f.z - 1.05f}; t.at(at[0], f.floor, at[1], (float) Math.atan2(-(f.x - at[0]), -(f.z - at[1]))); t.frames(12);
                if (k == 2) { g.controller.camPitch = -.05f; for (int i = 0; i < 40; i++) t.draw(); t.shot("lockers-shut"); }
                g.interact.request(g.player, f, "svc"); int w = 0; while (g.ui.screen == null && w++ < 200) t.frames(1);
                var box = g.ui.screen instanceof dark.ui.LockerScreen l ? l.locker() : null;
                t.need("locker " + k + " opens its own box", box == c.loadout.gunstoreLocker(k));
                int open = 0; for (int j = 1; j <= dark.combat.Loadout.LOCKERS; j++) if (furniture("gunstore/Gun locker " + j).ajar()) open++;
                t.need("only that door's open (" + open + ")", open == 1 && f.ajar());
                var was = g.ui.screen; g.reviewCam = new float[]{f.x + 1.1f, f.floor + 1.8f, f.z - 2.4f, f.x, f.floor + 1f, f.z}; g.ui.screen = null; for (int i = 0; i < 20; i++) t.draw(); t.shot("lockers-open-" + k); g.ui.screen = was; g.reviewCam = null;
            }
            g.ui.closeAll(); t.frames(60);
            t.need("three separate pieces", ids.size() == 3);
            // a gun in number two stays in number two, through a save
            var one = c.loadout.gunstoreLocker(1); var two = c.loadout.gunstoreLocker(2); c.loadout.devStock(); int had = one.contents.stacks().size(); t.need("something in number one", had > 3);
            var gun = one.contents.stacks().stream().filter(q -> dark.item.CityItems.firearm(q.def) && c.loadout.owns(c.me, q)).findFirst().orElseThrow(); long serial = gun.origin;
            t.need("a gun out of one", c.loadout.retrieve(gun, one) == null); var mine = c.loadout.carried().stream().filter(q -> q.origin == serial).findFirst().orElseThrow(); t.need("into two", c.loadout.store(mine, two) == null); t.need("and it's filed there", c.loadout.registeredLocker(mine) == two);   // it's a fresh copy every time it moves
            new rpg.SaveSystem(g).save(rpg.SaveSystem.slot("city-lockers")); new rpg.SaveSystem(g).load(rpg.SaveSystem.slot("city-lockers")); t.frames(5);
            t.need("after a load it's still in two", c.loadout.gunstoreLocker(2).contents.stacks().stream().anyMatch(q -> q.origin == serial)); t.need("and one's got the rest", c.loadout.gunstoreLocker(1).contents.stacks().size() == had - 1);
            // a save from before there were three. LOCKER_SAVE=a real old one
            String old = System.getenv("LOCKER_SAVE");
            if (old != null) { new rpg.SaveSystem(g).load(rpg.SaveSystem.slot(old)); t.frames(5); var l = c.loadout.gunstoreLocker(1).contents.stacks(); System.out.println("    (old save) " + l.stream().map(q -> q.amount + " " + q.def.name).toList());
                t.need("an old save's locker still has its stuff (" + l.size() + ")", l.size() == Integer.parseInt(System.getenv("LOCKER_HAD"))); for (int k = 1; k <= 3; k++) t.need("locker " + k + " is there after an old save", g.objects.get(furniture("gunstore/Gun locker " + k).id) != null && furniture("gunstore/Gun locker " + k).exists()); }
        } finally { g.reviewCam = null; g.ui.closeAll(); c.smart.instant = true; g.ui.console.core.set("ai_disabled", "0"); }
    }

    private static rpg.objects.StorageBox box(rpg.objects.StorageBox.Size z, String use) { return c.storage.all().stream().filter(b -> b.size == z && b.home.startsWith(use)).findFirst().orElse(null); }
    private static void standAt(rpg.objects.StorageBox b) { float[] s = c.storage.stand(b); t.at(s[0], b.body.floor, s[1], s[2]); t.frames(6); }
    private static java.util.Set<String> options(rpg.objects.StorageBox b) { var l = new java.util.LinkedHashSet<String>(); for (var o : b.body.options(g, g.player)) l.add(o.label() + (o.enabled() ? "" : " off")); return l; }
    private static long crimes(String kind) { return g.state.all().stream().filter(e -> e.type().equals("CrimeCommitted") && e.payload().startsWith(kind)).count(); }
    private static List<String> lost() { return g.invariants.check(false).stream().filter(f -> f.startsWith("item conservation") || f.contains("two places")).toList(); }
    /** The box in every home: yours, theirs, picked, smashed, saved. CITY_ONLY=storageBoxes, STORAGE_SAVE=a real old one */
    static void storageBoxes() {
        t.section("Storage boxes"); CityChecksEvents.bind(); var S = c.storage; c.loadout.holsterHand(); var before = lost(); g.ui.console.core.set("ai_ignore_player", "1");
        var u = c.leases.units.get("unit_a"); long tenant = u.tenant; String safe = c.leases.safehouse; c.smart.instant = false;
        try {
            CityChecksEvents.hour(11);
            // everybody's got one
            int homes = 0, stood = 0; var bare = new java.util.TreeMap<String, Integer>(); var sizes = new java.util.EnumMap<rpg.objects.StorageBox.Size, Integer>(rpg.objects.StorageBox.Size.class); var nobody = new ArrayList<String>();
            for (var p : dark.world.DevCity.PLACES) if (p.use == dark.world.DevCity.Use.HOME || p.use == dark.world.DevCity.Use.UNIT) { homes++; if (S.in(p.id) == null) nobody.add(p.id); }
            for (var b : S.all()) { sizes.merge(b.size, 1, Integer::sum); float[] s = S.stand(b); var p = dark.world.DevCity.place(b.home); float[] in = p.has("inside") ? p.point("inside") : p.point("bed");
                if (g.vox.navigation.route(in[0], b.body.floor, in[2], s[0], b.body.floor, s[1], d -> true, false, 0, null, g.time) != null) stood++; else System.out.println("    (storage) can't get to the one in " + b.home); }
            int have = 0; for (var n : g.npcs) if (n.alive && !n.dummy && n.routine != null && n.routine.visitor == null) { if (S.of(n) != null) have++; else bare.merge(n.routine.home + "", 1, Integer::sum); }
            System.out.println("    (storage) " + sizes + ", " + have + " people got one, without: " + bare);
            t.need("a box in all " + homes + " homes, none in " + nobody, nobody.isEmpty()); t.need("you can walk to every one (" + stood + ")", stood == S.all().size()); t.need("all four sizes", sizes.size() == 4);
            t.need("every number outlives a load", S.all().stream().allMatch(b -> rpg.Ids.fixture(b.id) && rpg.Ids.fixture(b.body.id)));
            // yours
            u.tenant = c.me; c.leases.safehouse = "unit_a"; t.frames(400); var mine = S.of(g.player); t.need("the safehouse box is yours", mine != null && mine.home.equals("unit_a") && mine.owner == c.me && mine.mine(g.player));
            standAt(mine); System.out.println("    (storage) yours: " + options(mine)); t.need("open and lock, nothin' to pick", options(mine).equals(java.util.Set.of("Open", "Lock")) || options(mine).equals(java.util.Set.of("Open", "Unlock")));
            // walk round it: near, far, off to the side, eyes level, eyes on it. The prompt you see is klasp's
            int seen = 0, tried = 0; var blind = new ArrayList<String>(); float[] home = S.stand(mine), out = mine.body.front();
            for (float far : new float[]{.95f, 1.3f, 1.7f}) for (float side : new float[]{-1, -.5f, 0, .5f, 1}) for (float look : new float[]{-.12f, -.5f}) {
                float x = mine.x + (float) (out[0] * Math.cos(side) + out[1] * Math.sin(side)) * far, z = mine.z + (float) (out[1] * Math.cos(side) - out[0] * Math.sin(side)) * far;
                if (g.vox.solid((int) Math.floor(x), mine.body.floor, (int) Math.floor(z)) || g.vox.solid((int) Math.floor(x), mine.body.floor + 1, (int) Math.floor(z))) continue;
                t.at(x, mine.body.floor, z, (float) Math.atan2(x - mine.x, z - mine.z)); g.controller.camPitch = look; t.frames(12); tried++;
                if (c.klasp.direct == mine.body) seen++; else blind.add(String.format("%.1f m %.0f deg look %.2f: %s", far, Math.toDegrees(side), look, c.klasp.direct == null ? "nothin'" : c.klasp.direct.label()));
            }
            t.need("the prompt's on it from " + seen + " of " + tried + " spots, not " + blind, tried >= 12 && seen == tried); standAt(mine);
            g.give(g.player, dark.item.CityItems.SODA, 5); g.give(g.player, dark.item.CityItems.BAT, 1); int soda = g.player.inv.first(dark.item.CityItems.SODA), had = g.player.count(dark.item.CityItems.SODA);
            g.interact.request(g.player, mine.body, "box_open"); int w = 0; while (g.ui.container != mine && w++ < 200) t.frames(1); t.need("it opens (" + w + " frames), lid up", g.ui.container == mine && mine.body.ajar());
            t.need("one soda in", S.put(g.player, g.player.inv, soda, 1, mine) == null && mine.contents.count(dark.item.CityItems.SODA) == 1 && g.player.count(dark.item.CityItems.SODA) == had - 1);
            t.need("the bat, turned, in the corner you said", S.put(g.player, g.player.inv, g.player.inv.first(dark.item.CityItems.BAT), 1, mine, new int[]{5, 5, 1}) == null && mine.contents.at(7, 5) >= 0);
            t.need("lock it and you still get in", S.lock(g.player, mine, true) == null && mine.locked && S.take(g.player, mine, mine.contents.first(dark.item.CityItems.SODA), 1) == null); g.ui.closeAll(); t.frames(80); t.need("lid's down after", !mine.body.ajar());
            // theirs
            var them = S.all().stream().filter(b -> b.home.startsWith("home_") && b.owner != 0 && !b.contents.isEmpty() && b.size == rpg.objects.StorageBox.Size.TRUNK).findFirst().orElseThrow(); var who = (rpg.ai.Npc) g.actor(them.owner);
            standAt(them); System.out.println("    (storage) " + who.name + "'s: " + options(them) + " " + them.contents.stacks()); t.need("somebody else's is locked", them.locked && options(them).contains("Open off"));
            t.need("locked means locked", S.take(g.player, them, 0, 1) != null && g.interact.request(g.player, them, "take:0").rejected());
            c.tools.give(g.player, dark.tools.Tools.Tool.LOCKPICK); long lp = crimes("LOCKPICKING"), th = crimes("THEFT"); var go = g.lockpicking.begin(g.player, them); g.lockpicking.work(go); t.need("picked, and it's a crime", !them.locked && crimes("LOCKPICKING") == lp + 1);
            int slot = 0; while (them.contents.get(slot) == null) slot++; var item = them.contents.get(slot).def; int hadIt = g.player.count(item);
            t.need("took the " + item.name + ", that's theft", S.take(g.player, them, slot, 1) == null && crimes("THEFT") == th + 1 && g.player.count(item) == hadIt + 1 && g.player.inv.stacks().stream().anyMatch(q -> q.def == item && q.stolen));
            // the ones without a screen
            var they = S.all().stream().filter(b -> b.home.startsWith("home_") && b != them && b.locked && b.owner != 0 && !b.contents.isEmpty()).findFirst().orElseThrow(); var own = (rpg.ai.Npc) g.actor(they.owner); var thief = g.npcs.stream().filter(n -> n.alive && !n.dummy && n.routine != null && !they.mine(n) && !n.watch()).findFirst().orElseThrow();
            float[] s = S.stand(they); for (var n : List.of(own, thief)) { if (!n.loaded) g.ai.reload(n); } g.ui.console.core.set("ai_disabled", "1"); t.at(s[0] + .1f, they.body.floor, s[1], s[2]); g.teleport(own, s[0], they.body.floor, s[1]); g.teleport(thief, s[0], they.body.floor, s[1]);
            int in0 = 0; while (they.contents.get(in0) == null) in0++; var thing = they.contents.get(in0).def; long t0 = crimes("THEFT"), l0 = crimes("LOCKPICKING");
            String o1 = S.open(own, they), o2 = S.take(own, they, in0, 1); int at = -1; for (int k = 0; k < own.inv.size(); k++) if (own.inv.get(k) != null && own.inv.get(k).def == thing) at = k; String o3 = S.put(own, own.inv, at, 1, they);
            t.need(own.name + " gets in their own, out and back in, no crime (" + o1 + ", " + o2 + ", " + o3 + ")", o1 == null && o2 == null && o3 == null && crimes("THEFT") == t0);
            t.need(thief.name + " can't: " + S.open(thief, they), "Locked".equals(S.open(thief, they))); double since = g.time; int f = 0; while (!S.pick(thief, they, since, dark.property.Storage.PICK_SECONDS) && f++ < 700) t.frames(1);
            t.need("picks it in " + f / 60 + " s, one crime", !they.locked && f > 400 && f < 500 && crimes("LOCKPICKING") == l0 + 1); int k0 = 0; while (they.contents.get(k0) == null) k0++; t.need("and takes, that's theft", S.take(thief, they, k0, 1) == null && crimes("THEFT") == t0 + 1);
            // a bat to it
            var third = S.all().stream().filter(b -> b.home.startsWith("home_") && b != them && b != they && b.contents.stacks().size() > 1 && b.owner != 0).findFirst().orElseThrow(); standAt(third); int inside = third.contents.stacks().size(); long v0 = crimes("VANDALISM"); int hit = 0; var body = third.body;
            while (body.placed && hit++ < 400) g.wreckage.strike(body, hit % 24, body.x, body.floor + .3f, body.z, 60, 0, 0, 1, rpg.item.ItemDef.DamageType.BLUNT, g.player);
            t.frames(90); long floor = g.objects.everything().stream().filter(q -> q instanceof rpg.objects.GroundItem gi && !gi.removed && Math.hypot(gi.x - body.x, gi.z - body.z) < 2.5 && gi.stack.owner == third.owner).count();
            t.need("smashed in " + hit + ", " + floor + " of " + inside + " things on the floor, still theirs", !body.placed && third.contents.isEmpty() && floor >= inside); t.need("and that's a crime", crimes("VANDALISM") > v0); t.shot("storage-smashed");
            // saved
            var gone = lost(); t.need("nothin' made up, nothin' lost: " + gone, gone.equals(before)); var keep = rpg.item.ItemIO.inventory(mine.contents); var theirs = rpg.item.ItemIO.inventory(them.contents); var file = java.nio.file.Path.of("build", "storage.json");
            g.ui.console.core.set("ai_disabled", "0"); t.need("saves and loads", new rpg.SaveSystem(g).save(file) && new rpg.SaveSystem(g).load(file)); t.frames(20);
            t.need("yours is how you left it", rpg.item.ItemIO.inventory(S.in("unit_a").contents).equals(keep) && S.in("unit_a").locked); t.need("theirs too, still unlocked", rpg.item.ItemIO.inventory(S.in(them.home).contents).equals(theirs) && !S.in(them.home).locked); /* a load mends every wreck, always has */ t.need("the smashed one's whole again, but bare", S.in(third.home).body.placed && S.in(third.home).contents.isEmpty()); t.need("books still straight: " + lost(), lost().equals(before));
            String old = System.getenv("STORAGE_SAVE");
            if (old != null) { t.need("an old save loads", new rpg.SaveSystem(g).load(rpg.SaveSystem.slot(old))); t.frames(120); t.need("and everybody's got a box in it", S.all().size() == homes - nobody.size() && S.all().stream().allMatch(b -> b.body.placed)); t.need("with stuff in 'em, books straight: " + lost(), S.all().stream().anyMatch(b -> !b.contents.isEmpty()) && lost().isEmpty());
                long stuck = g.npcs.stream().filter(n -> n.alive && n.loaded && S.all().stream().anyMatch(b -> n.x > b.body.x0 && n.x < b.body.x1 + 1 && n.z > b.body.z0 && n.z < b.body.z1 + 1 && Math.abs(n.y - b.body.floor) < .5)).count(); t.need("nobody's standin' in one (" + stuck + ")", stuck == 0); }
        } finally { u.tenant = tenant; c.leases.safehouse = safe; g.reviewCam = null; g.ui.closeAll(); c.smart.instant = true; g.ui.console.core.set("ai_disabled", "0"); g.ui.console.core.set("ai_ignore_player", "0"); }
    }
    /** What all four look like, shut and open, day and night. CITY_ONLY=storageLooks */
    static void storageLooks() {
        t.section("Storage boxes: how they look"); CityChecksEvents.bind(); c.loadout.holsterHand(); g.ui.console.core.set("ai_disabled", "1"); c.smart.instant = false;
        try {
            for (double h : new double[]{11, 22}) { CityChecksEvents.hour(h); for (var z : rpg.objects.StorageBox.Size.values()) {
                var b = box(z, z == rpg.objects.StorageBox.Size.TRUNK ? "unit_" : "home_"); if (b == null) b = box(z, ""); if (b == null) continue; b.body.show(1); float[] s = c.storage.stand(b), f = b.body.front(); boolean day = h < 12; String tag = z.name().toLowerCase() + (day ? "-day" : "-night");
                t.at(s[0] + f[0] * .5f, b.body.floor, s[1] + f[1] * .5f, s[2]); t.frames(20); t.shot("box-" + tag + "-play");
                g.reviewCam = new float[]{b.x + f[0] * 1.5f - f[1] * .8f, b.body.floor + 1.6f, b.z + f[1] * 1.5f + f[0] * .8f, b.x, b.body.floor + (z.tall == 2 ? .95f : .4f), b.z}; g.teleport(g.player, s[0] + f[0] * 2.2f, b.body.floor, s[1] + f[1] * 2.2f); t.frames(3); t.shot("box-" + tag); b.body.open(g.time, true); t.frames(60); t.shot("box-" + tag + "-open"); b.body.open(g.time, false); g.reviewCam = null;
                if (day) { b.locked = false; var was = b.shares; b.shares = q -> true; standAt(b); var bb = b; int[] n = {0}; g.interact.request(g.player, b.body, "box_open"); g.reviewCam = new float[]{b.x + f[0] * 1.3f - f[1] * 1.5f, b.body.floor + 1.5f, b.z + f[1] * 1.3f + f[0] * 1.5f, b.x, b.body.floor + .7f, b.z}; t.frames(36); t.shot("box-" + tag + "-hands"); g.reviewCam = null; b.shares = was; g.ui.closeAll(); t.frames(40); }
            } }
        } finally { g.reviewCam = null; g.ui.closeAll(); c.smart.instant = true; g.ui.console.core.set("ai_disabled", "0"); }
    }

    // ------------------------------------------------------------------ the case
    private static void ptr(float[] at) { if (at != null) { t.ui.mx = at[0]; t.ui.my = at[1]; } }
    private static void tickUi(boolean click, boolean down, boolean up) { t.ui.click = click; t.ui.down = down; t.ui.released = up; t.draw(); t.ui.click = t.ui.released = false; }
    /** Press on it, pull it over there, let go. */
    private static void drag(float[] from, float[] to) { ptr(from); tickUi(false, false, false); tickUi(true, true, false); ptr(new float[]{(from[0] + to[0]) / 2, (from[1] + to[1]) / 2}); tickUi(false, true, false); ptr(to); tickUi(false, true, false); tickUi(false, false, true); t.ui.down = false; tickUi(false, false, false); }
    private static void hitKey(String k) { t.hud.kit.press(k); tickUi(false, false, false); tickUi(false, false, false); }
    private static rpg.item.ItemStack wearBag(rpg.item.ItemDef d, rpg.item.ItemDef.Slot at) { var s = new rpg.item.ItemStack(d, 1); g.state.mint(d, 1); g.player.eq.set(at, s); return s; }
    /** Clothes on, we ain't animals. */
    static void dress() { for (String sl : List.of("top", "legs", "shoes")) for (var st : c.wardrobe.shop.values()) if (st.slot.equals(sl)) { c.wardrobe.wear(c.wardrobe.add(st.sku, st.name, st.slot, st.index, st.color, "test")); break; } }
    private static void pack() {
        var p = g.player; for (var d : List.of(dark.item.CityItems.SODA, dark.item.CityItems.CHIPS)) g.give(p, d, 6); g.give(p, dark.item.CityItems.BAT, 1); g.give(p, dark.item.CityItems.KNIFE, 1); g.give(p, dark.item.CityItems.DONUT, 3); c.tools.give(p, dark.tools.Tools.Tool.LOCKPICK);
        for (String id : new String[]{"pistol", "ak47"}) { var d = rpg.item.Items.find(id); if (d == null) { for (var m : dark.item.Guns.MODELS.values()) if (dark.item.CityItems.gunClass(rpg.item.Items.find(m.id())) == dark.item.CityItems.Gun.LONG_GUN) { d = rpg.item.Items.find(m.id()); break; } } c.loadout.bought(d); g.give(p, dark.item.Guns.model(d).ammo(), 60); }
    }
    /** What it looks like. CITY_ONLY=caseLook */
    static void caseLook() {
        t.section("The case: how it looks"); CityChecksEvents.bind(); var p = g.player; var u = c.leases.units.get("unit_a"); long ten = u.tenant; String safe = c.leases.safehouse;
        try {
            pack(); CityChecksEvents.hour(11); t.at("plaza", dark.world.DevCity.place("plaza").has("inside") ? "inside" : dark.world.DevCity.place("plaza").points.keySet().iterator().next(), 0);
            // out in the open with his clothes on, like a regular person
            dress();
            float[] free = null; float most = 0; for (int i = -12; i <= 12; i++) for (int j = -12; j <= 12; j++) { float fx = p.x + i, fz = p.z + j, fy = g.vox.groundY(fx, p.y + 1, fz), least = 5; if (Math.abs(fy - p.y) > .3f) continue; for (int a = 0; a < 12 && least > most; a++) { var h = g.vox.ray(fx, fy + .9f, fz, (float) Math.sin(a * Math.PI / 6), 0, (float) Math.cos(a * Math.PI / 6), 5, false); if (h.hit) least = Math.min(least, h.dist); } if (least > most) { most = least; free = new float[]{fx, fy, fz}; } }
            g.teleport(p, free[0], free[1], free[2]); t.frames(60); t.ui.mx = t.ui.my = -50;
            t.hud.toggle(rpg.ui.Hud.Scene.INVENTORY); t.frames(60); t.shot("case-1-pockets"); var bat = p.inv.stacks().stream().filter(s -> s.def == dark.item.CityItems.BAT).findFirst().orElseThrow(); ptr(t.hud.kit.find(bat)); t.frames(4); t.shot("case-2-pointing"); for (var d : List.of(dark.item.CityItems.BAT, dark.item.CityItems.SODA, dark.item.CityItems.DONUT, dark.item.CityItems.KNIFE)) c.hotbar.assignFirstFree(p.inv.get(p.inv.first(d)));
            t.ui.click = true; t.ui.down = true; t.draw(); t.ui.click = false; ptr(t.hud.kit.cell(p.inv, 4, 4)); t.draw(); t.draw(); t.shot("case-3-dragging"); t.ui.down = false; t.ui.released = true; t.draw(); t.ui.released = false; t.hud.closeAll(); t.frames(30);
            var bp = wearBag(rpg.item.Items.BACKPACK, rpg.item.ItemDef.Slot.BACK); var du = wearBag(dark.item.CityItems.STASH_BAG, rpg.item.ItemDef.Slot.DUFFEL); g.state.mint(dark.item.CityItems.SODA, 4); bp.inner.add(new rpg.item.ItemStack(dark.item.CityItems.SODA, 4)); g.state.mint(dark.item.CityItems.BAT, 1); du.inner.add(new rpg.item.ItemStack(dark.item.CityItems.BAT, 1));
            CityChecksEvents.hour(21); t.ui.mx = t.ui.my = -50; t.hud.toggle(rpg.ui.Hud.Scene.INVENTORY); t.frames(60); t.shot("case-4-bags-night"); small("case-4-bags-night-720"); t.frames(40); t.shot("case-4-eyes"); t.hud.casing.turn = 2.6f; t.frames(10); t.shot("case-5-turned"); t.hud.closeAll(); t.frames(30);
            u.tenant = c.me; c.leases.safehouse = "unit_a"; t.frames(400); CityChecksEvents.hour(11); c.smart.instant = false; var b = c.storage.of(p); standAt(b); g.interact.request(p, b.body, "box_open"); t.frames(30); t.shot("case-6-opening"); int w = 0; while (g.ui.container != b && w++ < 200) t.frames(1); t.frames(40);
            for (var d : List.of(dark.item.CityItems.SODA, dark.item.CityItems.CHIPS)) c.storage.put(p, p.inv, p.inv.first(d), 2, b); t.frames(20); ptr(t.hud.kit.find(b.contents.stacks().get(0))); t.frames(3); t.shot("case-7-trunk"); small("case-7-trunk-720"); t.hud.closeAll(); t.frames(60);
            for (var z : new rpg.objects.StorageBox.Size[]{rpg.objects.StorageBox.Size.CABINET, rpg.objects.StorageBox.Size.FOOTLOCKER}) { var q = box(z, "home_"); if (q == null) continue; q.locked = false; standAt(q); CityChecksEvents.hour(z == rpg.objects.StorageBox.Size.CABINET ? 11 : 22); g.interact.request(p, q.body, "box_open"); for (int i = 1; i <= 3; i++) { t.frames(16); t.shot("case-8-" + z.name().toLowerCase() + "-" + i); } w = 0; while (g.ui.container != q && w++ < 200) t.frames(1); t.frames(40); t.shot("case-9-" + z.name().toLowerCase()); t.hud.closeAll(); t.frames(60); }
        } finally { u.tenant = ten; c.leases.safehouse = safe; c.smart.instant = true; t.hud.closeAll(); t.ui.click = t.ui.down = t.ui.released = false; t.ui.mx = t.ui.my = -50; }
    }

    /** Same picture on a little screen. */
    private static void small(String name) { int w = t.win.width, h = t.win.height; t.win.width = 1280; t.win.height = 720; try { t.ui.mx *= .8f; t.ui.my *= .8f; for (int i = 0; i < 4; i++) t.draw(); t.shot(name); } finally { t.win.width = w; t.win.height = h; t.ui.mx /= .8f; t.ui.my /= .8f; t.draw(); } }
    private static int spot(rpg.item.Inventory v, rpg.item.ItemDef d) { return v.first(d); }
    private static void open() { t.ui.mx = t.ui.my = -50; t.hud.toggle(rpg.ui.Hud.Scene.INVENTORY); for (int i = 0; i < 40; i++) t.draw(); }
    private static final rpg.item.ItemDef SODA = dark.item.CityItems.SODA, BAT = dark.item.CityItems.BAT, DUFFEL = dark.item.CityItems.STASH_BAG;
    private static final rpg.item.ItemDef.Slot ON = rpg.item.ItemDef.Slot.DUFFEL;
    private static rpg.objects.StorageBox crate;
    private static void tally(rpg.item.ItemStack s, java.util.Map<String, Integer> m) { if (s == null) return; m.merge(s.def.id, s.amount, Integer::sum); if (s.inner != null) for (var x : s.inner.stacks()) tally(x, m); }
    /** Everything there is: on you, in your bags, in the holster, in the box, on the floor by you. */
    private static java.util.Map<String, Integer> goods() {
        var m = new java.util.TreeMap<String, Integer>(); var p = g.player; for (var x : p.inv.stacks()) tally(x, m); for (var x : p.eq.stacks()) tally(x, m); for (var x : c.loadout.holster().contents.stacks()) tally(x, m); if (crate != null) for (var x : crate.contents.stacks()) tally(x, m);
        for (var o : g.objects.everything()) if (o instanceof rpg.objects.GroundItem gi && !gi.removed && Math.hypot(gi.x - p.x, gi.z - p.z) < 5) tally(gi.stack, m); return m;
    }
    private static void empty(rpg.item.Inventory v) { for (int i = 0; i < v.size(); i++) if (v.get(i) != null) { g.state.burnWhole(v.get(i)); v.set(i, null); } }
    private static rpg.item.ItemStack mine(rpg.item.ItemDef d) { int i = g.player.inv.first(d); return i < 0 ? null : g.player.inv.get(i); }
    private static void look(rpg.item.ItemStack s) { ptr(t.hud.kit.find(s)); tickUi(false, false, false); }
    private static void rightClick() { t.ui.rclick = true; t.draw(); t.ui.rclick = false; tickUi(false, false, false); }
    private static void doubleClick() { for (int i = 0; i < 2; i++) { tickUi(true, true, false); tickUi(false, false, true); } t.ui.down = false; tickUi(false, false, false); }
    private static void openBox(rpg.objects.StorageBox q) { crate = q; q.locked = false; standAt(q); t.ui.mx = t.ui.my = -50; g.interact.request(g.player, q.body, "box_open"); for (int i = 0; i < 60 && t.hud.container != q; i++) t.frames(1); for (int i = 0; i < 30; i++) t.draw(); }
    /** One thing at a time, from empty pockets, and the count's gotta match after. One flop don't drag the rest down. */
    private static void piece(String name, java.util.function.BooleanSupplier does) {
        var p = g.player; t.hud.closeAll(); t.ui.click = t.ui.rclick = t.ui.down = t.ui.released = false; t.ui.mx = t.ui.my = -50; for (var at : new rpg.item.ItemDef.Slot[]{rpg.item.ItemDef.Slot.BACK, ON, rpg.item.ItemDef.Slot.MAIN}) { var w = p.eq.get(at); if (w != null) { g.state.burnWhole(w); p.eq.set(at, null); } } empty(p.inv); if (crate != null) empty(crate.contents);
        tickUi(false, false, false); had = null; boolean ok = false; String how = ""; try { ok = does.getAsBoolean(); } catch (RuntimeException e) { how = " " + e; }
        t.need(name + how, ok); if (had != null) { var now = goods(); t.need(name + ": same stuff before and after" + (now.equals(had) ? "" : " " + had + " -> " + now), now.equals(had)); } t.hud.closeAll(); t.frames(2);
    }
    private static java.util.Map<String, Integer> had;
    private static void count() { had = goods(); }
    private static int packs(rpg.item.ItemDef d) { return (int) g.player.inv.stacks().stream().filter(s -> s.def == d).count(); }
    /** Every button on it does what it says. CITY_ONLY=caseHands */
    static void caseHands() {
        t.section("The case: hands on it"); CityChecksEvents.bind(); var p = g.player; var kit = t.hud.kit; var u = c.leases.units.get("unit_a"); long ten = u.tenant; String safe = c.leases.safehouse; g.ui.console.core.set("ai_ignore_player", "1"); var before = lost(); crate = null;
        try {
            CityChecksEvents.hour(11); u.tenant = c.me; c.leases.safehouse = "unit_a"; t.frames(400); var box = c.storage.of(p);
            piece("twelve sodas is 5, 5 and 2", () -> { g.give(p, SODA, 12); return p.inv.stacks().stream().map(s -> s.amount).sorted().toList().equals(List.of(2, 5, 5)); });
            piece("the sort button stacks four loose sodas", () -> { for (int i = 0; i < 4; i++) { g.state.mint(SODA, 1); p.inv.putAt(new rpg.item.ItemStack(SODA, 1), i * 2, 3, false); } count(); open(); hitKey("sort"); return packs(SODA) == 1 && mine(SODA).amount == 4; });
            piece("the town keeps goin' while you look", () -> { double was = g.time; var at = new java.util.HashMap<Long, float[]>(); for (var n : g.npcs) at.put(n.id, new float[]{n.x, n.z}); float x = p.x, z = p.z; open(); t.frames(90); long moved = g.npcs.stream().filter(n -> { var a = at.get(n.id); return a != null && Math.hypot(a[0] - n.x, a[1] - n.z) > .3; }).count(); System.out.println("    (case) " + moved + " people moved, clock went " + (g.time - was)); return t.hud.scene == rpg.ui.Hud.Scene.INVENTORY && g.time - was > 1 && moved > 5 && Math.hypot(p.x - x, p.z - z) < .1; });
            piece("drag", () -> { g.give(p, BAT, 1); count(); open(); drag(kit.find(mine(BAT)), kit.cell(p.inv, 6, 3)); int b = p.inv.first(BAT); return p.inv.x(b) == 6 && p.inv.y(b) == 2; });
            piece("turn", () -> { g.give(p, BAT, 1); count(); open(); boolean lay = p.inv.turned(p.inv.first(BAT)); look(mine(BAT)); hitKey("turn"); return p.inv.turned(p.inv.first(BAT)) != lay; });
            piece("split", () -> { g.give(p, SODA, 4); count(); open(); look(mine(SODA)); hitKey("split"); ptr(kit.cell(p.inv, 5, 4)); tickUi(false, false, false); tickUi(true, false, false); return packs(SODA) == 2 && p.count(SODA) == 4; });
            piece("a pile tops up to five and the rest stays", () -> { g.state.mint(SODA, 7); p.inv.putAt(new rpg.item.ItemStack(SODA, 3), 0, 0, false); p.inv.putAt(new rpg.item.ItemStack(SODA, 4), 4, 0, false); count(); open(); drag(kit.cell(p.inv, 4, 0), kit.cell(p.inv, 0, 0)); return p.inv.get(p.inv.at(0, 0)).amount == 5 && p.inv.get(p.inv.at(4, 0)).amount == 2; });
            piece("wear a duffel, it's a grid", () -> { g.give(p, DUFFEL, 1); count(); open(); drag(kit.find(mine(DUFFEL)), kit.wear("duffel")); return p.eq.get(ON) != null && p.grids().size() == 2 && p.grids().get(1).w == 6; });
            piece("put a bat in the duffel you're wearin'", () -> { wearBag(DUFFEL, ON); g.give(p, BAT, 1); t.frames(2); if (mine(BAT) == null) return false; count(); open(); var in = p.grids().get(1); drag(kit.find(mine(BAT)), kit.cell(in, 3, 2)); return in.count(BAT) == 1 && p.inv.count(BAT) == 0; });
            piece("a duffel don't go in itself", () -> { var w = wearBag(DUFFEL, ON); count(); open(); drag(kit.wear("duffel"), kit.cell(w.inner, 2, 2)); return p.eq.get(ON) == w && w.inner.isEmpty(); });
            piece("take a full duffel off, everything's still in it", () -> { var w = wearBag(DUFFEL, ON); g.state.mint(BAT, 1); w.inner.add(new rpg.item.ItemStack(BAT, 1)); count(); open(); drag(kit.wear("duffel"), kit.cell(p.inv, 5, 2)); var off = mine(DUFFEL); return p.eq.get(ON) == null && off != null && off.inner.count(BAT) == 1 && p.count(BAT) == 0; });
            piece("put a full duffel back on", () -> { g.give(p, DUFFEL, 1); g.state.mint(BAT, 1); mine(DUFFEL).inner.add(new rpg.item.ItemStack(BAT, 1)); count(); open(); drag(kit.find(mine(DUFFEL)), kit.wear("duffel")); return p.eq.get(ON) != null && p.count(BAT) == 1; });
            piece("arrows and Enter move it", () -> { g.give(p, SODA, 4); count(); open(); int steps = 0; hitKey("right"); for (; steps < 20 && kit.pointed() != mine(SODA); steps++) { float[] a = kit.cursor(), to = kit.find(mine(SODA)); float ax = a == null ? 1 : to[0] - a[0], ay = a == null ? 0 : to[1] - a[1]; hitKey(Math.abs(ax) > Math.abs(ay) ? ax > 0 ? "right" : "left" : ay > 0 ? "down" : "up"); } boolean there = kit.pointed() == mine(SODA); int y = p.inv.y(p.inv.first(SODA)); hitKey("ok"); hitKey("down"); hitKey("down"); hitKey("ok"); System.out.println("    (case) " + steps + " steps to the sodas, row " + y + " to " + p.inv.y(p.inv.first(SODA))); return there && p.inv.y(p.inv.first(SODA)) == y + 2; });
            piece("drop it on the floor", () -> { g.give(p, SODA, 4); count(); open(); look(mine(SODA)); hitKey("drop"); t.frames(2); return p.count(SODA) == 0; });
            piece("a punch shuts it", () -> { g.give(p, SODA, 4); count(); open(); boolean up = t.hud.scene == rpg.ui.Hud.Scene.INVENTORY; var who = g.npcs.stream().filter(n -> n.alive).findFirst().orElseThrow(); p.cs.iframes = 0; g.combat.resolve(who, p, 3, 2, rpg.item.ItemDef.DamageType.BLUNT, null, p.x, p.y + 1.2f, p.z, "punch", false); t.draw(); return up && t.hud.scene == rpg.ui.Hud.Scene.WORLD; });
            t.frames(120); p.hp = p.maxHp();
            piece("your box opens in the same screen and your pockets don't move", () -> { open(); float[] a = kit.cell(p.inv, 0, 0); t.hud.closeAll(); t.frames(10); openBox(box); float[] b = kit.cell(p.inv, 0, 0); return t.hud.container == box && kit.cell(box.contents, 0, 0) != null && a[0] == b[0] && a[1] == b[1]; });
            piece("drag into the box, right on the spot", () -> { g.give(p, SODA, 5); openBox(box); count(); drag(kit.find(mine(SODA)), kit.cell(box.contents, 5, 3)); int at = box.contents.at(5, 3); return at >= 0 && box.contents.get(at).amount == 5 && p.count(SODA) == 0; });
            piece("right click stores it", () -> { g.give(p, SODA, 5); openBox(box); count(); look(mine(SODA)); rightClick(); return box.contents.count(SODA) == 5 && p.count(SODA) == 0; });
            piece("right click takes it", () -> { g.state.mint(SODA, 5); box.contents.add(new rpg.item.ItemStack(SODA, 5, c.me, false, 0)); openBox(box); count(); look(box.contents.get(box.contents.first(SODA))); rightClick(); return box.contents.isEmpty() && p.count(SODA) == 5; });
            piece("double click takes it", () -> { g.state.mint(SODA, 5); box.contents.add(new rpg.item.ItemStack(SODA, 5, c.me, false, 0)); openBox(box); count(); look(box.contents.get(box.contents.first(SODA))); doubleClick(); return box.contents.isEmpty() && p.count(SODA) == 5 && !kit.holding(); });
            piece("double click stores it", () -> { g.give(p, SODA, 5); openBox(box); count(); look(mine(SODA)); doubleClick(); return box.contents.count(SODA) == 5 && p.count(SODA) == 0 && !kit.holding(); });
            piece("the transfer key stores it", () -> { g.give(p, SODA, 5); openBox(box); count(); look(mine(SODA)); hitKey("quick"); return box.contents.count(SODA) == 5 && p.count(SODA) == 0; });
            piece("a packed duffel goes in the box whole", () -> { g.give(p, DUFFEL, 1); g.state.mint(BAT, 1); mine(DUFFEL).inner.add(new rpg.item.ItemStack(BAT, 1)); openBox(box); count(); look(mine(DUFFEL)); rightClick(); int i = box.contents.first(DUFFEL); return i >= 0 && box.contents.get(i).inner.count(BAT) == 1; });
            piece("full pockets: it stays in the box", () -> { g.state.mint(SODA, 205); for (int y = 0; y < 5; y++) for (int x = 0; x < 8; x++) p.inv.putAt(new rpg.item.ItemStack(SODA, 5, c.me, false, 0), x, y, false); box.contents.add(new rpg.item.ItemStack(SODA, 5, c.me, false, 0)); openBox(box); count(); look(box.contents.get(box.contents.first(SODA))); rightClick(); return p.inv.freeSlots() == 0 && p.count(SODA) == 200 && box.contents.count(SODA) == 5; });
            piece("no gun in your pockets, but the box takes it", () -> { c.loadout.bought(rpg.item.Items.find("pistol")); t.frames(3); openBox(box); count(); String gun = c.loadout.slots().get(0) != null && c.loadout.slots().get(0) != p.eq.get(rpg.item.ItemDef.Slot.MAIN) ? "gun0" : "gun1"; drag(kit.wear(gun), kit.cell(p.inv, 1, 1)); boolean none = p.inv.stacks().stream().noneMatch(s -> dark.item.CityItems.firearm(s.def)); drag(kit.wear(gun), kit.cell(box.contents, 3, 3)); return none && box.contents.stacks().stream().anyMatch(s -> dark.item.CityItems.firearm(s.def)); });
            empty(box.contents); var theirs = c.storage.all().stream().filter(b -> b.home.startsWith("home_") && b.isTheft(p)).findFirst().orElseThrow(); var kept = theirs.contents.copy(); long owner = theirs.owner;
            crate = null; piece("somebody else's box: it's theft and it's marked", () -> { crate = theirs; g.state.mint(SODA, 3); if (!theirs.contents.add(new rpg.item.ItemStack(SODA, 3, owner, false, 0))) return false; openBox(theirs); count(); long was = crimes("THEFT"); look(theirs.contents.get(theirs.contents.first(SODA))); rightClick(); long now = crimes("THEFT"); var got = mine(SODA); crate = theirs; System.out.println("    (case) thefts " + was + " to " + now + ", " + (got == null ? "got nothin'" : got + " off " + g.victims(got))); return got != null && got.amount == 3 && got.stolen && now == was + 1; });
            crate = null;
            piece("save and load, stacks and bags and all", () -> { var w = wearBag(DUFFEL, ON); var b = wearBag(rpg.item.Items.BACKPACK, rpg.item.ItemDef.Slot.BACK); g.state.mint(SODA, 9); w.inner.add(new rpg.item.ItemStack(SODA, 4)); g.state.mint(BAT, 1); b.inner.add(new rpg.item.ItemStack(BAT, 1)); p.inv.putAt(new rpg.item.ItemStack(SODA, 5), 3, 2, false); count(); var file = java.nio.file.Path.of("build", "case.json"); boolean ok = new rpg.SaveSystem(g).save(file) && new rpg.SaveSystem(g).load(file); int at = p.inv.at(3, 2); return ok && at >= 0 && p.inv.get(at).amount == 5 && p.eq.get(ON).inner.count(SODA) == 4 && p.eq.get(rpg.item.ItemDef.Slot.BACK).inner.count(BAT) == 1; });
            t.need("the books balance: " + lost(), lost().equals(before));
            saves("city-a20", "city-a41", "city-a44", "city-phone", "city-lockers");
        } finally { crate = null; u.tenant = ten; c.leases.safehouse = safe; c.smart.instant = true; t.hud.closeAll(); t.ui.click = t.ui.rclick = t.ui.down = t.ui.released = false; t.ui.mx = t.ui.my = -50; g.ui.console.core.set("ai_ignore_player", "0"); }
    }
    /** Goin' through somebody dead, and the two big buttons on your own box. CITY_ONLY=caseBody */
    static void caseBody() {
        t.section("The case: a body, take all, store all"); CityChecksEvents.bind(); var p = g.player; var kit = t.hud.kit; crate = null; var u = c.leases.units.get("unit_a"); long ten = u.tenant; String safe = c.leases.safehouse; var before = lost();
        try {
            CityChecksEvents.hour(11); u.tenant = c.me; c.leases.safehouse = "unit_a"; t.frames(400); var box = c.storage.of(p);
            piece("store all, then take all", () -> { g.give(p, SODA, 12); g.give(p, BAT, 1); openBox(box); count(); press("Store all"); boolean in = p.inv.isEmpty() && box.contents.count(SODA) == 12 && box.contents.count(BAT) == 1; press("Take all"); return in && box.contents.isEmpty() && p.count(SODA) == 12 && p.count(BAT) == 1; });
            crate = null; CityChecksEvents.street(60); var who = g.npcs.stream().filter(n -> n.alive && !n.watch() && n.distTo(p) < 80).findFirst().orElseThrow();
            for (var d : new rpg.item.ItemDef[]{rpg.item.Items.BACKPACK, DUFFEL}) { g.state.mint(d, 1); who.eq.set(d == DUFFEL ? ON : rpg.item.ItemDef.Slot.BACK, new rpg.item.ItemStack(d, 1)); } g.state.mint(BAT, 1); who.eq.get(ON).inner.add(new rpg.item.ItemStack(BAT, 1));
            g.combat.bleedOut(who, c.me); t.frames(60); rpg.objects.Corpse body = null; for (var o : g.objects.all()) if (o instanceof rpg.objects.Corpse q && q.body == who.id) body = q; var dead = body; t.need("somebody to go through", dead != null); if (dead == null) return;
            g.teleport(p, dead.x + 1.2f, p.y, dead.z); t.frames(20);
            dress(); for (int hour : new int[]{11, 22}) { CityChecksEvents.hour(hour); t.hud.closeAll(); t.frames(60); boolean stood = p.tending == 0; t.ui.mx = t.ui.my = -50; g.interact.request(p, dead, "open"); t.frames(90); t.need("down on a knee at the body, and he was up before", stood && p.tending == dead.id); seen("body"); t.shot("case-10-body-" + hour); small("case-10-body-" + hour + "-720"); }
            t.hud.closeAll(); t.frames(40); t.need("and up again after", p.tending == 0); t.shot("case-10-body-up");
            piece("take the bag off a body, bat and all", () -> { g.interact.request(p, dead, "open"); t.frames(20); t.draw(); int bats = who.count(BAT); float[] at = kit.wear("body:DUFFEL"); if (at == null) return false; ptr(at); tickUi(false, false, false); tickUi(true, false, false); t.frames(2); var got = mine(DUFFEL); return bats == 1 && who.eq.get(ON) == null && got != null && got.inner.count(BAT) == 1; });
            t.need("the books balance: " + lost(), lost().equals(before));
        } finally { crate = null; u.tenant = ten; c.leases.safehouse = safe; t.hud.closeAll(); t.ui.click = t.ui.down = t.ui.released = false; t.ui.mx = t.ui.my = -50; }
    }
    /** Clicks on the word, wherever it's at. Scrolls down for it if it's gotta. */
    private static boolean click(String word) { return click(word, null); }
    private static boolean click(String word, float[] list) {
        for (int go = 0; go < 60; go++) {
            var tr = t.ui.trace = new rpg.ui.Ui2D.Trace(); if (list != null && go > 0) { ptr(list); t.ui.scroll = -1; } try { t.draw(); } finally { t.ui.trace = null; t.ui.scroll = 0; }
            for (var q : tr.words) if (q.text().equalsIgnoreCase(word) && q.alpha() > .3f) { if (go > 0 && list != null) { t.draw(); } ptr(new float[]{q.x() + q.w() / 2, q.y() + q.h() / 2}); tickUi(false, false, false); tickUi(true, false, false); t.frames(2); return true; }
            if (list == null) return false;
        }
        return false;
    }
    private static String words() { var tr = t.ui.trace = new rpg.ui.Ui2D.Trace(); try { t.draw(); } finally { t.ui.trace = null; } var b = new StringBuilder(); for (var q : tr.words) if (q.alpha() > .1f) b.append(q.text()).append(" | "); return b.toString(); }
    /** Money out, backpack on: the whole trip to the gunstore. Then a shot-up vest and a warrant on the screen. CITY_ONLY=caseBuy */
    static void caseBuy() {
        t.section("The case: buy a backpack, armor, warrant"); CityChecksEvents.bind(); var p = g.player; var kit = t.hud.kit; crate = null; var before = lost(); var pack = rpg.item.Items.BACKPACK;
        try {
            piece("buy it, put it on, use it", () -> {
                CityChecksEvents.hour(11); dress(); c.loadout.holsterHand(); c.ledger.transfer("ext:households", dark.econ.Money.pocket(c.me), 200, "test: shopping money", c.ledger.newEvent()); long cash = c.money.pocketOf(c.me), bank = c.money.checkingOf(c.me);
                var f = CityChecks.furniture("gunstore/Gun counter"); float[] s = dark.econ.Trade.till("gunstore"); c.needs.hunger = c.needs.rest = c.needs.fatigue = .2f; float[] face = f.front(); t.at(s[0], f.floor, s[2], (float) Math.atan2(face[0], face[1])); g.controller.camPitch = -.3f; g.controller.syncCamera(); int w = 0; while (!c.staffed(c.stores.get("gunstore")) && w++ < 3600) t.frames(1); System.out.println("    (buy) Hank's at the counter after " + w / 60 + " s"); t.frames(20);
                int had = c.stores.get("gunstore").line(pack.id).qty; System.out.println("    (buy) at the counter: " + words()); t.shot("case-11-counter"); c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); for (int i = 0; i < 90 && !(g.ui.screen instanceof dark.ui.GunstoreScreen); i++) t.frames(1); if (!(g.ui.screen instanceof dark.ui.GunstoreScreen)) { System.out.println("    (buy) no shop, " + words()); t.shot("case-11-noshop"); return false; }
                boolean tab = click("Ammo & Equipment"), row = click(pack.name, new float[]{t.win.width * .15f, t.win.height * .5f}); t.shot("case-11-shop"); boolean buy = click("Buy one"); t.frames(4); System.out.println("    (buy) tab " + tab + ", row " + row + ", button " + buy + ", cash " + cash + " to " + c.money.pocketOf(c.me) + ", stock " + had + " to " + c.stores.get("gunstore").line(pack.id).qty);
                if (mine(pack) == null) { System.out.println("    (buy) " + words()); return false; } long paid = cash + bank - c.money.pocketOf(c.me) - c.money.checkingOf(c.me); boolean one = p.count(pack) == 1 && c.stores.get("gunstore").line(pack.id).qty == had - 1 && paid >= 45 && paid < 55; if (g.ui.screen != null) g.ui.escape(); t.frames(10); count();
                open(); t.frames(40); seen("bought"); t.shot("case-11-bought"); drag(kit.find(mine(pack)), kit.wear("back")); t.frames(20); seen("wearing"); t.shot("case-11-wearing"); return one && p.eq.get(rpg.item.ItemDef.Slot.BACK) != null && p.grids().size() == 2 && p.count(pack) == 0; });
            t.need("money adds up " + c.ledger.reconcile(), c.ledger.reconcile() == null);
            piece("a vest that took one", () -> {
                var v = c.wardrobe.add("military_vest", "Olive plate carrier", "outer", 2, 5, "test"); c.wardrobe.wear(v); float full = c.loadout.armor(); c.ballistics.armored(p, .4f, dark.item.Guns.model("pistol")); float left = c.loadout.armor(); open(); t.frames(90); String s = words(); seen("armor"); t.shot("case-12-armor"); System.out.println("    (armor) " + full + " to " + left); return full == 100 && left > 50 && left < 80 && s.contains("Armor"); });
            piece("a warrant says so", () -> {
                for (int i = 1; i <= 2; i++) { long id = c.enforcement.newIncidentId("CHECK", 0); c.enforcement.incident(id, "ROBBERY", p, p.x, p.z); for (int k = 0; k < 3; k++) c.enforcement.reportWith(id, "officer:" + (900 + k), c.me, java.util.Map.of(), .95f, 1f); int n = c.enforcement.warrantsAgainst(c.me); String want = n + (n == 1 ? " warrant" : " warrants"); open(); t.frames(90); String s = words(); seen("warrant"); t.shot("case-13-warrant-" + i); small("case-13-warrant-" + i + "-720"); t.hud.closeAll(); t.frames(5); System.out.println("    (warrant) " + n + ", " + c.enforcement.bounty(c.me) + " owed"); if (n != i || !s.contains(want)) return false; } return true; });
            t.need("the books balance: " + lost(), lost().equals(before));
        } finally { c.enforcement.devWanted(0); t.hud.closeAll(); t.ui.click = t.ui.down = t.ui.released = false; t.ui.scroll = 0; t.ui.mx = t.ui.my = -50; }
    }
    /** Folks nobody's lookin' at use their boxes too. Same calls, no feet. CITY_ONLY=caseAway */
    static void caseAway() {
        t.section("Boxes: folks who ain't loaded"); CityChecksEvents.bind(); CityChecksEvents.hour(11); var S = c.storage; var before = lost();
        var live = g.npcs.stream().filter(n -> n.alive && n.loaded && !n.watch() && !n.soldier && S.of(n) != null && S.of(n).owner == n.id && S.of(n).body.exists()).limit(4).toList(); if (!t.need("four folks with a home", live.size() == 4)) return; var o = live.get(0); var thief = live.get(1); var b = S.of(o);
        t.at(CityChecks005.clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 2, 2)[0], dark.world.DevCity.FLOOR, dark.world.DevCity.spawnZ, 0); for (var n : live) { empty(n.inv); g.ai.unload(n); } empty(b.contents); t.need("nobody's lookin' at 'em", live.stream().noneMatch(n -> n.loaded));
        g.state.mint(SODA, 5); g.state.mint(BAT, 1); o.inv.add(new rpg.item.ItemStack(SODA, 5, o.id, false, 0)); o.inv.add(new rpg.item.ItemStack(BAT, 1, o.id, false, 0)); b.locked = true;
        t.need("opens their own, lock and all, and no lid goes up by itself", S.open(o, b) == null && !b.body.ajar()); t.need("puts three away", S.put(o, o.inv, o.inv.first(SODA), 3, b) == null && b.contents.count(SODA) == 3 && o.count(SODA) == 2); t.need("and the bat", S.put(o, o.inv, o.inv.first(BAT), 1, b) == null && b.contents.count(BAT) == 1);
        t.need("takes one back, no crime", taken(o, b, SODA, 1) == 0 && o.count(SODA) == 3 && o.inv.stacks().stream().noneMatch(s -> s.stolen)); t.need("locks it", S.lock(o, b, true) == null && b.locked);
        t.need("somebody else can't: " + S.open(thief, b), "Locked".equals(S.open(thief, b)) && "Not yours".equals(S.lock(thief, b, false)) && S.take(thief, b, 0, 1) != null && b.contents.count(BAT) == 1);
        long picks = crimes("LOCKPICKING"); double at = g.time; t.need("a lock takes time", !S.pick(thief, b, at, dark.property.Storage.PICK_SECONDS)); while (!S.pick(thief, b, at, dark.property.Storage.PICK_SECONDS) && g.time - at < 20) t.frames(1); S.letGo(thief); t.need("picked, one crime, and he ain't kneelin' in thin air", !b.locked && crimes("LOCKPICKING") == picks + 1 && thief.tending == 0);
        t.need("takes the bat, that's one theft and it's marked", taken(thief, b, BAT, 1) == 1 && thief.inv.stacks().stream().anyMatch(s -> s.def == BAT && s.stolen) && b.contents.count(BAT) == 0); t.need("nothin' lost, nothin' doubled " + lost(), lost().equals(before));
        // and now for real: they went shopping, and the night goes by without us
        var own = c.life.belongings; var rail = c.wardrobe.shop.values().iterator().next(); var coat = dark.item.CityItems.garment(rail.sku, rail.name, rail.color); var homes = live.subList(2, 4); var had = homes.stream().map(n -> S.of(n).contents.count(coat)).toList(); for (var n : homes) own.bought(n, "clothing", rail.sku); int got = homes.stream().mapToInt(n -> n.count(coat)).sum(); c.elapsed.run(1440);
        for (int i = 0; i < 2; i++) { var n = homes.get(i); System.out.println("    (away) " + n.name + ": coats on 'em " + n.count(coat) + ", in the box " + had.get(i) + " to " + S.of(n).contents.count(coat) + ", loaded " + n.loaded); t.need(n.name + "'s coat went in the box overnight", S.of(n).contents.count(coat) == had.get(i) + 1 && n.count(coat) == 0); } t.need("both had a coat", got == 2); t.need("a whole day later the books balance " + lost(), lost().equals(before));
    }
    /** How many thefts that was. */
    private static long taken(rpg.ai.Npc n, rpg.objects.StorageBox b, rpg.item.ItemDef d, int k) { long was = crimes("THEFT"); String no = c.storage.take(n, b, b.contents.first(d), k); return no != null ? -1 : crimes("THEFT") - was; }
    /** Can the camera see him, or is it lookin' at a door? */
    private static void seen(String when) { var p = g.player; var k = g.controller; double d = Math.sqrt(Math.pow(p.x - k.cx, 2) + Math.pow(p.y + 1.2 - k.cy, 2) + Math.pow(p.z - k.cz, 2)); t.need(when + ": you can see him, " + String.format("%.1f", d) + " m off", d > .6 && g.vox.sight(k.cx, k.cy, k.cz, p.x, p.y + 1.2f, p.z)); }
    private static void press(String what) { ptr(t.hud.kit.big(what)); tickUi(false, false, false); tickUi(true, false, false); t.frames(2); t.draw(); }
    private static void fat(rpg.item.Inventory v, String who, List<String> l) { for (var s : v.stacks()) { if (s.amount > rpg.item.Inventory.cap(s.def)) l.add(who + " " + s); if (s.inner != null) fat(s.inner, who, l); } }
    /** Just the old saves. CITY_ONLY=caseSaves */
    static void caseSaves() { t.section("The case: old saves"); CityChecksEvents.bind(); saves("city-phone", "city-a20", "city-a41", "city-a44", "city-lockers"); }
    private static void saves(String... names) {
            var p = g.player;
            for (String old : names) { piece(old + ", from before food stacked: all of it came along", () -> {
                var want = new java.util.TreeMap<String, Integer>(); try { var pm = astratto.util.Json.obj(astratto.util.Json.parseObject(java.nio.file.Files.readString(rpg.SaveSystem.slot(old))), "player"); wants(pm.get("inv"), want); wants(pm.get("eq"), want); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
                if (!new rpg.SaveSystem(g).load(rpg.SaveSystem.slot(old))) return false; var got = new java.util.TreeMap<String, Integer>(); for (var s : p.inv.stacks()) tally(s, got); for (var s : p.eq.stacks()) tally(s, got); int loose = packs(dark.item.CityItems.CHIPS); boolean same = got.equals(want); p.inv.sort();
                System.out.println("    (case) " + old + " saved " + want + ", loaded " + got + ", chips " + loose + " piles, sorted " + packs(dark.item.CityItems.CHIPS)); return same && p.inv.w == 8 && packs(dark.item.CityItems.CHIPS) <= 1; });
                // city-phone got saved halfway through a check, with folks in it that check made up. They don't come back, so their stuff can't
                if (!old.equals("city-phone")) t.need(old + ": nothin' lost in the whole town " + lost(), lost().isEmpty());
                var fat = new ArrayList<String>(); for (var a : g.npcs) for (var v : a.grids()) fat(v, a.name, fat); for (var v : p.grids()) fat(v, "you", fat); int rounds = 0, wrote = 0; for (var o : g.objects.everything()) if (o instanceof rpg.objects.Container q) { fat(q.contents, q.name, fat); if (q.def.startsWith("gunlocker")) for (var s : q.contents.stacks()) if (dark.item.CityItems.AMMO.contains(s.def.id)) rounds += s.amount; }
                try { for (Object o : astratto.util.Json.list(astratto.util.Json.parseObject(java.nio.file.Files.readString(rpg.SaveSystem.slot(old))), "objects")) if (o instanceof java.util.Map<?, ?> q && String.valueOf(q.get("def")).startsWith("gunlocker")) { var m = new java.util.TreeMap<String, Integer>(); wants(q.get("items"), m); for (var e : m.entrySet()) if (dark.item.CityItems.AMMO.contains(e.getKey())) wrote += e.getValue(); } } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
                t.need(old + ": no pile bigger than it's allowed " + fat, fat.isEmpty()); t.need(old + ": every round's still in the gun lockers, " + wrote + " and " + rounds, rounds == wrote); }
    }
    /** What's written in the file, id by id, bags opened up. */
    private static void wants(Object o, java.util.Map<String, Integer> m) { if (o instanceof List<?> l) for (Object x : l) wants(x, m); else if (o instanceof java.util.Map<?, ?> x) { if (x.get("id") instanceof String id && x.get("n") instanceof Number n) { m.merge(id, n.intValue(), Integer::sum); wants(x.get("inner"), m); } else for (Object v : x.values()) wants(v, m); } }

    /** Hoodie: all ten faces on real people in real light, five at a time, and still the same ten after loading. CITY_ONLY=facesLive */
    static void facesLive() {
        t.section("Faces: ten of them, on the street"); CityChecksEvents.bind(); CityChecksEvents.hour(11); g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3); g.ui.console.core.set("ai_ignore_player", "1"); g.ui.console.core.set("ai_disabled", "1");
        float[] at = CityChecks005.clearSpot(g.player.x, g.player.z, 8, 6); var ten = new java.util.ArrayList<rpg.ai.Npc>();
        for (int i = 0; i < 10; i++) {
            var n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, at[0] + (i % 5 - 2) * .85f, at[1] + (i < 5 ? 0 : 40), 0); n.look.female = i > 4; n.look.face = i % 5; n.look.beard = 0; n.look.mask = n.look.hat = n.look.glasses = 0; n.look.skin = 2 + i % 5 * 2; n.look.hair = 1 + i; n.yaw = n.wantYaw = 0; n.duty = null; ten.add(n);
        }
        for (int row = 0; row < 2; row++) {
            for (int i = 0; i < 5; i++) { var n = ten.get(row * 5 + i); g.teleport(n, at[0] + (i - 2) * .85f, dark.world.DevCity.FLOOR, at[1]); n.yaw = n.wantYaw = 0; } if (row == 1) for (int i = 0; i < 5; i++) g.teleport(ten.get(i), at[0] + i, dark.world.DevCity.FLOOR, at[1] + 40);
            g.teleport(g.player, at[0] + 4, dark.world.DevCity.FLOOR, at[1] - 6); t.frames(20); float fov = t.gfx.fovDeg; t.gfx.fovDeg = 32; var m = ten.get(row * 5 + 2); g.reviewCam = new float[]{m.x + .5f, m.eyeY() + .05f, m.z - 4.4f, m.x, m.eyeY() - .02f, m.z}; t.frames(4); t.shot("faces-" + (row == 0 ? "his" : "hers"));
            g.reviewCam = new float[]{m.x + 1.6f, m.eyeY() + .1f, m.z - 3.6f, m.x, m.eyeY() - .02f, m.z}; t.frames(4); t.shot("faces-" + (row == 0 ? "his" : "hers") + "-side"); t.gfx.fovDeg = fov; g.reviewCam = null;
        }
        var file = java.nio.file.Path.of("build", "faces-save.json"); for (var n : ten) g.ai.discard(n);
        // the town's own faces, not ones painted on for the pictures: those come off a seed when it loads
        var town = new java.util.HashMap<Long, Integer>(); for (var n : g.npcs) town.put(n.id, n.look.face); g.player.look.face = 3; t.need("saved", new rpg.SaveSystem(g).save(file)); g.player.look.face = 0; t.need("loaded", new rpg.SaveSystem(g).load(file)); t.frames(10);
        long wrong = g.npcs.stream().filter(n -> town.containsKey(n.id) && town.get(n.id) != n.look.face).count(), kept = g.npcs.stream().filter(n -> town.containsKey(n.id)).count();
        t.need("same faces after loading, " + kept + " people, " + wrong + " wrong, and the player's " + g.player.look.face, g.player.look.face == 3 && wrong == 0 && kept > 100); int[] had = new int[5]; for (var n : g.npcs) had[n.look.face]++; t.need("the town uses all five " + java.util.Arrays.toString(had), java.util.Arrays.stream(had).allMatch(k -> k > 0));
        g.ui.console.core.set("ai_disabled", "0");
    }

    /** What you did, what it cost, and a day's work takin' a little of it back. */
    static void conduct() {
        t.section("Social Profile"); var p = c.profile; float was = p.score; var kept = new ArrayList<>(p.history); p.score = 0; p.history.clear();
        try {
            var kip = npc("contact"); p.crime("ASSAULT", true, kip.id, "a check"); t.need("hurting somebody: " + p.score, p.score == 10); p.crime("ASSAULT", true, kip.id, "a check"); p.crime("MURDER", true, kip.id, "a check"); t.need("same act, worst part only: " + p.score, p.score == 30 && p.tier().equals("Sleazy"));
            var gus = npc("grace"); gus.restraint = rpg.actor.Actor.CUFFED; p.crime("ASSAULT", true, gus.id, "a check"); gus.restraint = 0; t.need("somebody in cuffs costs double: " + p.score + ", " + p.tier(), p.score == 50 && p.tier().equals("Corrupt"));
            p.crime("ASSAULT", false, 999, "defence"); t.need("defending yourself is free", p.score == 50); p.event("ABUSE_OF_AUTHORITY", 0, "a check"); t.need("the badge don't wash it: " + p.score, p.score == 65);
            p.worked(); g.advanceTime(1440, "the check wants midnight"); t.frames(3); t.need("work, but not a clean day: " + p.score, p.score == 65); g.advanceTime(1440, "the check wants midnight"); t.frames(3); t.need("clean, but no work: " + p.score, p.score == 65);
            p.worked(); var saved = p.save(); p.load(saved); g.advanceTime(1440, "the check wants midnight"); t.frames(3); t.need("both, saved and loaded in between: " + p.score, p.score == 63); for (int i = 0; i < 3; i++) p.event("MURDER", 0, "a check"); t.need("never past 100: " + p.score, p.score == 100 && p.tier().equals("Criminal"));
        } finally { p.score = was; p.history.clear(); p.history.addAll(kept); }
    }
}
