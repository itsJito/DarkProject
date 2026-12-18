package rpg.objects;

import java.util.ArrayList;
import java.util.List;
import rpg.objects.Furniture.Kind;
import rpg.item.ItemDef.DamageType;

/** Permanent local plastic deformation. All parts sample the same displacement
 * field so welded seams stay joined. Coordinates are local metres. */
public final class StreetDamage {
    final List<float[]> hits=new ArrayList<>();
    float stress, jet;
    public long body;
    public float centre;
    double born;

    static float mass(Kind k) {
        return switch(k) {
            case DUMPSTER -> 185;
            case BUS_STOP -> 320;
            case PHONE_BOOTH -> 135;
            case HYDRANT -> 64;
            case STREET_LIGHT, TRAFFIC_LIGHT -> 82;
            case TRASH_CAN, WHEEL_BIN, ROAD_BARRIER -> 12;
            case STREET_SIGN, PARKING_METER -> 20;
            default -> 42;
        };
    }

    boolean hit(Kind k,float[] p,float[] d,float damage,DamageType type) {
        float length=(float)Math.sqrt(d[0]*d[0]+d[1]*d[1]+d[2]*d[2]);
        if(length<.001f) return false;
        float dx=d[0]/length,dy=d[1]/length,dz=d[2]/length;
        boolean pierce=type==DamageType.PIERCE;
        float force=damage*(pierce?.035f:type==DamageType.SLASH?.12f:1);
        float lever=Math.max(.15f,p[1]/k.height);
        float strength=switch(k.failure) {
            case MAST -> 36+mass(k)*.7f;
            case FLANGE -> 52;
            case MESH -> 33;
            case RAIL -> 91;
            case FRAME -> 155;
            default -> 10+mass(k)*.52f;
        };
        float load=force*(.38f+lever)*Math.min(1,(float)Math.hypot(dx,dz));
        if(!pierce) stress+=load/strength;
        float radius=pierce?.14f:switch(k.failure) {
            case MESH -> 1.25f;
            case RAIL, FRAME -> .83f;
            default -> .53f;
        };
        float depth=Math.min(pierce?.028f:.24f,damage*(pierce?.0018f:.005f));
        if(k.failure==Kind.Failure.FLANGE) depth*=.14f;
        if(k.failure==Kind.Failure.MAST) depth=Math.min(.16f,load/strength*.34f);
        if(hits.size()==12) hits.remove(0);
        hits.add(new float[]{p[0],p[1],p[2],dx,dy,dz,radius,depth});
        return stress>=1;
    }

    private void deform(Kind k,float[] v,int i) {
        float x=v[i],y=v[i+1],z=v[i+2],ox=0,oy=0,oz=0;
        for(float[] a:hits) {
            float dx=x-a[0],dy=y-a[1],dz=z-a[2];
            if(k.failure==Kind.Failure.MAST) {
                float arm=Math.max(0,y-Math.clamp(a[1]*.45f,.12f,.65f));
                ox+=a[3]*arm*a[7]; oz+=a[5]*arm*a[7];
                oy-=arm*a[7]*a[7]*.5f;
            } else {
                float t=Math.max(0,1-(dx*dx+dy*dy+dz*dz)/(a[6]*a[6]));
                float w=t*t*a[7]*Math.min(1,y*6);
                ox+=w*a[3]; oy+=w*a[4]; oz+=w*a[5];
            }
        }
        float scale=Math.min(1,(k.failure==Kind.Failure.MAST?.35f*y:.34f)/
                Math.max(.001f,(float)Math.sqrt(ox*ox+oy*oy+oz*oz)));
        v[i]+=ox*scale; v[i+1]=Math.max(0,y+oy*scale); v[i+2]+=oz*scale;
    }

    /** Tessellate only damaged faces. Recompute normals along the crease. */
    public float[] mesh(Kind k,float[] src) {
        if(hits.isEmpty()) return src;
        int n=k.failure==Kind.Failure.MESH?3:6;
        float[] dst=new float[src.length*n*n];
        int at=0;
        for(int i=0;i<src.length;i+=30) {
            for(int u=0;u<n;u++) for(int v=0;v<n-u;v++) {
                for(int t=0;t<(u+v+1<n?2:1);t++) {
                    int start=at;
                    for(int j=0;j<3;j++) {
                        float a=(u+(t==0?(j==1?1:0):(j==1?0:1)))/(float)n;
                        float b=(v+(t==0?(j==2?1:0):(j==2?0:1)))/(float)n;
                        for(int c=0;c<3;c++) dst[at+c]=src[i+c]*(1-a-b)+src[i+10+c]*a+src[i+20+c]*b;
                        System.arraycopy(src,i+3,dst,at+3,7);
                        deform(k,dst,at);
                        at+=10;
                    }
                    normal(dst,start);
                }
            }
        }
        return dst;
    }

    private static void normal(float[] v,int i) {
        float ax=v[i+10]-v[i],ay=v[i+11]-v[i+1],az=v[i+12]-v[i+2];
        float bx=v[i+20]-v[i],by=v[i+21]-v[i+1],bz=v[i+22]-v[i+2];
        float x=ay*bz-az*by,y=az*bx-ax*bz,z=ax*by-ay*bx;
        float len=(float)Math.sqrt(x*x+y*y+z*z);
        if(len<1e-8f) return;
        for(int j=i+7;j<i+30;j+=10) { v[j]=x/len; v[j+1]=y/len; v[j+2]=z/len; }
    }
}
