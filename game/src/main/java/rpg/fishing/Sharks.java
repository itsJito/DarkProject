package rpg.fishing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.world.Fluids;
import rpg.item.ItemDef.DamageType;

/** A school circles a swimmer. Only one set of jaws can own the struggle. */
public final class Sharks {
    public static final float DANGER = 32, REFUGE = 6;
    private static final String BITE = "shark-bite";
    private final Rpg g;
    private final Fishery fishery;
    final Fishery.Water sea = new Fishery.Water("Open sea",FishKind.W.SEA,0,0,0,0).hold(FishKind.SHARK,24);
    private static final class Hunt {
        final Actor target;
        final List<Fish> group = new ArrayList<>();
        Fish jaws;
        double nextAttack, latched, nextDamage;
        int turn;
        Hunt(Actor a) { target = a; }
    }
    private final Map<Long,Hunt> hunts = new HashMap<>();
    public int bites, escapes;

    Sharks(Rpg g,Fishery fishery) { this.g=g; this.fishery=fishery; }
    public boolean holding(Actor a) { Hunt h=hunts.get(a.id); return h!=null && h.jaws!=null; }
    public int count(Actor a) { Hunt h=hunts.get(a.id); return h==null?0:h.group.size(); }
    private boolean wet(Actor a) {
        return a.alive && !a.dummy && a.riding==0 && a.restraint==0 && !g.law.inCustody(a)
                && a.y < Fluids.SEA_LEVEL && g.fluids.offshore(a.x,a.z)>REFUGE;
    }
    void update(List<Actor> swimmers,float dt) {
        for (Actor a:swimmers) {
            if (a instanceof rpg.animal.Animal || !wet(a) || hunts.containsKey(a.id)) continue;
            float distance=g.fluids.offshore(a.x,a.z);
            if (distance<DANGER || hunts.size()>=6) continue;
            Hunt h=new Hunt(a);
            int available=sea.stock[FishKind.SHARK.ordinal()];
            for (Hunt other:hunts.values()) available-=other.group.size();
            for (int i=0;i<Math.min(3,available);i++) {
                double angle=a.yaw+i*Math.PI*2/3;
                float x=a.x-(float)Math.sin(angle)*16, z=a.z-(float)Math.cos(angle)*16;
                Fish f=fishery.oceanShark(x,z,1.08f-.07f*i);
                f.struckBy=-a.id; f.state=Fish.State.HUNT; f.why="circling a swimmer";
                f.yaw=(float)Math.atan2(x-a.x,z-a.z);
                h.group.add(f);
            }
            if (h.group.isEmpty()) continue;
            hunts.put(a.id,h);
            h.nextAttack=g.time+2;
            if (a==g.player) g.city.notices.post("Sharks nearby. Swim back to shore.");
        }
        var it=hunts.values().iterator();
        while (it.hasNext()) {
            Hunt h=it.next();
            Actor a=h.target;
            h.group.removeIf(f->!f.alive);
            if (!wet(a) || g.actor(a.id)!=a || h.group.isEmpty()) {
                release(h,false);
                for (Fish f:h.group) f.alive=false;
                it.remove();
                continue;
            }
            if (h.jaws!=null && !h.jaws.alive) release(h,true);
            if (h.jaws!=null) struggle(h,dt);
            if (!a.alive) { release(h,false); continue; }
            int lead=h.turn%h.group.size();
            for (int i=0;i<h.group.size();i++) swim(h,h.group.get(i),i,i==lead,dt);
        }
    }

    private void swim(Hunt h,Fish f,int slot,boolean lead,float dt) {
        Actor a=h.target;
        boolean held=h.jaws==f;
        boolean charge=lead && h.jaws==null && g.time>=h.nextAttack;
        float dx=a.x-f.x,dz=a.z-f.z;
        float d=(float)Math.max(.001,Math.hypot(dx,dz));
        float depth=Math.min(Fluids.SEA_LEVEL-.14f,a.y+.72f);
        if (held) {
            float twist=(float)Math.sin((g.time-h.latched)*10);
            f.yaw+=dt*twist*2.1f;
            float jaw=f.length()*.44f;
            f.x=a.x+(float)Math.sin(f.yaw)*jaw;
            f.z=a.z+(float)Math.cos(f.yaw)*jaw;
            f.y=depth+twist*.08f;
            f.pitch=.11f*twist;
            f.phase+=dt*12;
            f.jaw=.12f+.1f*Math.abs(twist);
            return;
        }
        double angle=slot*Math.PI*2/3+g.time*.68;
        if (!charge) {
            float r=4.5f+slot*.6f;
            dx+=(float)Math.cos(angle)*r;
            dz+=(float)Math.sin(angle)*r;
            depth=Fluids.SEA_LEVEL-.26f+(float)Math.sin(angle)*.16f;
        }
        float heading=(float)Math.atan2(-dx,-dz);
        float delta=Actor.wrap(heading-f.yaw);
        f.yaw+=Math.max(-dt*3,Math.min(dt*3,delta));
        float speed=(charge ? 7.3f : Math.min(5.6f,(float)Math.hypot(dx,dz)*1.8f));
        f.vx=-(float)Math.sin(f.yaw)*speed; f.vz=-(float)Math.cos(f.yaw)*speed;
        float x=f.x+dt*f.vx,z=f.z+dt*f.vz;
        if (g.fluids.offshore(x,z)>1.6f) { f.x=x; f.z=z; }
        f.pitch=Math.max(-.22f,Math.min(.22f,depth-f.y));
        f.y+=(depth-f.y)*Math.min(1,dt*5);
        f.phase+=dt*(3+speed);
        f.jaw=charge ? Math.max(0,Math.min(.65f,(4-d)*.35f)) : 0;
        if (!charge || d>f.length()*.5f+.17f || Math.abs(delta)>.65f || Math.abs(depth-f.y)>.5f) return;
        if (a==g.player && g.city.klasp.qte.current!=null) return;
        h.jaws=f; h.latched=g.time; h.nextDamage=g.time+1; bites++;
        a.sharkHold=.01f;
        if (a==g.player) g.city.klasp.qte.mash(BITE,"Break free",3.6,.083f,.07f,1);
        g.state.commit("SharkBite",f.id,a.id,rpg.world.Places.jurisdiction(a.x,a.z),0,"Shark grabbed swimmer");
        if (g.sfx!=null && g.sfx.has("animal.shark")) g.sfx.play("animal.shark",a.x,f.y,a.z,.8f);
        hurt(h,.13f);
        if (!a.alive) release(h,false);
    }

    private void hurt(Hunt h,float share) {
        Actor a=h.target;
        float before=a.hp;
        g.combat.environmentalDamage(a,Math.max(1,Math.round(a.maxHp()*share)),"a shark's bite");
        if (a.hp>=before) return;
        float y=Math.min(Fluids.SEA_LEVEL-.1f,a.y+.6f);
        g.gore.onHit(null,a,Math.max(1,Math.round(before-a.hp)),before-a.hp,DamageType.PIERCE,
                a.x,y,a.z,-(float)Math.sin(h.jaws.yaw),-(float)Math.cos(h.jaws.yaw),!a.alive);
        if (g.fx!=null && y>Fluids.SEA_LEVEL-.8f) g.fx.splash(a.x,Fluids.SEA_LEVEL,a.z,share*9,.37f);
        if (g.chemistry!=null) g.chemistry.disturb(a.x,Fluids.SEA_LEVEL,a.z,1.3f,4,true);
    }
    private void struggle(Hunt h,float dt) {
        Actor a=h.target;
        a.sharkHold=Math.min(1,a.sharkHold+dt*5);
        float pull=dt*(.55f+.32f*(float)Math.sin(g.time*10));
        g.swimming.shove(a,-(float)Math.sin(h.jaws.yaw)*pull,-(float)Math.cos(h.jaws.yaw)*pull);
        if (g.time>=h.nextDamage) { h.nextDamage=g.time+1; hurt(h,.045f); }
        if (!a.alive) return;
        if (a==g.player) {
            var result=g.city.klasp.qte.take(BITE);
            if (result!=null) release(h,result.succeeded);
            else if (g.time-h.latched>4) release(h,false);
        } else if (g.time-h.latched>=2.8) {
            boolean escaped=a.stamina>15 && a.hp>a.maxHp()*.3f;
            if (escaped) a.stamina-=15;
            release(h,escaped);
        }
    }
    private void release(Hunt h,boolean escaped) {
        Actor a=h.target;
        a.sharkHold=0;
        if (a==g.player) g.city.klasp.qte.cancel(BITE);
        if (h.jaws==null) return;
        if (escaped) escapes++;
        else if (h.jaws.alive && g.actor(a.id)==a && wet(a)) hurt(h,.14f);
        h.jaws.jaw=0;
        h.jaws=null; h.turn++;
        h.nextAttack=g.time+(escaped ? 5 : 1.8);
        g.state.commit("SharkReleased",0,a.id,rpg.world.Places.jurisdiction(a.x,a.z),0,escaped?"Broke free":"Released");
    }
    void reset() {
        for (Hunt h:hunts.values()) h.target.sharkHold=0;
        hunts.clear();
        if (g.city!=null) g.city.klasp.qte.cancel(BITE);
    }
}
