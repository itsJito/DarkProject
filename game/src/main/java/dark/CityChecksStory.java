package dark;

import static dark.CityChecks.*;

import astratto.exstress.Recorder;
import java.util.*;
import rpg.ai.Npc;

/** Hoodie: AstrattoSkript in the game. CITY_ONLY=storyMachine,storyIntro (the film), storyTorture (everything that shouldn't stop it). */
final class CityChecksStory {
    private CityChecksStory() {}
    private static final int DAY = 9;

    /** Counts, saves in the middle, loads, carries on; and one that asks for somebody who isn't there. */
    static void storyMachine() {
        t.section("AstrattoSkript: the machine"); if (!t.need("the engine runs scripts", c.story.ready())) return; var s = c.story;
        s.objective = ""; s.run("check_count"); t.frames(100); int half = s.get("check_total").intValue(); t.need("counting, " + half + " so far", half > 5 && half < 40);
        var kept = s.save(); t.frames(60); int later = s.get("check_total").intValue(); s.load(kept); t.need("back to " + half + " from " + later + " after loading", s.get("check_total").intValue() == half && later > half);
        for (int i = 0; i < 400 && s.objective.isEmpty(); i++) t.frames(1); t.need("finished by itself: " + s.objective, s.objective.equals("Counted to forty") && s.get("check_total").intValue() == 40);
        int was = s.faults.size(); boolean threw = false; s.run("check_broken"); try { t.frames(3); } catch (RuntimeException e) { threw = true; }
        t.need("a broken one says so and nothing else falls over " + s.faults, !threw && s.faults.size() == was + 1); s.objective = ""; s.run("check_count"); t.frames(30); t.need("the rest still run", s.get("check_total").intValue() > 0);
        var d = c.story.save(); s.load(Map.of("scripts", "bm9wZQ==")); t.need("rubbish for a save doesn't hurt", s.ready()); s.load(d);
    }

    private record Before(int people, long money, float[] blocks) {}
    private static Before look() { return new Before(g.npcs.size(), c.money.pocketOf(c.me), blocks()); }
    /** What's standing round both sets, one number a set. */
    private static float[] blocks() {
        float[] n = new float[2]; int[][] at = {{0, 270, 24, 294}, {160, 238, 214, 248}}; int F = dark.world.DevCity.FLOOR;
        for (int i = 0; i < 2; i++) for (int x = at[i][0]; x <= at[i][2]; x++) for (int z = at[i][1]; z <= at[i][3]; z++) for (int y = F - 1; y < F + 5; y++) n[i] = (n[i] * 31 + g.vox.block(x, y, z)) % 99991; return n;
    }
    private static void after(String how, Before b) {
        t.need(how + ": everything's put back", Arrays.equals(b.blocks, blocks())); t.need(how + ": nobody left behind", g.npcs.stream().noneMatch(n -> n.staged));
        t.need(how + ": same money, " + b.money, c.money.pocketOf(c.me) == b.money); t.need(how + ": the camera and the town are yours again", !c.story.playing() && g.reviewCam == null && c.story.stage.fov() == 0);
        float x = g.player.x, z = g.player.z; g.controller.in.forward = 1; t.frames(40); g.controller.in.forward = 0; t.need(how + ": and he walks", Math.hypot(g.player.x - x, g.player.z - z) > .5);
    }

    /** The whole thing on film. EXSTRESS grades it after. */
    static void storyIntro() {
        t.section("Nothing to Declare"); at(DAY); g.teleport(g.player, 240.5f, dark.world.DevCity.FLOOR, 240); t.frames(30); var b = look(); int faults = c.story.faults.size(); double from = g.time;
        if (!t.need("it starts", c.story.play("intro"))) return; t.frames(1); t.reel.roll("nothing-to-declare", Recorder.FAST); int shot = 0; String was = ""; double next = 0;
        while (c.story.playing() && g.time - from < 90) { t.frames(1); if (g.time > next) { next = g.time + 2.2; t.shot(String.format("intro-%02d-%s", shot++, c.story.stage.where())); } }
        t.cut(); double took = g.time - from; t.need(String.format(Locale.ROOT, "about a minute: %.1f s", took), took > 52 && took < 68); t.need("no faults " + c.story.faults, c.story.faults.size() == faults);
        double fromMiddle = Math.hypot(g.player.x - 225.8, g.player.z - 232.6); t.need(String.format(Locale.ROOT, "in front of the fountain, %.1f m off", fromMiddle), fromMiddle < 1);
        double sum = 0; int poor = 0; for (var k : c.story.stage.takes()) { sum += k.mean(); if (k.worst() < 5) poor++; System.out.printf(Locale.ROOT, "    (cinematic) %-60s mean %.1f worst %.1f %s%n", k.asked(), k.mean(), k.worst(), k.why()); }
        after("seen to the end", b); t.shot("intro-after");
    }

    /** John's six examples, exactly the way he wrote them, in the real game. quick/skript.sh examples makes the file. */
    static void storyExamples() {
        t.section("The six examples"); at(DAY); var at = java.nio.file.Path.of("build/tmp/askript/examples.ask"); if (!t.need("skript.sh examples made " + at, java.nio.file.Files.isRegularFile(at))) return; var s = c.story;
        try { s.open(java.nio.file.Files.readAllBytes(at)); } catch (java.io.IOException e) { t.need("" + e, false); return; } t.need("they load", s.ready());
        for (String name : List.of("hotel", "protec3", "la1fin2", "finaleA", "finaleB", "finaleC")) { int was = s.faults.size(); g.teleport(g.player, 230.5f, dark.world.DevCity.FLOOR, 236); s.run(name); t.frames(60 * 12); boolean scene = s.playing(); for (int i = 0; i < 6 && s.playing(); i++) { s.skip(); t.frames(30); } t.frames(60 * 4); t.need(name + (scene ? ", had a scene up," : "") + " runs without falling over " + s.faults.subList(was, s.faults.size()), s.faults.size() == was); System.out.println("    " + name + ": " + s.log); s.log.clear(); }
        s.reopen(); t.frames(5); t.need("and ours are back", s.ready() && !s.playing()); float x = g.player.x, z = g.player.z; g.controller.in.forward = 1; t.frames(40); g.controller.in.forward = 0; t.need("and he walks", Math.hypot(g.player.x - x, g.player.z - z) > .5);
    }

    /** Skipped at every awkward moment, saved in the middle, in the rain, at night, with a crowd standing on the set, played twice. */
    static void storyTorture() {
        t.section("Nothing to Declare, the hard way"); at(DAY); g.teleport(g.player, 240.5f, dark.world.DevCity.FLOOR, 232); int faults = c.story.faults.size(); var b = look();
        for (float s : new float[]{0, .1f, 5.5f, 9.3f, 14.5f, 15.6f, 24, 33, 42, 50, 57}) { if (!t.need("starts again", c.story.play("intro"))) return; t.frames((int) (s * 60)); boolean still = c.story.playing(); c.story.skip(); t.frames(5); after("skipped at " + s + (still ? "" : " (over already)"), b); }
        c.story.play("intro"); t.frames(60 * 26); var kept = c.story.save(); t.frames(5); after("saved in the middle", b); c.story.load(kept); t.frames(60); t.need("and it doesn't start by itself after loading", !c.story.playing());
        // people where the actors want to stand
        List<Npc> crowd = new ArrayList<>(); float[][] at = {{5.5f, 283.2f}, {4.4f, 281}, {180, 244}, {195.5f, 244.3f}, {208, 249}, {225.8f, 232.6f}}; for (float[] p : at) crowd.add(dark.ai.People.make(g, dark.ai.People.Kind.TOURIST, p[0], p[1], 0)); t.frames(20);
        g.advanceTime(13 * 60, "the test wants it dark"); g.timeSystem.weather.set(astratto.weather.Weather.Kind.RAIN); g.timeSystem.weather.snap(); double from = g.time; c.story.play("intro"); while (c.story.playing() && g.time - from < 100) t.frames(1);
        t.need(String.format(Locale.ROOT, "at night, in a storm, in a crowd: %.1f s", g.time - from), g.time - from < 72); for (Npc n : crowd) g.ai.discard(n); after("in a crowd", b); t.need("no faults " + c.story.faults.subList(faults, c.story.faults.size()), c.story.faults.size() == faults);
    }

    /** Director mode: a little film made from nothing, wound back, undone, saved, opened again and played. */
    static void studioFilm() {
        t.section("Director mode"); at(DAY); float X = 226.5f, Z = 214.5f; g.teleport(g.player, X, dark.world.DevCity.FLOOR, Z); g.controller.camYaw = 0; t.frames(30); var b = look(); var s = c.story.stage; String no = s.openStudio(); if (!t.need("it opens " + no, no == null)) return;
        var d = s.studio(); d.film.name = "check"; t.need("not twice", s.openStudio() != null); t.need("and no scene on top of it", !c.story.play("intro")); float y = dark.world.DevCity.FLOOR;
        d.stand(X + 1, y + 2.4f, Z + 7, .1f, -.15f, 50); String a = d.cast("MAFIA", X - 3, Z), o = d.cast("KINFOLK", X + 3, Z), you = d.cast("you", X, Z - 3); t.frames(20); t.shot("studio-cast"); Map<String, String> suits = new TreeMap<>(); for (var n : s.actors()) suits.put(n.name, "" + c.wardrobe.outfit(n.id)); for (var n : s.actors()) if (!n.name.startsWith("You")) t.need(n.name + " is dressed", !c.wardrobe.outfit(n.id).isEmpty());
        for (String n : List.of(a, o, you)) { float[] w = d.where(n, 0), p = d.on(w[0], y + 1.2f, w[1]); t.need("click " + n + " and you get " + (p == null ? "nobody" : d.at(p[0], p[1])), p != null && n.equals(d.at(p[0], p[1]))); }
        d.menuFor(a, 700, 200); t.frames(3); t.shot("studio-menu"); d.go("CAST", a);
        d.seek(0); d.mark(astratto.cam.Director.Blend.CUT); d.walk(a, X - .48f, Z, 1.5f); d.walk(o, X + .48f, Z, 1.5f); d.seek(2.2); d.cue(a, "act", 1.6, "HANDSHAKE"); d.cue(o, "act", 1.6, "HANDSHAKE"); d.cue(a, "mood", 3, "HAPPY"); t.need("the camera finds a shot", d.shot(List.of(a, o), astratto.cam.AstrattoCam.Size.MEDIUM, astratto.cam.AstrattoCam.Angle.SIDE)); d.go("DIRECT", a); t.frames(3); t.shot("studio-direct");
        d.seek(4); d.cue(a, "say_line", 2, "You got the money or not?"); d.shot(List.of(a), astratto.cam.AstrattoCam.Size.CLOSE, astratto.cam.AstrattoCam.Angle.THREE_QUARTER);
        d.seek(6); d.perform(you); t.need("rolling while you walk them", d.rolling()); d.steer(1, 0, false); t.frames(90); d.steer(1, .4f, true); t.frames(60); t.shot("studio-perform"); d.stop(); float[] end = d.where(you, 99), from = d.where(you, 0); t.need(String.format(Locale.ROOT, "walked %.1f m by hand", Math.hypot(end[0] - from[0], end[1] - from[1])), Math.hypot(end[0] - from[0], end[1] - from[1]) > 3);
        d.seek(6); d.stand(X + 1, y + 2, Z + 6, 0, -.1f, 45); d.mark(astratto.cam.Director.Blend.CUT); d.seek(8.4); d.stand(X + 4, y + 1.7f, Z + 4, .4f, -.05f, 34); d.mark(astratto.cam.Director.Blend.SMOOTH); d.cue(null, "title_card", 1.5, "The *End*");
        for (var n : s.actors()) t.need(n.name + " still has the same clothes on", suits.get(n.name).equals("" + c.wardrobe.outfit(n.id))); double long0 = d.film.length(); int cues = d.film.cues().size(); t.need(String.format(Locale.ROOT, "%.1f s, %d cues, %d marks", long0, cues, d.film.keys().size()), cues >= 8 && d.film.keys().size() == 5); d.film.undo(); t.need("undo", d.film.cues().size() == cues - 1); d.film.redo(); t.need("redo", d.film.cues().size() == cues);
        // wound to the same moment twice it's the same picture, and playing gets you there too
        d.seek(1.5); t.frames(2); float[] p1 = d.where(a, 1.5); d.seek(8); d.seek(1.5); t.frames(2); float ax = 0, az = 0; for (var n : s.actors()) if (n.name.equals(a)) { ax = n.x; az = n.z; } t.need("winding back puts them where they were", Math.hypot(ax - p1[0], az - p1[1]) < .15);
        d.go("CUT", null); d.closed = true; d.hour = 18.4; t.frames(20); t.shot("studio-cut"); d.go("SET", null); t.frames(3); t.shot("studio-set"); d.hour = -1; d.closed = false;
        int fx = (int) Math.floor(X) + 5, fz = (int) Math.floor(Z) - 3; var f = d.save(); t.need("saved " + f, f != null && java.nio.file.Files.isRegularFile(f)); d.load("check"); t.frames(10); t.need("opened again: " + s.actors().size() + " people", s.actors().size() == 3 && d.film.cues().size() == cues && Math.abs(d.film.length() - long0) < .01); float[] e2 = d.where(you, 99); t.need(String.format(Locale.ROOT, "and they end up %.2f m from where they did", Math.hypot(e2[0] - end[0], e2[1] - end[1])), Math.hypot(e2[0] - end[0], e2[1] - end[1]) < .1);
        d.watch(); t.reel.roll("director-mode", Recorder.FAST); double g0 = g.time; int i = 0; while (d.rolling() && g.time - g0 < 20) { t.frames(1); if (i++ % 90 == 0) t.shot("studio-film-" + i / 90); } t.cut(); t.need(String.format(Locale.ROOT, "played to the end in %.1f s", g.time - g0), Math.abs(g.time - g0 - long0) < .5);
        // and nobody's where the marks said if walking and winding disagree
        ax = az = 99; for (var n : s.actors()) if (n.name.equals(you)) { ax = n.x; az = n.z; } t.need(String.format(Locale.ROOT, "played, they're %.2f m off", Math.hypot(ax - e2[0], az - e2[1])), Math.hypot(ax - e2[0], az - e2[1]) < .35);
        d.close(); t.frames(5); after("closed", b); t.need("no faults", c.story.faults.isEmpty());
    }

    /** The console's in the engine now. Everything the game leans on, through the game. */
    static void consoleLook() {
        t.section("Console, out of the engine"); var con = g.ui.console; var core = con.core; if (con.isOpen()) con.close(); long money = c.money.pocketOf(c.me);
        core.set("developer", "0"); core.run("developer 1; echo hi there", true); t.need("a variable and an echo: " + core.line(0), core.f("developer") == 1 && "hi there".equals(core.line(0))); core.run("developer 0", false);
        core.run("hlep", true); t.need("a typo: " + core.line(0), core.line(0).contains("did you mean 'help'")); int n = core.names().size(); t.need(n + " things to type", n > 100);
        core.run("bind k \"echo pressed\"", false); t.need("binds reach the game " + con.binds(), con.binds().containsKey("k")); con.key("k"); t.need("and work", "pressed".equals(core.line(0))); core.run("unbind k", false);
        con.toggle(); t.frames(20); con.input("go", false, false, false, false, false, 0); t.frames(3); t.shot("console-names"); con.input("to ", false, false, false, false, false, 0); con.input("be", false, false, false, false, true, 0); t.need("Tab knows the places: " + core.inputText(), core.inputText().startsWith("goto be") && core.inputText().length() > 7);
        for (int i = 0; i < 40; i++) con.input("", false, true, false, false, false, 0); con.input("commands", true, false, false, false, false, 0); t.frames(3); t.shot("console-list"); con.input("", false, false, false, false, false, 1); t.frames(2); t.shot("console-scrolled"); con.close(); t.frames(40); t.need("shut again, nobody's poorer", !con.isOpen() && c.money.pocketOf(c.me) == money);
        long t0 = System.nanoTime(); for (int i = 0; i < 20000; i++) core.on("ai_disabled"); t.need("asking it is free", System.nanoTime() - t0 < 60_000_000L);
    }
}
