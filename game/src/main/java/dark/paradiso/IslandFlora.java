package dark.paradiso;

import astratto.bridge.NativeRenderer;
import astratto.util.Json;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.lwjgl.system.MemoryUtil;
import static astratto.bridge.AstrattoNative.*;

/** Root positions and collision persist across detail changes. Only the soft undergrowth streams. */
final class IslandFlora implements AutoCloseable {
    enum Kind {
        COCONUT(.19f,9,1150), SABAL(.24f,6,1000), CARIBBEAN_PINE(.22f,11,1150), KOA(.35f,7,1200),
        SEA_GRAPE(0,0,160), PALMETTO(0,0,125), TREE_FERN(0,0,125), TI(0,0,85),
        SEA_OATS(0,0,60), BUNCHGRASS(0,0,55),
        SILVER_THATCH(0,0,134), HELICONIA(0,0,103), BEACH_SUNFLOWER(0,0,52),
        RAILROAD_VINE(0,0,42);

        final float radius, height, range;
        Kind(float radius,float height,float range) {
            this.radius=radius; this.height=height; this.range=range;
        }
        boolean tree() { return radius>0; }
    }
    record Plant(Kind kind,float x,float y,float z,float size,float turn,float tint,float phase) {}
    private record Corridor(double x,double z,double dx,double dz,double half) {
        boolean contains(float px,float pz) {
            double u=px-x,v=pz-z;
            double t=Math.clamp((u*dx+v*dz)/Math.max(.001,dx*dx+dz*dz),0,1);
            u-=t*dx; v-=t*dz;
            return u*u+v*v<half*half;
        }
    }

    static final int TILE=32;
    static final class Plot {
        final List<Corridor> routes=new ArrayList<>();
        final List<Plant> trees=new ArrayList<>();
        List<Plant> herbs;
    }
    final Plot[] plots;
    final int columns;
    private final Island map;
    private final NativeRenderer renderer;
    private final Batch[] batches=new Batch[Kind.values().length*3];
    private float lastX=Float.NaN,lastY,lastZ;
    int triangles,uploads;
    long meshBytes,transferred;

    IslandFlora(Island map,NativeRenderer renderer) throws IOException {
        this.map=map;
        this.renderer=renderer;
        columns=map.terrain.width/TILE;
        plots=new Plot[columns*(map.terrain.depth/TILE)];
        for (int i=0;i<plots.length;i++) plots[i]=new Plot();
        reserveRoutes();
        map.clearStems();
        int count=0;
        for (int i=0;i<plots.length;i++) {
            grow(i,true);
            count+=plots[i].trees.size();
        }
        System.out.printf("PARADISO %,d tree stems%n",count);
        if (renderer!=null) for (Kind k:Kind.values()) for (int level=0;level<(k.tree()?3:2);level++) {
            float[] vertices=IslandPlants.mesh(k,level);
            batches[k.ordinal()*3+level]=new Batch(vertices,level==0 || (level==1 && k.tree()));
            meshBytes+=vertices.length*4L;
        }
    }

    // Aaron: the coconut falling on your car is a Miami problem. The whole palm
    // growing through the driver's seat would be my problem. Reserve the full road.
    private void reserveRoutes() throws IOException {
        try (var src=Island.asset("routes.json")) {
            var data=Json.parseObject(new String(src.readAllBytes(),StandardCharsets.UTF_8));
            for (Object route:(List<?>)data.get("routes")) {
                var row=(java.util.Map<?,?>)route;
                var points=(List<?>)row.get("points");
                double half=((Number)row.get("width")).doubleValue()*.5+1;
                for (int j=1;j<points.size();j++) {
                    var a=Island.Point.fromEN((List<?>)points.get(j-1));
                    var b=Island.Point.fromEN((List<?>)points.get(j));
                    var line=new Corridor(a.x(),a.z(),b.x()-a.x(),b.z()-a.z(),half);
                    int left=(int)((Math.min(a.x(),b.x())-half-map.terrain.x0)/TILE);
                    int right=(int)((Math.max(a.x(),b.x())+half-map.terrain.x0)/TILE);
                    int top=(int)((Math.min(a.z(),b.z())-half-map.terrain.z0)/TILE);
                    int bottom=(int)((Math.max(a.z(),b.z())+half-map.terrain.z0)/TILE);
                    for (int z=Math.max(0,top);z<=Math.min(bottom,plots.length/columns-1);z++)
                        for (int x=Math.max(0,left);x<=Math.min(right,columns-1);x++) plots[z*columns+x].routes.add(line);
                }
            }
        }
    }

    static Kind species(boolean tree,float y,float sand,float dry,float wet,float pick,float patch) {
        if (y<13 && (sand>.18f || y<5)) {
            if (tree) return pick<.76 ? Kind.COCONUT : Kind.SABAL;
            // Leave room for the cooler. Sunflowers trail over the high dune,
            // while the first line above the surf is still mostly sea oats.
            if (y>1.65 && sand>.18 && patch>.46 && pick<.32) return Kind.BEACH_SUNFLOWER;
            if (y>1.2 && sand>.2 && patch<.35 && pick<.4) return Kind.RAILROAD_VINE;
            if (y>2.4 && patch<.4 && pick>.69) return Kind.SILVER_THATCH;
            return pick<.58 ? Kind.SEA_OATS : pick<.86 ? Kind.SEA_GRAPE : Kind.PALMETTO;
        }
        if (tree) {
            if (dry>.46 || y>212) return Kind.CARIBBEAN_PINE;
            if (y<38 && pick<.28) return Kind.COCONUT;
            return pick<.29 || (y<70 && pick<.56) ? Kind.SABAL : Kind.KOA;
        }
        // Leave the pineyards open overhead, with low patches of fans in the gaps.
        if (y<120 && dry>.25 && patch<.38 && pick>.58) return Kind.SILVER_THATCH;
        if (dry>.46 && patch>.62 && pick>.64) return Kind.PALMETTO;
        if (wet>.1 && dry<.3 && patch>.58 && pick<.33) return Kind.HELICONIA;
        if (pick<.4 || dry>.68) return Kind.BUNCHGRASS;
        if (dry>.36) return Kind.PALMETTO;
        if (wet>.1 || y>85) return pick<.83 ? Kind.TREE_FERN : Kind.TI;
        return pick<.67 ? Kind.PALMETTO : pick<.87 ? Kind.TI : Kind.SEA_GRAPE;
    }

    void grow(int index,boolean tree) {
        Plot plot=plots[index];
        if (!tree) plot.herbs=new ArrayList<>();
        Random r=new Random(index*0x9E3779B97F4A7C15L+(tree?274:48));
        int n=tree?4:15;
        float left=map.terrain.x0+index%columns*TILE, top=map.terrain.z0+index/columns*TILE;
        // The same material channels that paint the terrain drive the transition
        // from dunes to scrub, and across the ridge into the rain shadow.
        for (int j=0;j<n*n;j++) {
            float x=left+(j%n+.1f+.8f*r.nextFloat())*TILE/n;
            float z=top+(j/n+.1f+.8f*r.nextFloat())*TILE/n;
            float y=map.terrain.height(x,z);
            if (!(y>(tree?1.4f:.9f) && y<389)) continue;
            int row=Math.round((z-map.terrain.z0)/map.fieldSpacing);
            int pos=(row*map.fieldWidth+Math.round((x-map.terrain.x0)/map.fieldSpacing))*4;
            float rock=(map.material[pos]&255)/255f;
            float sand=(map.material[pos+1]&255)/255f;
            float dry=(map.material[pos+2]&255)/255f;
            float wet=(map.material[pos+3]&255)/255f;
            if (rock>.62 || sand>.92) continue;
            double grove=.52+.24*Math.sin(x*.063+Math.cos(z*.05)*2)+.21*Math.sin(z*.09+x*.018)
                    +.17*Math.sin(z*.25-x*.11);
            double density=(tree?.71:.77)*(1-.9*dry)*(1-rock)*(1-.48*sand)*(grove+.21*wet);
            if (r.nextFloat()>density || Float.isFinite(map.water(x,z)) || map.ground.height(x,z)>y+.03f) continue;
            if (reserved(plot,x,z)) continue;
            float grade=Math.abs(map.terrain.height(x+1,z)-map.terrain.height(x-1,z))
                    +Math.abs(map.terrain.height(x,z+1)-map.terrain.height(x,z-1));
            if (!(grade<1.32)) continue;
            // Don't draw another random number for patches. A change to a bed
            // of flowers shouldn't reshuffle the rest of the tile.
            float patch=tree?0:(float)(.5+.27*Math.sin(x*.29+z*.12)+.23*Math.cos(z*.38-x*.19));
            Kind k=species(tree,y,sand,dry,wet,r.nextFloat(),patch);
            // A runner that hugs a dune looks like a clothesline on a steep bank.
            if (k==Kind.RAILROAD_VINE && grade>.20f) k=Kind.SEA_OATS;
            float size=.65f+r.nextFloat()*.62f;
            // The shader already moves a gust across the ground. A full turn of
            // random delay had the oats on either side of my foot blowing in opposite beats.
            float turn=r.nextFloat()*6.283f,tint=r.nextFloat();
            float lag=(r.nextFloat()-.5f)*(tree?1.45f:.76f);
            Plant p=new Plant(k,x,y,z,size,turn,tint,lag);
            if (tree) {
                plot.trees.add(p);
                map.plantStem(x,y,z,size*k.radius,size*k.height);
            } else plot.herbs.add(p);
        }
    }

    static boolean reserved(Plot plot,float x,float z) {
        for (Corridor c:plot.routes) if (c.contains(x,z)) return true;
        return false;
    }

    private final class Batch {
        final int mesh,faces,flags;
        FloatBuffer data=MemoryUtil.memAllocFloat(12*128);
        int previous;
        Batch(float[] vertices,boolean shadow) {
            mesh=renderer.layerMesh(LAYER_FOLIAGE,vertices,vertices.length/10);
            if (mesh==0) throw new IllegalStateException(renderer.lastError());
            flags=shadow?INSTANCES_SHADOW:0;
            faces=vertices.length/30;
        }
        void add(Plant p) {
            if (data.remaining()<12) data=MemoryUtil.memRealloc(data,data.capacity()*2);
            float give=switch (p.kind) {
                case RAILROAD_VINE -> .34f;
                case KOA, CARIBBEAN_PINE -> .63f;
                case SEA_GRAPE, SABAL, SILVER_THATCH -> .81f;
                case SEA_OATS, BUNCHGRASS -> 1.14f;
                default -> 1f;
            };
            data.put(p.x).put(p.y).put(p.z).put(p.size).put(p.turn).put(p.tint).put(p.phase).put(give)
                    .put(1).put(0).put(0).put(p.kind.range);
        }
        void upload() {
            int n=data.position()/12;
            if (n==0 && previous==0) return;
            if (!renderer.instances(mesh,data.flip(),n,flags)) throw new IllegalStateException(renderer.lastError());
            previous=n;
            data.clear();
            triangles+=n*faces;
            uploads++;
            transferred+=n*48L;
        }
    }

    private void stage(List<Plant> plants,float x,float y,float z) {
        for (Plant p:plants) {
            float dx=p.x-x,dy=p.y-y,dz=p.z-z;
            float d2=dx*dx+dy*dy+dz*dz;
            if (d2>p.kind.range*p.kind.range) continue;
            int level=p.kind.tree() ? (d2<48*48 ? 0 : d2<225*225 ? 1 : 2) : (d2<21*21 ? 0 : 1);
            batches[p.kind.ordinal()*3+level].add(p);
        }
    }

    void prepare(float x,float y,float z) {
        uploads=0;
        transferred=0;
        if (Math.abs(x-lastX)+Math.abs(y-lastY)+Math.abs(z-lastZ)<5) return;
        lastX=x; lastY=y; lastZ=z;
        triangles=0;
        for (int i=0;i<plots.length;i++) {
            Plot plot=plots[i];
            float dx=map.terrain.x0+(i%columns+.5f)*TILE-x;
            float dz=map.terrain.z0+(i/columns+.5f)*TILE-z;
            float d2=dx*dx+dz*dz;
            if (d2<1230*1230 && y<1600) stage(plot.trees,x,y,z);
            if (d2<185*185 && Math.abs(y-map.terrain.height(x+dx,z+dz))<208) {
                if (plot.herbs==null) grow(i,false);
                stage(plot.herbs,x,y,z);
            } else plot.herbs=null;
        }
        for (Batch b:batches) if (b!=null) b.upload();
    }

    @Override public void close() {
        map.clearStems();
        for (Batch b:batches) if (b!=null) {
            renderer.release(RES_MESH,b.mesh);
            MemoryUtil.memFree(b.data);
        }
    }
}
