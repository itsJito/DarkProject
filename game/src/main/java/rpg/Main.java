package rpg;

import astratto.Astratto;
import astratto.bridge.AstrattoNative;
import astratto.bridge.NativeEngine;
import astratto.game.Game;
import astratto.platform.Input;
import astratto.platform.Window;
import java.io.File;
import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryUtil;
import rpg.actor.Appearance;
import rpg.render.Gfx;
import rpg.ui.Dialog;
import rpg.ui.Hud;
import rpg.ui.TitleScreen;
import rpg.ui.Ui2D;
import rpg.world.Places;

import static org.lwjgl.glfw.GLFW.*;

/**
 * DarkProject on the Astratto Engine: create a resident, then live in DevCity.
 * <pre>
 *   ./gradlew run              the front menu and character creator, then DevCity
 *./gradlew cityAcceptance off-screen: DevCity's acceptance checks, scripted through the real systems, with screenshots
 *   ./gradlew bench            frame times over a fixed DevCity tour
 * </pre>
 * Default controls (remappable): WASD walk, Shift sprint, Space jump, mouse look, LMB fire / attack, RMB aim, R reload,
 * E interact (hold for every option), 1-4 firearm slots, TAB held weapon selector, P phone, F5/F6 save/load, Esc menu.
 */
public final class Main {
    public static void main(String[] args) {
        if (java.util.Arrays.asList(args).contains("--paradiso")) {
            dark.paradiso.Paradiso.run(args);
            return;
        }
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> crashLog(e, null));
        boolean hidden = false;
        city = false;
        bench = false;
        String shots = null;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--hidden" -> hidden = true;
                case "--shots" -> shots = args[++i];
                case "--bench" -> bench = true;
                case "--city" -> city = true;
                default -> { System.err.println("unknown argument " + args[i]); System.exit(2); }
            }
        }
        if (!city && !bench) Breadcrumbs.open(VERSION);
        int code = run(hidden, shots);
        Breadcrumbs.close();
        System.exit(code);
    }

    /** --bench: the frame-time benchmark (see Bench), in a 1920 x 1080 window. */
    static boolean bench;
    /** --city: DevCity's scripted acceptance run (dark.CityAcceptance). */
    static boolean city;

    static int run(boolean hidden, String shots) {
        System.out.println(Astratto.NAME + " " + Astratto.VERSION + " - DarkProject " + VERSION + (Astratto.javaFallbackAllowed() ? "" : " (Java fallbacks disabled)"));
        // the recordings decode on background threads while the window, the engine and the intro come up
        rpg.audio.Sfx.warm();
        new Thread(dark.world.DevCity::cells, "devcity-layout").start();
        Window win = new Window();
        win.show = !hidden;
        win.appId = "Hoodie.DarkProject";
        if (bench) win.create("DarkProject - bench", 1920, 1080);
        else win.create("DarkProject", Integer.getInteger("dark.width", 1600), Integer.getInteger("dark.height", 900));
        if (!win.gl45) { System.err.println("the native renderer needs OpenGL 4.5: " + win.glInfo); return 1; }
        int status;
        // play goes round from the front menu to a session and back: each session a fresh engine and world in the one window
        while (true) {
            int[] out = new int[1];
            boolean again = session(win, shots, out);
            status = out[0];
            if (!again || win.shouldClose()) break;
        }
        win.destroy();
        return status;
    }

    /** One engine, world and renderer, run to the end; true when play asked to go back to the front menu. */
    private static boolean session(Window win, String shots, int[] status) {
        NativeEngine.Config cfg = new NativeEngine.Config();
        cfg.audioDevice = !city;
        // RPG_NONDET=1: an automated run on every worker thread, as play has it (to catch what only threading shows)
        cfg.deterministic = city && System.getenv("RPG_NONDET") == null;
        long boot = System.nanoTime();
        Game game;
        try { game = Game.create(cfg); }
        catch (IllegalStateException e) { System.err.println(e.getMessage()); status[0] = 1; return false; }
        System.out.println(AstrattoNative.buildInfo());
        System.out.printf("[Load] native services %.2fs%n", (System.nanoTime() - boot) / 1e9);
        boot = System.nanoTime();
        long world = dark.world.DevCity.build(game.engine());
        game.activate(world);
        System.out.printf("[Load] %s %.2fs%n", rpg.world.WorldMap.active().title, (System.nanoTime() - boot) / 1e9);
        boot = System.nanoTime();
        Gfx gfx = new Gfx(game.engine(), win.width, win.height);
        Ui2D ui = new Ui2D(gfx.renderer());
        ui.voice = new Ui2D.Voice() {
            @Override public void cue(String n, boolean device) {
                var sfx = rpg.audio.Sfx.ready(game); if (sfx == null) return;
                float gain = n.equals("list_hover") || n.equals("UI_hover") ? .3f : .45f;
                if (device) sfx.ui(n.endsWith("hover") ? "gui_switch" : n.equals("back") ? "gui_down" : n, gain); else sfx.menu(n, gain);
            }
            @Override public int count() { var sfx = rpg.audio.Sfx.ready(game); return sfx == null ? 0 : sfx.uiPlayed; }
        };
        System.out.printf("[Load] renderer and UI %.2fs%n", (System.nanoTime() - boot) / 1e9);
        boolean again = false;
        try {
            if (city) status[0] = new dark.CityAcceptance(win, game, gfx, ui, shots).run();
            else if (bench) status[0] = new Bench(win, game, gfx, ui).run();
            else again = play(win, game, gfx, ui, world);
        } finally {
            ui.free();
            gfx.close();
            game.close();
        }
        return again;
    }

    private static boolean brandShown;
    private static void splash(Window win, Game game, Gfx gfx, Ui2D ui, rpg.ui.LoadingScreen loading) {
        double elapsed = 0;long started=System.nanoTime(),last=started;
        while (!win.shouldClose() && elapsed < 5.4) {
            win.poll();float dt=frameDt(last);last=System.nanoTime();elapsed=(last-started)/1e9;game.tick(dt);
            loading.prime();
            ui.begin(gfx.cmd); ui.rect(0,0,win.width,win.height,0xFF07090C);
            float alpha = (float)Math.max(0,Math.min(1,Math.min(elapsed/0.7,(5.4-elapsed)/0.7))); float size = Math.min(300,win.height*0.42f);
            ui.rectTex(ui.engineLogo,(win.width-size)/2,(win.height-size)/2-25,size,size,0,0,1,1,rpg.ui.Style.fade(0xFFFFFFFF,alpha));
            ui.centered("ASTRATTO ENGINE",win.width/2f,win.height/2f+size/2,18,rpg.ui.Style.fade(0xFF7DB9E8,alpha));
            ui.end(); gfx.frame(win.width,win.height); win.swap(); win.input.endFrame();
        }
        System.out.printf("[Load] engine intro %.2fs%n",(System.nanoTime()-started)/1e9);
    }

    // ------------------------------------------------------------------ play
    /** Plays from the front menu; true to come back to it (Quit to menu), false to leave the game. */
    private static boolean play(Window win, Game game, Gfx gfx, Ui2D ui, long world) {
        Input in = win.input;
        Gfx.Preview preview = new Gfx.Preview();
        long studio = rpg.world.TitleStage.build(game.engine());
        if (world == 0) game.activate(studio);
        preview.world = studio; preview.studio = true; preview.x = rpg.world.TitleStage.STAND_X; preview.y = Places.FLOOR; preview.z = rpg.world.TitleStage.STAND_Z;
        long last = System.nanoTime();
        win.setCursorLocked(false);
        gfx.cmd.world(world); // No 3D studio pass behind opaque menu artwork.
        // ---- the front menu: a black screen and its items
        TitleScreen title = new TitleScreen(VERSION);
        // the loading music decodes while the player is still on the menus, so it's ready the moment the load starts
        if (loadingMusicPcm == null) loadingMusicPcm = rpg.audio.Sfx.prepareMusic(LOADING_MUSIC, LOADING_CUE);
        var loading = new rpg.ui.LoadingScreen(ui, LOADING_TIPS, System.nanoTime(), LOADING_BEAT);
        title.sound = n -> { var sfx = rpg.audio.Sfx.ready(game); if (sfx != null) sfx.menu(n, 0.5f); };
        rpg.ui.SettingsPanel menuSettings = new rpg.ui.SettingsPanel(Preferences.load(java.nio.file.Path.of("saves", "preferences.json")), p -> {
            gfx.menuPreferences = p; p.mix(game.commands()); win.setFullscreen(p.fullscreen); win.setVsync(p.vsync);
        }, true);
        title.settings = menuSettings::show;
        if (!brandShown) { brandShown = true; splash(win, game, gfx, ui, loading); }
        // the sound bank, built at the cut from the intro to the menu (its recordings decoded meanwhile), so no click pays for it
        rpg.audio.Sfx.shared(game);

        Profiles.Profile profile = null;
        boolean fresh = false;
        while (!win.shouldClose()) {
            win.poll();
            float dt = frameDt(last); last = System.nanoTime();
            mouse(ui, in);
            game.tick(dt);
            loading.prime();

            ui.begin(gfx.cmd);
            if (menuSettings.open) {
                ui.rect(0, 0, win.width, win.height, 0xFF000000);
                boolean capture = menuSettings.capturingKey(); menuSettings.keyInput(in); if (capture) { ui.click = ui.rclick = false; if (!menuSettings.capturingKey()) ui.cue("menu_select"); }
                menuSettings.draw(ui, win.width, win.height); if (!capture && in.keyPressed(GLFW_KEY_ESCAPE)) { menuSettings.escape(); ui.cue("back"); }
                TitleScreen.cursor(ui);
            } else title.draw(ui, win.width, win.height, dt, in.keyPressed(GLFW_KEY_ENTER) || in.keyPressed(GLFW_KEY_KP_ENTER), in.keyPressed(GLFW_KEY_ESCAPE),
                    in.keyPressed(GLFW_KEY_UP) || in.keyPressed(GLFW_KEY_W), in.keyPressed(GLFW_KEY_DOWN) || in.keyPressed(GLFW_KEY_S), in.keyPressed(GLFW_KEY_DELETE));
            ui.end();
            gfx.frame(win.width, win.height);
            win.swap();
            in.endFrame();
            // (0.5.0) RPG_AUTOPLAY="seconds" (with RPG_PROFILES_DIR, never the player's own profiles): the first profile
            // there continued, else a new one begun - the load as a player has it, then that long played, then the game left
            if (AUTOPLAY > 0 && autoplayStarted < 0) {
                autoplayStarted = System.nanoTime();
                var have = Profiles.list();
                if (!have.isEmpty()) { profile = have.get(0); break; }
                profile = Profiles.create("Autoplay", dark.ui.CharacterCreator.startingLook());
                fresh = true;
                break;
            }
            if (title.choice == TitleScreen.Choice.QUIT) { loading.free(); title.free(ui); return false; }
            if (title.choice == TitleScreen.Choice.CONTINUE && title.selected != null) { profile = title.selected; break; }
            if (title.choice == TitleScreen.Choice.NEW) {
                dark.ui.CharacterCreator form = creator(win, game, gfx, ui, preview, in);
                last = System.nanoTime();
                title.choice = TitleScreen.Choice.NONE;
                if (form == null) { title.refresh(); continue; }
                profile = Profiles.create(form.nickname(), form.look);
                if (profile == null) { title.refresh(); continue; }
                profile.first = form.first(); profile.last = form.last(); profile.walk = form.walk.name();
                Profiles.write(profile);
                if (form.portrait != null) try {
                    javax.imageio.ImageIO.write(form.portrait, "png", Profiles.dir(profile.slot).resolve("license.png").toFile());
                } catch (java.io.IOException ex) { System.err.println("[DMV] Could not save portrait: " + ex.getMessage()); }
                fresh = true;
                break;
            }
        }
        title.free(ui);
        if (win.shouldClose() || profile == null) { loading.free(); return false; }
        long loadStarted = System.nanoTime();
        // Start the reel when the audio command actually reaches the mixer.
        // A quick menu skip can still be ahead of the decoder.
        while ((!loadingMusicPcm.isDone() || !loading.openingReady()) && !win.shouldClose()) {
            loading.prime();
            win.poll();
            java.util.concurrent.locks.LockSupport.parkNanos(1_000_000);
        }
        if (win.shouldClose()) { loading.free(); return false; }
        loadingMusic = rpg.audio.Sfx.music(game, loadingMusicPcm.getNow(null), LOADING_MUSIC_GAIN, .21f);
        loadingMusicPcm = null;
        game.pump();
        loading.start(gfx.menuPreferences.reducedMotion);
        loadingScreen = loading; loadingWindow = win;
        loading.stage("Loading", 0.02f); loading.pump(gfx, win);
        // The roster is built during init, before Game.add returns.
        Rpg g = new Rpg(game, profile.name, profile.look, false);
        g.profile = profile;
        g.loadingFrame = () -> loading.pump(gfx, win);
        loading.stage("Waking the city", 0.2f); loading.pump(gfx, win);
        game.add(g);
        loading.stage("Waking the city", 0.38f); loading.pump(gfx, win);
        g.player.gaitStyle = rpg.actor.Gait.Style.player(profile.walk);
        Hud hud = new Hud(g, gfx);
        g.ui = hud;
        gfx.findLamps(g.vox, g.loadingFrame);
        loading.stage("Opening profile", .40f);
        if (!fresh && profile.hasSave() && !new SaveSystem(g).load(profile.save())) g.chat.warn("The save for " + profile.name + " could not be loaded: a fresh start.");
        if (fresh) new SaveSystem(g).save(profile.save());
        loading.stage("Meeting the locals", .41f);
        int[] built = {0};
        gfx.preload(g.npcs, () -> pumpLoading(gfx, .41f + .20f * ++built[0] / Math.max(1, g.npcs.size())));
        gfx.preload(java.util.List.of(g.player));
        loading.stage("Streaming the streets", 0.62f); loading.pump(gfx, win);
        preloadAll(g, gfx);
        loading.stage("Settling in", 0.8f); loading.pump(gfx, win);
        warmFrames(g, gfx, ui, hud, win.width, win.height);
        loading.stage("Ready", 1f);
        loading.close();
        // the music goes out with the last slide's fade and a little after it
        rpg.audio.Sfx.stopMusic(game, loadingMusic, 1.2f);
        game.pump();
        loadingMusic = 0; loadingMusicPcm = null;
        // the last slide eases out to black before the world fades up
        long fadeFrom = System.nanoTime();
        while ((System.nanoTime() - fadeFrom) / 1e9 < 0.35 && !win.shouldClose()) { loading.pump(gfx, win); try { Thread.sleep(2); } catch (InterruptedException e) { break; } }
        loading.free();
        g.loadingFrame = null;
        loadingWindow = null;
        loadingScreen = null;
        in.endFrame();
        System.out.printf("[Load] session, audio, figures and save %.2fs%n", (System.nanoTime() - loadStarted) / 1e9);
        boolean[] toTitle = {false};
        hud.onTitle = () -> { toTitle[0] = true; win.requestClose(); };
        if (!(fresh && AUTOPLAY <= 0 && g.city.story.play("intro"))) hud.arrive();   // a new face gets the intro first. the log-in: its sound, and the world faded up out of the loading black
        double sessionStart = g.time;
        try { gameLoop(win, game, gfx, ui, g, hud, in); } finally { hud.close(); }
        // the profile is saved as it is left (for the menu, or out of the game)
        if (g.player.alive) new SaveSystem(g).save(profile.save());
        Profiles.played(profile, g, g.time - sessionStart);
        if (toTitle[0]) { win.cancelClose(); return true; }
        return false;
    }

    /** The loading screen's tip: a gold TIP tag and the tip in large, plain, high-contrast type on a dark band, centred low. */
    /** The loading screen while a load's under way (null otherwise), and the window it draws to. */
    static rpg.ui.LoadingScreen loadingScreen;
    static Window loadingWindow;
    /** First percussion entry at 28.425 s. A short pickup leaves time for the screen to fade up. */
    static final String LOADING_MUSIC = "music/paradise_loading.ogg";
    static final double LOADING_CUE = 28.2;
    public static final astratto.skaletech.Beat LOADING_BEAT = new astratto.skaletech.Beat(150, 28.425 - LOADING_CUE, 16);
    static final float LOADING_MUSIC_GAIN = 0.75f;
    static java.util.concurrent.CompletableFuture<float[]> loadingMusicPcm;
    static long loadingMusic;

    static void pumpLoading(Gfx gfx, float done) {
        if (loadingScreen == null || loadingWindow == null) return;
        loadingScreen.stage(null, done);
        loadingScreen.pump(gfx, loadingWindow);
    }

    /** One of these shows while a resident is loaded. */
    public static final String[] LOADING_TIPS = {
            "Die or get busted and your cash is gone. Bank it.",
            "No bank account yet? See the teller, 9 to 5. Bring $50.",
            "Savings are untouchable. Death and arrest can't reach them.",
            "Anything $1,000 and up comes out of Checking. Leave the cash at home.",
            "White guns vanish when you die. Blue guns go back to your locker.",
            "Seen in that outfit? Change it. Cops remember clothes.",
            "Hollow stars: they're searching. Filled stars: they see you.",
            "Losing the cops doesn't lose the warrant. Pay your fines.",
            "One to three stars gets you County. Four or more gets you State Prison.",
            "Four stars brings SWAT. Surrender while it's still an option.",
            "Cameras make great witnesses. Smash them before the job, not after.",
            "A suppressor keeps a shot quiet, not silent.",
            "Hurt arms ruin your aim. Hurt legs slow you down. Patch up.",
            "Hungry? Your stamina comes back slower. Eat before a fight.",
            "The Gunstore's range training unlocks Focus. Slow time, hit more.",
            "Two handguns, two long guns. That's all you can carry.",
            "Set a safehouse and wake up at home, not in the hospital."};

    private static long lastClick;
    /** (0.5.0) RPG_AUTOPLAY: seconds of play an automated run plays (0: not one), and when it began. */
    static final double AUTOPLAY = System.getenv("RPG_AUTOPLAY") != null && System.getenv("RPG_PROFILES_DIR") != null ? Double.parseDouble(System.getenv("RPG_AUTOPLAY")) : 0;
    static long autoplayStarted = -1, autoplayPlayStart = -1;
    static final java.util.List<Float> autoplayFrames = new java.util.ArrayList<>();

    /** The character creator; null when cancelled (nothing is created). */
    private static dark.ui.CharacterCreator creator(Window win, Game game, Gfx gfx, Ui2D ui, Gfx.Preview preview, Input in) {
        dark.ui.CharacterCreator form = new dark.ui.CharacterCreator();
        preview.license = true;
        form.sound = n -> { var sfx = rpg.audio.Sfx.ready(game); if (sfx != null) sfx.menu(n, 0.5f); };
        long last = System.nanoTime();
        while (!win.shouldClose() && !form.done && !form.cancelled) {
            win.poll();
            float dt = frameDt(last); last = System.nanoTime();
            mouse(ui, in);
            game.tick(dt);
            preview.focus = form.focusAmount; preview.aim = form.focusAmount; preview.zoom = form.zoom;
            gfx.creator(preview, form.look, form.turn, win.width, win.height, dt, game.time());
            ui.begin(gfx.cmd);
            form.draw(ui, win.width, win.height, new dark.ui.CharacterCreator.Keys(in.typed, in.keyPressed(GLFW_KEY_BACKSPACE), in.keyPressed(GLFW_KEY_ENTER) || in.keyPressed(GLFW_KEY_KP_ENTER),
                    in.keyPressed(GLFW_KEY_TAB), in.keyPressed(GLFW_KEY_UP), in.keyPressed(GLFW_KEY_DOWN), in.keyPressed(GLFW_KEY_LEFT), in.keyPressed(GLFW_KEY_RIGHT)));
            if (in.keyPressed(GLFW_KEY_ESCAPE)) { form.cancelled = true; ui.cue("cancel"); }
            ui.end();
            gfx.frame(win.width, win.height);
            win.swap();
            in.endFrame();
        }
        if (form.done && !win.shouldClose()) {
            // Pose for the license independently of the last inspection angle.
            ui.click = ui.rclick = ui.down = false; ui.scroll = 0;
            preview.focus = preview.aim = form.focusAmount = 1;
            preview.zoom = form.zoom = form.turn = 0;
            var idle = new dark.ui.CharacterCreator.Keys(java.util.List.of(), false, false, false, false, false, false, false);
            int w = win.width, h = win.height;
            for (int i = 0; i < 4; i++) {
                gfx.creator(preview, form.look, 0, w, h, 1f / 60, game.time());
                ui.begin(gfx.cmd);
                form.draw(ui, w, h, idle);
                ui.end();
                gfx.frame(w, h);
            }
            var p = dark.ui.CharacterCreator.photo(w, h);
            var frame = frame(gfx, w, h);
            form.portrait = frame.getSubimage(p.x, p.y, p.width, p.height);
            int still = ui.texture(frame);
            long shutter = System.nanoTime();
            for (float t = 0; t < .65f && !win.shouldClose(); t = (System.nanoTime() - shutter) / 1e9f) {
                win.poll();
                ui.begin(gfx.cmd);
                ui.rectTex(still, 0, 0, w, h, 0, 0, 1, 1, 0xFFFFFFFF);
                if (!gfx.menuPreferences.reducedMotion && t < .19f)
                    ui.rect(p.x, p.y, p.width, p.height, rpg.ui.Style.fade(0xFFFFFFFF, .8f * (1 - t / .19f)));
                ui.end();
                gfx.frame(w, h);
                win.swap();
                in.endFrame();
            }
            ui.release(still);
        }
        preview.license = false;
        return form.done && !win.shouldClose() ? form : null;
    }

    /** The game itself, until the window is asked to close. */
    private static void gameLoop(Window win, Game game, Gfx gfx, Ui2D ui, Rpg g, Hud hud, Input in) {
        long last = System.nanoTime();
        boolean cursorFree = false;
        win.setCursorLocked(true);
        // a mouse button is the body's only when it went down while the mouse was looking (not on a menu): the click
        // that picks a dialogue choice or closes a window is never also a swing when the menu closes under it
        boolean mainArmed = false, offArmed = false, wasPaused = false, crouchToggle = false, sprintToggle = false, aimToggle = false;
        var coverTap = new Preferences.CoverTap();
        double tabAt = -1;
        hud.settings.displayChanged = () -> { win.setFullscreen(hud.settings.values.fullscreen); win.setVsync(hud.settings.values.vsync); };
        hud.settings.displayChanged.run();
        hud.onQuit = win::requestClose;
        while (!win.shouldClose()) {
            long frameStart = System.nanoTime();
            win.poll();
            float dt = frameDt(last); last = System.nanoTime();
            // (0.5.0) an automated play run: its frames timed, and the game left when its time is up
            if (AUTOPLAY > 0) {
                if (autoplayFrames.size() < 200_000) autoplayFrames.add(dt * 1000f);
                if (autoplayPlayStart < 0) autoplayPlayStart = System.nanoTime();
                if ((System.nanoTime() - autoplayPlayStart) / 1e9 > AUTOPLAY) {
                    float[] f = new float[autoplayFrames.size()]; for (int k = 0; k < f.length; k++) f[k] = autoplayFrames.get(k);
                    java.util.Arrays.sort(f); int over = 0; for (float x : f) if (x > 33) over++;
                    System.out.printf("[autoplay] %d frames: median %.1f ms, p95 %.1f, p99 %.1f, worst %.1f, %d over 33 ms; %d npcs, %d animals%n", f.length,
                            f[f.length / 2], f[(int) (f.length * 0.95)], f[(int) (f.length * 0.99)], f[f.length - 1], over, g.npcs.size(), g.animals == null ? 0 : g.animals.all().size());
                    win.requestClose();
                }
            }

            // Hoodie: a scene's on, the only thing you can do is walk out of it
            if (g.city.story.playing()) { if (in.keyPressed(GLFW_KEY_SPACE) || in.keyPressed(GLFW_KEY_ESCAPE) || in.keyPressed(GLFW_KEY_ENTER)) g.city.story.skip(); in.endFrame(); }
            var preferences = hud.settings.values;
            // a world-active screen (the phone's live camera) keeps the mouse looking; its hands stay off the trigger
            // Director mode: right button held and you're looking about, let go and it's a pointer
            var studio = g.city.story.stage.studio(); boolean cut = studio != null && !hud.console.isOpen() && !preferences.pressed(in, Preferences.Action.CONSOLE); if (cut) { mouse(ui, in); studio.keys(in, dt, win.width, win.height); in.endFrame(); }
            boolean free = cursorFree || (studio != null ? hud.console.isOpen() || !studio.flying() : hud.captures() && !hud.worldActiveScreen());
            win.setCursorLocked(!free);
            if (!cut) mouse(ui, in);
            if (free) { mainArmed = false; offArmed = false; }
            else {
                if (preferences.pressed(in, Preferences.Action.ATTACK)) mainArmed = true;
                if (preferences.pressed(in, Preferences.Action.GUARD)) offArmed = true;
            }
            if (!preferences.down(in, Preferences.Action.ATTACK)) mainArmed = false;
            if (!preferences.down(in, Preferences.Action.GUARD)) offArmed = false;
            var it = g.controller.in;
            // typed text goes to the interface when its filter box has the focus; then the keys are not the body's
            StringBuilder typed = new StringBuilder();
            for (char ch : in.typed) typed.append(ch);
            // the developer console: ` opens and closes it; open, it has the whole keyboard
            if (preferences.pressed(in, Preferences.Action.CONSOLE)) hud.console.toggle();
            else if (hud.console.isOpen()) hud.console.input(typed.toString(), preferences.pressed(in, Preferences.Action.CONFIRM) || in.keyPressed(GLFW_KEY_KP_ENTER), preferences.pressed(in, Preferences.Action.BACKSPACE),
                    preferences.pressed(in, Preferences.Action.NAV_UP), preferences.pressed(in, Preferences.Action.NAV_DOWN), preferences.pressed(in, Preferences.Action.COMPLETE), preferences.pressed(in, Preferences.Action.INSPECT_PREVIOUS) ? 1 : preferences.pressed(in, Preferences.Action.INSPECT_NEXT) ? -1 : 0);
            if (hud.console.isOpen()) typed.setLength(0);
            hud.input(typed.toString(), !hud.console.isOpen() && preferences.pressed(in, Preferences.Action.BACKSPACE), !hud.console.isOpen() && preferences.pressed(in, Preferences.Action.ROTATE));
            hud.shift = in.keyDown(GLFW_KEY_LEFT_SHIFT) || in.keyDown(GLFW_KEY_RIGHT_SHIFT) || (in.clickMods & GLFW_MOD_SHIFT) != 0;
            boolean typing = hud.typing() || studio != null;
            boolean rebinding = hud.settings.capturingKey();
            // hands in your pockets: the keys are the case's, not your feet's
            if (hud.scene == Hud.Scene.INVENTORY) { if (!typing && !rebinding) hud.kit.keys(preferences, in); typing = true; }
            hud.settings.keyInput(in);
            if (rebinding) { ui.click = ui.rclick = false; if (!hud.settings.capturingKey()) ui.cue("menu_select"); }
            // the console's binds: a bound key pressed in play runs its command
            if (!typing && !hud.console.binds().isEmpty()) for (var b : hud.console.binds().keySet().toArray(new String[0])) { int key = keyCode(b); if (key >= 0 && in.keyPressed(key)) hud.console.key(b); }
            // the keyboard: movement always; the hands only while the mouse looks
            it.forward = typing ? 0 : (preferences.down(in, Preferences.Action.FORWARD) ? 1 : 0) - (preferences.down(in, Preferences.Action.BACK) ? 1 : 0);
            it.strafe = typing ? 0 : (preferences.down(in, Preferences.Action.RIGHT) ? 1 : 0) - (preferences.down(in, Preferences.Action.LEFT) ? 1 : 0);
            it.sprint = !typing && preferences.down(in, Preferences.Action.SPRINT);
            // The quick turn is its own remappable chord (Alt+S by default).
            boolean turnBack = !typing && preferences.pressed(in, Preferences.Action.QUICK_TURN);
            if (!typing && preferences.pressed(in, Preferences.Action.CROUCH)) crouchToggle = !crouchToggle;
            if (!typing && preferences.pressed(in, Preferences.Action.SPRINT)) sprintToggle = !sprintToggle;
            it.sneak = !typing && !turnBack && (preferences.toggleCrouch ? crouchToggle : preferences.down(in, Preferences.Action.CROUCH));
            if (preferences.toggleSprint) it.sprint = !typing && sprintToggle;
            it.jogToggle = !typing && preferences.pressed(in, Preferences.Action.JOG);
            // the holster key (X): a gun in hand goes to the holster and leaves bare fists; a melee weapon is put away or drawn
            if (!typing && preferences.pressed(in, Preferences.Action.SHEATHE)) it.sheathe = true;
            it.jump = !typing && preferences.pressed(in, Preferences.Action.JUMP);
            it.jumpHeld = !typing && preferences.down(in, Preferences.Action.JUMP);
            it.turnBack = turnBack;
            if (!typing && preferences.pressed(in, Preferences.Action.RELOAD)) { if (hud.radial.open) hud.radial.fit("suppressor"); else g.city.firearms.reloadRequest(g.player); }
            if (!typing && preferences.pressed(in, Preferences.Action.WEAPON_LIGHT)) { if (hud.radial.open) hud.radial.fit("flashlight"); else g.city.loadout.lamp(); }
            if (!typing && preferences.pressed(in, Preferences.Action.SIGHT_VIEW)) g.controller.sightView();
            if (coverTap.poll(preferences, in, dt, typing || rebinding || hud.modal()))
                g.city.cover.toggle(g.player);
            if (!typing && preferences.pressed(in, Preferences.Action.FOCUS)) g.city.focus.toggle();
            it.toggleCamera = preferences.pressed(in, Preferences.Action.CAMERA);
            it.mainDown = !free && mainArmed && hud.win != Hud.Win.SCREEN;
            it.offDown = !free && offArmed && hud.win != Hud.Win.SCREEN;
            // one press up, one press down. A menu puts it down for him, Hoodie, or he comes out the phone pointin' at somebody
            if (free || hud.win == Hud.Win.SCREEN || !g.player.alive) aimToggle = false; else if (!typing && preferences.pressed(in, Preferences.Action.GUARD)) aimToggle = !aimToggle;
            if (preferences.toggleAim) it.offDown = aimToggle;
            {
                // aim with nothing drawn = target someone. attack while locked = opener, nothing else
                var k = g.city.klasp;
                k.aimHeld = it.offDown;
                k.interactHeld = !typing && !hud.captures() && preferences.down(in,Preferences.Action.INTERACT);
                if (it.mainDown && !mainWasDown && k.targeting && k.locked != null) k.attackPress();
                mainWasDown = it.mainDown;
                if (k.swallowAttack) { if (!it.mainDown) k.swallowAttack = false; else it.mainDown = false; }
                if (k.targeting) it.offDown = false;   // targeting is not a guard
            }
            float sens = 0.0025f * Math.max(0.05f, hud.console.f("sensitivity"));
            if (!free) { it.lookYaw = -(float) in.dx * sens; it.lookPitch = (preferences.invertY ? 1 : -1) * (float) in.dy * sens; }
            if (!free && !hud.radial.open && in.scroll != 0) g.player.camDist = Math.max(1.6f, Math.min(8, g.player.camDist - (float) in.scroll * 0.4f));
            for (int k = 0; k < 5 && !typing; k++) if ((hud.dialog != null || hud.menuOpen() ? preferences.pressed(in, Preferences.Action.values()[Preferences.Action.CHOICE_1.ordinal() + k]) : preferences.pressed(in, Preferences.Action.values()[Preferences.Action.HOTBAR_1.ordinal() + k]))) {
                if (hud.dialog != null || hud.menuOpen()) hud.choose(k + (hud.dialog != null && !hud.dialog.pauseMenu ? hud.dialog.choiceOffset : 0));
                else hud.hotkey(k);
            }
            if (hud.dialog != null && hud.dialog.pauseMenu) {
                Dialog d = hud.dialog;
                if (preferences.pressed(in, Preferences.Action.NAV_UP) || preferences.pressed(in, Preferences.Action.NAV_DOWN)) ui.cue("UI_hover");
                if (preferences.pressed(in, Preferences.Action.NAV_UP)) d.focusedChoice = (d.focusedChoice + d.choices.size() - 1) % d.choices.size();
                if (preferences.pressed(in, Preferences.Action.NAV_DOWN)) d.focusedChoice = (d.focusedChoice + 1) % d.choices.size();
                if (preferences.pressed(in, Preferences.Action.CONFIRM) || in.keyPressed(GLFW_KEY_KP_ENTER)) hud.choose(d.focusedChoice);
            }
            hud.showHud = !typing && preferences.down(in, Preferences.Action.SHOW_HUD); rpg.ui.Cue.contrast = preferences.highContrast;
            // the attaché inventory (TAB), the map and the phone
            if (!typing && !(hud.dialog != null && hud.dialog.pauseMenu)) {
                if (preferences.pressed(in, Preferences.Action.INVENTORY)) hud.toggle(Hud.Scene.INVENTORY);
                if (preferences.pressed(in, Preferences.Action.MAP)) hud.toggle(Hud.Scene.MAP);
                // the phone (Up Arrow): opens it; once open, the arrows, Enter and Backspace drive it (Back pops a view, then closes)
                if (hud.win == Hud.Win.SCREEN && hud.screen != null) {
                    int dx = (preferences.pressed(in, Preferences.Action.NAV_RIGHT) ? 1 : 0) - (preferences.pressed(in, Preferences.Action.NAV_LEFT) ? 1 : 0);
                    int dy = (preferences.pressed(in, Preferences.Action.NAV_DOWN) ? 1 : 0) - (preferences.pressed(in, Preferences.Action.NAV_UP) ? 1 : 0);
                    boolean ok = preferences.pressed(in, Preferences.Action.CONFIRM) || in.keyPressed(GLFW_KEY_KP_ENTER), back = preferences.pressed(in, Preferences.Action.BACKSPACE);
                    if ((dx != 0 || dy != 0 || ok || back) && hud.screen.nav(dx, dy, ok, back)) ui.cue(ok ? "menu_select" : back ? "back" : "list_hover");
                } else if (preferences.pressed(in, Preferences.Action.PHONE)) { if (hud.dialog != null) hud.closeDialog(); else g.city.services.phone(); }
            }
            // the interact key with a container or the inventory open closes it (and does nothing else that press)
            boolean closes = !typing && preferences.pressed(in, Preferences.Action.INTERACT) && hud.dialog == null && hud.scene == Hud.Scene.INVENTORY;
            if (closes) hud.closeAll();
            else if (!typing && !hud.captures()) {
                {
                    // KLASP's semantic slots: F positive / direct, E negative, G special - one action per input edge
                    var k = g.city.klasp;
                    // in a fight E/R/G are heavy/guard/grapple, not KLASP. in a hold Ctrl and F too
                    var mel = g.city.melee;
                    boolean fight = mel.handles(g.player) && (mel.inFight(g.player) || !g.player.sheathed && k.locked == null) && !k.qte.active();
                    if (fight) {
                        if (preferences.pressed(in, Preferences.Action.FIGHT_HEAVY)) it.heavy = true;
                        if (preferences.pressed(in, Preferences.Action.FIGHT_GUARD)) it.guardPress = true;
                        if (preferences.pressed(in, Preferences.Action.FIGHT_GRAPPLE)) it.grapple = true;
                        if (mel.fightKeys(g.player) && preferences.pressed(in, Preferences.Action.FIGHT_POSITION)) it.position = true;
                        if (mel.grapple.held(g.player) && preferences.pressed(in, Preferences.Action.FIGHT_STRUGGLE)) mel.breakFreeKey(g.player);
                    }
                    it.guardHeld = fight && preferences.down(in, Preferences.Action.FIGHT_GUARD);
                    if (mel.fightKeys(g.player)) it.sneak = false;   // Ctrl = change position in a hold
                    if (!fight) {
                        if (preferences.pressed(in, Preferences.Action.INTERACT)) k.press(dark.klasp.Klasp.Slot.POSITIVE);
                        else if (preferences.pressed(in, Preferences.Action.NEGATIVE)) k.press(dark.klasp.Klasp.Slot.NEGATIVE);
                        else if (preferences.pressed(in, Preferences.Action.SPECIAL) && !hud.radial.open) k.press(dark.klasp.Klasp.Slot.SPECIAL);
                    }
                }
            }
            if (!typing && preferences.pressed(in, Preferences.Action.AI_INSPECTOR)) hud.aiInspector = !hud.aiInspector;
            if (!typing && preferences.pressed(in, Preferences.Action.STATE_INSPECTOR)) hud.stateInspector = !hud.stateInspector;
            if (!typing && preferences.pressed(in, Preferences.Action.TELEMETRY)) hud.telemetry = !hud.telemetry;
            if (!typing && preferences.pressed(in, Preferences.Action.INSPECT_PREVIOUS)) hud.nextInspected(-1);
            if (!typing && preferences.pressed(in, Preferences.Action.INSPECT_NEXT)) hud.nextInspected(1);
            // the weapon selector: Q held opens it in play (the world slows); what it points at is drawn on release
            if (!typing && preferences.pressed(in, Preferences.Action.WEAPON_WHEEL)) tabAt = g.time;
            if (tabAt >= 0 && preferences.down(in, Preferences.Action.WEAPON_WHEEL) && g.time - tabAt > 0.12 && hud.scene == Hud.Scene.WORLD && !hud.captures() && g.player.alive) hud.radial.openInPlay();
            if (tabAt >= 0 && !preferences.down(in, Preferences.Action.WEAPON_WHEEL)) {
                if (hud.radial.open) hud.radial.release();
                tabAt = -1;
            }
            if (hud.radial.open) {
                // the wheel holds the body still: no steps, no look, no hands
                hud.radial.pointer((float) in.dx, (float) in.dy);
                hud.radial.scroll(in.scroll);
                // the Drop key in the selector drops the gun under the pointer, and nothing else that press
                if (!typing && preferences.pressed(in, Preferences.Action.DROP)) hud.radial.drop();
                it.forward = 0; it.strafe = 0; it.lookYaw = 0; it.lookPitch = 0; it.sprint = false; it.jump = false; it.jumpHeld = false;
                it.mainDown = false; it.offDown = false; it.interact = false; it.turnBack = false;
            }
            if (!typing && !hud.captures() && preferences.pressed(in, Preferences.Action.SAVE) && new SaveSystem(g).manual(g.savePath())) g.chat.add("Game saved.", Chat.Kind.DEBUG);
            if (!typing && !hud.captures() && preferences.pressed(in, Preferences.Action.LOAD) && new SaveSystem(g).load(g.savePath())) g.chat.add("Game loaded.", Chat.Kind.DEBUG);
            if (!typing && preferences.pressed(in, Preferences.Action.SCREENSHOT)) shot(gfx, win.width, win.height, new File("shots", "shot-" + System.currentTimeMillis() + ".png"));
            // Alt+Enter: the whole monitor, borderless, at its refresh rate (or back to the window)
            if (!typing && preferences.pressed(in, Preferences.Action.FULLSCREEN)) { win.setFullscreen(!win.fullscreen); hud.settings.values.fullscreen = win.fullscreen; }
            // the death's presentation runs on the wall clock: the world is held still through its freeze and splash
            if (!hud.paused()) g.death.present(dt);
            if (!rebinding && preferences.pressed(in, Preferences.Action.MENU)) { if (hud.escape()) ui.cue("back"); else { hud.dialog(menu(win, g)); hud.sound("pausemenu_open", 0.6f); } }
            if (hud.screenshotRequested) { hud.screenshotRequested = false; shotNext = true; }
            // any menu pauses the whole game: no module runs, no simulated time passes, the world's sounds hold where
            // they are; only the interface and its sounds go on
            boolean paused = hud.paused();
            if (paused != wasPaused) {
                if (paused) g.controller.cancelHandInput();
                game.commands().audioPause(paused ? 1 << astratto.bridge.AstrattoNative.BUS_SFX | 1 << astratto.bridge.AstrattoNative.BUS_VOICE | 1 << astratto.bridge.AstrattoNative.BUS_AMBIENCE : 0);
                wasPaused = paused;
            }
            // host_timescale: the world's clock runs faster or slower; the interface keeps the wall clock
            float worldDt = Math.min(0.1f, dt * Math.max(0.05f, Math.min(10f, hud.console.f("timescale"))) * g.death.timeScale() * hud.worldPace());
            // (0.2.2, gamefixes: a crash punching a bandit, not reproducible here) a fault inside one frame is written to
            // saves/crash-*.txt with its stack and the frame goes on; only a fault that repeats every frame ends the game
            try {
                if (paused) { it.clearEdges(); if (!game.pump()) break; }
                else { g.city.focus.update(Math.min(0.1f, dt)); if (!game.tick(worldDt)) break; }
                drawGame(g, gfx, ui, hud, win.width, win.height, dt, free, paused);
                faultsInARow = 0;
            } catch (RuntimeException | StackOverflowError | LinkageError fault) {
                crashLog(fault, g);
                if (++faultsInARow > 30) throw fault;
                if (faultsInARow == 1) g.chat.add("Something went wrong (logged to saves/crash-*.txt).", Chat.Kind.WARN);
            }
            if (shotNext) { shotNext = false; shot(gfx, win.width, win.height, new File("shots", "shot-" + System.currentTimeMillis() + ".png")); }
            win.swap();
            // fps_max: the console's frame cap (0: none but the monitor's)
            float cap = hud.console.f("max_fps");
            if (cap >= 10) { long until = frameStart + (long) (1e9 / cap); while (System.nanoTime() < until) Thread.onSpinWait(); }
            in.endFrame();
        }
    }

    private static int faultsInARow;
    private static boolean mainWasDown;
    private static String lastFault = "";

    /** Writes a fault, with where the player stood and what they were doing, to saves/crash-<time>.txt (once per kind). */
    public static void crashLog(Throwable fault, Rpg g) {
        java.io.StringWriter w = new java.io.StringWriter();
        fault.printStackTrace(new java.io.PrintWriter(w));
        String trace = w.toString();
        System.err.println(trace);
        String key = trace.lines().limit(3).reduce("", String::concat);
        if (key.equals(lastFault)) return;
        lastFault = key;
        try {
            File dir = new File("saves"); dir.mkdirs();
            StringBuilder b = new StringBuilder(VERSION + "  " + java.time.LocalDateTime.now() + "%n".formatted());
            if (g != null && g.player != null) b.append(String.format("player at %.1f, %.1f, %.1f  hp %.1f  phase %s  jurisdiction %s%n", g.player.x, g.player.y, g.player.z, g.player.hp, g.player.cs.phase, rpg.world.Places.jurisdiction(g.player.x, g.player.z)));
            b.append(trace);
            b.append("%nLast actions (oldest first):%n".formatted()).append(Breadcrumbs.recent()).append("%n".formatted());
            java.nio.file.Files.writeString(new File(dir, "crash-" + System.currentTimeMillis() + ".txt").toPath(), b.toString());
        } catch (Exception ignored) { }
    }

    static Dialog menu(Window win, Rpg g) {
        Dialog d = new Dialog("Game paused", g.player.name)
                .choice("Resume", () -> { })
                .choice("Settings", () -> g.ui.settings.show())
                .choice("Director mode", () -> { String no = g.city.story.stage.openStudio(); if (no != null) g.chat.warn(no); })
                .choice("Save game", () -> { if (new SaveSystem(g).manual(g.savePath())) g.chat.add("Game saved.", Chat.Kind.DEBUG); })
                .choice("Load last save", () -> { if (new SaveSystem(g).load(g.savePath())) g.chat.add("Game loaded.", Chat.Kind.DEBUG); })
                .choice("Quit to title", () -> { if (g.sfx != null) g.sfx.menu("LogoutProfileButton", 0.6f); g.ui.toTitle(); })
                .choice("Quit game", () -> { if (g.sfx != null) g.sfx.menu("LogoutProfileButton", 0.6f); win.requestClose(); });
        d.pauseMenu = true;
        return d;
    }

    private static boolean shotNext;

    /** The game's version (the patch notes' number). */
    public static final String VERSION = "Alpha 0.0.2.5";
    /**
     * (0.4.1, gamefixes: the stutter on loading into the map) everything the first seconds in the world would otherwise do
     * a piece at a time, done before the first frame: the growth about the spawn, the routing graph about it, and the
     * chunks in view meshed and lit, so the player arrives into a world that is already all there.
     */
    public static void preloadAll(Rpg g, rpg.render.Gfx gfx) {
        long t0 = System.nanoTime(), t = t0;
        long[] part = new long[6];
        gfx.preloadWorld(g, g.player.x, g.player.z);
        part[0] = System.nanoTime() - t; t = System.nanoTime();
        pumpLoading(gfx, 0.64f);
        gfx.prewarmFurniture(g, () -> pumpLoading(gfx, .66f));
        part[1] = System.nanoTime() - t; t = System.nanoTime();
        pumpLoading(gfx, 0.68f);
        // one step of the world behind the loading screen: the first tick's own costs (the engine's first frame, every
        // creature's first plan, the residents beyond the fog going off-stage) are paid before anything is shown
        if (Rpg.PROF) { var top = new java.util.ArrayList<>(Rpg.SETUP_EDITS.entrySet()); top.sort((p, q) -> q.getValue() - p.getValue()); StringBuilder sb = new StringBuilder("[Load] blocks set at setup:"); for (int k = 0; k < Math.min(25, top.size()); k++) sb.append(" | ").append(top.get(k).getKey()).append(" x").append(top.get(k).getValue()); System.out.println(sb); }
        long[] profBefore = g.prof.clone();
        g.game.tick(1f / 60);
        part[4] = System.nanoTime() - t; t = System.nanoTime();
        pumpLoading(gfx, 0.7f);
        if (Rpg.PROF) { StringBuilder sb = new StringBuilder("[Load] first tick by system (ms):"); for (int k = 0; k < g.prof.length; k++) if (g.prof[k] - profBefore[k] > 50_000_000L) sb.append(String.format(" %s %.0f", Rpg.PROF_NAMES[k], (g.prof[k] - profBefore[k]) / 1e6)); System.out.println(sb); }
        gfx.preloadChunks(g, g.player.x, g.player.z, () -> pumpLoading(gfx, .75f));
        part[5] = System.nanoTime() - t;
        System.out.printf("[Load] the world about the spawn made ready in %.2fs (world %.2f, furniture %.2f, ways near %.2f, ways of the creatures %.2f, first tick %.2f, chunks %.2f)%n",
                (System.nanoTime() - t0) / 1e9, part[0] / 1e9, part[1] / 1e9, part[2] / 1e9, part[3] / 1e9, part[4] / 1e9, part[5] / 1e9);
    }

    /**
     * (0.4.2, gamefixes: the huge stutter on loading in) two whole game frames drawn behind the loading screen (never
     * shown: the buffers are not swapped) - the interface's first draw builds its map, its fonts' pages and its icons, a
     * second's work that was the first frame of play; it is paid here, before the player sees anything move.
     */
    public static void warmFrames(Rpg g, Gfx gfx, Ui2D ui, Hud hud, int w, int h) {
        long t0 = System.nanoTime();
        // (a second each: the interface's pieces fade in over their own time, and a piece not yet faded in is not drawn)
        for (int i = 0; i < 2; i++) { drawGame(g, gfx, ui, hud, Math.max(1, w), Math.max(1, h), 1f, false); pumpLoading(gfx, 0.82f + 0.02f * i); }
        // (0.4.3, gamefixes: the stutter on loading in) the world's own first moments run behind the loading screen too -
        // a few dozen ticks and frames, so every system's first-time work (the routes first asked, the code first run) is
        // done before the player is shown the world, not in their first second of play
        int warm = Tuning.i("load.warmTicks", 45);
        for (int i = 0; i < warm; i++) { g.game.tick(1 / 60f); if (i % 3 == 2) drawGame(g, gfx, ui, hud, Math.max(1, w), Math.max(1, h), 1 / 20f, false); pumpLoading(gfx, 0.86f + 0.13f * i / Math.max(1, warm)); }
        System.out.printf("[Load] the first frames drawn behind the loading screen in %.2fs%n", (System.nanoTime() - t0) / 1e9);
    }

    /** A GLFW key from the name a bind uses ("f5", "p", "kp_1", "space", "mouse4"...), or -1. */
    static int keyCode(String name) {
        String n = name.toUpperCase(java.util.Locale.ROOT);
        if (n.length() == 1) { char c = n.charAt(0); if (c >= 'A' && c <= 'Z' || c >= '0' && c <= '9') return c; }
        try { return org.lwjgl.glfw.GLFW.class.getField("GLFW_KEY_" + n).getInt(null); }
        catch (ReflectiveOperationException e) { return -1; }
    }

    static float frameDt(long last) { return Math.min(0.05f, Math.max(1e-4f, (System.nanoTime() - last) / 1e9f)); }

    static void mouse(Ui2D ui, Input in) {
        ui.consumed = ui.quiet = ui.device = false;
        ui.mx = (float) in.mouseX; ui.my = (float) in.mouseY;
        ui.click = in.mousePressed(GLFW_MOUSE_BUTTON_LEFT);
        ui.rclick = in.mousePressed(GLFW_MOUSE_BUTTON_RIGHT);
        ui.down = in.mouseDown(GLFW_MOUSE_BUTTON_LEFT);
        ui.released = in.mouseReleased(GLFW_MOUSE_BUTTON_LEFT);
        ui.scroll = in.scroll;
    }

    static void drawGame(Rpg g, Gfx gfx, Ui2D ui, Hud hud, int w, int h, float dt, boolean cursorFree) { drawGame(g, gfx, ui, hud, w, h, dt, cursorFree, false); }

    /** One drawn frame. Paused, the world is drawn exactly as it stands (no animation advances); the interface still moves. */
    static void drawGame(Rpg g, Gfx gfx, Ui2D ui, Hud hud, int w, int h, float dt, boolean cursorFree, boolean paused) {
        var c = g.controller;
        float shake = paused || hud.settings.values.reducedMotion ? 0 : g.fx.shake;
        float sx = shake > 0 ? (float) Math.sin(g.time * 60) * shake * 0.05f : 0, sy = shake > 0 ? (float) Math.cos(g.time * 47) * shake * 0.05f : 0;
        float worldDt = paused || g.death.frozen() ? 0 : dt * hud.worldPace();
        float own = gfx.fovDeg; if (g.city != null && g.city.story.stage.fov() > 0) gfx.fovDeg = g.city.story.stage.fov();
        try {
        if (g.reviewCam != null) {
            float[] r = g.reviewCam; float dx = r[3] - r[0], dy = r[4] - r[1], dz = r[5] - r[2], l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            gfx.camera(r[0], r[1], r[2], dx / l, dy / l, dz / l, w, h, worldDt);
        } else if (g.city != null && g.city.arrests.phase == dark.law.Arrests.Phase.CUFFING
                && !hud.settings.values.reducedMotion && g.player.alive) {
            // Track the officer and subject from the side during restraint, then cut to booking.
            var p = g.player;
            float u = Math.clamp((float) (g.time - g.city.arrests.phaseAt) / dark.law.Arrests.CUFF, 0, 1);
            u = u * u * (3 - 2 * u);
            float angle = p.yaw + 1.22f + .34f * u;
            float range = 3.7f - .68f * u;
            float dx = (float) Math.sin(angle) * range, dz = (float) Math.cos(angle) * range;
            float y = p.y + 1.05f, dy = .55f - .32f * u;
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (g.vox.clear(p.x, y, p.z, p.x + dx, y + dy, p.z + dz))
                gfx.camera(p.x + dx, y + dy, p.z + dz, -dx / len, -dy / len, -dz / len, w, h, worldDt);
            else gfx.camera(c.cx, c.cy, c.cz, c.fx, c.fy, c.fz, w, h, worldDt);
        } else gfx.camera(c.cx + sx, c.cy + sy, c.cz, c.fx, c.fy, c.fz, w, h, worldDt);
        long t0 = System.nanoTime();
        gfx.scene(g, worldDt, g.state.hourOfDay());
        if (g.death.active) gfx.cmd.grading(g.death.grade(), g.death.flash(), 0, 0, 0);
        else if (rpg.ui.HudFragments.arrestT() >= 0) {
            float t = rpg.ui.HudFragments.arrestT();
            gfx.cmd.grading(.55f * Math.clamp(t, 0, 1) * Math.clamp((4.6f - t) * 2, 0, 1), 0, 0, 0, 0);
        }
        else if (g.time - g.player.cs.lastHurt < 0.4) gfx.cmd.grading(0, (float) (0.4 - (g.time - g.player.cs.lastHurt)) * 2, 0, 0, 0);
        long t1 = System.nanoTime();
        ui.begin(gfx.cmd);
        // a phone capture takes the world alone: this frame draws no interface at all, and is read back once rendered
        var take = capture;
        if (take == null) hud.draw(ui, w, h, cursorFree, dt);
        ui.end();
        long t2 = System.nanoTime();
        if (gfx.frame(w, h) == null) System.err.println("frame refused: " + gfx.renderer().lastError());
        if (take != null) { capture = null; take.accept(frame(gfx, w, h)); }
        // (0.4.2, gamefixes: the stutter on loading in) the first frames of play, phase by phase, in the log
        lastScene = (t1 - t0) / 1e6f; lastUi = (t2 - t1) / 1e6f; lastRender = (System.nanoTime() - t2) / 1e6f;
        if (framesLogged < 3) { framesLogged++; System.out.printf("[Load] game frame %d: scene %.0f ms, interface %.0f ms, render %.0f ms%n", framesLogged, (t1 - t0) / 1e6, (t2 - t1) / 1e6, (System.nanoTime() - t2) / 1e6); }
        } finally { gfx.fovDeg = own; }
    }
    private static int framesLogged;
    /** (0.4.4) The last drawn frame's phases (ms): the scene built, the interface, the renderer's frame - for the stutter's report. */
    public static float lastScene, lastUi, lastRender;

    /** A phone camera's pending capture: the next frame is drawn without any interface and handed here. */
    public static java.util.function.Consumer<java.awt.image.BufferedImage> capture;
    /** The frame just rendered, as an image (rows from the top). */
    public static java.awt.image.BufferedImage frame(Gfx gfx, int w, int h) {
        ByteBuffer px = gfx.pixels(w, h);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = ((h - 1 - y) * w + x) * 4;
            img.setRGB(x, y, (px.get(i) & 255) << 16 | (px.get(i + 1) & 255) << 8 | (px.get(i + 2) & 255));
        }
        MemoryUtil.memFree(px);
        return img;
    }
    public static void shot(Gfx gfx, int w, int h, File out) {
        ByteBuffer px = gfx.pixels(w, h);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = ((h - 1 - y) * w + x) * 4;
            img.setRGB(x, y, (px.get(i) & 255) << 16 | (px.get(i + 1) & 255) << 8 | (px.get(i + 2) & 255));
        }
        MemoryUtil.memFree(px);
        try {
            if (out.getAbsoluteFile().getParentFile() != null) out.getAbsoluteFile().getParentFile().mkdirs();
            javax.imageio.ImageIO.write(img, "png", out);
            System.out.println("[shot] " + out.getAbsolutePath());
        } catch (java.io.IOException e) { System.err.println("could not save " + out + ": " + e); }
    }

    static Appearance defaultLook() { return Appearance.henric(); }
}
