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
    private float lastX=Float.NaN,lastZ,lastHeat,lastDawn;
    private final float[] previous=new float[IDS.length*6];

    static final class Site {
        final float[] weights=new float[IDS.length];
        int region;
        String district="";
        float height, lift, precipitation, air, breeze, convergence,trade;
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
        for (var p:r.rings()) for (int k=1;k<p.length;k++) {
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
        // Florida-style opposing sea breezes favour inland afternoon growth.
        // Moist Caribbean hills build cap cloud, while the windward trade
        // showers favour the early hours, as on the Hawaiian ridges.
        s.convergence=inland*(.66f+.34f*s.lift)*(1-.85f*leeward);
        s.trade=windward*s.lift;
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

    // The same moving banks drive cloud density, distant curtains and local drops.
    // Both noise periods divide the shader's 16 km drift wrap. Interpolating a
    // small repeating lattice avoids trigonometry or allocations per climate texel.
    private static final float[] BANKS=new float[64*64];
    static {
        for (int i=0;i<BANKS.length;i++) BANKS[i]=(float)variate(DEFAULT_SEED,0,i);
    }

    private static float noise(float x,float z,int mask) {
        int ix=(int)Math.floor(x), iz=(int)Math.floor(z);
        float fx=smooth(x-ix), fz=smooth(z-iz);
        int a=ix&mask, b=(ix+1)&mask, c=(iz&mask)*64, d=((iz+1)&mask)*64;
        return mix(mix(BANKS[c+a],BANKS[c+b],fx),mix(BANKS[d+a],BANKS[d+b],fx),fz);
    }

    static float bank(float x,float z) {
        float n=.67f*noise(x/512,z/512,31)+.33f*noise(z/256+13,-x/256+7,63);
        return smooth(.19f,.81f,n);
    }

    static float showers(float rain,float bank) {
        // Showers have open edges. A storm keeps a continuous sheet of rain.
        return rain*(1+(bank-.5f)*(1.62f-.97f*rain));
    }

    static float cover(float cloud,float rain,float bank) {
        float build=cloud+smooth(.055f,.39f,cloud)*(.46f*(bank-.5f));
        return clamp(Math.max(build,Math.min(.97f,rain*1.18f)));
    }

    // These modulate existing banks. The same seven canonical states,
    // seasonal weights, county draws and saved clocks remain authoritative.
    // Do not invalidate every 32 m texel on every frame for sub-byte changes.
    static float heat(float hour) { return Math.round(1024*smooth(10,15,hour)*(1-smooth(16,20,hour)))/1024f; }
    static float dawn(float hour) { return Math.round(1024*smooth(1,5,hour)*(1-smooth(6,10,hour)))/1024f; }
    static float localBank(Site s,float bank,float heat,float dawn) {
        float lift=s.convergence*heat*.34f+s.trade*dawn*.36f;
        return bank+(1-bank)*lift;
    }

    void update(IslandClimate climate,float dx,float dz) {
        var tracks=climate.tracks;
        float heat=heat(climate.hour()), dawn=dawn(climate.hour());
        boolean dirty=dx!=lastX || dz!=lastZ || heat!=lastHeat || dawn!=lastDawn;
        lastHeat=heat; lastDawn=dawn;
        lastX=dx;
        lastZ=dz;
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
            float x=map.terrain.x0+(i%width+.5f)*CELL;
            float z=map.terrain.z0+(i/width+.5f)*CELL;
            float bank=localBank(s,bank(x-dx,z-dz),heat,dawn);
            rain=showers(rain,bank)*s.precipitation;
            pixels[p]=pack(cover(cloud,rain,bank));
            pixels[p+1]=pack(rain);
            // The volume pass adds its own mist under rain shafts.
            pixels[p+2]=pack(fog*s.air*(1-.42f*clamp(rain)));
            pixels[p+3]=pack(wet);
            p+=sites.length*4;
            pixels[p+2]=pack(storm);
            pixels[p+3]=pack(breeze*s.breeze/20);
        }
    }
}
