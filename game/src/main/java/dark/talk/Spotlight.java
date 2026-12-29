package dark.talk;

import dark.City;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.render.Faces;

/**
 * Hoodie, you was right, it wasn't the jokes. Ten people talkin' at one size and you catch nobody. So one conversation gets the street:
 * it starts when you're walkin' up, holds its punchline till you're close, and everybody else talks with their hands.
 */
public final class Spotlight {
    /** Where the punchline ought to catch you, how close they start if you're just standin' there, and how far off a bubble's any use (m). */
    static final float LAND = 5, STOOD = 10, FAR = 20;
    /** Dead air before a punchline, and the most they'll stretch it for somebody still walkin' up (s). */
    static final double BEAT = .6, STRETCH = 2;
    /** About how long a bit runs before its last line (s). */
    static final float RUNUP = 6.5f;

    private final Rpg g; private final City city; private final Banter talk;
    /** The one you're supposed to notice. */
    Banter.Chat on;
    private boolean grave; private double parted, vAt = -1; private float px, pz, vx, vz;
    /** For the checks: how many got the street, how many you walked out on, how many moved over for you. */
    public int shown, left, moved; public final List<String> punches = new ArrayList<>();
    /** For the checks: the street the way it was, everybody readable at once, so there's a before to put next to the after. */
    public static boolean off;

    Spotlight(Rpg g, City city, Banter talk) { this.g = g; this.city = city; this.talk = talk; }

    // ------------------------------------------------------------------ who gets it
    /** How fast you're closin' on that spot (m/s). Under zero you're leavin'. */
    private float closing(float x, float z) { var p = g.player; float dx = x - p.x, dz = z - p.z, d = Math.max(.1f, (float) Math.hypot(dx, dz)); return (vx * dx + vz * dz) / d; }
    /** Worth starting for you right now? Zero is no. Both faces, nothin' in the way, and time enough to hear it. */
    public float worth(Npc a, Npc b) {
        var p = g.player; if (!p.alive || city.story.stage.on() || talk.scene.talking()) return 0; float mx = (a.x + b.x) / 2, mz = (a.z + b.z) / 2, d = (float) Math.hypot(mx - p.x, mz - p.z), v = closing(mx, mz); if (off) return d < Banter.HEAR ? 1 : 0;
        if (v < -.6f || d > Math.clamp(LAND + v * RUNUP, STOOD, FAR) || d < 1.5f || Math.abs(a.y - p.y) > 2.5f || !sees(a) || !sees(b) || under(a) != under(p) || under(b) != under(p)) return 0;
        // stood in a line with you, all you'd get is the back of somebody's head
        float dx = b.x - a.x, dz = b.z - a.z, l = Math.max(.1f, (float) Math.hypot(dx, dz)), square = Math.abs((p.x - mx) * dz - (p.z - mz) * dx) / (l * d); if (square < .3f) return 0;
        float ahead = (float) ((mx - p.x) * -Math.sin(g.controller.camYaw) + (mz - p.z) * -Math.cos(g.controller.camYaw)) / d;
        return 10 - .5f * Math.abs(d - 7) + 3 * square + 4 * ahead + (ahead < .3f ? -6 : 0);
    }
    /** I had two people in the restaurant gettin' the whole street through a window, and him outside starin' at a brick wall. Same side of the roof or it don't count. */
    private boolean under(Actor a) { return g.vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.eyeY() + 1), (int) Math.floor(a.z)) <= .5f; }
    private static boolean hands(Npc n) { return n.duty == null || n.duty.idle; }
    private boolean sees(Npc n) { var p = g.player; return g.vox.sight(p.x, p.eyeY(), p.z, n.x, n.eyeY(), n.z); }
    /** A new one, or one that's got its punchline left. Hands it over if the street's free. */
    void offer(Banter.Chat c) { if (on == null && worth(c.a, c.b) > 0) take(c, false); }
    void take(Banter.Chat c, boolean grave) { if (on != c) shown++; on = c; this.grave = grave; }
    void swapped(Banter.Chat was, Banter.Chat now) { if (on == was) on = now; }
    void over(Banter.Chat c) { if (on == c) { on = null; grave = false; } }
    public boolean featured(Npc n) { return on != null && (on.a == n || on.b == n); }
    /** Talkin', but it ain't their turn to be read. Hands only. */
    public boolean muted(Npc n) { return !off && !featured(n) && talk.inChat(n) && !talk.scene.has(n); }
    /** Somebody else has the street, so this one's small print. */
    public boolean dim(Npc n) { return !off && on != null && !featured(n) && !talk.scene.has(n); }

    // ------------------------------------------------------------------ timin'
    /** Up long enough to read and not a second more. The punchline gets to sit there a little. */
    static double hold(Npc n, boolean punch) { double typed = n.speechTrack == null ? 2 : n.speechTrack.duration() - .65; return n.speechUntil = n.speechAt + Math.max(2.5, typed + (punch ? 1.5 : .55)); }
    /** You're still walkin' up: let it hang. */
    boolean stall(Banter.Chat c) {
        if (off || on != c || grave || c.stalled >= STRETCH) return false; float mx = (c.a.x + c.b.x) / 2, mz = (c.a.z + c.b.z) / 2;
        if (Math.hypot(mx - g.player.x, mz - g.player.z) < LAND + 1.5 || closing(mx, mz) < .6f) return false;
        c.stalled += .1; c.next = g.time + .1; return true;
    }
    /** Nobody moves, nobody talks. That's the joke loadin'. */
    void hush(Banter.Chat c) { for (Npc n : new Npc[]{c.a, c.b}) { n.reply = null; n.habit = null; n.habitNext = Math.max(n.habitNext, g.time + 5); away.remove(n.id); } }
    /** You walked off in the middle of it. */
    boolean walkedOut(Banter.Chat c) { if (off || on != c || grave) return false; float mx = (c.a.x + c.b.x) / 2, mz = (c.a.z + c.b.z) / 2; double d = Math.hypot(mx - g.player.x, mz - g.player.z); return d > FAR || d > 11 && closing(mx, mz) < -1; }

    // ------------------------------------------------------------------ eyes and hands
    private final Map<Long, Double> away = new HashMap<>();
    private record Later(Npc n, Npc at, double when, Npc.Reply reply, Faces.Mood mood, boolean back) {}
    private final List<Later> later = new ArrayList<>();
    /** He looks off while he's findin' the words and comes back to you when he's done. The other one's listenin', so he looks right at him. */
    void speaks(Npc who, Npc to, boolean punch) {
        double typed = who.speechTrack == null ? 2 : who.speechTrack.duration() - .65; away.remove(to.id); if (punch && on != null && (on.a == who || on.b == who)) punches.add(who.speech); if (off) return;
        if (punch) away.remove(who.id); else away.put(who.id, g.time + typed * (.45 + .2 * g.roll(who.id, (long) (g.time * 10))));
        // never both at once: he's a beat behind, and half the time he don't do nothin'
        if (!punch && typed > 1.2 && g.roll(to.id, (long) (g.time * 10)) < .6) later.add(new Later(to, who, g.time + typed * (.4 + .4 * g.roll(to.id * 3, (long) (g.time * 10))), g.roll(to.id * 7, (long) g.time) < .7 ? Npc.Reply.NOD : Npc.Reply.SHRUG, null, false));
    }
    /** The laugh's in the body. These faces are eight pixels. */
    void lands(Npc who, Npc to, boolean friends) {
        double typed = who.speechTrack == null ? 1 : who.speechTrack.duration() - .65, r = g.roll(to.id, (long) (g.time * 10));
        Npc.Reply how = friends ? r < .5 && !rpg.item.Items.drink(to.inHand) ? Npc.Reply.DOUBLE : r < .75 ? Npc.Reply.LAUGH : Npc.Reply.WAVEOFF : r < .4 ? Npc.Reply.BACKOFF : r < .7 ? Npc.Reply.TURNAWAY : Npc.Reply.WAVEOFF;
        later.add(new Later(to, who, g.time + typed + .2 + .2 * g.roll(to.id * 5, (long) g.time) + 1.3 * dark.life.Intoxication.loose(to) /* David, three drinks in and he gets it a second later. Simon */, how, friends ? Faces.Mood.LAUGHING : (to.id & 1) == 0 ? Faces.Mood.DISGUSTED : Faces.Mood.SUSPICIOUS, how == Npc.Reply.BACKOFF));
    }
    /** Where the head's turned, or NaN: leave it be. */
    public float eyes(Npc n) {
        if (g.time >= away.getOrDefault(n.id, -1.0)) return Float.NaN; float open = talk.open(n); Actor to = g.actor(n.lookAt); if (open == 0 || to == null) return Float.NaN;
        return (float) Math.atan2(-(to.x - n.x), -(to.z - n.z)) + open * 1.6f;
    }

    // ------------------------------------------------------------------ company with no words
    static final class Pair { final Npc a, b; double till, next; boolean flip; final float side; Pair(Npc a, Npc b, double till, float side) { this.a = a; this.b = b; this.till = till; this.side = side; } }
    final List<Pair> pairs = new ArrayList<>();
    /**
     * Simon, this one's for you too: two people keepin' each other company, no bubbles. They look, look off, nod, talk with their hands, never in step.
     * Call it again to keep it goin'. Walkin' off, a fight or a real conversation ends it.
     */
    public void keep(Npc a, Npc b, double seconds) {
        if (a == b || talk.inChat(a) || talk.inChat(b)) return;
        for (Pair p : pairs) if (p.a == a && p.b == b || p.a == b && p.b == a) { p.till = Math.max(p.till, g.time + seconds); return; } else if (p.a == a || p.b == a || p.a == b || p.b == b) return;
        pairs.add(new Pair(a, b, g.time + seconds, talk.room(a, b)));
    }
    float open(Npc n) { for (Pair p : pairs) if (p.a == n || p.b == n) return Banter.OPEN * p.side * (p.a == n ? 1 : -1); return 0; }
    boolean paired(Npc n) { for (Pair p : pairs) if (p.a == n || p.b == n) return true; return false; }

    // ------------------------------------------------------------------ somebody's dead
    /** That beats any joke on the block. Everybody near it turns, just not on the same count. */
    void gasp(Banter.Chat c) {
        take(c, true); Actor body = null; for (Npc n : g.npcs) if (n.loaded && (!n.alive || city.recovery.isDowned(n)) && (body == null || n.distTo(c.a) < body.distTo(c.a))) body = n; if (body == null) return;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n == body || talk.scene.has(n) || n.distTo(body) > 16 || n.asleep() || n.fightTarget != 0 || n.reacting || !Banter.clear(g, n, body)) continue;
            n.glanceX = body.x; n.glanceZ = body.z; n.glanceAt = g.time + .1 + .6 * g.roll(n.id, (long) g.time); n.glanceFor = 3.5f; away.remove(n.id);
            if (n.duty == null && Math.hypot(n.vx, n.vz) < .4) n.wantYaw = (float) Math.atan2(n.x - body.x, n.z - body.z);
        }
    }
    /** Move your head, some of us tryin' to watch this. */
    private void part() {
        if (off || on == null || g.time < parted || city.story.stage.on()) return; parted = g.time + 1; var p = g.player; float mx = (on.a.x + on.b.x) / 2, mz = (on.a.z + on.b.z) / 2, dx = mx - p.x, dz = mz - p.z, l = dx * dx + dz * dz; if (l < 4) return;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || featured(n) || talk.scene.has(n) || n.duty != null || n.companionOf != 0 || n.seatFurniture != 0 || n.working != null || n.asleep() || n.reacting || n.fightTarget != 0 || Math.hypot(n.vx, n.vz) > .3 || talk.inChat(n) || g.interact.of(n) != null
                    || n.routine != null && n.role == Npc.Role.MERCHANT && n.routine.onShift(g.state.hourOfDay()) || n == city.klasp.locked) continue;
            float u = ((n.x - p.x) * dx + (n.z - p.z) * dz) / l; if (u < .12f || u > .95f) continue; float ox = n.x - (p.x + u * dx), oz = n.z - (p.z + u * dz); double off = Math.hypot(ox, oz); if (off > .75) continue;
            float len = (float) Math.sqrt(l), sx = -dz / len, sz = dx / len; if (ox * sx + oz * sz < 0) { sx = -sx; sz = -sz; }
            for (int s = 0; s < 2; s++, sx = -sx, sz = -sz) {
                float x = n.x + sx * 1.6f, z = n.z + sz * 1.6f; if (!g.vox.navigation.validPoint(x, n.y, z, d -> !d.locked) || !g.vox.navigation.validLeg(n.x, n.y, n.z, x, n.y, z, d -> false)) continue;
                n.duty = new Duty(Duty.Kind.MOVE_ASIDE, 0, x, z, (float) Math.atan2(x - mx, z - mz), false, g.time + 5, "getting out of somebody's view"); n.nextThink = 0; moved++; break;
            }
        }
    }

    // ------------------------------------------------------------------ every frame
    void update() {
        var p = g.player; double dt = g.time - vAt; if (vAt < 0 || dt < 0 || dt > 1) { px = p.x; pz = p.z; vx = vz = 0; vAt = g.time; } else if (dt >= .1) { float k = .4f; vx += ((float) ((p.x - px) / dt) - vx) * k; vz += ((float) ((p.z - pz) / dt) - vz) * k; px = p.x; pz = p.z; vAt = g.time; }
        if (on != null && !talk.has(on)) over(on);
        later.removeIf(q -> q.when > g.time + 20 || !q.n.alive || !q.n.loaded || talk.scene.has(q.n) || q.n.reacting || q.n.fightTarget != 0);
        for (var it = later.iterator(); it.hasNext(); ) {
            Later q = it.next(); if (g.time < q.when) continue; it.remove(); if (hands(q.n)) { q.n.reply = q.reply; q.n.replyAt = g.time; } if (q.mood != null) Faces.react(g, q.n, q.mood, 3);
            // a real step, not a lean: his feet gotta believe it too
            if (q.back && q.n.duty == null) { float dx = q.n.x - q.at.x, dz = q.n.z - q.at.z, l = Math.max(.1f, (float) Math.hypot(dx, dz)), x = q.n.x + dx / l * .55f, z = q.n.z + dz / l * .55f; if (g.vox.navigation.validPoint(x, q.n.y, z, d -> false)) { q.n.stepX = x; q.n.stepZ = z; q.n.stepTill = g.time + 1; } }
        }
        pairs.removeIf(q -> g.time > q.till || q.till > g.time + 600 || q.a.distTo(q.b) > 5 || !talk.easy(q.a) || !talk.easy(q.b));
        for (Pair q : pairs) {
            q.a.lookAt = q.b.id; q.b.lookAt = q.a.id; q.a.lookUntil = q.b.lookUntil = g.time + .5; if (g.time < q.next) continue;
            q.flip = g.roll(q.a.id, (long) (g.time * 10)) < .75 != q.flip; Npc who = q.flip ? q.a : q.b, to = q.flip ? q.b : q.a; double turn = 1.8 + 2.6 * g.roll(who.id, (long) (g.time * 10)), r = g.roll(who.id * 3, (long) (g.time * 10)); q.next = g.time + turn + .3;
            away.remove(to.id); away.put(who.id, g.time + turn * .5); if (who.duty == null && who.habit == null) { who.reply = r < .35 ? Npc.Reply.ARGUE : r < .6 ? Npc.Reply.SHRUG : r < .75 ? Npc.Reply.POINT : Npc.Reply.NOD; who.replyAt = g.time + .2; }
            if (r > .3) later.add(new Later(to, who, g.time + turn * (.5 + .4 * g.roll(to.id, (long) (g.time * 10))), r > .92 ? Npc.Reply.LAUGH : Npc.Reply.NOD, null, false));
        }
        away.values().removeIf(t -> t < g.time || t > g.time + 30); part();
    }
}
