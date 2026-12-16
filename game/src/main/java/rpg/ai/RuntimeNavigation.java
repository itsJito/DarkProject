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
    private final Map<Integer,Chunk> chunks = new HashMap<>();
    private final Map<Integer,Portals> portals = new HashMap<>();
    private final Map<Long,Door> doors = new HashMap<>();
    public long searches, expansions, rebuiltChunks, failures, regionExpansions;
    /** A chunk's standable cells, the zone (its seed cell) each belongs to, and each zone's cells (0.4.0: primitive tables). */
    private record Chunk(long version, IntTable surfaces, IntTable regions, Map<Integer,int[]> members) {}
    private record Visit(int cell, float cost, float estimate) {}
    private record Portals(Chunk owner, long west, long east, long north, long south,
                           Map<Integer,List<Integer>> walk, Map<Integer,List<Integer>> climb) {}
    private static final int[][] DIR = {{1,0},{-1,0},{0,1},{0,-1}};
    public RuntimeNavigation(Voxels vox) { this.vox=vox; }
    /**
     * (0.3.9, optimisation: the stutter) every chunk's surfaces, zones and exits built up front, as the world is made: they
     * were built the first time anyone planned a way through a chunk - in a fight, a chase, a search - and that frame paid
     * for it (tens of milliseconds). Later edits rebuild only the chunk they touch.
     */
    /** (0.4.1) The routing graph built up front about a point (the spawn) - the first routes there no longer build it mid-play. */
    public void warmAround(float cx, float cz, int radius) {
        for (int x = Math.max(0, ((int) cx - radius) / 16 * 16); x < Math.min(vox.sizeX(), (int) cx + radius); x += 16)
            for (int z = Math.max(0, ((int) cz - radius) / 16 * 16); z < Math.min(vox.sizeZ(), (int) cz + radius); z += 16) {
                Chunk c = chunk(x, z);
                for (int zone : c.members().keySet()) { exits(zone, false); exits(zone, true); }
            }
    }
    public void warm() {
        for (int x = 0; x < vox.sizeX(); x += 16) for (int z = 0; z < vox.sizeZ(); z += 16) {
            Chunk c = chunk(x, z);
            for (int zone : c.members().keySet()) { exits(zone, false); exits(zone, true); }
        }
    }
    // (0.4.0) eleven bits each for x and z (the large map is 1,072 a side), nine for y; the top bit marks a handle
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
        int cx=x>>4,cz=z>>4,id=cx<<16|cz;
        long version=vox.chunkVersion(x,z);Chunk old=chunks.get(id);
        if(old!=null && old.version==version)return old;
        // (0.3.9, optimisation: the stutter) each column read once into an array and judged from it: every cell used to be
        // tested with half a dozen lookups of its own (a chunk's rebuild was the long frames of a fight or a search).
        // (0.4.0) only up to the column's top, the cells in a primitive table, and leaves never a floor: a tree's crown is
        // solid to a body but no ground to walk (the large map's woods split every chunk into dozens of zones on their tops)
        int sy=vox.sizeY();int[] col=new int[sy];boolean[] solidAt=new boolean[sy];
        int[] found=new int[256];int count=0;
        for(int bx=Math.max(1,cx*16);bx<Math.min(vox.sizeX()-1,cx*16+16);bx++)
            for(int bz=Math.max(1,cz*16);bz<Math.min(vox.sizeZ()-1,cz*16+16);bz++) {
                int top=sy-1;while(top>0 && vox.block(bx,top,bz)==0)top--;
                int lim=Math.min(sy-3,top+2);
                for(int by=0;by<=Math.min(sy-1,lim+2);by++){int b=vox.block(bx,by,bz);col[by]=b;solidAt[by]=(PHYSICS[b].flags & astratto.bridge.AstrattoNative.BLOCK_SOLID)!=0;}
                for(int by=1;by<=lim;by++) {
                    // (0.4.0) no floor on what is seen through: furniture, fences, hedges, a tree's leaves (the engine's own rule)
                    boolean under=solidAt[by-1] && (PHYSICS[col[by-1]].flags & astratto.bridge.AstrattoNative.BLOCK_CUTOUT)==0 || Blocks.ladder(col[by]) || Blocks.ladder(col[by-1]);
                    if(!under)continue;
                    if(passIn(col,solidAt,by) && passIn(col,solidAt,by+1)){
                        if(count==found.length)found=Arrays.copyOf(found,count*2);
                        found[count++]=key(bx,by,bz);
                    }
                }
            }
        IntTable cells=new IntTable(count);for(int k=0;k<count;k++)cells.add(found[k]);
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
        var result=new Chunk(version,cells,regions,members);chunks.put(id,result);rebuiltChunks++;return result;
    }
    /** pass(), from a column already read. */
    private static boolean passIn(int[] col,boolean[] solidAt,int y){
        int b=col[y];
        return (b==Blocks.DOOR || b==Blocks.LOCKED_DOOR || !solidAt[y]) && b!=Blocks.EMBERS && (b!=Blocks.WATER || y+1>=col.length || col[y+1]!=Blocks.WATER);
    }
    private boolean portal(int c){int b=vox.block(x(c),y(c),z(c));return b==Blocks.DOOR || b==Blocks.LOCKED_DOOR || ladder(x(c),y(c),z(c)) || ladder(x(c),y(c)-1,z(c));}
    private int region(int c){return chunk(x(c),z(c)).regions.get(c,-1);}
    private int[] neighbours(int c,boolean climb){
        return neighbours(c,climb,false);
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
                // (0.3.9) from the chunks' own cells (built once), not every neighbour tested afresh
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
     * (0.4.0, optimisation: the large map) the most zones one corridor search may open before it gives the trip up as out of
     * reach: on the test map a search never came near it; across 4,489 chunks an unreachable goal searched (and built) the
     * whole world in one frame - thirteen seconds once, in a fight looking for high ground.
     */
    private static final int CORRIDOR_ZONES = rpg.Tuning.i("nav.corridorZones", 1200), CORRIDOR_MARGIN = rpg.Tuning.i("nav.corridorMargin", 64), CORRIDOR_MIN_MARGIN = rpg.Tuning.i("nav.corridorMinMargin", 20);
    /**
     * (0.4.4, gamefixes: improved NPC pathfinding) the corridor about a trip's ends, close first; if no way is found that
     * close, once more with the full margin - the only stair up a palace can stand across its court from both ends of a
     * short trip (the people upstairs could not be reached from below it, though the way was there).
     */
    private Set<Integer> corridor(int start,int goal,Predicate<Door> permission,boolean climb,RouteBook book,double now){
        int trip=Math.max(Math.abs(x(start)-x(goal)),Math.abs(z(start)-z(goal))),margin=Math.max(CORRIDOR_MIN_MARGIN,Math.min(CORRIDOR_MARGIN,trip));
        Set<Integer> found=corridor(start,goal,permission,climb,book,now,margin);
        if(found==null && margin<CORRIDOR_MARGIN)found=corridor(start,goal,permission,climb,book,now,CORRIDOR_MARGIN);
        return found;
    }
    private Set<Integer> corridor(int start,int goal,Predicate<Door> permission,boolean climb,RouteBook book,double now,int margin){
        int from=region(start),to=region(goal),opened=0;
        // the search keeps to a box about the two ends (a way that wanders more than four chunks wide of the straight line
        // is not a way anyone takes, and an unreachable goal is given up without building the world round it)
        // (0.4.3, gamefixes: the stutter after loading in - a mugger's three-metre stroll mapped a box of chunks 128 cells
        // across, 190 ms) the box's margin grows with the trip: a short way is looked for close about its ends
        int bx0=Math.min(x(start),x(goal))-margin,bx1=Math.max(x(start),x(goal))+margin,bz0=Math.min(z(start),z(goal))-margin,bz1=Math.max(z(start),z(goal))+margin;Map<Integer,Integer> previous=new HashMap<>();Map<Integer,Float> costs=new HashMap<>();
        var queue=new PriorityQueue<Visit>(Comparator.comparingDouble(Visit::estimate).thenComparingInt(Visit::cell));
        costs.put(from,0f);queue.add(new Visit(from,0,0));
        while(!queue.isEmpty()){
            var visit=queue.remove();int zone=visit.cell;if(visit.cost>costs.getOrDefault(zone,Float.MAX_VALUE))continue;
            regionExpansions++;
            if(++opened>CORRIDOR_ZONES)return null;
            if(zone==to){Set<Integer> result=new HashSet<>();for(int c=to;;c=previous.get(c)){result.add(c);if(c==from)break;}return result;}
            for(int next:exits(zone,climb)){
                if(x(next)<bx0 || x(next)>bx1 || z(next)<bz0 || z(next)>bz1)continue;
                if(!allowed(x(next),z(next),permission))continue;int other=region(next);if(other<0 || other==zone)continue;
                float price=visit.cost+1+(book==null?0:book.penalty(x(next)+.5f,y(next),z(next)+.5f,now));
                if(price>=costs.getOrDefault(other,Float.MAX_VALUE))continue;
                costs.put(other,price);previous.put(other,zone);queue.add(new Visit(other,price,price+regionEstimate(other,to)));
            }
        }return null;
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
        // (0.4.6) a drop is stepped off at the body's own height: head room there first (the engine's search agrees)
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
     * (0.4.0, optimisation: the hitches of a crowd planning at once) the work route searches may do in one tick (cells
     * opened, a zone counting as twenty cells): once it is spent, those still wanting a route wait the tick out (they
     * stand a moment) instead of every search landing in the same frame. Counted in work, not time, so a run is the
     * same on any machine. Tuning "nav.routeBudget".
     */
    private static final long ROUTE_BUDGET = rpg.Tuning.i("nav.routeBudget", 60_000);
    private long budgetTick = -1, spentWork, workAt;
    private long work() { return expansions + regionExpansions * 20 + rebuiltChunks * 400; }
    public boolean mayRoute(long tick) { if (tick != budgetTick) { budgetTick = tick; spentWork = 0; } workAt = work(); return spentWork < ROUTE_BUDGET; }
    /** The search just made charged to this tick. */
    public void spent(long tick) { if (tick != budgetTick) { budgetTick = tick; spentWork = 0; } spentWork += work() - workAt; }
    /** (0.5.2, diagnosis) The cells a walker reaches from a point, up to a count ({x, y, z} each), by the same steps a route takes. */
    public java.util.List<int[]> reach(float sx,float sy,float sz,int most){
        java.util.List<int[]> out=new java.util.ArrayList<>();
        int start=key((int)Math.floor(sx),Math.round(sy),(int)Math.floor(sz));
        if(!exists(x(start),y(start),z(start)))return out;
        java.util.ArrayDeque<Integer> q=new java.util.ArrayDeque<>();java.util.Set<Integer> seen=new java.util.HashSet<>();
        q.add(start);seen.add(start);
        while(!q.isEmpty() && out.size()<most){int c=q.poll();out.add(new int[]{x(c),y(c),z(c)});for(int n:neighbours(c,true))if(n>=0 && seen.add(n))q.add(n);}
        return out;
    }
    /** null means no verified route, never a successful empty/partial path. */
    public int[] route(float sx,float sy,float sz,float tx,float ty,float tz,Predicate<Door> permission,boolean climb,long person,RouteBook book,double now) {
        return route(sx,sy,sz,tx,ty,tz,permission,climb,person,book,now,false);
    }
    /**
     * (0.4.6) fine: the whole way cell by cell, near or not, its turns and changes of level its legs - for a body whose
     * own steering could not find the short way (the trip handed over whole as one leg left it standing).
     */
    public int[] route(float sx,float sy,float sz,float tx,float ty,float tz,Predicate<Door> permission,boolean climb,long person,RouteBook book,double now,boolean fine) {
        searches++;
        int start=key((int)Math.floor(sx),Math.round(sy),(int)Math.floor(sz));
        int goal=key((int)Math.floor(tx),Math.round(ty),(int)Math.floor(tz));
        if(!exists(x(start),y(start),z(start))){
            float supported=standY(sx,sy,sz);
            if(Float.isFinite(supported) && Math.abs(supported-sy)<1.2f)start=key((int)Math.floor(sx),Math.round(supported),(int)Math.floor(sz));
        }
        if(!exists(x(start),y(start),z(start)) || !exists(x(goal),y(goal),z(goal))) {failures++;return null;}
        if(!fine && Math.abs(ty-sy)<.1f && Math.hypot(tx-sx,tz-sz)<22 && validLeg(sx,sy,sz,tx,ty,tz,permission) && (climb || !ladder(x(goal),y(goal),z(goal))))return new int[]{handle(goal)};
        Set<Integer> corridor=corridor(start,goal,permission,climb,book,now);if(corridor==null){failures++;return null;}
        // Nearby trips need no extra stopping points beside swinging door leaves.
        // Region connectivity still validates permissions and ladder capability first.
        // (0.4.6) a near trip to another level (up a terrace, a storey) is not handed over whole: the body's own steering
        // crept round such a climb for minutes; its turns and climbs are legs as a far trip's are
        // (gamefixes: NPCs stood around - the police walked into their own office wall twice on every trip to the lockers
        // round it before the way was planned) handed over whole only where nothing but a door stands in the straight way
        if(!fine && Math.hypot(tx-sx,tz-sz)<22 && Math.abs(ty-sy)<1.5f && (Math.abs(ty-sy)>=.1f || validLeg(sx,sy,sz,tx,ty,tz,d->true)))return new int[]{handle(goal)};
        Map<Integer,Float> cost=new HashMap<>();Map<Integer,Integer> parent=new HashMap<>();
        var queue=new PriorityQueue<Visit>(Comparator.comparingDouble(Visit::estimate).thenComparingInt(Visit::cell));
        cost.put(start,0f);queue.add(new Visit(start,0,estimate(start,goal)));
        boolean reached=false;
        while(!queue.isEmpty()) {
            Visit at=queue.remove();if(at.cost>cost.getOrDefault(at.cell,Float.MAX_VALUE))continue;
            expansions++;if(at.cell==goal){reached=true;break;}
            int x=x(at.cell),y=y(at.cell),z=z(at.cell);
            int[] next=neighbours(at.cell,climb);
            for(int cell:next) {
                if(cell<0 || !corridor.contains(region(cell)) || !allowed(x(cell),z(cell),permission))continue;
                // Stable small personal costs spread equivalent routes without random replanning.
                float noise=((Integer.rotateLeft(cell,13)^(int)person)*0x9e3779b9>>>24)/255f*.08f;
                float rise=Math.max(0,y(cell)-y),extra=rise*(Blocks.stairs(vox.block(x(cell),y(cell)-1,z(cell)))?.6f:7f);
                if(x(cell)==x && z(cell)==z)extra=.5f;
                float value=at.cost+1+extra+noise+(book==null?0:book.penalty(x(cell)+.5f,y(cell),z(cell)+.5f,now));
                if(value>=cost.getOrDefault(cell,Float.MAX_VALUE))continue;
                cost.put(cell,value);parent.put(cell,at.cell);queue.add(new Visit(cell,value,value+estimate(cell,goal)));
            }
        }
        if(!reached){failures++;return null;}
        List<Integer> cells=new ArrayList<>();for(int c=goal;c!=start;c=parent.get(c))cells.add(c);Collections.reverse(cells);
        List<Integer> portals=new ArrayList<>();int prior=start,last=start;
        for(int i=0;i<cells.size();i++) {
            int c=cells.get(i),next=i+1<cells.size()?cells.get(i+1):c;
            boolean turn=x(c)-x(prior)!=x(next)-x(c) || z(c)-z(prior)!=z(next)-z(c);
            boolean boundary=x(c)/16!=x(prior)/16 || z(c)/16!=z(prior)/16;
            if(turn || boundary || y(c)!=y(prior) || estimate(last,c)>=(fine?3:8) || i==cells.size()-1){portals.add(handle(c));last=c;}
            prior=c;
        }
        return portals.stream().mapToInt(Integer::intValue).toArray();
    }
}
