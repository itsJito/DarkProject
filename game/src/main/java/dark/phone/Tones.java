package dark.phone;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/** Every noise a Brickle makes, worked out from scratch: dial tones, key clicks, the hinge and three awful ringtones. */
public final class Tones {
    private Tones() {}
    private static final float[] LOW = {697, 770, 852, 941}, HIGH = {1209, 1336, 1477};
    public static final String KEYS = "123456789*0#";
    /** What a key's called once it's a sound. */
    public static String of(char key) { return "brickle." + (key == '*' ? "star" : key == '#' ? "hash" : String.valueOf(key)); }

    public static Map<String, float[]> all(int rate) {
        Map<String, float[]> m = new LinkedHashMap<>();
        for (int i = 0; i < KEYS.length(); i++) { float[] b = new float[(int) (rate * .13f)]; tick(b, rate, 0, .22f, 2600); sine(b, rate, .004f, .11f, LOW[i / 3], .19f); sine(b, rate, .004f, .11f, HIGH[i % 3], .19f); m.put(of(KEYS.charAt(i)), b); }
        m.put("brickle.key", make(rate, .05f, b -> tick(b, rate, 0, .5f, 2300)));
        m.put("brickle.nav", make(rate, .06f, b -> { tick(b, rate, 0, .35f, 2900); poly(b, rate, .004f, .03f, 1568, .07f); }));
        m.put("brickle.select", make(rate, .16f, b -> { tick(b, rate, 0, .4f, 2300); poly(b, rate, .006f, .05f, 1318.5f, .15f); poly(b, rate, .055f, .08f, 1975.5f, .15f); }));
        m.put("brickle.back", make(rate, .15f, b -> { tick(b, rate, 0, .4f, 2000); poly(b, rate, .006f, .05f, 1318.5f, .14f); poly(b, rate, .055f, .07f, 880, .14f); }));
        m.put("brickle.error", make(rate, .34f, b -> { poly(b, rate, 0, .1f, 311, .22f); poly(b, rate, .15f, .15f, 311, .22f); }));
        // the hinge: catch lets go, the spring has it, and it hits the stop. then it's pleased to see you
        m.put("brickle.open", make(rate, .92f, b -> { tick(b, rate, 0, .5f, 1700); scrape(b, rate, .02f, .13f, .10f); knock(b, rate, .155f, .75f, 540); tick(b, rate, .158f, .4f, 3100); float[] n = {784, 1174.7f, 1568}; for (int i = 0; i < 3; i++) poly(b, rate, .27f + i * .085f, i == 2 ? .4f : .11f, n[i], .13f); }));
        m.put("brickle.close", make(rate, .32f, b -> { scrape(b, rate, 0, .09f, .08f); knock(b, rate, .1f, 1f, 330); knock(b, rate, .118f, .45f, 610); tick(b, rate, .1f, .5f, 1500); }));
        m.put("brickle.shutter", make(rate, .3f, b -> { tick(b, rate, 0, .6f, 3600); scrape(b, rate, .02f, .07f, .3f); tick(b, rate, .13f, .6f, 2700); }));
        m.put("brickle.send", make(rate, .24f, b -> { tick(b, rate, 0, .4f, 2300); poly(b, rate, .01f, .08f, 1046.5f, .15f); poly(b, rate, .09f, .12f, 1568, .15f); }));
        m.put("brickle.end", make(rate, .3f, b -> { tick(b, rate, 0, .4f, 1900); poly(b, rate, .01f, .09f, 784, .15f); poly(b, rate, .1f, .16f, 523.25f, .15f); }));
        m.put("brickle.ringback", make(rate, 2.05f, b -> { sine(b, rate, 0, 2, 440, .10f); sine(b, rate, 0, 2, 480, .10f); band(b, rate); }));
        m.put("brickle.sms", make(rate, .9f, b -> { for (int r = 0; r < 2; r++) for (int i = 0; i < 3; i++) poly(b, rate, r * .4f + i * .075f, i == 2 ? .22f : .07f, new float[]{1568, 1864.7f, 2349.3f}[i], .19f); }));
        // the smartphones. They had a ringtone menu and one ringtone, Simon. That's a menu with a picture of food on it
        m.put("smart.ring1", make(rate, 1.5f, b -> { for (int r = 0; r < 2; r++) for (int i = 0; i < 4; i++) poly(b, rate, r * .62f + i * .11f, .16f, i % 2 == 0 ? 988 : 1319, .2f); }));
        m.put("smart.ring2", make(rate, 1.9f, b -> { float[] n = {1047, 1319, 1568, 2093, 1568}; for (int i = 0; i < 5; i++) { sine(b, rate, i * .19f, .5f, n[i], .09f); poly(b, rate, i * .19f, .6f, n[i], .12f); } }));
        m.put("smart.sms1", make(rate, .4f, b -> { poly(b, rate, 0, .1f, 988, .2f); poly(b, rate, .1f, .26f, 1319, .2f); }));
        m.put("smart.sms2", make(rate, .7f, b -> { sine(b, rate, 0, .5f, 1568, .09f); sine(b, rate, .12f, .55f, 2093, .08f); }));
        // a motor with a lump on it, in a pocket
        m.put("phone.buzz", make(rate, .85f, b -> { for (int r = 0; r < 2; r++) { sine(b, rate, r * .45f, .32f, 158, .2f); sine(b, rate, r * .45f, .32f, 316, .08f); scrape(b, rate, r * .45f, .32f, .05f); } }));
        // semitones from A4, two notes to a beat. -99 is a rest
        m.put("brickle.ring0", tune(rate, .105f, new int[]{7, 12, 16, 19, 16, 12, 14, 17, 21, 17, 14, 11, 12, 16, 19, 24, -99, 24}, new int[]{-12, -99, -5, -99, -12, -99, -10, -99, -3, -99, -5, -99, -12, -99, -5, -99, -12, -99}));
        m.put("brickle.ring1", tune(rate, .125f, new int[]{3, -99, 3, 6, -99, 10, 8, 6, 3, -99, 3, 6, 13, -99, 10, -99}, new int[]{-21, -21, -99, -21, -99, -21, -16, -99, -21, -21, -99, -21, -14, -99, -16, -99}));
        m.put("brickle.ring2", tune(rate, .17f, new int[]{19, 14, 10, 14, 17, 12, 9, 12, 15, 10, 7, 14}, new int[]{-14, -99, -99, -99, -16, -99, -99, -99, -17, -99, -99, -99}));
        return m;
    }
    private static float[] make(int rate, float s, java.util.function.Consumer<float[]> f) { float[] b = new float[(int) (rate * s)]; f.accept(b); return safe(b, rate); }
    private static float[] safe(float[] b, int rate) { int n = Math.min(b.length, rate / 250); for (int i = 0; i < n; i++) b[b.length - 1 - i] *= i / (float) n; for (int i = 0; i < b.length; i++) b[i] = (float) Math.tanh(b[i]); return b; }
    private static void sine(float[] b, int rate, float at, float len, float hz, float v) {
        int o = (int) (at * rate), n = (int) (len * rate), e = rate / 220;
        for (int i = 0; i < n && o + i < b.length; i++) b[o + i] += v * Math.min(1, Math.min(i, n - i) / (float) e) * (float) Math.sin(2 * Math.PI * hz * i / rate);
    }
    /** The cheap polyphonic chip: a sine with another one bending it, plucked. */
    private static void poly(float[] b, int rate, float at, float len, float hz, float v) {
        int o = (int) (at * rate), n = (int) (len * rate);
        for (int i = 0; i < n && o + i < b.length; i++) {
            double t = i / (double) rate, w = 2 * Math.PI * hz * t, env = Math.min(1, i / 60.0) * Math.exp(-t * 7) * Math.min(1, (n - i) / 180.0);
            b[o + i] += (float) (v * env * (Math.sin(w + 1.5 * Math.exp(-t * 14) * Math.sin(2 * w)) + .22 * Math.sin(3 * w)));
        }
    }
    /** A dome under a bit of metal. */
    private static void tick(float[] b, int rate, float at, float v, float hz) {
        int o = (int) (at * rate); var r = new Random((long) hz);
        for (int i = 0; i < rate / 40 && o + i < b.length; i++) { double t = i / (double) rate; b[o + i] += (float) (v * Math.exp(-t * 520) * (.6 * Math.sin(2 * Math.PI * hz * t) + .5 * (r.nextDouble() * 2 - 1))); }
    }
    private static void knock(float[] b, int rate, float at, float v, float hz) {
        int o = (int) (at * rate); var r = new Random((long) hz * 7);
        for (int i = 0; i < rate / 8 && o + i < b.length; i++) { double t = i / (double) rate; b[o + i] += (float) (v * (Math.exp(-t * 60) * .45 * Math.sin(2 * Math.PI * hz * t * (1 - t)) + Math.exp(-t * 95) * .28 * Math.sin(2 * Math.PI * hz * 2.76 * t) + Math.exp(-t * 300) * .4 * (r.nextDouble() * 2 - 1))); }
    }
    private static void scrape(float[] b, int rate, float at, float len, float v) {
        int o = (int) (at * rate), n = (int) (len * rate); var r = new Random(9); double low = 0;
        for (int i = 0; i < n && o + i < b.length; i++) { double x = r.nextDouble() * 2 - 1; low += .3 * (x - low); b[o + i] += (float) (v * (x - low) * Math.sin(Math.PI * i / n)); }
    }
    /** Down a phone line: no bottom, no top. */
    private static void band(float[] b, int rate) { float lo = 0, hp = 0; for (int i = 0; i < b.length; i++) { lo += .35f * (b[i] - lo); hp += .02f * (lo - hp); b[i] = lo - hp; } }
    private static float[] tune(int rate, float step, int[] top, int[] bass) {
        float[] b = new float[(int) (rate * (step * top.length + .5f))];
        for (int i = 0; i < top.length; i++) { if (top[i] > -99) poly(b, rate, i * step, step * 2.4f, (float) (440 * Math.pow(2, top[i] / 12.0)), .24f); if (bass[i] > -99) poly(b, rate, i * step, step * 1.9f, (float) (440 * Math.pow(2, bass[i] / 12.0)), .2f); }
        return safe(b, rate);
    }
}
