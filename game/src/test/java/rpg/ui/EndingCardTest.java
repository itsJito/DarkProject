package rpg.ui;

import static org.junit.jupiter.api.Assertions.*;

import astratto.skaletech.Ending;
import org.junit.jupiter.api.Test;

/** The SKALETECH ending cards: death red and slow-hearted, arrest blue under the bar's lights, both readable and finite. */
class EndingCardTest {
    static float red(int rgb) { return (rgb >> 16 & 255) / 255f; }
    static float blue(int rgb) { return (rgb & 255) / 255f; }

    @Test void deathIsRedAndArrestIsBlue() {
        var d = HudFragments.DEATH.scheme; var a = HudFragments.ARREST.scheme;
        for (int c : new int[]{d.accent(), d.band(), d.rule(), d.edge(), d.wash()}) assertTrue(red(c) > blue(c) * 2, Integer.toHexString(c));
        for (int c : new int[]{a.accent(), a.band(), a.rule(), a.edge(), a.wash(), a.light()}) assertTrue(blue(c) > red(c) * 2, Integer.toHexString(c));
    }

    @Test void deathHeartSlowsAndTheWordLandsAfterTheFreeze() {
        var e = HudFragments.DEATH;
        assertFalse(e.at(rpg.PlayerDeath.RAGDOLL + 0.2f, false).titled(), "no word over the fall");
        assertEquals(1f, e.at(rpg.PlayerDeath.TOTAL, false).title(), 1e-3f);
        // beats: the gap between the first two is shorter than between two late ones
        assertTrue(gap(0.05f) < gap(2.5f), "the heart slows");
        assertFalse(e.done(60), "a death card waits for the game to hand over");
    }

    static float gap(float from) {
        float prev = -1, t = from;
        for (; t < from + 5; t += 0.002f) {
            boolean peak = Ending.heart(t, 0.55f + t * 0.35f) > 0.97f;
            if (peak && (prev < 0 || t - prev > 0.15f)) { if (prev >= 0) return t - prev; prev = t; }
        }
        return 99;
    }

    @Test void arrestLightsAlternateAndTheCardLetsGo() {
        var e = HudFragments.ARREST;
        int leftFirst = 0, rightFirst = 0;
        for (float t = 1; t < 2.8f; t += 0.01f) { var f = e.at(t, false); if (f.left() > 0.8f && f.right() < 0.1f) leftFirst++; if (f.right() > 0.8f && f.left() < 0.1f) rightFirst++; }
        assertTrue(leftFirst > 0 && rightFirst > 0, "both sides flash, apart");
        assertTrue(e.at(dark.law.Arrests.CUFF + 0.4f, false).title() > 0.9f, "the word is up while the cuffs finish");
        float end = dark.law.Arrests.CUFF + HudFragments.ARREST_HOLD;
        assertTrue(e.done(end) && e.at(end, false).out() < 1e-3f, "it ends, faded out");
    }

    @Test void reducedMotionHoldsStill() {
        var f0 = HudFragments.ARREST.at(1.2f, true); var f1 = HudFragments.ARREST.at(1.4f, true);
        assertEquals(f0.left(), f1.left(), 1e-6f);
        assertEquals(0f, HudFragments.DEATH.at(2.5f, true).split(), 1e-6f);
    }
}
