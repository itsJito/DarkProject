package dark.paradiso;
import java.nio.*;
import astratto.platform.Input;
import java.util.Arrays;
public final class Check {
    static void check(boolean ok,String name) { if (!ok) throw new AssertionError(name); }
    static void downhillJump(Island m) {
        Walker p=new Walker(m,new Input());
        // The floor drops by more than the contact tolerance in one sprint substep.
        for (int z=-800;z<800;z++) for (int x=-800;x<800;x++) {
            float h=m.ground.height(x,z),drop=h-m.ground.height(x+1,z);
            if (drop<.5f || drop>.75f || h<100 || h!=m.terrain.height(x,z) ||
                    m.ground.height(x+1,z)!=m.terrain.height(x+1,z) ||
                    m.trunkAt(x,h,z,.6f)) continue;
            for (int fps:new int[]{30,60,90,120,144,240}) {
                p.x=x; p.z=z; p.y=h+Walker.EYE; p.rise=0; p.swimming=false;
                p.move(5.4f,0,true,1f/fps);
                check(p.x>x && p.rise>4 && p.y>h+Walker.EYE,
                      "downhill jump lost at "+x+","+z+" at "+fps+" fps, rise "+p.rise);
                float rise=p.rise;
                p.move(5.4f,0,true,1f/fps);
                check(p.rise<rise,"airborne jump impulse repeated");
            }
            System.out.println("Downhill sprint jump at "+x+","+z+" passed at 30 to 240 fps.");
            return;
        }
        throw new AssertionError("No downhill jump site");
    }
    // Pair each directed edge with its reverse. The only singles left should
    // be the 512 one-metre steps round the patch, even on the coarsest pass.
    static final class Edges {
        final int[] first=new int[129*129], end=new int[128*128*6], next=new int[end.length];
        int count;
        void reset() { Arrays.fill(first,-1); count=0; }
        void edge(int a,int b) {
            int prev=-1;
            for (int i=first[b];i!=-1;i=next[i]) {
                if (end[i]==a) {
                    if (prev<0) first[b]=next[i]; else next[prev]=next[i];
                    return;
                }
                prev=i;
            }
            end[count]=b; next[count]=first[a]; first[a]=count++;
        }
        void perimeter(FloatBuffer v,float x0,float z0) {
            int singles=0;
            for (int a=0;a<v.limit()/10;a++) for (int i=first[a];i!=-1;i=next[i]) {
                int b=end[i];
                float x=v.get(10*a)-x0, z=v.get(10*a+2)-z0;
                float dx=v.get(10*b)-v.get(10*a), dz=v.get(10*b+2)-v.get(10*a+2);
                check(dx==0 && (x==0 || x==128) && Math.abs(dz)==1 ||
                      dz==0 && (z==0 || z==128) && Math.abs(dx)==1,"open edge");
                singles++;
            }
            check(singles==512,"perimeter");
        }
    }
    public static void main(String[] args) throws Exception {
        Island m=new Island();
        var h=m.terrain;
        check(Math.abs(h.height(-102.5f,-502.5f)-480)<.001,"peak");
        check(m.water(0,440)==65 && m.water(2000,0)==0,"water");
        check(Math.abs(Walker.HEIGHT-1.8)<.001,"human");
        FloatBuffer v=FloatBuffer.allocate(200000);
        IntBuffer ib=IntBuffer.allocate(100000);
        Outcrops rocks=new Outcrops(m);
        for(int i=0;i<rocks.batches();i++) if(rocks.geometry(i,v,ib)) m.ground.index(v,ib);
        downhillJump(m);
        var t=h.new Tessellator(128);
        IslandChecks.run(m);
        int tested=0, patches=0;
        Edges edges=new Edges();
        for(float tolerance:new float[]{0,.105f,.41f,1.24f})
        for(int j=0;j<h.depth;j+=128) for(int i=0;i<h.width;i+=128) {
            t.mesh(i,j,tolerance,v,ib);
            if (tolerance==0) check(ib.remaining()==128*128*6,"triangle count");
            edges.reset();
            int area2=0;
            while(ib.hasRemaining()) {
                int u=ib.get(),w=ib.get(),r=ib.get();
                edges.edge(u,w); edges.edge(w,r); edges.edge(r,u);
                int a=u*10,b=w*10,c=r*10;
                float cross=(v.get(c)-v.get(a))*(v.get(b+2)-v.get(a+2))-
                            (v.get(b)-v.get(a))*(v.get(c+2)-v.get(a+2));
                check(cross>0,"winding");
                area2+=(int)cross;
                if (tolerance!=0) continue;
                float x=(v.get(a)+v.get(b)+2*v.get(c))*.25f;
                float z=(v.get(a+2)+v.get(b+2)+2*v.get(c+2))*.25f;
                float y=(v.get(a+1)+v.get(b+1)+2*v.get(c+1))*.25f;
                check(Math.abs(h.height(x,z)-y)<.001,"contact");
                tested++;
            }
            check(area2==128*128*2,"patch coverage");
            edges.perimeter(v,h.x0+i,h.z0+j);
            patches++;
        }
        Walker p=new Walker(m,new Input());
        p.place(Paradiso.views().stream().filter(q->q.name().equals("great-lake")).findFirst().orElseThrow());
        for(int i=0;i<900;i++) p.move(0,-2,false,1f/60);
        check(p.swimming,"shore entry");
        for(int i=0;i<900;i++) p.move(0,2,false,1f/60);
        check(!p.swimming && Math.abs(p.z-804)<.15,"shore exit");
        float x0=p.x, z0=p.z;
        m.plantStem(x0,m.ground.height(x0,z0),z0-2,.2f,4);
        for(int i=0;i<60;i++) p.move(0,-5.4f,false,1f/60);
        check(z0-p.z>1.45 && z0-p.z<=2-Walker.RADIUS-.2f,"trunk contact");
        for(int i=0;i<60;i++) p.move(2,-2,false,1f/60);
        check(p.x>x0+1.9 && p.z<z0-2,"slide past trunk");
        m.plantStem(h.x0+h.width,0,h.z0+h.depth,.3f,4);
        check(m.trunkAt(h.x0+h.width,0,h.z0+h.depth,.1f),"last cell");
        new Traverse(m).run(p);
        System.out.println("Shadow "+Island.BUILD+" PASS. "+patches+" patch meshes, "+tested+" triangle contacts within 1 mm, "+m.ground.faces()+" indexed rock support faces, 480 m summit, lake and ocean levels, 1.8 m body, 30 m walk/swim and return, trunk contact and slide.");
    }
}
