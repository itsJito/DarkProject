package dark.paradiso;

import java.util.Locale;
import static dark.paradiso.IslandClimate.*;

/** Run with the same class overlay and map as capture.py. No window or audio device required. */
public final class WeatherChecks {
    private static void check(boolean ok,String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    // A palm on the county line shouldn't feel a gust five minutes before
    // the rain reaches it. Follow the actual bytes the foliage shader reads.
    private static void stormFront(ClimateField field) {
        var c=new IslandClimate(DEFAULT_SEED,null);
        for (int h=START+1;h<=24*56;h++) {
            c.seek(h*HOUR);
            boolean landfall=false;
            for (int k=1;k<c.tracks.length;k++) {
                var t=c.tracks[k];
                landfall|=t.changed==h && t.to==State.STORM && RULES.targets[t.from.ordinal()].rain()==0;
            }
            if (!landfall) continue;
            field.update(c,0,0);
            byte[] start=field.pixels.clone(), last=start.clone();
            int plane=field.width*field.depth*4, largest=0;
            for (int tick=1;tick<=120;tick++) {
                c.advance(RULES.blend/120);
                field.update(c,0,0);
                for (int i=0;i<last.length;i++) {
                    int step=Math.abs((field.pixels[i]&255)-(last[i]&255));
                    largest=Math.max(largest,step);
                    if (step>6) throw new AssertionError("weather jumped "+step+" at "+i+" tick "+tick);
                    last[i]=field.pixels[i];
                }
            }
            int moving=0;
            for (int i=0;i<plane;i+=4)
                if (last[i+1]!=start[i+1] && last[plane+i+3]!=start[plane+i+3] &&
                        last[plane+i+2]!=start[plane+i+2]) moving++;
            check(moving>0,"storm did not update rain, wind and storm together");
            var restored=new IslandClimate(0,State.FOG);
            restored.restore(c.save());
            c.advance(HOUR);
            field.update(c,0,0);
            field.update(restored,0,0);
            check(java.util.Arrays.equals(last,field.pixels),"restored canopy field differs");
            System.out.printf("PASS hour %d storm front, 120 steps, %d cells changed together, max step %d/255%n",h,moving,largest);
            return;
        }
        throw new AssertionError("no dry county entered a storm");
    }

    private static void movingShowers(ClimateField field) {
        var c=new IslandClimate(DEFAULT_SEED,State.SHOWERS);
        field.update(c,0,0);
        byte[] start=field.pixels.clone();
        field.update(c,16384,-16384);
        check(java.util.Arrays.equals(start,field.pixels),"bank discontinuity across drift wrap");
        field.update(c,350,-122);
        int count=0;
        for (int i=0;i<field.width*field.depth*4;i+=4) {
            int rain=field.pixels[i+1]&255, cloud=field.pixels[i]&255;
            check(cloud>=Math.min(246,rain*1.18f-2),"rain without a cloud bank");
            if (Math.abs(rain-(start[i+1]&255))>24 && Math.abs(cloud-(start[i]&255))>12) count++;
        }
        check(count>field.width*field.depth/8,"showers stuck to county boundaries");
        c.force(State.CLEAR);
        field.update(c,350,-122);
        for(int i=1;i<field.width*field.depth*4;i+=4)
            check(field.pixels[i]==0,"clear air produced rain");
        System.out.printf("PASS %d cells with moving showers, dry sky and drift wrap%n",count);
    }

    private static void returnStrokes(ClimateField field) {
        var c=new IslandClimate(DEFAULT_SEED,null);
        // In automatic weather these fronts cross the strike cutoff between pulses.
        for (int event:new int[]{8041,15295,15961}) {
            double onset=IslandLightning.at(DEFAULT_SEED,event);
            c.seek(onset*15+.001);
            var first=IslandLightning.strike(field,c);
            check(first!=null && first.pulse()>.2f,"missing initial stroke "+event);
            c.seek((onset+.19)*15);
            var second=IslandLightning.strike(field,c);
            check(second!=null && second.pulse()>.1f && second.event()==first.event() &&
                    first.x()==second.x() && first.z()==second.z() && first.y()==second.y() &&
                    first.base()==second.base(),"return stroke moved or disappeared "+event);
            var restored=new IslandClimate(0,State.CLEAR);
            restored.restore(c.save());
            check(second.equals(IslandLightning.strike(field,restored)),"return stroke reload "+event);
            var skipped=new IslandClimate(DEFAULT_SEED,null);
            skipped.seek((onset+.19)*15);
            check(second.equals(IslandLightning.strike(field,skipped)),"jump to return stroke "+event);
        }
        System.out.println("PASS three automatic storm fronts, return strokes and reloads");
    }

    public static void main(String[] args) throws Exception {
        var map=new Island();
        var climate=new IslandClimate(DEFAULT_SEED,null);
        var field=new ClimateField(map);
        for (float y:new float[]{-2.45f,0,65,72.3456f,477.1234f}) {
            float liquid=IslandWeather.contact(y-1,y), dry=IslandWeather.contact(y,y-1);
            check(Math.abs(liquid-y)<.0021 && Math.abs(dry-y)<.0011,"contact height");
            check((Math.round(liquid*1000)&1)==1 && (Math.round(dry*1000)&1)==0,"contact material");
        }
        check(IslandWeather.contact(Float.NaN,0)==.001f,"offshore contact");
        var ridge=field.at(380,-620);
        var water=field.at(2200,0);
        float afternoon=ClimateField.heat(15), morning=ClimateField.dawn(5);
        check(ClimateField.localBank(ridge,.5f,afternoon,0)>.5f,"inland cloud buildup");
        check(ClimateField.localBank(ridge,.5f,0,morning)>.5f,"windward trade showers");
        check(ClimateField.localBank(water,.5f,afternoon,0)==.5f,"offshore convection");
        System.out.println("PASS solid and liquid contacts, dawn lift and inland afternoon growth");
        movingShowers(field);
        stormFront(field);
        returnStrokes(field);
        int changes=0;
        for (int h=START+1;h<=24*56;h++) {
            climate.seek(h*HOUR);
            check(climate.wetSeason()==(h>=24*28 && h<24*56),"season "+h);
            for (var t:climate.tracks) {
                if (t.changed!=h) continue;
                check(t.from!=t.to && t.rain==RULES.targets[t.from.ordinal()].rain(),"transition start");
                changes++;
            }
            climate.advance(300);
            var copy=new IslandClimate(0,State.FOG);
            copy.restore(climate.save());
            for (int i=0;i<IDS.length;i++) {
                var t=climate.tracks[i];
                var u=copy.tracks[i];
                check(t.wet==u.wet && t.rain==u.rain && t.drift==u.drift && t.bow==u.bow,"reload");
                if (t.changed==h) {
                    float a=RULES.targets[t.from.ordinal()].rain(), b=RULES.targets[t.to.ordinal()].rain();
                    check(Math.abs(t.rain-(a+b)*.5)<1.e-6,"rain midpoint");
                }
            }
        }
        check(changes>1000,"weather never changed");
        climate.force(State.STORM);
        for (int event=100;event<200;event++) {
            double time=IslandLightning.at(DEFAULT_SEED,event);
            climate.seek((time+.057)*15);
            var strike=IslandLightning.strike(field,climate);
            check(strike!=null && strike.event()==event && strike.pulse()>.2f,"missing stroke");
            float x=strike.x(), y=strike.y(), z=strike.z();
            check(y==map.ground.height(x,z) || y==map.water(x,z),"floating strike");
            var saved=climate.save();
            climate.advance(15);
            check(IslandLightning.strike(field,climate)==null,"lingering channel");
            climate.restore(saved);
            check(strike.equals(IslandLightning.strike(field,climate)),"strike changed on reload");
            if (event==191) System.out.printf(Locale.ROOT,"Event %d E %.1f N %.1f H %.1f at %.8f h%n",
                    event,x,-z,y,climate.hour());
        }
        climate.force(State.CLEAR);
        check(IslandLightning.strike(field,climate)==null,"strike in clear weather");
        var weather=new IslandWeather(map,DEFAULT_SEED,0,"auto");
        for (var state:State.values()) {
            weather.override(state.name());
            weather.seek(6.25f);
            var dawn=weather.sample(60,69,804,1);
            check(dawn.wet()==(RULES.targets[state.ordinal()].rain()>0 ? 1 : 0),"first dawn wetness "+state);
            var saved=weather.save();
            weather.advance(4*HOUR);
            weather.restore(saved);
            check(dawn.equals(weather.sample(60,69,804,1)),"first dawn restore "+state);
            weather.seek(START);
            var outside=weather.sample(60,69,804,1);
            var sheltered=weather.sample(60,69,804,0);
            check(sheltered.wet()==0 && sheltered.rain()==0,"roof leaked");
            check(outside.storm()==(state==State.STORM ? 1 : 0),"storm strength");
            check(Math.abs(outside.visibility()-RULES.targets[state.ordinal()].visibility())<1.e-6,"visibility");
            check(weather.sample(60,1350,804,1).rain()==0,"rain above clouds");
        }
        var camera=new IslandCamera(map,1280,720);
        var view=Paradiso.views().stream().filter(v->v.name().equals("cam-strike")).findFirst().orElseThrow();
        var player=new Walker(map,null);
        player.fixed=true;
        player.weather.override("storm");
        var shot=camera.frame(view,player);
        check(player.weather.strike()!=null && shot.score()>=.7f,"strike framing "+shot);
        player.weather.override("clear");
        check(camera.frame(view,player).score()==-1,"clear sky needs fixed framing");
        System.out.printf("PASS %d county/sea transitions, 56 days, 100 strikes, seven presets%n",changes);
    }
}
