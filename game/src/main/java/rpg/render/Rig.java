package rpg.render;

import rpg.actor.Actor;
import rpg.actor.Traversal;
import rpg.actor.Actor.Combat.Move;
import rpg.actor.Actor.Combat.Phase;
import rpg.actor.Body;
import rpg.actor.Gait;
import static rpg.actor.Gait.PENDULUM;
import static rpg.actor.Gait.SNEAK_CROUCH;
import static rpg.actor.Gait.WALK_BEND;
import rpg.combat.CombatSystem;
import rpg.skill.Skill;
import rpg.item.ItemDef;
import rpg.item.ItemDef.Family;
import rpg.item.Items;

/**
 * Poses a human figure each frame, procedurally, in the figure's own space (pixels; feet at the origin, facing -z, its
 * right at +x), from what the body is actually doing - never from a canned clip.
 *
 * <p>Steps are real steps. A planted foot is pinned to the ground in the world: it does not slide when the body moves
 * over it or turns above it. Each stride the lifting foot is carried to where the body will be when it lands, a half
 * stance ahead along the body's velocity and out to its own side, so steps land under the body in any direction it
 * moves (forward, backward, sideways, turning on an arc). Standing, a foot left too far behind by a turn or a shove takes
 * a corrective step on its own. The hips ride over the planted feet as an inverted pendulum (highest at mid-stance),
 * shift their weight onto the standing leg, and settle through a damped spring, so nothing pops when a foot lands; the
 * torso leans with acceleration and into turns, counter-turns against the hips, and the arms swing against the legs.
 * Knees and elbows bend by two-bone IK. In combat the striking hand follows the same grip and blade combat makes
 * contact with; the torso winds and unwinds and the feet step into heavy blows.
 */
public final class Rig {
    /** Per-figure animation memory. */
    /**
     * (Arrests) A struggle's effort, 0..1: heaves at uneven intervals (0.35 to 0.8 s apart), each of its own strength, each
     * a quick rise and a slower give - a body fighting a hold, not a motor running.
     */
    static float heave(double time, long seed) {
        double t = time * 1.9 + (seed % 97) * 0.173;
        long beat = (long) Math.floor(t);
        double f = t - beat;
        long hsh = (beat * 0x9E3779B97F4A7C15L + seed * 0xC2B2AE3D27D4EB4FL); hsh ^= hsh >>> 29; hsh *= 0xBF58476D1CE4E5B9L; hsh ^= hsh >>> 32;
        float amp = 0.45f + 0.55f * ((hsh & 0xFFFF) / 65535f), at = 0.1f + 0.35f * (((hsh >>> 16) & 0xFFFF) / 65535f);
        if (f < at) return 0;
        double u = (f - at) / (1 - at);
        float rise = (float) Math.min(1, u / 0.18), give = (float) Math.exp(-Math.max(0, u - 0.18) * 5.5);
        return amp * rise * give;
    }

    public static final class State {
        final float[][] stanceFoot = new float[2][];
        /** Where each hand was last frame, what it was about, and what's left of the way over from the last thing. */
        final float[][] handWas = new float[2][], dirWas = new float[2][], handFrom = new float[2][], dirFrom = new float[2][], poleWas = new float[2][], poleFrom = new float[2][];
        final float[][] footWas = new float[2][], footVel = new float[2][3], elbowWas = new float[2][], handGo = new float[2][], handGoing = new float[2][]; double footSeen = -9, climbSeen = -9;
        final int[] handJob = new int[2]; final double[] handSeen = {-9, -9}, handTurn = {-9, -9};
        boolean init;
        /** Adam: how far the good hand has got to the arm that isn't there. */
        float stumpHold;
        /** The carriage variant this figure walks with (Gait.Variant). */
        public rpg.actor.Gait.Variant variant = rpg.actor.Gait.Variant.BASE;
        float phase, spd, amp, land, airT;
        /** (0.2.9) how far into a shoulder charge's carriage the sprint is (eased in and out). */
        float charge;
        float dx, dz = -1;
        boolean wasGrounded = true;
        // feet, in the world: where each stands (or is swinging to), the swing's start and how far through it is
        final float[][] foot = new float[2][3], from = new float[2][3], to = new float[2][3];
        final boolean[] stance = {true, true};
        float startOffset;
        final float[] swing = new float[2], swingTime = new float[2];
        int corrective = -1;
        // the hips' height (a spring), their side shift, the lean
        double posedAt = -99; final float[] thigh = new float[2]; float limp, hipH = -1, hipV, sway, accLean, roll, lastVx, lastVz, lastX, lastZ;
        /** How fast the body is turning about its feet (rad/s, smoothed), from the yaw a frame ago. */
        float lastYaw, turnRate, turnSign = 1;
        /** How far into the side-on archer's stance the body has turned (0..1). */
        float aimSide;
        float headYaw, bowRaise, guardRaise, crouchBlend, seat, groove, gunKneel, plantW, gunFeet;
        /** A foot that was already in the air when they set off: its landing spot moves, it doesn't jump. -1 none. */
        int carried = -1;
        /** (0.4.6, gamefixes: every NPC interaction animated) how far into a kneeling routine, a talk's gestures and a stance at rest the figure is, and which stance (0 easy, 1 arms folded, 2 hands behind, 3 hands on hips). */
        float pray, talk, rest, bar; int restStyle;
        /** (Arrests) the body in a hold, sprung: lean, twist, roll and crouch, each with its velocity (a slam overshoots and settles). */
        final float[] holdPos = new float[4], holdVel = new float[4]; int holdStyle = -1; double holdAt;
        final float[][] freeWrist = new float[2][], wristLead = new float[2][];
        final float[][] gripTarget = new float[2][];
        /** Down on the knees (0..1): the shins laid flat behind, the knees on the ground under the hips - not a squat. */
        final float[] kneelDown = new float[2], kneelBrace = new float[2];
        /** (dark.life.Ems) Kneeling over a patient, hands on them (0..1). */
        float tend;
        /** (0.4.0) the head's answer to a blow this frame: nodded (+ down, - thrown back) and tipped aside. */
        float hitNod, hitTilt;
        /** The bow: how drawn it was last frame, when it was loosed, how long it has been held at full draw. */
        float lastDraw, heldFull; double loosedAt = -9;
        /** How settled into carrying a gun the body is. */
        float gunOut, fumble; boolean fumbleLong;
        final float[] armSwing = new float[2];
        /** The body's velocity as the eye reads it: the mover's own flickers from one physics step to the next, and a
         *  figure driven by it raw twitches - its steps aim at a target that jumps, its lean at a spike of acceleration. */
        float svx, svz;
        boolean walking;
    }

    /** The segments' matrices in figure space (column-major; pixels), in {@link CharModel.Seg} order. */
    public final float[][] seg = new float[CharModel.SEGS][16];
    /** Each hand's grip point and the forearm's direction (elbow to grip), right [0] and left [1]. */
    public final float[][] hand = new float[2][3], fore = new float[2][3];
    /** The torso's axes, for things worn on it (capes, skirts) and the held items' rest directions. */
    public final float[] torsoRight = new float[3], torsoUp = new float[3], torsoBack = new float[3], pelvis = new float[3];
    /** The direction each held item points (figure space). */
    public final float[][] itemDir = new float[2][3];
    /** Across the shield face; together with itemDir this retains the wrist's complete frame. */
    public final float[][] itemAcross = new float[2][3];
    /** The eyes, in figure space (pixels): where a first-person camera sits on this body. */
    public final float[] eye = new float[3];
    /** Review probes (the gallery's twitch dump). */
    public float debugA, debugB;
    /** How cold it is where the figures stand (0 mild, 1 freezing): set by the renderer from the weather each frame. */
    public float chill;
    /**
     * (gamefixes: five contextual variations per NPC type) The idle stances each kind of person takes, five apiece, by
     * the walk they were given: 0 easy, 1 arms folded, 2 hands behind, 3 hands on hips (a duty belt for an officer),
     * 4 pockets, 5 a glance at the phone, 6 a word into the shoulder radio, 7 hands crossed low in front, 8 hands
     * together before the mouth against the cold.
     */
    static final int[][] STANCES = new int[rpg.actor.Gait.Style.values().length][];
    static {
        for (var s : rpg.actor.Gait.Style.values()) STANCES[s.ordinal()] = switch (s) {
            case POLICE -> new int[]{3, 6, 2, 7, 1};
            case SWAT -> new int[]{2, 7, 6, 0, 1};
            case THUG, GANGSTER -> new int[]{1, 4, 5, 3, 0};
            case CLERK -> new int[]{7, 2, 5, 0, 1};
            case TOURIST -> new int[]{5, 4, 0, 3, 2};
            case VAGRANT -> new int[]{4, 1, 8, 0, 7};
            case POSH -> new int[]{2, 7, 1, 5, 0};
            case FEMININE -> new int[]{7, 5, 1, 3, 0};
            case SWAGGER -> new int[]{4, 1, 3, 5, 0};
            // one hand in the pocket and one on the lapel, hands crossed, behind the back, turning the ring
            case MAFIA -> new int[]{11, 7, 2, 16, 4};
            // hands crossed in front, behind the back, arms at the sides. nobody fidgets
            case YAKUZA -> new int[]{2, 7, 16, 0};
            // arms folded high, thumbs in the belt with the elbows out, a fist in the palm, one thumb hooked
            case DEMONIOS -> new int[]{10, 13, 15, 17, 3};
            // a hand on the waistband, palms together, a hand at the chin, one in the hoodie
            case KINFOLK -> new int[]{9, 12, 14, 18, 1};
            default -> new int[]{0, 1, 2, 3, 4, 5};
        };
    }
    /** The ram: 0 on his back, 1 in both hands. */
    static float ramHeld(float t) { return ease3((t - .18f) / .5f) * (1 - ease3((t - 1.5f) / .5f)); }
    /** Back to -1, and through the door at 1. */
    static float ramSwing(float t) {
        float hit = Actor.Entry.RAM.contact;
        if (t < .56f) return 0;
        if (t < hit - .2f) return -ease3((t - .56f) / (hit - .76f));
        if (t < hit) { float u = (t - hit + .2f) / .2f; return -1 + 2 * u * u; }   // getting faster all the way in
        return 1 - ease3((t - hit - .05f) / .4f);
    }
    private static float ease3(float t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }
    private static int grabHandFor(ItemDef main) { return main == null ? 0 : 1; }
    /** How much he's nursing a stabbed arm: there in a tenth of a second, let go over half of one. */
    private static float nursing(Actor a, double time) { float t = (float) Math.min(99, time - a.armHitAt); return t < 0 || a.armFor <= 0 ? 0 : smooth(clamp01(t / .13f)) * (1 - smooth(clamp01((t - a.armFor) / .5f))); }
    /** As near as the arm gets. */
    private static float[] within(float[] shoulder, float[] at, float share) {
        float[] d = sub(at, shoulder); float l = (float) Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]), most = (L_ARM1 + L_ARM2) * share;
        return l > most ? add(shoulder, d, most / l) : at;
    }

    /** Where each hand goes for the copper's and the crews' habits; null leaves it where it was. */
    private float[] habitHand(dark.ai.Habits.Habit h, Gait.Style crew, float beat, int side, boolean main, float[] shoulder, float sx) {
        float slow = (float) Math.sin(beat * 2.6f), quick = (float) Math.sin(beat * 8);
        return switch (h) {
            case BELT -> torsoPoint(shoulder, -side * .35f, -7.5f, -2.9f);
            case FOLD -> torsoPoint(shoulder, -side * 3.7f, main ? -4.4f : -5.3f, main ? -4.4f : -3.5f);
            case VEST -> torsoPoint(shoulder, -side * 2.3f, -3.3f, -3.6f);
            case PARADE -> torsoPoint(shoulder, -side * 1.9f, -7.4f, 3.1f);
            case HOLSTER -> main ? torsoPoint(shoulder, 1.0f, -8.1f, .4f) : torsoPoint(shoulder, 1.5f, -7.7f, -3.3f);
            case RADIO -> main ? null : torsoPoint(shoulder, 1.1f, -.9f, -3.9f);
            case NOTES -> main ? torsoPoint(shoulder, .9f - sx + .45f * quick, -3.5f + .3f * (float) Math.sin(beat * 13), -5.1f) : torsoPoint(shoulder, sx - 1.1f, -4.6f, -5.1f);
            // out in front on the way up and on the way down: straight past the shoulder folds the elbow the wrong way
            case CAP -> main ? null : torsoPoint(shoulder, .5f, 6.5f + .3f * quick, -2.7f - 4.6f * (1 - ease3(beat / .85f) + ease3((beat - 2.45f) / .6f)));
            case SIGNAL -> main ? null : torsoPoint(shoulder, -2.4f, 5.6f, -2.6f);
            case MAGCHECK -> main ? null : torsoPoint(shoulder, 2.8f, -6.0f + .5f * quick, -4.2f);
            // the off wrist up, the other hand tugging the cuff straight
            case CUFFS -> main ? torsoPoint(shoulder, 1.1f - sx + .5f * slow, -4.6f, -4.9f) : torsoPoint(shoulder, sx - 1.5f, -4.9f, -5.2f);
            case BOW -> torsoPoint(shoulder, side * .4f, -9.0f, -1.4f);
            // two fingers down the knot of the tie
            case TIE -> main ? torsoPoint(shoulder, .9f - sx, -1.2f - .5f * slow, -4.1f) : torsoPoint(shoulder, sx - 1.2f, -3.6f, -4.0f);
            case LAPEL -> torsoPoint(shoulder, -side * 2.4f, -2.8f - 1.5f * smooth(clamp01(beat / 1.6f)), -3.8f);
            case RING -> torsoPoint(shoulder, -side * (sx - .9f), -5.9f + side * .22f * slow, -4.3f);
            // fingers bunched, hand going up and down: what the hell do you want from me
            case PINCH -> main ? torsoPoint(shoulder, -.6f, -1.9f + 1.1f * (float) Math.sin(beat * 7), -5.6f) : null;
            case KNUCKLES -> main ? torsoPoint(shoulder, 1.0f - sx + 2.6f * hit(beat, .95f), -4.4f, -5.0f) : torsoPoint(shoulder, sx - 1.0f, -4.6f, -4.9f);
            case COLLAR -> torsoPoint(shoulder, -side * 3.0f, -1.4f, -3.9f - 1.5f * hit(beat, .55f));
            case THUMB -> main ? torsoPoint(shoulder, 1.0f - sx + .7f * quick, 2.6f, -4.7f) : null;
            case DUSTOFF -> main ? torsoPoint(shoulder, -5.6f + 1.4f * quick, .3f, -3.7f) : null;
            case HANDRUB -> torsoPoint(shoulder, -side * (sx - .6f), -4.9f + side * .8f * (float) Math.sin(beat * 6.5f), -4.9f);
            case HITCH -> torsoPoint(shoulder, -side * .4f, -8.3f + 1.0f * hit(beat, .6f), -2.7f);
            case CHIN -> main ? torsoPoint(shoulder, 1.0f - sx, 1.2f + .4f * slow, -4.4f) : torsoPoint(shoulder, 3.4f, -4.8f, -4.2f);
            case DARE -> switch (crew) {
                // both arms out wide, well? come on then
                case DEMONIOS -> torsoPoint(shoulder, side * 5.6f, -4.6f + .7f * (float) Math.sin(beat * 3.1f), -3.4f);
                case KINFOLK -> main ? torsoPoint(shoulder, -2.6f, -7.4f, -3.2f) : torsoPoint(shoulder, -2.2f, -5.8f + .8f * quick, -5f);
                // jacket held open an inch. have a look
                case YAKUZA -> main ? torsoPoint(shoulder, -2.2f, -5.2f, -4.1f) : torsoPoint(shoulder, .4f, -9.2f, -.4f);
                default -> main ? torsoPoint(shoulder, -1.2f, -6.2f, -3.9f) : torsoPoint(shoulder, .55f, -8.7f, -1.6f);
            };
            case MOURN -> switch (crew) {
                // forehead, chest, one shoulder, the other, lips
                case DEMONIOS -> main ? crossing(beat, shoulder, sx) : torsoPoint(shoulder, 3f, -6.4f, -3.8f);
                // a fist on the heart
                case KINFOLK -> main ? torsoPoint(shoulder, -5.4f, -3.0f, -4.0f) : null;
                // hands flat to the legs, and down
                case YAKUZA -> torsoPoint(shoulder, side * .5f, -9.0f, -1.8f);
                default -> torsoPoint(shoulder, -side * (sx - .7f), -7.0f, -3.6f);
            };
            default -> null;
        };
    }
    /** Hoodie: the silent movie stuff. Big, or nobody in the back row gets it. Null: that hand's got nothing to do. */
    private float[] actHand(rpg.actor.Act act, float t, int side, boolean main, float[] shoulder, float sx) {
        float shake = (float) Math.sin(t * 43 + side) * .28f, quick = (float) Math.sin(t * 11);
        return switch (act) {
            case SHIVER -> torsoPoint(shoulder, -side * 4.3f + shake, main ? -2.7f : -4.0f, main ? -4.6f : -3.6f);
            case COVER -> torsoPoint(shoulder, -side * (sx - .9f), -9.2f + shake * .4f, -3.7f);
            case HANDSHAKE -> main ? torsoPoint(shoulder, -.7f, -5.2f + 1.0f * quick, -7.4f) : torsoPoint(shoulder, .8f, -7.4f, 1.2f);
            case SLIP -> main ? torsoPoint(shoulder, -.7f, -5.2f + .8f * quick, -7.4f) : torsoPoint(shoulder, -side * (sx - 2.4f), -7.8f + .5f * quick, -6.2f);
            case FROZEN -> main ? torsoPoint(shoulder, -.7f, -5.2f + .35f * quick, -7.4f) : torsoPoint(shoulder, .8f, -7.4f, 1.2f);
            case ARGUE -> torsoPoint(shoulder, side * (4.2f + 1.3f * (float) Math.sin(t * 5.1f + side)), -3.0f + 3.1f * (float) Math.sin(t * 7.3f + side * .9f), -5.2f);
            case EXPLODE -> torsoPoint(shoulder, side * 3.4f, 4.4f - 5.2f * hit(t + (main ? 0 : .12f), .7f), -5.4f);
            case STERN -> torsoPoint(shoulder, -side * 3.7f, main ? -4.4f : -5.3f, main ? -4.4f : -3.5f);
            case FIST -> main ? torsoPoint(shoulder, .9f, 3.6f + 1.5f * (float) Math.sin(t * 13), -4.6f) : torsoPoint(shoulder, .4f, -7.9f, -1.4f);
            case HAT -> main ? null : torsoPoint(shoulder, 1.7f, 9.6f, -1.6f);
            case STAMP -> main ? torsoPoint(shoulder, 1.4f - sx, -7.0f + 4.4f * (1 - hit(t + .25f, .62f)), -6.0f) : torsoPoint(shoulder, .4f, -7.2f, -5.4f);
            case GIVE -> main ? torsoPoint(shoulder, -.9f, -4.4f, -8.4f * smooth(clamp01(t / .5f)) - 1.5f) : null;
            case TAKE -> main ? torsoPoint(shoulder, -.9f, -4.6f, -8.4f) : null;
            case HOLD_UP -> torsoPoint(shoulder, -side * (sx - 2.3f), -5.2f + .2f * quick, -7.2f);
            case SHOW -> main ? torsoPoint(shoulder, .8f, 3.0f + .25f * quick, -6.6f) : torsoPoint(shoulder, .3f, -8.0f, -1.6f);
            case POINT -> main ? torsoPoint(shoulder, 1.0f, -.4f + .4f * quick * Math.max(0, 1 - t), -9.6f) : null;
            case PEEK -> torsoPoint(shoulder, -side * (sx - 1.5f), -2.7f, -5.3f);
            case STRUT -> torsoPoint(shoulder, side * 1.3f, -7.6f, 4.2f * (float) Math.sin(t * 6.2f) * side);
            case TIPTOE -> torsoPoint(shoulder, side * .9f, -3.4f + .9f * (float) Math.sin(t * 7 + side), -5.1f);
            case DIZZY -> torsoPoint(shoulder, side * 7.0f, -3.6f + 2.6f * (float) Math.sin(t * 5 + side), -1.2f);
            case BONK -> torsoPoint(shoulder, -side * (sx - 1.9f), 4.4f, -5.2f);
            // Hoodie: one hand fussin' with the other sleeve, arms folded against a wall, a clipboard held where you can read it, somethin' goin' over your own head
            case CUFFS -> {   // David: two tugs you can see on one sleeve, then the other one. It looked like he was holdin' his own hand
                float half = t % 4.4f, swap = smooth(clamp01((half - 1.9f) / .3f)) * (1 - smooth(clamp01((half - 4.1f) / .3f))), tugs = main ? 1 - swap : swap, b = (half % 2.2f) / .85f, pull = b < 2 ? smooth(clamp01((b % 1) / .3f)) * (1 - smooth(clamp01((b % 1 - .5f) / .4f))) : 0;
                yield lerp(torsoPoint(shoulder, -side * (sx - .6f - .6f * pull), -6.2f, -4.4f), torsoPoint(shoulder, -side * (sx + 1.0f - 3.6f * pull), -3.0f - 1.0f * pull, -5.5f - 1.3f * pull), tugs);
            }
            case LEAN -> torsoPoint(shoulder, -side * 4.9f, main ? -4.9f : -6.0f, main ? -4.3f : -3.4f);
            case READ -> main ? torsoPoint(shoulder, -side * (sx - .9f), -4.0f + .25f * quick, -5.8f) : torsoPoint(shoulder, -side * (sx - 1.8f), -5.4f, -6.2f);
            case OVERHEAD -> {   // up over your hair, down round your neck by .65, let go. Hoodie, the arms go home or you're a man holdin' an invisible steering wheel
                float up = smooth(clamp01(t / .38f)), down = smooth(clamp01((t - .42f) / .3f)), home = smooth(clamp01((t - .85f) / .5f)); float[] over = torsoPoint(shoulder, -side * (sx - 4.8f), -4 + 14.5f * up, -5.5f + 4f * up), neck = torsoPoint(shoulder, -side * (sx - 4.4f), .6f, -3.4f);
                yield lerp(lerp(over, neck, down), torsoPoint(shoulder, side * .7f, -9.6f, -.8f), home);
            }
        };
    }
    /** A sharp little knock every so often, 1 away and 0 home. */
    private static float hit(float beat, float every) { float u = beat / every % 1; return u < .7f ? smooth(u / .7f) : 1 - (u - .7f) / .3f; }
    private float[] crossing(float beat, float[] shoulder, float sx) {
        float[][] at = {{1.2f - sx, 5.4f, -4.2f}, {1.0f - sx, -3.8f, -4.4f}, {-sx - 2.6f, -.6f, -4.2f}, {-1.4f, -.6f, -4.2f}, {1.0f - sx, 2.2f, -4.8f}, {1.0f - sx, 2.2f, -4.8f}};
        float u = clamp((beat - .5f) / .72f, 0, 4.99f); int i = (int) u;
        float[] p = lerp(at[i], at[i + 1], smooth(clamp01((u - i) * 1.6f)));
        return torsoPoint(shoulder, p[0], p[1], p[2]);
    }

    /** How far into a company gesture somebody is, 0..1 (0: not at one); the short nods and waves have their own beat. */
    private static float gesture(Actor who, double time) {
        if (!moves(who) || who.reply.seconds < 1.3f) return 0;
        return ease((float) (time - who.replyAt), who.reply.seconds);
    }
    /** Got a move to make and nothing better to do. The player's got hands too, he just don't have a job to be on. */
    private static boolean moves(Actor a) { return a.reply != null && !(a instanceof rpg.ai.Npc n && (n.fightTarget != 0 || n.reacting || n.duty != null && !n.duty.idle)); }
    private static float habit(rpg.ai.Npc who, double time) {
        return who == null || who.habit == null || who.reacting || who.fightTarget != 0 ? 0 : ease((float) (time - who.habitAt), who.habit.seconds);
    }
    private static float ease(float at, float length) {
        if (at <= 0 || at >= length) return 0;
        float in = Math.min(1, at / 0.5f), out = Math.min(1, (length - at) / 0.55f), k = Math.min(in, out);
        return k * k * (3 - 2 * k);
    }

    /** The stance a person takes now: their kind's set, turning over every 23 s; in the cold, hands go to pockets or the mouth. */
    public int stance(Actor who, double time) {
        int[] set = STANCES[who.gaitStyle.ordinal()];
        long turn = who.id * 7 + (long) (time / 23.0);
        if (chill > 0.4f && Math.floorMod(turn, 10) < 10 * Math.min(0.8f, chill)) return who.gaitStyle == rpg.actor.Gait.Style.SWAT || who.gaitStyle == rpg.actor.Gait.Style.POLICE ? set[0] : Math.floorMod(turn, 2) == 0 ? 8 : 4;
        return set[(int) Math.floorMod(turn, set.length)];
    }

    /** (dark.melee) The sign that turns a technique's twist and roll (the lead, left, shoulder forward) into the rig's. */
    static final float MELEE_TWIST = 1, MELEE_ROLL = 1;
    private static final float L_ARM1 = Body.UPPER_ARM, L_ARM2 = Body.FOREARM, L_LEG1 = Body.THIGH, L_LEG2 = Body.SHIN;
    /** A combat state with nothing going on (a sleeper's). */
    private static final Actor.Combat REST = new Actor.Combat();
    private static final boolean DEBUG = System.getenv("RPG_RIG_DEBUG") != null;
    /** This frame's half-stride a planted leg can reach (pixels). */
    private float reachHalf = 6;


    /** Poses the figure; time in seconds, for idle motion; still: at rest whatever the body is doing (asleep). */
    public void pose(Actor a, State st, float dt, double time, boolean still) {
        Body b = a.plan();
        Actor.Combat c = still ? REST : a.cs;
        dt = Math.max(0, Math.min(dt, 0.1f));
        float yaw = a.yaw;
        float rx = (float) Math.cos(yaw), rz = (float) -Math.sin(yaw), bx = (float) Math.sin(yaw), bz = (float) Math.cos(yaw);
        float rvx = still ? 0 : a.vx, rvz = still ? 0 : a.vz;
        if (!st.init) { st.svx = rvx; st.svz = rvz; }
        float smooth = 1 - (float) Math.exp(-dt / 0.07f);
        st.svx += (rvx - st.svx) * smooth; st.svz += (rvz - st.svz) * smooth;
        float vx = st.svx, vz = st.svz;
        float speed = (float) Math.hypot(vx, vz);
        boolean grounded = still || a.grounded;
        float hipX = b.hipX();
        float legLen = L_LEG1 + L_LEG2;

        // ---- a fresh figure, or one moved further than it could walk (a teleport): feet planted where they stand
        // not looked at for a bit: a foot left where they were half a street ago has them walking on their knees
        boolean unseen = time - st.posedAt > .12 && Math.hypot(a.x - st.lastX, a.z - st.lastZ) > .1f; st.posedAt = time;
        if (!st.init || unseen || Math.hypot(a.x - st.lastX, a.z - st.lastZ) > 2.5f) {
            for (int k = 0; k < 2; k++) {
                float[] w = toWorld(a, (k == 0 ? 1 : -1) * hipX, 0, 0);
                st.foot[k][0] = w[0]; st.foot[k][1] = a.y; st.foot[k][2] = w[2];
                st.stance[k] = true; st.swing[k] = 0;
            }
            st.hipH = b.hipY() - 0.35f; st.hipV = 0; st.phase = 0; st.spd = 0; st.amp = 0; st.corrective = -1;
            st.lastVx = vx; st.lastVz = vz;
            st.svx = rvx; st.svz = rvz; vx = rvx; vz = rvz;
            st.lastYaw = yaw; st.turnRate = 0;
            // caught mid-walk: one foot ahead, one behind, already going
            float going = (float) Math.hypot(rvx, rvz);
            if (going > .5f && grounded && !still) {
                float half = Gait.stance(going, a.sneaking) / Gait.cadence(Math.max(going, .8f), a.sneaking) * .3f;
                for (int k = 0; k < 2; k++) { st.foot[k][0] += rvx * half * (k == 0 ? 1 : -1); st.foot[k][2] += rvz * half * (k == 0 ? 1 : -1); }
                st.phase = Gait.stance(going, a.sneaking) * .2f; st.spd = going; st.amp = Math.min(1, going / 1.2f); st.walking = true;
            }
            st.freeWrist[0] = st.freeWrist[1] = st.wristLead[0] = st.wristLead[1] = null;
            st.init = true;
        }
        st.lastX = a.x; st.lastZ = a.z;
        // turning on the spot: the feet must keep up with the body above them (gamefixes: the legs did not step when a
        // figure turned round - the planted feet stayed put and the legs wound round each other)
        float dyaw = Actor.wrap(yaw - st.lastYaw), yawStep = dt > 0 ? Math.abs(dyaw) / dt : 0;
        if (Math.abs(dyaw) > 1e-4f) st.turnSign = Math.signum(dyaw);
        st.lastYaw = yaw;
        st.turnRate += (yawStep - st.turnRate) * (1 - (float) Math.exp(-dt / 0.06f));
        boolean turning = st.turnRate > 1.0f;
        // aiming a bow, a crossbow or a throw in third person, the body turns side-on to the target (gamefixes): the
        // leading shoulder toward it, the hips and feet following, the head still looking down the line
        ItemDef held = a.main();
        boolean rangedAim = !still && held != null && (held.family == Family.BOW || held.family == Family.CROSSBOW || held.family == Family.THROWN)
                && (a.cs.draw > 0 || a.cs.aim > 0.1f || a.cs.charge > 0);
        st.aimSide += ((rangedAim ? 1 : 0) - st.aimSide) * (1 - (float) Math.exp(-dt / 0.09f));
        // a bow is shot fully side-on; a crossbow from the shoulder, a little less turned
        // (0.2.9) a crossbow is shouldered from a bladed stance, the chest only half turned (it was taken side-on as a bow)
        float sideTurn = -(held != null && held.family == Family.BOW ? 1.45f : held != null && held.family == Family.CROSSBOW ? 0.55f : 1.2f) * st.aimSide;
        // what the gun hand's up to: which piece, how far out of the holster it is (0 empty hand, .5 fingers on it, 1 out)
        var going = a.stowing(time);
        float gunS = (float) ((time - a.sheatheAt) / a.sheatheTime());
        ItemDef gunNow = going != null ? going.def : held;
        if (still || gunNow == null || gunNow.gunGrip == 0) gunNow = null;
        float drawT = gunNow == null || gunS < 0 || gunS >= 1 ? -1 : a.sheathed || going != null ? 1 - gunS : gunS;
        boolean longArm = gunNow != null && gunNow.gunGrip != 1, oneHand = gunNow != null && !longArm && oneHanded(a.gaitStyle);
        float gunUp = gunNow == null ? 0 : st.aimSide, gunHit = 0;
        if (gunNow != null) {
            sideTurn = (longArm ? -0.74f : oneHand ? 0.62f : -0.4f) * st.aimSide;
            var hold = GunHolds.of(gunNow);
            gunHit = Math.min(1.7f, .35f + hold.kick()) * GunHolds.recoil(hold, (float) (time - a.gunShotAt));
        }
        boolean gunOut = gunNow != null && !a.sheathed && drawT < 0;
        st.gunOut += ((gunOut ? 1 : 0) - st.gunOut) * (1 - (float) Math.exp(-9 * dt));
        // busiest with a hand on the thing, nothing at either end
        float digging = drawT < 0 ? 0 : smooth(clamp01(drawT / .38f)) * (1 - smooth(clamp01((drawT - .52f) / .42f)));
        // it's gone from the hand before they've straightened up again
        st.fumble = Math.max(digging, st.fumble * (float) Math.exp(-11 * dt)); if (st.fumble < .002f) st.fumble = 0;
        if (gunNow != null) st.fumbleLong = longArm;
        float fumble = st.fumble; boolean digLong = st.fumbleLong;

        // ---- the gait: how fast, which way (figure space), how far through the stride cycle
        st.spd += ((grounded ? speed : 0) - st.spd) * Math.min(1, dt * 8);
        float lx = vx * rx + vz * rz, lz = vx * bx + vz * bz;
        if (speed > 0.2f) { float k = Math.min(1, dt * 9); st.dx += (lx / speed - st.dx) * k; st.dz += (lz / speed - st.dz) * k; }
        float dl = (float) Math.hypot(st.dx, st.dz);
        if (dl > 1e-3f) { st.dx /= dl; st.dz /= dl; } else { st.dx = 0; st.dz = -1; }
        // a walk starts a little above the still threshold and stops a little below it, so a body hovering at the
        // threshold does not flick between stepping and standing
        boolean wasWalking = st.walking;
        // Braking hard (the body's real speed fallen well under the smoothed one) ends the stride cycle at once: a foot
        // in the air finishes its own quick step in under the body. Left to the cycle, whose cadence falls with the
        // smoothed speed, the back foot of a stopped sprint hung a stride behind, kicked up, for half a second (gamefixes)
        boolean braking = speed < st.spd * 0.45f && speed < 1.2f;
        st.walking = grounded && !braking && (st.walking ? st.spd > Gait.STILL * 0.75f : st.spd > Gait.STILL * 1.25f);
        boolean walking = st.walking;
        float ampT = walking ? Math.min(1, st.spd / 1.2f) : 0;
        st.amp += (ampT - st.amp) * Math.min(1, dt * 5);
        float cadence = Gait.cadence(Math.max(st.spd, 0.8f), a.sneaking || a.crouched);
        float beta = Gait.stance(st.spd, a.sneaking || a.crouched);
        // a walk is taken on softly bent knees, the hips settled a little: that is what lets a leg reach into a stride
        // instead of patting along on straight legs
        // the carriage of this kind of person (Gait.Style), each a little their own, and heavier when tired - at a walk,
        // easing out into a run
        Gait.Style gs = a.gaitStyle == null ? Gait.Style.CIVILIAN : a.gaitStyle;
        float ownGait = 0.9f + 0.2f * (float) ((a.id * 0x9E3779B1L >>> 20) & 1023) / 1023f;
        float styleW = Math.min(1, st.amp * 1.3f) * (1 - 0.7f * Gait.runShare(st.spd));
        // each person carries their kind's walk in one of five ways (Gait.Variant); the player's chosen walk is their own
        Gait.Variant gv = a instanceof rpg.ai.Npc ? Gait.Variant.of(a.id) : Gait.Variant.BASE;
        st.variant = gv;
        // what's left of it at a run, and stood still
        float ownRun = Gait.runShare(st.spd) * Math.min(1, st.amp), bopW = gs.bop * styleW;
        float styleLean = (gs.lean + gv.lean + 0.06f * a.weary) * styleW + gs.runLean * ownRun + gs.restLean * st.rest, styleHead = (gs.head + gv.head + 0.08f * a.weary) * styleW + gs.restHead * st.rest;
        float styleSwing = 1 + ((gs.swing * gv.swing * ownGait) * (1 - 0.25f * a.weary) - 1) * styleW + gs.runSwing * ownRun, styleSway = 1 + (gs.sway * gv.sway * ownGait - 1) * styleW, styleTwist = 1 + (gs.twist * gv.twist * ownGait - 1) * styleW;
        float strideBend = WALK_BEND * Math.min(1, st.amp * 1.4f) + (gs.bend + gv.bend) * styleW;
        // Reach is planned for the bent stance the body is approaching. Running shortens contact instead of
        // privately accelerating the rig's cycle, which used to disagree with the footstep/noise clock.
        reachHalf = Gait.halfReach(a.sneaking || a.crouched);
        // Feet, torso and arms must reach the running gait together.
        float runF = Gait.runShare(st.spd);
        float hipFloor = b.hipY() - 0.35f - strideBend - PENDULUM * 1.15f + .35f * Math.min(1, st.amp) * (1 - runF);   // the heel comes up before the hips go down
        float sprintF = clamp01((st.spd - 5.2f) / 1.8f);
        // acceleration, for the lean: the body leans into a start and back against a stop (it has weight)
        float ax = dt > 0 ? (vx - st.lastVx) / dt : 0, az = dt > 0 ? (vz - st.lastVz) / dt : 0;
        st.lastVx = vx; st.lastVz = vz;
        float accFwd = -(ax * bx + az * bz);                 // + forward
        float accSide = ax * rx + az * rz;
        st.accLean += (clamp(accFwd * 0.018f, -0.22f, 0.22f) - st.accLean) * Math.min(1, dt * 6);
        // leaning into a turn: the faster and the tighter, the more
        float turnRoll = clamp(accSide * 0.012f, -0.15f, 0.15f);
        st.roll += (turnRoll - st.roll) * Math.min(1, dt * 5);

        // ---- the feet
        if (!grounded) {
            st.airT += dt;
        } else {
            if (!st.wasGrounded && st.airT > 0.12f) {
                st.land = Math.min(1, st.airT * 1.6f);
                // landing: both feet come down under the body where they are tucked
                for (int k = 0; k < 2; k++) {
                    float[] w = toWorld(a, (k == 0 ? 1 : -1) * hipX * 1.1f, 0, (k == 0 ? -1.2f : 1.2f));
                    st.foot[k][0] = w[0]; st.foot[k][1] = a.y; st.foot[k][2] = w[2]; st.stance[k] = true; st.swing[k] = 0;
                }
            }
            st.airT = 0;
        }
        st.wasGrounded = grounded;
        st.land *= (float) Math.exp(-dt * 7);
        float stanceTime = beta / cadence, swingTime = (1 - beta) / cadence;
        // a walk from standing begins with a step: the foot that will be left behind first (the one further back along the
        // way the body sets off, or the right) lifts at once, while the other takes the weight - never both planted while
        // the body moves off over them
        if (!walking || !wasWalking) st.startOffset = 0;
        if (walking && !wasWalking && st.stance[0] != st.stance[1]) {
            // A shuffle already in flight becomes the first stride. Restarting
            // the clock in stance would teleport that ankle straight to contact.
            int moving = st.stance[0] ? 1 : 0;
            st.phase = (beta + st.swing[moving] * (1 - beta) + moving * .5f) % 1;
            st.carried = moving;
        } else if (walking && !wasWalking && st.stance[0] && st.stance[1]) {
            float z0 = toFigure(a, st.foot[0][0], st.foot[0][1], st.foot[0][2])[2], z1 = toFigure(a, st.foot[1][0], st.foot[1][1], st.foot[1][2])[2];
            float back0 = z0 * -st.dz, back1 = z1 * -st.dz;
            // Starting side by side leaves only half a stance before the
            // supporting ankle reaches its limit. Start partway into recovery.
            st.startOffset = .22f * (1 - runF);
            float start = beta + (1 - beta) * st.startOffset;
            st.phase = back1 > back0 + 0.3f ? (start + .5f) % 1f : start;
        }
        if (walking || st.corrective < 0 && st.stance[0] != st.stance[1]) {
            // the stride cycle: foot 0 (right) in stance for the first beta of it, foot 1 half a cycle later
            st.corrective = -1;
            // Chris: a bad leg gets put down and got off again quick, the good one does the waiting. that's what makes it a limp
            float badR = a.injury == null ? 0 : clamp01(a.injury[4] * 2.4f), badL = a.injury == null ? 0 : clamp01(a.injury[5] * 2.4f), sore = Math.abs(badR - badL);
            float hop = sore < .05f || st.stance[0] == st.stance[1] ? 1 : st.stance[0] == badR > badL ? 1 + .7f * sore : 1 - .3f * sore;
            st.phase = (st.phase + cadence * hop * dt) % 1f;
            for (int k = 0; k < 2; k++) {
                float ph = (st.phase + (k == 0 ? 0 : 0.5f)) % 1f;
                boolean inStance = ph < beta || !walking && st.stance[k];
                if (!walking && !st.stance[k]) inStance = false;   // a step under way finishes even as the body stops
                if (st.stance[k] && !inStance) liftOff(st, k, swingTime);
                if (!st.stance[k]) {
                    boolean own = !walking;
                    float t = own ? st.swing[k] + dt / Math.max(0.12f, st.swingTime[k]) : ((ph - beta) / (1 - beta) - st.startOffset) / (1 - st.startOffset);
                    if (!own && t < st.swing[k] - 0.5f) t = 1;   // the cycle wrapped: the step is done
                    // Recompute time to contact as cadence rises. The first slow
                    // step otherwise projects the ankle far past the moving hip.
                    float remaining = Math.max(0, 1 - t) * (own ? st.swingTime[k] : swingTime * (1 - st.startOffset));
                    // On the wrap the foot touched down earlier in this frame.
                    // Keep the contact position instead of adding a final frame of slide.
                    if(!own && ph<beta) remaining=-Math.min(dt,ph/cadence);
                    float wasX = st.to[k][0], wasZ = st.to[k][2];
                    stepTarget(a, st, k, hipX, remaining, stanceTime, vx, vz);
                    capStep(a, st, k, hipX, reachHalf * (1.25f + 0.9f * runF), vx * remaining, vz * remaining);
                    if (st.carried == k) { float s = Math.min(1, dt * 9); st.to[k][0] = wasX + (st.to[k][0] - wasX) * s; st.to[k][2] = wasZ + (st.to[k][2] - wasZ) * s; }
                    if (t >= 1 || !own && ph < beta) { plant(a, st, k); st.startOffset = 0; }
                    else st.swing[k] = t;
                }
            }
        } else if (grounded) {
            // standing: a foot left too far from where it should stand (by a turn above it, a shove, the end of a
            // walk) takes a step of its own; only one at a time, the worse first
            // Turning, the threshold drops and the steps quicken (left, right, left round the turn), and each lands where
            // the turn will have carried the body by then, so the feet come round with it instead of trailing.
            // a foot still in the air when the walk ended (a hard stop) comes down on its own step - left alone it hung
            // there, mid-stride, until the other foot's correction was done
            for (int k = 0; k < 2; k++) if (!st.stance[k] && st.corrective != k) {
                st.swing[k] = Math.min(1, st.swing[k] + dt / Math.max(0.12f, st.swingTime[k]));
                if (st.swing[k] >= 1) plant(a, st, k);
            }
            if (st.corrective < 0 && st.stance[0] && st.stance[1]) {
                int worst = -1; float far = 0;
                for (int k = 0; k < 2; k++) {
                    float[] rest = toWorldTurned(a, (k == 0 ? 1 : -1) * hipX, k == 0 ? -0.6f : 0.6f, sideTurn);
                    float d = (float) Math.hypot(st.foot[k][0] - rest[0], st.foot[k][2] - rest[2]);
                    if (d > far) { far = d; worst = k; }
                }
                if (far > (turning ? 0.9f : 1.8f) * Body.PX) {
                    st.corrective = worst;
                    // a foot left far out by a hard stop is brought in briskly; a small shuffle takes its time
                    liftOff(st, worst, turning ? Math.max(0.15f, 0.24f - st.turnRate * 0.012f) : far > 5 * Body.PX ? 0.2f : 0.26f);
                }
            }
            if (st.corrective >= 0) {
                int k = st.corrective;
                st.swing[k] += dt / st.swingTime[k];
                float lead = turning ? st.turnSign * Math.min(0.6f, st.turnRate * st.swingTime[k] * (1 - st.swing[k])) : 0;
                float[] rest = toWorldTurned(a, (k == 0 ? 1 : -1) * hipX, k == 0 ? -0.6f : 0.6f, lead + sideTurn);
                st.to[k][0] = rest[0]; st.to[k][1] = a.y; st.to[k][2] = rest[2];
                if (st.swing[k] >= 1) { plant(a, st, k); st.corrective = -1; }
            }
        }
        if (DEBUG && a instanceof rpg.actor.Player) { float[] f0 = toFigure(a, st.foot[0][0], st.foot[0][1], st.foot[0][2]), f1 = toFigure(a, st.foot[1][0], st.foot[1][1], st.foot[1][2]); System.out.printf("RIG ph %.3f walk %s cad %.2f st %s/%s sw %.2f/%.2f z %.1f/%.1f spd %.2f raw %.2f corr %d%n", st.phase, walking, cadence, st.stance[0], st.stance[1], st.swing[0], st.swing[1], f0[2], f1[2], st.spd, speed, st.corrective); }
        // where each foot is, in figure space: planted ones pinned; swinging ones on their arc
        float[][] foot = new float[2][3];
        float[] footFwd = new float[2];
        // a walking foot clears the ground by a little; a running one is kicked up behind (the heel toward the seat) and
        // carried through at knee height
        // (0.1.8: the heel comes up high and early at a run - the trailing leg trailed low and straight, so every stride
        // read as a lunge)
        // (0.2.0, gamefixes: the sprint still bounded - the trailing leg kicked out straight and low) a sprinter's heel
        // comes right up under the seat as the foot leaves the ground and is carried through high and tight, not trailed
        // Heel lift and forward drive overlap. Keep their sum below the hip
        // through mid-swing so the shin cannot fold through the thigh.
        float lift = (1.3f + 4.6f * runF + 1.5f * sprintF) * Math.max(0.55f, st.amp);
        float sd = Math.max(1e-3f, speed), tdx = vx / sd, tdz = vz / sd;
        for (int k = 0; k < 2; k++) {
            float wx, wy, wz;
            if (st.stance[k]) { wx = st.foot[k][0]; wy = st.foot[k][1]; wz = st.foot[k][2]; }
            else {
                float t = st.swing[k], e = t * t * (3 - 2 * t);
                // running, the foot stays back a moment as the heel kicks up, then swings through fast
                float er = (float) Math.pow(e, 1 + 0.6f * runF - 0.45f * sprintF);
                float kick = runF * (2.2f - 1.4f * sprintF) * Body.PX * (float) Math.sin(Math.PI * Math.min(1, t * 1.7f)) * (1 - t);
                wx = st.from[k][0] + (st.to[k][0] - st.from[k][0]) * er - tdx * kick;
                wz = st.from[k][2] + (st.to[k][2] - st.from[k][2]) * er - tdz * kick;
                // Heel clears early, then the knee opens into a soft landing.
                float arc = (float) Math.sin(Math.PI * (t + (.46f + .32f * runF) * t * (1 - t)));
                arc *= 1 - (1 - runF) * (1 - arc) * .55f;
                // (0.3.0) the knee drives up through the front of the swing (a runner's thigh near level), then the foot
                // comes down under the hips rather than reaching out in front of them
                float drive = runF * (1.8f + .5f * sprintF) * (float) Math.sin(Math.PI * smooth(clamp01((t - .35f) / .55f)));
                wy = st.from[k][1] + (st.to[k][1] - st.from[k][1]) * e + (lift * arc + drive) * Body.PX;
                st.foot[k][0] = wx; st.foot[k][1] = wy; st.foot[k][2] = wz;
            }
            float[] f = toFigure(a, wx, wy, wz);
            foot[k] = f;
            footFwd[k] = -f[2];
        }
        // ---- what the body is doing
        float crouch = 0, extraLean = 0, extraTwist = 0, roll = st.roll;
        if (c.dodgeT > 0) {
            crouch += 2.4f;
            float dlx = c.dodgeX * rx + c.dodgeZ * rz, dlz = c.dodgeX * bx + c.dodgeZ * bz;
            extraLean += -dlz * 0.3f; roll += -dlx * 0.25f;
        }
        st.crouchBlend += ((a.sneaking || a.crouched ? 1 : 0) - st.crouchBlend) * (1 - (float) Math.exp(-16 * dt));
        crouch += SNEAK_CROUCH * st.crouchBlend;
        // (0.3.2, gamefixes: human contextual animation) sat on a bench at a diner's table: the hips down onto the seat, the
        // back easing forward over the table, eased in and out as they sit and rise
        st.seat += (((a instanceof rpg.ai.Npc sitter ? sitter.seated && sitter.seatDown : a.sat) ? 1 : 0) - st.seat) * (1 - (float) Math.exp(-6 * dt));
        if (a.abed != null && a.bedK > 0) { float in = Math.clamp((a.bedK - .14f) / .24f, 0, 1), flat = Math.clamp((a.bedK - .4f) / .4f, 0, 1); st.seat = in * in * (3 - 2 * in) * (1 - flat * flat * (3 - 2 * flat)); }
        if (st.seat > 0.001f) { crouch += st.seat * (b.hipY() - rpg.objects.Furniture.SEAT / Body.PX - 0.55f); extraLean += 0.12f * st.seat; }
        // Jim: dancing. Knees and hips on the beat, weight from one foot to the other, and no two of them alike
        st.groove += ((time < a.danceUntil && grounded && speed < .4f ? 1 : 0) - st.groove) * (1 - (float) Math.exp(-5 * dt)); if (st.groove < .002f) st.groove = 0;
        double grooveAt = time * Math.PI * 2 * .87 + (a.id % 3) * .18; float wild = .75f + (a.id % 5) * .11f;
        if (st.groove > 0) { crouch += st.groove * wild * (.9f + .75f * (float) Math.cos(grooveAt * 2)); roll += st.groove * wild * .085f * (float) Math.sin(grooveAt); extraTwist += st.groove * wild * .2f * (float) Math.sin(grooveAt + .6); extraLean += st.groove * .05f; }
        // (0.2.0, gamefixes: sneaking looked wrong - folded flat with the head thrust out) a sneak is knees bent and hips
        // down, the back leaning in a little, the head held level and watchful
        extraLean += 0.36f * st.crouchBlend;
        // staying put down there with a gun: a knee on the ground, not a ski jump
        boolean dugIn = gunNow != null && (a.sneaking || a.crouched) && speed < .25f && grounded && a.riding == 0 && a.traversal == null && !a.onLadder && (!(a instanceof rpg.ai.Npc) ? gunUp > .4f : st.gunOut > .5f);
        st.gunKneel += ((dugIn ? 1 : 0) - st.gunKneel) * (1 - (float) Math.exp(-(dugIn ? 7 : 11) * dt)); if (st.gunKneel < .002f) st.gunKneel = 0;
        crouch += st.gunKneel * Math.max(0, 5.9f - SNEAK_CROUCH); extraLean -= st.gunKneel * .24f;
        if (fumble > 0) {
            crouch += .35f * fumble; extraLean += fumble * (digLong ? .05f : .10f);
            extraTwist -= fumble * (digLong ? .34f : drawFrom(a.gaitStyle) == HIP ? .26f : -.12f);
        }
        // behind a gun: knees soft, weight over the front foot. One-handers stand up straight and look bored about it
        if (gunNow != null && a.riding == 0) {
            float up = gunUp * (1 - .6f * st.crouchBlend), ready = Math.max(0, st.gunOut * (oneHand ? 0 : 1) - up) * (1 - runF) * (1 - st.crouchBlend);
            crouch += up * (longArm ? .5f : oneHand ? .1f : .35f) + .2f * ready + .35f * gunHit * up;
            extraLean += up * (longArm ? .17f : oneHand ? a.gaitStyle == Gait.Style.KINFOLK ? -.07f : -.01f : .13f) + .05f * ready;
            // the shot goes through the whole of them, not just the wrists
            extraLean -= gunHit * (longArm ? .075f : .06f) * (.4f + .6f * up);
            extraTwist -= gunHit * (longArm ? .10f : oneHand ? .09f : .03f);


        }
        // (0.2.1) handed back from a get-up part-way (Reactions' rising): from the kneel to full height over half a second
        float rise = (float) (time - a.riseAt);
        if (rise >= 0 && rise < 0.5f) { float k = 1 - rise / 0.5f; k = k * k * (3 - 2 * k); float dip = a.riseDipFor == a.riseAt ? a.riseDip : 10; crouch += dip * k; extraLean += 0.04f * dip * k; }
        float looting = a instanceof rpg.ai.Npc npc && (npc.goal == rpg.ai.Brain.Goal.AID || npc.goal == rpg.ai.Brain.Goal.WORK && npc.role == rpg.ai.Npc.Role.HUNTER) && time < npc.lootUntil
                ? Math.max(0, Math.min(1, Math.min((float) (time - npc.lootStarted) / 0.25f, (float) (npc.lootUntil - time) / 0.2f))) : 0;
        if (a instanceof rpg.actor.Player player && time >= player.pocketAt && time < player.pocketAt + .52)
            looting = (float)Math.sin(Math.PI * (time - player.pocketAt) / .52);
        if (a.traversal != null) extraLean += 0.38f * (float) Math.sin(Math.PI * a.traversal.progress);
        // (0.3.0) hanging and shimmying, the body tips toward the way it goes and sways with each hand-over-hand
        if (a.traversal != null && a.traversal.hold) {
            float sv = a.traversal.shimmyV / Traversal.SHIMMY_SPEED;
            roll += -0.1f * sv + 0.04f * Math.abs(sv) * (float) Math.sin(a.traversal.shimmy * Math.PI);
            extraTwist += 0.06f * sv;
        }
        // (0.3.0, gamefixes: fishing animations polished, shared by NPCs and the player) the body works the cast: a rod is
        // wound back with the shoulders turned away and the weight on the back foot, then the cast throws the chest round
        // and forward; the haul leans back against the line. A net is stooped into and flung with the whole back; a crab
        // cage is crouched down to the water and stood up from
        ItemDef fishTool = fishing(a);
        if (fishTool != null) {
            float ft = Math.max(0, a.working.t), fleft = a.working.duration - ft, haul = smooth(clamp01(1 - fleft / 0.8f));
            if (fishTool == rpg.item.Items.FISHING_ROD) {
                float wind = ft < 0.25f ? smooth(ft / 0.25f) : 1 - smooth(clamp01((ft - 0.25f) / 0.3f)), cast = clamp01((ft - 0.25f) / 0.3f);
                extraTwist += 0.32f * wind - 0.12f * (float) Math.sin(Math.PI * cast);
                extraLean += -0.08f * wind + 0.16f * (float) Math.sin(Math.PI * cast) + 0.04f - 0.12f * haul + 0.015f * (float) Math.sin(time * 2.3 + a.id);
            } else if (fishTool == rpg.item.Items.FISHING_NET) {
                float fling = clamp01(ft / 0.5f);
                extraLean += 0.3f * (float) Math.sin(Math.PI * fling) + 0.1f - 0.15f * haul;
                extraTwist += 0.25f * (1 - fling) - 0.1f * (float) Math.sin(Math.PI * fling);
                crouch += 1.4f * (float) Math.sin(Math.PI * fling) + 0.6f;
            } else {
                float lower = smooth(clamp01(ft / 0.9f)) * (1 - haul);
                crouch += 5.5f * lower; extraLean += 0.25f * lower;
            }
        }
        // eating and drinking: the head bows to each bite, tips back to drink; filling a vessel: stooped to the water
        float bite = eating(a);
        if (bite >= 0) {
            boolean drinkNow = a.working != null && a.working.action.equals("drink");
            float k = smooth(clamp01(a.working.t / 0.3f)) * smooth(clamp01((a.working.duration - a.working.t) / 0.3f));
            extraLean += k * (drinkNow ? -0.12f : 0.06f + 0.05f * bite);
        }
        // (0.4.6, gamefixes: every NPC interaction animated) kneeling (pleading in an encounter): down on both knees, the back
        // a little bowed (the hands are put together in front of the chest, below); talking: a hand that moves with the
        // words and a sway of the shoulders; at rest, a stance of their own - arms folded, hands behind the back or on the
        // hips, the weight shifted from foot to foot - changing now and then
        rpg.ai.Npc who = a instanceof rpg.ai.Npc nn ? nn : null;
        float sinceFold = (float) Math.min(99, time - a.foldAt); boolean onKnees = time < a.kneesUntil && sinceFold > .75f;
        float prayWant = who != null && (who.kneeling || onKnees) && Math.hypot(vx, vz) < 0.15f ? 1 : 0;
        st.pray += (prayWant - st.pray) * (1 - (float) Math.exp(-3.5f * dt));
        boolean idleHere = Math.hypot(vx, vz) < 0.15f && grounded && a.working == null && c.phase == Phase.IDLE && a.carryBody == 0;
        float talkWant = idleHere && a.speech != null && a.speechUntil > time ? 1 : 0;
        st.talk += (talkWant - st.talk) * (1 - (float) Math.exp(-5f * dt));
        float restWant = who != null && idleHere && st.seat < 0.05f && prayWant == 0 && who.goal != rpg.ai.Brain.Goal.FIGHT && who.goal != rpg.ai.Brain.Goal.SLEEP ? 1 : 0;
        int style = who == null ? 0 : stance(who, time);
        st.bar += ((idleHere && st.seat < .05f && a.elbow != null && time - a.elbowAt < .5 ? 1 : 0) - st.bar) * (1 - (float) Math.exp(-3.2f * dt));
        if (style == 1 && rpg.item.Items.drink(a.inHand)) style = 0;   // folded arms and a mojito. Pick one
        if (style != st.restStyle) { if (st.rest < 0.05f) st.restStyle = style; else restWant = 0; }
        st.rest += (restWant - st.rest) * (1 - (float) Math.exp(-2.2f * dt));
        // (dark.law.Arrests) the body in a restraint: held, bent forward and twisting as they fight it; holding, leaning in
        {
            // (dark.law.Arrests) the body in a restraint. What the hold asks of the body (its lean, twist, roll and crouch) is
            // a target, and the body is sprung to it: shoved into a wall it goes in past the mark and comes back off it, folded
            // over a counter the trunk bounces once and settles, put on its knees it drops and steadies. The fight against it
            // is no metronome: heaves, a sharp effort and a slow give, each its own strength, at uneven intervals; and a body
            // held breathes hard, the harder for fighting it
            float tLean = 0, tTwist = 0, tRoll = 0, tCrouch = 0;
            boolean inHold = a.restraint != 0 && a.restraintBlend > 0.001f;
            if (inHold) {
                float rw = a.restraintBlend, sv = a.struggle;
                float heave = heave(time, a.id), heave2 = heave(time + 0.37, a.id * 31 + 7);
                float jolt = heave * 2 - 1, sway = (heave2 * 2 - 1) * 0.8f + 0.2f * (float) Math.sin(time * 2.3 + a.id);
                float breath = (float) Math.sin(time * (2.1 + 1.6 * sv) + a.id) * (0.025f + 0.03f * sv);
                int rs = a.restraintStyle;
                if (a.restraint == Actor.HELD || a.restraint == Actor.CUFFED) {
                    boolean gripped = a.restraint == Actor.HELD;
                    switch (rs) {
                        // chest to the wall, the cheek turned to it, shoving off it as they fight
                        case Actor.R_WALL -> { tLean = 0.16f - 0.16f * sv * heave + breath; tTwist = -0.24f * a.restrainSide + 0.26f * sv * jolt; tRoll = 0.1f * sv * sway; tCrouch = 0.3f + 0.5f * sv * heave2; }
                        // folded over the counter at the waist, pressed down on it, trying to push up off it
                        case Actor.R_BENT -> { tLean = 1.05f - 0.32f * sv * heave + breath; tCrouch = 1.4f; tTwist = 0.22f * sv * jolt; tRoll = 0.06f * sv * sway; }
                        // down on both knees, upright, fingers laced
                        case Actor.R_KNEEL -> { tCrouch = 7.5f; tLean = 0.06f + 0.12f * sv * heave + breath; tTwist = 0.14f * sv * jolt; tRoll = 0.05f * sv * sway; }
                        // face down on the ground: the struggle is a heave of the shoulders and a twist of the hips
                        case Actor.R_PRONE -> { tTwist = 0.32f * sv * jolt; tRoll = 0.18f * sv * sway; tLean = breath; }
                        // an arm wrenched up the back: bent forward over it, up on the toes, turning away from the pain
                        case Actor.R_ARMLOCK -> { tLean = (gripped ? 0.5f : 0.2f) + 0.12f * sv * heave + breath; tCrouch = 0.9f; tTwist = -0.2f * a.restrainSide + 0.16f * sv * jolt; tRoll = 0.08f * sv * sway; }
                        // an arm held by an officer each side: hauled upright, the chest out, pitching between them
                        case Actor.R_TEAM -> { tLean = (gripped ? 0.18f : 0.06f) - 0.1f * sv * heave + breath; tRoll = 0.16f * sv * sway; tCrouch = 0.4f + 0.6f * sv * heave2; tTwist = 0.1f * sv * jolt; }
                        default -> {
                            if (gripped) { tLean = 0.3f + breath; tTwist = 0.34f * sv * jolt; tRoll = 0.12f * sv * sway; tCrouch = 0.8f + 0.5f * sv * heave2; }
                            else tLean = 0.08f + breath * 0.5f;
                        }
                    }
                } else {
                    // the holder answers each heave: their weight goes in against it a beat later
                    float back = heave(time - 0.09, a.id + 0) * a.struggle;
                    switch (rs) {
                        // kneeling across the back of someone face down
                        case Actor.R_PRONE -> { tCrouch = 7.5f; tLean = 0.5f + 0.14f * back; tTwist = 0.12f * sv * jolt; }
                        // leaning their weight over someone bent across a counter
                        case Actor.R_BENT -> { tLean = 0.38f + 0.16f * back; tCrouch = 1.2f + 0.4f * back; }
                        default -> { tLean = 0.06f + 0.1f * back; tTwist = 0.15f * sv * jolt; tCrouch = 0.5f + 0.6f * back; tRoll = 0.05f * sv * sway; }
                    }
                }
                tLean *= rw; tTwist *= rw; tRoll *= rw; tCrouch *= rw;
                // a new hold arrives with a blow: the trunk is thrown on into it (into the wall, down on the counter, onto the knees)
                if (rs != st.holdStyle) {
                    st.holdStyle = rs; st.holdAt = time;
                    float kick = switch (rs) { case Actor.R_WALL -> 2.2f; case Actor.R_BENT -> 3.0f; case Actor.R_KNEEL -> 1.4f; case Actor.R_ARMLOCK -> 1.8f; case Actor.R_TEAM -> 1.0f; default -> 0.8f; };
                    if (a.restraint != Actor.HOLDING) st.holdVel[0] += kick; else st.holdVel[0] += kick * 0.4f;
                    st.holdVel[3] += rs == Actor.R_KNEEL ? 12 : 3;
                }
            } else st.holdStyle = -1;
            // a spring a little under critical (the slam overshoots once and settles), stepped in small pieces
            float[] tgt = {tLean, tTwist, tRoll, tCrouch};
            float w = inHold ? 15f : 9f, zeta = inHold ? 0.5f : 0.9f;
            int steps = Math.max(1, (int) Math.ceil(dt / 0.008f)); float h = dt / steps;
            for (int i = 0; i < 4; i++) {
                if (!inHold && Math.abs(st.holdPos[i]) < 1e-4f && Math.abs(st.holdVel[i]) < 1e-4f) { st.holdPos[i] = 0; st.holdVel[i] = 0; continue; }
                for (int k = 0; k < steps; k++) {
                    float acc = w * w * (tgt[i] - st.holdPos[i]) - 2 * zeta * w * st.holdVel[i];
                    st.holdVel[i] += acc * h; st.holdPos[i] += st.holdVel[i] * h;
                }
            }
            extraLean += st.holdPos[0]; extraTwist += st.holdPos[1]; roll += st.holdPos[2]; crouch += st.holdPos[3];
        }
        {
            // (dark.life.Ems) treating someone on the ground: down on one knee over them, leaning in, the weight going into the
            // hands in a steady press (the compressions), the head down over the work
            boolean tendNow = a.tending != 0 && (a.tendStyle == Actor.TEND_DRAG || Math.hypot(vx, vz) < 0.2f) && grounded;
            st.tend += ((tendNow ? 1 : 0) - st.tend) * (1 - (float) Math.exp(-4f * dt));
            if (st.tend > 0.001f && a.tendStyle == Actor.TEND_FINE) {
                // fine work at a fixture (a lock, a panel's wiring): down on a knee, upright, the head in close and still
                crouch += st.tend * 6.2f;
                extraLean += st.tend * 0.14f;
            } else if (st.tend > 0.001f && a.tendStyle == Actor.TEND_DRAG) {
                // bent over with two fistfuls of his vest, arse going backwards
                crouch += st.tend * 3.4f; extraLean += st.tend * .62f;
            } else if (st.tend > 0.001f && a.tendStyle == Actor.TEND_SIT) {
                // one knee down beside him, head low, nothing left to press on
                crouch += st.tend * 6.4f; extraLean += st.tend * (.24f + .015f * (float) Math.sin(time * 1.5));
            } else if (st.tend > 0.001f) {
                float press = (float) Math.max(0, Math.sin(time * 2 * Math.PI * 1.8));
                crouch += st.tend * (6.8f + 0.5f * press);
                extraLean += st.tend * (0.42f + 0.1f * press);
            }
            if (st.pray > 0.001f) { crouch += 7.2f * st.pray; extraLean += 0.18f * st.pray; }
            if (st.talk > 0.001f) { extraTwist += st.talk * 0.06f * (float) Math.sin(time * 2.3 + (who == null ? 0 : who.id)); extraLean += st.talk * 0.03f * (float) Math.sin(time * 3.1); }
            if (st.rest > 0.001f && gs.restRoll != 0) roll += gs.restRoll * st.rest * ((a.id & 1) == 0 ? 1 : -1);
            if (bopW > 0.01f) { float dip = (float) Math.sin(2 * Math.PI * st.phase); crouch += 0.75f * bopW * Math.max(0, dip); roll += 0.055f * bopW * dip; }
            if (st.rest > 0.001f) roll += st.rest * 0.035f * (float) Math.sin(time * 0.45 + (who == null ? 0 : who.id * 1.7));
            // up against the bar: hips go to the open side, shoulders come over to the elbow, one knee gives
            if (st.bar > .001f && a.elbow != null) { float to = Math.signum(toFigure(a, a.elbow[0], a.elbow[1], a.elbow[2])[0]); roll -= to * .13f * st.bar; extraTwist -= to * .1f * st.bar; crouch += .12f * st.bar; extraLean += .05f * st.bar; }
        }
        float[] hw =handWork(a);
        if (hw != null) {
            float k = smooth(clamp01(a.working.t / 0.35f)) * smooth(clamp01((a.working.duration - a.working.t) / 0.3f));
            float beat = (float) Math.sin(a.working.t * hw[2]);
            crouch += k * (hw[0] + 0.35f * Math.abs(hw[0]) * 0.15f * beat);
            extraLean += k * (hw[1] + 0.04f * beat);
            extraTwist += k * 0.05f * (float) Math.sin(a.working.t * hw[2] * 0.5f);
        }
        if (a.working != null && a.working.action.equals("fill")) {
            float k = smooth(clamp01(a.working.t / 0.4f)) * smooth(clamp01((a.working.duration - a.working.t) / 0.35f));
            crouch += 6.5f * k; extraLean += 0.4f * k;
        }
        // (0.4.9) opening a chest: down on the haunches before it, leaning in, rising a little as the lid goes up
        if (a.working != null && a.working.action.equals("openchest")) {
            float k = smooth(clamp01(a.working.t / 0.3f)), up = smooth(clamp01((a.working.progress() - 0.3f) / 0.6f));
            crouch += (7.5f - 2.5f * up) * k; extraLean += (0.42f - 0.12f * up) * k;
        }
        // (0.3.0, gamefixes: the builders' mending animated with the whole body) at work on a repair: down on the knees to
        // a low mend, bent to a waist-high one, upright to one overhead; each stroke the shoulders turn into it and the
        // back dips through the blow, the hips sinking a touch as the hammer lands and rising with the lift
        if (repairing(a)) {
            float rt = a.working.t, enter = smooth(clamp01(rt / 0.3f)), leave = smooth(clamp01((a.working.duration - rt) / 0.35f)), w = enter * leave;
            float rphase = rt / 0.68f % 1, rlift = rphase < 0.55f ? smooth(rphase / 0.55f) : 1 - smooth(clamp01((rphase - 0.55f) / 0.18f));
            float rstrike = rphase >= 0.55f && rphase < 0.8f ? (float) Math.sin(Math.PI * (rphase - 0.55f) / 0.25f) : 0;
            float rheight = a.reachY - a.y;
            float kneel = clamp01((0.9f - rheight) / 0.6f), bend = clamp01((1.4f - rheight) / 0.5f) * (1 - kneel);
            crouch += w * (kneel * 7.5f + bend * 1.6f + rstrike * 0.9f - rlift * 0.3f);
            extraLean += w * (kneel * 0.1f + bend * 0.45f + rstrike * 0.14f - rlift * 0.06f);
            extraTwist += w * (0.22f * rlift - 0.12f * rstrike);
        }
        // ---- somebody else's door: a fist on it, the ram, a shell in the lock, a charge pressed on
        float et = a.entryT(time), entry = et < 0 ? 0 : smooth(clamp01(a.entry == Actor.Entry.KNOCK ? (et - .65f) / .45f : et / (a.entry == Actor.Entry.RAM ? .36f : .22f))) * smooth(clamp01((a.entry.end - et) / .4f));
        float swingR = et >= 0 && a.entry == Actor.Entry.RAM ? ramSwing(et) : 0;
        if (entry > 0) switch (a.entry) {
            // side on to it, left shoulder to the door, and the whole back goes in behind the swing
            case RAM -> { float in = ramHeld(et); extraTwist -= in * (.98f - .3f * swingR); extraLean += in * (.05f + .22f * Math.max(0, swingR)); crouch += in * (1.9f + .5f * Math.abs(swingR)); }
            case SHOT -> { extraLean += .08f * entry; crouch += 2.7f * entry; }
            case CHARGE -> { extraLean += .2f * entry; crouch += 1.6f * entry; }
            case KNOCK -> { float[] at = toFigure(a, a.entryX, a.entryY, a.entryZ); extraTwist += .32f * entry * (grabHandFor(a.inHand(time, 0) ? a.main() : null) == 0 ? 1 : -1); extraLean += .08f * entry; }
        }
        // squeezed up in the stack
        if (a.brace > .001f) { crouch += 1.4f * smooth(a.brace); extraLean += .1f * smooth(a.brace); }
        float carryLift = a.carryBody == 0 ? 0 : Math.max(0, Math.min(1, (float) (time - a.carrySince) / 0.65f));
        float carryLower = a.carryLowerAt < 0 ? 0 : Math.min(1, (float) (time - a.carryLowerAt) / 0.45f);
        crouch += 4 * carryLower; extraLean += 0.55f * carryLower;
        if (a.carryBody != 0) { crouch += 5 * (float) Math.sin(Math.PI * carryLift); extraLean += 0.35f; }
        crouch += 5 * looting; extraLean += 0.9f * looting;
        Actor.Reach gesture = a.reachKind;
        float grabT = (float)(time - a.grabAt);
        float grab = grabT < 0 || grabT >= gesture.end ? 0 : grabT < gesture.contact
                ? ease(grabT / gesture.contact) : 1 - ease((grabT - gesture.release) / (gesture.end - gesture.release));
        float handFar = 0, handSide = 0;
        if (grab > 0 && gesture != Actor.Reach.PICKUP) {
            // leaning in to what is reached for: measured to where the handle is now (a leaf already swinging), and a handle
            // low and far takes more of the back than a shelf at the chest; a handle a little off to the side, close in,
            // is leaned into sooner (at the gentler rate a slight build came up short of it)
            float[] hp = gesture == Actor.Reach.HANDLE ? a.handlePose : null;
            float gx = hp == null ? a.grabX : hp[12] + a.handleOffset * hp[0], gz = hp == null ? a.grabZ : hp[14] + a.handleOffset * hp[2];
            float distance = (float)Math.hypot(gx - a.x, gz - a.z);
            if (gesture != Actor.Reach.GIVE) extraLean += grab * Math.clamp((distance - 0.38f) * (gesture == Actor.Reach.HANDLE ? 0.75f : 0.56f), 0, gesture == Actor.Reach.HANDLE ? 0.42f : 0.33f);
            // a handle off to one side: the shoulders turn toward it as the hand goes out (squared up straight ahead, a heavy
            // build's hand came up short of a handle beside the hip)
            if (gesture == Actor.Reach.HANDLE && distance > 0.05f) {
                float side = ((gx - a.x) * (float) Math.cos(a.yaw) - (gz - a.z) * (float) Math.sin(a.yaw)) / distance;
                extraTwist += grab * 0.9f * side;
                handFar = grab * smooth(clamp01((distance - .5f) / .28f)); handSide = side;
            }
        }
        float grabLow = grab > 0 ? Math.max(0, Math.min(1, (a.y + a.height * 0.45f - a.grabY) / Math.max(0.1f, a.height * 0.45f))) : 0;
        crouch += 3.5f * grab * grabLow; extraLean += 0.6f * grab * grabLow;
        if(gesture==Actor.Reach.PET) {
            crouch+=grab*(1.15f+3.2f*grabLow);
            extraLean+=grab*(.16f+.17f*grabLow);
        }
        float busy = a.using(time);
        if (busy > 0) {
            float ux = a.useX - a.x, uz = a.useZ - a.z, reachOut = (float) Math.sqrt(ux * ux + uz * uz);
            float down = Math.clamp((a.y + a.height * .5f - a.useY) / (a.height * .5f), 0, 1);
            extraLean += busy * (a.use.lean + .3f * Math.min(down, .7f - down * .5f) + Math.clamp((reachOut - .5f) * .45f, 0, .22f));
            crouch += busy * Math.min(10.5f, 4.4f * down + 20 * Math.max(0, down - .35f));   // Chris: bottom shelf, bend your knees. He was folding at the waist and still coming up a foot short
            if (a.use == Actor.Use.CURL) extraLean -= busy * .05f * (float) Math.sin((time - a.useAt) * 3.6);
        }
        // which hand: the right if it is free (an archer's is: the bow is in the left), else the left - free or not, it
        // still makes the motion
        ItemDef grabMain = a.inHand(time, 0) ? a.main() : null;
        int grabHand = grabMain == null || grabMain.family == Family.BOW ? 0 : 1;
        // both hands free: the hand on the handle's side of the body takes it (the right reaching across to a handle on
        // the left fell short of it by most of a forearm)
        if (grab > 0 && gesture == Actor.Reach.HANDLE && grabMain == null && a.off() == null) {
            float[] leaf = a.handlePose;
            float[] hf = leaf == null ? toFigure(a, a.grabX, a.grabY, a.grabZ) : toFigure(a, leaf[12] + a.handleOffset * leaf[0], a.grabY, leaf[14] + a.handleOffset * leaf[2]);
            if (hf[0] < 0) grabHand = 1;   // the nearer shoulder: up close a handle just off centre is across the body for the other arm
        }
        // Chris: handing it over's done with the shoulder. Arms are half a metre, so without this they were both offering it to the air in between
        // Cash the same, but only past arm's length: closer in it was fine, Simon, I left your wallet alone
        if (grab > 0 && (gesture == Actor.Reach.GIVE || gesture == Actor.Reach.CASH)) {
            float far = (float) Math.hypot(a.grabX - a.x, a.grabZ - a.z), turn = gesture == Actor.Reach.GIVE ? .45f : .45f * smooth(clamp01((far - .4f) / .12f));
            extraTwist += grab * (grabHand == 0 ? turn : -turn); extraLean += grab * Math.clamp((far - .42f) * 1.4f, 0, .85f);
        }
        // Adam: folded over the knife that went in. Fast down, half back up, and he stays bent for as long as it hurts
        float foldEnd = a.foldFor, folded = sinceFold > foldEnd + 1.2f ? 0
                : smooth(clamp01(sinceFold / .18f)) * (.7f + .3f * (float) Math.exp(-Math.max(0, sinceFold - .5f) * 2)) * (1 - smooth(clamp01((sinceFold - foldEnd) / 1.2f)));
        if (folded > 0) {
            extraLean += folded * (.5f + .28f * a.foldDeep + .03f * (float) Math.sin(time * 7 + a.id)); crouch += folded * (1.3f + 1.3f * a.foldDeep) * (1 - st.pray);
            extraTwist += folded * .16f * Math.signum(a.clutchX); roll += folded * .05f * Math.signum(a.clutchX);
        }
        // and an arm that caught it: he turns that side away and hunches over it
        // he went stiff as a photograph once he was down. He breathes too fast, rocks, and every few seconds it gets him again
        float nursed = nursing(a, time), hurting = Math.max(folded, nursed) * smooth(clamp01((float) (time - Math.max(a.foldAt, a.armHitAt) - .45) / .5f)), stitch = (float) Math.pow(Math.max(0, Math.sin(time * 2.1 + a.id)), 9);
        if (hurting > 0) {
            float puff = (float) Math.sin(time * 6.3 + a.id), rock = (float) Math.sin(time * 2.4 + a.id * .7);
            extraLean += hurting * (.035f * puff + .075f * rock + .13f * stitch); roll += hurting * .05f * (float) Math.sin(time * 1.5 + a.id); extraTwist += hurting * .07f * (float) Math.sin(time * 1.15 + a.id * 1.3); crouch += hurting * (.25f * puff + .5f * stitch) * (1 - st.pray);
        }
        // once, when the first of it's over, he takes a hand off it and has a look
        float peeks = a.clutchBoth && a.clutch >= 1 && a.foldFor > 2 && folded > 0 ? smooth(clamp01((sinceFold - 1.5f) / .35f)) * (1 - smooth(clamp01((sinceFold - 2.7f) / .4f))) : 0;
        if (nursed > 0 && folded <= 0) { extraLean += .2f * nursed; crouch += .7f * nursed; extraTwist += (a.armHit == 1 ? -.3f : .3f) * nursed; }
        if (c.staggered > 0 && folded <= 0 && nursed <= 0 && a.mW < .3f && !a.mTook) { float k = Math.min(1, c.staggered / 0.4f); extraLean -= 0.32f * k; extraTwist += 0.25f * k * (float) Math.sin(time * 9 + a.id); crouch += 1.2f * k; }
        // (0.4.0, gamefixes: dynamic and contextual reactions to being hit) the blow answered as it landed: the body driven
        // the way it was struck (a blow from in front bows it back, from behind throws it forward, from the side twists it
        // and rocks it over), a quick give then a settle that swings a little past and back; a blow to the head snaps the
        // head, one to the legs buckles the knees - all by how hard it was
        st.hitNod = 0; st.hitTilt = 0;
        float sinceHit = (float) (time - c.hitAt);
        if (sinceHit >= 0 && sinceHit < 0.6f && !a.reacting && a.mW < .3f && !a.mTook) {   // Chris: a fighter takes it his own way, twice looked like a seizure
            float give = sinceHit < 0.06f ? sinceHit / 0.06f : (float) Math.exp(-(sinceHit - 0.06f) * 7.5f);
            float settle = sinceHit > 0.16f ? -0.28f * (float) Math.sin(Math.min(1, (sinceHit - 0.16f) / 0.44f) * Math.PI) : 0;
            float k = c.hitForce * (give + settle);
            float fwd = -(c.hitDirX * (float) Math.sin(a.yaw) + c.hitDirZ * (float) Math.cos(a.yaw));      // + pushed forward
            float side = c.hitDirX * (float) Math.cos(a.yaw) - c.hitDirZ * (float) Math.sin(a.yaw);        // + pushed to its right
            extraLean += fwd * 0.42f * k;
            extraTwist += side * 0.38f * k;
            roll += side * 0.22f * k;
            if (c.hitPart == 0) crouch += 1.6f * Math.abs(k);
            else crouch += 0.5f * Math.abs(k);
            if (c.hitPart == 2) { st.hitNod = -fwd * 0.55f * k - 0.15f * Math.abs(k); st.hitTilt = side * 0.45f * k; }
            else { st.hitNod = -fwd * 0.18f * k; st.hitTilt = side * 0.12f * k; }
        } else if (a.mW < .3f && !a.mTook) extraLean -= 0.14f * c.flash;
        if (c.blocking && a.mW < 0.5f) { extraLean += 0.06f; extraTwist -= 0.16f; crouch += 0.8f; }   // (the melee stance has its own guard)
        // (0.2.2, gamefixes: the walk and run change with the injury) the hurt are drawn hurt, by where they are hurt: a
        // body wound hunches them over it, a head wound tips the head and sets the walk wavering, an arm hangs or is
        // held to the body, a leg limps (below, in the hips); the player's pace is not touched by any of it
        float[] inj = a.injury;
        float hurtHead = inj == null ? 0 : clamp01(inj[0] * 1.6f), hurtBody = inj == null ? 0 : clamp01(inj[1] * 1.6f);
        float hurtArmR = inj == null ? 0 : clamp01(inj[2] * 1.8f), hurtArmL = inj == null ? 0 : clamp01(inj[3] * 1.8f);
        float hurtLegR = inj == null ? 0 : clamp01(inj[4] * 2.4f), hurtLegL = inj == null ? 0 : clamp01(inj[5] * 2.4f);
        extraLean += 0.22f * hurtBody + 0.05f * hurtHead;
        // (0.3.0) in the saddle: sat up at a walk, forward over the withers at a gallop
        if (a.riding != 0) extraLean += 0.05f + 0.24f * clamp01(a.rideSpeed / 11f);
        // (0.3.9) climbing up: bent over the saddle as the push lifts the body, upright again settling into it
        if (a.riding != 0 && a.mountPhase < 1) extraLean += 0.35f * (float) Math.sin(Math.PI * clamp01((a.mountPhase - 0.1f) / 0.8f));
        crouch += 1.2f * hurtBody;
        // Adam: an arm off. He turns what's left of it towards the hand and folds up over it
        if (st.stumpHold > 0 && a.armOff != 0) { float over = smooth(st.stumpHold); extraTwist += (a.armOff == 1 ? .3f : -.3f) * over; if (folded <= 0) { extraLean += .24f * over; crouch += .9f * over; } }
        roll += 0.06f * hurtHead * (float) Math.sin(time * 1.3 + a.id) + 0.05f * (hurtLegR - hurtLegL);
        // comes down on it and his whole top half goes over with it
        st.limp += ((walking && st.stance[0] != st.stance[1] ? st.stance[0] ? hurtLegR : -hurtLegL : 0) - st.limp) * (1 - (float) Math.exp(-14 * dt));
        roll += .42f * st.limp; extraLean += .3f * Math.abs(st.limp) + .16f * Math.max(hurtLegR, hurtLegL);
        // (0.3.1) hunched into the rain; shrunk down from a blow passing close
        extraLean += 0.1f * a.rainCover + 0.16f * a.cower + 0.05f * a.grief;
        crouch += 1.4f * a.cower + 6.1f * a.ducked; extraLean += .62f * a.ducked;   // knees, forehead nearly on the boards
        // (0.3.2, gamefixes: polish the charge) carried low through the knees, a body driving under a door's height
        crouch += 1.3f * st.charge;
        // (dark.melee) the fighting stance and the technique under way: the body's part
        if (a.mW > 0.001f) { extraTwist += a.mTwist * MELEE_TWIST * a.mW; extraLean += a.mLean * a.mW; crouch += a.mCrouch * a.mW; roll += a.mRoll * MELEE_ROLL * a.mW; }
        Move mv = c.move;
        float strike = strikeS(a, c);
        float strikeW = strikeWeight(a, c);
        // (0.3.1) the fighter's own skill in the body's part of the blow (CombatSystem.commit/leanK: Strength)
        float mastery = (CombatSystem.mastery(a, Skill.ATTACK) + CombatSystem.mastery(a, Skill.STRENGTH) + CombatSystem.mastery(a, Skill.DEFENSE)) / 3;
        if (mv != null && c.phase != Phase.IDLE) {
            extraTwist += CombatSystem.twist(mv, c.offHand, strike) * strikeW * CombatSystem.commit(a);
            extraLean += CombatSystem.lean(mv, strike) * strikeW * CombatSystem.leanK(a);
            crouch += (mv == Move.HEAVY ? 1.1f : 0.5f) * strikeW * (0.55f + 0.6f * CombatSystem.mastery(a, Skill.STRENGTH));
        } else if (c.charge > 0 && a.carryBody == 0) {
            extraTwist += CombatSystem.twist(Move.HEAVY, false, -0.3f * c.charge) * c.charge;
            extraLean += CombatSystem.lean(Move.HEAVY, -0.3f * c.charge) * c.charge;
            crouch += 0.8f * c.charge;
        }
        // (0.3.2, gamefixes: melee by skill) a beginner's blow carries them past it: as the cut ends the body lurches on
        // after the blade, the weight tipping forward over the front foot, which stumbles a short step to catch it, while
        // the free arm flies out for balance; a master's ends square and balanced, the free arm thrown back against the cut
        float novice = 1 - CombatSystem.style(a);
        float overshoot = mv == null || mv == Move.PUNCH || mv == Move.BASH ? 0 : switch (c.phase) {
            case ACTIVE -> smooth(clamp01((c.sweep - 0.55f) / 0.45f));
            case RECOVER -> 1 - smooth(clamp01(c.t / Math.max(1e-3f, c.recover) / 0.75f));
            default -> 0f;
        };
        float lurch = novice * overshoot;
        if (lurch > 0) {
            extraLean += (mv == Move.HEAVY ? 0.34f : 0.24f) * lurch;
            crouch += 1.1f * lurch;
            roll += (c.offHand ? 0.09f : -0.09f) * lurch;
            if (grounded && st.stance[0] && st.stance[1]) { int lead = c.offHand ? 1 : 0; foot[lead][2] -= 2.2f * lurch; foot[lead][0] += (lead == 0 ? -0.6f : 0.6f) * lurch; }
        }
        // stepping into heavy blows and thrusts: the leading foot is carried forward through the strike
        // (0.3.1) a master steps into every blow - a light cut too, a short pivot on the lead foot - and the step is as
        // long as the commitment; a beginner shuffles a little, late, and only into the big ones
        if (mv != null && (mv == Move.HEAVY || mv == Move.THRUST || mastery > 0.45f && (mv == Move.LIGHT_R || mv == Move.LIGHT_L)) && grounded && st.stance[0] && st.stance[1]) {
            float k = strikeW * (c.phase == Phase.WINDUP ? 0 : c.phase == Phase.ACTIVE ? CombatSystem.ease(c.sweep) : 1);
            int lead = c.offHand ? 1 : 0;
            boolean light = mv == Move.LIGHT_R || mv == Move.LIGHT_L;
            float step = (light ? 1.6f * (mastery - 0.45f) / 0.55f : 3.5f) * (0.45f + 0.75f * mastery);
            foot[lead][2] -= step * k; foot[1 - lead][2] += step * 0.3f * k;
        }
        // planted for the ram: front foot at the door, the back one driving
        // (feet don't teleport back under him the moment he sets off)
        st.plantW += ((entry > 0 && grounded && a.entry != Actor.Entry.KNOCK ? entry * (1 - smooth(clamp01((float) (Math.hypot(vx, vz) - .1) / 2f))) * (a.entry == Actor.Entry.RAM ? 1 : .55f) : 0) - st.plantW) * Math.min(1, dt * 11);
        if (st.plantW > .003f) {
            float w = st.plantW, push = Math.max(0, swingR);
            foot[1][2] -= w * (2.4f + 1.1f * push); foot[0][2] += w * 2.6f; foot[0][0] += w * .5f;
        }
        // feet apart, one ahead: nobody shoots stood to attention
        boolean stands = gunNow != null && grounded && a.mW < .001f && a.restraint == 0 && a.riding == 0 && st.seat < .01f;
        st.gunFeet += ((stands ? gunUp * (1 - smooth(clamp01(st.spd / 1.1f))) * (1 - .5f * st.crouchBlend) : 0) - st.gunFeet) * Math.min(1, dt * 13);
        if (stands && st.gunFeet > .003f) {
            float w = st.gunFeet, up = 4 * w * (1 - w);
            int lead = oneHand ? 0 : 1; float front = longArm ? 3.1f : oneHand ? 1.7f : 2.4f, back = longArm ? 2.9f : oneHand ? 1.8f : 2.1f;
            foot[lead][2] -= front * w; foot[1 - lead][2] += back * w; foot[lead][1] += .8f * up;
            foot[0][0] += .85f * w; foot[1][0] -= .85f * w;
        }
        // (dark.melee) the stance's feet and a kick's or a knee's leg, where the pose owns them
        if (a.mW > 0.001f && a.restraint == 0) for (int k = 0; k < 2; k++) {
            float w = a.mW * a.mFootW[k];
            if (w <= 0.001f) continue;
            float sideK = k == 0 ? 1 : -1;
            foot[k] = lerp(foot[k], new float[]{sideK * (hipX + a.mFoot[k * 3]), a.mFoot[k * 3 + 1], a.mFoot[k * 3 + 2]}, w);
        }
        // Blend the last stride into the fighting stance. Release the filter as
        // soon as the foot lifts so a kick reaches its authored contact on time.
        for (int k = 0; k < 2; k++) {
            if (a.mW <= 0.001f || !grounded || a.restraint != 0 || foot[k][1] > 2) {
                st.stanceFoot[k] = null;
                continue;
            }
            if (st.stanceFoot[k] != null) foot[k] = lerp(st.stanceFoot[k], foot[k], 1 - (float) Math.exp(-55 * dt));
            st.stanceFoot[k] = foot[k];
        }
        // David: back on the wall, feet out in front of you, one of 'em pulled in. Leanin' on nothin' with your feet together's just fallin' slow
        float wallLean = a.act == rpg.actor.Act.LEAN && grounded && !walking && st.seat < .01f ? smooth(a.actNow(time)) : 0;
        if (wallLean > 0) { foot[1] = lerp(foot[1], new float[]{-hipX - .5f, 0, -2.6f}, wallLean); foot[0] = lerp(foot[0], new float[]{hipX + .4f, 0, .4f}, wallLean); }
        // seated: the feet set forward under the table, the knees bent over the bench's edge
        if (st.seat > 0.001f && grounded) for (int k = 0; k < 2; k++) foot[k] = lerp(foot[k], new float[]{(k == 0 ? 1 : -1) * (hipX + 0.4f), 0, -5.2f}, st.seat);
        if (st.groove > 0) for (int k = 0; k < 2; k++) {
            float hop = Math.max(0, (float) Math.sin(grooveAt + (k == 0 ? 0 : Math.PI))), out = (k == 0 ? 1 : -1) * (hipX + .5f + .9f * hop * wild);
            foot[k] = lerp(foot[k], new float[]{out, 1.3f * hop * wild, a.id % 2 == 0 ? -1.1f * hop : .5f * hop}, st.groove);
        }
        if (!grounded) {   // tucked in the air
            float t = Math.min(1, st.airT * 5);
            foot[0] = new float[]{hipX, 4.5f * t, -2.5f * t};
            foot[1] = new float[]{-hipX, 3.0f * t, 1.5f * t};
        }

        if (a.traversal != null) {
            var motion = a.traversal; var anchor = motion.anchor;
            float wallWeight = anchor.vault()
                    ? smooth(clamp((motion.progress - motion.reachEnd + .06f) / 0.22f, 0, 1)) * smooth(clamp((motion.mantleEnd + 0.12f - motion.progress) / 0.24f, 0, 1))
                    : clamp((motion.progress - motion.reachEnd * 0.5f) / (motion.reachEnd * 0.5f), 0, 1) * clamp((motion.hangEnd + 0.08f - motion.progress) / 0.08f, 0, 1);
            float landingWeight = smooth(clamp((motion.progress - motion.mantleEnd) / (1 - motion.mantleEnd), 0, 1));
            for (int k = 0; k < 2; k++) {
                float side = (k == 0 ? 1 : -1) * hipX * Body.PX;
                // a vault tucks the feet up level with the top as the body goes over; a climb sets them against the wall
                // (0.2.9) hanging: the feet scuff along the wall after the hands while shimmying, and hang a little loose
                // (0.3.0) the legs trail the way it goes and swing a little with each reach, settling when it stops
                float sv = motion.shimmyV / Traversal.SHIMMY_SPEED;
                float scuff = sv * 0.08f * (float) Math.sin(motion.shimmy * Math.PI + (k == 0 ? 0.6f : 0.6f + Math.PI)) - sv * 0.07f;
                float hangDrop = motion.hold ? 0.05f + 0.02f * (float) Math.sin(motion.holdT * 1.7f + k) : 0;
                float[] wallFoot = toFigure(a, anchor.handX() + anchor.nx() * 0.07f + rx * (side + scuff), anchor.vault() ? anchor.top() + 0.06f : anchor.top() - a.height * 0.75f - hangDrop, anchor.handZ() + anchor.nz() * 0.07f + rz * (side + scuff));
                // sat over it with the feet out ahead. left to trail they go clean through his own arse and the knees spin round
                if (anchor.vault()) { wallFoot[2] = Math.min(wallFoot[2], -6.2f - (k == 0 ? 0 : .8f)); wallFoot[1] = Math.min(wallFoot[1], b.hipY() - 1.2f); }
                float[] landing = toFigure(a, anchor.landX() + rx * side, anchor.landY(), anchor.landZ() + rz * side);
                foot[k] = lerp(lerp(foot[k], wallFoot, wallWeight), landing, landingWeight);
            }
        }

        // on to the wall, over it and off again: legs have weight, they swing to where they're going
        {
            if (a.traversal != null) st.climbSeen = time;
            float hold = time < st.climbSeen ? 0 : 1 - smooth(clamp01((float) (time - st.climbSeen - .1) / .3f));
            boolean fresh = time - st.footSeen > .1 || time < st.footSeen;
            for (int k = 0; k < 2; k++) {
                float[] want = foot[k];
                if (hold <= 0 || fresh || st.footWas[k] == null) {
                    st.footVel[k] = fresh || st.footWas[k] == null || dt < 1e-4f ? new float[3] : add(new float[3], sub(want, st.footWas[k]), 1 / dt);
                } else {
                    float w = 20;
                    int steps = Math.max(1, (int) Math.ceil(dt / .008f)); float h = dt / steps;
                    float[] at = st.footWas[k].clone(), v = st.footVel[k];
                    for (int s = 0; s < steps; s++) for (int c2 = 0; c2 < 3; c2++) { v[c2] += (w * w * (want[c2] - at[c2]) - 2 * w * v[c2]) * h; at[c2] += v[c2] * h; }
                    foot[k] = lerp(want, at, hold);
                }
                st.footWas[k] = foot[k].clone();
            }
            st.footSeen = time;
        }
        // (0.3.0, gamefixes: ladders) on a ladder the feet stand on its rungs: each held on one while the body rises past it,
        // then lifted (heel out, knee up) two rungs on - the right foot with the left hand, the left with the right
        // (0.3.0, gamefixes: riding) astride: the knees out round the barrel, the feet down in the stirrups a little ahead
        // (0.3.6) in this mount's own stirrups, hung outside its barrel (Riding.place), so the legs go round it, not through it
        if (a.riding != 0) for (int k = 0; k < 2; k++) foot[k] = a.stirrupX > 0 ? new float[]{(k == 0 ? 1 : -1) * a.stirrupX, a.stirrupY, a.stirrupZ} : new float[]{(k == 0 ? 1 : -1) * (hipX + 3.4f), 3.2f, -1.4f};
        // (0.3.9, gamefixes: mounting) climbing up: each foot where the climb has it (Riding.climbPose) - the near one up
        // into its iron, the far one pushing off the ground and swung over the croup
        // (0.3.9) and in the saddle the irons are held where they hang in the world (Riding.stirrups), so a rider turned in
        // the saddle to strike or shoot keeps the feet in them
        if (a.riding != 0 && (a.mountPhase < 1 || a.mountFeet[1] != 0 || a.mountFeet[4] != 0)) for (int k = 0; k < 2; k++) foot[k] = toFigure(a, a.mountFeet[k * 3], a.mountFeet[k * 3 + 1], a.mountFeet[k * 3 + 2]);
        // (0.3.4, gamefixes: swimming) in deep water the legs work: flat out, a flutter kick from the hips (two beats to
        // each arm's stroke, the legs long and close); afloat, an eggbeater - each foot circling under the body, knees bent,
        // the two half a turn apart; hauling out, both feet kick down hard for the push. The whole figure is laid down by
        // the drawing (Gfx, Actor.swimTilt), so these are the strokes in the body's own frame.
        if (a.swimMode >= rpg.actor.Swimming.TREAD) {
            float ph = (float) (a.swimStroke * 2 * Math.PI);
            for (int k = 0; k < 2; k++) {
                float sgn = k == 0 ? 1 : -1, opp = k == 0 ? 0 : (float) Math.PI;
                float[] tread = {sgn * (hipX + 1.2f + 1.3f * (float) Math.cos(ph + opp)), 3.6f + 1.4f * (float) Math.sin(ph + opp), -0.8f + 1.8f * (float) Math.sin(ph + opp + 1.2f)};
                float beat = (float) Math.sin(ph * 2 + opp);
                float[] kick = {sgn * (hipX * 0.8f), 1.1f + 0.9f * Math.max(0, beat), 1.2f + 3.6f * beat};
                float[] haul = {sgn * (hipX + 0.5f), 1.5f + 2.5f * (float) Math.max(0, Math.sin(ph * 3 + opp)), 2.5f};
                foot[k] = a.swimMode == rpg.actor.Swimming.HAUL ? haul : lerp(tread, kick, a.swimPose);
            }
        }
        if (onLadder(a) || a.climb != null) for (int k = 0; k < 2; k++) {
            foot[k] = lerp(foot[k], ladderLimb(a, k == 0 ? 1 : -1, false, hipX), ladderWeight(a, false, k == 0 ? 1 : -1));
            // climbing out at the top: a knee comes up onto the ledge, then the other foot follows it over
            var climbing = a.climb;
            if (climbing != null && climbing.phase == rpg.actor.Ladders.Phase.TOP_OUT) {
                float u = climbing.t / climbing.duration, over = clamp((u - (k == 0 ? 0.35f : 0.55f)) / 0.3f, 0, 1);
                float side = (k == 0 ? 1 : -1) * hipX * Body.PX;
                float[] ledge = toFigure(a, climbing.ox + (float) Math.cos(a.yaw) * side, climbing.oy + 0.02f, climbing.oz - (float) Math.sin(a.yaw) * side);
                foot[k] = lerp(foot[k], ledge, smooth(over));
            }
        }

        // ---- the hips: the planted legs' reach (an inverted pendulum: highest over the foot), on a damped spring
        float sway = 0;
        int planted = 0;
        // Stand up over the planted leg. Sat at the stride's full bend the whole way through, everybody walked like they'd shat themselves.
        // David: standin' still is standin' up. A third of a pixel short put a thirty degree bend in every knee in town and lifted their heels off the floor
        float tall = (1 - Math.min(1, st.amp * 1.4f)) * (1 - runF);
        float want = b.hipY() - 0.35f + .29f * tall - strideBend + (WALK_BEND * .9f + .22f) * Math.min(1, st.amp * 1.4f) * (1 - runF);
        for (int k = 0; k < 2; k++) {
            if (!st.stance[k] || !grounded) continue;
            planted++;
            float hx = (k == 0 ? hipX : -hipX) - foot[k][0], hz = foot[k][2];
            float d2 = hx * hx + hz * hz, L = legLen - 0.15f + .11f * tall;
            // a planted foot left beyond the leg's comfortable reach does not pull the hips to the ground: the leg goes
            // straight toward it (the IK takes it from there) until the stride lifts it
            float hd = Math.min((float) Math.sqrt(d2), L * 0.95f);
            want = Math.min(want, (float) Math.sqrt(L * L - hd * hd) + foot[k][1]);
        }
        // the weight goes over the standing foot
        if (planted == 1) {
            // Follow the free ankle through single support, including shortened starts.
            float support = walking ? (float)Math.sin(Math.PI * st.swing[st.stance[0] ? 1 : 0]) : 1;
            sway = (st.stance[0] ? .66f : -.66f) * support;
        }
        // a limp: the weight comes down hard and short on a hurt leg - the hips drop and lurch over it
        if (planted == 1 && walking) { float limp = st.stance[0] ? hurtLegR : hurtLegL; want -= limp * 2.7f * st.amp; sway *= 1 + limp * 0.8f; }
        sway *= (1 - runF * 0.6f) * styleSway;
        st.sway += (sway * Math.min(1, st.amp + 0.3f) - st.sway) * (1 - (float)Math.exp(-12 * dt));
        // the pendulum rides down between the feet only so far: a stride is not a lunge
        if (grounded && (runF < 0.5f || !walking)) want = Math.max(want, hipFloor - 1.7f * Math.abs(st.limp));   // a bad leg's allowed to give
        // nor is a run: the reaching leg straightens toward a long stride rather than dragging the hips down into a lunge
        // (0.1.8: the jog and sprint were run crouched low, every stride a lunge)
        // (0.2.1) and higher still: a run is carried tall, the dip between footfalls a pixel, not two
        // (0.2.3) a run is carried taller again: hips a pixel under standing, the knees soft, not sat into
        // (0.3.0, gamefixes: the runs 2/5) higher again: carried at standing height, the planted leg nearly straight
        // under the body at mid-stance - the old floor let the stride's reach pull the runner down into a crouch-run
        else if (grounded) want = Math.max(want, b.hipY() - 0.18f - strideBend * 0.12f - 0.08f * (1 - runF));
        want -= st.land * 2.6f + crouch + runF * 0.05f;
        // David: feet out front already brought the hips down, then the sit took 'em down again, so everybody sat an inch inside the bench
        if (st.seat > .001f && grounded) want += (rpg.objects.Furniture.SEAT / Body.PX + .2f - want) * st.seat;
        if (wallLean > 0) want = Math.min(want, b.hipY() - .06f - .95f * wallLean);
        if (!grounded) want = b.hipY();
        if (st.hipH < 0) st.hipH = want;
        // Exact critically damped response for this frame's target. Explicit Euler integration
        // becomes unstable at long render frames (w0 * dt > ~0.8), throwing the hips upward.
        float w0 = 26f + 12f * Math.min(1, st.amp) * (1 - runF);   // quick enough to rise over every step of a walk, not average them into a crouch
        float offset = st.hipH - want, j = st.hipV + w0 * offset;
        float decay = (float) Math.exp(-w0 * dt);
        st.hipH = want + (offset + j * dt) * decay;
        st.hipV = (st.hipV - w0 * j * dt) * decay;
        pelvis[0] = st.sway; pelvis[1] = st.hipH; pelvis[2] = -a.mShift * a.mW + 2.6f * wallLean;
        if (handFar > 0) { pelvis[2] -= 2.8f * handFar; pelvis[0] += 1.6f * handFar * handSide; }   // a bit far off: the weight goes over the front foot
        if (entry > 0) pelvis[2] -= 4.6f * entry * Math.max(0, swingR);   // it's the hips that open the door
        // (0.3.0) the rider rises and settles with the mount's stride (posting at the trot, rocking at the canter and gallop)
        if (a.riding != 0) { float ride = clamp01(a.rideSpeed / 3f); pelvis[1] += ride * 0.5f * (0.35f + 0.25f * clamp01(a.rideSpeed / 9f)) * (float) Math.abs(Math.sin(a.rideGait)); pelvis[0] = 0; }
        debugA = want; debugB = (st.stance[0] ? 1 : 0) + (st.stance[1] ? 2 : 0) + (walking ? 4 : 0) + st.land * 10;

        // ---- the torso: lean with speed and acceleration, roll into turns, counter-turn against the stride, breathe
        float stride = (footFwd[0] - footFwd[1]) / Math.max(1, legLen * 0.6f);   // + right foot ahead
        float gaitTwist = (0.1f + 0.05f * runF) * clamp(stride, -1.2f, 1.2f) * st.amp * styleTwist;
        float lean = (0.03f + 0.05f * runF + 0.07f * sprintF) * st.amp * -st.dz + st.accLean + extraLean + 0.012f * (float) Math.sin(time * 1.7 + a.id) + styleLean;
        var intox=a.intoxication;
        if(intox!=null && intox.expressive(a)) {
            roll+=intox.roll();
            lean-=intox.nod()*.42f;
        }
        // (0.2.3, gamefixes: the sheathe 2/10) the body takes part: the shoulders turn toward the sheath and dip to it as
        // the hand goes there, and come back round with the draw
        float shS = (float) ((time - a.sheatheAt) / a.sheatheTime());
        if (shS >= 0 && shS < 1 && a.sheathable() && gunNow == null) {
            float bodyIn = (float) Math.sin(Math.PI * clamp01(shS));
            boolean hip = a.main() != null && !a.main().twoHanded() && a.main().family != Family.BOW && a.main().family != Family.CROSSBOW && a.main().family != Family.SPEAR && a.main().family != Family.HALBERD;
            extraTwist += (hip ? 0.28f : -0.16f) * bodyIn;
            lean += (hip ? 0.1f : 0.04f) * bodyIn;
        }
        // (0.2.9, gamefixes: the shoulder charge at Agility 10) the sprint is carried lower and squarer into the stride: the
        // trunk pitched further over the hips, the left shoulder brought round to lead, the arms pumping short and tight
        st.charge += ((a.charging ? sprintF : 0) - st.charge) * Math.min(1, dt * 6);
        float chargeF = st.charge;
        // (0.3.1, gamefixes: the charge's carriage) further over - the trunk driving low into the run like a shoulder
        // going into a door - and the leading shoulder dropped and brought round
        lean += 0.3f * chargeF;
        roll -= 0.1f * chargeF;
        // (0.3.2, gamefixes: polish the charge) each footfall drives the shoulder on: the trunk dips a little further over
        // the planted foot and comes up through the push-off, twice a stride, so the run reads as pushing, not floating
        lean += 0.07f * chargeF * (float) Math.max(0, Math.sin(st.phase * Math.PI * 4));
        // (0.3.1) climbing out at the top of a ladder: the chest goes forward over the ledge as the hands push down on
        // it, and straightens as the body stands up on it
        if (a.climb != null && a.climb.phase == rpg.actor.Ladders.Phase.TOP_OUT) {
            float u = a.climb.t / a.climb.duration;
            lean += 0.55f * (float) Math.sin(Math.PI * clamp01((u - 0.1f) / 0.85f));
        }
        extraTwist += 0.34f * chargeF;
        // (0.3.4) a swimmer's body rolls toward each stroking arm
        if (a.swimPose > 0.01f) extraTwist += 0.42f * a.swimPose * (float) Math.sin(a.swimStroke * 2 * Math.PI);
        if (a.sharkHold > 0) {
            roll += a.sharkHold*.32f*(float)Math.sin(time*11);
            extraTwist += a.sharkHold*.38f*(float)Math.sin(time*8);
        }
        // the trunk's part in a gesture or a habit: back in a laugh or a stretch, in close for a whisper
        float company = gesture(a, time), habit = habit(who, time);
        if (company > 0) switch (a.reply) {
            case LAUGH -> lean += company * (-0.25f + 0.08f * (float) Math.sin((time - a.replyAt) * 15));
            case WHISPER -> lean += 0.24f * company;
            case ARGUE -> { lean += 0.09f * company; extraTwist += 0.1f * company * (float) Math.sin((time - a.replyAt) * 7.5); }
            case POINT -> extraTwist += 0.16f * company;
            case DOUBLE -> lean += company * (.78f + .07f * (float) Math.sin((time - a.replyAt) * 11));
            case BACKOFF -> lean -= .24f * company;
            case TURNAWAY -> { extraTwist += .85f * company * (a.id % 2 == 0 ? 1 : -1); lean += .16f * company; }
            case WAVEOFF -> { lean -= .1f * company; extraTwist -= .22f * company; }
            default -> {}
        }
        if (habit > 0) switch (who.habit) {
            case STRETCH -> { lean -= 0.15f * habit; roll += 0.07f * habit * (float) Math.sin((time - who.habitAt) * 1.9); }
            case YAWN -> lean -= 0.06f * habit;
            case LOOKOUT -> { lean += 0.05f * habit; extraTwist += 0.2f * habit * (float) Math.sin((time - who.habitAt) * 1.7); }
            case BELT, PARADE -> { float hb = (float) (time - who.habitAt); lean += habit * (-.05f + .035f * (float) Math.sin(hb * 1.5)); }   // rocking on the heels
            case SCAN -> extraTwist += .22f * habit * (float) Math.sin((time - who.habitAt) * 1.05);
            case SHRUG -> roll += .1f * habit * (float) Math.sin((time - who.habitAt) * 4.4);
            case ROLLNECK, FOLD -> lean -= .06f * habit;
            case NOTES, MAGCHECK, CUFFS, RING -> lean += .05f * habit;
            case PINCH -> { lean += .07f * habit; roll += .04f * habit * (float) Math.sin((time - who.habitAt) * 7); }
            case DUSTOFF -> extraTwist += .12f * habit;
            case HITCH -> lean += .08f * habit;
            case DARE -> { boolean demon = a.gaitStyle == Gait.Style.DEMONIOS; lean += habit * (demon ? -.16f : a.gaitStyle == Gait.Style.KINFOLK ? .1f : -.05f); if (!demon) roll += .06f * habit; }
            case MOURN -> lean += (a.gaitStyle == Gait.Style.YAKUZA ? .5f : .16f) * habit;
            case BOW -> lean += .34f * smooth(clamp01((float) (time - who.habitAt) / .5f)) * habit;
            default -> {}
        }
        float acting = a.actNow(time), actT = (float) (time - a.actAt);
        if (acting > 0) switch (a.act) {
            case SHIVER -> { lean += .15f * acting; roll += .02f * acting * (float) Math.sin(time * 41); extraTwist += .035f * acting * (float) Math.sin(time * 47); }
            case COVER -> { lean += .2f * acting; roll += .012f * acting * (float) Math.sin(time * 38); }
            case STRUT -> { lean -= .15f * acting; extraTwist += .16f * acting * (float) Math.sin(st.phase * Math.PI * 2); }
            case TIPTOE -> { lean += .24f * acting; roll += .05f * acting * (float) Math.sin(st.phase * Math.PI * 2); }
            case ARGUE -> { lean += acting * (.09f + .07f * (float) Math.sin(actT * 7)); extraTwist += .16f * acting * (float) Math.sin(actT * 4.6f); }
            case EXPLODE -> { lean += acting * (.3f * hit(actT, 1.4f) + .05f); roll += .05f * acting * (float) Math.sin(actT * 27); }
            case STERN -> lean -= .05f * acting;
            case FIST -> { lean += .13f * acting; extraTwist += .07f * acting * (float) Math.sin(actT * 13); }
            case HAT -> lean += .1f * acting; case LEAN -> lean -= .3f * acting; case READ, CUFFS -> lean += .05f * acting; case OVERHEAD -> lean += .06f * acting * (1 - smooth(clamp01((actT - .85f) / .5f)));
            case DIZZY -> { roll += .2f * acting * (float) Math.sin(actT * 5); lean += .13f * acting * (float) Math.cos(actT * 4.1f); }
            case BONK -> { lean -= .3f * acting * (float) Math.exp(-actT * 1.5f); roll += .06f * acting * (float) Math.sin(actT * 9); }
            case STAMP, PEEK -> lean += .1f * acting;
            default -> {}
        }
        float twist = gaitTwist + extraTwist + sideTurn;
        float[] tm = seg[CharModel.Seg.TORSO.ordinal()];
        identity(tm);
        translate(tm, pelvis[0], pelvis[1], pelvis[2]);
        rotY(tm, twist); rotX(tm, -lean); rotZ(tm, roll - st.sway * 0.03f);
        torsoRight[0] = tm[0]; torsoRight[1] = tm[1]; torsoRight[2] = tm[2];
        torsoUp[0] = tm[4]; torsoUp[1] = tm[5]; torsoUp[2] = tm[6];
        torsoBack[0] = tm[8]; torsoBack[1] = tm[9]; torsoBack[2] = tm[10];
        // ---- the head: on the neck, steady against the shoulders, turned toward where the actor looks
        float look = wrap(a.aimYaw - yaw);
        look = clamp(look, -1.2f, 1.2f);
        if (a.mLookW > 0) look += (clamp(wrap(a.mLook - yaw), -1.2f, 1.2f) - look) * a.mLookW * a.mW;   // Chris: eyes on the bloke who's swinging at you, not on the camera
        // (gamefixes) eyes on a phone held up: the head stays on the screen, not on where the camera turns
        float onPhone = clamp01(a.phoneUp);
        look *= 1 - onPhone;
        // (dark.law.Arrests) held or cuffed, the neck is not free to follow the camera: the head stays over the shoulders,
        // glancing back at most a quarter turn, and tossed side to side as they fight the hold
        if ((a.restraint == Actor.HELD || a.restraint == Actor.CUFFED) && a.restraintBlend > 0) {
            float heldLook = clamp(look, -0.45f, 0.45f) * 0.6f + 0.38f * a.struggle * (float) Math.sin(time * 2.3 + a.id % 7);
            look += (heldLook - look) * clamp01(a.restraintBlend);
        }
        float peek = a.glanceFor > 0 ? ease((float) (time - a.glanceAt), a.glanceFor) : 0;
        if (peek > 0) look += (clamp(wrap((float) Math.atan2(-(a.glanceX - a.x), -(a.glanceZ - a.z)) - yaw), -1.35f, 1.35f) - look) * peek;
        float headGo = (look - st.headYaw) * Math.min(1, dt * 10); st.headYaw += headGo; if (dt > 1e-4f) a.acting = Math.max(a.acting, .15f * Math.abs(headGo) / dt);
        float[] hm = seg[CharModel.Seg.HEAD.ordinal()];
        System.arraycopy(tm, 0, hm, 0, 16);
        translate(hm, 0, b.neckY() - b.hipY(), 0);
        rotZ(hm, -(roll - st.sway * 0.03f) * 0.8f);
        rotX(hm, lean * (0.7f + 0.3f * st.crouchBlend));
        rotX(hm, -styleHead);
        // (0.3.2) charging, the chin is tucked behind the shoulder but the eyes stay up on what is ahead
        rotX(hm, -0.32f * st.charge);
        rotY(hm, -twist * 0.9f + st.headYaw);
        rotX(hm, clamp(a.pitch * 0.7f, -0.7f, 0.7f) * (1 - onPhone));
        // (0.4.0) the head's answer to a blow
        if (a.mW > 0) { rotY(hm, a.mTurn * a.mW); rotX(hm, a.mNod * a.mW); rotZ(hm, a.mTilt * a.mW); }
        if (st.hitNod != 0 || st.hitTilt != 0) { rotX(hm, st.hitNod); rotZ(hm, -st.hitTilt); }
        // (0.3.4) in the rain the head is ducked a little under the hand
        if (a.rainCover > 0.01f) rotX(hm, -0.18f * a.rainCover);
        if (acting > 0) switch (a.act) {   // look at your own hands
            case READ -> rotX(hm, -.44f * acting); case CUFFS -> rotX(hm, -.5f * acting); case LEAN -> rotX(hm, -.1f * acting);
            case OVERHEAD -> rotX(hm, -.34f * acting * smooth(clamp01(actT / .4f)) * (1 - smooth(clamp01((actT - .8f) / .4f)))); default -> {}
        }
        float eyesDown = a.using(time);
        if (eyesDown > 0) rotX(hm, -eyesDown * (a.use == Actor.Use.CURL ? .04f : Math.clamp((a.y + a.height * .8f - a.useY) * .42f, -.25f, .42f)));
        // Adam: hurt, it hangs, comes up when it gets him, and goes down again for a look at his hand
        if (hurting > 0 || peeks > 0) { rotX(hm, -hurting * (.16f + .1f * (float) Math.sin(time * 1.3 + a.id) - .3f * stitch) - .22f * peeks); rotY(hm, hurting * .13f * (float) Math.sin(time * .9 + a.id)); }
        // (0.5.1) bowed by a loss: the head hangs
        if (a.grief > 0.01f) rotX(hm, -0.34f * a.grief);
        // (gamefixes) looking at a phone held up: the head bows a little to the screen
        if (who!=null && (who.leisure==rpg.ai.Npc.Leisure.READ || who.leisure==rpg.ai.Npc.Leisure.MAP)) {
            rotX(hm,-.36f*who.leisureBlend);
            rotY(hm,.13f*who.leisureBlend*(float)Math.sin(2*who.leisureTime));
        }
        float nod = (float) (time - a.nodAt);
        if (nod >= 0 && nod < .6f) rotX(hm, -.34f * (float) Math.sin(Math.PI * nod / .6));
        if(moves(a)) {
            float beat=(float)(time-a.replyAt);
            if(company>0 && a.reply==rpg.ai.Npc.Reply.LAUGH) rotX(hm,company*(.36f+.1f*(float)Math.sin(beat*15)));
            else if(company>0 && a.reply==rpg.ai.Npc.Reply.DOUBLE) rotX(hm,company*(-.2f+.12f*(float)Math.sin(beat*11)));
            else if(company>0 && a.reply==rpg.ai.Npc.Reply.TURNAWAY) rotX(hm,-.3f*company);
            else if(company>0 && a.reply==rpg.ai.Npc.Reply.WHISPER) { rotX(hm,-.1f*company); rotZ(hm,.14f*company); }
            else if(company>0 && a.reply==rpg.ai.Npc.Reply.ARGUE) rotX(hm,-.08f*company*(float)Math.abs(Math.sin(beat*7.5)));
            else if(beat>=0 && beat<1.2f && a.reply.seconds<1.3f) {
                float pulse=(float)Math.sin(Math.PI*beat/1.2);
                if(a.reply==rpg.ai.Npc.Reply.SHAKE) rotY(hm,.32f*pulse*(float)Math.sin(beat*13));
                else rotX(hm,-.19f*pulse*(float)Math.sin(beat*8));
            }
        }
        if(habit>0) {
            float beat=(float)(time-who.habitAt);
            switch(who.habit) {
                case STRETCH -> rotX(hm,.3f*habit);
                case WRIST -> { rotX(hm,-.42f*habit); rotY(hm,.22f*habit); }
                case NECK -> { rotX(hm,-.26f*habit); rotZ(hm,habit*(-.14f+.2f*(float)Math.sin(beat*2.6))); }
                case YAWN -> rotX(hm,.24f*habit);
                case LOOKOUT -> rotY(hm,.45f*habit*(float)Math.sin(beat*1.7));
                case SCAN -> rotY(hm,.62f*habit*(float)Math.sin(beat*1.05));
                case NOTES -> rotX(hm,habit*(-.4f+.34f*smooth(clamp01((float)Math.sin(beat*1.15)*3-2))));   // looks up now and then
                case RADIO -> { rotX(hm,-.12f*habit); rotZ(hm,.2f*habit); rotY(hm,.3f*habit); }
                case MAGCHECK, CUFFS, RING, LAPEL -> rotX(hm,-.36f*habit);
                case CAP, HITCH -> rotX(hm,-.16f*habit);
                case DUSTOFF -> { rotY(hm,.5f*habit); rotX(hm,-.18f*habit); }
                case ROLLNECK -> { rotZ(hm,.3f*habit*(float)Math.sin(beat*2.4)); rotX(hm,.16f*habit*(float)Math.cos(beat*2.4)); }
                case KNUCKLES, COLLAR -> rotX(hm,.1f*habit);
                case PINCH -> rotZ(hm,.12f*habit*(float)Math.sin(beat*7));
                case DARE -> { rotX(hm,(a.gaitStyle==Gait.Style.DEMONIOS?.26f*(.55f+.45f*(float)Math.sin(beat*3.1)):.1f)*habit); rotZ(hm,(a.gaitStyle==Gait.Style.KINFOLK?.17f:0)*habit); }
                case MOURN -> rotX(hm,-.42f*habit);
                default -> {}
            }
        }
        if(intox!=null && intox.expressive(a)) {
            rotX(hm,intox.nod()); rotY(hm,intox.turn()); rotZ(hm,intox.roll());
        }
        if (a.smoking!=null && a.smoking.age<2.2f)
            rotX(hm,-.32f*(float)Math.sin(Math.PI*a.smoking.age/2.2));
        if (a.phoneUp > 0.01f && !a.phoneEar && (who==null || who.leisure!=rpg.ai.Npc.Leisure.SELFIE)) rotX(hm, -0.3f * a.phoneUp * a.phoneUp * (3 - 2 * a.phoneUp));
        // (0.3.4) laid flat in the water, the chin comes up so the eyes look ahead along the stroke
        if (a.swimPose > 0.01f) rotX(hm, a.swimPose * (0.95f - clamp(a.pitch * 0.7f, -0.7f, 0.7f)));
        // cheek on the stock for a long gun; behind a pistol the chin tucks and the head stays bloody upright
        if (held != null && held.family == Family.CROSSBOW && a.cs.aim > 0.01f) {
            float weld = Math.min(1, a.cs.aim) * (a.cs.reload > 0 && gunNow == null ? 0.3f : 1) * (a.gunReloadU(time) >= 0 ? .3f : 1);
            if (gunNow == null || longArm) { translate(hm, .9f * weld, -.55f * weld, -.7f * weld); rotZ(hm, -.10f * weld); rotX(hm, -.05f * weld); }
            else if (!oneHand) { translate(hm, .25f * weld, -.45f * weld, -.6f * weld); rotX(hm, -.05f * weld); }
            else if (a.gaitStyle == Gait.Style.KINFOLK) rotZ(hm, .11f * weld);
        }
        if (gunHit > 0) { translate(hm, 0, 0, .35f * gunHit); rotX(hm, .05f * gunHit); }
        // a look down at where it's going
        if (fumble > 0) { rotY(hm, (digLong || drawFrom(a.gaitStyle) == HIP ? -.34f : .06f) * fumble); rotX(hm, -.26f * fumble); }
        float[] e = point(hm, 0, b.eyeY() - b.neckY(), -b.head[2] / 2f + 0.5f);
        mouthAt = point(hm, 0, b.eyeY() - b.neckY() - 2.2f, -b.head[2] / 2f - 0.2f);
        eye[0] = e[0]; eye[1] = e[1]; eye[2] = e[2];
        // ---- the legs (knees forward of the line from hip to foot)
        float hipTwist = -0.6f * gaitTwist + sideTurn * 0.75f + a.mHip * a.mW;   // Chris: a punch starts at the hips. ours started at the wrist
        // on the knees (a held suspect made to kneel, an officer across a back, someone praying): the feet go back behind
        // under the shins and the knees come down to the ground (the officer's off knee stays up, a foot planted)
        boolean kneelWant = a.restraint != 0 && a.restraintBlend > 0.5f && (a.restraint != Actor.HOLDING && a.restraintStyle == Actor.R_KNEEL || a.restraint == Actor.HOLDING && a.restraintStyle == Actor.R_PRONE) || a.ducked > .5f || st.pray > 0.6f || st.tend > 0.6f || st.gunKneel > .35f;
        float kneelBlend = 1 - (float) Math.exp(-9 * dt);
        for (int k = 0; k < 2; k++) {
            int side = k == 0 ? 1 : -1;
            float cs = (float) Math.cos(hipTwist), sn = (float) Math.sin(hipTwist);
            float[] hip = {pelvis[0] + side * hipX * cs, pelvis[1], pelvis[2] - side * hipX * sn};
            float[] target = foot[k];
            // (the holding officer and the medic keep one knee up, that foot planted: the near leg down, the far one braced)
            // Preserve each foot's role through release and changes of support.
            boolean shooting = st.gunKneel > .35f && st.tend <= .6f && a.restraint == 0;   // that one's got his left foot out in front
            boolean brace = (a.restraint == Actor.HOLDING || st.tend > .6f && a.restraint == 0)
                    && k == (a.restrainSide >= 0 || a.restraint == 0 ? 0 : 1) || shooting && k == 1;
            st.kneelDown[k] += ((kneelWant && !brace ? 1 : 0) - st.kneelDown[k]) * kneelBlend;
            st.kneelBrace[k] += ((kneelWant && brace ? 1 : 0) - st.kneelBrace[k]) * kneelBlend;
            float kd = st.kneelDown[k], kb = st.kneelBrace[k];
            if (kd + kb > .001f) target = new float[]{target[0], target[1] + .7f * kd,
                    target[2] + (hip[2] - target[2]) * (kd + kb) + L_LEG2 * (.92f * kd - .55f * kb)};
            float[] d = sub(target, hip);
            float dd = len(d);
            // Smooth the last few millimetres of extension. A hard clamp
            // reverses knee velocity in one sample as a planted leg unlocks.
            float softness = walking ? .42f * (1-runF) + 1.05f * runF : 0;
            float limit = legLen - .02f;
            if (k == 0) a.footSlip = 0;
            if (st.stance[k] && dd > limit) a.footSlip = Math.max(a.footSlip, (dd - limit) * Body.PX);
            if (dd > limit - softness) {
                float reach = softness==0 ? limit : limit - softness *
                        (float)Math.exp(-(dd-limit+softness)/softness);
                target = add(hip,d,reach/dd);
            }
            // Bend in the pelvis's sagittal plane. The pole follows a rising
            // ankle through horizontal without reversing when the heel lifts.
            float[] axis = norm(sub(target, hip));
            float[] right = {cs, 0, -sn};
            float[] pole = norm(add(cross(right, axis), right, side * .06f));
            // Let the knee lead a rising kick through horizontal without flipping the bend plane.
            float kickWeight = a.mW * a.mFootW[k];
            if (kickWeight > 0 && axis[2] < 0) {
                float kickLift = Math.min(1, -axis[2] * 3) * kickWeight;
                pole = norm(lerp(pole, norm(new float[]{side * (0.12f + Math.max(0, axis[1] + 0.35f)), -axis[2], Math.min(0, axis[1])}), kickLift));
            }
            if (kd > 0.001f) pole = norm(lerp(pole, new float[]{side * 0.08f, -0.25f, -1}, kd));
            // over a sill the knees come up in front, they don't fold the wrong way when the foot gets above the hip
            float tuck = st.climbSeen < 0 || time < st.climbSeen ? 0 : smooth(clamp01(1 - (float) (time - st.climbSeen) / .3f)) * smooth(clamp01((axis[1] + .75f) / .5f));
            if (tuck > 0) pole = norm(lerp(pole, new float[]{side * .1f, .75f, -.8f}, tuck));
            float[] knee = ik(hip, target, L_LEG1, L_LEG2, pole);
            bone(seg[(k == 0 ? CharModel.Seg.R_LEG_UP : CharModel.Seg.L_LEG_UP).ordinal()], hip, knee, right);
            bone(seg[(k == 0 ? CharModel.Seg.R_LEG_LO : CharModel.Seg.L_LEG_LO).ordinal()], knee, target, right);
        }
        // ---- the arms
        // (0.2.2) put away, what is equipped rides on the body and the arms are free; drawing or sheathing, the hand goes
        // to the item's place on the body and back, the item changing hands with the place halfway
        // (0.2.9) each hand on its own: a pair is taken one after the other (Actor.handPhase)
        boolean inHand = a.inHand(time, 0), offInHand = a.inHand(time, 1);
        ItemDef main = repairing(a)?Items.HAMMER:inHand ? a.main() : null, off = repairing(a)?null:offInHand ? a.off() : null;
        float sheathS = (float) ((time - a.sheatheAt) / a.sheatheTime());
        var stowed = a.stowing(time);
        if (stowed != null) main = stowed.def;
        boolean sheathing = sheathS >= 0 && sheathS < 1 && a.sheathable() || stowed != null;
        boolean bowEquipped = a.main() != null && a.main().family == Family.BOW;
        boolean bow = main != null && main.family == Family.BOW;
        boolean crossbow = main != null && main.family == Family.CROSSBOW;
        boolean twoGrip = main != null && main.twoHand && off == null && a.carryBody == 0 && a.traversal == null && !a.onLadder && !sheathing;
        st.bowRaise += ((bow && c.draw > 0 ? 1 : 0) - st.bowRaise) * (1 - (float) Math.exp(-18 * dt));
        st.guardRaise += ((c.blocking && main == null && off == null ? 1 : 0) - st.guardRaise) * (1 - (float) Math.exp(-22 * dt));
        float[] aim = {(float) Math.sin(st.headYaw) * -(float) Math.cos(a.pitch), (float) Math.sin(a.pitch), -(float) Math.cos(a.pitch) * (float) Math.cos(st.headYaw)};
        // the bow through the eyes (gamefixes: in first person the bow did not move): pushed out toward the target as the
        // string comes back, trembling a little and then more the longer full draw is held, and jumping forward and down
        // as the arrow leaves; a little bob with the stride
        if (bow && st.lastDraw > 0.2f && c.draw <= 0) st.loosedAt = time;
        st.heldFull = bow && c.draw >= 0.98f ? st.heldFull + dt : Math.max(0, st.heldFull - dt * 3);
        st.lastDraw = bow ? c.draw : 0;
        float kick = (float) Math.max(0, 1 - (time - st.loosedAt) / 0.35);
        float shake = Math.min(1, st.heldFull / 3f) * 0.35f + 0.04f;
        float swayR = shake * (float) (Math.sin(time * 7.3 + a.id) * 0.6 + Math.sin(time * 13.1) * 0.4);
        float swayU = shake * (float) (Math.sin(time * 6.1 + 1.3) * 0.6 + Math.sin(time * 11.7) * 0.4) + st.amp * 0.25f * (float) Math.sin(st.phase * Math.PI * 4);
        // aiming from the shoulder in third person (gamefixes: the drawing arm went through the chest): the line of the
        // shot runs past the right cheek - the string is drawn to it, a crossbow's stock is set under it - with 'perp' the
        // aim line's right, so the arms work either side of the body instead of across it
        float[] perp = norm(new float[]{-aim[2], 0, aim[0]});
        float[] cheek = add(add(add(point(tm, 0, b.neckY() - b.hipY(), 0), new float[]{0, 1, 0}, 2.0f), aim, 2.4f), perp, 4.4f);
        float swingAmp = (0.62f + 0.38f * runF) * st.amp;
        for (int h = 0; h < 2; h++) {
            int k = bow ? 1 - h : h;
            int side = k == 0 ? 1 : -1;
            boolean isMain = k == 0;
            float rainArm = 0;
            // The bow is in the support hand; the main hand draws its string. Crossbows keep their trigger grip.
            ItemDef holds = main != null && main.family == Family.BOW ? (isMain ? null : main) : isMain ? main : off;
            float[] shoulder = gunShoulder(tm, b, side, gunNow == null ? 0 : gunUp, longArm, oneHand, gunHit);
            float[] target, across = null;
            float[] dir = torsoDir(0.05f * side, 0.85f, -0.55f);   // where a held weapon points at rest: carried ahead, point up
            boolean attacking = mv != null && c.phase != Phase.IDLE && c.offHand != isMain;
            boolean bareGuard = st.guardRaise > 0.001f && main == null && off == null;
            boolean shieldSide = bareGuard || c.blocking && (isMain ? off == null : off != null && off.family == Family.SHIELD);
            // Bring camera-view shoulders forward so the fists can rise without exceeding the real arm lengths.
            // the arm swings with the opposite leg; a running arm is bent at the elbow
            // (0.2.2, gamefixes: the arms barely swung) the swing is the arm's own pendulum on the stride's clock - not read
            // off where the feet happen to stand, which a planted foot, a short step or a stop on the spot held still -
            // so it keeps its full arc through a short stride and eases out as the body comes to rest
            float armPh = (st.phase + (k == 0 ? 0 : 0.5f)) % 1f;
            float desiredSwing = walking ? -(float) Math.cos(2 * Math.PI * armPh) : 0;
            st.armSwing[k] += (desiredSwing - st.armSwing[k]) * (1 - (float) Math.exp(-18 * dt));
            float opp = st.armSwing[k];
            float theta = swingAmp * opp;
            // the free arm as a runner carries it (the old target pushed the hand straight out ahead at chest height, the
            // arm nearly straight - every running stride read as a jab): the upper arm swings from the shoulder, further
            // back than forward, and the elbow is held bent - a little at a walk, near a right angle at a run, closing as
            // the arm comes forward - so the hand arcs from beside the hip up to the chest and drifts in toward the
            // body's middle on the forward swing; the hand's place follows from those two angles
            // (0.2.1) a runner's arms pump: the old run swing (0.5 rad forward) left the forearm parked across the chest
            // (0.2.3) at a jog the forward swing stops at the ribs, the hand never out past the chest like a guard
            // (0.3.0, gamefixes: the runs) a fuller pump: the hand rises to the chin in front and drives back past the hip
            float fAmp = (0.5f + 0.18f * runF + 0.28f * sprintF) * st.amp * (1 - 0.35f * chargeF) * styleSwing, bAmp = (0.46f + 0.58f * runF + 0.32f * sprintF) * st.amp * (1 + 0.15f * chargeF) * styleSwing;
            // (taken against the torso's lean, so a sprinter's forward swing stays a forward swing in the world, not a
            // reach up past the chin)
            float phi = (opp >= 0 ? opp * fAmp : opp * bAmp) - lean * 0.8f;
            // the elbow near a right angle at a run - closing as the arm comes up, opening a little as it drives back
            float eps = 0.2f + runF * (1.12f + 0.32f * Math.max(0, opp) - 0.22f * Math.max(0, -opp) + 0.1f * sprintF) + 0.35f * chargeF + (gs.elbow + st.variant.elbow) * styleW + gs.runElbow * ownRun;
            float u1 = L_ARM1 * 0.99f, u2 = L_ARM2 * 0.99f;
            float hy = -(u1 * (float) Math.cos(phi) + u2 * (float) Math.cos(phi + eps));
            float hz = -(u1 * (float) Math.sin(phi) + u2 * (float) Math.sin(phi + eps));
            float hx = side * (0.75f + 0.25f * (1 - runF) - 0.45f * runF * Math.max(0, opp) + (gs.armOut + st.variant.armOut) * styleW + gs.runOut * ownRun);
            float[] rest = torsoPoint(shoulder, hx, hy, hz);
            // charging, the leading (left) arm is tucked in across the chest behind the shoulder that takes the contact
            // (0.3.1) braced: the elbow out, the forearm level across the front of the chest, the fist by the other shoulder
            if (k == 1 && chargeF > 0.01f && holds == null) rest = lerp(rest, torsoPoint(shoulder, -side * 2.4f, -3.0f, -4.2f), 0.85f * chargeF);
            // a hurt arm swings less, and a badly hurt one is held in against the body; so is the hand over a body wound
            float armHurt = k == 0 ? hurtArmR : hurtArmL;
            if (holds == null && armHurt > 0) rest = lerp(rest, torsoPoint(shoulder, -side * 1.6f, -7.2f, -3.6f), Math.min(1, armHurt * 1.2f));
            else if (holds == null && k == 1 && hurtBody > 0.3f) rest = lerp(rest, torsoPoint(shoulder, -side * 2.6f, -6.4f, -3.4f), (hurtBody - 0.3f) * 1.4f);
            if (holds == null) rest = lerp(rest, new float[]{side * (b.shoulderX() + 0.6f), 4.8f, -8.5f + opp * 0.5f}, st.crouchBlend);
            // seated at a table: the forearms rest on it, a little apart
            // (0.4.9, gamefixes: sitting looked awful - the arms stuck out stiff) seated, the hands come to rest in the lap,
            // the elbows in at the sides
            if (holds == null && st.seat > 0.001f) rest = lerp(rest, torsoPoint(shoulder, -side * 0.35f, -7.8f, -4.0f), st.seat);
            // (0.4.6) the hands of a routine, a talk and a stance at rest (see the body's above)
            if (holds == null) {
                if (st.pray > 0.001f) rest = lerp(rest, torsoPoint(shoulder, -side * 1.35f, -4.6f, -3.9f), st.pray);
                if (st.talk > 0.001f && k == 0) {
                    float tw = (float) (time * 2.7 + a.id);
                    rest = lerp(rest, torsoPoint(shoulder, side * 0.5f, -6.0f + 1.1f * (float) Math.sin(tw), -4.6f - 0.9f * (float) Math.sin(tw * 0.7f)), st.talk * 0.85f);
                }
                // (a stance at rest is a standing one: seated, the hands stay in the lap)
                if (st.rest > 0.001f && st.restStyle != 0 && st.seat < 0.3f) {
                    float[] pose = switch (st.restStyle) {
                        case 1 -> torsoPoint(shoulder, -side * 1.7f, -6.4f, -3.3f);   // arms folded across the chest
                        case 2 -> torsoPoint(shoulder, -side * 0.7f, -8.2f, 2.2f);    // hands clasped behind the back
                        case 4 -> torsoPoint(shoulder, side * 0.55f, -9.3f, -1.6f);   // hands in the trouser pockets
                        // a glance at the phone: one hand up before the chest, the other easy at the side
                        case 5 -> side > 0 ? torsoPoint(shoulder, -side * 0.45f, -5.5f, -4.4f) : null;
                        // a word into the radio clipped at the left shoulder: that hand up to it, the other easy
                        case 6 -> side < 0 ? torsoPoint(shoulder, -side * 0.2f, -1.6f, -2.2f) : null;
                        // hands crossed low in front, one over the other at the belt
                        case 7 -> torsoPoint(shoulder, -side * 1.05f, -9.6f, -2.6f);
                        // hands together before the mouth, blowing into them against the cold
                        case 8 -> torsoPoint(shoulder, -side * 1.15f, -1.2f + 0.25f * (float) Math.sin(time * 1.3), -3.4f);
                        case 9 -> side > 0 ? torsoPoint(shoulder, -2.6f, -7.6f, -3.0f) : null;
                        case 10 -> torsoPoint(shoulder, -side * 3.6f, -4.3f - (side > 0 ? 0 : .9f), -4.2f + (side > 0 ? 0 : .9f));
                        case 11 -> side > 0 ? torsoPoint(shoulder, .55f, -8.7f, -1.6f) : torsoPoint(shoulder, 2.6f, -3.4f, -3.6f);
                        // palms sliding over each other, slow
                        case 12 -> torsoPoint(shoulder, -side * (b.shoulderX() - .55f), -5.2f + side * .35f * (float) Math.sin(time * 3.1 + a.id), -4.6f + side * .3f);
                        case 13 -> torsoPoint(shoulder, side * .9f, -8.0f, -2.6f);
                        case 14 -> side > 0 ? torsoPoint(shoulder, 1.0f - b.shoulderX(), .9f + .25f * (float) Math.sin(time * 2.2 + a.id), -4.3f) : torsoPoint(shoulder, 3.4f, -4.8f, -4.2f);
                        case 15 -> torsoPoint(shoulder, -side * (b.shoulderX() - 1.0f), -4.7f + (side > 0 ? .5f : 0), -4.8f);
                        case 16 -> torsoPoint(shoulder, -side * (b.shoulderX() - .8f), -6.7f + side * .15f * (float) Math.sin(time * 2.6 + a.id), -3.8f);
                        case 17 -> side < 0 ? torsoPoint(shoulder, -.9f, -8.0f, -2.6f) : null;
                        case 18 -> side < 0 ? torsoPoint(shoulder, 1.6f, -7.2f, -3.4f) : null;
                        default -> torsoPoint(shoulder, side * 1.0f, -7.6f, -0.4f);   // hands on the hips
                    };
                    if (pose != null) rest = lerp(rest, pose, st.rest);
                }
            }
            if (holds != null && holds.family != Family.SHIELD && holds.family != Family.BOW) {
                rest = torsoPoint(shoulder, side * 0.5f, -7.4f + 1.0f * (float) Math.cos(theta), -3.8f - 3.0f * (float) Math.sin(theta));
                // (0.3.2, gamefixes: melee by skill) between blows, in a fight, the weapon is held ready as well as the
                // fighter knows how: high Defense brings it up before the body, the point toward the foe and the hand at
                // the waist; a beginner holds it out low, the point drooping toward the ground
                float engaged = holds.family == Family.TORCH || holds.family == Family.CROSSBOW || !isMain ? 0
                        : smooth(clamp01((3.6f - (float) (time - c.lastAttack)) / 0.8f)) * (1 - 0.7f * runF);
                if (engaged > 0.001f) {
                    float def = CombatSystem.mastery(a, Skill.DEFENSE);
                    float[] high = torsoPoint(shoulder, -side * 1.0f, -5.4f, -5.2f), low = torsoPoint(shoulder, side * 0.9f, -8.4f, -4.6f);
                    float[] hDir = norm(torsoDir(-0.18f * side, 0.82f, -0.55f)), lDir = norm(torsoDir(0.15f * side, -0.45f, -0.88f));
                    rest = lerp(rest, lerp(low, high, def), engaged);
                    dir = norm(lerp(dir, lerp(lDir, hDir, def), engaged));
                }
            }
            else if (holds != null && holds.family == Family.SHIELD) rest = torsoPoint(shoulder, side * 0.4f, -7.6f, -2.6f);
            // through the eyes: what the hands hold is carried up and out in front, low in the view (the shield at the left,
            // the weapon at the right), swaying with the stride
            
            if (holds != null && holds.family == Family.BOW) {
                dir = new float[]{0, 1, 0};
            }
            boolean freeInSwing = !attacking && mv != null && c.phase != Phase.IDLE && mv != Move.BASH && strikeW > 0.01f
                    && (holds == null || holds.family != Family.SHIELD && holds.family != Family.BOW && holds.family != Family.CROSSBOW) && a.riding == 0;
            if (attacking) {
                float[] gr = CombatSystem.grip(a, mv, strike);
                float[] hl = toFigure(a, gr[0], gr[1], gr[2]);
                float[] dl2 = toFigureDir(a, gr[3], gr[4], gr[5]);
                target = lerp(rest, hl, strikeW);
                dir = norm(lerp(dir, dl2, strikeW));
            } else if (freeInSwing) {
                // (0.3.2) the other arm in a blow: a trained fighter draws it back and out against the cut, low and
                // balanced; a beginner's flies up and out to the side as the blow carries them over
                float through = c.phase == Phase.WINDUP ? 0.35f : c.phase == Phase.ACTIVE ? 0.35f + 0.65f * CombatSystem.ease(c.sweep) : 1;
                float[] counter = torsoPoint(shoulder, side * 2.8f, -5.6f, 2.6f + 1.4f * through);
                float[] flail = torsoPoint(shoulder, side * 6.2f, -0.8f + 1.6f * overshoot, -1.4f);
                float[] freeAt = lerp(counter, flail, Math.min(1, novice * (0.35f + 0.65f * overshoot)));
                target = lerp(rest, freeAt, strikeW * (0.55f + 0.45f * through));
            } else if (isMain && (stowed != null || sheathing && a.main() != null && a.main().gunGrip != 0)) {
                ItemDef gun = stowed != null ? stowed.def : a.main();
                boolean small = gun.gunGrip <= 1;   // sticks and knives go to the hip as well
                float t = drawT >= 0 ? drawT : clamp01(1 - sheathS);
                float[] ts = {0, .26f, .44f, .53f, .68f, .84f, 1}; float[][] at, way;
                if (small) {
                    float[][] low = pistolLow(a, shoulder, theta, runF, 0);
                    int from = drawFrom(a.gaitStyle);
                    float[] took = from == HIP ? torsoPoint(shoulder, 1.0f, -7.1f, 1.3f) : from == WAIST ? torsoPoint(shoulder, -3.3f, -6.9f, -3.1f) : torsoPoint(shoulder, -6.2f, -3.9f, -3.5f);
                    float[] over = from == HIP ? torsoPoint(shoulder, 1.9f, -5.7f, .9f) : from == WAIST ? torsoPoint(shoulder, -2.2f, -5.6f, -4.9f) : torsoPoint(shoulder, -4.2f, -3.6f, -5.6f);
                    float[] clear = from == HIP ? torsoPoint(shoulder, 1.1f, -5.0f, -.7f) : from == WAIST ? torsoPoint(shoulder, -2.8f, -4.5f, -4.7f) : torsoPoint(shoulder, -3.4f, -3.3f, -5.9f);
                    float[] in = from == SHOULDER ? norm(torsoDir(-.75f, -.35f, .45f)) : norm(torsoDir(from == HIP ? .05f : -.12f, -1, .08f));
                    float[] tuck = torsoPoint(shoulder, -3.3f, -4.3f, -5.6f), ahead = norm(torsoDir(-.05f, -.2f, -1));
                    at = new float[][]{rest, over, took, took, clear, tuck, low[0]};
                    way = new float[][]{in, in, in, in, norm(from == HIP ? torsoDir(.03f, -.5f, -.85f) : torsoDir(-.35f, -.45f, -.8f)), ahead, low[1]};
                } else {
                    // slung: round behind for the grip, swung out past the hip and up across the chest
                    float[] port = GunHolds.of(gun).port(), slung = sheathPlace(gun, true, b, a.eq.def(ItemDef.Slot.BACK) != null, false)[1];
                    float[] took = torsoPoint(shoulder, -4.6f, -5.0f, 4.0f), in = torsoDir(slung[0], slung[1], slung[2]);
                    float[] wide = torsoPoint(shoulder, 2.4f, -6.2f, 2.6f), hip = torsoPoint(shoulder, 2.6f, -6.6f, -1.0f);
                    at = new float[][]{rest, wide, took, took, torsoPoint(shoulder, 2.7f, -5.4f, 2.4f), hip, torsoPoint(shoulder, port[0], port[1], port[2])};
                    way = new float[][]{in, in, in, in, norm(torsoDir(.45f, .9f, .1f)), norm(torsoDir(.12f, .85f, -.55f)), norm(torsoDir(-.62f, .55f - Math.min(1, GunHolds.of(gun).fore() / 9f) * .21f, -.6f))};
                }
                target = along(t, ts, at); dir = norm(along(t, ts, way));
            } else if (sheathing && (bowEquipped ? (k == 1 ? a.main() : null) : isMain ? a.main() : a.off()) != null) {
                ItemDef it = bowEquipped ? a.main() : isMain ? a.main() : a.off();
                float[][] pl = sheathPlace(it, bowEquipped || isMain, b, a.eq.def(ItemDef.Slot.BACK) != null, a.eq.def(ItemDef.Slot.CAPE) != null);
                float[] spot = point(tm, pl[0][0], pl[0][1], pl[0][2]);
                // this hand's own part of it (paired: one hand after the other); idle hands keep their carriage
                float hs = bowEquipped ? sheathS : a.handPhase(time, isMain ? 0 : 1);
                // (0.3.0, gamefixes: the shield's sheathe stuttered) a hand waiting for its turn, or done with it, holds
                // still: it ran on the whole move's clock and then jumped back to the start of its own part
                if (hs < 0) hs = sheathS < 0.5f ? 0 : 1;
                float sheathS_ = sheathS; sheathS = hs;
                // over the shoulder for the back, across the body for the hip: out from the body a little on the way
                // (0.2.3) to the sheath by four tenths, the grip held there a beat while the item changes hands, then
                // away; drawn, the blade comes out up and forward in an arc before it settles; put away, it is lifted
                // round in that arc first and slid home
                float sIn = clamp01(sheathS / 0.4f), sOut = clamp01((sheathS - 0.6f) / 0.4f);
                float reach = sheathS < 0.4f ? sIn * sIn * (3 - 2 * sIn) : sheathS < 0.6f ? 1 : 1 - sOut * sOut * (3 - 2 * sOut);
                float flourish = a.sheathed ? (float) Math.sin(Math.PI * sIn) * (1 - sIn * 0.3f) : (float) Math.sin(Math.PI * sOut);
                float clear = (float) Math.sin(Math.PI * clamp01(sheathS)) * 0.5f;
                spot = add(spot, torsoDir(0, 0, -1), clear * 1.5f);
                target = add(lerp(rest, spot, reach), torsoDir(0, 0.8f, -0.6f), flourish * 3.2f);
                // (0.2.9) a shield (or anything slung on the back) goes round the outside on its way between the back and
                // the arm - wide out to the hand's own side, never through the chest
                if (it.family == Family.SHIELD || pl[0][2] > 1.5f) target = add(target, torsoRight, side * 4.2f * (float) Math.sin(Math.PI * clamp01(sheathS)));
                dir = norm(lerp(dir, torsoDir(pl[1][0], pl[1][1], pl[1][2]), reach));
                sheathS = sheathS_;
            } else if (a.riding != 0 && a.mountPhase < 0.85f) {
                // (0.3.9) climbing up: both hands on the pommel, a little apart, pulling the body up by it
                target = add(toFigure(a, a.mountHands[0], a.mountHands[1], a.mountHands[2]), torsoRight, side * 1.1f);
                dir = norm(torsoDir(0, -0.6f, -0.8f));
            } else if (a.riding != 0) {
                // (0.3.0) the reins: both hands low and forward over the pommel, a little apart, moving with the head
                target = torsoPoint(shoulder, -side * 1.3f, -7.6f + 0.4f * (float) Math.sin(a.rideGait * 2), -4.8f);
                dir = norm(torsoDir(0, -0.15f, -1f));
            } else if (main != null && main.family == Family.TORCH && (isMain || a.torchLighting(time) >= 0 && (off == null || off.family != Family.SHIELD)) && a.carryBody == 0) {
                // (0.3.0, gamefixes) a torch: carried up and forward to light the way (higher once it burns); being lit,
                // it is brought in before the chest and the other hand strikes a light at its head - three strikes - then
                // draws back as the rags catch (0.4.3: a shield arm stays where it is, the light struck against its rim)
                float lt = a.torchLighting(time);
                float bring = lt < 0 ? 0 : smooth(clamp01(lt / 0.2f)) * (1 - smooth(clamp01((lt - 0.85f) / 0.15f)));
                float[] mainShoulder = point(tm, b.shoulderX(), b.shoulderY() - b.hipY(), 0);
                // (held out to the side and ahead, the flame clear of the face and above the shoulder line)
                float[] carry = torsoPoint(mainShoulder, a.torchLit ? 2.0f : 0.4f, a.torchLit ? -5.0f : -4.6f, a.torchLit ? -5.4f : -4.0f);
                float[] chest = torsoPoint(mainShoulder, -1.8f, -5.2f, -5.2f);
                float[] torchAt = lerp(carry, chest, bring);
                float[] torchDir = norm(lerp(a.torchLit ? torsoDir(0.3f, 0.88f, -0.36f) : torsoDir(0.08f, 0.95f, -0.3f), torsoDir(-0.25f, 0.72f, -0.65f), bring));
                if (isMain) { target = torchAt; dir = torchDir; }
                else {
                    float[] head = add(torchAt, torchDir, 0.58f / Body.PX);
                    float flint = (float) Math.sin(clamp01((lt - 0.15f) / 0.6f) * Math.PI * 6);
                    float[] at = add(add(head, torsoRight, 2.2f + 1.6f * flint), new float[]{0, 1, 0}, -1.6f - 0.8f * Math.abs(flint));
                    target = lerp(rest, at, bring); dir = norm(lerp(dir, torsoDir(1f, 0.2f, -0.4f), bring));
                }
            } else if (main != null && main.gunGrip == 1 && (isMain || off == null)) {
                // (gamefixes: handguns were held in both hands and aimed with two) a handgun is carried in the one hand,
                // low beside the thigh with the muzzle down and ahead; raised, both arms go out along the line and the
                // support hand wraps the grip hand. Reloading, it comes in before the chest and the support hand works it:
                // a pistol's magazine out, a fresh one from the belt, seated, the slide racked; a revolver's cylinder
                // swung out, the empties punched, a speed loader from the belt, the cylinder closed.
                float raise = smooth(clamp01(c.aim)), ru = a.gunReloadU(time);
                float rl = ru < 0 ? 0 : smooth(clamp01(ru / 0.12f)) * (1 - smooth(clamp01((ru - 0.9f) / 0.1f)));
                float[] mainShoulder = gunShoulder(tm, b, 1, gunUp, false, oneHand, gunHit);
                float[][] carry = pistolLow(a, mainShoulder, theta, runF, speed);
                float[] low = carry[0], lowDir = carry[1];
                float pair = (oneHand ? 0 : 1 - smooth(clamp01(runF * 1.6f))) * (1 - clamp01(a.gunDrop * 2));
                var hold = GunHolds.of(main);
                // the shot throws the muzzle up and the arms take it back; a magnum flips, a compact barely moves
                float since = (float) (time - a.gunShotAt), flipK = GunHolds.recoil(hold, since);
                float breath = GunHolds.breath(a, time, hold) * (1 - raise);
                low = add(low, torsoDir(.18f, .32f, -.13f), breath);
                lowDir = norm(add(lowDir, torsoDir(0, .05f, -.03f), breath));
                // out along the line of the eyes as far as this gun's hold lets the arm go
                float[] line = add(add(point(tm, 0, b.neckY() - b.hipY(), 0), perp, oneHand ? 3.4f : 1.9f), new float[]{0, 1, 0}, (oneHand ? -.2f : -.35f) - 1.8f * Math.max(0, aim[1]));
                float[] out = push(line, aim, mainShoulder, Math.min(8.9f, oneHand ? 8.8f : hold.out()));
                float jump = gunHit * raise;
                out = add(add(out, aim, -1.25f * jump), new float[]{0, 1, 0}, 1.0f * jump);
                boolean revolver = main.gunAction == ItemDef.GUN_CYLINDER;
                float[] work = torsoPoint(mainShoulder, -3.4f, revolver ? -3.4f : -4.2f, -5.8f);
                float[] workDir = norm(revolver ? torsoDir(-0.2f, 0.9f, -0.4f) : torsoDir(-0.3f, 0.45f, -0.85f));
                if (revolver && ru >= 0) {
                    float tilt = smooth(clamp01((ru - .25f) / .23f)) * (1 - smooth(clamp01((ru - .76f) / .2f)));
                    workDir = norm(lerp(workDir, torsoDir(-.48f, -.65f, -.7f), tilt));
                }
                if (isMain) {
                    target = lerp(lerp(low, out, raise), work, rl);
                    dir = norm(lerp(lerp(lowDir, aim, raise), workDir, rl));
                    dir = norm(add(dir, new float[]{0, 1, 0}, (.12f + 0.55f * hold.kick()) * flipK * raise));
                    across = lerp(torsoDir(-1, 0, 0), new float[]{-perp[0], 0, -perp[2]}, raise);
                    // turned over on its side. it does nothing for the grouping
                    if (a.gaitStyle == Gait.Style.KINFOLK) across = add(across, new float[]{0, 1, 0}, 1.25f * raise * (1 - rl));
                    if (a.gunDrop > 0) { float d = smooth(a.gunDrop); target = lerp(target, torsoPoint(mainShoulder, 1.8f, -9.4f, -4.2f), d); dir = norm(lerp(dir, torsoDir(0.2f, -1f, -0.2f), d)); }
                } else {
                    float[] beside = lerp(torsoDir(1, 0, 0), perp, raise);
                    float[] cup = add(add(add(hand[0], new float[]{0, -1, 0}, .35f + .35f * hold.cup()), beside, -1.75f), itemDir[0], .35f);
                    float[] idle = rest;
                    // the Family shoots one-handed with the other in the small of the back; Kinfolk leave it out loose. Demonios
                    // at least hold the bloody thing properly
                    if (a.gaitStyle == Gait.Style.MAFIA) idle = lerp(rest, torsoPoint(shoulder, 2.2f, -7.4f, 2.7f), raise);
                    else if (oneHand) idle = lerp(rest, torsoPoint(shoulder, -2.3f, -7.2f, -2.0f), raise);
                    float both = Math.max(pair, oneHand ? 0 : raise), join = drawT < 0 ? 1 : smooth(clamp01((drawT - .62f) / .3f));
                    target = lerp(lerp(idle, freeHand(a.gaitStyle, shoulder), fumble), cup, both * join);
                    dir = norm(lerp(dir, itemDir[0], both * join));
                    if (rl > 0) target = lerp(target, reloadHand(main, ru, a.gunReloadBeat, a.gunReloadTime, hand[0], itemDir[0], perp, shoulder), rl);
                }
            } else if (crossbow && main.gunGrip != 1 && (isMain || off == null)) {
                // (0.2.2, gamefixes: crossbows in third person) a two-handed weapon held in both hands: carried across the
                // body at the waist, the trigger hand at the grip and the other under the fore-stock; raised, the stock to
                // the cheek; loosed, it kicks up and back; then it is tipped down and the string spanned back with the
                // free hand, and brought up again
                float raise =c.aim;
                boolean longGun = main.gunGrip == 2;
                float gru = longGun ? a.gunReloadU(time) : -1;
                float spent = longGun ? Math.max(0, gru) : clamp01(1 - c.reload / 1.25f), reloading = longGun ? (gru >= 0 ? 1 : 0) : c.reload > 0 ? 1 : 0;
                var hold = GunHolds.of(main);
                float gunSince = (float) (time - a.gunShotAt);
                float xkick = !longGun ? (c.reload > 0 ? (float) Math.sin(Math.PI * clamp01(spent / 0.12f)) : 0)
                        : hold.kick() * GunHolds.recoil(hold, gunSince);
                float cyc = longGun ? GunHolds.cycleU(hold, gunSince) : -1, stroke = cyc < 0 ? 0 : (float) Math.sin(Math.PI * cyc);
                // (0.3.2, gamefixes: crossbows still not held in the hands in third person) at low ready: the trigger hand
                // on the grip at the right hip, the stock angled forward and a little across the body, the other hand
                // under the fore-stock - both hands on the weapon (it was carried up at the chest with the trigger hand a
                // fist above the stock and the other forearm raised to the face). Spanning, it is tipped nose-down before
                // the thighs, the free hand reaches down the stock to the string at the prod and draws it back to the
                // latch, then returns to the fore-stock as it comes up again
                float[] mainShoulder = gunShoulder(tm, b, 1, gunNow == null ? 0 : gunUp, longArm, oneHand, gunHit);
                // (0.3.7, gamefixes: a crossbow was not held or aimed properly) carried at the port: across the chest, the
                // trigger hand at the grip below the ribs and the bow end up past the far shoulder, both hands on it (it
                // dangled at the thigh off a straight arm). Spanned out ahead of the knees rather than down between them.
                float[] portAt = longGun ? hold.port() : XBOW_PORT;
                float[] port = torsoPoint(mainShoulder, portAt[0], portAt[1], portAt[2]);
                float[] portDir = norm(torsoDir(-0.62f, 0.5f, -0.6f)), lowDir = norm(torsoDir(-0.1f, -0.5f, -0.86f));
                float[] spanAt = torsoPoint(mainShoulder, -2.6f, -5.6f, -6.6f);
                float u = reloading > 0 ? clamp01((spent - 0.12f) / 0.8f) : 0;
                float tip = reloading > 0 ? smooth(clamp01((spent - 0.08f) / 0.14f)) * (1 - smooth(clamp01((spent - 0.86f) / 0.14f))) : 0;
                // (gamefixes: reload animations) a long gun is not tipped to the ground to be worked: it is brought in
                // across the chest, canted, the muzzle up and out, and the support hand runs its own mechanism
                if (longGun) {
                    float breath = GunHolds.breath(a, time, hold);
                    float weight = Math.min(1, hold.fore() / 9f);
                    port = add(port, torsoDir(.12f, .26f, -.14f), breath);
                    float pace = Math.min(1, (float) Math.hypot(a.vx, a.vz) / 5);
                    portDir = norm(torsoDir(-.62f, .55f - weight * .21f + breath * .042f - pace * .58f, -.6f));
                    boolean belt = main.gunAction == ItemDef.GUN_BELT;
                    boolean tube = main.gunAction == ItemDef.GUN_SHELLS;
                    spanAt = torsoPoint(mainShoulder, belt ? -.65f : -1.4f, belt ? -6.9f : tube ? -5.5f : -4.8f, -4.8f);
                    lowDir = norm(torsoDir(tube ? -.72f : -.5f, belt ? -.14f : tube ? .16f : .35f, -.8f));
                }
                if (isMain) {
                    // the grip under the cheek, the stock against the shoulder, the bolt on the line of the eye
                    // (0.3.7) at the eye: the stock's line a finger under it, where the cheek comes down to meet it (it was
                    // levelled across the breastbone, sighted with the beard)
                    float[] up =add(add(add(cheek, aim, 2.2f), new float[]{0, 1, 0}, longGun ? hold.sight() : XBOW_SIGHT), perp, -1.6f);
                    if (longGun) {
                        // the butt in the shoulder, the comb under the jaw
                        up = add(add(add(point(tm, 0, b.neckY() - b.hipY(), 0), perp, 4.1f), new float[]{0, 1, 0}, -.5f + hold.sight() - 1.5f * Math.max(0, aim[1])), aim, 4.6f);
                        if (len(sub(up, mainShoulder)) > 8.7f) up = push(add(up, aim, -8), aim, mainShoulder, 8.7f);
                    }
                    target =lerp(port, up, raise);
                    dir =norm(lerp(portDir, aim, raise));
                    // carried canted in a little (the carbine's high ready), square once it's up
                    if (longGun && hold.cant() != 0) dir = norm(add(dir, perp, -hold.cant() * (1 - raise)));
                    // between shots: a bolt thrown (the hand lifts and draws back), a lever flicked (the hand drops and returns)
                    if (stroke > 0 && hold.cycle() == GunHolds.CYCLE_BOLT) target = add(add(target, new float[]{0, 1, 0}, 1.1f * stroke), aim, -1.3f * stroke);
                    if (stroke > 0 && hold.cycle() == GunHolds.CYCLE_LEVER) { target = add(target, new float[]{0, 1, 0}, -1.2f * stroke); dir = norm(add(dir, new float[]{0, 1, 0}, -0.25f * stroke)); }
                    target = add(add(target, aim, -1.4f * xkick), new float[]{0, 1, 0}, 0.9f * xkick);
                    dir = norm(add(dir, new float[]{0, 1, 0}, 0.5f * xkick));
                    if (reloading > 0) { target = lerp(target, spanAt, tip); dir = norm(lerp(dir, lowDir, tip)); }
                    if (a.gunDrop > 0) { float d = smooth(a.gunDrop); target = lerp(target, torsoPoint(mainShoulder, 1.6f, -8.6f, -5.2f), d); dir = norm(lerp(dir, torsoDir(0.1f, -0.8f, -0.6f), d)); }
                } else if (longGun) {
                    // the support hand on this gun's own pump or handguard; a pump gun's racked back and forward after each shot
                    float reachUp = hold.fore() - (hold.cycle() == GunHolds.CYCLE_PUMP ? 2.4f * stroke : 0);
                    // Slide back under the handguard when the midpoint is beyond reach.
                    // Clamping the arm after solving used to pull the hand clear of the barrel.
                    float[] under = add(hand[0], new float[]{0, -1, 0}, 1.05f);
                    float[] gripOffset = sub(under, shoulder);
                    float along = dot(gripOffset, itemDir[0]);
                    float radius = L_ARM1 + L_ARM2 - .05f;
                    float room = radius*radius - dot(gripOffset, gripOffset) + along*along;
                    float limit = (float)Math.sqrt(Math.max(0,room)) - along;
                    float[] fore = add(under, itemDir[0], Math.min(reachUp,Math.max(1.5f,limit)));
                    if (drawT >= 0) fore = lerp(rest, fore, smooth(clamp01((drawT - .66f) / .28f)));
                    target = reloading > 0 ? lerp(fore, reloadHand(main, gru, a.gunReloadBeat, a.gunReloadTime, hand[0], itemDir[0], perp, shoulder), tip) : fore;
                } else {
                    // under the fore-stock; spanning, down to the string at the prod (9 px along), back to the latch (5)
                    float reach = u < 0.3f ? smooth(u / 0.3f) : u < 0.75f ? 1 : 1 - smooth((u - 0.75f) / 0.25f);
                    float pull = u < 0.3f ? 0 : u < 0.75f ? smooth((u - 0.3f) / 0.45f) : 1;
                    float along = XBOW_FORE + (9.0f - XBOW_FORE) * reach * (1 - pull) + (5.0f - XBOW_FORE) * reach * pull;
                    // the palm under the stock: below it while it is carried level, behind it (toward the body) tipped down
                    float[] under = norm(lerp(new float[]{0, -1, 0}, torsoBack, tip));
                    target = add(add(hand[0], itemDir[0], along), under, 1.5f);
                }
            } else if (isMain && c.charge > 0 && !bow && a.carryBody == 0) {
                float[] gr = gripAs(a, Move.HEAVY, -0.3f * c.charge, false);
                target = lerp(rest, toFigure(a, gr[0], gr[1], gr[2]), c.charge);
                dir = norm(lerp(dir, toFigureDir(a, gr[3], gr[4], gr[5]), c.charge));
            } else if (a.traversal != null) {
                var anchor = a.traversal.anchor;
                float along = side * b.shoulderX() * Body.PX;
                // (0.2.9) a shimmy goes hand over hand: each hand in turn lifts off the edge and reaches along it, the
                // other holding; still, both rest on the edge
                var mo = a.traversal;
                float cyc = mo.shimmy * (float) Math.PI + (side > 0 ? 0 : (float) Math.PI);
                // (0.3.0, gamefixes: the shimmy more contextual) how fast it really goes along the edge (eased in and out):
                // the hand on the side it goes reaches out further than the trailing one follows, both lifting clear in
                // turn - a slow creep makes small reaches, a quick shimmy long ones
                float moving = Math.min(1, Math.abs(mo.shimmyV) / Traversal.SHIMMY_SPEED);
                float dirSign = Math.signum(mo.shimmyV);
                boolean leading = dirSign != 0 && Math.signum(side) == dirSign;
                along += moving * dirSign * (leading ? 0.17f : 0.09f) * (float) Math.sin(cyc) + moving * dirSign * (leading ? 0.06f : -0.03f);
                float handLift = moving * (leading ? 0.09f : 0.06f) * Math.max(0, (float) Math.cos(cyc));
                float[] contact = toFigure(a, anchor.handX() + (float) Math.cos(a.yaw) * along, anchor.top() + 0.03f + handLift, anchor.handZ() - (float) Math.sin(a.yaw) * along);
                // (lowered onto an edge, the hands take it first and the body goes down from them)
                float weight = Math.min(1, a.traversal.progress / (mo.lowering ? 0.06f : 0.12f)) * Math.max(0, Math.min(1, (0.78f - a.traversal.progress) / 0.15f));
                target = lerp(rest, contact, weight); dir = new float[]{0, 0, -1};
            } else if (time - a.throwAt >= 0 && time - a.throwAt < 0.45) {
                float t = (float) (time - a.throwAt) / 0.45f, swing = (float) Math.sin(Math.PI * t);
                target = lerp(rest, new float[]{side * 5.2f, b.height / Body.PX * 0.52f + 2 * swing, -7.0f - 3 * swing}, 1 - t);
                dir = new float[]{0, 0, -1};
            } else if (a.carryBody != 0) {
                float[] pickup = toFigure(a, a.reachX, a.reachY, a.reachZ);
                float[] carry = new float[]{side * 5.2f, b.height / Body.PX * 0.52f * (1 - carryLower) + 6.3f * carryLower, -7.0f};
                target = lerp(pickup, carry, carryLift); dir = new float[]{0, 1, 0};
            } else if (grab > 0.001f && k == grabHand && c.phase == Phase.IDLE && c.draw <= 0 && !c.blocking) {
                float[] leaf = a.handlePose;
                float[] at = leaf == null ? toFigure(a, a.grabX, a.grabY, a.grabZ)
                        : toFigure(a, leaf[12] + a.handleOffset * leaf[0], a.grabY, leaf[14] + a.handleOffset * leaf[2]);
                float stroke = ease((grabT - gesture.contact) / (gesture.release - gesture.contact));
                float[] palm = {0, -1, -0.3f};
                switch (gesture) {
                    case PET -> {
                        // Two short strokes down the coat. Keep the palm facing the animal.
                        at[2] += 1.1f*(float)Math.sin(4*Math.PI*stroke);
                        at[1] += .35f*(float)Math.cos(4*Math.PI*stroke);
                        palm = new float[]{0,-1,-.12f};
                    }
                    case SCOLD -> {
                        at[0] += .95f*(float)Math.sin(4*Math.PI*stroke);
                        palm = new float[]{0,.8f,-.5f};
                    }
                    case CASH -> {
                        // Clear the drawer lip on approach, lift the note on the return.
                        at[1] += 2.1f * (1 - grab) + 2.7f * stroke;
                        at[2] += 2.2f * stroke;
                    }
                    case DRAWER_PULL, DRAWER_PUSH -> {
                        at[2] -= (0.32f / Body.PX) * (gesture == Actor.Reach.DRAWER_PULL ? 1 - stroke : stroke);
                        palm = new float[]{0, -0.3f, -1};
                    }
                    case HANDLE -> {
                        at[1] -= 0.7f * (float)Math.sin(Math.PI * stroke);
                        palm = new float[]{-side * 0.45f, -0.2f, -1};
                    }
                    case KEYPAD, SWITCH -> {
                        if (gesture == Actor.Reach.KEYPAD) {
                            at[0] += 1.65f * stroke;
                            at[2] += 1.35f * (float)Math.sin(Math.PI * stroke);
                        } else at[2] += 0.65f * stroke;
                        palm = new float[]{0, 0.12f, -1};
                    }
                    default -> { }
                }
                // no further than the arm reaches from where the shoulder is: the hand closes on air if it is out of reach
                float[] off2 = sub(at, shoulder);
                float reachLen = (L_ARM1 + L_ARM2) * 0.97f, l2 = (float) Math.sqrt(off2[0] * off2[0] + off2[1] * off2[1] + off2[2] * off2[2]);
                if (l2 > reachLen) at = add(shoulder, off2, reachLen / l2);
                // (checks) at the moment of contact, how far short the hand is of what it reaches for
                if (grabT >= gesture.contact && grabT < gesture.contact + 0.06f) a.grabMissPx = Math.max(a.grabMissPx, Math.max(0, l2 - reachLen));
                target = lerp(rest, at, grab);
                dir = norm(lerp(dir, palm, grab));
            } else if (onLadder(a) || a.climb != null) {
                // the hands on the rungs above the head, hand over hand; climbing out at the top they go to the ledge
                float lw = ladderWeight(a, true, side);
                target = lerp(rest, ladderLimb(a, side, true, hipX), lw); dir = norm(lerp(dir, new float[]{0, 0.35f, -1}, lw));
                var climbing = a.climb;
                if (climbing != null && climbing.phase == rpg.actor.Ladders.Phase.TOP_OUT) {
                    float over = clamp((climbing.t / climbing.duration - 0.15f) / 0.5f, 0, 1);
                    float[] ledge = toFigure(a, climbing.ox + (float) Math.cos(a.yaw) * side * 0.18f - climbing.nx * 0.2f, climbing.oy + 0.03f, climbing.oz - (float) Math.sin(a.yaw) * side * 0.18f - climbing.nz * 0.2f);
                    target = lerp(target, ledge, smooth(over)); dir = norm(lerp(dir, new float[]{0, -1, -0.4f}, over));
                }
            } else if (repairing(a)) {
                float t=a.working.t, enter=smooth(Math.clamp(t/.3f,0,1)), leave=smooth(Math.clamp((a.working.duration-t)/.35f,0,1));
                float phase=t/.68f%1;
                float hammerLift=phase<.55f?smooth(phase/.55f):1-smooth(Math.clamp((phase-.55f)/.18f,0,1));
                float[] contact=toFigure(a,a.reachX,a.reachY,a.reachZ);
                contact=add(contact,torsoRight,side*1.8f);
                if(isMain){
                    dir=norm(torsoDir(0,.65f+hammerLift*.3f,-.75f+hammerLift*.6f));
                    // The head, rather than the grip, meets the surface; a slow lift precedes each short downstroke.
                    contact=add(contact,dir,-.34f/Body.PX);
                    contact=add(add(contact,torsoUp,hammerLift*3),torsoDir(0,0,1),hammerLift*1.5f);
                }
                target=lerp(rest,contact,enter*leave);
            } else if (eating(a) >= 0 && isMain) {
                // the food (the cup, the bottle) brought up to the mouth, a bite, back down a little to chew, and again
                var w = a.working;
                float eatK = smooth(clamp01(w.t / 0.3f)) * smooth(clamp01((w.duration - w.t) / 0.3f)), toMouth = eating(a);
                boolean sips = w.action.equals("drink"); float[] tilt = sips ? torsoDir(-side * 0.25f, 0.25f, 0.95f) : torsoDir(-side * 0.6f, 0.9f, -0.2f), mouth = add(mouthAt, sips ? tilt : torsoDir(-side, 0.6f, 1.2f), sips ? -BOTTLE : -1.2f), low = torsoPoint(shoulder, -side * 1.0f, -2.0f, -4.4f);
                target = lerp(rest, lerp(low, mouth, toMouth), eatK);
                dir = norm(lerp(dir, lerp(torsoDir(-side * 0.6f, 0.9f, -0.2f), tilt, toMouth), eatK));
            } else if (handWork(a) != null) {
                // (0.4.7) the hands at the work: on the udder, the fleece, the carcass, the furrow, the bough, the grave,
                // the kindling, the purse - each stroke in its rhythm, hand after hand or the two together
                var w = a.working;
                float[] spec = handWork(a), at = handWorkAt(a, spec);
                float hk = smooth(clamp01(w.t / 0.35f)) * smooth(clamp01((w.duration - w.t) / 0.3f));
                float stroke = (float) Math.sin(w.t * spec[2] + (spec[5] > 0 ? side * Math.PI / 2 : 0));
                // overhead the hands go up over the shoulders (beside the head, not before the face); lower they work close together
                float spread = spec[4] > 1.2f ? 0.34f : 0.14f;
                float[] spot = toFigure(a, at[0] + (float) Math.cos(a.yaw) * side * spread, at[1], at[2] - (float) Math.sin(a.yaw) * side * spread);
                spot = add(spot, torsoUp, stroke * spec[3]);
                float[] hoff = sub(spot, shoulder);
                float reach = (L_ARM1 + L_ARM2) * 0.97f, len = (float) Math.sqrt(hoff[0] * hoff[0] + hoff[1] * hoff[1] + hoff[2] * hoff[2]);
                if (len > reach) spot = add(shoulder, hoff, reach / len);
                target = lerp(rest, spot, hk * (isMain || spec[5] > 0 || spec[3] > 1.5f ? 1 : 0.55f));
                dir = norm(lerp(dir, spec[4] > 1.2f ? new float[]{0, 0.6f, -1} : new float[]{0, -1, -0.35f}, hk));
            } else if (a.working != null && a.working.action.equals("openchest") && a.working.target instanceof rpg.objects.Container box) {
                // both hands to the front edge of the lid, a hand's width either side of the hasp, lifting it with it
                var w = a.working;
                float ck = smooth(clamp01(w.t / 0.3f)), up = smooth(clamp01((w.progress() - 0.3f) / 0.6f));
                float base = Float.isFinite(box.floorY) ? box.floorY : box.y - 0.4f;
                float yawB = box.kind.equals("cargo") ? 0 : box.yaw, ang = up * 1.85f;
                // the lid's front edge: from the hinge at the back, swung up and back by its angle
                float edgeZ = rpg.render.Props.CHEST_HALF_D - (float) Math.cos(ang) * (rpg.render.Props.CHEST_HALF_D * 2), edgeY = rpg.render.Props.CHEST_BODY + (float) Math.sin(ang) * (rpg.render.Props.CHEST_HALF_D * 2);
                float chx = side * 0.16f;
                float cx = box.x + (float) Math.cos(yawB) * chx + (float) Math.sin(yawB) * edgeZ, cz = box.z - (float) Math.sin(yawB) * chx + (float) Math.cos(yawB) * edgeZ;
                float[] hand = toFigure(a, cx, base + edgeY + 0.02f, cz);
                target = lerp(rest, hand, ck);
                dir = norm(lerp(dir, new float[]{0, -0.3f, -1}, ck));
            } else if (a.working != null && a.working.action.equals("fill")) {
                // a hand dipped down to the water ahead, held there while it fills
                var w = a.working;
                float fillK = smooth(clamp01(w.t / 0.4f)) * smooth(clamp01((w.duration - w.t) / 0.35f));
                float[] dip = toFigure(a, a.x - (float) Math.sin(a.yaw) * 0.75f + (float) Math.cos(a.yaw) * side * 0.12f, a.y - 0.15f, a.z - (float) Math.cos(a.yaw) * 0.75f - (float) Math.sin(a.yaw) * side * 0.12f);
                target = lerp(rest, dip, fillK * (isMain ? 1 : 0.6f));
                dir = norm(lerp(dir, new float[]{0, -1, -0.3f}, fillK));
            } else if (looting > 0.001f) {
                target = lerp(rest, toFigure(a, a.reachX + (float) Math.cos(a.yaw) * side * 0.12f, a.reachY, a.reachZ - (float) Math.sin(a.yaw) * side * 0.12f), looting);
                dir = new float[]{0, -1, -0.2f};
            } else if (fishing(a) != null && (isMain || a.off() == null)) {
                float[][] fp = fishPose(a, st, shoulder, side, isMain, time, b);
                target = fp[0]; dir = fp[1];
            } else if (isMain && a.phoneUp > 0.001f && (a.main() == null || a.main().natural || !a.inHand(time))) {
                // (gamefixes: the phone was held to the chest) a phone is held up before the face and looked at: the
                // forearm raised, the hand in toward the middle at chin height and out from it, the screen tipped back
                // toward the eyes (the head bows to it, above)
                float up = a.phoneUp * a.phoneUp * (3 - 2 * a.phoneUp);
                if (a.phoneEar) {
                    // on a call: the hand up at the side of the head, the phone along the jaw, the elbow out and down
                    // Anchor to the jaw, even when the head turns independently of the chest.
                    float[] head = seg[CharModel.Seg.HEAD.ordinal()];
                    target = lerp(rest, point(head, side * (b.head[0] * .5f + 1.7f), 1.65f, -2.85f), up);
                    dir = norm(lerp(dir, sub(point(head, -.16f * side, 1, .25f), point(head, 0, 0, 0)), up));
                } else {
                    target = lerp(rest, torsoPoint(shoulder, -side * 2.0f, 0.6f, -6.2f), up);
                    dir = norm(lerp(dir, torsoDir(0, 1f, 0.75f), up));
                }
            } else if (shieldSide) {
                // the guard: the shield (or the blade) brought across in front of the chest and up to the chin, where it
                // covers the body from a blow - and where the eyes, behind it, can still see over it
                target = bareGuard ? (torsoPoint(shoulder, -side * 0.6f, 1.5f, -3.3f)) :torsoPoint(shoulder, -side * 2.2f, -1.2f, -6.6f);
                if (bareGuard) target = lerp(rest, target, st.guardRaise);
                dir = holds != null && holds.family == Family.SHIELD ? new float[]{0, 1, 0} : norm(torsoDir(1f * -side, 0.35f, -0.4f));
            } else if (isMain && holds != null && holds.family == Family.THROWN && c.draw > 0) {
                // winding up a throw: the hand drawn back past the ear, the elbow high
                target = lerp(rest, torsoPoint(shoulder, side * 1.2f, 2.6f, 3.4f), Math.min(1, c.draw * 1.6f));
                dir = norm(lerp(dir, aim, c.draw));
            } else if (bow && !isMain && (st.bowRaise > 0.001f || c.blocking)) {
                // the bow held out to the aim only while it is drawn (carried at rest, the bow hand swings like any other:
                // held out the whole time, every running stride looked like a punch)
                // (0.2.1, gamefixes: the third-person draw reworked) the bow comes up in an arc from low before the body to
                // straight out along the line at the shoulder's height - not slid there - and is held canted a little
                // toward the drawing side, as an archer holds it
                float up = st.bowRaise * st.bowRaise * (3 - 2 * st.bowRaise), dropAngle = (1 - up) * 0.9f;
                float[] low = norm(add(aim, new float[]{0, -1, 0}, (float) Math.tan(dropAngle)));
                target = lerp(rest, add(shoulder, low, 8.6f), Math.min(1, st.bowRaise * 1.4f));
                dir =norm(add(new float[]{0, 1, 0}, perp, 0.22f * up));
            } else if (bow && isMain && st.bowRaise > 0.001f) {
                float[] bowHand = hand[1];
                // the string from the bow back to the cheek as the draw comes on (through the eyes: straight back down the line)
                float[] drawn =lerp(add(bowHand, aim, -1.5f), cheek, Math.min(1, c.draw * 1.15f));
                target = lerp(rest, drawn, st.bowRaise);
                dir = aim;
            } else if (c.staggered > 0 && !a.mTook) {
                target = torsoPoint(shoulder, side * 4f, -6f, -2.5f);
            } else if (!grounded) {
                target = torsoPoint(shoulder, side * 2.6f, -6.5f, -3.2f);
            } else target = rest;
            if (twoGrip && isMain) {
                if (!attacking && c.charge <= 0 && grab <= 0.001f) {
                    target =torsoPoint(point(tm,0,b.shoulderY()-b.hipY(),0),1.1f,-6.1f,-4.8f);
                    dir =norm(torsoDir(.15f,.8f,-.6f));
                    // Carry the bat across the waist. The shared reach solve below still owns both wrists.
                    if ("bat".equals(main.id) && !c.blocking) {
                        target = torsoPoint(point(tm,0,b.shoulderY()-b.hipY(),0), 2.25f,-7.7f,-5.15f);
                        dir = norm(torsoDir(-.88f,.41f,-.22f));
                    }
                    if (c.blocking) { target=add(target,torsoUp,3);dir=norm(torsoDir(.7f,.45f,-.4f)); }
                }
                // A shared grip cannot wind as far behind the right shoulder as a one-handed weapon.
                // Keep the raised blade above the head until the forward portion of the authored cut.
                // (0.3.2) only at rest: a swing's own two-handed path winds the blade back over the shoulder on purpose
                if (!attacking) { float back=smooth(Math.clamp(dot(dir,torsoBack)/.35f,0,1)); dir=norm(lerp(dir,norm(torsoDir(.1f,1,-.1f)),back)); }
                float[] otherShoulder=point(tm,-b.shoulderX(),b.shoulderY()-b.hipY(),0);
                target=sharedGrip(target,dir,shoulder,otherShoulder,supportOffset(main));
            } else if (twoGrip) {
                target=add(hand[0],itemDir[0],supportOffset(main));dir=itemDir[0];
            }
            // (0.3.1, gamefixes: human contextual animation) a bystander caught near a blow throws the forearms up across
            // the face; walking out in the rain, a hand goes up over the brow (the other arm keeps its swing). Both are
            // eased in and out by the game (Actor.cower, Actor.rainCover) and give way to anything the hands are doing.
            if (!attacking && a.carryBody == 0 && a.climb == null && a.traversal == null) {
                if (a.cower > 0.01f) {
                    float[] cover = torsoPoint(shoulder, -side * 1.4f, 7.6f + (k == 0 ? 0.8f : 0), -6.2f);
                    target = lerp(target, cover, a.cower); dir = norm(lerp(dir, new float[]{-side, 0.3f, 0}, a.cower));
                }
                // a gun on them: both hands up and open either side of the head, elbows bent out, a little tremble
                if (a.handsUp > 0.01f && holds == null) {
                    float hu = smooth(a.handsUp), tremble = 0.18f * (float) Math.sin(time * 19 + k * 1.3f + a.id);
                    float[] up = torsoPoint(shoulder, side * 6.2f, 9.8f + tremble, -2.0f);
                    target = lerp(target, up, hu); dir = norm(lerp(dir, new float[]{side * 0.15f, 1f, -0.1f}, hu));
                }
                // what's left of the arm comes in and forward to meet it
                if ((a.armOff == 1 || a.armOff == 2) && a.armOff == (k == 0 ? 1 : 2) && st.stumpHold > 0) {
                    float in = smooth(st.stumpHold); shoulder = torsoPoint(shoulder, -side * 1.5f * in, -.3f * in, -1.6f * in);
                    target = lerp(target, torsoPoint(shoulder, -side * 3.2f, -5.5f, -5f), in);
                }
                // Adam: stabbed in the arm. Snatched in against the chest, and the other hand goes round the wrist, that's as far down it as he can reach
                float nurse = nursing(a, time);
                if (nurse > 0 && (holds == null || a.armHit == (k == 0 ? 1 : 2))) {
                    boolean hurt = a.armHit == (k == 0 ? 1 : 2); float late = hurt ? nurse : smooth(clamp01((float) (time - a.armHitAt - .15) / .25f)) * nurse, tremor = .14f * (float) Math.sin(time * 21 + a.id);
                    float[] to = hurt ? torsoPoint(shoulder, -side * (b.shoulderX() - .5f), -3.6f + tremor, -4.8f) : torsoPoint(shoulder, -side * (b.shoulderX() + 1.2f), -3.9f + tremor, -5.4f);
                    shoulder = torsoPoint(shoulder, -side * 1.1f * late, 0, -.8f * late);
                    if (hurt || a.armFor > 1) { target = lerp(target, within(shoulder, to, .97f), late); dir = norm(lerp(dir, new float[]{-side, .2f, -.1f}, late)); }
                }
                // Adam: an arm's just come off. The other hand goes across and clamps down on what's left, before he's thought about it
                if (a.armOff == (k == 0 ? 2 : 1) && holds == null) {
                    st.stumpHold = Math.min(1, st.stumpHold + dt * 4.5f); float hs = smooth(st.stumpHold), quiver = .16f * (float) Math.sin(time * 23 + a.id);
                    // his arm's nine long and the other shoulder's twelve off: he can't get there, and trying puts the hand under his chin. So the arm clamps across his chest, right under the stump, and he folds over it
                    float[] stump = torsoPoint(shoulder, -side * (b.shoulderX() + 2.2f), -4.2f + quiver, -3.4f);
                    shoulder = torsoPoint(shoulder, -side * 1.3f * hs, 0, -.8f * hs);
                    target = lerp(target, within(shoulder, stump, .985f), hs); dir = norm(lerp(dir, new float[]{-side, .1f, .15f}, hs));
                } else if (a.armOff == 0) st.stumpHold = 0;
                // Adam: stabbed. The hand goes where the hole is, not to some spot on his belly
                boolean second = a.clutchHand != (k == 0 ? 0 : 1);
                if (a.clutch > 0 && holds == null && a.clutchHand >= 0 && (!second || a.clutchBoth)) {
                    float cl = smooth(a.clutch), press = .12f * (float) Math.sin(time * 9 + a.id);
                    target = lerp(target, within(shoulder, torsoPoint(shoulder, a.clutchX - side * b.shoulderX() + (second ? side * .8f : 0), a.clutchY + press - (second ? 1.5f : 0), a.clutchZ - (second ? .5f : 0)), .97f), cl); if (second && peeks > 0) target = lerp(target, torsoPoint(shoulder, -side * 3.2f, -1.6f + press, -7.2f), peeks); dir = norm(lerp(dir, new float[]{-side, .1f, .15f}, cl));
                }
                // a hand on the bad thigh, pushing down on it, like that ever helped
                float bad = k == 0 ? hurtLegR : hurtLegL;
                boolean rub = bad > .2f && walking && holds == null && a.clutch <= 0 && a.armOff == 0 && a.mW < .05f && a.restraint == 0 && runF < .5f && a.riding == 0;
                st.thigh[k] += ((rub ? smooth(clamp01((bad - .2f) / .3f)) : 0) - st.thigh[k]) * (1 - (float) Math.exp(-6 * dt));
                if (st.thigh[k] > .01f) target = lerp(target, within(shoulder, torsoPoint(shoulder, -side * .9f, -7.3f + .5f * Math.abs(st.limp), -4.1f), .98f), st.thigh[k]);
                // crying: both hands over the face, the head down into them
                if (a.sob > 0.01f && holds == null) {
                    float hs = smooth(a.sob), sobHeave = 0.25f * (float) Math.sin(time * 7.5 + a.id);
                    // Jim: the hands go where the face is, not where it'd be if he looked straight ahead. One of them used to end up next to his ear
                    float fx = side * (b.shoulderX() - 1.9f), sy = (float) Math.sin(st.headYaw), cy = (float) Math.cos(st.headYaw);
                    float[] face = torsoPoint(shoulder, fx * cy - 4.6f * sy - side * b.shoulderX(), 10.2f + sobHeave, -fx * sy - 4.6f * cy);
                    target = lerp(target, face, hs); dir = norm(lerp(dir, new float[]{-side * 0.35f, 0.75f, -0.35f}, hs));
                }
                // (0.3.3) by a fire, both palms held out to it at the waist; in the night's cold, the arms folded in
                // across the body, each hand tucked to the other arm
                if (a.warmHands > 0.01f && holds == null) {
                    float[] palms = torsoPoint(shoulder, -side * 1.6f, -2.2f, -7.4f);
                    target = lerp(target, palms, a.warmHands); dir = norm(lerp(dir, new float[]{0, 0.55f, -1}, a.warmHands));
                }
                if (a.chill > 0.01f && holds == null && a.warmHands < 0.5f) {
                    float[] hug = torsoPoint(shoulder, -side * 5.4f, -3.0f + (k == 0 ? 0.7f : 0), -2.6f - (k == 0 ? 0.5f : 0));
                    target = lerp(target, hug, a.chill); dir = norm(lerp(dir, new float[]{-side, 0.15f, -0.2f}, a.chill));
                }
                if (a.rainCover > 0.01f && k == 0 && holds == null) {
                    // (0.3.4, gamefixes: polish the rain cover) the hand held flat over the forehead like the brim of a hat,
                    // palm down and fingers forward, the elbow out to the side - steady, with only the walk's small bounce
                    float rc = smooth(a.rainCover);
                    float[] brim = torsoPoint(shoulder, -side * 2.4f, 12.4f + 0.25f * (float) Math.sin(st.phase * Math.PI * 4), -4.4f);
                    target = lerp(target, brim, rc); dir = norm(lerp(dir, torsoDir(-side * 0.25f, 0.05f, -1), rc));
                    rainArm = rc;
                }
                // (0.3.2, gamefixes: human contextual animation) at a diner's table: the cup or the fork lifted to the mouth
                // every few seconds, set down again between
                if (a instanceof rpg.ai.Npc diner && diner.settled() && dining(diner) && eating(a) < 0 && k == 0) {
                    float ph = (float) ((time * 0.23 + diner.id * 0.17) % 1.0), sip = ph < 0.3f ? (float) Math.sin(Math.PI * ph / 0.3f) : 0;
                    float[] tip = torsoDir(-side * 0.25f, 0.25f, 0.95f);   // neck of it in the mouth, hand out in front
                    target = lerp(target, add(mouthAt, tip, -BOTTLE), sip * st.seat); dir = norm(lerp(dir, tip, sip));
                }
                // (0.3.2) talking: the hands move with the words - an open hand turning out at the chest for ordinary talk
                // (the hands taking turns), a pointing arm for a shout, a hand by the mouth for a whisper; eased in as the line
                // begins and out as it ends
                if (a.speech != null && time < a.speechUntil && holds == null && a.climb == null && a.riding == 0
                        && !(st.seat > 0.3f && who != null && dining(who) && k == 0) && !(k == 0 && a.phoneUp > 0.3f) && a.cower < 0.05f && c.phase == Phase.IDLE) {
                    // (the phone hand stays on the phone: shouting down a call used to fling the fucking thing out at arm's length)
                    float since = (float) Math.max(0, time - a.speechAt), env = smooth(clamp01(since / 0.35f)) * smooth(clamp01((float) (a.speechUntil - time) / 0.5f));
                    int turn = (int) ((a.id + (long) (since / 2.4f)) & 1);
                    var voice = a.voice;
                    // Jim: that's a scream, not an order. Nobody points at "oh my God"
                    boolean scared = a instanceof rpg.ai.Npc talker && (talker.fearOf != 0 || talker.goal == rpg.ai.Brain.Goal.FLEE || talker.goal == rpg.ai.Brain.Goal.HIDE || time < talker.sobUntil || time - talker.startleAt < 5 && !talker.combatant());
                    if (scared) {
                        if (voice == rpg.ai.Npc.Voice.SHOUT && Math.hypot(a.vx, a.vz) < .8) { target = lerp(target, add(mouthAt, torsoDir(side * .9f, -.6f, -.9f), 1.1f), env * .9f); dir = norm(lerp(dir, torsoDir(-side * .3f, 1, -.1f), env * .9f)); }
                    } else if (voice == rpg.ai.Npc.Voice.SHOUT && k == 0) {
                        float[] point = torsoPoint(shoulder, side * 0.4f, 2.4f + 0.6f * (float) Math.sin(since * 7), -8.2f);
                        target = lerp(target, point, env); dir = norm(lerp(dir, new float[]{0, 0.2f, -1}, env));
                    } else if (voice == rpg.ai.Npc.Voice.WHISPER && k == 1) {
                        target = lerp(target, torsoPoint(shoulder, -side * 2.6f, 4.8f, -2.8f), env * 0.9f);
                    } else if ((voice == rpg.ai.Npc.Voice.SAY || voice == rpg.ai.Npc.Voice.THINK) && k == turn) {
                        float beat = (float) Math.sin(since * 4.2f + k), talkLift = 0.5f + 0.5f * (float) Math.sin(since * 2.3f);
                        float[] open = voice == rpg.ai.Npc.Voice.THINK ? torsoPoint(shoulder, -side * 1.6f, 3.6f, -3.0f)   // a hand to the chin, thinking
                                : torsoPoint(shoulder, side * (1.2f + 0.9f * beat), -4.6f + 1.6f * talkLift, -5.4f - 0.6f * talkLift);
                        target = lerp(target, open, env * 0.85f); dir = norm(lerp(dir, new float[]{side * 0.5f, 0.6f, -0.6f}, env * 0.6f));
                    }
                }
            }
            if (st.groove > 0 && holds == null && a.restraint == 0 && !attacking) {
                double mine = grooveAt + (a.id % 4 < 2 ? 0 : k * Math.PI); float up = a.id % 4 == 3 ? 2.6f : 0;
                target = lerp(target, torsoPoint(shoulder, side * (1.5f + .7f * (float) Math.cos(mine)), -3.4f + up + 1.9f * wild * (float) Math.sin(mine), -4.7f - .6f * (float) Math.cos(mine * 2)), st.groove);
                dir = norm(lerp(dir, torsoDir(-side * .25f, .55f, -.8f), st.groove));
            }
            if (who!=null && holds==null && who.leisureBlend>0 && a.restraint==0) {
                float u=smooth(who.leisureBlend), t=who.leisureTime;
                switch(who.leisure) {
                    case MAP, READ -> {
                        float span=who.leisure==rpg.ai.Npc.Leisure.MAP?4.1f:2.9f;
                        target=lerp(target,torsoPoint(shoulder,side*(span-b.shoulderX()),
                                -2.1f+.27f*(float)Math.sin(t*2),-6.1f),u);
                    }
                    case SELFIE -> {
                        if(isMain) {
                            target=lerp(target,torsoPoint(shoulder,1.2f,3.8f+.4f*(float)Math.sin(t),-8.2f),a.phoneUp);
                            dir=norm(lerp(dir,torsoDir(0,1,.12f),a.phoneUp));
                        }
                    }
                    case DRINK -> {
                        if(isMain) {
                            float sip=smooth(clamp01(((float)Math.sin(t*1.55-1)+.1f)*1.3f));
                            target=lerp(target,torsoPoint(shoulder,-1-1.65f*sip,-4+7.3f*sip,-4.7f),u);
                            dir=norm(lerp(dir,torsoDir(0,1-.8f*sip,.9f*sip),u));
                        }
                    }
                    case SUNBATHE -> target=lerp(target,torsoPoint(shoulder,side*3,-7,-1),u);
                    default -> {}
                }
            }
            // David: under the gestures, not instead of 'em. He points at somebody, the elbow comes off, the point's done, it goes back
            if (st.bar > .001f && a.elbow != null && a.working == null && grab == 0) {
                float[] at = toFigure(a, a.elbow[0], a.elbow[1], a.elbow[2]); if (Math.signum(at[0]) == side) { at[1] += holds == null ? .3f : 1.9f; target = lerp(target, within(shoulder, at, .97f), st.bar); if (holds != null) dir = norm(lerp(dir, new float[]{0, 1, -.05f}, st.bar)); }
            }
            boolean glass = rpg.item.Items.drink(a.inHand), lead = isMain != glass;   // whatever hand's free does the talking
            float big = 1 + .5f * dark.life.Intoxication.loose(a);
            if(moves(a) && holds==null && grab==0 && a.smoking==null && a.carryBody==0 && a.restraint==0 &&
                    (who==null || who.leisureBlend<.2f) && a.phoneUp<.1f && !a.cs.busy() && a.rainCover<.1f) {
                float beat=(float)(time-a.replyAt);
                if(beat>=0 && beat<a.reply.seconds) {
                    float weight=smooth(clamp01(beat/.31f))*smooth(clamp01((a.reply.seconds-beat)/.42f));
                    float[] replyTarget=switch(a.reply) {
                        case WAVE -> lead?torsoPoint(shoulder,side*(2+1.5f*(float)Math.sin(beat*15)),4.1f,-4.2f):null;
                        case STOP -> lead?torsoPoint(shoulder,side*.6f,.4f,-7.3f):null;
                        case SHRUG -> torsoPoint(shoulder,side*3,-1.5f,-4.6f);
                        // a hand on the gut, the other loose
                        case LAUGH -> lead?torsoPoint(shoulder,side*(.8f-b.shoulderX()),-5.4f+.5f*(float)Math.sin(beat*15),-4.6f):torsoPoint(shoulder,side*3.4f,-7.6f+.6f*(float)Math.sin(beat*15),-2.4f);
                        case POINT -> lead?torsoPoint(shoulder,side*6.4f,2.4f+.25f*(float)Math.sin(beat*6),-7.4f):null;
                        case CLAP -> torsoPoint(shoulder,side*((.5f+3.8f*(float)Math.abs(Math.sin(beat*8.5)))-b.shoulderX()),-1.8f,-6.4f);
                        // both hands chopping it out, one after the other
                        case ARGUE -> torsoPoint(shoulder,side*(.6f+.8f*(float)Math.sin(beat*7.5)),-3.4f+2.1f*(float)Math.sin(beat*7.5+(isMain?0:2.1)),-6.4f);
                        case WHISPER -> lead?torsoPoint(shoulder,side*(1.9f-b.shoulderX()),3.1f,-5f):null;
                        // hands on the knees, he can't breathe
                        case DOUBLE -> torsoPoint(shoulder,side*.4f,-7.6f+.3f*(float)Math.sin(beat*11),-5.6f);
                        case BACKOFF -> torsoPoint(shoulder,side*2f,.6f,-6f);
                        case TURNAWAY -> lead?torsoPoint(shoulder,side*(1f-b.shoulderX()),3.2f,-4.4f):null;
                        // up over the shoulder and thrown at you
                        case WAVEOFF -> { float cast=smooth(clamp01((beat-.35f)/.4f)); yield lead?torsoPoint(shoulder,side*(3.4f-1.2f*cast),6.5f-8.5f*cast,-2.6f-4.6f*cast):null; }
                        default -> null;
                    };
                    if(replyTarget!=null) target=lerp(target,big>1?within(shoulder,add(shoulder,add(replyTarget,shoulder,-1),big),.97f):replyTarget,weight);
                }
            }
            if(habit>0 && holds==null && grab==0) {
                float beat=(float)(time-who.habitAt);
                float[] at=switch(who.habit) {
                    // both arms up over the head and out, held at the top
                    case STRETCH -> torsoPoint(shoulder,side*(2.2f+1.2f*(float)Math.abs(Math.sin(beat*.95))),16,-.4f);
                    // the off wrist brought up in front, a tug at the cuff
                    case WRIST -> isMain?torsoPoint(shoulder,.2f-b.shoulderX(),-2.9f+.3f*(float)Math.sin(beat*5),-5.6f):torsoPoint(shoulder,b.shoulderX()-.6f,-2.2f,-6.1f);
                    // both hands behind the neck, elbows out
                    case NECK -> torsoPoint(shoulder,side*(1.6f-b.shoulderX()),4.6f+.5f*(float)Math.sin(beat*5+(isMain?0:1)),3.2f);
                    case YAWN -> isMain?torsoPoint(shoulder,.6f-b.shoulderX(),3.2f,-5.2f):null;
                    case LOOKOUT -> isMain?torsoPoint(shoulder,1.8f-b.shoulderX(),10.8f,-6.4f):null;
                    default -> habitHand(who.habit,a.gaitStyle,beat,side,isMain,shoulder,b.shoulderX());
                };
                if(at!=null) target=lerp(target,at,habit);
            }
            if (a.act != null && a.actNow(time) > 0) {
                float on = a.actNow(time), t = (float) (time - a.actAt); float[] at = a.actWas == null || on >= 1 ? null : actHand(a.actWas, t + 1, side, isMain, shoulder, b.shoulderX());
                if (at != null && time < a.actAt + .28) target = lerp(at, target, on);   // straight from one thing to the next, the arms don't drop in between
                at = actHand(a.act, t, side, isMain, shoulder, b.shoulderX()); if (at != null) target = lerp(target, at, on);
            }
            if (busy > 0 && holds == null && grab == 0 && a.restraint == 0 && (isMain || a.use.bothHands())) {
                float ut = (float) (time - a.useAt), left = (float) (a.useTill - time), beat = ut * (isMain ? 1 : 1.13f) + (isMain ? 0 : 1.7f);
                float[] at = toFigure(a, a.useX, a.useY, a.useZ);
                switch (a.use) {
                    case DOORS -> { float open = smooth(clamp01((ut - .2f) / .5f)); at[0] += side * (1 + 4.6f * open); at[2] += 3.4f * (float) Math.sin(open * Math.PI * .75f); }
                    case SINGLE -> { float open = smooth(clamp01((ut - .2f) / .5f)); at[0] += 3.2f * open; at[2] += 3.6f * open; }
                    case SHELF -> { float back = smooth(clamp01((ut - .45f) / .4f)); at[2] += 3.8f * back; at[1] -= 1.2f * back; }
                    case RUMMAGE -> { at[0] += side * (1.7f + .9f * (float) Math.sin(beat * 2.3f)); at[1] += .9f * (float) Math.sin(beat * 3.1f); at[2] += 1.3f * (float) Math.sin(beat * 1.9f); }
                    case LEAN -> { at[0] += side * 3.2f; at[1] += .12f * (float) Math.sin(beat * 1.4f); }
                    case TYPE -> { at[0] += side * 1.5f + .5f * (float) Math.sin(beat * 2.7f); at[1] += .45f * Math.max(0, (float) Math.sin(beat * 13)); }
                    case WASH -> { at[0] += side * .62f + .3f * (float) Math.cos(ut * 7); at[1] += side * .35f * (float) Math.sin(ut * 7); at[2] += side * .85f * (float) Math.sin(ut * 7); }
                    case CURL -> { float up = .5f - .5f * (float) Math.cos(ut * 3.6f); at = torsoPoint(shoulder, .5f, -8.1f + 7.4f * up, -1.4f - 4.4f * (float) Math.sin(up * Math.PI * .62f)); }
                    case PRESS -> { float tap = Math.max(0, (float) Math.sin(ut * 6.4f)); at[2] += 1.1f * (1 - tap); at[0] += .5f * (float) Math.sin(ut * 1.6f); at[1] += .5f * (float) Math.cos(ut * 2.2f); }
                    case DIAL -> { at[0] += .8f * (float) Math.cos(ut * 4.2f * (left > 1 ? 1 : -1)); at[1] += .8f * (float) Math.sin(ut * 4.2f * (left > 1 ? 1 : -1)); }
                    // the wad in one hand, the other thumbing through it, then away in a pocket
                    case COUNT -> {
                        float flick = Math.max(0, (float) Math.sin(ut * 9.5f)), away = smooth(clamp01((.75f - left) / .45f));
                        at = isMain ? torsoPoint(shoulder, 1.1f - b.shoulderX(), -4.3f, -4.6f) : torsoPoint(shoulder, b.shoulderX() - .5f - 1.5f * flick, -3.5f + .7f * flick, -5f + .5f * flick);
                        if (isMain) at = lerp(at, torsoPoint(shoulder, .9f, -9.2f, .2f), away);
                    }
                    case CARD -> at[2] += 1.4f * (1 - smooth(clamp01((ut - .25f) / .25f)));
                }
                target = lerp(target, a.use == Actor.Use.CURL || a.use == Actor.Use.COUNT ? at : within(shoulder, at, .97f), busy);
                dir = norm(lerp(dir, a.use == Actor.Use.CURL ? torsoDir(1, 0, 0) : new float[]{0, a.use == Actor.Use.LEAN ? -.6f : 0, -1}, busy));
            }
            if (fumble > 0 && !isMain && !digLong && main == null && holds == null && !attacking) target = lerp(target, freeHand(a.gaitStyle, shoulder), fumble);
            if (a.brace > .001f && !isMain && !attacking) {
                // two squeezes: ready. It goes up the line like that
                float sq = (float) (time - a.squeezeAt), pat = sq < 0 || sq > .8f ? 0 : .1f * Math.abs((float) Math.sin(sq * Math.PI / .4));
                target = lerp(target, within(shoulder, toFigure(a, a.braceX, a.braceY + pat, a.braceZ), .97f), smooth(a.brace));
                dir = norm(lerp(dir, new float[]{0, 0, -1}, smooth(a.brace)));
            }
            float halt = isMain || attacking ? 0 : ease((float) (time - a.fistAt), 1.5f);
            if (halt > 0) { target = lerp(target, torsoPoint(shoulder, side * 2.2f, 4.2f, -2.4f), halt); dir = norm(lerp(dir, new float[]{0, 1, 0}, halt)); }
            float palm = isMain || attacking ? 0 : ease((float) (time - a.palmAt), 1.8f);
            if (palm > 0) { target = lerp(target, torsoPoint(shoulder, side * .8f, 1.6f, -8.2f), palm); dir = norm(lerp(dir, new float[]{0, 1, 0}, palm)); }
            if (entry > 0) {
                float[] door = toFigure(a, a.entryX, a.entryY, a.entryZ);
                switch (a.entry) {
                    case RAM -> {
                        // over the shoulder for it, round in front in both hands, back, and in
                        float in = ramHeld(et), fetch = entry * (1 - in);
                        float[] hold = torsoPoint(shoulder, side * -.6f - (swingR > 0 ? 5.6f : 3.6f) * swingR, -6.3f + .5f * Math.min(0, swingR), -4.1f);
                        target = lerp(target, within(shoulder, hold, .985f), in);
                        if (isMain) target = lerp(target, torsoPoint(shoulder, .2f, 1.5f, 3.6f), fetch);
                        dir = norm(lerp(dir, new float[]{0, -1, 0}, in));
                    }
                    case KNOCK -> {
                        if (holds == null && k == grabHandFor(main)) {
                            float r = (et - Actor.Entry.KNOCK.contact) / dark.law.Breaches.RAP, near = Math.abs(r - Math.round(clamp(r, 0, 3)));
                            float back = r < -.5f || r > 3.5f ? 1 : smooth(clamp01(near * 2));
                            // up over the helmet and down on it. A tap doesn't wake anybody, and nobody across the road sees one
                            target = lerp(target, lerp(within(shoulder, door, .97f), torsoPoint(shoulder, side * 1.6f, 8.4f, -1.6f), back), entry);
                            dir = norm(lerp(dir, new float[]{0, 1, -.2f}, entry));
                        }
                    }
                    case CHARGE -> {
                        if (holds == null) {
                            // one holds it there, the other smooths the tape down
                            float rub = isMain ? 1.5f * (float) Math.sin(et * 7.5f) : 0;
                            target = lerp(target, within(shoulder, add(add(door, new float[]{1, 0, 0}, side * 1.7f), new float[]{0, 1, 0}, rub), .97f), entry);
                            dir = norm(lerp(dir, new float[]{0, .4f, -1}, entry));
                        }
                    }
                    default -> { }
                }
            }
            if(a.intoxication!=null && holds==null && a.smoking==null && a.intoxication.expressive(a)) {
                var effect=a.intoxication;
                float beat=(float)Math.sin(effect.age*4);
                float[] reactionPose=effect.drug==null ? target : switch(effect.drug) {
                    case WEED -> torsoPoint(shoulder,side*2,-8,-3);
                    case PILLS -> torsoPoint(shoulder,side*4,-6+beat,-3);
                    case ACID -> torsoPoint(shoulder,side*2,beat,-6);
                    case ECSTASY -> torsoPoint(shoulder,side*3,side*beat*3,-5);
                    case COCAINE -> torsoPoint(shoulder,-side*2,-4+beat,-4);
                    case HEROIN -> torsoPoint(shoulder,-side*3,-7,-2);
                    case METH -> torsoPoint(shoulder,side*1.5f,-3+beat*1.6f,-5);
                };
                target=lerp(target,reactionPose,effect.excess());
            }
            if(a.drugAction!=null && holds==null) {
                var act=a.drugAction;
                float drug_p=act.phase(), drug_reach=smooth(clamp01(drug_p/.23f))*smooth(clamp01((1-drug_p)/.23f));
                float drug_across=(isMain?-1:1)*(b.shoulderX()-1.1f);
                float drug_roll=(float)Math.sin(34*drug_p)*smooth(clamp01((drug_p-.18f)/.16f));
                float[] drug_palm=torsoPoint(shoulder,drug_across,-3.6f,-5.8f);
                float[] drug_motion=torsoPoint(shoulder,drug_across+.55f*drug_roll,-2.4f+.35f*drug_roll,-5.9f);
                if(!act.use) {
                    float spread=smooth(clamp01((drug_p-.34f)/.36f));
                    if(dark.econ.Drug.loose(act.before)) spread=1-spread;
                    drug_motion=torsoPoint(shoulder,drug_across+2.4f*spread,-2.7f+.7f*spread,-5.8f+drug_roll*.32f);
                } else if(act.drug!=dark.econ.Drug.WEED) {
                    float drug_lift=smooth(clamp01((drug_p-.32f)/.31f));
                    float[] drug_contact=switch(act.drug) {
                        case PILLS -> torsoPoint(shoulder,drug_across,3.65f,-4.35f);
                        case ACID -> torsoPoint(shoulder,drug_across-.6f,3.3f,-4.7f);
                        case ECSTASY -> torsoPoint(shoulder,drug_across+.35f,3.5f,-4.2f);
                        case COCAINE -> torsoPoint(shoulder,drug_across,4.25f,-4.8f);
                        default -> torsoPoint(shoulder,drug_across-1.3f,-2.1f,-4);
                    };
                    drug_motion=lerp(drug_motion,drug_contact,drug_lift);
                }
                target=lerp(target,isMain?drug_motion:drug_palm,drug_reach);
            }
            if(a.smoking!=null && holds==null) {
                var smoke=a.smoking;
                float t=smoke.age;
                float draw=smooth(clamp01(t/.48f)), out=smooth(clamp01((t-.72f)/.64f));
                float light=smooth(clamp01((t-1.06f)/.45f))*smooth(clamp01((2.28f-t)/.35f));
                float toss=smooth(clamp01(smoke.throwTime/.38f));
                if(isMain) {
                    float[] pack=torsoPoint(shoulder,-b.shoulderX(),-1.2f+1.6f*smooth(clamp01((t-.5f)/.35f)),-5.6f);
                    float[] low=torsoPoint(shoulder,1,-7,-3);
                    float[] lips=torsoPoint(shoulder,1-b.shoulderX(),3.5f,-4.1f);
                    float[] handPose=lerp(pack,lerp(low,lips,Math.max(light,smooth(smoke.lift))),out);
                    handPose=lerp(handPose,torsoPoint(shoulder,2,-2,-8),toss);
                    target=lerp(target,handPose,draw*(1-smooth(clamp01((smoke.throwTime-.36f)/.52f))));
                } else {
                    float[] pack=torsoPoint(shoulder,b.shoulderX()-.8f,-3.2f,-5.6f);
                    target=lerp(target,pack,draw*smooth(clamp01((1.28f-t)/.36f)));
                    target=lerp(target,torsoPoint(shoulder,b.shoulderX()-.7f,2,-5.6f),light);
                }
            }
            // (0.3.4, gamefixes: swimming) the arms in the water: flat out, a crawl - the hand enters ahead of the head,
            // pulls down under the chest to the hip, and comes back over the water with the elbow high, the arms half a
            // stroke apart; afloat, a sculling sweep in front of the chest, in and out; hauling out, both hands up on the lip
            boolean swimArm = a.swimMode >= rpg.actor.Swimming.TREAD && c.phase == Phase.IDLE && a.carryBody == 0;
            if (swimArm) {
                float ph = (float) ((a.swimStroke + (k == 0 ? 0 : 0.5f)) % 1.0);
                float[] crawl;
                if (ph < 0.55f) {
                    float u = smooth(ph / 0.55f), arc = (float) Math.sin(Math.PI * u);
                    crawl = torsoPoint(shoulder, -side * (1.2f + 1.6f * arc), 14f - 20f * u, -1.5f - 4.5f * arc);
                } else {
                    float u = smooth((ph - 0.55f) / 0.45f), arc = (float) Math.sin(Math.PI * u);
                    crawl = torsoPoint(shoulder, side * (1.5f + 2.5f * arc) - side * 2.7f * u, -6f + 20f * u, 1.0f + 5.5f * arc - 2.5f * u);
                }
                float sweep = (float) Math.sin(ph * 2 * Math.PI);
                float[] scull = torsoPoint(shoulder, side * (1.2f + 2.4f * (0.5f + 0.5f * sweep)), -5.5f + 0.6f * sweep, -5.2f);
                float[] lip = torsoPoint(shoulder, -side * 1.5f, 9.5f, -5.5f);
                target = a.swimMode == rpg.actor.Swimming.HAUL ? lip : lerp(scull, crawl, a.swimPose); dir = norm(lerp(torsoDir(0, 0, -1), torsoDir(0, 1, 0), a.swimPose));
            }
            // (dark.melee) the fists: the guard, and the striking hand where the technique has it
            if (a.mW > 0.001f && a.restraint == 0 && holds == null && a.mHandW[k] > 0) {
                target = lerp(target, torsoPoint(shoulder, side * a.mHand[k * 3], a.mHand[k * 3 + 1], a.mHand[k * 3 + 2]), a.mW * a.mHandW[k]);
                if (a.mAimW[k] > 0) target = lerp(target, within(shoulder, toFigure(a, a.mAim[k * 3], a.mAim[k * 3 + 1], a.mAim[k * 3 + 2]), .985f), Math.min(1, a.mW * 1.25f) * a.mAimW[k]);
                dir = norm(lerp(dir, torsoDir(-0.25f * side, 0.2f, -1), a.mW));
            }
            // (dark.life.Ems) treating: both hands on the patient's chest, one over the other, pressing down with the body
            if (a.sharkHold > 0) {
                float thrust = (float)Math.sin(time*12+side*1.45);
                target = lerp(target,torsoPoint(shoulder,side*(3+2*thrust),2+4*thrust,-5+thrust),a.sharkHold);
            }
            if (st.tend > 0.001f && a.restraint == 0 && a.tendStyle == Actor.TEND_FINE) {
                // the pick and the tension wrench: both hands at the lock, the wrench hand a little under and steady, the pick
                // hand raking in small quick strokes, with a pause now and then as the pins are felt
                float rake = k == 0 ? 0.010f * (float) Math.sin(time * 2 * Math.PI * 4.5) * (float) Math.max(0, Math.sin(time * 1.3 + 0.4)) : 0;
                float lateral = side * 0.045f;
                float[] lock = toFigure(a, a.tendX + (float) Math.cos(a.yaw) * lateral, a.tendY + rake + (k == 0 ? 0.015f : -0.025f), a.tendZ - (float) Math.sin(a.yaw) * lateral);
                target = lerp(target, lock, st.tend); dir = norm(lerp(dir, new float[]{0, -0.2f, -1}, st.tend));
            } else if (st.tend > 0.001f && a.restraint == 0) {
                boolean noPress = a.tendStyle >= Actor.TEND_DRAG;
                float press = noPress ? 0 : (float) Math.max(0, Math.sin(time * 2 * Math.PI * 1.8));
                float lateral = side * (noPress ? .14f : 0.05f);
                float[] chest = toFigure(a, a.tendX + (float) Math.cos(a.yaw) * lateral, a.tendY - 0.05f * press + (k == 0 ? 0.03f : 0), a.tendZ - (float) Math.sin(a.yaw) * lateral);
                target = lerp(target, chest, st.tend); dir = norm(lerp(dir, new float[]{0, -1, -0.3f}, st.tend));
            }
            // hand signals: a fist up, the arm thrown forward, a finger at the bastard
            if (side < 0 && a.signing(time) && a.restraint == 0) {
                float t = (float) (time - a.signAt), w = smooth(clamp01(t / .24f)) * (1 - smooth(clamp01((t - .8f) / (Actor.SIGN_TIME - .8f))));
                float[] up = torsoPoint(shoulder, side * 3.2f, 6.2f, -1.6f), ahead = push(shoulder, norm(new float[]{aim[0] - .10f, .10f, aim[2]}), shoulder, 8.4f);
                float throwIt = a.signKind == Actor.SIGN_GO ? smooth(clamp01((t - .34f) / .26f)) : a.signKind == Actor.SIGN_POINT ? 1 : 0;
                // over the top in an arc, not straight through his own ear
                float[] at = add(lerp(up, ahead, throwIt), new float[]{0, 1, 0}, 2.2f * (float) Math.sin(Math.PI * throwIt));
                target = lerp(target, at, w); dir = norm(lerp(dir, lerp(torsoDir(0, 1, -.15f), aim, throwIt), w));
            }
            // (dark.law.Arrests) restraint: held or cuffed, the hands are behind the back (wrenched about as they struggle);
            // holding, the officer's hands are on the held one's shoulder and upper arm
            if (a.restraint != 0 && a.restraintBlend > 0.001f) {
                float rw = a.restraintBlend;
                if (a.restraint == Actor.HELD || a.restraint == Actor.CUFFED) {
                    float jerk = a.struggle * (heave(time + side * 0.21, a.id + side * 13L) * 1.7f - 0.55f + 0.15f * (float) Math.sin(time * 6.1 + side * 1.9f));
                    // (the hands meet in the small of the back within the arm's reach, so the elbow bends and folds back behind the body:
                    // reached for at full stretch, as before, the straight arm ran from the shoulder through the chest)
                    float[] back = torsoPoint(shoulder, -side * (b.shoulderX() - 2.6f) + side * 1.4f * Math.max(0, jerk), -6.0f + 1.5f * jerk, 4.6f + 0.6f * a.struggle);
                    float[] facing = torsoDir(0, -0.25f, 1);
                    // until the cuffs are on, where the hands are depends on the hold: flat on the wall, laced behind the
                    // head, out on the ground ahead, or each arm out and back in an officer's grip
                    if (a.restraint == Actor.HELD) switch (a.restraintStyle) {
                        case Actor.R_WALL -> {
                            back = torsoPoint(shoulder, side * (1.3f + 0.6f * Math.max(0, jerk)), 1.2f + 1.2f * jerk, -6.0f + 0.8f * Math.max(0, -jerk));
                            if (a.wallBraceDepth > 0) back[2] = Math.max(back[2], -a.wallBraceDepth / Body.PX);
                            facing = torsoDir(0, 0.3f, -1);
                        }
                        case Actor.R_KNEEL -> { back = torsoPoint(shoulder, -side * 0.8f, 3.3f + 0.4f * jerk, 1.4f); facing = torsoDir(-side, 0.5f, 0.3f); }
                        case Actor.R_PRONE -> { back = torsoPoint(shoulder, side * (2.0f + 0.9f * jerk), 5.2f, -1.6f + 0.8f * Math.max(0, jerk)); facing = torsoDir(side * 0.3f, 1, -0.2f); }
                        case Actor.R_TEAM -> { back = torsoPoint(shoulder, side * (b.shoulderX() + 0.9f + 0.5f * jerk), -7.4f + jerk, 2.4f); facing = torsoDir(side * 0.5f, -0.3f, 1); }
                        // the officer's side arm up between the shoulder blades; the other flails out to catch balance
                        case Actor.R_ARMLOCK -> {
                            if (side == a.restrainSide || a.restrainSide == 0 && side > 0) { back = torsoPoint(shoulder, -side * 0.5f, -3.6f + 0.6f * jerk, 3.0f); facing = torsoDir(-side, 0.6f, 0.4f); }
                            else { back = torsoPoint(shoulder, side * (4.4f + 1.1f * jerk), -6.4f + 2.2f * jerk, -0.8f + 0.6f * jerk); facing = torsoDir(side, -0.7f, -0.2f); }
                        }
                        default -> { }
                    }
                    target = lerp(target, back, rw); dir = norm(lerp(dir, facing, rw));
                    // round the outside of the head, not through it
                    if (a.restraint == Actor.HELD && a.restraintStyle == Actor.R_KNEEL) { float arc = 4 * rw * (1 - rw); target = add(target, torsoDir(side, .2f, 0), 3.4f * arc); }
                } else if (a.restraint == Actor.HOLDING) {
                    float holdSway = a.struggle * (heave(time - 0.09, a.id) * 1.6f - 0.5f);
                    float lateral = side * (k == 0 ? 0.2f : 0.05f) + 0.06f * holdSway;
                    float[] grip = toFigure(a, a.restrainX + (float) Math.cos(a.yaw) * lateral, a.restrainY - (k == 0 ? 0 : 0.28f), a.restrainZ - (float) Math.sin(a.yaw) * lateral);
                    target = lerp(target, grip, rw); dir = norm(lerp(dir, new float[]{0, -0.3f, -1}, rw));
                }
                // The hands travel between holds even when the restraint
                // changes style in one simulation tick.
                if (st.gripTarget[k] != null)
                    target = lerp(st.gripTarget[k],target,1-(float)Math.exp(-17*dt));
                if (a.restraint == Actor.HELD && a.restraintStyle == Actor.R_WALL && a.wallBraceDepth > 0)
                    target[2] = Math.max(target[2],-a.wallBraceDepth/Body.PX);
                st.gripTarget[k] = target.clone();
            } else st.gripTarget[k] = null;
            // Filter only free hands. A grip, strike or climb needs its exact contact.
            if (who != null && holds == null && !swimArm && a.restraint == 0 && a.mW == 0
                    && a.carryBody == 0 && c.phase == Phase.IDLE && a.phoneUp == 0
                    && who.fightTarget == 0 && st.tend < .001f && st.pray < .001f) {
                // Two short stages keep velocity continuous across curb steps.
                float ease = 1-(float)Math.exp(-29*dt);
                st.wristLead[k] = st.wristLead[k] == null ? target : lerp(st.wristLead[k], target, ease);
                if (st.freeWrist[k] != null) target = lerp(st.freeWrist[k], st.wristLead[k], ease);
                st.freeWrist[k] = target;
            } else st.freeWrist[k] = st.wristLead[k] = null;
            // a rifle off the floor: the other hand gets under it on the way up
            if (a.lifting(time) && main == null && a.lifting.stack.def.gunGrip > 1) {
                var hold = GunHolds.of(a.lifting.stack.def); float from = Actor.Reach.PICKUP.contact;
                float u = smooth(clamp01((float) (time - a.grabAt - from) / Math.max(.05f, Actor.Reach.PICKUP.end - from - .08f)));
                if (isMain) {
                    float[] port = hold.port(), at = torsoPoint(shoulder, port[0], port[1], port[2]);
                    target = lerp(target, at, u); dir = norm(lerp(dir, torsoDir(-.62f, .55f - Math.min(1, hold.fore() / 9f) * .21f, -.6f), u));
                } else target = lerp(target, within(shoulder, add(add(hand[0], new float[]{0, -1, 0}, 1.05f), itemDir[0], Math.min(hold.fore(), 6)), .985f), smooth(clamp01(u * 1.6f)));
            }
            // a hand going on or off a gun gets there, it doesn't bloody teleport
            int job = (main == null ? 0 : main.id.hashCode()) * 31 + (off == null ? 0 : off.id.hashCode()) + (sheathing ? 7 : 0) + (stowed != null ? 77 : 0) + (inHand ? 777 : 0) + (a.lifting(time) ? 7777 : 0);
            boolean settled = c.phase == Phase.IDLE && a.restraint == 0 && a.mW == 0 && a.carryBody == 0;
            if (st.handWas[k] != null && time - st.handSeen[k] < .1 && time > st.handSeen[k] && settled && job != st.handJob[k]) {
                st.handFrom[k] = sub(st.handWas[k], target); st.dirFrom[k] = st.dirWas[k]; st.poleFrom[k] = st.poleWas[k]; st.handTurn[k] = time - dt; st.handGoing[k] = st.handGo[k];   // already a frame into it, or it stalls for one
            }
            if (!settled) st.handFrom[k] = null;
            if (st.handFrom[k] != null) {
                float left = 1 - smooth(clamp01((float) (time - st.handTurn[k]) / .26f));
                if (left <= 0 || time < st.handTurn[k]) st.handFrom[k] = null;
                else {
                    target = add(target, st.handFrom[k], left);
                    // it was already moving: that doesn't stop dead because the grip changed
                    float since = (float) (time - st.handTurn[k]), fade = Math.max(0, 1 - since / .26f);
                    if (st.handGoing[k] != null) target = add(target, st.handGoing[k], since * fade * fade);
                    dir = norm(lerp(dir, st.dirFrom[k], left)); }
            }
            st.handGo[k] = st.handWas[k] == null || dt < 1e-4f || time - st.handSeen[k] > .1 ? null : add(new float[3], sub(target, st.handWas[k]), 1 / dt);
            if (k == 0) { a.acting *= (float) Math.exp(-4 * dt); a.actingAt = time; } if (st.handGo[k] != null) a.acting = Math.max(a.acting, (float) Math.sqrt(dot(st.handGo[k], st.handGo[k])) * Body.PX);
            st.handJob[k] = job; st.handWas[k] = target; st.dirWas[k] = norm(dir); st.handSeen[k] = time;
            float[] pole = norm(lerp(torsoDir(side * 0.45f, -0.25f, 1f), new float[]{side, 0.1f, 0.3f}, st.crouchBlend));
            if (rainArm > 0 && k == 0) pole = norm(lerp(pole, torsoDir(side, 0.35f, 0.15f), rainArm));
            // hands up: the elbows out to the sides at shoulder height, forearms standing straight up off them
            // on a call: the phone elbow out in front and down, so the hand comes up beside the ear and not across the mouth
            if (a.phoneEar && isMain && a.phoneUp > 0.01f) pole = norm(lerp(pole, torsoDir(side * 0.7f, -0.6f, -0.5f), smooth(clamp01(a.phoneUp))));
            if (a.handsUp > 0.01f && !swimArm) pole = norm(lerp(pole, torsoDir(side, -0.55f, 0.1f), smooth(a.handsUp)));
            if (swimArm) pole = norm(lerp(torsoDir(side, -0.5f, 0.3f), torsoDir(side * 0.7f, -0.1f, 0.8f), a.swimPose));
            // aiming side-on: the drawing elbow back along the line at the shoulder's height, the bow arm's elbow turned
            // down and out of the string's way; a crossbow's elbows down either side of the stock
            // (0.2.0, gamefixes: the bow's draw looked wrong - the drawing elbow rose over the head) the drawing elbow points
            // straight back and out at the height of the shoulder, the bow arm's elbow turned down
            if (bow && st.bowRaise > 0.001f)
                pole = norm(lerp(pole, isMain ? norm(new float[]{-aim[0] + perp[0] * 0.55f, -0.05f + 0.3f * c.draw - aim[1], -aim[2] + perp[2] * 0.55f}) : norm(new float[]{-perp[0] * 0.35f, -1, -perp[2] * 0.35f}), st.bowRaise));
            else if (crossbow && a.carryBody == 0)
                pole = main.gunGrip == 0 ? norm(lerp(norm(torsoDir(isMain ? 0.7f : -0.55f, -1f, 0.25f)), isMain ? norm(new float[]{perp[0] * 0.8f, -0.7f, perp[2] * 0.8f}) : norm(new float[]{-perp[0] * 0.4f, -1, -perp[2] * 0.4f}), Math.min(1, c.aim)))
                        : norm(lerp(torsoDir(side * .5f, longArm ? -.9f : -.45f, longArm ? .3f : .9f), add(new float[]{0, -1, 0}, perp, isMain ? longArm ? .55f : .3f : -.3f), Math.min(1, c.aim)));
            if (drawT >= 0 && gunNow != null) {
                float busyArm = smooth(clamp01(drawT / .2f)) * (1 - smooth(clamp01((drawT - .75f) / .25f)));
                pole = norm(lerp(pole, isMain ? longArm ? torsoDir(1, -.15f, .55f) : drawFrom(a.gaitStyle) == HIP ? torsoDir(.45f, .1f, 1) : torsoDir(1, -.35f, .25f) : torsoDir(side * .9f, -.5f, .3f), busyArm));
            }
            if (a.mW > 0 && holds == null && a.restraint == 0) {
                // Keep the elbow below the wrist in guard. Drive it forward only on the striking side.
                float drive = Math.max(0, side * a.mElbow);
                float[] guard = torsoDir(side * 0.65f, -1, 0.22f);
                float[] leading = torsoDir(side * 0.5f, 0.15f, -1);
                float flare = Math.max(0, side * a.mFlare);
                pole = norm(lerp(pole, lerp(lerp(guard, leading, drive), torsoDir(side, .12f, .25f), flare), a.mW));
            }
            // the elbow swings round with the hand, it doesn't flip the second a gun turns up in it
            if (st.handFrom[k] != null && st.poleFrom[k] != null) {
                float[] mid = lerp(pole, st.poleFrom[k], 1 - smooth(clamp01((float) (time - st.handTurn[k]) / .22f)));
                // from one side clean to the other: round by the outside, not through the middle where it'd flip
                float thin = 1 - (float) Math.sqrt(mid[0] * mid[0] + mid[1] * mid[1] + mid[2] * mid[2]);
                if (thin > 0) mid = add(mid, torsoDir(side, -.3f, 0), thin);
                pole = norm(mid);
            }
            st.poleWas[k] = pole;
            // while a gun's coming or going the elbow turns from where it actually is, so it can't swap sides in one frame
            float[] bend = pole;
            boolean scrap = a.mW > 0 && holds == null;   // Chris: fists cross the shoulder all day long, and every time they did the elbow swapped sides
            if ((sheathing || scrap || st.handFrom[k] != null) && st.elbowWas[k] != null) {
                float[] was = sub(st.elbowWas[k], lerp(shoulder, target, .5f));
                if (len(was) > .05f) { bend = lerp(norm(was), pole, 1 - (float) Math.exp(-(scrap ? 26 : 13) * dt)); bend = len(bend) > .05f ? norm(bend) : pole; }
            }
            float[] elbow = ik(shoulder, target, L_ARM1, L_ARM2, bend);
            st.elbowWas[k] = elbow.clone();
            float[] grip = add(elbow, norm(sub(target, elbow)), L_ARM2);
            float[] right = {torsoRight[0], torsoRight[1], torsoRight[2]};
            bone(seg[(k == 0 ? CharModel.Seg.R_ARM_UP : CharModel.Seg.L_ARM_UP).ordinal()], shoulder, elbow, right);
            bone(seg[(k == 0 ? CharModel.Seg.R_ARM_LO : CharModel.Seg.L_ARM_LO).ordinal()], elbow, grip, right);
            hand[k] = grip;
            fore[k] = norm(sub(grip, elbow));
            if (holds != null && holds.family == Family.SHIELD) {
                // The grip remains in the palm while the face turns with the forearm and torso.
                dir=norm(lerp(torsoUp,add(new float[3],fore[k],-1),c.blocking?0:.2f));
                itemAcross[k]=c.blocking ? torsoDir(1,0,0) : torsoDir(0,0,-1);
            } else itemAcross[k]=torsoDir(1,0,0);
            itemDir[k] = norm(dir);
            if (isMain && gunNow != null) {
                float[] d = itemDir[k];
                if (across == null) across = longArm ? new float[]{d[2], 0, -d[0]} : torsoDir(-1, 0, 0);
                itemAcross[k] = norm(sub(across, add(new float[3], d, dot(across, d))));
            }
        }
    }

    /** Support hand on the same physical handle, in figure pixels. Swords grip below the lead hand. */
    public static float supportOffset(ItemDef weapon) {
        return (weapon.family == Family.SWORD ? -.125f : .20f) / Body.PX;
    }

    /** Both hands must be reachable before solving either arm. Intersect their equal-radius reach spheres. */
    private static float[] sharedGrip(float[] target,float[] dir,float[] lead,float[] support,float along) {
        float[] other=add(support,dir,-along),delta=sub(other,lead);
        float distance=(float)Math.sqrt(dot(delta,delta)),radius=L_ARM1+L_ARM2-.05f;
        float[] axis=norm(delta),middle=lerp(lead,other,.5f),offset=sub(target,middle);
        float half=Math.min(radius-.01f,distance*.5f);
        float parallel=Math.clamp(dot(offset,axis),-radius+half,radius-half);
        float[] lateral=sub(offset,add(new float[3],axis,dot(offset,axis)));
        float length=(float)Math.sqrt(dot(lateral,lateral));
        float limit=(float)Math.sqrt(Math.max(0,radius*radius-(Math.abs(parallel)+half)*(Math.abs(parallel)+half)));
        float[] result=add(add(middle,axis,parallel),lateral,length>limit?limit/length:1);
        float inner=Math.abs(L_ARM1-L_ARM2)+.05f;
        if(len(sub(result,lead))<inner)result=add(lead,axis,inner);
        if(len(sub(result,other))<inner)result=add(other,axis,-inner);
        return result;
    }

    /** Whether someone is at a repair (hammer in hand, bent to the damage). */
    public static boolean repairing(Actor a){return a.working!=null && a.working.action.equals("repair");}

    /**
     * (0.4.7, gamefixes: every NPC interaction animated) the works done with the hands - milking, shearing, butchering,
     * sowing, harvesting, picking, gathering by hand, burying, lighting a fire, stealing, lifting a purse: how the body
     * takes to each, {crouch, lean, rhythm (rad/s), the hands' stroke (px), the hands' height above the feet (m),
     * alternate hands (1) or together (0)}; null for any other work (a swing, a station, a meal have their own).
     */
    static final java.util.Map<String, float[]> HAND_WORK = java.util.Map.ofEntries(
            java.util.Map.entry("milk", new float[]{6.8f, 0.22f, 7.5f, 1.4f, 0.45f, 1}),
            java.util.Map.entry("shear", new float[]{3.2f, 0.42f, 5.0f, 2.2f, 0.75f, 0}),
            java.util.Map.entry("butcher", new float[]{6.0f, 0.38f, 4.2f, 2.6f, 0.3f, 0}),
            java.util.Map.entry("sow", new float[]{2.4f, 0.48f, 3.6f, 1.6f, 0.15f, 1}),
            java.util.Map.entry("harvest", new float[]{4.5f, 0.5f, 4.0f, 2.0f, 0.25f, 1}),
            java.util.Map.entry("pick", new float[]{0f, -0.2f, 3.0f, 3.2f, 2.2f, 1}),
            java.util.Map.entry("gather", new float[]{4.0f, 0.45f, 4.4f, 1.8f, 0.3f, 1}),
            java.util.Map.entry("bury", new float[]{7.0f, 0.3f, 3.2f, 1.8f, 0.05f, 0}),
            java.util.Map.entry("light", new float[]{7.2f, 0.34f, 9.0f, 0.9f, 0.15f, 0}),
            java.util.Map.entry("steal", new float[]{1.0f, 0.2f, 2.0f, 0.8f, 0.95f, 0}),
            java.util.Map.entry("pickpocket", new float[]{1.2f, 0.12f, 2.5f, 0.6f, 0.95f, 0}));
    static float[] handWork(Actor a) {
        var w = a.working;
        if (w == null) return null;
        String act = w.action.startsWith("sow_") ? "sow" : w.action;
        float[] spec = HAND_WORK.get(act);
        if (spec == null || act.equals("gather") && w.target instanceof rpg.objects.Node n && n.kind == rpg.objects.Node.Kind.FISH) return null;
        return spec;
    }
    /** (0.4.7) Where the hands work: the thing worked on, or (on oneself: a grave, a fire) the ground just ahead. */
    static float[] handWorkAt(Actor a, float[] spec) {
        var w = a.working;
        float fx = (float) -Math.sin(a.yaw), fz = (float) -Math.cos(a.yaw);
        boolean self = w.target == null || w.target.id() == a.id;
        float x = self ? a.x + fx * 0.6f : w.target.ax(), z = self ? a.z + fz * 0.6f : w.target.az();
        float d = (float) Math.hypot(x - a.x, z - a.z);
        // no further than an arm's length ahead, whatever the target's middle is (a cow's, a tree's)
        // (overhead, into a bough, the hands go up nearly straight: an arm cannot reach far ahead and high at once)
        float most = spec[4] > 1.2f ? 0.12f : 0.7f;
        if (d > most) { x = a.x + (x - a.x) / d * most; z = a.z + (z - a.z) / d * most; }
        return new float[]{x, a.y + spec[4], z};
    }

    /** Whether someone sits at a table where food is served (a diner, a restaurant): they eat and drink while they sit. */
    /** Hand to the top of a bottle (figure pixels). */
    private static final float BOTTLE = 5.2f;
    static boolean dining(rpg.ai.Npc n) {
        var pl = dark.world.DevCity.placeAt(n.x, n.z);
        return pl != null && (pl.use == dark.world.DevCity.Use.DINER || pl.use == dark.world.DevCity.Use.RESTAURANT);
    }
    /** (0.3.5) How far up toward the mouth the hand is while eating or drinking (0 .. 1), or -1 when not. */
    static float eating(Actor a) {
        var w = a.working;
        if (w == null || !(w.action.equals("eat") || w.action.equals("drink"))) return -1;
        if (w.action.equals("drink")) return smoothS(clamp01(w.t / 0.45f));
        float ph = w.t / 0.7f % 1;   // a bite each 0.7 s: up, a moment there, down to chew
        return ph < 0.35f ? smoothS(ph / 0.35f) : ph < 0.55f ? 1 : 1 - smoothS((ph - 0.55f) / 0.45f) * 0.7f;
    }
    /** Where the mouth is this frame. Howard: they were all pouring it in their ears. */
    private float[] mouthAt = new float[3];
    private static float smoothS(float x) { return x * x * (3 - 2 * x); }



    /** The fishing tool in the hand while fishing is under way at a fishing spot (gamefixes: fishing is animated), or null. */
    static ItemDef fishing(Actor a) {
        var w = a.working;
        if (w == null || !(w.target instanceof rpg.objects.Node n) || n.kind != rpg.objects.Node.Kind.FISH) return null;
        ItemDef t = a.main();
        return t != null && t.toolSkill == rpg.skill.Skill.FISHING ? t : null;
    }

    /**
     * Where each hand goes, fishing, by the tool and how far through the work it is. A rod: swung back over the shoulder
     * and cast forward (the first half second), then held out low with the tip up, nodding with the line, the other hand
     * at the reel - turning it as the work comes to its end. A net: gathered at the chest, flung out and down with both
     * hands, then its line held low in front. A crab cage: carried out and lowered to the water at arm's length.
     */
    private float[][] fishPose(Actor a, State st, float[] shoulder, int side, boolean isMain, double time, Body b) {
        ItemDef tool = fishing(a);
        var w = a.working;
        float t = Math.max(0, w.t), left = w.duration - t;
        float haul = smooth(Math.clamp(1 - left / 0.8f, 0, 1));
        if (tool == Items.FISHING_ROD) {
            float cast = Math.min(1, t / 0.55f), e = cast * cast * (3 - 2 * cast);
            float[] back = torsoPoint(shoulder, side * 0.8f, 2.8f, 2.6f), out = torsoPoint(shoulder, side * 0.4f, -4.0f, -7.2f);
            float bob = (float) Math.sin(time * 2.3 + a.id) * 0.06f;
            float[] dirBack = norm(torsoDir(0, 0.6f, 0.8f)), dirOut = norm(torsoDir(0, 0.62f + bob, -0.78f));
            float[] main = cast < 1 ? lerp(back, out, e) : out;
            float[] mdir = cast < 1 ? norm(lerp(dirBack, dirOut, e)) : dirOut;
            if (isMain) return new float[][]{lerp(main,back,haul*0.45f), mdir};
            // the other hand on the reel, a hand's width down the butt; it winds as the catch comes in
            float[] reel = add(main, mdir, -3.2f);
            if (left < 0.8f) { float r = (float) (time * 9); reel = add(add(reel, torsoRight, (float) Math.cos(r) * 0.7f), torsoUp, (float) Math.sin(r) * 0.7f); }
            return new float[][]{add(reel, torsoRight, -0.6f), mdir};
        }
        if (tool == Items.FISHING_NET) {
            float fling = Math.min(1, t / 0.5f), e = (float) Math.sin(Math.PI * 0.5f * fling);
            float[] chest = torsoPoint(shoulder, -side * 1.2f, -3.5f, -2.0f), flung = torsoPoint(shoulder, side * 0.8f, -6.0f, -8.0f), held = torsoPoint(shoulder, side * 0.5f, -7.8f, -5.0f);
            float[] p = fling < 1 ? lerp(chest, flung, e) : lerp(flung, held, Math.min(1, (t - 0.5f) / 0.6f));
            return new float[][]{lerp(p,chest,haul), norm(torsoDir(0, -0.6f, -0.8f))};
        }
        // a crab cage, lowered to arm's length and held there
        float lower = Math.min(1, t / 0.9f), e = lower * lower * (3 - 2 * lower);
        float[] carried = torsoPoint(shoulder, side * 0.9f, -6.0f, -3.5f), down = torsoPoint(shoulder, side * 1.4f, -9.5f, -7.0f);
        return new float[][]{lerp(lerp(carried, down, e),carried,haul), new float[]{0, -1, 0}};
    }

    private static float smooth(float t) { return t*t*(3-2*t); }

    private static void liftOff(State st, int k, float swingTime) {
        st.stance[k] = false;
        st.swing[k] = 0;
        st.swingTime[k] = swingTime;
        System.arraycopy(st.foot[k], 0, st.from[k], 0, 3);
        System.arraycopy(st.foot[k], 0, st.to[k], 0, 3);
    }

    /**
     * Where a swinging foot will land: under where the body will be when it comes down, out to its own side, and half a
     * stance further along the body's velocity, so that the body passes over it at mid-stance.
     */
    private static void stepTarget(Actor a, State st, int k, float hipX, float timeLeft, float stanceTime, float vx, float vz) {
        float px = a.x + vx * (timeLeft + stanceTime * 0.5f), pz = a.z + vz * (timeLeft + stanceTime * 0.5f);
        float rx = (float) Math.cos(a.yaw), rz = (float) -Math.sin(a.yaw);
        float side = (k == 0 ? 1 : -1) * hipX * Body.PX;
        st.to[k][0] = px + rx * side;
        st.to[k][1] = a.y;
        st.to[k][2] = pz + rz * side;
    }

    /**
     * A step never aims further from its hip than a leg can land it (a start from rest predicts a long way ahead) - from
     * the hip where it will be when the foot comes down (ox, oz: the body's travel until then), not where it is now.
     */
    private static void capStep(Actor a, State st, int k, float hipX, float maxPx, float ox, float oz) {
        float rx = (float) Math.cos(a.yaw), rz = (float) -Math.sin(a.yaw);
        float side = (k == 0 ? hipX : -hipX) * Body.PX;
        float cx = a.x + ox + rx * side, cz = a.z + oz + rz * side;
        float dx = st.to[k][0] - cx, dz = st.to[k][2] - cz, d = (float) Math.hypot(dx, dz), max = maxPx * Body.PX;
        if (d <= max) return;
        st.to[k][0] = cx + dx / d * max; st.to[k][2] = cz + dz / d * max;
    }

    private static void plant(Actor a, State st, int k) {
        // (0.4.6, gamefixes: footsteps in time with the actual steps of the feet) the figure's foot is down: counted, for the
        // footfall's sound (heard when the game next looks: Actor.footPlants)
        if (!st.stance[k]) { a.footPlants++; a.footPlantSeen = System.nanoTime(); if (a.grounded && a.swimMode == 0) Prints.push(st.to[k][0], a.y, st.to[k][2], a.yaw, false, a.mud); }
        if (st.carried == k) st.carried = -1;
        st.stance[k] = true;
        st.swing[k] = 0;
        System.arraycopy(st.to[k], 0, st.foot[k], 0, 3);
        st.foot[k][1] = a.y;
    }

    /** s through the move as the arm should show it: the wind-up draws back (from the rest pose) and comes forward to meet the strike. */
    /**
     * (0.3.1) The same, with the fighter's own timing: a raw fighter's wind-up hangs back and then jerks (the cock comes
     * late), a trained one draws back smoothly and early; through the cut a master snaps through the middle.
     */
    static float strikeS(Actor a, Actor.Combat c) {
        float atk = CombatSystem.mastery(a, Skill.ATTACK);
        return switch (c.phase) {
            case WINDUP -> { float u = Math.min(1, c.t / Math.max(1e-3f, c.windup)); yield -0.3f * (float) Math.sin(Math.PI * Math.pow(u, 1.2 + 1.3 * (1 - atk))); }
            case ACTIVE -> { float sw = c.sweep, snap = sw * sw * sw * (sw * (sw * 6 - 15) + 10); yield sw + (snap - sw) * 0.6f * atk; }
            case RECOVER -> 1f;
            default -> 0f;
        };
    }

    /** How much of the strike's pose is showing: easing in from rest through the wind-up, back out through the recovery. */
    /** (0.3.1) The same, with Defense in the recovery: a guarded fighter is back behind the weapon early and cleanly. */
    static float strikeWeight(Actor a, Actor.Combat c) {
        float def = CombatSystem.mastery(a, Skill.DEFENSE);
        return switch (c.phase) {
            case WINDUP -> { float u = Math.min(1, c.t / Math.max(1e-3f, c.windup)); yield 1 - (float) Math.pow(1 - u, 2.2); }   // drawn back, slowing as it cocks
            case ACTIVE -> 1f;
            case RECOVER -> { float u = Math.min(1, c.t / Math.max(1e-3f, c.recover) * (0.8f + 0.55f * def)); yield 1 - u * u * (3 - 2 * u); }
            default -> 0f;
        };
    }

    /** CombatSystem.grip for a move the actor is not (yet) making, from the main hand. */
    private static float[] gripAs(Actor a, Move m, float s, boolean offHand) {
        boolean was = a.cs.offHand;
        a.cs.offHand = offHand;
        float[] g = CombatSystem.grip(a, m, s);
        a.cs.offHand = was;
        return g;
    }

    // ------------------------------------------------------------------ figure space <-> world
    static float[] toFigure(Actor a, float x, float y, float z) {
        float dx = x - a.x, dy = y - a.y, dz = z - a.z;
        float rx = (float) Math.cos(a.yaw), rz = (float) -Math.sin(a.yaw), bx = (float) Math.sin(a.yaw), bz = (float) Math.cos(a.yaw);
        return new float[]{(dx * rx + dz * rz) / Body.PX, dy / Body.PX, (dx * bx + dz * bz) / Body.PX};
    }

    /** A figure-space point on the ground, as it will lie once the body has turned a further extra radians. */
    static float[] toWorldTurned(Actor a, float fx, float fz, float extra) {
        float y = a.yaw + extra, rx = (float) Math.cos(y), rz = (float) -Math.sin(y), bx = (float) Math.sin(y), bz = (float) Math.cos(y);
        return new float[]{a.x + (fx * rx + fz * bx) * Body.PX, a.y, a.z + (fx * rz + fz * bz) * Body.PX};
    }

    static float[] toWorld(Actor a, float fx, float fy, float fz) {
        float rx = (float) Math.cos(a.yaw), rz = (float) -Math.sin(a.yaw), bx = (float) Math.sin(a.yaw), bz = (float) Math.cos(a.yaw);
        return new float[]{a.x + (fx * rx + fz * bx) * Body.PX, a.y + fy * Body.PX, a.z + (fx * rz + fz * bz) * Body.PX};
    }

    private static float[] toFigureDir(Actor a, float x, float y, float z) {
        float rx = (float) Math.cos(a.yaw), rz = (float) -Math.sin(a.yaw), bx = (float) Math.sin(a.yaw), bz = (float) Math.cos(a.yaw);
        return new float[]{x * rx + z * rz, y, x * bx + z * bz};
    }

    /** A direction along the torso's axes: x right, y up, z back. */
    private float[] torsoDir(float x, float y, float z) {
        return new float[]{torsoRight[0] * x + torsoUp[0] * y + torsoBack[0] * z, torsoRight[1] * x + torsoUp[1] * y + torsoBack[1] * z, torsoRight[2] * x + torsoUp[2] * y + torsoBack[2] * z};
    }

    /**
     * (gamefixes: reload animations) Where the support hand is through a reload, by mechanism: keyed points between the
     * gun (the grip hand, the barrel's line, its right) and the magazine pouch on the support side's belt, eased between.
     */
    private float[] reloadHand(ItemDef weapon, float u, float beat, float total, float[] grip, float[] along, float[] right, float[] shoulder) {
        float[] up = {0, 1, 0}, down = {0, -1, 0};
        float[] pouch = torsoPoint(shoulder, -0.2f, -9.4f, -1.6f);
        float[][] k; float[] ts;
        switch (weapon.gunAction) {
            case ItemDef.GUN_MAGAZINE_PISTOL -> {
                float[] well = add(grip, down, 2.2f), seated = add(grip, down, 0.8f), slide = add(add(grip, up, 1.3f), along, 1.6f), racked = add(add(grip, up, 1.3f), along, -0.3f);
                ts = new float[]{0, 0.12f, 0.3f, 0.5f, 0.6f, 0.72f, 0.84f, 1f};
                k = new float[][]{seated, well, pouch, well, seated, slide, racked, seated};
            }
            case ItemDef.GUN_CYLINDER -> {
                float[] cyl = add(add(grip, along, 1.3f), right, -1.1f), punched = add(cyl, up, 1.2f), closed = add(cyl, right, 1.0f);
                ts = new float[]{0, 0.12f, 0.26f, 0.48f, 0.66f, 0.76f, 0.86f, 1f};
                k = new float[][]{cyl, cyl, punched, pouch, cyl, add(cyl, along, 0.6f), closed, cyl};
            }
            case ItemDef.GUN_SHELLS -> {
                // shell after shell from the belt into the loading port under the receiver, then the fore-end worked
                float[] port = add(add(grip, along, 2.6f), down, 1.2f), pushed = add(port, along, 1.3f), fore = add(add(grip, along, XBOW_FORE), down, 1.4f);
                float shells = beat > 0 && total > 0 ? Math.max(1, total / beat) : 1;
                if ("lever_carbine".equals(weapon.id)) {
                    port = add(add(grip, along, 1.6f), right, -.85f);
                    pushed = add(port, along, .95f);
                    shells = Math.max(1, weapon.maxCharges);
                }
                if (u > 1 - 0.12f / shells && u > 0.85f) { float p = clamp01((u - 0.85f) / 0.15f); return add(fore, along, -2.4f * (float) Math.sin(Math.PI * p)); }
                float ph = (u * shells) % 1f;
                ts = new float[]{0, 0.4f, 0.62f, 0.8f, 1f};
                k = new float[][]{pouch, port, pushed, port, pouch};
                u = ph;
            }
            case ItemDef.GUN_BOLT -> {
                float[] well = add(add(grip, along, 2.4f), down, 1.8f), bolt = add(add(add(grip, along, 0.8f), right, 1.4f), up, 0.6f);
                ts = new float[]{0, 0.1f, 0.28f, 0.48f, 0.58f, 0.68f, 0.76f, 0.86f, 1f};
                k = new float[][]{well, well, pouch, well, add(well, up, 0.8f), bolt, add(bolt, up, 0.8f), add(add(bolt, up, 0.8f), along, -1.6f), bolt};
            }
            case ItemDef.GUN_BELT -> {
                float[] cover = add(add(grip, along, 2.2f), up, 1.6f), lifted = add(cover, up, 2.4f), tray = add(add(grip, along, 2.6f), up, 1.0f);
                ts = new float[]{0, 0.14f, 0.26f, 0.46f, 0.64f, 0.78f, 0.9f, 1f};
                k = new float[][]{cover, cover, lifted, pouch, tray, lifted, cover, cover};
            }
            default -> {
                // a rifle's or an SMG's magazine: the empty out, a fresh one from the belt, seated, the charging handle pulled
                float[] well = add(add(grip, along, 2.6f), down, 1.8f), handle = add(add(add(grip, along, 1.0f), up, 1.1f), right, 0.9f);
                var model = dark.item.Guns.model(weapon);
                if (model != null) {
                    float mag = model.look().feed() == GunModels.FEED_DRUM ? 3.5f : 1.2f + model.look().feedLen() * .11f;
                    well = add(add(grip, along, Math.min(2.6f, GunHolds.of(weapon).fore() * .53f)), down, mag);
                }
                ts = new float[]{0, 0.1f, 0.28f, 0.60f, 0.72f, 0.78f, 0.88f, 1f};
                k = new float[][]{well, well, pouch, well, add(well, up, 0.9f), handle, add(handle, along, -1.5f), handle};
            }
        }
        int i = 0;
        while (i < ts.length - 2 && u > ts[i + 1]) i++;
        float f = smooth(clamp01((u - ts[i]) / Math.max(1e-3f, ts[i + 1] - ts[i])));
        return lerp(k[i], k[i + 1], f);
    }

    static final int HIP = 0, WAIST = 1, SHOULDER = 2;
    /** Where a handgun lives: a belt holster, down the front of the trousers, or under the jacket. */
    static int drawFrom(Gait.Style s) {
        return switch (s) { case MAFIA, YAKUZA, POSH -> SHOULDER; case DEMONIOS, KINFOLK, THUG, GANGSTER, VAGRANT -> WAIST; default -> HIP; };
    }
    static boolean oneHanded(Gait.Style s) { return s == Gait.Style.MAFIA || s == Gait.Style.KINFOLK; }

    /** Shoulders come forward and in behind a gun, and get shoved back when it goes off. */
    private float[] gunShoulder(float[] tm, Body b, int side, float up, boolean longArm, boolean oneHand, float hit) {
        float[] at = point(tm, side * b.shoulderX(), b.shoulderY() - b.hipY(), 0);
        if (up < .001f || oneHand && side < 0) return at;
        boolean main = side > 0;
        return torsoPoint(at, -side * .8f * up, (main && longArm ? .9f : .4f) * up, (longArm ? main ? -.7f : -1.9f : -1.8f) * up + (main ? .7f : .3f) * hit * up);
    }

    /** A pistol that's out but not up: both hands on it at the belt, or hanging off one arm. */
    private float[][] pistolLow(Actor a, float[] shoulder, float theta, float runF, float speed) {
        float swing = (float) Math.sin(theta), run = smooth(clamp01(runF * 1.6f));
        float[] at, way;
        if (oneHanded(a.gaitStyle)) {
            boolean kin = a.gaitStyle == Gait.Style.KINFOLK;
            at = torsoPoint(shoulder, kin ? 1.7f : .9f, -8.0f, (kin ? -1.5f : -2.2f) - 2.0f * swing); way = torsoDir(kin ? .16f : .02f, -.9f, -.42f - .3f * swing);
        } else { at = torsoPoint(shoulder, -4.3f, -5.8f, -5.0f); way = torsoDir(-.10f, -.66f, -.75f); }
        if (run > 0) {
            at = lerp(at, torsoPoint(shoulder, .1f, -5.9f + 1.5f * swing, -3.4f - 3.2f * swing), run);
            way = lerp(way, torsoDir(-.12f, .25f + .45f * swing, -.9f), run);
        }
        return new float[][]{at, norm(way)};
    }

    /** What the other hand does meanwhile: flat on the belly, hauling the shirt up, or holding the lapel open. */
    private float[] freeHand(Gait.Style s, float[] shoulder) {
        return switch (drawFrom(s)) { case WAIST -> torsoPoint(shoulder, 3.2f, -5.9f, -3.7f); case SHOULDER -> torsoPoint(shoulder, 1.0f, -4.6f, -4.6f); default -> torsoPoint(shoulder, 3.4f, -5.5f, -3.6f); };
    }

    /** As far along a line as the arm gets. */
    private static float[] push(float[] from, float[] way, float[] shoulder, float reach) {
        float[] o = sub(from, shoulder);
        float mid = -dot(o, way), room = reach * reach - dot(o, o) + mid * mid;
        return room <= 0 ? add(shoulder, norm(add(o, way, mid)), reach) : add(from, way, mid + (float) Math.sqrt(room));
    }

    /** Through the keys without stopping at each one like a bloody clock hand; stops only where two are the same. */
    private static float[] along(float t, float[] ts, float[][] k) {
        int n = ts.length - 1, i = 0;
        while (i < n - 1 && t > ts[i + 1]) i++;
        float w = ts[i + 1] - ts[i], u = clamp01((t - ts[i]) / w), u2 = u * u, u3 = u2 * u;
        float[] out = new float[3], m0 = new float[3], m1 = new float[3];
        if (i > 0 && k[i] != k[i - 1] && k[i + 1] != k[i]) m0 = add(m0, sub(k[i + 1], k[i - 1]), .8f * w / (ts[i + 1] - ts[i - 1]));
        if (i < n - 1 && k[i + 2] != k[i + 1] && k[i + 1] != k[i]) m1 = add(m1, sub(k[i + 2], k[i]), .8f * w / (ts[i + 2] - ts[i]));
        for (int x = 0; x < 3; x++) out[x] = k[i][x] * (2 * u3 - 3 * u2 + 1) + k[i + 1][x] * (3 * u2 - 2 * u3) + m0[x] * (u3 - 2 * u2 + u) + m1[x] * (u3 - u2);
        return out;
    }

    private float[] torsoPoint(float[] origin, float x, float y, float z) {
        return new float[]{origin[0] + torsoRight[0] * x + torsoUp[0] * y + torsoBack[0] * z, origin[1] + torsoRight[1] * x + torsoUp[1] * y + torsoBack[1] * z,
                origin[2] + torsoRight[2] * x + torsoUp[2] * y + torsoBack[2] * z};
    }

    /**
     * (0.2.2, gamefixes: the sheathe system) Where a put-away item rides, in the torso's frame (figure pixels, +x the
     * figure's left, +y up from the hips, +z its back): {grip, direction from the grip to the tip, the item's broad side}.
     * A bow, a crossbow, a staff, a great weapon or a polearm goes across the back, the hilt or the top over the right
     * shoulder where the right hand finds it; a shield flat on the back; a one-handed weapon at the hip, the main hand's
     * on the left (drawn across the body), the off hand's on the right behind the pouch. Over a pack or a cape, further out.
     */
    static float[][] sheathPlace(ItemDef d, boolean mainHand, Body b, boolean pack, boolean cape) {
        float back = b.torso[2] * b.depth / 2f + 0.9f + (pack ? 2.6f : 0) + (cape ? 0.4f : 0), w = b.torso[0] * b.girth / 2f, h = b.torso[1];
        Family f = d.family;
        if (d.gunGrip == 1) return new float[][]{{w + .7f, 1, .6f}, norm(new float[]{.06f, -1, .05f}), {1, 0, 0}};
        if (f == Family.SHIELD) return new float[][]{{0, h * 0.5f, back + 0.3f}, {0, 1, 0}, {-1, 0, 0}};
        if (f == Family.BOW) return new float[][]{{0, h * 0.55f, back}, norm(new float[]{-0.45f, 0.89f, 0}), {1, 0, 0}};
        // (0.3.0, gamefixes: crossbows in third person) slung butt-down across the small of the back, the prod up behind the
        // shoulders and lying flat across them - it was hung prod-down, the limbs splayed at the backs of the knees
        // (DarkProject) a rifle slung on its strap: diagonally across the back, butt at the hip and muzzle over the shoulder,
        // its side to the back so its profile shows (a crossbow's prod lies across the shoulders; a rifle is seen edge-on that way)
        if (f == Family.CROSSBOW && d.gw >= 3) return new float[][]{{0, h * 0.5f, back + 0.2f}, norm(new float[]{0.6f, 0.8f, 0}), {0, 0, -1}};
        if (f == Family.CROSSBOW) return new float[][]{{w * 0.15f, h * 0.12f, back + 0.5f}, norm(new float[]{-0.18f, 0.98f, 0}), {1, 0, 0}};
        if (f == Family.SPEAR || f == Family.HALBERD) return new float[][]{{0, h * 0.45f, back}, norm(new float[]{-0.33f, 0.94f, 0}), {1, 0, 0}};
        // an axe, a hammer or a club hangs head up (its haft from the left hip to over the right shoulder); a blade hilt up
        if (d.twoHanded() && (f == Family.AXE || f == Family.WARHAMMER || f == Family.MACE)) return new float[][]{{w * 0.5f, h * 0.2f, back}, norm(new float[]{-0.55f, 0.83f, 0}), {1, 0, 0}};
        if (d.twoHanded()) return new float[][]{{-w * 0.55f, h * 1.02f, back}, norm(new float[]{0.55f, -0.83f, 0}), {1, 0, 0}};
        float side = mainHand ? 1 : -1;
        return new float[][]{{side * (w + 0.7f), 1.6f, mainHand ? -1.0f : 1.4f}, norm(new float[]{side * 0.12f, -0.72f, 0.68f}), {0, 0, 1}};
    }

    // ------------------------------------------------------------------ small vector and matrix tools
    /** A crossbow at the port: the trigger hand from the right shoulder (px: across, up, forward). */
    static final float[] XBOW_PORT = {-2.2f, -6.0f, -4.6f};
    /** A shouldered crossbow's grip against the cheek point (px up; the eye is a little above it), and the fore-hand's place along the stock (px from the grip). */
    static final float XBOW_SIGHT = 0.2f, XBOW_FORE = 6.2f;

    /** Two-bone IK: the middle joint for a chain from a toward t, bending toward the pole. */
    static float[] ik(float[] a, float[] t, float l1, float l2, float[] pole) {
        float[] d = sub(t, a);
        float dist = len(d);
        float min = Math.abs(l1 - l2) + 0.01f, max = l1 + l2 - 0.001f;
        float dc = Math.max(min, Math.min(max, dist));
        float[] dir = dist < 1e-4f ? new float[]{0, -1, 0} : new float[]{d[0] / dist, d[1] / dist, d[2] / dist};
        float along = (l1 * l1 - l2 * l2 + dc * dc) / (2 * dc);
        float h = (float) Math.sqrt(Math.max(0, l1 * l1 - along * along));
        float pd = dot(pole, dir);
        float[] p = {pole[0] - dir[0] * pd, pole[1] - dir[1] * pd, pole[2] - dir[2] * pd};
        float pl = len(p);
        if (pl < 1e-4f) p = Math.abs(dir[1]) < 0.9f ? norm(cross(dir, new float[]{0, 1, 0})) : new float[]{1, 0, 0};
        else p = new float[]{p[0] / pl, p[1] / pl, p[2] / pl};
        return new float[]{a[0] + dir[0] * along + p[0] * h, a[1] + dir[1] * along + p[1] * h, a[2] + dir[2] * along + p[2] * h};
    }

    /** A segment's matrix: origin at the joint, its -y running to the child joint, its x as near the given right as can be. */
    static void bone(float[] m, float[] from, float[] to, float[] right) {
        float[] y = norm(sub(from, to));
        float d = dot(right, y);
        float[] x = {right[0] - y[0] * d, right[1] - y[1] * d, right[2] - y[2] * d};
        if (len(x) < 1e-3f) x = Math.abs(y[2]) < 0.9f ? cross(y, new float[]{0, 0, 1}) : new float[]{1, 0, 0};
        x = norm(x);
        float[] z = cross(x, y);
        m[0] = x[0]; m[1] = x[1]; m[2] = x[2]; m[3] = 0;
        m[4] = y[0]; m[5] = y[1]; m[6] = y[2]; m[7] = 0;
        m[8] = z[0]; m[9] = z[1]; m[10] = z[2]; m[11] = 0;
        m[12] = from[0]; m[13] = from[1]; m[14] = from[2]; m[15] = 1;
    }

    static void identity(float[] m) { java.util.Arrays.fill(m, 0); m[0] = m[5] = m[10] = m[15] = 1; }
    static void translate(float[] m, float x, float y, float z) { for (int i = 0; i < 4; i++) m[12 + i] += m[i] * x + m[4 + i] * y + m[8 + i] * z; }
    static void rotX(float[] m, float a) { float c = (float) Math.cos(a), s = (float) Math.sin(a); for (int i = 0; i < 4; i++) { float y = m[4 + i], z = m[8 + i]; m[4 + i] = y * c + z * s; m[8 + i] = -y * s + z * c; } }
    static void rotY(float[] m, float a) { float c = (float) Math.cos(a), s = (float) Math.sin(a); for (int i = 0; i < 4; i++) { float x = m[i], z = m[8 + i]; m[i] = x * c - z * s; m[8 + i] = x * s + z * c; } }
    static void rotZ(float[] m, float a) { float c = (float) Math.cos(a), s = (float) Math.sin(a); for (int i = 0; i < 4; i++) { float x = m[i], y = m[4 + i]; m[i] = x * c + y * s; m[4 + i] = -x * s + y * c; } }
    private static float ease(float t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }

    static float[] point(float[] m, float x, float y, float z) { return new float[]{m[0] * x + m[4] * y + m[8] * z + m[12], m[1] * x + m[5] * y + m[9] * z + m[13], m[2] * x + m[6] * y + m[10] * z + m[14]}; }

    static float[] add(float[] a, float[] b, float s) { return new float[]{a[0] + b[0] * s, a[1] + b[1] * s, a[2] + b[2] * s}; }
    static float[] sub(float[] a, float[] b) { return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    static float[] lerp(float[] a, float[] b, float t) { return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t}; }
    static float dot(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    static float len(float[] a) { return (float) Math.sqrt(dot(a, a)); }
    static float[] norm(float[] a) { float l = len(a); return l < 1e-6f ? new float[]{0, -1, 0} : new float[]{a[0] / l, a[1] / l, a[2] / l}; }
    static float[] cross(float[] a, float[] b) { return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    static float clamp01(float v) { return Math.max(0, Math.min(1, v)); }
    static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
    static float wrap(float a) { while (a > Math.PI) a -= (float) (2 * Math.PI); while (a < -Math.PI) a += (float) (2 * Math.PI); return a; }

    /**
     * (0.3.1, gamefixes: getting on and off a ladder looked unnatural - the arms snapped up to the rungs in a frame and the
     * feet were simply there) how far the limbs have gone over to the ladder: the hands reach up for the rungs through
     * the mount (the near hand first), the feet follow a moment after, and stepping off at the bottom gives them back.
     */
    static float ladderWeight(Actor a, boolean hand, int side) {
        var c = a.climb;
        if (c == null) return 1;
        float k = c.t / Math.max(0.01f, c.duration);
        float lag = hand ? (side > 0 ? 0f : 0.15f) : (side > 0 ? 0.3f : 0.5f);
        return switch (c.phase) {
            case MOUNT -> smooth(clamp01((k - lag) / 0.5f));
            case STEP_OFF -> 1 - smooth(clamp01((k - (hand ? 0.35f : 0f)) / 0.6f));
            default -> 1;
        };
    }

    /** (0.3.0) Whether the figure is drawn climbing a ladder (the player's Ladders climb, or an NPC on a ladder off the ground). */
    static boolean onLadder(Actor a) {
        if (a.climb != null) return a.climb.phase != rpg.actor.Ladders.Phase.STEP_OFF;
        return a.onLadder && !a.grounded;
    }

    /**
     * (0.3.0) A hand or foot on a ladder, in the figure's frame: diagonal pairs (a hand with the opposite foot) move
     * together, half a cycle from the other pair. Each limb holds its rung while the body climbs one rung past it, then
     * lifts - out from the ladder and back in - to the rung two above where it was; a cycle is two rungs climbed. Going
     * down runs the same cycle backward. Held still, every limb stays where it is.
     */
    static float[] ladderLimb(Actor a, int side, boolean hand, float hipX) {
        float rung = rpg.actor.Ladders.RUNG / Body.PX;
        float pairOffset = hand ? (side > 0 ? 0f : 0.5f) : (side > 0 ? 0.5f : 0f);
        float u = (float) (a.climbPhase / 2 + pairOffset); u -= (float) Math.floor(u);
        float rel, out;
        if (u < 0.5f) { rel = 0.5f - u * 2; out = 0; }
        else { float k = (u - 0.5f) * 2, e = k * k * (3 - 2 * k); rel = -0.5f + e; out = (float) Math.sin(k * Math.PI); }
        // the rungs' face is a hand's breadth in front of the body (Ladders.cling)
        float face = -(a.radius * 0.95f) / Body.PX;
        if (hand) return new float[]{side * 3.1f, 26.6f + rel * rung + out * 1.2f, face + 0.9f + out * 2.2f};
        return new float[]{side * hipX * 0.9f, 3.0f + rel * rung + out * 1.6f, face + 1.6f + out * 2.4f};
    }
}
