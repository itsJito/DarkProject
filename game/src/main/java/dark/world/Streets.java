package dark.world;

import rpg.Rpg;
import rpg.Ids;
import rpg.objects.Furniture;
import rpg.objects.Furniture.Kind;
import static rpg.objects.Furniture.Kind.*;
import static dark.world.DevCity.*;
import static rpg.world.Blocks.*;

/** Keep existing fixture IDs stable. Only occupy the outer curb lane. */
final class Streets {
    private static final Kind[] CURB = {HYDRANT, PARKING_METER, TRASH_CAN, BUS_STOP,
            NEWS_BOX, WHEEL_BIN, PHONE_BOOTH, DUMPSTER, ROAD_BARRIER, STREET_SIGN};
    private static final Kind[] FENCES = {WOOD_FENCE,GARDEN_FENCE,CHAIN_LINK,METAL_FENCE};

    static void install(Rpg g) {
        int index=0;
        for (int[] cell:LAMPS) {
            g.loadingStep();
            int x=cell[0], z=cell[1];
            int mx=Math.floorMod(x-GRID0,PERIOD), mz=Math.floorMod(z-GRID0,PERIOD);
            boolean vertical=mx==ROAD || mx==PERIOD-1;
            int facing=vertical ? (mx==ROAD?1:3) : (mz==ROAD?0:2);
            int along=vertical?mz:mx;
            long id=Ids.CITY_FIXTURES+200_000+index*2L;
            Kind pole=along<=ROAD+4 && index%3!=0 ? (vertical?TRAFFIC_LIGHT:CROSSING_LIGHT) :
                    x>=BORDER ? LAMP_POST : STREET_LIGHT;
            put(g,id,pole,x,z,facing);
            if(index%2==0) {
                int d=along>PERIOD-7?-5:5;
                Kind prop=index%8==0 ? FENCES[index/8%4] : CURB[index/2%CURB.length];
                put(g,id+1,prop,x+(vertical?0:d),z+(vertical?d:0),facing);
            }
            index++;
        }
    }

    private static void put(Rpg g,long id,Kind k,int x,int z,int facing) {
        int dx=facing%2==0?k.span-1:0, dz=facing%2==1?k.span-1:0;
        x-=dx/2; z-=dz/2;
        for(int i=x;i<=x+dx;i++) for(int j=z;j<=z+dz;j++) {
            if(g.vox.block(i,FLOOR-1,j)!=SIDEWALK) return;
            if(k.failure!=Kind.Failure.MAST) {
                for(int[] lamp:LAMPS) if(Math.abs(i-lamp[0])+Math.abs(j-lamp[1])<3) return;
                for(int u=i-1;u<=i+1;u++) for(int v=j-1;v<=j+1;v++)
                    if(g.vox.block(u,FLOOR,v)!=AIR) return;
            }
            for(int h=0;h<k.height;h++) if(g.vox.block(i,FLOOR+h,j)!=AIR) return;
        }
        // Native block writes are batched. Reserve the footprint immediately,
        // including clearance around curb furniture at opposing corners.
        for (Furniture other : g.objects.furniture) {
            if (other.floor == FLOOR && other.x0 <= x+dx+1 && other.x1 >= x-1 &&
                    other.z0 <= z+dz+1 && other.z1 >= z-1) return;
        }
        Furniture f=new Furniture(id,k,x,z,x+dx,z+dz,k.height,facing,0,false,FLOOR);
        f.name=k.title;
        g.objects.add(f);
        g.objects.furniture.add(f);
        f.place(g,true);
    }
}
