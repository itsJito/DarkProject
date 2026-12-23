package dark.paradiso;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Split basalt at wave-cut, riparian and upland exposures. Correlated strike
 * and dip within each cluster, fractured shoulders and individually eroded faces.
 * Only landward of the registered shores. No decoration or structure reservations. */
final class Outcrops {
    private record Block(float x,float z,float y,float size,float angle,float rise,float tone,int seed) {}
    private final Island map;
    private final List<Block>[] batches;
    private final int columns;
    private final Random rng = new Random(0x50443121L);
    private int number;

    @SuppressWarnings("unchecked")
    Outcrops(Island map) {
        this.map=map;
        columns=map.terrain.width/256;
        batches=(List<Block>[])new List<?>[columns*(map.terrain.depth/256)];
        for (int i=0;i<batches.length;i++) batches[i]=new ArrayList<>();
        // Sites along measured polylines, arc length independent of vertex density.
        shore(map.lake.points(),true);
        shore(map.coast.points(),false);
        for (var river:map.channels) if (!river.canal()) {
            var line=river.path();
            for (int i=1;i<line.length;i++) {
                var a=line[i-1]; var b=line[i];
                double dx=b.x()-a.x(), dz=b.z()-a.z(), length=Math.hypot(dx,dz);
                for (double t=2;t<length;t+=1.1+rng.nextDouble()*7) {
                    float scale=.21f+1.57f*rng.nextFloat()*rng.nextFloat();
                    double o=(rng.nextBoolean()?1:-1)*(.5*river.width()+1.4*scale+rng.nextDouble()*3.2);
                    cluster((float)(a.x()+(dx*t-dz*o)/length),(float)(a.z()+(dz*t+dx*o)/length),
                            scale,(float)Math.atan2(dz,dx),.7f,3+rng.nextInt(4));
                }
            }
        }
        // Follow steep mountain shoulders, preserving the registered crest.
        for (int j=0;j<8900;j++) {
            float x=map.terrain.x0+rng.nextFloat()*map.terrain.width;
            float z=map.terrain.z0+rng.nextFloat()*map.terrain.depth;
            float h=map.terrain.height(x,z);
            if (h<20 || h>464) continue;
            float dx=map.terrain.height(x+5,z)-map.terrain.height(x-5,z);
            float dz=map.terrain.height(x,z+5)-map.terrain.height(x,z-5);
            if (dx*dx+dz*dz<21) continue;
            float strike=(float)Math.atan2(-dx,dz);
            cluster(x,z,1.2f+7.2f*rng.nextFloat(),strike,.28f+rng.nextFloat()*.43f,5+rng.nextInt(6));
        }
        System.out.printf("Terrain outcrops %,d%n",number);
    }

    private void shore(Island.Point[] line,boolean lake) {
        double next=0;
        for (int i=1;i<line.length;i++) {
            var a=line[i-1]; var b=line[i];
            double dx=b.x()-a.x(), dz=b.z()-a.z(), len=Math.hypot(dx,dz);
            for (;next<len; next+=lake? 1.6+rng.nextDouble()*12 : 4+rng.nextDouble()*24) {
                double offset=lake?-1:1;
                double t=next/len;
                float scale=.27f+(lake?3.4f:5.6f)*rng.nextFloat()*rng.nextFloat();
                double o=offset*(scale*1.3+.56+rng.nextDouble()*(lake?4:8));
                float x=(float)(a.x()+dx*t-dz*o/len), z=(float)(a.z()+dz*t+dx*o/len);
                if (!lake && map.terrain.height(x,z)<1.7 && rng.nextFloat()<.61f) continue;
                cluster(x,z,scale,(float)Math.atan2(dz,dx),.46f+rng.nextFloat()*.55f,5+rng.nextInt(5));
            }
            next-=len;
        }
    }

    private void cluster(float x,float z,float radius,float angle,float height,int n) {
        float tint=.76f+rng.nextFloat()*.33f;
        for (int i=0;i<n;i++) {
            float r=i==0 ? radius : radius*(.12f+.72f*rng.nextFloat()*rng.nextFloat());
            float k=i==0?0:radius*(1+rng.nextFloat()*.94f);
            float u=rng.nextFloat()*6.283f;
            float px=x+(float)Math.cos(u)*k, pz=z+(float)Math.sin(u)*k;
            float y=map.terrain.height(px,pz);
            if (!(y>.16f && y+height*r*1.45f<479) || map.locate("city",px,pz)!=null) continue;
            if (Float.isFinite(map.water(px,pz))) continue;
            boolean ok=true;
            for (int j=0;j<8;j++) {
                float bx=px+(float)Math.cos(j*Math.PI/4)*r*1.23f;
                float bz=pz+(float)Math.sin(j*Math.PI/4)*r*1.23f;
                if (Float.isFinite(map.water(bx,bz)) || map.terrain.height(bx,bz)<y-r*2.35f) { ok=false; break; }
            }
            if (!ok) continue;
            int cell=(int)((pz-map.terrain.z0)/256)*columns+(int)((px-map.terrain.x0)/256);
            batches[cell].add(new Block(px,pz,y,r,angle+(rng.nextFloat()-.5f)*.77f,height*r,tint,rng.nextInt()));
            number++;
        }
    }

    int batches() { return batches.length; }

    boolean geometry(int batch,FloatBuffer v,IntBuffer ib) {
        if (batches[batch].isEmpty()) return false;
        v.clear(); ib.clear();
        for (Block b:batches[batch]) carve(b,v,ib);
        v.flip(); ib.flip();
        return true;
    }

    private static void carve(Block b,FloatBuffer v,IntBuffer ib) {
        Random noise=new Random(b.seed);
        float length=b.size;
        float width=b.size*(.39f+.47f*noise.nextFloat());
        float ca=(float)Math.cos(b.angle), sa=(float)Math.sin(b.angle);
        int n=5+noise.nextInt(4), start=v.position()/10;
        float slope=noise.nextFloat()*.68f-.34f;
        float oxide=noise.nextFloat()*.068f;
        float base=(.38f+noise.nextFloat()*.128f)*b.tone;
        for (int j=0;j<n;j++) {
            double a=(j+noise.nextFloat()*.24)*Math.PI*2/n;
            float ex=(float)Math.cos(a),ez=(float)Math.sin(a);
            float radial=.85f+.23f*noise.nextFloat();
            float worn=.22f+.51f*noise.nextFloat();
            for (int row=0;row<3;row++) {
                float k=radial*(row==0?1.04f:row==1?.79f:worn);
                float lx=length*k*ex, lz=width*k*ez;
                float y=row==0 ? -2.6f*length : row==1? b.rise*(.27f+noise.nextFloat()*.31f+slope*ex) :
                        b.rise*(.87f+.16f*noise.nextFloat()+slope*ex);
                v.put(b.x+ca*lx-sa*lz).put(b.y+y).put(b.z+sa*lx+ca*lz);
                float nx=ex*width/length, nz=ez;
                float ny=row==2 ? 1.25f : row==1?.34f:.12f;
                v.put(ca*nx-sa*nz).put(ny).put(sa*nx+ca*nz);
                float tone=base*(row==0?.48f:row==1?.84f:1.04f)+noise.nextFloat()*.038f;
                v.put(tone+oxide).put(tone*.977f).put(tone*.94f-oxide*.46f).put(row==0?.55f:row==1?.8f:1f);
            }
            int p=start+3*j,q=start+3*((j+1)%n);
            for (int t=0;t<2;t++) {
                ib.put(p+t).put(p+t+1).put(q+t).put(q+t).put(p+t+1).put(q+t+1);
            }
            ib.put(p+2).put(start+n*3).put(q+2);
        }
        v.put(b.x).put(b.y+b.rise).put(b.z).put(-slope*ca).put(1).put(-slope*sa);
        v.put(base+oxide+.035f).put(base+.034f).put(base-.019f).put(1);
    }
}
