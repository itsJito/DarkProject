package dark.smart;

import dark.City;
import dark.econ.Money;
import dark.econ.Stores;
import dark.item.CityItems;
import dark.world.CityFixtures;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.interact.*;
import rpg.item.*;
import rpg.objects.*;

/**
 * Things that get worked by hand. You reach for it, it opens, then you get the screen: the world stops while a screen's up,
 * so anything that has to be seen moving moves before it or after it.
 */
public final class SmartObjects {
    private final Rpg g;
    private final City city;
    /** No reaching about: whatever it does, it does now (the older checks). */
    public boolean instant;
    /** The bed the player's in. */
    public transient Furniture lying;
    private double wakeAt = -1; private double sleepMinutes;

    record Pose(Actor.Use use, float u, float y, float v, float seconds, float doorAt) {}
    private record Job(Furniture f, double at, float x, float z, Runnable then, double began) {}
    private Job job;
    private Furniture worked;
    private final Map<Furniture, Double> shutting = new HashMap<>();
    private double doorAt = -1, syncAt = -1, splashAt;
    private final Map<Long, Container> larders = new HashMap<>();
    private long song; private Furniture playing; private float level = -1;
    private java.util.concurrent.CompletableFuture<float[]> track;

    public final Paying paying;
    public final Sitting sitting;
    public final Beds beds;
    public final Exchange exchange;
    public final dark.ai.Rubbish rubbish;
    public final Counters counters;
    public final Dancing dancing;
    public final dark.ai.Exits exits;
    public SmartObjects(Rpg g, City city) { this.g = g; this.city = city; paying = new Paying(g, city); sitting = new Sitting(g); beds = new Beds(g); exchange = new Exchange(g); rubbish = new dark.ai.Rubbish(g, city); counters = new Counters(g, city); dancing = new Dancing(g, city); exits = new dark.ai.Exits(g); shelves = new Shelves(g, city, this); }
    /** Taking things off a shop's shelf and paying for them. */
    public final Shelves shelves;

    // ------------------------------------------------------------------ hands
    static float wide(Furniture f) { return f.facing % 2 == 0 ? f.width() : f.depth(); }
    private static Pose pose(Furniture f) {
        if (f.interior == rpg.render.InteriorModel.TV) return new Pose(Actor.Use.PRESS, .3f, .72f, -.36f, .5f, -1);
        if (f.interior == rpg.render.InteriorModel.RANGE) return new Pose(Actor.Use.SINGLE, .2f, .8f, -.42f, .5f, -1);
        if (dark.ai.Rubbish.bin(f)) return new Pose(Actor.Use.LEAN, 0, Math.min(1.05f, f.h * .9f), 0, .5f, -1);
        if (washer(f)) return new Pose(Actor.Use.RUMMAGE, 0, .5f, -.44f, 1.6f, -1);
        String k = rpg.render.SmartModels.kind(f);
        switch (k) {
            case "wardrobe": return new Pose(Actor.Use.DOORS, 0, 1.2f, -.36f, .8f, .2f);
            case "locker": return wide(f) > 1.5f ? new Pose(Actor.Use.DOORS, 0, 1.05f, -.38f, .8f, .2f) : new Pose(Actor.Use.SINGLE, .3f, 1.05f, -.38f, .8f, .2f);
            case "fridge": return new Pose(Actor.Use.SINGLE, .3f, 1.1f, -.43f, .8f, .2f);
            case "safe": return new Pose(Actor.Use.DIAL, -.06f, .53f, -.4f, 1.9f, 1.25f);
            case "vending": return new Pose(Actor.Use.PRESS, .31f, 1.2f, -.38f, .7f, -1);
            case "jewels": return new Pose(Actor.Use.LEAN, 0, 1.08f, -.2f, .55f, -1);
            case "jukebox": return new Pose(Actor.Use.PRESS, 0, .76f, -.3f, .9f, -1);
            case "lamp": return new Pose(Actor.Use.PRESS, .11f, 1.24f, 0, .4f, -1);
            case "lockbox": return new Pose(Actor.Use.DOORS, 0, .68f, -.08f, .8f, .2f);
            case "footlocker": return new Pose(Actor.Use.DOORS, 0, .4f, -.1f, .9f, .25f);
            case "trunk": return new Pose(Actor.Use.DOORS, 0, .52f, -.14f, .9f, .25f);
            case "cabinet": return new Pose(Actor.Use.RUMMAGE, .02f, 1f, -.12f, .8f, .2f);
            case "dumbbells": return new Pose(Actor.Use.SHELF, 0, .88f, -.05f, TAKE, -1);
            default:
        }
        if ("ATM".equals(f.name)) return new Pose(Actor.Use.CARD, .16f, 1.02f, -.38f, .75f, -1);
        return switch (f.kind) {
            case ALARM_PANEL -> new Pose(Actor.Use.PRESS, 0, 1.4f, .42f, .6f, -1);
            case FOOTAGE_COMPUTER -> new Pose(Actor.Use.TYPE, 0, .84f, -.34f, .7f, -1);
            case SHELVES -> new Pose(Actor.Use.SHELF, 0, 1.15f, -.3f, TAKE, -1);
            default -> null;
        };
    }
    /** Chris: the hand's on it, and that's when it moves. The arm starts back at .45 and the thing used to leave the shelf at .75, so you watched a man rob the air. */
    static final float TAKE = .45f;
    /** Squaring up to it before the hand goes out. He used to snap round in one frame. */
    private float fromYaw, toYaw, fromX, fromZ, toX, toZ; private double turnAt, turnTill = -1; private Pose reachFor; private boolean exact;
    private void turn() {
        if (turnTill < 0) return; Actor me = g.player;
        if (job == null) { turnTill = -1; reachFor = null; return; }
        float k = (float) Math.clamp((g.time - turnAt) / Math.max(.01, turnTill - turnAt), 0, 1); k = k * k * (3 - 2 * k); me.yaw = Actor.wrap(fromYaw + Actor.wrap(toYaw - fromYaw) * k); if (toX != fromX || toZ != fromZ) { me.x = fromX + (toX - fromX) * k; me.z = fromZ + (toZ - fromZ) * k; }
        if (g.time < turnTill) return;
        Pose p = reachFor; turnTill = -1; reachFor = null; put(me, job.f, p, exact, p.seconds + (exact ? .5f : 1.4f));
        sound(p.use == Actor.Use.DIAL ? "lock" : p.use == Actor.Use.CARD ? "metal.light" : "cloth", job.f, .35f);
    }
    private void put(Actor a, Furniture f, Pose p, boolean exact, float seconds) {
        if (!exact) reach(a, f, p.use, p.u, p.y, p.v, seconds);
        else { float c = (float) Math.cos(f.yaw()), s = (float) Math.sin(f.yaw()); a.use(g.time, p.use, seconds, f.x + p.u * c + p.v * s, f.floor + p.y, f.z - p.u * s + p.v * c); }
        if (p.use == Actor.Use.SHELF) a.useIn = p.seconds - .03f;
    }
    /** One particular thing off it, at that spot in the furniture's own space. */
    void work(Furniture f, Pose at, Runnable then) { work(f, at, true, then); }
    void press(Actor a, Furniture f, Pose p, Runnable lands) { put(a, f, p, true, p.seconds + .5f); sound("cloth", f, .3f); then(a, p.seconds, true, lands); }
    /** Hands to the thing, the thing opens, then whatever it was for. */
    public void work(Furniture f, Runnable then) { work(f, pose(f), false, then); }
    private void work(Furniture f, Pose p, boolean exact, Runnable then) {
        if (instant || p == null || g.player.main() != null && !g.player.sheathed) { then.run(); return; }
        if (job != null) return;
        Actor me = g.player; float c = (float) Math.cos(f.yaw()), s = (float) Math.sin(f.yaw()), w = wide(f), along = (me.x - f.x) * c - (me.z - f.z) * s, u = exact || w <= 1.5f ? p.u : Math.clamp(along, -w / 2 + .3f, w / 2 - .3f);
        float v = !exact && (me.x - f.x) * s + (me.z - f.z) * c > 0 && (f.kind == Furniture.Kind.JEWEL_CASE || f.kind == Furniture.Kind.SHELVES) ? -p.v : p.v;
        // Chris, stand by the hinge and the door went right through his arm. So he steps over to the handle first, like you would
        fromX = toX = me.x; fromZ = toZ = me.z;
        if (!exact && p.use == Actor.Use.SINGLE && p.doorAt >= 0 && w <= 1.5f && along < .12f) { float nx = me.x + (.2f - along) * c, nz = me.z - (.2f - along) * s; if (g.vox.navigation.validPoint(nx, me.y, nz, q -> false)) { toX = nx; toZ = nz; } }
        fromYaw = me.yaw; toYaw = (float) Math.atan2(toX - (f.x + u * c + v * s), toZ - (f.z - u * s + v * c)); float off = Math.abs(Actor.wrap(toYaw - fromYaw));
        double wait = Math.max(off < .12f ? 0 : .12 + .15 * off, .55 * Math.hypot(toX - fromX, toZ - fromZ)); turnAt = g.time; turnTill = g.time + wait; reachFor = p; this.exact = exact;
        job = new Job(f, g.time + wait + p.seconds, toX, toZ, then, g.time);
        doorAt = p.doorAt < 0 ? -1 : g.time + wait + p.doorAt; turn();
    }
    /** Puts somebody's hands on it. A long case or shelf is worked wherever they happen to be stood. */
    public void reach(Actor a, Furniture f, Actor.Use use, float u, float y, float v, float seconds) {
        float c = (float) Math.cos(f.yaw()), s = (float) Math.sin(f.yaw()), w = wide(f);
        float dx = a.x - f.x, dz = a.z - f.z, along = dx * c - dz * s, out = dx * s + dz * c;
        if (w > 1.5f) u = Math.clamp(along, -w / 2 + .3f, w / 2 - .3f);
        if (out > 0 && (f.kind == Furniture.Kind.JEWEL_CASE || f.kind == Furniture.Kind.SHELVES)) v = -v;                       // from the staff's side
        a.use(g.time, use, seconds, f.x + u * c + v * s, f.floor + y, f.z - u * s + v * c);
        if (a == g.player) a.yaw = (float) Math.atan2(a.x - a.useX, a.z - a.useZ);
    }
    /** The same hands for everybody else. */
    public void hands(Actor a, Furniture f) {
        Pose p = pose(f);
        if (p == null) return;
        put(a, f, p, false, p.seconds + 1.4f);
        sound(p.use == Actor.Use.CARD ? "metal.light" : f.kind == Furniture.Kind.JUKEBOX || f.kind == Furniture.Kind.VENDING ? "coins" : "cloth", f, .3f);
    }
    /** Jim: nothing happens till the hand's got there. Stopped before that, it never happened. Anything you press goes through here. */
    public void press(Actor a, Furniture f, Runnable lands) { Pose p = pose(f); hands(a, f); if (p == null) lands.run(); else then(a, p.seconds, true, lands); }
    /** The next bit of something that takes more than one move. Hit, cuffed, dragged off or let go of: the rest never happens. */
    private record Step(Actor a, double at, double from, double use, boolean hands, float x, float z, Runnable run) {}
    private final List<Step> steps = new ArrayList<>();
    private void then(Actor a, double in, boolean hands, Runnable run) { steps.add(new Step(a, g.time + in, g.time, a.useAt, hands, a.x, a.z, run)); }
    private void steps() {
        for (Step s : List.copyOf(steps)) {
            Actor a = s.a;
            boolean off = !a.alive || a.ragdoll != 0 || a.restraint != 0 || a.cs.lastHurt > s.from || Math.hypot(a.x - s.x, a.z - s.z) > .6 || s.hands && (a.useAt != s.use || a.useTill < s.at || a.letGoAt > s.from);
            if (!off && g.time < s.at) continue;
            steps.remove(s); if (!off) s.run.run();
        }
    }
    /** Money in, it drops, bend down, take it. Nothing's sold till the button's been pressed, nothing's eaten till it's out of the tray. */
    public void vend(Actor a, Furniture f, java.util.function.BooleanSupplier sale, Runnable got) {
        Pose p = pose(f); if (p == null) { if (sale.getAsBoolean()) got.run(); return; }
        reach(a, f, p.use, p.u, p.y, p.v, 2.6f); sound("coins", f, .3f);
        then(a, 1.4, true, () -> {
            if (!sale.getAsBoolean()) { a.letGo(g.time); return; }
            if (g.sfx != null) g.sfx.play("metal.light", f.x, f.floor + .4f, f.z, .6f);
            then(a, .55, true, () -> { tray(a, f); then(a, .5, false, got); });
        });
    }
    /** Whatever fell, out of the flap at the bottom. */
    private void tray(Actor a, Furniture f) { a.letGo(g.time); f.reach(a, g.time, Actor.Reach.PICKUP, -.1f, .3f, -.36f); }
    private Furniture fallen;
    /** The player's bought something off it. He picks it up when he's done looking at the glass. */
    public void fell(Furniture f) { fallen = f; }
    /** The player's got his hands on it, or his arse in it. Everybody else waits their turn. */
    public boolean holds(Furniture f) { return job != null && job.f == f || worked == f || lying == f || sitting.on() == f && f.places() == 1; }
    /** Properly smashed. A chipped counter still sells you a sandwich. */
    public boolean wrecked(Furniture f) { var s = g.wreckage == null ? null : g.wreckage.states.get(f.id); return s != null && s.wrecked; }
    /** Still at it with nothing on the screen: the dumbbell, the tap. */
    private boolean handsBusy() { var p = g.player; return (p.use == Actor.Use.CURL || p.use == Actor.Use.WASH) && p.useTill > g.time; }
    private boolean dropped(Job j) { var p = g.player; return !p.alive || p.ragdoll != 0 || p.restraint != 0 || p.cs.busy() || p.cs.lastHurt > j.began || turnTill < 0 && Math.hypot(p.x - j.x, p.z - j.z) > .45 || !j.f.exists() || wrecked(j.f); }
    private void sound(String s, Furniture f, float gain) { if (g.sfx != null) g.sfx.play(s, f.x, f.floor + 1, f.z, gain); }
    private boolean screenUp() { return g.ui != null && (g.ui.screen != null || g.ui.container != null && g.ui.win == rpg.ui.Hud.Win.CONTAINER || g.ui.dialog != null); }

    public void update(float dt) {
        Actor me = g.player;
        for (Actor a : g.actors()) if (a.use != null && a.using(g.time) > 0 && (Math.hypot(a.vx, a.vz) > .8 || a.ragdoll != 0 || !a.alive || a.restraint != 0 || a.cs.lastHurt > a.useAt)) a.letGo(g.time);
        steps(); turn(); exchange.update(dt);
        if (job != null) {
            if (dropped(job)) { me.letGo(g.time); job.f.open(g.time, false); job = null; doorAt = -1; }
            else if (doorAt >= 0 && g.time >= doorAt) { job.f.open(g.time, true); doorAt = -1; sound(job.f.kind == Furniture.Kind.WARDROBE ? "creak" : "door", job.f, .4f); }
            else if (g.time >= job.at) {
                Job j = job; job = null; worked = j.f;
                j.then.run();
                if (screenUp()) me.useTill = Double.MAX_VALUE; else if (!handsBusy()) finish();
            }
        } else if (worked != null && !screenUp() && !handsBusy()) finish();
        shutting.entrySet().removeIf(e -> { if (g.time < e.getValue()) return false; e.getKey().open(g.time, false); sound("door", e.getKey(), .3f); return true; });
        if (me.use == Actor.Use.WASH && !cooking.containsValue(me) && me.using(g.time) > .5f && g.time > splashAt) { splashAt = g.time + .55; if (g.sfx != null) g.sfx.play("step.water", me.useX, me.useY, me.useZ, .3f); }
        paying.update(screenUp());
        bedtime();
        counters.update(); dancing.update(); shelves.update();
        if (g.time >= syncAt) { syncAt = g.time + .5; sync(); house(); }
        music();
    }
    /** Put the screen away: hands back, doors to. */
    private void finish() {
        if (g.player.useTill > g.time + 5) g.player.useTill = g.time + .45;
        if (worked != null && worked == fallen && g.player.alive && g.player.ragdoll == 0 && g.player.restraint == 0) tray(g.player, worked);
        fallen = null;
        if (worked != null && worked.ajar()) shutting.put(worked, g.time + .35);
        worked = null;
    }

    // ------------------------------------------------------------------ what everything's showing
    private void sync() {
        for (var b : city.security.buildings.values()) {
            if (b.panel != null && whole(b.panel)) b.panel.show(b.alert(g.time) ? 2 : b.alarmOn ? 0 : 1);
            if (b.recorder != null && whole(b.recorder)) b.recorder.show(b.cctvOn ? 0 : 1);
            for (var c : b.cameras) if (whole(c.f)) c.f.show(b.cctvOn ? 0 : 1);
        }
        // Chris: whichever shop the case is stood in. It said "jeweler" in here, and there's a whole other map coming
        Map<String, List<Furniture>> cases = new TreeMap<>(); for (var e : CityFixtures.FURNITURE.entrySet()) if (e.getValue().kind == Furniture.Kind.JEWEL_CASE) cases.computeIfAbsent(shopOf(e.getValue()), k -> new ArrayList<>()).add(e.getValue());
        for (var shop : cases.entrySet()) {
            Stores.Store jewels = city.stores.get(shop.getKey()); if (jewels == null) continue;
            List<int[]> out = new ArrayList<>(); StringBuilder key = new StringBuilder("jewels:");
            for (var l : jewels.lines.values()) if (l.def() != null) for (int i = 0; i < l.qty; i++) out.add(new int[]{l.sku.endsWith("_ring") ? 0 : l.sku.endsWith("_necklace") ? 1 : 2, stone(l.sku)});
            int from = 0; shop.getValue().sort(Comparator.comparing(f -> f.name));
            for (Furniture f : shop.getValue()) {
                int n = Math.min(out.size() - from, Math.max(4, Math.round(wide(f) * 4)) * 2);
                int[][] mine = out.subList(from, from + Math.max(0, n)).toArray(new int[0][]);
                from += Math.max(0, n);
                f.display = mine; f.displayKey = key + f.name + Arrays.deepToString(mine);
            }
        }
    }
    /** The place it's stood in, which is what the shop's called too. */
    static String shopOf(Furniture f) { for (var e : CityFixtures.FURNITURE.entrySet()) if (e.getValue() == f) return e.getKey().substring(0, e.getKey().indexOf('/')); return ""; }
    private boolean whole(Furniture f) { return g.wreckage == null || !g.wreckage.states.containsKey(f.id); }
    private static int stone(String sku) { return sku.startsWith("ruby") ? 0xE02040 : sku.startsWith("sapphire") ? 0x2858E0 : sku.startsWith("emerald") ? 0x20B060 : sku.startsWith("diamond") ? 0xE8F4FF : 0; }

    // ------------------------------------------------------------------ what each one does
    /** What they'd want from a cash machine: dollars out, under nought is dollars in, nought and they walk past. */
    public static long banking(City city, rpg.ai.Npc n) { Long w = Cashpoint.wants(city, n); return w == null ? 0 : w; }
    public void bank(rpg.ai.Npc n, Furniture f) { new Cashpoint(g, city, f).begin(null, n); }
    public static String safe(String unit) { return "safe:" + unit; }
    private interface Act { void run(Actor a, Furniture f); }
    /** One thing you can do with it, and for residents nothing here gets in the way. */
    private final class Use implements Furniture.Service {
        final java.util.function.Function<Furniture, String> label; final java.util.function.Supplier<String> refusal; final Act act;
        Use(java.util.function.Function<Furniture, String> label, java.util.function.Supplier<String> refusal, Act act) { this.label = label; this.refusal = refusal; this.act = act; }
        @Override public boolean alone(Furniture f, String action) { return action.equals("smart"); }
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            if (a != g.player || !whole(f)) return List.of();
            String why = refusal == null ? null : refusal.get(); if (why != null && why.isEmpty()) return List.of();
            return List.of(Option.when(why == null, "smart", label.apply(f), 12, why, g.cfg.interactRange + .3f));
        }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            if (!action.equals("smart")) return null;
            String why = refusal == null ? null : refusal.get();
            if (why != null) return Result.no(why.isEmpty() ? null : why);
            if (!whole(f)) return Result.no("Broken");
            work(f, () -> { String no = refusal == null ? null : refusal.get(); if (no != null) city.notices.refuse(no); else act.run(a, f); });
            return Result.ok();
        }
    }
    private Use act(String label, java.util.function.Supplier<String> refusal, Act act) { return new Use(f -> label, refusal, act); }

    public void bind() {
        counters.bind(); shelves.bind();
        for (Furniture f : g.objects.furniture) if (dark.ai.Rubbish.bin(f)) f.service = new Bin();
        for (var e : CityFixtures.FURNITURE.entrySet()) {
            Furniture f = e.getValue(); String place = e.getKey().substring(0, e.getKey().indexOf('/'));
            var unit = city.leases.units.get(place);
            java.util.function.Supplier<String> home = unit == null ? null : () -> unit.access(city.me) ? null : "This isn't your home.";
            if (dark.world.Homes.ours(f.id)) home = () -> dark.world.Homes.lives(place, city.me) ? null : "This isn't your home.";
            var keep = home;
            switch (f.kind) {
                case VENDING -> { String id = "vend_" + place; if (city.stores.get(id) != null) f.service = act("Buy", null, (a, x) -> show(new dark.ui.VendingScreen(g, id, x))); }
                case JUKEBOX -> f.service = new Juke(new Use(x -> x.state == 1 ? "Stop" : "Play", null, (a, x) -> { x.show(1 - x.state); sound("coins", x, .4f); }));
                case FLOOR_LAMP -> f.service = new Use(x -> x.state == 1 ? "Off" : "On", keep, (a, x) -> { x.show(1 - x.state); if (g.sfx != null) g.sfx.play("metal.light", x.x, x.floor + 1.2f, x.z, .25f); });
                case DUMBBELLS -> f.service = act("Lift", keep, this::lift);
                case SAFE -> { if (unit != null) f.service = act("Open", keep, (a, x) -> show(new dark.ui.SafeScreen(g, unit, larder(x, unit.name + " safe", false)))); }
                case JEWEL_CASE -> f.service = new Case();
                default -> {
                    if (dark.world.Homes.ours(f.id) && f.name.equals("Dresser")) f.service = act("Open", keep, (a, x) -> { if (g.ui != null) g.ui.openContainer(larder(x, "Dresser", false)); });
                    else if (f.interior == rpg.render.InteriorModel.RANGE) f.service = new Use(x -> "Cook", () -> { String no = keep == null ? null : keep.get(); return no != null ? no : f.state == 1 && cooking.containsKey(f) ? "" : raw(g.player) == null ? "Nothing to cook" : null; }, (a, x) -> cook(a, x, null));
                    else if (f.interior == rpg.render.InteriorModel.FRIDGE) f.service = act("Open", keep, (a, x) -> { if (g.ui != null) g.ui.openContainer(larder(x, "Fridge", true)); });
                    else if (f.interior == rpg.render.InteriorModel.SINK) f.service = act("Wash", keep, (a, x) -> { reach(a, x, Actor.Use.WASH, 0, .98f, -.06f, 3.2f); });
                    else if (f.interior == rpg.render.InteriorModel.TV) f.service = new Use(x -> x.state == 1 ? "Off" : "On", keep, (a, x) -> telly(x, x.state != 1));
                    else if (washer(f)) f.service = new Use(x -> x.state == 2 ? "Collect" : "Wash", () -> { String no = keep == null ? null : keep.get(); return no != null ? no : f.state == 1 ? "Running" : null; }, this::wash);
                }
            }
        }
    }
    // ------------------------------------------------------------------ the telly and the washing
    /** How near you have to sit to be watching it (m), and how long it plays to an empty room (s). */
    private static final float WATCH = 7;   // the settee in the flats is 6.1 from the set, and that's where they put it
    private static final double EMPTY = 30;
    private final Map<Furniture, Double> alone = new HashMap<>();
    public void telly(Furniture f, boolean on) { f.show(on ? 1 : 0); alone.remove(f); sound("metal.light", f, .2f); }
    /** What's on from where they are sat. Null: nothing. */
    public Furniture watching(Actor a) {
        for (var o : g.objects.near(a.x, a.z, WATCH))
            if (o instanceof Furniture f && f.interior == rpg.render.InteriorModel.TV && f.state == 1 && whole(f) && Math.abs(f.floor - a.y) < 1 && Math.hypot(f.x - a.x, f.z - a.z) < WATCH && g.vox.sight(a.x, a.y + 1, a.z, f.x + f.front()[0] * .6f, f.floor + 1, f.z + f.front()[1] * .6f)) return f;
        return null;
    }
    /** Somewhere to sit that you can see it from, for this one. */
    public Furniture seatFor(rpg.ai.Npc n, Furniture tv) { return g.ai.brain().seatNear(n, tv.x + tv.front()[0], tv.floor, tv.z + tv.front()[1], WATCH - 1, false); }

    private static boolean washer(Furniture f) { return f.interior == rpg.render.InteriorModel.WASHER; }
    /** Whose washing it is, and when it's done (game minutes). */
    private record Load(long owner, double until) {}
    private final Map<Long, Load> loads = new HashMap<>();
    private static final double CYCLE = 40;
    public boolean theirs(Furniture f, Actor a) { Load l = loads.get(f.id); return l != null && l.owner == a.id; }
    /** In it goes, or out it comes. The clothes on anybody's back are nothing to do with it. */
    public void wash(Actor a, Furniture f) {
        if (f.state == 1) return;
        if (f.state == 2) { loads.remove(f.id); f.show(0); sound("cloth", f, .4f); g.state.commit("LaundryDone", a.id, f.id, f.jurisdiction(), 0, "took the washing out"); return; }
        loads.put(f.id, new Load(a.id, g.state.minutes + CYCLE)); f.show(1); sound("door", f, .3f);
        g.state.commit("LaundryStarted", a.id, f.id, f.jurisdiction(), 0, "put a wash on");
    }
    /** Nobody leaves the picture on for the furniture, and the drum stops when it's done. */
    private void house() {
        rubbish.update();
        cooking.entrySet().removeIf(e -> { if (e.getValue().using(g.time) > 0 && e.getValue().alive) return false; e.getKey().show(0); return true; });
        reseat();
        for (var e : CityFixtures.FURNITURE.values()) {
            if (e.interior == rpg.render.InteriorModel.TV && e.state == 1) {
                boolean seen = !whole(e) || Math.hypot(g.player.x - e.x, g.player.z - e.z) < WATCH + 2;
                if (!whole(e)) { e.show(0); continue; }
                for (var n : g.npcs) if (!seen && n.alive && n.loaded && !n.asleep() && Math.abs(n.y - e.floor) < 1 && Math.hypot(n.x - e.x, n.z - e.z) < WATCH) seen = true;
                if (seen) alone.remove(e); else if (g.time - alone.computeIfAbsent(e, k -> g.time) > EMPTY) telly(e, false);
            } else if (washer(e) && e.state == 1) {
                Load l = loads.get(e.id);
                if (!whole(e) || l == null) { loads.remove(e.id); e.show(0); }
                else if (g.state.minutes >= l.until) { e.show(2); sound("metal.light", e, .4f); }
                else if (Math.hypot(g.player.x - e.x, g.player.z - e.z) < 9) sound("cloth", e, .12f);
            }
        }
    }
    // ------------------------------------------------------------------ the stove and the bin
    /** How long it's in the pan (s). */
    private static final float FRY = 6;
    /** The first thing on him that needs cooking and turns into something. */
    private static rpg.item.ItemDef raw(Actor a) { for (ItemStack s : a.inv.stacks()) if (done(s.def) != null) return s.def; return null; }
    private static rpg.item.ItemDef done(rpg.item.ItemDef d) {
        if (d == rpg.item.Items.RAW_DUCK) return rpg.item.Items.ROAST_DUCK;
        if (!d.id.startsWith("raw_")) return null;
        var c = rpg.item.Items.find(d.id.substring(4)); return c != null ? c : rpg.item.Items.find("cooked_" + d.id.substring(4));
    }
    private final Map<Furniture, Actor> cooking = new HashMap<>();
    /** Somebody else's pan is on it. */
    public boolean cookingAt(Furniture f, Actor not) { Actor a = cooking.get(f); return a != null && a != not; }
    /** Ring on, stand over it, off again. Pulled away halfway: nothing's cooked and nothing's lost. A resident's dinner comes out of the cupboard, so for them it's what happens after. */
    public boolean cook(Actor a, Furniture f, Runnable after) {
        if (cookingAt(f, a) || !whole(f)) return false;
        cooking.put(f, a); f.show(1); sound("metal.light", f, .35f);
        reach(a, f, Actor.Use.WASH, 0, .98f, -.12f, FRY + .3f);
        then(a, FRY, true, () -> {
            cooking.remove(f); f.show(0);
            if (after != null) { after.run(); return; }
            var in = raw(a); if (in == null) return;
            ItemStack out = new ItemStack(done(in), 1);
            a.takeItems(in, 1); g.state.burn(in, 1); g.state.mint(out.def, 1);
            if (a.canStore(out)) a.store(out); else g.objects.dropFrom(a, out, 0);
            g.state.commit("Cooked", a.id, f.id, f.jurisdiction(), 0, in.name + " into " + out.def.name);
        });
        return true;
    }
    /** The one at home. Somebody else with his head in it: not now. */
    public Furniture fridge(rpg.ai.Npc n) {
        for (var o : g.objects.near(n.x, n.z, 14)) if (o instanceof Furniture f && f.interior == rpg.render.InteriorModel.FRIDGE && whole(f) && Math.abs(f.floor - n.y) < 1) {
            var p = dark.world.DevCity.placeAt(f.x, f.z); if (p != null && p.inside(n.homeX, n.homeZ)) return f;
        }
        return null;
    }
    public boolean busy(Furniture f, Actor not) {
        for (var q : g.npcs) if (q != not && q.loaded && q.using(g.time) > 0 && Math.hypot(q.useX - f.x, q.useZ - f.z) < .7) return true;
        return not != g.player && holds(f);
    }
    /** The one in their own kitchen. */
    public Furniture stove(rpg.ai.Npc n) {
        Furniture best = null; double d = 12;
        for (var o : g.objects.near(n.x, n.z, 12)) if (o instanceof Furniture f && f.interior == rpg.render.InteriorModel.RANGE && whole(f) && Math.abs(f.floor - n.y) < 1 && !cookingAt(f, n) && !holds(f)) {
            var p = dark.world.DevCity.placeAt(f.x, f.z); if (p == null || !p.inside(n.homeX, n.homeZ)) continue;
            double q = Math.hypot(f.x - n.x, f.z - n.z); if (q < d) { d = q; best = f; }
        }
        return best;
    }
    public java.util.Collection<Container> insides() { return larders.values(); }
    public boolean hasLarder(Furniture f) { return larders.containsKey(f.id); }
    /** Over the rim, let go, then whatever that means. */
    public void throwIn(Actor a, Furniture f, Runnable gone) {
        Pose p = pose(f); reach(a, f, p.use, p.u, p.y, p.v, 1.3f); sound("cloth", f, .3f);
        then(a, .7, true, () -> { gone.run(); sound("metal.light", f, .35f); });
    }
    /** In it goes, or have a look what somebody else threw away. */
    private final class Bin implements Furniture.Service {
        private ItemStack held(Actor a) { ItemStack s = a.eq.get(rpg.item.ItemDef.Slot.MAIN); return s == null || s.def.natural ? null : s; }
        @Override public boolean alone(Furniture f, String action) { return true; }
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            if (a != g.player || !whole(f)) return List.of();
            var o = new ArrayList<Option>(); if (held(a) != null) o.add(Option.on("bin", "Trash", 12, g.cfg.interactRange + .3f));
            o.add(Option.on("rummage", "Search", 5, g.cfg.interactRange + .3f)); return o;
        }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            if (!action.equals("bin") && !action.equals("rummage")) return null;
            if (!whole(f)) return Result.no("Broken");
            if (action.equals("rummage")) { work(f, () -> { if (g.ui != null) g.ui.openContainer(rubbish.inside(f)); }); return Result.ok(); }
            ItemStack s = held(a); if (s == null) return Result.no("Empty hands");
            if (!rubbish.inside(f).contents.copy().add(s)) return Result.no("Full");
            throwIn(a, f, () -> { if (held(a) != s) return; if (dark.item.CityItems.firearm(s.def)) city.firearms.interruptReload(g.player); a.eq.set(rpg.item.ItemDef.Slot.MAIN, null); String no = rubbish.toss(a, f, s); if (no != null) { a.eq.set(rpg.item.ItemDef.Slot.MAIN, s); city.notices.refuse(no); } });
            return Result.ok();
        }
    }
    private void show(rpg.ui.Screen s) { if (g.ui != null) g.ui.openScreen(s); }
    /** Half a dozen with one arm, then it goes back on the rack. */
    public void lift(Actor a, Furniture f) {
        curl(a);
        then(a, 11, true, () -> { hands(a, f); sound("metal.light", f, .35f); });
    }
    /** Off the rack first, then this. */
    public void pump(Actor a, Furniture f) { hands(a, f); then(a, .9, true, () -> lift(a, f)); }
    private void curl(Actor a) { a.use(g.time, Actor.Use.CURL, 11.2f, a.x - (float) Math.sin(a.yaw) * .4f, a.y + 1, a.z - (float) Math.cos(a.yaw) * .4f); a.stamina = Math.max(0, a.stamina - a.maxStamina() * .3f); }

    /** Buttons, and what you do about it once it's on. */
    private final class Juke implements Furniture.Service {
        final Use keys; Juke(Use keys) { this.keys = keys; }
        @Override public boolean alone(Furniture f, String action) { return keys.alone(f, action); }
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            var o = new ArrayList<>(keys.options(g, a, f)); if (a == g.player && dancing.playing(f)) o.add(Option.on("dance", "Dance", 11, g.cfg.interactRange + 2)); return o;
        }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            if (!action.equals("dance")) return keys.perform(g, a, f, action, req);
            String no = dancing.start(f); return no == null ? Result.ok() : Result.no(no);
        }
    }
    /** Two ways at a jewelry case: ask, or don't. */
    private final class Case implements Furniture.Service {
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            if (a != g.player) return List.of();
            if (whole(f)) { String why = closed(f); return List.of(Option.when(why == null, "smart", "Shop", 12, why, g.cfg.interactRange + .3f)); }
            return f.display != null && f.display.length > 0 ? List.of(Option.on("grab", "Steal", 14, g.cfg.interactRange)) : List.of();
        }
        private Stores.Store shop(Furniture f) { return city.stores.get(shopOf(f)); }
        private String closed(Furniture f) { return shop(f) != null && city.staffed(shop(f)) ? null : "Nobody serving"; }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            if (action.equals("smart")) {
                if (!whole(f)) return Result.no("Smashed");
                String why = closed(f); if (why != null) return Result.no(why);
                work(f, () -> { String no = closed(f); if (no != null) city.notices.refuse(no); else show(new dark.ui.JewelryScreen(g)); });
                return Result.ok();
            }
            if (!action.equals("grab")) return null;
            if (whole(f)) return Result.no("Glass in the way");
            Stores.Store s = shop(f); if (s == null) return Result.no("Empty");
            var left = s.lines.values().stream().filter(l -> l.qty > 0 && l.def() != null).max(Comparator.comparingLong(l -> l.price)).orElse(null);
            if (left == null) return Result.no("Empty");
            ItemStack item = new ItemStack(left.def(), 1, s.clerk, true, 0);
            if (!a.canStore(item)) return Result.no("No room");
            left.qty--; g.state.mint(left.def(), 1); a.store(item); syncAt = -1;
            f.reach(a, g.time, Actor.Reach.PICKUP, Math.clamp((a.x - f.x) * (float) Math.cos(f.yaw()) - (a.z - f.z) * (float) Math.sin(f.yaw()), -wide(f) / 2 + .2f, wide(f) / 2 - .2f), .85f, -.1f);
            int seen = g.law.crime(a, "THEFT", s.clerk, (int) left.price, f, req);
            g.state.commit("JewelryTaken", a.id, f.id, f.jurisdiction(), 0, left.name() + (seen > 0 ? " (seen)" : " (unseen)"));
            sound("coins", f, .4f);
            return Result.ok();
        }
    }

    // ------------------------------------------------------------------ fridges and safes
    private static final class Larder extends Container {
        Larder(long id, String name, Furniture f, boolean food) {
            super(id, name, "vault", f.x, f.floor + .5f, f.z, 0, new Inventory(6, food ? 5 : 3));
            if (food) contents.only = s -> CityItems.NUTRITION.containsKey(s.def.id) || CityItems.drink(s.def) || s.def.heal > 0 || done(s.def) != null;   // you could cook a trout and not put it in the fridge
        }
    }
    public Container larder(Furniture f, String name, boolean food) { return larders.computeIfAbsent(f.id, k -> new Larder(k + 1_000_000_000L, name, f, food)); }
    /** Cash in (or out, under zero). Null when it's done. */
    public String bank(dark.property.Leases.Unit u, long amount) {
        String id = safe(u.id), pocket = Money.pocket(city.me);
        if (city.ledger.get(id) == null) city.ledger.open(id, u.name + " safe", city.me);
        if (amount == 0) return "Enter an amount.";
        if (amount > 0 && city.money.pocketOf(city.me) < amount) return "You only have $" + city.money.pocketOf(city.me) + ".";
        if (amount < 0 && city.ledger.balance(id) < -amount) return "There's only $" + city.ledger.balance(id) + " in it.";
        if (amount < 0 && city.money.pocketOf(city.me) - amount > city.money.pocketMax) return "You can only carry $" + String.format("%,d", city.money.pocketMax) + ".";
        return city.ledger.transfer(amount > 0 ? pocket : id, amount > 0 ? id : pocket, Math.abs(amount), amount > 0 ? "into the safe" : "out of the safe", city.ledger.newEvent()) ? null : city.ledger.lastRefusal;
    }

    // ------------------------------------------------------------------ bed
    /** Lights out: they get in, the room's there a moment, then it's later. */
    public void sleep(Furniture bed, double minutes) {
        sleepMinutes = minutes;
        lying = bed; wakeAt = -1;
    }
    /** Getting in, or out again. Touch the stick before he's under and he changes his mind. */
    boolean abed(boolean leave, float dt) {
        if (lying != null && !waking && (leave || wrecked(lying) || g.player.cs.lastHurt > g.time - .2)) { lying = null; wakeAt = -1; }
        return beds.player(lying, dt);
    }
    private boolean waking;
    private void bedtime() {
        if (lying == null || waking) return;
        if (wakeAt < 0) { if (Beds.flat(g.player) && g.player.abed == lying) wakeAt = g.time + .9; return; }
        if (g.time < wakeAt) return;
        wakeAt = -1; waking = true;
        Furniture bed = lying;
        Runnable up = () -> {
            var a = g.player; float was = a.hp;
            g.state.commit(g.state.newRequestId(), "Slept", a.id, bed.id, bed.jurisdiction(), 0, String.format("%.0f minutes in %s", sleepMinutes, bed.label()));
            g.advanceTime(sleepMinutes, "sleeping");
            g.restoreWorld("slept");
            float part = (float) Math.min(1, sleepMinutes / 420);
            a.hp = Math.min(a.maxHp(), was + Math.round((a.maxHp() - was) * part)); a.stamina = a.maxStamina();
            lying = null; waking = false;
            city.say("You wake at " + g.state.clockText() + ".");
        };
        if (g.ui != null) g.ui.fadeThen(up); else up.run();
    }

    // ------------------------------------------------------------------ music
    /** One record, one voice: whichever jukebox that's on is nearest. It fades with the walk to the door. */
    private void music() {
        Furniture near = null; double best = 26;
        for (Furniture f : g.objects.furniture) if (f.kind == Furniture.Kind.JUKEBOX && f.state == 1 && whole(f)) { double d = Math.hypot(f.x - g.player.x, f.z - g.player.z); if (d < best) { best = d; near = f; } }
        if (near == null) { if (song != 0) { rpg.audio.Sfx.stopMusic(g.game, song, .6f); song = 0; playing = null; level = -1; } return; }
        if (g.sfx == null || g.game == null) return;
        if (track == null) track = rpg.audio.Sfx.prepareMusic("music/paradise_loading.ogg");
        if (song == 0) { if (!track.isDone()) return; song = rpg.audio.Sfx.music(g.game, track.getNow(null), .01f, .4f); if (song == 0) return; }
        playing = near;
        var in = dark.world.DevCity.placeAt(near.x, near.z);
        float want = (float) Math.pow(Math.clamp(1 - best / 26, 0, 1), 1.7) * .34f * (in != null && !in.inside(g.player.x, g.player.z) ? .3f : 1);
        if (Math.abs(want - level) > .006f) { level = want; g.sfx.loopLevel(song, want); }
    }

    // ------------------------------------------------------------------ saves
    /** Who was sat where, near enough for the player to have seen it: they're put back, not sent for a walk first. */
    private static final double SEEN = 40;
    private record Sat(long who, long seat, int place, double eating) {}
    private final List<Sat> seats = new ArrayList<>(); private double seatsTill;
    private void reseat() {
        if (seats.isEmpty()) return;
        if (g.time > seatsTill) { seats.clear(); return; }
        seats.removeIf(s -> {
            if (!(g.objects.get(s.seat) instanceof Furniture f)) return true;
            // him as well, once the rest of the save's done putting him places
            if (s.who == g.player.id) { if (g.player.body == 0) return false; sitting.back(f, s.place); return true; }
            if (!(g.actor(s.who) instanceof rpg.ai.Npc n) || !n.alive || n.routine == null) return true;
            if (!n.loaded || n.body == 0) return false;
            if (n.duty == null && n.restraint == 0 && !g.law.inCustody(n) && g.ai.brain().seating.put(n, f, s.place)) { n.routine.beatSeat = f.id; n.routine.beatX = Float.NaN; n.routine.eatingUntil = g.time + Math.max(6, s.eating); n.goal = rpg.ai.Brain.Goal.CITY; }
            return true;
        });
    }
    public Map<String, Object> save() {
        Map<String, Object> m = new HashMap<>(), l = new HashMap<>();
        for (var e : larders.entrySet()) if (!e.getValue().contents.stacks().isEmpty()) l.put(Long.toString(e.getKey()), e.getValue().save());
        if (!l.isEmpty()) m.put("inside", l);
        m.put("rubbish", rubbish.save());
        List<Object> down = new ArrayList<>();
        for (var n : g.npcs) if (n.alive && n.seated && n.seatDown && n.distTo(g.player) < SEEN && g.objects.get(n.seatFurniture) instanceof Furniture f) down.add(List.of(Long.toString(n.id), Long.toString(f.id), f.spot(g, n.id), n.routine == null ? 0d : Math.max(0, n.routine.eatingUntil - g.time)));
        if (sitting.settled()) down.add(List.of(Long.toString(g.player.id), Long.toString(sitting.on().id), sitting.on().spot(g, g.player.id), 0d));
        if (!down.isEmpty()) m.put("seats", down);
        Map<String, Object> w = new HashMap<>(); for (var e : loads.entrySet()) w.put(Long.toString(e.getKey()), List.of(Long.toString(e.getValue().owner), e.getValue().until));
        if (!w.isEmpty()) m.put("washing", w);
        List<Object> lit = new ArrayList<>(); for (Furniture f : g.objects.furniture) if (f.interior == rpg.render.InteriorModel.TV && f.state == 1) lit.add(Long.toString(f.id));
        if (!lit.isEmpty()) m.put("tellies", lit);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        sitting.let();
        for (Furniture f : shutting.keySet()) f.open(g.time, false);
        if (worked != null) worked.open(g.time, false);
        if (job != null) job.f.open(g.time, false);
        lying = null; waking = false; wakeAt = -1; for (Actor who : g.actors()) { beds.off(who); who.bedSeen = -99; }
        shelves.load();
        // whoever had a hand on something, that was in the other life
        g.player.use = null; g.player.useTill = -99; for (var n : g.npcs) { n.use = null; n.useTill = -99; }
        shutting.clear(); steps.clear(); fallen = null; doorAt = -1; larders.clear(); job = null; worked = null; lying = null; wakeAt = -1;
        for (Furniture f : CityFixtures.FURNITURE.values()) if ((washer(f) || f.interior == rpg.render.InteriorModel.TV) && f.state != 0) f.show(0);
        loads.clear(); alone.clear(); cooking.clear(); exchange.clear(); counters.clear(); dancing.clear(); seats.clear(); seatsTill = g.time + 5;
        for (Furniture f : g.objects.furniture) { if (f.seat()) f.vacate(); if (f.interior == rpg.render.InteriorModel.RANGE) f.show(0); }
        rubbish.load((Map<String, Object>) m.getOrDefault("rubbish", Map.of()));
        for (Object o : (List<Object>) m.getOrDefault("tellies", List.of())) if (g.objects.get(Long.parseLong(o.toString())) instanceof Furniture f && f.interior == rpg.render.InteriorModel.TV) f.show(1);
        for (Object o : (List<Object>) m.getOrDefault("seats", List.of())) if (o instanceof List<?> v && v.size() == 4) {
            Sat s = new Sat(Long.parseLong(v.get(0).toString()), Long.parseLong(v.get(1).toString()), ((Number) v.get(2)).intValue(), ((Number) v.get(3)).doubleValue());
            seats.add(s);
        }
        for (var e : ((Map<String, Object>) m.getOrDefault("washing", Map.of())).entrySet())
            if (e.getValue() instanceof List<?> v && v.size() == 2 && g.objects.get(Long.parseLong(e.getKey())) instanceof Furniture f) { loads.put(f.id, new Load(Long.parseLong(v.get(0).toString()), ((Number) v.get(1)).doubleValue())); f.show(1); }
        for (var e : ((Map<String, Object>) m.getOrDefault("inside", Map.of())).entrySet())
            if (g.objects.get(Long.parseLong(e.getKey())) instanceof Furniture f) larder(f, f.kind == Furniture.Kind.SAFE ? "Safe" : dark.ai.Rubbish.bin(f) ? "Trash" : f.interior == null ? "Dresser" : "Fridge", f.interior == rpg.render.InteriorModel.FRIDGE).load(g, (Map<String, Object>) e.getValue());
    }
}
