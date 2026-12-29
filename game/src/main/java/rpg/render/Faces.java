package rpg.render;

import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Brain;
import rpg.ai.Npc;

/**
 * What everybody's face is doing, world and Chatbox alike. A face is a dozen or so numbers - where the brows sit and
 * tip, how far the lids are down, what the mouth's up to - so any face can slide into any other, at its own pace, with
 * talking laid over the top. Nobody's face changes like a slideshow any more.
 *
 * <ul>
 * <li><b>A baseline</b> read off what they're in the middle of.</li>
 * <li><b>Reactions</b> over it, held a moment and let go of.</li>
 * <li><b>Blinks</b> on each person's own rotten timing, quicker when they're scared.</li>
 * <li><b>Lips</b> that go with the words.</li>
 * </ul>
 */
public final class Faces {
    private Faces() {}

    // what a face is made of. L is x < 0, R is x > 0 on the head
    public static final int BROW_L = 0, BROW_R = 1, TIP_L = 2, TIP_R = 3, LID_L = 4, LID_R = 5, LOW_L = 6, LOW_R = 7, WIDE = 8, HALF = 9, OPEN = 10, CURVE_L = 11, CURVE_R = 12,
            SHIFT = 13, TEETH = 14, CHEEK = 15, BLUSH = 16, TEARS = 17, BAGS = 18, NOSE = 19, TONGUE = 20, PARTS = 21;

    /**
     * The face at rest, and twenty more. Each: how fast it comes on (a second's share), then
     * brows (left, right: up +), their tip (outer end up +: a scowl; down: pleading), upper lids down 0..1, lower lids up 0..1,
     * whites showing 0..1, the mouth's half width, how far open, corners up +, pulled to a side, teeth 0..1, smile creases,
     * blush, tears, bags under the eyes, wrinkled nose, tongue.
     */
    public enum Mood {
        NEUTRAL(7,     0, 0,            0, 0,           0, 0,        0, 0,       0,    .105f, 0,     0, 0,             0,      0,   0,   0,   0, 0,   0,   0),
        ANGRY(12,      -.018f, -.018f,  .3f, .3f,       .22f, .22f,  .15f, .15f, 0,    .095f, 0,     -.018f, -.018f,   0,      0,   0,   0,   0, 0,   .5f, 0),
        AFRAID(16,     .05f, .05f,      -.34f, -.34f,   0, 0,        0, 0,       .55f, .12f,  .022f, -.02f, -.02f,     0,      .5f, 0,   0,   0, 0,   0,   0),
        HURT(24,       -.02f, -.02f,    -.22f, .3f,     .8f, .62f,   .7f, .6f,   0,    .125f, .03f,  -.012f, .004f,    0,      1,   .5f, 0,   0, 0,   .7f, 0),
        WARM(6,        .012f, .012f,    -.06f, -.06f,   0, 0,        .25f, .25f, 0,    .105f, 0,     .024f, .024f,     0,      0,   .35f, 0,  0, 0,   0,   0),
        SUSPICIOUS(8,  -.02f, .045f,    .22f, -.05f,    .5f, .3f,    .45f, .3f,  0,    .075f, 0,     -.006f, -.006f,   .018f,  0,   0,   0,   0, 0,   0,   0),
        HAPPY(9,       .022f, .022f,    -.08f, -.08f,   0, 0,        .5f, .5f,   0,    .135f, .034f, .038f, .038f,     0,      1,   1,   0,   0, 0,   0,   0),
        SAD(4,         .02f, .02f,      -.4f, -.4f,     .32f, .32f,  0, 0,       0,    .085f, 0,     -.034f, -.034f,   0,      0,   0,   0,   0, .2f, 0,   0),
        SURPRISED(22,  .075f, .075f,    -.05f, -.05f,   0, 0,        0, 0,       .9f,  .064f, .1f, 0, 0,             0,      0,   0,   0,   0, 0,   0,   0),
        DISGUSTED(9,   -.022f, .012f,   .24f, .12f,     .4f, .15f,   .55f, .2f,  0,    .085f, .008f, -.022f, .03f,     .034f,  .6f, 0,   0,   0, 0,   1,   0),
        TIRED(3,       -.02f, -.02f,    -.16f, -.16f,   .62f, .62f,  0, 0,       0,    .07f,  .012f, -.014f, -.014f,   0,      0,   0,   0,   0, 1,   0,   0),
        THINKING(6,    .0f, .062f,      .1f, -.18f,     .12f, 0,     0, 0,       0,    .06f,  0,     .002f, .012f,     -.05f,  0,   0,   0,   0, 0,   0,   0),
        FURIOUS(18,    -.034f, -.034f,  .5f, .5f,       .1f, .1f,    .35f, .35f, .35f, .13f,  .09f,  -.03f, -.03f,     0,      1,   0,   .3f, 0, 0,   1,   0),
        TERRIFIED(24,  .078f, .078f,    -.46f, -.46f,   0, 0,        0, 0,       1,    .1f,   .14f, -.034f, -.034f,   0,      .3f, 0,   0,   0, .3f, 0,   .4f),
        LAUGHING(14,   .04f, .04f,      -.12f, -.12f,   .86f, .86f,  .7f, .7f,   0,    .14f,  .112f, .046f, .046f,     0,      .6f, 1,   .25f, 0, 0,  0,   1),
        CRYING(6,      .036f, .036f,    -.5f, -.5f,     .72f, .72f,  .5f, .5f,   0,    .11f,  .045f, -.044f, -.044f,   0,      .3f, 0,   .45f, 1, .3f, .3f, 0),
        SMUG(6,        -.006f, .055f,   .04f, -.12f,    .45f, .38f,  .3f, .3f,   0,    .09f,  0,     -.004f, .042f,    .026f,  0,   .3f, 0,   0, 0,   0,   0),
        EMBARRASSED(8, .04f, .04f,      -.28f, -.28f,   .4f, .4f,    .2f, .2f,   0,    .055f, 0,     .014f, -.014f,    .0f,    0,   0,   1,   0, 0,   0,   0),
        DETERMINED(8,  -.034f, -.034f,  .12f, .12f,     .3f, .3f,    .4f, .4f,   0,    .125f, 0,     0, 0,             0,      0,   0,   0,   0, 0,   0,   0),
        BORED(3,       .05f, .05f,      .02f, .02f,     .56f, .56f,  0, 0,       0,    .09f,  0,     -.03f, .004f,     .042f,  0,   0,   0,   0, 0,   0,   0),
        DAZED(5,       .06f, -.02f,     -.3f, -.1f,     .1f, .7f,    0, 0,       .3f,  .075f, .05f,  -.03f, .012f,     -.02f,  0,   0,   0,   0, .4f, 0,   .8f);

        public final float rate;
        private final float[] pose;
        Mood(float rate, float... pose) { this.rate = rate; this.pose = pose; }
        public float[] pose() { return pose.clone(); }
    }

    /** How different two faces look (0: the same bloody face). */
    public static float apart(Mood a, Mood b) {
        // each number against about as much of it as anyone would notice
        float[] seen = {.03f, .03f, .2f, .2f, .3f, .3f, .4f, .4f, .4f, .03f, .025f, .02f, .02f, .025f, .6f, .6f, .5f, .5f, .6f, .6f, .8f};
        float d = 0;
        for (int i = 0; i < PARTS; i++) { float e = (a.pose[i] - b.pose[i]) / seen[i]; d += e * e; }
        return (float) Math.sqrt(d);
    }

    /** The face this instant: slid on from where it was toward what they feel, with the mouth opened for what they're saying. */
    public static float[] now(Rpg g, Actor a, double clock, int speaking) {
        Mood want = mood(g, a);
        double dt = clock - a.faceAt;
        if (a.face == null || dt > .6 || dt < 0) a.face = want.pose();
        else if (dt > 0) {
            // quick to be startled, slow to cheer up. leaving a strong face is slower than getting to one
            float k = 1 - (float) Math.exp(-dt * want.rate);
            for (int i = 0; i < PARTS; i++) a.face[i] += (want.pose[i] - a.face[i]) * k;
        }
        a.faceAt = clock;
        if (speaking <= 0) return a.face;
        float[] said = a.face.clone();
        said[OPEN] += speaking * .023f;
        return said;
    }
    /** Nothing going on in there worth drawing over the painted face. */
    public static boolean blank(float[] face) {
        for (int i = 0; i < PARTS; i++) if (Math.abs(face[i] - Mood.NEUTRAL.pose[i]) > (i == HALF ? .006f : i == TIP_L || i == TIP_R || i >= LID_L && i <= WIDE || i >= TEETH ? .03f : .003f)) return false;
        return true;
    }

    /** A reaction: this mood, for so long (game seconds), then the baseline again; a start becomes what it turns into. */
    public static void react(Rpg g, Actor a, Mood mood, double seconds) {
        if (g == null || a == null || !a.alive) return;
        a.emote = mood.ordinal(); a.emoteUntil = g.time + seconds; a.emoteSince = g.time; a.emoteNext = -1;
    }
    /** A start (surprise for a beat), then the feeling it turns into for a while. */
    public static void startle(Rpg g, Actor a, Mood then, double seconds) {
        react(g, a, Mood.SURPRISED, 0.55);
        if (a != null) { a.emoteNext = then.ordinal(); a.emoteNextFor = seconds; }
    }

    public static Mood mood(Rpg g, Actor actor) {
        if (g == null || !actor.alive) return Mood.NEUTRAL;
        if (g.time - actor.cs.lastHurt < 0.7) return Mood.HURT;
        // Adam: nobody waits for the bus with an arm off
        if (g.gore != null && g.time >= actor.unconsciousUntil && (actor.armOff != 0 || g.gore.lost(actor, rpg.combat.Gore.Part.LEG_R) || g.gore.lost(actor, rpg.combat.Gore.Part.LEG_L))) return Mood.HURT;
        if (actor.emote >= 0) {
            if (g.time < actor.emoteUntil) return Mood.values()[actor.emote];
            if (actor.emoteNext >= 0) { int next = actor.emoteNext; react(g, actor, Mood.values()[next], actor.emoteNextFor); return Mood.values()[next]; }
            actor.emote = -1;
        }
        // Jon: on the ground with a hole in his leg he's in pain, not dazed
        if (actor.wentDown && actor instanceof Npc hit && g.time >= actor.unconsciousUntil && g.gore != null && g.gore.legShot(hit)) return Mood.HURT;
        if (g.time < actor.shockUntil || g.time < actor.unconsciousUntil || actor.wentDown || actor.riseAt > 0 && g.time - actor.riseAt < 3) return Mood.DAZED;
        if (actor instanceof Npc npc) {
            boolean trained = npc.watch() || npc.soldier;
            if (npc.sobUntil > g.time) return Mood.CRYING;
            if (npc.goal == Brain.Goal.FLEE || npc.goal == Brain.Goal.HIDE)
                return npc.fearOf != 0 && g.time - npc.fearSeenAt < 5 && Math.hypot(npc.x - npc.fearX, npc.z - npc.fearZ) < 9 ? Mood.TERRIFIED : Mood.AFRAID;
            if (npc.goal == Brain.Goal.FIGHT) return trained ? Mood.DETERMINED : npc.hp < npc.maxHp() * .55f || (npc.id & 3) == 0 ? Mood.FURIOUS : Mood.ANGRY;
            if (npc.cs.aim > .3f) return Mood.DETERMINED;
            // in cuffs, and feeling some way about it
            if (npc.restraint == Actor.CUFFED) return switch ((int) (npc.id % 4)) { case 0 -> Mood.SAD; case 1 -> Mood.ANGRY; case 2 -> Mood.EMBARRASSED; default -> Mood.BORED; };
            if (npc.goal == Brain.Goal.INVESTIGATE || npc.goal == Brain.Goal.WATCH || npc.goal == Brain.Goal.SEARCH) return Mood.SUSPICIOUS;
            if (npc.hp < npc.maxHp() * 0.4f) return Mood.HURT;
            if (npc.gossipUntil > g.time || npc.chatUntil > g.time && g.ai.rumors.opinion(npc) > 0.1f) return Mood.WARM;
            // talking with the player: how they regard them shows
            if (g.ui != null && g.ui.dialogWith(npc.id)) {
                float o = g.ai.rumors.opinion(npc);
                return o > .5f ? Mood.HAPPY : o > .2f ? Mood.WARM : o < -.6f ? Mood.ANGRY : o < -.3f ? Mood.DISGUSTED : ((long) (g.time / 3.7) + npc.id) % 3 == 0 ? Mood.THINKING : Mood.NEUTRAL;
            }
            if (npc.goal == Brain.Goal.SOCIALIZE && npc.speech != null) return Mood.HAPPY;
            if (npc.fatigue > 0.75f || npc.hunger > 0.8f) return Mood.TIRED;
            // stood about with nothing on: minds wander
            if (npc.goal == Brain.Goal.IDLE) { long k = Math.floorMod((long) (g.time / 11) * 7 + npc.id, 9L); if (k == 0) return Mood.BORED; if (k == 1) return Mood.THINKING; }
        } else {
            if (actor.hp < actor.maxHp() * 0.3f) return Mood.HURT;
            if (actor.cs.aim > .3f) return Mood.DETERMINED;
        }
        if (actor.intoxication != null && actor.intoxication.expressive(actor)) return Mood.DAZED;
        return Mood.NEUTRAL;
    }

    /**
     * Whether the eyes are shut in a blink this instant: each person blinks on their own rhythm (two to six seconds,
     * varying blink to blink), a blink a tenth of a second; the afraid blink more often.
     */
    public static boolean blinking(Actor a, double time, Mood mood) {
        double rate = mood == Mood.AFRAID || mood == Mood.TERRIFIED || mood == Mood.SURPRISED || mood == Mood.EMBARRASSED ? 0.55 : 1;
        long seed = a.id * 0x9E3779B97F4A7C15L;
        double t = time / rate + (seed >>> 40) % 1000 / 250.0;
        long beat = (long) Math.floor(t / 3.1);
        double within = t - beat * 3.1;
        double offset = ((beat * 0x632BE59BD9B4E019L + seed) >>> 44) % 1000 / 1000.0 * 2.2;
        return within > offset && within < offset + 0.11;
    }

    // ------------------------------------------------------------------ drawing
    /** Somewhere to put a bit of face: a box in head units (the head spans -.5 .. .5, the face at z -.5), tipped by so much. */
    public interface Bits { void bit(float x, float y, float z, float w, float h, float d, float tip, int rgb); }

    private static int mix(int a, int b, float t) {
        int o = 0;
        for (int s = 0; s <= 16; s += 8) o |= Math.round(((a >> s) & 255) + (((b >> s) & 255) - ((a >> s) & 255)) * t) << s;
        return o;
    }
    private static int dim(int rgb, float k) { return Skin.shade(0xFF000000 | rgb, k) & 0xFFFFFF; }
    private static float luma(int c) { return ((c >> 16 & 255) * .3f + (c >> 8 & 255) * .59f + (c & 255) * .11f) / 255; }

    /** The face laid over the painted one. mouth: false behind a mask; eyes: false behind glasses. */
    public static void draw(float[] f, int skin, int hair, boolean female, FaceShape shape, boolean mouth, boolean eyes, double clock, Bits on) {
        Bits to = shape.fit(on);
        // dark on dark reads as no face at all: brows and creases go darker than the skin, whatever the skin
        float tone = luma(skin);
        boolean deep = tone < .36f;
        int brow = dim(hair, .78f), lid = dim(skin, .9f), crease = dim(skin, deep ? .5f : .7f), lip = deep ? 0x240D10 : 0x492024;
        if (luma(brow) > tone * .55f && luma(brow) < tone * 1.5f) brow = dim(brow, .55f * tone / Math.max(.02f, luma(brow)));
        for (int k = 0; k < 2; k++) {
            int side = k == 0 ? -1 : 1;
            float cx = side * (.25f + shape.eyeShift());
            float up = -shape.browUp() / 16f, drop = shape.eyeDrop();
            to.bit(cx, .1275f + up / 2, -.5f, .29f, .142f + Math.abs(up), .009f, 0, skin);   // wipes the painted brow, wherever that one's got it
            to.bit(cx, .125f + up * .8f + f[BROW_L + k] * .95f, -.5215f, .25f, (female ? .026f : .04f) * shape.browTall(), .013f, side * (f[TIP_L + k] + .1f * shape.browTip()), brow);
            if (!eyes) continue;
            cx = side * (.21875f + shape.eyeShift());   // Hoodie: the eyes are painted here. The lids sat beside them for a year, hence the slivers
            if (f[WIDE] > .03f) { 
                // the lid pulled right back: white all the way up to it, and its edge along the top
                float open = .03f + .03f * f[WIDE], foot = shape.eyes() == 1 ? -.0625f : .004f;
                to.bit(cx, .03f, -.5155f, .26f, .07f, .01f, 0, skin);   // her lashes, his lid: up with it
                to.bit(cx, (open + foot) / 2, -.5165f, .1875f, open - foot, .012f, 0, 0xF2EEE6);
                if (shape.eyes() == 1) to.bit(cx, -.05f, -.5185f, .0625f, .075f, .012f, 0, 0x1B1B22);   // or the sleepy ones went blind when they got scared
                to.bit(cx, open, -.518f, .2f, female ? .024f : .013f, .012f, 0, 0x1C1616);
                to.bit(cx, -.1f - drop - .012f * f[WIDE], -.5165f, .1875f, .026f * f[WIDE], .012f, 0, 0xF2EEE6);
             }
            if (f[LID_L + k] > .03f) {
                float h = (.165f + drop) * f[LID_L + k] + .008f;
                to.bit(cx, .07f - h / 2, -.5175f, .215f, h, .012f, 0, lid);
                to.bit(cx, .07f - h, -.5195f, .215f, .011f, .012f, 0, crease);
            }
            // Adam: from under the eye, not from halfway up it. The bottom row used to look out below, so whoever squinted had three eyes
            if (f[LOW_L + k] > .03f) { float h = .06f * f[LOW_L + k] + .021f + drop * .5f; to.bit(cx, -.129f - drop + h / 2, -.5175f, .215f, h, .012f, 0, dim(skin, .96f)); }
            if (f[BAGS] > .03f) to.bit(cx, -.135f - drop, -.5145f, .2f, .024f * f[BAGS], .012f, 0, mix(skin, 0x4A3550, .38f));
            if (f[TEARS] > .03f) {
                to.bit(cx + side * .03f, -.105f - .085f * f[TEARS], -.5175f, .03f, .17f * f[TEARS], .014f, 0, 0xA9D3EA);
                float run = (float) ((clock * .8 + k * .43) % 1);
                to.bit(cx + side * .03f, -.13f - .2f * run, -.5225f, .046f, .05f, .016f, 0, 0xCDE8F5);
            }
        }
        if (!mouth) return;
        for (int k = 0; k < 2; k++) {
            int side = k == 0 ? -1 : 1;
            if (f[BLUSH] > .03f) to.bit(side * .33f, -.175f, -.5135f, .2f, .075f, .012f, 0, mix(skin, 0xD0403C, .28f * f[BLUSH]));
            if (f[NOSE] > .03f) to.bit(side * .045f, .045f, -.5205f, .02f, .075f * f[NOSE], .012f, side * -.25f, crease);
            if (f[CHEEK] > .03f) to.bit(side * .235f, -.262f, -.5145f, .024f, .12f * f[CHEEK], .012f, side * .42f, crease);
        }
        float half = f[HALF] * shape.mouth() / 2f * (shape.mouth() > 2 ? .84f : 1), open = Math.max(0, f[OPEN]), at = f[SHIFT], top = -.331f, tall = .02f + open;
        to.bit(0, -.375f, -.5f, shape.mouth() > 2 ? .4f : .28f, .14f, .009f, 0, skin);
        // the lower lip catches the light, so the mouth has an edge
        to.bit(at, top - tall - .009f, -.5215f, half * 1.75f, .026f + .014f * shape.full(), .014f, 0, mix(skin, 0xC4706A, (deep ? .42f : .24f) + .1f * shape.full()));
        if (female) {   // lips. Hers used to be a slot
            int rouge = mix(skin, 0xB03A4C, deep ? .5f : .55f); float fat = .026f + .011f * shape.full();
            to.bit(at, top - tall - fat / 2, -.5225f, half * 1.7f, fat, .014f, 0, rouge);
            to.bit(at, top + .009f, -.5225f, half * (shape.full() > 1 ? 1.2f : 1.5f), .02f, .014f, 0, dim(rouge, .9f));
        }
        to.bit(at, top - tall / 2, -.5235f, half * 2, tall, .016f, 0, lip);
        // the corners go up or down in two steps, so a smile's a curve
        for (int k = 0; k < 2; k++) {
            int side = k == 0 ? -1 : 1;
            float c = f[CURVE_L + k], thick = .02f + open * .3f;
            to.bit(at + side * half * .86f, top - .01f + c * .42f, -.5245f, half * .42f, thick, .016f, side * c * 5f, lip);
            to.bit(at + side * (half + .008f), top - .01f + c, -.5255f, .036f, .024f, .016f, side * c * 9f, lip);
        }
        if (f[TEETH] > .08f && open > .004f) {
            float h = Math.min(tall * .82f, .012f + .026f * f[TEETH]);
            to.bit(at, top - .003f - h / 2, -.529f, half * 1.66f, h, .012f, 0, 0xE6DFCC);
            if (f[TEETH] > .85f) to.bit(at, top - tall * .52f, -.5315f, half * 1.66f, .0055f, .012f, 0, 0x8E7F6C);
        }
        if (f[TONGUE] > .08f && open > .03f) to.bit(at, top - tall + .017f, -.5275f, half * 1.15f, .026f * f[TONGUE], .012f, 0, 0xB4525A);
    }
}
