package dark.paradiso;

import astratto.game.GameContext;
import astratto.game.GameModule;
import astratto.platform.Input;
import static org.lwjgl.glfw.GLFW.*;

/** Player contact in the island's metric coordinate frame. Fly mode is a survey tool. */
final class Walker implements GameModule {
    static final float EYE = 1.65f, HEIGHT = rpg.actor.Body.MALE.height;
    static final float RADIUS = .28f;
    final Island island;
    final IslandWeather weather;
    private static final String[] CONDITIONS={"auto","clear","partly-cloudy","overcast","showers","heavy-rain","storm","fog"};
    private static final boolean ANIMATE=Boolean.getBoolean("paradiso.animate");
    private static final String HOUR=System.getProperty("paradiso.hour");
    boolean readout=Boolean.getBoolean("paradiso.readout"),paused;
    float statusTime;
    String status="";
    int quality=switch (System.getProperty("paradiso.quality","high")) {
        case "low" -> 0;
        case "medium" -> 1;
        case "ultra" -> 3;
        default -> 2;
    };
    private final Input input;
    float x,y,z,yaw,pitch,hour=9.4f,fov=62, rise;
    boolean fly, fixed, reset=true, swimming;
    float clock;
    int overlay;
    Survey survey;
    rpg.ui.Ui2D ui;

    Walker(Island island,Input input) {
        this.island=island;
        this.input=input;
        weather=new IslandWeather(island);
    }

    void place(Paradiso.View view) {
        x=view.east(); z=-view.north(); fly=view.air();
        y=fly ? view.height() : island.ground.height(x,z)+view.height();
        if (fixed || clock==0) {
            weather.seek(fixed && HOUR!=null ? Float.parseFloat(HOUR) : view.hour());
            clock=21;
        }
        hour=weather.hour(); fov=view.fov(); yaw=view.yaw(); pitch=view.pitch();
        rise=0; reset=true; swimming=false;
        if (!fly) waterContact();
        overlay=switch(view.name()) { case "atlas" -> 1; case "slopes" -> 2; default -> 0; };
    }

    void tell(String message) { status=message; statusTime=3; }

    private void waterContact() {
        float surface=island.water(x,z);
        if (Float.isFinite(surface) && surface-island.ground.height(x,z)>1.34f) {
            y=Math.max(y,surface+.35f);
            swimming=true;
        }
    }

    void elapse(float dt) {
        clock+=dt;
        weather.advance(dt*15.);
        hour=weather.hour();
    }

    @Override public void update(GameContext ctx,float dt) {
        if (fixed) {
            if (ANIMATE) elapse(dt);
            return;
        }
        statusTime=Math.max(0,statusTime-dt);
        if (input.keyPressed(GLFW_KEY_H)) readout=!readout;
        if (input.keyPressed(GLFW_KEY_P)) { paused=!paused; tell(paused ? "Clock paused" : "Clock running"); }
        if (input.keyPressed(GLFW_KEY_M)) { overlay=(overlay+1)%3; reset=true; }
        if (input.keyPressed(GLFW_KEY_F6) || input.keyPressed(GLFW_KEY_F7)) {
            int next=(java.util.List.of(CONDITIONS).indexOf(weather.override())+1)%CONDITIONS.length;
            weather.override(input.keyPressed(GLFW_KEY_F7) ? "auto" : CONDITIONS[next]);
            tell("Weather   /   "+weather.override().replace('-',' '));
            reset=true;
        }
        if (overlay==1) return;
        if (!paused) elapse(dt);
        int scrub=(input.keyDown(GLFW_KEY_RIGHT_BRACKET)?1:0)-(input.keyDown(GLFW_KEY_LEFT_BRACKET)?1:0);
        if (scrub!=0) { weather.scrub(scrub*dt*.8); hour=weather.hour(); }
        yaw += (float)input.dx*.113f;
        pitch = Math.clamp(pitch-(float)input.dy*.113f,-89.5f,89.5f);
        fov = Math.clamp(fov-(float)input.scroll*3,29,90);
        if (input.keyPressed(GLFW_KEY_F)) {
            if (fly && !island.terrain.contains(x,z)) {
                tell("Return above the island to land");
                return;
            }
            if (fly && island.trunkAt(x,island.ground.height(x,z),z,RADIUS)) {
                tell("Move clear of the trunk to land");
                return;
            }
            fly=!fly;
            swimming=false;
            if (!fly) { y=island.ground.height(x,z)+EYE; waterContact(); }
            rise=0; reset=true;
        }
        float forward=axis("forward","back"),right=axis("right","left");
        float len=Math.max(1,(float)Math.hypot(forward,right));
        float speed=fly ? (input.down("sprint") ? 205 : 41) : swimming ? 2.0f : input.down("sprint") ? 5.4f : 2.05f;
        float a=(float)Math.toRadians(yaw), sn=(float)Math.sin(a), cs=(float)Math.cos(a);
        float sx=(forward*sn+right*cs)*speed/len, sz=(-forward*cs+right*sn)*speed/len;
        if (fly) {
            x=Math.clamp(x+sx*dt,-5000,5000);
            z=Math.clamp(z+sz*dt,-5000,5000);
            float floor=island.ground.height(x,z), water=island.water(x,z);
            if (!Float.isFinite(floor)) floor=Island.SEA;
            if (Float.isFinite(water)) floor=Math.max(floor,water);
            y=Math.clamp(y+axis("jump","crouch")*speed*dt,floor+.42f,5500);
        } else move(sx,sz,input.pressed("jump"),dt);
    }

    private float axis(String positive,String negative) {
        return (input.down(positive)?1:0)-(input.down(negative)?1:0);
    }

    private boolean canStep(float ground,float nx,float nz) {
        float next=island.ground.height(nx,nz);
        if (!Float.isFinite(next)) return false;
        float feet=Math.max(ground,y-EYE);
        return next-feet<=Math.hypot(nx-x,nz-z)*1.12+.001 &&
               !island.trunkAt(nx,Math.max(feet,next),nz,RADIUS);
    }

    void move(float sx,float sz,boolean jump,float dt) {
        int n=Math.max(1,(int)Math.ceil(dt*90));
        float step=dt/n;
        // Round the displacement once per frame. Adding tiny steps directly
        // to a kilometre-scale coordinate used to change our walking speed.
        float startX=x,startZ=z;
        int movedX=0,movedZ=0;
        for (int part=0;part<n;part++) {
            float nx=startX+sx*dt*(movedX+1)/n, nz=startZ+sz*dt*(movedZ+1)/n;
            float ground=island.ground.height(x,z);
            // Test takeoff at the planted foot. The first downhill sprint
            // substep can already be several centimetres below it.
            if (part==0 && jump && !swimming && rise<=0 && y<=ground+EYE+.015f) rise=4.6f;
            if (canStep(ground,nx,nz)) {
                movedX++; movedZ++;
            } else if (sx!=0 && sz!=0) {
                // A shoulder brushing a palm shouldn't stop the whole walk.
                if (Math.abs(sx)>Math.abs(sz) && canStep(ground,nx,z)) movedX++;
                else if (canStep(ground,x,nz)) movedZ++;
                else if (canStep(ground,nx,z)) movedX++;
            }
            x=startX+sx*dt*movedX/n;
            z=startZ+sz*dt*movedZ/n;
            ground=island.ground.height(x,z);
            float water=island.water(x,z);
            swimming=water-ground>1.34f && y<=water+.45f;
            if (swimming) {
                y=Math.max(ground+EYE,water+.35f);
                rise=0;
            } else {
                rise-=step*9.81f;
                y+=step*rise;
                if (y<ground+EYE) { y=ground+EYE; rise=0; }
            }
        }
    }
}
