package rpg.combat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import rpg.Chat;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.Actor.Combat.Move;
import rpg.actor.Actor.Combat.Phase;
import rpg.item.ItemDef;
import rpg.item.ItemDef.DamageType;
import rpg.item.ItemDef.Family;
import rpg.item.ItemStack;
import rpg.skill.Skill;
import rpg.world.Blocks;
import rpg.world.Voxels;

/**
 * Direct physical combat, the same rules for the player and every NPC.
 *
 * A melee move has a wind-up, an active window and a recovery. During the active window the blade - a segment from the
 * hand to the tip, swept along the move's arc in the world - is sampled several times a frame; only where it actually
 * passes through another body's capsule is there contact, and a wall in the way deflects it. Arrows and thrown things are
 * projectiles flying through the voxel world with the same contact test. Contact is never rolled: on contact, HP damage
 * rolls uniformly up to the armor-adjusted maximum; impact resolves separately against Stability. Guards,
 * parries and dodges are timing and position, not chance. Combat XP is paid from the damage actually dealt.
 */
public final class CombatSystem {
    /** Distance along a normalized ray to the first of the body's (articulated) hit volumes, or infinity: what every blow tests. */
    public static float rayHit(Rpg g, Actor v, float ox, float oy, float oz, float dx, float dy, float dz, float limit, float pad) { return HitVolumes.ray(g, v, ox, oy, oz, dx, dy, dz, limit, pad); }

    private final Rpg g;
    public final List<Projectile> projectiles = new ArrayList<>();
    private final List<Actor> projectileTargets = new ArrayList<>();
    /** Combat telemetry: the last contacts with every number that went into them. */
    public final ArrayDeque<String> telemetry = new ArrayDeque<>();
    public long contacts, blocked, parried, dodged, staggers, kills, deflections, shots, casts, blessings;
    /** Confirmed player contacts only; HUD feedback never predicts a hit. */
    public double lastPlayerHit = -99, lastPlayerKill = -99;

    private final java.util.Random damageRandom;
    public CombatSystem(Rpg g) { this.g = g; damageRandom = new java.util.Random(g.scripted ? 3 : System.nanoTime()); }

    private int physicalMax(Actor a, Skill skill, float bonus) {
        return CombatMath.maxHit(CombatMath.effectiveLevel(a.skills.level(skill), 1f), bonus);
    }


    private long projectileSerial;
    /**
     * A game's own damage model, replacing the inherited level-and-armour arithmetic: the health a contact takes from the
     * victim, given the striker, the raw potential, the damage type, the projectile (null for melee) and where it landed.
     */
    public interface DamageModel { float damage(Actor a, Actor v, float potential, DamageType type, Projectile proj, float px, float py, float pz); }
    public DamageModel damageModel;
    /** A floating combat word or number - not shown under a game's own damage model (no RPG damage numbers over heads). */
    private void floater(String text, float x, float y, float z, int color) { if (damageModel == null && g.fx != null) g.fx.text(text, x, y, z, color); }

    /** A firearm's round (it carries its gun and no arrow), when the bullet-strike recordings are loaded. */
    private boolean bullet(Projectile p) {
        return p != null && p.ammo == null && p.weapon != null && dark.item.CityItems.firearm(p.weapon.def) && g.sfx != null && g.sfx.has("impact.flesh");
    }
    public record Pellet(float x, float y, float z, float dx, float dy, float dz, float impulse) {
        /** Nothing hit them: they just ran out. */
        public static final Pellet NONE = new Pellet(0, 0, 0, 0, 0, 0, 0);
        public void apply(rpg.Rpg game, Actor actor, long body) {
            if (impulse <= 0) return;
            int point = game.reactions.pointNear(actor, x, y, z);
            game.game.commands().ragdollHit(body, point, dx, dy, dz, impulse, 0);
        }
    }

    public static final class Projectile {
        public Pellet pellet;
        public long id, rigid;
        public Actor owner;
        public float x, y, z, vx, vy, vz, gravity, life, potential, impact;
        /** (0.3.1) A guided shot's soft lock: how fast it may bend toward its mark (radians a second; 0, flies straight). */
        public float homing;
        public DamageType type;
        public Skill skill;
        public ItemStack ammo;
        /** The weapon that sent it (a gun, an explosive) for a damage model that reads it; null for thrown things. */
        public ItemStack weapon;
        /** How readily it tears a part off a body it kills (0: never; shotguns at close range and blasts: 1). */
        public float tear;
        public boolean done, heardPass;
        /** A thrown thing's tumble (rad/s, set at the release) and how far it has turned; how many times it has bounced. */
        public float spin, angle;
        public int bounces;
        public long target;
    }

    /**
     * An arrow, bolt or thrown blade lodged in a body: the item itself, where it went in and which way it points, in the
     * body's own frame (x to its right, y up from its feet, z to its front), and when (gamefixes: arrows are real objects).
     */
    public record Stuck(ItemStack stack, float lx, float ly, float lz, float dx, float dy, float dz, double at, int anchorA, int anchorB) {
        /** The tip's point and the shaft's direction in the world, as the body stands now. */
        public float[] world(Rpg g, Actor a) {
            float[] f = HitVolumes.attachmentFrame(g, a, anchorA, anchorB);
            return new float[]{f[0]+f[3]*lx+f[6]*ly+f[9]*lz, f[1]+f[4]*lx+f[7]*ly+f[10]*lz, f[2]+f[5]*lx+f[8]*ly+f[11]*lz,
                    f[3]*dx+f[6]*dy+f[9]*dz, f[4]*dx+f[7]*dy+f[10]*dz, f[5]*dx+f[8]*dy+f[11]*dz};
        }
    }

    /** How long a piece of ammunition is, tail to point (m). */
    public static float ammoLength(ItemDef d) {
        if (d.family == Family.BOLT) return 0.45f;
        if (d.family == Family.THROWN) return switch (d.thrown) { case "javelin" -> 1.5f; case "tomahawk" -> 0.42f; case "knife" -> 0.3f; default -> 0.22f; };
        return 0.85f;
    }

    /** How long a thing lies when it lies along a direction: ammunition its own length, a weapon about its reach. */
    public static float lyingLength(ItemDef d) {
        if (d.family == Family.ARROW || d.family == Family.BOLT || d.family == Family.THROWN) return ammoLength(d);
        return Math.max(0.35f, Math.min(1.9f, d.reach * 0.8f));
    }

    /** The turn (w, x, y, z) that takes +y onto a unit direction. */
    public static float[] alongY(float[] d) {
        float w = 1 + d[1];
        if (w < 1e-4f) return new float[]{0, 1, 0, 0};
        float x = d[2], z = -d[0], l = (float) Math.sqrt(w * w + x * x + z * z);
        return new float[]{w / l, x / l, 0, z / l};
    }

    /** What lodges where it strikes: pointed things (arrows, bolts, darts, knives, javelins) and a tomahawk's blade. */
    private static boolean lodges(ItemDef d) { return d.family == Family.ARROW && !d.id.contains("brutal") || d.family == Family.BOLT || d.family == Family.THROWN; }

    // ------------------------------------------------------------------ starting actions
    public static Move lightMove(Actor a, boolean offHand) {
        ItemDef w = offHand ? a.off() : a.main();
        if (w == null || w.family == Family.SHIELD) return offHand && w != null && w.family == Family.SHIELD ? Move.BASH : Move.PUNCH;
        MeleeStyle style = MeleeStyle.of(w);
        if (style != null) return style.next(a);
        if (w.family == Family.DAGGER || w.family == Family.SPEAR) return Move.THRUST;
        // a halberd alternates a thrust of its spike with a cut of its blade
        if (w.family == Family.HALBERD) { a.cs.combo++; return (a.cs.combo & 1) == 0 ? Move.THRUST : Move.LIGHT_R; }
        a.cs.combo++;
        return (a.cs.combo & 1) == 0 ? Move.LIGHT_L : Move.LIGHT_R;
    }

    /** Begins a melee move; false (and nothing spent) when the actor cannot. */
    public boolean attack(Actor a, boolean offHand, Move move) {
        if (a.reacting || g.carrying.busy(a) || g.traversal.busy(a) || g.time - a.throwAt < 0.45) return false;
        // (0.2.2) a weapon put away is drawn first: the blow waits until it is in the hand
        if (a.sheathed && a.sheathable()) { sheathe(a, false); return false; }
        if (!armsReady(a)) return false;
        a.armsUsedAt = g.time;
        if (!a.alive || a.cs.busy() || a.cs.blocking) return false;
        float cost = move == Move.HEAVY ? g.cfg.staminaHeavy : g.cfg.staminaLight;
        if (a.stamina < cost * 0.5f) { if (a == g.player) g.chat.warn("Too tired"); return false; }
        a.stamina = Math.max(0, a.stamina - cost * a.drug(dark.life.Habits.Stat.DRAIN));
        a.cs.regenDelay = 0.9f;
        ItemDef w = offHand ? a.off() : a.main();
        Actor.Combat c = a.cs;
        c.cancel();
        c.move = move; c.offHand = offHand; c.phase = Phase.WINDUP; c.t = 0; c.sweep = 0;
        float[] tm = timing(w, move);
        // a weapon's own heft (its speed); Attack (and the weapon's Attack bonus) quickens the wind-up and the recovery -
        // how often, never how hard; the active window, where the blow lands, is the weapon's own
        float k = w == null || move == Move.PUNCH || move == Move.BASH ? 1f : w.speed;
        float cadence = CombatMath.attackCadence(a.skills.level(Skill.ATTACK), w == null ? 0 : w.attackBonus);
        c.windup = tm[0] * k * cadence * (move == Move.HEAVY ? 1 : 0.92f);
        c.active = tm[1] * k;
        c.recover = tm[2] * k * cadence * (move == Move.HEAVY ? 1 : 0.88f);
        if (a instanceof rpg.animal.Animal an) {
            // an animal's strike: a crouch and a lunge (a bear's swipe and a horse's kick are slower to come)
            float heavy = an.species.impact > 50 ? 1.35f : 1f;
            c.windup = 0.32f * heavy * cadence; c.active = 0.14f * heavy; c.recover = 0.42f * heavy * cadence;
        }
        c.lastAttack = g.time;
        // (0.4.9, gamefixes: self-defence only for the one who did not swing first) a swing at someone is the first move
        // of a fight whether or not it lands: the law notes who it was aimed at
        if (g.law != null && (a == g.player || a instanceof rpg.ai.Npc)) g.law.swung(a, aimedAt(a, w));
        g.interact.cancel(a, "attacking");
        g.ai.arms.shown(a, rpg.ai.Arms.Kind.SWING);
        return true;
    }

    /**
     * The shape of a blow in time, by what it is struck with (gamefixes: attacks were slow and all alike): wind-up,
     * active window and recovery, in seconds. A fist and a dagger are quick jabs; a one-handed sword is a snappy cut; a
     * mace and a pickaxe have a heavier head to bring round; the two-handers - great swords and battle axes - are slow,
     * wide and committed, with a long recovery. A heavy (held) blow takes longer to bring than a light one.
     */
    public static float[] timing(ItemDef w, Move move) {
        boolean heavy = move == Move.HEAVY;
        if (move == Move.PUNCH) return new float[]{0.08f, 0.07f, 0.14f};
        if (move == Move.BASH) return new float[]{0.15f, 0.1f, 0.24f};
        if (w == null) return heavy ? new float[]{0.2f, 0.1f, 0.24f} : new float[]{0.08f, 0.07f, 0.14f};
        MeleeStyle style = MeleeStyle.of(w);
        if (style != null) return (heavy ? style.heavy() : style.light()).clone();
        boolean twoHand = w.twoHanded();
        return switch (w.family) {
            case DAGGER -> heavy ? new float[]{0.2f, 0.1f, 0.26f} : new float[]{0.09f, 0.08f, 0.15f};
            case SWORD -> twoHand ? (heavy ? new float[]{0.44f, 0.2f, 0.5f} : new float[]{0.24f, 0.15f, 0.32f})
                                  : (heavy ? new float[]{0.3f, 0.14f, 0.32f} : new float[]{0.13f, 0.1f, 0.2f});
            case AXE -> twoHand ? (heavy ? new float[]{0.48f, 0.2f, 0.55f} : new float[]{0.26f, 0.15f, 0.34f})
                                : (heavy ? new float[]{0.32f, 0.15f, 0.36f} : new float[]{0.16f, 0.11f, 0.24f});
            case MACE -> heavy ? new float[]{0.36f, 0.16f, 0.42f} : new float[]{0.18f, 0.12f, 0.26f};
            case PICKAXE, TOOL -> heavy ? new float[]{0.34f, 0.15f, 0.36f} : new float[]{0.2f, 0.12f, 0.26f};
            case LONGSWORD -> heavy ? new float[]{0.36f, 0.17f, 0.4f} : new float[]{0.17f, 0.12f, 0.24f};
            case SCIMITAR -> heavy ? new float[]{0.26f, 0.13f, 0.28f} : new float[]{0.11f, 0.09f, 0.17f};
            case WARHAMMER -> heavy ? new float[]{0.46f, 0.18f, 0.5f} : new float[]{0.24f, 0.14f, 0.32f};
            case SPEAR -> heavy ? new float[]{0.34f, 0.16f, 0.36f} : new float[]{0.18f, 0.12f, 0.24f};
            case CLAWS -> heavy ? new float[]{0.2f, 0.1f, 0.24f} : new float[]{0.08f, 0.07f, 0.13f};
            case HALBERD -> heavy ? new float[]{0.52f, 0.2f, 0.56f} : new float[]{0.28f, 0.16f, 0.36f};
            default -> heavy ? new float[]{0.3f, 0.14f, 0.32f} : new float[]{0.14f, 0.1f, 0.2f};
        };
    }

    /**
     * (0.2.2, gamefixes) Puts what the hands hold away on the body, or draws it. Not mid-blow, mid-draw or while
     * reeling; the hand goes to the place and back (Rig), the item changing places halfway. Drawing is seen (Arms).
     */
    public boolean sheathe(Actor a, boolean put) {
        if (a.sheathed == put || !a.alive || a.reacting || g.carrying.busy(a) || g.traversal.busy(a)) return false;
        if (!a.sheathable()) { a.sheathed = put; return false; }
        if (a.cs.phase != Phase.IDLE || a.cs.staggered > 0 || g.time - a.sheatheAt < a.sheatheTime()) return false;
        a.cs.blocking = false; a.cs.draw = 0; a.cs.charge = 0; a.cs.aim = 0;
        a.sheathed = put; a.sheatheAt = g.time;
        if (!put) a.armsUsedAt = g.time;
        if (g.sfx != null) g.sfx.play(put ? "sheathe" : "unsheathe", a.x, a.y + 1.0f, a.z, 0.45f);
        g.state.commit(put ? "Sheathed" : "Unsheathed", a.id, 0, rpg.world.Places.jurisdiction(a.x, a.z), 0, String.valueOf(a.main() != null ? a.main().name : a.off().name));
        if (!put) g.ai.arms.shown(a, rpg.ai.Arms.Kind.DRAW);
        return true;
    }

    /** (0.4.9) The person a swing is aimed at: the nearest in front of the swinger within the weapon's reach and a step. */
    private Actor aimedAt(Actor a, ItemDef w) {
        float reach = (w == null ? 1.1f : Math.max(1.1f, w.reach)) + a.radius + 0.9f;
        float fx = -(float) Math.sin(a.yaw), fz = -(float) Math.cos(a.yaw);
        Actor best = null; float bd = reach;
        for (Actor o : g.actors()) {
            if (o == a || !o.alive || o.dummy || !(o == g.player || o instanceof rpg.ai.Npc)) continue;
            float dx = o.x - a.x, dz = o.z - a.z, d = (float) Math.hypot(dx, dz);
            if (d > bd + o.radius || Math.abs(o.y - a.y) > 1.6f) continue;
            if (d > 0.3f && (dx * fx + dz * fz) / d < 0.55f) continue;
            best = o; bd = d;
        }
        return best;
    }

    /** Whether the hands are ready to fight with what they hold: drawn, and not in the middle of drawing it. */
    public boolean armsReady(Actor a) { return !a.lifting(g.time) && !(a.signing(g.time) && a.main() != null && a.main().gunGrip != 0) && !(a.sheathed && a.sheathable()) && g.time - a.sheatheAt >= a.sheatheTime(); }

    /** Whether the weapon or shield is out, in hand, where people can see it (an empty hand is no weapon). */
    public boolean drawn(Actor a) {
        if (a.sheathed || !a.alive) return false;
        ItemDef m = a.main(), o = a.off();
        return m != null && (m.damage > 0 || m.family == Family.BOW || m.family == Family.CROSSBOW) && m.toolSkill == null || o != null && (o.family == Family.SHIELD || o.damage > 0);
    }

    public void setBlock(Actor a, boolean on) {
        boolean can = on && a.alive && armsReady(a) && !a.reacting && !g.carrying.busy(a) && !g.traversal.busy(a) && a.cs.phase == Phase.IDLE && a.cs.staggered <= 0 && a.cs.dodgeT <= 0;
        if (can && !a.cs.blocking) a.cs.blockStart = g.time;
        a.cs.blocking = can;
    }

    /** A dodge: a quick burst of movement with a moment of invulnerability. */
    public boolean dodge(Actor a, float dx, float dz) {
        if (g.carrying.busy(a) || g.traversal.busy(a)) return false;
        if (!a.alive || a.reacting || a.cs.staggered > 0 || a.cs.dodgeT > 0 || a.cs.phase == Phase.ACTIVE) return false;
        if (a.stamina < g.cfg.staminaDodge) { if (a == g.player) g.chat.warn("Too tired"); return false; }
        float l = (float) Math.hypot(dx, dz);
        if (l < 1e-3f) { dx = (float) Math.sin(a.yaw); dz = (float) Math.cos(a.yaw); l = 1; }
        a.stamina -= g.cfg.staminaDodge;
        a.cs.regenDelay = 0.8f;
        a.cs.cancel();
        a.cs.blocking = false;
        a.cs.dodgeT = g.cfg.dodgeTime; a.cs.dodgeX = dx / l; a.cs.dodgeZ = dz / l;
        g.state.commit("Dodge", a.id, 0, null, 0, "");
        return true;
    }

    /**
     * Throws one of the stack in the hand (a dart, a knife, a tomahawk, a javelin) along an aim, wound up this far (0..1).
     * It flies as a projectile under gravity, strikes by the same contact rules, and lands where it stops, to be picked up.
     */
    /**
     * The throw an actor is aiming now (a carried body charged to throw, or a throwing weapon wound up): the plan is
     * solved from the hand to where the eye looks (only re-solved when the aim moved). False when nothing is aimed.
     */
    public static boolean aimThrow(Rpg g, Actor a, float[] eye) {
        float speed, gravity;
        if (g.carrying.ready(a) && a.cs.charge > 0) { speed = rpg.actor.BodyCarry.launchSpeed(a); gravity = ThrowSolver.gravityFor(null); }
        else if (a.main() != null && a.main().family == Family.THROWN && a.cs.draw > 0) {
            boolean heavy = a.main().thrown.equals("javelin") || a.main().thrown.equals("tomahawk");
            speed = (heavy ? 17 : 22) + (heavy ? 12 : 14) * Math.max(0.4f, a.cs.draw); gravity = ThrowSolver.gravityFor(a.main().thrown);
        }
        // a bow being drawn, a crossbow raised to the eye (gamefixes: they show the arc too, with the reticle)
        else if (a.main() != null && a.main().family == Family.BOW && a.cs.draw > 0 && a.eq.get(ItemDef.Slot.AMMO) != null) { speed = bowSpeed(a.cs.draw); gravity = ARROW_GRAVITY; }
        else if (a.main() != null && a.main().family == Family.CROSSBOW && a.cs.aim > 0.5f && a.cs.reload <= 0 && a.eq.get(ItemDef.Slot.AMMO) != null) { speed = BOLT_SPEED; gravity = BOLT_GRAVITY; }
        else return false;
        float[] hand = g.time - a.handAt < 0.25 ? a.hand : new float[]{a.x - (float) Math.sin(a.aimYaw) * 0.35f, a.eyeY() - 0.25f, a.z - (float) Math.cos(a.aimYaw) * 0.35f};
        a.throwPlan.solve(g, a, hand, eye, speed, gravity, false);
        return true;
    }

    /** How long an arrow or a blade stays in a living body before it works loose and falls (gamefixes: a minute). */
    static final double LODGED_FOR = 60;
    static final float ARROW_GRAVITY = 9.8f, BOLT_SPEED = 58, BOLT_GRAVITY = 6f;

    /**
     * (0.2.9, gamefixes: archers loosed again and again from one spot and missed a bat every time) a shooter's aim at a
     * moving mark: where it will be when the shaft gets there (its way and speed now, the flight time solved over three
     * passes), raised for the drop over that time, from where the shot leaves. Returns {yaw, pitch, flight seconds}.
     * A bow is taken at full draw.
     */
    public float[] leadAim(Actor a, Actor t, float aimY) {
        ItemDef w = a.main();
        // a bullet's there the moment it's fired. leading it like a damn arrow put rounds metres ahead of anyone running,
        // into whoever was standing there. the eye trails a runner a touch instead, so running still helps
        if (dark.item.CityItems.firearm(w)) {
            float dx = t.x - t.vx * EYE_LAG - a.x, dz = t.z - t.vz * EYE_LAG - a.z;
            return new float[]{(float) Math.atan2(-dx, -dz), (float) Math.atan2(aimY - a.eyeY(), Math.max(0.05, Math.hypot(dx, dz))), 0};
        }
        boolean bolt = w != null && w.family == Family.CROSSBOW;
        float speed = bolt ? BOLT_SPEED : bowSpeed(1), gravity = bolt ? BOLT_GRAVITY : ARROW_GRAVITY;
        float ox = a.x, oy = a.eyeY() - 0.1f, oz = a.z;
        float vy = 0;
        float tx = t.x, ty = aimY, tz = t.z, time = 0;
        for (int pass = 0; pass < 3; pass++) {
            float dx = tx - ox, dz = tz - oz, dy = ty - oy;
            time = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) / speed;
            tx = t.x + t.vx * time; tz = t.z + t.vz * time; ty = aimY + vy * time;
        }
        float dx = tx - ox, dz = tz - oz, flat = (float) Math.max(0.05, Math.hypot(dx, dz));
        float yaw = (float) Math.atan2(-dx, -dz);
        float pitch = (float) Math.atan2(ty - oy + 0.5f * gravity * time * time, flat);
        return new float[]{yaw, pitch, time};
    }
    /** How far behind a moving target a gunman's aim trails (s). */
    static final float EYE_LAG = 0.05f;
    static float bowSpeed(float draw) { return 18 + 34 * Math.max(0.35f, Math.min(1, draw)); }

    /**
     * Sends an arrow or a bolt from the drawing hand. The player's flies the arc the guide drew - from the hand to where the
     * reticle is (ThrowSolver) - so what is shown is what is flown; anyone else's leaves the hand along their own aim.
     */
    private void fromHand(Projectile p, Actor a, float speed, float gravity, float yaw, float pitch) {
        if (a == g.player) {
            ThrowSolver plan = a.throwPlan;
            float[] eye = g.time - plan.solvedAt < 0.3 ? plan.eye.clone() : new float[]{a.x, a.eyeY(), a.z};
            float[] hand = g.time - a.handAt < 0.25 ? a.hand : new float[]{a.x - (float) Math.sin(a.aimYaw) * 0.35f, a.eyeY() - 0.25f, a.z - (float) Math.cos(a.aimYaw) * 0.35f};
            float previousYaw=a.aimYaw,previousPitch=a.pitch;
            a.aimYaw=yaw;a.pitch=pitch;
            try { plan.solve(g, a, hand, eye, speed, gravity, true); }
            finally { a.aimYaw=previousYaw;a.pitch=previousPitch; }
            p.x = plan.start[0]; p.y = plan.start[1]; p.z = plan.start[2];
            p.vx = plan.velocity[0]; p.vy = plan.velocity[1]; p.vz = plan.velocity[2];
        } else if (g.time - a.handAt < 0.25) { p.x = a.hand[0]; p.y = a.hand[1]; p.z = a.hand[2]; }
    }

    /** The plan a release flies: the guide's own if it is current, else solved now from the actor's eye. */
    private ThrowSolver release(Actor a) {
        ThrowSolver plan = a.throwPlan;
        float[] eye = g.time - plan.solvedAt < 0.3 ? plan.eye.clone() : new float[]{a.x, a.eyeY(), a.z};
        aimThrow(g, a, eye);
        return plan;
    }

    public boolean throwOne(Actor a, float yaw, float pitch, float wind) {
        if (a.reacting || g.carrying.busy(a) || g.traversal.busy(a) || g.time - a.throwAt < 0.45) return false;
        ItemStack held = a.eq.get(ItemDef.Slot.MAIN);
        if (held == null || held.def.family != Family.THROWN) return false;
        if (dark.combat.Explosives.explosive(held.def)) return g.city.explosives.throwGrenade(a, yaw, pitch, wind);
        if (a.cs.castCooldown > 0) return false;
        wind = Math.max(0.4f, Math.min(1, wind));
        a.cs.draw = wind;
        ThrowSolver plan = release(a);
        ItemStack one = held.copy(1);
        held.amount--;
        if (held.amount <= 0) a.eq.set(ItemDef.Slot.MAIN, null);
        boolean heavy = held.def.thrown.equals("javelin") || held.def.thrown.equals("tomahawk");
        Projectile p = launch(a, yaw, pitch, (heavy ? 17 : 22) + (heavy ? 12 : 14) * wind, plan.gravity);
        // the guide's path, exactly: from the hand, at the solved velocity, tumbling; the thrower's feet held a moment
        p.x = plan.start[0]; p.y = plan.start[1]; p.z = plan.start[2];
        p.vx = plan.velocity[0]; p.vy = plan.velocity[1]; p.vz = plan.velocity[2];
        p.spin = (float) (g.roll(p.id, a.id) * 2 - 1) * 12;
        a.throwFreezeUntil = g.time + 0.1;
        p.life=8;
        p.ammo = one; p.type = held.def.damageType; p.skill = Skill.ARCHERY;
        p.potential = (float) Math.floor(physicalMax(a, Skill.ARCHERY, held.def.damage / CombatMath.HP_SCALE) * (0.6f + 0.4f * wind));
        p.impact = held.def.impact * wind;
        a.cs.castCooldown = 0.32f * held.def.speed;
        shots++;
        if (g.sfx != null) g.sfx.play("throw", a.x, a.eyeY(), a.z, 0.6f);
        g.state.commit("Thrown", a.id, 0, null, 0, String.format("%s potential=%.1f", held.def.name, p.potential));
        return true;
    }

    /**
     * (0.3.0, gamefixes) Lights a wielded torch: the guard key with it drawn sets the bearer striking a light to its
     * head; a moment later it catches. No tinderbox: it is a torch. Returns whether a lighting began.
     */
    public boolean lightTorch(Actor a) {
        if (!a.torchInHand() || a.torchLit || a.torchLighting(g.time) >= 0 || a.cs.busy() || g.carrying.busy(a) || a.traversal != null || a.climb != null) return false;
        if (!armsReady(a)) return false;
        // (0.5.1) not out under the sky in a downpour: the tinder will not take
        if (downpourOver(a)) { if (a == g.player) g.chat.add("It's too wet to light a torch out here. Find some cover.", Chat.Kind.WARN); return false; }
        a.torchLightingAt = g.time;
        g.state.commit("TorchLighting", a.id, 0, null, 0, a.name);
        if (g.sfx != null) g.sfx.play("wood", a.x, a.chestY(), a.z, 0.25f, 1.6f, 8);
        return true;
    }
    /** A torch's own state each tick: catching when the lighting is done, out when it is put away, dropped or drowned. */
    private void torchTick(Actor a) {
        if (!a.torchInHand()) { if (a.torchLit) a.torchLit = false; a.torchLightingAt = -99; return; }
        if (!a.torchLit && a.torchLightingAt > 0 && g.time - a.torchLightingAt >= Actor.TORCH_LIGHTING) {
            a.torchLit = true; a.torchLightingAt = -99;
            g.state.commit("TorchLit", a.id, 0, null, 0, a.name);
            if (g.sfx != null) g.sfx.play("fire", a.x, a.chestY(), a.z, 0.5f, 1.2f, 12);
        }
        if (a.torchLit && g.chemistry != null && g.chemistry.onWater(a.x, a.chestY() + 0.6f, a.z)) { a.torchLit = false; g.state.commit("TorchDoused", a.id, 0, null, 0, "water"); }
        // (0.5.1, gamefixes: systems interconnected - the weather and fire) out in a downpour a torch gutters and goes out
        if (a.torchLit && downpourOver(a)) {
            a.torchDrench += 1 / 60f;
            if (a.torchDrench > TORCH_DROWN) {
                a.torchLit = false; a.torchDrench = 0;
                g.state.commit("TorchDoused", a.id, 0, null, 0, "the rain");
                if (g.fx != null) g.fx.puff(a.hand[0], a.hand[1] + 0.2f, a.hand[2]);
                if (a == g.player) g.chat.add("The rain puts your torch out.", Chat.Kind.WARN);
            }
        } else a.torchDrench = Math.max(0, a.torchDrench - 1 / 60f);
        // (0.4.8, gamefixes: a torch did not light foliage on fire) the flame touches what it is carried through: a torch
        // held low (crouched) or among tall growth catches the plant its head is in, a few times a second
        // (0.5.1) - the player's: the police carrying torches on their night rounds keep the flame up and clear of
        // the hedges and the grass they pass (it set the town's planting alight, and the townsfolk beside it)
        if (a.torchLit && a == g.player && g.foliage != null && g.time >= a.torchBrushAt) {
            a.torchBrushAt = g.time + 0.35;
            float fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw), reach = a.radius + 0.35f;
            float hx = a.x + fx * reach, hz = a.z + fz * reach, hy = a.crouched ? a.y + 0.45f : a.chestY() - 0.1f;
            var plant = g.foliage.reaching(hx, hy, hz, 0.25f);
            if (plant != null) g.foliage.kindle(a, plant, false);
        }
    }

    /** (0.5.1) Whether someone stands out under the sky in a downpour (a torch will neither light nor stay lit). */
    public boolean downpourOver(Actor a) {
        var w = g.timeSystem == null ? null : g.timeSystem.weather;
        return w != null && w.rain > DOWNPOUR && g.vox.skyLight((int) Math.floor(a.x), (int) Math.floor(a.eyeY() + 1), (int) Math.floor(a.z)) > 0.6f;
    }
    static final float DOWNPOUR = rpg.Tuning.f("weather.torchDownpour", 0.6f), TORCH_DROWN = rpg.Tuning.f("weather.torchDrownSeconds", 20f);

    /** Looses a bolt from a loaded crossbow along an aim; the crossbow is loaded again over a second or so (Agility quickens it). */
    public boolean shootCrossbow(Actor a, float yaw, float pitch) {
        if (a.reacting || g.carrying.busy(a) || g.traversal.busy(a) || g.time - a.throwAt < 0.45) return false;
        ItemDef xb = a.main();
        // (DarkProject) a firearm is shouldered as a crossbow is, but its round flies at once (dark.combat.Firearms)
        if (dark.item.CityItems.firearm(xb)) { if (a.sheathed) { sheathe(a, false); return false; } return armsReady(a) && g.city.firearms.fire(a, yaw, pitch); }
        if (xb == null || xb.family != Family.CROSSBOW) return false;
        if (a.sheathed) { sheathe(a, false); return false; }
        if (!armsReady(a)) return false;
        if (a.cs.reload > 0) return false;
        ItemStack ammo = a.eq.get(ItemDef.Slot.AMMO);
        if (ammo == null || ammo.def.family != Family.BOLT) { if (a == g.player) g.chat.add("You have no bolts equipped.", Chat.Kind.WARN); return false; }
        ItemStack one = ammo.copy(1);
        ammo.amount--;
        if (ammo.amount <= 0) a.eq.set(ItemDef.Slot.AMMO, null);
        Projectile p = launch(a, yaw, pitch, BOLT_SPEED, BOLT_GRAVITY);
        fromHand(p, a, BOLT_SPEED, BOLT_GRAVITY,yaw,pitch);
        p.ammo = one; p.type = DamageType.PIERCE; p.skill = Skill.ARCHERY;
        p.potential = physicalMax(a, Skill.ARCHERY, (xb.damage + ammo.def.damage) / CombatMath.HP_SCALE);
        p.impact = xb.impact;
        a.cs.reload = 1.25f * (1 - Math.min(0.3f, a.agility() * 0.003f));
        shots++;
        if (g.sfx != null) g.sfx.play("crossbow", a.x, a.eyeY(), a.z, 0.8f, 1, 30);
        g.state.commit("BoltLoosed", a.id, 0, null, 0, String.format("%s potential=%.1f", ammo.def.name, p.potential));
        g.ai.arms.shown(a, rpg.ai.Arms.Kind.SHOT);
        return true;
    }

    /** Looses an arrow from an equipped bow along an aim, drawn this far (0..1). */
    public boolean shoot(Actor a, float yaw, float pitch, float draw) {
        if (a.reacting || g.carrying.busy(a) || g.traversal.busy(a) || g.time - a.throwAt < 0.45) return false;
        ItemDef bow = a.main();
        if (bow == null || bow.family != Family.BOW) return false;
        if (a.sheathed) { sheathe(a, false); return false; }
        ItemStack ammo = a.eq.get(ItemDef.Slot.AMMO);
        if (ammo == null || ammo.def.family != Family.ARROW) { if (a == g.player) g.chat.add("You have no arrows equipped.", Chat.Kind.WARN); return false; }
        if (a.skills.level(Skill.ARCHERY) < ammo.def.reqLevel) { if (a == g.player) g.chat.add("You can't use " + ammo.def.name + " yet.", Chat.Kind.WARN); return false; }
        draw = Math.max(0.35f, Math.min(1, draw));
        ItemStack one = ammo.copy(1);
        ammo.amount--;
        if (ammo.amount <= 0) a.eq.set(ItemDef.Slot.AMMO, null);
        Projectile p = launch(a, yaw, pitch, bowSpeed(draw), ARROW_GRAVITY);
        fromHand(p, a, bowSpeed(draw), ARROW_GRAVITY,yaw,pitch);
        p.ammo = one; p.type = DamageType.PIERCE; p.skill = Skill.ARCHERY;
        p.potential = (float) Math.floor(physicalMax(a, Skill.ARCHERY, (bow.damage + ammo.def.damage) / CombatMath.HP_SCALE) * draw);
        p.impact = bow.impact * draw;
        shots++;
        if (g.sfx != null) g.sfx.play("bow", a.x, a.eyeY(), a.z, 0.7f);
        // (0.4.8, gamefixes: shot arrows made no sound to draw anyone) the string's snap is heard close by
        g.noise(a, a.x, a.eyeY(), a.z, rpg.Tuning.f("combat.bowNoise", 6), 0.3f);
        g.state.commit("ArrowLoosed", a.id, 0, null, 0, String.format("%s draw=%.2f potential=%.1f", ammo.def.name, draw, p.potential));
        g.ai.arms.shown(a, rpg.ai.Arms.Kind.SHOT);
        return true;
    }


    private Projectile launch(Actor a, float yaw, float pitch, float speed, float gravity) {
        Projectile p = new Projectile(); p.id = ++projectileSerial;
        float dx = (float) (-Math.sin(yaw) * Math.cos(pitch)), dy = (float) Math.sin(pitch), dz = (float) (-Math.cos(yaw) * Math.cos(pitch));
        p.owner = a;
        p.x = a.x + dx * 0.5f; p.y = a.eyeY() - 0.1f + dy * 0.5f; p.z = a.z + dz * 0.5f;
        p.vx = dx * speed; p.vy = dy * speed; p.vz = dz * speed; p.gravity = gravity; p.life = 4f;
        projectiles.add(p);
        g.noise(a, a.x, a.y, a.z, 10, 0.4f);
        return p;
    }

    // ------------------------------------------------------------------ the frame
    public void update(float dt) {
        for (Actor a : g.actors()) { tick(a, dt); if (!a.stuck.isEmpty()) shedLodged(a, LODGED_FOR); }
        updateProjectiles(dt);
    }

    private void tick(Actor a, float dt) {
        Actor.Combat c = a.cs;
        if (!a.alive) { a.torchLit = false; return; }
        torchTick(a);
        c.flash = Math.max(0, c.flash - dt * 3);
        c.iframes = Math.max(0, c.iframes - dt);
        c.dodgeT = Math.max(0, c.dodgeT - dt);
        c.castCooldown = Math.max(0, c.castCooldown - dt * a.actionRate());
        if (c.reload > 0) {
            float was = c.reload;
            c.reload = Math.max(0, c.reload - dt);
            // the string drawn back to the nut midway, then the bolt laid in the groove (anyone's crossbow, heard nearby)
            if (g.sfx != null && was > 0.6f && c.reload <= 0.6f) g.sfx.play("crossbow.load", a.x, a.eyeY(), a.z, 0.45f, 1, 14);
            if (g.sfx != null && c.reload == 0) g.sfx.play("bow.nock", a.x, a.eyeY(), a.z, 0.3f, 1.1f, 10);
        }
        c.slowT = Math.max(0, c.slowT - dt);
        c.frozenT = Math.max(0, c.frozenT - dt);
        c.heldT = Math.max(0, c.heldT - dt);
        // (0.4.8) the venom works while it lasts, a little at a time
        if (c.poisonT > 0) {
            c.poisonT = Math.max(0, c.poisonT - dt);
            c.poisonAcc += c.poisonDps * dt;
            if (c.poisonAcc >= 1) { int n = (int) c.poisonAcc; c.poisonAcc -= n; environmentalDamage(a, n, "poison"); }
            if (c.poisonT == 0) { c.poisonDps = 0; c.poisonAcc = 0; c.poisonBy = 0; }
        }
        c.stabilityBonus = Math.max(0, c.stabilityBonus - dt * 8f);
        if (c.staggered > 0) { c.staggered -= dt; c.blocking = false; }
        // Resources: stamina recovers outside guard/recovery.
        c.regenDelay -= dt;
        if (c.regenDelay <= 0 && !c.blocking) a.stamina = Math.min(a.maxStamina(), a.stamina + g.cfg.staminaRegen * a.drug(dark.life.Habits.Stat.REGEN) * (1 + a.agility() * 0.006f) * coldRegen(a) * (1 - 0.5f * a.hurtTorso()) * dt);   // a hurt torso slows the breath
        if (g.time - c.lastHurt > 8 && !a.dummy) a.hp = Math.min(a.maxHp(), a.hp + a.maxHp() * 0.004f * dt);

        if (c.hitstop > 0) {
            float held = Math.min(c.hitstop, dt);
            c.hitstop -= held; dt -= held;
            if (dt <= 0) return;
        }
        if (c.phase == Phase.IDLE) return;
        c.t += dt * a.actionRate();
        // Carry elapsed time through boundaries. A slow frame must not add a frame of latency to every phase.
        for (int transition = 0; transition < 3; transition++) {
            if (c.phase == Phase.WINDUP) {
                if (c.t < c.windup) return;
                c.t -= c.windup; c.phase = Phase.ACTIVE; c.sweep = 0;
                // (0.3.0) a burning torch swung: its flame goes where the swing goes, and what will burn there catches
                if (a.torchLit && a.torchInHand() && c.move != Move.BASH && g.chemistry != null) {
                    float fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw), reach = a.radius + 0.75f;
                    g.chemistry.emit(a, astratto.bridge.AstrattoNative.CHEM_FIRE, a.x + fx * reach, a.chestY() + 0.15f, a.z + fz * reach, 0.55f, c.move == Move.HEAVY ? 3 : 2, 0.35f);
                    // (0.3.1, gamefixes: a torch never lit the grass - its flame stayed at chest height) a heavy blow
                    // comes down through the plants at the end of its arc; crouched, the torch is swept along the ground
                    if (c.move == Move.HEAVY || a.crouched)
                        g.chemistry.emit(a, astratto.bridge.AstrattoNative.CHEM_FIRE, a.x + fx * (reach + 0.2f), a.y + 0.3f, a.z + fz * (reach + 0.2f), 0.6f, 2, 0.35f);
                    // (0.4.8) and any plant the arc sweeps through catches outright, at its own height
                    if (g.foliage != null) for (float k : new float[]{0.6f, 1.0f, 1.4f}) {
                        var plant = g.foliage.reaching(a.x + fx * reach * k, c.move == Move.HEAVY || a.crouched ? a.y + 0.4f : a.chestY() - 0.3f, a.z + fz * reach * k, 0.35f);
                        if (plant != null) g.foliage.kindle(a, plant, false);
                    }
                }
                MeleeStyle swungStyle = c.move == Move.BASH || c.move == Move.PUNCH ? null : MeleeStyle.of(a.main());
                float vary = 0.95f + (float) g.roll(a.id, (long) (g.time * 10)) * 0.12f;
                if (g.sfx != null && swungStyle != null) g.sfx.play(swungStyle.swing(), a.x, a.y + 1.3f, a.z, c.move == Move.HEAVY ? 0.7f : 0.5f, swungStyle.swingPitch() * (c.move == Move.HEAVY ? 0.9f : vary), 20);
                else if (g.sfx != null) g.sfx.play(rpg.audio.Sfx.swingOf(c.move == Move.BASH ? a.off() : a.main()), a.x, a.y + 1.3f, a.z, c.move == Move.HEAVY ? 0.65f : 0.5f, c.move == Move.HEAVY ? 0.88f : vary, 20);
                g.noise(a, a.x, a.y, a.z, 6, 0.3f);
            } else if (c.phase == Phase.ACTIVE) {
                float to = Math.min(1, c.t / Math.max(1e-5f, c.active));
                sweep(a, c.sweep, to); c.sweep = to;
                if (c.phase != Phase.ACTIVE || c.t < c.active) return;
                c.t -= c.active; c.phase = Phase.RECOVER;
                if (c.hitstop > 0) return;
            } else if (c.phase == Phase.RECOVER) {
                if (c.t >= c.recover) c.cancel();
                return;
            } else return;
        }
    }

    // ------------------------------------------------------------------ the shape of a swing (the renderer draws exactly this)
    /** Easing through the active window: slow out of the wind-up, fastest through the middle, slowing into the follow-through. */
    public static float ease(float s) { return s <= 0 ? s : s >= 1 ? 1 : s * s * (3 - 2 * s); }

    /**
     * The strike paths: for each move, keys at k = -1 (cocked), -0.5, 0 (the middle of the cut, where it bites), 0.5 and
     * 1 (the follow-through) - the gripping hand relative to its shoulder (m; x the striking side's outward, y up, z
     * forward) and the blade's direction. A right-hand forehand cuts from the right shoulder across to the low left; a
     * backhand from the left shoulder across to the right; a heavy blow is raised over the head and driven down through
     * the target; a thrust is drawn back to the hip and driven straight out. The off hand mirrors them. Between keys the
     * path is a Catmull-Rom curve, so the hand never turns a corner.
     */
    private static final float[][][] PATHS = new float[6][][];
    static {
        PATHS[Move.LIGHT_R.ordinal()] = new float[][]{
                {0.22f, 0.18f, -0.06f, 0.35f, 0.55f, -0.76f}, {0.32f, 0.10f, 0.22f, 0.92f, 0.25f, 0.30f}, {0.06f, -0.02f, 0.48f, 0.05f, 0.02f, 1f},
                {-0.28f, -0.12f, 0.36f, -0.88f, -0.12f, 0.45f}, {-0.30f, -0.28f, 0.10f, -0.55f, -0.45f, -0.70f}};
        PATHS[Move.LIGHT_L.ordinal()] = new float[][]{
                {-0.30f, 0.12f, 0.02f, -0.45f, 0.50f, -0.74f}, {-0.30f, 0.05f, 0.30f, -0.92f, 0.18f, 0.35f}, {0.02f, -0.04f, 0.48f, -0.02f, 0.0f, 1f},
                {0.30f, -0.10f, 0.32f, 0.90f, -0.08f, 0.42f}, {0.34f, -0.22f, 0.04f, 0.62f, -0.40f, -0.68f}};
        PATHS[Move.HEAVY.ordinal()] = new float[][]{
                {0.10f, 0.38f, -0.10f, 0.05f, 0.55f, -0.84f}, {0.08f, 0.42f, 0.16f, 0.0f, 1f, 0.12f}, {0.04f, 0.16f, 0.45f, 0.0f, 0.25f, 0.97f},
                {0.0f, -0.14f, 0.44f, -0.03f, -0.62f, 0.78f}, {-0.04f, -0.36f, 0.28f, -0.08f, -0.94f, 0.25f}};
        PATHS[Move.THRUST.ordinal()] = new float[][]{
                {0.14f, -0.08f, -0.14f, 0.05f, 0.08f, 1f}, {0.11f, -0.04f, 0.10f, 0.03f, 0.05f, 1f}, {0.06f, 0.0f, 0.36f, 0.0f, 0.02f, 1f},
                {0.03f, 0.01f, 0.48f, 0.0f, 0.0f, 1f}, {0.03f, 0.0f, 0.46f, 0.0f, -0.05f, 1f}};
        PATHS[Move.PUNCH.ordinal()] = new float[][]{
                {0.10f, -0.06f, -0.04f, 0.0f, 0.1f, 1f}, {0.08f, -0.03f, 0.12f, 0.0f, 0.05f, 1f}, {0.04f, 0.0f, 0.34f, 0.0f, 0.0f, 1f},
                {0.02f, 0.01f, 0.46f, 0.0f, 0.0f, 1f}, {0.02f, 0.0f, 0.44f, 0.0f, 0.0f, 1f}};
        PATHS[Move.BASH.ordinal()] = new float[][]{
                {0.05f, 0.0f, -0.02f, 0.0f, 1f, 0.1f}, {0.0f, 0.02f, 0.14f, 0.0f, 1f, 0.05f}, {-0.05f, 0.03f, 0.32f, 0.0f, 1f, 0.0f},
                {-0.06f, 0.03f, 0.42f, 0.0f, 1f, 0.0f}, {-0.06f, 0.02f, 0.40f, 0.0f, 1f, 0.0f}};
    }

    /**
     * (0.3.2, gamefixes: melee did not look different by skill) the raw beginner's own blows, a different shape from the
     * master's, not a smaller copy of it: the light cuts are a hack - the hand cocked up beside the head, the blade chopped
     * down through the front and dumped low past the body, tip toward the ground - where the trained cut is a wide level
     * sweep across; the heavy blow is raised less high and buried low. Between the two the paths blend by skill
     * (style()), so every level reads a little cleaner than the one before. The middle key - where the blade bites - is
     * the master's own: a beginner's blow reaches what a master's reaches; it gets there clumsily.
     */
    private static final float[][][] NOVICE = new float[6][][];
    static {
        NOVICE[Move.LIGHT_R.ordinal()] = new float[][]{
                {0.20f, 0.34f, -0.04f, 0.12f, 0.88f, -0.46f}, {0.16f, 0.26f, 0.18f, 0.16f, 0.72f, 0.66f}, {0.06f, -0.02f, 0.48f, 0.05f, 0.02f, 1f},
                {-0.04f, -0.24f, 0.34f, -0.16f, -0.82f, 0.52f}, {-0.06f, -0.38f, 0.18f, -0.22f, -0.96f, 0.12f}};
        NOVICE[Move.LIGHT_L.ordinal()] = new float[][]{
                {-0.16f, 0.32f, 0.0f, -0.12f, 0.86f, -0.48f}, {-0.12f, 0.24f, 0.2f, -0.16f, 0.7f, 0.68f}, {0.02f, -0.04f, 0.48f, -0.02f, 0.0f, 1f},
                {0.08f, -0.22f, 0.32f, 0.16f, -0.82f, 0.5f}, {0.1f, -0.36f, 0.16f, 0.2f, -0.96f, 0.1f}};
        NOVICE[Move.HEAVY.ordinal()] = new float[][]{
                {0.12f, 0.26f, -0.02f, 0.1f, 0.8f, -0.58f}, {0.1f, 0.3f, 0.2f, 0.05f, 0.95f, 0.3f}, {0.04f, 0.16f, 0.45f, 0.0f, 0.25f, 0.97f},
                {0.02f, -0.24f, 0.4f, 0.0f, -0.8f, 0.6f}, {0.0f, -0.44f, 0.24f, -0.02f, -0.99f, 0.12f}};
    }
    /**
     * (0.3.2, gamefixes: two-handed sword swings were bugged) a two-handed blade's own cuts. Both hands on the hilt keep
     * the grip near the body's middle, and the blade is wound back over a shoulder - not straight up - for the diagonal
     * cuts: from over the right shoulder down across to the low left (forehand), from over the left to the low right
     * (backhand), and the heavy blow raised behind the head and brought down the centre line. They were drawn with the
     * one-handed paths, the blade then forced upright all through the wind-up and snapping round only in the cut.
     */
    private static final float[][][] TWO_HAND = new float[6][][];
    static {
        TWO_HAND[Move.LIGHT_R.ordinal()] = new float[][]{
                {0.02f, 0.14f, -0.02f, 0.5f, 0.55f, -0.67f}, {0.02f, 0.11f, 0.2f, 0.85f, 0.45f, 0.25f}, {-0.12f, 0.0f, 0.42f, 0.2f, 0.05f, 1f},
                {-0.3f, -0.12f, 0.32f, -0.8f, -0.25f, 0.5f}, {-0.34f, -0.28f, 0.1f, -0.6f, -0.5f, -0.6f}};
        TWO_HAND[Move.LIGHT_L.ordinal()] = new float[][]{
                {-0.3f, 0.12f, 0.0f, -0.5f, 0.55f, -0.67f}, {-0.28f, 0.07f, 0.24f, -0.85f, 0.4f, 0.3f}, {-0.1f, -0.02f, 0.42f, -0.15f, 0.0f, 1f},
                {0.1f, -0.12f, 0.34f, 0.85f, -0.2f, 0.45f}, {0.14f, -0.26f, 0.1f, 0.6f, -0.5f, -0.6f}};
        TWO_HAND[Move.HEAVY.ordinal()] = new float[][]{
                {-0.08f, 0.4f, -0.12f, 0.05f, 0.4f, -0.92f}, {-0.08f, 0.42f, 0.12f, 0.0f, 1f, 0.1f}, {-0.1f, 0.12f, 0.45f, 0.0f, 0.2f, 1f},
                {-0.1f, -0.16f, 0.42f, 0.0f, -0.65f, 0.75f}, {-0.1f, -0.34f, 0.26f, 0.0f, -0.95f, 0.3f}};
    }
    /** Whether a swing is made with both hands on a two-handed weapon. */
    public static boolean twoHanded(Actor a) {
        if (a == null || a.cs.offHand) return false;
        ItemDef w = a.main();
        return w != null && w.twoHanded() && a.off() == null;
    }

    /**
     * How near a fighter's blows come to the master's shape, 0 .. 1 (Attack for the line, Strength for the body in it).
     * Eased, so the first levels already move a beginner off the hack and the last ones polish the master's sweep.
     */
    public static float style(Actor a) {
        if (a == null) return 1;
        float m = 0.55f * mastery(a, Skill.ATTACK) + 0.45f * mastery(a, Skill.STRENGTH);
        return (float) Math.pow(m, 0.8);
    }

    /** s (0..1 through the active window; below 0 is the cocked wind-up) to the path's key parameter (-1..1). */
    private static float key(float s) { return s <= 0 ? -1 : -1 + 2 * ease(Math.min(1, s)); }

    /** A point of a path at k (-1..1): Catmull-Rom through its five keys. */
    private static float[] path(Move m, float k) { return path(PATHS[m.ordinal()], k); }
    private static float[] path(float[][] p, float k) {
        float f = (Math.max(-1, Math.min(1, k)) + 1) * 2;      // 0..4 over the keys
        int i = Math.min(3, (int) f);
        float t = f - i;
        float[] a = p[Math.max(0, i - 1)], b = p[i], c = p[i + 1], d = p[Math.min(4, i + 2)];
        float[] o = new float[6];
        for (int j = 0; j < 6; j++) {
            o[j] = 0.5f * ((2 * b[j]) + (-a[j] + c[j]) * t + (2 * a[j] - 5 * b[j] + 4 * c[j] - d[j]) * t * t + (-a[j] + 3 * b[j] - 3 * c[j] + d[j]) * t * t * t);
        }
        return o;
    }

    /**
     * How far the torso is turned (radians; + brings the right shoulder forward) at s through a move: wound away in the
     * wind-up, unwinding through the strike into the follow-through - the hips lead, the shoulders follow.
     */
    public static float twist(Move m, boolean offHand, float s) {
        float from, to;
        switch (m) {
            case LIGHT_R -> { from = -0.5f; to = 0.42f; }
            case LIGHT_L -> { from = 0.42f; to = -0.38f; }
            case HEAVY -> { from = -0.32f; to = 0.18f; }
            case THRUST, PUNCH -> { from = -0.38f; to = 0.3f; }
            case BASH -> { from = 0.3f; to = -0.2f; }
            default -> { from = 0; to = 0; }
        }
        if (offHand) { from = -from; to = -to; }
        float k = (key(s) + 1) / 2;
        return from + (to - from) * k;
    }

    /** The torso's forward lean (radians): a heavy blow rears back, then drives down through the target. */
    public static float lean(Move m, float s) {
        float k = (key(s) + 1) / 2;
        return switch (m) {
            case HEAVY -> -0.22f + 0.6f * k;
            case THRUST, PUNCH, BASH -> -0.08f + 0.3f * k;
            default -> 0.03f + 0.1f * (float) Math.sin(Math.PI * k);
        };
    }

    /** The striking arm's shoulder in the world, with the torso leaning and turned (about the hips) as the move has it. */
    public static float[] shoulder(Actor a, boolean offHand, float twist, float lean) {
        rpg.actor.Body b = a.plan();
        float lx = (offHand ? -1 : 1) * b.shoulderX(), up = b.shoulderY() - b.hipY();
        float ly = up * (float) Math.cos(lean), lz = -up * (float) Math.sin(lean);
        float c = (float) Math.cos(twist), sn = (float) Math.sin(twist);
        float tx = lx * c + lz * sn, tz = -lx * sn + lz * c;
        float rx = (float) Math.cos(a.yaw), rz = (float) -Math.sin(a.yaw), bx = (float) Math.sin(a.yaw), bz = (float) Math.cos(a.yaw);
        float px = rpg.actor.Body.PX * a.figureScale();
        return new float[]{a.x + (rx * tx + bx * tz) * px, a.y + (b.hipY() + ly) * px, a.z + (rz * tx + bz * tz) * px};
    }

    /** A path point (hand, blade) in the actor's frame to the world: mirrored for the off hand, tipped by the aim's pitch. */
    private static float[] toWorld(Actor a, float[] q, boolean offHand) {
        float side = offHand ? -1 : 1, k = a.figureScale();
        float hx = q[0] * side * k, hy = q[1] * k, hz = q[2] * k, dx = q[3] * side, dy = q[4], dz = q[5];
        // the aim's pitch tips the whole stroke about the shoulders' line
        float p = a.pitch, cp = (float) Math.cos(p), sp = (float) Math.sin(p);
        float hy2 = hy * cp + hz * sp, hz2 = -hy * sp + hz * cp, dy2 = dy * cp + dz * sp, dz2 = -dy * sp + dz * cp;
        float rx = (float) Math.cos(a.yaw), rz = (float) -Math.sin(a.yaw), fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw);
        float l = (float) Math.sqrt(dx * dx + dy2 * dy2 + dz2 * dz2);
        return new float[]{rx * hx + fx * hz2, hy2, rz * hx + fz * hz2, (rx * dx + fx * dz2) / l, dy2 / l, (rz * dx + fz * dz2) / l};
    }

    /** The gripping hand and the blade's direction at s through the move: {hand x, y, z, dir x, y, z}. */
    public static float[] grip(Actor a, Move m, float s) {
        float[] sh = shoulder(a, a.cs.offHand, twist(m, a.cs.offHand, s) * commit(a), lean(m, s) * leanK(a));
        float[] w = toWorld(a, styled(a, m, key(s)), a.cs.offHand);
        return new float[]{sh[0] + w[0], sh[1] + w[1], sh[2] + w[2], w[3], w[4], w[5]};
    }

    // ------------------------------------------------------------------ (0.3.1) the swing shaped by skill
    /*
     * (0.3.1, gamefixes: melee should show how good the fighter is) one ideal swing per move - the paths above are the
     * level-99 blow - and each fighter's own skills shape how near to it they come, every frame, for anyone who swings
     * (the player and people):
     *   Strength - commitment: how far the hips and shoulders wind and unwind, how far the weight goes into it, how far
     *              the blade is cocked and carried through. A weak fighter swings from the arm.
     *   Attack   - precision: a raw swing wavers off its line and comes late out of a hesitant wind-up; a trained one
     *              runs the line clean and snaps through the middle.
     *   Defense  - recovery: how quickly and tightly the weapon comes back to guard after the blow.
     * What is drawn is what strikes: the hit sweep reads these same paths.
     */
    /** A skill as a share of mastery (level 99 is the ideal, 1 the raw beginner). */
    public static float mastery(Actor a, Skill sk) { return a == null ? 1 : Math.max(0, Math.min(1, (a.skills.level(sk) - 1) / 98f)); }
    /** How far the trunk winds and unwinds (Strength): an arm swing at level 1, a full turn of the body at 99. */
    public static float commit(Actor a) { return 0.55f + 0.5f * mastery(a, Skill.STRENGTH); }
    /** How far the weight goes into the blow (Strength). */
    public static float leanK(Actor a) { return 0.5f + 0.55f * mastery(a, Skill.STRENGTH); }
    /** A path at k with the fighter's own cock, carry-through and line. */
    static float[] styled(Actor a, Move m, float k) {
        float str = mastery(a, Skill.STRENGTH), atk = mastery(a, Skill.ATTACK);
        // a weak fighter neither draws back so far nor follows through so far (the arc is shorter at both ends)
        float kk = k <= 0 ? k * (0.62f + 0.38f * str) : k * (0.7f + 0.3f * str);
        boolean both = twoHanded(a) && TWO_HAND[m.ordinal()] != null;
        float[] p = both ? path(TWO_HAND[m.ordinal()], kk) : path(m, kk);
        float[][] raw = NOVICE[m.ordinal()];
        if (idealLine) return p;
        if (raw != null && a != null && (!both || m == Move.HEAVY)) {
            float st = style(a);
            if (st < 0.999f) { float[] q = path(raw, kk); for (int j = 0; j < 6; j++) p[j] = q[j] + (p[j] - q[j]) * st; }
        }
        // a raw swing wavers: a slow wobble across and up the line, different every blow, gone at Attack 99
        float wob = 0.05f * (float) Math.pow(1 - atk, 1.4);
        if (wob > 1e-4f && a != null) {
            double ph = a.cs.lastAttack * 7.13 + a.id;
            p[0] += wob * (float) Math.sin(k * 4.6 + ph);
            p[1] += wob * 0.7f * (float) Math.cos(k * 3.3 + ph * 1.7);
            // and the edge does not quite stay true to the cut
            p[3] += wob * 2.2f * (float) Math.sin(k * 3.1 + ph * 0.6);
            p[4] += wob * 1.6f * (float) Math.cos(k * 2.7 + ph);
        }
        return p;
    }

    /**
     * (0.3.3, gamefixes: combat polish - a beginner's chop passed over a cat or a hen at the feet) while set, the paths
     * are the trained line, without the beginner's hack or the wobble: the sweep tries it for bodies only when the drawn
     * blade found none, so a clumsy blow still reaches what a trained one would (the blade's world contact is the drawn
     * one's alone).
     */
    private static boolean idealLine;

    /** A point on the blade: s through the swing (0..1; below 0 in the wind-up), u along the blade (0 hand .. 1 tip); then the shoulder. */
    public static float[] blade(Actor a, Move m, float s, float u, float reach) {
        float[] sh = shoulder(a, a.cs.offHand, twist(m, a.cs.offHand, s) * commit(a), lean(m, s) * leanK(a));
        float[] w = toWorld(a, styled(a, m, key(s)), a.cs.offHand);
        float dist = (0.06f + u * reach) * Math.max(1, a.figureScale());
        return new float[]{sh[0] + w[0] + w[3] * dist, sh[1] + w[1] + w[4] * dist, sh[2] + w[2] + w[5] * dist, sh[0], sh[1], sh[2]};
    }

    public static float reach(Actor a) {
        ItemDef w = a.cs.offHand ? a.off() : a.main();
        if (a.cs.move == Move.PUNCH) return 0.12f;   // measured from the hand: a fist, a shield's face
        if (a.cs.move == Move.BASH) return 0.25f;
        return w == null ? 0.12f : w.reach;
    }

    private void sweep(Actor a, float from, float to) {
        if (a instanceof rpg.animal.Animal an) { bite(an, from, to); return; }
        Move m = a.cs.move; float reach = reach(a);
        // (0.3.3) sampled finely enough that a beginner's chop - which turns the blade through a steep arc in the middle
        // of the stroke - cannot step over something small at the feet between two samples
        int steps = Math.max(6, Math.min(16, (int) Math.ceil((to - from) * 60)));
        for (int i = 1; i <= steps; i++) {
            float s = from + (to - from) * i / steps;
            float[] tip = blade(a, m, s, 1, reach), grip = grip(a, m, s);
            float dx = tip[0] - grip[0], dy = tip[1] - grip[1], dz = tip[2] - grip[2];
            float length = Math.max(0.001f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz)); dx /= length; dy /= length; dz /= length;
            // A low stroke may enter the floor after hitting a small animal. Resolve the exposed blade before that wall.
            // (an open door's leaf is no wall: the blade knocks it aside and carries on to whoever stands in the doorway)
            // (0.4.5, gamefixes: none of the furniture was destructible) a blade passes into a piece of furniture's own
            // cells to meet the piece's parts (Wreckage) - the invisible cell it stands on stopped every blow at its face
            Voxels.Hit wall = g.vox.ray(grip[0], grip[1], grip[2], dx, dy, dz, length, false, true, true);
            if (wall.hit && wall.door != null && wall.door.open && !wall.door.locked) {
                wall.door.knock(g, wall.x, wall.z, dx, dz);
                wall = g.vox.ray(grip[0], grip[1], grip[2], dx, dy, dz, length, false, false, true);
            }
            boolean hard = wall.hit && !Blocks.glass(wall.block) && !Blocks.isLeaves(wall.block);
            float limit = hard ? wall.dist : length;
            if (!g.vox.clear(tip[3], tip[4], tip[5], grip[0], grip[1], grip[2], false, true)) limit = 0;
            int struckBefore = a.cs.struck.size();
            if (limit > 0 && bodies(a, m, grip, dx, dy, dz, limit)) return;
            if (a.cs.struck.size() == struckBefore && style(a) < 0.999f) {
                // the trained line at the same moment, for bodies only, stopped by whatever solid stands in its way
                float[] itip, igrip;
                idealLine = true;
                try { itip = blade(a, m, s, 1, reach); igrip = grip(a, m, s); } finally { idealLine = false; }
                float ex = itip[0] - igrip[0], ey = itip[1] - igrip[1], ez = itip[2] - igrip[2];
                float il = Math.max(0.001f, (float) Math.sqrt(ex * ex + ey * ey + ez * ez)); ex /= il; ey /= il; ez /= il;
                Voxels.Hit iw = g.vox.ray(igrip[0], igrip[1], igrip[2], ex, ey, ez, il, false);
                // the floor is no bar to it: a low cut skims along it (strikeWorld), so only walls and the like stop it
                float ilimit = iw.hit && iw.ny <= 0 && !Blocks.glass(iw.block) && !Blocks.isLeaves(iw.block) ? iw.dist : il;
                if (g.vox.clear(itip[3], itip[4], itip[5], igrip[0], igrip[1], igrip[2], false) && bodies(a, m, igrip, ex, ey, ez, ilimit)) return;
            }
            if (wall.hit) strikeWorld(a, m, reach, s, tip, wall);
            if (a.cs.phase != Phase.ACTIVE) return;
        }
    }

    /** Bodies the blade's line meets within limit: each struck once a swing; true when the swing is over (stopped by a guard...). */
    private boolean bodies(Actor a, Move m, float[] grip, float dx, float dy, float dz, float limit) {
        for (Actor v : g.actors()) {
            if (v == a || !v.alive || a.cs.struck.contains(v.id) || (v.team != 0 && v.team == a.team && !hostileTo(a, v))) continue;
            float contact = HitVolumes.ray(g, v, grip[0], grip[1], grip[2], dx, dy, dz, limit, 0.06f);
            if (!Float.isFinite(contact)) continue;
            a.cs.struck.add(v.id); meleeContact(a, v, m, grip[0] + dx * contact, grip[1] + dy * contact, grip[2] + dz * contact);
            if (a.cs.phase != Phase.ACTIVE) return true;
        }
        // (gamefixes: bodies could not be struck or dismembered) the dead lying in the blade's line take the blow too
        if (g.gore != null) for (rpg.ai.Npc v : g.npcs) {
            if (v.alive || !v.loaded || v.ragdoll == 0 || v.corpse == 0 || a.cs.struck.contains(v.id)) continue;
            float contact = HitVolumes.ray(g, v, grip[0], grip[1], grip[2], dx, dy, dz, limit, 0.06f);
            if (!Float.isFinite(contact)) continue;
            a.cs.struck.add(v.id);
            ItemDef w = a.cs.offHand ? a.off() : a.main();
            boolean weapon = w != null && !w.natural && m != Move.PUNCH && m != Move.BASH;
            ItemDef.DamageType type = !weapon ? ItemDef.DamageType.BLUNT : m == Move.THRUST ? ItemDef.DamageType.PIERCE : w.damageType;
            float share = (weapon ? Math.max(0.08f, w.damage / CombatMath.HP_SCALE / 40f) : 0.05f) * (m == Move.HEAVY ? 1.6f : 1);
            float l = Math.max(1e-4f, (float) Math.hypot(dx, dz));
            g.gore.corpseHit(a, v, share, type, 0, grip[0] + dx * contact, grip[1] + dy * contact, grip[2] + dz * contact, dx / l, dz / l);
            if (weapon) { a.cs.hitstop = 0.06f; a.cs.phase = Phase.RECOVER; a.cs.t = 0; return true; }
        }
        // (0.3.8) a crate, a box, a barrel or a sign the blade's line meets: struck where it lands, once a swing; a blade
        // bites and stops in it, unless the blow burst it (then it carries on through what is left)
        if (g.breakables != null && !g.breakables.all.isEmpty()) {
            Object[] hit = g.breakables.ray(grip[0], grip[1], grip[2], dx, dy, dz, limit);
            if (hit != null && !a.cs.struck.contains(BREAKABLE_KEY - ((rpg.objects.Breakable) hit[0]).id)) {
                rpg.objects.Breakable b = (rpg.objects.Breakable) hit[0];
                a.cs.struck.add(BREAKABLE_KEY - b.id);
                ItemDef w = a.cs.offHand ? a.off() : a.main();
                boolean weapon = w != null && m != Move.PUNCH && m != Move.BASH;
                float potential = Math.max(weapon ? 2 : 1, physicalMax(a, Skill.STRENGTH, weapon ? w.strengthBonus : 0)) * CombatMath.moveDamage(m) / CombatMath.HP_SCALE;
                ItemDef.DamageType type = !weapon ? ItemDef.DamageType.BLUNT : m == Move.THRUST ? ItemDef.DamageType.PIERCE : w.damageType;
                g.breakables.strike(b, (int) hit[2], (int) hit[3], (int) hit[4], potential, dx, dy, dz, type, (m == Move.HEAVY ? 90 : 45) * (weapon ? 1 : 0.6f), a);
                if (!b.broken && weapon) { a.cs.hitstop = 0.06f; a.cs.phase = Phase.RECOVER; a.cs.t = 0; return true; }
            }
        }
        // (0.3.8) the furniture the blade's line meets: the part it lands on takes the blow, once a swing; a blade stops
        // in anything stout enough to stand it
        if (g.wreckage != null) {
            Object[] hit = g.wreckage.ray(grip[0], grip[1], grip[2], dx, dy, dz, limit);
            if (hit != null && !a.cs.struck.contains(FURNITURE_KEY - ((rpg.objects.Furniture) hit[0]).id)) {
                rpg.objects.Furniture fu = (rpg.objects.Furniture) hit[0];
                float t = (float) hit[1];
                a.cs.struck.add(FURNITURE_KEY - fu.id);
                ItemDef w = a.cs.offHand ? a.off() : a.main();
                boolean weapon = w != null && m != Move.PUNCH && m != Move.BASH;
                float potential = Math.max(weapon ? 2 : 1, physicalMax(a, Skill.STRENGTH, weapon ? w.strengthBonus : 0)) * CombatMath.moveDamage(m) / CombatMath.HP_SCALE;
                ItemDef.DamageType type = !weapon ? ItemDef.DamageType.BLUNT : m == Move.THRUST ? ItemDef.DamageType.PIERCE : w.damageType;
                g.wreckage.strike(fu, (int) hit[2], grip[0] + dx * t, grip[1] + dy * t, grip[2] + dz * t, potential, dx, dy, dz, type, a);
                if (fu.exists() && weapon && fu.kind.block != rpg.world.Blocks.AIR) { a.cs.hitstop = 0.06f; a.cs.phase = Phase.RECOVER; a.cs.t = 0; return true; }
            }
        }
        // (0.3.5) a fish the blade (or the fist) passes through in the water: struck as any creature is
        if (g.fishery != null && !g.fishery.live.isEmpty()) {
            float[] at = new float[3];
            rpg.fishing.Fish f = g.fishery.ray(grip[0], grip[1], grip[2], dx, dy, dz, limit, 0.05f, at);
            long key = FISH_KEY - (f == null ? 0 : f.id);
            if (f != null && !a.cs.struck.contains(key)) {
                a.cs.struck.add(key);
                ItemDef w = a.cs.offHand ? a.off() : a.main();
                boolean weapon = w != null && m != Move.PUNCH && m != Move.BASH;
                float potential = (float) Math.floor(Math.max(weapon ? 2 : 1, physicalMax(a, Skill.STRENGTH, weapon ? w.strengthBonus : 0)) * CombatMath.moveDamage(m));
                g.fishery.struck(a, f, potential, true, m == Move.PUNCH || w == null, null, at[0], at[1], at[2]);
            }
        }
        return false;
    }
    /** (0.3.8) The struck-list key of a breakable, and of a piece of furniture (kept apart from actors' and fish's). */
    private static final long BREAKABLE_KEY = -(1L << 44), FURNITURE_KEY = -(1L << 46);
    /** (0.3.5) The struck-list key of a fish (fish ids are their own; kept far below any actor's). */
    private static final long FISH_KEY = -(1L << 40);

    private void strikeWorld(Actor a, Move m, float reach, float s, float[] tip, Voxels.Hit h) {
        // a tool meeting what it works: an axe biting a tree (trunk or crown), a pickaxe striking the ore -
        // once a swing; the head bites and stops in wood or stone (in leaves it carries on through)
        if (!a.cs.gathered && g.objects != null) {
            rpg.objects.Node nd = g.objects.nodeAt(h.bx, h.by, h.bz);
            if (nd != null && nd.strike(g, a, h.x, h.y, h.z)) {
                a.cs.gathered = true;
                boolean leafy = h.block == Blocks.LEAVES || h.block == Blocks.OAK_LEAVES || h.block == Blocks.WILLOW_LEAVES || h.block == Blocks.PINE_LEAVES;
                if (!leafy) { a.cs.hitstop = 0.06f; a.cs.phase = Phase.RECOVER; a.cs.t = 0; return; }
            }
        }
        if (Blocks.glass(h.block) && g.glass != null) {
            // glass does not turn a blade: it breaks, and the blow carries on through
            float[] d0 = blade(a, m, Math.max(0, s - 0.1f), 1, reach);
            g.glass.shatter(h.bx, h.by, h.bz, h.x, h.y, h.z, tip[0] - d0[0], tip[1] - d0[1], tip[2] - d0[2], m == Move.HEAVY ? 1.4f : 1f, a);
            log(String.format("%s's %s broke the pane at (%d, %d, %d)", a.name, m, h.bx, h.by, h.bz));
        } else if (h.ny > 0 && m != Move.HEAVY && m != Move.THRUST && !Blocks.isLeaves(h.block)) {
            // a cut swung low at something small at the feet (a cat, a hen) meets the ground at a glancing angle: it
            // scrapes and skims on along it rather than stopping dead, so it still crosses what it was aimed at
            // (gamefixes: the forehand reached the floor just short of a cat below the attacker and ended there)
            if (!a.cs.grazed) {
                a.cs.grazed = true;
                if (g.fx != null) g.fx.puff(h.x, h.y, h.z);
                if (g.sfx != null) g.sfx.play("block", h.x, h.y, h.z, 0.25f);
            }
        } else if (h.block != Blocks.LEAVES && h.block != Blocks.OAK_LEAVES && h.block != Blocks.WILLOW_LEAVES && h.block != Blocks.PINE_LEAVES) {
            deflections++;
            if (g.fx != null) g.fx.sparks(h.x, h.y, h.z, 10);
            if (g.sfx != null) g.sfx.play("block", h.x, h.y, h.z, 0.5f);
            a.cs.hitstop = 0.08f;
            a.cs.phase = Phase.RECOVER; a.cs.t = 0;
            log(String.format("%s's %s deflected by block %d at (%d, %d, %d), s=%.2f", a.name, m, h.block, h.bx, h.by, h.bz, s));
            return;
        }
    }

    /**
     * An animal's strike: its mouth (or forefeet, or hooves) lunges forward from its chest along its heading through the
     * active window, and whatever hitbox it passes through is struck - the same contact, damage, guarding and stagger
     * rules a blade meets, with the species' own weapon in place of an item.
     */
    private void bite(rpg.animal.Animal an, float from, float to) {
        var sp = an.species;
        float fx = (float) -Math.sin(an.yaw), fz = (float) -Math.cos(an.yaw);
        float body = an.radius * 1.4f, reach = sp.reach * an.scale();
        // a pounce: a strike made on the run carries the body on through it (half a metre and more at a gallop)
        reach += Math.min(1.2f, (float) Math.hypot(an.vx, an.vz) * 0.22f);
        float hy = an.y + an.height * (sp.weapon.equals("kick") || sp.weapon.equals("swipe") ? 0.55f : 0.62f);
        for (int i = 1; i <= 4; i++) {
            float s = from + (to - from) * i / 4;
            float k = body + reach * ease(s);
            float px = an.x + fx * k, pz = an.z + fz * k;
            for (Actor v : g.actors()) {
                if (v == an || !v.alive || an.cs.struck.contains(v.id) || (v.team == an.team && !hostileTo(an, v))) continue;
                // the jaws (or hooves) close on whatever is within their span of the strike point: a sphere, not a blade's edge
                float ddx = px - v.x, ddz = pz - v.z, span = v.radius + 0.22f + an.radius * 0.3f;
                if (ddx * ddx + ddz * ddz > span * span || hy < v.y - 0.35f || hy > v.y + v.height + 0.45f) continue;
                an.cs.struck.add(v.id);
                boolean behind = behind(v, an);
                float potential = physicalMax(an, Skill.STRENGTH, sp.damage * an.scale());
                float impact = CombatMath.impact(sp.impact * an.scale(), an.skills.level(Skill.STRENGTH), 1);
                resolve(an, v, potential, impact, sp.damageType, null, px, hy, pz, sp.weapon, behind);
                if (an.cs.phase != Phase.ACTIVE) return;
            }
        }
    }

    /** Whether two actors on one team may still fight (a guard arresting a resisting townsperson). */
    private boolean hostileTo(Actor a, Actor v) { return g.ai != null && g.ai.hostile(a, v); }
    /** On the same side and not at odds: a shot that strikes them is a stray, not an attack. */
    private boolean friendly(Actor a, Actor v) { return v.team != 0 && v.team == a.team && !hostileTo(a, v); }

    /**
     * The first body other than the shooter and the target standing in the line from the shooter's eye to the target's
     * chest (within a body's breadth of it), or null when the line is clear: what an archer looks past before loosing.
     */
    public Actor inLineOfFire(Actor shooter, Actor target) {
        float ox = shooter.x, oy = shooter.eyeY(), oz = shooter.z, dx = target.x - ox, dy = target.chestY() - oy, dz = target.z - oz;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.5f) return null;
        dx /= len; dy /= len; dz /= len;
        Actor best = null; float nearest = len;
        for (Actor v : g.actors()) {
            if (v == shooter || v == target || !v.alive || v instanceof rpg.ai.Npc npc && !npc.loaded) continue;
            float distance = HitVolumes.ray(g, v, ox, oy, oz, dx, dy, dz, nearest, 0.2f);
            if (distance < nearest) { nearest = distance; best = v; }
        }
        return best;
    }

    private void meleeContact(Actor a, Actor v, Move m, float px, float py, float pz) {
        ItemDef w = a.cs.offHand ? a.off() : a.main();
        boolean weapon = w != null && m != Move.PUNCH && m != Move.BASH;
        float impactBase = weapon ? w.impact : m == Move.BASH ? 26 : 6;
        DamageType type = weapon ? w.damageType : DamageType.BLUNT;
        boolean behind = behind(v, a);
        // Strength makes the damage of a landed blow (with the weapon's Strength bonus); Attack does not
        float maximum = physicalMax(a, Skill.STRENGTH, weapon ? w.strengthBonus : 0);
        if (weapon) maximum = Math.max(2, maximum);
        float potential = (float) Math.floor(maximum * CombatMath.moveDamage(m));
        if (m == Move.HEAVY && (a.sneaking || a.crouched) && v instanceof rpg.ai.Npc target && !g.ai.canSee(target, a)
                && (target.aware.get(a.id) == null || target.aware.get(a.id).level < rpg.ai.Stealth.ALERT)) potential = (float)Math.floor(potential * 1.5f);
        MeleeStyle style = weapon ? MeleeStyle.of(w) : null;
        if (style != null && m == Move.HEAVY) impactBase *= style.impact();
        float impact = CombatMath.impact(impactBase, a.skills.level(Skill.STRENGTH), CombatMath.moveImpact(m));
        float hp0 = v.hp;
        resolve(a, v, potential, impact, type, null, px, py, pz, String.valueOf(m), behind);
        if (style != null && v.hp < hp0) landed(a, w, style, m, px, py, pz);
    }

    /** Weapons broken on a blow (a pool cue snapping), for the checks. */
    public long snapped;

    /** A styled weapon's blow has landed: its own sound on top of the body's, and a fragile one may break. */
    private void landed(Actor a, ItemDef w, MeleeStyle style, Move m, float px, float py, float pz) {
        if (g.sfx != null && style.layer() != null) g.sfx.play(style.layer(), px, py, pz, m == Move.HEAVY ? 0.75f : 0.55f, style.layerPitch(), 24);
        if (m != Move.HEAVY || style.snap() <= 0 || g.roll(a.id, g.state.tick * 31 + 7) >= style.snap()) return;
        var held = a.eq.get(rpg.item.ItemDef.Slot.MAIN);
        if (held == null || held.def != w) return;
        a.eq.set(rpg.item.ItemDef.Slot.MAIN, null);
        g.state.burn(w, 1);
        snapped++;
        if (g.fx != null) g.fx.chips(px, py, pz, 10);
        if (g.sfx != null) g.sfx.play("wood.heavy", px, py, pz, 0.8f, 1.25f, 24);
        if (a == g.player) g.chat.add("The " + w.name.toLowerCase() + " snaps in two.", Chat.Kind.WARN);
        g.state.commit("ItemBroken", a.id, 0, rpg.world.Places.jurisdiction(a.x, a.z), 0, w.name + " broke on a blow");
    }

    private static boolean behind(Actor v, Actor a) {
        float fx = (float) -Math.sin(v.yaw), fz = (float) -Math.cos(v.yaw), dx = a.x - v.x, dz = a.z - v.z, l = (float) Math.hypot(dx, dz);
        return l > 1e-3f && (fx * dx + fz * dz) / l < -0.5f;
    }

    private static boolean vn(Actor v) { return v instanceof rpg.ai.Npc; }
    /** Contact made: guard and parry, mitigation, HP damage, impact and stagger, feedback, XP, events. */
    public void resolve(Actor a, Actor v, float potential, float impact, DamageType type, Projectile proj, float px, float py, float pz, String how, boolean behind) {
        if (!a.alive) { environmentalDamage(v, Math.max(0, Math.round(potential)), how); return; }
        if (a instanceof rpg.ai.Npc && g.law.shielded(v)) return;
        g.law.custodyViolence(a);
        contacts++;
        if (v.cs.iframes > 0) {
            dodged++;
            if (g.fx != null) floater("Dodged", v.x, v.y + v.height + 0.3f, v.z, 0xFFB0E0FF);
            log(String.format("%s -> %s %s: DODGED (i-frames)", a.name, v.name, how));
            return;
        }
        boolean melee = proj == null;
        ItemDef guardItem = v.off() != null && v.off().family == Family.SHIELD ? v.off() : melee && v.main() != null && v.main().guard > 0 ? v.main() : null;
        float fx = (float) -Math.sin(v.yaw), fz = (float) -Math.cos(v.yaw), tx = a.x - v.x, tz = a.z - v.z, tl = Math.max(1e-3f, (float) Math.hypot(tx, tz));
        boolean facing = (fx * tx + fz * tz) / tl > 0.35f;
        boolean bare = v.main() == null && v.off() == null && !(v instanceof rpg.animal.Animal);
        boolean guarding = v.cs.blocking && facing && (guardItem != null || bare && melee);
        g.noise(a, v.x, v.y, v.z, g.cfg.combatNoise, 0.8f);
        g.ai.onAttacked(v, a);
        if (v instanceof rpg.animal.Animal an && g.animals != null) g.animals.onHurt(an, a);
        if (guarding && !bare && melee && g.time - v.cs.blockStart <= CombatMath.parryWindow(g.cfg.parryWindow, v.skills.level(Skill.DEFENSE)) / v.drug(dark.life.Habits.Stat.REACTION)) {
            parried++;
            a.cs.cancel();
            a.cs.staggered = 0.9f;
            a.cs.hitstop = 0.1f;
            if (g.fx != null) { g.fx.sparks(px, py, pz, 24); floater("Parry!", v.x, v.y + v.height + 0.3f, v.z, 0xFFFFE070); }
            if (g.sfx != null) g.sfx.play(rpg.audio.Sfx.blockOf(guardItem).equals("block") ? "parry" : rpg.audio.Sfx.blockOf(guardItem), px, py, pz, 0.9f);
            var ev = g.state.commit("Parry", v.id, a.id, null, 0, how);

            log(String.format("%s -> %s %s: PARRIED within %.2fs; attacker staggered", a.name, v.name, how, g.time - v.cs.blockStart));
            return;
        }
        float protection, mit, dmg;
        if (damageModel != null) {
            // a game's own damage model (DarkProject: where the hit landed, what struck it, armour where it covers - no levels, no rolls)
            dmg = Math.max(0, damageModel.damage(a, v, potential, type, proj, px, py, pz));
            protection = 0; mit = 0;
        } else {
            protection = CombatMath.protection(v.skills.level(Skill.DEFENSE), v.eq.armor());
            int maximum = CombatMath.armoredMax((int) Math.floor(Math.max(0, potential)), v.skills.level(Skill.DEFENSE), v.eq.armor());
            mit = potential <= 0 ? 0 : 1 - maximum / potential;
            // Roll once per contact after a successful parry has already returned. Defenses may still reduce it to zero.
            dmg = CombatMath.roll(maximum, a == g.player, damageRandom);
        }
        // Chris: Simon, off his face and he feels a third less of it. He finds out later
        dmg *= v.drug(dark.life.Habits.Stat.HURT); impact *= v.drug(dark.life.Habits.Stat.STAGGER);
        float blockedPart = 0;
        if (guarding) {
            // the guard stops its share - a better defender behind better armour stops more, and tires less doing it
            float share = Math.min(0.97f, (bare ? Math.min(0.5f, (type == DamageType.BLUNT ? 0.25f : 0.1f) + v.skills.level(Skill.DEFENSE) * 0.002f) : CombatMath.guardShare(guardItem.guard, v.skills.level(Skill.DEFENSE), v.eq.armor())));
            blockedPart = dmg * share;
            dmg -= blockedPart;
            float cost = (blockedPart * g.cfg.staminaBlockPerDamage * 3 / CombatMath.HP_SCALE * 0.1f + impact * 0.15f) * (1 - Math.min(0.4f, v.skills.level(Skill.DEFENSE) * 0.004f));
            impact *= 1 - share;
            if (v.stamina < cost) {
                v.stamina = 0; v.cs.blocking = false; v.cs.staggered = 0.8f;
                if (g.fx != null) floater("Guard broken!", v.x, v.y + v.height + 0.3f, v.z, 0xFFFF8040);
            } else v.stamina -= cost;
            v.cs.regenDelay = 0.8f;
            blocked++;
            if (g.sfx != null) g.sfx.play(bare ? "hit" : rpg.audio.Sfx.blockOf(guardItem), px, py, pz, 0.7f);
            if (g.fx != null && !bare) g.fx.sparks(px, py, pz, 12);
        }
        // Do not impose a minimum after a performed guard or protection: a fully stopped hit can deal zero.
        int dealt = damageModel != null ? (dmg <= 0 ? 0 : (int) Math.ceil(dmg - 1e-4f)) : Math.max(0, Math.round(dmg));
        if (!v.dummy) dealt = Math.min(dealt, (int) Math.ceil(v.hp));
        // the console's god (nothing hurts) and buddha (hurt, never below 1 HP)
        if (v == g.player && g.ui != null && g.ui.console.god) { dealt = 0; impact = 0; }
        if (v == g.player && g.ui != null && g.ui.console.immortal) dealt = Math.min(dealt, Math.max(0, (int) Math.ceil(v.hp) - 1));
        // (dark.ai.PoliceArms) an officer's baton or hands on someone who is no lethal threat subdue, never kill:
        // the blow that would finish them leaves them on their feet at the end of their strength, for the cuffs
        // (gamefixes: a street fistfight ended in a death) bare fists between townsfolk beat someone down, they do not beat
        // them to death: the brawl is over when one of them cannot get up. A rampaging berserker is the exception.
        // (dark.life.Consciousness) so the blow that would finish someone with bare hands - or a clean one to the head of
        // someone already hurt - knocks them out instead: anyone's fists (the player's too), never a berserker's. A body
        // already out cold is not knocked out again: blows on it go through.
        boolean fists = proj == null && type == DamageType.BLUNT && !(a instanceof rpg.ai.Npc brawler && brawler.berserk) && (a.main() == null || !a.inHand(g.time));
        boolean knockout = fists && g.city != null && g.city.consciousness.wouldKnockOut(a, v, damageModel != null ? Math.max(dmg, 0) : dealt, (py - v.y) / Math.max(0.3f, v.height) > 0.8f);
        // the next punch of a combo used to land on somebody already out cold and kill them. residents aren't out to murder
        // anyone over a shove. the player can still be that much of a bastard
        boolean alreadyOut = fists && a instanceof rpg.ai.Npc && g.city != null && g.city.consciousness.unconscious(v);
        if (knockout || alreadyOut || proj == null && type == DamageType.BLUNT && a instanceof rpg.ai.Npc officer && officer.watch() && !g.city.policeArms.lethal(v)) {
            dealt = Math.min(dealt, Math.max(0, (int) Math.ceil(v.hp) - 1));
            dmg = Math.min(dmg, Math.max(0, v.hp - 1));
        }
        if (dealt > 0 && g.city != null && g.city.story != null && g.city.story.proof(v, a, proj != null ? 0 : 4)) { }   // Hoodie: a mission said he doesn't feel it
        else if (damageModel != null && dealt > 0 && !(v == g.player && g.ui != null && (g.ui.console.god || g.ui.console.immortal))) v.hp -= Math.min(dmg, Math.max(0, v.hp));   // fractional: small pellets add up exactly
        else v.hp -= dealt;
        // the wound shows on the body: cuts and stabs
        if(dealt>0 && (type==DamageType.SLASH || type==DamageType.PIERCE && (proj==null || v instanceof rpg.animal.Animal)))v.injuries.cut(v,px,py,pz,dealt);
        v.cs.lastHurt = g.time;
        v.cs.lastAttacker = a.id;
        a.cs.lastStruck = v.id; a.cs.lastStruckAt = g.time;
        if (dealt > 0) { v.cs.lastDamageType = type; v.cs.lastRanged = proj != null; }
        // (0.4.0) the blow as the body will answer it: driven from the striker (or along the shot), how hard, and where
        {
            float dx = v.x - (proj != null ? px - proj.vx * 0.05f : a.x), dz = v.z - (proj != null ? pz - proj.vz * 0.05f : a.z);
            if (proj != null) { float pl = (float) Math.hypot(proj.vx, proj.vz); if (pl > 0.5f) { dx = proj.vx; dz = proj.vz; } }
            float l = (float) Math.max(1e-3, Math.hypot(dx, dz));
            v.cs.hitDirX = dx / l; v.cs.hitDirZ = dz / l;
            v.cs.hitForce = Math.max(0.15f, Math.min(1, dealt / Math.max(1f, v.maxHp() * 0.25f) * 0.7f + impact * 0.004f));
            float rel = (py - v.y) / Math.max(0.3f, v.height);
            v.cs.hitPart = rel > 0.82f ? 2 : rel < 0.42f ? 0 : 1;
            v.cs.hitAt = g.time;
        }
        v.cs.attackerKnown = g.ai.knowsStriker(v, a, proj != null);
        v.cs.flash = 1;
        // impact against Stability, a channel of its own
        float stab = CombatMath.stability(v.skills.level(Skill.DEFENSE), v.skills.level(Skill.STRENGTH), v.eq.armor(), v.cs.stabilityBonus);
        boolean stagger = impact > stab && v.cs.staggered <= 0;
        if (stagger) {
            staggers++;
            v.cs.cancel();
            v.cs.blocking = false;
            v.cs.staggered = 0.55f;
            v.cs.stabilityBonus += CombatMath.staggerResistance(stab);
            g.interact.cancel(v, "staggered");
        }
        a.cs.hitstop = dealt > 0 ? 0.045f : 0.03f;
        v.cs.hitstop = dealt > 0 ? 0.07f : 0.03f;
        if (v == g.player && g.fx != null) g.fx.shake = Math.min(1, g.fx.shake + 0.25f + dealt * 0.01f);
        if (a == g.player && g.fx != null) g.fx.shake = Math.min(1, g.fx.shake + 0.08f);
        if (g.fx != null) {
            if (dealt > 0) g.fx.blood(px, py, pz, -tx / tl, -tz / tl);
            floater(dealt > 0 ? String.valueOf(dealt) : guarding ? "Blocked" : "0", v.x, v.y + v.height + 0.2f, v.z, dealt > 0 ? (v == g.player ? 0xFFFF4040 : 0xFFFFFFFF) : 0xFF80C0FF);
            if (stagger) floater("Staggered", v.x, v.y + v.height + 0.6f, v.z, 0xFFFFC040);
        }
        if (g.sfx != null && dealt > 0) {
            boolean heavy = potential > 30 * CombatMath.HP_SCALE;
            ItemDef weapon = a.cs.offHand ? a.off() : a.main();
            boolean fist = weapon == null || weapon.family == Family.SHIELD || weapon.natural && type == DamageType.BLUNT;
            // a round into a body is its own sound: the wet slap of flesh taking it, or plate stopping it - not an arrow, not a punch
            String key = bullet(proj) ? (v.eq.armor() > 20 ? "impact.metal" : "impact.flesh")
                    : proj != null && proj.ammo != null ? (v.eq.armor() > 20 ? "arrow.metal" : "arrow.flesh") : proj != null ? "hit" : rpg.audio.Sfx.hitOf(type, fist, heavy);
            g.sfx.play(key, px, py, pz, heavy ? 0.9f : 0.75f);
            // a heavy blow is felt as well as heard: the body's thump under the cut
            if (heavy && !fist && proj == null) g.sfx.play("heavyhit", px, py, pz, 0.45f);
        }
        if (g.sfx != null && dealt > 0 && v.hp > 0 && !v.dummy && !(v instanceof rpg.animal.Animal)) g.sfx.hurtCry(v, g.time);
        String detail = String.format("%s -> %s %s%s: potential %.1f, protection %.0f (%.0f%% mit %s)%s, dealt %d; impact %.1f vs stability %.1f%s; stamina %.0f",
                a.name, v.name, how, behind ? " (from behind)" : "", potential, protection, mit * 100, type,
                guarding ? String.format(", guarded %.1f", blockedPart) : "", dealt, impact, stab, stagger ? " -> STAGGER" : "", v.stamina);
        if (a == g.player && a != v && dealt > 0) lastPlayerHit = g.time;
        var ev = g.state.commit("ActorHit", a.id, v.id, rpg.world.Places.jurisdiction(v.x, v.z), 0, detail);
        if (g.law != null) g.law.onHit(a, v, ev.id());
        // the wound itself: blood, stains, and a part taken off by a heavy enough cut (Gore)
        if (g.gore != null && dealt > 0) {
            boolean deadly = v.hp <= 0 && !v.dummy && !(g.law != null && a instanceof rpg.ai.Npc ln && (ln.role == rpg.ai.Npc.Role.GUARD || ln.role == rpg.ai.Npc.Role.OFFICER) && g.law.bounty(v.id, ln.homeJurisdiction) > 0);
            g.gore.tear = proj == null ? 0 : proj.tear;
            g.gore.onHit(a, v, dealt, dmg, type, px, py, pz, -tx / tl, -tz / tl, deadly);
            g.gore.tear = 0;
        }
        // a blow that knocks a person off balance (or lands on one already reeling) moves the body itself: Sydney takes it,
        // by the blow's momentum - how far past their Stability it struck, or a fraction of it on someone already reeling
        // a bullet isn't a shove: a round that clips an arm makes them flinch and carry on, only one that really tears into
        // them (a fifth of what they've got, near enough: buckshot close, a magnum, a rifle in the chest) knocks them about
        boolean wounding = proj == null || vn(v) && dealt >= v.maxHp() * 0.18f;
        if (proj != null && !wounding && v instanceof rpg.ai.Npc fl && fl.alive && dealt > 0) fl.startleK = Math.max(fl.startleK, 0.55f);
        if (v instanceof rpg.ai.Npc vn && vn.alive && v.hp > 0 && g.reactions != null && ((proj != null ? wounding : stagger) || vn.reacting) && !guarding) {
            // (0.3.3, gamefixes: combat reactions need more polish) a blow just past someone's footing is a stumble they
            // catch with a step or two - a light cut that drew a drop of blood was flooring people for a second and a half;
            // only a blow well past it (half again their Stability and more) carries the momentum to put them down
            float over = Math.max(0, impact - stab * 0.6f), ratio = impact / Math.max(1f, stab);
            float J = Math.max(12f, Math.min(170f, 12f + over * (ratio < 1.5f ? 0.75f : 1.45f)));
            MeleeStyle shoved = proj == null ? MeleeStyle.of(a.cs.offHand ? a.off() : a.main()) : null;
            if (shoved != null) J = Math.min(220f, J * shoved.shove());
            // a round: thrown by how bad the wound is - a stagger off a chest hit, a real spin off a load of buckshot
            if (proj != null) J = 40f + 110f * Math.min(1f, dealt / Math.max(1f, v.maxHp()) * 2.5f);
            // Jon: a bullet in the leg doesn't throw anybody. It takes the leg away and he does the rest himself
            if (proj != null && type == ItemDef.DamageType.PIERCE && g.gore != null && g.gore.partAt(v, px, py, pz) instanceof Gore.Part leg && (leg == Gore.Part.LEG_L || leg == Gore.Part.LEG_R)) J = 16f;
            if (proj != null && proj.pellet != null) {
                Pellet p = proj.pellet;
                g.reactions.struck(vn, p.dx, p.dy, p.dz, p.impulse, 0, px, py, pz);
            } else g.reactions.struck(vn, -tx / tl, 0.12f, -tz / tl, J, J * 0.3f, px, py, pz);
        }
        // an animal struck: the blow is remembered (a killing one throws the body), and a heavy one fells a big beast
        if (v instanceof rpg.animal.Animal an && g.animals != null && dealt > 0) g.animals.struck(an, -tx / tl, -tz / tl, impact, stagger && v.hp > 0);
        // (dark.law.K9) a police dog struck by the one it holds (or anyone) can be knocked off
        if (v instanceof rpg.animal.Animal dog && g.city != null && v.alive) g.city.k9.struck(dog, a, impact);
        if (knockout && v.alive && v.hp > 0 && v instanceof rpg.ai.Npc out) g.city.consciousness.knockOut(out, a, Math.min(1, impact * 0.01f + dealt / Math.max(1f, v.maxHp())), -tx / tl, -tz / tl);
        if (v.hp <= 0 && !v.dummy) kill(a, v, ev.id(), proj == null ? null : proj.pellet);
    }

    /** Kills outright, with no blow struck (the console's kill, a fall into the void): nobody is to blame. */
    public void bleedOutNow(Actor v) {
        if (!v.alive || v.dummy) return;
        var ev = g.state.commit("Died", v.id, v.id, rpg.world.Places.jurisdiction(v.x, v.z), 0, v.name);
        v.hp = 0;
        kill(v, v, ev.id(), Pellet.NONE);
    }

    /** Someone bled to death: whoever opened the wound killed them (else the last to strike them). */
    public void bleedOut(Actor v) { bleedOut(v, 0); }
    public void bleedOut(Actor v, long woundedBy) {
        if (!v.alive) return;
        long by = woundedBy != 0 && woundedBy != v.id ? woundedBy : v.cs.lastAttacker;
        Actor killer = by != 0 ? g.actor(by) : null;
        var ev = g.state.commit("BledOut", killer == null ? 0 : killer.id, v.id, rpg.world.Places.jurisdiction(v.x, v.z), 0, v.name);
        kill(killer == null ? v : killer, v, ev.id(), Pellet.NONE);
    }

    /** Environmental harm commits once without an attack roll, fabricated attacker or combat XP. */
    public void environmentalDamage(Actor victim, int amount, String reason) {
        if (!victim.alive || amount <= 0 || victim.dummy || g.law.inCustody(victim)) return;
        if (victim == g.player && g.ui != null && g.ui.console.god) return;
        int damage = Math.min(amount, (int) Math.ceil(victim.hp)); victim.hp -= damage; victim.cs.lastHurt = g.time; victim.cs.flash = 1;
        var event = g.state.commit("EnvironmentalDamage", 0, victim.id, rpg.world.Places.jurisdiction(victim.x, victim.z), 0, reason + ": " + damage);
        if (g.sfx != null && victim.hp > 0 && !(victim instanceof rpg.animal.Animal)) g.sfx.hurtCry(victim, g.time);
        if (victim.hp <= 0) kill(null, victim, event.id());
    }

    private void kill(Actor killer, Actor v, long cause) { kill(killer, v, cause, null); }
    private void kill(Actor killer, Actor v, long cause, Pellet pellet) {
        if (killer == g.player && v != g.player) lastPlayerKill = g.time;
        v.alive = false;
        shedLodged(v, Integer.MAX_VALUE);
        if (g.chemistry != null) g.chemistry.retire(v);
        for (Projectile shot : projectiles) if (shot.owner == v && !shot.done) { dropArrow(shot); shot.done = true; }
        if (g.gore != null) for (var wound : g.gore.wounds.values()) if (wound.by == v.id) wound.by = 0;
        for (Actor other : g.actors()) if (other.cs.lastAttacker == v.id) other.cs.lastAttacker = 0;
        v.hp = 0;
        v.cs.cancel();
        if (v != g.player) dropHeld(v);
        kills++;
        var ev = g.state.commit("ActorKilled", killer == null ? 0 : killer.id, v.id, rpg.world.Places.jurisdiction(v.x, v.z), cause, v.name + " killed by " + (killer == null ? "the environment" : killer.name));
        // a person's last cry, on the voice bus, from their own throat's bank (there was never a plain "death" bank, so no
        // human - the player included - made a sound when they died); a creature's cry is its species' (Animals)
        if (g.sfx != null && !(v instanceof rpg.animal.Animal)) g.sfx.deathCry(v);
        g.onKilled(v, killer, ev.id(), pellet);
    }

    /**
     * (gamefixes) the dead let go: what was in their hands - the weapon, the shield or a second blade - falls from where
     * the hands were, a loose thing tumbling to the ground, not kept in the corpse's grip nor its pack. A creature's own
     * teeth and claws are no item and stay. (The player's own go with them to the grave, as before.)
     */
    private void dropHeld(Actor v) {
        if (g.objects == null) return;
        boolean fresh = g.time - v.handAt < 0.5;
        float yaw = v.yaw;
        int k = 0;
        for (ItemDef.Slot slot : new ItemDef.Slot[]{ItemDef.Slot.MAIN, ItemDef.Slot.OFF}) {
            ItemStack held = v.eq.get(slot);
            if (held == null || held.def.natural) continue;
            v.eq.set(slot, null);
            float side = slot == ItemDef.Slot.MAIN ? 1 : -1;
            float rx = (float) Math.cos(yaw) * side * 0.3f, rz = (float) -Math.sin(yaw) * side * 0.3f;
            float x = fresh && slot == ItemDef.Slot.MAIN ? v.hand[0] : v.x + rx, y = fresh && slot == ItemDef.Slot.MAIN ? v.hand[1] : v.chestY(), z = fresh && slot == ItemDef.Slot.MAIN ? v.hand[2] : v.z + rz;
            double r = g.roll(v.id, 71 + k++);
            float[] dir = {(float) Math.cos(yaw + r * 2) * 0.6f, 0.75f, (float) -Math.sin(yaw + r * 2) * 0.6f};
            float vx = v.vx * 0.6f + rx * 2.5f, vz = v.vz * 0.6f + rz * 2.5f;
            if (held.def.family == Family.SHIELD) g.objects.drop(held, x, Math.max(v.y + 0.05f, g.vox.groundY(x, v.y + 1, z) + 0.05f), z);
            else g.objects.dropLong(held, x, y, z, dir, false, vx, 0.6f, vz);
        }
    }

    // ------------------------------------------------------------------ projectiles
    private void updateProjectiles(float dt) {
        if(projectiles.isEmpty())return;
        projectileTargets.clear();projectileTargets.addAll(g.actors());
        for(var dead:g.npcs)if(!dead.alive && dead.loaded && dead.ragdoll!=0 && dead.corpse!=0)projectileTargets.add(dead);
        for (Iterator<Projectile> it = projectiles.iterator(); it.hasNext(); ) {
            Projectile p = it.next();
            p.life -= dt;
            if (p.life <= 0 || p.done) { if (!p.done) dropArrow(p); releasePhysical(p); it.remove(); continue; }
            if (p.ammo != null && (p.ammo.def.family == Family.ARROW || p.ammo.def.family == Family.BOLT)) {
                if (p.rigid == 0) physicalArrow(p);
                var body = g.lastRigids.body(p.rigid);
                if (body != null) {
                    p.vx=body.vx; p.vy=body.vy; p.vz=body.vz;
                    sweep(p, body.x, body.y, body.z, dt);
                }
            } else {
                int sub = 4;
                for (int i = 0; i < sub && !p.done; i++) step(p, dt / sub);
            }

            if (!p.done && !p.heardPass && p.ammo != null && p.owner != g.player) {
                float dx = g.player.x - p.x, dy = g.player.eyeY() - p.y, dz = g.player.z - p.z;
                if (dx * dx + dy * dy + dz * dz < 16 && g.vox.sight(p.x, p.y, p.z, g.player.x, g.player.eyeY(), g.player.z)) {
                    p.heardPass = true;
                    if (g.sfx != null) g.sfx.play("arrow.fly", p.x, p.y, p.z, 0.26f, 1.4f, 10);
                }
            }
            if (p.done) { releasePhysical(p); it.remove(); }
        }
    }

    /** Impulsis owns flight. Gameplay sweeps consecutive native positions for exact world/posed-body contacts. */
    private void physicalArrow(Projectile p) {
        p.rigid = g.game.reserve(astratto.bridge.AstrattoNative.KIND_RIGID);
        int flags = astratto.bridge.AstrattoNative.RIGID_BULLET | astratto.bridge.AstrattoNative.RIGID_NO_SLEEP
                | astratto.bridge.AstrattoNative.RIGID_NO_WORLD | astratto.bridge.AstrattoNative.RIGID_NO_MOVERS;
        g.game.commands().rigidCreate(p.rigid, astratto.bridge.AstrattoNative.SHAPE_SPHERE, flags,
                0.018f,0,0,0.025f,p.x,p.y,p.z,1,0,0,0,p.vx,p.vy,p.vz,0,0,0,0.2f,0,
                0.00001f,0.00001f,p.gravity/22f,1<<29,1<<29,0,null);
    }
    private void releasePhysical(Projectile p) {
        if (p.rigid != 0) { g.game.commands().release(p.rigid); p.rigid=0; }
    }



    private void step(Projectile p, float dt) {
        if (p.target!=0) {
            Actor target=g.actor(p.target);
            if(target!=null && target.alive && p.homing>0 && g.vox.sight(p.x,p.y,p.z,target.x,Math.max(target.y+0.35f,Math.min(target.y+target.height-0.08f,p.y)),target.z)) {
                // (0.3.1) toward where the mark will be when it gets there, turning no faster than its lock allows.
                // (0.3.9) the lock steers the heading, round toward the mark; up and down it only brings a shot that
                // would pass over or under back onto the body - a head shot stays a head shot (the old lock pulled every
                // shot to the chest, so a bolt put through the head landed in the hip)
                float speed=(float)Math.sqrt(p.vx*p.vx+p.vy*p.vy+p.vz*p.vz), hs=(float)Math.hypot(p.vx,p.vz);
                float hx=target.x-p.x,hz=target.z-p.z,hd=(float)Math.hypot(hx,hz);
                float lead=hs>0.1f?hd/hs:0;
                hx+=target.vx*lead; hz+=target.vz*lead; hd=(float)Math.hypot(hx,hz);
                if(hd>0.1f && hs>0.1f) {
                    float heading=(float)Math.atan2(p.vx,p.vz), want=(float)Math.atan2(hx,hz), off=Actor.wrap(want-heading);
                    // behind it (passed, or dodged wide): the lock lets go
                    if(Math.abs(off)>1.4f) p.target=0;
                    else {
                        heading+=Math.max(-p.homing*dt,Math.min(p.homing*dt,off));
                        p.vx=(float)Math.sin(heading)*hs; p.vz=(float)Math.cos(heading)*hs;
                        float along=p.y+p.vy/hs*hd, lo=target.y+0.35f, hi=target.y+target.height-0.08f;
                        if(along<lo || along>hi) {
                            float wantVy=(Math.max(lo,Math.min(hi,along))-p.y)/hd*hs, most=p.homing*dt*speed;
                            p.vy+=Math.max(-most,Math.min(most,wantVy-p.vy));
                        }
                    }
                }
            } else p.target=0;
        }
        // (gamefixes: the arc shown was not where a throw went) the exact step of pos = start + v t - g t^2 / 2, the
        // guide's own formula: lowering the speed first and then moving by it dropped every shot a little more each frame
        // than the guide drew (a quarter of a metre over a long throw, more at a low frame rate)
        float ny = p.y + p.vy * dt - 0.5f * p.gravity * dt * dt;
        p.vy -= p.gravity * dt;
        float nx = p.x + p.vx * dt, nz = p.z + p.vz * dt;
        sweep(p, nx, ny, nz, dt);
    }

    private void sweep(Projectile p, float nx, float ny, float nz, float dt) {
        float sx = nx - p.x, sy = ny - p.y, sz = nz - p.z, len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1e-7f) return;
        // bodies first along the segment, then walls
        p.angle += p.spin * dt;
        Voxels.Hit h = g.vox.ray(p.x, p.y, p.z, sx, sy, sz, len, false, true, true);
        float wall = h.hit ? h.dist : len;
        // (0.3.8) a crate, a box, a barrel or a sign in the way, nearer than any wall: what the shot meets first unless a body is nearer
        Object[] crate = g.breakables == null || g.breakables.all.isEmpty() ? null : g.breakables.ray(p.x, p.y, p.z, sx / len, sy / len, sz / len, wall);
        if (crate != null) wall = (float) crate[1];
        // (0.3.8) and a piece of furniture nearer still
        Object[] furn = g.wreckage == null ? null : g.wreckage.ray(p.x, p.y, p.z, sx / len, sy / len, sz / len, wall);
        if (furn != null) { wall = (float) furn[1]; crate = null; }
        Actor struck = null;
        float nearest = Float.POSITIVE_INFINITY;
        float inv = 1 / Math.max(1e-6f, len);
        for (Actor v : projectileTargets) {
            boolean body = v instanceof rpg.ai.Npc npc && npc.ragdoll != 0 && !npc.alive;
            // (gamefixes: an archer's arrow phased through the people between it and the player) a friend in the way is
            // in the way: the shot stops in them, as a stray
            if (v == p.owner || !v.alive && !body || v instanceof rpg.ai.Npc npc && !npc.loaded) continue;
            float distance = HitVolumes.ray(g, v, p.x, p.y, p.z, sx * inv, sy * inv, sz * inv, wall, 0.03f);
            if (distance < nearest) { nearest = distance; struck = v; }
        }
        // (0.3.5) a fish in the shot's path, nearer than any body: an arrow or a shot into the water strikes it
        if (g.fishery != null && !g.fishery.live.isEmpty() && p.owner != null) {
            float[] at = new float[3];
            rpg.fishing.Fish f = g.fishery.ray(p.x, p.y, p.z, sx * inv, sy * inv, sz * inv, Math.min(wall, nearest), 0.02f, at);
            if (f != null) {
                p.done = true;
                g.fishery.struck(p.owner, f, p.potential, false, false, p.skill, at[0], at[1], at[2]);
                if (p.ammo != null) { p.x = at[0]; p.y = at[1]; p.z = at[2]; dropArrow(p); }
                return;
            }
        }
        if (struck != null) {
            float qx = p.x + sx * inv * nearest, qy = p.y + sy * inv * nearest, qz = p.z + sz * inv * nearest;
            p.done = true;
            if (breaks(p)) { g.glass.bottle(p.owner, qx, qy, qz, sx, sy, sz); p.ammo = null; }
            if (p.ammo != null) lodgeInBody(p, struck, qx, qy, qz, sx * inv, sy * inv, sz * inv);
            if (struck.alive && friendly(p.owner, struck)) {
                // a stray: it hurts, but it was no one's blow - no grudge, no crime, no fight started
                environmentalDamage(struck, Math.max(1, Math.round(p.potential * 0.5f * (float) damageRandom.nextDouble())), "a stray " + (p.ammo != null ? p.ammo.def.name.toLowerCase() : "shot") + " from " + p.owner.name);
                return;
            }
            if (struck.alive) {
                resolve(p.owner, struck, p.potential, p.impact, p.type, p, qx, qy, qz, p.ammo != null ? p.ammo.def.name.toLowerCase() : "shot", false);
            } else {
                if (g.sfx != null) g.sfx.play(bullet(p) ? "impact.flesh" : p.ammo != null ? "arrow.flesh" : "hit", qx, qy, qz, 0.4f);
                if (g.gore != null && struck instanceof rpg.ai.Npc body) { float l = Math.max(1e-4f, (float) Math.hypot(sx, sz)); g.gore.corpseHit(p.owner, body, Math.min(1, p.potential * 0.1f), p.type, p.tear, qx, qy, qz, sx / l, sz / l); }
            }
            return;
        }
        if (h.hit && Blocks.glass(h.block) && g.glass != null) {
            // through the pane: it shatters, and the arrow or the bolt flies on, slowed
            g.glass.shatter(h.bx, h.by, h.bz, h.x, h.y, h.z, sx, sy, sz, 0.9f, p.owner);
            p.vx *= 0.7f; p.vy *= 0.7f; p.vz *= 0.7f;
            p.x = nx; p.y = ny; p.z = nz;
            return;
        }
        if (furn != null) {
            rpg.objects.Furniture fu = (rpg.objects.Furniture) furn[0];
            float t = (float) furn[1], ux = sx / len, uy = sy / len, uz = sz / len;
            p.done = true;
            float hx = p.x + ux * t, hy = p.y + uy * t, hz = p.z + uz * t;
            p.x = hx - ux * 0.05f; p.y = hy - uy * 0.05f; p.z = hz - uz * 0.05f;
            ItemDef.DamageType type = ItemDef.DamageType.PIERCE;
            g.wreckage.strike(fu, (int) furn[2], hx, hy, hz, Math.max(1, p.potential), ux, uy, uz, type, p.owner);
            if (breaks(p)) { g.glass.bottle(p.owner, p.x, p.y, p.z, sx, sy, sz); p.ammo = null; return; }
            if (p.ammo != null) dropArrow(p);
            return;
        }
        if (crate != null) {
            // (0.3.8) into the wood: a point punches in; the shot ends there (or falls out of a hole)
            rpg.objects.Breakable b = (rpg.objects.Breakable) crate[0];
            float t = (float) crate[1], ux = sx / len, uy = sy / len, uz = sz / len;
            p.done = true;
            p.x = p.x + ux * (t - 0.05f); p.y = p.y + uy * (t - 0.05f); p.z = p.z + uz * (t - 0.05f);
            float speed = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz);
            ItemDef.DamageType type = p.ammo != null && p.ammo.def.family == Family.THROWN && !p.ammo.def.thrown.equals("dart") && !p.ammo.def.thrown.equals("javelin") ? ItemDef.DamageType.SLASH : ItemDef.DamageType.PIERCE;
            float damage = Math.max(1, p.potential);
            g.breakables.strike(b, (int) crate[2], (int) crate[3], (int) crate[4], damage, ux, uy, uz, type, Math.min(60, speed * 1.5f), p.owner);
            if (breaks(p)) { g.glass.bottle(p.owner, p.x, p.y, p.z, sx, sy, sz); p.ammo = null; return; }
            if (p.ammo != null) dropArrow(p);
            return;
        }
        if (h.hit) {
            p.done = true;
            p.x = h.x - sx / len * 0.15f; p.y = h.y - sy / len * 0.15f; p.z = h.z - sz / len * 0.15f;
            // (0.3.4) a thrown bottle breaks on whatever it meets
            if (breaks(p)) { g.glass.bottle(p.owner, p.x, p.y, p.z, sx, sy, sz); p.ammo = null; return; }
            // a thrown thing glances off what it strikes (restitution 0.3) and comes to rest after a bounce or two
            if (p.ammo != null && p.ammo.def.family == Family.THROWN && p.bounces < 2 && !bites(p, h, sx / len, sy / len, sz / len, false)) {
                float speed = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz);
                if (speed > 3.5f) {
                    float dn = p.vx * h.nx + p.vy * h.ny + p.vz * h.nz;
                    p.vx = (p.vx - 2 * dn * h.nx) * 0.3f; p.vy = (p.vy - 2 * dn * h.ny) * 0.3f; p.vz = (p.vz - 2 * dn * h.nz) * 0.3f;
                    p.spin *= 0.5f; p.bounces++; p.done = false;
                    if (g.sfx != null) g.sfx.play(rpg.audio.Sfx.arrowOn(h.block), p.x, p.y, p.z, 0.4f);
                    impactNoise(p);
                    return;
                }
            }
            if (h.block == Blocks.TARGET) { archeryTarget(p, h); lodgeInWorld(p, h, sx / len, sy / len, sz / len, true); return; }
            if (g.sfx != null) g.sfx.play(rpg.audio.Sfx.arrowOn(h.block), p.x, p.y, p.z, 0.5f);
            impactNoise(p);
            lodgeInWorld(p, h, sx / len, sy / len, sz / len, false);
            return;
        }
        p.x = nx; p.y = ny; p.z = nz;
    }

    /**
     * (0.4.8, gamefixes: shot arrows made no sound to attract NPCs) an arrow, bolt or thrown thing striking the world is
     * heard where it struck: whoever is in earshot turns to look and goes to see what it was (Stealth.hear places the
     * noise at the impact, not at the archer - an arrow loosed past a guard draws him off the way it flew).
     */
    private void impactNoise(Projectile p) {
        if (p.owner == null) return;
        g.noise(p.owner, p.x, p.y, p.z, rpg.Tuning.f("combat.arrowNoise", 11), 0.45f);
    }


    /** An arrow in the archery target: Archery XP growing with the distance shot from (the arrow stays in the target). */
    private void archeryTarget(Projectile p, Voxels.Hit h) {
        float dist = (float) Math.hypot(p.owner.x - h.x, p.owner.z - h.z);
        // how far from the bull: measured in the face of the target the arrow struck (its middle, not the cell's)
        rpg.objects.Furniture t = g.objects.furnitureAt(h.bx, h.by, h.bz);
        float cy = t != null ? rpg.world.Places.FLOOR + t.h * 0.5f : h.by + 1f;
        float off = t == null ? (float) Math.hypot(h.y - cy, h.z - Math.round(h.z))
                : t.facing % 2 == 1 ? (float) Math.hypot(h.y - cy, h.z - t.z) : (float) Math.hypot(h.y - cy, h.x - t.x);
        int ring = off < 0.25f ? 3 : off < 0.6f ? 2 : 1;
        var ev = g.state.commit("TargetHit", p.owner.id, 0, null, 0, String.format("distance %.1f m, ring %d", dist, ring));

        if (p.owner == g.player) g.chat.say(String.format("You hit the target %s from %.0f m.", ring == 3 ? "dead centre" : ring == 2 ? "near the centre" : "on its edge", dist));
        if (g.fx != null) g.fx.text(ring == 3 ? "Bullseye!" : "Hit", h.x, h.y + 0.4f, h.z, 0xFFFFE070);
        if (g.sfx != null) g.sfx.play("wood.light", h.x, h.y, h.z, 0.6f);
    }

    /** End a pursuit without deleting its ammunition or allowing an old shot to hit after legal settlement. */
    public void landProjectiles(java.util.function.Predicate<Actor> owners) {
        for (Iterator<Projectile> shots = projectiles.iterator(); shots.hasNext();) {
            Projectile shot = shots.next();
            if (owners.test(shot.owner)) { dropArrow(shot); shots.remove(); }
        }
    }

    /** Every projectile in flight comes down where it is now (before a save: flights are not kept). */
    public void landAll() {
        for (Projectile p : projectiles) dropArrow(p);
        projectiles.clear();
    }

    /** A shot that never struck anything (its flight cut short): it falls where it is, as a loose thing tumbling down. */
    /** (0.3.4) Whether this shot is a bottle (it breaks where it lands rather than lying there to be picked up). */
    private static boolean breaks(Projectile p) { return p.ammo != null && "bottle".equals(p.ammo.def.thrown); }

    private void dropArrow(Projectile p) {
        releasePhysical(p);
        if (p.ammo == null) return;
        float l = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz);
        float[] dir = l < 1e-3f ? new float[]{0, -1, 0} : new float[]{p.vx / l, p.vy / l, p.vz / l};
        g.objects.dropAmmo(p.ammo, p.x, Math.max(p.y, g.vox.groundY(p.x, p.y, p.z) + 0.08f), p.z, dir, false, p.vx * 0.2f, p.vy * 0.2f, p.vz * 0.2f);
        p.ammo = null;
    }

    /**
     * A shot meets the world (gamefixes: arrows are real objects, each lying exactly where it ended up). Driven in hard
     * enough and square enough to soft stuff - wood, earth, straw, a target - it lodges there, its point buried a little,
     * and stays until taken. Off stone, or at a glancing angle, or spent, it skips off: a loose rigid body that tumbles and
     * settles. Now and then one breaks on stone.
     */
    private void lodgeInWorld(Projectile p, Voxels.Hit h, float dx, float dy, float dz, boolean target) {
        if (p.ammo == null) return;
        boolean bite = bites(p, h, dx, dy, dz, target);
        ItemStack one = p.ammo; p.ammo = null;
        float speed = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz);
        String surface = rpg.audio.Sfx.surface(h.block);
        boolean soft = target || !surface.equals("stone");
        float len = ammoLength(one.def);
        if (bite) {
            float bury = Math.min(0.22f, 0.05f + speed * 0.003f) * (surface.equals("wood") ? 0.8f : 1f) * Math.min(len, 0.85f) / 0.85f;
            float tipX = h.x + dx * bury, tipY = h.y + dy * bury, tipZ = h.z + dz * bury;
            g.objects.dropAmmo(one, tipX - dx * len / 2, tipY - dy * len / 2, tipZ - dz * len / 2, new float[]{dx, dy, dz}, true, 0, 0, 0);
            return;
        }
        if (!soft && one.def.family != Family.THROWN && speed > 20 && g.roll(p.id, h.bx * 31 + h.bz) < 0.2f) {
            g.state.burn(one.def, 1);
            if (g.fx != null) g.fx.sparks(h.x, h.y, h.z, 4);
            return;
        }
        // skipping off: the bounce takes a little of the speed and the spin of it
        float dn = p.vx * h.nx + p.vy * h.ny + p.vz * h.nz;
        float bx = (p.vx - 2 * dn * h.nx) * 0.12f, by = (p.vy - 2 * dn * h.ny) * 0.12f + 0.6f, bz = (p.vz - 2 * dn * h.nz) * 0.12f;
        g.objects.dropAmmo(one, h.x + h.nx * 0.06f, h.y + h.ny * 0.06f + 0.02f, h.z + h.nz * 0.06f, new float[]{dx, dy, dz}, false, bx, by, bz);
    }

    /** Whether a shot drives into what it struck: a point (or a tomahawk's edge into wood), into something soft, hard and square enough. */
    private static boolean bites(Projectile p, Voxels.Hit h, float dx, float dy, float dz, boolean target) {
        if (p.ammo == null || !lodges(p.ammo.def)) return false;
        String surface = rpg.audio.Sfx.surface(h.block);
        if (p.ammo.def.family == Family.THROWN && p.ammo.def.thrown.equals("tomahawk") && !surface.equals("wood")) return false;
        float speed = (float) Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz), square = -(dx * h.nx + dy * h.ny + dz * h.nz);
        // earth and turf take a point even at a low angle; wood wants it squarer
        float needs = surface.equals("earth") || surface.equals("grass") ? 0.1f : 0.3f;
        return (target || !surface.equals("stone")) && speed > 9 && square > needs;
    }

    /** A shot lodges in whatever body it struck (a living one carries it; a corpse holds it where it went in). One in five breaks. */
    private void lodgeInBody(Projectile p, Actor v, float x, float y, float z, float dx, float dy, float dz) {
        ItemStack one = p.ammo; p.ammo = null;
        if (!lodges(one.def) || g.roll(p.id, v.id) < 0.2f) { g.state.burn(one.def, 1); return; }
        float len = ammoLength(one.def), bury = Math.min(0.12f, len * 0.15f);
        if (!v.alive) {
            g.objects.dropAmmo(one, x + dx * (bury - len / 2), y + dy * (bury - len / 2), z + dz * (bury - len / 2), new float[]{dx, dy, dz}, true, 0, 0, 0);
            return;
        }
        int[] anchors = HitVolumes.attachment(g, v, x, y, z);
        float[] f = HitVolumes.attachmentFrame(g, v, anchors[0], anchors[1]);
        float ox=x+dx*bury-f[0], oy=y+dy*bury-f[1], oz=z+dz*bury-f[2];
        v.stuck.add(new Stuck(one, ox*f[3]+oy*f[4]+oz*f[5], ox*f[6]+oy*f[7]+oz*f[8], ox*f[9]+oy*f[10]+oz*f[11],
                dx*f[3]+dy*f[4]+dz*f[5], dx*f[6]+dy*f[7]+dz*f[8], dx*f[9]+dy*f[10]+dz*f[11], g.time, anchors[0], anchors[1]));
    }

    /** Lodged things fall out of a body: all of them (it died, or is gone), or those that have worked loose by now. */
    public void shedLodged(Actor v, double olderThan) {
        for (java.util.Iterator<Stuck> it = v.stuck.iterator(); it.hasNext(); ) {
            Stuck s = it.next();
            if (olderThan != Integer.MAX_VALUE && g.time - s.at() < olderThan) continue;
            it.remove();
            float[] w = s.world(g, v);
            float len = ammoLength(s.stack().def);
            g.objects.dropAmmo(s.stack(), w[0] - w[3] * len / 2, Math.max(w[1] - w[4] * len / 2, v.y + 0.1f), w[2] - w[5] * len / 2, new float[]{w[3], w[4], w[5]}, false, v.vx, 0.5f, v.vz);
        }
    }

    /** An animal's own blow (a bite, a claw, a kick): the same contact, guarding and damage rules a weapon meets. */
    public void creatureBlow(Actor a, Actor v, float damage, float impact, DamageType type, String what) {
        float potential = physicalMax(a, Skill.STRENGTH, damage);
        resolve(a, v, potential, CombatMath.impact(impact, a.skills.level(Skill.STRENGTH), 1), type, null, v.x, v.chestY(), v.z, what, behind(v, a));
    }


    public void log(String line) {
        telemetry.addLast(line);
        while (telemetry.size() > 14) telemetry.removeFirst();
    }

    /**
     * (0.5.0, gamefixes: the systems more symbiotic - weather and clothing) the player caught out in falling snow, sleet or
     * a blizzard without a roof over them gets their breath back more slowly in the cold - up to a third, by how hard it
     * snows and how strong the wind - and warm clothing (an outfit's insulation) takes that away again.
     */
    /** (0.5.1) How the weather and a fire's warmth scale the player's stamina coming back (1 as it is). */
    public float regenWeather(Actor a) { return coldRegen(a); }
    private float coldRegen(Actor a) {
        if (a != g.player || g.timeSystem == null || g.timeSystem.weather == null) return 1;
        // (0.5.1, gamefixes: systems interconnected - the weather, the body and the fire) wet clothes drag on the wind
        // coming back; standing at a fire's warmth brings it back the quicker
        float wind = g.city == null ? 1 : g.city.needs.wind(), k = (1 - a.wet * WET_STAMINA) * wind;
        if (g.ai != null) for (float[] f : g.ai.fires()) if (Math.hypot(f[0] - a.x, f[1] - a.z) < 3.2f) { k = FIRE_STAMINA * wind; break; }
        return k * coldBite(a);
    }
    static final float WET_STAMINA = rpg.Tuning.f("weather.wetStaminaCut", 0.25f), FIRE_STAMINA = rpg.Tuning.f("weather.fireStamina", 1.5f);
    private float coldBite(Actor a) {
        var w = g.timeSystem.weather;
        float cold = Math.min(1, w.snow * 1.2f + (w.snow > 0.05f ? w.wind * 0.3f : 0) + w.hail * 0.4f);
        if (cold < 0.05f) return 1;
        int x = (int) Math.floor(a.x), z = (int) Math.floor(a.z), y = (int) Math.floor(a.y);
        for (int k = 2; k < 12; k++) if (g.vox.solid(x, y + k, z)) return 1;   // under a roof
        return 1 - cold * rpg.Tuning.f("weather.coldStaminaCut", 0.33f);
    }
}
