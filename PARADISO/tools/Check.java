package dark.paradiso;
import java.nio.*;
import astratto.terrain.HeightSurface;
import astratto.platform.Input;
public final class Check {
    static void check(boolean ok,String name) { if (!ok) throw new AssertionError(name); }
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
        var t=h.new Tessellator(128);
        int tested=0;
        for(int k=0;k<32;k++) {
            t.mesh(k*128,(k%28)*128,0,v,ib);
            check(ib.remaining()==128*128*6,"triangle count");
            while(ib.hasRemaining()) {
                int a=ib.get()*10,b=ib.get()*10,c=ib.get()*10;
                float x=(v.get(a)+v.get(b)+2*v.get(c))*.25f;
                float z=(v.get(a+2)+v.get(b+2)+2*v.get(c+2))*.25f;
                float y=(v.get(a+1)+v.get(b+1)+2*v.get(c+1))*.25f;
                check(Math.abs(h.height(x,z)-y)<.001,"contact");
                tested++;
            }
        }
        Walker p=new Walker(m,new Input());
        p.place(Paradiso.views().stream().filter(q->q.name().equals("great-lake")).findFirst().orElseThrow());
        for(int i=0;i<900;i++) p.move(0,-2,false,1f/60);
        check(p.swimming,"shore entry");
        for(int i=0;i<900;i++) p.move(0,2,false,1f/60);
        check(!p.swimming && Math.abs(p.z-804)<.15,"shore exit");
        System.out.println("Shadow 0.0.2.1 PASS. "+tested+" triangle contacts within 1 mm, "+m.ground.faces()+" indexed rock support faces, 480 m summit, lake and ocean levels, 1.8 m body, 30 m walk/swim and return.");
    }
}
