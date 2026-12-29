package rpg;

import astratto.util.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import rpg.actor.Actor;
import rpg.actor.Appearance;
import rpg.ai.Memory;
import rpg.ai.Npc;
import rpg.interact.WorldObject;
import rpg.item.ItemIO;
import rpg.objects.Container;
import rpg.objects.Fire;
import rpg.objects.GroundItem;
import rpg.state.DomainEvent;
import rpg.world.Places;

/**
 * A save is a list of facts and what they changed, not a photo of a paused simulation. It holds the player, the city's
 * records (money, cases, leases, jobs, grudges) and whatever differs from the world as it was built (WorldBaseline).
 * Routes, errands, seats and half-finished thoughts are thrown the hell away: a load rebuilds the world, puts those
 * facts back on it and has the clock decide where everybody is (City.repopulate).
 * <p>
 * Units of a thing that gets rebuilt stay out of the saved item ledger and are counted back in as they reappear, so the
 * books still balance and an actual leak still shows up as one.
 */
public final class SaveSystem {
    public static final int SCHEMA = 2;
    /** The old snapshot format: everyone and everything written out in full. Still loads, through the same door. */
    private static final int SNAPSHOT = 1;
    /** What a save written before saves carried their version is taken to be from: the minor line in which they began to. */
    public static final String UNSTAMPED = "Alpha 0.3.0";

    /**
     * a version's line: its major and minor numbers - "Alpha
     * 0.3.7" is of line 0.3. Every release that raises the minor number (0.X.0) starts a new line, and a save belongs
     * to the line it was made in: patches within a line (0.3.6, 0.3.7) read each other's saves, a new line reads none
     * of the old. {major, minor}, or null for something that is no version.
     */
    public static int[] line(String version) {
        if (version == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\.(\\d+)(?:\\.\\d+)?").matcher(version);
        return m.find() ? new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))} : null;
    }
    /** Whether a save made in one version can be played in another: only within the same line. */
    /** The map's margin of open ground (its layout's stamp): none on DevCity's map. */
    private static int worldMargin() { return 0; }

    public static boolean compatible(String saved, String running) {
        int[] a = line(saved == null || saved.isBlank() ? UNSTAMPED : saved), b = line(running);
        return a != null && b != null && a[0] == b[0] && a[1] == b[1];
    }
    /** "0.3" for "Alpha 0.3.7": how a line is named to the player. */
    public static String lineName(String version) { int[] l = line(version == null || version.isBlank() ? UNSTAMPED : version); return l == null ? "an unknown version" : l[0] + "." + l[1]; }
    private final Rpg g;

    public SaveSystem(Rpg g) { this.g = g; }

    public static Path slot(String name) { return Path.of("saves", name + ".json"); }

    /** The player asking for a save: no, while somebody has their hands on them. Leaving the game saves regardless. */
    public boolean manual(Path file) {
        String why = g.city.saveBlocked();
        if (why != null) { g.chat.warn(why); return false; }
        return save(file);
    }

    public boolean save(Path file) {
        // a death still playing out is seen through first: the grave made, the player awake at the graveyard
        if (g.death.active) g.death.proceed();
        // an arrow or bolt in flight when the game is saved comes down where it is (a save keeps no flights): its ammunition
        // is on the ground in the save, as it would be a moment later, instead of gone from the world
        g.carrying.dropAll();g.waterContacts.reset();
        for (Actor actor : g.actors()) { g.traversal.cancel(actor); if(!(actor instanceof rpg.animal.Animal))g.reactions.cancel(actor); }
        g.combat.landAll();
        Map<String, Object> root = new HashMap<>();
        root.put("schema", SCHEMA);
        if (g.gore != null && g.gore.water.active()) root.put("bloodWater",g.gore.water.save());
        root.put("version", Main.VERSION);
        // the map the game was played on: a save belongs to its world (the large map's, or the legacy test map's)
        root.put("map", g.map.id);
        root.put("worldMargin", worldMargin());
        root.put("revision", g.state.revision);
        // the world state's bookkeeping
        Map<String, Object> st = new HashMap<>();
        List<Object> c = new ArrayList<>(); for (long v : g.state.counters()) c.add(v);
        st.put("counters", c);
        st.put("minutes", g.state.minutes);
        st.put("calendar", g.state.cal().save());
        var names=new HashMap<String,Object>();g.rememberedNames.forEach((id,name)->names.put(Long.toString(id),name));st.put("names",names);
        List<Object> log = new ArrayList<>();
        List<DomainEvent> events = g.state.all();
        for (DomainEvent e : events.subList(Math.max(0, events.size() - 300), events.size())) {
            Map<String, Object> m = new HashMap<>();
            m.put("id", e.id()); m.put("tick", e.tick()); m.put("min", e.gameMinutes()); m.put("rev", e.revision()); m.put("type", e.type());
            m.put("actor", e.actor()); m.put("subject", e.subject()); m.put("jur", e.jurisdiction()); m.put("cause", e.cause()); m.put("payload", e.payload());
            log.add(m);
        }
        st.put("log", log);
        root.put("state", st);
        root.put("player", player());
        Map<String, Long> rebuilt = new HashMap<>();   // units a load makes again, or that were litter: not in this save's ledger
        var bodies = WorldBaseline.recent(g.npcs.stream().filter(n -> !n.alive && n.corpse != 0).toList(), n -> n.corpse, g.city::bodyMatters, WorldBaseline.BODIES);
        List<Object> people = new ArrayList<>();
        for (Npc n : g.npcs) { g.loadingStep(); var m = person(n, bodies.contains(n), rebuilt); if (m != null) people.add(m); }
        root.put("people", people);
        var loose = WorldBaseline.recent(g.objects.everything().stream().filter(o -> o instanceof GroundItem && !o.removed && !Ids.fixture(o.id)).map(o -> (GroundItem) o).toList(),
                o -> o.id, this::worthKeeping, WorldBaseline.LOOSE_ITEMS);
        List<Object> objs = new ArrayList<>();
        for (WorldObject o : g.objects.everything()) {
            if(o instanceof rpg.world.Foliage.Patch)continue;
            if (o.def.equals("cargo")) continue;   // the economy saves its crates
            if (!Ids.fixture(o.id) && o.removed) continue;
            if (o instanceof GroundItem gi && !Ids.fixture(o.id) && !loose.contains(gi)
                    || o instanceof rpg.objects.Corpse stiff && g.actor(stiff.body) instanceof Npc dead && !dead.alive && !bodies.contains(dead)) { WorldBaseline.count(o, rebuilt); continue; }
            Map<String, Object> m = o.save();
            // a fixture nobody touched is built again with the world
            if (Ids.fixture(o.id) && m.equals(g.baseline.fixture(o.id))) { WorldBaseline.count(o, rebuilt); continue; }
            m.put("id", o.id); m.put("def", o.def); m.put("kind", o.getClass().getSimpleName());
            if (o instanceof Container ct) {
                m.put("x", ct.x); m.put("y", ct.y); m.put("z", ct.z); m.put("name", ct.name); m.put("ckind", ct.kind); m.put("ownerOnly", ct.ownerOnly);
            }
            if (o instanceof rpg.objects.Corpse cp) m.put("body", cp.body);
            objs.add(m);
        }
        root.put("objects", objs);
        Map<String, Object> led = new HashMap<>();
        for (var e : g.state.ledger().entrySet()) led.put(e.getKey(), e.getValue() - rebuilt.getOrDefault(e.getKey(), 0L));
        for (var e : rebuilt.entrySet()) led.putIfAbsent(e.getKey(), -e.getValue());   // (held but never minted: a leak, and it stays one)
        st.put("ledger", led);
        // the city's own systems (money, jobs, rent, services) are saved whole in their own record
        root.put("city", g.city.save());
        root.put("repairs", g.repairs.save());
        root.put("wreckage", g.wreckage.save());
        root.put("animals", g.animals.save());
        root.put("law", g.law.save());
        root.put("chemistry", g.chemistry.save());root.put("foliage",g.foliage.save());root.put("farming",g.farming.save());if(g.fishery!=null)root.put("fishery",g.fishery.save());
        root.put("timeSystem",g.timeSystem.save());
        if (g.weatherSystem != null) root.put("weatherCycle", g.weatherSystem.save());
        root.put("creatures", g.creatures.save());
        root.put("explored", g.explored.save());
        root.put("invariants", g.invariants.save());
        // the character apart from the world, readable by any later version (CharacterRecord)
        Map<String, Object> character = CharacterRecord.capture(g);
        root.put("character", character);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            replace(file, Json.write(root));
            replace(CharacterRecord.besides(file), Json.write(character));
            g.state.commit("GameSaved", g.player.id, 0, null, 0, file.toString() + " at revision " + g.state.revision);
            return true;
        } catch (IOException e) {
            g.chat.warn("Could not save: " + e.getMessage());
            return false;
        }
    }

    /** A character brought into this world from another version's (or another world's) save, set down at the map's spawn. */
    public boolean carryOver(Map<String, Object> rec, String from) {
        List<String> notes = CharacterRecord.apply(g, rec);
        var m = rpg.world.WorldMap.active();
        g.teleport(g.player, m.spawnX, rpg.world.WorldMap.standY(m.spawnX, m.spawnZ), m.spawnZ);
        g.controller.snapTo(m.spawnYaw);
        g.chat.add("Your character was carried over from " + from + "; the world begins anew around you.", Chat.Kind.GAME);
        for (String n : notes) g.chat.warn("Carried over: " + n);
        g.state.commit("CharacterCarriedOver", g.player.id, 0, null, 0, g.player.name + " from " + from + (notes.isEmpty() ? "" : " (" + notes.size() + " notes)"));
        return true;
    }

    /** The last good save, kept beside the new one. */
    public static Path backup(Path file) { return file.resolveSibling(file.getFileName() + ".bak"); }
    /** Written next door and swapped in: a crash halfway through a write costs nobody their game. */
    private static void replace(Path file, String text) throws IOException {
        Path fresh = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(fresh, text, StandardCharsets.UTF_8);
        if (Files.exists(file)) Files.copy(file, backup(file), StandardCopyOption.REPLACE_EXISTING);
        Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private Map<String, Object> player() {
        Actor a = g.player;
        Map<String, Object> m = new HashMap<>(WorldBaseline.gear(a));
        m.put("id", a.id); m.put("name", a.name); m.put("alive", a.alive);
        m.put("x", a.x); m.put("y", a.y); m.put("z", a.z); m.put("yaw", a.yaw);
        m.put("hp", a.hp); m.put("stamina", a.stamina);
        List<Object> xp = new ArrayList<>(); for (long v : a.skills.raw()) xp.add(v);
        m.put("xp", xp);
        List<Object> look = new ArrayList<>(); for (int v : a.look.toArray()) look.add(v);
        m.put("look", look);
        m.put("injuries",a.injuries.save()); m.put("charred",a.charred); m.put("eatenMinutes",a.eatenMinutes);
        if (g.gore != null) g.gore.saveInjuries(a,m);
        return m;
    }

    /** Loose things a save never sweeps up: yours, stolen, or something that puts holes in people. */
    private boolean worthKeeping(GroundItem o) {
        var slot = o.stack.def.slot;
        return o.stack.stolen || o.stack.unpaid != null || o.stack.owner == Ids.PLAYER || slot == rpg.item.ItemDef.Slot.MAIN || slot == rpg.item.ItemDef.Slot.OFF || g.city.market.commodity(o.stack.def);
    }

    /**
     * What has happened to somebody that they'd still carry tomorrow, or null when the answer is nothing. Where they were
     * and what they were up to is not in here unless something is holding them to it (City.hold).
     */
    private Map<String, Object> person(Npc n, boolean body, Map<String, Long> rebuilt) {
        var issued = g.baseline.person(n.id);
        Map<String, Object> m = new HashMap<>(), gear = WorldBaseline.gear(n);
        if (!n.alive && !body) { WorldBaseline.count(n, rebuilt); m.put("inv", List.of()); m.put("invW", n.inv.w); m.put("eq", List.of()); }   // the body's gone and what was on it went too
        else if (n.alive && issued != null && gear.equals(issued.gear())) WorldBaseline.count(n, rebuilt);
        else m.putAll(gear);
        if (issued == null || !java.util.Arrays.equals(n.skills.raw(), issued.xp())) { List<Object> xp = new ArrayList<>(); for (long v : n.skills.raw()) xp.add(v); m.put("xp", xp); }
        if (n.profession != null && (issued == null || n.profession != issued.profession())) m.put("profession", n.profession.name());
        if (!n.alive) {
            m.put("alive", false); m.put("x", n.x); m.put("y", n.y); m.put("z", n.z); m.put("yaw", n.yaw);
            // a body lies as it lay: its points, so a load puts it back on the ground (never standing up to fall again)
            var rd = body && n.ragdoll != 0 ? g.lastBodies.ragdoll(n.ragdoll) : null;
            if (rd != null) { List<Object> pose = new ArrayList<>(); for (float v : rd.p) pose.add((double) v); m.put("pose", pose); }
        } else {
            if (n.hp < n.maxHp() - 0.01f) m.put("hp", n.hp);
            String hold = g.city.hold(n);
            if (hold != null) { m.put("held", hold); m.put("x", n.x); m.put("y", n.y); m.put("z", n.z); m.put("yaw", n.yaw); }
        }
        if (n.alive || body) {
            var hurt = n.injuries.save();
            if (!hurt.isEmpty()) m.put("injuries", hurt);
            if (n.charred > 0) m.put("charred", n.charred);
            if (g.gore != null) g.gore.saveInjuries(n, m);
        }
        if (n.arrestedUntil > g.state.minutes) { m.put("arrested", n.arrestedUntil); m.put("arrestJur", n.arrestJurisdiction); }
        if (n.knowsPlayer) m.put("knows", true);
        if (n.talkedDay >= 0) m.put("talked", n.talkedDay);
        if (n.companionOf != 0) { m.put("companionOf", n.companionOf); m.put("order", n.order.name()); m.put("orderX", n.orderX); m.put("orderZ", n.orderZ); m.put("homeTeam", n.homeTeam); }
        List<Object> mem = new ArrayList<>();
        for (Memory x : g.city.keepsake(n)) mem.add(x.save());
        if (!mem.isEmpty()) m.put("memories", mem);
        if (m.isEmpty()) return null;
        m.put("id", n.id);
        return m;
    }

    @SuppressWarnings("unchecked")
    public boolean load(Path file) {
        g.carrying.dropAll();
        for (Actor actor : g.actors()) { g.falling.reset(actor);g.traversal.cancel(actor); if(!(actor instanceof rpg.animal.Animal))g.reactions.cancel(actor); }
        Map<String, Object> root;
        try { root = Json.parseObject(Files.readString(file, StandardCharsets.UTF_8)); }
        catch (IOException | RuntimeException e) {
            // the file's fucked: the one before it is right there
            try { root = Json.parseObject(Files.readString(backup(file), StandardCharsets.UTF_8)); g.chat.warn("That save was damaged. Loaded the one before it."); }
            catch (IOException | RuntimeException none) { g.chat.warn("Could not load " + file + ": " + e.getMessage()); return false; }
        }
        int schema = Json.integer(root, "schema", 0);
        if (schema != SCHEMA && schema != SNAPSHOT) { g.chat.warn("That save is from another schema version."); return false; }
        String made = Json.str(root, "version", UNSTAMPED);
        String world = Json.str(root, "map", "");
        // a world laid out with another margin of sea round it has every place elsewhere: the character carries over
        if (!compatible(made, Main.VERSION) || !world.equals(g.map.id) || Json.integer(root, "worldMargin", 0) != worldMargin()) {
            // the world of another version (or another
            // map) does not carry over; the character does - skills, pack, worn gear, bank, quests and Honor - into this
            // world, at its spawn
            Map<String, Object> rec = CharacterRecord.fromSave(root);
            if (rec == null) { g.chat.warn("That save holds no character this version can read."); return false; }
            return carryOver(rec, compatible(made, Main.VERSION) ? "another world" : "version " + lineName(made));
        }
        g.chemistry.beforeLoad();
        g.interact.work.clear();
        g.combat.projectiles.clear();
        if (g.ui != null) g.ui.closeAll();
        Map<String, Object> st = Json.obj(root, "state");
        g.rememberedNames.clear();for(var entry:Json.obj(st,"names").entrySet())try{g.rememberName(Long.parseLong(entry.getKey()),entry.getValue().toString());}catch(NumberFormatException ignored){}
        List<Object> c = Json.list(st, "counters");
        long[] counters = new long[c.size()];
        for (int i = 0; i < counters.length; i++) counters[i] = ((Number) c.get(i)).longValue();
        g.state.loadCounters(counters);
        g.state.minutes = Json.num(st, "minutes", 480);
        @SuppressWarnings("unchecked") java.util.Map<String, Object> cal = st.get("calendar") instanceof java.util.Map<?, ?> cm ? (java.util.Map<String, Object>) cm : null;
        g.state.calendar.load(cal, g.state.minutes); g.state.minutes = g.state.calendar.totalMinutes();
        Map<String, Long> led = new HashMap<>();
        for (var e : Json.obj(st, "ledger").entrySet()) led.merge(rpg.item.Items.canonicalSavedId(e.getKey()), ((Number) e.getValue()).longValue(),Long::sum);
        g.state.loadLedger(led);
        List<DomainEvent> log = new ArrayList<>();
        for (Object o : Json.list(st, "log")) {
            Map<String, Object> m = (Map<String, Object>) o;
            log.add(new DomainEvent(Json.lng(m, "id", 0), Json.lng(m, "tick", 0), Json.num(m, "min", 0), Json.lng(m, "rev", 0), Json.str(m, "type", "?"),
                    Json.lng(m, "actor", 0), Json.lng(m, "subject", 0), Json.str(m, "jur", null), Json.lng(m, "cause", 0), Json.str(m, "payload", "")));
        }
        g.state.loadLog(log);
        // the player
        Map<String, Object> pm = Json.obj(root, "player");
        applyPlayer(pm);
        if (g.gore != null) g.gore.water.load(Json.list(root,"bloodWater"));
        g.player.alive = Json.bool(pm, "alive", true);
        if (!g.player.alive) { g.player.alive = true; g.player.restore(); }
        g.player.diedAt = -1;
        if (root.get("city") instanceof Map) g.city.population.prepareLoad(Json.obj(Json.obj(root,"city"),"population"));
        // people: the world's own cast, then whatever the save says has happened to them. Nobody's placed yet
        Map<Long, Map<String, Object>> records = new HashMap<>();
        for (Object o : Json.list(root, schema == SNAPSHOT ? "npcs" : "people")) { var m = (Map<String, Object>) o; records.put(Json.lng(m, "id", -1), m); }
        Map<String, Long> rebuilt = new HashMap<>();
        for (Npc n : new ArrayList<>(g.npcs)) { g.loadingStep(); applyPerson(n, records.getOrDefault(n.id, Map.of()), rebuilt); }
        // objects: fixtures by id; things made in play recreated
        g.objects.everything().removeIf(o -> !Ids.fixture(o.id) && !o.def.equals("cargo"));
        java.util.Set<Long> touched = new java.util.HashSet<>();
        for (Object o : Json.list(root, "objects")) {
            Map<String, Object> m = (Map<String, Object>) o;
            long id = Json.lng(m, "id", 0);
            if (Ids.fixture(id)) { WorldObject w = g.objects.get(id); if (w != null) { w.load(g, m); touched.add(id); } continue; }
            String kind = Json.str(m, "kind", "");
            float x = (float) Json.num(m, "x", 0), y = (float) Json.num(m, "y", 0), z = (float) Json.num(m, "z", 0);
            switch (kind) {
                case "GroundItem" -> { var s = ItemIO.stack(m.get("stack")); if (s != null) g.objects.add(new GroundItem(id, s, x, y, z)).restorePose(m); }
                case "Fire" -> g.objects.add(new Fire(id, x, y, z, Json.num(m, "outAt", 0), Json.lng(m, "owner", 0))).load(g,m);
                case "FishingNet" -> {
                    var net=g.objects.add(new rpg.objects.FishingNet(id,Json.lng(m,"owner",0),Json.lng(m,"source",0),x,y,z,Json.num(m,"nextCatch",g.state.minutes+4)));net.load(g,m);
                }
                case "Trap" -> {
                    var trap=g.objects.add(new rpg.objects.Trap(id,Json.lng(m,"owner",0),x,y,z));trap.load(g,m);
                }
                case "Container", "Corpse" -> {
                    long body = Json.lng(m, "body", 0);
                    Container ct = body != 0 && g.actor(body) instanceof Npc deadActor && !deadActor.alive
                            ? g.objects.add(new rpg.objects.Corpse(id, g.actor(body).name, body, x, y, z, Json.lng(m, "owner", 0)))
                            : g.objects.add(new Container(id, Json.str(m, "def", "chest"), Json.str(m, "name", "Chest"), Json.str(m, "ckind", "chest"), x, y, z, Json.integer(m, "gridCells", 28), Json.lng(m, "owner", 0)));
                    if (ct instanceof rpg.objects.Corpse cp && g.actor(body) instanceof rpg.ai.Npc dead) dead.corpse = cp.id;
                    ct.ownerOnly = Json.bool(m, "ownerOnly", false);
                    ct.load(g, m);
                }
                default -> { }
            }
        }
        // a fixture the save doesn't mention is as it was built
        for (WorldObject w : new ArrayList<>(g.objects.everything())) {
            if (!Ids.fixture(w.id) || touched.contains(w.id)) continue;
            var built = g.baseline.fixture(w.id);
            if (built != null && !w.save().equals(built)) w.load(g, built);
            WorldBaseline.count(w, rebuilt);
        }
        // what was rebuilt goes back on the books before the city starts minting and burning on its own account
        var books = g.state.ledger(); rebuilt.forEach((id, units) -> books.merge(id, units, Long::sum)); g.state.loadLedger(books);
        for (Npc dead : g.npcs) if (!dead.alive && dead.corpse == 0 && dead.ragdoll != 0) { g.game.commands().release(dead.ragdoll); dead.ragdoll = 0; }
        g.repairs.load(Json.list(root, "repairs"));
        g.wreckage.load(Json.obj(root, "wreckage"));
        for (var e : spilled) { Actor a = e.getKey(); g.objects.drop(e.getValue(), a.x, a.y + .1f, a.z); }
        if (!spilled.isEmpty()) System.out.println("[Save] " + spilled.size() + " things didn't fit the new pockets, put on the floor"); spilled.clear();
        g.animals.load(Json.obj(root, "animals"));
        g.city.life.scenarios.reset();
        g.law.load(Json.obj(root, "law"));
        g.chemistry.load(Json.list(root, "chemistry"));g.foliage.load(Json.obj(root,"foliage"));g.farming.load(Json.obj(root,"farming"));if(g.fishery!=null)g.fishery.load(Json.obj(root,"fishery"));g.traps.afterLoad();
        g.timeSystem.load(Json.obj(root,"timeSystem"));
        if (g.weatherSystem == null) g.weatherSystem = new rpg.world.WeatherSystem(g);
        g.weatherSystem.load(Json.obj(root, "weatherCycle"));
        if (g.ai != null) g.ai.grief.loaded();   // the hearths by who lives where now
        g.creatures.load(Json.obj(root, "creatures"));
        g.explored.load(root.get("explored") instanceof Map ? Json.obj(root, "explored") : null);
        g.invariants.load(Json.obj(root, "invariants"));
        if (root.get("city") instanceof Map) g.city.load(Json.obj(root, "city"));
        g.city.life.onlookers.forget(); g.city.life.motives.forget(); g.city.life.drives.forget(); g.city.life.space.forget(); g.city.life.quarrels.forget(); g.city.life.aid.forget(); g.city.life.lost.forget(); g.city.life.wary.forget(); g.city.life.reactions.forget(); g.city.alarm.shock.forget();
        if (root.get("city") instanceof Map) g.city.population.makeRoom(root);
        g.city.repopulate();
        g.ai.syncAbstractClock();
        g.mapDirty = true;
        g.mapColumns.clear();   // (a load redraws the whole map)
        g.restoreWorld("loaded");
        g.state.commit("GameLoaded", g.player.id, 0, null, 0, file + " (saved at revision " + Json.lng(root, "revision", 0) + ")");
        return true;
    }

    /** Pockets got smaller since that save: what don't fit is on the floor by whoever had it. */
    private final List<Map.Entry<Actor, rpg.item.ItemStack>> spilled = new ArrayList<>();
    private static long[] xp(Map<String, Object> m) {
        List<Object> xp = Json.list(m, "xp");
        long[] v = new long[xp.size()];
        for (int i = 0; i < v.length; i++) v[i] = ((Number) xp.get(i)).longValue();
        return v;
    }
    private void applyGear(Actor a, Map<String, Object> m) {
        var carried = Json.list(m, "inv");
        if (Json.integer(m, "invW", 10) != a.inv.w) carried = ItemIO.loose(carried);
        ItemIO.homeless.clear();
        ItemIO.inventory(a.inv, carried);
        ItemIO.equipment(a.eq, Json.list(m, "eq"));
        for (var s : ItemIO.homeless) if (!a.store(s)) spilled.add(java.util.Map.entry(a, s));
        ItemIO.homeless.clear();
        ItemIO.lodged(a.stuck, Json.list(m, "lodged"), g.time);
    }
    private void applyWounds(Actor a, Map<String, Object> m) {
        a.hp = (float) Json.num(m, "hp", a.maxHp()); a.stamina = (float) Json.num(m, "stamina", a.maxStamina());
        a.cs.cancel(); a.cs.staggered = 0;
        a.injuries.load(Json.list(m,"injuries"));a.charred=(float)Json.num(m,"charred",0);a.burnSince=-1;a.rollContact=0;
        if (g.gore != null) g.gore.loadInjuries(a,m);
        a.eatenMinutes=(float)Json.num(m,"eatenMinutes",0);
    }

    private void applyPlayer(Map<String, Object> m) {
        Actor a = g.player;
        a.x = (float) Json.num(m, "x", a.x); a.y = (float) Json.num(m, "y", a.y); a.z = (float) Json.num(m, "z", a.z); a.yaw = (float) Json.num(m, "yaw", 0);
        a.skills.load(xp(m));
        applyGear(a, m);
        List<Object> look = Json.list(m, "look");
        if (look != null) { int[] l = new int[look.size()]; for (int i = 0; i < l.length; i++) l[i] = ((Number) look.get(i)).intValue(); a.look = Appearance.fromArray(l); }
        applyWounds(a, m);
    }

    /** One person from their record: whatever it leaves out is as the world made them, whatever they were doing is gone. */
    @SuppressWarnings("unchecked")
    private void applyPerson(Npc n, Map<String, Object> m, Map<String, Long> rebuilt) {
        var issued = g.baseline.person(n.id);
        if (n.alive && n.loaded) g.ai.despawnBody(n);
        if (n.ragdoll != 0) { g.game.commands().release(n.ragdoll); n.ragdoll = 0; }
        n.corpse = 0;
        n.forget();
        if (n.routine != null) n.routine.forget();
        g.ai.brain.resetJob(n);
        n.routeBook.load(List.of(), g.time);
        if (m.containsKey("x")) { n.x = (float) Json.num(m, "x", n.x); n.y = (float) Json.num(m, "y", n.y); n.z = (float) Json.num(m, "z", n.z); n.yaw = (float) Json.num(m, "yaw", 0); }
        if (m.containsKey("xp")) n.skills.load(xp(m)); else if (issued != null) n.skills.load(issued.xp());
        if (m.containsKey("inv")) applyGear(n, m);
        else {
            if (issued != null && !WorldBaseline.gear(n).equals(issued.gear())) applyGear(n, issued.gear());
            WorldBaseline.count(n, rebuilt);
        }
        applyWounds(n, m);
        if (m.containsKey("profession")) try { rpg.ai.Profession.valueOf(Json.str(m,"profession","")).assign(n); } catch(IllegalArgumentException invalid) { g.chat.warn("Ignored incompatible saved occupation for "+n.name); }
        else if (issued != null && issued.profession() != null && n.profession != issued.profession()) issued.profession().assign(n);
        n.companionOf = Json.lng(m, "companionOf", 0);
        if (n.companionOf != 0) {
            n.orderX = (float) Json.num(m, "orderX", n.x); n.orderZ = (float) Json.num(m, "orderZ", n.z);
            try { n.order = rpg.ai.Companions.Order.valueOf(Json.str(m, "order", "FOLLOW")); } catch (IllegalArgumentException bad) { n.order = rpg.ai.Companions.Order.FOLLOW; }
            n.homeTeam = Json.integer(m, "homeTeam", n.team); if (n.homeTeam == 0) n.homeTeam = n.team;   // David: nought is what the old bug wrote down, nobody lives on that side
            n.team = g.player.team; n.companionSince = g.time + n.id * 1e-6;
        }
        n.arrestedUntil = Json.num(m, "arrested", -1); n.arrestJurisdiction = Json.str(m, "arrestJur", Places.jurisdiction(n.x, n.z));
        n.knowsPlayer = Json.bool(m, "knows", false); n.talkedDay = Json.integer(m, "talked", -1);
        n.memories.clear();
        for (Object x : Json.list(m, "memories")) n.remember(Memory.load((Map<String, Object>) x), Npc.MEMORIES);
        n.alive = Json.bool(m, "alive", true);
        n.diedAt = -1;
        if (n.alive) {
            // a street appearance is the census's business (Population); everyone else in town has a body
            n.loaded = !g.city.population.visitors.containsKey(n.id);
            n.offstage = !n.loaded;
            if (n.loaded) g.ai.spawnBody(n);
            return;
        }
        n.loaded = true; n.offstage = false;
        n.diedAt = g.time;
        n.ragdoll = g.game.reserve(astratto.bridge.AstrattoNative.KIND_RAGDOLL);
        g.game.commands().ragdollCreate(n.ragdoll, n.ragdollScale(), n.sydneyProfile(), astratto.bridge.AstrattoNative.RAGDOLL_ACTIVE, n.x, rpg.world.Ground.at(n.x, n.z), n.z, n.yaw, 0, 0, 0);
        g.ai.afloat(n);
        List<Object> pose = Json.list(m, "pose");
        if (pose != null && pose.size() == astratto.bridge.AstrattoNative.RD_PARTICLES * 3) {
            float[] p = new float[pose.size()];
            for (int i = 0; i < p.length; i++) p[i] = ((Number) pose.get(i)).floatValue();
            n.posePts=p; n.poseAt=g.time;
            g.game.commands().ragdollPose(n.ragdoll, 0, 0, 0, p);
        }
        g.game.commands().ragdollControl(n.ragdoll, astratto.bridge.AstrattoNative.CONTROL_DIE, 1);
        if (g.gore != null) g.gore.limbsToBody(n);
    }
}
