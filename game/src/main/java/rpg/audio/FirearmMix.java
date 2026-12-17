package rpg.audio;

/** Per-model takes from the recorded firearm library. The tail controls overlap in automatic fire. */
enum FirearmMix {
    compact_pistol("compact", 1.04, .41), pistol("pistol", 1, .56, 3), heavy_pistol("heavypistol", .96, .65),
    snub_revolver("revolver", 1.04, .50), service_revolver("revolver_b", 1, .63), magnum_revolver("revolver_b", .87, .88),
    micro_smg("smg_b", 1.07, .23), smg("smg", 1, .30, 3), combat_pdw("smg_b", .95, .34),
    pump_shotgun("shotgun", .95, .78), twin_tube_shotgun("shotgun_b", .92, .82), auto_shotgun("shotgun_c", 1, .53),
    assault_rifle("rifle", .98, .42), carbine_rifle("rifle_b", 1.03, .39), battle_rifle("rifle", .90, .65),
    light_carbine("carbine", 1.03, .41), lever_carbine("carbine_b", .94, .61), survival_carbine("carbine", .96, .49),
    marksman_rifle("sniper_b", 1.03, .73), burst_rifle("rifle_b", .96, .34), dmr("sniper", 1.04, .60),
    rifle("sniper", .94, .88), semi_sniper("sniper_b", .97, .69), heavy_sniper("heavysniper", .90, 1.02),
    light_mg("rifle_b", .91, .33), combat_mg("rifle", .86, .39), drum_mg("carbine_b", .88, .32);

    final String source;
    final int takes;
    final double rate, decay;
    FirearmMix(String source, double rate, double decay) { this(source, rate, decay, 2); }
    FirearmMix(String source, double rate, double decay, int takes) {
        this.source = source;
        this.rate = rate;
        this.decay = decay;
        this.takes = takes;
    }

    /** Keep the characteristic report under a quieter recorded action. No extra voices at playback. */
    float[] render(float[] report, float[] quiet) {
        int count = (int) Math.min((report.length - 1) / rate, decay * Sfx.RATE * (quiet == null ? 2.5 : 1.2));
        float[] out = new float[count];
        float low = 0;
        double rolloff = Math.exp(-1 / (decay * Sfx.RATE));
        double envelope = 1;
        float peak = 0;
        for (int i = 0; i < count; i++) {
            double pos = i * rate;
            int k = (int) pos;
            float dry = report[k] + (report[k + 1] - report[k]) * (float) (pos - k);
            if (quiet != null) {
                low += .14f * (dry - low);
                dry = .43f * low + (i < quiet.length ? quiet[i] * .64f : 0);
            }
            out[i] = (float) (dry * envelope * Math.min(1, (count - i) / 440.0));
            peak = Math.max(peak, Math.abs(out[i]));
            envelope *= rolloff;
        }
        if (peak > .95f) for (int i = 0; i < out.length; i++) out[i] *= .95f / peak;
        return out;
    }
}
