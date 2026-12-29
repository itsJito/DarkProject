package dark.property;

import dark.City;
import dark.item.CityItems;
import dark.world.CityFixtures;
import dark.world.DevCity;
import dark.world.SmartFixtures;
import java.util.*;
import rpg.Ids;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.interact.*;
import rpg.item.*;
import rpg.objects.*;
import rpg.objects.StorageBox.Size;

/** David: a box in every home. Who owns it, who gets in it, and what happens when you wasn't supposed to. */
public final class Storage {
    /** Two numbers a home, in the order they stand: the box, then what's in it. No room? Skip it, nobody else moves up. */
    public static final long FIRST = Ids.CITY_FIXTURES + 360_000; private static final int EACH = 2, LAST = 20_000;
    public static boolean ours(long id) { return id >= FIRST && id < FIRST + LAST; }
    /** Seconds down at the lock before it gives, for them that ain't got a screen. */
    public static final float PICK_SECONDS = 7.5f;
    /** How long somebody else leaves the lid up. */
    private static final double LEFT_OPEN = 2.6;

    private final Rpg g; private final City city;
    private final Map<String, StorageBox> boxes = new LinkedHashMap<>();
    private final Map<Furniture, Double> shutting = new HashMap<>();
    private final Map<Long, Long> at = new HashMap<>();   // who's on which lock, so one go is one crime
    private double settleAt;
    public Storage(Rpg g, City city) { this.g = g; this.city = city; }

    // ------------------------------------------------------------------ where they stand
    private static boolean lived(DevCity.Place p) { return p.use == DevCity.Use.HOME || p.use == DevCity.Use.UNIT; }
    /** By the bed, back to a wall, nothin' blocked. What size is the home's own number, and the cabinet only goes where there's height for it. */
    public static void install(Rpg g) {
        long id = FIRST; int none = 0, made = 0;
        for (DevCity.Place p : DevCity.PLACES) {
            if (!lived(p)) continue;
            long mine = id; id += EACH;
            int floor = p.use == DevCity.Use.UNIT && !p.doors.isEmpty() ? p.doors.get(0).floor() : DevCity.FLOOR;
            Size want = p.use == DevCity.Use.UNIT ? Size.TRUNK : Size.values()[(int) Math.floorMod((mine - FIRST) / EACH * 7 + 1, 4L)];
            Furniture f = null; Size got = null;
            for (Size s : want.tall == 2 ? new Size[]{want, Size.TRUNK} : new Size[]{want}) {
                int[] at = SmartFixtures.wall(g, p, s.kind, s.kind.title, s.tall, "bed", floor);
                if (at == null) continue;
                f = new Furniture(mine, s.kind, at[0], at[1], at[2], at[3], s.tall, at[4], 0, false, floor); got = s; break;
            }
            if (f == null) { none++; System.out.println("[Storage] no room for a box in " + p.id); continue; }
            SmartFixtures.put(g, p.id, f, got.kind.title);
            StorageBox b = new StorageBox(mine + 1, got, f, p.id); b.locked = p.use == DevCity.Use.HOME;
            g.objects.add(b); made++;
        }
        System.out.println("[Storage] " + made + " boxes, " + none + " homes with no room");
    }
    /** After everybody's got a home, and again after a load. */
    public void bind() {
        boxes.clear(); shutting.clear(); at.clear();
        for (var o : g.objects.everything()) if (o instanceof StorageBox b) { boxes.put(b.home, b); b.shares = id -> lives(b, id); b.body.service = new Prompt(b); }
        settle(); if (g.baseline == null) for (StorageBox b : boxes.values()) stock(b);
        for (StorageBox b : boxes.values()) show(b);
    }
    private boolean lives(StorageBox b, long who) {
        var u = city.leases.units.get(b.home); if (u != null) return u.access(who);
        if (g.actor(who) instanceof Npc n) return n.routine != null && b.home.equals(n.routine.home);
        return dark.world.Homes.lives(b.home, who);
    }
    /** Whoever moved out or died don't own it no more. The next one livin' there does. */
    private void settle() {
        settleAt = g.time + 5; Map<String, Long> first = new HashMap<>(); Set<Long> alive = new HashSet<>();
        for (Npc n : g.npcs) if (n.alive && !n.dummy && n.routine != null && n.routine.home != null) { first.merge(n.routine.home, n.id, Math::min); alive.add(n.id); }
        for (StorageBox b : boxes.values()) {
            var u = city.leases.units.get(b.home);
            long who = u != null ? u.tenant != 0 ? u.tenant : u.owner : alive.contains(b.owner) && lives(b, b.owner) ? b.owner : first.getOrDefault(b.home, 0L);
            b.owner = who; b.body.owner = who;
        }
    }
    /** What people really got at home. All of it's stuff the town sells already. */
    private void stock(StorageBox b) {
        if (!(g.actor(b.owner) instanceof Npc n)) return;
        var r = new Random(b.id * 7919 + 17); List<ItemStack> l = new ArrayList<>(); List<String> rails = new ArrayList<>(city.wardrobe.shop.keySet());
        for (int k = b.size.ordinal() + r.nextInt(2); k > 0 && !rails.isEmpty(); k--) { var s = city.wardrobe.shop.get(rails.get(r.nextInt(rails.size()))); l.add(new ItemStack(CityItems.garment(s.sku, s.name, s.color), 1)); }
        if (r.nextFloat() < .55f) l.add(new ItemStack(CityItems.BANDAGE, 1 + r.nextInt(2)));
        if (r.nextFloat() < .3f) l.add(new ItemStack(CityItems.PACKS.get(r.nextInt(CityItems.PACKS.size())), 1));
        if (r.nextFloat() < (b.size == Size.LOCKBOX ? .8f : .25f)) for (String s : new String[]{"gold_ring", "gold_necklace"}) if (Items.find(s) != null && r.nextBoolean()) l.add(new ItemStack(Items.find(s), 1));
        if (b.size != Size.LOCKBOX && r.nextFloat() < .3f) l.add(new ItemStack(r.nextBoolean() ? CityItems.BAT : CityItems.POOL_CUE, 1));
        for (ItemStack s : l) { s.owner = b.owner; if (b.contents.add(s)) g.state.mint(s.def, s.amount); }
    }

    // ------------------------------------------------------------------ what everybody calls
    public Collection<StorageBox> all() { return boxes.values(); }
    /** Theirs, at home. Null: they ain't got one (visitors, soldiers, folks with no address). */
    public StorageBox of(Actor a) {
        var u = city.leases.home(a.id); if (u != null && boxes.get(u.id) != null) return boxes.get(u.id);
        return a instanceof Npc n && n.routine != null && n.routine.home != null ? boxes.get(n.routine.home) : null;
    }
    public StorageBox in(String place) { return boxes.get(place); }
    public StorageBox at(Furniture f) { for (StorageBox b : boxes.values()) if (b.body == f) return b; return null; }
    /** {x, z, yaw}: where you stand to get in it. */
    public float[] stand(StorageBox b) { float[] f = b.body.front(); return new float[]{b.x + f[0] * .95f, b.z + f[1] * .95f, (float) Math.atan2(f[0], f[1])}; }
    /** Hands on it and the lid comes up; goes down by itself. Null when it's open, else why not. */
    public String open(Actor a, StorageBox b) {
        String no = why(a, b); if (no != null || away(a)) return no;   // a lid don't lift itself in an empty room
        city.smart.hands(a, b.body); goIn(a, b); b.body.open(g.time, true); shutting.put(b.body, g.time + LEFT_OPEN); return null;
    }
    /** Simon: David, some of them can't even shut a bloody lid. Stays up till somebody comes and looks. */
    public void leaveOpen(StorageBox b) { shutting.remove(b.body); b.body.open(g.time, true); }
    /** n of what's in that slot, out of whatever they carryin' and into the box. All of it or none of it. */
    public String put(Actor a, Inventory from, int slot, int n, StorageBox b) { return put(a, from, slot, n, b, null); }
    public String put(Actor a, Inventory from, int slot, int n, StorageBox b, int[] spot) {
        String no = why(a, b); if (no != null) return no;
        ItemStack s = from.get(slot); if (s == null) return "Gone"; String what = Math.min(n, s.amount) + " x " + s.def.name;
        no = Inventory.shift(from, slot, n, b.contents, spot); if (no != null) return no;
        g.state.commit("ItemDeposited", a.id, b.id, b.jurisdiction(), 0, what); show(b); return null;
    }
    /** The other way. If it ain't their box, that's theft, and whoever's lookin' saw it. */
    public String take(Actor a, StorageBox b, int slot, int n) {
        String no = why(a, b); if (no != null) return no;
        Result r = b.lift(g, a, slot, n); show(b); return r.rejected() ? r.reason() : null;
    }
    /** Every frame while they down at the lock. True when it gives. The crime's on the first touch, once. */
    public boolean pick(Actor a, StorageBox b, double since, float seconds) {
        if (!b.locked) { a.tending = 0; at.remove(a.id); return true; }
        if (near(a, b) != null) return false;
        Long lock = at.put(a.id, b.id); if ((lock == null || lock != b.id) && !b.mine(a)) { var ev = g.state.commit("LockTampered", a.id, b.id, b.jurisdiction(), 0, b.name); g.law.crime(a, "LOCKPICKING", b.owner, 0, b, ev.id()); }
        if (!away(a)) atLock(a, b);
        if (a instanceof Npc n) n.wantYaw = (float) Math.atan2(-(b.x - a.x), -(b.z - a.z));
        if (g.time - since < seconds) return false;
        a.tending = 0; at.remove(a.id); b.locked = false; g.state.commit("LockPicked", a.id, b.id, b.jurisdiction(), 0, b.name); return true;
    }
    /** Where the lock is on each of them, x y z, and the spot to work it from, x z. */
    public float[] lockAt(StorageBox b) {
        float[] f = b.body.front(); float fwd = switch (b.size) { case LOCKBOX -> .08f; case FOOTLOCKER -> .06f; default -> .15f; }, up = switch (b.size) { case LOCKBOX -> .66f; case FOOTLOCKER -> .32f; case TRUNK -> .42f; case CABINET -> .9f; };
        float near = .84f;
        return new float[]{b.x + f[0] * fwd, b.body.floor + up, b.z + f[1] * fwd, b.x + f[0] * near, b.z + f[1] * near};
    }
    /** Hands on the actual lock, whoever's hands. The low ones you get down and lean over. */
    public void atLock(Actor a, StorageBox b) {
        float[] l = lockAt(b); a.tending = b.id; a.tendStyle = Actor.TEND_FINE; a.tendX = l[0]; a.tendY = l[1]; a.tendZ = l[2]; if (l[1] - b.body.floor >= .5f) return;
        boolean leaning = a.use == Actor.Use.COUNT;   // right down on his heels, back straight. The lean's what put his nose on the lid
       
        if (!leaning || g.time > a.useTill - .4) a.use(g.time - (leaning ? .5 : 0), Actor.Use.COUNT, 2f, a.x, l[1] - .1f, a.z);
    }
    /** Got up, ran off, got hit: whoever was pickin' it ain't no more. */
    public void letGo(Actor a) { a.tending = 0; at.remove(a.id); }
    /** Only somebody it belongs to. Null when it's done. */
    public String lock(Actor a, StorageBox b, boolean on) {
        if (b.owner == 0 || !b.mine(a)) return "Not yours"; String no = near(a, b); if (no != null) return no;
        if (b.locked != on) { b.locked = on; if (g.sfx != null && !away(a)) g.sfx.play("lock", b.x, b.y, b.z, .4f); } return null;
    }
    /** Somebody nobody's lookin' at. */
    private static boolean away(Actor a) { return a instanceof Npc n && !n.loaded; }
    private String near(Actor a, StorageBox b) { return !b.body.exists() ? "Broken" : away(a) ? null : b.reach(g, a, g.cfg.interactRange + .3f); }   // somebody nobody's lookin' at ain't got real feet
    private String why(Actor a, StorageBox b) { String no = near(a, b); return no != null ? no : b.locked && !b.mine(a) ? "Locked" : null; }

    // ------------------------------------------------------------------ broke open
    /** Took a bat to it: everything's on the floor, and it's still theirs. */
    public void spill(Furniture f) {
        StorageBox b = at(f); if (b == null) return; b.locked = false; int k = 0; float[] out = f.front();
        for (int i = 0; i < b.contents.size(); i++) {
            ItemStack s = b.contents.get(i); if (s == null) continue; if (s.owner == 0) s.owner = b.owner;
            ItemStack all = b.contents.take(i, s.amount); double t = k++ * 2.4; float far = .15f + .05f * (k % 5);
            g.objects.drop(all, b.x + out[0] * .35f + (float) Math.sin(t) * far, f.floor + .3f, b.z + out[1] * .35f + (float) Math.cos(t) * far);
        }
        if (k > 0) g.state.commit("StorageSpilled", 0, b.id, b.jurisdiction(), 0, k + " things out of " + b.name);
    }
    /** Hand on the handle first, then in there with the shelves. */
    private record In(Actor a, StorageBox b, double from) {}
    private final List<In> in = new ArrayList<>();
    private void goIn(Actor a, StorageBox b) { if (b.size == Size.CABINET) { in.removeIf(i -> i.a == a); in.add(new In(a, b, g.time)); } }
    private boolean reachIn(In i) {
        float u = (float) (g.time - i.from); if (i.a.use != Actor.Use.RUMMAGE || u > 1.3f) return true; if (u < .55f) return false;
        float k = Math.min(1, (u - .55f) / .55f); k *= k * (3 - 2 * k); float[] f = i.b.body.front(); float out = .12f - .3f * k;
        i.a.useX = i.b.body.x + f[0] * out; i.a.useZ = i.b.body.z + f[1] * out; i.a.useY = i.b.body.floor + 1 + .1f * k; return false;
    }
    /** Somethin' in it or not: you can tell when the lid's up. */
    private void show(StorageBox b) { b.body.show(b.contents.isEmpty() ? 0 : 1); }
    public void update() {
        in.removeIf(this::reachIn);
        shutting.entrySet().removeIf(e -> { if (g.time < e.getValue()) return false; e.getKey().open(g.time, false); return true; });
        if (g.time < settleAt && settleAt - g.time < 10) return;
        settle(); for (StorageBox b : boxes.values()) show(b);
    }

    // ------------------------------------------------------------------ the player's end of it
    private final class Prompt implements Furniture.Service {
        final StorageBox b; Prompt(StorageBox b) { this.b = b; }
        @Override public boolean alone(Furniture f, String action) { return true; }
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            if (a != g.player || !f.exists()) return List.of(); float r = g.cfg.interactRange + .3f; List<Option> o = new ArrayList<>(); boolean mine = b.mine(a);
            if (b.locked && !mine) { String no = Lockpicking.refusal(g, a); o.add(Option.off("box_open", "Open", 12, "Locked", r)); o.add(Option.when(no == null, "box_pick", "Pick lock", 13, no, r)); return o; }
            o.add(Option.on("box_open", mine ? "Open" : "Search", 12, r));
            if (mine && b.owner != 0) o.add(Option.on("box_lock", b.locked ? "Unlock" : "Lock", 4, r));
            return o;
        }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            switch (action) {
                case "box_open" -> { String no = why(a, b); if (no != null) return Result.no(no); if (g.ui != null) g.ui.casing.onto(f); if (!city.smart.instant) goIn(a, b); city.smart.work(f, () -> { String late = why(a, b); if (late != null) city.notices.refuse(late); else { g.state.commit("ContainerOpened", a.id, b.id, b.jurisdiction(), 0, b.name); g.ui.openContainer(b); } }); return Result.ok(); }
                case "box_pick" -> { return g.lockpicking.start(a, b); }
                case "box_lock" -> { String no = lock(a, b, !b.locked); return no == null ? Result.ok() : Result.no(no); }
                default -> { return null; }
            }
        }
    }
}
