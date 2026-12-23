package rpg;

import static astratto.bridge.AstrattoNative.*;

import astratto.bridge.Snapshots;
import rpg.actor.Actor;
import rpg.actor.PlayerController;

/**
 * The player's death. Only a committed lethal blow starts it. The body falls as a ragdoll for 1.25 seconds,
 * the camera settling off the shoulder onto the body and whoever killed them; then the frame freezes and drains to black
 * and white over half a second; DEAD holds for 1.5 seconds; and only then is the recovery destination loaded
 * (dark.life.Recovery: custody first, then a valid safehouse, then the hospital). The timings are presentation time:
 * the world's simulation is suspended through the freeze and the splash. With reduced motion the same beats play as a
 * steady fade with the word.
 */
public final class PlayerDeath {
    /** The presentation beats (defaults): the ragdoll, the freeze into monochrome, the DEAD splash. */
    public static final float RAGDOLL = 1.25f, FREEZE = 0.5f, SPLASH = 1.5f, TOTAL = RAGDOLL + FREEZE + SPLASH;

    private final Rpg g;
    public boolean active;
    /** Kept for the gallery: the splash is held until proceed is called by hand. */
    public boolean manual;
    /** Presentation seconds since the lethal blow (the interface's clock, not the world's). */
    private float t;
    /** Whether the frame loop is feeding the presentation clock (otherwise each world tick does: a run with no window). */
    private boolean driven;
    /** Who killed them (0: nobody - a fall, a wound), their name as it was, and the body's ragdoll. */
    public long killer, ragdoll;
    public String killerName;
    private float camX, camY, camZ, lookX, lookY, lookZ;
    private boolean camSet;
    private float orbit0;

    public PlayerDeath(Rpg g) { this.g = g; }

    public float elapsed() { return active ? t : 0; }
    /** Whether the frame is frozen (the freeze and the splash): the world neither moves nor is drawn moving. */
    public boolean frozen() { return active && t >= RAGDOLL; }
    /** Whether DEAD is on the screen. */
    public boolean splash() { return active && t >= RAGDOLL + FREEZE; }
    /** Kept for callers that wait for the end of the presentation. */
    public boolean choosing() { return active && t >= TOTAL; }

    /** The frame loop's real seconds (Main): the presentation runs on them while the world is held still. */
    public void present(float realDt) {
        if (!active) return;
        driven = true;
        advance(realDt);
    }

    /** The death: the body handed to Sydney, the killer remembered, the camera's path begun. */
    public void start(Actor by) { start(by, null); }
    public void start(Actor by, rpg.combat.CombatSystem.Pellet pellet) {
        var p = g.player;
        active = true;
        t = 0;
        killer = by == null || by == p ? 0 : by.id;
        killerName = by == null || by == p ? null : by.name;
        camSet = false;
        bearingAt = -9;
        bearing = 0.45f;
        boolean existing = g.reactions.died(p);
        ragdoll = existing ? p.ragdoll : g.game.reserve(KIND_RAGDOLL);
        p.ragdoll = 0;
        boolean posed = p.posePts != null && g.time - p.poseAt < 0.5;
        if (!existing) g.game.commands().ragdollCreate(ragdoll, 1, SYDNEY_HUMAN, RAGDOLL_ACTIVE | (posed ? 0 : RAGDOLL_STAND), p.x, p.y, p.z, p.yaw, 0, 0, 0);
        if (!existing && posed) g.game.commands().ragdollPose(ragdoll, p.vx, 0, p.vz, p.posePts);
        g.game.commands().ragdollControl(ragdoll, CONTROL_DIE, 1);
        g.ai.afloat(p,ragdoll,p.x,p.z);   // water takes the body as it takes anyone's
        if (by != null && by != p) {
            float dx = p.x - by.x, dz = p.z - by.z, l = Math.max(0.01f, (float) Math.hypot(dx, dz));
            if (pellet != null) pellet.apply(g, p, ragdoll);
            else g.game.commands().ragdollHit(ragdoll, RD_NECK, dx / l, 0.2f, dz / l, 110, 30);
        }
        // the death music (Asset Queue: deathmusic) over the fall, the freeze and the splash
        if (g.sfx != null) g.sfx.ui("deathmusic", 0.9f);
    }

    /** The world's clock through the death: real time while the body falls, then held still. */
    public float timeScale() { return frozen() ? 0 : 1; }

    /** How far the colour has drained (0 .. 1): none while the body falls, all of it over the freeze. */
    public float grade() { return active ? smooth((t - RAGDOLL) / FREEZE) : 0; }

    /** A brief red flash at the blow itself. */
    public float flash() { return active ? Math.max(0, 0.35f - t) * 1.6f : 0; }

    private static float smooth(float t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }

    /** Where the body lies (the ragdoll's middle), or where the player stood. */
    public float[] body() {
        Snapshots.Ragdoll rd = ragdoll != 0 ? g.lastBodies.ragdoll(ragdoll) : null;
        return rd != null ? new float[]{rd.comX, rd.comY, rd.comZ} : new float[]{g.player.x, g.player.y + 0.3f, g.player.z};
    }

    /** The camera's chosen bearing round the body (radians from the line body -> killer), and when it was last chosen. */
    private float bearing;
    private double bearingAt = -9;

    /**
     * The death camera: from where the shoulder camera was, it eases round to stand off the body - the body in the
     * foreground, the killer beyond it, both in frame - and creeps in through the five seconds, following the killer if
     * they walk off. The bearing round the body is chosen (and re-chosen every half second) so that nothing stands
     * between the eye and the body or the killer: behind and to one side first, then further round. With nobody to
     * blame it rises slowly over the body.
     */
    public void camera(PlayerController c) {
        float[] b = body();
        Actor k = killer != 0 ? g.actor(killer) : null;
        // the body is the subject: the killer shares the frame only when close enough to read beside it
        if (k != null && Math.hypot(k.x - b[0], k.z - b[2]) > 12) k = null;
        if (frozen() && camSet) { c.cx = camX; c.cy = camY; c.cz = camZ; float dx = lookX - camX, dy = lookY - camY, dz = lookZ - camZ, l = Math.max(1e-3f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz)); c.fx = dx / l; c.fy = dy / l; c.fz = dz / l; return; }
        float t = elapsed(), u = smooth(Math.min(1, t / RAGDOLL));
        float tx, ty, tz, px, py, pz;
        if (k != null) {
            float kx = k.x, ky = k.y + 1.2f, kz = k.z;
            float dx = kx - b[0], dz = kz - b[2], l = Math.max(0.5f, (float) Math.hypot(dx, dz));
            float base = (float) Math.atan2(dx, dz);
            float dist = 3.6f - 0.8f * u, up = 2.1f - 0.4f * u;
            if (g.time - bearingAt > 0.5) {
                // candidates: behind the body (from the killer), a little to either side, then further round
                float[] tries = {0.45f, -0.45f, 0.8f, -0.8f, 0.2f, -0.2f, 1.2f, -1.2f, 1.6f, -1.6f, 2.1f, -2.1f};
                float best = bearing;
                for (float a : tries) {
                    float ang = base + (float) Math.PI + a;
                    float cx = b[0] + (float) Math.sin(ang) * dist, cy = b[1] + up, cz = b[2] + (float) Math.cos(ang) * dist;
                    if (g.vox.clear(cx, cy, cz, b[0], b[1] + 0.3f, b[2]) && g.vox.clear(cx, cy, cz, kx, ky, kz) && !g.vox.solid((int) Math.floor(cx), (int) Math.floor(cy), (int) Math.floor(cz))) { best = a; break; }
                }
                if (bearingAt < 0 || Math.abs(best - bearing) > 0.01f) bearing = best;
                bearingAt = g.time;
            }
            float ang = base + (float) Math.PI + bearing;
            px = b[0] + (float) Math.sin(ang) * dist; py = b[1] + up; pz = b[2] + (float) Math.cos(ang) * dist;
            // looking past the body to the killer: the body low in the frame, the killer above the middle
            // Let the focus settle back onto the fallen player before the freeze.
            float w = Math.min(.44f, 1.65f / l) * (1 - .24f * u);
            tx = b[0] + dx * w; ty = b[1] + (ky - b[1]) * (.48f - .20f * u); tz = b[2] + dz * w;
        } else {
            // from where the shoulder camera was, drifting slowly round and up over the body
            if (!camSet) orbit0 = (float) Math.atan2(c.cx - b[0], c.cz - b[2]);
            float a = orbit0 + (float) (t * 0.35);
            tx = b[0]; ty = b[1]; tz = b[2];
            px = b[0] + (float) Math.sin(a) * 2.4f; py = b[1] + 2.2f + 0.8f * u; pz = b[2] + (float) Math.cos(a) * 2.4f;
        }
        // never inside a wall: pulled in toward the body along the line from it
        if (!g.vox.clear(b[0], b[1] + 0.8f, b[2], px, py, pz)) {
            float dx = px - b[0], dy = py - b[1] - 0.8f, dz = pz - b[2], l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            var hit = g.vox.ray(b[0], b[1] + 0.8f, b[2], dx / l, dy / l, dz / l, l, false);
            float keep = hit.hit ? Math.max(0.4f, hit.dist - 0.25f) / l : 1;
            px = b[0] + dx * keep; py = b[1] + 0.8f + dy * keep; pz = b[2] + dz * keep;
        }
        if (!camSet) { camX = c.cx; camY = c.cy; camZ = c.cz; lookX = c.cx + c.fx * 4; lookY = c.cy + c.fy * 4; lookZ = c.cz + c.fz * 4; camSet = true; }
        float e = Math.min(1, (float) g.lastDt * 2.2f);
        camX += (px - camX) * e; camY += (py - camY) * e; camZ += (pz - camZ) * e;
        lookX += (tx - lookX) * e * 1.4f; lookY += (ty - lookY) * e * 1.4f; lookZ += (tz - lookZ) * e * 1.4f;
        float dx = lookX - camX, dy = lookY - camY, dz = lookZ - camZ, l = Math.max(1e-3f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
        c.cx = camX; c.cy = camY; c.cz = camZ; c.fx = dx / l; c.fy = dy / l; c.fz = dz / l;
    }

    /** Each world tick: with no frame loop feeding the clock (a run without a window) the tick's own seconds do. */
    public void update() {
        if (active && !driven) advance(Math.max(1 / 60f, (float) g.lastDt));
    }

    private void advance(float dt) {
        var rd = ragdoll == 0 ? null : g.lastBodies.ragdoll(ragdoll);
        if (rd != null && g.fluids.ocean((int)Math.floor(rd.comX),(int)Math.floor(rd.comZ)))
            g.ai.afloat(g.player,ragdoll,rd.comX,rd.comZ);
        t += Math.min(0.1f, dt);
        if (t >= TOTAL && !manual) proceed();
    }

    /** The end of the presentation: the losses once, then the recovery destination is loaded. */
    public void proceed() {
        if (!active) return;
        if (ragdoll != 0) { g.game.commands().ragdollControl(ragdoll, CONTROL_RELEASE, 0); g.game.commands().release(ragdoll); ragdoll = 0; }
        active = false;
        driven = false;
        g.city.recovery.playerProceed();
    }
}
