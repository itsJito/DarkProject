package dark.events;

import dark.City;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;

/**
 * What a robbery is, whoever does it to whomever (a mugger to the player, the player to a resident at gunpoint): the
 * hand-over as the bodies show it, the cash as the ledger moves it, and the offence as the law records it. The robber
 * and the robbed are any two people; nothing here knows which one is the player.
 */
final class Robbery {
    private Robbery() {}

    /**
     * The hand-over, staged over a second and a half: the giver goes into a pocket, then holds the notes out halfway
     * between them at chest height, and the taker's hand comes to meet it. Call {@link #pass} at the moment the hands meet.
     */
    static final double POCKET = 0, OFFER = 0.75, MEET = 0.95, DONE = 1.6;

    /** The giver's hand to their own hip pocket. */
    static void pocket(Rpg g, Actor giver) {
        float sx = (float) Math.cos(giver.yaw), sz = (float) -Math.sin(giver.yaw);   // their right
        giver.reach(g.time, Actor.Reach.PICKUP, giver.x + sx * 0.22f, giver.y + 0.85f, giver.z + sz * 0.22f);
    }
    /** The notes held out halfway, and the other's hand reaching for them a beat later. */
    static void offer(Rpg g, Actor giver, Actor taker) {
        float mx = (giver.x + taker.x) / 2, mz = (giver.z + taker.z) / 2, my = Math.min(giver.y, taker.y) + 1.05f;
        giver.reach(g.time, Actor.Reach.CASH, mx, my, mz);
        taker.reach(g.time + (MEET - OFFER), Actor.Reach.CASH, mx, my, mz);
    }
    /**
     * Simon: two people, one wallet. He gets in close and leans on them, they're on the back foot with their hands up, and the
     * money goes across where you can see it. Either of them can be the player.
     */
    static final class Stage {
        static final double CLOSE = 1.3, SNATCH = 1.9, MINE = 2.7, COUNTED = 4.4;
        private final Rpg g; private final City city; private final Npc m; private final Actor v;
        boolean offered, grabbing, met; private double looked; private float lean, back;
        Stage(Rpg g, City city, Npc m, Actor v) { this.g = g; this.city = city; this.m = m; this.v = v; }
        /** Right up in their face. From two metres off you can't reach a wallet and nobody's scared of you. */
        void closeIn(float dt) {
            float dx = v.x - m.x, dz = v.z - m.z, d = (float) Math.hypot(dx, dz);
            if (d > CLOSE + .04f && d < 3 && !met) city.life.quarrels.pace(m, dx / d, dz / d, (float) (d - CLOSE), .9f, dt);
        }
        /** The same, but to a spot of his own: when it's the player he comes in off the shoulder. */
        void closeIn(float dt, float[] to) {
            float dx = to[0] - m.x, dz = to[1] - m.z, d = (float) Math.hypot(dx, dz);
            if (d > .06f && d < 3 && !met) city.life.quarrels.pace(m, dx / d, dz / d, d, .9f, dt);
        }
        /** Over one shoulder, then the other. He's robbing somebody in the street, he'd better look. */
        void shifty() {
            if (g.time < looked) return; int side = Math.floorMod((long) (g.time * 7) + m.id, 2) == 0 ? 1 : -1; looked = g.time + 1.5;
            m.glance(g.time, m.x + side * (float) Math.cos(m.yaw) * 5, m.z - side * (float) Math.sin(m.yaw) * 5, .9f);
        }
        /** Him on his toes over them, them with their weight as far off him as it'll go. Off: both stand up straight again. */
        void bodies(boolean on, boolean scared, float dt) {
            float k = Math.min(1, dt * 5); lean += ((on ? 1 : 0) - lean) * k; back += ((on ? !scared ? .2f : offered && !met ? .3f : 1 : 0) - back) * k;   // to hold it out you've got to come forward a bit
            if (city.melee.of(m) == null) weight(m, lean, .25f, 1.8f, .1f, -3.4f, 2.6f); if (city.melee.of(v) == null) weight(v, back, -.19f, -1.9f, .35f, -1.6f, 4f);
        }
        void straight() { if (city.melee.of(m) == null) weight(m, 0, 0, 0, 0, 0, 0); if (city.melee.of(v) == null) weight(v, 0, 0, 0, 0, 0, 0); lean = back = 0; }
        private static void weight(Actor a, float w, float over, float shift, float knees, float left, float right) {
            boolean still = Math.hypot(a.vx, a.vz) < .5; a.mW = w < .02f ? 0 : w; a.mLean = over; a.mShift = shift; a.mCrouch = knees; a.mTwist = a.mRoll = a.mHip = a.mNod = a.mTurn = a.mTilt = a.mLookW = 0;
            a.mHandW[0] = a.mHandW[1] = a.mAimW[0] = a.mAimW[1] = 0; a.mFootW[0] = a.mFootW[1] = still ? 1 : 0; a.mFoot[0] = a.mFoot[3] = .4f; a.mFoot[1] = a.mFoot[4] = 0; a.mFoot[2] = right; a.mFoot[5] = left;
        }
        /** An arm stays out there with the notes in it till somebody takes them. The move by itself is over in half a second and nobody saw a thing. */
        private void holdOut(Actor a) { if (a.reachKind == Actor.Reach.CASH && g.time - a.grabAt > .17) a.grabAt = g.time - .17; }
        /** The money going across, t seconds in. True on the one frame it changes hands. */
        boolean across(double t, boolean skint, boolean robbed) {
            // up at chest height and off to the giver's right, or it all happens behind somebody's back
            float dx = m.x - v.x, dz = m.z - v.z, d = Math.max(.1f, (float) Math.hypot(dx, dz)), mx = v.x + dx * .43f - dz / d * .16f, mz = v.z + dz * .43f + dx / d * .16f, my = Math.min(m.y, v.y) + 1.0f; m.wad = v.wad = !skint;
            if (!offered && t >= OFFER) { offered = true; if (!skint) v.reach(g.time, Actor.Reach.CASH, mx, my, mz); }
            if (!skint && !grabbing && t >= SNATCH - .13) { grabbing = true; m.reach(g.time, Actor.Reach.CASH, mx, my, mz); }
            if (offered && !met && !skint) holdOut(v); if (t < SNATCH - .3) shifty();
            if (!met && t >= SNATCH) { met = true; v.grabAt = -99; return true; }
            if (met && !skint && t < MINE - .3) holdOut(m);
            if (met && !skint && robbed && t >= MINE) { if (m.use != Actor.Use.COUNT || g.time > m.useTill) m.use(g.time, Actor.Use.COUNT, 1.6f, m.x - (float) Math.sin(m.yaw) * .35f, m.y + m.height * .62f, m.z - (float) Math.cos(m.yaw) * .35f); shifty(); }
            return false;
        }
        double over(boolean got) { return got ? COUNTED : MINE; }
    }
    /** Each turns to the other. */
    static void face(Actor a, Actor b) {
        float yaw = (float) Math.atan2(-(b.x - a.x), -(b.z - a.z));
        if (a instanceof Npc n) n.wantYaw = yaw; else a.yaw = yaw;
    }
    /** The cash moves: every dollar the giver has in their pocket (nothing from an account). Returns how much. */
    static long pass(City city, Actor giver, Actor taker, String reason) {
        return city.money.hand(giver.id, taker.id, Long.MAX_VALUE / 4, reason, city.ledger.newEvent());
    }
    /** The offence on the books: a robbery (attempted or done), with the victim in it; returns the incident's event id. */
    static void offence(Rpg g, Actor robber, Actor victim, long amount) {
        g.law.crime(robber, "ROBBERY", victim.id, (int) Math.min(Integer.MAX_VALUE, amount), null, g.state.newRequestId());
    }
    /** How many people (not the two of them) are near enough to see it. */
    static int onlookers(Rpg g, Actor a, Actor b, float r) {
        int c = 0;
        for (Npc n : g.npcs) if (n != a && n != b && n.alive && n.loaded && !n.dummy && n.distTo(a) < r) c++;
        return c;
    }
    /**
     * An officer on their feet within {@code r} of someone with a clear line between them: anyone there can see a
     * uniform in plain view, whichever way the officer happens to be facing.
     */
    static Npc officerNear(Rpg g, Actor of, float r) {
        for (Npc n : g.npcs) {
            if (!n.watch() || !n.alive || !n.loaded || g.law.inCustody(n) || n.distTo(of) >= r) continue;
            if (g.vox.sight(n.x, n.eyeY(), n.z, of.x, of.eyeY(), of.z)) return n;
        }
        return null;
    }
}
