package dark.law;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import dark.City;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.combat.Gore;
import rpg.item.ItemStack;

/**
 * The physical leads an investigation works from beyond witnesses, tapes and ballistics (gamefixes: evidence-driven,
 * subtle police AI). Every lead is read off something that actually happened in the world; nothing is invented and
 * nothing names anyone the evidence does not point at.
 *
 * <ul>
 * <li>Footprints: anyone who walks through fresh blood carries it on their soles for a few steps, leaving prints on the
 * floor (real stains). The prints record the sole (shoe model and colour) and run in the direction walked. When the scene
 * is inspected, prints leaving it give the case its footwear and the way the walker went; an officer who later sees the
 * same shoes counts it toward recognition, and a search still running turns toward where the trail ends.</li>
 * <li>Blood that is not the victim's: a scene's blood is sampled; blood from a third person tells the case the culprit
 * may be hurt. An officer who later sees the player bleeding or badly hurt counts it. If the bleeder has a profile on
 * file (taken in custody), the laboratory names them, a day's work later.</li>
 * <li>Carrier records: for a case with a victim, the investigator requests the victim's call records; a call between the
 * player and the victim in the day before is a weak lead (a person of interest at most, never a warrant on its own).</li>
 * <li>Recovered property: goods seized at an arrest that were stolen from someone tie the arrested person to that theft.</li>
 * </ul>
 * Officers talk about what they have found ("Bloody shoe prints. Heading north.") - told through people, never a marker.
 */
public final class Leads {
    /** Seconds between print checks; how near blood counts as stepped in (m); how old blood still wets a sole (game minutes). */
    static final float STEP_EVERY = 0.2f, WADE = 0.55f, STRIDE = 0.75f;
    static final double WET = 30;
    /** Prints a soaked sole leaves, how far round a scene prints and blood are read (m), and the laboratory's turnaround (game minutes). */
    static final int PRINTS = 10;
    static final float SCENE = 25;
    /** The least blood on the ground that wets a sole. */
    static final float PUDDLE = 0.05f;
    static final double LAB = 240, CALLS_BEFORE = 1440;

    /** A print: where, which way, when, whose sole, and the person (private truth, never read by the police directly). */
    public record Print(float x, float y, float z, float yaw, double minutes, String sole, long walker) {}
    /** A laboratory result on the way: the case, the bleeder (truth), when it comes back. */
    record Lab(long incident, long bleeder, double due) {}

    private final Rpg g;
    private final City city;
    public final ArrayDeque<Print> prints = new ArrayDeque<>();
    /** What each examined case learnt: the sole of prints leaving the scene, and whether someone else bled there. */
    public final Map<Long, String> footwear = new LinkedHashMap<>();
    public final Set<Long> foreignBlood = new LinkedHashSet<>();
    /** The people with a profile on file (custody takes one). */
    public final Set<Long> onFile = new LinkedHashSet<>();
    final List<Lab> labs = new ArrayList<>();
    /** Blood each evidence id was first seen at (game minutes): Gore keeps action seconds, cases keep world minutes. */
    final Map<Long, Double> bloodSeen = new HashMap<>();
    /** Soles still wet: actor -> {prints left, last x, last z}. */
    final Map<Long, float[]> wet = new HashMap<>();
    final Map<Long, String> soles = new HashMap<>();
    private float clock;
    private long lastGore = -1;
    public int printsLeft, trails, bloodTyped, profileMatches, callLeads, propertyLeads, depositLeads;
    /** The player's cash deposits on the bank's records: {game minutes, dollars}. */
    public final List<double[]> deposits = new ArrayList<>();
    /** A deposit large enough for the bank's records to stand out, and how long after a theft it is read against it (game minutes). */
    static final long LARGE = 1000;
    static final double AFTER = 1440;
    private float bankClock, remarkClock;
    /** When each case was last hinted at to the player in passing (game minutes). */
    final Map<Long, Double> hinted = new HashMap<>();
    /** Cases where the player's answer to an officer contradicted what witnesses or cameras say. */
    public final Set<Long> inconsistent = new LinkedHashSet<>();
    public int remarks;

    public Leads(Rpg g, City city) { this.g = g; this.city = city; }

    /** The sole of what someone wears on their feet (model and colour); bare feet leave their own. */
    public static String sole(Actor a) {
        if ((a.look.bare & rpg.actor.Appearance.BARE_FEET) != 0) return "bare";
        return a.look.shoes + ":" + a.look.shoesColor;
    }
    /** A sole in an officer's words. */
    static String soleWords(String s) { return s.equals("bare") ? "bare footprints" : "shoe prints"; }

    public void update(float dt) {
        clock += dt;
        if (clock < STEP_EVERY) return;
        clock = 0;
        var gore = g.gore;
        if (gore == null) return;
        for (Gore.Evidence e : gore.evidence) if (e.kind == Gore.Kind.BLOOD && e.id > lastGore) { bloodSeen.put(e.id, g.state.minutes); lastGore = Math.max(lastGore, e.id); }
        step(g.player);
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.ragdoll == 0) step(n);
        if (prints.size() > 600) prints.removeFirst();
        // the bank's records against thefts the player is already linked to (every ten seconds)
        remarkClock += STEP_EVERY;
        if (remarkClock >= 2) { remarkClock = 0; remark(); }
        bankClock += STEP_EVERY;
        if (bankClock >= 10) { bankClock = 0; bank(); }
        // laboratory results that are back
        for (Lab l : new ArrayList<>(labs)) if (g.state.minutes >= l.due()) { labs.remove(l); lab(l); }
    }

    /** One person's feet: into fresh blood soaks the soles; walking on, each stride leaves a print until they are dry. */
    void step(Actor a) {
        if (a.riding != 0) return;
        float[] w = wet.get(a.id);
        // a fresh pool underfoot (not the person's own wound: a bleeding person's own drips are not walked through)
        for (Gore.Evidence e : g.gore.evidence) {
            if (e.kind != Gore.Kind.BLOOD || e.size < PUDDLE || Math.abs(e.y - a.y) > 0.6f) continue;
            if (Math.hypot(e.x - a.x, e.z - a.z) > WADE + e.size * 0.4f) continue;
            if (g.state.minutes - bloodSeen.getOrDefault(e.id, g.state.minutes) > WET) continue;
            // a splash marks a few steps, a pool the whole street
            float steps = Math.max(4, Math.min(PRINTS, Math.round(PRINTS * e.size / 0.2f)));
            if (w == null) { w = new float[]{steps, a.x, a.z}; wet.put(a.id, w); soles.put(a.id, sole(a)); }
            else w[0] = Math.max(w[0], steps);
            return;
        }
        if (w == null) return;
        float moved = (float) Math.hypot(a.x - w[1], a.z - w[2]);
        if (moved < STRIDE) return;
        float yaw = (float) Math.atan2(-(a.x - w[1]), -(a.z - w[2]));
        w[1] = a.x; w[2] = a.z;
        // left and right alternate either side of the line walked
        float side = ((int) w[0] % 2 == 0 ? 0.12f : -0.12f);
        float px = a.x + (float) Math.cos(yaw) * side, pz = a.z - (float) Math.sin(yaw) * side;
        g.gore.print(px, a.y, pz, 0.14f + 0.06f * w[0] / PRINTS);
        prints.addLast(new Print(px, a.y, pz, yaw, g.state.minutes, soles.getOrDefault(a.id, sole(a)), a.id));
        printsLeft++;
        if (--w[0] <= 0) { wet.remove(a.id); soles.remove(a.id); }
    }

    /**
     * The scene inspected (the "Inspect evidence" task): prints leaving it, blood that is not the victim's, and the
     * victim's carrier records. Returns what the officer would note, or null if nothing turned up.
     */
    public String examine(Enforcement.Incident in, long officer) {
        List<String> found = new ArrayList<>();
        // prints: the trail made after the incident by someone other than the victim and the police
        Map<String, List<Print>> trailsBySole = new LinkedHashMap<>();
        // since the victim bled, not since somebody rang it in: whoever did it was long gone by then
        double since = in.minutes;
        for (Gore.Evidence e : g.gore.evidence) if (e.kind == Gore.Kind.BLOOD && e.source == in.victim && in.victim != 0 && Math.hypot(e.x - in.x, e.z - in.z) < SCENE) since = Math.min(since, bloodSeen.getOrDefault(e.id, since));
        for (Print p : prints) {
            if (p.minutes() < since - 2 || p.minutes() > in.minutes + 60) continue;
            if (Math.hypot(p.x() - in.x, p.z() - in.z) > SCENE * 1.6f) continue;
            if (p.walker() == in.victim || g.actor(p.walker()) instanceof Npc n && (n.watch() || n.soldier || n.role == Npc.Role.MEDIC)) continue;
            trailsBySole.computeIfAbsent(p.sole(), k -> new ArrayList<>()).add(p);
        }
        List<Print> best = null;
        for (var l : trailsBySole.values()) if (best == null || l.size() > best.size()) best = l;
        if (best != null && best.size() >= 3) {
            String sole = best.get(0).sole();
            footwear.put(in.id, sole);
            Print last = best.get(best.size() - 1), first = best.get(0);
            String way = compass(last.x() - first.x(), last.z() - first.z());
            trails++;
            found.add("Bloody " + soleWords(sole) + ". Heading " + way + ".");
            // a search still running turns toward where the trail runs out
            if (in.pursuit == Enforcement.Pursuit.SEARCHING || in.pursuit == Enforcement.Pursuit.INVESTIGATING) { in.lastX = last.x(); in.lastZ = last.z(); }
            trailEnds.put(in.id, new float[]{last.x(), last.z()});
            g.state.commit("LeadRecorded", officer, 0, DevCity.CITY, in.id, "footwear trail of " + best.size() + " prints heading " + way);
        }
        // blood: someone other than the victim bled at the scene
        Set<Long> bleeders = new LinkedHashSet<>();
        for (Gore.Evidence e : g.gore.evidence) {
            if (e.kind != Gore.Kind.BLOOD || e.source == 0 || e.source == in.victim) continue;
            if (Math.hypot(e.x - in.x, e.z - in.z) > SCENE) continue;
            double seen = bloodSeen.getOrDefault(e.id, -1d);
            if (seen < in.minutes - 5 || seen > in.minutes + 60) continue;
            if (g.actor(e.source) instanceof Npc n && (n.watch() || n.soldier)) continue;
            bleeders.add(e.source);
        }
        if (!bleeders.isEmpty()) {
            foreignBlood.add(in.id);
            found.add("Somebody else bled here. Whoever did it might be hurt.");
            for (long b : bleeders) { labs.add(new Lab(in.id, b, g.state.minutes + LAB)); bloodTyped++; }
            g.state.commit("LeadRecorded", officer, 0, DevCity.CITY, in.id, bleeders.size() + " blood sample(s) not the victim's sent to the laboratory");
        }
        // the victim's carrier records: a call with the player in the day before
        if (in.victim != 0 && in.victim != city.me && in.links.values().stream().noneMatch(l -> l.suspect == city.me && l.cleared)) {
            boolean called = false;
            for (var c : city.phone.carrier) if (c.who() == in.victim && c.minutes() <= in.minutes + 1 && c.minutes() >= in.minutes - CALLS_BEFORE) { called = true; break; }
            if (called && city.enforcement.reportWith(in.id, "records:carrier", city.me, Map.of(), 0.3f, 0.8f)) {
                callLeads++;
                found.add("The victim's phone records came back. One number keeps showing up.");
                g.state.commit("LeadRecorded", officer, city.me, DevCity.CITY, in.id, "carrier records: a call with the victim");
            }
        }
        return found.isEmpty() ? null : String.join(" ", found);
    }

    /** A laboratory result: the bleeder named if they have a profile on file; otherwise the profile waits for one. */
    void lab(Lab l) {
        if (!onFile.contains(l.bleeder())) return;
        var in = city.enforcement.incidents.get(l.incident());
        if (in == null) return;
        if (city.enforcement.reportWith(in.id, "lab:blood", l.bleeder(), Map.of(), 0.75f, 0.95f)) {
            profileMatches++;
            g.state.commit("LeadRecorded", 0, l.bleeder(), DevCity.CITY, in.id, "blood at the scene matched a profile on file");
        }
    }
    /** Custody takes a profile: anything waiting at the laboratory for this person comes back now. */
    public void profile(long who) {
        if (!onFile.add(who)) return;
        for (var e : city.enforcement.incidents.values()) if (foreignBlood.contains(e.id)) labs.add(new Lab(e.id, who, g.state.minutes));
    }

    /**
     * Goods seized at an arrest that were stolen from someone: each ties the arrested person to the open theft against
     * that owner (stolen goods recovered).
     */
    public void recovered(long from, ItemStack s) {
        if (s == null || !s.stolen || s.owner == 0) return;
        for (var in : city.enforcement.incidents.values()) {
            if (in.pursuit == Enforcement.Pursuit.RESOLVED || in.victim != s.owner) continue;
            if (!(in.kind.contains("THEFT") || in.kind.contains("ROBBERY") || in.kind.contains("BURGLARY") || in.kind.contains("SHOPLIFT") || in.kind.contains("PICKPOCKET"))) continue;
            if (city.enforcement.reportWith(in.id, "property:" + s.def.id, from, Map.of(), 0.7f, 0.95f)) {
                propertyLeads++;
                g.state.commit("LeadRecorded", 0, from, DevCity.CITY, in.id, "stolen " + s.def.name + " recovered at an arrest");
            }
        }
    }

    /**
     * An officer passing close who has been told of a case a witness or a camera ties the player to (but which is not yet
     * a confirmed identification) lets them know it obliquely, holding back the rest: "Funny. Somebody saw someone looking
     * a lot like you in Downtown last night." Once a case in a while; never in the middle of anything.
     */
    public void remark() {
        if (!g.player.alive || g.law.inCustody(g.player) || city.forensics.asking() || g.ui != null && g.ui.modal()) return;
        for (var in : city.enforcement.incidents.values()) {
            if (in.pursuit == Enforcement.Pursuit.RESOLVED || in.pursuit == Enforcement.Pursuit.PURSUING || in.pursuit == Enforcement.Pursuit.CONTAINMENT) continue;
            var l = in.links.get(city.me);
            if (l == null || l.cleared || l.stage.ordinal() < Enforcement.Stage.PERSON_OF_INTEREST.ordinal() || l.stage.ordinal() >= Enforcement.Stage.CONFIRMED.ordinal()) continue;
            boolean placed = l.sources.keySet().stream().anyMatch(s -> s.startsWith("witness:") || s.startsWith("camera:"));
            if (!placed) continue;
            Double last = hinted.get(in.id);
            if (last != null && g.state.minutes - last < 360) continue;
            for (long id : in.informed) {
                if (!(g.actor(id) instanceof Npc o) || !o.alive || !o.loaded || o.duty != null || o.fightTarget != 0 || o.speech != null) continue;
                if (o.distTo(g.player) > 6 || !g.ai.canSee(o, g.player)) continue;
                String where = Enforcement.districtName(in.district);
                double ago = g.state.minutes - in.minutes;
                String when = ago < 90 ? "a little while ago" : ago < 1440 ? "earlier" : "the other day";
                boolean camera = l.sources.keySet().stream().anyMatch(s -> s.startsWith("camera:"));
                String line = switch ((int) Math.floorMod(o.id + in.id, 3)) {
                    case 0 -> "Funny. Somebody saw a person looking a lot like you in " + where + " " + when + ".";
                    case 1 -> camera ? "You photograph well, you know that? ...Never mind." : "Been over in " + where + " lately? No reason.";
                    default -> "Small town. People notice who's around when something happens.";
                };
                g.ai.say(o, line);
                hinted.put(in.id, g.state.minutes);
                remarks++;
                g.state.commit("PoliceRemark", o.id, city.me, DevCity.CITY, in.id, "hinted at a placing in " + where);
                return;
            }
        }
    }

    /** A cash deposit by the player, on the bank's records. */
    public void deposit(long amount) { deposits.add(new double[]{g.state.minutes, amount}); if (deposits.size() > 200) deposits.remove(0); }

    /**
     * A large deposit soon after a theft or robbery the player is already linked to is a corroborating lead (never the
     * first: the bank is only asked about someone the case already points at).
     */
    public void bank() {
        if (deposits.isEmpty()) return;
        for (var in : city.enforcement.incidents.values()) {
            if (in.pursuit == Enforcement.Pursuit.RESOLVED || !(in.kind.contains("THEFT") || in.kind.contains("ROBBERY") || in.kind.equals("PICKPOCKET"))) continue;
            var l = in.links.get(city.me);
            if (l == null || l.cleared || l.stage == Enforcement.Stage.UNKNOWN) continue;
            long sum = 0;
            for (double[] d : deposits) if (d[0] >= in.minutes && d[0] <= in.minutes + AFTER) sum += (long) d[1];
            if (sum < LARGE) continue;
            if (city.enforcement.reportWith(in.id, "bank:deposits", city.me, Map.of(), 0.25f, 0.8f)) {
                depositLeads++;
                g.state.commit("LeadRecorded", 0, city.me, DevCity.CITY, in.id, "$" + sum + " deposited within a day of the theft");
            }
        }
    }

    /** Where each case's bloody trail ran out (read once, as the follow-up task is set; the task keeps it after that). */
    private final Map<Long, float[]> trailEnds = new HashMap<>();
    /** The same, left where it is for whoever else needs it. */
    public float[] trailRunsTo(long incident) { return trailEnds.get(incident); }
    public float[] trailEnd(long incident) { return trailEnds.remove(incident); }
    /** How far round a trail's end an officer looks for the shoes that made it (m). */
    static final float TRAIL_LOOK = 16;
    /**
     * At a trail's end: the one resident in the officer's sight wearing the soles that made it. Two in the same shoes is no
     * answer, the player is left to the wanted system's own eyes, and the police and the dead don't count.
     */
    public Npc wearer(Enforcement.Incident in, Npc officer) {
        String fw = footwear.get(in.id);
        if (fw == null) return null;
        Npc found = null;
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.id == in.victim || n.watch() || n.soldier || n == officer || g.law.inCustody(n)) continue;
            if (n.distTo(officer) > TRAIL_LOOK || !g.ai.canSee(officer, n) || !fw.equals(sole(n))) continue;
            if (found != null) return null;
            found = n;
        }
        return found;
    }
    /** Whether what an officer sees fits the case's physical leads (footwear, an injury): {weight seen, weight matched}. */
    public float[] fit(Enforcement.Incident in, Npc officer, float shoeWeight, float hurtWeight) {
        float of = 0, got = 0;
        String fw = footwear.get(in.id);
        if (fw != null && officer.distTo(g.player) < 18) { of += shoeWeight; if (fw.equals(sole(g.player))) got += shoeWeight; }
        if (foreignBlood.contains(in.id)) {
            boolean hurt = g.player.hp < g.player.maxHp() * 0.7f || g.gore != null && g.gore.wounds.containsKey(g.player.id) && g.gore.wounds.get(g.player.id).bleed > 0;
            // an injury is seen when it shows; a healthy-looking person is not a mismatch (they may have been treated)
            if (hurt) { of += hurtWeight; got += hurtWeight; }
        }
        return new float[]{of, got};
    }

    static String compass(float dx, float dz) {
        double a = Math.toDegrees(Math.atan2(dx, -dz));
        String[] w = {"north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"};
        return w[(int) Math.floorMod(Math.round(a / 45), 8)];
    }

    // ------------------------------------------------------------------ records
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> ps = new ArrayList<>(); for (Print p : prints) ps.add(List.of(p.x(), p.y(), p.z(), p.yaw(), p.minutes(), p.sole(), p.walker()));
        m.put("prints", ps);
        Map<String, Object> fw = new LinkedHashMap<>(); footwear.forEach((k, v) -> fw.put(String.valueOf(k), v));
        m.put("footwear", fw);
        m.put("foreignBlood", new ArrayList<>(foreignBlood));
        m.put("onFile", new ArrayList<>(onFile));
        List<Object> ls = new ArrayList<>(); for (Lab l : labs) ls.add(List.of(l.incident(), l.bleeder(), l.due()));
        m.put("labs", ls);
        List<Object> ds = new ArrayList<>(); for (double[] d : deposits) ds.add(List.of(d[0], d[1]));
        m.put("deposits", ds);
        m.put("inconsistent", new ArrayList<>(inconsistent));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        deposits.clear(); inconsistent.clear();
        for (Object o : (List<Object>) m.getOrDefault("inconsistent", List.of())) inconsistent.add(((Number) o).longValue());
        for (Object o : (List<Object>) m.getOrDefault("deposits", List.of())) { var r = (List<Object>) o; deposits.add(new double[]{((Number) r.get(0)).doubleValue(), ((Number) r.get(1)).doubleValue()}); }
        prints.clear(); footwear.clear(); foreignBlood.clear(); onFile.clear(); labs.clear(); wet.clear(); soles.clear(); bloodSeen.clear(); lastGore = -1;
        for (Object o : (List<Object>) m.getOrDefault("prints", List.of())) {
            var r = (List<Object>) o;
            prints.add(new Print(f(r.get(0)), f(r.get(1)), f(r.get(2)), f(r.get(3)), ((Number) r.get(4)).doubleValue(), String.valueOf(r.get(5)), ((Number) r.get(6)).longValue()));
        }
        ((Map<String, Object>) m.getOrDefault("footwear", Map.of())).forEach((k, v) -> footwear.put(Long.parseLong(k), String.valueOf(v)));
        for (Object o : (List<Object>) m.getOrDefault("foreignBlood", List.of())) foreignBlood.add(((Number) o).longValue());
        for (Object o : (List<Object>) m.getOrDefault("onFile", List.of())) onFile.add(((Number) o).longValue());
        for (Object o : (List<Object>) m.getOrDefault("labs", List.of())) { var r = (List<Object>) o; labs.add(new Lab(((Number) r.get(0)).longValue(), ((Number) r.get(1)).longValue(), ((Number) r.get(2)).doubleValue())); }
        if (g.gore != null) for (Gore.Evidence e : g.gore.evidence) { bloodSeen.put(e.id, g.state.minutes - WET); lastGore = Math.max(lastGore, e.id); }
    }
    private static float f(Object o) { return ((Number) o).floatValue(); }
}
