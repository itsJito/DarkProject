package rpg;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import rpg.actor.Appearance;
import static org.junit.jupiter.api.Assertions.*;

class PopulationProfileTest {
    @Test void rosterIsProfileLocalAndSurvivesRewrites(@TempDir Path directory) {
        Path previous=Profiles.root;
        try {
            Profiles.root=directory;
            var a=Profiles.create("Resident",new Appearance());
            assertNotEquals(0,a.populationSeed);
            a.officerNames.put("patrol","William Clark");
            assertTrue(Profiles.write(a));
            var b=Profiles.create("Resident",new Appearance());
            assertNotEquals(a.populationSeed,b.populationSeed);
            assertTrue(b.officerNames.isEmpty());
            for(int i=0;i<3;i++) {
                var loaded=Profiles.read(a.slot);
                assertEquals(a.populationSeed,loaded.populationSeed);
                assertEquals(a.officerNames,loaded.officerNames);
                assertTrue(Profiles.write(loaded));
            }
        } finally { Profiles.root=previous; }
    }
}
