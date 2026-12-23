package dark.law;

import dark.City;
import dark.item.CityItems;
import dark.item.Guns;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.ItemStack;
import rpg.ui.Dialog;

/**
 * Ballistic evidence and what the police do with it (gamefixes: officers who investigate what round was used in a killing
 * and question someone later seen carrying that kind of gun - told to the player through what officers ask, never a
 * marker).
 *
 * <p>Physical traces only: a self-loading gun throws its spent casing where the shooter stood (a revolver keeps its brass,
 * so it leaves none), and a round that strikes someone stays in them to be recovered. Police discharges are logged by the
 * officers themselves and are not clues. When the investigator inspects the evidence of a shooting, the casings at the
 * scene and the rounds recovered from the victim tell the case its calibre - which ammunition class, nothing about who.
 *
 * <p>An officer who has been told of that case (Enforcement.Incident.informed) and sees the player with a gun of the same
 * class out stops them for a quiet word: a non-pausing conversation in which they say only what the case knows. What the
 * player answers is recorded; it moves a case only where a description already points at the player.
 */
public final class Forensics {
    /** How far from a scene casings are collected (m), how long before an incident a casing may date (game minutes). */
    public static final float SCENE = 25, BEFORE = 10;
    /** How close an informed officer notices the gun (m), and how long before the same case is raised with the player again (game minutes). */
    public static final float NOTICE = 16, AGAIN = 240;
    /** A casing on the ground: where, when (game minutes), the class of round, and whether a police weapon fired it. */
    public record Casing(float x, float z, double minutes, String ammo, boolean police) {}

    private final Rpg g;
    private final City city;
    public final ArrayDeque<Casing> casings = new ArrayDeque<>();
    /** Rounds recovered from a person, by the person struck: the classes of round in them. */
    public final Map<Long, List<String>> rounds = new LinkedHashMap<>();
    /** What each examined case learnt: incident -> the class of round. */
    public final Map<Long, String> calibre = new LinkedHashMap<>();
    /** When each case was last raised with the player (game minutes). */
    public final Map<Long, Double> raised = new LinkedHashMap<>();
    /** The officer on the way over to ask (0 none), the case, and the conversation once it is open. */
    public long asking, askingCase;
    /** Why the word is being had: the gun's round, a fresh wound after a nearby assault, or shoes like the scene's prints. */
    public enum Why { GUN, WOUND, SHOES, RECHECK }
    public Why askingWhy = Why.GUN;
    /** Violent offences an injury is asked about after. */
    static final java.util.Set<String> VIOLENT = java.util.Set.of("ASSAULT", "ARMED_ASSAULT", "MURDER", "MANSLAUGHTER", "ROBBERY", "ARMED_ROBBERY");
    private Dialog open;
    private double nextLook;
    public long examined, questioned;

    public Forensics(Rpg g, City city) { this.g = g; this.city = city; }

    // ------------------------------------------------------------------ traces
    /** A shot: a self-loading gun leaves its casing at the shooter's feet. */
    public void fired(rpg.actor.Actor a, Guns.Model model) {
        if (model == null || model.ammo() == null || model.cls().reload == Guns.Reload.CYLINDER) return;
        boolean police = a instanceof Npc n && (n.watch() || n.soldier);
        float jx = ((a.id * 31 + casings.size() * 17) % 10) / 10f - 0.45f, jz = ((a.id * 17 + casings.size() * 31) % 10) / 10f - 0.45f;
        casings.addLast(new Casing(a.x + jx, a.z + jz, g.state.minutes, model.ammo().id, police));
        while (casings.size() > 400) casings.pollFirst();
    }
    /** A round that struck someone and stayed in them. */
    public void struck(rpg.actor.Actor victim, Guns.Model model) {
        if (model == null || model.ammo() == null || victim == null) return;
        List<String> l = rounds.computeIfAbsent(victim.id, k -> new ArrayList<>());
        if (l.size() < 12) l.add(model.ammo().id);
    }

    /** The investigator inspects a shooting's evidence: the class of round, from the victim first, then the casings. */
    public String examine(Enforcement.Incident in, long officer) {
        Map<String, Integer> votes = new LinkedHashMap<>();
        List<String> slugs = rounds.get(in.victim);
        if (slugs != null) for (String s : slugs) votes.merge(s, 3, Integer::sum);
        for (Casing c : casings)
            if (!c.police && Math.hypot(c.x - in.x, c.z - in.z) < SCENE && c.minutes >= in.minutes - BEFORE && c.minutes <= in.minutes + 30) votes.merge(c.ammo, 1, Integer::sum);
        String best = null; int most = 0;
        for (var e : votes.entrySet()) if (e.getValue() > most) { most = e.getValue(); best = e.getKey(); }
        if (best == null) return null;
        calibre.put(in.id, best);
        examined++;
        g.state.commit("BallisticsRecorded", officer, 0, dark.world.DevCity.CITY, in.id, words(best) + " (" + most + " traces)");
        return best;
    }

    /** The class of round in plain words, as an officer would say it. */
    public static String words(String ammo) {
        return switch (ammo) {
            case "pistol_ammo" -> "pistol rounds";
            case "magnum_ammo" -> "revolver rounds";
            case "shotgun_shells" -> "shotgun shells";
            case "rifle_ammo" -> "assault rifle rounds";
            case "smg_ammo" -> "SMG rounds";
            case "small_rifle_ammo" -> "small rifle rounds";
            case "tactical_rifle_ammo" -> "tactical rifle rounds";
            case "sniper_rifle_ammo" -> "sniper rounds";
            case "machine_gun_ammo" -> "machine gun rounds";
            default -> "rounds";
        };
    }
    /**
     * The class of round of a gun anyone can see on the player: the one in their hand, or a long gun slung on their back
     * (a holstered handgun under clothes is not seen).
     */
    String shown() {
        ItemStack gun = city.loadout.drawn() != null ? g.player.eq.get(rpg.item.ItemDef.Slot.MAIN) : null;
        if (gun == null || !CityItems.firearm(gun.def))
            for (ItemStack s : city.loadout.slots()) { var m = s == null ? null : Guns.model(s.def); if (m != null && m.cls().carry == CityItems.Gun.LONG_GUN) { gun = s; break; } }
        if (gun == null || !CityItems.firearm(gun.def)) return null;
        var m = Guns.model(gun.def);
        return m == null || m.ammo() == null ? null : m.ammo().id;
    }
    /** What each officer has seen the player carrying: officer -> {class of round, when (game seconds)}. */
    public final Map<Long, Object[]> seen = new LinkedHashMap<>();
    /** How long an officer remembers the gun they saw (s). */
    public static final float REMEMBER = 600;

    // ------------------------------------------------------------------ the stop
    public void update(float dt) {
        if (open != null) { if (g.ui == null || g.ui.open() != open) { open = null; release(); } return; }
        if (asking != 0) { approach(); return; }
        if (g.time < nextLook) return;
        nextLook = g.time + 1;
        if (!g.player.alive) return;
        // officers notice the gun when it is out (and remember it after it is put away)
        String shown = shown();
        if (shown != null) for (Npc n : g.npcs) if (n.alive && n.loaded && n.watch() && n.distTo(g.player) < NOTICE && g.ai.canSee(n, g.player)) seen.put(n.id, new Object[]{shown, g.time});
        // a word is had once any warning about a gun out is settled, never in the middle of one
        if (city.law.state != CityLaw.State.FREE || city.armsWatch.stage > 0 || g.ui != null && g.ui.modal()) return;
        if (leads()) return;
        for (var e : calibre.entrySet()) {
            Enforcement.Incident in = city.enforcement.incidents.get(e.getKey());
            if (in == null || in.pursuit == Enforcement.Pursuit.RESOLVED || g.state.minutes - in.minutes > 2880) continue;
            Double last = raised.get(in.id);
            if (last != null && g.state.minutes - last < AGAIN) continue;
            Npc officer = null; float near = NOTICE;
            String kind = null;
            for (long id : in.informed) {
                if (!(g.actor(id) instanceof Npc n) || !n.alive || !n.loaded || n.ragdoll != 0 || n.fightTarget != 0 || n.hunt != null) continue;
                Object[] saw = seen.get(id);
                if (saw == null || !e.getValue().equals(saw[0]) || g.time - (double) saw[1] > REMEMBER) continue;
                if (n.duty != null || city.enforcement.busy(n.id) || city.enforcement.assigned.containsKey(n.id)
                        || g.law.inCustody(n) || n.asleep()) continue;
                float d = n.distTo(g.player);
                if (d < near && g.ai.canSee(n, g.player)) { near = d; officer = n; kind = (String) saw[0]; }
            }
            if (officer == null) continue;
            asking = officer.id; askingCase = in.id; askingWhy = Why.GUN;
            raised.put(in.id, g.state.minutes);
            officer.duty = new Duty(Duty.Kind.QUESTION, in.id, g.player.x, g.player.z, Float.NaN, false, g.time + 60, "a word with someone carrying " + words(kind));
            officer.nextThink = 0;
            g.ai.say(officer, "Hey - hold up a second.");
            g.state.commit("PoliceStop", officer.id, city.me, dark.world.DevCity.CITY, in.id, "noticed " + words(kind) + " matching the case");
            return;
        }
    }

    /**
     * (dark.law.Leads) the other things an officer can see for themselves: the player hurt or bleeding not long after a
     * violent incident reported nearby, or wearing shoes like the prints a case recorded. Only officers who can see the
     * player and are free; each case raised once in a while. True when a word was started.
     */
    public boolean leads() {
        boolean hurt = g.player.hp < g.player.maxHp() * 0.7f || g.gore != null && g.gore.wounds.containsKey(g.player.id) && g.gore.wounds.get(g.player.id).bleed > 0;
        String sole = Leads.sole(g.player);
        for (Enforcement.Incident in : city.enforcement.incidents.values()) {
            if (!in.discovered || in.pursuit == Enforcement.Pursuit.RESOLVED || in.victim == city.me) continue;
            Enforcement.Link mine = in.links.get(city.me);
            if (mine != null && mine.cleared) continue;
            Double last = raised.get(in.id);
            if (last != null && g.state.minutes - last < AGAIN) continue;
            double age = g.state.minutes - in.minutes;
            Why why = null;
            if (hurt && VIOLENT.contains(in.kind) && age < 120 && Math.hypot(g.player.x - in.x, g.player.z - in.z) < 160) why = Why.WOUND;
            else if (sole.equals(city.leads.footwear.get(in.id)) && !sole.equals("bare") && age < 2880) why = Why.SHOES;
            if (why == null && city.leads.inconsistent.contains(in.id)) why = Why.RECHECK;
            if (why == null) continue;
            Npc officer = null; float near = why == Why.SHOES ? 9 : NOTICE;
            for (Npc n : g.npcs) {
                if (!n.alive || !n.loaded || !n.watch() || n.ragdoll != 0 || n.fightTarget != 0 || n.hunt != null || n.duty != null || n.asleep()) continue;
                // a wound is seen by any officer who has heard of the assault (or is on its department's radio); prints only by those told of the case
                if (why != Why.WOUND && !in.informed.contains(n.id)) continue;
                if (city.enforcement.busy(n.id) || city.enforcement.assigned.containsKey(n.id) || g.law.inCustody(n)) continue;
                float d = n.distTo(g.player);
                if (d < near && g.ai.canSee(n, g.player)) { near = d; officer = n; }
            }
            if (officer == null) continue;
            asking = officer.id; askingCase = in.id; askingWhy = why;
            raised.put(in.id, g.state.minutes);
            String about = switch (why) { case WOUND -> "a word with someone hurt after an assault"; case SHOES -> "a word about a pair of shoes"; default -> "back about an answer that didn't add up"; };
            officer.duty = new Duty(Duty.Kind.QUESTION, in.id, g.player.x, g.player.z, Float.NaN, false, g.time + 60, about);
            officer.nextThink = 0;
            g.ai.say(officer, switch (why) { case WOUND -> "Whoa - you're hurt. Hang on a second."; case SHOES -> "Excuse me. One moment."; default -> "Hey. Got another minute?"; });
            g.state.commit("PoliceStop", officer.id, city.me, dark.world.DevCity.CITY, in.id, about);
            return true;
        }
        return false;
    }

    /** Whether an officer is on the way to, or in, a quiet word with the player. */
    public boolean asking() { return asking != 0; }
    private void approach() {
        if (!(g.actor(asking) instanceof Npc o) || !o.alive || o.duty == null || o.duty.kind != Duty.Kind.QUESTION || o.fightTarget != 0) { release(); return; }
        Enforcement.Incident in = city.enforcement.incidents.get(askingCase);
        if (in == null || in.pursuit == Enforcement.Pursuit.RESOLVED || !g.player.alive
                || g.law.inCustody(g.player) || g.time > o.duty.until) { release(); return; }
        // A missed appointment or a blocked route is not evidence of evasion.
        if (!g.ai.canSee(o,g.player)) {
            if (o.duty.arrived() && g.time-o.duty.arrivedAt>4) release();
            return;
        }
        float d = o.distTo(g.player);
        o.duty.x = g.player.x; o.duty.z = g.player.z;
        if (d > NOTICE * 2) {
            // the player walked off: let go, and remembered as evasive
            g.ai.say(o, "...Alright. We'll talk another time.");
            evasive(in, o, "walked away from an officer's questions");
            release(); return;
        }
        if (d > 2.6f || !g.law.withinSpeech(o,g.player) || g.ui != null && g.ui.modal()) return;
        open = conversation(in, o);
        g.ui.dialog(open);
    }

    /** The quiet word itself: what the case knows, said obliquely; the answers are the player's. */
    private Dialog conversation(Enforcement.Incident in, Npc o) {
        if (askingWhy != Why.GUN) return lead(in, o);
        String round = words(calibre.get(in.id)), where = Enforcement.districtName(in.district), when = when(in.minutes);
        Enforcement.Link l = in.links.get(city.me);
        boolean described = l != null && !l.cleared;
        int w = (int) Math.floorMod(o.id + in.id, 3);
        String opener = switch (w) {
            case 0 -> "That's a nice piece. Takes " + round + ", doesn't it? We dug a few of those out of " + where + " " + when + ". You wouldn't know anything about that?";
            case 1 -> "Easy, nobody's in trouble. Just - " + round + ", right? Funny. Same as what we pulled out of a body in " + where + " " + when + ".";
            default -> "Mind if I ask you something? Where were you " + when + "? Somebody used " + round + " in " + where + ", and here you are carrying.";
        };
        if (described) opener += " And somebody gave us a description that sounds an awful lot like you.";
        Dialog d = new Dialog(o.name, opener);
        d.npc = o.id; d.standoff = true;
        d.closeChoice("Never been there. It's for protection.", () -> {
            g.ai.say(o, described ? "Sure it is. Don't leave town." : "Alright. Keep it holstered, okay?");
            if (!described) city.enforcement.contradict(in.id, city.me, "questioned:" + o.id, 0.1f);
            answered(in, o, "denied it");
        });
        d.closeChoice("Plenty of people carry these.", () -> { g.ai.say(o, "They do. Just being thorough."); answered(in, o, "deflected"); });
        d.closeChoice("Am I being detained?", () -> {
            g.ai.say(o, "No. You're free to go. For now.");
            evasive(in, o, "refused to answer");
        });
        return d;
    }

    /** The word about a wound or a pair of shoes: what the officer can see, set beside what the case has, never more. */
    private Dialog lead(Enforcement.Incident in, Npc o) {
        String where = Enforcement.districtName(in.district), when = when(in.minutes);
        Enforcement.Link l = in.links.get(city.me);
        boolean described = l != null && !l.cleared;
        int w = (int) Math.floorMod(o.id + in.id, 2);
        String opener = askingWhy == Why.WOUND
                ? (w == 0 ? "That's fresh. How'd you get that? Somebody got hurt in " + where + " " + when + ", and whoever did it didn't walk away clean."
                          : "You need a doctor for that? ...We had a fight in " + where + " " + when + ". Lot of blood. Not all of it the victim's.")
                : (w == 0 ? "Nice shoes. Had 'em long? We've got prints out of " + where + " from " + when + " that look a lot like that sole."
                          : "Don't mind me. Just - those shoes. Somebody walked through a mess in " + where + " " + when + " in a pair just like them.");
        if (described) opener += " And your description's already on my sheet.";
        if (city.leads.inconsistent.contains(in.id)) {
            if (askingWhy == Why.RECHECK) city.leads.inconsistent.remove(in.id);
            opener = "Me again. Last time you told us you weren't near " + where + ". That's not what we're hearing. Want to try that again?";
            city.enforcement.report(in.id, "questioned:inconsistent", city.me, null, 0.15f, 0.6f);
        }
        Dialog d = new Dialog(o.name, opener);
        d.npc = o.id; d.standoff = true;
        d.closeChoice(askingWhy == Why.WOUND ? "Fell over. It's nothing." : "Bought them last week. Lots of people wear these.", () -> {
            g.ai.say(o, described ? "Uh-huh. Don't leave town." : "Alright. Take care of yourself.");
            if (!described) city.enforcement.contradict(in.id, city.me, "questioned:" + o.id, 0.1f);
            answered(in, o, "explained it away");
        });
        d.closeChoice("I wasn't anywhere near " + where + ".", () -> {
            // a denial a witness or a camera contradicts is remembered: they will be back about it
            boolean placed = l != null && !l.cleared && l.sources.keySet().stream().anyMatch(s -> s.startsWith("witness:") || s.startsWith("camera:"));
            if (placed) { city.leads.inconsistent.add(in.id); raised.put(in.id, g.state.minutes - AGAIN + 60); }
            g.ai.say(o, placed ? "Huh. Okay." : "Didn't say you were. Just being thorough.");
            answered(in, o, "denied being there");
        });
        d.closeChoice("Am I being detained?", () -> {
            g.ai.say(o, "No. You're free to go. For now.");
            evasive(in, o, "refused to answer");
        });
        return d;
    }

    /** When it happened, as someone would say it. */
    private String when(double minutes) {
        double ago = g.state.minutes - minutes;
        int hour = (int) Math.floorMod((long) (minutes / 60), 24L);
        if (ago < 90) return "a little while ago";
        if (ago < 1440) return hour >= 20 || hour < 5 ? "last night" : "earlier today";
        return ago < 2880 ? "yesterday" : "the other day";
    }

    private void answered(Enforcement.Incident in, Npc o, String how) {
        questioned++;
        g.state.commit("PoliceQuestioned", o.id, city.me, dark.world.DevCity.CITY, in.id, how);
        release();
    }
    private void evasive(Enforcement.Incident in, Npc o, String how) {
        questioned++;
        g.state.commit("PoliceQuestioned", o.id, city.me, dark.world.DevCity.CITY, in.id, how);
        // evasion only tells against someone a description already points at; it never makes a suspect by itself
        Enforcement.Link l = in.links.get(city.me);
        if (l != null && !l.cleared) city.enforcement.report(in.id, "questioned:" + o.id, city.me, null, 0.2f, 0.5f);
        release();
    }
    private void release() {
        if (g.actor(asking) instanceof Npc o && o.duty != null && o.duty.kind == Duty.Kind.QUESTION) { o.duty = null; o.nextThink = 0; }
        asking = 0; askingCase = 0; askingWhy = Why.GUN;
    }

    // ------------------------------------------------------------------ save
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<Object> cs = new ArrayList<>();
        for (Casing c : casings) cs.add(List.of(c.x, c.z, c.minutes, c.ammo, c.police));
        m.put("casings", cs);
        Map<String, Object> r = new LinkedHashMap<>(); for (var e : rounds.entrySet()) r.put(String.valueOf(e.getKey()), new ArrayList<>(e.getValue()));
        m.put("rounds", r);
        Map<String, Object> cal = new LinkedHashMap<>(); for (var e : calibre.entrySet()) cal.put(String.valueOf(e.getKey()), e.getValue());
        m.put("calibre", cal);
        Map<String, Object> ra = new LinkedHashMap<>(); for (var e : raised.entrySet()) ra.put(String.valueOf(e.getKey()), e.getValue());
        m.put("raised", ra);
        m.put("counts", List.of(examined, questioned));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        casings.clear(); rounds.clear(); calibre.clear(); raised.clear(); asking = 0; askingCase = 0; open = null;
        for (Object o : (List<Object>) m.getOrDefault("casings", List.of())) {
            List<Object> c = (List<Object>) o;
            casings.addLast(new Casing(((Number) c.get(0)).floatValue(), ((Number) c.get(1)).floatValue(), ((Number) c.get(2)).doubleValue(), (String) c.get(3), Boolean.TRUE.equals(c.get(4))));
        }
        for (var e : ((Map<String, Object>) m.getOrDefault("rounds", Map.of())).entrySet()) rounds.put(Long.parseLong(e.getKey()), new ArrayList<>((List<String>) e.getValue()));
        for (var e : ((Map<String, Object>) m.getOrDefault("calibre", Map.of())).entrySet()) calibre.put(Long.parseLong(e.getKey()), (String) e.getValue());
        for (var e : ((Map<String, Object>) m.getOrDefault("raised", Map.of())).entrySet()) raised.put(Long.parseLong(e.getKey()), ((Number) e.getValue()).doubleValue());
        List<Object> n = (List<Object>) m.getOrDefault("counts", List.of(0, 0));
        examined = ((Number) n.get(0)).longValue(); questioned = ((Number) n.get(1)).longValue();
    }
}
