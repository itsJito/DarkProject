package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import rpg.ai.Npc;

/**
 * Stress checks for the emergency response (gamefixes Last TODO): set-piece incidents run on the live simulation and
 * graded against how real police work them - a measured after-action record rather than a script. Every check prints
 * its numbers, so a regression shows how the response got worse, not only that it did.
 */
final class CityChecksStress {
    private CityChecksStress() {}

    /** The arrest mechanic and the fights around it, each from a fresh scene (CITY_ONLY=allArrest). */
    static void arrestSet() {
        CityChecks004.fresh(); arrestOneStar();
        CityChecks004.fresh(); arrestBeaten();
        CityChecks004.fresh(); npcSubdued();
        CityChecks004.fresh(); npcKnockedOut();
        CityChecks004.fresh(); deadSuspect();
        CityChecks004.fresh(); deathClearsWanted();
        CityChecks004.fresh(); wantedHeat();
        CityChecks004.fresh(); fixesBatch();
        CityChecks004.fresh(); arrestResist();
        CityChecks004.fresh(); arrestComply();
        CityChecks004.fresh(); escortToCell();
        CityChecks004.fresh(); arrestStress();
        CityChecks004.fresh(); resistBreakouts();
        CityChecks004.fresh(); canineRecall();
        CityChecks004.fresh(); emsScenes();
        CityChecksHeist.burglary();
        CityChecks004.fresh(); escortStress();
        CityChecks004.fresh(); handContact();
        CityChecks004.fresh(); streetFight();
        CityChecks004.fresh(); armedGroup();
        CityChecks004.fresh(); breachDoctrine();
        CityChecks004.fresh(); takedowns();
        CityChecks004.fresh(); npcTakedowns();
    }
    static void all() {
        CityChecks004.fresh(); civilianShot();
        CityChecks004.fresh(); witnessedKilling();
        CityChecks004.fresh(); fleeingSuspect();
        CityChecks004.fresh(); activeShooter();
        CityChecks004.fresh(); twoIncidents();
        CityChecks004.fresh(); armedGroup();
        CityChecks004.fresh(); breachDoctrine();
        CityChecks004.fresh(); streetFight();
        CityChecks004.fresh(); lifeSweep();
        CityChecks004.fresh(); shopTalk();
        CityChecks004.fresh(); handContact();
        CityChecks004.fresh(); arrestOneStar();
        CityChecks004.fresh(); arrestBeaten();
        CityChecks004.fresh(); npcSubdued();
        CityChecks004.fresh(); npcKnockedOut();
        CityChecks004.fresh(); deadSuspect();
        CityChecks004.fresh(); deathClearsWanted();
        CityChecks004.fresh(); arrestResist();
        CityChecks004.fresh(); arrestComply();
        CityChecks004.fresh(); escortToCell();
        CityChecks004.fresh(); arrestStress();
        CityChecks004.fresh(); resistBreakouts();
        CityChecks004.fresh(); canineRecall();
        CityChecks004.fresh(); emsScenes();
        CityChecksHeist.burglary();
        CityChecks004.fresh(); escortStress();
    }

    /** A crowd on a street at midday, the player well back (the incident is not about them), the police moved away. */
    static float[] scene(int crowd, List<Npc> people) {
        CityChecksEvents.bind();
        c.loadout.holsterHand(); c.klasp.aimHeld = false;
        CityChecksEvents.hour(13);
        float[] p = CityChecks005.clearSpot(DevCity.spawnX + 34, DevCity.spawnZ + 10, 6, 6);
        g.teleport(g.player, p[0] - 38, DevCity.FLOOR, p[1]); t.frames(4);
        for (int i = 0; i < crowd; i++) {
            double a = i * 2 * Math.PI / crowd;
            float x = p[0] + (float) Math.sin(a) * (3 + i % 3 * 2), z = p[1] + (float) Math.cos(a) * (3 + i % 3 * 2);
            people.add(dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, x, z, 0));
        }
        t.frames(10);
        return p;
    }
    static boolean down(Npc n) { return !n.alive || c.recovery.isDowned(n) || g.law.inCustody(n); }

    /**
     * An active shooter in a crowd. What real police do, and what is graded: they go toward the gunfire rather than
     * wait; they shoot only at the shooter, never through bystanders or each other (crossfire discipline); they move
     * and fight from cover; and they stop it. The response is timed from the first shot.
     */
    static void activeShooter() {
        t.section("Stress: an active shooter in a crowd");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(8, crowd);
        Npc gunman = dark.ai.People.make(g, dark.ai.People.Kind.BERSERKER, p[0] + 1, p[1] + 1, 0);
        gunman.hostileToPlayer = false;
        int hits0 = c.firearms.hitLog.size();
        double start = g.time, firstShot = -1, firstOfficer = -1, stopped = -1;
        Set<Long> responders = new HashSet<>();
        Set<String> tactics = new HashSet<>(), outcomes = new java.util.TreeSet<>();
        g.reviewCam = new float[]{p[0] + 14, DevCity.FLOOR + 7, p[1] + 14, p[0], DevCity.FLOOR + 1, p[1]};
        boolean shot = false;
        java.util.Map<Long, Float> startDist = new java.util.HashMap<>();
        int fled = -1, calm = 0;
        for (int i = 0; i < 60 * 180; i++) {
            t.frames(1);
            if (firstShot < 0 && c.firearms.firedBy.getOrDefault(gunman.id, 0L) > 0) { firstShot = g.time; for (Npc n : crowd) startDist.put(n.id, n.distTo(gunman)); }
            // the crowd, eight seconds after the first shot: who got away from the gunfire or into cover
            if (fled < 0 && firstShot > 0 && g.time - firstShot > 8) {
                fled = 0;
                for (Npc n : crowd) {
                    if (down(n)) continue;
                    boolean away = n.distTo(gunman) > startDist.getOrDefault(n.id, 0f) + 3 || n.goal == rpg.ai.Brain.Goal.FLEE || n.goal == rpg.ai.Brain.Goal.HIDE || n.goal == rpg.ai.Brain.Goal.SHELTER;
                    if (away) fled++; else { calm++; System.out.printf("    (stress) %s stayed: goal %s, '%s', %.1f m from the gunman%n", n.name, n.goal, n.lastOutcome, n.distTo(gunman)); }
                }
            }
            for (Npc n : g.npcs) {
                if (!n.watch() && !n.soldier || !n.alive || !n.loaded) continue;
                if (n.distTo(gunman) < 35) { responders.add(n.id); if (firstOfficer < 0) firstOfficer = g.time; }
                if (n.distTo(gunman) < 40 && n.lastOutcome != null) {
                    String o = n.lastOutcome;
                    if (n.goal == rpg.ai.Brain.Goal.FIGHT) outcomes.add(o);
                    if (o.contains("cover")) tactics.add("cover");
                    if (o.contains("flank") || o.contains("angle") || o.contains("round the crowd") || o.contains("step aside")) tactics.add("angle");
                    if (o.contains("support") || o.contains("front")) tactics.add("bounding");
                }
            }
            if (!shot && firstOfficer > 0 && g.time - firstOfficer > 3) { t.shot("stress-active-shooter"); shot = true; }
            // (stopped quickly, the crowd is still watched to its eight-second mark)
            if (stopped < 0 && down(gunman)) stopped = g.time;
            if (stopped >= 0 && (fled >= 0 || firstShot < 0)) break;
        }
        g.reviewCam = null;
        // the after-action record: who the police hit
        int policeHits = 0, onShooter = 0, onBystanders = 0, onPolice = 0, byShooter = 0;
        for (int i = hits0; i < c.firearms.hitLog.size(); i++) {
            long[] h = c.firearms.hitLog.get(i);
            var by = g.actor(h[0]); var hit = g.actor(h[1]);
            if (h[0] == gunman.id) { byShooter++; continue; }
            if (!(by instanceof Npc o) || !(o.watch() || o.soldier)) continue;
            policeHits++;
            if (h[1] == gunman.id) onShooter++;
            else if (hit instanceof Npc v && (v.watch() || v.soldier)) onPolice++;
            else onBystanders++;
        }
        int hurt = 0; for (Npc n : crowd) if (down(n)) hurt++;
        System.out.println("    (stress) what the responders were doing: " + outcomes);
        System.out.printf("    (stress) first shot %.1fs, police on scene %.1fs after it, stopped %.1fs after it; %d responder(s); police hits %d (shooter %d, bystanders %d, police %d); the gunman hit %d; %d of %d bystanders down; tactics %s; gunman %s%n",
                firstShot < 0 ? -1 : firstShot - start, firstOfficer < 0 || firstShot < 0 ? -1 : firstOfficer - firstShot, stopped < 0 || firstShot < 0 ? -1 : stopped - firstShot,
                responders.size(), policeHits, onShooter, onBystanders, onPolice, byShooter, hurt, crowd.size(), tactics,
                gunman.alive ? (g.law.inCustody(gunman) ? "in custody" : "free") : c.recovery.isDowned(gunman) ? "down" : "dead");
        System.out.printf("    (stress) the crowd at 8 s: %d got away or into cover, %d stayed%n", Math.max(0, fled), calm);
        t.need("the crowd runs from gunfire or takes cover (" + Math.max(0, fled) + " of " + (Math.max(0, fled) + calm) + ")", fled >= 0 && fled * 10 >= (fled + calm) * 7);
        t.need("the police respond to gunfire in the street", !responders.isEmpty());
        t.need("the shooter is stopped within three minutes", stopped > 0);
        t.need("no police round strikes a bystander (crossfire discipline)", onBystanders == 0);
        t.need("no police round strikes another officer", onPolice == 0);
        t.need("officers use cover or angles in the gunfight, not a stand-up duel (" + tactics + ")", !tactics.isEmpty() || stopped > 0 && stopped - Math.max(firstShot, start) < 8);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
    }

    /**
     * An unarmed resident who robbed someone, seen by an officer, and runs. Real police: a foot chase and radio calls,
     * no gun drawn on someone who is not armed, and the suspect taken alive - cuffed, or given first aid if hurt.
     */
    static void fleeingSuspect() {
        t.section("Stress: an unarmed suspect runs");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(3, crowd);
        int alive = 0, custody = 0, gunsOut = 0, runs = 0, rounds = 3;
        for (int round = 0; round < 3; round++) {
            Npc crook = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 3, p[1] - 3, 0);
            Npc victim = crowd.get(round % crowd.size());
            // a free patrol officer (one still booking the last thief is busy, as they would be)
            Npc cop = null;
            for (Npc n : g.npcs) if (c.apprehension.free(n) && (cop == null || n.distTo(crook) < cop.distTo(crook))) cop = n;
            if (cop == null) { System.out.println("    (stress) no free officer for thief " + (round + 1)); break; }
            g.teleport(cop, crook.x - 8, DevCity.FLOOR, crook.z); t.frames(2); g.teleport(cop, crook.x - 8, DevCity.FLOOR, crook.z);
            cop.yaw = cop.wantYaw = (float) Math.atan2(-(crook.x - cop.x), -(crook.z - cop.z)); cop.duty = null; cop.hunt = null; cop.fightTarget = 0;
            // (an officer standing on the street watching it: their eyes settled on the new spot before the theft)
            var watch = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, cop.x, cop.z, cop.yaw, false, g.time + 3, "watching the street");
            watch.target = crook.id; cop.duty = watch;
            t.frames(40);
            // (scenario) the officer is looking at the street when it happens: a test about the chase, not the sighting
            if (!g.ai.canSee(cop, crook)) { cop.yaw = cop.wantYaw = (float) Math.atan2(-(crook.x - cop.x), -(crook.z - cop.z)); cop.duty = watch; watch.until = g.time + 3; t.frames(30); }
            int saw = g.law.crime(crook, "THEFT", victim.id, 60, null, g.state.newRequestId());
            if (saw == 0) { System.out.println("    (stress) nobody saw theft " + (round + 1) + "; the round does not count"); g.ai.discard(crook); rounds--; continue; }
            System.out.printf("    (stress) the theft: %d saw it; officer %s at %.1f m, sees %s, goal %s, facing off by %.2f%n", saw, cop.name, cop.distTo(crook), g.ai.canSee(cop, crook), cop.goal,
                    Math.abs(rpg.actor.Actor.wrap((float) Math.atan2(-(crook.x - cop.x), -(crook.z - cop.z)) - cop.yaw)));
            boolean drawn = false;
            for (int i = 0; i < 60 * 120 && !g.law.inCustody(crook) && crook.alive; i++) {
                t.frames(1);
                var k = c.apprehension.cases.get(crook.id);
                if (k != null && k.step == dark.law.Apprehension.Step.FLEE) runs++;
                for (Npc n : g.npcs) if (n.watch() && n.alive && n.loaded && n.distTo(crook) < 25 && dark.item.CityItems.firearm(n.main()) && n.fightTarget == crook.id) drawn = true;
            }
            if (round == 0) {
                var in = c.enforcement.incidents.values().stream().filter(x -> x.truth() == crook.id).findFirst().orElse(null);
                var l = in == null ? null : in.links.get(crook.id);
                var k = c.apprehension.cases.get(crook.id);
                System.out.printf("    (stress) first thief: incident %s discovered %s pursuit %s tier %d, apprehension log %s, link %s, case %s, cop %.1f m sees %s%n", in == null ? "none" : in.id + "/" + in.kind, in != null && in.discovered, in == null ? "-" : in.pursuit, in == null ? 0 : in.tier, c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 4), c.apprehension.log.size()),
                        l == null ? "-" : l.stage + " " + l.sources.keySet(), k == null ? "none" : k.step + " '" + k.answer + "'", cop.distTo(crook), g.ai.canSee(cop, crook));
            }
            if (round > 0) System.out.println("    (stress) thief " + (round + 1) + ": " + c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 4), c.apprehension.log.size()));
            if (crook.alive || c.recovery.isDowned(crook)) alive++;
            if (g.law.inCustody(crook)) custody++;
            if (drawn) gunsOut++;
        }
        System.out.printf("    (stress) %d thieves: %d alive, %d in custody, %d with a gun drawn on them, %d frame(s) of running%n", rounds, alive, custody, gunsOut, runs);
        t.need("every unarmed suspect is taken alive", alive == rounds && rounds >= 2);
        t.need("no officer fights an unarmed suspect with a gun", gunsOut == 0);
        t.need("most of them end in custody within two minutes (" + custody + " of " + rounds + ")", custody * 3 >= rounds * 2);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
    }

    /** One live round. After that, no forced reports, heat, dispatch or resolution. */
    static void civilianShot() {
        t.section("Stress: player shoots a civilian and waits for police");
        List<Npc> crowd = new ArrayList<>();
        float[] at = scene(6,crowd);
        var p = g.player;
        g.teleport(p,at[0],DevCity.FLOOR,at[1]);
        t.frames(5);
        Npc victim = crowd.get(new java.util.Random(Long.getLong("shot.seed",17L)).nextInt(crowd.size()));
        for (Npc w : crowd) w.yaw=w.wantYaw=(float)Math.atan2(w.x-p.x,w.z-p.z);
        prep(Prep.ARMED);
        p.eq.get(rpg.item.ItemDef.Slot.MAIN).charges=1;
        var cam=g.controller;
        cam.cx=p.x; cam.cy=p.eyeY(); cam.cz=p.z;
        cam.fx=victim.x-p.x; cam.fy=victim.y+1.12f-cam.cy; cam.fz=victim.z-p.z;
        Set<Long> prior=new HashSet<>(c.enforcement.incidents.keySet());
        int before=c.firearms.hitLog.size();
        boolean fired=c.firearms.fire(p,0,0);
        t.need("the round hits the selected civilian",fired && c.firearms.hitLog.size()>before
                && c.firearms.hitLog.getLast()[1]==victim.id);
        var e=c.enforcement;
        Set<Long> cases=new HashSet<>(), responders=new HashSet<>();
        int peak=0, quiet=0;
        boolean marked=false;
        for(int sec=1;sec<=360 && quiet<10;sec++) {
            for(int frame=0;frame<60;frame++) {
                t.frames(1);
                peak=Math.max(peak,e.stars());
            }
            for(var in:e.incidents.values()) if(!prior.contains(in.id) && in.truth()==p.id && in.discovered) cases.add(in.id);
            boolean active=false;
            for(var pm:e.perimeters) if(cases.contains(pm.incident) && pm.active()
                    && (pm.type.equals("SCENE") || pm.type.equals("INVESTIGATION"))) {
                marked=active=true;
                responders.addAll(pm.units);
            }
            for(Npc n:g.npcs) if(n.duty!=null && cases.contains(n.duty.incident)) {
                if(n.watch()) responders.add(n.id);
                active=true;
            }
            for(var assignment:e.assigned.entrySet()) if(cases.contains(assignment.getValue())) {
                responders.add(assignment.getKey());
                active=true;
            }
            for(long caseId:cases) {
                var incident=e.incidents.get(caseId);
                if(incident!=null && incident.tasks.stream().anyMatch(task->!task.done() && task.officer!=0 && e.busy(task.officer))) active=true;
            }
            quiet=marked && !active && peak>0 && e.stars()==0 ? quiet+1 : 0;
            if(sec==1 || sec%30==0 || quiet==10) System.out.printf("  shot %ds victim=%d cases=%s stars=%d peak=%d responders=%s active=%s%n",sec,victim.id,cases,e.stars(),peak,responders,active);
            if(sec%30==0) {
                System.out.println("    standoff="+c.standoff.state+" arrest="+c.arrests.phase+" player alive="+p.alive+" drawn="+(c.loadout.drawn()!=null));
                for(long id:responders) if(g.actor(id) instanceof Npc n)
                    System.out.printf("    %s %s %.1fm %s%n",n.name,n.goal,n.distTo(p),n.duty==null?n.lastOutcome:n.duty.why);
            }
            if(sec==1 || quiet==10) t.shot("civilian-shot-"+sec);
        }
        t.need("witnessed shooting earns wanted stars",peak>0);
        t.need("police respond to a marked scene",marked && !responders.isEmpty());
        t.need("heat, duties and scene boundaries stay clear for ten seconds",quiet==10);
        boolean patrol=false;
        for(int i=0;i<60 && !patrol;i++) {
            for(long id:responders) if(g.actor(id) instanceof Npc n && n.watch() && n.alive &&
                    n.duty==null && n.fightTarget==0 && n.hunt==null && n.goal==rpg.ai.Brain.Goal.PATROL) patrol=true;
            if(!patrol) t.frames(60);
        }
        for(long id:responders) if(g.actor(id) instanceof Npc n)
            System.out.println("  responder "+n.name+" "+n.goal+" duty="+(n.duty==null?"none":n.duty.why));
        t.need("a responding officer returns to patrol",patrol);
    }

    static void witnessedKilling() {
        t.section("Stress: civilian reports a killing and police clear the street");
        List<Npc> crowd = new ArrayList<>();
        float[] at = scene(5,crowd);
        Npc killer = dark.ai.People.make(g,dark.ai.People.Kind.CIVILIAN,at[0],at[1],0);
        Npc victim = dark.ai.People.make(g,dark.ai.People.Kind.CIVILIAN,at[0]+1,at[1],0);
        t.frames(6);
        for (Npc w : crowd) w.yaw=w.wantYaw=(float)Math.atan2(w.x-killer.x,w.z-killer.z);
        g.combat.bleedOut(victim,killer.id);
        var e = c.enforcement;
        var in = e.incidents.values().stream().filter(i->i.truth()==killer.id && i.kind.equals("MURDER")).findFirst().orElse(null);
        t.need("NPC killing creates a murder incident",!victim.alive && in!=null);
        if (in==null) return;
        boolean reported=false, staffed=false, closed=false;
        for (int second=0;second<240;second++) {
            t.frames(60);
            reported |= in.reports.stream().anyMatch(r->r.source.startsWith("witness:"));
            boolean active=false;
            for(var pm:e.perimeters) if(pm.incident==in.id && pm.type.equals("SCENE") && pm.active()) {
                active=true;
                if (!staffed && !pm.units.isEmpty()) {
                    staffed=true;
                    g.reviewCam=new float[]{at[0]+6,DevCity.FLOOR+5,at[1]+7,at[0],DevCity.FLOOR+1,at[1]};
                    try { t.shot("murder-response"); } finally { g.reviewCam=null; }
                }
            }
            if (second%30==0) System.out.println("  murder "+second+"s "+in.pursuit+" reports "+in.reports.stream().map(r->r.source).toList()+" staffed "+staffed+" tasks "+e.investigationProgress(in));
            if (staffed && !active && g.npcs.stream().noneMatch(n->n.duty!=null && n.duty.incident==in.id &&
                    (n.duty.kind==rpg.ai.Duty.Kind.SCENE || n.duty.kind==rpg.ai.Duty.Kind.MOVE_ASIDE))) { closed=true; break; }
        }
        t.need("a civilian reports the killing",reported);
        t.need("officers attend the crime scene",staffed);
        t.need("police release the scene and bystanders",closed);
    }

    static void twoIncidents() {
        t.section("Stress: two incidents at once");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(4, crowd);
        float[] q = CityChecks005.clearSpot(p[0] - 30, p[1] + 40, 6, 6);
        for (int i = 0; i < 4; i++) { double a = i * Math.PI / 2; crowd.add(dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, q[0] + (float) Math.sin(a) * 4, q[1] + (float) Math.cos(a) * 4, 0)); }
        t.frames(10);
        Npc a = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 2, p[1] - 2, 0);
        Npc b = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, q[0] - 2, q[1] - 2, 0);
        t.frames(20);
        // (each scene's bystanders looking on: an unseen theft is a different check)
        for (Npc w : crowd) { Npc thief = w.distTo(a) < w.distTo(b) ? a : b; w.yaw = w.wantYaw = (float) Math.atan2(-(thief.x - w.x), -(thief.z - w.z)); }
        t.frames(2);
        int sa = g.law.crime(a, "THEFT", crowd.get(0).id, 60, null, g.state.newRequestId());
        int sb = g.law.crime(b, "THEFT", crowd.get(crowd.size() - 1).id, 60, null, g.state.newRequestId());
        Set<Long> onA = new HashSet<>(), onB = new HashSet<>();
        double start = g.time, firstA = -1, firstB = -1;
        boolean shared = false;
        for (int i = 0; i < 60 * 150; i++) {
            t.frames(1);
            var ka = c.apprehension.cases.get(a.id); var kb = c.apprehension.cases.get(b.id);
            if (ka != null) { onA.addAll(ka.officers); if (firstA < 0 && !ka.officers.isEmpty()) firstA = g.time; }
            if (kb != null) { onB.addAll(kb.officers); if (firstB < 0 && !kb.officers.isEmpty()) firstB = g.time; }
            if (ka != null && kb != null) for (long id : ka.officers) if (kb.officers.contains(id)) shared = true;
            boolean doneA = ka == null && firstA >= 0 || g.law.inCustody(a), doneB = kb == null && firstB >= 0 || g.law.inCustody(b);
            if (doneA && doneB) break;
        }
        var ka = c.apprehension.cases.get(a.id); var kb = c.apprehension.cases.get(b.id);
        System.out.printf("    (stress) witnesses %d and %d; officers on A %s (first %.1fs), on B %s (first %.1fs); A %s, B %s; log %s%n", sa, sb, onA, firstA < 0 ? -1 : firstA - start, onB, firstB < 0 ? -1 : firstB - start,
                g.law.inCustody(a) ? "in custody" : ka == null ? "no case" : ka.step, g.law.inCustody(b) ? "in custody" : kb == null ? "no case" : kb.step,
                c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 6), c.apprehension.log.size()));
        for (Npc x : new Npc[]{a, b}) {
            var inc = c.enforcement.incidents.values().stream().filter(v -> v.truth() == x.id).findFirst().orElse(null);
            var l = inc == null ? null : inc.links.get(x.id);
            System.out.printf("    (stress) %s: incident %s discovered %s, link %s%n", x.name, inc == null ? "none" : inc.id + "/" + inc.pursuit, inc != null && inc.discovered, l == null ? "-" : l.stage + " " + l.sources.keySet());
        }
        t.need("both incidents get officers of their own", !onA.isEmpty() && !onB.isEmpty());
        t.need("no officer is on both cases at the same time", !shared);
        t.need("both are worked within a minute of the reports", firstA >= 0 && firstA - start < 60 && firstB >= 0 && firstB - start < 60);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
        for (Npc n : new Npc[]{a, b}) if (n.alive && !g.law.inCustody(n)) g.ai.discard(n);
    }

    /**
     * Three armed Family men open up on an officer in a street with people in it. Graded on the gunfight: backup comes,
     * officers fight from cover and angles, nobody in the crowd is hit by police fire, and the shooters are stopped.
     */
    static void armedGroup() {
        t.section("Stress: an armed group opens fire on an officer");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(6, crowd);
        Npc cop = CityChecks.npc("officer");
        // the officer 11 m off, somewhere the group can actually see him from (not behind a corner or a parked stall)
        float[] at = {p[0] - 11, p[1]};
        for (int k = 0; k < 16; k++) {
            double a = Math.PI + k * Math.PI / 8;
            float[] q = CityChecks005.clearSpot(p[0] + 2 + (float) Math.cos(a) * 11, p[1] + (float) Math.sin(a) * 11, 2, 2);
            if (g.vox.sight(p[0] + 2, DevCity.FLOOR + 1.5f, p[1], q[0], DevCity.FLOOR + 1.5f, q[1]) && Math.hypot(q[0] - p[0] - 2, q[1] - p[1]) > 7) { at = q; break; }
        }
        g.teleport(cop, at[0], DevCity.FLOOR, at[1]); t.frames(2);
        cop.duty = null; cop.hunt = null; cop.fightTarget = 0;
        List<Npc> gang = new ArrayList<>();
        for (int i = 0; i < 3; i++) gang.add(dark.ai.People.make(g, dark.ai.People.Kind.MAFIA, p[0] + 2, p[1] - 2 + i * 2, 0));
        t.frames(10);
        // (they have seen the officer: facing him when they decide to open up)
        for (Npc m : gang) { m.hostileToPlayer = false; m.yaw = m.wantYaw = (float) Math.atan2(-(cop.x - m.x), -(cop.z - m.z)); }
        t.frames(20);
        // (as a gunman who decides to open up does: the pistol out, on the officer, until it is settled - dark.ai.Rampage)
        for (Npc m : gang) { g.ai.provoked(m, cop); m.provokedUntil = g.time + 600; m.cs.lastAttacker = cop.id; m.cs.lastHurt = g.time; c.policeArms.ready(m, cop); }
        int hits0 = c.firearms.hitLog.size();
        double start = g.time, stopped = -1;
        Set<Long> responders = new HashSet<>();
        Set<String> tactics = new HashSet<>();
        g.reviewCam = new float[]{p[0] - 4, DevCity.FLOOR + 9, p[1] + 16, p[0] - 6, DevCity.FLOOR + 1, p[1]};
        boolean shot = false;
        Set<Long> fired = new HashSet<>();
        for (int i = 0; i < 60 * 180; i++) {
            t.frames(1);
            for (Npc m : gang) if (c.policeArms.firedRecently(m)) fired.add(m.id);
            for (Npc n : g.npcs) {
                if (!(n.watch() || n.soldier) || !n.alive || !n.loaded || n.distTo(p[0], p[1]) > 40) continue;
                responders.add(n.id);
                String o = n.lastOutcome;
                if (o == null) continue;
                if (o.contains("cover")) tactics.add("cover");
                if (o.contains("flank") || o.contains("angle") || o.contains("step aside")) tactics.add("angle");
            }
            if (!shot && g.time - start > 8) {
                t.shot("stress-armed-group"); shot = true;
                for (Npc m : gang) System.out.printf("    (stress) %s: goal %s target %s (%.1f m from the officer) outcome '%s' main %s provoked %s sees %s%n", m.name, m.goal, g.nameOf(m.fightTarget), m.distTo(cop), m.lastOutcome, m.main() == null ? "-" : m.main().name, m.provokedBy == cop.id, g.ai.canSee(m, cop));
                System.out.printf("    (stress) officer %s: goal %s target %s, alive %s, custody %s%n", cop.name, cop.goal, g.nameOf(cop.fightTarget), cop.alive, g.law.inCustody(cop));
            }
            // the ones who fired are the shooters: anyone who only drew and ran is not one, and is not graded here
            boolean all = !fired.isEmpty(); for (Npc m : gang) if (fired.contains(m.id) && !down(m)) all = false;
            if (all) { stopped = g.time; break; }
        }
        g.reviewCam = null;
        int onBystanders = 0, onPolice = 0, onGang = 0;
        Set<Long> gangIds = new HashSet<>(); for (Npc m : gang) gangIds.add(m.id);
        for (int i = hits0; i < c.firearms.hitLog.size(); i++) {
            long[] h = c.firearms.hitLog.get(i);
            if (!(g.actor(h[0]) instanceof Npc o) || !(o.watch() || o.soldier)) continue;
            if (gangIds.contains(h[1])) onGang++;
            else if (g.actor(h[1]) instanceof Npc v && (v.watch() || v.soldier)) {
                onPolice++;
                System.out.printf("    (diag) %s's round struck officer %s (%.1f m from the shooter, at %.1f m from the shooter's target, alive %s)%n", o.name, v.name, o.distTo(v),
                        g.actor(o.fightTarget) == null ? -1f : v.distTo(g.actor(o.fightTarget)), v.alive);
            }
            else {
                onBystanders++;
                var v = g.actor(h[1]);
                System.out.printf("    (diag) %s's round struck %s (%s, %.1f m from the shooter, hostile %s, goal %s)%n", o.name, v == null ? "#" + h[1] : v.name,
                        v instanceof Npc vn ? vn.role : "player", v == null ? -1f : o.distTo(v), v != null && g.ai.hostile(o, v), v instanceof Npc vn ? vn.goal : "-");
            }
        }
        int gangDown = 0; for (Npc m : gang) if (down(m)) gangDown++;
        int copsDown = 0; for (long id : responders) if (g.actor(id) instanceof Npc n && (!n.alive || c.recovery.isDowned(n))) copsDown++;
        System.out.printf("    (stress) %d of the group fired: %s%n", fired.size(), gang.stream().map(m -> m.name + (fired.contains(m.id) ? " fired" : " held") + (down(m) ? ", down" : ", up") + " seen by police " + c.enforcement.named(m.id)).toList());
        System.out.printf("    (stress) %d responder(s), %d down; gang %d of 3 stopped in %.1fs; police hits on the gang %d, bystanders %d, police %d; tactics %s; cases %s%n",
                responders.size(), copsDown, gangDown, stopped < 0 ? -1 : stopped - start, onGang, onBystanders, onPolice, tactics,
                gang.stream().map(m -> { var k = c.apprehension.cases.get(m.id); return k == null ? "-" : k.step + "/" + k.officers.size(); }).toList());
        t.need("backup comes to an officer under fire (" + responders.size() + " on scene)", responders.size() >= 3);
        t.need("no police round strikes a bystander", onBystanders == 0);
        t.need("no police round strikes another officer", onPolice == 0);
        if (stopped < 0) for (Npc m : gang) {
            if (!fired.contains(m.id) || down(m)) continue;
            var k = c.apprehension.cases.get(m.id);
            System.out.printf("    (stress) %s still up at (%.0f, %.0f), goal %s, outcome '%s'; case %s%n", m.name, m.x, m.z, m.goal, m.lastOutcome, k == null ? "none" : k.step + " last known (" + Math.round(k.lastX) + ", " + Math.round(k.lastZ) + ") ring " + k.ring);
            if (k != null) for (long id : k.officers) if (g.actor(id) instanceof Npc o) System.out.printf("      officer %s %.1f m away, sees %s, goal %s '%s'%n", o.name, o.distTo(m), g.ai.canSee(o, m), o.goal, o.lastOutcome);
            for (String l : c.apprehension.log) if (l.contains(m.name)) System.out.println("      " + l);
        }
        t.need("the shooters are stopped within three minutes", stopped > 0);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
    }

    /**
     * Search and breach by force, and the chain of command (gamefixes). The player is lost inside a shop whose front door
     * is locked. Patrol searches it their way (knock and announce, two together) and does not force the door: they ask for
     * tactical. SWAT comes, takes the building from patrol, announces, breaches and clears it two to a room with one on
     * rear security. At six stars the soldiers take the building from SWAT, who hold the perimeter.
     */
    static void breachDoctrine() {
        t.section("Stress: search and breach by force");
        g.ui.console.core.set("ai_ignore_player", "1");
        var store = DevCity.place("store");
        t.at(store.cx(), DevCity.FLOOR, store.cz(), 0);
        float[] door = c.enforcement.entrance(store);
        rpg.objects.Door front = null;
        for (var d : g.objects.doors()) if (!d.removed && !d.cellDoor && !d.fenceGate && Math.hypot(d.x - door[0], d.z - door[1]) < 2.5) front = d;
        boolean wasLocked = front != null && front.locked;
        if (front != null) { front.setOpen(g, false, null, 0); front.setLocked(g, true); }
        var in = CityChecks005.pursuit(3, "ARMED_ASSAULT");
        in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING; in.searchUntil = g.time + 900;
        // someone else inside, minding their own business: found, they are given commands and sent out to the cordon
        float[] inside = CityChecks005.clearSpot(store.cx() + 1.5f, store.cz() + 1.5f, 1, 1);
        Npc shopper = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, inside[0], inside[1], 0);
        dark.law.Enforcement.Sweep sw = null;
        java.util.Map<dark.law.Command.Force, Double> forces = new java.util.LinkedHashMap<>();
        boolean rearSecurity = false, pairs = false;
        double start = g.time;
        double six = -1;
        Boolean inAtEntry = null;   // (was the shopper still inside when the first team went in?)
        for (int i = 0; i < 60 * 480; i++) {
            t.frames(1);
            in.searchUntil = Math.max(in.searchUntil, g.time + 60);
            if (six > 0 && (i % 1800) == 0) {
                float nearest = Float.MAX_VALUE; for (Npc n : g.npcs) if (n.soldier && n.alive) nearest = Math.min(nearest, n.distTo(door[0], door[1]));
                System.out.printf("    (stress) %.0fs after six stars: %d soldier(s) on it, nearest %.0f m from the door, pursuit %s%n", g.time - six, c.military.assignedTo(in.id), nearest, in.pursuit);
            }
            if (six > 0 && g.time - six > 300) break;
            sw = c.enforcement.sweeps.get(in.id);
            if (sw != null) forces.putIfAbsent(sw.force, g.time - start);
            if (sw != null && sw.entered && inAtEntry == null) inAtEntry = store.inside(shopper.x, shopper.z);
            for (Npc n : g.npcs) if (n.duty != null && n.duty.incident == in.id && n.duty.kind == rpg.ai.Duty.Kind.CLEAR) {
                if ("SECURITY".equals(n.duty.room)) rearSecurity = true;
                for (Npc m : g.npcs) if (m != n && m.duty != null && m.duty.kind == rpg.ai.Duty.Kind.CLEAR && m.duty.incident == in.id && "ASSIGNED".equals(n.duty.room) && m.duty.stack == n.duty.stack && "ASSIGNED".equals(m.duty.room)) pairs = true;
            }
            if (i == 60 * 30) t.shot("stress-breach");
            if (six > 0) { in.stars = 6; in.peak = 6; in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING; }
            if (sw != null && sw.force == dark.law.Command.Force.SWAT && sw.entered && six < 0) {
                // the next step up while SWAT is inside: six stars, and the soldiers come to take the building over
                System.out.printf("    (stress) SWAT inside the store at %.0fs: %d breach(es), calls %s%n", g.time - start, sw.breaches, sw.calls);
                c.enforcement.devWanted(6);   // (the case confirmed by an officer, with the obligations that come with it)
                in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING;
                six = g.time;
            }
            if (sw != null && sw.force == dark.law.Command.Force.MILITARY && sw.done) break;
        }
        sw = c.enforcement.sweeps.get(in.id);
        System.out.printf("    (stress) forces on the building %s; tactical requested %s; rear security %s, pairs %s; law %s, door %s, case %s %d stars; last sweep %s%n", forces, in.tacticalRequested, rearSecurity, pairs, c.law.state, front == null ? "none" : front.locked ? "locked" : "unlocked", in.pursuit, in.stars,
                sw == null ? "none" : sw.force + " done " + sw.done + ", " + sw.breaches + " breach(es), " + sw.flashbangs + " flashbang(s), " + sw.frags + " grenade(s), calls " + sw.calls);
        t.need("patrol searches the building first, and does not force the locked door: they ask for tactical", forces.containsKey(dark.law.Command.Force.PATROL) && in.tacticalRequested);
        if (front == null || front.locked) {
            StringBuilder others = new StringBuilder();
            for (var o : c.enforcement.incidents.values()) if (o != in && o.stars > 0 && o.pursuit != dark.law.Enforcement.Pursuit.RESOLVED && o.pursuit != dark.law.Enforcement.Pursuit.DORMANT)
                others.append(String.format("[%d %s %d stars %s] ", o.id, o.kind, o.stars, o.pursuit));
            StringBuilder team = new StringBuilder();
            for (Npc n : g.npcs) if (n.duty != null && n.duty.kind == rpg.ai.Duty.Kind.CLEAR) team.append(String.format("%s %s %s %s; ", n.name, n.duty.room, n.duty.arrived() ? "there" : String.format("%.0f m off", Math.hypot(n.x - n.duty.x, n.z - n.duty.z)), n.duty.incident == in.id ? "" : "(other case)"));
            System.out.printf("    (diag) breach: sweep %s, other live cases %s, the team %s%n", sw == null ? "none" : sw.force + " stacked " + sw.stacked + " entered " + sw.entered, others, team);
        }
        t.need("SWAT takes the building over from patrol and breaches it", forces.containsKey(dark.law.Command.Force.SWAT) && front != null && !front.locked);
        t.need("SWAT clears two to a room with rear security", pairs && rearSecurity);
        var last = c.enforcement.sweeps.get(in.id);
        System.out.printf("    (stress) the shopper: inside when the team went in %s, ordered out %s, now %s the store%n", inAtEntry, last != null && last.ordered.contains(shopper.id), store.inside(shopper.x, shopper.z) ? "inside" : "outside");
        t.need("nobody but the suspect is left inside: anyone found is ordered out (or has already fled the noise)", !store.inside(shopper.x, shopper.z) && (!Boolean.TRUE.equals(inAtEntry) || last != null && last.ordered.contains(shopper.id) || !shopper.alive || shopper.goal == rpg.ai.Brain.Goal.FLEE || shopper.goal == rpg.ai.Brain.Goal.HIDE || shopper.fearOf != 0));
        g.ai.discard(shopper);
        t.need("a device goes in ahead of the entry team (a flashbang, or the soldiers' grenade)", sw != null && sw.flashbangs + sw.frags >= 1);
        t.need("at six stars the soldiers take the building from SWAT", forces.containsKey(dark.law.Command.Force.MILITARY));
        if (front != null) front.setLocked(g, wasLocked);
        g.ui.console.core.set("ai_ignore_player", "0");
        c.enforcement.devWanted(0);
    }

    /**
     * Two residents come to blows in a street with people about. Graded as real life goes: it is seen and called in, the
     * police come and break it up and take the one who is still swinging (or both), nobody draws a gun on two people
     * fighting with their fists, and nobody dies of it.
     */
    static void streetFight() {
        t.section("Stress: a fistfight in the street");
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(5, crowd);
        Npc a = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 1, p[1], 0);
        Npc b = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] - 1, p[1], 0);
        t.frames(10);
        a.yaw = a.wantYaw = (float) Math.atan2(-(b.x - a.x), -(b.z - a.z)); b.yaw = b.wantYaw = (float) Math.atan2(-(a.x - b.x), -(a.z - b.z));
        g.ai.provoked(a, b); g.ai.provoked(b, a);
        int hits0 = c.firearms.hitLog.size();
        double start = g.time, firstBlow = -1, firstOfficer = -1, settled = -1;
        boolean gun = false;
        for (int i = 0; i < 60 * 180; i++) {
            t.frames(1);
            if (firstBlow < 0 && (a.cs.lastAttacker == b.id || b.cs.lastAttacker == a.id)) firstBlow = g.time;
            for (Npc n : g.npcs) if (n.watch() && n.alive && n.loaded && (n.distTo(a) < 25 || n.distTo(b) < 25)) {
                if (firstOfficer < 0) firstOfficer = g.time;
                if (dark.item.CityItems.firearm(n.main()) && (n.fightTarget == a.id || n.fightTarget == b.id)) gun = true;
            }
            boolean aOut = !a.alive || c.recovery.isDowned(a) || g.law.inCustody(a), bOut = !b.alive || c.recovery.isDowned(b) || g.law.inCustody(b);
            boolean quiet = a.fightTarget != b.id && b.fightTarget != a.id;
            if (firstOfficer > 0 && (g.law.inCustody(a) || g.law.inCustody(b)) && (quiet || aOut && bOut)) { settled = g.time; break; }
        }
        int shots = c.firearms.hitLog.size() - hits0;
        System.out.printf("    (stress) first blow %.1fs, police there %.1fs, settled %.1fs; %s %s, %s %s; police shots that hit %d; log %s%n",
                firstBlow < 0 ? -1 : firstBlow - start, firstOfficer < 0 ? -1 : firstOfficer - start, settled < 0 ? -1 : settled - start,
                a.name, a.alive ? g.law.inCustody(a) ? "in custody" : "free" : "dead", b.name, b.alive ? g.law.inCustody(b) ? "in custody" : "free" : "dead", shots,
                c.apprehension.log.subList(Math.max(0, c.apprehension.log.size() - 5), c.apprehension.log.size()));
        t.need("the two actually fight", firstBlow > 0);
        t.need("the police come to a fight in the street", firstOfficer > 0);
        t.need("nobody draws a gun on a fistfight", !gun);
        t.need("both fighters live", (a.alive || c.recovery.isDowned(a)) && (b.alive || c.recovery.isDowned(b)));
        if (settled < 0) for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && (o.distTo(a) < 40 || o.distTo(b) < 40))
            System.out.printf("    (diag) officer %s: %.1f m from %s (sees %s), %.1f m from %s (sees %s); free %s, goal %s, duty %s, '%s'%n", o.name, o.distTo(a), a.name, g.ai.canSee(o, a),
                    o.distTo(b), b.name, g.ai.canSee(o, b), c.apprehension.free(o), o.goal, o.duty == null ? "-" : o.duty.kind + " " + o.duty.why, o.lastOutcome);
        t.need("it ends with an arrest within three minutes", settled > 0);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
        for (Npc n : new Npc[]{a, b}) if (n.alive && !g.law.inCustody(n)) g.ai.discard(n);
    }

    /**
     * Everyone, for two minutes of an ordinary afternoon: nobody should be stuck - standing still with somewhere to be,
     * their route failing again and again. Lists anyone who is, with what they were trying to do.
     */
    static void lifeSweep() {
        t.section("Stress: two minutes of everyone's afternoon");
        CityChecksEvents.hour(15);
        java.util.Map<Long, float[]> from = new java.util.HashMap<>();
        java.util.Map<Long, Integer> stuckFrames = new java.util.HashMap<>();
        int sampled = 0;
        for (int i = 0; i < 60 * 120; i++) {
            t.frames(1);
            if (i % 60 != 0) continue;
            for (Npc n : g.npcs) {
                if (!n.alive || !n.loaded || g.law.inCustody(n) || c.recovery.isDowned(n)) continue;
                float[] was = from.put(n.id, new float[]{n.x, n.z});
                if (was == null) continue;
                boolean moved = Math.hypot(n.x - was[0], n.z - was[1]) > 0.3;
                // (someone at their post - arrived at a scene, at a desk - is not stuck, whatever the engine's agent last said:
                // only those trying to get somewhere count)
                String o = n.lastOutcome == null ? "" : n.lastOutcome;
                boolean posted = n.duty != null && n.duty.arrivedAt >= 0 || o.contains("holding nearest");   // (settled on a duty: at their post)
                boolean wants = !posted && (n.hasGoalPos || n.failStreak > 2 || o.startsWith("paused") || o.startsWith("on the way") || o.startsWith("heading"));
                if (!moved && wants && (n.stuck || n.failStreak > 2)) stuckFrames.merge(n.id, 1, Integer::sum);
            }
        }
        sampled = from.size();
        List<String> stuck = new ArrayList<>();
        for (var e : stuckFrames.entrySet()) if (e.getValue() >= 20 && g.actor(e.getKey()) instanceof Npc n)
            stuck.add(String.format("%s (%s, '%s', at %.0f,%.0f, streak %d)", n.name, n.goal, n.lastOutcome, n.x, n.z, n.failStreak));
        for (var e : stuckFrames.entrySet()) if (e.getValue() >= 20 && g.actor(e.getKey()) instanceof Npc n) {
            StringBuilder doors = new StringBuilder();
            for (var d : g.objects.doors()) if (!d.removed && (Math.hypot(d.x - n.gx, d.z - n.gz) < 15 || Math.hypot(d.x - n.x, d.z - n.z) < 4)) doors.append(String.format(" [door %.0f,%.0f %s%s%s]", d.x, d.z, d.locked ? "locked" : "unlocked", d.keeps(n.id) ? " theirs" : "", d.open ? " open" : ""));
            System.out.printf("    (diag) %s stuck at %.1f,%.1f,%.1f wanting %.1f,%.1f,%.1f (goal pos %s, legs %s, pause %.1fs)%s%n", n.name, n.x, n.y, n.z, n.gx, n.goalY, n.gz, n.hasGoalPos, n.legs != null, n.navPauseUntil - g.time, doors);
        }
        System.out.println("    (stress) " + sampled + " people followed; stuck for 20 s or more: " + stuck.size() + (stuck.isEmpty() ? "" : " " + stuck.subList(0, Math.min(12, stuck.size()))));
        t.need("almost nobody is stuck in an ordinary afternoon (" + stuck.size() + " of " + sampled + ")", sampled > 50 && stuck.size() * 100 <= sampled * 2);
    }

    /**
     * Two officers at ease near the player talk about a real open case, saying only what its file holds: a theft with a
     * witness who described the thief's top. What they say must match the file, never the private truth.
     */
    static void shopTalk() {
        t.section("Officers talk shop within earshot");
        CityChecks.daytime();   // (on shift: in the evening they are off home to bed)
        List<Npc> crowd = new ArrayList<>();
        float[] p = scene(2, crowd);
        Npc thief = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, p[0] + 2, p[1] + 2, 0);
        t.frames(10);
        for (Npc w : crowd) w.yaw = w.wantYaw = (float) Math.atan2(-(thief.x - w.x), -(thief.z - w.z));   // (looking on)
        t.frames(2);
        g.law.crime(thief, "THEFT", crowd.get(0).id, 60, null, g.state.newRequestId());
        // (the witnesses' report comes in its own time: up to forty seconds for the case to be on file)
        dark.law.Enforcement.Incident in = null;
        for (int i = 0; i < 60 * 40 && (in == null || !in.discovered); i++) { t.frames(1); if (i % 30 == 0) in = c.enforcement.incidents.values().stream().filter(v -> v.truth() == thief.id).findFirst().orElse(null); }
        g.ai.discard(thief);
        // two officers the department has not committed: one placed and given the scene (or any call) is swapped for another
        List<Npc> free = new ArrayList<>();
        for (Npc n : g.npcs) if (c.shopTalk.atEase(n) && c.shopTalk.rested(n)) free.add(n);
        float[] spot = CityChecks005.clearSpot(p[0] - 45, p[1], 4, 4);   // (away from the scene, where the crowd's own trouble goes on)
        g.teleport(g.player, spot[0] + 1, DevCity.FLOOR, spot[1] + 7); t.frames(10);   // (the place loaded first, then the two put in it)
        List<Npc> pair = new ArrayList<>();
        while (pair.size() < 2 && !free.isEmpty()) {
            Npc n = free.remove(0);
            g.teleport(n, spot[0] + pair.size() * 1.6f, DevCity.FLOOR, spot[1]); t.frames(2);
            if (c.shopTalk.atEase(n)) pair.add(n);
        }
        if (pair.size() < 2) { t.need("two officers at ease to talk", false); return; }
        int before = c.shopTalk.conversations;
        for (int i = 0; i < 60 * 12 && c.shopTalk.conversations == before; i++) {
            t.frames(1);
            // (standing together at their spots, as two officers stopped on a corner: the talk is what is checked here)
            for (int k = 0; k < 2; k++) { Npc n = pair.get(k); if (n.duty == null || n.duty.kind != rpg.ai.Duty.Kind.EVENT) { n.duty = null; n.hunt = null; n.fightTarget = 0; g.nudge(n, spot[0] + k * 1.6f, spot[1]); } }
        }
        if (c.shopTalk.conversations == before) for (Npc n : pair) System.out.printf("    (diag) %s: at ease %s, goal %s, speech '%s', %.1f m from the player, rested %s%n", n.name, c.shopTalk.atEase(n), n.goal, n.speech, n.distTo(g.player), c.shopTalk.rested(n));
        String said = c.shopTalk.heard.isEmpty() ? "" : c.shopTalk.heard.get(c.shopTalk.heard.size() - 1);
        System.out.println("    (scenario) overheard: " + said + "; case " + (in == null ? "none" : in.kind + " discovered " + in.discovered));
        t.need("two officers at ease within earshot talk about a case", c.shopTalk.conversations > before);
        t.need("what they say is about a case the department holds", said.contains("Anything on that") || in == null || !in.discovered);
        for (Npc n : crowd) if (n.alive) g.ai.discard(n);
    }

    /**
     * Hand contact on every body and from many approaches (gamefixes: verify hand contact on more NPC body rigs and
     * approach angles): residents of each build, men and women, open a door from either side, square on and from off to
     * either side, near and at arm's length. The rig records how far the hand fell short of the handle at contact.
     */
    static void handContact() {
        t.section("Hand contact across bodies and approaches");
        rpg.objects.Door door = null;
        // (an ordinary door: no staff rule or owner on it - an earlier section can leave a staff door unlocked)
        for (var d : g.objects.doors()) if (!d.locked && !d.open && !d.fenceGate && !d.cellDoor && !d.removed && d.access == null && d.owner == 0 && DevCity.inCity(d.x, d.z)) { door = d; break; }
        if (door == null) { t.need("a door to test on", false); return; }
        // (the leaves are only there where the world is loaded: the player goes to the door, and it is shut again if someone came through)
        t.at(door.x + 4, door.floor, door.z + 4, 0); t.frames(20);
        if (door.open) door.setOpen(g, false, null, 0);
        CityChecks.daytime();
        Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, door.x + 3, door.z + 3, 0);
        t.frames(5);
        int tried = 0, missed = 0, outOfReach = 0; float worst = 0; List<String> misses = new ArrayList<>();
        for (int body = 0; body < 3; body++) for (int sex = 0; sex < 2; sex++) {
            n.look.bodyType = body; n.look.female = sex == 1; n.fitBody();
            for (int side = -1; side <= 1; side += 2) for (float lateral : new float[]{-0.35f, 0, 0.35f}) for (float dist : new float[]{0.6f, 0.8f, 1.0f}) {
                if (door.open) door.setOpen(g, false, null, 0);
                for (int w = 0; w < 240 && !door.idle(); w++) t.frames(1);   // shut and still: a leaf still swinging home is a moving handle
                float[] f = door.front(door.x + side * 3, door.z + side * 3);
                float dx = f[0] - door.x, dz = f[1] - door.z, l = (float) Math.max(0.01, Math.hypot(dx, dz));
                float ux = dx / l, uz = dz / l;   // out from the door, toward this side
                float px = door.x + ux * dist - uz * lateral, pz = door.z + uz * dist + ux * lateral;
                g.teleport(n, px, door.floor, pz);
                n.yaw = n.wantYaw = (float) Math.atan2(-(door.x - px), -(door.z - pz));
                n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CORDON, 0, px, pz, n.yaw, false, g.time + 30, "at a door");
                g.reviewCam = new float[]{px + uz * 2.2f + ux * 1.2f, door.floor + 1.6f, pz - ux * 2.2f + uz * 1.2f, door.x, door.floor + 1, door.z};
                // come to a stop first (a spot in the leaf's way puts them a step back; nobody reaches while still moving)
                float lx = Float.NaN, lz = Float.NaN;
                for (int w = 0; w < 40 && !(Math.abs(n.x - lx) < 0.002f && Math.abs(n.z - lz) < 0.002f); w++) { lx = n.x; lz = n.z; t.frames(1); }
                double asked = g.time;
                door.setOpen(g, true, n, g.state.newRequestId());
                boolean reached = n.reachKind == rpg.actor.Actor.Reach.HANDLE && n.grabAt == asked;
                t.frames(40);
                if (!reached && outOfReach == 0) System.out.printf("    (diag) no reach at %s (%.0f,%.0f): leaves %d, at %.2f m from the door (placed %.2f off), handle within %s, loaded %s, alive %s%n",
                        door.label(), door.x, door.z, door.leafCount(), Math.hypot(n.x - door.x, n.z - door.z), Math.hypot(n.x - px, n.z - pz), door.handleWithin(n, 0.78f), n.loaded, n.alive);
                if (!reached) { outOfReach++; continue; }
                tried++;
                if (n.grabMissPx > 3.0f) { missed++; misses.add(String.format("body %d %s side %d lateral %.2f at %.1f m: %.1f px short", body, sex == 1 ? "f" : "m", side, lateral, dist, n.grabMissPx)); }
                worst = Math.max(worst, n.grabMissPx);
                if (body == 1 && sex == 0 && side == 1 && lateral > 0 && dist > 0.9f) t.shot("hand-contact-heavy-offset");
            }
        }
        g.reviewCam = null;
        if (door.open) door.setOpen(g, false, null, 0);
        System.out.printf("    (stress) %d reached for, %d out of reach (no reach made), %d short of the handle by more than a hand's width, worst %.1f px; %s%n", tried, outOfReach, missed, worst, misses.subList(0, Math.min(8, misses.size())));
        t.need("the hand meets the handle on every body and approach it reaches from (" + (tried - missed) + " of " + tried + ")", tried >= 8 && missed == 0);
        g.ai.discard(n);
    }

    // ------------------------------------------------------------------ contextual takedowns
    /** The player's state for a trial: running, crouched, a gun in hand, or none of them. */
    enum Prep { NONE, RUNNING, CROUCHED, ARMED }
    static void prep(Prep how) {
        var p = g.player;
        p.running = p.sprinting = how == Prep.RUNNING;
        p.crouched = p.sneaking = how == Prep.CROUCHED;
        g.controller.in.sprint = how == Prep.RUNNING; g.controller.in.sneak = how == Prep.CROUCHED;
        if (how == Prep.ARMED) {
            // (a pistol in hand, on the item ledger like any other: what was held before is put away, not lost)
            if (p.main() != dark.item.CityItems.PISTOL) {
                var was = p.eq.get(rpg.item.ItemDef.Slot.MAIN);
                if (was != null) { p.eq.set(rpg.item.ItemDef.Slot.MAIN, null); if (!p.store(was)) g.objects.drop(was, p.x, p.y + 0.05f, p.z); }
                p.eq.set(rpg.item.ItemDef.Slot.MAIN, new rpg.item.ItemStack(dark.item.CityItems.PISTOL, 1)); g.state.mint(dark.item.CityItems.PISTOL, 1);
            }
            p.sheathed = false; p.sheatheAt = g.time - 10;
        } else if (p.main() != null && dark.item.CityItems.firearm(p.main())) c.loadout.holsterHand();
    }
    /** Puts the player at (x, z) facing yaw, and the officer 1.2 m off them at the given angle. */
    static void pose(float x, float z, float yaw, dark.law.Arrests.Angle from, Npc o) {
        g.teleport(g.player, x, DevCity.FLOOR, z); g.player.yaw = yaw; g.controller.snapTo(yaw);
        float fx = (float) -Math.sin(yaw), fz = (float) -Math.cos(yaw), rx = (float) Math.cos(yaw), rz = (float) -Math.sin(yaw);
        float ox = switch (from) { case FRONT -> x + fx * 1.2f; case BACK -> x - fx * 1.2f; case RIGHT -> x + rx * 1.2f; case LEFT -> x - rx * 1.2f; };
        float oz = switch (from) { case FRONT -> z + fz * 1.2f; case BACK -> z - fz * 1.2f; case RIGHT -> z + rz * 1.2f; case LEFT -> z - rz * 1.2f; };
        g.teleport(o, ox, DevCity.FLOOR, oz);
        o.yaw = o.wantYaw = (float) Math.atan2(-(x - ox), -(z - oz));
    }
    /**
     * A spot in town where the context calls for the wanted hold: around each building's walls and the open streets,
     * tried at sixteen headings; null if the town has none.
     */
    static float[] spotFor(dark.law.Arrests.Takedown want, boolean surrender, dark.law.Arrests.Angle from, Npc o) {
        List<float[]> anchors = new ArrayList<>();
        for (var pl : DevCity.PLACES) {
            if (!DevCity.inCity(pl.cx(), pl.cz())) continue;
            anchors.add(new float[]{pl.cx(), pl.cz()});
            anchors.add(new float[]{pl.x0 + 1.5f, pl.cz()}); anchors.add(new float[]{pl.x1 - 0.5f, pl.cz()});
            anchors.add(new float[]{pl.cx(), pl.z0 + 1.5f}); anchors.add(new float[]{pl.cx(), pl.z1 - 0.5f});
            anchors.add(new float[]{pl.x1 + 1.7f, pl.cz() + 3}); anchors.add(new float[]{pl.x0 - 0.7f, pl.cz() - 3});
            anchors.add(new float[]{pl.cx() + 2, pl.z1 + 1.7f}); anchors.add(new float[]{pl.cx() - 2, pl.z0 - 0.7f});
            if (anchors.size() > 160) break;
        }
        for (float[] a : anchors) for (int k = 0; k < 16; k += 2) {
            float x = a[0], z = a[1], yaw = (float) (k * Math.PI / 8);
            if (!g.vox.navigation.validPoint(x, DevCity.FLOOR, z, d -> false)) continue;
            pose(x, z, yaw, from, o);
            if (c.arrests.choose(g.player, o, surrender, false).kind == want) return new float[]{x, z, yaw};
        }
        return null;
    }
    /**
     * Contextual takedowns (gamefixes: the arrest mechanic, contextual animations): each kind of hold found where the
     * place calls for it, played through with no resistance to the booking, and checked as staged - pinned to the wall
     * or counter, laid flat and rolled onto the front from whatever angle, turned away from the officer, or left as they
     * stood for the calm default - with the officer (and helpers) in place and a shot of each.
     */
    static void takedowns() {
        t.section("Arrest: contextual takedowns from every angle");
        CityChecks.daytime();
        java.util.Set<dark.law.Arrests.Takedown> staged = java.util.EnumSet.noneOf(dark.law.Arrests.Takedown.class), found = java.util.EnumSet.noneOf(dark.law.Arrests.Takedown.class);
        List<String> bad = new ArrayList<>();
        boolean rolled = true, angles = true, clean = true;
        String holdOnly = System.getenv("TAKEDOWN_ONLY");
        for (Trial tr : TRIALS) {
            if (holdOnly != null && !holdOnly.contains(tr.kind.name())) continue;
            List<Npc> helpers = new ArrayList<>();
            Npc o = stageTrial(tr, helpers);
            if (o == null) { bad.add(tr.kind + " from " + tr.from + ": no such place in town"); continue; }
            found.add(tr.kind);
            float yaw0 = g.player.yaw;
            // a runner is really running: a few strides under their own power before the officer closes
            if (tr.prep == Prep.RUNNING) {
                for (int i = 0; i < 25; i++) { g.controller.in.forward = 1; g.controller.in.sprint = true; t.frames(1); }
                pose(g.player.x, g.player.z, g.player.yaw, tr.from, o);
                g.controller.in.forward = 1; g.controller.in.sprint = true;
            }
            c.arrests.player(o, tr.surrender);
            dark.law.Arrests.Staging st = null;
            boolean down = false, shot = false, fallShot = false; float twistStart = 0, twistAtWindow = 9, yawAtWindow = 0, offPin = 0, officerOff = 0, fall0 = 0;
            int landings0 = c.arrests.landings; float sx0 = 0, sz0 = 0, carried = -9;
            for (int i = 0; i < 60 * 25 && c.arrests.busy(); i++) {
                if (c.arrests.phase == dark.law.Arrests.Phase.GRAPPLE && st == null) { st = c.arrests.staging; twistStart = st.twist0; fall0 = st.fallYaw; sx0 = g.player.x; sz0 = g.player.z; prep(Prep.NONE); g.controller.in.forward = 0; }
                if (st != null && st.physical && !fallShot && g.time - st.fellAt > 0.28) {
                    fallShot = true; g.reviewCam = viewOf(g.player, 3.6f, 1.6f);
                    t.shot("takedown-" + tr.kind.name().toLowerCase() + "-" + tr.from.name().toLowerCase() + "-fall"); g.reviewCam = null;
                }
                if (st != null && st.proneFromSydney && carried == -9) carried = (g.player.x - sx0) * (float) -Math.sin(fall0) + (g.player.z - sz0) * (float) -Math.cos(fall0);
                if (c.arrests.phase == dark.law.Arrests.Phase.RESIST && twistAtWindow == 9) {
                    twistAtWindow = g.player.proneTwist; yawAtWindow = g.player.yaw; down = g.player.proneTilt > 0.95f;
                    offPin = st == null ? 9 : (float) Math.hypot(g.player.x - st.x, g.player.z - st.z);
                    officerOff = o.distTo(g.player);
                }
                if (!shot && c.arrests.phase == dark.law.Arrests.Phase.RESIST && g.time - c.arrests.phaseAt > 1.0) {
                    shot = true;
                    g.reviewCam = viewOf(g.player, 3.4f, 1.9f);
                    t.shot("takedown-" + tr.kind.name().toLowerCase() + "-" + tr.from.name().toLowerCase()); g.reviewCam = null;
                    // (review) the same moment from the side and from behind: the arms behind the back read only from there
                    if (holdOnly != null) for (float[] v : new float[][]{{(float) Math.PI / 2, 0}, {(float) Math.PI, 1}}) {
                        float sy = g.player.yaw + v[0];
                        g.reviewCam = new float[]{g.player.x - (float) Math.sin(sy) * 3.0f, g.player.y + 1.6f, g.player.z - (float) Math.cos(sy) * 3.0f, g.player.x, g.player.y + 1.0f, g.player.z};
                        t.shot("takedown-" + tr.kind.name().toLowerCase() + (v[1] == 0 ? "-side" : "-rear")); g.reviewCam = null;
                    }
                }
                t.frames(1);
            }
            String out = c.law.state == dark.law.CityLaw.State.INCARCERATED ? "booked" : c.arrests.lastEnd;
            if (st != null) staged.add(st.kind);
            boolean ok = st != null && st.kind == tr.kind && st.angle == tr.from;
            String pose = "";
            if (st != null) {
                if (st.kind.lying()) {
                    float off = Math.abs(dark.law.Arrests.wrapAngle(st.fallYaw - fall0));
                    pose = String.format("down %s, landed by Sydney %s, carried %.2f m along the drive, lay %.2f off it, twist -> %.2f", down, st.proneFromSydney, carried, off, twistAtWindow);
                    if (!down || Math.abs(twistAtWindow) > 0.05f) rolled = false;
                    // driven away from the officer: Sydney carries the body that way (how it twists as it lands is its own)
                    if (!st.proneFromSydney || carried < 0.15f) angles = false;
                } else if (st.kind == dark.law.Arrests.Takedown.WALL || st.kind == dark.law.Arrests.Takedown.BENT_OVER) {
                    pose = String.format("%.2f m off the pin, facing off by %.2f", offPin, Math.abs(dark.law.Arrests.wrapAngle(yawAtWindow - st.yaw)));
                    if (offPin > 0.3f) ok = false;
                } else if (st.kind == dark.law.Arrests.Takedown.CALM) {
                    pose = String.format("turned %.2f", Math.abs(dark.law.Arrests.wrapAngle(yawAtWindow - yaw0)));
                    if (Math.abs(dark.law.Arrests.wrapAngle(yawAtWindow - yaw0)) > 0.2f) ok = false;
                } else {
                    pose = String.format("facing off by %.2f", Math.abs(dark.law.Arrests.wrapAngle(yawAtWindow - st.yaw)));
                    if (Math.abs(dark.law.Arrests.wrapAngle(yawAtWindow - st.yaw)) > 0.35f) ok = false;
                }
                if (officerOff > 1.1f) ok = false;
            }
            boolean left = g.player.restraint != 0 || g.player.proneTilt > 0 && !out.equals("booked") || c.klasp.qte.active();
            if (!out.equals("booked") || left) clean = false;
            if (c.law.state == dark.law.CityLaw.State.INCARCERATED) c.law.release();
            g.player.proneTilt = 0; g.player.restraintStyle = 0;
            c.enforcement.devWanted(0);
            System.out.printf("    (takedown) %s from %s, %s: staged %s, %s, officer %.2f m, %s%n", tr.kind, tr.from, tr.prep, st, pose, officerOff, out);
            if (!ok) bad.add(tr.kind + " from " + tr.from + " staged as " + st + " (" + pose + ")");
            for (Npc n : helpers) n.duty = null;
            prep(Prep.NONE);
            if (o.alive) { o.duty = null; g.ai.calm(o); }
            t.frames(20);
        }
        System.out.println("    (takedown) issues: " + bad);
        t.need("every one of the eleven holds is found where the place calls for it (" + found.size() + "/11)", found.size() == 11);
        t.need("each is staged as chosen, from the angle the officer came in at, the body put where the hold puts it", bad.isEmpty());
        t.need("every fall to the ground is a physical one (Sydney), carried the way the officer drove it", angles);
        t.need("a suspect taken to the ground is rolled onto the front before the cuffs", rolled);
        t.need("every hold ends in the booking with the body back on its feet and the controls returned", clean);
    }


    /**
     * Breaking out of every hold (gamefixes: the resist mechanic, stress-tested). Each contextual takedown the player can
     * fight is mashed out of at a frantic rate. Graded after each: free, standing, in open space (not left inside a wall
     * or a counter), every control back (they walk off under their own power), the officer thrown off and back on their
     * feet, a star more. Then ten arrests back to back, half fought off and half not, leave nothing behind; and a save made
     * mid-struggle loads to a player who is either free or in the booking, never held with no officer.
     */
    static void resistBreakouts() {
        t.section("Arrest stress: breaking out of every hold");
        CityChecks.daytime();
        List<String> bad = new ArrayList<>(), held = new ArrayList<>();
        int tried = 0, broke = 0;
        for (Trial tr : TRIALS) {
            if (tr.surrender) continue;   // nobody fights a hold they gave themselves up to
            List<Npc> helpers = new ArrayList<>();
            Npc o = stageTrial(tr, helpers);
            if (o == null) continue;
            int stars0 = c.enforcement.stars(), free0 = c.arrests.brokeFree;
            if (tr.prep == Prep.RUNNING) { g.controller.in.forward = 1; g.controller.in.sprint = true; }
            c.arrests.player(o, false);
            double next = 0; boolean window = false;
            for (int i = 0; i < 60 * 25 && c.arrests.busy() && c.arrests.brokeFree == free0; i++) {
                if (c.arrests.phase == dark.law.Arrests.Phase.GRAPPLE) { prep(Prep.NONE); g.controller.in.forward = 0; }
                if (c.arrests.phase == dark.law.Arrests.Phase.RESIST) { window = true; if (g.time >= next) { c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); next = g.time + 1 / 12.0; } }
                t.frames(1);
            }
            tried++;
            String name = tr.kind + " from " + tr.from;
            if (c.arrests.brokeFree == free0) {
                // a hold with officers piled on may be too much even for a frantic mash: it must still end cleanly
                for (int i = 0; i < 60 * 25 && c.arrests.busy(); i++) t.frames(1);
                held.add(name + (window ? "" : " (no window)") + ": " + (c.law.state == dark.law.CityLaw.State.INCARCERATED ? "booked" : c.arrests.lastEnd));
                if (c.law.state == dark.law.CityLaw.State.INCARCERATED) c.law.release();
            } else {
                broke++;
                // the shove plays out, then: on their feet, in the open, their own again
                for (int i = 0; i < 60 * 2 && c.arrests.busy(); i++) t.frames(1);
                t.frames(30);
                var p = g.player;
                int fx = (int) Math.floor(p.x), fy = (int) Math.floor(p.y), fz = (int) Math.floor(p.z);
                boolean standing = p.proneTilt < 0.05f && p.restraint == 0 && p.cs.heldT <= 0.01f && !c.klasp.qte.active() && !c.arrests.busy();
                boolean open = !g.vox.solid(fx, fy, fz) && !g.vox.solid(fx, fy + 1, fz);
                // The arrest camera can finish facing a wall or the fallen officer. Test the
                // movement key along a clear exit without moving the player or any bystander.
                float exit = g.controller.camYaw, best = -1;
                for (int k = 0; k < 16; k++) {
                    float heading = g.controller.camYaw + k * (float) Math.PI / 8;
                    float clearance = 2;
                    for (float step = 0.3f; step <= 1.6f; step += 0.3f) {
                        float x = p.x - step * (float) Math.sin(heading), z = p.z - step * (float) Math.cos(heading);
                        if (!g.vox.navigation.validPoint(x, p.y, z, door -> false)) { clearance = -1; break; }
                        for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-1, 1}) {
                            int bx = (int) Math.floor(x + dx * p.radius), bz = (int) Math.floor(z + dz * p.radius);
                            if (g.vox.solid(bx, fy, bz) || g.vox.solid(bx, fy + 1, bz)) clearance = -1;
                        }
                        for (Npc n : g.npcs) if (n.loaded && n.alive) clearance = Math.min(clearance, n.distTo(x, z));
                    }
                    if (clearance >= 0 && tr.kind == dark.law.Arrests.Takedown.WALL)
                        clearance -= 0.35f * (float) Math.cos(heading - p.yaw);
                    if (clearance > best) { best = clearance; exit = heading; }
                }
                g.controller.camYaw = exit;
                float x0 = p.x, z0 = p.z;
                for (int i = 0; i < 40; i++) { g.controller.in.forward = 1; t.frames(1); }
                g.controller.in.forward = 0;
                float walked = (float) Math.hypot(p.x - x0, p.z - z0);
                if (walked <= 0.6f) {
                    System.out.printf("    [walk] %s (%.2f, %.2f) -> (%.2f, %.2f, %.2f) exit %.2f camera %.2f yaw %.2f cover %s grounded %s%n",
                            name, x0, z0, p.x, p.y, p.z, exit, g.controller.camYaw, p.yaw, c.cover.active(), p.grounded);
                    t.shot("breakout-stalled-" + tr.kind);
                }
                boolean up = false;
                for (int i = 0; i < 60 * 6 && !up; i++) { up = !o.alive || o.ragdoll == 0 && o.cs.staggered <= 0; t.frames(1); }
                int stars1 = c.enforcement.stars();
                String why = (standing ? "" : " not standing free (tilt " + p.proneTilt + ", restraint " + p.restraint + ")") + (open ? "" : " left inside a block")
                        + (walked > 0.6f ? "" : String.format(" walked only %.2f m (clearance %.2f, stagger %.2f, pinned %s, reacting %s, next hold %s)", walked, best, p.cs.staggered, p.pinnedUntil > g.time, p.reacting, c.arrests.phase)) + (up ? "" : " officer still down") + (stars1 == Math.min(6, stars0 + 1) ? "" : " stars " + stars0 + " -> " + stars1);
                if (!why.isEmpty()) bad.add(name + ":" + why);
                if (c.arrests.busy()) c.arrests.reset();
            }
            c.enforcement.devWanted(0);
            for (Npc n : helpers) n.duty = null;
            prep(Prep.NONE); g.controller.in.forward = 0; g.controller.in.sprint = false;
            if (o.alive) { o.duty = null; g.ai.calm(o); o.cs.staggered = 0; }
            g.player.proneTilt = 0; g.player.restraintStyle = 0;
            t.frames(20);
        }
        System.out.printf("    (stress) %d holds fought, %d broken out of; held: %s; issues: %s%n", tried, broke, held, bad);
        t.need("most holds can be fought off with a frantic mash (" + broke + " of " + tried + ")", tried >= 8 && broke >= tried - 2);
        t.need("every breakout leaves the player free on their feet in the open, walking, the officer back up and a star more", bad.isEmpty());
        // ten in a row: nothing left over from one to the next
        List<String> outs = new ArrayList<>();
        for (int k = 0; k < 10; k++) outs.add(arrestOnce(k % 2 == 0 ? 12 : 0, 0, null, null));
        System.out.println("    (stress) ten in a row: " + outs);
        boolean alternating = true;
        for (int k = 0; k < outs.size(); k++) if (!outs.get(k).equals(k % 2 == 0 ? "broke free" : "booked")) alternating = false;
        t.need("ten arrests back to back, fought and not, each ends as it should with nothing left behind", alternating);
        // saved mid-struggle, then loaded: never a player held by nobody
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]);
        c.enforcement.devWanted(2);
        Npc o = officerNear(spot[0] + 2, spot[1] + 2);
        c.arrests.player(o, false);
        for (int i = 0; i < 60 * 15 && c.arrests.phase != dark.law.Arrests.Phase.RESIST && c.arrests.busy(); i++) t.frames(1);
        boolean inWindow = c.arrests.phase == dark.law.Arrests.Phase.RESIST;
        new rpg.SaveSystem(g).save(rpg.SaveSystem.slot("city-resist"));
        new rpg.SaveSystem(g).load(rpg.SaveSystem.slot("city-resist"));
        for (int i = 0; i < 60 * 25 && c.arrests.busy(); i++) t.frames(1);
        var p = g.player;
        boolean booked = c.law.state == dark.law.CityLaw.State.INCARCERATED;
        boolean sane = !c.arrests.busy() && !c.klasp.qte.active() && (booked || p.restraint == 0 && p.proneTilt < 0.05f);
        System.out.printf("    (stress) saved in the window %s; after the load: %s, restraint %d, tilt %.2f, qte %s%n", inWindow, booked ? "booked" : "free", p.restraint, p.proneTilt, c.klasp.qte.active());
        t.need("a save made mid-struggle loads to a player free or booked, never held by nobody", inWindow && sane);
        if (booked) c.law.release();
        c.enforcement.devWanted(0);
        if (o.alive) { o.duty = null; g.ai.calm(o); }
        t.frames(10);
    }

    /**
     * EMS under load (gamefixes: hospitals staffed for several scenes; crews of two; casualties that happen together are
     * one scene; officers call EMS themselves). Five people go down together (two hurt, three dead) with an officer in
     * sight of them, and one more on their own across town. The five are one mass-casualty scene, called in by the
     * officer, worked by three crews; the one alone is a scene of its own with one crew. Every crew moves as a pair, the
     * hurt are treated and the dead collected, and the crews go back to the hospital.
     */
    static void emsScenes() {
        t.section("EMS: crews of two, scenes grouped, officers call it in");
        CityChecks.daytime();
        int crews = c.ems.crews.size();
        t.need("the hospitals are staffed with crews of two (" + crews + " crews, " + c.ems.size() + " staff)", crews >= 3 && c.ems.size() == crews * dark.life.Ems.CREW);
        for (var old : c.remains.bodies.values()) { old.diedAt = g.state.minutes - dark.life.Remains.GONE_MINUTES - 1; old.phase = dark.life.Remains.Phase.LYING; }
        t.frames(10);
        float[] spot = CityChecks005.clearSpot(g.player.x + 25, g.player.z + 25, 8, 8);
        g.teleport(g.player, spot[0] - 18, DevCity.FLOOR, spot[1]);
        t.frames(30);
        List<Npc> hit = new ArrayList<>();
        for (int k = 0; k < 5; k++) {
            // five different people (the nearest not already taken: nobody is down yet, so the nearest is the same one)
            Npc v = null;
            for (int i = 0; i < 20 && v == null; i++) {
                double near = Double.MAX_VALUE;
                for (Npc n : g.npcs) {
                    if (hit.contains(n) || !n.alive || !n.loaded || n.routine == null || dark.life.Recovery.protectedResident(n) || c.population.visitors.get(n.id) == null || g.law.inCustody(n) || c.ems.onCrew(n) || n.watch() || n.duty != null) continue;
                    double d = Math.hypot(n.x - spot[0], n.z - spot[1]);
                    if (d < near) { near = d; v = n; }
                }
                if (v == null) t.frames(30);
            }
            if (v == null) break;
            hit.add(v);
        }
        if (hit.size() < 5) { t.need("five people to go down together", false); return; }
        Npc o = officerNear(spot[0] + 10, spot[1]);
        o.duty = null; o.hunt = null; g.ai.calm(o);
        float[] op = CityChecks005.clearSpot(spot[0] + 10, spot[1], 1, 1);
        g.teleport(o, op[0], DevCity.FLOOR, op[1]);
        long police0 = c.ems.policeCalls;
        // Selection may advance the clock. Place everyone together only once the roster is complete.
        for (int k = 0; k < hit.size(); k++) {
            Npc v = hit.get(k);
            v.duty = null;
            float vx = spot[0] + (k % 3 - 1) * 2.5f, vz = spot[1] + (k / 3) * 2.5f;
            g.teleport(v, vx, rpg.world.Ground.at(vx, vz), vz);
            if (!v.loaded) g.ai.reload(v);
            g.combat.bleedOutNow(v);
        }
        t.frames(40);
        // three of them past help: dead where they lie
        for (int k = 2; k < 5; k++) { Double at = c.recovery.downed.get(hit.get(k).id); if (at != null) c.recovery.downed.put(hit.get(k).id, at - dark.life.Recovery.WINDOW - 1); }
        // one more, alone, well away
        float[] far = CityChecks005.clearSpot(spot[0] - 120, spot[1] + 60, 3, 3);
        Npc lone = CityChecks008.victim(far[0], far[1]);
        if (lone != null) { lone.duty = null; g.teleport(lone, far[0], rpg.world.Ground.at(far[0], far[1]), far[1]); if (!lone.loaded) g.ai.reload(lone); t.frames(5); g.combat.bleedOutNow(lone); }
        var kits = c.stores.get("clinic").lines.get("trauma_kit");
        int initialKits = kits.qty;
        try {
            kits.qty = 0;
            t.run(12);
            t.need("without supplies neither scene starts treatment", kits.qty == 0
                    && c.ems.crews.stream().noneMatch(cr -> cr.careSeconds >= 0)
                    && c.recovery.isDowned(hit.get(0)) && c.recovery.isDowned(hit.get(1)) && c.recovery.isDowned(lone));
        } finally { kits.qty = initialKits; }
        int maxOn = 0, loneCrews = 0; boolean together = true, mass = false, calledByOfficer = false, oneScene = true; String apart = "";
        List<Long> ids = new ArrayList<>(); for (Npc v : hit) ids.add(v.id);
        int treated = 0, shots = 0; boolean allHandled = false, tended = false;
        boolean resumed = false, loneRecovered = false;
        var responders = new java.util.HashSet<Long>();
        for (int i = 0; i < 60 * 420 && !(allHandled && loneRecovered); i++) {
            t.frames(1);
            for (var crew : c.ems.crews) {
                if (crew.scene == 0) continue;
                responders.add(crew.lead);
                responders.add(crew.partner);
                if (!resumed && crew.careSeconds >= 1 && crew.careSeconds < 2) {
                    long patient = crew.patient;
                    double elapsed = crew.careSeconds;
                    var clinic = c.stores.get("clinic");
                    int stock = clinic.stock("trauma_kit");
                    var assignments = c.ems.crews.stream().map(cr -> cr.patient).toList();
                    c.ems.load(c.ems.save());
                    t.need("crews still en route keep their patients", assignments.equals(c.ems.crews.stream().map(cr -> cr.patient).toList()));
                    resumed = true;
                    t.need("EMS restores hands-on time and patient without a second kit",
                            crew.patient == patient && crew.careSeconds == elapsed && clinic.stock("trauma_kit") == stock);
                }
            }
            // the treatment, photographed once both are knelt over the patient (hands on) for a second
            if (shots < 2) for (var cr : c.ems.crews) if (cr.careSeconds > 1.2 + shots * 2.5 && g.actor(cr.lead) instanceof Npc l && l.tending != 0) {
                tended = true;
                g.reviewCam = viewOf(l, 3.2f, 1.5f); t.shot("ems-treatment-" + (shots + 1)); g.reviewCam = null; shots++;
                break;
            }
            if (i % 30 != 0) continue;
            var sc = c.ems.sceneOf(hit.get(0).id);
            if (sc != null) {
                for (long id : ids) if (c.ems.sceneOf(id) != null && c.ems.sceneOf(id) != sc && oneScene) {
                    oneScene = false;
                    for (long q : ids) if (g.actor(q) instanceof Npc v) { var qs = c.ems.sceneOf(q); var b = c.remains.of(v);
                        System.out.printf("      [split] %s at (%.1f, %.1f) alive %s downed %s body %s scene %s%s%n", v.name, v.x, v.z, v.alive, c.recovery.isDowned(v), b == null ? "-" : b.phase, qs == null ? "-" : qs.id, qs == null ? "" : String.format(" (%.1f, %.1f) %d casualties, opened %.0f s ago", qs.x, qs.z, qs.casualties.size(), g.time - qs.openedAt)); }
                }
                mass |= sc.mass;
                calledByOfficer |= sc.reportingOfficer != 0 && g.actor(sc.reportingOfficer) instanceof Npc caller && caller.watch();
                maxOn = Math.max(maxOn, c.ems.crewsOn(sc));
                if (i % 1800 == 0) for (var cr : c.ems.crews) if (cr.patient != 0 && g.actor(cr.patient) instanceof Npc v && g.actor(cr.lead) instanceof Npc l && g.actor(cr.partner) instanceof Npc partner)
                    {
                        float[] torso = g.reactions.torso(v);
                        System.out.printf("      [patient %d] %ds crew %d gaps %.1f/%.1f goal %s/%s lead (%.2f %.2f %.2f) torso %s duty %s outcome %s%n",
                                v.id, i / 60, cr.index, l.distTo(v), partner.distTo(v), l.goal, partner.goal, l.x, l.y, l.z,
                                java.util.Arrays.toString(torso), l.duty == null ? "-" : l.duty.x + "/" + l.duty.z, l.lastOutcome);
                    }
                if (i == 60 * 30) for (var cr : c.ems.crews) if (g.actor(cr.lead) instanceof Npc l) System.out.printf("      [crews at 30 s] crew %d scene %d lead %s duty %s goal %s at %.0f m%n", cr.index + 1, cr.scene, l.name, l.duty == null ? "-" : l.duty.kind + " '" + l.duty.why + "'", l.goal, l.distTo(sc.x, sc.z));
            }
            if (lone != null && c.ems.sceneOf(lone.id) instanceof dark.life.Ems.Scene ls && ls != sc) loneCrews = Math.max(loneCrews, c.ems.crewsOn(ls));
            // a pair: at the patient, the partner is with them
            for (var cr : c.ems.crews) {
                if (cr.scene == 0 || !(g.actor(cr.lead) instanceof Npc l) || !(g.actor(cr.partner) instanceof Npc p) || !p.alive) continue;
                boolean atWork = false;
                for (long id : ids) if (g.actor(id) instanceof Npc v && l.distTo(v) < 2.6f) atWork = true;
                if (atWork && l.duty != null && l.duty.arrived() && p.distTo(l) > 4.5f) { together = false; apart = String.format("%s %.1f m from %s (partner duty %s, goal %s, outcome '%s', loaded %s)", p.name, p.distTo(l), l.name, p.duty == null ? "-" : p.duty.kind + " '" + p.duty.why + "' arrived " + p.duty.arrived(), p.goal, p.lastOutcome, p.loaded); }
            }
            treated = 0; int handled = 0;
            for (int k = 0; k < 5; k++) {
                Npc v = hit.get(k);
                if (k < 2 && v.alive) { treated++; handled++; }
                var b = c.remains.of(v);
                if (k >= 2 && (b == null || b.phase.ordinal() >= dark.life.Remains.Phase.CARRYING.ordinal())) handled++;
            }
            allHandled = handled == 5;
            loneRecovered = lone != null && lone.alive && !c.recovery.isDowned(lone);
        }
        System.out.printf("    (stress) scene: one %s, mass %s, called by the officer %s (%d police calls), up to %d crews; lone scene %d crews; %d treated; apart: %s%n",
                oneScene, mass, calledByOfficer, c.ems.policeCalls - police0, maxOn, loneCrews, treated, apart.isEmpty() ? "-" : apart);
        for (var cr : c.ems.crews) System.out.printf("      [crew %d] scene %d, lead %s, partner %s%n", cr.index + 1, cr.scene, g.nameOf(cr.lead), g.nameOf(cr.partner));
        for (Npc v : hit) {
            var body = c.remains.of(v);
            System.out.printf("      [patient] %s alive=%s down=%s phase=%s unit=%s%n", v.name, v.alive,
                    c.recovery.isDowned(v), body == null ? "-" : body.phase, body == null ? "-" : g.nameOf(body.unit));
        }
        t.need("the five who went down together are one mass-casualty scene", oneScene && mass);
        t.need("an officer at the scene calls EMS in", calledByOfficer && c.ems.policeCalls > police0);
        t.need("the scene gets three crews, not a squad a body", maxOn == dark.life.Ems.MAX_CREWS);
        t.need("the one alone across town is a scene of its own with one crew", lone != null && loneCrews == 1);
        t.need("crews work in pairs: the partner is at the lead's side at the patient", together);
        t.need("the hurt are treated and the dead collected", allHandled && treated == 2);
        t.need("the distant patient recovers", loneRecovered);
        t.need("care was interrupted for a save", resumed);
        t.need("three patients consume exactly three kits across the reload", initialKits - kits.qty == 3);
        t.need("the medic kneels over the patient with their hands on them while treating", tended);
        if (o.alive) { o.duty = null; g.ai.calm(o); }
        for (int second = 0; second < 240 && !responders.isEmpty(); second++) {
            responders.removeIf(id -> g.actor(id) instanceof Npc n && n.alive && !c.remains.busy(id)
                    && n.duty == null && n.distTo(n.postX, n.postZ) <= 4);
            if (!responders.isEmpty()) t.run(1);
        }
        t.need("every responding medic returns to their hospital post, outstanding " + responders, responders.isEmpty());
    }

    static void censusReplacement() {
        t.section("Population: death, arrival and save continuity");
        var pop=c.population;
        t.frames(330);
        var record=pop.visitors.values().stream().filter(v->v.active && g.actor(v.id) instanceof Npc n
                && n.loaded && n.alive).findFirst().orElseThrow();
        var old=(Npc)g.actor(record.id);
        int count=pop.visitors.size();
        g.combat.bleedOut(old);
        t.frames(320);
        t.need("recoverable casualty keeps a place",c.recovery.isDowned(old) && pop.replacement(old.id)==0);
        c.recovery.finish(old);
        t.frames(320);
        long id=pop.replacement(old.id);
        var incoming=pop.visitors.get(id);
        if(!t.need("new person restores census",incoming!=null && id!=old.id && incoming.seed!=record.seed
                && pop.living()==pop.capacity && pop.visitors.size()==count+1)) return;
        var file=java.nio.file.Path.of("build","census-qa.json");
        var saves=new rpg.SaveSystem(g);
        t.need("save the new census",saves.save(file));
        for(int i=0;i<2;i++) {
            t.need("reload census",saves.load(file));
            t.frames(320);
            t.need("same arrival, no duplicate or resurrection",pop.replacement(old.id)==id &&
                    pop.visitors.size()==count+1 && pop.living()==pop.capacity && !g.actor(old.id).alive &&
                    g.actor(id).alive && incoming.name.equals(g.actor(id).name) && pop.visitors.get(id).seed==incoming.seed);
        }
    }

    static void workingStride() {
        t.section("Working dog: walking, sprinting and directional hit volumes");
        CityChecks.daytime();
        float[] at=CityChecks005.clearSpot(DevCity.spawnX,DevCity.spawnZ,4,9);
        g.teleport(g.player,at[0]-3,DevCity.FLOOR,at[1]);
        var dog=g.animals.display(rpg.animal.Species.DOG,false,false,2,at[0],at[1]+7,0);
        dog.working=true;
        g.animals.respawnBody(dog);
        try {
            for(int turn=0;turn<4;turn++) {
                dog.yaw=turn*(float)Math.PI/2;
                float x=(float)Math.cos(dog.yaw),z=-(float)Math.sin(dog.yaw);
                for(float[] sample:new float[][]{{0,.50f,1},{-.54f,.75f,1},{0,.15f,0},{.25f,.16f,1},{0,1.15f,0}}) {
                    float hit=rpg.combat.HitVolumes.ray(g,dog,dog.x+2*x-z*sample[0],dog.y+sample[1],
                            dog.z+2*z+x*sample[0],-x,0,-z,4,.08f);
                    t.need("dog yaw "+turn+" local z,y "+sample[0]+","+sample[1],Float.isFinite(hit)==(sample[2]>0));
                }
            }
            dog.yaw=0;
            for(boolean run:new boolean[]{false,true}) {
                float peak=0;
                for(int frame=1;frame<=60;frame++) {
                    g.animals.puppetTo(dog,at[0],at[1]-8,run);
                    t.frames(1);
                    peak=Math.max(peak,(float)Math.hypot(dog.vx,dog.vz));
                    if(frame%3==1) {
                        g.reviewCam=new float[]{dog.x+1.9f,dog.y+.69f,dog.z,dog.x,dog.y+.42f,dog.z};
                        t.shot(String.format("shepherd-%s-%03d",run?"run":"walk",frame));
                    }
                }
                t.need("working dog "+(run?"run":"walk")+" speed "+peak,run?peak>5:peak>1 && peak<2.5);
            }
        } finally { g.reviewCam=null; g.animals.remove(dog); }
    }

    static void sharedFixtures() {
        t.section("Shared activities on live fixtures");
        int sworn=0,men=0;
        Set<String> names=new HashSet<>();
        for(String roster:List.of("patrol","tactical")) for(String key:c.enforcement.rosters.get(roster)) {
            Npc officer=(Npc)g.actor(dark.ai.Residents.id(key));
            sworn++;
            if(!officer.look.female) men++;
            names.add(officer.name);
        }
        System.out.println("  roster "+men+"/"+sworn+" male, "+names);
        t.need("officer names are distinct on the duty roster",names.size()==sworn);
        var fixtures=g.objects.furniture.stream().filter(f->dark.ai.FixtureActivity.of(f)!=null).toList();
        t.need("at least two dozen shared objects, found "+fixtures.size(),fixtures.size()>=24);
        var f=fixtures.stream().filter(o->o.seat() && o.sitter==0 && o.floor==DevCity.FLOOR
                && c.life.scenarios.available(o,g.player)).findFirst().orElseThrow();
        var front=f.front();
        g.teleport(g.player,f.x+front[0]*(f.width()/2+.65f),f.floor,f.z+front[1]*(f.depth()/2+.65f));
        t.frames(3);
        Npc n=dark.ai.People.make(g,dark.ai.People.Kind.CIVILIAN,g.player.x,g.player.z,0);
        t.need("player uses "+f.label(),f.perform(g,g.player,"fixture_break",g.state.newRequestId()).committed());
        t.need("reserved fixture refuses second user",f.perform(g,n,"fixture_break",g.state.newRequestId()).rejected());
        g.teleport(g.player,g.player.x+3,g.player.y,g.player.z);
        t.frames(3);
        t.need("resident uses same object after player leaves",f.perform(g,n,"fixture_break",g.state.newRequestId()).committed());
    }

    static void canineRecall() {
        t.section("Police dogs: deployment, recall and handoff");
        var dogs = c.k9;
        var p = g.player;
        officerNear(p.x + 5, p.z);
        var team = dogs.deploy(p, 0, p.x, p.z);
        if (!t.need("a free handler can deploy a working dog", team != null)) return;
        t.frames(5);
        t.need("the working dog has a live mover and agent", team.dog.loaded && team.dog.body != 0 && team.dog.agent != 0);
        var dog=team.dog;
        t.need("deployed K9 runs the shared paw solver",dog.dogClock>0 && dog.dogDrop>0 && dog.working);
        t.need("deployed K9 uses the rib cage volume",Float.isFinite(rpg.combat.HitVolumes.ray(g,dog,
                dog.x,dog.y+2,dog.z,0,-1,0,3,0)));
        var saved = dogs.save();
        p.restraint = 1;
        try { t.frames(2); } finally { p.restraint = 0; }
        t.need("officers taking custody recall the dog", team.phase == dark.law.K9.Phase.RECALL);
        long sent = dogs.deployed;
        dogs.load(saved);
        t.need("loading clears the temporary team and retains dispatch history",
                dogs.deployed == sent && dogs.teams.isEmpty() && !g.animals.all().contains(team.dog));
        var second = dogs.deploy(p, 0, p.x, p.z);
        if (!t.need("handler can redeploy after recall", second != null)) return;
        var handler = (rpg.ai.Npc) g.actor(second.handler);
        var previous = handler.duty;
        try {
            handler.duty = null;
            dogs.update(.016f);
            var pursuit = handler.duty;
            g.animals.remove(second.dog);
            dogs.update(.016f);
            t.need("losing the dog releases its handler's pursuit immediately",
                    pursuit != null && handler.duty == null && !dogs.teams.contains(second));
        } finally {
            dogs.load(saved);
            handler.duty = previous;
        }
    }

    /** The takedown trials: each hold, from the angle and in the state that calls for it (surrender, running, crouched, armed, helpers). */
    record Trial(dark.law.Arrests.Takedown kind, dark.law.Arrests.Angle from, Prep prep, boolean surrender, int helpers) {}
    static final List<Trial> TRIALS = List.of(
            new Trial(dark.law.Arrests.Takedown.WALL, dark.law.Arrests.Angle.BACK, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.WALL, dark.law.Arrests.Angle.LEFT, Prep.NONE, true, 0),
            new Trial(dark.law.Arrests.Takedown.BENT_OVER, dark.law.Arrests.Angle.RIGHT, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.TACKLE, dark.law.Arrests.Angle.BACK, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.TACKLE, dark.law.Arrests.Angle.FRONT, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.TACKLE, dark.law.Arrests.Angle.LEFT, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.DIVE, dark.law.Arrests.Angle.BACK, Prep.RUNNING, false, 0),
            new Trial(dark.law.Arrests.Takedown.DIVE, dark.law.Arrests.Angle.FRONT, Prep.RUNNING, false, 0),
            new Trial(dark.law.Arrests.Takedown.KNEEL, dark.law.Arrests.Angle.FRONT, Prep.NONE, true, 0),
            new Trial(dark.law.Arrests.Takedown.CROUCH, dark.law.Arrests.Angle.RIGHT, Prep.CROUCHED, false, 0),
            new Trial(dark.law.Arrests.Takedown.DISARM, dark.law.Arrests.Angle.FRONT, Prep.ARMED, false, 0),
            new Trial(dark.law.Arrests.Takedown.PILE, dark.law.Arrests.Angle.BACK, Prep.NONE, false, 2),
            new Trial(dark.law.Arrests.Takedown.TEAM, dark.law.Arrests.Angle.RIGHT, Prep.NONE, false, 1),
            new Trial(dark.law.Arrests.Takedown.TURN, dark.law.Arrests.Angle.FRONT, Prep.NONE, false, 0),
            new Trial(dark.law.Arrests.Takedown.CALM, dark.law.Arrests.Angle.LEFT, Prep.NONE, true, 0));
    /**
     * Stages a trial: the officer (and any helpers, filled in) posed round the player at a place whose layout calls for the
     * hold, the player prepared and wanted. The officer, or null when the town has no such place.
     */
    static Npc stageTrial(Trial tr, List<Npc> helpers) {
        Npc o = officerNear(g.player.x + 3, g.player.z);
        // helpers: officers nearby for a team hold or a pile (placed before the spot is judged, at the suspect's flank)
        for (Npc n : g.npcs) if (helpers.size() < tr.helpers && n != o && n.alive && n.watch() && !n.soldier) helpers.add(n);
        for (Npc n : g.npcs) if (n != o && !helpers.contains(n) && n.alive && n.watch() && n.distTo(g.player) < 10) { float[] away = CityChecks005.clearSpot(n.x + 40, n.z + 40, 2, 2); g.teleport(n, away[0], DevCity.FLOOR, away[1]); }
        prep(tr.prep);
        float[] at = null;
        if (tr.helpers == 0) at = spotFor(tr.kind, tr.surrender, tr.from, o);
        else {
            // open ground with officers at hand (a pile), or a tight spot with one (a team hold)
            for (int k = 0; k < 60 && at == null; k++) {
                float[] q = CityChecks005.clearSpot(g.player.x + 7 * (k % 7), g.player.z + 7 * (k / 7), tr.kind == dark.law.Arrests.Takedown.PILE ? 6 : 1, tr.kind == dark.law.Arrests.Takedown.PILE ? 6 : 1);
                pose(q[0], q[1], 0, tr.from, o);
                for (int h = 0; h < helpers.size(); h++) g.teleport(helpers.get(h), q[0] + (h == 0 ? 2.5f : -2.5f), DevCity.FLOOR, q[1] + 1.5f);
                if (c.arrests.choose(g.player, o, tr.surrender, false).kind == tr.kind) at = new float[]{q[0], q[1], 0};
            }
            if (at == null) at = spotFor(tr.kind, tr.surrender, tr.from, o);
        }
        if (at == null) return null;
        pose(at[0], at[1], at[2], tr.from, o);
        for (int h = 0; h < helpers.size(); h++) { Npc n = helpers.get(h); n.duty = null; n.hunt = null; g.ai.calm(n); g.teleport(n, at[0] + (h == 0 ? 2.5f : -2.5f), DevCity.FLOOR, at[1] + 1.5f); }
        prep(tr.prep);
        c.enforcement.devWanted(2);
        g.player.hp = g.player.maxHp(); g.player.restraint = 0;
        return o;
    }

    /**
     * A camera on someone, from the side first: the first of sixteen headings whose eye is in the open, sees them, and has
     * nobody standing within a metre of the line to them.
     */
    static float[] viewOf(rpg.actor.Actor p, float dist, float up) {
        for (int k = 0; k < 16; k++) {
            float sy = p.yaw + 0.85f + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * (float) (Math.PI / 8);   // a three-quarter view from the front first
            float cx = p.x - (float) Math.sin(sy) * dist, cy = p.y + up, cz = p.z - (float) Math.cos(sy) * dist;
            if (g.vox.solid((int) Math.floor(cx), (int) Math.floor(cy), (int) Math.floor(cz)) || !g.vox.clear(cx, cy, cz, p.x, p.y + 0.6f, p.z)) continue;
            if (p.tending != 0 && !g.vox.clear(cx, cy, cz, p.tendX, p.tendY + 0.1f, p.tendZ)) continue;
            boolean blocked = false;
            for (Npc n : g.npcs) {
                if (!n.alive || n.distTo(p) < 0.3f || n.distTo(p) > dist + 1) continue;
                float lx = p.x - cx, lz = p.z - cz, ll = (float) Math.hypot(lx, lz), tt = ((n.x - cx) * lx + (n.z - cz) * lz) / (ll * ll);
                if (tt > 0.05f && tt < 0.75f && Math.hypot(cx + lx * tt - n.x, cz + lz * tt - n.z) < 0.7f) { blocked = true; break; }
            }
            if (!blocked) return new float[]{cx, cy, cz, p.x, p.y + 0.6f, p.z};
        }
        float sy = p.yaw + 2.2f;
        return new float[]{p.x - (float) Math.sin(sy) * dist, p.y + up, p.z - (float) Math.cos(sy) * dist, p.x, p.y + 0.6f, p.z};
    }

    /** The streamlined version for residents: the same holds from the place, a struggle shown when they fight it. */
    static void npcTakedowns() {
        t.section("Arrest: contextual holds on residents");
        CityChecks.daytime();
        List<String> seen = new ArrayList<>();
        boolean walked = true, struggled = false, up = true;
        Npc o = officerNear(g.player.x + 3, g.player.z);
        float[] wallAt = spotFor(dark.law.Arrests.Takedown.WALL, true, dark.law.Arrests.Angle.BACK, o);
        float[] openAt = CityChecks005.clearSpot(g.player.x + 20, g.player.z + 20, 6, 6);
        for (int k = 0; k < 2; k++) {
            float[] at = k == 0 ? wallAt : openAt;
            if (at == null) { seen.add("no spot"); continue; }
            Npc s = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, at[0], at[1], 0);
            s.yaw = k == 0 ? at[2] : 0;
            o = officerNear(s.x - (float) -Math.sin(s.yaw) * 1.2f, s.z - (float) -Math.cos(s.yaw) * 1.2f);
            g.teleport(g.player, s.x + 5, DevCity.FLOOR, s.z + 5);
            t.frames(3);
            // the second runs for it first: a resident who fled is taken to the ground
            if (k == 1) s.goal = rpg.ai.Brain.Goal.FLEE;
            g.law.arrest(s, DevCity.CITY, o);
            s.arrestedUntil = g.state.minutes + 600;
            var e = c.arrests.escorts.get(s.id);
            String kind = e == null || e.staging == null ? "none" : e.staging.toString();
            boolean shot = false; float maxTilt = 0;
            for (int i = 0; i < 60 * 12 && e != null && e.stage.equals("CUFFING"); i++) {
                maxTilt = Math.max(maxTilt, s.proneTilt);
                if (s.struggle > 0.3f) struggled = true;
                if (!shot && i == 60 * 2) { shot = true; g.reviewCam = viewOf(s, 3.4f, 1.8f); t.shot("npc-takedown-" + k); g.reviewCam = null; }
                t.frames(1);
            }
            if (e == null || !e.stage.equals("WALKING") && !e.stage.equals("IN") && c.arrests.escorts.containsKey(s.id)) walked = false;
            if (s.proneTilt > 0.05f) up = false;
            seen.add(kind + " (lay " + String.format("%.2f", maxTilt) + ")");
            System.out.printf("    (takedown) resident %d: %s, then %s, standing %s%n", k + 1, kind, e == null ? "-" : e.stage, s.proneTilt <= 0.05f);
            c.arrests.reset();
            g.ai.discard(s);
        }
        t.need("a compliant resident by a wall is cuffed against it " + seen, !seen.isEmpty() && seen.get(0).startsWith("WALL"));
        t.need("a resident who ran is taken to the ground (tackled or dived on) and fights it", seen.size() > 1 && (seen.get(1).startsWith("TACKLE") || seen.get(1).startsWith("DIVE")) && struggled);
        t.need("they are up on their feet and walked off once cuffed", walked && up);
    }

    /** One star, standing still: cop walks up and puts hands on, no baton. */
    static void arrestOneStar() {
        t.section("Arrest: one star, the officer goes hands-on");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        g.ui.console.core.set("ai_ignore_player", "0");
        c.enforcement.devWanted(1);
        Npc o = officerNear(spot[0] + 4, spot[1] + 3);
        if (o == null) { t.need("an officer", false); return; }
        int started = c.arrests.takedownsStarted;
        float hp0 = g.player.hp;
        boolean took = false; String last = "", hitBy = "";
        List<String> trail = new ArrayList<>();
        for (int i = 0; i < 60 * 25 && !took; i++) {
            // only the officer who was put here: keep him on it
            if (o.fightTarget == 0 && o.hunt == null) { o.fightTarget = g.player.id; o.provokedBy = g.player.id; o.provokedUntil = g.time + 30; o.nextThink = 0; }
            float before = g.player.hp;
            t.frames(1);
            took = c.arrests.busy();
            if (g.player.hp < before - 0.01f) hitBy += String.format("%.1f%s ", before - g.player.hp, took ? "@hold" : "") + (g.actor(g.player.cs.lastAttacker) instanceof Npc h ? h.name : "?") + "(" + (h0(g.player.cs.lastAttacker)) + ") ";
            last = o.lastOutcome;
            var of = c.melee.of(o);
            String step = o.lastOutcome + (of != null && of.tech != null ? "/" + of.tech.id : "") + " *" + c.enforcement.stars();
            if (trail.isEmpty() || !trail.get(trail.size() - 1).equals(step)) trail.add(step);
        }
        System.out.println("    (arrest) officer trail: " + trail);
        float hpAtHold = g.player.hp;
        System.out.printf("    (arrest) one star: took hold %s, phase %s, officer '%s', d %.1f, hp %.1f -> %.1f at the hold, hits before it: %s%n", took, c.arrests.phase, last, o.distTo(g.player), hp0, hpAtHold, hitBy);
        t.need("at one star an officer in reach takes hold of the player (a takedown, not a beating)", took && c.arrests.takedownsStarted == started + 1);
        t.need("no blows on the way in", hpAtHold >= hp0 - 0.01f);
        // no struggle: the cuffs and the booking follow
        for (int i = 0; i < 60 * 20 && c.arrests.busy(); i++) t.frames(1);
        t.need("not resisted, it ends in custody", g.law.inCustody(g.player));
        t.need("booked: the stars are gone", !g.law.inCustody(g.player) || c.enforcement.stars() == 0);
        if (g.law.inCustody(g.player)) { c.law.release(); t.frames(10); }
        c.enforcement.devWanted(0);
    }

    /** Two stars, the player beaten down: the officer stops hitting and takes them. */
    static void arrestBeaten() {
        t.section("Arrest: two stars, a beaten player is taken in");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        g.ui.console.core.set("ai_ignore_player", "0");
        c.enforcement.devWanted(2);
        g.player.hp = Math.max(1, g.player.maxHp() * 0.3f);
        Npc o = officerNear(spot[0] + 2.5f, spot[1] + 1);
        if (o == null) { t.need("an officer", false); return; }
        int started = c.arrests.takedownsStarted;
        boolean took = false;
        for (int i = 0; i < 60 * 25 && !took; i++) {
            if (o.fightTarget == 0) { o.fightTarget = g.player.id; o.provokedBy = g.player.id; o.provokedUntil = g.time + 30; o.nextThink = 0; }
            t.frames(1);
            took = c.arrests.busy();
        }
        System.out.printf("    (arrest) beaten: took %s, officer '%s', hp %.0f/%.0f%n", took, o.lastOutcome, g.player.hp, (float) g.player.maxHp());
        t.need("a wanted player beaten down is taken hold of", took && c.arrests.takedownsStarted == started + 1);
        for (int i = 0; i < 60 * 20 && c.arrests.busy(); i++) t.frames(1);
        if (g.law.inCustody(g.player)) { c.law.release(); t.frames(10); }
        c.enforcement.devWanted(0);
    }

    /** A resident fighting an officer, worn down: cuffed, not beaten to death. */
    static void npcSubdued() {
        t.section("Arrest: a resident worn down in a fight with an officer is cuffed");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x + 20, g.player.z + 20, 6, 6);
        Npc s = CityChecks008.victim(spot[0], spot[1]);
        Npc o = officerNear(spot[0] + 1.2f, spot[1]);
        if (s == null || o == null) { t.need("a resident and an officer", false); return; }
        s.duty = null; g.teleport(s, spot[0], DevCity.FLOOR, spot[1]); if (!s.loaded) g.ai.reload(s);
        g.teleport(g.player, spot[0] + 8, DevCity.FLOOR, spot[1] + 8);
        // the resident has just swung at the officer and is spent
        s.hp = Math.max(1, s.maxHp() * 0.25f); s.cs.lastAttack = g.time;
        s.fightTarget = o.id; s.provokedBy = o.id; s.provokedUntil = g.time + 30;
        o.fightTarget = s.id; o.provokedBy = s.id; o.provokedUntil = g.time + 30; o.cs.lastAttacker = s.id; o.cs.lastHurt = g.time; o.nextThink = 0;
        int t0 = c.apprehension.takedowns;
        boolean cuffed = false;
        for (int i = 0; i < 60 * 20 && !cuffed; i++) { t.frames(1); cuffed = g.law.inCustody(s); }
        System.out.printf("    (arrest) resident: cuffed %s, takedowns %d -> %d, hp %.0f, alive %s, officer '%s'%n", cuffed, t0, c.apprehension.takedowns, s.hp, s.alive, o.lastOutcome);
        t.need("the officer takes the worn-down resident into custody, alive", cuffed && s.alive);
    }

    /** Knocked out in front of a cop: the cop cuffs them where they lie. */
    static void npcKnockedOut() {
        t.section("Arrest: a resident knocked out in a fight with an officer is cuffed");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x + 20, g.player.z - 20, 6, 6);
        Npc s = CityChecks008.victim(spot[0], spot[1]);
        Npc o = officerNear(spot[0] + 3, spot[1]);
        if (s == null || o == null) { t.need("a resident and an officer", false); return; }
        s.duty = null; g.teleport(s, spot[0], DevCity.FLOOR, spot[1]); if (!s.loaded) g.ai.reload(s);
        g.teleport(g.player, spot[0] + 8, DevCity.FLOOR, spot[1] + 8);
        s.fightTarget = o.id; s.cs.lastAttack = g.time;
        o.fightTarget = s.id; o.provokedBy = s.id; o.provokedUntil = g.time + 30;
        t.frames(5);
        c.consciousness.knockOut(s, o, 0.5f, 1, 0);
        boolean cuffed = false;
        for (int i = 0; i < 60 * 25 && !cuffed; i++) { t.frames(1); cuffed = g.law.inCustody(s); }
        System.out.printf("    (arrest) knocked out: cuffed %s, out %s, officer %.1f m '%s'%n", cuffed, c.consciousness.unconscious(s), o.distTo(s), o.lastOutcome);
        t.need("the officer cuffs a suspect knocked out in front of them", cuffed);
    }

    /** A suspect shot through the head is dead: nobody revives them to cuff them. */
    static void deadSuspect() {
        t.section("Police: a suspect killed outright is not revived for an arrest");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x - 20, g.player.z + 20, 6, 6);
        Npc s = CityChecks008.victim(spot[0], spot[1]);
        Npc o = officerNear(spot[0] + 3, spot[1]);
        if (s == null || o == null) { t.need("a resident and an officer", false); return; }
        s.duty = null; g.teleport(s, spot[0], DevCity.FLOOR, spot[1]); if (!s.loaded) g.ai.reload(s);
        g.teleport(g.player, spot[0] + 10, DevCity.FLOOR, spot[1] + 10);
        s.fightTarget = o.id; o.fightTarget = s.id; o.provokedBy = s.id; o.provokedUntil = g.time + 30;
        c.apprehension.takeHold(o, s);   // no grounds to cuff yet (fresh): opens nothing
        // a round through the head
        s.cs.lastRanged = true; s.cs.hitPart = 2; s.cs.hitAt = g.time;
        long treated0 = c.recovery.treated;
        g.combat.bleedOutNow(s);
        t.frames(5);
        boolean downed = c.recovery.isDowned(s), dead = !s.alive;
        boolean revived = false, cuffed = false;
        for (int i = 0; i < 60 * 30; i++) { t.frames(1); revived |= s.alive; cuffed |= g.law.inCustody(s); }
        System.out.printf("    (police) dead suspect: downed %s, dead %s, revived %s, cuffed %s, treated %d -> %d%n", downed, dead, revived, cuffed, treated0, c.recovery.treated);
        t.need("a head shot is death, not a downed window", dead && !downed);
        t.need("nobody brings them back to arrest them", !revived && !cuffed && c.recovery.treated == treated0);
    }

    /** Dying ends the wanted response: stars to zero, no cop still swinging, and it doesn't snap back at the hospital. */
    static void deathClearsWanted() {
        t.section("Wanted: death clears the response");
        CityChecks.daytime();
        g.ui.console.core.set("ai_ignore_player", "0");
        c.enforcement.devWanted(2);
        Npc o = officerNear(g.player.x + 3, g.player.z + 3);
        if (o != null) { o.fightTarget = g.player.id; o.provokedBy = g.player.id; o.provokedUntil = g.time + 30; }
        int before = c.enforcement.stars();
        c.enforcement.recovered(c.me);
        t.frames(60 * 5);
        int after = c.enforcement.stars();
        boolean swinging = false; for (Npc n : g.npcs) if (n.watch() && n.fightTarget == g.player.id) swinging = true;
        System.out.printf("    (wanted) death: stars %d -> %d, officers on the player %s%n", before, after, swinging);
        t.need("after death the stars are zero and stay zero for a while", before > 0 && after == 0);
        t.need("no officer is still fighting the player", !swinging);
        c.enforcement.devWanted(0);
    }

    /** Search runs out: the tier stays as red heat. At six stars the search running out changes nothing. */
    static void wantedHeat() {
        t.section("Wanted: heat keeps the tier, six stars stays locked");
        CityChecks.daytime();
        g.ui.console.core.set("ai_ignore_player", "1");   // nobody can re-acquire the player
        try {
            c.enforcement.devWanted(3);
            t.frames(5);
            for (var in : c.enforcement.incidents.values()) if (in.links.containsKey(c.me) && in.stars > 0) {
                in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING; in.searchUntil = g.time - 1;
                var l = in.links.get(c.me); if (l.stage.ordinal() < dark.law.Enforcement.Stage.CONFIRMED.ordinal()) l.stage = dark.law.Enforcement.Stage.CONFIRMED;
            }
            t.frames(30);
            int[] h = c.enforcement.hud();
            var ph = dark.law.Enforcement.Phase.values()[h[1]];
            System.out.printf("    (wanted) after the search: %d %s%n", h[0], ph);
            t.need("a search that runs out leaves heat at the same tier (red, nobody responding)", ph == dark.law.Enforcement.Phase.RESIDUAL && h[0] == 3);
            dark.law.Enforcement.Incident hot = null;
            for (var in : c.enforcement.incidents.values()) if (in.links.containsKey(c.me) && in.retained > 0) hot = in;
            t.need("heat lasts an hour a star", hot != null && Math.abs(hot.heatUntil - g.state.minutes - 180) < 5);
            if (hot != null) { hot.heatUntil = g.state.minutes - 1; t.frames(30); }
            System.out.printf("    (wanted) after the heat ran out: phase %s, case %s%n", c.enforcement.phase(), hot == null ? "-" : hot.pursuit);
            t.need("when the heat runs out the stars go, a named case stays dormant", c.enforcement.phase() != dark.law.Enforcement.Phase.RESIDUAL && hot != null && hot.pursuit == dark.law.Enforcement.Pursuit.DORMANT);
            c.enforcement.devWanted(0);
            c.enforcement.devWanted(6);
            t.frames(5);
            for (var in : c.enforcement.incidents.values()) if (in.links.containsKey(c.me) && in.stars > 0) { in.pursuit = dark.law.Enforcement.Pursuit.SEARCHING; in.searchUntil = g.time - 1; }
            t.frames(60 * 3);
            System.out.printf("    (wanted) six stars after the search ran out: %d%n", c.enforcement.stars());
            t.need("six stars does not drop when the search runs out", c.enforcement.stars() == 6);
            c.enforcement.recovered(c.me);
            t.frames(10);
            t.need("death ends the six-star lock and the heat", c.enforcement.stars() == 0 && c.enforcement.hud()[1] != dark.law.Enforcement.Phase.RESIDUAL.ordinal());
        } finally { g.ui.console.core.set("ai_ignore_player", "0"); c.enforcement.devWanted(0); }
    }

    /** Quick asserts for this round's one-line bug fixes. */
    static void fixesBatch() {
        t.section("Fixes: weapon behind the back, K9 allies, crouch binding");
        CityChecks.daytime();
        // a draw behind someone's back goes unnoticed
        float[] spot = CityChecks005.clearSpot(g.player.x + 15, g.player.z - 15, 5, 5);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]);
        Npc v = CityChecks008.victim(spot[0], spot[1] - 2.5f);
        if (v != null) {
            v.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.STANDOFF, 0, spot[0], spot[1] - 2.5f, 0, false, g.time + 10, "standing about");
            g.teleport(v, spot[0], DevCity.FLOOR, spot[1] - 2.5f);
            v.yaw = v.wantYaw = 0;   // facing -z: back to the player
            t.frames(20);
            boolean sees = g.ai.canSee(v, g.player);
            float seen0 = v.armsSeen;
            g.ai.arms.shown(g.player, rpg.ai.Arms.Kind.DRAW);
            t.frames(5);
            System.out.printf("    (fix) behind the back: can see %s, arms seen %.2f -> %.2f, goal %s%n", sees, seen0, v.armsSeen, v.goal);
            t.need("a weapon drawn behind someone's back goes unnoticed", sees || v.armsSeen == seen0);
            v.duty = null;
        } else t.need("a resident to stand there", false);
        // the K9 is on the officers' side
        rpg.animal.Animal dog = null;
        for (var a : g.animals.all()) if (rpg.ai.AiSystem.k9(a)) { dog = a; break; }
        Npc cop = null; for (Npc n : g.npcs) if (n.watch() && n.alive) { cop = n; break; }
        if (dog != null && cop != null) t.need("officers and their K9 are allies", rpg.ai.AiSystem.alliedWatch(cop, dog) && rpg.ai.AiSystem.alliedWatch(dog, cop));
        else System.out.println("    (fix) no K9 on duty to check");
        // a preferences file that traded Crouch onto Turn Around's chord loads back to Left Control
        int ctrlS = 83 | (2 << 16);
        var prefs = rpg.Preferences.from(java.util.Map.of("version", 4, "keys", java.util.Map.of("CROUCH", rpg.Preferences.Action.QUICK_TURN.defaultKey, "QUICK_TURN", ctrlS)));
        System.out.printf("    (fix) crouch %d (want %d), turn around %d (want %d)%n", prefs.keys.get(rpg.Preferences.Action.CROUCH), rpg.Preferences.Action.CROUCH.defaultKey, prefs.keys.get(rpg.Preferences.Action.QUICK_TURN), rpg.Preferences.Action.QUICK_TURN.defaultKey);
        t.need("crouch comes back to Left Control", prefs.keys.get(rpg.Preferences.Action.CROUCH) == rpg.Preferences.Action.CROUCH.defaultKey);
        t.need("turn around comes back to its default", prefs.keys.get(rpg.Preferences.Action.QUICK_TURN) == rpg.Preferences.Action.QUICK_TURN.defaultKey);
    }

    private static String h0(long id) { return g.actor(id) instanceof Npc n && n.main() != null && !n.sheathed ? n.main().id : "fists"; }

    static Npc officerNear(float x, float z) {
        Npc o = g.actor(dark.ai.Residents.id("officer")) instanceof Npc n ? n : null;
        if (o == null) return null;
        o.duty = null; o.hunt = null; o.fightTarget = 0; o.cs.staggered = 0; g.ai.calm(o);
        g.teleport(o, x, DevCity.FLOOR, z); o.nextThink = 0;
        return o;
    }
    /** A review camera on the player and whoever has hold of them, from the front quarter. */
    static void lookAtPlayer() {
        var p = g.player;
        float fx = (float) -Math.sin(p.yaw), fz = (float) -Math.cos(p.yaw), rx = (float) Math.cos(p.yaw), rz = (float) -Math.sin(p.yaw);
        g.reviewCam = new float[]{p.x + fx * 3.2f + rx * 1.6f, p.y + 1.7f, p.z + fz * 3.2f + rz * 1.6f, p.x, p.y + 1.0f, p.z};
    }

    /**
     * The arrest's resistance window, mashed (gamefixes: the arrest and resistance mechanic): the officer closes, takes hold
     * from behind, the window opens on F; pressed fast enough the player breaks free - the officer staggered, the pursuit
     * back on, a star more - and the struggle is in the body while it lasts.
     */
    static void arrestResist() {
        int before = c.arrests.brokeFree;
        t.section("Arrest: resisting by mashing F");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        c.enforcement.devWanted(2);
        int stars0 = c.enforcement.stars();
        Npc o = officerNear(spot[0] + 3, spot[1] + 3);
        if (o == null) { t.need("an officer to make the arrest", false); return; }
        g.ui.console.core.set("ai_ignore_player", "0");
        c.arrests.player(o, false);
        boolean grappled = false, window = false, struggled = false, locked = true, shotRes = false;
        float maxStruggle = 0;
        double pressAt = 0;
        for (int i = 0; i < 60 * 15 && c.arrests.busy(); i++) {
            var ph = c.arrests.phase;
            grappled |= ph == dark.law.Arrests.Phase.GRAPPLE;
            if (ph == dark.law.Arrests.Phase.RESIST) {
                window = true;
                if (g.time >= pressAt) { c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); pressAt = g.time + 0.11; }
                g.controller.in.mainDown = i % 2 == 0;   // trying to swing as well: locked out
                if (g.player.cs.phase != rpg.actor.Actor.Combat.Phase.IDLE) locked = false;
                maxStruggle = Math.max(maxStruggle, g.player.struggle);
                if (g.player.struggle > 0.6f && !shotRes) { shotRes = true; lookAtPlayer(); t.shot("arrest-resisting"); }
            }
            struggled |= g.player.struggle > 0.5f;
            t.frames(1);
        }
        g.controller.in.mainDown = false; g.reviewCam = null;
        int stars1 = c.enforcement.stars();
        System.out.printf("    (stress) resist: grapple %s window %s, struggle peak %.2f, broke free %d, stars %d -> %d, officer staggered %.1f, difficulty x%.2f, law %s%n",
                grappled, window, maxStruggle, c.arrests.brokeFree, stars0, stars1, o.cs.staggered, c.arrests.coefficient, c.law.state);
        t.need("the officer takes hold before the window opens", grappled && window);
        t.need("the struggle shows in the body while F is mashed", struggled);
        t.need("weapons and blows are locked out while held", locked);
        t.need("mashing fast enough breaks the hold: free, the pursuit on, a star more", c.arrests.brokeFree == before + 1 && c.law.state == dark.law.CityLaw.State.FREE && stars1 == Math.min(6, stars0 + 1) && g.player.restraint == 0);
        c.enforcement.devWanted(0);
    }

    /** No input in the window (or compliance): the cuffs go on and the booking follows; surrender takes the same path. */
    static void arrestComply() {
        t.section("Arrest: no resistance, then surrender");
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        c.enforcement.devWanted(2);
        Npc o = officerNear(spot[0] + 2, spot[1] - 2);
        if (o == null) { t.need("an officer to make the arrest", false); return; }
        c.arrests.player(o, true);
        boolean cuffShot = false, cuffed = false; float framed = 0;
        for (int i = 0; i < 60 * 15 && c.arrests.busy(); i++) {
            if (c.arrests.phase == dark.law.Arrests.Phase.CUFFING) { cuffed = true; if (!cuffShot) { cuffShot = true; t.frames(10); framed = c.arrests.framing; t.shot("arrest-cuffed-player-camera"); lookAtPlayer(); t.frames(10); t.shot("arrest-cuffed"); } }
            t.frames(1);
        }
        g.reviewCam = null;
        t.need(String.format("the camera turns round to frame the hold side-on (%.2f)", framed), framed > 0.5f);
        System.out.printf("    (stress) comply: cuffed %s, law %s, cell %d, restraint %d, ended %s%n", cuffed, c.law.state, c.law.cell, g.player.restraint, c.arrests.lastEnd);
        t.need("surrendering, with no struggle, the cuffs go on and the booking follows", cuffed && c.law.state == dark.law.CityLaw.State.INCARCERATED && g.player.restraint == 0);
        c.law.release();
    }

    /**
     * Anyone else arrested is cuffed where they stand and walked by the officer to a cell (gamefixes): the walk is real (the
     * prisoner leads, the officer at their shoulder), the cell door opened and locked behind them, and a second prisoner
     * goes to another cell while one is free.
     */
    static void escortToCell() {
        t.section("Arrest: walked to a cell");
        CityChecks.daytime();
        var station = DevCity.place("police");
        float[] rel = station.point("release");
        List<Integer> cells = new ArrayList<>();
        int walked0 = c.arrests.walkedIn;
        boolean shotWalk = false; boolean shotStall = false;
        for (int k = 0; k < 2; k++) {
            float[] spot = CityChecks005.clearSpot(rel[0], rel[2] + 2, 3, 3);
            Npc s = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0], spot[1], 0);
            Npc o = officerNear(spot[0] + 1.2f, spot[1]);
            if (o == null) { t.need("an officer to make the arrest", false); return; }
            g.teleport(g.player, spot[0] + 4, DevCity.FLOOR, spot[1] + 4);
            t.frames(5);
            g.law.arrest(s, DevCity.CITY, o);
            s.arrestedUntil = g.state.minutes + 600;
            var e = c.arrests.escorts.get(s.id);
            boolean cuffedShown = false;
            float sx = s.x, sz = s.z;
            for (int i = 0; i < 60 * 120 && c.arrests.escorts.containsKey(s.id); i++) {
                if (e != null && e.stage.equals("CUFFING") && s.restraint == rpg.actor.Actor.CUFFED && !cuffedShown) { cuffedShown = true; if (k == 0) { g.reviewCam = new float[]{s.x + 2.5f, s.y + 1.7f, s.z + 2.5f, s.x, s.y + 1, s.z}; t.shot("escort-cuffing"); g.reviewCam = null; } }
                if (k == 0 && !shotWalk && e != null && e.stage.equals("WALKING") && g.time - e.since > 3) { shotWalk = true; g.reviewCam = new float[]{s.x + 3, s.y + 1.8f, s.z + 3, s.x, s.y + 1, s.z}; t.shot("escort-walking"); g.reviewCam = null; }
                if (e != null && !shotStall && g.time - e.progressAt() > 20) { shotStall = true; g.reviewCam = new float[]{s.x + 4, s.y + 6, s.z + 4, s.x, s.y + 0.5f, s.z}; t.shot("escort-stalled-" + k); g.reviewCam = null;
                    System.out.printf("    (stress) stalled: suspect (%.1f, %.1f) yaw %.2f legs %s goal (%.1f, %.1f) officer (%.1f, %.1f) %s%n", s.x, s.z, s.yaw, s.legs != null, s.duty == null ? 0 : s.duty.x, s.duty == null ? 0 : s.duty.z, o.x, o.z, s.lastOutcome); }
                if (k == 0 && e != null && i % 300 == 0) System.out.printf("    (trace) %.0f s: suspect (%.1f, %.1f) %s / officer (%.1f, %.1f) %s, lag %.1f, %s%n", g.time, s.x, s.z, s.lastOutcome, o.x, o.z, o.lastOutcome, s.distTo(o), e.trace());
                // the player tags along so the walk stays in sight
                if (g.player.distTo(s) > 9) { float[] back = CityChecks005.clearSpot(s.x + (float) Math.sin(s.yaw) * 5, s.z + (float) Math.cos(s.yaw) * 5, 1, 1); g.teleport(g.player, back[0], DevCity.FLOOR, back[1]); }
                t.frames(1);
            }
            int cell = c.arrests.cellOf.getOrDefault(s.id, -1);
            cells.add(cell);
            float[] cp = station.point("cell" + Math.max(1, cell));
            var door = dark.world.CityFixtures.DOORS.get("police/Cell " + cell + " door");
            System.out.printf("    (stress) escort %d: %s, cell %d, walked %.1f m, in the cell %.2f m from its middle, door %s; %s%n", k + 1, e == null ? "placed directly" : e.stage, cell,
                    Math.hypot(s.x - sx, s.z - sz), Math.hypot(s.x - cp[0], s.z - cp[2]), door == null ? "none" : (door.locked ? "locked" : "unlocked") + (door.open ? " open" : " shut"), c.arrests.log.isEmpty() ? "" : c.arrests.log.get(c.arrests.log.size() - 1));
            if (k == 0) {
                t.need("the cuffs go on where the suspect stands, shown", cuffedShown);
                t.need("the officer walks them in to the cell (not a teleport)", c.arrests.walkedIn == walked0 + 1 && Math.hypot(s.x - cp[0], s.z - cp[2]) < 1.2);
                t.need("the cell is shut and locked behind them", door != null && door.locked && !door.open);
                g.reviewCam = new float[]{cp[0] + 4, DevCity.FLOOR + 1.7f, cp[2] + 1, cp[0], DevCity.FLOOR + 1, cp[2]};
                t.shot("escort-in-cell"); g.reviewCam = null;
            }
        }
        t.need("a second prisoner gets a cell of their own while one is free " + cells, cells.size() == 2 && cells.get(0) > 0 && !cells.get(0).equals(cells.get(1)));
    }

    /**
     * One arrest of the player from a standing start with a given mash rate (presses a second; 0 none), and an optional
     * interruption; returns the outcome ("broke free", "booked", "aborted", "running") and leaves the player free.
     */
    static String arrestOnce(float rate, int extraOfficers, java.util.function.Consumer<Npc> during, float[] coefficient) {
        CityChecks.daytime();
        g.player.hp = g.player.maxHp(); g.player.restraint = 0;
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]); g.controller.snapTo(0);
        c.enforcement.devWanted(2);
        Npc o = officerNear(spot[0] + 2, spot[1] + 2);
        // nobody else close unless asked for: the odds are the scene's, not whoever drifted over from the last one
        for (Npc n : g.npcs) if (n != o && n.alive && n.watch() && n.distTo(g.player) < 12) { n.duty = null; n.hunt = null; float[] away = CityChecks005.clearSpot(n.x + 40, n.z + 40, 2, 2); g.teleport(n, away[0], DevCity.FLOOR, away[1]); }
        List<Npc> more = new ArrayList<>();
        for (Npc n : g.npcs) if (more.size() < extraOfficers && n != o && n.alive && n.watch() && !n.soldier) more.add(n);
        for (int k = 0; k < more.size(); k++) { Npc n = more.get(k); n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.CORDON, 0, spot[0] - 2 - k, spot[1] + 3, 0, false, g.time + 60, "backing up"); g.teleport(n, spot[0] - 2 - k, DevCity.FLOOR, spot[1] + 3); n.hunt = null; n.fightTarget = 0; }
        int free0 = c.arrests.brokeFree, booked0 = c.arrests.cuffed;
        c.arrests.player(o, false);
        double next = 0; boolean interrupted = false;
        for (int i = 0; i < 60 * 20 && c.arrests.busy(); i++) {
            if (c.arrests.phase == dark.law.Arrests.Phase.RESIST) {
                if (coefficient != null) coefficient[0] = c.arrests.coefficient;
                if (rate > 0 && g.time >= next) { c.klasp.press(dark.klasp.Klasp.Slot.POSITIVE); next = g.time + 1 / rate; }
                if (during != null && !interrupted && g.time - c.arrests.phaseAt > 1) { interrupted = true; during.accept(o); }
            }
            t.frames(1);
        }
        String out = c.arrests.busy() ? "running" : c.arrests.brokeFree > free0 ? "broke free" : c.law.state == dark.law.CityLaw.State.INCARCERATED ? "booked" : c.arrests.cuffed > booked0 ? "cuffed, not booked" : "aborted";
        boolean clean = g.player.restraint == 0 && g.player.cs.heldT <= 0.01f && !c.klasp.qte.active();
        if (!clean) out += " (left restrained)";
        if (c.law.state == dark.law.CityLaw.State.INCARCERATED) c.law.release();
        c.enforcement.devWanted(0);
        for (Npc n : more) { n.duty = null; }
        if (o.alive) { o.duty = null; g.ai.calm(o); o.cs.staggered = 0; }
        t.frames(10);
        return out;
    }

    /**
     * The resistance window under stress (gamefixes: the arrest mechanic must work): mash rates from none to frantic give a
     * clean threshold (slow fails, fast breaks free, never the other way round); more officers and repeated attempts make
     * it harder; the hold broken by the officer going down frees the player with every control back; running from the
     * approach counts as resisting.
     */
    static void arrestStress() {
        t.section("Arrest stress: rates, odds and interruptions");
        float[] rates = {0, 1.5f, 3, 4.5f, 6, 8, 11};
        List<String> outs = new ArrayList<>();
        for (float r : rates) { c.arrests.attempts = 0; outs.add(arrestOnce(r, 0, null, null)); }
        System.out.println("    (stress) presses a second -> outcome: " + java.util.stream.IntStream.range(0, rates.length).mapToObj(i -> rates[i] + "=" + outs.get(i)).toList());
        int firstFree = outs.indexOf("broke free");
        boolean monotonic = firstFree > 0;
        for (int i = 0; i < outs.size(); i++) if (firstFree >= 0 && (i < firstFree ? !outs.get(i).equals("booked") : !outs.get(i).equals("broke free"))) monotonic = false;
        t.need("no input is cuffed and booked; a frantic mash breaks free", outs.get(0).equals("booked") && outs.get(outs.size() - 1).equals("broke free"));
        t.need("the threshold is clean: every rate below it booked, every rate above it free", monotonic);
        t.need("a lazy tap is not enough (1.5 a second is booked)", outs.get(1).equals("booked"));
        // the odds: alone vs three officers close, and a second attempt
        dark.law.Arrests A = c.arrests;
        float[] alone = {0}, crowd = {0}, again = {0};
        A.attempts = 0; arrestOnce(11, 0, null, alone);
        arrestOnce(11, 0, null, again);
        A.attempts = 0; arrestOnce(11, 3, null, crowd);
        System.out.printf("    (stress) difficulty: alone x%.2f, three officers close x%.2f, a second attempt x%.2f%n", alone[0], crowd[0], again[0]);
        t.need("officers close make it harder to break free", crowd[0] > alone[0]);
        t.need("each attempt makes the next harder", again[0] > alone[0]);
        // the officer goes down mid-hold: free, all controls back
        String hit = arrestOnce(0, 0, o -> { o.cs.staggered = 2; }, null);
        System.out.println("    (stress) officer staggered mid-hold -> " + hit);
        t.need("the hold broken from outside frees the player with the controls back", hit.equals("aborted"));
        // running from the approach
        CityChecks.daytime();
        float[] spot = CityChecks005.clearSpot(g.player.x, g.player.z, 6, 6);
        g.teleport(g.player, spot[0], DevCity.FLOOR, spot[1]);
        c.enforcement.devWanted(2);
        int s0 = c.enforcement.stars();
        Npc o = officerNear(spot[0] + 6, spot[1] + 6);
        o.cs.staggered = 0;
        c.arrests.player(o, false);
        t.frames(2);
        float[] far = CityChecks005.clearSpot(spot[0] - 16, spot[1] - 16, 3, 3);
        g.teleport(g.player, far[0], DevCity.FLOOR, far[1]);
        for (int i = 0; i < 60 && c.arrests.busy(); i++) t.frames(1);
        System.out.printf("    (stress) ran from the approach: busy %s, stars %d -> %d%n", c.arrests.busy(), s0, c.enforcement.stars());
        t.need("running from an officer closing in to cuff counts as resisting (a star more)", !c.arrests.busy() && c.enforcement.stars() == Math.min(6, s0 + 1));
        c.enforcement.devWanted(0);
    }

    /**
     * Escorts under load: five arrests near the station in a row. The first three get a cell each, the rest share the least
     * crowded; every prisoner ends in a cell, nobody stays cuffed, every officer is freed. An arrest far from the player is
     * not walked step by step: the prisoner is put in a cell.
     */
    static void escortStress() {
        t.section("Escort stress: five prisoners, three cells");
        CityChecks.daytime();
        var station = DevCity.place("police");
        float[] rel = station.point("release");
        List<Npc> held = new ArrayList<>(); List<Npc> officers = new ArrayList<>();
        Npc[] cops = g.npcs.stream().filter(n -> n.alive && n.watch() && !n.soldier && n.loaded).limit(5).toArray(Npc[]::new);
        if (cops.length < 2) { t.need("officers for the escorts", false); return; }
        double start = g.time;
        for (int k = 0; k < 5; k++) {
            float[] spot = CityChecks005.clearSpot(rel[0] + (k % 3) * 2 - 2, rel[2] + 3 + (k / 3) * 2, 2, 2);
            Npc s = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, spot[0], spot[1], 0);
            Npc o = cops[k % cops.length];
            o.duty = null; o.hunt = null; o.fightTarget = 0; g.ai.calm(o);
            g.teleport(o, spot[0] + 1, DevCity.FLOOR, spot[1]);
            g.teleport(g.player, spot[0] + 5, DevCity.FLOOR, spot[1] + 5);
            t.frames(3);
            g.law.arrest(s, DevCity.CITY, o);
            s.arrestedUntil = g.state.minutes + 600;
            held.add(s); officers.add(o);
            // the next arrest a little later, while the first walks are under way
            for (int i = 0; i < 60 * 4; i++) t.frames(1);
        }
        for (int i = 0; i < 60 * 240 && !c.arrests.escorts.isEmpty(); i++) {
            // keep the player near the station so the walks stay in sight
            if (i == 0) { float[] watch = CityChecks005.clearSpot(rel[0] + 9, rel[2] + 9, 1, 1); g.teleport(g.player, watch[0], DevCity.FLOOR, watch[1]); }
            t.frames(1);
        }
        java.util.Map<Integer, Integer> perCell = new java.util.TreeMap<>();
        int inCells = 0, cuffed = 0, busyCops = 0;
        for (Npc s : held) {
            int cell = c.arrests.cellOf.getOrDefault(s.id, -1);
            perCell.merge(cell, 1, Integer::sum);
            if (dark.law.Custody.inBlock(s.x, s.z)) inCells++;
            if (s.restraint != 0) cuffed++;
        }
        for (Npc o : officers) if (o.duty != null && o.duty.kind == rpg.ai.Duty.Kind.ESCORT) busyCops++;
        System.out.printf("    (stress) %.0f s: cells %s, in the block %d of %d, still cuffed %d, officers still escorting %d, walked in %d, placed %d; %s%n",
                g.time - start, perCell, inCells, held.size(), cuffed, busyCops, c.arrests.walkedIn, c.arrests.placedDirect, c.arrests.log.subList(Math.max(0, c.arrests.log.size() - 5), c.arrests.log.size()));
        t.need("every escort finishes within four minutes", c.arrests.escorts.isEmpty());
        t.need("every prisoner ends in the cell block", inCells == held.size());
        t.need("the three cells each get one before any is shared", perCell.size() == 3 && perCell.values().stream().allMatch(v -> v >= 1 && v <= 2));
        t.need("nobody is left cuffed in a cell, and every officer is freed", cuffed == 0 && busyCops == 0);
        t.need("most of them are walked in rather than placed", c.arrests.walkedIn >= 3);
        // far from the player: put in a cell, not simulated
        int placed0 = c.arrests.placedDirect;
        float[] farSpot = CityChecks005.clearSpot(rel[0] + 140, rel[2] + 140, 3, 3);
        Npc s = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, farSpot[0], farSpot[1], 0);
        g.teleport(cops[0], farSpot[0] + 1, DevCity.FLOOR, farSpot[1]);
        t.frames(3);
        g.law.arrest(s, DevCity.CITY, cops[0]); s.arrestedUntil = g.state.minutes + 600;
        for (int i = 0; i < 60 * 3; i++) t.frames(1);
        t.need("an arrest out of the player's sight puts the prisoner straight in a cell", c.arrests.placedDirect > placed0 && dark.law.Custody.inBlock(s.x, s.z));
        for (Npc h : held) { h.arrestedUntil = g.state.minutes; }
        s.arrestedUntil = g.state.minutes;
        t.frames(30);
        held.add(s);
        for (Npc h : held) g.ai.discard(h);
    }
}
