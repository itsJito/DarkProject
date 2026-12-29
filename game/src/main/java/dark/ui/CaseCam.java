package dark.ui;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.PlayerController;
import rpg.interact.WorldObject;
import rpg.objects.Corpse;

/** Swings the camera round so you can see yourself, or yourself and the box you're in, on the left while the case is on the right. */
public final class CaseCam {
    private final Rpg g; private WorldObject box; private boolean on; private double holdTill = -1;
    private float k, at, to, room, most, side; private double tight = -1; private boolean wide; public float turn;
    /** Where in the picture he belongs, 0 to 1 across, and the picture's shape. The case knows how much room it left him. */
    public float mid = .37f, aspect = 16 / 9f; private float across = .37f;
    public CaseCam(Rpg g) { this.g = g; g.staged = this::place; }
    public boolean showing() { return k > .001f; }
    /** You're goin' in a box: get round the side of him before the lid's up. */
    public void onto(WorldObject f) { box = f; holdTill = g.time + 1.6; start(); }
    public void update(boolean open, WorldObject f, boolean panel, float dt, boolean calm) {
        // box panel's up: he slides over so he's still in the shot
        wide = panel; side = calm ? wide ? 1 : 0 : side + ((wide ? 1 : 0) - side) * Math.min(1, dt * 7);
        across = calm || k == 0 ? mid : across + (mid - across) * Math.min(1, dt * 7);
        boolean want = g.player.alive && !g.player.reacting && g.player.riding == 0 && (open || g.time < holdTill);
        if (open) holdTill = -1;
        kneel(want && open && f instanceof Corpse c ? c : null, dt);
        if (want && (!on || open && f != box)) { box = f != null || open ? f : box; start(); }
        if (!want) on = false; else keepOut(dt);
        k = calm ? on ? 1 : 0 : Math.clamp(k + (on ? dt / .32f : -dt / .22f), 0, 1);
        if (k == 0) { box = null; turn = 0; holdTill = -1; }
    }
    private long down;
    /** Goin' through somebody: get down there and use your hands. Up again when you're done. */
    private void kneel(Corpse c, float dt) {
        var p = g.player; if (c == null) { if (down != 0 && p.tending == down) p.tending = 0; down = 0; return; }
        float dx = c.x - p.x, dz = c.z - p.z, d = Math.max(.01f, (float) Math.hypot(dx, dz)), out = Math.min(d, .6f), pat = .09f * (float) Math.sin(g.time * 1.7);
        down = p.tending = c.id; p.tendStyle = Actor.TEND_SIT; p.tendX = p.x + dx / d * out - dz / d * pat; p.tendZ = p.z + dz / d * out + dx / d * pat; p.tendY = p.y + .3f + .03f * (float) Math.sin(g.time * 3.1);
        p.yaw += Actor.wrap((float) Math.atan2(-dx, -dz) - p.yaw) * Math.min(1, dt * 9);
    }
    /** Round him we go, lookin' for the spot with the most room. In front if he's got his pockets out, off his shoulder if it's a box. */
    private void start() {
        on = true; turn = 0; var p = g.player; float best = -9; boolean b = box != null; float far = b ? 3.5f : 3.2f;
        float base = box instanceof Corpse ? (float) Math.atan2(p.x - box.x, p.z - box.z) : b ? p.yaw : p.yaw + (float) Math.PI; float was = at;
        for (int i = 0; i < 24; i++) {
            float off = (float) (i * Math.PI / 12 - Math.PI), a = base + off, r = room(a, far);
            float like = b ? Math.abs(Math.abs(off) - 1.15f) : Math.abs(off - .35f), s = Math.min(r, far) * 1.4f - like;
            if (!b && g.vox.ray(p.x, p.y + .5f, p.z, (float) Math.sin(a), 0, (float) Math.cos(a), r, false).hit) s -= .9f;   // over a counter's fine, it just hides his legs
            if (box instanceof Corpse) s = Math.min(r, 2.6f) * 1.4f - like * 2.2f - (off < 0 ? 1.5f : 0);   // the dead one on his right, or his own back's in the way
            if (s > best) { best = s; to = a; room = r; }
        }
        room = most = Math.clamp(room - .25f, 1.1f, far); tight = -1; at = k > .5f ? was : to;   // already lookin' at him? Walk round, don't jump
    }
    /** Doors shut and people walk in front. Every frame: come in closer, and if that ain't enough go stand somewhere else. */
    private void keepOut(float dt) {
        at += Actor.wrap(to - at) * Math.min(1, dt * 6); float r = room(at + turn, most) - .25f, far = Math.clamp(r, .7f, most);
        room = far < room ? far : room + (far - room) * Math.min(1, dt * 4);
        if (r > 1.7f || r > most - .1f || turn != 0) tight = -1; else if (tight < 0) tight = g.time; else if (g.time - tight > .25) { start(); tight = g.time + 2; }
    }
    /** How far you can back off that way before a wall, a wardrobe or somebody's in the shot. */
    private float room(float a, float far) {
        var p = g.player; float dx = (float) Math.sin(a), dz = (float) Math.cos(a), r = far + .25f;
        for (float up : box != null ? new float[]{.4f, 1, 1.6f} : new float[]{1.25f, 1.6f}) { var h = g.vox.ray(p.x, p.y + up, p.z, dx, 0, dz, r, false); if (h.hit) r = Math.min(r, h.dist); }
        for (var n : g.npcs) if (n.alive && n.loaded && n.distTo(p) < r + .5f) { float t = (n.x - p.x) * dx + (n.z - p.z) * dz; if (t > .2f && Math.hypot(n.x - p.x - dx * t, n.z - p.z - dz * t) < .8) r = Math.min(r, t - .3f); }
        return r;
    }
    /** A lamp off his shoulder so you can see him at night. Null when the case is shut. */
    public float[] lamp() {
        if (k <= 0) return null; var p = g.player; float a = at + turn + .7f, d = Math.min(1.7f, room);
        return new float[]{p.x + (float) Math.sin(a) * d, p.y + 1.9f, p.z + (float) Math.cos(a) * d, k};
    }
    /** Last word on where the camera is, after the shoulder's had its say. */
    private void place(PlayerController c) {
        if (k <= 0) return; var p = g.player; float e = k * k * (3 - 2 * k), px = p.x, pz = p.z, py = p.y;
        if (box != null) { px += (box.x - px) * (.45f - .3f * side); pz += (box.z - pz) * (.45f - .3f * side); }
        float a1 = at + turn, d1 = room, y1 = py + (box != null ? 1.75f : 1.32f);
        float a0 = (float) Math.atan2(c.cx - p.x, c.cz - p.z), d0 = (float) Math.hypot(c.cx - p.x, c.cz - p.z), y0 = c.cy;
        float a = a0 + Actor.wrap(a1 - a0) * e, d = d0 + (d1 - d0) * e, mx = p.x + (px - p.x) * e, mz = p.z + (pz - p.z) * e;
        // look past him to the right so he lands on the left
        float yaw0 = (float) Math.atan2(-c.fx, -c.fz), pitch0 = (float) Math.asin(Math.clamp(c.fy, -1, 1)), x = mx + (float) Math.sin(a) * d, z = mz + (float) Math.cos(a) * d, y = y0 + (y1 - y0) * e;
        float aim = (float) Math.atan2(x - mx, z - mz) - (float) Math.atan((1 - 2 * across) * .7f * aspect), look = py + (box != null ? .75f : .98f), pitch1 = (float) Math.atan2(look - y, d);
        float yaw = yaw0 + Actor.wrap(aim - yaw0) * e, pitch = pitch0 + (pitch1 - pitch0) * e, cp = (float) Math.cos(pitch);
        c.cx = x; c.cy = y; c.cz = z; c.fx = (float) -Math.sin(yaw) * cp; c.fy = (float) Math.sin(pitch); c.fz = (float) -Math.cos(yaw) * cp;
        c.aimYaw = p.yaw; c.aimPitch = box != null ? -.45f : 0;
    }
}
