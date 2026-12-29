package rpg.combat;

import astratto.bridge.AstrattoNative;
import static astratto.bridge.AstrattoNative.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.Appearance;
import rpg.actor.Body;
import rpg.ai.Hunt;
import rpg.ai.Memory;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemDef.DamageType;
import rpg.item.ItemStack;
import rpg.world.Blocks;
import rpg.world.Places;
import rpg.world.Voxels;

/**
 * Wounds, blood and dismemberment (gamefixes: the gore and dismemberment system). Every hit lands on a part of the
 * body - the head, the torso, an arm, a leg - read from where the blow actually met the body. Damage there wounds that
 * part: blades and points open bleeding wounds, blunt blows bruise; a bleeding body drips as it goes, leaving a trail,
 * and bleeds on to the ground where it lies. A heavy cut to an arm, a leg or the neck can take the part off: it falls
 * away as a physical body of its own, the stump bleeds hard, and the injured react - a man who has lost his sword arm
 * drops his sword, one who has lost a leg goes down, and both scream (the death cries are the only voices used).
 * The player is wounded and bleeds too, but keeps their limbs unless the blow is a deadly one.
 *
 * <p>The blood is the voxel world's own: square droplets on the same particles the water and rain use, and stains laid
 * on the world's faces by the engine's decal layer (spatter on walls and floors, pools under the fallen). And it is
 * evidence. Blood, bodies and severed limbs are things NPCs can see - in their eyes' cone, in the light - and they react:
 * a passer-by cries out and runs to report it; a guard goes to look and sets out to search for whoever did it (the area
 * shows on the player's minimap); a searcher who then sees someone with blood on them, close to a fresh kill, has found
 * a suspect.
 */
public final class Gore {
    /**
     * The parts a blow lands on. A person's arms and legs; on a four-legged animal ARM_* are the forelegs and LEG_* the
     * hind legs, on a bird ARM_* are the wings and LEG_* its legs; TAIL is an animal's.
     */
    public enum Part { HEAD, TORSO, ARM_R, ARM_L, LEG_R, LEG_L, TAIL }

    /** One body's injuries: how badly each part is hurt (share of full health), what is gone, how fast it bleeds. */
    public static final class Wounds {
        final List<Opening> openings = new ArrayList<>();
        float remaining = 1;
        public final float[] hurt = new float[Part.values().length];
        public final boolean[] severed = new boolean[Part.values().length];
        /** Bleeding, as a share of full health lost a second at 1.0; clots over time unless a limb is gone. */
        public float bleed;
        /** The part last wounded (where blood runs from, on the body). */
        public Part last = Part.TORSO;
        /** Who opened the wound that bleeds (an arrest settling the fight does not change who cut him). */
        public long by;
        /** When a tearing charge killed (game time), and whose: its other pellets, landing the same instant, are part of that killing blow. */
        public double chargeKilledAt = -99; public long chargeBy;
        double nextDrip;
        /** An opened artery: it spurts in time with the heart until then (a severed limb, a deep cut to the neck). */
        public double spurtUntil = -1;
        /** When they last took a round in the leg. */
        public double legAt = -99;
        double nextSpurt;
        /** The beat going out of it now: until when, how hard, and which way. */
        double jetUntil = -1; float jet, jetX, jetZ;
        public boolean any() { for (boolean b : severed) if (b) return true; return false; }
        public boolean lost(Part p) { return severed[p.ordinal()]; }
        /** Burnt off, so there's nothing left in there to run out. */
        final boolean[] burnt = new boolean[Part.values().length];
        public boolean burnt(Part p) { return burnt[p.ordinal()]; }
        void stop() { bleed = 0; spurtUntil = 0; openings.clear(); }
    }

    public final BloodWater water = new BloodWater();
    public void saveInjuries(Actor a, Map<String,Object> actor) {
        if (a.bloodied>0) actor.put("bloodied",a.bloodied);
        Wounds w = wounds.get(a.id);
        if (w != null) {
            var parts = new ArrayList<Object>();
            for (int i=0;i<w.hurt.length;i++) parts.add(List.of(w.hurt[i],w.severed[i],w.burnt[i]));
            var holes = new ArrayList<Object>();
            for (Opening o : w.openings) holes.add(List.of(o.part.name(),o.joint,o.side,o.height,o.back,o.strength,Math.max(0,o.due-g.time),o.end));
            actor.put("wounds",Map.of("parts",parts,"openings",holes,"last",w.last.name(),"by",w.by,
                    "remaining",w.remaining,"rate",w.bleed,"pulse",Math.max(0,w.spurtUntil-g.time),
                    "drip",Math.max(0,w.nextDrip-g.time),"beat",Math.max(0,w.nextSpurt-g.time)));
        }
        if (a.blood.any()) actor.put("stains",a.blood.marks.stream().map(m -> List.of(m.part(),m.face(),m.u(),m.v(),
                m.radius(),m.wet(),m.seed(),g.time-m.at(),m.scorch(),m.kind(),m.cap(),m.run())).toList());
    }
    public void loadInjuries(Actor a, Map<String,Object> actor) {
        a.bloodied=actor.get("bloodied") instanceof Number amount ? amount.floatValue() : 0;
        wounds.remove(a.id);
        a.injury = null;
        a.blood.clear();
        if (actor.get("wounds") instanceof Map<?,?> m) {
            Wounds w = of(a);
            w.by = ((Number)m.get("by")).longValue();
            w.last = Part.valueOf((String)m.get("last"));
            w.remaining = ((Number)m.get("remaining")).floatValue();
            w.bleed = ((Number)m.get("rate")).floatValue();
            w.spurtUntil = g.time + ((Number)m.get("pulse")).doubleValue();
            w.nextSpurt = g.time + ((Number)m.get("beat")).doubleValue();
            w.nextDrip = g.time + ((Number)m.get("drip")).doubleValue();
            int i=0;
            for (Object row : (List<?>)m.get("parts")) {
                if (i==w.hurt.length) break;
                List<?> r=(List<?>)row;
                w.hurt[i]=((Number)r.get(0)).floatValue();
                w.burnt[i]=r.size()>2 && (boolean)r.get(2);
                w.severed[i++]=(boolean)r.get(1);
            }
            for (Object row : (List<?>)m.get("openings")) {
                List<?> r=(List<?>)row;
                Opening hole = new Opening(Part.valueOf((String)r.get(0)),((Number)r.get(1)).intValue(),
                        ((Number)r.get(2)).floatValue(),((Number)r.get(3)).floatValue(),
                        ((Number)r.get(4)).floatValue(),((Number)r.get(5)).floatValue());
                if (r.size()>7) hole.end=((Number)r.get(7)).intValue();
                hole.due = r.size() > 6 ? g.time + ((Number)r.get(6)).doubleValue() : w.nextDrip;
                w.openings.add(hole);
            }
        }
        if (actor.get("stains") instanceof List<?> rows) for (Object row : rows) {
            List<?> r=(List<?>)row;
            a.blood.restore(new rpg.actor.Blood.Mark(((Number)r.get(0)).intValue(),((Number)r.get(1)).intValue(),
                    ((Number)r.get(2)).floatValue(),((Number)r.get(3)).floatValue(),((Number)r.get(4)).floatValue(),
                    (boolean)r.get(5),((Number)r.get(6)).intValue(),g.time-((Number)r.get(7)).doubleValue(),(boolean)r.get(8),
                    r.size()>11 ? ((Number)r.get(9)).intValue() : rpg.actor.Blood.WOUND,((Number)r.get(r.size()>11 ? 10 : 4)).floatValue(),r.size()>11 ? ((Number)r.get(11)).floatValue() : 0));
        }
    }
    static final class Opening {
        final Part part;
        final int joint;
        int end = -1; // second bone endpoint, absent for legacy joint-relative saves
        final float side, height, back, strength;
        double due;

        Opening(Part part, int joint, float side, float height, float back, float strength) {
            this.part = part;
            this.joint = joint;
            this.side = side;
            this.height = height;
            this.back = back;
            this.strength = strength;
        }
    }

    static float dropVolume(float rate,double elapsed) {
        return (float)(Math.min(1.4,Math.max(0,rate))*Math.clamp(elapsed,0,3.0)*.19);
    }

    static double interval(boolean alive, float rate) {
        // Continuous flow fades into separate drops as pressure falls.
        double drops = Math.min(3, .22 / (.04 + rate));
        if (!alive) return drops;
        double t = Math.max(0, Math.min(1, (rate - .12) / .14));
        return drops + (.055 - drops) * t*t*(3 - 2*t);
    }

    private float[] points(Actor a) {
        if (a.ragdoll != 0 && g.lastBodies != null) {
            var body = g.lastBodies.ragdoll(a.ragdoll);
            if (body != null) return body.p;
        }
        return a.posePts;
    }

    static float flow(Part part, DamageType type, float injury) {
        if (type != DamageType.PIERCE && type != DamageType.SLASH) return 0;
        // Superficial hits leave a surface mark. Deeper wounds saturate the fabric first.
        injury=Math.max(0,injury-(type==DamageType.PIERCE?.035f:.055f));
        float scale = switch (part) {
            case HEAD, TORSO -> 1.3f;
            case LEG_L, LEG_R -> .95f;
            default -> .7f;
        };
        return Math.min(1.5f, injury * scale * (type == DamageType.SLASH ? 1.2f : 1));
    }

    private void open(Actor a, Wounds w, Part part, float x, float y, float z, float strength) {
        if (strength <= .005f || w.remaining <= 0 || w.lost(part)) return;
        int[] bone = HitVolumes.attachment(g,a,x,y,z,part);
        if(w.openings.size()>=8) {
            Opening weakest=w.openings.getFirst();
            for(Opening other:w.openings) if(other.strength<weakest.strength) weakest=other;
            if(weakest.strength>=strength) return;
            w.openings.remove(weakest);
            w.bleed = Math.max(0,w.bleed-weakest.strength);
        }
        Opening fresh;
        if (bone[0]>=0) {
            float[] f=HitVolumes.attachmentFrame(g,a,bone[0],bone[1]);
            fresh=anchored(part,bone[0],bone[1],f,x,y,z,strength);
            fresh=fitOutlet(fresh,a.plan(),a.figureScale());
        } else {
            float c=(float)Math.cos(a.yaw), s=(float)Math.sin(a.yaw);
            fresh=new Opening(part,-1,(x-a.x)*c-(z-a.z)*s,y-a.y,(x-a.x)*s+(z-a.z)*c,strength);
        }
        fresh.due=g.time+Math.clamp(.07/strength,.09,1.4);
        w.openings.add(fresh);
        w.bleed = Math.min(2, w.bleed + strength);
        w.nextDrip = g.time;
    }

    static Opening anchored(Part part,int start,int end,float[] f,float x,float y,float z,float strength) {
        float dx=x-f[0],dy=y-f[1],dz=z-f[2];
        Opening o=new Opening(part,start*3,dx*f[3]+dy*f[4]+dz*f[5],dx*f[6]+dy*f[7]+dz*f[8],
                dx*f[9]+dy*f[10]+dz*f[11],strength);
        o.end=end;
        return o;
    }

    /** A padded hit capsule can sit well outside a slim mesh. Keep the emitter inside its moving cross-section. */
    static Opening fitOutlet(Opening o, rpg.actor.Body body, float scale) {
        if (o.part == Part.HEAD) return o;
        boolean arm = o.part == Part.ARM_L || o.part == Part.ARM_R;
        boolean torso = o.part == Part.TORSO;
        int[] dimensions = torso ? body.torso : arm ? body.arm : body.leg;
        float unit = .5f * rpg.actor.Body.PX * scale;
        float width = dimensions[0] * (torso ? body.girth : body.limb) * unit;
        float depth = dimensions[2] * (torso ? body.depth : body.limb) * unit;
        // On the shoulder-to-shoulder axis the first transverse coordinate points forward.
        if (torso && o.joint == RD_L_SHOULDER * 3) width = depth;
        float shrink = Math.max(1, Math.max(Math.abs(o.side) / width, Math.abs(o.back) / depth));
        if (shrink == 1) return o;
        Opening result = new Opening(o.part, o.joint, o.side / shrink, o.height, o.back / shrink, o.strength);
        result.end = o.end;
        return result;
    }

    static float[] onBone(Opening o,float[] frame) {
        float[] point=new float[3];
        for(int i=0;i<3;i++) point[i]=frame[i]+o.side*frame[i+3]+o.height*frame[i+6]+o.back*frame[i+9];
        return point;
    }

    private float[] outlet(Actor a, Opening hole) {
        float[] pts = points(a);
        if (hole == null || hole.joint >= 0 && (pts == null || hole.joint+2 >= pts.length))
            return new float[]{a.x,a.y+(a.alive ? a.height*.6f : .18f),a.z};
        int j = hole.joint;
        if (j>=0 && hole.end>=0 && hole.end<pts.length/3 && (a.ragdoll==0 || g.lastBodies!=null && g.lastBodies.ragdoll(a.ragdoll)!=null))
            return onBone(hole,HitVolumes.attachmentFrame(g,a,j/3,hole.end));
        if (j<0 && pts!=null && !(a instanceof rpg.animal.Animal) && (!a.alive || a.ragdoll!=0)) {
            int index=3*switch(hole.part) {
                case HEAD -> RD_HEAD;
                case ARM_L -> RD_L_ELBOW;
                case ARM_R -> RD_R_ELBOW;
                case LEG_L -> RD_L_KNEE;
                case LEG_R -> RD_R_KNEE;
                default -> RD_NECK;
            };
            if(index+2<pts.length) return new float[]{pts[index],pts[index+1],pts[index+2]};
        }
        float c = (float)Math.cos(a.yaw), s = (float)Math.sin(a.yaw);
        float x=j<0?a.x:pts[j], y=j<0?a.y:pts[j+1], z=j<0?a.z:pts[j+2];
        if (j>=0 && pts==a.posePts && Float.isFinite(a.poseX)) {
            x+=a.x-a.poseX; y+=a.y-a.poseY; z+=a.z-a.poseZ;
        }
        return new float[]{x+hole.side*c+hole.back*s,y+hole.height,z-hole.side*s+hole.back*c};
    }

    /** Something an NPC can find: blood on the ground, a body, a severed limb. */
    public enum Kind { BLOOD, BODY, LIMB }
    public static final class Evidence {
        public final long id;
        public final Kind kind;
        public float x, y, z, size;
        public final double at;
        /** When it was last fresh (blood is slick while wet - see slip()). */
        public double wetAt;
        private float priorRadius;
        public float radius(double now) {
            float target=.48f*(float)Math.sqrt(Math.max(0,size));
            // a drop goes splat, a litre takes its time. real seconds: thick, slow and coming for your shoes
            float spread=(float)(1-Math.exp(-Math.max(0,now-wetAt)*2.6/(1+9*Math.max(0,size))));
            return priorRadius+(target-priorRadius)*spread;
        }
        void feed(float amount,double now) {
            priorRadius=radius(now);
            size=Math.min(2.4f,size+amount);
            wetAt=now;
        }
        /** Whose blood or body; and who struck the blow that spilled it (the law does not know this). */
        public final long source, culprit;
        Evidence(long id, Kind kind, float x, float y, float z, float size, double at, long source, long culprit) {
            this.id = id; this.kind = kind; this.x = x; this.y = y; this.z = z; this.size = size; this.at = at; this.source = source; this.culprit = culprit;
        }
    }

    /** A severed part lying in the world: its rigid body, whose it was (to draw it from their own figure) and which part. */
    public static final class Limb {
        public final long body, owner;
        public final Part part;
        public final Appearance look;
        public final float length;
        /** An animal's part: its species and coat, and its size (null species for a person's). */
        public rpg.animal.Species species;
        public int variant;
        public float scale = 1;
        Limb(long body, long owner, Part part, Appearance look, float length) { this.body = body; this.owner = owner; this.part = part; this.look = look; this.length = length; }
    }

    /** A stain for the decal layer: where, the face it lies on, how big, turned how. Read by the renderer. */
    public record Stain(float x, float y, float z, float nx, float ny, float nz, float size, float rot) {}
    /** A mark a round leaves on the world (a bullet hole), tinted by what it went into. Read by the renderer. */
    public record Mark(int kind, float x, float y, float z, float nx, float ny, float nz, float size, float rot, int tint, float alpha, float life) {}
    /** The newest few hundred marks (older ones are let go: a wall pocked by a war's worth of rounds reads no better). */
    public final java.util.ArrayDeque<Mark> marks = new java.util.ArrayDeque<>();
    /** Marks ever made (the renderer keeps its own count of those it has laid). */
    public int markCount;
    public void mark(int kind, float x, float y, float z, float nx, float ny, float nz, float size, float rot, int tint, float alpha, float life) {
        marks.addLast(new Mark(kind, x, y, z, nx, ny, nz, size, rot, tint, alpha, life));
        markCount++;
        while (marks.size() > 400) marks.pollFirst();
    }

    private final Rpg g;
    public final Map<Long, Wounds> wounds = new HashMap<>();
    public final List<Evidence> evidence = new ArrayList<>();
    public final List<Limb> limbs = new ArrayList<>();
    public final List<Stain> stains = new ArrayList<>();
    /** Stains ever made (the renderer keeps its own count of those it has laid). */
    public int stainCount;
    private long nextId = 1;
    private final java.util.Random rnd = new java.util.Random(31);
    /** Who has noticed which evidence (an NPC reacts to each thing once). */
    private final Map<Long, Set<Long>> noticed = new HashMap<>();
    public long hits, severs, bledOut, found;
    /** Parts destroyed outright rather than taken off whole (a point-blank charge, a blast). */
    public long obliterated;
    /** How far past the tearing threshold a blast or charge must go before the part is destroyed, not detached. */
    public static final float OBLITERATE_HEAD = 0.3f, OBLITERATE_LIMB = 0.5f;

    public Gore(Rpg g) { this.g = g; flow = new BloodFlow(g); }
    /** Where the blood on the floors actually is. */
    public final BloodFlow flow;
    /** Some of a pool going over an edge. */
    void over(float x, float y, float z, float size, long source, long culprit) {
        if (g.fx != null) g.fx.drip(x, y, z);
        deposit(x, y, z, size, source, culprit, true);
    }
    /** The tear of the blow being resolved (set by the combat system around onHit): shotguns close up and blasts tear parts off. */
    public float tear;

    public Wounds of(Actor a) { Wounds w = wounds.computeIfAbsent(a.id, k -> new Wounds()); a.injury = w.hurt; return w; }
    public boolean lost(Actor a, Part p) { Wounds w = wounds.get(a.id); return w != null && w.severed[p.ordinal()]; }

    // ------------------------------------------------------------------ a blow lands
    /** Which part a contact point is on: by its height up the body and how far to the side of the spine it is. */
    public Part partAt(Actor v, float px, float py, float pz) {
        if (v instanceof rpg.animal.Animal an) return animalPartAt(an, px, py, pz);
        Part posed = HitVolumes.part(g, v, px, py, pz);
        if (posed != null) return posed;
        float h = (py - v.y) / Math.max(0.5f, v.height * (v.sneaking || v.crouched ? 0.5f : 1));
        float rx = (float) Math.cos(v.yaw), rz = (float) -Math.sin(v.yaw);
        float side = (px - v.x) * rx + (pz - v.z) * rz;
        if (h > 0.84f) return Part.HEAD;
        if (h < 0.48f) return side >= 0 ? Part.LEG_R : Part.LEG_L;
        if (Math.abs(side) > v.radius * 0.7f) return side >= 0 ? Part.ARM_R : Part.ARM_L;
        return Part.TORSO;
    }

    /**
     * Where a blow meets an animal, from its own figure: the head out in front of the shoulders, the tail behind, a leg
     * below the barrel (fore or hind, left or right), a bird's wing at its flank; the barrel itself otherwise.
     */
    public static Part animalPartAt(rpg.animal.Animal an, float px, float py, float pz) {
        var f = rpg.render.AnimalModels.of(an.species, an.variant);
        float vs = rpg.render.AnimalModels.PX * an.scale();
        float rx = (float) Math.cos(an.yaw), rz = (float) -Math.sin(an.yaw), fx = (float) -Math.sin(an.yaw), fz = (float) -Math.cos(an.yaw);
        float side = ((px - an.x) * rx + (pz - an.z) * rz) / vs, fwd = ((px - an.x) * fx + (pz - an.z) * fz) / vs, up = (py - an.y) / vs;
        float belly = f.bodyY - f.bh / 2f + 0.5f;
        if (fwd > f.bl / 2f - 1.5f && up > belly + f.bh * 0.25f) return Part.HEAD;
        if (fwd < -f.bl / 2f + 1 && up > f.bodyY - f.bh * 0.25f && f.tail != null) return Part.TAIL;
        if (f.bird && Math.abs(side) > f.bw / 2f - 1.2f && up > belly) return side >= 0 ? Part.ARM_R : Part.ARM_L;
        if (up < belly) {
            if (f.bird) return side >= 0 ? Part.LEG_R : Part.LEG_L;
            return fwd >= 0 ? (side >= 0 ? Part.ARM_R : Part.ARM_L) : (side >= 0 ? Part.LEG_R : Part.LEG_L);
        }
        return Part.TORSO;
    }

    /**
     * Tells a body Sydney holds which of its limbs are gone, so it no longer stands, steps or pushes up on a leg or an
     * arm it has lost (it crawls, or lies, as a body that has lost them would). Bits: 1 left arm, 2 right arm, 4 left
     * leg, 8 right leg, 16 the head.
     */
    public void limbsToBody(Npc n) {
        Wounds w = wounds.get(n.id);
        if (n.ragdoll == 0 || w == null || !w.any()) return;
        int broken = (w.lost(Part.ARM_L) ? 1 : 0) | (w.lost(Part.ARM_R) ? 2 : 0) | (w.lost(Part.LEG_L) ? 4 : 0) | (w.lost(Part.LEG_R) ? 8 : 0) | (w.lost(Part.HEAD) ? 16 : 0);
        g.game.commands().ragdollControl(n.ragdoll, AstrattoNative.CONTROL_LIMBS, broken);
    }

    /**
     * A blow dealt damage: the part is wounded, blood flies and stains what it lands on, and a heavy enough cut takes the
     * part off. Called by combat after the damage is applied (and before a death is resolved).
     */
    public void onHit(Actor a, Actor v, int dealt, DamageType type, float px, float py, float pz, float dirX, float dirZ, boolean deadly) {
        onHit(a, v, dealt, dealt, type, px, py, pz, dirX, dirZ, deadly);
    }

    /**
     * force: the blow's whole damage before it was capped at the HP the victim had left - how hard the cut really was.
     * (The killing blow's damage is capped at what remained, so a finishing cut read only from what it dealt was almost
     * never heavy enough to take anything off: that is why dismemberment did not work.)
     */

    public void onHit(Actor a, Actor v, int dealt, float force, DamageType type, float px, float py, float pz, float dirX, float dirZ, boolean deadly) {
        if (v.dummy || dealt <= 0) return;
        hits++;
        Part part = partAt(v, px, py, pz);
        Wounds w = of(v);
        boolean animal = v instanceof rpg.animal.Animal;
        float share = dealt / Math.max(1f, v.maxHp()), cutShare = Math.max(dealt, force) / Math.max(1f, v.maxHp());
        w.hurt[part.ordinal()] += share;
        w.last = part;
        if (a != null) w.by = a.id;
        if ((part == Part.LEG_R || part == Part.LEG_L) && type == DamageType.PIERCE && share >= .25f && !animal) w.legAt = g.time;
        float bleedy = switch (type) { case SLASH -> 1.2f; case PIERCE -> 1.0f; case BLUNT -> 0.25f; default -> 0f; };
        if (bleedy <= 0) return;
        // the hole's the size of the bullet, not of whatever health they had left for it to take
        if (deadly) share = Math.max(share, Math.min(.5f, cutShare));
        open(v,w,part,px,py,pz,flow(part,type,share));
        // the spray: droplets thrown along the blow - a mist of fine drops and heavier gouts - and where they land,
        // stains: on a wall behind (streaked the way the blow went), on the floor below
        int drops = 2 + Math.min(40, (int) (share * 108 * bleedy));
        if (g.fx != null) {
            for (int i = 0; i < Math.max(1, drops / 7); i++) g.fx.blood(px, py, pz, dirX, dirZ);
            g.fx.bloodMist(px, py, pz, dirX, dirZ, Math.min(1, share * 3 * bleedy));
        }
        spatter(px, py, pz, dirX, dirZ, share * bleedy * 1.5f, v.id, a == null ? 0 : a.id);
        // a deep cut to the throat opens an artery
        if (part == Part.HEAD && type == DamageType.SLASH && share >= 0.2f && !animal) of(v).spurtUntil = g.time + 4;
        float close = a == null ? 9 : (float) Math.hypot(a.x - v.x, a.z - v.z);
        if (a == g.player || a instanceof Npc) a.bloodied = Math.min(1, a.bloodied + share * bleedy * (close < 1.6f ? 1.5f : 0.6f));
        // blood on the body itself: the wound, where the blow landed on the figure; and on the one who struck close
        // (the striking hand and forearm, and the chest for a heavy cut)
        if (!animal) {
            float[] at = rpg.actor.Blood.locate(v, px, py, pz);
            // Adam: the stain is as big as what's coming out of it. A graze weeps, a chest pours
            float leaks = flow(part, type, share);
            boolean round = type == DamageType.PIERCE && !(a != null && v.cs.lastAttacker == a.id && !v.cs.lastRanged && v.cs.lastHurt == g.time);
            // a knife: the shirt first, and a hand on it before he knows what it is. Body or face, an arm's on its own
            if (!round && type != DamageType.BLUNT) {
                v.blood.stab((int) at[0], (int) at[1], at[2], at[3], .9f + Math.min(4.2f, leaks * 18), g.time);
                var plan = v.plan(); boolean head = at[0] == rpg.actor.Blood.HEAD; float hw = head ? plan.head[0] / 2f : plan.torso[0] * plan.girth / 2f, hd = head ? plan.head[2] / 2f : plan.torso[2] * plan.depth / 2f; int face = (int) at[1];
                if (leaks > .05f && face >= rpg.actor.Blood.RIGHT && face != rpg.actor.Blood.BACK && (head || at[0] == rpg.actor.Blood.TORSO)) {
                    v.stabbedAt = g.time; v.clutchRed = 0; v.clutchY = head ? 2 + (1 - at[3]) * plan.head[1] : 2 - at[3] * plan.torso[1];
                    v.clutchX = face == rpg.actor.Blood.FRONT ? (1 - 2 * at[2]) * hw : (face == rpg.actor.Blood.RIGHT ? 1 : -1) * (hw + 1.2f);
                    v.clutchZ = face == rpg.actor.Blood.FRONT ? -hd - 1.4f : face == rpg.actor.Blood.RIGHT ? (1 - 2 * at[2]) * hd : (2 * at[2] - 1) * hd;
                    if (!head && !deadly) fold(v, share, dirX, dirZ); else if (!deadly) flinch(v, dirX, dirZ);
                } else if (leaks > .05f && !deadly && (at[0] == rpg.actor.Blood.R_ARM || at[0] == rpg.actor.Blood.L_ARM)) nurse(v, at[0] == rpg.actor.Blood.R_ARM ? 1 : 2, share, dirX, dirZ);
            } else v.blood.wound((int) at[0], (int) at[1], at[2], at[3], type == DamageType.BLUNT ? Math.min(1.2f, share * 5) : .9f + Math.min(4.2f, leaks * 18), g.time);
            if (round) v.injuries.hole((int) at[0], (int) at[1], at[2], at[3], Math.min(.42f, .24f + share * .5f), rpg.actor.Injuries.ENTRY);
            // a round that hits hard comes out the other side, and that hole is the worse one
            if (type == DamageType.PIERCE && share > 0.1f && a != null && Math.hypot(a.x - v.x, a.z - v.z) > 1.8) {
                float[] out = rpg.actor.Blood.through(v, px, py, pz, dirX, dirZ);
                if (out != null && (int) out[0] == (int) at[0] && (int) out[1] != (int) at[1]) {
                    v.blood.wound((int) out[0], (int) out[1], out[2], out[3], 1.5f + Math.min(4.8f, leaks * 24), g.time);
                    v.injuries.hole((int) out[0], (int) out[1], out[2], out[3], Math.min(1.35f, .75f + share * 1.5f), rpg.actor.Injuries.EXIT);
                    // and it leaks like one
                    open(v, w, part, px + dirX * out[4], py, pz + dirZ * out[4], flow(part, type, share) * .45f);
                }
            }
        }
        if (a != null && !(a instanceof rpg.animal.Animal) && close < 1.7f) {
            // it was in him, so it's on the knife
            var held = a.eq.get(a.cs.offHand ? rpg.item.ItemDef.Slot.OFF : rpg.item.ItemDef.Slot.MAIN);
            if (held != null && type != DamageType.BLUNT && !v.cs.lastRanged && !dark.item.CityItems.firearm(held.def)) held.red = Math.min(1, Math.max(.45f, held.red + share));
            int arm = a.cs.offHand ? rpg.actor.Blood.L_ARM : rpg.actor.Blood.R_ARM;
            a.blood.add(arm, rpg.actor.Blood.FRONT, 0.35f + rnd.nextFloat() * 0.3f, 0.72f + rnd.nextFloat() * 0.22f, 1 + Math.min(3, share * 10), g.time);
            if (share * bleedy > 0.12f) a.blood.add(rpg.actor.Blood.TORSO, rpg.actor.Blood.FRONT, 0.25f + rnd.nextFloat() * 0.5f, 0.1f + rnd.nextFloat() * 0.5f, 1 + Math.min(3.5f, share * 9), g.time);
        }
        // a part off: a heavy cut, or a deadly one (the player keeps their limbs unless the blow kills); animals as people,
        // a leg, a wing, the tail or the head
        boolean[] whole = w.severed.clone();
        boolean cleave = type == DamageType.SLASH && part != Part.TORSO;
        if (cleave && !w.severed[part.ordinal()]) {
            boolean deadlyCut = deadly && cutShare >= 0.12f;
            boolean grievous = v != g.player && !deadly && part != Part.HEAD && w.hurt[part.ordinal()] >= (animal ? 0.45f : 0.6f) && cutShare >= (part == Part.TAIL ? 0.08f : 0.16f);
            if (deadlyCut || grievous) {
                if (animal) severAnimal((rpg.animal.Animal) v, part, dirX, dirZ, a);
                else if (part != Part.TAIL) sever(v, part, dirX, dirZ, a);
            }
        }
        // torn off: a shotgun's charge at close range or a blast takes the part it strikes - a head, an arm, a leg - when
        // it kills, or a limb it has already ruined; a killing blast to the trunk tears a limb away as well
        if (tear > 0 && !animal) {
            // one charge is one blow: the pellets of the blast that killed land with it, whichever registered
            // first - a pellet in the neck killing a man must not leave the rest of a point-blank charge to the head harmless
            if (deadly) { w.chargeKilledAt = g.time; w.chargeBy = a == null ? 0 : a.id; }
            else if (!v.alive && a != null && w.chargeBy == a.id && g.time - w.chargeKilledAt < 0.02) deadly = true;
            if (part != Part.TORSO && part != Part.TAIL && !w.severed[part.ordinal()]) {
                boolean killing = deadly && cutShare * tear >= 0.08f;
                boolean ruined = v != g.player && !deadly && part != Part.HEAD && w.hurt[part.ordinal()] >= 0.55f && cutShare * tear >= 0.18f;
                // overwhelming force - a charge at point blank, a blast at the body - does not take the part
                // off whole: it destroys it. How far past the threshold the blow went decides it, so it happens only to
                // the heaviest hits, never as a matter of course
                boolean destroy = killing && cutShare * tear >= (part == Part.HEAD ? OBLITERATE_HEAD : OBLITERATE_LIMB);
                if (killing || ruined) sever(v, part, dirX, dirZ, a, destroy);
            } else if (part == Part.TORSO && deadly && v != g.player && tear >= 1 && cutShare >= 0.6f) {
                Part[] limbs = {Part.ARM_R, Part.ARM_L, Part.LEG_R, Part.LEG_L, Part.HEAD};
                Part extra = limbs[(int) Math.floorMod(v.id * 31 + (long) (g.time * 7), limbs.length)];
                if (!w.severed[extra.ordinal()]) sever(v, extra, dirX, dirZ, a, cutShare * tear >= 1.2f);
            }
        }
    }

    /**
     * A blow to a body already dead (gamefixes: bodies could not be shot or dismembered). The dead do not bleed as the
     * living do - no heartbeat, no spurt - but a wound still opens, blood still marks what is near, the body is pushed
     * along the blow, and damage to a part adds up until it comes off: a heavy cut, a shotgun's charge close up, a blast,
     * or enough rounds into the same limb. Every wound is world state: what a body has been through stays with it.
     */
    public long corpseHits;
    public void corpseHit(Actor a, Npc body, float share, DamageType type, float tear, float px, float py, float pz, float dirX, float dirZ) {
        if (body.alive || share <= 0) return;
        corpseHit(a, body, share, type, tear, px, py, pz, dirX, dirZ, null);
    }
    public void corpseHit(Actor a, Npc body, float share, DamageType type, float tear, float px, float py, float pz, float dirX, float dirZ, CombatSystem.Pellet pellet) {
        corpseHits++;
        Part part = partAt(body, px, py, pz);
        Wounds w = of(body);
        w.hurt[part.ordinal()] += share;
        w.last = part;
        if (a != null) w.by = a.id;
        float wet = switch (type) { case SLASH -> 0.8f; case PIERCE -> 0.6f; case BLUNT -> 0.3f; default -> 0.2f; };
        open(body,w,part,px,py,pz,flow(part,type,share)*.35f);
        if (g.fx != null) {
            for (int i = 0; i < 1 + (int) Math.min(5, share * 10); i++) g.fx.blood(px, py, pz, dirX * 0.4f, dirZ * 0.4f);
            g.fx.bloodMist(px, py, pz, dirX, dirZ, Math.min(0.6f, share * 2 * wet));
        }
        spatter(px, py, pz, dirX, dirZ, share * wet, body.id, a == null ? 0 : a.id);
        float[] at = rpg.actor.Blood.locate(body, px, py, pz);
        // no pressure left in him: it seeps
        body.blood.wound((int) at[0], (int) at[1], at[2], at[3], .8f + Math.min(2.4f, share * 8 * wet), g.time);
        if (type == DamageType.PIERCE) body.injuries.hole((int) at[0], (int) at[1], at[2], at[3], Math.min(.42f, .24f + share * .5f), rpg.actor.Injuries.ENTRY);
        else if (type == DamageType.SLASH) body.injuries.cut(body, px, py, pz, Math.max(1, Math.round(share * body.maxHp())));
        if (g.sfx != null) g.sfx.play(type == DamageType.SLASH ? "soft.heavy" : "hit", px, py, pz, 0.5f);
        // the body moves with what struck it
        if (body.ragdoll != 0 && g.game != null && pellet != null) pellet.apply(g, body, body.ragdoll);
        else if (body.ragdoll != 0 && g.game != null) {
            float impulse = 25 + Math.min(120, share * 160) * (tear > 0 ? 1.6f : 1);
            g.game.commands().ragdollHit(body.ragdoll, ragdollPoint(body, px, py, pz), dirX, 0.15f, dirZ, impulse, impulse * 0.4f);
        }
        if (part == Part.TAIL || w.severed[part.ordinal()]) return;
        float total = w.hurt[part.ordinal()];
        if (part == Part.TORSO) {
            // a killing charge into the trunk of a body takes a limb with it, as it would the living
            if (tear >= 1 && share * tear >= 0.6f) {
                Part[] limbs = {Part.ARM_R, Part.ARM_L, Part.LEG_R, Part.LEG_L, Part.HEAD};
                Part extra = limbs[(int) Math.floorMod(body.id * 31 + corpseHits, limbs.length)];
                if (!w.severed[extra.ordinal()]) severAt(body, extra, dirX, dirZ, a, share * tear >= 1.2f, px, py, pz);
            }
            return;
        }
        boolean cut = type == DamageType.SLASH && (share >= 0.12f || total >= 0.5f);
        boolean torn = tear > 0 && share * tear >= 0.08f;
        boolean shotAway = total >= (part == Part.HEAD ? 1.4f : 1.0f);
        if (cut || torn || shotAway) {
            // A pellet arriving after a fatal neck hit is still part of that same close-range head shot.
            boolean sameCharge = a != null && w.chargeBy == a.id && w.chargeKilledAt == g.time;
            boolean destroy = torn && (part == Part.HEAD ? sameCharge || share * tear >= OBLITERATE_HEAD
                                                         : share * tear >= OBLITERATE_LIMB);
            severAt(body, part, dirX, dirZ, a, destroy, px, py, pz);
        }
    }
    /** A body's nearest ragdoll particle to a point (the reactions' own lookup, kept here for the dead). */
    private int ragdollPoint(Actor n, float px, float py, float pz) {
        if (g.reactions != null) return g.reactions.pointNear(n, px, py, pz);
        return 0;
    }
    /** As sever, but the part leaves from where the body actually lies (a corpse is not standing at its own feet). */
    private void severAt(Actor v, Part part, float dirX, float dirZ, Actor by, boolean destroy, float px, float py, float pz) {
        severFrom = new float[]{px, py, pz};
        try { sever(v, part, dirX, dirZ, by, destroy); } finally { severFrom = null; }
    }
    private float[] severFrom;

    /** The stump a fire left is charred, not raw: a scorch where the part was. */
    private static int region(Part p) { return switch (p) { case HEAD -> rpg.actor.Blood.HEAD; case ARM_R -> rpg.actor.Blood.R_ARM; case ARM_L -> rpg.actor.Blood.L_ARM; case LEG_R -> rpg.actor.Blood.R_LEG; case LEG_L -> rpg.actor.Blood.L_LEG; default -> rpg.actor.Blood.TORSO; }; }
    /** Cooked already: two scorches on the same bit of him. */
    private static boolean cooked(Actor v, Part p) { int r = region(p), n = 0; for (var m : v.blood.marks) if (m.scorch() && m.part() == r) n++; return n >= 2; }
    private void charStump(Actor v, Part p) {
        int region = p == Part.HEAD ? rpg.actor.Blood.TORSO : region(p);
        float vv = p == Part.HEAD ? 0.05f : 0.15f;
        v.blood.scorch(region, rpg.actor.Blood.TOP, 0.5f, 0.5f, 1.6f, g.time);
        v.blood.scorch(region, rpg.actor.Blood.FRONT, 0.5f, vv, 1.2f, g.time);
    }

    /**
     * An animal's part comes off (a leg, a wing, the tail, the head): a body of its own thrown along the blow, drawn from
     * the animal's own figure part; the stump bleeds; a lost leg lames it (see {@link #legs}), a lost head ends it.
     */
    public void severAnimal(rpg.animal.Animal an, Part part, float dirX, float dirZ, Actor by) {
        Wounds w = of(an);
        w.severed[part.ordinal()] = true;
        severs++;
        var f = rpg.render.AnimalModels.of(an.species, an.variant);
        float vs = rpg.render.AnimalModels.PX * an.scale();
        rpg.render.ItemModels.Model md;
        float[] joint;
        float sideSign = part == Part.ARM_R || part == Part.LEG_R ? 1 : part == Part.ARM_L || part == Part.LEG_L ? -1 : 0;
        switch (part) {
            case HEAD -> { md = f.head; joint = f.neck; }
            case TAIL -> { md = f.tail; joint = f.tailAt; }
            case ARM_R, ARM_L -> { md = f.bird ? f.wing : f.legFront; joint = f.bird ? f.wingAt : f.legF; }
            default -> { md = f.bird ? f.legFront : f.legBack; joint = f.bird ? f.legF : f.legB; }
        }
        if (md == null || joint == null) return;
        var vm = md.vox();
        float jx = joint[0] * (sideSign == 0 ? 1 : sideSign) * (f.bird && (part == Part.LEG_R || part == Part.LEG_L) ? 0.6f : 1), jy = f.bodyY + joint[1], jz = joint[2];
        // the part's middle, from its joint (its model's pivot)
        float cx = jx + (vm.sx / 2f - md.gx()), cy = jy + (vm.sy / 2f - md.gy()), cz = jz + (vm.sz / 2f - md.gz());
        float rx = (float) Math.cos(an.yaw), rz = (float) -Math.sin(an.yaw), bx = (float) Math.sin(an.yaw), bz = (float) Math.cos(an.yaw);
        float lx = an.x + (rx * cx + bx * cz) * vs, ly = an.y + cy * vs, lz = an.z + (rz * cx + bz * cz) * vs;
        float hx = Math.max(0.03f, vm.sx * vs / 2), hy = Math.max(0.03f, vm.sy * vs / 2), hz = Math.max(0.03f, vm.sz * vs / 2);
        long body = g.game.reserve(AstrattoNative.KIND_RIGID);
        float sp = 1.8f + rnd.nextFloat() * 1.4f, ang = an.yaw;
        float mass = Math.max(0.2f, an.species.w * an.species.w * an.species.h * 420 * an.scale() * an.scale() * an.scale() * (part == Part.HEAD ? 0.07f : part == Part.TAIL ? 0.02f : 0.06f));
        g.game.commands().rigidCreate(body, AstrattoNative.SHAPE_BOX, AstrattoNative.RIGID_DEBRIS | AstrattoNative.RIGID_NO_MOVERS, hx, hy, hz, mass,
                lx, ly, lz, (float) Math.cos(ang / 2), 0, (float) Math.sin(ang / 2), 0,
                dirX * sp, 1.4f + rnd.nextFloat(), dirZ * sp, (rnd.nextFloat() - 0.5f) * 10, (rnd.nextFloat() - 0.5f) * 6, (rnd.nextFloat() - 0.5f) * 10, 0.7f, 0.05f, 0, null);
        Limb l = new Limb(body, an.id, part, null, Math.max(hx, Math.max(hy, hz)) * 2);
        l.species = an.species; l.variant = an.variant; l.scale = an.scale();
        limbs.add(l);
        evidence(Kind.LIMB, lx, rpg.world.Ground.at(lx, lz), lz, 0.4f, an.id, by == null ? 0 : by.id);
        w.bleed = Math.min(2.5f, w.bleed + (part == Part.HEAD ? 2f : part == Part.TAIL ? 0.3f : 0.7f));
        if (g.fx != null) for (int i = 0; i < 5; i++) g.fx.blood(lx, ly, lz, dirX * 0.5f, dirZ * 0.5f);
        for (int i = 0; i < 2; i++) spatter(lx, ly, lz, dirX + (rnd.nextFloat() - 0.5f), dirZ + (rnd.nextFloat() - 0.5f), 0.4f, an.id, by == null ? 0 : by.id);
        pool(an.x, an.z, 0.45f, an.id, by == null ? 0 : by.id);
        if (g.sfx != null) {
            g.sfx.play("soft.heavy", lx, ly, lz, 0.85f);
            if (part != Part.HEAD && an.alive && g.animals != null) g.animals.sound(an, an.species.hurtSound, 1f);
        }
        if (part == Part.ARM_R || part == Part.ARM_L || part == Part.LEG_R || part == Part.LEG_L) { an.cs.cancel(); an.cs.staggered = Math.max(an.cs.staggered, 1.5f); }
        if (an.alive && g.animals != null && by != null) g.animals.onHurt(an, by);
        g.state.commit("Dismembered", by == null ? 0 : by.id, an.id, Places.jurisdiction(an.x, an.z), 0, an.kind() + " " + part.name());
    }

    /** Stains where a spray lands: rays from the wound along the blow and down, stopping at the first face. */
    /** (whose blood, and who drew it: evidence keeps both, so an outlaw's blood is known as one) */
    private void spatter(float px, float py, float pz, float dx, float dz, float amount, long source, long culprit) {
        if(amount<.025f) return;
        int rays=1+Math.min(7,(int)(amount*10));
        for (int i = 0; i < rays; i++) {
            float sx = dx + (rnd.nextFloat() - 0.5f) * 0.9f, sz = dz + (rnd.nextFloat() - 0.5f) * 0.9f, sy = (rnd.nextFloat() - 0.55f) * 1.3f;
            Voxels.Hit h = g.vox.ray(px, py, pz, sx, sy, sz, 4.2f, true);
            if (!h.hit || h.block == Blocks.WATER) continue;
            // Adam: a few big ones and a lot of small ones, thrown on the way the blow went. Every splash the same size is a rubber stamp
            float size = (.06f + .27f * (float) Math.pow(rnd.nextFloat(), 2.2))*Math.min(1,amount*3), fast = (float) Math.max(1e-3, Math.hypot(sx, sz)), wx = sx / fast, wz = sz / fast;
            surfaceStain(h.x,h.y,h.z,h.nx,h.ny,h.nz,size);
            for(int drop=0;drop<4;drop++) {
                float far=(.4f+1.8f*rnd.nextFloat())*size+.05f,off=(rnd.nextFloat()-.5f)*far*.8f,drip=size*(.1f+.28f*rnd.nextFloat())*(1-.12f*drop);
                if(h.ny!=0) surfaceStain(h.x+wx*far-wz*off,h.y,h.z+wz*far+wx*off,h.nx,h.ny,h.nz,drip);
                else surfaceStain(h.x+(h.nx==0?off*2:0),h.y+(rnd.nextFloat()-.6f)*far,h.z+(h.nx!=0?off*2:0),h.nx,h.ny,h.nz,drip);
            }
            if (h.ny == 0 && amount > 0.12f) {
                // on a wall it runs: a streak of smaller stains below the splash, the heavier the blow the longer
                int run = 2 + (int) Math.min(5, amount * 12);
                for (int k = 1; k <= run; k++) surfaceStain(h.x + h.nx * 0.002f, h.y - k * size * 0.32f, h.z + h.nz * 0.002f, h.nx, h.ny, h.nz, size * (0.55f - k * 0.05f));
            }
        }
    }

    /**
     * The heart pushing blood out of an opened artery: a gout thrown up and out with each beat (about a second apart),
     * weakening as the body fails, landing as spatter beyond and pooling below.
     */
    /**
     * A knife in the belly takes the wind out of him: he folds over it and goes back a step, and a deep one puts him on his knees.
     * In a fight he's back in it within the second, or whoever has the knife wins every time. There it's only his knees when he's nearly done for anyway,
     * and once a fight. The player keeps his legs, he only looks it.
     */
    /** Off only for the ten fights that count what it does to a fight. */
    public static boolean FOLDS = true;
    private void fold(Actor v, float share, float dirX, float dirZ) {
        if (g.time - v.foldAt < 4 || v.ragdoll != 0 || v.riding != 0 || v.reacting) return;
        long foe = v instanceof Npc n ? n.fightTarget : v == g.player ? g.player.id : 0; boolean fighting = foe != 0;
        v.foldAt = g.time; v.foldDeep = Math.clamp(share / .3f, .2f, 1); v.foldFor = fighting ? .6f + .3f * v.foldDeep : 4;
        if (v == g.player || !FOLDS) return;
        v.cs.cancel(); v.cs.staggered = Math.max(v.cs.staggered, .6f + .3f * v.foldDeep);
        float l = (float) Math.hypot(dirX, dirZ);
        if (l > .01f && v.body != 0) g.game.commands().moverPlace(v.body, v.x, v.y, v.z, dirX / l * 2.2f, 0, dirZ / l * 2.2f);
        boolean knees = fighting ? v.hp < v.maxHp() * .2f && (v.kneltFor != foe || g.time - v.kneltAt > 60) : v.foldDeep > .6f;
        if (knees) { v.kneltFor = foe; v.kneltAt = g.time; v.foldFor = fighting ? 3 : 2 + 3 * v.foldDeep; v.kneesUntil = g.time + v.foldFor; v.cs.staggered = v.foldFor; }
    }
    /** The arm got in the way of the knife. He snatches it back, half a step with it, and the other hand goes round it. In a fight he's only got time to snatch. */
    private void nurse(Actor v, int arm, float share, float dirX, float dirZ) {
        if (g.time - v.armHitAt < 1.5 || v.ragdoll != 0 || v.riding != 0 || v.reacting) return;
        boolean fighting = v == g.player || v instanceof Npc n && n.fightTarget != 0;
        v.armHitAt = g.time; v.armHit = arm; v.armFor = fighting ? .35f : 2.5f + 4 * Math.min(.5f, share);
        flinch(v, dirX, dirZ);
    }
    /** Half a step away from it. Arm or face, nobody stands there and takes it, unless he's fighting back. */
    private void flinch(Actor v, float dirX, float dirZ) {
        if (v == g.player || !FOLDS || v.ragdoll != 0 || v.riding != 0 || v.reacting || v instanceof Npc n && n.fightTarget != 0) return;
        v.cs.cancel(); v.cs.staggered = Math.max(v.cs.staggered, .4f); float l = (float) Math.hypot(dirX, dirZ);
        if (l > .01f && v.body != 0) g.game.commands().moverPlace(v.body, v.x, v.y, v.z, dirX / l * 2f, 0, dirZ / l * 2f);
    }
    /** A hand on the hole for as long as it bleeds. The left one; the right if the left is hurt, gone or busy; neither if he hasn't got one free. */
    private void clutch(Actor a, float dt) {
        boolean holding = false;
        if (a.alive && a.ragdoll == 0 && g.time - a.stabbedAt > .12 && g.time - a.stabbedAt < 90) {
            Wounds w = wounds.get(a.id);
            if (w != null && w.bleed > .05f) {
                boolean left = !w.lost(Part.ARM_L) && w.hurt[Part.ARM_L.ordinal()] < .25f && a.off() == null, right = !w.lost(Part.ARM_R) && w.hurt[Part.ARM_R.ordinal()] < .25f && (a.main() == null || a.sheathed);
                int hand = left ? 1 : right ? 0 : -1;
                if (a.clutch < .02f) a.clutchHand = hand;
                a.clutchBoth = left && right;
                holding = hand >= 0 && hand == a.clutchHand;
            }
        }
        if (!holding && a.clutch <= 0) return;
        a.clutch = Math.clamp(a.clutch + (holding ? dt / .28f : -dt / .5f), 0, 1);
        // it runs out between his fingers
        if (holding && a.clutch >= 1 && g.fx != null && g.time - a.stabbedAt < 20 && a.posePts != null && rnd.nextFloat() < dt * 5) { int j = (a.clutchHand == 1 ? RD_L_WRIST : RD_R_WRIST) * 3; if (j + 2 < a.posePts.length) g.fx.drip(a.posePts[j], a.posePts[j + 1] - .06f, a.posePts[j + 2]); }
        // and it comes away red: at once, then more
        int arm = a.clutchHand == 1 ? rpg.actor.Blood.L_ARM : rpg.actor.Blood.R_ARM;
        // bent over it nobody sees his belly. His hands, his sleeves and his thighs are what's left to look at, so that's where it has to be
        if (holding && a.clutch >= 1 && a.clutchRed >= 3 && a.clutchRed < 7 && g.time - a.stabbedAt > .45 + a.clutchRed * .45) {
            int n = a.clutchRed++, leg = n % 2 == 0 ? rpg.actor.Blood.R_LEG : rpg.actor.Blood.L_LEG, other = arm == rpg.actor.Blood.L_ARM ? rpg.actor.Blood.R_ARM : rpg.actor.Blood.L_ARM;
            a.blood.wound(leg, rpg.actor.Blood.FRONT, n % 2 == 0 ? .7f : .3f, .08f + .1f * (n - 3), 3.4f, g.time);
            if (n < 5) { a.blood.add(arm, rpg.actor.Blood.FRONT, .5f, .74f, 2.6f, g.time); if (a.clutchBoth) a.blood.add(other, rpg.actor.Blood.FRONT, .5f, .78f, 2.4f, g.time); }
        }
        if (holding && a.clutch >= 1 && a.clutchRed < 3 && g.time - a.stabbedAt > .45 + a.clutchRed * .45) {
            if (a.clutchBoth) { int other = arm == rpg.actor.Blood.L_ARM ? rpg.actor.Blood.R_ARM : rpg.actor.Blood.L_ARM; a.blood.add(other, a.clutchRed == 1 ? rpg.actor.Blood.BOTTOM : a.clutchRed == 0 ? rpg.actor.Blood.FRONT : other == rpg.actor.Blood.L_ARM ? rpg.actor.Blood.LEFT : rpg.actor.Blood.RIGHT, .5f, a.clutchRed == 1 ? .5f : .9f, 2.4f + a.clutchRed * .4f, g.time); }
            a.blood.add(arm, a.clutchRed == 1 ? rpg.actor.Blood.BOTTOM : a.clutchRed == 0 ? rpg.actor.Blood.FRONT : arm == rpg.actor.Blood.L_ARM ? rpg.actor.Blood.RIGHT : rpg.actor.Blood.LEFT, .5f, a.clutchRed == 1 ? .5f : .93f, 2.4f + a.clutchRed * .4f, g.time);
            a.clutchRed++;
        }
    }

    /** How long one beat squirts for (s). */
    static final double JET = .42;
    /** How hard it comes through one beat (0..1 of it): all of it at once, then it sags to a dribble. Let it swell first and the slow start drops straight down: a stream with a corner in it. Let it sag too far and it hangs down his shirt like a bit of red string. */
    private static float beat(float t) { return .5f + .5f * (float) Math.pow(1 - Math.clamp(t, 0, 1), .8); }
    private void spurt(Actor a, Wounds w) {
        float beat = (float) Math.max(0.25, (w.spurtUntil - g.time) / 6);
        // out of the end of what's left: sideways off a shoulder or a hip, ahead from anywhere else
        Part from = w.openings.isEmpty() ? null : w.openings.getLast().part;
        float turn = from == null || !w.lost(from) ? 0 : from == Part.ARM_R || from == Part.LEG_R ? -1.35f : from == Part.ARM_L || from == Part.LEG_L ? 1.35f : 0;
        float yaw = a.yaw + turn + (rnd.nextFloat() - 0.5f) * (turn == 0 ? 1.2f : 0.7f), dx = (float) -Math.sin(yaw), dz = (float) -Math.cos(yaw);
        float[] at = outlet(a,w.openings.isEmpty() ? null : w.openings.getLast());
        w.jetUntil = g.time + JET; w.jet = beat; w.jetX = dx; w.jetZ = dz;
        spatter(at[0],at[1],at[2],dx*1.6f,dz*1.6f,.5f*beat,a.id,w.by);
    }

    /** Rain's work on blood: seconds of a downpour to rinse a blade clean, the chance a stain on the body goes each two seconds, a pool's size lost a second. */
    /** The size under which a pool the rain has worn down is gone. */
    static final float WASHED_OUT = rpg.Tuning.f("weather.washedOut", 0.12f);
    static final float RINSE_BLADE = rpg.Tuning.f("weather.rinseBlade", 45f), RINSE_CHANCE = rpg.Tuning.f("weather.rinseChance", 0.35f), POOL_WASH = rpg.Tuning.f("weather.poolWash", 0.012f);

    /** Blood on the floor under someone (a drip, a wound, the pool round a body). */
    public void pool(float x, float z, float size, long source, long culprit) {
        Actor owner=g.actor(source);
        deposit(x,owner==null?Places.FLOOR+2:owner.y+owner.height,z,size,source,culprit);
    }

    private record Fall(double due,float x,float y,float z,float volume,long source,long culprit) {}
    private final List<Fall> falling=new ArrayList<>();

    private void deposit(float x,float height,float z,float size,long source,long culprit) {
        deposit(x,height,z,size,source,culprit,false);
    }
    private void deposit(float x,float height,float z,float size,long source,long culprit,boolean inFlight) {
        int bx=(int)Math.floor(x),bz=(int)Math.floor(z),from=(int)Math.floor(height);
        if (bx < 0 || bz < 0 || bx >= g.vox.sizeX() || bz >= g.vox.sizeZ()) {
            if (rpg.render.Look.county(rpg.render.Look.countyAt(x,z)).sea()) water.deposit(x,z,size);
            return;
        }
        int top = -1;
        for (int y = Math.min(rpg.world.WorldMap.active().sizeY-1,from); y >= 0; y--) {
            if (g.vox.block(bx,y,bz) == Blocks.WATER) { water.deposit(x,z,size); return; }
            if (g.vox.solid(bx,y,bz)) { top = y; break; }
        }
        if (top < 0) return;
        float y = top + 1;
        if(size<=0) return;
        if(inFlight && height>y+.04f && falling.size()<384) {
            double flight=(Math.sqrt(.16+44*(height-y))-.4)/22;   // lands when the drop you saw lands
            falling.add(new Fall(g.time+flight,x,y,z,size,source,culprit));
            return;
        }
        // Keep deposits on different storeys and from different victims distinct for forensics.
        Evidence nearest=null;
        double range=.8;
        for(Evidence e:evidence) {
            if(e.kind!=Kind.BLOOD || Math.abs(e.y-y)>.05f || e.source!=source || e.culprit!=culprit) continue;
            double distance=Math.hypot(e.x-x,e.z-z);
            if(distance<range && distance<.19+e.radius(g.time)) { nearest=e; range=distance; }
        }
        // one drop's a splat, it takes a few in the same place to make a puddle
        if(nearest!=null || size>=.12f) flow.pour(x,y,z,size,source,culprit);
        if(nearest!=null) { nearest.feed(size,g.time); return; }
        stain(x,y,z,0,1,0,Math.min(.42f,size));
        evidence(Kind.BLOOD, x, y, z, size, source, culprit);
    }

    private void surfaceStain(float x,float y,float z,float nx,float ny,float nz,float size) {
        if(!g.vox.solid((int)Math.floor(x-nx*0.03f),(int)Math.floor(y-ny*0.03f),(int)Math.floor(z-nz*0.03f)))return;
        stain(x,y,z,nx,ny,nz,size);
    }

    private void stain(float x, float y, float z, float nx, float ny, float nz, float size) {
        stains.add(new Stain(x, y, z, nx, ny, nz, size, rnd.nextFloat() * 6.28f));
        stainCount++;
        if (stains.size() > 512) stains.remove(0);
    }

    /** A bloody print on the floor (someone walked through blood): a small stain, no new evidence of its own. */
    public void print(float x, float y, float z, float size) { stain(x, y + 0.01f, z, 0, 1, 0, size); }

    public Evidence evidence(Kind k, float x, float y, float z, float size, long source, long culprit) {
        Evidence e = new Evidence(nextId++, k, x, y, z, size, g.time, source, culprit);
        e.wetAt = g.time;
        evidence.add(e);
        return e;
    }

    /** A part comes off: a body of its own thrown along the blow, a gush, a scream, and what the injured can no longer do. */
    public void sever(Actor v, Part part, float dirX, float dirZ, Actor by) { sever(v, part, dirX, dirZ, by, false); }

    /**
     * A part comes off: thrown along the blow as a body of its own, drawn from the victim's own figure; or, destroyed
     * (destroy), it is gone entirely - torn into flesh and bone thrown with the blast and a heavy spray of blood, with
     * nothing left to pick up.
     */
    public void sever(Actor v, Part part, float dirX, float dirZ, Actor by, boolean destroy) {
        Wounds w = of(v);
        if (w.lost(part)) return;
        int joint = switch(part) {
            case ARM_R -> RD_R_SHOULDER;
            case ARM_L -> RD_L_SHOULDER;
            case LEG_R -> RD_R_HIP;
            case LEG_L -> RD_L_HIP;
            default -> RD_NECK;
        };
        w.openings.removeIf(o -> o.part==part);
        if (w.openings.size()>=8) w.openings.remove(0);
        w.openings.add(new Opening(part,joint*3,0,0,0,.8f));
        w.severed[part.ordinal()] = true;
        severs++;
        if (destroy) { obliterate(v, part, dirX, dirZ, by); return; }
        Body b = v.plan();
        float px = Body.PX;
        float rx = (float) Math.cos(v.yaw), rz = (float) -Math.sin(v.yaw);
        float side = part == Part.ARM_R || part == Part.LEG_R ? 1 : part == Part.ARM_L || part == Part.LEG_L ? -1 : 0;
        float lx, ly, lz, hx, hy, hz, len;
        // Adam: what's left on him isn't on the floor as well. The box starts at the tear
        float kept = part == Part.HEAD ? 0 : -rpg.render.Stump.at(part == Part.ARM_R || part == Part.ARM_L ? rpg.render.CharModel.Seg.R_ARM_UP : rpg.render.CharModel.Seg.R_LEG_UP);
        switch (part) {
            case HEAD -> { len = b.head[1] * px; lx = v.x; ly = v.y + (b.neckY() + b.head[1] / 2f) * px; lz = v.z; hx = b.head[0] * px / 2; hy = len / 2; hz = b.head[2] * px / 2; }
            case ARM_R, ARM_L -> { len = (-Body.ARM_END - kept) * px; lx = v.x + rx * side * b.shoulderX() * px; ly = v.y + (b.shoulderY() - kept) * px - len / 2; lz = v.z + rz * side * b.shoulderX() * px;
                hx = b.arm[0] * b.limb * px / 2; hy = len / 2; hz = b.arm[2] * px / 2; }
            default -> { len = (Body.THIGH + Body.SHIN - kept) * px; lx = v.x + rx * side * b.hipX() * px; ly = v.y + len / 2; lz = v.z + rz * side * b.hipX() * px;
                hx = b.leg[0] * b.limb * px / 2; hy = len / 2; hz = b.leg[2] * px / 2; }
        }
        if (severFrom != null) { lx = severFrom[0]; ly = Math.max(severFrom[1], v.y + hy); lz = severFrom[2]; }
        long body = g.game.reserve(AstrattoNative.KIND_RIGID);
        float sp = 2.2f + rnd.nextFloat() * 1.5f, ang = v.yaw;
        g.game.commands().rigidCreate(body, AstrattoNative.SHAPE_BOX, AstrattoNative.RIGID_DEBRIS | AstrattoNative.RIGID_NO_MOVERS,
                Math.max(0.04f, hx), Math.max(0.05f, hy), Math.max(0.04f, hz), part == Part.HEAD ? 4.5f : part == Part.ARM_R || part == Part.ARM_L ? 3.5f : 9f,
                lx, ly, lz, (float) Math.cos(ang / 2), 0, (float) Math.sin(ang / 2), 0,
                dirX * sp, 1.6f + rnd.nextFloat(), dirZ * sp, (rnd.nextFloat() - 0.5f) * 12, (rnd.nextFloat() - 0.5f) * 6, (rnd.nextFloat() - 0.5f) * 12, 0.7f, 0.05f, 0, null);
        Limb cut = new Limb(body, v.id, part, v.look.copy(), len);
        limbs.add(cut);
        evidence(Kind.LIMB, lx, rpg.world.Ground.at(lx, lz), lz, 0.6f, v.id, by == null ? 0 : by.id);
        // the gush. Unless it was cooked before it came off, then there's sod all left to gush
        boolean burnt = cooked(v, part); w.burnt[part.ordinal()] = burnt;
        if (burnt) { charStump(v, part); w.openings.removeIf(o -> o.part == part); }
        else { w.spurtUntil = g.time + 6; w.bleed = Math.min(2.5f, w.bleed + (part == Part.HEAD ? 2f : 0.75f)); }
        if (g.fx != null) { for (int i = 0; i < 10; i++) g.fx.blood(lx, ly, lz, dirX * (.35f + .06f * i), dirZ * (.35f + .06f * i)); g.fx.bloodMist(lx, ly, lz, dirX, dirZ, .8f); }
        for (int i = 0; i < 5; i++) spatter(lx, ly, lz, dirX + (rnd.nextFloat() - 0.5f), dirZ + (rnd.nextFloat() - 0.5f), 0.5f, v.id, by == null ? 0 : by.id);
        if (g.sfx != null) {
            g.sfx.play("soft.heavy", lx, ly, lz, 0.9f);
            if (part != Part.HEAD && v.alive && !(v instanceof rpg.animal.Animal)) g.sfx.voice(v.look.female ? "hurt.female" : "hurt.male", v.x, v.y + 1.6f, v.z, 1f, 0.9f);
        }
        // what it can no longer do
        soak(v, part);
        if (part == Part.ARM_R) dropHeld(v, ItemDef.Slot.MAIN);
        if (part == Part.ARM_L) dropHeld(v, ItemDef.Slot.OFF);
        // nobody stands there with an arm off
        if (v.alive && !(v instanceof rpg.animal.Animal) && (part == Part.ARM_R || part == Part.ARM_L)) { v.foldAt = -99; v.clutchX = part == Part.ARM_R ? 1 : -1; fold(v, 1, dirX, dirZ); }
        if (part == Part.LEG_R || part == Part.LEG_L) { v.cs.cancel(); v.cs.staggered = Math.max(v.cs.staggered, 2.5f); offTheirFeet(v, part, dirX, dirZ); }
        if (v instanceof Npc n && v.alive && part != Part.HEAD) { n.say(part == Part.ARM_R || part == Part.ARM_L ? "My arm!" : "My leg!", g.time + 3); n.nextThink = 0; }
        if (v instanceof Npc n) limbsToBody(n);
        g.state.commit("Dismembered", by == null ? 0 : by.id, v.id, Places.jurisdiction(v.x, v.z), 0, part.name());
    }

    /** The part destroyed: where it was, a burst of flesh and blood; the stump bleeds; the body loses what it did. */
    private void obliterate(Actor v, Part part, float dirX, float dirZ, Actor by) {
        obliterated++;
        Body b = v.plan();
        float px = Body.PX, rx = (float) Math.cos(v.yaw), rz = (float) -Math.sin(v.yaw);
        float side = part == Part.ARM_R || part == Part.LEG_R ? 1 : part == Part.ARM_L || part == Part.LEG_L ? -1 : 0;
        float lx = v.x, lz = v.z, ly;
        switch (part) {
            case HEAD -> ly = v.y + (b.neckY() + b.head[1] / 2f) * px;
            case ARM_R, ARM_L -> { ly = v.y + b.shoulderY() * px - (Body.UPPER_ARM + Body.FOREARM) * px / 2; lx += rx * side * b.shoulderX() * px; lz += rz * side * b.shoulderX() * px; }
            default -> { ly = v.y + (Body.THIGH + Body.SHIN) * px / 2; lx += rx * side * b.hipX() * px; lz += rz * side * b.hipX() * px; }
        }
        long who = by == null ? 0 : by.id;
        if (g.fx != null) {
            g.fx.gibs(lx, ly, lz, dirX, dirZ, part == Part.HEAD ? 26 : 18);
            chunks(lx, ly, lz, dirX, dirZ, part == Part.HEAD ? 9 : 7, v.look.skinRgb(), part == Part.HEAD ? Appearance.hairColor(v.look.hairColor) : v.look.skinRgb(), v.id, who);
            for (int i = 0; i < 9; i++) g.fx.blood(lx, ly, lz, dirX * 0.8f, dirZ * 0.8f);
            g.fx.bloodMist(lx, ly, lz, dirX, dirZ, 1f);
            g.fx.bloodMist(lx, ly, lz, -dirX * 0.3f, -dirZ * 0.3f, 0.6f);
        }
        for (int i = 0; i < 3; i++) spatter(lx,ly,lz,dirX+rnd.nextFloat()-.5f,dirZ+rnd.nextFloat()-.5f,.65f,v.id,who);
        w(v).spurtUntil = g.time + 6;
        w(v).bleed = Math.min(2.5f, w(v).bleed + (part == Part.HEAD ? 2f : 1f));
        soak(v, part);
        if (g.sfx != null) { g.sfx.play("soft.heavy", lx, ly, lz, 1f); g.sfx.play("soft.heavy", lx, ly, lz, 0.7f, 0.8f, 18); }
        if (part == Part.ARM_R) dropHeld(v, ItemDef.Slot.MAIN);
        if (part == Part.ARM_L) dropHeld(v, ItemDef.Slot.OFF);
        if (part == Part.LEG_R || part == Part.LEG_L) { v.cs.cancel(); v.cs.staggered = Math.max(v.cs.staggered, 2.5f); offTheirFeet(v, part, dirX, dirZ); }
        if (v instanceof Npc n) limbsToBody(n);
        g.state.commit("Dismembered", who, v.id, Places.jurisdiction(v.x, v.z), 0, part.name() + " destroyed");
    }
    private Wounds w(Actor v) { return of(v); }

    /** A lump of somebody: how big, what colour, whose, and when it came off them. */
    public static final class Chunk {
        public final long body, owner; public final float w, h, d; public final int rgb;
        final double at; final long by; boolean landed;
        Chunk(long body, long owner, long by, float w, float h, float d, int rgb, double at) { this.body = body; this.owner = owner; this.by = by; this.w = w; this.h = h; this.d = d; this.rgb = rgb; this.at = at; }
    }
    public final List<Chunk> chunks = new ArrayList<>();
    static final int CHUNKS = 48;
    static final double CHUNK_FOR = 150;
    /** What's left of a part that isn't there any more: meat, skin and bone, thrown the way the blast went, and it stays where it lands. */
    private void chunks(float x, float y, float z, float dirX, float dirZ, int n, int skin, int outside, long who, long by) {
        if (g.game == null) return;
        int[] meat = {0x7A1A1C, 0x5C1013, 0x8E2A2A};
        for (int i = 0; i < n; i++) {
            float big = .035f + rnd.nextFloat() * .045f, w = big, h = big * (.5f + rnd.nextFloat() * .5f), d = big * (.7f + rnd.nextFloat() * .6f);
            int rgb = i % 4 == 1 ? 0xCDBFA2 : i % 4 == 3 ? (i % 8 == 3 ? outside : skin) : meat[i % 3];
            if (i % 4 == 1) { w *= .5f; h *= .5f; }
            long body = g.game.reserve(AstrattoNative.KIND_RIGID);
            float sp = 1.4f + rnd.nextFloat() * 3.2f;
            g.game.commands().rigidCreate(body, AstrattoNative.SHAPE_BOX, AstrattoNative.RIGID_DEBRIS | AstrattoNative.RIGID_NO_MOVERS, w / 2, h / 2, d / 2, .15f,
                    x + (rnd.nextFloat() - .5f) * .14f, y + (rnd.nextFloat() - .5f) * .14f, z + (rnd.nextFloat() - .5f) * .14f, 1, 0, 0, 0,
                    dirX * sp + (rnd.nextFloat() - .5f) * 2.4f, 1.2f + rnd.nextFloat() * 2.4f, dirZ * sp + (rnd.nextFloat() - .5f) * 2.4f,
                    (rnd.nextFloat() - .5f) * 22, (rnd.nextFloat() - .5f) * 22, (rnd.nextFloat() - .5f) * 22, .8f, .05f, 0, null);
            chunks.add(new Chunk(body, who, by, w, h, d, rgb, g.time));
        }
        while (chunks.size() > CHUNKS) g.game.commands().release(chunks.remove(0).body);
    }
    private void chunkTick() {
        for (Iterator<Chunk> it = chunks.iterator(); it.hasNext(); ) {
            Chunk k = it.next();
            if (g.time - k.at > CHUNK_FOR) { g.game.commands().release(k.body); it.remove(); continue; }
            if (k.landed || g.time - k.at < .25) continue;
            var r = g.lastRigids.body(k.body);
            if (r == null || g.vox == null) continue;
            float floor = g.vox.groundY(r.x, r.y + .2f, r.z);
            if (r.y - floor > .1f) continue;
            // a wet smack where it first comes down
            k.landed = true;
            stain(r.x, floor + .01f, r.z, 0, 1, 0, .07f + k.w * 1.6f);
        }
    }
    /** A leg's gone, so they go too: over on the side it isn't holding up any more. */
    private void offTheirFeet(Actor v, Part leg, float dirX, float dirZ) {
        if (!v.alive || v instanceof rpg.animal.Animal || g.reactions == null) return;
        float side = leg == Part.LEG_R ? 1 : -1, rx = (float) Math.cos(v.yaw) * side, rz = (float) -Math.sin(v.yaw) * side;
        g.reactions.knockDown(v, rx + dirX * .5f, rz + dirZ * .5f, 38, v.x, v.y + v.height * .55f, v.z);
    }

    /** The clothes round a lost part take the gush: the body beside the stump, never the part that isn't there. */
    private void soak(Actor v, Part part) {
        if (v instanceof rpg.animal.Animal) return;
        var b = v.blood; double t = g.time;
        int torso = rpg.actor.Blood.TORSO, front = rpg.actor.Blood.FRONT, back = rpg.actor.Blood.BACK, right = rpg.actor.Blood.RIGHT, left = rpg.actor.Blood.LEFT;
        boolean r = part == Part.ARM_R || part == Part.LEG_R;
        switch (part) {
            case HEAD -> { b.wound(torso, rpg.actor.Blood.TOP, 0.5f, 0.5f, 6, t); b.wound(torso, front, 0.5f, 0.05f, 5, t); b.wound(torso, back, 0.5f, 0.05f, 4, t); }
            case ARM_R, ARM_L -> {
                // the shirt's wet before the arm's on the floor. It used to start as a dot and be white for a second
                b.add(torso, r ? right : left, .5f, .16f, 3.8f, t); b.add(torso, front, r ? .08f : .92f, .14f, 2.8f, t);
                b.stab(torso, r ? right : left, 0.5f, 0.2f, 6.5f, t);
                b.stab(torso, front, r ? 0.06f : 0.94f, 0.2f, 5.5f, t); b.wound(torso, back, r ? 0.94f : 0.06f, 0.2f, 4, t);
                b.wound(r ? rpg.actor.Blood.R_LEG : rpg.actor.Blood.L_LEG, r ? right : left, 0.5f, 0.12f, 3, t);
            }
            case LEG_R, LEG_L -> {
                b.wound(torso, front, r ? 0.22f : 0.78f, 0.93f, 4.5f, t); b.wound(torso, back, r ? 0.78f : 0.22f, 0.93f, 4, t);
                b.wound(r ? rpg.actor.Blood.L_LEG : rpg.actor.Blood.R_LEG, r ? right : left, 0.5f, 0.2f, 4.5f, t);
            }
            default -> { }
        }
    }

    private void dropHeld(Actor v, ItemDef.Slot slot) {
        ItemStack s = v.eq.get(slot);
        if (s == null) return;
        v.eq.set(slot, null);
        g.objects.drop(s, v.x + (float) Math.cos(v.yaw) * 0.5f, rpg.world.Ground.at(v.x + (float) Math.cos(v.yaw) * 0.5f, v.z - (float) Math.sin(v.yaw) * 0.5f) + 0.05f, v.z - (float) Math.sin(v.yaw) * 0.5f);
        v.cs.cancel();
        v.cs.blocking = false;
    }

    /** Jon: a round through the leg and you're staying down there a while. Nobody shot in the thigh is up and strolling in five seconds. */
    public boolean legShot(Npc n) { Wounds w = wounds.get(n.id); return w != null && g.time - w.legAt < 18 + Math.floorMod(n.id, 14L); }

    /** Whether a body can walk (a leg lost: it cannot; one badly hurt: it limps). Movement speed share. */
    public float legs(Actor a) {
        Wounds w = wounds.get(a.id);
        if (w == null) return 1;
        if (a instanceof rpg.animal.Animal an) {
            // a four-legged animal limps on three and cannot go on two; a bird hops on one
            boolean bird = an.species.plan == rpg.animal.Species.Plan.BIRD;
            int lost = (w.lost(Part.LEG_R) ? 1 : 0) + (w.lost(Part.LEG_L) ? 1 : 0) + (bird ? 0 : (w.lost(Part.ARM_R) ? 1 : 0) + (w.lost(Part.ARM_L) ? 1 : 0));
            if (lost == 0) return 1;
            return lost == 1 ? (bird ? 0.4f : 0.45f) : 0.08f;
        }
        if (w.lost(Part.LEG_R) || w.lost(Part.LEG_L)) return 0.12f;   // dragging itself along
        float worst = Math.max(w.hurt[Part.LEG_R.ordinal()], w.hurt[Part.LEG_L.ordinal()]);
        return worst > .12f ? Math.max(.5f, .92f - (worst - .12f)) : 1;   // Chris: one bad leg and you're slow, not just at death's door
    }

    // ------------------------------------------------------------------ slick blood
    /** How long spilled blood stays slick (seconds). */
    public static final double WET = 150;
    private double nextSlipCheck;
    private final Map<Long, Double> slippedAt = new HashMap<>();
    public int slips, trips;
    /** He's running TO this one, or it's his job to watch where he puts his feet. */
    private boolean minding(Npc n, Actor o) {
        return n.duty != null || n.watch() || n.soldier || n.role == Npc.Role.MEDIC || n.goal == rpg.ai.Brain.Goal.AID || n.aidTarget == o.id || n.fightTarget == o.id || n.hasGoalPos && Math.hypot(n.gx - o.x, n.gz - o.z) < 2;
    }

    /**
     * Blood on the ground is a thing in the world (gamefixes): while it is wet, anyone running through a pool of it may
     * lose their footing - the faster and the bigger the pool, the likelier, the more agile the less. An NPC goes down
     * for real: their body is handed to Sydney with their feet swept out along their run, they fall, and get up again
     * (or not, if hurt enough). The player stumbles (slowed, the camera jolted) rather than falling.
     */
    private void slipCheck() {
        if (g.time < nextSlipCheck) return;
        nextSlipCheck = g.time + 0.1;
        for (Actor a : g.actors()) {
            if (!a.alive || a.dummy || a instanceof rpg.animal.Animal || !a.grounded) continue;
            float speed = (float) Math.hypot(a.vx, a.vz);
            if (speed < 2.6f) continue;
            if (a instanceof Npc n && (n.reacting || !n.loaded)) continue;
            Double last = slippedAt.get(a.id);
            if (last != null && g.time - last < 8) continue;
            // Chris: legging it through a scene with somebody lying across it. not everyone looks down
            if (a instanceof Npc n && speed > 3.2f && g.reactions != null && rnd.nextFloat() < .25f * (1 - a.agility() / 140f)) for (Actor o : g.actors())
                if (o != a && !(o instanceof rpg.animal.Animal) && !minding(n, o) && o.ragdoll != 0 && (!o.alive || o.wentDown) && Math.abs(o.y - a.y) < .6f && Math.hypot(o.x - a.x - a.vx / speed * .3f, o.z - a.z - a.vz / speed * .3f) < .45f) {
                    slippedAt.put(a.id, g.time); trips++; g.state.commit("Tripped", a.id, o.id, Places.jurisdiction(a.x, a.z), 0, "over " + o.name); g.ai.say(n, "Whoa-!"); g.reactions.tripped(a); break;
                }
            if (a instanceof Npc n && n.reacting) continue;
            for (Evidence e : evidence) {
                if (e.kind != Kind.BLOOD || g.time - e.wetAt > WET || e.size < 0.35f) continue;
                if (Math.hypot(e.x - a.x, e.z - a.z) > e.size * 0.55f + 0.15f || Math.abs(e.y - a.y) > 0.6f) continue;
                float agility = a.agility();
                float chance = 0.05f * (speed / 4f) * Math.min(2, e.size) * (1 - agility / 140f) * (a.sneaking ? 0.3f : 1);
                if (rnd.nextFloat() >= chance) continue;
                slippedAt.put(a.id, g.time);
                slip(a, e);
                break;
            }
        }
    }


    private void slip(Actor a, Evidence e) {
        slips++;
        float speed = Math.max(0.1f, (float) Math.hypot(a.vx, a.vz)), dx = a.vx / speed, dz = a.vz / speed;
        g.state.commit("Slipped", a.id, 0, Places.jurisdiction(a.x, a.z), 0, String.format("in blood at (%.1f, %.1f), %.1f m/s", e.x, e.z, speed));
        // the pool smears where the feet went
        stain(a.x + dx * 0.5f, e.y, a.z + dz * 0.5f, 0, 1, 0, e.size * 0.7f);
        if (g.sfx != null) g.sfx.play("soft.heavy", a.x, a.y + 0.3f, a.z, 0.55f);
        if (a instanceof Npc n && g.reactions != null) {
            // the feet go forward along the run, the body backward: Sydney takes it from there
            g.ai.say(n, "Whoa-!");
            float[] feet = {a.x, a.y + 0.08f, a.z};
            g.reactions.struck(n, dx, 0.15f, dz, 70 + speed * 10, 40, feet[0], feet[1], feet[2]);
            if (n.ragdoll != 0) g.game.commands().ragdollControl(n.ragdoll, AstrattoNative.CONTROL_COLLAPSE, 1);
        } else if (a == g.player) {
            a.cs.staggered = Math.max(a.cs.staggered, 0.6f);
            a.vx *= 0.3f; a.vz *= 0.3f;
            if (g.fx != null) g.fx.shake = Math.min(1, g.fx.shake + 0.35f);
            g.chat.say("You slip in the blood!");
        }
    }

    // ------------------------------------------------------------------ each tick
    public void update(float dt) {
        for(int i=falling.size()-1;i>=0;i--) {
            Fall drop=falling.get(i);
            if(g.time<drop.due) continue;
            falling.remove(i);
            deposit(drop.x,drop.y,drop.z,drop.volume,drop.source,drop.culprit);
        }
        flow.update(dt);
        water.advance(dt,g.fluids == null ? null : g.fluids.field);
        slipCheck();
        // fresh blood on bodies runs down them for a few seconds before it dries
        for (Actor a : g.actors()) if (a.blood.any()) a.blood.trickle(g.time, a.ragdoll == 0 && a.alive);
        // bleeding: life runs out of a body that bleeds; it drips as it goes, and clots in time unless a part is gone
        for (Iterator<Map.Entry<Long, Wounds>> it = wounds.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Actor a = g.actor(e.getKey());
            Wounds w = e.getValue();
            if (a == null) { it.remove(); continue; }
            // a wound's hold on the body heals with the
            // body: no part stays more hurt than the health still missing allows, and whole again (to the last half
            // point) it is gone - the hunch, the hanging arm and the limp ease off as health comes back
            if (a.alive && !w.any()) {
                float missing = 1 - a.hp / Math.max(1, a.maxHp());
                if (a.hp >= a.maxHp() - 0.5f) { java.util.Arrays.fill(w.hurt, 0); w.stop(); w.remaining = 1; a.injuries.clear(); }
                else for (int i = 0; i < w.hurt.length; i++) w.hurt[i] = Math.min(w.hurt[i], missing * 1.6f);
            }
            if (w.bleed <= .005f || w.remaining <= 0 || a.alive && g.law != null && g.law.inCustody(a)) {
                w.stop(); continue;
            }
            if (a.alive && !a.dummy) {
                // the player bleeds to a lesser degree, and a wound alone never finishes them (a blow does)
                boolean player = a == g.player;
                a.hp -= w.bleed * a.maxHp() * (player ? 0.006f : 0.018f) * dt;
                if (player) a.hp = Math.max(1, a.hp);
                else if (a.hp <= 0) { a.hp = 0; bledOut++; g.combat.bleedOut(a, w.by); }
            }
            // Drain once per body, independent of pellet count and render rate.
            w.remaining = Math.max(0, w.remaining - dt*w.bleed*.018f);
            w.bleed *= (float) Math.exp(-dt / (!a.alive ? 9f : w.any() ? 140f : 28f));
            if (!a.alive) w.spurtUntil = 0;
            // hard at the start of the beat, dribbling by the end of it
            if (a.alive && w.jetUntil > g.time && g.fx != null) {
                float[] at = outlet(a, w.openings.isEmpty() ? null : w.openings.getLast());
                float now = beat(1 - (float) ((w.jetUntil - g.time) / JET)), was = beat(1 - (float) ((w.jetUntil - g.time + dt) / JET));
                g.fx.jet(at[0], at[1], at[2], w.jetX, w.jetZ, w.jet * was, w.jet * now, dt);
            }
            if (a.alive && w.spurtUntil > g.time && g.time >= w.nextSpurt) { w.nextSpurt = g.time + .58 + rnd.nextFloat() * .12;   // his heart's going like mad
                spurt(a, w); }
            // Divide the clotted supply among openings. A graze must never delay a deeper wound.
            float total = 0;
            for (Opening hole : w.openings) total += hole.strength;
            for (int i = 0; i < Math.max(1,w.openings.size()); i++) {
                Opening hole = w.openings.isEmpty() ? null : w.openings.get(i);
                if (g.time < (hole == null ? w.nextDrip : hole.due)) continue;
                float rate = w.remaining * (hole == null ? w.bleed :
                        hole.strength * Math.min(1, w.bleed / Math.max(.001f,total)));
                double delay = interval(a.alive, rate);
                if (hole == null) w.nextDrip = g.time + delay;
                else hole.due = g.time + delay;
                if (rate < .005f) continue;
                float[] at = outlet(a,hole);
                if (g.fx != null && !g.fluids.in(at[0],at[1],at[2]))
                    g.fx.drip(at[0],at[1],at[2]);
                // Integrate the flow over the drop interval, not a fixed amount per particle.
                float amount=dropVolume(rate,delay);
                deposit(at[0],at[1],at[2],amount,a.id,w.by,true);
                if (!(a instanceof rpg.animal.Animal) && rate > .08f)
                    { Part from = hole == null ? w.last : hole.part; a.blood.run(from != null && w.lost(from) ? rpg.actor.Blood.TORSO : bloodPart(from), g.time); }
            }
        }
        // blood on hands and blades: washed off in water, otherwise it fades slowly
        boolean ageing = g.time >= nextAge;
        if (ageing) nextAge = g.time + 2;
        // out under the sky in the rain it is rinsed off
        // the body and the blade a little at a time, and runs out of the open ground's pools; a roof keeps both
        float rain = g.timeSystem == null || g.timeSystem.weather == null ? 0 : g.timeSystem.weather.rain;
        for (Actor a : g.actors()) {
            clutch(a, dt);
            var held = a.eq == null ? null : a.eq.get(rpg.item.ItemDef.Slot.MAIN);
            if (a.bloodied <= 0 && !a.blood.any() && (held == null || held.red <= 0)) continue;
            boolean water = g.fluids.in(a.x,a.y+.3f,a.z);
            boolean rained = rain > 0.15f && !water && g.vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.eyeY()), (int) Math.floor(a.z)) > 0.7f;
            a.bloodied = water ? 0 : Math.max(0, a.bloodied - dt / 400f - (rained ? dt * rain / RINSE_BLADE : 0));
            // the blade: the rain has it off, a river has it off, and half a minute put away in its sheath wipes it
            if (held != null && held.red > 0) held.red = water ? 0 : Math.max(0, held.red - (rained ? dt * rain / RINSE_BLADE : 0) - (a.sheathed ? dt / 30 : 0));
            // blood on the body: water washes it all off; otherwise it dries, darker, and in time flakes away
            if (water) a.blood.wash();
            else if (ageing) { a.blood.age(g.time); if (rained && rnd.nextFloat() < rain * RINSE_CHANCE) a.blood.rinse(); }
        }
        // (only what the rain has worn down goes: a drop that was small to begin with is still a drop)
        if (ageing && rain > 0.15f) for (var it = evidence.iterator(); it.hasNext(); ) {
            Evidence e = it.next();
            if (e.kind != Kind.BLOOD || g.vox.skyLight((int) Math.floor(e.x), (int) Math.floor(e.y + 0.5f), (int) Math.floor(e.z)) <= 0.7f) continue;
            float was = e.size;
            e.size -= 2 * rain * POOL_WASH;
            flow.thin(e.x, e.y, e.z, e.radius(g.time), Math.max(0, e.size / was));
            if (e.size < WASHED_OUT && was >= WASHED_OUT || e.size <= 0.01f) it.remove();
        }
        // bodies are evidence while they lie there; evidence goes when what it was is gone (a day for blood)
        for (Npc n : g.npcs) if (!n.alive && n.ragdoll != 0 && !bodyKnown(n.id)) evidence(Kind.BODY, n.x, rpg.world.Ground.at(n.x, n.z), n.z, 1, n.id, n.cs.lastAttacker);
        // a body is found where it lies now, not where it fell (it may have been carried off, thrown, dragged)
        for (Evidence e : evidence) if (e.kind == Kind.BODY && g.actor(e.source) instanceof Npc n && n.ragdoll != 0) {
            var pose = g.lastBodies.ragdoll(n.ragdoll);
            if (pose != null) { e.x = pose.comX; e.z = pose.comZ; }
        }
        evidence.removeIf(e -> e.kind == Kind.BLOOD && g.time - e.at > 1440 / Math.max(0.01, 1000 / astratto.time.Calendar.BASE_MS_PER_MINUTE * g.cfg.minutesPerSecond)
                || e.kind == Kind.BODY && !(g.actor(e.source) instanceof Npc n && !n.alive && n.ragdoll != 0)
                || e.kind == Kind.LIMB && g.time - e.at > 1800);
        // limbs that have settled far away or too long: let go (they stay drawn until then)
        chunkTick();
        while (limbs.size() > 24) { g.game.commands().release(limbs.get(0).body); limbs.remove(0); }
        keepClear();
    }

    /** How wide a berth the living give a body (m beyond its middle), how often the places are renewed (s). */
    public static final float BERTH_PERSON = 1.0f, BERTH_LIMB = 0.45f;
    private static final double BERTH_EVERY = 0.5;
    private double berthAt;
    /**
     * every body lying in the open - a person's, an animal's, a
     * severed limb - is a place the living walk round (the engine steers them; one who has come for the body itself, the
     * police or the paramedics, still goes to it). Renewed as long as it lies there.
     */
    private void keepClear() {
        if (g.time < berthAt) return;
        berthAt = g.time + BERTH_EVERY;
        float life = (float) BERTH_EVERY * 2.5f, px = g.player.x, pz = g.player.z;
        var cmd = g.game.commands();
        for (Npc n : g.npcs) {
            if (n.alive || n.ragdoll == 0 || n.carriedBy != 0) continue;
            var pose = g.lastBodies.ragdoll(n.ragdoll);
            float x = pose != null ? pose.comX : n.x, y = pose != null ? pose.comY - 0.3f : n.y, z = pose != null ? pose.comZ : n.z;
            if (Math.abs(x - px) < 96 && Math.abs(z - pz) < 96) cmd.avoid(x, y, z, BERTH_PERSON, life);
        }
        if (g.animals != null) for (rpg.animal.Animal a : g.animals.all())
            if (a.loaded && a.carcass() && !a.butchered && a.carriedBy == 0 && Math.abs(a.x - px) < 96 && Math.abs(a.z - pz) < 96)
                cmd.avoid(a.x, a.y, a.z, Math.max(0.5f, a.species.h * 0.55f * a.scale()), life);
        for (Evidence e : evidence) if (e.kind == Kind.LIMB && Math.abs(e.x - px) < 96 && Math.abs(e.z - pz) < 96) cmd.avoid(e.x, e.y, e.z, BERTH_LIMB, life);
    }

    /** When each person last reacted to passing a body (once a while, not at every step). */
    private final Map<Long, Double> uneasyAt = new HashMap<>();
    /** How near a body brings a reaction when walking by it (m), and how long before the same person reacts again (s). */
    public static final float UNEASY_NEAR = 5.5f;
    public static final double UNEASY_AGAIN = 50;

    /**
     * a body already known still troubles those who pass it:
     * they look at it, their face shows it (fear for a fresh murder, disgust at an old body or a beast's carcass) and
     * they say so - and they hurry past, rather than strolling on as if it were not there. The police and the paramedics
     * have their own business with it; fighters and outlaws care less.
     */
    private void passing(Npc n) {
        if (n.watch() || n.role == Npc.Role.MEDIC || n.hostileToPlayer || n.goal == rpg.ai.Brain.Goal.FIGHT || n.goal == rpg.ai.Brain.Goal.FLEE) return;
        if (g.time < uneasyAt.getOrDefault(n.id, -99.0)) return;
        long who = 0; float bestD = UNEASY_NEAR; float bx = 0, bz = 0; boolean person = false, fresh = false, found = false;
        for (Npc d : g.npcs) {
            if (d.alive || d.ragdoll == 0 || d.carriedBy != 0) continue;
            float dist = (float) Math.hypot(d.x - n.x, d.z - n.z);
            if (dist >= bestD) continue;
            bestD = dist; bx = d.x; bz = d.z; person = true; fresh = g.time - d.cs.lastHurt < 600; found = true; who = d.id;
        }
        if (g.animals != null) for (rpg.animal.Animal a : g.animals.all()) {
            if (!a.loaded || !a.carcass() || a.butchered || a.carriedBy != 0) continue;
            float dist = (float) Math.hypot(a.x - n.x, a.z - n.z);
            if (dist >= bestD) continue;
            bestD = dist; bx = a.x; bz = a.z; person = false; fresh = false; found = true; who = 0;
        }
        if (!found || rpg.ai.Squads.busy(g, n) || !g.vox.sight(n.x, n.eyeY(), n.z, bx, rpg.world.Ground.at(bx, bz) + 0.3f, bz)) return;
        // it has to have sunk in before there's anything to remark on (dark.ai.Shock)
        if (person && g.city != null && g.city.roles.crew(n.id) == null && (g.city.alarm.shock.busy(n) || !g.city.alarm.shock.been(n, who))) return;
        uneasyAt.put(n.id, g.time + UNEASY_AGAIN);
        if (uneasyAt.size() > 400) uneasyAt.entrySet().removeIf(en -> g.time > en.getValue());
        n.wantYaw = (float) Math.atan2(-(bx - n.x), -(bz - n.z));
        rpg.render.Faces.react(g, n, person && fresh ? rpg.render.Faces.Mood.AFRAID : rpg.render.Faces.Mood.DISGUSTED, 4);
        if (n.speech == null) g.ai.say(n, person
                ? fresh ? pick(n, "Jesus... somebody call the coroner.", "Don't look at it. Just keep walking.", "That poor soul. Who could do such a thing?", "I can't bear to look.")
                        : pick(n, "Is nobody going to take that body away?", "The smell... it's been lying there for hours.", "Somebody should call this in.", "God, it's still there.")
                : pick(n, "Ugh, the flies on that carcass.", "Somebody ought to drag that off the road.", "Poor beast. What got to it?"));
        g.state.commit("BodyPassed", n.id, 0, Places.jurisdiction(bx, bz), 0, String.format("%s %.1f m off", person ? fresh ? "a fresh body" : "a body" : "a carcass", bestD));
        // a fresh killing nearby, out in the open: the timid make themselves scarce
        if (person && fresh && !n.combatant()) n.cs.lastHurt = Math.max(n.cs.lastHurt, g.time - 20);
    }

    private double nextAge;

    /** The figure part a wound's blood runs on. */
    private static int bloodPart(Part p) {
        return switch (p) {
            case HEAD -> rpg.actor.Blood.HEAD; case ARM_R -> rpg.actor.Blood.R_ARM; case ARM_L -> rpg.actor.Blood.L_ARM;
            case LEG_R -> rpg.actor.Blood.R_LEG; case LEG_L -> rpg.actor.Blood.L_LEG; default -> rpg.actor.Blood.TORSO;
        };
    }

    private boolean bodyKnown(long id) { for (Evidence e : evidence) if (e.kind == Kind.BODY && e.source == id) return true; return false; }

    /** The bleeding is stopped (a prisoner's wounds dressed): the marks stay, nothing more runs from them. */
    public void staunch(Actor a) {
        Wounds w = wounds.get(a.id);
        if (w != null) w.stop();
    }

    /** A body taken away for good (collected and cremated, or decomposed): it is no longer something anyone can find. */
    public void bodyGone(Actor a) {
        wounds.remove(a.id);
        evidence.removeIf(e -> e.source == a.id && e.kind == Kind.BODY);
    }

    /** A body is revived (a bandit back at camp): its wounds and lost parts heal. */
    public void healed(Actor a) {
        wounds.remove(a.id); a.injury = null; a.injuries.clear(); a.blood.clear(); a.bloodied = 0; a.clutch = 0; a.stabbedAt = a.foldAt = a.kneesUntil = a.armHitAt = -99;
        limbs.removeIf(limb -> { if (limb.owner != a.id) return false; g.game.commands().release(limb.body); return true; });
        evidence.removeIf(e -> e.source == a.id && e.kind == Kind.LIMB);
    }

    // ------------------------------------------------------------------ finding it
    /**
     * What an NPC sees of the evidence around it, and what it does about it (called as it thinks). In its eyes' cone, a
     * clear line to it, and light enough to make it out (a body is easier to see than a stain); each thing once.
     */
    public void perceive(Npc n) {
        if (!n.alive || !n.loaded) return;
        Set<Long> seen = noticed.computeIfAbsent(n.id, k -> new HashSet<>());
        float fx = (float) -Math.sin(n.yaw), fz = (float) -Math.cos(n.yaw);
        Evidence best = null;
        for (Evidence e : evidence) {
            if (seen.contains(e.id) || e.source == n.id) continue;
            // a body the law has taken up,
            // and every stain it leaves, is the law's business already - set down or carried
            if (inLawfulCare(e)) continue;
            float dx = e.x - n.x, dz = e.z - n.z, d = (float) Math.hypot(dx, dz);
            float reach = e.kind == Kind.BODY ? 18 : e.kind == Kind.LIMB ? 12 : 6 + e.size * 6;
            if (d > reach) continue;
            if (d > 1.5f && (fx * dx + fz * dz) / d < 0.15f) continue;
            float lit = g.ai.stealth.light(e.x, e.y + 0.2f, e.z);
            if (lit * (e.kind == Kind.BLOOD ? e.size * 2 : 1.5f) < 0.18f) continue;
            if (!g.vox.sight(n.x, n.eyeY(), n.z, e.x, e.y + 0.25f, e.z)) continue;
            seen.add(e.id);
            if (best == null || e.kind.ordinal() > best.kind.ordinal()) best = e;
        }
        if (best == null) { if (!carrion(n, seen)) passing(n); return; }
        found++;
        // its own work: the one who struck the blow does not discover it - it stands by why it did it,
        // or it is sorry. Blood it saw spilled (a beast mauling someone before its eyes) is no mystery to look into.
        if (best.culprit == n.id) { ownWork(n, best); return; }
        if (best.kind == Kind.BLOOD && g.actor(best.source) instanceof Actor hurt && g.ai.bloodExplained(n, hurt)) return;
        if (g.carrying.busy(n)) return;
        if (rpg.ai.Squads.busy(g, n)) { seen.remove(best.id); return; }   // it'll still be there when the shooting stops
        if (n.hunt != null && (n.hunt.source == best.source || n.hunt.target != 0)) return;
        react(n, best);
    }

    static final float CARRION_SEE = rpg.Tuning.f("gore.carrionSee", 80f);
    /**
     * A body lying out of sight draws the crows and
     * the vultures, and they give it away: someone who sees them wheeling over a spot, or dropping down to it, out past
     * where they could see the body itself, looks - the police go over to see what it is (and find it, as any body is
     * found, when they get there), anyone else remarks on it, and once. True if they saw the birds.
     */
    private boolean carrion(Npc n, Set<Long> seen) {
        if (g.animals == null || n.hunt != null || n.goal == rpg.ai.Brain.Goal.FIGHT || n.goal == rpg.ai.Brain.Goal.FLEE || n.asleep()) return false;
        if (rpg.ai.Stealth.daylight(g.state.hourOfDay()) < 0.3f) return false;
        for (Evidence e : evidence) {
            if (e.kind != Kind.BODY || seen.contains(-e.id) || seen.contains(e.id) || e.source == n.id || inLawfulCare(e)) continue;
            float d = (float) Math.hypot(e.x - n.x, e.z - n.z);
            if (d < 12 || d > CARRION_SEE) continue;
            var bird = g.animals.carrionOver(e.x, e.z, 16);
            if (bird == null) continue;
            if (!g.vox.sight(n.x, n.eyeY(), n.z, bird.x, bird.y + 0.3f, bird.z)) continue;
            seen.add(-e.id);
            boolean vulture = bird.species == rpg.animal.Species.VULTURE, law = n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER;
            n.wantYaw = (float) Math.atan2(-(bird.x - n.x), -(bird.z - n.z));
            g.state.commit("CarrionSeen", n.id, e.source, Places.jurisdiction(e.x, e.z), 0, String.format("%s over (%.1f, %.1f)", vulture ? "vultures" : "crows", e.x, e.z));
            if (law && !lawful(e)) {
                Hunt h = new Hunt(0, vulture ? "vultures circling over something" : "crows gathering over something", e.x, e.z, g.time, 60);
                n.hunt = h; n.nextThink = 0;
                g.ai.say(n, vulture ? "Vultures, over there. Something's dead. I'll go and see." : "What are the crows after over there? I'll have a look.");
            } else g.ai.say(n, vulture ? "Vultures circling... something's dead out there." : "The crows are at something over there.");
            return true;
        }
        return false;
    }

    /** Who struck the blow behind a person's blood or body (the player's minimap marks only searches over its own deeds). */
    public long culpritOf(long victim) {
        if (victim == 0) return 0;
        for (Evidence e : evidence) if (e.source == victim && e.culprit != 0) return e.culprit;
        return 0;
    }

    /**
     * An NPC comes upon its own work: a body or blood it spilled itself. Whoever it had a reason for - one who struck it
     * first, an outlaw, a known criminal, someone wanted, or the one it was set on fighting - it stands by ("had it
     * coming"); anyone else it is shaken by, and it does not linger (no cry of murder, no search for a culprit).
     */
    private void ownWork(Npc n, Evidence e) {
        if (e.kind == Kind.BLOOD) return;
        Actor v = g.actor(e.source);
        // a name only if they'd actually have it; a stranger's body is "they"
        String known = v == null || g.city == null ? null : g.city.knownName(n, v.id);
        String Name = known == null ? "They" : known, them = known == null ? "them" : known;
        boolean struck = v != null && n.cs.lastAttacker == v.id;
        boolean outlaw = v instanceof Npc o && (o.role == Npc.Role.MUGGER || o.role == Npc.Role.THUG || o.role == Npc.Role.THIEF || o.hostileToPlayer);
        boolean criminal = v != null && (n.crimeKnown(v.id) != null || g.law.bounty(v.id, n.homeJurisdiction) > 0);
        boolean foe = v != null && n.fightTarget == v.id;
        boolean law = n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER;
        String line;
        boolean firefight = v != null && g.time - n.gunShotAt < 30 && (g.city.policeArms.firedRecently(v) || v instanceof Npc cop && cop.watch());
        if (firefight) line = law || n.soldier ? pick(n, "Suspect down!", "He's down! Check the others!".replace("He's", known == null ? "That one's" : known.split(" ")[0] + "'s"))
                : g.city.roles.crew(n.id) != null ? pick(n, "Should've stayed out of it.", "Leave 'em. Keep moving.") : pick(n, "They were shooting at me...", "It was them or me.");
        else if (struck) line = pick(n, Name + " came at me first. I did what I had to.", "They swung first. Nobody can say otherwise.");
        else if (criminal) line = law ? pick(n, "Suspect down. " + Name + " made their choice.", known == null ? "Wanted, and now it's over." : known + " was wanted. It's over.") : pick(n, Name + " had it coming, after what they did.", "I'm not losing sleep over " + them + ".");
        else if (outlaw) line = pick(n, "One less mugger on the street.", "That's what you get for robbing people.");
        else if (foe) line = pick(n, Name + " wouldn't back down. It didn't have to end like this.", "I'd do it again. I think.");
        else line = pick(n, "Oh God... what have I done?", known == null ? "I didn't mean to - no..." : "I didn't mean - " + known + "... no.", "Oh no. Oh no, no, no.");
        if (!firefight || law || !rpg.ai.Squads.busy(g, n)) g.ai.say(n, line);   // later. there's more of them
        n.lastOutcome = firefight || struck || criminal || outlaw || foe ? "stood over " + them + ", justified" : "shaken over " + them + ", guilty";
        g.state.commit("OwnWork", n.id, e.source, Places.jurisdiction(e.x, e.z), 0, n.lastOutcome);
    }

    private static String pick(Npc n, String... lines) { return lines[(int) Math.floorMod(n.id * 31 + (long) (n.conversations), lines.length)]; }

    /**
     * A body already in the law's hands is no new scene: one the police or a paramedic is carrying, or one already taken
     * into care (gamefixes: guards took up the bodies they had just delivered as fresh murders).
     */
    private boolean inLawfulCare(Evidence e) {
        if (!(g.actor(e.source) instanceof Npc dead)) return false;
        if (!dead.alive && g.objects.get(dead.corpse) instanceof rpg.objects.Corpse body && body.inCare) return true;
        if (g.actor(dead.carriedBy) instanceof Npc carrier && (carrier.role == Npc.Role.GUARD || carrier.role == Npc.Role.OFFICER || carrier.role == Npc.Role.MEDIC)) return true;
        return false;
    }

    /**
     * Whether the blood or body is no crime to look into: an outlaw's (a mugger, a thug), an animal's, the player's own
     * (who comes back from the dead), or the law's own blood from a fight the law was in (it knows its own fights; a dead
     * guard is still a murder).
     */
    private boolean lawful(Evidence e) {
        Actor v = g.actor(e.source);
        boolean lawHurt = v instanceof Npc o && o.alive && (o.role == Npc.Role.GUARD || o.role == Npc.Role.OFFICER) && e.kind == Kind.BLOOD;
        return lawHurt || v == g.player || v instanceof rpg.animal.Animal || v instanceof Npc o && o.hostileToPlayer && (o.role == Npc.Role.MUGGER || o.role == Npc.Role.THUG);
    }

    /** When each officer last took up the search of each victim's scene (officer id * 31 + victim id). */
    private final java.util.Map<Long, Double> scenesSearched = new java.util.HashMap<>();
    /** How long a scene once searched is left to the case before the same officer searches it again (s). */
    private static final double SCENE_SEARCHED = 600;
    /** Where each officer has already searched, and where every unit's already been called to. */
    private record Comb(long who, float x, float z, double at) {}
    private final java.util.ArrayDeque<Comb> combs = new java.util.ArrayDeque<>(), massCalls = new java.util.ArrayDeque<>();
    private static final float SAME_SCENE = 25;
    private static final String[] ANOTHER = {"Another one over here.", "This one's gone too.", "Christ. How many is that?", "Got another. Mark it.", "One more here. Leave them where they are.", "Same here. Nothing we can do for this one."};
    private boolean combed(Npc n, Evidence e) {
        for (Comb c : combs) if (c.who == n.id && c.at <= g.time && g.time - c.at < SCENE_SEARCHED && c.at >= e.at - 20 && Math.hypot(c.x - e.x, c.z - e.z) < SAME_SCENE) return true;
        return false;
    }
    /** Every unit only needs calling to a place once. */
    private boolean massCalled(Evidence e) {
        massCalls.removeIf(c -> c.at > g.time || g.time - c.at > 180);
        for (Comb c : massCalls) if (Math.hypot(c.x - e.x, c.z - e.z) < SAME_SCENE) return true;
        massCalls.addLast(new Comb(0, e.x, e.z, g.time));
        return false;
    }

    /** Follow only a fresh visible stain belonging to the searched body/person; provenance never identifies its attacker. */
    public void followTrail(Npc n) {
        Hunt hunt=n.hunt;if(hunt==null)return;
        long source=hunt.target!=0?hunt.target:hunt.source;if(source==0)return;
        Evidence clue=null;
        for(Evidence stain:evidence)if(stain.kind==Kind.BLOOD && stain.source==source && stain.id>hunt.lastTrail && g.time-stain.at<20
                && Math.hypot(stain.x-n.x,stain.z-n.z)<8 && g.vox.sight(n.x,n.eyeY(),n.z,stain.x,stain.y+0.1f,stain.z)
                && (clue==null || stain.id>clue.id))clue=stain;
        if(clue!=null) { hunt.lastTrail=clue.id;hunt.clue(clue.x,clue.z,0,0,g.time);n.lastOutcome="following a visible blood trail"; }
    }

    /**
     * How grave a scene is, where a piece of evidence lies (gamefixes: reactions scaled by severity): the bodies round it
     * (and how fresh), parts torn off, how much blood, shots fired there lately, and a body left to rot. 0 a little blood
     * .. 1 something ordinary people will not stand near.
     */
    /** Distinct bodies within 15 m of a find. */
    int bodiesNear(Evidence at) {
        java.util.Set<Long> who = new java.util.HashSet<>();
        for (Evidence e : evidence) if (e.kind == Kind.BODY && Math.hypot(e.x - at.x, e.z - at.z) <= 15) who.add(e.source);
        return who.size();
    }
    public float severity(Evidence at) {
        int bodies = 0, fresh = 0, parts = 0, stainsNear = 0;
        for (Evidence e : evidence) {
            if (Math.hypot(e.x - at.x, e.z - at.z) > 15) continue;
            switch (e.kind) {
                case BODY -> { bodies++; if (g.time - e.at < 300) fresh++; }
                case LIMB -> parts++;
                case BLOOD -> stainsNear++;
            }
        }
        int shots = g.city.firearms.shotsNear(at.x, at.z, 30, 90);
        int rot = 0;
        if (g.actor(at.source) instanceof Npc dead) rot = Math.max(0, g.city.remains.stage(dead));
        float s = 0.1f + Math.min(0.3f, stainsNear * 0.03f) + Math.min(0.45f, bodies * 0.25f) + fresh * 0.1f + Math.min(0.3f, parts * 0.15f) + Math.min(0.3f, shots * 0.05f) + rot * 0.08f;
        return Math.min(1, s);
    }

    private void react(Npc n, Evidence e) {
        String jur = Places.jurisdiction(e.x, e.z);
        for(var memory:n.memories) if(memory.kind.equals("BEAST_ATTACK") && memory.victim==e.source) {
            g.ai.say(n,"An animal did this. Keep away from its trail.");
            if(n.combatant() && n.hunt==null) { n.hunt=new Hunt(memory.subject,"witnessed a beast attack",e.x,e.z,g.time,40);n.nextThink=0; }
            return;
        }
        if(n.role==Npc.Role.MUGGER || n.role==Npc.Role.THUG) {
            if(g.actor(e.source) instanceof Npc victim && victim.team==n.team && n.hunt==null) {
                n.hunt=new Hunt(0,"found a fallen ally",e.x,e.z,g.time,40);n.hunt.source=e.source;n.nextThink=0;g.ai.say(n,"Someone got one of ours. Spread out.");
            }
            return;
        }
        String what = e.kind == Kind.BODY ? "a body" : e.kind == Kind.LIMB ? "a severed limb" : "blood";
        g.state.commit("EvidenceFound", n.id, e.source, jur, 0, what + String.format(" at (%.1f, %.1f)", e.x, e.z));
        // an outlaw's end is remarked on, not investigated
        if (lawful(e)) {
            if (e.kind != Kind.BLOOD) {
                boolean beast = g.actor(e.source) instanceof rpg.animal.Animal;
                g.ai.say(n, beast ? (n.combatant() ? "One less of those things." : "Ugh - what is that? Is it dead?") : n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER ? "One less gangbanger on the street." : "Is that one of those thugs?");
            }
            return;
        }
        boolean law = n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER;
        if (law) {
            // the law goes to look, and searches for whoever did it
            // more of one incident - another stain, a
            // part, the body itself - only freshens the search already under way, and a scene already searched is not
            // searched again for a while: the officer goes back to work
            if (g.city != null && g.city.raids.ours(e.source)) return;   // that's one of their own, not "one on the floor"
            if (n.hunt != null && n.hunt.target == 0 && n.hunt.source == e.source) { n.hunt.clue(e.x, e.z, 0, 0, Math.max(n.hunt.clueAt, e.at)); return; }
            Double searched = scenesSearched.get(n.id * 31 + e.source);
            if (searched != null && g.time - searched < SCENE_SEARCHED) return;
            // ten bodies in one street are one scene. this officer's already turned it over: note the body, don't start again
            if (e.kind != Kind.LIMB && combed(n, e)) {
                scenesSearched.put(n.id * 31 + e.source, g.time);
                if (raiding(n)) { if (e.kind == Kind.BODY) g.ai.say(n, onRaid(n, e)); }
                else if (e.kind == Kind.BODY) g.ai.say(n, ANOTHER[(int) Math.floorMod(n.id * 7 + e.source, (long) ANOTHER.length)]);
                return;
            }
            if (n.hunt == null || n.hunt.target == 0) {
                scenesSearched.put(n.id * 31 + e.source, g.time);
                combs.addLast(new Comb(n.id, e.x, e.z, g.time));
                while (combs.size() > 200) combs.pollFirst();
                Hunt h = new Hunt(0, "found " + what, e.x, e.z, g.time, e.kind == Kind.BLOOD ? 35 : 60);
                h.source = e.source;
                h.clueAt = g.time - (e.kind == Kind.BLOOD ? Math.min(20, g.time - e.at) : 0);
                n.hunt = h;
                n.nextThink = 0;
            }
            float grave = severity(e);
            // "every unit" means several dead, not one bad scene
            boolean mass = bodiesNear(e) >= dark.life.Ems.MASS, called = mass && massCalled(e);
            if (!raiding(n) || e.kind == Kind.BODY || g.city.raids.once(e.kind.name())) g.ai.say(n, raiding(n) ? onRaid(n, e) : called ? ANOTHER[(int) Math.floorMod(n.id * 7 + e.source, (long) ANOTHER.length)] : mass ? "Multiple casualties! I need every unit here, now!" : e.kind == Kind.BODY ? "Someone's been killed here!" : e.kind == Kind.LIMB ? "Jesus... what happened here?" : "Blood. Fresh.");
            g.state.commit("SceneSeverity", n.id, e.source, jur, 0, String.format("%.2f", grave));
            // a body brings the rest of the force; a grave scene brings it from further off
            float call = called ? 0 : mass ? 90 : grave >= 0.45f ? 60 : 40;
            if (e.kind != Kind.BLOOD || grave >= 0.5f) for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && (o.role == Npc.Role.GUARD || mass && o.role == Npc.Role.OFFICER) && o.hunt == null && o.distTo(n) < call) {
                Hunt j = new Hunt(0, n.name + " found " + what, e.x, e.z, g.time, 60);
                j.joined = true;
                o.hunt = j; o.nextThink = 0;
            }
            return;
        }
        // Medical crews already have a scene controller. A casualty is their destination.
        // Live threats still trigger the staging and self-preservation rules.
        if (g.city != null && g.city.ems.onCrew(n) && n.duty != null
                && (n.duty.kind == rpg.ai.Duty.Kind.TREAT || n.duty.kind == rpg.ai.Duty.Kind.RECOVER_BODY)) return;
        // anyone else: cries out, and goes to tell the law (a report with no culprit sends the guards to search); how they
        // take it follows how grave the scene is - a stain is looked at, a body is reported, a massacre is fled
        // Jim: ordinary people take a moment to believe it (dark.ai.Shock). They were doing it twice, once here and once there
        if (g.city != null && g.city.roles.crew(n.id) == null && n.restraint == 0 && !g.city.ems.onCrew(n) && !g.law.inCustody(n)) return;
        float grave = severity(e);
        if (e.kind == Kind.BLOOD && e.size < 0.35f && grave < 0.4f) { g.ai.say(n, "Is that... blood?"); n.wantYaw = (float) Math.atan2(-(e.x - n.x), -(e.z - n.z)); return; }
        int rot = g.actor(e.source) instanceof Npc dead ? g.city.remains.stage(dead) : -1;
        // one incident, one report: more of the same person's blood (a trail, the pool growing) is not a new crime to run
        // to the law about - only a body found where only blood was known is news
        for (Memory m : n.memories)
            if (m.kind.equals("MURDER") && m.subject == 0 && m.victim == e.source && (e.kind != Kind.BODY || m.detail.endsWith("a body")) && g.state.minutes - m.minutes < 240) return;
        if (g.time - n.gunShotAt < 30 || rpg.ai.Squads.busy(g, n)) return;   // in the middle of a gunfight nobody stops to call in a body
        // in cuffs, or running with a crew: nobody like that shouts for the police, and none of them's making a statement
        if (g.city.ems.onCrew(n) == false && (n.restraint != 0 || g.law.inCustody(n) || g.city.roles.crew(n.id) != null)) {
            boolean cuffed = n.restraint != 0 || g.law.inCustody(n), own = g.actor(e.source) instanceof Npc d && rpg.ai.Squads.crew(n, d);
            String who = g.actor(e.source) instanceof Npc d ? d.name.split(" ")[0] : "";
            if (e.kind == Kind.BODY || e.kind == Kind.LIMB) g.ai.say(n, cuffed ? own ? n.id % 2 == 0 ? "That's " + who + " on the floor!" : "Is " + who + " dead? Somebody tell me!" : "Get me away from that."
                    : own ? n.id % 2 == 0 ? "They got " + who + "!" : who + "'s gone. We can't stay here." : "There's a body here. We were never here.");
            return;
        }
        String cry = g.city.ems.onCrew(n) ? "I've got one down here! Get the kit!" : rot >= 2 ? "Oh God, the smell... there's a body here! Call the police!"
                : bodiesNear(e) >= dark.life.Ems.MASS ? new String[]{"They're all dead! Run! Somebody call the police!", "There's bodies everywhere! Oh God!", "How many... how many is that?", "No. No, no, no. All of them?", "Get away from here! There's dead people all over!", "I can't... there's another one. There's another one!"}[(int) Math.floorMod(n.id * 5 + e.source, 6L)]
                : e.kind == Kind.LIMB ? "Is that an arm?! Somebody call the police!"
                : e.kind == Kind.BODY ? new String[]{"There's a body here! Somebody call the police!", "Oh God, they're dead. They're dead!", "Hey! Hey, somebody! There's a body!", "Don't look. Oh, don't look."}[(int) Math.floorMod(n.id, 4L)]
                : new String[]{"Help! Somebody call the police!", "There's blood everywhere! Somebody help!", "Somebody's hurt! Call someone!"}[(int) Math.floorMod(n.id, 3L)];
        g.ai.say(n, cry);
        n.remember(new Memory("MURDER", 0, e.source, jur, g.state.minutes, Math.min(1, 0.7f + grave * 0.3f), "witnessed", e.id, 0, "found " + what), Npc.MEMORIES);
        n.nextThink = 0;
        n.cs.lastHurt = Math.max(n.cs.lastHurt, g.time - 10);
        g.state.commit("SceneSeverity", n.id, e.source, jur, 0, String.format("%.2f", grave));
        // a grave scene is fled first (the report is made from safety); an ordinary one is reported from where they stand
        if (grave >= 0.6f && n.goal != rpg.ai.Brain.Goal.FIGHT && g.actor(e.source) instanceof Actor scene) { g.ai.scare(n, scene); n.fearX = e.x; n.fearZ = e.z; n.lastOutcome = "fled a grave scene"; }
    }

    private boolean raiding(Npc n) { return g.city != null && g.city.raids.on(n); }
    /** They kicked the door in expecting this. It gets called, not gasped at. */
    private static final String[] RAID_BODY = {"One down in here. Medic when it's clear!", "Leave them. Medics are coming.", "Got one on the floor. Step round.", "Casualty in here! Keep moving.", "One down. Watch the hands."},
            RAID_BLOOD = {"Blood here. Somebody's hit.", "Blood trail. One of them's hurt.", "Somebody's leaking. Watch the corner.", "Wet floor. That's blood, mind your feet."},
            RAID_LIMB = {"That one's past a medic. Keep clearing.", "Christ. Don't look down, keep moving.", "Leave it. Next room."};
    private static String onRaid(Npc n, Evidence e) {
        String[] l = e.kind == Kind.BODY ? RAID_BODY : e.kind == Kind.LIMB ? RAID_LIMB : RAID_BLOOD;
        return l[(int) Math.floorMod(n.id * 7 + e.id, (long) l.length)];
    }

    /**
     * A searcher for an unknown culprit sees someone: blood on them, close to fresh blood or a fresh body - a suspect.
     * Returns true when it accuses them (a witnessed murder memory: the law takes it from there).
     */
    public boolean suspect(Npc n, Actor a) {
        if (a.bloodied < 0.25f) return false;
        // everyone in a raid's got blood on them. nobody stops to ask a mate, or the bloke they came for, whose it is
        if (raiding(n) && a instanceof Npc o && (o.role == Npc.Role.GUARD || o.role == Npc.Role.OFFICER || g.city.raids.on(o) || g.city.raids.now.suspects.contains(o.id))) return false;
        for (Evidence e : evidence) {
            if (e.kind == Kind.BLOOD && e.size < 0.3f) continue;
            if (lawful(e) || e.source == a.id || g.law.settled(a.id, e.at)) continue;   // (nobody is a suspect for their own blood)
            if (g.time - e.at > 90 || Math.hypot(e.x - a.x, e.z - a.z) > 10) continue;
            long victim = e.source;
            // (0.4.9, gamefixes: a guard searching after a body turned on the player for the blood on them - a talk and a
            // kind word later, a fight) blood near a scene makes someone a suspect, not a murderer seen in the act: the
            // officer asks about it and puts it into the case on that killing (if there is one), where it is weighed with
            // the rest; nobody is struck down for it, and no eyewitness account of a murder is made of it
            var murder = g.law.homicide.of(victim);
            if (murder != null && murder.open()) {
                murder.suspects.merge(a.id, rpg.Tuning.f("homicide.bloodiedWeight", 0.3f), Float::sum);
                murder.note(g.nameOf(a.id) + " was seen with blood on them near the scene.");
            }
            g.ai.say(n, a == g.player ? "That's blood on you. Where's it from?" : "You there - is that blood? Whose is it?");
            g.state.commit("SuspectSpotted", n.id, a.id, Places.jurisdiction(a.x, a.z), 0, String.format("bloodied %.2f near %s", a.bloodied, e.kind));
            if (a == g.player) g.chat.crime("bloodied", n.name + " saw blood on you near the scene. It will count against you if a killing here is looked into.");
            return true;
        }
        return false;
    }

    public void clear() {
        water.load(List.of());
        flow.clear();
        for (Limb l : limbs) g.game.commands().release(l.body);
        for (Chunk k : chunks) g.game.commands().release(k.body);
        chunks.clear();
        limbs.clear(); falling.clear(); evidence.clear(); stains.clear(); wounds.clear(); noticed.clear(); scenesSearched.clear(); combs.clear(); massCalls.clear();
    }
}
