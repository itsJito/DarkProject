package dark.paradiso;

import astratto.bridge.AstrattoNative;
import astratto.bridge.NativeRenderer;
import astratto.bridge.RenderCommands;
import astratto.terrain.HeightSurface;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/** The full island stays resident. Only the nearby patches switch to 1 m tessellation. */
final class IslandMeshes implements AutoCloseable {
    static final int PATCH = 128;
    private final NativeRenderer renderer;
    final int weatherBeam;
    private final IslandFlora flora;
    private final HeightSurface surface;
    private final HeightSurface.Tessellator tessellator;
    private final int nx, nz, tint, material, shelf, detail;
    private final int[] list, sizes, triangleCounts, levels;
    private final float[] midY;
    private final FloatBuffer verts = MemoryUtil.memAllocFloat((PATCH+1)*(PATCH+1)*10);
    private final IntBuffer elements = MemoryUtil.memAllocInt(PATCH*PATCH*6);
    private int count;
    int uploads, triangles;
    long bytes, transferred;
    private final float[] field = new float[4];

    IslandMeshes(Island map, NativeRenderer renderer) throws IOException {
        this.renderer = renderer;
        weatherBeam=renderer.mesh(rpg.render.Meshes.unitBox(),36);
        if (weatherBeam==0) throw new IllegalStateException(renderer.lastError());
        surface = map.terrain;
        tessellator = surface.new Tessellator(PATCH);
        nx = surface.width/PATCH; nz = surface.depth/PATCH;
        Outcrops rocks = new Outcrops(map);
        list = new int[nx*nz+map.channels.size()+1+rocks.batches()];
        sizes = new int[list.length];
        triangleCounts = new int[list.length];
        levels = new int[nx*nz];
        midY = new float[nx*nz];
        for (int z=0;z<nz;z++) for (int x=0;x<nx;x++)
            midY[z*nx+x] = surface.vertex(x*PATCH+PATCH/2,z*PATCH+PATCH/2);
        field[0] = surface.x0-map.fieldSpacing*.5f;
        field[1] = surface.z0-map.fieldSpacing*.5f;
        field[2] = map.fieldWidth*map.fieldSpacing;
        field[3] = map.fieldDepth*map.fieldSpacing;
        int mip = AstrattoNative.TEX_MIPMAP | AstrattoNative.TEX_MIP_LINEAR;
        tint = texture(map.pigment,map.fieldWidth,map.fieldDepth,mip);
        material = texture(map.material,map.fieldWidth,map.fieldDepth,mip);
        shelf = texture(map.shelf,map.fieldWidth,map.fieldDepth,0);
        try (InputStream src = Island.asset("relief.png")) {
            BufferedImage image = ImageIO.read(src);
            int w=image.getWidth(), d=image.getHeight();
            byte[] data = new byte[w*d*4];
            for (int y=0;y<d;y++) for (int x=0;x<w;x++) {
                int p = image.getRGB(x,y), i=(y*w+x)*4;
                data[i]=(byte)(p>>16); data[i+1]=(byte)(p>>8); data[i+2]=(byte)p; data[i+3]=(byte)(p>>24);
            }
            detail = texture(data,w,d,mip|AstrattoNative.TEX_REPEAT|AstrattoNative.TEX_ANISOTROPIC);
        }
        count = nx*nz;
        retain(map.coast.points(),2.25);
        retain(map.lake.points(),2.75);
        for (Island.Channel c : map.channels) retain(c.path(),c.width()*.5+2);
        buildLake(map);
        for (Island.Channel c : map.channels) buildChannel(c);
        for (int i=0;i<rocks.batches();i++) if (rocks.geometry(i,verts,elements)) {
            map.ground.index(verts,elements);
            put(count++, NativeRenderer.ROCK);
        }
        flora=new IslandFlora(map,renderer);
        bytes+=flora.meshBytes;
    }

    private int texture(byte[] data, int width, int height, int flags) {
        ByteBuffer buffer = MemoryUtil.memAlloc(data.length);
        try {
            int id = renderer.texture(AstrattoNative.TEX_2D,width,height,1,flags,buffer.put(data).flip());
            if (id == 0) throw new IllegalStateException(renderer.lastError());
            return id;
        } finally { MemoryUtil.memFree(buffer); }
    }

    private void retain(Island.Point[] points,double width) {
        for (int i=1;i<points.length;i++) {
            Island.Point a=points[i-1], b=points[i];
            double dx=b.x()-a.x(), dz=b.z()-a.z();
            int n=(int)Math.ceil(Math.hypot(dx,dz)*1.4);
            int k=(int)Math.ceil(width);
            for (int j=0;j<=n;j++) {
                int ix=(int)Math.round(a.x()+dx*j/n-surface.x0), iz=(int)Math.round(a.z()+dz*j/n-surface.z0);
                for (int x=-k;x<=k;x++) for (int z=-k;z<=k;z++) {
                    if (x*x+z*z <= width*width+1) tessellator.retain(ix+x,iz+z);
                }
            }
        }
    }

    private void put(int slot,int kind) {
        int newMesh=renderer.surface(kind,verts,elements);
        if (list[slot]!=0) renderer.release(AstrattoNative.RES_MESH,list[slot]);
        list[slot]=newMesh;
        triangles -= triangleCounts[slot];
        bytes -= sizes[slot];
        triangleCounts[slot] = elements.remaining()/3;
        sizes[slot] = 4*(verts.remaining()+elements.remaining());
        triangles += triangleCounts[slot];
        bytes += sizes[slot];
        uploads++;
        transferred+=sizes[slot];
    }

    /** The lake's registered convex ring, with the same MSL datum as the three joining channels. */
    private void buildLake(Island island) {
        var points = island.lake.points();
        verts.clear(); elements.clear();
        for (int i=0;i<points.length-1;i++) {
            var p=points[i];
            verts.put((float)p.x()).put(island.lakeY).put((float)p.z()).put(0).put(1).put(0);
            verts.put(0).put(0).put(0).put(1);
            if (i>=2) elements.put(0).put(i).put(i-1);
        }
        verts.flip(); elements.flip();
        put(count++, NativeRenderer.WATER);
    }

    private void buildChannel(Island.Channel channel) {
        Island.Point[] line=channel.path();
        float half=channel.width()*.5f;
        verts.clear(); elements.clear();
        for (int i=1;i<line.length;i++) {
            var a=line[i-1]; var b=line[i];
            double dx=b.x()-a.x(), dz=b.z()-a.z(), len=Math.hypot(dx,dz);
            double ux=dx/len, uz=dz/len, slope=(channel.levels()[i-1]-channel.levels()[i])/len;
            int slices=(int)Math.ceil(len/2.);
            for (int k=0;k<=slices;k++) {
                double t=k/(double)slices, x=a.x()+t*dx, z=a.z()+t*dz;
                double h=channel.levels()[i-1]-t*len*slope;
                double ox=-uz*half, oz=ux*half;
                // Both incident sections pass through the same bisector.
                if (k==0 && i>1 || k==slices && i+1<line.length) {
                    var q = k==0 ? line[i-2] : line[i+1];
                    double ax = k==0 ? x-q.x() : q.x()-x;
                    double az = k==0 ? z-q.z() : q.z()-z;
                    double l=Math.hypot(ax,az);
                    ax/=l; az/=l;
                    double m=half/(1+ax*ux+az*uz);
                    ox=-(az+uz)*m;
                    oz=(ax+ux)*m;
                }
                float speed=channel.canal() ? .14f : (float)(.57+3.9*slope);
                int base=verts.position()/10;
                for (int v=-1;v<=1;v++) {
                    verts.put((float)(x+v*ox)).put((float)h).put((float)(z+v*oz));
                    verts.put((float)(ux*slope)).put(1).put((float)(uz*slope));
                    verts.put((float)ux*speed).put((float)uz*speed).put(Math.abs(v)).put(1.5f);
                }
                if (k>0) for (int j=0;j<2;j++) {
                    int a0=base-3+j;
                    elements.put(a0).put(a0+1).put(a0+3).put(a0+1).put(a0+4).put(a0+3);
                }
            }
        }
        verts.flip(); elements.flip();
        put(count++, NativeRenderer.WATER);
    }

    void prepare(float x,float y,float z) {
        triangles-=flora.triangles;
        flora.prepare(x,y,z);
        triangles+=flora.triangles;
        uploads=flora.uploads;
        transferred=flora.transferred;
        for (int iz=0;iz<nz;iz++) for (int ix=0;ix<nx;ix++) {
            int tile=iz*nx+ix;
            float dx=Math.max(0,Math.abs(surface.x0+(ix+.5f)*PATCH-x)-PATCH*.5f);
            float dz=Math.max(0,Math.abs(surface.z0+(iz+.5f)*PATCH-z)-PATCH*.5f);
            float dy=Math.max(0,Math.abs(midY[tile]-y)-180);
            float r2=dx*dx+dz*dz+dy*dy;
            int prev=levels[tile];
            int level=r2 < (prev==1 ? 150*150 : 115*115) ? 1 :
                      r2 < (prev==2 ? 370*370 : 320*320) ? 2 :
                      r2 < (prev==3 ? 860*860 : 765*765) ? 3 : 4;
            if (level==prev) continue;
            float tolerance=switch (level) { case 1 -> 0; case 2 -> .105f; case 3 -> .41f; default -> 1.24f; };
            tessellator.mesh(ix*PATCH,iz*PATCH,tolerance,verts,elements);
            put(tile,NativeRenderer.TERRAIN);
            levels[tile]=level;
        }
    }

    void draw(RenderCommands cmd,int mode) {
        cmd.surfaces(tint,material,shelf,detail,field[0],field[1],field[2],field[3],list,count,mode);
    }

    @Override public void close() {
        flora.close();
        renderer.release(AstrattoNative.RES_MESH,weatherBeam);
        for (int id:list) if (id!=0) renderer.release(AstrattoNative.RES_MESH,id);
        for (int id:new int[]{tint,material,shelf,detail}) renderer.release(AstrattoNative.RES_TEXTURE,id);
        MemoryUtil.memFree(verts);
        MemoryUtil.memFree(elements);
    }
}
