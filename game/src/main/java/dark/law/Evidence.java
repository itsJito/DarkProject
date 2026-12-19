package dark.law;

import dark.City;
import dark.item.CityItems;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.item.ItemStack;
import rpg.objects.Container;

/**
 * Evidence custody: what an arrest seizes - contraband (goods with no paperwork) and firearms the arrested
 * person does not own - goes into the station's evidence locker as a recorded transfer, never into an officer's pocket.
 */
public final class Evidence {
    private Evidence() {}

    public static Container locker(Rpg g) {
        for (var o : g.objects.all()) if (o instanceof Container c && "evidence".equals(c.def)) return c;
        float[] at = DevCity.place("police").point("evidence");
        Container c = g.objects.add(new Container(g.state.newEntityId(), "evidence", "Evidence lockers", "vault", at[0], DevCity.FLOOR, at[2], 100, 0));
        c.locked = true;
        return c;
    }

    /** Moves what is seized out of an arrested person's held possessions into evidence; returns how many stacks. */
    public static int seize(Rpg g, City city, Container held) {
        if (held == null) return 0;
        Container ev = locker(g);
        var amounts=new java.util.LinkedHashMap<rpg.item.ItemDef,Integer>();
        var packages=new java.util.LinkedHashMap<rpg.item.ItemDef,Integer>();
        int count=collect(g,city,held.owner,held.contents,ev,amounts,packages);
        amounts.forEach((def,n)->{
            var drug=dark.econ.Drug.of(def);
            if(held.owner==city.me) city.market.seized(def,n);
            g.state.commit("ContrabandRecorded",0,held.owner,DevCity.CITY,ev.id,
                "Booking search / suspected "+drug.formal+" / "+drug.measure(n)+" / "+packages.get(def)+" packages / tier "+drug.tier(n));
        });
        return count;
    }

    private static int collect(Rpg g,City city,long owner,rpg.item.Inventory grid,Container ev,
            java.util.Map<rpg.item.ItemDef,Integer> amounts,java.util.Map<rpg.item.ItemDef,Integer> packages) {
        int count=0;
        for(int i=0;i<grid.size();i++) {
            ItemStack s=grid.get(i);
            if(s==null) continue;
            if(s.inner!=null) count+=collect(g,city,owner,s.inner,ev,amounts,packages);
            boolean drug=city.market.commodity(s.def);
            boolean contraband=s.def==CityItems.HOT_GOODS || s.stolen || drug;
            if(!contraband && !(owner==city.me && CityItems.firearm(s.def) && !city.loadout.owns(city.me,s))) continue;
            if(!ev.contents.canAdd(s)) ev.contents.growRows(ev.contents.h+4);
            if(!ev.contents.add(s)) continue;
            grid.set(i,null);
            if(drug) {
                amounts.merge(s.def,s.amount,Integer::sum);
                packages.merge(s.def,1,Integer::sum);
            }
            g.state.commit("EvidenceSeized",0,owner,DevCity.CITY,ev.id,s.amount+" "+s.def.name+
                (contraband?" (contraband)":" (not the arrested person's)"));
            count++;
        }
        return count;
    }
}
