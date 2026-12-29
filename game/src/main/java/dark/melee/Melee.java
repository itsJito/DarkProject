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
import rpg.combat.HitVolumes;

/** Fistfights for everyone, player and NPC alike. Picks a move for the moment, runs it on the Rules clock, sweeps the fist, settles parry/guard/hit, then balance, stagger, fall or KO. */
public final class Melee {
    private final Rpg g;
    private final City city;
    public final Map<Long, Profile> profiles = new HashMap<>();
    final Map<Long, Fighter> fighters = new LinkedHashMap<>();
    /** Counters for the checks. */
    public final Map<String, Integer> thrown = new HashMap<>(), landed = new HashMap<>(), whiffed = new HashMap<>();
    public int counters, combos, missed, parries, guarded, evades, knockdowns, flinches, staggers, openers, rejected;
    /** How long the hands stay up after the last exchange. */
    static final float ENGAGED = 4f, COMBO = 0.6f;
    /** Render lag allowance on the hit sweep (s). */
    static final float LAG = 0.05f;
    /** Chris: how far off a shove still counts. People argue at 1.2 m, so he steps in instead of whining "Too far". */
    static final float OPENER = 1.32f;

    /** Clinches and takedowns. */
    public final Grapple grapple;

    public Melee(Rpg g, City city) { this.g = g; this.city = city; this.grapple = new Grapple(g, this); }

    /** One fighter's state. */
    public static final class Fighter {
        public final Actor a;
        public long target;
        public Technique tech;
        /** Family and its windup/active/recovery. */
        public Rules.Fam fam;
        public float W, A, R;
        /** Clock, length, pose. */
        public float t, length;
        public final float[] pose = new float[Pose.N];
        float stance, stanceV;
        double engagedUntil, focusUntil, queuedAt = -9, comboUntil;
        Boolean queued;   // the buffered press: light (false) or heavy (true)
        float quality = 1;
        public int combo;
        final ArrayDeque<String> recent = new ArrayDeque<>();
        final Set<Long> struck = new HashSet<>();
        float[] prevStrike;
        float advanceLeft;
        float releaseX, releaseZ, releaseTime;
        boolean paneHit;
        boolean wasBlocking;
        /** Balance 0..100. Hits drain it, rest refills it. */
        public float balance = Rules.BALANCE_MAX;
        public double balanceHitAt = -9;
        /** When the guard went up. */
        public double guardAt = -9;
        /** Counter token: one attacker, short fuse. */
        public long tokenOn; public double tokenUntil = -9;
        /** Clean, blocked or whiffed. */
        public boolean clean, blocked, missedIt;
        /** Evade in progress. */
        public double evadeAt = -9; float evX, evZ, evLeft; int evSide;
        /** The hit he's wearing: how long ago, how hard, which way, and how much of the shove's left. */
        float[] low, seen; int seenFor = -1; float hurt = -1, nurse, hurtK, hurtX, hurtZ, hurtUp, goX, goZ, goLeft; boolean hurtBody, hurtBlocked, hurtShove;
        /** Stuck to each other for a few frames. That's the punch you feel. */
        float pause; double since; float[] hitPoint, lock; final float[] over = new float[3]; float gap = 1; public int serial;
        final Stance.Feet feet = new Stance.Feet(); final float[] carry = new float[Pose.N], worn = new float[Pose.N]; int poseOf;
        /** Legs are going: since when, until when, which way, and whether the lights go too. */
        double dropAt = -1; float dropT, dropX, dropZ, dropK; boolean dropOut; Actor dropBy;
        /** Went down; gets some balance back on the way up. */
        boolean wentDown;
        /** Last time anything hostile happened. */
        double hostileAt = -9;
        /** Grapple already posed them this frame. */
        boolean gripPosed;
        /** Smoothed pose. */
        final float[] shown = new float[Pose.N];
        boolean shownInit;
        double reactAt = -1; long reactTo; String plan = "";
        Fighter(Actor a) { this.a = a; }
        public boolean busy() { return tech != null; }
        public boolean evading(double now) { return now - evadeAt < Rules.EVADE_TIME; }
        public boolean token(long on, double now) { return tokenOn == on && now < tokenUntil; }
        /** Pose progress, warped so the contact keys line up with the active window. */
        public float s() {
            if (tech == null) return 0;
            float cf = tech.contactFrom(), ct = tech.contactTo();
            if (t < W) return cf * t / Math.max(1e-4f, W);
            if (t < W + A) return cf + (ct - cf) * (t - W) / Math.max(1e-4f, A);
            return Math.min(1, ct + (1 - ct) * (t - W - A) / Math.max(1e-4f, length - W - A));
        }
        /** In recovery. */
        public boolean recovering() { return tech != null && t >= W + A; }
    }

    // --- profiles
    /** Combat profile, made once. */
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
    public Rules.Style style(Actor a) { return Rules.style(profile(a)); }
    public Fighter fighter(Actor a) { return fighters.computeIfAbsent(a.id, k -> new Fighter(a)); }
    public Fighter of(Actor a) { return fighters.get(a.id); }
    /** Alive, human, empty hands, not cuffed. */
    public boolean handles(Actor a) {
        return a.alive && !(a instanceof rpg.animal.Animal) && a.main() == null && (a.off() == null) && a.restraint == 0 && a.riding == 0;
    }
    /** Fighting right now. */
    public boolean inFight(Actor a) {
        Fighter f = of(a);
        return grapple.of(a) != null || f != null && (f.tech != null || g.time < f.engagedUntil);
    }
    /** Target tracking alone must not renew a fight after the other party leaves. */
    public boolean canRelax(Actor a) {
        if (!handles(a) || a.reacting || a.ragdoll != 0 || inFight(a) || city.consciousness.unconscious(a)) return false;
        Fighter f = of(a);
        double last = Math.max(a.armsUsedAt, a.cs.lastHurt);
        if (f != null) {
            if (f.queued != null || f.evading(g.time)) return false;
            last = Math.max(last, f.hostileAt);
        }
        return g.time - last >= Rules.DISENGAGE_SECONDS && !threatNear(a);
    }

    /** Balance for the HUD and AI. */
    public float balance(Actor a) { Fighter f = of(a); return f == null ? Rules.BALANCE_MAX : f.balance; }

    // --- intentions
    /** Target held: soft lock on whoever you face. */
    public void focus(Actor a, float facingYaw) {
        Fighter f = fighter(a);
        Actor cur = g.actor(f.target);
        // keep the current target unless you look at someone else
        if (cur == null || !cur.alive || a.distTo(cur) > 4.5f || !inFront(a, cur, facingYaw, 0.2f)) {
            Actor t = pick(a, facingYaw, 4.5f);
            if (t != null) f.target = t.id;
        }
        f.focusUntil = g.time + 0.25;
    }
    /** Light or heavy. Starts now or gets buffered. Running in, it's a shove. */
    public boolean attack(Actor a, boolean heavy, float facingYaw, float moveX, float moveZ) {
        if (!handles(a) || a.reacting || a.ragdoll != 0 || city.consciousness.unconscious(a)) return false;
        // in a hold: attack alone strikes, attack with a direction steers them down that way
        if (grapple.of(a) != null) {
            if (grapple.holding(a)) { boolean steer = Math.hypot(moveX, moveZ) > 0.1f; grapple.act(a, steer, moveX, moveZ); }
            return true;
        }
        Fighter f = fighter(a);
        f.hostileAt = g.time;
        if (f.busy() || f.evading(g.time)) {
            f.queued = heavy; f.queuedAt = g.time;
            return true;
        }
        Actor t = target(a, f, facingYaw);
        Technique tech = choose(a, f, t, heavy, moveX, moveZ);
        if (tech == null) return false;
        return begin(a, f, t, tech);
    }
    /** Who they're squared up to, if they are. */
    public Actor rival(Actor a) {
        Fighter in = incoming(a); if (in != null && grapple.of(a) == null && a.distTo(in.a) < 2.6f) return in.a;   // somebody's fist is on its way, look at him
        Fighter f = fighters.get(a.id); if (f == null || grapple.of(a) != null) return null;
        Actor t = g.actor(f.target); if (t == null || !t.alive) return null;
        // you put him down, you get to watch him climb back up. not forever though, he might be out cold
        if (watching(f, t)) return t;
        return f.stance < .25f || g.time > f.engagedUntil && g.time > f.focusUntil ? null : t;
    }
    private boolean watching(Fighter f, Actor t) { return t != null && t.alive && g.time < Math.max(f.engagedUntil, f.focusUntil) + 6.5 && f.a.distTo(t) < 2.6f && (down(t) || g.time - t.riseAt < 1.2); }
    /** NPC swing. Same rules as the player. */
    public boolean npcAttack(Npc n, Actor t, boolean heavy) {
        Fighter f = fighter(n);
        if (t != null) f.target = t.id;
        // grapplers grab when close
        Rules.Style st = style(n);
        if (t != null && grapple.of(n) == null && !f.busy() && n.distTo(t) < 1.0f && n.stamina >= 20
                && g.roll(n.id * 13 + f.combo, (long) (g.time * 1000)) < st.grab && grapple.take(n, t) != null) return true;
        // combo cap by style, then by how pushy they are
        float push = profile(n).pressure; int most = Math.max(1, st.combo + (push > .66f ? 1 : push < .25f ? -1 : 0));
        if (f.combo >= most && g.time < f.comboUntil && !f.busy()) { f.comboUntil = 0; f.combo = 0; return false; }
        return attack(n, heavy, n.yaw, 0, 0);
    }

    /** Chris: how long this one leaves it between goes. A pushy one's on you, a quiet one has a think. We rolled these for the whole town and nobody ever read them. */
    public float tempo(Npc n) { return 1.6f - 1.05f * profile(n).pressure; }
    /** How close they like to stand. */
    public float stand(Npc n) { return 1.24f - .2f * profile(n).pressure; }
    private static float over(float v, float from, float to) { float u = Math.max(0, Math.min(1, (v - from) / (to - from))); return u * u * (3 - 2 * u); }
    /** How much of each he is: {on top of you, keeps away, waits for you}. Most people are a bit of nothing in particular. */
    public float[] temper(Actor a) {
        if (a == g.player) return new float[3];   // he's whoever's holding the mouse
        Profile p = profile(a); float waits = over(p.counters, .25f, .5f);
        return new float[]{(1 - waits) * over(p.pressure, .6f, .85f), (1 - waits) * over(.4f - p.pressure, 0, .25f), waits};
    }
    /** Between goes: how far off he hangs about. */
    public float hangs(Npc n) { float[] k = temper(n); return 1.3f - .25f * k[0] + .4f * k[1] + .22f * k[2]; }
    /** You missed, your chin's out. A pushy one always takes it, a quiet one mostly watches it go by. */
    public boolean pounces(Npc n, Actor t) { float[] k = temper(n); return !down(t) && fighter(t).tech == null || g.roll(n.id * 29 + fighter(t).serial, t.id) < 1 - .75f * k[1]; }
    /** He's on the floor. Some people stop there. */
    public boolean finishes(Npc n, Actor t) { return !down(t) || profile(n).pressure > .5f; }
    /** Hands up, let him come, then answer. In turns, or two of them would stand there till Christmas. */
    public boolean baits(Npc n, Actor t) {
        Fighter f = fighter(n); float c = profile(n).counters; if (c < .2f || down(t) || f.token(t.id, g.time) || g.time < f.comboUntil) return false;
        return g.roll(n.id * 17, (long) (g.time / 1.4)) < Math.min(.65f, c * 1.1f);
    }

    /** Force a specific move (checks, console). */
    public boolean force(Actor a, Actor t, Technique x) {
        if (!handles(a)) return false;
        Fighter f = fighter(a);
        if (f.busy()) return false;
        return begin(a, f, t, x);
    }

    /** Opener from a social lock: slap if they're close and facing you, push if not, nothing if neither fits. */
    public String openerFor(Actor a, Actor t) {
        if (t == null || !t.alive || !handles(a) || t instanceof rpg.animal.Animal) return null;
        float d = (float) Math.hypot(t.x - a.x, t.z - a.z);
        if (Math.abs(t.y - a.y) > 0.6f) return null;
        // slap needs their face toward you
        float fx = (float) -Math.sin(t.yaw), fz = (float) -Math.cos(t.yaw), dx = a.x - t.x, dz = a.z - t.z, l = Math.max(1e-3f, (float) Math.hypot(dx, dz));
        boolean front = (fx * dx + fz * dz) / l > 0.7f;
        if (d <= Rules.Fam.SLAP.reach && front && g.vox.clear(a.x, a.y + a.height * 0.85f, a.z, t.x, t.y + t.height * 0.9f, t.z)) return "opening_slap";
        if (d <= OPENER && g.vox.clear(a.x, a.y + a.height * 0.65f, a.z, t.x, t.y + t.height * 0.6f, t.z) && room(a, 0.55f)) return "opening_push";
        return null;
    }
    /** Why no opener, for the prompt. */
    public String openerWhy(Actor a, Actor t) {
        if (openerFor(a, t) != null) return null;
        if (!handles(a)) return "Hands full";
        float d = t == null ? 99 : (float) Math.hypot(t.x - a.x, t.z - a.z);
        return d > OPENER ? "Too far" : "No room";
    }
    /** Throw the opener. */
    public boolean opener(Actor a, Actor t) {
        String id = openerFor(a, t);
        if (id == null) { rejected++; return false; }
        Fighter f = fighter(a);
        if (f.busy()) { rejected++; return false; }
        a.sheathed = false; a.armsUsedAt = g.time;
        boolean ok = begin(a, f, t, Techniques.byId(id));
        if (ok) openers++;
        return ok;
    }

    Actor target(Actor a, Fighter f, float facingYaw) {
        Actor t = g.actor(f.target);
        if (t != null && t.alive && a.distTo(t) < 4.5f && (g.time < f.focusUntil || g.time < f.engagedUntil)) return t;
        t = pick(a, facingYaw, 3.2f);
        f.target = t == null ? 0 : t.id;
        return t;
    }
    static boolean inFront(Actor a, Actor t, float yaw, float cosMin) {
        float fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw), dx = t.x - a.x, dz = t.z - a.z, d = (float) Math.hypot(dx, dz);
        return d < 1e-3f || (dx * fx + dz * fz) / d >= cosMin;
    }
    /** Who you're swinging at: close, in front, threats first. Bystanders stay out of it. */
    Actor pick(Actor a, float yaw, float range) {
        float fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw);
        Actor best = null; float bestScore = Float.MAX_VALUE;
        Fighter me = of(a);
        for (Actor v : g.actors()) {
            if (v == a || !v.alive || v.dummy || v instanceof rpg.animal.Animal an && !city.k9.holding(an, a)) continue;
            float dx = v.x - a.x, dz = v.z - a.z, d = (float) Math.hypot(dx, dz);
            if (d > range || d < 0.05f || Math.abs(v.y - a.y) > 1.5f) continue;
            float cos = (dx * fx + dz * fz) / d;
            if (cos < 0.34f) continue;
            boolean threat = v instanceof Npc vn && vn.fightTarget == a.id || v.cs.lastAttacker == a.id && g.time - v.cs.lastHurt < 8
                    || a.cs.lastAttacker == v.id && g.time - a.cs.lastHurt < 8 || me != null && me.target == v.id
                    || of(v) != null && of(v).target == a.id && g.time < of(v).engagedUntil;
            // prefer whoever is actually a threat
            float score = d * (1.6f - cos) * (threat ? 0.4f : 1);
            if (score < bestScore) { bestScore = score; best = v; }
        }
        return best;
    }

    // --- selection
    /** On the ground. */
    static boolean down(Actor t) { return t != null && (t.ragdoll != 0 || t.proneTilt > 0.6f || t.wentDown && t.reacting); }

    /** Pick a move that fits: range, room, stamina, skill, last move. Counter if you've earned one. Never turns a light into a heavy. */
    Technique choose(Actor a, Fighter f, Actor t, boolean heavy, float moveX, float moveZ) {
        if (f.dropAt > 0) return null;
        Profile p = profile(a);
        float d = t == null ? 1.0f : (float) Math.hypot(t.x - a.x, t.z - a.z);
        boolean tDown = down(t);
        float speed = (float) Math.hypot(a.vx, a.vz);
        boolean aligned = t != null && inFront(a, t, (float) Math.atan2(-a.vx, -a.vz), (float) Math.cos(Math.toRadians(35)));
        boolean running = speed >= 3 && aligned && !tDown;
        boolean counter = t != null && f.token(t.id, g.time);
        boolean flowing = (g.time < f.comboUntil || f.tech!=null && f.clean) && !f.recent.isEmpty();
        Technique last = flowing ? Techniques.byId(f.recent.peekLast()) : null;
        boolean female = a.look != null && a.look.female;
        Discipline main = p.main();
        float fwd = 0, side = 0;
        if (moveX != 0 || moveZ != 0) { float fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw); fwd = moveX * fx + moveZ * fz; side = moveX * -fz + moveZ * fx; }
        if (running && !heavy) {
            Technique shove = Techniques.byId("combat_shove");
            if (shove != null && d <= Rules.Fam.SHOVE.reach + shove.advance + 1.5f && a.stamina >= Rules.Fam.SHOVE.stamina) return shove;
        }
        List<Technique> can = new ArrayList<>(); List<Float> w = new ArrayList<>(); float total = 0;
        for (int pass = counter && !heavy ? -1 : 0; pass < 2 && can.isEmpty(); pass++) {
            for (Technique x : Techniques.ALL) {
                Technique.Family fam = x.family;
                if (fam == Technique.Family.GRAPPLE || fam == Technique.Family.PUSH || fam == Technique.Family.SLAP || fam == Technique.Family.SHOVE) continue;
                if (pass < 0 && fam != Technique.Family.COUNTER) continue;
                if (fam == Technique.Family.COUNTER && !counter) continue;
                if (tDown != (x.against == Technique.Against.DOWN)) continue;
                // heavy wants a heavy; light never becomes one
                if (heavy ? pass == 0 && !x.heavy : x.heavy) continue;
                Rules.Fam rf = Rules.fam(x);
                float prof = proficiency(p, x);
                if (prof < x.needs || a.stamina < rf.stamina) continue;
                if (t != null && (d < x.near * 0.75f || d > Math.min(x.far + x.advance + 0.6f, rf.reach + x.advance + 0.6f))) continue;
                if (!room(a, x.room)) continue;
                float wt = female ? x.female : x.male;
                wt *= x.leg() ? 0.25f + 1.5f * main.kicks() : 0.5f + main.strikes();
                // close: hooks, uppers, knees. far: straights
                if (t != null) {
                    wt *= Math.max(0.15f, 1 - Math.abs(d - x.ideal) / Math.max(0.2f, x.far - x.near));
                    boolean tight = fam == Technique.Family.HOOK || fam == Technique.Family.UPPERCUT || fam == Technique.Family.BODY || fam == Technique.Family.KNEE || fam == Technique.Family.ELBOW;
                    if (d < 0.75f) wt *= tight ? 2.2f : 0.6f;
                }
                if (last != null && last.flowsTo.contains(fam)) wt *= 2.6f;
                if (last==x && !x.leg()) wt*=.14f;
                if(t!=null && !heavy && d>.82f && x.ideal<.7f) wt*=.25f;
                if (last != null && last.lead() == x.lead() && !x.leg()) wt *= 0.55f;   // the hands alternate
                int seen = 0; for (String r : f.recent) if (r.equals(x.id)) seen++;
                wt *= seen == 0 ? 1 : seen == 1 ? 0.4f : 0.12f;
                if (fwd > 0.3f) wt *= x.advance > 0.1f || fam == Technique.Family.FRONT_KICK ? 1.8f : 1;
                if (fwd < -0.3f) wt *= fam == Technique.Family.FRONT_KICK || fam == Technique.Family.JAB ? 1.8f : 0.8f;
                if (Math.abs(side) > 0.3f) wt *= fam == Technique.Family.HOOK || fam == Technique.Family.BODY_KICK || fam == Technique.Family.LOW_KICK ? 1.7f : 1;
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
    /** How good they are at this move. */
    static float proficiency(Profile p, Technique x) {
        float d = p.best(x.disciplines);
        float limb = x.leg() ? p.kicking : x.against == Technique.Against.DOWN ? p.ground : p.striking;
        return Math.max(0, Math.min(1, 0.5f * d + 0.5f * limb));
    }
    /** Enough room to swing. */
    boolean room(Actor a, float r) {
        if (r <= 0.6f) return true;
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4;
            float x = a.x + (float) Math.cos(ang) * r, z = a.z + (float) Math.sin(ang) * r;
            if (g.vox.solid((int) Math.floor(x), (int) Math.floor(a.y + 1.2f), (int) Math.floor(z)) || g.vox.solid((int) Math.floor(x), (int) Math.floor(a.y + 0.5f), (int) Math.floor(z))) return false;
        }
        return true;
    }

    /** Commit. Stamina paid up front, whiff or not. Broke = no move. */
    boolean begin(Actor a, Fighter f, Actor t, Technique tech) {
        Rules.Fam fam = Rules.fam(tech);
        if (a.stamina < fam.stamina) {
            rejected++;
            if (a == g.player && city.notices != null) city.notices.refuse("Too tired");
            return false;
        }
        Profile p = profile(a);
        float prof = proficiency(p, tech);
        if (a.cs.blocking) g.combat.setBlock(a, false);   // can't punch through your own gloves
        if ("shell".equals(f.plan)) f.plan = "none";
        f.tech = tech; f.fam = fam; f.t = 0; f.struck.clear(); f.prevStrike = null; f.paneHit=false; f.hitPoint = f.lock = null; f.gap = tech.gap(); f.serial++;
        f.quality = prof; f.clean = f.blocked = f.missedIt = false;
        // untrained or gassed = slower
        float k = (1.1f - 0.2f * prof) * (a.stamina < 20 ? 1.1f : 1);
        f.W = fam.windup * k; f.A = fam.active; f.R = fam.recovery * k;
        f.length = f.W + f.A + f.R;
        Pose.eval(tech, 0, f.pose); execution(f);   // where this one starts, now. a frame of the last one left in there and his hand jumped
        f.advanceLeft = tech.advance;
        if (t != null) {
            float[] chest = tech.against == Technique.Against.DOWN && g.reactions != null ? g.reactions.torso(t) : null;   // his chest, not his feet. we were stopping at the knees and hitting tarmac
            float d = chest != null ? (float) Math.hypot(chest[0] - a.x, chest[2] - a.z) : (float) Math.hypot(t.x - a.x, t.z - a.z);
            // to where the arm's long when it lands, no nearer. It used to walk him in until their noses touched
            float contactGap = tech.against == Technique.Against.DOWN ? a.radius : Stance.mark(a, t, tech, p.southpaw) != null ? f.gap : Math.max(a.radius + t.radius, tech.ideal - tech.advance + (tech.limb == Technique.Limb.BOTH_HANDS ? .15f : -0.10f));
            // a body on the floor slides: walk onto it
            float cap = tech.against == Technique.Against.DOWN ? 1.6f : 0.6f;
            f.advanceLeft = Stance.mark(a, t, tech, p.southpaw) != null ? tech.advance + cap : Math.min(tech.advance + cap, Math.max(tech.advance, d - contactGap));
            f.target = t.id;
        }
        a.stamina = Math.max(0, a.stamina - fam.stamina * a.drug(dark.life.Habits.Stat.DRAIN));
        a.cs.regenDelay = 0.9f;
        a.cs.lastAttack = g.time;
        f.engagedUntil = g.time + ENGAGED;
        f.hostileAt = g.time;
        boolean chained = g.time < f.comboUntil;
        f.combo = chained ? f.combo + 1 : 1;
        if (f.combo >= 2 && chained) combos++;
        // any move spends the token
        if (fam == Rules.Fam.COUNTER && t != null && f.token(t.id, g.time)) counters++;
        f.tokenUntil = -9;
        f.recent.addLast(tech.id); while (f.recent.size() > 4) f.recent.removeFirst();
        thrown.merge(tech.id, 1, Integer::sum);
        // law and AI see the swing
        if (g.law != null && t != null) g.law.swung(a, t);
        g.ai.arms.shown(a, rpg.ai.Arms.Kind.SWING);
        g.interact.cancel(a, "fighting");
        if (g.sfx != null) g.sfx.play(fam == Rules.Fam.HEAVY ? "swing.heavy" : "swing.light", a.x, a.y + 1.3f, a.z, tech.leg() ? 0.35f : 0.25f, tech.leg() ? 0.85f : 1.1f, 12);
        return true;
    }

    // --- the tick
    public void update(float dt) {
        grapple.update(dt);
        // snapshot: a hit can pull a new fighter in mid-loop
        for (Fighter f : new java.util.ArrayList<>(fighters.values())) {
            Actor a = f.a;
            if (fighters.get(a.id) != f) continue;
            if (!a.alive || a instanceof Npc n && !n.loaded) { clear(a); fighters.remove(a.id); continue; }
            boolean able = handles(a) && !a.reacting && a.ragdoll == 0 && grapple.of(a) == null && !city.consciousness.unconscious(a);
            if (!able && f.tech != null) f.tech = null;
            if (f.dropAt > 0) { f.dropT += dt; if (a.ragdoll != 0 || a.reacting || grapple.of(a) != null) f.dropAt = -1; else if (g.time >= f.dropAt) dropped(f); able = false; }
            if(f.releaseTime>0) {
                if(!able || f.tech!=null || !a.grounded) f.releaseTime=0;
                else {
                    float before=f.releaseTime/.18f;
                    f.releaseTime=Math.max(0,f.releaseTime-dt);
                    float after=f.releaseTime/.18f;
                    float portion=before*before-after*after;
                    grapple.nudge(a,f.releaseX*portion,f.releaseZ*portion);
                }
            }
            balance(f, dt);
            if (a.cs.blocking && !f.wasBlocking) f.guardAt = g.time;
            defend(f);
            f.wasBlocking = a.cs.blocking;
            if (f.evading(g.time) || f.evLeft > 0) evadeStep(f, dt);
            else if (slipped(a) && f.tech == null) room(f, dt);
            if (f.tech != null) step(a, f, dt);
            // buffered press fires when free or in the chain window
            double keep=Rules.BUFFER+(f.tech==null?0:Rules.CHAIN);
            if(a==g.player && f.tech!=null && !f.missedIt && !f.blocked) keep+=.095;
            if (f.queued != null && g.time-f.queuedAt>keep) f.queued=null;
            boolean chainOpen = f.tech != null && f.clean && f.t >= f.length - Rules.CHAIN;
            if (f.queued != null && able && !f.evading(g.time) && (f.tech == null || chainOpen)) {
                boolean heavy = f.queued; f.queued = null;
                Actor t = target(a, f, a.yaw);
                Technique next = choose(a, f, t, heavy, 0, 0);
                if (next != null) { if (f.tech != null) f.comboUntil = g.time + COMBO; f.tech = null; begin(a, f, t, next); }
            }
            if (f.pause <= 0 || f.hurt < Stance.SNAPPED) { if (f.hurt >= 0) f.hurt += dt; }
            if (f.pause > 0) f.pause -= dt; else if (f.goLeft > 0) reel(a, f, dt);
            else if (a instanceof Npc && a != g.player && f.tech == null) elbowRoom(a, f, dt);
            // whoever's yelling, his face is in on it
            if (f.hurt > .3f && a instanceof Npc n && n.speech != null && n.speech.indexOf('!') >= 0 && g.time < n.speechUntil) rpg.render.Faces.react(g, n, n.goal == rpg.ai.Brain.Goal.FIGHT ? rpg.render.Faces.Mood.FURIOUS : rpg.render.Faces.Mood.TERRIFIED, .25);
            boolean engaged = f.dropAt > 0 || f.gripPosed || able && (g.time < f.engagedUntil || g.time < f.focusUntil || f.tech != null || f.evading(g.time));
            // nobody hostile nearby for 2s: drop the stance
            if (engaged && f.tech == null && !f.gripPosed && g.time - f.hostileAt > Rules.DISENGAGE_SECONDS && !threatNear(a)) f.engagedUntil = Math.min(f.engagedUntil, g.time);
            // eases in as well as out. it used to take off at full speed and yank his arms with it
            float quick = f.tech != null || f.hurt >= 0 && f.hurt < .4f ? 26 : engaged ? 16 : 7; for (float left = Math.min(dt, .1f); left > 1e-5f; left -= .012f) { float h = Math.min(left, .012f); f.stanceV += (quick * quick * ((engaged ? 1 : 0) - f.stance) - 2 * quick * f.stanceV) * h; f.stance = Math.clamp(f.stance + f.stanceV * h, 0, 1); }
            write(a, f);
            if (!engaged && f.stance < 0.01f && f.tech == null && f.balance >= Rules.BALANCE_MAX - 0.5f && !(a == g.player && watching(f, g.actor(f.target)))) { clear(a); fighters.remove(a.id); }
        }
    }
    /** Anyone hostile still close. */
    boolean threatNear(Actor a) {
        for (Fighter o : fighters.values()) {
            if (o.a == a || !o.a.alive) continue;
            if (o.target == a.id && g.time - o.hostileAt < Rules.DISENGAGE_SECONDS && a.distTo(o.a) < Rules.DISENGAGE_RANGE) return true;
        }
        for (Npc n : g.npcs) if (n.alive && n.fightTarget == a.id && n.distTo(a) < Rules.DISENGAGE_RANGE) return true;
        return false;
    }
    /** Balance regen. */
    void balance(Fighter f, float dt) {
        Actor a = f.a;
        if (a.ragdoll != 0 || a.reacting) { if (f.balance <= 0.5f) f.wentDown = true; return; }
        if (f.wentDown) { f.wentDown = false; f.balance = Math.max(f.balance, Rules.GETUP_BALANCE); }
        if (g.time - f.balanceHitAt > Rules.BALANCE_REGEN_DELAY) f.balance = Math.min(Rules.BALANCE_MAX, f.balance + Rules.BALANCE_REGEN * dt * (a.stamina > 20 ? 1 : 0.5f));
    }

    void step(Actor a, Fighter f, float dt) {
        Technique x = f.tech;
        if (f.hitPoint != null) f.since += dt;
        if (f.pause > 0) return;
        f.t += dt;
        float s = f.s();
        Actor t = g.actor(f.target);
        float[] torso = t != null && x.against == Technique.Against.DOWN && g.reactions != null ? g.reactions.torso(t) : null;
        f.low = torso;
        float tx = torso != null ? torso[0] : t != null ? t.x : a.x;
        float tz = torso != null ? torso[2] : t != null ? t.z : a.z;
        // turn into it, no snapping
        if (t != null && t.alive && f.t < f.W + f.A && f.lock == null) {
            float want = (float) Math.atan2(a.x - tx, a.z - tz);
            float dy = (float) Math.IEEEremainder(want - a.yaw, 2 * Math.PI);
            float turn = Math.max(-6 * dt, Math.min(6 * dt, dy));
            a.yaw += turn;
            if (a instanceof Npc n) n.wantYaw = a.yaw;
        }
        // Chris: distance first. Get to where the arm's long, and if he's in your face make some room
        boolean fist = t != null && t.alive && Stance.mark(a, t, x, profile(a).southpaw) != null;
        if (fist && a.grounded && f.lock == null) {   // nobody there any more, so nothing to walk into
            float m = Stance.close(f, (float) Math.hypot(t.x - a.x, t.z - a.z), dt), nx = a.x - (float) Math.sin(a.yaw) * m, nz = a.z - (float) Math.cos(a.yaw) * m;
            if (m != 0 && g.vox.navigation.validPoint(nx, a.y, nz, door -> false)) { g.nudge(a, nx, nz); if (m > 0) f.advanceLeft -= m; }
        }
        // step in, not through them or walls
        if (!fist && f.advanceLeft > 0 && f.t > f.W * (x.against == Technique.Against.DOWN ? 0.05f : 0.4f) && f.t - dt < f.W + f.A) {
            // Budget the step against remaining time so the foot reaches its plant at contact.
            float remaining=Math.max(dt,f.W+f.A*.8f-f.t+dt);
            float m = Math.min(4.2f*dt, f.advanceLeft*dt/remaining);
            if (t != null) {
                float clearance = torso == null ? Math.max(a.radius + t.radius, x.near - x.advance) : a.radius + (x.leg() ? 0.15f : 0.03f);   // on top of him. from back there the fist came up short
                m = Math.min(m, Math.max(0, (float) Math.hypot(tx - a.x, tz - a.z) - clearance));
            }
            float fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw);
            float nx = a.x + fx * m, nz = a.z + fz * m;
            if (m > 0 && a.grounded && g.vox.navigation.validPoint(nx, a.y, nz, door -> false)) {
                g.nudge(a,nx,nz);
                f.advanceLeft-=m;
            }
        }
        Pose.eval(x, s, f.pose);
        execution(f);
        // sweep the fist through the active window
        // drawn joints trail the pose a frame or two: give the sweep a hair longer so fast jabs don't ghost through
        boolean active = f.t >= f.W && f.t - dt <= f.W + f.A + LAG && !(f.hitPoint != null && !x.leg());   // one punch, one face
        if (f.t < f.W) {
            f.prevStrike = strikePoint(a, f);
        } else if (active) {
            float[] now = strikePoint(a, f);
            float[] from = f.prevStrike != null ? f.prevStrike : now;
            float dx = now[0] - from[0], dy = now[1] - from[1], dz = now[2] - from[2], len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            // A fast fist may already have crossed a thin pane at the first active sample.
            // Check the first obstacle from the chest to the knuckles. Stop this blow at the glass.
            if (f.paneHit) return;
            if (g.glass!=null && f.struck.isEmpty() && !f.fam.opener()) {
                float chest=a.y+a.height*.69f;
                float sx=now[0]-a.x,sy=now[1]-chest,sz=now[2]-a.z;
                float reach=(float)Math.sqrt(sx*sx+sy*sy+sz*sz);
                if (reach>.12f && reach<a.height) {
                    var pane=g.vox.ray(a.x,chest,a.z,sx,sy,sz,reach+.085f,false);
                    if(pane.hit && rpg.world.Blocks.glass(pane.block)) {
                        g.glass.shatter(pane.bx,pane.by,pane.bz,pane.x,pane.y,pane.z,sx,sy,sz,f.tech.leg()?1.25f:1f,a);
                        f.paneHit=true;
                        f.prevStrike=now;
                        return;
                    }
                }
            }
            if (t != null && t.alive && t.ragdoll == 0 && x.fist() && !f.struck.contains(t.id)) {
                float[] at = met(f, t, from, now);
                if (at != null) {
                    float l = Math.max(1e-3f, (float) Math.hypot(t.x - a.x, t.z - a.z)); float[] m = Stance.mark(a, t, x, profile(a).southpaw);
                    f.struck.add(t.id); land(a, f, t, at[0], at[1], at[2], m == null ? (t.x - a.x) / l : m[3], m == null ? (t.z - a.z) / l : m[5]); f.prevStrike = now;
                    if (f.tech != null) { f.since = 0; for (int i = 0; i < 3; i++) f.over[i] = now[i] - at[i]; f.hitPoint = m == null ? null : new float[]{at[0] - m[3] * Stance.FIST, at[1] - m[4] * Stance.FIST, at[2] - m[5] * Stance.FIST, m[3], m[4], m[5]}; }
                    return;
                }
            }
            if (len > 1e-4f) for (Actor v : g.actors()) {
                if (v == t && x.fist() && t.ragdoll == 0) continue;   // he's had his look above
                if (v == a || !v.alive || f.struck.contains(v.id) || v instanceof rpg.animal.Animal && v != t) continue;
                if (Math.hypot(v.x - a.x, v.z - a.z) > 2.6f) continue;
                float hit = HitVolumes.ray(g, v, from[0], from[1], from[2], dx / len, dy / len, dz / len, len, (x.fist() ? 1 : 2) * Body.PX);
                if (!Float.isFinite(hit)) continue;
                if (!g.vox.clear(a.x, a.y + a.height * 0.65f, a.z, from[0] + dx / len * hit, from[1] + dy / len * hit, from[2] + dz / len * hit)) continue;
                f.struck.add(v.id);
                land(a, f, v, from[0] + dx / len * hit, from[1] + dy / len * hit, from[2] + dz / len * hit, dx / len, dz / len);
                if (f.tech == null) return;   // a parry interrupted the action
                if (f.fam.opener()) break;    // an opener resolves once, on its intended contact
            }
            f.prevStrike = now;
        } else if (f.t > f.W + f.A + LAG && f.prevStrike != null) {
            // whiffed
            if (f.struck.isEmpty() && !f.paneHit) { missed++; whiffed.merge(f.tech.id, 1, Integer::sum); f.missedIt = true; f.length += Rules.MISS_PENALTY; f.comboUntil = 0; }
            f.prevStrike = null;
        }
        if (f.t >= f.length) {
            f.tech = null; f.t = 0;
            f.comboUntil = f.clean ? g.time + COMBO : 0;
        }
    }

    /** Sloppy fighters look sloppy. */
    static void execution(Fighter f) {
        // swung at somebody who isn't there any more: all that weight has to go somewhere
        if (f.lock != null && f.hitPoint == null) {
            float over = Math.max(0, Math.min(1, (f.s() - f.tech.keyT[2]) / Math.max(1e-3f, 1 - f.tech.keyT[2]))); over = (float) Math.sin(Math.PI * over);
            f.pose[Pose.LEAN] += .34f * over; f.pose[Pose.SHIFT] += .9f * over; f.pose[Pose.CROUCH] += 2.2f * over; f.pose[Pose.TWIST] += (f.tech.lead() ? .35f : -.35f) * over;
        }
        float sloppy = 1 - f.quality;
        if (sloppy <= 0.01f) return;
        Technique x = f.tech;
        if (x.limb == Technique.Limb.BOTH_HANDS) return;
        int free = x.lead() ? Pose.REAR_HAND : Pose.LEAD_HAND;
        if (!x.leg()) { f.pose[free + 1] -= 2.4f * sloppy; f.pose[free] += 1.2f * sloppy; f.pose[free + 2] += 1.0f * sloppy; }
        float through = Math.max(0, Math.min(1, (f.s() - x.keyT[2]) / Math.max(1e-3f, x.keyT[4] - x.keyT[2])));
        f.pose[Pose.LEAN] += 0.12f * sloppy * (float) Math.sin(Math.PI * through);
        f.pose[Pose.TWIST] -= 0.15f * sloppy;
    }

    /** Where the fist (or foot) actually is. */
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
                int elbow = left ? astratto.bridge.AstrattoNative.RD_L_ELBOW : astratto.bridge.AstrattoNative.RD_R_ELBOW;
                float ex = jx - pts[elbow * 3], ey = jy - pts[elbow * 3 + 1], ez = jz - pts[elbow * 3 + 2], l = (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
                if (l > 1e-3f) { jx += ex / l * 0.07f; jy += ey / l * 0.07f; jz += ez / l * 0.07f; }
            }
            if (x.limb == Technique.Limb.BOTH_HANDS) {
                // two palms: the point between them
                int other = left ? astratto.bridge.AstrattoNative.RD_R_WRIST : astratto.bridge.AstrattoNative.RD_L_WRIST;
                jx = (jx + pts[other * 3]) * 0.5f; jy = (jy + pts[other * 3 + 1]) * 0.5f; jz = (jz + pts[other * 3 + 2]) * 0.5f;
            }
            return new float[]{jx, jy, jz};
        }
        float k = a.height / 1.8f * Body.PX;
        boolean leadLeft = !p.southpaw;
        boolean leftSide = x.lead() == leadLeft;
        float side = x.limb == Technique.Limb.BOTH_HANDS ? 0 : leftSide ? -1 : 1;
        float yaw = a.yaw + f.pose[Pose.TWIST] * (leadLeft ? -1 : 1) * 0.6f;
        float rx = (float) Math.cos(yaw), rz = (float) -Math.sin(yaw), fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw);
        float crouch = f.pose[Pose.CROUCH] * k, lean = f.pose[Pose.LEAN];
        float lx, ly, lz;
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
            if (x.family == Technique.Family.ELBOW) lz -= 0.18f;
        }
        float[] at = {a.x + rx * lx + fx * lz, a.y + ly, a.z + rz * lx + fz * lz};
        // nobody's looking, so no joints. Send it where the drawn one goes, if his arm's long enough
        Actor t = g.actor(f.target); float[] m = t == null ? null : f.lock != null ? f.lock : Stance.mark(a, t, x, p.southpaw);
        if (m != null && Math.hypot(t.x - a.x, t.z - a.z) < f.gap + .12f) {
            float w = Stance.weight(f); for (int i = 0; i < 3; i++) at[i] += (m[i] + m[3 + i] * Stance.FIST - at[i]) * w;
        }
        return at;
    }

    /** Strike point now, or null. */
    public float[] strikeNow(Actor a) { Fighter f = of(a); return f == null || f.tech == null ? null : strikePoint(a, f); }

    // --- contact and defence
    /** What the hit ran into. */
    public enum Defended { PARRY, GUARD, HIT }
    public final Map<Defended, Integer> outcomes = new java.util.EnumMap<>(Defended.class);

    /** A hit lands: parry, guard or clean. Apply it once. */
    void land(Actor a, Fighter f, Actor v, float px, float py, float pz, float dx, float dz) {
        Technique x = f.tech;
        Rules.Fam fam = f.fam;
        boolean person = !(v instanceof rpg.animal.Animal);
        Fighter vf = person ? fighter(v) : null;
        float fx = (float) -Math.sin(v.yaw), fz = (float) -Math.cos(v.yaw), ax = a.x - v.x, az = a.z - v.z, al = Math.max(1e-3f, (float) Math.hypot(ax, az));
        boolean frontal = (fx * ax + fz * az) / al >= Rules.GUARD_COS;
        boolean punch = !x.leg() && fam != Rules.Fam.SHOVE && fam != Rules.Fam.PUSH;
        boolean stationary = Math.hypot(v.vx, v.vz) < 1.2f;
        boolean guarding = vf != null && v.cs.blocking && frontal;
        Defended d;
        if (guarding && punch && stationary && g.time - vf.guardAt <= Rules.PARRY_WINDOW / v.drug(dark.life.Habits.Stat.REACTION) && v.stamina >= Rules.PARRY_COST) d = Defended.PARRY;
        else if (guarding && v.stamina >= Rules.GUARD_COST && vf.balance > 0) d = Defended.GUARD;
        else d = Defended.HIT;
        outcomes.merge(d, 1, Integer::sum);
        if (vf != null) { vf.engagedUntil = g.time + ENGAGED; vf.hostileAt = g.time; if (vf.target == 0) vf.target = a.id; }
        f.engagedUntil = g.time + ENGAGED;
        // an evade the blow still met earns nothing
        if (vf != null && vf.evading(g.time) && vf.tokenOn == a.id) vf.tokenUntil = -9;
        if (d == Defended.PARRY) {
            parries++;
            v.stamina -= Rules.PARRY_COST; v.cs.regenDelay = 0.6f;
            // parried: attacker eats recovery, defender gets a counter
            f.t = Math.max(f.t, f.W + f.A); f.length = Math.max(f.length, f.t + f.R + 0.2f); f.comboUntil = 0; f.blocked = true;
            a.cs.staggered = Math.max(a.cs.staggered, 0.3f);
            vf.tokenOn = a.id; vf.tokenUntil = g.time + Rules.COUNTER_WINDOW;
            Stance.hurt(f, .45f, ax / al, az / al, 0, false, true, .12f, .05f); vf.pause = .05f;
            if (g.sfx != null) g.sfx.play("parry", px, py, pz, 0.7f, 1.15f, 10);
            if (g.fx != null) g.fx.text("Parry", v.x, v.y + v.height + 0.3f, v.z, 0xFFFFE070);
            g.ai.onAttacked(v, a);
            g.state.commit("Parry", v.id, a.id, rpg.world.Places.jurisdiction(v.x, v.z), 0, v.name + " parried " + a.name + "'s " + x.name);
            return;
        }
        float healthShare = fam.health / 100f, bal = fam.balance;
        if (fam == Rules.Fam.COUNTER || f.combo > 1) healthShare *= 1 + 0.05f * Math.min(3, f.combo - 1);
        if (d == Defended.GUARD) {
            guarded++;
            v.stamina -= Rules.GUARD_COST; v.cs.regenDelay = 0.8f;
            healthShare *= Rules.GUARD_HEALTH; bal *= Rules.GUARD_BALANCE;
            f.blocked = true;
            if (g.time - vf.guardAt <= Rules.LATE_GUARD) { vf.tokenOn = a.id; vf.tokenUntil = g.time + Rules.COUNTER_WINDOW; }
            if (g.sfx != null) g.sfx.play("hit", px, py, pz, 0.45f, 0.75f, 8);   // the guarded thud
        } else {
            f.clean = true;
        }
        if (vf != null) { vf.balance = Math.max(0, vf.balance - bal * v.drug(dark.life.Habits.Stat.STAGGER)); vf.balanceHitAt = g.time; }
        // damage through the normal path, guard already handled
        boolean wasBlocking = v.cs.blocking;
        v.cs.blocking = false;
        city.ballistics.meleeShare = healthShare;
        g.combat.resolve(a, v, 1, 0, rpg.item.ItemDef.DamageType.BLUNT, null, px, py, pz, x.name, behind(v, a));
        city.ballistics.meleeShare = -1;
        if (d == Defended.HIT) landed.merge(x.id, 1, Integer::sum);   // clean contact, hurt or not (a push hurts nobody)
        if (!v.alive || !person) return;
        feel(a, f, v, vf, d, dx, dz);
        boolean broke = d == Defended.GUARD && fam == Rules.Fam.HEAVY && vf.balance <= 0;
        v.cs.blocking = wasBlocking && !broke;
        if (broke && g.fx != null) g.fx.text("Guard broken", v.x, v.y + v.height + 0.3f, v.z, 0xFFFF8040);
        if (fam.opener() && v instanceof Npc rn) { g.ai.provoked(rn, a); vf.target = a.id; }
        react(a, f, v, vf, d, broke, dx, dz, px, py, pz);
    }

    /** Flinch, stagger, fall or KO. */
    void react(Actor a, Fighter f, Actor v, Fighter vf, Defended d, boolean broke, float dx, float dz, float px, float py, float pz) {
        if (vf.dropAt > 0) return;   // he's going already
        Rules.Fam fam = f.fam;
        boolean clean = d == Defended.HIT;
        // lights out (NPCs). player just drops
        boolean koRange = v.hp >= 1 && v.hp <= v.maxHp() * Rules.KO_HEALTH;
        if (clean && !fam.opener() && vf.balance <= 0 && koRange && v instanceof Npc n && !city.consciousness.unconscious(n)) {
            drop(vf, a, fam.balance, dx, dz, true);
            return;
        }
        if (vf.balance <= 0 && (clean || broke)) {
            // no balance left: down they go
            drop(vf, a, fam.balance, dx, dz, false);
            return;
        }
        if (broke || clean && (fam == Rules.Fam.HEAVY || fam == Rules.Fam.SHOVE || fam == Rules.Fam.PUSH || fam == Rules.Fam.KICK && v.cs.staggered > 0)) {
            // stagger back, on his feet. The ragdoll's for people who are actually going down
            staggers++;
            v.cs.staggered = Math.max(v.cs.staggered, broke ? 0.8f : 0.6f);
            vf.tech = null; vf.queued = null;
            return;
        }
        if (clean) {
            flinches++;
            // caught winding up: that one's not coming. Already on its way: they both get hit, like in the pub
            if (vf.tech != null && vf.t < vf.W * .7f) { vf.tech = null; vf.queued = null; }
            if (v instanceof Npc) v.cs.staggered = Math.max(v.cs.staggered, .16f);
        }
    }
    /** Chris: knees first. A bloke who's done doesn't tip over like a wardrobe, his legs quit and the rest finds out. */
    static final float BUCKLE = .2f;
    void drop(Fighter f, Actor by, float hard, float dx, float dz, boolean out) {
        if (f.dropAt > 0) return;
        float l = Math.max(1e-3f, (float) Math.hypot(dx, dz)); knockdowns++;
        f.dropAt = g.time + BUCKLE; f.dropT = 0; f.dropX = dx / l; f.dropZ = dz / l; f.dropK = hard; f.dropOut = out; f.dropBy = by; f.tech = null; f.queued = null;
        f.a.cs.blocking = false; f.a.cs.staggered = Math.max(f.a.cs.staggered, .6f);
    }
    /** Then SYDNEY has him: a push up top, and the knees kicked out from under him the other way so he folds. */
    void dropped(Fighter f) {
        Actor v = f.a; f.dropAt = -1; float dx = f.dropX, dz = f.dropZ;
        if (f.dropOut && v instanceof Npc n) city.consciousness.knockOut(n, f.dropBy, Math.min(1, f.dropK / 30f), dx, dz);
        else { f.wentDown = true; g.reactions.knockDown(v, dx, dz, 26 + 1.1f * f.dropK, v.x, v.y + v.height * .68f, v.z); }
        if (v.ragdoll == 0) return;
        int near = (v.id & 1) == 0 ? astratto.bridge.AstrattoNative.RD_L_KNEE : astratto.bridge.AstrattoNative.RD_R_KNEE, far = near == astratto.bridge.AstrattoNative.RD_L_KNEE ? astratto.bridge.AstrattoNative.RD_R_KNEE : astratto.bridge.AstrattoNative.RD_L_KNEE;
        g.game.commands().ragdollHit(v.ragdoll, near, -dx, -.5f, -dz, 20, 0); g.game.commands().ragdollHit(v.ragdoll, far, -dx, -.5f, -dz, 11, 0);
    }
    /** What he feels, before anybody decides whether he's still standing: how hard, which way it turns him, how far it sends him, how long they stick. */
    void feel(Actor a, Fighter f, Actor v, Fighter vf, Defended d, float dx, float dz) {
        boolean blocked = d == Defended.GUARD, weighty = Stance.blow(f, vf, blocked, dx, dz);
        v.mTook = true;   // this frame, not next: one frame of the old flinch is a glitch you can see
        v.cs.flash = Math.min(v.cs.flash, .22f);   // lit up like a pinball machine otherwise
        if (g.fx != null && (a == g.player || v == g.player) && !blocked) g.fx.shake = Math.max(g.fx.shake, weighty ? .5f : .26f);
    }
    void reel(Actor a, Fighter f, float dt) {
        if (a.ragdoll != 0 || a.reacting || !a.grounded || grapple.of(a) != null) { f.goLeft = 0; return; }
        float[] go = Stance.thrown(f, dt); if (go == null) return;
        if (g.vox.navigation.validPoint(a.x + go[0], a.y, a.z + go[1], door -> false)) g.nudge(a, a.x + go[0], a.z + go[1]); else f.goLeft = 0;
    }
    /** Nose to nose and nothing coming: shuffle back to where a punch works again. */
    void elbowRoom(Actor a, Fighter f, float dt) {
        Actor t = g.actor(f.target); if (t == null || !t.alive || g.aiDisabled() || of(t) != null && of(t).tech != null || f.stance < .5f || down(t) || a.ragdoll != 0 || a.reacting || !a.grounded || grapple.of(a) != null || grapple.of(t) != null) return;
        float dx = a.x - t.x, dz = a.z - t.z, d = (float) Math.hypot(dx, dz); if (d > 1.12f || d < .05f) return;
        float m = Math.min(1.1f * dt, 1.12f - d), nx = a.x + dx / d * m, nz = a.z + dz / d * m;
        if (g.vox.navigation.validPoint(nx, a.y, nz, door -> false)) g.nudge(a, nx, nz);
    }
    /** Where along its way this frame the fist met him, or null. In small steps, so a fast one can't skip through his head. */
    static float[] met(Fighter f, Actor t, float[] from, float[] now) {
        float dx = now[0] - from[0], dy = now[1] - from[1], dz = now[2] - from[2]; int n = Math.max(1, (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) / .03));
        for (int i = 0; i <= n; i++) { float u = i / (float) n; float[] p = {from[0] + dx * u, from[1] + dy * u, from[2] + dz * u}; if (Stance.touch(t, p, f.tech)) return p; }
        return null;
    }
    static boolean behind(Actor v, Actor a) {
        float fx = (float) -Math.sin(v.yaw), fz = (float) -Math.cos(v.yaw), dx = a.x - v.x, dz = a.z - v.z, l = (float) Math.hypot(dx, dz);
        return l > 1e-3f && (fx * dx + fz * dz) / l < -0.5f;
    }

    // --- guard and evade
    /** Guard up, unless mid-swing. */
    public void guard(Actor a, boolean held) {
        Fighter f = fighter(a);
        boolean was = a.cs.blocking;
        g.combat.setBlock(a, held && f.tech == null && !f.evading(g.time) && grapple.of(a) == null);
        if (a.cs.blocking && !was) f.guardAt = g.time;
        if (held) { f.engagedUntil = Math.max(f.engagedUntil, g.time + 1.0); }
    }
    /** Just got out the way of one. The camera wants to be right round the side for that, he falls past right behind your head. */
    public boolean slipped(Actor a) { Fighter f = of(a); return f != null && f.evSide != 0 && g.time - f.evadeAt < .85; }
    /** Slip or step back. Costs stamina, no i-frames. Dodge a real blow and you earn a counter. */
    public boolean evade(Actor a, float dx, float dz) {
        Fighter f = fighter(a);
        if (f.busy() || f.evading(g.time) || grapple.of(a) != null || a.reacting || a.cs.staggered > 0 || a.stamina < Rules.EVADE_COST) return false;
        Fighter in = incoming(a);
        Actor from = in != null ? in.a : g.actor(f.target);
        // back = step back, sideways = slip
        float l = (float) Math.hypot(dx, dz);
        if (l < 1e-3f) return false;
        dx /= l; dz /= l;
        float dist = Rules.EVADE_SIDE; f.evSide = 0;   // never got cleared. slip once and every step back after it was a slip too
        if (from != null) {
            float tx = a.x - from.x, tz = a.z - from.z, tl = Math.max(1e-3f, (float) Math.hypot(tx, tz));
            float along = (dx * tx + dz * tz) / tl;
            if (along > 0.5f) { dx = tx / tl; dz = tz / tl; dist = Rules.EVADE_BACK; }
            else { float sd = dx * -tz / tl + dz * tx / tl >= 0 ? 1 : -1; dx = -tz / tl * sd * .9f + tx / tl * .4f; dz = tx / tl * sd * .9f + tz / tl * .4f; f.evSide = (int) sd; }   // out and off the line. dead sideways put you ear to ear
        }
        float ex = a.x + dx * dist, ez = a.z + dz * dist;
        if (!g.vox.navigation.validPoint(ex, a.y, ez, door -> false) && !g.vox.navigation.validPoint(a.x + dx * dist * 0.5f, a.y, a.z + dz * dist * 0.5f, door -> false)) {
            guard(a, true);
            return false;
        }
        a.stamina -= Rules.EVADE_COST; a.cs.regenDelay = 0.8f;
        g.combat.setBlock(a, false);
        f.evadeAt = g.time; f.evX = dx; f.evZ = dz; f.evLeft = dist;
        f.engagedUntil = Math.max(f.engagedUntil, g.time + ENGAGED);
        evades++;
        if (in != null) {
            float toContact = in.tech == null ? 99 : in.W - in.t;
            if (in.tech != null && in.hitPoint == null) in.lock = Stance.mark(in.a, a, in.tech, profile(in.a).southpaw);   // he swings at where you were. it used to follow your face round the block
            if (toContact > -0.02f && toContact < Rules.EVADE_TIME) { f.tokenOn = in.a.id; f.tokenUntil = g.time + Rules.EVADE_TIME + Rules.COUNTER_WINDOW; }
        }
        g.state.commit("Evade", a.id, from == null ? 0 : from.id, null, 0, a.name + (f.evSide == 0 ? " steps back" : " slips"));
        return true;
    }
    /** Slipped it, now get your own space back. Standing there with his head on your shoulder isn't a slip, it's a slow dance. */
    private void room(Fighter f, float dt) {
        Actor a = f.a, t = g.actor(f.target); if (t == null || !t.alive) return;
        float dx = a.x - t.x, dz = a.z - t.z, d = Math.max(1e-3f, (float) Math.hypot(dx, dz)), m = Math.min(2.2f * dt, 1.25f - d); if (m <= 0) return;
        float nx = a.x + dx / d * m, nz = a.z + dz / d * m; if (g.vox.navigation.validPoint(nx, a.y, nz, door -> false)) g.nudge(a, nx, nz);
    }
    void evadeStep(Fighter f, float dt) {
        Actor a = f.a;
        if (f.evLeft <= 0) return;
        float m = f.evLeft < .015f ? f.evLeft : f.evLeft * (1 - (float) Math.exp(-dt / .095f));   // quick off the mark, then settles
        float nx = a.x + f.evX * m, nz = a.z + f.evZ * m;
        if (g.vox.navigation.validPoint(nx, a.y, nz, door -> false)) g.nudge(a, nx, nz);
        else f.evLeft = 0;   // the wall stops the slip where it is
        f.evLeft -= m;
    }

    /** NPC defence: sees it coming, waits its reaction time, then parries, guards, slips or eats it. Spends counters right away. */
    void defend(Fighter f) {
        Actor a = f.a;
        if (!(a instanceof Npc n) || a == g.player || g.aiDisabled()) return;   // frozen minds don't duck
        // got a counter: use it
        if (f.tech == null && f.tokenOn != 0 && g.time < f.tokenUntil && g.actor(f.tokenOn) instanceof Actor at && at.alive && n.distTo(at) < 1.8f && handles(n)) {
            g.combat.setBlock(n, false);
            n.wantYaw = (float) Math.atan2(-(at.x - n.x), -(at.z - n.z));
            f.target = at.id;
            Technique c = choose(n, f, at, false, 0, 0);
            if (c != null) begin(n, f, at, c);
            return;
        }
        Fighter in = incoming(a);
        if (in == null) {
            if (f.reactTo != 0 && g.time > f.reactAt + 0.6) { g.combat.setBlock(n, false); f.reactTo = 0; }
            // guard-heavy types keep the hands up between exchanges, till they gas
            Rules.Style st = style(n);
            Actor foe = g.actor(f.target);
            boolean close = foe != null && foe.alive && n.distTo(foe) < 1.9f && g.time < f.engagedUntil;
            // the green ones cover up for a beat after eating one
            boolean stung = st == Rules.Style.INEXPERIENCED && g.time - f.balanceHitAt < 0.9 && f.balance > 0;
            boolean shell = close && f.tech == null && f.reactTo == 0 && n.stamina > 15
                    && (stung || st.guard >= 0.5f && n.stamina > 25 && g.roll(n.id, (long) (g.time / 1.5)) < st.guard);
            if (shell != (n.cs.blocking && "shell".equals(f.plan))) { if (shell) { guard(n, true); f.plan = "shell"; } else if ("shell".equals(f.plan)) { g.combat.setBlock(n, false); f.plan = "none"; } }
            return;
        }
        if (f.reactTo == in.a.id) {
            if (f.reactAt > 0 && g.time >= f.reactAt) {
                f.reactAt = -1;
                Profile p = profile(n);
                Rules.Style st = style(n);
                double roll = g.roll(n.id * 31 + in.combo, (long) (in.t * 1000) + in.a.id);
                float toContact = in.W - in.t;
                float skill = p.defence * (0.55f + 0.45f * p.composure);
                // style picks the answer, skill decides if it comes off. everyone can cover up; only the trained parry or slip
                float parry = st == Rules.Style.INEXPERIENCED ? 0 : skill * (st == Rules.Style.DEFENSIVE ? 0.45f : 0.25f) * (.7f + 1.2f * p.counters);
                float cover = parry + st.guard + 0.35f * skill;
                float slip = cover + (st == Rules.Style.INEXPERIENCED ? 0.15f : p.footwork * (st == Rules.Style.DEFENSIVE ? 0.4f : 0.2f) + .3f * p.counters);
                float ax = n.x - in.a.x, az = n.z - in.a.z, l = Math.max(0.01f, (float) Math.hypot(ax, az));
                boolean legs = n.stamina > Rules.EVADE_COST + 5;
                if (roll < parry && !in.tech.leg() && toContact < Rules.PARRY_WINDOW + 0.05f && f.tech == null) { g.combat.setBlock(n, false); guard(n, true); f.plan = "parry"; }
                else if (roll < cover && f.tech == null) { guard(n, true); f.plan = "guard"; }
                else if (roll < slip && legs) {
                    // green ones back off, the rest slip to a side
                    if (st == Rules.Style.INEXPERIENCED) evade(n, ax / l, az / l);
                    else { float sd = (n.id & 1) == 0 ? 1 : -1; evade(n, -az / l * sd, ax / l * sd); }
                    f.plan = "slip";
                } else f.plan = "none";
            }
            return;
        }
        if (behind(a, in.a) || !g.ai.canSee(n, in.a)) return;
        // reaction time by style
        Rules.Style st = style(n);
        f.reactTo = in.a.id;
        float lead = st.reaction * (1.15f - 0.3f * profile(n).reaction);
        // time the parry
        float toContact = in.W - in.t;
        f.reactAt = g.time + Math.max(lead, toContact - 0.07f);
        if (f.reactAt > g.time + toContact + 0.05f) f.reactAt = g.time + lead;
    }
    /** A punch headed this way. */
    Fighter incoming(Actor a) {
        for (Fighter o : fighters.values()) {
            if (o.a == a || o.tech == null || o.target != a.id) continue;
            if (o.t < o.W + o.A && o.t > 0.02f) return o;
        }
        return null;
    }

    // --- the pose to the rig
    void write(Actor a, Fighter f) {
        float[] p = f.tech != null || f.gripPosed ? f.pose : Pose.GUARD;
        boolean posed = f.gripPosed;
        if (f.tech == null && !posed) {
            // idle guard: bounce, slump when tired, wobble when off balance
            System.arraycopy(Pose.GUARD, 0, f.pose, 0, Pose.N);
            float bob = (float) Math.sin(g.time * 2 * Math.PI * 1.6 + a.id);
            float tired = a.stamina < 25 ? (25 - a.stamina) / 25f : 0;
            float shaky = f.balance < 40 ? (40 - f.balance) / 40f : 0;
            // nobody in a fight stands still. weight goes foot to foot, hands never quite stop
            float sway = (float) Math.sin(g.time * 3.3 + a.id * 1.7), roam = (float) Math.sin(g.time * 5.1 + a.id);
            float rock = (float) Math.tanh(4 * Math.sin(g.time * 2.3 + a.id * 2.1));   // and every second or so he shuffles in, or back out
            f.pose[Pose.LEAD_FOOT + 2] -= 1.1f * rock; f.pose[Pose.REAR_FOOT + 2] -= 1.1f * rock; f.pose[Pose.SHIFT] += .8f * sway + 1.1f * rock; f.pose[Pose.TWIST] += .07f * sway; f.pose[Pose.LEAD_HAND + 2] -= .5f * roam; f.pose[Pose.LEAD_HAND + 1] += .35f * sway; f.pose[Pose.REAR_HAND + 1] -= .25f * roam;
            f.pose[Pose.CROUCH] += 0.5f * bob + 0.6f * tired + 0.9f * shaky;
            f.pose[Pose.LEAD_HAND + 1] -= 1.4f * tired + 0.12f * bob; f.pose[Pose.REAR_HAND + 1] -= 1.2f * tired + 0.1f * bob;
            f.pose[Pose.LEAN] += 0.1f * tired;
            f.pose[Pose.ROLL] += 0.08f * shaky * (float) Math.sin(g.time * 5.3 + a.id);
            f.pose[Pose.LEAD_FOOT] += 0.4f * shaky; f.pose[Pose.REAR_FOOT] += 0.4f * shaky;
            // Chris: who he is, before he's thrown anything. One leans on you with his hands down, one hides behind his gloves, one's side-on and bouncing
            float[] k = temper(a); float on = k[0], off = k[1], wait = k[2], hop = Math.max(0, bob);
            f.pose[Pose.LEAN] += .17f * on - .15f * off - .05f * wait; f.pose[Pose.SHIFT] += 1.2f * on - 1.3f * off - .6f * wait; f.pose[Pose.CROUCH] += .8f * on - .2f * off - .8f * hop * wait;
            f.pose[Pose.TWIST] += -.25f * on + .28f * wait;
            f.pose[Pose.LEAD_HAND + 1] += -2f * on + 1.7f * off - 4.2f * wait; f.pose[Pose.LEAD_HAND + 2] += -.4f * on + 1.4f * off + .8f * wait; f.pose[Pose.LEAD_HAND] += .7f * on - .9f * off + .5f * wait;
            f.pose[Pose.REAR_HAND + 1] += -1.8f * on + 1.6f * off + .5f * wait; f.pose[Pose.REAR_HAND + 2] += -.6f * on + .3f * off + .7f * wait; f.pose[Pose.REAR_HAND] += .6f * on - .3f * off;
            f.pose[Pose.LEAD_FOOT + 2] += -.6f * on + .7f * off - .5f * wait; f.pose[Pose.LEAD_FOOT + 1] += .9f * hop * wait; f.pose[Pose.REAR_FOOT + 1] += .7f * hop * wait;
            if (a.cs.blocking) {   // the guard up tight: both forearms in front of the face
                cover(f.pose);
            }
            if (f.evading(g.time)) {
                // slip or step back pose
                float e = (float) Math.sin(Math.PI * Math.min(1, (g.time - f.evadeAt) / Rules.EVADE_TIME));
                if (f.evSide != 0) { f.pose[Pose.ROLL] += 0.42f * f.evSide * e; f.pose[Pose.CROUCH] += 2.4f * e; f.pose[Pose.TWIST] += 0.2f * f.evSide * e; }
                else { f.pose[Pose.LEAN] -= 0.16f * e; f.pose[Pose.CROUCH] += 0.6f * e; }
            }
            p = f.pose;
        }
        boolean south = profile(a).southpaw; float hips = p[Pose.TWIST];
        if (f.tech != null) { float[] ahead = f.shownInit ? f.worn : new float[Pose.N]; Pose.eval(f.tech, Math.min(1, f.s() + .07f), ahead); hips = ahead[Pose.TWIST]; }   // hips first, then the shoulder, then the fist
        Actor t = g.actor(f.target);
        Stance.wear(f, t, p, hips, south, true, f.pause > 0 ? 0 : (float) g.lastDt, g.time);
        f.gripPosed = false;
        float drive = 0;
        if (f.tech != null && f.tech.family == Technique.Family.ELBOW) { float delta = (f.s() - f.tech.keyT[2]) / 0.26f; drive = (float) Math.exp(-delta * delta * 2); a.mFlare = 0; }
        a.mElbow = Stance.hand(Techniques.byId("cross"), south) == 0 ? drive : -drive;
    }
    /** Forearms up in front of the face. */
    static void cover(float[] p) {
        Pose.set(p, Pose.LEAD_HAND, -2.6f, 4.6f, -5.0f); Pose.set(p, Pose.REAR_HAND, -3.2f, 4.4f, -4.6f);
        p[Pose.CROUCH] += 1.6f; p[Pose.LEAN] += 0.1f; p[Pose.TWIST] = .2f; p[Pose.SHIFT] = -.5f;
    }
    void clear(Actor a) { a.mTook = false; a.mW = a.mElbow = a.mFlare = a.mHip = a.mShift = a.mNod = a.mTurn = a.mTilt = a.mLookW = a.mAimW[0] = a.mAimW[1] = 0; }
    /** Drop whatever they were throwing (cops switching to cuffs). */
    public void stand(Actor a) {
        Fighter f = fighters.get(a.id);
        if (f == null) return;
        f.tech = null; f.queued = null; f.comboUntil = 0;
    }

    // --- the player's fight keys
    /** In a hold: the fight owns the keys. */
    public boolean fightKeys(Actor p) { return grapple.of(p) != null; }
    /** Grapple key: reversal if held, grab if standing, tackle if running. */
    public boolean grabKey(Actor p) {
        if (grapple.held(p)) { grapple.reverse(p); return true; }
        if (grapple.of(p) != null || !handles(p)) return false;
        Fighter f = fighter(p);
        f.hostileAt = g.time;
        Actor t = g.time < f.focusUntil + 0.5 || g.time < f.engagedUntil ? g.actor(f.target) : null;
        if (t == null && city.klasp.locked != null) t = city.klasp.locked;
        // tackle: running, lined up, 1-2.5 m
        float speed = (float) Math.hypot(p.vx, p.vz);
        if (t != null && speed >= 3 && inFront(p, t, (float) Math.atan2(-p.vx, -p.vz), (float) Math.cos(Math.toRadians(35)))) {
            float d = p.distTo(t);
            if (d >= 0.7f && d <= 2.5f && p.stamina >= Rules.Fam.TACKLE.stamina) return grapple.tackle(p, t);
        }
        if (t == null || !grapple.ok(p, t)) t = grapple.reachable(p);
        if (t == null || p.stamina < 20 || grapple.take(p, t) == null) return false;
        // Chris: take() charges the whole 20. This took another 14 on top, so a hug was 34. That one was me
        p.sheathed = false; p.armsUsedAt = g.time;
        return true;
    }
    /** Let go with a shove. */
    public void releaseKey(Actor p) { if (grapple.holding(p)) grapple.shove(p); }
    /** Takedown the way you're pushing. */
    public void positionKey(Actor p, float dx, float dz) { if (grapple.holding(p)) grapple.act(p, true, dx, dz); }
    /** Mash to get loose. */
    public void breakFreeKey(Actor p) { if (grapple.held(p)) grapple.struggle(p); }

    // --- persistence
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
