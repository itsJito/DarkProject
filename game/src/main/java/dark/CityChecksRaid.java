package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.ai.People;
import dark.econ.Drug;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.objects.GroundItem;
import rpg.world.Blocks;

/** Guns in hands, every way they get there and leave; and a drug raid on a gang's compound. CITY_ONLY=weaponMotion,demoniosRaid,kinfolkRaid */
final class CityChecksRaid {
    private CityChecksRaid() {}

    private static final List<String> bad = new ArrayList<>();
    /** One action, measured: played for so long, its joints watched. */
    private static void act(String name, rpg.actor.Actor a, float pop, int frames, Runnable go, String... shotAt) {
        var tr = t.motion.track(name, a, new MotionQa.Limits().pop(pop).torso(0.2f));
        t.frames(2);
        go.run();
        int k = 0;
        for (int f = 0; f < frames; f++) {
            if (raising != null) { raising.cs.aim = Math.min(1, raising.cs.aim + rpg.ai.Brain.AIM_EASE * 2 / 60f); if (raising.cs.aim >= 1) raising = null; }
            t.frames(1);
            if (t.shots != null && shotAt.length > 0 && k < shotAt.length && f == Math.round(frames * (k + 1f) / (shotAt.length + 1))) { t.shot("gun-" + shotAt[k]); k++; }
        }
        var r = tr.report();
        System.out.println("    (gun) " + r);
        if (!r.ok()) bad.add(name + " " + r.faults);
    }
    private static void face(rpg.actor.Actor a) {
        float fx = -(float) Math.sin(a.yaw), fz = -(float) Math.cos(a.yaw), rx = (float) Math.cos(a.yaw), rz = -(float) Math.sin(a.yaw);
        g.reviewCam = new float[]{a.x + fx * 2.4f + rx * 1.5f, a.y + 1.5f, a.z + fz * 2.4f + rz * 1.5f, a.x, a.y + .95f, a.z};
    }

    /** Draw, hold, aim, fire, reload, swap, put away, drop and pick up: the player, then a cop, SWAT and one of each gang. */
    static void weaponMotion() {
        t.section("Stress: weapon animations");
        g.ui.console.core.set("ai_disabled", "1");
        bad.clear();
        t.drawAll = true;
        float[] spot = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 4);
        var p = g.player;
        g.teleport(p, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0); p.yaw = 0;
        var in = g.controller.in;
        for (String m : new String[]{"pistol", "assault_rifle"}) {
            var gun = CityChecks005.arm(m);
            t.need("player has the " + m, gun != null);
            if (gun == null) continue;
            face(p); t.frames(40);
            act("player " + m + " holster", p, 650, 45, () -> c.loadout.holsterHand(), m + "-holster");
            t.need(m + ": holstered, hands empty", c.loadout.drawn() == null && p.stowing(g.time) == null);
            act("player " + m + " draw", p, 650, 45, () -> c.loadout.draw(mine(gun.origin)), m + "-draw");
            t.need(m + ": in the hand once drawn", p.inHand(g.time) && g.combat.armsReady(p));
            act("player " + m + " aim", p, 650, 40, () -> in.offDown = true, m + "-aim");
            t.need(m + ": aimed", p.cs.aim > .9f);
            ItemStack now = c.loadout.drawn();
            if (now == null) continue;
            int had = now.charges = dark.item.Guns.magazine(now);
            act("player " + m + " fire", p, 900, 40, () -> in.mainDown = true, m + "-fire");
            in.mainDown = false;
            t.need(m + ": the trigger fires it (" + had + " to " + now.charges + ")", now.charges < had);
            in.offDown = false; t.frames(30);
            now.charges = 1;
            act("player " + m + " reload", p, 650, 200, () -> c.firearms.reloadRequest(p), m + "-reload-a", m + "-reload-b");
            t.need(m + ": loaded again", now.charges > 1);
            act("player " + m + " drop", p, 650, 70, () -> c.loadout.dropFromWheel(now), m + "-drop");
            GroundItem lying = lying(gun.origin);
            t.need(m + ": on the ground in front, not behind (" + (lying == null ? "nowhere" : String.format("%.2f ahead", ahead(p, lying))) + ")", lying != null && c.loadout.drawn() == null && ahead(p, lying) > -.15f);
            if (lying == null) continue;
            final GroundItem up = lying;
            float dx = up.x - p.x, dz = up.z - p.z;
            g.controller.snapTo((float) Math.atan2(-dx, -dz)); t.frames(20); face(p);
            act("player " + m + " pickup", p, 650, 50, () -> up.takeBy(g, p, g.state.newRequestId(), "hand"), m + "-pickup-a", m + "-pickup-b");
            t.need(m + ": carried again", c.loadout.carried().stream().anyMatch(s -> s.origin == gun.origin));
        }
        // one gun away as the other comes out
        var held = CityChecks005.arm("pistol");
        ItemStack other = dress("assault_rifle");
        t.frames(30); face(p);
        act("player swap pistol to rifle", p, 650, 75, () -> c.loadout.draw(mine(other.origin)), "swap-a", "swap-b");
        t.need("the rifle's out and the pistol's away", c.loadout.drawn() != null && c.loadout.drawn().origin == other.origin && mine(held.origin) != null);
        c.loadout.holsterHand(); t.frames(60);

        People.Kind[] kinds = {People.Kind.POLICE, People.Kind.SWAT, People.Kind.DEMONIOS, People.Kind.KINFOLK};
        for (People.Kind kind : kinds) {
            String who = kind.name().toLowerCase(java.util.Locale.ROOT);
            Npc n = People.make(g, kind, spot[0] + 2.2f, spot[1] - 1.5f, 0);
            n.duty = null; n.hunt = null; n.hostileToPlayer = false; n.yaw = n.wantYaw = 0;
            t.frames(40); face(n);
            t.need(who + ": carries a gun", gun(n) != null);
            if (gun(n) == null) continue;
            c.policeArms.keepOut.add(n.id);
            act(who + " draw", n, 650, 80, () -> c.policeArms.shoulder(n), who + "-draw-a", who + "-draw-b");
            ItemStack w = n.eq.get(ItemDef.Slot.MAIN);
            t.need(who + ": gun out and in the hand", w != null && dark.item.CityItems.firearm(w.def) && n.inHand(g.time) && g.combat.armsReady(n));
            if (w == null) continue;
            act(who + " hold", n, 500, 40, () -> { }, who + "-hold");
            act(who + " aim", n, 650, 30, () -> aimUp(n), who + "-aim");
            int had = w.charges = dark.item.Guns.magazine(w);
            act(who + " fire", n, 900, 40, () -> { n.cs.aim = 1; g.combat.shootCrossbow(n, n.yaw, 0); }, who + "-fire");
            t.need(who + ": fired (" + had + " to " + w.charges + ")", w.charges < had);
            n.cs.aim = 0; c.policeArms.keepOut.remove(n.id); t.frames(20);
            act(who + " let go", n, 650, 38, () -> t.need(who + ": lets it go when told", c.policeArms.letGo(n)), who + "-letgo");
            GroundItem lying = lying(w.origin);
            System.out.printf("    (gun) %s after letting go: lying %s, hand %s, origin %d%n", who, lying != null, n.eq.get(ItemDef.Slot.MAIN), w.origin);
            t.need(who + ": the gun's on the ground and the hand's empty", lying != null && n.eq.get(ItemDef.Slot.MAIN) != w);
            if (lying != null) {
                n.wantYaw = n.yaw = (float) Math.atan2(-(lying.x - n.x), -(lying.z - n.z)); t.frames(25); face(n);
                final GroundItem up = lying;
                act(who + " pickup", n, 650, 60, () -> { n.lift(g.time, up); up.vanish(g); n.eq.set(ItemDef.Slot.MAIN, up.stack); n.sheathed = false; }, who + "-pickup-a", who + "-pickup-b");
                t.need(who + ": got it back in the hand", n.inHand(g.time) && n.eq.get(ItemDef.Slot.MAIN) == up.stack);
            }
            c.policeArms.keepOut.remove(n.id);
            act(who + " put away", n, 650, 60, () -> c.policeArms.ready(n, null), who + "-stow");
            g.teleport(n, spot[0] + 40, DevCity.FLOOR, spot[1] + 40); n.loaded = true;
        }
        t.drawAll = false; g.reviewCam = null;
        for (String b : bad) System.out.println("    (gun) fault: " + b);
        t.need("every weapon animation moves clean (" + bad.size() + " don't)", bad.isEmpty());
        g.ui.console.core.set("ai_disabled", "0");
    }
    private static ItemStack mine(long origin) { for (ItemStack s : c.loadout.carried()) if (s.origin == origin) return s; return null; }
    /** How far in front of them it is, whichever way they're facing. */
    private static float ahead(rpg.actor.Actor a, GroundItem i) { return (i.x - a.x) * -(float) Math.sin(a.yaw) + (i.z - a.z) * -(float) Math.cos(a.yaw); }
    /** Up at the speed they bring it up in a fight, not snapped there. */
    private static void aimUp(Npc n) { raising = n; }
    private static Npc raising;
    private static ItemStack gun(Npc n) {
        ItemStack m = n.eq.get(ItemDef.Slot.MAIN);
        if (m != null && dark.item.CityItems.firearm(m.def)) return m;
        for (var grid : n.grids()) for (ItemStack s : grid.stacks()) if (dark.item.CityItems.firearm(s.def)) return s;
        return null;
    }
    private static GroundItem lying(long origin) { for (var o : g.objects.all()) if (o instanceof GroundItem i && i.exists() && i.stack.origin == origin) return i; return null; }
    private static ItemStack dress(String model) {
        ItemDef d = rpg.item.Items.find(model);
        ItemStack s = new ItemStack(d, 1, c.me, false, g.state.newEntityId());
        s.charges = dark.item.Guns.magazine(s); g.state.mint(d, 1);
        c.loadout.registry.put(s.origin, "gunstore"); c.loadout.holster().contents.add(s);
        return s;
    }

    /** Scared people and glass: who goes through it, who takes the door, and who hasn't got the nerve. */
    static void windowEscape() {
        t.section("Stress: out of the window");
        CityChecksEvents.bind(); CityChecksEvents.hour(14);
        c.loadout.holsterHand(); c.klasp.aimHeld = false;
        final int F = DevCity.FLOOR;
        int[] lot = CityChecksStress.openLot(26, 18);
        final int x0 = lot[0] + 8, z0 = lot[1] + 5;
        List<int[]> placed = new ArrayList<>();
        java.util.function.BiConsumer<int[], Integer> put = (q, b) -> { int was = g.vox.block(q[0], q[1], q[2]); if (was != b) { placed.add(new int[]{q[0], q[1], q[2], was}); g.setBlock(q[0], q[1], q[2], b); } };
        g.teleport(g.player, lot[0] + 1.5f, F, lot[1] + 1.5f); t.frames(30);
        g.plannedEdits = true;
        for (int x = lot[0]; x < lot[0] + 26; x++) for (int z = lot[1]; z < lot[1] + 18; z++) for (int y = F; y < F + 12; y++) put.accept(new int[]{x, y, z}, Blocks.AIR);
        // two storeys, nine by eight, a door on the west, windows on the south both floors
        for (int x = x0; x < x0 + 9; x++) for (int z = z0; z < z0 + 8; z++) for (int s = 0; s < 2; s++) {
            boolean w = x == x0 || x == x0 + 8 || z == z0 || z == z0 + 7;
            if (w) for (int y = 0; y < 4; y++) put.accept(new int[]{x, F + s * 4 + y, z}, Blocks.BRICK);
            put.accept(new int[]{x, F + s * 4 + 3, z}, x == x0 + 4 && z == z0 + 4 ? Blocks.LAMP : Blocks.DARK_PLANKS);
        }
        for (int s = 0; s < 2; s++) for (int x : new int[]{x0 + 3, x0 + 6}) for (int y = 1; y < 3; y++) put.accept(new int[]{x, F + s * 4 + y - (s == 1 ? 0 : 0), z0 + 7}, Blocks.GLASS);
        for (int y = F; y < F + 2; y++) for (int i = 0; i < 2; i++) put.accept(new int[]{x0, y, z0 + 1 + i}, Blocks.AIR);
        var door = new rpg.objects.Door(g.state.newEntityId(), "house door", new int[][]{{x0, z0 + 1}, {x0, z0 + 2}}, true, null, 40, 0, F);
        g.objects.add(door); door.spawn(g); g.objects.registerDoors();
        g.plannedEdits = false;
        t.frames(20);
        float[] cam = {x0 + 7.5f, F + 2.4f, z0 + 12.5f, x0 + 4.5f, F + 1.4f, z0 + 7};
        // locked in with somebody who wants to hurt them
        Npc bold = person(x0 + 4.5f, z0 + 4.5f, F, true), menace = People.make(g, People.Kind.CIVILIAN, x0 + 1.6f, z0 + 1.6f, 0);
        still(menace);
        boolean out = flee(bold, menace, cam, "locked-in", 8);
        t.need("locked in with trouble, the nervy one goes through the window (" + where(bold, z0) + ")", out && bold.z > z0 + 8);
        t.need("the glass is broken and they're cut, not dead", bold.alive && bold.hp < bold.maxHp() && c.windows.jumps > 0);
        t.need("nobody's charged for getting out alive", c.enforcement.incidents.values().stream().noneMatch(i -> i.truth() == bold.id));
        bold.loaded = bold.alive; gone(bold);
        // same room, same fright, no nerve
        Npc meek = person(x0 + 5.5f, z0 + 4.5f, F, false);
        t.need("somebody without the nerve for it stays put", !flee(meek, menace, cam, null, 5));
        gone(meek);
        // the door's open and nobody's in the way of it: use the bloody door
        door.setLocked(g, false); g.teleport(menace, x0 + 7.4f, F, z0 + 1.6f); t.frames(5);
        Npc sane = person(x0 + 2.5f, z0 + 3.5f, F, true);
        t.need("with an open door beside them they use the door", !flee(sane, menace, cam, null, 5));
        gone(sane);
        // the police don't do this
        door.setLocked(g, true); g.teleport(menace, x0 + 1.6f, F, z0 + 1.6f);
        Npc cop = People.make(g, People.Kind.POLICE, x0 + 5.5f, z0 + 4.5f, 0); t.frames(3); c.windows.panic(cop, 6);
        int j0 = c.windows.jumps; t.frames(240);
        t.need("police don't jump out of windows", c.windows.jumps == j0);
        gone(cop);
        // upstairs, no stairs, no way down but one
        g.teleport(menace, x0 + 1.6f, F + 4, z0 + 1.6f);
        Npc high = person(x0 + 6.5f, z0 + 4.5f, F + 4, true);
        boolean fell = flee(high, menace, new float[]{x0 + 10.5f, F + 5.2f, z0 + 16.5f, x0 + 5.5f, F + 3, z0 + 7}, "upstairs", 9);
        for (int i = 0; i < 150 && high.y > F + .6f; i++) t.frames(1);
        t.shot("window-upstairs-landed");
        t.need("cornered upstairs, a storey's drop beats staying (" + where(high, z0) + ")", fell && high.y < F + 1.5f);
        for (int i = 0; i < 60 * 14 && (high.reacting || i < 60); i++) t.frames(1);
        t.shot("window-upstairs-up");
        t.need("the drop hurts and they get up from it (" + Math.round(high.hp) + " of " + Math.round(high.maxHp()) + (high.reacting ? ", still down" : "") + ")", high.alive && high.hp < high.maxHp() - 4 && !high.reacting);
        for (String s : c.windows.log) System.out.println("    (window) " + s);
        gone(high); gone(menace);
        g.plannedEdits = true;
        for (int k = placed.size() - 1; k >= 0; k--) { int[] q = placed.get(k); g.setBlock(q[0], q[1], q[2], q[3]); }
        g.plannedEdits = false;
        door.setLocked(g, false); door.setOpen(g, true, null, g.state.newRequestId()); door.removed = true;
        g.reviewCam = null;
    }
    private static String where(Npc n, int z0) { return String.format("%.1f past the wall, y %.1f, %s", n.z - z0 - 8, n.y - DevCity.FLOOR, n.lastOutcome); }
    private static Npc person(float x, float z, float y, boolean nerve) {
        for (int i = 0; i < 40; i++) {
            Npc n = People.make(g, People.Kind.CIVILIAN, x, z, 0);
            if (c.windows.nerve(n, false, false) == nerve && !n.combatant()) { if (y != n.y) g.teleport(n, x, y, z); n.duty = null; t.frames(4); return n; }
            gone(n);
        }
        throw new IllegalStateException("nobody with that kind of nerve");
    }
    private static void still(Npc n) { n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, n.x, n.z, Float.NaN, false, g.time + 900, "stood there"); }
    private static void gone(Npc n) { n.duty = null; n.fearOf = 0; g.teleport(n, 20 + (n.id % 30), DevCity.FLOOR, 20); }
    private static boolean flee(Npc n, Npc from, float[] cam, String shot, double secs) {
        int before = c.windows.jumps; double end = g.time + secs;
        still(from); g.reviewCam = cam;
        for (Npc o : g.npcs) if (o != n && o != from && o.alive && o.loaded && Math.hypot(o.x - n.x, o.z - n.z) < 16) gone(o);   // nobody walks through the shot
        boolean gone = false;
        var tr = shot == null ? null : t.motion.track("window " + shot, n, new MotionQa.Limits().pop(650));
        int f = 0; Set<String> done = new HashSet<>();
        while (g.time < end && !gone) {
            if (from.fightTarget != 0) { from.fightTarget = 0; from.goal = rpg.ai.Brain.Goal.IDLE; }   // scary, not actually beating them to death
            n.fearOf = from.id; n.fearX = from.x; n.fearZ = from.z; n.fearSeenAt = g.time; n.nextThink = 0;
            t.frames(1);
            if (shot != null && c.windows.plans.containsKey(n.id)) {
                if (n.traversal == null && done.add("run")) t.shot("window-" + shot + "-run");
                if (n.traversal != null) for (int k = 1; k <= 4; k++) if (n.traversal.progress > k * .22f && done.add("v" + k)) t.shot("window-" + shot + "-" + k);
            }
            gone = c.windows.jumps > before;
        }
        n.fearOf = 0;
        if (shot != null) { t.frames(20); t.shot("window-" + shot + "-after"); double z1 = n.z; t.frames(120); t.need("once they're out they keep going (" + String.format("%.1f m", n.z - z1) + ")", n.z - z1 > 3 || shot.equals("upstairs")); System.out.println("    (window) " + tr.report()); }
        return gone;
    }

    static void demoniosRaid() { raid(People.Kind.DEMONIOS, false); }
    static void kinfolkRaid() { raid(People.Kind.KINFOLK, false); }
    /** Everybody's indoors and nobody's looking: this time they get to knock. */
    static void quietRaid() { raid(People.Kind.KINFOLK, true); }

    /** Ten of them, a house full of drugs, five SWAT through two doors and five patrol on the corners. */
    private static void raid(People.Kind crew, boolean quiet) {
        String gang = (crew == People.Kind.DEMONIOS ? "Demonios" : "Kinfolk") + (quiet ? "-quiet" : "");
        t.section("Stress: drug raid on a " + gang + " compound");
        g.ui.console.core.set("ai_ignore_player", "1");
        CityChecksEvents.bind();
        c.loadout.holsterHand(); c.klasp.aimHeld = false;
        CityChecksEvents.hour(14);
        final int F = DevCity.FLOOR, W = 32, D = 24;
        int[] lot = CityChecksStress.openLot(W + 14, D + 2);
        t.need("there's open ground for a compound (" + lot[2] + " columns in the way)", lot[2] <= 60);
        if (lot[2] > 60) return;
        final int x0 = lot[0] + 7, z0 = lot[1] + 1;
        float[] watch = CityChecks005.clearSpot(x0 + W / 2f, z0 + D + 22, 1, 1);
        g.teleport(g.player, watch[0], F, watch[1]);
        t.frames(60);
        List<int[]> placed = new ArrayList<>();
        java.util.function.BiConsumer<int[], Integer> put = (q, b) -> { int was = g.vox.block(q[0], q[1], q[2]); if (was != b) { placed.add(new int[]{q[0], q[1], q[2], was}); g.setBlock(q[0], q[1], q[2], b); } };
        g.plannedEdits = true;
        for (int x = lot[0]; x < lot[0] + W + 14; x++) for (int z = lot[1]; z < lot[1] + D + 2; z++) for (int y = F; y < F + 12; y++) put.accept(new int[]{x, y, z}, Blocks.AIR);
        // yard wall, open gates either end
        for (int x = x0; x < x0 + W; x++) for (int z = z0; z < z0 + D; z++) {
            boolean edge = x == x0 || x == x0 + W - 1 || z == z0 || z == z0 + D - 1, gate = (x == x0 || x == x0 + W - 1) && (z == z0 + D / 2 - 1 || z == z0 + D / 2);
            if (edge && !gate) for (int y = F; y < F + 3; y++) put.accept(new int[]{x, y, z}, Blocks.BRICK);
        }
        // the house: a front room, a back room, and a stash room off the back one
        final int hx0 = x0 + 8, hx1 = x0 + 23, hz0 = z0 + 6, hz1 = z0 + 17, split = x0 + 15, dz = z0 + 11, wall = z0 + 12;
        for (int x = hx0; x <= hx1; x++) for (int z = hz0; z <= hz1; z++) {
            boolean w = x == hx0 || x == hx1 || z == hz0 || z == hz1 || x == split || x > split && z == wall + 1 && x != split + 3 && x != split + 4;
            if (w) for (int y = F; y < F + 4; y++) put.accept(new int[]{x, y, z}, Blocks.BRICK);
            put.accept(new int[]{x, F + 4, z}, Blocks.ROOF);
        }
        for (int i = 0; i < 2; i++) put.accept(new int[]{split + 3 + i, F + 3, wall + 1}, Blocks.BRICK);   // (cutting a hole in a wall laid the same frame does fuck all)
        for (int x = hx0 + 1; x < hx1; x++) for (int z = hz0 + 1; z < hz1; z++) put.accept(new int[]{x, F - 1, z}, Blocks.DARK_PLANKS);
        for (int[] l : new int[][]{{hx0 + 3, hz0 + 3}, {hx0 + 3, hz1 - 3}, {split + 4, hz0 + 3}, {split + 4, hz1 - 2}}) put.accept(new int[]{l[0], F + 3, l[1]}, Blocks.LAMP);   // under the ceiling, not buried in the bastard
        for (int[] q : new int[][]{{hx0 + 2, hz0}, {hx0 + 5, hz0}, {hx0 + 5, hz1}, {split + 3, hz0}, {split + 6, hz0}, {split + 5, hz1}}) for (int y = F + 1; y < F + 3; y++) put.accept(new int[]{q[0], y, q[1]}, Blocks.GLASS);
        int[][] crates = {{x0 + 4, z0 + 6}, {x0 + 5, z0 + 16}, {x0 + 27, z0 + 6}, {x0 + 27, z0 + 17}, {hx0 + 4, hz0 + 3}, {split + 4, hz0 + 3}};
        for (int[] cr : crates) put.accept(new int[]{cr[0], F, cr[1]}, Blocks.PLANKS);
        List<rpg.objects.Door> doors = new ArrayList<>();
        int[] dx = {hx0, hx1, split}; String[] dn = {"front door", "back door", "inner door"};
        for (int k = 0; k < 3; k++) {
            int[][] cells = {{dx[k], dz}, {dx[k], dz + 1}};
            for (int[] cl : cells) for (int y = F; y < F + 2; y++) put.accept(new int[]{cl[0], y, cl[1]}, Blocks.AIR);
            var door = new rpg.objects.Door(g.state.newEntityId(), dn[k], cells, k < 2, null, 40, 0, F);
            g.objects.add(door); door.spawn(g); doors.add(door);
        }
        g.objects.registerDoors();
        g.plannedEdits = false;
        // what the warrant's for
        List<rpg.objects.Container> boxes = new ArrayList<>();
        float[][] at = {{hx0 + 2.5f, hz1 - 1.5f}, {split + 2.5f, hz1 - 1.2f}, {hx1 - 1.5f, hz1 - 1.2f}};
        String[][] stash = {{"package_a", "20"}, {"package_e", "40", "package_f", "15"}, {"package_a", "200", "package_b", "12"}};
        int packed = 0;
        for (int k = 0; k < 3; k++) {
            var box = g.objects.add(new rpg.objects.Container(g.state.newEntityId(), "crate", "Stash crate", "chest", at[k][0], F, at[k][1], 12, 0));
            for (int i = 0; i < stash[k].length; i += 2) {
                var d = rpg.item.Items.find(stash[k][i]);
                int amt = Integer.parseInt(stash[k][i + 1]);
                if (box.contents.add(Drug.lot(d, amt, gang.replace("-quiet", "").toLowerCase(java.util.Locale.ROOT)))) { g.state.mint(d, amt); packed++; }
            }
            boxes.add(box);
        }
        t.frames(20);
        t.gfx.findLamps(g.vox);   // the lights only come on if somebody tells them they exist
        t.need("there's a way into the back room once the door's in", g.vox.navigation.route(x0 + 27.5f, F, dz + 1, split + 5.5f, F, hz1 - 1.5f, d -> true, false, 0, null, g.time) != null);
        t.need("the house stands, both ways in locked, " + packed + " packages inside", doors.get(0).locked && doors.get(1).locked && packed == 5);
        List<Npc> gangsters = new ArrayList<>(), swat = new ArrayList<>(), patrol = new ArrayList<>();
        float[][] stand = {{hx0 + 3, hz0 + 2.5f}, {hx0 + 5.5f, hz0 + 5}, {hx0 + 3, hz1 - 3}, {hx0 + 5.5f, hz1 - 2}, {split + 2.5f, hz0 + 2.5f}, {split + 5.5f, hz0 + 2}, {split + 6, hz0 + 4.5f}, {hx1 - 2, hz1 - 2.5f}, {x0 + 5, z0 + 9.5f}, {x0 + 26, z0 + 14.5f}};
        if (quiet) { stand[8] = new float[]{hx0 + 2, hz0 + 6.5f}; stand[9] = new float[]{split + 3.5f, hz0 + 6}; }
        for (float[] s : stand) { Npc n = People.make(g, crew, s[0], s[1], 0); n.duty = null; n.hostileToPlayer = false; gangsters.add(n); }
        for (int i = 0; i < 5; i++) {
            boolean west = i % 2 == 0;
            Npc s = People.make(g, People.Kind.SWAT, west ? x0 - 4 : x0 + W + 3, z0 + D / 2 - 2 + (i / 2) * 1.5f, 0);
            s.duty = null; s.hunt = null; swat.add(s);
        }
        CityChecksStress.kit(swat.get(0), "pump_shotgun");
        for (int i = 0; i < 5; i++) { Npc o = People.make(g, People.Kind.POLICE, x0 - 5 + i * 2.2f, z0 + D + 3, 0); o.duty = null; o.hunt = null; patrol.add(o); }
        t.frames(40);
        // who they are
        int purple = 0, named = 0; Set<String> ranks = new java.util.TreeSet<>();
        for (Npc n : gangsters) { if (c.roles.crew(n.id) != null) named++; ranks.add(n.title); }
        System.out.println("    (raid) " + gang + ": " + gangsters.stream().map(n -> n.name).toList() + " " + ranks);
        t.need("ten of them, all on the " + gang.replace("-quiet", "") + " books (" + named + ")", named == 10);
        g.reviewCam = new float[]{hx0 + 1.5f, F + 3.2f, hz1 - .6f, hx0 + 5, F + .7f, hz0 + 4}; t.frames(3); settle(); t.shot("raid-" + gang + "-inside-before");
        lineUp(gangsters, gang);

        int hits0 = c.firearms.hitLog.size();
        // the street: some people with nothing better to do, and one of theirs who isn't in the house
        List<Npc> street = new ArrayList<>();
        for (int i = 0; i < 6; i++) { float[] q = CityChecks005.clearSpot(x0 - 8 + i * 9f, z0 + D + 9 + i % 2 * 2, 1, 1); street.add(People.make(g, People.Kind.CIVILIAN, q[0], q[1], 0)); }
        float[] away = CityChecks005.clearSpot(x0 + W / 2f + 6, z0 + D + 24, 1, 1);
        Npc mate = People.make(g, crew, away[0], away[1], 0); mate.duty = null; mate.hostileToPlayer = false;
        long drawn0 = c.life.onlookers.drawn; int told0 = c.raids.told, rattled0 = c.raids.rattled, bids0 = c.raids.bids;
        var r = c.raids.serve(hx0, hz0, hx1, hz1, F, swat, patrol);
        // the two out in the yard are on the warrant as well
        for (Npc n : gangsters) if (!r.suspects.contains(n.id)) r.suspects.add(n.id);
        Set<Long> cops = new HashSet<>(), them = new HashSet<>(), insideSwat = new HashSet<>(), answered = new HashSet<>();
        for (Npc n : swat) cops.add(n.id); for (Npc n : patrol) cops.add(n.id); for (Npc n : gangsters) them.add(n.id);
        Map<Long, String> answers = new LinkedHashMap<>();
        Map<Long, Integer> stuck = new LinkedHashMap<>(), bare = new LinkedHashMap<>();
        Map<Long, String> last = new LinkedHashMap<>(); Set<String> heard = new java.util.LinkedHashSet<>();
        Set<String> shots = new HashSet<>();
        float[] over = {x0 + W / 2f, F + 27, z0 + D + 13, x0 + W / 2f, F, z0 + D / 2f};
        g.reviewCam = over;
        double start = g.time, knock = -1, firstShot = -1, entry = -1;
        for (int i = 0; i < 60 * 230 && r.phase != dark.law.Raids.Phase.DONE; i++) {
            t.frames(1);
            if (r.phase == dark.law.Raids.Phase.KNOCK && knock < 0) knock = g.time;
            if (r.phase == dark.law.Raids.Phase.ENTRY && entry < 0) entry = g.time;
            for (List<Npc> l : List.of(swat, patrol, gangsters)) for (Npc n : l) {
                if (n.speech != null && !n.speech.equals(last.get(n.id))) { last.put(n.id, n.speech); if (heard.add(n.speech)) System.out.printf("      [%5.1f] %s: %s%n", g.time - start, n.name, n.speech); }
                if (CityChecksStress.down(n)) continue;
                if (n.stuck) stuck.merge(n.id, 1, Integer::sum);
                if (g.time - n.gunShotAt < .02) { if (firstShot < 0) firstShot = g.time; if (!n.inHand(n.gunShotAt)) { bare.merge(n.id, 1, Integer::sum); System.out.printf("    (diag) %s fired %.3fs ago with it away: sheathed %s, stowed %.2fs ago, %s, %s, %s%n", n.name, g.time - n.gunShotAt, n.sheathed, g.time - n.sheatheAt, n.goal, n.duty == null ? "-" : n.duty.kind, n.lastOutcome); } }
            }
            for (Npc s : swat) if (!CityChecksStress.down(s) && s.x > hx0 && s.x < hx1 && s.z > hz0 && s.z < hz1) insideSwat.add(s.id);
            for (var k : c.apprehension.cases.values()) if (them.contains(k.suspect) && !k.answer.isEmpty()) answers.put(k.suspect, k.answer);
            if (r.phase == dark.law.Raids.Phase.KNOCK && shots.add("knock")) snap("raid-" + gang + "-knock", new float[]{hx0 - 5.5f, F + 2.6f, dz + 5.5f, hx0, F + 1, dz + 1}, over);
            if (entry > 0 && g.time - entry > 1.6 && shots.add("breach")) snap("raid-" + gang + "-breach", new float[]{hx0 - 5, F + 2.4f, dz + 4.5f, hx0 + 1, F + 1, dz + 1}, over);
            for (Npc n : gangsters) if (n.traversal != null && c.windows.plans.containsKey(n.id) && n.traversal.progress > .45f && shots.add("window")) near("raid-" + gang + "-window", n, over);
            if (entry > 0 && g.time - entry > 5 && shots.add("over")) t.shot("raid-" + gang + "-overview");
            Npc kneel = null; for (Npc n : gangsters) if (n.alive && g.law.inCustody(n) && n.restraintStyle == rpg.actor.Actor.R_KNEEL && c.arrests.escorts.get(n.id) != null && c.arrests.escorts.get(n.id).stage.equals("HELD")) kneel = n;
            if (kneel != null && g.time - c.arrests.escorts.get(kneel.id).since > 1.5 && shots.add("kneel")) near("raid-" + gang + "-prisoner", kneel, over);
            if (r.phase == dark.law.Raids.Phase.SEARCH) for (Npc n : patrol) if (g.time - n.grabAt < .35 && g.time - n.grabAt > .2 && shots.add("search")) near("raid-" + gang + "-search", n, over);
            if (i % 600 == 0) {
                StringBuilder sb = new StringBuilder(String.format("      [t%3.0f %s %d/%d]", g.time - start, r.phase, r.clear(), r.rooms()));
                for (List<Npc> l : List.of(swat, patrol, gangsters)) for (Npc n : l) sb.append(' ').append(n.name.split(" ")[0]).append(':').append(CityChecksStress.down(n) ? !n.alive ? "dead" : g.law.inCustody(n) ? "cuffed" : "down" : n.goal + (n.duty == null ? "" : "/" + n.duty.kind) + "@" + Math.round(n.x - x0) + "," + Math.round(n.z - z0));
                System.out.println(sb);
            }
        }
        double took = g.time - start;
        g.reviewCam = new float[]{x0 + W / 2f, F + 18, z0 + D + 6, x0 + W / 2f, F, z0 + D / 2f}; t.frames(2); t.shot("raid-" + gang + "-aftermath");
        int friendly = 0, across = 0, strays = 0;
        for (int i = hits0; i < c.firearms.hitLog.size(); i++) {
            long[] h = c.firearms.hitLog.get(i);
            boolean sC = cops.contains(h[0]) || g.actor(h[0]) instanceof Npc a && a.watch(), sG = them.contains(h[0]), vC = cops.contains(h[1]) || g.actor(h[1]) instanceof Npc v && v.watch(), vG = them.contains(h[1]);
            if (!sC && !sG) continue;
            if (sC && vC || sG && vG) { friendly++; System.out.printf("    (diag) friendly fire: %s hit %s at %.1f m%n", g.nameOf(h[0]), g.nameOf(h[1]), h[4] / 100f); }
            else if (sC && vG || sG && vC) across++; else { strays++; System.out.printf("    (diag) stray: %s hit %s%n", g.nameOf(h[0]), g.nameOf(h[1])); }
        }
        long cuffed = gangsters.stream().filter(n -> n.alive && g.law.inCustody(n)).count(), dead = gangsters.stream().filter(n -> !n.alive).count(), loose = gangsters.stream().filter(n -> !CityChecksStress.down(n)).count();
        long copsDown = swat.stream().filter(CityChecksStress::down).count() + patrol.stream().filter(CityChecksStress::down).count();
        int left = 0; for (var b : boxes) for (var s : b.contents.stacks()) if (s != null && Drug.of(s.def) != null) left++;
        for (String s : c.windows.log) System.out.println("    (raid) " + s);
        for (String s : dark.ai.GangTalk.missed) System.out.println("    (talk) nobody's written: " + s);
        int stuckLong = 0; for (var e : stuck.entrySet()) if (e.getValue() > 360) { stuckLong++; System.out.printf("    (diag) stuck %.1fs: %s%n", e.getValue() / 60.0, g.nameOf(e.getKey())); }
        for (String s : r.log) System.out.println("      raid " + s);
        System.out.printf("    (raid) %s in %.0f s: cuffed %d, dead %d, loose %d, officers down %d; hits %d, friendly %d, strays %d; %d packages, %d guns, %d destroyed, %d left; answers %s%n",
                r.phase, took, cuffed, dead, loose, copsDown, across, friendly, strays, r.packages, r.guns, r.dumped, left, answers.values());
        if (quiet) t.need("nobody saw them coming, so they get to knock", !r.blown && knock > 0);
        t.need((r.blown ? "shot at first, they go straight in (" : "they knock and say who they are before anyone goes in (") + String.format("%.1f s", entry - knock) + ")", r.blown || knock > 0 && entry - knock >= 4 && heard.stream().anyMatch(s -> s.contains("Search warrant")));
        // shot at on the way in, they go through the first one that gives. the other only matters if it lets somebody out
        boolean both = !doors.get(0).locked && !doors.get(1).locked, one = !doors.get(0).locked || !doors.get(1).locked;
        t.need(both ? "both doors go" : "one door's enough when it kicks off early and nobody gets away", both || r.blown && one && loose == 0);
        t.need("SWAT gets inside (" + insideSwat.size() + " of 5)", insideSwat.size() >= 3);
        t.need("the raid's finished inside four minutes (" + r.phase + ")", r.phase == dark.law.Raids.Phase.DONE);
        t.need("every room's looked at (" + r.clear() + "/" + r.rooms() + ")", r.clear() == r.rooms());
        t.need("most of them are accounted for (" + loose + " loose)", loose <= 2);
        t.need("some give up and live (" + cuffed + " cuffed)", cuffed >= 2);
        // and what everybody else makes of it
        System.out.printf("    (raid) afterwards: %d came to look, %d know about it, %d of the crew rattled, %d dealers paying over%n", c.life.onlookers.drawn - drawn0, c.raids.told - told0, c.raids.rattled - rattled0, c.raids.bids - bids0);
        t.need("the street knows there was a raid (" + (c.raids.told - told0) + ")", c.raids.told > told0);
        t.need("one of theirs across town hears about it and is on edge", !mate.alive || c.life.motives.stress(mate) > 0 || c.raids.rattled > rattled0);
        t.need("somebody's short now, and pays more for it (" + (c.raids.bids - bids0) + ")", r.packages == 0 || c.raids.bids > bids0);
        for (Npc n : street) g.ai.discard(n); g.ai.discard(mate);
        t.need("the drugs end up in evidence: " + r.packages + " taken, " + r.dumped + " destroyed, " + left + " missed", left == 0 && r.packages >= 2 && r.packages + r.dumped >= packed);
        t.need("nobody shoots their own (" + friendly + ") or a bystander (" + strays + ")", friendly == 0 && strays == 0);
        t.need("nobody fires a gun that isn't in their hand (" + bare.size() + ")", bare.isEmpty());
        t.need("nobody's stuck (" + stuckLong + ")", stuckLong == 0);
        g.plannedEdits = true;
        for (int k = placed.size() - 1; k >= 0; k--) { int[] q = placed.get(k); g.setBlock(q[0], q[1], q[2], q[3]); }
        g.plannedEdits = false;
        for (var d : doors) { d.setLocked(g, false); d.setOpen(g, true, null, g.state.newRequestId()); d.removed = true; }
        for (var b : boxes) b.removed = true;
        c.raids.now = null; g.reviewCam = null;
        g.ui.console.core.set("ai_ignore_player", "0");
    }
    private static void snap(String name, float[] cam, float[] back) { g.reviewCam = cam; t.frames(1); settle(); t.shot(name); g.reviewCam = back; }
    /** Eyes take a second to get used to a dark room. So does this camera. */
    private static void settle() { for (int i = 0; i < 70; i++) t.draw(); }
    private static void near(String name, Npc n, float[] back) {
        // whichever side of them has a clear view
        for (int k = 0; k < 8; k++) {
            float a = n.yaw + (float) (k * Math.PI / 4 + .5), x = n.x - (float) Math.sin(a) * 2.8f, z = n.z - (float) Math.cos(a) * 2.8f;
            if (g.vox.solid((int) Math.floor(x), DevCity.FLOOR + 1, (int) Math.floor(z)) || !g.vox.sight(x, n.y + 1.8f, z, n.x, n.y + .8f, n.z) || !g.vox.sight(x, n.y + 1.8f, z, n.x, n.y + 1.6f, n.z)) continue;
            boolean shut = false;   // (a bus shelter's roof makes a lousy portrait)
            for (int y = 1; y < 4; y++) for (int dx = -1; dx < 2; dx++) for (int dz = -1; dz < 2; dz++) shut |= g.vox.block((int) Math.floor(x) + dx, DevCity.FLOOR + y, (int) Math.floor(z) + dz) != Blocks.AIR && !g.vox.solid((int) Math.floor(x) + dx, DevCity.FLOOR + y, (int) Math.floor(z) + dz);
            if (shut && k < 7) continue;
            snap(name, new float[]{x, n.y + 1.8f, z, n.x, n.y + .8f, n.z}, back); return;
        }
    }
    /** A look at five of them stood in the yard. */
    private static void lineUp(List<Npc> l, String gang) {
        for (int k : new int[]{8, 9}) near("raid-" + gang + "-face-" + k, l.get(k), null);
    }
}
