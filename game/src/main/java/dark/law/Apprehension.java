package dark.law;

import dark.City;
import dark.Data;
import dark.klasp.Social;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.world.Places;

/**
 * The police going after residents (gamefixes: the police AI goes after NPCs as well). The case side is already shared
 * with the player's: a resident's crime is reported by whoever saw it - a witness, an officer, a camera - and the same
 * Enforcement record links them to it, stages them (person of interest, suspect, confirmed) and issues the same
 * warrants. This is the response: once a resident is a suspect, officers are sent the way they are sent for the
 * player - to where the suspect was last placed, never to where the simulation privately knows they are.
 *
 * <ol>
 * <li><b>Seek</b>: one patrol officer (two for a serious case) goes to the last known position and looks round. Nobody
 * there: the suspect's address is checked next. Still nobody: the case lapses for a while (the warrant stands), and
 * every officer on patrol keeps an eye out - a wanted resident seen by any free officer within recognising distance is
 * contact, wherever it happens.</li>
 * <li><b>Contact</b>: "Police! Stay where you are!" - the suspect answers by temperament, by what they did, by whether
 * they are armed and what they are: they give up, run, or fight.</li>
 * <li><b>Surrender</b>: they stand still; the officer walks up and arrests them. <b>Run</b>: the officers chase where
 * they see them and search where they last saw them; caught within arm's reach, or worn out, they are arrested; lost for
 * long enough, the case goes back to seeking. <b>Fight</b>: a fight with the police until they are beaten down far
 * enough to give up.</li>
 * <li><b>Custody</b>: the same arrest the player gets (Law.arrest: held possessions, stolen goods back to their owners),
 * the obligations served, the warrant in custody, cash a robbery took returned to the victim; on release the cases they
 * served stand down as the player's do.</li>
 * </ol>
 * Far from the player, where nobody is simulated closely, a case is settled in the abstract over time with the same odds.
 */
public final class Apprehension {
    public enum Step { SEEK, CONTACT, SURRENDER, FLEE, FIGHT, LAPSED }

    public final class Case {
        public final long suspect;
        public long incident;
        public Step step = Step.SEEK;
        public final List<Long> officers = new ArrayList<>();
        public float lastX, lastZ;
        public double seenAt = -1, seenMinutes = -1, stepAt, arrivedAt = -1, lapsedUntil = -1, openedMinutes;
        public boolean homeChecked, allUnits, dogAsked;
        /** The area search round the last known position (serious cases): which ring, and when it began (-1: none). */
        public int ring; public double ringAt = -1;
        public String answer = "", lastSaid = "";
        /** Which way they were going, last anybody on the case saw. */
        float headX, headZ; Long cutter; public int cutOffs, tips; public final Set<Long> winded = new LinkedHashSet<>();
        /** Who on the street has seen them since: x, z, heading, when. They don't volunteer it. Somebody has to ask. */
        final Map<Long, double[]> passersBy = new LinkedHashMap<>(); double lookedAt = -1;
        Case(long suspect) { this.suspect = suspect; }
    }

    private final Rpg g;
    private final City city;
    public final Map<Long, Case> cases = new LinkedHashMap<>();
    /** Residents in custody on a case of theirs (their release stands the cases down). */
    final Set<Long> held = new LinkedHashSet<>();
    public int contacts, arrests, escapes, fights, surrenders, abstractArrests, recognitions;
    public final List<String> log = new ArrayList<>();
    private double next;
    final float recognise, catchReach, abstractMinutes;

    public Apprehension(Rpg g, City city) {
        this.g = g; this.city = city;
        var cfg = Data.obj("apprehension");
        recognise = (float) Data.num(cfg, "recognise", 18);
        catchReach = (float) Data.num(cfg, "catchReach", 1.6);
        abstractMinutes = (float) Data.num(cfg, "abstractMinutes", 45);
    }
    private Enforcement e() { return city.enforcement; }

    /** A resident suspect who has given up to the police and is waiting to be cuffed: no longer a threat to anyone. */
    /** Since when they've been giving up, or -1. */
    public double quitAt(long who) { Case c = cases.get(who); return c != null && c.step == Step.SURRENDER ? c.stepAt : -1; }
    public boolean surrendered(long who) { Case c = cases.get(who); return c != null && c.step == Step.SURRENDER; }
    public boolean resisting(long who) { Case c = cases.get(who); return c != null && (c.step == Step.FLEE || c.step == Step.FIGHT); }
    public String state(long who) {
        Case c = cases.get(who);
        if (c == null) return held.contains(who) ? "in custody" : "";
        return switch (c.step) {
            case SEEK -> c.homeChecked ? "officers checking the address" : "officers searching the last known position";
            case CONTACT -> "officers in contact";
            case SURRENDER -> "surrendering";
            case FLEE -> "fleeing the police";
            case FIGHT -> "fighting the police";
            case LAPSED -> "at large (wanted)";
        };
    }
    public String lastSeen(long who) {
        Case c = cases.get(who);
        if (c == null || c.seenMinutes < 0) return null;
        return Enforcement.districtName(Enforcement.district(c.lastX, c.lastZ)) + String.format(" (%.0f, %.0f) at minute %.0f", c.lastX, c.lastZ, c.seenMinutes);
    }

    // ------------------------------------------------------------------ the tick
    public void update(float dt) {
        if (g.time < next) return;
        next = g.time + 0.5;
        released();
        armedInSight();
        described();
        open();
        recognition();
        for (Case c : new ArrayList<>(cases.values())) step(c);
    }

    /**
     * An officer who sees a resident with a gun out who has just been shooting (or is shooting) has seen an armed
     * assault with their own eyes: it goes on the books as observed, whoever the shots were at, and the case opens. The
     * same suspect is not reported again for half a minute.
     */
    void armedInSight() {
        for (Npc s : g.npcs) {
            if (!s.alive || !s.loaded || s.watch() || s.soldier || g.law.inCustody(s) || cases.containsKey(s.id)) continue;
            if (!city.policeArms.firedRecently(s)) continue;
            Double last = armedSeen.get(s.id);
            if (last != null && g.time - last < 30) continue;
            for (Npc o : g.npcs) {
                if (!o.watch() || !o.loaded || o.distTo(s) > 45) continue;
                // seen with the gun, or the one shooting at this officer (the muzzle flash, the rounds coming in), or the
                // one whose round just put this officer down: the last thing they radio
                boolean atMe = s.fightTarget == o.id || s.provokedBy == o.id;
                boolean hitMe = o.cs.lastAttacker == s.id && g.time - o.cs.lastHurt < 1.0;
                // (and as they go down, the last radio names everyone who was shooting at them, not only the one whose round it was)
                boolean lastWords = !o.alive && o.diedAt >= 0 && g.time - o.diedAt < 2 && atMe && o.distTo(s) < 25;
                if (!(o.alive && (!s.sheathed && g.ai.canSee(o, s) && o.distTo(s) <= 40 || atMe && o.distTo(s) < 25) || hitMe || lastWords)) continue;
                armedSeen.put(s.id, g.time);
                if (o.alive) g.ai.say(o, hitMe ? "I'm hit! Shots fired, officer down!" : atMe ? "Shots fired! I'm taking fire!" : "Shots fired! Armed suspect - " + (o.distTo(s) < 15 ? "right here!" : "over there!"));
                g.law.witnessedBy(o, s, "ARMED_ASSAULT", atMe || hitMe ? o.id : 0, 60);
                // on the radio, not a memory to be told later: the department has it now, on the officer's own word
                // (every incident of theirs from the last few minutes: the round that killed the officer is a murder)
                for (var in : new ArrayList<>(e().incidents.values()))
                    if (in.truth() == s.id && g.state.minutes - in.minutes <= 3 && in.pursuit != Enforcement.Pursuit.RESOLVED)
                        e().reportWith(in.id, "officer:" + o.id, s.id, Map.of("appearance", Enforcement.appearanceOf(s)), 0.95f, 1f);
                note(s.name + ": seen armed after shots fired by " + o.name);
                break;
            }
        }
    }
    private final Map<Long, Double> armedSeen = new java.util.HashMap<>();

    /**
     * (gamefixes: witness descriptions are matched against the people officers pass) a live case has a description of
     * someone the police cannot yet name - a face, the clothes - from the people who saw it. An officer who sees a resident
     * who fits it takes a long look: the match goes on the books as its own source, short of certainty (enough to stop and
     * question them, never by itself enough for a warrant), and the stop follows from the case it opens. Changing clothes
     * or covering the face genuinely helps: only what still matches counts.
     */
    void described() {
        for (var in : e().incidents.values()) {
            if (!in.discovered || in.pursuit == Enforcement.Pursuit.RESOLVED || g.state.minutes - in.minutes > 120) continue;
            for (var l : in.links.values()) {
                if (l.cleared || l.stage != Enforcement.Stage.PERSON_OF_INTEREST || l.suspect == city.me || l.desc.isEmpty()) continue;
                if (!(g.actor(l.suspect) instanceof Npc s) || !s.alive || !s.loaded || g.law.inCustody(s) || cases.containsKey(s.id)) continue;
                String face = l.desc.get("appearance"), clothes = l.desc.get("clothing");
                boolean faceFits = face != null && face.equals(Enforcement.appearanceOf(s));
                boolean clothesFit = clothes != null && clothes.equals(rpg.law.Evidence.keyNow(rpg.law.Evidence.Kind.ATTIRE, s));
                if (!faceFits && !clothesFit) continue;
                for (Npc o : g.npcs) {
                    if (!o.watch() || !o.alive || !o.loaded || o.fightTarget != 0 || g.law.inCustody(o) || city.recovery.isDowned(o)) continue;
                    // close enough to make out a face, or the clothes at a little more
                    if (o.distTo(s) > (faceFits ? 14 : 20) || !g.ai.canSee(o, s)) continue;
                    if (!e().reportWith(in.id, "match:" + o.id, s.id, faceFits ? Map.of("appearance", Enforcement.appearanceOf(s)) : Map.of(), faceFits && clothesFit ? 0.6f : 0.5f, 1f)) continue;
                    o.wantYaw = (float) Math.atan2(-(s.x - o.x), -(s.z - o.z));
                    g.ai.say(o, faceFits && clothesFit ? "Hold on - you fit the description. Stay right there." : "You there. Hang on a second.");
                    matches++;
                    note(s.name + ": matched the description from incident " + in.id + " (" + (faceFits ? "face" : "") + (faceFits && clothesFit ? ", " : "") + (clothesFit ? "clothes" : "") + ") by " + o.name);
                    break;
                }
            }
        }
    }
    /** How many description matches officers have made (the checks). */
    public int matches;

    /** New suspects: every resident linked to a live case as a suspect or worse. */
    void open() {
        for (var in : e().incidents.values()) {
            if (!in.discovered || in.pursuit == Enforcement.Pursuit.RESOLVED) continue;
            for (var l : in.links.values()) {
                if (l.suspect == city.me || l.suspect == 0 || l.cleared || l.stage.ordinal() < Enforcement.Stage.SUSPECTED.ordinal()) continue;
                if (!(g.actor(l.suspect) instanceof Npc n) || !n.alive || g.law.inCustody(n) || n.watch()) continue;
                Case c = cases.get(n.id);
                if (c == null) {
                    c = new Case(n.id);
                    c.incident = in.id; c.lastX = in.x; c.lastZ = in.z; c.stepAt = g.time; c.openedMinutes = g.state.minutes;
                    cases.put(n.id, c);
                    note(n.name + ": wanted for " + city.law.offence(in.kind).label() + " (incident " + in.id + ", " + l.stage + "); officers to the last known position");
                    g.state.commit("ResidentPursuit", 0, n.id, DevCity.CITY, in.id, "opened");
                } else if (in.tier > tierOf(c)) c.incident = in.id;
            }
        }
    }
    int tierOf(Case c) { var in = e().incidents.get(c.incident); return in == null ? 1 : Math.max(1, in.tier); }

    /** Any free officer who sees a wanted resident close enough to know them makes contact, wherever it is. */
    void recognition() {
        for (Case c : cases.values()) {
            if (c.step != Step.SEEK && c.step != Step.LAPSED) continue;
            if (!(g.actor(c.suspect) instanceof Npc s) || !s.loaded) continue;
            for (Npc o : g.npcs) {
                if (!free(o) && !c.officers.contains(o.id)) continue;
                if (o.distTo(s) > recognise || !g.ai.canSee(o, s)) continue;
                if (!c.officers.contains(o.id)) { c.officers.add(0, o.id); recognitions++; }
                sighted(c, s);
                contact(c, s, o);
                break;
            }
        }
    }

    void step(Case c) {
        if (!(g.actor(c.suspect) instanceof Npc s)) { close(c, "the suspect is gone"); return; }
        renew(c);
        // brought down, not dead: an officer goes to them, renders first aid and cuffs them where they lie
        if (!s.alive && city.recovery.isDowned(s)) { downed(c, s); return; }
        if (!s.alive) { close(c, "the suspect is dead"); return; }
        if (g.law.inCustody(s)) { close(c, "in custody"); return; }
        // direct cases don't need a reported incident
        if (c.incident != 0 && !live(c)) { close(c, "no live case"); return; }
        // an officer down at the suspect's hand: every unit is sent, wherever they are (no longer a job for whoever is near)
        if (!c.allUnits) for (long id : c.officers) if (g.actor(id) instanceof Npc o && (!o.alive || city.recovery.isDowned(o)) && o.cs.lastAttacker == s.id) {
            c.allUnits = true;
            note(s.name + ": officer down; all units");
            break;
        }
        c.officers.removeIf(id -> !(g.actor(id) instanceof Npc o) || !o.alive || g.law.inCustody(o) || city.recovery.isDowned(o));
        // whoever had them is on the floor: they're the next man's, not nobody's
        if (c.officers.isEmpty()) { Npc next = city.raids.spare(s); if (next != null) c.officers.add(next.id); }
        for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.loaded && o.distTo(s) < 40 && g.ai.canSee(o, s)) sighted(c, s);
        // an active threat in sight is engaged at once: no contact, no commands first (they are shooting people)
        if (activeThreat(s) && c.step != Step.FIGHT && c.seenAt >= 0 && g.time - c.seenAt < 0.5) {
            c.step = Step.FIGHT; c.stepAt = g.time; c.answer = "engaged"; fights++;
            Npc lead = lead(c);
            if (lead != null) radio(lead, "Contact! Engaging the shooter!");
            note(s.name + ": engaged as an active threat");
        }
        // a suspect who was running and turns on an officer (cornered, or a blade swung at the one closing in) is now a
        // fight: the officers answer with the force it calls for, and stop as soon as they give up (never a chase to the death)
        // (any officer fighting them joins the case: the one they swung at may not be the one who made contact)
        for (Npc o : g.npcs) if (o.watch() && o.alive && o.fightTarget == s.id && !c.officers.contains(o.id)) c.officers.add(o.id);
        boolean officer = s.fightTarget != 0 && c.officers.contains(s.fightTarget)
                || s.cs.lastAttacker != 0 && c.officers.contains(s.cs.lastAttacker) && g.time - s.cs.lastHurt < 2;
        for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.fightTarget == s.id) officer = true;
        if (c.step == Step.FLEE && officer) {
            c.step = Step.FIGHT; c.stepAt = g.time; c.answer = "fought"; fights++;
            Npc lead = lead(c);
            if (lead != null && !city.raids.pushing(lead)) radio(lead, "Suspect's fighting! Take them down!");   // on a raid they can all bloody see it
            note(s.name + " turned on the officers");
        }
        switch (c.step) {
            case LAPSED -> {
                if (g.state.minutes >= c.lapsedUntil) { c.step = Step.SEEK; c.stepAt = g.time; c.homeChecked = false; c.arrivedAt = -1; c.ring = 0; c.ringAt = -1; }
                else settleAbstract(c, s);
            }
            case SEEK -> seek(c, s);
            case CONTACT -> { if (g.time - c.stepAt > (city.raids.inThere(s) ? .45 : 1.2)) decide(c, s); else hold(c, s, false); }
            case SURRENDER -> surrender(c, s);
            case FLEE -> chase(c, s);
            case FIGHT -> fight(c, s);
        }
    }
    boolean live(Case c) {
        for (var in : e().incidents.values()) {
            var l = in.links.get(c.suspect);
            if (l != null && !l.cleared && in.pursuit != Enforcement.Pursuit.RESOLVED && l.stage.ordinal() >= Enforcement.Stage.SUSPECTED.ordinal()) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ seek
    /**
     * An active threat (active-shooter doctrine): someone who has been firing a gun, or is on a rampage. There is no
     * stand-off and no talking: the first officers there go straight in and stop them, and every free officer near is
     * sent, rather than one or two answering as for a theft.
     */
    public boolean activeThreat(Npc s) { return s.alive && (s.berserk || city.policeArms.firedRecently(s) && !s.watch()); }
    int wanted(Case c, Npc s) { return c.allUnits || activeThreat(s) || tierOf(c) >= 4 ? ACTIVE_UNITS : tierOf(c) >= 2 ? 2 : 1; }
    /** Rings of the area search: radii (m) out from the last known position, and how long each is worked (s). */
    static final float[] RINGS = {14, 28, 45, 65};
    static final double RING_TIME = 22;
    /** How many officers an active threat draws (the first to arrive go in; the rest contain and back them up). */
    static final int ACTIVE_UNITS = 4;
    /** How far away a free officer is still sent as backup to a fight (m). */
    static final float BACKUP_RANGE = 250;
    void seek(Case c, Npc s) {
        int want = wanted(c, s);
        if (activeThreat(s) && !c.allUnits) {
            c.allUnits = true;
            Npc first = nearestFree(c.lastX, c.lastZ);
            if (first != null) radio(first, "Shots fired! All units, active shooter!");
            note(s.name + ": active threat; all units");
        }
        while (c.officers.size() < want) {
            Npc o = nearestFree(c.lastX, c.lastZ);
            if (o == null) break;
            c.officers.add(o.id);
            radio(o, c.officers.size() == 1 ? "Copy. Heading to the last known location." : "Backing you up.");
        }
        if (c.officers.isEmpty()) { settleAbstract(c, s); return; }
        boolean anyLoaded = false, arrived = true;
        for (long id : c.officers) {
            if (!(g.actor(id) instanceof Npc o)) continue;
            anyLoaded |= o.loaded;
            go(o, c, c.lastX, c.lastZ, tierOf(c) >= 2, "looking for a suspect");
            if (Math.hypot(o.x - c.lastX, o.z - c.lastZ) > 3 && !(o.duty != null && o.duty.arrived())) arrived = false;   // the nearest they can get will do to start looking
        }
        if (!anyLoaded && !s.loaded) { settleAbstract(c, s); return; }
        if (arrived && c.arrivedAt < 0) { if (ask(c)) return; c.arrivedAt = g.time; }
        // a serious case (an armed suspect, a killing, an officer hurt) is not let go at the first empty corner: the
        // officers fan out round the last known position in widening rings, each taking their own sector, and anyone
        // who sets eyes on the suspect makes contact (recognition)
        boolean serious = c.allUnits || tierOf(c) >= 2;
        if (serious && c.arrivedAt >= 0 && g.time - c.arrivedAt > 4 && c.ring < RINGS.length) {
            if (c.ringAt < 0 || g.time - c.ringAt > RING_TIME) {
                if (c.ringAt >= 0) c.ring++;
                c.ringAt = g.time;
                if (c.ring < RINGS.length) {
                    Npc lead = lead(c);
                    if (lead != null) radio(lead, c.ring == 0 ? "No sign. Spread out - search the area." : "Nothing yet. Widen it.");
                    note(g.nameOf(c.suspect) + ": area search, ring " + (c.ring + 1) + " (" + Math.round(RINGS[c.ring]) + " m)");
                }
            }
            // nobody at the last place anyone saw them, and it's serious: get a dog on it
            if (!c.dogAsked && c.incident != 0 && s.loaded) {
                c.dogAsked = true;
                var team = city.k9.deploy(s, c.incident, c.lastX, c.lastZ);
                if (team != null) { c.officers.remove((Long) team.handler); note(s.name + ": a dog sent to track them"); }
            }
            if (c.ring < RINGS.length) {
                int i = 0, n = Math.max(1, c.officers.size());
                for (long id : c.officers) {
                    if (!(g.actor(id) instanceof Npc o)) continue;
                    double a = (i++ + 0.5) * 2 * Math.PI / n + c.ring * 0.6 + Math.sin((g.time - c.ringAt) * 0.12) * 0.9;
                    float[] q = searchPoint(c.lastX + (float) Math.cos(a) * RINGS[c.ring], c.lastZ + (float) Math.sin(a) * RINGS[c.ring]);
                    go(o, c, q[0], q[1], true, "searching the area for a suspect");
                }
                return;
            }
        }
        if (c.arrivedAt >= 0 && g.time - c.arrivedAt > 8) {
            if (!c.homeChecked && s.homeX != 0) {
                c.homeChecked = true; c.lastX = s.homeX; c.lastZ = s.homeZ; c.arrivedAt = -1;
                for (long id : c.officers) if (g.actor(id) instanceof Npc o) radio(o, "Nobody here. Checking the suspect's address.");
                note(g.nameOf(c.suspect) + ": not at the last known position; checking the address");
            } else lapse(c, "not found; the warrant stands");
        }
    }
    /** A standable street point near the one asked for (the search walks streets and yards, not into walls). */
    public float[] searchPoint(float x, float z) {
        for (float r = 0; r <= 6; r += 1.5f) for (int k = 0; k < 8; k++) {
            float px = x + (float) Math.cos(k * Math.PI / 4) * r, pz = z + (float) Math.sin(k * Math.PI / 4) * r;
            if (DevCity.inCity(px, pz) && g.vox.navigation.validPoint(px, DevCity.FLOOR, pz, door -> false)) return new float[]{px, pz};
        }
        return new float[]{x, z};
    }
    void lapse(Case c, String why) {
        c.step = Step.LAPSED; c.lapsedUntil = g.state.minutes + 60; c.stepAt = g.time;
        releaseOfficers(c);
        note(g.nameOf(c.suspect) + ": " + why);
    }
    /** Nobody simulated near the suspect: the case settles over time with the odds the street would give it. */
    void settleAbstract(Case c, Npc s) {
        if (s.loaded || g.state.minutes - c.openedMinutes < abstractMinutes) return;
        c.openedMinutes = g.state.minutes;   // one try per period
        double p = e().incidents.get(c.incident) != null && e().incidents.get(c.incident).links.get(c.suspect).stage == Enforcement.Stage.WARRANT ? 0.6 : 0.35;
        if (g.roll(c.suspect, (long) g.state.minutes) < p) {
            abstractArrests++;
            Npc o = nearestFree(s.x, s.z);
            arrest(c, s, o, "picked up away from the player");
        }
    }

    // ------------------------------------------------------------------ contact and the suspect's answer
    void contact(Case c, Npc s, Npc o) {
        c.step = Step.CONTACT; c.stepAt = g.time; contacts++;
        // Todd: whatever he was in the middle of saying, this comes first. It was getting swallowed, and then people got shot without a word
        o.speechUntil = g.time - 1;
        // everyone already on the case comes to it
        say(o, pick(c, "Freeze!", "Police! Stay where you are!", "Police! Don't move!", "Hands where I can see them!",
                "Hands above your head!", "Police! Let me see both hands!", "Stop right there!", "Police! Can you hear me?",
                "Keep those hands in sight!", "Hold it! Don't reach for anything!"));
        g.state.commit("ResidentContact", o.id, s.id, DevCity.CITY, c.incident, "contact");
        note(s.name + ": contact by " + o.name);
        // Todd: somebody's just screamed POLICE at him. He stops and looks at them, he doesn't go back to fucking work
        if (s.duty == null && s.fightTarget == 0 && !s.reacting) { s.duty = new Duty(Duty.Kind.EVENT, c.incident, s.x, s.z, (float) Math.atan2(-(o.x - s.x), -(o.z - s.z)), false, g.time + 4, "stopped by the police"); s.duty.within = .8f; s.nextThink = 0; }
        hold(c, s, false);
    }
    /** Officers close in on the suspect where they are seen. */
    void hold(Case c, Npc s, boolean run) {
        for (long id : c.officers) if (g.actor(id) instanceof Npc o) go(o, c, s.x, s.z, run, "apprehending a suspect");
    }
    /** What the suspect does about it: their temperament, what they did, what they carry, what they are. */
    public float[] odds(Npc s, Case c) {
        float give, run, fight;
        switch (Social.temper(s)) {
            case TIMID -> { give = 0.6f; run = 0.35f; fight = 0.05f; }
            case CALM -> { give = 0.7f; run = 0.2f; fight = 0.1f; }
            case WARM -> { give = 0.6f; run = 0.3f; fight = 0.1f; }
            case HOTHEADED -> { give = 0.25f; run = 0.35f; fight = 0.4f; }
            case OFFICIAL -> { give = 0.75f; run = 0.15f; fight = 0.1f; }
            default -> { give = 0.45f; run = 0.4f; fight = 0.15f; }
        }
        // and then them, in particular
        var w = dark.social.Ways.of(s);
        give += w.give(); run += w.run(); fight += w.stand();
        int tier = tierOf(c);
        if (tier >= 3) { give -= 0.2f; run += 0.1f; fight += 0.1f; }
        boolean armed = s.main() != null && s.main().family != rpg.item.ItemDef.Family.NONE;
        for (var st : s.inv.stacks()) if (dark.item.CityItems.firearm(st.def)) armed = true;
        if (armed) fight += 0.15f;
        if (s.role == Npc.Role.MUGGER || s.role == Npc.Role.THUG || s.combatant()) { give -= 0.2f; run += 0.15f; fight += 0.1f; }
        if (c.officers.size() >= 2) { give += 0.15f; fight -= 0.1f; }
        if (s.hp < s.maxHp() * 0.5f) { give += 0.2f; run -= 0.1f; }
        give = Math.max(0.02f, give); run = Math.max(0, run); fight = Math.max(0, fight);
        // Todd: he was on the floor behind a crate two seconds ago. He doesn't stand up out of that a gunman
        // hands up, nothing in them: that was his answer. He doesn't leg it past six coppers with them still in the air
        if (city.raids.shaken(s) && s.handsUpUntil > g.time && (s.main() == null || s.main().natural)) return new float[]{1, 0, 0};
        if (city.raids.shaken(s)) { give += fight * .7f; run += fight * .15f; fight *= .15f; }
        float t = give + run + fight;
        return new float[]{give / t, run / t, fight / t};
    }
    /** Todd: his gun's come up at them. Question answered. */
    void drew(Npc s, Npc o) {
        Case c = cases.get(s.id); if (c == null) c = warrant(s, o);
        if (c == null || c.step == Step.FIGHT) return;
        c.step = Step.FIGHT; c.stepAt = g.time; c.answer = "fought"; fights++; stand(c, s); g.ai.provoked(s, o); note(s.name + " drew on " + o.name);
    }
    void decide(Case c, Npc s) {
        float[] o = odds(s, c);
        double r = g.roll(c.suspect ^ contacts, c.incident);
        Npc lead = lead(c);
        if (r < o[0]) {
            c.step = Step.SURRENDER; c.answer = "surrendered"; surrenders++;
            say(s, dark.social.Ways.line(s, "cops", pick(c, "Alright, alright! I give up.", "Okay - okay. Don't shoot.", "Fine. You got me.")));
            s.duty = new Duty(Duty.Kind.EVENT, c.incident, s.x, s.z, Float.NaN, false, g.time + 60, "giving up to the police");
            if (lead != null) s.duty.target = lead.id;
        } else if (r < o[0] + o[1]) {
            c.step = Step.FLEE; c.answer = "ran"; escapes++;
            say(s, pick(c, "No way!", "Not today!", "You'll have to catch me!"));
            if (lead != null) say(lead, pick(c,"Suspect running! In pursuit!", "Stop! Police!", "We've got a runner!", "Dispatch, foot pursuit!", "Stop running!"));
            away(s, c);
        } else {
            c.step = Step.FIGHT; c.answer = "fought"; fights++;
            say(s, pick(c, "Back off!", "You want me? Come get me!", "I'm not going back!"));
            stand(c, s);
            // Todd: he goes for one he can see. Handed one he couldn't, he forgot about him a moment later and strolled off to work
            Npc off = facing(s); if (off != null) g.ai.provoked(s, off);
            for (long id : c.officers) if (g.actor(id) instanceof Npc n) { g.ai.provoked(n, s); break; }
        }
        c.stepAt = g.time;
        g.state.commit("ResidentAnswer", lead == null ? 0 : lead.id, s.id, DevCity.CITY, c.incident, c.answer);
        note(s.name + " " + c.answer + String.format(" (give %.2f, run %.2f, fight %.2f)", o[0], o[1], o[2]));
    }

    /** He's halfway through cuffing somebody else. Finish that. Walter used to drop Keisha to go and do Andre */
    private static boolean handsFull(Npc o, long suspect) { return o.duty != null && o.duty.kind == Duty.Kind.ESCORT && o.duty.target != suspect; }
    void surrender(Case c, Npc s) {
        // whoever on the case is nearest moves in to cuff them (the senior officer may be across the street: rank does
        // not put the cuffs on)
        Npc lead = null, spare = city.raids.spare(s);
        if (spare != null && !c.officers.contains(spare.id) && c.officers.stream().noneMatch(id -> g.actor(id) instanceof Npc o && o.alive && city.raids.handsFree(o, s.id))) c.officers.add(spare.id);
        // (one hurt badly enough to be getting away is passed over while anyone else can do it)
        for (int pass = 0; pass < 2 && lead == null; pass++)
            for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.alive && !city.recovery.isDowned(o) && (pass == 1 || o.goal != rpg.ai.Brain.Goal.FLEE && (spare == null || city.raids.handsFree(o, s.id)))
                    && (lead == null || o.distTo(s) < lead.distTo(s))) lead = o;
        // hands up and nobody left to put cuffs on them: they aren't going to stand there admiring the ceiling
        if (lead == null) { if (s.duty != null && s.duty.why.equals("giving up to the police")) { s.duty = null; s.nextThink = 0; } lapse(c, "no officer left to take them in"); return; }
        // given up, the fight is over for everyone: the suspect is kept from swinging or running, and anyone still squaring
        // up to them (someone they hurt) is told to back off - a suspect at the end of their strength fled the bystander
        // still hitting them, and the hurt officers fled the brawl, instead of the cuffs going on
        city.policeArms.letGo(s);
        if (s.fightTarget != 0) { g.ai.calm(s); s.fightTarget = 0; }
        for (Npc o : g.npcs) if (o != s && o.alive && o.fightTarget == s.id) {
            g.ai.calm(o); o.fightTarget = 0; o.provokedBy = 0;
            if (!o.watch() && g.time - c.stepAt < 1) say(lead, "Back off! We've got them.");
        }
        // to their side, an arm's length off (their own spot is taken by them: an officer sent onto it held short, out of reach)
        float[] side = beside(lead, s);
        // (briskly from afar - a suspect who has given up is not left standing - and a walk for the last few steps in)
        go(lead, c, side[0], side[1], lead.distTo(s) > 6, "taking a suspect into custody");
        if (lead.distTo(s) < catchReach + 0.4f && g.time - c.stepAt > 1) {
            // Todd: there's a gun up in here. Cuffs can wait, he covers
            if (city.raids.hotRoom(lead) || handsFull(lead, s.id)) return;
            say(lead, pick(c, "You're under arrest.", "Turn around. Hands behind your back.", "You're coming with me.", "Keep your hands still. Do you understand?", "Turn around slowly for me.", "Easy. Can you put your hands behind your back?"));
            arrest(c, s, lead, "surrendered");
        } else if (g.time - c.stepAt > (lead.fightTarget != 0 && lead.fightTarget != s.id ? 14 : 40)) { c.step = Step.FLEE; c.stepAt = g.time; away(s, c); }
    }
    private final Map<Long, Double> stuckAt = new java.util.HashMap<>();
    private final java.util.Set<Long> cornered = new java.util.HashSet<>();
    void chase(Case c, Npc s) {
        Npc lead = lead(c);
        if (lead == null) { lapse(c, "the officers lost them"); s.duty = null; return; }
        boolean seen = c.seenAt >= 0 && g.time - c.seenAt < 1.0;
        passersBy(c, s);
        if (seen) {
            Npc round = cutOff(c, s);
            for (long id : c.officers) if (g.actor(id) instanceof Npc o && o != round && !c.winded.contains(id)) go(o, c, s.x, s.z, true, "apprehending a suspect");
        }
        else for (long id : c.officers) if (g.actor(id) instanceof Npc o) go(o, c, c.lastX, c.lastZ, true, "searching for a suspect who ran");
        if (g.time - c.stepAt > 1.5 && (s.duty == null || s.duty.kind != Duty.Kind.EVENT || s.distTo(s.duty.x, s.duty.z) < 3)) away(s, c);
        for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.distTo(s) < catchReach && !city.raids.hotRoom(o)) { say(o, "Got you! Stay down!"); arrest(c, s, o, "caught running"); return; }
        double running = g.time - c.stepAt;
        // nowhere left to run to in there. Todd: he used to stand in the corner "fleeing" till they forgot about him
        Npc on = null; if (city.raids.inThere(s) && Math.hypot(s.vx, s.vz) <= .3) for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && !o.reacting && o.distTo(s) < 12 && (on == null || o.distTo(s) < on.distTo(s)) && g.vox.sight(o.x, o.eyeY(), o.z, s.x, s.eyeY(), s.z)) on = o;
        // nobody gives up to an empty room. Somebody's got to see him there and tell him
        if (on == null) { stuckAt.remove(s.id); cornered.remove(s.id); }
        else if (g.time - stuckAt.computeIfAbsent(s.id, k -> g.time) > .9 && cornered.add(s.id)) say(on, "Nowhere left to go! Hands, now!");
        else if (g.time - stuckAt.get(s.id) > 2.5) {
            stuckAt.remove(s.id); cornered.remove(s.id); say(s, "Okay! Okay... I'm done."); c.step = Step.SURRENDER; c.stepAt = g.time; c.answer = "surrendered";
            s.duty = new Duty(Duty.Kind.EVENT, c.incident, s.x, s.z, Float.NaN, false, g.time + 60, "giving up to the police"); return;
        }
        // worn out: they stop and give up
        if (running > 25 && g.roll(c.suspect, (long) (running * 2)) < 0.04 + .08 * dark.social.Ways.of(s).give()) { say(s, "Okay! Okay... I'm done."); c.step = Step.SURRENDER; c.stepAt = g.time; s.duty = new Duty(Duty.Kind.EVENT, c.incident, s.x, s.z, Float.NaN, false, g.time + 60, "giving up to the police"); return; }
        if (!seen && c.seenAt >= 0 && g.time - c.seenAt > 10) {
            s.duty = null;
            c.winded.clear(); c.cutter = null;
            c.step = Step.SEEK; c.stepAt = g.time; c.arrivedAt = -1; c.homeChecked = false; c.ring = 0; c.ringAt = -1;
            radio(lead, "Lost sight of the suspect. Searching from the last sighting.");
            note(s.name + ": lost in the chase");
        }
    }
    /** They can only run that fast for so long, and the nearest isn't always the one to catch him. */
    private static final double PUFF = 14;
    /** One stays on his heels. The next goes round, to where he's headed. Anybody out of breath drops back and says so. */
    private Npc cutOff(Case c, Npc s) {
        List<Npc> l = new ArrayList<>();
        for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.loaded && !city.recovery.isDowned(o)) l.add(o);
        l.sort(Comparator.comparingDouble(o -> o.distTo(s)));
        double t = g.time - c.stepAt;
        for (Npc o : l) {
            // some of them do the stairs, some of them do the doughnuts
            if (l.size() > 1 && !c.winded.contains(o.id) && t > PUFF * (1 + g.roll(o.id, 77)) && o != l.getFirst()) { c.winded.add(o.id); radio(o, "I'm gassed... keep on him!"); }
            if (c.winded.contains(o.id)) go(o, c, c.lastX, c.lastZ, false, "catching their breath");
        }
        l.removeIf(o -> c.winded.contains(o.id));
        float v = (float) Math.hypot(c.headX, c.headZ);
        if (l.size() < 2 || v < 1.5f || t < 1.5) return null;
        Npc by = null; for (Npc o : l) if (c.cutter != null && o.id == c.cutter) by = o;
        if (by == null || by == l.getFirst()) by = l.get(1);
        // no point heading off somebody who's about to run into you
        float ahead = Math.max(6, Math.min(18, by.distTo(s) * .8f)), x = c.lastX + c.headX / v * ahead, z = c.lastZ + c.headZ / v * ahead;
        if (by.distTo(s) < 5) return null;
        float[] q = searchPoint(x, z);
        if (c.cutter == null || c.cutter != by.id) { c.cutter = by.id; c.cutOffs++; radio(by, "Stay on him, I'll cut him off!"); note(by.name + " goes round"); }
        go(by, c, q[0], q[1], true, "cutting a suspect off");
        return by;
    }
    /** People notice somebody legging it past them. */
    private void passersBy(Case c, Npc s) {
        if (g.time < c.lookedAt + .5) return;
        c.lookedAt = g.time;
        for (Npc n : g.npcs) if (n != s && n.alive && n.loaded && !n.watch() && n.fightTarget == 0 && n.distTo(s) < 14 && !city.recovery.isDowned(n) && !rpg.ai.Squads.crewed(n) && g.ai.canSee(n, s)) c.passersBy.put(n.id, new double[]{s.x, s.z, c.headX, c.headZ, g.time});
    }
    /** Lost him. Did anybody see which way he went? True if somebody did and said so. */
    private boolean ask(Case c) {
        for (long id : c.officers) {
            if (!(g.actor(id) instanceof Npc o) || !o.loaded) continue;
            for (var e : List.copyOf(c.passersBy.entrySet())) {
                double[] q = e.getValue();
                if (q[4] <= c.seenAt + .5 || g.time - q[4] > 60) continue;
                if (!(g.actor(e.getKey()) instanceof Npc w) || !w.alive || w.distTo(o) > 12 || !g.ai.canSee(o, w)) continue;
                c.passersBy.remove(e.getKey());
                o.wantYaw = (float) Math.atan2(-(w.x - o.x), -(w.z - o.z));
                say(o, "Which way did they go?");
                var t = dark.social.Temperament.of(w);
                if (g.city.roles.tight(w.id)) { say(w, "I didn't see nothing."); note(w.name + " told them nothing"); continue; }
                if (t == dark.social.Temperament.GUARDED) { note(w.name + " saw nothing, apparently"); continue; }
                double v = Math.hypot(q[2], q[3]);
                float x = (float) (q[0] + (v > .5 ? q[2] / v * 8 : 0)), z = (float) (q[1] + (v > .5 ? q[3] / v * 8 : 0));
                w.wantYaw = (float) Math.atan2(-(x - w.x), -(z - w.z));
                say(w, "That way! They went that way!");
                float[] p = searchPoint(x, z); c.lastX = p[0]; c.lastZ = p[1]; c.seenAt = q[4]; c.tips++;
                note(w.name + " pointed the way"); return true;
            }
        }
        return false;
    }
    /** Todd: he's picked a fight. If the copper steps out of sight that doesn't make it a normal Tuesday: he used to wander off to work and get shot on the way. */
    /** The nearest copper he's actually got eyes on, whoever's case it is. */
    private Npc facing(Npc s) {
        Npc best = null; double bd = 25;
        for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && o.distTo(s) < bd && !city.recovery.isDowned(o) && g.ai.canSee(s, o)) { bd = o.distTo(s); best = o; }
        return best;
    }
    private void stand(Case c, Npc s) {
        Npc o = null; for (long id : c.officers) if (g.actor(id) instanceof Npc n && n.alive && (o == null || n.distTo(s) < o.distTo(s))) o = n;
        s.duty = new Duty(Duty.Kind.EVENT, c.incident, s.x, s.z, o == null ? s.yaw : (float) Math.atan2(-(o.x - s.x), -(o.z - s.z)), false, g.time + 8, "standing their ground"); s.duty.within = .8f;
    }
    void fight(Case c, Npc s) {
        if (s.duty == null && !s.reacting && s.alive) stand(c, s);
        // some people don't stop. They get stopped
        if (s.hp < s.maxHp() * 0.3f && dark.social.Ways.of(s).plan() != dark.social.Ways.Plan.LAST || city.recovery.isDowned(s)) {
            g.ai.calm(s); s.fightTarget = 0; s.hostileToPlayer = false; s.berserk = false;
            for (long id : c.officers) if (g.actor(id) instanceof Npc o) { g.ai.calm(o); o.fightTarget = 0; }
            say(s, "Enough! Enough... I give up.");
            c.step = Step.SURRENDER; c.stepAt = g.time;
            s.duty = new Duty(Duty.Kind.EVENT, c.incident, s.x, s.z, Float.NaN, false, g.time + 60, "giving up to the police");
            return;
        }
        // Todd: back turned, gun down, going like the clappers. That's not a fight any more, that's a runner with a gun
        Npc near = null; for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.alive && (near == null || o.distTo(s) < near.distTo(s))) near = o;
        if (near != null && s.alive && !s.reacting && s.cs.aim < .35f && g.time - s.gunShotAt > 3 && Math.hypot(s.vx, s.vz) > 2.2 && (s.x - near.x) * s.vx + (s.z - near.z) * s.vz > .6 * near.distTo(s) * Math.hypot(s.vx, s.vz)) {
            g.ai.calm(s); for (long id : c.officers) if (g.actor(id) instanceof Npc o) { g.ai.calm(o); o.fightTarget = 0; }
            near.speechUntil = g.time - 1; say(near, pick(c, "Drop the gun! Stop!", "Stop running! Drop it!", "Drop it! Drop it now!"));
            c.step = Step.FLEE; c.stepAt = g.time; note(s.name + " broke off and ran"); away(s, c); return;
        }
        // backup: an active threat keeps drawing free officers until enough are on it
        int want = wanted(c, s);
        while (c.officers.size() < want) {
            Npc o = nearestFree(s.x, s.z);
            if (o != null && o.distTo(s) > BACKUP_RANGE) o = null;
            // all units: officers out of the simulated area are called in too (on the street, they make their way over)
            if (o == null && c.allUnits) o = nearestOffstage(s.x, s.z);
            if (o == null) break;
            c.officers.add(o.id);
            radio(o, "Backing you up, on my way.");
        }
        // keep the officers on them (a brawl started by provocation lasts a minute; this lasts until it is over)
        for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.fightTarget != s.id) { o.provokedBy = s.id; o.provokedUntil = g.time + 30; o.fightTarget = s.id; o.nextThink = 0; }
        // whoever they turn on is somebody they can place: not a lead officer still three streets away
        if (s.fightTarget == 0) { Npc lead = null;
            for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.alive && !city.recovery.isDowned(o) && o.distTo(s) < 45 && g.ai.canSee(s, o) && (lead == null || o.distTo(s) < lead.distTo(s))) lead = o;
            if (lead == null) lead = facing(s);
            if (lead != null) { s.provokedBy = lead.id; s.provokedUntil = g.time + 30; s.fightTarget = lead.id; } }
        if (g.time - c.stepAt > 120) { c.step = Step.FLEE; c.stepAt = g.time; away(s, c); }
    }
    /** A running suspect's next stretch: away from the nearest officer, along open ground. */
    /** Suspect down: cops stop, call EMS, stand guard. They don't revive people to cuff them. Medics bring them back = arrest. Dead = case closed. */
    void downed(Case c, Npc s) {
        Npc best = null;
        for (long id : c.officers) if (g.actor(id) instanceof Npc o) {
            if (o.fightTarget == s.id) { g.ai.calm(o); o.fightTarget = 0; }
            if (best == null || o.distTo(s) < best.distTo(s)) best = o;
        }
        if (!city.recovery.revivable(s)) { close(c, "the suspect is dead"); return; }
        if (best == null) { Npc n = nearestFree(s.x, s.z); if (n != null) { c.officers.add(n.id); best = n; } }
        if (best == null) return;
        if (c.step != Step.SURRENDER) {
            c.step = Step.SURRENDER; c.stepAt = g.time;
            radio(best, "Suspect down! Requesting EMS to my location.");
            note(s.name + ": down; EMS requested, the officers hold the scene");
        }
        // SWAT don't mind the wounded with rooms still to clear: a uniform off the cordon takes over and he's back on his door
        if (city.raids.clearing(best)) {
            Npc uniform = null;
            for (Npc n : g.npcs) if (n.alive && n.loaded && n.watch() && city.raids.on(n) && !city.raids.clearing(n) && n.fightTarget == 0 && n.ragdoll == 0 && !city.recovery.isDowned(n)
                    && n.distTo(s) < 40 && cases.values().stream().noneMatch(x -> x.officers.contains(n.id)) && (uniform == null || n.distTo(s) < uniform.distTo(s))) uniform = n;
            if (uniform != null) {
                Npc off = best;
                c.officers.remove(Long.valueOf(off.id)); c.officers.add(uniform.id);
                if (off.duty != null && off.duty.kind == Duty.Kind.APPREHEND) off.duty = null;
                off.nextThink = 0;
                if (off.distTo(s) < 12) radio(off, "Somebody watch this one! I've got a door to do.");
                best = uniform;
            }
        }
        // stand guard
        if (best.distTo(s) > 2.6f) {
            float[] side = beside(best, s);
            go(best, c, side[0], side[1], true, "standing by a downed suspect");
        }
    }
    /** A point at the suspect's side facing the officer, 0.9 m out: where an officer stands to cuff them. */
    static float[] beside(Npc o, Npc s) {
        float dx = o.x - s.x, dz = o.z - s.z, d = (float) Math.max(0.1, Math.hypot(dx, dz));
        return new float[]{s.x + dx / d * 0.9f, s.z + dz / d * 0.9f};
    }
    void away(Npc s, Case c) {
        Npc lead = lead(c);
        float fx = lead == null ? s.x - 1 : lead.x, fz = lead == null ? s.z : lead.z;
        float dx = s.x - fx, dz = s.z - fz, d = (float) Math.max(0.1, Math.hypot(dx, dz));
        float tx = s.x + dx / d * 24, tz = s.z + dz / d * 24;
        for (int i = 0; i < 8 && !rpg.ai.Waypoints.clear(g.vox, s.x, s.z, tx, tz); i++) {
            double a = Math.atan2(dx, dz) + (i % 2 == 0 ? 1 : -1) * (i / 2 + 1) * 0.55;
            tx = s.x + (float) Math.sin(a) * 20; tz = s.z + (float) Math.cos(a) * 20;
        }
        float[] in = city.raids.bolt(s); if (in != null) { tx = in[0]; tz = in[1]; }
        s.fightTarget = 0;
        s.duty = new Duty(Duty.Kind.EVENT, c.incident, tx, tz, Float.NaN, true, g.time + 30, "running from the police");
        s.nextThink = 0;
    }

    // --- hands on
    /** Cop fighting an NPC: once they're beat, gassed, staggered, out cold or caught running, stop hitting and cuff them. Not if they're still shooting. */
    public boolean takeHold(Npc o, Npc s) {
        if (!o.watch() || !o.alive || s.watch() || s.soldier || !s.alive || s.dummy || g.law.inCustody(s) || city.recovery.isDowned(s)) return false;
        if (city.policeArms.lethal(s) && !s.sheathed || city.raids.hotRoom(o)) return false;
        Case c = cases.get(s.id);
        boolean grounds = c != null || o.provokedBy == s.id || s.fightTarget != 0 || o.cs.lastAttacker == s.id && g.time - o.cs.lastHurt < 60
                || s.cs.lastAttack > 0 && g.time - s.cs.lastAttack < 30;
        if (!grounds) return false;
        float d = o.distTo(s);
        boolean out = city.consciousness.unconscious(s);
        boolean beaten = out || s.hp < s.maxHp() * 0.35f || s.stamina < 15 || s.cs.staggered > 0 || s.reacting
                || city.melee.balance(s) < 30 || s.ragdoll != 0;
        boolean caught = d < catchReach && (s.goal == rpg.ai.Brain.Goal.FLEE || c != null && c.step == Step.FLEE);
        if (!beaten && !caught) return false;
        if (d > catchReach + 0.3f || Math.abs(s.y - o.y) > 1.2f) return false;
        if (c == null) c = adopt(s, o);
        if (!c.officers.contains(o.id)) c.officers.add(0, o.id);
        g.ai.calm(o); o.fightTarget = 0;
        say(o, out ? "Suspect's out. Cuffing them." : caught ? "Got you! Stay down!" : pick(c, "Stop resisting! Hands behind your back!", "That's enough! You're under arrest.", "Down! Stay down!"));
        takedowns++;
        arrest(c, s, o, out ? "knocked out and cuffed" : caught ? "caught" : "subdued and cuffed");
        return true;
    }
    /** Knocked out in front of a cop: cop walks over and cuffs them. */
    public void subdued(Npc s, Npc o, String how) {
        if (s.watch() || g.law.inCustody(s)) return;
        Case c = cases.get(s.id);
        if (c == null) c = adopt(s, o);
        if (!c.officers.contains(o.id)) c.officers.add(0, o.id);
        c.step = Step.SURRENDER; c.stepAt = g.time - 1;
        note(s.name + ": " + how + " in front of " + o.name + "; the officer moves in");
    }
    /** The dog's giving tongue: everybody on the case knows where. */
    void dogFound(Npc s, Npc handler) {
        Case c = cases.get(s.id);
        if (c == null || c.step == Step.SURRENDER) return;
        sighted(c, s);
        c.arrivedAt = -1; c.ring = 0; c.ringAt = -1;
        note(s.name + ": found by the dog");
        hold(c, s, true);
    }
    /** It's got them by the arm. Nobody argues with that for long. */
    void dogHas(Npc s, Npc handler) {
        Case c = cases.get(s.id);
        if (c == null) return;
        sighted(c, s);
        if (handler != null && handler.alive && !c.officers.contains(handler.id)) c.officers.add(0, handler.id);
        if (c.step == Step.SURRENDER) return;
        g.ai.calm(s); s.fightTarget = 0;
        c.step = Step.SURRENDER; c.stepAt = g.time; c.answer = "brought down by the dog";
        s.duty = new Duty(Duty.Kind.EVENT, c.incident, s.x, s.z, Float.NaN, false, g.time + 60, "giving up to the police");
        say(s, pick(c, "Get it off! Get it off me!", "Okay! Okay! Call it off!", "Alright! Jesus Christ, alright!", "My arm! It's got my arm!"));
        note(s.name + ": brought down by the dog");
    }
    /** Named on a warrant and standing right there: told to give up, the same as anyone. */
    Case warrant(Npc s, Npc o) {
        Case c = new Case(s.id);
        c.lastX = s.x; c.lastZ = s.z; c.openedMinutes = g.state.minutes; c.seenAt = g.time; c.seenMinutes = g.state.minutes;
        c.officers.add(o.id);
        cases.put(s.id, c);
        if (s.duty != null && s.duty.kind == Duty.Kind.EVENT && !s.duty.why.equals("waiting for them to come in")) s.duty = null;
        contact(c, s, o);
        return c;
    }
    /** There's a price on him and this one knows the face. A fight's only a fight once he makes it one, the case sees to that. */
    public void priced(Npc s, Npc o) { if (!cases.containsKey(s.id) && !g.law.inCustody(s) && !s.watch() && !s.soldier && !city.raids.on(o) && free(o)) warrant(s, o); }
    /** Hands up before anybody had to ask, or halfway through and sick of it. */
    public void yield(Npc s, Npc o, String how) {
        Case c = cases.get(s.id);
        if (c == null) { c = new Case(s.id); c.openedMinutes = c.seenMinutes = g.state.minutes; cases.put(s.id, c); }
        c.lastX = s.x; c.lastZ = s.z; c.seenAt = g.time;
        if (!c.officers.contains(o.id)) c.officers.add(0, o.id);
        c.step = Step.SURRENDER; c.stepAt = g.time; c.answer = "surrendered"; surrenders++;
        city.policeArms.letGo(s); g.ai.calm(s); s.fightTarget = 0;
        s.duty = new Duty(Duty.Kind.EVENT, c.incident, s.x, s.z, Float.NaN, false, g.time + 60, "giving up to the police");
        s.duty.target = o.id;
        g.state.commit("ResidentAnswer", o.id, s.id, DevCity.CITY, c.incident, how);
        note(s.name + ": " + how);
    }
    /** Case opened on the cop's own eyes. */
    Case adopt(Npc s, Npc o) {
        Case c = new Case(s.id);
        c.incident = 0; c.lastX = s.x; c.lastZ = s.z; c.stepAt = g.time; c.openedMinutes = g.state.minutes; c.seenAt = g.time;
        c.step = Step.FIGHT; c.answer = "fought";
        c.officers.add(o.id);
        cases.put(s.id, c);
        g.law.witnessedBy(o, s, "ASSAULT", o.cs.lastAttacker == s.id ? o.id : 0, 60);
        g.state.commit("ResidentPursuit", o.id, s.id, DevCity.CITY, 0, "taken on sight");
        return c;
    }
    /** For the checks: a case on somebody without the chase first. */
    public Case forCheck(Npc s, Npc o) { return adopt(s, o); }
    /** Fight arrests (checks). */
    public int takedowns;

    // ------------------------------------------------------------------ custody
    void arrest(Case c, Npc s, Npc by, String how) {
        if (s.duty != null && s.duty.kind == Duty.Kind.EVENT) s.duty = null;
        g.ai.calm(s);
        String jur = by != null ? by.homeJurisdiction : Places.jurisdiction(s.x, s.z);
        long restored = city.events == null ? 0 : city.events.restitution(s);
        city.arrests.takeGun(s, by);
        g.law.arrest(s, jur, by);
        // held for what the cases carry (custody jail minutes, an hour of the city's day each; four at least)
        long custody = 0;
        for (var o : e().obligations.values()) if (o.suspect == s.id && o.live() && o.kind.equals("CUSTODY")) { custody += o.amount; o.status = "SERVING"; }
        for (var o : e().obligations.values()) if (o.suspect == s.id && o.live() && o.kind.equals("FINE")) { o.paid = Math.min(o.amount, city.money.pocketOf(s.id)); city.money.fee(s.id, "pub:police", o.paid, "fine on arrest", city.ledger.newEvent()); o.status = "PAID"; }
        for (var w : e().warrants.values()) if (w.suspect == s.id && w.enforceable()) w.status = "IN_CUSTODY";
        s.arrestedUntil = g.state.minutes + Math.max(240, custody * 60);
        e().bookedAt.put(s.id, g.state.minutes);
        held.add(s.id);
        arrests++;
        for (long id : c.officers) if (g.actor(id) instanceof Npc o) { if (o.duty != null && o.duty.kind == Duty.Kind.APPREHEND) o.duty = null; o.fightTarget = 0; }
        c.officers.clear();
        cases.remove(c.suspect);
        g.state.commit("ResidentArrested", by == null ? 0 : by.id, s.id, jur, c.incident, how + (restored > 0 ? "; $" + restored + " returned" : ""));
        note(s.name + ": arrested (" + how + ")" + (restored > 0 ? ", $" + restored + " returned to the victim" : ""));
        if (by != null && by.loaded && by.distTo(g.player) < 40) radio(by, "Suspect in custody.");
    }
    /** Residents whose time is up: the cases they served stand down. */
    void released() {
        for (Iterator<Long> it = held.iterator(); it.hasNext(); ) {
            long id = it.next();
            if (g.actor(id) instanceof Npc n && g.law.inCustody(n)) continue;
            it.remove();
            e().released(id);
            note(g.nameOf(id) + ": released, the cases served");
        }
    }
    void close(Case c, String why) {
        releaseOfficers(c);
        if (g.actor(c.suspect) instanceof Npc s && s.duty != null && s.duty.kind == Duty.Kind.EVENT && s.duty.incident == c.incident) s.duty = null;
        cases.remove(c.suspect);
        note(g.nameOf(c.suspect) + ": " + why);
    }
    void releaseOfficers(Case c) {
        for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.duty != null && o.duty.kind == Duty.Kind.APPREHEND) { o.duty = null; o.nextThink = 0; }
        c.officers.clear();
    }

    // ------------------------------------------------------------------ helpers
    void sighted(Case c, Npc s) {
        double dt = g.time - c.seenAt, d = Math.hypot(s.x - c.lastX, s.z - c.lastZ);
        if (dt > 0 && dt < 1.5 && d > .02 && d / dt < 12) { c.headX += ((float) ((s.x - c.lastX) / dt) - c.headX) * .15f; c.headZ += ((float) ((s.z - c.lastZ) / dt) - c.headZ) * .15f; }
        c.lastX = s.x; c.lastZ = s.z; c.seenAt = g.time; c.seenMinutes = g.state.minutes; }
    /** Who leads: the senior force on the case (patrol defers to SWAT), then the first officer on it. */
    Npc lead(Case c) {
        Npc best = null; int br = -2;
        for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.alive) { int r = Command.rank(g, o); if (r > br) { best = o; br = r; } }
        return best;
    }
    /** An officer free to take a case: on their feet, not assigned to the player's case or another, not busy with a duty. */
    /** Free to be sent to a case: on patrol, not fighting, not on another job. */
    /** A door's been forced: whoever was after somebody behind it goes in now, instead of wandering the block. */
    void breached(float x, float z) {
        for (Case c : cases.values()) {
            if (c.step != Step.SEEK || Math.hypot(c.lastX - x, c.lastZ - z) > 16) continue;
            c.arrivedAt = -1; c.ring = 0; c.ringAt = -1;
            for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.duty != null && o.duty.kind == Duty.Kind.APPREHEND) { o.duty = null; o.nextThink = 0; }
        }
    }
    /** Where an officer's dangerous suspect was last placed, or null: not on such a case, or the case is past looking. */
    public float[] lastPlace(Npc o) {
        for (Case c : cases.values()) if (c.step == Step.SEEK && c.officers.contains(o.id) && (c.allUnits || tierOf(c) >= 3)) return new float[]{c.lastX, c.lastZ};
        return null;
    }
    public boolean free(Npc o) {
        if (!o.watch() || !o.alive || !o.loaded || g.law.inCustody(o) || city.recovery.isDowned(o) || o.fightTarget != 0 || o.companionOf != 0) return false;
        if (e().assigned.containsKey(o.id) || o.duty != null || o.hunt != null) return false;
        for (Case c : cases.values()) if (c.officers.contains(o.id)) return false;
        return true;
    }
    Npc nearestFree(float x, float z) {
        Npc best = null; float bd = Float.MAX_VALUE;
        for (Npc o : g.npcs) { if (!free(o)) continue; float d = o.distTo(x, z); if (d < bd) { bd = d; best = o; } }
        return best;
    }
    /** The nearest officer out of the simulated area who is free, brought onto the street (an all-units call reaches them too). */
    Npc nearestOffstage(float x, float z) {
        Npc best = null; float bd = Float.MAX_VALUE;
        for (Npc o : g.npcs) {
            if (o.loaded || !o.watch() || !o.alive || g.law.inCustody(o) || city.recovery.isDowned(o) || o.fightTarget != 0 || o.companionOf != 0) continue;
            if (e().assigned.containsKey(o.id) || o.duty != null || o.hunt != null) continue;
            boolean onCase = false; for (Case k : cases.values()) if (k.officers.contains(o.id)) { onCase = true; break; }
            if (onCase) continue;
            float d = o.distTo(x, z); if (d < bd) { bd = d; best = o; }
        }
        if (best != null) g.ai.reload(best);
        return best;
    }
    /** How long an officer stays on it without the case saying so again (s). Forever meant one stood at an empty kerb till the end of time. */
    static final double LEASE = 10;
    void renew(Case c) { for (long id : c.officers) if (g.actor(id) instanceof Npc o && o.duty != null && o.duty.kind == Duty.Kind.APPREHEND) o.duty.until = Math.max(o.duty.until, g.time + LEASE); }
    void go(Npc o, Case c, float x, float z, boolean run, String why) {
        Duty d = o.duty;
        if (handsFull(o, c.suspect)) return;
        if (d == null || d.kind != Duty.Kind.APPREHEND || d.incident != c.incident || d.run != run || !why.equals(d.why)) {
            o.duty = new Duty(Duty.Kind.APPREHEND, c.incident, x, z, Float.NaN, run, g.time + LEASE, why);
            o.nextThink = 0;
        } else {
            // a point moved on (the next search sector, a fresher sighting): on the way again, not still 'arrived' at the old
            // one - re-aimed in place, the officers stood where the first ring had put them while the suspect walked off
            if (Math.hypot(d.x - x, d.z - z) > 1.5) { d.arrivedAt = -1; d.shortBy = 0; o.nextThink = 0; }
            d.x = x; d.z = z;
        }
        o.duty.target = c.suspect;
    }
    void say(Npc n, String line) { if (n != null && n.loaded) g.ai.say(n, line); }
    void radio(Npc n, String line) { say(n, line); }
    String pick(Case c, String... l) { return l[(int) Math.floorMod(c.suspect + contacts + arrests, l.length)]; }
    void note(String s) { log.add(String.format("[%.0f] %s", g.state.minutes, s)); if (log.size() > 120) log.remove(0); }

    // ------------------------------------------------------------------ save
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> l = new ArrayList<>();
        for (Case c : cases.values()) l.add(new ArrayList<>(List.of(c.suspect, c.incident, c.step.name(), c.lastX, c.lastZ, c.lapsedUntil, c.homeChecked, c.seenMinutes)));
        m.put("cases", l);
        m.put("held", new ArrayList<>(held));
        m.put("counts", List.of(contacts, arrests, escapes, fights, surrenders, abstractArrests, recognitions));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        cases.clear(); held.clear();
        for (Object o : (List<Object>) m.getOrDefault("cases", List.of())) {
            List<Object> l = (List<Object>) o;
            Case c = new Case(((Number) l.get(0)).longValue());
            c.incident = ((Number) l.get(1)).longValue();
            Step st = Step.valueOf((String) l.get(2));
            // a chase or a stand-off does not survive a reload: the case goes back to looking where they were last placed
            c.step = st == Step.LAPSED ? Step.LAPSED : Step.SEEK;
            c.lastX = ((Number) l.get(3)).floatValue(); c.lastZ = ((Number) l.get(4)).floatValue();
            c.lapsedUntil = ((Number) l.get(5)).doubleValue(); c.homeChecked = (Boolean) l.get(6); c.seenMinutes = ((Number) l.get(7)).doubleValue();
            c.openedMinutes = g.state.minutes;
            cases.put(c.suspect, c);
        }
        for (Object o : (List<Object>) m.getOrDefault("held", List.of())) held.add(((Number) o).longValue());
        List<Object> k = (List<Object>) m.getOrDefault("counts", List.of());
        if (k.size() >= 7) { contacts = ((Number) k.get(0)).intValue(); arrests = ((Number) k.get(1)).intValue(); escapes = ((Number) k.get(2)).intValue(); fights = ((Number) k.get(3)).intValue(); surrenders = ((Number) k.get(4)).intValue(); abstractArrests = ((Number) k.get(5)).intValue(); recognitions = ((Number) k.get(6)).intValue(); }
    }
}
