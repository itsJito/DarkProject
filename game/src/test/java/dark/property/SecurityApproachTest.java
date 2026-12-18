package dark.property;

import org.junit.jupiter.api.Test;
import rpg.objects.Furniture;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SecurityApproachTest {
    @Test void controlsAreInFrontOfTheUserOnEveryWall() {
        int[][] wall = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}};
        for (var kind : new Furniture.Kind[]{Furniture.Kind.ALARM_PANEL, Furniture.Kind.FOOTAGE_COMPUTER}) {
            for (int i = 0; i < wall.length; i++) {
                var device = new Furniture(1, kind, 7, 9, 7, 9, 2, i, 0, true, 4);
                float[] pose = Security.standAt(device, .7f);
                float contact = kind == Furniture.Kind.ALARM_PANEL ? .44f : 0;
                assertEquals(device.x + contact * wall[i][0], pose[0] - .7 * Math.sin(pose[2]), 1e-5);
                assertEquals(device.z + contact * wall[i][1], pose[1] - .7 * Math.cos(pose[2]), 1e-5);
            }
        }
    }
}
