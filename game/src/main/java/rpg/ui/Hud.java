package rpg.ui;

import astratto.bridge.NativeRenderer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.SaveSystem;
import rpg.interact.Interactable;
import rpg.interact.Option;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.objects.Container;
import rpg.objects.Fixtures;
import rpg.render.Gfx;
import rpg.ui.Fragment.Anchor;
import rpg.ui.Fragment.Placement;

/**
 * The interface (gamefixes, UI). Nothing here is a fixed screen: the HUD is a set of {@link Fragment}s that fade in only
 * while their game state is live, and a scene state machine (the world; the inventory, character, skills, journal,
 * fire scenes) decides which fragment groups are on screen. Groups are reusable (the equipment doll is in
 * the inventory and the character scenes; the vitals and the action bar ride along into every scene) and addons can
 * add fragments, move them, hide them and add groups to scenes ({@link Addons}).
 *
 * <p>The look is flat and low-contrast ({@link Style}); the minimap is anchored top right with the NPC colours the game
 * has always used, the action bar bottom centre.
 */
public final class Hud {
    public enum Scene { WORLD, INVENTORY, MAP }
    public enum Win { NONE, CONTAINER, CABINET, KIOSK, HOUSEHOLD, SCREEN }
    /** (DarkProject) The full-screen interface open (win SCREEN): a shop's screen, the wardrobe. */
    public Screen screen;
    /** The phone camera's zoom (1-4) while its viewfinder is up. */
    public float cameraZoom = 1;
    public void openScreen(Screen s) { rpg.Breadcrumbs.add("open screen " + s.getClass().getSimpleName()); if (screen != null && screen != s) screen.onClose(); screen = s; win = Win.SCREEN; menu = null; dialog = null; if (scene != Scene.WORLD) go(Scene.WORLD); sound("MenuScreenOpen", 0.5f); }
    /** The two full-screen views besides the world: the attaché inventory and the map. */
    public static final int TAB_INV = 3, TAB_MAP = 6;
    /** The scene frame's size (panel scenes draw inside it). */
    static final float FW = 920, FH = 540, FRAME_Y = -10;

    final Rpg g;
    final Gfx gfx;
    final NativeRenderer r;
    public Scene scene = Scene.WORLD;
    public Win win = Win.NONE;
    public Container container;
    /** (0.5.2) The house whose household window is open. */
    public String household;
    public Dialog dialog;
    private Dialog pauseBeforeSettings;
    private void returnFromSettings() {
        if (!settings.open && pauseBeforeSettings != null) {
            if (dialog == null && scene == Scene.WORLD && win == Win.NONE) dialog = pauseBeforeSettings;
            pauseBeforeSettings = null;
        }
    }
    /** (0.3.7) A lock being picked: its window over the world (the world goes on round it). */
    public rpg.interact.Lockpicking.Attempt picking;
    public final SettingsPanel settings;
    Menu menu;
    public boolean aiInspector, stateInspector, telemetry;
    /** The Show HUD key is held: the whole status stack shows, with its labels. */
    public boolean showHud;
    int inspectIndex;
    public float[] flag;
    public int w, h;
    public double now;
    double last;
    float dt;
    /** Typed text, backspace and the rotate key this frame (from the window). */
    String typed = "";
    boolean backspace, rotate;
    public boolean shift;

    public final UiEvents events;
    final Map<String, Fragment> fragments = new LinkedHashMap<>();
    final Map<String, List<Slot>> groups = new LinkedHashMap<>();
    final Map<Scene, List<String>> scenes = new EnumMap<>(Scene.class);
    final InventoryPanel inventory;
    /** The radial wheel (TAB held in play; docked by the inventory to assign it). */
    public final RadialWheel radial;
    final ItemIcons icons;
    final Addons addons;
    private String tip;
    Ui2D ui;
    /** Where things were last drawn (grid origins, equipment slots, bar slots): for tests and addons. */
    final Map<Object, float[]> spots = new java.util.IdentityHashMap<>();
    final Map<String, float[]> named = new java.util.HashMap<>();

    record Slot(String fragment, Placement at) {}
    record MenuItem(String label, boolean enabled, String reason, Runnable action) {}
    static final class Menu { float x, y; String title; final List<MenuItem> items = new ArrayList<>(); }

    public Hud(Rpg g, Gfx gfx) {
        this.g = g; this.gfx = gfx; this.r = gfx.renderer();
        this.dev = new DevDisplay(g, this);
        events = new UiEvents(g);
        icons = new ItemIcons(r);
        inventory = new InventoryPanel(this);
        radial = new RadialWheel(this);
        HudFragments.register(this);
        Panels.register(this);
        Windows.register(this);
        layout();
        dark.ui.CityHud.register(this, g);
        events.listen((type, detail) -> { for (Fragment f : fragments.values()) if (f.wakeOn.contains(type)) f.woken(now); });
        events.listen((type, detail) -> sounds(type, detail));
        addons = new Addons(this);
        addons.loadAll(java.nio.file.Path.of("addons"));
        console = new Console(g, this);
        console.autoexec();
        settings = new SettingsPanel(this);
    }

    // ------------------------------------------------------------------ registry and layout
    public <T extends Fragment> T add(T f) { f.bind(this); fragments.put(f.id, f); return f; }
    /** (DarkProject) A fragment another game layer adds (dark.ui.CityHud), into a group at a placement. */
    public <T extends Fragment> T addFragment(T f, String group, Fragment.Placement at) { add(f); group(group, f.id, at); return f; }
    /** (DarkProject) Moves a fragment within whichever group holds it. */
    public void place(String fragment, Fragment.Placement at) {
        for (var e : groups.entrySet()) { var l = e.getValue(); for (int i = 0; i < l.size(); i++) if (l.get(i).fragment().equals(fragment)) l.set(i, new Slot(fragment, at)); }
    }
    public Gfx gfx() { return gfx; }
    /** (DarkProject) A fragment kept off the screen for good (an inherited panel DevCity has no use for). */
    public void hide(String fragment) { Fragment f = fragments.get(fragment); if (f != null) f.forced = false; }
    public Fragment fragment(String id) { return fragments.get(id); }
    /** (0.4.8, reviews and tests) the journal's chosen quest, its settings sheet, the world map's view. */

    void group(String id, Object... fragmentsAndPlacements) {
        List<Slot> l = groups.computeIfAbsent(id, k -> new ArrayList<>());
        for (int i = 0; i < fragmentsAndPlacements.length; i += 2) l.add(new Slot((String) fragmentsAndPlacements[i], (Placement) fragmentsAndPlacements[i + 1]));
    }

    /** A placement inside the scene frame: (fx, fy) from the frame's top-left corner. */
    Placement inFrame(String fragment, float fx, float fy) {
        Fragment f = fragments.get(fragment);
        return Placement.at(Anchor.CENTER, frameShift() - frameWidth() / 2 + fx + f.width() / 2, FRAME_Y - frameHeight() / 2 + fy + f.height() / 2);
    }

    private void layout() {
        group("world", "overlays", Placement.at(Anchor.SCREEN, 0, 0), "prompt", Placement.at(Anchor.SCREEN, 0, 0), "death", Placement.at(Anchor.SCREEN, 0, 0));
        group("vitals", "party", Placement.at(Anchor.TOP_LEFT, 16, 142), "sneak", Placement.at(Anchor.BOTTOM, 0, 90), "actionbar", Placement.at(Anchor.BOTTOM, 0, 10));
        group("hud", "target", Placement.at(Anchor.TOP, 0, 16), "work", Placement.at(Anchor.CENTER, 0, 92));
        group("frame", "frame", Placement.at(Anchor.CENTER, 0, FRAME_Y));
        // what is not the player's own (a container, a body, a shop) stands apart, left of the frame (Windows.detach)
        float apart = -FW / 2 - 16 - 150;
        group("inventory", "grids", inFrame("grids", 20, 64), "resident", inFrame("resident", 410, 64),
                "container", Placement.at(Anchor.CENTER, apart, FRAME_Y), "shop", Placement.at(Anchor.CENTER, apart, FRAME_Y));
        group("map");
        group("window", "cabinet", Placement.at(Anchor.CENTER, -120, -40), "kiosk", Placement.at(Anchor.CENTER, -120, -40), "household", Placement.at(Anchor.CENTER, 0, -10));
        group("talk", "dialogue", Placement.at(Anchor.BOTTOM_LEFT, 8, 66), "pause", Placement.at(Anchor.TOP_LEFT, 0, 0), "offer", Placement.at(Anchor.CENTER, 0, 150));
        group("inspect", "ai", Placement.at(Anchor.TOP_LEFT, 8, 60), "state", Placement.at(Anchor.LEFT, 8, 40), "telemetry", Placement.at(Anchor.BOTTOM_LEFT, 8, 180));
        group("addons");
        group("top", "menu", Placement.at(Anchor.SCREEN, 0, 0), "radial", Placement.at(Anchor.CENTER, 0, 0));
        scenes.put(Scene.WORLD, new ArrayList<>(List.of("world", "hud", "vitals", "window", "talk", "inspect", "addons", "top")));
        for (Scene s : new Scene[]{Scene.INVENTORY, Scene.MAP}) {
            String content = s.name().toLowerCase();
            scenes.put(s, new ArrayList<>(List.of("world", "vitals", "frame", content, "talk", "inspect", "addons", "top")));
        }
    }

    // ------------------------------------------------------------------ the API the game calls
    public void openContainer(Container c) { container = c; win = Win.CONTAINER; menu = null; go(Scene.INVENTORY); }
    public void openCabinet(Fixtures.Cabinet c) { win = Win.CABINET; menu = null; go(Scene.WORLD); }
    public void openKiosk() { win = Win.KIOSK; menu = null; go(Scene.WORLD); }
    /** (0.5.2) The household window of a house the player owns: its coffer, its staff and the places still open. */
    public void openHousehold(String estate) { household = estate; win = Win.HOUSEHOLD; menu = null; go(Scene.WORLD); sound("MenuScreenOpen", 0.4f); }
    public void openTab(int t) { go(t == TAB_MAP ? Scene.MAP : Scene.INVENTORY); }
    /** (0.3.0) Whether a conversation with this NPC is open now (the face shows what they make of the player). */
    public boolean dialogWith(long npc) { Dialog d = open(); return d != null && d.npc == npc; }

    public void dialog(Dialog d) {
        // (0.4.9, gamefixes: some speakers - an encounter's Merrit, a manager's answers - showed no face) a box put up
        // without its speaker's id finds them: the one of that name close by
        if (d != null && d.npc == 0 && !d.pauseMenu && d.speaker != null) {
            String name = d.speaker.contains(" - ") ? d.speaker.substring(0, d.speaker.indexOf(" - ")) : d.speaker;
            rpg.ai.Npc best = null;
            for (rpg.ai.Npc n : g.npcs) if (n.alive && n.loaded && n.name.equals(name) && n.distTo(g.player) < 12 && (best == null || n.distTo(g.player) < best.distTo(g.player))) best = n;
            if (best != null) d.npc = best.id;
        }
        // a resident's conversation is spoken in the world and answered on the prompt keys, never a box over the game
        if (d != null && g.city != null && g.city.klasp.social.converse(d)) return;
        dialog = d; menu = null;
    }
    private float transition = -1;
    private Runnable atBlack;
    /**
     * The arrival into the world at log-in: its recording (Asset Queue: initial_login) and the world brought up out of black
     * with it. Measured, the sound builds from nothing to its peak at 1.75 s and dies away over the next four, so the black
     * lifts from 0.15 s to 1.9 s (the world fully there as the sound crests) and the interface follows it in to 2.6 s.
     */
    /** When the pause menu last began to close: the rest of the interface waits for the panel to go before it returns. */
    double pauseShutAt = -99;
    public float unpaused() { float t = (float) (now - pauseShutAt); float k = Math.max(0, Math.min(1, (t - 0.55f) / 0.35f)); return k * k * (3 - 2 * k); }
    public void arrive() { arriveAt = now; sound("initial_login", 0.8f); }
    /** When the arrival began (the interface clock), and how far it has come: 0 black, 1 in the world. */
    private double arriveAt = -99;
    public static final float ARRIVE_BLACK0 = 0.15f, ARRIVE_BLACK1 = 1.9f, ARRIVE_HUD1 = 2.6f;
    public float arrival() { float t = (float) (now - arriveAt); float k = Math.max(0, Math.min(1, (t - ARRIVE_BLACK0) / (ARRIVE_BLACK1 - ARRIVE_BLACK0))); return k * k * (3 - 2 * k); }
    public float arrivalHud() { float t = (float) (now - arriveAt); float k = Math.max(0, Math.min(1, (t - ARRIVE_BLACK1 * 0.7f) / (ARRIVE_HUD1 - ARRIVE_BLACK1 * 0.7f))); return k * k * (3 - 2 * k); }
    public void fadeThen(Runnable action) { if (transition >= 0) return; transition = 0; atBlack = action; closeAll(); }
    public void close() { icons.close(); }
    public void closeDialog() { dialog = null; if (g.city != null) g.city.klasp.social.hangUp(); }
    public boolean dialogIs(Dialog d) { return d != null && open() == d; }
    /** Whatever conversation is up: a box (menus, boards) or a resident talking on the prompt keys. */
    public Dialog open() { return dialog != null ? dialog : g.city != null ? g.city.klasp.social.conversation() : null; }
    public void continueDialog() {
        long speaker = dialog == null ? 0 : dialog.npc;
        dialog = g.actor(speaker) instanceof rpg.ai.Npc n && n.alive ? g.dialogue.talk(n) : null;
    }
    public void closeAll() {
        dismissDialog();
        if (screen != null) {
            Screen old = screen;
            screen = null;
            old.onClose();
        }
        win = Win.NONE;
        menu = null;
        if (scene != Scene.WORLD) go(Scene.WORLD);
    }
    /** The open box closed without a reply: whatever that means to its speaker (a fine put off) is done. */
    private void dismissDialog() { Dialog d = dialog; dialog = null; if (d != null && d.dismissed != null) d.dismissed.run(); }
    /** Whether the interface needs the mouse (a scene, a window, a dialogue or a menu is open). */
    public void received(rpg.item.ItemDef item) { inventory.received(item); events.emit("inventory", "received " + item.id); }

    /** Opens the lock's window on an attempt. */
    /** The lock window's centre on screen (the pick's angle is read round it). */
    public float[] lockCentre() { return LockpickWindow.centre(w, h); }
    public void openLockpick(rpg.interact.Lockpicking.Attempt t) { picking = t; menu = null; pickMsg = null; pickOpenT = pickWarm = pickPulse = pickTurn = pickShake = 0; sound("UIbutton2", 0.4f); }
    String pickMsg; float pickMsgT, pickShake, pickOpenT, pickWarm, pickPulse, pickTurn;
    public boolean captures() { return picking != null || transition >= 0 || settings.open || g.death.active || console.isOpen() || scene != Scene.WORLD || win != Win.NONE || dialog != null || menu != null || inventory.dragging(); }
    /**
     * Whether the world stands still (modal menus pause the simulation): the attaché inventory, the map, a
     * window, a dialogue or the pause menu, the hold-E menu. Only the interface carries on.
     */
    /**
     * Whether the world is held still. A conversation with a resident is not a pause (ordinary speech and NPC-initiated
     * exchanges never pause the world - gamefixes: everyone froze while an officer questioned the player and resumed at
     * once when the box closed); the game menu and boxes with nobody speaking still are.
     */
    public boolean paused() { return transition >= 0 || settings.open || console.isOpen() || scene != Scene.WORLD || win != Win.NONE && !worldActiveScreen() || dialog != null && (dialog.npc == 0 || dialog.pauseMenu) || menu != null; }
    /** A screen open over a world that runs on (the live camera, a connected call). */
    public boolean worldActiveScreen() { return win == Win.SCREEN && screen != null && screen.worldActive(); }
    /** Whether typed keys belong to the interface (the inventory's filter box has the focus). */
    public boolean typing() { return settings.open || console.isOpen() || scene == Scene.INVENTORY && inventory.filterFocus; }

    /** The scene state machine: a scene swaps fragment groups in and out (each fades on its own). */
    public void go(Scene s) {
        if (inventoryOnly() && s != Scene.INVENTORY && s != Scene.WORLD) return;
        if (s == scene) return;
        Scene from = scene;
        scene = s;
        menu = null;
        if (s != Scene.INVENTORY && win == Win.CONTAINER) win = Win.NONE;
        inventory.cancelDrag();
        if (s == Scene.MAP && g.sfx != null && g.sfx.has("ui.open_map")) sound("open_map", 0.55f);
        else if (s != Scene.WORLD) sound(from == Scene.WORLD ? "MenuScreenOpen" : "GUI_SWITCH_TAB", 0.5f);
        else sound("UI_windowclose", 0.5f);
        events.emit("scene", s.name());
    }
    /** A scene key: opens it, or closes it when it is already open. */
    public void toggle(Scene s) {
        go(scene == s ? Scene.WORLD : s);
    }
    public float frameWidth() { return vaultOpen() ? VAULT_SIDE : inventoryOnly() ? 412 : scene == Scene.MAP ? mapFrameW() : FW; }
    /** (0.4.8, gamefixes: the world map larger) the map's frame takes the screen, less a margin; every other scene's is the standard frame. */
    public float frameHeight() { return scene == Scene.MAP ? mapFrameH() : FH; }
    float mapFrameW() { return Math.max(FW, Math.min(w - 64, 1600)); }
    float mapFrameH() { return Math.max(FH, Math.min(h - 150, 900)); }
    public boolean inventoryOnly() { return win == Win.CONTAINER && container != null; }
    /**
     * At the bank (gamefixes: the bank's window should be easier, the vault taking centre stage): the vault is the big
     * window in the middle, and the inventory steps aside to its right, just the grids to drag from.
     */
    public boolean vaultOpen() { return inventoryOnly() && container.kind.equals("vault"); }
    static final float VAULT_W = 620, VAULT_SIDE = 400, VAULT_GAP = 14;
    /** How far right of the screen's middle the frame stands (at the bank, beside the vault). */
    float frameShift() { return vaultOpen() ? (VAULT_W + VAULT_GAP) / 2f : 0; }

    public boolean escape() {
        if (transition >= 0) return true;
        if (settings.escape()) { returnFromSettings(); return true; }
        if (console.isOpen()) { console.close(); return true; }
        if (inventory.dragging()) { inventory.cancelDrag(); return true; }
        if (menu != null) { menu = null; return true; }
        if (dialog != null) { dismissDialog(); return true; }
        if (picking != null) { deviceSound("UI_windowclose", 0.5f); g.lockpicking.abandon(picking); picking = null; return true; }
        if (win == Win.SCREEN && screen != null && screen.escape()) return true;
        if (win != Win.NONE && scene == Scene.WORLD) { sound("UI_windowclose", 0.5f); if (screen != null) screen.onClose(); win = Win.NONE; screen = null; return true; }
        if (scene != Scene.WORLD) { go(Scene.WORLD); return true; }
        return false;
    }

    /** A numbered choice on whatever is open (dialogue options, menu items) from the keyboard. */
    public void choose(int n) {
        if (dialog == null && g.city != null && g.city.klasp.social.conversation() != null) { g.city.klasp.social.choose(n); return; }
        if (dialog != null && n < dialog.choices.size()) { Dialog d = dialog;
            if (!d.stands(g) && g.actor(d.npc) instanceof rpg.ai.Npc speaker) {
                dialog = speaker.canTalk(g) && speaker.distTo(g.player)<=6 && g.vox.sight(g.player.x,g.player.eyeY(),g.player.z,speaker.x,speaker.eyeY(),speaker.z) ? g.dialogue.talk(speaker) : null; return;
            }
            dialog = null; sound("UI_select", 0.4f); d.choices.get(n).action().run();
            if (d.pauseMenu && settings.open) { d.focusedChoice = n; pauseBeforeSettings = d; }
            if (dialog != null && dialog.npc == 0 && !dialog.pauseMenu && d.npc != 0) dialog.npc = d.npc;
            if(dialog==null && !d.event && !d.choices.get(n).closes() && !d.pauseMenu && d.npc!=0 && win==Win.NONE && scene==Scene.WORLD && !g.law.inCustody(g.player)
                    && g.actor(d.npc) instanceof rpg.ai.Npc speaker && speaker.alive && speaker.loaded && speaker.distTo(g.player)<4)dialog=g.dialogue.talk(speaker);
            return; }
        if (menu != null && n < menu.items.size()) { MenuItem it = menu.items.get(n); menu = null; if (it.enabled()) { sound("UI_select", 0.4f); it.action().run(); } else sound("menu_error", .4f); if (!it.enabled() && it.reason() != null) g.chat.warn(it.reason()); }
    }

    public boolean menuOpen() { return menu != null; }

    /** The number keys in the world: the hotbar's slots (in the city five, never a firearm: guns use the selector). */
    public void hotkey(int k) { g.city.hotbar.use(k); }

    /**
     * The world's pace: the held weapon selector slows the simulation to 0.2; Focus slows it while active. The
     * two never stack - the selector suspends Focus while it is open.
     */
    public boolean radialOpen() { return radial.open; }
    /** The look a container window takes (for checks). */
    public static String lookOf(rpg.objects.Container c) { return Windows.Look.of(c).name(); }
    /**
     * Whether a modal view owns the interface - the inventory or a container being looted, a window (the phone,
     * a store, a locker), a dialogue, a menu, the weapon selector: world prompts are suspended under it.
     */
    public boolean modal() { return scene != Scene.WORLD || win != Win.NONE || dialog != null || menu != null || radial.open || settings.open || console.isOpen() || picking != null; }
    public float worldPace() {
        if (radial.open) return 0.2f;
        return g.city.focus.scale();
    }

    /** Uses an item of a kind the player carries by its first action (eat, wield, light...): the action bar's and the wheel's way. */
    void useItem(rpg.item.ItemDef def) {
        for (var worn : g.player.eq.stacks()) if (worn.def == def) {
            if (g.player.sheathed) g.combat.sheathe(g.player, false);
            return;
        }
        for (rpg.item.Inventory grid : g.player.grids()) {
            int slot = grid.first(def);
            if (slot < 0) continue;
            for (rpg.interact.Option op : g.items.options(g.player, grid, slot)) {
                if (op.id().equals("drop") || op.id().equals("examine")) continue;
                if (op.enabled()) g.items.perform(g.player, grid, slot, op.id()); else g.chat.warn(op.reason());
                return;
            }
            return;
        }
        g.chat.warn("No " + def.name.toLowerCase());
    }

    /** Input the window hands over each frame. */
    public void input(String typed, boolean backspace, boolean rotate) { this.typed = typed == null ? "" : typed; this.backspace = backspace; this.rotate = rotate; }

    // ------------------------------------------------------------------ the frame
    public void draw(Ui2D ui, int width, int height, boolean cursorFree, float frameDt) {
        w = width; h = height;
        this.ui = ui; ui.quiet = !cursorFree;
        ui.device = win == Win.SCREEN && (screen instanceof dark.ui.PhoneScreen || screen instanceof dark.ui.AtmScreen || screen instanceof dark.ui.SecurityScreens.Panel || screen instanceof dark.ui.SecurityScreens.Recorder);
        // the interface keeps its own clock: it fades and blinks on while the world is paused
        dt = Math.max(0, Math.min(0.1f, frameDt));
        now += dt;
        last = now;
        ui.consumed = false;
        // what closes itself: a dialogue partner who walked off or died, a window out of reach
        if (dialog != null && dialog.npc != 0) {
            var a = g.actor(dialog.npc);
            if (a == null || !a.alive || a.distTo(g.player) > 6) dismissDialog();
            else if(dialog.market!=null) {
                if(!dialog.stands(g) || g.player.reacting || g.player.restraint!=0 || a.reacting || a.restraint!=0) dismissDialog();
                else if(dialog.market.deadline()>0 && g.time>=dialog.market.deadline()) {
                    dismissDialog();
                    g.city.notices.critical("Order expired");
                }
            }
        }
        if (win == Win.CONTAINER && (container == null || container.removed || container.dist(g.player) > 4)) { win = Win.NONE; if (scene == Scene.INVENTORY) go(Scene.WORLD); }
        if(scene==Scene.WORLD && g.player!=null && g.player.intoxication!=null) g.player.intoxication.draw(ui,w,h);
        icons.pump();
        events.poll();
        addons.frame();
        // the fragments of the scene's groups, in order; the rest fade out where they last were
        java.util.Set<String> on = new java.util.LinkedHashSet<>();
        Map<String, Placement> at = new java.util.HashMap<>();
        for (String gid : scenes.get(scene)) for (Slot s : groups.getOrDefault(gid, List.of())) if (fragments.containsKey(s.fragment()) && on.add(s.fragment())) at.put(s.fragment(), s.at());
        if (inventoryOnly()) {
            on.remove("resident"); on.remove("actionbar"); on.remove("dialogue"); on.remove("offer");
            at.put("grids",inFrame("grids",20,64));
            at.put("container",Placement.at(Anchor.CENTER,-frameWidth()/2-166,FRAME_Y));
            if (vaultOpen()) {
                on.remove("container"); on.add("vault");
                at.put("frame", Placement.at(Anchor.CENTER, frameShift(), FRAME_Y));
                at.put("vault", Placement.at(Anchor.CENTER, frameShift() - VAULT_SIDE / 2 - VAULT_GAP - VAULT_W / 2, FRAME_Y));
            }
        }
        stackTop(on, at);
        if (scene == Scene.MAP && fragments.containsKey("city.map")) { on.add("city.map"); at.put("city.map", inFrame("city.map", 16, 60)); }
        if (settings.open) on.clear();
        // Cuffing outlives the world layout change at booking. Keep its own full-screen layer.
        boolean arrest = g.player.alive && !g.death.active && HudFragments.arrestShowing(this);
        if (arrest) {
            on.clear();
            on.add("arrested");
            at.put("arrested", Placement.at(Anchor.SCREEN, 0, 0));
        }
        // dead, the interface steps aside for the death itself (the rest fades out where it was)
        if (win == Win.SCREEN) on.retainAll(java.util.Set.of("console"));
        if (!g.player.alive || g.reviewCam != null) on.retainAll(java.util.Set.of("death", "console"));
        else if (dialog != null && dialog.pauseMenu) on.retainAll(java.util.Set.of("pause", "console"));
        boolean click = ui.click, rclick = ui.rclick;
        // fading out first (underneath, deaf to the mouse)
        for (Fragment f : fragments.values()) {
            if (on.contains(f.id)) continue;
            if (arrest || win == Win.SCREEN || !g.player.alive || g.reviewCam != null) { f.alpha = 0; continue; }   // a full screen or a death hides the HUD at once
            f.alpha = Math.max(0, f.alpha - dt / f.fadeOut);
            if (f.alpha <= 0.01f || f.last == null) continue;
            ui.click = false; ui.rclick = false;
            paint(ui, f, f.last, false);
        }
        ui.click = click; ui.rclick = rclick;
        for (String id : on) {
            Fragment f = fragments.get(id);
            boolean want;
            try { want = f.wanted(now); } catch (RuntimeException e) { addons.fault(f, e); continue; }
            f.alpha = want ? Math.min(1, f.alpha + dt / f.fadeIn) : Math.max(0, f.alpha - dt / f.fadeOut);
            if (f.alpha <= 0.01f) continue;
            if (win == Win.SCREEN && screen != null && screen.hidesWorldHud()) continue;   // a camera viewfinder: the world alone
            Placement p = f.moved != null ? f.moved : at.get(id);
            boolean covered = menu != null && !id.equals("menu");
            if (!want || covered) { ui.click = false; ui.rclick = false; }
            paint(ui, f, p, want && !covered);
            ui.click = click && !ui.consumed; ui.rclick = rclick && !ui.consumed;
            f.last = p;
        }
        ui.click = click; ui.rclick = rclick;
        ui.alpha = 1;
        if (win == Win.SCREEN && screen != null && (screen.closed() || !g.player.alive)) { screen.onClose(); win = Win.NONE; screen = null; }
        if (win == Win.SCREEN && screen != null) { ui.alpha = 1; screen.draw(ui, w, h, dt); }
        inventory.drawDragged(ui);
        flushTooltip(ui);
        if (settings.open) settings.draw(ui, w, h);
        returnFromSettings();
        // the arrival: the world up out of black with its sound
        { float k = arrival(); if (k < 1) { ui.alpha = 1; ui.rect(0, 0, w, h, Style.fade(0xFF000000, 1 - k)); } }
        if (transition >= 0) {
            transition += dt;
            if (transition >= 0.45f && atBlack != null) { Runnable action = atBlack; atBlack = null; action.run(); }
            float opacity = transition < 0.45f ? transition / 0.45f : transition < 0.65f ? 1 : Math.max(0, 1 - (transition - 0.65f) / 0.5f);
            ui.rect(0, 0, w, h, Style.fade(0xFF000000, opacity));
            if (transition >= 1.15f) transition = -1;
        }
        if (cursorFree || captures()) cursor(ui);
        if (ui.click && !ui.consumed && menu != null) menu = null;
        if (ui.click && !ui.consumed && scene == Scene.INVENTORY) inventory.filterFocus = false;
        if (picking != null) { if (ui.trace != null) ui.trace.from = "lock"; LockpickWindow.draw(this, ui, w, h, dt); if (ui.trace != null) ui.trace.from = ""; }
        typed = ""; backspace = false; rotate = false;
        overlays(ui);
        console.draw(ui, w, h, dt);
    }

    /**
     * The notices at the top of the screen (a jail sentence, the foe's bar, a level's banner, a quest, Honor, a bounty
     * reminder) share one column: each takes its own height, weighted by its fade so the rest slide rather than jump,
     * and none paints over another (gamefixes: a level-up and a wanted notice on entering a city covered each other).
     */
    private void stackTop(java.util.Set<String> on, Map<String, Placement> at) {
        var city = g.city == null ? null : g.city.hud;
        if (city == null || scene != Scene.WORLD) return;
        float want = 0;
        for (String id : TOP_STACK) { Fragment f = stacked(id, on); if (f != null && f.alpha > .01f) want = Math.max(want, f.width()); }
        float[] c = city.topColumn(want);
        // jumps while there's nothing there to see, slides when there is
        float k = want == 0 ? 1 : Math.min(1, dt * 20); topX += (c[0] - topX) * k; topY += (c[1] - topY) * k;
        float y = topY;
        for (String id : TOP_STACK) {
            Fragment f = stacked(id, on); if (f == null) continue;
            at.put(id, Placement.at(Anchor.TOP, topX - w / 2f, y));
            y += (f.height() + 8) * Math.min(1, f.alpha * 1.6f);
        }
        // the same along the bottom, going up
        want = 0; y = 22;
        for (String id : BOTTOM_STACK) { Fragment f = stacked(id, on); if (f != null && f.alpha > .01f) want = Math.max(want, f.width()); }
        c[0] = city.bottomColumn(want); bottomX += (c[0] - bottomX) * (want == 0 ? 1 : Math.min(1, dt * 20));
        for (String id : BOTTOM_STACK) {
            Fragment f = stacked(id, on); if (f == null) continue;
            at.put(id, Placement.at(Anchor.BOTTOM, bottomX - w / 2f, y));
            y += (f.height() + 8) * Math.min(1, f.alpha * 1.6f);
        }
    }
    private Fragment stacked(String id, java.util.Set<String> on) { Fragment f = fragments.get(id); return f == null || !on.contains(id) || f.moved != null ? null : f; }
    private float topX, topY = 16, bottomX;
    static final String[] BOTTOM_STACK = {"city.hotbar", "sneak", "city.cover", "city.fight", "city.qte"};
    static final String[] TOP_STACK = {"city.custody", "city.range", "target", "city.queue"};

    /** cl_showfps and cl_showpos: the frame rate, and where you are, top left over everything. */
    /** (0.4.1) The developer display (the devui command). */
    public final DevDisplay dev;

    private void overlays(Ui2D ui) {
        dev.frame(dt);
        dev.draw(ui, w, h);
        float y = 4;
        int fps = (int) console.f("show_fps");
        if (fps > 0) {
            fpsAvg += (dt - fpsAvg) * 0.08f;
            String s = Math.round(1 / Math.max(1e-4f, fpsAvg)) + " fps" + (fps > 1 ? String.format("  %.1f ms", fpsAvg * 1000) : "");
            ui.shadow(s, w / 2f - ui.width(s, 13) / 2, y, 13, 0xFFE8E8A0); y += 16;
        }
        if (console.on("show_pos")) {
            var p = g.player;
            ui.shadow(String.format("pos: %.2f %.2f %.2f", p.x, p.y, p.z), w / 2f - 80, y, 12, 0xFFE0E0E0); y += 14;
            ui.shadow(String.format("ang: %.1f %.1f", Math.toDegrees(g.controller.camPitch), Math.toDegrees(g.controller.camYaw)), w / 2f - 80, y, 12, 0xFFE0E0E0); y += 14;
            ui.shadow(String.format("vel: %.2f", Math.hypot(p.vx, p.vz)), w / 2f - 80, y, 12, 0xFFE0E0E0);
        }
    }
    private float fpsAvg = 1 / 60f;

    /** The developer console (` opens it). */
    public final Console console;
    /** A console command asked for a screenshot (the window takes it after this frame). */
    public boolean screenshotRequested;
    /** What quit and disconnect ask of the window (set by Main). */
    public Runnable onQuit = () -> { }, onTitle = () -> { };
    public void quit() { onQuit.run(); }
    public void toTitle() { onTitle.run(); }

    private void paint(Ui2D ui, Fragment f, Placement p, boolean live) {
        float[] c = f.corner(p, w, h);
        ui.alpha = f.alpha * (f.id.equals("console") || f.id.equals("pause") ? 1 : arrivalHud() * unpaused());
        f.live = live;
        if (ui.trace != null) ui.trace.from = f.id;
        try { f.draw(ui, c[0], c[1]); }
        catch (RuntimeException e) { addons.fault(f, e); }
        ui.alpha = 1;
        if (ui.trace != null) ui.trace.from = "";
    }

    private void cursor(Ui2D ui) {
        ui.line(ui.mx, ui.my, ui.mx + 10, ui.my + 14, 3, 0xFF000000);
        ui.line(ui.mx, ui.my, ui.mx, ui.my + 16, 3, 0xFF000000);
        ui.line(ui.mx, ui.my, ui.mx + 9, ui.my + 13, 1.5f, 0xFFF0EEE8);
        ui.line(ui.mx, ui.my, ui.mx, ui.my + 15, 1.5f, 0xFFF0EEE8);
    }

    // ------------------------------------------------------------------ probes (the acceptance run drives the mouse with these)
    public float alphaOf(String id) { Fragment f = fragments.get(id); return f == null ? -1 : f.alpha; }
    public Addons addons() { return addons; }
    /** The screen point at a cell position (fractions allowed) of a grid as last drawn, or null. */
    public float[] cellOnScreen(rpg.item.Inventory inv, float cx, float cy) { float[] o = spots.get(inv); return o == null ? null : new float[]{o[0] + cx * o[2], o[1] + cy * o[2]}; }
    /** The centre of a named place last drawn ("slot:MAIN", "bar:4"), or null. */
    public float[] spot(String name) { return named.get(name); }

    // ------------------------------------------------------------------ shared by the fragments
    /** Whether the mouse is over where a fragment was last drawn. */
    boolean hovering(Fragment f) {
        if (ui == null || f.last == null) return false;
        float[] c = f.corner(f.last, w, h);
        return ui.hover(c[0], c[1], f.width(), f.height());
    }

    public void tooltip(String t) { tip = t; }

    private void flushTooltip(Ui2D ui) {
        if (tip == null) return;
        if (ui.trace != null) ui.trace.from = "tip";
        var lines = new ArrayList<String>(); int heads = 0;
        for (String l : tip.split("\n")) { lines.addAll(Cue.wrap(ui, lines.isEmpty() ? ui.menu : ui.body, l, 13, 300)); if (heads == 0) heads = lines.size(); }
        float tw = 0; for (int i = 0; i < lines.size(); i++) tw = Math.max(tw, ui.width(i < heads ? ui.menu : ui.body, lines.get(i), 13));
        float bw = tw + 26, bh = lines.size() * 17 + 11, x = Math.max(6, Math.min(w - bw - 8, ui.mx + 14)), y = Math.max(6, Math.min(h - bh - 8, ui.my + 16));
        Cue.slab(ui, x, y, bw, bh, Cue.BLUE);
        for (int i = 0; i < lines.size(); i++) ui.text(i < heads ? ui.menu : ui.body, lines.get(i), x + 14, y + 5 + i * 17, 13, i < heads ? Cue.TEXT : Cue.MUTED);
        tip = null;
        if (ui.trace != null) ui.trace.from = "";
    }

    void openMenu(String title, float x, float y, List<MenuItem> items) {
        Menu m = new Menu();
        m.title = title; m.x = x; m.y = y;
        m.items.addAll(items);
        m.items.add(new MenuItem("Cancel", true, null, () -> { }));
        menu = m;
        sound("UIbutton2", 0.4f);
    }

    public void deviceSound(String name,float gain) { if(g.sfx!=null) g.sfx.ui(name,gain); }
    public void sound(String name, float gain) {
        if (g.sfx==null) return;
        if(screen instanceof dark.ui.PhoneScreen || screen instanceof dark.ui.AtmScreen ||
                screen instanceof dark.ui.SecurityScreens.Panel || screen instanceof dark.ui.SecurityScreens.Recorder || picking!=null) deviceSound(name,gain);
        else g.sfx.menu(name,gain);
    }

    /** UI sounds for what happened (the provided interface sounds, placed where they belong). */
    private void sounds(String type, String detail) {
        switch (type) {
            case "event:QuestStarted" -> sound("QuestActivate", 0.6f);
            case "event:QuestFlag" -> sound("QuestActivate2", 0.5f);
            case "coins" -> sound("LootCoinSmall", 0.5f);
            case "container" -> sound("ContainerOpen", 0.55f);
            case "event:QuestCompleted" -> sound("QuestComplete", 0.7f);
            case "event:QuestFailed" -> sound("QuestFailed", 0.7f);
            default -> { }
        }
    }

    /** An item as its icon (rendered from its own voxel model), fitted into a box; Gold shows its amount in its colour and suffix. */
    public void itemIcon(Ui2D ui, ItemStack s, float x, float y, float iw, float ih, float dim) { itemIcon(ui, s, x, y, iw, ih, dim, false); }

    /** Turned: the item lies across its footprint (its icon is drawn a quarter turn round). */
    void itemIcon(Ui2D ui, ItemStack s, float x, float y, float iw, float ih, float dim, boolean turned) {
        ItemDef d = s.def;
        ui.rect(x, y, iw, ih, Style.fade(s.stolen ? 0x40D06A5E : 0x18FFFFFF, dim));
        if (s.stolen) ui.border(x, y, iw, ih, 1, Style.fade(Style.BAD, dim));
        ItemIcons.Icon ic = icons.of(rpg.render.DrugModels.look(s));
        if (ic == null) { ui.flatCentered(d.name.substring(0, 1), x + iw / 2, y + ih / 2 - 7, 14, Style.fade(Style.DIM, dim)); return; }
        float aw = turned ? ic.h() : ic.w(), ah = turned ? ic.w() : ic.h();
        float sc = Math.min((iw - 2) / aw, (ih - 2) / ah), dw = aw * sc, dh = ah * sc;
        float dx = x + (iw - dw) / 2, dy = y + (ih - dh) / 2;
        int tint = Style.fade(0xFFFFFFFF, dim);
        if (turned) ui.quad(ic.texture(), new float[]{dx, dy, dx + dw, dy, dx + dw, dy + dh, dx, dy + dh}, new float[]{0, 1, 0, 0, 1, 0, 1, 1}, tint, 0);
        else ui.rectTex(ic.texture(), dx, dy, dw, dh, 0, 0, 1, 1, tint);
        if (d == Items.COINS) ui.shadow("$" + s.amount, x + 3, y + 1, 11, Style.fade(0xFF8AD07A, dim));
        else if (d.stackable || s.amount > 1) ui.shadow(amount(s.amount), x + 3, y + 1, 11, Style.fade(s.amount >= 100000 ? Style.TEXT : 0xFFFFE070, dim));
    }

    static String abbreviation(String name) {
        StringBuilder b = new StringBuilder();
        for (String p : name.split(" ")) if (!p.isEmpty() && b.length() < 3) b.append(Character.toUpperCase(p.charAt(0)));
        return b.toString();
    }

    static String amount(int n) { return n >= 10_000_000 ? n / 1_000_000 + "M" : n >= 100_000 ? n / 1000 + "K" : String.valueOf(n); }

    /** One line about an item for tooltips: name, amount, weight, footprint, owner, requirement. */
    String describe(ItemStack s) {
        ItemDef d = s.def;
        StringBuilder b = new StringBuilder(d.name + (d == Items.COINS ? " ($" + s.amount + ")" : s.amount > 1 ? " x " + s.amount : ""));
        b.append(String.format("\n%.1f kg, %d x %d", s.weight(), d.gw, d.gh));
        if (s.inner != null) b.append("\nHolds ").append(s.inner.stacks().size()).append(" item(s) in ").append(s.inner.w).append(" x ").append(s.inner.h);
        if (s.stolen) b.append("\nStolen from ").append(g.nameOf(s.owner));
        for (var r : d.requirements().entrySet()) b.append("\nRequires ").append(r.getKey().title).append(" ").append(r.getValue());
        return b.toString();
    }

    // ------------------------------------------------------------------ debug helpers kept for the console
    void save() { if (new SaveSystem(g).save(SaveSystem.slot("slot1"))) g.chat.add("[Debug] Saved to saves/slot1.json.", rpg.Chat.Kind.DEBUG); }
    void load() { if (new SaveSystem(g).load(SaveSystem.slot("slot1"))) g.chat.add("[Debug] Loaded saves/slot1.json.", rpg.Chat.Kind.DEBUG); }

    rpg.ai.Npc inspected() {
        if (g.interact.focus instanceof rpg.ai.Npc n) { inspectIndex = g.npcs.indexOf(n); return n; }
        if (g.npcs.isEmpty()) return null;
        return g.npcs.get(Math.floorMod(inspectIndex, g.npcs.size()));
    }
    public void nextInspected(int d) { inspectIndex += d; }
}
