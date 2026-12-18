package rpg.combat;

import java.nio.ByteBuffer;
import java.util.List;
import org.junit.jupiter.api.Test;
import rpg.item.ItemDef.DamageType;
import rpg.world.FlowField;
import rpg.world.Fluids;
import static org.junit.jupiter.api.Assertions.*;

class BloodWaterTest {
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
}
