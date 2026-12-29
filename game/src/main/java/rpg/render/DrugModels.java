package rpg.render;

import astratto.voxel.VoxModel;
import dark.econ.Drug;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import java.util.concurrent.ConcurrentHashMap;

/** Render-only keys. No model variant is registered as a second inventory item. */
public final class DrugModels {
    private static final ConcurrentHashMap<String,ItemDef> looks=new ConcurrentHashMap<>();
    private DrugModels() {}
    public static ItemDef look(ItemStack s) {
        Drug drug=Drug.of(s.def);
        if(drug==null) return s.def;
        String key=s.def.id+"@"+drug.tier(s.amount)+Drug.grade(s).ordinal()+(Drug.loose(s)?"L":"S");
        return looks.computeIfAbsent(key,k->{
            ItemDef d=new ItemDef(k,s.def.name);
            d.color=s.def.color; d.stackable=true; d.gw=s.footprint().gw; d.gh=s.footprint().gh;
            return d;
        });
    }
    static ItemModels.Model model(ItemDef d) {
        if(!d.id.startsWith("package_") || d.id.length()!=13 || d.id.charAt(9)!='@') return null;
        int kind=d.id.charAt(8)-'a', tier=d.id.charAt(10)-'0', grade=d.id.charAt(11)-'0';
        boolean loose=d.id.endsWith("L");
        int ink=ItemModels.sh(d.color,.74f+.1f*grade);
        int trim=dark.econ.Drug.Grade.values()[grade].color;
        if(loose) return contents(kind,tier,ink);
        if(kind==1 && tier<=2) return blister(tier,ink,trim);
        boolean bottle=kind==1 && tier==3, paper=kind==2, brick=kind>=4 && tier>=3;
        int w=bottle?9:6+4*tier, h=bottle?16:paper?2+tier:brick?7:6+tier*2;
        int depth=bottle?9:paper?4+2*tier:brick?12:2*tier+1;
        VoxModel v=new VoxModel(w,h,depth);
        for(int y=0;y<h;y++) for(int x=0;x<w;x++) for(int z=0;z<depth;z++) {
            int edge=Math.min(x,w-1-x), side=Math.min(z,depth-1-z);
            if(bottle && Math.hypot(x-4,z-4)>(y==h-4?3.4:4.6)) continue;
            if(!bottle && edge+side==0 && (y==0 || y==h-1)) continue;
            if(!paper && !brick && !bottle && tier<4 && y>=h-2 && side<depth/2-1) continue;
            if(kind==3 && tier<4 && y>h-4 && edge<2 && y!=h-1) continue;
            if(kind==0 && tier<4 && y==0 && edge<2) continue;
            if(kind>=4 && tier==1 && y>h-4 && edge<h-1-y) continue;
            int c=ink;
            if(paper) c=(x%4==0 || z%4==0)?0xf3e7cb:((x/4+z/4)%2==0?ink:0x8c609c);
            else if(bottle) c=y>=h-3?(x%2==0?0xf5ede2:0xd6d2cc):y>3 && y<10?0xf7e9c8:0xae541b;
            else if(brick || tier==4) c=edge==1 || side==1?0x303742:edge==w/4?trim:ink;
            else if(y==h-2 || y==1) c=trim;
            else if(y==h-1 || edge==0) c=0xe7e4dc;
            else if(y<h/2 && (x*13+y*7+z*3)%5==0) c=ItemModels.sh(ink,.72f);
            if(kind==0 && tier<4 && y>1 && y<h-2 && edge>1) {
                int pattern=(x*19+y*13+z*7)%11;
                c=pattern<2?0xc5a15a:ItemModels.sh(ink,.67f+.05f*pattern);
            }
            if(kind==3 && tier<4 && y>1 && y<h-3 && edge>0) c=(x+y)%4==0?0xffbeca:ink;
            // Folded edges, punched seams and a separate top seal at inventory scale.
            if(!paper && !bottle && !brick && tier<4) {
                if(edge==0 && y>1 && y<h-2) c=ItemModels.sh(c,.74f);
                if(y==h-1) c=ItemModels.sh(c,x%2==0?1.2f:.92f);
            }
            if(brick && y==h-1 && Math.abs(z-depth/2)<=1) c=z==depth/2?trim:0x394150;
            if(bottle && side==0 && y==8) c=ink;
            if(paper && y==h-1 && x%4==2 && z%4==2) c=trim;
            if(side==0 && Math.abs(x-w/2)<=2 && Math.abs(y-h/2)<=1)
                c=y==h/2 && x>=w/2-1 && x<=w/2-1+grade?0x283041:trim;
            v.set(x,y,z,ItemModels.mat(c));
        }
        return new ItemModels.Model(v,w*.5f,0,depth*.5f);
    }
    private static ItemModels.Model blister(int tier,int ink,int trim) {
        int w=tier==1?7:13,h=tier==1?9:15;
        VoxModel v=new VoxModel(w,h,4);
        for(int x=0;x<w;x++) for(int y=0;y<h;y++) {
            if((x==0 || x==w-1) && (y==0 || y==h-1)) continue;
            v.set(x,y,1,ItemModels.metal(y==h-2 || y==0?trim:0xbcc9ce));
            int dx=x%6-3,dy=y%7-3;
            if(dx*dx+Math.max(0,Math.abs(dy)-1)*Math.max(0,Math.abs(dy)-1)>2 || y>=h-2) continue;
            int color=dy<=0?ink:0xfaf1d6;
            v.set(x,y,0,ItemModels.mat(color));
            v.set(x,y,2,ItemModels.mat(color));
            if(dx==0) v.set(x,y,3,ItemModels.mat(color));
        }
        return new ItemModels.Model(v,w*.5f,0,2);
    }
    private static ItemModels.Model contents(int kind,int tier,int ink) {
        int size=6*tier;
        VoxModel v=new VoxModel(size,8,size);
        for(int x=0;x<size;x++) for(int z=0;z<size;z++) {
            int dx=x%6, dz=z%6;
            double r=Math.hypot(dx-2.5,dz-2.5);
            int height=1, c=ink;
            switch(kind) {
                case 0 -> {
                    if(r>2.8) continue;
                    height=2+(int)(3-r)+(x*7+z*3)%2;
                    c=(x+3*z)%7==0?0xc99748:ItemModels.sh(ink,.7f+.12f*((x+z)%4));
                }
                case 1 -> {
                    if(dz==0 || dz==5 || r>2.95) continue;
                    height=r<2?4:3; c=dx<3?ink:0xfff4dd;
                }
                case 2 -> c=dx==0 || dz==0?0xfff4dd:r<1.5?0xf16a80:ink;
                case 3 -> {
                    if(r>2.8) continue;
                    height=dx==2?2:3; c=r>2?ItemModels.sh(ink,.8f):ink;
                }
                default -> {
                    double radius=Math.hypot(x+.5-size/2.,z+.5-size/2.);
                    double grit=((x*17+z*31+x*z)%7)/7.;
                    height=(int)(1+(1-radius/(size*.5))*(kind==4?5:4)+grit);
                    if(kind==5 && height>1 && (dx+dz)%4==0) height++;
                    if(kind==6) { if((x*5+z*3)%4==0) continue; height+=(x*7+z*13)%3; }   // Chris: shards, not flour
                    if(height<=0) continue;
                    c=ItemModels.sh(ink,.85f+.06f*((x*3+z)%4));
                }
            }
            for(int y=0;y<height;y++) v.set(x,y,z,ItemModels.mat(y==0 && height>1?ItemModels.sh(c,.76f):y==height-1 && height>1?ItemModels.sh(c,1.09f):c));
        }
        return new ItemModels.Model(v,size*.5f,0,size*.5f);
    }
}
