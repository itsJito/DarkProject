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
    public enum Family { RECOGNITION, ESCALATION, CONFRONTATION, AMBUSH, RECONCILIATION, RETURN, RECRUITMENT, BETRAYAL, RESCUE, LEADERSHIP, AFTERMATH;
        /** Not everybody who comes looking for you is coming to complain. */
        public boolean sour() { return ordinal() <= AMBUSH.ordinal() || this == RETURN || this == BETRAYAL; } }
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
        /** How big a deal he's become (0..100) and when something last happened to make him one. */
        public float weight; public double weighedAt = -1;
        /** You kept him alive and he hasn't paid that back. When he last walked with you. Running from you since, and when that last counted. */
        public boolean owes; public double leftAt = -1, ranAt = -1e9; double ran = -1;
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
    /** Something that happened, and somebody who'll come and see you about it. why picks the words, what and who go in them. */
    public record Chance(long npc, Family family, double minutes, String why, String what, String who) {}
    public final Map<Long, Chance> chances = new LinkedHashMap<>();
    /** Theirs with each other. */
    public final Feuds feuds;
    /** Whoever somebody's keeping off you, and since when. */
    private Npc foe; private double foeAt;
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

    public Adversaries(Rpg g, City city) { this.g = g; this.city = city; feuds = new Feuds(g, city); }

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
        weigh(r, BEATEN); r.defeats++; r.defeatedAt = g.state.minutes; r.recoveredAt = -1; r.defeatCause = cause;
        city.relations.nudge(n.id, city.me, -0.3f, "put down by you (" + cause + ")");
        if (r.defeats == 2) earn(r, "Twice Beaten");
        // a request still waiting for them is void: they are in no state to come
        for (Request q : queue) if (q.npc == n.id && q.pending()) end(q, State.CANCELLED, "defeated");
        dirty = true;
    }
    /** What each kind of history is worth. Getting away's worth a bit, getting beat more, and nothing weighs like being sold out. */
    static final float GOT_AWAY = 10, SAVED = 30, SOLD_OUT = 40, BEATEN = 15, BEAT_YOU = 20, MADE_UP = 25, OPEN_FLOOR = 20, FADE = 2; static final double KEEPS = 7 * DAY;
    private void weigh(Adversary r, float add) { r.weight = Math.min(100, significance(r) + add); r.weighedAt = g.state.minutes; }
    /** Good for a week, then it goes a couple of points a day. An open grudge never drops under twenty. */
    public float significance(Adversary r) {
        float w = r.weight - (r.weighedAt < 0 ? 0 : (float) (Math.max(0, g.state.minutes - r.weighedAt - KEEPS) / DAY) * FADE);
        return Math.clamp(w, r.open() != null ? OPEN_FLOOR : 0, 100);
    }
    /** He put you down. He's going to be telling that one for years. */
    public void won(long npc) {
        if (!(g.actor(npc) instanceof Npc n) || n.watch() || n.soldier || !adversaries.containsKey(npc) && !rpg.ai.AiSystem.crook(n)) return;
        Adversary r = adversaries.computeIfAbsent(npc, k -> new Adversary(k, g.state.minutes)); weigh(r, BEAT_YOU); r.outcomes.add(stamp() + "\tPut you down"); dirty = true;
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
    private Adversary file(long npc) { return adversaries.computeIfAbsent(npc, k -> new Adversary(k, g.state.minutes)); }
    private void chance(long npc, Family f, String why, String what, String who) { if (npc == city.me || !(g.actor(npc) instanceof Npc n) || n.watch() || n.soldier) return; file(npc); chances.put(npc, new Chance(npc, f, g.state.minutes, why, what, who)); dirty = true; }
    /** You got him off the pavement. He owes you one, and tomorrow he'll ask if you need anybody. */
    public void saved(Npc n) { Adversary r = file(n.id); if (r.defeatedAt >= 0 && g.state.minutes - r.defeatedAt < DAY) return;   // you put him there. Patching up your own work doesn't make you a hero
        weigh(r, SAVED); r.owes = true; for (Grievance x : r.grievances) x.resolved = true; r.outcomes.add(stamp() + "\tYou saved them"); city.klasp.social.of(n).introduced = true; chance(n.id, Family.RECRUITMENT, "saved", "", ""); }
    /** He stopped walking with you. Over money, he'll say so to your face. */
    public void walked(Npc n, String why) { if (why.equals("crime")) file(n.id).leftAt = g.state.minutes; else if (why.equals("unpaid")) { file(n.id).leftAt = g.state.minutes; chance(n.id, Family.BETRAYAL, "unpaid", "you owe me money", ""); } }
    /** You hit your own guy. Classy. */
    public void turned(Npc n) { weigh(file(n.id), SOLD_OUT); chance(n.id, Family.BETRAYAL, "hurt", "you hit me", ""); }
    /** Somebody's been to the police about you. Only stings from a friend. */
    public void told(rpg.actor.Actor by) {
        if (!(by instanceof Npc n) || n.watch() || n.soldier || chances.get(n.id) instanceof Chance c && c.why.equals("told")) return; Adversary r = adversaries.get(n.id); boolean yours = r != null && r.leftAt >= 0 && g.state.minutes - r.leftAt < 3 * DAY; if (!yours && city.relations.of(n.id, city.me) < Crew.FRIEND) return;
        r = file(n.id); weigh(r, SOLD_OUT); r.owes = false; r.outcomes.add(stamp() + "\tWent to the police about you"); chance(n.id, Family.BETRAYAL, "told", "I told them", "");
    }
    /** New chair, new behind in it. He only comes to see you if you're his problem. */
    public void newBoss(dark.role.Roles.Org org, long was, long best) {
        if (best == 0 || was == 0 || best == city.me || was == city.me) return; Adversary old = adversaries.get(was), him = adversaries.get(best); String who = g.nameOf(was); Grievance gv = him == null ? null : him.open();
        String why = org.members.contains(city.me) ? "ours" : old != null && old.defeatedAt >= 0 && g.state.minutes - old.defeatedAt < DAY ? "yourwork" : gv != null ? "grudge" : null; if (why != null) chance(best, Family.LEADERSHIP, why, gv == null ? "" : about(gv.what), who);
    }
    /** Hoodie's crews swap a building. The ones who lost it know exactly who walked in. */
    public void takeover(String place, dark.role.Roles.Role to, dark.role.Roles.Role from, List<Npc> won, List<Long> lost) {
        int k = 0; for (long id : lost) if (k < 2 && k < won.size() && g.actor(id) instanceof Npc n && n.alive) { city.relations.nudge(id, won.get(k).id, -.2f, "took " + place); feuds.wrong(id, won.get(k).id, "turf", "you took " + place, 15); k++; }
        var mine = city.roles.org(city.me); if (mine == null || mine.template != to && mine.template != from) return;
        for (long id : lost) if (id != city.me && g.actor(id) instanceof Npc n && n.alive && !city.recovery.isDowned(n) && !g.law.inCustody(n)) { chance(id, Family.AFTERMATH, mine.template == to ? "ours" : "lost", "you took " + place, place); return; }
    }
    /** Ran from you and made it. That's a story he tells. Once an hour, tops. */
    private void escapes() {
        for (Adversary r : adversaries.values()) {
            if (!(g.actor(r.npc) instanceof Npc n)) continue; if (!n.alive || city.recovery.isDowned(n) || g.law.inCustody(n)) { r.ran = -1; continue; }
            boolean runs = n.goal == rpg.ai.Brain.Goal.FLEE || n.goal == rpg.ai.Brain.Goal.HIDE; if (runs && r.open() != null && n.cs.lastAttacker == city.me && g.time - n.cs.lastHurt < 30) r.ran = g.time;
            if (r.ran < 0) continue; if (g.time - r.ran > 60) { r.ran = -1; continue; }
            if (n.distTo(g.player) > 30 && g.state.minutes - r.ranAt > 60) { r.ran = -1; r.ranAt = g.state.minutes; weigh(r, GOT_AWAY); r.outcomes.add(stamp() + "\tGot away from you"); }
        }
    }
    /** Somebody's on you, and somebody who owes you can see it. */
    private void rescue() {
        var p = g.player; if (!p.alive || g.notarget() || g.time - p.cs.lastHurt > 4 || current != null && current.family == Family.RESCUE || !(g.actor(p.cs.lastAttacker) instanceof Npc e) || !e.alive || e.watch() || e.soldier || g.law.inCustody(p)) return;
        Major last = majors.isEmpty() ? null : majors.getLast(); if (last != null && g.time - last.time() < GLOBAL_COOLDOWN) return; int today = 0; for (Major m : majors) if (Math.floor(m.minutes() / DAY) == Math.floor(g.state.minutes / DAY)) today++; if (today >= PER_DAY) return;
        Npc best = null; float near = 40; for (Adversary r : adversaries.values()) if (r.owes && g.actor(r.npc) instanceof Npc n && n != e && n.loaded && n.alive && n.distTo(p) < near && !city.recovery.isDowned(n) && !g.law.inCustody(n) && n.companionOf == 0 && n.duty == null && n.fightTarget == 0 && n.ragdoll == 0 && n.hp > n.maxHp() * .5f && (n.distTo(p) < 12 || g.ai.canSee(n, p))) { best = n; near = n.distTo(p); }
        if (best == null) return; if (current != null) finish(current, State.INTERRUPTED, "danger"); Adversary r = adversaries.get(best.id); r.owes = false; weigh(r, SAVED); r.encounters++;
        Request q = new Request(nextId++, best.id, Family.RESCUE, g.state.minutes); q.state = State.ACTIVE; queue.add(q); current = q; activated++; foe = e; foeAt = g.time; majors.add(new Major(best.id, Family.RESCUE, g.state.minutes, g.time)); if (majors.size() > 64) majors.removeFirst();
        String l = say(Family.RESCUE, best, "saved", "", ""); if (l == null) l = "Get off them!"; best.fearOf = 0; g.ai.say(best, l); looks(Family.RESCUE, best); g.ai.provoked(best, e); r.outcomes.add(stamp() + "\tCame to help you"); g.state.commit("AdversaryEncounter", best.id, city.me, dark.world.DevCity.CITY, q.id, "rescue (active)"); log(q, "met: " + l);
    }
    private String say(Family f, Npc n, String why, String what, String who) { return city.banter.line("rival." + f.name().toLowerCase(java.util.Locale.ROOT), n, city.banter.facts(n, g.player).with("why", why).with("what", cap(what)).with("who", who).with("place", who), true); }
    private void earn(Adversary r, String title) { if (!r.titles.contains(title)) r.titles.add(title); }

    // ------------------------------------------------------------------ the director
    public void update(float dt) {
        long hour = (long) Math.floor(g.state.minutes / 60);
        if (hour != lastHour || dirty) { lastHour = hour; dirty = false; evaluate(); }
        if (current != null) step();
        if ((g.state.tick & 31) == 0) { sightings(); escapes(); } if ((g.state.tick & 15) == 0) rescue(); feuds.update();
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
            Family f = family(r); Request had = null; for (Request q : queue) if (q.npc == r.npc && q.pending()) had = q;
            if (had != null) { if (had == current || f == null || had.family == f || !chances.containsKey(r.npc)) continue; end(had, State.CANCELLED, "something bigger came up"); }
            if (f != null) request(r.npc, f);
        }
        if (current == null) activate();
    }

    /** What this grudge calls for now, if anything. */
    Family family(Adversary r) {
        if (!(g.actor(r.npc) instanceof Npc n) || !n.alive) return null;
        Standing s = standing(r.npc);
        if (chances.get(r.npc) instanceof Chance h) {
            double age = g.state.minutes - h.minutes; if (age > (h.family == Family.RECRUITMENT ? 7 : 3) * DAY) chances.remove(r.npc);
            else if (h.family != Family.RECRUITMENT || age >= DAY / 2) return h.family;   // he sleeps on it first
        }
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
        if (q.family == Family.RECRUITMENT && city.crew.no(n) != null) return "can't join you now";
        return null;
    }
    float opportunity(Npc n) { float d = n.distTo(g.player); return d <= NEAR ? 1 : d <= FAR ? 0.5f : 0; }
    /** .40 significance + .25 relevance + .20 opportunity + .15 variety, each in [0, 1]. */
    float score(Request q) {
        Adversary r = adversaries.get(q.npc);
        if (r == null || !(g.actor(q.npc) instanceof Npc n)) return 0;
        float sig = significance(r) / 100;
        float rel = r.open() != null ? 1 : r.grievances.stream().anyMatch(gv -> g.state.minutes - gv.minutes < 7 * DAY) ? 0.5f : 0;
        if (q.family == Family.RETURN || q.family.ordinal() >= Family.RECONCILIATION.ordinal()) rel = Math.max(rel, 1);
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
        if (q.family == Family.RESCUE) { if (foe == null || !foe.alive || g.time - foeAt > 45 || g.time - foeAt > 3 && n.fightTarget == 0) { foe = null; finish(q, State.COMPLETED, "got them off you"); } return; }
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
        if (!r.known && q.family.sour()) { r.known = true; city.notices.post("New enemy: " + n.name); }
        r.scarsSeen = n.look.scars;
        // they know the face; the name only if they ever had it
        String known = city.reportName(n, city.me);
        String name = known == null ? "pal" : known;
        Chance ch = chances.get(q.npc); if (ch != null && ch.family == q.family) chances.remove(q.npc); else ch = null;
        String line = ch != null ? say(q.family, n, ch.why, ch.what, ch.who) : say(q.family, n, tag(what), about(what), ""); if (line == null) line = switch (q.family) {
            case RECOGNITION -> "You. I know you - " + about(what) + ". I haven't forgotten.";
            case ESCALATION -> "Look who it is. Still walking around like " + about(what) + " never happened?";
            case CONFRONTATION -> "We need to settle this, " + name + ". " + cap(about(what)) + ". I'm done letting it go.";
            case AMBUSH -> "Remember me? " + cap(about(what)) + ". Now it's my turn.";
            case RECONCILIATION -> "Hey. About before - I've thought about it. Water under the bridge?";
            case RETURN -> (n.look.scars != 0 ? "See this? " : "") + "Thought you'd seen the last of me, " + name + "? You put me down. I got back up.";
            default -> "We need to talk.";
        };
        if (q.family == Family.RETURN) { r.returns++; r.lastReturn = g.state.minutes; r.grievancesAtReturn = r.grievances.size(); earn(r, r.returns == 1 ? "The One Who Came Back" : "Unbreakable"); }
        g.ai.say(n, line); looks(q.family, n);
        g.state.commit("AdversaryEncounter", q.npc, city.me, dark.world.DevCity.CITY, q.id, q.family.name().toLowerCase() + " (active)");
        log(q, "met: " + line);
        if (q.family == Family.AMBUSH) {
            // force needs its own motive: an Enemy with a temper, unarmed or not, squares up; anyone else only talks
            if (standing(q.npc) == Standing.ENEMY && temper(n)) { release(n); g.ai.provoked(n, g.player); r.outcomes.add(stamp() + "\tCame at you: " + what); finish(q, State.COMPLETED, "ambush attempt"); return; }
        }
        open = q.family.ordinal() >= Family.RECRUITMENT.ordinal() ? word(q, r, n, ch) : conversation(q, r, n, gv);
        if (g.ui != null) g.ui.dialog(open);
    }
    /** The first three seconds with the sound off. Hoodie: no two of these the same, or you can't tell a guy who wants a job from a guy who wants your teeth. */
    private void looks(Family f, Npc n) {
        var m = switch (f) { case RECOGNITION -> rpg.render.Faces.Mood.SURPRISED; case ESCALATION, LEADERSHIP -> rpg.render.Faces.Mood.SMUG; case CONFRONTATION, AMBUSH -> rpg.render.Faces.Mood.FURIOUS; case RECONCILIATION -> rpg.render.Faces.Mood.EMBARRASSED; case RECRUITMENT -> rpg.render.Faces.Mood.HAPPY; case BETRAYAL, AFTERMATH -> rpg.render.Faces.Mood.SAD; default -> rpg.render.Faces.Mood.DETERMINED; };
        var how = switch (f) { case RECOGNITION -> Npc.Reply.POINT; case ESCALATION -> Npc.Reply.WAVEOFF; case CONFRONTATION -> Npc.Reply.ARGUE; case RECONCILIATION -> Npc.Reply.SHRUG; case RETURN -> Npc.Reply.CLAP; case RECRUITMENT -> Npc.Reply.WAVE; case BETRAYAL -> Npc.Reply.BACKOFF; case LEADERSHIP -> Npc.Reply.NOD; case AFTERMATH -> Npc.Reply.SHAKE; default -> null; };
        rpg.render.Faces.react(g, n, m, 6); if (how != null) { n.reply = how; n.replyAt = g.time + .15; }   // the ambush and the rescue don't wave, they run
    }
    /** What you say to the ones who didn't come to complain, or came to complain about something bigger. */
    private Dialog word(Request q, Adversary r, Npc n, Chance ch) {
        Dialog d = new Dialog(n.name + (r.title().isEmpty() ? "" : " - \"" + r.title() + "\""), ""); d.npc = n.id; d.standoff = true; String why = ch == null ? "" : ch.why;
        switch (q.family) {
            case RECRUITMENT -> {
                long price = city.crew.price(n); d.closeChoice(price > 0 ? "Hire, $" + price : "Come along", () -> { release(n); String no = city.crew.no(n); if (no == null && city.crew.join(n)) { weigh(r, MADE_UP); earn(r, "Right Hand"); r.outcomes.add(stamp() + "\tJoined you"); g.ai.say(n, g.ai.fresh(n, "Okay. Lead the way.", "Good. I hated my evening plans.")); } else g.ai.say(n, no == null ? "You can't pay me? Then it's a nice idea." : no); done(); });
                d.closeChoice("Not now", () -> { r.outcomes.add(stamp() + "\tYou turned them down"); g.ai.say(n, g.ai.fresh(n, "Fair enough. You know where I am.", "No problem. I'll go back to my soup.")); done(); });
            }
            case BETRAYAL -> {
                if (city.crew.owed(n) > 0) d.closeChoice("Pay $" + city.crew.owed(n), () -> { if (city.crew.settle(n)) { city.relations.nudge(n.id, city.me, .1f, "paid what you owed"); r.outcomes.add(stamp() + "\tYou paid up"); g.ai.say(n, "Huh. Okay. We're square."); } else g.ai.say(n, "With what? Moths?"); done(); });
                else d.closeChoice(why.equals("told") ? "Forgive" : "Apologise", () -> { city.relations.nudge(n.id, city.me, .05f, why.equals("told") ? "you let it go" : "accepted an apology"); for (Grievance x : r.grievances) x.resolved = true; r.outcomes.add(stamp() + (why.equals("told") ? "\tYou let it go" : "\tYou apologised")); g.ai.say(n, g.ai.fresh(n, "...I didn't expect that.", "...Fine. Don't make it weird.")); done(); });
                d.closeChoice("We're done", () -> { city.relations.nudge(n.id, city.me, -.1f, "cut them off"); r.outcomes.add(stamp() + "\tYou cut them off"); g.ai.say(n, "Yeah. We are."); done(); });
            }
            case LEADERSHIP -> {
                d.closeChoice("Respect", () -> { city.relations.nudge(n.id, city.me, .06f, "showed respect"); r.outcomes.add(stamp() + "\tYou paid your respects"); g.ai.say(n, g.ai.fresh(n, "Good. See? Easy.", "I like you. Today.")); done(); });
                d.closeChoice("We'll see", () -> { city.relations.nudge(n.id, city.me, -.06f, "no respect for the new boss"); r.outcomes.add(stamp() + "\tYou weren't impressed"); g.ai.say(n, "Yes. We will."); done(); });
            }
            default -> {
                boolean lost = why.equals("lost"); d.closeChoice(lost ? "We'll get it back" : "Walk away", () -> { if (lost) city.relations.nudge(n.id, city.me, .05f, "stood by them"); r.outcomes.add(stamp() + (lost ? "\tYou promised to get it back" : "\tYou walked away")); g.ai.say(n, lost ? "Good. Bring chairs." : "That's what I thought."); done(); });
                d.closeChoice(lost ? "Not my problem" : "Come take it", () -> { city.relations.nudge(n.id, city.me, lost ? -.08f : -.12f, lost ? "didn't care" : "rubbed it in"); r.outcomes.add(stamp() + (lost ? "\tYou didn't care" : "\tYou rubbed it in")); g.ai.say(n, lost ? "I'll remember that." : "Oh, we will."); done(); });
            }
        }
        return d;
    }
    private Dialog conversation(Request q, Adversary r, Npc n, Grievance gv) {
        Dialog d = new Dialog(n.name + (r.title().isEmpty() ? "" : " - \"" + r.title() + "\""), "");
        d.npc = n.id; d.standoff = true;
        if (q.family == Family.RECONCILIATION) {
            d.closeChoice("Make peace", () -> { city.relations.nudge(n.id, city.me, 0.08f, "made it up"); r.reconciled = true; weigh(r, MADE_UP); chance(n.id, Family.RECRUITMENT, "peace", "", ""); earn(r, "Former Rival"); r.outcomes.add(stamp() + "\tMade peace"); g.ai.say(n, "Good. Good."); done(); });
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
    /** Which pile of lines that goes in. */
    public static String tag(String what) {
        String w = what.toLowerCase(java.util.Locale.ROOT); return w.startsWith("put down by") || w.contains("fistfight") || w.contains("assault") || w.contains("hurt") ? "beat" : w.contains("gunpoint") ? "gun" : w.contains("theft") || w.contains("rob") || w.contains("mug") ? "robbed" : w.contains("provoked") || w.contains("antagoniz") || w.contains("a row") ? "lip" : "other";
    }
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
            d.put("cause", r.defeatCause); d.put("weight", List.of(r.weight, r.weighedAt)); d.put("owes", r.owes); d.put("left", List.of(r.leftAt, r.ranAt));
            d.put("known", r.known); d.put("reconciled", r.reconciled); d.put("scarsSeen", r.scarsSeen);
            d.put("seen", List.of(r.seenX, r.seenZ, r.seenAt)); d.put("seenWhere", r.seenWhere);
            rs.add(d);
        }
        m.put("adversaries", rs); m.put("feuds", feuds.save()); List<Object> cs = new ArrayList<>(); for (Chance h : chances.values()) cs.add(List.of(h.npc, h.family.name(), h.minutes, h.why, h.what, h.who)); m.put("chances", cs);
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
        adversaries.clear(); queue.clear(); majors.clear(); chances.clear(); current = null; open = null; foe = null; feuds.load(m.get("feuds"));
        for (Object o : (List<Object>) m.getOrDefault("chances", List.of())) { List<Object> l = (List<Object>) o; long id = ((Number) l.get(0)).longValue(); chances.put(id, new Chance(id, Family.valueOf(String.valueOf(l.get(1))), ((Number) l.get(2)).doubleValue(), String.valueOf(l.get(3)), String.valueOf(l.get(4)), String.valueOf(l.get(5)))); }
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
            List<Object> we = (List<Object>) d.getOrDefault("weight", List.of(0, -1)); r.weight = ((Number) we.get(0)).floatValue(); r.weighedAt = ((Number) we.get(1)).doubleValue(); r.owes = Data.bool(d, "owes", false); List<Object> le = (List<Object>) d.getOrDefault("left", List.of(-1, -1e9)); r.leftAt = ((Number) le.get(0)).doubleValue(); r.ranAt = ((Number) le.get(1)).doubleValue();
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
