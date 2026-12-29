package dark;

import astratto.game.Game;
import astratto.platform.Window;
import dark.world.DevCity;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Appearance;
import rpg.render.Gfx;
import rpg.ui.Hud;
import rpg.ui.Ui2D;

/**
 * DevCity's scripted acceptance run: the real game on the real engine, off-screen, driven through the same
 * systems play uses - interactions, purchases, tasks, the law - with each check reported and screenshots kept.
 */
public final class CityAcceptance {
    final Window win; final Game game; final Gfx gfx; final Ui2D ui; final String shots;
    Rpg g; Hud hud; City c;
    final List<String> failed = new ArrayList<>();
    int checks;

    public CityAcceptance(Window win, Game game, Gfx gfx, Ui2D ui, String shots) { this.win = win; this.game = game; this.gfx = gfx; this.ui = ui; this.shots = shots; }

    public int run() {
        // a new resident as the creator makes one: the default body in its underwear
        Appearance look = dark.ui.CharacterCreator.startingLook();
        g = game.add(new Rpg(game, "Tester", look, true));
        hud = new Hud(g, gfx);
        g.ui = hud;
        c = g.city;
        // the older checks have an account and pay cash for the small stuff; CityChecksBank starts from nothing
        c.money.openForChecks(); c.money.payWith = dark.econ.Money.Route.POCKET;
        c.smart.instant = true;   // CityChecksSmart turns the hands back on
        motion = new MotionQa(g);
        File film = shots == null ? new File("build/reels/run.reel") : new File(new File(shots).getAbsoluteFile().getParentFile(), "reels/" + new File(shots).getName().replace("city-shots-", "") + ".reel");
        reel = gfx.exstress(win.width, win.height, film, Integer.parseInt(System.getenv().getOrDefault("EXSTRESS_MB", "384")));
        reel.rate = take -> CityChecksReel.rate(take, lastSection == null ? "" : lastSection);
        gfx.findLamps(g.vox);
        // the rest get dressed when somebody first sees them: 500 at once was ten seconds of waiting
        gfx.preload(System.getenv("CITY_ONLY") == null ? g.npcs : g.npcs.stream().filter(n -> n.distTo(g.player) < 60).toList()); gfx.preload(List.of(g.player));
        frames(30);
        need("DevCity is the active map", "devcity".equals(rpg.world.WorldMap.active().id));
        need("the player stands in DevCity", DevCity.inCity(g.player.x, g.player.z));
        long residents = g.npcs.stream().filter(n -> dark.ai.Residents.IDS.containsValue(n.id)).count();
        need("every fixture resident is in town (" + residents + ")", residents == dark.Data.list(dark.Data.root(), "residents").size());
        need("DevCity starts with 500 distinct NPCs", g.npcs.size() == 500 && g.npcs.stream().map(n -> n.id).distinct().count() == 500);
        shot("city-01-spawn");
        try { CityChecks.all(this); }
        catch (OutOfTime e) { need("finished in time (stopped in '" + lastSection + "' after " + Math.round(ran()) + " s)", false); }
        catch (RuntimeException e) { if (e.getCause() instanceof OutOfTime) need("finished in time (stopped in '" + lastSection + "' after " + Math.round(ran()) + " s)", false); else { e.printStackTrace(); need("the run completed without an exception (" + e + ")", false); } }
        cut(); reel.close();
        System.out.println();
        System.out.println("city acceptance: " + (checks - failed.size()) + " / " + checks + " checks passed");
        for (String f : failed) System.out.println("  FAILED: " + f);
        timings();
        return failed.isEmpty() ? 0 : 1;
    }

    // ------------------------------------------------------------------ helpers
    void section(String s) {
        if ("all".equals(System.getenv("CITY_REEL")) && reel != null) { cut(); reel.roll(s); }
        // (finding item leaks) the conservation check at every section's start: the first section after which a kind's
        // ledger and the world disagree is named, so a leak is traced to the section that made it
        if (g != null && g.invariants != null) {
            java.util.Set<String> now = new java.util.HashSet<>();
            for (String f : g.invariants.check(false)) if (f.startsWith("item conservation")) now.add(f);
            for (String f : now) if (!leaks.contains(f)) System.out.println("    (leak) before '" + s + "', after '" + lastSection + "': " + f);
            leaks = now;
        }
        closeTiming();
        lastSection = s;
        // the check method that opened the section (the name CITY_ONLY takes), from the caller's frame
        String method = StackWalker.getInstance().walk(f -> f.skip(1).filter(x -> x.getClassName().startsWith("dark.CityChecks") && x.getDescriptor().startsWith("()")).findFirst().map(StackWalker.StackFrame::getMethodName).orElse("?"));
        sectionMethod = method; sectionWall = System.nanoTime(); sectionSim = g == null ? 0 : g.time; sectionFailed = false; sectionTick = tickNs; sectionDraw = drawNs;
        System.out.println("== " + s);
    }

    // ------------------------------------------------------------------ test speed (where the run's time goes)
    /**
     * Per section: the wall-clock seconds it took, the game seconds it simulated and the method that runs it. At the end of
     * the run the slowest sections are listed, the whole table written to build/logs/section-times.tsv, and the failed
     * sections given as a CITY_ONLY line that reruns exactly them.
     */
    private record Timing(String section, String method, double wall, double sim, boolean failed, String block, double tick, double drawn) {}
    /** The block of the run now going (CityChecks.all), for the shard planner. */
    String block = "";
    private final List<Timing> timings = new ArrayList<>();
    private String sectionMethod; private long sectionWall, sectionTick, sectionDraw; private double sectionSim; private boolean sectionFailed;
    private void closeTiming() {
        if (sectionMethod == null) return;
        timings.add(new Timing(lastSection, sectionMethod, (System.nanoTime() - sectionWall) / 1e9, g == null ? 0 : g.time - sectionSim, sectionFailed, block, (tickNs - sectionTick) / 1e9, (drawNs - sectionDraw) / 1e9));
        sectionMethod = null;
    }
    private void timings() {
        closeTiming();
        if (timings.isEmpty()) return;
        if (filmNs > 0) System.out.printf("    (where the time went) world %.0f s, finding the shot %.0f s, drawing %.0f s, saving pictures %.0f s%n", tickNs / 1e9, aimNs / 1e9, drawNs / 1e9, filmNs / 1e9);
        double total = 0; for (Timing x : timings) total += x.wall;
        List<Timing> slow = new ArrayList<>(timings);
        slow.sort((a, b) -> Double.compare(b.wall, a.wall));
        System.out.printf("%nsection times: %.0f s over %d sections; the slowest:%n", total, timings.size());
        for (Timing x : slow.subList(0, Math.min(15, slow.size())))
            System.out.printf("  %6.1f s  %5.1f%%  %-28s %6.0f game s  (world %5.1f s, drawing %5.1f s)  %s%n", x.wall, 100 * x.wall / total, x.method, x.sim, x.tick, x.drawn, x.section);
        java.util.LinkedHashSet<String> rerun = new java.util.LinkedHashSet<>();
        for (Timing x : timings) if (x.failed && !x.method.equals("?")) rerun.add(x.method);
        if (!rerun.isEmpty()) System.out.println("rerun the failed sections: CITY_ONLY=" + String.join(",", rerun));
        try {
            String shard = System.getenv("CITY_SHARD");
            // only a full run's table plans the shards: a shard's or a CITY_ONLY subset's is kept beside it
            String only = System.getenv("CITY_ONLY");
            File out = new File(shard != null && !shard.isBlank() ? "build/logs/section-times-shard" + shard.replace('/', 'o') + ".tsv"
                    : only != null && !only.isBlank() ? "build/logs/section-times-subset.tsv" : "build/logs/section-times.tsv");
            out.getParentFile().mkdirs();
            StringBuilder b = new StringBuilder("method\tsection\twall_s\tgame_s\tfailed\tblock\ttick_s\tdraw_s\n");
            for (Timing x : timings) b.append(x.method).append('\t').append(x.section).append('\t').append(String.format("%.2f", x.wall)).append('\t').append(String.format("%.1f", x.sim)).append('\t').append(x.failed).append('\t').append(x.block).append('\t').append(String.format("%.2f", x.tick)).append('\t').append(String.format("%.2f", x.drawn)).append('\n');
            java.nio.file.Files.writeString(out.toPath(), b.toString());
        } catch (java.io.IOException e) { System.out.println("    (times) not written: " + e.getMessage()); }
    }
    private java.util.Set<String> leaks = new java.util.HashSet<>();
    /** LEAK_WATCH set: conservation looked at every half second, and the world's latest events printed when it changes. */
    static final boolean LEAK_WATCH = System.getenv("LEAK_WATCH") != null;
    private long leakTick;
    private java.util.Set<String> watched = new java.util.HashSet<>();
    private java.util.IdentityHashMap<rpg.item.ItemStack, String> watchedPlaces = new java.util.IdentityHashMap<>();
    void leakWatch() {
        java.util.Set<String> now = new java.util.HashSet<>();
        var were = watchedPlaces;
        for (String f : g.invariants.check(false)) if (f.startsWith("item conservation")) now.add(f);
        watchedPlaces = g.invariants.places;
        if (!now.equals(watched)) {
            for (var e : were.entrySet()) if (!watchedPlaces.containsKey(e.getKey()) && now.stream().anyMatch(f -> f.startsWith("item conservation: " + e.getKey().def.id + " "))) System.out.println("      gone: " + e.getKey() + ", last at " + e.getValue());
            System.out.printf("    (leakwatch) t %.1f in '%s': %s%n", g.time, lastSection, now);
            var ev = g.state.all();
            for (var e : ev.subList(Math.max(0, ev.size() - 12), ev.size())) System.out.println("      | " + e.line());
        }
        watched = now;
    }
    private String lastSection = "start";
    boolean need(String what, boolean ok) {
        checks++;
        System.out.println("  [" + (ok ? " ok " : "FAIL") + "] " + what);
        if (!ok) { failed.add(what); sectionFailed = true; }
        return ok;
    }
    private long simulationFrame;
    // Match a motion track by name, or request all of them with "*". Save the existing
    // render so capturing frames 1, 4, 7, ... never advances the rig a second time.
    private static final String THREES = System.getenv("CITY_THREES");
    private MotionQa.Track filmed;
    private int filmFrame, take;
    private void captureMotion() {
        if (shots == null || THREES == null || THREES.isBlank()) return;
        for (var track : motion.tracks) {
            if (!THREES.equals("*") && !track.name.equalsIgnoreCase(THREES)) continue;
            if (filmed != track) { filmed = track; filmFrame = 0; take++; }
            if (filmFrame++ % 3 == 0) {
                String label = track.name.replaceAll("[^a-zA-Z0-9_-]+", "-");
                String file = String.format("motion-%03d-%s-%04d.png", take, label, filmFrame);
                rpg.MainAccess.shot(gfx, win.width, win.height, new File(shots, file));
            }
            return;
        }
        filmed = null;
    }
    /** Not a RuntimeException: half the checks swallow those. */
    static final class OutOfTime extends Error { OutOfTime() { super("out of time", null, false, false); } }
    /** Since the program started, loading included: that's what city.sh counts before it pulls the plug at budget + 60. */
    private static double ran() { return (System.currentTimeMillis() - BORN) / 1000.0; }
    private static final long BORN = ProcessHandle.current().info().startInstant().map(java.time.Instant::toEpochMilli).orElse(CityChecks.STARTED);
    private boolean gaveUp;
    void frames(int n) {
        // stop while there's still time to save the film and say how far it got: a killed run leaves neither
        if (!gaveUp && System.getenv("CITY_BUDGET") != null && ran() > CityChecks.BUDGET + 38) { gaveUp = true; throw new OutOfTime(); }
        for (int i = 0; i < n; i++) {
            if (!gaveUp && (i & 31) == 31 && System.getenv("CITY_BUDGET") != null && ran() > CityChecks.BUDGET + 38) { gaveUp = true; throw new OutOfTime(); }
            long t0 = System.nanoTime();
            game.tick(1 / 60f);
            long t1 = System.nanoTime();
            // Explicit logic runs often advance one frame per call. Keep their cadence across calls.
            simulationFrame++; CityChecks.walked();
            if (reel.rolling()) CityChecksReel.aim(1 / 60f); long t2 = System.nanoTime(); aimNs += t2 - t1;
            if (drawAll || reel.rolling() || motion.recording() || g.ui.picking != null || FIXED_CADENCE && g.ui.screen != null || (FIXED_CADENCE ? simulationFrame % DRAW_EVERY == 0 : i % DRAW_EVERY == 0 || i == n - 1)) draw();
            tickNs += t1 - t0; drawNs += System.nanoTime() - t2; long t3 = System.nanoTime();
            if (motion.recording()) { motion.sample(); captureMotion(); }
            if (reel.rolling()) reel.frame(g.time, reel.due() ? CityChecksReel.facts(g) : List.of(), CityChecksReel.shot()); filmNs += System.nanoTime() - t3;   // Hoodie, that's the 180 seconds nobody could account for
            if (LEAK_WATCH && ++leakTick % 30 == 0) leakWatch();
        }
    }
    /**
     * How often the off-screen run draws a frame (every third by default). CITY_DRAW=N draws one in N for logic-only
     * stress runs; a screenshot always draws its own frame. Animation checks that read the posed body need the default.
     */
    static final boolean FIXED_CADENCE = System.getenv("CITY_DRAW") != null;
    static final int DRAW_EVERY = Math.max(1, Integer.parseInt(System.getenv().getOrDefault("CITY_DRAW", "3")));
    /** Draw every frame while set (motion QA needs every pose the renderer makes). */
    boolean drawAll;
    /** Motion QA for the checks (MotionQa): tracks sampled every frame. */
    MotionQa motion;
    /** EXSTRESS: films into memory while a check runs. t.reel.roll("name"), t.reel.mark("the knock"), t.cut(). CITY_REEL=all films every section. */
    astratto.exstress.Recorder reel;
    /** Ends the film. Blank pictures fail the check: if there was nothing to see, nobody saw it work. */
    void cut() {
        if (!reel.rolling()) return;
        CityChecksReel.packUp(); reel.cut(); need("the film isn't blank (" + reel.blanks() + " blank)", reel.blanks() == 0);
    }
    /** Wall time spent stepping the world and drawing it (for the section times). */
    long tickNs, drawNs, aimNs, filmNs;
    /** Adam: just before and just after a picture is taken. For showing a pose that isn't the game's own, like a fall out of the lab. */
    Runnable dress, undress;
    void draw() { if (dress == null) shoot(); else { dress.run(); try { shoot(); } finally { undress.run(); } } }
    private void shoot() { rpg.MainAccess.drawGame(g, gfx, ui, hud, win.width, win.height, 1 / 60f); }
    void shot(String name) {
        if (shots == null) return;
        // while somebody's joints are on the clock a picture mustn't move them on a step: it reads as a snapped knee
        // Adam: a still is a picture of its own, so it needs the bodies put in place like any other. Without this every "last picture" had them back on their feet
        if (dress != null) dress.run();
        try {
            rpg.MainAccess.drawGame(g, gfx, ui, hud, win.width, win.height, motion.recording() || drawAll || reel.rolling() ? 1e-4f : 1 / 60f);
            rpg.MainAccess.shot(gfx, win.width, win.height, new File(shots, name + ".png"));
        } finally { if (dress != null) undress.run(); }
    }
    /** A screen of interface alone (a menu before play), drawn over a dark backdrop and captured. */
    void shotUi(String name, java.util.function.Consumer<Ui2D> paint) {
        if (shots == null) return;
        ui.begin(gfx.cmd);
        ui.rect(0, 0, win.width, win.height, 0xFF07090C);
        paint.accept(ui);
        ui.end();
        gfx.frame(win.width, win.height);
        rpg.MainAccess.shot(gfx, win.width, win.height, new File(shots, name + ".png"));
    }
    /** Draws an interface frame without keeping a picture (for checks over several frames). */
    void shotUiQuiet(java.util.function.Consumer<Ui2D> paint) {
        ui.begin(gfx.cmd);
        paint.accept(ui);
        ui.end();
        gfx.frame(win.width, win.height);
    }
    /** Puts the player at a place's point, facing a direction (yaw radians), and lets the world settle a moment. */
    void at(float x, float y, float z, float yaw) {
        g.teleport(g.player, x, y, z);
        g.controller.snapTo(yaw);
        frames(4);
        gfx.preloadWorld(g, x, z);
        gfx.preloadChunks(g, x, z);
        frames(24);
    }
    void at(String place, String point, float yaw) { float[] p = DevCity.place(place).point(point); at(p[0], p[1], p[2], yaw); }
    /** Runs the world for real seconds of game time (with the AI). */
    void run(float seconds) { int n = (int) (seconds * 60); for (int i = 0; i < n; i++) { game.tick(1 / 60f); if (i % 30 == 0) draw(); } }
}
