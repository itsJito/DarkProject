package dark.life;

import dark.City;
import dark.Data;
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
import rpg.ai.Duty;

/**
 * Death and the downed. The player who dies wakes as the same person at their chosen safehouse (if it
 * is still valid) or the hospital; all Pocket Cash is lost for good, a small fee comes out of Checking (never Savings,
 * never below zero), owned guns go back to their lockers, unowned guns and carried stash bags are lost, and everything
 * else carried is kept - once per death event. Custody comes first: a prisoner recovers under guard at the hospital and
 * goes back to the cell; a fugitive stays a fugitive. A resident brought down is downed, not dead: a medic (the player on
 * duty, or the clinic's own) can treat them with a trauma kit; otherwise they are taken in and recover at the hospital.
 * Finishing someone who is down is a killing, permanent, and weighs heavily on conduct.
 */
public final class Recovery {
    private final Rpg g;
    private final City city;
    /** The downed residents: id -> when they went down. */
    public final Map<Long, Double> downed = new LinkedHashMap<>();
    /** Residents killed for good (finished while down): never revived, never duplicated. */
    public final Set<Long> dead = new LinkedHashSet<>();
    private final Set<Long> processedDeaths = new LinkedHashSet<>();
    /** (table 3506) the downed recovery window in action seconds; held open while a medic is on the way. */
    public static final double WINDOW = 30, LONG_WINDOW = 240;
    /** Authored residents (the named roster) carry story protection: they are taken in, never lost. */
    public static boolean protectedResident(Npc n) { return dark.ai.Residents.IDS.containsValue(n.id); }
    public long deaths, treated, hospitalised, finished;
    public String lastSummary = "";
    /** A guarded hospital stay ends when this time passes (the prisoner goes back to the cell). */
    private double guardedUntil = -1;
    private long deathEvent;

    public Recovery(Rpg g, City city) { this.g = g; this.city = city; }

    // ------------------------------------------------------------------ the player
    /** Called as the player's death begins (Rpg.onKilled): one event id for this death. */
    public void playerDied() {
        deathEvent = g.state.newRequestId(); deaths++;
        // Recovery follows the legal state at the lethal moment, not the identity of the final damage source. An
        // authorized, active pursuit remains valid grounds if a third party delivers the killing blow.
        pursuedAtDeath = city.enforcement.activelyPursued();
        city.contracts.died(g.player, g.player.cs.lastAttacker);
    }
    /** The RecoverySnapshot: whether an authorized pursuit was active at the lethal moment itself (the
     * presentation that follows must not change where the player recovers). */
    private boolean pursuedAtDeath;

    /** The death seen through: losses applied once, then waking at the right place (PlayerDeath.proceed on DevCity). */
    public void playerProceed() {
        long ev = deathEvent != 0 ? deathEvent : g.state.newRequestId();
        List<String> lost = new ArrayList<>();
        long cash = 0, fee = 0; int[] guns = {0, 0, 0}; int packages = 0;
        if (processedDeaths.add(ev)) {
            cash = city.money.losePocket(city.me, "death (cash lost)", city.ledger.newEvent());
            fee = city.money.charge(city.me, "pub:clinic", city.money.deathFee, "hospital recovery fee", city.ledger.newEvent());
            guns = city.loadout.onDeath();
            packages = city.market.onDeath(ev);
            city.tasks.abandon();
        }
        if (cash > 0) lost.add("$" + cash + " cash");
        if (guns[1] > 0) lost.add(guns[1] + " gun(s) that weren't yours");
        if (guns[2] > 0) lost.add(guns[2] + " stash bag(s)");
        if (packages > 0) lost.add(packages + " package(s) you were carrying");
        // where (6.5): existing custody or fugitive obligation, then active pursuit custody, then a valid safehouse, else the hospital
        String where;
        float[] at;
        var hospital = DevCity.place("hospital");
        boolean pursued = pursuedAtDeath, fugitive = city.law.state == dark.law.CityLaw.State.FUGITIVE;
        // only an active authorized pursuit routes a death to custody; fugitive status alone does not
        boolean recapture = !city.law.custodial() && pursued;
        if (recapture) {
            at = hospital.point("secure"); where = "custody (" + (fugitive ? "recaptured as a fugitive" : "taken in after dying during a pursuit") + ")";
        } else if (city.law.custodial()) {
            at = hospital.point("secure"); where = "the hospital's secure room, under guard";
            guardedUntil = g.time + 25;
        } else {
            var safe = city.leases.wake == dark.property.Leases.Wake.SAFEHOUSE ? city.leases.validSafehouse() : null;
            if (safe != null) { at = safe.spawn; where = "your safehouse, " + safe.name; }
            else {
                at = hospital.point("respawn"); where = "DevCity Hospital";
                if (city.leases.wake == dark.property.Leases.Wake.SAFEHOUSE) where += " (your safehouse is no longer valid)";
            }
        }
        var p = g.player;
        p.alive = true; p.diedAt = -1; p.restore();
        g.chemistry.cleanse(p); p.cs.cancel(); p.cs.lastAttacker = 0;
        if (g.gore != null) g.gore.healed(p);
        g.teleport(p, at[0], at[1], at[2]);
        g.controller.snapTo(0);
        if (recapture) {
            // one linked formal arrest: the booking routes by the pursuit's recorded peak (cash already gone with the death)
            Npc by = null;
            for (String k : new String[]{"officer", "sergeant", "townOfficer"}) if (dark.ai.Residents.IDS.containsKey(k) && g.actor(dark.ai.Residents.id(k)) instanceof Npc o && o.alive) { by = o; break; }
            g.law.arrest(p, DevCity.CITY, by);
            // Booking performs its normal evidence, fee and sentence work and moves the prisoner to the cell. Pursuit
            // deaths have a guarded hospital recovery first; the ordinary custody timer then transfers them to the cell.
            g.teleport(p, at[0], at[1], at[2]);
            guardedUntil = g.time + 25;
        } else if (!city.law.custodial()) g.law.playerRespawned();
        // contact references end here; warrants and sentences do not
        city.enforcement.recovered(city.me);
        city.needs.hunger = Math.min(city.needs.hunger, 0.5f); city.needs.fatigue = 0;
        String summary = (recapture ? "You wake in " + where + ". " + (city.law.inPrison() ? "You are in the State Prison." : "You are in the County Jail.") + " Death and arrest fees both apply." : "You wake at " + where + ".") + " Lost: " + (lost.isEmpty() ? "nothing" : String.join(", ", lost)) + ". Hospital fee: $" + fee + " from Checking (Savings untouched)."
                + (guns[0] > 0 ? " Your " + guns[0] + " gun(s) are back in your locker." : "") + (city.law.state == dark.law.CityLaw.State.FUGITIVE ? " You are still wanted." : "");
        lastSummary = summary;
        g.state.commit("PlayerRecovered", city.me, 0, DevCity.CITY, ev, summary);
        city.notices.critical((recapture ? "In custody" : "Recovered") + ": hospital fee $" + fee + (guns[0] > 0 ? ", guns in your locker" : "") + (city.law.state == dark.law.CityLaw.State.FUGITIVE ? ", still wanted" : ""));
        city.notices.journal(summary);
    }

    /** A loaded game wakes the player where they live: the cell they owe time in, their safehouse, else the hospital. */
    public void wakeFromLoad() {
        guardedUntil = -1;
        if (city.law.custodial()) { city.law.backToCell(); return; }
        var safe = city.leases.validSafehouse();
        float[] at = safe != null ? safe.spawn : DevCity.place("hospital").point("respawn");
        g.teleport(g.player, at[0], at[1], at[2]);
        g.controller.snapTo(0);
    }

    // ------------------------------------------------------------------ the downed
    /** A resident brought to nothing (Rpg.onKilled on DevCity): downed, or dead if they were already down and finished. */
    public void npcDown(Npc n, Actor by) {
        city.consciousness.died(n);
        if (dead.contains(n.id)) return;
        if (downed.containsKey(n.id)) return;
        // headshot or no head = dead. no revive. story NPCs still show up at the hospital later.
        if (fatal(n)) {
            if (protectedResident(n)) { downed.put(n.id, g.time); fatal.add(n.id); }
            else {
                dead.add(n.id);
                if (g.objects.get(n.corpse) instanceof rpg.objects.Corpse c) c.name = n.name + " (dead)";
                fatalities++;
                g.state.commit("ResidentDied", by == null ? 0 : by.id, n.id, DevCity.CITY, 0, n.name + " was killed outright");
                var org = city.roles.org(n.id);
                if (org != null && org.leader == n.id) city.roles.succession(org, n.name + " was killed");
                if (by == g.player) city.adversaries.defeated(n, "a fight");
                city.contracts.died(n, by == null ? 0 : by.id);
                return;
            }
        } else downed.put(n.id, g.time);
        city.contracts.downed(n, by);
        g.state.commit("ResidentDowned", by == null ? 0 : by.id, n.id, DevCity.CITY, 0, n.name + " is down");
        if (by == g.player) { city.profile.event("DOWNED_INNOCENT", 0, "brought " + n.name + " down"); city.adversaries.defeated(n, "a fight"); }
        if (city.roles.has(city.me, dark.role.Roles.Role.MEDICAL_RESPONDER) && by != g.player) city.notices.post("Medical call: " + n.name + ", " + nearest(n));
    }
    public boolean isDowned(Npc n) { return n != null && downed.containsKey(n.id) && !n.alive; }
    /** Down for good: never field-treated. */
    final java.util.Set<Long> fatal = new java.util.HashSet<>();
    public long fatalities;
    /** Head gone or shot through it. */
    public boolean fatal(Npc n) {
        if (g.gore != null && g.gore.lost(n, rpg.combat.Gore.Part.HEAD)) return true;
        return n.cs.lastRanged && n.cs.hitPart == 2 && g.time - n.cs.hitAt < 1.0;
    }
    /** Somebody's got their hands on it: the clock stops for as long as they keep them there. */
    private final Map<Long, Double> pressed = new java.util.HashMap<>();
    public long held;
    public void press(Npc n) { Double was = pressed.put(n.id, g.time); if (was == null || g.time - was > 5) held++; }
    /** Can a medic bring them back. */
    public boolean revivable(Npc n) { return isDowned(n) && !fatal.contains(n.id); }
    /** The oldest downed resident nobody is already treating (a medical call's patient). */
    public Npc callTarget() {
        for (long id : downed.keySet()) if (g.actor(id) instanceof Npc n && !n.alive && !city.ems.coming(id)) return n;
        for (long id : downed.keySet()) if (g.actor(id) instanceof Npc n && !n.alive) return n;
        return null;
    }
    /** Treatment with a trauma kit (already consumed by the caller): back on their feet where they lie. */
    public void treat(Npc n, Actor by) {
        if (!downed.containsKey(n.id) || fatal.contains(n.id)) return;
        downed.remove(n.id);
        g.ai.recoverDowned(n, n.x, n.y, n.z);
        city.adversaries.recovered(n);
        treated++;
        g.state.commit("ResidentTreated", by == null ? 0 : by.id, n.id, DevCity.CITY, 0, n.name + " treated by " + (by == null ? "the clinic" : by.name));
        if (by == g.player) { city.relations.nudge(n.id, city.me, 0.3f, "saved their life"); city.notices.post("Treated: " + n.name); }
    }
    /** Finishing someone down: a deliberate killing, permanent, the worst mark on conduct. */
    public String finish(Npc n) {
        if (!isDowned(n)) return "Not hurt";
        downed.remove(n.id);
        dead.add(n.id);
        finished++;
        if (g.objects.get(n.corpse) instanceof rpg.objects.Corpse c) c.name = n.name + " (dead)";
        g.law.crime(g.player, "MURDER", n.id, 0, g.objects.get(n.corpse), g.state.newRequestId());
        city.profile.event("FINISHED_DOWNED", 0, "finished off " + n.name);
        g.state.commit("ResidentKilled", city.me, n.id, DevCity.CITY, 0, n.name + " finished while down");
        city.contracts.died(n, city.me);
        var org = city.roles.org(n.id);
        if (org != null && org.leader == n.id) city.roles.succession(org, n.name + " was killed");
        return null;
    }

    public void update(float dt) {
        if (guardedUntil >= 0 && g.time >= guardedUntil) { guardedUntil = -1; city.law.backToCell(); city.say("The guards walk you back to your cell."); }
        for (var e : new ArrayList<>(downed.entrySet())) {
            Npc n = g.actor(e.getKey()) instanceof Npc x ? x : null;
            if (n == null) { downed.remove(e.getKey()); continue; }
            if (n.alive) { downed.remove(e.getKey()); fatal.remove(e.getKey()); pressed.remove(e.getKey()); continue; }
            if (g.time - pressed.getOrDefault(n.id, -99.0) < .5) { downed.put(n.id, e.getValue() + dt); continue; }
            // the downed window: a medic on the way holds it open; past it, an authored resident is taken in
            // and recovers (their story needs them), anyone else dies of their wounds where they lie
            boolean helpComing = city.ems.coming(n.id) || city.tasks.active != null && city.tasks.active.def.id().equals("aid_call") && city.tasks.active.target == n.id;
            if (g.time - e.getValue() > (helpComing ? LONG_WINDOW : WINDOW) && !protectedResident(n)) {
                downed.remove(e.getKey());
                dead.add(n.id);
                if (g.objects.get(n.corpse) instanceof rpg.objects.Corpse c) c.name = n.name + " (dead)";
                g.state.commit("ResidentDied", 0, n.id, DevCity.CITY, 0, n.name + " died of their wounds");
                city.contracts.died(n, 0);
                var org = city.roles.org(n.id);
                if (org != null && org.leader == n.id) city.roles.succession(org, n.name + " died");
                continue;
            }
            if (g.time - e.getValue() > LONG_WINDOW) {
                // taken in: recovered at the hospital (unique residents are not lost or duplicated)
                downed.remove(e.getKey()); fatal.remove(e.getKey());
                float[] bed = DevCity.place("hospital").point("bed" + (1 + (int) (n.id % 4)));
                g.ai.recoverDowned(n, bed[0], DevCity.FLOOR, bed[1 + 1]);
                city.adversaries.recovered(n);
                hospitalised++;
                g.state.commit("ResidentHospitalised", 0, n.id, DevCity.CITY, 0, n.name + " recovered at the hospital");
            }
        }
    }
    /** An EMS crew member treats a downed resident in reach (not one the player is answering, one past saving, or under fire); a suspect's case waits on them. */
    public boolean assistNearby(Npc medic) {
        if (!city.ems.onCrew(medic)) return false;
        for (long id : downed.keySet()) {
            if (!(g.actor(id) instanceof Npc patient) || patient.alive || fatal.contains(id) || patient.distTo(medic)>2.5f || hot(patient)
                    || !g.vox.sight(medic.x,medic.eyeY(),medic.z,patient.x,patient.y+0.45f,patient.z)) continue;
            if (city.tasks.active!=null && city.tasks.active.def.id().equals("aid_call") && city.tasks.active.target==id) continue;
            var clinic=city.stores.get("clinic");
            if (clinic==null || !city.stores.take(clinic,"trauma_kit",1)) return false;
            treat(patient,medic);
            return true;
        }
        return false;
    }
    /** How far back a medic waits from a patient while the scene is unsafe (m). */
    static final float STAGE = 25;
    /** Shots fired near the patient in the last 20 s: not yet safe to go in. */
    boolean hot(Npc patient) {
        if(city.firearms!=null && city.firearms.shotsNear(patient.x,patient.z,30,20)>0) return true;
        // Dispatch shares the last confirmed location, never the hidden position of a fugitive.
        if(city.enforcement==null) return false;
        for(var incident:city.enforcement.incidents.values()) {
            if(incident.stars<2 || incident.lastContact<0 || !incident.hadContact) continue;
            double age=g.time-incident.lastContact;
            boolean danger=switch(incident.pursuit) {
                case PURSUING -> age<20;
                case SEARCHING, CONTAINMENT -> age<12;
                default -> false;
            };
            if(danger && age>=0 && Math.hypot(incident.lastX-patient.x,incident.lastZ-patient.z)<STAGE) return true;
        }
        return false;
    }
    /** Whether a prisoner is in their guarded hospital stay (custody holds; they are not in the cell block meanwhile). */
    public boolean guarded() { return guardedUntil >= 0; }
    /** Custody ended while the player was still in the guarded hospital recovery window. */
    public void custodyReleased() { guardedUntil = -1; }
    /** Whether an EMS crew member is out on a scene (their routine yields to it). */
    public boolean medicBusy(Npc n) { return city.ems.out(n); }
    String nearest(Npc n) { var p = DevCity.placeAt(n.x, n.z); return p == null ? "the street" : p.name; }

    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> d = new LinkedHashMap<>(); downed.forEach((k, v) -> d.put(String.valueOf(k), g.time - v));
        m.put("downed", d); m.put("dead", new ArrayList<>(dead)); m.put("processed", new ArrayList<>(processedDeaths));
        m.put("stats", List.of(deaths, treated, hospitalised, finished));
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        downed.clear(); dead.clear(); processedDeaths.clear();
        ((Map<String, Object>) m.getOrDefault("downed", Map.of())).forEach((k, v) -> downed.put(Long.parseLong(k), g.time - ((Number) v).doubleValue()));
        for (Object o : (List<Object>) m.getOrDefault("dead", List.of())) dead.add(((Number) o).longValue());
        for (Object o : (List<Object>) m.getOrDefault("processed", List.of())) processedDeaths.add(((Number) o).longValue());
        List<Object> st = (List<Object>) m.getOrDefault("stats", List.of(0, 0, 0, 0));
        deaths = ((Number) st.get(0)).longValue(); treated = ((Number) st.get(1)).longValue(); hospitalised = ((Number) st.get(2)).longValue(); finished = ((Number) st.get(3)).longValue();
    }
}
