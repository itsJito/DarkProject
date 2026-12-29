package rpg.objects;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.interact.WorldObject;
import rpg.world.Blocks;
import rpg.world.Places;

/**
 * A piece of furniture (owned furnishing): an object, not a block and not an item - it has its own model, an
 * owner, a placement and persistent state, and stands in the world on invisible collision cells so bodies, arrows and
 * eyes meet it where it is drawn. A bed can be slept in by its owner (or in an unowned one), skipping the night through
 * the catch-up clock; the archery target scores the arrows that strike its cells.
 */
public final class Furniture extends WorldObject {
    public rpg.render.InteriorModel interior;
    public enum Kind {
        TABLE("Table", Blocks.TABLE), COUNTER("Counter", Blocks.TABLE), CRATE("Crate", Blocks.CRATE), BOOKCASE("Bookcase", Blocks.BOOKCASE),
        BED("Bed", Blocks.BED), TARGET("Shooting target", Blocks.TARGET), HEADSTONE("Headstone", Blocks.HEADSTONE), SLAB("Cell slab", Blocks.BED),
        /** A bench at a diner's table; solid, like every seat: a sitter is set down onto it (rpg.ai.Seating). */
        BENCH("Bench", Blocks.SEAT),
        // seats, tables and case pieces
        // (solid, see-through to light), beds, the hearth (stone), and what hangs on a wall or a ceiling or lies on the
        // floor (no cells at all). seats and the
        // standing candelabra are solid now; only a rug, what hangs flat on a wall and what hangs from the ceiling are not
        CHAIR("Chair", Blocks.SEAT), ARMCHAIR("Armchair", Blocks.SEAT), SOFA("Settee", Blocks.SEAT), STOOL("Stool", Blocks.SEAT),
        DINING_TABLE("Dining table", Blocks.TABLE), DESK("Writing desk", Blocks.TABLE), WARDROBE("Wardrobe", Blocks.TABLE), DRESSER("Chest of drawers", Blocks.TABLE),
        NIGHTSTAND("Bedside table", Blocks.TABLE), SIDEBOARD("Sideboard", Blocks.TABLE), CLOCK("Longcase clock", Blocks.TABLE), CUPBOARD("Kitchen dresser", Blocks.TABLE),
        SHELVES("Pantry shelves", Blocks.TABLE), WINE_RACK("Wine rack", Blocks.TABLE), FOURPOSTER("Four-poster bed", Blocks.BED), BATHTUB("Bathtub", Blocks.TABLE),
        FIREPLACE("Fireplace", Blocks.HEADSTONE), CHANDELIER("Chandelier", Blocks.AIR),
        RUG("Rug", Blocks.AIR), PAINTING("Painting", Blocks.AIR), MIRROR("Mirror", Blocks.AIR), WEAPON_RACK("Gun rack", Blocks.AIR),
        POT_RACK("Pot rack", Blocks.AIR), PLANTER("Potted fern", Blocks.TABLE), BUST("Marble bust", Blocks.HEADSTONE),
        /** A light on the wall: a low room's light, where a ceiling light would strike a head (no cells). */
        SCONCE("Wall light", Blocks.AIR),
        // storeroom, office, nursery and hallway pieces, fully destructible
        BARREL("Barrel", Blocks.TABLE), KEG("Keg", Blocks.TABLE), LECTERN("Lectern", Blocks.TABLE),
        CRADLE("Cradle", Blocks.TABLE), COAT_RACK("Coat rack", Blocks.TABLE),
        GLOBE("Globe", Blocks.TABLE), TOOL_RACK("Tool rack", Blocks.AIR), MAP_TABLE("Map table", Blocks.TABLE),
        DISPLAY_CABINET("Display cabinet", Blocks.TABLE), FOLDING_SCREEN("Folding screen", Blocks.TABLE), SACKS("Sacks", Blocks.TABLE),
        // a funeral home's coffin
        COFFIN("Coffin", Blocks.TABLE),
        // pieces for homes and halls: a mounted trophy, the notice board, the jewellery stand, the workbench
        TROPHY_HEAD("Mounted trophy", Blocks.AIR), NOTICE_BOARD("Notice board", Blocks.AIR),
        JEWELLERY_STAND("Jewellery stand", Blocks.TABLE),
        WORKBENCH("Workbench", Blocks.TABLE),
        // building security: a wall camera high in a corner, the footage computer that records it,
        // and the alarm panel by the door - each a destructible piece, damaged by the same hits as any other
        CCTV_CAMERA("Security camera", Blocks.AIR), FOOTAGE_COMPUTER("Footage computer", Blocks.TABLE), ALARM_PANEL("Alarm panel", Blocks.AIR),
        /** the hospital's cremation retort: where collected bodies are taken (dark.life.Remains). */
        CREMATOR("Cremation retort", Blocks.TABLE),
        SAFE("Safe", Blocks.TABLE), JEWEL_CASE("Jewelry case", Blocks.TABLE), VENDING("Vending machine", Blocks.TABLE), JUKEBOX("Jukebox", Blocks.TABLE),
        DUMBBELLS("Dumbbells", Blocks.TABLE), FLOOR_LAMP("Floor lamp", Blocks.TABLE),
        LOCKBOX("Lockbox", Blocks.TABLE), FOOTLOCKER("Footlocker", Blocks.TABLE), TRUNK("Trunk", Blocks.TABLE), CABINET("Cabinet", Blocks.TABLE),
        STREET_LIGHT("Street light", 5, 1, Failure.MAST),
        LAMP_POST("Lamp post", 3, 1, Failure.MAST),
        TRAFFIC_LIGHT("Traffic light", 4, 1, Failure.MAST),
        CROSSING_LIGHT("Pedestrian signal", 3, 1, Failure.MAST),
        BUS_STOP("Bus shelter", 3, 3, Failure.FRAME),
        HYDRANT("Fire hydrant", 1, 1, Failure.FLANGE),
        PARKING_METER("Parking meter", 2, 1, Failure.MAST),
        STREET_SIGN("Street sign", 3, 1, Failure.MAST),
        NEWS_BOX("Newspaper dispenser", 2, 1, Failure.SHELL),
        PHONE_BOOTH("Phone booth", 3, 1, Failure.FRAME),
        TRASH_CAN("Trash can", 1, 1, Failure.SHELL),
        WHEEL_BIN("Wheelie bin", 2, 1, Failure.SHELL),
        DUMPSTER("Dumpster", 2, 2, Failure.SHELL),
        WOOD_FENCE("Wooden fence", 2, 3, Failure.TIMBER),
        GARDEN_FENCE("Garden fence", 1, 3, Failure.TIMBER),
        CHAIN_LINK("Chain-link fence", 2, 3, Failure.MESH),
        METAL_FENCE("Metal fence", 2, 3, Failure.RAIL),
        ROAD_BARRIER("Road barrier", 1, 2, Failure.BARRIER);

        public enum Failure { MAST, FRAME, FLANGE, SHELL, TIMBER, MESH, RAIL, BARRIER }
        public final Failure failure;
        public final int height, span;

        Kind(String title, int height, int span, Failure failure) {
            this.title = title;
            this.height = height;
            this.span = span;
            this.failure = failure;
            this.block = Blocks.TABLE;
        }
        public final String title;
        public final int block;
        Kind(String title, int block) { this.title = title; this.block = block; failure = null; height = span = 0; }
        /** Slept in. */
        public boolean bed() { return this == BED || this == FOURPOSTER; }
        /** Sat on. */
        public boolean seat() { return this == BENCH || this == CHAIR || this == ARMCHAIR || this == SOFA || this == STOOL; }
        /**
         * The light it gives, if any: {radius (m), r, g, b, height above its floor}. A wall light or a desk lamp a small pool,
         * a chandelier a room's light from above, a fire in the grate (only while it burns, see fuel).
         */
        public float[] light() {
            return switch (this) {
                case STREET_LIGHT -> new float[]{15, 7.4f, 4.7f, 2.1f, 4.32f};
                case LAMP_POST -> new float[]{10, 5.4f, 3.3f, 1.4f, 2.65f};
                case CHANDELIER -> new float[]{11, 4.2f, 2.9f, 1.45f, -1.05f};
                case SCONCE -> new float[]{6.5f, 2.6f, 1.8f, 0.82f, 1.85f};
                case FIREPLACE -> new float[]{8, 3.2f, 1.6f, 0.55f, 0.5f};
                case FLOOR_LAMP -> new float[]{6.5f, 2.9f, 2.0f, .92f, 1.42f};
                case VENDING -> new float[]{3.4f, 1.1f, .95f, .7f, 1.25f};
                case JUKEBOX -> new float[]{4.4f, 2.1f, .95f, .55f, 1.05f};
                case DESK, NIGHTSTAND -> new float[]{3.2f, 1.5f, 1.0f, 0.45f, 0.95f};
                default -> null;
            };
        }
    }

    /** Surface heights above the floor (m): a table's top, a counter's top, a bed's mattress. */
    public static final float TABLE_TOP = 0.8f, COUNTER_TOP = 1.0f, MATTRESS = 0.55f, SEAT = 0.46f;

    public final Kind kind;
    /** Authoritative count is updated immediately. The slide and pickup timing are visual only. */
    public int drawerBundles = -1;
    private int beforeGesture = -1;
    private double drawerAt = -99;
    private float startExtension;
    private Actor.Reach drawerGesture;

    public void animateDrawer(double now, Actor.Reach gesture) {
        startExtension = drawerExtension(now);
        beforeGesture = drawerBundles;
        drawerGesture = gesture;
        drawerAt = now;
    }

    public int visibleBundles(double now) {
        if (drawerGesture == Actor.Reach.CASH && now - drawerAt < drawerGesture.contact)
            return beforeGesture;
        if (drawerGesture == Actor.Reach.DRAWER_PUSH && now - drawerAt < drawerGesture.release)
            return beforeGesture;
        return drawerBundles;
    }

    public float drawerExtension(double now) {
        if (drawerGesture == null || drawerGesture == Actor.Reach.CASH || now - drawerAt >= drawerGesture.release)
            return drawerBundles < 0 ? 0 : 1;
        float u = Math.clamp((float)(now - drawerAt - drawerGesture.contact) /
                (drawerGesture.release - drawerGesture.contact), 0, 1);
        float target = drawerGesture == Actor.Reach.DRAWER_PULL ? 1 : 0;
        return startExtension + (target - startExtension) * u * u * (3 - 2 * u);
    }

    /** On, stocked, armed: whatever the piece shows. Part of its look, so go through show(). */
    public int state;
    public void show(int s) { if (state == s) return; state = s; drawKey = null; }
    /** What's laid out in it, drawn over the piece (the jewelry case). */
    public transient int[][] display;
    public transient String displayKey;
    /** Chris: how many of each thing are standing on a shop shelf, end to end. Null: not that sort of shelf. */
    public transient int[] lots;
    public transient List<rpg.render.SmartModels.Leaf> leaves;
    public static final float SWING = .62f;
    private transient boolean ajar;
    private transient double swingAt = -99;
    private transient float swingFrom;
    public boolean ajar() { return ajar; }
    public void open(double now, boolean on) { if (ajar == on) return; swingFrom = swing(now); ajar = on; swingAt = now; }
    /** How far its doors stand open, 0..1. */
    public float swing(double now) {
        float u = Math.clamp((float) ((now - swingAt) / SWING), 0, 1);
        return swingFrom + ((ajar ? 1 : 0) - swingFrom) * u * u * (3 - 2 * u);
    }

    /** The cells it stands on: x0..x1, z0..z1 from the floor up, h cells tall. */
    public final int x0, z0, x1, z1, h;
    /** Quarter turns from facing +z (the side a bed's head, a counter's front, a target's face is on). */
    public final int facing;
    /** Built and standing (furniture a build spot makes is not, until it is built). */
    public boolean placed;
    /** The floor it stands on (the cell above the floor's own blocks): the ground floor's, or an upper storey's. */
    public final int floor;
    /** The renderer's key for its model (made once). */
    public transient String drawKey;
    /** The seed its model was made with (its look, and whether it is the plain one). */
    public transient int drawSeed;
    /** A fireplace's fire: game minutes of wood left in the grate (0: cold). */
    public float fuel;
    /** A working household's version of the piece (a stone hearth, not a marble fireplace). */
    public boolean plain;
    /** A table laid for a meal (its bowls, cups, bread and candle drawn on it). */
    public boolean laid;

    public Furniture(long id, Kind kind, int x0, int z0, int x1, int z1, int h, int facing, long owner, boolean placed) {
        this(id, kind, x0, z0, x1, z1, h, facing, owner, placed, Places.FLOOR);
    }
    /** On any floor: floor is the first cell above that floor's blocks. */
    public Furniture(long id, Kind kind, int x0, int z0, int x1, int z1, int h, int facing, long owner, boolean placed, int floor) {
        super(id, kind.name().toLowerCase(), kind.title, (x0 + x1 + 1) / 2f, floor + Math.min(1f, h * 0.5f), (z0 + z1 + 1) / 2f);
        this.kind = kind; this.x0 = Math.min(x0, x1); this.z0 = Math.min(z0, z1); this.x1 = Math.max(x0, x1); this.z1 = Math.max(z0, z1); this.h = h;
        this.facing = facing; this.owner = owner; this.placed = placed; this.floor = floor;
    }

    /** Convert a contact point in the fixture mesh into world coordinates. */
    public void reach(Actor actor, double time, Actor.Reach kind, float u, float height, float v) {
        float c = (float)Math.cos(yaw()), s = (float)Math.sin(yaw());
        actor.reach(time, kind, x + u*c + v*s, floor + height, z - u*s + v*c);
    }

    public float yaw() { return facing * (float) Math.PI / 2; }
    /**
     * how far a chair stands out from
     * its table (0 tucked under, 1 drawn right out: CHAIR_PULL m back from the table), eased toward pullTarget; and who
     * sits in it (0: no one).
     */
    public transient float pull, pullTarget;
    public transient long sitter;
    /** When whoever pulled it out last had a hand on it (game s). */
    public transient double drawnAt = -99;
    /** How far up the blanket's pulled, 0 to 1 (a bed). */
    public transient float covered;
    public static final float CHAIR_PULL = 0.45f;
    /** Jim: a four metre bench is not one man's. A place a metre; sitter is just whoever's nearest the end of the row. */
    private transient long[] row;
    public int places() { return kind == Kind.BENCH || kind == Kind.SOFA ? Math.max(1, (int) Math.max(width(), depth())) : 1; }
    private boolean here(Rpg g, long id) { return id != 0 && (g.actor(id) instanceof Npc n ? n.alive && n.seatFurniture == this.id : g.player != null && id == g.player.id && g.city != null && g.city.smart.sitting.on() == this); }
    /** Somebody's on it and there's no squeezing in. */
    private boolean inUse(Rpg g, Actor a) { return g.city != null && a == g.player && g.city.life.scenarios.used(this); }
    /** Chris: the player wants it. Whoever's only on the way there is out of luck and goes and finds something else. */
    public void claim(Rpg g) {
        long me = g.player.id; if (places() == 1) { if (sitter != 0 && sitter != me) { shift(g, sitter); sitter = 0; } return; }
        if (spot(g, me) >= 0) return;
        for (long id : row.clone()) if (g.actor(id) instanceof Npc n && !(n.seated && n.seatDown)) { shift(g, id); leave(id); return; }
    }
    private void shift(Rpg g, long id) { if (g.actor(id) instanceof Npc n && n.seatFurniture == this.id) { g.ai.brain().seating.stand(n); n.nextThink = 0; } }
    /** No room for this one. */
    public boolean taken(Rpg g, long by) {
        if (places() > 1) return spot(g, by) < 0;
        if (sitter == 0 || sitter == by) return false;
        // dead, dragged off or gone in a load, and never got up properly: nobody's keeping it for him. (A chair's held while he draws it out)
        if (seat() && kind != Kind.CHAIR && !here(g, sitter)) sitter = 0;
        return sitter != 0;
    }
    /** Everybody down for a place on it, whether or not they're really there. For the checks. */
    public List<Long> holders() { var l = new ArrayList<Long>(); if (sitter != 0) l.add(sitter); if (row != null) for (long id : row) if (id != 0 && id != sitter) l.add(id); return l; }
    /** A load: nobody's sat anywhere yet. */
    public void vacate() { sitter = 0; row = null; pull = pullTarget = 0; }
    /** Which place along it is theirs, or would be (-1: full). */
    public int spot(Rpg g, long id) {
        int n = places(), want = (int) Math.floorMod(id, (long) n); if (n == 1) return 0;
        if (row == null) row = new long[n];
        for (int i = 0; i < n; i++) if (row[i] == id) return i;
        for (int i = 0; i < n; i++) { int k = (want + i) % n; if (!here(g, row[k])) return k; }
        return -1;
    }
    public int seatedOn(Rpg g) { if (places() == 1) return sitter == 0 ? 0 : 1; int k = 0; if (row != null) for (long id : row) if (here(g, id)) k++; return k; }
    /** This one, put back exactly where they were. */
    public void take(Rpg g, long id, int place) { int n = places(); if (n > 1 && place >= 0 && place < n) { if (row == null) row = new long[n]; row[place] = id; if (sitter == 0) sitter = id; } else take(g, id); }
    public void take(Rpg g, long id) { if (places() == 1) { sitter = id; return; } int k = spot(g, id); if (k >= 0) row[k] = id; if (sitter == 0 || !here(g, sitter)) sitter = id; }
    public void leave(long id) {
        if (row != null) for (int i = 0; i < row.length; i++) if (row[i] == id) row[i] = 0;
        if (sitter != id) return;
        sitter = 0; if (row != null) for (long o : row) if (o != 0) sitter = o;
    }
    public boolean table() { return kind == Kind.TABLE || kind == Kind.DINING_TABLE; }
    /** Whether a person sits on it (a chair, a stool, a bench, an armchair, a settee). */
    public boolean seat() { return kind == Kind.CHAIR || kind == Kind.STOOL || kind == Kind.BENCH || kind == Kind.ARMCHAIR || kind == Kind.SOFA; }
    /** The way a seat faces (toward its table): {x, z}. */
    public float[] front() { return new float[]{(float) -Math.sin(yaw()), (float) -Math.cos(yaw())}; }
    public float width() { return x1 - x0 + 1; }
    public float depth() { return z1 - z0 + 1; }

    @Override public boolean exists() { return placed && !removed; }
    @Override public float focusRadius() { return Math.max(0.6f, Math.max(width(), depth()) * 0.55f); }

    /** A long counter occupies a low box, not a head-height sphere several metres wide. */
    @Override public float focusEntry(float ox, float oy, float oz, float dx, float dy, float dz) {
        float top = switch (kind) { case TABLE -> TABLE_TOP; case COUNTER -> COUNTER_TOP; case BED, SLAB -> 0.65f; case BENCH -> SEAT; default -> h; };
        float enter = 0, exit = Float.POSITIVE_INFINITY;
        for (int axis = 0; axis < 3; axis++) {
            float o = axis == 0 ? ox : axis == 1 ? oy : oz, d = axis == 0 ? dx : axis == 1 ? dy : dz;
            float lo = axis == 0 ? x0 : axis == 1 ? floor : z0, hi = axis == 0 ? x1 + 1 : axis == 1 ? floor + top : z1 + 1;
            if (Math.abs(d) < 1e-6f) { if (o < lo || o > hi) return Float.POSITIVE_INFINITY; continue; }
            float a = (lo - o) / d, b = (hi - o) / d;
            enter = Math.max(enter, Math.min(a, b)); exit = Math.min(exit, Math.max(a, b));
            if (enter > exit) return Float.POSITIVE_INFINITY;
        }
        return enter;
    }

    /** Puts the collision cells in or takes them out (the model is drawn while it is placed). */
    public void place(Rpg g, boolean on) {
        placed = on;
        // a piece with no cells (a rug, a painting, a chandelier, a chair) leaves the world's blocks as they are
        if (kind.block == Blocks.AIR) return;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = 0; y < h; y++) g.setBlock(x, floor + y, z, on ? kind.block : Blocks.AIR);
    }

    /**
     * A service a game layer hangs on a piece of furniture - an ATM in a cabinet, a wardrobe's outfits, a
     * locker, a shop's register: its options are offered first, and its actions are tried before the furniture's own.
     */
    public interface Service {
        List<Option> options(Rpg g, Actor a, Furniture f);
        /** The action carried out, or null when it is not this service's (the furniture's own action is tried next). */
        Result perform(Rpg g, Actor a, Furniture f, String action, long req);
        /** Null to let the furniture decide who may sleep in it; otherwise the refusal ("" for allowed). */
        default String sleepRefusal(Rpg g, Actor a, Furniture f) { return null; }
        /** One at a time? A cash machine, yes. Nobody queues up politely to rob a till though. */
        default boolean alone(Furniture f, String action) { return false; }
    }
    public transient Service service;

    @Override public List<Option> options(Rpg g, Actor a) {
        List<Option> o = new ArrayList<>();
        var sitting = g.city == null || a != g.player ? null : g.city.smart.sitting;
        if (sitting != null && sitting.on() != null) return sitting.options(g.cfg.interactRange + 1);
        if (service != null) {
            boolean taken = g.city != null && a == g.player && !g.city.life.scenarios.available(this, a);
            for (Option x : service.options(g, a, this)) if (!taken || !service.alone(this, x.id())) o.add(x);   // Chris: you can see her standing there. It doesn't need a sign
        }
        if(g.city!=null && kind.failure!=null && g.wreckage!=null && g.wreckage.damaged(this)) {
            boolean filed=g.wreckage.states.get(id).reported;
            o.add(Option.when(!filed,"report_damage","Report",6,"Already reported",g.cfg.interactRange));
            return o;
        }
        var activity = g.city==null ? null : dark.ai.FixtureActivity.of(this);
        if (sitting != null && (seat() && activity != null || table() && sitting.chairAt(this) != null)) {
            String no = seat() ? sitting.refusal(this) : null;
            if (no == null || !no.isEmpty()) o.add(Option.when(no == null, "sit", "Sit", 1, no, g.cfg.interactRange));
        } else if (activity!=null && g.city.life.scenarios.available(this,a)) o.add(Option.on("fixture_break",activity.label,1,g.cfg.interactRange));
        if ((kind.bed() || kind == Kind.SLAB) && !inUse(g, a)) o.add(Option.when(sleepRefusal(g, a) == null, "sleep", "Sleep", 10, sleepRefusal(g, a), g.cfg.interactRange));
        if (kind == Kind.FIREPLACE) o.add(Option.when(a.has(rpg.item.Items.LOGS, 1), "stoke", fuel > 0 ? "Add log" : "Light", 9, "You need logs.", g.cfg.interactRange));
        return o;
    }

    public boolean cellSlab() { return kind == Kind.SLAB; }

    /** Null when the actor may sleep here now, else why not. */
    public String sleepRefusal(Rpg g, Actor a) {
        if (service != null) { String s = service.sleepRefusal(g, a, this); if (s != null) return s.isEmpty() ? null : s; }
        if (cellSlab()) return a == g.player && g.law.inCustody(a) ? null : "This slab is reserved for prisoners.";
        if (owner != 0 && owner != a.id) return "This is " + g.nameOf(owner) + "'s bed.";
        for (Npc n : g.npcs) if (n.alive && n.loaded && (n.hostileToPlayer || n.fightTarget == a.id) && n.distTo(a) < 14) return "You can't sleep with enemies nearby.";
        if (a.cs.busy()) return "You're busy.";
        return null;
    }

    @Override public Result perform(Rpg g, Actor a, String action, long req) {
        if (g.city != null && a == g.player && action.startsWith("sit_")) return g.city.smart.sitting.perform(action);
        if (g.city != null && a == g.player && action.equals("sit")) {
            // it's the chair he's got to reach, not the middle of a table for twelve
            Furniture chair = seat() ? this : g.city.smart.sitting.chairAt(this);
            if (chair == null) return Result.no("No free chair");
            String far = places() > 1 ? null : chair.reach(g, a, g.cfg.interactRange + 1);
            return far != null ? Result.no(far) : g.city.smart.sitting.sit(chair);
        }
        String why = reach(g, a, g.cfg.interactRange);
        if (why != null) return Result.no(why);
        if (action.equals("sleep") && inUse(g, a)) return Result.no(null);
        if (service != null) {
            // the prompt was drawn a moment ago, somebody may have got here since
            if (g.city != null && a == g.player && service.alone(this, action) && !g.city.life.scenarios.available(this, a)) return Result.no(null);
            Result r = service.perform(g, a, this, action, req); if (r != null) return r;
        }
        if(action.equals("report_damage") && g.city!=null)
            return g.city.life.works.report(g,a,this,req);
        if (action.equals("fixture_break") && g.city!=null) {
            if(g.wreckage!=null && g.wreckage.damaged(this)) return Result.no("It needs repair.");
            var activity=dark.ai.FixtureActivity.of(this);
            return activity==null ? Result.no("Unavailable.") : activity.use(g,a,this,req);
        }
        if (action.equals("stoke") && kind == Kind.FIREPLACE) return stoke(g, a, req);
        if (action.equals("sleep") && (kind.bed() || kind == Kind.SLAB)) {
            why = sleepRefusal(g, a);
            if (why != null) return Result.no(why);
            if (cellSlab() && a == g.player) { if (g.ui != null) g.ui.fadeThen(g.law::sleepThroughSentence); else g.law.sleepThroughSentence(); return Result.ok(); }
            // sleep until six in the morning (at least an hour): time passes through the catch-up coordinator
            double hour = g.state.hourOfDay();
            double minutes = Math.max(60, ((6 - hour + 24) % 24) * 60);
            g.state.commit(req, "Slept", a.id, id, jurisdiction(), 0, String.format("%.0f minutes in %s", minutes, label()));
            g.advanceTime(minutes, "sleeping");
            if (a == g.player) g.restoreWorld("slept");
            a.hp = a.maxHp(); a.stamina = a.maxStamina();
            if (a == g.player) g.chat.say("You sleep soundly and wake at " + g.state.clockText() + ", rested.");
            return Result.ok();
        }
        return Result.no("You can't do that.");
    }

    @Override public String inspect(Rpg g) { return super.inspect(g) + String.format("\n  %s cells (%d,%d)-(%d,%d) h%d facing %d placed=%s", kind, x0, z0, x1, z1, h, facing, placed); }

    /** A fire minutes a log keeps going in a grate. */
    public static final float LOG_MINUTES = 90, FUEL_MAX = 360;

    /** A log from the hands onto the grate (a fire laid and lit if it was cold). */
    public Result stoke(Rpg g, Actor a, long req) {
        if (kind != Kind.FIREPLACE) return Result.no("That's no hearth.");
        if (fuel >= FUEL_MAX - LOG_MINUTES) return Result.no("The fire has all the wood it can take.");
        // the logs are looked for before any are taken
        if (!a.has(rpg.item.Items.LOGS, 1)) return Result.no(fuel > 0 ? "You have no logs to put on it." : "You need logs to lay a fire.");
        if (a.takeItems(rpg.item.Items.LOGS, 1).isEmpty()) return Result.no("You need logs.");
        boolean lit = fuel <= 0;
        fuel = Math.min(FUEL_MAX, fuel + LOG_MINUTES);
        g.state.burn(rpg.item.Items.LOGS, 1);
        g.state.commit(req, lit ? "FireLit" : "FireStoked", a.id, id, jurisdiction(), 0, String.format("%.0f minutes of fire", fuel));
        if (g.sfx != null) g.sfx.play(lit ? "crackle" : "wood.light", x, floor + 0.4f, z, 0.6f);
        if (a == g.player) g.chat.say(lit ? "You lay a fire in the grate and light it." : "You put another log on the fire.");
        return Result.ok();
    }


    @Override public Map<String, Object> save() { Map<String, Object> m = super.save(); m.put("placed", placed); if (fuel > 0) m.put("fuel", fuel); if (state != 0) m.put("state", state); return m; }
    @Override public void load(Rpg g, Map<String, Object> m) { super.load(g, m); place(g, astratto.util.Json.bool(m, "placed", placed)); fuel = (float) astratto.util.Json.num(m, "fuel", 0); show((int) astratto.util.Json.num(m, "state", state)); }
}
