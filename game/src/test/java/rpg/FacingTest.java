package rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import rpg.world.Facing;

class FacingTest {
    /** A 9x9 room, walls on 0 and 8. */
    private static final Facing.Room ROOM = (x, y, z) -> x <= 0 || z <= 0 || x >= 8 || z >= 8;
    private static final float[] BODY = {0, .5f, 0, 1, 1, .6f, .5f, .3f, .2f};

    @Test void theBusySideIsTheFront() {
        assertEquals(Facing.FRONT_NEG_Z, Facing.front(List.of(BODY, new float[]{0, .5f, -.31f, .4f, .2f, .03f, 1, 1, 1})));
        assertEquals(Facing.FRONT_POS_Z, Facing.front(List.of(BODY, new float[]{0, .5f, .31f, .4f, .2f, .03f, 1, 1, 1})));
        assertEquals(Facing.NONE, Facing.front(List.of(BODY)));
    }
    @Test void backsGoToTheWallWhateverWasTyped() {
        for (int asked = 0; asked < 4; asked++) {
            assertEquals(3, Facing.solve(ROOM, 1, 4, 1, 4, 0, 2, -1, asked, null), "west wall");
            assertEquals(1, Facing.solve(ROOM, 7, 4, 7, 4, 0, 2, -1, asked, null), "east wall");
            assertEquals(2, Facing.solve(ROOM, 4, 1, 4, 1, 0, 2, -1, asked, null), "north wall");
            assertEquals(0, Facing.solve(ROOM, 4, 7, 4, 7, 0, 2, -1, asked, null), "south wall");
        }
        assertEquals(1, Facing.solve(ROOM, 1, 4, 1, 4, 0, 2, 1, 3, null), "a model built back to front");
    }
    @Test void longPiecesOnlyTurnEndForEnd() { assertEquals(3, Facing.solve(ROOM, 1, 3, 1, 5, 0, 2, -1, 1, null)); }
    @Test void chairsLookAtTheirTable() {
        assertEquals(3, Facing.solve(ROOM, 3, 4, 3, 4, 0, 1, -1, 1, new float[]{5.5f, 4.5f}));
        assertEquals(1, Facing.solve(ROOM, 1, 4, 1, 4, 0, 1, -1, 3, new float[]{-3, 4.5f}), "even with a wall behind the other way");
    }
    @Test void openFloorKeepsWhatWasTyped() { for (int a = 0; a < 4; a++) assertEquals(a, Facing.solve(ROOM, 4, 4, 4, 4, 0, 1, -1, a, null)); }
}
