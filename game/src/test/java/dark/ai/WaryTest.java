package dark.ai;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class WaryTest {
    @Test void itBuildsFromALookToFetchingAnOfficer() {
        assertEquals(Wary.Move.NOTHING, Wary.move(0, 0, .5f, .5f));
        assertEquals(Wary.Move.LOOK, Wary.move(.15f, 0, .5f, .5f));
        assertEquals(Wary.Move.REPORT, Wary.move(.45f, 0, .5f, .5f));
    }
    @Test void hardPeopleAskAndTimidOnesLeave() {
        assertEquals(Wary.Move.ASK, Wary.move(.30f, 0, .9f, .1f));
        assertEquals(Wary.Move.LEAVE, Wary.move(.30f, 0, .1f, .9f));
        assertEquals(Wary.Move.LEAVE, Wary.move(.30f, .6f, .9f, .1f));   // scared enough, anybody leaves
    }
    @Test void itOnlyFadesOnceThingsGoQuiet() {
        assertEquals(.45f, Wary.fade(.45f, Wary.SHADY_DECAY, Wary.SHADY_QUIET, 10, 1), 1e-6);
        assertEquals(.44f, Wary.fade(.45f, Wary.SHADY_DECAY, Wary.SHADY_QUIET, 30, 1), 1e-6);
        assertEquals(0, Wary.fade(.001f, Wary.WRONG_DECAY, Wary.WRONG_QUIET, 500, 1), 1e-6);
    }
}
