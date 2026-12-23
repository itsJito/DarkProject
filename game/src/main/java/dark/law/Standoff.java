package dark.law;

import dark.City;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;

/**
 * A standoff with the police (gamefixes): a gun turned on an officer is talked down before it is shot at.
 * <ul>
 * <li>Every able officer who can see it joins: they draw, hold where they are (or, two or more, spread into a ring round
 * the suspect) and order the weapon lowered. Nobody closes in on a raised gun and nobody fires while it stays quiet.</li>
 * <li>Lowered (aim released, or holstered) and kept down, the standoff ends and the ordinary arrest goes ahead: they come
 * in and take the suspect.</li>
 * <li>Kept up, it ends in fire after a fixed time: {@value #DEADLINE_ONE} s for one officer alone; with others there,
 * {@value #DEADLINE_MANY} s, and before that they try to subdue without killing - one closes from behind to tackle and
 * disarm, and if that fails it is the baton - and only after that the gun.</li>
 * <li>A shot from the suspect ends the talking at once (that is a shooting, fought as one).</li>
 * </ul>
 * Raising it again soon after complying earns a shorter fuse.
 */
public final class Standoff {
    public static boolean challengedSince(Npc officer,double since) {
        for(Orders order:new Orders[]{Orders.PATROL,Orders.SWAT,Orders.MILITARY})
            if(!order.ready(officer,since,0)) return true;
        return false;
    }
    public enum State { NONE, HOLDING, TACKLE, BATON, SUBDUED, LETHAL }
    public static final double DEADLINE_ONE = 10, DEADLINE_MANY = 20, SUBDUE_AT = 6, BATON_FOR = 8, LOWERED_FOR = 1.2, SIGHT = 35, LEAVE = 45, REPEAT_WINDOW = 30;
    public static final float RING = 6f;

    private final Rpg g;
    private final City city;
    public State state = State.NONE;
    public final Set<Long> officers = new LinkedHashSet<>();
    public long tackler;
    private long followUp, followIncident;
    private String followJurisdiction;
    private double followUntil, retryAt;
    private Duty accepted;
    private boolean loweredWeapon;
    private double nextContactCheck;
    public int handoffs;
    public double startedAt, loweredSince = -1, lastOrder, deadline, phaseAt, endedAt = -1e9, arrestAt = -1;
    public String outcome = "";
    public int started, complied, subdued, lethal, tackles, tackleFails;

    public Standoff(Rpg g, City city) { this.g = g; this.city = city; }

    public boolean active() { return state != State.NONE; }
    /** An officer in the standoff (PoliceArms leaves their weapon and words to it). */
    public boolean member(Npc n) { return active() && officers.contains(n.id); }
    /** Whether this officer is now cleared to shoot (the deadline passed with the gun still up). */
    public boolean engaged(Npc n) { return state == State.LETHAL && officers.contains(n.id); }
    /** Whether this officer is trying to subdue without killing (tackle or baton): the baton in hand, not the gun. */
    public boolean subduing(Npc n) { return (state == State.TACKLE || state == State.BATON) && n.id == tackler; }

    boolean able(Npc n) { return n.alive && n.loaded && n.watch() && !n.asleep() && !city.recovery.isDowned(n) && !g.law.inCustody(n); }
    boolean gunUp() { return city.armsWatch.gun(); }
    boolean aimingAtPolice() {
        if (!gunUp()) return false;
        for (Npc n : g.npcs) if (able(n) && n.distTo(g.player) < SIGHT && city.armsWatch.aimedAt(n)) return true;
        return false;
    }
    boolean aiming() { return gunUp() && (g.controller.in.offDown || city.klasp.aimedAt != null); }

    public void update() {
        var p = g.player;
        if (!active()) {
            if (followUp!=0) followCompliance();
            if (!p.alive || g.law.inCustody(p) || city.arrests.busy() || city.policeArms.firedRecently(p)) return;
            boolean aimed=aimingAtPolice();
            if(!aimed) {
                if(g.time<nextContactCheck || !gunUp() || aiming() || Math.hypot(p.vx,p.vz)>.5
                        || !city.enforcement.activelyPursued() || g.notarget()) return;
                nextContactCheck=g.time+.5;
                // Only an assigned officer with eyes on the stationary suspect can initiate.
                boolean seen=false;
                for(long id:city.enforcement.assigned.keySet()) if(g.actor(id) instanceof Npc n && able(n)
                        && n.distTo(p)<SIGHT && g.ai.canSee(n,p)) { seen=true; break; }
                if(!seen) return;
            }
            begin();
            loweredWeapon=active() && !aimed;
            return;
        }
        // over: the suspect gone, in custody or dead; a shot fired (a shooting, not a standoff); nobody left to hold them
        officers.removeIf(id -> !(g.actor(id) instanceof Npc n) || !able(n));
        if (!p.alive || g.law.inCustody(p)) { end(g.law.inCustody(p) ? "in custody" : "suspect down"); return; }
        if (state != State.LETHAL && city.policeArms.firedRecently(p)) { goLethal("shots fired"); return; }
        if (officers.isEmpty()) { end("no officers left"); return; }
        boolean near = false; for (long id : officers) if (g.actor(id) instanceof Npc n && n.distTo(p) < LEAVE) near = true;
        if (!near) { end("suspect got away"); return; }
        if (state == State.LETHAL) { if (!gunUp()) end("gun down after shots"); return; }
        if (state == State.SUBDUED) { if (g.time >= arrestAt) { arrest(); } return; }
        // others who see it join the ring
        for (Npc n : g.npcs) if (able(n) && !officers.contains(n.id) && n.distTo(p) < SIGHT && g.ai.canSee(n, p)) { officers.add(n.id); post(n); }
        if(loweredWeapon) {
            if(!city.enforcement.activelyPursued() || g.notarget() || Math.hypot(p.vx,p.vz)>1.5) {
                end("contact ended"); return;
            }
            if(aiming()) {
                loweredWeapon=false;
                startedAt=g.time;
                deadline=officers.size()>=2 ? DEADLINE_MANY : DEADLINE_ONE;
            }
        }
        // lowered and kept down: it is over, the arrest goes ahead
        if (!aiming() && (!loweredWeapon || !gunUp())) { if (loweredSince < 0) loweredSince = g.time; } else loweredSince = -1;
        if (loweredSince >= 0 && g.time - loweredSince >= LOWERED_FOR) { comply(); return; }
        double held = g.time - startedAt;
        // the orders, cutting across anything idle
        if (g.time - lastOrder > 3.5) {
            Npc lead = lead();
            if (lead != null) {
                double left = deadline - held;
                String line = !loweredWeapon && left <= 3.5 ? "Last warning! Lower the weapon!" :
                        Orders.challenge(Command.force(g,lead),lead.id,(int)(held/3.5));
                say(lead, line);
            }
            lastOrder = g.time;
        }
        for (long id : officers) if (g.actor(id) instanceof Npc n && !subduing(n)) { city.policeArms.ready(n, p); if (n.duty == null || n.duty.kind != Duty.Kind.STANDOFF) post(n); }
        // more than one of them: the ring closes in on a gun that stays up, without killing first
        if ((officers.size() >= 2 || loweredWeapon && held>=DEADLINE_ONE)
                && state == State.HOLDING && held >= SUBDUE_AT) tackle();
        if (state == State.TACKLE) tackleStep();
        if (state == State.BATON && g.time - phaseAt > BATON_FOR) { state = State.HOLDING; repost(); }
        if (active() && state!=State.SUBDUED && !loweredWeapon && held >= deadline) goLethal("the gun stayed up");
    }

    void begin() {
        clearFollowUp();
        officers.clear();
        for (Npc n : g.npcs) if (able(n) && n.distTo(g.player) < SIGHT && g.ai.canSee(n, g.player)) officers.add(n.id);
        if (officers.isEmpty()) return;
        state = State.HOLDING; startedAt = g.time; loweredSince = -1; lastOrder = g.time - 10; tackler = 0; outcome = "";
        deadline = officers.size() >= 2 ? DEADLINE_MANY : DEADLINE_ONE;
        if (g.time - endedAt < REPEAT_WINDOW) deadline *= 0.5;   // raised again straight after complying: a shorter fuse
        started++;
        for (long id : officers) if (g.actor(id) instanceof Npc n) { n.fightTarget = 0; n.provokedUntil = 0; post(n); city.policeArms.ready(n, g.player); }
        g.state.commit("Standoff", g.player.id, officers.iterator().next(), DevCity.CITY, 0, officers.size() + " officer(s)");
    }
    /** An officer's place: where they stand if alone, else their slot in a ring round the suspect (in bearing order). */
    void post(Npc n) {
        float x = n.x, z = n.z;
        if (officers.size() >= 2) {
            List<Long> order = new ArrayList<>(officers);
            order.sort(java.util.Comparator.comparingDouble(id -> g.actor(id) instanceof Npc o ? Math.atan2(o.x - g.player.x, o.z - g.player.z) : 0));
            int i = order.indexOf(n.id), k = order.size();
            // the ring keeps the first officer's bearing and spaces the rest evenly from it, each the way they already stand
            double base = g.actor(order.get(0)) instanceof Npc first ? Math.atan2(first.x - g.player.x, first.z - g.player.z) : 0;
            double a = base + 2 * Math.PI * i / k;
            x = g.player.x + (float) Math.sin(a) * RING; z = g.player.z + (float) Math.cos(a) * RING;
        } else if (n.distTo(g.player) < 4) {
            // alone and too close: a step back to a covering distance
            float dx = n.x - g.player.x, dz = n.z - g.player.z, d = Math.max(0.1f, (float) Math.hypot(dx, dz));
            x = g.player.x + dx / d * RING; z = g.player.z + dz / d * RING;
        }
        n.duty = new Duty(Duty.Kind.STANDOFF, 0, x, z, Float.NaN, true, g.time + 600, "covering an armed suspect");
        n.nextThink = 0;
    }
    void repost() { for (long id : officers) if (g.actor(id) instanceof Npc n) { g.ai.calm(n); post(n); } tackler = 0; }

    /** The one best placed - behind the suspect's back - goes in to take them down and the gun off them. */
    void tackle() {
        float fx = (float) -Math.sin(g.player.yaw), fz = (float) -Math.cos(g.player.yaw);
        Npc best = null; float behind = 2;
        // the senior force present makes the takedown (patrol holds and covers while SWAT goes hands-on)
        int top = -1; for (long id : officers) if (g.actor(id) instanceof Npc n) top = Math.max(top, Command.rank(g, n));
        for (long id : officers) if (g.actor(id) instanceof Npc n && Command.rank(g, n) == top) {
            float dx = n.x - g.player.x, dz = n.z - g.player.z, d = Math.max(0.1f, (float) Math.hypot(dx, dz));
            float dot = (dx * fx + dz * fz) / d;   // 1 in front of them, -1 behind
            if (dot < behind) { behind = dot; best = n; }
        }
        if (best == null) return;
        tackler = best.id; state = State.TACKLE; phaseAt = g.time; tackles++;
        city.policeArms.ready(best, g.player);
        best.duty = new Duty(Duty.Kind.STANDOFF, 0, g.player.x, g.player.z, Float.NaN, true, g.time + 600, "going in to take the suspect down");
        best.nextThink = 0;
        Npc lead = lead();
        if (lead != null && lead != best) say(lead, "Take them down!");
    }
    void tackleStep() {
        if (!(g.actor(tackler) instanceof Npc n) || !able(n)) { state = State.HOLDING; repost(); return; }
        var p = g.player;
        if (n.duty != null) { n.duty.x = p.x; n.duty.z = p.z; if (n.distTo(p) > 1.6f) n.duty.arrivedAt = -1; }
        if (n.distTo(p) > 1.4f) { if (g.time - phaseAt > 8) fail(n); return; }
        // the take-down: from behind or the side it works; head on, against someone ready for it, it may not
        float fx = (float) -Math.sin(p.yaw), fz = (float) -Math.cos(p.yaw);
        float dx = n.x - p.x, dz = n.z - p.z, d = Math.max(0.1f, (float) Math.hypot(dx, dz));
        boolean blind = (dx * fx + dz * fz) / d < 0.35f;
        boolean covered = city.armsWatch.aimedAt(n);
        long h = (long) (g.time * 1000) ^ n.id * 0x9E3779B97F4A7C15L; h ^= h >>> 29;
        if(loweredWeapon && (Math.abs(p.y-n.y)>.8 || g.ai.stealth.exposure(n,p)<.1f)) {
            if(g.time-phaseAt>8) end("lost contact");
            return;
        }
        if (loweredWeapon || blind || !covered && Math.floorMod(h, 100) < 50) {
            city.loadout.knockedFromHand("an officer took you down");
            g.reactions.knockDown(p, -dx / d, -dz / d, 140, p.x, p.chestY(), p.z);
            say(n, "Down! Get down! Hands behind your back!");
            state = State.SUBDUED; arrestAt = g.time + 2.5; subdued++; outcome = "tackled and disarmed";
            g.state.commit("StandoffSubdued", n.id, p.id, DevCity.CITY, 0, "tackled and disarmed");
        } else fail(n);
    }
    /** The tackle failed: the baton, a while, before anything worse. */
    void fail(Npc n) {
        tackleFails++;
        if(loweredWeapon) { end("approach blocked"); nextContactCheck=g.time+3; return; }
        state = State.BATON; phaseAt = g.time;
        say(n, "Drop it!");
        city.policeArms.ready(n, g.player);
        n.duty = null; g.ai.provoked(n, g.player); n.nextThink = 0;
    }
    void comply() {
        complied++;
        Npc lead = lead();
        if (lead != null) say(lead, city.armsWatch.gun() ? "Good. Now holster it. Slowly." : "Good. Stay right there.");
        end("complied");
        if (lead==null) return;
        // The report belongs to the department where it happened, even for a visiting officer.
        for (int i=lead.memories.size()-1;i>=0;i--) {
            var m=lead.memories.get(i);
            if (!m.kind.equals("BRANDISHING") || m.subject!=city.me || !m.witnessed() || !m.reported
                    || m.settled || m.witness!=lead.id || !city.enforcement.incidents.containsKey(m.eventId)) continue;
            followUp=lead.id;
            followIncident=m.eventId;
            followJurisdiction=m.jurisdiction;
            followUntil=g.time+15;
            retryAt=0;
            // Keep the speaker facing the conversation while the player puts the item away.
            if (lead.duty==null) {
                lead.duty=new Duty(Duty.Kind.FOLLOW_UP,followIncident,lead.x,lead.z,lead.yaw,false,followUntil,"waiting for compliance");
                lead.nextThink=0;
            }
            if (g.scripted) System.out.printf("    [contact] %s home=%s case=%s amount=%d visible=%b duty=%s%n",
                    lead.name,lead.homeJurisdiction,followJurisdiction,g.law.bounty(city.me,followJurisdiction),
                    g.ai.canSee(lead,g.player),lead.duty.kind);
            break;
        }
    }

    /** Keep the original speaker responsible until normal face-to-face dialogue takes over. */
    private void followCompliance() {
        if (!(g.actor(followUp) instanceof Npc n)) { followUp=0; return; }
        var p=g.player;
        var incident=city.enforcement.incidents.get(followIncident);
        var link=incident==null ? null : incident.links.get(p.id);
        if (link==null || link.cleared || !city.enforcement.live(followIncident,p.id)
                || !able(n) || !p.alive || g.time>=followUntil || g.law.inCustody(p) || aiming()
                || city.policeArms.firedRecently(p) || g.law.bounty(p.id,followJurisdiction)<=0
                || g.law.resisting(p.id,followJurisdiction) || g.ui.open()!=null
                || (accepted==null ? n.duty!=null && n.duty.kind!=Duty.Kind.FOLLOW_UP : n.duty!=accepted)) {
            if (g.scripted) System.out.printf("    [contact] released with %.2f s remaining, visible=%b, duty=%s, goal=%s, bounty=%d%n",
                    followUntil-g.time,g.ai.canSee(n,p),n.duty==null?"none":n.duty.kind,n.goal,g.law.bounty(p.id,followJurisdiction));
            clearFollowUp();
            return;
        }
        // A receiving officer travels to the reported spot. Only personal recognition can update it.
        if (!g.ai.canSee(n,p)) {
            if (accepted==null) clearFollowUp();
            return;
        }
        if (city.policeArms.lethal(p)) return;
        if (accepted!=null && (link.stage.ordinal()<Enforcement.Stage.CONFIRMED.ordinal()
                || !incident.informed.contains(n.id))) return;
        if (g.law.withinSpeech(n,p)) {
            if (n.homeJurisdiction.equals(followJurisdiction)) {
                clearFollowUp();
                g.law.halt(n,p);
            } else if (g.time>=retryAt) {
                if (retryAt==0) say(n,"Stay here, please. I'm calling the local department.");
                retryAt=g.time+2;
                Npc local=city.enforcement.respondLocal(followIncident,p.x,p.z,followJurisdiction);
                if (local!=null) {
                    clearFollowUp();
                    followUp=local.id;
                    accepted=local.duty;
                    followUntil=accepted.until;
                    recordHandoff(n, local);
                }
            }
            return;
        }
        if (accepted!=null) return;
        if (n.duty==null || Float.isFinite(n.duty.faceYaw)) {
            n.duty=new Duty(Duty.Kind.FOLLOW_UP,followIncident,p.x,p.z,Float.NaN,false,followUntil,"approaching after compliance");
            n.nextThink=0;
        }
        n.duty.x=p.x; n.duty.y=p.y; n.duty.z=p.z;
    }

    /** A local patrol can reach the stop before the visiting officer's radio request. */
    public void localStop(Npc local) {
        if (accepted != null || followUp == 0 || g.time >= followUntil || !local.homeJurisdiction.equals(followJurisdiction)
                || !(g.actor(followUp) instanceof Npc visitor) || visitor.homeJurisdiction.equals(followJurisdiction)
                || !city.enforcement.live(followIncident, city.me) || !g.law.withinSpeech(local, g.player)) return;
        recordHandoff(visitor, local);
        clearFollowUp();
    }
    private void recordHandoff(Npc visitor, Npc local) {
        handoffs++;
        g.state.commit("LocalHandoff", visitor.id, local.id, followJurisdiction, followIncident, "local patrol accepted");
    }

    private void clearFollowUp() {
        if (followUp!=0 && g.actor(followUp) instanceof Npc n && n.duty!=null && (n.duty==accepted || n.duty.kind==Duty.Kind.FOLLOW_UP)) {
            n.duty=null;
            n.nextThink=0;
        }
        accepted=null;
        followUp=0;
    }
    void arrest() {
        Npc by = g.actor(tackler) instanceof Npc n ? n : lead();
        end("subdued");
        city.arrests.player(by, false);
    }
    void goLethal(String why) {
        state = State.LETHAL; lethal++; outcome = why;
        for (long id : officers) if (g.actor(id) instanceof Npc n) { n.duty = null; city.policeArms.ready(n, g.player); g.ai.provoked(n, g.player); n.fightTarget = g.player.id; n.goal = rpg.ai.Brain.Goal.FIGHT; n.nextThink = 0; }
        g.state.commit("StandoffLethal", g.player.id, 0, DevCity.CITY, 0, why);
    }
    void end(String why) {
        if (outcome.isEmpty()) outcome = why;
        for (long id : officers) if (g.actor(id) instanceof Npc n && n.duty != null && n.duty.kind == Duty.Kind.STANDOFF) { n.duty = null; n.nextThink = 0; }
        if (state == State.BATON && g.actor(tackler) instanceof Npc t) g.ai.calm(t);
        loweredWeapon=false;
        state = State.NONE; tackler = 0; endedAt = g.time; loweredSince = -1;
        g.state.commit("StandoffEnded", g.player.id, 0, DevCity.CITY, 0, why);
    }
    /** Called off outright (a scenario reset): duties released, no arrest, no shots. */
    public void reset(String why) { clearFollowUp(); if (active()) end(why); endedAt = -1e9; }
    /** Who gives the commands: the senior force present (patrol defers to SWAT, SWAT to the military), then the nearest. */
    Npc lead() { return Command.lead(g, officers, g.player.x, g.player.z); }
    void say(Npc n, String line) { n.speechUntil = Math.min(n.speechUntil, g.time - 1); g.ai.say(n, line); }
}
