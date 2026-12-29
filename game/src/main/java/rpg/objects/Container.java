package rpg.objects;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.interact.WorldObject;
import rpg.item.ItemIO;
import rpg.item.ItemStack;
import rpg.item.Inventory;
import rpg.item.Items;

/**
 * A container: a chest, a locker, a crate of cargo. Its contents are items in exactly one place; taking moves
 * them to the taker atomically (all or nothing - a full inventory takes nothing). Taking what belongs to someone else
 * is physically possible: the item keeps its owner and is marked stolen, and a theft is committed for witnesses to see.
 */
public class Container extends WorldObject {
    public final Inventory contents;
    public final Map<String, Integer> custodySlots = new java.util.HashMap<>();
    /** (0.4.6) Whose held possessions a jail's chest keeps (0: nobody's), returned to them when they are let out. */
    public long custodyOf;
    public boolean locked;
    public int lockLevel;
    /** (0.4.4) The floor it stands on, where known (a chest upstairs is drawn on its own floor, not the ground's top). */
    public float floorY = Float.NaN;
    /** (0.4.9) Which way it faces (its front, the lid's hasp, toward -z turned by this), and how far its lid is up (0..1, drawn). */
    public float yaw = (float) Math.PI, lid;
    /**
     * (0.4.9) Which of the chest designs it is: by what it holds - an evidence locker's or a jail's an iron-bound coffer,
     * an arms chest a strongbox, a store's a pine trunk, an old one the domed travelling chest - else as its id falls.
     */
    public int style() {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.contains("evidence") || n.contains("held") || n.contains("strongbox")) return 4;
        if (n.contains("arms") || n.contains("records")) return 0;
        if (n.contains("larder") || n.contains("store") || n.contains("tack") || kind.equals("cargo")) return 3;
        if (n.startsWith("old ")) return 1;
        return (int) Math.floorMod(id * 2654435761L >>> 9, rpg.render.Props.CHEST_STYLES);
    }
    /** (0.4.9) Whether this is a chest with a lid a body lifts (not a trough, a locker's door). */
    public boolean lidded() { return kind.equals("chest") || kind.equals("cargo") || kind.equals("loot"); }
    /** (0.4.9) How long lifting a chest's lid takes (s): the screen opens only once it is up. */
    public static final float OPEN_TIME = rpg.Tuning.f("chests.openTime", 0.85f);
    public final String kind;
    /** Who may take freely besides the owner (the owner only: someone's own locker). */
    public boolean ownerOnly;

    public Container(long id, String def, String name, String kind, float x, float y, float z, int size, long owner) {
        super(id, def, name, x, y, z);
        this.kind = kind; this.owner = owner;
        // a chest is a 10 x 10 grid, a corpse 8 x 5 like a person's own, a cart's crate 10 x 6
        int[] dims = switch (kind) { case "chest" -> size > 100 ? new int[]{16, Math.max(1, (size + 15) / 16)} : new int[]{10, 10}; case "corpse" -> new int[]{8, 5}; case "cargo" -> new int[]{10, 6}; case "memorial", "claim", "escrow" -> new int[]{16, Math.max(1,(size+15)/16)}; default -> new int[]{10, Math.max(1, (size + 9) / 10)}; };
        this.contents = new Inventory(dims[0], dims[1]);
        // custody holds the complete possessions, including filled worn bags
        this.contents.container = !kind.equals("corpse") && !kind.equals("claim") && !kind.equals("escrow");
    }

    /** Puts it in even if the grid gotta get longer. For lockers and holsters, where "no room" used to mean somebody's gun was just gone. */
    public boolean keep(ItemStack s) { for (int i = 0; i < 6; i++) { if (contents.add(s)) return true; contents.growRows(contents.h + 2); } return contents.add(s); }

    /** The drawn chest's half extents (Gfx: a 0.94 x 0.66 x 0.64 box on the floor). */
    public static final float CHEST_HX = 0.47f, CHEST_HY = 0.34f, CHEST_HZ = 0.32f;
    private long solidBody;

    /**
     * (0.2.2, gamefixes: chests had no collision) a chest is solid: a fixed box exactly its drawn size, so bodies stand
     * against it and it can be stood on.
     */
    /** (0.4.4) A chest's body stands on its own floor (an upstairs chest's stood on the roof, a downstairs one's on the floor above). */
    public void solid(Rpg g) {
        if (solidBody != 0 || g.game == null) return;
        solidBody = g.game.reserve(astratto.bridge.AstrattoNative.KIND_RIGID);
        g.game.commands().rigidCreate(solidBody, astratto.bridge.AstrattoNative.SHAPE_BOX, astratto.bridge.AstrattoNative.RIGID_STATIC, CHEST_HX, CHEST_HY, CHEST_HZ, 0,
                x, (Float.isFinite(floorY) ? floorY : rpg.world.Ground.at(x, z)) + CHEST_HY, z, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.6f, 0.1f, 0, null);
    }

    /** The fixed body taken away (the container gone from the world). */
    public void unsolid(Rpg g) { if (solidBody != 0 && g.game != null) { g.game.commands().release(solidBody); solidBody = 0; } }

    /** A transient view over an actor's live inventory; never registered or serialized as a second owner. */
    protected Container(long id,String name,String kind,float x,float y,float z,long owner,Inventory contents) {
        super(id,kind,name,x,y,z);this.kind=kind;this.owner=owner;this.contents=contents;
    }

    @Override public float focusRadius() { return 0.7f; }

    @Override public String label() { return name + (locked ? " (locked)" : ""); }


    public boolean isTheft(Actor a) { return owner != 0 && owner != a.id; }
    /** Locked, for this one. */
    protected boolean shut(Actor a) { return locked; }

    @Override public List<Option> options(Rpg g, Actor a) {
        List<Option> o = new ArrayList<>();
        float r = g.cfg.interactRange;
        if (kind.equals("claim") || kind.equals("escrow") || kind.equals("evidence")) return o;
        String open = kind.equals("cargo") ? "Search" : "Open";
        if (locked) {
            o.add(Option.off("open", open, 10, "Locked", r));
            // (0.3.7) any lock, any hand: a lockpick carried (none needed from Thieving 50); the lock's grade in the label
            String why = rpg.interact.Lockpicking.refusal(g, a);
            o.add(Option.when(why == null, "lockpick", "Pick (" + rpg.interact.Lockpicking.Difficulty.of(lockLevel).title + ")", 9, why, r));
        } else o.add(Option.on("open", open + (isTheft(a) ? " (owned)" : ""), 10, r));
        return o;
    }

    @Override public Result perform(Rpg g, Actor a, String action, long req) {
        String why = reach(g, a, g.cfg.interactRange);
        if (why != null) return Result.no(why);
        if (kind.equals("claim") || kind.equals("escrow")) return Result.no("Held by police");
        if (action.equals("open")) {
            if (shut(a)) return Result.no("Locked");
            // (0.4.9, gamefixes: opening a chest is an act the body does - interruptible - and the screen shows only once
            // the chest is open) a person stoops to a lidded chest and lifts the lid; moved or struck before it is up,
            // they stop; up, its contents are theirs to see. A lid already up (they were just in it) opens at once.
            boolean person = a == g.player || a instanceof rpg.ai.Npc n && n.domain == astratto.ai.AgentDomain.HUMAN;
            if (person && lidded() && lid < 0.95f) {
                g.interact.begin(new rpg.interact.Work(a, this, "openchest", "Opening", OPEN_TIME, false, g.time, () -> {
                    if (a == g.player && g.ui != null) g.ui.openContainer(this);
                    g.state.commit(req, "ContainerOpened", a.id, id, jurisdiction(), 0, name);
                    return Result.ok();
                }));
                if (g.sfx != null) g.sfx.play("wood", x, y + 0.4f, z, 0.35f, 0.8f, 8);
                return Result.started();
            }
            if (a == g.player) g.ui.openContainer(this);
            g.state.commit(req, "ContainerOpened", a.id, id, jurisdiction(), 0, name);
            return Result.ok();
        }
        if (action.equals("lockpick")) return g.lockpicking.start(a, this);
        if (action.startsWith("take:")) return take(g, a, Integer.parseInt(action.substring(5)), Integer.MAX_VALUE, req);
        if (action.startsWith("takeall")) {
            // takeall, takeall:equipment (gear: anything worn or wielded) or takeall:items (everything else)
            java.util.function.Predicate<ItemStack> which = takeAllFilter(action);
            List<ItemStack> all = contents.stacks().stream().filter(which).toList();
            if (all.isEmpty()) return Result.no(action.endsWith(":equipment") ? "There's no equipment in it." : action.endsWith(":items") ? "There are no items in it." : "It's empty.");
            if (!a.canStoreAll(all)) return Result.no("You don't have enough inventory space.");
            for (int i = 0; i < contents.size(); i++) if (contents.get(i) != null && which.test(contents.get(i))) { Result r = take(g, a, i, Integer.MAX_VALUE, g.state.newRequestId()); if (r.rejected()) return r; }
            return Result.ok();
        }
        if (action.equals("depositcoins")) {
            // the gold carried, into it (the bank's "Deposit Gold")
            if (!kind.equals("vault")) return Result.no("You can't do that.");
            int n = a.count(rpg.item.Items.COINS);
            if (n <= 0) return Result.no("You aren't carrying any gold.");
            ItemStack probe = new ItemStack(rpg.item.Items.COINS, n);
            if (!contents.canAdd(probe)) return Result.no("There's no room for it.");
            for (ItemStack coin : a.takeItems(rpg.item.Items.COINS, n)) contents.add(coin);
            g.state.commit(g.state.newRequestId(), "ItemDeposited", a.id, id, jurisdiction(), 0, n + " x Gold coins");
            if (a == g.player && g.sfx != null) g.sfx.ui("LootCoinSmall", 0.5f);
            return Result.ok();
        }
        if (action.equals("depositall")) {
            // everything carried into it (gamefixes: "Move All" at the bank) - what is worn stays worn; a bag that still
            // holds things stays carried; anything that will not fit stays in the pack
            int moved = 0, left = 0;
            for (var from : a.grids()) for (int slot = 0; slot < from.size(); slot++) {
                ItemStack s = from.get(slot);
                if (s == null) continue;
                ItemStack moving = s.copyWhole();
                if (!contents.accepts(moving) || !contents.canAdd(moving)) { left++; continue; }
                from.take(slot, s.amount);
                contents.add(moving);
                moved++;
                g.state.commit(g.state.newRequestId(), "ItemDeposited", a.id, id, jurisdiction(), 0, moving.toString());
            }
            if (moved == 0) return Result.no(left > 0 ? "There's no room for any of it." : "You aren't carrying anything.");
            if (a == g.player) { if (g.sfx != null) g.sfx.ui("ContainerOpen", 0.4f); if (left > 0) g.chat.warn("Full: " + left + " left over"); }
            return Result.ok();
        }
        if (action.startsWith("deposit:")) {
            // deposit:<slot> from the base grid, or deposit:<grid>:<slot>[:<x>:<y>:<turned>] from any carried grid to a place
            String[] f = action.substring(8).split(":");
            var grids = a.grids();
            int gi = f.length >= 2 ? Integer.parseInt(f[0]) : 0, slot = Integer.parseInt(f[f.length >= 2 ? 1 : 0]);
            if (gi < 0 || gi >= grids.size()) return Result.no("Nothing there.");
            var from = grids.get(gi);
            ItemStack s = from.get(slot);
            if (s == null) return Result.no("Nothing there.");
            // (0.2.2, gamefixes) a caravan's crate takes things like any other box - what is in it when it arrives goes
            // into the receiving store's stock with the rest of the load
            ItemStack moving = s.copyWhole();
            if (!contents.accepts(moving)) return Result.no("Only an empty bag can go inside another container.");
            boolean placed = f.length >= 5 && contents.fits(moving.footprint(), Integer.parseInt(f[2]), Integer.parseInt(f[3]), f[4].equals("1"), -1);
            if (!placed && !contents.canAdd(moving)) return Result.no("It's full.");
            from.take(slot, s.amount);
            if (placed) contents.putAt(moving, Integer.parseInt(f[2]), Integer.parseInt(f[3]), f[4].equals("1")); else contents.add(moving);
            g.state.commit(req, "ItemDeposited", a.id, id, jurisdiction(), 0, moving.toString());
            return Result.ok();
        }
        return Result.no("You can't do that.");
    }

    static java.util.function.Predicate<ItemStack> takeAllFilter(String action) {
        if (action.endsWith(":equipment")) return s -> s.def.equippable();
        if (action.endsWith(":items")) return s -> !s.def.equippable();
        return s -> true;
    }

    /** Moves a slot's stack to the actor: all of it or nothing. */
    public Result take(Rpg g, Actor a, int slot, int n, long req) {
        String why = reach(g, a, g.cfg.interactRange);
        if (why != null) return Result.no(why);
        return lift(g, a, slot, n, req);
    }
    public Result lift(Rpg g, Actor a, int slot, int n) { return lift(g, a, slot, n, g.state.newRequestId()); }
    /** Out of here and into that spot, or it stays put. */
    public Result hand(Rpg g, Actor a, int slot, int n, Inventory to, int[] at) { String why = reach(g, a, g.cfg.interactRange + .3f); if (why != null) return Result.no(why); spot = at; into = to; try { return lift(g, a, slot, n); } finally { spot = null; into = null; } }
    private transient int[] spot; private transient Inventory into;
    /** The handover, once they're close enough. */
    private Result lift(Rpg g, Actor a, int slot, int n, long req) {
        if (shut(a)) return Result.no("Locked");
        ItemStack s = contents.get(slot);
        if (s == null) return Result.no("That's no longer there.");
        if (ownerOnly && owner != a.id) return Result.no("That isn't yours to search.");
        n = Math.min(n, s.amount);
        ItemStack moving = n == s.amount ? s.copyWhole() : s.copy(n);   // David: a plain copy of a bag is an empty bag. Folks was losin' they shit
        boolean theft = isTheft(a) && moving.owner != a.id;
        if (theft) moving.markStolen(owner);
        if (into != null ? !into.putAt(moving, spot[0], spot[1], spot[2] == 1) : !a.canStore(moving)) return Result.no("No room");
        contents.take(slot, n);
        a.grab(g.time, x, y + 0.4f, z);
        if (into == null) a.store(moving);
        var ev = g.state.commit(req, "ItemTaken", a.id, id, jurisdiction(), 0, moving + " from " + name);
        if (theft) g.law.theft(a, owner, moving, this, ev.id());
        if (a == g.player && g.sfx != null) g.sfx.pickup(moving, 0.5f);
        onTaken(g);
        return Result.ok();
    }

    protected void onTaken(Rpg g) { }

    @Override public String inspect(Rpg g) { return super.inspect(g) + "\n  locked=" + locked + " contents=" + contents.stacks(); }

    @Override public Map<String, Object> save() { Map<String, Object> m = super.save(); m.put("locked", locked); m.put("gridCells", contents.size()); m.put("items", ItemIO.inventory(contents)); if (!custodySlots.isEmpty()) m.put("custodySlots", new java.util.HashMap<>(custodySlots)); if (custodyOf != 0) m.put("custodyOf", custodyOf); return m; }
    @Override public void load(Rpg g, Map<String, Object> m) { super.load(g, m); locked = astratto.util.Json.bool(m, "locked", locked); ItemIO.homeless.clear(); ItemIO.inventory(contents, astratto.util.Json.list(m, "items")); for (ItemStack s : ItemIO.homeless) { while (!contents.canAdd(s) && contents.h < 60) contents.growRows(contents.h + 1); contents.add(s); } ItemIO.homeless.clear(); custodySlots.clear(); custodyOf = (long) astratto.util.Json.num(m, "custodyOf", 0); if (removed) unsolid(g);
        var slots = astratto.util.Json.obj(m, "custodySlots"); if (slots != null) for (var entry : slots.entrySet()) if (entry.getValue() instanceof Number value) custodySlots.put(entry.getKey(), value.intValue());
    }
}
