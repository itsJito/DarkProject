package dark.paradiso;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.EnumMap;
import static dark.paradiso.IslandFlora.Kind;

/** Run against the actual register and rock index without opening a renderer. */
public final class FloraChecks {
    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void mesh(Kind k,int detail) {
        float[] data=IslandPlants.mesh(k,detail);
        check(data.length>0 && data.length%30==0,"Incomplete plant mesh");
        boolean root=false, movable=false;
        for (int offset=0;offset<data.length;offset+=10) {
            for (int j=0;j<10;j++) check(Float.isFinite(data[offset+j]),"Bad vertex");
            float y=data[offset+1],wind=data[offset+9];
            if (y<=0) {
                check(wind==0,"Moving root on "+k);
                root=true;
            }
            movable|=wind>.15f;
        }
        check(root && movable,k+" missing root or flexible tips on level "+detail);
    }

    public static void main(String[] args) throws Exception {
        for (Kind k:Kind.values()) for (int i=0;i<(k.tree()?3:2);i++) mesh(k,i);
        check(IslandFlora.species(false,2,.6f,0,0,.17f,.65f)==Kind.BEACH_SUNFLOWER,"Dune bed");
        check(IslandFlora.species(false,1,.6f,0,0,.17f,.65f)==Kind.SEA_OATS,"Low beach");
        check(IslandFlora.species(false,23,0,.5f,0,.72f,.2f)==Kind.SILVER_THATCH,"Dry scrub");
        check(IslandFlora.species(false,70,0,0,.6f,.24f,.8f)==Kind.HELICONIA,"Damp gully");
        Island map=new Island();
        var rocks=new Outcrops(map);
        var verts=FloatBuffer.allocate(200000);
        var indices=IntBuffer.allocate(100000);
        for (int i=0;i<rocks.batches();i++) if (rocks.geometry(i,verts,indices)) map.ground.index(verts,indices);
        var count=new EnumMap<Kind,Integer>(Kind.class);
        try (var forest=new IslandFlora(map,null)) {
            for (int i=0;i<forest.plots.length;i++) {
                var plot=forest.plots[i];
                forest.grow(i,false);
                if (i%47==0) {
                    var first=plot.herbs;
                    forest.grow(i,false);
                    check(first.equals(plot.herbs),"Changed plants on tile reload");
                }
                for (var plants:java.util.List.of(plot.trees,plot.herbs)) for (var p:plants) {
                    check(!Float.isFinite(map.water(p.x(),p.z())),"Under water");
                    check(!IslandFlora.reserved(plot,p.x(),p.z()),"Inside route");
                    check(Math.abs(map.ground.height(p.x(),p.z())-p.y())<.031f,"On rock");
                    if (p.kind().tree()) check(map.trunkAt(p.x(),p.y(),p.z(),0),"Missing trunk");
                    count.merge(p.kind(),1,Integer::sum);
                }
                plot.herbs=null;
            }
            for (var view:Paradiso.views()) if (!view.air()) {
                float x=view.east(),z=-view.north();
                check(!map.trunkAt(x,map.ground.height(x,z),z,.32f),"Obstructed "+view.name());
            }
        }
        check(count.size()==Kind.values().length,"Missing species");
        System.out.println("PARADISO "+map.mapVersion+" PASS "+count);
    }
}
