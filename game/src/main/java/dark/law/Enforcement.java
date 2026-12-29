package dark.law;

import dark.City;
import dark.Data;
import dark.ai.Residents;
import dark.econ.Money;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;

/**
 * The unified warrant and enforcement framework. Every offence is an incident with private ground truth; the
 * police know only what reports, officers' own observation and discovered evidence tell them. Wanted level (stars),
 * identification stage, district Heat, warrants, bounty and notoriety are all projections of these records - never six
 * meters to be set on their own.
 *
 * <ul>
 * <li>Incidents: time, district, offence, severity, the private culprit. An undiscovered incident creates no stars,
 * warrant or notoriety. An anonymous report opens a district investigation without naming anyone.</li>
 * <li>Identification: each report carries its source, the attribute seen (the clothes, from the inherited witness
 * description), confidence and reliability. Confidence combines across independent sources only - copies of one source
 * never count twice. Stages: unknown, person of interest, suspected offender, confirmed identity, warrant issued. A
 * wrongly linked suspect can be cleared without deleting the incident.</li>
 * <li>Warrants and obligations: a confirmed custody offence produces a warrant; a fine-only offence a citation. Each
 * liability is its own obligation (fine dollars or custody minutes) resolved separately: paying a fine never settles
 * custody, serving custody never pays a fine, and a void case leaves its audit trail.</li>
 * <li>Identification Heat: five channels - appearance, clothing, weapon, associate, surveillance - each recorded with its
 * source. Recognition compares what an officer can see now against the description (missing channels are unknown, not
 * mismatches), accumulating over time with hysteresis: unaware, observant, suspicious, investigating, recognized, engaged,
 * contact lost.</li>
 * <li>Pursuit: 0-6 stars. Each incident has an authorized tier from its offence (6.7) and a peak that never falls; tiers 5
 * and 6 need a new severe-threat observation after the tier below. Losing contact turns pursuit into a search with a
 * budget; with no new information the search goes dormant - the warrant and the peak stay.</li>
 * <li>Investigations: a reported incident gets real officer tasks (assess, secure, interview, review recordings, inspect,
 * report) with progress, done near the scene or abstractly while unloaded - never inventing proof.</li>
 * <li>Perimeters: case-linked world records (scene, investigation, containment, search, residual Heat) with expiry.</li>
 * <li>Heat: two districts, each a bounded value raised by reports and decaying on the world clock. It never makes anyone
 * guilty or clears a warrant.</li>
 * <li>Notoriety: institutional (warrants) and public (news) counted once per event, from communicated facts only.</li>
 * <li>A single dispatcher allocates finite patrol, tactical and reserve rosters (6.6) by tier, from declared entry points.</li>
 * </ul>
 */
public final class Enforcement {
    public enum Stage { UNKNOWN, PERSON_OF_INTEREST, SUSPECTED, CONFIRMED, WARRANT }
    public enum Pursuit { UNDETECTED, INVESTIGATING, SEARCHING, PURSUING, CONTAINMENT, DORMANT, RESOLVED }
    /** The districts: DevCity's two, then DevTown's two (each with its own Heat). */
    public static final String[] DISTRICTS = {"Westside", "Downtown", "North DevTown", "South DevTown"};
    /** Which police department each district belongs to. */
    public static final String[] DEPARTMENT_OF = {DevCity.CITY, DevCity.CITY, DevCity.TOWN, DevCity.TOWN};
    /** Each department's officers (resident keys). Either answers anywhere when called. One and two stars end at the county line, three and up don't. */
    static final String[][] UNITS = {{"officer", "officer2"}, {"townOfficer", "townOfficer2"}};
    public static final int MAX_STARS = 6;
    /** The officer awareness stages (6.1). */
    public enum Awareness { UNAWARE, OBSERVANT, SUSPICIOUS, INVESTIGATING, RECOGNIZED, ENGAGED, CONTACT_LOST }
    /** What the star row shows: the phase projected from the case, separate from the tier (6.1 presentation contract). */
    public enum Phase { NONE, OUTLINED, DEVELOPED, FILLED, FLASHING, RESIDUAL }
    public static final String[] CHANNELS = {"appearance", "clothing", "weapon", "associate", "surveillance"};
    public static final String[] TASKS = {"Assess the scene", "Secure the area", "Interview witnesses", "Review recordings", "Inspect evidence", "Prepare the report"};

    public static final class Report {
        public final long id, incident, suspect; public final String source, attribute; public final float confidence, reliability; public final double minutes;
        Report(long id, long incident, String source, long suspect, String attribute, float confidence, float reliability, double minutes) {
            this.id = id; this.incident = incident; this.source = source; this.suspect = suspect; this.attribute = attribute; this.confidence = confidence; this.reliability = reliability; this.minutes = minutes;
        }
    }
    /** What the police hold linking one person to one incident: the best word of each independent source. */
    public static final class Link {
        public final long suspect;
        public final Map<String, Float> sources = new LinkedHashMap<>();
        public Stage stage = Stage.UNKNOWN;
        public boolean cleared;
        public String attire;
        /** The description per identification channel (appearance, clothing, weapon, associate) as reported. */
        public final Map<String, String> desc = new LinkedHashMap<>();
        Link(long suspect) { this.suspect = suspect; }
        public float confidence() { float miss = 1; for (float v : sources.values()) miss *= 1 - Math.max(0, Math.min(1, v)); return 1 - miss; }
        public boolean observed() { for (String s : sources.keySet()) if (s.startsWith("officer:") || s.startsWith("jail:")) return true; return false; }
    }
    public static final class Incident {
        public final long id; public final double minutes; public final int district; public final String kind; public final int severity;
        /** Private ground truth: who did it. Never read by enforcement decisions - only by debugging and tests. */
        final long truth;
        /** (debugging and the checks only) */
        public long truth() { return truth; }
        public final float x, z;
        public boolean discovered;
        /** Patrol found the building locked and asked for tactical (Command: patrol does not breach). */
        public boolean tacticalRequested;
        public final List<Report> reports = new ArrayList<>();
        public final Map<Long, Link> links = new LinkedHashMap<>();
        public Pursuit pursuit = Pursuit.UNDETECTED;
        public int stars;
        public double lastContact = -1, searchUntil = -1;
        public float lastX, lastZ;
        public boolean newsDone;
        /** Seconds its report has been held for the detective (starts again on a load). */
        transient float canvassUntil;
        /** The authorized response tier (6.7) and the peak it has reached (never lowered; 6.3). */
        public int tier, peak;
        /** Tier kept as red heat after the search ends. 0 = none. */
        public int retained;
        /** World minute the heat runs out. An hour a star. */
        public double heatUntil = -1;
        /** Whether a confirmed contact happened before the current search (pre-contact investigation vs lost contact). */
        public boolean hadContact;
        public long victim;
        /** Done to a copper. Kept here: the copper might not be around later to ask. */
        public boolean badge;
        public long commodityFine;
        /** Officers who have been told of the case (dispatch communication; nobody else recognises from it). */
        public final Set<Long> informed = new LinkedHashSet<>();
        /** Observed companions at the incident (association, not evidence of the offence). */
        public final Set<Long> associates = new LinkedHashSet<>();
        /** The investigation's tasks, in order, with progress 0..1. */
        public final List<Task> tasks = new ArrayList<>();
        /** What a configured camera recorded at the time (a sensor observation: the subject, appearance, clothing). */
        final List<String[]> footage = new ArrayList<>();
        /** What each person responsible wore at the time, slot by slot (the garment's line, "" for nothing): what anyone who
         * saw them could describe. Read only through a sighted report, never directly by enforcement. */
        final Map<Long, Map<String, String>> outfit = new LinkedHashMap<>();
        /** What the rest of them looked like at the time: skin, build, hair, shoes. A haircut afterwards doesn't rewrite history. */
        final Map<Long, Map<String, String>> seen = new LinkedHashMap<>();
        Incident(long id, double minutes, int district, String kind, int severity, long truth, float x, float z) { this.id = id; this.minutes = minutes; this.district = district; this.kind = kind; this.severity = severity; this.truth = truth; this.x = x; this.z = z; }
    }
    public static final class Obligation {
        public final long id, incident, suspect; public final String kind; public final long amount; public long paid; public String status = "OUTSTANDING";
        boolean previouslySentenced;
        /** The player told an officer no on this one: owed, not chased. */
        public boolean refused;
        Obligation(long id, long incident, long suspect, String kind, long amount) { this.id = id; this.incident = incident; this.suspect = suspect; this.kind = kind; this.amount = amount; }
        public long owed() { return status.equals("OUTSTANDING") && kind.equals("FINE") ? amount - paid : 0; }
        public boolean live() { return status.equals("OUTSTANDING") || status.equals("SERVING"); }
    }
    public static final class Warrant {
        public final long id, suspect; public final int severity; public final String jurisdiction; public final double issued;
        public final List<Long> incidents = new ArrayList<>(), obligations = new ArrayList<>();
        public String status = "OUTSTANDING";
        /** A public capture reward: schema kept, collection deferred in DevCity - always 0 here. */
        public long captureReward;
        Warrant(long id, long suspect, int severity, String jurisdiction, double issued) { this.id = id; this.suspect = suspect; this.severity = severity; this.jurisdiction = jurisdiction; this.issued = issued; }
        public boolean enforceable() { return status.equals("OUTSTANDING"); }
    }

    /** One investigation task: its officer, its progress. */
    public static final class Task {
        public final String kind; public float progress; public long officer;
        /** Where the work is done, when it isn't the scene itself (a trail's end). NaN: at the scene. */
        public float x = Float.NaN, z = Float.NaN;
        private float bestDistance=Float.POSITIVE_INFINITY;
        private double advancedAt;
        Task(String kind) { this.kind = kind; }
        float tx(Incident in) { return Float.isNaN(x) ? in.x : x; }
        float tz(Incident in) { return Float.isNaN(z) ? in.z : z; }
        public boolean done() { return progress >= 1; }
    }
    /** A case-linked perimeter (6.1): a world-space record, never a circle on the player's hidden position. */
    public static final class Perimeter {
        public final long id, incident; public final String type; public final int district;
        public float x, z, r; public String status = "ACTIVE"; public double expires; public int revision;
        public final Set<Long> units = new LinkedHashSet<>();
        public long backup, interviewing;
        /** Stood in the middle of it when we walked in. Gets asked before anybody shoos them out. */
        long found; double lookUntil, foundUntil;
        public int warnings;
        double nextStaff, nextStatement;
        public boolean charged;
        double nextWarning, nextCrowd, nextConfer;
        int conferred;
        Perimeter(long id, long incident, String type, int district, float x, float z, float r, double expires) { this.id = id; this.incident = incident; this.type = type; this.district = district; this.x = x; this.z = z; this.r = r; this.expires = expires; }
        public boolean active() { return status.equals("ACTIVE"); }
    }
    /** One officer's awareness of the player (local memory; 6.1 officer awareness). */
    public static final class Aware { public Awareness stage = Awareness.UNAWARE; public float score; public double seen = -1; }

    private final Rpg g;
    private final City city;
    public final List<Perimeter> perimeters = new ArrayList<>();
    public final Map<Long, Aware> awareness = new LinkedHashMap<>();
    /** The rosters (6.6): resident keys per roster, and where each roster enters the world. */
    public final Map<String, List<String>> rosters = new LinkedHashMap<>();
    public final Map<String, String> entryPoints = new LinkedHashMap<>();
    final Map<String, Float> channelWeight = new LinkedHashMap<>();
    /** Officers moved to an investigation: their own post, restored when the task ends. */
    private final Map<Long, float[]> posts = new LinkedHashMap<>();
    final float recognise, forget;
    public final Map<Long, Incident> incidents = new LinkedHashMap<>();
    public final Map<Long, Warrant> warrants = new LinkedHashMap<>();
    public final Map<Long, Obligation> obligations = new LinkedHashMap<>();
    public final double[] heat = new double[DISTRICTS.length];
    public double notorietyInstitutional, notorietyPublic;
    private final Set<String> notorietyEvents = new LinkedHashSet<>(), provenance = new LinkedHashSet<>();
    private final Set<Long> payments = new LinkedHashSet<>();
    /** Temporary local restrictions after a significant known incident: store id -> game minute it lifts. */
    public final Map<String, Double> restrictions = new LinkedHashMap<>();
    public final List<String> history = new ArrayList<>();
    /** The dispatcher's assignments: unit -> incident. */
    public final Map<Long, Long> assigned = new LinkedHashMap<>();
    private long seq = 1;
    private double heatAt = -1;
    public long reportsRejected;

    // tuning (data: "enforcement")
    final float poi, suspected, confirmed, contactRange, searchSeconds, heatDecay, heatPerReport;
    final int confirmSources;

    public Enforcement(Rpg g, City city) {
        this.g = g; this.city = city;
        var m = Data.obj("enforcement");
        poi = (float) Data.num(m, "personOfInterest", 0.35); suspected = (float) Data.num(m, "suspected", 0.65); confirmed = (float) Data.num(m, "confirmed", 0.85);
        confirmSources = (int) Data.lng(m, "confirmSources", 2);
        contactRange = (float) Data.num(m, "contactRange", 28); searchSeconds = (float) Data.num(m, "searchSeconds", 30);
        heatDecay = (float) Data.num(m, "heatPerHour", 5); heatPerReport = (float) Data.num(m, "heatPerReport", 5);
        recognise = (float) Data.num(m, "recognise", 0.55); forget = (float) Data.num(m, "forget", 0.3);
        Map<String, Object> ro = Data.obj(m, "rosters");
        for (var e : ro.entrySet()) { List<String> l = new ArrayList<>(); for (Object o : (List<?>) e.getValue()) l.add(String.valueOf(o)); rosters.put(e.getKey(), l); }
        if (rosters.isEmpty()) rosters.put("patrol", List.of("officer", "officer2", "townOfficer", "townOfficer2"));
        Data.obj(m, "entryPoints").forEach((k, v) -> entryPoints.put(k, String.valueOf(v)));
        Data.obj(m, "channels").forEach((k, v) -> channelWeight.put(k, ((Number) v).floatValue()));
    }

    public static int district(double x, double z) {
        if (!DevCity.inCity(x, z)) return -1;
        if (x >= DevCity.BORDER) return z < (DevCity.CITY0 + DevCity.CITY1) / 2.0 ? 2 : 3;
        return x < DevCity.road(2) + DevCity.ROAD / 2.0 ? 0 : 1;
    }
    /** The police department that owns a place (DevCity's outside the grid, where nobody patrols). */
    public static String department(int district) { return district < 0 ? DevCity.CITY : DEPARTMENT_OF[district]; }
    public static String districtName(int d) { return d < 0 ? "the outskirts" : DISTRICTS[d]; }
    /** The middle of a district (for its name on the map). */
    public static float[] districtCentre(int d) {
        float mid = (DevCity.CITY0 + DevCity.CITY1) / 2f, w = DevCity.road(2) + DevCity.ROAD / 2f;
        return switch (d) {
            case 0 -> new float[]{(DevCity.CITY0 + w) / 2, mid};
            case 1 -> new float[]{(w + DevCity.BORDER) / 2, mid};
            case 2 -> new float[]{(DevCity.BORDER + DevCity.CITY1) / 2f, (DevCity.CITY0 + mid) / 2};
            default -> new float[]{(DevCity.BORDER + DevCity.CITY1) / 2f, (mid + DevCity.CITY1) / 2};
        };
    }
    /** A police officer (on the department's roster, or a officer by role). */
    public boolean isOfficer(long id) { return g.actor(id) instanceof rpg.ai.Npc n && (n.role == rpg.ai.Npc.Role.GUARD || n.role == rpg.ai.Npc.Role.OFFICER); }

    // ------------------------------------------------------------------ incidents and reports
    /** An offence happened (Law.crime): the incident on record, undiscovered until someone reports it. A spree is one incident. */
    /**
     * An id for an incident not opened by a crime's own event (an escape, a console case): taken from the event log, the
     * namespace every crime's incident is keyed in. (Entity and request ids are other counters: an escape numbered from
     * them landed on an old, resolved crime with the same number and was folded into it, never pursued.)
     */
    public long newIncidentId(String kind, long who) {
        long id;
        do id = g.state.commit("IncidentOpened", who, 0, DevCity.CITY, 0, kind).id(); while (incidents.containsKey(id));
        return id;
    }
    public Incident incident(long id, String kind, Actor culprit, float x, float z) {
        Incident in = incidents.get(id);
        if (in != null) {
            // a spree that carries on somewhere else is still seen by the cameras there, and trips that building's alarm
            if (culprit != null) { in.outfit.putIfAbsent(culprit.id, outfitOf(culprit)); in.seen.putIfAbsent(culprit.id, looksOf(culprit)); security(in, kind, culprit, x, z); }
            return in;
        }
        CityLaw.Offence o = city.law.offence(kind);
        int severity = Math.max(1, o.custody() > 0 ? 1 + o.custody() / 2 + (kind.equals("ASSAULT") || kind.equals("ARMED_ASSAULT") || kind.equals("MURDER") ? 1 : 0) : 1);
        in = new Incident(id, g.state.minutes, district(x, z), kind, severity, culprit == null ? 0 : culprit.id, x, z);
        in.tier = Math.max(1, Math.min(MAX_STARS, o.tier()));
        incidents.put(id, in);
        if (culprit != null) {
            in.outfit.put(culprit.id, outfitOf(culprit)); in.seen.put(culprit.id, looksOf(culprit));
            // every operational camera that sees the person responsible records them on its building's tape;
            // the investigation knows which tapes to pull, not what is on them until they are reviewed
            security(in, kind, culprit, x, z);
            for (Npc n : g.npcs) if (n.alive && n.companionOf == culprit.id && n.distTo(culprit) < 14) in.associates.add(n.id);
        }
        return in;
    }

    /** The cameras that see it record it (the case keeps which tapes), then live feeds and alarms report it. */
    void security(Incident in, String kind, Actor culprit, float x, float z) {
        var recorded = city.security.incident(in.id, kind, culprit, x, z);
        for (var r : recorded) in.footage.add(new String[]{String.valueOf(r.id), String.valueOf(r.camera)});
        city.security.after(in.id, kind, x, z, recorded);
        if (!recorded.isEmpty() && in.discovered && in.tasks.stream().noneMatch(t -> t.kind.equals("Review recordings")))
            in.tasks.add(new Task("Review recordings"));
    }

    /**
     * A report about an incident (a witness's account, an officer's own observation, the jail's record, discovered evidence,
     * an anonymous tip). Duplicate copies of the same source's report change nothing. Returns false if it was a duplicate.
     */
    public boolean report(long incidentId, String source, long suspect, String attribute, float confidence, float reliability) {
        return reportWith(incidentId, source, suspect, attribute == null ? Map.of() : Map.of("clothing", attribute), confidence, reliability);
    }
    /** A report carrying a description per channel (appearance, clothing, weapon, associate). */
    public boolean reportWith(long incidentId, String source, long suspect, Map<String, String> attrs, float confidence, float reliability) {
        String attribute = attrs.get("clothing");
        Incident in = incidents.get(incidentId);
        if (in == null) return false;
        if (source.startsWith("witness:") && source.substring(8).matches("\\d+") && city.roles.tight(Long.parseLong(source.substring(8)))) { reportsRejected++; return false; }
        // a case closed unidentified for this person cannot be reopened by a late report, a copied tape or a reload
        if (suspect != 0 && closed.contains(incidentId + "#" + suspect)) { reportsRejected++; return false; }
        if (!provenance.add(source + "@" + incidentId + "#" + suspect)) { reportsRejected++; return false; }
        Report r = new Report(seq++, incidentId, source, suspect, attribute, confidence, reliability, g.state.minutes);
        in.reports.add(r);
        boolean first = !in.discovered;
        in.discovered = true;
        if (in.pursuit == Pursuit.UNDETECTED || in.pursuit == Pursuit.DORMANT && suspect != 0) in.pursuit = Pursuit.INVESTIGATING;
        if (first && in.district >= 0) heat[in.district] = Math.min(100, heat[in.district] + heatPerReport * in.tier);   // once a crime. Ten people calling in the same punch-up used to set the whole street on fire
        if (first) log("incident " + incidentId + " (" + city.law.offence(in.kind).label() + ") discovered in " + districtName(in.district) + " via " + sourceWord(source));
        if (suspect != 0) {
            Link l = in.links.computeIfAbsent(suspect, Link::new);
            if (l.cleared) return true;   // a cleared suspect stays cleared unless the case is reopened by a supervisor
            // one source counts once however many copies of its account arrive (the best of its own words is kept)
            l.sources.merge(source, confidence * reliability, Math::max);
            if (attribute != null && !attribute.isBlank()) l.attire = attribute;
            Map<String, String> worn = in.outfit.get(suspect);
            boolean masked = worn != null && !worn.getOrDefault("mask", "").isEmpty();
            for (var e : attrs.entrySet()) if (e.getValue() != null && !e.getValue().isBlank() && !(masked && e.getKey().equals("appearance"))) l.desc.put(e.getKey(), e.getValue());
            // someone who saw them (a witness, an officer, a camera) can describe what they wore, slot by slot; a mask hides the face
            if (worn != null && (source.startsWith("witness:") || source.startsWith("officer:") || source.startsWith("camera:") || source.startsWith("jail:")))
            {
                for (var e : worn.entrySet()) if (!e.getValue().isEmpty()) l.desc.put("slot:" + e.getKey(), e.getValue());
                in.seen.getOrDefault(suspect, Map.of()).forEach(l.desc::put);
            }
            if (source.startsWith("witness:") || source.startsWith("officer:")) for (long a : in.associates) l.desc.put("associate", String.valueOf(a));
            restage(in, l);
        }
        news(in);
        if (first) open(in);
        return true;
    }
    /** The investigation opens on discovery: its tasks, a scene perimeter and (for serious cases) an investigation area. */
    void open(Incident in) {
        for (String t : TASKS) if (!t.equals("Review recordings") || !in.footage.isEmpty()) in.tasks.add(new Task(t));
        perimeter(in, "SCENE", in.x, in.z, 8, g.state.minutes + 90);
        if (in.severity >= 2 || in.tier >= 2) perimeter(in, "INVESTIGATION", in.x, in.z, 24, g.state.minutes + 240);
    }
    Perimeter perimeter(Incident in, String type, float x, float z, float r, double until) {
        for (Perimeter p : perimeters) if (p.incident == in.id && p.type.equals(type) && p.active()) { p.x = x; p.z = z; p.r = r; p.expires = Math.max(p.expires, until); p.revision++; return p; }
        Perimeter p = new Perimeter(seq++, in.id, type, district(x, z), x, z, r, until);
        perimeters.add(p);
        log(type.toLowerCase() + " perimeter for incident " + in.id + " in " + districtName(p.district));
        return p;
    }
    /**
     * (dark.ai.Alarm) a scene that has residents panicking: its scene perimeter is widened with how bad it is, and the
     * area is secured again if that had been done. Never raises stars: those come from what the culprit did.
     */
    public void escalate(Incident in, float severity, float x, float z) {
        if (in == null || !in.discovered) return;
        float r = Math.min(30, 8 + severity * 2);
        Perimeter p = perimeter(in, "SCENE", in.x, in.z, r, g.state.minutes + 120);
        if (in.tasks.stream().noneMatch(t -> t.kind.equals("Secure the area") && !t.done())) in.tasks.add(new Task("Secure the area"));
        escalations++;
        log("scene of incident " + in.id + " widened to " + (int) p.r + " m (residents panicking)");
    }
    public int escalations;
    void endPerimeters(Incident in, String type, String why) { for (Perimeter p : perimeters) if (p.incident == in.id && p.active() && (type == null || p.type.equals(type))) { p.status = why; } }
    /** What a resident looks like (the appearance channel): the head (hair, face) and the build. */
    public static String appearanceOf(Actor a) { return rpg.law.Evidence.keyNow(rpg.law.Evidence.Kind.HEAD, a) + "/" + rpg.law.Evidence.keyNow(rpg.law.Evidence.Kind.BUILD, a); }
    /** A visible weapon (concealed ones are not seen): the held item's family, or null. */
    public static String weaponOf(Actor a) { var w = a.main(); return w == null || w.family == rpg.item.ItemDef.Family.NONE || w.family == rpg.item.ItemDef.Family.TOOL ? null : w.family.name(); }
    /** An anonymous report (a tip, a stock count that comes up short): opens a district investigation, names nobody. */
    public boolean anonymous(long incidentId, String about) { return report(incidentId, "anonymous:" + about, 0, (String) null, 0.3f, 0.5f); }

    /** Contradicting evidence (an alibi, a description that doesn't fit): lowers the link; below interest the suspect is cleared. */
    public void contradict(long incidentId, long suspect, String source, float weight) {
        Incident in = incidents.get(incidentId);
        if (in == null) return;
        Link l = in.links.get(suspect);
        if (l == null || l.cleared) return;
        if (!provenance.add("contra:" + source + "@" + incidentId + "#" + suspect)) { reportsRejected++; return; }
        for (var e : l.sources.entrySet()) e.setValue(Math.max(0, e.getValue() - weight));
        if (l.confidence() < poi) clear(incidentId, suspect, "contradicted by " + sourceWord(source));
        else {
            restage(in, l);
            // a disputed identification puts its warrant under review (stayed) until corroboration or clearance
            if (l.confidence() < confirmed) for (Warrant w : warrants.values()) if (w.suspect == suspect && w.incidents.contains(incidentId) && w.status.equals("OUTSTANDING")) { w.status = "STAYED"; log("warrant " + w.id + " stayed for review"); }
        }
    }
    /** Clears a wrongly linked suspect: their link, warrant and obligations for this incident are voided; the incident stays. */
    /** Every open case against someone dropped at once (a pardon; the checks use it to start a scenario clean). */
    public void pardon(long suspect, String why) {
        city.policeArms.forget(suspect);
        // (a pardon covers what they did as well as what they are suspected of: a case still being investigated would
        // otherwise name them later and the pardon would come undone)
        for (Incident in : new ArrayList<>(incidents.values())) { Link l = in.links.get(suspect); if (l != null ? !l.cleared : in.truth == suspect) clear(in.id, suspect, why); }
        for (Warrant w : warrants.values()) if (w.suspect == suspect && w.enforceable()) w.status = "VOIDED";
        // and the street's own account settled with it (an officer told to stand down then stands down)
        var who = g.actor(suspect);
        if (who != null) for (String jur : new String[]{DevCity.CITY, DevCity.TOWN}) g.law.settleCase(who, jur);
    }
    public void clear(long incidentId, long suspect, String why) {
        Incident in = incidents.get(incidentId);
        if (in == null) return;
        Link l = in.links.computeIfAbsent(suspect, Link::new);
        l.cleared = true; l.stage = Stage.UNKNOWN;
        for (Obligation o : obligations.values()) if (o.incident == incidentId && o.suspect == suspect && o.live()) o.status = "VOIDED";
        for (Warrant w : warrants.values()) if (w.suspect == suspect && w.incidents.contains(incidentId) && !w.status.equals("RESOLVED")) { w.status = "VOIDED"; }
        if (in.links.values().stream().noneMatch(x -> !x.cleared && x.stage.ordinal() >= Stage.SUSPECTED.ordinal())) { in.pursuit = Pursuit.INVESTIGATING; in.stars = 0; endPerimeters(in, "SEARCH", "CLEARED"); endPerimeters(in, "CONTAINMENT", "CLEARED"); }
        g.state.commit("SuspectCleared", 0, suspect, DevCity.CITY, incidentId, why);
        log("suspect " + g.nameOf(suspect) + " cleared of incident " + incidentId + ": " + why);
    }

    // ------------------------------------------------------------------ developer commands (console only)
    /**
     * The console's wanted level: 0 clears every case against the player (as a cleared suspect, liabilities voided); 1-6
     * sets the displayed case's tier, opening a confirmed, officer-observed case where none is active. The response that
     * follows is the real one - dispatch, search, cordon - from the case as set.
     */
    public void devWanted(int stars) {
        stars = Math.max(0, Math.min(MAX_STARS, stars));
        if (stars == 0) {
            for (Incident in : new ArrayList<>(incidents.values())) if (in.links.containsKey(city.me)) {
                clear(in.id, city.me, "developer command");
                for (String type : new String[]{"SCENE", "INVESTIGATION", "RESIDUAL"}) endPerimeters(in, type, "CLEARED");   // zero means zero, not six hollow stars
            }
            for (Npc n : g.npcs) { if (n.hunt != null && n.hunt.target == city.me) n.hunt = null; if (n.duty != null && n.duty.kind != rpg.ai.Duty.Kind.RESPOND) n.duty = null; }
            city.military.dispatch(null);
            assigned.clear(); sweeps.clear(); orderedOut.clear();
            return;
        }
        Incident in = displayed();
        if (in == null) {
            long id = newIncidentId(stars >= 4 ? "ARMED_ASSAULT" : "ASSAULT", city.me);
            in = incident(id, stars >= 4 ? "ARMED_ASSAULT" : "ASSAULT", g.player, g.player.x, g.player.z);
            Long o = Residents.IDS.get("officer");
            reportWith(id, "officer:" + (o == null ? 0 : o), city.me, Map.of("appearance", appearanceOf(g.player)), 0.95f, 1f);
        }
        // the player is the one wanted: a case they are not (or no longer) linked to is reported against them again
        var link = in.links.get(city.me);
        if (link == null || link.cleared) { Long o = Residents.IDS.get("officer"); reportWith(in.id, "officer:" + (o == null ? 0 : o), city.me, Map.of("appearance", appearanceOf(g.player)), 0.95f, 1f); }
        in.tier = stars; in.peak = Math.max(in.peak, stars); in.stars = stars; rungs.remove(city.me);
        in.pursuit = Pursuit.PURSUING; in.hadContact = true; in.lastContact = g.time; in.lastX = g.player.x; in.lastZ = g.player.z;
        in.searchUntil = g.time + budget(in);
        log("developer: wanted level set to " + stars + " (incident " + in.id + ")");
    }
    /** The console's Heat: set (or, with relative, add to) the player's current district's Heat, 0-100. */
    public double devHeat(double v, boolean relative) {
        int d = district(g.player.x, g.player.z);
        if (d < 0) return -1;
        heat[d] = Math.max(0, Math.min(100, relative ? heat[d] + v : v));
        return heat[d];
    }

    /** The stage a link has reached: evidence-driven (never a timer); confirmation needs independent sources or an officer's own eyes. */
    void restage(Incident in, Link l) {
        float c = l.confidence();
        int independent = l.sources.size();
        // (gamefixes) a legal identity needs the face: a masked offender seen by anyone stays a description until the face is
        // seen (a later sighting, footage of the unmasked face) or custody records them
        Map<String, String> worn = in.outfit.get(l.suspect);
        boolean masked = worn != null && !worn.getOrDefault("mask", "").isEmpty();
        boolean face = !masked || l.desc.containsKey("appearance") || l.sources.keySet().stream().anyMatch(k -> k.startsWith("jail:"));
        Stage s = c >= confirmed && face && (independent >= confirmSources || l.observed()) ? Stage.CONFIRMED : c >= suspected ? Stage.SUSPECTED : c >= poi ? Stage.PERSON_OF_INTEREST : Stage.UNKNOWN;
        if (l.stage == Stage.WARRANT && s == Stage.CONFIRMED) return;
        if (onlyOwed(in.id, l.suspect)) return;
        Stage was = l.stage;
        l.stage = s;
        if (s == Stage.CONFIRMED) {
            liability(in, l);
            for (Warrant w : warrants.values()) if (w.suspect == l.suspect && w.incidents.contains(in.id) && w.status.equals("STAYED")) { w.status = "OUTSTANDING"; l.stage = Stage.WARRANT; log("warrant " + w.id + " reinstated on corroboration"); }
        }
        if (s != was && l.suspect == city.me && s.ordinal() >= Stage.SUSPECTED.ordinal()) {
            if (in.pursuit == Pursuit.INVESTIGATING || in.pursuit == Pursuit.DORMANT) { in.pursuit = Pursuit.SEARCHING; in.searchUntil = g.time + budget(in); in.lastX = in.x; in.lastZ = in.z; }
        }
    }
    /** A confirmed identity: the liabilities the offence carries - a citation for a fine, a warrant for custody (each once). */
    void liability(Incident in, Link l) {
        for (Obligation o : obligations.values()) if (o.incident == in.id && o.suspect == l.suspect) return;   // already assessed
        CityLaw.Offence off = city.law.offence(in.kind);
        List<Long> made = new ArrayList<>();
        long fine=in.commodityFine>0?in.commodityFine:off.fine();
        if (fine > 0) made.add(obligation(in.id, l.suspect, "FINE", fine));
        if (off.custody() > 0) made.add(obligation(in.id, l.suspect, "CUSTODY", off.custody()));
        if (off.custody() > 0) {
            Warrant w = new Warrant(seq++, l.suspect, in.severity, department(in.district), g.state.minutes);
            w.incidents.add(in.id); w.obligations.addAll(made);
            warrants.put(w.id, w);
            l.stage = Stage.WARRANT;
            notoriety("warrant:" + w.id, in.severity, 0);
            g.state.commit("WarrantIssued", 0, l.suspect, DevCity.CITY, in.id, "warrant " + w.id + " (" + off.label() + ")");
            log("warrant " + w.id + " issued for " + legal(l.suspect) + ": " + off.label());
            if (l.suspect == city.me) { city.notices.critical("Warrant issued: " + off.label()); city.wantedCue(); }
        } else {
            g.state.commit("CitationIssued", 0, l.suspect, DevCity.CITY, in.id, off.label() + " $" + fine);
            log("citation for " + legal(l.suspect) + ": " + off.label() + ", $" + fine);
        }
    }
    long obligation(long incident, long suspect, String kind, long amount) { Obligation o = new Obligation(seq++, incident, suspect, kind, amount); obligations.put(o.id, o); return o.id; }

    /** A significant known incident makes the news once: public notoriety (if the culprit is named) and a short local restriction. */
    void news(Incident in) {
        if (in.newsDone || in.severity < 3 || !in.discovered) return;
        in.newsDone = true;
        restrictions.put("gunstore", g.state.minutes + 120);
        Link named = null; for (Link l : in.links.values()) if (!l.cleared && l.stage.ordinal() >= Stage.CONFIRMED.ordinal()) named = l;
        if (named != null) notoriety("news:" + in.id, 0, in.severity);
        String line = department(in.district) + " News: police are investigating " + city.law.offence(in.kind).label() + " in " + districtName(in.district) + ". The Gunstore is closed for two hours.";
        city.notices.post("Gunstore closed: two hours, police order");
        notices.add(line);
        g.state.commit("NewsReport", 0, 0, DevCity.CITY, in.id, line);
    }
    public final List<String> notices = new ArrayList<>();
    void notoriety(String event, double institutional, double pub) {
        if (!notorietyEvents.add(event)) return;
        notorietyInstitutional += institutional; notorietyPublic += pub;
    }
    /** Whether a store is under a temporary restriction (essential services - the hospital, the ATM, food - never are). */
    public boolean restricted(String store) { Double until = restrictions.get(store); return until != null && g.state.minutes < until; }

    // ------------------------------------------------------------------ resolution
    /** Pays an obligation from Checking (a legal payment, not retail; never Savings). Short funds pay part and leave the rest owed. */
    public String pay(long obligationId, long request) {
        if (!payments.add(request)) return "That payment was already made.";
        Obligation o = obligations.get(obligationId);
        if (o == null || !o.kind.equals("FINE")) return "There is no such fine.";
        if (!o.status.equals("OUTSTANDING")) return "That fine is already settled.";
        long owe = o.amount - o.paid, have = city.money.checkingOf(o.suspect), pay = Math.min(owe, have);
        if (pay <= 0) return "Your Checking account can't cover any of it. It stays on your record: $" + owe + " owed.";
        if (city.ledger.transfer(Money.checking(o.suspect), dark.econ.Tax.TREASURY, pay, "fine (obligation " + o.id + ")", city.ledger.newEvent())) city.money.tax.fine(pay);
        o.paid += pay;
        if (o.paid >= o.amount) o.status = "PAID";
        g.state.commit(request, "ObligationPaid", o.suspect, 0, DevCity.CITY, o.incident, "$" + pay + " to obligation " + o.id);
        log("$" + pay + " paid to fine " + o.id + (o.status.equals("PAID") ? " (settled)" : " ($" + (o.amount - o.paid) + " still owed)"));
        settleWarrants();
        return o.status.equals("PAID") ? null : "Paid $" + pay + "; $" + (o.amount - o.paid) + " is still owed.";
    }
    /** A fine paid through the stop or the desk (CityLaw.payFine): what the stop was about first, then old refused ones, by id. */
    public void finesPaid(long suspect, long amount) {
        long left = amount;
        for (boolean old : new boolean[]{false, true}) for (Obligation o : obligations.values()) if (o.suspect == suspect && o.refused == old && o.kind.equals("FINE") && o.status.equals("OUTSTANDING") && left > 0) {
            long pay = Math.min(left, o.amount - o.paid); o.paid += pay; left -= pay;
            if (o.paid >= o.amount) o.status = "PAID";
        }
        settleWarrants();
    }
    /** How long they'll look before giving up: so many seconds for every star the case ever hit. Piss them off more, hide longer. */
    float budget(Incident in) { return searchSeconds * Math.max(1, Math.max(in.peak, in.stars)); }
    /** Whether they've already refused a fine and still haven't coughed up. */
    public boolean refusedFine(long who) { for (Obligation o : obligations.values()) if (o.suspect == who && o.refused && o.owed() > 0) return true; return false; }
    /** Nothing left on this case but a fine they refused: a debt. Nobody chases a debt. */
    boolean onlyOwed(long incident, long who) {
        boolean any = false;
        for (Obligation o : obligations.values()) if (o.incident == incident && o.suspect == who && o.live()) { if (!o.refused) return false; any = true; }
        return any;
    }
    /** Every fine-only case on them becomes a refused debt: the stars, the heat and the search all go. Custody cases stand. */
    void refuseFines(long who) {
        for (Incident in : incidents.values()) {
            Link l = in.links.get(who);
            if (l == null || l.cleared || in.pursuit == Pursuit.RESOLVED) continue;
            CityLaw.Offence off = city.law.offence(in.kind);
            if (off.custody() > 0 || off.fine() <= 0) continue;
            // refused to a copper's face: they know exactly who owes it
            if (obligations.values().stream().noneMatch(o -> o.incident == in.id && o.suspect == who)) { l.stage = Stage.CONFIRMED; liability(in, l); }
            for (Obligation o : obligations.values()) if (o.incident == in.id && o.suspect == who && o.live()) o.refused = true;
            in.pursuit = Pursuit.DORMANT; in.stars = 0; in.retained = 0; in.heatUntil = -1; in.lastContact = -1; in.hadContact = false;
            for (String type : new String[]{"SEARCH", "CONTAINMENT", "RESIDUAL"}) endPerimeters(in, type, "FINED");
        }
    }
    /** When each suspect in custody was booked: the sentence answers for the cases open by then, and no later one. */
    public final Map<Long, Double> bookedAt = new LinkedHashMap<>();
    /** Booked into custody: custodial obligations are now being served; the pursuit ends (the liability does not). */
    public void booked(long who) {
        city.policeArms.forget(who);
        bookedAt.put(who, g.state.minutes);
        for (Obligation o : obligations.values()) if (o.suspect == who && o.kind.equals("CUSTODY") && o.status.equals("OUTSTANDING")) o.status = "SERVING";
        for (Warrant w : warrants.values()) if (w.suspect == who && w.enforceable()) w.status = "IN_CUSTODY";
        for (Incident in : incidents.values()) { Link l = in.links.get(who); if (l != null && !l.cleared && in.pursuit.ordinal() < Pursuit.RESOLVED.ordinal()) { in.pursuit = Pursuit.DORMANT; in.stars = 0; in.retained = 0; in.lastContact = -1; endPerimeters(in, "SEARCH", "ARRESTED"); endPerimeters(in, "CONTAINMENT", "ARRESTED"); } }
        if (who == city.me) { releasePursuit(); awareness.clear(); }
        if (who == city.me) for (Npc n : g.npcs) {
            if (n.hunt != null && n.hunt.target == who) n.hunt = null;
            if (n.watch() && n.fightTarget == who) { g.ai.calm(n); n.fightTarget = 0; }
        }
    }
    /**
     * The BookingSnapshot (6.3), frozen at apprehension: the qualifying incidents (unresolved, not void, with a live custody
     * obligation on this resident) and the highest peak among them - an enforceable case never pursued uses its initial
     * authorized tier. Unknown private crimes are never in it. {tier, minutes} with minutes the 6.4 sentence for the charges.
     */
    public int[] bookingSnapshot(long who) {
        int tier = 0, jail = 0, prison = 0;
        for (Incident in : incidents.values()) {
            Link l = in.links.get(who);
            if (l == null || l.cleared || in.pursuit == Pursuit.RESOLVED || !live(in.id, who)) continue;
            boolean custody = false;
            for (Obligation o : obligations.values()) if (o.incident == in.id && o.suspect == who
                    && o.kind.equals("CUSTODY") && o.live() && !o.previouslySentenced) custody = true;
            if (!custody) continue;
            int t = Math.max(in.peak, in.tier);
            if (in.peak < in.tier) in.peak = in.tier;   // recorded when enforcement is authorized
            tier = Math.max(tier, t);
            int mins = city.law.offence(in.kind).custody();
            if (t >= 4) prison += city.law.prisonMinutes(t); else jail += mins;
        }
        return new int[]{tier, tier >= 4 ? prison + jail : jail};
    }

    /** The sentence served: custody discharged; a warrant resolves only when every one of its obligations is settled. */
    public void released(long who) {
        for (Obligation o : obligations.values()) if (o.suspect == who && o.status.equals("SERVING")) o.status = "DISCHARGED";
        for (Warrant w : warrants.values()) if (w.suspect == who && w.status.equals("IN_CUSTODY")) w.status = "OUTSTANDING";
        settleWarrants();
        // the time served answers the wanted level: every case the sentence covered stands down, and the districts the
        // incidents raised cool off (warrants with unsettled obligations stay on the books, but nobody is hunting)
        // (a case opened after the booking - an assault on a guard, an escape - is not what the sentence was for: it stands)
        Double since = bookedAt.remove(who);
        for (Incident in : incidents.values()) {
            Link l = in.links.get(who);
            if (l == null || l.cleared || since != null && in.minutes > since) continue;
            l.cleared = true;
            if (who == city.me) { in.stars = 0; in.hadContact = false; }
            if (in.links.values().stream().allMatch(x -> x.cleared)) { in.pursuit = Pursuit.RESOLVED; endPerimeters(in, null, "SERVED"); }
            if (in.district >= 0) heat[in.district] = 0;
        }
        if (who == city.me) {
            for (Aware aw : awareness.values()) { aw.stage = Awareness.UNAWARE; aw.score = 0; aw.seen = -1; }
            for (Npc n : g.npcs) if (n.hunt != null && n.hunt.target == who) n.hunt = null;
        }
    }
    /** An escape: the unserved custody stands again, and the escape itself is a new incident the jail records. */
    public void escaped(long who, float x, float z) {
        for (Obligation o : obligations.values()) if (o.suspect == who && o.status.equals("SERVING")) { o.previouslySentenced = true; o.status = "OUTSTANDING"; }
        for (Warrant w : warrants.values()) if (w.suspect == who && w.status.equals("IN_CUSTODY")) w.status = "OUTSTANDING";
        long id = newIncidentId("ESCAPE", who);
        Incident in = incident(id, "ESCAPE", g.actor(who), x, z);
        report(id, "jail:records", who, (String) null, 1f, 1f);
        in.pursuit = Pursuit.SEARCHING; in.searchUntil = g.time + budget(in); in.lastX = x; in.lastZ = z;
    }
    /** Whether the player is the target of an authorized Pursuing or Containment state right now (6.5; stars alone are not). */
    public boolean activelyPursued() {
        for (Incident in : incidents.values()) { Link l = in.links.get(city.me); if (l != null && !l.cleared && (in.pursuit == Pursuit.PURSUING || in.pursuit == Pursuit.CONTAINMENT)) return true; }
        return false;
    }
    /** Death or safehouse recovery: transient contact is gone (re-evaluated from what officers actually know); liabilities stay. */
    public void recovered(long who) {
        // dead = heat's off. warrants and fines stay on the books.
        for (Incident in : incidents.values()) {
            Link l = in.links.get(who);
            if (l == null || l.cleared) continue;
            in.lastContact = -1; in.hadContact = false; in.retained = 0;
            if (in.pursuit != Pursuit.RESOLVED && in.pursuit != Pursuit.UNDETECTED) {
                in.pursuit = Pursuit.DORMANT; in.stars = 0;
                endPerimeters(in, "SEARCH", "DEATH"); endPerimeters(in, "CONTAINMENT", "DEATH");
            }
        }
        if (who != city.me) return;
        releasePursuit();
        // cops forget the chase, drop the hunt, stop swinging
        awareness.clear();
        for (Npc n : g.npcs) {
            if (n.hunt != null && n.hunt.target == who) n.hunt = null;
            if (n.watch() && n.fightTarget == who) { g.ai.calm(n); n.fightTarget = 0; n.nextThink = 0; }
            if (n.watch() && n.duty != null && n.duty.target == who) { n.duty = null; n.nextThink = 0; }
        }
        g.law.standDown(who);
        city.arrests.reset();
        city.standoff.reset("the suspect died");
        // old cases can't snap straight back to pursuit at the hospital door
        quietUntil = g.time + QUIET_SECONDS; quietMinutes = g.state.minutes;
        log("player died: wanted response cleared, liabilities kept");
    }
    /** After a death, old cases stay dormant this long (s) unless something new happens. */
    static final double QUIET_SECONDS = 180;
    double quietUntil = -1, quietMinutes = -1;
    /** Old case still in its post-death quiet window. */
    boolean quiet(Incident in) { return g.time < quietUntil && in.minutes <= quietMinutes; }
    void settleWarrants() {
        for (Warrant w : warrants.values()) {
            if (!w.status.equals("OUTSTANDING") && !w.status.equals("IN_CUSTODY")) continue;
            boolean done = true;
            for (long oid : w.obligations) { Obligation o = obligations.get(oid); if (o != null && o.live()) done = false; }
            if (done) { w.status = "RESOLVED"; log("warrant " + w.id + " resolved"); }
        }
        for (Incident in : incidents.values()) {
            if (in.pursuit == Pursuit.RESOLVED) continue;
            boolean live = false;
            for (Obligation o : obligations.values()) if (o.incident == in.id && o.live()) live = true;
            boolean assessed = obligations.values().stream().anyMatch(o -> o.incident == in.id);
            if (assessed && !live) { in.pursuit = Pursuit.RESOLVED; in.stars = 0; endPerimeters(in, null, "RESOLVED"); }
        }
    }

    /** Whose county the player's in, once they've been over the line for a couple of seconds. Hopping back and forth on it does nothing. */
    private String county, crossing; private double crossedAt;
    private void border(double now) {
        int d = district(g.player.x, g.player.z); String at = d < 0 ? county : department(d);
        if (county == null || at == null || at.equals(county)) { if (county == null) county = at; crossing = null; return; }
        if (!at.equals(crossing)) { crossing = at; crossedAt = g.time; } else if (g.time - crossedAt > 2) { county = at; crossing = null; }
    }
    /** Small stuff stays home: a one or two star case doesn't follow anybody into the next county. It's still waiting when they come back. */
    boolean away(Incident in) {
        return in.district >= 0 && county != null && !county.equals(department(in.district)) && Math.max(in.tier, Math.max(in.stars, in.retained)) < 3;
    }

    // ------------------------------------------------------------------ the world: awareness, pursuit, Heat, investigations, dispatcher
    public void update(float dt) {
        double now = g.state.minutes;
        if (heatAt >= 0 && now > heatAt) for (int i = 0; i < heat.length; i++) heat[i] = Math.max(0, heat[i] - heatDecay * (now - heatAt) / 60);
        border(now);
        heatAt = now;
        restrictions.values().removeIf(until -> now >= until);
        for (Perimeter pm : perimeters) if (pm.active() && now >= pm.expires) pm.status = "EXPIRED";
        tally();
        followShots();
        ladder();
        for (Npc n:g.npcs) if (n.loaded && n.watch() && n.duty!=null && n.duty.incident!=0 && (n.duty.kind==rpg.ai.Duty.Kind.RESPOND || n.duty.kind==rpg.ai.Duty.Kind.SCENE)
                && collar(n,n.duty.incident)) { n.duty=null; n.nextThink=0; }
        stumbled();
        investigate(dt);
        controlScenes();
        if (city.law.state == CityLaw.State.INCARCERATED) { dispatch(); return; }
        Npc seer = null;
        for (Incident in : incidents.values()) {
            Link l = in.links.get(city.me);
            if (l == null || l.cleared || in.pursuit == Pursuit.RESOLVED || in.pursuit == Pursuit.UNDETECTED) continue;
            boolean liable = l.stage.ordinal() >= Stage.SUSPECTED.ordinal() && (live(in.id, city.me) || l.stage != Stage.CONFIRMED && l.stage != Stage.WARRANT);
            if (!liable || onlyOwed(in.id, city.me)) continue;
            if (quiet(in)) continue;
            if (away(in) && (in.pursuit == Pursuit.PURSUING || in.pursuit == Pursuit.CONTAINMENT || in.pursuit == Pursuit.SEARCHING)) {
                in.retained = Math.max(in.retained, in.stars); in.heatUntil = now + 60.0 * in.retained; in.pursuit = Pursuit.DORMANT; in.stars = 0;
                endPerimeters(in, "SEARCH", "CONCLUDED"); endPerimeters(in, "CONTAINMENT", "CONCLUDED"); perimeter(in, "RESIDUAL", in.lastX, in.lastZ, 40, in.heatUntil);
                log("incident " + in.id + ": over the county line, " + department(in.district) + " lets it go"); continue;
            }
            if (in.pursuit == Pursuit.DORMANT && in.retained > 0 && in.retained < MAX_STARS && in.heatUntil >= 0 && now > in.heatUntil) {
                // heat's gone cold: no name = case closes, a name = dormant warrant
                in.retained = 0; in.heatUntil = -1;
                endPerimeters(in, "RESIDUAL", "EXPIRED");
                if (l.stage.ordinal() < Stage.CONFIRMED.ordinal()) closeUnidentified(in, city.me, "the heat ran out without an identification");
                else log("heat on incident " + in.id + " ran out; the case goes dormant");
                continue;
            }
            if (away(in)) continue;   // nobody over here's got the file
            int target = target(in, l);
            if (target > in.peak) { in.peak = target; g.state.commit("ResponseAuthorized", 0, city.me, DevCity.CITY, in.id, "tier " + target); restrict(in, target);
                if (in.pursuit == Pursuit.SEARCHING) in.searchUntil = Math.max(in.searchUntil, g.time + budget(in)); }   // worse than they thought: they look for longer
            Npc who = recognised(in, l, dt);
            boolean contact = who != null;
            if (contact) {
                seer = who;
                // a dormant warrant met in the street, or a live search that finds its suspect: pursuit (re)opens
                if (in.pursuit != Pursuit.PURSUING && in.pursuit != Pursuit.CONTAINMENT) log("pursuit for incident " + in.id + ": contact by " + who.name);
                in.pursuit = target >= 3 ? Pursuit.CONTAINMENT : Pursuit.PURSUING;
                in.stars = Math.max(target, in.retained); in.retained = 0; in.lastContact = g.time; in.lastX = g.player.x; in.lastZ = g.player.z; in.hadContact = true;
                in.searchUntil = g.time + budget(in);
                endPerimeters(in, "SEARCH", "SUPERSEDED");
                if (target >= 3) perimeter(in, "CONTAINMENT", in.lastX, in.lastZ, 20 + target * 8, now + 60);
            } else if (in.pursuit == Pursuit.PURSUING || in.pursuit == Pursuit.CONTAINMENT) {
                in.pursuit = Pursuit.SEARCHING; in.searchUntil = g.time + budget(in);
                perimeter(in, "SEARCH", in.lastX, in.lastZ, 18 + target * 6, now + 45);
                for (Aware aw : awareness.values()) if (aw.stage == Awareness.ENGAGED) aw.stage = Awareness.CONTACT_LOST;
                log("contact lost (incident " + in.id + "): searching near the last sighting");
            } else if (in.pursuit == Pursuit.SEARCHING) {
                in.stars = Math.max(1, Math.min(target, in.stars == 0 ? target : in.stars));
                // six stars is locked: search ending, time, disguise - none of it drops it
                if (in.stars >= MAX_STARS) { in.searchUntil = g.time + budget(in); continue; }
                if (g.time > in.searchUntil) {
                    // search's over: the tier sticks as heat, an hour a star
                    in.retained = Math.max(in.retained, in.stars);
                    in.heatUntil = now + 60.0 * in.retained;
                    in.pursuit = Pursuit.DORMANT; in.stars = 0;
                    endPerimeters(in, "SEARCH", "CONCLUDED"); endPerimeters(in, "CONTAINMENT", "CONCLUDED");
                    perimeter(in, "RESIDUAL", in.lastX, in.lastZ, 40, in.heatUntil);
                    log("search for incident " + in.id + " ended (no new information); " + (warrantFor(city.me, in.id) != null ? "the warrant stands" : "the case stays open"));
                }
            } else if (in.pursuit == Pursuit.INVESTIGATING) in.stars = l.stage.ordinal() >= Stage.SUSPECTED.ordinal() ? target : 0;
        }
        for (var e : awareness.entrySet()) if (e.getValue().stage == Awareness.RECOGNIZED && seer != null && seer.id == e.getKey()) e.getValue().stage = Awareness.ENGAGED;
        dispatch();
    }
    /** Where somebody's got to: the level, and when they reached it on the town's clock. */
    private static final class Rung { int tier; double minutes; }
    private final Map<Long, Rung> rungs = new java.util.HashMap<>();
    private double nextLadder;
    private static int rule(String k, int or) { return (int) Data.lng(Data.obj(Data.obj("enforcement"), "ladder"), k, or); }
    private final int several = rule("several", 3), many = rule("many", 5), police = rule("police", 3);

    private double nextTally, nextShots;
    /** Bodies put against a name since the start, and how often a shot's turned a search round. For the checks. */
    public int tallied, turned;
    static final double SAME_RUN = 20;   // town minutes between one and the next before it stops being the same night's work
    /**
     * Somebody gets shot, somebody rings it in, then they die. The dead one's a case of its own and nobody'd put the two
     * together, so a man could drop ten people in front of half the force and be wanted for the first two. Now a body the
     * police can see, or one that's been called in, is a killing they know about; and if they're already after whoever did
     * it for shooting that same person, or for the last lot round the corner, it goes on the bill.
     */
    void tally() {
        if (nextTally > g.time + 3) nextTally = 0;
        if (g.time < nextTally) return;
        nextTally = g.time + 1;
        for (Incident in : new ArrayList<>(incidents.values())) {
            if (!in.kind.equals("MURDER") || in.victim == 0 || in.pursuit == Pursuit.RESOLVED || g.state.minutes - in.minutes > SAME_RUN * 3) continue;
            if (!(g.actor(in.victim) instanceof Npc v) || v.alive) continue;
            if (!in.discovered) {
                String by = null;
                for (Npc n : g.npcs) if (n.watch() && n.alive && n.loaded && n.ragdoll == 0 && !n.asleep() && n.distTo(v) < 18
                        && g.vox.sight(n.x, n.eyeY(), n.z, v.x, v.y + .4f, v.z)) { by = "scene:" + n.id; break; }
                var b = city.remains.bodies.get(v.id);
                if (by == null && b != null && b.phase != dark.life.Remains.Phase.LYING) by = "scene:called";
                if (by == null || !reportWith(in.id, by, 0, Map.of(), .9f, 1f)) continue;
            }
            Link had = in.links.get(in.truth);
            if (in.truth == 0 || had != null && (had.cleared || had.stage.ordinal() >= Stage.SUSPECTED.ordinal())) continue;
            // only what they've already got: a name (or a face) for something violent, close by and not long before
            Incident from = null; float sure = 0;
            for (Incident o : incidents.values()) {
                if (o == in || !o.discovered || o.pursuit == Pursuit.RESOLVED || !(o.kind.equals("ARMED_ASSAULT") || o.kind.equals("MURDER") || o.kind.equals("GUNFIRE"))) continue;
                Link l = o.links.get(in.truth);
                if (l == null || l.cleared || l.stage.ordinal() < Stage.SUSPECTED.ordinal()) continue;
                boolean same = o.victim == in.victim, near = Math.hypot(o.x - in.x, o.z - in.z) < 70 && Math.abs(o.minutes - in.minutes) < SAME_RUN;
                float c = l.confidence() * (same ? 1 : .92f);
                if ((same || near) && c > sure) { sure = c; from = o; }
            }
            if (from != null && reportWith(in.id, "pattern:" + from.id, in.truth, Map.of(), sure, 1f)) {
                tallied++;
                Npc near = null;
                for (Npc n : g.npcs) if (n.watch() && n.alive && n.loaded && n.ragdoll == 0 && !n.asleep() && n.speech == null && n.distTo(v) < 18 && (near == null || n.distTo(v) < near.distTo(v))) near = n;
                if (near != null) {
                    String who = v.name.split(" ")[0];
                    radio(near, from.victim == in.victim ? pickLine(near, who + " didn't make it. It's a murder now.", "Dispatch, the one we called in is dead. Upgrade it.", who + "'s gone. Whoever did this just caught a murder charge.")
                            : pickLine(near, "Same shooter. Has to be.", "That's another one on the same guy. Add it to the list.", "Dispatch, one more dead. Same gun, same street."));
                }
            }
        }
    }

    /**
     * Shots are the best clue there is. Anyone in uniform who can hear them stops minding tape or guarding an empty corner
     * and goes, and a search that was looking in the wrong street moves to the right one.
     */
    void followShots() {
        if (nextShots > g.time + 3) nextShots = 0;
        if (g.time < nextShots) return;
        nextShots = g.time + .7;
        for (Incident in : incidents.values()) {
            if (in.pursuit != Pursuit.SEARCHING || in.lastContact < 0) continue;
            double[] s = city.firearms.lastShot(in.lastX, in.lastZ, 110, 3);
            if (s == null || Math.hypot(s[0] - in.lastX, s[1] - in.lastZ) < 6 || g.npcs.stream().noneMatch(n -> hears(n, s))) continue;
            in.lastX = (float) s[0]; in.lastZ = (float) s[1];
            in.searchUntil = Math.max(in.searchUntil, g.time + budget(in));
            perimeter(in, "SEARCH", in.lastX, in.lastZ, 18 + in.stars * 6, g.state.minutes + 45);
            turned++;
        }
        int going = 0;
        for (Npc n : g.npcs) {
            if (!n.watch() || n.role != Npc.Role.GUARD && n.role != Npc.Role.OFFICER || !n.alive || !n.loaded || n.fightTarget != 0 || n.fearOf != 0 || n.restraint != 0 || city.raids.on(n)) continue;
            double[] s = city.firearms.lastShot(n.x, n.z, 65, 4);
            if (s == null || !hears(n, s) || !trouble(s)) continue;
            var d = n.duty;
            if (d != null && d.kind != rpg.ai.Duty.Kind.SCENE && d.kind != rpg.ai.Duty.Kind.CORDON && d.kind != rpg.ai.Duty.Kind.RESPOND) continue;
            if (n.hunt != null && (n.hunt.backup || g.time - n.hunt.clueAt < 4 && Math.hypot(n.hunt.x - s[0], n.hunt.z - s[1]) < 12)) continue;
            // you know roughly where it came from, not which paving slab
            float off = n.distTo((float) s[0], (float) s[1]) * .07f, a = Math.floorMod(n.id * 37, 628) / 100f;
            long who = assigned.containsKey(n.id) && incidents.get(assigned.get(n.id)) != null ? city.me : 0;
            var h = new rpg.ai.Hunt(who, "shots fired", (float) s[0] + (float) Math.cos(a) * off, (float) s[1] + (float) Math.sin(a) * off, g.time, 45);
            boolean told = n.hunt == null || !"shots fired".equals(n.hunt.why);
            n.duty = null; n.hunt = h; n.nextThink = 0; n.shotsTill = g.time + 12;
            // it goes over the radio: shots, roughly there, no idea who
            if (told) for (Incident in : new ArrayList<>(incidents.values())) if (!in.discovered && in.kind.equals("GUNFIRE") && g.state.minutes - in.minutes < 3 && Math.hypot(in.x - s[0], in.z - s[1]) < 30) reportWith(in.id, "scene:" + n.id, 0, Map.of(), .9f, 1f);
            if (told && going++ < 2) radio(n, pickLine(n, "Shots fired! Moving!", "That's close. Leave the tape, come on!", "Still shooting! I'm going in."));
        }
    }
    /** On shift, and the shift's inside the tape: nobody gets nicked for stacking shelves. */
    private boolean worksHere(float x, float z, float r) {
        var job = city.tasks.active;
        if (job == null || job.def.role() == null || !job.def.role().legitimateWork()) return false;
        float[] at = city.tasks.waypoint();
        return at != null && Math.hypot(at[0] - x, at[2] - z) < r + 4;
    }
    private boolean hears(Npc n, double[] s) { return n.watch() && n.alive && n.loaded && !n.asleep() && n.ragdoll == 0 && n.distTo((float) s[0], (float) s[1]) < (s.length > 4 ? Math.min(65, s[4]) : 65); }
    /** Somebody's already been hurt or shot at round here, or it's going on too long to be a car. The range doesn't count. */
    private boolean trouble(double[] s) {
        var at = DevCity.placeAt((float) s[0], (float) s[1]);
        if (at != null && at.id.equals("range")) return false;
        if (!rpg.world.Places.OUTSIDE.equals(rpg.world.Places.jurisdiction((float) s[0], (float) s[1])) && city.firearms.shotsNear((float) s[0], (float) s[1], 20, 8) >= 3) return true;
        for (Incident in : incidents.values()) if (in.discovered && in.pursuit != Pursuit.RESOLVED && g.state.minutes - in.minutes < SAME_RUN && Math.hypot(in.x - s[0], in.z - s[1]) < 90
                && (in.kind.equals("ARMED_ASSAULT") || in.kind.equals("MURDER") || in.kind.equals("GUNFIRE"))) return true;
        return false;
    }

    /** What one job's worth by itself: what it was, who it was done to and where. */
    int worth(Incident in) {
        int t = Math.max(1, city.law.offence(in.kind).tier());
        if (in.badge) t = Math.max(t, in.kind.equals("MURDER") ? 3 : in.kind.equals("ASSAULT") || in.kind.equals("ARMED_ASSAULT") ? 2 : 1);
        DevCity.Place p = in.kind.equals("THEFT") || in.kind.equals("ROBBERY") ? DevCity.placeAt(in.x, in.z) : null;
        if (p != null && in.kind.equals("ROBBERY") && p == dark.world.DevCity.placeOrNull("bank")) t = Math.max(t, 3);
        if (p != null && p.id.equals("military")) t = Math.max(t, 4);
        return t;
    }
    /** What a run of it comes to, taken together: a pile of bodies is worth more than any one of them. */
    private int grade(List<Incident> acts) {
        int t = 0, rounds = 0;
        Set<Long> dead = new java.util.HashSet<>(), deadPolice = new java.util.HashSet<>(), shotAt = new java.util.HashSet<>();
        for (Incident in : acts) {
            t = Math.max(t, worth(in));
            if (in.kind.equals("MURDER")) (in.badge ? deadPolice : dead).add(in.victim == 0 ? -in.id : in.victim);
            if (in.kind.equals("ARMED_ASSAULT") && in.badge) { shotAt.add(in.victim); rounds++; }
        }
        if (dead.size() >= several || shotAt.size() >= 2 || rounds >= 3) t = Math.max(t, 3);
        if (deadPolice.size() >= police || dead.size() >= many) t = Math.max(t, 4);
        return t;
    }
    /**
     * The whole picture, from what the police know about. Two to four go by what's been done. Five and six don't come from
     * time, or running, or more people ringing in about the same thing: only from doing something that bad all over again.
     * It never comes down here.
     */
    void ladder() {
        if (nextLadder > g.time + 2) nextLadder = 0;   // (a load put the clock back)
        if (g.time < nextLadder) return;
        nextLadder = g.time + .5;
        Map<Long, List<Incident>> by = new java.util.HashMap<>();
        for (Incident in : incidents.values()) {
            if (in.victim != 0 && !in.badge && g.actor(in.victim) instanceof Npc v && v.watch()) in.badge = true;
            if (!in.discovered || in.pursuit == Pursuit.RESOLVED || in.pursuit == Pursuit.DORMANT && in.retained == 0) continue;
            for (Link l : in.links.values()) if (l.suspect != 0 && !l.cleared && l.stage.ordinal() >= Stage.SUSPECTED.ordinal()) by.computeIfAbsent(l.suspect, k -> new ArrayList<>()).add(in);
        }
        rungs.keySet().retainAll(by.keySet());
        for (var e : by.entrySet()) {
            Incident top = null; int want = Math.max(1, grade(e.getValue()));
            for (Incident in : e.getValue()) if (top == null || in.tier > top.tier || in.tier == top.tier && in.minutes >= top.minutes) top = in;
            want = Math.max(want, top.tier);
            Rung r = rungs.computeIfAbsent(e.getKey(), k -> new Rung());
            if (r.tier >= 4 && r.tier < MAX_STARS && want <= r.tier) {
                List<Incident> since = new ArrayList<>();
                for (Incident in : e.getValue()) if (in.minutes > r.minutes) since.add(in);
                // a bomb going off with SWAT already in the street is as bad as it gets
                if (grade(since) >= 4 || since.stream().anyMatch(in -> in.kind.equals("EXPLOSION"))) want = r.tier + 1;
            }
            if (want > r.tier) { r.tier = want; r.minutes = g.state.minutes; }
            boolean up = want > top.tier;
            if (up) { top.tier = want; log("response to " + g.nameOf(e.getKey()) + " raised to " + want + " over " + e.getValue().size() + " incident(s)"); }
            // news travels while they're still looking: a search goes up a level without having to find them first
            Link mine = e.getKey() == city.me ? top.links.get(city.me) : null;
            if (mine != null && top.pursuit == Pursuit.SEARCHING) top.stars = Math.max(top.stars, target(top, mine));
        }
    }

    /** The authorized response for a case (6.7): the incident's tier once the person is a supported suspect; a fine-only case stays an inquiry. */
    int target(Incident in, Link l) {
        boolean custody = city.law.offence(in.kind).custody() > 0;
        if (!custody && in.tier <= 1) return 1;
        if (l.stage.ordinal() < Stage.CONFIRMED.ordinal()) return Math.min(in.tier, 2);
        // Confirmation establishes identity. Only escalation changes the offence tier.
        return in.tier;
    }
    boolean live(long incident, long who) { for (Obligation o : obligations.values()) if (o.incident == incident && o.suspect == who && o.live()) return true; return false; }
    public Warrant warrantFor(long who, long incident) { for (Warrant w : warrants.values()) if (w.suspect == who && w.incidents.contains(incident) && w.enforceable()) return w; return null; }

    /** The identifier rows a case can carry, in the HUD's order (case-scoped identifiers). */
    public static final String[] ID_SLOTS = {"hat", "top", "outer", "legs", "mask", "eyes"};
    static final Map<String, Float> SLOT_WEIGHT = Map.of("hat", 0.1f, "top", 0.14f, "outer", 0.14f, "legs", 0.08f, "mask", 0.16f, "eyes", 0.06f);
    /** Cases closed unidentified, per person ("incident#suspect"): late reports and copies are refused for good. */
    public final Set<String> closed = new LinkedHashSet<>();
    public long closedUnidentified;

    /** What someone wears now in each identifier slot (the garment's line, "" for nothing). */
    Map<String, String> looksOf(Actor a) {
        Map<String, String> m = new LinkedHashMap<>(); var sh = a == g.player ? city.wardrobe.worn("shoes") : null;
        Dispatch.looks(a.look, !outfitOf(a).getOrDefault("mask", "").isEmpty(), sh == null ? "" : sh.sku, m); return m;
    }
    Map<String, String> outfitOf(Actor a) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String sl : ID_SLOTS) {
            dark.life.Wardrobe.Garment gm = a == g.player ? city.wardrobe.worn(sl) : city.wardrobe.people.getOrDefault(a.id, Map.of()).get(sl);
            m.put(sl, gm == null ? "" : gm.sku);
        }
        return m;
    }
    String wornNow(String slot) { dark.life.Wardrobe.Garment gm = city.wardrobe.worn(slot); return gm == null ? "" : gm.sku; }
    static boolean slotsKnown(Link l) { for (String k : l.desc.keySet()) if (k.startsWith("slot:")) return true; return false; }

    /**
     * Terminal unidentified closure: the last search or investigation objective for this person ended without
     * a legal identity. Everything usable about them in this case goes at once - the description, the garments, the
     * associates, the footage links, every officer's recognition and every search aimed at them - leaving an anonymous
     * summary and a tombstone so nothing can bring it back. A new offence is a new case with fresh observations.
     */
    public void closeUnidentified(Incident in, long suspect, String why) {
        Link l = in.links.get(suspect);
        if (l == null || l.stage.ordinal() >= Stage.CONFIRMED.ordinal() || !closed.add(in.id + "#" + suspect)) return;
        in.links.remove(suspect);
        in.outfit.remove(suspect); in.seen.remove(suspect);
        if (suspect == city.me) {
            in.associates.clear(); in.footage.clear(); in.informed.clear();
            in.stars = 0; in.hadContact = false;
            for (Aware aw : awareness.values()) { aw.stage = Awareness.UNAWARE; aw.score = 0; aw.seen = -1; }
            for (Npc n : g.npcs) {
                if (n.hunt != null && n.hunt.target == suspect) n.hunt = null;
                if (n.duty != null && n.duty.incident == in.id) n.duty = null;
            }
            for (Long u : new ArrayList<>(assigned.keySet())) if (assigned.get(u) == in.id) assigned.remove(u);
            sweeps.remove(in.id);
            // the city's case record against the player for it closes too (charges unproven); fines or warrants on other cases stand
            for (CityLaw.Case c : city.law.casesAgainst(suspect)) if (c.custody == 0 || warrantsAgainst(suspect) == 0) c.status = "CLOSED_UNIDENTIFIED";
        }
        if (in.links.values().stream().noneMatch(x -> !x.cleared)) { in.pursuit = Pursuit.RESOLVED; endPerimeters(in, null, "CLOSED"); }
        closedUnidentified++;
        log("incident " + in.id + " closed unidentified: " + why);
        g.state.commit("CaseClosedUnidentified", 0, 0, DevCity.CITY, in.id, city.law.offence(in.kind).label() + " in " + districtName(in.district));
        if (suspect == city.me && !named(suspect)) city.notices.post("Search over: they never got your name");
    }

    /** One identifier row for the HUD: its label, and UNKNOWN (police don't have it), MATCH (it is on you now) or CLEAR. */
    public record IdRow(String key, String label, String state) {}
    /**
     * The identifiers the displayed case holds against the player (one case: the one the stars show), as the HUD may show
     * them: only what was communicated or is reasonably apparent - the legal identity, an accomplice seen with you, each
     * garment slot described, and whether a camera recorded it. Never a secret recording or unknown police knowledge.
     */
    public List<IdRow> identifiers() {
        Incident top = shown().incident();
        List<IdRow> rows = new ArrayList<>();
        Link l = top == null ? null : top.links.get(city.me);
        if (l == null || l.cleared) return rows;   // some other poor sod's crime scene: nothing on the player to list
        rows.add(new IdRow("id", "ID", l.stage.ordinal() >= Stage.CONFIRMED.ordinal() ? "MATCH" : "UNKNOWN"));
        String assoc = l.desc.get("associate");
        boolean together = assoc != null && g.actor(Long.parseLong(assoc)) instanceof Npc a && a.alive && a.companionOf == city.me && a.distTo(g.player) < 14;
        rows.add(new IdRow("associate", "ALLY", assoc == null ? "UNKNOWN" : together ? "MATCH" : "CLEAR"));
        // the outfit: every garment slot described (hat, top, over, legs, mask, eyes) read as one - it still matches while at
        // least half of what they described is still worn, and is clear once most of it has been changed
        int described = 0, still = 0;
        for (String slot : ID_SLOTS) {
            String v = l.desc.get("slot:" + slot);
            if (v == null) continue;
            described++;
            if (v.equals(wornNow(slot))) still++;
        }
        rows.add(new IdRow("outfit", "OUTFIT", described == 0 ? "UNKNOWN" : still * 2 >= described ? "MATCH" : "CLEAR"));
        // the weapon they saw: matches while that kind of weapon is out in the hand
        String weapon = l.desc.get("weapon");
        rows.add(new IdRow("weapon", "WEAPON", weapon == null ? "UNKNOWN" : weapon.equals(weaponOf(g.player)) ? "MATCH" : "CLEAR"));
        String cctv = "UNKNOWN";
        for (String[] f : top.footage) {
            var r = city.security.record(parseOr(f[0], -1));
            if (r == null) continue;
            String st = switch (r.state) { case ACQUIRED -> "ACQUIRED"; case DELETED, EXPIRED -> "DELETED"; default -> "RECORDED"; };
            if (st.equals("ACQUIRED") || st.equals("RECORDED") && !cctv.equals("ACQUIRED") || cctv.equals("UNKNOWN")) cctv = st;
        }
        rows.add(new IdRow("cctv", "CCTV", cctv));
        return rows;
    }
    /** The wanted level shown (0 when none). */
    public int stars() { Incident in = displayed(); return in == null ? 0 : in.stars; }
    /**
     * (dark.law.Arrests) The player broke an officer's hold or ran from the cuffs: a star more on the case shown, and the
     * pursuit back on from where they stand.
     */
    public void resisted(String how) {
        Incident in = displayed();
        if (in == null) return;
        in.stars = Math.min(MAX_STARS, in.stars + 1); in.tier = Math.max(in.tier, in.stars); in.peak = Math.max(in.peak, in.stars);
        in.pursuit = Pursuit.PURSUING; in.hadContact = true; in.lastContact = g.time; in.lastX = g.player.x; in.lastZ = g.player.z;
        in.searchUntil = Math.max(in.searchUntil, g.time + budget(in));
        g.state.commit("ResistedArrest", city.me, 0, DevCity.CITY, in.id, how + "; " + in.stars + " stars");
        log("player " + how + ": incident " + in.id + " now " + in.stars + " stars");
    }
    /**
     * (dark.law.K9) A police dog has found the player: a search gone cold is a pursuit again from where the dog is, and the
     * units converge there (no extra star: finding someone is not a new offence).
     */
    public void k9Found(float x, float z, String why) {
        Incident in = displayed();
        if (in == null) return;
        boolean was = in.pursuit == Pursuit.PURSUING || in.pursuit == Pursuit.CONTAINMENT;
        if (in.pursuit != Pursuit.SEARCHING && in.pursuit != Pursuit.DORMANT && !was) return;
        in.pursuit = in.stars >= 3 ? Pursuit.CONTAINMENT : Pursuit.PURSUING;
        in.stars = Math.max(1, in.stars); in.hadContact = true; in.lastContact = g.time; in.lastX = x; in.lastZ = z;
        in.searchUntil = Math.max(in.searchUntil, g.time + budget(in));
        if (!was) { g.state.commit("PursuitReopened", 0, city.me, DevCity.CITY, in.id, why); log("pursuit for incident " + in.id + " reopened: " + why); }
    }
    /** The case the stars show: the highest applicable known response, ties to the more direct phase (as hud() picks). */
    Incident displayed() {
        Incident best = null; int bt = 0; int bp = -1;
        for (Incident in : incidents.values()) {
            Link l = in.links.get(city.me);
            if (l == null || l.cleared || in.stars <= 0) continue;
            int ph = in.pursuit == Pursuit.PURSUING || in.pursuit == Pursuit.CONTAINMENT ? 3 : in.pursuit == Pursuit.SEARCHING && in.hadContact ? 2 : 1;
            if (in.stars > bt || in.stars == bt && ph > bp) { best = in; bt = in.stars; bp = ph; }
        }
        return best;
    }

    /**
     * How well what an officer sees now fits the description of this case (0..1): each described channel that can be seen
     * now counts by its weight; a channel that can't be seen is unknown (left out), never a mismatch. A confirmed identity
     * the officer has been told of lets the face be recognised.
     */
    public float match(Incident in, Link l, Npc officer) {
        float got = 0, of = 0;
        String app = appearanceOf(g.player), cl = rpg.law.Evidence.keyNow(rpg.law.Evidence.Kind.ATTIRE, g.player), wp = weaponOf(g.player);
        for (var e : l.desc.entrySet()) {
            float w = channelWeight.getOrDefault(e.getKey(), 0.2f);
            switch (e.getKey()) {
                // a face behind a mask can't be seen: unknown, not a mismatch
                case "appearance" -> { if (wornNow("mask").isEmpty()) { of += w; if (e.getValue().equals(app)) got += w; } }
                case "clothing" -> { if (!slotsKnown(l)) { of += w; if (e.getValue().equals(cl)) got += w; } }
                case "weapon" -> { if (wp != null) { of += w; if (e.getValue().equals(wp)) got += w; } }
                case "associate" -> { if (g.actor(Long.parseLong(e.getValue())) instanceof Npc a && a.alive && a.companionOf == city.me && a.distTo(g.player) < 10) { of += w; got += w; } }
                default -> {
                    // a garment slot described: matched against what is worn now (a changed or removed piece no longer matches)
                    if (e.getKey().startsWith("slot:")) { float sw = SLOT_WEIGHT.getOrDefault(e.getKey().substring(5), 0.1f); of += sw; if (e.getValue().equals(wornNow(e.getKey().substring(5)))) got += sw; }
                }
            }
        }
        // (dark.law.Leads) the sole of a trail from the scene, and an injury when someone else bled there
        float[] lead = city.leads.fit(in, officer, channelWeight.getOrDefault("footwear", 0.18f), channelWeight.getOrDefault("injury", 0.12f));
        of += lead[0]; got += lead[1];
        float fit = of <= 0 ? 0 : got / of;
        if (l.stage.ordinal() >= Stage.CONFIRMED.ordinal() && in.informed.contains(officer.id)) fit = Math.max(fit, officer.distTo(g.player) < 12 ? 1f : 0.7f);
        return fit;
    }
    /** An officer who, by their own eyes and what they have been told, recognises the player for this case (else null). */
    Npc recognised(Incident in, Link l, float dt) {
        Npc best = null;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || (n.role != Npc.Role.GUARD && n.role != Npc.Role.OFFICER) || g.law.inCustody(n)) continue;
            Aware aw = awareness.computeIfAbsent(n.id, k -> new Aware());
            boolean sees = !g.notarget() && n.distTo(g.player) < contactRange && g.ai.canSee(n,g.player);
            // a case officers were told of reaches whoever is on duty in the department (the dispatcher's broadcast)
            if (in.stars >= 2 || in.pursuit == Pursuit.SEARCHING) in.informed.add(n.id);
            if (!sees) {
                aw.score = Math.max(0, aw.score - dt * 0.15f);
                if (aw.stage == Awareness.ENGAGED || aw.stage == Awareness.RECOGNIZED) aw.stage = aw.score < forget ? Awareness.CONTACT_LOST : aw.stage;
                continue;
            }
            float fit = match(in, l, n);
            // the more of the description still on them, the quicker an officer puts it together
            aw.score += (fit - aw.score) * Math.min(1, dt * (0.8f + 4.2f * fit));
            aw.seen = g.time;
            boolean was = aw.stage == Awareness.RECOGNIZED || aw.stage == Awareness.ENGAGED;
            if (was && aw.score >= forget || aw.score >= recognise) aw.stage = was ? aw.stage : Awareness.RECOGNIZED;
            else aw.stage = aw.score >= 0.4f ? Awareness.INVESTIGATING : aw.score >= 0.2f ? Awareness.SUSPICIOUS : Awareness.OBSERVANT;
            if ((aw.stage == Awareness.RECOGNIZED || aw.stage == Awareness.ENGAGED) && best == null) best = n;
        }
        return best;
    }
    /** The awareness stage of one officer (for the case view and tests). */
    public Awareness awarenessOf(long officer) { Aware a = awareness.get(officer); return a == null ? Awareness.UNAWARE : a.stage; }

    // ------------------------------------------------------------------ investigations (real officer time; no invented proof)
    private final int warningLimit = Math.max(2, (int)dark.Data.lng("sceneControl", "warnings", 3));
    private final double warningInterval = Math.max(1, dark.Data.num("sceneControl", "intervalSeconds", 5));
    private final float clearance = (float)dark.Data.num("sceneControl", "clearance", 2.5);
    private void releaseUnit(long id) {
        Long incident=assigned.remove(id);
        if(incident!=null && g.actor(id) instanceof Npc n && n.duty!=null && n.duty.incident==incident
                && (n.duty.kind==rpg.ai.Duty.Kind.CORDON || n.duty.kind==rpg.ai.Duty.Kind.CLEAR)) {
            n.duty=null;
            n.nextThink=0;
        }
    }

    private void releasePursuit() {
        for(long id:new ArrayList<>(assigned.keySet())) releaseUnit(id);
        sweeps.clear();
    }

    private double nextSceneScan;

    /** Active investigators own the boundary. Nothing happens to a passer-by at an empty scene. */
    void controlScenes() {
        if (g.time < nextSceneScan) return;
        nextSceneScan = g.time + 0.4;
        for (Npc n : g.npcs) {
            var duty = n.duty;
            if (duty == null || duty.incident == 0) continue;
            Incident in = incidents.get(duty.incident);
            if (in == null) continue;
            boolean scene = duty.kind == rpg.ai.Duty.Kind.SCENE || duty.kind == rpg.ai.Duty.Kind.MOVE_ASIDE
                    && !orderedOut.getOrDefault(in.id, java.util.Collections.emptySet()).contains(n.id);
            if (scene || duty.kind == rpg.ai.Duty.Kind.RESPOND && !in.tasks.isEmpty()) {
                if (investigating(in) && (!scene || perimeters.stream().anyMatch(pm ->
                        pm.incident == in.id && pm.active() && pm.type.equals("SCENE")))) continue;
                n.duty = null;
                n.nextThink = 0;
            }
        }
        Perimeter nearest = null;
        Npc speaker = null;
        double distance = Double.MAX_VALUE;
        for (Perimeter pm : new ArrayList<>(perimeters)) {
            if (!pm.type.equals("SCENE")) continue;
            Incident in = incidents.get(pm.incident);
            pm.units.clear();
            double d = Math.hypot(g.player.x - pm.x, g.player.z - pm.z);
            if (d > pm.r && pm.warnings > 0) { city.notices.clearSceneWarning(); pm.warnings = 0; pm.nextWarning = 0; }
            if (!pm.active() || in == null || !investigating(in)) {
                if (pm.active()) pm.status="CLEARED";
                if (pm.backup!=0 || pm.interviewing!=0 || pm.warnings!=0) city.notices.clearSceneWarning();
                pm.backup=0;
                pm.interviewing=0;
                pm.warnings=0;
                continue;
            }
            Task task = null;
            for (Task t : in.tasks) if (!t.done()) { task = t; break; }
            if (task == null || task.officer == 0 || !(g.actor(task.officer) instanceof Npc officer)
                    || !officer.alive || !officer.loaded || g.law.inCustody(officer)
                    || assigned.containsKey(officer.id) || officer.fightTarget != 0 || officer.hunt != null) continue;
            if (officer.duty!=null && officer.duty.kind==rpg.ai.Duty.Kind.RESPOND && officer.duty.incident==in.id)
                officer.duty=null;
            if (officer.duty != null && officer.duty.kind != rpg.ai.Duty.Kind.SCENE) continue;
            // (a boundary guard handed the case's next task keeps no post out at the tape: the work is done at the scene)
            if (pm.backup == officer.id) pm.backup = 0;
            if (officer.duty == null || officer.duty.incident != in.id || Math.hypot(officer.duty.x - pm.x, officer.duty.z - pm.z) > 6) {
                float[] post = openGround(pm.x, pm.z, 4);
                if (post == null) post = new float[]{pm.x, pm.z};
                officer.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.SCENE, in.id, post[0], post[1], officer.yaw,
                        true, g.time + 1.5, "securing the reported scene");
                officer.nextThink = 0;
            }
            officer.duty.until = g.time + 1.5;
            if (Math.hypot(officer.x - pm.x, officer.z - pm.z) > pm.r) continue;
            pm.units.add(officer.id);
            boolean asking=foundThere(pm,in,officer);
            Npc cover=staffBoundary(pm,in,officer);
            if (asking) { }
            else if ("Interview witnesses".equals(task.kind)) interview(pm,in,officer);
            else pm.interviewing=0;
            if (g.time >= pm.nextCrowd) {
                // Each officer directs residents they can actually see. Keep the interviewer on task.
                int moved=cover==null ? 0 : clearBystanders(pm,in,cover,4);
                if (pm.interviewing==0 && moved<4) moved+=clearBystanders(pm,in,officer,4-moved);
                pm.nextCrowd=g.time+(moved>0 ? 2 : 0.5);
            }
            if (cover!=null && (pm.interviewing!=0 || !g.ai.canSee(officer,g.player))) officer=cover;
            if (cover != null) confer(pm, in, g.actor(task.officer) instanceof Npc lead ? lead : officer, cover);
            if (d > pm.r || pm.interviewing!=0 && officer.id==task.officer) continue;
            Link link = in.links.get(city.me);
            if (pm.charged || in.kind.equals("OBSTRUCTION") || g.notarget() || !g.player.alive
                    || g.law.inCustody(g.player) || in.victim == city.me || activelyPursued()
                    || link != null && !link.cleared && link.stage.ordinal() >= Stage.SUSPECTED.ordinal()
                    || worksHere(pm.x, pm.z, pm.r) || !g.ai.canSee(officer, g.player)) continue;
            officer.duty.faceYaw = (float)Math.atan2(officer.x - g.player.x, officer.z - g.player.z);
            officer.duty.focusUntil = g.time + 1.2;
            if (d < distance) { nearest = pm; speaker = officer; distance = d; }
        }
        if (nearest == null || g.time < nearest.nextWarning) return;
        nearest.nextWarning = g.time + warningInterval;
        if (nearest.warnings >= warningLimit) {
            city.notices.clearSceneWarning();
            nearest.charged = true;
            g.law.witnessedObstruction(speaker, nearest.incident);
            return;
        }
        nearest.warnings++;
        String line = nearest.warnings == warningLimit ? "Final warning. Leave the scene or face arrest for obstruction."
                : nearest.warnings == 1 ? "Police investigation. Please step outside the scene." : "Move back. You're obstructing the investigation.";
        g.ai.say(speaker, line);
        city.notices.sceneWarning(nearest.warnings == warningLimit ? "Last warning: step back" : "Police scene: step back");
        g.state.commit("SceneWarning", speaker.id, city.me, DevCity.CITY, nearest.incident, line);
    }

    /**
     * (gamefixes: officers at a scene did not talk to each other) the lead and the officer holding the boundary compare
     * notes now and then: what the scene is, what they have (bodies, blood, statements), what is left to do. Every line is
     * read from the incident's own state, never canned for a particular scene; the two turn to each other while they talk.
     */
    public long conferences;
    private void confer(Perimeter pm, Incident in, Npc lead, Npc other) {
        if (lead == other || g.time < pm.nextConfer || lead.distTo(other) > 16 || !lead.loaded || !other.loaded) return;
        if (lead.speech != null || other.speech != null) { pm.nextConfer = g.time + 1.5; return; }
        pm.nextConfer = g.time + 11 + (pm.id % 4) * 2;
        int bodies = 0, blood = 0;
        if (g.gore != null) for (var e : g.gore.evidence) {
            if (Math.hypot(e.x - pm.x, e.z - pm.z) > pm.r + 2) continue;
            if (e.kind == rpg.combat.Gore.Kind.BODY) bodies++; else if (e.kind == rpg.combat.Gore.Kind.BLOOD) blood++;
        }
        for (Npc d : g.npcs) if (!d.alive && d.corpse != 0 && Math.hypot(d.x - pm.x, d.z - pm.z) <= pm.r + 2) bodies = Math.max(bodies, 1);
        long statements = in.reports.size();
        String what = city.law.offence(in.kind).label().toLowerCase();
        float progress = investigationProgress(in);
        String next = null; for (Task t : in.tasks) if (!t.done()) { next = t.kind.toLowerCase(); break; }
        int turn = pm.conferred++;
        conferences++;
        String ask, answer;
        switch (turn % 4) {
            case 0 -> { ask = "What've we got?"; answer = bodies > 1 ? bodies + " down. This is a bad one." : bodies == 1 ? "One body. Looks like " + what + "." : "Looks like " + what + ". " + (blood > 0 ? "There's blood on the ground." : "No victim on scene."); }
            case 1 -> { ask = statements > 0 ? "Anyone see anything?" : "Any witnesses?"; answer = statements > 1 ? statements + " statements so far." : statements == 1 ? "One statement. Not much to go on." : "Nobody's talking yet."; }
            case 2 -> { ask = "How long are we here?"; answer = progress >= 0.66f ? "Nearly done. Just wrapping up." : next != null ? "Still need to " + next + "." : "A while yet."; }
            default -> { ask = bodies > 0 ? "EMS on the way for the body?" : "Keep the tape up?"; answer = bodies > 0 ? (city.remains.bodies.values().stream().anyMatch(b -> b.unit != 0) ? "They're on it." : "Called it in. Waiting on them.") : "Until we're done. Keep people back."; }
        }
        lead.lookAt = other.id; lead.lookUntil = g.time + 4;
        other.lookAt = lead.id; other.lookUntil = g.time + 4;
        g.ai.say(lead, ask);
        city.sceneReplies.add(new Object[]{other.id, answer, g.time + 1.8});
        g.state.commit("SceneConference", lead.id, other.id, DevCity.CITY, in.id, ask + " / " + answer);
    }

    /** Poking about after a noise with nobody to find: a body on the pavement outranks that. */
    private boolean idleSearch(Npc n,long incident) {
        Incident in=incidents.get(incident);
        return n.hunt!=null && n.hunt.target==0 && !n.hunt.backup && in!=null && in.victim!=0 && in.severity>=2;
    }
    private boolean fitForScene(Npc n,long incident) {
        return n.alive && n.watch() && !g.law.inCustody(n) && !city.narcotics.holds(n.id) && !assigned.containsKey(n.id) && n.ragdoll==0
                && n.fightTarget==0 && (n.hunt==null || idleSearch(n,incident)) && n.goal!=rpg.ai.Brain.Goal.AID
                && g.law.homicide.workedBy(n.id)==null && !collar(n,incident)
                && (n.duty==null || n.duty.incident==incident &&
                    (n.duty.kind==rpg.ai.Duty.Kind.SCENE || n.duty.kind==rpg.ai.Duty.Kind.RESPOND));
    }

    /** What each patrol officer is up to instead of taking this scene (checks and debugging). */
    public String staffing(long incident) {
        List<String> out = new ArrayList<>();
        for (String key : rosters.getOrDefault("patrol", List.of())) {
            Long id = Residents.IDS.get(key);
            if (id == null || !(g.actor(id) instanceof Npc n)) { out.add(key + " missing"); continue; }
            out.add(n.name.split(" ")[0] + " " + (!n.alive ? "dead" : busy(id) ? "on another scene" : assigned.containsKey(id) ? "assigned " + assigned.get(id) : g.law.inCustody(n) ? "held" : n.ragdoll != 0 ? "down"
                    : n.fightTarget != 0 ? "fighting " + g.nameOf(n.fightTarget) : n.hunt != null ? "hunting " + g.nameOf(n.hunt.target) + String.format(" for %.0f s", g.time - n.hunt.startedAt)
                    : n.goal == rpg.ai.Brain.Goal.AID ? "helping someone" : g.law.homicide.workedBy(id) != null ? "on a murder" : n.duty != null && n.duty.incident != incident ? "on " + n.duty.kind + " for " + n.duty.incident : "free"));
        }
        return String.join(", ", out);
    }

    /** Prefer the officer already responding, then local patrols by travel distance. */
    private Npc nearestPatrol(Incident in,long except) {
        Npc best=null;
        double cost=Double.MAX_VALUE;
        for (String key:rosters.getOrDefault("patrol",List.of())) {
            Long id=Residents.IDS.get(key);
            if (id==null || id==except || busy(id) || !(g.actor(id) instanceof Npc n) || !fitForScene(n,in.id)) continue;
            double score=Math.hypot(n.x-in.x,n.z-in.z);
            if (!n.homeJurisdiction.equals(DevCity.jurisdiction(in.x,in.z))) score+=24;
            if (n.duty!=null && n.duty.kind==rpg.ai.Duty.Kind.RESPOND) score-=40;
            if (score<cost) { cost=score; best=n; }
        }
        return best;
    }

    /** Keep one officer available to speak with witnesses while another manages foot traffic. */
    private Npc staffBoundary(Perimeter pm,Incident in,Npc lead) {
        Npc guard=pm.backup!=0 && g.actor(pm.backup) instanceof Npc n ? n : null;
        if (guard!=null && (guard==lead || !fitForScene(guard,in.id) || busy(guard.id))) {
            pm.backup=0; guard=null;
        }
        if (guard==null && g.time>=pm.nextStaff) {
            pm.nextStaff=g.time+3;
            int crowd=0;
            for (Npc n:g.npcs) if (n.loaded && n.alive && !n.watch() && Math.hypot(n.x-pm.x,n.z-pm.z)<pm.r) crowd++;
            if (crowd<3 && in.severity<2 && pm.interviewing==0) return null;
            guard=nearestPatrol(in,lead.id);
            if (guard==null) return null;
            float[] at=openGround(pm.x,pm.z+pm.r*0.65f,4);
            if (at==null) return null;
            pm.backup=guard.id;
            guard.duty=new rpg.ai.Duty(rpg.ai.Duty.Kind.SCENE,in.id,at[0],at[1],0,true,g.time+1.5,"keeping the scene boundary clear");
            guard.nextThink=0;
            radio(lead,pickLine(lead,"I'll take statements. Keep the way clear.", "Can you keep the crowd back?",
                    "Give me some room to work here.", "Keep a lane open for medical.", "Watch the perimeter for me."));
            g.state.commit("SceneSupport",lead.id,guard.id,DevCity.CITY,in.id,"perimeter assigned");
        }
        if (guard==null || guard.duty==null) { pm.backup=0; return null; }
        guard.duty.until=g.time+1.5;
        if (!guard.loaded || Math.hypot(guard.x-pm.x,guard.z-pm.z)>pm.r) return null;
        pm.units.add(guard.id);
        return guard;
    }

    private rpg.ai.Memory account(Npc witness,long event) {
        for (var memory:witness.memories)
            if (memory.eventId==event && memory.subject!=0 && memory.pendingReport()
                    && (memory.witness==0 || memory.witness==witness.id)) return memory;
        return null;
    }

    /**
     * Hoodie: she's stood in the broken glass and we wave her out with the customers. Whoever's right there when the first
     * officer walks in gets held and asked. Being there proves nothing: no name, no link, no bounty comes of it.
     */
    private boolean foundThere(Perimeter pm,Incident in,Npc lead) {
        if (pm.lookUntil==0) pm.lookUntil=g.time+4;
        if (pm.found==0 && g.time<pm.lookUntil) {
            double near=3;
            if (in.kind.equals("VANDALISM")) for (Npc n:g.npcs) {
                double d=Math.hypot(n.x-in.x,n.z-in.z);
                if (d>=near || !n.loaded || !n.alive || n.watch() || n.id==in.victim || n.duty!=null && !city.alarm.shock.busy(n) || n.asleep() || n.ragdoll!=0 || Math.abs(n.y-lead.y)>2
                        || in.links.containsKey(n.id) || city.alarm.shock.standingBy(n) || g.law.inCustody(n) || !g.vox.clear(lead.x,lead.eyeY(),lead.z,n.x,n.eyeY(),n.z,true,true)   // he can turn his head. He had his back to her and picked the bloke behind her
                        // he's the one who rang us. Asking him gets "I don't know" out of a man who's just told us her name
                        || n.memories.stream().anyMatch(k -> k.eventId==in.id && k.subject!=0 && k.witnessed())) continue;
                near=d; pm.found=n.id; pm.foundUntil=g.time+12; pm.nextStatement=g.time+.7+(lead.id%5)*.12; pm.lookUntil=-1;
            }
        }
        if (pm.found==0) return false;
        // gone, fighting, legging it, or somebody's named them by now: not a chat any more
        if (g.time>pm.foundUntil || !(g.actor(pm.found) instanceof Npc n) || !n.loaded || !n.alive || n.ragdoll!=0 || n.fightTarget!=0 || n==city.klasp.locked
                || n.goal==rpg.ai.Brain.Goal.FLEE || g.law.inCustody(n) || in.links.containsKey(n.id)) { pm.found=0; pm.interviewing=0; return false; }
        n.waitUntil=g.time+.5;
        var duty=lead.duty; double d=n.distTo(lead);
        duty.faceYaw=(float)Math.atan2(lead.x-n.x,lead.z-n.z); duty.focusUntil=g.time+2;
        if (d>2.7) { duty.x=n.x; duty.z=n.z; duty.arrivedAt=-1; return true; }
        if (pm.interviewing!=n.id) {
            // turn round first, then open your mouth. He was shouting at her with the back of his head
            if (g.time<pm.nextStatement || !g.ai.canSee(lead,n)) return true;
            pm.interviewing=n.id; pm.nextStatement=g.time+2.2;
            g.ai.reply(lead,pickLine(lead,"You there, stay where you are. What happened here?","Hold on, you're not going yet. Were you here when it broke?","Hands where I can see them. What are you doing in the middle of this?"));
            return true;
        }
        if (g.time<pm.nextStatement) return true;
        // heard it, or found it like that: he says so, he's probably been telling everybody else
        boolean heard=n.memories.stream().anyMatch(k -> k.eventId==in.id && k.subject==0);
        g.ai.reply(n,heard ? pickLine(n,"I heard it go. I didn't see who.","There was a bang and it was like this. I never saw anybody.","Heard it, turned round, and there it was. That's all I've got.")
                : pickLine(n,"I was just stood here.","Don't look at me, I was shopping.","I don't know, alright? Can I go?"));
        g.state.commit("SceneQuestioned",n.id,lead.id,DevCity.CITY,in.id,"found at the scene, asked and let go");
        pm.nextStatement=g.time+2; pm.found=0; pm.interviewing=0;
        return true;
    }

    private void interview(Perimeter pm,Incident in,Npc lead) {
        if (g.time<pm.nextStatement) return;
        Npc chosen=null;
        double nearest=Double.MAX_VALUE;
        for (Npc n:g.npcs) {
            if (!n.loaded || !n.alive || n.watch() || n.asleep() || n.ragdoll!=0 || n.fightTarget!=0
                    || n==city.klasp.locked || n.goal==rpg.ai.Brain.Goal.FLEE
                    || Math.hypot(n.x-pm.x,n.z-pm.z)>pm.r-1 || account(n,in.id)==null
                    || !g.ai.canSee(lead,n)) continue;
            double d=n.distTo(lead);
            if (n.id==pm.interviewing) { chosen=n; nearest=d; break; }
            if (d<nearest) { chosen=n; nearest=d; }
        }
        if (chosen==null) { pm.interviewing=0; return; }
        var duty=lead.duty;
        if (nearest<=2.7 && pm.interviewing!=chosen.id) {
            pm.interviewing=chosen.id;
            g.ai.reply(lead,pickLine(lead,"Did you see what happened here?", "Can you tell me what you saw?",
                    "Where were you standing when it happened?", "Did you get a good look at anybody?",
                    "Can I get a statement from you?", "Take your time. What happened first?",
                    "Did you see which way they went?", "Was anyone else here when it happened?"));
            pm.nextStatement=g.time+1.5;
        }
        duty.faceYaw=(float)Math.atan2(lead.x-chosen.x,lead.z-chosen.z);
        duty.focusUntil=g.time+2;
        if (nearest>2.7) {
            pm.interviewing=0;
            duty.x=chosen.x; duty.z=chosen.z; duty.arrivedAt=-1;
            return;
        }
        if (g.time<pm.nextStatement) return;
        var memory=account(chosen,in.id);
        if (city.roles.tight(chosen.id)) {
            memory.withheld=true;
            g.ai.reply(chosen,"I didn't see nothing.");
            pm.nextStatement=g.time+2; pm.interviewing=0;
            return;
        }
        g.law.report(chosen,memory,lead);
        if (memory.reported) {
            g.ai.reply(chosen,"I saw it. I'll tell you what I remember.");
            g.state.commit("SceneStatement",chosen.id,lead.id,DevCity.CITY,in.id,"eyewitness interviewed");
        }
        pm.nextStatement=g.time+2;
        pm.interviewing=0;
    }

    private int clearBystanders(Perimeter pm, Incident in, Npc officer, int budget) {
        int moved = 0;
        for (Npc n : g.npcs) {
            if (!n.loaded || !n.alive || n.watch() || n.id == in.victim || n.duty != null || n.id==pm.interviewing || n.id==pm.found || n.hunt != null
                    || city.alarm.shock.standingBy(n)   // Jim: it's his shop, he takes himself outside
                    || city.ems.out(n)   // shooing the bloody paramedics off, brilliant policing
                    || n.fightTarget != 0 || n.asleep() || n.ragdoll != 0 || g.law.inCustody(n)
                    || n.goal == rpg.ai.Brain.Goal.AID || n.goal == rpg.ai.Brain.Goal.FLEE
                    || n.goal == rpg.ai.Brain.Goal.FIGHT || n == city.klasp.locked) continue;
            float dx = n.x - pm.x, dz = n.z - pm.z;
            if (dx*dx + dz*dz > pm.r*pm.r || Math.abs(n.y - officer.y) > 2 || !g.ai.canSee(officer,n)) continue;
            if (account(n,in.id)!=null) continue;
            // he's named her himself and holds the door open for her. No
            if (in.links.get(n.id) instanceof Link l && !l.cleared) continue;
            double angle = Math.atan2(dz, dx);
            // A nearby point can be on the far side of a fence. Prefer a clear walk before routing around obstacles.
            for (int attempt = 0; attempt < 16; attempt++) {
                int i = attempt % 8;
                double a = angle + (i % 2 == 0 ? 1 : -1) * ((i+1)/2) * Math.PI/4;
                float[] at = openGround(pm.x + (float)Math.cos(a)*(pm.r+clearance),
                        pm.z + (float)Math.sin(a)*(pm.r+clearance), 2);
                if (at == null || Math.hypot(at[0]-pm.x, at[1]-pm.z) < pm.r + 1.4f
                        || !g.vox.navigation.validPoint(at[0], n.y, at[1], door -> true)) continue;
                if (attempt < 8 && !g.vox.navigation.validLeg(n.x,n.y,n.z,at[0],n.y,at[1],door -> false)) continue;
                n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, pm.incident, at[0], at[1],
                        (float)Math.atan2(at[0]-pm.x, at[1]-pm.z), false, g.time+30, "clearing a police scene");
                n.nextThink = 0;
                if (++moved == 1) radio(officer, pickLine(officer,"Everyone back, please. Keep the scene clear.", "Please move back. Give us some room.",
                        "Stay outside the perimeter, folks.", "Can you clear the way for us?", "Step back, please. Mind the evidence."));
                break;
            }
            if (moved >= budget) break;
        }
        return moved;
    }

    /** Hoodie: he watched her do it and she's right there. Then he's got an arrest to make, not a scene to tape off. */
    private boolean collar(Npc o,long incident) {
        Incident in=incidents.get(incident);
        if (in==null || g.state.minutes-in.minutes>20) return false;
        for (var k:o.memories) if (k.eventId==incident && k.subject!=0 && k.witnessed() && g.actor(k.subject) instanceof Npc s && s!=o
                && s.alive && s.loaded && !s.watch() && s.ragdoll==0 && !g.law.inCustody(s) && s.distTo(o)<15 && g.ai.canSee(o,s)) return true;
        return false;
    }
    private double nextStumble;
    /** Hoodie: he's stood two metres from a smashed shop and strolls off on patrol. His scene now, no phone call needed. */
    private void stumbled() {
        if (g.time<nextStumble) return;
        nextStumble=g.time+.4;
        for (Incident in:new ArrayList<>(incidents.values())) {
            if (!in.kind.equals("VANDALISM") || g.state.minutes-in.minutes>30 || in.discovered && !investigating(in) || attended(in)) continue;
            for (String key:rosters.getOrDefault("patrol",List.of())) {
                Long id=Residents.IDS.get(key);
                if (id==null || !(g.actor(id) instanceof Npc n) || !n.loaded || n.asleep() || n.duty!=null || busy(id) || !fitForScene(n,in.id)
                        || Math.hypot(n.x-in.x,n.z-in.z)>8 || !g.vox.clear(n.x,n.eyeY(),n.z,in.x,n.y+1.2f,in.z,true,true)) continue;
                // the mess is all he's got: nobody's name comes with it
                if (!in.discovered) report(in.id,"evidence:wreck",0,null,1,1);
                Task t=null; for (Task x:in.tasks) if (!x.done()) { t=x; break; }
                if (t==null) break;
                // whoever dispatch had on the way can turn round
                if (t.officer!=0 && g.actor(t.officer) instanceof Npc old) release(old);
                for (Npc o:g.npcs) if (o!=n && o.duty!=null && o.duty.incident==in.id && o.duty.kind==rpg.ai.Duty.Kind.RESPOND) { o.duty=null; o.nextThink=0; }
                t.officer=n.id; t.bestDistance=Float.POSITIVE_INFINITY; t.advancedAt=g.time;
                send(n,t.tx(in),t.tz(in));
                g.state.commit("SceneFound",n.id,0,DevCity.CITY,in.id,"walked in on it");
                break;
            }
        }
    }
    /** An officer's already standing there, for this one or for another case on the same spot. */
    private boolean attended(Incident in) {
        for (Incident o:incidents.values()) {
            if (o!=in && (!investigating(o) || Math.hypot(o.x-in.x,o.z-in.z)>SAME_SCENE)) continue;
            for (Task t:o.tasks) if (!t.done()) {
                if (t.officer!=0 && g.actor(t.officer) instanceof Npc n && n.loaded && Math.hypot(n.x-in.x,n.z-in.z)<10) return true;
                break;
            }
        }
        return false;
    }

    /** Somebody's already working another case on the same patch of ground; this one's theirs to get to next. */
    private boolean covered(Incident in, List<Incident> open) {
        for (Incident o : open) {
            if (o == in || Math.hypot(o.x-in.x, o.z-in.z) > SAME_SCENE || Math.abs(o.minutes-in.minutes) > 60) continue;
            for (Task x : o.tasks) if (!x.done()) { if (x.officer != 0) return true; break; }
        }
        return false;
    }
    /** How far apart two incidents can be and still be one scene to work (m). */
    static final float SAME_SCENE = rpg.Tuning.f("enforcement.sameScene", 25);

    void investigate(float dt) {
        for (Long id:new ArrayList<>(posts.keySet())) if (!busy(id) && g.actor(id) instanceof Npc n) release(n);
        // the most serious, most recent cases are staffed first; the rest wait for a free officer
        List<Incident> open = new ArrayList<>();
        for (Incident in : incidents.values()) if (investigating(in)) open.add(in);
        open.sort((a, b) -> a.severity != b.severity ? b.severity - a.severity : Double.compare(b.minutes, a.minutes));
        for (Incident in : open) {
            Task t = null; for (Task x : in.tasks) if (!x.done()) { t = x; break; }
            if (t == null) continue;
            if (t.officer == 0 || !(g.actor(t.officer) instanceof Npc cur) || !fitForScene(cur,in.id)) {
                long previous=t.officer;
                if (previous!=0 && g.actor(previous) instanceof Npc old) release(old);
                t.officer=0;
                // one address, one investigator: six bodies in a yard don't need the whole county stood round them
                if (covered(in,open)) continue;
                Npc next=nearestPatrol(in,previous);
                if (next!=null) {
                    t.officer=next.id;
                    t.bestDistance=Float.POSITIVE_INFINITY;
                    send(next,t.tx(in),t.tz(in));
                    if (previous!=0) {
                        radio(next,"Taking over the investigation.");
                        g.state.commit("InvestigatorChanged",previous,next.id,DevCity.CITY,in.id,t.kind);
                    }
                }
                if (t.officer == 0) continue;   // nobody free: the investigation waits (a legitimate outcome)
            }
            Npc o = (Npc) g.actor(t.officer);
            // near the scene, or unloaded (the work then progresses abstractly at half speed, still consuming the officer's time)
            float distance=(float)Math.hypot(o.x-t.tx(in),o.z-t.tz(in));
            // the paperwork gets done wherever they are; everything else is done at the place itself
            if(o.loaded && distance>=7 && !t.kind.equals("Prepare the report")) {
                // a changed post alone moves nobody once the tape is down: walk them there
                if(o.duty==null) {
                    o.duty=new rpg.ai.Duty(rpg.ai.Duty.Kind.SCENE,in.id,t.tx(in)+1.5f,t.tz(in)+1.5f,0,true,g.time+10,"going back to the scene");
                    o.nextThink=0;
                }
                if(distance<t.bestDistance-1) {
                    t.bestDistance=distance;
                    t.advancedAt=g.time;
                } else if(g.time-t.advancedAt>30) {
                    // A blocked route must not reserve the same officer indefinitely.
                    release(o);
                    if(o.duty!=null && o.duty.incident==in.id && (o.duty.kind==rpg.ai.Duty.Kind.SCENE
                            || o.duty.kind==rpg.ai.Duty.Kind.RESPOND)) o.duty=null;
                    t.officer=0;
                    var relief=nearestPatrol(in,o.id);
                    if(relief!=null) { t.officer=relief.id; send(relief,t.tx(in),t.tz(in)); }
                    t.bestDistance=Float.POSITIVE_INFINITY;
                    g.state.commit("InvestigationRouteBlocked",o.id,t.officer,DevCity.CITY,in.id,t.kind);
                }
                continue;
            }
            t.bestDistance=Float.POSITIVE_INFINITY;
            // the report waits for the detective still knocking on doors (up to a point: the paperwork has to go in)
            var murder = t.kind.equals("Prepare the report") && in.victim != 0 ? g.law.homicide.of(in.victim) : null;
            if (murder != null && murder.incident == in.id && murder.open() && (in.canvassUntil += dt) < CANVASS_WAIT) continue;
            t.progress += dt / (o.loaded ? 12f : 24f);
            if (!t.done()) continue;
            finishTask(in, t);
            Task next = null;
            for (Task x : in.tasks) if (!x.done()) { next = x; break; }
            if (next == null || !investigating(in)) release(o);
            else { next.officer = o.id; if (!Float.isNaN(next.x)) send(o, next.x, next.z); }
        }
    }
    public boolean busy(long officer) { for (Incident in : incidents.values()) if (investigating(in)) for (Task t : in.tasks) if (!t.done() && t.officer == officer) return true; return false; }
    /** An investigation still being worked: discovered, unresolved, and not yet archived (a day old with no progress left to make). */
    /** How long a case's report is held for its detective (s). */
    static final float CANVASS_WAIT = rpg.Tuning.f("homicide.canvassWait", 300);
    /** Who an incident's own evidence points at with nobody's word in it, and how strongly. */
    public Map<Long, Float> physical(long incident) {
        Map<Long, Float> out = new LinkedHashMap<>();
        Incident in = incidents.get(incident);
        if (in == null) return out;
        for (Link l : in.links.values()) {
            if (l.cleared) continue;
            float miss = 1;
            for (var s : l.sources.entrySet()) if (!s.getKey().startsWith("witness:") && !s.getKey().startsWith("detective:") && !s.getKey().startsWith("anonymous:")) miss *= 1 - Math.max(0, Math.min(1, s.getValue()));
            if (miss < 1) out.put(l.suspect, 1 - miss);
        }
        return out;
    }
    /** Police are on it right now (the street gathers to watch). */
    public boolean working(Incident in) { return investigating(in); }
    boolean investigating(Incident in) { return in.discovered && in.tasks.stream().anyMatch(task -> !task.done()) && in.pursuit != Pursuit.RESOLVED && g.state.minutes - in.minutes < 1440 && in.links.values().stream().noneMatch(l -> l.cleared && in.links.size() == 1); }
    void send(Npc n, float x, float z) {
        if (n.hunt!=null && n.hunt.target==0) { n.hunt=null; if (n.goal==rpg.ai.Brain.Goal.SEARCH) n.goal=rpg.ai.Brain.Goal.IDLE; }
        posts.putIfAbsent(n.id, new float[]{n.postX, n.postZ, n.postY});
        n.postX = x + 1.5f; n.postZ = z + 1.5f; n.postY = DevCity.FLOOR;
        if (n.routine != null) { n.routine.postX = n.postX; n.routine.postZ = n.postZ; n.routine.postY = n.postY; }
        n.nextThink = 0;
    }
    void release(Npc n) {
        float[] p = posts.remove(n.id);
        if (p == null) return;
        n.postX = p[0]; n.postZ = p[1]; n.postY = p[2];
        if (n.routine != null) { n.routine.postX = p[0]; n.routine.postZ = p[1]; n.routine.postY = p[2]; }
        n.nextThink = 0;
    }
    void finishTask(Incident in, Task t) {
        log(t.kind.toLowerCase() + " done for incident " + in.id + " by " + g.nameOf(t.officer));
        g.state.commit("InvestigationTask", t.officer, 0, DevCity.CITY, in.id, t.kind);
        switch (t.kind) {
            // a killing gets a detective of its own: the body read, the neighbours asked, a name or a cold file
            case "Assess the scene" -> {
                if (in.kind.equals("MURDER") && in.victim != 0 && g.actor(in.victim) instanceof Npc dead && !dead.alive)
                    g.law.homicide.open(in.victim, DevCity.jurisdiction(in.x, in.z), in.x, in.z, g.nameOf(t.officer) + " called for a detective.", in.id);
            }
            // Witness statements enter through the physical interview while the task is active.
            case "Review recordings" -> {
                // the tapes still holding the clip are collected (a camera source, counted once); an erased or taped-over
                // clip yields nothing, and one the staff already handed over has been counted
                for (String[] f : in.footage) {
                    var r = city.security.record(parseOr(f[0], -1));
                    if (r != null) city.security.collect(r, g.nameOf(t.officer));
                }
            }
            // (dark.law.Forensics) a shooting's casings and recovered rounds give the case its class of round
            case "Inspect evidence" -> {
                city.forensics.examine(in, t.officer);
                // (dark.law.Leads) prints, someone else's blood, the victim's call records - said aloud at the scene
                String noted = city.leads.examine(in, t.officer);
                if (noted != null && g.actor(t.officer) instanceof Npc o) radio(o, noted);
                // a bloody trail out of the scene gets walked to where it runs out, before the report is written
                float[] end = city.leads.trailEnd(in.id);
                if (end != null && in.tasks.stream().noneMatch(x -> x.kind.equals("Follow the trail"))) {
                    Task follow = new Task("Follow the trail"); follow.x = end[0]; follow.z = end[1];
                    int at = 0; while (at < in.tasks.size() && !in.tasks.get(at).kind.equals("Prepare the report")) at++;
                    in.tasks.add(at, follow);
                }
            }
            case "Follow the trail" -> {
                if (g.actor(t.officer) instanceof Npc o) {
                    Npc fits = city.leads.wearer(in, o);
                    if (fits != null && reportWith(in.id, "officer:trail", fits.id, Map.of(), 0.5f, 0.85f)) {
                        radio(o, "Shoes on " + fits.name + " match the prints from the scene. Going to have a word.");
                        g.state.commit("LeadRecorded", o.id, fits.id, DevCity.CITY, in.id, "footwear match at the trail's end");
                    } else radio(o, "Trail goes cold here. Nobody I can put to those prints.");
                }
            }
            case "Prepare the report" -> {
                boolean named = in.links.values().stream().anyMatch(x -> !x.cleared && x.stage.ordinal() >= Stage.PERSON_OF_INTEREST.ordinal());
                if (!named && in.pursuit == Pursuit.INVESTIGATING) { in.pursuit = Pursuit.DORMANT; log("incident " + in.id + " closed unresolved (no suspect identified)"); }
                // a description that never became a legal identity, with nothing left to work: closed unidentified
                for (Link x : new ArrayList<>(in.links.values())) if (!x.cleared && x.stage.ordinal() < Stage.CONFIRMED.ordinal() && !charged(in, x.suspect) && in.pursuit != Pursuit.SEARCHING && in.pursuit != Pursuit.PURSUING && in.pursuit != Pursuit.CONTAINMENT) closeUnidentified(in, x.suspect, "the investigation ended without an identification");
                endPerimeters(in, "SCENE", "CLEARED"); endPerimeters(in, "INVESTIGATION", "CONCLUDED");
            }
            default -> { }
        }
    }
    /** The detective put a name to it: filing the paperwork doesn't let them off. */
    private boolean charged(Incident in, long suspect) {
        var hc = in.victim == 0 ? null : g.law.homicide.of(in.victim);
        return hc != null && hc.incident == in.id && hc.stage == rpg.law.Homicide.Stage.CLOSED && hc.suspect == suspect;
    }
    private static long parseOr(String s, long def) { try { return Long.parseLong(s); } catch (NumberFormatException e) { return def; } }
    /** An offence's name in words (an alarm's display, a recording's label). */
    public static String offenceWord(City city, String kind) { return kind == null || kind.isEmpty() ? "incident" : city.law.offence(kind).label(); }
    /** A witness memory as a per-channel description. */
    public static Map<String, String> describe(rpg.ai.Memory m) {
        Map<String, String> at = new LinkedHashMap<>();
        if (m.evidence == null) return at;
        var k = m.evidence.key;
        if (k.get(rpg.law.Evidence.Kind.ATTIRE) != null) at.put("clothing", k.get(rpg.law.Evidence.Kind.ATTIRE));
        if (k.get(rpg.law.Evidence.Kind.HEAD) != null && k.get(rpg.law.Evidence.Kind.BUILD) != null) at.put("appearance", k.get(rpg.law.Evidence.Kind.HEAD) + "/" + k.get(rpg.law.Evidence.Kind.BUILD));
        String w = k.get(rpg.law.Evidence.Kind.WEAPON);
        if (w != null && !w.equals("FISTS")) at.put("weapon", w);
        return at;
    }
    /** The progress of an incident's investigation (done tasks / all). */
    public float investigationProgress(Incident in) { if (in.tasks.isEmpty()) return 0; int d = 0; for (Task t : in.tasks) if (t.done()) d++; return d / (float) in.tasks.size(); }

    // ------------------------------------------------------------------ restrictions (tiers 5-6), bounded and expiring
    void restrict(Incident in, int tier) {
        if (tier < 5) return;
        double until = g.state.minutes + (tier >= 6 ? 120 : 60);
        List<String> shut = new ArrayList<>(List.of("gunstore", "clothing"));
        if (tier >= 6) shut.addAll(List.of("restaurant", "diner"));
        // the hospital, the General Store and the ATM stay open: an essential route always remains
        for (String s : shut) restrictions.merge(s, until, Math::max);
        String line = department(in.district) + " News: " + (tier >= 6 ? "a national emergency" : "a county emergency") + " is under way in " + districtName(in.district) + ". Some shops are closed; the hospital and General Store stay open.";
        city.notices.post((tier >= 6 ? "State emergency: " : "Emergency: ") + "some shops closed"); notices.add(line);
        g.state.commit("Restriction", 0, 0, DevCity.CITY, in.id, line);
    }

    /**
     * One dispatcher (6.6): finite patrol, tactical and reserve rosters. Tier 1 sends one patrol unit, tier 2 three, tier 3 all of them,
     * tier 4 adds the tactical squad, tier 5 part of the reserve, tier 6 all of it - each from where it is (the tactical squad
     * from the station, the reserve from the prison muster), routed normally; losses are not replaced.
     */
    public void dispatch() {
        Incident top = null;
        for (Incident in : incidents.values()) if (in.stars > 0 && (in.pursuit == Pursuit.SEARCHING || in.pursuit == Pursuit.PURSUING || in.pursuit == Pursuit.CONTAINMENT)) {
            if (top == null || in.stars > top.stars || in.stars == top.stars && in.pursuit.ordinal() > top.pursuit.ordinal()) top = in;
        }
        city.military.dispatch(top);
        command.keySet().removeIf(id -> !incidents.containsKey(id) || incidents.get(id).stars < 5);
        int tier = top == null ? 0 : top.stars;
        List<Long> patrol = new ArrayList<>(), tactical = new ArrayList<>(), reserve = new ArrayList<>();
        // one star's a copper and a word. three and up, everybody who's got a car
        if (tier >= 1) { List<Long> p = units("patrol", top); patrol.addAll(p.subList(0, Math.min(p.size(), tier == 1 ? 1 : tier == 2 ? 3 : p.size()))); }
        // SWAT needs real contact at 4+ or a team asking. a body on the floor isn't that.
        if (tier >= 4 && top.hadContact || top != null && top.tacticalRequested) {
            // a five-member SWAT team at each station: the team nearest the incident deploys; a statewide emergency calls both
            List<Long> sw = units("tactical", top);
            if (tier >= 6 || sw.isEmpty()) tactical.addAll(sw);
            else {
                // The nearest department deploys its complete five-person team; the other station's team stays local.
                String team = g.actor(sw.get(0)) instanceof Npc lead ? lead.homeJurisdiction : null;
                for (long id : sw) if (g.actor(id) instanceof Npc n && java.util.Objects.equals(n.homeJurisdiction, team) && tactical.size() < 5) tactical.add(id);
            }
        }
        if (tier >= 5) reserve.addAll(sheriffUnits(top));
        else if (top != null) command.remove(top.id);   // below five stars the county stands down its pursuit role
        List<Long> want = new ArrayList<>(patrol); want.addAll(tactical); want.addAll(reserve);
        for (Long u : new ArrayList<>(assigned.keySet())) if (!want.contains(u)) releaseUnit(u);
        if (top == null) { sweeps.clear(); return; }
        boolean searching = top.pursuit == Pursuit.SEARCHING;
        // (4.1.8.4.1) a search splits the response: the first units search from the last sighting outward, the rest hold
        // a cordon on the search perimeter's edge, facing out along the streets; a tactical team clears the building the
        // suspect was last seen in (4.1.8.4.2), room by room, before joining the search
        List<Long> searchers = new ArrayList<>(), cordon = new ArrayList<>();
        DevCity.Place building = searching && (tier >= 4 || !tactical.isEmpty()) ? buildingAt(top.lastX, top.lastZ) : null;
        // (somebody running at the noise isn't going back to stand on a corner)
        for (long u : patrol) (searchers.size() < 2 || !searching || g.actor(u) instanceof Npc n && g.time < n.shotsTill ? searchers : cordon).add(u);
        Sweep current=sweeps.get(top.id);
        // (Command) the senior force on scene takes the building: soldiers clearing it (Military.assign) hand SWAT the
        // perimeter; with no tactical team, two patrol officers search it their own way (knock and announce, in pairs)
        boolean military = current != null && current.force == Command.Force.MILITARY && !current.done && city.military.assignedTo(top.id) > 0;
        if (military) { cordon.addAll(tactical); tactical = new ArrayList<>(); }
        DevCity.Place patrolBuilding = searching && building == null && tactical.isEmpty() && !military && searchers.size() >= 2 ? buildingAt(top.lastX, top.lastZ) : null;
        if (patrolBuilding != null && current != null && current.done && current.place.equals(patrolBuilding.id)) patrolBuilding = null;
        List<Long> patrolPair = patrolBuilding == null ? List.of() : new ArrayList<>(searchers.subList(0, 2));
        if (building!=null && current!=null && current.done && current.place.equals(building.id)
                && !current.reviewed && !current.barriers.isEmpty() && g.time>=current.nextAccessCheck) {
            current.nextAccessCheck=g.time+1;
            // An interior lock can be forced by an officer at the door. A stalled
            // search is not permission to open every exterior entrance remotely.
            if (current.force.breaches) for (var barrier : current.barriers) {
                if (!barrier.locked || barrier.removed || barrier.cellDoor) continue;
                float dx = barrier.alongXAxis() ? 0 : 1, dz = 1 - dx;
                if (!building.inside(barrier.x + dx, barrier.z + dz)
                        || !building.inside(barrier.x - dx, barrier.z - dz)) continue;
                for (long id : tactical) if (g.actor(id) instanceof Npc officer && officer.alive
                        && officer.distTo(barrier.x, barrier.z) <= 1.8 && Math.abs(officer.y - barrier.floor) < 1) {
                    breach(current, barrier, officer, top);
                    break;
                }
            }
            // An actual change to the building can make a previously unavailable objective reachable.
            if (current.barriers.stream().anyMatch(d->d.removed || !d.locked && !d.relock)) {
                current.reviewed=true;
                for (int i=0;i<current.rooms.size();i++) {
                    if (!"UNAVAILABLE".equals(current.state.get(i))) continue;
                    float[] point=current.rooms.get(i);
                    if (!g.vox.navigation.validPoint(point[0],DevCity.FLOOR,point[1],d->false)) continue;
                    current.state.set(i,"UNKNOWN");
                    current.done=false;
                }
                if (!current.done && g.actor(current.commander) instanceof Npc lead)
                    radio(lead,"Access changed. Checking the places we missed.");
            }
        }
        if (building==null || current!=null && current.done && current.place.equals(building.id)) searchers.addAll(tactical);
        // in a chase the county's in it with everybody else, or shutting the roads
        List<Long> off = new ArrayList<>(patrol); off.addAll(reserve);
        Set<Long> blocking = searching ? Set.of() : city.roadblocks.assign(top, off);
        (searching ? cordon : searchers).addAll(reserve);
        searchers.removeAll(blocking);
        if (searching && cordon.size() < 2 && searchers.size() > 3) cordon.add(searchers.remove(searchers.size() - 1));
        float ring = searchRing(top);
        for (long u : want) {
            Npc n = (Npc) g.actor(u);
            Long was = assigned.put(u, top.id);
            if (posts.containsKey(u)) release(n);
            top.informed.add(u);
            if (n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.RESPOND) n.duty = null;   // the call is now a pursuit
            if(n.duty!=null && n.duty.kind==rpg.ai.Duty.Kind.STANDOFF) continue;
            if (blocking.contains(u)) continue;
            if (patrolPair.contains(u)) continue;   // searching the building (sweep, below)
            if (searchers.contains(u)) {
                if (n.duty != null) n.duty = null;
                boolean fresh = was == null || was != top.id || n.hunt == null || n.hunt.target != city.me;
                // a search goes to where the suspect was last seen (never to where the simulation privately knows they are)
                if (fresh && (searching || !n.loaded || n.distTo(g.player) > contactRange)) {
                    n.hunt = new rpg.ai.Hunt(city.me, "a search (incident " + top.id + ")", top.lastX, top.lastZ, g.time, budget(top));
                    n.nextThink = 0;
                }
                if (n.hunt != null && n.hunt.target == city.me) { n.hunt.reach = ring; n.hunt.spread = 1.4f; }
                if (fresh && was == null) radio(n, searching ? "Copy. Searching from the last sighting." : "Copy, en route.");
            }
        }
        cordon(top, cordon, ring);
        if (building != null && !tactical.isEmpty()) sweep(top, building, tactical);
        else if (patrolBuilding != null) sweep(top, patrolBuilding, patrolPair);
        else if (!military) sweeps.remove(top.id);
    }
    /** How far the search reaches from the last sighting: wider with the response tier and the time since contact (m). */
    float searchRing(Incident in) {
        double since = in.lastContact < 0 ? 0 : g.time - in.lastContact;
        return (float) Math.min(60, 16 + 5 * in.stars + since * 0.6);
    }
    /** An officer's word on the radio (said aloud; the HUD subtitles it), not repeated by everyone at once. */
    void radio(Npc n, String line) { if (n.loaded && n.speech == null && g.ai != null) g.ai.say(n, line); }

    /**
     * The cordon (dynamic perimeter): its posts evenly round the search perimeter, each snapped to open ground
     * outside the buildings, the officer facing out from the centre. Re-placed only when the ring has grown or moved enough
     * to matter (no shuffling every tick). Too few units for a full ring is a partial cordon, and is recorded as such.
     */
    void cordon(Incident in, List<Long> units, float ring) {
        if (units.isEmpty() || in.pursuit != Pursuit.SEARCHING) {
            for (long u : units) if (g.actor(u) instanceof Npc n && n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CORDON) n.duty = null;
            return;
        }
        Perimeter pm = perimeter(in, "SEARCH", in.lastX, in.lastZ, ring, g.state.minutes + 45);
        pm.units.clear(); pm.units.addAll(units);
        String cover = units.size() >= 4 ? "ACTIVE" : "PARTIAL";
        if (!cover.equals(pm.status) && pm.active() || pm.status.equals("PARTIAL")) pm.status = cover;
        double phase = (in.id % 8) * Math.PI / 8;
        for (int i = 0; i < units.size(); i++) {
            Npc n = (Npc) g.actor(units.get(i));
            double a = phase + i * 2 * Math.PI / units.size();
            float px = in.lastX + (float) Math.sin(a) * ring, pz = in.lastZ + (float) Math.cos(a) * ring;
            float[] at = openGround(px, pz, 6);
            if (at == null) at = new float[]{px, pz};
            float face = (float) Math.atan2(-(at[0] - in.lastX), -(at[1] - in.lastZ));
            rpg.ai.Duty d = n.duty;
            if (d != null && d.kind == rpg.ai.Duty.Kind.CORDON && d.incident == in.id && Math.hypot(d.x - at[0], d.z - at[1]) < 6) { d.until = g.time + 30; continue; }
            boolean first = d == null || d.kind != rpg.ai.Duty.Kind.CORDON;
            n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CORDON, in.id, at[0], at[1], face, true, g.time + 30, "holding the cordon (incident " + in.id + ")");
            n.hunt = null; n.nextThink = 0;
            if (first) radio(n, pickLine(n, "Setting up on the perimeter.", "I'll cover this side.", "Moving to block the street."));
        }
        if (units.size() < 4) log("partial cordon for incident " + in.id + ": " + units.size() + " unit(s) on a " + (int) ring + " m ring");
    }
    /** The nearest open, standable ground to a point, outside buildings, within a few metres (rings outward), or null. */
    float[] openGround(float x, float z, int within) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int r = 0; r <= within; r++)
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                int cx = bx + dx, cz = bz + dz;
                if (cx < 2 || cz < 2 || cx >= rpg.world.WorldMap.active().sizeX - 2 || cz >= rpg.world.WorldMap.active().sizeZ - 2) continue;
                DevCity.Place in = DevCity.placeAt(cx + 0.5, cz + 0.5);
                if (in != null && !outdoors(in)) continue;
                int f = rpg.world.Ground.cell(cx + 0.5f, cz + 0.5f);
                if (!g.vox.solid(cx, f, cz) && !g.vox.solid(cx, f + 1, cz) && g.vox.solid(cx, f - 1, cz)) return new float[]{cx + 0.5f, cz + 0.5f};
            }
        return null;
    }
    /** The building a point is in (a roofed place, not a park or the street), or null. */
    DevCity.Place buildingAt(float x, float z) { DevCity.Place p = DevCity.placeAt(x, z); return p == null || outdoors(p) ? null : p; }
    static boolean outdoors(DevCity.Place p) { return p.use == DevCity.Use.PARK || p.use == DevCity.Use.PLAZA; }

    /** A building sweep under way (4.1.8.4.2): the building, its rooms, each room's state, and the commander. */
    public static final class Sweep {
        public final String place; public final List<float[]> rooms = new ArrayList<>(); public final List<String> state = new ArrayList<>();
        public long commander; public boolean stacked, done; public double started;
        /** Whose doctrine the sweep runs on (the senior force in the team), the entry, and its breaches. */
        public Command.Force force = Command.Force.SWAT;
        public boolean entered, tacticalNeeded;
        public int breaches, flashbangs, frags;
        public final List<String> calls = new ArrayList<>();
        /** People found inside and sent out to the cordon (verbal commands, handed off to the officers outside). */
        public final java.util.Set<Long> ordered = new java.util.HashSet<>();
        double stackedAt, breachAt = -1;
        final Map<Long,rpg.ai.Duty> work=new LinkedHashMap<>();
        final List<rpg.objects.Door> barriers=new ArrayList<>();
        double nextAccessCheck;
        boolean reviewed;
        Sweep(String place) { this.place = place; }
        public int remaining() { int n = 0; for (String s : state) if (!s.equals("INVESTIGATED") && !s.equals("UNAVAILABLE")) n++; return n; }
    }
    public final Map<Long, Sweep> sweeps = new LinkedHashMap<>();
    /** Everyone each incident's searches have ordered out of a building (kept when one force's search hands over to the next). */
    final Map<Long, java.util.Set<Long>> orderedOut = new java.util.HashMap<>();
    /**
     * The tactical team clears the building the suspect was last seen in: the commander acknowledges, the team stacks at
     * the entrance, then each member takes the next unchecked room, goes in and looks it over. A room is investigated by
     * someone actually standing in it and looking; one nobody can reach becomes unavailable. Contact (recognised by sight
     * as anywhere else) turns it back into a pursuit; when every room is checked the commander calls it clear and the team
     * joins the search.
     */
    void sweep(Incident in, DevCity.Place b, List<Long> team) {
        if (team.isEmpty()) return;
        Sweep sw = sweeps.get(in.id);
        Command.Force force = Command.of(g, team);
        if (sw != null && sw.place.equals(b.id) && sw.force != force) {
            boolean senior = force.ordinal() > sw.force.ordinal();
            // a senior force takes over the building (or a junior one is left with it): the new team's doctrine from here
            if (force.ordinal() > sw.force.ordinal() && g.actor(team.get(0)) instanceof Npc c) say(sw, c, force == Command.Force.MILITARY ? "We have the building. Hold the perimeter." : "Tactical's got it from here. Hold the perimeter.");
            sw.force = force; sw.commander = Command.lead(g, team, b.cx(), b.cz()).id;
            for (var e : sw.work.values()) if ("ASSIGNED".equals(e.room)) sw.state.set(e.stack, "UNKNOWN");
            sw.work.clear();
            if (!sw.entered) { sw.stacked = false; sw.started = g.time; }
            if (sw.done && senior) {
                // a junior force's finished search, the suspect still believed inside: the senior force clears it again
                sw.done = false; sw.entered = false; sw.stacked = false; sw.started = g.time; sw.breachAt = -1;
                for (int i = 0; i < sw.state.size(); i++) sw.state.set(i, "UNKNOWN");
            }
            if (sw.tacticalNeeded && force.breaches) {
                // the building patrol could not get into: the breaching force starts it over
                sw.tacticalNeeded = false; sw.done = false; sw.entered = false; sw.stacked = false; sw.started = g.time; sw.breachAt = -1;
                for (int i = 0; i < sw.state.size(); i++) if ("UNAVAILABLE".equals(sw.state.get(i))) sw.state.set(i, "UNKNOWN");
            }
        }
        if (sw == null || !sw.place.equals(b.id)) {
            sw = new Sweep(b.id);
            for (int x = b.x0 + 2; x < b.x1; x += 5) for (int z = b.z0 + 2; z < b.z1; z += 5) {
                if (g.vox.solid(x,DevCity.FLOOR,z) || g.vox.solid(x,DevCity.FLOOR+1,z)) continue;
                float[] point=inspectionPoint(b,x,z);
                sw.rooms.add(point==null ? new float[]{x+0.5f,z+0.5f} : point);
                sw.state.add(point==null ? "UNAVAILABLE" : "UNKNOWN");
            }
            float[] door = entrance(b);
            // Preserve the accessibility flag when ordering objectives by distance.
            var states = new java.util.IdentityHashMap<float[], String>();
            for (int i = 0; i < sw.rooms.size(); i++) states.put(sw.rooms.get(i), sw.state.get(i));
            sw.rooms.sort(java.util.Comparator.comparingDouble(p -> Math.hypot(p[0] - door[0], p[1] - door[1])));
            sw.state.clear();
            for (float[] room : sw.rooms) sw.state.add(states.get(room));
            sw.started=g.time;
            sw.force = force;
            sw.commander = Command.lead(g, team, b.cx(), b.cz()).id;
            // whoever an earlier team of this incident already sent out of the building stays sent out (a new team's
            // search does not go back for them, nor forget it did)
            var before = orderedOut.get(in.id);
            if (before != null) sw.ordered.addAll(before);
            sweeps.put(in.id, sw);
            if (g.actor(sw.commander) instanceof Npc c) say(sw, c, switch (force) {
                case PATROL -> "We'll check the " + b.name + ". Cover the door.";
                case SWAT -> "Tactical on scene. Stack up on the " + b.name + " entrance.";
                case MILITARY -> "Fire team, stack on the " + b.name + " entrance.";
            });
            log("building sweep of the " + b.name + " for incident " + in.id + ": " + sw.rooms.size() + " room objective(s)");
            g.state.commit("SweepStarted", sw.commander, 0, DevCity.CITY, in.id, b.name + ", " + sw.rooms.size() + " rooms");
        }
        if (!team.contains(sw.commander)) sw.commander=Command.lead(g, team, b.cx(), b.cz()).id;
        if (sw.done) { for (long u : team) if (g.actor(u) instanceof Npc n && n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CLEAR) n.duty = null; return; }
        float[] door = entrance(b);
        // stack: everyone at the door before anyone goes in
        if (!sw.stacked) {
            boolean all = true;
            for (int i = 0; i < team.size(); i++) {
                Npc n = (Npc) g.actor(team.get(i));
                if (n.duty == null || n.duty.kind != rpg.ai.Duty.Kind.CLEAR || n.duty.incident!=in.id || !"STACK".equals(n.duty.room) || n.duty.stack != i) {
                    float[] at = stackSpot(b, i);
                    n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CLEAR, in.id, at[0], at[1], at[2], true, g.time + 60, "stacking at the " + b.name + " entrance");
                    n.duty.stack = i; n.duty.room = "STACK"; n.hunt = null; n.nextThink = 0;
                }
                if (!n.duty.arrived()) all = false;
            }
            if (all || g.time - sw.started > 40) {
                sw.stacked = true; sw.stackedAt = g.time;
                // patrol and SWAT announce themselves (knock and announce); soldiers do not
                if (force.callOut != null && g.actor(sw.commander) instanceof Npc c) {
                    boolean warrant = warrantFor(city.me,in.id)!=null;
                    String agency = (c.homeJurisdiction == null || c.homeJurisdiction.isBlank()
                            ? department(in.district) : c.homeJurisdiction) + " Police";
                    String order = warrant ? pickLine(c, "We have an arrest warrant! Open the door!",
                            "Open up! We're here to serve an arrest warrant!", "Arrest warrant! Come to the door with empty hands!")
                            : force == Command.Force.SWAT ? pickLine(c, force.callOut, "SWAT! Come out with your hands up!",
                                    "Tactical team! Can you hear me? Come to the door!") :
                                    pickLine(c, "Can anyone hear me? Come to the door!", "Anyone inside? Let me see your hands!",
                                            "Please step outside with your hands in plain sight.");
                    say(sw,c,"This is " + agency + "! " + order);
                }
            }
            return;
        }
        if (!sw.entered) {
            if (g.time - sw.stackedAt < force.announce) return;
            Npc lead = g.actor(sw.commander) instanceof Npc c ? c : null;
            rpg.objects.Door entry = entranceDoor(b, door);
            if (entry != null && entry.locked) {
                if (!force.breaches) {
                    // patrol does not force a door: they hold it and ask for tactical
                    if (lead != null) say(sw, lead, force.lockedCall);
                    for (int i = 0; i < sw.state.size(); i++) if (!"INVESTIGATED".equals(sw.state.get(i))) sw.state.set(i, "UNAVAILABLE");
                    sw.done = true; sw.tacticalNeeded = true; in.tacticalRequested = true;
                    for (long u : team) if (g.actor(u) instanceof Npc n && n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CLEAR) n.duty = null;
                    log("patrol found the " + b.name + " locked; tactical requested for incident " + in.id);
                    g.state.commit("TacticalRequested", sw.commander, 0, DevCity.CITY, in.id, b.name);
                    return;
                }
                if (sw.breachAt < 0) {
                    sw.breachAt = g.time + (force == Command.Force.MILITARY ? 2.5 : 1.0);
                    if (lead != null) say(sw, lead, force == Command.Force.SWAT && shotgun(team) ? "Shotgun breach!" : force.lockedCall);
                    return;
                }
                if (g.time < sw.breachAt) return;
                breach(sw, entry, lead, in);
            }
            // the breaching forces put a device in ahead of the first man: SWAT a flashbang, soldiers a fragmentation
            // grenade where nobody but the suspect could be caught by it (a flashbang where someone else might)
            if (force.breaches) distract(sw, b, door, lead, in);
            sw.entered = true;
            if (lead != null) say(sw, lead, force == Command.Force.MILITARY ? "Go!" : "Go, go, go!");
        }
        // anyone found inside who is not the suspect: commands, hands up, sent out to the officers holding the door
        for (long u : team) {
            if (!(g.actor(u) instanceof Npc m) || m.duty == null || m.duty.kind != rpg.ai.Duty.Kind.CLEAR || !b.inside(m.x, m.z)) continue;
            for (Npc o : g.npcs) {
                if (!o.alive || o == m || o.watch() || o.soldier || sw.ordered.contains(o.id) || !b.inside(o.x, o.z) || o.distTo(m) > 7 || g.law.inCustody(o)) continue;
                if (in.links.containsKey(o.id) || !g.ai.canSee(m, o)) continue;
                sw.ordered.add(o.id); orderedOut.computeIfAbsent(in.id, k -> new java.util.HashSet<>()).add(o.id);
                say(sw, m, switch (sw.force) {
                    case MILITARY -> pickLine(m,"Keep your hands up! Move to the exit!", "Move to the door! Hands visible!", "One at a time! Out the door!");
                    case SWAT -> pickLine(m,"SWAT! Hands up! Walk to the door!", "Keep your hands open! Follow my voice outside!", "Walk out slowly! Officers are waiting outside!", "Is anyone hurt? Tell the officers outside!");
                    case PATROL -> pickLine(m,"Police! Hands where I can see them. Step outside, please.", "Are you hurt? Walk outside if you can.", "Step outside slowly. Keep your hands visible.");
                });
                float dx = door[0] - b.cx(), dz = door[1] - b.cz(), dl = Math.max(0.1f, (float) Math.hypot(dx, dz));
                float ox = door[0] + dx / dl * 6, oz = door[1] + dz / dl * 6;
                g.ai.calm(o); o.hunt = null;
                o.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, in.id, ox, oz, Float.NaN, false, g.time + 60, "ordered out of the " + b.name + " by the police");
                o.nextThink = 0;
                g.state.commit("OrderedOut", m.id, o.id, DevCity.CITY, in.id, b.name);
            }
        }
        // A removed or interrupted owner cannot leave a room assigned forever.
        for (var it=sw.work.entrySet().iterator();it.hasNext();) {
            var entry=it.next();
            var d=entry.getValue();
            // (two to a room) a partner still in it keeps the room; a room once inspected stays inspected
            boolean partnerOn = false;
            for (var other : sw.work.entrySet()) if (other.getKey().longValue() != entry.getKey().longValue() && other.getValue().stack == d.stack && "ASSIGNED".equals(other.getValue().room)
                    && team.contains(other.getKey()) && g.actor(other.getKey()) instanceof Npc o && o.duty == other.getValue() && g.time <= other.getValue().until) partnerOn = true;
            boolean held = "INVESTIGATED".equals(sw.state.get(d.stack)) || partnerOn;
            if ("INVESTIGATED".equals(d.room)) sw.state.set(d.stack,"INVESTIGATED");
            else if (g.time>d.until) {
                if (!held) sw.state.set(d.stack,"UNAVAILABLE");
                if (!held && g.scripted && g.actor(entry.getKey()) instanceof Npc owner)
                    System.out.printf("    [sweep] %s point %d timed out, distance %.1f, %s / %s%n",
                            b.name,d.stack,Math.hypot(owner.x-d.x,owner.z-d.z),owner.goal,owner.lastOutcome);
            }
            else if (team.contains(entry.getKey()) && g.actor(entry.getKey()) instanceof Npc owner && owner.duty==d) continue;
            else if (!held) sw.state.set(d.stack,"UNKNOWN");
            it.remove();
        }
        // On restored access, let the closest unit through first. Sending the whole
        // team back through one opening can block the last unit in the doorway.
        int pending = sw.state.indexOf("UNKNOWN");
        if (sw.reviewed && sw.work.isEmpty() && pending>=0) {
            float[] destination = sw.rooms.get(pending);
            team = new ArrayList<>(team);
            team.sort(java.util.Comparator.comparingDouble(id ->
                    Math.hypot(g.actor(id).x-destination[0],g.actor(id).z-destination[1])));
        }
        // rear security: the last of a large enough team holds the entrance, facing out
        long rear = force.rearSecurity && team.size() >= 4 ? team.get(team.size() - 1) : 0;
        if (rear != 0 && g.actor(rear) instanceof Npc r && !sw.work.containsKey(rear)) {
            float out = (float) Math.atan2(-(door[0] - b.cx()), -(door[1] - b.cz()));
            if (r.duty == null || r.duty.kind != rpg.ai.Duty.Kind.CLEAR || !"SECURITY".equals(r.duty.room)) {
                r.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CLEAR, in.id, door[0], door[1], out, false, g.time + 600, "rear security at the " + b.name + " entrance");
                r.duty.room = "SECURITY"; r.hunt = null; r.nextThink = 0;
            }
        }
        int partner = -1;   // the room the last member took, for their partner (two to a room)
        for (long u : team) {
            Npc n = (Npc) g.actor(u);
            if (u == rear) continue;
            if (sw.work.containsKey(u)) continue;
            if (sw.reviewed && !sw.work.isEmpty()) {
                if (n.duty!=null && n.duty.incident==in.id) n.duty=null;
                continue;
            }
            int next = sw.state.indexOf("UNKNOWN");
            if (sw.reviewed && next>=0) {
                // A door changed since this route failed. Discard its old backoff and path.
                n.navPauseUntil=0;
                n.failStreak=0;
                n.legs=null;
                n.hasGoalPos=false;
                n.stuckGoalCount=0;
            }
            boolean second = force.pairs && partner >= 0 && !sw.reviewed;
            if (second) next = partner;
            if (next < 0) { if (n.duty!=null && n.duty.incident==in.id) n.duty=null; continue; }
            partner = second ? -1 : next;
            sw.state.set(next, "ASSIGNED");
            float[] r = sw.rooms.get(next);
            // the second of a pair takes the other side of the room (the far corner); soldiers go in at a run
            float face = (float) Math.atan2(-(r[0] - door[0]), -(r[1] - door[1]));
            float[] at = second ? sideOf(b, r, face) : r;
            n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CLEAR, in.id, at[0], at[1], face + (second ? 0.9f : 0), force == Command.Force.MILITARY, g.time + (sw.reviewed ? 45 : 25) + Math.min(45,Math.hypot(n.x-r[0],n.z-r[1])/2), "clearing a room of the " + b.name);
            n.duty.call = force.clearCall;
            sw.work.put(u,n.duty);
            n.duty.y=DevCity.FLOOR;
            n.duty.stack = next; n.hunt = null; n.nextThink = 0;
        }
        if (sw.remaining() == 0) {
            sw.done = true;
            if (sw.state.contains("UNAVAILABLE") && !sw.reviewed && !sw.tacticalNeeded) {
                for (var barrier:g.objects.doors()) if (!barrier.removed && (barrier.locked || barrier.relock) && b.inside(barrier.x,barrier.z))
                    sw.barriers.add(barrier);
                sw.nextAccessCheck = g.time + 1;
            }
            // soldiers consolidate: one posts security on the entrance once the building is clear
            if (force == Command.Force.MILITARY && !team.isEmpty() && g.actor(team.get(0)) instanceof Npc post) {
                post.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CLEAR, in.id, door[0], door[1], (float) Math.atan2(-(door[0] - b.cx()), -(door[1] - b.cz())), false, g.time + 30, "posting security on the " + b.name);
                post.duty.room = "SECURITY"; post.nextThink = 0;
            }
            if (!sw.tacticalNeeded && g.actor(sw.commander) instanceof Npc c) say(sw, c, sw.state.contains("UNAVAILABLE") || sw.rooms.isEmpty()
                    ? "We couldn't check every room. Keep looking." : force == Command.Force.MILITARY ? "Building secure." : "Building's clear. Team, join the search.");
            log("building sweep of the " + b.name + " complete for incident " + in.id);
            int checked=java.util.Collections.frequency(sw.state,"INVESTIGATED");
            g.state.commit("SweepComplete", sw.commander, 0, DevCity.CITY, in.id,
                    b.name+", inspected "+checked+", unavailable "+(sw.rooms.size()-checked));
        }
    }
    /** A sweep's word on the radio, kept for the after-action record. */
    void say(Sweep sw, Npc n, String line) { radio(n, line); sw.calls.add(line); }
    /** The building's entrance door object (the one the stack goes through), or null for an open doorway. */
    rpg.objects.Door entranceDoor(DevCity.Place b, float[] at) {
        rpg.objects.Door best = null; double bd = 2.5;
        for (var d : g.objects.doors()) { if (d.removed || d.cellDoor || d.fenceGate) continue; double dd = Math.hypot(d.x - at[0], d.z - at[1]); if (dd < bd) { bd = dd; best = d; } }
        return best;
    }
    /** Whether the team carries a shotgun for a hinge breach. */
    boolean shotgun(List<Long> team) {
        for (long u : team) if (g.actor(u) instanceof Npc n) {
            if (n.main() != null && n.main().id.contains("shotgun")) return true;
            for (var st : n.inv.stacks()) if (st.def.id.contains("shotgun") && dark.item.CityItems.firearm(st.def)) return true;
        }
        return false;
    }
    /**
     * A door forced by the force's method: SWAT with the ram (or a shotgun on the hinges, when they carry one), soldiers
     * with a charge. It is open and unlocked afterwards (a breached door does not lock again), and the noise carries.
     */
    void breach(Sweep sw, rpg.objects.Door d, Npc by, Incident in) {
        if (d == null || d.removed || !d.locked && !d.relock) return;
        d.relock = false;
        d.setLocked(g, false);
        d.setOpen(g, true, by, g.state.newRequestId());
        sw.breaches++;
        if (g.sfx != null) g.sfx.play(sw.force == Command.Force.MILITARY ? "explosion" : "heavyhit", d.x, d.floor + 1, d.z, 1f);
        log((sw.force == Command.Force.MILITARY ? "explosive breach of " : "breach of ") + d.name + " for incident " + in.id);
        g.state.commit("Breach", by == null ? 0 : by.id, 0, DevCity.CITY, in.id, d.name + " (" + sw.force + ")");
    }
    /**
     * The device thrown in on entry. Where it lands: the deepest room objective the door can see into, at least a blast's
     * reach from the stack. A grenade only if no one there is anyone but the suspect, and only for soldiers.
     */
    void distract(Sweep sw, DevCity.Place b, float[] door, Npc lead, Incident in) {
        if (lead == null) return;
        float[] at = null; float best = -1;
        for (float[] r : sw.rooms) {
            float d = (float) Math.hypot(r[0] - door[0], r[1] - door[1]);
            if (d > best && d <= 12 && g.vox.clear(door[0], DevCity.FLOOR + 1.2f, door[1], r[0], DevCity.FLOOR + 1.2f, r[1])) { best = d; at = r; }
        }
        if (at == null) {
            // nothing in sight from the door (shelving, a turn): it is rolled in a few metres past the threshold
            float dx = b.cx() - door[0], dz = b.cz() - door[1], dl = Math.max(0.1f, (float) Math.hypot(dx, dz));
            float ix = door[0] + dx / dl * 3, iz = door[1] + dz / dl * 3;
            if (!b.inside(ix, iz)) return;
            at = new float[]{ix, iz}; best = 3;
        }
        boolean frag = sw.force == Command.Force.MILITARY && best >= dark.combat.Explosives.RADIUS + 1;
        if (frag) for (rpg.actor.Actor v : g.actors()) {
            if (!v.alive || v == g.player || v instanceof Npc n && (n.watch() || n.soldier)) continue;
            if (Math.hypot(v.x - at[0], v.z - at[1]) < dark.combat.Explosives.RADIUS + 1) { frag = false; break; }
        }
        say(sw, lead, frag ? "Frag out!" : "Flashbang out!");
        if (frag) { city.explosives.detonate(lead.id, dark.item.CityItems.GRENADE, at[0], DevCity.FLOOR + 0.2f, at[1]); sw.frags++; }
        else { flashbang(lead, at[0], DevCity.FLOOR + 1.0f, at[1]); sw.flashbangs++; }
        g.state.commit("EntryDevice", lead.id, 0, DevCity.CITY, in.id, (frag ? "grenade" : "flashbang") + " into the " + b.name);
    }
    /** A stun grenade: a flash and a bang, no fragments. Whoever it goes off in sight of is dazed and half-blind for a while. */
    public void flashbang(Npc by, float x, float y, float z) {
        if (g.fx != null) g.fx.explosion(x, y - 0.8f, z, 0.6f, 0x77736C, (float) Math.hypot(g.player.x - x, g.player.z - z));
        if (g.sfx != null) g.sfx.play("explosion", x, y, z, 0.8f, 1.35f, 90);
        g.noise(by, x, y, z, 80, 1f);
        for (rpg.actor.Actor v : g.actors()) {
            if (!v.alive || v instanceof Npc n && (n.watch() || n.soldier)) continue;
            float d = (float) Math.hypot(v.x - x, v.z - z);
            if (d > 8 || !g.vox.clear(x, y, z, v.x, v.eyeY(), v.z)) continue;
            float k = 1 - d / 8;
            v.cs.staggered = Math.max(v.cs.staggered, 1.2f + 3.0f * k);
            if (v == g.player) city.notices.critical("Flashbang");
        }
    }
    /** A point on the other side of a room from its inspection point, still in the building and standable, else the point. */
    float[] sideOf(DevCity.Place b, float[] r, float face) {
        for (float off : new float[]{2.2f, -2.2f, 1.4f, -1.4f}) {
            float px = r[0] + (float) Math.cos(face) * off, pz = r[1] - (float) Math.sin(face) * off;
            if (b.inside(px, pz) && g.vox.navigation.validPoint(px, DevCity.FLOOR, pz, door -> false) && g.vox.clear(px, DevCity.FLOOR + 1.5f, pz, r[0], DevCity.FLOOR + 1.5f, r[1])) return new float[]{px, pz};
        }
        return r;
    }
    /** Keep the observation in the same space if furniture occupies the sampled tile. */
    private float[] inspectionPoint(DevCity.Place building,int x,int z) {
        float y=DevCity.FLOOR;
        for (int radius=0;radius<=1;radius++) {
            for (int dx=-radius;dx<=radius;dx++) for (int dz=-radius;dz<=radius;dz++) {
                if (Math.max(Math.abs(dx),Math.abs(dz))!=radius) continue;
                float px=x+0.5f+dx,pz=z+0.5f+dz;
                if (building.inside(px,pz) && g.vox.navigation.validPoint(px,y,pz,door->false)
                        && g.vox.clear(px,y+1.5f,pz,x+0.5f,y+1.5f,z+0.5f)) return new float[]{px,pz};
            }
        }
        return null;
    }

    /** A building's way in: its first door's outside cell, or its middle front. */
    /** Along the outside of the wall, either side of the door. It used to be along the inside of the bricks. {x, z, facing} */
    float[] stackSpot(DevCity.Place b, int i) {
        float x = 0, z = 0; int wide = 1;
        for (var d : b.doors) if (d.cells().length > 0) { wide = d.cells().length; for (int[] c : d.cells()) { x += c[0] + .5f; z += c[1] + .5f; } x /= wide; z /= wide; break; }
        if (x == 0 && z == 0) { float[] e = entrance(b); x = e[0]; z = e[1]; }
        float ox = 0, oz = 0;
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            if (!b.inside(x + o[0] * 1.6f, z + o[1] * 1.6f) && g.vox.navigation.validPoint(x + o[0] * 1.6f, DevCity.FLOOR, z + o[1] * 1.6f, d -> !d.locked)) { ox = o[0]; oz = o[1]; break; }
        float along = (i % 2 == 0 ? -1 : 1) * (wide * .5f + .55f + i / 2 * .9f), px = x + ox * 1.1f - oz * along, pz = z + oz * 1.1f + ox * along;
        if (!g.vox.navigation.validPoint(px, DevCity.FLOOR, pz, d -> !d.locked)) { float[] near = openGround(px, pz, 3); if (near != null && !b.inside(near[0], near[1])) { px = near[0]; pz = near[1]; } }
        return new float[]{px, pz, (float) Math.atan2(ox, oz)};
    }
    public float[] entrance(DevCity.Place b) {
        for (var d : b.doors) if (d.cells().length > 0) return new float[]{d.cells()[0][0] + 0.5f, d.cells()[0][1] + 0.5f};
        return new float[]{b.cx(), b.z1 + 1.5f};
    }

    /**
     * An urgent call: an alarm or an emergency report. The nearest free patrol officer acknowledges over the
     * radio, drops what they are doing and runs there by navigation; with nobody free the call waits and the shortfall is
     * recorded. Only the place of the call is known - not who, and not where the culprit is now.
     */
    public void respond(long incidentId, float x, float z, String what) {
        respond(incidentId,x,z,what,null);
    }
    Npc respondLocal(long incidentId,float x,float z,String jurisdiction) {
        return respond(incidentId,x,z,"an officer requesting assistance",jurisdiction);
    }
    private Npc respond(long incidentId,float x,float z,String what,String jurisdiction) {
        Incident in = incidents.get(incidentId);
        if (in == null) return null;
        List<Npc> free = new ArrayList<>();
        for (String k : rosters.getOrDefault("patrol", List.of())) {
            Long id = Residents.IDS.get(k);
            if (id == null || !(g.actor(id) instanceof Npc n) || !n.alive || g.law.inCustody(n) || assigned.containsKey(id) || n.fightTarget != 0) continue;
            if (jurisdiction!=null && !jurisdiction.equals(n.homeJurisdiction)) continue;
            if (n.ragdoll!=0 || n.hunt!=null || n.asleep() || n.goal==rpg.ai.Brain.Goal.AID) continue;
            if (n.duty!=null && n.duty.kind==rpg.ai.Duty.Kind.RESPOND && n.duty.incident==incidentId) return n;
            if (n.duty!=null || busy(n.id) || collar(n,incidentId)) continue;
            free.add(n);
        }
        if (free.isEmpty()) { log("urgent call (" + what + ") for incident " + incidentId + " deferred: no unit free"); return null; }
        free.sort((a, b) -> Float.compare((float) Math.hypot(a.x - x, a.z - z), (float) Math.hypot(b.x - x, b.z - z)));
        int send = Math.min(free.size(), jurisdiction==null && in.severity >= 3 ? 2 : 1);
        // already on this call: new units take the next slot round the scene, not the same spot
        int onIt = 0;
        for (Npc o : g.npcs) if (o.duty != null && o.duty.incident == incidentId && (o.duty.kind == rpg.ai.Duty.Kind.RESPOND || o.duty.kind == rpg.ai.Duty.Kind.SCENE)) onIt++;
        for (int i = 0; i < send; i++) {
            Npc n = free.get(i);
            if (!n.loaded) g.ai.reload(n);
            float[] slot = arrival(x, z, onIt + i);
            n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.RESPOND, incidentId, slot[0], slot[1], Float.NaN, true, g.time + 180, "responding to " + what);
            n.nextThink = 0;
            in.informed.add(n.id);
            radio(n, pickLine(n, "Copy, responding to " + what + ".", "On my way to " + what + ".", "Dispatch, I've got it. En route."));
            g.state.commit("UnitResponding", n.id, 0, DevCity.CITY, incidentId, what);
            log(n.name + " responding to " + what + " (incident " + incidentId + ")");
        }
        return free.getFirst();
    }
    /** Where the k-th unit pulls up: first on the spot, the rest spread round it. */
    float[] arrival(float x, float z, int k) {
        if (k == 0) return new float[]{x, z};
        double a = k * 2.39996;   // golden angle: no two land together
        float r = 3.5f + 0.8f * (k / 6);
        float[] at = openGround(x + (float) Math.sin(a) * r, z + (float) Math.cos(a) * r, 2);
        return at != null ? at : new float[]{x, z};
    }
    private String pickLine(Npc n, String... lines) { return lines[(int) Math.floorMod(n.id * 31 + (long) (g.time / 7), lines.length)]; }
    /** Keeps available units on the current response and fills vacancies from nearby roster members. */
    // ------------------------------------------------------------------ the county Sheriff's Office
    /** Who has command of each five-plus star incident (incident -> the Sheriff, or the Undersheriff acting). */
    public final Map<Long, Long> command = new LinkedHashMap<>();
    /** The office's posts (data "enforcement.sheriff"): the roster, its Sheriff and Undersheriff, and the most it commits. */
    public String sheriffRoster() { return String.valueOf(Data.obj(Data.obj("enforcement"), "sheriff").getOrDefault("roster", "reserve")); }
    private String sheriffPost(String post) { Object k = Data.obj(Data.obj("enforcement"), "sheriff").get(post); return k == null ? null : String.valueOf(k); }
    /**
     * The office's pursuit commitment at five or six stars: with N living, free posts, N less those kept for essential
     * county services (two when the office has five posts, otherwise one), never more than the county cap. The Sheriff
     * joins in person when able and not the suspect; the Undersheriff deploys as acting commander only when the Sheriff
     * cannot; otherwise the Undersheriff stays to run the county. Nobody is conjured: absence is simply absence.
     */
    public List<Long> sheriffUnits(Incident top) {
        List<String> posts = rosters.getOrDefault(sheriffRoster(), List.of());
        List<Long> able = units(sheriffRoster(), top);
        able.removeIf(id -> !(g.actor(id) instanceof Npc n) || city.recovery.isDowned(n) || n.ragdoll != 0 || top.links.containsKey(id) && !top.links.get(id).cleared);
        int retained = posts.size() >= 5 ? 2 : 1;
        int cap = (int) Math.min(Data.lng(Data.obj(Data.obj("enforcement"), "sheriff"), "cap", 3), Math.max(0, able.size() - retained));
        Long sheriff = sheriffPost("sheriff") == null ? null : Residents.IDS.get(sheriffPost("sheriff"));
        Long under = sheriffPost("undersheriff") == null ? null : Residents.IDS.get(sheriffPost("undersheriff"));
        boolean sheriffAble = sheriff != null && able.contains(sheriff);
        List<Long> out = new ArrayList<>();
        if (cap <= 0) { command.remove(top.id); return out; }
        Long commander = sheriffAble ? sheriff : under != null && able.contains(under) ? under : null;
        if (commander != null) out.add(commander);
        for (long id : able) if (out.size() < cap && !out.contains(id) && !java.util.Objects.equals(id, under)) out.add(id);
        Long was = command.put(top.id, commander == null ? 0L : commander);
        if (commander != null && !commander.equals(was) && g.actor(commander) instanceof Npc c) {
            radio(c, commander.equals(sheriff) ? "This is the Sheriff. County has command of this incident." : "Undersheriff here, acting for the Sheriff. County has command.");
            g.state.commit("SheriffCommand", commander, 0, DevCity.CITY, top.id, commander.equals(sheriff) ? "Sheriff" : "acting Undersheriff");
        }
        return out;
    }

    List<Long> units(String roster, Incident top) {
        List<Long> l = new ArrayList<>();
        for (String k : rosters.getOrDefault(roster, List.of())) {
            Long id = Residents.IDS.get(k);
            if (id == null || !(g.actor(id) instanceof Npc n) || !n.alive || g.law.inCustody(n) || city.narcotics.holds(id)) continue;
            if (n.ragdoll!=0 || city.recovery.isDowned(n) || n.goal==rpg.ai.Brain.Goal.AID
                    || n.duty!=null && (n.duty.kind==rpg.ai.Duty.Kind.STANDOFF
                    || n.duty.kind==rpg.ai.Duty.Kind.FOLLOW_UP)) continue;
            l.add(id);
        }
        List<Long> retained = assigned.entrySet().stream()
                .filter(e -> e.getValue() == top.id).map(Map.Entry::getKey).toList();
        l.sort(java.util.Comparator
                .comparingInt((Long id) -> {
                    int order = retained.indexOf(id);
                    return order < 0 ? Integer.MAX_VALUE : order;
                })
                .thenComparingDouble(id -> Math.hypot(g.actor(id).x - top.lastX, g.actor(id).z - top.lastZ))
                .thenComparingLong(Long::longValue));
        return l;
    }
    /** How many units of a roster are on this response now. */
    public int deployed(String roster) { int n = 0; for (String k : rosters.getOrDefault(roster, List.of())) { Long id = Residents.IDS.get(k); if (id != null && assigned.containsKey(id)) n++; } return n; }

    // ------------------------------------------------------------------ what the player may know (HUD, phone)
    /**
     * The highest applicable known response (never summed): {tier, phase ordinal}. Ties go to direct engagement, then
     * lost-contact search, then a developed description, then an unknown-suspect investigation. A discovered incident
     * near the player with no known suspect shows as an outlined local alert; a dormant case leaves a red residual marker.
     */
    public int[] hud() { Shown s = shown(); return new int[]{s.tier(), s.phase().ordinal()}; }
    /** The one case the stars are about. Icons, colour and identifiers all read this, so they can't argue with each other. */
    record Shown(Incident incident, int tier, Phase phase) {}
    Shown shown() {
        if (city.law.state == CityLaw.State.INCARCERATED) return new Shown(null, 0, Phase.NONE);
        Incident top = null; int best = 0; Phase phase = Phase.NONE;
        for (Incident in : incidents.values()) {
            Link l = in.links.get(city.me);
            if (away(in)) continue;
            Phase ph; int tier;
            if (l != null && !l.cleared && in.pursuit == Pursuit.DORMANT && in.retained > 0) {
                tier = in.retained; ph = Phase.RESIDUAL;   // heat: the tier they remember
            } else if (l != null && !l.cleared && in.stars > 0) {
                tier = in.stars;
                ph = in.pursuit == Pursuit.PURSUING || in.pursuit == Pursuit.CONTAINMENT ? Phase.FILLED : in.pursuit == Pursuit.SEARCHING && in.hadContact ? Phase.FLASHING : Phase.DEVELOPED;
            } else if (in.discovered && in.pursuit == Pursuit.INVESTIGATING && in.tier >= 2 && (l == null || l.cleared || l.stage.ordinal() < Stage.SUSPECTED.ordinal())
                    && sceneNear(in)) {
                tier = in.tier; ph = Phase.OUTLINED;   // an incident alert, apparent where the player is: not a claim they did it
            } else continue;
            if (tier > best || tier == best && rank(ph) > rank(phase)) { top = in; best = tier; phase = ph; }
        }
        return new Shown(top, best, phase);
    }
    /** Tie-break between cases at one tier: pursuit, flashing search, heat, dispatch, local alert. */
    static int rank(Phase p) { return switch (p) { case FILLED -> 5; case FLASHING -> 4; case RESIDUAL -> 3; case DEVELOPED -> 2; case OUTLINED -> 1; default -> 0; }; }
    /** A serious scene the player can see being worked: its scene or investigation perimeter active, the player close to it. */
    boolean sceneNear(Incident in) {
        for (Perimeter p : perimeters) if (p.incident == in.id && p.active() && (p.type.equals("SCENE") || p.type.equals("INVESTIGATION")) && Math.hypot(g.player.x - p.x, g.player.z - p.z) < p.r + 20) return true;
        return false;
    }
    /** Red heat (they've got something usable on the case shown) vs black and red (they've got fuck all). */
    public boolean heatDescribed() {
        Incident in = shown().incident();
        Link l = in == null ? null : in.links.get(city.me);
        return l != null && !l.cleared && (l.stage.ordinal() >= Stage.CONFIRMED.ordinal() || !l.desc.isEmpty()
                || identifiers().stream().anyMatch(r -> r.key().equals("cctv") && r.state().equals("ACQUIRED")));
    }
    /** The id of the case the stars show (0: none). */
    public long shownCase() { Incident in = shown().incident(); return in == null ? 0 : in.id; }
    public Phase phase() { return Phase.values()[hud()[1]]; }
    public String hudLabel() {
        int[] h = hud();
        Phase ph = Phase.values()[h[1]];
        if (ph == Phase.RESIDUAL) return "Heat - no active response";
        if (h[0] == 0) return null;
        String[] words = {"", "Patrol response", "Priority pursuit", "Major incident", "Tactical emergency", "County emergency", "National emergency"};
        return words[h[0]] + switch (ph) { case FILLED -> " - pursued"; case FLASHING -> " - contact lost, searching"; case DEVELOPED -> " - description known"; case OUTLINED -> " - local incident"; default -> ""; };
    }
    /** Outstanding fines the player owes (bounty): assessed fines only; a capture reward is never added to it. */
    /** Outstanding warrants against a resident (as communicated to them). */
    /** Whether the police know this person by name: a confirmed identity in any open case, or an enforceable warrant. */
    public boolean named(long who) {
        if (warrantsAgainst(who) > 0) return true;
        for (Incident in : incidents.values()) { Link l = in.links.get(who); if (l != null && !l.cleared && l.stage.ordinal() >= Stage.CONFIRMED.ordinal()) return true; }
        return false;
    }
    public int warrantsAgainst(long who) { int n = 0; for (Warrant w : warrants.values()) if (w.suspect == who && w.enforceable()) n++; return n; }
    public long bounty(long who) { long b = 0; for (Obligation o : obligations.values()) if (o.suspect == who) b += o.owed(); return b; }
    public List<Warrant> warrantsFor(long who) { List<Warrant> l = new ArrayList<>(); for (Warrant w : warrants.values()) if (w.suspect == who) l.add(w); return l; }
    public List<Obligation> obligationsFor(long who) { List<Obligation> l = new ArrayList<>(); for (Obligation o : obligations.values()) if (o.suspect == who) l.add(o); return l; }
    /**
     * The perimeters the player can reasonably know of: a scene or investigation area near them (tape, officers at work),
     * and the search, containment and residual areas of their own known cases - never hidden plans or officer positions.
     */
    /**
     * The area of an active pursuit, for the map (x, z, radius), or null when nobody is pursuing the player. It is centred
     * on where the police last had contact and widens with the tier: the zone the units converge on, not the player's
     * exact position (a pursuit at tier 1 or 2 has no perimeter of its own).
     */
    public float[] pursuitArea() {
        Incident top = null;
        for (Incident in : incidents.values()) {
            Link l = in.links.get(city.me);
            if (l == null || l.cleared || in.pursuit != Pursuit.PURSUING && in.pursuit != Pursuit.CONTAINMENT) continue;
            if (top == null || in.stars > top.stars) top = in;
        }
        return top == null ? null : new float[]{top.lastX, top.lastZ, 14 + top.stars * 6};
    }
    public List<Perimeter> knownPerimeters() {
        List<Perimeter> l = new ArrayList<>();
        for (Perimeter p : perimeters) {
            if (!p.active()) continue;
            Incident in = incidents.get(p.incident);
            if (in == null) continue;
            Link k = in.links.get(city.me);
            boolean mine = k != null && !k.cleared && k.stage.ordinal() >= Stage.SUSPECTED.ordinal();
            boolean apparent = (p.type.equals("SCENE") || p.type.equals("INVESTIGATION")) && Math.hypot(g.player.x - p.x, g.player.z - p.z) < p.r + 30;
            if (mine && !p.type.equals("SCENE") && !p.type.equals("INVESTIGATION") || apparent) l.add(p);
        }
        return l;
    }
    public List<String> knownSearchAreas() {
        List<String> l = new ArrayList<>();
        for (Perimeter p : knownPerimeters()) l.add(switch (p.type) { case "SEARCH" -> "Search area"; case "CONTAINMENT" -> "Containment"; case "RESIDUAL" -> "Residual Heat"; case "SCENE" -> "Crime scene"; default -> "Investigation area"; } + ": " + districtName(p.district) + " near " + Math.round(p.x) + ", " + Math.round(p.z));
        return l;
    }
    public String heatWord(int d) { double h = heat[d]; return h < 5 ? "calm" : h < 25 ? "low" : h < 60 ? "raised" : "high"; }

    String legal(long who) { return who == city.me ? city.legalName() : g.nameOf(who); }
    static String sourceWord(String s) {
        if (s.startsWith("officer:")) return "an officer's own observation";
        if (s.startsWith("witness:")) return "a witness report";
        if (s.startsWith("detective:")) return "a detective's findings";
        if (s.startsWith("anonymous:")) return "an anonymous report";
        if (s.startsWith("jail:")) return "the jail's records";
        if (s.startsWith("evidence:")) return "discovered evidence";
        if (s.startsWith("alibi:")) return "an alibi";
        if (s.startsWith("lab:")) return "a laboratory match";
        if (s.startsWith("scene:")) return "a body at the scene";
        if (s.startsWith("pattern:")) return "the same shooter, minutes apart";
        if (s.startsWith("records:")) return "phone records";
        if (s.startsWith("property:")) return "recovered stolen property";
        if (s.startsWith("bank:")) return "bank records";
        return s;
    }
    void log(String s) { history.add(g.state.clockText() + " " + s); }

    /** Undiscovered thefts found by a stock count: a staffed store's manager reports the loss anonymously (no suspect named). */
    public void stockCounts() {
        for (Incident in : incidents.values()) {
            if (in.discovered || !in.kind.equals("THEFT") || g.state.minutes - in.minutes < 30) continue;
            for (var s : city.stores.stores.values()) {
                var p = DevCity.placeOrNull(s.id);
                if (p == null || !p.inside(in.x, in.z) || !city.staffed(s)) continue;
                anonymous(in.id, "stock count at the " + s.name);
                break;
            }
        }
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> ins = new ArrayList<>();
        for (Incident in : incidents.values()) {
            List<Object> reps = new ArrayList<>();
            for (Report r : in.reports) reps.add(List.of(r.id, r.source, r.suspect, r.attribute == null ? "" : r.attribute, r.confidence, r.reliability, r.minutes));
            List<Object> links = new ArrayList<>();
            for (Link l : in.links.values()) links.add(List.of(l.suspect, new LinkedHashMap<>(l.sources), l.stage.name(), l.cleared, l.attire == null ? "" : l.attire, new LinkedHashMap<>(l.desc)));
            Map<String, Object> ex = new LinkedHashMap<>();
            ex.put("tier", in.tier); ex.put("peak", in.peak); ex.put("retained", in.retained); ex.put("heatUntil", in.heatUntil); ex.put("contact", in.hadContact); ex.put("victim", in.victim); ex.put("commodityFine",in.commodityFine);
            ex.put("informed", new ArrayList<>(in.informed)); ex.put("associates", new ArrayList<>(in.associates));
            List<Object> ts = new ArrayList<>(); for (Task t : in.tasks) ts.add(Float.isNaN(t.x) ? List.of(t.kind, (double) t.progress, t.officer) : List.of(t.kind, (double) t.progress, t.officer, (double) t.x, (double) t.z)); ex.put("tasks", ts);
            List<Object> fs = new ArrayList<>(); for (String[] f : in.footage) fs.add(List.of(f)); ex.put("footage", fs);
            Map<String, Object> ou = new LinkedHashMap<>(); in.outfit.forEach((k, v) -> ou.put(String.valueOf(k), new LinkedHashMap<>(v))); ex.put("outfit", ou);
            Map<String, Object> sn = new LinkedHashMap<>(); in.seen.forEach((k, v) -> sn.put(String.valueOf(k), new LinkedHashMap<>(v))); ex.put("seen", sn);
            ins.add(List.of(in.id, in.minutes, in.district, in.kind, in.severity, in.truth, in.x, in.z, in.discovered, reps, links, in.pursuit.name(), in.stars, in.lastX, in.lastZ, in.newsDone, ex));
        }
        m.put("incidents", ins);
        List<Object> ws = new ArrayList<>();
        for (Warrant w : warrants.values()) ws.add(List.of(w.id, w.suspect, w.severity, w.jurisdiction, w.issued, new ArrayList<>(w.incidents), new ArrayList<>(w.obligations), w.status, w.captureReward));
        m.put("warrants", ws);
        List<Object> os = new ArrayList<>();
        for (Obligation o : obligations.values()) os.add(List.of(o.id, o.incident, o.suspect, o.kind, o.amount, o.paid, o.status, o.previouslySentenced, o.refused));
        m.put("obligations", os);
        Map<String, Object> bk = new LinkedHashMap<>(); bookedAt.forEach((k, v) -> bk.put(String.valueOf(k), v)); m.put("bookedAt", bk);
        List<Object> hs = new ArrayList<>(); for (double h : heat) hs.add(h); hs.add(heatAt);
        m.put("heat", hs);
        m.put("notoriety", List.of(notorietyInstitutional, notorietyPublic));
        m.put("events", new ArrayList<>(notorietyEvents));
        m.put("provenance", new ArrayList<>(provenance));
        m.put("payments", new ArrayList<>(payments));
        m.put("restrictions", new LinkedHashMap<>(restrictions));
        m.put("history", new ArrayList<>(history));
        m.put("news", new ArrayList<>(notices));
        List<Object> ps = new ArrayList<>();
        for (Perimeter p : perimeters) ps.add(List.of(p.id, p.incident, p.type, p.district, p.x, p.z, p.r, p.status, p.expires, p.revision, p.warnings, p.charged, Math.max(0, p.nextWarning - g.time)));
        m.put("perimeters", ps);
        Map<String, Object> posted = new LinkedHashMap<>(); posts.forEach((k, v) -> posted.put(String.valueOf(k), List.of(v[0], v[1], v[2])));
        m.put("posts", posted);
        m.put("seq", seq);
        m.put("closed", new ArrayList<>(closed));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        if (!m.containsKey("incidents")) return;
        sweeps.clear(); orderedOut.clear();
        bookedAt.clear(); ((Map<String, Object>) m.getOrDefault("bookedAt", Map.of())).forEach((k, v) -> bookedAt.put(Long.parseLong(k), ((Number) v).doubleValue()));
        incidents.clear(); warrants.clear(); obligations.clear(); perimeters.clear(); notorietyEvents.clear(); provenance.clear(); payments.clear(); restrictions.clear(); history.clear(); notices.clear(); assigned.clear();
        for (Object o : (List<Object>) m.get("incidents")) {
            List<Object> l = (List<Object>) o;
            Incident in = new Incident(n(l.get(0)), d(l.get(1)), (int) n(l.get(2)), (String) l.get(3), (int) n(l.get(4)), n(l.get(5)), (float) d(l.get(6)), (float) d(l.get(7)));
            in.discovered = (Boolean) l.get(8);
            for (Object ro : (List<Object>) l.get(9)) { List<Object> r = (List<Object>) ro; String attr = (String) r.get(3); in.reports.add(new Report(n(r.get(0)), in.id, (String) r.get(1), n(r.get(2)), attr.isEmpty() ? null : attr, (float) d(r.get(4)), (float) d(r.get(5)), d(r.get(6)))); }
            for (Object lo : (List<Object>) l.get(10)) {
                List<Object> k = (List<Object>) lo;
                Link link = new Link(n(k.get(0)));
                ((Map<String, Object>) k.get(1)).forEach((s, v) -> link.sources.put(s, (float) d(v)));
                link.stage = Stage.valueOf((String) k.get(2)); link.cleared = (Boolean) k.get(3);
                String at = (String) k.get(4); link.attire = at.isEmpty() ? null : at;
                if (k.size() > 5) ((Map<String, Object>) k.get(5)).forEach((c, v) -> link.desc.put(c, String.valueOf(v)));
                in.links.put(link.suspect, link);
            }
            in.pursuit = Pursuit.valueOf((String) l.get(11)); in.stars = (int) n(l.get(12)); in.lastX = (float) d(l.get(13)); in.lastZ = (float) d(l.get(14)); in.newsDone = (Boolean) l.get(15);
            if (l.size() > 16) {
                Map<String, Object> ex = (Map<String, Object>) l.get(16);
                in.tier = (int) Data.lng(ex, "tier", 1); in.peak = (int) Data.lng(ex, "peak", 0); in.retained = (int) Data.lng(ex, "retained", 0); in.heatUntil = Data.num(ex, "heatUntil", -1); in.hadContact = Data.bool(ex, "contact", false); in.victim = Data.lng(ex, "victim", 0); in.commodityFine=Data.lng(ex,"commodityFine",0);
                for (Object x : (List<Object>) ex.getOrDefault("informed", List.of())) in.informed.add(n(x));
                for (Object x : (List<Object>) ex.getOrDefault("associates", List.of())) in.associates.add(n(x));
                for (Object x : (List<Object>) ex.getOrDefault("tasks", List.of())) { List<Object> t = (List<Object>) x; Task tk = new Task((String) t.get(0)); tk.progress = (float) d(t.get(1)); tk.officer = n(t.get(2)); if (t.size() > 4) { tk.x = (float) d(t.get(3)); tk.z = (float) d(t.get(4)); } in.tasks.add(tk); }
                for (Object x : (List<Object>) ex.getOrDefault("footage", List.of())) { List<Object> f = (List<Object>) x; in.footage.add(f.stream().map(String::valueOf).toArray(String[]::new)); }
                ((Map<String, Object>) ex.getOrDefault("outfit", Map.of())).forEach((k, v) -> { Map<String, String> w = new LinkedHashMap<>(); ((Map<String, Object>) v).forEach((a, b) -> w.put(a, String.valueOf(b))); in.outfit.put(Long.parseLong(k), w); });
                ((Map<String, Object>) ex.getOrDefault("seen", Map.of())).forEach((k, v) -> { Map<String, String> w = new LinkedHashMap<>(); ((Map<String, Object>) v).forEach((a, b) -> w.put(a, String.valueOf(b))); in.seen.put(Long.parseLong(k), w); });
            } else in.tier = Math.max(1, city.law.offence(in.kind).tier());
            // transient contact is not saved: a reload re-evaluates from what officers know
            if (in.pursuit == Pursuit.PURSUING || in.pursuit == Pursuit.CONTAINMENT) { in.pursuit = Pursuit.SEARCHING; }
            in.searchUntil = g.time + budget(in);
            incidents.put(in.id, in);
        }
        for (Object o : (List<Object>) m.getOrDefault("warrants", List.of())) {
            List<Object> l = (List<Object>) o;
            Warrant w = new Warrant(n(l.get(0)), n(l.get(1)), (int) n(l.get(2)), (String) l.get(3), d(l.get(4)));
            for (Object x : (List<Object>) l.get(5)) w.incidents.add(n(x));
            for (Object x : (List<Object>) l.get(6)) w.obligations.add(n(x));
            w.status = (String) l.get(7); w.captureReward = n(l.get(8));
            warrants.put(w.id, w);
        }
        for (Object o : (List<Object>) m.getOrDefault("obligations", List.of())) {
            List<Object> l = (List<Object>) o;
            Obligation ob = new Obligation(n(l.get(0)), n(l.get(1)), n(l.get(2)), (String) l.get(3), n(l.get(4)));
            ob.paid = n(l.get(5)); ob.status = (String) l.get(6);
            ob.previouslySentenced = l.size() > 7 ? Boolean.TRUE.equals(l.get(7))
                    : incidents.containsKey(ob.incident) && incidents.get(ob.incident).minutes < bookedAt.getOrDefault(ob.suspect, -1.0);
            ob.refused = l.size() > 8 && Boolean.TRUE.equals(l.get(8));
            obligations.put(ob.id, ob);
        }
        List<Object> h = (List<Object>) m.getOrDefault("heat", List.of(0, 0, -1));
        // older saves kept two districts (DevCity's halves): those values carry into DevCity's two
        int n = h.size() - 1;
        for (int i = 0; i < heat.length; i++) heat[i] = i < n ? d(h.get(i)) : 0;
        heatAt = d(h.get(n));
        List<Object> no = (List<Object>) m.getOrDefault("notoriety", List.of(0, 0));
        notorietyInstitutional = d(no.get(0)); notorietyPublic = d(no.get(1));
        for (Object o : (List<Object>) m.getOrDefault("events", List.of())) notorietyEvents.add(String.valueOf(o));
        for (Object o : (List<Object>) m.getOrDefault("provenance", List.of())) provenance.add(String.valueOf(o));
        for (Object o : (List<Object>) m.getOrDefault("payments", List.of())) payments.add(n(o));
        ((Map<String, Object>) m.getOrDefault("restrictions", Map.of())).forEach((k, v) -> restrictions.put(k, d(v)));
        for (Object o : (List<Object>) m.getOrDefault("history", List.of())) history.add(String.valueOf(o));
        for (Object o : (List<Object>) m.getOrDefault("news", List.of())) notices.add(String.valueOf(o));
        perimeters.clear(); awareness.clear();
        for (Object o : (List<Object>) m.getOrDefault("perimeters", List.of())) {
            List<Object> l = (List<Object>) o;
            Perimeter p = new Perimeter(n(l.get(0)), n(l.get(1)), (String) l.get(2), (int) n(l.get(3)), (float) d(l.get(4)), (float) d(l.get(5)), (float) d(l.get(6)), d(l.get(8)));
            p.status = (String) l.get(7); p.revision = (int) n(l.get(9));
            if (l.size() >= 13) {
                p.warnings = (int)n(l.get(10)); p.charged = Boolean.TRUE.equals(l.get(11));
                p.nextWarning = g.time + d(l.get(12));
            }
            perimeters.add(p);
        }
        posts.clear();
        ((Map<String, Object>) m.getOrDefault("posts", Map.of())).forEach((k, v) -> { List<Object> l = (List<Object>) v; posts.put(Long.parseLong(k), new float[]{(float) d(l.get(0)), (float) d(l.get(1)), (float) d(l.get(2))}); });
        seq = Data.lng(m, "seq", seq);
        closed.clear(); for (Object o : (List<Object>) m.getOrDefault("closed", List.of())) closed.add(String.valueOf(o));
    }
    static long n(Object o) { return ((Number) o).longValue(); }
    static double d(Object o) { return ((Number) o).doubleValue(); }
}
