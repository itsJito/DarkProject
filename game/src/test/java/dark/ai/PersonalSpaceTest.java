package dark.ai;

import static dark.ai.PersonalSpace.Stage.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PersonalSpaceTest {
    @Test void stagesComeInOrder() {
        assertEquals(FINE, PersonalSpace.stageFor(.24f, FINE));
        assertEquals(UNCOMFORTABLE, PersonalSpace.stageFor(.25f, FINE));
        assertEquals(ANNOYED, PersonalSpace.stageFor(.50f, UNCOMFORTABLE));
        assertEquals(FED_UP, PersonalSpace.stageFor(.75f, ANNOYED));
    }

    @Test void nobodyFlipsBackAndForthOnTheLine() {
        assertEquals(ANNOYED, PersonalSpace.stageFor(.45f, ANNOYED));
        assertEquals(UNCOMFORTABLE, PersonalSpace.stageFor(.39f, ANNOYED));
        assertEquals(UNCOMFORTABLE, PersonalSpace.stageFor(.45f, UNCOMFORTABLE));
        assertEquals(FINE, PersonalSpace.stageFor(.14f, UNCOMFORTABLE));
    }
}
