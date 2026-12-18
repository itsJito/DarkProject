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
        int cursor;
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
        double nextSpurt;
        public boolean any() { for (boolean b : severed) if (b) return true; return false; }
        public boolean lost(Part p) { return severed[p.ordinal()]; }
        void stop() { bleed = 0; spurtUntil = 0; openings.clear(); }
    }

    public final BloodWater water = new BloodWater();
    public void saveInjuries(Actor a, Map<String,Object> actor) {
        if (a.bloodied>0) actor.put("bloodied",a.bloodied);
        Wounds w = wounds.get(a.id);
        if (w != null) {
            var parts = new ArrayList<Object>();
            for (int i=0;i<w.hurt.length;i++) parts.add(List.of(w.hurt[i],w.severed[i]));
            var holes = new ArrayList<Object>();
            for (Opening o : w.openings) holes.add(List.of(o.part.name(),o.joint,o.side,o.height,o.back,o.strength));
            actor.put("wounds",Map.of("parts",parts,"openings",holes,"last",w.last.name(),"by",w.by,
                    "remaining",w.remaining,"rate",w.bleed,"pulse",Math.max(0,w.spurtUntil-g.time),
                    "drip",Math.max(0,w.nextDrip-g.time),"beat",Math.max(0,w.nextSpurt-g.time)));
        }
        if (a.blood.any()) actor.put("stains",a.blood.marks.stream().map(m -> List.of(m.part(),m.face(),m.u(),m.v(),
                m.radius(),m.wet(),m.seed(),g.time-m.at(),m.scorch())).toList());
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
                w.severed[i++]=(boolean)r.get(1);
            }
            for (Object row : (List<?>)m.get("openings")) {
                List<?> r=(List<?>)row;
                w.openings.add(new Opening(Part.valueOf((String)r.get(0)),((Number)r.get(1)).intValue(),
                        ((Number)r.get(2)).floatValue(),((Number)r.get(3)).floatValue(),
                        ((Number)r.get(4)).floatValue(),((Number)r.get(5)).floatValue()));
            }
        }
        if (actor.get("stains") instanceof List<?> rows) for (Object row : rows) {
            List<?> r=(List<?>)row;
            a.blood.restore(new rpg.actor.Blood.Mark(((Number)r.get(0)).intValue(),((Number)r.get(1)).intValue(),
                    ((Number)r.get(2)).floatValue(),((Number)r.get(3)).floatValue(),((Number)r.get(4)).floatValue(),
                    (boolean)r.get(5),((Number)r.get(6)).intValue(),g.time-((Number)r.get(7)).doubleValue(),(boolean)r.get(8)));
        }
    }
    private record Opening(Part part, int joint, float side, float height, float back, float strength) {}

    private float[] points(Actor a) {
        if (a.ragdoll != 0 && g.lastBodies != null) {
            var body = g.lastBodies.ragdoll(a.ragdoll);
            if (body != null) return body.p;
        }
        return a.posePts;
    }

    static float flow(Part part, DamageType type, float injury) {
        if (type != DamageType.PIERCE && type != DamageType.SLASH) return 0;
        float scale = switch (part) {
            case HEAD, TORSO -> 1.3f;
            case LEG_L, LEG_R -> .95f;
            default -> .7f;
        };
        return Math.min(1.5f, injury * scale * (type == DamageType.SLASH ? 1.2f : 1));
    }

    private void open(Actor a, Wounds w, Part part, float x, float y, float z, float strength) {
        if (strength <= .005f || w.remaining <= 0 || w.lost(part)) return;
        float[] pts = points(a);
        int j = pts == null ? -1 : 3 * ragdollPoint(a,x,y,z);
        if (pts == null || j + 2 >= pts.length) j = -1;
        float dx = x - (j < 0 ? a.x : pts[j]), dz = z - (j < 0 ? a.z : pts[j+2]);
        float dy = y - (j < 0 ? a.y : pts[j+1]);
        float c = (float)Math.cos(a.yaw), s = (float)Math.sin(a.yaw);
        if (w.openings.size() == 8) w.openings.remove(0);
        w.openings.add(new Opening(part,j,dx*c-dz*s,dy,dx*s+dz*c,strength));
        w.bleed = Math.min(2, w.bleed + strength);
        w.nextDrip = g.time;
    }

    private float[] outlet(Actor a, Opening hole) {
        float[] pts = points(a);
        if (hole == null || hole.joint >= 0 && (pts == null || hole.joint+2 >= pts.length))
            return new float[]{a.x,a.y+(a.alive ? a.height*.6f : .18f),a.z};
        int j = hole.joint;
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

    public Gore(Rpg g) { this.g = g; }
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
        float bleedy = switch (type) { case SLASH -> 1.2f; case PIERCE -> 1.0f; case BLUNT -> 0.25f; default -> 0f; };
        if (bleedy <= 0) return;
        open(v,w,part,px,py,pz,flow(part,type,share));
        // the spray: droplets thrown along the blow - a mist of fine drops and heavier gouts - and where they land,
        // stains: on a wall behind (streaked the way the blow went), on the floor below
        int drops = 10 + Math.min(60, (int) (share * 160 * bleedy));
        if (g.fx != null) {
            for (int i = 0; i < Math.max(1, drops / 7); i++) g.fx.blood(px, py, pz, dirX, dirZ);
            g.fx.bloodMist(px, py, pz, dirX, dirZ, Math.min(1, share * 3 * bleedy));
        }
        spatter(px, py, pz, dirX, dirZ, share * bleedy * 1.5f, v.id, a == null ? 0 : a.id);
        // a deep cut to the throat opens an artery
        if (part == Part.HEAD && type == DamageType.SLASH && share >= 0.2f && !animal) of(v).spurtUntil = g.time + 4;
        float close = a == null ? 9 : (float) Math.hypot(a.x - v.x, a.z - v.z);
        if (a == g.player || a instanceof Npc) a.bloodied = Math.min(1, a.bloodied + share * bleedy * (close < 1.6f ? 1.5f : 0.6f));
        if (type != DamageType.BLUNT) pool(px, pz, .08f + Math.min(.4f, share), v.id, w.by);
        // blood on the body itself: the wound, where the blow landed on the figure; and on the one who struck close
        // (the striking hand and forearm, and the chest for a heavy cut)
        if (!animal) {
            float[] at = rpg.actor.Blood.locate(v, px, py, pz);
            v.blood.add((int) at[0], (int) at[1], at[2], at[3], 1.4f + Math.min(4.6f, share * 16 * bleedy), g.time);
        }
        if (a != null && !(a instanceof rpg.animal.Animal) && close < 1.7f) {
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
            // (gamefixes) one charge is one blow: the pellets of the blast that killed land with it, whichever registered
            // first - a pellet in the neck killing a man must not leave the rest of a point-blank charge to the head harmless
            if (deadly) { w.chargeKilledAt = g.time; w.chargeBy = a == null ? 0 : a.id; }
            else if (!v.alive && a != null && w.chargeBy == a.id && g.time - w.chargeKilledAt < 0.02) deadly = true;
            if (part != Part.TORSO && part != Part.TAIL && !w.severed[part.ordinal()]) {
                boolean killing = deadly && cutShare * tear >= 0.08f;
                boolean ruined = v != g.player && !deadly && part != Part.HEAD && w.hurt[part.ordinal()] >= 0.55f && cutShare * tear >= 0.18f;
                // (gamefixes) overwhelming force - a charge at point blank, a blast at the body - does not take the part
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
        if (w.remaining > 0) pool(px, pz, (.08f + Math.min(.3f, share))*w.remaining, body.id, w.by);
        float[] at = rpg.actor.Blood.locate(body, px, py, pz);
        body.blood.add((int) at[0], (int) at[1], at[2], at[3], 1.2f + Math.min(3.5f, share * 12 * wet), g.time);
        if (g.sfx != null) g.sfx.play(type == DamageType.SLASH ? "soft.heavy" : "hit", px, py, pz, 0.5f);
        // the body moves with what struck it
        if (body.ragdoll != 0 && g.game != null) {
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
            boolean destroy = torn && share * tear >= (part == Part.HEAD ? OBLITERATE_HEAD : OBLITERATE_LIMB);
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
    private void charStump(Actor v, Part p) {
        int region = switch (p) { case HEAD -> rpg.actor.Blood.TORSO; case ARM_R -> rpg.actor.Blood.R_ARM; case ARM_L -> rpg.actor.Blood.L_ARM; case LEG_R -> rpg.actor.Blood.R_LEG; case LEG_L -> rpg.actor.Blood.L_LEG; default -> rpg.actor.Blood.TORSO; };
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
        int rays = 4 + Math.min(10, (int) (amount * 20));
        for (int i = 0; i < rays; i++) {
            float sx = dx + (rnd.nextFloat() - 0.5f) * 0.9f, sz = dz + (rnd.nextFloat() - 0.5f) * 0.9f, sy = (rnd.nextFloat() - 0.55f) * 1.3f;
            Voxels.Hit h = g.vox.ray(px, py, pz, sx, sy, sz, 4.2f, true);
            if (!h.hit || h.block == Blocks.WATER) continue;
            float size = 0.22f + rnd.nextFloat() * 0.34f + Math.min(0.45f, amount);
            surfaceStain(h.x,h.y,h.z,h.nx,h.ny,h.nz,size);
            for(int drop=0;drop<2;drop++) {
                float u=(rnd.nextFloat()-0.5f)*0.7f,v=(rnd.nextFloat()-0.5f)*0.7f;
                float x=h.x+(h.nx==0?u:0),y=h.y+(h.ny==0?v:0),z=h.z+(h.nx!=0?u:h.ny!=0?v:0);
                surfaceStain(x,y,z,h.nx,h.ny,h.nz,size*(0.12f+rnd.nextFloat()*0.15f));
            }
            if (h.ny > 0) evidence(Kind.BLOOD, h.x, h.y, h.z, size * 0.6f, source, culprit);
            else if (amount > 0.12f) {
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
    private void spurt(Actor a, Wounds w) {
        float beat = (float) Math.max(0.25, (w.spurtUntil - g.time) / 6);
        float yaw = a.yaw + (rnd.nextFloat() - 0.5f) * 1.2f, dx = (float) -Math.sin(yaw), dz = (float) -Math.cos(yaw);
        float[] at = outlet(a,w.openings.isEmpty() ? null : w.openings.getLast());
        if (g.fx != null) g.fx.spurt(at[0],at[1],at[2],dx,dz,beat);
        spatter(at[0],at[1],at[2],dx*1.6f,dz*1.6f,.25f*beat,a.id,w.by);
        pool(at[0]+dx*.9f,at[2]+dz*.9f,.3f*beat,a.id,w.by);
    }

    /** (0.5.1) Rain's work on blood: seconds of a downpour to rinse a blade clean, the chance a stain on the body goes each two seconds, a pool's size lost a second. */
    /** (0.5.1) The size under which a pool the rain has worn down is gone. */
    static final float WASHED_OUT = rpg.Tuning.f("weather.washedOut", 0.12f);
    static final float RINSE_BLADE = rpg.Tuning.f("weather.rinseBlade", 45f), RINSE_CHANCE = rpg.Tuning.f("weather.rinseChance", 0.35f), POOL_WASH = rpg.Tuning.f("weather.poolWash", 0.012f);

    /** Blood on the floor under someone (a drip, a wound, the pool round a body). */
    public void pool(float x, float z, float size, long source, long culprit) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        Actor owner=g.actor(source);int from=(int)Math.floor(owner==null?Places.FLOOR+2:owner.y+owner.height);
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
        stain(x + (rnd.nextFloat() - 0.5f) * 0.2f, y, z + (rnd.nextFloat() - 0.5f) * 0.2f, 0, 1, 0, size);
        // a pool joins the nearest blood close by rather than making another
        for (Evidence e : evidence) if (e.kind == Kind.BLOOD && Math.hypot(e.x - x, e.z - z) < 0.8f) { e.size = Math.min(2.4f, e.size + size * 0.4f); e.wetAt = g.time; return; }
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
        switch (part) {
            case HEAD -> { len = b.head[1] * px; lx = v.x; ly = v.y + (b.neckY() + b.head[1] / 2f) * px; lz = v.z; hx = b.head[0] * px / 2; hy = len / 2; hz = b.head[2] * px / 2; }
            case ARM_R, ARM_L -> { len = (Body.UPPER_ARM + Body.FOREARM) * px; lx = v.x + rx * side * b.shoulderX() * px; ly = v.y + b.shoulderY() * px - len / 2; lz = v.z + rz * side * b.shoulderX() * px;
                hx = b.arm[0] * b.limb * px / 2; hy = len / 2; hz = b.arm[2] * px / 2; }
            default -> { len = (Body.THIGH + Body.SHIN) * px; lx = v.x + rx * side * b.hipX() * px; ly = v.y + len / 2; lz = v.z + rz * side * b.hipX() * px;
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
        // the gush
        w.spurtUntil = g.time + 6;
        w.bleed = Math.min(2.5f, w.bleed + (part == Part.HEAD ? 2f : 0.75f));
        if (g.fx != null) for (int i = 0; i < 6; i++) g.fx.blood(lx, ly, lz, dirX * 0.5f, dirZ * 0.5f);
        for (int i = 0; i < 3; i++) spatter(lx, ly, lz, dirX + (rnd.nextFloat() - 0.5f), dirZ + (rnd.nextFloat() - 0.5f), 0.5f, v.id, by == null ? 0 : by.id);
        pool(v.x, v.z, 0.6f, v.id, by == null ? 0 : by.id);
        if (g.sfx != null) {
            g.sfx.play("soft.heavy", lx, ly, lz, 0.9f);
            if (part != Part.HEAD && v.alive && !(v instanceof rpg.animal.Animal)) g.sfx.voice(v.look.female ? "hurt.female" : "hurt.male", v.x, v.y + 1.6f, v.z, 1f, 0.9f);
        }
        // what it can no longer do
        if (part == Part.ARM_R) dropHeld(v, ItemDef.Slot.MAIN);
        if (part == Part.ARM_L) dropHeld(v, ItemDef.Slot.OFF);
        if (part == Part.LEG_R || part == Part.LEG_L) { v.cs.cancel(); v.cs.staggered = Math.max(v.cs.staggered, 2.5f); }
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
            for (int i = 0; i < 9; i++) g.fx.blood(lx, ly, lz, dirX * 0.8f, dirZ * 0.8f);
            g.fx.bloodMist(lx, ly, lz, dirX, dirZ, 1f);
            g.fx.bloodMist(lx, ly, lz, -dirX * 0.3f, -dirZ * 0.3f, 0.6f);
        }
        for (int i = 0; i < 6; i++) spatter(lx, ly, lz, dirX + (rnd.nextFloat() - 0.5f) * 1.4f, dirZ + (rnd.nextFloat() - 0.5f) * 1.4f, 0.9f, v.id, who);
        pool(v.x, v.z, 0.9f, v.id, who);
        pool(lx + dirX * 1.2f, lz + dirZ * 1.2f, 0.5f, v.id, who);
        evidence(Kind.BLOOD, lx, rpg.world.Ground.at(lx, lz), lz, 1f, v.id, who);
        w(v).spurtUntil = g.time + 6;
        w(v).bleed = Math.min(2.5f, w(v).bleed + (part == Part.HEAD ? 2f : 1f));
        if (!(v instanceof rpg.animal.Animal)) {
            float[] at = rpg.actor.Blood.locate(v, lx, ly, lz);
            v.blood.add((int) at[0], (int) at[1], at[2], at[3], 6f, g.time);
        }
        if (g.sfx != null) { g.sfx.play("soft.heavy", lx, ly, lz, 1f); g.sfx.play("soft.heavy", lx, ly, lz, 0.7f, 0.8f, 18); }
        if (part == Part.ARM_R) dropHeld(v, ItemDef.Slot.MAIN);
        if (part == Part.ARM_L) dropHeld(v, ItemDef.Slot.OFF);
        if (part == Part.LEG_R || part == Part.LEG_L) { v.cs.cancel(); v.cs.staggered = Math.max(v.cs.staggered, 2.5f); }
        if (v instanceof Npc n) limbsToBody(n);
        g.state.commit("Dismembered", who, v.id, Places.jurisdiction(v.x, v.z), 0, part.name() + " destroyed");
    }
    private Wounds w(Actor v) { return of(v); }

    private void dropHeld(Actor v, ItemDef.Slot slot) {
        ItemStack s = v.eq.get(slot);
        if (s == null) return;
        v.eq.set(slot, null);
        g.objects.drop(s, v.x + (float) Math.cos(v.yaw) * 0.5f, rpg.world.Ground.at(v.x + (float) Math.cos(v.yaw) * 0.5f, v.z - (float) Math.sin(v.yaw) * 0.5f) + 0.05f, v.z - (float) Math.sin(v.yaw) * 0.5f);
        v.cs.cancel();
        v.cs.blocking = false;
    }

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
        return worst > 0.35f ? Math.max(0.6f, 1 - (worst - 0.35f)) : 1;
    }

    // ------------------------------------------------------------------ slick blood
    /** How long spilled blood stays slick (seconds). */
    public static final double WET = 150;
    private double nextSlipCheck;
    private final Map<Long, Double> slippedAt = new HashMap<>();
    public int slips;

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

    /** Makes someone slip in the nearest wet blood (a fresh pool under them if there is none): the test's way in. */
    public void slipNow(Actor a) {
        Evidence best = null;
        for (Evidence e : evidence) if (e.kind == Kind.BLOOD && (best == null || Math.hypot(e.x - a.x, e.z - a.z) < Math.hypot(best.x - a.x, best.z - a.z))) best = e;
        if (best == null || Math.hypot(best.x - a.x, best.z - a.z) > 2) best = evidence(Kind.BLOOD, a.x, a.y, a.z, 1.2f, 0, 0);
        slippedAt.put(a.id, g.time);
        slip(a, best);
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
        water.advance(dt,g.fluids == null ? null : g.fluids.field);
        slipCheck();
        // (0.3.0) fresh blood on bodies runs down them for a few seconds before it dries
        for (Actor a : g.actors()) if (a.blood.any()) a.blood.trickle(g.time);
        // bleeding: life runs out of a body that bleeds; it drips as it goes, and clots in time unless a part is gone
        for (Iterator<Map.Entry<Long, Wounds>> it = wounds.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Actor a = g.actor(e.getKey());
            Wounds w = e.getValue();
            if (a == null) { it.remove(); continue; }
            // (0.3.0, gamefixes: the player still walked hurt when fully healed) a wound's hold on the body heals with the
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
            w.remaining = Math.max(0, w.remaining - dt*w.bleed*.018f);
            w.bleed *= (float) Math.exp(-dt / (!a.alive ? 9f : w.any() ? 140f : 28f));
            if (!a.alive) w.spurtUntil = 0;
            if (a.alive && w.spurtUntil > g.time && g.time >= w.nextSpurt) { w.nextSpurt = g.time + 0.85 + rnd.nextFloat() * 0.25; spurt(a, w); }
            if (g.time >= w.nextDrip) {
                // a drip: the faster the bleeding the more often, a pool where it falls (a trail behind someone walking)
                Opening hole = w.openings.isEmpty() ? null : w.openings.get(w.cursor++ % w.openings.size());
                float[] at = outlet(a,hole);
                float rate = Math.min(w.bleed,hole == null ? w.bleed : hole.strength) * w.remaining;
                boolean stream = rate > .19f && a.alive;
                w.nextDrip = g.time + (stream ? .055 : Math.min(3,.22/(.04+rate)));
                if (g.fx != null && !g.fluids.in(at[0],at[1],at[2]))
                    g.fx.drip(at[0],at[1],at[2]);
                pool(at[0],at[2],Math.min(.42f,rate*(stream?.18f:1.2f)),a.id,w.by);
                if (!(a instanceof rpg.animal.Animal) && rate > .08f)
                    a.blood.run(bloodPart(hole == null ? w.last : hole.part),g.time);
            }
        }
        // blood on hands and blades: washed off in water, otherwise it fades slowly
        boolean ageing = g.time >= nextAge;
        if (ageing) nextAge = g.time + 2;
        // (0.5.1, gamefixes: systems interconnected - weather and gore) out under the sky in the rain it is rinsed off
        // the body and the blade a little at a time, and runs out of the open ground's pools; a roof keeps both
        float rain = g.timeSystem == null || g.timeSystem.weather == null ? 0 : g.timeSystem.weather.rain;
        for (Actor a : g.actors()) {
            if (a.bloodied <= 0 && !a.blood.any()) continue;
            boolean water = g.fluids.in(a.x,a.y+.3f,a.z);
            boolean rained = rain > 0.15f && !water && g.vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.eyeY()), (int) Math.floor(a.z)) > 0.7f;
            a.bloodied = water ? 0 : Math.max(0, a.bloodied - dt / 400f - (rained ? dt * rain / RINSE_BLADE : 0));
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
        while (limbs.size() > 24) { g.game.commands().release(limbs.get(0).body); limbs.remove(0); }
        keepClear();
    }

    /** (0.3.6) How wide a berth the living give a body (m beyond its middle), how often the places are renewed (s). */
    public static final float BERTH_PERSON = 1.0f, BERTH_LIMB = 0.45f;
    private static final double BERTH_EVERY = 0.5;
    private double berthAt;
    /**
     * (0.3.6, gamefixes: townsfolk did not avoid dead bodies) every body lying in the open - a person's, an animal's, a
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

    /** (0.3.6) When each person last reacted to passing a body (once a while, not at every step). */
    private final Map<Long, Double> uneasyAt = new HashMap<>();
    /** How near a body brings a reaction when walking by it (m), and how long before the same person reacts again (s). */
    public static final float UNEASY_NEAR = 5.5f;
    public static final double UNEASY_AGAIN = 50;

    /**
     * (0.3.6, gamefixes: townsfolk did not react to dead bodies) a body already known still troubles those who pass it:
     * they look at it, their face shows it (fear for a fresh murder, disgust at an old body or a beast's carcass) and
     * they say so - and they hurry past, rather than strolling on as if it were not there. The police and the paramedics
     * have their own business with it; fighters and outlaws care less.
     */
    private void passing(Npc n) {
        if (n.watch() || n.role == Npc.Role.HEALER || n.hostileToPlayer || n.goal == rpg.ai.Brain.Goal.FIGHT || n.goal == rpg.ai.Brain.Goal.FLEE) return;
        if (g.time < uneasyAt.getOrDefault(n.id, -99.0)) return;
        float bestD = UNEASY_NEAR; float bx = 0, bz = 0; boolean person = false, fresh = false, found = false;
        for (Npc d : g.npcs) {
            if (d.alive || d.ragdoll == 0 || d.carriedBy != 0) continue;
            float dist = (float) Math.hypot(d.x - n.x, d.z - n.z);
            if (dist >= bestD) continue;
            bestD = dist; bx = d.x; bz = d.z; person = true; fresh = g.time - d.cs.lastHurt < 600; found = true;
        }
        if (g.animals != null) for (rpg.animal.Animal a : g.animals.all()) {
            if (!a.loaded || !a.carcass() || a.butchered || a.carriedBy != 0) continue;
            float dist = (float) Math.hypot(a.x - n.x, a.z - n.z);
            if (dist >= bestD) continue;
            bestD = dist; bx = a.x; bz = a.z; person = false; fresh = false; found = true;
        }
        if (!found || !g.vox.sight(n.x, n.eyeY(), n.z, bx, rpg.world.Ground.at(bx, bz) + 0.3f, bz)) return;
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
        wounds.remove(a.id); a.injury = null; a.blood.clear(); a.bloodied = 0;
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
            // (0.4.6, gamefixes: a guard who set a body down took its fresh blood for a new trail) a body the law has taken up,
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
        // (0.2.2, gamefixes) its own work: the one who struck the blow does not discover it - it stands by why it did it,
        // or it is sorry. Blood it saw spilled (a beast mauling someone before its eyes) is no mystery to look into.
        if (best.culprit == n.id) { ownWork(n, best); return; }
        if (best.kind == Kind.BLOOD && g.actor(best.source) instanceof Actor hurt && g.ai.bloodExplained(n, hurt)) return;
        if (g.carrying.busy(n)) return;
        if (n.hunt != null && (n.hunt.source == best.source || n.hunt.target != 0)) return;
        react(n, best);
    }

    static final float CARRION_SEE = rpg.Tuning.f("gore.carrionSee", 80f);
    /**
     * (0.5.1, gamefixes: systems interconnected - the birds and the law) A body lying out of sight draws the crows and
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
            boolean vulture = bird.species == rpg.animal.Species.VULTURE, law = n.role == Npc.Role.GUARD || n.role == Npc.Role.LAWMAN;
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
        String name = v == null ? "them" : v.name;
        boolean struck = v != null && n.cs.lastAttacker == v.id;
        boolean outlaw = v instanceof Npc o && (o.role == Npc.Role.MUGGER || o.role == Npc.Role.THUG || o.role == Npc.Role.THIEF || o.hostileToPlayer);
        boolean criminal = v != null && (n.crimeKnown(v.id) != null || g.law.bounty(v.id, n.homeJurisdiction) > 0);
        boolean foe = v != null && n.fightTarget == v.id;
        boolean law = n.role == Npc.Role.GUARD || n.role == Npc.Role.LAWMAN;
        String line;
        if (struck) line = pick(n, name + " came at me first. I did what I had to.", "They swung first. Nobody can say otherwise.");
        else if (criminal) line = law ? pick(n, "Suspect down. " + name + " made their choice.", name + " was wanted. It's over.") : pick(n, name + " had it coming, after what they did.", "I'm not losing sleep over " + name + ".");
        else if (outlaw) line = pick(n, "One less mugger on the street.", "That's what you get for robbing people.");
        else if (foe) line = pick(n, name + " wouldn't back down. It didn't have to end like this.", "I'd do it again. I think.");
        else line = pick(n, "Oh God... what have I done?", "I didn't mean - " + name + "... no.", "Oh no. Oh no, no, no.");
        g.ai.say(n, line);
        n.lastOutcome = struck || criminal || outlaw || foe ? "stood over " + name + ", justified" : "shaken over " + name + ", guilty";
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
        if (g.actor(dead.carriedBy) instanceof Npc carrier && (carrier.role == Npc.Role.GUARD || carrier.role == Npc.Role.LAWMAN || carrier.role == Npc.Role.HEALER)) return true;
        return false;
    }

    /**
     * Whether the blood or body is no crime to look into: an outlaw's (a mugger, a thug), an animal's, the player's own
     * (who comes back from the dead), or the law's own blood from a fight the law was in (it knows its own fights; a dead
     * guard is still a murder).
     */
    private boolean lawful(Evidence e) {
        Actor v = g.actor(e.source);
        boolean lawHurt = v instanceof Npc o && o.alive && (o.role == Npc.Role.GUARD || o.role == Npc.Role.LAWMAN) && e.kind == Kind.BLOOD;
        return lawHurt || v == g.player || v instanceof rpg.animal.Animal || v instanceof Npc o && o.hostileToPlayer && (o.role == Npc.Role.MUGGER || o.role == Npc.Role.THUG);
    }

    /** When each officer last took up the search of each victim's scene (officer id * 31 + victim id). */
    private final java.util.Map<Long, Double> scenesSearched = new java.util.HashMap<>();
    /** How long a scene once searched is left to the case before the same officer searches it again (s). */
    private static final double SCENE_SEARCHED = 600;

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
                g.ai.say(n, beast ? (n.combatant() ? "One less of those things." : "Ugh - what is that? Is it dead?") : n.role == Npc.Role.GUARD || n.role == Npc.Role.LAWMAN ? "One less gangbanger on the street." : "Is that one of those thugs?");
            }
            return;
        }
        boolean law = n.role == Npc.Role.GUARD || n.role == Npc.Role.LAWMAN;
        if (law) {
            // the law goes to look, and searches for whoever did it
            // (gamefixes: a patrol officer searched the same old scene for minutes) more of one incident - another stain, a
            // part, the body itself - only freshens the search already under way, and a scene already searched is not
            // searched again for a while: the officer goes back to work
            if (n.hunt != null && n.hunt.target == 0 && n.hunt.source == e.source) { n.hunt.clue(e.x, e.z, 0, 0, Math.max(n.hunt.clueAt, e.at)); return; }
            Double searched = scenesSearched.get(n.id * 31 + e.source);
            if (searched != null && g.time - searched < SCENE_SEARCHED) return;
            if (n.hunt == null || n.hunt.target == 0) {
                scenesSearched.put(n.id * 31 + e.source, g.time);
                Hunt h = new Hunt(0, "found " + what, e.x, e.z, g.time, e.kind == Kind.BLOOD ? 35 : 60);
                h.source = e.source;
                h.clueAt = g.time - (e.kind == Kind.BLOOD ? Math.min(20, g.time - e.at) : 0);
                n.hunt = h;
                n.nextThink = 0;
            }
            float grave = severity(e);
            // "every unit" means several dead, not one bad scene
            boolean mass = bodiesNear(e) >= dark.life.Ems.MASS;
            g.ai.say(n, mass ? "Multiple casualties! I need every unit here, now!" : e.kind == Kind.BODY ? "Someone's been killed here!" : e.kind == Kind.LIMB ? "Jesus... what happened here?" : "Blood. Fresh.");
            g.state.commit("SceneSeverity", n.id, e.source, jur, 0, String.format("%.2f", grave));
            // a body brings the rest of the force; a grave scene brings it from further off
            float call = mass ? 90 : grave >= 0.45f ? 60 : 40;
            if (e.kind != Kind.BLOOD || grave >= 0.5f) for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && (o.role == Npc.Role.GUARD || mass && o.role == Npc.Role.LAWMAN) && o.hunt == null && o.distTo(n) < call) {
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
        float grave = severity(e);
        if (e.kind == Kind.BLOOD && e.size < 0.35f && grave < 0.4f) { g.ai.say(n, "Is that... blood?"); n.wantYaw = (float) Math.atan2(-(e.x - n.x), -(e.z - n.z)); return; }
        int rot = g.actor(e.source) instanceof Npc dead ? g.city.remains.stage(dead) : -1;
        // one incident, one report: more of the same person's blood (a trail, the pool growing) is not a new crime to run
        // to the law about - only a body found where only blood was known is news
        for (Memory m : n.memories)
            if (m.kind.equals("MURDER") && m.subject == 0 && m.victim == e.source && (e.kind != Kind.BODY || m.detail.endsWith("a body")) && g.state.minutes - m.minutes < 240) return;
        String cry = rot >= 2 ? "Oh God, the smell... there's a body here! Call the police!"
                : bodiesNear(e) >= dark.life.Ems.MASS ? "They're all dead! Run! Somebody call the police!"
                : e.kind == Kind.LIMB ? "Is that an arm?! Somebody call the police!"
                : e.kind == Kind.BODY ? "There's a body here! Somebody call the police!" : "Help! Somebody call the police!";
        g.ai.say(n, cry);
        n.remember(new Memory("MURDER", 0, e.source, jur, g.state.minutes, Math.min(1, 0.7f + grave * 0.3f), "witnessed", e.id, 0, "found " + what), 24);
        n.nextThink = 0;
        n.cs.lastHurt = Math.max(n.cs.lastHurt, g.time - 10);
        g.state.commit("SceneSeverity", n.id, e.source, jur, 0, String.format("%.2f", grave));
        // a grave scene is fled first (the report is made from safety); an ordinary one is reported from where they stand
        if (grave >= 0.6f && n.goal != rpg.ai.Brain.Goal.FIGHT && g.actor(e.source) instanceof Actor scene) { g.ai.scare(n, scene); n.fearX = e.x; n.fearZ = e.z; n.lastOutcome = "fled a grave scene"; }
    }

    /**
     * A searcher for an unknown culprit sees someone: blood on them, close to fresh blood or a fresh body - a suspect.
     * Returns true when it accuses them (a witnessed murder memory: the law takes it from there).
     */
    public boolean suspect(Npc n, Actor a) {
        if (a.bloodied < 0.25f) return false;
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
        for (Limb l : limbs) g.game.commands().release(l.body);
        limbs.clear(); evidence.clear(); stains.clear(); wounds.clear(); noticed.clear();
    }
}
