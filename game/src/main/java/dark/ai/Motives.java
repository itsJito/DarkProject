package dark.ai;

import java.util.HashMap;
import java.util.Map;
import dark.social.Temperament;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;

/**
 * What's going on in somebody's head after something bad happens near them: fear, the jolt of it, and the nerves that
 * hang about once it's over. Fear comes off distance and how bad it was, it drains once things go quiet, and what they do
 * about it is weighed against who they are. The same shot sends a timid man over a wall and gets a shrug out of a hard
 * one. It only ever hears about things their own eyes and ears already picked up.
 */
public final class Motives {
    /** How bad it looked or sounded from where they stood. */
    public enum Impact {
        LOW(new float[0], new float[0]),
        MEDIUM_LOW(new float[]{0, .25f, 20, .15f, 60, .05f, 100, 0}, new float[]{0, .20f, 20, .10f, 100, 0}),
        MEDIUM(new float[]{0, .50f, 20, .30f, 60, .10f, 100, 0}, new float[]{0, .35f, 20, .10f, 60, .05f, 100, 0}),
        MEDIUM_HIGH(new float[]{0, .70f, 20, .40f, 60, .20f, 100, 0}, new float[]{0, .45f, 20, .20f, 60, .10f, 100, 0}),
        HIGH(new float[]{0, .90f, 20, .60f, 60, .30f, 100, 0}, new float[]{0, .60f, 20, .30f, 60, .15f, 100, 0});
        private final float[] ordinary, hard;
        Impact(float[] ordinary, float[] hard) { this.ordinary = ordinary; this.hard = hard; }

        /** The fear this adds at a distance (m), straight lines between the knots. */
        public float fear(float distance, boolean aggro) {
            float[] k = aggro ? hard : ordinary;
            float d = Math.max(0, distance);
            for (int i = 0; i + 3 < k.length; i += 2)
                if (d <= k[i + 2]) return k[i + 1] + (k[i + 3] - k[i + 1]) * (d - k[i]) / (k[i + 2] - k[i]);
            return 0;
        }
    }

    /** What they settle on. */
    public enum Choice { CARRY_ON, LOOK, RUN }

    /** One person's nerves. */
    static final class Mind {
        float fear, startle, stress;
        /** What put the wind up them last: a gun, a fire, or a person. */
        char of = 'p';
        double fearAt = -99, startleAt = -99, stressAt = -99, calmSince = -1;
        /** What scared them: the event's key and when it last counted, so one burst is one fright and not thirty. */
        final Map<Long, Double> felt = new HashMap<>();
    }

    /** Decay per second, and how long things have to stay quiet before it starts (s). */
    static final float FEAR_DECAY = .033f, FEAR_QUIET = 1.5f, STARTLE_DECAY = .03f, STARTLE_QUIET = 1, STRESS_DECAY = .01f, STRESS_QUIET = 25;
    /** Below this for two seconds running, they've got themselves back together. */
    static final float RECOVERED = .20f;
    /** The same source of the same trouble counts once in this long (s). */
    static final double EPISODE = 6;

    private final Rpg g;
    private final Map<Long, Mind> minds = new HashMap<>();
    private double nextTick, last;
    /** Totals for the checks. */
    public int ran, looked, carriedOn, came;

    public Motives(Rpg g) { this.g = g; }

    /** A save was loaded: whatever they were scared of hasn't happened. */
    public void forget() { minds.clear(); said.clear(); muttered.clear(); nextTick = last = 0; }

    public float fear(Npc n) { Mind m = minds.get(n.id); return m == null ? 0 : m.fear; }
    public float stress(Npc n) { Mind m = minds.get(n.id); return m == null ? 0 : m.stress; }
    /** Still too scared to come out and carry on. */
    public boolean shaken(Npc n) { Mind m = minds.get(n.id); return m != null && (m.fear >= RECOVERED || m.calmSince >= 0 && g.time - m.calmSince < 2); }
    /** Out from behind the bin, more or less in one piece. */
    public void recovered(Npc n) {
        if (stress(n) <= 0 || n.combatant() || n.asleep()) return;
        came++;
        for (rpg.ai.Memory m : n.memories) if (m.pendingReport()) return;   // they've got a call to make, the first words on the phone aren't about their knees
        if (Math.floorMod(n.id, 5L) > 1) return;   // not a chorus
        say(n, line(n, "Okay. Okay. I think it's over.", "My hands won't stop shaking.", "Is it done? Is everybody alright?", "I need to sit down.", "I'm going home. I'm just going home."));
    }

    /** Trained or hard-headed people get half the fright. */
    static boolean aggro(Npc n) { return n.combatant() || Temperament.of(n).fight >= .5f; }

    /** Something bad, noticed: the fear goes on at once. True when this was a new fright and not more of the same one. */
    public boolean feel(Npc n, long source, Impact impact, float distance, float confidence) {
        if (!n.alive || impact == Impact.LOW) return false;
        Mind m = minds.computeIfAbsent(n.id, k -> new Mind());
        long key = source * 31 + impact.ordinal();
        Double before = m.felt.put(key, g.time);
        if (before != null && g.time - before < EPISODE) { m.fearAt = g.time; return false; }   // still going on: nobody calms down in the middle of it
        m.fear = clamp(m.fear + impact.fear(distance, aggro(n)) * clamp(confidence));
        m.fearAt = g.time; m.calmSince = -1; m.of = n.burnSince >= 0 ? 'f' : 'p';
        if (impact.ordinal() >= Impact.MEDIUM.ordinal()) { m.startle = clamp(m.startle + .20f); m.startleAt = g.time; }
        if (impact.ordinal() >= Impact.MEDIUM_HIGH.ordinal()) { m.stress = clamp(m.stress + .20f); m.stressAt = g.time; if (distance < 45) g.city.life.drives.badPlace(n, n.x, n.z); }
        return true;
    }

    /** Bad news, not a fright: they're on edge for a while and nobody saw them jump. */
    public void rattle(Npc n) { Mind m = minds.computeIfAbsent(n.id, k -> new Mind()); m.stress = clamp(m.stress + .4f); m.stressAt = g.time; }

    /** Run, look or carry on: their nerve and temper against how scared they are. */
    public Choice choose(Npc n) {
        Mind m = minds.get(n.id);
        if (m == null) return Choice.CARRY_ON;
        Temperament t = Temperament.of(n);
        float duty = n.working != null ? .5f : 0;
        float carry = .35f + .40f * duty - .50f * m.fear, look = .25f - .40f * m.fear + .10f * m.startle,
                run = .10f + .65f * m.fear + .30f * t.flee - .25f * t.bravery.factor + .10f * m.stress;
        switch (t.objective) {
            case CONTINUE, OWN_GOAL -> carry += t.bias;
            case OBSERVE -> look += t.bias;
            case WITHDRAW -> run += t.bias;
            default -> { }
        }
        carry = clamp(carry); look = clamp(look); run = clamp(run);
        return run > carry + .05f && run > look + .05f ? Choice.RUN : look > carry ? Choice.LOOK : Choice.CARRY_ON;
    }

    /** A gunshot that reached their ears, from roughly (x, z). */
    public void gunfire(Npc n, Actor shooter, float distance, float x, float z) {
        if (n == shooter || n.asleep()) return;
        if (!feel(n, shooter.id, distance < 15 ? Impact.HIGH : Impact.MEDIUM_HIGH, distance, 1)) return;
        of(n, 'g');
        // people with a job to do in this, or no say in the matter, feel it and get on with it
        if (n.combatant() || n.role == Npc.Role.MEDIC || n.duty != null || n.companionOf != 0 || n.fightTarget != 0 || n.fearOf != 0 || n.restraint != 0
                || n.ragdoll != 0 || g.law.inCustody(n) || g.interact.of(n) != null || g.city.policeArms.firedRecently(n)) return;
        switch (choose(n)) {
            case RUN -> {
                ran++;
                n.fearOf = n.id; n.fearX = x; n.fearZ = z; n.fearSeenAt = g.time; n.hideSet = false; n.nextThink = 0;
                say(n, dark.social.Ways.line(n, "shot", distance < 15 ? line(n, "Oh God! Oh God!", "They're shooting! Run!", "Get down! Get down!", "Go! Go! Move!")
                        : line(n, "That was a gun. That was a gun!", "Not again. Come on, inside.", "Somebody's shooting! Get off the street!", "Nope. I'm gone.")));
            }
            case LOOK -> {
                looked++;
                n.wantYaw = (float) Math.atan2(-(x - n.x), -(z - n.z));
                say(n, dark.social.Ways.line(n, "shot", line(n, "Was that a gunshot?", "Tell me that was a car.", "You hear that?", "That came from over there.")));
            }
            case CARRY_ON -> {
                carriedOn++;
                n.wantYaw = (float) Math.atan2(-(x - n.x), -(z - n.z));   // nerves of steel or not, everybody's head turns
                if (Math.floorMod(n.id, 3L) == 0) say(n, line(n, "Every damn week.", "That's not my problem.", "Fireworks. Sure."));
            }
        }
    }

    /** Too close to a burning building. Closer is worse; what comes out of their mouth is down to how they're coping. */
    public void fire(Npc n, float distance) {
        feel(n, FIRE, distance < 5 ? Impact.HIGH : Impact.MEDIUM, distance, 1);
        of(n, 'f');
        if (g.time - n.fireObservedAt <= 12) return;
        n.fireObservedAt = g.time;
        boolean raining = g.timeSystem.weather.rain > .3f;
        g.ai.say(n, n.role == Npc.Role.OFFICER ? line(n, "Stay back from the fire! Everyone keep clear!", "Move back! All the way back!")
                : n.role == Npc.Role.MEDIC ? line(n, "Get everyone clear of the smoke!", "Anybody burned? Anybody breathing smoke?")
                : choose(n) == Choice.RUN ? line(n, "Fire! Fire! Get out!", "It's burning! Oh God, it's burning!", "Move! Move, it's on fire!")
                : raining ? line(n, "It's pouring and it's still burning!", "Get back, the rain won't stop that.")
                : line(n, "Fire. Everybody back up.", "Whoa, that's hot. Back, get back.", "Hey! This place is on fire!"));
    }
    private static final long FIRE = -77;

    /** Muttered with their back to a wall. Nobody prays that a house fire won't find them. */
    public String hiding(Npc n) {
        if (g.city.ems.onCrew(n)) return muttered(n, "Medical, holding back. Shots fired.", "We go in when it's clear. Not before.", "Dispatch, we're pinned down here.");
        Mind m = minds.get(n.id);
        return switch (m == null ? 'p' : m.of) {
            case 'f' -> muttered(n, "I can still smell it.", "Tell me everybody got out.", "They were burning. They were actually burning.", "Just breathe. Just breathe.");
            case 'g' -> muttered(n, "Keep your head down. Keep your head down.", "Is it over? Did it stop?", "Please don't come this way.", "One more minute. Just one more minute.", "Was that all of them? Was that the last one?", "I should've stayed home today.");
            default -> muttered(n, "Please don't find me...", "Don't move. Don't even breathe.", "Go away. Please, just go away.", "Quiet. Quiet, quiet, quiet.", "I didn't see anything. I didn't see anything.", "Count to a hundred. Then run.");
        };
    }
    /** Something nobody's muttered in the last minute or so, or nothing at all. Six people behind six bins sharing one line is a hymn. */
    private String muttered(Npc n, String... lines) {
        muttered.values().removeIf(at -> at > g.time || g.time - at > 75);
        int from = (int) Math.floorMod(n.id + (long) (g.time / 20), (long) lines.length);
        for (int i = 0; i < lines.length; i++) { String l = lines[(from + i) % lines.length]; if (muttered.putIfAbsent(l, g.time) == null) return l; }
        return null;
    }
    private final Map<String, Double> muttered = new HashMap<>();
    /** Hurt and no idea who by. If they're on fire, they know bloody well what by. */
    public String hurtBySomething(Npc n) {
        return n.burnSince >= 0 ? line(n, "Get it off! Get it off me!", "I'm burning! Help me!", "Put it out! Put it out!") : "Someone's shooting! Help!";
    }
    private void of(Npc n, char what) { Mind m = minds.get(n.id); if (m != null) m.of = what; }

    /** Somebody's on fire. The people who can see it are scared, and the ones who keep their heads shout something useful. */
    public void alight(Actor who) {
        int shouted = 0;
        for (Npc n : g.npcs) {
            float d = n.distTo(who);
            if (n == who || !n.alive || !n.loaded || n.asleep() || d > 22 || !g.vox.sight(n.x, n.eyeY(), n.z, who.x, who.chestY(), who.z)) continue;
            if (!feel(n, who.id * 31 + 9, Impact.MEDIUM_HIGH, d, 1) || n.fightTarget != 0 || n.restraint != 0 || n.ragdoll != 0) continue;
            of(n, 'f');
            n.wantYaw = (float) Math.atan2(-(who.x - n.x), -(who.z - n.z));
            Choice c = choose(n);
            if (c == Choice.RUN && !n.combatant() && n.role != Npc.Role.MEDIC && n.duty == null && n.companionOf == 0 && n.fearOf == 0 && !g.law.inCustody(n) && g.interact.of(n) == null) {
                n.fearOf = n.id; n.fearX = who.x; n.fearZ = who.z; n.fearSeenAt = g.time; n.hideSet = false; n.nextThink = 0; ran++;
            }
            if (shouted++ < 3) say(n, c == Choice.RUN ? line(n, "Oh God, they're on fire!", "Somebody help them! Somebody!", "No, no, no, no!", "I can't watch this!", "They're burning! Do something!") : line(n, "Drop! Drop and roll!", "Get on the ground! Roll!", "Put it out! Smother it!", "Don't run! You'll make it worse!", "Water! Has anybody got water?"));
        }
    }

    public void update() {
        if (g.time < nextTick) return;
        float dt = (float) Math.min(1, g.time - last);
        last = g.time; nextTick = g.time + .25;
        // shot, stabbed or thumped: as close as it gets
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.cs.lastAttacker != 0 && g.time - n.cs.lastHurt < .5) feel(n, n.cs.lastAttacker, Impact.HIGH, 0, 1);
        for (var it = minds.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Mind m = e.getValue();
            if (!(g.actor(e.getKey()) instanceof Npc n) || !n.alive) { it.remove(); continue; }
            if (g.time - m.fearAt > FEAR_QUIET) m.fear = Math.max(0, m.fear - FEAR_DECAY * dt);
            if (g.time - m.startleAt > STARTLE_QUIET) m.startle = Math.max(0, m.startle - STARTLE_DECAY * dt);
            if (g.time - m.stressAt > STRESS_QUIET) m.stress = Math.max(0, m.stress - STRESS_DECAY * dt);
            if (m.fear >= RECOVERED) m.calmSince = -1; else if (m.calmSince < 0) m.calmSince = g.time;
            m.felt.values().removeIf(at -> g.time - at > EPISODE);
            if (m.fear <= 0 && m.startle <= 0 && m.stress <= 0 && m.felt.isEmpty()) it.remove();
        }
    }

    private void say(Npc n, String line) { if (n.speech == null && !g.city.ems.onCrew(n) && fresh(line)) g.ai.say(n, line); }
    /** Four people yelling the exact same words is a choir. Whoever's second keeps their mouth shut. */
    private boolean fresh(String line) {
        said.values().removeIf(at -> g.time - at > 12);
        return said.putIfAbsent(line, g.time) == null;
    }
    private final Map<String, Double> said = new HashMap<>();
    private static String line(Npc n, String... lines) { return lines[(int) Math.floorMod(n.id / 3, (long) lines.length)]; }
    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
}
