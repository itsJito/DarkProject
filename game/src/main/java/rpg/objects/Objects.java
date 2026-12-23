package rpg.objects;

import java.util.ArrayList;
import java.util.List;
import rpg.Ids;
import rpg.Rpg;
import rpg.interact.WorldObject;
import rpg.item.ItemStack;
import rpg.world.Places;

/**
 * Every world object in the city, by stable id: the fixtures the map lays out (CityFixtures, in a fixed order, so their
 * ids are the same in every run and every save) and the things made in play - dropped items, fires, bodies.
 */
public final class Objects {
    private final Rpg g;
    private final Counted list = new Counted();
    /** A list that counts its own changes (for the snapshot all() reads). */
    private static final class Counted extends ArrayList<WorldObject> { int changes() { return modCount; } }
    private final List<Door> doors = new ArrayList<>();
    private final List<Door> jailDoors = new ArrayList<>();
    public final List<Furniture> furniture = new ArrayList<>();
    /** Every gathering node (fishing waters, berry patches, trees worked by a calling), as they are added. */
    public final List<Node> nodes = new ArrayList<>();

    public Objects(Rpg g) { this.g = g; }

    /**
     * The police evidence locker: what the law takes that its owner cannot be handed back (seized at an arrest, a stolen
     * thing whose owner is gone), kept under the station where nobody walks off with it. Made the first time it is needed.
     */
    public Container custody() {
        for (Container c : containers("evidence")) if (!c.removed) return c;
        var station = dark.world.DevCity.placeOrNull("police");
        float x = station == null ? 0 : station.cx(), z = station == null ? 0 : station.cz();
        Container c = new Container(g.state.newEntityId(), "evidence_locker", "Police evidence locker", "evidence", x, -32, z, 960, 0);
        c.locked = true;
        return add(c);
    }

    /**
     * What is in the world (not removed). a view over a snapshot of the list taken only
     * when something is added or taken out, with the removed passed over as it is read: it used to copy the whole list,
     * thousands of things, on every call - several times a frame - and the garbage of it was the collector's pauses. As
     * before, adding to the world while walking it is safe (the walk goes over the snapshot).
     */
    public List<WorldObject> all() { return view; }
    private WorldObject[] snap = new WorldObject[0];
    private int snapAt = -1;
    private WorldObject[] snapshot() { if (snapAt != list.changes()) { snap = list.toArray(new WorldObject[0]); snapAt = list.changes(); } return snap; }
    private final List<WorldObject> view = new java.util.AbstractList<>() {
        @Override public int size() { int n = 0; for (WorldObject o : snapshot()) if (!o.removed) n++; return n; }
        @Override public WorldObject get(int i) { int k = 0; for (WorldObject o : snapshot()) if (!o.removed) { if (k == i) return o; k++; } throw new IndexOutOfBoundsException(i); }
        @Override public java.util.Iterator<WorldObject> iterator() {
            final WorldObject[] a = snapshot();
            return new java.util.Iterator<>() {
                int i = next(0);
                private int next(int from) { while (from < a.length && a[from].removed) from++; return from; }
                @Override public boolean hasNext() { return i < a.length; }
                @Override public WorldObject next() { if (i >= a.length) throw new java.util.NoSuchElementException(); WorldObject o = a[i]; i = next(i + 1); return o; }
            };
        }
    };
    private int nodesAt = Integer.MIN_VALUE, activeAt = -1;
    private final List<WorldObject> active = new ArrayList<>();
    /** The containers by kind ("grave", "chest" ...), rebuilt only when the world's list changes. */
    private final java.util.Map<String, List<Container>> byKind = new java.util.HashMap<>();
    private int kindAt = -1;
    public List<Container> containers(String kind) {
        if (kindAt != list.changes()) {
            byKind.clear();
            for (WorldObject o : snapshot()) if (o instanceof Container c) byKind.computeIfAbsent(c.kind, k -> new ArrayList<>()).add(c);
            kindAt = list.changes();
        }
        return byKind.getOrDefault(kind, List.of());
    }
    /** When the removed were last swept out of the list. */
    private double sweptAt;
    public List<WorldObject> everything() { return list; }
    /**
     * the things within r of (x, z), from sixteen-metre squares rebuilt when the world's
     * list changes or half a second has passed (things that roll or are carried move between rebuilds by less than a
     * square). Asked every frame for what the player is looking at: it was every object in the world.
     */
    public List<WorldObject> near(float x, float z, float r) {
        // (a clock set back - a save loaded, a scene restarted - counts as time passed: the squares were never refreshed)
        if (gridAt != list.changes() || Math.abs(g.time - gridTime) > 0.5) {
            grid.clear();
            for (WorldObject o : snapshot()) if (!o.removed) grid.computeIfAbsent(square(o.x, o.z), k -> new ArrayList<>()).add(o);
            gridAt = list.changes(); gridTime = g.time;
        }
        List<WorldObject> out = new ArrayList<>();
        int x0 = (int) Math.floor((x - r) / 16) - 1, x1 = (int) Math.floor((x + r) / 16) + 1, z0 = (int) Math.floor((z - r) / 16) - 1, z1 = (int) Math.floor((z + r) / 16) + 1;
        for (int gx = x0; gx <= x1; gx++) for (int gz = z0; gz <= z1; gz++)
            for (WorldObject o : grid.getOrDefault(((long) gx << 32) ^ (gz & 0xffffffffL) ^ ((long) gx * 0x9E3779B1L), List.of()))
                if (!o.removed && Math.abs(o.x - x) <= r && Math.abs(o.z - z) <= r) out.add(o);
        return out;
    }
    private static long square(float x, float z) { int gx = (int) Math.floor(x / 16), gz = (int) Math.floor(z / 16); return ((long) gx << 32) ^ (gz & 0xffffffffL) ^ ((long) gx * 0x9E3779B1L); }
    private final java.util.Map<Long, List<WorldObject>> grid = new java.util.HashMap<>();
    private int gridAt = -1;
    private double gridTime;
    /** Takes things out of the world's list whole (a far chunk's growth let go; it is grown again on return). */
    public void unlist(java.util.Collection<? extends WorldObject> gone) {
        if (gone.isEmpty()) return;
        java.util.Set<WorldObject> set = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        set.addAll(gone);
        list.removeIf(set::contains);
    }
    /**
     * An object by id. from an index kept beside the list - rebuilt whenever the list has changed
     * size, since things are taken out of it from outside - instead of a walk of every object in the world per call.
     */
    public WorldObject get(long id) {
        if (list.size() != indexed) { byId.clear(); for (WorldObject o : list) byId.put(o.id, o); indexed = list.size(); }
        WorldObject o = byId.get(id);
        return o != null && o.id == id ? o : null;
    }
    private final java.util.Map<Long, WorldObject> byId = new java.util.HashMap<>();
    private int indexed = -1;
    public <T extends WorldObject> T add(T o) {
        list.add(o);
        if (indexed == list.size() - 1) { byId.put(o.id, o); indexed = list.size(); }
        if (o instanceof Door door) doors.add(door);
        if (o instanceof Node node) nodes.add(node);
        if (o instanceof Container c && c.kind.equals("chest")) c.solid(g);
        return o;
    }
    /** Every door, for the frame's physics read-back and the NPCs' door manners. */
    /** Is this in front of a door, or in one? Prisoners, strollers, anybody told to stand about: not there. */
    public boolean byDoor(float x, float y, float z, float within) {
        for (Door d : doors) if (!d.removed && Math.hypot(d.x - x, d.z - z) < within && Math.abs(d.y - y) < 1.5) return true;
        return false;
    }
    public List<Door> doors() { return java.util.Collections.unmodifiableList(doors); }

    /**
     * Whether a closed door stands across the line between two points (gamefixes: the AI saw through doors). A doorway's
     * cells are boxes from its floor to its height; a line entering any of them while the leaves are shut is blocked.
     */
    public boolean doorBlocks(float x0, float y0, float z0, float x1, float y1, float z1) {
        float minX = Math.min(x0, x1) - 1, maxX = Math.max(x0, x1) + 1, minZ = Math.min(z0, z1) - 1, maxZ = Math.max(z0, z1) + 1;
        for (Door d : doors) {
            if (!d.blocksSight()) continue;
            for (int[] c : d.cells) {
                if (c[0] + 1 < minX || c[0] > maxX || c[1] + 1 < minZ || c[1] > maxZ) continue;
                if (segmentHitsBox(x0, y0, z0, x1, y1, z1, c[0], d.floor, c[1], c[0] + 1, d.floor + d.height, c[1] + 1)) return true;
            }
        }
        return false;
    }

    /** Slab test: does the segment from (x0..) to (x1..) pass through the box? */
    static boolean segmentHitsBox(float x0, float y0, float z0, float x1, float y1, float z1, float bx0, float by0, float bz0, float bx1, float by1, float bz1) {
        float t0 = 0, t1 = 1;
        float[] o = {x0, y0, z0}, dlt = {x1 - x0, y1 - y0, z1 - z0}, lo = {bx0, by0, bz0}, hi = {bx1, by1, bz1};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(dlt[i]) < 1e-6f) { if (o[i] < lo[i] || o[i] > hi[i]) return false; continue; }
            float a = (lo[i] - o[i]) / dlt[i], b = (hi[i] - o[i]) / dlt[i];
            if (a > b) { float tmp = a; a = b; b = tmp; }
            t0 = Math.max(t0, a); t1 = Math.min(t1, b);
            if (t0 > t1) return false;
        }
        return true;
    }
    /** A cell door another map's fixtures made (named "<jurisdiction> cell door" for the first cell). */
    public void addJailDoor(Door d) { jailDoors.add(d); }
    /** Hands every door to the voxel world (rays, lines of sight and the local routes): once the map's doors are all placed. */
    public void registerDoors() { g.vox.doors(doors); }
    public Door jailDoor(String jurisdiction) {
        for (Door door : jailDoors) if (door.name.equals(jurisdiction + " cell door")) return door;
        return null;
    }
    /** The tree or rock a block belongs to (the trunk or crown, the ore), or null. */
    public Node nodeAt(int bx, int by, int bz) {
        // looked up in the eight-cell squares round the cell (the woods' thousands of trees)
        if (gridded != nodes.size()) {
            nodeGrid.clear();
            for (Node n : nodes) if (n.kind == Node.Kind.TREE || n.kind == Node.Kind.ROCK) nodeGrid.computeIfAbsent(gridKey(n.bx >> 3, n.bz >> 3), k -> new ArrayList<>()).add(n);
            gridded = nodes.size();
        }
        for (int gx = (bx >> 3) - 1; gx <= (bx >> 3) + 1; gx++) for (int gz = (bz >> 3) - 1; gz <= (bz >> 3) + 1; gz++)
            for (Node n : nodeGrid.getOrDefault(gridKey(gx, gz), List.of()))
                if (Math.abs(n.bx - bx) <= 4 && Math.abs(n.bz - bz) <= 4 && n.contains(bx, by, bz)) return n;
        return null;
    }
    private static long gridKey(int gx, int gz) { return (long) gx * 0x9E3779B1L ^ gz; }
    private final java.util.Map<Long, List<Node>> nodeGrid = new java.util.HashMap<>();
    private int gridded = -1;

    /** The standing furniture whose cells hold a block, or null. */
    public Furniture furnitureAt(int bx, int by, int bz) {
        for (Furniture f : furniture)
            if (f.exists() && bx >= f.x0 && bx <= f.x1 && bz >= f.z0 && bz <= f.z1 && by >= f.floor && by < f.floor + f.h) return f;
        return null;
    }

    /** Resolves a resident's bed from a route anchor that may sit beside the mattress. */
    public Furniture homeBed(rpg.ai.Npc resident) {
        int floor = Float.isFinite(resident.homeY) ? (int) Math.floor(resident.homeY + 0.1f)
                : rpg.world.Ground.cell(resident.homeX, resident.homeZ);
        Furniture exact = furnitureAt((int) Math.floor(resident.homeX), floor, (int) Math.floor(resident.homeZ));
        if (exact != null && exact.kind == Furniture.Kind.BED) return exact;
        if (resident.routine == null || resident.routine.home == null) return null;
        var home = dark.world.DevCity.placeOrNull(resident.routine.home);
        if (home == null) return null;
        Furniture nearest = null;
        double reach = 3;
        for (var spec : home.furniture) {
            if (!spec.kind().equals("BED") || spec.floor() != floor) continue;
            Furniture bed = furnitureAt(spec.x0(), floor, spec.z0());
            if (bed == null || bed.kind != Furniture.Kind.BED) continue;
            double distance = Math.hypot(bed.x - resident.homeX, bed.z - resident.homeZ);
            if (distance < reach) {
                reach = distance;
                nearest = bed;
            }
        }
        return nearest;
    }


    /** Drops a stack in the world (it keeps its owner and provenance). */
    public GroundItem drop(ItemStack s, float x, float y, float z) {
        GroundItem item=add(new GroundItem(g.state.newEntityId(),s,x,y,z));
        if(!s.def.natural && (s.def.slot==rpg.item.ItemDef.Slot.MAIN || s.def.slot==rpg.item.ItemDef.Slot.OFF)) {
            item.rotation=new float[]{0.9238795f,0.3826834f,0,0};
            item.wx=1.5f;item.wz=(Math.floorMod(item.id,7)-3)*0.3f;looseBody(item,true);
        }
        return item;
    }
    /** Let go of: it falls out of the hand it was in, not onto the floor by magic. */
    public GroundItem dropFrom(rpg.actor.Actor a, ItemStack s, float push) {
        float fx=-(float)Math.sin(a.yaw),fz=-(float)Math.cos(a.yaw);
        boolean posed=g.time-a.handAt<.25&&Math.hypot(a.hand[0]-a.x,a.hand[2]-a.z)<1.3&&Math.abs(a.hand[1]-a.y)<2.2;
        float x=posed?a.hand[0]:a.x+fx*.4f,y=posed?a.hand[1]:a.y+.7f,z=posed?a.hand[2]:a.z+fz*.4f;
        // out past the toes, not down your own trouser leg
        float ahead=(x-a.x)*fx+(z-a.z)*fz;
        if(ahead<.38f){x+=fx*(.38f-ahead);z+=fz*(.38f-ahead);}
        // never through a wall
        if(!g.vox.clear(a.x,a.y+1,a.z,x,Math.max(y,a.y+.3f),z)){x=a.x;z=a.z;}
        GroundItem item=add(new GroundItem(g.state.newEntityId(),s,x,y,z));
        item.rotation=new float[]{.9238795f,.3826834f,0,0};
        item.vx=fx*push;item.vz=fz*push;item.vy=push>1?.6f:0;item.wx=1.5f;item.wz=(Math.floorMod(item.id,7)-3)*.3f;
        looseBody(item,true);
        return item;
    }
    private void looseBody(GroundItem item,boolean lift) {
        var model=rpg.render.ItemModels.of(item.stack.def);int[] b=astratto.voxel.VoxRaster.bounds(model.vox());float unit=rpg.render.ItemModels.VOX;
        float hx=Math.max(0.025f,(b[3]-b[0])*unit/2),hy=Math.max(0.025f,(b[4]-b[1])*unit/2),hz=Math.max(0.025f,(b[5]-b[2])*unit/2);
        if(lift)item.y=Math.max(item.y,g.vox.groundY(item.x,item.y+2,item.z)+Math.max(hx,Math.max(hy,hz))+0.04f);
        item.rigid=g.game.reserve(astratto.bridge.AstrattoNative.KIND_RIGID);item.rigidSince=g.time;item.resumePhysics=false;
        var q=item.rotation;
        g.game.commands().rigidCreate(item.rigid,astratto.bridge.AstrattoNative.SHAPE_BOX,astratto.bridge.AstrattoNative.RIGID_DEBRIS|astratto.bridge.AstrattoNative.RIGID_NO_MOVERS,
                hx,hy,hz,Math.max(0.1f,item.stack.def.weight),item.x,item.y,item.z,q[0],q[1],q[2],q[3],item.vx,item.vy,item.vz,item.wx,item.wy,item.wz,0.8f,0.1f,0,null);
    }

    /**
     * One arrow, bolt or thrown blade where it ended up: lodged (held fast where it struck, point along dir), or loose -
     * a thin rigid body in the physics world, thrown on with a velocity, that tumbles and settles where it will.
     */
    public GroundItem dropAmmo(ItemStack one, float x, float y, float z, float[] dir, boolean lodged, float vx, float vy, float vz) {
        return dropLong(one, x, y, z, dir, lodged, vx, vy, vz);
    }

    /**
     * A long thing - an arrow, a thrown blade, a sword or a spear let go of - where it is, lodged or loose: loose, a thin
     * rigid body as long as the thing is, thrown on with a velocity, tumbling and settling where it will.
     */
    public GroundItem dropLong(ItemStack one, float x, float y, float z, float[] dir, boolean lodged, float vx, float vy, float vz) {
        GroundItem gi = add(new GroundItem(g.state.newEntityId(),one,x,y,z));
        float l = (float) Math.sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2]);
        gi.dir = l < 1e-5f ? new float[]{0, 0, 1} : new float[]{dir[0] / l, dir[1] / l, dir[2] / l};
        gi.lodged = lodged;
        if (!lodged) {
            float[] q = rpg.combat.CombatSystem.alongY(gi.dir);
            float half = rpg.combat.CombatSystem.lyingLength(one.def) / 2;
            boolean ammo = one.def.family == rpg.item.ItemDef.Family.ARROW || one.def.family == rpg.item.ItemDef.Family.BOLT;
            gi.rigid = g.game.reserve(astratto.bridge.AstrattoNative.KIND_RIGID);
            gi.rigidSince = g.time;
            g.game.commands().rigidCreate(gi.rigid, astratto.bridge.AstrattoNative.SHAPE_BOX, astratto.bridge.AstrattoNative.RIGID_DEBRIS | astratto.bridge.AstrattoNative.RIGID_NO_MOVERS,
                    ammo ? 0.02f : 0.04f, half, ammo ? 0.02f : 0.04f, ammo ? 0.05f : Math.max(0.1f, one.def.weight), x, y, z, q[0], q[1], q[2], q[3],
                    vx, vy, vz, (float) (Math.random() - 0.5) * 6, (float) (Math.random() - 0.5) * 2, (float) (Math.random() - 0.5) * 6, 0.95f, 0.1f, 0, null);
        }
        return gi;
    }

    /** Loose ammunition follows its rigid body until it settles (or a few seconds pass), then lies still where it came to rest. */
    private void settleAmmo() {
        for (WorldObject o : list) {
            if(!(o instanceof GroundItem gi))continue;
            if(gi.removed){if(gi.rigid!=0){g.game.commands().release(gi.rigid);gi.rigid=0;}continue;}
            if(gi.resumePhysics && gi.rotation!=null)looseBody(gi,false);
            if(gi.rigid==0)continue;
            var body = g.lastRigids.body(gi.rigid);
            if (body == null) { if (g.time - gi.rigidSince > 1) { gi.rigid = 0; } continue; }
            gi.x = body.x; gi.y = body.y; gi.z = body.z;
            float qw = body.qw, qx = body.qx, qy = body.qy, qz = body.qz;
            // the body's long axis (its +y) in the world
            if(gi.rotation!=null){gi.rotation[0]=qw;gi.rotation[1]=qx;gi.rotation[2]=qy;gi.rotation[3]=qz;gi.vx=body.vx;gi.vy=body.vy;gi.vz=body.vz;gi.wx=body.wx;gi.wy=body.wy;gi.wz=body.wz;}
            else gi.dir = new float[]{2 * (qx * qy - qw * qz), 1 - 2 * (qx * qx + qz * qz), 2 * (qy * qz + qw * qx)};
            if (body.asleep || g.time - gi.rigidSince > 8 || gi.y < Places.FLOOR - 8) {
                g.game.commands().release(gi.rigid); gi.rigid = 0;
                if (gi.y < Places.FLOOR - 8) gi.y = g.vox.groundY(gi.x, Places.FLOOR + 2, gi.z) + 0.03f;
            }
        }
    }

    public void update(float dt) {
        // regrowth is a matter of game minutes: the thousands of trees, rocks and patches are looked
        // at once a game minute, not every tick
        int minute = (int) g.state.minutes;
        if (minute != nodesAt) { nodesAt = minute; for (Node n : nodes) n.update(g); }
        // the nets and fires kept apart, rebuilt only when the world's list changes (two walks over
        // tens of thousands of things a tick found a handful)
        if (activeAt != list.changes()) {
            active.clear();
            for (WorldObject o : snapshot()) if (o instanceof FishingNet || o instanceof Fire) active.add(o);
            activeAt = list.changes();
        }
        for (int i = 0; i < active.size(); i++) if (active.get(i) instanceof FishingNet net && !net.removed) net.update(g);
        
        for (int i = 0; i < active.size(); i++) if (active.get(i) instanceof Fire fire && !fire.removed) fire.update(g, dt);
        // the burnt-out fires and the picked-up things swept out now and then, not every frame
        if (Math.abs(g.time - sweptAt) > 1.0) { sweptAt = g.time; list.removeIf(o -> o.removed && (o instanceof Fire || (o instanceof GroundItem gi && !Ids.fixture(gi.id)))); }
        doorsForNpcs();
        // a shut door at rest is followed only
        // when someone is by it (the player, or anyone moving near); the rest wait as they are
        for (Door d : doors) if (!d.idle() || Math.abs(d.x - g.player.x) < 12 && Math.abs(d.z - g.player.z) < 12 || doorsNear.contains(d) && near(d, 3)) d.update(g, g.lastRigids);
        settleAmmo();
    }

    /** In the doorway, or by it bound for somewhere on its far side (a dog idling beside a door does not hold it open). */
    private static boolean passing(Door d, rpg.ai.Npc n) {
        double dd = Math.hypot(n.x - d.x, n.z - d.z);
        if (dd >= 2.6) return false;
        float bx = n.legs != null ? n.legsX : n.gx, bz = n.legs != null ? n.legsZ : n.gz;
        // in the doorway itself, or by it with somewhere to be (a step that crosses its line, or the door itself as the goal):
        // someone merely standing beside it - an officer posted at the door, a smoker by the entrance - does not hold it open
        return dd < 0.6 || n.hasGoalPos && (dd < 1.3 || d.side(n.x, n.z) != d.side(bx, bz) || d.side(n.x, n.z) != d.side(n.gx, n.gz) || Math.hypot(n.gx - d.x, n.gz - d.z) < 1.2);
    }

    /** The people moving about, binned by 8-cell squares (built once a tick). */
    private final java.util.Map<Long, List<rpg.ai.Npc>> movers = new java.util.HashMap<>();
    private void binMovers() {
        movers.clear();
        for (var n : g.npcs) if (n.alive && n.loaded) movers.computeIfAbsent(bin(n.x, n.z), k -> new ArrayList<>()).add(n);
    }
    private static long bin(float x, float z) { return ((long) Math.floorDiv((int) Math.floor(x), 8) << 32) ^ (Math.floorDiv((int) Math.floor(z), 8) & 0xffffffffL); }
    /** Whether anyone moving is within a reach of a door (the 8-cell squares round it). */
    private boolean near(Door d, float reach) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            List<rpg.ai.Npc> l = movers.get(bin(d.x + dx * 8, d.z + dz * 8));
            if (l != null) for (var n : l) if (Math.abs(n.x - d.x) < reach && Math.abs(n.z - d.z) < reach) return true;
        }
        return false;
    }
    private final List<rpg.ai.Npc> nearDoor = new ArrayList<>();
    /** Doors someone is waiting at to come through (since when), until a hand is on them. */
    private final java.util.Map<Long, Double> openWait = new java.util.HashMap<>();

    /** NPCs open unlocked doors on their way through and close them behind them. */
    /** The doors binned by the same squares (they do not move; rebuilt when doors are added). */
    private final java.util.Map<Long, List<Door>> doorGrid = new java.util.HashMap<>();
    private int doorGridFor = -1;
    /** The doors in the squares round anyone moving this tick, and every door a passer-by left open. */
    private final java.util.Set<Door> doorsNear = new java.util.LinkedHashSet<>();
    private void doorsNearMovers() {
        if (doorGridFor != doors.size()) {
            doorGrid.clear();
            for (Door d : doors) doorGrid.computeIfAbsent(bin(d.x, d.z), k -> new ArrayList<>()).add(d);
            doorGridFor = doors.size();
        }
        doorsNear.clear();
        for (long key : movers.keySet()) {
            int bx = (int) (key >> 32), bz = (int) key;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                List<Door> l = doorGrid.get(((long) (bx + dx) << 32) ^ ((bz + dz) & 0xffffffffL));
                if (l != null) doorsNear.addAll(l);
            }
        }
        for (Door d : doors) if (d.open && d.autoOpened) doorsNear.add(d);
    }

    private void doorsForNpcs() {
        binMovers();
        doorsNearMovers();
        for (Door d : doorsNear) {
            // only those within the squares round the door are asked (every door asked every person)
            nearDoor.clear();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) { List<rpg.ai.Npc> l = movers.get(bin(d.x + dx * 8, d.z + dz * 8)); if (l != null) nearDoor.addAll(l); }
            if (nearDoor.isEmpty() && !(d.open && d.autoOpened)) continue;
            boolean near = false;
            rpg.ai.Npc by = null;
            // near means passing through: in the doorway, or by it with somewhere to be on its far side - someone who
            // has come through and stopped just inside (a shopkeeper at her counter) no longer holds it open behind her
            // a mugger, a dog, a brute - anything with
            // hands - opens an unlocked door too; a beast does not (its routes keep to open ways)
            rpg.ai.Npc atHandle = null;
            for (var n : nearDoor) {
                    if (n.asleep() || n.reacting || g.law.inCustody(n)) continue;
                if (g.city != null && g.city.raids.shut(n, d)) continue;   // stood next to it on a warrant. Hands off till the word
                if (passing(d, n)) { near = true; by = n; if (Math.hypot(n.x - d.x, n.z - d.z) < 1.25) atHandle = n; }
            }
            // the door is opened by a hand on it: whoever is coming through steps up within reach first; anyone kept
            // waiting by it more than a moment (a crowd, an odd approach) has it opened for them all the same
            if (!near) openWait.remove(d.id);
            if (!d.open && !d.locked && near) {
                double since = openWait.computeIfAbsent(d.id, k -> g.time);
                if (atHandle != null || g.time - since > 1.2) { d.setOpen(g, true, atHandle != null ? atHandle : by, 0); d.autoOpened = true; d.autoCloseAt = g.time + 3; openWait.remove(d.id); }
            }
            // a locked door its owner (or whoever carries its key) is on their way through: unlocked, opened, and locked
            // again behind them once it is shut (gamefixes: people open their own doors)
            if (!d.open && d.locked) for (var n : nearDoor) {
                if (n.asleep() || n.reacting || g.law.inCustody(n) || Math.hypot(n.x - d.x, n.z - d.z) > 3.0) continue;
                boolean keyHolder = d.keeps(n.id) || d.key != null && n.has(d.key, 1);
                // where they are bound lies through it: the trip's end across its line, or the next step of the way the door
                // itself or past it (gamefixes: the police stood at their own office door all shift - the duty lockers lie on
                // the office's side of the door's line, round the corner through the lobby, so the trip's end alone said no)
                float bx = n.legs != null ? n.legsX : n.gx, bz = n.legs != null ? n.legsZ : n.gz;
                boolean through = d.side(n.x, n.z) != d.side(bx, bz) || d.side(n.x, n.z) != d.side(n.gx, n.gz) || Math.hypot(n.gx - d.x, n.gz - d.z) < 1.2;
                if (!keyHolder || !n.hasGoalPos || !through) continue;
                d.setLocked(g, false); d.setOpen(g, true, n, 0); d.autoOpened = true; d.relock = true; d.autoCloseAt = g.time + 3;
                g.state.commit("DoorUnlocked", n.id, d.id, d.jurisdiction(), 0, d.name + " (passing through)");
                break;
            }
            if (d.open && d.autoOpened && !near && g.time > d.autoCloseAt && !d.blocked(g) && Math.hypot(g.player.x - d.x, g.player.z - d.z) > 2.2) {
                d.setOpen(g, false, null, 0); d.autoOpened = false;
            }
        }
    }
}
