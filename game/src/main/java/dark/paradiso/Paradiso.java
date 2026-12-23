package dark.paradiso;

import astratto.bridge.NativeEngine;
import astratto.bridge.NativeRenderer;
import astratto.bridge.RenderCommands;
import astratto.game.Game;
import astratto.math.Mat4;
import astratto.platform.Window;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import rpg.Main;
import rpg.render.Gfx;
import rpg.render.Look;
import rpg.world.WorldMap;
import static astratto.bridge.AstrattoNative.*;
import static org.lwjgl.glfw.GLFW.*;

/** PARADISO map session. No DevCity generation, population, profiles or save access. */
public final class Paradiso {
    private Paradiso() {}
    static final Path ROOT = Files.isDirectory(Path.of("../PARADISO")) ? Path.of("../PARADISO") : Path.of("PARADISO");
    static final Path RENDERS = ROOT.resolve("Renders"), QA = ROOT.resolve("QA/Phase_01");
    private static final float[] SHELF = {.32f,.09f,.12f,2.2f};
    private static final float[] LAND = {-2048,-1792,2048,1792};
    private static final float[] CUBE = {.095f,.112f,.14f, .12f,.129f,.14f, .14f,.175f,.23f, .12f,.10f,.068f, .095f,.12f,.14f, .098f,.124f,.139f};

    record View(String name,float east,float north,float height,boolean air,float yaw,float pitch,float fov,float hour) {
        static View load(String line) {
            String[] s=line.split(",");
            return new View(s[0],f(s[1]),f(s[2]),f(s[3]),s[4].equals("air"),f(s[5]),f(s[6]),f(s[7]),f(s[8]));
        }
        private static float f(String s) { return Float.parseFloat(s); }
    }

    static List<View> views() throws IOException {
        try (var input=Island.asset("cameras.csv")) {
            return new String(input.readAllBytes(),StandardCharsets.UTF_8).lines().skip(1)
                    .filter(s->!s.isBlank()).map(View::load).toList();
        }
    }

    private static String option(List<String> args,String key,String fallback) {
        int i=args.indexOf(key);
        return i<0 ? fallback : args.get(i+1);
    }

    public static void run(String[] argv) {
        List<String> args=Arrays.asList(argv);
        String pass=option(args,"--capture",null);
        if (pass!=null && !pass.matches("[A-Za-z0-9_-]+")) throw new IllegalArgumentException("Bad capture pass name");
        if (pass==null && args.contains("--hidden")) throw new IllegalArgumentException("Hidden PARADISO needs --capture");
        Window win=new Window();
        win.show=pass==null;
        win.appId="Shadow.DarkProject.Paradiso";
        win.create("DarkProject  |  PARADISO  |  "+Island.BUILD,Integer.getInteger("dark.width",1600),Integer.getInteger("dark.height",900));
        try {
            System.out.println("PARADISO "+Island.BUILD+" · Shadow · "+win.glInfo);
            if (!win.gl45) throw new IllegalStateException("OpenGL 4.5 required");
            long start=System.nanoTime();
            var cfg=new NativeEngine.Config();
            cfg.audioDevice=false;
            cfg.deterministic=pass!=null;
            try (Game game=Game.create(cfg)) {
                Island map=new Island();
                List<View> cameras=views();
                View spawn=cameras.stream().filter(c->c.name().equals("great-lake")).findFirst().orElseThrow();
                var session=WorldMap.activate(Island.ID,Island.ID,map.terrain.width,512,map.terrain.depth,0,
                        spawn.east(),-spawn.north(),(float)Math.toRadians(spawn.yaw()));
                session.ground(map.ground::height);
                // The existing scene owns the atmosphere, time, model, shadow and render passes.
                // The compatibility volume is empty. No island geometry is rasterised into cells.
                long scene=game.engine().createWorld(16,16,16,0,null,null,0);
                if (scene==0) throw new IllegalStateException(game.engine().lastError());
                game.activate(scene);
                Walker player=game.add(new Walker(map,win.input));
                player.place(spawn);
                try (Gfx gfx=new Gfx(game.engine(),win.width,win.height);
                     IslandMeshes meshes=new IslandMeshes(map,gfx.renderer())) {
                    System.out.printf(Locale.ROOT,"Map, native renderer and fields %.3f s%n",(System.nanoTime()-start)*1e-9);
                    var ui = new rpg.ui.Ui2D(gfx.renderer());
                    player.survey = new Survey(ui,map);
                    player.ui = ui;
                    try {
                    if (pass!=null) {
                        String filter=option(args,"--views","");
                        capture(win,game,gfx,meshes,player,cameras,pass,filter);
                    } else play(win,game,gfx,meshes,player,cameras);
                    } finally { ui.free(); }
                }
            }
        } catch (IOException e) { throw new IllegalStateException("PARADISO load",e); }
        finally { win.destroy(); }
    }

    private static void capture(Window w,Game game,Gfx gfx,IslandMeshes mesh,Walker p,List<View> views,String pass,String names) throws IOException {
        p.fixed=true;
        Path folder=RENDERS.resolve(pass);
        Files.createDirectories(folder);
        Files.createDirectories(QA);
        int frames=Integer.getInteger("paradiso.frames",20);
        List<String> requested=Arrays.asList(names.split(","));
        int taken=0;
        try (PrintWriter log=new PrintWriter(Files.newBufferedWriter(QA.resolve(pass+".csv"),StandardCharsets.UTF_8))) {
            log.println("build,phase,pass,camera,E,N,eye_H,yaw,pitch,fovY,hour,width,height,triangles,resident_mesh_bytes,uploads,upload_bytes,prepare_ms,cpu_ms,gpu_ms");
            for (View v:views) {
                if (!names.isEmpty() && !requested.contains(v.name)) continue;
                taken++;
                p.place(v);
                p.overlay=v.name().equals("atlas") ? 1 : v.name().equals("slopes") ? 2 : 0;
                long at=System.nanoTime();
                mesh.prepare(p.x,p.y,p.z);
                double ms=(System.nanoTime()-at)*1.e-6;
                NativeRenderer.Stats stats=null;
                for (int i=0;i<frames;i++) {
                    w.poll();
                    if (!game.tick(1f/60)) throw new IllegalStateException("Island tick");
                    stats=frame(w,game,gfx,mesh,p,1f/60);
                    if (i==frames-1) Main.shot(gfx,w.width,w.height,folder.resolve(v.name+".png").toFile());
                    w.swap();
                    w.input.endFrame();
                }
                if (stats==null || !Files.isRegularFile(folder.resolve(v.name+".png"))) throw new IOException("Missing "+v.name);
                log.printf(Locale.ROOT,"%s,1,%s,%s,%.4f,%.4f,%.4f,%.3f,%.3f,%.3f,%.3f,%d,%d,%d,%d,%d,%d,%.3f,%.3f,%.3f%n",
                        Island.BUILD,pass,v.name,p.x,-p.z,p.y,p.yaw,p.pitch,p.fov,p.hour,w.width,w.height,
                        mesh.triangles,mesh.bytes,mesh.uploads,mesh.transferred,ms,stats.cpuMs,stats.gpuMs);
                log.flush();
                System.out.printf(Locale.ROOT,"%s %d triangles, %.2f MiB, %.2f ms prepare, %.2f ms GPU%n",
                        v.name,mesh.triangles,mesh.bytes/1048576.,ms,stats.gpuMs);
            }
        }
        if (taken==0 || !names.isEmpty() && taken!=requested.size()) throw new IOException("Unknown camera "+names);
    }

    private static void play(Window w,Game game,Gfx gfx,IslandMeshes mesh,Walker p,List<View> views) {
        w.setCursorLocked(true);
        long prev=System.nanoTime();
        int view=0;
        while (!w.shouldClose()) {
            w.poll();
            long now=System.nanoTime();
            float dt=Math.clamp((now-prev)*1e-9f,.0001f,.075f);
            prev=now;
            if (w.input.keyPressed(GLFW_KEY_ESCAPE)) break;
            if (w.input.keyPressed(GLFW_KEY_TAB)) p.place(views.get(view++%views.size()));
            if (!game.tick(dt)) throw new IllegalStateException(game.engine().lastError());
            mesh.prepare(p.x,p.y,p.z);
            frame(w,game,gfx,mesh,p,dt);
            if (w.input.keyPressed(GLFW_KEY_F12)) Main.shot(gfx,w.width,w.height,
                    RENDERS.resolve("explore/"+System.currentTimeMillis()+".png").toFile());
            w.swap(); w.input.endFrame();
        }
    }

    private static NativeRenderer.Stats frame(Window w,Game game,Gfx gfx,IslandMeshes meshes,Walker p,float dt) {
        final float aspect=w.width/(float)Math.max(w.height,1);
        final float far=14600, near=p.y>700 ? 12 : p.y>40 && p.fly ? 1.1f : .165f;
        double a=Math.toRadians(p.yaw), b=Math.toRadians(p.pitch);
        float ux=(float)(Math.sin(a)*Math.cos(b)), uy=(float)Math.sin(b), uz=-(float)(Math.cos(a)*Math.cos(b));
        float fov=(float)Math.toRadians(p.fov);
        Mat4 view=new Mat4();
        if (Math.abs(p.pitch)>89.99f) view.lookAt(p.x,p.y,p.z,p.x,p.y-1,p.z,0,0,-1);
        else view.lookAt(p.x,p.y,p.z,p.x+ux,p.y+uy,p.z+uz,0,1,0);
        Mat4 proj=new Mat4().perspective(fov,aspect,near,far);
        boolean atlas=p.overlay==1;
        if (atlas) {
            view.lookAt(Survey.EAST,Survey.ALTITUDE,0,Survey.EAST,0,0,0,0,-1);
            fov=(float)Math.toRadians(Survey.FOV);
            proj.perspective(fov,aspect,12,far);
        }
        RenderCommands cmd=gfx.cmd;
        cmd.world(game.world());
        cmd.quality(QUALITY_HIGH,PASS_GTAO|PASS_SSR|PASS_TAA|PASS_BLOOM,1);
        if (atlas) cmd.camera(view.m,proj.m,proj.m,Survey.EAST,Survey.ALTITUDE,0,0,-1,0,fov,aspect,12,far,6000,dt,p.reset);
        else cmd.camera(view.m,proj.m,proj.m,p.x,p.y,p.z,ux,uy,uz,fov,aspect,near,far,6000,dt,p.reset);
        p.reset=false;
        Look.Key sky=Look.at("tropica",p.hour,null);
        float[] horizon=sky.horizon(), grade=sky.tint();
        double phase=(p.hour-6)*Math.PI/12;
        float sunY=(float)Math.sin(phase);
        float day=Math.clamp((sunY+.17f)*3.4f,.014f,1f);
        cmd.env((float)Math.cos(phase),sunY,.39f,day,p.clock,0,0,0,.12f,0,
                horizon[0],horizon[1],horizon[2],.00023f,3150,6600,.026f,0,
                1,1,1,.018f*day,Float.NaN,0,0,.049f);
        cmd.sky(sky.zenith(),horizon,sky.sun(),sky.cloudLit(),sky.cloudDark(),1,sky.sunStrength(),true,
                Island.SEA,LAND,sky.seaShallow(),sky.seaDeep());
        cmd.ocean(4.5f,-2.7f,62000,.42f,.78f,.24f,SHELF,.86f,8.2f,null,0);
        float[] cube=CUBE.clone();
        for (int i=0;i<cube.length;i++) cube[i]*=day;
        cmd.atmos(cube,1,sky.saturation(),1.025f,grade[0],grade[1],grade[2]);
        meshes.draw(cmd,p.overlay);
        if (atlas) { p.ui.begin(cmd); p.survey.draw(w.width,w.height,p); p.ui.end(); }
        var stats=gfx.frame(w.width,w.height);
        if (stats==null) throw new IllegalStateException(gfx.renderer().lastError());
        return stats;
    }
}
