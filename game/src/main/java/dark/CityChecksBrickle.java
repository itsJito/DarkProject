package dark;

import static dark.CityChecks.*;

import dark.phone.Phone;
import dark.phone.Tones;
import dark.ui.PhoneScreen;
import rpg.SaveSystem;
import rpg.ai.Npc;

/** The flip phone, every screen it's got. CITY_ONLY=brickle */
final class CityChecksBrickle {
    private CityChecksBrickle() {}
    private static PhoneScreen p;
    private static void key(String... k) { for (String s : k) { p.press(s); t.frames(3); } }
    private static void shot(String n) { t.frames(8); t.shot("brickle-" + n); }
    private static void home() { key("end"); t.frames(4); }

    static void brickle() {
        t.section("Brickle");
        g.ui.console.core.set("ai_disabled", "1");
        var ph = c.phone; var d = ph.device();
        t.need("you start with one, and just the one", ph.devices.size() == 1 && d.model == Phone.Model.BRICKLE && d.photos.isEmpty());
        int missing = 0; if (g.sfx != null) { for (String s : Tones.all(8000).keySet()) if (!g.sfx.has("ui." + s)) { missing++; System.out.println("      (diag) no sound " + s); } }
        t.need("every beep it makes exists", missing == 0);
        float[] at = CityChecks005.clearSpot(dark.world.DevCity.spawnX, dark.world.DevCity.spawnZ, 4, 6);
        g.teleport(g.player, at[0], dark.world.DevCity.FLOOR, at[1]); g.player.cs.lastHurt = -99; CityChecksEvents.hour(11); t.frames(60);
        c.services.phone(); p = g.ui.screen instanceof PhoneScreen s ? s : null;
        t.need("it comes out", p != null); if (p == null) return;
        for (int f = 1; f <= 40; f++) { g.game.tick(1 / 60f); t.draw(); if (f % 3 == 1) t.shot(String.format("brickle-00-open-%02d", f)); }
        shot("01-idle");
        key("5", "5", "5", "0", "1"); t.need("the keys type", p.typed().equals("55501")); shot("02-number"); key("clear"); t.need("clear takes one off", p.typed().equals("5550")); key("send"); t.need("and it doesn't get through", ph.call == null && p.typed().isEmpty());
        key("ok"); shot("03-menu"); key("right", "right"); shot("04-menu-moved");
        home(); t.need("end goes home", p.atHome());
        Npc medic = npc("medic"), landlord = npc("landlord");
        c.relations.nudge(medic.id, c.me, .3f, "check"); c.relations.nudge(landlord.id, c.me, .2f, "check");
        ph.message(null, landlord.name, "Bills for your unit are due on the 1st. Drop by the office if you can't make it and we'll work something out.");
        ph.message(null, medic.name, "You left your jacket at the hospital."); shot("05-idle-unread");
        key("softL"); shot("06-contacts"); key("down", "down"); shot("07-contacts-down"); key("ok"); shot("08-contact"); home();
        key("softR"); shot("09-messages"); key("ok"); shot("10-thread"); t.need("reading it marks it read", ph.unread() < 2); home();
        p.openApp("map"); shot("11-map"); key("down", "ok"); t.need("the map sets a waypoint", ph.pin != null); shot("12-map-set"); home(); ph.pin = null;
        key("web"); for (int i = 0; i < PhoneScreen.TOWN_TABS.length; i++) { shot("13-town-" + i); key("right"); } home();
        p.openApp("settings"); shot("14-settings"); int wall = d.wallpaper; t.frames(2);
        for (int i = 0; i < 6; i++) { key("down"); if (i == 2) shot("15-settings-down"); }
        home(); d.wallpaper = 1; shot("16-steel"); d.wallpaper = 2; shot("17-ember"); d.wallpaper = wall;
        d.largeTiles = true; p.openApp("contacts"); shot("18-large-contacts"); home(); p.openApp("messages"); key("ok"); shot("19-large-thread"); home(); d.largeTiles = false;
        d.bright = 0; shot("20-dim"); d.bright = 2;
        p.openApp("camera"); shot("20-camera"); p.nav(0, 0, true, false); shot("21-viewfinder"); p.nav(0, 0, true, false); t.frames(4); p.nav(1, 0, false, false); t.frames(20); shot("22-selfie"); p.nav(0, 0, true, false); t.frames(4); p.nav(1, 0, false, false); t.frames(6);
        t.need("it takes pictures", d.photos.size() == 2);
        p.nav(0, 0, false, true); shot("23-camera-menu"); p.nav(0, 1, false, false); p.nav(0, 0, true, false); shot("24-gallery"); key("ok"); shot("25-photo"); key("ok"); shot("26-delete"); key("clear"); t.need("clear keeps it", d.photos.size() == 2); home();
        ph.ring(medic.id, medic.name, () -> { }); shot("27-ringing"); ph.accept(); t.frames(4);
        t.need("a call takes the screen, and answers", ph.call != null && ph.call.state == Phone.CallState.CONNECTED); shot("28-connected"); ph.decline(); t.frames(4); home();
        key("9", "1", "1"); shot("29-911"); key("send"); shot("30-emergency"); home();
        d.photos.clear();
        p.nav(0, 0, false, true); int n = 0; for (int f = 1; f <= 36 && g.ui.screen == p; f++) { g.game.tick(1 / 60f); t.draw(); if (f % 3 == 1) t.shot(String.format("brickle-40-close-%02d", f)); n = f; }
        t.need("it shuts and goes away", g.ui.screen == null);
        // slammed shut halfway through opening
        c.services.phone(); t.frames(12); g.ui.closeAll(); t.frames(6); t.need("put away half open, nothing's left behind", g.ui.screen == null && g.player.phoneUp == 0 && !g.player.phoneFlip);
        d.wallpaper = 1; d.ringtone = 2; d.keyTones = false; d.bright = 1; d.largeTiles = true;
        new SaveSystem(g).save(SaveSystem.slot("city-brickle")); new SaveSystem(g).load(SaveSystem.slot("city-brickle"));
        var e = c.phone.device(); t.need("its settings survive a save, and there's still one", c.phone.devices.size() == 1 && e.model == Phone.Model.BRICKLE && e.wallpaper == 1 && e.ringtone == 2 && !e.keyTones && e.bright == 1 && e.largeTiles);
        g.ui.console.core.set("ai_disabled", "0");
    }
}
