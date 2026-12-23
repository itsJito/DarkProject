package rpg.render;

import org.junit.jupiter.api.Test;
import rpg.actor.Actor;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.item.Items;

import static org.junit.jupiter.api.Assertions.*;

class HeldRigTest {
    private static Actor actor(String weapon) {
        Actor a = new Actor(1, "Held pose", 1); a.grounded = true;
        a.eq.set(ItemDef.Slot.MAIN, new ItemStack(Items.get(weapon), 1));
        return a;
    }
    private static Rig pose(Actor a) {
        Rig rig = new Rig(); Rig.State st = new Rig.State();
        for (int f = 0; f < 30; f++) rig.pose(a, st, 1f / 60, f / 60f, false);
        return rig;
    }


    @Test void aCrossbowPointsAlongTheAimRatherThanUpLikeASword() {
        // raised to the shoulder (a firearm is held in this pose): the weapon lies along the aim, not up like a sword
        Actor a = actor("bronze_crossbow"); a.pitch = -0.7f; a.cs.aim = 1;
        Rig rig = pose(a);
        assertEquals((float) Math.sin(a.pitch), rig.itemDir[0][1], 1e-4f);
        assertEquals(-(float) Math.cos(a.pitch), rig.itemDir[0][2], 1e-4f);
    }

    @Test void thirdPersonAxesAreCarriedUpAndAheadAndCrossbowsHaveTwoHandSupport() {
        Actor a = actor("bronze_axe"); Rig rig = new Rig(); Rig.State state = new Rig.State();
        rig.pose(a, state, 1f / 60, 0, false);
        assertTrue(rig.itemDir[0][1] > 0 && rig.itemDir[0][2] < 0, "the haft must point up and forward");
        a = actor("bronze_crossbow"); a.cs.aim = 1;
        rig.pose(a, new Rig.State(), 1f / 60, 0, false);
        assertTrue(rig.hand[1][2] < rig.hand[0][2], "the support hand must be ahead of the trigger grip");
        assertTrue(rig.itemDir[0][2] < -0.99f);
    }

    private static Actor gunman(String gun, rpg.actor.Gait.Style style, float aim) {
        dark.item.CityItems.init();
        Actor a = actor(gun); a.gaitStyle = style; a.cs.aim = aim;
        return a;
    }
    private static float[] at(Rig rig, CharModel.Seg s) { float[] m = rig.seg[s.ordinal()]; return new float[]{m[12], m[13], m[14]}; }

    @Test void aimedGunsAreHeldLikeGuns() {
        for (String gun : new String[]{"pistol", "magnum_revolver", "micro_smg", "assault_rifle", "pump_shotgun", "rifle"})
            for (var style : new rpg.actor.Gait.Style[]{rpg.actor.Gait.Style.CIVILIAN, rpg.actor.Gait.Style.POLICE, rpg.actor.Gait.Style.SWAT, rpg.actor.Gait.Style.DEMONIOS, rpg.actor.Gait.Style.KINFOLK, rpg.actor.Gait.Style.MAFIA}) {
                Rig rig = pose(gunman(gun, style, 1)); String who = gun + " " + style;
                float[] head = rig.seg[CharModel.Seg.HEAD.ordinal()], hand = rig.hand[0], elbow = at(rig, CharModel.Seg.R_ARM_LO);
                assertTrue(Math.abs(head[1]) < .2f, who + ": head lolls over " + head[1]);
                assertTrue(rig.itemDir[0][2] < -.95f, who + ": muzzle off the line");
                assertTrue(elbow[1] < hand[1] + .5f, who + ": elbow above the hand");
                assertTrue(hand[2] < -5, who + ": gun jammed in the face " + hand[2]);
                assertTrue(Math.abs(at(rig, CharModel.Seg.R_LEG_LO)[2] - at(rig, CharModel.Seg.L_LEG_LO)[2]) > .8f, who + ": feet together");
                boolean one = gun.equals("pistol") || gun.equals("magnum_revolver");
                one &= style == rpg.actor.Gait.Style.KINFOLK || style == rpg.actor.Gait.Style.MAFIA;
                if (!one) assertTrue(offLine(rig) < 3.2f, who + ": support hand off the gun " + offLine(rig));
            }
    }
    /** How far the support hand is from the line of the gun. */
    private static float offLine(Rig rig) {
        float[] d = Rig.sub(rig.hand[1], rig.hand[0]); float along = Math.max(0, Rig.dot(d, rig.itemDir[0]));
        return Rig.len(Rig.add(d, rig.itemDir[0], -along));
    }

    @Test void drawingAndHolsteringNeverJumps() {
        for (String gun : new String[]{"pistol", "assault_rifle"}) for (var style : rpg.actor.Gait.Style.values()) for (boolean out : new boolean[]{true, false}) {
            Actor a = gunman(gun, style, 0); a.sheathed = out; Rig rig = new Rig(); Rig.State st = new Rig.State();
            float[] was = null; float worst = 0;
            for (int f = 0; f < 120; f++) {
                if (f == 40) { a.sheathed = !out; a.sheatheAt = f / 60f; }
                rig.pose(a, st, 1f / 60, f / 60f, false);
                if (was != null) worst = Math.max(worst, Rig.len(Rig.sub(rig.hand[0], was)));
                was = rig.hand[0].clone();
            }
            assertTrue(worst < 3.2f, gun + " " + style + (out ? " draw" : " holster") + ": hand moved " + worst + " px in a frame");
        }
    }
}
