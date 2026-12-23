package dark.world;

import rpg.Rpg;
import rpg.objects.Furniture;
import rpg.render.InteriorModel;
import static rpg.render.InteriorModel.*;

/** Furniture runs are authored from the left end of a wall in floor cells. */
public final class Interiors {
    private Interiors() {}
    private static final InteriorModel[][] SETS={
        {FRIDGE,RANGE,SINK,DISHWASHER,PANTRY},
        {WASHER,DRYER,VANITY,LINEN,HAMPER},
        {FILES,PRINTER,WORKSTATION,BOOKS,LOCKER},
        {TV,SPEAKER,RECORDS,CONSOLE,COFFEE_TABLE},
        {OTTOMAN,LOUNGE,DINING_CHAIR,BAR_STOOL,FOOTSTOOL}
    };

    static void install(Rpg g) {
        long id=rpg.Ids.CITY_FIXTURES+150_000;
        int apartment=0;
        for(var p:DevCity.PLACES) {
            if(p.use==DevCity.Use.UNIT && !p.doors.isEmpty() && p.x1-p.x0>=6 && p.z1-p.z0>=16) {
                int k=apartment++ % SETS[4].length;
                int floor=p.doors.get(0).floor();
                int x=p.x0+1;
                id=run(g,p,id,x,p.z0+1,floor,2,SETS[0]);
                int wall=p.doors.get(0).cells()[0][0];
                int edge=wall==p.x1+1?p.x1:p.x0;
                id=run(g,p,id,edge,p.z0+7,floor,edge==p.x1?3:1,SETS[1]);
                id=run(g,p,id,x,p.z1-1,floor,0,SETS[2]);
                id=run(g,p,id,edge,p.z0+13,floor,edge==p.x1?3:1,SETS[3]);
                id=run(g,p,id,x,p.z0+14,floor,2,SETS[4][k],LOUNGE);
            } else if(p.extension && p.use!=DevCity.Use.HOME) {
                boolean store=p.use==DevCity.Use.SHOP;
                for(int k=0;k<4;k++) {
                    int x=p.x0+2+3*k;
                    int z=p.z0+1;
                    if(p.doors.get(0).cells()[0][1]==p.z0 && Math.abs(x-p.doors.get(0).cells()[0][0])<=1) {
                        z=p.z1-1;
                        p.point((store?"stock":"desk")+k)[2]=z-.5f;
                    }
                    id=run(g,p,id,x,z,DevCity.FLOOR,z==p.z0+1?2:0,store?BOOKS:WORKSTATION);
                }
                id=run(g,p,id,p.x0+1,p.z0+3,DevCity.FLOOR,1,FILES,PRINTER,LOCKER);
            } else if(p.extension) {
                id=run(g,p,id,p.x0+5,p.z1-1,DevCity.FLOOR,0,SINK);
            }
        }
    }

    private static long run(Rpg g,DevCity.Place p,long id,int x,int z,int floor,int facing,InteriorModel... pieces) {
        for(InteriorModel model:pieces) {
            Furniture f=new Furniture(id++,model.kind,x,z,x,z,model.height,Placing.facing(g,model,x,z,floor,facing),0,false,floor);
            f.interior=model;
            String label=model.name().toLowerCase(java.util.Locale.ROOT).replace('_',' ');
            f.name=Character.toUpperCase(label.charAt(0))+label.substring(1);
            g.objects.add(f);
            g.objects.furniture.add(f);
            f.place(g,true);
            CityFixtures.FURNITURE.put(p.id+"/"+f.name+"#"+x+","+z,f);
            if(facing%2==0) x++; else z++;
        }
        return id;
    }
}
