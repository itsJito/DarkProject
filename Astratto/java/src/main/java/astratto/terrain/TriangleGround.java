package astratto.terrain;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;

/** Static walkable facets layered on a height surface. The index references the
 * actual triangles submitted for drawing, in metres, including non-grid vertices. */
public final class TriangleGround {
    private static final int SIZE = 8;
    private record Face(float x,float z,float h,float bx,float bz,float by,float cx,float cz,float cy,float determinant) {}
    private final HeightSurface base;
    private final ArrayList<Face>[] cells;
    private final int columns;
    private int count;

    @SuppressWarnings("unchecked")
    public TriangleGround(HeightSurface base) {
        this.base=base;
        columns=base.width/SIZE+1;
        cells=(ArrayList<Face>[])new ArrayList<?>[columns*(base.depth/SIZE+1)];
    }

    public int faces() { return count; }
    public void index(FloatBuffer vertices,IntBuffer indices) {
        int start=vertices.position();
        for (int i=indices.position();i<indices.limit();i+=3) {
            int a=start+indices.get(i)*10,b=start+indices.get(i+1)*10,c=start+indices.get(i+2)*10;
            float x=vertices.get(a), h=vertices.get(a+1), z=vertices.get(a+2);
            float bx=vertices.get(b)-x,bz=vertices.get(b+2)-z;
            float cx=vertices.get(c)-x,cz=vertices.get(c+2)-z;
            float det=bx*cz-cx*bz;
            if (det>=-1e-8f) continue; // underside or vertical, never a support plane
            Face f=new Face(x,z,h,bx,bz,vertices.get(b+1)-h,cx,cz,vertices.get(c+1)-h,det);
            int xmin=Math.max(0,(int)((x+Math.min(0,Math.min(bx,cx))-base.x0)/SIZE));
            int xmax=Math.min(columns-1,(int)((x+Math.max(0,Math.max(bx,cx))-base.x0)/SIZE));
            int zmin=Math.max(0,(int)((z+Math.min(0,Math.min(bz,cz))-base.z0)/SIZE));
            int zmax=Math.min(base.depth/SIZE,(int)((z+Math.max(0,Math.max(bz,cz))-base.z0)/SIZE));
            for (int j=zmin;j<=zmax;j++) for (int k=xmin;k<=xmax;k++) {
                int cell=j*columns+k;
                if (cells[cell]==null) cells[cell]=new ArrayList<>();
                cells[cell].add(f);
            }
            count++;
        }
    }

    public float height(float x,float z) {
        float h=base.height(x,z);
        if (!Float.isFinite(h)) return h;
        var bucket=cells[(int)((z-base.z0)/SIZE)*columns+(int)((x-base.x0)/SIZE)];
        if (bucket==null) return h;
        for (Face f:bucket) {
            float dx=x-f.x, dz=z-f.z;
            float u=(dx*f.cz-dz*f.cx)/f.determinant;
            if (u<0 || u>1) continue;
            float v=(dz*f.bx-dx*f.bz)/f.determinant;
            if (v>=0 && u+v<=1.000001f) h=Math.max(h,f.h+u*f.by+v*f.cy);
        }
        return h;
    }
}
