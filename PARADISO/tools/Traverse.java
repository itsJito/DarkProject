package dark.paradiso;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.PriorityQueue;

/** Plan on survey vertices, then make the actual walker take every step.
 * These are off-road test walks. They say nothing about future road grades. */
final class Traverse {
    private record Visit(int cell,int steps,int score) implements Comparable<Visit> {
        public int compareTo(Visit v) {
            int diff=Integer.compare(score,v.score);
            return diff!=0 ? diff : Integer.compare(cell,v.cell);
        }
    }
    private final Island map;
    private final int stride;
    private final int[] cost,prev;
    private final int[] steps;

    Traverse(Island map) {
        this.map=map;
        stride=map.terrain.width+1;
        cost=new int[stride*(map.terrain.depth+1)];
        prev=new int[cost.length];
        steps=new int[]{1,-1,stride,-stride};
    }

    float x(int cell) { return map.terrain.x0+cell%stride; }
    float z(int cell) { return map.terrain.z0+cell/stride; }
    int cell(double x,double z) {
        return (int)Math.round(x-map.terrain.x0)+stride*(int)Math.round(z-map.terrain.z0);
    }

    int station(Island.Region region) {
        int mid=cell((region.west()+region.east())*.5,(region.north()+region.south())*.5);
        for (int r=0;r<500;r++) for (int i=-r;i<=r;i++) for (int dir:steps) {
            int q=mid+dir*r+(Math.abs(dir)==1 ? stride : 1)*i;
            float x=x(q),z=z(q),y=map.terrain.height(x,z);
            if (region.contains(x,z) && !Float.isFinite(map.water(x,z)) && y==map.ground.height(x,z)
                    && !map.trunkAt(x,y,z,1)) return q;
        }
        throw new AssertionError("No dry station in "+region.id());
    }

    boolean open(int a,int b) {
        float x=x(b),z=z(b),y=map.terrain.height(x,z);
        if (!map.coast.contains(x,z) || Math.abs(y-map.terrain.height(x(a),z(a)))>1.02f) return false;
        // Cardinal grid edges are linear between vertices. Give outcrops
        // and the player's shoulders a little extra space on both sides.
        // A pointed rock can fit between quarter-metre probes. Match the
        // walker's three collision substeps on each of the 16 ticks below.
        for (int k=0;k<48;k++) {
            float u=x+(x(a)-x)*k/48,v=z+(z(a)-z)*k/48;
            float h=map.terrain.height(u,v);
            if (map.trunkAt(u,h,v,Walker.RADIUS+.13f) || map.ground.height(u,v)>h+.001f) return false;
        }
        return true;
    }

    ArrayDeque<Integer> path(int start,int goal) {
        var queue=new PriorityQueue<Visit>();
        Arrays.fill(cost,Integer.MAX_VALUE);
        cost[start]=0;
        queue.add(new Visit(start,0,0));
        while (!queue.isEmpty()) {
            Visit v=queue.remove();
            int a=v.cell();
            if (a==goal) {
                var walk=new ArrayDeque<Integer>();
                while (a!=start) { walk.addFirst(a); a=prev[a]; }
                return walk;
            }
            if (cost[a]!=v.steps()) continue;
            cost[a]=-1;
            for (int d:steps) {
                int b=a+d, n=v.steps()+1;
                if (n>=cost[b] || !open(a,b)) continue;
                cost[b]=n;
                prev[b]=a;
                int remaining=Math.abs(b%stride-goal%stride)+Math.abs(b/stride-goal/stride);
                queue.add(new Visit(b,n,n+2*remaining));
            }
        }
        throw new AssertionError("No trail to "+x(goal)+", "+z(goal));
    }

    void run(Walker p) throws Exception {
        new IslandFlora(map,null);
        var summit=Paradiso.views().stream().filter(v->v.name().equals("summit")).findFirst().orElseThrow();
        p.place(summit);
        int start=cell(p.x,p.z),here=start,metres=0,swim=0;
        for (String id:new String[]{"RS-D1","RS-D2","RS-D3","RS-D4","VT-D1","VT-D2","VT-D3","VT-D4",
                "PC-D4","PC-D2","PC-D1","PC-D3","SU-D4","SU-D1","SU-D3","SU-D2","summit"}) {
            int goal=id.equals("summit") ? start : station(map.region(id));
            var walk=path(here,goal);
            for (int next:walk) {
                float dx=x(next)-x(here),dz=z(next)-z(here);
                for(int t=0;t<16;t++) p.move(2*dx,2*dz,false,1f/32);
                if (p.x!=x(next) || p.z!=z(next) || !Float.isFinite(p.y) || p.y<map.ground.height(p.x,p.z)+Walker.EYE-.001f)
                    throw new AssertionError("Lost contact near "+p.x+", "+p.z+" en route to "+id);
                metres++;
                if (p.swimming) swim++;
                here=next;
            }
            System.out.printf("%s E %.1f N %.1f after %d m%n",id,p.x,-p.z,metres);
        }
        System.out.println("All 16 districts from the summit and back, "+metres+" m including "+swim+" m swimming.");
    }
}
