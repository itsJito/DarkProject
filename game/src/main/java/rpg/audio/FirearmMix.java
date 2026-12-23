package rpg.audio;

/** Per-model takes from the recorded firearm library. The tail controls overlap in automatic fire. */
enum FirearmMix {
    compact_pistol("compact", 1.04, .41), pistol("pistol", 1, .56, 3), heavy_pistol("heavypistol", .96, .65),
    snub_revolver("revolver", 1.04, .50), service_revolver("revolver_b", 1, .63), magnum_revolver("magnum", .97, .88),
    micro_smg("smg_b", 1.07, .23), smg("smg", 1, .30, 3), combat_pdw("pdw", 1, .34),
    pump_shotgun("shotgun", .95, .78), twin_tube_shotgun("shotgun_b", .92, .82), auto_shotgun("shotgun_c", 1, .53),
    assault_rifle("rifle", .98, .42), carbine_rifle("rifle_b", 1.03, .39), battle_rifle("battle", .97, .65),
    light_carbine("carbine", 1.03, .41), lever_carbine("carbine_b", .94, .61), survival_carbine("survival", 1, .49),
    marksman_rifle("sniper_b", 1.03, .73), burst_rifle("burst", 1, .34), dmr("sniper", 1.04, .60),
    rifle("boltrifle", .98, .88), semi_sniper("semisniper", 1, .69), heavy_sniper("heavysniper", .90, 1.02),
    light_mg("lightmg", .98, .33), combat_mg("combatmg", .95, .39), drum_mg("drummg", .96, .32);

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
        // Short, filtered returns from the same take keep the transient distinct from its tail.
        int near = (int) (Sfx.RATE * (.019 + .011 * decay));
        int far = (int) (Sfx.RATE * (.061 + .029 * decay));
        float low = 0, reflection = 0, distant = 0, attack = 1;
        float release = (float) Math.exp(-1 / (.019 * Sfx.RATE));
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
            reflection += .34f * ((i >= near ? out[i - near] : 0) - reflection);
            distant += .16f * ((i >= far ? out[i - far] : 0) - distant);
            float returns = .18f * reflection - .105f * distant;
            float direct = dry * (1 + .42f * attack);
            attack *= release;
            out[i] = (float) ((direct * envelope + returns * (quiet == null ? 1 : .35f))
                    * Math.min(1, (count - i) / (Sfx.RATE * .035)));
            peak = Math.max(peak, Math.abs(out[i]));
            envelope *= rolloff;
        }
        float gain = Math.min(4, (quiet == null ? .94f : .63f) / Math.max(.001f, peak));
        for (int i = 0; i < out.length; i++) out[i] *= gain;
        return out;
    }
}
