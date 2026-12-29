package dark.smart;

import static astratto.bridge.AstrattoNative.MOVER_POSED;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Brain;
import rpg.ai.Npc;
import rpg.ai.Seating;
import rpg.objects.Furniture;

/**
 * Chris: getting into bed. Round to the side, back to it, sit, legs up. They used to be standing one frame and flat out the next,
 * which I've done, but never sober. Same for the player and for everybody else.
 */
public final class Beds {
    /** In and out, start to finish (s), and out when there's somebody shouting. */
    private static final float IN = 3.4f, OUT = 2.9f, HURRY = .9f;
    private final Rpg g;
    Beds(Rpg g) { this.g = g; }

    /** Two if it's wide enough for two. */
    public static int room(Furniture f) { return Math.min(f.width(), f.depth()) > 1.5f ? 2 : 1; }
    /** His own, in bits. It's not there to be found any more, so he was asleep on his feet where it used to be. */
    private boolean smashed(Npc n) {
        if (!Float.isFinite(n.homeX) || g.objects.homeBed(n) != null) return false;
        for (Furniture f : g.objects.furniture) if (f.kind == Furniture.Kind.BED && !f.exists() && Math.abs(n.y - f.floor) < .7f && Math.hypot(f.x - n.homeX, f.z - n.homeZ) < 3) return true;
        return false;
    }
    private boolean whole(Furniture f) { return f.exists() && !g.city.smart.wrecked(f); }
    private Actor other(Furniture f, Actor a) { for (Actor o : g.actors()) if (o != a && o.abed == f) return o; return null; }
    private int others(Furniture f, Actor a) { int k = 0; for (Actor o : g.actors()) if (o != a && o.abed == f) k++; return k; }

    /** Once a frame for a resident, after he's done thinking. True: he's not walking anywhere just now. */
    public boolean hold(Npc n, float dt) {
        boolean fresh = g.time - n.bedSeen > 2; n.bedSeen = g.time;
        if (!n.alive || n.reacting || n.ragdoll != 0 || n.restraint != 0 || n.carriedBy != 0 || n.cs.staggered > 0) { off(n); return false; }
        Furniture want = null; n.noBed = false;
        if (n.abed != null && n.bedK <= 0 && g.player.abed == n.abed && others(n.abed, n) >= room(n.abed)) off(n);   // the player got in first
        if (n.goal == Brain.Goal.SLEEP && n.abed == null && smashed(n)) { n.noBed = true; n.lastOutcome = "the bed's broken"; }
        if (n.goal == Brain.Goal.SLEEP && !n.cs.busy() && !n.seated && n.riseSince < 0) {
            Furniture f = n.abed != null ? n.abed : g.objects.homeBed(n);
            if (f != null && Math.abs(n.y - f.floor) < .7f) {
                // smashed, or full: he can stand there and be tired like everybody else
                if (!whole(f) || n.abed == null && others(f, n) >= room(f)) { n.noBed = true; n.lastOutcome = whole(f) ? "no room in the bed" : "the bed's broken"; }
                else if (n.abed != null ? g.objects.homeBed(n) == n.abed : n.asleep()) want = f;   // Chris: moved out means out, not one more night
            }
        }
        if (n.abed == null && want == null) return false;
        return move(n, want, dt, fresh || g.city.smart.instant, n.goal == Brain.Goal.FIGHT || n.goal == Brain.Goal.FLEE);
    }
    /** The player, the same. */
    boolean player(Furniture want, float dt) {
        Actor p = g.player;
        if (p.abed == null && want == null) return false;
        if (!p.alive || p.reacting || p.ragdoll != 0 || p.restraint != 0) { off(p); return false; }
        return move(p, want != null && whole(want) ? want : null, dt, g.city.smart.instant, false);
    }
    public static boolean flat(Actor a) { return a.abed != null && a.bedK >= 1; }

    private boolean move(Actor a, Furniture want, float dt, boolean now, boolean hurry) {
        if (a.abed == null) { side(a, want); a.abed = want; a.bedK = now ? 1 : 0; a.bedAt = g.time; }
        Furniture f = a.abed;
        // carried off, moved to a cell, whatever: the bed's not getting him back
        if (Math.hypot(a.x - f.x, a.z - f.z) > 4 || Math.abs(a.y - f.floor) > 1) { off(a); return false; }
        Actor o = other(f, a); float over = o == null ? 0 : a.bedOut != o.bedOut ? a.bedOut : a.id < o.id ? -a.bedOut : a.bedOut;
        a.bedSide += Math.clamp(over - a.bedSide, -dt * 1.2f, dt * 1.2f); if (now) a.bedSide = over;
        float dx = a.bedX - a.x, dz = a.bedZ - a.z, d = (float) Math.hypot(dx, dz), face = (float) Math.atan2(-out(a)[0], -out(a)[1]);
        if (want == null && a.bedK <= 0) { off(a); return false; }
        if (want != null && a.bedK <= 0 && d > .03f) {
            float s = Math.min(d, Seating.STEP * dt); if (d > .15f) turn(a, (float) Math.atan2(-dx, -dz), dt);
            place(a, a.x + dx / d * s, a.z + dz / d * s, dx / d * Seating.STEP, dz / d * Seating.STEP); a.bedAt = g.time; return true;
        }
        place(a, a.x, a.z, 0, 0); turn(a, face, dt);
        if (want == null) a.bedK = Math.max(0, a.bedK - dt / (hurry ? HURRY : OUT));
        else if (a.bedK > 0 || Math.abs(Actor.wrap(face - a.yaw)) < .15f || g.time - a.bedAt > 1.5) a.bedK = Math.min(1, a.bedK + dt / IN);
        cover(f); return true;
    }
    /** Chris: blanket on last, off first. From the door you can tell somebody's in there, which is the point of a blanket */
    private void cover(Furniture f) { float k = 0; for (Actor o : g.actors()) if (o.abed == f) k = Math.max(k, (o.bedK - .82f) / .18f); f.covered = k; }
    /** Which way is out from the side he's using. */
    public static float[] out(Actor a) { float y = a.abed.yaw(); return new float[]{(float) Math.cos(y) * a.bedOut, (float) -Math.sin(y) * a.bedOut}; }
    /** The side he's on already, unless there's a wall there. Off the bed's own shape, so it can go anywhere on any map. */
    private void side(Actor a, Furniture f) {
        float y = f.yaw(), rx = (float) Math.cos(y), rz = (float) -Math.sin(y), fx = (float) -Math.sin(y), fz = (float) -Math.cos(y);
        float half = (Math.abs(rx) * f.width() + Math.abs(rz) * f.depth()) / 2 + .35f, near = (a.x - f.x) * rx + (a.z - f.z) * rz < 0 ? -1 : 1;
        a.bedOut = near; a.bedX = a.x; a.bedZ = a.z; a.bedSide = 0;
        for (float s : new float[]{near, -near}) for (float up : new float[]{0, .4f, -.4f}) {
            float x = f.x + rx * half * s + fx * up, z = f.z + rz * half * s + fz * up;
            if (!g.vox.navigation.validPoint(x, f.floor, z, d -> false) || !g.vox.navigation.validLeg(a.x, a.y, a.z, x, f.floor, z, d -> d.open)) continue;
            a.bedOut = s; a.bedX = x; a.bedZ = z; return;
        }
    }
    private static void turn(Actor a, float yaw, float dt) { float by = Actor.wrap(yaw - a.yaw); a.yaw = Actor.wrap(a.yaw + Math.clamp(by, -5 * dt, 5 * dt)); if (a instanceof Npc n) n.wantYaw = a.yaw; }
    private void place(Actor a, float x, float z, float vx, float vz) {
        a.x = x; a.z = z; a.vx = vx; a.vz = vz; a.grounded = true;
        if (a.body == 0) return;
        g.game.commands().moverPlace(a.body, x, a.y, z, vx, 0, vz);
        g.game.commands().moverInput(a.body, 0, 0, 0, 0, a == g.player ? 80 : 14, MOVER_POSED);
    }
    /** Out of it, however that came about. */
    void off(Actor a) {
        if (a.abed == null) return;
        Furniture f = a.abed; a.abed = null; a.bedK = a.bedSide = 0; cover(f);
        if (a.body != 0 && !a.reacting) g.game.commands().moverInput(a.body, 0, 0, 0, 0, a == g.player ? 80 : 14, 0);
    }
}
