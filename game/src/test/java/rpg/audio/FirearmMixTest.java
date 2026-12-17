package rpg.audio;

import astratto.audio.Codecs;
import java.util.Arrays;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FirearmMixTest {
    @Test void everyModelHasDistinctRecordedVariants() throws Exception {
        var hashes = new HashSet<Integer>();
        for (var mix : FirearmMix.values()) {
            for (int i = 0; i < mix.takes; i++) {
                var shot = read(mix.source, i);
                Sfx.weight(shot);
                var quiet = read("suppressed", i % 2);
                for (float[] take : new float[][]{mix.render(shot, null), mix.render(shot, quiet)}) {
                    assertTrue(take.length > Sfx.RATE / 8);
                    float peak = 0;
                    for (float sample : take) peak = Math.max(peak, Math.abs(sample));
                    assertTrue(peak > .04f && peak < .96f, mix.name());
                    assertTrue(hashes.add(Arrays.hashCode(take)), mix.name());
                }
            }
        }
    }

    private float[] read(String source, int i) throws Exception {
        String path = "/sounds/firearms/" + source + "_" + i + ".wav";
        try (var in = getClass().getResourceAsStream(path)) {
            assertNotNull(in, path);
            return Sfx.trimLead(Codecs.decode(in.readAllBytes(), path, 0).mono());
        }
    }
}
