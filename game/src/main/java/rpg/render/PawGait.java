package rpg.render;

/** Solve paw contact in the sagittal plane, in model voxels. */
public final class PawGait {
    /** Step once per simulation tick, even outside the camera frustum. */
    public static void advance(rpg.animal.Animal dog,float speed,float dt) {
        var f=AnimalModels.of(dog.species,dog.variant);
        float scale=dog.scale();
        float trot=Math.clamp((speed/(dog.species.walk*scale)-1.05f)/.65f,0,1);
        float gallop=Math.clamp((speed/scale-2.6f)/3.4f,0,1);
        float along=-(dog.vx*(float)Math.sin(dog.yaw)+dog.vz*(float)Math.cos(dog.yaw));
        float cadence=speed/(f.legH*AnimalModels.PX*scale*stride(false,trot,gallop));
        if(speed>.06f) dog.gait=(dog.gait+(along<-.5f*speed?-1:1)*cadence*dt*6.2831853f)%6.2831853f;
        float weight=Math.min(1,speed/(scale*1.2f));
        // Head tracking is part of the simulated pose, including a handler-controlled dog.
        dog.dogClock+=dt;
        float look=dog.dogClock+dog.id%97;
        float pitch=dog.headDown ? -.8f+.055f*(float)Math.sin(look*12)
                : dog.faceThreat ? .18f : .05f*(float)Math.sin(look*.7f);
        float yaw=dog.headDown ? .16f*(float)Math.sin(look*4)
                : speed<.1f ? .35f*(float)Math.sin(look*.31f) : 0;
        if(dog.faceThreat && !dog.headDown)
            yaw=Math.clamp(rpg.actor.Actor.wrap((float)Math.atan2(dog.x-dog.threatX,dog.z-dog.threatZ)-dog.yaw),-.9f,.9f);
        if(dog.goal==rpg.animal.Animal.Goal.GROOM) {
            yaw=.6f*(float)Math.sin(look*7);
            pitch=.35f+.12f*(float)Math.sin(look*14);
        }
        dog.headPitch+=(pitch-dog.headPitch)*Math.min(1,dt*5);
        dog.headYaw+=(yaw-dog.headYaw)*Math.min(1,dt*4);
        dog.dogPose=dog.grounded && dog.swimMode==0 && !dog.cs.busy() && !dog.rearing;
        dog.dogPitch=.065f*gallop*(float)Math.sin(dog.gait+.5f);
        dog.dogDrop=f.legH*(.025f+weight*(.11f+.022f*(float)Math.cos(2*dog.gait)));
        for(int i=0;i<4;i++) {
            float pivot=i<2 ? f.legF[2] : f.legB[2];
            solve(dog.dogLegs,i,false,dog.gait/6.2831853f,trot,f.legH,f.kneeAt,
                    dog.dogDrop+pivot*(float)Math.sin(dog.dogPitch),weight,gallop);
            dog.dogLegs[2*i]-=dog.dogPitch;
        }
    }

    private static float stride(boolean cat,float trot,float gallop) {
        return stride(cat,trot)+3.85f*gallop;
    }

    private PawGait() {}

    static float stride(boolean cat, float trot) {
        return (cat ? 1.32f : 1.43f) + .52f * trot;
    }

    static void solve(float[] angles, int leg, boolean cat, float cycle, float trot,
                      float length, float upper, float drop, float weight) {
        solve(angles,leg,cat,cycle,trot,length,upper,drop,weight,0);
    }

    static void solve(float[] angles,int leg,boolean cat,float cycle,float trot,float length,
                      float upper,float drop,float weight,float gallop) {
        boolean front = leg < 2;
        // Hind foot leads the forefoot on its side. Diagonals meet at a trot.
        float delay = cat ? .19f : .26f;
        float phase = cycle + (leg % 2) * .5f - (front ? delay + (.5f-delay)*trot : 0);
        // Shorter paired contacts at speed. Blend offsets on the same cycle
        // so changing pace never resets an airborne paw.
        phase += (leg%2==0 ? 0 : -.38f)*gallop;
        phase -= (float)Math.floor(phase);
        float contact = (cat ? .66f : .62f) * (1-trot) + .46f*trot;
        float steps=stride(cat,trot,gallop);
        contact=Math.min(contact,.90f/steps);
        float travel = length * steps * weight;
        float t = Math.max(0, (phase-contact)/(1-contact));
        // Sweep back at ground speed. Return with matching velocity at both ends.
        float forward = travel * (.5f*contact - phase + t*t*(3-2*t));
        // Limit overreach during flight without changing the planted sweep.
        float extra=Math.max(0,Math.abs(forward)/length-.46f);
        if(extra>0) forward=Math.copySign(length*(.46f+.32f*(float)Math.tanh(extra/.32f)),forward);
        // A dog folds the wrist early. A cat carries the hind paw
        // forward low, then clears the departing forepaw later.
        float peak = t + t*(1-t)*(front ? (cat ? .16f : .43f) : (cat ? -.25f : -.08f))*(1-trot);
        float arc = 4*peak*(1-peak);
        float down = length - drop - length * weight * arc*arc * ((cat ? .12f : .17f) + .09f*trot + .21f*gallop);
        float lower = length-upper;
        float cosine = (forward*forward + down*down - upper*upper - lower*lower)/(2*upper*lower);
        float bend = (front ? -1 : 1) * (float)Math.acos(Math.clamp(cosine,-1f,1f));
        angles[leg*2] = (float)(Math.atan2(forward,down) -
                Math.atan2(lower*Math.sin(bend),upper+lower*Math.cos(bend)));
        angles[leg*2+1] = bend;
    }
}
