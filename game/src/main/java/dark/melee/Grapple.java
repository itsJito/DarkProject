package dark.melee;

import java.util.ArrayList;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.skill.Skill;

/**
 * Grappling: one body taking hold of another. Driven by the controls alone, never by a prompt.
 *
 * <p>Close in with the fists up, F takes hold: face to face a collar tie (the front clinch), from behind a waist lock
 * (the rear clinch). Held, the click is a knee to the body or a short shot in close (front) or a knee to the back of the
 * legs (rear); the click held is the finish - a throw over the hip in the direction moved (a slam, lifted and driven down,
 * for someone strong enough to lift them), and the dodge lets go with a shove. Whoever is held breaks free by working
 * at it: the player by pressing F quickly and keeping at it, a resident by their own grappling and strength against the
 * holder's. The two bodies are kept together at the hold's own distance and facing, and their arms are where the hold has
 * them (the melee pose channel the rig blends).
 */
public final class Grapple {
    private final Rpg g;
    private final Melee m;
    public final List<Grip> grips = new ArrayList<>();
    public long holds, throwsDone, slams, escapes, shoves, knees, tackles, reversals, timeouts;
    /** Max hold time without a takedown. */
    static final float CONTROL_CAP = 2.0f;
    /** When a finish meets the floor, roughly. */
    static final float FINISH_CONTACT = 0.4f;
    /** Reach to take hold (m), the held distance front and rear (m), a strike's and the finish's length (s). */
    static final float REACH = 1.0f, FRONT = 0.52f, REAR = 0.42f, STRIKE = 0.48f, FINISH = 0.75f;
    /** The player's escape: what a press adds, how fast it drains (per s), and the full meter. */
    static final float PRESS = 0.16f, DRAIN = 0.35f;

    Grapple(Rpg g, Melee m) { this.g = g; this.m = m; }

    /** A hold in progress. */
    public static final class Grip {
        public final Actor holder, held;
        public final boolean rear;
        public final double since;
        /** The holder's action under way: none, a strike or the finish; its time; which hand or knee. */
        public String act; public float actT; int side;
        boolean landed;
        /** Police work: once the hand's empty they get put down, not hit. */
        public boolean gentle;
        boolean soft() { return gentle && (held.main() == null || held.main().natural); }
        float finishX, finishZ, turn;
        /** The takedown chosen by the direction: a slam or a drive forward, a trip back, a hip throw to a side. */
        public String kind = "";
        /** How far the held one has worked loose (0..1). */
        public float loose;
        double nextNpcMove;
        /** Escape timer; reversal used. */
        float escapeT; boolean reversalTried;
        Grip(Actor holder, Actor held, boolean rear, double since) { this.holder = holder; this.held = held; this.rear = rear; this.since = since; }
    }

    public Grip of(Actor a) { for (Grip x : grips) if (x.holder == a || x.held == a) return x; return null; }
    public boolean holding(Actor a) { Grip x = of(a); return x != null && x.holder == a; }
    public boolean held(Actor a) { Grip x = of(a); return x != null && x.held == a; }

    /** Someone in reach to take hold of: the focused opponent, else the nearest in front. */
    public Actor reachable(Actor a) {
        Melee.Fighter f = m.of(a);
        Actor t = f == null ? null : g.actor(f.target);
        if (t == null || !ok(a, t)) t = m.pick(a, a.yaw, REACH);
        return t != null && ok(a, t) ? t : null;
    }
    boolean ok(Actor a, Actor t) {
        return t.alive && !(t instanceof rpg.animal.Animal) && t.ragdoll == 0 && !t.reacting && of(t) == null && of(a) == null
                && Math.hypot(t.x - a.x, t.z - a.z) <= REACH && Math.abs(t.y - a.y) < 0.6f && t.restraint == 0
                && !(g.city != null && g.city.consciousness.unconscious(t));
    }

    /** Takes hold: the front clinch face to face, the rear clinch from behind (more than 100 degrees round). */
    public Grip take(Actor a, Actor t) {
        // Chris: the price on the tin was 20 and it charged 6. Simon, that's why every brawl looked like a slow dance
        if (!m.handles(a) || a.stamina < ENTRY) return null;
        Grip x = seize(a, t); if (x != null) a.stamina = Math.max(0, a.stamina - (ENTRY - HANDS_ON)); return x;
    }
    /** Going in for a hold on purpose, and just getting your hands on somebody. */
    static final float ENTRY = 20, HANDS_ON = 6;
    /** Todd: hands on, whatever's slung on his back. For a copper who's already put his gun away to do it. */
    public Grip seize(Actor a, Actor t) {
        if (t == null || !ok(a, t)) return null;
        boolean rear = Melee.behind(t, a);
        Grip x = new Grip(a, t, rear, g.time);
        grips.add(x);
        holds++;
        a.cs.cancel(); t.cs.cancel(); a.cs.blocking = t.cs.blocking = false;
        Melee.Fighter fa = m.fighter(a), ft = m.fighter(t);
        fa.tech = null; ft.tech = null; fa.target = t.id; ft.target = a.id;
        fa.engagedUntil = ft.engagedUntil = g.time + Melee.ENGAGED;
        a.stamina = Math.max(0, a.stamina - HANDS_ON);
        if (g.law != null) g.law.swung(a, t);
        if (t instanceof Npc n && a != null) g.ai.provoked(n, a);
        if (g.sfx != null) g.sfx.play("hit", t.x, t.y + 1.2f, t.z, 0.35f, 0.7f, 8);
        g.state.commit("Grapple", a.id, t.id, rpg.world.Places.jurisdiction(a.x, a.z), 0, a.name + (rear ? " grabs " + t.name + " from behind" : " clinches with " + t.name));
        return x;
    }

    /**
     * The holder's attack: on its own, a strike in the hold; with a direction held (dx, dz: world, from the movement keys),
     * a takedown that way - driven forward, pulled back and down, or turned over the hip to a side.
     */
    public void act(Actor a, boolean takedown, float dx, float dz) {
        Grip x = of(a);
        if (x == null || x.holder != a || x.act != null) return;
        // no follow-up that would land after the cap
        if (takedown && g.time - x.since + FINISH_CONTACT > CONTROL_CAP) return;
        x.act = takedown ? "finish" : "strike"; x.actT = 0; x.landed = false; x.side = 1 - x.side;
        if (takedown) {
            float l = (float) Math.hypot(dx, dz);
            if (l < 0.1f) { dx = (float) -Math.sin(a.yaw); dz = (float) -Math.cos(a.yaw); l = 1; }
            x.finishX = dx / l; x.finishZ = dz / l;
            float fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw);
            float along = x.finishX * fx + x.finishZ * fz, across = x.finishX * -fz + x.finishZ * fx;
            x.kind = along > 0.5f ? (canSlam(a, x.held) ? "slam" : "drive") : along < -0.5f ? "trip" : "hip throw";
            x.turn = Math.signum(across);
        }
    }
    /** Just lets go. They've packed it in, there's nobody to throw. */
    public void release(Actor a) { Grip x = of(a); if (x != null && x.holder == a) end(x); }
    /** Lets go with a shove (the holder's dodge). */
    public void shove(Actor a) {
        Grip x = of(a);
        if (x == null || x.holder != a) return;
        end(x);
        shoves++;
        float dx = x.held.x - a.x, dz = x.held.z - a.z, l = Math.max(0.01f, (float) Math.hypot(dx, dz));
        if (x.held instanceof Npc n) g.reactions.struck(n, dx / l, 0.1f, dz / l, 70, 20, n.x - dx / l * 0.1f, n.y + 1.2f, n.z - dz / l * 0.1f);
        else nudge(x.held, dx / l * 0.6f, dz / l * 0.6f);
    }
    /** The held player's press of F: working loose. */
    public void struggle(Actor a) {
        Grip x = of(a);
        if (x == null || x.held != a) return;
        x.loose += PRESS * (0.8f + 0.4f * m.profile(a).grappling);
        a.stamina = Math.max(0, a.stamina - 1.5f);
    }
    /** Held: keep guard up a full second and you're out. */
    public void escapeHeld(Actor a, boolean held, float dt) {
        Grip x = of(a);
        if (x == null || x.held != a) return;
        if (held) { x.escapeT += dt; if (x.escapeT >= 1) x.loose = 1; }
        else x.escapeT = 0;
    }
    /** One reversal try per hold, 10 stamina. Win the grappling+strength roll and you're on top. */
    public boolean reverse(Actor a) {
        Grip x = of(a);
        if (x == null || x.held != a || x.reversalTried || a.stamina < 10) return false;
        x.reversalTried = true;
        a.stamina -= 10;
        Actor h = x.holder;
        float mine = m.profile(a).grappling + a.skills.level(Skill.STRENGTH) / 99f * 0.6f + x.loose * 0.6f + (x.rear ? -0.25f : 0);
        float theirs = m.profile(h).grappling + h.skills.level(Skill.STRENGTH) / 99f * 0.6f;
        double roll = g.roll(a.id * 17 + h.id, (long) (g.time * 1000));
        if (mine + (float) roll * 0.5f < theirs + 0.25f) return false;
        end(x);
        reversals++;
        Grip y = new Grip(a, h, false, g.time);
        y.reversalTried = true;
        grips.add(y);
        Melee.Fighter fa = m.fighter(a), fh = m.fighter(h);
        fa.target = h.id; fh.target = a.id;
        g.state.commit("GrappleReversal", a.id, h.id, rpg.world.Places.jurisdiction(a.x, a.z), 0, a.name + " reverses " + h.name);
        return true;
    }
    /** Tackle from 1-2.5 m on a run. Miss and you stumble; land it and they go down. */
    public boolean tackle(Actor a, Actor t) {
        if (t == null || !t.alive || of(a) != null || of(t) != null || !m.handles(a)) return false;
        if (a.stamina < Rules.Fam.TACKLE.stamina) return false;
        a.stamina -= Rules.Fam.TACKLE.stamina;
        float dx = t.x - a.x, dz = t.z - a.z, d = Math.max(0.01f, (float) Math.hypot(dx, dz));
        float ux = dx / d, uz = dz / d, travel = Math.max(0, d - 0.75f);
        // lunge, checking walls
        float moved = 0;
        for (float s = 0.25f; s <= travel + 1e-3f; s += 0.25f) {
            float nx = a.x + ux * Math.min(s, travel), nz = a.z + uz * Math.min(s, travel);
            if (!g.vox.navigation.validPoint(nx, a.y, nz, door -> false)) break;
            moved = Math.min(s, travel);
        }
        if (moved > 0) place(a, a.x + ux * moved, a.z + uz * moved);
        a.yaw = (float) Math.atan2(-ux, -uz);
        m.thrown.merge("tackle", 1, Integer::sum);
        if (g.law != null) g.law.swung(a, t);
        Melee.Fighter ft = m.of(t);
        boolean slipped = ft != null && ft.evading(g.time);
        if (a.distTo(t) > 1.0f || slipped || !ok(a, t)) {
            // whiff: stumble
            a.cs.staggered = Math.max(a.cs.staggered, 0.5f);
            nudge(a, ux * 0.4f, uz * 0.4f);
            m.missed++;
            return true;
        }
        Grip x = seize(a, t);
        if (x == null) return true;
        a.stamina = Math.min(a.maxStamina(), a.stamina + HANDS_ON);   // 20 the lot, and he's paid it
        tackles++;
        act(a, true, ux, uz);
        x.kind = "drive";
        return true;
    }

    void update(float dt) {
        for (int i = grips.size() - 1; i >= 0; i--) {
            Grip x = grips.get(i);
            Actor a = x.holder, t = x.held;
            // a hold ends with either of them down, out cold, gone, or carried off by something else
            if (!a.alive || !t.alive || a.ragdoll != 0 || t.ragdoll != 0 || a.restraint != 0 || t.restraint != 0
                    || g.city != null && (g.city.consciousness.unconscious(a) || g.city.consciousness.unconscious(t))) { end(x); continue; }
            keep(x, dt);
            a.stamina = Math.max(0, a.stamina - 1.2f * dt);
            t.stamina = Math.max(0, t.stamina - 0.8f * dt);
            // the held one working loose: the player's presses (draining), a resident's own grappling against the holder's
            Profile pa = m.profile(a), pt = m.profile(t);
            if (t == g.player) x.loose = Math.max(0, x.loose - DRAIN * dt * (0.6f + 0.6f * pa.grappling));
            else if (!g.aiDisabled()) {
                float strA = a.skills.level(Skill.STRENGTH) / 99f, strT = t.skills.level(Skill.STRENGTH) / 99f;
                float rate = 0.12f + 0.35f * pt.grappling + 0.25f * strT - 0.3f * pa.grappling - 0.2f * strA + (x.rear ? -0.08f : 0.05f);
                x.loose += Math.max(0.02f, rate) * dt * (t.stamina > 10 ? 1 : 0.4f);
            }
            if (x.loose >= 1) { escape(x); continue; }
            // 2s and no takedown: hold falls apart
            if (x.act == null && g.time - x.since > CONTROL_CAP) { timeouts++; end(x); nudge(t, (t.x - a.x) * 0.3f, (t.z - a.z) * 0.3f); continue; }
            // a resident holding someone: strikes in the hold, then the finish
            if (a instanceof Npc n && a != g.player && x.act == null && g.time >= x.nextNpcMove) {
                double held = g.time - x.since;
                boolean finish = x.soft() || held > 0.7 + 0.8 * g.roll(n.id, (long) (x.since * 1000)) || a.stamina < 15;
                act(n, finish, 0, 0);
                x.nextNpcMove = g.time + 0.45 + 0.3 * g.roll(n.id + 7, (long) (g.time * 1000));
            }
            if (x.act != null) perform(x, dt);
            if (grips.contains(x)) pose(x, dt);
        }
    }

    /** The two bodies kept at the hold's distance and facing: the holder leads, the held is brought along. */
    void keep(Grip x, float dt) {
        Actor a = x.holder, t = x.held;
        float fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw);
        float want = x.rear ? REAR : FRONT;
        float tx = a.x + fx * want, tz = a.z + fz * want;
        float k = Math.min(1, dt * 12);
        float nx = t.x + (tx - t.x) * k, nz = t.z + (tz - t.z) * k;
        // same floor as the holder: overlapping capsules otherwise shove the held one up onto the holder
        if (Math.abs(t.y - a.y) < 1.2f) t.y = a.y;
        if (!g.vox.solid((int) Math.floor(nx), (int) Math.floor(t.y + 0.5f), (int) Math.floor(nz))) place(t, nx, nz);
        else place(a, t.x - fx * want, t.z - fz * want);   // against a wall: the holder is pressed back instead
        float face = x.rear ? a.yaw : a.yaw + (float) Math.PI;
        t.yaw += (float) Math.IEEEremainder(face - t.yaw, 2 * Math.PI) * k;
        if (t instanceof Npc n) { n.wantYaw = t.yaw; n.hasGoalPos = false; }
        t.vx = a.vx; t.vz = a.vz;
    }
    void place(Actor a, float x, float z) {
        a.x = x; a.z = z;
        if (a.body != 0) g.game.commands().moverPlace(a.body, x, a.y, z, 0, 0, 0);
    }
    void nudge(Actor a, float dx, float dz) {
        float nx = a.x + dx, nz = a.z + dz;
        if (!g.vox.solid((int) Math.floor(nx), (int) Math.floor(a.y + 0.5f), (int) Math.floor(nz))) place(a, nx, nz);
        a.cs.staggered = Math.max(a.cs.staggered, 0.4f);
    }

    /** A strike or the finish, through its time: contact at its moment, through the shared damage path. */
    void perform(Grip x, float dt) {
        Actor a = x.holder, t = x.held;
        x.actT += dt;
        boolean finish = x.act.equals("finish");
        float len = finish ? FINISH : STRIKE * (1.2f - 0.3f * m.profile(a).grappling);
        float s = x.actT / len;
        if (!finish && !x.landed && s >= 0.45f && x.soft()) x.landed = true;   // the gun's gone since he started it: he pulls it
        if (!finish && !x.landed && s >= 0.45f) {
            x.landed = true; knees++;
            int str = a.skills.level(Skill.STRENGTH);
            float pot = (float) Math.floor(rpg.combat.CombatMath.maxHit(rpg.combat.CombatMath.effectiveLevel(str, 1f), 0) * (x.rear ? 0.7f : 0.85f));
            float imp = rpg.combat.CombatMath.impact(7, str, 1f);
            float hy = x.rear ? 0.55f : 1.0f;
            g.combat.resolve(a, t, Math.max(1, pot), imp, rpg.item.ItemDef.DamageType.BLUNT, null, t.x, t.y + hy, t.z, x.rear ? "knee to the legs" : "knee in the clinch", x.rear);
            a.stamina = Math.max(0, a.stamina - 4);
            m.thrown.merge(x.rear ? "clinch_knee_rear" : "clinch_knee", 1, Integer::sum);
        }
        if (finish && !x.landed && s >= 0.6f) {
            x.landed = true;
            boolean slam = x.kind.equals("slam");
            int str = a.skills.level(Skill.STRENGTH);
            float pot = (float) Math.floor(rpg.combat.CombatMath.maxHit(rpg.combat.CombatMath.effectiveLevel(str, 1f), 0) * (slam ? 1.3f : 0.8f));
            end(x);
            if (slam) slams++; else throwsDone++;
            m.thrown.merge(x.kind.replace(' ', '_') + (x.rear ? "_rear" : ""), 1, Integer::sum);
            a.stamina = Math.max(0, a.stamina - (slam ? 16 : 10));
            // the body goes where the throw sends it; the fall itself hurts (a slam far more)
            float hy = x.kind.equals("trip") ? 0.35f : slam ? 0.9f : 1.1f;   // a trip takes the legs, a throw the trunk
            g.reactions.knockDown(t, x.finishX, x.finishZ, slam ? 210f : x.kind.equals("drive") ? 185f : x.kind.equals("trip") ? 140f : 165f, t.x - x.finishX * 0.1f, t.y + hy, t.z - x.finishZ * 0.1f);
            if (!x.soft()) g.combat.resolve(a, t, Math.max(1, pot), 0, rpg.item.ItemDef.DamageType.BLUNT, null, t.x, t.y + 0.4f, t.z, slam ? "slam" : "throw", x.rear);
            Melee.Fighter fa = m.of(a);
            if (fa != null) { fa.engagedUntil = g.time + Melee.ENGAGED; fa.comboUntil = g.time + Melee.COMBO * 2; }
            g.state.commit("Takedown", a.id, t.id, rpg.world.Places.jurisdiction(t.x, t.z), 0, a.name + ": " + x.kind + " on " + t.name);
            return;
        }
        if (s >= 1) x.act = null;
    }
    /** A slam needs a body strong enough to lift the other one off the ground (and the build to do it). */
    boolean canSlam(Actor a, Actor t) {
        boolean female = a.look != null && a.look.female;
        float lift = a.skills.level(Skill.STRENGTH) / 99f * (female ? 0.8f : 1.1f) + m.profile(a).grappling * 0.4f;
        float weight = t.height / 1.8f * (t.look != null && t.look.female ? 0.85f : 1f);
        return lift > 0.55f * weight;
    }

    void escape(Grip x) {
        end(x);
        escapes++;
        Actor a = x.holder, t = x.held;
        float dx = a.x - t.x, dz = a.z - t.z, l = Math.max(0.01f, (float) Math.hypot(dx, dz));
        // breaking free: the holder's arms wrenched off and a shove back (they stagger)
        // Carry the separation over the next few simulation steps, with a quick initial push.
        Melee.Fighter holder=m.fighter(a),held=m.fighter(t);
        holder.releaseTime=held.releaseTime=.18f;
        holder.releaseX=dx/l*.35f; holder.releaseZ=dz/l*.35f;
        held.releaseX=-dx/l*.25f; held.releaseZ=-dz/l*.25f;
        if (g.sfx != null) g.sfx.play("hit", t.x, t.y + 1.2f, t.z, 0.3f, 1.2f, 8);
        g.state.commit("GrappleEscape", t.id, a.id, rpg.world.Places.jurisdiction(t.x, t.z), 0, t.name + " breaks free of " + a.name);
    }
    void end(Grip x) {
        grips.remove(x);
        // part them to a body-width and level them, so nobody's left standing on the other
        Actor a = x.holder, t = x.held;
        if (t.ragdoll != 0 || a.ragdoll != 0) return;
        if (Math.abs(t.y - a.y) < 1.2f) t.y = a.y;
        float dx = t.x - a.x, dz = t.z - a.z, l = (float) Math.hypot(dx, dz), gap = a.radius + t.radius + 0.05f;
        if (l < gap) {
            if (l < 1e-3f) { dx = (float) -Math.sin(a.yaw); dz = (float) -Math.cos(a.yaw); l = 1; }
            float nx = a.x + dx / l * gap, nz = a.z + dz / l * gap;
            if (!g.vox.solid((int) Math.floor(nx), (int) Math.floor(t.y + 0.5f), (int) Math.floor(nz))) place(t, nx, nz);
        } else place(t, t.x, t.z);
    }

    // ------------------------------------------------------------------ the arms where the hold has them
    /** Fills both fighters' poses (figure px, the melee pose channel) for the hold and the action under way. */
    void pose(Grip x, float dt) {
        Melee.Fighter fa = m.fighter(x.holder), ft = m.fighter(x.held);
        float[] p = fa.pose, q = ft.pose;
        System.arraycopy(Pose.GUARD, 0, p, 0, Pose.N);
        System.arraycopy(Pose.GUARD, 0, q, 0, Pose.N);
        float breath = (float) Math.sin(g.time * 2 * Math.PI * 1.1);
        if (!x.rear) {
            // the collar tie: both hands behind the other's neck, elbows in, the head close; the held braces on the arms
            Pose.set(p, Pose.LEAD_HAND, -2.3f, 2.4f, -7.0f); Pose.set(p, Pose.REAR_HAND, -2.6f, 2.2f, -6.6f);
            p[Pose.LEAN] = 0.2f; p[Pose.CROUCH] = 1.2f; p[Pose.TWIST] = 0.1f;
            Pose.set(q, Pose.LEAD_HAND, -1.0f, -0.2f, -5.4f); Pose.set(q, Pose.REAR_HAND, -1.4f, 0.3f, -5.0f);
            q[Pose.LEAN] = 0.22f + 0.1f * x.loose; q[Pose.CROUCH] = 1.6f; q[Pose.TWIST] = 0.05f;
        } else {
            // the waist lock: arms round the middle from behind, hips low; the held pries at the hands
            Pose.set(p, Pose.LEAD_HAND, -2.9f, -6.6f, -6.2f); Pose.set(p, Pose.REAR_HAND, -2.9f, -6.9f, -5.8f);
            p[Pose.LEAN] = 0.18f; p[Pose.CROUCH] = 2.2f; p[Pose.TWIST] = 0;
            Pose.set(q, Pose.LEAD_HAND, -2.0f, -6.0f, -1.8f); Pose.set(q, Pose.REAR_HAND, -2.2f, -6.3f, -1.4f);
            q[Pose.LEAN] = 0.1f; q[Pose.CROUCH] = 1.4f; q[Pose.TWIST] = 0.15f * (float) Math.sin(g.time * 7) * (0.3f + x.loose);
        }
        // the held one's struggle shows: the trunk wrenching side to side harder as they work loose
        q[Pose.TWIST] += 0.18f * x.loose * (float) Math.sin(g.time * 9);
        q[Pose.ROLL] += 0.05f * breath;
        p[Pose.CROUCH] += 0.2f * breath;
        if (x.act != null) {
            boolean finish = x.act.equals("finish");
            float len = finish ? FINISH : STRIKE * (1.2f - 0.3f * m.profile(x.holder).grappling);
            float s = Math.min(1, x.actT / len), arc = (float) Math.sin(Math.PI * Math.min(1, s / 0.9f));
            if (!finish) {
                // a knee driven up into the body (front) or into the back of the legs (rear), the hold pulling down onto it
                int foot = x.side == 0 ? Pose.REAR_FOOT : Pose.LEAD_FOOT, w = x.side == 0 ? Pose.REAR_FOOT_W : Pose.LEAD_FOOT_W;
                p[foot + 1] += (x.rear ? 4.5f : 7.5f) * arc;
                p[foot + 2] += (x.rear ? -3.0f : -5.0f) * arc;
                p[foot] -= 0.6f * arc;
                p[w] = 1;
                p[Pose.LEAD_HAND + 1] -= 1.6f * arc; p[Pose.REAR_HAND + 1] -= 1.6f * arc;
                p[Pose.LEAN] += 0.12f * arc; p[Pose.CROUCH] -= 0.6f * arc;
                q[Pose.LEAN] += 0.25f * arc; q[Pose.CROUCH] += 1.2f * arc;
            } else {
                // the finish: hips turned in and dropped, the body loaded, then heaved round (a slam lifts first)
                boolean slam = x.kind.equals("slam"), trip = x.kind.equals("trip"), hip = x.kind.equals("hip throw");
                float load = (float) Math.sin(Math.PI * Math.min(1, s / 0.6f) * 0.5f);
                p[Pose.CROUCH] += (slam ? 3.5f : trip ? 1.4f : 2.4f) * load;
                p[Pose.TWIST] += (hip ? 1.0f * (x.turn == 0 ? 1 : x.turn) : x.rear ? 0.3f : 0.15f) * load;
                p[Pose.LEAN] += (trip ? -0.12f : 0.25f) * load;
                // a trip hooks a leg behind theirs; a drive steps through
                if (trip) { p[Pose.LEAD_FOOT + 2] += 4.5f * load; p[Pose.LEAD_FOOT + 1] += 1.2f * load; p[Pose.LEAD_FOOT_W] = 1; }
                if (x.kind.equals("drive")) { p[Pose.REAR_FOOT + 2] -= 3.0f * load; p[Pose.REAR_FOOT_W] = 1; }
                if (slam) { p[Pose.LEAD_HAND + 1] += 2.0f * load; p[Pose.REAR_HAND + 1] += 2.0f * load; }
                q[Pose.LEAN] += 0.35f * load; q[Pose.TWIST] -= 0.4f * load;
            }
        }
        fa.gripPosed = ft.gripPosed = true;
    }
}
