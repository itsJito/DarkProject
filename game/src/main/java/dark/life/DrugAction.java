package dark.life;

import dark.econ.Drug;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.interact.Result;
import rpg.item.Inventory;
import rpg.item.ItemStack;

/** Reserve the exact stack until contact. No mutation during the reach or after interruption. */
public final class DrugAction {
    public final Drug drug;
    public final boolean use;
    public final ItemStack before, after, single;
    private final Inventory grid;
    private final int slot;
    private final ItemStack source;
    public final float duration;
    public float age;
    private boolean committed, noticed;
    private float nextScan;

    private DrugAction(Inventory grid,int slot,boolean use) {
        this.grid=grid; this.slot=slot; this.use=use;
        source=grid.get(slot); drug=Drug.of(source.def);
        before=source.copy(source.amount);
        after=source.copy(source.amount); Drug.toggle(after);
        single=source.copy(1);
        if(!Drug.loose(single)) Drug.toggle(single);
        duration=use?switch(drug) {
            case WEED -> 3.6f;
            case PILLS -> 1.85f;
            case ACID -> 2.45f;
            case ECSTASY -> 2.1f;
            case COCAINE -> 2.65f;
            case HEROIN -> 3.15f;
            case METH -> 2.8f;
        }:1.65f+.22f*drug.tier(source.amount)+(Drug.loose(source)?.4f:0);
    }
    public static void idle(rpg.Rpg g,rpg.ai.Npc n) {
        if(n.intoxication!=null || n.drugAction!=null || n.watch() || n.routine==null ||
                !n.loaded || n.routine.onShift(g.state.hourOfDay()) || !n.sheathed || n.leisure!=rpg.ai.Npc.Leisure.NONE || n.goal!=rpg.ai.Brain.Goal.CITY ||
                Math.hypot(n.vx,n.vz)>.12 || blocked(g,n)) return;
        for(int i=0;i<n.inv.size();i++) {
            var item=n.inv.get(i);
            if(item!=null && Drug.of(item.def)!=null && Drug.loose(item) && !item.stolen &&
                    (item.owner==0 || item.owner==n.id)) {
                n.drugAction=new DrugAction(n.inv,i,true);
                return;
            }
        }
    }
    public float phase() { return Math.min(1,age/duration); }
    private static boolean blocked(Rpg g,Actor a) {
        return !a.alive || a.reacting || a.restraint!=0 || a.swimMode!=0 || a.carryBody!=0 ||
            a.cs.busy() || a.working!=null || a.smoking!=null || g.law.inCustody(a) || a==g.player && g.city.loadout.drawn()!=null ||
            a instanceof rpg.ai.Npc n && (!n.loaded || n.duty!=null || n.fightTarget!=0 || !n.sheathed);
    }
    public static Result start(Rpg g,Actor a,Inventory grid,int slot,boolean use) {
        if(g.city==null || a!=g.player || !a.grids().contains(grid) || grid.get(slot)==null ||
                Drug.of(grid.get(slot).def)==null || a.drugAction!=null || blocked(g,a))
            return Result.no("Hands full");
        a.sheathed=true;
        a.drugAction=new DrugAction(grid,slot,use);
        if(g.ui!=null) g.ui.closeAll();
        return Result.started();
    }
    public void tick(Rpg g,Actor a,float dt) {
        if(blocked(g,a) || !a.sheathed || !committed && (grid.get(slot)!=source ||
                !a.grids().contains(grid) || source.amount!=before.amount || !source.sameKind(before))) {
            a.drugAction=null;
            return;
        }
        age+=dt;
        float t=phase();
        if(!noticed && t>.22f && t<.86f && age>=nextScan) {
            nextScan=age+.18f;
            noticed=observe(g,a,drug,use?1:before.amount);
        }
        if(!committed && t>=.72f) {
            committed=true;
            if(use) {
                grid.take(slot,1);
                g.state.burn(source.def,1);
                if(drug!=Drug.WEED) g.city.habits.use(a,drug,Drug.quality(single));
                if(a==g.player && a.count(source.def)==0) g.city.market.basisCarried.remove(source.def.id);
            } else Drug.toggle(source);
            g.state.commit(use?"DrugUsed":Drug.loose(source)?"Unpacked":"Packaged",a.id,0,null,0,
                source.def.name+" "+drug.describe(use?single:source));
            if(use && drug==Drug.WEED) {
                Smoking.roll(a,source.def,noticed,Drug.quality(single));
                a.drugAction=null;
                return;
            }
        }
        if(t>=1) a.drugAction=null;
    }
    static boolean observe(Rpg g,Actor a,Drug drug,int units) {
        for(var w:g.ai.witnesses(a)) if(w.distTo(a)<=8 && w.friendUntil<=g.time && g.ai.stealth.exposure(w,a)>0) {
            g.law.crime(a,"POSSESSION",0,drug.fine*drug.multiplier(units),null,g.state.newRequestId());
            return true;
        }
        return false;
    }
}
