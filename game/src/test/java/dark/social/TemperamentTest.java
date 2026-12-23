package dark.social;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TemperamentTest {
    /** The trait words the town is written with: between them every one of the 19 has to be reachable. */
    static final String[] TRAITS = {"cheerful", "talkative", "calm", "quiet", "nosy", "easygoing", "wary", "restless", "practical", "nervous",
            "lonely", "generous", "eager", "romantic", "stylish", "smooth", "gruff", "proud", "sharp", "stern", "patient", "steady", "measured",
            "by-the-book", "dutiful", "watchful", "alert", "firm", "disciplined"};

    @Test void nineteenDistinctRecordsMatchingTheDesign() {
        assertEquals(19, Temperament.values().length);
        for (int i = 0; i < 19; i++) assertEquals(String.format("T%02d", i + 1), Temperament.values()[i].code);
        assertEquals(0.75f, Temperament.TIMID.flee); assertEquals(1f, Temperament.RESOLUTE.fight); assertEquals(0.20f, Temperament.UNYIELDING.bias);
        for (var t : Temperament.values()) { assertTrue(t.flee >= 0 && t.flee <= 1); assertTrue(t.fight >= 0 && t.fight <= 1); assertTrue(t.bias > 0 && t.bias <= 0.2f); }
    }
    @Test void everyTemperamentIsReachableFromTheTraits() {
        var seen = EnumSet.noneOf(Temperament.class);
        for (String t : TRAITS) for (var c : Temperament.candidates(t)) seen.add(c);
        assertEquals(EnumSet.allOf(Temperament.class), seen);
        assertEquals(19, Temperament.candidates("").length);
    }
}
