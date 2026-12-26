package dark.paradiso;

import astratto.bridge.RenderCommands;
import astratto.weather.Weather;
import java.util.Locale;
import java.util.Map;
import rpg.render.Look;
import static dark.paradiso.IslandClimate.*;

/** PARADISO weather service. Sampling and rendering are read-only with respect to the climate clock. */
public final class IslandWeather {
    private static final String[] LABELS={"Clear","Partly Cloudy","Overcast","Showers","Heavy Rain","Storm","Fog/Mist"};
    private static final float[] SHELF={.32f,.09f,.12f,2.2f};
    private static final float[] CUBE={.095f,.112f,.14f, .12f,.129f,.14f, .14f,.175f,.23f,
            .12f,.10f,.068f, .095f,.12f,.14f, .098f,.124f,.139f};
    private static final int ROOF=48;
    private static final float TILE=34;
    private final IslandClimate climate;
    private final ClimateField field;
    private final Weather light=new Weather();
    private final IslandLightning lightning=new IslandLightning();
    private final float[] cube=new float[CUBE.length], land=new float[4];
    private final float[] roof=new float[ROOF*ROOF];
    private final float[] layers={
            0,0,11.2f,.006f,.18f,TILE,26,0,0,.63f,0,0,1, .78f,.84f,.95f,.36f,0,0,0,
            4,0,0,.073f,0,21,16,0,0,0,0,0,2, .76f,.85f,.96f,.42f,0,0,0};
    private float roofX=Float.NaN, roofZ;
    private final int initialDay;
    private final float precipitationScale;

    /** Rain is already attenuated by exposure, 0 under a roof and 1 outdoors. Wind is in m/s in engine axes. */
    public record Sample(String county,String district,String state,float cloud,float rain,float wet,float fog,
                         float windX,float windZ,float celsius,float exposure,float visibility,float storm,
                         float dark,float rainbow,float red,float green,float blue) {
        public boolean seekShelter() { return rain>=.5f || storm>=.5f; }
    }

    public IslandWeather(Island island) {
        this(island,Long.getLong("paradiso.seed",DEFAULT_SEED),Integer.getInteger("paradiso.day",0),
                System.getProperty("paradiso.weather","auto"));
    }

    IslandWeather(Island island,long seed,int day,String weather) {
        if (day<0 || day>365000) throw new IllegalArgumentException("PARADISO review day");
        initialDay=day;
        climate=new IslandClimate(seed,State.override(weather));
        field=new ClimateField(island);
        var t=island.terrain;
        land[0]=t.x0; land[1]=t.z0; land[2]=t.x0+t.width; land[3]=t.z0+t.depth;
        precipitationScale=switch (System.getProperty("paradiso.quality","high").toLowerCase(Locale.ROOT)) {
            case "low" -> .48f;
            case "medium" -> .72f;
            case "ultra" -> 1.15f;
            default -> 1;
        };
        seek(START);
    }

    public void advance(double worldSeconds) { climate.advance(worldSeconds); }
    public void seek(float reviewHour) { climate.seek(initialDay*DAY+reviewHour*HOUR); }
    public void scrub(double hours) {
        double target=climate.seconds()+hours*HOUR;
        if (target<0) target+=Math.ceil(-target/DAY)*DAY;
        climate.seek(target);
    }
    public int day() { return climate.day(); }
    public float hour() { return climate.hour(); }
    public boolean wetSeason() { return climate.wetSeason(); }
    public void override(String name) { climate.force(State.override(name)); }
    public String override() { return climate.override()==null ? "auto" : climate.override().name().toLowerCase(Locale.ROOT).replace('_','-'); }
    public Map<String,Object> save() { return climate.save(); }
    public void restore(Map<String,Object> saved) { climate.restore(saved); }

    public Sample sample(float x,float y,float z,float exposure) {
        if (!Float.isFinite(x+y+z+exposure)) throw new IllegalArgumentException("PARADISO weather location");
        var s=field.at(x,z);
        float cloud=0, rain=0, fog=0, wind=0, dark=0, visibility=0, wet=0, storm=0, rainbow=0;
        float temp=0, red=0, green=0, blue=0, humidity=0;
        float warmth=(float)Math.cos((hour()-14.5)*Math.PI/12);
        float above=smooth(field.peak*1.35f,field.peak*2.3f,y);
        for (int i=0;i<climate.tracks.length;i++) {
            var t=climate.tracks[i];
            var zone=RULES.zones[i];
            float w=mix(s.weights[i],1f/IDS.length,above);
            cloud+=w*t.cloud;
            rain+=w*t.rain;
            fog+=w*t.fog;
            wet+=w*t.wet;
            storm+=w*t.storm;
            wind+=w*t.wind*zone.breeze();
            dark+=w*t.dark;
            visibility+=w*t.visibility;
            rainbow+=w*t.bow;
            temp+=w*(zone.mean()+zone.swing()*warmth);
            humidity+=w*zone.humidity();
            red+=w*zone.red(); green+=w*zone.green(); blue+=w*zone.blue();
        }
        float gust=gust();
        wind*=s.breeze*(1+.15f*gust);
        float angle=(float)(2.82+.21*Math.sin(climate.seconds()/3150)+.055*Math.sin(climate.seconds()/78));
        float windX=wind*(float)Math.cos(angle), windZ=wind*(float)Math.sin(angle);
        temp-=Math.max(y,0)*.0065f+rain*3.2f+cloud*1.6f;
        exposure=clamp(exposure);
        rain=clamp(rain*s.precipitation)*(1-above)*exposure;
        fog=clamp(fog*s.air)*(1-above);
        float haze=smooth(5,8,wind)*(1-smooth(.22f,.60f,humidity));
        fog=clamp(fog+.09f*haze*(1-above));
        wet=clamp(wet)*exposure;
        float sun=(float)Math.sin((hour()-6)*Math.PI/12);
        rainbow*=smooth(0,.12f,sun)*(1-smooth(.56f,.69f,sun));
        return new Sample(IDS[s.region],s.district,LABELS[climate.tracks[s.region].to.ordinal()],
                clamp(cloud),rain,wet,fog,windX,windZ,temp,exposure,clamp(visibility),clamp(storm),dark,
                clamp(rainbow),red,green,blue);
    }

    private float gust() {
        double t=climate.seconds()/15;
        return (float)(Math.sin(.79*t)*.60+Math.sin(t*1.7+.45)*.24+Math.sin(t*.153)*.16);
    }

    /** A changing observer must never drag a distant cloud or restart a flash. */
    private double windRun() {
        double distance=0;
        for (var t:climate.tracks) distance+=t.drift;
        return distance/climate.tracks.length;
    }

    IslandLightning.Strike strike() { return IslandLightning.strike(field,climate); }

    private void landingHeights(float x,float z) {
        float left=(float)Math.floor(x/6)*6-ROOF/2f+3, north=(float)Math.floor(z/6)*6-ROOF/2f+3;
        if (roofX==left && roofZ==north) return;
        roofX=left; roofZ=north;
        for (int j=0;j<ROOF;j++) for (int i=0;i<ROOF;i++) {
            float px=left+i+.5f, pz=north+j+.5f;
            float y=field.map.ground.height(px,pz);
            if (!Float.isFinite(y)) y=Island.SEA;
            float water=field.map.water(px,pz);
            roof[j*ROOF+i]=Float.isFinite(water) ? Math.max(y,water) : y;
        }
    }

    private void rain(RenderCommands cmd,Sample s,float x,float y,float z,float day,double dx,double dz) {
        landingHeights(x,z);
        float intensity=s.rain;
        layers[1]=Math.max(1,Math.round(19300*precipitationScale*intensity));
        // Miami gets sideways rain. The white picket fence across the lake was
        // my fault, though. Let the distant curtain carry most of the brightness.
        layers[3]=mix(.0058f,.0073f,intensity);
        layers[4]=mix(.058f,.094f,intensity);
        layers[7]=(float)(dx*layers[9]%TILE);
        layers[8]=(float)(dz*layers[9]%TILE);
        layers[16]=(.13f+.05f*intensity)/(float)Math.sqrt(precipitationScale);
        layers[21]=Math.round(2900*precipitationScale*intensity);
        float below=field.map.ground.height(x,z), water=field.map.water(x,z);
        if (Float.isFinite(water)) below=Float.isFinite(below) ? Math.max(below,water) : water;
        int count=Float.isFinite(below) && Math.abs(y-below)<14 && layers[21]>=1 ? 2 : 1;
        cmd.precip(s.windX,s.windZ,(float)(climate.seconds()/15%4096),.36f+.74f*day,layers,count);
    }

    /** All graphics passes use the same local observation. Survey overlays deliberately retain a neutral sky. */
    public void render(RenderCommands cmd,float x,float y,float z,float clock,boolean survey,int weatherBeam) {
        Sample s=sample(x,y,z,1);
        float hour=hour();
        double phase=(hour-6)*Math.PI/12;
        float sunY=(float)Math.sin(phase);
        float day=Math.clamp((sunY+.17f)*3.4f,.014f,1f);
        light.overcast=survey ? .12f : s.cloud;
        light.rain=survey ? 0 : s.rain;
        light.dark=survey ? 0 : s.dark;
        Look.Key sky=Look.at("tropica",hour,survey ? null : light);
        float[] horizon=sky.horizon(), grade=sky.tint();
        float density=.00023f+(survey ? 0 : s.fog*.00034f);
        var strike=survey ? null : strike();
        float flash=0;
        if (strike!=null) {
            float range=(float)Math.hypot(x-strike.x(),z-strike.z());
            flash=strike.pulse()*(1-smooth(100,3300,range));
            lightning.draw(cmd,weatherBeam,strike,climate.seed(),range);
        }
        cmd.env((float)Math.cos(phase),sunY,.39f,day,clock,light.rain,survey ? 0 : s.wet,0,light.overcast,
                flash,horizon[0],horizon[1],horizon[2],density,3150,6600,.026f,0,
                1,1,1,.018f*day,Float.NaN,0,0,.049f);
        cmd.sky(sky.zenith(),horizon,sky.sun(),sky.cloudLit(),sky.cloudDark(),1,sky.sunStrength(),true,
                Island.SEA,land,sky.seaShallow(),sky.seaDeep());
        float rough=survey ? 0 : clamp(.45f*s.storm+.48f*s.rain);
        float breeze=1+.15f*gust();
        cmd.ocean(survey ? 4.5f : s.windX/breeze,survey ? -2.7f : s.windZ/breeze,62000,.42f+.24f*rough,
                .78f+.10f*rough,.24f+.23f*rough,SHELF,.86f+.45f*rough,8.2f,null,0);
        for (int i=0;i<cube.length;i++) cube[i]=CUBE[i]*day*(1-light.dark*.62f);
        cmd.atmos(cube,1,sky.saturation(),1.025f,grade[0]*(survey ? 1 : s.red),
                grade[1]*(survey ? 1 : s.green),grade[2]*(survey ? 1 : s.blue));
        if (survey) return;
        cmd.foliage(s.windX,s.windZ,(float)(climate.seconds()/15%4096),clamp(.5f+.5f*gust()),180,345,0,null,0);
        field.update(climate.tracks);
        double run=windRun(), seconds=climate.seconds()/15;
        double dx=-run*.95-2*Math.sin(.51*seconds), dz=run*.31+16*Math.sin(.051*seconds);
        boolean falling=s.rain>.001f;
        if (falling) rain(cmd,s,x,y,z,day,dx,dz);
        cmd.climate(field.width,field.depth,land[0],land[1],land[2]-land[0],land[3]-land[1],field.peak,
                (float)(dx%16384),(float)(dz%16384),s.rainbow,field.pixels,
                falling ? ROOF : 0,falling ? roofX : 0,falling ? roofZ : 0,ROOF,roof);
    }
}
