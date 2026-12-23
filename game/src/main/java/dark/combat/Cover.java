package dark.combat;

import dark.City;
import rpg.Rpg;
import rpg.actor.Player;
import rpg.actor.PlayerController;

/**
 * The cover system, automatic: a tap of the cover key (Left Alt) finds the best surface around the player
 * through collision queries - any solid block one or two high, a counter, a wall, a pillar a single block wide; no
 * authored tags - in any direction (the one the camera faces preferred), and the player runs to it and settles in.
 *
 * <p>A record is anchored to the cells themselves: the cell the search struck, the outward normal of its face, low (one
 * high: crouch behind it) or tall, and how many whole cells the surface runs to either side. In cover the body is held
 * on the line in front of the surface and moves only along it, as far as its ends. Aiming rises over low cover; at the
 * end of tall cover it steps the body out past the edge (exposed, as leaning is) with the camera leaning round the
 * corner, so a man standing past it can be seen and shot. Firing without aiming is blind fire - over the top, or round
 * the edge at an end - with a much wider spread. The round always leaves from where the gun is, never from behind the
 * wall. Pushing away from the wall, sprinting or tapping the key again leaves cover.
 *
 * <p>Cover is a movement state, not protection by itself: shots resolve against the real geometry. If the surface is
 * destroyed the record is dropped at once and the player released.
 */
public final class Cover {
    /** How far round the player cover is looked for (metres), and how long a run to it may take before it is dropped. */
    public static final float REACH = 4.5f, APPROACH_TIME = 1.6f;
    /** How far past a tall cover's edge the body steps to lean out, and how near an end counts as at the corner. */
    public static final float LEAN_OUT = 0.55f, CORNER = 0.6f;
    /**
     * One cover record: the anchor cell and the floor it stands on, the outward normal, low or tall, the whole cells the
     * surface runs to the left and right of the anchor (left/right as seen looking out from the wall), and the point on
     * the body's line in front of the anchor cell.
     */
    public record Spot(int cx, int cz, int y, float nx, float nz, boolean low, int leftCells, int rightCells, float lineX, float lineZ, int revision) {
        /** The tangent along the surface (+ is to the right looking out). */
        public float tx() { return -nz; }
        public float tz() { return nx; }
        /** How far the body may slide from the anchor to either side, standing behind cover. */
        public float left() { return leftCells + 0.5f - 0.22f; }
        public float right() { return rightCells + 0.5f - 0.22f; }
        /** The edges of the surface along the line. */
        public float leftEdge() { return -(leftCells + 0.5f); }
        public float rightEdge() { return rightCells + 0.5f; }
    }

    private final Rpg g;
    private final City city;
    public Spot spot;
    /** The cover being run to (null when none), where along it the run ends, and how long the run has taken. */
    public Spot approach;
    private float approachAlong, approachT, lastD = Float.MAX_VALUE;
    /** Where along the surface the player is (metres from the anchor's line point, + to the right looking out). */
    public float along;
    public boolean peeking, blind;
    private boolean sprintAtEntry;
    /** The side of the corner being leaned round (-1 left, +1 right, 0 none). */
    public int leanSide;
    private int revision;
    private long mapVersion = -1;
    public long entered, cornerShots, corners;
    /** How long the slide has been pushed against an end (s, game time it started; NaN: not pushing). */
    private double pushedEndSince = Double.NaN;
    /** The camera's turn still to come after swinging round a corner (radians). */
    private float camTurn;
    /** How long a push against an end swings the body round onto the next face (s). */
    public static final float SWING = .22f;
    private float cameraLean;

    public Cover(Rpg g, City city) { this.g = g; this.city = city; }

    public boolean active() { return spot != null; }

    public void toggle(Player p) {
        if (spot != null || approach != null) { cancel("left"); return; }
        if (interrupted(p) || !p.grounded || g.ui != null && g.ui.paused()) return;
        float[] alongOut = new float[1];
        Spot s = find(p, g.controller.camYaw, alongOut);
        if (s == null) { city.notices.refuse("No cover"); return; }
        float ex = s.lineX() + s.tx() * alongOut[0], ez = s.lineZ() + s.tz() * alongOut[0];
        if (Math.hypot(ex - p.x, ez - p.z) < 0.35f) enter(s);
        else { approach = s; approachAlong = alongOut[0]; approachT = 0; lastD = Float.MAX_VALUE; }
    }

    private void enter(Spot s) {
        approach = null; spot = s; leanSide = 0;
        pushedEndSince=Double.NaN;
        // A held sprint took the player here. Only a new sprint should take them out.
        sprintAtEntry = g.controller.in.sprint;
        along = (g.player.x - s.lineX()) * s.tx() + (g.player.z - s.lineZ()) * s.tz();
        entered++;
        g.state.commit("CoverEntered", g.player.id, 0, null, 0, s.low() ? "low" : "tall");
    }

    void leave(String why) {
        if (spot == null) return;
        spot = null; peeking = false; blind = false; leanSide = 0;
        g.state.commit("CoverLeft", g.player.id, 0, null, 0, why);
    }

    public void cancel(String why) {
        approach = null;
        cameraLean=camTurn=0;
        pushedEndSince=Double.NaN;
        leave(why);
    }

    private boolean interrupted(Player p) {
        return !p.alive || p.reacting || p.ragdoll != 0 || p.riding != 0 || g.traversal.busy(p);
    }

    /**
     * Looks all round the player for a surface the body fits behind, scored by distance and by how near the view it is.
     * alongOut receives where along the found surface the body should settle (nearest the player, within its ends).
     */
    Spot find(Player p, float yaw, float[] alongOut) {
        Spot best = null; float bestScore = Float.MAX_VALUE, bestAlong = 0;
        int base = (int) Math.floor(p.y + 0.05f);
        for (int k = 0; k < 32; k++) {
            float a = yaw + k * (float) (Math.PI * 2 / 32);
            float dx = (float) -Math.sin(a), dz = (float) -Math.cos(a);
            // waist height: a block one high is struck as surely as a wall
            var hit = g.vox.ray(p.x, base + 0.5f, p.z, dx, 0, dz, REACH, false);
            if (!hit.hit) continue;
            float hx = p.x + dx * hit.dist, hz = p.z + dz * hit.dist;
            int cx = (int) Math.floor(hx + dx * 0.05f), cz = (int) Math.floor(hz + dz * 0.05f);
            if (!g.vox.solid(cx, base, cz)) continue;
            // the face crossed: the axis whose cell boundary the hit point lies on (voxel faces are axis-aligned)
            float fx = hx - (float) Math.floor(hx + dx * 0.05f), fz = hz - (float) Math.floor(hz + dz * 0.05f);
            float nx = 0, nz = 0;
            float bx = Math.min(fx, 1 - fx), bz = Math.min(fz, 1 - fz);
            if (bx < bz) nx = dx > 0 ? -1 : 1; else nz = dz > 0 ? -1 : 1;
            // free stance space in front of the face (the crouch at least, standing room for tall cover)
            int sx = cx + (int) nx, sz = cz + (int) nz;
            if (!stance(sx, base, sz)) continue;
            boolean tall = g.vox.solid(cx, base + 1, cz);
            int[] ext = extent(cx, base, cz, nx, nz);
            float lineX = cx + 0.5f + nx * (0.5f + p.radius + 0.05f), lineZ = cz + 0.5f + nz * (0.5f + p.radius + 0.05f);
            Spot s = new Spot(cx, cz, base, nx, nz, !tall, ext[0], ext[1], lineX, lineZ, revision);
            float al = (p.x - lineX) * s.tx() + (p.z - lineZ) * s.tz();
            al = Math.max(-s.left(), Math.min(s.right(), al));
            double turn = Math.abs(Math.IEEEremainder(a - yaw, Math.PI * 2));
            float score = hit.dist + (float) turn * 0.9f;
            if (score < bestScore) { bestScore = score; best = s; bestAlong = al; }
        }
        alongOut[0] = bestAlong;
        return best;
    }

    /** Standing space needs a floor and both body cells, including when returning from a lean. */
    private boolean stance(int x, int y, int z) {
        return g.vox.solid(x, y - 1, z) && !g.vox.solid(x, y, z) && !g.vox.solid(x, y + 1, z);
    }

    /** Whole cells the surface runs to the left and right of a cell: solid at waist height, free to stand in front. */
    private int[] extent(int cx, int y, int cz, float nx, float nz) {
        int tx = (int) -nz, tz = (int) nx;
        int[] e = new int[2];
        for (int side = 0; side < 2; side++) {
            int s = side == 0 ? -1 : 1, n = 0;
            while (n < dark.world.DevCity.S) {
                int x = cx + tx * s * (n + 1), z = cz + tz * s * (n + 1);
                if (!g.vox.solid(x, y, z) || !stance(x + (int) nx, y, z + (int) nz)) break;
                n++;
            }
            e[side] = n;
        }
        return e;
    }

    /** At a tall cover's end (the side, -1 or +1), or 0 in the middle or behind low cover. */
    public int corner() {
        if (spot == null || spot.low()) return 0;
        // A gap in the pavement or an overhang ends a slide, but it is not a walkable corner.
        boolean right = along >= spot.right() - CORNER;
        boolean left = along <= -spot.left() + CORNER;
        if (left && right && along < -0.03f && openEnd(-1)) return -1;
        if (right && openEnd(1)) return 1;
        if (left && openEnd(-1)) return -1;
        return 0;
    }

    private boolean openEnd(int side) {
        int step = side > 0 ? spot.rightCells() + 1 : -spot.leftCells() - 1;
        int x = spot.cx() + step * (int)spot.tx(), z = spot.cz() + step * (int)spot.tz();
        return !g.vox.solid(x, spot.y(), z) && stance(x + (int)spot.nx(), spot.y(), z + (int)spot.nz());
    }

    /**
     * Rewrites the movement input while in cover (called by the controller before it moves the body): only motion
     * along the surface is kept, held within the cover's ends; aiming at a tall cover's end steps out past the edge; a
     * push away from the wall or a sprint leaves cover.
     */
    public void steer(PlayerController.Intent in, float camYaw) {
        Player p = g.player;
        if (interrupted(p) || in.jump) { cancel("movement interrupted"); return; }
        float s = (float) Math.sin(camYaw), c = (float) Math.cos(camYaw);
        if (approach != null) {
            // the run to cover: straight to the spot, quick; any key pressed away from it (or a long run) gives it up
            float wx0 = -s * in.forward + c * in.strafe, wz0 = -c * in.forward - s * in.strafe;
            float gx = approach.lineX() + approach.tx() * approachAlong, gz = approach.lineZ() + approach.tz() * approachAlong;
            float ddx = gx - p.x, ddz = gz - p.z, d = (float) Math.hypot(ddx, ddz);
            // Crossing the target by a few centimetres while sprinting is arrival.
            // Only cancel for input deliberately directed away from the remaining approach.
            boolean refused = d >= .3f && (wx0 * ddx + wz0 * ddz) < -.5f * d;
            if (refused || approachT > APPROACH_TIME || !g.vox.solid(approach.cx(), approach.y(), approach.cz())
                    || !stance((int)Math.floor(gx), approach.y(), (int)Math.floor(gz))) {
                cancel("approach interrupted");
                return;
            }
            if (d < 0.3f || approachT > 0.25f && d < 0.8f && lastD - d < 0.002f) { enter(approach); }
            else {
                float mx = ddx / d, mz = ddz / d;
                in.forward = -s * mx - c * mz; in.strafe = c * mx - s * mz;
                in.sprint = d > 1.2f; in.sneak = false;
                lastD = d;
                return;
            }
        }
        if (spot == null) return;
        float wx = -s * in.forward + c * in.strafe, wz = -c * in.forward - s * in.strafe;
        float away = wx * spot.nx() + wz * spot.nz();
        if (!in.sprint) sprintAtEntry = false;
        if (away > 0.7f || !sprintAtEntry && in.sprint && Math.hypot(wx, wz) > 0.5) { leave("stepped out"); return; }
        float tx = spot.tx(), tz = spot.tz();
        float slide = wx * tx + wz * tz;
        peeking = in.offDown;
        blind = in.mainDown && !in.offDown;
        int side = corner();
        leanSide = peeking && side != 0 ? side : 0;
        float lo = -spot.left(), hi = spot.right();
        float mx, mz;
        if (leanSide != 0) {
            // leaning out: the body steps past the edge (and back in when the aim is let go)
            float target = leanSide > 0 ? spot.rightEdge() + LEAN_OUT : spot.leftEdge() - LEAN_OUT;
            float err = target - along;
            float step = Math.max(-1, Math.min(1, err * 4));
            mx = tx * step; mz = tz * step;
        } else {
            // (gamefixes: corner transitions) held against an end, the body swings round onto the next face: round the
            // outside of the end, or into the wall the end meets
            // (where a wall crosses the line at an end, the body is stopped by it short of the end: that is the end)
            float hiReach = inside(1) ? Math.min(hi, spot.rightEdge() - p.radius - 0.02f) : hi, loReach = inside(-1) ? Math.max(lo, spot.leftEdge() + p.radius + 0.02f) : lo;
            int pushing = along >= hiReach - 0.06f && slide > 0.5f ? 1 : along <= loReach + 0.06f && slide < -0.5f ? -1 : 0;
            if (pushing == 0 || peeking) pushedEndSince = Double.NaN;
            else if (Double.isNaN(pushedEndSince)) pushedEndSince = g.time;
            else if (g.time - pushedEndSince >= SWING && swing(pushing)) { pushedEndSince = Double.NaN; in.forward = 0; in.strafe = 0; in.sprint = false; in.sneak = spot.low(); return; }
            if (along <= lo + 0.04f && slide < 0 || along >= hi - 0.04f && slide > 0) slide = 0;
            // back within the ends after a lean
            if (along > hi) slide = Math.min(slide, -Math.min(1, (along - hi) * 4));
            if (along < lo) slide = Math.max(slide, Math.min(1, (lo - along) * 4));
            mx = tx * slide; mz = tz * slide;
        }
        // drift back onto the cover line if knocked off it
        float off = (p.x - spot.lineX()) * spot.nx() + (p.z - spot.lineZ()) * spot.nz();
        // Let the capsule rest inside a narrow band instead of shuffling against the wall.
        float back=Math.abs(off)<.025f?0:Math.clamp(-off*3.8f,-1f,1f);
        mx += spot.nx() * back; mz += spot.nz() * back;
        in.forward = -s * mx - c * mz;
        in.strafe = c * mx - s * mz;
        in.sprint = false;
        // crouched behind low cover unless rising to aim over it
        in.sneak = spot.low() && !peeking;
    }

    /**
     * Where a shot from cover leaves (null when not in cover, or from the middle of tall cover - where the wall is what
     * it would hit): over low cover the gun is held above its top; leaning out at an end it is the exposed body's own;
     * blind round an edge, the gun is pushed past it.
     */
    public float[] muzzle(Player p) {
        if (spot == null) return null;
        float top = spot.y() + 1.25f;
        if (spot.low()) return new float[]{p.x + spot.nx() * 0.05f, Math.max(top, peeking ? p.eyeY() : top), p.z + spot.nz() * 0.05f};
        int side = corner();
        if (side == 0) return null;
        float tx = spot.tx() * side, tz = spot.tz() * side;
        float edge = side > 0 ? spot.rightEdge() : spot.leftEdge();
        float pastEdge = (along - edge) * side;   // how far past the edge the body's middle stands (negative: still behind)
        float push = Math.max(0.3f, 0.35f - pastEdge + 0.3f);
        float ex = p.x + tx * push, ez = p.z + tz * push, ey = peeking ? p.eyeY() : p.chestY() + 0.1f;
        if (g.vox.solid((int) Math.floor(ex), (int) Math.floor(ey), (int) Math.floor(ez))) return null;
        return new float[]{ex, ey, ez};
    }

    /** Spread multiplier for a shot from cover: blind fire is wild; aimed fire from cover is as normal. */
    public float spread() { return spot != null && blind ? 4f : 1f; }

    /** The camera's sideways shift (metres, + camera right) so it looks round the corner being leaned past. */
    public float lean() { return cameraLean; }

    private float desiredLean() {
        if (spot == null || leanSide == 0) return 0;
        float yaw = g.controller.camYaw;
        float rx = (float) Math.cos(yaw), rz = (float) -Math.sin(yaw);
        float dot = (spot.tx() * leanSide) * rx + (spot.tz() * leanSide) * rz;   // the peek direction in camera-right terms
        if (Math.abs(dot) < 0.25f) return 0;
        // put the camera a metre out on the peek side, whichever shoulder it was over
        return Math.signum(dot) * 1.0f - 0.55f * g.controller.shoulder;
    }

    public void update(float dt) {
        float goal=desiredLean();
        cameraLean+=(goal-cameraLean)*(1-(float)Math.exp(-17*dt));
        if(Math.abs(cameraLean-goal)<.002f) cameraLean=goal;
        if (approach != null) approachT += dt;
        if (camTurn != 0 && g.controller != null) {
            float step = Math.abs(camTurn) < 0.01f ? camTurn : camTurn * Math.min(1, dt * 9);
            g.controller.camYaw += step; camTurn -= step;
        }
        if (spot == null) return;
        Player p = g.player;
        along = (p.x - spot.lineX()) * spot.tx() + (p.z - spot.lineZ()) * spot.tz();
        // the surface must still be there: the cover cell nearest the body (within the surface) is probed
        int k = Math.max(-spot.leftCells(), Math.min(spot.rightCells(), Math.round(along)));
        int cx = spot.cx() + Math.round(spot.tx()) * k, cz = spot.cz() + Math.round(spot.tz()) * k;
        float off = (p.x - spot.lineX()) * spot.nx() + (p.z - spot.lineZ()) * spot.nz();
        if (Math.abs(off) > 1.2f || Math.abs(p.y - spot.y()) > 0.55f || !g.vox.solid(cx, spot.y(), cz)
                || !stance(cx + (int)spot.nx(), spot.y(), cz + (int)spot.nz())
                || !stance((int)Math.floor(p.x), spot.y(), (int)Math.floor(p.z))) {
            leave("cover gone");
            return;
        }
        boolean low = !g.vox.solid(cx, spot.y() + 1, cz);
        // The engine applies queued edits after the game tick. Recheck once the new map is readable.
        if (mapVersion != g.vox.navigationRevision || spot.revision() != revision || spot.low() != low) {
            mapVersion = g.vox.navigationRevision;
            int[] run = extent(cx, spot.y(), cz, spot.nx(), spot.nz());
            // Keep slide progress stable when unrelated map edits invalidate navigation.
            // Only re-anchor if damage has severed the original part of the wall.
            int left = run[0] - k, right = run[1] + k;
            if (left >= 0 && right >= 0) {
                spot = new Spot(spot.cx(), spot.cz(), spot.y(), spot.nx(), spot.nz(), low,
                        left, right, spot.lineX(), spot.lineZ(), revision);
            } else {
                spot = new Spot(cx, cz, spot.y(), spot.nx(), spot.nz(), low, run[0], run[1],
                        spot.lineX() + k * spot.tx(), spot.lineZ() + k * spot.tz(), revision);
                along -= k;
            }
            if (leanSide != 0 && corner() != leanSide) leanSide = 0;
        }
    }

    /**
     * Swings round the end on one side (+1 right looking out, -1 left) onto the adjacent face: an inside corner (a wall
     * across the end of the line the body stands on) is preferred, otherwise the outside of the end block itself. False
     * when neither face can be stood at.
     */
    boolean swing(int side) {
        int tix = Math.round(spot.tx()) * side, tiz = Math.round(spot.tz()) * side, nix = Math.round(spot.nx()), niz = Math.round(spot.nz());
        int end = side > 0 ? spot.rightCells() : -spot.leftCells();
        int ex = spot.cx() + Math.round(spot.tx()) * end, ez = spot.cz() + Math.round(spot.tz()) * end, y = spot.y();
        int standX = ex + nix, standZ = ez + niz;
        Spot next = null;
        // inside: the next cell along the standing line is a wall facing back along the line
        if (g.vox.solid(standX + tix, y, standZ + tiz) && stance(standX, y, standZ)) next = face(standX + tix, standZ + tiz, y, -tix, -tiz);
        // outside: round the end block, onto the face that looks the way the slide went
        else if (stance(ex + tix, y, ez + tiz) && stance(standX + tix, y, standZ + tiz)) next = face(ex, ez, y, tix, tiz);
        if (next == null) return false;
        // the view turns with the body, as much as the face turned, so the wall keeps its place on screen
        float turn = (float) Math.IEEEremainder(Math.atan2(next.nx(), next.nz()) - Math.atan2(spot.nx(), spot.nz()), Math.PI * 2);
        camTurn += turn;
        spot = next; leanSide = 0;
        along = (g.player.x - spot.lineX()) * spot.tx() + (g.player.z - spot.lineZ()) * spot.tz();
        corners++;
        g.state.commit("CoverCorner", g.player.id, 0, null, 0, (spot.low() ? "low" : "tall") + (g.vox.solid(standX + tix, y, standZ + tiz) ? " inside" : " outside"));
        return true;
    }
    /** Whether a wall crosses the standing line just past the end on one side (an inside corner). */
    private boolean inside(int side) {
        int end = side > 0 ? spot.rightCells() : -spot.leftCells();
        int x = spot.cx() + Math.round(spot.tx()) * (end + side) + Math.round(spot.nx()), z = spot.cz() + Math.round(spot.tz()) * (end + side) + Math.round(spot.nz());
        return g.vox.solid(x, spot.y(), z);
    }
    /** A cover record for one face of a cell, as the search builds it. */
    private Spot face(int cx, int cz, int y, int nx, int nz) {
        boolean tall = g.vox.solid(cx, y + 1, cz);
        int[] ext = extent(cx, y, cz, nx, nz);
        float r = g.player.radius;
        return new Spot(cx, cz, y, nx, nz, !tall, ext[0], ext[1], cx + 0.5f + nx * (0.5f + r + 0.05f), cz + 0.5f + nz * (0.5f + r + 0.05f), revision);
    }

    /** Destructible geometry changed: the record is checked against the world again at once. */
    public void geometryChanged() { revision++; update(0); }
}
