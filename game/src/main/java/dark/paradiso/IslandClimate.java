package dark.paradiso;

import astratto.util.Json;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * One clock and one ordered stream of hourly events for the open sea and the four counties.
 * The event key is (world seed, zone, absolute hour). Observing a zone never consumes a draw.
 * Survey views can visit an earlier time without depending on which view was visited last.
 */
final class IslandClimate {
    enum State {
        CLEAR, PARTLY_CLOUDY, OVERCAST, SHOWERS, HEAVY_RAIN, STORM, FOG;

        static State override(String value) {
            String s=value.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
            return switch (s) {
                case "AUTO" -> null;
                case "FOG/MIST", "MIST" -> FOG;
                default -> valueOf(s);
            };
        }
    }

    static final String[] IDS={"PD","COUNTY-PC","COUNTY-VT","COUNTY-RS","COUNTY-SU"};
    private static final State[] STATES=State.values();
    static final double HOUR=3600, DAY=24*HOUR;
    static final int START=9;
    static final long DEFAULT_SEED=20070963L;

    record Target(float dry,float wet,float cloud,float rain,float fog,float wind,float dark,float visibility) {}
    record Zone(String id,float dryBias,float wetBias,float mean,float swing,float humidity,float breeze,
                float red,float green,float blue) {}

    /** Loaded once from authoritative map data. No shared-world or DevMap preset is altered. */
    static final class Rules {
        final int seasonDays, holdHours;
        final double retain, blend, soak, dry;
        final float windward, leeward;
        final Target[] targets=new Target[STATES.length];
        final Zone[] zones=new Zone[IDS.length];

        Rules() {
            Map<String,Object> data;
            try (var in=Island.asset("climate.json")) {
                data=Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) { throw new IllegalStateException("PARADISO climate",e); }
            seasonDays=(int)number(data,"seasonDays");
            holdHours=(int)number(data,"holdHours");
            retain=((Number)data.get("retain")).doubleValue();
            blend=number(data,"blendMinutes")*60;
            soak=number(data,"soakMinutes")*60;
            dry=number(data,"dryMinutes")*60;
            windward=number(data,"windward");
            leeward=number(data,"leeward");
            if (seasonDays<1 || holdHours<1 || retain<0 || retain>=1 || blend<=0 || blend>HOUR ||
                    soak<=0 || dry<=0 || windward<1 || leeward<=0 || leeward>1)
                throw new IllegalStateException("Invalid PARADISO climate timing or exposure");
            Map<?,?> presets=(Map<?,?>)data.get("states");
            for (State s:STATES) {
                var p=(Map<?,?>)presets.get(s.name());
                Target t=new Target(number(p,"dry"),number(p,"wet"),number(p,"cloud"),number(p,"rain"),
                        number(p,"fog"),number(p,"wind"),number(p,"dark"),number(p,"visibility"));
                if (t.dry<=0 || t.wet<=0 || t.wind<0 || t.visibility<=0 || t.visibility>1 ||
                        t.rain<0 || t.rain>1 || t.fog<0 || t.fog>1 || t.cloud<0 || t.cloud>1)
                    throw new IllegalStateException("Invalid climate target "+s);
                targets[s.ordinal()]=t;
            }
            zones[0]=new Zone(IDS[0],1,1,25,3,.72f,1,1,1,1);
            var counties=(Map<?,?>)data.get("counties");
            for (int i=1;i<zones.length;i++) {
                var p=(Map<?,?>)counties.get(IDS[i]);
                var t=(java.util.List<?>)p.get("tint");
                zones[i]=new Zone(IDS[i],number(p,"dryBias"),number(p,"wetBias"),number(p,"mean"),
                        number(p,"swing"),number(p,"humidity"),number(p,"breeze"),
                        ((Number)t.get(0)).floatValue(),((Number)t.get(1)).floatValue(),((Number)t.get(2)).floatValue());
            }
        }

        private static float number(Map<?,?> p,String key) {
            Object v=p.get(key);
            if (v instanceof Number n && Float.isFinite(n.floatValue())) return n.floatValue();
            throw new IllegalStateException("Invalid PARADISO climate value for "+key);
        }
    }

    static final Rules RULES=new Rules();

    /** Current endpoints plus integrals at the last complete hour. */
    static final class Track {
        State from, to;
        long changed, event;
        double draw, water, windRun;
        boolean rainbow;
        float cloud, rain, fog, wind, dark, visibility, storm, wet, bow;
        double drift;
    }

    final Track[] tracks=new Track[IDS.length];
    private long seed;
    private State forced;
    private long boundary;
    private double world, remainder;

    IslandClimate(long seed,State override) {
        this.seed=seed;
        forced=override;
        for (int i=0;i<tracks.length;i++) tracks[i]=new Track();
        reset();
    }

    static float mix(float a,float b,float t) { return a+t*(b-a); }
    static float clamp(float v) { return Math.clamp(v,0f,1f); }
    static float smooth(float x) { x=clamp(x); return x*x*(3-2*x); }
    static float smooth(float a,float b,float v) { return smooth((v-a)/(b-a)); }

    // One uniform variate per region and boundary. A retained state consumes no second
    // variate. Conditional on changing, map the remaining probability back into [0,1).
    static double variate(long seed,int region,long hour) {
        long z=seed+(region+1L)*0x9e3779b97f4a7c15L+hour*0x632be59bd9b4e019L;
        z=(z^(z>>>30))*0xbf58476d1ce4e5b9L;
        z=(z^(z>>>27))*0x94d049bb133111ebL;
        return ((z^(z>>>31))>>>11)*0x1.0p-53;
    }

    static double weight(int index,State state,boolean wet) {
        Zone z=RULES.zones[index];
        Target p=RULES.targets[state.ordinal()];
        double bias=p.rain==0 ? 1 : wet ? z.wetBias : z.dryBias;
        return (wet ? p.wet : p.dry)*bias;
    }

    static State pick(int region,boolean wet,State skip,double roll) {
        double sum=0;
        for (State state:STATES) if (state!=skip) sum+=weight(region,state,wet);
        double cursor=roll*sum;
        for (State state:STATES) if (state!=skip && (cursor-=weight(region,state,wet))<0) return state;
        throw new IllegalStateException("Climate weight total");
    }

    double seconds() { return world; }
    int day() { return (int)(world/DAY); }
    float hour() { return (float)((world%DAY)/HOUR); }
    long season() { return day()/RULES.seasonDays; }
    boolean wetSeason() { return (season()&1)!=0; }
    long seed() { return seed; }
    State override() { return forced; }

    void force(State state) {
        if (state==forced) return;
        double was=world;
        forced=state;
        reset();
        seek(was);
    }

    private void reset() {
        world=START*HOUR;
        boundary=START;
        remainder=0;
        for (int i=0;i<tracks.length;i++) {
            Track t=tracks[i];
            t.event=t.changed=START;
            t.draw=variate(seed,i,boundary);
            t.from=t.to=forced!=null ? forced : pick(i,false,null,t.draw);
            t.water=RULES.targets[t.to.ordinal()].rain>0 ? 1 : 0;
            t.windRun=0;
            t.rainbow=false;
        }
        evaluate();
    }

    /** World time is supplied by the session. No host clock, observer or render frequency enters a draw. */
    void advance(double seconds) {
        if (!Double.isFinite(seconds) || seconds<0) throw new IllegalArgumentException("world seconds");
        if (seconds==0) return;
        // Carry the rounding remainder between frames rather than losing fractional world ticks.
        double delta=seconds-remainder;
        double next=world+delta;
        double residual=(next-world)-delta;
        seek(next);
        remainder=residual;
    }

    void seek(double seconds) {
        if (!Double.isFinite(seconds) || seconds<0) throw new IllegalArgumentException("world time");
        if (seconds<world) reset();
        // A dawn survey on the initial day uses the initial draw, without replaying earlier boundaries.
        while ((boundary+1)*HOUR<=seconds) {
            long hour=boundary+1;
            boolean wet=(hour/(24L*RULES.seasonDays)&1)!=0;
            for (int i=0;i<tracks.length;i++) {
                Track t=tracks[i];
                accumulate(t,HOUR);
                t.water=t.wet;
                t.windRun=t.drift;
                if (forced!=null || hour-t.changed<RULES.holdHours) continue;
                t.event=hour;
                t.draw=variate(seed,i,hour);
                if (t.draw<RULES.retain) continue;
                t.changed=hour;
                t.from=t.to;
                t.to=pick(i,wet,t.from,(t.draw-RULES.retain)/(1-RULES.retain));
                t.rainbow=RULES.targets[t.from.ordinal()].rain>0 && RULES.targets[t.to.ordinal()].rain==0 &&
                        variate(seed^0x719d7bL,i,hour)<.28;
            }
            boundary=hour;
        }
        world=seconds;
        remainder=0;
        evaluate();
    }

    static float stormAt(Track t,double seconds) {
        return stormStrength(t,smooth((float)((seconds-t.changed*HOUR)/RULES.blend)));
    }

    private static float stormStrength(Track t,float blend) {
        return mix(t.from==State.STORM ? 1 : 0,t.to==State.STORM ? 1 : 0,blend);
    }

    private void evaluate() {
        double elapsed=world-boundary*HOUR;
        for (Track t:tracks) {
            Target a=RULES.targets[t.from.ordinal()], b=RULES.targets[t.to.ordinal()];
            double age=world-t.changed*HOUR;
            float blend=smooth((float)(age/RULES.blend));
            t.cloud=mix(a.cloud,b.cloud,blend);
            t.rain=mix(a.rain,b.rain,blend);
            t.fog=mix(a.fog,b.fog,blend);
            t.wind=mix(a.wind,b.wind,blend);
            t.dark=mix(a.dark,b.dark,blend);
            t.visibility=mix(a.visibility,b.visibility,blend);
            t.storm=stormStrength(t,blend);
            t.bow=t.rainbow ? smooth(.75f,1,blend)*(1-smooth(600,1500,(float)age)) : 0;
            accumulate(t,elapsed);
        }
    }

    /** Exact integral of the eased ramp within an hour. Catch-up and frame-by-frame play agree. */
    private void accumulate(Track t,double elapsed) {
        Target a=RULES.targets[t.from.ordinal()], b=RULES.targets[t.to.ordinal()];
        double ramp=boundary==t.changed ? Math.clamp(elapsed,0,RULES.blend) : 0;
        double u=ramp/RULES.blend;
        double old=ramp*(1-u*u*(1-.5*u));
        // The first sunrise predates the 9am draw. Let the clouds run backwards,
        // but don't let a negative drying time put puddles on a bone-dry beach.
        double dry=b.rain==0 ? Math.max(0,elapsed-(a.rain>0 ? ramp : 0)) : 0;
        double rain=Math.max(0,a.rain*old+b.rain*(elapsed-old));
        t.wet=(float)Math.max(0,Math.min(1,t.water+rain/RULES.soak)-dry/RULES.dry);
        t.drift=t.windRun+(a.wind*old+b.wind*(elapsed-old))/15;
    }

    /** Compact weather-only checkpoint. Field textures and particles are reconstructed on load. */
    Map<String,Object> save() {
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("seed",Long.toString(seed));
        out.put("override",forced==null ? "AUTO" : forced.name());
        out.put("seconds",world);
        out.put("remainder",remainder);
        out.put("season",season());
        out.put("hour",boundary);
        for (int i=0;i<tracks.length;i++) {
            Track t=tracks[i];
            out.put(IDS[i],Map.of("from",t.from.name(),"to",t.to.name(),"changed",t.changed,"event",t.event,
                    "draw",t.draw,"water",t.water,"windRun",t.windRun,"rainbow",t.rainbow));
        }
        return out;
    }

    void restore(Map<String,Object> saved) {
        long savedSeed=Long.parseLong((String)saved.get("seed"));
        State override=State.override((String)saved.get("override"));
        double seconds=read(saved,"seconds"), residual=read(saved,"remainder");
        long hour=(long)read(saved,"hour");
        if (seconds<0 || hour!=Math.max(START,(long)(seconds/HOUR)) ||
                (long)read(saved,"season")!=(long)(seconds/DAY)/RULES.seasonDays)
            throw new IllegalArgumentException("Invalid climate clock");
        Track[] incoming=new Track[tracks.length];
        for (int i=0;i<tracks.length;i++) {
            var p=(Map<?,?>)saved.get(IDS[i]);
            Track t=incoming[i]=new Track();
            t.from=State.valueOf((String)p.get("from"));
            t.to=State.valueOf((String)p.get("to"));
            t.changed=(long)read(p,"changed");
            t.event=(long)read(p,"event");
            t.draw=read(p,"draw");
            t.water=read(p,"water");
            t.windRun=read(p,"windRun");
            t.rainbow=Boolean.TRUE.equals(p.get("rainbow"));
            if (t.changed<START || t.changed>t.event || t.event>hour || t.water<0 || t.water>1 ||
                    t.draw!=variate(savedSeed,i,t.event) || t.windRun<0)
                throw new IllegalArgumentException("Invalid climate history "+IDS[i]);
        }
        seed=savedSeed;
        forced=override;
        world=seconds;
        remainder=residual;
        boundary=hour;
        System.arraycopy(incoming,0,tracks,0,incoming.length);
        evaluate();
    }

    private static double read(Map<?,?> data,String key) {
        if (data!=null && data.get(key) instanceof Number n && Double.isFinite(n.doubleValue())) return n.doubleValue();
        throw new IllegalArgumentException("Missing climate value "+key);
    }
}
