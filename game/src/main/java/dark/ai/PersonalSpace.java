package dark.ai;

import java.util.HashMap;
import java.util.Map;
import dark.City;
import dark.social.Temperament;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.ai.Brain;
import rpg.ai.Duty;
import rpg.ai.Npc;

/**
 * Standing on top of a stranger. For a second or two it's a crowded pavement; after that they edge away, then they tell
 * you to back off, then they've had enough and walk. Say hello and it buys a little patience, mouth off and it burns it.
 */
public final class PersonalSpace {
    public enum Stage { FINE, UNCOMFORTABLE, ANNOYED, FED_UP }

    static final class Encounter {
        float irritation, anger, close;
        double nearAt = -99, angerAt = -99, spokeAt = -99;
        Stage stage = Stage.FINE;
    }

    /** How close is too close (m), how long it's let slide (s), and how fast it grates after that (per second). */
    static final float NEAR = 1.2f, GRACE = 2, GRATES = .08f;
    static final float DECAY = .033f, ANGER_DECAY = .10f;
    /** Irritation only drops a stage once it's this far under the line it crossed. */
    static final float SLACK = .10f;

    private final Rpg g;
    private final City city;
    private final Map<Long, Encounter> met = new HashMap<>();
    private double nextTick, last;
    /** Totals for the checks: edged off, told off, walked away, squared up. */
    public int edged, warned, left, squared;

    public PersonalSpace(Rpg g, City city) { this.g = g; this.city = city; }

    /** A save was loaded: clean slate. */
    public void forget() { met.clear(); nextTick = last = 0; }

    public float irritation(Npc n) { Encounter e = met.get(n.id); return e == null ? 0 : e.irritation; }

    /** Words change it: an insult adds, a greeting or an apology takes some off. */
    public void said(Npc n, float irritation, float anger) {
        Encounter e = met.get(n.id);
        if (e == null) { if (irritation <= 0 && anger <= 0) return; met.put(n.id, e = new Encounter()); }
        e.irritation = clamp(e.irritation + irritation); e.anger = clamp(e.anger + anger);
        if (irritation > 0) e.nearAt = g.time;
        if (anger > 0) e.angerAt = g.time;
    }

    /** The stage irritation puts them at, given the one they're in. */
    static Stage stageFor(float irritation, Stage now) {
        float[] line = {0, .25f, .50f, .75f};
        for (int i = 3; i > 0; i--) if (irritation >= line[i] - (now.ordinal() >= i ? SLACK : 0)) return Stage.values()[i];
        return Stage.FINE;
    }

    public void update() {
        if (g.time < nextTick) return;
        float dt = (float) Math.min(1, g.time - last);
        last = g.time; nextTick = g.time + .2;
        var p = g.player;
        for (Npc n : g.npcs) {
            boolean near = n.loaded && n.alive && Math.abs(n.y - p.y) < 1.5f && n.distTo(p) < NEAR && minds(n) && !g.notarget()
                    && g.vox.sight(n.x, n.eyeY(), n.z, p.x, p.chestY(), p.z);   // breathing down their neck counts, they don't need to be facing it
            Encounter e = met.get(n.id);
            if (!near) { if (e != null) e.close = 0; continue; }
            if (e == null) met.put(n.id, e = new Encounter());
            e.close += dt;
            if (e.close <= GRACE) continue;
            e.nearAt = g.time;
            e.irritation = clamp(e.irritation + GRATES * dt * tolerance(n));
        }
        for (var it = met.entrySet().iterator(); it.hasNext(); ) {
            var row = it.next();
            Encounter e = row.getValue();
            if (!(g.actor(row.getKey()) instanceof Npc n) || !n.alive) { it.remove(); continue; }
            if (g.time - e.nearAt > 6) e.irritation = Math.max(0, e.irritation - DECAY * dt);
            if (g.time - e.angerAt > 2) e.anger = Math.max(0, e.anger - ANGER_DECAY * dt);
            Stage now = stageFor(e.irritation, e.stage);
            if (now.ordinal() > e.stage.ordinal() && minds(n) && n.distTo(p) < 3) { if (g.time - e.spokeAt >= 2) { e.stage = now; e.spokeAt = g.time; react(n, e); } }
            else if (now.ordinal() < e.stage.ordinal()) e.stage = now;
            if (e.irritation <= 0 && e.anger <= 0 && e.close <= 0) it.remove();
        }
    }

    /** He got tired of you standin' there and walked off in the middle of sellin' to you. That's the job, man. */
    private boolean haggling(Npc n) { var d = g.ui == null ? null : g.ui.open(); return d != null && d.haggle != null && d.npc == n.id; }
    /** Anybody it would bother: not someone serving, talking to, patching up, fighting or sleeping next to the player. */
    private boolean minds(Npc n) {
        return n.companionOf == 0 && city.life.quarrels.of(n) == null && n.duty == null && n.hunt == null && n.fightTarget == 0 && n.fearOf == 0 && n.ragdoll == 0 && n.restraint == 0
                && n.seatFurniture == 0 && n.working == null && !n.asleep() && !n.soldier && n != city.klasp.locked && !haggling(n) && g.interact.of(n) == null && !g.law.inCustody(n)
                && !city.ems.out(n) && !city.relations.partner(n.id) && city.relations.of(n.id, city.me) < .45f && n.goal != Brain.Goal.FIGHT && n.goal != Brain.Goal.FLEE && n.goal != Brain.Goal.HIDE
                && !(n.routine != null && n.routine.onShift(g.state.hourOfDay()) && n.role == Npc.Role.MERCHANT);
    }

    /** How quickly it gets to them: their temper, and what they already think of whoever's doing it. */
    private float tolerance(Npc n) {
        float base = dark.social.Ways.of(n).touchy();
        return Math.max(.5f, Math.min(1.5f, base - .4f * city.relations.of(n.id, city.me) + .2f * ((float) g.roll(n.id, 733) - .5f)));
    }

    private void react(Npc n, Encounter e) {
        Temperament t = Temperament.of(n);
        boolean soft = t.flee >= .5f, hard = t.fight >= .5f || t == Temperament.DEFIANT;
        n.wantYaw = (float) Math.atan2(-(g.player.x - n.x), -(g.player.z - n.z));
        switch (e.stage) {
            case UNCOMFORTABLE -> {
                edged++;
                if (!hard) step(n, 1.6f, false);
                say(n, dark.social.Ways.line(n, "close", soft ? line(n, "Um. Hi?", "Sorry. Excuse me.", "Oh. You're, uh, right there.") : hard ? line(n, "What?", "You want something?", "Can I help you?") : line(n, "You need something?", "Little close there.", "Everything okay?")));
            }
            case ANNOYED -> {
                warned++;
                n.reply = Npc.Reply.STOP; n.replyAt = g.time;
                say(n, n.watch() ? line(n, "Step back, please.", "Give me some room.", "That's close enough.")
                        : soft ? line(n, "Could you please move back?", "I don't know you. Please stop.", "You're making me nervous.") : hard ? line(n, "Back the hell up.", "Get out of my face.", "You got three seconds to move.")
                        : line(n, "Do you mind? Back up.", "Personal space. Heard of it?", "Seriously, give me some room."));
            }
            case FED_UP -> {
                if (hard && e.anger >= .45f && !n.watch()) { squared++; say(n, line(n, "That's it!", "I warned you!", "Alright, you asked for it.")); g.ai.provoked(n, g.player); return; }
                left++;
                step(n, n.watch() ? 2 : 14, soft);
                say(n, n.watch() ? line(n, "Last time. Move along.", "Back away. Now.") : soft ? line(n, "Leave me alone!", "I'm going. Please don't follow me.") : line(n, "Forget it. I'm leaving.", "What is wrong with you?", "Freak."));
            }
            default -> { }
        }
    }

    /** Away from the player, whichever way's clear. */
    private void step(Npc n, float far, boolean run) {
        if (city.smart.counters.queued(n) && n.distTo(g.player) > .55) return;   // Chris: he can bitch about it all he wants. He ain't losing his spot
        double away = Math.atan2(n.z - g.player.z, n.x - g.player.x);
        for (int k = 0; k < 9; k++) {
            double a = away + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.PI / 7;
            float x = n.x + (float) Math.cos(a) * far, z = n.z + (float) Math.sin(a) * far;
            if (!DevCity.inCity(x, z) || !g.vox.navigation.validPoint(x, n.y, z, d -> !d.locked)) continue;
            if (far < 3 && !g.vox.navigation.validLeg(n.x, n.y, n.z, x, n.y, z, d -> false)) continue;
            n.duty = new Duty(Duty.Kind.MOVE_ASIDE, 0, x, z, far < 3 ? (float) Math.atan2(-(g.player.x - x), -(g.player.z - z)) : Float.NaN, run, g.time + (far < 3 ? 3 : 14), "getting away from someone stood too close");
            n.nextThink = 0;
            return;
        }
    }

    private void say(Npc n, String line) { if (n.speech == null) g.ai.say(n, line); }
    private static String line(Npc n, String... lines) { return lines[(int) Math.floorMod(n.id / 3, (long) lines.length)]; }
    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
}
