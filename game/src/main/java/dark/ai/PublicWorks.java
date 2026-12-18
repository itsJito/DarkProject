package dark.ai;

import dark.econ.Money;
import dark.econ.Tax;
import dark.world.DevCity;
import java.util.HashMap;
import java.util.Map;
import rpg.Rpg;
import rpg.ai.AiSystem;
import rpg.ai.Brain;
import rpg.ai.Npc;
import rpg.interact.Result;
import rpg.interact.Work;
import rpg.objects.Furniture;

/** The depot stocks tool and replacement-part kits. In-flight reservations
 * expire on interruption. A kit is spent only when a repair commits. */
public final class PublicWorks {
    private int stock=24;
    private final Map<Long,Integer> carried=new HashMap<>();
    private final Map<Long,Long> jobs=new HashMap<>();
    private final Map<Long,Double> expires=new HashMap<>(), retry=new HashMap<>();

    public Map<String,Object> save() {
        Map<String,Object> m=new HashMap<>();
        m.put("stock",stock);
        carried.forEach((id,count)->m.put(id.toString(),count));
        return m;
    }
    public void load(Map<String,Object> m) {
        carried.clear(); jobs.clear(); expires.clear(); retry.clear();
        stock=((Number)m.getOrDefault("stock",24)).intValue();
        m.forEach((id,count)->{ if(!id.equals("stock")) carried.put(Long.parseLong(id),((Number)count).intValue()); });
    }

    public Result report(Rpg g,rpg.actor.Actor by,Furniture f,long request) {
        if(!f.exists() || f.kind.failure==null || !g.wreckage.damaged(f)) return Result.no("No damage to report.");
        var state=g.wreckage.states.get(f.id);
        if(state.reported) return Result.no("Already reported.");
        state.reported=true;
        g.state.commit(request,"DamageReported",by.id,f.id,f.jurisdiction(),0,f.label());
        if(by==g.player) g.city.say("Public Works logged the damage to the "+f.label()+".");
        else if(by instanceof Npc n) {
            n.phoneUp=1;
            g.ai.say(n,state.powerCut() ? "That "+f.label()+" is out. I'll call it in." :
                    "Public Works? There's a damaged "+f.label()+" here.");
        }
        return Result.ok();
    }

    /** A passer-by reports only visible damage within interaction range. */
    void notice(Rpg g,Npc n) {
        if(g.wreckage.states.isEmpty() || n.duty!=null || n.working!=null || n.speech!=null ||
                n.seated || n.phoneUp>0 || n.leisure!=Npc.Leisure.NONE || n.fightTarget!=0 || n.cs.busy()) return;
        for(var entry:g.wreckage.states.entrySet()) {
            if(entry.getValue().reported || !(g.objects.get(entry.getKey()) instanceof Furniture f)
                    || !f.exists() || f.kind.failure==null || f.dist(n)>g.cfg.interactRange || !g.wreckage.damaged(f)
                    || (f.x-n.x)*Math.sin(n.yaw)+(f.z-n.z)*Math.cos(n.yaw)>0) continue;
            if(f.perform(g,n,"report_damage",g.state.newRequestId()).committed()) return;
        }
    }

    private boolean clear(Rpg g,Furniture f) {
        for(var a:g.actors()) {
            if(!a.alive || a.y>=f.floor+f.h || a.y+a.height<=f.floor) continue;
            if(a.x+a.radius>f.x0 && a.x-a.radius<f.x1+1 && a.z+a.radius>f.z0 && a.z-a.radius<f.z1+1) return false;
        }
        return true;
    }

    boolean act(Rpg g,Npc n,CityLife life) {
        Routine r=n.routine;
        r.activity=Routine.Activity.WORK;
        if(n.seatFurniture!=0) g.ai.brain().seating.stand(n);
        if(n.working!=null) { g.ai.desire(n,AiSystem.A_HOLD); return true; }
        if(carried.getOrDefault(n.id,0)==0) {
            r.doing="collecting repair supplies";
            if(life.travel(n,r.postX,r.postY,r.postZ,.85f)) {
                if(stock==0 && g.city.ledger.transfer(Tax.CIVIC,"biz:supplier",120,
                        "public works replacement parts",g.city.ledger.newEvent())) stock=24;
                int take=Math.min(3,stock);
                stock-=take; carried.put(n.id,take);
                g.ai.desire(n,AiSystem.A_HOLD);
            }
            return true;
        }
        jobs.entrySet().removeIf(e->{
            if(expires.getOrDefault(e.getKey(),0d)>g.time) return false;
            retry.put(e.getValue(),g.time+30);
            return true;
        });
        long current=jobs.getOrDefault(n.id,0L);
        Furniture target=null;
        double best=Double.MAX_VALUE;
        for(var entry:g.wreckage.states.entrySet()) {
            if(!(g.objects.get(entry.getKey()) instanceof Furniture f) || !g.wreckage.damaged(f)
                    || f.removed || entry.getValue().pressure()>0 || retry.getOrDefault(f.id,0d)>g.time
                    || f.id!=current && jobs.containsValue(f.id)) continue;
            double distance=Math.hypot(n.x-f.x,n.z-f.z);
            if(entry.getValue().reported) distance*=.35;
            if(f.id==current) { target=f; break; }
            if(distance<best) { best=distance; target=f; }
        }
        if(target==null) { jobs.remove(n.id); return false; }
        Furniture f=target;
        if(current!=f.id) { jobs.put(n.id,f.id); expires.put(n.id,g.time+240); }
        float[] front=f.front();
        float x=f.x+front[0]*(f.width()*.5f+.62f),z=f.z+front[1]*(f.depth()*.5f+.62f);
        r.doing="heading to repair "+f.name;
        if(!life.travel(n,x,f.floor,z,.48f)) return true;
        g.ai.desire(n,AiSystem.A_HOLD);
        if(!clear(g,f)) return true;
        n.wantYaw=(float)Math.atan2(n.x-f.x,n.z-f.z);
        n.reachX=x-front[0]*.64f; n.reachZ=z-front[1]*.64f; n.reachY=f.floor+.78f;
        r.doing="repairing "+f.name;
        boolean replace=g.wreckage.states.get(f.id).wrecked;
        g.interact.begin(new Work(n,n,"repair",r.doing,replace?7:4,false,g.time,()->{
            jobs.remove(n.id);
            if(!n.loaded || n.goal!=Brain.Goal.CITY || !r.onShift(g.state.hourOfDay())
                    || g.city.roles.striking(n.id) || Math.hypot(n.x-x,n.z-z)>.95
                    || !clear(g,f) || !g.wreckage.damaged(f) || g.wreckage.states.get(f.id).pressure()>0
                    || g.wreckage.states.get(f.id).wrecked!=replace || !g.wreckage.restore(f))
                return Result.no("Repair interrupted");
            carried.computeIfPresent(n.id,(id,count)->count-1);
            int fee=replace?32:16;
            g.city.money.wage(Tax.CIVIC,n.id,fee,g.city.roles.unionGross(n.id,fee),Money.Route.CHECKING,
                    "public works: "+f.name,g.city.ledger.newEvent());
            g.state.commit("CityRepair",n.id,f.id,DevCity.CITY,0,f.name);
            return Result.ok();
        }));
        return true;
    }
}
