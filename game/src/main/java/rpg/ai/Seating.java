package rpg.ai;

import static astratto.bridge.AstrattoNative.*;

import rpg.Rpg;

/**
 * A seat is solid: a body walking into it is
 * stopped as by any table. So a person does not walk onto a seat to sit; they walk up to its open side - in front of it,
 * else beside it, else behind it - and are eased down onto it, then held there (the physics' body posed in the seat, as a
 * rider is held in a saddle). Whatever they were sitting for has to keep asking for the seat every moment it wants it: the
 * moment it stops (a new goal, a blow, a fright, a call to work), they get up and step back out to where they came in from.
 */
public final class Seating {
    /** How long sitting down (or getting up) takes, s; how far from the seat's middle its approach is, m. */
    public static final float EASE = rpg.Tuning.f("seating.ease", 0.9f), APPROACH = rpg.Tuning.f("seating.approach", 1.0f);
    /** Howard: the last steps to the seat (m/s), turning his back to it (s), and how near he has to have got on his own feet (m). */
    static final float STEP = rpg.Tuning.f("seating.step", 1.2f), TURN = rpg.Tuning.f("seating.turn", 0.7f), NEAR = rpg.Tuning.f("seating.near", 0.75f);

    private final Rpg g;
    private final Brain brain;
    Seating(Rpg g, Brain brain) { this.g = g; this.brain = brain; }



    /**
     * to a piece of
     * furniture and down on it: true once seated. A chair is drawn out from its table first, the sitter eases down into
     * it and the two go in together to the table; a bench, a stool, an armchair or a settee is simply sat on (a bench's
     * place along it by who sits). Held the same way as any seat: whatever wants it must ask every moment.
     */
    public boolean sitOn(Npc n, rpg.objects.Furniture f) {
        if (f == null || !f.exists() || f.sitter != 0 && f.sitter != n.id
                || g.city!=null && !g.city.life.scenarios.available(f,n)) return false;
        float[] fr = f.front();
        float x = f.x, z = f.z;
        if (f.kind == rpg.objects.Furniture.Kind.BENCH || f.kind == rpg.objects.Furniture.Kind.SOFA) {
            // along a long seat: a place by who sits, away from its ends
            boolean alongX = f.width() >= f.depth();
            float len = alongX ? f.width() : f.depth(), slot = (Math.floorMod(n.id, Math.max(1, (int) len)) + 0.5f) - len / 2f;
            if (alongX) x += slot; else z += slot;
        }
        boolean chair = f.kind == rpg.objects.Furniture.Kind.CHAIR;
        // the sitter sits back from the seat's middle as far as the chair stands out from its table
        float pulled = chair ? f.pull * rpg.objects.Furniture.CHAIR_PULL : 0;
        float sx = x - fr[0] * pulled, sz = z - fr[1] * pulled;
        if (n.seated && n.seatFurniture == f.id) {
            // in: once down, the chair goes back in toward the table with them in it
            if (chair && g.time - n.seatSince > PULL_TIME + settle(n)) { f.pullTarget = TUCKED; moving.add(f); }
            n.seatX = sx; n.seatZ = sz; n.seatHeld = g.time; n.seatYaw = f.yaw(); n.wantYaw = f.yaw();
            return true;
        }
        if (n.seated) stand(n);
        if (n.riseSince >= 0 || refused(n, f)) return false;
        // (0.4.9, gamefixes: people did not pull chairs out and sit on them properly - it glitched, and in some houses
        // looked awful) a chair is come at from its side where there is room, else from behind it a step further back,
        // so the chair drawn out does not come into them; from behind, the sitter steps round the drawn-out chair into
        // the gap between it and the next one and sits from there - never through its back
        float[] in = chair ? chairApproach(f, x, z) : approach(x, f.floor, z, f.yaw());
        if (in != null && f.kind != rpg.objects.Furniture.Kind.STOOL && !chair && (in[0] - x) * fr[0] + (in[1] - z) * fr[1] < -0.5f) in = null;
        if (in == null) { n.lastOutcome = "no way in to the " + f.kind.title.toLowerCase(); return false; }
        if (!brain.goTo(n, in[0], f.floor, in[1], false, 0.4f)) return false;
        // 'as close as I can get' isn't sat down. Nor is having been sent home
        if (Math.hypot(n.x - in[0], n.z - in[1]) > NEAR) { n.seatNo = f.id; n.seatNoUntil = g.time + 60; n.lastOutcome = "can't get to the " + f.kind.title.toLowerCase(); return false; }
        // there: the chair drawn out first (turned to it, hands on its back), then down
        if (chair && f.pull < 0.9f) { f.pullTarget = 1; f.sitter = n.id; moving.add(f); g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = (float) Math.atan2(-(x - n.x), -(z - n.z)); return false; }
        if (trace && Math.hypot(n.x - in[0], n.z - in[1]) > 0.6) System.out.printf("    (seat) %s let sit %.1f m short: %s, home spot %.1f m off, sent off patch %b, goal %s, \"%s\"%n", n.name, Math.hypot(n.x - in[0], n.z - in[1]), n.role, Math.hypot(n.x - n.spawnX, n.z - n.spawnZ), n.offPatch == g.time, n.goal, n.lastOutcome);
        n.seated = true; n.seatFurniture = f.id; f.sitter = n.id;
        n.seatX = sx; n.seatY = f.floor; n.seatZ = sz; n.standX = n.x; n.standZ = n.z;
        // the spot he sits down from: right in front of it, or beside a chair that's up against its table
        float ux = in.length > 2 ? in[2] : in[0] - x, uz = in.length > 2 ? in[3] : in[1] - z, ul = Math.max(0.01f, (float) Math.hypot(ux, uz)); ux /= ul; uz /= ul;
        if (!chair && ux * fr[0] + uz * fr[1] > 0.5f) { ux = fr[0]; uz = fr[1]; }
        float off = chair ? 0.55f : Math.clamp((Math.abs(ux) * f.width() + Math.abs(uz) * f.depth()) / 2 + 0.1f, 0.4f, 0.65f);
        n.seatFrontX = sx + ux * off; n.seatFrontZ = sz + uz * off;
        n.seatYaw = f.yaw(); n.turnFrom = n.yaw; n.seatHeld = n.seatSince = g.time;
        g.ai.desire(n, AiSystem.A_IDLE);
        return true;
    }
    /** How long drawing a chair out takes (s), and how far in it goes with its sitter (a share of the way out). */
    /** How long a seat stays held after it was last asked for (s): a frame or two's grace, not an instant. */
    static final float HELD_SLACK = rpg.Tuning.f("seating.heldSlack", 0.1f);
    public static final float PULL_TIME = rpg.Tuning.f("seating.pull", 0.45f), TUCKED = rpg.Tuning.f("seating.tucked", 0.3f);
    /** The chairs drawn out or going in, or with someone in them. */
    final java.util.Set<rpg.objects.Furniture> moving = new java.util.LinkedHashSet<>();
    /** Each frame: every chair's drawing out and pushing in, eased (a chair let go goes back under its table). */
    void chairs(float dt) {
        // only the chairs on the move (a few at a time), not every piece of furniture in the world
        for (var it = moving.iterator(); it.hasNext(); ) {
            var f = it.next();
            if (f.pull == f.pullTarget && f.sitter == 0 || f.removed) { it.remove(); continue; }
            float step = dt / PULL_TIME;
            f.pull = f.pull < f.pullTarget ? Math.min(f.pullTarget, f.pull + step) : Math.max(f.pullTarget, f.pull - step);
            if (f.sitter != 0 && !(g.actor(f.sitter) instanceof Npc s && s.seatFurniture == f.id) && f.pull >= 0.99f) { f.sitter = 0; f.pullTarget = 0; }
        }
    }

    /** Howard: off it the hard way. He's falling already, so no getting up nicely, and the seat's anybody's. */
    void drop(Npc n) {
        if (n.riseSince >= 0) { n.riseSince = -1; n.seatFrontX = n.seatFrontZ = Float.NaN; }
        if (!n.seated && n.seatFurniture == 0) return;
        n.seated = n.seatDown = false; n.seatX = n.seatFrontX = n.seatFrontZ = Float.NaN; release(n);
    }
    private void release(Npc n) {
        // a chair goes out again as they rise, and back in under the table once they are clear of it
        if (n.seatFurniture != 0 && g.objects.get(n.seatFurniture) instanceof rpg.objects.Furniture f) {
            if (f.kind == rpg.objects.Furniture.Kind.CHAIR) { f.pullTarget = 1; moving.add(f); } else f.sitter = 0;
        }
        n.seatFurniture = 0;
    }
    /** Says who sat from where, and who got them up again. For the seat check. */
    public static boolean trace;
    /** Up from the seat and back out to where they came in from (nothing when they are not sitting). */
    public void stand(Npc n) {
        if (!n.seated) return;
        if (trace && g.time - n.seatSince < 3) System.out.printf("    (seat) %s up again after %.2f s, last asked %.2f s ago, goal %s, \"%s\", by %s%n", n.name, g.time - n.seatSince, g.time - n.seatHeld, n.goal, n.lastOutcome,
                StackWalker.getInstance().walk(w -> w.skip(1).limit(4).map(e -> e.getMethodName() + ":" + e.getLineNumber()).toList()));
        n.seated = false; release(n);
        if (!Float.isFinite(n.seatX)) return;
        // up and out the way they came in, eased (round the chair's side first when they came from behind it) -
        // the body no longer jumped from the seat to where it had stood
        double t = g.time - n.seatSince; n.riseDown = t >= steps(n) / STEP + TURN; n.riseLeft = (float) Math.min(steps(n), t * STEP);
        n.riseFromX = n.x; n.riseFromZ = n.z; n.riseY = n.seatY; n.riseSince = g.time;
        n.seatX = Float.NaN;
        if (!n.alive || n.reacting || n.cs.staggered > 0) finishRise(n);
    }
    /** The rise done: on their feet where they came in from, out of the seat's pose. */
    private void finishRise(Npc n) {
        boolean stale = !n.alive || n.reacting || Math.hypot(n.x - n.standX, n.z - n.standZ) > 1.2;
        n.riseSince = -1;
        n.seatFrontX = n.seatFrontZ = Float.NaN;
        // a rise left over (the body was off-stage, or moved on since) is not finished by a jump back to where it began
        if (!stale) g.teleport(n, n.standX, n.riseY, n.standZ);
        // out of the pose the seat held them in (a stance-only input leaves a body posed - frozen where it stood)
        if (n.body != 0) g.game.commands().moverInput(n.body, 0, 0, 0, 0, AiSystem.NPC_ACCEL, 0);
    }
    /** Couldn't get to that one, so he's not trying it again for a bit. */
    public boolean refused(Npc n, rpg.objects.Furniture f) { return n.seatNo == f.id && g.time < n.seatNoUntil; }
    /** How far it is on foot from where he came in to the spot he sits down from. */
    private static float steps(Npc n) { return Float.isFinite(n.seatFrontX) ? (float) Math.hypot(n.seatFrontX - n.standX, n.seatFrontZ - n.standZ) : 0; }
    /** From standing there to sat down, all of it (s). */
    static float settle(Npc n) { return steps(n) / STEP + TURN + EASE; }
    /** On foot between the two, this far along, facing the way he's going. */
    private void walk(Npc n, float along, float y, boolean out) {
        float len = steps(n), k = len < 0.01f ? 1 : Math.clamp(along / len, 0, 1), dx = len < 0.01f ? 0 : (n.seatFrontX - n.standX) / len, dz = len < 0.01f ? 0 : (n.seatFrontZ - n.standZ) / len, s = out ? -STEP : STEP;
        put(n, n.standX + (n.seatFrontX - n.standX) * k, y, n.standZ + (n.seatFrontZ - n.standZ) * k, dx * s, dz * s);
        if (len > 0.15f) n.turnFrom = n.wantYaw = (float) Math.atan2(-dx * s, -dz * s);
    }
    private void put(Npc n, float x, float y, float z, float vx, float vz) {
        n.x = x; n.y = y; n.z = z; n.vx = vx; n.vz = vz;
        if (n.body == 0) return;
        g.game.commands().moverPlace(n.body, x, y, z, vx, 0, vz);
        g.game.commands().moverInput(n.body, 0, 0, 0, 0, AiSystem.NPC_ACCEL, MOVER_POSED);
    }
    /** Round on his feet, not on a turntable. */
    private static void turning(Npc n, float from, float to, double k) { n.wantYaw = from + rpg.actor.Actor.wrap(to - from) * ease(k); }
    private static float ease(double k) { float c = (float) Math.clamp(k, 0, 1); return c * c * (3 - 2 * c); }

    /**
     * Each frame after a person's behaviour has run: a seat nobody asked for this frame is got up from; one still wanted
     * has its sitter walk the last steps, turn his back to it and sit. Getting up is that backwards.
     */
    void hold(Npc n) {
        if (n.riseSince >= 0) {
            n.seatDown = false;
            if (n.seated || !n.alive || n.reacting || n.cs.staggered > 0) { finishRise(n); return; }
            double t = g.time - n.riseSince;
            if (n.riseDown && t < EASE) { float k = ease(t / EASE); put(n, n.riseFromX + (n.seatFrontX - n.riseFromX) * k, n.riseY, n.riseFromZ + (n.seatFrontZ - n.riseFromZ) * k, 0, 0); return; }
            // up, round to the way he's going, then off
            float turn = n.riseDown && steps(n) > 0.15f ? TURN : 0;
            if (n.riseDown && t < EASE + turn) { turning(n, n.seatYaw, (float) Math.atan2(n.seatFrontX - n.standX, n.seatFrontZ - n.standZ) , (t - EASE) / turn); put(n, n.seatFrontX, n.riseY, n.seatFrontZ, 0, 0); return; }
            float left = (n.riseDown ? steps(n) : n.riseLeft) - (float) (t - (n.riseDown ? EASE + turn : 0)) * STEP;
            if (left <= 0) { finishRise(n); return; }
            walk(n, left, n.riseY, true); return;
        }
        if (!n.seated || !Float.isFinite(n.seatX)) return;
        if (n.seatHeld < g.time - HELD_SLACK || n.reacting || !n.alive || n.cs.staggered > 0) { stand(n); return; }
        double t = g.time - n.seatSince, w = steps(n) / STEP;
        n.seatDown = t >= w + TURN;
        if (t < w) { walk(n, (float) t * STEP, n.seatY, false); return; }
        turning(n, n.turnFrom, n.seatYaw, (t - w) / TURN);
        float k = ease((t - w - TURN) / EASE);
        put(n, n.seatFrontX + (n.seatX - n.seatFrontX) * k, n.seatY, n.seatFrontZ + (n.seatZ - n.seatFrontZ) * k, 0, 0);
    }

    /**
     * Where to stand to draw a chair out and sit in it: beside it where a side is open (the side away from any
     * neighbour's sitter first), else behind it - a little further back than its drawn-out reach - with the step round
     * to the side it will be sat from: {x, z} or {x, z, via dx, via dz} (the via relative to the seat); null if boxed in.
     */
    float[] chairApproach(rpg.objects.Furniture f, float x, float z) {
        float[] fr = f.front();
        float lx = -fr[1], lz = fr[0];
        int fy = (int) Math.floor(f.floor + 0.05f);
        for (float side : new float[]{1, -1}) {
            float ax = x + lx * side * APPROACH, az = z + lz * side * APPROACH;
            if (open((int) Math.floor(ax), fy, (int) Math.floor(az)) && !chairAt(ax, az, f)) return new float[]{ax, az};
        }
        float back = APPROACH + rpg.objects.Furniture.CHAIR_PULL * 0.6f;
        float bx = x - fr[0] * back, bz = z - fr[1] * back;
        if (!open((int) Math.floor(bx), fy, (int) Math.floor(bz))) return approach(x, f.floor, z, f.yaw());
        // the side to step round to: the one whose neighbour is not sat in (else the first)
        float side = 1;
        for (float sd : new float[]{1, -1}) { rpg.objects.Furniture nb = chairNear(x + lx * sd, z + lz * sd, f); if (nb == null || nb.sitter == 0) { side = sd; break; } }
        return new float[]{bx, bz, lx * side * VIA, lz * side * VIA};
    }
    /** How far to the side of a chair a sitter coming from behind it steps before sitting (m): between it and the next. */
    static final float VIA = rpg.Tuning.f("seating.via", 0.62f);
    private boolean open(int cx, int fy, int cz) { return !g.vox.solid(cx, fy, cz) && !g.vox.solid(cx, fy + 1, cz) && g.vox.solid(cx, fy - 1, cz); }
    private boolean chairAt(float x, float z, rpg.objects.Furniture not) { return chairNear(x, z, not) != null; }
    private rpg.objects.Furniture chairNear(float x, float z, rpg.objects.Furniture not) {
        for (var o : g.objects.furniture) if (o != not && !o.removed && Math.abs(o.x - x) < 0.6f && Math.abs(o.z - z) < 0.6f && Math.abs(o.floor - not.floor) < 0.5f) return o;
        return null;
    }

    /** Where to come at a seat from, whatever sort it is. */
    public float[] beside(rpg.objects.Furniture f) { return f.kind == rpg.objects.Furniture.Kind.CHAIR ? chairApproach(f, f.x, f.z) : approach(f.x, f.floor, f.z, f.yaw()); }
    /** The open side of a seat to sit down from: in front, then either side, then behind; null when it is boxed in. */
    public float[] approach(float x, float floorY, float z, float yaw) {
        float fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw);
        float[][] ways = {{fx, fz}, {-fz, fx}, {fz, -fx}, {-fx, -fz}};
        int fy = (int) Math.floor(floorY + 0.05f);
        for (float[] w : ways) {
            int cx = (int) Math.floor(x + w[0] * APPROACH), cz = (int) Math.floor(z + w[1] * APPROACH);
            if (g.vox.solid(cx, fy, cz) || g.vox.solid(cx, fy + 1, cz) || !g.vox.solid(cx, fy - 1, cz)) continue;
            return new float[]{cx + 0.5f, cz + 0.5f};
        }
        return null;
    }
}
