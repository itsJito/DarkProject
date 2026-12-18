package rpg;

import astratto.util.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import rpg.actor.Actor;
import rpg.actor.Appearance;
import rpg.ai.Brain;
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
 * Save and load (invariant 7): ids, ownership, items, XP, NPC memory and life, quest facts and failure reasons,
 * shipments, bounties, node and door states, fires, the clock and the event log all survive. Fixtures are rebuilt by
 * id and given their saved state; things made in play are recreated from the save. The schema is versioned.
 */
public final class SaveSystem {
    public static final int SCHEMA = 1;
    /** What a save written before saves carried their version is taken to be from: the minor line in which they began to. */
    public static final String UNSTAMPED = "Alpha 0.3.0";

    /**
     * (0.3.7, gamefixes: minor versions do not carry saves over) a version's line: its major and minor numbers - "Alpha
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
    /** (0.4.6) The map's margin of open ground (its layout's stamp): none on DevCity's map. */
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
        // (0.4.0) the map the game was played on: a save belongs to its world (the large map's, or the legacy test map's)
        root.put("map", g.map.id);
        root.put("worldMargin", worldMargin());
        root.put("npcTraversalProfiles", 1);
        root.put("revision", g.state.revision);
        // the world state's bookkeeping
        Map<String, Object> st = new HashMap<>();
        List<Object> c = new ArrayList<>(); for (long v : g.state.counters()) c.add(v);
        st.put("counters", c);
        st.put("minutes", g.state.minutes);
        st.put("calendar", g.state.cal().save());
        Map<String, Object> led = new HashMap<>(); for (var e : g.state.ledger().entrySet()) led.put(e.getKey(), e.getValue());
        st.put("ledger", led);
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
        root.put("player", actor(g.player));
        List<Object> npcs = new ArrayList<>();
        for (Npc n : g.npcs) {
            Map<String, Object> m = actor(n);
            m.put("loaded", n.loaded); m.put("offstage", n.offstage); m.put("hunger", (double) n.hunger); m.put("fatigue", (double) n.fatigue); m.put("social", (double) n.social);
            if (n.profession != null) m.put("profession",n.profession.name()); m.put("dutyTarget",n.dutyTarget); m.put("dutyPhase",n.dutyPhase); m.put("dutyX",n.dutyX); m.put("dutyZ",n.dutyZ); m.put("dutyLeft",Math.max(0,n.dutyUntil-g.time));
            m.put("arrested", n.arrestedUntil); m.put("arrestJur", n.arrestJurisdiction); m.put("patrol", n.patrolIndex);
            if (n.playerSighting != null) {
                var sight = n.playerSighting;
                m.put("playerSighting", Map.of("witness", sight.witness(), "x", sight.x(), "z", sight.z(), "vx", sight.vx(), "vz", sight.vz(), "age", g.time - sight.at()));
            }
            List<Object> mem = new ArrayList<>(); for (Memory x : n.memories) mem.add(x.save());
            m.put("memories", mem);
            m.put("routes",n.routeBook.save(g.time));
            // a body lies as it lay: its fifteen points, so a load puts it back on the ground (never standing up to fall again)
            var rd = !n.alive && n.ragdoll != 0 ? g.lastBodies.ragdoll(n.ragdoll) : null;
            if (rd != null) { List<Object> pose = new ArrayList<>(); for (float v : rd.p) pose.add((double) v); m.put("pose", pose); }
            npcs.add(m);
        }
        root.put("npcs", npcs);
        List<Object> objs = new ArrayList<>();
        for (WorldObject o : g.objects.everything()) {
            if(o instanceof rpg.world.Foliage.Patch)continue;
            if (o.def.equals("cargo")) continue;   // the economy saves its crates
            if (!Ids.fixture(o.id) && o.removed) continue;
            Map<String, Object> m = o.save();
            m.put("id", o.id); m.put("def", o.def); m.put("kind", o.getClass().getSimpleName());
            if (o instanceof Container ct) {
                m.put("x", ct.x); m.put("y", ct.y); m.put("z", ct.z); m.put("name", ct.name); m.put("ckind", ct.kind); m.put("ownerOnly", ct.ownerOnly);
            }
            if (o instanceof rpg.objects.Corpse cp) m.put("body", cp.body);
            objs.add(m);
        }
        root.put("objects", objs);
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
        // (0.4.1) the character apart from the world, readable by any later version (CharacterRecord)
        Map<String, Object> character = CharacterRecord.capture(g);
        root.put("character", character);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, Json.write(root), StandardCharsets.UTF_8);
            Files.writeString(CharacterRecord.besides(file), Json.write(character), StandardCharsets.UTF_8);
            g.state.commit("GameSaved", g.player.id, 0, null, 0, file.toString() + " at revision " + g.state.revision);
            return true;
        } catch (IOException e) {
            g.chat.warn("Could not save: " + e.getMessage());
            return false;
        }
    }

    /** (0.4.1) A character brought into this world from another version's (or another world's) save, set down at the map's spawn. */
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

    private Map<String, Object> actor(Actor a) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", a.id); m.put("name", a.name); m.put("alive", a.alive);
        m.put("x", a.x); m.put("y", a.y); m.put("z", a.z); m.put("yaw", a.yaw);
        m.put("hp", a.hp); m.put("stamina", a.stamina);
        List<Object> xp = new ArrayList<>(); for (long v : a.skills.raw()) xp.add(v);
        m.put("xp", xp);
        m.put("inv", ItemIO.inventory(a.inv)); m.put("invW", a.inv.w);
        m.put("eq", ItemIO.equipment(a.eq));
        if (!a.stuck.isEmpty()) m.put("lodged", ItemIO.lodged(a.stuck));
        List<Object> look = new ArrayList<>(); for (int v : a.look.toArray()) look.add(v);
        m.put("look", look);
        m.put("injuries",a.injuries.save()); m.put("charred",a.charred); m.put("eatenMinutes",a.eatenMinutes);
        if (g.gore != null) g.gore.saveInjuries(a,m);
        // (0.3.9) a companion's bond, order and team kept
        if (a instanceof Npc c && c.companionOf != 0) { m.put("companionOf", c.companionOf); m.put("order", c.order.name()); m.put("orderX", c.orderX); m.put("orderZ", c.orderZ); m.put("orderTarget", c.orderTarget); m.put("homeTeam", c.homeTeam); }
        return m;
    }

    @SuppressWarnings("unchecked")
    public boolean load(Path file) {
        g.carrying.dropAll();
        for (Actor actor : g.actors()) { g.falling.reset(actor);g.traversal.cancel(actor); if(!(actor instanceof rpg.animal.Animal))g.reactions.cancel(actor); }
        Map<String, Object> root;
        try { root = Json.parseObject(Files.readString(file, StandardCharsets.UTF_8)); }
        catch (IOException | RuntimeException e) { g.chat.warn("Could not load " + file + ": " + e.getMessage()); return false; }
        if (Json.integer(root, "schema", 0) != SCHEMA) { g.chat.warn("That save is from another schema version."); return false; }
        String made = Json.str(root, "version", UNSTAMPED);
        String world = Json.str(root, "map", "");
        // (0.4.6) a world laid out with another margin of sea round it has every place elsewhere: the character carries over
        if (!compatible(made, Main.VERSION) || !world.equals(g.map.id) || Json.integer(root, "worldMargin", 0) != worldMargin()) {
            // (0.4.1, gamefixes: future versions read the character's data) the world of another version (or another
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
        applyActor(g.player, pm);
        if (g.gore != null) g.gore.water.load(Json.list(root,"bloodWater"));
        g.player.alive = Json.bool(pm, "alive", true);
        if (!g.player.alive) { g.player.alive = true; g.player.restore(); }
        g.player.diedAt = -1;
        g.teleport(g.player, g.player.x, g.player.y, g.player.z);
        if (root.get("city") instanceof Map) g.city.population.prepareLoad(Json.obj(Json.obj(root,"city"),"population"));
        // NPCs: life and death, bodies, minds, memories
        for (Object o : Json.list(root, "npcs")) {
            Map<String, Object> m = (Map<String, Object>) o;
            Actor a = g.actor(Json.lng(m, "id", -1));
            if (!(a instanceof Npc n)) continue;
            boolean alive = Json.bool(m, "alive", true), loaded = Json.bool(m, "loaded", true);
            if (n.alive && n.loaded) g.ai.despawnBody(n);
            if (n.ragdoll != 0) { g.game.commands().release(n.ragdoll); n.ragdoll = 0; }
            n.corpse=0;
            var sight = Json.obj(m, "playerSighting");
            n.playerSighting = sight.isEmpty() ? null :   // (0.5.0: an empty map, not null, when none was saved: a sighting at 0,0 was made up)
                    new Npc.Sighting(Json.lng(sight,"witness",0), (float)Json.num(sight,"x",0), (float)Json.num(sight,"z",0), (float)Json.num(sight,"vx",0), (float)Json.num(sight,"vz",0), g.time-Json.num(sight,"age",600));
            applyActor(n, m);
            if(m.containsKey("profession")) try { rpg.ai.Profession.valueOf(Json.str(m,"profession","")).assign(n); } catch(IllegalArgumentException invalid) { g.chat.warn("Ignored incompatible saved occupation for "+n.name); }
            g.ai.brain.resetJob(n);
            n.companionOf = Json.lng(m, "companionOf", 0); n.orderTarget = Json.lng(m, "orderTarget", 0); n.orderX = (float) Json.num(m, "orderX", n.x); n.orderZ = (float) Json.num(m, "orderZ", n.z);
            try { n.order = rpg.ai.Companions.Order.valueOf(Json.str(m, "order", "FOLLOW")); } catch (IllegalArgumentException bad) { n.order = rpg.ai.Companions.Order.FOLLOW; }
            if (n.companionOf != 0) { n.homeTeam = Json.integer(m, "homeTeam", n.team); n.team = g.player.team; n.companionSince = g.time + n.id * 1e-6; }
            n.dutyPhase=Json.integer(m,"dutyPhase",0); n.dutyTarget=Json.lng(m,"dutyTarget",0); n.dutyX=(float)Json.num(m,"dutyX",n.postX); n.dutyZ=(float)Json.num(m,"dutyZ",n.postZ); n.dutyUntil=g.time+Json.num(m,"dutyLeft",0);
            if (Json.integer(root, "npcTraversalProfiles", 0) == 0 && n.agility() == 1) n.skills.setLevel(rpg.skill.Skill.AGILITY, Npc.defaultAgility(n.role));
            n.hunger = (float) Json.num(m, "hunger", 0); n.fatigue = (float) Json.num(m, "fatigue", 0); n.social = (float) Json.num(m, "social", 0);
            n.arrestedUntil = Json.num(m, "arrested", -1); n.arrestJurisdiction = Json.str(m, "arrestJur", Places.jurisdiction(n.x, n.z)); n.patrolIndex = Json.integer(m, "patrol", 0);
            n.routeBook.load(Json.list(m,"routes"),g.time);n.navPauseUntil=0;
            n.memories.clear();
            List<Object> mem = Json.list(m, "memories");
            if (mem != null) for (Object x : mem) n.remember(Memory.load((Map<String, Object>) x), 24);
            n.goal = Brain.Goal.IDLE; n.nextThink = 0; n.fightTarget = 0; n.cs.lastAttacker = 0; n.hasGoalPos = false; n.speech = null;
            n.alive = alive;
            n.loaded = loaded;
            n.offstage = !loaded && Json.bool(m, "offstage", false);
            if (alive && loaded) g.ai.spawnBody(n);
            else if (!alive) {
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
        // objects: fixtures by id; things made in play recreated
        g.objects.everything().removeIf(o -> !Ids.fixture(o.id) && !o.def.equals("cargo"));
        for (Object o : Json.list(root, "objects")) {
            Map<String, Object> m = (Map<String, Object>) o;
            long id = Json.lng(m, "id", 0);
            if (Ids.fixture(id)) { WorldObject w = g.objects.get(id); if (w != null) w.load(g, m); continue; }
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
        for (Npc dead : g.npcs) if (!dead.alive && dead.corpse == 0 && dead.ragdoll != 0) { g.game.commands().release(dead.ragdoll); dead.ragdoll = 0; }
        g.repairs.load(Json.list(root, "repairs"));
        g.wreckage.load(Json.obj(root, "wreckage"));
        g.animals.load(Json.obj(root, "animals"));
        g.city.life.scenarios.reset();
        g.law.load(Json.obj(root, "law"));
        g.chemistry.load(Json.list(root, "chemistry"));g.foliage.load(Json.obj(root,"foliage"));g.farming.load(Json.obj(root,"farming"));if(g.fishery!=null)g.fishery.load(Json.obj(root,"fishery"));g.traps.afterLoad();
        g.timeSystem.load(Json.obj(root,"timeSystem"));
        if (g.weatherSystem == null) g.weatherSystem = new rpg.world.WeatherSystem(g);
        g.weatherSystem.load(Json.obj(root, "weatherCycle"));
        if (g.ai != null) g.ai.grief.loaded();   // (0.5.1) the hearths by who lives where now
        g.creatures.load(Json.obj(root, "creatures"));
        g.explored.load(root.get("explored") instanceof Map ? Json.obj(root, "explored") : null);
        g.invariants.load(Json.obj(root, "invariants"));
        if (root.get("city") instanceof Map) g.city.load(Json.obj(root, "city"));
        g.ai.syncAbstractClock();
        g.mapDirty = true;
        g.mapColumns.clear();   // (a load redraws the whole map)
        g.restoreWorld("loaded");
        g.state.commit("GameLoaded", g.player.id, 0, null, 0, file + " (saved at revision " + Json.lng(root, "revision", 0) + ")");
        return true;
    }

    private void applyActor(Actor a, Map<String, Object> m) {
        a.x = (float) Json.num(m, "x", a.x); a.y = (float) Json.num(m, "y", a.y); a.z = (float) Json.num(m, "z", a.z); a.yaw = (float) Json.num(m, "yaw", 0);
        List<Object> xp = Json.list(m, "xp");
        long[] v = new long[xp.size()];
        for (int i = 0; i < v.length; i++) v[i] = ((Number) xp.get(i)).longValue();
        a.skills.load(v);
        var carried = Json.list(m, "inv");
        if (Json.integer(m, "invW", 10) == 10) carried = ItemIO.transpose(carried);
        ItemIO.inventory(a.inv, carried);
        ItemIO.equipment(a.eq, Json.list(m, "eq"));
        ItemIO.lodged(a.stuck, Json.list(m, "lodged"), g.time);
        List<Object> look = Json.list(m, "look");
        // (a townsperson's look is theirs from the roster: an old save's rolled look could give a man a woman's body and cry)
        if (look != null && !(a instanceof rpg.ai.Npc)) { int[] l = new int[look.size()]; for (int i = 0; i < l.length; i++) l[i] = ((Number) look.get(i)).intValue(); a.look = Appearance.fromArray(l); }
        a.hp = (float) Json.num(m, "hp", a.maxHp()); a.stamina = (float) Json.num(m, "stamina", a.maxStamina());
        a.cs.cancel(); a.cs.staggered = 0;
        a.injuries.load(Json.list(m,"injuries"));a.charred=(float)Json.num(m,"charred",0);a.burnSince=-1;a.rollContact=0;
        if (g.gore != null) g.gore.loadInjuries(a,m);
        a.eatenMinutes=(float)Json.num(m,"eatenMinutes",0);
    }
}
