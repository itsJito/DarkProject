package rpg.law;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Chat;
import rpg.Ids;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Memory;
import rpg.ai.Npc;
import rpg.interact.Result;
import rpg.interact.WorldObject;
import rpg.item.ItemStack;
import rpg.item.Items;
import rpg.ui.Dialog;
import rpg.world.Places;

/**
 * Crime and law (3.8 invariant 3). A crime is committed as an event; only NPCs that actually see it at that
 * moment gain evidence; nothing changes in law until a witness travels to a officer of the jurisdiction where it
 * happened and reports it - then, and only then, that jurisdiction's bounty rises. Stop the witness and there is no
 * bounty, though the theft still happened.
 *
 * Each jurisdiction keeps its own books (gamefixes): a bounty in one does not follow you over the border, and every report
 * adds to that jurisdiction's total by the crime's severity (see {@link #charge}), with no ceiling.
 * The police goes after a bounty above $21, or any bounty of someone who walks up to them (a petty one is a fine asked
 * for face to face, never fought over); at the lockdown bounty the
 * town shuts its shops and the police attacks on sight; the police pursue the rest.
 */
public final class Law {
    private final Rpg g;
    /** jurisdiction -> offender -> bounty. */
    private final Map<String, Map<Long, Integer>> bounties = new HashMap<>();
    public final List<String> reportsLog = new ArrayList<>();
    private final Map<Long, Double> haltedAt = new HashMap<>();
    private final Set<Long> resisting = new HashSet<>();
    private final Set<String> defiance=new HashSet<>();
    private static String defianceKey(long actor,String jurisdiction){return actor+":"+jurisdiction;}
    public boolean refusesPeace(long actor,String jurisdiction){return defiance.contains(defianceKey(actor,jurisdiction));}
    private record Assault(long offender, long victim) {}
    private final Map<Assault, Double> assaultAt = new HashMap<>();
    /** When each offender was last arrested (game time): every grievance of the law's from before it is settled by the sentence. */
    private final Map<Long, Double> settledAt = new HashMap<>();
    public long crimes, witnessed, reports, rejectedReports, arrests;
    private double sentenceUntil = -1;
    private String sentenceJurisdiction = "";
    private int jailAdmissions;
    private int sentenceBounty;
    private record RoofKey(long actor,String jurisdiction) {}
    private static final class RoofWarning { long guard; double at,lastSeen,nextCharge; }
    private final Map<RoofKey,RoofWarning> roofWarnings=new HashMap<>();
    private double roofCheck;
    public boolean onRoof(Actor actor) {
        return actor!=null && actor.alive && actor.grounded && g.vox.block((int)Math.floor(actor.x),(int)Math.floor(actor.y-0.08f),(int)Math.floor(actor.z))==rpg.world.Blocks.ROOF;
    }
    public Actor roofTarget(Npc guard) {
        for(var entry:roofWarnings.entrySet())if(entry.getValue().guard==guard.id && g.time-entry.getValue().lastSeen<1 && g.time<entry.getValue().at+8) {
            Actor actor=g.actor(entry.getKey().actor);if(onRoof(actor))return actor;
        }
        return null;
    }
    private void roofs() {
        if(g.time<roofCheck)return;roofCheck=g.time+0.5;
        roofWarnings.entrySet().removeIf(entry->g.time-entry.getValue().lastSeen>20);
        for(Actor actor:g.actors())if(actor.domain==astratto.ai.AgentDomain.HUMAN && onRoof(actor) && !inCustody(actor)) {
            String jur=Places.jurisdiction(actor.x,actor.z);if(Places.OUTSIDE.equals(jur))continue;
            Npc observer=null;float nearest=25;
            for(Npc guard:g.npcs)if(guard.alive && guard.loaded && (guard.role==Npc.Role.GUARD || guard.role==Npc.Role.OFFICER) && guard.homeJurisdiction.equals(jur) && guard.distTo(actor)<nearest && g.ai.canSee(guard,actor)) {observer=guard;nearest=guard.distTo(actor);}
            if(observer==null)continue;
            RoofKey key=new RoofKey(actor.id,jur);RoofWarning warning=roofWarnings.get(key);
            if(warning==null) {
                warning=new RoofWarning();warning.at=g.time;warning.guard=observer.id;warning.nextCharge=g.time+8;roofWarnings.put(key,warning);
                g.ai.say(observer,"Get down from that roof. This is your warning!");observer.nextThink=0;
                g.state.commit("RoofWarning",observer.id,actor.id,jur,0,"eight seconds to leave the roof");
            }
            warning.lastSeen=g.time;
            if(g.time>=warning.nextCharge) {warning.nextCharge=g.time+30;crime(actor,"TRESPASS",0,5,null,0);}
        }
    }
    public int jailAdmissions() { return jailAdmissions; }
    public double sentenceRemaining() { return Math.max(0, sentenceUntil - g.state.minutes); }
    public String sentenceJurisdiction() { return sentenceJurisdiction; }

    /** Clock-driven custody; sleeping on a cell slab uses the same release path. */
    public void update() {
        roofs(); quits();
        // A fine's unanswered conversation expires even if a doorway prevents the officer catching up.
        for(var entry:new java.util.ArrayList<>(haltedAt.entrySet()))if(g.time-entry.getValue()>10) {
            Actor offender=g.actor(entry.getKey());
            if(offender==null || !offender.alive){haltedAt.remove(entry.getKey());continue;}
            for(Npc officer:g.npcs)if(officer.alive && officer.fightTarget==offender.id
                    && (officer.role==Npc.Role.GUARD || officer.role==Npc.Role.OFFICER)
                    && petty(offender.id,officer.homeJurisdiction) && !resisting(offender.id,officer.homeJurisdiction)
                    && !(officer.cs.lastAttacker==offender.id && g.time-officer.cs.lastHurt<12)) {
                declineFine(offender,officer);break;
            }
        }
        borders();
        homicide.update();
        // (the player's own custody is dark.law.CityLaw's: active-time sentences, the common area, the hatch)
        for (Npc npc : g.npcs) if (npc.arrestedUntil >= 0 && (!npc.alive || g.state.minutes >= npc.arrestedUntil)) {
            String jurisdiction = npc.arrestJurisdiction.isEmpty() ? Places.jurisdiction(npc.x, npc.z) : npc.arrestJurisdiction;
            npc.arrestedUntil = -1; npc.arrestJurisdiction = "";
            g.city.wardrobe.releaseResident(npc);
            returnPossessions(npc);
            var cell = rpg.world.Jails.forJurisdiction(jurisdiction);
            if (npc.alive && cell != null) {
                g.teleport(npc, cell.releaseX(), rpg.world.Ground.at(cell.releaseX(), cell.releaseZ()), cell.releaseZ());
                npc.goal = rpg.ai.Brain.Goal.IDLE; npc.nextThink = 0;
            }
            openEmptyCell(jurisdiction);
        }
    }
    private void openEmptyCell(String jurisdiction) {
        if (inCustody(g.player) && sentenceJurisdiction.equals(jurisdiction)) return;
        for (Npc npc : g.npcs) if (npc.alive && npc.arrestedUntil > g.state.minutes && npc.arrestJurisdiction.equals(jurisdiction)) return;
        var door = g.objects.jailDoor(jurisdiction);
        if (door != null) { door.relock=false; door.autoOpened=false; door.setLocked(g, false); door.setOpen(g, true, g.player, g.state.newRequestId()); }
    }
    public void sleepThroughSentence() {
        if (!inCustody(g.player)) return;
        g.city.law.restInCell();
    }
    /** (DarkProject) The player's sentence ends (DevCity's discharge): possessions back, the cell open, released. */
    public void dischargePlayer() { releasePlayer(); }
    /** (DarkProject) Custody for the player in game minutes (DevCity holds it open while the active-time sentence runs). */
    public void holdPlayer(String jurisdiction) { sentenceUntil = g.state.minutes + 1e9; sentenceJurisdiction = jurisdiction; }
    /** (DarkProject) Custody left without discharge (a valid escape): no inherited jailbreak bounty; the city opens its case. */
    public void escapedPlayer() { sentenceUntil = -1; sentenceJurisdiction = ""; sentenceBounty = 0; }
    /** (DarkProject) Settles the player's standing in a jurisdiction (a fine paid). */
    public void settleCase(Actor a, String jur) { settle(a, jur); }
    /** (DarkProject) Possessions held at an arrest handed back to whoever was held. */
    public void returnHeld(Actor a) { returnPossessions(a); }
    private void releasePlayer() {
        var cell = rpg.world.Jails.forJurisdiction(sentenceJurisdiction);
        sentenceUntil = -1;
        sentenceBounty = 0;
        returnPossessions(g.player);
        openEmptyCell(sentenceJurisdiction);
        if (cell != null) { g.player.poseReset = true; var door=g.objects.jailDoor(cell.jurisdiction()); if(door!=null && door.locked)g.teleport(g.player,cell.releaseX(),rpg.world.Ground.at(cell.releaseX(), cell.releaseZ()),cell.releaseZ()); }
        clearSlate(g.player);
        g.chat.add("Your sentence is served. You are free to leave.", Chat.Kind.CRIME);
        g.state.commit("SentenceServed", g.player.id, 0, sentenceJurisdiction, 0, "admission " + jailAdmissions);
        sentenceJurisdiction = "";
    }


    /**
     * (0.2.2, gamefixes) A served sentence is a clean slate, as far as blows go: every townsperson who was fighting,
     * hunting, watching or fleeing the released prisoner stands down, and the blows they took from them are answered.
     * What they remember of the crime stays (gossip, opinion); only the outlaws, and a police force with a bounty still
     * standing elsewhere, keep after them.
     */
    private void clearSlate(Actor a) {
        for (Npc n : g.npcs) {
            if (!n.alive || n.hostileToPlayer) continue;
            if ((n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER) && bounty(a.id, n.homeJurisdiction) > 0) continue;
            boolean involved = n.fightTarget == a.id || n.cs.lastAttacker == a.id || n.watchTarget == a.id || n.fearOf == a.id
                    || n.hunt != null && n.hunt.target == a.id || n.investigation != null && n.investigation.subject == a.id;
            var known = n.aware.get(a.id);
            if (known != null) { known.level = 0; known.settledAt = g.time; }
            if (!involved) continue;
            if (n.fightTarget == a.id) n.fightTarget = 0;
            if (n.cs.lastAttacker == a.id) n.cs.lastAttacker = 0;
            if (n.watchTarget == a.id) n.watchTarget = 0;
            if (n.fearOf == a.id) n.fearOf = 0;
            if (n.hunt != null && n.hunt.target == a.id) n.hunt = null;
            if (n.investigation != null && n.investigation.subject == a.id) n.investigation = null;
            n.cs.cancel(); n.cs.blocking = false; n.cs.draw = 0;
            n.goal = rpg.ai.Brain.Goal.IDLE; n.hasGoalPos = false; n.nextThink = 0;
            if (n.loaded) g.ai.desire(n, rpg.ai.AiSystem.A_IDLE);
        }
        settledAt.put(a.id, g.time);
        // a settled case ends its sprees: what they do next is a new matter, not more of the one just closed
        sprees.keySet().removeIf(k -> k.culprit() == a.id);
        g.state.commit("SlateCleared", a.id, 0, sentenceJurisdiction, 0, "released: residents stand down");
    }

    /** Close this jurisdiction's cases and cancel its force's outstanding attacks; personal memories remain. */
    private void settle(Actor a, String jur) {
        settledAt.put(a.id, g.time);
        // (0.4.9) a settled case ends its quarrels: who swung first in them no longer decides a fresh one
        assaultAt.keySet().removeIf(k -> k.offender() == a.id || k.victim() == a.id);
        swingAt.keySet().removeIf(k -> k.offender() == a.id || k.victim() == a.id); noQuarrels(a.id);
        // and its sprees: what they do next is a new matter, not more of the one just closed
        sprees.keySet().removeIf(k -> k.culprit() == a.id);
        a.cs.cancel(); a.cs.blocking = false; a.cs.draw = 0;
        if (a == g.player) g.controller.cancelHandInput();
        if (bounties.containsKey(jur)) bounties.get(jur).remove(a.id);
        charges.remove(new Key(a.id, jur));
        confronted.remove(new Key(a.id, jur)); fineAsked.remove(new Key(a.id, jur)); fineAskedAt.remove(new Key(a.id, jur));
        resisting.remove(a.id); haltedAt.remove(a.id);defiance.remove(defianceKey(a.id,jur));
        if(a==g.player){reminder="";if(g.ui!=null && g.ui.open()!=null && g.ui.open().standoff)g.ui.closeDialog();}
        Set<Actor> stoodDown = new HashSet<>();
        stoodDown.add(a);
        for (Npc n : g.npcs) {
            for (Memory m : n.memories) if (m.crime() && m.subject == a.id && jur.equals(m.jurisdiction)) {
                m.reported = true; m.settled = true;
                if(m.eventId!=0)reportedCrimes.add(m.eventId);else reportedLegacy.add(m.legacyIncidentKey());
            }
            if ((n.role != Npc.Role.GUARD && n.role != Npc.Role.OFFICER) || !jur.equals(n.homeJurisdiction)) continue;
            // (gamefixes: after a lie that landed, the whole watch still came after the player) the matter is closed for
            // every officer, not just those on it: what they know of where the player is stays known, marked looked into,
            // so the player standing among them is not a fresh mystery to go and see about
            var known = n.aware.computeIfAbsent(a.id, id -> new rpg.ai.Stealth.Aware());
            known.settledAt = g.time;
            known.bloodQuestionUntil = -99;
            known.bloodQuestionAgain = g.time + 90;
            known.bloodSeen = a.bloodied;
            if (n.investigation != null && n.investigation.subject == a.id) { n.investigation = null; if (n.goal == rpg.ai.Brain.Goal.INVESTIGATE) { n.goal = rpg.ai.Brain.Goal.IDLE; n.nextThink = 0; } }
            boolean involved = n.fightTarget == a.id || n.cs.lastAttacker == a.id || n.watchTarget == a.id
                    || n.hunt != null && n.hunt.target == a.id || n.investigation != null && n.investigation.subject == a.id;
            involved |= n.goal == rpg.ai.Brain.Goal.FIGHT && n.fightTarget == 0 && n.cs.lastAttacker == 0;
            if (!involved) continue;
            stoodDown.add(n);
            n.fightTarget = 0; n.cs.lastAttacker = 0; n.cs.cancel(); n.cs.blocking = false; n.cs.draw = 0;
            n.hunt = null; n.investigation = null; n.watchTarget = 0;
            n.goal = rpg.ai.Brain.Goal.IDLE; n.hasGoalPos = false; n.nextThink = 0;
            if (n.alive && n.loaded) g.ai.desire(n, rpg.ai.AiSystem.A_IDLE);
        }
        g.combat.landProjectiles(stoodDown::contains);
    }
    /** Crime events already reported: a second witness of the same crime adds testimony, not a second bounty. */
    private final Set<Long> reportedCrimes = new HashSet<>();
    /** When each victim's scene was last searched on a report (by victim id), and how long that holds (s). */
    private final java.util.Map<Long, Double> scenesSearched = new java.util.HashMap<>();
    private static final double SCENE_SEARCHED = 600;
    private final Set<String> reportedLegacy = new HashSet<>();

    /** A pending eyewitness is actionable only until this incident reaches the police. */
    public boolean awaitingReport(Memory memory) {
        return memory.pendingReport() && !(memory.eventId == 0 ? reportedLegacy.contains(memory.legacyIncidentKey()) : reportedCrimes.contains(memory.eventId));
    }

    /** (0.3.9) The murder cases the policees are working (and those closed or gone cold). */
    public final Homicide homicide;
    public Law(Rpg g) { this.g = g; this.homicide = new Homicide(g, this); }
    /** Offenders who have walked up to the police of a jurisdiction while wanted there: that watch acts on any bounty. */
    private record Key(long offender, String jurisdiction) {}
    /**
     * (0.4.6, gamefixes: officers said only "there is an accusation against you") what each bounty is for: every charge put
     * on it, as an officer would read it out - "the killing of Garth at the mill", "breaking out of the city jail" -
     * kept with the bounty and cleared with it.
     */
    private final Map<Key, List<String>> charges = new HashMap<>();
    /** Adds a charge to an offender's record in a jurisdiction (the same charge twice is said once, with a count). */
    public void addCharge(long offender, String jur, String what) {
        if (what == null || what.isBlank()) return;
        charges.computeIfAbsent(new Key(offender, jur), k -> new ArrayList<>()).add(what);
    }
    /** The charges on an offender's record in a jurisdiction, read out: "a, b and c" (repeats counted), or "" for none. */
    public String chargesRead(long offender, String jur) {
        List<String> l = charges.get(new Key(offender, jur));
        if (l == null || l.isEmpty()) return "";
        java.util.LinkedHashMap<String, Integer> n = new java.util.LinkedHashMap<>();
        for (String c : l) n.merge(c, 1, Integer::sum);
        List<String> parts = new ArrayList<>();
        for (var e : n.entrySet()) parts.add(e.getValue() > 1 ? e.getKey() + " (" + e.getValue() + " times)" : e.getKey());
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
    }
    /** A crime as a charge: what was done, to whom, where ("theft from Fred at Fred's Fine Axes"). */
    String chargeOf(String kind, long victim, float x, float z) {
        String what = switch (kind) {
            case "THEFT" -> "theft"; case "ASSAULT" -> "assault"; case "MURDER" -> "the killing"; case "LOCKPICKING" -> "picking a lock";
            case "VANDALISM" -> "vandalism"; case "TRESPASS" -> "trespassing"; case "ARSON" -> "arson"; case "LIVESTOCK" -> "stealing livestock";
            case "DISORDERLY" -> "disorderly conduct"; case "BRIBERY" -> "attempted bribery"; default -> crimeWord(kind);
        };
        String who = victim == 0 || g.actor(victim) == null ? "" : switch (kind) {
            case "THEFT", "LIVESTOCK" -> " from " + g.nameOf(victim); case "LOCKPICKING", "TRESPASS" -> " on " + g.nameOf(victim) + "'s property";
            case "ASSAULT", "MURDER" -> " of " + g.nameOf(victim); default -> " against " + g.nameOf(victim);
        };
        String where = placeAt(x, z);
        return what + who + (where.isEmpty() ? "" : " at " + where);
    }
    /** The name of the building or place at a point (one of the city's places, not a home), or "". */
    private static String placeAt(float x, float z) {
        if (!Float.isFinite(x)) return "";
        var pl = dark.world.DevCity.placeAt(x, z);
        return pl == null || pl.use == dark.world.DevCity.Use.APARTMENTS ? "" : pl.name;
    }
    private final Set<Key> confronted = new HashSet<>();
    /** The jurisdiction the player was last in, for the reminder on crossing into one where they are wanted. */
    private String lastJurisdiction = "";
    public String reminder = "";

    /** Whether the police of a jurisdiction goes after an offender: a bounty above the pursuit line, or any once they came to the police. */
    public boolean pursued(long offender, String jurisdiction) {
        int b = bounty(offender, jurisdiction);
        return b > g.cfg.pursuitBounty || b > 0 && confronted.contains(new Key(offender, jurisdiction));
    }
    /**
     * A petty bounty (gamefixes: the police attacked over $10): at or under the pursuit line the police does not hunt
     * or strike - an officer who sees the offender close by walks up and asks for the fine. Told no, it goes on the books
     * and they're left alone; told no twice, they're nicked (CityLaw.refuseFine).
     */
    public boolean petty(long offender, String jurisdiction) { int b = bounty(offender, jurisdiction); return b > 0 && b <= g.cfg.pursuitBounty; }
    static final double FINE_GRACE = 240;
    /** The fine last asked for in each place (its amount then) and when: the same fine is not asked again in the grace. */
    private final Map<Key, int[]> fineAsked = new HashMap<>();
    private final Map<Key, Double> fineAskedAt = new HashMap<>();
    /** Whether an officer who sees a petty offender this close should go and ask for the fine now. */
    public boolean fineDue(Npc officer, Actor offender) {
        return petty(offender.id, officer.homeJurisdiction) && officer.distTo(offender) <= 9;
    }
    /** A town in lockdown (gamefixes): the player is in it with a bounty this high - shops shut, the police attacks on sight. */
    public boolean lockdown(String jurisdiction) {
        return !Places.OUTSIDE.equals(jurisdiction) && jurisdiction.equals(Places.jurisdiction(g.player.x, g.player.z)) && bounty(g.player.id, jurisdiction) >= g.cfg.lockdownBounty;
    }
    /** How near the police must be to speak to someone: horizontally, and up or down. */
    public static final float SPEECH_REACH = 2.6f, SPEECH_RISE = 1.4f;
    /**
     * (0.3.5) Whether an officer is close enough to put something to a person's face: within {@link #SPEECH_REACH} on the
     * ground, on the same level within {@link #SPEECH_RISE}, and with a clear line from eye to eye.
     */
    public boolean withinSpeech(Npc officer, Actor a) {
        return officer.distTo(a) <= SPEECH_REACH && Math.abs(a.y - officer.y) <= SPEECH_RISE
                && g.vox.sight(officer.x, officer.eyeY(), officer.z, a.x, a.eyeY(), a.z);
    }

    /** The wanted player speaks to the police: whatever the bounty, the officer acts on it now. */
    public void confront(Npc officer, Actor offender) {
        confronted.add(new Key(offender.id, officer.homeJurisdiction));
        haltedAt.remove(offender.id);
        officer.fightTarget = offender.id; officer.goal = rpg.ai.Brain.Goal.FIGHT; officer.nextThink = 0;
        halt(officer, offender);
    }

    /** What a reported crime adds to the case against its culprit: DevCity's fictional local law (dark.law.CityLaw). */
    int charge(Memory m) {
        // a fine-only offence's charge is its fine in dollars; a custody offence's is a severity above the fine range,
        // so the pursuit rules tell the two apart
        return charge(m.kind);
    }
    private int charge(String kind) { return g.city.law.charge(kind); }
    /** The bounty a murder carries, by who was killed. */
    private static int murderCharge(Actor victim) {
        if (victim instanceof Npc n) {
            if (n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER) return 500;
        }
        return 400;
    }

    /** Crossing into a jurisdiction where the player is wanted brings up a reminder of the amount. */
    private void borders() {
        String here = Places.jurisdiction(g.player.x, g.player.z);
        if (here.equals(lastJurisdiction)) return;
        lastJurisdiction = here;
        int b = Places.OUTSIDE.equals(here) ? 0 : bounty(g.player.id, here);
        if (b <= 0 || !g.player.alive) return;
        reminder = here + (lockdown(here) ? " is in lockdown. " : ": ") + "you are wanted for $" + b + ".";
        g.state.commit("BountyReminder", g.player.id, 0, here, 0, reminder);
    }

    public int bounty(long offender, String jurisdiction) {
        Map<Long, Integer> m = bounties.get(jurisdiction);
        return m == null ? 0 : m.getOrDefault(offender, 0);
    }
    public boolean wantedAnywhere(long offender) { for (var m : bounties.values()) if (m.getOrDefault(offender, 0) > 0) return true; return false; }
    public Map<String, Map<Long, Integer>> all() { return bounties; }
    /** Developer changes close existing case state before replacing its amount, scoped to one jurisdiction. */
    public boolean setBounty(Actor actor,String jurisdiction,int amount){
        if(amount<0 || !java.util.List.of(dark.world.DevCity.CITY,dark.world.DevCity.TOWN).contains(jurisdiction))return false;
        settle(actor,jurisdiction);
        if(amount>0)bounties.computeIfAbsent(jurisdiction,k->new HashMap<>()).put(actor.id,amount);
        g.state.commit("BountySet",actor.id,0,jurisdiction,0,Integer.toString(amount));return true;
    }


    // ------------------------------------------------------------------ crimes and witnesses
    public void theft(Actor thief, long owner, ItemStack stolen, WorldObject where, long cause) {
        crime(thief, "THEFT", owner, stolen.value(), where, cause);
    }

    /** Whether a victim of the player's is innocent: not an outlaw, not hostile, not someone who struck them in the last moments. */
    private boolean innocent(long victim) {
        Actor v = g.actor(victim);
        if (v == null) return victim != 0;
        if (v instanceof Npc n && (n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG || n.hostileToPlayer)) return false;
        if (v instanceof rpg.animal.Animal an && !an.species.domestic) return false;
        if (g.player.cs.lastAttacker == victim && g.time - g.player.cs.lastHurt < 15) return false;   // self-defence
        return true;
    }

    /** A crime happens: committed as a fact; whoever sees it now remembers it. Returns how many saw it. */
    public int crime(Actor culprit, String kind, long victim, int value, WorldObject where, long cause) {
        return crime(culprit, kind, victim, value, where, cause, null);
    }

    /** An offence an officer saw (or took fire from) with their own eyes: the officer is its direct witness. */
    public int witnessedBy(Npc officer, Actor culprit, String kind, long victim, int value) {
        return crime(culprit, kind, victim, value, null, g.state.newRequestId(), officer);
    }
    /** Uses the officer's current weapon observation, already verified by the warning system. */
    public void witnessedBrandishing(Npc officer, long victim, long cause) {
        if (!g.notarget() && officer.alive && officer.loaded && officer.watch())
            crime(g.player, "BRANDISHING", victim, 0, null, cause, officer);
    }

    /** A fresh, directly observed offence, distinct from the incident under investigation. */
    public void witnessedObstruction(Npc officer, long incident) {
        if (!g.notarget() && officer.watch() && g.ai.canSee(officer, g.player))
            crime(g.player, "OBSTRUCTION", officer.id, 0, null, incident, officer);
    }

    private int crime(Actor culprit, String kind, long victim, int value, WorldObject where, long cause, Npc directWitness) {
        // an officer or a soldier at work is not a vandal or a trespasser: a stray round through a shop window, a door forced on
        // a sweep, a yard entered after a suspect (an officer whose missed shots were booked as vandalism was named a suspect
        // and shot by his own side)
        if (culprit instanceof Npc on && (on.watch() || on.soldier) && (kind.equals("VANDALISM") || kind.equals("TRESPASS") || kind.equals("LOCKPICKING"))) return 0;
        // the door and then the box behind it: one break-in, one charge. Whoever sees the second bit still saw it
        double[] in0 = kind.equals("LOCKPICKING") ? sprees.get(new Spree(culprit.id, kind, where != null ? where.jurisdiction() : Places.jurisdiction(culprit.x, culprit.z))) : null;
        boolean sameJob = in0 != null && in0[2] == victim && g.time - in0[1] < BREAK_IN && (where == null || in0[3] != where.id);   // the same lock twice is him doing it twice
        if (kind.equals("ROBBERY") || kind.equals("BRANDISHING")) started(culprit, g.actor(victim));
        if (g.scripted && !sameJob) System.out.printf("      [crime] %s by %s against %s at (%.1f, %.1f), t %.1f%n", kind, culprit.name, g.nameOf(victim), culprit.x, culprit.z, g.time);
        if (!sameJob) crimes++;
        rememberName(culprit);if(g.actor(victim)!=null)rememberName(g.actor(victim));
        String jur = where != null ? where.jurisdiction() : Places.jurisdiction(culprit.x, culprit.z);
        double[] spree = SPREE_KINDS.contains(kind) ? sprees.get(new Spree(culprit.id, kind, jur)) : null;
        boolean repeat = sameJob || spree != null && g.time - spree[1] < SPREE_WINDOW;
        // (DarkProject) the Social Profile weighs the act whether or not anyone saw it (dark.social.Profile)
        if (culprit == g.player && !repeat) g.city.profile.crime(kind, innocent(victim), victim, kind.toLowerCase() + " against " + g.nameOf(victim));
        if (culprit instanceof Npc offender && g.player.alive && g.ai.canSee(offender, g.player) && offender.distTo(g.player) < 25) g.city.law.playerSaw(offender);
        var ev = g.state.commit(sameJob ? "CrimeContinued" : "CrimeCommitted", culprit.id, victim, jur, cause, kind + " value=" + value);
        // (0.3.4, gamefixes: a 200 dollars bounty for vandalism) one rampage is one offence: every pane of a window and every
        // lock forced in the same burst of damage joins the first act's incident, so witnesses remember and report it once
        // and the police charges the scheduled amount once, not ten dollars a shard
        long incident = repeat ? (long) spree[0] : ev.id();
        if (repeat) { spree[1] = g.time; if (sameJob && where != null) spree[3] = where.id; }
        else if (SPREE_KINDS.contains(kind)) sprees.put(new Spree(culprit.id, kind, jur), new double[]{ev.id(), g.time, victim, where == null ? 0 : where.id});
        // (DarkProject) every offence is an incident on record (private truth); nobody knows of it until it is reported
        var in = g.city.enforcement.incident(incident, kind, culprit, where != null ? where.x : culprit.x, where != null ? where.z : culprit.z);
        // the person it was done to (a recovered round, a call record and blood are read against them)
        if(in!=null && (kind.equals("DEALING") || kind.equals("POSSESSION"))) in.commodityFine=value;
        if (in != null && in.victim == 0 && g.actor(victim) instanceof rpg.ai.Npc) in.victim = victim;
        List<Npc> seen = g.ai.witnesses(culprit);
        if(kind.equals("DEALING")) seen.removeIf(w->w.id==victim || g.city.narcotics.watching(w.id));
        if(kind.equals("POSSESSION")) seen.removeIf(w -> w.distTo(culprit)>8);
        Actor affected=g.actor(victim);
        if (!repeat) g.city.contracts.wronged(culprit, victim, kind, incident, seen);
        // (the one it was done to, with the culprit in sight, knows it was done: a gun pointed at them is no glimpse)
        seen.removeIf(w -> w != affected && (g.ai.stealth.exposure(w,culprit)<=0 || (where!=null
                // (0.5.0) the place itself, or the culprit at it: a hand in a stall is seen in the thief standing there,
                // though the stall's own counter hides the spot the goods were taken from
                ? !g.vox.sightCell(w.x,w.eyeY(),w.z,(int)Math.floor(where.x),(int)Math.floor(where.y),(int)Math.floor(where.z))
                  && !(Math.hypot(culprit.x-where.x,culprit.z-where.z)<2.5 && g.vox.sight(w.x,w.eyeY(),w.z,culprit.x,culprit.chestY(),culprit.z))
                : affected!=null && affected!=culprit && !g.vox.sight(w.x,w.eyeY(),w.z,affected.x,affected.chestY(),affected.z))));
        // (0.3.0, gamefixes: a combat crime is only credibly linked by someone who saw the attack itself) for violence, an
        // eyewitness must have had the blow in view - the culprit plainly seen, the victim before their eyes - not merely
        // have glimpsed the culprit about; everyone else near enough forms an opinion on what they saw and heard after
        boolean violent = kind.equals("ASSAULT") || kind.equals("MURDER") || kind.equals("DISORDERLY");
        if (violent && affected != null && affected != culprit) seen.removeIf(w -> !sawBlow(w, culprit, affected));
        // under Disguise Self, the witnesses saw a stranger: the crime is known, the culprit is not (no bounty comes of it)
        long who = culprit.id;
        if (violent && affected != null && affected != culprit && who != 0) circumstantial(culprit, affected, kind, victim, jur, ev.id(), seen);
        // under Friends, a friend saw nothing they will tell
        seen.removeIf(w -> w.friendUntil > g.time && culprit == g.player);
        if (directWitness != null && !seen.contains(directWitness)) seen.add(directWitness);
        for (Npc w : seen) {
            w.remember(new Memory(kind, who, victim, jur, g.state.minutes, 1f, "witnessed", incident, value, kind.toLowerCase() + " at " + (where == null ? "?" : where.name) + (who == 0 ? " (by a stranger)" : "")), Npc.MEMORIES);
            w.memories.get(w.memories.size()-1).witness=w.id;
            // (0.3.5) and what they took in of the culprit, from where they stood
            Memory account = w.memories.get(w.memories.size()-1);
            if (account.evidence == null && account.kind.equals(kind)) account.evidence = Evidence.observe(g, w, culprit, victim, kind);
            g.state.commit("CrimeWitnessed", w.id, culprit.id, jur, ev.id(), kind + " seen by " + w.name);
            witnessed++;
            String force = "the police";
            String protest=kind.equals("VANDALISM") ? switch(w.role) {
                case GUARD,OFFICER -> "Stop damaging that property! That's a report.";
                case MERCHANT,TRADESPERSON,WORKER -> "That took work to make! You'll pay for the damage.";
                case THIEF,MUGGER,THUG -> "Keep that noise away from me.";
                default -> "Leave that alone! Someone call " + force + ".";
            } : g.city != null && g.city.roles.crew(w.id) != null ? w.fightTarget != 0 || rpg.ai.Squads.busy(g, w) || g.city.firearms.shotsNear(w.x, w.z, 45, 12) > 0 || g.city.apprehension.surrendered(w.id) ? null : new String[]{"I didn't see nothing.", "Not our problem. Walk."}[(int) Math.floorMod(w.id, 2L)]   // that lot shouting for the police would be a first
            : kind.equals("THEFT") ? "Thief!" : kind.equals("MURDER") ? "Murder!" : dark.ai.MarketWitness.trade(kind) ? dark.ai.MarketWitness.react(g,w,account) : "Police!";
            // Jim: seen somebody get hurt. How long that takes to land, and what they do then, is up to them (dark.ai.Shock)
            if (violent && affected != null && affected != culprit && g.city.alarm.shock.violence(w, culprit, affected, kind.equals("MURDER"))) continue;
            if (kind.equals("VANDALISM") && g.city != null && g.city.alarm.shock.rampage(w, culprit, incident)) continue;
            w.wantYaw=(float)Math.atan2(-(culprit.x-w.x),-(culprit.z-w.z)); if (protest!=null && w.companionOf!=culprit.id && (!repeat || w.speech == null)) g.ai.say(w,protest);   // your own mate doesn't yell for the cops, he tells you to your face (Crew)
            // (0.3.0) a start at it, then fear - or, for the police and the hard, anger
            rpg.render.Faces.startle(g, w, w.combatant() ? rpg.render.Faces.Mood.ANGRY : kind.equals("MURDER") || kind.equals("ASSAULT") ? rpg.render.Faces.Mood.AFRAID : rpg.render.Faces.Mood.DISGUSTED, 4);
            w.nextThink = 0;
            // (0.2.9, gamefixes: the guards stood by while the player was set upon) violence done before an officer of
            // the place is on the books at once - his own word is the report - whoever did it and to whomever
            // (DarkProject) in DevCity any offence an officer sees with their own eyes is a direct observation: on the books at once
            // (an officer of the neighbouring department calls it in to the one whose ground it is)
            if (who != 0 && w.watch())
                report(w, w.memories.get(w.memories.size() - 1), w);
            // violence is shouted to everyone in earshot at once (word of mouth, not a broadcast)
            // (not by the one bleeding out: he's in no state to tell the street who it was)
            if ((w != affected || w.hp > w.maxHp() * .35f) && (w.companionOf==0 || w.companionOf!=culprit.id)) g.ai.rumors.alarm(w, w.memories.get(w.memories.size() - 1));
        }
        if (kind.equals("VANDALISM") && !repeat && g.city != null) g.city.alarm.shock.crash(culprit, incident, seen);   // Jim: the ones with their backs to it have still got ears
        if (culprit == g.player) {
            if (seen.isEmpty()) g.chat.crime("unseen " + kind, "Nobody saw your " + crimeWord(kind) + " in " + jur + ".");
            else g.chat.crime("seen " + kind, names(seen) + (seen.size() == 1 ? " saw" : " all saw") + " your " + crimeWord(kind) + " in " + jur + ". If it reaches the police, a case will be opened.");
        }
        return seen.size();
    }

    private void rememberName(Actor actor){g.rememberName(actor.id,actor.name);}

    /** Property offences that run on (a smashed window is many panes): repeats within the window are the same incident. */
    private static final Set<String> SPREE_KINDS = Set.of("VANDALISM", "LOCKPICKING", "TRESPASS");
    static final double SPREE_WINDOW = 90, BREAK_IN = 300;
    private record Spree(long culprit, String kind, String jurisdiction) {}
    private final Map<Spree, double[]> sprees = new HashMap<>();

    /** Whether a watcher had the blow itself in view: the striker plainly in sight, the struck before their eyes, near enough. */
    private boolean sawBlow(Npc w, Actor culprit, Actor victim) {
        if (w.distTo(victim) > 25 || g.ai.stealth.exposure(w, culprit) < rpg.ai.Stealth.CLEAR * 0.6f) return false;
        float dx = victim.x - w.x, dz = victim.z - w.z, d = (float) Math.hypot(dx, dz);
        if (d < 2.2f) return true;
        float fx = (float) -Math.sin(w.yaw), fz = (float) -Math.cos(w.yaw);
        return (fx * dx + fz * dz) / d > -0.05f;
    }

    /**
     * Those who did not see the blow but saw what came of it - the struck or the dead with the culprit standing over them -
     * or only heard it: they form an opinion, not an account. A suspicion is remembered (lower confidence the less they
     * had to go on); it colours how they think of the culprit and what they say, and it spreads as talk, but it is never
     * evidence: it cannot be reported to the police, and no bounty comes of it.
     */
    private void circumstantial(Actor culprit, Actor victim, String kind, long victimId, String jur, long eventId, List<Npc> eyewitnesses) {
        for (Npc w : g.npcs) {
            if (w == culprit || w == victim || !w.alive || !w.loaded || eyewitnesses.contains(w) || !rpg.ai.Brain.bystander(w) || w.distTo(victim) > 22) continue;
            boolean seesAftermath = g.vox.sight(w.x, w.eyeY(), w.z, victim.x, victim.chestY(), victim.z) && culprit.distTo(victim.x, victim.z) < 6 && g.ai.canSee(w, culprit);
            boolean heard = w.distTo(victim) < 14;
            if (!seesAftermath && !heard) continue;
            float confidence = seesAftermath ? 0.45f : 0.2f;
            String detail = seesAftermath ? "didn't see the blow, but " + culprit.name + " was standing over " + victim.name : "heard a fight near " + victim.name;
            // a suspicion of an unseen culprit by sound alone does not name anyone
            if (!seesAftermath) continue;
            Memory m = new Memory(kind, culprit.id, victimId, jur, g.state.minutes, confidence, "circumstantial", eventId, 0, detail);
            m.reported = true;   // never a report: an opinion is not testimony
            w.remember(m, Npc.MEMORIES);
            g.state.commit("CrimeSuspected", w.id, culprit.id, jur, eventId, kind + " (circumstantial) by " + w.name);
            if (g.city.alarm.shock.busy(w)) continue;
            if (w.speech == null) g.ai.say(w, kind.equals("MURDER") ? "What did you do to them?" : "What's going on there?");
            w.wantYaw = (float) Math.atan2(-(culprit.x - w.x), -(culprit.z - w.z));
        }
    }

    private static String names(List<Npc> l) { StringBuilder b = new StringBuilder(); for (Npc n : l) b.append(b.length() > 0 ? ", " : "").append(n.name); return b.toString(); }

    /** Whether a blow struck by one person on another is a wrong in the law's eyes (not self-defence, an arrest, an outlaw). */
    public boolean unlawful(Actor a, Actor v) { return !lawfulForce(a, v); }

    /** Gave up, cuffed, out cold or on the floor. A second's grace, nobody pulls a punch halfway through a swing. */
    private boolean finished(Npc s) {
        var c = g.city.apprehension.cases.get(s.id);
        return s.restraint != 0 || s.wentDown && g.time - s.reactSince > 1 || c != null && c.step == dark.law.Apprehension.Step.SURRENDER && g.time - c.stepAt > 1;
    }
    private boolean lawfulForce(Actor a, Actor v) {
        if (rpg.ai.AiSystem.alliedWatch(a,v))return true;
        if (a == null || v == null || a == v || !(a == g.player || a instanceof Npc)) return true;
        // (0.3.1, gamefixes: the police let brawls run on) defending oneself is lawful against whoever started it - not a
        // licence for the one who started it once their victim hits back: an exchange of blows is judged by the first
        // (0.4.9, gamefixes: self-defence only if the player did not throw the first swing) who threw the first swing - a
        // blow that landed or one that missed - in the quarrel between these two decides it: the one who swung first has
        // no defence in the blows that follow, the one swung at has, from the first swing on
        // (the law's own force first: an outlaw may always be fought, an officer may strike someone wanted, and nobody
        // has a defence against an officer taking them in on a bounty)
        // Simon: hands up or flat on his back, he's done. A cop who keeps clubbing him is a thug with a badge
        if (a instanceof Npc cop && cop.watch() && v instanceof Npc s && g.city != null && finished(s) && !g.city.raids.on(cop)) return false;
        // a bullet answers for itself. A price on his head gets him chased and cuffed, it doesn't get him shot
        if (a instanceof Npc gun && gun.watch() && !gun.soldier && g.city != null && g.time - gun.gunShotAt <= 1 && !g.city.raids.on(gun)) return g.city.policeArms.shotAllowed(gun, v);
        // whoever's being robbed or belted can hit back, so can whoever steps in, till he packs it in. After that it's just a kicking
        if (!(a instanceof Npc badge && (badge.watch() || badge.soldier))) {
            if (started.containsKey(new Assault(a.id, v.id))) return false;
            if (at(v, a)) return true;
            if (quitAt.containsKey(v.id)) return false;
            if (first(v.id, a.id) > -1 && at(a, null)) return false;
        }
        if (v instanceof Npc outlaw && (outlaw.role == Npc.Role.MUGGER || outlaw.role == Npc.Role.THUG)) return true;
        if (a instanceof Npc officer && (officer.role == Npc.Role.GUARD || officer.role == Npc.Role.OFFICER) && bounty(v.id, officer.homeJurisdiction) > 0) return true;
        if (v instanceof Npc officer && (officer.role == Npc.Role.GUARD || officer.role == Npc.Role.OFFICER) && bounty(a.id, officer.homeJurisdiction) > 0) return false;
        // (DarkProject) in the city: an officer's force against a suspect being pursued, or against one who shot at or
        // pointed a gun at the police, is the law's own and no offence
        if (a instanceof Npc cop && cop.watch() && v instanceof Npc held && g.city != null && g.city.raids.restraining(cop, held)) return true;
        if (a instanceof Npc cop && cop.watch() && (cop.provokedBy(v.id, g.time) || v == g.player && g.city.enforcement.hud()[0] > 0)) return true;
        // whoever's shooting it out with the police is fair game to all of them, not just the one they shot at first
        if (a instanceof Npc cop && cop.watch() && v instanceof Npc s && g.city.apprehension.resisting(s.id) && (g.city.policeArms.lethal(s) || g.city.policeArms.firedRecently(s))) return true;
        // fists or a stick on somebody who's fighting the cuffs or running from them. That's the job. A bullet answers for itself above
        if (a instanceof Npc cop && cop.watch() && v instanceof Npc s && g.city != null && g.city.apprehension.resisting(s.id) && g.time - cop.gunShotAt > 1) return true;
        if (a instanceof Npc unit && unit.soldier && g.city.military.authorizedForce(unit, v)) return true;
        double theirs = first(v.id, a.id), mine = first(a.id, v.id);
        if (theirs > -1 || mine > -1) {
            if (mine < 0) return true;
            if (theirs < 0) return false;
            return theirs < mine;
        }
        if (a.cs.lastAttacker == v.id && g.time - a.cs.lastHurt < 15) {
            // neither on the books (an older quarrel, or force that was lawful): a blow taken a moment ago may be answered
            return g.time - a.cs.lastHurt < 4;
        }
        if (v instanceof Npc n && (n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG)) return true;
        if (a instanceof Npc officer && (officer.role == Npc.Role.GUARD || officer.role == Npc.Role.OFFICER) && bounty(v.id, officer.homeJurisdiction) > 0) return true;
        return false;
    }

    /** (0.4.9) Swings thrown at someone (landed or not), the first of each quarrel kept while it is fresh: who started it. */
    private final Map<Assault, Double> swingAt = new HashMap<>();
    static final double QUARREL = rpg.Tuning.f("law.quarrelWindow", 45);
    /** A swing thrown by a at v (v null: at nobody). The first of a quarrel is kept; a later one does not move it. */
    public void swung(Actor a, Actor v) {
        if (a == null || v == null || a == v) return;
        Assault k = new Assault(a.id, v.id);
        if (started.containsKey(k)) started.put(k, g.time); else started(a, v);
        Double was = swingAt.get(k);
        if (was == null || g.time - was > QUARREL) swingAt.put(k, g.time);
        if (swingAt.size() > 256) swingAt.values().removeIf(t -> g.time - t > QUARREL);
    }
    /** Who went for whom, and when he was last at it. "Give me your wallet" counts, that's a punch that hasn't landed yet. */
    private final Map<Assault, Double> started = new HashMap<>();
    /** Since when he's looked like he's packing it in, and when he really had. */
    private final Map<Long, Double> quitting = new HashMap<>(), quitAt = new HashMap<>();
    static final float STEP_IN = 25;
    /** Somebody just made the first move on somebody. Hitting back or stepping in isn't one. */
    public void started(Actor a, Actor v) {
        if (a == null || v == null || a == v || lawfulForce(a, v)) return;
        started.put(new Assault(a.id, v.id), g.time); quitting.remove(a.id); quitAt.remove(a.id);
    }
    /** Still at it: with this one, or with somebody close enough for this one to step in. Null: with anybody. */
    private boolean at(Actor a, Actor other) {
        for (var k : started.keySet()) if (k.offender == a.id && (other == null || k.victim == other.id || g.actor(k.victim) instanceof Actor x && x.distTo(other) < STEP_IN)) return true;
        return false;
    }
    /** At somebody within reach, right now. */
    public boolean attacking(Actor a) {
        for (var k : started.keySet()) if (k.offender == a.id && g.actor(k.victim) instanceof Actor x && x.alive && x.distTo(a) < 5) return true;
        return false;
    }
    /** Hands up, on the floor or legging it. Backing off a step to swing again isn't any of those. */
    private boolean done(Actor a) {
        if (a.restraint != 0 || g.city != null && g.city.consciousness.unconscious(a)) return true;
        if (a instanceof Npc n && (n.wentDown || g.city != null && g.city.apprehension.surrendered(n.id))) return true;
        boolean gun = !a.sheathed && a.main() != null && dark.item.CityItems.firearm(a.main());
        if (g.time - a.cs.lastAttack < 1 || gun && g.time - a.gunShotAt < 5) return false;
        if (a.handsUpUntil > g.time) return true;
        for (var k : started.keySet()) {
            if (k.offender != a.id || !(g.actor(k.victim) instanceof Actor x)) continue;
            float dx = a.x - x.x, dz = a.z - x.z, d = (float) Math.hypot(dx, dz);
            if (d < 14 && (d < 3 || (a.vx * dx + a.vz * dz) / d < 1.5f)) return false;
        }
        return true;
    }
    /** A second of that and it's over: the slate's wiped, and the next one to swing is the one who started it. */
    private void quits() {
        quitAt.values().removeIf(t -> g.time - t > QUARREL);
        if (started.isEmpty()) { quitting.clear(); return; }
        started.values().removeIf(t -> g.time - t > QUARREL);
        Set<Long> who = new HashSet<>(); for (var k : started.keySet()) who.add(k.offender);
        quitting.keySet().retainAll(who);
        for (long id : who) {
            Actor a = g.actor(id); if (a == null || !a.alive || !done(a)) { quitting.remove(id); continue; }
            if (g.time - quitting.computeIfAbsent(id, k -> g.time) < 1) continue;
            started.keySet().removeIf(k -> k.offender == id); quitting.remove(id); quitAt.put(id, g.time);
            swingAt.keySet().removeIf(k -> k.offender == id || k.victim == id); assaultAt.keySet().removeIf(k -> k.offender == id || k.victim == id);
        }
    }
    private void noQuarrels(long id) { started.keySet().removeIf(k -> k.offender == id || k.victim == id); quitting.remove(id); quitAt.remove(id); }
    /** When a's quarrel with v began on a's side (the first swing or blow within the window), or -1. */
    private double first(long a, long v) {
        Assault k = new Assault(a, v);
        Double s = swingAt.get(k), h = assaultAt.get(k);
        double best = -1;
        if (s != null && g.time - s < QUARREL) best = s;
        if (h != null && g.time - h < QUARREL && (best < 0 || h < best)) best = h;
        return best;
    }

    /** Player and human NPC offenses use the same witness/report/bounty path. */
    public void onHit(Actor a, Actor v, long cause) {
        g.ai.sawHurt(a, v);
        if (!(v == g.player || v instanceof Npc) || lawfulForce(a, v)) return;
        Assault key = new Assault(a.id, v.id);
        Double last = assaultAt.get(key);
        if (last != null && g.time - last < 10) return;
        assaultAt.put(key, g.time); started(a, v);
        // a bare-handed brawl is disorderly conduct; a weapon makes it assault
        crime(a, a.main() == null ? "DISORDERLY" : dark.item.CityItems.firearm(a.main()) ? "ARMED_ASSAULT" : "ASSAULT", v.id, 0, null, cause);
    }

    public void onKilled(Actor victim, Actor killer, long cause) {
        if(killer!=null && killer.domain!=astratto.ai.AgentDomain.HUMAN && (victim==g.player || victim instanceof Npc)) {
            for(Npc observer:g.ai.witnesses(killer)) if(observer.distTo(victim)<25 && g.vox.sight(observer.x,observer.eyeY(),observer.z,victim.x,victim.chestY(),victim.z)) {
                observer.remember(new Memory("BEAST_ATTACK",killer.id,victim.id,Places.jurisdiction(victim.x,victim.z),g.state.minutes,1,"witnessed",cause,0,"saw a creature kill "+victim.name), Npc.MEMORIES);
                g.ai.say(observer,"That beast killed "+victim.name+"!"); observer.fearOf=killer.id;observer.fearX=killer.x;observer.fearZ=killer.z;observer.fearSeenAt=g.time;
            }
            return;
        }
        if ((victim == g.player || victim instanceof Npc) && !lawfulForce(killer, victim)) crime(killer, "MURDER", victim.id, murderCharge(victim), null, cause);
    }

    public void closeCase(Actor offender, String jurisdiction) { settle(offender, jurisdiction); }

    // ------------------------------------------------------------------ reports and bounties
    /** A witness, in person, tells a officer. Validated: a real witness, the right jurisdiction, close enough, alive. */
    public Result report(Npc witness, Memory m, Npc officer) { return report(witness, m, officer, false); }
    private static boolean own(Npc witness, Npc officer) { return witness == officer; }
    /** byPhone: (DarkProject) the witness called it in from where they stand rather than walking it over to the officer. */
    public Result report(Npc witness, Memory m, Npc phoned, boolean byPhone) {
        // a call goes to dispatch, and dispatch hands it to whoever's ground it is. Nobody hangs up over a district line
        Npc theirs = byPhone && witness != phoned && !phoned.homeJurisdiction.equals(m.jurisdiction) ? g.ai.officerFor(m.jurisdiction) : null;
        Npc officer = theirs != null ? theirs : phoned;
        String why = null;
        if(!witness.watch() && g.city!=null && g.city.roles.tight(witness.id))why="that lot don't talk to the police";
        else if(m.withheld)why="this eyewitness withheld the report";
        else if (m.settled) why = "the case has already been settled";
        else if (!m.witnessed()) why = "a rumor is not evidence";
        else if (m.reported) why = "already reported";
        else if(m.relays!=0 || m.witness!=0 && m.witness!=witness.id || !witness.memories.stream().anyMatch(owned->owned==m || owned.sameIncident(m) && owned.witnessed()))why="not this person's eyewitness account";
        else if(officer.role!=Npc.Role.OFFICER && officer.role!=Npc.Role.GUARD)why="not an officer";
        else if (!officer.alive || !witness.alive) why = "someone is dead";
        // (0.3.9, gamefixes: a crime out in outside the city is carried into town) outside the city have no watch of their own: what is
        // done there is the business of whichever town's officer it is brought to
        // (DarkProject) an officer's own sighting is called in to the department whose ground it is
        else if (!(witness == officer) && !officer.homeJurisdiction.equals(m.jurisdiction) && g.ai.officerFor(m.jurisdiction) != null) why = officer.name + " has no authority in " + m.jurisdiction;
        else if (!byPhone && (witness.distTo(officer) > 2.8f || !g.vox.sight(witness.x,witness.eyeY(),witness.z,officer.x,officer.eyeY(),officer.z))) why = "cannot speak to the officer here";
        if (why != null) { rejectedReports++; return Result.no(why); }
        String jur = officer.homeJurisdiction.equals(m.jurisdiction) || witness == officer ? m.jurisdiction : officer.homeJurisdiction;
        if (m.kind.equals("OFFER") || m.kind.equals("DEALING") && !own(witness, officer) && g.city.narcotics.theirs(m)) { m.reported = true; reports++; g.city.narcotics.tip(witness, m, officer, byPhone); return Result.ok("tip taken"); }
        if (m.subject == 0) {
            // found, not seen done: no one to put a bounty on - the force goes to search where it was found
            m.reported = true;
            reports++;
            var found = g.gore == null ? null : g.gore.evidence.stream().filter(e -> e.id == m.eventId).findFirst().orElse(null);
            float fx = found != null ? found.x : witness.x, fz = found != null ? found.z : witness.z;
            // (0.3.9, gamefixes: homicide investigations) a body is a case: one officer is put on it to work it through
            // (the scene, the body, the neighbours); the rest of the police searches round where it was found
            Homicide.Case murder = m.kind.equals("MURDER") && m.victim != 0 ? homicide.open(m.victim, jur, fx, fz, witness.name + " " + m.detail.replaceFirst("^found", "found") + " and reported it to " + officer.name + ".") : null;
            // (0.4.9) a body out in outside the city is noted, not worked: the police keeps to its own ground
            if (!Homicide.civilised(fx, fz)) {
                g.state.commit("EvidenceReported", witness.id, 0, jur, m.eventId, m.detail + " reported to " + officer.name + " (in outside the city: noted)");
                g.ai.say(witness, "I found a body out on the road. Someone's been killed.");
                g.ai.say(officer, "Out past the city limits? That's county. I'll log it and pass it on.");
                return Result.ok("noted");
            }
            // (gamefixes: the patrol officer was sent back to the same old scene by every passer-by who found another stain)
            // one victim's scene is searched once; later reports of it go on the case, and the force stays at work
            Double searched = m.victim == 0 ? null : scenesSearched.get(m.victim);
            boolean known = searched != null && g.time - searched < SCENE_SEARCHED;
            if (m.victim != 0 && !known) scenesSearched.put(m.victim, g.time);
            if (known) {
                g.state.commit("EvidenceReported", witness.id, 0, jur, m.eventId, m.detail + " reported to " + officer.name + " (already searched)");
                g.ai.say(witness, "I found " + m.detail.replaceFirst("^found ", "") + ". Please send someone.");
                g.ai.say(officer, "We know about it. We're on it.");
                return Result.ok();
            }
            for (Npc n : g.npcs) if (n.alive && n.loaded && n.role == Npc.Role.GUARD && n.homeJurisdiction.equals(jur) && n.hunt == null && (murder == null || murder.detective != n.id)) {
                rpg.ai.Hunt h = new rpg.ai.Hunt(0, witness.name + " reported " + m.detail, fx, fz, g.time, 60);
                n.hunt = h; n.nextThink = 0;
            }
            g.state.commit("EvidenceReported", witness.id, 0, jur, m.eventId, m.detail + " reported to " + officer.name);
            g.ai.say(witness, m.detail.contains("body") ? "I found a dead body. Please send someone." : "I found " + m.detail.replaceFirst("^found ", "") + ". Please send someone.");
            g.ai.say(officer, "Okay. We'll get a unit out there now.");
            return Result.ok();
        }
        if (!(m.eventId==0?reportedLegacy.add(m.legacyIncidentKey()):reportedCrimes.add(m.eventId))) {
            m.reported = true;
            if(m.kind.equals("DEALING") || m.kind.equals("POSSESSION") || m.kind.equals("MURDER")) {
                var incident=g.city.enforcement.incidents.get(m.eventId);
                if(incident!=null && incident.pursuit!=dark.law.Enforcement.Pursuit.RESOLVED)
                    g.city.enforcement.reportWith(m.eventId,(witness==officer?"officer:":"witness:")+witness.id,
                        m.subject,dark.law.Enforcement.describe(m),Math.max(.3f,m.confidence),witness==officer?1:.8f);
            }
            g.state.commit("TestimonyAdded", witness.id, m.subject, m.jurisdiction, m.eventId, m.kind + " already reported; " + witness.name + " confirms it");
            return Result.ok("already reported");
        }
        int add = charge(m);
        int before = bounty(m.subject, jur);
        int after = before + add;
        bounties.computeIfAbsent(jur, k -> new HashMap<>()).put(m.subject, after);
        addCharge(m.subject, jur, chargeOf(m.kind, m.victim, m.navKnown ? m.navX : witness.x, m.navKnown ? m.navZ : witness.z));
        m.reported = true;
        reports++;
        var ev = g.state.commit("CrimeReported", witness.id, m.subject, jur, m.eventId, m.kind + " reported to " + officer.name + "; bounty " + before + " -> " + after);
        g.city.law.reported(witness, m, officer, ev.id()); if (m.subject == g.city.me) g.city.adversaries.told(witness);
        g.state.commit("BountyChanged", officer.id, m.subject, jur, ev.id(), before + " -> " + after);
        // a named killing on a case already open: the account goes into it
        if (m.kind.equals("MURDER") && m.victim != 0 && homicide.of(m.victim) != null) homicide.of(m.victim).suspects.merge(m.subject, m.confidence, Float::sum);
        // the officer's own account, as he would tell it (the record above keeps the numbers)
        boolean own = witness == officer;
        String line = own ? String.format("%s saw %s's %s in person. That puts the bounty on %s at $%d", officer.name, g.nameOf(m.subject), crimeWord(m.kind), g.nameOf(m.subject), after)
                : String.format("%s came to %s about %s - %s. That puts the bounty on %s at $%d", witness.name, officer.name,
                g.nameOf(m.subject), crimeWord(m.kind), g.nameOf(m.subject), after);
        reportsLog.add(line);
        String spokenName = g.city.reportName(witness, m.subject);
        if(m.kind.equals("DEALING") || m.kind.equals("POSSESSION")) {
            String who=spokenName==null?"someone":spokenName;
            g.ai.say(witness,m.kind.equals("DEALING")?
                (own?"I saw that exchange. Stay where you are.":"I saw "+who+" trade a packet for cash."):
                (own?"Keep your hands where I can see them.":"I saw "+who+" handling something suspicious."));
        } else {
            String did = rpg.ai.Rumors.deed(m.kind, m.victim == witness.id ? "me" : m.victim == 0 ? "someone" : g.nameOf(m.victim)), who = spokenName == null ? "Somebody" : spokenName;
            if (m.victim == witness.id && m.kind.equals("MURDER")) did = "tried to kill me";
            g.ai.say(witness, did == null ? "It was " + (spokenName == null ? "somebody I didn't know" : spokenName) + ". I saw it." : who + " " + did + (own ? "." : ". I saw it."));
        }
        // everyone in the jurisdiction's force now knows to look
        for (Npc n : g.npcs) if ((n.role == Npc.Role.GUARD) && n.homeJurisdiction.equals(jur)) n.nextThink = 0;
        return Result.ok();
    }

    /**
     * (0.3.9) A case closed on a name: the bounty for a killing on them in the case's town, as a witness's report would
     * put it (the town's officer's word), and the police told to look for them.
     */
    int chargeFromCase(Homicide.Case c) {
        Actor victim = g.actor(c.victim);
        int add = victim == null ? 400 : murderCharge(victim);
        int before = bounty(c.suspect, c.jurisdiction), after = before + add;
        bounties.computeIfAbsent(c.jurisdiction, k -> new HashMap<>()).put(c.suspect, after);
        addCharge(c.suspect, c.jurisdiction, "the killing of " + g.nameOf(c.victim));
        reports++;
        // (0.5.0) the case's word is the report: recorded as one, as the bounty that comes of it says (the world's check
        // found a case's bounty on Bram with no report behind it)
        var ev = g.state.commit("CrimeReported", c.detective, c.suspect, c.jurisdiction, 0, "MURDER named by the case on " + g.nameOf(c.victim) + "'s killing; bounty " + before + " -> " + after);
        g.state.commit("BountyChanged", c.detective, c.suspect, c.jurisdiction, ev.id(), before + " -> " + after + " (the case on " + g.nameOf(c.victim) + "'s killing)");
        reportsLog.add(String.format("%s worked the killing of %s and named %s. That puts the bounty on %s at $%d", g.nameOf(c.detective), g.nameOf(c.victim), g.nameOf(c.suspect), g.nameOf(c.suspect), after));
        if (c.suspect == g.player.id) g.chat.crime("named for MURDER", g.nameOf(c.detective) + " investigated the killing of " + g.nameOf(c.victim) + " and named you. Your bounty in " + c.jurisdiction + " is now $" + after + ".");
        for (Npc n : g.npcs) if (n.role == Npc.Role.GUARD && n.homeJurisdiction.equals(c.jurisdiction)) n.nextThink = 0;
        return after;
    }

    /** A fine or bounty paid off to an officer: the city's law takes it (dark.law.CityLaw.payFine: cash, the record). */
    public Result payBounty(Actor a, Npc to, long req) { return g.city.law.payFine(a, to, req); }

    public boolean resisting(long id) { return resisting.contains(id) || defiance.stream().anyMatch(key->key.startsWith(id+":")); }
    public boolean resisting(long id,String jurisdiction){return resisting.contains(id) || refusesPeace(id,jurisdiction); }
    /** A crime's kind in words a person would use (the records' THEFT is a "theft", TRESPASS "trespassing"). */
    public static String crimeWord(String kind) {
        return switch (kind) {
            case "THEFT" -> "theft"; case "ASSAULT" -> "assault"; case "MURDER" -> "killing"; case "TRESPASS" -> "trespassing";
            case "BRIBERY" -> "attempted bribery"; case "VANDALISM" -> "vandalism"; case "LOCKPICKING" -> "lock-picking"; case "ARSON" -> "arson"; case "LIVESTOCK" -> "livestock theft";
            default -> kind.toLowerCase().replace('_', ' ');
        };
    }
    /** The wanted refuse to come quietly: the officer who halted them (and the police) take them by force. */
    public void resist(Actor p, Npc officer) { if(petty(p.id,officer.homeJurisdiction)){declineFine(p,officer);return;} if(bounty(p.id,officer.homeJurisdiction)<=0)return;defiance.add(defianceKey(p.id,officer.homeJurisdiction));if(g.ui!=null)g.ui.closeDialog(); g.state.commit("ArrestResisted", p.id, officer.id, officer.homeJurisdiction, 0, ""); }

    /** Whether a blow struck (or a grudge formed) at a moment was settled by an arrest since (the law does not fight it again). */
    public boolean settled(long offender, double when) { Double at = settledAt.get(offender); return at != null && when <= at; }

    /** Whether someone is in custody right now: the law does not strike a prisoner. */
    /** When each prisoner last struck someone: custody stops shielding a prisoner who turns violent, for a while. */
    private final Map<Long, Double> violentInCustody = new HashMap<>();
    static final double CUSTODY_SELF_DEFENCE = rpg.Tuning.f("law.custodySelfDefence", 30f);
    /** (gamefixes) A blow struck by someone in custody: the guards may answer it in self defence. */
    public void custodyViolence(Actor a) { if (inCustody(a)) violentInCustody.put(a.id, g.time); }
    /** Whether custody protects this person from being struck: held, and not lately violent. */
    public boolean shielded(Actor a) {
        if (!inCustody(a)) return false;
        Double at = violentInCustody.get(a.id);
        return at == null || g.time - at > CUSTODY_SELF_DEFENCE;
    }
    public boolean inCustody(Actor a) { return a == g.player ? sentenceRemaining() > 0 : a instanceof Npc n && n.arrestedUntil > g.state.minutes; }

    /** Only what this officer actually knows informs the challenge; hearsay remains weaker than sight. */
    public float certainty(Npc guard, Actor offender) {
        float confidence = 0.25f;
        for (var memory : guard.memories) if (memory.subject == offender.id && memory.crime() && !memory.settled
                && guard.homeJurisdiction.equals(memory.jurisdiction)) {
            // (0.3.5, gamefixes: interrogations on evidence) the account weighed against the one standing there now:
            // the more of the description fits, the surer the officer; a changed coat, a different weapon, washed hands
            // and an emptied pack all tell against it
            float fits = memory.evidence == null ? 0.7f : Evidence.fit(memory.evidence, offender);
            confidence = Math.max(confidence, memory.confidence * (memory.witnessed() ? 1 : 0.65f) * (0.4f + 0.6f * fits));
        }
        return Math.min(1, confidence);
    }

    /** (0.3.5) The officer's account of the case against a suspect, piece by piece (the description that came to him). */
    public Memory account(Npc guard, Actor offender) {
        Memory best = null;
        for (var memory : guard.memories) if (memory.subject == offender.id && memory.crime() && !memory.settled && guard.homeJurisdiction.equals(memory.jurisdiction) && memory.evidence != null)
            if (best == null || memory.witnessed() && !best.witnessed() || memory.confidence > best.confidence) best = memory;
        if (best == null) for (Npc n : g.npcs) if (n.alive) for (var memory : n.memories)
            if (memory.subject == offender.id && memory.crime() && !memory.settled && guard.homeJurisdiction.equals(memory.jurisdiction) && memory.evidence != null && memory.reported) return memory;
        return best;
    }

    /** (0.3.5) Someone else nearby who fits the account at least as well as the suspect, for the suspect to point to; or null. */
    public Npc lookalike(Npc guard, Actor suspect, Memory account) {
        if (account == null || account.evidence == null) return null;
        float mine = Evidence.fit(account.evidence, suspect);
        Npc best = null; float bf = Math.max(0.5f, mine * 0.9f);
        for (Npc n : g.npcs) {
            if (n == guard || !n.alive || !n.loaded || n.watch() || n.id == account.victim || n.distTo(guard) > 30 || inCustody(n)) continue;
            float f = Evidence.fit(account.evidence, n);
            if (f >= bf) { bf = f; best = n; }
        }
        return best;
    }

    /**
     * (0.3.5) The suspect points to someone else who fits the description. If the other fits it as well, the officer
     * takes them in for it instead - the suspect's charge for this case is dropped, and the other is held; if not, it
     * is a lie in front of the police, and the suspect is taken.
     */
    public Result accuse(Actor suspect, Npc guard, Npc other, long request) {
        if (g.state.alreadyCommitted(request)) return Result.no("Already answered.");
        Memory account = account(guard, suspect);
        if (account == null) return Result.no("There is nothing to compare.");
        float mine = Evidence.fit(account.evidence, suspect), theirs = Evidence.fit(account.evidence, other);
        g.state.commit(request, "SuspectAccused", suspect.id, other.id, guard.homeJurisdiction, 0, String.format("%s pointed to %s (fit %.2f against %.2f)", suspect.name, other.name, theirs, mine));
        if (theirs >= mine && theirs >= 0.5f) {
            g.ai.say(guard, "...Now that you mention it. " + other.name + " fits the description as well as you do. Better, even.");
            g.ai.say(other, "What? I never - this is madness!");
            other.arrestedUntil = g.state.minutes + 240;
            g.city.wardrobe.bookResident(other);
            other.goal = rpg.ai.Brain.Goal.HELD;
            g.state.commit("WrongfulArrest", guard.id, other.id, guard.homeJurisdiction, 0, other.name + " held on the account of " + account.kind.toLowerCase());
            for (Npc w : g.npcs) if (w != other && w.alive && w.loaded && w.distTo(other) < 14)
                w.remember(new Memory("SEEN_ARREST", other.id, guard.id, guard.homeJurisdiction, g.state.minutes, 1f, "witnessed", 0, 0, "saw " + other.name + " taken in on a description"), Npc.MEMORIES);
            settle(suspect, guard.homeJurisdiction);
            if (g.ui != null) g.ui.closeDialog();
            if (suspect == g.player) g.chat.say(other.name + " is taken in for it. The witness's account fit them as well as you.");
            return Result.ok();
        }
        g.ai.say(guard, "Nice try. " + other.name + " looks nothing like what the witness saw. You're coming with me.");
        arrest(suspect, guard.homeJurisdiction, guard);
        return Result.ok();
    }

    public Result denyCharge(Actor offender, Npc guard, long request) {
        if (g.state.alreadyCommitted(request) || bounty(offender.id, guard.homeJurisdiction) <= 0) return Result.no("There is no open charge to dispute.");
        float evidence = certainty(guard, offender);
        float chance = Math.max(0.02f, Math.min(0.75f, (1 - evidence) * 0.7f + offender.skills.level(rpg.skill.Skill.THIEVING) * 0.001f));
        double roll = Math.floorMod(request * 6364136223846793005L + guard.id * 1442695040888963407L, 10000) / 10000.0;
        g.state.commit(request, "ChargeDisputed", offender.id, guard.id, guard.homeJurisdiction, 0, "evidence " + evidence);
        if (roll < chance) {
            settle(offender, guard.homeJurisdiction);
            g.ai.say(guard, "That account doesn't hold together. You're free to go.");
            g.chat.say("The charge is dismissed. People still remember what they saw.");
        } else {
            g.ai.say(guard, evidence > 0.85f ? "I saw you myself. You're coming with me." : "Your story doesn't match the testimony. Come quietly.");
            arrest(offender, guard.homeJurisdiction, guard);
        }
        return Result.ok();
    }

    /** The guard catches up with the wanted player: Halt! Pay, come quietly, or resist. A petty bounty is a fine asked for, never a fight. */
    public Dialog halt(Npc guard, Actor p) {
        String jur = guard.homeJurisdiction;
        if(refusesPeace(p.id,jur) || bounty(p.id,jur)<=0 && g.city.law.casesAgainst(p.id).isEmpty())return null;
        // whoever calls for it, the challenge is put face to face (the player's own Talk-to reaches a little further)
        if (!withinSpeech(guard, p) && !(guard.distTo(p) <= g.cfg.interactRange + 0.6f && Math.abs(p.y - guard.y) <= SPEECH_RISE)) return null;
        boolean petty = petty(p.id, jur);
        Double at = haltedAt.get(p.id);
        if (at != null && g.time - at < 14) {
            // no answer (the challenge waved off): a serious bounty is resisted; a fine is left on the books
            if (g.time - at > 10 && bounty(p.id, jur) > 0) {
                if (petty) declineFine(p, guard); else { resisting.add(p.id); g.ai.say(guard, "Then we do this the hard way!"); }
                if (g.ui != null) g.ui.closeDialog();
            }
            return null;
        }
        // (0.3.3, gamefixes: "I saw what you did, it's a small matter" again and again) a fine already asked for and not
        // grown since is not asked for again inside the grace, by this officer or any other of the place: the matter
        // was put to the player, and it stays on the books
        Key key = new Key(p.id, jur);
        int[] asked = fineAsked.get(key);
        if (petty && asked != null && asked[0] == bounty(p.id, jur) && g.time - fineAskedAt.getOrDefault(key, -1e9) < FINE_GRACE) {
            declineFine(p, guard, false);
            return null;
        }
        haltedAt.put(p.id, g.time);
        confronted.add(key);   // told to halt, the matter is between them now
        if (petty) { fineAsked.put(key, new int[]{bounty(p.id, jur)}); fineAskedAt.put(key, g.time); }
        int b = bounty(p.id, jur);
        g.ai.say(guard, petty ? "Hey - a word with you." : "Police! Stop right there!");
        float evidence = certainty(guard, p);
        // (0.4.6) the charges read out, each by name: what, to whom, where - and on whose word
        String read = chargesRead(p.id, jur);
        Memory said0 = account(guard, p);
        String accuser = said0 == null || said0.witness == 0 || said0.witness == guard.id ? null : g.nameOf(said0.witness);
        String charge = read.isEmpty()
                ? (evidence >= 0.85f ? "I saw what you did. " : accuser != null ? accuser + " has named you to the police. " : "Witnesses have named you to the police. ")
                : (evidence >= 0.85f ? "I saw it myself: " : accuser != null ? accuser + " has named you for " : "You are charged with ") + read + ". ";
        if (!read.isEmpty() && evidence >= 0.85f) charge = "I saw it myself: " + read + ". ";
        // (0.3.5, gamefixes: interrogations) the account, piece by piece, against the one standing there
        Memory account = account(guard, p);
        if (account != null && !petty) {
            StringBuilder said = new StringBuilder();
            int n = 0;
            for (var clue : Evidence.compare(account.evidence, p)) if (clue.kind() != Evidence.Kind.BUILD && n++ < 3) said.append(clue.line()).append(' ');
            if (said.length() > 0) charge += said;
        }
        // the city's stop: the charges, the fine or the arrest the case supports, and the choices (dark.law.CityLaw)
        Dialog d = g.city.law.stop(guard, p, charge, petty);
        if (p == g.player && d != null) g.city.standoff.localStop(guard);
        if (p == g.player && g.ui != null) g.ui.dialog(d);
        return d;
    }
    /** A fine put off: the officer lets it stand, the police leaves the offender be for a while; nobody is fought over it. */
    private void declineFine(Actor p, Npc guard) { declineFine(p, guard, true); }
    private void declineFine(Actor p, Npc guard, boolean aloud) {
        String jur = guard.homeJurisdiction;
        int owed = bounty(p.id, jur);
        if (owed <= 0) return;   // already answered. one "fuck off" is plenty
        if (p == g.player) {
            boolean letGo = g.city.law.refuseFine(p, guard);
            settle(p, jur);   // it's a debt now, not a reason to chase anyone
            g.state.commit("FineDeclined", p.id, guard.id, jur, 0, "$" + owed + " left owing");
            if (letGo) { if (aloud) g.ai.say(guard, "Suit yourself. It stays on the books until it's paid."); return; }
            // second one on the tab: no more asking nicely
            bounties.computeIfAbsent(jur, k -> new HashMap<>()).put(p.id, charge("FINE_DEFAULT"));
            addCharge(p.id, jur, "refusing to pay an outstanding fine");
            defiance.add(defianceKey(p.id, jur));
            g.ai.say(guard, "That's two you owe. You're under arrest!");
            guard.hunt = null; guard.fightTarget = p.id; guard.goal = rpg.ai.Brain.Goal.FIGHT; guard.nextThink = 0;
            return;
        }
        confronted.remove(new Key(p.id, jur)); haltedAt.remove(p.id);
        for (Npc n : g.npcs) if ((n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER) && n.homeJurisdiction.equals(guard.homeJurisdiction)) {
            boolean involved=n.fightTarget==p.id || n.hunt!=null && n.hunt.target==p.id;
            if(n.hunt!=null && n.hunt.target==p.id)n.hunt=null;
            if(!involved || n.fightTarget!=0 && n.fightTarget!=p.id)continue;
            n.fightTarget = 0; n.goal = rpg.ai.Brain.Goal.IDLE; n.hasGoalPos = false; n.nextThink = 0;
            g.combat.setBlock(n, false);
        }
        g.state.commit("FineDeclined", p.id, guard.id, jur, 0, "$" + owed + " left owing");
    }

    /** Arrest: the bounty is settled by the sentence, stolen goods are confiscated back to their owners, the offender is held. */
    public void arrest(Actor a, String jur, Npc by) {
        if(inCustody(a))return;
        arrests++;
        int b = bounty(a.id, jur);
        List<Npc> witnesses = g.ai.witnesses(a); // identify witnesses before the prisoner is moved into the cell
        settle(a, jur);
        // Preflight before moving any originals. Filled bags remain their own containers.
        var originals = new ArrayList<>(a.inv.stacks()); originals.addAll(a.eq.stacks());
        // the prisoner's possessions go into a locked strongbox kept out of reach, returned on release
        var escrow = new rpg.objects.Container(g.state.newEntityId(), "jail_escrow", a.name + "'s held possessions", "escrow", a.x, -32, a.z, 320, a.id);
        escrow.locked = true;
        if (!escrow.contents.canAddAll(originals)) throw new IllegalStateException("prison escrow capacity");
        for (var slot : rpg.item.ItemDef.Slot.values()) {
            var item = a.eq.get(slot); if (item == null) continue;
            int[] place=escrow.contents.findSpace(item.footprint(),-1);
            if(place==null || !escrow.contents.putAt(item,place[0],place[1],place[2]!=0))throw new IllegalStateException("prison gear layout");
            a.eq.set(slot, null);
            escrow.custodySlots.put(slot.name(), place[1]*escrow.contents.w+place[0]);
        }
        for (var item : new ArrayList<>(a.inv.stacks())) escrow.contents.add(item);
        a.inv.clear(); g.objects.add(escrow);
        int returned = Property.confiscate(g, escrow.contents);
        Npc officer = g.ai.officerFor(jur);
        // the cash side of a booking is the city's (CityLaw.booked: the pocket lost, the fee from checking)
        int bill = b + (int) ((b * 3L + 99) / 100), paid = 0;
        double duration=Math.min(180,30+b/10)+Math.ceil((bill-paid)/10.0);
        // (DarkProject) DevCity's booking: the formal arrest's losses, the sentence in active minutes, custody (dark.law.CityLaw)
        if (a == g.player) duration = 1e9;
        g.state.commit("PrisonFinePaid",a.id,officer==null?0:officer.id,jur,0,"bounty+3%="+bill+" paid="+paid+" shortfall served="+(bill-paid));
        var cell = rpg.world.Jails.forJurisdiction(jur);
        float cx = cell != null ? cell.x() : officer != null ? officer.postX - 2 : a.x;
        float cz = cell != null ? cell.z() : officer != null ? officer.postZ + 3 : a.z;
        // (dark.law.Arrests) a resident in the city is cuffed and walked to a cell of their own by the arresting officer
        boolean taken = a instanceof Npc held && g.city.arrests.transport(held, by);
        if (!taken) g.teleport(a, cx, rpg.world.Ground.at(cx, cz), cz);
        if (a == g.player && cell != null) g.controller.snapTo((float) Math.atan2(-(cell.gateX() + 0.5f - cx), -(cell.frontZ() + 0.5f - cz)));
        // taken in, the prisoner's wounds are seen to (gamefixes: they bled out in the cell): whole again, the bleeding
        // stopped, any fire on them out
        a.hp = a.maxHp();
        if (g.gore != null) g.gore.staunch(a);
        a.burnSince = -1;
        if (g.chemistry != null) g.chemistry.cleanse(a);
        a.cs.cancel();
        a.cs.blocking = false;
        haltedAt.remove(a.id);
        g.state.commit("Arrested", by == null ? 0 : by.id, a.id, jur, 0, "bounty " + b + " settled by sentence; " + returned + " stolen items returned");
        var door = g.objects.jailDoor(jur);
        if (door != null) { door.open = false; door.setLocked(g, true); door.apply(g); }
        if (a == g.player) {
            if (g.ui != null) g.ui.closeDialog();
            sentenceUntil = g.state.minutes + duration;
            sentenceJurisdiction = jur;
            sentenceBounty = b;
            jailAdmissions++;
            var incident = g.state.commit("JailAdmission", a.id, by == null ? 0 : by.id, jur, 0, "admission " + jailAdmissions);
            if (by != null && !witnesses.contains(by)) witnesses.add(by);
            for (Npc witness : witnesses) witness.remember(new Memory("IMPRISONED", a.id, 0, jur, g.state.minutes, 1, "witnessed", incident.id(), jailAdmissions, "was taken to jail"), Npc.MEMORIES);
            g.city.law.booked(by, b, incident.id(), escrow);
        } else if (a instanceof Npc n) {
            n.arrestedUntil = g.state.minutes + duration;
            dark.law.Evidence.seize(g,g.city,escrow);
            n.arrestJurisdiction = jur;
            n.goal = rpg.ai.Brain.Goal.HELD;
            n.fightTarget = 0;
            n.cs.lastAttacker = 0;
        }
    }

    /** What a held inventory is worth: its gold, and each thing at its value (bags with what is in them). */
    private static int worth(rpg.item.Inventory inv) {
        long w = 0;
        for (ItemStack s : inv.stacks()) { w += (long) s.def.value * s.amount; if (s.inner != null) w += worth(s.inner); }
        return (int) Math.min(Integer.MAX_VALUE, w);
    }

    private void returnPossessions(Actor actor) {
        for (var object : g.objects.all()) if (object instanceof rpg.objects.Container held && (held.kind.equals("escrow") && held.owner == actor.id || held.custodyOf == actor.id)) {
            for (var entry : held.custodySlots.entrySet()) {
                rpg.item.ItemDef.Slot slot;
                try { slot = rpg.item.ItemDef.Slot.valueOf(entry.getKey()); } catch (IllegalArgumentException ignored) { continue; }
                int cell=entry.getValue();
                int index=held.contents.at(cell%held.contents.w,cell/held.contents.w);
                ItemStack item = held.contents.get(index);
                if (item != null && actor.eq.get(slot) == null) { held.contents.set(index, null); actor.eq.set(slot, item); }
            }
            for (var item : new ArrayList<>(held.contents.stacks())) {
                if (!actor.store(item)) g.objects.drop(item, actor.x, actor.y+0.1f, actor.z);
            }
            held.contents.clear();
            if (held.kind.equals("escrow")) held.removed = true; else { held.custodyOf = 0; held.custodySlots.clear(); }
        }
    }

    // ------------------------------------------------------------------ persistence
    public Map<String, Object> save() {
        Map<String, Object> m = new HashMap<>();m.put("_defiance",new ArrayList<>(defiance));
        m.put("_reported", new ArrayList<Object>(reportedCrimes));
        m.put("_legacyReported",new ArrayList<>(reportedLegacy));
        m.put("_custody", Map.of("until", sentenceUntil, "jur", sentenceJurisdiction, "admissions", jailAdmissions, "bounty", sentenceBounty));
        m.put("_cases", homicide.save());
        List<Object> ch = new ArrayList<>();
        for (var e : charges.entrySet()) ch.add(Map.of("o", e.getKey().offender(), "j", e.getKey().jurisdiction(), "c", new ArrayList<>(e.getValue())));
        m.put("_charges", ch);
        for (var e : bounties.entrySet()) {
            Map<String, Object> j = new HashMap<>();
            for (var b : e.getValue().entrySet()) j.put(String.valueOf(b.getKey()), b.getValue());
            m.put(e.getKey(), j);
        }
        return m;
    }

    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        clear();
        if (m == null) return;
        for(Object key:astratto.util.Json.list(m,"_legacyReported"))reportedLegacy.add(key.toString());
        for(Object entry:astratto.util.Json.list(m,"_defiance"))defiance.add(entry.toString());
        homicide.load(astratto.util.Json.list(m, "_cases"));
        for (Object o : astratto.util.Json.list(m, "_charges")) if (o instanceof Map<?, ?> c) {
            List<String> l = new ArrayList<>();
            if (c.get("c") instanceof List<?> cl) for (Object x : cl) l.add(String.valueOf(x));
            charges.put(new Key(((Number) c.get("o")).longValue(), String.valueOf(c.get("j"))), l);
        }
        for (var e : m.entrySet()) {
            if(e.getKey().equals("_defiance") || e.getKey().equals("_legacyReported") || e.getKey().equals("_cases") || e.getKey().equals("_charges"))continue;
            if (e.getKey().equals("_custody")) {
                Map<String, Object> custody = (Map<String, Object>) e.getValue();
                sentenceUntil = astratto.util.Json.num(custody, "until", -1);
                sentenceJurisdiction = astratto.util.Json.str(custody, "jur", "");
                jailAdmissions = astratto.util.Json.integer(custody, "admissions", 0);
                sentenceBounty = Math.max(0, astratto.util.Json.integer(custody, "bounty", 0));
                // Older saves kept the original amount in the arrest event, before custody stored it directly.
                if (!custody.containsKey("bounty") && sentenceUntil >= 0) {
                    var events = g.state.all();
                    for (int i = events.size() - 1; i >= 0; i--) {
                        var event = events.get(i);
                        if (!event.type().equals("Arrested") || event.subject() != g.player.id || !sentenceJurisdiction.equals(event.jurisdiction())) continue;
                        String payload = event.payload();
                        if (payload.startsWith("bounty ")) {
                            int end = payload.indexOf(' ', 7);
                            try { sentenceBounty = Math.max(0, Integer.parseInt(payload.substring(7, end < 0 ? payload.length() : end))); }
                            catch (NumberFormatException ignored) { }
                        }
                        break;
                    }
                }
                continue;
            }
            if (e.getKey().equals("_reported")) { for (Object o : (List<Object>) e.getValue()) if(((Number)o).longValue()!=0)reportedCrimes.add(((Number) o).longValue()); continue; }
            Map<Long, Integer> j = new HashMap<>();
            for (var b : ((Map<String, Object>) e.getValue()).entrySet()) j.put(Long.parseLong(b.getKey()), ((Number) b.getValue()).intValue());
            bounties.put(e.getKey(), j);
        }
    }

    public void clear() { defiance.clear();confronted.clear(); fineAsked.clear(); fineAskedAt.clear(); lastJurisdiction = ""; reminder = ""; roofWarnings.clear();roofCheck=0; reportedCrimes.clear(); reportedLegacy.clear(); swingAt.clear(); started.clear(); quitting.clear(); quitAt.clear(); bounties.clear(); charges.clear(); homicide.cases.clear(); resisting.clear(); haltedAt.clear(); assaultAt.clear(); settledAt.clear(); sentenceUntil = -1; sentenceJurisdiction = ""; jailAdmissions = 0; sentenceBounty = 0; }

    /** Below this a bounty costs nothing at death; from it the law takes its share of what the dead carried (gamefixes). */
    public static final int FORFEIT_FROM = 25;
    /** The share of what was carried the law seizes at death for a bounty: none to $25, a twentieth just past it, all of it at $500. */
    public static float forfeitShare(int bounty) { return bounty <= FORFEIT_FROM ? 0 : Math.min(1, 0.05f + 0.95f * (bounty - FORFEIT_FROM) / 475f); }

    /**
     * The wanted die (gamefixes): with a bounty over 25 dollars the law of the jurisdiction that wants them most seizes a share of
     * everything they carried and wore - scaling with the whole bounty, all of it at 500 dollars - before what is left goes to
     * the grave as any death's does (the mortician's buy-back and the grave are untouched; a death with no bounty, or a
     * small one, loses nothing here). Which things go is the luck of the draw, the share counted by worth. Stolen goods
     * among them go back to their owners; the rest to that jurisdiction's officer. Returns how many things were taken.
     */
    public int forfeitOnDeath(Actor dead) {
        int total = 0; String worst = null; int most = 0;
        for (var e : bounties.entrySet()) { int b = e.getValue().getOrDefault(dead.id, 0); total += b; if (b > most) { most = b; worst = e.getKey(); } }
        float share = forfeitShare(total);
        if (share <= 0 || worst == null) return 0;
        // everything carried and worn, by worth
        record Held(rpg.item.Inventory grid, int index, rpg.item.ItemDef.Slot slot, ItemStack stack) {}
        List<Held> held = new ArrayList<>();
        for (var grid : dead.grids()) for (int i = 0; i < grid.size(); i++) { ItemStack s = grid.get(i); if (s != null) held.add(new Held(grid, i, null, s)); }
        for (var slot : rpg.item.ItemDef.Slot.values()) { ItemStack s = dead.eq.get(slot); if (s != null) held.add(new Held(null, -1, slot, s)); }
        long worth = 0; for (Held h : held) worth += Math.max(1, h.stack.value());
        long due = share >= 1 ? Long.MAX_VALUE : Math.round(worth * share);
        java.util.Collections.shuffle(held, new java.util.Random(dead.id * 31 + (long) g.time));
        // a bag (a worn backpack) goes whole, its contents with it: the bag after its contents, so neither is counted twice
        held.sort((a, b) -> Boolean.compare(a.stack.inner != null, b.stack.inner != null));
        var seized = new rpg.item.Inventory(20, 20);
        long taken = 0; int count = 0;
        for (Held h : held) {
            if (taken >= due) break;
            boolean stillThere = h.slot != null ? dead.eq.get(h.slot) == h.stack : h.grid.get(h.index) == h.stack;
            if (!stillThere) continue;
            if (h.slot != null) dead.eq.set(h.slot, null); else h.grid.set(h.index, null);
            taken += Math.max(1, h.stack.value()); count++;
            if (!seized.add(h.stack)) g.objects.drop(h.stack, dead.x, rpg.world.Ground.at(dead.x, dead.z) + 0.05f, dead.z);
        }
        int returned = Property.confiscate(g, seized);
        Npc officer = g.ai.officerFor(worst);
        for (ItemStack s : new ArrayList<>(seized.stacks())) {
            s.owner = officer == null ? 0 : officer.id;
            if (officer == null || !officer.store(s)) { var evidence = g.objects.custody(); if (!evidence.contents.add(s)) g.objects.drop(s, evidence.x, evidence.y, evidence.z); }
        }
        g.state.commit("BountyForfeit", officer == null ? 0 : officer.id, dead.id, worst, 0,
                String.format("bounty $%d: %.0f%% of %d worth seized (%d things, %d stolen returned)", total, share * 100, worth, count, returned));
        if (dead == g.player) g.chat.add(String.format("The police in %s seize %s of what you carried against your bounty of $%d.", worst,
                share >= 1 ? "everything" : count == 1 ? "one thing" : count + " things", total), Chat.Kind.CRIME);
        return count;
    }

    /** Drop the live confrontation with someone (resisting, halt, defiance). Charges stay. */
    public void standDown(long id) {
        resisting.remove(id); haltedAt.remove(id);
        defiance.removeIf(key -> key.startsWith(id + ":"));
        confronted.removeIf(k -> k.offender() == id);
        assaultAt.clear();
    }
    /** Death settles justice everywhere; personal memories, reputation and other people's fights remain. */
    public void playerRespawned() {
        roofWarnings.keySet().removeIf(key->key.actor==g.player.id);
        String heldIn = sentenceJurisdiction;
        sentenceUntil = -1; sentenceJurisdiction = ""; sentenceBounty = 0;
        if (!heldIn.isEmpty()) openEmptyCell(heldIn);
        long id = g.player.id;
        for (var charges : bounties.values()) charges.remove(id);
        defiance.removeIf(key->key.startsWith(id+":"));
        confronted.removeIf(k -> k.offender() == id);
        resisting.remove(id); haltedAt.remove(id); assaultAt.clear();
        settledAt.put(id, g.time);
        for (Npc n : g.npcs) {
            for (Memory m : n.memories) if (m.crime() && m.subject == id) { m.settled = true; m.reported = true; }
            boolean fighting = n.fightTarget == id || n.cs.lastAttacker == id;
            boolean pursuing = n.hunt != null && n.hunt.target == id || n.fearOf == id || n.investigation != null && n.investigation.subject == id;
            if (n.hunt != null && n.hunt.target == id) n.hunt = null;
            if (n.investigation != null && n.investigation.subject == id) n.investigation = null;
            if (n.fearOf == id) { n.fearOf = 0; n.hideSet = false; }
            n.aware.remove(id);
            if (fighting) {
                n.fightTarget = 0; n.cs.lastAttacker = 0; n.cs.cancel(); n.cs.blocking = false; n.cs.draw = 0;
                g.combat.landProjectiles(owner -> owner == n);
            }
            if (fighting || pursuing || n.goal == rpg.ai.Brain.Goal.WATCH && (n.watchTarget == id || n.watchTarget == 0)) {
                n.goal = rpg.ai.Brain.Goal.IDLE; n.nextThink = 0; n.hasGoalPos = false; n.watchTarget = 0;
                if (n.loaded && n.alive) g.ai.desire(n, rpg.ai.AiSystem.A_IDLE);
            }
        }
        g.state.commit("JusticeSettledByDeath", id, 0, null, 0, "charges closed; personal memories retained");
    }

    public static boolean officer(Npc n) { return n.id == Ids.SERGEANT || n.id == Ids.OFFICER; }
}
