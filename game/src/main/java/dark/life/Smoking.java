package dark.life;

import dark.item.CityItems;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.item.Inventory;
import rpg.item.ItemDef;
import rpg.interact.Result;

/** The pack owns its remaining cigarettes. Only the one in hand is transient. */
public final class Smoking {
    public static final float DRAW=1.05f, LIGHT=2.2f, BURN=6, TOSS=.95f;
    public final ItemDef pack;
    public final int left;
    public float age, inhaled, throwTime, lift;
    public boolean discarding, pulling;
    private int paid;
    public boolean rolled;
    private boolean noticed;
    private float nextScan;
    private int quality=50;
    static void roll(Actor a,ItemDef pack,boolean noticed,int quality) {
        Smoking s=new Smoking(pack,0);
        s.rolled=true; s.quality=quality; s.noticed=noticed; s.age=1.15f;
        a.smoking=s;
    }
    private float nextWisp,exhale;
    private Smoking(ItemDef pack,int left) { this.pack=pack; this.left=left; }

    public static Result start(Rpg g,Actor a,Inventory grid,int slot) {
        var s=grid.get(slot);
        if(s==null || !CityItems.PACKS.contains(s.def) || s.charges<=0) return Result.no("Pack empty");
        if(g.city==null || !a.alive || a.smoking!=null || a.drugAction!=null || a.restraint!=0 || a.reacting || a.swimMode!=0
                || a.carryBody!=0 || a.cs.busy() || g.law.inCustody(a) || a.working!=null
                || a==g.player && g.city.loadout.drawn()!=null)
            return Result.no("Hands full");
        a.sheathed=true;
        a.smoking=new Smoking(s.def,--s.charges);
        if(s.charges==0) { grid.take(slot,1); g.state.burn(s.def,1); }
        g.state.commit("CigaretteTaken",a.id,0,null,0,s.def.id+" "+s.charges);
        if(a==g.player && g.ui!=null) g.ui.closeAll();
        return Result.started();
    }

    public static void tick(Rpg g,Actor a,float dt,boolean held) {
        Smoking s=a.smoking;
        if(s==null) return;
        if(!a.alive || a.reacting || a.restraint!=0 || a.swimMode!=0 || a.carryBody!=0 || a.cs.busy()
                || a.working!=null || g.law.inCustody(a) || a==g.player && (g.city.loadout.drawn()!=null || !a.sheathed)
                || a instanceof Npc n && (n.fightTarget!=0 || n.routine==null || !n.loaded)) {
            a.smoking=null;
            return;
        }
        if(s.discarding) {
            s.throwTime+=dt;
            if(s.throwTime>=TOSS) {
                a.smoking=null;
                g.state.commit("CigaretteDiscarded",a.id,0,null,0,s.pack.id);
            }
            return;
        }
        s.age+=dt;
        if(s.rolled && !s.noticed && s.age>=s.nextScan) {
            s.nextScan=s.age+.35f;
            s.noticed=DrugAction.observe(g,a,dark.econ.Drug.WEED,1);
        }
        float active=Math.min(dt,Math.max(0,s.age-LIGHT));
        if(s.pulling && !held) s.exhale=.7f;
        s.pulling=held && active>0;
        if(s.age>LIGHT && g.fx!=null && s.age>=s.nextWisp && g.time-a.handAt<.3) {
            s.nextWisp=s.age+.075f;
            float dx=-(float)Math.sin(a.yaw), dz=-(float)Math.cos(a.yaw);
            var wind=g.timeSystem.weather;
            g.fx.cigarette(a.hand[0]+dx*.18f,a.hand[1]+.08f,a.hand[2]+dz*.18f,
                    wind.windX*.025f,wind.windZ*.025f,false);
            if(s.exhale>0) g.fx.cigarette(a.x+dx*.26f,a.y+a.height*.85f,a.z+dz*.26f,
                    dx*.58f+wind.windX*.02f,dz*.58f+wind.windZ*.02f,true);
        }
        s.exhale=Math.max(0,s.exhale-dt);
        s.lift=Math.clamp(s.lift+(s.pulling?4:-3)*dt,0,1);
        if(s.pulling) {
            if(s.rolled && s.inhaled==0 && active>0) g.city.habits.use(a,dark.econ.Drug.WEED,s.quality);
            s.inhaled=Math.min(BURN,s.inhaled+active);
            while(s.paid+1<=s.inhaled+.00001f && a.alive) {
                s.paid++;
                // only the player pays for a drag. a resident's smoke break is scenery: charging them for it had them
                // flinching, bleeding health and limping into fights half dead off their own cigarette
                if(a==g.player) g.combat.environmentalDamage(a,1,"Smoking");
            }
            if(s.paid>=BURN) s.discarding=true;
        }
    }
}
