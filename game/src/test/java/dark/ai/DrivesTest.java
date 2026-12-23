package dark.ai;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class DrivesTest {
    @Test void boredPeopleWantSomethingToDo() {
        assertTrue(Drives.appeal(1, 0, 0, true, 0, 50, false) > Drives.appeal(1, 0, 0, false, 0, 50, false) + .3f);
    }
    @Test void lonelyPeopleGoWherePeopleAreAndRattledOnesDont() {
        assertTrue(Drives.appeal(0, 1, 0, false, 4, 50, false) > Drives.appeal(0, 1, 0, false, 0, 50, false));
        assertTrue(Drives.appeal(0, .5f, .8f, false, 4, 50, false) < Drives.appeal(0, .5f, .8f, false, 0, 50, false));
    }
    @Test void nobodyStrollsBackToWhereItHappened() {
        assertTrue(Drives.appeal(1, 1, 0, true, 4, 0, true) < Drives.appeal(0, 0, 0, false, 0, 400, false));
    }
}
