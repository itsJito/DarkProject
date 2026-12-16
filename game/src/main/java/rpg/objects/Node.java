package rpg.objects;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.interact.Work;
import rpg.interact.WorldObject;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.skill.Skill;
import rpg.world.Blocks;

/**
 * A gathering node (GDD 3.2, 3.7 ecology): a tree, a rock, a fishing spot or a patch. NPCs gather by the same rules.
 *
 * <p>Gathering is physical (gamefixes):
 * <ul>
 *   <li><b>Mining</b>: a pickaxe is wielded and swung, and its head has to actually strike the rock. After enough
 *       strikes the rock breaks - dust and rubble - and what it held is the miner's; XP is paid then, for the rock
 *       broken. The better the pickaxe's metal (and the miner's level over the rock's), the fewer strikes.</li>
 *   <li><b>Woodcutting</b>: a woodcutting axe (one-handed - a battleaxe is no felling tool) is wielded and swung at any
 *       part of the tree, trunk or crown. After enough blows the whole tree comes down - it is gone, a stump left - and
 *       the cutter has its wood; XP is paid then, for the tree felled. A better axe fells sooner.</li>
 *   <li><b>Fishing</b>: the spot's own tool (a net for shrimp, a rod for trout, a cage for crabs) is wielded and cast
 *       at the spot; XP is paid only for a fish caught.</li>
 * </ul>
 * Patches (herbs, flax, berries) are picked by hand, as timed work.
 */
public final class Node extends WorldObject {
    public enum Kind { TREE, ROCK, FISH, PATCH }

    public final Kind kind;
    public final Skill skill;
    public final int level, stockMax;
    public final ItemDef product;
    public final int xp;
    public final float baseTime, respawnMinutes;
    public int stock;
    public double regrowAt = -1;
    /** The block it is made of (trees: the log), and where. */
    public final int block, bx, bz;
    /**
     * (0.4.0) The cell the node stands in (a rock's ore, a tree's foot, a patch's plant): the test map's floor, or the
     * ground's height wherever the large map grew it ({@link #base}).
     */
    public int by = rpg.world.Places.FLOOR;
    /** (0.4.0) A tree grown in its own shape (the large map's woods): felled, every cell of it comes down and is kept to grow back. */
    public boolean grown;
    private int[] felled;
    private final int leaves, height;
    /** A fishing spot's tool (net, rod, cage); null elsewhere. */
    public ItemDef needs;
    public enum Waters { RIVER, COAST, OFFSHORE, SHORE, LAKE }
    public Waters waters = Waters.LAKE;
    /** How far through felling the tree or breaking out the ore the blows so far have gone (strikes landed), and when the last landed. */
    public float struck;
    public double lastStruck = -99;
    public long striker;

    public Node(long id, String def, String name, Kind kind, Skill skill, int level, ItemDef product, int xp, float baseTime, int stock, float respawn,
                int block, int bx, int bz, int leaves, int height) {
        super(id, def, name, bx + 0.5f, rpg.world.Places.FLOOR + (kind == Kind.FISH ? 0.2f : 0.6f), bz + 0.5f);
        this.kind = kind; this.skill = skill; this.level = level; this.product = product; this.xp = xp; this.baseTime = baseTime;
        this.stockMax = stock; this.stock = stock; this.respawnMinutes = respawn; this.block = block; this.bx = bx; this.bz = bz; this.leaves = leaves; this.height = height;
        if (kind == Kind.TREE) y = rpg.world.Places.FLOOR + 1.2f;
    }

    /** (0.4.0) Stands the node on ground at another height (its cell's y): the large map's trees, rocks and waters. */
    public Node base(int cellY) {
        by = cellY;
        y = cellY + (kind == Kind.TREE ? 1.2f : kind == Kind.FISH ? 0.2f : 0.6f);
        return this;
    }

    @Override public float focusRadius() { return kind == Kind.TREE ? 0.9f : kind == Kind.FISH ? 1.2f : 0.75f; }
    /** Only a node with a stock can run out (a fishing spot has none and never does). */
    public boolean depleted() { return stockMax > 0 && stock <= 0; }
    @Override public String label() { return depleted() ? (kind == Kind.TREE ? "Tree stump" : kind == Kind.ROCK ? "Rocks (depleted)" : "Patch (picked)") : name; }

    public String verb() { return switch (kind) { case TREE -> "Chop down"; case ROCK -> "Mine"; case FISH -> "Fish"; case PATCH -> "Pick"; }; }
    private String working() { return switch (kind) { case TREE -> "Chopping"; case ROCK -> "Mining"; case FISH -> "Fishing"; case PATCH -> "Picking"; }; }

    /** Whether a block is part of this node as it stands: a tree's trunk or crown, a rock's ore. */
    public boolean contains(int x, int y, int z) {
        if (depleted()) return false;
        int f = by;
        if (grown && kind == Kind.TREE) return Math.abs(x - bx) <= 4 && Math.abs(z - bz) <= 4 && y >= f && y <= f + 16;
        return switch (kind) {
            case ROCK -> x == bx && z == bz && y == f;
            case TREE -> x == bx && z == bz && y >= f && y <= f + height
                    || Math.abs(x - bx) <= 2 && Math.abs(z - bz) <= 2 && y >= f + height - 1 && y <= f + height + 2;
            default -> false;
        };
    }

    /** The tool in the actor's hand that works this node, if it is one they can use; null otherwise. Patches need none. */
    public ItemDef tool(Actor a) {
        if (kind == Kind.PATCH) return Items.COINS;
        ItemDef held = a.main();
        if (held == null) return null;
        // (0.3.5) any fishing gear works a spot; what it can take there is the fish's say (Fishery)
        if (kind == Kind.FISH) return rpg.fishing.FishKind.methodOf(held) != null ? held : null;
        if (held.toolSkill != skill || held.twoHanded() && kind == Kind.TREE) return null;
        return a.skills.level(skill) >= toolLevel(held) ? held : null;
    }

    /** The gathering level a tool asks: its tier's one requirement (GDD 2.4), on the gathering skill (Wooden and Stone from 1, Bronze from 5). */
    public static int toolLevel(ItemDef d) { return d.tier == null ? 1 : d.tier.requirement; }

    /** Why the actor cannot work this node with what they hold (null: they can). */
    public String refusal(Actor a) {
        if (depleted()) return kind == Kind.TREE ? "This tree has been cut down." : kind == Kind.ROCK ? (product != null && product.id.endsWith("_ore") || product == rpg.item.Items.COAL ? "There is no ore left in this rock." : "There's nothing left to dig here for now.") : "There's nothing left to pick.";
        if (kind == Kind.FISH) return fishRefusal(a);
        if (a.skills.level(skill) < level) return "You need " + skill.title + " level " + level + " to " + verb().toLowerCase() + " this.";
        if (tool(a) == null) {
            ItemDef held = a.main();
            if (held != null && held.toolSkill == skill && kind != Kind.FISH && !(held.twoHanded() && kind == Kind.TREE))
                return "You need " + skill.title + " level " + toolLevel(held) + " to use the " + held.name.toLowerCase() + ".";
            return switch (kind) {
                case TREE -> held != null && held.family == ItemDef.Family.AXE ? "That's a battleaxe. You need a woodcutting axe in your hand." : "You need to wield a woodcutting axe.";
                case ROCK -> "You need to wield a pickaxe.";
                case FISH -> "You need to wield a " + needs.name.toLowerCase() + " to fish here.";
                default -> "You can't.";
            };
        }
        if (!a.canStore(new ItemStack(product, 1)) && kind != Kind.TREE) return "Your inventory is too full to hold any more.";
        return null;
    }

    /** (0.3.5) The waters' fish, for a fishing spot (set when the fishery is made). */
    public rpg.fishing.Fishery fishery;

    /**
     * (0.3.5, gamefixes: fishing involves real fish) why a fisher cannot work this spot: no fishing gear in hand, gear
     * nothing in these waters is taken with, or a Fishing level below every fish here that gear takes. A spot's gear of
     * old ({@link #needs}) is what the people who fish it for a living bring; any gear can be tried.
     */
    private String fishRefusal(Actor a) {
        ItemDef held = tool(a);
        if (held == null) return "You need to wield fishing gear to fish here (" + (needs == null ? "a net, a rod, a harpoon or a pot" : "a " + needs.name.toLowerCase() + " suits this spot") + ").";
        if (fishery == null) return held == needs ? null : "You need to wield a " + needs.name.toLowerCase() + " to fish here.";
        var kinds = fishery.takenHere(x, z, held);
        if (kinds.isEmpty()) return "Nothing in these waters is taken with a " + held.name.toLowerCase() + ".";
        int lowest = kinds.get(0).level;
        if (a.skills.level(skill) < lowest) return "You need " + skill.title + " level " + lowest + " to catch anything here with a " + held.name.toLowerCase() + ".";
        if (!a.canStore(new ItemStack(kinds.get(0).raw(), 1))) return "Your inventory is too full to hold any more.";
        return null;
    }

    /** How many blows bring the tree down or break the ore out: the wood or rock's toughness against the tool and the hand. */
    public int strikesNeeded(Actor a) {
        ItemDef t = tool(a);
        int power = t == null || t.tier == null ? 1 : t.toolPower;
        int over = Math.max(0, a.skills.level(skill) - level);
        float tough = kind == Kind.TREE ? baseTime * 2.2f : baseTime * 1.6f;
        return Math.max(2, Math.round(tough / ((1 + (power - 1) * 0.35f) * (1 + Math.min(0.8f, over * 0.012f)))));
    }

    public float duration(Actor a) {
        int over = Math.max(0, a.skills.level(skill) - level);
        return Math.max(0.9f, baseTime * (1f - Math.min(0.55f, over * 0.008f)));
    }

    @Override public List<Option> options(Rpg g, Actor a) {
        List<Option> o = new ArrayList<>();
        String why = refusal(a);
        o.add(Option.when(why == null, "gather", verb(), 10, why, g.cfg.interactRange + (kind == Kind.FISH ? 1.5f : 0)));
        return o;
    }

    @Override public Result perform(Rpg g, Actor a, String action, long req) {
        if (!action.equals("gather")) return Result.no("You can't do that.");
        String why = reach(g, a, g.cfg.interactRange + (kind == Kind.FISH ? 1.5f : 0));
        if (why == null) why = refusal(a);
        if (why != null) return Result.no(why);
        if (kind == Kind.TREE || kind == Kind.ROCK) {
            // the button only swings: the tool has to land on the tree or the ore, like any blow
            a.yaw = (float) Math.atan2(-(x - a.x), -(z - a.z));
            a.pitch = (float) Math.atan2((kind == Kind.ROCK ? by + 0.5f : by + 1.2f) - a.eyeY() + 0.35f, Math.max(0.3, Math.hypot(x - a.x, z - a.z)));
            var move=kind==Kind.ROCK ? rpg.actor.Actor.Combat.Move.HEAVY : rpg.actor.Actor.Combat.Move.LIGHT_R;
            return g.combat.attack(a, false, move) ? Result.started() : Result.no(null);
        }
        ItemDef gear = kind == Kind.FISH ? tool(a) : null;
        if (a == g.player) g.chat.say(switch (kind) { case FISH -> rpg.fishing.FishKind.methodOf(gear) == rpg.fishing.FishKind.Method.POT ? "You set your " + gear.name.toLowerCase() + " on the bed." : "You cast out your " + gear.name.toLowerCase().replace("small ", "") + "."; default -> "You start picking."; });
        if (kind == Kind.FISH && g.fishery != null) g.fishery.cast(a, this, gear, x, z);
        if (a == g.player && kind == Kind.FISH && g.sfx != null) g.sfx.ui("FishingHooked", 0.5f);
        if (kind == Kind.FISH && a.sheathed) g.combat.sheathe(a, false);
        Work work = new Work(a, this, "gather", working(), duration(a), true, g.time, () -> kind == Kind.FISH && g.fishery != null ? fish(g, a) : commit(g, a));
        if (kind == Kind.FISH) work.t = -(float)Math.max(0, a.sheatheTime() - (g.time - a.sheatheAt));
        g.interact.begin(work);
        return Result.started();
    }

    /**
     * A blow from a held tool landed on this node (CombatSystem, when the head meets one of its blocks). Mining pays its
     * share of XP for every strike; felling pays when the tree comes down. Returns false when the blow does nothing here
     * (the wrong tool, too low a level): it is then just a blade meeting wood or stone.
     */
    /** (0.5.2) How much rock dust a blow at stone leaves on the miner (a full coat in a few dozen). */
    static final float DUST_PER_STRIKE = rpg.Tuning.f("mining.dustPerStrike", 0.035f);
    public boolean strike(Rpg g, Actor a, float hx, float hy, float hz) {
        if (kind != Kind.TREE && kind != Kind.ROCK) return false;
        String why = refusal(a);
        if (why != null) {
            if (a == g.player && g.time - lastRefusal > 1.5) { g.chat.warn(why); lastRefusal = g.time; }
            return false;
        }
        // blows from someone else, or a long while ago, start the count afresh
        if (striker != a.id || g.time - lastStruck > 30) struck = 0;
        striker = a.id; lastStruck = g.time;
        int need = strikesNeeded(a);
        struck++;
        if (g.fx != null) { if (kind == Kind.ROCK) g.fx.sparks(hx, hy, hz, 8); else g.fx.chips(hx, hy, hz, 8); }
        if (g.sfx != null) g.sfx.play(kind == Kind.TREE ? "chop" : "mine", hx, hy, hz, 0.75f);
        g.noise(a, hx, hy, hz, 10, 0.4f);
        long req = g.state.newRequestId();
        // (0.5.2, gamefixes: systems interconnected - mining and the clothes) every blow at stone throws its dust over the miner
        if (kind == Kind.ROCK) a.dust = Math.min(1, a.dust + (product == rpg.item.Items.CLAY ? 0.012f : DUST_PER_STRIKE));
        if (kind == Kind.ROCK) {
            // (0.3.7, gamefixes: the Mining overhaul) mined as a tree is felled: blow upon blow at the rock itself, and on
            // the last it breaks - a cloud of dust, lumps of it flying - and what it held is the miner's, with the XP for
            // it. (Ore came loose into the pack a piece at a time while the rock stood there unmarked.)
            if (struck < need) {
                g.state.commit(req, "OreStruck", a.id, id, jurisdiction(), 0, String.format("%s %d/%d", name, (int) struck, need));
                if (a == g.player && (int) struck == Math.max(1, need / 2)) g.chat.say("The rock cracks.");
                return true;
            }
            struck = 0;
            a.dust = Math.min(1, a.dust + (product == rpg.item.Items.CLAY ? 0.02f : DUST_PER_STRIKE * 2));   // (0.5.2) the cloud as it breaks
            int lumps = Math.max(1, stock);
            for (int i = 0; i < lumps; i++) g.grant(a, new ItemStack(product, 1));
            stock = 0;
            var ev = g.state.commit(req, "ResourceGathered", a.id, id, jurisdiction(), 0, lumps + " x " + product.name + " (rock broken)");

            if (a == g.player) g.chat.say("The rock breaks apart. You gather " + (lumps > 1 ? lumps + " " : "the ") + product.name.toLowerCase() + (lumps > 1 && !product.name.endsWith("s") ? "s" : "") + ".");
            if (g.sfx != null) g.sfx.play("stone", x, y, z, 1f);
            if (g.fx != null) g.fx.rockBreak(bx + 0.5f, by + 0.3f, bz + 0.5f, product.color);
            g.noise(a, x, y, z, 14, 0.5f);
            deplete(g, ev.id());
            return true;
        }
        // a tree: blow upon blow, then it is down
        if (a == g.player && struck < need && (int) struck % 3 == 0) g.chat.say("The tree creaks.");
        if (struck < need) { g.state.commit(req, "TreeStruck", a.id, id, jurisdiction(), 0, String.format("%s %d/%d", name, (int) struck, need)); return true; }
        struck = 0;
        int logs = Math.max(1, stock);
        for (int i = 0; i < logs; i++) g.grant(a, new ItemStack(product, 1));
        stock = 0;
        var ev = g.state.commit(req, "TreeFelled", a.id, id, jurisdiction(), 0, logs + " x " + product.name);

        if (a == g.player) g.chat.say("Timber! You fell the " + name.toLowerCase() + " and gather " + logs + " " + product.name.toLowerCase() + ".");
        if (g.sfx != null) g.sfx.play("wood.heavy", x, y + 1.5f, z, 1f);
        if (g.fx != null) for (int i = 0; i < 4; i++) g.fx.chips(bx + 0.5f, by + 1.5f + i, bz + 0.5f, 10);
        deplete(g, ev.id());
        return true;
    }
    private double lastRefusal = -9;

    private Result commit(Rpg g, Actor a) {
        long req = g.state.newRequestId();
        String why = reach(g, a, g.cfg.interactRange + (kind == Kind.FISH ? 1.5f : 0));
        if (why == null) why = refusal(a);
        if (why != null) return Result.no(why);
        ItemStack got = new ItemStack(product, 1);
        g.state.mint(product, 1);
        if (!a.store(got)) g.objects.drop(got, a.x, a.y + 0.05f, a.z);
        if (kind == Kind.PATCH) a.grab(g.time, x, y + 0.3f, z);
        if (stockMax > 0) stock--;
        var ev = g.state.commit(req, "ResourceGathered", a.id, id, jurisdiction(), 0, product.name + " (" + stock + " left)");

        if (g.sfx != null) g.sfx.play("pickup", x, y, z, 0.7f);
        if (a == g.player) g.chat.say("You get some " + product.name.toLowerCase() + ".");
        if (stockMax > 0 && stock <= 0) deplete(g, ev.id());
        return Result.ok();
    }

    /** (0.3.5) A wait at a fishing spot ends: the fish on the line is landed (Fishery), or the wait goes on. */
    private Result fish(Rpg g, Actor a) {
        String why = reach(g, a, g.cfg.interactRange + 1.5f);
        if (why == null) why = refusal(a);
        if (why != null) return Result.no(why);
        return g.fishery.land(a, this, tool(a), x, z, g.state.newRequestId());
    }

    /** The same resource source, harvested by an actual deployed matching tool rather than an actor's hand. */
    public boolean catchInNet(Rpg g,FishingNet net) {
        if(kind!=Kind.FISH || waters!=Waters.LAKE || needs!=Items.FISHING_NET || !net.contents.has(needs,1) || depleted())return false;
        Actor fisher=g.actor(net.owner);if(fisher==null || fisher.skills.level(skill)<level)return false;
        // (0.3.5) a set net takes what is in the water: one fish of a kind a net holds, out of the lake's own stock
        ItemDef caught=product;
        if(g.fishery!=null){caught=g.fishery.netCatch(x,z,fisher,product);if(caught==null)return false;}
        ItemStack catchItem=new ItemStack(caught,1,net.owner,false,id);
        if(!net.contents.canAdd(catchItem))return false;
        net.contents.add(catchItem);g.state.mint(caught,1);
        var event=g.state.commit("ResourceGathered",net.owner,id,jurisdiction(),0,caught.name+" caught in deployed net "+net.id);
        if(stockMax>0 && --stock<=0)deplete(g,event.id());
        return true;
    }

    private void deplete(Rpg g, long cause) {
        regrowAt = g.state.minutes + respawnMinutes;
        setBlocks(g, false);
        g.state.commit("NodeDepleted", 0, id, jurisdiction(), cause, name + " regrows at minute " + (int) regrowAt);
    }

    public void update(Rpg g) {
        if (depleted() && regrowAt >= 0 && g.state.minutes >= regrowAt) {
            if (kind == Kind.PATCH && g.vox.block(bx,by,bz) != Blocks.AIR && g.vox.block(bx,by,bz) != block) return;
            stock = stockMax;
            regrowAt = -1;
            setBlocks(g, true);
            g.state.commit("NodeRegrown", 0, id, jurisdiction(), 0, name);
        }
    }

    /** The world as the node's state says: a whole tree or a stump; ore or spent rock; a plant or bare soil. */
    public void setBlocks(Rpg g, boolean whole) {
        int f = by;
        if (grown && kind == Kind.TREE) { growOrFell(g, whole); return; }
        switch (kind) {
            case TREE -> {
                for (int y = f + 1; y <= f + height; y++) g.setBlock(bx, y, bz, whole ? block : Blocks.AIR);
                // (0.3.7, gamefixes: every stump wore one bark) the stump is the foot of the trunk that stood there: its own wood
                g.setBlock(bx, f, bz, whole ? block : Blocks.stumpOf(block));
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = f + height - 1; y <= f + height + 2; y++) {
                    boolean top = y == f + height + 2, corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                    if (top && (Math.abs(dx) > 1 || Math.abs(dz) > 1)) continue;
                    if (corner && y == f + height + 1) continue;
                    if (dx == 0 && dz == 0 && y <= f + height) continue;
                    if (Blocks.isTreeLog(g.vox.block(bx+dx,y,bz+dz))) continue;
                    g.setBlock(bx + dx, y, bz + dz, whole ? leaves : Blocks.AIR);
                }
            }
            case ROCK -> g.setBlock(bx, f, bz, whole ? block : Blocks.SPENT_ROCK);
            case PATCH -> {
                int current=g.vox.block(bx,f,bz);
                if (current != Blocks.AIR && current != block) return;
                g.setBlock(bx, f, bz, whole ? block : Blocks.AIR); g.setBlock(bx, f - 1, bz, whole ? Blocks.DIRT : Blocks.BARE_PATCH);
            }
            case FISH -> { }
        }
    }

    /**
     * (0.4.0) A tree of the large map's own shape: felled, every log and leaf joined to its trunk comes down (none left
     * hanging in the air) and is remembered; regrown, those cells come back where they are still open.
     */
    private void growOrFell(Rpg g, boolean whole) {
        if (!whole) {
            if (felled != null) return;
            java.util.List<int[]> cells = new java.util.ArrayList<>();
            java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<>();
            java.util.Set<Long> seen = new java.util.HashSet<>();
            // (0.5.0, gamefixes: a felled palm kept its crown) the walk joins cells touching at an edge or a corner too: a
            // palm's trunk leans a cell over half-way up and its fronds run out on the diagonals, so a face-only walk
            // stopped at the bend and left the top of the trunk and every frond hanging in the air. Another tree's trunk
            // (a node of its own) is never taken with this one.
            // and a crown grown into a neighbour's keeps the leaves nearer that neighbour's trunk
            java.util.Set<Long> others = new java.util.HashSet<>();
            java.util.List<int[]> trunks = new java.util.ArrayList<>();
            for (var o : g.objects.near(bx + 0.5f, bz + 0.5f, 12)) if (o instanceof Node n && n != this && n.kind == Kind.TREE) { others.add(((long) n.bx << 32) ^ (n.bz & 0xffffffffL)); trunks.add(new int[]{n.bx, n.bz}); }
            open.add(new int[]{bx, by, bz});
            while (!open.isEmpty() && cells.size() < 900) {
                int[] c = open.poll();
                long key = ((long) c[0] << 40) ^ ((long) c[1] << 20) ^ c[2];
                if (!seen.add(key)) continue;
                if (Math.abs(c[0] - bx) > 5 || Math.abs(c[2] - bz) > 5 || c[1] < by || c[1] > by + 18) continue;
                int b = g.vox.block(c[0], c[1], c[2]);
                // (0.5.2) its own wood counts as a log though it be none of the living kinds (a dead tree's charred trunk)
                boolean log = Blocks.isTreeLog(b) || b == block && block != 0;
                if (!log && !Blocks.isLeaves(b) || b == Blocks.HEDGE) continue;   // a garden's hedge is no tree's crown
                if (log && others.contains(((long) c[0] << 32) ^ (c[2] & 0xffffffffL))) continue;
                if (Blocks.isLeaves(b)) {
                    int own = (c[0] - bx) * (c[0] - bx) + (c[2] - bz) * (c[2] - bz);
                    boolean theirs = false;
                    for (int[] t : trunks) if ((c[0] - t[0]) * (c[0] - t[0]) + (c[2] - t[1]) * (c[2] - t[1]) < own) { theirs = true; break; }
                    if (theirs) continue;
                }
                cells.add(new int[]{c[0], c[1], c[2], b});
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++)
                    if (dx != 0 || dy != 0 || dz != 0) open.add(new int[]{c[0] + dx, c[1] + dy, c[2] + dz});
            }
            felled = new int[cells.size() * 4];
            for (int k = 0; k < cells.size(); k++) System.arraycopy(cells.get(k), 0, felled, k * 4, 4);
            for (int[] c : cells) g.setBlock(c[0], c[1], c[2], c[0] == bx && c[2] == bz && c[1] == by ? Blocks.stumpOf(block) : Blocks.AIR);
        } else if (felled != null) {
            for (int k = 0; k < felled.length; k += 4) {
                int cur = g.vox.block(felled[k], felled[k + 1], felled[k + 2]);
                if (cur == Blocks.AIR || cur == Blocks.stumpOf(block)) g.setBlock(felled[k], felled[k + 1], felled[k + 2], felled[k + 3]);
            }
            felled = null;
        }
    }

    @Override public String inspect(Rpg g) { return super.inspect(g) + "\n  " + skill.title + " " + level + " stock " + stock + "/" + stockMax + (regrowAt >= 0 ? " regrows@" + (int) regrowAt : "") + " struck " + (int) struck; }

    @Override public Map<String, Object> save() { Map<String, Object> m = super.save(); m.put("stock", stock); m.put("regrowAt", regrowAt); return m; }
    @Override public void load(Rpg g, Map<String, Object> m) {
        super.load(g, m);
        stock = astratto.util.Json.integer(m, "stock", stockMax);
        regrowAt = astratto.util.Json.num(m, "regrowAt", -1);
        setBlocks(g, !depleted());
    }
}
