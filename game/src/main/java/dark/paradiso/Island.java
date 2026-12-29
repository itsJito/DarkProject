package dark.paradiso;

import astratto.terrain.HeightSurface;
import astratto.util.Json;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Loads the metric source once. All other code sees X,Y,Z. */
public final class Island {
    public static final String ID = "PARADISO", BUILD = "0.0.2.5";
    static final float SEA = 0;
    public final String mapVersion;
    public final HeightSurface terrain;
    public final astratto.terrain.TriangleGround ground;
    public final List<Region> regions = new ArrayList<>();
    public final List<Channel> channels = new ArrayList<>();
    public final Region coast, lake;
    public final float lakeY;
    public final int fieldWidth, fieldDepth, fieldSpacing;
    byte[] pigment, material, shelf;

    // A tree is a vertical obstacle rather than a walkable roof. Keep stem
    // footprints separate from TriangleGround so walkers can pass under limbs.
    private static final int CELL = 8;
    private record Stem(float x,float y,float z,float radius,float top,Stem next) {}
    private Stem[] stems;

    void clearStems() { stems = null; }

    void plantStem(float x,float y,float z,float radius,float height) {
        if (!terrain.contains(x,z)) throw new IllegalArgumentException("Stem outside PARADISO");
        int columns=terrain.width/CELL;
        if (stems==null) stems=new Stem[columns*(terrain.depth/CELL)];
        int index=Math.min(terrain.depth/CELL-1,(int)((z-terrain.z0)/CELL))*columns+
                  Math.min(columns-1,(int)((x-terrain.x0)/CELL));
        stems[index]=new Stem(x,y,z,radius,y+height,stems[index]);
    }

    /** Static trunks in the player's height interval. Leaves and grass bend freely. */
    public boolean trunkAt(float x,float feet,float z,float radius) {
        if (stems==null || !terrain.contains(x,z)) return false;
        int columns=terrain.width/CELL;
        int ix=(int)((x-terrain.x0)/CELL), iz=(int)((z-terrain.z0)/CELL);
        for (int j=Math.max(0,iz-1);j<=Math.min(terrain.depth/CELL-1,iz+1);j++) {
            for (int i=Math.max(0,ix-1);i<=Math.min(columns-1,ix+1);i++) {
                for (var s=stems[j*columns+i];s!=null;s=s.next) {
                    float dx=x-s.x, dz=z-s.z, r=radius+s.radius;
                    if (feet<s.top && feet+1.8f>s.y && dx*dx+dz*dz < r*r) return true;
                }
            }
        }
        return false;
    }

    public record Point(double x, double z) {
        static Point fromEN(List<?> pair) { return new Point(num(pair.get(0)), -num(pair.get(1))); }
    }

    public record Region(String id, String kind, String name, Point[] points, List<Point[]> rings,
                         double west, double north, double east, double south, double area) {
        // Map 3.3 includes both interior exclusions and a disconnected annex.
        // Keep each ring separate so the survey never draws a bridge across a gap.
        static Region load(String id,String kind,String name,List<?> polygons) {
            var rings = new ArrayList<Point[]>();
            double area=0;
            for (Object polygon:polygons) {
                boolean outer=true;
                for (Object ring:(List<?>)polygon) {
                    Point[] pts=((List<?>)ring).stream().map(c -> Point.fromEN((List<?>)c)).toArray(Point[]::new);
                    rings.add(pts);
                    double twice=0;
                    for (int i=1;i<pts.length;i++)
                        twice+=pts[i-1].x*pts[i].z-pts[i-1].z*pts[i].x;
                    area+=(outer ? .5 : -.5)*Math.abs(twice);
                    outer=false;
                }
            }
            Point[] p=rings.stream().flatMap(java.util.Arrays::stream).toArray(Point[]::new);
            return new Region(id,kind,name,rings.getFirst(),List.copyOf(rings),bound(p,true,1),
                    bound(p,false,1),-bound(p,true,-1),-bound(p,false,-1),area);
        }

        private static double bound(Point[] pts, boolean x, int direction) {
            double min = Double.POSITIVE_INFINITY;
            for (Point p : pts) min = Math.min(min,direction*(x ? p.x : p.z));
            return min;
        }

        public boolean contains(double x,double z) {
            if (x<west || x>east || z<north || z>south) return false;
            boolean inside = false;
            for (Point[] ring:rings) for (int i=1;i<ring.length;i++) {
                Point a = ring[i-1], b = ring[i];
                if ((a.z>z) != (b.z>z) && x < a.x+(b.x-a.x)*(z-a.z)/(b.z-a.z)) inside = !inside;
            }
            return inside;
        }

    }

    public record Channel(String name, Point[] path, float width, double[] levels, double[] beds, boolean canal,
                          ChannelSurface surface, boolean[] controls) {
        public float heightAt(double x,double z) { return surface.heightAt(x,z); }
    }

    private static double num(Object n) { return ((Number)n).doubleValue(); }

    static InputStream asset(String name) throws IOException {
        InputStream in = Island.class.getResourceAsStream("/maps/"+ID+"/"+name);
        if (in == null) throw new IOException("Missing PARADISO map asset "+name);
        return in;
    }

    public Island() throws IOException {
        Map<String,Object> register;
        try (InputStream src = asset("geography.geojson")) {
            register = Json.parseObject(new String(src.readAllBytes(), StandardCharsets.UTF_8));
        }
        if (!BUILD.equals(register.get("build")) || !ID.equals(register.get("map")))
            throw new IOException("PARADISO register revision");
        if (!(register.get("version") instanceof String version) || version.isBlank())
            throw new IOException("Missing PARADISO map version");
        mapVersion = version;
        float level = Float.NaN;
        // Resolve the shore polygons before fitting the ends of the rivers.
        for (boolean shores : new boolean[]{true,false}) for (Object row : (List<?>)register.get("features")) {
            Map<?,?> f = (Map<?,?>)row;
            Map<?,?> p = (Map<?,?>)f.get("properties"), g = (Map<?,?>)f.get("geometry");
            String id = (String)f.get("id"), kind = (String)p.get("kind"), name = (String)p.get("name");
            boolean multi = g.get("type").equals("MultiPolygon");
            boolean polygon = multi || g.get("type").equals("Polygon");
            if (polygon!=shores) continue;
            List<?> coords = (List<?>)g.get("coordinates");
            if (polygon) {
                regions.add(Region.load(id,kind,name,multi ? coords : List.of(coords)));
                if (kind.equals("lake")) level = (float)num(p.get("surface"));
            } else {
                Point[] points = coords.stream().map(c -> Point.fromEN((List<?>)c)).toArray(Point[]::new);
                double[] surface = new double[points.length], bed = new double[points.length];
                List<?> profile = (List<?>)p.get("profile");
                for (int i=0;i<points.length;i++) {
                    List<?> station = (List<?>)profile.get(i);
                    surface[i] = num(station.get(0)); bed[i] = num(station.get(1));
                }
                boolean[] controls=new boolean[points.length];
                if (p.get("controls") instanceof List<?> stations) {
                    for (Object index : stations) controls[(int)num(index)]=true;
                } else java.util.Arrays.fill(controls,true);
                float width=(float)num(p.get("width"));
                boolean canal=kind.equals("canal");
                Region start=!canal && surface[0]==level ? region("Great Lake") : null;
                Region end=canal ? null : region(surface[surface.length-1]==SEA ? "PD" : "Great Lake");
                channels.add(new Channel(name,points,width,surface,bed,canal,
                        new ChannelSurface(points,width,surface,canal,start,end),controls));
            }
        }
        coast = region("PD");
        lake = region("Great Lake");
        lakeY = level;
        try (InputStream in = new GZIPInputStream(new BufferedInputStream(asset("terrain.pdt"),65536),65536)) {
            ByteBuffer head = ByteBuffer.wrap(in.readNBytes(24)).order(ByteOrder.LITTLE_ENDIAN);
            if (head.getInt()!=0x31544450) throw new IOException("Bad terrain format");
            int w = head.getInt(), d = head.getInt();
            fieldSpacing = head.getInt();
            float x = head.getFloat(), z = head.getFloat();
            if (w!=4096 || d!=3584 || fieldSpacing!=2) throw new IOException("PARADISO grid dimensions");
            fieldWidth = w/fieldSpacing+1;
            fieldDepth = d/fieldSpacing+1;
            char[] y = new char[(w+1)*(d+1)];
            byte[] row = new byte[(w+1)*2];
            ByteBuffer b = ByteBuffer.wrap(row).order(ByteOrder.LITTLE_ENDIAN);
            for (int j=0;j<=d;j++) {
                if (in.readNBytes(row,0,row.length)!=row.length) throw new IOException("Truncated elevation row "+j);
                b.asCharBuffer().get(y,j*(w+1),w+1);
            }
            // A radial cut at the last survey point left a ring of bank
            // above the lake or sea. Reopen the submerged apron before
            // tessellation so rendering and foot contact share the bed.
            for (Channel c:channels) if (!c.canal()) {
                apron(c,c.path.length-1,y,w,d,x,z);
                if (c.levels[0]==lakeY) apron(c,0,y,w,d,x,z);
            }
            terrain = new HeightSurface(w,d,x,z,-80,y);
            ground = new astratto.terrain.TriangleGround(terrain);
            pigment = field(in); material = field(in); shelf = field(in);
            if (in.read()!=-1) throw new IOException("Unexpected trailing terrain data");
        }
    }

    private void apron(Channel c,int i,char[] grid,int w,int d,float x0,float z0) {
        Point a=c.path[i];
        double level=c.levels[i];
        Region shore=level==SEA ? coast : lake;
        int cx=(int)Math.round(a.x-x0),cz=(int)Math.round(a.z-z0);
        for (int j=Math.max(0,cz-24);j<=Math.min(d,cz+24);j++)
            for (int k=Math.max(0,cx-24);k<=Math.min(w,cx+24);k++) {
                double x=x0+k,z=z0+j,r=Math.hypot(x-a.x,z-a.z);
                if (r>=24 || shore.contains(x,z)!=(shore==lake)) continue;
                double distance=24;
                for (int s=1;s<shore.points.length;s++) {
                    Point u=shore.points[s-1],v=shore.points[s];
                    double dx=v.x-u.x,dz=v.z-u.z,len2=dx*dx+dz*dz;
                    if (len2==0) continue;
                    double t=Math.clamp(((x-u.x)*dx+(z-u.z)*dz)/len2,0.,1.);
                    distance=Math.min(distance,Math.hypot(x-u.x-t*dx,z-u.z-t*dz));
                }
                double depth=Math.max(.14*distance,Math.min(1.5,.65*(c.width*.5-r+distance)));
                int at=j*(w+1)+k;
                double cap=(level+80-Math.min(1.5,depth))*100;
                double blend=Math.clamp((24-r)/10,0.,1.);
                grid[at]=(char)Math.round(grid[at]+Math.min(0,cap-grid[at])*blend);
            }
    }

    private byte[] field(InputStream in) throws IOException {
        byte[] data = new byte[fieldWidth*fieldDepth*4];
        if (in.readNBytes(data,0,data.length)!=data.length) throw new IOException("Incomplete terrain material field");
        return data;
    }

    public Region region(String id) {
        return regions.stream().filter(p -> p.id.equals(id)).findFirst().orElseThrow();
    }

    public Region locate(String kind, float x, float z) {
        for (Region r : regions) if (r.kind.equals(kind) && r.contains(x,z)) return r;
        return null;
    }

    /** Mean water height in the channel, lake or open sea, NaN on dry ground. */
    public float water(float x, float z) {
        if (!coast.contains(x,z)) return SEA;
        if (lake.contains(x,z)) return lakeY;
        for (Channel c : channels) {
            float y = c.heightAt(x,z);
            if (Float.isFinite(y)) return y;
        }
        return Float.NaN;
    }
}
