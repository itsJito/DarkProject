package dark.life;

import dark.City;
import dark.Data;
import dark.ai.Residents;
import dark.ai.Routine;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;

/**
 * Emergency Medical Services (gamefixes: the hospitals staffed for several scenes at once; EMS in crews of two; casualties
 * that happen together handled as one scene; officers call EMS themselves).
 * <ul>
 * <li><b>Crews.</b> Every hospital keeps its crews of two, posted at the hospital round the clock (the lead medic leads
 *     the first). A crew goes out together: the lead works the patient or the body, the partner at their side.</li>
 * <li><b>Scenes.</b> Casualties close together in place and time are one scene: a mass shooting, a gunfight, a crash.
 *     A scene gets crews to its size (one for one or two casualties, two for three or four, three past that), not a
 *     squad a body. Three or more casualties make it a mass-casualty scene, radioed as one.</li>
 * <li><b>The call.</b> A scene is called in by an officer who sees a casualty there ("Dispatch, I need EMS..."), by a
 *     witness's call after the time a call takes, by the player's call, or by a reported body.</li>
 * <li><b>The work.</b> The living first: a crew treats the downed (holding back while shots are still being fired near
 *     them), then bags and carries the dead (Remains). A crew is free again when its scene has nothing left for it.</li>
 * </ul>
 * Crew assignments and scenes are saved; a crew out on a scene when the game was saved is sent again on load.
 */
public final class Ems {
    public static final int CREW = 2;
    /** Casualties within this distance (m) and time (s) of a scene's last one belong to it. */
    public static final float GROUP = 35;
    public static final double GROUP_SECONDS = 300;
    /** Casualties that make a scene a mass-casualty scene, and the most crews one scene gets. */
    public static final int MASS = 3, MAX_CREWS = 3;
    /** How long a casualty nobody saw takes to be called in (a passer-by, a neighbour who heard), s. */
    public static final double CALL_DELAY = 8;
    /** How long a crew works on a patient before they come round (s). */
    public static final double TREAT_SECONDS = 6;
    /** How far an officer sees a casualty to call it in (m). */
    static final float OFFICER_SEES = 30, WITNESS_SEES = 25;
    static final long STAFF_BASE = rpg.Ids.FIXED + 1_450_000;

    public static final class Crew {
        public final int index;
        public final String hospital;
        public final long lead, partner;
        /** The scene they are on (0: at the hospital), and the patient being treated (0: none). */
        public long scene, patient;
        /** When the hands went on the patient (-1: not yet). */
        /** Negative until a kit has been spent. Saved as elapsed hands-on time. */
        public double careSeconds = -1;
        private long stagedFor;
        private long rendezvousPatient;
        private double rendezvousUntil;
        private long pacedFor;
        private double paceUntil;
        boolean partnerSpoke;
        long approachPatient;
        double nearbySince;
        Crew(int index, String hospital, long lead, long partner) { this.index = index; this.hospital = hospital; this.lead = lead; this.partner = partner; }
    }
    public static final class Scene {
        public final long id;
        public float x, z;
        public double openedAt, lastAt;
        public final Set<Long> casualties = new LinkedHashSet<>();
        public boolean called, mass;
        public String calledBy = "";
        /** When a bystander first laid eyes on a casualty here, and who: nobody phones about what nobody saw. */
        public double seenAt = -1; public String seenBy = "";
        public long reportingOfficer;
        Scene(long id, float x, float z, double at) { this.id = id; this.x = x; this.z = z; this.openedAt = this.lastAt = at; }
    }

    private final Rpg g;
    private final City city;
    public final List<Crew> crews = new ArrayList<>();
    public final Map<Long, Scene> scenes = new LinkedHashMap<>();
    private final List<Npc> staff = new ArrayList<>();
    private long nextScene = 1;
    /** Totals: scenes opened, mass-casualty scenes, scenes called in by an officer. */
    public long opened, massScenes, policeCalls;

    public Ems(Rpg g, City city) { this.g = g; this.city = city; }

    /**
     * The hospitals' crews: per hospital, data's ems.crews (four by default) crews of two. The first crew of the first
     * hospital is led by the authored lead medic; everyone else is a paramedic posted at the hospital.
     */
    public void initialize() {
        crews.clear(); staff.clear();
        int per = (int) Data.lng("ems", "crews", 4);
        int made = 0;
        for (DevCity.Place h : DevCity.of(DevCity.Use.HOSPITAL)) {
            for (int c = 0; c < per; c++) {
                long[] pair = new long[CREW];
                for (int k = 0; k < CREW; k++) {
                    Long authored = crews.isEmpty() && c == 0 && k == 0 ? Residents.IDS.get("medic") : null;
                    if (authored != null && g.actor(authored) instanceof Npc m) { pair[k] = m.id; staff.add(m); continue; }
                    Npc n = paramedic(h, made++, k == 0);
                    pair[k] = n.id; staff.add(n);
                }
                crews.add(new Crew(crews.size(), h.id, pair[0], pair[1]));
            }
        }
    }
    private Npc paramedic(DevCity.Place h, int i, boolean lead) {
        long id = STAFF_BASE + i;
        String title = lead ? "Paramedic" : "EMT";
        // posted round the bay by the ward (a point of their own where the hospital has one)
        String point = h.has("ems" + i) ? "ems" + i : h.has("medic") ? "medic" : null;
        float[] at = point != null ? h.point(point) : new float[]{h.cx(), DevCity.FLOOR, h.cz()};
        float ox = point != null && point.equals("medic") ? ((i % 4) - 1.5f) * 1.2f : 0, oz = point != null && point.equals("medic") ? (i / 4 % 2) * 1.4f : 0;
        float x = at[0] + ox, z = (at.length > 2 ? at[2] : at[1]) + oz, y = at.length > 2 ? at[1] : DevCity.FLOOR;
        boolean female = g.roll(id, 1) < 0.5;
        Npc n = g.ai.addPerson(id, rpg.ai.Names.drawn(id, female), Npc.Role.MEDIC, title, x, z, id);
        if (n.look.female != female) n.look = rpg.actor.Appearance.of(rpg.ai.AiSystem.group(Npc.Role.MEDIC), id, female);
        n.loaded = false; n.offstage = true;   // streamed in when the player is near, like anyone else
        n.routine = new Routine("ems:" + i, title, Routine.Schedule.CLINIC, h.id, point == null ? "medic" : point, null, "calm", ""); n.routine.watch = 1 + (i / 2 & 1);
        // two days off each, spread out, so there's never more than two of a watch home at once. They were doing seven, all eight of them
        n.routine.week = new boolean[7]; java.util.Arrays.fill(n.routine.week, true); int off = (i / 4 * 2 + (i & 1)) * 2; n.routine.week[off % 7] = n.routine.week[(off + 1) % 7] = false;
        n.postX = n.dutyX = n.spawnX = n.homeX = n.routine.postX = x;
        n.postZ = n.dutyZ = n.spawnZ = n.homeZ = n.routine.postZ = z;
        n.postY = n.homeY = n.y = n.routine.postY = y;
        n.homeJurisdiction = DevCity.CITY;
        n.gaitStyle = rpg.actor.Gait.Style.CIVILIAN;
        city.money.openResident(id, n.name);
        Map<String, String> on = new LinkedHashMap<>();
        for (var st : city.wardrobe.issuedDefs.values()) if (st.sku.startsWith("medical_responder_")) on.put(st.slot, st.sku);
        on.putIfAbsent("shoes", "sneakers_white");
        on.entrySet().removeIf(e -> !city.wardrobe.shop.containsKey(e.getValue()) && !city.wardrobe.issuedDefs.containsKey(e.getValue()));
        city.wardrobe.dress(n, on);
        city.roles.enrol(id, dark.role.Roles.Role.MEDICAL_RESPONDER, lead ? 1 : 0, "clinic");
        n.fitBody(); n.restore();
        return n;
    }

    /** Everyone on the crews (stable order). */
    public List<Npc> staff() { return java.util.Collections.unmodifiableList(staff); }
    public int size() { return staff.size(); }
    /** The paramedics the service hired (not the authored residents among them): their count, and how many are alive. */
    public int hired() { int n = 0; for (Npc s : staff) if (!Residents.IDS.containsValue(s.id)) n++; return n; }
    public int hiredLiving() { int n = 0; for (Npc s : staff) if (s.alive && !Residents.IDS.containsValue(s.id)) n++; return n; }
    public int living() { int n = 0; for (Npc s : staff) if (s.alive) n++; return n; }
    /** Whether someone is on an EMS crew. */
    public boolean onCrew(Npc n) { return crewOf(n) != null; }
    public Crew crewOf(Npc n) { if (n == null) return null; for (Crew c : crews) if (c.lead == n.id || c.partner == n.id) return c; return null; }
    /** Whether a crew member is out on a scene (their routine yields to it). */
    public boolean out(Npc n) { Crew c = crewOf(n); return c != null && c.scene != 0; }
    /** Whether a crew is treating someone (a body waits for them). */
    public boolean treating(Npc n) { Crew c = crewOf(n); return c != null && c.patient != 0 && c.lead == n.id; }
    /** Whether a downed person has a crew coming or with them (their window is held open). */
    public boolean coming(long patient) { for (Crew c : crews) if (c.patient == patient) return true; return false; }
    /** The scene a casualty belongs to, or null. */
    public Scene sceneOf(long casualty) { for (Scene s : scenes.values()) if (s.casualties.contains(casualty)) return s; return null; }
    public int crewsOn(Scene s) { int n = 0; for (Crew c : crews) if (c.scene == s.id) n++; return n; }

    /** How many crews a scene is given: one for one or two casualties still needing EMS, two for three or four, then three. */
    public static int wanted(int casualties) { return casualties <= 0 ? 0 : Math.min(MAX_CREWS, (casualties + 1) / 2); }

    /** A call made from somewhere (the player's, from Emergency Services): every scene within reach is called in. */
    public int callAt(float x, float z, float within, String by) {
        int n = 0;
        for (Scene s : scenes.values()) if (!s.called && Math.hypot(s.x - x, s.z - z) <= within + GROUP / 2) { call(s, by, null); n++; }
        return n;
    }

    // ------------------------------------------------------------------ the tick
    private int tick;
    public void update(float dt) {
        if (crews.isEmpty()) return;
        if ((tick++ & 3) == 0) group();
        for (Scene s : new ArrayList<>(scenes.values())) {
            if (!s.called) callIn(s);
            if (s.called) staff(s);
        }
        for (Crew c : crews) work(c, dt);
        scenes.values().removeIf(s -> s.casualties.isEmpty() && crewsOn(s) == 0);
    }

    /** Casualties into scenes: the downed and the dead not yet taken away. */
    private void group() {
        Set<Long> live = new LinkedHashSet<>();
        for (long id : city.recovery.downed.keySet()) live.add(id);
        for (var b : city.remains.bodies.values()) if (b.phase != Remains.Phase.CREMATING && b.phase != Remains.Phase.GONE && b.phase != Remains.Phase.CARRYING) live.add(b.npc);
        for (Scene s : scenes.values()) s.casualties.retainAll(live);
        for (long id : live) {
            if (sceneOf(id) != null || !(g.actor(id) instanceof Npc v)) continue;
            Scene into = null;
            for (Scene s : scenes.values())
                if (Math.hypot(s.x - v.x, s.z - v.z) <= GROUP && g.time - s.lastAt <= GROUP_SECONDS && (into == null || Math.hypot(s.x - v.x, s.z - v.z) < Math.hypot(into.x - v.x, into.z - v.z))) into = s;
            if (into == null) {
                into = new Scene(nextScene++, v.x, v.z, g.time);
                scenes.put(into.id, into);
                opened++;
            }
            into.casualties.add(id);
            into.lastAt = g.time;
            // the scene's centre follows its casualties
            float sx = 0, sz = 0; int k = 0;
            for (long c : into.casualties) if (g.actor(c) instanceof Npc w) { sx += w.x; sz += w.z; k++; }
            if (k > 0) { into.x = sx / k; into.z = sz / k; }
            if (!into.mass && into.casualties.size() >= MASS) {
                into.mass = true; massScenes++;
                g.state.commit("MassCasualty", 0, id, DevCity.CITY, into.id, into.casualties.size() + " casualties near " + where(into));
                if (into.called) radioMass(into, null);
            }
        }
    }

    /** An officer who can see a casualty radios it in; otherwise a caller does, after the time a call takes. */
    private void callIn(Scene s) {
        for (long id : s.casualties) {
            if (!(g.actor(id) instanceof Npc v)) continue;
            for (Npc o : g.npcs) {
                if (!o.watch() || !o.alive || !o.loaded || o.ragdoll != 0 || o.distTo(v) > OFFICER_SEES || g.law.inCustody(o)) continue;
                if (!g.vox.sight(o.x, o.eyeY(), o.z, v.x, v.y + 0.4f, v.z)) continue;
                policeCalls++;
                call(s, o.name, o);
                return;
            }
        }
        boolean reported = false;
        for (long id : s.casualties) if (city.remains.bodies.get(id) instanceof Remains.Body b && b.phase != Remains.Phase.LYING) reported = true;
        if (reported) { call(s, "a reported body", null); return; }
        // a bystander has to actually see somebody down, then take the time to make the call - a body in an alley at
        // night nobody walks past stays there until somebody does
        if (s.seenAt < 0) { Npc w = witness(s); if (w != null) { s.seenAt = g.time; s.seenBy = w.name; } }
        if (s.seenAt >= 0 && g.time - s.seenAt >= CALL_DELAY) call(s, s.seenBy, null);
    }
    /** Somebody who'd pick up a phone and can see a casualty: not a casualty, not whoever put them there, not anyone
     *  still in the fight, not the Family (they don't call anybody), not a crook the player's at war with. */
    private Npc witness(Scene s) {
        if ((tick & 3) != 0) return null;
        for (long id : s.casualties) {
            if (!(g.actor(id) instanceof Npc v)) continue;
            for (Npc w : g.npcs) {
                if (w == v || !w.alive || !w.loaded || w.hostileToPlayer || w.fightTarget != 0 || w.ragdoll != 0 || s.casualties.contains(w.id)) continue;
                if (w.id == v.cs.lastAttacker || city.recovery.isDowned(w) || w.distTo(v) > WITNESS_SEES || g.law.inCustody(w)) continue;
                if (city.roles.crew(w.id) != null) continue;
                if (!g.vox.sight(w.x, w.eyeY(), w.z, v.x, v.y + 0.4f, v.z)) continue;
                return w;
            }
        }
        return null;
    }
    private void call(Scene s, String by, Npc officer) {
        if (s.called) return;
        s.called = true; s.calledBy = by;
        s.reportingOfficer = officer == null ? 0 : officer.id;
        int down = s.casualties.size();
        if (officer != null) {
            g.ai.say(officer, s.mass ? "Dispatch, mass casualty at " + where(s) + ", " + down + " down. Send every bus you've got."
                    : "Dispatch, I need EMS at " + where(s) + ". " + (down == 1 ? "One down." : down + " down."));
            // the bodies are on the record now: the police at the scene saw them
            for (long id : s.casualties) if (city.remains.bodies.get(id) instanceof Remains.Body b) city.remains.report(b, "Officer " + officer.name);
        }
        g.state.commit("EmsCalled", officer == null ? 0 : officer.id, 0, DevCity.CITY, s.id, "EMS called to " + where(s) + " by " + by + " (" + down + " casualties)");
    }
    private void radioMass(Scene s, Npc officer) {
        for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && Math.hypot(o.x - s.x, o.z - s.z) < OFFICER_SEES) { g.ai.say(o, "It's a mass casualty. We need more buses down here."); break; }
    }

    /** Free crews sent to a called scene, up to what it wants: the nearest first. */
    private void staff(Scene s) {
        int need = 0;
        for (long id : s.casualties) if (needsCrew(id)) need++;
        int want = wanted(need), have = crewsOn(s);
        while (have < want) {
            Crew best = null; double near = Double.MAX_VALUE;
            for (Crew c : crews) {
                if (c.scene != 0 || !available(c)) continue;
                Npc l = (Npc) g.actor(c.lead);
                double d = Math.hypot(l.x - s.x, l.z - s.z);
                if (d < near) { near = d; best = c; }
            }
            if (best == null && have == 0) best = offTheDead(s);
            if (best == null) break;
            best.scene = s.id;
            have++;
            Npc l = (Npc) g.actor(best.lead);
            if (!l.loaded) g.ai.reload(l);
            if (g.actor(best.partner) instanceof Npc p && p.alive && !p.loaded) g.ai.reload(p);
            g.ai.say(l, s.mass ? "Mass casualty. We're rolling." : "Copy, en route.");
            g.state.commit("EmsDispatched", best.lead, 0, DevCity.CITY, s.id, "crew " + (best.index + 1) + " to " + where(s));
        }
    }
    /** For checks: which scene has this casualty, and what every crew is up to. */
    public String describe(Npc v) {
        StringBuilder sb = new StringBuilder();
        Scene mine = null;
        for (Scene s : scenes.values()) if (s.casualties.contains(v.id)) mine = s;
        sb.append(mine == null ? "in no scene" : "scene " + mine.id + (waiting(mine) ? " waiting" : " not waiting"));
        sb.append(", downed ").append(city.recovery.downed.containsKey(v.id)).append(", needs a crew ").append(needsCrew(v.id));
        for (Crew c : crews) {
            Scene at = scenes.get(c.scene);
            sb.append(String.format("; crew %d scene %d%s patient %d fit %b hands %b/%b", c.index + 1, c.scene, at != null && waiting(at) ? " (waiting)" : "", c.patient,
                    g.actor(c.lead) instanceof Npc l && fit(l), city.remains.handsFull(c.lead), city.remains.handsFull(c.partner)));
        }
        return sb.toString();
    }
    /** Whether someone at a scene can still be saved and nobody is on the way to them. */
    private boolean waiting(Scene s) {
        for (long id : s.casualties) if (city.recovery.downed.containsKey(id) && needsCrew(id) && !coming(id)) return true;
        return false;
    }
    /**
     * Nobody free and someone still breathing: the nearest crew that's only fetching corpses gets pulled off them. People
     * used to bleed out alone while three crews stood round the dead like a bloody funeral.
     */
    private Crew offTheDead(Scene s) {
        if (!waiting(s)) return null;
        Crew best = null; double near = Double.MAX_VALUE;
        for (Crew c : crews) {
            Scene at = scenes.get(c.scene);
            if (at == null || at == s || c.patient != 0 || waiting(at)) continue;
            if (!(g.actor(c.lead) instanceof Npc l) || !fit(l) || city.remains.handsFull(c.lead) || city.remains.handsFull(c.partner)) continue;
            double d = Math.hypot(l.x - s.x, l.z - s.z);
            if (d < near) { near = d; best = c; }
        }
        if (best != null) { city.remains.callOff(best.lead); city.remains.callOff(best.partner); }
        return best;
    }
    /** A casualty a crew should see to: the downed the police aren't bringing in and the player isn't answering, and the dead. */
    private boolean needsCrew(long id) {
        if (!(g.actor(id) instanceof Npc v)) return false;
        if (city.recovery.downed.containsKey(id)) return city.recovery.revivable(v) && !playerOnCall(id);
        return city.remains.bodies.containsKey(id);
    }
    private boolean playerOnCall(long id) { return city.tasks.active != null && city.tasks.active.def.id().equals("aid_call") && city.tasks.active.target == id; }
    /** The closest free lead for a caller without an assigned scene. */
    public Npc responder(float x, float z) {
        Npc best = null;
        for (Crew crew : crews) {
            if (crew.scene != 0 || !available(crew)) continue;
            Npc lead = (Npc) g.actor(crew.lead);
            if (lead.duty == null && (best == null || lead.distTo(x, z) < best.distTo(x, z))) best = lead;
        }
        return best;
    }
    private boolean available(Crew c) {
        if (!(g.actor(c.lead) instanceof Npc l) || !fit(l)) return false;
        if (l.duty != null && l.duty.kind != Duty.Kind.TREAT && l.duty.kind != Duty.Kind.RECOVER_BODY) return false;
        return !city.remains.busy(l.id);
    }
    private boolean fit(Npc n) { return n.alive && n.fightTarget == 0 && n.ragdoll == 0 && n.hunt == null && !g.law.inCustody(n); }

    /** A crew on a scene: the living first, then the dead; the partner at the lead's side throughout. */
    private void work(Crew c, float dt) {
        Npc l = g.actor(c.lead) instanceof Npc x ? x : null;
        Npc p = g.actor(c.partner) instanceof Npc y ? y : null;
        Scene s = scenes.get(c.scene);
        // the hands come off unless the treatment below puts them back on this frame
        if (l != null) l.tending = 0;
        if (p != null) p.tending = 0;
        // a lead down or gone: the partner carries on alone (a crew is not stood down by losing one of its two)
        if ((l == null || !fit(l)) && p != null && fit(p)) { l = p; p = null; }
        else if (p != null && !fit(p)) p = null;
        // a body collected off-scene (one nobody grouped yet): the partner still goes with the lead
        if (s == null && l != null && fit(l) && city.remains.busy(l.id)) { follow(p, l, Duty.Kind.RECOVER_BODY, l.duty == null ? 0 : l.duty.incident, "with my partner"); return; }
        if (s == null || l == null || !fit(l)) { stand(c, l, p); return; }
        // treating: the patient picked, or the next one (the nearest downed nobody else has)
        Npc patient = c.patient != 0 && g.actor(c.patient) instanceof Npc v && city.recovery.downed.containsKey(v.id) && !v.alive && needsCrew(v.id) ? v : null;
        if (patient == null) {
            c.patient = 0; c.careSeconds = -1;
            double near = Double.MAX_VALUE;
            for (long id : s.casualties) {
                if (!city.recovery.downed.containsKey(id) || !needsCrew(id) || coming(id) || !(g.actor(id) instanceof Npc v) || v.alive) continue;
                if (g.time - city.recovery.downed.get(id) < 2) continue;
                double d = l.distTo(v);
                if (d < near) { near = d; patient = v; }
            }
            // A free pair already on scene can relieve a distant pair. Never interrupt hands-on care.
            if (patient == null && !city.remains.busy(l.id)) {
                Crew previous = null;
                for (Crew other : crews) {
                    if (other.scene != c.scene || other.patient == 0 || other.careSeconds >= 0
                            || !(g.actor(other.patient) instanceof Npc v) || v.alive
                            || !city.recovery.downed.containsKey(v.id) || !needsCrew(v.id)) continue;
                    double d = l.distTo(v);
                    if (d >= near || d > 12) continue;
                    if (g.actor(other.lead) instanceof Npc a && fit(a) && a.distTo(v) <= d + 8) continue;
                    if (g.actor(other.partner) instanceof Npc b && fit(b) && b.distTo(v) <= d + 8) continue;
                    previous = other; near = d; patient = v;
                }
                if (previous != null) previous.patient = 0;
            }
            if (patient != null) c.patient = patient.id;
        }
        if (patient != null && city.remains.busy(l.id)) {
            // on the way to a body, and somebody's still breathing ten yards off: the body waits. halfway into the bag, finish it
            // and with no kit left there's sod all they can do for them, so they might as well carry on
            var clinic = city.stores.get("clinic");
            if (clinic == null || clinic.stock("trauma_kit") < 1 || city.remains.handsFull(l.id) || p != null && city.remains.handsFull(p.id)) { c.patient = 0; patient = null; }
            else { city.remains.callOff(l.id); if (p != null) city.remains.callOff(p.id); l.duty = null; l.nextThink = 0; }
        }
        if (patient != null) { treat(c, l, p, patient, dt); return; }
        if (l.duty != null && l.duty.kind == Duty.Kind.TREAT && l.duty.incident != 0) { l.duty = null; l.nextThink = 0; }
        // the dead: Remains sends the lead (unitFor); the partner goes with them
        boolean bodies = false;
        for (long id : s.casualties) if (city.remains.bodies.containsKey(id)) bodies = true;
        if (city.remains.busy(l.id)) { follow(p, l, Duty.Kind.RECOVER_BODY, l.duty == null ? 0 : l.duty.incident, "with my partner"); return; }
        if (!bodies) {
            // Keep the dispatch while triage is pending, without sending another crew to a claimed patient.
            boolean pending = false;
            for (long id : s.casualties) if (needsCrew(id) && !coming(id)) { pending = true; break; }
            if (!pending) { stand(c, l, p); return; }
        }
        // waiting on a body still in the police's hands: stood by at the scene's edge
        if (l.distTo(s.x, s.z) > 12) {
            if (l.duty == null || Math.hypot(l.duty.x - s.x, l.duty.z - s.z) > 12) { l.duty = new Duty(Duty.Kind.TREAT, 0, s.x, s.z, l.yaw, true, g.time + 30, "responding to a scene"); l.nextThink = 0; }
            else l.duty.until = g.time + 30;
        }
        follow(p, l, Duty.Kind.TREAT, 0, "with my partner");
    }
    private boolean canReach(Npc medic, float x, float y, float z) {
        return medic.distTo(x, z) <= 1.3f && Math.abs(medic.y - y) < 1.6f
                && g.vox.sight(medic.x, medic.eyeY(), medic.z, x, y + 0.12f, z);
    }

    private void treat(Crew c, Npc l, Npc p, Npc patient, float dt) {
        var clinic = city.stores.get("clinic");
        if (c.careSeconds < 0 && (clinic == null || clinic.stock("trauma_kit") < 1)) { c.patient = 0; return; }
        if (!l.loaded) g.ai.reload(l);
        if (city.recovery.hot(patient)) {
            if(c.stagedFor!=patient.id) {
                // only counted once it's actually out loud: "Copy, en route" still hanging there swallowed it before
                String why=city.firearms.shotsNear(patient.x,patient.z,30,20)>0
                        ?"Shots near the patient. Hold back.":"Police still have a suspect nearby. Wait here.";
                g.ai.say(l,why);
                if(why.equals(l.speech)) c.stagedFor=patient.id;
            }
            // (EMS staging) shots fired near the patient lately: the crew holds back on their own side until it is safe
            float dx = l.x - patient.x, dz = l.z - patient.z, dl = (float) Math.max(0.1, Math.hypot(dx, dz));
            float sx = patient.x + dx / dl * Recovery.STAGE, sz = patient.z + dz / dl * Recovery.STAGE;
            Duty d = l.duty;
            if (d == null || d.kind != Duty.Kind.TREAT || d.incident != patient.id || Math.hypot(d.x - sx, d.z - sz) > 4) {
                l.duty = new Duty(Duty.Kind.TREAT, patient.id, sx, sz, 0, true, g.time + 5, "waiting for the scene to be made safe");
                l.duty.y = patient.y; l.nextThink = 0;
            } else d.until = g.time + 5;
            follow(p, l, Duty.Kind.TREAT, patient.id, "waiting for the scene to be made safe");
            return;
        }
        if(c.stagedFor==patient.id) g.ai.say(l,"Scene clear. Let's get to the patient.");
        c.stagedFor=0;
        // Close the gap before the last few metres, but never hold up
        // hands-on care or wait indefinitely for an obstructed partner.
        if (p != null && fit(p) && c.careSeconds < 0 && l.distTo(p) > 2.8f
                && l.distTo(patient) > 3.0f && l.distTo(patient) < 12 && p.distTo(patient) > l.distTo(patient)+1.4f
                && (p.duty == null || p.duty.kind == Duty.Kind.TREAT)) {
            if (c.rendezvousPatient != patient.id) {
                c.rendezvousPatient = patient.id;
                c.rendezvousUntil = g.time + Math.clamp((p.distTo(l)-2)/2.5, 2, 10);
            }
            if (g.time < c.rendezvousUntil) {
                if (l.duty == null || l.duty.target != 0 || l.duty.incident != patient.id || !"regrouping".equals(l.duty.why)) {
                    l.duty = new Duty(Duty.Kind.TREAT,patient.id,l.x,l.z,l.yaw,true,c.rendezvousUntil,"regrouping");
                    l.duty.y = l.y;
                    l.nextThink = 0;
                }
                follow(p,l,Duty.Kind.TREAT,patient.id,"closing up");
                return;
            }
        }
        // the lead kneels at the side of the chest (their own side of the body), the partner at the head, holding the airway:
        // where the chest and head are comes from the body as it lies
        float[] tor = g.reactions == null ? null : g.reactions.torso(patient);
        float chx = tor == null ? patient.x : tor[0], chy = tor == null ? patient.y + 0.22f : tor[1], chz = tor == null ? patient.z : tor[2];
        float hx = tor == null ? patient.x : tor[3], hy = tor == null ? patient.y + 0.2f : tor[4], hz = tor == null ? patient.z : tor[5];
        float ax = hx - chx, az = hz - chz, al = (float) Math.max(0.05, Math.hypot(ax, az));
        ax /= al; az /= al;                                       // along the body, toward the head
        float sx0 = -az, sz0 = ax;                                // across it
        if ((l.x - chx) * sx0 + (l.z - chz) * sz0 < 0) { sx0 = -sx0; sz0 = -sz0; }   // the lead's own side
        float ux = sx0, uz = sz0;
        float kx = chx + ux * 0.62f, kz = chz + uz * 0.62f;
        if (!g.vox.navigation.validPoint(kx, patient.y, kz, q -> true)) { kx = chx - ux * 0.62f; kz = chz - uz * 0.62f; ux = -ux; uz = -uz; }
        // Either qualified member can start care if the other is still routing around an obstacle.
        boolean there = canReach(l, chx, chy, chz);
        if (!there && p != null && canReach(p, chx, chy, chz)) {
            Npc arriving = l; l = p; p = arriving;
            there = true;
        }
        // Crowding can leave both medics just outside reach. Try other sides of the
        // torso after a few seconds nearby, keeping time for the mover to settle.
        if (there || l.distTo(chx, chz) > 3) c.approachPatient = 0;
        else {
            if (c.approachPatient != patient.id) {
                c.approachPatient = patient.id;
                c.nearbySince = g.time;
            }
            int retry = (int) ((g.time - c.nearbySince) / 4);
            if (retry > 0) {
                for (int i = 0; i < 8; i++) {
                    double angle = (retry * 3 + i) * Math.PI / 4;
                    float tx = chx + 0.56f * (float) Math.cos(angle), tz = chz + 0.56f * (float) Math.sin(angle);
                    if (!g.vox.navigation.validPoint(tx, patient.y, tz, q -> true)
                            || !g.vox.sight(tx, patient.y + 1.2f, tz, chx, chy + 0.12f, chz)) continue;
                    kx = tx; kz = tz; break;
                }
            }
        }
        if (there) {
            if (c.careSeconds < 0) {
                if (!city.stores.take(clinic, "trauma_kit", 1)) { c.patient = 0; return; }
                c.careSeconds = 0; c.partnerSpoke = false;
                g.ai.say(l, "Stay with me...");
            }
            // Only physical contact counts. Staging, rerouting and reloading must not advance care.
            c.careSeconds += dt;
            l.tending = patient.id; l.tendStyle = rpg.actor.Actor.TEND_PRESS; l.tendX = chx; l.tendY = chy; l.tendZ = chz;
            l.wantYaw = (float) Math.atan2(l.x - chx, l.z - chz);
            if (p != null && p.alive && p.distTo(hx, hz) < 1.3f) {
                // at the head: hands either side of the jaw (a little short of the crown, toward the neck)
                p.tending = patient.id; p.tendStyle = rpg.actor.Actor.TEND_PRESS; p.tendX = hx - ax * 0.12f; p.tendY = hy; p.tendZ = hz - az * 0.12f;
                p.wantYaw = (float) Math.atan2(p.x - hx, p.z - hz);
                if (!c.partnerSpoke && c.careSeconds > 1.5) { c.partnerSpoke = true; g.ai.say(p, "Pressure on. I've got the bleed."); }
            }
            if (c.careSeconds >= TREAT_SECONDS) {
                city.recovery.treat(patient, l);
                c.patient = 0; c.careSeconds = -1;
                l.tending = 0; if (p != null) p.tending = 0;
                if (l.duty != null && l.duty.kind == Duty.Kind.TREAT) { l.duty = null; l.nextThink = 0; }
                return;
            }
        }
        Duty d = l.duty;
        if (d == null || d.kind != Duty.Kind.TREAT || d.incident != patient.id || Math.hypot(d.x - kx, d.z - kz) > 0.6f || Math.abs(d.y - patient.y) > 1) {
            l.duty = new Duty(Duty.Kind.TREAT, patient.id, kx, kz, 0, true, g.time + 5, "attending a patient");
            l.duty.within = 0.5f; l.duty.y = patient.y; l.duty.target = patient.id; l.nextThink = 0;
        } else d.until = g.time + 5;
        // don't leave your partner eating dust: walk till they've caught up, for a while anyway, then run together
        if (c.pacedFor != patient.id) { c.pacedFor = patient.id; c.paceUntil = g.time + 10; }
        l.duty.run = !(p != null && fit(p) && !there && g.time < c.paceUntil && l.distTo(p) > 4 && p.distTo(patient) > l.distTo(patient) + 2);
        // the partner to the head, kneeling beyond it facing down the body
        if (p != null && fit(p) && (p.duty == null || p.duty.kind == Duty.Kind.TREAT || p.duty.kind == Duty.Kind.RECOVER_BODY)) {
            // Match the lead's approach until the pair can fan out around the body.
            if(!there && l.distTo(patient)>12 && p.distTo(l)>2.4f) {
                follow(p,l,Duty.Kind.TREAT,patient.id,"closing up");
                return;
            }
            float fx = hx + ax * 0.5f, fz = hz + az * 0.5f;
            if (!g.vox.navigation.validPoint(fx, patient.y, fz, q -> true)) { follow(p, l, Duty.Kind.TREAT, patient.id, "attending a patient"); return; }
            Duty pd = p.duty;
            if (pd == null || pd.kind != Duty.Kind.TREAT || pd.incident != patient.id || Math.hypot(pd.x - fx, pd.z - fz) > 0.6f) {
                if (!p.loaded && l.loaded) g.ai.reload(p);
                p.duty = new Duty(Duty.Kind.TREAT, patient.id, fx, fz, 0, true, g.time + 5, "attending a patient");
                p.duty.within = 0.55f; p.duty.y = patient.y; p.duty.target = patient.id; p.nextThink = 0;
            } else pd.until = g.time + 5;
        }
    }
    /** The partner at the lead's shoulder (a step to their right), on the same job. */
    private void follow(Npc p, Npc l, Duty.Kind kind, long incident, String why) {
        if (p == null || !fit(p)) return;
        if (p.duty != null && p.duty.kind != Duty.Kind.TREAT && p.duty.kind != Duty.Kind.RECOVER_BODY) return;
        if (!p.loaded && l.loaded) g.ai.reload(p);
        // During transport the partner follows the carrier, not the distant drop-off point.
        boolean transport = kind == Duty.Kind.RECOVER_BODY && city.remains.bodies.get(incident) instanceof Remains.Body body
                && body.phase == Remains.Phase.CARRYING;
        boolean enRoute = !"closing up".equals(why) && !transport && l.duty != null && !l.duty.arrived();
        float tx = enRoute ? l.duty.x : l.x, tz = enRoute ? l.duty.z : l.z;
        // Use the direction of travel so a glance to the side cannot reverse the approach.
        float yaw = enRoute && l.distTo(tx,tz)>2 ? (float)Math.atan2(l.x-tx,l.z-tz) : l.yaw;
        float rx = (float) Math.cos(yaw), rz = (float) -Math.sin(yaw);
        float fx = tx + rx * 1.1f, fz = tz + rz * 1.1f;
        if (!g.vox.navigation.validPoint(fx, l.y, fz, q -> true)) { fx = tx - rx * 1.1f; fz = tz - rz * 1.1f; }
        if (!g.vox.navigation.validPoint(fx, l.y, fz, q -> true)) { fx = l.x; fz = l.z; }
        Duty d = p.duty;
        if (d == null || d.kind != kind || d.incident != incident || Math.hypot(d.x - fx, d.z - fz) > 1.1f
                || d.arrived() && p.distTo(l)>2.6f) {
            p.duty = new Duty(kind, incident, fx, fz, l.yaw, true, g.time + 5, why);
            p.duty.within=.85f;
            p.duty.y = enRoute ? l.duty.y : l.y; p.nextThink = 0;
        } else d.until = g.time + 5;
    }
    /** Back to the hospital: their own duties cleared (the routine walks them back to the bay). */
    private void stand(Crew c, Npc l, Npc p) {
        c.patient = 0;
        c.scene = 0;
        c.rendezvousPatient=0;
        c.pacedFor=0;
        c.careSeconds = -1;
        for (Npc n : new Npc[]{l, p}) if (n != null && n.duty != null && !city.remains.busy(n.id)
                && (n.duty.kind == Duty.Kind.TREAT || n.duty.kind == Duty.Kind.RECOVER_BODY)) {
            n.duty = null;
            n.nextThink = 0;
        }
        if (p != null && p.duty != null && p.duty.kind == Duty.Kind.RECOVER_BODY && !city.remains.busy(p.id)) { p.duty = null; p.nextThink = 0; }
    }

    /**
     * The crew lead to collect a body (Remains): a crew on the body's scene and not busy with another, else the nearest free
     * crew (a body nobody grouped yet). Null: every crew is committed; the body waits.
     */
    public Npc unitFor(Npc body, long unavailable) {
        Scene s = sceneOf(body.id);
        Npc best = null; double near = Double.MAX_VALUE;
        for (Crew c : crews) {
            if (c.patient != 0) continue;
            Npc l = g.actor(c.lead) instanceof Npc lead && fit(lead) ? lead :
                    g.actor(c.partner) instanceof Npc partner && fit(partner) ? partner : null;
            if (l == null || l.id == unavailable || city.remains.busy(l.id)) continue;
            if (s != null ? c.scene != s.id : c.scene != 0) continue;
            if (l.duty != null && l.duty.kind != Duty.Kind.TREAT) continue;
            double d = l.distTo(body);
            if (d < near) { near = d; best = l; }
        }
        if (best != null && best.duty != null && best.duty.kind == Duty.Kind.TREAT) best.duty = null;
        return best;
    }

    String where(Scene s) { var p = DevCity.placeAt(s.x, s.z); return p == null ? "the street" : p.name; }

    // ------------------------------------------------------------------ save
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> rows = new ArrayList<>();
        for (Scene s : scenes.values()) rows.add(List.of(s.id, s.x, s.z, g.time - s.openedAt, g.time - s.lastAt, new ArrayList<>(s.casualties), s.called, s.mass, s.calledBy, s.reportingOfficer));
        m.put("scenes", rows);
        List<Object> out = new ArrayList<>();
        List<Object> treatments = new ArrayList<>();
        for (Crew c : crews) {
            out.add(c.scene);
            // An en-route crew also keeps its patient's recovery window open across loading.
            if (c.patient != 0)
                treatments.add(List.of(c.index, c.patient, c.careSeconds));
        }
        m.put("treatments", treatments);
        m.put("crews", out);
        m.put("next", nextScene);
        m.put("stats", List.of(opened, massScenes, policeCalls));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        scenes.clear();
        for (Object o : (List<Object>) m.getOrDefault("scenes", List.of())) {
            List<Object> l = (List<Object>) o;
            Scene s = new Scene(((Number) l.get(0)).longValue(), ((Number) l.get(1)).floatValue(), ((Number) l.get(2)).floatValue(), g.time - ((Number) l.get(3)).doubleValue());
            s.lastAt = g.time - ((Number) l.get(4)).doubleValue();
            for (Object c : (List<Object>) l.get(5)) s.casualties.add(((Number) c).longValue());
            s.called = (Boolean) l.get(6); s.mass = (Boolean) l.get(7); s.calledBy = String.valueOf(l.get(8));
            s.reportingOfficer = l.size() > 9 ? ((Number) l.get(9)).longValue() : 0;
            scenes.put(s.id, s);
        }
        List<Object> out = (List<Object>) m.getOrDefault("crews", List.of());
        for (int i = 0; i < crews.size(); i++) {
            Crew c = crews.get(i);
            c.patient = 0; c.careSeconds = -1; c.partnerSpoke = false;
            c.scene = i < out.size() && scenes.containsKey(((Number) out.get(i)).longValue()) ? ((Number) out.get(i)).longValue() : 0;
            // a crew out when the game was saved is sent again from the scene's record (their duties are not saved mid-way)
            for (long id : new long[]{c.lead, c.partner}) if (g.actor(id) instanceof Npc n && n.duty != null && (n.duty.kind == Duty.Kind.TREAT)) n.duty = null;
        }
        // A kit is consumed at the first contact. Resume that treatment without charging twice.
        for (Object row : (List<Object>) m.getOrDefault("treatments", List.of())) {
            List<?> values = (List<?>) row;
            int index = ((Number) values.get(0)).intValue();
            if (index < 0 || index >= crews.size()) continue;
            Crew c = crews.get(index);
            long patient = ((Number) values.get(1)).longValue();
            Scene scene = scenes.get(c.scene);
            if (scene == null || !scene.casualties.contains(patient) || coming(patient)) continue;
            double elapsed = ((Number) values.get(2)).doubleValue();
            if (c.patient != 0 || !Double.isFinite(elapsed)) continue;
            c.patient = patient;
            c.careSeconds = elapsed < 0 ? -1 : Math.min(TREAT_SECONDS, elapsed);
            c.partnerSpoke = c.careSeconds > 1.5;
        }
        nextScene = ((Number) m.getOrDefault("next", 1)).longValue();
        List<Object> st = (List<Object>) m.getOrDefault("stats", List.of(0, 0, 0));
        opened = ((Number) st.get(0)).longValue(); massScenes = ((Number) st.get(1)).longValue(); policeCalls = ((Number) st.get(2)).longValue();
    }
}
