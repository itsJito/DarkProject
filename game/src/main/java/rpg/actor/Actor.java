package rpg.actor;

import java.util.HashSet;
import java.util.Set;
import rpg.item.Equipment;
import rpg.item.ItemDef;
import rpg.item.Inventory;
import rpg.item.ItemStack;
import rpg.skill.Skill;
import rpg.skill.Skills;

/**
 * Anyone who can act and be hurt: the player and every NPC share this record (tiered parity - NPCs have fixed profiles on the
 * same skill table, carry real inventories and equipment, and fight with the same combat rules). The
 * engine owns the body (a mover); this is the rules' side of it.
 */
public class Actor {
    public final long id;
    public astratto.ai.AgentDomain domain = astratto.ai.AgentDomain.HUMAN;
    public String name;
    public final Skills skills = new Skills();
    public final Inventory inv;
    public final Equipment eq = new Equipment();
    public Appearance look = new Appearance();
    /** The engine mover this actor walks (0 when it has none - a dummy). */
    public long body;
    public float x, y, z, yaw, pitch, vx, vz;
    /** (0.4.6) A ragdolled body's last centre (to tell it held still) and how long it has hung caught off the ground (Reactions). */
    public float ragLastX, ragLastY, ragLastZ, ragCaught;
    /** (0.4.6) Feet the drawn figure has set down, the last time one was (System.nanoTime), and how many have been heard. */
    public int footPlants, footPlantsHeard;
    public long footPlantSeen;
    /** Whether the drawn figure set a foot down lately (its footfalls are its own then, not the clock's): how many new. */
    public int newFootPlants() {
        if (System.nanoTime() - footPlantSeen > 600_000_000L) { footPlantsHeard = footPlants; return -1; }
        int n = footPlants - footPlantsHeard; footPlantsHeard = footPlants; return Math.min(2, Math.max(0, n));
    }
    /** (0.2.9) metres shimmied along edges toward the next Agility award, when one last leapt off a wall, and barged someone. */
    public float shimmied;
    public double leapAt = -99, chargeAt = -99;
    /** Sprinting with the shoulder down (Agility 10): people in the way are barged aside. */
    public boolean charging;
    /** (0.3.1) Contextual carriage, eased 0..1 by the game: cowering from a blow close by; a hand over the brow in rain. */
    public float cower, rainCover;
    /** Stabbed in the body: how far the hand has got to it (0..1), which hand (0 right, 1 left, -1 neither), and where, in torso pixels from the middle at shoulder height. */
    public float clutch, clutchX, clutchY, clutchZ; public int clutchHand = -1, clutchRed;
    public double stabbedAt = -99;
    /** Adam: when he folded over the blade, how deep it went (0..1), how long he's on his knees with it, and whether both hands are free to go there. */
    public double foldAt = -99, kneesUntil = -99, kneltAt = -99; public float foldDeep, foldFor; public long kneltFor; public boolean clutchBoth;
    /** Stabbed in the arm: which one (1 right, 2 left), when, and how long he nurses it. */
    public double armHitAt = -99; public int armHit; public float armFor;
    /** Hands raised open beside the head (a gun on them), and both hands over the face (crying): eased 0..1 toward
     *  whatever the game last asked for, until the given time. */
    public float handsUp, sob;
    /** Adam: which arm is gone: 1 right, 2 left, 3 both. Only for drawing, Gfx reads it off the wounds every frame. */
    public int armOff;
    /** On a call: the phone held to the ear rather than up in front of the face to be looked at. */
    public boolean phoneEar;
    /** Hoodie: flowers round the neck. Comes off with the scene. */
    public transient boolean lei;
    public double handsUpUntil = -99, sobUntil = -99, duckUntil = -99;
    /** Folded up on the floor with their hands over their head, eased 0..1. */
    public float ducked;
    /** (0.5.1) Bowed by a loss (rpg.ai.Grief), eased 0..1: the head down, the shoulders forward, the step slower. */
    public float grief;
    /** (DarkProject) How this person carries themselves on foot (set by the game for their kind of work). */
    public Gait.Style gaitStyle = Gait.Style.CIVILIAN;
    /** (DarkProject) Tiredness 0..1 as the body shows it: a slower, heavier carriage (eased by the game). */
    public float weary;
    /** (0.5.1, Soak) How soaked the clothes are, 0 (dry) .. 1 (wet through). */
    public float wet;
    /** (0.5.1, Soak) Mud splashed up the legs from wet ground, 0 (clean) .. 1 (caked). */
    public float mud;
    /** (0.5.2) Rock dust on the clothes from mining (0..1): washed off by rain or water, shaken off in time. */
    public float dust;
    /** (0.5.1, Soak) Snow settled on the head and shoulders, 0 .. 1 (a white cap and mantle). */
    public float snowy;
    /** (0.5.1) A lightning strike close by: when it struck, how hard it startled (0..1), and where. */
    public double startleAt = -99;
    public float startleK, startleX, startleZ;
    /**
     * (0.3.4) In water (Swimming): the mode the rig draws (wading, treading water, swimming, hauling out), the stroke's
     * phase, the body's tilt toward the horizontal and the eased swim pose; the breath left (seconds, -1: full) and when
     * the water next takes a point of health from a body out of breath. Animation only reads these.
     */
    public int swimMode;
    public transient float sharkHold;
    public float swimStroke, swimTilt, swimPose, oxygen = -1;
    public double drownAt;
    /** (0.3.3) Hands held out to a fire's warmth (eased 0..1); the arms hugged round against the night's cold (0..1). */
    public float warmHands, chill;
    /** Where the eyes look (the head turns toward it within its reach; the body follows at its own pace). */
    public float aimYaw;
    public boolean grounded = true;
    public boolean onLadder; public float climbVelocity;
    /** (0.3.0) On a ladder (Ladders): the climb, how many rungs have been climbed (the figure's hands and feet follow it),
     *  the ladder's front (away from its wall), and when one may next take hold of one. */
    public Ladders.Climb climb;
    public float climbPhase, ladderNX, ladderNZ = 1;
    public double ladderAgain = -99;
    /** (0.3.3) Just stepped off a ladder's foot with the key still held: not taken again until it is let go. */
    public boolean ladderLatch;
    /** (0.3.0) A wielded torch: whether it burns, and when it was last being lit (the lighting takes TORCH_LIGHTING seconds). */
    public boolean torchLit;
    /** A gun with a weapon light carried out and switched on: the night watch's light now, not a fucking torch. */
    public boolean beamOut;
    /** (0.3.0) The mount this body rides (its id; 0 when on foot). */
    public long riding;
    /** (0.3.0) A reaction on the face (Faces.Mood ordinal, -1 none) until when, since when, and what it turns into after. */
    public int emote = -1, emoteNext = -1;
    public double emoteUntil, emoteSince, emoteNextFor;
    /** What the face is doing right now, on its way to what it feels (Faces), and when it was last looked at. */
    public transient float[] face; public transient double faceAt = -99;
    /** In the saddle: the mount's speed (m/s) and its stride's phase, for the rider's lean and rise with the gait. */
    public float rideSpeed, rideGait;
    /** (0.3.6) In the saddle: where the stirrups hang, in the figure's own pixels (x out to each side, y up, z forward negative). */
    public float stirrupX, stirrupY, stirrupZ;
    /**
     * (0.3.9, gamefixes: mounting snapped the rider into the saddle) climbing up: how far along (0..1; 1 when not
     * mounting), which foot goes in the near stirrup (0 the right, 1 the left), and where the feet (right xyz, left xyz)
     * and the hands are to be this frame - world points, set by Riding, followed by the figure.
     */
    public float mountPhase = 1;
    public int mountNear = 1;
    public final float[] mountFeet = new float[6], mountHands = new float[3];
    /** (0.3.9) Where a person in the saddle is riding to (NaN: nowhere - the mount stands). */
    public float rideToX = Float.NaN, rideToZ = Float.NaN;
    public double torchLightingAt = -99;
    /** (0.4.8) When a burning torch next touches the growth it is carried through. */
    public double torchBrushAt;
    /** (0.5.1) Seconds a lit torch has been out in a downpour (it gutters out). */
    public float torchDrench;
    public static final float TORCH_LIGHTING = 1.2f;
    /** Whether this body holds a torch in hand now (drawn), and whether it is being lit this moment. */
    /** Jim: off a shelf and not paid for yet, so it's in their hand where everybody can see it. */
    public ItemDef shopping;
    public boolean torchInHand() { ItemDef m = main(); return m != null && m.family == ItemDef.Family.TORCH && !sheathed; }
    public float torchLighting(double now) { double t = (now - torchLightingAt) / TORCH_LIGHTING; return t >= 0 && t < 1 ? (float) t : -1; }
    public float hp, stamina;
    /** Blood on hands, clothes and blade (0 clean .. 1 soaked): from blows struck close; washed off in water (Gore). */
    public float bloodied;
    public rpg.world.FireSafety.Hazard observedFire;
    public double fireObservedAt=-99;
    public float fireEscapeX,fireEscapeZ;
    public float eatenMinutes;
    public float charred;
    /** When the fire on this body next chars a patch of it (Chemistry). */
    public double scorchAt;
    public double burnSince=-1, lastRoll=-99, rollContact, shockUntil=-99, lastSpasm=-99;
    /** Blood on the body itself, splash by splash where it landed (painted onto the figure). */
    public final Blood blood = new Blood();
    public final Injuries injuries = new Injuries();
    /** When this body last cried out (hurt cries are not repeated faster than a breath). */
    public double lastCry = -99;
    public boolean alive = true;
    /** The body's fifteen joint points (Sydney's, world) as last drawn, and when: what a physical reaction starts from. */
    public float[] posePts;
    public double poseAt = -1;
    public float poseX=Float.NaN, poseY, poseZ, poseYaw;
    /** The figure's animation memory is to be started afresh (the body was handed back from Sydney somewhere else). */
    public boolean poseReset;
    /** Human physical reaction body; animal articulation has its own typed body record. */
    public long ragdoll;
    public boolean reacting, wentDown;
    /** When Sydney last handed this body back part-way up from the ground (it stands the rest of the way animated). */
    public double riseAt = -9;
    /** Chris: how far down he still was when SYDNEY let go (px), and which rise that was for. */
    public transient float riseDip; public transient double riseDipFor = -99;
    /** (dark.life.Consciousness) Knocked out until this time: the body lies limp and is not got up before it. */
    public double unconsciousUntil = -1;
    /** (dark.law.K9) Pinned (a dog's bite holding them) until this time: they can barely move. */
    public double pinnedUntil = -1;
    public double reactSince;
    /** How long a body that went down has stood steadily upright again in Sydney's hands (seconds). */
    public float uprightFor;
    public rpg.objects.GroundItem dropped;
    /** Creeping: low and slow, harder to see and to hear (stealth). */
    public boolean sneaking;
    /** Actual native stance, including being unable to stand beneath a low ceiling. */
    public boolean crouched;
    public long carryBody, carriedBy;
    public double carrySince = -99, carryLowerAt = -99, throwAt = -99;
    /**
     * (0.2.2, gamefixes: the sheathe system) Weapons and shield put away on the body - still equipped, drawn from their
     * places (a blade at the hip, a bow, a staff, a great weapon or a shield on the back) - and when the last draw or
     * sheathe began. Whatever is equipped while sheathed goes on the body too, until it is drawn.
     */
    public boolean sheathed;
    public double sheatheAt = -99;
    public static final float SHEATHE_TIME = 0.6f;
    /** (0.2.2) How hurt each part is (Gore.Part order: head, torso, right arm, left arm, right leg, left leg), for the
     *  figure's injured gaits; null when unhurt. */
    public float[] injury;
    /** When a weapon was last drawn or used (an NPC keeps it out a while after). */
    public double armsUsedAt = -99;
    /**
     * (0.2.9, gamefixes: the sheathe and draw of a shield and weapon wanted polish) how long a draw or a sheathe takes:
     * a weapon and a shield (or two weapons) are taken one hand after the other - drawing, the off hand's first and the
     * weapon as it comes round; putting away, the weapon first - so a pair takes half as long again as one thing.
     */
    public float sheatheTime() { return SHEATHE_TIME * (swapping() ? 1.7f : paired() ? 1.5f : 1f); }
    /** One thing going away and another coming out in the same movement: the old one for the first half, the new one after. */
    public transient ItemStack swapGun;
    public transient double swapAt = -999;
    public boolean swapping() { return swapGun != null && swapAt == sheatheAt && !sheathed; }
    /** A thing in each hand to take out or put away, one after the other (a bow's two hands work it as one). */
    public boolean paired() {
        ItemDef m = main(), o = off();
        return m != null && o != null && !m.natural && !o.natural && m.family != ItemDef.Family.BOW;
    }
    /**
     * How far one hand is through its part of a draw or a sheathe, 0..1, or -1 when it has none going on: hand 0 is the
     * main hand. Paired, each hand has its own stretch of the whole - drawing, the off hand over the first six tenths
     * and the main over the last; sheathing, the other way about.
     */
    public float handPhase(double time, int hand) {
        float s = (float) ((time - sheatheAt) / sheatheTime());
        if (s < 0 || s >= 1) return -1;
        if (!paired()) return s;
        boolean first = sheathed ? hand == 0 : hand == 1;
        float w0 = first ? 0 : 0.4f, w1 = first ? 0.6f : 1f;
        return s < w0 || s >= w1 ? -1 : (s - w0) / (w1 - w0);
    }
    /** Whether a hand holds its thing now: drawn, or still on its way to or from its place on the body. */
    public boolean inHand(double time, int hand) {
        // still on its way up off the floor
        if (hand == 0 && lifting(time) && eq.get(ItemDef.Slot.MAIN) == lifting.stack) return false;
        float s = (float) ((time - sheatheAt) / sheatheTime());
        if (s >= 1) return !sheathed;
        if (s < 0) return sheathed;
        float h = handPhase(time, hand);
        if (h < 0) {
            // not yet begun this hand's part (still as it was), or finished it (as it is to be)
            boolean first = sheathed ? hand == 0 : hand == 1;
            boolean done = paired() && (first ? s >= 0.6f : s >= 1);
            return done ? !sheathed : sheathed;
        }
        return sheathed ? h < 0.5f : h >= 0.5f;
    }
    /** Whether the hands hold what is equipped now (the main hand's, which a fight is read from). */
    public boolean inHand(double time) { return inHand(time, 0); }
    /** Whether anything equipped in the hands could be put away. */
    public boolean sheathable() { return main() != null && !main().natural || off() != null && !off().natural; }
    /** The throwing hand in the world, as last posed (and when); the throw being aimed; the root held still after a release. */
    public final float[] hand = new float[3];
    /**
     * The last thing taken up from the world (gamefixes: every person reaches for what they pick up): when, and where it
     * was. The figure's free hand reaches there and comes back while the rest of the body carries on.
     */
    public enum Reach {
        PET(.24f,.63f,.85f), SCOLD(.16f,.42f,.62f),
        PICKUP(0.22f, 0.32f, 0.60f), HANDLE(0.12f, 0.32f, 0.54f),
        DRAWER_PULL(0.16f, 0.34f, 0.57f), DRAWER_PUSH(0.14f, 0.30f, 0.50f),
        CASH(0.13f, 0.21f, 0.46f), GIVE(.5f, .9f, 1.3f), KEYPAD(0.18f, 0.43f, 0.62f), SWITCH(0.19f, 0.28f, 0.49f);
        public final float contact, release, end;
        Reach(float contact, float release, float end) {
            this.contact = contact;
            this.release = release;
            this.end = end;
        }
    }
    /** Hands busy with something that stays put: how far the body goes in to it. */
    public enum Use {
        DOORS(.06f), SINGLE(.08f), SHELF(.16f), RUMMAGE(.24f), LEAN(.2f), TYPE(.1f), WASH(.26f), CURL(0), PRESS(.06f), DIAL(.12f), CARD(.06f), COUNT(0);
        public final float lean;
        Use(float lean) { this.lean = lean; }
        public boolean bothHands() { return this == DOORS || this == RUMMAGE || this == LEAN || this == TYPE || this == WASH || this == COUNT; }
    }
    public transient Use use;
    /** On a chair, for them that haven't got a routine to say so (the player). */
    public transient boolean sat;
    /** The bed he's in, or on his way in or out of: how far (0 on his feet, 1 flat out), which side, where he gets in, how far over he's shoved for somebody else. */
    public transient rpg.objects.Furniture abed;
    public transient float bedK, bedOut, bedX, bedZ, bedSide;
    public transient double bedAt = -99, bedSeen = -99;
    /** Dancing till then. */
    public transient double danceUntil = -1;
    public transient double useAt = -99, useTill = -99;
    public transient float useX, useY, useZ;
    public void use(double now, Use how, float seconds, float x, float y, float z) { use = how; useAt = now; useTill = now + seconds; useX = x; useY = y; useZ = z; useIn = .22f; }
    /** Chris: when the hand's ON it (s from the start). It used to be there in .22 whatever you were doing and then hang about, like me at a party. */
    public transient float useIn = .22f;
    /** Hands off: they come back over the next moment rather than vanish. */
    public transient double letGoAt = -99;
    public void letGo(double now) { letGoAt = now; if (use != null && useTill > now + .3) useTill = now + .3; }
    /** How much of the pose is on, 0..1. */
    public float using(double now) {
        if (use == null || now < useAt || now >= useTill) return 0;
        float in = (float) Math.min(1, (now - useAt) / useIn), out = (float) Math.min(1, (useTill - now) / .3), k = Math.min(in, out);
        return k * k * (3 - 2 * k);
    }
    /** Getting through a door that isn't yours: how long the whole thing takes, and when it lands (s). */
    public enum Entry {
        KNOCK(3.8f, 1.3f), RAM(2.2f, 1.16f), SHOT(1.7f, .95f), CHARGE(2.3f, 1.75f);
        public final float end, contact;
        Entry(float end, float contact) { this.end = end; this.contact = contact; }
    }
    public transient Entry entry;
    public transient double entryAt = -99;
    /** Hoodie: a scene's got him. He goes where the script says and nobody thinks for him till it's over. */
    public transient boolean staged;
    /** David: moved up here off Npc, 'cause Hoodie got the player talkin' in scenes now. What's bein' said, since when, till when, and how. */
    public transient String speech; public transient rpg.audio.SpeechTrack speechTrack; public transient double speechAt = -99, speechUntil;
    public transient rpg.ai.Npc.Voice voice = rpg.ai.Npc.Voice.SAY; public transient rpg.ai.Npc.Reply reply; public transient double replyAt = -10;
    /** A script's got his mouth till then. Nothin' off the street goes over it. */
    public transient double scripted = -1;
    public transient Act act, actWas; public transient double actAt = -99, actTill = -99;
    /** How far into it he is, 0 to 1. */
    public float actNow(double time) { return act == null ? 0 : (float) Math.clamp(Math.min((time - actAt) / .28, (actTill - time) / .3), 0, 1); }
    /** Small stuff on a wall, no talking: a look at something, a squeeze of the shoulder in front, a fist held up, a nod. */
    public transient double glanceAt = -99, squeezeAt = -99, fistAt = -99, nodAt = -99, palmAt = -99;
    public transient float glanceX, glanceZ, glanceFor;
    public void glance(double now, float x, float z, float seconds) { glanceAt = now; glanceX = x; glanceZ = z; glanceFor = seconds; }
    /** Where on the door, and where the ram's nose was last drawn. */
    public transient float entryX, entryY, entryZ;
    public final transient float[] ramNose = new float[3];
    /** The one with the ram on his back, till when. */
    public transient double ramUntil = -99;
    public void enter(double now, Entry how, float x, float y, float z) { entry = how; entryAt = now; entryX = x; entryY = y; entryZ = z; }
    /** Seconds into it, or -1. */
    public float entryT(double now) { float t = (float) (now - entryAt); return entry == null || t < 0 || t >= entry.end ? -1 : t; }
    public boolean entering(double now) { return entryT(now) >= 0; }
    /** A hand on the shoulder of whoever's in front in the stack: how far there, and where. */
    public transient float brace, braceX, braceY, braceZ;
    /** Temporary presentation of the lot received during a cash handover. */
    public transient rpg.item.ItemStack receivedLot;
    /** It's a whole wallet's worth in that hand, not a fiver. */
    public transient boolean wad;
    /** Simon: whatever they're holding that isn't a weapon and isn't in a pocket: a drink, a shaker, a cloth. */
    public transient rpg.item.ItemDef inHand;
    /** Simon: somewhere to put an elbow, and when he last wanted to. The rest of him carries on over the top of it. */
    /** How much his hands and head are up to on their own, metres a second. The film wants to know if anybody's doing anything. */
    public transient float acting; public transient double actingAt = -99;
    public transient float[] elbow; public transient double elbowAt = -99;
    public double grabAt = -99;
    public float grabX, grabY, grabZ;
    /** What the hand is picking up right now: lying where it was till the fingers close on it, then in the hand. Visual only. */
    public transient rpg.objects.GroundItem lifting;
    /** Reaches for a thing on the ground and takes it. Whoever calls this has already decided where it ends up. */
    public void lift(double now, rpg.objects.GroundItem item) {
        if (lifting == item && lifting(now)) return;   // already bent over it
        grab(now, item.x, item.y, item.z);
        lifting = item;
        item.liftedUntil = now + Reach.PICKUP.contact;
    }
    /** Puts what was in the hand away: it's seen going, instead of blinking out. */
    public void stow(double now, ItemStack was) {
        stowingGun = was; sheathed = true; sheatheAt = now; cs.aim = 0; cs.draw = 0;
    }
    /** What's equipped now comes out as the old one goes away. */
    public void swapTo(double now, ItemStack was) {
        swapGun = was; swapAt = sheatheAt = now; sheathed = false; stowingGun = null; cs.aim = 0; cs.draw = 0;
    }
    /** Still bent over it: the hand hasn't come back up yet. */
    public boolean lifting(double now) { return lifting != null && reachKind == Reach.PICKUP && now - grabAt < Reach.PICKUP.end; }
    /** Live leaf transform for a moving door handle. Visual only. */
    public float[] handlePose;
    public float handleOffset;
    public Reach reachKind = Reach.PICKUP;
    public void grab(double now, float x, float y, float z) { reach(now, Reach.PICKUP, x, y, z); }
    /**
     * (dark.law.Arrests) Restraint, as the body shows it: HOLDING (an officer's hands on someone), HELD (being held, hands
     * pulled behind), CUFFED (hands cuffed behind the back). The blend eases it in and out; struggle (0..1) is how hard
     * the held one is fighting it; restrain* is the point the holding hands go to (the held one's shoulders).
     */
    public transient int restraint;
    /**
     * (dark.life.Ems) Treating someone on the ground: who (0: nobody), where the hands go (the patient's chest) and the
     * side of the patient the knee goes down on. The body kneels on one knee over them and the hands press.
     */
    public transient long tending;
    public transient float tendX, tendY, tendZ;
    /** How the hands work at the point: TEND_PRESS (pressing down, a patient) or TEND_FINE (picking a lock, working wiring). */
    public transient int tendStyle;
    public static final int TEND_PRESS = 0, TEND_FINE = 1, TEND_DRAG = 2, TEND_SIT = 3;
    /**
     * (dark.melee) The fighting pose the melee controller sets each tick, blended in by the rig at mW: the hands {out, up,
     * back} from their own shoulder and the feet {out, up, back} from the hip line (figure px; right then left), how much
     * the pose owns each hand and foot, and the body's twist (the left shoulder forward), lean, crouch and roll.
     */
    public transient final float[] mHand = new float[6], mFoot = new float[6], mHandW = new float[2], mFootW = new float[2];
    public transient float mW, mElbow, mTwist, mLean, mCrouch, mRoll;
    /** Chris: where the fist is actually going (world), how much each hand means it, hips, weight forward, and the head on its own. */
    public transient final float[] mAim = new float[6], mAimW = new float[2];
    /** Which way he's watching (world yaw) and how hard he's staring. */
    public transient float mLook, mLookW;
    /** The fight's already showing this hit. Two reactions fighting over one body is what made the hands jump. */
    public transient boolean mTook;
    public transient float mFlare, mHip, mShift, mNod, mTurn, mTilt;
    public static final int HOLDING = 1, HELD = 2, CUFFED = 3;
    public transient float restraintBlend, struggle, restrainX, restrainY, restrainZ;
    public transient float wallBraceDepth;
    /**
     * (dark.law.Arrests) The shape of the hold, chosen from the space around it: turned and held standing, pinned face to a
     * wall, taken down prone, bent over a waist-high surface, on the knees, or held by two officers an arm apiece. The
     * held one and their officers carry the same style. proneTilt lays the body forward to the ground (0 upright, 1 flat).
     */
    public static final int R_TURN = 0, R_WALL = 1, R_PRONE = 2, R_BENT = 3, R_KNEEL = 4, R_TEAM = 5, R_ARMLOCK = 6;
    public transient int restraintStyle;
    /**
     * Lying: proneTilt lays the figure down about its hips toward proneYaw (the way it fell), and proneTwist turns it about
     * its own length (0 face down, pi face up, +-pi/2 on a side) - a fall from the front lands on the back and is rolled
     * over. restrainSide: the side the officer came at from (+1 right, -1 left), which shoulder is taken and where the
     * cheek turns.
     */
    public transient float proneTilt, proneYaw, proneTwist, restrainSide;
    /** What's in the hand he's holding out, or cash. Exchange swaps them when the hands meet. */
    public transient rpg.item.ItemStack passing; public transient boolean passingCash;
    /** (checks) How far the reaching hand fell short of the contact point at its closest, in figure pixels (0: it got there). */
    public transient float grabMissPx;
    public void reach(double now, Reach kind, float x, float y, float z) {
        grabMissPx = 0;
        handlePose = null;
        receivedLot=null; wad=false; passing = null; passingCash = false;
        reachKind = kind;
        grabAt = now;
        grabX = x;
        grabY = y;
        grabZ = z;
    }
    /** Arrows, bolts and thrown blades lodged in the body (gamefixes: each one a real item, where it struck). */
    public final java.util.List<rpg.combat.CombatSystem.Stuck> stuck = new java.util.ArrayList<>();
    /** The other hand, for whoever wants to know if it touched anything. */
    public final float[] offHand = new float[3];
    public double handAt = -99, throwFreezeUntil = -99;
    public final rpg.combat.ThrowSolver throwPlan = new rpg.combat.ThrowSolver();
    /** The timed work under way (fishing, chopping...), for the body to show it; null when idle. */
    public rpg.interact.Work working;
    public Traversal.Motion traversal;
    public double traverseAgain = -99;
    public float reachX, reachY, reachZ;
    /** A phone held up in the right hand (0 down, 1 up) and its body colour: the device in use, seen in the world. */
    public transient dark.life.DrugAction drugAction;
    public transient dark.life.Intoxication intoxication;
    /** What whatever they've taken does to them right now (Habits works it out). Null: nothing. */
    public transient float[] drugs;
    public float drug(dark.life.Habits.Stat s) { return drugs == null ? 1 : drugs[s.ordinal()]; }
    public transient dark.life.Smoking smoking;
    public transient float phoneUp; public transient int phoneShell = 0x202020; public transient boolean phoneFlip;
    /** Holding the phone up at something worth filming (the onlookers): the scenarios leave the arm be. */
    public transient boolean filming;
    /** A firearm reload under way for the rig: when it began, how long it runs (0: none) and a shell's beat for shell-by-shell loading. */
    public transient double gunReloadStart; public transient float gunReloadTime, gunReloadBeat;
    /** When this actor last fired a gun: the rig kicks the muzzle off it and works the pump, bolt or lever after. */
    public transient double gunShotAt = -99;
    /** Where the end of the barrel was when they were last drawn, and which way it pointed. Only good for a frame or two. */
    public transient final float[] muzzle = new float[6];
    public transient double muzzleAt = -99;
    /** A hand signal: which, and when it went up. The free hand does it, so nobody shoots till it's back on the gun. */
    public static final int SIGN_HALT = 0, SIGN_GO = 1, SIGN_POINT = 2;
    public static final float SIGN_TIME = 1.15f;
    public transient int signKind; public transient double signAt = -99;
    public void sign(int kind, double now) { if (now - signAt > SIGN_TIME + .4) { signKind = kind; signAt = now; } }
    public boolean signing(double now) { return now >= signAt && now - signAt < SIGN_TIME; }
    /** A gun being let go (0..1, the selector's drop). */
    public transient float gunDrop;
    // Presentation only. The inventory move and threat state change immediately.
    public transient ItemStack stowingGun;
    public ItemStack stowing(double now) {
        if (swapping()) return alive && now >= sheatheAt && now - sheatheAt < sheatheTime() * .5f ? swapGun : null;
        return alive && sheathed && main() == null && now >= sheatheAt && now - sheatheAt < SHEATHE_TIME * .55
                ? stowingGun : null;
    }
    /** How far through its reload (0..1) a firearm is at a time; -1 none. */
    public float gunReloadU(double time) { if (gunReloadTime <= 0) return -1; float u = (float) ((time - gunReloadStart) / gunReloadTime); return u < 0 || u > 1 ? -1 : u; }
    /** Dummies take hits and never die. */
    public boolean dummy;
    public int team;
    public final Combat cs = new Combat();
    /** The hitbox (a capsule): set from the body plan by {@link #fitBody}. */
    public float radius = Body.MALE.radius, height = Body.MALE.height;

    /** Pockets are 8 by 5 on everybody; a bag you wear is its own grid (see {@link #grids}). */
    public Actor(long id, String name, int invSize) { this.id = id; this.name = name; this.inv = new Inventory(8, 5); }

    /** Every grid this actor carries: the base grid, then each worn container's (the backpack's, the pouch's). */
    public java.util.List<Inventory> grids() {
        java.util.List<Inventory> l = new java.util.ArrayList<>();
        l.add(inv);
        for (ItemDef.Slot s : new ItemDef.Slot[]{ItemDef.Slot.BACK, ItemDef.Slot.DUFFEL, ItemDef.Slot.BELT}) { var st = eq.get(s); if (st != null && st.inner != null) l.add(st.inner); }
        return l;
    }

    // ---- what is carried, across every grid (the base grid first, then the worn bags)
    /** Puts a stack into the first grid it fits (a stack of its kind anywhere first); all or nothing. */
    /** Where a gun goes instead of the pack. test: would it take it. */
    public interface Rack { boolean take(ItemStack s, boolean test); }
    public Rack rack;
    public boolean store(ItemStack s) {
        if (s == null) return false;
        if (rack != null && rack.take(s, false)) return true;
        // a stackable joins a stack of its kind where one has room; otherwise it goes wherever there is space
        if (s.def.stackable) for (Inventory g : grids()) for (ItemStack t : g.stacks()) if (t.sameKind(s) && g.canAdd(s)) return g.add(s);
        for (Inventory g : grids()) if (g.add(s)) return true;
        return false;
    }
    public boolean canStore(ItemStack s) {
        if (s == null) return false;
        if (rack != null && rack.take(s, true)) return true;
        for (Inventory g : grids()) if (g.canAdd(s)) return true;
        return false;
    }
    /** Whether several stacks fit together in what is carried. */
    public boolean canStoreAll(java.util.List<ItemStack> list) {
        java.util.List<Inventory> probes = new java.util.ArrayList<>();
        for (Inventory g : grids()) probes.add(g.copy());
        outer:
        for (ItemStack s : list) { if (rack != null && rack.take(s, true)) continue; for (Inventory p : probes) if (p.add(s)) continue outer; return false; }
        return true;
    }
    public int count(ItemDef d) { int n = 0; for (Inventory g : grids()) n += g.count(d); return n; }
    public boolean has(ItemDef d, int n) { return count(d) >= n; }
    /**
     * Takes n of a definition from what is carried (the bags last), or nothing at all when there are fewer: then the list
     * is empty (0.3.9: it was null, and a fireplace stoked without logs crashed the game on it).
     */
    public java.util.List<ItemStack> takeItems(ItemDef d, int n) {
        if (count(d) < n || n <= 0) return java.util.List.of();
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        int left = n;
        for (Inventory g : grids()) {
            int here = Math.min(left, g.count(d));
            if (here <= 0) continue;
            java.util.List<ItemStack> got = g.remove(d, here);
            if (got != null) out.addAll(got);
            left -= here;
            if (left == 0) break;
        }
        return out;
    }

    /** What the actor carries and wears, in kg: bulk and weight both matter. */
    public float carried() { float kg = 0; for (Inventory g : grids()) kg += g.weight(); for (var st : eq.stacks()) kg += st.inner == null ? st.weight() : st.def.weight; return kg; }

    /** How much the load slows and tires the body (1 = not at all): free to 30 kg, then down to 0.55 at 60 kg and beyond. */
    public float burden() { float kg = carried(); return kg <= 30 ? 1f : Math.max(0.55f, 1f - (kg - 30) / 30f * 0.45f); }

    /** The body plan this actor's look gives it (part sizes, joints, hitbox). */
    public Body plan() { return Body.of(look); }
    /** How big this figure is against a person's (1 for people; a mugger is smaller, a brute far bigger): its swings scale with it. */
    public float figureScale() { return 1; }
    /** The scale of this body's Sydney skeleton (a person's is 1; a mugger's is smaller, a brute's far bigger), and its profile. */
    public float ragdollScale() { return 1; }
    public int sydneyProfile() { return astratto.bridge.AstrattoNative.SYDNEY_HUMAN; }
    /** Sizes the hitbox to the body plan; call after the look is set and before the engine body is made. */
    /**
     * (0.4.7, gamefixes: NPCs wearing gear must have the stats to wear and use it) raises each skill to what every piece
     * worn or held asks of its wearer - never lowers one. People are made able for their kit; they do not train into it
     * (only the player gains levels).
     */
    public void meetGear() {
        for (rpg.item.ItemDef.Slot s : rpg.item.ItemDef.Slot.values()) {
            rpg.item.ItemDef d = eq.def(s);
            if (d == null) continue;
            for (var r : d.requirements().entrySet()) if (skills.level(r.getKey()) < r.getValue()) skills.setLevel(r.getKey(), r.getValue());
        }
    }
    public void fitBody() { Body b = plan(); radius = b.radius; height = b.height; }

    /** HP is the Health level itself (gamefixes): 10 HP at Health 10, 100 at 100. */
    public float maxHp() { return dummy ? 1e9f : Math.max(1, skills.level(Skill.HEALTH)); }
    /**
     * Fitness for movement and parkour (vaulting, climbing, hanging, the shoulder charge, hauling out of water): a fixed
     * profile, never earned. Residents keep their role's value (officers differ in fitness); the player's is
     * {@link Player#FITNESS}, enough for every move.
     */
    public int agility() { return skills.level(Skill.AGILITY); }
    public float maxStamina() { return (100 + 0.5f * agility()) * drug(dark.life.Habits.Stat.STAMINA); }
    /** How fast this body acts against the clock (1: its own pace). A hook kept for drugs, drink and exhaustion. */
    public float actionRate() { return 1; }
    /**
     * How badly a region is hurt, 0 to 1, from the localized wounds (Gore.Part order: head, torso, right arm,
     * left arm, right leg, left leg). The worse limb of a pair counts.
     */
    public float hurtHead() { return injury == null ? 0 : Math.min(1, injury[0]) * drug(dark.life.Habits.Stat.STAGGER); }
    public float hurtTorso() { return injury == null ? 0 : Math.min(1, injury[1]) * drug(dark.life.Habits.Stat.STAGGER); }
    public float hurtArms() { return injury == null ? 0 : Math.min(1, Math.max(injury[2], injury[3])) * drug(dark.life.Habits.Stat.STAGGER); }
    public float hurtLegs() { return injury == null ? 0 : Math.min(1, Math.max(injury[4], injury[5])) * drug(dark.life.Habits.Stat.STAGGER); }
    public void restore() { injuries.clear(); if (injury != null) java.util.Arrays.fill(injury, 0); hp = maxHp(); stamina = maxStamina(); }

    /** How far a planted foot got dragged off its mark this frame (m). */
    public transient float footSlip;
    public ItemDef main() { return eq.def(ItemDef.Slot.MAIN); }
    public ItemDef off() { return eq.def(ItemDef.Slot.OFF); }
    public float eyeY() { if (swimMode == Swimming.SWIM) return y + 0.44f; return y + plan().eyeY() * Body.PX * (sneaking || crouched ? Body.CROUCH_HEIGHT : 1); }
    public float chestY() { return y + (Body.LEGS + Body.TORSO * 0.6f) * Body.PX * (sneaking || crouched ? Body.CROUCH_HEIGHT : 1); }

    public float distTo(float px, float pz) { return (float) Math.hypot(px - x, pz - z); }

    /** Turns the body toward a heading at no more than a rate (rad/s): a body has weight, it does not snap round. */
    public void turnToward(float target, float rate, float dt) {
        float d = wrap(target - yaw), step = rate * dt;
        yaw = wrap(yaw + (Math.abs(d) <= step ? d : Math.signum(d) * step));
    }

    public static float wrap(float a) { while (a > Math.PI) a -= (float) (2 * Math.PI); while (a < -Math.PI) a += (float) (2 * Math.PI); return a; }
    public float distTo(Actor o) { return (float) Math.hypot(o.x - x, o.z - z); }

    /** Combat state: the move in progress, guard, stagger, dodge, blessings. */
    public static final class Combat {
        public enum Phase { IDLE, WINDUP, ACTIVE, RECOVER }
        public enum Move { LIGHT_R, LIGHT_L, HEAVY, THRUST, PUNCH, BASH, BITE }

        public Phase phase = Phase.IDLE;
        public Move move;
        public boolean offHand;
        /** Time in the current phase, and each phase's length. */
        public float t, windup, active, recover;
        /** The sweep's last sampled position (0..1 through the active phase). */
        public float sweep;
        public final Set<Long> struck = new HashSet<>();
        public boolean blocking;
        /** This swing's tool has already bitten a tree or a rock (one strike a swing). */
        public boolean gathered;
        /** This swing has already scraped the ground (one scrape a swing; a low cut skims on rather than stopping). */
        public boolean grazed;
        public double blockStart = -9;
        public float staggered, stabilityBonus, iframes, dodgeT, dodgeX, dodgeZ, hitstop;
        public float charge, draw, aim, castCooldown, regenDelay, flash, slowT;
        /**
         * (0.4.0, gamefixes: dynamic and contextual reactions to being hit) the last blow that landed, for the body to
         * answer: the way it was driven (a unit vector, world x and z, from the striker through the one struck), how hard
         * (0..1: the damage against the body's health, and the weight behind it), where on the body (0 the legs, 1 the
         * body, 2 the head), and when.
         */
        public float hitDirX, hitDirZ, hitForce;
        public int hitPart = 1;
        public double hitAt = -99;
        /** Frozen in place (Fogish ice): seconds left in which the feet cannot move - the hands still can. */
        public float frozenT;
        /**
         * (0.4.8, gamefixes: scorpions' own attacks) held fast in something's grip (a scorpion's pincer): no step taken
         * until it lets go; poisoned (a sting): so much health lost a second while the venom lasts, and who gave it.
         */
        public float heldT, poisonT, poisonDps, poisonAcc;
        public long poisonBy;
        /** A crossbow being loaded again (seconds left). */
        public float reload;
        public int combo;
        public double lastHurt = -99, lastAttack = -99;
        public long lastAttacker;
        /** (0.5.0) The last one this one struck, and when: what a trained hunting animal is set on. */
        public long lastStruck;
        public double lastStruckAt = -99;
        /**
         * (0.4.0, gamefixes: struck from hiding by a shot, the victim still knew it was the player) whether the one
         * struck knows who struck them: a blow at arm's length is felt from its striker; an arrow, a bolt  from
         * out of sight comes from someone unknown, and is answered by a search toward where it came from, not a fight.
         */
        public boolean attackerKnown = true;
        /** (0.3.9) The kind of the last blow taken, and whether it came from afar (what a body tells an investigator). */
        public rpg.item.ItemDef.DamageType lastDamageType;
        public boolean lastRanged;

        public boolean busy() { return phase != Phase.IDLE || staggered > 0 || dodgeT > 0; }
        public void cancel() { phase = Phase.IDLE; move = null; t = 0; struck.clear(); charge = 0; draw = 0; aim = 0; gathered = false; grazed = false; }
        /** 0..1 through the whole move (for animation). */
        public float progress() {
            return switch (phase) {
                case IDLE -> 0;
                case WINDUP -> 0.35f * t / Math.max(1e-3f, windup);
                case ACTIVE -> 0.35f + 0.3f * t / Math.max(1e-3f, active);
                case RECOVER -> 0.65f + 0.35f * t / Math.max(1e-3f, recover);
            };
        }
    }
}
