package rpg.ai;

import java.util.*;
import java.util.function.Predicate;
import rpg.objects.Door;
import rpg.world.*;

/** Runtime surface graph. Chunks own their cells; crossing a chunk boundary is a portal.
 * The graph is independent of authored roads and retains each storey's actual height.
 * Only edited chunks are rebuilt. Short native legs execute the verified coarse route. */
public final class RuntimeNavigation {
    private final Voxels vox;
    private static final astratto.bridge.NativeEngine.BlockDef[] PHYSICS=Blocks.engineDefs();
    private boolean solid(int x,int y,int z){return (PHYSICS[vox.block(x,y,z)].flags & astratto.bridge.AstrattoNative.BLOCK_SOLID)!=0;}
    public float standY(float x,float near,float z){
        int bx=(int)Math.floor(x),bz=(int)Math.floor(z),mid=(int)Math.floor(near);
        for(int d=0;d<=12;d++)for(int y:new int[]{mid-d,mid+d})if(surface(bx,y,bz))return y;
        return Float.NaN;
    }
    private Chunk[] chunks = {}; private int chunksDeep;   // by index: every step of every route looks its block up several times over
    private final Map<Integer,Portals> portals = new HashMap<>();
    private final Map<Long,Door> doors = new HashMap<>();
    public long searches, expansions, rebuiltChunks, failures, regionExpansions;
    /** A chunk's standable cells, the zone (its seed cell) each belongs to, and each zone's cells (0.4.0: primitive tables). */
    private record Chunk(long version, IntTable surfaces, IntTable regions, Map<Integer,int[]> members, Map<Integer,Float> tarmac, int[][] steps) {}
    private record Visit(int cell, float cost, float estimate) {}
    private record Portals(Chunk owner, long west, long east, long north, long south,
                           Map<Integer,List<Integer>> walk, Map<Integer,List<Integer>> climb) {}
    private static final int[][] DIR = {{1,0},{-1,0},{0,1},{0,-1}};
    public RuntimeNavigation(Voxels vox) { this.vox=vox; }
    /**
     * every chunk's surfaces, zones and exits built up front, as the world is made: they
     * were built the first time anyone planned a way through a chunk - in a fight, a chase, a search - and that frame paid
     * for it (tens of milliseconds). Later edits rebuild only the chunk they touch.
     */
    /** The routing graph built up front about a point (the spawn) - the first routes there no longer build it mid-play. */
    public void warmAround(float cx, float cz, int radius) {
        for (int x = Math.max(0, ((int) cx - radius) / 16 * 16); x < Math.min(vox.sizeX(), (int) cx + radius); x += 16)
            for (int z = Math.max(0, ((int) cz - radius) / 16 * 16); z < Math.min(vox.sizeZ(), (int) cz + radius); z += 16) {
                Chunk c = chunk(x, z);
                for (int zone : c.members().keySet()) { exits(zone, false); exits(zone, true); }
            }
    }
    private int[] warmOrder; private int warmAt, warmFrames; private boolean warmExits; private long warmNs, warmWorst;
    /**
     * Hoodie: the rest of the town, one block a frame, nearest first. Whoever walked into a block first used to pay for it, and
     * so did you: 40 to 120 ms, mid-stride. First every block's floor, then the ways between them; after that it only looks for edits.
     */
    public void warmStep(float px, float pz) {
        int nx = (vox.sizeX() + 15) / 16, nz = (vox.sizeZ() + 15) / 16;
        if (warmOrder == null) {
            warmOrder = java.util.stream.IntStream.range(0, nx * nz).boxed().sorted(Comparator.comparingDouble(i -> Math.hypot(i / nz * 16 + 8 - px, i % nz * 16 + 8 - pz))).mapToInt(i -> i).toArray();
        }
        long t = System.nanoTime(), before = rebuiltChunks; boolean built = false;
        for (int k = 0; k < 24 && !built; k++) {
            int i = warmOrder[warmAt], x = i / nz * 16, z = i % nz * 16, id = (x >> 4) << 16 | (z >> 4);
            Chunk c = chunk(x, z); built = rebuiltChunks != before;
            if (warmExits && !c.members().isEmpty()) { Portals old = portals.get(id); exits(c.members().keySet().iterator().next(), false); built |= portals.get(id) != old; }
            if (++warmAt == warmOrder.length) {
                warmAt = 0;
                if (warmExits && warmFrames >= 0) { if (rpg.Rpg.PROF) System.out.printf("[Nav] the route map's done: %d blocks, %.0f ms over %d frames, worst %.1f ms%n", warmOrder.length, warmNs / 1e6, warmFrames, warmWorst / 1e6); warmFrames = -1; }
                warmExits = true; break;
            }
        }
        t = System.nanoTime() - t; if (warmFrames >= 0) { warmFrames++; warmNs += t; warmWorst = Math.max(warmWorst, t); }
    }
    public void warm() {
        for (int x = 0; x < vox.sizeX(); x += 16) for (int z = 0; z < vox.sizeZ(); z += 16) {
            Chunk c = chunk(x, z);
            for (int zone : c.members().keySet()) { exits(zone, false); exits(zone, true); }
        }
    }
    // eleven bits each for x and z (the large map is 1,072 a side), nine for y; the top bit marks a handle
    public static int key(int x,int y,int z) { return x | z<<11 | y<<22; }
    public static int x(int k) { return k&2047; }
    public static int y(int k) { return (k>>>22)&511; }
    public static int z(int k) { return (k>>>11)&2047; }
    /** Stable coordinate handles, unlike transient designer waypoint indices. */
    public static int handle(int cell) { return cell|Integer.MIN_VALUE; }
    public static float[] point(int handle) { return new float[]{x(handle)+.5f,z(handle)+.5f,y(handle)}; }
    public void doors(List<Door> values) {
        doors.clear();for(var d:values)for(int[] c:d.cells)doors.put(((long)c[0]<<32)|(c[1]&0xffffffffL),d);
    }
    private boolean pass(int x,int y,int z) {
        int b=vox.block(x,y,z);
        return (b==Blocks.DOOR || b==Blocks.LOCKED_DOOR || !solid(x,y,z)) && b!=Blocks.EMBERS && (b!=Blocks.WATER || vox.block(x,y+1,z)!=Blocks.WATER);
    }
    private boolean surface(int x,int y,int z) {
        return x>0 && z>0 && x<vox.sizeX()-1 && z<vox.sizeZ()-1 && y>0 && y<vox.sizeY()-2
            && pass(x,y,z) && pass(x,y+1,z) && (solid(x,y-1,z) && (PHYSICS[vox.block(x,y-1,z)].flags & astratto.bridge.AstrattoNative.BLOCK_CUTOUT)==0 || ladder(x,y,z) || ladder(x,y-1,z));
    }
    private boolean ladder(int x,int y,int z) { return Blocks.ladder(vox.block(x,y,z)); }
    private Chunk chunk(int x,int z) {
        int cx=x>>4,cz=z>>4;
        if(chunks.length==0){chunksDeep=(vox.sizeZ()>>4)+2;chunks=new Chunk[((vox.sizeX()>>4)+2)*chunksDeep];}
        int slot=cx*chunksDeep+cz;long version=vox.chunkVersion(x,z);Chunk old=chunks[slot];
        if(old!=null && old.version==version)return old;
        // each column read once into an array and judged from it: every cell used to be
        // tested with half a dozen lookups of its own (a chunk's rebuild was the long frames of a fight or a search).
        // only up to the column's top, the cells in a primitive table, and leaves never a floor: a tree's crown is
        // solid to a body but no ground to walk (the large map's woods split every chunk into dozens of zones on their tops)
        int sy=vox.sizeY();int[] col=new int[sy];boolean[] solidAt=new boolean[sy];
        int[] found=new int[256];int count=0;
        for(int bx=Math.max(1,cx*16);bx<Math.min(vox.sizeX()-1,cx*16+16);bx++)
            for(int bz=Math.max(1,cz*16);bz<Math.min(vox.sizeZ()-1,cz*16+16);bz++) {
                int top=sy-1;while(top>0 && vox.block(bx,top,bz)==0)top--;
                int lim=Math.min(sy-3,top+2);
                for(int by=0;by<=Math.min(sy-1,lim+2);by++){int b=vox.block(bx,by,bz);col[by]=b;solidAt[by]=(PHYSICS[b].flags & astratto.bridge.AstrattoNative.BLOCK_SOLID)!=0;}
                for(int by=1;by<=lim;by++) {
                    // no floor on what is seen through: furniture, fences, hedges, a tree's leaves (the engine's own rule)
                    boolean under=solidAt[by-1] && (PHYSICS[col[by-1]].flags & astratto.bridge.AstrattoNative.BLOCK_CUTOUT)==0 || Blocks.ladder(col[by]) || Blocks.ladder(col[by-1]);
                    if(!under)continue;
                    if(passIn(col,solidAt,by) && passIn(col,solidAt,by+1)){
                        if(count==found.length)found=Arrays.copyOf(found,count*2);
                        found[count++]=key(bx,by,bz);
                    }
                }
            }
        IntTable cells=new IntTable(count);for(int k=0;k<count;k++)cells.put(found[k],k);
        IntTable regions=new IntTable(count);Map<Integer,int[]> members=new HashMap<>();
        // A doorway, ladder or height transition is a portal; ordinary connected floor is a zone.
        int[] sorted=Arrays.copyOf(found,count);Arrays.sort(sorted);
        int[] queue=new int[Math.max(1,count)];
        for(int seed:sorted)if(regions.get(seed,IntTable.EMPTY)==IntTable.EMPTY){
            int head=0,tail=0;queue[tail++]=seed;regions.put(seed,seed);
            while(head<tail){
                int c=queue[head++];
                if(portal(c))continue;
                for(int[] d:DIR){int n=key(x(c)+d[0],y(c),z(c)+d[1]);
                    if(cells.contains(n) && regions.get(n,IntTable.EMPTY)==IntTable.EMPTY && !portal(n)){regions.put(n,seed);queue[tail++]=n;}
                }
            }members.put(seed,Arrays.copyOf(queue,tail));
        }
        // how much of each zone is road: a chunk that's all road has to look worse than the one next door with the pavement in it
        Map<Integer,Float> tarmac=new HashMap<>();
        for(var m:members.entrySet()){int on=0;for(int c:m.getValue())if(roadAt(x(c),y(c),z(c)))on++;if(on>0)tarmac.put(m.getKey(),on/(float)m.getValue().length);}
        var result=new Chunk(version,cells,regions,members,tarmac,new int[2][]);chunks[slot]=result;rebuiltChunks++;return result;
    }
    /** pass(), from a column already read. */
    private static boolean passIn(int[] col,boolean[] solidAt,int y){
        int b=col[y];
        return (b==Blocks.DOOR || b==Blocks.LOCKED_DOOR || !solidAt[y]) && b!=Blocks.EMBERS && (b!=Blocks.WATER || y+1>=col.length || col[y+1]!=Blocks.WATER);
    }
    private boolean portal(int c){int b=vox.block(x(c),y(c),z(c));return b==Blocks.DOOR || b==Blocks.LOCKED_DOOR || ladder(x(c),y(c),z(c)) || ladder(x(c),y(c)-1,z(c));}
    private int region(int c){return chunk(x(c),z(c)).regions.get(c,-1);}
    private static final int NOT_YET=-2;
    /** Every remembered step against a fresh one: {cells looked at, how many were wrong}. */
    public int[] auditSteps() {
        int seen=0,wrong=0;
        for(Chunk k:chunks.clone())if(k!=null)for(int[] zone:k.members().values())for(int c:zone){seen++;for(boolean climb:new boolean[]{false,true})if(!Arrays.equals(neighbours(c,climb),neighbours(c,climb,false)))wrong++;}
        return new int[]{seen,wrong};
    }
    private int[] neighbours(int c,boolean climb){
        // Hoodie: the same floor has the same ways off it for everybody. Worked out once a cell; the rim looks next door, so it asks every time
        int bx=x(c)&15,bz=z(c)&15;if(bx==0 || bx==15 || bz==0 || bz==15)return neighbours(c,climb,false);
        Chunk k=chunk(x(c),z(c));int i=k.surfaces.get(c,-1);if(i<0)return neighbours(c,climb,false);
        int[] all=k.steps[climb?1:0];if(all==null){all=k.steps[climb?1:0]=new int[k.surfaces.size()*6];Arrays.fill(all,NOT_YET);}
        if(all[i*6]==NOT_YET)System.arraycopy(neighbours(c,climb,false),0,all,i*6,6);
        return Arrays.copyOfRange(all,i*6,i*6+6);
    }
    private int[] neighbours(int c,boolean climb,boolean raw){
        int x=x(c),y=y(c),z=z(c);int[] out=new int[6];Arrays.fill(out,-1);
        for(int i=0;i<4;i++)out[i]=step(x+DIR[i][0],y,z+DIR[i][1],climb,raw);
        if(climb && ladder(x,y,z) && (raw?surface(x,y+1,z):exists(x,y+1,z)))out[4]=key(x,y+1,z);
        if(climb && ladder(x,y-1,z) && (raw?surface(x,y-1,z):exists(x,y-1,z)))out[5]=key(x,y-1,z);
        return out;
    }
    /** Cache only exits, rather than rescanning every floor cell on every resident's trip.
     * Neighbour versions matter: an edit across a chunk edge can add or remove a portal. */
    private List<Integer> exits(int zone,boolean climb) {
        int x=x(zone),z=z(zone),id=(x>>4)<<16|(z>>4);
        Chunk owner=chunk(x,z);Portals old=portals.get(id);
        long west=vox.chunkVersion(x-16,z),east=vox.chunkVersion(x+16,z),north=vox.chunkVersion(x,z-16),south=vox.chunkVersion(x,z+16);
        if(old==null || old.owner!=owner || old.west!=west || old.east!=east || old.north!=north || old.south!=south) {
            Map<Integer,List<Integer>> walk=new HashMap<>(),ladder=new HashMap<>();
            for(var area:owner.members.entrySet())for(boolean capability:new boolean[]{false,true}) {
                Set<Integer> destinations=new TreeSet<>();
                // from the chunks' own cells (built once), not every neighbour tested afresh
                for(int c:area.getValue())for(int next:neighbours(c,capability,false))
                    if(next>=0 && owner.regions.get(next,-1)!=area.getKey().intValue())destinations.add(next);
                (capability?ladder:walk).put(area.getKey(),List.copyOf(destinations));
            }
            old=new Portals(owner,west,east,north,south,walk,ladder);portals.put(id,old);
        }
        return (climb?old.climb:old.walk).getOrDefault(zone,List.of());
    }
    private static int regionEstimate(int from,int to) {
        return Math.abs((x(from)>>4)-(x(to)>>4))+Math.abs((z(from)>>4)-(z(to)>>4));
    }
    /**
     * the most zones one corridor search may open before it gives the trip up as out of
     * reach: on the test map a search never came near it; across 4,489 chunks an unreachable goal searched (and built) the
     * whole world in one frame - thirteen seconds once, in a fight looking for high ground.
     */
    private static final int CORRIDOR_ZONES = rpg.Tuning.i("nav.corridorZones", 1200), CORRIDOR_MARGIN = rpg.Tuning.i("nav.corridorMargin", 64), CORRIDOR_MIN_MARGIN = rpg.Tuning.i("nav.corridorMinMargin", 20);
    /** Hoodie: which blocks to go through, a few at a time: close about the two ends first, then wider (the only stair up a palace can be right across its court). {@code found} is null if there's no way. */
    /**
     * Hoodie: rooms by the metre. It used to count rooms, and a door is a room of its own here: through the next door cost more than
     * once round the whole bloody building. 300 walks: 19 shorter, none longer.
     */
    public static boolean metres = rpg.Tuning.i("nav.corridorMetres", 1) != 0;
    private final class Corridor {
        final int start,goal,from,to;final Predicate<Door> permission;final boolean climb;final RouteBook book;final double now;int margin,opened;boolean over;Set<Integer> found;
        int bx0,bx1,bz0,bz1;Map<Integer,Integer> previous,entry;Map<Integer,Float> costs;PriorityQueue<Visit> queue;final boolean paced=metres;
        Corridor(int start,int goal,Predicate<Door> permission,boolean climb,RouteBook book,double now,int margin){this.start=start;this.goal=goal;this.permission=permission;this.climb=climb;this.book=book;this.now=now;from=region(start);to=region(goal);begin(margin);}
        void begin(int margin){
            this.margin=margin;opened=0;
            // the search keeps to a box about the two ends (a way that wanders more than four chunks wide of the straight line
            // is not a way anyone takes, and an unreachable goal is given up without building the world round it)
            // (0.4.3, gamefixes: the stutter after loading in - a mugger's three-metre stroll mapped a box of chunks 128 cells
            // across, 190 ms) the box's margin grows with the trip: a short way is looked for close about its ends
            bx0=Math.min(x(start),x(goal))-margin;bx1=Math.max(x(start),x(goal))+margin;bz0=Math.min(z(start),z(goal))-margin;bz1=Math.max(z(start),z(goal))+margin;
            previous=new HashMap<>();costs=new HashMap<>();queue=new PriorityQueue<>(Comparator.comparingDouble(Visit::estimate).thenComparingInt(Visit::cell));
            entry=new HashMap<>();entry.put(from,start);costs.put(from,0f);queue.add(new Visit(from,0,0));
        }
        /** True when it's settled, one way or the other. */
        boolean run(int most){
            for(;;){
                if(over)return true;
                if(!look(most))return false;
                if(found==null && margin<CORRIDOR_MARGIN)begin(CORRIDOR_MARGIN);else over=true;   // nothing close by: once more, wider
            }
        }
        private boolean look(int most){
            long stop=regionExpansions+most;
            while(!queue.isEmpty()){
                if(regionExpansions>=stop)return false;
                var visit=queue.remove();int zone=visit.cell;if(visit.cost>costs.getOrDefault(zone,Float.MAX_VALUE))continue;
                regionExpansions++;
                if(++opened>CORRIDOR_ZONES)return true;
                if(zone==to){Set<Integer> result=new HashSet<>();for(int c=to;;c=previous.get(c)){result.add(c);if(c==from)break;}found=result;return true;}
                for(int next:exits(zone,climb)){
                    if(x(next)<bx0 || x(next)>bx1 || z(next)<bz0 || z(next)>bz1)continue;
                    if(!allowed(x(next),z(next),permission))continue;int other=region(next);if(other<0 || other==zone)continue;
                    float price=visit.cost+(paced?(estimate(entry.get(zone),next)+(other==to?estimate(next,goal):0))/16:1)+(road>1?(road-1)*chunk(x(other),z(other)).tarmac.getOrDefault(other,0f):0)+(book==null?0:book.penalty(x(next)+.5f,y(next),z(next)+.5f,now));
                    if(price>=costs.getOrDefault(other,Float.MAX_VALUE))continue;
                    costs.put(other,price);previous.put(other,zone);entry.put(other,next);queue.add(new Visit(other,price,price+(!paced?regionEstimate(other,to):other==to?0:estimate(next,goal)/16)));
                }
            }return true;
        }
    }
    public boolean validPoint(float x,float y,float z,Predicate<Door> permission){return exists((int)Math.floor(x),Math.round(y),(int)Math.floor(z)) && allowed((int)Math.floor(x),(int)Math.floor(z),permission);}
    public boolean validLeg(float ax,float ay,float az,float bx,float by,float bz,Predicate<Door> permission){
        int steps=Math.max(1,(int)Math.ceil(Math.max(Math.hypot(bx-ax,bz-az),Math.abs(by-ay))*3));
        for(int i=0;i<=steps;i++){float t=i/(float)steps;int x=(int)Math.floor(ax+(bx-ax)*t),z=(int)Math.floor(az+(bz-az)*t),y=Math.round(ay+(by-ay)*t);
            if(!allowed(x,z,permission) || !exists(x,y,z))return false;
        }return true;
    }
    private boolean exists(int x,int y,int z) {
        return x>0 && z>0 && x<vox.sizeX()-1 && z<vox.sizeZ()-1 && y>0 && y<vox.sizeY()-2 && chunk(x,z).surfaces.contains(key(x,y,z));
    }
    private boolean allowed(int x,int z,Predicate<Door> permission) {
        Door door=doors.get(((long)x<<32)|(z&0xffffffffL));return door==null || permission.test(door);
    }
    private int step(int x,int y,int z,boolean climb,boolean raw) {
        // a drop is stepped off at the body's own height: head room there first (the engine's search agrees)
        boolean lean=!solid(x,y,z) && !solid(x,y+1,z);
        for(int dy:new int[]{0,1,-1,-2,-3}) {
            int h=y+dy;
            if(dy<0 && !lean)break;
            if((raw?surface(x,h,z):exists(x,h,z)) && (climb || !ladder(x,h,z) && !ladder(x,h-1,z)))return key(x,h,z);
            if(dy<0 && solid(x,h,z))break;
        }
        return -1;
    }
    private static float estimate(int a,int b) { return Math.abs(x(a)-x(b))+Math.abs(z(a)-z(b))+.7f*Math.abs(y(a)-y(b)); }
    /**
     * the work route searches may do in one tick (cells
     * opened, a zone counting as twenty cells): once it is spent, those still wanting a route wait the tick out (they
     * stand a moment) instead of every search landing in the same frame. Counted in work, not time, so a run is the
     * same on any machine. Tuning "nav.routeBudget".
     */
    private static final long ROUTE_BUDGET = rpg.Tuning.i("nav.routeBudget", 60_000);
    private long budgetTick = -1, spentWork, workAt;
    private long work() { return expansions + regionExpansions * 20 + rebuiltChunks * 400; }
    public boolean mayRoute(long tick) { if (tick != budgetTick) { budgetTick = tick; spentWork = 0; } workAt = work(); return spentWork < ROUTE_BUDGET; }
    /** The search just made charged to this tick. */
    public long spent(long tick) { if (tick != budgetTick) { budgetTick = tick; spentWork = 0; } long c = work() - workAt; spentWork += c; return c; }
    /** The cells a walker reaches from a point, up to a count ({x, y, z} each), by the same steps a route takes. */
    public java.util.List<int[]> reach(float sx,float sy,float sz,int most){
        java.util.List<int[]> out=new java.util.ArrayList<>();
        int start=key((int)Math.floor(sx),Math.round(sy),(int)Math.floor(sz));
        if(!exists(x(start),y(start),z(start)))return out;
        java.util.ArrayDeque<Integer> q=new java.util.ArrayDeque<>();java.util.Set<Integer> seen=new java.util.HashSet<>();
        q.add(start);seen.add(start);
        while(!q.isEmpty() && out.size()<most){int c=q.poll();out.add(new int[]{x(c),y(c),z(c)});for(int n:neighbours(c,true))if(n>=0 && seen.add(n))q.add(n);}
        return out;
    }
    /**
     * Howard: what a step on the road costs against one on the pavement (ours, not the design's). A preference: nobody
     * goes sixty metres round to cross an empty street. Whoever's asking sets road first, and puts it back to 1.
     */
    public static final float ROAD = rpg.Tuning.f("nav.road", 3f);
    /** A road's width. Already stood in it, or only nipping across: no fuss made. */
    private static final int ACROSS = 12, OFF_IT = 8;
    public float road = 1;
    public boolean roadAt(int x,int y,int z){int b=vox.block(x,y-1,z);return b==Blocks.ASPHALT || b==Blocks.LINE_X || b==Blocks.LINE_Z;}
    /** Straight there would be a stroll down the middle of the street. */
    private boolean downTheRoad(float ax,float ay,float az,float bx,float bz){
        if(road<=1)return false;
        int steps=Math.max(1,(int)Math.ceil(Math.hypot(bx-ax,bz-az))),on=0;
        for(int i=0;i<=steps;i++){float t=i/(float)steps;if(roadAt((int)Math.floor(ax+(bx-ax)*t),Math.round(ay),(int)Math.floor(az+(bz-az)*t)))on++;}
        return on>ACROSS;
    }
    /** null means no verified route, never a successful empty/partial path. */
    public int[] route(float sx,float sy,float sz,float tx,float ty,float tz,Predicate<Door> permission,boolean climb,long person,RouteBook book,double now) {
        return route(sx,sy,sz,tx,ty,tz,permission,climb,person,book,now,false);
    }
    /**
     * fine: the whole way cell by cell, near or not, its turns and changes of level its legs - for a body whose
     * own steering could not find the short way (the trip handed over whole as one leg left it standing).
     */
    public int[] route(float sx,float sy,float sz,float tx,float ty,float tz,Predicate<Door> permission,boolean climb,long person,RouteBook book,double now,boolean fine) {
        Plan p=plan(sx,sy,sz,tx,ty,tz,permission,climb,person,book,now,fine);p.run(Integer.MAX_VALUE);return p.legs;
    }
    /**
     * Hoodie: the same search, a bit at a time. One long walk used to cost everybody a 90 ms freeze; now whoever's going
     * stands and thinks for a few frames instead. {@code legs} is only worth reading once run() says true.
     */
    public final class Plan {
        public int[] legs; public boolean done;
        final int start,goal; final float ground; private boolean climb,fine,inIt; private long person; private RouteBook book; private Predicate<Door> permission; private Set<Integer> corridor;
        private IntTable cost,parent; private PriorityQueue<Visit> queue; private double now;
        private Plan(int start,int goal,float ground){this.start=start;this.goal=goal;this.ground=ground;}
        /** True when it's finished, one way or the other. */
        public boolean run(int most){
            if(!done){float was=road;road=ground;try{
                if(ahead!=null){if(!ahead.run(most==Integer.MAX_VALUE?most:Math.max(1,most/20)))return false;settle(this);if(most!=Integer.MAX_VALUE)return done;}   // the cells can wait for the next frame
                if(!done)search(this,most);
            }finally{road=was;}}return done;
        }
        private Corridor ahead;private float sx,sy,sz,tx,ty,tz;private boolean mindful;
        /** Same trip, near enough, and nobody's shoved him down the street since. */
        public boolean fits(float x,float y,float z,float tx,float ty,float tz,boolean fine){
            return fine==this.fine && Math.hypot(x(start)+.5f-x,z(start)+.5f-z)<1.6 && Math.abs(y(start)-y)<1.3 && goal==key((int)Math.floor(tx),Math.round(ty),(int)Math.floor(tz));}
    }
    public Plan plan(float sx,float sy,float sz,float tx,float ty,float tz,Predicate<Door> permission,boolean climb,long person,RouteBook book,double now,boolean fine) {
        searches++;
        int start=key((int)Math.floor(sx),Math.round(sy),(int)Math.floor(sz));
        int goal=key((int)Math.floor(tx),Math.round(ty),(int)Math.floor(tz));
        if(!exists(x(start),y(start),z(start))){
            float supported=standY(sx,sy,sz);
            if(Float.isFinite(supported) && Math.abs(supported-sy)<1.2f)start=key((int)Math.floor(sx),Math.round(supported),(int)Math.floor(sz));
        }
        Plan p=new Plan(start,goal,road);p.fine=fine;p.done=true;
        if(!exists(x(start),y(start),z(start)) || !exists(x(goal),y(goal),z(goal))) {failures++;return p;}
        if(!fine && Math.abs(ty-sy)<.1f && Math.hypot(tx-sx,tz-sz)<22 && !downTheRoad(sx,sy,sz,tx,tz) && validLeg(sx,sy,sz,tx,ty,tz,permission) && (climb || !ladder(x(goal),y(goal),z(goal)))){p.legs=new int[]{handle(goal)};return p;}
        boolean mindful=downTheRoad(sx,sy,sz,tx,tz),inIt=road>1 && roadAt(x(start),y(start),z(start));
        int trip=Math.max(Math.abs(x(start)-x(goal)),Math.abs(z(start)-z(goal)));
        p.done=false;p.climb=climb;p.inIt=inIt;p.person=person;p.book=book;p.permission=permission;p.now=now;p.mindful=mindful;p.sx=sx;p.sy=sy;p.sz=sz;p.tx=tx;p.ty=ty;p.tz=tz;
        p.ahead=new Corridor(start,goal,permission,climb,book,now,Math.max(CORRIDOR_MIN_MARGIN,Math.min(CORRIDOR_MARGIN,trip)));return p;
    }
    /** The blocks are known. Either that's all he needs, or the cells are next. */
    private void settle(Plan p) {
        p.corridor=p.ahead.found;p.ahead=null;if(p.corridor==null){failures++;p.done=true;return;}
        final float sx=p.sx,sy=p.sy,sz=p.sz,tx=p.tx,ty=p.ty,tz=p.tz;final int start=p.start,goal=p.goal;final boolean fine=p.fine,mindful=p.mindful;
        // Nearby trips need no extra stopping points beside swinging door leaves.
        // Region connectivity still validates permissions and ladder capability first.
        // a near trip to another level (up a terrace, a storey) is not handed over whole: the body's own steering
        // crept round such a climb for minutes; its turns and climbs are legs as a far trip's are
        // (gamefixes: NPCs stood around - the police walked into their own office wall twice on every trip to the lockers
        // round it before the way was planned) handed over whole only where nothing but a door stands in the straight way
        if(!fine && !mindful && Math.hypot(tx-sx,tz-sz)<22 && Math.abs(ty-sy)<1.5f && (Math.abs(ty-sy)>=.1f || validLeg(sx,sy,sz,tx,ty,tz,d->true))){p.legs=new int[]{handle(goal)};p.done=true;return;}
        p.cost=new IntTable(2048);p.parent=new IntTable(2048);
        p.queue=new PriorityQueue<Visit>(Comparator.comparingDouble(Visit::estimate).thenComparingInt(Visit::cell));
        p.cost.put(start,Float.floatToRawIntBits(0f));p.queue.add(new Visit(start,0,estimate(start,goal)));
    }
    private void search(Plan p,int most) {
        final int start=p.start,goal=p.goal,far=Float.floatToRawIntBits(Float.MAX_VALUE);IntTable cost=p.cost,parent=p.parent;var queue=p.queue;var corridor=p.corridor;var permission=p.permission;var book=p.book;
        final boolean climb=p.climb,fine=p.fine,inIt=p.inIt;final long person=p.person;final double now=p.now;
        boolean reached=false;long stop=expansions+most;
        while(!queue.isEmpty()) {
            if(expansions>=stop)return;
            Visit at=queue.remove();if(at.cost>Float.intBitsToFloat(cost.get(at.cell,far)))continue;
            expansions++;if(at.cell==goal){reached=true;break;}
            int x=x(at.cell),y=y(at.cell),z=z(at.cell);
            int[] next=neighbours(at.cell,climb);
            for(int cell:next) {
                if(cell<0 || !corridor.contains(region(cell)) || !allowed(x(cell),z(cell),permission))continue;
                // Stable small personal costs spread equivalent routes without random replanning.
                float noise=((Integer.rotateLeft(cell,13)^(int)person)*0x9e3779b9>>>24)/255f*.08f;
                float rise=Math.max(0,y(cell)-y),extra=rise*(Blocks.stairs(vox.block(x(cell),y(cell)-1,z(cell)))?.6f:7f);
                if(x(cell)==x && z(cell)==z)extra=.5f;
                if(road>1 && roadAt(x(cell),y(cell),z(cell)) && !(inIt && Math.abs(x(cell)-x(start))+Math.abs(z(cell)-z(start))<=OFF_IT))extra+=road-1;
                float value=at.cost+1+extra+noise+(book==null?0:book.penalty(x(cell)+.5f,y(cell),z(cell)+.5f,now));
                if(value>=Float.intBitsToFloat(cost.get(cell,far)))continue;
                cost.put(cell,Float.floatToRawIntBits(value));parent.put(cell,at.cell);queue.add(new Visit(cell,value,value+estimate(cell,goal)));
            }
        }
        p.done=true;if(!reached){failures++;return;}
        List<Integer> cells=new ArrayList<>();for(int c=goal;c!=start;c=parent.get(c,start))cells.add(c);Collections.reverse(cells);
        List<Integer> portals=new ArrayList<>();int prior=start,last=start;
        for(int i=0;i<cells.size();i++) {
            int c=cells.get(i),next=i+1<cells.size()?cells.get(i+1):c;
            boolean turn=x(c)-x(prior)!=x(next)-x(c) || z(c)-z(prior)!=z(next)-z(c);
            boolean boundary=x(c)/16!=x(prior)/16 || z(c)/16!=z(prior)/16;
            if(turn || boundary || y(c)!=y(prior) || estimate(last,c)>=(fine?3:8) || i==cells.size()-1){portals.add(handle(c));last=c;}
            prior=c;
        }
        p.legs=portals.stream().mapToInt(Integer::intValue).toArray();
    }
}
