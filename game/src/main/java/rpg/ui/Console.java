package rpg.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import astratto.console.DevConsole;
import rpg.Rpg;
import rpg.SaveSystem;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.Items;
import rpg.world.Places;

/**
 * The developer console, the game's side of it (gamefixes: no sv_cheats, no other engine's commands; the console runs
 * in the engine). The engine's {@link DevConsole} owns the registry, the parser, aliases, binds, scripts, history and
 * completion; this class adds the game's commands and variables to it under plain names and draws it - a pane that
 * drops down over the top of the screen and pauses the world while it is open. Everything is available at once: it is
 * a developer's tool, not a mode to be unlocked.
 *
 * <p>Items are given by id ({@code give godly_2hsword 1}), case and spaces ignored ({@code give Godly 2h sword}); a
 * near miss suggests what was meant. Everything a command does goes through the same rules the rest of the game does:
 * given items are minted into the ledger, levels go through the progression, a teleport is a real teleport.
 */
public final class Console {
    private final Rpg g;
    private final Hud hud;
    /** The engine's console, which this one fills with the game's commands. */
    public final DevConsole core;
    private float slide;

    // ---- the debugging states the game reads
    public boolean god, immortal, noclip, invisible;

    static final int TEXT = DevConsole.TEXT, ECHO = DevConsole.ECHO, WARN = DevConsole.WARN, ERR = DevConsole.ERR, GOOD = DevConsole.GOOD, DIM = DevConsole.DIM;

    public Console(Rpg g, Hud hud) {
        this.g = g; this.hud = hud;
        core = new DevConsole(astratto.Astratto.NAME, astratto.Astratto.VERSION, nativeInfo());
        core.onRun = (name, line) -> g.state.commit("ConsoleCommand", g.player.id, 0, null, 0, line);
        core.onToggle = open -> { if (g.sfx != null) g.sfx.ui(open ? "MenuScreenOpen" : "UI_windowclose", 0.35f); };
        register();
        for(String brand:new String[]{"sphynx","wolfe","gazelle"})
            cmd("test_"+brand,"Give one pack of "+brand,args->{
                if(g.city!=null) for(var item:dark.item.CityItems.PACKS)
                    if(item.id.equals("cigarettes_"+brand)) g.give(g.player,item,1);
            });
        for(String place:new String[]{"beach","plaza","court","park_1_6","park_6_1","park_6_6"})
            cmd("visit_"+place,"Watch live activities at "+place,args->{
                if(g.city==null) return;
                var site=dark.world.DevCity.placeOrNull(place);
                if(site!=null && site.has("gather")) {
                    var at=site.point("gather");
                    g.teleport(g.player,at[0],at[1],at[2]);
                }
            });
        for(String weather:new String[]{"Sunny","Clouds","Overcast","Rain","Thunderstorm"})
            cmd("sky_"+weather.toLowerCase(java.util.Locale.ROOT),"Preview "+weather,args->{
                if(g.city!=null) g.weatherSystem.force(weather,g.player.x,g.player.z,3);
            });
        cmd("test_speech","Test the nearest speaker",args->{
            rpg.ai.Npc nearest=null;
            for(var n:g.npcs) if(n.loaded && n.alive && n.distTo(g.player)<18 &&
                    (nearest==null || n.distTo(g.player)<nearest.distTo(g.player))) nearest=n;
            if(nearest!=null) g.ai.say(nearest,"Hey! Can you hear me? One, two, three.");
        });
        for(String prefix:new String[]{"law_enforcement","puerto_police","avista_police","palmera_police","swat"})
            cmd("issue_"+prefix,"Issue the "+prefix+" uniform",args->{ if(g.city!=null) g.city.wardrobe.issue(prefix); });
        print("Developer console. 'help' for a start, 'commands' and 'vars' for everything, Tab to complete.", DIM);
    }

    private static String nativeInfo() { try { return astratto.bridge.AstrattoNative.buildInfo(); } catch (Throwable t) { return null; } }

    // ------------------------------------------------------------------ the engine console's surface, as the game uses it
    public boolean isOpen() { return core.open; }
    public DevConsole.Var cvar(String name) { return core.get(name); }
    public float f(String name) { return core.f(name); }
    public boolean on(String name) { return core.on(name); }
    public Map<String, String> binds() { return core.binds; }
    public void key(String name) { core.key(name); }
    public void run(String line, boolean typed) { core.run(line, typed); }
    public void print(String s, int color) { core.print(s, color); }
    public void toggle() { core.toggle(); }
    public void close() { core.close(); }
    public void autoexec() { core.autoexec(); }
    public void input(String typed, boolean enter, boolean backspace, boolean up, boolean down, boolean tab, int page) { core.input(typed, enter, backspace, up, down, tab, page); }

    private void var(String name, String def, String help) { core.var(name, def, help); }
    private void var(String name, String def, String help, Consumer<DevConsole.Var> changed) { core.var(name, def, help, changed); }
    private void cmd(String name, String help, Consumer<String[]> run) { core.cmd(name, help, run); }


    // ------------------------------------------------------------------ the game's commands and variables
    private void register() {
        var("developer", "0", "Developer readouts (1: notices; 2: the inspectors too).", c -> { hud.stateInspector = c.f() >= 2; hud.aiInspector = c.f() >= 2; });
        var("timescale", "1", "The world's clock: 0.5 half speed, 2 double (the interface keeps real time).");
        var("max_fps", "0", "Frame rate cap (0: the monitor's / none).");
        var("show_fps", "0", "Show the frame rate (1) and frame time (2).");
        var("show_pos", "0", "Show where you are, which way you face and how fast you go.");
        var("telemetry", "0", "The combat telemetry overlay.", c -> hud.telemetry = c.on());
        var("fov", "70", "Field of view (degrees, 50 - 110).", c -> hud.gfx.fovDeg = Math.max(50, Math.min(110, c.f())));
        var("gravity", "22", "World gravity (m/s/s). The game's own is 22.", c -> g.game.commands().gravity(c.f(), c.f()));
        var("sensitivity", "1", "Mouse sensitivity multiplier.");
        var("volume", "1", "Master volume (0 - 1).");
        var("console_filter", "", "Show only console lines containing this text (empty: all).");
        var("motion_blur", "0", "Camera motion blur (off by default).", c -> g.cfg.motionBlur = c.on());
        var("depth_of_field", "0", "Depth of field (off by default).", c -> g.cfg.depthOfField = c.on());
        var("dynamic_resolution", "1", "Dynamic resolution (the TAA upscales).", c -> g.cfg.autoScale = c.on());
        var("render_scale", "1", "Share of the window's resolution rendered (0.5 - 1).", c -> g.cfg.renderScale = Math.max(0.5f, Math.min(1, c.f())));
        var("ai_disabled", "0", "Freeze every NPC's and animal's mind.");
        var("ai_ignore_player", "0", "NPCs, animals and security cameras ignore the player's presence.", c -> invisible = c.on());

        cmd("status", "Who and where you are, the time, the session.", a -> {
            print(String.format("%s at (%.1f, %.1f, %.1f) in %s, %s, day %d %s", g.player.name, g.player.x, g.player.y, g.player.z, Places.jurisdiction(g.player.x, g.player.z),
                    g.player.alive ? String.format("%.0f/%.0f HP", g.player.hp, g.player.maxHp()) : "dead", (int) (g.state.minutes / 1440) + 1, g.state.clockText()), TEXT);
            print(String.format("Name about town %+.2f; %d events this session", g.ai.rumors.standing(), g.state.all().size()), DIM);
        });
        cmd("quit", "Leaves the game.", a -> hud.quit());
        cmd("title", "Back to the title screen.", a -> hud.toTitle());
        cmd("save", "save <name>: saves the game to saves/<name>.json.", a -> { String n = a.length > 1 ? a[1] : "quick"; if (new SaveSystem(g).save(SaveSystem.slot(n))) print("Saved " + SaveSystem.slot(n), GOOD); });
        cmd("load", "load <name>: loads saves/<name>.json.", a -> { String n = a.length > 1 ? a[1] : "quick"; if (new SaveSystem(g).load(SaveSystem.slot(n))) print("Loaded " + SaveSystem.slot(n), GOOD); });
        cmd("screenshot", "Saves a screenshot to shots/.", a -> hud.screenshotRequested = true);
        cmd("restart", "Puts you back where a new character wakes on this map, healed.", a -> { g.player.restore(); toStart(); });
        cmd("reset","reset [player]: restores the player at the starting point.",a->{
            String target=a.length>1?a[1].toLowerCase(Locale.ROOT):"player";
            switch(target){
                case "player"->{
                    if(!g.player.alive)g.death.proceed();
                    g.interact.cancel(g.player,"developer reset");g.carrying.dropAll();g.traversal.cancel(g.player);g.reactions.cancel(g.player);g.falling.reset(g.player);
                    g.player.restore();g.chemistry.cleanse(g.player);g.gore.healed(g.player);g.controller.cancelHandInput();
                    god=immortal=noclip=false;core.set("ai_ignore_player","0");
                    toStart();print("Player restored at the starting point.",GOOD);
                }
                default->print("reset [player]",WARN);
            }
        });
        // (0.4.3, gamefixes: a 'pos' command) the player's cell coordinates, printed and put on the clipboard
        cmd("pos", "Prints your X Y Z and copies them to the clipboard (as 'goto' takes them).", a -> {
            String xyz = String.format(Locale.ROOT, "%.0f %.0f %.0f", Math.floor(g.player.x), Math.floor(g.player.y), Math.floor(g.player.z));
            boolean copied = copy(xyz);
            print("X " + xyz.split(" ")[0] + "  Y " + xyz.split(" ")[1] + "  Z " + xyz.split(" ")[2] + (copied ? "  (copied to the clipboard)" : "  (the clipboard could not be reached)"), copied ? GOOD : WARN);
        });
        cmd("where", "Where you are and which way you look (as 'goto' and 'face' would take them).", a -> print(String.format("goto %.2f %.2f %.2f; face %.2f %.2f", g.player.x, g.player.y, g.player.z, Math.toDegrees(g.controller.camPitch), Math.toDegrees(g.controller.camYaw)), TEXT));
        cmd("play", "play <sound>: plays an interface or world sound by its bank name (ui.LevelUp, swing, hit ...).", a -> { if (a.length > 1 && g.sfx != null) { if (g.sfx.has(a[1]) && !a[1].startsWith("ui.")) g.sfx.play(a[1], g.player.x, g.player.eyeY(), g.player.z, 0.8f); else g.sfx.ui(a[1], 0.8f); } });
        cmd("items", "items [text]: every item id (with the text in it).", a -> {
            String t = a.length > 1 ? norm(DevConsole.join(a, 1)) : "";
            int n = 0;
            for (ItemDef d : Items.all()) if (t.isEmpty() || norm(d.id).contains(t) || norm(d.name).contains(t)) { print(String.format("%-28s %s", d.id, d.name), TEXT); n++; }
            print(n + " items", DIM);
        });
        cmd("occupation","occupation <npc-id> <subtype> [principal-id]: changes a compatible fixed NPC profession; no XP is granted.",a->{
            if(a.length<3){for(var type:rpg.ai.Profession.values())print(type.name()+" - "+type.title,DIM);return;}
            if(!(g.actor(Long.parseLong(a[1])) instanceof Npc npc)){print("No such NPC.",ERR);return;}
            var type=rpg.ai.Profession.valueOf(a[2].toUpperCase(java.util.Locale.ROOT));
            if(type.family!=npc.role){print("That subtype belongs to "+type.family+", not "+npc.role,ERR);return;}
            g.interact.cancel(npc,"occupation changed");type.assign(npc);
            if(a.length>3)npc.dutyTarget=Long.parseLong(a[3]);npc.dutyX=npc.postX;npc.dutyZ=npc.postZ;
            print(npc.name+" is now a "+type.title+"; existing skills and belongings retained.",GOOD);
        });
        cmd("npcs", "Every person: id, name, where, alive or dead.", a -> { for (Npc n : g.npcs) print(String.format("#%-6d %-10s %-12s (%.0f, %.0f) %s", n.id, n.name, n.role, n.x, n.z, n.alive ? "" : "DEAD"), TEXT); });
        cmd("invariants", "Checks every world-state invariant.", a -> { var f = g.invariants.check(); if (f.isEmpty()) print("All invariants hold.", GOOD); else for (String s : f) print(s, ERR); });
        cmd("ai_inspector", "Toggles the AI inspector (F9).", a -> hud.aiInspector = !hud.aiInspector);
        // (0.4.1) the developer display: frames, position, chunk, region, structure, time, the people near and their line of sight
        // (0.4.2, gamefixes: devmode crashed the game; it is devui now)
        cmd("devui", "Toggles the developer display: FPS, XYZ and chunk, region and structure, what is underfoot and looked at, the people near with their lines of sight to you.", a -> { hud.dev.on = !hud.dev.on; print("devui " + (hud.dev.on ? "ON" : "OFF"), TEXT); });
        cmd("devreport", "devreport [note]: writes the developer display, the nearest person's AI readout and the recent chat to reports/, with a screenshot.", a -> {
            try { var f = hud.dev.report(a.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length)) : ""); print("report written: " + f.toAbsolutePath(), GOOD); }
            catch (java.io.IOException e) { print("the report could not be written: " + e.getMessage(), ERR); }
        });
        cmd("state_inspector", "Toggles the state and events inspector (F10).", a -> hud.stateInspector = !hud.stateInspector);
        cmd("combat_telemetry", "Toggles the combat telemetry (F11).", a -> hud.telemetry = !hud.telemetry);
        cmd("addons_reload", "Reloads the interface addons.", a -> hud.addons.loadAll(Path.of("addons")));

        // ---- the body
        // (DarkProject) the city's own developer commands: the law, custody, money and needs
        cmd("unlockall", "unlockall weapons | clothes | drugs", a -> {
            String kind = a.length == 2 ? norm(a[1]) : "";
            switch (kind) {
                case "weapons" -> print("Gunstore Locker stocked. " + g.city.loadout.devStock() + " weapon and ammunition lines added.", GOOD);
                case "drugs" -> {
                    var missing=new java.util.ArrayList<rpg.item.ItemStack>();
                    for(var line:g.city.market.commodities.values())
                        if(g.player.count(line.def())==0) missing.add(dark.econ.Drug.lot(line.def(),1,"crew"));
                    if(!g.player.canStoreAll(missing)) {
                        print("Make room for "+missing.size()+" packages. No items added.",WARN);
                        return;
                    }
                    for(var lot:missing) {
                        if(!g.player.store(lot)) throw new IllegalStateException("Drug grant capacity changed");
                        g.state.mint(lot.def,1);
                        g.city.market.basisCarried.remove(lot.def.id);
                    }
                    print(missing.size()+" drug packages added to your inventory.",GOOD);
                }
                case "clothes" -> print(g.city.wardrobe.devAll() + " garments added to your wardrobe.", GOOD);
                default -> print("Usage: unlockall weapons | clothes | drugs", WARN);
            }
        });
        core.completer("unlockall", t -> List.of("weapons","clothes","drugs").stream().filter(s -> s.startsWith(t)).toList());
        cmd("wanted", "wanted <0-6 | +n | -n>: sets the wanted level (0 clears every case against you; the police respond for real).", a -> {
            if (a.length < 2) { print("Usage: wanted 0-6 | +n | -n (now " + g.city.enforcement.hud()[0] + ")", WARN); return; }
            int now = g.city.enforcement.hud()[0];
            int v = a[1].startsWith("+") || a[1].startsWith("-") ? now + (int) DevConsole.num(a[1], 0) : (int) DevConsole.num(a[1], 0);
            g.city.enforcement.devWanted(v);
            print("Wanted level " + Math.max(0, Math.min(6, v)) + ".", GOOD);
        });
        cmd("clearwanted", "Clears every case against you (no stars, no warrants, liabilities voided).", a -> { g.city.enforcement.devWanted(0); print("Cleared.", GOOD); });
        cmd("heat", "heat <0-100 | +n | -n>: sets the Heat of the district you stand in.", a -> {
            if (a.length < 2) { print("Usage: heat 0-100 | +n | -n", WARN); return; }
            boolean rel = a[1].startsWith("+") || a[1].startsWith("-");
            double h = g.city.enforcement.devHeat(DevConsole.num(a[1], 0), rel);
            print(h < 0 ? "You aren't in a district." : String.format("Heat %.0f here.", h), h < 0 ? WARN : GOOD);
        });
        cmd("jail", "jail [minutes]: books you into the County Jail (default 3 active minutes).", a -> { g.city.law.devCustody(false, a.length > 1 ? (int) DevConsole.num(a[1], 3) : 3); print("Booked into the County Jail.", GOOD); });
        cmd("prison", "prison [minutes]: books you into the State Prison (default 10 active minutes).", a -> { g.city.law.devCustody(true, a.length > 1 ? (int) DevConsole.num(a[1], 10) : 10); print("Booked into the State Prison.", GOOD); });
        cmd("release", "Releases you from jail or prison (sentence served, belongings returned).", a -> { if (g.city.law.state == dark.law.CityLaw.State.INCARCERATED) { g.city.law.release(); print("Released.", GOOD); } else print("You aren't in custody.", WARN); });
        cmd("escape", "Escapes custody where you stand: a fugitive, unseen until the headcount.", a -> { if (g.city.law.devEscape()) print("Escaped. You're a fugitive.", GOOD); else print("You aren't in custody.", WARN); });
        cmd("pardon", "Ends fugitive status and closes every custody case against you.", a -> { g.city.enforcement.devWanted(0); for (var c : g.city.law.casesAgainst(g.city.me)) c.status = "VOIDED"; g.city.law.state = dark.law.CityLaw.State.FREE; print("Pardoned.", GOOD); });
        cmd("money", "money <amount> [checking]: adds dollars to your Pocket Cash (or Checking); negative takes them away.", a -> {
            if (a.length < 2) { print("Usage: money <amount> [checking]", WARN); return; }
            long v = (long) DevConsole.num(a[1], 0); boolean chk = a.length > 2 && a[2].toLowerCase(Locale.ROOT).startsWith("c");
            var c = g.city; String acct = chk ? dark.econ.Money.checking(c.me) : dark.econ.Money.pocket(c.me);
            boolean ok = v >= 0 ? c.ledger.transfer("ext:fixture", acct, v, "developer grant", c.ledger.newEvent()) : c.ledger.transfer(acct, "ext:loss", -v, "developer removal", c.ledger.newEvent());
            print(ok ? "Done. Cash $" + c.money.pocketOf(c.me) + ", Checking $" + c.money.checkingOf(c.me) + "." : "Not enough to take.", ok ? GOOD : WARN);
        });
        cmd("needs", "needs [full]: shows hunger and fatigue, or fills them (full).", a -> {
            if (a.length > 1) { g.city.needs.hunger = 0; g.city.needs.fatigue = 0; }
            print(String.format("Hunger %.0f%%, fatigue %.0f%%.", g.city.needs.hunger * 100, g.city.needs.fatigue * 100), TEXT);
        });
        cmd("population", "The ambient population: who is about, the target, and why arrivals were put off.", a -> print(g.city.population.report(), GOOD));
        cmd("police", "Where every officer is and what they are doing (duty, search, assignment).", a -> {
            for (Npc n : g.npcs) if (n.watch()) print(String.format("%-14s %-8s (%.0f, %.0f) %s%s", n.name, n.goal, n.x, n.z, n.duty != null ? n.duty.why : n.hunt != null ? "search: " + n.hunt.why : "", n.alive ? "" : " DEAD"), TEXT);
        });
        cmd("god", "Toggles god mode: nothing hurts you.", a -> { god = !god; print("god mode " + (god ? "ON" : "OFF"), TEXT); });
        cmd("immortal", "Toggles immortality: you are hurt, but never below 1 HP.", a -> { immortal = !immortal; print("immortal " + (immortal ? "ON" : "OFF"), TEXT); });
        cmd("noclip", "Toggles flying through everything (WASD, Space up, Ctrl down, Shift fast).", a -> { noclip = !noclip; print("noclip " + (noclip ? "ON" : "OFF"), TEXT); });
        cmd("invisible", "Toggles visible body, equipment and shadow, and detection by creatures.", a -> { core.set("ai_ignore_player", invisible ? "0" : "1"); print("invisible " + (invisible ? "ON" : "OFF"), TEXT); });
        cmd("hurt", "hurt <hp>: hurts you (a negative amount heals).", a -> { float d = a.length > 1 ? DevConsole.num(a[1], 1) : 1; g.player.hp = Math.max(1, Math.min(g.player.maxHp(), g.player.hp - d)); });
        cmd("kill", "Kills you (no one is to blame).", a -> g.combat.bleedOutNow(g.player));
        cmd("heal", "Restores all resources and clears burning, shock, frost and bleeding.", a -> { g.player.restore(); g.chemistry.cleanse(g.player); if (g.gore != null) g.gore.healed(g.player); });
        cmd("goto", "goto <x> <y> <z>, or goto <place> (a building, the woods, the meadow - Tab completes, 'goto' alone lists them).", a -> {
            if (a.length >= 4) { g.teleport(g.player, DevConsole.num(a[1], g.player.x), DevConsole.num(a[2], g.player.y), DevConsole.num(a[3], g.player.z)); return; }
            Map<String, float[]> spots = places();
            float[] s = a.length > 1 ? spots.get(a[1].toLowerCase(Locale.ROOT)) : null;
            if (s == null) { print("goto: x y z, or one of " + String.join(", ", spots.keySet()), WARN); return; }
            g.teleport(g.player, s[0], rpg.world.Ground.at(s[0], s[1]), s[1]);
            print("goto " + a[1].toLowerCase(Locale.ROOT) + String.format(Locale.ROOT, " (%.0f, %.0f, %.0f)", s[0], rpg.world.Ground.at(s[0], s[1]), s[1]), DIM);
        });
        core.completer("goto", t -> { List<String> l = new ArrayList<>(); for (String k : places().keySet()) if (k.startsWith(t)) l.add(k); return l; });
        cmd("face", "face <pitch> <yaw>: turns the camera (degrees).", a -> { if (a.length < 3) { print("Usage: face pitch yaw", WARN); return; } g.controller.camPitch = (float) Math.toRadians(DevConsole.num(a[1], 0)); g.controller.snapTo((float) Math.toRadians(DevConsole.num(a[2], 0))); });

        cmd("givephone", "givephone <pane|kore|aurora> grants and activates a phone.", a -> {
            for (var model : dark.phone.Phone.Model.values()) {
                if (a.length != 2 || !model.name().equalsIgnoreCase(a[1])) continue;
                g.city.phone.grant(model);
                print("Active phone: " + model.title, GOOD);
                return;
            }
            print("Use givephone pane, givephone kore or givephone aurora.", WARN);
        });
        core.completer("givephone", t -> java.util.Arrays.stream(dark.phone.Phone.Model.values())
                .map(m -> m.name().toLowerCase(Locale.ROOT)).filter(m -> m.startsWith(t)).toList());

        // ---- things
        cmd("give", "give <item> [amount]: items into your pack (by id or name; case and spaces don't matter).", a -> {
            if (a.length < 2) { print("Usage: give <item id> [amount], or give allclothes  ('items' shows the ids)", WARN); return; }
            if (a.length == 2 && norm(a[1]).equals("allclothes")) {
                int added = g.city.wardrobe.devAll();
                print("Added " + added + " garments to your wardrobe (" + g.city.wardrobe.garments.size() + " in all).", GOOD);
                return;
            }
            int n = 1;
            String[] words = a;
            if (a.length > 2 && a[a.length - 1].matches("\\d+")) { n = Integer.parseInt(a[a.length - 1]); words = java.util.Arrays.copyOf(a, a.length - 1); }
            ItemDef d = item(DevConsole.join(words, 1));
            if (d == null) return;
            give(d, Math.max(1, Math.min(n, 100000)));
        });
        core.completer("give", t -> { List<String> l = new ArrayList<>(); if ("allclothes".startsWith(t)) l.add("allclothes"); for (ItemDef d : Items.all()) if (d.id.startsWith(t)) l.add(d.id); return l; });
        cmd("spawn", "spawn <person> [level]: makes someone in front of you (spawn police, spawn mafia, spawn berserker). 'spawnlist' names them all.", a -> {
            if (a.length < 2) { print("Usage: spawn <police, mafia, berserker ...> [level]", WARN); return; }
            float fx = (float) -Math.sin(g.controller.camYaw), fz = (float) -Math.cos(g.controller.camYaw), x = g.player.x + fx * 3, z = g.player.z + fz * 3;
            String want = norm(a[1]), extra = a.length > 2 ? a[2] : "";
            Npc person = person(want, x, z, (int) DevConsole.num(extra, 0));
            if (person != null) { print("spawned " + person.title + " #" + person.id, GOOD); return; }
            print("spawn: no such kind of person '" + a[1] + "' (spawnlist names them all)", ERR);
        });
        core.completer("spawn", t -> spawnable().stream().filter(n -> n.startsWith(t)).toList());
        cmd("event", "event [<kind>|list|log]: starts a random event now (event mugging), lists the kinds, or shows the last ones.", a -> {
            var ev = g.city.events;
            if (a.length < 2 || a[1].equalsIgnoreCase("list")) {
                for (var k : ev.kinds.values()) { String why = ev.heldKind(k); print(String.format("%-12s weight %.2f  %s", k.id(), k.weight(ev), why == null ? "ready" : why), TEXT); }
                String why = ev.held(); print("director: " + (why == null ? "may start one" : why) + "; " + ev.started + " started", TEXT);
                return;
            }
            if (a[1].equalsIgnoreCase("log")) { for (var e : ev.history) print(String.format("[%.0f] %s: %s (%s)", e.minutes(), e.kind(), e.outcome(), e.detail()), TEXT); return; }
            String why = ev.force(a[1].toLowerCase(Locale.ROOT));
            if (why == null) print("Started: " + a[1], GOOD); else print("event: " + why, WARN);
        });
        core.completer("event", t -> { List<String> l = new ArrayList<>(List.of("list", "log")); l.addAll(g.city.events.kinds.keySet()); return l.stream().filter(x -> x.startsWith(t)).toList(); });
        cmd("records", "records [wanted|<name>]: the police records - everyone wanted, or one person's file.", a -> {
            var r = g.city.records;
            if (a.length < 2 || a[1].equalsIgnoreCase("wanted")) {
                var w = r.wanted();
                if (w.isEmpty()) print("Nobody is wanted.", TEXT);
                for (var f : w) print(dark.law.Records.line(f), TEXT);
                return;
            }
            for (var f : r.search(DevConsole.join(a, 1))) {
                print(dark.law.Records.line(f) + (f.response().isEmpty() ? "" : "  [" + f.response() + "]"), GOOD);
                for (var c : f.cases()) print(String.format("   incident %d: %s, %s, %s (%d source(s))%s", c.incident(), c.offence(), c.stage(), c.pursuit(), c.sources(), c.victim().isEmpty() ? "" : ", victim " + c.victim()), TEXT);
                for (var w : f.warrants()) print(String.format("   warrant %d: %s (%s)", w.id(), w.status(), w.jurisdiction()), TEXT);
            }
        });
        cmd("compound", "compound <warehouse|bar|office> <mafia|yakuza|kinfolk|demonios>: puts one up in front of you. compound raid <police|crew>, compound clear.", a -> {
            if (g.city == null) { print("Only in the city.", TEXT); return; }
            var k = g.city.compounds; String no;
            if (a.length < 2) { for (String s : k.demoStatus()) print(s, TEXT); return; }
            if (a[1].equals("clear")) no = k.demoClear();
            else if (a[1].equals("raid")) no = k.demoRaid(a.length > 2 ? a[2].toLowerCase(Locale.ROOT) : "police");
            else { dark.ai.People.Kind who = null; for (var q : dark.ai.People.Kind.values()) if (a.length > 2 && q.name().equalsIgnoreCase(a[2])) who = q; no = k.demo(a[1].toLowerCase(Locale.ROOT), who); }
            print(no == null ? "Done." : no, TEXT);
        });
        cmd("spawnlist", "Every kind of person 'spawn' can make.", a -> print("People (spawn <kind> [level]): " + spawnHelp(), TEXT));
        cmd("remove", "Removes what you are looking at (an item, or someone you spawned).", a -> {
            var f = g.interact.focus;
            if (f instanceof rpg.objects.GroundItem gi) { gi.removed = true; g.state.burn(gi.stack.def, gi.stack.amount); print("removed " + gi.stack, TEXT); }
            else if (f instanceof Npc n && spawned.contains(n.id)) { g.ai.discard(n); spawned.remove(n.id); print("removed " + n.title, TEXT); }
            else print("remove: look at an item or someone you spawned", WARN);
        });
        cmd("face", "face <mood> [seconds]: puts a face on whoever you're looking at, or on you.", a -> {
            Actor v = g.interact.focus instanceof Actor f && f.alive ? f : g.player;
            try { rpg.render.Faces.react(g, v, rpg.render.Faces.Mood.valueOf(a[1].toUpperCase(java.util.Locale.ROOT)), a.length > 2 ? DevConsole.num(a[2], 8) : 8); print("face: " + v.name, GOOD); }
            catch (RuntimeException e) { print("face: " + java.util.Arrays.toString(rpg.render.Faces.Mood.values()).toLowerCase(java.util.Locale.ROOT), WARN); }
        });
        cmd("slay", "Kills whoever you are looking at.", a -> {
            Actor v = g.interact.focus instanceof Actor f && f.alive && !f.dummy ? f : sighted(40);
            if (v != null) { g.combat.bleedOutNow(v); print("slay: " + v.name, GOOD); } else print("slay: look at someone", WARN);
        });

        // ---- the world and the character
        cmd("time", "time <hour>: sets the clock forward to that hour (0 - 24); time +<minutes> skips.", a -> {
            if (a.length < 2) { print(g.state.clockText(), TEXT); return; }
            if (a[1].startsWith("+")) { g.advanceTime(DevConsole.num(a[1].substring(1), 0), "console"); return; }
            double want = DevConsole.num(a[1], 12), now = g.state.hourOfDay(), d = (want - now + 24) % 24;
            g.advanceTime(d * 60, "console");
        });
        // (0.3.0) the Weekly System's controls
        cmd("date", "date [year month day hour minute]: shows the date, or sets it outright (on or after June 3, 2007).", a -> {
            if (a.length >= 6) {
                try {
                    double t = g.state.cal().set((int) DevConsole.num(a[1], 2007), (int) DevConsole.num(a[2], 6), (int) DevConsole.num(a[3], 3), (int) DevConsole.num(a[4], 8), (int) DevConsole.num(a[5], 0));
                    if (t > g.state.minutes) g.advanceTime(t - g.state.minutes, "console date"); else g.state.minutes = t;
                } catch (IllegalArgumentException e) { print("date: " + e.getMessage(), ERR); return; }
            }
            var c = g.state.cal();
            print(g.state.dateText() + String.format(", %02d:%02d - clock %s x%.2f, %.2f s a minute now", c.hour(), c.minute(), c.mode().name().toLowerCase(Locale.ROOT), c.scale(), astratto.time.Calendar.msPerMinute(c.hourOfDay()) / 1000), TEXT);
        });
        cmd("clock", "clock <pause|resume|restore|scale N|distance N|until HOUR SECONDS>: the Weekly System's clock (distance: game minutes per metre walked).", a -> {
            var c = g.state.cal();
            if (a.length < 2) { print(c.mode().name().toLowerCase(Locale.ROOT) + " x" + c.scale(), TEXT); return; }
            switch (a[1].toLowerCase(Locale.ROOT)) {
                case "pause" -> c.pause();
                case "resume" -> c.resume();
                case "restore" -> c.restore();
                case "scale" -> c.scale(DevConsole.num(a.length > 2 ? a[2] : "1", 1));
                case "distance" -> c.syncToDistance(DevConsole.num(a.length > 2 ? a[2] : "0.05", 0.05f));
                case "until" -> c.transitionToHour(DevConsole.num(a.length > 2 ? a[2] : "8", 8), DevConsole.num(a.length > 3 ? a[3] : "5", 5));
                default -> { print("clock: pause, resume, restore, scale N, distance N, until HOUR SECONDS", ERR); return; }
            }
            print("Clock: " + c.mode().name().toLowerCase(Locale.ROOT) + " x" + c.scale(), GOOD);
        });
        // 0.1.8 (gamefixes: everything in the game reachable from the console)
        cmd("weather", "weather <name>: any of the world's weathers at once over this region (weather alone lists them).", a -> {
            if (a.length < 2) { print("weather: " + (g.weatherSystem == null ? g.timeSystem.weather.name() : g.weatherSystem.name() + String.format(" (%.0f C)", g.weatherSystem.temperature())) + "; presets: " + (g.weatherSystem == null ? "" : String.join(", ", g.weatherSystem.presets.keySet())), TEXT); return; }
            // (0.4.6) any of the data's weathers by name ("weather dense fog", "weather ground_blizzard"), for a few hours over this region
            String wanted = String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length));
            if (g.weatherSystem != null && g.weatherSystem.force(wanted, g.player.x, g.player.z, 3)) { print("Weather: " + g.weatherSystem.name(), GOOD); return; }
            try { g.timeSystem.weather.set(astratto.weather.Weather.Kind.valueOf(a[1].toUpperCase(Locale.ROOT))); g.timeSystem.weather.snap(); print("Weather: " + a[1], GOOD); }
            catch (IllegalArgumentException e) { print("weather: clear, overcast, fog, rain, storm or snow", ERR); }
        });
        cmd("ignite", "Sets fire to where you look (a few metres ahead).", a -> {
            float d = 3, x = g.player.x - (float) Math.sin(g.controller.camYaw) * d, z = g.player.z - (float) Math.cos(g.controller.camYaw) * d;
            g.chemistry.emit(g.player, astratto.bridge.AstrattoNative.CHEM_FIRE, x, g.player.y + 0.6f, z, 0.6f, 3, 0.6f);
            print("Fire set.", GOOD);
        });
        cmd("revive", "revive [all|<npc>]: brings the dead back.", a -> {
            for (Npc n : g.npcs) if (!n.alive && (a.length < 2 || a[1].equalsIgnoreCase("all") || n.name.equalsIgnoreCase(a[1]))) { g.ai.revive(n, true); print("revived " + n.name, GOOD); }
        });
        cmd("rumors", "rumors [npc]: what people know of you (or what one person knows of everyone), and what they think of you.", a -> {
            for (Npc n : g.npcs) {
                if (a.length > 1 && !n.name.equalsIgnoreCase(a[1])) continue;
                StringBuilder b = new StringBuilder();
                for (var m : n.memories) if (a.length > 1 || m.subject == g.player.id) b.append(m.line(g::nameOf)).append("; ");
                if (b.length() > 0 || a.length > 1) print(String.format("%-8s opinion %+.2f  %s", n.name, g.ai.rumors.opinion(n), b), TEXT);
            }
        });
        cmd("npc_unload", "npc_unload <name>: takes a person out of the simulated area (abstract simulation), or back.", a -> { for (Npc n : g.npcs) if (a.length > 1 && n.name.equalsIgnoreCase(a[1])) { if (n.loaded) g.ai.unload(n); else g.ai.reload(n); } });
    }

    /** The people the console made (only these may be removed again). */
    private final java.util.Set<Long> spawned = new java.util.HashSet<>();
    private static List<String> spawnable() { return dark.ai.People.names(); }
    private static String spawnHelp() { return dark.ai.People.help(); }
    /** A person of a kind (dark.ai.People), made where asked and remembered as the console's own. */
    private Npc person(String want, float x, float z, int level) {
        dark.ai.People.Kind kind = null;
        for (var k : dark.ai.People.Kind.values()) if (norm(k.name()).equals(want)) kind = k;
        Npc n = dark.ai.People.make(g, kind, x, z, level);
        if (n == null) return null;
        spawned.add(n.id);
        g.state.commit("ConsoleSpawned", g.player.id, n.id, n.homeJurisdiction, 0, n.title);
        return n;
    }

    /** Back to where a new character wakes on the map being played. */
    private void toStart() {
        var m = rpg.world.WorldMap.active();
        g.teleport(g.player, m.spawnX, rpg.world.Ground.at(m.spawnX, m.spawnZ), m.spawnZ);
    }

    /** Text onto the system clipboard. */
    static boolean copy(String text) {
        // on Windows the clip tool (starting the desktop toolkit inside the game's window costs a hitch), else the toolkit
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) try {
            Process p = new ProcessBuilder("clip").redirectErrorStream(true).start();
            try (var o = p.getOutputStream()) { o.write(text.getBytes(java.nio.charset.StandardCharsets.US_ASCII)); }
            if (p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() == 0) return true;
        } catch (Exception ignored) { }
        try {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text), null);
            return true;
        } catch (Throwable t) { return false; }
    }

    /** The places 'goto' knows on the map being played. */
    static Map<String, float[]> places() {
        // every one of the city's places, by its id (goto police, goto hospital, goto park_north ...), and the woods
        Map<String, float[]> spots = new LinkedHashMap<>();
        var m = rpg.world.WorldMap.active();
        spots.put("start", new float[]{m.spawnX, m.spawnZ});
        for (var pl : dark.world.DevCity.PLACES) spots.put(norm(pl.id), new float[]{pl.cx(), pl.cz()});
        spots.put("westwoods", new float[]{24.5f, 236f}); spots.put("eastwoods", new float[]{470.5f, 100f}); spots.put("meadow", new float[]{474.5f, 360.5f});
        return spots;
    }

    // ------------------------------------------------------------------ items by id or name
    /** The item meant: by id, by name, with case, spaces and underscores ignored; a near miss suggests the closest. */
    ItemDef item(String text) {
        String want = norm(text);
        for (ItemDef d : Items.all()) if (norm(d.id).equals(want) || norm(d.name).equals(want)) return d;
        List<ItemDef> hits = new ArrayList<>();
        for (ItemDef d : Items.all()) if (norm(d.id).contains(want) || norm(d.name).contains(want)) hits.add(d);
        if (hits.size() == 1) return hits.get(0);
        if (hits.isEmpty()) {
            ItemDef best = null; int bd = Integer.MAX_VALUE;
            for (ItemDef d : Items.all()) { int dd = DevConsole.distance(norm(d.id), want); if (dd < bd) { bd = dd; best = d; } }
            print("give: no item '" + text + "'" + (best != null ? " - did you mean " + best.id + "?" : ""), ERR);
            return null;
        }
        StringBuilder sb = new StringBuilder("give: '" + text + "' could be ");
        for (int i = 0; i < Math.min(8, hits.size()); i++) sb.append(i == 0 ? "" : ", ").append(hits.get(i).id);
        print(sb.append(hits.size() > 8 ? " ..." : "").toString(), WARN);
        return null;
    }

    private void give(ItemDef d, int n) {
        // a stackable goes as one stack; anything else one at a time (what does not fit is at your feet)
        if (d.stackable) g.give(g.player, d, n);
        else for (int i = 0; i < n; i++) g.give(g.player, d, 1);
        print("Gave " + n + " x " + d.name + " (" + d.id + ")", GOOD);
    }

    private static String norm(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[\\s_\\-']", ""); }

    // ------------------------------------------------------------------ drawing (only while it is shown)
    public void draw(Ui2D ui, int w, int h, float dt) {
        slide += ((core.open ? 1 : 0) - slide) * Math.min(1, dt * 14);
        if (slide < 0.01f) return;
        float ch = h * 0.46f, top = -ch * (1 - slide);
        ui.rect(0, top, w, ch, 0xE6101216);
        ui.rect(0, top + ch - 2, w, 2, 0xFF3A4048);
        float lh = 16, y = top + ch - 34 - lh;
        String ft = core.get("console_filter").value.toLowerCase(Locale.ROOT);
        var it = core.newestFirst();
        for (int skip = 0; skip < core.scroll() && it.hasNext(); skip++) it.next();
        while (it.hasNext() && y > top + 4) {
            DevConsole.Line l = it.next();
            if (!ft.isEmpty() && !l.text().toLowerCase(Locale.ROOT).contains(ft)) continue;
            ui.text(l.text(), 12, y, 13, l.color());
            y -= lh;
        }
        if (core.scroll() > 0) ui.text("^ ^ ^  (" + core.scroll() + " lines below)  ^ ^ ^", w / 2f - 90, top + ch - 50, 11, DIM);
        // the prompt, with a blinking caret, and the completions under it
        float py = top + ch - 26;
        ui.rect(8, py - 3, w - 16, 22, 0xFF1C2026);
        boolean caret = (System.nanoTime() / 500_000_000L) % 2 == 0;
        ui.text("] " + core.inputText() + (caret ? "_" : ""), 14, py, 14, TEXT);
        List<String> m = core.matches();
        if (!m.isEmpty() && core.open) {
            float my = top + ch + 4;
            int n = Math.min(10, m.size());
            ui.rect(14, my, 420, n * 17 + 6, 0xF0181B20);
            for (int i = 0; i < n; i++) {
                String nm = m.get(i);
                var v = core.get(nm);
                ui.text(nm + (v != null && core.isVar(nm) ? "  " + v.value : ""), 20, my + 3 + i * 17, 13, v != null ? ECHO : TEXT);
            }
        }
    }

    /** The living body nearest the middle of the view (within a few degrees), out to a range: anyone, any animal. */
    private Actor sighted(float range) {
        float yaw = g.controller.camYaw, pitch = g.controller.camPitch;
        float dx = (float) (-Math.sin(yaw) * Math.cos(pitch)), dy = (float) Math.sin(pitch), dz = (float) (-Math.cos(yaw) * Math.cos(pitch));
        Actor best = null; float bestCos = 0.985f;
        for (Actor v : g.actors()) {
            if (v == g.player || !v.alive || v.dummy) continue;
            float rx = v.x - g.player.x, ry = v.chestY() - g.player.eyeY(), rz = v.z - g.player.z, d = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (d < 0.01f || d > range) continue;
            float c = (rx * dx + ry * dy + rz * dz) / d;
            if (c > bestCos) { bestCos = c; best = v; }
        }
        return best;
    }

}
