package rpg.combat;

import static astratto.bridge.AstrattoNative.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.Body;
import rpg.ai.Npc;

/** Continuous segment contacts against the same articulated joints used to draw a reacting human. */
public final class HitVolumes {
    private HitVolumes() { }
    private static final int[][] BONES = {{RD_NECK, RD_PELVIS}, {RD_L_SHOULDER, RD_R_SHOULDER},
            {RD_L_SHOULDER, RD_L_ELBOW}, {RD_L_ELBOW, RD_L_WRIST}, {RD_R_SHOULDER, RD_R_ELBOW}, {RD_R_ELBOW, RD_R_WRIST},
            {RD_L_HIP, RD_L_KNEE}, {RD_L_KNEE, RD_L_ANKLE}, {RD_R_HIP, RD_R_KNEE}, {RD_R_KNEE, RD_R_ANKLE}};

    private static final Gore.Part[] PARTS = {Gore.Part.TORSO, Gore.Part.TORSO,
            Gore.Part.ARM_L, Gore.Part.ARM_L, Gore.Part.ARM_R, Gore.Part.ARM_R,
            Gore.Part.LEG_L, Gore.Part.LEG_L, Gore.Part.LEG_R, Gore.Part.LEG_R};

    static float[] pose(Rpg g, Actor actor) {
        if (actor.ragdoll != 0 && g.lastBodies != null) {
            var body = g.lastBodies.ragdoll(actor.ragdoll);
            if (body != null) return body.p;      // only just handed over: he's still where he was drawn a moment ago
        }
        if (actor.posePts == null || actor.poseReset || g.time-actor.poseAt >= 0.2) return null;
        if (!Float.isFinite(actor.poseX)) return actor.posePts;
        float[] posed=actor.posePts.clone();
        float turn=actor.yaw-actor.poseYaw,c=(float)Math.cos(turn),s=(float)Math.sin(turn);
        for(int i=0;i<posed.length;i+=3) {
            float x=posed[i]-actor.poseX,z=posed[i+2]-actor.poseZ;
            posed[i]=actor.x+c*x+s*z; posed[i+1]+=actor.y-actor.poseY; posed[i+2]=actor.z-s*x+c*z;
        }
        return posed;
    }

    static int[] attachment(Rpg g, Actor actor, float x, float y, float z) {
        return attachment(g,actor,x,y,z,null);
    }

    static int[] attachment(Rpg g, Actor actor, float x, float y, float z, Gore.Part region) {
        float[] points=pose(g,actor);
        if(points==null || actor instanceof rpg.animal.Animal)return new int[]{-1,-1};
        if((region==null ? part(g,actor,x,y,z) : region)==Gore.Part.HEAD)return new int[]{RD_NECK,RD_HEAD};
        int[] best=BONES[0]; float nearest=Float.POSITIVE_INFINITY;
        for(int i=0;i<BONES.length;i++) {
            if(region!=null && PARTS[i]!=region)continue;
            int[] bone=BONES[i];
            int a=bone[0]*3,b=bone[1]*3;
            float ux=points[b]-points[a],uy=points[b+1]-points[a+1],uz=points[b+2]-points[a+2];
            float t=Math.clamp(((x-points[a])*ux+(y-points[a+1])*uy+(z-points[a+2])*uz)/Math.max(1e-8f,ux*ux+uy*uy+uz*uz),0,1);
            float d=(float)Math.sqrt(Math.pow(x-points[a]-ux*t,2)+Math.pow(y-points[a+1]-uy*t,2)+Math.pow(z-points[a+2]-uz*t,2));
            if(d<nearest){nearest=d;best=bone;}
        }
        return best;
    }
    /**
     * The frame a lodged thing rides in: the anchor bone's start, a side axis, the bone's axis, and their cross.
     * The side axis was the body's right projected off the bone - on
     * the shoulder line, which IS the body's right, that projection is next to nothing and flipped about from frame to
     * frame. The reference now leans continuously from the body's right to its front as the bone comes round to the
     * right, so it never degenerates. And a pose a moment stale is carried along with the body (as {@link #pose} does
     * while fresh) rather than dropped for one frame at the feet.
     */
    static float[] attachmentFrame(Rpg g, Actor actor, int anchorA, int anchorB) {
        float[] points=pose(g,actor);
        if(points==null && actor.ragdoll==0 && actor.posePts!=null && !actor.poseReset)points=carried(actor);
        float rx=(float)Math.cos(actor.yaw),rz=-(float)Math.sin(actor.yaw);
        if(points==null || anchorA<0)return new float[]{actor.x,actor.y,actor.z,rx,0,rz,0,1,0,rz,0,-rx};
        int a=anchorA*3,b=anchorB*3;
        float ux=points[b]-points[a],uy=points[b+1]-points[a+1],uz=points[b+2]-points[a+2];
        float length=(float)Math.sqrt(ux*ux+uy*uy+uz*uz);if(length<1e-6f){ux=0;uy=1;uz=0;length=1;}ux/=length;uy/=length;uz/=length;
        // the reference: the body's right, leaning to its front as the bone lines up with the right
        float fx=-(float)Math.sin(actor.yaw),fz=-(float)Math.cos(actor.yaw);
        float lean=smooth(0.55f,0.92f,Math.abs(rx*ux+rz*uz));
        float sx=rx*(1-lean)+fx*lean, sz=rz*(1-lean)+fz*lean;
        float dot=sx*ux+sz*uz, sy=-uy*dot; sx-=ux*dot; sz-=uz*dot;
        length=(float)Math.sqrt(sx*sx+sy*sy+sz*sz);if(length<1e-6f){sx=0;sy=-1;sz=0;length=1;}sx/=length;sy/=length;sz/=length;
        return new float[]{points[a],points[a+1],points[a+2],sx,sy,sz,ux,uy,uz,uy*sz-uz*sy,uz*sx-ux*sz,ux*sy-uy*sx};
    }
    private static float smooth(float e0, float e1, float v) { float t=Math.clamp((v-e0)/(e1-e0),0,1); return t*t*(3-2*t); }
    /** The last pose taken, however old, moved and turned with the body since. */
    private static float[] carried(Actor actor) {
        if (!Float.isFinite(actor.poseX)) return actor.posePts;
        float[] posed=actor.posePts.clone();
        float turn=actor.yaw-actor.poseYaw,c=(float)Math.cos(turn),s=(float)Math.sin(turn);
        for(int i=0;i<posed.length;i+=3) {
            float x=posed[i]-actor.poseX,z=posed[i+2]-actor.poseZ;
            posed[i]=actor.x+c*x+s*z; posed[i+1]+=actor.y-actor.poseY; posed[i+2]=actor.z-s*x+c*z;
        }
        return posed;
    }

    private static final int[][] LIMB = {{RD_L_SHOULDER, RD_L_ELBOW, RD_L_WRIST}, {RD_R_SHOULDER, RD_R_ELBOW, RD_R_WRIST}, {RD_L_HIP, RD_L_KNEE, RD_L_ANKLE}, {RD_R_HIP, RD_R_KNEE, RD_R_ANKLE}};
    /** The joints of the limb that was hit, or null: a leg shot's felt in the leg, however near the hips it went in. */
    static int[] joints(Gore.Part p) { return p == null ? null : switch (p) { case ARM_L -> LIMB[0]; case ARM_R -> LIMB[1]; case LEG_L -> LIMB[2]; case LEG_R -> LIMB[3]; default -> null; }; }

    /** Chris: how far down the spine the trunk's round end sits, so it stops level with the pelvis, like the shirt does. The bullet used to stop on the fat one that part() had already thrown out. */
    private static float hem(float lengthSquared, float k, float pad) { return Math.max(.3f, 1 - (3.6f * Body.PX * k + pad) / (float) Math.sqrt(Math.max(1e-6f, lengthSquared))); }

    static Gore.Part part(Rpg g, Actor actor, float x, float y, float z) {
        float[] points = pose(g, actor);
        if (points == null || actor instanceof rpg.animal.Animal) return null;
        int head = RD_HEAD * 3;
        float dx = x - points[head], dy = y - points[head + 1], dz = z - points[head + 2];
        float k = actor.figureScale();
        float nearest = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) - 4.5f * Body.PX * k;
        Gore.Part part = Gore.Part.HEAD;
        if (g.gore.lost(actor, part)) nearest = Float.POSITIVE_INFINITY;
        for (int i = 0; i < BONES.length; i++) {
            if (g.gore.lost(actor, PARTS[i])) continue;
            int a = BONES[i][0] * 3, b = BONES[i][1] * 3;
            float ux = points[b] - points[a], uy = points[b + 1] - points[a + 1], uz = points[b + 2] - points[a + 2];
            float length = ux * ux + uy * uy + uz * uz;
            float t = Math.max(0, Math.min(i == 0 ? hem(length, k, 0) : 1, ((x - points[a]) * ux + (y - points[a + 1]) * uy + (z - points[a + 2]) * uz) / Math.max(1e-8f, length)));
            dx = x - points[a] - ux * t; dy = y - points[a + 1] - uy * t; dz = z - points[a + 2] - uz * t;
            // Jon: the trunk stops at the pelvis. Rounded off like the end of a sausage it hung a hand down between the legs, and every
            // round high in the thigh was a gut shot
            float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) - (i < 2 ? 3.6f : 2) * Body.PX * k;
            if (distance < nearest) { nearest = distance; part = PARTS[i]; }
        }
        return part;
    }

    // Intersect in dog-local metres. The mover is a navigation footprint, much wider
    // than the rib cage and too short to cover the muzzle or the hindquarters.
    static float dogRay(rpg.animal.Animal dog,float ox,float oy,float oz,float dx,float dy,float dz,float limit,float pad) {
        var f=rpg.render.AnimalModels.of(dog.species,dog.variant);
        float k=rpg.render.AnimalModels.PX*dog.scale();
        float s=(float)Math.sin(dog.yaw), c=(float)Math.cos(dog.yaw);
        float x=c*(ox-dog.x)-s*(oz-dog.z), z=s*(ox-dog.x)+c*(oz-dog.z);
        float u=c*dx-s*dz, w=s*dx+c*dz;
        float y=oy-dog.y;
        float r=f.bw*.5f*k, end=f.bl*.5f*k-r*.65f;
        boolean posed=dog.dogPose && dog.lieT<.1f;
        float h=((f.bodyY-1-(posed?dog.dogDrop:0))*(1-dog.lieT)+f.bh*.5f*dog.lieT)*k;
        // Undo the shared gallop rotation about the rib cage for the whole ray.
        // The limb solver already supplies angles relative to that frame.
        if(posed) {
            float cp=(float)Math.cos(dog.dogPitch), sp=(float)Math.sin(dog.dogPitch);
            float ry=y-h, vy=dy;
            y=h+cp*ry+sp*z;
            z=cp*z-sp*ry;
            dy=cp*vy+sp*w;
            w=cp*w-sp*vy;
        }
        float margin=Math.min(pad,.035f);
        float best=capsule(x,y,z,u,dy,w,0,h,-end,0,h,end,r+margin,limit);
        float neck=h+f.neck[1]*k, front=f.neck[2]*k;
        float reach=4*k*(float)Math.cos(dog.headPitch);
        float hx=-reach*(float)Math.sin(dog.headYaw), hz=front-reach*(float)Math.cos(dog.headYaw);
        float hy=neck+4*k*(float)Math.sin(dog.headPitch)+k;
        best=Math.min(best,capsule(x,y,z,u,dy,w,0,neck,front,hx,hy,hz,2.55f*k+margin,limit));
        if (dog.lieT<.5f) for(int i=0;i<4;i++) {
            float[] leg=i<2 ? f.legF : f.legB;
            float side=(i%2==0 ? -1 : 1)*leg[0]*k, at=leg[2]*k, paw=f.legW*k*.5f;
            if(!posed) {
                best=Math.min(best,capsule(x,y,z,u,dy,w,side,paw,at,side,h,at,paw+margin,limit));
                continue;
            }
            float top=h+leg[1]*k;
            float upper=dog.dogLegs[2*i], lower=upper+dog.dogLegs[2*i+1];
            float kneeY=top-f.kneeAt*k*(float)Math.cos(upper), kneeZ=at-f.kneeAt*k*(float)Math.sin(upper);
            float ankleY=kneeY-(f.legH-f.kneeAt)*k*(float)Math.cos(lower);
            float ankleZ=kneeZ-(f.legH-f.kneeAt)*k*(float)Math.sin(lower);
            best=Math.min(best,capsule(x,y,z,u,dy,w,side,top,at,side,kneeY,kneeZ,paw+margin,limit));
            best=Math.min(best,capsule(x,y,z,u,dy,w,side,kneeY,kneeZ,side,ankleY,ankleZ,paw+margin,limit));
        }
        return best;
    }

    /** Distance along a normalized ray, or infinity. No hit against the old standing capsule while ragdolled. */
    public static float ray(Rpg g, Actor actor, float ox, float oy, float oz, float dx, float dy, float dz, float limit, float pad) {
        if (actor instanceof rpg.animal.Animal dog && dog.species==rpg.animal.Species.DOG && dog.ragdoll==null)
            return dogRay(dog,ox,oy,oz,dx,dy,dz,limit,pad);
        float[] pose = pose(g, actor);
        if (pose == null || actor instanceof rpg.animal.Animal) {
            float r = actor.radius + pad, height = actor.height * (actor.sneaking || actor.crouched ? rpg.actor.Body.CROUCH_HEIGHT : 1);
            if (actor instanceof Npc || actor == g.player) {
                // Without a recent rig pose, the mover's wide rounded cap must never stand in for a human head.
                float neck=actor.y+height-Body.HEAD*Body.PX;
                float[] standing=new float[RD_PARTICLES*3];
                standing[RD_NECK*3]=standing[RD_HEAD*3]=actor.x;
                standing[RD_NECK*3+1]=neck;standing[RD_HEAD*3+1]=neck+5*Body.PX;
                standing[RD_NECK*3+2]=standing[RD_HEAD*3+2]=actor.z;
                float head=g.gore.lost(actor,Gore.Part.HEAD)?Float.POSITIVE_INFINITY:head(g,actor,standing,ox,oy,oz,dx,dy,dz,limit,pad);
                return Math.min(head,capsule(ox,oy,oz,dx,dy,dz,actor.x,actor.y+r,actor.z,actor.x,Math.max(actor.y+r,neck-r),actor.z,r,limit));
            }
            return capsule(ox, oy, oz, dx, dy, dz, actor.x, actor.y + r, actor.z,
                    actor.x, actor.y + Math.max(r, height - r), actor.z, r, limit);
        }
        // The head is a separate volume, not the narrow upper end of the torso collider.
        float best = g.gore.lost(actor, Gore.Part.HEAD) ? Float.POSITIVE_INFINITY
                : head(g, actor, pose, ox, oy, oz, dx, dy, dz, limit, pad);
        for (int i = 0; i < BONES.length; i++) {
            if (g.gore.lost(actor, PARTS[i])) continue;
            int a = BONES[i][0] * 3, b = BONES[i][1] * 3;
            float radius = (i < 2 ? 3.6f : 2f) * Body.PX * actor.figureScale() + pad;
            float ux = pose[b] - pose[a], uy = pose[b + 1] - pose[a + 1], uz = pose[b + 2] - pose[a + 2], end = i == 0 ? hem(ux * ux + uy * uy + uz * uz, actor.figureScale(), pad) : 1;
            best = Math.min(best, capsule(ox, oy, oz, dx, dy, dz, pose[a], pose[a + 1], pose[a + 2],
                    pose[a] + ux * end, pose[a + 1] + uy * end, pose[a + 2] + uz * end, radius, limit));
        }
        return best;
    }

    /** The rendered eight-pixel head is a box above the neck, including its corners. */
    private static float head(Rpg g, Actor actor, float[] pose, float ox, float oy, float oz, float dx, float dy, float dz, float limit, float pad) {
        int neck = RD_NECK * 3, head = RD_HEAD * 3;
        float ux = pose[head] - pose[neck], uy = pose[head + 1] - pose[neck + 1], uz = pose[head + 2] - pose[neck + 2];
        float length = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (length < 1e-5f) { ux = 0; uy = 1; uz = 0; length = 1; }
        ux /= length; uy /= length; uz /= length;
        float yaw = actor.yaw;
        if (actor instanceof Npc npc && npc.ragdoll != 0 && g.lastBodies != null) {
            var body = g.lastBodies.ragdoll(npc.ragdoll); if (body != null) yaw = body.yaw;
        }
        float rx = (float) Math.cos(yaw), ry = 0, rz = (float) -Math.sin(yaw);
        float dot = rx * ux + rz * uz;
        rx -= ux * dot; ry -= uy * dot; rz -= uz * dot;
        length = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (length < 1e-5f) { rx = 0; ry = -1; rz = 0; length = 1; }
        rx /= length; ry /= length; rz /= length;
        float half = 4 * Body.PX * actor.figureScale(), near = 0, far = limit;
        float x = ox - pose[neck] - ux * half, y = oy - pose[neck + 1] - uy * half, z = oz - pose[neck + 2] - uz * half;
        for (int axis = 0; axis < 3; axis++) {
            float ax = axis == 0 ? rx : axis == 1 ? ux : ry * uz - rz * uy;
            float ay = axis == 0 ? ry : axis == 1 ? uy : rz * ux - rx * uz;
            float az = axis == 0 ? rz : axis == 1 ? uz : rx * uy - ry * ux;
            float origin = x * ax + y * ay + z * az, direction = dx * ax + dy * ay + dz * az;
            if (Math.abs(direction) < 1e-6f) { if (Math.abs(origin) > half + pad) return Float.POSITIVE_INFINITY; continue; }
            float a = (-half - pad - origin) / direction, b = (half + pad - origin) / direction;
            near = Math.max(near, Math.min(a, b)); far = Math.min(far, Math.max(a, b));
            if (near > far) return Float.POSITIVE_INFINITY;
        }
        return near;
    }

    /** Ray against the finite cylinder plus its two spherical caps, including parallel and inside starts. */
    static float capsule(float ox, float oy, float oz, float dx, float dy, float dz,
                         float ax, float ay, float az, float bx, float by, float bz, float radius, float limit) {
        float ux = bx - ax, uy = by - ay, uz = bz - az;
        float vx = ox - ax, vy = oy - ay, vz = oz - az;
        float uu = ux * ux + uy * uy + uz * uz, uv = ux * vx + uy * vy + uz * vz;
        float fraction = uu > 1e-8f ? Math.max(0, Math.min(1, uv / uu)) : 0;
        float qx = vx - fraction * ux, qy = vy - fraction * uy, qz = vz - fraction * uz;
        if (qx * qx + qy * qy + qz * qz <= radius * radius) return 0;
        float best = Math.min(sphere(vx, vy, vz, dx, dy, dz, radius), sphere(ox - bx, oy - by, oz - bz, dx, dy, dz, radius));
        if (uu > 1e-8f) {
            float ud = ux * dx + uy * dy + uz * dz, vd = vx * dx + vy * dy + vz * dz;
            float aa = uu - ud * ud, bb = uu * vd - uv * ud;
            float cc = uu * (vx * vx + vy * vy + vz * vz - radius * radius) - uv * uv;
            float discriminant = bb * bb - aa * cc;
            if (aa > 1e-8f && discriminant >= 0) {
                float t = (-bb - (float) Math.sqrt(discriminant)) / aa, along = uv + t * ud;
                if (t >= 0 && along >= 0 && along <= uu) best = Math.min(best, t);
            }
        }
        return best <= limit ? best : Float.POSITIVE_INFINITY;
    }

    private static float sphere(float x, float y, float z, float dx, float dy, float dz, float radius) {
        float b = x * dx + y * dy + z * dz, c = x * x + y * y + z * z - radius * radius, d = b * b - c;
        if (d < 0) return Float.POSITIVE_INFINITY;
        float t = -b - (float) Math.sqrt(d);
        return t >= 0 ? t : Float.POSITIVE_INFINITY;
    }
}
