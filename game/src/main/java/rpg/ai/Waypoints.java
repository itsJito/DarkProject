package rpg.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import rpg.world.Places;
import rpg.world.Voxels;

/**
 * Long-distance travel for NPCs: the shortest chain of test map waypoints (gates, roads, doors) from near where an NPC is
 * to near where it is going. The engine searches each leg's route itself; keeping the legs short keeps every search
 * well inside its budget, so a trip round the pond and through the town gate is walked, not given up as blocked.
 */
public final class Waypoints {
    private Waypoints() {}

    /** Remap persisted coordinates; saved books never depend on a graph's transient indices. */
    public static int index(float x,float z){for(int i=0;i<P.length;i++)if(Math.hypot(P[i][0]-x,P[i][1]-z)<.1)return i;return -1;}

    /** Trips shorter than this (m), or with a clear line, go straight. */
    public static final float DIRECT = 22f;

    private static float[][] P = dark.world.DevCity.WAYPOINTS;
    private static final List<List<Integer>> ADJ = new ArrayList<>();
    static { base(); }
    private static void base() {
        P = dark.world.DevCity.WAYPOINTS;
        ADJ.clear();
        for (int i = 0; i < P.length; i++) ADJ.add(new ArrayList<>());
        for (int[] l : dark.world.DevCity.LINKS) { ADJ.get(l[0]).add(l[1]); ADJ.get(l[1]).add(l[0]); }
    }


    public static float[] point(int i) { return i<0?RuntimeNavigation.point(i):P[i]; }
    public static int index(float x,float y,float z){return RuntimeNavigation.handle(RuntimeNavigation.key((int)Math.floor(x),Math.round(y),(int)Math.floor(z)));}





    private static final java.util.Map<Long,rpg.objects.Door> doorCells=new java.util.HashMap<>();
    private static long cell(float x,float z){return ((long)(int)Math.floor(x)<<32)|((int)Math.floor(z)&0xffffffffL);}
    private static boolean doorsAllowed(float ax,float az,float bx,float bz,java.util.function.Predicate<rpg.objects.Door> mayPass) {
        int steps=Math.max(1,(int)Math.ceil(Math.hypot(bx-ax,bz-az)/0.25));
        for(int i=0;i<=steps;i++){var door=doorCells.get(cell(ax+(bx-ax)*i/steps,az+(bz-az)*i/steps));if(door!=null && !mayPass.test(door))return false;}
        return true;
    }
    static boolean walkable(Voxels vox,float ax,float az,float bx,float bz,java.util.function.Predicate<rpg.objects.Door> mayPass) {
        return clear(vox,ax,az,bx,bz) && doorsAllowed(ax,az,bx,bz,mayPass);
    }


    /** A wall in the way; a doorway, shut or locked, is a way through (who may open it is the walker's business). */
    private static boolean blocked(Voxels vox, int x, int y, int z) {
        int b = vox.block(x, y, z);
        return vox.solid(x,y,z) && b != rpg.world.Blocks.DOOR && b != rpg.world.Blocks.LOCKED_DOOR;
    }

    /** Whether a body could walk straight along the line: nothing solid in the way, and ground underfoot all along (no pond, no pit). */
    public static boolean clear(Voxels vox, float ax, float az, float bx, float bz) {
        if (vox == null) return true;
        float d = (float) Math.hypot(bx - ax, bz - az);
        int steps = Math.max(1, (int) Math.ceil(d / 0.5f));
        for (int i = 0; i <= steps; i++) {
            int x = (int) Math.floor(ax + (bx - ax) * i / steps), z = (int) Math.floor(az + (bz - az) * i / steps);
            if (blocked(vox, x, rpg.world.Ground.cell(x, z), z) || blocked(vox, x, rpg.world.Ground.cell(x, z) + 1, z) || !vox.solid(x, rpg.world.Ground.cell(x, z) - 1, z)) return false;
        }
        return true;
    }
}
