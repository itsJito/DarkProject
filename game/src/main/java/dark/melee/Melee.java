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
        float stance;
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
        double balanceHitAt = -9;
        /** When the guard went up. */
        public double guardAt = -9;
        /** Counter token: one attacker, short fuse. */
        public long tokenOn; public double tokenUntil = -9;
        /** Clean, blocked or whiffed. */
        public boolean clean, blocked, missedIt;
        /** Evade in progress. */
        public double evadeAt = -9; float evX, evZ, evLeft; int evSide;
        /** Flinch from a light hit. */
        float flinch; float flinchX, flinchZ;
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
    /** NPC swing. Same rules as the player. */
    public boolean npcAttack(Npc n, Actor t, boolean heavy) {
        Fighter f = fighter(n);
        if (t != null) f.target = t.id;
        // grapplers grab when close
        Rules.Style st = style(n);
        if (t != null && grapple.of(n) == null && !f.busy() && n.distTo(t) < 1.0f && n.stamina >= 20
                && g.roll(n.id * 13 + f.combo, (long) (g.time * 1000)) < st.grab && grapple.take(n, t) != null) return true;
        // combo cap by style
        if (f.combo >= st.combo && g.time < f.comboUntil && !f.busy()) { f.comboUntil = 0; f.combo = 0; return false; }
        return attack(n, heavy, n.yaw, 0, 0);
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
        if (d <= Rules.Fam.PUSH.reach && g.vox.clear(a.x, a.y + a.height * 0.65f, a.z, t.x, t.y + t.height * 0.6f, t.z) && room(a, 0.55f)) return "opening_push";
        return null;
    }
    /** Why no opener, for the prompt. */
    public String openerWhy(Actor a, Actor t) {
        if (openerFor(a, t) != null) return null;
        if (!handles(a)) return "Hands full";
        float d = t == null ? 99 : (float) Math.hypot(t.x - a.x, t.z - a.z);
        return d > Rules.Fam.PUSH.reach ? "Too far" : "No room";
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
        f.tech = tech; f.fam = fam; f.t = 0; f.struck.clear(); f.prevStrike = null; f.paneHit=false;
        f.quality = prof; f.clean = f.blocked = f.missedIt = false;
        // untrained or gassed = slower
        float k = (1.1f - 0.2f * prof) * (a.stamina < 20 ? 1.1f : 1);
        f.W = fam.windup * k; f.A = fam.active; f.R = fam.recovery * k;
        f.length = f.W + f.A + f.R;
        f.advanceLeft = tech.advance;
        if (t != null) {
            float d = (float) Math.hypot(t.x - a.x, t.z - a.z);
            // small step-in to reach, capped
            float contactGap = Math.max(a.radius + t.radius, tech.ideal - tech.advance - 0.10f);
            // a body on the floor slides: walk onto it
            float cap = tech.against == Technique.Against.DOWN ? 1.6f : 0.6f;
            f.advanceLeft = Math.min(tech.advance + cap, Math.max(tech.advance, d - contactGap));
            f.target = t.id;
        }
        a.stamina = Math.max(0, a.stamina - fam.stamina);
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
            if (f.flinch > 0) f.flinch = Math.max(0, f.flinch - dt * 4.5f);
            boolean engaged = f.gripPosed || able && (g.time < f.engagedUntil || g.time < f.focusUntil || f.tech != null || f.evading(g.time));
            // nobody hostile nearby for 2s: drop the stance
            if (engaged && f.tech == null && !f.gripPosed && g.time - f.hostileAt > Rules.DISENGAGE_SECONDS && !threatNear(a)) f.engagedUntil = Math.min(f.engagedUntil, g.time);
            f.stance += ((engaged ? 1 : 0) - f.stance) * (1 - (float) Math.exp(-(engaged ? 9 : 4) * dt));
            write(a, f);
            if (!engaged && f.stance < 0.01f && f.tech == null && f.balance >= Rules.BALANCE_MAX - 0.5f) { clear(a); fighters.remove(a.id); }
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
        float s0 = f.s();
        f.t += dt;
        float s = f.s();
        Actor t = g.actor(f.target);
        float[] torso = t != null && x.against == Technique.Against.DOWN && g.reactions != null ? g.reactions.torso(t) : null;
        float tx = torso != null ? torso[0] : t != null ? t.x : a.x;
        float tz = torso != null ? torso[2] : t != null ? t.z : a.z;
        // turn into it, no snapping
        if (t != null && t.alive && f.t < f.W + f.A) {
            float want = (float) Math.atan2(a.x - tx, a.z - tz);
            float dy = (float) Math.IEEEremainder(want - a.yaw, 2 * Math.PI);
            float turn = Math.max(-6 * dt, Math.min(6 * dt, dy));
            a.yaw += turn;
            if (a instanceof Npc n) n.wantYaw = a.yaw;
        }
        // step in, not through them or walls
        if (f.advanceLeft > 0 && f.t > f.W * 0.4f && f.t - dt < f.W + f.A) {
            // Budget the step against remaining time so the foot reaches its plant at contact.
            float remaining=Math.max(dt,f.W+f.A*.8f-f.t+dt);
            float m = Math.min(4.2f*dt, f.advanceLeft*dt/remaining);
            if (t != null) {
                float clearance = torso == null ? Math.max(a.radius + t.radius, x.near - x.advance) : a.radius + 0.15f;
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
        boolean active = f.t >= f.W && f.t - dt <= f.W + f.A + LAG;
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
            if (len > 1e-4f) for (Actor v : g.actors()) {
                if (v == a || !v.alive || f.struck.contains(v.id) || v instanceof rpg.animal.Animal && v != t) continue;
                if (Math.hypot(v.x - a.x, v.z - a.z) > 2.6f) continue;
                float hit = HitVolumes.ray(g, v, from[0], from[1], from[2], dx / len, dy / len, dz / len, len, 2 * Body.PX);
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
    void execution(Fighter f) {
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
        return new float[]{a.x + rx * lx + fx * lz, a.y + ly, a.z + rz * lx + fz * lz};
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
        if (guarding && punch && stationary && g.time - vf.guardAt <= Rules.PARRY_WINDOW && v.stamina >= Rules.PARRY_COST) d = Defended.PARRY;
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
            f.flinch = 0.6f; f.flinchX = -ax / al; f.flinchZ = -az / al;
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
        if (vf != null) { vf.balance = Math.max(0, vf.balance - bal); vf.balanceHitAt = g.time; }
        // damage through the normal path, guard already handled
        boolean wasBlocking = v.cs.blocking;
        v.cs.blocking = false;
        city.ballistics.meleeShare = healthShare;
        g.combat.resolve(a, v, 1, 0, rpg.item.ItemDef.DamageType.BLUNT, null, px, py, pz, x.name, behind(v, a));
        city.ballistics.meleeShare = -1;
        if (d == Defended.HIT) landed.merge(x.id, 1, Integer::sum);   // clean contact, hurt or not (a push hurts nobody)
        if (!v.alive || !person) return;
        boolean broke = d == Defended.GUARD && fam == Rules.Fam.HEAVY && vf.balance <= 0;
        v.cs.blocking = wasBlocking && !broke;
        if (broke && g.fx != null) g.fx.text("Guard broken", v.x, v.y + v.height + 0.3f, v.z, 0xFFFF8040);
        if (fam.opener() && v instanceof Npc rn) { g.ai.provoked(rn, a); vf.target = a.id; }
        react(a, f, v, vf, d, broke, dx, dz, px, py, pz);
    }

    /** Flinch, stagger, fall or KO. */
    void react(Actor a, Fighter f, Actor v, Fighter vf, Defended d, boolean broke, float dx, float dz, float px, float py, float pz) {
        Rules.Fam fam = f.fam;
        boolean clean = d == Defended.HIT;
        // lights out (NPCs). player just drops
        boolean koRange = v.hp >= 1 && v.hp <= v.maxHp() * Rules.KO_HEALTH;
        if (clean && !fam.opener() && vf.balance <= 0 && koRange && v instanceof Npc n && !city.consciousness.unconscious(n)) {
            knockdowns++;
            city.consciousness.knockOut(n, a, Math.min(1, fam.balance / 30f), dx, dz);
            return;
        }
        if (vf.balance <= 0 && (clean || broke)) {
            // no balance left: down they go
            knockdowns++;
            vf.wentDown = true;
            g.reactions.knockDown(v, dx, dz, 60f + 2.2f * fam.balance, v.x, v.y + v.height * 0.68f, v.z);
            if (v == g.player) g.player.cs.staggered = Math.max(g.player.cs.staggered, 0.6f);
            return;
        }
        if (broke || clean && (fam == Rules.Fam.HEAVY || fam == Rules.Fam.SHOVE || fam == Rules.Fam.PUSH || fam == Rules.Fam.KICK && v.cs.staggered > 0)) {
            // stagger back
            staggers++;
            v.cs.staggered = Math.max(v.cs.staggered, broke ? 0.8f : 0.55f);
            if (v instanceof Npc) g.reactions.struck(v, dx, 0.1f, dz, 30f + 1.4f * fam.balance, 12f + fam.balance * 0.4f, px, py, pz);
            else stepBack(v, dx, dz, fam == Rules.Fam.PUSH || fam == Rules.Fam.SHOVE ? 0.55f : 0.35f);
            return;
        }
        if (clean) {
            // light hit: flinch
            flinches++;
            vf.flinch = fam == Rules.Fam.SLAP ? 1 : 0.8f; vf.flinchX = dx; vf.flinchZ = dz;
        }
    }
    /** Small stumble back. */
    void stepBack(Actor v, float dx, float dz, float m) {
        float nx = v.x + dx * m, nz = v.z + dz * m;
        if (g.vox.navigation.validPoint(nx, v.y, nz, door -> false)) g.nudge(v, nx, nz);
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
        float dist = Rules.EVADE_SIDE;
        if (from != null) {
            float tx = a.x - from.x, tz = a.z - from.z, tl = Math.max(1e-3f, (float) Math.hypot(tx, tz));
            float along = (dx * tx + dz * tz) / tl;
            if (along > 0.5f) { dx = tx / tl; dz = tz / tl; dist = Rules.EVADE_BACK; }
            else { float sd = dx * -tz / tl + dz * tx / tl >= 0 ? 1 : -1; dx = -tz / tl * sd; dz = tx / tl * sd; f.evSide = (int) sd; }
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
            if (toContact > -0.02f && toContact < Rules.EVADE_TIME) { f.tokenOn = in.a.id; f.tokenUntil = g.time + Rules.EVADE_TIME + Rules.COUNTER_WINDOW; }
        }
        g.state.commit("Evade", a.id, from == null ? 0 : from.id, null, 0, a.name + (f.evSide == 0 ? " steps back" : " slips"));
        return true;
    }
    void evadeStep(Fighter f, float dt) {
        Actor a = f.a;
        if (f.evLeft <= 0) return;
        float m = Math.min(f.evLeft, (f.evSide == 0 ? Rules.EVADE_BACK : Rules.EVADE_SIDE) / Rules.EVADE_TIME * dt);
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
                float parry = st == Rules.Style.INEXPERIENCED ? 0 : skill * (st == Rules.Style.DEFENSIVE ? 0.45f : 0.25f);
                float cover = parry + st.guard + 0.35f * skill;
                float slip = cover + (st == Rules.Style.INEXPERIENCED ? 0.15f : p.footwork * (st == Rules.Style.DEFENSIVE ? 0.4f : 0.2f));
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
        f.gripPosed = false;
        if (f.tech == null && !posed) {
            // idle guard: bounce, slump when tired, wobble when off balance
            System.arraycopy(Pose.GUARD, 0, f.pose, 0, Pose.N);
            float bob = (float) Math.sin(g.time * 2 * Math.PI * 1.6 + a.id);
            float tired = a.stamina < 25 ? (25 - a.stamina) / 25f : 0;
            float shaky = f.balance < 40 ? (40 - f.balance) / 40f : 0;
            f.pose[Pose.CROUCH] += 0.25f * bob + 0.6f * tired + 0.9f * shaky;
            f.pose[Pose.LEAD_HAND + 1] -= 1.4f * tired + 0.12f * bob; f.pose[Pose.REAR_HAND + 1] -= 1.2f * tired + 0.1f * bob;
            f.pose[Pose.LEAN] += 0.1f * tired;
            f.pose[Pose.ROLL] += 0.08f * shaky * (float) Math.sin(g.time * 5.3 + a.id);
            f.pose[Pose.LEAD_FOOT] += 0.4f * shaky; f.pose[Pose.REAR_FOOT] += 0.4f * shaky;
            if (a.cs.blocking) {   // the guard up tight: both forearms in front of the face
                Pose.set(f.pose, Pose.LEAD_HAND, -1.3f, 1.9f, -3.4f); Pose.set(f.pose, Pose.REAR_HAND, -1.6f, 2.0f, -2.8f);
                f.pose[Pose.CROUCH] += 0.6f; f.pose[Pose.LEAN] += 0.08f;
            }
            if (f.evading(g.time)) {
                // slip or step back pose
                float e = (float) Math.sin(Math.PI * Math.min(1, (g.time - f.evadeAt) / Rules.EVADE_TIME));
                if (f.evSide != 0) { f.pose[Pose.ROLL] += 0.32f * f.evSide * e; f.pose[Pose.CROUCH] += 1.8f * e; f.pose[Pose.TWIST] += 0.2f * f.evSide * e; }
                else { f.pose[Pose.LEAN] -= 0.16f * e; f.pose[Pose.CROUCH] += 0.6f * e; }
            }
            float moving = Math.min(1, (float) Math.hypot(a.vx, a.vz) / 1.5f);
            f.pose[Pose.LEAD_FOOT_W] *= 1 - moving; f.pose[Pose.REAR_FOOT_W] *= 1 - moving;
            p = f.pose;
        }
        if (f.flinch > 0) {
            // flinch pose
            if (p != f.pose) { System.arraycopy(p, 0, f.pose, 0, Pose.N); p = f.pose; }
            float fl = f.flinch * f.flinch;
            float fxw = (float) -Math.sin(a.yaw), fzw = (float) -Math.cos(a.yaw);
            float back = -(f.flinchX * fxw + f.flinchZ * fzw), across = f.flinchX * -fzw + f.flinchZ * fxw;
            p[Pose.LEAN] -= 0.18f * fl * Math.max(0.3f, back);
            p[Pose.ROLL] += 0.16f * fl * across;
            p[Pose.TWIST] += 0.2f * fl * across;
            p[Pose.LEAD_HAND + 1] -= 1.0f * fl; p[Pose.REAR_HAND + 1] -= 0.8f * fl;
        }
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
        p.stamina -= 14;   // 20 at commitment (the hold's own 6 is charged by take)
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
