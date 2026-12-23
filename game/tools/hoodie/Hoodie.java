import astratto.bridge.*;
import astratto.game.Game;
import dark.world.DevCity;
import dark.item.Guns;
import rpg.render.Gfx;
import rpg.Rpg;
import rpg.actor.Appearance;
import rpg.ai.Npc;
import rpg.animal.*;
import rpg.item.*;
import rpg.ui.*;
import static java.lang.Math.*;
import astratto.platform.Window;
import static astratto.bridge.AstrattoNative.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.*;
import org.lwjgl.system.MemoryUtil;

/** Offscreen reference suite. No image assets are read at render time. */
public class Hoodie  {
    static final String[] NAMES={"Bat","PhonePose","PhonePose2","PistolAim","Robbery","SniperPose","Stealth"};
    static final Path DEST=Path.of("../Asset Queue/Reference Photos/Visual Quality");
    static void save(NativeRenderer renderer,int w,int h,String name)throws Exception{
        var buf=MemoryUtil.memAlloc(w*h*4);
        BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        try {
            if(!renderer.readPixels(0,0,w,h,buf))throw new IllegalStateException(renderer.lastError());
            for(int y=h-1;y>=0;y--)for(int x=0;x<w;x++){
                int rgb=((buf.get()&255)<<16)|((buf.get()&255)<<8)|(buf.get()&255);
                buf.get();img.setRGB(x,y,rgb);
            }
        }finally{MemoryUtil.memFree(buf);}
        Path out=DEST.resolve(name+" - Hoodie.png");
        Path tmp=Files.createTempFile(DEST,"hoodie-",".tmp");
        try {
            if(!ImageIO.write(img,"png",tmp.toFile()))throw new IllegalStateException("PNG unavailable");
            Files.move(tmp,out,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{ Files.deleteIfExists(tmp); }
    }

    final List<Npc> subjects=new ArrayList<>();
    final Rpg g;
    final Gfx gfx;
    double x,y=DevCity.FLOOR,z,angle,dist=3.2,height=1.21,tilt,hour=22,fov=24;
    float aperture=1.45f;
    int id;
    Animal dog;
    Hoodie(Rpg g,Gfx gfx,int id){this.g=g;this.gfx=gfx;this.id=id;}
    // Positions relative to the subject, with positive depth toward the camera.
    float px(double right,double depth){return (float)(x+right*cos(angle)+depth*sin(angle));}
    float pz(double right,double depth){return (float)(z-right*sin(angle)+depth*cos(angle));}
    void entrance(String name,double offset,double distance){
        var place=DevCity.place(name);
        var door=place.doors.getFirst().cells()[0];
        angle=door[0]==place.x0?-PI/2:door[0]==place.x1?PI/2:door[1]==place.z0?PI:0;
        x=door[0]+.5;z=door[1]+.5;
        x=px(offset,distance);z=pz(offset,distance);
    }
    Npc person(double right,double depth,double yaw,int skin,int hair,int top,int color){
        var a=new Npc(75000L+id*10+subjects.size(),"Resident",Npc.Role.CITIZEN,"",px(right,depth),pz(right,depth));
        a.y=(float)y;
        a.restore();
        a.aimYaw=a.yaw=(float)(angle+PI+toRadians(yaw));
        var look=a.look=new Appearance();
        look.skin=skin;look.hair=hair;look.hairColor=0;look.beardColor=0;
        look.top=top;look.topColor=color;look.bottom=0;look.bottomColor=9;look.shoes=10;look.shoesColor=16;
        rpg.render.Faces.react(g,a,rpg.render.Faces.Mood.NEUTRAL,8);
        subjects.add(a);
        return a;
    }
    void equip(Npc actor,String key,float aim,float pitch,boolean suppressed){
        var held=new ItemStack(Objects.requireNonNull(Items.find(key),key),1);
        if(suppressed)Guns.setMod(held,"muzzle","suppressor");
        actor.eq.set(ItemDef.Slot.MAIN,held);
        actor.sheathed=false;actor.cs.aim=aim;actor.pitch=pitch;
    }
    void robber(double right,double depth,double yaw,boolean aiming){
        var a=person(right,depth,yaw,4,0,5,22);
        a.look.outer=Appearance.OUTER_JACKET;a.look.outerColor=23;
        a.look.mask=Appearance.MASK_BALACLAVA;a.look.maskColor=23;
        a.look.shoes=9;a.look.shoesColor=23;a.look.bottom=24;a.look.bottomColor=23;
        equip(a,"carbine_rifle",aiming?1:0,.06f,true);
    }
    void stage(){
        switch(id){
            case 0 -> {
                entrance("home_2",5.6,4.6);angle+=.55;hour=16.7; height=1.14; fov=28;
                var a=person(.3,0,10,8,7,5,6);
                a.aimYaw-=.58f;equip(a,"bat",0,0,false);
            }
            case 1 -> {
                var roof=DevCity.place("apartments");
                x=roof.x0+1.68;z=roof.z0+1.86;y+=roof.storeys*DevCity.STOREY+1;
                angle=2.46;hour=21.6;tilt=-.1;fov=27;height=1.2;
                var a=person(-.04,0,-37,3,2,16,9);
                a.phoneEar=true;a.phoneUp=1;a.look.beard=1;
            }
            case 2 -> {
                entrance("home_4",-1.15,3.7);height=1.02;tilt=.45;fov=35;
                var a=person(-.46,0,-33,8,7,13,1);
                a.seated=a.seatDown=a.phoneEar=true;a.phoneUp=1;
                dog=g.animals.display(Species.DOG,false,false,1,px(.48,.35),pz(.48,.35),(float)(angle+PI-.87));
                dog.y=(float)y;
            }
            case 3 -> {
                entrance("clubhouse",-2.1,5.4);angle+=.59;hour=23.2;fov=24;height=1.31;
                var a=person(-.09,0,78,3,2,13,16);a.look.beard=1;
                equip(a,"pistol",1,.07f,false);
            }
            case 4 -> {
                entrance("bank",0,3.4);hour=14;fov=35;height=1.04;tilt=.32;
                robber(-.61,.15,-5,true);robber(.76,-.66,-54,false);
                robber(-.21,-2.02,-12,false);robber(.44,-2.69,10,false);
            }
            case 5 -> {
                x=29;z=247;angle=2.63;hour=20.17;height=1.28;fov=26;
                var a=person(-.56,0,77,4,12,30,5);a.look.beard=1;
                equip(a,"heavy_sniper",1,0,true);Guns.setMod(a.eq.get(ItemDef.Slot.MAIN),"optic","hp_scope");
            }
            case 6 -> {
                entrance("home_8",1.5,5);hour=1;fov=28;
                var a=person(.68,0,-48,3,0,16,23);
                a.look.mask=Appearance.MASK_BALACLAVA;a.look.maskColor=23;a.look.bottomColor=23;
                equip(a,"pistol",0,-.34f,true);
                person(-.61,-3.7,15,3,12,1,21);
            }
            default -> throw new IllegalArgumentException();
        }
        g.player.x=(float)x;g.player.y=(float)y;g.player.z=(float)z;
        System.out.printf("%s at %.2f %.2f %.2f facing %.2f%n",NAMES[id],x,y,z,angle);
    }
    void draw(int w,int h,int i,int stress){
        double track=i<stress?.24*sin(i*.12):0, range=dist+(i<stress?.34*cos(i*.11):0);
        float dt=1f/60;
        double a=angle+track,pitch=atan2(tilt,range);
        gfx.fovDeg=(float)fov;
        gfx.camera((float)(x+range*sin(a)),(float)(y+height-tilt),(float)(z+range*cos(a)),
            (float)(-sin(a)*cos(pitch)),(float)sin(pitch),(float)(-cos(a)*cos(pitch)),w,h,dt);
        gfx.scene(g,dt,hour);
        for(var actor:subjects)gfx.human(actor,actor.look,dt,null);
        boolean night=hour<6||hour>18;
        float k=night?.47f:.67f;
        gfx.cmd.pointLight(px(-1.2,1.3),(float)y+2.24f,pz(-1.2,1.3),4,k,k*.92f,k*.87f,LIGHT_CONTACT);
        gfx.cmd.pointLight(px(1.4,-.72),(float)y+2.1f,pz(1.4,-.72),3,.53f,.81f,1.3f,LIGHT_CONTACT);
        gfx.cmd.lens(0,(float)range-.16f,i<stress?aperture*(1+i%4):aperture,11);
        gfx.frame(w,h);
    }
    void render(int w,int h,int frames,int stress)throws Exception{
        stage();
        long start=System.nanoTime();
        for(int i=0;i<frames+stress;i++){
            if(i==stress)start=System.nanoTime();
            draw(w,h,i,stress);
            if(gfx.last==null||gfx.last.modelsDrawn<1)throw new IllegalStateException("Empty frame "+i);
        }
        System.out.printf("%d moving frames, %d fixed, %.2f ms/frame submitted%n",stress,frames,(System.nanoTime()-start)*1e-6/frames);
        if(gfx.last==null||gfx.last.modelsDrawn==0)throw new IllegalStateException(gfx.renderer().lastError());
        save(gfx.renderer(),w,h,NAMES[id]);
        System.out.println(NAMES[id]+" "+gfx.last);
        if(dog!=null)g.animals.remove(dog);
    }
    public static void main(String[] args)throws Exception{
        int width=Integer.parseInt(args[0]),height=Math.round(width*394f/700);
        Window win=new Window();win.show=false;
        win.create("Hoodie 0.0.2.0",width,height);
        NativeEngine.Config cfg=new NativeEngine.Config();cfg.audioDevice=false;cfg.deterministic=true;
        try(var game=Game.create(cfg)){
            game.activate(DevCity.build(game.engine()));
            try(var gfx=new Gfx(game.engine(),width,height)){
                var g=game.add(new Rpg(game,"Preview",Appearance.henric(),true));
                g.ui=new Hud(g,gfx);g.ui.console.invisible=true;
                g.cfg.autoScale=false;g.cfg.depthOfField=true;g.cfg.quality=QUALITY_HIGH;
                gfx.findLamps(g.vox);g.time=11.6;
                for(var n:g.npcs)n.loaded=false;
                for(int i=0;i<NAMES.length;i++)if(args[2].equals("all")||Arrays.asList(args[2].split(",")).contains(NAMES[i]))
                    new Hoodie(g,gfx,i).render(width,height,Integer.parseInt(args[1]),Integer.parseInt(args[3]));
            }
        }finally{win.destroy();}
    }
}
