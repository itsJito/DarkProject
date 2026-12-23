package dark.social;

import dark.City;
import dark.Data;
import dark.law.Enforcement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.ui.Dialog;

/**
 * The Adversary System: the people who actually hold a grudge against the player become recurring
 * characters, and their histories lead to encounters.
 * <p>A grudge is made of committed events between the two - a provocation, a threat at gunpoint, an assault on them, being
 * put down in a fight - never of hearsay alone. Regard sets the standing (Disliked at -0.10, Adversary at -0.25, Enemy at
 * -0.60). A small director turns grudges into encounters: first recognition, escalation, confrontation, an ambush attempt,
 * reconciliation, and a recovered rival's return. It runs on committed events and world-hour boundaries, never a per-frame
 * scan of the town; it ranks candidates by significance (.40), unresolved history (.25), opportunity (.20) and variety
 * (.15); and it keeps the caps: one major encounter at a time, three active minutes between any two, six world hours
 * per person, three per family, four a day, a queue of at most 24. A return waits for recovery and a day after the defeat,
 * a week and a new grievance between returns, and at most one return a day island-wide.
 * <p>Nobody is conjured: the adversary walks from wherever they are, and an encounter that cannot be reached in two world
 * hours is cancelled. Danger interrupts speech; nothing forces a duel; force needs its own motive (an Enemy with a
 * temper). An apology is accepted once per grievance. The player's view - names, earned titles, scars seen, last seen,
 * outcomes - holds only what they have learned.
 */
public final class Adversaries {
    public enum Family { RECOGNITION, ESCALATION, CONFRONTATION, AMBUSH, RECONCILIATION, RETURN }
    public enum State { REQUESTED, QUEUED, RESERVED, APPROACHING, ACTIVE, COMPLETED, INTERRUPTED, CANCELLED }
    public enum Standing { NONE, DISLIKED, RIVAL, ENEMY }

    public static final float DISLIKED = -0.10f, RIVAL = -0.25f, ENEMY = -0.60f;
    /** Pacing: active seconds between majors; world minutes per actor, per family, per day; queue and expiry. */
    public static final double GLOBAL_COOLDOWN = 180, ACTOR_COOLDOWN = 360, FAMILY_COOLDOWN = 180, DAY = 1440,
            EXPIRE = 1440, RESERVATION = 120, RETURN_AFTER = 1440, RETURN_REPEAT = 7 * 1440;
    public static final int PER_DAY = 4, QUEUE = 24;
    /** How near the adversary must be to be reached in the window (m): within NEAR fully, within FAR as an optional arrival. */
    static final float NEAR = 140, FAR = 320, SPEAK = 3.2f, LEAVE = 14;

    public static final class Grievance {
        public final long id; public final double minutes; public final String what; public boolean resolved, apologised;
        Grievance(long id, double minutes, String what) { this.id = id; this.minutes = minutes; this.what = what; }
    }
    /** One person's grudge against the player, and what the player knows of it. */
    public static final class Adversary {
        public final long npc; public double since;
        public final List<Grievance> grievances = new ArrayList<>();
        public final List<String> titles = new ArrayList<>(), outcomes = new ArrayList<>();
        public int defeats, returns, encounters; public double defeatedAt = -1, recoveredAt = -1, lastReturn = -1; public String defeatCause = "";
        /** Grievances recorded at the last return (a repeat return needs a new one). */
        public int grievancesAtReturn = -1;
        /** What the player knows: that this is an adversary at all, scars seen, where and when last seen. */
        public boolean known; public int scarsSeen; public float seenX, seenZ; public double seenAt = -1; public String seenWhere = "";
        public boolean reconciled;
        Adversary(long npc, double since) { this.npc = npc; this.since = since; }
        public Grievance open() { for (int i = grievances.size() - 1; i >= 0; i--) if (!grievances.get(i).resolved) return grievances.get(i); return null; }
        public String title() { return titles.isEmpty() ? "" : titles.get(titles.size() - 1); }
    }
    public static final class Request {
        public final long id, npc; public final Family family; public State state = State.REQUESTED;
        public final double made; public double reservedAt = -1, progressAt = -1; public float bestDist = Float.MAX_VALUE; public String reason = "";
        Request(long id, long npc, Family family, double made) { this.id = id; this.npc = npc; this.family = family; this.made = made; }
        public boolean pending() { return state == State.REQUESTED || state == State.QUEUED || state == State.RESERVED || state == State.APPROACHING || state == State.ACTIVE; }
    }
    /** A major encounter that happened: who, which family, when (variety and the cooldowns read these). */
    record Major(long npc, Family family, double minutes, double time) {}

    private final Rpg g;
    private final City city;
    public final Map<Long, Adversary> adversaries = new LinkedHashMap<>();
    public final List<Request> queue = new ArrayList<>();
    final List<Major> majors = new ArrayList<>();
    /** The one encounter under way (approaching or active), or null. */
    public Request current;
    private long nextId = 1, nextGrievance = 1;
    private long lastHour = Long.MIN_VALUE;
    private boolean dirty;
    private Dialog open;
    /** Counters for inspection and the stress checks. */
    public long activated, completed, interrupted, cancelled, dropped, expired, evaluations;
    public final List<String> log = new ArrayList<>();

    public Adversaries(Rpg g, City city) { this.g = g; this.city = city; }

    // ------------------------------------------------------------------ standing
    public Standing standing(long npc) {
        float v = city.relations.of(npc, city.me);
        return v <= ENEMY ? Standing.ENEMY : v <= RIVAL ? Standing.RIVAL : v <= DISLIKED ? Standing.DISLIKED : Standing.NONE;
    }
    public Adversary adversary(long npc) { return adversaries.get(npc); }
    /** The adversaries the player knows of, worst grudge first. */
    public List<Adversary> known() {
        List<Adversary> l = new ArrayList<>();
        for (Adversary r : adversaries.values()) if (r.known) l.add(r);
        l.sort(java.util.Comparator.comparingDouble((Adversary r) -> city.relations.of(r.npc, city.me)).thenComparingLong(r -> r.npc));
        return l;
    }

    // ------------------------------------------------------------------ committed events
    /** A direct wrong done to someone (Relations.nudge's negative, first-hand dealings): a grievance on their record. */
    public void grievance(long npc, String what, float d) {
        if (npc == city.me || d > -0.05f || !(g.actor(npc) instanceof Npc)) return;
        Adversary r = adversaries.computeIfAbsent(npc, k -> new Adversary(k, g.state.minutes));
        r.grievances.add(new Grievance(nextGrievance++, g.state.minutes, what));
        if (r.grievances.size() > 24) r.grievances.remove(0);
        if (r.reconciled && standing(npc).ordinal() >= Standing.RIVAL.ordinal()) r.reconciled = false;
        if (r.grievances.size() == 3) earn(r, "Old Grudge");
        dirty = true;
        g.state.commit("AdversaryGrievance", npc, city.me, dark.world.DevCity.CITY, 0, g.nameOf(npc) + ": " + what);
    }
    /** Put down in a fight by the player: a defeat on record (cause, when), and a grievance. */
    public void defeated(Npc n, String cause) {
        Adversary r = adversaries.computeIfAbsent(n.id, k -> new Adversary(k, g.state.minutes));
        r.defeats++; r.defeatedAt = g.state.minutes; r.recoveredAt = -1; r.defeatCause = cause;
        city.relations.nudge(n.id, city.me, -0.3f, "put down by you (" + cause + ")");
        if (r.defeats == 2) earn(r, "Twice Beaten");
        // a request still waiting for them is void: they are in no state to come
        for (Request q : queue) if (q.npc == n.id && q.pending()) end(q, State.CANCELLED, "defeated");
        dirty = true;
    }
    /** Back on their feet after a defeat (treated, or out of the hospital): the fight leaves a scar. */
    public void recovered(Npc n) {
        Adversary r = adversaries.get(n.id);
        if (r == null || r.defeatedAt < 0 || r.recoveredAt >= r.defeatedAt) return;
        r.recoveredAt = g.state.minutes;
        int[] marks = {1, 2, 4};
        for (int m : marks) if ((n.look.scars & m) == 0) { n.look.scars |= m; break; }
        dirty = true;
    }
    private void earn(Adversary r, String title) { if (!r.titles.contains(title)) r.titles.add(title); }

    // ------------------------------------------------------------------ the director
    public void update(float dt) {
        long hour = (long) Math.floor(g.state.minutes / 60);
        if (hour != lastHour || dirty) { lastHour = hour; dirty = false; evaluate(); }
        if (current != null) step();
        if ((g.state.tick & 31) == 0) sightings();
    }

    /** One evaluation: housekeeping, then new requests, then (if the caps allow) the best eligible activation. */
    void evaluate() {
        evaluations++;
        double now = g.state.minutes;
        // housekeeping: the dead, the held and the stale go
        for (Request q : queue) {
            if (!q.pending() || q == current) continue;
            Npc n = g.actor(q.npc) instanceof Npc x ? x : null;
            if (n == null || !n.alive && !city.recovery.isDowned(n)) end(q, State.CANCELLED, "no longer alive");
            else if (now - q.made > EXPIRE) { end(q, State.CANCELLED, "expired"); expired++; }
        }
        queue.removeIf(q -> !q.pending());
        // new requests from standing grudges
        for (Adversary r : new ArrayList<>(adversaries.values())) {
            if (pendingFor(r.npc)) continue;
            Family f = family(r);
            if (f != null) request(r.npc, f);
        }
        if (current == null) activate();
    }

    /** What this grudge calls for now, if anything. */
    Family family(Adversary r) {
        if (!(g.actor(r.npc) instanceof Npc n) || !n.alive) return null;
        Standing s = standing(r.npc);
        if (returnDue(r)) return Family.RETURN;
        if (r.known && !r.reconciled && s.ordinal() < Standing.RIVAL.ordinal() && r.encounters > 0 && r.grievances.stream().allMatch(gv -> gv.resolved)) return Family.RECONCILIATION;
        if (s.ordinal() < Standing.RIVAL.ordinal()) return null;
        if (!r.known) return Family.RECOGNITION;
        if (r.open() == null) return null;
        if (s == Standing.ENEMY) return r.encounters >= 2 && temper(n) ? Family.AMBUSH : Family.CONFRONTATION;
        return Family.ESCALATION;
    }
    boolean returnDue(Adversary r) {
        if (r.defeatedAt < 0 || r.recoveredAt < r.defeatedAt) return false;
        double now = g.state.minutes;
        if (now < Math.max(r.recoveredAt, r.defeatedAt + RETURN_AFTER)) return false;
        if (r.lastReturn >= 0 && (now - r.lastReturn < RETURN_REPEAT || r.grievances.size() <= r.grievancesAtReturn)) return false;
        return r.lastReturn < r.defeatedAt;
    }
    public static boolean temper(Npc n) {
        String t = n.routine == null ? "" : n.routine.trait;
        return t.equals("gruff") || t.equals("hot-headed") || t.equals("proud") || t.equals("restless") || n.role == Npc.Role.GUARD;
    }

    boolean pendingFor(long npc) { for (Request q : queue) if (q.npc == npc && q.pending()) return true; return false; }
    void request(long npc, Family f) {
        Request q = new Request(nextId, npc, f, g.state.minutes);
        if (queue.size() >= QUEUE) {
            // full: a request no better than the weakest waiting one is not made at all (its grudge stays, and is asked
            // again at the next evaluation); a better one takes the weakest one's place
            float mine = score(q), low = Float.MAX_VALUE;
            for (Request x : queue) if (x != current && (x.state == State.QUEUED || x.state == State.REQUESTED)) low = Math.min(low, score(x));
            if (mine <= low) return;
        }
        nextId++;
        q.state = State.QUEUED;
        queue.add(q);
        if (queue.size() > QUEUE) {
            // the queue is full: the lowest-priority request not yet under way goes (its grudge stays)
            Request worst = null; float low = Float.MAX_VALUE;
            for (Request x : queue) if (x != current && (x.state == State.QUEUED || x.state == State.REQUESTED)) { float s = score(x); if (s < low || s == low && worst != null && x.id > worst.id) { low = s; worst = x; } }
            if (worst != null) { end(worst, State.CANCELLED, "queue full: lowest priority"); dropped++; queue.remove(worst); }
        }
    }

    /** Somebody else's big moment, on the same clock as these. */
    public void claim(long npc) { majors.add(new Major(npc, Family.AMBUSH, g.state.minutes, g.time)); if (majors.size() > 64) majors.remove(0); }
    /** Whether the caps allow a major encounter now. */
    public String held() {
        if (g.notarget()) return "nobody there";
        double now = g.state.minutes;
        if (current != null) return "an encounter is under way";
        Major last = majors.isEmpty() ? null : majors.get(majors.size() - 1);
        if (last != null && g.time - last.time() < GLOBAL_COOLDOWN) return "global cooldown";
        int today = 0; for (Major m : majors) if (Math.floor(m.minutes() / DAY) == Math.floor(now / DAY)) today++;
        if (today >= PER_DAY) return "four encounters today";
        if (g.ui != null && g.ui.modal()) return "the player is busy";
        if (g.law.inCustody(g.player) || city.law.custodial()) return "the player is in custody";
        if (g.time - g.player.cs.lastHurt < 20 || g.time - g.player.cs.lastAttack < 20) return "the player is in a fight";
        if (city.forensics != null && city.forensics.asking()) return "an officer is talking to the player";
        return null;
    }
    /** Why this request cannot start now, or null. */
    /** How long after a KLASP exchange with someone an encounter with them is held (s). */
    static final double FACE_TO_FACE = 90;
    String blocked(Request q) {
        if (!(g.actor(q.npc) instanceof Npc n) || !n.alive) return "not alive";
        if (city.recovery.isDowned(n) || n.ragdoll != 0) return "down";
        if (g.law.inCustody(n)) return "in custody";
        if (n.duty != null || n.companionOf != 0 || n.fightTarget != 0 || n.fearOf != 0) return "busy";
        if (n.role == Npc.Role.GUARD && n.routine != null && n.routine.onShift(g.state.hourOfDay())) return "working";
        // face to face with the player right now (an exchange a moment ago): it plays out in the moment - provoke, defuse,
        // a fight - not as an encounter staged as if they had come looking
        var h = city.klasp == null ? null : city.klasp.social.history.get(n.id);
        if (h != null && g.time - h.lastAt < FACE_TO_FACE && n.distTo(g.player) < 8) return "face to face already";
        double now = g.state.minutes;
        for (Major m : majors) {
            if (m.npc() == q.npc && now - m.minutes() < ACTOR_COOLDOWN) return "seen them lately";
            if (m.family() == q.family && now - m.minutes() < FAMILY_COOLDOWN) return "that kind lately";
            if (q.family == Family.RETURN && m.family() == Family.RETURN && Math.floor(m.minutes() / DAY) == Math.floor(now / DAY)) return "a return today already";
        }
        if (opportunity(n) <= 0) return "too far";
        return null;
    }
    float opportunity(Npc n) { float d = n.distTo(g.player); return d <= NEAR ? 1 : d <= FAR ? 0.5f : 0; }
    /** .40 significance + .25 relevance + .20 opportunity + .15 variety, each in [0, 1]. */
    float score(Request q) {
        Adversary r = adversaries.get(q.npc);
        if (r == null || !(g.actor(q.npc) instanceof Npc n)) return 0;
        float sig = Math.min(1, -city.relations.of(q.npc, city.me) * 0.8f + r.defeats * 0.25f + r.grievances.size() * 0.06f);
        float rel = r.open() != null ? 1 : r.grievances.stream().anyMatch(gv -> g.state.minutes - gv.minutes < 7 * DAY) ? 0.5f : 0;
        if (q.family == Family.RETURN || q.family == Family.RECONCILIATION) rel = Math.max(rel, 1);
        float opp = opportunity(n);
        int last = 0; boolean actor = false, fam = false;
        for (int i = majors.size() - 1; i >= 0 && last < 3; i--, last++) { actor |= majors.get(i).npc() == q.npc; fam |= majors.get(i).family() == q.family; }
        float variety = !actor && !fam ? 1 : actor && fam ? 0 : 0.5f;
        return 0.40f * sig + 0.25f * rel + 0.20f * opp + 0.15f * variety;
    }

    void activate() {
        if (held() != null) return;
        Request best = null; float top = -1;
        for (Request q : queue) {
            if (q.state != State.QUEUED || blocked(q) != null) continue;
            float s = score(q);
            if (s > top || s == top && best != null && q.id < best.id) { top = s; best = q; }
        }
        if (best == null) return;
        Npc n = (Npc) g.actor(best.npc);
        best.state = State.RESERVED; best.reservedAt = g.state.minutes; best.progressAt = g.state.minutes;
        current = best;
        // they walk from where they are: a duty toward the player, renewed as the player moves
        float[] at = armsLength(n);
        n.duty = new Duty(Duty.Kind.ADVERSARY, 0, at[0], at[1], Float.NaN, best.family == Family.AMBUSH, g.time + 1e6, "a word with someone they hold a grudge against");
        n.nextThink = 0;
        best.state = State.APPROACHING;
        activated++;
        g.state.commit("AdversaryEncounter", best.npc, city.me, dark.world.DevCity.CITY, best.id, best.family.name().toLowerCase() + " (reserved)");
        log(best, "reserved, approaching from " + Math.round(n.distTo(g.player)) + " m");
    }

    /**
     * Where they walk to: arm's length from the player on their own side, never the player's own spot (the player's body
     * stands there, so a route to it fails and they would hold short of speaking distance).
     */
    float[] armsLength(Npc n) {
        float dx = n.x - g.player.x, dz = n.z - g.player.z, d = (float) Math.hypot(dx, dz);
        if (d < 0.01f) return new float[] {g.player.x, g.player.z};
        float r = SPEAK * 0.5f;
        return new float[] {g.player.x + dx / d * r, g.player.z + dz / d * r};
    }
    /** The encounter under way: the approach (followed, progress watched), then the encounter itself. */
    void step() {
        Request q = current;
        Npc n = g.actor(q.npc) instanceof Npc x ? x : null;
        if (n == null || !n.alive || city.recovery.isDowned(n) || g.law.inCustody(n)) { finish(q, State.CANCELLED, "they can't come now"); return; }
        if (q.state == State.APPROACHING) {
            if (n.duty == null || n.duty.kind != Duty.Kind.ADVERSARY) { finish(q, State.INTERRUPTED, "something else came up"); return; }
            if (n.fightTarget != 0 || n.fearOf != 0 || g.time - n.cs.lastHurt < 5) { finish(q, State.INTERRUPTED, "danger"); return; }
            float[] at = armsLength(n); n.duty.x = at[0]; n.duty.z = at[1];
            float d = n.distTo(g.player);
            if (d < q.bestDist - 1) { q.bestDist = d; q.progressAt = g.state.minutes; }
            if (g.state.minutes - q.progressAt > RESERVATION) { finish(q, State.CANCELLED, "no way through"); return; }
            if (d > SPEAK || g.ui != null && g.ui.modal() || held() != null && !"an encounter is under way".equals(held())) return;
            q.state = State.ACTIVE;
            meet(q, n);
        } else if (q.state == State.ACTIVE) {
            if (open != null && g.ui != null && g.ui.dialogIs(open)) {
                // the conversation is open; walking off ends it as walking away does
                if (n.distTo(g.player) > LEAVE) { adversaries.get(q.npc).outcomes.add(stamp() + "\tYou walked away"); finish(q, State.COMPLETED, "the player walked away"); }
                return;
            }
            finish(q, State.COMPLETED, open == null ? "said their piece" : "brushed off");
        }
    }

    /** The encounter: their line from what actually happened, the player's answer, and what follows. */
    void meet(Request q, Npc n) {
        Adversary r = adversaries.get(q.npc);
        Grievance gv = r.open();
        String what = gv == null ? "what happened" : gv.what;
        r.encounters++;
        majors.add(new Major(q.npc, q.family, g.state.minutes, g.time));
        if (majors.size() > 64) majors.remove(0);
        if (!r.known) { r.known = true; city.notices.post("New enemy: " + n.name); }
        r.scarsSeen = n.look.scars;
        // they know the face; the name only if they ever had it
        String known = city.reportName(n, city.me);
        String name = known == null ? "pal" : known;
        String line = switch (q.family) {
            case RECOGNITION -> "You. I know you - " + about(what) + ". I haven't forgotten.";
            case ESCALATION -> "Look who it is. Still walking around like " + about(what) + " never happened?";
            case CONFRONTATION -> "We need to settle this, " + name + ". " + cap(about(what)) + ". I'm done letting it go.";
            case AMBUSH -> "Remember me? " + cap(about(what)) + ". Now it's my turn.";
            case RECONCILIATION -> "Hey. About before - I've thought about it. Water under the bridge?";
            case RETURN -> (n.look.scars != 0 ? "See this? " : "") + "Thought you'd seen the last of me, " + name + "? You put me down. I got back up.";
        };
        if (q.family == Family.RETURN) { r.returns++; r.lastReturn = g.state.minutes; r.grievancesAtReturn = r.grievances.size(); earn(r, r.returns == 1 ? "The One Who Came Back" : "Unbreakable"); }
        g.ai.say(n, line);
        g.state.commit("AdversaryEncounter", q.npc, city.me, dark.world.DevCity.CITY, q.id, q.family.name().toLowerCase() + " (active)");
        log(q, "met: " + line);
        if (q.family == Family.AMBUSH) {
            // force needs its own motive: an Enemy with a temper, unarmed or not, squares up; anyone else only talks
            if (standing(q.npc) == Standing.ENEMY && temper(n)) { release(n); g.ai.provoked(n, g.player); r.outcomes.add(stamp() + "\tCame at you: " + what); finish(q, State.COMPLETED, "ambush attempt"); return; }
        }
        open = conversation(q, r, n, gv);
        if (g.ui != null) g.ui.dialog(open);
    }
    private Dialog conversation(Request q, Adversary r, Npc n, Grievance gv) {
        Dialog d = new Dialog(n.name + (r.title().isEmpty() ? "" : " - \"" + r.title() + "\""), "");
        d.npc = n.id; d.standoff = true;
        if (q.family == Family.RECONCILIATION) {
            d.closeChoice("Make peace", () -> { city.relations.nudge(n.id, city.me, 0.08f, "made it up"); r.reconciled = true; earn(r, "Former Rival"); r.outcomes.add(stamp() + "\tMade peace"); g.ai.say(n, "Good. Good."); done(); });
            d.closeChoice("Stay enemies", () -> { city.relations.nudge(n.id, city.me, -0.05f, "turned down a truce"); r.outcomes.add(stamp() + "\tRefused a truce"); g.ai.say(n, "Suit yourself."); done(); });
            return d;
        }
        if (gv != null && !gv.apologised) d.closeChoice("Apologise", () -> {
            // an apology for a specific grievance is accepted once (+5 terms)
            gv.apologised = true; gv.resolved = true;
            city.relations.nudge(n.id, city.me, 0.05f, "accepted an apology");
            r.outcomes.add(stamp() + "\tYou apologised: " + gv.what);
            g.ai.say(n, standing(n.id) == Standing.ENEMY ? "...Words are cheap. But fine." : "...Alright. Noted.");
            done();
        });
        d.closeChoice("Back off", () -> {
            city.relations.nudge(n.id, city.me, -0.04f, "told to back off");
            r.outcomes.add(stamp() + "\tYou stood your ground");
            if (q.family == Family.CONFRONTATION && standing(n.id) == Standing.ENEMY && temper(n)) { release(n); g.ai.provoked(n, g.player); g.ai.say(n, "Make me."); }
            else g.ai.say(n, "This isn't over.");
            done();
        });
        d.closeChoice("Walk away", () -> { r.outcomes.add(stamp() + "\tYou walked away"); g.ai.say(n, q.family == Family.RECOGNITION ? "That's right. Keep walking." : "Coward."); done(); });
        return d;
    }
    private void done() { open = null; }
    public static String about(String what) {
        String w = what.toLowerCase();
        if (w.startsWith("put down by you")) return "you put me in the ground and walked off";
        if (w.contains("gunpoint")) return "you stuck a gun in my face";
        if (w.contains("provoked")) return "you got in my face";
        if (w.contains("antagoniz")) return "you mouthed off at me";
        if (w.contains("assault") || w.contains("hurt")) return "you laid hands on me";
        if (w.contains("theft") || w.contains("robbed")) return "you robbed me";
        return "what you did";
    }
    public static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }
    private String stamp() { return g.state.clockText(); }

    /** Stands down the encounter under way (its adversary back to their day; the grudge stays). */
    public void cancelCurrent(String why) { if (current != null) finish(current, State.CANCELLED, why); }
    private void release(Npc n) { if (n.duty != null && n.duty.kind == Duty.Kind.ADVERSARY) { n.duty = null; n.nextThink = 0; } }
    private void finish(Request q, State how, String why) {
        if (g.actor(q.npc) instanceof Npc n) release(n);
        if (open != null && g.ui != null && g.ui.dialogIs(open)) g.ui.closeDialog();
        open = null;
        end(q, how, why);
        current = null;
        queue.remove(q);
    }
    private void end(Request q, State how, String why) {
        q.state = how; q.reason = why;
        switch (how) { case COMPLETED -> completed++; case INTERRUPTED -> interrupted++; case CANCELLED -> cancelled++; default -> {} }
        log(q, how.name().toLowerCase() + ": " + why);
        if (how == State.COMPLETED && adversaries.get(q.npc) instanceof Adversary r && r.outcomes.size() > 12) r.outcomes.remove(0);
    }
    private void log(Request q, String s) { log.add(g.state.clockText() + " #" + q.id + " " + g.nameOf(q.npc) + " " + q.family.name().toLowerCase() + ": " + s); if (log.size() > 200) log.remove(0); }

    /** What the player sees for themselves: a known adversary in sight is "last seen" here and now; scars seen are noted. */
    void sightings() {
        for (Adversary r : adversaries.values()) {
            if (!r.known || !(g.actor(r.npc) instanceof Npc n) || !n.loaded) continue;
            if (n.distTo(g.player) > 30) continue;
            r.seenAt = g.state.minutes; r.seenX = n.x; r.seenZ = n.z;
            r.seenWhere = Enforcement.districtName(Enforcement.district(n.x, n.z));
            r.scarsSeen = n.look.scars;
        }
    }
    /** The scars a player has seen, said plainly. */
    public static String scars(int bits) {
        List<String> l = new ArrayList<>();
        if ((bits & 1) != 0) l.add("a scar through the brow");
        if ((bits & 2) != 0) l.add("a scar across the cheek");
        if ((bits & 4) != 0) l.add("a nicked chin");
        return String.join(", ", l);
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> rs = new ArrayList<>();
        for (Adversary r : adversaries.values()) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("npc", r.npc); d.put("since", r.since);
            List<Object> gs = new ArrayList<>(); for (Grievance gv : r.grievances) gs.add(List.of(gv.id, gv.minutes, gv.what, gv.resolved, gv.apologised));
            d.put("grievances", gs);
            d.put("titles", new ArrayList<>(r.titles)); d.put("outcomes", new ArrayList<>(r.outcomes));
            d.put("nums", List.of(r.defeats, r.returns, r.encounters, r.defeatedAt, r.recoveredAt, r.lastReturn, r.grievancesAtReturn));
            d.put("cause", r.defeatCause);
            d.put("known", r.known); d.put("reconciled", r.reconciled); d.put("scarsSeen", r.scarsSeen);
            d.put("seen", List.of(r.seenX, r.seenZ, r.seenAt)); d.put("seenWhere", r.seenWhere);
            rs.add(d);
        }
        m.put("adversaries", rs);
        List<Object> qs = new ArrayList<>();
        for (Request q : queue) if (q.pending() && q != current) qs.add(List.of(q.id, q.npc, q.family.name(), q.made));
        m.put("queue", qs);
        List<Object> ms = new ArrayList<>(); for (Major x : majors) ms.add(List.of(x.npc(), x.family().name(), x.minutes()));
        m.put("majors", ms);
        m.put("ids", List.of(nextId, nextGrievance));
        // an encounter under way is not saved as under way: its request goes back to the queue, the adversary to their day
        if (current != null) qs.add(List.of(current.id, current.npc, current.family.name(), current.made));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        adversaries.clear(); queue.clear(); majors.clear(); current = null; open = null;
        for (Object o : (List<Object>) m.getOrDefault("adversaries", m.getOrDefault("rivals", List.of()))) {
            Map<String, Object> d = (Map<String, Object>) o;
            Adversary r = new Adversary(Data.lng(d, "npc", 0), Data.num(d, "since", 0));
            for (Object go : (List<Object>) d.getOrDefault("grievances", List.of())) {
                List<Object> l = (List<Object>) go;
                Grievance gv = new Grievance(((Number) l.get(0)).longValue(), ((Number) l.get(1)).doubleValue(), String.valueOf(l.get(2)));
                gv.resolved = (Boolean) l.get(3); gv.apologised = (Boolean) l.get(4);
                r.grievances.add(gv);
            }
            for (Object t : (List<Object>) d.getOrDefault("titles", List.of())) r.titles.add(String.valueOf(t));
            for (Object t : (List<Object>) d.getOrDefault("outcomes", List.of())) r.outcomes.add(String.valueOf(t));
            List<Object> nums = (List<Object>) d.getOrDefault("nums", List.of(0, 0, 0, -1, -1, -1, -1));
            r.defeats = ((Number) nums.get(0)).intValue(); r.returns = ((Number) nums.get(1)).intValue(); r.encounters = ((Number) nums.get(2)).intValue();
            r.defeatedAt = ((Number) nums.get(3)).doubleValue(); r.recoveredAt = ((Number) nums.get(4)).doubleValue(); r.lastReturn = ((Number) nums.get(5)).doubleValue(); r.grievancesAtReturn = ((Number) nums.get(6)).intValue();
            r.defeatCause = Data.str(d, "cause", "");
            r.known = Data.bool(d, "known", false); r.reconciled = Data.bool(d, "reconciled", false); r.scarsSeen = (int) Data.lng(d, "scarsSeen", 0);
            List<Object> seen = (List<Object>) d.getOrDefault("seen", List.of(0, 0, -1));
            r.seenX = ((Number) seen.get(0)).floatValue(); r.seenZ = ((Number) seen.get(1)).floatValue(); r.seenAt = ((Number) seen.get(2)).doubleValue();
            r.seenWhere = Data.str(d, "seenWhere", "");
            adversaries.put(r.npc, r);
        }
        for (Object o : (List<Object>) m.getOrDefault("queue", List.of())) {
            List<Object> l = (List<Object>) o;
            Request q = new Request(((Number) l.get(0)).longValue(), ((Number) l.get(1)).longValue(), Family.valueOf(String.valueOf(l.get(2))), ((Number) l.get(3)).doubleValue());
            q.state = State.QUEUED; queue.add(q);
        }
        for (Object o : (List<Object>) m.getOrDefault("majors", List.of())) {
            List<Object> l = (List<Object>) o;
            // the active-seconds clock does not survive a load; the world-minute cooldowns do
            majors.add(new Major(((Number) l.get(0)).longValue(), Family.valueOf(String.valueOf(l.get(1))), ((Number) l.get(2)).doubleValue(), -1e9));
        }
        List<Object> ids = (List<Object>) m.getOrDefault("ids", List.of(1, 1));
        nextId = ((Number) ids.get(0)).longValue(); nextGrievance = ((Number) ids.get(1)).longValue();
        for (Npc n : g.npcs) if (n.duty != null && n.duty.kind == Duty.Kind.ADVERSARY) n.duty = null;
        lastHour = Long.MIN_VALUE;
    }
}
