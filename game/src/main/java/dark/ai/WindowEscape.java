package dark.ai;

import dark.City;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.Traversal;
import rpg.ai.AiSystem;
import rpg.ai.Brain;
import rpg.ai.Npc;
import rpg.ai.RuntimeNavigation;
import rpg.world.Blocks;

/**
 * Out through the window. Somebody scared shitless indoors looks at the way out they've got, and if it's locked, a long
 * way round or has the thing they're scared of stood in it, a pane of glass starts to look like a door. Only some people
 * have it in them, and nobody jumps out of one that's worse than what's behind them. Found from the walls that are
 * actually there; nothing about any building's written down.
 */
public final class WindowEscape {
    static final float REACH = 9, STOREY = 4.5f, HURTS = 2.5f;
    /** Somebody going for a window: where they take off, where they come down, how far. */
    public static final class Plan {
        public final int gx, gy, gz, dx, dz;
        public final float inX, inZ, outX, outZ, drop;
        public final String why;
        final double since;
        public boolean smashed; double runs = -1;
        Plan(int gx, int gy, int gz, int dx, int dz, float drop, String why, double since) {
            this.gx = gx; this.gy = gy; this.gz = gz; this.dx = dx; this.dz = dz; this.drop = drop; this.why = why; this.since = since;
            inX = gx - dx + .5f; inZ = gz - dz + .5f; outX = gx + dx + .5f; outZ = gz + dz + .5f;
        }
    }
    private record Hazard(float x, float z, boolean fire) {}

    private final Rpg g;
    private final City city;
    public final Map<Long, Plan> plans = new HashMap<>();
    private final Map<Long, Double> look = new HashMap<>(), panic = new HashMap<>();
    private double tick = -1; private int looked;
    /** Counters and the story of each one, for the checks. */
    public int jumps;
    public final List<String> log = new ArrayList<>();

    public WindowEscape(Rpg g, City city) { this.g = g; this.city = city; }

    private final Map<Long, Double> outAt = new HashMap<>();
    /** Went through one in the last couple of minutes. */
    public boolean out(Npc n) { Double at = outAt.get(n.id); return at != null && g.time - at < 120; }
    /** Something just happened that'd make anyone want out, whatever they're supposed to be doing. */
    public void panic(Npc n, double seconds) { panic.merge(n.id, g.time + seconds, Math::max); }

    /** Whether they've got it in them. The same person always has or always hasn't; a fire changes most minds. */
    public boolean nerve(Npc n, boolean fire, boolean wanted) {
        float p = dark.social.Ways.of(n).window();
        if (wanted) p += .25f;
        if (fire) p = Math.max(p, .85f);
        return new SplittableRandom(n.id ^ 0x91A55L).nextDouble() < p;
    }
    private boolean wanted(Npc n) { return city.apprehension.cases.containsKey(n.id); }
    private boolean scared(Npc n) {
        // frozen in a corner counts: that's where most of them are when it occurs to them
        if (n.goal == Brain.Goal.HIDE && n.fearOf != 0 && g.time - n.fearSeenAt < 4 && Math.hypot(n.x - n.fearX, n.z - n.fearZ) < 9) return true;
        if (n.goal == Brain.Goal.FLEE || n.duty != null && n.duty.why.equals("running from the police")) return true;
        Double until = panic.get(n.id);
        return until != null && g.time < until && n.fightTarget == 0 || n.observedFire != null && n.distTo(n.observedFire.x(), n.observedFire.z()) < 7;
    }

    /** True while the window has them: nothing else gets a say in where the body goes. */
    public boolean act(Npc n) {
        Plan p = plans.get(n.id);
        if (p != null) return go(n, p);
        if (n.watch() || n.soldier || n.restraint != 0 || n.riding != 0 || n.carryBody != 0 || n.seated || n.fightTarget != 0 || !scared(n)) return false;
        Double at = look.get(n.id);
        if (at != null && g.time < at) return false;
        // a couple of people a tick, tops: working out a way round isn't free
        if (tick != g.time) { tick = g.time; looked = 0; }
        if (looked++ >= 2) return false;
        look.put(n.id, g.time + 1);
        if (look.size() > 600) { look.values().removeIf(t -> g.time > t); panic.values().removeIf(t -> g.time > t); }
        if (!nerve(n, n.observedFire != null, wanted(n))) return false;
        p = find(n);
        if (p == null) return false;
        plans.put(n.id, p);
        n.speechUntil = Math.min(n.speechUntil, g.time - 1);
        g.ai.say(n, n.observedFire != null ? "I'm not dying in here!" : p.why.equals("no way out") ? "The window! Go!" : "Screw it - window!");
        return go(n, p);
    }

    private Hazard threat(Npc n) {
        if (n.observedFire != null) return new Hazard(n.observedFire.x(), n.observedFire.z(), true);
        Actor best = null;
        var c = city.apprehension.cases.get(n.id);
        if (c != null) for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.alive && (best == null || o.distTo(n) < best.distTo(n))) best = o;
        for (long id : new long[]{n.fearOf, n.cs.lastAttacker}) if (id != 0 && id != n.id && g.actor(id) != null && g.actor(id).alive && (best == null || g.actor(id).distTo(n) < best.distTo(n))) best = g.actor(id);
        return best != null ? new Hazard(best.x, best.z, false) : n.fearOf == n.id ? new Hazard(n.fearX, n.fearZ, false) : null;
    }
    private boolean roof(int x, int y, int z) { for (int k = y + 2; k < y + 9; k++) if (g.vox.solid(x, k, z)) return true; return false; }
    private boolean open(int x, int y, int z) { return !g.vox.solid(x, y, z) && !g.vox.solid(x, y + 1, z); }

    /** The best window there is for this one, or null if they're better off with the door (or stuck with what they've got). */
    public Plan find(Npc n) {
        int fy = Math.round(n.y), cx = (int) Math.floor(n.x), cz = (int) Math.floor(n.z), r = (int) REACH;
        if (!roof(cx, fy, cz)) return null;
        Hazard h = threat(n);
        List<Plan> near = new ArrayList<>();
        for (int x = cx - r; x <= cx + r; x++) for (int z = cz - r; z <= cz + r; z++) {
            if (!Blocks.glass(g.vox.block(x, fy + 1, z)) || g.vox.solid(x, fy + 2, z) && !Blocks.glass(g.vox.block(x, fy + 2, z))) continue;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int ix = x - d[0], iz = z - d[1], ox = x + d[0], oz = z + d[1];
                if (!open(ix, fy, iz) || !g.vox.solid(ix, fy - 1, iz) || !roof(ix, fy, iz) || !open(ox, fy, oz) || roof(ox, fy, oz)) continue;
                if (n.distTo(ix + .5f, iz + .5f) > REACH) continue;
                int down = fy; while (down > 1 && fy - down < 12 && !g.vox.solid(ox, down - 1, oz)) down--;
                float drop = fy - down;
                if (drop > STOREY || g.vox.block(ox, down - 1, oz) == Blocks.EMBERS) continue;
                near.add(new Plan(x, fy + 1, z, d[0], d[1], drop, "", g.time));
            }
        }
        near.sort((a, b) -> Double.compare(n.distTo(a.inX, a.inZ) + a.drop * 1.5, n.distTo(b.inX, b.inZ) + b.drop * 1.5));
        var nav = g.vox.navigation;
        int tried = 0;
        for (Plan p : near) {
            float run = n.distTo(p.inX, p.inZ);
            // whatever it is gets there first: that's not a way out
            if (h != null && Math.hypot(h.x - p.inX, h.z - p.inZ) < run + 1) continue;
            if (++tried > 3) return null;
            if (nav.route(n.x, n.y, n.z, p.inX, fy, p.inZ, d -> !d.locked || d.keeps(n.id), false, n.id, null, g.time) == null) continue;
            int[] way = nav.route(n.x, n.y, n.z, p.outX, fy - p.drop, p.outZ, d -> !d.locked || d.keeps(n.id), false, n.id, null, g.time, true);
            String why = way == null ? "no way out" : null;
            if (way != null) {
                float len = 0, x = n.x, z = n.z; boolean past = false;
                for (int k : way) {
                    float[] q = RuntimeNavigation.point(k);
                    float l = (float) Math.hypot(q[0] - x, q[1] - z); len += l;
                    if (h != null) for (float t = 0; t <= 1; t += .25f) if (Math.hypot(h.x - (x + (q[0] - x) * t), h.z - (z + (q[1] - z) * t)) < 3) past = true;
                    x = q[0]; z = q[1];
                }
                if (past) why = h.fire ? "fire in the way" : "they're in the way";
                else if (p.drop < HURTS && len > run * 2.5f + 10) why = "too far round";
            }
            if (why == null) return null;   // the door's fine. use the bloody door
            return new Plan(p.gx, p.gy, p.gz, p.dx, p.dz, p.drop, why, g.time);
        }
        return null;
    }

    private boolean go(Npc n, Plan p) {
        if (p.smashed) {
            if (g.traversal.busy(n)) return true;
            // glass down to the floor: there's nothing to climb, he goes straight through it without breaking step
            if (p.runs >= 0 && (n.x - p.gx - .5f) * p.dx + (n.z - p.gz - .5f) * p.dz < 1.1f) {
                n.wantYaw = (float) Math.atan2(-p.dx, -p.dz);
                if (g.time - p.runs < .9) { g.ai.desire(n, AiSystem.A_SPRINT); return true; }
                p.runs = -1; if (over(n, p, false)) return true;   // something's in the way of his feet. Over it, then
            }
            plans.remove(n.id);
            n.charging = false; n.hasGoalPos = false; n.legs = null; n.nextThink = 0; n.stuck = false;
            // over the sill and landed (or somebody was stood where they were going, and they're still in here)
            if ((n.x - p.gx - .5f) * p.dx + (n.z - p.gz - .5f) * p.dz < .2f) return false;
            jumps++; outAt.put(n.id, g.time);
            n.bloodied = Math.max(n.bloodied, .3f);
            g.combat.environmentalDamage(n, 2, "broken glass");
            if (p.drop >= HURTS) {
                g.combat.environmentalDamage(n, Math.round(p.drop * 1.5f), "a jump from a window");
                if (n.alive) g.reactions.falling(n, -2);
            }
            log.add(n.name + " out of the window: " + p.why + (p.drop >= 1 ? String.format(", %.0f m down", p.drop) : ""));
            g.state.commit("WindowEscape", n.id, 0, rpg.world.Places.jurisdiction(n.x, n.z), 0, p.why + "; drop " + p.drop);
            seen(n);
            // and they don't stop there to think about it
            if (n.alive && !wanted(n)) {
                float[] to = city.apprehension.searchPoint(p.outX + p.dx * 16, p.outZ + p.dz * 16);
                n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, to[0], to[1], Float.NaN, true, g.time + 7, "getting clear");
                n.duty.within = 2;
            }
            return false;
        }
        Hazard h = threat(n);
        float d = n.distTo(p.inX, p.inZ);
        boolean cut = h != null && d > 1.2f && Math.hypot(h.x - p.inX, h.z - p.inZ) < d;
        if (!n.alive || n.restraint != 0 || n.fightTarget != 0 || cut || g.time - p.since > 8 || !scared(n) && d > 2) { drop(n); return false; }
        n.sneaking = false; n.charging = d < 3;
        n.wantYaw = (float) Math.atan2(-p.dx, -p.dz);
        n.lastOutcome = "going out of the window: " + p.why;
        if (d > .45f) {
            if (!n.hasGoalPos || Math.hypot(n.gx - p.inX, n.gz - p.inZ) > .1) {
                n.gx = p.inX; n.gy = p.gy - 1; n.gz = p.inZ; n.hasGoalPos = true;
                g.game.commands().agentGoal(n.agent, n.gx, n.gy, n.gz);
            }
            g.ai.desire(n, AiSystem.A_SPRINT);
            return true;
        }
        // shoulder first. nobody's charging a bystander for getting out alive; somebody on the run is another matter
        boolean crime = wanted(n);
        for (int y = p.gy - 1; y <= p.gy + 1; y++) if (Blocks.glass(g.vox.block(p.gx, y, p.gz)))
            g.glass.shatter(p.gx, y, p.gz, p.gx + .5f, y + .5f, p.gz + .5f, p.dx, .05f, p.dz, 1.3f, n, crime);
        boolean sill = g.vox.solid(p.gx, p.gy - 1, p.gz);
        if (!sill && p.drop < 1) {
            p.smashed = true; p.runs = g.time; n.gx = p.outX + p.dx * 2; n.gy = p.gy - 1; n.gz = p.outZ + p.dz * 2; n.hasGoalPos = true;
            g.game.commands().agentGoal(n.agent, n.gx, n.gy, n.gz); g.ai.desire(n, AiSystem.A_SPRINT); return true;
        }
        if (!over(n, p, sill)) { drop(n); return false; }
        p.smashed = true;
        return true;
    }
    private boolean over(Npc n, Plan p, boolean sill) {
        float face = .5f;
        float hx = p.gx + .5f - p.dx * (face + .035f), hz = p.gz + .5f - p.dz * (face + .035f);
        if (p.dx == 0) hx = p.gx + .5f; else hz = p.gz + .5f;
        return g.traversal.through(n, new Traversal.Anchor(hx, sill ? p.gy : p.gy - .5f, hz, -p.dx, -p.dz, p.outX, p.outZ, 0, p.gy - 1 + .03f, true));
    }
    private void drop(Npc n) { plans.remove(n.id); n.charging = false; n.hasGoalPos = false; n.nextThink = 0; }

    /** Whoever's after them and saw it says so. */
    private void seen(Npc n) {
        if (!wanted(n)) return;
        Npc who = null;
        for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && o.distTo(n) < 25 && g.ai.canSee(o, n) && (who == null || o.distTo(n) < who.distTo(n))) who = o;
        if (who != null) { who.speechUntil = Math.min(who.speechUntil, g.time - 1); g.ai.say(who, n.id % 2 == 0 ? "Window! They went out the window!" : "Runner! Out the window!"); }
    }
}
