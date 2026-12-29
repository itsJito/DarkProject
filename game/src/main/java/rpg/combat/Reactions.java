package rpg.combat;

import static astratto.bridge.AstrattoNative.*;

import astratto.bridge.Snapshots;
import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.skill.Skill;
import rpg.world.Places;

/**
 * Bodies that react to blows physically. A person struck hard enough to stagger is handed to Sydney, the engine's
 * muscle-driven body, in the pose they were drawn in a moment ago and moving as they were: from then on what they do
 * is simulated - they take a step or three to catch themselves, or go down, brace with their hands, lie a moment and
 * get up - and when Sydney says they are back on their feet the person is handed back to the animated figure where
 * they stand. Their skills are their body's traits: Strength their muscles' force, Agility how quickly they react
 * and how surely they step, Defence how long a blow shakes them, Health how long they hold on and how often they try
 * to rise. A killing blow on a body Sydney already holds is the same body dying: nothing is swapped.
 */
public final class Reactions {
    private final Rpg g;
    /** The people Sydney holds at the moment (alive). */
    private final List<Actor> held = new ArrayList<>();
    public int started, recovered, fallen;

    public Reactions(Rpg g) { this.g = g; }



    /**
     * A blow to a living person: impulse in newton seconds along (dx, dy, dz), at the world point (px, py, pz); force how
     * hard it was felt (how long it shakes them). Starts a reaction if they are not in one.
     */
    public void struck(Actor n, float dx, float dy, float dz, float impulse, float force, float px, float py, float pz) {
        if (!n.alive || n instanceof Npc npc && !npc.loaded) return;
        if (n.ragdoll == 0) {
            if (n.posePts == null || g.time - n.poseAt > 0.5) return;      // never drawn lately (far off): no reaction to show
            n.ragdoll = g.game.reserve(KIND_RAGDOLL);
            g.game.commands().ragdollCreate(n.ragdoll, n.ragdollScale(), n.sydneyProfile(), RAGDOLL_ACTIVE, n.x, n.y, n.z, n.yaw, 0, 0, 0);
            g.game.commands().ragdollPose(n.ragdoll, n.vx, 0, n.vz, n.posePts);
            traits(n);
            if (g.gore != null && n instanceof Npc npc) g.gore.limbsToBody(npc);
            n.reacting = true;
            n.reactSince = g.time;
            held.add(n);
            started++;
            if (n instanceof Npc npc) g.ai.desire(npc, rpg.ai.AiSystem.A_IDLE);
        }
        g.game.commands().ragdollHit(n.ragdoll, nearestPoint(n, px, py, pz), dx, dy, dz, impulse, force);
    }

    /**
     * Knocked off their feet (gamefixes: a strong Earth Wave should throw people down): the body goes to Sydney, the blow
     * lands along (dx, dz) and up a little, and it is told to collapse - it goes down, lies a moment and gets up as any
     * fall does. A body not drawn lately still falls (as a long fall does), standing up into it.
     */
    public void knockDown(Actor a, float dx, float dz, float impulse, float px, float py, float pz) {
        if (!a.alive || a.dummy || a instanceof rpg.animal.Animal || a instanceof Npc npc && !npc.loaded) return;
        if (a.ragdoll == 0) {
            if (a.posePts != null && g.time - a.poseAt <= 0.5) struck(a, dx, 0.35f, dz, impulse, impulse * 0.4f, px, py, pz);
            else { falling(a, 0); if (a.ragdoll != 0) g.game.commands().ragdollHit(a.ragdoll, nearestPoint(a, px, py, pz), dx, 0.35f, dz, impulse, impulse * 0.4f); }
        } else g.game.commands().ragdollHit(a.ragdoll, nearestPoint(a, px, py, pz), dx, 0.35f, dz, impulse, impulse * 0.4f);
        if (a.ragdoll == 0) return;
        g.game.commands().ragdollControl(a.ragdoll, CONTROL_COLLAPSE, 1);
        a.cs.cancel(); a.cs.blocking = false;
        fallen++;
    }

    /** Chris: a shoulder in the back or the ribs. All of him goes, not just the top half: hit up at the chest he dived on his face faster than you can fall. */
    public void barged(Actor a, float dx, float dz, float impulse) {
        struck(a, dx, .1f, dz, impulse * .5f, impulse, a.x - dx * .1f, a.y + a.height * .45f, a.z - dz * .1f); if (a.ragdoll == 0) return;
        g.game.commands().ragdollHit(a.ragdoll, RD_NECK, dx, 0, dz, impulse * .28f, 0); g.game.commands().ragdollControl(a.ragdoll, CONTROL_COLLAPSE, 1); a.cs.cancel(); fallen++;
    }
    /** Chris: his foot stops and the rest of him doesn't. */
    public void tripped(Actor a) {
        float v = (float) Math.hypot(a.vx, a.vz), dx = v > .3f ? a.vx / v : (float) -Math.sin(a.yaw), dz = v > .3f ? a.vz / v : (float) -Math.cos(a.yaw);
        struck(a, -dx, .1f, -dz, 38 + 6 * v, 10, a.x + dx * .1f, a.y + .08f, a.z + dz * .1f); if (a.ragdoll == 0) return;
        g.game.commands().ragdollHit(a.ragdoll, RD_NECK, dx, -.1f, dz, 34 + 6 * v, 0); g.game.commands().ragdollControl(a.ragdoll, CONTROL_COLLAPSE, 1); a.cs.cancel(); fallen++;
    }
    /** A long fall hands the existing body to Sydney even outside the renderer's view. */
    public void falling(Actor a, float verticalSpeed) {
        if (!a.alive || a.reacting || a instanceof rpg.animal.Animal) return;
        g.carrying.drop(a, false); g.traversal.cancel(a); a.cs.cancel(); a.cs.blocking = false;
        a.ragdoll = g.game.reserve(KIND_RAGDOLL);
        boolean posed = a.posePts != null && g.time - a.poseAt < 0.5;
        g.game.commands().ragdollCreate(a.ragdoll, a.ragdollScale(), a.sydneyProfile(), RAGDOLL_ACTIVE | (posed ? 0 : RAGDOLL_STAND), a.x, a.y, a.z, a.yaw, 0, 0, 0);
        if (posed) g.game.commands().ragdollPose(a.ragdoll, a.vx, verticalSpeed, a.vz, a.posePts);
        g.game.commands().ragdollCarry(a.ragdoll, a.vx, verticalSpeed, a.vz, 1);
        traits(a); a.reacting = true; a.reactSince = g.time; held.add(a); started++;
        if (a.body != 0) g.game.commands().moverInput(a.body, 0, 0, 0, 0, 0, MOVER_POSED);
        if (a instanceof Npc npc) g.ai.desire(npc, rpg.ai.AiSystem.A_IDLE);
    }
    /** Charge interrupts voluntary movement and drives opposing impulses through the existing articulated body. */
    public void shocked(Actor a) {
        if (!a.alive || a.dummy) return;
        a.cs.cancel(); a.cs.blocking=false; a.shockUntil=g.time+0.8;
        if (a instanceof rpg.animal.Animal animal) {
            if (animal.ragdoll==null) g.animals.makeRagdoll(animal,0,1,0,true);
            if (animal.ragdoll!=null && g.time-a.lastSpasm>0.12) {
                var trunk=g.lastRigids.body(animal.ragdoll.trunk().body());
                if(trunk!=null)g.game.commands().rigidImpulse(trunk.handle,trunk.x+animal.radius,trunk.y,trunk.z,0,(a.lastSpasm<g.time-0.2?1:-1)*2,0);
                a.lastSpasm=g.time;
            }
            return;
        }
        falling(a,0);
        if (a.ragdoll==0) return;
        g.game.commands().ragdollControl(a.ragdoll,CONTROL_COLLAPSE,1);
        g.game.commands().ragdollControl(a.ragdoll,CONTROL_STAY_DOWN,1);
        if(g.time-a.lastSpasm>=0.12) {
            a.lastSpasm=g.time;
            float side=((int)(g.time*12)&1)==0?1:-1;
            g.game.commands().ragdollHit(a.ragdoll,RD_L_SHOULDER,side,1,0,8,0);
            g.game.commands().ragdollHit(a.ragdoll,RD_R_SHOULDER,-side,-1,0,8,0);
            g.game.commands().ragdollHit(a.ragdoll,RD_L_KNEE,0,0,side,5,0);
        }
    }

    private static float footY(Snapshots.Ragdoll body) {
        return Math.min(body.p[RD_L_ANKLE * 3 + 1], body.p[RD_R_ANKLE * 3 + 1]);
    }

    /** The body's traits from its skills (1 = an ordinary adult at level 30 or so). */
    private void traits(Actor n) {
        float str = 0.75f + n.skills.level(Skill.STRENGTH) / 99f * 0.8f;
        float agi = 0.75f + n.agility() / 99f * 0.8f;
        float tough = 0.75f + n.skills.level(Skill.DEFENSE) / 99f * 0.8f;
        float end = 0.75f + n.skills.level(Skill.HEALTH) / 99f * 0.8f;
        g.game.commands().ragdollTraits(n.ragdoll, str, agi, tough, end);
    }

    /** Which of the body's fifteen points is nearest where the blow landed. */
    public int pointNear(Actor n, float px, float py, float pz) { return nearestPoint(n, px, py, pz); }
    /**
     * Where someone lying down has their chest and head, from the body Sydney last reported (or the last pose): {chest x,
     * y, z, head x, y, z}. The chest is a third of the way from the neck to the pelvis (the breastbone). Null: no body.
     */
    public float[] torso(Actor n) {
        float[] p = n.posePts;
        if (n.ragdoll != 0 && g.lastBodies != null) { var body = g.lastBodies.ragdoll(n.ragdoll); if (body != null) p = body.p; }
        if (p == null || p.length < RD_PARTICLES * 3) return null;
        float[] t = new float[6];
        for (int i = 0; i < 3; i++) { t[i] = p[RD_NECK * 3 + i] + (p[RD_PELVIS * 3 + i] - p[RD_NECK * 3 + i]) * 0.3f; t[3 + i] = p[RD_HEAD * 3 + i]; }
        return t;
    }
    private int nearestPoint(Actor n, float px, float py, float pz) {
        float[] points = n.posePts;
        if (n.ragdoll != 0 && g.lastBodies != null) {
            var body = g.lastBodies.ragdoll(n.ragdoll);
            if (body != null) points = body.p;
        }
        if (points == null) return RD_NECK;
        int best = RD_NECK;
        float bd = Float.MAX_VALUE;
        int[] limb = HitVolumes.joints(HitVolumes.part(g, n, px, py, pz));
        for (int k = 0; k < (limb == null ? RD_PARTICLES : limb.length); k++) {
            int i = limb == null ? k : limb[k];
            float dx = points[i * 3] - px, dy = points[i * 3 + 1] - py, dz = points[i * 3 + 2] - pz, d = dx * dx + dy * dy + dz * dz;
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }

    /** How long (s) a ragdolled body may hang caught off the ground, and stay down at all, before it is got up. */
    static final float CAUGHT_LIMIT = rpg.Tuning.f("reactions.caughtLimit", 0.9f), DOWN_LIMIT = rpg.Tuning.f("reactions.downLimit", 6f);

    /** How likely it leaves his hand on the way down. Shot in the leg he may well hang on to it; in a holster it's going nowhere. */
    private float slips(Actor n) {
        if (!(n instanceof Npc)) return .45f;
        if (n.sheathed) return 0;
        return n.cs.hitPart == 0 && g.time - n.cs.hitAt < 2 ? .45f : n.cs.hitPart == 2 ? 1 : .85f;
    }
    private void fly(Actor n, rpg.item.ItemStack w, Snapshots.Ragdoll rd) {
        // it skids out of the hand, clear of the body - under the wrist it was hidden under them and the
        // player's F always landed on the body instead
        float hx = rd.p[RD_R_WRIST * 3], hz = rd.p[RD_R_WRIST * 3 + 2];
        float ox = hx - rd.comX, oz = hz - rd.comZ, ol = (float) Math.hypot(ox, oz);
        if (ol < 0.05f) { ox = (float) Math.sin(rd.yaw); oz = (float) Math.cos(rd.yaw); ol = 1; }
        float skid = 0.7f + Math.floorMod(n.id * 31 + (long) (g.time * 7), 50) / 100f;
        float tx = hx + ox / ol * skid, tz = hz + oz / ol * skid;
        if (!g.vox.clear(hx, n.y + 0.3f, hz, tx, n.y + 0.3f, tz)) { tx = hx; tz = hz; }
        n.dropped = g.objects.drop(w, tx, n.y + 0.05f, tz);
        n.eq.set(rpg.item.ItemDef.Slot.MAIN, null);
    }
    /** Where his wrists were a frame ago, for whoever's on his way to the floor. */
    private final java.util.Map<Long, float[]> reach = new java.util.HashMap<>();
    private static final boolean HANDS = !"0".equals(System.getenv("HANDS"));
    /** Chris: awake and going over. Hands get to the ground first, the elbows give, chest after that, face last if at all. Nudges only, SYDNEY does the falling. */
    private void catchFall(Actor n, Snapshots.Ragdoll rd) {
        if (!HANDS) return;
        float dt = (float) g.lastDt, vx = (rd.comX - n.x) / dt, vz = (rd.comZ - n.z) / dt, v = (float) Math.hypot(vx, vz), floor = g.vox.navigation.standY(rd.comX, rd.comY, rd.comZ); float[] p = rd.p, was = reach.get(n.id), now = new float[14];
        int nk = RD_NECK * 3, pl = RD_PELVIS * 3, hd = RD_HEAD * 3; float tx = p[nk] - p[pl], tz = p[nk + 2] - p[pl + 2], tl = (float) Math.hypot(tx, tz);   // which way he's tipping, not which way he's sliding
        if (!Float.isFinite(floor) || p[nk + 1] - floor < .16f) { reach.remove(n.id); return; }
        float dx = tl > .12f ? tx / tl : v > .3f ? vx / v : 0, dz = tl > .12f ? tz / tl : v > .3f ? vz / v : 0; if (dx == 0 && dz == 0) return;
        boolean front = dx * -(float) Math.sin(rd.yaw) + dz * -(float) Math.cos(rd.yaw) > .2f; int planted = 0;
        for (int k = 0; k < 2; k++) {
            if (g.gore != null && g.gore.lost(n, k == 0 ? Gore.Part.ARM_L : Gore.Part.ARM_R)) continue;
            int s = (k == 0 ? RD_L_SHOULDER : RD_R_SHOULDER) * 3, w = (k == 0 ? RD_L_WRIST : RD_R_WRIST) * 3, at = 6 + k * 3; float[] j = new float[3]; float l = 0;
            float down = Math.min(.465f, p[s + 1] - floor - .05f), out = (float) Math.sqrt(Math.max(.02f, .48f * .48f - down * down)); float[] to = {p[s] + dx * out, p[s + 1] - down, p[s + 2] + dz * out};
            // once it's down it stays down, that's the hand taking the weight. following the shoulder it slid along beside him
            boolean stuck = was != null && was[at + 1] != 0; if (stuck) { to[0] = was[at]; to[1] = floor + .04f; to[2] = was[at + 2]; }
            if (stuck || p[w + 1] - floor < .12f) { planted++; now[at] = stuck ? was[at] : p[w]; now[at + 1] = 1; now[at + 2] = stuck ? was[at + 2] : p[w + 2]; }
            for (int i = 0; i < 3; i++) { now[k * 3 + i] = p[w + i]; float have = was == null ? i == 0 ? vx : i == 2 ? vz : 0 : (p[w + i] - was[k * 3 + i]) / dt, body = stuck ? 0 : i == 0 ? vx : i == 2 ? vz : -1; j[i] = Math.clamp((to[i] - p[w + i]) * 18, -8, 8) + body - have; l += j[i] * j[i]; }
            l = (float) Math.sqrt(l); if (l > .2f) g.game.commands().ragdollHit(n.ragdoll, w / 3, j[0] / l, j[1] / l, j[2] / l, Math.min(2.8f, l * .3f), 0);
        }
        now[12] = p[nk + 1]; now[13] = p[hd + 1];
        if (planted > 0 && front && was != null) {   // the arms are a spring, not a pole: slower the nearer the chest gets
            float h = p[nk + 1] - floor, fall = (now[12] - was[12]) / dt, want = -Math.max(.35f, (h - .2f) * 3.2f), push = Math.clamp((want - fall) * PROP * planted / 2, 0, PROP * 1.1f);
            if (push > .1f) for (int s : new int[]{RD_L_SHOULDER, RD_R_SHOULDER}) g.game.commands().ragdollHit(n.ragdoll, s, 0, 1, 0, push / 2, 0);
            float lift = Math.clamp((p[nk + 1] + .1f - p[hd + 1]) * 14 - (now[13] - was[13]), 0, 3); if (lift > .1f) g.game.commands().ragdollHit(n.ragdoll, RD_HEAD, 0, 1, 0, lift, 0);   // chin up, that's his face
        }
        reach.put(n.id, now);
    }
    private static final float PROP = Float.parseFloat(System.getenv().getOrDefault("PROP", "9"));
    /** After the engine's frame: where each held body is, and whether it is back on its feet. */
    public void afterFrame(Snapshots.Bodies bodies) {
        for (int i = held.size() - 1; i >= 0; i--) {
            Actor n = held.get(i);
            if (!n.alive || n.ragdoll == 0) { n.reacting = false; held.remove(i); continue; }
            Snapshots.Ragdoll rd = bodies.ragdoll(n.ragdoll);
            if (rd == null) {
                // Creation is queued for the next engine frame; a body missing after that grace period cannot recover.
                if (g.time - n.reactSince > 0.5) {
                    n.ragdoll = 0; // already absent in the authoritative snapshot: do not command a stale handle
                    cancel(n);
                    n.cs.staggered = 0;
                    if (n instanceof Npc npc) { npc.nextThink = 0; npc.hasGoalPos = false; }
                    recovered++;
                }
                continue;
            }
            if (rd.state == SYDNEY_FALL && g.time >= n.unconsciousUntil && g.time >= n.shockUntil && g.lastDt > 1e-4) catchFall(n, rd); else reach.remove(n.id);
            // the person is where the body is: its mover follows (so others see, hear and path round it there)
            n.x = rd.comX; n.z = rd.comZ; n.y = footY(rd);
            if (n.body != 0) g.game.commands().moverInput(n.body, 0, 0, 0, 0, 0, MOVER_POSED);
            if (n.body != 0) g.game.commands().moverPlace(n.body, rd.comX, n.y, rd.comZ, 0, 0, 0);
            if ((rd.state == SYDNEY_FALL || rd.state == SYDNEY_DOWN) && !n.wentDown) {
                n.wentDown = true;
                var w = n.eq.get(rpg.item.ItemDef.Slot.MAIN);
                if (w != null && Math.floorMod(n.id * 7919 + (long) (g.time * 13), 100) < 100 * slips(n)) fly(n, w, rd);
            }
            // Chris: nobody keeps hold of a gun in his sleep
            if (n.wentDown && n instanceof Npc && !n.sheathed && g.time < n.unconsciousUntil && n.eq.get(rpg.item.ItemDef.Slot.MAIN) != null) fly(n, n.eq.get(rpg.item.ItemDef.Slot.MAIN), rd);
            // back: Sydney says so - or, having gone down, they have stood steadily on both feet again for a moment (the
            // strict verdict waits for a body standing quite still, which a winded one swaying on its feet may not give
            // for seconds: held that long, the player was left lying in wait for it)
            float headUp = rd.p[RD_HEAD * 3 + 1] - footY(rd);
            boolean steady = rd.state == SYDNEY_STAND && headUp > n.height * 0.8f && rd.balance < 0.03f;
            n.uprightFor = n.wentDown && steady ? n.uprightFor + (float) g.lastDt : 0;
            // rising: up off the ground on bent knees, the trunk
            // over the hips - the figure takes over there and stands the rest of the way itself (Rig's rise), rather
            // than waiting out the physical struggle to full height and a steady stance
            float tx = rd.p[RD_HEAD * 3] - rd.p[RD_PELVIS * 3], tz = rd.p[RD_HEAD * 3 + 2] - rd.p[RD_PELVIS * 3 + 2];
            boolean rising = n.wentDown && rd.state == SYDNEY_GETUP && headUp > n.height * 0.6f && Math.hypot(tx, tz) < 0.3f;
            // once a
            // knocked-down body lies in water too deep to stand in, it is not got up: it is handed back at once, where it
            // floats, to the swimming (the player's strokes, or an NPC's float) - it swims, it does not sink and climb
            float pelvisY = rd.p[RD_PELVIS * 3 + 1];
            boolean afloat = g.time - n.reactSince > 0.3 && g.fluids.in(rd.comX, pelvisY, rd.comZ) && g.fluids.depth(rd.comX, pelvisY, rd.comZ) >= rpg.actor.Swimming.FLOAT_DEPTH;
            if (afloat) n.y = Math.max(footY(rd), pelvisY - 0.9f);
            boolean back = rd.outcome == OUTCOME_RECOVERED && rd.state == SYDNEY_STAND || n.uprightFor > 0.15f || rising || afloat;
            // a body held still off
            // the ground - caught on an edge, wedged on a lip - is let go of after a moment: it is set down on the floor
            // under it (or beside it) and gets up there, rather than dangling until the long limit
            float moved = (float) Math.hypot(rd.comX - n.ragLastX, rd.comZ - n.ragLastZ) + Math.abs(rd.comY - n.ragLastY);
            n.ragLastX = rd.comX; n.ragLastY = rd.comY; n.ragLastZ = rd.comZ;
            float floorUnder = g.vox.navigation.standY(rd.comX, rd.comY, rd.comZ);
            boolean aground = Float.isFinite(floorUnder) && footY(rd) - floorUnder < 0.45f;
            n.ragCaught = !aground && moved < 0.02f && g.time - n.reactSince > 0.4 ? n.ragCaught + (float) g.lastDt : 0;
            boolean caught = n.ragCaught > CAUGHT_LIMIT;
            if (caught && Float.isFinite(floorUnder)) n.y = floorUnder;
            back |= caught;
            boolean tooLong = g.time - n.reactSince > DOWN_LIMIT;
            boolean rolling = n.burnSince>=0 && g.time-n.burnSince>=3 && (g.chemistry.state(n.id)&CHEM_BURNING)!=0;
            // on one leg you don't get up, however long you lie there
            boolean legless = g.gore != null && (g.gore.lost(n, Gore.Part.LEG_R) || g.gore.lost(n, Gore.Part.LEG_L));
            boolean shocked = legless || n instanceof Npc shot && g.gore != null && g.gore.legShot(shot) || g.time < n.shockUntil || g.time < n.unconsciousUntil;   // shocked, or knocked out: held down
            if (legless || n instanceof Npc hit && g.gore != null && g.gore.legShot(hit)) {
                g.game.commands().ragdollControl(n.ragdoll, CONTROL_STAY_DOWN, 1);
                if (!legless) g.game.commands().ragdollControl(n.ragdoll, CONTROL_COLLAPSE, 1);     // Jon: the leg's done, halfway up again or not. Lying or falling already, Sydney ignores it
            }
            else if (!rolling && !shocked) g.game.commands().ragdollControl(n.ragdoll, CONTROL_STAY_DOWN, 0);
            if (!rolling && !shocked && (back || tooLong || rd.outcome == OUTCOME_STUCK)) {
                // handed back to the figure, standing where the feet are, facing the way the trunk faces - but never
                // inside someone else (the body may have reeled into them): stepped out to arm's length
                float sx = rd.standX, sz = rd.standZ;
                // the stance is where the body lies, never further
                // than a stride from its centre, nor inside a wall - the old hand-back could leap through one
                float sd = (float) Math.hypot(sx - rd.comX, sz - rd.comZ);
                if (sd > 0.8f) { sx = rd.comX + (sx - rd.comX) / sd * 0.8f; sz = rd.comZ + (sz - rd.comZ) / sd * 0.8f; }
                if (g.vox.solid((int) Math.floor(sx), (int) Math.floor(n.y + 0.5f), (int) Math.floor(sz))) { sx = rd.comX; sz = rd.comZ; }
                for (rpg.actor.Actor o : g.actors()) {
                    if (o == n || !o.alive || o.dummy || o instanceof Npc other && !other.loaded) continue;
                    float ox = sx - o.x, oz = sz - o.z, ol = (float) Math.hypot(ox, oz), min = n.radius + o.radius + 0.1f;
                    if (ol >= min) continue;
                    if (ol < 1e-3f) { ox = (float) Math.sin(n.yaw); oz = (float) Math.cos(n.yaw); ol = 1; }
                    sx = o.x + ox / ol * min; sz = o.z + oz / ol * min;
                }
                n.x = sx; n.z = sz; n.yaw = rd.yaw;
                if (rising) { n.riseAt = n.riseDipFor = g.time; n.riseDip = Math.max(0, Math.min(10, (n.height * .875f - headUp) / rpg.actor.Body.PX)); }   // Chris: from where he actually is. He used to stand up, squat, and stand up again
                // back on their feet, the weapon knocked from their hand is theirs again only if it's right at their
                // feet and nobody's stood over it - not snatched back from across the pavement in one frame
                boolean guarded = false;
                if (n.dropped != null) for (var o : g.actors()) if (o != n && o.alive && Math.hypot(o.x - n.dropped.x, o.z - n.dropped.z) < 1.2) { guarded = true; break; }
                if (n.dropped != null && !n.dropped.removed && !guarded && n.eq.get(rpg.item.ItemDef.Slot.MAIN) == null && Math.hypot(n.dropped.x - sx, n.dropped.z - sz) < 1.2) {
                    var w = n.dropped.stack;
                    n.lift(g.time, n.dropped); n.dropped.vanish(g);
                    n.eq.set(rpg.item.ItemDef.Slot.MAIN, w);
                    g.state.commit("ItemTaken", n.id, n.dropped.id, Places.jurisdiction(sx, sz), 0, w + " picked up again by " + n.name);
                }
                // out of reach: they know where it went, and they'll want it back
                if (n.dropped != null && !n.dropped.removed && n instanceof Npc armed && dark.item.CityItems.firearm(n.dropped.stack.def)) { armed.lostGun = n.dropped; armed.lostGunAt = g.time; }
                n.dropped = null;
                if (n.body != 0) g.game.commands().moverPlace(n.body, sx, n.y, sz, 0, 0, 0);
                g.game.commands().ragdollControl(n.ragdoll, CONTROL_RELEASE, 0);
                g.game.commands().release(n.ragdoll);
                n.ragdoll = 0;
                if (n.body != 0) g.game.commands().moverInput(n.body, 0, 0, 0, 0, 80, 0);
                n.reacting = false;
                n.cs.staggered = 0.15f;
                if (n.wentDown) fallen++;
                n.wentDown = false; n.uprightFor = 0;
                // the fall is over: what it measured (from the top of a long drop) must not read as another one starting
                // the moment the figure takes over - it handed the body straight back to Sydney, again and again
                g.falling.reset(n);
                recovered++;
                held.remove(i);
                n.poseReset = true;
                if (n instanceof Npc npc) { npc.hasGoalPos = false; npc.nextThink = 0; }
            }
        }
    }

    /** Ends a reaction at once (the body is moved, reloaded or reset): the figure takes over where it stands. */
    public void cancel(Actor n) {
        if (!held.remove(n)) return;
        if (n.ragdoll != 0) { g.game.commands().ragdollControl(n.ragdoll, CONTROL_RELEASE, 0); g.game.commands().release(n.ragdoll); n.ragdoll = 0; }
        n.reacting = false; n.wentDown = false; n.uprightFor = 0; n.poseReset = true;
        g.falling.reset(n);
        if (n.body != 0) g.game.commands().moverInput(n.body, 0, 0, 0, 0, 80, 0);
    }

    /** A held body was killed: the same body goes limp (the engine's DIE); it stays the dead body's ragdoll. */
    public boolean died(Actor n) {
        if (!n.reacting || n.ragdoll == 0) return false;
        g.game.commands().ragdollControl(n.ragdoll, CONTROL_DIE, 1);
        n.reacting = false;
        held.remove(n);
        return true;
    }
}
