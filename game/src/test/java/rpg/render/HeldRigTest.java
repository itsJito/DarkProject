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
}
