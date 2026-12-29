package dark.paradiso;

import rpg.ui.Ui2D;
import java.util.Locale;

/** In-engine survey overlay. Project the unrounded register against the same
 * north-up perspective and terrain used for the overhead capture. */
final class Survey {
    private final Ui2D ui;
    private final Island map;
    private int w,h;
    private float f;
    private static final int INK=0xff112029, WHITE=0xfffff4dc, BLUE=0xff7ee7f1, GOLD=0xffffcd71;
    private static final int[] COUNTY={0xffffbc68,0xff8af4d4,0xffe1beff,0xffff977b};
    static final float EAST=50, ALTITUDE=3820, FOV=52;

    Survey(Ui2D ui,Island map) { this.ui=ui; this.map=map; }

    void weather(int width,int height,Walker p) {
        float k=Math.min(width/960f,Math.min(1.25f,height/720f));
        if (p.statusTime>0) {
            float pad=15*k, size=17*k;
            float span=ui.width(p.status,size)+2*pad;
            ui.rect((width-span)/2,height-58*k,span,36*k,0xd30b202c);
            ui.centered(p.status,width*.5f,height-50*k,size,WHITE);
        }
        // The map and slope views have their own neutral light. A rain gauge
        // on a clear survey made me think I'd broken the clouds again.
        if (!p.readout || p.overlay!=0) return;
        var s=p.weather.sample(p.x,p.y,p.z,1);
        int minutes=Math.min(1439,(int)(p.hour*60));
        String region=s.county().equals("PD") ? "Open sea" : map.region(s.county()).name();
        String clock=String.format(Locale.ROOT,"%02d:%02d   /   Day %d   /   %s season%s",
                minutes/60,minutes%60,p.weather.day(),p.weather.wetSeason()?"Wet":"Dry",p.paused?"   /   Paused":"");
        float x=38*k, y=32*k;
        ui.rect(x-16*k,y-12*k,326*k,198*k,0xde0b202c);
        ui.rect(x-16*k,y-12*k,326*k,3*k,GOLD);
        ui.shadow(clock,x,y,14*k,GOLD);
        ui.shadow(region+"   /   "+s.state(),x,y+24*k,21*k,WHITE);
        ui.shadow(String.format(Locale.ROOT,"Wind %.1f m/s     Visibility %.0f%%",
                Math.hypot(s.windX(),s.windZ()),s.visibility()*100),x,y+59*k,15*k,BLUE);
        ui.shadow(String.format(Locale.ROOT,"Rain %.0f%%     Wet ground %.0f%%     Fog %.0f%%",
                s.rain()*100,s.wet()*100,s.fog()*100),x,y+82*k,14*k,WHITE);
        ui.rect(x,y+110*k,294*k,k,0x805196aa);
        ui.shadow("F6   Cycle weather       F7   Auto"+(p.weather.override().equals("auto")?"  (on)":""),x,y+124*k,14*k,GOLD);
        ui.shadow("[  ]   Time      P   Pause clock      H   Hide",x,y+150*k,14*k,WHITE);
    }

    void draw(int width,int height,Walker player) {
        w=width; h=height;
        f=.5f*h/(float)Math.tan(Math.toRadians(FOV*.5));
        int i=0;
        for (var region:map.regions) if (region.kind().equals("county")) {
            path(region.points(),3.4f,0xa0261925,true);
            path(region.points(),1.9f,COUNTY[i++],true);
        }
        for (var region:map.regions) if (region.kind().equals("district")) for (var ring:region.rings()) path(ring,1.5f,WHITE,true);
        path(map.coast.points(),1.56f,WHITE,true);
        path(map.lake.points(),1.5f,BLUE,true);
        for (var river:map.channels) path(river.path(),2,BLUE,false);
        for (var drain:CanalDrain.routes(map)) {
            double x=drain.inlet().x(),end=drain.outlet().z();
            for (double z=drain.inlet().z();z<end;z+=32)
                path(new Island.Point[]{new Island.Point(x,z),new Island.Point(x,Math.min(z+19,end))},1.7f,BLUE,true);
        }
        float k=Math.min(w/1600f,h/900f);
        if (w<1.53*h) k*=.68f;
        float margin=34*k, x=margin, y=margin;
        ui.rect(x,y,254*k,199*k,0xde0b202c);
        ui.rect(x,y,254*k,3*k,GOLD);
        ui.shadow("PARADISO",x+17*k,y+16*k,29*k,WHITE);
        ui.shadow("SURVEY   /   MAP "+map.mapVersion,x+18*k,y+55*k,13*k,GOLD);
        ui.shadow("10.000 km²   /   MSL 0 m",x+18*k,y+85*k,16*k,WHITE);
        ui.shadow("Mount Paradiso    480 m",x+18*k,y+112*k,16*k,WHITE);
        ui.shadow("Lake Eden              65 m",x+18*k,y+136*k,16*k,BLUE);
        ui.shadow("PHASE 01     SHADOW   "+Island.BUILD,x+18*k,y+171*k,11*k,0xffa6c7cb);
        i=0;
        for (var region:map.regions) if (region.kind().equals("county")) {
            String code=region.id().substring(7);
            var city=map.region(code);
            float cx=(float)(city.west()+city.east())*.5f, cz=(float)(city.north()+city.south())*.5f;
            label(city.name(),cx,cz,16*k,WHITE);
            float left=w-margin-223*k, top=margin+i*144*k;
            ui.rect(left,top,223*k,136*k,0xd8122935);
            ui.rect(left,top,3*k,136*k,COUNTY[i]);
            ui.shadow(region.name().toUpperCase(Locale.ROOT),left+15*k,top+11*k,18*k,COUNTY[i]);
            for (int j=1;j<=4;j++) {
                var r=map.region(code+"-D"+j);
                ui.shadow(r.id(),left+15*k,top+(20+21*j)*k,13*k,COUNTY[i]);
                ui.shadow(r.name(),left+70*k,top+(20+21*j)*k,14*k,WHITE);
            }
            i++;
        }
        for (var river:map.channels) if (!river.canal()) {
            var mid=river.path()[river.path().length/2];
            label(river.name(),(float)mid.x(),(float)mid.z(),12*k,BLUE);
        }
        label("Lake Eden",0,440,17*k,BLUE);
        label("Mount Paradiso",-102.5f,-502.5f,16*k,WHITE);
        float x0=margin+15*k, y0=h-margin-30*k;
        float bar=500*f/ALTITUDE;
        ui.rect(margin,y0-42*k,bar+32*k,77*k,0xc5122532);
        ui.shadow("N   /   500 m at MSL",x0,y0-29*k,13*k,WHITE);
        for (int b=0;b<4;b++) ui.rect(x0+b*bar/4,y0,bar/4,6*k,(b&1)==0 ? WHITE:GOLD);
        ui.shadow("EAST  +X     NORTH  -Z",x0,y0+13*k,10*k,WHITE);
        if (!player.fixed && map.terrain.contains(player.x,player.z)) {
            float scale=scale(player.x,player.z);
            float px=w*.5f+(player.x-EAST)*scale, py=h*.5f+player.z*scale;
            ui.rect(px-5,py-5,10,10,INK);
            ui.rect(px-3,py-3,6,6,GOLD);
        }
    }

    private void label(String name,float x,float z,float size,int color) {
        float scale=scale(x,z);
        float left=w*.5f+(x-EAST)*scale, top=h*.5f+z*scale;
        float width=ui.width(name,size)+size*1.24f;
        ui.rect(left-width/2,top-.87f*size,width,1.76f*size,0xe211222c);
        ui.centered(name,left,top-.58f*size,size,color);
    }

    private float surface(float x,float z) {
        float ground=map.terrain.height(x,z), water=map.water(x,z);
        return Float.isFinite(water) ? Math.max(water,ground) : ground;
    }

    private float scale(float x,float z) { return f/(ALTITUDE-surface(x,z)); }

    private void path(Island.Point[] line,float weight,int color,boolean ground) {
        float lastX=0,lastY=0;
        for (int i=1;i<line.length;i++) {
            var a=line[i-1]; var b=line[i];
            int n=Math.max(1,(int)Math.ceil(Math.hypot(b.x()-a.x(),b.z()-a.z())/6));
            for (int j=i==1?0:1;j<=n;j++) {
                float x=(float)(a.x()+j*(b.x()-a.x())/n), z=(float)(a.z()+j*(b.z()-a.z())/n);
                float y=ground ? surface(x,z) : map.water(x,z);
                if (!Float.isFinite(y)) y=map.terrain.height(x,z);
                float px=w*.5f+(x-EAST)*f/(ALTITUDE-y), py=h*.5f+z*f/(ALTITUDE-y);
                if (j>0) ui.line(lastX,lastY,px,py,weight,color);
                lastX=px; lastY=py;
            }
        }
    }
}
