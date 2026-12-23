package dark.events;

import dark.klasp.Social.Temper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HoldupTest {
    @Test void everyTemperamentAcrossThreatAndInjuryLevels() {
        for(var t:Temper.values()) for(int flags=0;flags<16;flags++) {
            boolean armed=(flags&1)!=0, combatant=(flags&2)!=0, hurt=(flags&4)!=0, help=(flags&8)!=0;
            float prior=-1;
            for(int step=0;step<=100;step++) {
                float distance=step*.1f;
                var well=Holdup.response(t,distance,armed,combatant,hurt,help,1);
                assertTrue(well[1]>=prior-.00001f);
                prior=well[1];
                for(float health:new float[]{1,.65f,.45f,.2f}) {
                    var p=Holdup.response(t,distance,armed,combatant,hurt,help,health);
                    assertEquals(1,p[0]+p[1]+p[2],.00001f);
                    for(float value:p) assertTrue(value>=0 && value<=1);
                    assertTrue(p[2]<=well[2]+.00001f);
                }
            }
        }
    }
}
