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
    private final List<List<Block>> draws=new ArrayList<>();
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
        // Broken gravel bars at the foot of the bank. Use a separate pass so
        // their distribution cannot change any of the existing cliff shapes.
        for (var river:map.channels) if (!river.canal()) {
            var line=river.path();
            for (int i=1;i<line.length;i++) {
                var a=line[i-1]; var b=line[i];
                double dx=b.x()-a.x(),dz=b.z()-a.z(),len=Math.hypot(dx,dz);
                for (int side:new int[]{-1,1}) {
                    if (rng.nextFloat()<.46f) continue;
                    double center=rng.nextDouble()*len;
                    for (int j=0;j<7;j++) {
                        double t=Math.clamp(center+rng.nextGaussian()*1.65,0,len);
                        float r=.12f+.56f*rng.nextFloat();
                        double offset=side*(river.width()*.5+1.30*r+rng.nextDouble()*.42);
                        cluster((float)(a.x()+(dx*t-dz*offset)/len),(float)(a.z()+(dz*t+dx*offset)/len),
                                r,(float)Math.atan2(dz,dx),.52f,3);
                    }
                }
            }
        }
        // Eight sides, three rings and one apex use at most 25 vertices.
        // Keep dense riparian cells within the renderer's 129 x 129 buffer.
        for (var cell:batches) for (int i=0;i<cell.size();i+=640)
            draws.add(cell.subList(i,Math.min(cell.size(),i+640)));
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

    int batches() { return draws.size()+1; }

    boolean geometry(int batch,FloatBuffer v,IntBuffer ib) {
        if (batch==draws.size()) {
            v.clear(); ib.clear();
            for (var river:map.channels) if (!river.canal() && river.levels()[0]>map.lakeY) spring(river,v,ib);
            for (var drain:CanalDrain.routes(map)) drain.geometry(v,ib);
            v.flip(); ib.flip();
            return ib.hasRemaining();
        }
        v.clear(); ib.clear();
        for (Block b:draws.get(batch)) carve(b,v,ib);
        v.flip(); ib.flip();
        return true;
    }

    // The survey starts each mountain stream with a straight water edge
    // over a cut bed. Fit fractured basalt to that edge and leave the
    // centre just submerged. The lake outlet and canal have separate joins.
    private void spring(Island.Channel river,FloatBuffer v,IntBuffer ib) {
        var a=river.path()[0]; var b=river.path()[1];
        double dx=b.x()-a.x(),dz=b.z()-a.z(),len=Math.hypot(dx,dz);
        double ux=dx/len,uz=dz/len,level=river.levels()[0];
        Random fracture=new Random(river.name().hashCode());
        int half=(int)Math.ceil(river.width());
        int first=v.position()/10;
        for (int j=-half;j<=half;j++) {
            double side=j*(river.width()*.5+1.15)/half;
            double edge=Math.abs((double)j/half);
            double reach=j==0 ? 0 : .11+fracture.nextDouble()*.24+edge*edge*.86;
            double lip=j==0 ? -.012 : .08+fracture.nextDouble()*.35+edge*.26;
            double crown=1.12+fracture.nextDouble()*1.17+edge*.45;
            float basalt=.30f+.13f*fracture.nextFloat();
            int start=v.position()/10;
            for (int row=0;row<5;row++) {
                double run=switch(row) {
                    case 0 -> -3.2;
                    case 1 -> -1.64+fracture.nextDouble()*.56;
                    case 2 -> -.66+fracture.nextDouble()*.54;
                    case 3 -> reach;
                    default -> reach+.55;
                };
                double y=switch(row) {
                    case 0 -> -.7;
                    case 1 -> crown;
                    case 2 -> lip+.28+fracture.nextDouble()*.54;
                    case 3 -> lip;
                    default -> -2.8;
                };
                float normal=switch(row) { case 0 -> -.8f; case 1 -> .15f; case 2 -> .66f; default -> .98f; };
                float tone=basalt*(row==1 ? 1.08f : row==2 ? .92f : row==3 ? .69f : .51f);
                v.put((float)(a.x()+ux*run-uz*side)).put((float)(level+y)).put((float)(a.z()+uz*run+ux*side));
                v.put((float)ux*normal).put((float)Math.sqrt(1-normal*normal)).put((float)uz*normal);
                v.put(tone+.025f).put(tone).put(tone*.945f).put(row==1 ? 1f : .77f);
                if (j>-half && row>0) {
                    int p=start+row-6;
                    ib.put(p).put(p+5).put(p+1).put(p+1).put(p+5).put(p+6);
                }
            }
        }
        // Close both exposed cross sections into the bank. Keeping the lower
        // rim outside the channel preserves the first water station. The new
        // faces share the same support index as the rest of the basalt.
        for (int side=-1;side<=1;side+=2) {
            int end=first+(side<0?0:half*10);
            int foot=v.position()/10;
            for (int i=0;i<5;i++) {
                int p=(end+i)*10;
                double offset=side*(.44+.19*(i%3));
                float x=(float)(v.get(p)-offset*uz),z=(float)(v.get(p+2)+offset*ux);
                float y=Math.min(v.get(p+1)-.35f,map.terrain.height(x,z)-.45f);
                v.put(x).put(y).put(z).put((float)(-side*uz)).put(.33f).put((float)(side*ux));
                v.put(.28f).put(.26f).put(.24f).put(.7f);
                if (i==0) continue;
                int left=(side<0?foot:end)+i-1,right=(side<0?end:foot)+i-1;
                ib.put(left).put(right).put(left+1).put(left+1).put(right).put(right+1);
            }
        }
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
