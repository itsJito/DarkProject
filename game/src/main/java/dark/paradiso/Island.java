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
    public static final String ID = "PARADISO", BUILD = "0.0.2.4";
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

    public record Region(String id, String kind, String name, Point[] points,
                         double west, double north, double east, double south) {
        Region(String id, String kind, String name, Point[] p) {
            this(id,kind,name,p, bound(p,true,1), bound(p,false,1), -bound(p,true,-1), -bound(p,false,-1));
        }

        private static double bound(Point[] pts, boolean x, int direction) {
            double min = Double.POSITIVE_INFINITY;
            for (Point p : pts) min = Math.min(min,direction*(x ? p.x : p.z));
            return min;
        }

        public boolean contains(double x,double z) {
            if (x<west || x>east || z<north || z>south) return false;
            boolean inside = false;
            for (int i=1;i<points.length;i++) {
                Point a = points[i-1], b = points[i];
                if ((a.z>z) != (b.z>z) && x < a.x+(b.x-a.x)*(z-a.z)/(b.z-a.z)) inside = !inside;
            }
            return inside;
        }

        public double area() {
            double sum = 0;
            for (int i=1;i<points.length;i++) {
                Point a = points[i-1], b = points[i];
                sum += a.x*b.z-a.z*b.x;
            }
            return Math.abs(sum)*.5;
        }
    }

    public record Channel(String name, Point[] path, float width, double[] levels, double[] beds, boolean canal) {
        public float heightAt(double x, double z) {
            double best = width*width*.25+1e-6;
            float height = Float.NaN;
            for (int i=1;i<path.length;i++) {
                Point a = path[i-1], b = path[i];
                double dx=b.x-a.x, dz=b.z-a.z, px=x-a.x, pz=z-a.z;
                double t = (px*dx+pz*dz)/(dx*dx+dz*dz);
                if (i==1 && t < -1e-6 || canal && i==path.length-1 && t>1.000001) continue;
                t = Math.clamp(t,0,1);
                px -= dx*t; pz -= dz*t;
                double d2 = px*px+pz*pz;
                if (d2 <= best) {
                    best = d2;
                    height = (float)(levels[i-1]+t*(levels[i]-levels[i-1]));
                }
            }
            return height;
        }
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
        for (Object row : (List<?>)register.get("features")) {
            Map<?,?> f = (Map<?,?>)row;
            Map<?,?> p = (Map<?,?>)f.get("properties"), g = (Map<?,?>)f.get("geometry");
            String id = (String)f.get("id"), kind = (String)p.get("kind"), name = (String)p.get("name");
            boolean polygon = g.get("type").equals("Polygon");
            List<?> coords = (List<?>)g.get("coordinates");
            if (polygon) coords = (List<?>)coords.get(0);
            Point[] points = coords.stream().map(c -> Point.fromEN((List<?>)c)).toArray(Point[]::new);
            if (polygon) {
                regions.add(new Region(id,kind,name,points));
                if (kind.equals("lake")) level = (float)num(p.get("surface"));
            } else {
                double[] surface = new double[points.length], bed = new double[points.length];
                List<?> profile = (List<?>)p.get("profile");
                for (int i=0;i<points.length;i++) {
                    List<?> station = (List<?>)profile.get(i);
                    surface[i] = num(station.get(0)); bed[i] = num(station.get(1));
                }
                channels.add(new Channel(name,points,(float)num(p.get("width")),surface,bed,kind.equals("canal")));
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
            terrain = new HeightSurface(w,d,x,z,-80,y);
            ground = new astratto.terrain.TriangleGround(terrain);
            pigment = field(in); material = field(in); shelf = field(in);
            if (in.read()!=-1) throw new IOException("Unexpected trailing terrain data");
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
