package dark.melee;

import dark.melee.Technique.Against;
import dark.melee.Technique.Family;
import dark.melee.Technique.Limb;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static dark.melee.Discipline.*;
import static dark.melee.Pose.*;

/**
 * The shared technique library: punches, elbows, knees and kicks; heavy and light; counters; moving attacks;
 * strikes at someone on the ground. Each is authored once against the guard (Pose.GUARD) and mirrored for a southpaw; the
 * profile's disciplines and proficiency decide who may use what, and how cleanly (Melee). Keys: 1 chambered, 2 contact,
 * 3 follow-through; the hands {out, up, back} from their own shoulder, the feet {out, up, back} from the hip line.
 */
public final class Techniques {
    private Techniques() {}
    public static final List<Technique> ALL;
    static Technique t(List<Technique> l, String id, String name, Family f, Limb limb, boolean heavy, float seconds, float chamber, float contact, float follow) {
        Technique x = new Technique(id, name, f, limb, heavy, seconds, chamber, contact, follow);
        l.add(x);
        return x;
    }

    static {
        List<Technique> l = new ArrayList<>();
        // ---------------------------------------------------------------- hands, light
        t(l, "jab", "Jab", Family.JAB, Limb.LEAD_HAND, false, 0.40f, 0.18f, 0.36f, 0.52f)
                .at(1, LEAD_HAND, -0.8f, 1.2f, -2.8f).hold(TWIST, 0.08f, 1).hold(CROUCH, 2.0f, 1).hold(SHIFT, -1.5f, 1).hold(LEAN, -0.02f, 1)
                .at(2, LEAD_HAND, -1.5f, 2.2f, -9.4f).at(2, REAR_HAND, -2.8f, 3.0f, -3.4f).at(2, LEAD_FOOT, 0.3f, 0, -5.0f).at(2, REAR_FOOT, 0.8f, 0.6f, 3.2f).hold(TWIST, 0.98f, 2).hold(LEAN, 0.22f, 2).hold(SHIFT, 2.4f, 2)
                .at(3, LEAD_HAND, -1.3f, 2.1f, -7.6f).hold(TWIST, 0.74f, 3).hold(SHIFT, 1.5f, 3).hold(LEAN, 0.14f, 3)
                .advance(0.22f).flows(Family.CROSS, Family.HOOK, Family.UPPERCUT, Family.BODY, Family.JAB, Family.LOW_KICK);
        t(l, "double_jab", "Double jab", Family.JAB, Limb.LEAD_HAND, false, 0.46f, 0.14f, 0.34f, 0.50f)
                .at(1, LEAD_HAND, -1.1f, 1.9f, -5.2f).hold(TWIST, 0.4f, 1).hold(CROUCH, 1.4f, 1)
                .at(2, LEAD_HAND, -1.5f, 2.2f, -8.7f).at(2, REAR_HAND, -2.8f, 3.0f, -3.4f).at(2, LEAD_FOOT, 0.3f, 0, -4.5f).hold(TWIST, 0.88f, 2).hold(LEAN, 0.18f, 2).hold(SHIFT, 1.9f, 2)
                .at(3, LEAD_HAND, -1.3f, 2.0f, -6.4f).hold(SHIFT, 1.0f, 3)
                .advance(0.3f).needs(0.3f).by(BOXER, KICKBOXER, MMA, POLICE_DT, MILITARY_CC, KARATE).flows(Family.CROSS, Family.HOOK);
        t(l, "cross", "Cross", Family.CROSS, Limb.REAR_HAND, false, 0.48f, 0.2f, 0.4f, 0.56f)
                .at(1, REAR_HAND, -1.6f, 2.0f, -2.4f).hold(TWIST, 0.92f, 1).hold(CROUCH, 2.0f, 1).hold(SHIFT, -1.6f, 1).hold(LEAN, 0.0f, 1)
                .at(2, REAR_HAND, -2.6f, 1.8f, -8.8f).at(2, LEAD_HAND, -2.2f, 2.6f, -3.6f).at(2, REAR_FOOT, 0.6f, 1.2f, 2.0f).hold(TWIST, -0.86f, 2).hold(LEAN, 0.28f, 2).hold(SHIFT, 2.6f, 2)
                .at(3, REAR_HAND, -2.4f, 1.7f, -7.4f).at(3, REAR_FOOT, 0.7f, 0.8f, 2.4f).hold(TWIST, -0.4f, 3).hold(SHIFT, 1.4f, 3).hold(LEAN, 0.2f, 3)
                .advance(0.12f).flows(Family.HOOK, Family.BODY, Family.UPPERCUT, Family.LOW_KICK, Family.JAB);
        t(l, "lead_hook", "Lead hook", Family.HOOK, Limb.LEAD_HAND, false, 0.5f, 0.22f, 0.42f, 0.58f)
                .at(1, LEAD_HAND, 2.2f, 1.2f, -3.4f).hold(TWIST, 0.0f, 1).hold(CROUCH, 2.0f, 1).hold(ROLL, 0.1f, 1).hold(SHIFT, 0.4f, 1)
                .at(2, LEAD_HAND, -3.4f, 2.2f, -6.4f).at(2, LEAD_FOOT, 0.5f, 0.8f, -2.9f).hold(TWIST, 0.95f, 2).hold(LEAN, 0.2f, 2).hold(ROLL, -0.1f, 2).hold(SHIFT, 2.0f, 2)
                .at(3, LEAD_HAND, -4.2f, 2.0f, -4.4f).hold(TWIST, 1.15f, 3).hold(ROLL, -0.08f, 3)
                .sexes(1.2f, 1f).flows(Family.CROSS, Family.UPPERCUT, Family.BODY);
        t(l, "rear_uppercut", "Rear uppercut", Family.UPPERCUT, Limb.REAR_HAND, false, 0.52f, 0.24f, 0.44f, 0.6f)
                .at(1, REAR_HAND, -0.8f, -3.0f, -2.6f).hold(CROUCH, 3.4f, 1).hold(TWIST, 0.75f, 1).hold(LEAN, 0.22f, 1).hold(ROLL, -0.1f, 1)
                .at(2, REAR_HAND, -2.0f, 1.8f, -5.6f).hold(CROUCH, 0f, 2).hold(TWIST, -0.7f, 2).hold(LEAN, 0.1f, 2).at(2, REAR_FOOT, 0.6f, 1.2f, 1.9f).hold(SHIFT, 2.4f, 2)
                .at(3, REAR_HAND, -1.8f, 4.2f, -4.6f).hold(CROUCH, 0.2f, 3).hold(TWIST, -0.35f, 3)
                .flows(Family.HOOK, Family.CROSS, Family.BODY);
        t(l, "lead_body_hook", "Body hook", Family.BODY, Limb.LEAD_HAND, false, 0.5f, 0.22f, 0.42f, 0.6f)
                .at(1, LEAD_HAND, 1.8f, -1.8f, -3.2f).hold(CROUCH, 3.4f, 1).hold(LEAN, 0.28f, 1).hold(TWIST, 0.0f, 1).hold(ROLL, 0.18f, 1)
                .at(2, LEAD_HAND, -3.0f, -3.4f, -6.2f).hold(CROUCH, 3.4f, 2).hold(TWIST, 0.95f, 2).hold(ROLL, 0.12f, 2).hold(LEAN, 0.1f, 2).hold(SHIFT, 0.8f, 2)
                .at(3, LEAD_HAND, -3.4f, -2.6f, -4.6f).hold(CROUCH, 2.2f, 3).hold(TWIST, 1.05f, 3)
                .flows(Family.HOOK, Family.UPPERCUT, Family.CROSS);
        t(l, "rear_body", "Straight to the body", Family.BODY, Limb.REAR_HAND, false, 0.5f, 0.22f, 0.42f, 0.58f)
                .at(1, REAR_HAND, -1.2f, 0.4f, -2.0f).hold(CROUCH, 3.0f, 1).hold(TWIST, 0.75f, 1).hold(SHIFT, -0.8f, 1)
                .at(2, REAR_HAND, -2.6f, -3.0f, -8.4f).hold(CROUCH, 3.8f, 2).hold(LEAN, 0.32f, 2).hold(TWIST, -0.6f, 2).at(2, REAR_FOOT, 0.6f, 1.1f, 2.1f).hold(SHIFT, 1.8f, 2)
                .at(3, REAR_HAND, -2.2f, -1.4f, -5.6f).hold(CROUCH, 2.2f, 3).hold(TWIST, -0.3f, 3)
                .flows(Family.HOOK, Family.UPPERCUT);
        t(l, "elbow", "Elbow", Family.ELBOW, Limb.REAR_HAND, false, 0.44f, 0.22f, 0.42f, 0.58f)
                .at(1, REAR_HAND, 1.6f, 2.2f, -1.0f).hold(TWIST, 0.75f, 1).hold(CROUCH, 1.6f, 1)
                .at(2, REAR_HAND, -3.6f, 1.6f, -4.2f).hold(TWIST, -0.6f, 2).hold(ROLL, -0.1f, 2).hold(LEAN, 0.14f, 2).hold(SHIFT, 1.4f, 2)
                .at(3, REAR_HAND, -3.0f, 1.7f, -3.2f).hold(TWIST, -0.4f, 3)
                .needs(0.2f).by(MUAY_THAI, MMA, MILITARY_CC, STREET, KICKBOXER).flows(Family.KNEE, Family.HOOK, Family.UPPERCUT);
        // an untrained, wide, looping punch: arm out wide first, the whole body thrown round after it. Keep it wide: past the shoulder the elbow snaps
        t(l, "haymaker", "Wild swing", Family.HOOK, Limb.REAR_HAND, false, 0.66f, 0.32f, 0.52f, 0.7f)
                .at(1, REAR_HAND, 5.6f, 0.2f, -2.4f).hold(TWIST, 0.95f, 1).hold(LEAN, -0.08f, 1).hold(SHIFT, -1.4f, 1).hold(CROUCH, 1.6f, 1)
                .at(2, REAR_HAND, -3.4f, 1.8f, -6.6f).hold(TWIST, -0.65f, 2).hold(LEAN, 0.24f, 2).hold(ROLL, -0.12f, 2).at(2, REAR_FOOT, 0.7f, 1.4f, 1.4f).hold(SHIFT, 1.9f, 2)
                .at(3, REAR_HAND, -4.6f, -0.4f, -4.0f).hold(TWIST, -0.9f, 3).hold(LEAN, 0.32f, 3).hold(SHIFT, 1.8f, 3)
                .by(UNTRAINED, STREET).sexes(1.2f, 0.9f).flows(Family.HOOK, Family.CROSS);
        // ---------------------------------------------------------------- hands, heavy
        t(l, "overhand", "Overhand right", Family.OVERHAND, Limb.REAR_HAND, true, 0.74f, 0.3f, 0.5f, 0.66f)
                .at(1, REAR_HAND, 1.4f, 4.0f, 0.6f).at(1, LEAD_HAND, -1.0f, 1.6f, -6.0f).hold(TWIST, 1.05f, 1).hold(LEAN, -0.1f, 1).hold(CROUCH, 2.2f, 1).hold(SHIFT, -1.7f, 1).hold(ROLL, -0.08f, 1)
                .at(2, REAR_HAND, -2.6f, 2.4f, -8.4f).at(2, LEAD_HAND, -1.6f, -0.4f, -2.6f).hold(TWIST, -0.8f, 2).hold(LEAN, 0.34f, 2).hold(CROUCH, 1.6f, 2).hold(ROLL, -0.14f, 2).hold(SHIFT, 2.4f, 2)
                .at(2, REAR_FOOT, 0.6f, 1.5f, 1.6f).at(2, LEAD_FOOT, 0.3f, 0, -4.6f)
                .at(3, REAR_HAND, -4.0f, -1.8f, -6.0f).at(3, REAR_FOOT, 0.7f, 1.0f, 1.8f).hold(LEAN, 0.4f, 3).hold(TWIST, -0.95f, 3).hold(SHIFT, 2.4f, 3).hold(CROUCH, 2.4f, 3)
                .advance(0.25f).sexes(1.4f, 0.8f).flows(Family.HOOK, Family.BODY);
        t(l, "power_hook", "Power hook", Family.HOOK, Limb.LEAD_HAND, true, 0.68f, 0.3f, 0.5f, 0.66f)
                .at(1, LEAD_HAND, 3.2f, 1.0f, -1.6f).hold(TWIST, -0.25f, 1).hold(CROUCH, 2.8f, 1).hold(ROLL, 0.2f, 1).hold(SHIFT, 0.2f, 1)
                .at(2, LEAD_HAND, -3.8f, 2.2f, -6.2f).at(2, LEAD_FOOT, 0.6f, 1.0f, -2.8f).hold(TWIST, 1.0f, 2).hold(LEAN, 0.22f, 2).hold(ROLL, -0.16f, 2).hold(SHIFT, 2.2f, 2)
                .at(3, LEAD_HAND, -3.8f, 1.7f, -4.4f).hold(TWIST, 1.15f, 3).hold(ROLL, -0.12f, 3).hold(LEAN, 0.2f, 3)
                .sexes(1.3f, 0.9f).flows(Family.CROSS, Family.UPPERCUT);
        t(l, "power_uppercut", "Power uppercut", Family.UPPERCUT, Limb.REAR_HAND, true, 0.7f, 0.32f, 0.52f, 0.68f)
                .at(1, REAR_HAND, -0.4f, -4.4f, -1.6f).hold(CROUCH, 4.4f, 1).hold(TWIST, 0.9f, 1).hold(LEAN, 0.3f, 1).hold(ROLL, -0.14f, 1).hold(SHIFT, -0.6f, 1)
                .at(2, REAR_HAND, -1.8f, 2.4f, -5.6f).hold(CROUCH, -0.4f, 2).hold(TWIST, -0.75f, 2).hold(LEAN, 0.08f, 2).at(2, REAR_FOOT, 0.6f, 1.6f, 1.6f).hold(SHIFT, 2.0f, 2)
                .at(3, REAR_HAND, -1.6f, 6.0f, -4.4f).hold(CROUCH, -0.4f, 3).hold(LEAN, -0.14f, 3).hold(TWIST, -0.5f, 3)
                .flows(Family.HOOK);
        // ---------------------------------------------------------------- legs
        t(l, "low_kick", "Low kick", Family.LOW_KICK, Limb.REAR_FOOT, false, 0.6f, 0.25f, 0.45f, 0.62f)
                .at(1, REAR_FOOT, -0.5f, 3.2f, -0.6f).hold(REAR_FOOT_W, 1, 1, 2, 3).hold(TWIST, 0.7f, 1).hold(LEAN, -0.06f, 1).at(1, LEAD_FOOT, 0.2f, 0.4f, -2.3f).hold(LEAD_FOOT_W, 1, 1, 2)
                .at(2, REAR_FOOT, -4.6f, 2.6f, -6.0f).hold(TWIST, 1.0f, 2).hold(LEAN, -0.14f, 2).hold(ROLL, 0.12f, 2).at(2, REAR_HAND, 1.2f, -1.4f, -2.2f).at(2, LEAD_FOOT, 0.4f, 0.6f, -2.2f)
                .at(3, REAR_FOOT, -2.4f, 2.0f, -2.6f).hold(TWIST, 0.7f, 3)
                .range(0.6f, 0.9f, 1.2f).needs(0.1f).by(KICKBOXER, MUAY_THAI, MMA, KARATE, TAEKWONDO, STREET, MILITARY_CC).sexes(0.9f, 1.3f).flows(Family.JAB, Family.CROSS);
        t(l, "teep", "Push kick", Family.FRONT_KICK, Limb.LEAD_FOOT, false, 0.62f, 0.26f, 0.46f, 0.62f)
                .at(1, LEAD_FOOT, 0.2f, 6.4f, -2.6f).hold(LEAD_FOOT_W, 1, 1, 2, 3).hold(LEAN, -0.14f, 1).hold(TWIST, 0.3f, 1)
                .at(2, LEAD_FOOT, 0.0f, 6.0f, -9.6f).hold(LEAN, -0.26f, 2).hold(CROUCH, 0.2f, 2).at(2, REAR_FOOT, 0.5f, 0, 2.2f).hold(REAR_FOOT_W, 1, 2)
                .at(3, LEAD_FOOT, 0.1f, 5.4f, -4.0f).hold(LEAN, -0.12f, 3)
                .range(0.85f, 1.2f, 1.5f).needs(0.2f).by(MUAY_THAI, KICKBOXER, MMA, KARATE, TAEKWONDO, MILITARY_CC).sexes(0.9f, 1.3f).flows(Family.JAB, Family.CROSS, Family.BODY_KICK);
        t(l, "body_kick", "Roundhouse to the body", Family.BODY_KICK, Limb.REAR_FOOT, true, 0.82f, 0.3f, 0.5f, 0.7f)
                .at(1, REAR_FOOT, -0.4f, 6.6f, -2.0f).hold(REAR_FOOT_W, 1, 1, 2, 3).hold(TWIST, 0.95f, 1).hold(LEAN, -0.18f, 1).hold(CROUCH, 0.4f, 1)
                .at(1, LEAD_FOOT, 0.25f, 0.6f, -2.3f).hold(LEAD_FOOT_W, 1, 1, 2, 3).at(1, REAR_HAND, 0.6f, -1.0f, 1.0f)
                .at(2, REAR_FOOT, -6.0f, 9.0f, -6.0f).hold(TWIST, 1.3f, 2).hold(LEAN, -0.32f, 2).hold(ROLL, 0.25f, 2).at(2, REAR_HAND, 1.6f, -2.6f, 2.0f).at(2, LEAD_FOOT, 0.5f, 0.8f, -2.0f)
                .at(3, REAR_FOOT, -3.0f, 6.0f, -3.0f).hold(TWIST, 0.9f, 3).hold(LEAN, -0.16f, 3)
                .range(0.7f, 1.05f, 1.35f).room(0.9f).needs(0.25f).by(KICKBOXER, MUAY_THAI, KARATE, TAEKWONDO, MMA).sexes(0.9f, 1.4f).flows(Family.JAB, Family.CROSS);
        t(l, "high_kick", "Head kick", Family.HIGH_KICK, Limb.REAR_FOOT, true, 0.92f, 0.32f, 0.52f, 0.72f)
                .at(1, REAR_FOOT, -0.4f, 8.0f, -2.2f).hold(REAR_FOOT_W, 1, 1, 2, 3).hold(TWIST, 1.0f, 1).hold(LEAN, -0.3f, 1)
                .at(1, LEAD_FOOT, 0.3f, 0.8f, -2.2f).hold(LEAD_FOOT_W, 1, 1, 2, 3).at(1, REAR_HAND, 0.8f, -1.4f, 1.4f)
                .at(2, REAR_FOOT, -2.2f, 15.8f, -11.4f).hold(TWIST, 1.35f, 2).hold(LEAN, -0.48f, 2).hold(ROLL, 0.36f, 2).at(2, REAR_HAND, 1.8f, -3.0f, 2.4f).at(2, LEAD_FOOT, 0.5f, 1.0f, -2.0f)
                .at(3, REAR_FOOT, -2.6f, 7.0f, -4.6f).hold(TWIST, 0.9f, 3).hold(LEAN, -0.2f, 3)
                .range(0.75f, 1.05f, 1.35f).room(1.0f).needs(0.45f).by(TAEKWONDO, KARATE, KICKBOXER, MMA).sexes(0.8f, 1.5f).flows(Family.JAB);
        t(l, "knee", "Knee", Family.KNEE, Limb.REAR_KNEE, false, 0.56f, 0.25f, 0.45f, 0.62f)
                .at(1, REAR_FOOT, 0.1f, 3.2f, 0.4f).hold(REAR_FOOT_W, 1, 1, 2, 3).hold(LEAN, -0.04f, 1)
                .at(1, LEAD_HAND, -1.6f, 0.6f, -6.0f).at(1, REAR_HAND, -1.6f, 0.6f, -6.0f)
                .at(2, REAR_FOOT, 0.1f, 6.4f, -3.8f).hold(LEAN, -0.22f, 2).at(2, LEAD_HAND, -1.8f, 0.0f, -5.2f).at(2, REAR_HAND, -1.8f, 0.0f, -5.2f)
                .at(3, REAR_FOOT, 0.1f, 4.0f, -1.6f)
                .range(0.3f, 0.5f, 0.75f).needs(0.1f).by(MUAY_THAI, MMA, STREET, MILITARY_CC, KICKBOXER, POLICE_DT).sexes(1f, 1.2f).flows(Family.ELBOW, Family.KNEE, Family.HOOK);
        // ---------------------------------------------------------------- moving and countering
        // running attack = shove
        t(l, "combat_shove", "Shove", Family.SHOVE, Limb.BOTH_HANDS, false, 0.70f, 0.29f, 0.43f, 0.6f)
                .at(1, LEAD_HAND, -1.4f, -0.4f, -2.6f).at(1, REAR_HAND, -1.4f, -0.4f, -2.6f).hold(TWIST, 0.05f, 1).hold(CROUCH, 1.6f, 1).hold(LEAN, 0.1f, 1)
                .at(2, LEAD_HAND, -1.6f, -0.2f, -8.4f).at(2, REAR_HAND, -1.6f, -0.2f, -8.4f).hold(TWIST, 0f, 2).hold(LEAN, 0.32f, 2).hold(CROUCH, 1.0f, 2)
                .at(2, LEAD_FOOT, 0.2f, 0, -4.2f).hold(LEAD_FOOT_W, 1, 2)
                .at(3, LEAD_HAND, -1.4f, 0.0f, -6.4f).at(3, REAR_HAND, -1.4f, 0.0f, -6.4f).hold(LEAN, 0.2f, 3)
                .advance(0.5f).flows(Family.JAB, Family.CROSS);
        // openers: push, slap
        t(l, "opening_push", "Push", Family.PUSH, Limb.BOTH_HANDS, false, 0.60f, 0.30f, 0.47f, 0.62f)
                .at(1, LEAD_HAND, -1.4f, -0.8f, -2.0f).at(1, REAR_HAND, -1.4f, -0.8f, -2.0f).hold(TWIST, 0.08f, 1).hold(CROUCH, 2.0f, 1).hold(LEAN, -0.04f, 1).hold(SHIFT, -1.4f, 1)
                .at(2, LEAD_HAND, -1.7f, -0.3f, -8.0f).at(2, REAR_HAND, -1.7f, -0.3f, -8.0f).hold(TWIST, 0f, 2).hold(LEAN, 0.32f, 2).hold(SHIFT, 1.8f, 2).hold(CROUCH, 0.8f, 2)
                .at(2, LEAD_FOOT, 0.2f, 0, -3.6f).hold(LEAD_FOOT_W, 1, 2)
                .at(3, LEAD_HAND, -1.5f, -0.1f, -6.0f).at(3, REAR_HAND, -1.5f, -0.1f, -6.0f).hold(LEAN, 0.12f, 3)
                .advance(0.15f);
        t(l, "opening_slap", "Slap", Family.SLAP, Limb.REAR_HAND, false, 0.50f, 0.24f, 0.40f, 0.6f)
                .at(1, REAR_HAND, 5.2f, 2.2f, -1.6f).hold(TWIST, 0.85f, 1).hold(ROLL, 0.06f, 1).hold(CROUCH, 0.6f, 1)
                .at(2, REAR_HAND, -3.0f, 2.6f, -6.8f).hold(TWIST, -0.4f, 2).hold(LEAN, 0.1f, 2).at(2, REAR_FOOT, 0.6f, 0.8f, 2.2f).hold(SHIFT, 0.8f, 2)
                .at(3, REAR_HAND, -4.2f, 1.8f, -4.4f).hold(TWIST, -0.7f, 3);
        t(l, "slip_cross", "Slip and cross", Family.COUNTER, Limb.REAR_HAND, false, 0.56f, 0.24f, 0.46f, 0.62f)
                .at(1, REAR_HAND, -1.4f, 1.8f, -2.2f).hold(ROLL, -0.3f, 1).hold(CROUCH, 2.8f, 1).hold(TWIST, 0.8f, 1).hold(LEAN, 0.14f, 1)
                .at(2, REAR_HAND, -2.8f, 1.6f, -8.8f).hold(ROLL, -0.12f, 2).hold(TWIST, -0.72f, 2).hold(LEAN, 0.26f, 2).hold(CROUCH, 1.4f, 2).at(2, REAR_FOOT, 0.6f, 1.2f, 1.9f).hold(SHIFT, 2.2f, 2)
                .at(3, REAR_HAND, -2.4f, 1.6f, -6.0f).hold(TWIST, -0.4f, 3).hold(SHIFT, 1.4f, 3)
                .needs(0.25f).by(BOXER, KICKBOXER, MMA, MUAY_THAI, POLICE_DT, MILITARY_CC, KARATE).flows(Family.HOOK, Family.UPPERCUT);
        t(l, "check_hook", "Check hook", Family.COUNTER, Limb.LEAD_HAND, false, 0.54f, 0.22f, 0.42f, 0.6f)
                .at(1, LEAD_HAND, 2.2f, 1.4f, -3.2f).hold(TWIST, 0.05f, 1).hold(CROUCH, 1.8f, 1)
                .at(2, LEAD_HAND, -3.6f, 2.2f, -6.0f).hold(TWIST, 0.85f, 2).hold(ROLL, -0.12f, 2).hold(SHIFT, 0.6f, 2)
                .at(3, LEAD_HAND, -4.0f, 2.0f, -4.4f).hold(TWIST, 1.1f, 3)
                .needs(0.35f).by(BOXER, MMA, KICKBOXER).flows(Family.CROSS);
        t(l, "counter_uppercut", "Counter uppercut", Family.COUNTER, Limb.REAR_HAND, false, 0.52f, 0.22f, 0.42f, 0.58f)
                .at(1, REAR_HAND, -0.6f, -3.0f, -2.6f).hold(CROUCH, 3.6f, 1).hold(ROLL, 0.2f, 1).hold(TWIST, 0.75f, 1)
                .at(2, REAR_HAND, -2.0f, 1.8f, -5.6f).hold(CROUCH, 0f, 2).hold(TWIST, -0.7f, 2).hold(LEAN, 0.1f, 2).at(2, REAR_FOOT, 0.6f, 1.2f, 1.8f).hold(SHIFT, 2.4f, 2)
                .at(3, REAR_HAND, -1.6f, 4.2f, -4.4f).hold(TWIST, -0.35f, 3)
                .needs(0.15f).flows(Family.HOOK);
        // ---------------------------------------------------------------- at someone on the ground
        t(l, "ground_punch", "Ground punch", Family.GROUND, Limb.REAR_HAND, false, 0.62f, 0.28f, 0.48f, 0.64f)
                .at(1, REAR_HAND, 0.6f, 0.6f, -2.4f).hold(CROUCH, 7.0f, 1, 3).hold(CROUCH, 8.8f, 2).hold(LEAN, 0.55f, 1)
                .at(2, REAR_HAND, -2.8f, -10.2f, -8.0f).hold(LEAN, 1.0f, 2).at(2, LEAD_HAND, -1.2f, -6.0f, -5.4f)
                .at(3, REAR_HAND, -1.0f, -6.0f, -4.4f).hold(LEAN, 0.6f, 3)
                .range(0.3f, 0.65f, 1.0f).against(Against.DOWN).flows(Family.GROUND);
        t(l, "stomp", "Stomp", Family.GROUND, Limb.REAR_FOOT, true, 0.7f, 0.32f, 0.5f, 0.66f)
                .at(1, REAR_FOOT, -0.3f, 7.0f, -2.2f).hold(REAR_FOOT_W, 1, 1, 2, 3).hold(LEAN, -0.1f, 1).at(1, REAR_HAND, 1.4f, -0.4f, 0.6f).at(1, LEAD_HAND, 1.4f, -0.4f, 0.6f)
                .at(2, REAR_FOOT, -0.6f, 0.8f, -4.6f).hold(LEAN, 0.12f, 2)
                .at(3, REAR_FOOT, -0.4f, 1.2f, -3.2f)
                .range(0.35f, 0.7f, 1.0f).against(Against.DOWN).by(STREET, UNTRAINED, MILITARY_CC).flows(Family.GROUND);
        for (Technique x : l) x.calibrate();
        ALL = Collections.unmodifiableList(l);
    }
    public static Technique byId(String id) { for (Technique t : ALL) if (t.id.equals(id)) return t; return null; }
}
