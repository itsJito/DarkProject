package dark.law;

import dark.City;
import dark.klasp.Qte;
import dark.world.CityFixtures;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Taking someone in, as bodies do it (gamefixes: the arrest and resistance mechanic). One system for every arrest:
 *
 * <p>The player: an officer who has the grounds closes in (APPROACH), takes hold from behind (GRAPPLE: both bound in one
 * restraint, the player's movement, weapons and blows locked), and at the grapple's marker a resistance window opens
 * (RESIST): a quick-time event on the KLASP positive key (F by default) - each press a struggle the body shows, the meter
 * draining between them, the threshold set by the player's state and the officer's position (health, the wanted level,
 * officers close, earlier attempts). Filled in time, the player breaks free (BREAK_FREE): the officer staggered, the hold
 * released, the pursuit back on and a star more. Not filled - no input, too little, or compliance - and the cuffs go on
 * (CUFFING), past the point of no return, and the booking follows. Surrender enters the same sequence, calmer; the player
 * may still struggle once the hands are on them.
 *
 * <p>Anyone else: the cuffs go on where they stand (the same restraint, shown), then the arresting officer walks them to
 * the station and into a cell - an empty cell if there is one, the least crowded if not - and locks it. Out of the
 * player's sight the walk is not simulated step by step: the prisoner is put in the cell.
 */
public final class Arrests {
    public enum Phase { NONE, APPROACH, GRAPPLE, RESIST, BREAK_FREE, CUFFING }

    /** Seconds of each phase: the grapple before the window opens, the window, the cuffs, the break. */
    public static final float GRAPPLE = 0.8f, WINDOW = 3.2f, CUFF = 1.8f, BREAK = 0.7f, APPROACH_MAX = 8;
    /** The resistance meter: per press, drain per second, and the threshold before the difficulty coefficient. */
    public static final float PER_PRESS = 1, DECAY = 2.4f, BASE_THRESHOLD = 9;
    static final String QTE_ID = "arrest-resist";

    private final Rpg g;
    private final City city;

    // ---- the player's arrest
    public Phase phase = Phase.NONE;
    public long officer;
    public boolean surrendered;
    public double phaseAt;
    String jurisdiction = DevCity.CITY;
    /** The difficulty of the current window (the threshold's multiplier) and the struggle shown (0..1). */
    public float coefficient = 1;
    public int attempts, brokeFree, cuffed;
    /** How the last arrest of the player ended (for the inspector and the checks). */
    public String lastEnd = "";

    // ---- other arrests: who is being walked in, by whom, to which cell
    public static final class Escort {
        public final long suspect, officer;
        public final int cell;
        public String stage = "CUFFING";
        public double since, began;
        /** The officer's got to him. Nothing starts till then. */
        boolean here;
        /** Whoever's on their way over to pick up a kneeling prisoner. */
        long fetcher;
        /** The raided place's door they're leaving by, how far through it they are, since when it's their turn, and whether they're well clear of it. */
        /** When he'll try it on (-1: hasn't thought about it, 0: not this one, or he's had his go). */
        double tryAt = -1; public boolean tried, caught;
        rpg.objects.Door exit; int exitStep; double turnAt; boolean gone;
        /** Where they get put on their knees. */
        float[] spot;
        float glideX, glideZ; double progressAt, keyAt, glideAt, guideAt, retryAt = -9; boolean waiting;
        int[] guide, oguide; int guideStep, oguideStep; double oretryAt = -9;
        /** A line on how the walk stands, for the checks. */
        /** Breadcrumbs of the walk: the last places it got to, a metre or more apart. */
        private final float[] crumbs = new float[24]; private int crumb;
        boolean fresh(float x, float z) {
            for (int i = 0; i < crumbs.length; i += 2) if ((crumbs[i] != 0 || crumbs[i + 1] != 0) && Math.hypot(crumbs[i] - x, crumbs[i + 1] - z) < 1.2f) return false;
            crumbs[crumb] = x; crumbs[crumb + 1] = z; crumb = (crumb + 2) % crumbs.length;
            return true;
        }
        public String trace() { return stage + (guide != null ? " guided " + guideStep + "/" + guide.length : "") + (oguide != null ? " officer-guided " + oguideStep + "/" + oguide.length : "") + (glideX != 0 ? " door-glide" : "") + (waiting ? " queued" : ""); }
        /** How the cuffs went on (the standing holds: wall, counter, knees, turned, or the calm default). */
        public Staging staging;
        /** Whether they fought it (fled, fought the officers): the rougher holds, and a struggle shown before the cuffs. */
        public boolean resisting;
        public double progressAt() { return progressAt; }
        Escort(long suspect, long officer, int cell, double now) { this.suspect = suspect; this.officer = officer; this.cell = cell; this.since = now; this.began = now; this.progressAt = now; }
    }
    public final Map<Long, Escort> escorts = new HashMap<>();
    /** The cell each held resident is in (the police station's cells). */
    public final Map<Long, Integer> cellOf = new HashMap<>();
    public int walkedIn, placedDirect;
    public final List<String> log = new ArrayList<>();
    private double nextAudit;

    public Arrests(Rpg g, City city) { this.g = g; this.city = city; }

    // ================================================================== the player
    public boolean busy() { return phase != Phase.NONE; }

    /** Cop got shaken off: give it a few seconds. */
    private final Map<Long, Double> thrownOff = new HashMap<>();
    /** Fight-started arrests (checks). */
    public int takedownsStarted;
    /** Should this cop grab the player now? Needs a reason (stars, real bounty, or you hit them), no gun on them, in reach. One star: grab as soon as you're not mid-swing. Two+: only once you're beat, gassed, staggered or running. */
    public boolean mayTakeHold(Npc n, float d) {
        var p = g.player;
        if (busy() || !p.alive || g.law.inCustody(p) || p.restraint != 0 || !n.watch() || !n.alive || n.ragdoll != 0 || n.reacting) return false;
        if (city.consciousness.unconscious(n) || n.cs.staggered > 0 || city.melee.grapple.of(n) != null) return false;
        if (city.policeArms.lethal(p) || city.melee.grapple.of(p) != null || g.carrying.busy(p)) return false;
        Double off = thrownOff.get(n.id);
        if (off != null && g.time - off < 6) return false;
        int stars = city.enforcement.stars();
        String jur = n.homeJurisdiction;
        boolean grounds = stars > 0 || g.law.bounty(p.id, jur) > 0 && !g.law.petty(p.id, jur) || g.law.resisting(p.id, jur)
                || n.cs.lastAttacker == p.id && g.time - n.cs.lastHurt < 60 || n.provokedBy(p.id, g.time);
        if (!grounds) return false;
        if (d > 1.5f || Math.abs(p.y - n.y) > 0.8f || !g.ai.canSee(n, p)) return false;
        var f = city.melee.of(p);
        boolean swinging = f != null && f.busy() && !f.recovering();
        float hp = p.hp / (float) Math.max(1, p.maxHp());
        boolean beaten = hp <= 0.4f || p.stamina < 15 || p.cs.staggered > 0 || p.reacting || p.ragdoll != 0 || city.melee.balance(p) < 30
                || f != null && g.time - p.cs.lastAttack > 1.2 && p.cs.lastHurt > 0 && g.time - p.cs.lastHurt < 3;
        boolean fleeing = (p.running || p.sprinting) && d < 1.3f;
        if (stars <= 1) return !swinging || beaten;
        return beaten || fleeing;
    }

    /** An officer takes the player in: the approach, the hold, the window to resist. */
    public void player(Npc by, boolean surrender) {
        if (by == null || !by.alive) { g.law.arrest(g.player, jurisdiction, by); return; }
        if (busy() || g.law.inCustody(g.player)) return;
        officer = by.id; surrendered = surrender; jurisdiction = DevCity.CITY;
        phase = Phase.APPROACH; phaseAt = g.time;
        by.duty = new Duty(Duty.Kind.STANDOFF, 0, g.player.x, g.player.z, Float.NaN, false, g.time + 30, "taking the player in");
        by.duty.target = g.player.id; by.nextThink = 0;
        if (g.ui != null) g.ui.closeDialog();
        g.ai.say(by, surrender ? "Turn around. Hands behind your back." : "Don't move! Hands behind your back!");
        g.state.commit("ArrestApproach", by.id, g.player.id, jurisdiction, 0, surrender ? "surrendered" : "apprehended");
    }

    void updatePlayer(float dt) {
        var p = g.player;
        Npc n = g.actor(officer) instanceof Npc o ? o : null;
        if (p.running || p.sprinting) ranAt = g.time;
        if (phase == Phase.NONE) { ease(p, dt); framing = 0; return; }
        frame(p, n, dt);
        if (!p.alive || n == null || !n.alive || n.cs.staggered > 0 && phase != Phase.BREAK_FREE && phase != Phase.APPROACH) { abort(n, "the hold was broken"); return; }
        double t = g.time - phaseAt;
        switch (phase) {
            case APPROACH -> {
                if (n.duty != null) { n.duty.x = p.x; n.duty.z = p.z; if (n.distTo(p) > 1.4f) n.duty.arrivedAt = -1; }
                if (n.distTo(p) > 10) { resisted(n, "ran from the arrest"); return; }
                if (p.reacting) return;   // still down from a take-down: the officer waits beside them
                if (n.distTo(p) < 1.4f || t > APPROACH_MAX) grapple(n);
            }
            case GRAPPLE -> { hold(p, n, dt, 0); if (t >= staging.grapple()) openWindow(n); }
            case RESIST -> {
                Qte.Event e = city.klasp.qte.current;
                float struggle = e == null ? 0 : Math.min(1, e.rate(g.time) / 7f);
                if (struggle>0 && Orders.RESIST.ready(n,g.time,4)) g.ai.say(n,Orders.RESIST.pick(n,g.time));
                hold(p, n, dt, struggle);
                Qte.Event done = city.klasp.qte.take(QTE_ID);
                if (done != null) {
                    if (done.succeeded) breakFree(n);
                    else cuff(n, done.presses == 0 ? "complied" : "subdued");
                } else if (e == null) cuff(n, "complied");
            }
            case BREAK_FREE -> {
                p.restraint = Actor.HELD; n.restraint = Actor.HOLDING;
                p.struggle = n.struggle = 1;
                // thrown off: the officer's grip goes, and on the ground the suspect heaves up onto a knee
                if (staging != null && staging.kind.lying()) p.proneTilt = Math.max(0, p.proneTilt - dt * 2.2f);
                if (t >= BREAK) release(n);
            }
            case CUFFING -> {
                p.restraint = Actor.CUFFED; n.restraint = Actor.HOLDING; p.struggle = n.struggle = 0;
                hold(p, n, dt, 0);
                if (t >= CUFF) book(n);
            }
            default -> { }
        }
    }
    private void grapple(Npc n) {
        var p = g.player;
        // the hold this place and moment call for (and the angle the officer comes in at): the officer and anyone helping
        // are put to it frame by frame from here (stage)
        staging = choose(p, n, surrendered, false);
        takedowns.merge(staging.kind, 1, Integer::sum);
        second = third = 0;
        int want = staging.kind == Takedown.TEAM ? 1 : staging.kind == Takedown.PILE ? 2 : 0;
        for (int k = 0; k < want; k++) {
            Npc best = null;
            for (Npc o : g.npcs) if (o != n && o.id != second && o.alive && o.loaded && o.watch() && o.restraint == 0 && !g.law.inCustody(o) && o.distTo(p) < 5 && (best == null || o.distTo(p) < best.distTo(p))) best = o;
            if (best == null) break;
            best.duty = new Duty(Duty.Kind.STANDOFF, 0, best.x, best.z, Float.NaN, true, g.time + 30, "helping take the player in");
            best.duty.target = p.id; best.duty.arrivedAt = g.time; putAway(best);
            if (k == 0) second = best.id; else third = best.id;
        }
        if (n.duty != null) { n.duty.x = n.x; n.duty.z = n.z; n.duty.arrivedAt = g.time; n.duty.until = g.time + 30; }
        // a gun is put away for the hold - unless it is the thing being taken off them
        if (staging.kind != Takedown.DISARM) city.loadout.holsterHand();
        putAway(n);
        phase = Phase.GRAPPLE; phaseAt = g.time; grappleAt = g.time;
        g.ai.say(n, bark(staging, surrendered));
        if (g.sfx != null && staging.kind.lying()) g.sfx.play("heavyhit", p.x, p.y + 0.3f, p.z, 0.55f, 0.8f, 18);
        g.state.commit("ArrestGrapple", n.id, p.id, jurisdiction, 0, staging.toString());
    }
    private double grappleAt;
    private void openWindow(Npc n) {
        var p = g.player;
        int officers = 0;
        for (Npc o : g.npcs) if (o != n && o.alive && o.watch() && o.distTo(p) < 6) officers++;
        int stars = city.enforcement.stars();
        float hurt = 1 - Math.max(0, Math.min(1, p.hp / (float) p.maxHp()));
        coefficient = 1 + 0.12f * Math.max(0, stars - 1) + 0.18f * Math.min(3, officers) + 0.3f * attempts + 0.55f * hurt - (surrendered ? 0.1f : 0);
        // the hold itself: pinned on the ground under two is harder to fight than a hand on the wrist; taken from behind,
        // there was no seeing it coming
        if (staging != null) coefficient += staging.kind.hold() + (staging.angle == Angle.BACK ? 0.1f : staging.angle == Angle.FRONT ? -0.05f : 0);
        coefficient = Math.max(0.8f, Math.min(1.9f, coefficient));
        attempts++;
        city.klasp.qte.mash(QTE_ID, "Resist arrest", WINDOW, PER_PRESS, DECAY, BASE_THRESHOLD * coefficient);
        phase = Phase.RESIST; phaseAt = g.time;
    }
    private void hold(Actor p, Npc n, float dt, float struggle) {
        p.restraint = phase == Phase.CUFFING ? Actor.CUFFED : Actor.HELD;
        n.restraint = Actor.HOLDING;
        p.struggle += (struggle - p.struggle) * Math.min(1, dt * 8);
        n.struggle = p.struggle;
        p.cs.heldT = Math.max(p.cs.heldT, 0.25f);
        p.restraintBlend = Math.min(1, p.restraintBlend + dt * 5);
        n.restraintBlend = Math.min(1, n.restraintBlend + dt * 5);
        if (staging == null) staging = choose(p, n, surrendered, false);
        stage(p, n, g.actor(second) instanceof Npc a ? a : null, g.actor(third) instanceof Npc b ? b : null, staging, g.time - grappleAt, dt);
        for (long id : new long[]{second, third}) if (g.actor(id) instanceof Npc h) h.struggle = p.struggle;
    }
    private void breakFree(Npc n) {
        var p = g.player;
        brokeFree++;
        thrownOff.put(n.id, g.time);
        phase = Phase.BREAK_FREE; phaseAt = g.time;
        g.ai.say(n, Orders.ESCAPE.pick(n,g.time));
        g.state.commit("ArrestResisted", p.id, n.id, jurisdiction, 0, "broke free (" + Math.round(coefficient * 100) + "%)");
    }
    private void release(Npc n) {
        var p = g.player;
        standUp(p);
        // the officer thrown off - a real shove (Sydney): off the back of someone on the ground they are heaved over sideways,
        // from behind they reel back and catch themselves, or go down if the heave was big enough - and the player is free
        boolean ground = staging != null && staging.kind.lying();
        Npc[] holders = {n, g.actor(second) instanceof Npc h2 ? h2 : null, g.actor(third) instanceof Npc h3 ? h3 : null};
        clear(p, n); // clears the helper IDs, so capture the entire hold first
        for (int i = 0; i < holders.length; i++) {
            Npc o = holders[i];
            if (o == null || !o.alive || o.distTo(p) > 2.2f) continue;
            float dx = o.x - p.x, dz = o.z - p.z, d = Math.max(0.1f, (float) Math.hypot(dx, dz));
            float ux = dx / d, uz = dz / d, imp = (ground ? 120 : 95) * (i == 0 ? 1 : 0.75f) * (0.85f + 0.3f * Math.min(1, coefficient));
            o.cs.staggered = Math.max(o.cs.staggered, 1.2f);
            if (ground && i == 0) g.reactions.knockDown(o, ux, uz, imp, o.x - ux * 0.1f, o.y + 1.0f, o.z - uz * 0.1f);
            else g.reactions.struck(o, ux, 0.12f, uz, imp, 0.9f, o.x - ux * 0.15f, o.y + 1.25f, o.z - uz * 0.15f);
            if (o.ragdoll == 0) { float bx = o.x + ux * 0.7f, bz = o.z + uz * 0.7f; if (g.vox.navigation.validPoint(bx, o.y, bz, q -> true)) g.nudge(o, bx, bz); }
        }
        if (g.sfx != null) g.sfx.play("heavyhit", p.x, p.y + 1, p.z, 0.7f, 1.1f, 14);
        resisted(n, "broke free of the arrest");
    }
    private void resisted(Npc n, String how) {
        phase = Phase.NONE; lastEnd = "resisted: " + how;
        city.klasp.qte.cancel(QTE_ID);
        clear(g.player, n);
        if (n != null) {
            n.duty = null; g.ai.provoked(n, g.player); n.nextThink = 0;
            g.law.resist(g.player, n);
        }
        city.enforcement.resisted(how);
        city.notices.critical("Resisted arrest: wanted level up"); city.wantedCue();
    }
    /** The arresting officer's name as the cuffs went on (the arrest screen names them). */
    public String officerName;
    private void cuff(Npc n, String how) {
        phase = Phase.CUFFING; phaseAt = g.time; cuffed++;
        officerName = n == null ? null : n.name;
        // the same sting as a death: being taken in is the run ending too, and it should land as hard
        if (g.sfx != null) g.sfx.ui("deathmusic", 0.9f);
        g.ai.say(n, how.equals("complied") ? "Good. You're under arrest." : "Got you. You're under arrest.");
        g.state.commit("ArrestCuffed", n.id, g.player.id, jurisdiction, 0, how);
    }
    private void book(Npc n) {
        phase = Phase.NONE; lastEnd = "booked";
        g.player.proneTilt = 0; g.player.restraintStyle = 0;
        clear(g.player, n);
        if (n.duty != null && n.duty.kind == Duty.Kind.STANDOFF) n.duty = null;
        g.law.arrest(g.player, jurisdiction, n);
    }
    private void abort(Npc n, String why) {
        phase = Phase.NONE; lastEnd = "aborted: " + why + (n == null ? " (no officer)" : " (" + n.name + (n.alive ? "" : ", dead") + ", staggered " + n.cs.staggered + ")");
        city.klasp.qte.cancel(QTE_ID);
        standUp(g.player);
        clear(g.player, n);
        if (n != null && n.duty != null && n.duty.kind == Duty.Kind.STANDOFF) n.duty = null;
        g.state.commit("ArrestAborted", n == null ? 0 : n.id, g.player.id, jurisdiction, 0, why);
    }
    private void clear(Actor p, Npc n) {
        p.restraint = 0; p.struggle = 0; p.cs.heldT = 0;
        if (n != null) { n.restraint = 0; n.struggle = 0; n.restraintStyle = 0; n.proneTilt = 0; }
        for (long id : new long[]{second, third}) if (g.actor(id) instanceof Npc h) {
            h.restraint = 0; h.struggle = 0; h.restraintStyle = 0; h.proneTilt = 0;
            if (h.duty != null && h.duty.kind == Duty.Kind.STANDOFF) h.duty = null;
        }
        second = third = 0;
    }
    /** Both hands for the hold: whatever the officer has in hand is put away (holstered, hung on the belt). */
    private void putAway(Npc n) { if (!n.sheathed) { n.sheathed = true; n.sheatheAt = g.time; } }
    /** After a hold: the arms come back, and someone left on the ground gets up (the style goes once they are up). */
    private void ease(Actor a, float dt) {
        if (a.restraint != 0) return;
        if (a.restraintBlend > 0) a.restraintBlend = Math.max(0, a.restraintBlend - dt * 4);
        if (a.proneTilt > 0) { a.proneTilt = Math.max(0, a.proneTilt - dt * 2.4f); a.proneTwist = 0; }
        if (a.proneTilt <= 0 && a.restraintBlend <= 0) a.restraintStyle = 0;
    }
    /** A scenario reset: everything let go. */
    public void reset() {
        if (busy()) abort(g.actor(officer) instanceof Npc n ? n : null, "reset");
        for (var e : new ArrayList<>(escorts.values())) finish(e, true);
        escorts.clear();
    }


    // ================================================================== takedowns
    /**
     * (gamefixes: contextual arrests) How the hold is made depends on where it happens and how it comes about. The space
     * round the suspect is sounded at knee, waist, chest and head height in sixteen directions, and what they are doing
     * is read (running, crouched, armed, giving up), as is who else is close:
     * <ul>
     * <li>DIVE - running: a flying tackle; both go down, the officer landing on them and coming up to a knee.</li>
     * <li>PILE - three or more officers close and room to go down: put on the ground with one on the back, one on the legs.</li>
     * <li>DISARM - a weapon in hand: a wrist lock, the weapon stripped and dropped, the arm wrenched up the back.</li>
     * <li>CROUCH - crouched or in cover: pressed down onto the knees, then flat.</li>
     * <li>BENT_OVER - a waist-high counter, table or ledge at hand: folded over it and held down.</li>
     * <li>WALL - a wall at hand: shoved face to it, hands on it, cheek turned away.</li>
     * <li>KNEEL - giving up with room about them: on the knees, fingers laced behind the head.</li>
     * <li>TACKLE - room to go down: taken to the ground and pinned.</li>
     * <li>TEAM - tight space and a second officer: an arm apiece.</li>
     * <li>TURN - tight space, one officer: turned round and held standing.</li>
     * <li>CALM - the default that always works, when nothing else fits (no room behind to turn them, or a quiet giving-up
     * in a cramped spot): the officer steps in at their side and the hands go behind their back where they stand - no
     * turn, no shove.</li>
     * </ul>
     * Every one of them reads the angle the officer comes in at. A fall goes away from the officer - from behind straight
     * down onto the face, from the front onto the back and rolled over, from the side onto that side and rolled over. A
     * standing hold turns the suspect away from the officer through a half or a quarter turn, and the officer takes the
     * shoulder on the side they came from. The context also bears on the odds of struggling free.
     */
    public enum Takedown { TURN, WALL, TACKLE, BENT_OVER, KNEEL, TEAM, DIVE, DISARM, PILE, CROUCH, CALM;
        public boolean lying() { return this == TACKLE || this == DIVE || this == PILE || this == CROUCH; }
        /** The bearing on the odds of struggling free (added to the window's coefficient). */
        public float hold() {
            return switch (this) {
                case TURN -> 0; case WALL -> 0.1f; case TACKLE -> 0.25f; case BENT_OVER -> 0.15f; case KNEEL -> -0.05f;
                case TEAM -> 0.3f; case DIVE -> 0.3f; case DISARM -> 0.15f; case PILE -> 0.5f; case CROUCH -> 0.2f; case CALM -> -0.1f;
            };
        }
    }
    public enum Angle { FRONT, BACK, LEFT, RIGHT }
    /** A hold as staged: what kind, the angle the officer came in at, where the held body is put and which way it ends up. */
    public static final class Staging {
        public final Takedown kind; public final Angle angle;
        /** Where the held one is put (the pin), the way they end up facing, the way a fall goes; side: the officer's (+1 right). */
        public final float x, z, yaw; public float fallYaw; public final int side;
        public float twist0;
        /** A fall on the ground goes to Sydney (the physical body): when it was handed over, and whether it has landed. */
        public boolean physical, landed, proneFromSydney; public double fellAt;
        Staging(Takedown kind, Angle angle, float x, float z, float yaw, float fallYaw, int side) { this.kind = kind; this.angle = angle; this.x = x; this.z = z; this.yaw = yaw; this.fallYaw = fallYaw; this.side = side; }
        /** How long the officer needs to have the hold made, before the struggle can be tried (a fall needs a roll over). */
        public float grapple() { return kind.lying() ? (angle == Angle.BACK ? 1.55f : 2.25f) + (kind == Takedown.CROUCH ? 0.35f : 0) : kind == Takedown.DISARM ? 1.0f : GRAPPLE; }
        @Override public String toString() { return kind + " from the " + angle.name().toLowerCase(); }
    }
    /** The player's current hold, and how many of each kind have been made (the inspector and the checks). */
    public Staging staging;
    public final Map<Takedown, Integer> takedowns = new java.util.EnumMap<>(Takedown.class);
    private long second, third;
    /** The heading a body faces walking toward (dx, dz). */
    static float heading(float dx, float dz) { return (float) Math.atan2(-dx, -dz); }
    public static float wrapAngle(float a) { return wrap(a); }
    static float wrap(float a) { while (a > Math.PI) a -= (float) (2 * Math.PI); while (a < -Math.PI) a += (float) (2 * Math.PI); return a; }
    static float smooth(float k) { k = Math.max(0, Math.min(1, k)); return k * k * (3 - 2 * k); }

    /** Which side of the suspect the officer comes in at, by the suspect's own facing. */
    public static Angle angleOf(Actor p, Actor n) {
        float dx = n.x - p.x, dz = n.z - p.z;
        float f = dx * (float) -Math.sin(p.yaw) + dz * (float) -Math.cos(p.yaw), r = dx * (float) Math.cos(p.yaw) + dz * (float) -Math.sin(p.yaw);
        return Math.abs(f) >= Math.abs(r) ? (f > 0 ? Angle.FRONT : Angle.BACK) : (r > 0 ? Angle.RIGHT : Angle.LEFT);
    }
    /** How far along a direction from a point the first solid lies, at a height above the floor (99: clear for max). */
    public float solidAt(float x, float y, float z, float ux, float uz, float h, float max) {
        // physically solid, not merely out of sight: glass is a wall (a sight test sees through it, and a shop window
        // above its sill read as a counter to be bent over)
        int yy = (int) Math.floor(y + h);
        for (float d = 0.25f; d <= max + 1e-3f; d += 0.1f) if (g.vox.solid((int) Math.floor(x + ux * d), yy, (int) Math.floor(z + uz * d))) return d;
        return 99;
    }
    /** Room to go down: clear at knee and chest height all round to 2.2 m, and the ground there to lie on. */
    public boolean openGround(float x, float y, float z) {
        for (int k = 0; k < 12; k++) {
            float ux = (float) Math.cos(k * Math.PI / 6), uz = (float) Math.sin(k * Math.PI / 6);
            if (solidAt(x, y, z, ux, uz, 0.4f, 2.2f) < 99 || solidAt(x, y, z, ux, uz, 1.2f, 2.2f) < 99) return false;
        }
        return true;
    }
    private boolean groundAhead(float x, float y, float z, float yaw, float len) {
        float fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw);
        return solidAt(x, y, z, fx, fz, 0.35f, len) >= 99 && g.vox.navigation.validPoint(x + fx * len, y, z + fz * len, d -> true);
    }

    /**
     * The hold for this place and this moment. compliant: giving up (no tackle, no dive); npc: a resident being taken in -
     * the streamlined version: every context but the ones that need officers called over (TEAM, PILE), and no quick-time
     * window (whether they fight it is their case's, and shown as a struggle before the cuffs).
     */
    public Staging choose(Actor p, Npc n, boolean compliant, boolean npc) {
        Angle ang = angleOf(p, n);
        int side = ang == Angle.LEFT ? -1 : ang == Angle.RIGHT ? 1 : ((n.x - p.x) * Math.cos(p.yaw) - (n.z - p.z) * Math.sin(p.yaw) >= 0 ? 1 : -1);
        float away = heading(p.x - n.x, p.z - n.z);   // facing away from the officer: the way a fall goes, the way a turn ends
        // the nearest wall (solid at chest and head) and the nearest waist-high surface (solid at the waist, clear above)
        float wall = 99, bench = 99, wx = 0, wz = 0, bx = 0, bz = 0;
        for (int k = 0; k < 16; k++) {
            float ux = (float) Math.cos(k * Math.PI / 8), uz = (float) Math.sin(k * Math.PI / 8);
            float dc = solidAt(p.x, p.y, p.z, ux, uz, 1.1f, 1.3f), dh = solidAt(p.x, p.y, p.z, ux, uz, 1.6f, 1.3f);
            if (dc < 99 && dh < 99 && Math.max(dc, dh) < wall && broad(p, k, 1.1f, Math.max(dc, dh))) { wall = Math.max(dc, dh); wx = ux; wz = uz; }
            float dw = solidAt(p.x, p.y, p.z, ux, uz, 0.85f, 1.1f);
            if (dw < 99 && dw < bench && solidAt(p.x, p.y, p.z, ux, uz, 1.3f, dw + 0.5f) >= 99 && broad(p, k, 0.85f, dw)) { bench = dw; bx = ux; bz = uz; }
        }
        int near = 0;
        for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && o.watch() && o.restraint == 0 && !g.law.inCustody(o) && o.distTo(p) < 5) near++;
        boolean open = openGround(p.x, p.y, p.z);
        // (running a moment ago counts: a suspect pulling up as the officer closes is still dived on)
        boolean running = p instanceof rpg.actor.Player pl ? pl.running || pl.sprinting || g.time - ranAt < 0.8 : p instanceof Npc q && (q.goal == rpg.ai.Brain.Goal.FLEE || q.duty != null && q.duty.run);
        boolean crouched = p.sneaking || p.crouched || p == g.player && city.cover.active();
        boolean armed = p.main() != null && p.inHand(g.time) && !p.sheathed;
        Staging st;
        if (!compliant && running && groundAhead(p.x, p.y, p.z, away, 2.0f)) st = new Staging(Takedown.DIVE, ang, p.x - (float) Math.sin(away) * 0.7f, p.z - (float) Math.cos(away) * 0.7f, away, away, side);
        else if (!npc && !compliant && near >= 2 && open) st = new Staging(Takedown.PILE, ang, p.x, p.z, away, away, side);
        else if (!compliant && armed) st = new Staging(Takedown.DISARM, ang, p.x, p.z, away, away, side);
        else if (crouched && groundAhead(p.x, p.y, p.z, away, 1.6f)) st = new Staging(Takedown.CROUCH, ang, p.x, p.z, away, away, side);
        else if (bench < 99 && !(compliant && wall < 99) && pin(p, bx, bz, bench - 0.5f)) st = new Staging(Takedown.BENT_OVER, ang, pinX, pinZ, heading(bx, bz), away, side);
        else if (wall < 99 && pin(p, wx, wz, wall - Math.max(0.54f, p.radius + 0.2f))) st = new Staging(Takedown.WALL, ang, pinX, pinZ, heading(wx, wz), away, side);
        else if (open && compliant) st = new Staging(Takedown.KNEEL, ang, p.x, p.z, away, away, side);
        else if (open && !compliant && groundAhead(p.x, p.y, p.z, away, 1.6f)) st = new Staging(Takedown.TACKLE, ang, p.x, p.z, away, away, side);
        else if (!npc && near >= 1) st = new Staging(Takedown.TEAM, ang, p.x, p.z, away, away, side);
        // turned round needs room behind them for the officer once they face away; without it, or giving up quietly
        // where there is no room to kneel, the calm default
        else if (!compliant && solidAt(p.x, p.y, p.z, (float) Math.sin(away), (float) Math.cos(away), 1.0f, 0.7f) >= 99) st = new Staging(Takedown.TURN, ang, p.x, p.z, away, away, side);
        else st = new Staging(Takedown.CALM, ang, p.x, p.z, p.yaw, away, side);
        st.twist0 = wrap(p.yaw - st.fallYaw);
        return st;
    }
    /** A surface, not a post: solid too a sixteenth of a turn either side (a tree trunk or a lamp post is no wall to pin to). */
    private boolean broad(Actor p, int k, float h, float d) {
        for (int j : new int[]{k - 1, k + 1}) {
            float ux = (float) Math.cos(j * Math.PI / 8), uz = (float) Math.sin(j * Math.PI / 8);
            if (solidAt(p.x, p.y, p.z, ux, uz, h, d / (float) Math.cos(Math.PI / 8) + 0.35f) >= 99) return false;
        }
        return true;
    }
    private float pinX, pinZ;
    /** When the player was last seen running (a dive is still on for a moment after they stop). */
    private double ranAt = -9;
    private boolean pin(Actor p, float ux, float uz, float d) {
        float x = p.x + ux * Math.max(0, d), z = p.z + uz * Math.max(0, d);
        if (!g.vox.navigation.validPoint(x, p.y, z, door -> false)) return false;
        // Never pull the mover through a door or into the solid edge of a wall.
        for (float y : new float[]{p.y + 0.4f, p.y + 1.4f})
            if (!g.vox.clear(p.x, y, p.z, x + ux * p.radius, y, z + uz * p.radius)) return false;
        pinX = x; pinZ = z; return true;
    }

    /** The line the officer barks as the hold is made. */
    static String bark(Staging st, boolean compliant) {
        return switch (st.kind) {
            case DIVE -> "Get down!";
            case PILE -> "Get them down! Grab an arm!";
            case DISARM -> "Drop it! Drop it!";
            case CROUCH -> "Stay down! Face down!";
            case BENT_OVER -> "Bend over! Hands behind your back!";
            case WALL -> compliant ? "Face the wall. Hands on it." : "Against the wall!";
            case KNEEL -> "On your knees. Fingers laced behind your head.";
            case TACKLE -> st.angle == Angle.FRONT ? "Down! Get down!" : "On the ground! Now!";
            case TEAM -> "Grab the other arm!";
            case TURN -> st.angle == Angle.BACK ? "Hands behind your back!" : "Turn around! Hands behind your back!";
            case CALM -> "Easy. Hands behind your back for me.";
        };
    }

    /**
     * Holds a staging one frame: the held one put where the hold puts them and turned or laid as it goes, the officer
     * (and a second and third) placed and posed to it. t: seconds since the hold began.
     */
    void stage(Actor p, Npc n, Npc n2, Npc n3, Staging st, double t, float dt) {
        float fy = st.fallYaw, fx = (float) -Math.sin(fy), fz = (float) -Math.cos(fy), rx = (float) Math.cos(fy), rz = (float) -Math.sin(fy);
        int side = st.side;
        p.restrainSide = side; n.restrainSide = side;
        if (st.kind.lying()) {
            // the fall: after a crouch's push to the knees; the dive's is quick and slides on
            float start = st.kind == Takedown.CROUCH ? 0.35f : 0, dur = st.kind == Takedown.DIVE ? 0.28f : st.kind == Takedown.CROUCH ? 0.45f : 0.38f;
            // (Sydney) the fall itself is physical: the officer's drive goes into the upper back along the fall line and the
            // body goes down as a body does - knees buckling, arms out, a roll or a bounce as it lands - and once it is down
            // the hold takes over from just the way it landed (the head's way, face down, on its back or a side)
            if (!st.physical && t >= start) {
                st.physical = true; st.fellAt = g.time;
                float imp = st.kind == Takedown.DIVE ? 235 : st.kind == Takedown.PILE ? 205 : st.kind == Takedown.CROUCH ? 120 : 175;
                // from behind the shove is at the shoulder blades, from the front low at the hips (the legs taken), a side at the ribs
                float hy = st.angle == Angle.FRONT ? 0.95f : st.angle == Angle.BACK ? 1.35f : 1.15f;
                g.reactions.knockDown(p, fx, fz, imp, p.x - fx * 0.12f, p.y + hy, p.z - fz * 0.12f);
                // the hit felt through the camera when it is the player taken down (a dive hardest, a crouch's push least)
                if (p == g.player && g.fx != null) g.fx.shake = Math.max(g.fx.shake, imp / 235f * 0.55f);
            }
            if (st.physical && !st.landed) {
                var rd = p.ragdoll != 0 ? g.lastBodies.ragdoll(p.ragdoll) : null;
                if (rd != null) {
                    boolean down = rd.state == astratto.bridge.AstrattoNative.SYDNEY_DOWN || rd.state == astratto.bridge.AstrattoNative.SYDNEY_GETUP
                            || g.time - st.fellAt > 1.15 || g.time - st.fellAt > 0.55 && rd.p[astratto.bridge.AstrattoNative.RD_PELVIS * 3 + 1] - p.y < 0.35f;
                    if (down) land(p, st, rd);
                } else if (g.time - st.fellAt > 0.25) st.landed = true;   // never given a body (not drawn): the figure's own fall
            }
            boolean sydney = st.physical && !st.landed && p.ragdoll != 0;
            float k = sydney ? 0 : st.proneFromSydney ? 1 : smooth((float) (t - start) / dur);
            if (st.proneFromSydney) fy = st.fallYaw;
            fx = (float) -Math.sin(fy); fz = (float) -Math.cos(fy); rx = (float) Math.cos(fy); rz = (float) -Math.sin(fy);
            p.restraintStyle = st.kind == Takedown.CROUCH && t < start + 0.1f ? Actor.R_KNEEL : Actor.R_PRONE;
            if (!sydney) {
                p.proneYaw = fy;
                if (k <= 0) p.proneTwist = st.twist0;
                p.proneTilt = Math.max(p.proneTilt, k);
                // once down, rolled onto the front (from the back or a side) by the officer's hands: a deliberate turn,
                // quick through the middle and settling at the end
                if (k >= 1 && Math.abs(p.proneTwist) > 0.01f) {
                    float a = Math.abs(p.proneTwist), step = Math.min(a, dt * Math.min(4.2f, 0.8f + a * 3.5f));
                    p.proneTwist -= Math.signum(p.proneTwist) * step; if (Math.abs(p.proneTwist) < 0.02f) p.proneTwist = 0;
                }
            }
            if (!sydney) p.yaw = fy + p.proneTwist;
            if (st.kind == Takedown.DIVE && !st.physical) g.nudge(p, p.x + (st.x - p.x) * Math.min(1, dt * 9), p.z + (st.z - p.z) * Math.min(1, dt * 9));
            // the officer at the hips on their own side, kneeling across the back; on a dive they land on it first
            // (while Sydney has the body the officers keep a hand's breadth off it - stepping into a falling body spins it)
            float off = sydney ? 0.85f : 0.5f, follow = sydney ? 3 : 9;
            float ox = p.x + fx * 0.2f + rx * side * off, oz = p.z + fz * 0.2f + rz * side * off;
            place(n, ox, oz, heading(-rx * side, -rz * side), dt, st.kind == Takedown.DIVE && !sydney ? 14 : follow);
            n.restraintStyle = k >= 0.6f || sydney && g.time - st.fellAt > 0.35 ? Actor.R_PRONE : Actor.R_TURN;
            if (st.kind == Takedown.DIVE) {
                float d = (float) Math.max(0, Math.min(1, t / 0.55)); n.proneTwist = 0;
                n.proneYaw = fy + wrap(n.yaw - fy) * smooth((d - .3f) / .7f);   // flies in along the fall, comes up facing his own way
                n.proneTilt = 0.62f * (float) Math.sin(Math.PI * d);
            }
            n.restrainX = p.x + fx * 0.4f; n.restrainY = p.y + 0.32f; n.restrainZ = p.z + fz * 0.4f;
            // on a pile, a second on the legs from the other side, a third at the head
            if (n2 != null && !sydney) {
                boolean atn2 = place(n2, p.x - fx * 0.35f - rx * side * off, p.z - fz * 0.35f - rz * side * off, heading(rx * side, rz * side), dt, follow);
                n2.restraint = atn2 ? Actor.HOLDING : 0; n2.restraintStyle = Actor.R_PRONE; n2.restraintBlend = Math.min(1, n2.restraintBlend + dt * 5);
                n2.restrainX = p.x - fx * 0.3f; n2.restrainY = p.y + 0.25f; n2.restrainZ = p.z - fz * 0.3f;
            }
            if (n3 != null && !sydney) {
                float hs = sydney ? -1.3f : 0.3f;   // (falling: off to the far side, clear of where the head comes down)
                boolean atn3 = place(n3, p.x + fx * (sydney ? 0.9f : 1.35f) + rx * side * hs, p.z + fz * (sydney ? 0.9f : 1.35f) + rz * side * hs, heading(-fx, -fz), dt, follow);
                n3.restraint = atn3 ? Actor.HOLDING : 0; n3.restraintStyle = Actor.R_PRONE; n3.restraintBlend = Math.min(1, n3.restraintBlend + dt * 5);
                n3.restrainX = p.x + fx * 0.95f; n3.restrainY = p.y + 0.3f; n3.restrainZ = p.z + fz * 0.95f;
            }
            return;
        }
        // standing holds: put where the hold puts them, turned to face the way it ends
        p.proneTilt = 0;
        float turnRate = st.kind == Takedown.DISARM ? 7 : st.kind == Takedown.KNEEL ? 3.5f : 6;
        // the turn goes the way the officer's hands take it: round past the officer's side, not the short way through them
        float dy = wrap(st.yaw - p.yaw);
        if (Math.abs(dy) > 2.6f) dy = Math.abs(dy) * side;
        p.yaw = wrap(p.yaw + dy * Math.min(1, dt * turnRate));
        if (st.kind == Takedown.WALL || st.kind == Takedown.BENT_OVER) g.nudge(p, p.x + (st.x - p.x) * Math.min(1, dt * 8), p.z + (st.z - p.z) * Math.min(1, dt * 8));
        p.restraintStyle = switch (st.kind) {
            case WALL -> Actor.R_WALL; case BENT_OVER -> Actor.R_BENT; case TEAM -> Actor.R_TEAM; case DISARM -> Actor.R_ARMLOCK;
            case KNEEL -> t > 0.45 ? Actor.R_KNEEL : Actor.R_TURN;
            default -> Actor.R_TURN;
        };
        float pfx = (float) -Math.sin(p.yaw), pfz = (float) -Math.cos(p.yaw), prx = (float) Math.cos(p.yaw), prz = (float) -Math.sin(p.yaw);
        if (st.kind == Takedown.WALL) {
            // Leave room for the palm and the sampling interval of solidAt.
            float depth = .65f;
            for (float hand : new float[]{-.42f, -.28f, .28f, .42f}) {   // as wide as the hands go: there's always a bloody pillar
                float hit = solidAt(p.x + hand * prx, p.y, p.z + hand * prz, pfx, pfz, 1.4f, .85f);
                depth = Math.min(depth, hit - .14f);
            }
            p.wallBraceDepth = depth;
        }
        float wob = p.struggle * 0.12f * (float) Math.sin(g.time * 9);
        // behind, on the shoulder of the side they came in from (the arm they took); bent over, a little more over the back
        // (calm: at their side, half a step back - wherever the officer came from, nobody is turned or pushed)
        float back = st.kind == Takedown.BENT_OVER ? 0.62f : st.kind == Takedown.KNEEL ? 0.6f : st.kind == Takedown.CALM ? 0.2f : 0.5f;
        float lat = (st.kind == Takedown.DISARM ? 0.28f : st.kind == Takedown.CALM ? 0.48f : 0.16f) * side + wob;
        place(n, p.x - pfx * back + prx * lat, p.z - pfz * back + prz * lat, p.yaw, dt, 10);
        n.restraintStyle = st.kind == Takedown.BENT_OVER ? Actor.R_BENT : Actor.R_TURN;
        // where the hands go: on the body's surface, never through it - the near arm at the back of the shoulder and the
        // elbow (turned, against a wall, kneeling), the wrist wrenched up into the small of the back (the arm lock), the arm
        // at their side (calm), or pressing down between the shoulder blades (bent over a counter)
        float sh, fwd, lat2;
        switch (st.kind) {
            case BENT_OVER -> { sh = 1.0f; fwd = 0.3f; lat2 = 0.06f; }
            case DISARM -> { sh = p.height * 0.56f; fwd = -0.17f; lat2 = 0.03f; }
            case CALM -> { sh = p.height * 0.6f; fwd = -0.04f; lat2 = 0.25f; }
            case KNEEL -> { sh = t > 0.45 ? 0.95f : p.height * 0.66f; fwd = -0.14f; lat2 = 0.17f; }
            default -> { sh = p.height * 0.66f; fwd = -0.15f; lat2 = 0.18f; }
        }
        n.restrainX = p.x + pfx * fwd + prx * lat2 * side; n.restrainY = p.y + sh; n.restrainZ = p.z + pfz * fwd + prz * lat2 * side;
        if (n2 != null && st.kind == Takedown.TEAM) {
            boolean atn2 = place(n2, p.x - pfx * 0.45f - prx * 0.42f * side, p.z - pfz * 0.45f - prz * 0.42f * side, p.yaw, dt, 10);
            n2.restraint = atn2 ? Actor.HOLDING : 0; n2.restraintStyle = Actor.R_TURN; n2.restraintBlend = Math.min(1, n2.restraintBlend + dt * 5); n2.struggle = p.struggle;
            n2.restrainX = p.x - pfx * 0.12f - prx * 0.22f * side; n2.restrainY = p.y + p.height * 0.64f; n2.restrainZ = p.z - pfz * 0.12f - prz * 0.22f * side;
        }
        // stripped of what they hold: the weapon wrenched out at the turn and dropped at their feet
        if (st.kind == Takedown.DISARM && t > 0.3 && p.main() != null) disarm(p, n);
    }
    /**
     * Sydney has them on the ground: the figure takes the body back lying just as it landed - stretched along the line from
     * the hips to the head, rolled as the shoulders lie (face down, face up or on a side) - and the hold goes on from there.
     */
    private void land(Actor p, Staging st, astratto.bridge.Snapshots.Ragdoll rd) {
        float[] q = rd.p;
        int P = astratto.bridge.AstrattoNative.RD_PELVIS * 3, H = astratto.bridge.AstrattoNative.RD_HEAD * 3;
        int L = astratto.bridge.AstrattoNative.RD_L_SHOULDER * 3, R = astratto.bridge.AstrattoNative.RD_R_SHOULDER * 3;
        float hx = q[H] - q[P], hz = q[H + 2] - q[P + 2];
        float yaw = Math.hypot(hx, hz) > 0.15f ? heading(hx, hz) : st.fallYaw;
        float ax = q[R] - q[L], ay = q[R + 1] - q[L + 1], az = q[R + 2] - q[L + 2], al = Math.max(1e-3f, (float) Math.sqrt(ax * ax + ay * ay + az * az));
        ax /= al; ay /= al; az /= al;
        // the lying figure's right shoulder points along cos(twist)*right - sin(twist)*up (Gfx: yaw, tilt, then the roll)
        float twist = (float) Math.atan2(-ay, ax * Math.cos(yaw) - az * Math.sin(yaw));
        float px = q[P], pz = q[P + 2];
        g.reactions.cancel(p);
        if (g.vox.navigation.validPoint(px, p.y, pz, d -> true)) g.nudge(p, px, pz);
        st.landed = true; st.proneFromSydney = true; st.fallYaw = yaw;
        p.proneYaw = yaw; p.proneTwist = twist; p.proneTilt = 1; p.restraintStyle = Actor.R_PRONE;
        p.yaw = wrap(yaw + twist);
        landings++;
    }
    /** How many takedown falls Sydney has landed (the checks). */
    public int landings;

    /** Moves an officer toward their place in a hold (a quick step, not a jump) and turns them to it. */
    private final Map<Long, double[]> afoot = new HashMap<>();
    /** The gun comes off him where you can see it: out of his hand, or off his hip if somebody's near enough to reach. It used to just stop existing. */
    void takeGun(Npc s, Npc by) {
        rpg.item.ItemStack in = s.eq.get(rpg.item.ItemDef.Slot.MAIN);
        if (by == null || !s.loaded || !by.loaded || in == null || in.def.natural || !dark.item.CityItems.firearm(in.def) || s.sheathed && by.distTo(s) > 1.8f) return;
        s.eq.set(rpg.item.ItemDef.Slot.MAIN, null); s.cs.aim = 0; s.gunDrop = 0;
        g.objects.dropFrom(s, in, 1f); s.sheathed = true; s.sheatheAt = g.time;
        if (g.sfx != null) g.sfx.play("gun.drop", s.x, s.y + 0.2f, s.z, 0.6f, 1f, 14);
        city.policeArms.weaponDown(s, false);
        g.state.commit("ArrestDisarmed", by.id, s.id, jurisdiction, 0, in.def.name);
    }
    private boolean place(Npc o, float x, float z, float yaw, float dt, float rate) {
        float k = Math.min(1, dt * rate);
        // Todd: he's got legs. More than a step away he uses them; if he's not there in a second and a half the hold takes him
        double off = Math.hypot(o.x - x, o.z - z);
        if (rate < 14 && off > .6 && off < 2.5 && o.duty != null && o.duty.target != 0 && o.duty.target != g.player.id) {
            double[] a = afoot.computeIfAbsent(o.id, q -> new double[]{g.time, g.time}); if (g.time - a[1] > .3) a[0] = g.time; a[1] = g.time;
            if (g.time - a[0] < 1.5) { o.duty.x = x; o.duty.z = z; o.duty.within = .35f; o.duty.run = false; o.duty.arrivedAt = -1; o.duty.until = Math.max(o.duty.until, g.time + 30); return false; }
            k = Math.min(k, (float) (1.6 * dt / off));
        }
        // further off (a helper called over from a few metres away) they come in on their own feet, at a run, and the
        // hold takes them over once they are there: nobody is slid across the street into place
        if (Math.hypot(o.x - x, o.z - z) >= 2.5f) {
            if (o.duty != null) { o.duty.x = x; o.duty.z = z; o.duty.arrivedAt = -1; o.duty.until = Math.max(o.duty.until, g.time + 30); }
            return false;
        }
        g.nudge(o, o.x + (x - o.x) * k, o.z + (z - o.z) * k);
        o.yaw = o.wantYaw = wrap(o.yaw + wrap(yaw - o.yaw) * Math.min(1, dt * 10));
        if (o.duty != null) { o.duty.x = o.x; o.duty.z = o.z; o.duty.arrivedAt = g.time; o.duty.until = Math.max(o.duty.until, g.time + 30); }
        return true;
    }
    private void disarm(Actor p, Npc n) {
        rpg.item.ItemStack hand = p.eq.get(rpg.item.ItemDef.Slot.MAIN);
        if (hand == null) return;
        if (p == g.player) city.firearms.interruptReload(g.player);
        p.eq.set(rpg.item.ItemDef.Slot.MAIN, null);
        float fx = (float) -Math.sin(p.yaw), fz = (float) -Math.cos(p.yaw);
        g.objects.dropFrom(p, hand, 1.4f);
        p.sheathed = true; p.sheatheAt = g.time;
        if (g.sfx != null) g.sfx.play("bullet.metal", p.x, p.y + 0.2f, p.z, 0.5f, 0.8f, 12);
        if(dark.item.CityItems.firearm(hand.def)) city.policeArms.weaponDown(p,false);
        g.ai.say(n, Orders.DISARMED.pick(n,g.time));
        g.state.commit("ArrestDisarmed", n.id, p.id, jurisdiction, 0, hand.def.name);
    }
    /** Here if there's a metre clear all round, or the nearest bit of floor that has. */
    private float[] kneelSpot(Npc s) {
        if (roomy(s, s.x, s.z)) return new float[]{s.x, s.z};
        for (float r = .8f; r < 4; r += .4f) for (int k = 0; k < 12; k++) {
            float x = s.x + r * (float) Math.sin(k * Math.PI / 6), z = s.z + r * (float) Math.cos(k * Math.PI / 6);
            if (g.vox.navigation.validPoint(x, s.y, z, d -> false) && roomy(s, x, z) && g.vox.clear(s.x, s.y + .5f, s.z, x, s.y + .5f, z)) return new float[]{x, z};
        }
        return new float[]{s.x, s.z};
    }
    private static final float[] HOLD = new float[0];
    /** Whose turn it is in which doorway. */
    private final Map<rpg.objects.Door, Escort> turns = new HashMap<>();
    /**
     * Todd: a doorway fits one pair. Two pairs and a man on the door is a knot, and Keisha got walked out and straight back in.
     * Up to it, through the middle, well clear, then the next lot. Where to walk, HOLD to wait, null when it's the ordinary walk.
     */
    private float[] through(Escort e, Npc s, Npc o) {
        if (e.exit == null) { e.exit = city.raids.wayOut(s); if (e.exit == null) { e.gone = true; return null; } }
        Escort cur = turns.get(e.exit); float d = s.distTo(e.exit.x, e.exit.z);
        if (cur != null && cur != e && (escorts.get(cur.suspect) != cur || !cur.stage.equals("WALKING") || cur.gone)) { turns.remove(e.exit); cur = null; }
        if (cur == null && d < 4.5f) { turns.put(e.exit, cur = e); e.turnAt = g.time; }
        float[] a = city.raids.doorway(e.exit, new float[]{-1.4f, 1.6f, 3.8f}[Math.min(2, e.exitStep)]);
        if (cur != e) return d < 4.5f ? HOLD : city.raids.doorway(e.exit, -1.4f);
        if (s.distTo(a[0], a[1]) < 1) e.exitStep++;
        // well clear, both of them. Or it's gone wrong and somebody else can have a go
        if (e.exitStep > 2 && o.distTo(e.exit.x, e.exit.z) > 2 || g.time - e.turnAt > 20) { e.gone = true; turns.remove(e.exit); System.out.printf("    (escort) %s clear of the door after %.1f s, step %d%n", s.name, g.time - e.turnAt, e.exitStep); return null; }
        return a;
    }
    /** On his way to somebody: which side of them, how near he's got, and when he last got any nearer. */
    private static final class Way { float[] spot; float nearest = 99, ax, az; double nearAt, toldAt, usedAt; }
    private final Map<Long, Way> ways = new HashMap<>();
    /** Near enough to get hold of them, and nothing in between. */
    boolean there(Npc o, Npc s) { return o.distTo(s) < 1.75f && g.vox.clear(o.x, o.y + .5f, o.z, s.x, s.y + .5f, s.z); }
    /**
     * Todd: cuffs, pockets or a bandage, he's got to get to them first, and it went wrong the same way all three times. Where they
     * are now, on a side he can stand on. Four seconds no nearer and he tries another. True when he's there.
     */
    boolean getTo(Npc o, Npc s, Duty d) {
        long k = o.id * 100003 + s.id; Way w = ways.get(k);
        if (w == null || g.time - w.usedAt > 1) { ways.put(k, w = new Way()); w.nearAt = g.time; }
        w.usedAt = g.time; float l = o.distTo(s);
        if (there(o, s)) return true;
        if (l < w.nearest - .1f) { w.nearest = l; w.nearAt = g.time; }
        boolean stuck = w.spot != null && g.time - w.nearAt > 4, moved = w.spot != null && Math.hypot(w.ax - s.x, w.az - s.z) > .5;
        if (w.spot == null || stuck || moved) { w.spot = beside(s, o, stuck ? w.spot : null); w.ax = s.x; w.az = s.z; w.nearAt = g.time; w.nearest = l; }
        if (g.time - w.toldAt > 1) { w.toldAt = g.time; System.out.printf("    (reach) %s to %s, %.2f m, making for %.1f,%.1f from %.1f,%.1f%s%n", o.name, s.name, l, w.spot[0], w.spot[1], o.x, o.z, stuck ? ", stuck, other side" : moved ? ", they moved" : ""); }
        // legs say that's near enough and it isn't: the last step or two
        if (g.time - w.nearAt > .6 && l < 2.6f && g.vox.clear(o.x, o.y + .5f, o.z, s.x, s.y + .5f, s.z)) {
            float hx = w.spot[0] - o.x, hz = w.spot[1] - o.z, hl = (float) Math.hypot(hx, hz), step = Math.min(hl, 1.3f * (float) g.lastDt);
            if (hl > .03f && g.vox.navigation.validPoint(o.x + hx / hl * step, o.y, o.z + hz / hl * step, q -> false)) g.nudge(o, o.x + hx / hl * step, o.z + hz / hl * step);
        }
        d.within = .15f; if (Math.hypot(d.x - w.spot[0], d.z - w.spot[1]) > .1) { d.x = w.spot[0]; d.z = w.spot[1]; d.arrivedAt = -1; o.nextThink = 0; }
        return false;
    }
    /** One of ours is bleeding next to him. The one in cuffs isn't going anywhere. */
    boolean letKneel(Npc by) {
        for (Escort e : escorts.values()) if (e.officer == by.id && (e.stage.equals("CUFFING") || e.stage.equals("WALKING")) && g.actor(e.suspect) instanceof Npc s && s.restraint == Actor.CUFFED) {
            e.stage = "HELD"; e.since = g.time; e.fetcher = 0; e.exit = null; e.exitStep = 0; s.restraintStyle = Actor.R_KNEEL; s.struggle = 0;
            by.restraint = 0; by.restraintStyle = 0; by.struggle = 0; by.duty = null; by.nextThink = 0; g.ai.say(by, "On your knees! Don't you move!"); return true;
        }
        return false;
    }
    /** Somebody he could put on their knees this second. */
    boolean canLetKneel(Npc by) { for (Escort e : escorts.values()) if (e.officer == by.id && (e.stage.equals("CUFFING") || e.stage.equals("WALKING")) && g.actor(e.suspect) instanceof Npc s && s.restraint == Actor.CUFFED) return true; return false; }
    /** Arm's length from them, on a side with floor and nothing in between. Shortest walk first, and not the one that's just failed. */
    float[] beside(Npc s, Npc o, float[] not) {
        float[] best = null; double bd = 1e9; StringBuilder no = new StringBuilder();
        for (int k = 0; k < 16; k++) {
            float x = s.x + 1.05f * (float) Math.sin(k * Math.PI / 8), z = s.z + 1.05f * (float) Math.cos(k * Math.PI / 8);
            if (not != null && Math.hypot(x - not[0], z - not[1]) < .7 || !g.vox.navigation.validPoint(x, s.y, z, d -> false) || !g.vox.clear(x, s.y + .5f, z, s.x, s.y + .5f, s.z)) { no.append(String.format("%.1f,%.1f %s; ", x, z, g.vox.navigation.validPoint(x, s.y, z, d -> false) ? "something between" : "no floor")); continue; }
            int[] way = g.vox.navigation.route(o.x, o.y, o.z, x, s.y, z, d -> true, false, o.id, o.routeBook, g.time, true); if (way == null) { no.append(String.format("%.1f,%.1f no way; ", x, z)); continue; }
            double m = 0; float px = o.x, pz = o.z; for (int leg : way) { float[] p = rpg.ai.Waypoints.point(leg); m += Math.hypot(p[0] - px, p[1] - pz); px = p[0]; pz = p[1]; }
            m += Math.hypot(x - px, z - pz); if (m < bd) { bd = m; best = new float[]{x, z}; }
        }
        float l = Math.max(.1f, o.distTo(s));
        if (best == null || bd > l * 1.5 + 3) System.out.printf("    (beside) %s to %s: %.1f m off, %.1f m on foot, not: %s%n", o.name, s.name, l, best == null ? -1 : bd, no);
        return best != null ? best : new float[]{s.x + (o.x - s.x) / l * 1.05f, s.z + (o.z - s.z) / l * 1.05f};
    }
    /** Knelt on top of somebody who's been shot: this one gets them off. */
    boolean shift(Npc s, Npc by) {
        Escort e = escorts.get(s.id); if (e == null || !e.stage.equals("HELD")) return e != null && e.stage.equals("SHIFT");
        Escort n = new Escort(s.id, by.id, e.cell, g.time); n.staging = e.staging; n.stage = "SHIFT"; n.since = g.time; escorts.put(s.id, n);
        by.duty = new Duty(Duty.Kind.ESCORT, 0, by.x, by.z, Float.NaN, true, g.time + 600, "getting " + s.name + " off him"); by.duty.target = s.id; by.nextThink = 0; return true;
    }
    /** He's just been through their pockets, he might as well walk them out. */
    void collect(Npc s, Npc by) {
        Escort e = escorts.get(s.id); if (e == null || !e.stage.equals("HELD")) return;
        e.fetcher = by.id; by.duty = new Duty(Duty.Kind.EVENT, 0, by.x, by.z, Float.NaN, false, g.time + 40, "collecting a prisoner"); by.duty.target = s.id; by.duty.within = .8f; by.nextThink = 0;
    }
    /** For checks: who's got whom, and how far they've got. */
    public String walking() {
        StringBuilder b = new StringBuilder();
        for (Escort e : escorts.values()) if (!e.stage.equals("HELD") && g.actor(e.suspect) instanceof Npc s && g.actor(e.officer) instanceof Npc o)
            b.append(String.format("%s by %s %s at %.1f,%.1f, %.1f m apart, no ground made for %.1f s; ", s.name, o.name, e.stage, s.x, s.z, s.distTo(o), g.time - e.progressAt));
        return b.toString();
    }
    /** Nobody knelt, lying or dead within a metre. */
    private boolean roomy(Npc s, float x, float z) {
        for (Npc m : g.npcs) if (m != s && m.loaded && Math.abs(m.y - s.y) < 1.5f && (m.restraint == Actor.CUFFED || m.reacting || !m.alive) && m.distTo(x, z) < 1.3f) return false;
        for (var d : g.objects.doors()) if (!d.removed && Math.hypot(d.x - x, d.z - z) < 2.2 && Math.abs(d.y - s.y) < 1.5) return false;
        return true;
    }
    /** After a hold on the ground ends: getting up (the lying eases off, the body facing where it lay). */
    private void standUp(Actor a) {
        // still falling (Sydney has the body): it is let go of where it is, and the figure gets up from there
        if (a.ragdoll != 0 && a.reacting) { g.reactions.cancel(a); a.proneTilt = 0; a.riseAt = g.time; return; }
        if (a.proneTilt <= 0.01f) return;
        a.yaw = wrap(a.proneYaw + a.proneTwist);
        a.riseAt = g.time + 0.35;
    }

    // ================================================================== everyone else
    /**
     * (rpg.law.Law.arrest) A resident booked: where they go. With an officer to walk them, the cuffs and the walk; without,
     * straight into a cell. Returns false only where the city has no station.
     */
    public boolean transport(Npc s, Npc by) {
        var station = DevCity.placeOrNull("police");
        if (station == null) return false;
        int cell = cellFor(false, 1);
        cellOf.put(s.id, cell);
        escorts.remove(s.id);
        if (by == null || !by.alive || by == s || !seen(s, by)) { placeInCell(s, cell); placedDirect++; return true; }
        Escort e = new Escort(s.id, by.id, cell, g.time);
        escorts.put(s.id, e);
        // the cuffs, where they stand, the way the place allows: against a wall or a counter, on their knees, turned round,
        // or the calm default; the officer is put to it frame by frame (stage), from the side they came at
        if (by.distTo(s) > 2.2f) {
            float ax = by.x - s.x, az = by.z - s.z, al = Math.max(0.1f, (float) Math.hypot(ax, az));
            float bx = s.x + ax / al * 1.2f, bz = s.z + az / al * 1.2f;
            // a long way off and nobody looking. If somebody is, he runs it like anyone else
            if (by.distTo(s) > 14 && !g.ai.brain().inView(by, bx, s.y, bz) && g.vox.clear(s.x, s.eyeY(), s.z, bx, s.eyeY(), bz)) g.teleport(by, bx, s.y, bz);
        }
        var k = city.apprehension.cases.get(s.id);
        e.resisting = k != null && (k.step == Apprehension.Step.FLEE || k.step == Apprehension.Step.FIGHT) || s.goal == rpg.ai.Brain.Goal.FLEE || s.fightTarget == by.id;
        e.staging = choose(s, by, !e.resisting, true);
        takedowns.merge(e.staging.kind, 1, Integer::sum);
        g.ai.say(by, e.resisting && e.staging.kind != Takedown.DISARM ? Orders.RESIST.pick(by,g.time) : bark(e.staging, !e.resisting));
        by.duty = new Duty(Duty.Kind.ESCORT, 0, by.x, by.z, s.yaw, false, g.time + 600, "taking " + s.name + " in");
        by.duty.target = s.id; by.duty.arrivedAt = g.time; by.nextThink = 0;
        s.duty = new Duty(Duty.Kind.ESCORT, 0, s.x, s.z, s.yaw, false, g.time + 600, "being taken in");
        s.duty.arrivedAt = g.time; s.nextThink = 0;
        s.restraint = Actor.HELD; by.restraint = Actor.HOLDING;
        putAway(by); s.sheathed = true; s.sheatheAt = g.time;
        g.state.commit("EscortBegun", by.id, s.id, DevCity.CITY, 0, "to cell " + cell);
        note(s.name + ": cuffed by " + by.name + ", to cell " + cell);
        return true;
    }
    /** Whether the walk is worth simulating: someone could see it (the player near, the bodies loaded). */
    private boolean seen(Npc s, Npc by) {
        return s.loaded && by.loaded && (s.distTo(g.player) < 90 || by.distTo(g.player) < 90);
    }
    /** The cell to use: an empty one (the preferred first), the least crowded if none is. */
    public int cellFor(boolean prison, int preferred) {
        int cells = prison ? 4 : 3, best = preferred, bestCount = Integer.MAX_VALUE;
        for (int k = 0; k < cells; k++) {
            int i = 1 + (preferred - 1 + k) % cells;
            int count = occupants(prison ? "prison" : "police", i);
            if (count < bestCount) { best = i; bestCount = count; }
        }
        return best;
    }
    /** How many are held in a cell (residents and the player). */
    public int occupants(String place, int cell) {
        int n = 0;
        if (place.equals("police")) for (var en : cellOf.entrySet()) if (en.getValue() == cell && g.actor(en.getKey()) instanceof Npc r && r.alive && g.law.inCustody(r)) n++;
        if (city.law.state == CityLaw.State.INCARCERATED && city.law.cell == cell && city.law.facility.equals(place.equals("police") ? "jail" : "prison")) n++;
        return n;
    }
    public boolean npcHeld(String place, int cell) {
        if (!place.equals("police")) return false;
        for (var en : cellOf.entrySet()) if (en.getValue() == cell && g.actor(en.getKey()) instanceof Npc r && r.alive && g.law.inCustody(r)) return true;
        return false;
    }

    /** Waiting on their knees, cuffed, till somebody's free to walk them in. */
    private void sat(Escort e, Npc s) {
        s.restraint = Actor.CUFFED; s.restraintStyle = Actor.R_KNEEL;
        // nobody kneels like a statue. A shift of the weight now and then, not all of them at once
        double fid = (g.time + s.id * 2.7) % (5 + s.id % 4); s.struggle = fid < .9 ? .3f * (float) Math.sin(fid / .9 * Math.PI) : 0;
        if (s.duty == null || s.duty.kind != Duty.Kind.ESCORT) s.duty = new Duty(Duty.Kind.ESCORT, 0, s.x, s.z, s.yaw, false, g.time + 600, "being taken in");
        // two of them put down on the same floorboard: she shuffles over while she's still getting settled
        if (g.time - e.since < 1.5 && !s.reacting) for (Npc m : g.npcs) if (m != s && m.alive && m.loaded && m.restraint != 0 && Math.abs(m.y - s.y) < 1 && m.distTo(s) < .85f) {
            float gap = Math.max(.05f, m.distTo(s)), nx = s.x + (s.x - m.x) / gap * (float) g.lastDt * .5f, nz = s.z + (s.z - m.z) / gap * (float) g.lastDt * .5f;
            if (g.vox.navigation.validPoint(nx, s.y, nz, d -> false)) { s.x = nx; s.z = nz; if (s.body != 0) g.game.commands().moverPlace(s.body, nx, s.y, nz, 0, 0, 0); }
            break;
        }
        s.duty.x = s.x; s.duty.z = s.z; s.duty.arrivedAt = g.time; s.duty.until = g.time + 600;
        if (city.raids.keeps(s.id)) return;
        Npc by = g.actor(e.fetcher) instanceof Npc f && f.alive && f.duty != null && f.duty.target == s.id && !city.recovery.isDowned(f) ? f : null;
        if (by == null) {
            for (Npc o : g.npcs) if ((city.apprehension.free(o) || city.raids.canFetch(o)) && o.distTo(s) < 60 && (by == null || o.distTo(s) < by.distTo(s))) by = o;
            if (by == null) { if (g.time - e.since > 600 || !s.loaded) { finish(e, false); placeInCell(s, e.cell); placedDirect++; escorts.remove(s.id); } return; }
            // they come over first: nobody gets walked off by a man on the other side of the yard
            float gap = Math.max(.1f, by.distTo(s));
            e.fetcher = by.id;
            by.duty = new Duty(Duty.Kind.EVENT, 0, s.x + (by.x - s.x) / gap * .9f, s.z + (by.z - s.z) / gap * .9f, Float.NaN, false, g.time + 40, "collecting a prisoner");
            by.duty.target = s.id; by.duty.within = .8f; by.nextThink = 0;
        }
        if (by.distTo(s) > 1.9f) return;
        // somebody's in the doorway: she can stay on her knees till they're through it
        rpg.objects.Door out = city.raids.wayOut(s);
        if (out != null) for (Escort x : escorts.values()) if (x != e && x.stage.equals("WALKING") && !x.gone && (x.exit == out || x.exit == null)) { by.duty.until = g.time + 20; by.wantYaw = (float) Math.atan2(-(s.x - by.x), -(s.z - by.z)); return; }
        Escort walk = new Escort(s.id, by.id, e.cell, g.time);
        walk.staging = e.staging; walk.stage = "WALKING"; walk.since = g.time;
        escorts.put(s.id, walk);
        by.duty = new Duty(Duty.Kind.ESCORT, 0, by.x, by.z, s.yaw, false, g.time + 600, "taking " + s.name + " in");
        by.duty.target = s.id; by.duty.arrivedAt = g.time; by.nextThink = 0; by.restraint = Actor.HOLDING; by.restraintStyle = Actor.R_TURN;
        putAway(by);
        s.riseAt = g.time; s.restraintStyle = Actor.R_TURN;
        System.out.printf("    (escort) %s fetched by %s at %.1f,%.1f%n", s.name, by.name, s.x, s.z);
        g.ai.say(by, "Up. On your feet.");
        keyAhead(by);
    }

    void updateEscorts(float dt) {
        for (var e : new ArrayList<>(escorts.values())) {
            Npc s = g.actor(e.suspect) instanceof Npc a ? a : null, o = g.actor(e.officer) instanceof Npc b ? b : null;
            if (s == null || !s.alive || !g.law.inCustody(s)) { finish(e, false); escorts.remove(e.suspect); continue; }
            if (e.stage.equals("HELD")) { sat(e, s); continue; }
            boolean officerOk = o != null && o.alive && o.duty != null && o.duty.kind == Duty.Kind.ESCORT && o.duty.target == s.id && o.cs.staggered <= 0;
            // a knock doesn't unhand a prisoner
            if (!officerOk && o != null && o.alive && o.cs.staggered > 0 && o.duty != null && o.duty.kind == Duty.Kind.ESCORT && o.duty.target == s.id) continue;
            // lost his officer, or going nowhere: on their knees for the next free one. They used to pop into a cell in front of everybody
            if ((!officerOk || g.time - e.began > 420 || g.time - e.progressAt > 40) && s.loaded && (s.distTo(g.player) < 90 || g.ai.brain().inView(s, s.x, s.y, s.z))) {
                String why = officerOk ? "going nowhere" : o == null || !o.alive ? "the officer's down" : o.name + " is on " + (o.duty == null ? "nothing" : o.duty.why) + (o.fightTarget != 0 ? ", fighting" : "");
                note(s.name + ": left on their knees, " + why + ", stage " + e.stage); System.out.println("    (escort) " + s.name + " left on their knees: " + why + ", stage " + e.stage);
                if (o != null && o.restraint == Actor.HOLDING) { o.restraint = 0; o.restraintStyle = 0; o.struggle = 0; }
                if (officerOk) { o.duty = null; o.nextThink = 0; }
                e.stage = "HELD"; e.since = g.time; e.fetcher = 0; continue;
            }
            if (!officerOk || !seen(s, o) || g.time - e.began > 420 || g.time - e.progressAt > 40) {
                // called away, out of sight or stuck: the prisoner is put in the cell
                String why = officerOk ? (g.time - e.began > 420 ? "took too long" : g.time - e.progressAt > 40 ? "stuck at " + Math.round(s.x) + "," + Math.round(s.z) + " (" + Math.round(Math.hypot(s.x - DevCity.place("police").point("cellGate" + e.cell)[0], s.z - DevCity.place("police").point("cellGate" + e.cell)[2])) + " m from the gate, goal " + s.goal + ", " + s.lastOutcome + "; " + doorNear(s) + ")" : "out of sight (loaded " + s.loaded + "/" + o.loaded + ", " + Math.round(s.distTo(g.player)) + " m)") : o == null || !o.alive ? "officer down" : o.cs.staggered > 0 ? "officer staggered" : o.duty == null ? "officer's duty cleared (goal " + o.goal + ", " + o.lastOutcome + ")" : "officer reassigned to " + o.duty.kind + " (" + o.duty.why + ")";
                if (o != null && o.duty != null && o.duty.kind == Duty.Kind.ESCORT) o.duty = null;
                placeInCell(s, e.cell); placedDirect++; finish(e, false); escorts.remove(e.suspect);
                note(s.name + ": placed in cell " + e.cell + " (" + why + ", stage " + e.stage + ")");
                continue;
            }
            double t = g.time - e.since;
            var station = DevCity.place("police");
            float[] cellP = station.point("cell" + e.cell), gate = station.point("cellGate" + e.cell);
            // outside the gate: a metre on from the gate, away from the cell
            float gx = gate[0] - cellP[0], gz = gate[2] - cellP[2], gl = Math.max(0.1f, (float) Math.hypot(gx, gz));
            float ox = gate[0] + gx / gl * 1.0f, oz = gate[2] + gz / gl * 1.0f;
            // somebody's calmed him down and wiped his duty with it. He's still in cuffs, he's still coming
            if (s.duty == null || s.duty.kind != Duty.Kind.ESCORT) s.duty = new Duty(Duty.Kind.ESCORT, 0, s.x, s.z, s.yaw, false, g.time + 600, "being taken in");
            s.duty.until = o.duty.until = g.time + 600;
            switch (e.stage) {
                case "CUFFING" -> {
                    if (e.staging == null) e.staging = choose(s, o, true, true);
                    // Todd: she walks over. She used to just turn up on top of him
                    if (!e.here) {
                        if (e.staging.kind == Takedown.DIVE || there(o, s) || g.time - e.began > 14) { e.here = true; e.since = g.time; t = 0; }
                        else {
                            float dx = o.x - s.x, dz = o.z - s.z, l = Math.max(.1f, (float) Math.hypot(dx, dz));
                            o.restraint = 0; o.duty.run = l > 4; getTo(o, s, o.duty);
                            s.restraint = Actor.HELD; s.duty.x = s.x; s.duty.z = s.z; s.duty.arrivedAt = g.time; e.progressAt = g.time;
                            continue;
                        }
                    }
                    float made = e.staging.grapple(), cuffAt = made + (e.resisting ? 1.4f : 0.5f), done = cuffAt + 1.0f;
                    s.restraint = t < cuffAt ? Actor.HELD : Actor.CUFFED; o.restraint = Actor.HOLDING;
                    // fighting it, shown: a struggle until they are worn down and the cuffs go on
                    float want = e.resisting && t > made * 0.5f && t < cuffAt ? 0.85f : 0;
                    s.struggle += (want - s.struggle) * Math.min(1, dt * 6); o.struggle = s.struggle;
                    if (t < done) stage(s, o, null, null, e.staging, t, dt);
                    // off the ground (or up off the knees) before the walk
                    boolean down = s.proneTilt > 0 || s.restraintStyle == Actor.R_KNEEL;
                    if (t < done || down) { o.duty.arrivedAt = g.time; s.duty.arrivedAt = g.time; }   // after that they've somewhere to walk to
                    if (t >= done && down) {
                        if (s.proneTilt > 0) { if (s.restraintStyle == Actor.R_PRONE) { standUp(s); s.restraintStyle = Actor.R_TURN; } s.proneTilt = Math.max(0, s.proneTilt - dt * 2.4f); s.proneTwist = 0; }
                        else { s.riseAt = g.time; s.restraintStyle = Actor.R_TURN; }
                        o.restraintStyle = Actor.R_TURN;
                        if (s.proneTilt <= 0) g.ai.say(o, "Up. On your feet.");
                    } else if (t >= done) {
                        // up off the knees (or off the wall) and walked: the hold becomes the walking one
                        if (s.restraintStyle == Actor.R_KNEEL) s.riseAt = g.time;
                        if (e.staging.kind == Takedown.WALL || e.staging.kind == Takedown.BENT_OVER) {
                            // turned off the wall: a step back from it before the walk
                            float bx = s.x + (float) Math.sin(s.yaw) * 0.4f, bz = s.z + (float) Math.cos(s.yaw) * 0.4f;
                            if (g.vox.navigation.validPoint(bx, s.y, bz, d -> true)) g.nudge(s, bx, bz);
                            s.legs = null; s.hasGoalPos = false; s.navPauseUntil = 0; s.failStreak = 0;
                        }
                        s.restraintStyle = Actor.R_TURN; o.restraintStyle = Actor.R_TURN;
                        if (city.raids.keeps(s.id)) {
                            // the place isn't clear yet: down on their knees, and the officer's needed elsewhere
                            float[] q = e.spot != null ? e.spot : (e.spot = kneelSpot(s));
                            if (s.distTo(q[0], q[1]) > .3f && g.time - e.since < done + 6) {
                                // somebody's knelt there already: a couple of steps over first
                                s.restraint = Actor.CUFFED; s.duty.within = .2f; steer(s.duty, q[0], q[1]);
                                float ql = Math.max(.1f, s.distTo(q[0], q[1])); steer(o.duty, s.x - (q[0] - s.x) / ql * .7f, s.z - (q[1] - s.z) / ql * .7f);
                                e.progressAt = g.time; continue;
                            }
                            e.stage = "HELD"; e.since = g.time; g.ai.say(o, "On your knees. Stay there.");
                            o.restraint = 0; o.struggle = 0; o.restraintStyle = 0; o.duty = null; o.nextThink = 0;
                            s.restraintStyle = Actor.R_KNEEL; s.struggle = 0;
                            continue;
                        }
                        e.stage = "WALKING"; e.since = g.time; g.ai.say(o, "Let's go. Walk."); keyAhead(o);
                    }
                }
                case "SHIFT" -> {
                    // off the man who's bleeding: up, a few steps, back down
                    e.progressAt = g.time; if (e.spot == null) e.spot = kneelSpot(s);
                    if (!e.here && !there(o, s) && t < 6) {
                        getTo(o, s, o.duty); s.restraint = Actor.CUFFED; s.restraintStyle = Actor.R_KNEEL; s.duty.x = s.x; s.duty.z = s.z; s.duty.arrivedAt = g.time; continue;
                    }
                    if (!e.here) { e.here = true; e.since = g.time; t = 0; s.riseAt = g.time; g.ai.say(o, "Up. Get off him. Over there."); }
                    s.restraint = Actor.CUFFED; o.restraint = Actor.HOLDING; s.restraintStyle = o.restraintStyle = Actor.R_TURN; s.duty.within = .2f; steer(s.duty, e.spot[0], e.spot[1]);
                    float sl = Math.max(.1f, s.distTo(e.spot[0], e.spot[1])); steer(o.duty, s.x - (e.spot[0] - s.x) / sl * .7f, s.z - (e.spot[1] - s.z) / sl * .7f);
                    if (sl < .3f || t > 6) { e.stage = "HELD"; e.since = g.time; e.fetcher = 0; o.restraint = 0; o.restraintStyle = 0; o.duty = null; o.nextThink = 0; s.restraintStyle = Actor.R_KNEEL; }
                }
                case "BOLT" -> bolt(e, s, o, t);
                case "WALKING", "IN" -> {
                    if (nerve(e, s, o, t)) continue;
                    s.restraint = Actor.CUFFED; o.restraint = Actor.HOLDING;
                    boolean in = e.stage.equals("IN");
                    float tx = in ? cellP[0] : ox, tz = in ? cellP[2] : oz;
                    // the prisoner leads, the officer at their right shoulder; the prisoner waits if the officer falls back
                    float lag = s.distTo(o);
                    // one escort through the station at a time: the doors and the booking corridor take one pair, and the
                    // next waits its turn outside, cuffed and held, rather than jamming the doorway
                    boolean queued = !in && queued(e, s, station);
                    if (!in && !queued && !e.gone) {
                        float[] way = through(e, s, o);
                        if (way == HOLD) queued = true; else if (way != null) { tx = way[0]; tz = way[1]; }
                    }
                    if (queued) {
                        if (g.time - e.progressAt < 1) e.progressAt = g.time;
                        if (!e.waiting) { e.waiting = true; g.ai.say(o, "Hold up. Wait here."); }
                        s.duty.x = s.x; s.duty.z = s.z; s.duty.arrivedAt = g.time;
                    } else if (lag > 2.4f && !in) { s.duty.x = s.x; s.duty.z = s.z; s.duty.arrivedAt = g.time; }
                    else { if (e.waiting) { e.waiting = false; g.ai.say(o, "Okay. Move."); } steer(s.duty, tx, tz); }
                    float rx = (float) Math.cos(s.yaw), rz = (float) -Math.sin(s.yaw), fx = (float) -Math.sin(s.yaw), fz = (float) -Math.cos(s.yaw);
                    if (in) steer(o.duty, ox, oz);
                    else {
                        float px = s.x + rx * 0.4f - fx * 0.5f, pz = s.z + rz * 0.4f - fz * 0.5f;
                        steer(o.duty, px, pz);
                        // at the shoulder, the officer faces the way the prisoner is walking, a hand on their arm
                        if (Math.hypot(o.x - px, o.z - pz) < 0.9f) { o.wantYaw = s.yaw; o.duty.faceYaw = s.yaw; }
                    }
                    // progress is ground not stood on before: back and forth over the same few metres (a doorway taken and
                    // given up, a corner rounded both ways) is a stall, however much walking it takes
                    if (e.fresh(s.x, s.z)) e.progressAt = g.time;
                    // a stall of a few seconds (bodies bumping at a turn, a door still swinging) is not a lost route: the
                    // pause it left is cleared and both try the way again
                    // stalled at a doorway (the leaf swinging into them, the pair bumping in the frame): the officer holds the
                    // door and steers them through it, a guided step or two, and the walk goes on from the far side
                    else if (!queued && e.glideX == 0 && g.time - e.progressAt > 3) {
                        rpg.objects.Door near = null; float nd = 2.2f;
                        float wx = s.legs != null ? s.legsX : s.duty.x, wz = s.legs != null ? s.legsZ : s.duty.z;
                        for (var d : g.objects.doors()) {
                            float dd = (float) Math.hypot(d.x - s.x, d.z - s.z);
                            // only a door on the way: its far side is where they are bound (the next step, or the gate)
                            boolean onTheWay = d.side(s.x, s.z) != d.side(wx, wz) || d.side(s.x, s.z) != d.side(gate[0], gate[2]);
                            if (!d.removed && !d.cellDoor && dd < nd && onTheWay) { nd = dd; near = d; }
                        }
                        if (near != null) {
                            if (near.locked) { near.setLocked(g, false); near.relock = true; }
                            if (!near.open) { near.setOpen(g, true, o, g.state.newRequestId()); near.autoOpened = true; }
                            near.autoCloseAt = g.time + 4;
                            float ux = near.x - s.x, uz = near.z - s.z, ul = Math.max(0.1f, (float) Math.hypot(ux, uz));
                            e.glideX = near.x + ux / ul * 1.3f; e.glideZ = near.z + uz / ul * 1.3f; e.glideAt = g.time;
                        } else if (e.guide == null && g.time - e.retryAt > 3) {
                            // in the open: jammed (the pair's two bodies, a passer-by, a kerb the engine will not take two
                            // abreast). The officer steers them along the way itself, a few metres of it, then the walk
                            // goes back to their own feet
                            e.retryAt = g.time;
                            int[] way = g.vox.navigation.route(s.x, s.y, s.z, s.duty.x, s.y, s.duty.z, d -> true, false, s.id, s.routeBook, g.time, true);
                            if (way != null && way.length > 1) { e.guide = way; e.guideAt = g.time; e.guideStep = 1; }
                        }
                    }
                    if (e.glideX != 0) {
                        float hx = e.glideX - s.x, hz = e.glideZ - s.z, hl = (float) Math.hypot(hx, hz);
                        if (hl < 0.25f || g.time - e.glideAt > 4) { e.glideX = e.glideZ = 0; release(e, s, o); }
                        else { float step = Math.min(hl, 1.3f * dt); g.nudge(s, s.x + hx / hl * step, s.z + hz / hl * step); s.yaw = s.wantYaw = heading(hx, hz); }
                    } else if (lag > 2.4f && e.oguide == null && g.time - e.progressAt > 3 && g.time - e.oretryAt > 3) {
                        // the officer is the one held up (a door frame, a desk corner, someone in the way): brought up to the
                        // prisoner along the way, and the walk goes on from there
                        e.oretryAt = g.time;
                        int[] way = g.vox.navigation.route(o.x, o.y, o.z, s.x, s.y, s.z, d -> true, false, o.id, o.routeBook, g.time, true);
                        if (way != null && way.length > 0) { e.oguide = way; e.oguideStep = 0; e.guideAt = g.time; }
                    } else if (e.oguide != null) {
                        while (e.oguideStep + 1 < e.oguide.length) {
                            float[] q = rpg.ai.RuntimeNavigation.point(e.oguide[e.oguideStep + 1]);
                            if (!g.vox.navigation.validLeg(o.x, o.y, o.z, q[0], o.y, q[1], d -> true) || Math.hypot(q[0] - o.x, q[1] - o.z) > 4) break;
                            e.oguideStep++;
                        }
                        float[] q = rpg.ai.RuntimeNavigation.point(e.oguide[Math.min(e.oguideStep, e.oguide.length - 1)]);
                        float hx = q[0] - o.x, hz = q[1] - o.z, hl = (float) Math.hypot(hx, hz);
                        if (hl < 0.3f) e.oguideStep++;
                        if (lag < 1.2f || e.oguideStep >= e.oguide.length || g.time - e.guideAt > 6) { e.oguide = null; release(e, s, o); }
                        else if (hl >= 0.05f) { float step = Math.min(hl, 1.5f * dt); g.nudge(o, o.x + hx / hl * step, o.z + hz / hl * step); o.yaw = o.wantYaw = heading(hx, hz); }
                    } else if (e.guide != null) {
                        // along the way, cell by cell (the next one in sight taken first, so the line runs straight)
                        while (e.guideStep + 1 < e.guide.length) {
                            float[] q = rpg.ai.RuntimeNavigation.point(e.guide[e.guideStep + 1]);
                            if (!g.vox.navigation.validLeg(s.x, s.y, s.z, q[0], s.y, q[1], d -> true) || Math.hypot(q[0] - s.x, q[1] - s.z) > 4) break;
                            e.guideStep++;
                        }
                        float[] q = rpg.ai.RuntimeNavigation.point(e.guide[Math.min(e.guideStep, e.guide.length - 1)]);
                        float hx = q[0] - s.x, hz = q[1] - s.z, hl = (float) Math.hypot(hx, hz);
                        if (hl < 0.3f) e.guideStep++;
                        if (e.guideStep >= e.guide.length || g.time - e.guideAt > 6) { e.guide = null; release(e, s, o); }
                        else if (hl >= 0.05f) {
                            float step = Math.min(hl, 1.25f * dt);
                            g.nudge(s, s.x + hx / hl * step, s.z + hz / hl * step); s.yaw = s.wantYaw = heading(hx, hz);
                            // the officer at the shoulder, kept there
                            float sf = (float) Math.sin(s.yaw), cf = (float) Math.cos(s.yaw);
                            float px = s.x + cf * 0.4f + sf * 0.5f, pz = s.z - sf * 0.4f + cf * 0.5f;
                            if (g.vox.navigation.validPoint(px, o.y, pz, d -> true)) { float ox2 = px - o.x, oz2 = pz - o.z, ol = (float) Math.hypot(ox2, oz2); if (ol > 0.05f) { float os = Math.min(ol, 1.6f * dt); g.nudge(o, o.x + ox2 / ol * os, o.z + oz2 / ol * os); } }
                            o.yaw = o.wantYaw = s.yaw;
                        }
                    }
                    // a locked station door on the way (the cell block's): the officer keys it open for them both, and it
                    // locks itself again once it swings shut behind them
                    if (!in && g.time >= e.keyAt) { e.keyAt = g.time + 1; keyAhead(o); clearPath(e, s, o); }
                    // any door on the way (the station's front doors too): the officer has the prisoner's hands, so it is the
                    // officer who opens it, a step ahead of them - the town's doors open only for someone free to reach for
                    // the handle, and a cuffed prisoner is not
                    if (!in) for (var d : g.objects.doors()) {
                        if (d.removed || d.open || d.cellDoor) continue;
                        float dd = (float) Math.hypot(d.x - s.x, d.z - s.z);
                        if (dd > 3.5f && Math.hypot(d.x - o.x, d.z - o.z) > 2.2f) continue;
                        float bx = s.legs != null ? s.legsX : s.gx, bz = s.legs != null ? s.legsZ : s.gz;
                        boolean onTheWay = dd < 1.4f || d.side(s.x, s.z) != d.side(bx, bz) || d.side(s.x, s.z) != d.side(gate[0], gate[2]);
                        if (!onTheWay) continue;
                        if (d.locked) { if (!near(station, d.x, d.z, 3)) continue; d.setLocked(g, false); d.relock = true; }
                        d.setOpen(g, true, o, g.state.newRequestId()); d.autoOpened = true; d.autoCloseAt = g.time + 3;
                    }
                    if (!in && (Math.hypot(s.x - ox, s.z - oz) < 2.2f || Math.hypot(s.x - gate[0], s.z - gate[2]) < 1.4f)) {
                        rpg.objects.Door d = CityFixtures.DOORS.get("police/Cell " + e.cell + " door");
                        if (d != null) { d.relock = false; d.setLocked(g, false); d.setOpen(g, true, o, g.state.newRequestId()); }
                        e.stage = "IN"; e.since = g.time; e.progressAt = g.time;
                        g.ai.say(o, "In you go.");
                    }
                    if (in && Math.hypot(s.x - cellP[0], s.z - cellP[2]) < 0.9f) {
                        finish(e, true); escorts.remove(e.suspect); walkedIn++;
                        g.state.commit("EscortCompleted", o.id, s.id, DevCity.CITY, 0, "cell " + e.cell + " after " + Math.round(g.time - e.began) + " s");
                        note(s.name + ": walked into cell " + e.cell + " by " + o.name + " (" + Math.round(g.time - e.began) + " s)");
                    }
                    // the officer's hands on the prisoner's arm
                    o.restrainX = s.x; o.restrainY = s.y + s.height * 0.72f; o.restrainZ = s.z;
                }
                default -> { }
            }
            s.restraintBlend = Math.min(1, s.restraintBlend + dt * 4);
            o.restraintBlend = Math.min(1, o.restraintBlend + dt * 4);

        }
    }
    /** Simon: whether he fancies his chances on the way. Hotheads and runners, out in the open, once. Everybody used to walk to jail like it was the bank. */
    private boolean nerve(Escort e, Npc s, Npc o, double t) {
        if (e.tried || !e.stage.equals("WALKING") || e.waiting || e.glideX != 0 || e.guide != null || e.exit != null && !e.gone) return false;
        if (e.tryAt < 0) { var who = dark.social.Temperament.of(s); double odds = .3 * who.fight(s) + .15 * who.flee(s) + (e.resisting ? .15 : 0); e.tryAt = g.roll(s.id * 71, (long) e.began) < odds ? g.time + 4 + 10 * g.roll(s.id, (long) e.began + 5) : 0; }
        if (e.tryAt == 0 || g.time < e.tryAt || near(DevCity.place("police"), s.x, s.z, 10) || s.distTo(o) > 1.6f || g.vox.skyLight((int) Math.floor(s.x), (int) Math.floor(s.eyeY() + 1), (int) Math.floor(s.z)) < .5f) return false;
        bolts(e, s, o); return true;
    }
    /** For the check, and for nerve(): here he goes. */
    public boolean bolts(Npc s) { Escort e = escorts.get(s.id); if (e == null || !e.stage.equals("WALKING") || !(g.actor(e.officer) instanceof Npc o)) return false; bolts(e, s, o); return true; }
    private void bolts(Escort e, Npc s, Npc o) { e.tried = true; e.stage = "BOLT"; e.since = g.time; e.guide = e.oguide = null; e.spot = null; bolted++; g.ai.say(s, g.ai.fresh(s, "Get off me!", "I'm not going back in there!", "Let go! Let go of me!")); }
    public int bolted, runDown;
    public String stageOf(Npc s) { Escort e = escorts.get(s.id); return e == null ? "" : e.stage; }
    /** A second of yanking, a run with his hands behind him, and a cop who's got both of his. Chris, he goes down on the kneel you already had. */
    private void bolt(Escort e, Npc s, Npc o, double t) {
        e.progressAt = g.time; s.restraint = Actor.CUFFED;
        if (e.caught) {
            s.restraintStyle = Actor.R_KNEEL; o.restraint = Actor.HOLDING; o.restraintStyle = Actor.R_TURN; s.struggle = o.struggle = Math.max(0, s.struggle - .02f); s.duty.x = s.x; s.duty.z = s.z; s.duty.arrivedAt = o.duty.arrivedAt = g.time; o.restrainX = s.x; o.restrainY = s.y + s.height * .5f; o.restrainZ = s.z;
            if (t > 2.6) { s.riseAt = g.time; s.restraintStyle = Actor.R_TURN; s.struggle = o.struggle = 0; s.duty.run = o.duty.run = false; s.pace = 1; e.stage = "WALKING"; e.since = g.time; release(e, s, o); g.ai.say(o, g.ai.fresh(o, "You done? Walk.", "That's another charge. Move.")); }
            return;
        }
        if (t < 1.1) { o.restraint = Actor.HOLDING; s.struggle = o.struggle = .95f; s.duty.x = s.x; s.duty.z = s.z; s.duty.arrivedAt = o.duty.arrivedAt = g.time; return; }
        if (e.spot == null) {
            double away = Math.atan2(s.z - o.z, s.x - o.x); e.spot = new float[]{s.x, s.z}; s.struggle = o.struggle = 0; o.startleAt = g.time; o.startleK = .8f; o.startleX = s.x; o.startleZ = s.z;
            for (int k = 0; k < 11; k++) { double a = away + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.PI / 7; float x = s.x + (float) Math.cos(a) * 24, z = s.z + (float) Math.sin(a) * 24; if (g.vox.navigation.validPoint(x, rpg.world.Ground.at(x, z), z, d -> !d.locked)) { e.spot[0] = x; e.spot[1] = z; break; } }
            s.legs = o.legs = null; s.hasGoalPos = o.hasGoalPos = false; g.ai.say(o, g.ai.fresh(o, "Hey! Runner!", "Stop! Get back here!"));
        }
        s.pace = .68f; s.restraintStyle = Actor.R_TURN; s.duty.run = true; steer(s.duty, e.spot[0], e.spot[1]); o.restraint = 0; o.restraintStyle = 0;
        if (t < 1.9) { o.duty.x = o.x; o.duty.z = o.z; o.duty.arrivedAt = g.time; return; }   // he's got to get his balance back first
        o.duty.run = true; steer(o.duty, s.x, s.z);
        if (o.distTo(s) < 1.15f || t > 16 && o.distTo(s) < 3) { e.caught = true; e.since = g.time; runDown++; s.duty.run = o.duty.run = false; s.pace = 1; s.legs = o.legs = null; g.state.commit("EscapeTried", s.id, o.id, rpg.world.Places.jurisdiction(s.x, s.z), 0, s.name + " ran from " + o.name + " in cuffs"); g.ai.say(o, g.ai.fresh(o, "Down! Get down!", "Where'd you think you were going?")); }
    }

    /**
     * The officer's keys: the station's locked inner doors (the cell block's) are unlocked for the walk in, so the way to
     * the cells is open to the prisoner they lead. Each locks again the next time it swings shut.
     */
    private void keyAhead(Npc o) {
        var station = DevCity.place("police");
        for (var d : g.objects.doors()) {
            if (d.removed || !d.locked || d.cellDoor || !near(station, d.x, d.z, 3)) continue;
            if (d.name != null && d.name.startsWith("Cell ") && d.name.endsWith(" door")) continue;
            d.setLocked(g, false); d.relock = true;
            g.state.commit("DoorUnlocked", o.id, d.id, DevCity.CITY, 0, d.name + " (escort)");
        }
    }
    /** The nearest door to someone and its state (a diagnostic for an escort that stalls). */
    /** When an escort last stalled (for a check to photograph it). */
    public double stalledAt = -1;
    private String doorNear(Npc s) {
        rpg.objects.Door best = null; float bd = 1e9f;
        for (var d : g.objects.doors()) { float dd = (float) Math.hypot(d.x - s.x, d.z - s.z); if (!d.removed && dd < bd) { bd = dd; best = d; } }
        StringBuilder who = new StringBuilder();
        for (Npc n : g.npcs) if (n != s && n.alive && n.loaded && n.distTo(s) < 1.6f) who.append(", ").append(n.name).append(String.format(" %.1f m (%s, %s)", n.distTo(s), n.goal, n.duty == null ? "-" : n.duty.kind));
        stalledAt = g.time;
        return (best == null ? "no door" : String.format("%s %.1f m %s %s%s", best.name, bd, best.open ? "open" : "shut", best.locked ? "locked" : "unlocked", best.blocked(g) ? " blocked" : "")) + who;
    }
    /** Whether this escort must wait at the approach: it is within 8 m of the station and another pair is already in. */
    private boolean queued(Escort e, Npc s, DevCity.Place station) {
        if (!near(station, s.x, s.z, 8) || near(station, s.x, s.z, -1)) return false;
        for (Escort x : escorts.values()) {
            if (x == e || !x.stage.equals("WALKING") || x.waiting) continue;
            if (g.actor(x.suspect) instanceof Npc other && near(station, other.x, other.z, 1.5f)
                    && (x.began < e.began || x.began == e.began && x.suspect < e.suspect)) return true;
        }
        return false;
    }
    private static boolean near(DevCity.Place p, float x, float z, float m) { return x >= p.x0 - m && x <= p.x1 + 1 + m && z >= p.z0 - m && z <= p.z1 + 1 + m; }
    private void steer(Duty d, float x, float z) {
        if (Math.hypot(d.x - x, d.z - z) > 0.35f) { d.x = x; d.z = z; d.arrivedAt = -1; }
    }
    /**
     * Anyone standing in the way of a prisoner being walked in (a passer-by stopped to watch, someone at the door): told to
     * step aside, and they move off to one side of the line of the walk, clear of it; once a walk, a moment apiece.
     */
    private void clearPath(Escort e, Npc s, Npc o) {
        float bx = s.legs != null ? s.legsX : s.duty.x, bz = s.legs != null ? s.legsZ : s.duty.z;
        float ux = bx - s.x, uz = bz - s.z, ul = (float) Math.hypot(ux, uz);
        if (ul < 0.3f) { ux = (float) -Math.sin(s.yaw); uz = (float) -Math.cos(s.yaw); ul = 1; }
        ux /= ul; uz /= ul;
        boolean told = false;
        for (Npc n : g.npcs) {
            if (n == s || n == o || !n.alive || n.asleep() || g.law.inCustody(n) || n.restraint != 0 || n.watch() || n.distTo(s) > 3.2f) continue;
            if (n.duty != null && n.duty.kind != Duty.Kind.MOVE_ASIDE || n.fightTarget != 0) continue;
            float ax = n.x - s.x, az = n.z - s.z, along = ax * ux + az * uz, across = -ax * uz + az * ux;
            if (along < -0.3f || along > 3.0f || Math.abs(across) > 1.0f) continue;
            // to the side they are already on, out past an arm's length from the line
            float sgn = across >= 0 ? 1 : -1;
            float[] at = null;
            for (float off : new float[]{2.2f, 3.0f, -2.2f, -3.0f}) {
                float tx = s.x + ux * Math.max(0.5f, along) - uz * off * sgn, tz = s.z + uz * Math.max(0.5f, along) + ux * off * sgn;
                if (g.vox.navigation.validPoint(tx, n.y, tz, d -> false)) { at = new float[]{tx, tz}; break; }
            }
            if (at == null) continue;
            n.duty = new Duty(Duty.Kind.MOVE_ASIDE, 0, at[0], at[1], heading(s.x - at[0], s.z - at[1]), false, g.time + 12, "out of the way of a prisoner being walked in");
            n.nextThink = 0; n.legs = null; n.hasGoalPos = false; n.navPauseUntil = 0;
            if (!told) { told = true; g.ai.say(o, n.distTo(o) < 2.5f ? "Step aside." : "Coming through. Out of the way."); }
        }
    }

    /** A guided step done: the walk goes back to their own feet, the route asked afresh. */
    private void release(Escort e, Npc s, Npc o) {
        if (g.time - e.progressAt < 1) e.progressAt = g.time;
        for (Npc x : new Npc[]{s, o}) { x.navPauseUntil = 0; x.failStreak = 0; x.legs = null; x.hasGoalPos = false; x.nextThink = 0; }
        s.duty.arrivedAt = -1;
    }

    private void finish(Escort e, boolean locked) {
        Npc s = g.actor(e.suspect) instanceof Npc a ? a : null, o = g.actor(e.officer) instanceof Npc b ? b : null;
        if (s != null) { s.restraint = 0; s.struggle = 0; s.restraintStyle = 0; s.proneTilt = 0; if (s.duty != null && s.duty.kind == Duty.Kind.ESCORT) s.duty = null; s.nextThink = 0; }
        if (o != null) { o.restraint = 0; o.struggle = 0; o.restraintStyle = 0; if (o.duty != null && o.duty.kind == Duty.Kind.ESCORT) o.duty = null; o.nextThink = 0; }
        if (locked) { if (s != null) city.wardrobe.bookResident(s); lockCell(e.cell); }
    }
    void placeInCell(Npc s, int cell) {
        var station = DevCity.placeOrNull("police");
        if (station == null) return;
        float[] c = station.point("cell" + cell);
        g.teleport(s, c[0] + (occupants("police", cell) > 1 ? 0.6f : 0), DevCity.FLOOR, c[2]);
        s.restraint = 0;
        // the orange comes with the cell. nobody gets changed on the pavement
        city.wardrobe.bookResident(s);
        lockCell(cell);
    }
    private void lockCell(int cell) {
        rpg.objects.Door d = CityFixtures.DOORS.get("police/Cell " + cell + " door");
        if (d == null) return;
        if (city.law.state == CityLaw.State.INCARCERATED && city.law.cell == cell && city.law.facility.equals("jail") && !city.law.block.lightsOut()) return;
        d.relock = false; d.autoOpened = false;
        d.open = false; d.apply(g); d.setLocked(g, true);
    }

    // ================================================================== the tick
    public void update(float dt) {
        city.klasp.qte.update(dt);
        updatePlayer(dt);
        updateEscorts(dt);
        // let go of whoever is no longer held; a held resident found out of the block (a reload, a stray step) goes back
        if (g.time >= nextAudit) {
            nextAudit = g.time + 5;
            cellOf.entrySet().removeIf(en -> !(g.actor(en.getKey()) instanceof Npc r) || !r.alive || !g.law.inCustody(r));
            for (Npc n : g.npcs) {
                if (n.restraint != 0 && !escorts.containsKey(n.id) && n.id != officer && !escortsOfficer(n.id)) { n.restraint = 0; n.struggle = 0; }
                if (!n.alive || !g.law.inCustody(n) || escorts.containsKey(n.id) || !DevCity.CITY.equals(n.arrestJurisdiction) && !DevCity.TOWN.equals(n.arrestJurisdiction)) continue;
                if (!Custody.inBlock(n.x, n.z)) { Integer c = cellOf.get(n.id); int cell = c != null ? c : cellFor(false, 1); cellOf.put(n.id, cell); placeInCell(n, cell); }
            }
        }
        for (Npc n : g.npcs) if (n.restraint == 0 && n.restraintBlend > 0) n.restraintBlend = Math.max(0, n.restraintBlend - dt * 4);
    }
    /**
     * The camera through the player's own arrest: it eases round, over about a second, to see the hold side-on - suspect and
     * officer both in the frame, from whichever side is the shorter turn and has a clear line - instead of staring at the
     * back of whoever piled in on the near side. Any look input hands it straight back for the rest of the hold.
     */
    public float framing;
    private void frame(Actor p, Npc n, float dt) {
        var pc = g.controller;
        if (n == null || pc == null) return;
        if (g.time - pc.lookedAt < 0.1) framing = -1;   // the player is looking for themselves
        if (framing < 0 || phase == Phase.APPROACH || phase == Phase.BREAK_FREE) return;   // the hold itself only: not while they run
        framing = Math.min(1, framing + dt * 0.8f);
        float lx = n.x - p.x, lz = n.z - p.z;
        if (Math.hypot(lx, lz) < 0.1f) return;
        // looking along the perpendicular of the suspect-officer line (camYaw's look is (-sin, -cos)); of the two, the one
        // nearer the current view whose camera spot is clear, else the other
        float base = (float) Math.atan2(-lz, lx);
        float best = Float.NaN, bestTurn = Float.MAX_VALUE;
        for (float cand : new float[]{base, base + (float) Math.PI}) {
            float cx = p.x + (float) Math.sin(cand) * 3.0f, cz = p.z + (float) Math.cos(cand) * 3.0f;
            boolean clear = g.vox.clear(p.x, p.y + 1.6f, p.z, cx, p.y + 1.8f, cz);
            float turn = Math.abs(Actor.wrap(cand - pc.camYaw)) + (clear ? 0 : 10);
            if (turn < bestTurn) { bestTurn = turn; best = cand; }
        }
        // a little round toward the suspect's front (a fifth of a right angle): their face and the hold both read, not two backs
        float sfx = (float) -Math.sin(p.yaw), sfz = (float) -Math.cos(p.yaw);
        float plus = best + 0.35f, minus = best - 0.35f;
        float toward = (float) (Math.sin(plus) * sfx + Math.cos(plus) * sfz) >= (float) (Math.sin(minus) * sfx + Math.cos(minus) * sfz) ? plus : minus;
        if (g.vox.clear(p.x, p.y + 1.6f, p.z, p.x + (float) Math.sin(toward) * 3.0f, p.y + 1.8f, p.z + (float) Math.cos(toward) * 3.0f)) best = toward;
        float k = framing * framing * (3 - 2 * framing) * (1 - (float) Math.exp(-dt * 2.2f));
        pc.camYaw += Actor.wrap(best - pc.camYaw) * k;
        pc.camPitch += (-0.22f - pc.camPitch) * k;
    }
    private boolean escortsOfficer(long id) { for (var e : escorts.values()) if (e.officer == id) return true; return false; }
    private void note(String s) { log.add(g.state.clockText() + " " + s); if (log.size() > 60) log.remove(0); }
}
