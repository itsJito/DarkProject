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
        float maxSway=0;
        if (detail>0) check(data.length<IslandPlants.mesh(k,detail-1).length,
                k+" no mesh reduction on level "+detail);
        for (int offset=0;offset<data.length;offset+=10) {
            for (int j=0;j<10;j++) check(Float.isFinite(data[offset+j]),"Bad vertex");
            float y=data[offset+1],wind=data[offset+9];
            if (y<=0) {
                check(wind==0,"Moving root on "+k);
                root=true;
            }
            check(wind>=0,k+" negative wind weight");
            maxSway=Math.max(maxSway,wind);
            movable|=wind>.15f;
        }
        if (k==Kind.RAILROAD_VINE) check(maxSway<.4f,"Vine lifts off the sand");
        if (k==Kind.SEA_OATS) check(maxSway>1,"Seed heads should nod in the wind");
        check(root && (k.rigid()?maxSway==0:movable),k+" invalid root or wind on level "+detail);
    }

    // Follow actual plants through two days. This checks the wind sent to
    // foliage.vert, including its clock wrap, without opening a second game.
    private static void wind(Island map,EnumMap<Kind,IslandFlora.Plant> samples) {
        var weather=new IslandWeather(map,IslandClimate.DEFAULT_SEED,0,"auto");
        var plants=samples.values().toArray(IslandFlora.Plant[]::new);
        var last=new IslandWeather.Sample[plants.length];
        int changes=0, wraps=0;
        double largest=0, maxSpeed=0;
        boolean storm=false;
        for (int tick=0;tick<=2*IslandClimate.DAY;tick++) {
            double seconds=(IslandClimate.START*IslandClimate.HOUR+tick)/15;
            if (tick>0 && seconds%4096==0) wraps++;
            for (int i=0;i<plants.length;i++) {
                var p=plants[i];
                var now=weather.sample(p.x(),p.y(),p.z(),1);
                storm|=now.storm()>.99;
                maxSpeed=Math.max(maxSpeed,Math.hypot(now.windX(),now.windZ()));
                if (last[i]!=null) {
                    if (!now.state().equals(last[i].state())) changes++;
                    double step=Math.hypot(now.windX()-last[i].windX(),now.windZ()-last[i].windZ());
                    largest=Math.max(largest,step);
                    if (!(step<.5)) throw new AssertionError(p.kind()+" wind jumped "+step+" at "+seconds);
                }
                last[i]=now;
            }
            weather.advance(1);
        }
        check(changes>0 && wraps>=2 && maxSpeed>0,"No wind transitions");
        System.out.printf(java.util.Locale.ROOT,
                "PASS 48 h, %d plants, %d local transitions, %d clock wraps, peak %.2f m/s, largest step %.3f m/s, storm=%b%n",
                plants.length,changes,wraps,maxSpeed,largest,storm);
    }

    public static void main(String[] args) throws Exception {
        for (Kind k:Kind.values()) for (int i=0;i<(k.tree()?3:2);i++) mesh(k,i);
        check(IslandFlora.species(false,2,.6f,0,0,.17f,.65f)==Kind.BEACH_SUNFLOWER,"Dune bed");
        check(IslandFlora.species(false,1,.6f,0,0,.17f,.65f)==Kind.SEA_OATS,"Low beach");
        check(IslandFlora.species(false,23,0,.5f,0,.72f,.2f)==Kind.SILVER_THATCH,"Dry scrub");
        check(IslandFlora.species(false,70,0,0,.6f,.24f,.8f)==Kind.HELICONIA,"Damp gully");
        check(IslandFlora.species(false,1.4f,.7f,0,0,.22f,.1f)==Kind.RAILROAD_VINE,"Dune runner");
        check(IslandFlora.species(false,65,0,.75f,0,.8f,.7f)==Kind.PALMETTO,"Pineyard fans");
        Island map=new Island();
        var rocks=new Outcrops(map);
        var verts=FloatBuffer.allocate(200000);
        var indices=IntBuffer.allocate(100000);
        for (int i=0;i<rocks.batches();i++) if (rocks.geometry(i,verts,indices)) map.ground.index(verts,indices);
        var count=new EnumMap<Kind,Integer>(Kind.class);
        var samples=new EnumMap<Kind,IslandFlora.Plant>(Kind.class);
        int shedRows=0,highwayRows=0;
        try (var forest=new IslandFlora(map,null)) {
            for (int i=0;i<forest.plots.length;i++) {
                var plot=forest.plots[i];
                forest.grow(i,false);
                if (i%47==0) {
                    var first=plot.herbs;
                    forest.grow(i,false);
                    check(first.equals(plot.herbs),"Changed plants on tile reload");
                }
                if (i%23==0) {
                    forest.groundCover(i);
                    var first=plot.cover;
                    forest.groundCover(i);
                    check(first.equals(plot.cover),"Changed ground cover on tile reload");
                }
                for (var plants:java.util.List.of(plot.trees,plot.herbs,plot.cover==null?
                        java.util.List.<IslandFlora.Plant>of():plot.cover)) for (var p:plants) {
                    check(!Float.isFinite(map.water(p.x(),p.z())),"Under water");
                    check(!IslandFlora.reserved(plot,p.x(),p.z()),"Inside route");
                    check(Math.abs(map.ground.height(p.x(),p.z())-p.y())<.031f,"On rock");
                    check(Math.abs(p.phase())<=(p.kind().tree()?.725f:.38f),"Gust delay outside canopy range");
                    if (p.kind().tree()) check(map.trunkAt(p.x(),p.y(),p.z(),0),"Missing trunk");
                    if (p.kind().tree()) check(Math.hypot(p.x()-620,p.z()-900)>=24,"LMK-R12 obstructed");
                    if (p.kind()==Kind.CITRUS) {
                        check(forest.orchard(p.x(),p.z()),"Orchard setback");
                        if (Math.hypot(p.x()-620,p.z()-900)<80) shedRows++;
                        else highwayRows++;
                    }
                    count.merge(p.kind(),1,Integer::sum);
                    samples.putIfAbsent(p.kind(),p);
                }
                plot.herbs=plot.cover=null;
            }
            for (var view:Paradiso.views()) if (!view.air()) {
                float x=view.east(),z=-view.north();
                check(!map.trunkAt(x,map.ground.height(x,z),z,.32f),"Obstructed "+view.name());
            }
        }
        for (var source:rpg.world.Foliage.Kind.values())
            check(count.containsKey(Kind.valueOf(source.name())),"Unplaced DEVMAP foliage "+source);
        check(count.size()==Kind.values().length,"Missing species");
        check(shedRows>0 && highwayRows>0,"Missing orchard rows near LMK-R12 or Route 3");
        System.out.printf("Orchard trees near LMK-R12: %d, near R3: %d%n",shedRows,highwayRows);
        System.out.println("Ground cover totals sampled at one plot in 23.");
        System.out.println("PARADISO "+map.mapVersion+" PASS "+count);
        wind(map,samples);
    }
}
