package rpg.audio;

import astratto.audio.Codecs;
import java.util.Arrays;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FirearmMixTest {
    /** Every gun has a recording of its own: no two models share a source, every catalogue gun has its mix. */
    @Test void everyGunHasItsOwnRecording() {
        var sources = new HashSet<String>();
        for (var mix : FirearmMix.values()) assertTrue(sources.add(mix.source), mix + " shares its recording '" + mix.source + "' with another gun");
    }

    /** Every surface a round can strike has its own recorded bank on disk. */
    @Test void everySurfaceHasStrikeRecordings() {
        for (String m : new String[]{"concrete", "dirt", "glass", "water", "soft", "metal", "wood", "flesh"})
            assertNotNull(FirearmMixTest.class.getResource("/sounds/impacts/" + m + "_01.wav"), "no bullet-strike recordings for " + m);
    }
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
