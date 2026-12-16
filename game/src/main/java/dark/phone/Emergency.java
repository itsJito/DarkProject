package dark.phone;

import dark.City;
import dark.ai.Residents;
import dark.world.DevCity;
import java.util.*;
import rpg.Rpg;
import rpg.ai.Duty;
import rpg.ai.Npc;

/** A request for assistance carries a location. It makes no allegation about anyone. */
public final class Emergency {
    public enum Service {
        POLICE("Police"), EMS("EMS");
        public final String label;
        Service(String label) { this.label=label; }
    }
    private static final List<String> POLICE_LINES=List.of(
            "Must have been a prank call.",
            "Nothing here. Well... I tried.",
            "False alarm, I guess. Back on patrol.",
            "Whoever called is long gone.",
            "All quiet here. I'm clearing the call.");
    private static final List<String> EMS_LINES=List.of(
            "Well... I tried. Nobody here needs me.",
            "Must have been a prank call.",
            "No patient here. Heading back.",
            "Hope they got the help they needed.",
            "No sign of anyone hurt. I'll clear the call.");
    private final Map<Service,Integer> nextLine=new EnumMap<>(Service.class);

    private String closingLine(Service service) {
        var lines=service==Service.POLICE ? POLICE_LINES : EMS_LINES;
        int i=Math.floorMod(nextLine.getOrDefault(service,0),lines.size());
        nextLine.put(service,(i+1)%lines.size());
        return lines.get(i);
    }
    public record Request(long id, Service service, long unit, float x, float y, float z, double until) {}
    private final Map<Service,Request> calls=new EnumMap<>(Service.class);
    private final City city;
    private final Rpg g;
    Emergency(City city) { this.city=city; g=city.g; }
    public Request active(Service service) { return calls.get(service); }

    String dispatch(Service service,float x,float y,float z) {
        int bodies=service==Service.EMS ? city.remains.reportNear(x,z,25) : 0;
        // the casualties round the caller are called in: crews go to them as a scene (and the nearest medic checks the call)
        if (service==Service.EMS) city.ems.callAt(x,z,25,"an emergency call");
        if (bodies>0 && !calls.containsKey(service)) {
            g.state.commit("EmergencyCall",city.me,0,DevCity.CITY,0,"EMS requested for "+bodies+" body(ies) at "+x+", "+z);
            return "EMS will collect the body.";
        }
        if (calls.containsKey(service)) return "A unit is already responding to your previous call.";
        List<String> keys=service==Service.EMS ? List.of() : city.enforcement.rosters.getOrDefault("patrol",List.of());
        Npc best=service==Service.EMS ? city.ems.responder(x,z) : null;
        double nearest=Double.MAX_VALUE;
        for (String key:keys) {
            Long id=Residents.IDS.get(key);
            if (id==null || !(g.actor(id) instanceof Npc n) || !n.alive || n.duty!=null || n.hunt!=null
                    || n.fightTarget!=0 || n.ragdoll!=0 || g.law.inCustody(n) || city.recovery.medicBusy(n)
                    || city.enforcement.busy(id) || city.enforcement.assigned.containsKey(id)) continue;
            double d=Math.hypot(n.x-x,n.z-z);
            if (d<nearest) { nearest=d; best=n; }
        }
        if (best==null) return "No unit is free right now. Please call again.";
        Request r=new Request(g.state.newEntityId(),service,best.id,x,y,z,g.time+240);
        assign(r,best);
        g.state.commit("EmergencyCall",city.me,best.id,DevCity.CITY,r.id,service.label+" requested at "+x+", "+z);
        return service.label+" dispatched to your call location.";
    }
    private void assign(Request r,Npc n) {
        calls.put(r.service,r);
        if (!n.loaded) g.ai.reload(n);
        n.duty=new Duty(Duty.Kind.CHECK_CALL,r.id,r.x,r.z,n.yaw,true,r.until,r.service==Service.EMS ? "checking an EMS call" : "checking a Police call");
        n.duty.y=r.y;
        n.nextThink=0;
    }

    public void update() {
        if (calls.isEmpty()) return;
        for (var it=calls.values().iterator();it.hasNext();) {
            var r=it.next();
            Npc n=(Npc)g.actor(r.unit);
            boolean owns=n!=null && n.duty!=null && n.duty.kind==Duty.Kind.CHECK_CALL && n.duty.incident==r.id;
            String outcome=null;
            String remark=null;
            if (!owns || !n.alive || g.time>=r.until || g.law.inCustody(n) || n.fightTarget!=0 || n.hunt!=null) outcome="Response interrupted";
            else if (city.recovery.medicBusy(n)) outcome="Medic attending a patient";
            else if (n.duty.arrived() && Math.abs(n.y-r.y)<2 && Math.hypot(n.x-r.x,n.z-r.z)<3) {
                if (r.service==Service.POLICE) {
                    for (Npc witness:g.npcs) {
                        if (!witness.loaded || !witness.alive || witness.distTo(n)>2.8f) continue;
                        for (var m:witness.memories) if (m.pendingReport()) {
                            g.law.report(witness,m,n);
                            if (m.reported) { outcome="Witness statement received"; break; }
                        }
                        if (outcome!=null) break;
                    }
                } else if (city.recovery.assistNearby(n)) outcome="Patient treated";
                else if (city.recovery.downed.keySet().stream().anyMatch(id->g.actor(id) instanceof Npc p
                        && !p.alive && Math.hypot(p.x-r.x,p.z-r.z)<10 && Math.abs(p.y-n.y)<2
                        && g.vox.sight(n.x,n.eyeY(),n.z,p.x,p.y+0.45f,p.z))) {
                    // Release the location check so Recovery can own the remaining walk to the patient.
                    outcome="Patient located";
                }
                if (outcome==null && g.time-n.duty.arrivedAt>=9) {
                    outcome="Area checked";
                    boolean patient=city.recovery.downed.keySet().stream().anyMatch(id -> g.actor(id) instanceof Npc p
                            && Math.hypot(p.x-r.x,p.z-r.z)<10)
                            || city.remains.bodies.keySet().stream().anyMatch(id -> g.actor(id) instanceof Npc p && Math.hypot(p.x-r.x,p.z-r.z)<10);
                    boolean incident=city.enforcement.perimeters.stream().anyMatch(pm -> pm.active()
                            && Math.hypot(pm.x-r.x,pm.z-r.z)<=pm.r);
                    if (!patient && !incident) {
                        remark=closingLine(r.service);
                        g.ai.reply(n,remark);
                    }
                }
            }
            if (outcome==null) continue;
            if (owns && n.duty!=null && n.duty.incident==r.id) { n.duty=null; n.nextThink=0; }
            it.remove();
            g.state.commit("EmergencyResponse",r.unit,city.me,DevCity.CITY,r.id,remark==null ? outcome : outcome+" - "+remark);
            city.notices.post(r.service.label+" - "+outcome);
        }
    }
    List<Object> save() {
        List<Object> rows=new ArrayList<>();
        for (var entry:nextLine.entrySet()) rows.add(List.of(entry.getKey().name(),entry.getValue()));
        for (var r:calls.values()) rows.add(List.of(r.id,r.service.name(),r.unit,r.x,r.y,r.z,r.until-g.time));
        return rows;
    }
    void load(List<?> rows) {
        calls.clear(); nextLine.clear();
        for (Object row:rows) {
            List<?> a=(List<?>)row;
            if (a.size()==2) {
                nextLine.put(Service.valueOf((String)a.get(0)),((Number)a.get(1)).intValue());
                continue;
            }
            long unit=((Number)a.get(2)).longValue();
            if (g.actor(unit) instanceof Npc n && n.alive && (n.duty==null || n.duty.kind==Duty.Kind.CHECK_CALL))
                assign(new Request(((Number)a.get(0)).longValue(),Service.valueOf((String)a.get(1)),unit,
                        ((Number)a.get(3)).floatValue(),((Number)a.get(4)).floatValue(),((Number)a.get(5)).floatValue(),
                        g.time+((Number)a.get(6)).doubleValue()),n);
        }
    }
}
