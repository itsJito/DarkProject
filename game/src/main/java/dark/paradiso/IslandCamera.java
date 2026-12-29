package dark.paradiso;

import astratto.cam.AstrattoCam;
import astratto.cam.AstrattoCam.Angle;
import astratto.cam.AstrattoCam.Brief;
import astratto.cam.AstrattoCam.Role;
import astratto.cam.AstrattoCam.Shot;
import astratto.cam.AstrattoCam.Size;
import astratto.cam.AstrattoCam.Subject;
import java.util.List;
import java.util.Map;

/** Keep repeat photography locked to the survey. Let AstrattoCam scout additional
 * low, unobstructed views of the summit ridge and of water at each channel bank. */
final class IslandCamera implements AstrattoCam.Sight {
    private final Island island;
    private final AstrattoCam director = new AstrattoCam(this);
    private final float aspect;

    IslandCamera(Island island, int w, int h) {
        this.island = island;
        aspect = w / (float) h;
    }

    @Override public boolean solid(float x, float y, float z) {
        if (y > 520) return false;
        float ground = island.ground.height(x,z);
        if (!Float.isFinite(ground)) return y <= Island.SEA;
        return y <= ground || y < island.water(x,z) || island.trunkAt(x,y,z,.04f);
    }

    @Override public boolean clear(float x0,float y0,float z0,float x1,float y1,float z1) {
        int n = Math.clamp((int)Math.ceil(Math.hypot(x1-x0,z1-z0)/1.5),1,1800);
        for (int i=1; i<=n; i++) {
            float t=i/(float)n;
            if (solid(x0+(x1-x0)*t, y0+(y1-y0)*t, z0+(z1-z0)*t)) return false;
        }
        return true;
    }

    Shot frame(Paradiso.View v, Walker p) {
        p.place(v);
        Subject subject = switch(v.name()) {
            case "cam-strike" -> {
                // Don't summon a thunderstorm for the photographer. In fair weather
                // this stays a locked view across the lake, like the survey shots.
                var bolt=p.weather.strike();
                if (bolt==null || bolt.pulse()<.008f) yield null;
                yield new Subject("Strike "+bolt.event(),Role.LEAD,bolt.x(),bolt.y(),bolt.z(),
                        bolt.base()-bolt.y(),68,.28f,.96f);
            }
            case "cam-summit" -> new Subject("Mount Paradiso",Role.LEAD,-102.5f,480.5f,-502.5f,1,270,0,0);
            case "cam-emerald" -> {
                var river=island.channels.stream().filter(c -> c.name().equals("Esmerelda River")).findFirst().orElseThrow();
                int i=river.path().length/2;
                var a=river.path()[i];
                var b=river.path()[i+1];
                double dx=b.x()-a.x(),dz=b.z()-a.z(),length=Math.hypot(dx,dz);
                yield new Subject(river.name(),Role.LEAD,(float)a.x(),(float)river.levels()[i],(float)a.z(),
                        14,36,(float)(dx/length),(float)(dz/length));
            }
            case "cam-canal" -> {
                var c = island.channels.stream().filter(Island.Channel::canal).findFirst().orElseThrow();
                var a = c.path()[1];
                yield new Subject(c.name(),Role.LEAD,(float)a.x(),(float)c.levels()[1],(float)a.z(),4,3.5f,0,1);
            }
            case "cam-lake" -> new Subject(island.lake.name(),Role.LEAD,0,island.lakeY,440,140,360,0,1);
            default -> null;
        };
        Shot shot;
        if (subject!=null) {
            var size=v.name().equals("cam-strike") ? Size.FULL : Size.WIDE;
            var brief = new Brief(size,Angle.FRONT,p.fov,aspect,null,32);
            if (v.name().equals("cam-summit")) {
                // Frame the actual crest above centre with Lake Eden behind it.
                // A tall marker above the peak made an empty sky score perfectly.
                float x=subject.x(),z=subject.z();
                var ridge=new Brief(size,Angle.ANY,p.fov,aspect,null,32);
                shot=director.grade(x+176,663,z-405,x,388,z,List.of(subject),ridge,null);
            } else if (v.name().equals("cam-emerald")) {
                // The first scout gave us a lovely grove and no river. Aim
                // across the bend so both banks frame the current.
                float x=subject.x(),y=subject.y(),z=subject.z();
                float ex=x-subject.fz()*43+subject.fx()*9,ez=z+subject.fx()*43+subject.fz()*9;
                var riverBrief=new Brief(size,Angle.FRONT,p.fov,aspect,null,65);
                shot=director.grade(ex,y+30,ez,x,y,z,List.of(subject),riverBrief,null);
            } else shot=director.find(List.of(subject),brief,null);
            if (shot==null) throw new IllegalStateException("No clear camera for "+v.name());
            p.x=shot.ex(); p.y=shot.ey(); p.z=shot.ez();
            float dx=shot.lx()-p.x, dy=shot.ly()-p.y, dz=shot.lz()-p.z;
            p.yaw=(float)Math.toDegrees(Math.atan2(dx,-dz));
            p.pitch=(float)Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz)));
        } else {
            // An overhead map has no face or 180-degree rule. Keep it ungraded
            // instead of assigning an artificial portrait score to geography.
            double a=Math.toRadians(p.yaw), b=Math.toRadians(p.pitch);
            shot=new Shot(p.x,p.y,p.z,p.x+(float)(Math.sin(a)*Math.cos(b)),
                    p.y+(float)Math.sin(b),p.z-(float)(Math.cos(a)*Math.cos(b)),p.fov,-1,Map.of());
        }
        director.cutTo(shot);
        return director.current();
    }
}
