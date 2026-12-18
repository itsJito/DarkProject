package rpg.world;

import astratto.weather.Weather;
import dark.world.Coast;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CoastalWeatherTest {
    @Test void swellTravelsWithWindAndFadesAtTheShore() {
        float low=1, high=-1, previous=0;
        for(int i=0;i<900;i++) {
            float time=i/60f;
            assertEquals(0,Fluids.swell(0,22,0,time,22),1e-6);
            float height=Fluids.swell(-14,22,14,time,20);
            if(i>0) assertTrue(Math.abs(height-previous)<.013f);
            assertTrue(Math.abs(height)<=.49f);
            assertTrue(Math.abs(Fluids.swell(-14,22,14,time,0))<=Math.abs(height));
            low=Math.min(height,low);
            high=Math.max(height,high);
            previous=height;
        }
        assertTrue(high-low>.65f);
    }

    private Weather wind(float strength) {
        Weather w = new Weather();
        w.target("wind", 0, 0, 0, 0, 0, strength, 0, 0, 0, 0, 1, 1, 1);
        w.snap();
        return w;
    }

    @Test void windStrengthAndGustResponse() {
        Weather calm = wind(0), breeze = wind(.25f), gale = wind(1);
        for (int i = 0; i < 600; i++) {
            for (Weather w : new Weather[]{calm, breeze, gale}) {
                w.update(1f / 60, 0, 0, 0, null, null);
                assertTrue(Double.isFinite(Math.hypot(w.seaWindX, w.seaWindZ)));
            }
            assertEquals(0, Math.hypot(calm.windX, calm.windZ));
            assertTrue(Math.hypot(gale.windX, gale.windZ) > Math.hypot(breeze.windX, breeze.windZ));
            assertTrue(gale.windX * gale.seaWindX + gale.windZ * gale.seaWindZ > 0);
        }
    }

    @Test void windRoundTripPreservesSwellAndDrift() {
        Weather w = wind(.7f);
        for (int i = 0; i < 80; i++) w.update(.1f, 0, 0, 0, null, null);
        Weather restored = wind(0);
        restored.restoreWind(w.windState());
        assertEquals(w.windState(), restored.windState());
        assertEquals(w.windX, restored.windX);
        assertEquals(w.windZ, restored.windZ);
    }

    @Test void seaRetainsMomentumWhenWindFalls() {
        Weather w = wind(1);
        double before = Math.hypot(w.seaWindX, w.seaWindZ);
        w.target("calm", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1);
        w.wind = 0;
        for (int i = 0; i < 720; i++) w.update(1f / 60, 0, 0, 0, null, null);
        assertEquals(0, Math.hypot(w.windX, w.windZ));
        assertEquals(before / Math.E, Math.hypot(w.seaWindX, w.seaWindZ), .001);
    }

    @Test void sandFollowsRectangularCoastAndLeavesInteriorUntouched() {
        boolean[][] beach = new boolean[65][43];
        Coast.beach(65, 43, (x, z) -> beach[x][z] = true);
        for (int x = 0; x < 65; x++) for (int z = 0; z < 43; z++) {
            int distance = Math.min(Math.min(x, 64 - x), Math.min(z, 42 - z));
            if (distance < 3) assertTrue(beach[x][z]);
            if (distance >= 11) assertFalse(beach[x][z]);
        }
    }
}
