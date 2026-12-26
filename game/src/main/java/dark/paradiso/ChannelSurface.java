package dark.paradiso;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/** One ribbon for the renderer and the swimmer. Rounded collision caps used
 * to give us little invisible wading pools on the ends of the rivers. */
final class ChannelSurface {
    private static final int CELL=16;
    private final FloatBuffer verts;
    private final IntBuffer elements;
    private final int left,top,columns,rows;
    private final Entry[] faces;
    private record Entry(int a,int b,int c,Entry next) {}

    FloatBuffer vertices() { return verts.asReadOnlyBuffer(); }
    IntBuffer indices() { return elements.asReadOnlyBuffer(); }

    ChannelSurface(Island.Point[] line,float width,double[] levels,boolean canal) {
        int intervals=0;
        for (int i=1;i<line.length;i++)
            intervals+=(int)Math.ceil(Math.hypot(line[i].x()-line[i-1].x(),line[i].z()-line[i-1].z())/2);
        verts=FloatBuffer.allocate((intervals+line.length-1)*30);
        elements=IntBuffer.allocate(intervals*12);

        float half=width*.5f;

        for (int i=1;i<line.length;i++) {
            var a=line[i-1]; var b=line[i];
            double dx=b.x()-a.x(), dz=b.z()-a.z(), len=Math.hypot(dx,dz);
            double ux=dx/len, uz=dz/len, slope=(levels[i-1]-levels[i])/len;
            int slices=(int)Math.ceil(len/2.);
            for (int k=0;k<=slices;k++) {
                double t=k/(double)slices, x=a.x()+t*dx, z=a.z()+t*dz;
                double h=levels[i-1]-t*len*slope;
                double ox=-uz*half, oz=ux*half;
                // Both incident sections pass through the same bisector.
                if (k==0 && i>1 || k==slices && i+1<line.length) {
                    var q = k==0 ? line[i-2] : line[i+1];
                    double ax = k==0 ? x-q.x() : q.x()-x;
                    double az = k==0 ? z-q.z() : q.z()-z;
                    double l=Math.hypot(ax,az);
                    ax/=l; az/=l;
                    double m=half/(1+ax*ux+az*uz);
                    ox=-(az+uz)*m;
                    oz=(ax+ux)*m;
                }
                float speed=canal ? .14f : (float)(.57+3.9*slope);
                int base=verts.position()/10;
                for (int v=-1;v<=1;v++) {
                    verts.put((float)(x+v*ox)).put((float)h).put((float)(z+v*oz));
                    verts.put((float)(ux*slope)).put(1).put((float)(uz*slope));
                    verts.put((float)ux*speed).put((float)uz*speed).put(Math.abs(v)).put(1.5f);
                }
                if (k>0) for (int j=0;j<2;j++) {
                    int a0=base-3+j;
                    elements.put(a0).put(a0+1).put(a0+3).put(a0+1).put(a0+4).put(a0+3);
                }
            }
        }
        verts.flip(); elements.flip();

        int minX=Integer.MAX_VALUE,minZ=minX,maxX=Integer.MIN_VALUE,maxZ=maxX;
        for (int i=0;i<verts.limit();i+=10) {
            int x=cell(verts.get(i)),z=cell(verts.get(i+2));
            minX=Math.min(x,minX); maxX=Math.max(x,maxX);
            minZ=Math.min(z,minZ); maxZ=Math.max(z,maxZ);
        }
        left=minX; top=minZ; columns=maxX-left+1; rows=maxZ-top+1;
        faces=new Entry[columns*rows];
        for (int i=0;i<elements.limit();i+=3) {
            int a=elements.get(i)*10,b=elements.get(i+1)*10,c=elements.get(i+2)*10;
            int x0=lower(a,b,c)-left, x1=upper(a,b,c)-left;
            int z0=lower(a+2,b+2,c+2)-top, z1=upper(a+2,b+2,c+2)-top;
            for (int z=z0;z<=z1;z++) for (int x=x0;x<=x1;x++) {
                int slot=z*columns+x;
                faces[slot]=new Entry(a,b,c,faces[slot]);
            }
        }
    }

    private static int cell(double v) { return (int)Math.floor(v/CELL); }
    private int lower(int a,int b,int c) { return cell(Math.min(verts.get(a),Math.min(verts.get(b),verts.get(c)))); }
    private int upper(int a,int b,int c) { return cell(Math.max(verts.get(a),Math.max(verts.get(b),verts.get(c)))); }

    float heightAt(double x,double z) {
        int i=cell(x)-left,j=cell(z)-top;
        if (i<0 || i>=columns || j<0 || j>=rows) return Float.NaN;
        for (Entry e=faces[j*columns+i];e!=null;e=e.next) {
            int a=e.a,b=e.b,c=e.c;
            double ax=verts.get(a),az=verts.get(a+2),h=verts.get(a+1);
            double bx=verts.get(b)-ax,bz=verts.get(b+2)-az;
            double cx=verts.get(c)-ax,cz=verts.get(c+2)-az;
            double det=bx*cz-cx*bz;
            double u=((x-ax)*cz-(z-az)*cx)/det;
            double v=((z-az)*bx-(x-ax)*bz)/det;
            if (u>=-1e-7 && v>=-1e-7 && u+v<=1.0000001)
                return (float)(h+u*(verts.get(b+1)-h)+v*(verts.get(c+1)-h));
        }
        return Float.NaN;
    }
}
