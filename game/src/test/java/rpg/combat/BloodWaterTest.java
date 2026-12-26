package rpg.combat;

import java.nio.ByteBuffer;
import java.util.List;
import org.junit.jupiter.api.Test;
import rpg.item.ItemDef.DamageType;
import rpg.world.FlowField;
import rpg.world.Fluids;
import static org.junit.jupiter.api.Assertions.*;

class BloodWaterTest {
    @Test void slimArmOutletFollowsVisibleCrossSection() {
        var body = rpg.actor.Body.FEMALE;
        var raw = new Gore.Opening(Gore.Part.ARM_L, 9, .24f, .18f, -.12f, .6f);
        raw.end = 4;
        var fitted = Gore.fitOutlet(raw, body, 1);
        assertEquals(body.arm[0] * body.limb * rpg.actor.Body.PX / 2, fitted.side, .00001f);
        assertEquals(-.5f * fitted.side, fitted.back, .00001f);
        assertEquals(raw.height, fitted.height);
        assertEquals(raw.end, fitted.end);
    }

    @Test void pressureFallsContinuouslyAndDeathStopsStreaming() {
        double last = 3;
        for (int i = 1; i <= 150; i++) {
            double delay = Gore.interval(true, i / 100f);
            assertTrue(delay <= last + 1e-8 && delay >= .0549);
            last = delay;
        }
        assertTrue(Gore.interval(false, .6f) > 5 * Gore.interval(true, .6f));
    }

    @Test void runoffDoesNotSpawnMoreRunoff() {
        var blood = new rpg.actor.Blood();
        blood.wound(3, 3, .5f, .2f, 6, 0);
        for (int i=1; i<=14; i++) blood.trickle(i, true);
        assertEquals(1,blood.marks.size());
        assertTrue(blood.marks.getFirst().radius()>4 && blood.marks.getFirst().run()>2);
        // on his back it soaks but it doesn't run to his feet
        var lying = new rpg.actor.Blood();
        lying.wound(3, 3, .5f, .2f, 6, 0);
        for (int i=1; i<=14; i++) lying.trickle(i, false);
        assertEquals(0,lying.marks.getFirst().run());
        // a graze never runs, whichever way up he is
        var graze = new rpg.actor.Blood();
        graze.wound(3, 3, .5f, .2f, 1.2f, 0);
        for (int i=1; i<=14; i++) graze.trickle(i, true);
        assertEquals(0,graze.marks.getFirst().run());
        blood.wash();
        assertFalse(blood.any());
    }

    private int sample(BloodWater water,int x) {
        ByteBuffer data = ByteBuffer.allocate(16*16*4);
        int at = (8*16+x)*4;
        data.put(at,(byte)122);
        water.paint(data,0,0,16);
        assertEquals(122,data.get(at));
        return data.get(at+3)&255;
    }
    @Test void freshBloodSpreadsThenClears() {
        var water = new BloodWater();
        water.deposit(5.5f,8.5f,.5f);
        int peak = sample(water,5);
        assertTrue(peak>0);
        assertEquals(0,sample(water,7));
        water.advance(5,null);
        assertTrue(sample(water,5)<peak && sample(water,7)>0);
        int before = water.revision;
        water.advance(40,null);
        assertFalse(water.active());
        assertTrue(water.revision>before);
        assertEquals(0,sample(water,5));
    }
    @Test void currentCarriesThePlume() {
        var water = new BloodWater();
        water.deposit(5.5f,8.5f,.5f);
        water.advance(2,FlowField.of(List.of(new Fluids.Current(0,0,15,15,1,0,1)),16,16));
        assertTrue(sample(water,7)>sample(water,5));
    }
    @Test void restoringDoesNotRefreshOrDuplicateAPlume() {
        var water = new BloodWater();
        water.deposit(5.5f,8.5f,.8f);
        water.advance(7,null);
        var save = water.save();
        int before = sample(water,5);
        water.advance(5,null);
        water.load(save);
        assertEquals(before,sample(water,5));
        water.advance(34,null);
        assertFalse(water.active());
    }
    @Test void sustainedFlowDependsOnDamageAndLocation() {
        assertEquals(0,Gore.flow(Gore.Part.TORSO,DamageType.BLUNT,.25f));
        assertTrue(Gore.flow(Gore.Part.TORSO,DamageType.PIERCE,.25f)>.19f);
        assertTrue(Gore.flow(Gore.Part.ARM_L,DamageType.PIERCE,.1f)<.19f);
    }
    @Test void grazesDoNotPoolAndDripsConserveVolume() {
        assertEquals(0,Gore.flow(Gore.Part.ARM_L,DamageType.PIERCE,.03f));
        assertEquals(0,Gore.flow(Gore.Part.LEG_R,DamageType.SLASH,.05f));
        for(int count=1;count<=8;count++) {
            float flow=.72f/count;
            double interval=Gore.interval(true,flow);
            assertEquals(.72*.19,Gore.dropVolume(flow,interval)*count/interval,.0001);
        }
    }

    @Test void woundRotatesWithTheLimb() {
        float[] upright={1,2,3, 1,0,0, 0,1,0, 0,0,-1};
        var o=Gore.anchored(Gore.Part.ARM_R,2,3,upright,1.05f,2.2f,3.04f,.3f);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[]{1.05f,2.2f,3.04f},Gore.onBone(o,upright),.0001f);
        float[] fallen={4,1,2, 1,0,0, 0,0,1, 0,1,0};
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[]{4.05f,.96f,2.2f},Gore.onBone(o,fallen),.0001f);
    }
}
