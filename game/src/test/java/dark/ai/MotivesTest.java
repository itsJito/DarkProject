package dark.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MotivesTest {
    private static float f(Motives.Impact i, float d, boolean hard) { return i.fear(d, hard); }

    @Test void fearFallsOffWithDistanceAsDesigned() {
        assertEquals(.90f, f(Motives.Impact.HIGH, 0, false), 1e-4);
        assertEquals(.60f, f(Motives.Impact.HIGH, 20, false), 1e-4);
        assertEquals(.45f, f(Motives.Impact.HIGH, 40, false), 1e-4);
        assertEquals(.30f, f(Motives.Impact.HIGH, 20, true), 1e-4);
        assertEquals(.225f, f(Motives.Impact.HIGH, 40, true), 1e-4);
        assertEquals(.05f, f(Motives.Impact.MEDIUM_LOW, 60, false), 1e-4);
    }

    @Test void nothingScaresAnyoneFromAHundredMetresOff() {
        for (var i : Motives.Impact.values()) for (boolean hard : new boolean[]{false, true}) {
            assertEquals(0, f(i, 100, hard), 1e-4);
            assertEquals(0, f(i, 500, hard), 1e-4);
        }
    }

    @Test void closerAndWorseIsNeverLessFrightening() {
        var all = Motives.Impact.values();
        for (boolean hard : new boolean[]{false, true}) for (int d = 0; d < 100; d++) {
            for (var i : all) assertTrue(f(i, d, hard) >= f(i, d + 1, hard) - 1e-5, i + " at " + d);
            for (int k = 1; k < all.length; k++) assertTrue(f(all[k], d, hard) >= f(all[k - 1], d, hard) - 1e-5, all[k] + " at " + d);
        }
        for (var i : all) assertTrue(f(i, 10, true) <= f(i, 10, false));
    }
}
