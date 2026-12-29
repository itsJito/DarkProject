package dark.paradiso;

import astratto.bridge.AstrattoNative;
import astratto.bridge.RenderCommands;
import astratto.math.Mat4;
import static dark.paradiso.IslandClimate.*;

/** Cosmetic only. The event and its branches are a function of the climate clock. */
final class IslandLightning {
    record Strike(long event,float x,float y,float z,float base,float pulse) {}

    private final Mat4 transform=new Mat4();
    private final float[] centre=new float[3], direction=new float[3], east={1,0,0};

    static double at(long seed,long event) {
        return 22*event+1+18*variate(seed^0x47eda211L,0,event);
    }

    // In Miami you can be perfectly dry and still see the other side of the bay
    // getting clobbered. Pick the wet cell once for everybody, including the cameras.
    static Strike strike(ClimateField field,IslandClimate climate) {
        double t=climate.seconds()/15;
        long event=(long)(t/22), seed=climate.seed();
        double onset=at(seed,event), age=t-onset;
        if (age<0 || age>.72) return null;
        float pulse=(float)(.74*Math.exp(-10*age)+.33*Math.exp(-16*Math.abs(age-.19)));
        var terrain=field.map.terrain;
        for (int i=0;i<32;i++) {
            float x=terrain.x0+(float)variate(seed^0x7c89214fL,i,event)*terrain.width;
            float z=terrain.z0+(float)variate(seed^0x27de74d8L,i,event)*terrain.depth;
            var site=field.at(x,z);
            float storm=0;
            // A fading county can cross the cutoff before the return stroke.
            // Evaluate at onset so a replay or mid-flash reload keeps the same channel.
            for (int j=0;j<site.weights.length;j++)
                if (site.weights[j]>0) storm+=site.weights[j]*stormAt(climate.tracks[j],onset*15);
            if (storm<.35f) continue;
            float ground=field.map.ground.height(x,z), water=field.map.water(x,z);
            if (Float.isFinite(water)) ground=Math.max(ground,water);
            float base=Math.max(ground+65,field.peak*(1.1f-.4f*site.lift));
            return new Strike(event,x,ground,z,base,pulse*storm);
        }
        return null;
    }

    void draw(RenderCommands cmd,int mesh,Strike s,long seed,float range) {
        if (s.pulse<.008f) return;
        float width=Math.clamp(.00155f*range,.42f,3.8f);
        float glow=32*s.pulse;
        cmd.pointLight(s.x,s.y+36,s.z,165,glow*.44f,glow*.59f,glow,0);
        branch(cmd,mesh,seed,s.event,1,6,s.x,s.y,s.z,s.x+97,s.base,s.z-32,width,glow);
    }

    // Split a channel at successively smaller scales. Each fork starts on an
    // actual joint so the return stroke follows exactly the same crooked path.
    private void branch(RenderCommands cmd,int mesh,long seed,long event,int index,int depth,
                        float x,float y,float z,float X,float Y,float Z,float width,float glow) {
        float h=Y-y;
        float a=(X+x)*.5f, b=(Y+y)*.5f, c=(Z+z)*.5f;
        if (depth>0) {
            a+=(float)(variate(seed,index,event)-.5)*h*.49f;
            c+=(float)(variate(~seed,index,event)-.5)*h*.49f;
            branch(cmd,mesh,seed,event,index*2,depth-1,x,y,z,a,b,c,width,glow);
            branch(cmd,mesh,seed,event,index*2+1,depth-1,a,b,c,X,Y,Z,width,glow);
            if (index==1 || index==3 || index==6) {
                float len=h*(index==1 ? .31f : .54f);
                branch(cmd,mesh,seed,event,index+128,4,a+(index==3 ? len : -len),b-len*.62f,c+len*.44f,
                        a,b,c,width*.54f,glow*.45f);
            }
            return;
        }
        centre[0]=a; centre[1]=b; centre[2]=c;
        direction[0]=X-x; direction[1]=h; direction[2]=Z-z;
        float length=(float)Math.sqrt((X-x)*(X-x)+h*h+(Z-z)*(Z-z));
        transform.frame(centre,direction,east).scale(width,length+.33f*width,width);
        cmd.model(mesh,AstrattoNative.MODEL_NO_SHADOW,transform.m,.75f,.84f,1,1,glow,1,.3f,0);
    }
}
