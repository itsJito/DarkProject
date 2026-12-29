package rpg.ai;

import astratto.bridge.CommandBuffer;
import astratto.bridge.Snapshots;
import java.util.ArrayList;
import java.util.List;
import rpg.Ids;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.Appearance;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.objects.Node;
import rpg.skill.Skill;
import rpg.world.Places;

import static astratto.bridge.AstrattoNative.*;

/**
 * The NPCs and their bodies in the engine. One policy - nine movement actions, each scored by a fact the Java brain
 * sets (its desire) and, for investigating, by the engine's own ears - drives every agent; the engine perceives,
 * chooses with inertia, searches routes and walks the movers. Java perceives what the engine does not (who can see a
 * crime), keeps memories, chooses goals with reasons, and carries out the work, talk, reports and fights.
 */
public final class AiSystem {
    public static final int A_IDLE = 0, A_WANDER = 1, A_GOTO = 2, A_RUN = 3, A_APPROACH = 4, A_FLEE = 5, A_INVESTIGATE = 6, A_HOLD = 7, A_COMBAT = 8, A_SPRINT = 9, ACTIONS = 10;
    public static final String[] ACTION_NAMES = {"idle", "wander", "go to goal", "run to goal", "approach", "flee", "investigate", "hold/face", "combat move", "sprint to goal"};

    private final Rpg g;
    public final Brain brain;
    public Brain brain() { return brain; }
    public final Stealth stealth;
    /** (0.3.8) Breaking open, shoving aside and smashing the crates, barrels and signs. */
    public final Smashing smashing;
    /** How fast an NPC's body gathers and sheds speed (m/s per s). */
    /** Howard: setting off and pulling up like a person with legs. 14 is for a scrap. */
    static final float SET_OFF = rpg.Tuning.f("ai.setOff", 6f), PULL_UP = rpg.Tuning.f("ai.pullUp", 8f);
    /** Keeps an eye on who's trying to get somewhere and isn't. */
    private void covered(Npc n, Snapshots.Mover m) {
        float dt = (float) g.lastDt, wish = (float) Math.hypot(m.vx, m.vz), real = dt <= 0 ? wish : (float) Math.hypot(m.x - n.x, m.z - n.z) / dt;
        if (real > wish * 3 + 2) real = wish;   // put there, not walked there
        n.told = wish; n.real += (real - n.real) * Math.min(1, dt * 14);
        n.vx = m.vx; n.vz = m.vz;
        boolean off = n.facts[A_GOTO] >= 1 || n.facts[A_RUN] >= 1;
        n.held = off && !n.stuck && n.real < .3f ? n.held + dt : 0;
        // nose in somebody's back: whoever's stood there gets walked round, and of two on the move one lets the other by
        if (n.held < .7f || g.time < n.roundAt || n.goal == Brain.Goal.FIGHT) return;
        n.roundAt = g.time + 2.5;
        for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && Math.abs(o.y - n.y) < 1.5f && Math.hypot(o.x - n.x, o.z - n.z) < 1.1) {
            if (Math.hypot(o.vx, o.vz) < .3f && o.held <= 0) g.game.commands().avoid(o.x, o.y, o.z, .9f, 3);
            else if (n.id > o.id) n.waitUntil = g.time + .9;   // Hoodie: tried backing out of the doorway too. Half as slow again, leave it
        }
    }
    static final float NPC_ACCEL = System.getenv("RPG_NPC_ACCEL") != null ? Float.parseFloat(System.getenv("RPG_NPC_ACCEL")) : 14f;
    private long policy;
    public long decisions, sightings, stuckEvents, arrivals, heardEvents, shared, reports;
    /** Dead bodies Sydney had to be told again were dead (should stay 0: anything else is a body trying to rise). */
    public long deathsReasserted;
    private final java.util.Map<Long, Double> heardAt = new java.util.HashMap<>();
    private double abstractClock;

    public AiSystem(Rpg g) { this.g = g; this.brain = new Brain(g, this); this.stealth = new Stealth(g); this.smashing = new Smashing(g, this); this.rumors = new Rumors(g, this); this.arms = new Arms(g, this); this.grief = new Grief(g); }
    /** (0.5.2) What people make of the regalia the player wears. */
    /** Arms shown in the open, and who reacts to them how. */
    public final Arms arms;

    // ------------------------------------------------------------------ setting up
    public void init() {
        CommandBuffer c = g.game.commands();
        policy = g.game.reserve(KIND_POLICY);
        List<CommandBuffer.Action> acts = new ArrayList<>();
        acts.add(new CommandBuffer.Action(A_IDLE, ACT_IDLE).base(1).consider(IN_FACT0 + A_IDLE, CURVE_LINEAR, 0, 1, 1));
        acts.add(new CommandBuffer.Action(A_WANDER, ACT_WANDER).base(1).range(6).speed(g.cfg.npcWalk * 0.8f).consider(IN_FACT0 + A_WANDER, CURVE_LINEAR, 0, 1, 1));
        acts.add(new CommandBuffer.Action(A_GOTO, ACT_MOVE_TO_GOAL).base(1).speed(g.cfg.npcWalk).consider(IN_FACT0 + A_GOTO, CURVE_LINEAR, 0, 1, 1));
        acts.add(new CommandBuffer.Action(A_RUN, ACT_MOVE_TO_GOAL).base(1).speed(g.cfg.jogSpeed).consider(IN_FACT0 + A_RUN, CURVE_LINEAR, 0, 1, 1));
        acts.add(new CommandBuffer.Action(A_APPROACH, ACT_APPROACH).base(1).range(1.6f).speed(4.2f).consider(IN_FACT0 + A_APPROACH, CURVE_LINEAR, 0, 1, 1));
        acts.add(new CommandBuffer.Action(A_FLEE, ACT_FLEE).base(1).range(16).speed(6.2f).consider(IN_FACT0 + A_FLEE, CURVE_LINEAR, 0, 1, 1));
        acts.add(new CommandBuffer.Action(A_INVESTIGATE, ACT_INVESTIGATE).base(1).speed(2.2f).consider(IN_FACT0 + A_INVESTIGATE, CURVE_LINEAR, 0, 1, 1)
                .consider(IN_SINCE_HEARD, CURVE_INVERSE, 0, 15, 0.6f));
        acts.add(new CommandBuffer.Action(A_HOLD, ACT_HOLD).base(1).consider(IN_FACT0 + A_HOLD, CURVE_LINEAR, 0, 1, 1));
        acts.add(new CommandBuffer.Action(A_COMBAT, ACT_CUSTOM).base(1).speed(3.4f).consider(IN_FACT0 + A_COMBAT, CURVE_LINEAR, 0, 1, 1));
        acts.add(new CommandBuffer.Action(A_SPRINT, ACT_MOVE_TO_GOAL).base(1).speed(g.cfg.runSpeed * 0.9f).consider(IN_FACT0 + A_SPRINT, CURVE_LINEAR, 0, 1, 1));
        c.policyCreate(policy, acts, 0.1f, 0.1f);
        for (CommandBuffer.Action a : acts) if (a.id >= 0 && a.id < ACTIONS) actionPace[a.id] = a.speed;
        // the residents come from the city's own census (dark.ai.Residents)
        dark.ai.Residents.roster(g, this);
        for (Npc n : g.npcs) { n.meetGear(); n.restore(); n.social = (n.id % 7) / 10f; n.hunger = Math.floorMod(n.id * 37, 100) / 200f; spawnBody(n); }
    }

    /** (0.4.6) How far apart (m) no two people begin the world, and the farthest (cells) one is moved to keep it. */
    static final float SPAWN_APART = rpg.Tuning.f("ai.spawnApart", 1.6f);
    static final int SPAWN_SHIFT = rpg.Tuning.i("ai.spawnShift", 6);

    /** A place near a point clear of those already taken: the point itself, else the nearest open cell on its floor that is. */
    float[] apart(float x, float y, float z, List<float[]> placed) {
        if (clearOf(x, y, z, placed)) return new float[]{x, y, z};
        int bx = (int) Math.floor(x), by = (int) Math.floor(y + 0.1f), bz = (int) Math.floor(z);
        for (int r = 1; r <= SPAWN_SHIFT; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            for (int dy : new int[]{0, 1, -1}) {
                int cx = bx + dx, cy = by + dy, cz = bz + dz;
                if (!openCell(cx, cy, cz) || !clearOf(cx + 0.5f, cy, cz + 0.5f, placed)) continue;
                // the same room: a straight line through open cells from the point (never through a wall into the next house)
                // (0.4.7: the cell midway was all that was looked at - a wall nearer either end let a priest begin the day
                // outside her dormitory, pressed against its wall) the whole line, at the chest
                if (!g.vox.navigation.validPoint(cx + 0.5f, cy, cz + 0.5f, d -> true) || !g.vox.sight(x, by + 1.2f, z, cx + 0.5f, cy + 1.2f, cz + 0.5f)) continue;
                return new float[]{cx + 0.5f, cy, cz + 0.5f};
            }
        }
        return new float[]{x, y, z};
    }
    private static boolean clearOf(float x, float y, float z, List<float[]> placed) {
        for (float[] p : placed) if (Math.abs(p[1] - y) < 2 && Math.hypot(p[0] - x, p[2] - z) < SPAWN_APART) return false;
        return true;
    }

    /** The group a role dresses with. */
    public static Appearance.Group group(Npc.Role role) {
        return switch (role) {
            case GUARD, OFFICER -> Appearance.Group.WATCH;
            case MUGGER, THUG, THIEF, FENCE, CONTACT -> Appearance.Group.OUTLAW;
            case WORKER, FARMER, FISHERMAN, TRADESPERSON, DRIVER, HUNTER -> Appearance.Group.LABOURER;
            case MERCHANT, CIVIC -> Appearance.Group.MERCHANT;
            default -> Appearance.Group.TOWNSFOLK;
        };
    }


    /** A person added to the world by a roster (dark.ai.Residents). */
    public Npc addPerson(long id, String name, Npc.Role role, String title, float x, float z, long lookSeed) { return npc(id, name, role, title, x, z, lookSeed); }
    /** A fighter of a level made where they stand (the benchmark's crowd): a new id, a drawn name, hostile if an outlaw. */
    public Npc spawnFighter(Npc.Role role, int level, float x, float z) {
        long id = g.state.newEntityId();
        Npc n = new Npc(id, rpg.ai.Names.drawn(id, false), role, role.name().charAt(0) + role.name().substring(1).toLowerCase(java.util.Locale.ROOT), x, z);
        for (Skill s : new Skill[]{Skill.ATTACK, Skill.STRENGTH, Skill.DEFENSE, Skill.HEALTH}) n.skills.setLevel(s, Math.max(1, Math.min(99, level)));
        n.look = Appearance.random(n.id, (n.id & 1) == 0);
        n.homeJurisdiction = rpg.world.Places.jurisdiction(x, z);
        n.hostileToPlayer = role == Npc.Role.MUGGER || role == Npc.Role.THUG;
        n.fitBody(); n.restore();
        g.npcs.add(n); spawnBody(n);
        return n;
    }
    private Npc npc(long id, String name, Npc.Role role, String title, float x, float z, long lookSeed) {
        Npc n = new Npc(id, name, role, title, x, z);
        // an ordinary grown man or woman: Health 10 (10 HP), as a new player has - combat level 3 (0.3.0, gamefixes: most
        // townsfolk are level 3, their trades in their other skills); fighters (the police, hunters, outlaws) are given more below
        n.skills.setLevel(Skill.HEALTH, 10);
        // (0.3.7, gamefixes: NPC skin variety) dressed as their kind dresses, each in their own way
        n.look = Appearance.of(group(role), lookSeed, Names.female(name));
        n.fitBody();
        n.yaw = 0;
        g.npcs.add(n);
        return n;
    }




    /**
     * (0.4.0, gamefixes: NPCs spawned inside furniture - the DevMansion's household above all) a body is never made inside
     * something: when its spot is a table, a chair, a chest or a wall's cell, it is set down on the nearest open, supported
     * cell within four (the floor beside the furniture), at that floor's own height.
     */
    public void clearSpawn(Actor n) {
        int bx = (int) Math.floor(n.x), bz = (int) Math.floor(n.z), by = (int) Math.floor(n.y + 0.1f);
        if (openCell(bx, by, bz)) return;
        for (int r = 1; r <= 4; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            for (int dy : new int[]{0, 1, -1}) if (openCell(bx + dx, by + dy, bz + dz)) {
                n.x = bx + dx + 0.5f; n.z = bz + dz + 0.5f; n.y = by + dy;
                return;
            }
        }
    }
    /** A cell a body can stand in: room for feet and head, and a floor under it that is not furniture or a fence. */
    /** (0.4.8) How many cells a start's open floor must run to before it counts as a way out and not a sealed pocket. */
    static final int SEALED_CELLS = rpg.Tuning.i("ai.sealedCells", 48);
    /**
     * (0.4.8) Whether a spot is shut off: its open floor (stepping a block up or down, through doors) runs out before
     * {@link #SEALED_CELLS} cells - the hollow of a turret, a void left inside a wall.
     */
    boolean sealed(float fx, float fy, float fz) {
        int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy + 0.1f), z0 = (int) Math.floor(fz);
        java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();
        open.add(new int[]{x0, y0, z0}); seen.add(cellKey(x0, y0, z0));
        while (!open.isEmpty()) {
            if (seen.size() >= SEALED_CELLS) return false;
            int[] c = open.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int dy : new int[]{0, 1, -1}) {
                int x = c[0] + d[0], y = c[1] + dy, z = c[2] + d[1];
                int b = g.vox.block(x, y, z);
                boolean door = b == rpg.world.Blocks.DOOR || b == rpg.world.Blocks.LOCKED_DOOR;
                // furniture is walked round, not a wall: a bed boxed in by a table still opens on its room
                boolean floor = !g.vox.solid(x, y, z) && !g.vox.solid(x, y + 1, z) && b != rpg.world.Blocks.WATER
                        && (g.vox.solid(x, y - 1, z) || rpg.world.Blocks.objectCell(g.vox.block(x, y - 1, z)) || rpg.world.Blocks.objectCell(b));
                if (!door && !floor || !seen.add(cellKey(x, y, z))) continue;
                open.add(new int[]{x, y, z});
                break;
            }
        }
        return true;
    }
    private static long cellKey(int x, int y, int z) { return ((long) x << 40) ^ ((long) (y & 0xFFFF) << 20) ^ (z & 0xFFFFF); }

    /**
     * (0.5.0, gamefixes: NPC AI must work 100% - nine in ten of the test map's stalled walks were people stood on their own
     * beds) one up and about who finds themselves on a piece of furniture - woken lying on the bed they walked onto, the
     * nav has no way off its top - steps down to the open floor beside it. True if they did.
     */
    boolean offFurniture(Npc n) {
        if (n.abed != null || n.seated || n.riseSince >= 0 || n.reacting || n.traversal != null || n.carriedBy != 0) return false;
        int bx = (int) Math.floor(n.x), bz = (int) Math.floor(n.z), by = (int) Math.floor(n.y + 0.1f);
        if (!rpg.world.Blocks.objectCell(g.vox.block(bx, by - 1, bz))) return false;
        for (int r = 1; r <= 3; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            for (int dy : new int[]{-1, 0, -2}) if (openCell(bx + dx, by + dy, bz + dz)) {
                if (!brain.nudge(n, bx + dx + 0.5f, by + dy, bz + dz + 0.5f, "off the furniture")) return false;
                n.lastOutcome = "got down from the " + (g.vox.block(bx, by - 1, bz) == rpg.world.Blocks.BED ? "bed" : "furniture");
                return true;
            }
        }
        return false;
    }

    private boolean openCell(int x, int y, int z) {
        if (g.vox.solid(x, y, z) || g.vox.solid(x, y + 1, z) || !g.vox.solid(x, y - 1, z)) return false;
        int under = g.vox.block(x, y - 1, z);
        return !rpg.world.Blocks.objectCell(under) && under != rpg.world.Blocks.FENCE && !rpg.world.Blocks.isLeaves(under)
                && !rpg.world.Blocks.objectCell(g.vox.block(x, y, z)) && g.vox.block(x, y, z) != rpg.world.Blocks.WATER;
    }

    /** Makes the NPC's mover and agent in the engine (on spawning, reloading or reviving). */
    public void spawnBody(Npc n) {
        CommandBuffer c = g.game.commands();
        n.body = g.game.reserve(KIND_MOVER);
        n.agent = g.game.reserve(KIND_AGENT);
        clearSpawn(n);
        c.moverCreate(n.body, n.x, n.y + 0.05f, n.z, n.radius, n.height, 0.6f, MOVER_AGENT, n.height * rpg.actor.Body.CROUCH_HEIGHT);
        c.agentCreate(n.agent, policy, n.body, 0, 0, 0, 1.6f, 22, 0.25f, 24, n.team, n.domain.flags | AGENT_DOORS | AGENT_EXTERNAL_TRAVERSAL | (n.agility() >= 5 ? AGENT_MANTLE : 0), (int) n.id * 7919);
        c.agentTarget(n.agent, g.player == null ? 0 : g.player.body, 0, 0, 0);
        c.moverInput(n.body, 0, 0, 0, 0, NPC_ACCEL, 0);   // a person gathers speed and sheds it (the walk has weight): no instant starts
        java.util.Arrays.fill(n.facts, -1);
        n.targetBody = -1;
        n.loaded = true;
        desire(n, A_IDLE);
        if(g.chemistry!=null)g.chemistry.register(n);
    }

    /** An agent for a body that is not a person's (an animal's): its eyes' height and how far it sees. */
    public void agentFor(Npc n, float eye, float sight) {
        n.agent = g.game.reserve(KIND_AGENT);
        g.game.commands().agentCreate(n.agent, policy, n.body, 0, 0, 0, eye, sight, 0.25f, 24, n.team, n.domain.flags | AGENT_DOORS, (int) n.id * 7919);
        java.util.Arrays.fill(n.facts, -1);
        n.targetBody = -1;
        desire(n, A_IDLE);
    }
    /** Walks an NPC toward a point by the travel graph; true once there. */
    public boolean walkTo(Npc n, float x, float z, boolean run, float within) { return brain.goTo(n, x, z, run, within); }
    public boolean rangedPosition(Npc n,Actor target,boolean visible){return brain.rangedPosition(n,target,visible);}
    /** Turns a body toward where it means to face (or where it is going). */
    public void faceAt(Npc n, float dt) { face(n, dt); }

    /**
     * Someone taken out of the world for good (a visitor gone home, a console spawn removed): their body despawns and
     * everything they carried - pack, worn, lodged in them, on their corpse - leaves the item ledger with them.
     */
    public void discard(Npc n) {
        if (n.seatFurniture != 0) brain.seating.drop(n);   // Jim: gone home, the chair stays
        // gone mid-fall: stop waiting for them to get up, or they do, grab their gun off the floor and take it to nowhere
        if (g.reactions != null) g.reactions.cancel(n);
        if (n.ragdoll != 0) { g.game.commands().release(n.ragdoll); n.ragdoll = 0; }
        java.util.function.Consumer<ItemStack> out = new java.util.function.Consumer<>() {
            @Override public void accept(ItemStack s) {
                if (s == null || s.def.natural) return;
                if (s.inner != null) for (ItemStack in : s.inner.stacks()) accept(in);
                g.state.burn(s.def, s.amount);
            }
        };
        for (ItemStack s : n.inv.stacks()) out.accept(s);
        for (ItemStack s : n.eq.stacks()) out.accept(s);
        rpg.actor.Actor body = n;   // (Npc.stuck is its route flag; the body's lodged items are the Actor's)
        for (var lodged : body.stuck) out.accept(lodged.stack());
        body.stuck.clear();
        if (n.corpse != 0 && g.objects.get(n.corpse) instanceof rpg.objects.Corpse c && !c.removed) {
            for (ItemStack s : c.contents.stacks()) out.accept(s);
            c.removed = true;
        }
        n.inv.clear(); n.eq.clear();
        if (n.loaded) despawnBody(n);
        g.npcs.remove(n);
        // gone for good: what people remember of their crimes goes with them (a memory naming nobody in the world was a
        // case with no one to answer it - the world-state invariants flagged it once a visitor who stole had gone home)
        for (Npc o : g.npcs) o.memories.removeIf(m -> m.crime() && m.subject == n.id);
    }
    public void despawnBody(Npc n) {
        if (n.agent != 0) g.game.commands().release(n.agent);
        if (n.body != 0) g.game.commands().release(n.body);
        n.agent = 0; n.body = 0;
        g.interact.cancel(n, "despawned");
    }

    // ------------------------------------------------------------------ steering the agent
    /** The one action this NPC wants now: its desire fact high, the others low (the engine chooses, with inertia). */
    /** Each action's pace (m/s), as the policy gives it. */
    private final float[] actionPace = new float[ACTIONS];
    /** (0.3.6) A person afloat swims no faster than this (m/s); wading, no faster than a walk and a half. */
    public static final float SWIM_PACE = 1.3f;
    /** (0.3.6, gamefixes: bodies kept their land pace in water) the share of its action's pace water leaves someone. */
    private float waterPace(Npc n) {
        if (n.swimMode == rpg.actor.Swimming.NONE) return 1;
        float pace = 0;
        for (int i = 0; i < ACTIONS; i++) if (n.facts[i] >= 1) pace = Math.max(pace, actionPace[i]);
        if (pace <= 0.1f) return 1;
        float cap = n.swimMode == rpg.actor.Swimming.WADE ? g.cfg.walkSpeed * rpg.animal.Species.WADE_PACE : SWIM_PACE;
        return Math.min(1, cap / pace);
    }

    /** Everybody stops where they are. */
    public void holdAll() { for (Npc n : g.npcs) if (n.alive) desire(n, A_HOLD); }
    public void desire(Npc n, int action) {
        if (n.agent == 0) return;
        if ((action == A_RUN || action == A_SPRINT || action == A_COMBAT) && g.city != null && g.city.raids.slowed(n)) action = A_GOTO;   // that is one of his own on the floor
        n.sprinting = action == A_SPRINT;
        for (int i = 0; i < ACTIONS; i++) {
            float v = i == action ? 1f : i == A_IDLE ? 0.08f : 0.02f;
            if (n.facts[i] != v) { n.facts[i] = v; g.game.commands().agentFact(n.agent, i, v); }
        }
    }

    /**
     * How fast someone in a hurry goes (gamefixes: people never sprinted, nor knew when to). A sprint is for what cannot
     * wait - running from danger, after a foe or a fleeing thief, to report a killing, to a wound - and only out of
     * doors, with the breath for it (they set off on 40% of their stamina and give up at 12%), and the way long enough to
     * be worth it. A quarry that only walks is closed on at a jog; the last steps to anywhere are eased into.
     */
    int pace(Npc n, float x, float z, float within) {
        float left = (float) Math.hypot(n.x - x, n.z - z) - within;
        if (left < 1.2f) return A_GOTO;
        Actor quarry = n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.SEARCH ? g.actor(n.fightTarget != 0 ? n.fightTarget : n.hunt != null ? n.hunt.target : 0) : null;
        float quarrySpeed = quarry == null ? 99 : (float) Math.hypot(quarry.vx, quarry.vz);
        boolean urgent = switch (n.goal) {
            case FLEE, HIDE, WARN, AID -> true;
            case FIGHT -> quarry != null && (quarrySpeed > g.cfg.jogSpeed * 0.8f || left > 14);
            case SEARCH -> n.hunt != null && g.time - n.hunt.clueAt < 8;
            case REPORT_CRIME -> { Memory m = null; for (Memory k : n.memories) if (k.crime() && !k.reported) { m = k; break; } yield m != null && (m.kind.equals("MURDER") || m.kind.equals("ASSAULT") || m.kind.equals("ARMED_ASSAULT")); }
            // (a foe that just slipped out of sight is run down at its last place, not strolled after)
            case INVESTIGATE -> n.investigation != null && (n.investigation.stimulus == Investigation.Stimulus.VIOLENCE
                    || n.investigation.plan == Investigation.Plan.CONFRONT && g.time - n.investigation.lastClue < 8);
            default -> false;
        };
        boolean wounded = n.hp < n.maxHp() * 0.3f && n.goal != Brain.Goal.FLEE;
        boolean indoors = g.vox.skyLight((int) Math.floor(n.x), (int) Math.floor(n.y + 1), (int) Math.floor(n.z)) < 0.2f;
        float breath = n.stamina / n.maxStamina();
        boolean sprint = urgent && !wounded && !indoors && n.carryBody == 0 && left > 6 && breath > (n.sprinting ? 0.12f : 0.4f);
        return sprint ? A_SPRINT : A_RUN;
    }

    public void target(Npc n, long body) {
        if (n.agent == 0 || n.targetBody == body) return;
        n.targetBody = body;
        g.game.commands().agentTarget(n.agent, body, 0, 0, 0);
    }

    public void combatGoal(Npc n, float x, float z) {
        Actor target = g.actor(n.fightTarget);
        float y = target == null ? n.y : target.y;
        if (!n.hasGoalPos || Math.hypot(n.gx - x, n.gz - z) > 0.35 || Math.abs(n.gy - y) > 0.4f) {
            n.gx = x; n.gy = y; n.gz = z; n.hasGoalPos = true;
            g.game.commands().agentGoal(n.agent, x, y, z);
        }
        desire(n, A_COMBAT);
    }

    /**
     * A chase given up on purpose (an outlaw too far from its camp): the quarry is let go - what it knows of them is
     * marked looked into and any look-about for them dropped - so it walks home instead of turning back to every
     * glimpse and turning home again (gamefixes: AI choices flip-flopping each second).
     */
    /** (0.3.3) A beast given up on lately (no clear shot at it) that is not coming for them now: let be for two minutes. */
    private boolean letBe(Npc n, Actor an) {
        Stealth.Aware w = n.aware.get(an.id);
        return w != null && g.time - w.settledAt < 120 && !(n.cs.lastAttacker == an.id && g.time - n.cs.lastHurt < 15) && an.cs.phase == Actor.Combat.Phase.IDLE;
    }

    void giveUp(Npc n, long quarry) {
        Stealth.Aware w = n.aware.computeIfAbsent(quarry, k -> new Stealth.Aware());
        w.settledAt = g.time;
        if (n.investigation != null && n.investigation.subject == quarry) n.investigation = null;
    }

    /** Closing on a foe: the careful fighting step only for the last few metres; from farther, a jog or a sprint (pace). */
    public void closeIn(Npc n, float x, float z) {
        combatGoal(n, x, z);
        if (Math.hypot(n.x - x, n.z - z) > 4.5f) desire(n, pace(n, x, z, 0));
    }

    // ------------------------------------------------------------------ the frame
    private double watchAt;
    /** A mind that takes over a tenth of a second in one tick is named on the console (rpg.slowProbe: the stress tests). */
    static final boolean SLOW_PROBE = Boolean.getBoolean("rpg.slowProbe");
    public int offstageSteps() { return offstageSim.steps; }
    private Offstage offstageSim;

    /** Gunfight chatter read off what's happening (FightTalk), shared with the tactics that call flanks and cover. */
    private FightTalk fightTalk;
    FightTalk fightTalk() { if (fightTalk == null) fightTalk = new FightTalk(g); return fightTalk; }
    /** The player's switched themself off (invisible): whoever was on to them isn't, and doesn't remember why. */
    private void lose() {
        long me = g.player.id;
        for (Npc n : g.npcs) {
            n.aware.remove(me);
            if (n.fightTarget == me) { n.fightTarget = 0; n.cs.cancel(); n.nextThink = 0; }
            if (n.hunt != null && n.hunt.target == me) { n.hunt = null; n.nextThink = 0; }
            if (n.provokedBy == me) { n.provokedBy = 0; n.provokedUntil = -1; }
            if (n.lookAt == me) { n.lookAt = 0; n.lookUntil = -1; }
            if (n.fearOf == me) { n.fearOf = 0; n.nextThink = 0; }
            n.hostileToPlayer = false;
        }
    }
    private boolean warmed;
    /** Every class off the disk while you're still looking at the loading screen. The first of anything used to cost up to 100 ms, mid-street. */
    private static void readAhead() {
        Thread t = new Thread(() -> {
            int n = 0; long at = System.nanoTime();
            try {
                Class.forName("dark.ai.GangTalk"); Class.forName("rpg.audio.SpeechTrack");
                var names = new java.util.ArrayList<String>(); var from = java.nio.file.Path.of(AiSystem.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                if (java.nio.file.Files.isDirectory(from)) { for (String top : new String[]{"rpg", "dark"}) try (var all = java.nio.file.Files.walk(from.resolve(top))) { all.forEach(p -> names.add(from.relativize(p).toString())); } }
                else try (var jar = new java.util.jar.JarFile(from.toFile())) { jar.stream().forEach(e -> names.add(e.getName())); }
                for (String s : names) { s = s.replace('\\', '/'); if (!s.endsWith(".class") || !s.startsWith("rpg/") && !s.startsWith("dark/") || s.contains("Checks")) continue; try { Class.forName(s.substring(0, s.length() - 6).replace('/', '.'), false, AiSystem.class.getClassLoader()); n++; } catch (Throwable e) { /* it'll complain itself if it's ever needed */ } }
            } catch (Throwable e) { System.out.println("[Load] couldn't read ahead: " + e); }
            if (Rpg.PROF) System.out.printf("[Load] read %d classes ahead in %.0f ms%n", n, (System.nanoTime() - at) / 1e6);
        }, "read-ahead");
        t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
    }
    public void update(float dt) {
        if (g.player != null) {
            if (!warmed) { warmed = true; readAhead(); if (g.vox.sizeX() * (long) g.vox.sizeZ() < 700 * 700) g.vox.navigation.warm(); else g.vox.navigation.warmAround(g.player.x, g.player.z, 48); }
            g.vox.navigation.warmStep(g.player.x, g.player.z);
        }
        if (g.notarget()) lose();
        fightTalk().update();
        brain.seating.chairs(dt);   // (0.4.7) chairs drawn out and pushed in
        if (offstageSim == null) offstageSim = new Offstage(g, this);
        offstageSim.update();
        if (g.scripted && System.getenv("RPG_WATCH") != null && g.time > watchAt) {
            watchAt = g.time + 0.5;
            for (Npc n : g.npcs) if (java.util.Arrays.asList(System.getenv("RPG_WATCH").split(",")).contains(n.name))
                System.out.printf("      [watch] " + n.name + " t %.1f %s at (%.2f, %.2f) v (%.2f, %.2f) goal (%.1f, %.1f) %s route %d inv %s last %s%n", g.time, n.goal, n.x, n.z, n.vx, n.vz, n.gx, n.gz, n.nativeAction, n.routeCells, n.inv.stacks(), n.lastOutcome);
        }
        arms.tick();
        grief.update();
        // Route planning has a shared per-tick budget. Rotate priority so asking
        // for a route late in roster order cannot starve the same residents.
        int count = g.npcs.size();
        int first = count == 0 ? 0 : Math.floorMod(g.state.tick, count);
        for (int i = 0; i < count; i++) {
            Npc n = g.npcs.get((first + i) % count);
            if (!n.alive) { if (n.seatFurniture != 0) brain.seating.drop(n); continue; }   // (the city's dead stay dead: a body for the police, never a respawn). Jim: he doesn't keep the chair either
            if (!n.loaded) continue;
            if (n.staged) { footsteps(n, dt); continue; }   // Hoodie: he's in a scene, the script does the thinking
            nightTorch(n);
            keepArms(n);
            // (0.2.1, gamefixes: heavy stuttering on the larger map) far from the player and about their ordinary day, a
            // resident is simulated at a quarter of the rate - the time saved up and spent on its own frame - and its
            // agent ticks slower; near the player, or in a fight, a flight or a hunt, every frame as before
            boolean far = farAway(n);
            int lod = far ? 4 : 1;
            n.lodDt += dt;
            if (far && Math.floorMod(g.state.tick + n.id, lod) != 0) continue;
            float step = n.lodDt; n.lodDt = 0;
            // (0.2.2) an NPC with a hurt leg goes slower as well as limping (the player only limps)
            float legs = g.gore == null ? 1 : Math.max(0.35f, g.gore.legs(n));
            // (0.3.6, gamefixes: the society only worked near the player) a resident far off is thought for less often, but
            // walks at its own pace: its agent used to be slowed to half, so every errand away from the player took twice as long
            g.game.commands().agentRate(n.agent, n.cs.frozenT > 0 || n.cs.heldT > 0 || g.time < n.waitUntil ? 0.001f : n.actionRate() * n.pace * n.drug(dark.life.Habits.Stat.SPEED) * (n.cs.slowT > 0 ? 0.6f : 1) * legs * waterPace(n) * (1 - 0.18f * n.grief) * (1 + 0.15f * n.rainCover));   // (0.5.1) a quicker step out in the rain
            stealth.update(n, step);
            if (g.traversal.update(n, step)) continue;
            if (n.reacting) { brain.seating.drop(n); if (g.city != null) g.city.floorMind.tick(n); continue; }           // off balance in Sydney's hands: no thinking, no walking, until back on their feet
            long slowAt = SLOW_PROBE ? System.nanoTime() : 0;
            if (g.time >= n.nextThink) { brain.think(n); decisions++; if (n.goal != Brain.Goal.SLEEP) offFurniture(n); }
            Actor elevated = n.goal == Brain.Goal.FIGHT ? g.actor(n.fightTarget) : null;
            if (elevated != null && elevated.y > n.y + 0.75f && g.traversal.begin(n, (float) Math.atan2(-(elevated.x - n.x), -(elevated.z - n.z))) && g.traversal.update(n, step)) continue;
            g.game.commands().agentFact(n.agent,15,Brain.canUseLadders(n)?1:-1);
            if (g.city == null || !g.city.windows.act(n)) brain.act(n, step);
            if (SLOW_PROBE && System.nanoTime() - slowAt > 100_000_000L) System.out.printf("[slow mind] %s %s goal %s (%s) %.0f ms%n", n.name, n.role, n.goal, n.lastOutcome, (System.nanoTime() - slowAt) / 1e6);
            n.diary.note(g.state.minutes, n.lastOutcome);
            if (n.stuck && (n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.FLEE || n.goal == Brain.Goal.RETURN) && n.hasGoalPos) {
                float heading = (float) Math.atan2(-(n.gx - n.x), -(n.gz - n.z));
                if (g.traversal.begin(n, heading) && g.traversal.update(n, step)) continue;
            }
            // (0.3.9) a rider's body is the saddle's (Riding.place): the walking body is not driven under it
            if (n.riding != 0) { if (n.speech != null && g.time > n.speechUntil) n.speech = null; continue; }
            g.game.commands().moverInput(n.body, 0, 0, 0, 0, n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.FLEE ? NPC_ACCEL : n.facts[A_IDLE] >= 1 || n.facts[A_HOLD] >= 1 ? PULL_UP : SET_OFF, MOVER_STANCE_ONLY | (n.sneaking ? MOVER_CROUCH : 0));
            if (g.city != null && (g.city.smart.exchange.on(n) || g.city.smart.beds.hold(n, step))) { if (n.speech != null && g.time > n.speechUntil) n.speech = null; continue; }
            brain.seating.hold(n);   // (0.3.9) held in the seat it still wants, or up out of the one it no longer does
            face(n, step);
            if (n.speech != null && g.time > n.speechUntil) n.speech = null;
            if (!far) { footsteps(n, step); carriage(n, step); }
        }
        rumors.update();
        abstractSim();
    }

    /**
     * Where the body faces, turned at a body's pace (it never snaps round): the way the mind wants it to face when it has
     * a reason (a foe, a tree being cut, someone it talks to), else the way it is walking, else the way its agent looks.
     * The head looks a little further: at the player when they are close and in sight, at a foe always.
     */
    /**
     * (0.4.2, gamefixes: people such as Elowen just stared at the player) whether a person holding still turns to what
     * their agent watches. Every agent watches the player by default (for its eyes), so a person with nothing to do faced
     * the player wherever they went; now only one with a reason does - a fight, a watch or a warning, a search or a
     * look into something, a talk, or a moment of interest in them - and everyone else keeps their own heading.
     */
    private boolean heedsTarget(Npc n) {
        if (n.targetBody > 0 && (g.player == null || n.targetBody != g.player.body)) return true;
        return switch (n.goal) {
            case FIGHT, WATCH, WARN, SEARCH, INVESTIGATE, FOLLOW, HELD, LOOK -> true;
            default -> g.time < n.watchUntil || n.speechUntil > g.time;
        };
    }

    /** (0.4.4) The spin guard's window (s): a whole turn of heading inside it, without leaving a metre, is a spin. */
    static final float SPIN_WINDOW = rpg.Tuning.f("ai.spinWindow", 3f);

    private void face(Npc n, float dt) {
        float k = 1 - (float) Math.exp(-dt / 0.12f);
        n.svx += (n.vx - n.svx) * k; n.svz += (n.vz - n.svz) * k;
        float speed = (float) Math.hypot(n.svx, n.svz);
        boolean committed=n.cs.busy() || n.working!=null;
        // (0.4.4, gamefixes: NPCs sometimes spun in circles) a body circling a spot it cannot settle on - a goal a hair out of
        // reach, a shuffle against something in its way - turns its walking heading round and round without going
        // anywhere: a whole turn of it within a metre of where it stood, inside a few seconds, is taken as having arrived
        // (it stops, keeps its heading, and its mind plans afresh)
        if (n.goal != Brain.Goal.FIGHT && n.goal != Brain.Goal.FLEE) {
            if (Float.isNaN(n.spinX) || Math.hypot(n.x - n.spinX, n.z - n.spinZ) > 1.0f || g.time - n.spinSince > SPIN_WINDOW) { n.spinX = n.x; n.spinZ = n.z; n.spinSince = g.time; n.spinTurn = 0; n.spinLast = Float.NaN; }
            if (speed > 0.25f) {
                float h = (float) Math.atan2(-n.svx, -n.svz);
                if (!Float.isNaN(n.spinLast)) n.spinTurn += Math.abs(Actor.wrap(h - n.spinLast));
                n.spinLast = h;
                if (n.spinTurn > Math.PI * 2) {
                    n.spins++; n.spinX = Float.NaN;
                    n.wantYaw = n.yaw; n.svx = n.svz = 0; n.hasGoalPos = false; n.nextThink = 0;
                    desire(n, A_HOLD);
                    return;
                }
            }
        }
        if (!committed && speed > 0.8f && n.goal != Brain.Goal.FIGHT && !n.entering(g.time)) n.wantYaw = Float.NaN;
        // standing with nothing to face, the body keeps its heading - unless its agent holds it facing something
        float target = committed && n.goal != Brain.Goal.FIGHT ? n.cs.busy() || Float.isNaN(n.wantYaw) ? n.yaw : n.wantYaw
                : !Float.isNaN(n.wantYaw) ? n.wantYaw : speed > 0.4f ? (float) Math.atan2(-n.svx, -n.svz) : n.nativeAction.startsWith("hold") && heedsTarget(n) ? n.agentYaw : n.yaw;
        // a heading within a hair of the present one is no reason to turn (an agent's facing wobbles by a degree or two)
        if (Math.abs(Actor.wrap(target - n.yaw)) < 0.03f) target = n.yaw;
        float rate = n.goal == Brain.Goal.FIGHT ? 9f : speed > 3f ? 4.5f : 6.5f;
        n.turnToward(target, rate, dt);
        Actor focus = n.fightTarget != 0 ? g.actor(n.fightTarget) : null;
        if (focus == null && g.city != null && g.city.banter.open(n) != 0) focus = g.actor(n.lookAt);   // David: feet open, eyes on whoever you talkin' to. You can stare at the player after the punchline
        if (focus == null && !g.notarget() && n.distTo(g.player) < 4.5f && g.player.alive && Math.abs(Actor.wrap((float) Math.atan2(-(g.player.x - n.x), -(g.player.z - n.z)) - n.yaw)) < 1.4f) focus = g.player;
        float look = focus != null ? (float) Math.atan2(-(focus.x - n.x), -(focus.z - n.z)) : n.yaw;
        if (n.fightTarget == 0 && g.city != null) { float eyes = g.city.banter.light.eyes(n); if (!Float.isNaN(eyes)) look = eyes; }
        n.aimYaw = n.yaw + Math.max(-1.1f, Math.min(1.1f, Actor.wrap(look - n.yaw)));
    }

    /**
     * (0.3.1, gamefixes: human contextual animation and AI) the carriage the moment asks for: someone not in the fight
     * with a blade swung or a blow landing within a few metres flinches and covers up (the more timid, the more); out
     * under an open sky in the rain, walking about their business, a hand goes up over the brow. Eased both ways.
     */
    void carriage(Npc n, float dt) {
        float cower = 0;
        if (!n.combatant() && n.goal != Brain.Goal.FIGHT && !n.reacting) {
            for (Actor o : swinging()) {
                if (o == n || !o.alive) continue;
                float d = n.distTo(o);
                if (d < 4f) cower = Math.max(cower, (float) Math.sqrt(1 - d / 4f) * (1.5f - bravery(n)) * (o.cs.move == rpg.actor.Actor.Combat.Move.HEAVY ? 1.15f : 1f));
            }
            if (g.time - n.cs.lastHurt < 0.8) cower = 1;
        }
        // (0.5.1) the crack of a lightning strike close by: a flinch, the shoulders up and the arms in, gone in a moment
        float since = (float) (g.time - n.startleAt);
        if (since < STARTLE_FOR && n.goal != Brain.Goal.FIGHT) cower = Math.max(cower, n.startleK * (1 - since / STARTLE_FOR));
        n.cower += (Math.min(1, cower) - n.cower) * Math.min(1, dt * (cower > n.cower ? 12 : 3));
        // hands up under a gun go up fast and come down slow; the hands over a crying face the same
        float up = g.time < n.handsUpUntil ? 1 : 0, sob = g.time < n.sobUntil ? 1 : 0;
        float dk = g.time < n.duckUntil && n.restraint == 0 && !n.reacting ? 1 : 0; n.ducked += (dk - n.ducked) * Math.min(1, dt * (dk > n.ducked ? 7 : 3)); up *= 1 - dk; n.cower = Math.max(n.cower, n.ducked);
        n.handsUp += (up - n.handsUp) * Math.min(1, dt * (up > n.handsUp ? 9 : 2.5f));
        n.sob += (sob - n.sob) * Math.min(1, dt * (sob > n.sob ? 5 : 2.5f));
        var w = g.timeSystem.weather;
        boolean rain = w.rain > 0.35f && n.goal != Brain.Goal.FIGHT && n.goal != Brain.Goal.FLEE && n.main() == null
                && g.vox.skyLight((int) Math.floor(n.x), (int) Math.floor(n.eyeY() + 1), (int) Math.floor(n.z)) > 0.6f && Math.hypot(n.vx, n.vz) > 0.4f;
        // (0.3.4, gamefixes: polish the rain cover) any real rain puts the whole hand up (a half-raised arm read as a
        // fidget), raised briskly and lowered a moment after coming in under cover
        n.rainCover += ((rain ? 1 : 0) - n.rainCover) * Math.min(1, dt * (rain ? 5 : 2.5f));
        // (0.5.1) a loss carried: bowed (not in a fight or a flight)
        float sorrow = n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.FLEE ? 0 : Grief.level(g, n);
        n.grief += (sorrow - n.grief) * Math.min(1, dt * 0.8f);
        // (0.3.3, gamefixes: human contextual dynamic animations) standing idle by a fire in the cool of the evening or the
        // night, the hands go out to it; out under the open sky at night (or in the snow) with nothing in the hands and no
        // fire near, the arms are hugged in against the cold. Both give way to anything the body is busy with.
        double hour = g.state.hourOfDay();
        float cold = Math.max(hour >= 19 || hour < 6.5 ? 1f : hour >= 17.5 ? (float) (hour - 17.5) / 1.5f : 0f, Math.min(1, w.snowCover * 1.5f));
        // (0.5.1, gamefixes: systems interconnected) the air's own cold (Breath.chill) and wet clothes (Soak) are felt too:
        // a soaked traveller warms the hands at a fire by day, and hugs the arms in standing out in a cold rain
        if (g.breath != null) cold = Math.max(cold, g.breath.chill());
        cold = Math.max(cold, Math.min(1, n.wet * 0.85f));
        boolean idleHands = n.main() == null && n.goal != Brain.Goal.FIGHT && n.goal != Brain.Goal.FLEE && n.goal != Brain.Goal.SLEEP && !n.reacting
                && n.cower < 0.05f && (n.speech == null || g.time > n.speechUntil);
        float still = (float) Math.hypot(n.vx, n.vz);
        float warm = 0;
        if (idleHands && cold > 0.2f && still < 0.3f) for (float[] f : fires()) {
            float d = (float) Math.hypot(f[0] - n.x, f[1] - n.z);
            if (d < 3.2f && d > 0.6f) { warm = Math.max(warm, Math.min(1, (3.2f - d) / 1.2f) * cold); n.aimYaw = (float) Math.atan2(-(f[0] - n.x), -(f[1] - n.z)); }
        }
        boolean outside = g.vox.skyLight((int) Math.floor(n.x), (int) Math.floor(n.eyeY() + 1), (int) Math.floor(n.z)) > 0.6f;
        float chill = idleHands && warm < 0.1f && outside && still < 1.6f && n.goal != Brain.Goal.WORK ? cold * 0.9f : 0;
        n.warmHands += (warm - n.warmHands) * Math.min(1, dt * 2.5f);
        n.chill += (chill - n.chill) * Math.min(1, dt * 1.5f);
    }

    /** (0.3.3, optimization) Who is mid-blow this tick, gathered once for everyone's carriage (it was every actor, per NPC, per frame). */
    private final java.util.List<Actor> swingingNow = new java.util.ArrayList<>();
    private double swingingAt = -1;
    private java.util.List<Actor> swinging() {
        if (swingingAt == g.time) return swingingNow;
        swingingAt = g.time; swingingNow.clear();
        for (Actor o : g.actors()) if (o.alive && o.cs.phase != rpg.actor.Actor.Combat.Phase.IDLE && o.cs.move != null) swingingNow.add(o);
        return swingingNow;
    }
    /** Where fires burn now (x, z), refreshed twice a second for everyone's carriage. */
    private final java.util.List<float[]> fireSpots = new java.util.ArrayList<>();
    private double fireSpotsAt = -1;
    /**
     * (0.5.1, gamefixes: systems interconnected - the weather and the townsfolk) A lightning strike at (x, z): everyone
     * near enough flinches - harder the nearer, half as hard under a roof - and those not busy turn to look where it
     * fell; the nearest one out in the open says so.
     */
    public void thunderclap(float x, float z) {
        Npc nearest = null; float nd = STARTLE_SAY;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.offstage) continue;
            float d = (float) Math.hypot(n.x - x, n.z - z);
            if (d > STARTLE_REACH) continue;
            boolean open = g.vox.skyLight((int) Math.floor(n.x), (int) Math.floor(n.eyeY() + 1), (int) Math.floor(n.z)) > 0.6f;
            n.startleAt = g.time; n.startleK = (1 - d / STARTLE_REACH) * (open ? 1 : 0.5f) * (1.3f - 0.6f * bravery(n));
            n.startleX = x; n.startleZ = z;
            boolean busy = n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.FLEE || n.reacting || n.goal == Brain.Goal.SLEEP;
            if (!busy && n.startleK > 0.25f) n.aimYaw = (float) Math.atan2(-(x - n.x), -(z - n.z));
            if (!busy && open && d < nd && (n.speech == null || g.time > n.speechUntil)) { nd = d; nearest = n; }
        }
        if (nearest != null) {
            String[] lines = {"Whoa! That was close!", "That one hit right nearby!", "Get away from the trees!", "Did you see that?"};
            say(nearest, lines[(int) Math.floorMod(nearest.id + (long) g.time, lines.length)]);
        }
        if (g.player != null && g.fx != null) {
            float d = (float) Math.hypot(g.player.x - x, g.player.z - z);
            if (d < STARTLE_REACH * 0.6f) g.fx.shake = Math.max(g.fx.shake, 0.35f * (1 - d / (STARTLE_REACH * 0.6f)));
        }
    }
    static final float STARTLE_REACH = rpg.Tuning.f("ai.startleReach", 60f), STARTLE_SAY = rpg.Tuning.f("ai.startleSay", 30f), STARTLE_FOR = rpg.Tuning.f("ai.startleSeconds", 0.9f);

    public java.util.List<float[]> fires() {
        if (g.time - fireSpotsAt < 0.5 && fireSpotsAt >= 0) return fireSpots;
        fireSpotsAt = g.time; fireSpots.clear();
        for (var o : g.objects.all()) if (o instanceof rpg.objects.Fire f && !f.removed) fireSpots.add(new float[]{f.x, f.z});
        return fireSpots;
    }

    /** Footfalls near the player, one per planted foot, in time with the gait the figure is drawn walking. */
    private void footsteps(Npc n, float dt) {
        float speed = (float) Math.hypot(n.vx, n.vz);
        // (0.3.6, gamefixes: a bird in flight made footstep noises) one in the saddle walks nowhere: the mount carries them
        if (!n.grounded || n.riding != 0 || speed < rpg.actor.Gait.STILL || g.sfx == null || n.distTo(g.player) > 16) { n.stepClock = 0.5f; return; }
        int planted = n.newFootPlants();
        if (planted < 0) n.stepClock += dt * rpg.actor.Gait.steps(speed, n.sneaking);
        else n.stepClock = planted > 0 ? 1 : Math.min(n.stepClock, 0.99f);
        if (n.stepClock >= 1) { n.stepClock -= 1; g.sfx.footstep(n, Math.min(1, speed / 5f)); g.footfall(n, Math.min(1, speed / 5f)); }
    }

    /** After the frame: where the engine put each body, what its agent is doing. */
    public void afterFrame(Snapshots.Bodies bodies, Snapshots.Agents agents) {
        for (Npc n : g.npcs) {
            // a body to search lies where the ragdoll lies
            if (!n.alive && n.ragdoll != 0) {
                Snapshots.Ragdoll rd = bodies.ragdoll(n.ragdoll);
                if (rd != null) {
                    if(n.posePts==null || n.posePts.length!=rd.p.length)n.posePts=new float[rd.p.length];
                    System.arraycopy(rd.p,0,n.posePts,0,rd.p.length); n.poseAt=g.time;
                    n.x = rd.comX; n.z = rd.comZ;
                    if (offshore(n.x,n.z)) afloat(n);
                    float low = rd.p[1]; for (int k = 1; k < RD_PARTICLES; k++) low = Math.min(low, rd.p[k * 3 + 1]);
                    n.y = Math.max(0, low - 0.1f);
                    n.poseX=n.x; n.poseY=n.y; n.poseZ=n.z; n.poseYaw=n.yaw;
                    if (n.corpse != 0 && g.objects.get(n.corpse) instanceof rpg.objects.Corpse c) { c.x = rd.comX; c.z = rd.comZ; c.y = n.y + 0.2f; }
                    // the dead stay dead (gamefixes): a body of the dead that Sydney reports as anything but dying or done -
                    // standing, stepping, getting up - is told again, at once, that it is dead
                    if (rd.state != SYDNEY_DEAD && rd.outcome != OUTCOME_DEAD) { g.game.commands().ragdollControl(n.ragdoll, CONTROL_DIE, 1); deathsReasserted++; }
                    n.x = rd.comX; n.z = rd.comZ;
                }
            }
            if (!n.alive || !n.loaded) continue;
            Snapshots.Mover m = bodies.mover(n.body);
            if(m==null && !n.reacting && n.ragdoll==0) {
                if(n.missingBodySince<0)n.missingBodySince=g.time;
                if(g.time-n.missingBodySince>0.75) {
                    n.body=0;if(n.agent!=0)g.game.commands().release(n.agent);n.agent=0;
                    spawnBody(n);n.missingBodySince=-1;
                    g.state.commit("NpcBodyRecovered",0,n.id,n.homeJurisdiction,0,"restored missing mover without changing resident state");
                }
            } else n.missingBodySince=-1;
            if (m != null) { covered(n, m); n.x = m.x; n.y = m.y; n.z = m.z; n.grounded = m.grounded || n.seated || n.riseSince >= 0; n.crouched = m.crouched; n.onLadder=rpg.world.Blocks.ladder(g.vox.block((int)Math.floor(m.x),(int)Math.floor(m.y),(int)Math.floor(m.z))) || rpg.world.Blocks.ladder(g.vox.block((int)Math.floor(m.x),(int)Math.floor(m.y)-1,(int)Math.floor(m.z))); n.climbVelocity=m.vy;
                // (0.3.0) on a ladder an NPC faces it and climbs it rung by rung, as the player does (Ladders)
                if (n.onLadder && !n.grounded) {
                    int lx=(int)Math.floor(m.x),ly=(int)Math.floor(m.y),lz=(int)Math.floor(m.z);
                    if(!rpg.world.Blocks.ladder(g.vox.block(lx,ly,lz)))ly--;
                    float[] front=rpg.actor.Ladders.front(g,lx,ly,lz);
                    n.ladderNX=front[0];n.ladderNZ=front[1];n.yaw=(float)Math.atan2(front[0],front[1]);n.wantYaw=n.yaw;
                    n.climbPhase=n.y/rpg.actor.Ladders.RUNG;
                } }
            // a sprint costs breath as the player's does
            if (n.sprinting && Math.hypot(n.vx, n.vz) > g.cfg.jogSpeed) { n.stamina = Math.max(0, n.stamina - g.cfg.staminaSprint * n.drug(dark.life.Habits.Stat.SPRINT) * n.drug(dark.life.Habits.Stat.DRAIN) * (float) g.lastDt); n.cs.regenDelay = 0.6f; }
            Snapshots.Agent a = agents.agent(n.agent);
            if (a != null) {
                n.agentYaw = a.yaw;
                n.routeCells = a.routeCells;
                n.stuck = a.stuck;
                if (!n.stuck && Math.hypot(n.vx,n.vz)>0.2f && n.lastOutcome.startsWith("route blocked")) n.lastOutcome="route resumed";
                n.nativeAction = a.action >= 0 && a.action < ACTIONS ? ACTION_NAMES[a.action] : "-";
            }
        }
    }

    /** A cell a body can stand in: a floor under it, nothing solid at the feet or the head. */
    private boolean standable(int x, int z) {
        return g.vox.solid(x, rpg.world.Ground.cell(x, z) - 1, z) && !g.vox.solid(x, rpg.world.Ground.cell(x, z), z) && !g.vox.solid(x, rpg.world.Ground.cell(x, z) + 1, z) && g.vox.block(x, rpg.world.Ground.cell(x, z) - 1, z) != rpg.world.Blocks.WATER
                && g.vox.block(x, rpg.world.Ground.cell(x, z), z) != rpg.world.Blocks.EMBERS;
    }

    // ------------------------------------------------------------------ engine events
    public void agentAction(long agent, int action, int previous) { decisions++; }
    public void agentSees(long agent, long other) { Npc n = byAgent(agent); if (n != null) { n.seesTarget = true; sightings++; } }
    public void agentLost(long agent, long other) { Npc n = byAgent(agent); if (n != null) n.seesTarget = false; }
    public void agentArrived(long agent, long target) { arrivals++; }
    public void agentHeard(long agent, int loudness) { Npc n = byAgent(agent); if (n != null) { heardAt.put(n.id, g.time); heardEvents++; } }
    public void agentStuck(long agent) {
        Npc n = byAgent(agent);
        if (n == null) return;
        if (g.city != null && g.city.life.quarrels.in(n)) { n.hasGoalPos = false; return; }   // Simon: he's not lost, there's a bloke in front of him. That's the point
        stuckEvents++;
        if (n.goal != Brain.Goal.SLEEP && offFurniture(n)) return;
        n.navPauseUntil=Math.min(g.time+2,n.routeBook.failed(n,g.time));
        // (0.4.9, gamefixes: NPC AI must work fully - a mortician stalled for hours on a hillside, pausing and
        // re-planning the same route) the engine's stalls toward the same destination are counted as the walk's own are,
        // so the second plans the way cell by cell and the later ones take the step (or, unseen, the place itself)
        if (n.legs != null) {
            if (Math.hypot(n.stuckGoalX - n.legsX, n.stuckGoalZ - n.legsZ) < 1.0f) n.stuckGoalCount++;
            else { n.stuckGoalX = n.legsX; n.stuckGoalZ = n.legsZ; n.stuckGoalCount = 1; }
        }
        n.lastOutcome = "route blocked while " + n.goal.toString().toLowerCase() + "; replanning";
        if (n.goal == Brain.Goal.WANDER) {
            // The next thought chooses a fresh target; do not turn a failed stroll into an idle wait.
            n.lastOutcome = "route blocked; choosing another way";
        }
        // (0.3.8) a crate or a barrel in the way: shoved aside (or broken through), and on they go
        if (smashing.blocked(n)) { n.navPauseUntil = g.time + 0.6; return; }
        // no way to the one they meant to talk with: someone else, or back to the day, rather than the same wall again
        if (n.goal == Brain.Goal.SOCIALIZE && n.socialPartner != 0) { n.unreachable.put(n.socialPartner, g.time + 150); n.socialPartner = 0; }
        var blocked=new Memory("BLOCKED",0,0,Places.jurisdiction(n.gx,n.gz),g.state.minutes,1,"personal",0,0,"the route is obstructed");blocked.navKnown=true;blocked.navX=n.gx;blocked.navY=n.goalY;blocked.navZ=n.gz;n.remember(blocked, Npc.MEMORIES);
        g.state.commit("NpcStuck", n.id, 0, Places.jurisdiction(n.x, n.z), 0, n.goal + String.format(" to (%.1f, %.1f)", n.gx, n.gz));
        // directions are for people out for a walk, not somebody working a call or being shot at
        boolean busy = n.goal == Brain.Goal.DUTY || n.goal == Brain.Goal.SEARCH || n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.FLEE || n.hunt != null;
        if (!busy) for(Npc neighbour:g.npcs)if(neighbour!=n && neighbour.alive && neighbour.loaded && neighbour.fightTarget==0 && neighbour.distTo(n)<4 && g.vox.sight(n.x,n.eyeY(),n.z,neighbour.x,neighbour.eyeY(),neighbour.z)){
            say(n,"Is there another way through?");int learned=share(neighbour,n);
            reply(neighbour,learned>0?"I'll tell you the way I know.":"I don't know another way through.");break;
        }
        n.hasGoalPos = false;
        n.legs = null;   // plan the trip again from where it stands
        n.nextThink = 0;
        // off the walkable ground (over the water at a bank's edge, wedged at a wall): a step back onto the nearest
        // cell that has a floor and room to stand, from where routes exist again
        int bx = (int) Math.floor(n.x), bz = (int) Math.floor(n.z);
        // (0.2.2, gamefixes: NPCs teleported while in a fight) in a fight it is a step to the very next cell at most, and
        // not at all for a moment after a blow - a knock-back that ends at a wall settles where it lies
        boolean fighting = n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.FLEE || g.time - n.cs.lastHurt < 1.5;
        if (n.alive && n.loaded && !n.reacting && n.ragdoll == 0 && n.carryBody == 0 && !g.law.inCustody(n) && (!Float.isFinite(g.vox.standY(n.x,n.y,n.z)) || Math.abs(g.vox.standY(n.x,n.y,n.z)-n.y)>1.2f) && !(fighting && g.time - n.cs.lastHurt < 1.5)) {
            for (int ring = 1; ring <= (fighting ? 1 : 3); ring++) {
                float best = Float.MAX_VALUE; int cx = 0, cz = 0;
                for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring || !standable(bx + dx, bz + dz)) continue;
                    float d = (float) Math.hypot(bx + dx + 0.5f - n.x, bz + dz + 0.5f - n.z);
                    if (d < best) { best = d; cx = bx + dx; cz = bz + dz; }
                }
                if (best < Float.MAX_VALUE) {
                    // (0.2.9, gamefixes: NPCs still popped about mid-fight) in a fight the step is walked, not jumped
                    if (fighting) combatGoal(n, cx + 0.5f, cz + 0.5f);
                    else brain.nudge(n, cx + 0.5f, rpg.world.Ground.at(cx + 0.5f, cz + 0.5f), cz + 0.5f, "back on the floor");
                    g.state.commit("NpcUnstuck", n.id, 0, Places.jurisdiction(n.x, n.z), 0, String.format("%s back onto (%d, %d)", fighting ? "walked" : "stepped", cx, cz));
                    break;
                }
            }
        }
        if (n.goal == Brain.Goal.PATROL) n.patrolIndex++;
        if (n.goal == Brain.Goal.WORK) {
            g.repairs.abandon(n);
            for (var node : g.objects.nodes) if (Math.hypot(node.x-n.legsX,node.z-n.legsZ)<3) n.unreachable.put(node.id,g.time+45);
            brain.resetJob(n); g.interact.cancel(n, "stuck");
        }
    }


    // ------------------------------------------------------------------ social intent (KLASP): how a resident takes it
    /** Provoked past patience: they square up to the one who did it - a brawl with fists, for a minute at most. */
    public void provoked(Npc n, Actor by) {
        if (n == null || by == null || !n.alive) return;
        n.provokedBy = by.id; n.provokedUntil = g.time + 60;
        n.fightTarget = by.id; n.fearOf = 0; n.nextThink = 0;
        g.state.commit("Provoked", by.id, n.id, Places.jurisdiction(n.x, n.z), 0, n.name + " squares up to " + by.name);
    }
    /** Frightened off by someone: they get away from them and keep clear for a while (the same fear a witness has). */
    public void scare(Npc n, Actor by) {
        if (n == null || by == null || !n.alive || n.combatant()) return;
        n.fearOf = by.id; n.fearX = by.x; n.fearZ = by.z; n.fearSeenAt = g.time; n.hideSet = false; n.nextThink = 0;
    }
    /** Talked down: a brawl started by provocation ends, and they go back to what they were doing. */
    public void calm(Npc n) {
        if (n == null) return;
        if (n.fightTarget == n.provokedBy) n.fightTarget = 0;
        n.provokedBy = 0; n.provokedUntil = -1; n.fearOf = 0; n.nextThink = 0;
    }

    private Npc byAgent(long agent) { for (Npc n : g.npcs) if (n.agent == agent) return n; return null; }

    // ------------------------------------------------------------------ perception and judgement
    /** Whether an NPC can see an actor: plainly (in its eyes' cone, lines clear, lit enough), or at all once alert to them (Stealth). */
    public boolean canSee(Npc n, Actor a) {
        if (!n.alive || !n.loaded || a == null || !a.alive) return false;
        if (g.city != null && g.city.consciousness.unconscious(n)) return false;   // out cold: sees nothing
        return stealth.sees(n, a);
    }

    /** Everyone who can see an act happen right now (the culprit excluded). */
    /**
     * (0.2.2, gamefixes: a guard watched a mugger maul someone, then questioned them about the blood) whoever sees a blow
     * land knows where the blood on the struck came from, and whose blow it was - for a quarter of an hour it raises no
     * questions with them. A beast's attack is remembered as such, so its blood and its victim's body are put down to it.
     */
    public void sawHurt(Actor striker, Actor victim) {
        if (striker == null || victim == null || striker == victim) return;
        boolean beast = striker.domain != astratto.ai.AgentDomain.HUMAN;
        for (Npc n : g.npcs) {
            if (n == victim || n == striker || !n.alive || !n.loaded || n.distTo(victim) > 30 || !canSee(n, victim)) continue;
            Stealth.Aware w = n.aware.computeIfAbsent(victim.id, k -> new Stealth.Aware());
            w.bloodKnownUntil = g.time + 900; w.bloodBy = striker.id;
            if (!beast) continue;
            boolean known = false;
            for (Memory m : n.memories) if (m.kind.equals("BEAST_ATTACK") && m.victim == victim.id && g.state.minutes - m.minutes < 60) { known = true; break; }
            if (!known) n.remember(new Memory("BEAST_ATTACK", striker.id, victim.id, Places.jurisdiction(victim.x, victim.z), g.state.minutes, 1, "witnessed", 0, 0, "saw a creature attack " + victim.name), Npc.MEMORIES);
        }
    }

    /**
     * (0.2.2, gamefixes: NPCs abide by the sheathe system) a person's weapons go out when there is a use for them - a
     * fight, a hunt of a foe, the police facing someone down, a tool at work, a weapon used a moment ago - and away again
     * once there is none. The police may go armed in town; everyone else puts theirs away there.
     */
    /** (0.5.0) How long a companion takes to follow the leader in drawing or putting away a weapon (s). */
    static final double COMPANION_ARMS_LAG = rpg.Tuning.f("companions.armsLag", 0.6f);
    /**
     * (0.5.1, gamefixes: systems interconnected - the night, the police and stealth) the police walk their rounds after dark
     * with a torch: out under the sky with the light gone, on a patrol, a search or a look into something, the weapon goes
     * into the pack and a torch is taken up and lit (one issued from the police's stores the first night); in daylight,
     * indoors, or the moment there is a fight, the torch is put out and away and the weapon taken back. A lit torch lights
     * its bearer and anyone near (Stealth.light) and is seen from far off.
     */
    private void nightTorch(Npc n) {
        // (0.5.2, gamefixes: systems interconnected - the player's house) a house's guard on duty at its gate after dark
        // carries a torch as the police does: the gate lit, and the owner sees from the road that someone keeps it
        boolean houseGuard = "guard".equals(n.employerJob);
        if (!NIGHT_TORCH || !(n.watch() || houseGuard) || n.reacting || n.cs.phase != Actor.Combat.Phase.IDLE || n.cs.busy() || g.carrying.busy(n) || n.riding != 0 || n.companionOf != 0) return;
        rpg.item.ItemDef m = n.main();
        boolean holding = m == Items.TORCH;
        boolean rounds = n.goal == Brain.Goal.PATROL || n.goal == Brain.Goal.SEARCH || n.goal == Brain.Goal.INVESTIGATE || n.goal == Brain.Goal.LOOK || n.goal == Brain.Goal.WANDER || n.goal == Brain.Goal.RETURN
                || houseGuard && n.goal == Brain.Goal.WORK;
        boolean dark = Stealth.daylight(g.state.hourOfDay()) < TORCH_DARK;
        boolean open = g.vox.skyLight((int) Math.floor(n.x), (int) Math.floor(n.eyeY() + 0.5f), (int) Math.floor(n.z)) > 0.5f;
        boolean fight = n.goal == Brain.Goal.FIGHT || n.fightTarget != 0 || g.time - n.armsUsedAt < 12;
        // An officer with a weapon light uses that, rain or no rain: gun out, muzzle low, light on. Torches are for the
        // medieval cosplay crowd, not a city cop.
        rpg.item.ItemStack lit = lightGun(n);
        if (lit != null) {
            if (holding) { n.torchLit = false; ItemStack t = n.eq.get(ItemDef.Slot.MAIN); if (t != null && n.canStore(t)) { n.eq.set(ItemDef.Slot.MAIN, null); n.store(t); } n.torchFor = null; }
            boolean beam = rounds && dark && !fight && !g.law.inCustody(n);
            if (beam && !n.beamOut) {
                if (g.time < n.torchNext) return;
                n.torchNext = g.time + 4;
                if (n.eq.get(ItemDef.Slot.MAIN) != lit && g.items.equipFirst(n, lit.def, ItemDef.Slot.MAIN, g.state.newRequestId()).status() != rpg.interact.Result.Status.COMMITTED) return;
                n.sheathed = false; n.beamOut = true;
            } else if (!beam && n.beamOut) { n.beamOut = false; if (!fight) n.sheathed = true; }
            return;
        }
        boolean want = rounds && dark && open && !fight && !g.combat.downpourOver(n);   // (a downpour: no torch will stay lit)
        if (want && !holding) {
            if (g.time < n.torchNext) return;
            n.torchNext = g.time + 4;   // (a torch that would not come to hand is not tried for every frame)
            boolean carried = false;
            for (var grid : n.grids()) if (grid.first(Items.TORCH) >= 0) carried = true;
            if (!carried && !n.torchIssued) {
                ItemStack t = new ItemStack(Items.TORCH, 1);
                if (!n.canStore(t)) return;
                g.state.mint(Items.TORCH, 1); if (!n.store(t)) g.objects.drop(t, n.x, n.y + 0.1f, n.z); n.torchIssued = true; carried = true;
            }
            if (!carried) return;
            n.torchFor = m;
            if (g.items.equipFirst(n, Items.TORCH, ItemDef.Slot.MAIN, g.state.newRequestId()).status() != rpg.interact.Result.Status.COMMITTED) { n.torchFor = null; return; }
            n.sheathed = false;
            g.combat.lightTorch(n);
        } else if (holding && want && !n.torchLit && n.torchLighting(g.time) < 0) g.combat.lightTorch(n);
        else if (holding && !want) {
            n.torchLit = false;
            rpg.item.ItemDef back = n.torchFor;
            n.torchFor = null;
            // (a load in the middle of the round forgets which: the first weapon in the pack)
            if (back == null) for (var grid : n.grids()) for (ItemStack st : grid.stacks()) if (back == null && st.def != Items.TORCH && st.def.slot == ItemDef.Slot.MAIN && st.def.reach > 0) back = st.def;
            if (back != null && g.items.equipFirst(n, back, ItemDef.Slot.MAIN, g.state.newRequestId()).status() == rpg.interact.Result.Status.COMMITTED) { if (!fight) n.sheathed = true; return; }
            ItemStack t = n.eq.get(ItemDef.Slot.MAIN);
            if (t != null && n.canStore(t)) { n.eq.set(ItemDef.Slot.MAIN, null); n.store(t); }
        }
    }
    /** The gun this body carries (in hand or packed) with a weapon light fitted, the one in hand first. */
    static ItemStack lightGun(Npc n) {
        ItemStack h = n.eq.get(ItemDef.Slot.MAIN);
        if (h != null && dark.item.Guns.hasLight(h)) return h;
        for (var grid : n.grids()) for (ItemStack st : grid.stacks()) if (dark.item.Guns.hasLight(st)) return st;
        return null;
    }
    static final float TORCH_DARK = rpg.Tuning.f("ai.torchDark", 0.25f);
    static final boolean NIGHT_TORCH = rpg.Tuning.b("ai.nightTorch", !"0".equals(System.getenv("RPG_NIGHT_TORCH")));

    private void keepArms(Npc n) {
        if (n.main() == Items.TORCH) return;   // (0.5.1) the night watch's torch is carried lit, not sheathed (nightTorch)
        if (n.beamOut) return;                 // nor a gun carried for its light
        if (g.city != null && g.city.breaches.handsFull(n)) return;   // he's got a ram in them
        if (!n.sheathable() || n.reacting || n.cs.phase != Actor.Combat.Phase.IDLE || g.time - n.sheatheAt < n.sheatheTime() * 2) return;
        rpg.item.ItemDef m = n.main();
        boolean want = n.goal == Brain.Goal.FIGHT || n.fightTarget != 0 || n.hunt != null && n.combatant() || g.time - n.armsUsedAt < 12
                || n.watch() && (n.goal == Brain.Goal.WATCH || n.goal == Brain.Goal.WARN || g.city != null && g.city.raids.armed(n))
                || n.goal == Brain.Goal.WORK && m != null && m.toolSkill != null
                || g.city != null && (g.city.raids.standing(n) || g.city.compounds.onEdge(n));
        // (0.5.0, gamefixes: companions follow the player's lead) a companion's weapon goes out when the leader's does and
        // away when the leader's is put away - a moment after, each in their own time, not all on the same beat
        if (n.companionOf != 0 && g.actor(n.companionOf) instanceof Actor lead && lead.alive) {
            boolean leadOut = g.combat.drawn(lead);
            boolean ownFight = n.goal == Brain.Goal.FIGHT || n.fightTarget != 0;
            boolean follow = leadOut || ownFight;
            if (follow == n.sheathed) {
                if (n.leadArmsSeen < 0) n.leadArmsSeen = g.time + COMPANION_ARMS_LAG * (0.6 + (n.id % 5) * 0.2);
                if (g.time < n.leadArmsSeen && !ownFight) return;
            }
            n.leadArmsSeen = -1;
            want = follow;
        }
        if (want == n.sheathed) g.combat.sheathe(n, !want);
    }

    /** Whether the blood on someone is explained to this NPC (it saw them struck, not long ago). */
    public boolean bloodExplained(Npc n, Actor a) {
        Stealth.Aware w = n.aware.get(a.id);
        return w != null && w.bloodKnownUntil > g.time;
    }

    public List<Npc> witnesses(Actor culprit) {
        List<Npc> l = new ArrayList<>();
        for (Npc n : g.npcs) if (n != culprit && n.alive && n.loaded && Brain.bystander(n) && canSee(n, culprit)) l.add(n);
        return l;
    }

    /** Who this NPC must deal with now (fight or flee), or null. */
    /** (0.3.6) How far past the border (m from where it crossed after them) and how long (s) the police chases someone off. */
    public static final float CHASE_OFF_REACH = 22f;
    public static final double CHASE_OFF_TIME = 14;

    /**
     * (0.3.6, gamefixes: guards and officers should chase people off outside their territory before returning to it)
     * whether this one may go on after someone where they are: anywhere in its own ground; past its border only as a
     * chase-off - so far beyond where it crossed after them and so long, no more - then it calls after them and goes back.
     * One driven out is not chased again until they come back in. Outlaws keep to the wilds as before.
     */
    boolean chaseOff(Npc n, Actor t) {
        if (ZonePolicy.routineAllowed(n, t.x, t.z)) { if (n.chaseOffOf == t.id && n.watch()) { n.chaseOffOf = 0; n.chaseOffDone = false; } return true; }
        if (!n.watch()) return false;
        if (n.chaseOffOf != t.id) { n.chaseOffOf = t.id; n.chaseOffDone = false; n.chaseOffSince = g.time; n.chaseOffX = n.x; n.chaseOffZ = n.z; }
        if (n.chaseOffDone) return false;
        boolean on = g.time - n.chaseOffSince < CHASE_OFF_TIME && Math.hypot(n.x - n.chaseOffX, n.z - n.chaseOffZ) < CHASE_OFF_REACH;
        if (!on) {
            // driven off: a parting word after them, and back to its own ground
            n.chaseOffDone = true;
            if (g.city == null || !g.city.raids.on(n)) say(n, t == g.player ? "And stay out of " + n.homeJurisdiction + "!" : "Keep walking - and don't come back!");
            g.state.commit("ChasedOff", n.id, t.id, n.homeJurisdiction, 0, t.name + String.format(" driven %.0f m past the border", Math.hypot(n.x - n.chaseOffX, n.z - n.chaseOffZ)));
            giveUp(n, t.id);
            if (n.hunt != null && n.hunt.target == t.id) n.hunt = null;
            n.goal = Brain.Goal.RETURN; n.goalSince = g.time; n.goalReason = "back to its own ground after chasing " + t.name + " off"; n.nextThink = g.time + 4;
        }
        return on;
    }

    /** (DarkProject) A suspect who has given up to the police: the officers take them in rather than fight (or flee) them. */
    boolean gaveUp(Actor a) { return g.city != null && g.city.apprehension != null && g.city.apprehension.surrendered(a.id); }
    /** The nearest of the foe's own crew who's still on their feet, armed and in sight (the fight goes on with them). */
    private Npc crewmateInView(Npc n, Actor foe) {
        if (!(foe instanceof Npc f)) return null;
        Npc best = null;
        for (Npc o : g.npcs) {
            if (o == f || o == n || !o.alive || !o.loaded || o.distTo(n) > 40 || g.law.inCustody(o) || g.city != null && g.city.recovery.isDowned(o)) continue;
            if (!Squads.crew(f, o) || Squads.crew(n, o) || !dark.item.CityItems.firearm(o.main()) && !(o.inv.stacks().stream().anyMatch(st -> dark.item.CityItems.firearm(st.def)))) continue;
            // the police need him to have done something. Knowing the wrong people with a gun in his pocket isn't it
            if ((n.watch() || n.soldier) && o.fightTarget == 0 && g.time - o.gunShotAt > 15) continue;
            if (!canSee(n, o)) continue;
            if (best == null || n.distTo(o) < n.distTo(best)) best = o;
        }
        return best;
    }
    /**
     * A partner's in a gunfight close by: nobody stands there with their thumb up their ass. They take the shooter if
     * they can see him, or run to where the partner has him. Not while walking a prisoner, treating or in a standoff.
     */
    private Actor backUp(Npc n) {
        if (!n.combatant() || n.hp < n.maxHp() * 0.35f || g.city == null) return null;
        if (n.duty != null) switch (n.duty.kind) { case ESCORT, TREAT, STANDOFF, RECOVER_BODY -> { return null; } default -> { } }
        if (g.city.raids.helping(n)) return null;   // hands full of a mate who's bleeding
        for (Npc o : g.npcs) {
            if (o == n || !o.alive || !o.loaded || o.fightTarget == 0 || o.distTo(n) > 35) continue;
            if (g.time - o.gunShotAt > 4 && g.time - o.cs.lastHurt > 4) continue;
            Actor foe = g.actor(o.fightTarget);
            if (foe == null || foe == n || !foe.alive || !dark.item.CityItems.firearm(foe.main()) || !Squads.crew(n, o) || !Squads.inTouch(g, n, o)) continue;
            if (g.law.inCustody(foe) || gaveUp(foe) || g.law.shielded(foe) || alliedWatch(n, foe) || foe instanceof Npc f && (Squads.crew(n, f) || g.city.recovery.isDowned(f))) continue;
            if (canSee(n, foe)) return foe;
            Npc other = crewmateInView(n, foe);   // can't see that one, but his mate's stood right there
            if (other != null) return other;
            if (n.hunt != null && n.hunt.backup) continue;   // already on the way, eyes open
            float[] at = lastKnown(o, foe);
            if (at == null) continue;
            Hunt h = new Hunt(foe.id, "backing up " + o.name, at[0], at[1], g.time, n.watch() ? 55 : 30);
            h.y = foe.y; h.joined = h.backup = true;
            n.hunt = h; n.nextThink = 0;
            fightTalk().backing(n, o);
            return null;
        }
        return null;
    }
    /** Simon: he said enough and meant it. An old punch doesn't get to start round two. */
    private boolean over(Npc n, Actor t) { return g.city != null && g.city.life.quarrels.settled(n, t); }
    public Actor threatFor(Npc n) {
        // hands up means hands up: he doesn't go for the bloke arresting his mate with them still in the air
        if (g.city != null && !n.watch() && (g.city.raids.shaken(n) || g.city.apprehension.surrendered(n.id) || g.city.streetSales.gaveUp(n))) return null;
        if (n.companionOf != 0) return brain.companions.foe(n);

        // Hoodie: he's got a bleeding man by the vest. Somebody shooting at somebody else is somebody else's problem. Shooting at him is his
        if (g.city != null && g.city.raids.helping(n) && !(n.cs.lastAttacker != 0 && g.time - n.cs.lastHurt < 3)) { if (n.fightTarget != 0) { n.fightTarget = 0; n.cs.cancel(); } return null; }
        boolean law = n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER;
        // nobody knows where a foe is unless their senses say so: in sight (or out of it for a heartbeat, behind a post)
        // it is still the fight; lost for longer, all that is left is where they were last placed - a search (Hunt)
        // charmed (Charm Person): no lifted hand against the player while it lasts
        if (n.charmUntil > g.time && n.fightTarget == g.player.id) { n.fightTarget = 0; n.cs.cancel(); }
        if (n.charmUntil > g.time && n.hostileToPlayer) return null;
        if (n.fightTarget != 0 && alliedWatch(n, g.actor(n.fightTarget))) { n.fightTarget = 0; n.hunt = null; n.cs.cancel(); }
        if (n.cs.lastAttacker != 0 && g.time - n.cs.lastHurt < 0.6 && n.cs.attackerKnown) {
            Actor recent = g.actor(n.cs.lastAttacker);
            if (recent != null && recent.alive && !over(n, recent) && !alliedWatch(n, recent) && !(law && gaveUp(recent)) && !g.law.shielded(recent) && !(law && g.law.settled(recent.id, n.cs.lastHurt))) { n.fightTarget = recent.id; return recent; }
        }
        if (n.fightTarget != 0) {
            Actor t = g.actor(n.fightTarget);
            boolean unwelcome = t != null && !chaseOff(n, t) && !(n.cs.lastAttacker == t.id && g.time - n.cs.lastHurt < 12) && !n.provokedBy(t.id, g.time);
            if (unwelcome && n.hunt != null && n.hunt.target == t.id) n.hunt = null;
            boolean stood = unwelcome || g.law.shielded(t) || law && t != null && !n.provokedBy(t.id, g.time) && (g.law.settled(t.id, n.goalSince) && g.law.bounty(t.id, n.homeJurisdiction) <= 0 && !(n.cs.lastAttacker == t.id && !g.law.settled(t.id, n.cs.lastHurt)));
            if (t != null && t.alive && (n.distTo(t) < 30 || placed(n, t)) && !(t == g.player && t.hp <= 0) && !stood) {
                if (placed(n, t)) return t;
                // a gunfight is with a crew, not one face: their mate in plain view is the fight now, not a search
                Npc alt = n.combatant() ? crewmateInView(n, t) : null;
                if (alt != null) { n.fightTarget = alt.id; return alt; }
                lose(n, t, "lost sight of " + t.name);
            } else if (t != null && !stood && n.combatant()) {
                // theirs went down: the next of that crew who's still up and in sight
                Npc alt = crewmateInView(n, t);
                if (alt != null) { n.fightTarget = alt.id; return alt; }
            }
            n.fightTarget = 0;
        }
        // (0.2.9, gamefixes: guards did not defend the player) the police steps in for whoever is set upon in front of it,
        // the player as much as anyone: a beast at someone, or a person striking someone without right
        if (law) { Actor assailant = assailant(n); if (assailant != null) { n.fightTarget = assailant.id; return assailant; } }
        Actor p = g.player;
        if (n.cs.lastAttacker != 0 && g.time - n.cs.lastHurt < 12) {
            Actor t = g.actor(n.cs.lastAttacker);
            // a blow struck before the striker's arrest is answered by the sentence, not by the guard
            if (t != null && t.alive && !over(n, t) && !alliedWatch(n, t) && !g.law.shielded(t) && !(law && g.law.settled(t.id, n.cs.lastHurt)) && !(law && gaveUp(t))) {
                // (0.4.0) a striker only once placed: seen since, or the blow felt from beside them
                if (placed(n, t) || g.time - n.cs.lastHurt < 0.6 && n.cs.attackerKnown) return t;
                if (n.combatant() && n.cs.attackerKnown) lose(n, t, "struck by someone unseen");
            }
        }
        // searching for whoever did it (a body, blood): someone in sight with blood on them, close to it, is a suspect -
        // (0.4.9) questioned and watched, the blood counted against them in the case; not a fight (Gore.suspect)
        if (n.hunt != null && n.hunt.target == 0 && g.gore != null) for (Actor a : g.actors()) {
            if (a == n || !a.alive || a.dummy || law && g.law.inCustody(a) || a instanceof rpg.animal.Animal || a.bloodied < 0.25f || bloodExplained(n, a) || !canSee(n, a)) continue;
            if (g.gore.suspect(n, a)) {
                Stealth.Aware w = n.aware.computeIfAbsent(a.id, k -> new Stealth.Aware());
                w.bloodKnownUntil = g.time + rpg.Tuning.f("homicide.bloodiedQuestioned", 240);
                n.watchTarget = a.id; n.watchUntil = g.time + 20;
                break;
            }
        }
        // a foe being searched for, found again
        if (n.hunt != null && n.hunt.target != 0) {
            Actor t = g.actor(n.hunt.target);
            if (t != null && t.alive && !g.law.inCustody(t) && ZonePolicy.routineAllowed(n, t.x, t.z) && !(law && (g.law.settled(t.id, n.hunt.startedAt) && g.law.bounty(t.id, n.homeJurisdiction) <= 0)) && canSee(n, t)) { callOut(n, t); return t; }
        }
        Actor theirs = backUp(n);
        if (theirs != null) { n.fightTarget = theirs.id; return theirs; }
        // (0.3.0) an outlaw does not start a fight under the police's eyes: with a guard in sight near it or its mark, it bides its time
        boolean lawWatching = crook(n) && (lawInSight(n, n.x, n.z, 20) != null || lawInSight(n, p.x, p.z, 16) != null);
        if (n.hostileToPlayer && !lawWatching && !g.law.inCustody(p) && ZonePolicy.routineAllowed(n, p.x, p.z) && p.alive && n.distTo(p) < n.aggroRange && canSee(n, p)) return p;
        // a dangerous animal close by: guards deal with it, everyone else gets away from it
        if (g.animals != null) for (rpg.animal.Animal an : g.animals.all())
            if (an.alive && an.loaded && an.threatens(n) && n.distTo(an) < (n.combatant() ? 14 : 8) && canSee(n, an) && !letBe(n, an)) return an;
        if (n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER) {
            for (Actor a : g.actors()) {
                if (a == n || !a.alive || a.dummy || alliedWatch(n,a)) continue;
                // Simon: a resident with a price on them gets told, chased and cuffed. This used to walk up and club them, no questions
                if (g.city != null && a instanceof Npc s) { if (s.loaded && n.distTo(s) < 24 && g.law.pursued(s.id, n.homeJurisdiction) && canSee(n, s)) g.city.apprehension.priced(s, n); continue; }
                // the police goes after bounties above the pursuit line (or anyone who came to them); officers leave their
                // post for it, and in a lockdown everyone watches further
                float range = g.law.lockdown(n.homeJurisdiction) ? 34 : 24;
                if ((g.law.pursued(a.id, n.homeJurisdiction) || a == p && g.law.fineDue(n, a)) && ZonePolicy.routineAllowed(n, a.x, a.z) && !g.law.inCustody(a) && n.distTo(a) < range && canSee(n, a)) return a;
            }
        }
        if (!n.combatant()) {
            for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && o.goal == Brain.Goal.FIGHT && o.hostileToPlayer && n.distTo(o) < 8 && canSee(n, o)) return o;
            Memory m = n.crimeKnown(p.id);
            if (n.role == Npc.Role.CITIZEN && m != null && !m.settled && m.witnessed() && n.distTo(p) < 2.5f && p.alive) return p;
        }
        return null;
    }

    /** Someone in an officer's sight attacking a person this moment, unlawfully (or a beast doing it), nearest first. */
    private Actor assailant(Npc n) {
        Actor best = null; float bd = 22;
        for (Actor v : g.actors()) {
            // (0.3.1) someone's livestock or dog set upon in front of the police counts too
            boolean stock = v instanceof rpg.animal.Animal an && an.owned() && an.loaded;
            if (v == n || !v.alive || v.dummy || !(v == g.player || v instanceof Npc vn && vn.loaded || stock) || v.cs.lastAttacker == 0 || g.time - v.cs.lastHurt > 4) continue;
            Actor a = g.actor(v.cs.lastAttacker);
            if (a == null || !a.alive || a == n || alliedWatch(n, a) || g.law.shielded(a)) continue;
            boolean beast = a.domain != astratto.ai.AgentDomain.HUMAN;
            if (stock && (beast || a.id == ((rpg.animal.Animal) v).owner)) continue;
            if (!beast && !stock && !g.law.unlawful(a, v)) continue;
            float d = n.distTo(a);
            if (d < bd && n.distTo(v) < 26 && ZonePolicy.routineAllowed(n, a.x, a.z) && canSee(n, a)) { best = a; bd = d; }
        }
        return best;
    }

    /** Whether the NPC can place a foe right now: seen, or seen a heartbeat ago (stepping behind a post does not make anyone vanish). */
    boolean placed(Npc n, Actor t) {
        if (canSee(n, t)) return true;
        Stealth.Aware w = stealth.of(n, t);
        // seen a heartbeat ago, or heard just now close by (footfalls, a blow, a shout: nobody vanishes into thin air)
        return w != null && (g.time - w.seenAt < 1.2 || g.time - w.heardAt < 1.0 && n.distTo(t) < 10);
    }

    /** Where the NPC last placed an actor (seen or heard), or null when it never has. */
    public float[] lastKnown(Npc n, Actor t) {
        Stealth.Aware w = stealth.of(n, t);
        if (w == null) return null;
        return new float[]{w.x, w.z};
    }

    /**
     * A foe slips from the NPC's senses: it keeps only their last known location and sets out to search there (a
     * combatant does; anyone else is only glad they are gone). Guards of the same force close by join the search.
     */
    public void lose(Npc n, Actor t, String why) {
        if (!n.combatant() && n.role != Npc.Role.OFFICER || t == n) return;
        if (n.hunt != null && n.hunt.target == t.id || g.law.inCustody(n)) return;   // nobody goes looking for anybody in cuffs
        if (g.city != null && g.city.raids.helping(n)) return;   // or drops a bleeding man to go looking
        Stealth.Aware w = stealth.of(n, t);
        float x = w != null ? w.x : t.x, z = w != null ? w.z : t.z;
        if (w == null) {
            // never placed by its own senses (struck from the dark): only roughly where the blow came from
            x = n.x + (t.x - n.x) * 0.6f; z = n.z + (t.z - n.z) * 0.6f;
        }
        double clue = w == null ? g.time : Math.max(w.seenAt, w.heardAt);
        float patience = n.watch() ? 55 : 22;
        Hunt h = new Hunt(t.id, why, x, z, g.time, patience);
        h.y = w != null ? w.y : t.y;
        h.clueAt = Math.min(g.time, clue);
        h.vx = t.vx; h.vz = t.vz;
        if (w == null || g.time - w.seenAt > 2.0) { h.vx = 0; h.vz = 0; }   // where they were going is only known from watching them go
        n.hunt = h;
        n.nextThink = 0;
        say(n, n.hostileToPlayer ? "Where'd you go?" : n.role == Npc.Role.GUARD ? "Lost them - spread out!" : "Where did they go?");
        g.state.commit("SearchStarted", n.id, t.id, Places.jurisdiction(x, z), 0, String.format("%s; last known at (%.1f, %.1f)", why, x, z));
        // the force searches together: guards close by who are free take up the same search
        if (n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER) for (Npc o : g.npcs) {
            if (o == n || o == t || !o.alive || !o.loaded || o.hunt != null || o.goal == Brain.Goal.FIGHT) continue;
            if (!o.watch() || !o.homeJurisdiction.equals(n.homeJurisdiction) || o.distTo(n) > 35) continue;
            if (g.city != null && g.city.raids.helping(o)) continue;
            Hunt j = new Hunt(t.id, n.name + " lost " + t.name, x, z, g.time, 55);
            j.clueAt = h.clueAt; j.vx = h.vx; j.vz = h.vz; j.y = h.y; j.joined = true;
            o.hunt = j;
            o.nextThink = 0;
            g.state.commit("SearchJoined", o.id, t.id, Places.jurisdiction(x, z), 0, "with " + n.name);
        }
    }

    /** Found again: the NPC shouts it, and everyone searching for the same one hears where (a shout carries). */
    void callOut(Npc n, Actor t) {
        Hunt mine = n.hunt;
        if (mine == null || mine.target != t.id) return;
        n.hunt = null;
        n.fightTarget = t.id;
        say(n, n.hostileToPlayer ? "There you are!" : "Over here!");
        g.state.commit("SearchFound", n.id, t.id, Places.jurisdiction(t.x, t.z), 0, String.format("found at (%.1f, %.1f)", t.x, t.z));
        g.noise(n, n.x, n.eyeY(), n.z, 20, 0.8f);
        for (Npc o : g.npcs) {
            if (o == n || o.hunt == null || o.hunt.target != t.id || o.distTo(n) > 30) continue;
            o.hunt.clue(t.x, t.y, t.z, t.vx, t.vz, g.time);
            o.nextThink = 0;
        }
    }

    /**
     * Keeps a search up to date from the NPC's own senses (a glimpse or a footstep moves it), drops it when it no longer
     * makes sense, and gives it up when the trail has gone cold. Called as the NPC thinks.
     */
    void keepHunt(Npc n) {
        Hunt h = n.hunt;
        if (h == null) return;
        if (g.law.inCustody(n)) { n.hunt = null; return; }
        Actor t = h.target != 0 ? g.actor(h.target) : null;
        boolean law = n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER;
        if (h.target != 0 && (t == null || !t.alive || law && t == g.player && g.law.bounty(t.id, n.homeJurisdiction) <= 0 && g.law.settled(t.id, h.startedAt)
                || law && g.law.inCustody(t))) { n.hunt = null; return; }
        if (t != null) {
            Stealth.Aware w = stealth.of(n, t);
            if (w != null && Math.max(w.seenAt, w.heardAt) > h.clueAt + 0.05) h.clue(w.x, w.y, w.z, w.seenAt >= w.heardAt ? t.vx : 0, w.seenAt >= w.heardAt ? t.vz : 0, Math.max(w.seenAt, w.heardAt));
        }
        // Outlaws keep to their camp; the police shares one pursuit policy.
        boolean leash = n.hostileToPlayer && Math.hypot(h.x - n.spawnX, h.z - n.spawnZ) > 26;
        if (h.expired(g.time) || leash) {
            n.hunt = null;
            if (leash) giveUp(n, h.target);
            n.vigilantUntil = g.time + 90;
            say(n, leash ? "Not worth it." : h.target == 0 ? new String[]{"Whoever did this is long gone.", "Nothing. They've had it on their toes.", "Nobody here. I'm calling it.", "That's every corner. They're gone.", "Trail's cold. Back to it."}[(int) Math.floorMod(n.id + (long) (g.time / 15), 5L)] : n.role == Npc.Role.GUARD ? "Lost them. Keep your eyes open." : "Must have got away.");
            g.state.commit("SearchAbandoned", n.id, h.target, Places.jurisdiction(n.x, n.z), 0, String.format("after %.0fs, %d spots checked%s", g.time - h.startedAt, h.checked, leash ? " (too far)" : ""));
        }
    }

    /** One area being searched: a centre, how far it reaches, who is sought, and how many are searching it. */
    /** A searched area; {@code law}: the police's search (anyone else hostile searching is shown apart). */
    public record SearchArea(float x, float z, float r, long target, int searchers, String jurisdiction, boolean law) {}


    public static boolean alliedWatch(Actor a, Actor b) {
        if (k9(a) && b instanceof Npc m && (watch(m) || m.soldier) || k9(b) && a instanceof Npc n && (watch(n) || n.soldier)) return true;   // cops don't fight their own dog
        // soldiers and cops are on the same bloody side. one stray police round and the army used to turn its rifles on them
        if (a instanceof Npc n && b instanceof Npc m && (n.soldier || m.soldier) && (n.soldier || watch(n)) && (m.soldier || watch(m))) return true;
        // any badge counts, whatever department. a stray round between town and city cops used to end in a fucking duel
        return a instanceof Npc n && b instanceof Npc m && watch(n) && watch(m);
    }
    /** A police working dog. */
    public static boolean k9(Actor a) { return a instanceof rpg.animal.Animal d && d.working && d.puppet; }
    private static boolean watch(Npc n) { return n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER; }

    /** Whether a may strike v though they share a team (an NPC fighting its chosen opponent). */
    /**
     * Whether someone is on this person's side (gamefixes: a gang that opened fire ran from its own shooter): a companion,
     * a fellow member of the same criminal organization, or someone squared up to the same foe alongside them.
     */
    public boolean allies(Npc n, Actor o) {
        if (o == null || o == n || !(o instanceof Npc m)) return false;
        if (n.companionOf == m.id || m.companionOf == n.id) return true;
        if (n.provokedBy != 0 && n.provokedBy == m.provokedBy && g.time < n.provokedUntil && g.time < m.provokedUntil) return true;
        return g.city.roles.sameFamily(n.id, m.id);
    }
    public boolean hostile(Actor a, Actor v) {
        if (alliedWatch(a, v)) return false;
        if (a instanceof Npc n && n.charmUntil > g.time && v == g.player || v instanceof Npc m && m.charmUntil > g.time && a == g.player) return false;
        return a instanceof Npc n && n.fightTarget == v.id || v instanceof Npc m && m.fightTarget == a.id;
    }

    /** Someone struck: combatants turn on the attacker, everyone else remembers it. */
    public void onAttacked(Actor victim, Actor attacker) {
        if (alliedWatch(victim, attacker)) return;
        if (victim instanceof Npc n && n.alive) {
            // (0.4.0) a striker unseen - a shot  from hiding - is not known: the fighter searches toward where it
            // came from, the rest are frightened from that way; neither has a name to put to it
            if (!victim.cs.attackerKnown) { unknownStrike(n, attacker); return; }
            if (n.combatant()) { n.fightTarget = attacker.id; n.nextThink = 0; }
            if (!n.combatant()) n.nextThink = 0;
        }
    }

    /**
     * (0.4.0, gamefixes) Whether someone struck knows who struck them: a blow at arm's length, or a striker they can see
     * at the moment the blow lands. An arrow, a bolt  loosed from out of sight comes from no one they can name.
     */
    public boolean knowsStriker(Actor victim, Actor striker, boolean fromAfar) {
        if (striker == null || !(victim instanceof Npc n)) return true;
        if (!fromAfar && n.distTo(striker) < 3.5f) return true;
        return canSee(n, striker);
    }

    /** Struck by someone unseen: a search of where it came from (a fighter), or fear from that way (anyone else). */
    private void unknownStrike(Npc n, Actor attacker) {
        n.nextThink = 0;
        // only roughly where it came from: along the line of the shot, short of its true source
        float x = n.x + (attacker.x - n.x) * 0.55f, z = n.z + (attacker.z - n.z) * 0.55f;
        n.wantYaw = (float) Math.atan2(-(attacker.x - n.x), -(attacker.z - n.z));
        if (n.combatant() || n.role == Npc.Role.OFFICER) {
            if (n.hunt == null || n.hunt.target != 0) {
                Hunt h = new Hunt(0, "struck by someone unseen", x, z, g.time, n.watch() ? 55 : 22);
                h.y = n.y;
                n.hunt = h;
            }
            if (n.fightTarget == attacker.id) n.fightTarget = 0;
            say(n, "Who's there? Show yourself!");
        } else {
            n.fearX = x; n.fearZ = z; n.fearSeenAt = g.time;
            say(n, g.city.life.motives.hurtBySomething(n));
        }
    }

    /** A bystander saw something alarming: they turn to look, and remember. */
    public void notice(Npc n, Actor who, String what) {
        n.wantYaw = (float) Math.atan2(-(who.x - n.x), -(who.z - n.z));
        say(n, "Hey! What do you think you're doing?");
        n.nextThink = 0;
    }

    /**
     * (0.3.9, gamefixes: people outside the towns should flee into them to report crimes) the officer to take word of a
     * crime to: the place's own; outside the city limits (no police of their own), the nearest one's.
     */
    public Npc lawmanTo(String jurisdiction, Actor from) {
        Npc own = officerFor(jurisdiction);
        if (own != null) return own;
        Npc best = null; float bd = Float.MAX_VALUE;
        for (String town : new String[]{dark.world.DevCity.CITY, dark.world.DevCity.TOWN}) {
            Npc l = officerFor(town);
            if (l == null) continue;
            float d = from.distTo(l);
            if (d < bd) { bd = d; best = l; }
        }
        return best;
    }

    public Npc officerFor(String jurisdiction) {
        long id = dark.world.DevCity.CITY.equals(jurisdiction) ? Ids.SERGEANT : dark.world.DevCity.TOWN.equals(jurisdiction) ? Ids.OFFICER : -1;
        Actor a = g.actor(id);
        return a instanceof Npc n && n.alive ? n : null;
    }

    /** The nearest guard (or officer) of this place free to be told something - however far, if it is their own town; or null. */
    public Npc guardFor(Npc n) {
        Npc best = null;
        float bd = 160;
        String jur = Places.jurisdiction(n.x, n.z);
        for (Npc o : g.npcs) {
            if (o == n || !o.alive || !o.loaded || !(o.role == Npc.Role.GUARD || o.role == Npc.Role.OFFICER) || o.goal == Brain.Goal.FIGHT) continue;
            if (!o.homeJurisdiction.equals(jur) && !o.homeJurisdiction.equals(n.homeJurisdiction)) continue;
            float d = n.distTo(o);
            if (d < bd) { bd = d; best = o; }
        }
        return best;
    }

    /** In line for something, or out for a drink with somebody. Got company, leave them alone. */
    private boolean taken(Npc n) { return g.city != null && (g.city.smart.counters.queued(n) || g.city.nightlife.out(n)); }
    public Npc partnerFor(Npc n) {
        if (taken(n)) return null;   // David: they kept wandering out of the line to discuss stickers. Forty seconds for a mojito
        Npc best = null;
        float bd = 30;
        for (Npc o : g.npcs) {
            if (o == n || !o.alive || !o.loaded || o.combatant() || o.role == Npc.Role.THIEF && n.role != Npc.Role.THIEF) continue;
            if (o.goal == Brain.Goal.FIGHT || o.goal == Brain.Goal.FLEE || o.goal == Brain.Goal.SLEEP || o.goal == Brain.Goal.REPORT_CRIME) continue;
            if (n.unreachable.getOrDefault(o.id, -1.0) > g.time || taken(o)) continue;
            float d = n.distTo(o);
            if (o.id == n.socialPartner && d < 36) return o;
            if (d < bd) { bd = d; best = o; }
        }
        return best;
    }

    /** Passes news through the same hearing, evidence and feedback rules as street gossip. */
    public int share(Npc from, Npc to) {
        int n = 0;
        if(from.alive && to.alive && from.loaded && to.loaded && from.distTo(to)<4 && g.vox.sight(from.x,from.eyeY(),from.z,to.x,to.eyeY(),to.z))n+=from.routeBook.tell(to.routeBook,g.time);
        for (Memory m : new ArrayList<>(from.memories)) {
            if (rumors.tell(from, to, m, false)) n++;
        }
        return n;
    }

    private final java.util.ArrayDeque<Object[]> heard = new java.util.ArrayDeque<>();
    /** One of these nobody nearby has just come out with, or null when they've all been done to death. */
    public String fresh(Npc n, String... lines) {
        while (!heard.isEmpty() && g.time - (double) heard.peek()[1] > 25) heard.poll();
        int from = (int) Math.floorMod(n.id * 31 + (long) (g.time / 7), (long) lines.length);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[(from + i) % lines.length];
            boolean stale = false;
            for (Object[] h : heard) if (line.equals(h[0]) && Math.hypot((float) h[2] - n.x, (float) h[3] - n.z) < 18) { stale = true; break; }
            if (!stale) { heard.add(new Object[]{line, g.time, n.x, n.z}); return line; }
        }
        return null;
    }
    public void say(Npc n, String text) {
        text = dark.ai.GangTalk.say(g, n, text);
        if (text != null && echoes(n, text)) return;
        // (0.3.0) the face goes with the words: a shout is a start; a question, a thought
        if (text != null && n.goal != Brain.Goal.FIGHT) {
            if (text.endsWith("!")) rpg.render.Faces.react(g, n, rpg.render.Faces.Mood.SURPRISED, 0.6);
            else if (text.endsWith("?")) rpg.render.Faces.react(g, n, rpg.render.Faces.Mood.THINKING, 1.2);
        } String was = n.speech; n.speak(text,g.time,3.5,false); if (text != null && !text.equals(was) && text.equals(n.speech)) n.voice = voice(n, text);
        if (text != null && !text.equals(was) && text.equals(n.speech)) { aired.put(text, new Aired(n.id, g.time, n.x, n.z)); if (aired.size() > 160) aired.values().removeIf(a -> g.time - a.at() > 90); }
    }

    private record Aired(long who, double at, float x, float z) {}
    private final java.util.Map<String, Aired> aired = new java.util.HashMap<>();
    /**
     * Somebody within earshot just said exactly that. A street of people taking turns at one line sounds like a stuck
     * record, so the second one keeps quiet. Whoever the player's talking to always gets to answer.
     */
    private boolean echoes(Npc n, String text) {
        Aired a = aired.get(text);
        if (a == null || a.at() > g.time || n == g.city.klasp.social.talkingTo()) return false;
        boolean job = n.combatant() || n.role == Npc.Role.MEDIC;
        if (a.who() == n.id) return !job && g.time - a.at() < 75;
        return g.time - a.at() < (job ? 12 : 75) && Math.hypot(a.x() - n.x, a.z() - n.z) < 30;
    }

    /**
     * (0.3.1) How a line comes out, from the words and the speaker's moment: an exclamation, an alarm or a line in
     * capitals is called out; a speaker creeping, a thief or fence at their trade, or anyone by a sleeper at night says it
     * low; with nobody within earshot to say it to (or an aside in brackets, a trailing-off "...") it is thought aloud.
     */
    Npc.Voice voice(Npc n, String text) {
        String t = text.trim();
        boolean caps = t.length() > 3 && t.equals(t.toUpperCase()) && t.chars().anyMatch(Character::isLetter);
        if (t.endsWith("!") || caps || n.goal == Brain.Goal.FLEE || n.goal == Brain.Goal.WARN) return Npc.Voice.SHOUT;
        if (t.startsWith("(") || t.startsWith("*") || t.startsWith("Hmm") || t.endsWith("...")) return Npc.Voice.THINK;
        boolean hushed = n.sneaking || (n.role == Npc.Role.THIEF || n.role == Npc.Role.FENCE) && n.distTo(g.player) < 4;
        if (!hushed) {
            double h = g.state.hourOfDay();
            if (h >= 22 || h < 5.5) for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && o.asleep() && o.distTo(n) < 8) { hushed = true; break; }
        }
        if (hushed) return Npc.Voice.WHISPER;
        boolean anyone = g.player.alive && n.distTo(g.player) < 9;
        if (!anyone) for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && !o.asleep() && o.distTo(n) < 9) { anyone = true; break; }
        return anyone ? Npc.Voice.SAY : Npc.Voice.THINK;
    }

    /** An answer to something said nearby: shown a beat later, so the two lines read as a conversation. */
    public void reply(Npc n, String text) { text = dark.ai.GangTalk.say(g, n, text); n.speak(text,g.time,4.5,true); if (text != null && text.equals(n.speech)) n.voice = voice(n, text); }

    /** Word of mouth (the rumor system). */
    public final Rumors rumors;
    /** (0.5.1) Deaths felt by the household and the workplace. */
    public final Grief grief;

    /**
     * How bold this person is (0 .. 1): their calling first (a guard or an outlaw is bold, a shopkeeper is not), then
     * their own nature - the same calling is not the same person twice.
     */
    public float bravery(Npc n) {
        float base = switch (n.role) {
            case GUARD -> 0.9f; case OFFICER -> 0.85f; case MUGGER, THUG -> 0.95f; case WORKER, FARMER, TRADESPERSON -> 0.6f;
            case DRIVER -> 0.55f; case THIEF -> 0.5f; case FENCE -> 0.45f; case CITIZEN, VAGRANT, MEDIC, HUNTER, FISHERMAN -> 0.4f; case CONTACT -> 0.3f; case MERCHANT, CIVIC -> 0.3f;
        };
        // the job sets what they've seen before; the temperament sets the nerve they bring to it. Half each
        float nerve = n.watch() || n.soldier ? dark.social.Temperament.Bravery.TRAINED.factor : dark.social.Temperament.of(n).bravery.factor;
        return Math.max(0, Math.min(1, 0.5f * (base + nerve) + ((n.id * 2654435761L >>> 20) % 21 - 10) / 100f));
    }

    /** How good a moment it is for the thief: someone nearby who could see would spoil it. */
    /**
     * (0.3.0, gamefixes: people read who the others are) the nearest of the law - a guard, an officer - this NPC can
     * see within a reach of a spot: what makes a crook think twice. Null when there is none.
     */
    public Npc lawInSight(Npc n, float x, float z, float reach) {
        Npc best = null; float bd = reach;
        for (Npc o : g.npcs) {
            if (o == n || !o.alive || !o.loaded || !o.watch() || g.law.inCustody(o)) continue;
            float d = (float) Math.hypot(o.x - x, o.z - z);
            if (d < bd && canSee(n, o)) { best = o; bd = d; }
        }
        return best;
    }
    /** How many may press one target at once; how long one presses before giving another the turn, and rests after. */
    public static final int PRESSERS = 2;
    public static final double PRESS_TIME = 4.0, PRESS_REST = 1.6;

    /**
     * (0.3.0, gamefixes: human combat AI was not smart) the attack token: a crowd does not all swing at once -
     * at most two press one target at a time; the rest keep a ring round it, guarding, ready, until one of the two has
     * had its turn and steps back. True when this attacker may press now (and it takes or
     * keeps a token).
     */
    public boolean mayPress(Npc attacker, Actor target, float reach) {
        double now = g.time;
        if (attacker.pressUntil > now) return true;
        // (0.4.9, gamefixes: two fighting stood at each other, each waiting its turn on a ring nobody else was on) the
        // turns are for a crowd: alone on a foe there is nobody to give the turn to, and it is always this one's
        boolean others = false;
        for (Npc o : g.npcs) if (o != attacker && o.alive && o.loaded && o.fightTarget == target.id && o.distTo(target) < reach + 4) { others = true; break; }
        if (!others) { attacker.pressRestUntil = 0; return true; }
        // (0.3.7, gamefixes: a crowd of officers surrounded the player, backed off and stared) a turn
        // that ran out unused is a turn had: its holder rests like one who struck. The first two to ask kept the turn
        // for good - it was taken again the instant it lapsed - and when those two stood behind the others, unable to
        // get through, nobody in the ring ever struck a blow.
        if (attacker.pressUntil > PRESS_NEVER) { attacker.pressRestUntil = Math.max(attacker.pressRestUntil, attacker.pressUntil + PRESS_REST * 2); attacker.pressUntil = PRESS_NEVER; }
        if (attacker.pressRestUntil > now) return false;
        int pressing = 0;
        for (Npc o : g.npcs) if (o != attacker && o.alive && o.loaded && o.fightTarget == target.id && o.pressUntil > now && o.distTo(target) < reach + 3) pressing++;
        if (pressing >= PRESSERS) return false;
        attacker.pressUntil = now + PRESS_TIME;
        return true;
    }
    /** Gives up the token (its turn is over): a short rest out of the press before another. */
    public void yieldPress(Npc attacker) { if (attacker.pressUntil > g.time) { attacker.pressUntil = PRESS_NEVER; attacker.pressRestUntil = g.time + PRESS_REST; } }
    /** The mark of no turn held or owed (Npc.pressUntil starts there). */
    static final double PRESS_NEVER = -99;

    /** Whether this NPC is an outlaw or a thief - one who keeps an eye out for the law. */
    public static boolean crook(Npc n) { return n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG || n.role == Npc.Role.THIEF; }

    /** The pocket a thief would pick: the nearest passer-by with cash on them (null: nobody worth the try). */
    public Npc stealMark(Npc thief) {
        Npc mark = null; float md = 14;
        for (Npc o : g.npcs) {
            if (o == thief || !o.alive || !o.loaded || !Brain.bystander(o)) continue;
            float d = o.distTo(thief);
            if (d < md && g.city.money.pocketOf(o.id) > 0) { md = d; mark = o; }
        }
        return mark;
    }

    public float stealOpportunity(Npc thief) {
        // a pocket to pick: the nearest lone passer-by with cash on them, nobody watching, no law in sight
        if (lawInSight(thief, thief.x, thief.z, 18) != null) return 0.02f;
        Npc mark = stealMark(thief);
        if (mark == null) return 0;
        for (Npc o : g.npcs) if (o != thief && o != mark && o.alive && o.loaded && Brain.bystander(o) && o.distTo(mark) < 9 && canSee(o, mark)) return 0.1f;
        if (Math.hypot(g.player.x - mark.x, g.player.z - mark.z) < 8) return 0.15f;
        return 0.62f;
    }


    /** How many others are at or bound for each node, counted in one pass over the people and the work under way. */
    private java.util.Map<Node, Integer> occupancy(Npc except) {
        java.util.Map<Node, Integer> busy = new java.util.IdentityHashMap<>();
        for (Npc o : g.npcs) {
            if (o == except || !o.alive || !o.loaded) continue;
            var w = g.interact.of(o);
            Node at = w != null && w.target instanceof Node nd ? nd : null;
            if (at != null) busy.merge(at, 1, Integer::sum);
            else if (o.claimNode != 0 && g.time - o.claimAt < CLAIM_FOR && g.objects.get(o.claimNode) instanceof Node claimed) busy.merge(claimed, 1, Integer::sum);
        }
        for (var w : g.interact.work.values()) if (w.target instanceof Node nd && !(w.actor instanceof Npc) && w.actor != except) busy.merge(nd, 1, Integer::sum);
        return busy;
    }

    /** How many others are working a node or on their way to (a fresh claim, or the work itself under way). */
    public int workersOn(Node node, Npc except) {
        int count = 0;
        for (Npc o : g.npcs) {
            if (o == except || !o.alive || !o.loaded) continue;
            var w = g.interact.of(o);
            if (w != null && w.target == node || o.claimNode == node.id && g.time - o.claimAt < CLAIM_FOR) count++;
        }
        for (var w : g.interact.work.values()) if (w.target == node && !(w.actor instanceof Npc) && w.actor != except) count++;
        return count;
    }

    /** How many can work a node at once, each from their own side: one for a tree or a fishing spot, up to three for a rock. */
    static int sides(Node node) { return node.kind == Node.Kind.ROCK ? 3 : node.kind == Node.Kind.PATCH ? 2 : 1; }

    /** How long a worker's claim on a node and its cell holds without being renewed (seconds). */
    static final float CLAIM_FOR = 20;

    /** Whether a cell is someone else's to stand in: claimed by another worker, or with someone already in it. */
    private boolean cellTaken(Npc n, int cx, int cz) {
        int cell = cx << 16 | (cz & 0xFFFF);
        float x = cx + 0.5f, z = cz + 0.5f;
        for (Npc o : g.npcs) {
            if (o == n || !o.alive || !o.loaded) continue;
            if (o.claimCell == cell && g.time - o.claimAt < CLAIM_FOR) return true;
            // someone standing there (one only walking through does not take it)
            if (Math.abs(o.x - x) < 0.75f && Math.abs(o.z - z) < 0.75f && Math.hypot(o.vx, o.vz) < 0.4f && n.claimCell != cell) return true;
        }
        Actor p = g.player;
        return p != null && p.alive && Math.abs(p.x - x) < 0.75f && Math.abs(p.z - z) < 0.75f && Math.hypot(p.vx, p.vz) < 0.4f;
    }

    /** Whether an NPC carries (or holds) the tool a node is worked with. */
    static boolean carriesTool(Npc n, Node node) {
        if (node.kind == Node.Kind.PATCH) return true;
        for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (node.kind == Node.Kind.FISH ? s.def == node.needs : s.def.toolSkill == node.skill && !(node.kind == Node.Kind.TREE && s.def.twoHanded())) return true;
        return n.main() != null && (node.kind == Node.Kind.FISH ? n.main() == node.needs : n.main().toolSkill == node.skill);
    }

    private boolean rockAt(Node self, int x, int z) {
        for (Node o : g.objects.nodes) if (o != self && o.kind == Node.Kind.ROCK && !o.depleted() && o.bx == x && o.bz == z) return true;
        return false;
    }

    public float[] standSpot(Npc n, Node node) {
        // the nearest dry, open cell to stand on: beside the node, or - for a fishing spot out on the water - on the bank
        // within a few metres of it (gamefixes: a fisher was sent into the pond and stood stuck at its edge all day)
        float[] best = {node.x + 1, node.z};
        int bestCell = (int) Math.floor(node.x + 1) << 16 | ((int) Math.floor(node.z) & 0xFFFF);
        float bd = Float.MAX_VALUE;
        // (0.4.1) a fishing spot looks further for its bank (a lake's spots can lie a few cells off a shelving shore)
        int rings = node.kind == Node.Kind.FISH ? 8 : 4;
        for (int ring = 1; ring <= rings && bd == Float.MAX_VALUE; ring++)
            for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                int cx = node.bx + dx, cz = node.bz + dz;
                if (g.vox.solid(cx, rpg.world.Ground.cell(cx, cz), cz) || g.vox.solid(cx, rpg.world.Ground.cell(cx, cz) + 1, cz) || !g.vox.solid(cx, rpg.world.Ground.cell(cx, cz) - 1, cz)) continue;
                float d = (float) Math.hypot(cx + 0.5f - node.x, cz + 0.5f - node.z) * 2 + (float) Math.hypot(cx + 0.5f - n.x, cz + 0.5f - n.z) * 0.1f;
                // a rock is worked square on, from a side where the swing's sideways sweep crosses no other deposit on its
                // way to this one - from a corner, or with a neighbouring rock in the sweep, the blow lands on the neighbour
                // (gamefixes: a quarry worker cut clay from the bank beside the face all morning)
                if (node.kind == Node.Kind.ROCK) {
                    if (dx != 0 && dz != 0) d += 4;
                    else if (ring == 1 && (rockAt(node, node.bx + dz, node.bz + dx) || rockAt(node, node.bx - dz, node.bz - dx))) d += 6;
                }
                // (0.2.9, gamefixes: two workers stood in one block at the same tree or rock) a cell someone else has
                // taken is passed over, and one beside another worker costs a little (room to swing)
                if (cellTaken(n, cx, cz)) continue;
                if (crowded(n, cx, cz)) d += 1.5f;
                // one's own cell is kept while the claim on this node holds (no shuffling between equal spots)
                if (n.claimNode == node.id && n.claimCell == (cx << 16 | (cz & 0xFFFF)) && g.time - n.claimAt < CLAIM_FOR) d -= 2.5f;
                if (d < bd) { bd = d; best = new float[]{cx + 0.5f, cz + 0.5f}; bestCell = cx << 16 | (cz & 0xFFFF); }
            }
        n.claimNode = node.id; n.claimCell = bestCell; n.claimAt = g.time;
        return best;
    }

    /** Another worker's cell right beside this one (diagonals included). */
    private boolean crowded(Npc n, int cx, int cz) {
        for (Npc o : g.npcs) {
            if (o == n || !o.alive || !o.loaded || o.claimCell == Integer.MIN_VALUE || g.time - o.claimAt >= CLAIM_FOR) continue;
            int ox = o.claimCell >> 16, oz = (short) (o.claimCell & 0xFFFF);
            if (Math.abs(ox - cx) <= 1 && Math.abs(oz - cz) <= 1) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ death, respawn, unloading
    public boolean ensureCorpsePhysical(Npc dead) {
        if(dead.alive || dead.corpse==0 || !(g.objects.get(dead.corpse) instanceof rpg.objects.Corpse corpse) || corpse.removed)return false;
        if(dead.ragdoll!=0 && g.lastBodies.ragdoll(dead.ragdoll)==null && g.time-dead.reactSince>0.5)dead.ragdoll=0;
        if(dead.ragdoll!=0)return true;
        dead.ragdoll=g.game.reserve(KIND_RAGDOLL);dead.reactSince=g.time;
        g.game.commands().ragdollCreate(dead.ragdoll,dead.ragdollScale(),dead.sydneyProfile(),RAGDOLL_ACTIVE,dead.x,dead.y,dead.z,dead.yaw,0,0,0);
        if(dead.posePts!=null)g.game.commands().ragdollPose(dead.ragdoll,0,0,0,dead.posePts);
        g.game.commands().ragdollControl(dead.ragdoll,CONTROL_DIE,1);
        afloat(dead);
        if(g.gore!=null)g.gore.limbsToBody(dead);return true;
    }

    /**
     * (0.3.5, gamefixes: some dead bodies should float) how a body takes to water: flesh floats - face down, the back
     * just breaking the surface - unless what it wears drags it under. Every kilogram of armour, weapon and kit worn takes
     * from the lift; body armour and a heavy kit sink a body, clothes do not.
     */
    public static float buoyancy(Actor n) {
        float worn = 0;
        for (ItemDef.Slot s : ItemDef.Slot.values()) { var st = n.eq.get(s); if (st != null) worn += st.def.weight * (s == ItemDef.Slot.AMMO ? 0.1f : 1); }
        return Math.max(0, 1.32f - 0.055f * worn);
    }
    private boolean offshore(float x,float z) {
        return g.fluids != null && g.fluids.ocean((int)Math.floor(x),(int)Math.floor(z));
    }
    public void afloat(Npc n) { if (n.ragdoll != 0) afloat(n,n.ragdoll,n.x,n.z); }
    public void afloat(Actor actor,long handle,float x,float z) {
        if (offshore(x,z)) g.game.commands().ragdollBuoyancy(handle,buoyancy(actor),2.4f,g.fluids.seaSurface(x,z));
        else g.game.commands().ragdollBuoyancy(handle,buoyancy(actor),2.4f);
    }

    public void onKilled(Npc n, Actor killer) { onKilled(n, killer, null); }
    public void onKilled(Npc n, Actor killer, rpg.combat.CombatSystem.Pellet pellet) {
        n.diedAt = g.time; n.reactSince=g.time;
        n.goal = Brain.Goal.IDLE;
        n.fightTarget = 0;
        // the body falls as a ragdoll; the mind and the mover are let go. A body already reeling in Sydney's hands is the
        // same body, going limp; otherwise one is made in the pose the figure was last drawn in, moving as it was
        float dx = killer == null ? 0 : n.x - killer.x, dz = killer == null ? 0 : n.z - killer.z, l = Math.max(0.01f, (float) Math.hypot(dx, dz));
        if (g.reactions == null || !g.reactions.died(n)) {
            n.ragdoll = g.game.reserve(KIND_RAGDOLL);
            boolean posed = n.posePts != null && g.time - n.poseAt < 0.5;
            g.game.commands().ragdollCreate(n.ragdoll, n.ragdollScale(), n.sydneyProfile(), RAGDOLL_ACTIVE | (posed ? 0 : RAGDOLL_STAND), n.x, n.y, n.z, n.yaw, 0, 0, 0);
            if (posed) g.game.commands().ragdollPose(n.ragdoll, n.vx, 0, n.vz, n.posePts);
            g.game.commands().ragdollControl(n.ragdoll, CONTROL_DIE, 1);
        }
        afloat(n);
        if (g.gore != null) g.gore.limbsToBody(n);
        if (pellet != null) pellet.apply(g, n, n.ragdoll);
        else g.game.commands().ragdollHit(n.ragdoll, RD_NECK, dx / l, 0.2f, dz / l, 120, 30);
        despawnBody(n);
        // what they carried stays on the body, to be searched (worn things stay worn: the search mirrors them); an outlaw's
        // is anyone's, anyone else's is still theirs. What will not fit lies beside the body
        boolean ownerless = n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG;
        rpg.objects.Corpse corpse = g.objects.add(new rpg.objects.Corpse(g.state.newEntityId(), n.name, n.id, n.x, rpg.world.Ground.at(n.x, n.z) + 0.2f, n.z, ownerless ? 0 : n.id));
        for (int i = 0; i < n.inv.size(); i++) {
            ItemStack s = n.inv.get(i);
            if (s == null) continue;
            n.inv.set(i, null);
            if (!corpse.contents.add(s)) g.objects.drop(s, n.x + 0.4f, rpg.world.Ground.at(n.x + 0.4f, n.z - 0.3f) + 0.05f, n.z - 0.3f);
        }
        n.corpse = corpse.id;
        if (n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG) {
            ItemStack w = n.eq.get(ItemDef.Slot.MAIN);
            if (w != null && n.role == Npc.Role.MUGGER) { g.objects.drop(w, n.x + 0.4f, rpg.world.Ground.at(n.x + 0.4f, n.z) + 0.05f, n.z); n.eq.set(ItemDef.Slot.MAIN, null); }
        }
    }

    /**
     * (DarkProject) A downed resident back on their feet (treated, or recovered at the hospital): the same person - what
     * their body held goes back into their pack, nothing is given or made - set down where they recover.
     */
    public void recoverDowned(Npc n, float x, float y, float z) {
        if (n.ragdoll != 0) { g.game.commands().release(n.ragdoll); n.ragdoll = 0; }
        if (n.corpse != 0 && g.objects.get(n.corpse) instanceof rpg.objects.Corpse c && !c.removed) {
            for (int i = 0; i < c.contents.size(); i++) { ItemStack s = c.contents.get(i); if (s == null) continue; c.contents.set(i, null); if (!n.store(s)) g.objects.drop(s, c.x, c.y, c.z); }
            c.removed = true;
        }
        n.corpse = 0; n.reacting = false;
        n.x = x; n.y = y; n.z = z;
        n.alive = true; n.diedAt = -1; n.restore();
        n.hp = Math.max(1, n.maxHp() * 0.4f);
        if (g.gore != null) g.gore.healed(n); n.cs.cancel(); n.cs.staggered = 0; n.cs.lastAttacker = 0; n.fightTarget = 0;
        n.goal = Brain.Goal.IDLE; n.nextThink = 0;
        spawnBody(n);
        g.state.commit("ActorRecovered", 0, n.id, Places.jurisdiction(n.x, n.z), 0, n.name);
    }
    public void revive(Npc n, boolean atSpawn) {
        if (n.ragdoll != 0) { g.game.commands().release(n.ragdoll); n.ragdoll = 0; }
        // the old body goes; whatever was left in its pack lies where it lay
        if (n.corpse != 0 && g.objects.get(n.corpse) instanceof rpg.objects.Corpse c && !c.removed) {
            for (ItemStack s : c.contents.stacks()) g.objects.drop(s, c.x, rpg.world.Ground.at(c.x, c.z) + 0.05f, c.z);
            c.contents.clear();
            c.removed = true;
        }
        n.corpse = 0;
        if (atSpawn) { n.x = n.spawnX; n.z = n.spawnZ; }
        n.alive = true; n.diedAt = -1; n.restore();
        n.hostileToPlayer = n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG;   // (an outlaw comes back an outlaw)
        if (g.gore != null) g.gore.healed(n); n.cs.cancel(); n.cs.staggered = 0; n.cs.lastAttacker = 0; n.fightTarget = 0;
        n.goal = Brain.Goal.IDLE; n.nextThink = 0;
        spawnBody(n);
        g.state.commit("ActorRespawned", 0, n.id, Places.jurisdiction(n.x, n.z), 0, n.name);
    }

    /** Beyond this (m) from the player, a resident about its ordinary day is simulated at a reduced rate (see {@link #update}). */
    public static final float LOD_FAR = 72;
    public boolean farAway(Npc n) {
        if (g.city != null && g.city.story != null && g.city.story.keepsOut(n)) return true;   // Hoodie: a mission wants the street
        if (n.duty != null || n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.FLEE || n.goal == Brain.Goal.SEARCH || n.goal == Brain.Goal.INVESTIGATE || n.goal == Brain.Goal.HIDE
                || n.goal == Brain.Goal.REPORT_CRIME || n.goal == Brain.Goal.TIP_OFF || n.reacting || n.traversal != null || n.cs.busy()) return false;
        return Math.hypot(n.x - g.player.x, n.z - g.player.z) > LOD_FAR;
    }

    /** Unloads an NPC: its body goes, and its work is resolved abstractly from the same state and rules. */
    public void unload(Npc n) {
        n.abed = null; n.bedK = 0; n.bedSeen = -99;
        n.riseSince = -1; n.seatFrontX = n.seatFrontZ = Float.NaN;   // (0.4.9) no rise carried off-stage
        if (!n.loaded || !n.alive) return;
        // Jim: nobody's looking, so he's up already, stood beside it, and the seat's free
        if (n.seatFurniture != 0) { if (n.seated) { n.x = n.standX; n.z = n.standZ; } brain.seating.drop(n); }
        g.reactions.cancel(n);
        despawnBody(n);
        n.loaded = false;
        g.state.commit("NpcUnloaded", 0, n.id, Places.jurisdiction(n.x, n.z), 0, n.name + " now simulated abstractly");
    }

    public void reload(Npc n) {
        if (n.loaded || !n.alive) return;
        spawnBody(n);
        g.state.commit("NpcReloaded", 0, n.id, Places.jurisdiction(n.x, n.z), 0, n.name + String.format(" at (%.1f, %.1f) with %s", n.x, n.z, n.inv.stacks()));
    }

    /** Abstract resolution for unloaded NPCs, one step every ten game minutes (Offstage: the same rules, unseen). */
    private void abstractSim() {
        while (g.state.minutes - abstractClock >= 10) {
            abstractClock += 10;
            if (offstageSim != null) offstageSim.step(abstractClock);
        }
    }

    public void syncAbstractClock() { abstractClock = Math.floor(g.state.minutes / 10) * 10; }
}
