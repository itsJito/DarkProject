package dark.paradiso;

import astratto.game.GameContext;
import astratto.game.GameModule;
import astratto.platform.Input;
import static org.lwjgl.glfw.GLFW.*;

/** Player contact in the island's metric coordinate frame. Fly mode is a survey tool. */
final class Walker implements GameModule {
    static final float EYE = 1.65f, HEIGHT = rpg.actor.Body.MALE.height;
    private final Island island;
    private final Input input;
    float x,y,z,yaw,pitch,hour=9.4f,fov=62, rise;
    boolean fly, fixed, reset=true, swimming;
    float clock;
    int overlay;
    Survey survey;
    rpg.ui.Ui2D ui;

    Walker(Island island,Input input) { this.island=island; this.input=input; }

    void place(Paradiso.View view) {
        x=view.east(); z=-view.north(); fly=view.air();
        y=fly ? view.height() : island.ground.height(x,z)+view.height();
        hour=view.hour(); fov=view.fov(); yaw=view.yaw(); pitch=view.pitch();
        rise=0; clock=21; reset=true;
    }

    @Override public void update(GameContext ctx,float dt) {
        if (fixed) return;
        clock+=dt;
        yaw += (float)input.dx*.113f;
        pitch = Math.clamp(pitch-(float)input.dy*.113f,-89.5f,89.5f);
        fov = Math.clamp(fov-(float)input.scroll*3,29,90);
        if (input.keyPressed(GLFW_KEY_F)) {
            fly=!fly;
            if (!fly) y=island.ground.height(x,z)+EYE;
            rise=0; reset=true;
        }
        if (input.keyPressed(GLFW_KEY_M)) { overlay=(overlay+1)%3; reset=true; }
        if (overlay==1) return;
        if (input.keyDown(GLFW_KEY_RIGHT_BRACKET)) hour=(hour+dt*.8f)%24;
        if (input.keyDown(GLFW_KEY_LEFT_BRACKET)) hour=(hour+24-dt*.8f)%24;
        float forward=axis("forward","back"),right=axis("right","left");
        float len=Math.max(1,(float)Math.hypot(forward,right));
        float speed=fly ? (input.down("sprint") ? 205 : 41) : swimming ? 2.0f : input.down("sprint") ? 5.4f : 2.05f;
        float a=(float)Math.toRadians(yaw), sn=(float)Math.sin(a), cs=(float)Math.cos(a);
        float sx=(forward*sn+right*cs)*speed/len, sz=(-forward*cs+right*sn)*speed/len;
        if (fly) {
            x=Math.clamp(x+sx*dt,island.terrain.x0+2,island.terrain.x0+island.terrain.width-2);
            z=Math.clamp(z+sz*dt,island.terrain.z0+2,island.terrain.z0+island.terrain.depth-2);
            y=Math.clamp(y+axis("jump","crouch")*speed*dt,island.ground.height(x,z)+.42f,5500);
        } else move(sx,sz,input.pressed("jump"),dt);
    }

    private float axis(String positive,String negative) {
        return (input.down(positive)?1:0)-(input.down(negative)?1:0);
    }

    void move(float sx,float sz,boolean jump,float dt) {
        int n=Math.max(1,(int)Math.ceil(dt*90));
        float step=dt/n;
        for (int part=0;part<n;part++) {
            float nx=x+sx*step, nz=z+sz*step;
            float ground=island.ground.height(x,z), next=island.ground.height(nx,nz);
            if (Float.isFinite(next) && next-ground<=Math.hypot(nx-x,nz-z)*1.12+.001) {
                x=nx; z=nz;
            }
            ground=island.ground.height(x,z);
            float water=island.water(x,z);
            swimming=water-ground>1.34f && y<=water+.45f;
            if (swimming) {
                y=Math.max(ground+EYE,water+.35f);
                rise=0;
            } else {
                if (part==0 && jump && y<=ground+EYE+.015f) rise=4.6f;
                rise-=step*9.81f;
                y+=step*rise;
                if (y<ground+EYE) { y=ground+EYE; rise=0; }
            }
        }
    }
}
