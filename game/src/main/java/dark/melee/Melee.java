package dark.melee;

import dark.City;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.Body;
import rpg.ai.Npc;
import rpg.combat.CombatMath;
import rpg.combat.HitVolumes;
import rpg.skill.Skill;

/**
 * The melee controller (GDD 4.18.3, MeleeController of 4.18): unarmed fighting for the player and every resident alike.
 * An intention (attack, heavy attack, focus, defend, grapple) is not an animation: the controller picks the technique the
 * moment allows - the distance and angle to the opponent, the room around, how they are moving, what was just thrown,
 * whether a counter is open, whether the opponent is down - weighted by the fighter's own profile (disciplines,
 * proficiency, the repertoire their body defaults to) and recent history, and plays it through its phases. Contact is made
 * by the striking hand, elbow, knee or foot where the pose has it, swept from frame to frame against the opponent's hit
 * volumes, and resolved once through the shared damage path (CombatSystem.resolve: guard, dodge, damage, reaction, crime).
 * An intention given during an action is buffered for the next compatible moment, so presses chain into combinations.
 */
public final class Melee {
    private final Rpg g;
    private final City city;
    public final Map<Long, Profile> profiles = new HashMap<>();
    final Map<Long, Fighter> fighters = new LinkedHashMap<>();
    /** Telemetry for the checks: techniques thrown and landed by id. */
    public final Map<String, Integer> thrown = new HashMap<>(), landed = new HashMap<>();
    public int counters, combos, missed;
    /** How long after an action the guard stays up (s), the buffer for a press during an action (s), the counter window (s). */
    static final float ENGAGED = 4f, BUFFER = 0.45f, COUNTER = 0.75f, COMBO = 0.6f;

    /** Holds: the clinch, the waist lock, the takedowns out of them. */
    public final Grapple grapple;

    public Melee(Rpg g, City city) { this.g = g; this.city = city; this.grapple = new Grapple(g, this); }

    /** One fighter's state: the action under way, the press waiting, the combination so far, the counter open. */
    public static final class Fighter {
        public final Actor a;
        public long target;
        public Technique tech;
        /** Seconds into the action, its length for this fighter, and its pose. */
        public float t, length;
        public final float[] pose = new float[Pose.N];
        float stance;
        double engagedUntil, focusUntil, counterUntil, comboUntil, queuedAt = -9;
        long counterOn;
        Boolean queued;   // the buffered press: light (false) or heavy (true)
        float quality = 1;
        public int combo;
        final ArrayDeque<String> recent = new ArrayDeque<>();
        final Set<Long> struck = new HashSet<>();
        float[] prevStrike;
        float advanceLeft;
        boolean wasBlocking; float wasDodge;
        /** Set by the grapple when it has posed this fighter for the frame. */
        boolean gripPosed;
        /** The pose as shown (eased toward the pose wanted). */
        final float[] shown = new float[Pose.N];
        boolean shownInit;
        double reactAt = -1; long reactTo;
        Fighter(Actor a) { this.a = a; }
        public boolean busy() { return tech != null; }
        /** 0..1 through the action. */
        public float s() { return tech == null ? 0 : Math.min(1, t / Math.max(1e-3f, length)); }
    }

    // ------------------------------------------------------------------ profiles
    /** Someone's combat profile, generated once from who they are (and kept). */
    public Profile profile(Actor a) {
        return profiles.computeIfAbsent(a.id, id -> {
            String work = "";
            if (a instanceof Npc n) {
                if (n.soldier) work = "military";
                else if (n.watch()) work = "police";
                else if (n.role == Npc.Role.THUG || n.role == Npc.Role.MUGGER || n.role == Npc.Role.THIEF) work = "criminal";
            }
            return Profile.generate(id, work, a.look != null && a.look.female, Math.min(1, a.maxStamina() / 150f));
        });
    }
    public Fighter fighter(Actor a) { return fighters.computeIfAbsent(a.id, k -> new Fighter(a)); }
    public Fighter of(Actor a) { return fighters.get(a.id); }
    /** Whether the controller fights for this actor now: a person (not an animal), unarmed (fists), alive. */
    public boolean handles(Actor a) {
        return a.alive && !(a instanceof rpg.animal.Animal) && a.main() == null && (a.off() == null) && a.restraint == 0 && a.riding == 0;
    }

    // ------------------------------------------------------------------ intentions
    /** Melee Focus: a soft lock on the opponent nearest the facing (and the stance), while it is held. */
    public void focus(Actor a, float facingYaw) {
        Fighter f = fighter(a);
        Actor t = pick(a, facingYaw, 4.5f);
        if (t != null) f.target = t.id;
        f.focusUntil = g.time + 0.25;
        f.engagedUntil = Math.max(f.engagedUntil, g.time + 1.0);
    }
    /** Attack (light) or heavy attack: started now if the body is free, else buffered for the next compatible moment. */
    public boolean attack(Actor a, boolean heavy, float facingYaw, float moveX, float moveZ) {
        if (!handles(a) || a.reacting || a.ragdoll != 0) return false;
        // in a hold: the attack is the hold's (a strike; with a direction, a takedown that way); held, there is none
        if (grapple.of(a) != null) {
            if (grapple.holding(a)) grapple.act(a, moveX != 0 || moveZ != 0, moveX, moveZ);
            return true;
        }
        Fighter f = fighter(a);
        // a heavy attack sprinting in at someone locked on and close: a tackle (taken hold of on the run and driven down)
        if (heavy && !f.busy() && Math.hypot(a.vx, a.vz) > 4.5f && g.actor(f.target) instanceof Actor tt && a.distTo(tt) < 2.2f
                && proficiency(profile(a), Techniques.byId("running_cross")) >= 0 && grapple.take(a, tt) != null) {
            grapple.act(a, true, tt.x - a.x, tt.z - a.z);
            return true;
        }
        if (f.busy()) {
            // pressed during an action: kept for the follow-through (a combination), not thrown over the top of this one
            f.queued = heavy; f.queuedAt = g.time;
            return true;
        }
        Actor t = target(a, f, facingYaw);
        Technique tech = choose(a, f, t, heavy, moveX, moveZ);
        if (tech == null) return false;
        begin(a, f, t, tech);
        return true;
    }
    /** For the brain: an NPC's swing at whoever it is fighting goes through the same controller. */
    public boolean npcAttack(Npc n, Actor t, boolean heavy) {
        Fighter f = fighter(n);
        if (t != null) f.target = t.id;
        // a fighter who likes to clinch closes and takes hold when the distance allows
        if (t != null && grapple.of(n) == null && !f.busy() && n.distTo(t) < 1.0f
                && g.roll(n.id * 13 + f.combo, (long) (g.time * 1000)) < 0.35f * profile(n).clinch && grapple.take(n, t) != null) return true;
        return attack(n, heavy, n.yaw, 0, 0);
    }

    /** A given technique thrown now at a given opponent (the checks' and the console's; the body must be free). */
    public boolean force(Actor a, Actor t, Technique x) {
        if (!handles(a)) return false;
        Fighter f = fighter(a);
        if (f.busy()) return false;
        begin(a, f, t, x);
        return true;
    }

    Actor target(Actor a, Fighter f, float facingYaw) {
        Actor t = g.actor(f.target);
        if (t != null && t.alive && a.distTo(t) < 4.5f && (g.time < f.focusUntil || g.time < f.engagedUntil)) return t;
        t = pick(a, facingYaw, 3.2f);
        f.target = t == null ? 0 : t.id;
        return t;
    }
    /** The opponent a facing points at: near, in front (within 70 degrees), weighted to whoever is already fighting them. */
    Actor pick(Actor a, float yaw, float range) {
        float fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw);
        Actor best = null; float bestScore = Float.MAX_VALUE;
        for (Actor v : g.actors()) {
            // a person; or the police dog that has hold of them (they can fight it off)
            if (v == a || !v.alive || v.dummy || v instanceof rpg.animal.Animal an && !city.k9.holding(an, a)) continue;
            float dx = v.x - a.x, dz = v.z - a.z, d = (float) Math.hypot(dx, dz);
            if (d > range || d < 0.05f || Math.abs(v.y - a.y) > 1.5f) continue;
            float cos = (dx * fx + dz * fz) / d;
            if (cos < 0.34f) continue;
            float score = d * (1.6f - cos) * (v instanceof Npc vn && vn.fightTarget == a.id || v.cs.lastAttack > g.time - 3 ? 0.6f : 1);
            if (score < bestScore) { bestScore = score; best = v; }
        }
        return best;
    }

    // ------------------------------------------------------------------ selection
    /** Whether a body is down: on the ground (a fall, a knockdown) or lying. */
    static boolean down(Actor t) { return t != null && (t.ragdoll != 0 || t.proneTilt > 0.6f || t.wentDown && t.reacting); }

    /**
     * The technique this moment allows, by weighted choice among the eligible: in reach (or within a bounded step), the
     * room it needs, the proficiency, the stamina; weighted by the fighter's disciplines and repertoire, the flow from the
     * last action, a counter open, a run-up, the direction held, and against repeating what was just thrown.
     */
    Technique choose(Actor a, Fighter f, Actor t, boolean heavy, float moveX, float moveZ) {
        Profile p = profile(a);
        float d = t == null ? 1.0f : (float) Math.hypot(t.x - a.x, t.z - a.z);
        boolean tDown = down(t);
        boolean running = Math.hypot(a.vx, a.vz) > 4.0f;
        boolean counter = g.time < f.counterUntil && t != null && t.id == f.counterOn;
        boolean flowing = g.time < f.comboUntil && !f.recent.isEmpty();
        Technique last = flowing ? Techniques.byId(f.recent.peekLast()) : null;
        boolean female = a.look != null && a.look.female;
        Discipline main = p.main();
        // the direction held, in the fighter's own frame: forward (toward the opponent) or back, and to the side
        float fwd = 0, side = 0;
        if (moveX != 0 || moveZ != 0) { float fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw); fwd = moveX * fx + moveZ * fz; side = moveX * -fz + moveZ * fx; }
        List<Technique> can = new ArrayList<>(); List<Float> w = new ArrayList<>(); float total = 0;
        // A timely defence earns first choice of a compatible counter against that attacker.
        for (int pass = counter && !heavy ? -1 : 0; pass < 2 && can.isEmpty(); pass++) {
            for (Technique x : Techniques.ALL) {
                if (pass < 0 && x.family != Technique.Family.COUNTER) continue;
                if (x.family == Technique.Family.GRAPPLE) continue;
                if (tDown != (x.against == Technique.Against.DOWN)) continue;
                if (pass == 0 && x.heavy != heavy) continue;          // a heavy asked for: a heavy, if any fits; else the best light
                if (x.family == Technique.Family.COUNTER && !counter) continue;
                if (x.family == Technique.Family.RUNNING && !running) continue;
                float prof = proficiency(p, x);
                if (prof < x.needs) continue;
                if (a.stamina < x.stamina * 0.5f) continue;
                if (t != null && (d < x.near * 0.75f || d > x.far + x.advance + 0.6f)) continue;
                if (!room(a, x.room)) continue;
                float wt = 1;
                wt *= female ? x.female : x.male;
                wt *= x.leg() ? 0.25f + 1.5f * main.kicks() : 0.5f + main.strikes();
                if (t != null) wt *= Math.max(0.15f, 1 - Math.abs(d - x.ideal) / Math.max(0.2f, x.far - x.near));
                if (last != null && last.flowsTo.contains(x.family)) wt *= 2.6f;
                if (last != null && last.lead() == x.lead() && !x.leg()) wt *= 0.55f;   // the hands alternate
                int seen = 0; for (String r : f.recent) if (r.equals(x.id)) seen++;
                wt *= seen == 0 ? 1 : seen == 1 ? 0.45f : 0.18f;
                if (running) wt *= x.family == Technique.Family.RUNNING ? 6 : 0.5f;
                if (fwd > 0.3f) wt *= x.advance > 0.1f || x.family == Technique.Family.FRONT_KICK ? 1.8f : 1;
                if (fwd < -0.3f) wt *= x.family == Technique.Family.FRONT_KICK || x.family == Technique.Family.JAB ? 1.8f : 0.8f;
                if (Math.abs(side) > 0.3f) wt *= x.family == Technique.Family.HOOK || x.family == Technique.Family.BODY_KICK || x.family == Technique.Family.LOW_KICK ? 1.7f : 1;
                // a trained fighter's own habits: the discipline's own techniques favoured
                if (x.disciplines.contains(main) && main != Discipline.UNTRAINED) wt *= 1.4f;
                if (main == Discipline.UNTRAINED && x.id.equals("haymaker")) wt *= 2.2f;
                can.add(x); w.add(wt); total += wt;
            }
        }
        if (can.isEmpty()) return null;
        double r = g.roll(a.id * 7919 + f.combo, (long) (g.time * 1000)) * total;
        for (int i = 0; i < can.size(); i++) { r -= w.get(i); if (r <= 0) return can.get(i); }
        return can.get(can.size() - 1);
    }
    /** How well someone can throw a technique: their best discipline that knows it, through the limb's competency. */
    static float proficiency(Profile p, Technique x) {
        float d = p.best(x.disciplines);
        float limb = x.leg() ? p.kicking : x.against == Technique.Against.DOWN ? p.ground : p.striking;
        return Math.max(0, Math.min(1, 0.5f * d + 0.5f * limb));
    }
    /** Clear room around the body at the chest and the knees, out to r metres (eight directions). */
    boolean room(Actor a, float r) {
        if (r <= 0.6f) return true;
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4;
            float x = a.x + (float) Math.cos(ang) * r, z = a.z + (float) Math.sin(ang) * r;
            if (g.vox.solid((int) Math.floor(x), (int) Math.floor(a.y + 1.2f), (int) Math.floor(z)) || g.vox.solid((int) Math.floor(x), (int) Math.floor(a.y + 0.5f), (int) Math.floor(z))) return false;
        }
        return true;
    }

    void begin(Actor a, Fighter f, Actor t, Technique tech) {
        Profile p = profile(a);
        float prof = proficiency(p, tech);
        f.tech = tech; f.t = 0; f.struck.clear(); f.prevStrike = null;
        f.quality = prof;
        // the untrained are slower through the same action (a telegraphed wind-up, a slow recovery); the trained are crisp
        f.length = tech.seconds * (1.3f - 0.42f * prof) * (a.stamina < 20 ? 1.15f : 1);
        f.advanceLeft = tech.advance;
        if (t != null) {
            float d = (float) Math.hypot(t.x - a.x, t.z - a.z);
            // outside its reach: a bounded step in (never more than 0.6 m past the technique's own travel)
            float contactGap = Math.max(a.radius + t.radius, tech.ideal - tech.advance - 0.10f);
            f.advanceLeft = Math.min(tech.advance + 0.6f, Math.max(tech.advance, d - contactGap));
            f.target = t.id;
        }
        a.stamina = Math.max(0, a.stamina - tech.stamina * (1.15f - 0.3f * prof));
        a.cs.regenDelay = 0.9f;
        a.cs.lastAttack = g.time;
        f.engagedUntil = g.time + ENGAGED;
        boolean chained = g.time < f.comboUntil;
        f.combo = chained ? f.combo + 1 : 1;
        if (f.combo >= 2 && chained) combos++;
        if (g.time < f.counterUntil && tech.family == Technique.Family.COUNTER) { counters++; f.counterUntil = 0; }
        f.recent.addLast(tech.id); while (f.recent.size() > 4) f.recent.removeFirst();
        thrown.merge(tech.id, 1, Integer::sum);
        // the law notes who swung first; the AI sees the swing coming (shown arms)
        if (g.law != null) g.law.swung(a, t);
        g.ai.arms.shown(a, rpg.ai.Arms.Kind.SWING);
        g.interact.cancel(a, "fighting");
        if (g.sfx != null) g.sfx.play(tech.heavy ? "swing.heavy" : "swing.light", a.x, a.y + 1.3f, a.z, tech.leg() ? 0.35f : 0.25f, tech.leg() ? 0.85f : 1.1f, 12);
    }

    // ------------------------------------------------------------------ the tick
    public void update(float dt) {
        grapple.update(dt);
        for (var it = fighters.values().iterator(); it.hasNext(); ) {
            Fighter f = it.next();
            Actor a = f.a;
            if (!a.alive || a instanceof Npc n && !n.loaded) { clear(a); it.remove(); continue; }
            boolean able = handles(a) && !a.reacting && a.ragdoll == 0 && grapple.of(a) == null;
            if (!able && f.tech != null) f.tech = null;
            defend(f);
            if (f.tech != null) step(a, f, dt);
            // the buffered press: thrown at the follow-through of the last action (a combination), or as soon as the body is free
            if (f.queued != null && g.time - f.queuedAt > BUFFER) f.queued = null;
            if (f.queued != null && able && (f.tech == null || f.s() >= f.tech.keyT[3])) {
                boolean heavy = f.queued; f.queued = null;
                Actor t = target(a, f, a.yaw);
                Technique next = choose(a, f, t, heavy, 0, 0);
                if (next != null) { f.comboUntil = g.time + COMBO; begin(a, f, t, next); }
            }
            boolean engaged = f.gripPosed || able && (g.time < f.engagedUntil || g.time < f.focusUntil || f.tech != null);
            f.stance += ((engaged ? 1 : 0) - f.stance) * (1 - (float) Math.exp(-(engaged ? 9 : 4) * dt));
            write(a, f);
            if (!engaged && f.stance < 0.01f && f.tech == null) { clear(a); it.remove(); }
        }
    }

    void step(Actor a, Fighter f, float dt) {
        Technique x = f.tech;
        float s0 = f.s();
        f.t += dt;
        float s = f.s();
        Actor t = g.actor(f.target);
        // A fallen person's mover can be half a body length away from their chest.
        float[] torso = t != null && x.against == Technique.Against.DOWN && g.reactions != null ? g.reactions.torso(t) : null;
        float tx = torso != null ? torso[0] : t != null ? t.x : a.x;
        float tz = torso != null ? torso[2] : t != null ? t.z : a.z;
        // facing the opponent through the action, at a turn a body can make (no snapping round)
        if (t != null && t.alive && s < x.keyT[3]) {
            float want = (float) Math.atan2(a.x - tx, a.z - tz);
            float dy = (float) Math.IEEEremainder(want - a.yaw, 2 * Math.PI);
            float turn = Math.max(-6 * dt, Math.min(6 * dt, dy));
            a.yaw += turn;
            if (a instanceof Npc n) n.wantYaw = a.yaw;
        }
        // travel into it: through the commitment, the body carried toward the opponent (never into them)
        if (f.advanceLeft > 0 && s > x.keyT[1] * 0.5f && s0 < x.keyT[2]) {
            float start = Math.max(s0, x.keyT[1] * 0.5f);
            float share = (Math.min(s, x.keyT[2]) - start) / Math.max(1e-3f, x.keyT[2] - start);
            float m = Math.min(4.5f * dt, f.advanceLeft * Math.max(0, share));
            if (t != null) {
                float clearance = torso == null ? Math.max(a.radius + t.radius, x.near - x.advance) : a.radius + 0.15f;
                m = Math.min(m, Math.max(0, (float) Math.hypot(tx - a.x, tz - a.z) - clearance));
            }
            float fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw);
            float nx = a.x + fx * m, nz = a.z + fz * m;
            if (m > 0 && a.grounded && g.vox.navigation.validPoint(nx, a.y, nz, door -> false)) {
                // Keep the physics mover and the rendered step together across engine frames.
                g.nudge(a, nx, nz);
            }
            f.advanceLeft -= m;
        }
        Pose.eval(x, s, f.pose);
        execution(f);
        // contact: the striking point swept from where it was to where it is, against everyone it passes through
        if (s < x.contactFrom()) {
            f.prevStrike = strikePoint(a, f);
        } else if (s0 <= x.contactTo()) {
            float[] now = strikePoint(a, f);
            float[] from = f.prevStrike != null ? f.prevStrike : now;
            float dx = now[0] - from[0], dy = now[1] - from[1], dz = now[2] - from[2], len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len > 1e-4f) for (Actor v : g.actors()) {
                if (v == a || !v.alive || f.struck.contains(v.id) || v instanceof rpg.animal.Animal && v != t) continue;
                if (Math.hypot(v.x - a.x, v.z - a.z) > 2.6f) continue;
                float hit = HitVolumes.ray(g, v, from[0], from[1], from[2], dx / len, dy / len, dz / len, len, 2 * Body.PX);
                if (!Float.isFinite(hit)) continue;
                if (!g.vox.clear(a.x, a.y + a.height * 0.65f, a.z,
                        from[0] + dx / len * hit, from[1] + dy / len * hit, from[2] + dz / len * hit)) continue;
                f.struck.add(v.id);
                land(a, f, v, from[0] + dx / len * hit, from[1] + dy / len * hit, from[2] + dz / len * hit, dx / len, dz / len);
            }
            f.prevStrike = now;
        } else if (s > x.contactTo() && f.prevStrike != null) {
            if (f.struck.isEmpty()) missed++;
            f.prevStrike = null;
        }
        if (f.t >= f.length) {
            f.tech = null; f.t = 0;
            f.comboUntil = g.time + COMBO;
        }
    }

    /** How the fighter's proficiency shows in the pose: the untrained drop the free hand, lean on past it, square up. */
    void execution(Fighter f) {
        float sloppy = 1 - f.quality;
        if (sloppy <= 0.01f) return;
        Technique x = f.tech;
        int free = x.lead() ? Pose.REAR_HAND : Pose.LEAD_HAND;
        if (!x.leg()) { f.pose[free + 1] -= 2.4f * sloppy; f.pose[free] += 1.2f * sloppy; f.pose[free + 2] += 1.0f * sloppy; }
        float through = Math.max(0, Math.min(1, (f.s() - x.keyT[2]) / Math.max(1e-3f, x.keyT[4] - x.keyT[2])));
        f.pose[Pose.LEAN] += 0.12f * sloppy * (float) Math.sin(Math.PI * through);
        f.pose[Pose.TWIST] -= 0.15f * sloppy;
    }

    /**
     * The striking point in the world: the fist, elbow, knee or shin. Where the figure was drawn this frame, exactly
     * where it is drawn (the rendered joints); otherwise reckoned from the pose.
     */
    float[] strikePoint(Actor a, Fighter f) {
        Technique x = f.tech;
        Profile p = profile(a);
        float[] pts = a.posePts;
        if (pts != null && g.time - a.poseAt <= 0.06 && pts.length >= astratto.bridge.AstrattoNative.RD_PARTICLES * 3) {
            boolean left = x.lead() == !p.southpaw;
            int joint;
            if (x.limb == Technique.Limb.LEAD_KNEE || x.limb == Technique.Limb.REAR_KNEE) joint = left ? astratto.bridge.AstrattoNative.RD_L_KNEE : astratto.bridge.AstrattoNative.RD_R_KNEE;
            else if (x.leg()) joint = left ? astratto.bridge.AstrattoNative.RD_L_ANKLE : astratto.bridge.AstrattoNative.RD_R_ANKLE;
            else if (x.family == Technique.Family.ELBOW) joint = left ? astratto.bridge.AstrattoNative.RD_L_ELBOW : astratto.bridge.AstrattoNative.RD_R_ELBOW;
            else joint = left ? astratto.bridge.AstrattoNative.RD_L_WRIST : astratto.bridge.AstrattoNative.RD_R_WRIST;
            float jx = pts[joint * 3], jy = pts[joint * 3 + 1], jz = pts[joint * 3 + 2];
            if (!x.leg() && x.family != Technique.Family.ELBOW) {
                // the knuckles: a fist's length on along the forearm from the wrist
                int elbow = left ? astratto.bridge.AstrattoNative.RD_L_ELBOW : astratto.bridge.AstrattoNative.RD_R_ELBOW;
                float ex = jx - pts[elbow * 3], ey = jy - pts[elbow * 3 + 1], ez = jz - pts[elbow * 3 + 2], l = (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
                if (l > 1e-3f) { jx += ex / l * 0.07f; jy += ey / l * 0.07f; jz += ez / l * 0.07f; }
            }
            return new float[]{jx, jy, jz};
        }
        float k = a.height / 1.8f * Body.PX;
        boolean leadLeft = !p.southpaw;
        boolean leftSide = x.lead() == leadLeft;
        float side = leftSide ? -1 : 1;
        float yaw = a.yaw + f.pose[Pose.TWIST] * (leadLeft ? -1 : 1) * 0.6f;
        float rx = (float) Math.cos(yaw), rz = (float) -Math.sin(yaw), fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw);
        float crouch = f.pose[Pose.CROUCH] * k, lean = f.pose[Pose.LEAN];
        float lx, ly, lz;   // right, up, forward (m) from the feet
        if (x.leg()) {
            int foot = x.lead() ? Pose.LEAD_FOOT : Pose.REAR_FOOT;
            float hip = 1.5f;
            lx = side * (hip + f.pose[foot]) * k; ly = f.pose[foot + 1] * k + 0.08f; lz = -f.pose[foot + 2] * k;
            if (x.limb == Technique.Limb.LEAD_KNEE || x.limb == Technique.Limb.REAR_KNEE) { ly = Math.max(ly + 0.25f, Body.LEGS * k * 0.9f); lz += 0.12f; }
        } else {
            int hand = x.lead() ? Pose.LEAD_HAND : Pose.REAR_HAND;
            float shoulderX = 3.2f, shoulderY = (Body.LEGS + Body.TORSO) * k - 0.1f;
            lx = side * (shoulderX + f.pose[hand]) * k;
            ly = shoulderY - crouch + f.pose[hand + 1] * k - (float) (1 - Math.cos(lean)) * 0.5f;
            lz = -f.pose[hand + 2] * k + (float) Math.sin(lean) * 0.55f;
            if (x.family == Technique.Family.ELBOW) lz -= 0.18f;   // the point of the elbow leads the forearm
        }
        return new float[]{a.x + rx * lx + fx * lz, a.y + ly, a.z + rz * lx + fz * lz};
    }

    /** The striking point now, while an action is under way (the checks measure reach with it); null between actions. */
    public float[] strikeNow(Actor a) { Fighter f = of(a); return f == null || f.tech == null ? null : strikePoint(a, f); }

    /** A blow landed: through the shared damage path, once; the combination and the counter are kept up. */
    void land(Actor a, Fighter f, Actor v, float px, float py, float pz, float dx, float dz) {
        Technique x = f.tech;
        int str = a.skills.level(Skill.STRENGTH);
        float prof = f.quality;
        float combo = 1 + 0.06f * Math.min(4, f.combo - 1);
        float potential = (float) Math.floor(CombatMath.maxHit(CombatMath.effectiveLevel(str, 1f), 0) * CombatMath.moveDamage(rpg.actor.Actor.Combat.Move.PUNCH) * x.damage * (0.75f + 0.5f * prof) * combo);
        float impact = CombatMath.impact(x.leg() ? 9 : 6, str, CombatMath.moveImpact(rpg.actor.Actor.Combat.Move.PUNCH)) * x.impact * (0.8f + 0.4f * prof);
        boolean behind = behind(v, a);
        float hp0 = v.hp;
        g.combat.resolve(a, v, Math.max(1, potential), impact, rpg.item.ItemDef.DamageType.BLUNT, null, px, py, pz, x.name, behind);
        if (v.hp < hp0) landed.merge(x.id, 1, Integer::sum);
        // a heavy blow on someone already reeling, or a kick to the head, can put them down
        if (v.alive && v.hp < hp0 && (x.family == Technique.Family.HIGH_KICK || x.heavy && v.cs.staggered > 0.2f) && v.ragdoll == 0 && !(v instanceof rpg.animal.Animal))
            // The hit already resolved at the contact joint. Drive the follow-on fall
            // through the upper torso so the guard arm cannot take the whole body impulse.
            g.reactions.knockDown(v, dx, dz, 55f + 18f * x.impact, v.x, v.y + v.height * 0.68f, v.z);
        Fighter vf = of(v);
        if (vf != null) vf.engagedUntil = g.time + ENGAGED;
        f.engagedUntil = g.time + ENGAGED;
    }
    static boolean behind(Actor v, Actor a) {
        float fx = (float) -Math.sin(v.yaw), fz = (float) -Math.cos(v.yaw), dx = a.x - v.x, dz = a.z - v.z, l = (float) Math.hypot(dx, dz);
        return l > 1e-3f && (fx * dx + fz * dz) / l < -0.5f;
    }

    // ------------------------------------------------------------------ defence
    /**
     * Timing the defence: a guard raised, or a dodge begun, just before an opponent's blow lands opens a counter window
     * on that opponent. A resident sees the blow coming (only if they can see the one throwing it) and, after their own
     * reaction time, guards, slips or steps out of it as well as their defence allows.
     */
    void defend(Fighter f) {
        Actor a = f.a;
        boolean raised = a.cs.blocking && !f.wasBlocking, dodged = a.cs.dodgeT > 0 && f.wasDodge <= 0;
        f.wasBlocking = a.cs.blocking; f.wasDodge = a.cs.dodgeT;
        Fighter in = incoming(a);
        if (in != null && (raised || dodged)) {
            float toContact = (in.tech.keyT[2] - in.s()) * in.length;
            if (toContact > -0.05f && toContact < 0.38f) { f.counterUntil = g.time + COUNTER; f.counterOn = in.a.id; f.engagedUntil = g.time + ENGAGED; }
        }
        if (!(a instanceof Npc n) || a == g.player) return;
        if (in == null) { if (f.reactTo != 0 && g.time > f.reactAt + 0.6) { g.combat.setBlock(n, false); f.reactTo = 0; } return; }
        if (f.reactTo == in.a.id) {
            if (f.reactAt > 0 && g.time >= f.reactAt) {
                f.reactAt = -1;
                Profile p = profile(n);
                double roll = g.roll(n.id * 31 + in.combo, (long) (in.t * 1000) + in.a.id);
                if (roll < p.defence * (0.55f + 0.45f * p.composure)) {
                    if (roll < p.defence * 0.35f && p.footwork > 0.3f) {
                        float ax = n.x - in.a.x, az = n.z - in.a.z, l = Math.max(0.01f, (float) Math.hypot(ax, az)), sd = (n.id & 1) == 0 ? 1 : -1;
                        g.combat.dodge(n, ax / l * 0.4f - az / l * sd, az / l * 0.4f + ax / l * sd);
                    } else g.combat.setBlock(n, true);
                }
            }
            return;
        }
        // a blow coming at them, seen: they react after their own reaction time (or too late, which is the same as not)
        if (!g.ai.canSee(n, in.a)) return;
        Profile p = profile(n);
        f.reactTo = in.a.id;
        f.reactAt = g.time + 0.32f - 0.22f * p.reaction;
    }
    /** An opponent's blow on its way to this fighter, before it lands. */
    Fighter incoming(Actor a) {
        for (Fighter o : fighters.values()) {
            if (o.a == a || o.tech == null || o.target != a.id) continue;
            if (o.s() < o.tech.keyT[2] && o.s() > 0.02f) return o;
        }
        return null;
    }

    // ------------------------------------------------------------------ the pose to the rig
    void write(Actor a, Fighter f) {
        float[] p = f.tech != null || f.gripPosed ? f.pose : Pose.GUARD;
        boolean posed = f.gripPosed;
        f.gripPosed = false;
        if (f.tech == null && !posed) {
            // between actions: the guard, breathing and bouncing lightly on the balls of the feet (a tired one slumps)
            System.arraycopy(Pose.GUARD, 0, f.pose, 0, Pose.N);
            float bob = (float) Math.sin(g.time * 2 * Math.PI * 1.6 + a.id);
            float tired = a.stamina < 25 ? (25 - a.stamina) / 25f : 0;
            f.pose[Pose.CROUCH] += 0.25f * bob + 0.6f * tired;
            f.pose[Pose.LEAD_HAND + 1] -= 1.4f * tired + 0.12f * bob; f.pose[Pose.REAR_HAND + 1] -= 1.2f * tired + 0.1f * bob;
            f.pose[Pose.LEAN] += 0.1f * tired;
            if (a.cs.blocking) {   // the guard up tight: both forearms in front of the face
                Pose.set(f.pose, Pose.LEAD_HAND, -1.3f, 1.9f, -3.4f); Pose.set(f.pose, Pose.REAR_HAND, -1.6f, 2.0f, -2.8f);
                f.pose[Pose.CROUCH] += 0.6f; f.pose[Pose.LEAN] += 0.08f;
            }
            float moving = Math.min(1, (float) Math.hypot(a.vx, a.vz) / 1.5f);
            f.pose[Pose.LEAD_FOOT_W] *= 1 - moving; f.pose[Pose.REAR_FOOT_W] *= 1 - moving;
            p = f.pose;
        }
        // the pose shown eases to the pose wanted: quick through a technique (a frame or two behind), gentler into and out
        // of a hold or the guard, so nothing snaps from one to the next
        float rate = f.tech != null ? 32 : posed ? 14 : 18, k = 1 - (float) Math.exp(-rate * (float) g.lastDt);
        if (!f.shownInit) { System.arraycopy(p, 0, f.shown, 0, Pose.N); f.shownInit = true; }
        for (int i = 0; i < Pose.N; i++) f.shown[i] += (p[i] - f.shown[i]) * k;
        p = f.shown;
        boolean leadLeft = !profile(a).southpaw;
        int lead = leadLeft ? 1 : 0, rear = 1 - lead;   // rig sides: 0 right, 1 left
        a.mW = f.stance;
        float drive = 0;
        if (f.tech != null && f.tech.family == Technique.Family.ELBOW) {
            float delta = (f.s() - f.tech.keyT[2]) / 0.26f;
            drive = (float) Math.exp(-delta * delta * 2);
        }
        a.mElbow += ((rear == 0 ? drive : -drive) - a.mElbow) * k;
        System.arraycopy(p, Pose.LEAD_HAND, a.mHand, lead * 3, 3);
        System.arraycopy(p, Pose.REAR_HAND, a.mHand, rear * 3, 3);
        System.arraycopy(p, Pose.LEAD_FOOT, a.mFoot, lead * 3, 3);
        System.arraycopy(p, Pose.REAR_FOOT, a.mFoot, rear * 3, 3);
        a.mFootW[lead] = p[Pose.LEAD_FOOT_W]; a.mFootW[rear] = p[Pose.REAR_FOOT_W];
        a.mHandW[0] = a.mHandW[1] = 1;
        a.mTwist = p[Pose.TWIST] * (leadLeft ? -1 : 1); a.mLean = p[Pose.LEAN]; a.mCrouch = p[Pose.CROUCH]; a.mRoll = p[Pose.ROLL] * (leadLeft ? 1 : -1);
    }
    void clear(Actor a) { a.mW = a.mElbow = 0; }

    // ------------------------------------------------------------------ the player's fight keys
    /** Whether the fight owns the action keys (let go, break free): in a hold. KLASP keeps them otherwise. */
    public boolean fightKeys(Actor p) { return grapple.of(p) != null; }
    /**
     * Grab (its own key): whoever is locked on - the fight's focus with the fists up, or KLASP's lock with them down - if
     * in reach; else whoever is in front and in reach. Taking hold raises the fists.
     */
    public boolean grabKey(Actor p) {
        if (grapple.of(p) != null || !handles(p)) return false;
        Fighter f = of(p);
        Actor t = f != null && g.time < f.focusUntil + 0.5 ? g.actor(f.target) : null;
        if (t == null && city.klasp.locked != null) t = city.klasp.locked;
        if (t == null || !grapple.ok(p, t)) t = grapple.reachable(p);
        if (t == null || grapple.take(p, t) == null) return false;
        p.sheathed = false; p.armsUsedAt = g.time;
        return true;
    }
    public void releaseKey(Actor p) { if (grapple.holding(p)) grapple.shove(p); }
    public void breakFreeKey(Actor p) { if (grapple.held(p)) grapple.struggle(p); }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> pr = new LinkedHashMap<>();
        for (var e : profiles.entrySet()) if (!e.getValue().gained.isEmpty()) pr.put(String.valueOf(e.getKey()), e.getValue().save());
        m.put("profiles", pr);
        m.put("version", Profile.VERSION);
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        profiles.clear(); fighters.clear();
        for (var e : ((Map<String, Object>) m.getOrDefault("profiles", Map.of())).entrySet()) {
            long id = Long.parseLong(e.getKey());
            if (g.actor(id) instanceof Actor a) profile(a).load((Map<String, Object>) e.getValue());
        }
    }
}
