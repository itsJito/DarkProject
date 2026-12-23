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

    private record Pose(Actor.Use use, float u, float y, float v, float seconds, float doorAt) {}
    private record Job(Furniture f, double at, float x, float z, Runnable then, double began) {}
    private Job job;
    private Furniture worked;
    private final Map<Furniture, Double> shutting = new HashMap<>();
    private double doorAt = -1, syncAt = -1, splashAt;
    private final Map<Long, Container> larders = new HashMap<>();
    private long song; private Furniture playing; private float level = -1;
    private java.util.concurrent.CompletableFuture<float[]> track;

    public final Paying paying;
    public SmartObjects(Rpg g, City city) { this.g = g; this.city = city; paying = new Paying(g, city); }

    // ------------------------------------------------------------------ hands
    private static float wide(Furniture f) { return f.facing % 2 == 0 ? f.width() : f.depth(); }
    private static Pose pose(Furniture f) {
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
            case "dumbbells": return new Pose(Actor.Use.SHELF, 0, .88f, -.05f, .7f, -1);
            default:
        }
        if ("ATM".equals(f.name)) return new Pose(Actor.Use.CARD, .16f, 1.02f, -.38f, .75f, -1);
        return switch (f.kind) {
            case ALARM_PANEL -> new Pose(Actor.Use.PRESS, 0, 1.4f, .42f, .6f, -1);
            case FOOTAGE_COMPUTER -> new Pose(Actor.Use.TYPE, 0, .84f, -.34f, .7f, -1);
            case SHELVES -> new Pose(Actor.Use.SHELF, 0, 1.15f, -.3f, .75f, -1);
            default -> null;
        };
    }
    /** Hands to the thing, the thing opens, then whatever it was for. */
    public void work(Furniture f, Runnable then) {
        Pose p = pose(f);
        if (instant || p == null || g.player.main() != null && !g.player.sheathed) { then.run(); return; }
        if (job != null) return;
        reach(g.player, f, p.use, p.u, p.y, p.v, p.seconds + 1.4f);
        job = new Job(f, g.time + p.seconds, g.player.x, g.player.z, then, g.time);
        doorAt = p.doorAt < 0 ? -1 : g.time + p.doorAt;
        sound(p.use == Actor.Use.DIAL ? "lock" : p.use == Actor.Use.CARD ? "metal.light" : "cloth", f, .35f);
    }
    /** Puts somebody's hands on it. A long case or shelf is worked wherever they happen to be stood. */
    public void reach(Actor a, Furniture f, Actor.Use use, float u, float y, float v, float seconds) {
        float c = (float) Math.cos(f.yaw()), s = (float) Math.sin(f.yaw()), w = wide(f);
        float dx = a.x - f.x, dz = a.z - f.z, along = dx * c - dz * s, out = dx * s + dz * c;
        if (w > 1.5f) u = Math.clamp(along, -w / 2 + .3f, w / 2 - .3f);
        if (out > 0 && f.kind == Furniture.Kind.JEWEL_CASE) v = -v;                       // from the staff's side
        a.use(g.time, use, seconds, f.x + u * c + v * s, f.floor + y, f.z - u * s + v * c);
        if (a == g.player) a.yaw = (float) Math.atan2(a.x - a.useX, a.z - a.useZ);
    }
    /** The same hands for everybody else. */
    public void hands(Actor a, Furniture f) {
        Pose p = pose(f);
        if (p == null) return;
        reach(a, f, p.use, p.u, p.y, p.v, p.seconds + 1.4f);
        sound(p.use == Actor.Use.CARD ? "metal.light" : f.kind == Furniture.Kind.JUKEBOX || f.kind == Furniture.Kind.VENDING ? "coins" : "cloth", f, .3f);
    }
    /** The next bit of something that takes more than one move. Hit, cuffed, dragged off or let go of: the rest never happens. */
    private record Step(Actor a, double at, double from, double use, boolean hands, float x, float z, Runnable run) {}
    private final List<Step> steps = new ArrayList<>();
    private void then(Actor a, double in, boolean hands, Runnable run) { steps.add(new Step(a, g.time + in, g.time, a.useAt, hands, a.x, a.z, run)); }
    private void steps() {
        for (Step s : List.copyOf(steps)) {
            Actor a = s.a;
            boolean off = !a.alive || a.ragdoll != 0 || a.restraint != 0 || a.cs.lastHurt > s.from || Math.hypot(a.x - s.x, a.z - s.z) > .6 || s.hands && (a.useAt != s.use || a.useTill < s.at);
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
    public boolean holds(Furniture f) { return job != null && job.f == f || worked == f || lying == f; }
    /** Properly smashed. A chipped counter still sells you a sandwich. */
    public boolean wrecked(Furniture f) { var s = g.wreckage == null ? null : g.wreckage.states.get(f.id); return s != null && s.wrecked; }
    /** Still at it with nothing on the screen: the dumbbell, the tap. */
    private boolean handsBusy() { var p = g.player; return (p.use == Actor.Use.CURL || p.use == Actor.Use.WASH) && p.useTill > g.time; }
    private boolean dropped(Job j) { var p = g.player; return !p.alive || p.ragdoll != 0 || p.restraint != 0 || p.cs.busy() || p.cs.lastHurt > j.began || Math.hypot(p.x - j.x, p.z - j.z) > .45 || !j.f.exists() || wrecked(j.f); }
    private void sound(String s, Furniture f, float gain) { if (g.sfx != null) g.sfx.play(s, f.x, f.floor + 1, f.z, gain); }
    private boolean screenUp() { return g.ui != null && (g.ui.screen != null || g.ui.container != null && g.ui.win == rpg.ui.Hud.Win.CONTAINER || g.ui.dialog != null); }

    public void update(float dt) {
        Actor me = g.player;
        for (Actor a : g.actors()) if (a.use != null && a.using(g.time) > 0 && (Math.hypot(a.vx, a.vz) > .8 || a.ragdoll != 0 || !a.alive || a.restraint != 0 || a.cs.lastHurt > a.useAt)) a.letGo(g.time);
        steps();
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
        if (me.use == Actor.Use.WASH && me.using(g.time) > .5f && g.time > splashAt) { splashAt = g.time + .55; if (g.sfx != null) g.sfx.play("step.water", me.useX, me.useY, me.useZ, .3f); }
        paying.update(screenUp());
        bedtime();
        if (g.time >= syncAt) { syncAt = g.time + .5; sync(); }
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
        Stores.Store shop = city.stores.get("store");
        if (shop != null && shop.restockTo > 0) {
            int have = 0, room = 0;
            for (var l : shop.lines.values()) { have += Math.min(l.qty, shop.restockTo); room += shop.restockTo; }
            int gone = 4 - Math.clamp((int) Math.ceil(have * 4.0 / Math.max(1, room)), 0, 4);
            for (var e : CityFixtures.FURNITURE.entrySet()) if (e.getKey().startsWith("store/Store shelves") && whole(e.getValue())) e.getValue().show(gone);
        }
        Stores.Store jewels = city.stores.get("jeweler");
        if (jewels != null) {
            List<int[]> out = new ArrayList<>(); StringBuilder key = new StringBuilder("jewels:");
            for (var l : jewels.lines.values()) if (l.def() != null) for (int i = 0; i < l.qty; i++) out.add(new int[]{l.sku.endsWith("_ring") ? 0 : l.sku.endsWith("_necklace") ? 1 : 2, stone(l.sku)});
            int from = 0;
            for (String name : new String[]{"Jewelry case", "Wall case"}) {
                Furniture f = CityFixtures.FURNITURE.get("jeweler/" + name);
                if (f == null) continue;
                int n = Math.min(out.size() - from, Math.max(4, Math.round(wide(f) * 4)) * 2);
                int[][] mine = out.subList(from, from + Math.max(0, n)).toArray(new int[0][]);
                from += Math.max(0, n);
                f.display = mine; f.displayKey = key + name + Arrays.deepToString(mine);
            }
        }
    }
    private boolean whole(Furniture f) { return g.wreckage == null || !g.wreckage.states.containsKey(f.id); }
    private static int stone(String sku) { return sku.startsWith("ruby") ? 0xE02040 : sku.startsWith("sapphire") ? 0x2858E0 : sku.startsWith("emerald") ? 0x20B060 : sku.startsWith("diamond") ? 0xE8F4FF : 0; }

    // ------------------------------------------------------------------ what each one does
    public static String safe(String unit) { return "safe:" + unit; }
    private interface Act { void run(Actor a, Furniture f); }
    /** One thing you can do with it, and for residents nothing here gets in the way. */
    private final class Use implements Furniture.Service {
        final java.util.function.Function<Furniture, String> label; final java.util.function.Supplier<String> refusal; final Act act;
        Use(java.util.function.Function<Furniture, String> label, java.util.function.Supplier<String> refusal, Act act) { this.label = label; this.refusal = refusal; this.act = act; }
        @Override public boolean alone(Furniture f, String action) { return action.equals("smart"); }
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            if (a != g.player || !whole(f)) return List.of();
            String why = refusal == null ? null : refusal.get();
            return List.of(Option.when(why == null, "smart", label.apply(f), 12, why, g.cfg.interactRange + .3f));
        }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            if (!action.equals("smart")) return null;
            String why = refusal == null ? null : refusal.get();
            if (why != null) return Result.no(why);
            if (!whole(f)) return Result.no("Broken");
            work(f, () -> { String no = refusal == null ? null : refusal.get(); if (no != null) city.notices.refuse(no); else act.run(a, f); });
            return Result.ok();
        }
    }
    private Use act(String label, java.util.function.Supplier<String> refusal, Act act) { return new Use(f -> label, refusal, act); }

    public void bind() {
        for (var e : CityFixtures.FURNITURE.entrySet()) {
            Furniture f = e.getValue(); String place = e.getKey().substring(0, e.getKey().indexOf('/'));
            var unit = city.leases.units.get(place);
            java.util.function.Supplier<String> home = unit == null ? null : () -> unit.access(city.me) ? null : "This isn't your home.";
            switch (f.kind) {
                case VENDING -> { String id = "vend_" + place; if (city.stores.get(id) != null) f.service = act("Buy", null, (a, x) -> show(new dark.ui.VendingScreen(g, id, x))); }
                case JUKEBOX -> f.service = new Use(x -> x.state == 1 ? "Stop" : "Play", null, (a, x) -> { x.show(1 - x.state); sound("coins", x, .4f); });
                case FLOOR_LAMP -> f.service = new Use(x -> x.state == 1 ? "Off" : "On", home, (a, x) -> { x.show(1 - x.state); if (g.sfx != null) g.sfx.play("metal.light", x.x, x.floor + 1.2f, x.z, .25f); });
                case DUMBBELLS -> f.service = act("Lift", home, this::lift);
                case SAFE -> { if (unit != null) f.service = act("Open", home, (a, x) -> show(new dark.ui.SafeScreen(g, unit, larder(x, unit.name + " safe", false)))); }
                case JEWEL_CASE -> f.service = new Case();
                default -> {
                    if (f.interior == rpg.render.InteriorModel.FRIDGE) f.service = act("Open", home, (a, x) -> { if (g.ui != null) g.ui.openContainer(larder(x, "Fridge", true)); });
                    else if (f.interior == rpg.render.InteriorModel.SINK) f.service = act("Wash", home, (a, x) -> { reach(a, x, Actor.Use.WASH, 0, .98f, -.06f, 3.2f); });
                }
            }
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

    /** Two ways at a jewelry case: ask, or don't. */
    private final class Case implements Furniture.Service {
        @Override public List<Option> options(Rpg g, Actor a, Furniture f) {
            if (a != g.player) return List.of();
            if (whole(f)) { String why = closed(); return List.of(Option.when(why == null, "smart", "Shop", 12, why, g.cfg.interactRange + .3f)); }
            return f.display != null && f.display.length > 0 ? List.of(Option.on("grab", "Steal", 14, g.cfg.interactRange)) : List.of();
        }
        private String closed() { return city.staffed(city.stores.get("jeweler")) ? null : "Nobody serving"; }
        @Override public Result perform(Rpg g, Actor a, Furniture f, String action, long req) {
            if (action.equals("smart")) {
                if (!whole(f)) return Result.no("Smashed");
                String why = closed(); if (why != null) return Result.no(why);
                work(f, () -> { String no = closed(); if (no != null) city.notices.refuse(no); else show(new dark.ui.JewelryScreen(g)); });
                return Result.ok();
            }
            if (!action.equals("grab")) return null;
            if (whole(f)) return Result.no("Glass in the way");
            Stores.Store s = city.stores.get("jeweler");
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
            if (food) contents.only = s -> CityItems.NUTRITION.containsKey(s.def.id) || CityItems.drink(s.def);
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
        Runnable in = () -> { lying = bed; wakeAt = g.time + 2.4; };
        if (g.ui != null) g.ui.fadeThen(in); else in.run();
    }
    private void bedtime() {
        if (lying == null || wakeAt < 0) return;
        if (Math.hypot(g.player.vx, g.player.vz) > 1) { lying = null; wakeAt = -1; return; }
        if (g.time < wakeAt) return;
        wakeAt = -1;
        Furniture bed = lying;
        Runnable up = () -> {
            var a = g.player; float was = a.hp;
            g.state.commit(g.state.newRequestId(), "Slept", a.id, bed.id, bed.jurisdiction(), 0, String.format("%.0f minutes in %s", sleepMinutes, bed.label()));
            g.advanceTime(sleepMinutes, "sleeping");
            g.restoreWorld("slept");
            float part = (float) Math.min(1, sleepMinutes / 420);
            a.hp = Math.min(a.maxHp(), was + Math.round((a.maxHp() - was) * part)); a.stamina = a.maxStamina();
            lying = null;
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
    public Map<String, Object> save() {
        Map<String, Object> m = new HashMap<>(), l = new HashMap<>();
        for (var e : larders.entrySet()) if (!e.getValue().contents.stacks().isEmpty()) l.put(Long.toString(e.getKey()), e.getValue().save());
        if (!l.isEmpty()) m.put("inside", l);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        for (Furniture f : shutting.keySet()) f.open(g.time, false);
        if (worked != null) worked.open(g.time, false);
        if (job != null) job.f.open(g.time, false);
        if (job != null || worked != null) g.player.letGo(g.time);
        shutting.clear(); steps.clear(); fallen = null; doorAt = -1; larders.clear(); job = null; worked = null; lying = null; wakeAt = -1;
        for (var e : ((Map<String, Object>) m.getOrDefault("inside", Map.of())).entrySet())
            if (g.objects.get(Long.parseLong(e.getKey())) instanceof Furniture f) larder(f, f.kind == Furniture.Kind.SAFE ? "Safe" : "Fridge", f.kind != Furniture.Kind.SAFE).load(g, (Map<String, Object>) e.getValue());
    }
}
