package rpg.render;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PawGaitTest {
    @Test void pawsPlantSweepAndClearTheGround() {
        float[] angles = new float[8];
        for (boolean cat : new boolean[]{true,false})
            for (float trot : new float[]{0,.5f,1})
                for (int leg=0; leg<4; leg++) {
                    double last=0, highest=0;
                    int planted=0;
                    for(int frame=0;frame<200;frame++) {
                        PawGait.solve(angles,leg,cat,frame/200f,trot,5,3,.72f,1);
                        float a=angles[2*leg], b=angles[2*leg+1];
                        double down=3*Math.cos(a)+2*Math.cos(a+b);
                        double reach=3*Math.sin(a)+2*Math.sin(a+b);
                        assertTrue(down<=4.281);
                        assertTrue(leg<2 ? b<=0 : b>=0);
                        highest=Math.max(highest,4.28-down);
                        if(Math.abs(down-4.28)<.0001 && frame>0) {
                            planted++;
                            assertEquals(-5*PawGait.stride(cat,trot)/200,reach-last,.012);
                        }
                        last=reach;
                    }
                    assertTrue(planted>=89 && planted<=136);
                    assertTrue(highest>.58);
                }
    }
}
