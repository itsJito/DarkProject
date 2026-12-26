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
}
