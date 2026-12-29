package dark.smart;

import static astratto.bridge.AstrattoNative.MOVER_POSED;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.PlayerController;
import rpg.ai.Seating;
import rpg.interact.Option;
import rpg.interact.Result;
import rpg.item.ItemStack;
import rpg.objects.Furniture;

/**
 * Jim: the player's backside. Same chairs, same way in and the same speed as everybody else, only he gets up when he
 * touches the stick instead of when his dinner's gone.
 */
public final class Sitting {
    private enum Phase { WALK, PULL, STEP, TURN, DOWN, SAT, UP, OUT }
    private final Rpg g;
    private Furniture on;
    private Phase phase;
    private double since;
    private float inX, inZ, frontX, frontZ, seatX, seatZ, fromX, fromZ, fromYaw, atX, atZ;
    Sitting(Rpg g) { this.g = g; }

    /** What he's on, or on his way onto or off. Null: he's on his feet. */
    public Furniture on() { return on; }
    /** Arse in the seat, hands free. */
    public boolean settled() { return on != null && phase == Phase.SAT; }

    /** The nearest free chair pulled up to this table. */
    public Furniture chairAt(Furniture table) {
        Furniture best = null; double d = 9;
        for (Furniture f : g.objects.furniture) {
            if (f.kind != Furniture.Kind.CHAIR && f.kind != Furniture.Kind.STOOL || !f.exists() || Math.abs(f.floor - table.floor) > .5f) continue;
            if (f.x < table.x - table.width() / 2 - 1.3f || f.x > table.x + table.width() / 2 + 1.3f || f.z < table.z - table.depth() / 2 - 1.3f || f.z > table.z + table.depth() / 2 + 1.3f) continue;
            double q = Math.hypot(f.x - g.player.x, f.z - g.player.z);
            if (q < d && refusal(f) == null) { d = q; best = f; }
        }
        return best;
    }
    /** Null: sit down. */
    public String refusal(Furniture f) {
        Actor p = g.player;
        if (!f.exists() || !f.seat()) return "Unavailable";
        if (g.wreckage != null && g.wreckage.damaged(f)) return "Broken";
        if (g.city.life.scenarios.used(f)) return "";   // no prompt and no notice, there's somebody in it
        if (p.cs.busy() || p.restraint != 0 || p.ragdoll != 0 || p.riding != 0 || p.carryBody != 0 || p.working != null) return "Busy";
        return null;
    }

    public Result sit(Furniture f) {
        Actor p = g.player;
        if (on != null) return Result.no("Already sitting");
        String why = refusal(f); if (why != null) return Result.no(why.isEmpty() ? null : why);
        f.claim(g);
        Seating s = g.ai.brain().seating;
        float[] at = s.middle(f, p.id), way = s.wayIn(f, at[0], at[1]);
        if (way == null || Math.hypot(way[0] - p.x, way[1] - p.z) > 4 || !g.vox.navigation.validLeg(p.x, p.y, p.z, way[0], f.floor, way[1], d -> d.open)) return Result.no("Can't get in there");
        float[] fr = f.front();
        float back = f.kind == Furniture.Kind.CHAIR ? Furniture.CHAIR_PULL : 0;
        seatX = at[0] - fr[0] * back; seatZ = at[1] - fr[1] * back; atX = at[0]; atZ = at[1];
        inX = way[0]; inZ = way[1];
        float[] front = Seating.edge(f, way, at[0], at[1], seatX, seatZ); frontX = front[0]; frontZ = front[1];
        on = f; f.take(g, p.id);
        if (p.main() != null && !p.sheathed && g.city.loadout != null) g.city.loadout.holsterHand();
        go(Phase.WALK);
        return Result.ok();
    }
    /** Where he was when it was saved, already sat. */
    void back(Furniture f, int place) {
        Actor p = g.player; let();
        if (!f.exists() || !f.seat() || f.taken(g, p.id)) return;
        f.take(g, p.id, place); Seating s = g.ai.brain().seating; float[] at = s.middle(f, p.id), way = s.wayIn(f, at[0], at[1]), fr = f.front();
        if (way == null) { f.leave(p.id); return; }
        float pulled = f.kind == Furniture.Kind.CHAIR ? Seating.TUCKED * Furniture.CHAIR_PULL : 0;
        atX = at[0]; atZ = at[1]; inX = way[0]; inZ = way[1]; seatX = at[0] - fr[0] * pulled; seatZ = at[1] - fr[1] * pulled;
        float[] front = Seating.edge(f, way, atX, atZ, seatX, seatZ); frontX = front[0]; frontZ = front[1];
        g.teleport(p, seatX, f.floor, seatZ); on = f; if (f.kind == Furniture.Kind.CHAIR) f.pull = Seating.TUCKED; go(Phase.SAT); put(seatX, seatZ); p.yaw = f.yaw();
    }
    private void go(Phase to) { Actor p = g.player; phase = to; since = g.time; fromX = p.x; fromZ = p.z; fromYaw = p.yaw; p.sat = to == Phase.DOWN || to == Phase.SAT; }
    /** Up, the way he came. */
    public void stand() { if (on != null && phase != Phase.UP && phase != Phase.OUT) { if (phase == Phase.SAT || phase == Phase.DOWN) { if (on.kind == Furniture.Kind.CHAIR) { on.pullTarget = 1; g.ai.brain().seating.rolling(on); } go(Phase.UP); } else let(); } }
    /** Off it, however that came about. The chair goes back under the table by itself. */
    public void let() {
        if (on == null) return;
        Furniture f = on; on = null; phase = null; g.player.sat = false;
        f.leave(g.player.id); f.pullTarget = 0; if (f.kind == Furniture.Kind.CHAIR) g.ai.brain().seating.rolling(f);
        if (g.player.body != 0) g.game.commands().moverInput(g.player.body, 0, 0, 0, 0, 80, 0);
    }
    /** Shot, grabbed, knocked flat, moved: sitting down is over and nobody eases him out of it. */
    private boolean off() {
        Actor p = g.player;
        return !p.alive || p.reacting || p.ragdoll != 0 || p.restraint != 0 || p.riding != 0 || p.cs.lastHurt > since || !on.exists() || g.wreckage != null && g.wreckage.damaged(on)
                || Math.hypot(p.x - on.x, p.z - on.z) > 5 || Math.abs(p.y - on.floor) > 1;
    }

    /** Once a frame from the controller. True: his legs aren't his own just now. */
    public boolean drive(PlayerController.Intent in, float dt) {
        if (g.city.smart.abed(Math.abs(in.forward) + Math.abs(in.strafe) > .3f || in.jump || in.dodge, dt)) return true;
        if (on == null) return false;
        if (off()) { let(); return false; }
        Actor p = g.player;
        boolean leave = Math.abs(in.forward) + Math.abs(in.strafe) > .3f || in.jump || in.dodge;
        double t = g.time - since; boolean chair = on.kind == Furniture.Kind.CHAIR;
        switch (phase) {
            case WALK -> {
                if (leave && t > .25) { let(); return false; }
                if (walk(inX, inZ, t)) go(chair ? Phase.PULL : Phase.STEP);
            }
            case PULL -> {
                on.pullTarget = 1; g.ai.brain().seating.rolling(on);
                face((float) Math.atan2(p.x - atX, p.z - atZ), t / .3); put(p.x, p.z);
                if (on.pull >= .99f) go(Phase.STEP);
            }
            case STEP -> { if (walk(frontX, frontZ, t)) go(Phase.TURN); }
            case TURN -> { face(on.yaw(), t / Seating.TURN); put(p.x, p.z); if (t >= Seating.TURN) go(Phase.DOWN); }
            case DOWN -> {
                float k = ease(t / Seating.EASE); put(fromX + (seatX - fromX) * k, fromZ + (seatZ - fromZ) * k); p.yaw = on.yaw();
                if (t >= Seating.EASE) go(Phase.SAT);
            }
            case SAT -> {
                if (chair) { on.pullTarget = Seating.TUCKED; g.ai.brain().seating.rolling(on); float[] fr = on.front(); put(atX - fr[0] * on.pull * Furniture.CHAIR_PULL, atZ - fr[1] * on.pull * Furniture.CHAIR_PULL); }
                else put(seatX, seatZ);
                p.yaw = on.yaw(); p.stamina = Math.min(p.maxStamina(), p.stamina + dt * 5);
                if (leave && t > .3) stand();
            }
            case UP -> {
                float k = ease(t / Seating.EASE); put(fromX + (frontX - fromX) * k, fromZ + (frontZ - fromZ) * k); p.yaw = on.yaw();
                if (t >= Seating.EASE) go(Phase.OUT);
            }
            case OUT -> { if (walk(inX, inZ, t)) let(); }
        }
        return true;
    }
    /** On his own feet, facing the way he's going. True once there. */
    private boolean walk(float x, float z, double t) {
        float dx = x - fromX, dz = z - fromZ, len = (float) Math.hypot(dx, dz), k = len < .02f ? 1 : (float) Math.min(1, t * Seating.STEP / len);
        put(fromX + dx * k, fromZ + dz * k);
        if (len > .15f) face((float) Math.atan2(-dx, -dz), t / .25);
        if (k < 1) { g.player.vx = dx / len * Seating.STEP; g.player.vz = dz / len * Seating.STEP; }
        return k >= 1;
    }
    private void face(float yaw, double k) { g.player.yaw = Actor.wrap(fromYaw + Actor.wrap(yaw - fromYaw) * ease(k)); }
    private static float ease(double k) { float c = (float) Math.clamp(k, 0, 1); return c * c * (3 - 2 * c); }
    private void put(float x, float z) {
        Actor p = g.player; p.x = x; p.y = on.floor; p.z = z; p.vx = p.vz = 0; p.grounded = true;
        if (p.body == 0) return;
        g.game.commands().moverPlace(p.body, x, on.floor, z, 0, 0, 0);
        g.game.commands().moverInput(p.body, 0, 0, 0, 0, 80, MOVER_POSED);
    }

    // ------------------------------------------------------------------ dinner
    /** The first thing on him worth eating sat down. */
    private int food() {
        var inv = g.player.inv;
        for (int i = 0; i < inv.size(); i++) { ItemStack s = inv.get(i); if (s != null && dark.item.CityItems.NUTRITION.containsKey(s.def.id)) return i; }
        return -1;
    }
    /** Sat down, this is what the seat (or the table in front of it) offers. */
    public java.util.List<Option> options(float range) {
        var o = new java.util.ArrayList<Option>(); int i = food();
        if (phase == Phase.SAT && i >= 0 && g.player.working == null) o.add(Option.on("sit_eat", dark.item.CityItems.drink(g.player.inv.get(i).def) ? "Drink" : "Eat", 12, range));
        o.add(Option.on("sit_stand", "Stand", 11, range));
        return o;
    }
    public Result perform(String action) {
        if (on == null) return Result.no("Unavailable");
        if (action.equals("sit_stand")) { stand(); return Result.ok(); }
        int i = food(); if (phase != Phase.SAT || i < 0) return Result.no("Nothing to eat");
        return g.items.perform(g.player, g.player.inv, i, "eat");
    }
}
