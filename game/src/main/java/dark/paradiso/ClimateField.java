package dark.paradiso;

import java.util.Arrays;
import static dark.paradiso.IslandClimate.*;

/** Spatial weights come from the live Map 3.1 polygons. The GPU receives a disposable 32 m weather cache. */
final class ClimateField {
    static final int CELL=32;
    private static final float COUNTY_BLEND=185, COAST_BLEND=385;
    final Island map;
    final int width,depth;
    final float peak;
    final byte[] pixels;
    private final Island.Region[] regions;
    private final Site[] sites;
    private final float[] previous=new float[IDS.length*6];

    static final class Site {
        final float[] weights=new float[IDS.length];
        int region;
        String district="";
        float height, lift, precipitation, air, breeze;
    }

    ClimateField(Island map) {
        this.map=map;
        width=map.terrain.width/CELL;
        depth=map.terrain.depth/CELL;
        regions=Arrays.stream(IDS).map(map::region).toArray(Island.Region[]::new);
        sites=new Site[width*depth];
        pixels=new byte[sites.length*8];
        float highest=0;
        for (int j=0;j<depth;j++) for (int i=0;i<width;i++) {
            Site s=at(map.terrain.x0+(i+.5f)*CELL,map.terrain.z0+(j+.5f)*CELL);
            sites[j*width+i]=s;
            highest=Math.max(highest,s.height);
        }
        // Bound cloud levels to the actual elevation range, including peaks smaller than a climate cell.
        for (int j=0;j<=map.terrain.depth;j+=4) for (int i=0;i<=map.terrain.width;i+=4)
            highest=Math.max(highest,map.terrain.vertex(i,j));
        peak=Math.max(1,highest);
        Arrays.fill(previous,Float.NaN);
        for (int i=0;i<sites.length;i++) {
            int offset=4*(i+sites.length);
            pixels[offset]=pack(sites[i].height/peak);
            pixels[offset+1]=pack(sites[i].lift);
        }
    }

    private static float edge(Island.Region r,float x,float z) {
        double best=Double.MAX_VALUE;
        var p=r.points();
        for (int k=1;k<p.length;k++) {
            double u=x-p[k-1].x(), v=z-p[k-1].z();
            double dx=p[k].x()-p[k-1].x(), dz=p[k].z()-p[k-1].z();
            double a=Math.clamp((dx*u+dz*v)/Math.max(.0001,dx*dx+dz*dz),0,1);
            u-=a*dx;
            v-=a*dz;
            best=Math.min(best,u*u+v*v);
        }
        return (float)Math.sqrt(best);
    }

    /** Smooth county fronts span the border. A coastal climate extends offshore before blending into open sea. */
    Site at(float x,float z) {
        Site s=new Site();
        float coast=edge(map.coast,x,z);
        boolean onIsland=map.coast.contains(x,z);
        float sum=0;
        for (int i=1;i<regions.length;i++) {
            Island.Region r=regions[i];
            boolean inside=r.contains(x,z);
            if (inside) s.region=i;
            float dist=inside ? 0 : edge(r,x,z);
            if (!onIsland) dist=Math.max(0,dist-coast);
            s.weights[i]=1-smooth(0,COUNTY_BLEND,dist);
            sum+=s.weights[i];
        }
        float sea=onIsland ? 0 : smooth(24,COAST_BLEND,coast);
        if (sum<.001f) sea=1;
        s.weights[0]=sea;
        for (int i=1;i<regions.length;i++) s.weights[i]*=(1-sea)/Math.max(.001f,sum);
        float ground=map.terrain.height(x,z);
        s.height=Float.isFinite(ground) ? Math.max(0,ground) : 0;
        if (map.lake.contains(x,z)) s.height=Math.max(s.height,map.lakeY);
        // The eastern ridge catches maritime air. Slope and elevation deepen the bank on the approach.
        float windward=smooth(-190,460,x), leeward=1-smooth(-1170,-390,x);
        float east=map.terrain.height(x+96,z);
        float grade=Float.isFinite(east) ? smooth(-36,72,s.height-east) : 0;
        s.lift=smooth(72,350,s.height)*(.65f+.23f*grade+.12f*windward);
        s.precipitation=1+windward*(RULES.windward-1)+leeward*(RULES.leeward-1);
        float inland=onIsland ? smooth(15,725,coast) : 0;
        s.air=.94f+.15f*inland+.22f*s.lift;
        s.breeze=1.09f-.18f*inland+.29f*s.lift;
        var district=map.locate("district",x,z);
        if (district!=null) {
            s.district=district.id();
            // District exposure follows the coast and ridge, using current district extents.
            // Fade this contribution to zero at the actual perimeter to avoid a boundary step.
            float core=smooth(0,70,edge(district,x,z));
            float centreX=(float)(district.west()+district.east())*.5f;
            float centreZ=(float)(district.north()+district.south())*.5f;
            float marine=1-smooth(70,535,edge(map.coast,centreX,centreZ));
            s.breeze+=core*(marine-.35f)*.13f;
            s.air+=core*(.06f*marine+.035f*smooth(-1000,900,centreX));
        }
        return s;
    }

    private static byte pack(float x) { return (byte)Math.round(clamp(x)*255); }

    /** Rebuild only while a transition or drying actually changes one of the render channels. */
    void update(Track[] tracks) {
        boolean dirty=false;
        int n=0;
        for (Track t:tracks) {
            dirty|=previous[n]!=t.cloud; previous[n++]=t.cloud;
            dirty|=previous[n]!=t.rain; previous[n++]=t.rain;
            dirty|=previous[n]!=t.fog; previous[n++]=t.fog;
            dirty|=previous[n]!=t.wet; previous[n++]=t.wet;
            dirty|=previous[n]!=t.storm; previous[n++]=t.storm;
            dirty|=previous[n]!=t.wind; previous[n++]=t.wind;
        }
        if (!dirty) return;
        for (int i=0;i<sites.length;i++) {
            Site s=sites[i];
            float cloud=0, rain=0, fog=0, wet=0, storm=0, breeze=0;
            for (int k=0;k<tracks.length;k++) {
                float w=s.weights[k];
                if (w<=0) continue;
                Track t=tracks[k];
                cloud+=t.cloud*w;
                rain+=t.rain*w;
                fog+=t.fog*w;
                wet+=t.wet*w;
                storm+=t.storm*w;
                breeze+=t.wind*RULES.zones[k].breeze()*w;
            }
            int p=4*i;
            pixels[p]=pack(cloud);
            pixels[p+1]=pack(rain*s.precipitation);
            pixels[p+2]=pack(fog*s.air);
            pixels[p+3]=pack(wet);
            p+=sites.length*4;
            pixels[p+2]=pack(storm);
            pixels[p+3]=pack(breeze*s.breeze/20);
        }
    }
}
