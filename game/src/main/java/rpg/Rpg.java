package rpg;

import astratto.bridge.AstrattoNative;
import astratto.bridge.Snapshots;
import astratto.game.Game;
import astratto.game.GameContext;
import astratto.game.GameModule;
import java.util.ArrayList;
import java.util.List;
import rpg.actor.Actor;
import rpg.actor.Appearance;
import rpg.actor.Player;
import rpg.actor.PlayerController;
import rpg.ai.AiSystem;
import rpg.ai.Dialogue;
import rpg.ai.Npc;
import rpg.audio.Sfx;
import rpg.combat.CombatSystem;
import rpg.interact.Interactions;
import rpg.interact.ItemActions;
import rpg.interact.WorldObject;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.law.Law;
import rpg.objects.Container;
import rpg.objects.Objects;
import rpg.render.Fx;
import rpg.state.WorldState;
import rpg.ui.Hud;
import rpg.world.Places;
import rpg.world.Voxels;

/**
 * One play session in DevCity: the authoritative world state and every system that reads and changes it, run as a
 * Java gameplay module round the engine's tick. Order each tick: the player's intent, timed work, combat, NPC minds,
 * the world's objects, the economy, then presentation; after the engine's frame, bodies and agents are read back.
 */
public final class Rpg implements GameModule {
    public final Config cfg = new Config();
    public final WorldState state = new WorldState();
    public final Chat chat = new Chat();
    public final Game game;
    public final boolean scripted;
    public Voxels vox;
    /** The map this session is played on (rpg.world.WorldMap). */
    public rpg.world.WorldMap map = rpg.world.WorldMap.active();
    public Player player;
    public PlayerController controller;
    public final Roster npcs = new Roster();
    /**
     * (0.3.9) The people: a list that counts its own changes, so the lookup by id knows when it is stale (it was only
     * rebuilt when the count changed, and a person taken out and put back - a reload's roster restored - left the lookup
     * pointing at the one taken out).
     */
    public static final class Roster extends ArrayList<Npc> { int changes() { return modCount; } }
    public final List<Actor> dummies = new ArrayList<>();
    public Objects objects;
    public Interactions interact;
    public ItemActions items;
    public CombatSystem combat;
    public rpg.combat.Reactions reactions;
    public rpg.combat.Falling falling;
    public rpg.combat.Gore gore;
    public AiSystem ai;
    public Dialogue dialogue;
    public Law law;
    /** The player's death as it plays out, before waking at the hospital or the safehouse. */
    public final PlayerDeath death = new PlayerDeath(this);
    /** A fixed review camera (eye x, y, z, then the point looked at) for acceptance screenshots; null in play. */
    public float[] reviewCam;
    /** Trying something on: nobody else gets in the mirror. */
    public boolean fitting;
    /** David: whoever wants the last word on the camera (the inventory). */
    public java.util.function.Consumer<rpg.actor.PlayerController> staged;
    public rpg.actor.Traversal traversal;
    public rpg.actor.Ladders ladders;
    public rpg.actor.BodyCarry carrying;
    public rpg.objects.Glass glass;
    /** (0.3.8) The crates, boxes, barrels and signs, and the boards of the broken ones. */
    public rpg.objects.Breakables breakables;
    /** (0.3.8) What blows have knocked off the furniture, and the pieces of it lying about. */
    public rpg.objects.Wreckage wreckage;
    public rpg.world.Chemistry chemistry;
    /** What has been broken in the city and not yet mended. */
    public rpg.world.Repairs repairs;
    /** (0.5.1) Breath seen on the cold air. */
    public rpg.actor.Breath breath;
    public rpg.actor.Soak soak;
    public rpg.objects.Flies flies;
    public rpg.world.Foliage foliage;
    public rpg.world.WaterContacts waterContacts;
    /** (0.3.4) The water system: volumes, surfaces, depths and currents; and the swimming that moves bodies through it. */
    public rpg.world.Fluids fluids;
    public rpg.actor.Swimming swimming;
    public final astratto.weather.TimeSystem timeSystem = new astratto.weather.TimeSystem();
    /** (0.4.6) Each region's weather, turning over with the hours (rpg.world.WeatherSystem). */
    public rpg.world.WeatherSystem weatherSystem;
    public Fx fx;
    public Sfx sfx;
    /** The score (set by the window's loop; null in automated runs). */
    /** (0.4.2) The place as the ear hears it (the music's mood, the ambience's level). */
    public rpg.audio.Soundscape soundscape;
    /** (0.4.7) The weather's own beds (null in scripted runs, which are silent). */
    public rpg.audio.WeatherSounds weatherSounds;
    /** (0.4.8) The rain's drops round the listener, one by one. */
    public rpg.audio.RainDrops rainDrops;
    /** (DarkProject) DevCity's own systems - money, roles, property, needs, custody, conduct - on the DevCity map (null elsewhere). */
    /** Break-ins: picking a lock, the pins, the tension and the tool. */
    public rpg.interact.Lockpicking lockpicking;
    /** The animals: pets, strays, birds and wildlife, their minds and their bodies. */
    public rpg.animal.Animals animals;
    /** Taming, training and caring for animals. */
    public rpg.skill.Creatures creatures;
    /** Riding an animal that will carry a rider. */
    public rpg.mount.Riding riding;
    /** Snares and traps set for animals. */
    public rpg.ai.Traps traps;
    /** Fish and the waters they live in. */
    public rpg.fishing.Fishery fishery;
    /** Plants grown in gardens and plots, and the trees that bear fruit. */
    public rpg.world.Farming farming;
    /** The quest engine (data-driven state machines) and the player's journal of them. */
    /** The ambient-event director. */
    /** The ground the player has seen, for the map. */
    public rpg.world.Explored explored;
    public dark.City city;
    public Hud ui;
    /** The profile being played (null in automated runs): where the game is saved. */
    public Profiles.Profile profile;
    public java.nio.file.Path savePath() { return profile != null ? profile.save() : SaveSystem.slot("slot1"); }
    public Invariants invariants;
    private boolean worldReady;
    /** The world as built: what a save is measured against (SaveSystem). */
    public WorldBaseline baseline;
    public double time;
    /** The last tick's length (seconds of the world's clock). */
    public double lastDt = 1 / 60.0;
    public Snapshots.Bodies lastBodies = new Snapshots.Bodies();
    /** The rigid bodies and joints (Impulsis) as the last frame left them: doors, shards, things dropped. */
    public Snapshots.Rigids lastRigids = new Snapshots.Rigids();
    /** (0.4.0) The agents as the last frame left them (their route searches' cost: the stress test's report). */
    public Snapshots.Agents lastAgents = new Snapshots.Agents();
    /** Set when a block edit should refresh the minimap. */
    public boolean mapDirty = true;
    private final boolean audioOnRequest;
    /** The last frame of sound, when there's no speaker to send it to (checks). */
    public final float[] mix = new float[2 * 4096];

    public Rpg(Game game, String name, Appearance look, boolean scripted) {
        this.game = game;
        this.scripted = scripted;
        this.audioOnRequest = !game.engine().audioStats().device;
        state.reserveIdsBelow(Ids.DYNAMIC);
        player = new Player(Ids.PLAYER, name == null || name.isBlank() ? "Resident" : name);
        player.look = look == null ? new Appearance() : look.copy();
        player.fitBody();
        // a new character: every skill at 1 but Health, which starts at 10 (10 HP; gamefixes)
        player.skills.setLevel(rpg.skill.Skill.HEALTH, 10);
    }

    /** Main-thread yield points while building or restoring a session. Never advances simulation time. */
    Runnable loadingFrame;
    public void loadingStep() { if (loadingFrame != null) loadingFrame.run(); }

    @Override public void init(GameContext ctx) {
        vox = new Voxels(ctx.view());
        fluids = new rpg.world.Fluids(vox);
        map = rpg.world.WorldMap.active();
        fluids.field = rpg.world.FlowField.of(fluids.currents(), map.sizeX, map.sizeZ);
        fx = new Fx();
        fx.ground = (x, y, z) -> vox.groundY(x, y, z);
        fx.light = (x, y, z) -> ai == null || ai.stealth == null ? 1 : ai.stealth.light(x, y, z);
        sfx = Sfx.shared(game);
        sfx.ground = a -> vox.block((int) Math.floor(a.x), (int) Math.floor(a.y - 0.05f), (int) Math.floor(a.z));
        // a step in shallow water splashes; open ground the snow has settled on crunches
        sfx.wading = a -> fluids != null && fluids.in(a.x, a.y + 0.1f, a.z) && fluids.depth(a.x, a.y + 0.1f, a.z) < 0.9f;
        sfx.snowy = a -> timeSystem.weather.snowCover > 0.3f && vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.y) + 1, (int) Math.floor(a.z)) > 0.7f;
        // the soundscape reads the place; the bed's level follows it
        soundscape = new rpg.audio.Soundscape(this);
        if (!scripted) sfx.ambience(soundscape.bedFile(), 0.35f);
        // the weather heard: rain, wind, hail
        if (!scripted && sfx != null) weatherSounds = new rpg.audio.WeatherSounds(this, soundscape.section("weather"));
        if (!scripted && sfx != null && soundscape.section("weather").get("drops") instanceof java.util.Map<?, ?> dm) {
            @SuppressWarnings("unchecked") java.util.Map<String, Object> drops = (java.util.Map<String, Object>) dm;
            rainDrops = new rpg.audio.RainDrops(this, drops);
        }
        objects = new Objects(this);
        glass = new rpg.objects.Glass(this);
        breakables = new rpg.objects.Breakables(this);
        wreckage = new rpg.objects.Wreckage(this);
        interact = new Interactions(this);
        lockpicking = new rpg.interact.Lockpicking(this);
        items = new ItemActions(this);
        combat = new CombatSystem(this);
        reactions = new rpg.combat.Reactions(this);
        falling = new rpg.combat.Falling(this);
        gore = new rpg.combat.Gore(this);
        ai = new AiSystem(this);
        dialogue = new Dialogue(this);
        law = new Law(this);
        traversal = new rpg.actor.Traversal(this);
        ladders = new rpg.actor.Ladders(this);
        swimming = new rpg.actor.Swimming(this);
        carrying = new rpg.actor.BodyCarry(this);
        chemistry = new rpg.world.Chemistry(this);
        repairs = new rpg.world.Repairs(this);
        foliage = new rpg.world.Foliage(this);
        waterContacts = new rpg.world.WaterContacts(this);
        weatherSystem = new rpg.world.WeatherSystem(this);
        riding = new rpg.mount.Riding(this);
        traps = new rpg.ai.Traps(this);
        farming = new rpg.world.Farming(this);
        creatures = new rpg.skill.Creatures(this);
        explored = new rpg.world.Explored(this);
        timeSystem.regions.add(new astratto.weather.TimeSystem.Region("DevCity", -32, -32, map.sizeX + 32, map.sizeZ + 32, 16, astratto.weather.TimeSystem.Profile.NEUTRAL));
        timeSystem.weather.listener = new astratto.weather.Weather.Listener() {
            @Override public void thunder(float distance,float gain) { if(sfx!=null && sfx.has("thunder"))sfx.ui("thunder",gain*0.7f); }
            @Override public void strike(float x,float y,float z) {
                if(ai!=null)ai.thunderclap(x,z);             // the people near it flinch
                if(foliage!=null)foliage.lightning(x,y,z);   // and in a dry storm the brush where it lands may catch
                for(var receiver:chemistry.active)if((receiver.tags()&astratto.bridge.AstrattoNative.CHEM_CONDUCTIVE)!=0 && (receiver.state()&astratto.bridge.AstrattoNative.CHEM_WET)!=0
                        && Math.hypot(receiver.x()-x,receiver.z()-z)<18) { x=receiver.x();y=receiver.y();z=receiver.z();break; }
                chemistry.emit(null,astratto.bridge.AstrattoNative.CHEM_ELECTRIC,x,y,z,2,5,0.25f);
            }
        };
        invariants = new Invariants(this);
        controller = new PlayerController(this);
        // the player
        player.x = map.spawnX; player.z = map.spawnZ; player.y = rpg.world.WorldMap.standY(player.x, player.z);
        player.body = ctx.reserve(AstrattoNative.KIND_MOVER);
        ctx.commands().moverCreate(player.body, player.x, player.y + 0.05f, player.z, player.radius, player.height, 0.6f, 0, player.height * rpg.actor.Body.CROUCH_HEIGHT);
        player.restore();
        loadingStep();
        city = new dark.City(this);
        loadingStep();
        fishery = new rpg.fishing.Fishery(this);
        controller.snapTo(map.spawnYaw);
        // the city's doors, furniture and service points, where the map laid them out
        dark.world.CityFixtures.build(this);
        loadingStep();
        ai.init();
        loadingStep();
        animals = new rpg.animal.Animals(this);
        repairs.clear(); // Fixture placement is construction, not damage.
        breath = new rpg.actor.Breath(this);
        soak = new rpg.actor.Soak(this);
        flies = new rpg.objects.Flies(this);
        loadingStep();
        city.init();
        loadingStep();
        animals.init();
        city.life.scenarios.seedPets();
        worldReady=true;
        loadingStep();
        baseline = WorldBaseline.of(this);
        loadingStep();
        city.population.repopulate(new dark.ai.Whereabouts(this, city));   // a town with people in it from the first second, not a ghost town that fills up
        state.commit("SessionStarted", player.id, 0, null, 0, player.name + " on " + map.title);
        chat.add("Welcome to DevCity. Tab frees the mouse for menus; Up Arrow opens your phone. F5 saves; F6 loads.", Chat.Kind.GAME);
    }

    /**
     * New items come into being for an actor (a purchase, a pickup): into what they carry, or - when nothing they carry
     * has room for its shape - onto the ground at their feet. Either way the item exists, once.
     */
    public void grant(Actor a, ItemStack s) {
        state.mint(s.def, s.amount);
        if (a.store(s)) return;
        objects.drop(s, a.x, a.y + 0.05f, a.z);
        if (a == player) chat.warn("No room: " + s.def.name + " dropped");
    }

    public void give(Actor a, rpg.item.ItemDef d, int n) { grant(a, new ItemStack(d, n)); }

    // ------------------------------------------------------------------ the tick
    /** RPG_PROF set: each system's share of the update, summed (nanoseconds) - see {@link #profile()}. */
    public static final boolean PROF = System.getenv("RPG_PROF") != null || Boolean.getBoolean("rpg.prof");
    public static final String[] PROF_NAMES = {"time+death", "law.update", "controller.update", "interact.update", "combat.update", "gore.update", "ai", "carrying.update", "chemistry.update", "foliage.update", "objects.update", "glass.update", "city.update", "fx.update", "engine.frame (native)", "afterFrame"};
    public final long[] prof = new long[PROF_NAMES.length];
    private long profAt;
    private void mark(int i) { long now = System.nanoTime(); prof[i] += now - profAt; profAt = now; }
    /** The profile so far, the costliest first. */
    public String profile() {
        Integer[] order = new Integer[prof.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Long.compare(prof[b], prof[a]));
        StringBuilder b = new StringBuilder();
        for (int i : order) b.append(String.format("%-24s %8.2f ms%n", PROF_NAMES[i], prof[i] / 1e6));
        return b.toString();
    }

    @Override public void update(GameContext ctx, float dt) {
        if (PROF) profAt = System.nanoTime();
        time += dt;
        if (fluids != null) {
            var weather = timeSystem.weather;
            fluids.seaState((float)time, weather.seaWindX, weather.seaWindZ);
        }
        lastDt = dt;
        state.tick++;
        // (0.4.2) the ambience bed's level follows the place and the hour (a few times a second is plenty for a fade)
        if (soundscape != null && sfx != null && player != null && (state.tick & 7) == 0) {
            double hr = state.hourOfDay();
            sfx.ambienceLevel(soundscape.bedLevel(hr < 5.5 || hr >= 20.5, dt * 8));
            if (weatherSounds != null) weatherSounds.update(dt * 8, soundscape.place());
        }
        if (rainDrops != null && player != null) rainDrops.update(dt, soundscape.place());
        // (0.3.0) the Weekly System's clock: slower by day, quicker by night, paused, scaled, run by the distance the
        // player travels or carried on to an arrival - the calendar says how far it goes this frame
        var calendar = state.cal();
        if (calendar.mode() == astratto.time.Calendar.Mode.DISTANCE) {
            if (Float.isFinite(travelX)) calendar.travelled(Math.hypot(player.x - travelX, player.z - travelZ));
        } else calendar.tick(dt * cfg.minutesPerSecond * even(calendar));
        travelX = player.x; travelZ = player.z;
        state.minutes = calendar.totalMinutes();
        if (weatherSystem == null) weatherSystem = new rpg.world.WeatherSystem(this);
        weatherSystem.update();
        timeSystem.update(state.minutes,dt,player.x,player.eyeY(),player.z);
        game.commands().chemWind(timeSystem.weather.windX,timeSystem.weather.windZ);
        game.commands().chemWeather(timeSystem.weather.rain);
        chat.now = time; fx.now = time;
        death.update();
        if (PROF) mark(0);
        law.update();
        if (PROF) mark(1);
        controller.update(dt);
        if (PROF) mark(2);
        interact.update(dt);
        if (PROF) mark(3);
        combat.update(dt);
        if (PROF) mark(4);
        gore.update(dt);
        if (PROF) mark(5);
        // frozen means standing still. switching the minds off used to leave everyone strolling on to wherever they'd last been told
        boolean frozen = aiDisabled();
        if (frozen && !wasFrozen) { ai.holdAll(); animals.holdAll(); }
        wasFrozen = frozen;
        if (!frozen) { repairs.update(); ai.update(dt); city.life.scenarios.update(dt); city.life.onlookers.update(dt); city.life.habits.update(); city.life.motives.update(); city.life.space.update(); city.life.quarrels.update(); city.life.aid.update(dt); city.life.lost.update(); city.life.belongings.update(); city.life.wary.update(); city.life.reactions.update(); riding.update(dt); animals.update(dt); riding.landings(); }
        if (PROF) mark(6);
        carrying.update();
        if (PROF) mark(7);
        chemistry.update();
        if (PROF) mark(8);
        foliage.update();
        farming.update();
        traps.update();
        explored.update();
        if (PROF) mark(9);
        objects.update(dt);
        if (PROF) mark(10);
        glass.update();
        breakables.update();
        wreckage.update(dt);
        if (PROF) mark(11);
        city.update(dt);
        if (PROF) mark(12);
        if (breath != null) breath.update(dt);
        if (soak != null) soak.update(dt);
        if (flies != null) flies.update(dt);
        fx.update(dt);
        if (PROF) mark(13);
        for (Actor d : dummies) { d.hp = d.maxHp(); d.cs.staggered = 0; }
        // (0.3.4) what a drink lent ebbs away
        float ebb = 1f / rpg.interact.ItemActions.ALE_EBB_SECONDS;
        player.skills.ebb(dt, ebb);
        for (Npc n : npcs) n.skills.ebb(dt, ebb);
        if (audioOnRequest) game.engine().renderAudio(mix, Math.min(4096, Math.max(1, Math.round(dt * 44100))));
    }

    @Override public void afterFrame(GameContext ctx) {
        if (PROF) mark(14);
        vox.afterCommands();
        lastBodies = ctx.bodies();
        lastRigids = ctx.rigids();
        Snapshots.Mover m = lastBodies.mover(player.body);
        // noclip: the body is where the flight put it, through whatever is in the way (the mover's own step is ignored)
        // in the saddle the body is where the saddle is
        if (m != null && !player.reacting && player.riding == 0 && !swimming.active(player) && !(ui != null && ui.console.noclip)) {
            float traveled = (float) Math.hypot(m.x - player.x, m.z - player.z);
            player.walked += traveled;
            player.x = m.x; player.y = m.y; player.z = m.z; player.vx = m.vx; player.vz = m.vz; player.grounded = m.grounded || player.sat; player.crouched = m.crouched; player.onLadder=rpg.world.Blocks.ladder(vox.block((int)Math.floor(m.x),(int)Math.floor(m.y),(int)Math.floor(m.z))) || rpg.world.Blocks.ladder(vox.block((int)Math.floor(m.x),(int)Math.floor(m.y)-1,(int)Math.floor(m.z))); player.climbVelocity=m.vy;
        }
        lastAgents = ctx.agents();
        ai.afterFrame(lastBodies, lastAgents);
        falling.afterFrame(lastBodies, (float) lastDt);
        reactions.afterFrame(lastBodies);
        animals.afterFrame(lastBodies, ctx.agents());
        swimming.others((float) lastDt);
        controller.syncCamera();
        waterContacts.update();
        if (fishery != null) fishery.update((float) lastDt);
        if (PROF) mark(15);
    }

    @Override public void path(int request, int[] cells, int expansions) { controller.onPath(request, cells); }

    /** A body Sydney holds struck the ground: a thud (louder the harder), and a hard fall on the head hurts. */
    @Override public void ragdollImpact(long ragdoll, int point, float speed, float impulse, float x, float y, float z, int block) {
        if (sfx != null && speed > 2.6f) sfx.play("body.fall", x, y, z, Math.min(1f, 0.25f + speed / 9f));
        if (speed < 6.5f) return;
        for (Npc n : npcs) if (n.ragdoll == ragdoll && n.alive && n.reacting && point == astratto.bridge.AstrattoNative.RD_HEAD) n.hp = Math.max(1, n.hp - (speed - 6.5f) * 3 * rpg.combat.CombatMath.HP_SCALE);
    }
    @Override public void agentAction(long agent, int action, int previous) { ai.agentAction(agent, action, previous); }
    @Override public void agentSees(long agent, long other) { ai.agentSees(agent, other); }
    @Override public void agentLost(long agent, long other) { ai.agentLost(agent, other); }
    @Override public void agentArrived(long agent, long target) { ai.agentArrived(agent, target); }
    @Override public void agentStuck(long agent) { ai.agentStuck(agent); }
    @Override public void agentHeard(long agent, int loudness) { ai.agentHeard(agent, loudness); }
    /** Impulsis: two things met at speed - what is heard, and a pane broken by a body flung into it. */
    @Override public void rigidImpact(long a, long b, long mover, float x, float y, float z, float nx, float ny, float nz, float speed, float impulse, int ma, int mb) {
        if (b==0 && mover==0 && speed>3 && impulse>16)
            wreckage.impact(x,y,z,-nx,-ny,-nz,impulse);
        if (ma == rpg.objects.Glass.MATERIAL_GLASS) glass.clink(x, y, z, speed);
        else if (ma == rpg.objects.Breakables.MATERIAL_WOOD && breakables.byBody(a) != null) breakables.impact(a, x, y, z, nx, ny, nz, speed, impulse);
        else if (mb == rpg.objects.Breakables.MATERIAL_WOOD && b != 0 && breakables.byBody(b) != null) breakables.impact(b, x, y, z, -nx, -ny, -nz, speed, impulse);
        else if (ma == rpg.objects.Breakables.MATERIAL_WOOD) { if (sfx != null && speed > 1.3f) sfx.play("wood.light", x, y, z, Math.min(0.4f, speed * 0.07f), 1.2f, 14); }
        else if (ma == rpg.objects.Door.MATERIAL_WOOD_DOOR && speed > 1.2f && sfx != null) sfx.play(speed > 3 ? "wood" : "wood.light", x, y, z, Math.min(0.7f, speed * 0.12f));
        else if (sfx != null && speed > 1.5f) sfx.play(speed > 4 ? "wood" : "generic", x, y, z, Math.min(0.6f, speed * 0.1f));
        if (b == 0 && mover == 0 && rpg.world.Blocks.glass(mb) && speed > 4.5f && ma != rpg.objects.Glass.MATERIAL_GLASS) {
            int bx = (int) Math.floor(x - nx * 0.06f), by = (int) Math.floor(y - ny * 0.06f), bz = (int) Math.floor(z - nz * 0.06f);
            glass.shatter(bx, by, bz, x, y, z, -nx, -ny, -nz, speed / 6f, null);
        }
    }

    @Override public void error(int command, int status, long handle) { if (cfg != null) System.err.println("[engine] command " + command + " refused: " + AstrattoNative.status(status) + " (handle " + Long.toHexString(handle) + ")"); }

    // ------------------------------------------------------------------ the score


    // ------------------------------------------------------------------ queries
    /**
     * Everyone who can act (the player, living loaded people, dummies): one list a tick, rebuilt whenever someone has
     * died, gone or come since (a rebuild is a new list, so a loop over the old one is never disturbed). Read-only:
     * callers copy it if they keep it.
     */
    public List<Actor> actors() {
        int sizes = npcs.size() * 31 + dummies.size() * 7 + (animals == null ? 0 : animals.all().size() * 131);
        if (actorsCache != null && actorsAt == time && actorsSizes == sizes && actorsLive == liveCount()) return actorsCache;
        List<Actor> l = new ArrayList<>(actorsCache == null ? 64 : actorsCache.size() + 8);
        l.add(player);
        for (Npc n : npcs) if (n.alive && n.loaded) l.add(n);
        l.addAll(dummies);
        if (animals != null) for (rpg.animal.Animal a : animals.all()) if (a.alive && a.loaded) l.add(a);
        actorsCache = java.util.Collections.unmodifiableList(l); actorsAt = time; actorsSizes = sizes; actorsLive = liveCount();
        return actorsCache;
    }
    private List<Actor> actorsCache;
    private double actorsAt = -1;
    private int actorsSizes, actorsLive;
    /** How many of the listed kinds are alive and loaded now (a cheap check that the tick's list still holds). */
    private int liveCount() {
        int c = 0;
        for (Npc n : npcs) if (n.alive && n.loaded) c++;
        if (animals != null) for (rpg.animal.Animal a : animals.all()) if (a.alive && a.loaded) c += 1 << 10;
        return c;
    }

    public Actor actor(long id) {
        if (id == player.id) return player;
        // (0.3.5, optimization) the people by id: looked up thousands of times a frame, it was a walk of the whole roster
        if (npcs.changes() != npcIndexed) { npcIndex.clear(); for (Npc n : npcs) npcIndex.put(n.id, n); npcIndexed = npcs.changes(); }
        Npc known = npcIndex.get(id);
        if (known != null && known.id == id) return known;
        if (id == 0) return null;
        if (animals != null) { Actor an = animals.indexed(id); if (an != null) return an; }
        for (Npc n : npcs) if (n.id == id) { npcIndex.put(id, n); return n; }
        for (Actor d : dummies) if (d.id == id) return d;
        if (animals != null) return animals.byId(id);
        return null;
    }

    private final java.util.Map<Long, Npc> npcIndex = new java.util.HashMap<>();
    private int npcIndexed = -1;
    public final java.util.Map<Long,String> rememberedNames=new java.util.LinkedHashMap<>();
    public void rememberName(long id,String name) {
        if(id==0 || name==null || name.isBlank())return;
        rememberedNames.put(id,name);
        while(rememberedNames.size()>2048)rememberedNames.remove(rememberedNames.keySet().iterator().next());
    }
    public String nameOf(long id) {
        if(id==0)return "nobody";
        Actor actor=actor(id);WorldObject object=objects==null?null:objects.get(id);
        if(actor!=null)rememberName(id,actor.name);else if(object!=null)rememberName(id,object.name);
        return rememberedNames.getOrDefault(id,"someone");
    }

    public boolean notarget() { return ui != null && ui.console.invisible || city != null && city.story != null && (city.story.stage.on() || city.story.ignored()); }
    /** The console's ai_disabled: every mind is frozen. */
    private boolean wasFrozen;
    public boolean aiDisabled() { return ui != null && ui.console.on("ai_disabled"); }

    /** Who a stolen stack was taken from, by name ("Mara and Cole"). */
    public String victims(ItemStack s) {
        List<String> names = new ArrayList<>();
        for (long v : s.victims().keySet()) names.add(nameOf(v));
        if (names.isEmpty()) return nameOf(s.owner);
        if (names.size() == 1) return names.get(0);
        return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
    }

    /** Whether the actor can physically reach an object from where they stand (line of sight to it, or to its own cells). */
    public boolean canReach(Actor a, WorldObject o) {
        float ex = a.x, ey = a.eyeY(), ez = a.z;
        float dx = o.x - ex, dy = o.y - ey, dz = o.z - ez, d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        var h = vox.ray(ex, ey, ez, dx, dy, dz, d, false);
        if (!h.hit || h.dist >= d - o.focusRadius() - 0.25f) return true;
        return Math.hypot(h.bx + 0.5f - o.x, h.bz + 0.5f - o.z) < 1.3f && Math.abs(h.by + 0.5f - o.y) < 2.6f;
    }

    // ------------------------------------------------------------------ changing the world
    /** (0.5.0, load profiling) RPG_PROF: the blocks set before the world is ready, counted by block (before -> after). */
    public static final java.util.Map<String, Integer> SETUP_EDITS = new java.util.TreeMap<>();
    public void setBlock(int x, int y, int z, int id) {
        int before=vox.block(x,y,z);
        if (PROF && !worldReady && before != id) {
            StackTraceElement[] st = Thread.currentThread().getStackTrace();
            String from = st.length > 3 ? st[3].getClassName().replace("rpg.", "") + "." + st[3].getMethodName() : "?";
            SETUP_EDITS.merge(from + " " + before + "->" + id, 1, Integer::sum);
        }
        if(worldReady && !plannedEdits && repairs!=null && before!=id && !rpg.world.Blocks.objectCell(before) && before!=rpg.world.Blocks.DOOR && before!=rpg.world.Blocks.LOCKED_DOOR
                && (id==rpg.world.Blocks.AIR || rpg.world.Blocks.charred(id) || rpg.world.Blocks.dual(before) && id==rpg.world.Blocks.survivorOf(before)))repairs.broken(x,y,z,before,"damage");
        vox.edited(x,y,z,before,id);
        if (worldReady && before != id && (before == rpg.world.Blocks.LAMP || id == rpg.world.Blocks.LAMP || before == rpg.world.Blocks.SOFT_LAMP || id == rpg.world.Blocks.SOFT_LAMP)) lampEdits.add(new int[]{x, y, z, id});
        game.commands().blockSet(x, y, z, id); mapDirty = true; mapColumns.add(x << 16 | (z & 0xFFFF));
        if (chemistry != null && (id == rpg.world.Blocks.AIR || id == rpg.world.Blocks.EMBERS || id == rpg.world.Blocks.WATER)) chemistry.cleared(x, y, z);
    }
    /** (0.5.0) Set while planned work changes the world (a house's rooms raised or taken down): the repairs keep no record of it. */
    public boolean plannedEdits;
    /** Lamps put up or knocked down since the renderer last looked: {x, y, z, block}. */
    public final java.util.List<int[]> lampEdits = new ArrayList<>();
    /** The map columns edited since the minimap last looked (x << 16 | z); a whole redraw when mapDirty is set without them. */
    public final java.util.Set<Integer> mapColumns = new java.util.HashSet<>();

    /** A permitted skill check's random input, derived from the request (so a replay gets the same outcome). */
    public double roll(long requestId, long salt) {
        long z = requestId * 0x9E3779B97F4A7C15L + salt * 0xBF58476D1CE4E5B9L + 0x94D049BB133111EBL;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= z >>> 31;
        return (z >>> 11) * 0x1.0p-53;
    }

    public void noise(float x, float y, float z, float radius, float loudness, int team) { game.commands().noise(x, y, z, radius, loudness, team); }
    /** A noise someone made: the engine's ears hear it, and NPCs in earshot grow aware of whoever made it. */
    public void noise(Actor source, float x, float y, float z, float radius, float loudness) {
        noise(x, y, z, radius, loudness, source == null ? 0 : source.team);
        if (source != null) ai.stealth.hear(source, x, y, z, radius, loudness);
        if (source != null && animals != null) animals.hear(source, x, y, z, radius);
    }

    /**
     * (0.3.1) A footfall's mark on the world, for anyone near enough the player to see it: dust off dry earth and sand,
     * a spatter off soaked open ground in the rain, a powder of snow where it lies (see Fx.footfall).
     */
    public void footfall(Actor a, float force) {
        if (fx == null || a == null || a == player && notarget() || !a.grounded || Math.hypot(a.x - player.x, a.z - player.z) > 32) return;
        int bx = (int) Math.floor(a.x), by = (int) Math.floor(a.y - 0.05f), bz = (int) Math.floor(a.z);
        int below = vox.block(bx, by, bz);
        var w = timeSystem.weather;
        boolean open = vox.skyLight(bx, by + 1, bz) > 0.7f;
        if (open && w.snowCover > 0.25f) { fx.footfall(a.x, a.y, a.z, 2, 0.92f, 0.94f, 0.98f, force); return; }
        if (open && (w.rain > 0.25f || w.wetness > 0.5f) && below != rpg.world.Blocks.AIR) { fx.footfall(a.x, a.y, a.z, 1, 0, 0, 0, force * Math.max(w.rain, w.wetness * 0.6f)); return; }
        var m = rpg.world.Blocks.material(below);
        if (below == rpg.world.Blocks.SAND) fx.footfall(a.x, a.y, a.z, 0, 0.82f, 0.74f, 0.55f, force * 1.2f);
        else if (m == rpg.world.Blocks.Material.EARTH && below != rpg.world.Blocks.GRASS && below != rpg.world.Blocks.MUD && force > 0.45f) fx.footfall(a.x, a.y, a.z, 0, 0.55f, 0.45f, 0.34f, force);
    }

    /** A small shift of a body where it stands (shoved, pinned): no pose reset and no cancelling of what it is doing. */
    public void nudge(Actor a, float x, float z) {
        // kept on the ground it stands on: two bodies shifted into one another (an officer across a prisoner's back) are
        // pushed apart upward by the engine, and frame after frame that would lift them both into the air
        float y = vox.navigation.standY(x, a.y, z);
        if (!Float.isFinite(y) || Math.abs(y - a.y) > 0.6f) y = a.y;
        if (a.body != 0) game.commands().moverPlace(a.body, x, y, z, 0, 0, 0);
        a.x = x; a.y = y; a.z = z;
    }
    /** Jim, for the checks: whoever this is, say who moves them and from where. */
    public static Actor traced;
    public void teleport(Actor a, float x, float y, float z) {
        if (a == traced && a != null) System.out.printf(java.util.Locale.ROOT, "      (moved) %.2f %s from %.2f, %.2f to %.2f, %.2f by %s%n", time, a.name, a.x, a.z, x, z,
                StackWalker.getInstance().walk(w -> w.skip(1).limit(5).map(e -> e.getFileName().replace(".java", "") + "." + e.getMethodName() + ":" + e.getLineNumber()).toList()));
        if (a == player && city != null) city.cover.cancel("relocated");
        // a sight sample taken before the move no longer describes what can be seen: the next look is a fresh one
        // (the cached exposure from the old spot read a person in plain view as unseen, or one now hidden as seen)
        if (a instanceof Npc self) for (var w : self.aware.values()) w.at = -99;
        for (Npc n : npcs) { var w = n.aware.get(a.id); if (w != null) w.at = -99; }
        if (falling != null) falling.reset(a);
        // a hang (or a ladder) held over a teleport re-pinned the body to the old edge the next frame: a respawn put one back on the ledge one died on
        if (traversal != null) traversal.cancel(a);
        if (ladders != null) ladders.cancel(a);
        if (swimming != null) swimming.cancel(a);
        if (riding != null && a.riding != 0) riding.dismount(a, false);
        if (reactions != null && !(a instanceof rpg.animal.Animal)) reactions.cancel(a);
        if (a.body != 0) game.commands().moverPlace(a.body, x, y + 0.05f, z, 0, 0, 0);
        a.x = x; a.y = y; a.z = z;
        // Joint samples are world-space. A fall or hit in this same tick must start at the
        // destination even if the renderer has not yet rebuilt the pose.
        a.posePts = null; a.poseAt = -99;
        a.vx = a.vz = 0;
        a.poseReset = true; a.handAt = -99; a.throwPlan.solvedAt = -99;
        if(chemistry!=null)chemistry.register(a);
        if (a instanceof Npc n) { n.routeBook.cancel(); if (reactions != null) reactions.cancel(n); n.legs = null; n.hasGoalPos = false; n.resetMotion(); }
        interact.cancel(a, "moved");
    }

    // ------------------------------------------------------------------ death and time
    public void onKilled(Actor v, Actor killer, long cause) { onKilled(v, killer, cause, null); }
    public void onKilled(Actor v, Actor killer, long cause, rpg.combat.CombatSystem.Pellet pellet) {
        falling.reset(v);
        if (traversal != null) traversal.cancel(v);
        if (ladders != null) ladders.cancel(v);
        if (riding != null && v.riding != 0) riding.dismount(v, false);
        law.onKilled(v, killer, cause);
        if (v instanceof rpg.animal.Animal an) animals.onKilled(an, killer, cause);
        // (a suspect the police are apprehending is brought down, not killed: the officers render aid and cuff them)
        if (v instanceof Npc n && (n.routine != null || city.apprehension != null && city.apprehension.cases.containsKey(n.id))) city.recovery.npcDown(n, killer);
        if (v instanceof Npc n) {
            if (scripted) System.out.printf("      [npc death] %s (%s) killed by %s at (%.1f, %.1f), t %.1f, cause event %d%n", n.name, n.role, killer == null ? "?" : killer.name, n.x, n.z, time, cause);
            ai.onKilled(n, killer, pellet);
        }
        if (v == player) {
            if (scripted) System.out.printf("      [death] the player was killed by %s at (%.1f, %.1f), t %.1f%n", killer == null ? "?" : killer.name, player.x, player.z, time);
            if (scripted && killer instanceof Npc o && o.watch()) System.out.printf("        (officer) goal %s why '%s' outcome '%s' in hand %s; provoked %s; player gun out %s, stars %d, standoff %s%n",
                    o.goal, o.goalReason, o.lastOutcome, o.main() == null ? "-" : o.main().id, o.provokedBy(player.id, time),
                    player.main() != null && !player.sheathed ? player.main().id : "no", city == null ? 0 : city.enforcement.hud()[0], city == null ? "-" : city.standoff.state);
            player.diedAt = time;
            city.recovery.playerDied();
            interact.cancel(player, "died");
            // the death is seen through (gamefixes): the body falls, the camera finds the killer, the world goes grey;
            // the recovery begins only when the player chooses to go on
            death.start(killer, pellet);
            state.commit("PlayerDeath", killer == null ? 0 : killer.id, player.id, Places.jurisdiction(player.x, player.z), cause,
                    Places.OUTSIDE.equals(Places.jurisdiction(player.x, player.z)) ? "OUTSIDE_CITY" : "INSIDE_CITY " + Places.jurisdiction(player.x, player.z));
        }
    }

    /**
     * The world mended (on reloading, sleeping or waking after a death): broken furniture (a chandelier and its light among it), crates and barrels, windows and walls all as
     * they were built, the debris swept away.
     */
    public void restoreWorld(String why) {
        int f = wreckage == null ? 0 : wreckage.restoreAll(), b = breakables == null ? 0 : breakables.restoreAll(), r = repairs == null ? 0 : repairs.restoreAll();
        if (f + b + r > 0) { mapDirty = true; state.commit("WorldRestored", player == null ? 0 : player.id, 0, null, 0, why + ": " + f + " furnishings, " + b + " crates and barrels, " + r + " blocks"); }
    }

    private float travelX = Float.NaN, travelZ;
    /** Game minutes passing per real second now (the Weekly System's rate at this hour, times the configured speed). */
    public double minuteRate() { return state.cal().minutesPerSecond() * cfg.minutesPerSecond * even(state.cal()); }
    /** Irons out the calendar's slow noons, if we want them ironed. */
    private double even(astratto.time.Calendar c) { return cfg.steadyClock ? astratto.time.Calendar.msPerMinute(c.hourOfDay()) / astratto.time.Calendar.BASE_MS_PER_MINUTE : 1; }

    /** Skips game time (waiting, sentences, the debug clock): the catch-up coordinator. */
    public void advanceTime(double minutes, String why) {
        boolean lived = city != null && city.elapsed != null && minutes >= dark.ai.Elapsed.SHORTEST;
        if (lived) city.elapsed.run(minutes); else state.minutes += minutes;
        // the needs follow the clock: sleep restores rest, any other skip grows hunger and tiredness
        if (why.contains("sleep") || why.contains("bunk")) city.needs.slept(minutes); else city.needs.passed(minutes);
        state.commit("TimeAdvanced", player.id, 0, null, 0, String.format("+%.0f min (%s) -> %s", minutes, why, state.clockText()));
        for (Npc n : npcs) {
            if (lived) { n.nextThink = 0; continue; }
            n.hunger = Math.min(1, n.hunger + (float) minutes / dark.item.CityItems.STARVE);   // the same rate as in play
            // long enough to get hungry is long enough to have eaten, and not all at the same bloody minute
            if (minutes >= 60 && n.hunger > 0.55f) n.hunger = (float) (roll(n.id, (long) state.minutes) * 0.65);
            n.nextThink = 0;
        }
        if (minutes >= 60 && (why.contains("sle") || why.contains("night"))) city.morning();
        if (animals != null) animals.catchUp(minutes);
        // the hours passed turn the weather over as
        // they would have, and the sky woken to is the new one at once - not the old fading out over a minute
        if (weatherSystem != null && minutes >= 30) { weatherSystem.turnOver(); timeSystem.weather.snap(); }
    }
}
