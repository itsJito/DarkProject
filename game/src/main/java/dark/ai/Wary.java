package dark.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import dark.City;
import dark.social.Temperament;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Brain;
import rpg.ai.Duty;
import rpg.ai.Memory;
import rpg.ai.Npc;

/**
 * What people think of one particular person. Somebody's been behind them for three corners. Somebody's creeping round a
 * parked van. Somebody hit their mate last night and is now stood at the bar like nothing happened. They look, then they
 * say something or get some distance, then they fetch a cop. All of it off what they've seen themselves: nobody's psychic.
 */
public final class Wary {
    /** One shady thing seen, how fast it fades, and how long before it starts to (s). */
    static final float SHADY = .15f, SHADY_DECAY = .01f; static final double SHADY_QUIET = 25;
    /** One wrong done, and the same. The player gets remembered a bit longer. */
    static final float WRONGED = .30f, WRONG_DECAY = .004f, WRONG_DECAY_PLAYER = .003f; static final double WRONG_QUIET = 120, WRONG_QUIET_PLAYER = 180;
    /** The same shady thing counts again after this long (s). */
    static final double AGAIN = 8;
    /** How long somebody's behind you before it stops being a coincidence (s), and how many corners. */
    static final double TAILED = 15; static final int CORNERS = 2;
    static final float TAIL_NEAR = 1.5f, TAIL_FAR = 14;

    /** What they do about it. */
    public enum Move { NOTHING, LOOK, ASK, LEAVE, REPORT }

    /** One person's opinion of one other. */
    static final class View {
        float suspicion, grievance;
        double shadyAt = -999, wrongAt = -999, wrongSince = -999, spokeAt = -999;
        /** Why: tail, creep or blood; hurt, robbed or friend. */
        String shady = "", wrong = "";
        final Map<String, Double> counted = new HashMap<>();
        double tailed; int corners; float heading = Float.NaN;
        Move did = Move.NOTHING; boolean gloated;
        boolean empty() { return suspicion <= 0 && grievance <= 0 && tailed <= 0; }
    }

    private final Rpg g; private final City city;
    private final Map<Long, Map<Long, View>> views = new HashMap<>();
    private final Map<Long, Set<String>> known = new HashMap<>();
    private final Set<String> wrongs = new HashSet<>();
    private final Map<String, Double> said = new HashMap<>();
    /** Officers walking over to have a word: who about, and who asked. */
    private final Map<Long, long[]> asked = new HashMap<>();
    /** Where everybody was last time, and which way they've gone since: {x, z, vx, vz}. */
    private final Map<Long, float[]> gait = new HashMap<>();
    private static final float[] STILL = new float[4];
    private double nextTick, last; private int day = -1;
    /** For the checks. */
    public int looked, asks, avoided, reported, words, confronted, gloats, stared;

    Wary(Rpg g, City city) { this.g = g; this.city = city; }

    /** A save was loaded: nobody's looking at anybody funny yet. */
    public void forget() { views.clear(); known.clear(); wrongs.clear(); said.clear(); asked.clear(); gait.clear(); nextTick = last = 0; day = -1; }

    public float suspicion(Npc n, long of) { View v = view(n.id, of); return v == null ? 0 : v.suspicion; }
    public float grievance(Npc n, long of) { View v = view(n.id, of); return v == null ? 0 : v.grievance; }
    private View view(long n, long of) { var m = views.get(n); return m == null ? null : m.get(of); }
    private View viewFor(long n, long of) { return views.computeIfAbsent(n, k -> new HashMap<>()).computeIfAbsent(of, k -> new View()); }

    /** For the checks: why somebody is or isn't paying attention. */
    public String describe(Npc n, Actor a) {
        View v = view(n.id, a.id); float[] us = gait.getOrDefault(n.id, STILL), them = gait.getOrDefault(a.id, STILL);
        return String.format("free %s (goal %s, duty %s, chat %s, shaken %s), trusted %s, sees %s, %.1f m, speeds %.1f/%.1f, tailed %.0f s, corners %d, ignored %s", free(n), n.goal, n.duty == null ? "-" : n.duty.why, g.interact.of(n) != null, city.life.motives.shaken(n),
                trusted(n, a), g.ai.canSee(n, a), n.distTo(a), Math.hypot(us[2], us[3]), Math.hypot(them[2], them[3]), v == null ? 0 : v.tailed, v == null ? 0 : v.corners, g.notarget());
    }

    /** How far it's gone, against how scared they are and what sort of person they are. */
    static Move move(float suspicion, float fear, float fight, float flee) {
        if (suspicion < SHADY - .01f) return Move.NOTHING;
        if (suspicion >= .45f - .01f) return Move.REPORT;
        if (suspicion < .30f - .01f) return Move.LOOK;
        return .20f + .30f * fight - .55f * fear > .10f + .30f * flee + .65f * fear ? Move.ASK : Move.LEAVE;
    }
    static float fade(float value, float rate, double quiet, double since, float dt) { return since <= quiet ? value : Math.max(0, value - rate * dt); }

    public void update() {
        if (g.time < nextTick) return;
        float dt = (float) Math.min(1, g.time - last);
        last = g.time; nextTick = g.time + .5;
        int today = (int) (g.state.minutes / 1440);
        if (today != day) { day = today; known.clear(); }
        List<Actor> about = new ArrayList<>();
        if (g.player.alive && !g.notarget()) about.add(g.player);
        List<Actor> sights = new ArrayList<>();
        for (Npc n : g.npcs) if (n.alive && n.loaded) { about.add(n); if (sight(n) != null) sights.add(n); }
        for (Actor a : about) {
            float[] was = gait.get(a.id);
            gait.put(a.id, was == null || dt <= 0 ? new float[]{a.x, a.z, 0, 0} : new float[]{a.x, a.z, (a.x - was[0]) / dt, (a.z - was[1]) / dt});
        }
        if (gait.size() > about.size() + 200) gait.clear();
        for (var t : city.k9.teams) if (t.dog != null && t.dog.alive) sights.add(t.dog);
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.asleep()) continue;
            wrongs(n);
            if (!free(n)) continue;
            for (Actor a : about) if (a != n && Math.abs(a.y - n.y) < 3) {
                float d = n.distTo(a);
                if (d > 20) { View v = view(n.id, a.id); if (v != null) { v.tailed = 0; v.corners = 0; } continue; }
                watch(n, a, d, dt);
                grudge(n, a, d);
            }
            curious(n, sights);
        }
        complaints();
        for (var it = views.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (!(g.actor(e.getKey()) instanceof Npc n) || !n.alive) { it.remove(); continue; }
            e.getValue().entrySet().removeIf(o -> {
                View v = o.getValue();
                boolean me = o.getKey() == g.player.id;
                v.suspicion = fade(v.suspicion, SHADY_DECAY, SHADY_QUIET, g.time - v.shadyAt, dt);
                v.grievance = fade(v.grievance, me ? WRONG_DECAY_PLAYER : WRONG_DECAY, me ? WRONG_QUIET_PLAYER : WRONG_QUIET, g.time - v.wrongAt, dt);
                if (v.suspicion < SHADY * .5f) v.did = Move.NOTHING;
                return g.actor(o.getKey()) == null || v.empty();
            });
            if (e.getValue().isEmpty()) it.remove();
        }
        said.values().removeIf(at -> g.time - at > 60);
    }

    /** Nothing better to do than notice people: not working a scene, scrapping, hiding, or halfway through a chat. */
    private boolean free(Npc n) {
        return !n.watch() && !n.soldier && !n.combatant() && n.role != Npc.Role.MEDIC && n.companionOf == 0 && n.duty == null && n.hunt == null && n.fightTarget == 0 && n.fearOf == 0
                && n.ragdoll == 0 && n.restraint == 0 && n != city.klasp.locked && g.interact.of(n) == null && !g.law.inCustody(n) && !city.ems.onCrew(n)
                && n.goal != Brain.Goal.FIGHT && n.goal != Brain.Goal.FLEE && n.goal != Brain.Goal.HIDE && !city.life.motives.shaken(n);
    }
    private boolean down(Actor a) { return a instanceof Npc o && city.recovery.isDowned(o); }
    /** Somebody they know, or somebody whose job is to be hanging about. */
    private boolean trusted(Npc n, Actor a) {
        if (city.relations.dealtWith(n.id, a.id) && city.relations.of(n.id, a.id) >= .1f) return true;
        if (!(a instanceof Npc o)) return city.relations.partner(n.id);
        return o.watch() || o.soldier || city.ems.onCrew(o) || o.companionOf == n.id || o.duty != null || o.fearOf != 0 || g.law.inCustody(o)
                || o.routine != null && n.routine != null && o.routine.home != null && o.routine.home == n.routine.home;
    }

    private void watch(Npc n, Actor a, float d, float dt) {
        if (g.law.inCustody(a) || a.ragdoll != 0 || down(a) || trusted(n, a)) return;
        boolean seen = g.ai.canSee(n, a);
        if (seen && d < 16 && a.sneaking) shady(n, a, "creep");
        // blood on somebody who isn't the one bleeding
        if (seen && d < 10 && a.bloodied >= .15f && a.hp > a.maxHp() * .7f && !g.ai.bloodExplained(n, a)) shady(n, a, "blood");
        float[] us = gait.getOrDefault(n.id, STILL), them = gait.getOrDefault(a.id, STILL);
        float speed = (float) Math.hypot(us[2], us[3]), theirs = (float) Math.hypot(them[2], them[3]);
        View v = view(n.id, a.id);
        boolean behind = speed > .6f && theirs > .4f && d > TAIL_NEAR && d < TAIL_FAR
                && ((a.x - n.x) * us[2] + (a.z - n.z) * us[3]) / (speed * d) < .5f
                && (us[2] * them[2] + us[3] * them[3]) / (speed * theirs) > 0
                && (d < 9 && !a.sneaking || seen) && g.vox.sight(n.x, n.eyeY(), n.z, a.x, a.chestY(), a.z);   // footsteps, a glance back, a shop window
        if (behind) {
            if (v == null) v = viewFor(n.id, a.id);
            float h = (float) Math.atan2(us[3], us[2]);
            if (Float.isNaN(v.heading)) v.heading = h;
            else if (Math.cos(h - v.heading) < .57f) { v.corners++; v.heading = h; }
            v.tailed += dt;
            // two residents going the same way to the same diner is a Tuesday, so they need another corner
            // half a minute on your heels in a dead straight line will do it as well, from somebody who doesn't live here
            if (v.tailed > TAILED && v.corners >= (a == g.player ? CORNERS : CORNERS + 1) || a == g.player && v.tailed > TAILED * 2) shady(n, a, "tail");
        } else if (v != null && v.tailed > 0) { v.tailed = Math.max(0, v.tailed - dt * .5); if (v.tailed == 0) { v.corners = 0; v.heading = Float.NaN; } }
        if (v != null && v.suspicion > 0) react(n, a, v, d);
    }
    private void shady(Npc n, Actor a, String what) {
        View v = viewFor(n.id, a.id);
        Double before = v.counted.get(what);
        if (before != null && g.time - before < AGAIN) return;
        v.counted.put(what, g.time);
        v.suspicion = Math.min(1, v.suspicion + SHADY); v.shadyAt = g.time; v.shady = what;
    }

    private void react(Npc n, Actor a, View v, float d) {
        Temperament t = Temperament.of(n);
        Move m = move(v.suspicion, city.life.motives.fear(n), t.fight, t.flee);
        if (m.ordinal() <= v.did.ordinal() || g.time - v.spokeAt < 3) return;
        v.spokeAt = g.time; v.did = m;
        n.wantYaw = (float) Math.atan2(-(a.x - n.x), -(a.z - n.z));
        switch (m) {
            case LOOK -> {
                looked++;
                if ((n.id & 1) == 0) say(n, a, v.shady, switch (v.shady) {
                    case "tail" -> line(n, "Huh.", "Is that guy...? Nah.", "Keep walking. Just keep walking.");
                    case "blood" -> line(n, "Is that... ketchup?", "What happened to them?", "That's a hell of a stain.");
                    default -> line(n, "What's that one doing?", "Weird place to crouch.", "Okay. That's odd.");
                });
            }
            case ASK -> {
                asks++;
                say(n, a, v.shady, switch (v.shady) {
                    case "tail" -> line(n, "You following me?", "That's three corners. You lost, or what?", "Hey. Go walk behind somebody else.");
                    case "blood" -> line(n, "Whose blood is that?", "You want to tell me what that is on your shirt?", "Hey. You hurt somebody?");
                    default -> line(n, "I can see you, you know.", "What are you sneaking around for?", "You lose something down there?");
                });
            }
            case LEAVE -> {
                avoided++;
                step(n, a, 14, "getting away from somebody they don't like the look of");
                say(n, a, v.shady, switch (v.shady) {
                    case "tail" -> line(n, "They're still there. They're still there.", "Okay, other side of the street.", "Please just be going the same way.");
                    case "blood" -> line(n, "That's blood. Nope.", "I'm not asking. I'm not asking.", "Don't look at them. Just go.");
                    default -> line(n, "I don't like this.", "Not today, creep.", "I'm going the other way.");
                });
            }
            case REPORT -> {
                Npc cop = officer(n);
                if (cop == null) {   // nobody to tell, so it's down to their legs
                    avoided++;
                    step(n, a, 22, "getting away from somebody they don't like the look of");
                    say(n, tight(n) ? line(n, "Back up off me.", "Leave me alone! I mean it!") : line(n, "Where's a cop when you need one?", "Leave me alone! I mean it!", "Somebody's going to call the police on you!"));
                    return;
                }
                reported++;
                say(n, switch (v.shady) {
                    case "tail" -> line(n, "Officer! That one's been following me!", "Excuse me, officer? They won't stop following me.");
                    case "blood" -> line(n, "Officer! Look at them, they're covered in blood!", "Hey! Over here! There's blood all over that one!");
                    default -> line(n, "Officer? There's somebody creeping around over there.", "Hey, officer. That one's up to something.");
                });
                asked.put(cop.id, new long[]{a.id, n.id, v.shady.equals("tail") ? 0 : v.shady.equals("blood") ? 1 : 2});
                cop.duty = new Duty(Duty.Kind.EVENT, 0, a.x, a.z, Float.NaN, false, g.time + 25, "checking on a complaint");
                cop.duty.target = a.id; cop.duty.within = 2.4f; cop.nextThink = 0;
            }
            default -> { }
        }
    }
    private boolean tight(Npc n) { return g.city != null && g.city.roles.tight(n.id); }
    /** Close enough to shout to, in plain view, and not already up to their neck in something. */
    private Npc officer(Npc n) {
        if (tight(n)) return null;
        Npc best = null;
        for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && !o.asleep() && o.duty == null && o.hunt == null && o.fightTarget == 0 && o.ragdoll == 0 && !g.law.inCustody(o) && !asked.containsKey(o.id)
                && o.distTo(n) < 30 && (best == null || o.distTo(n) < best.distTo(n)) && g.vox.sight(n.x, n.eyeY(), n.z, o.x, o.eyeY(), o.z)) best = o;
        return best;
    }
    /** The officer gets there and has the word they were asked to have. */
    private void complaints() {
        for (var it = asked.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            long[] job = e.getValue();
            if (!(g.actor(e.getKey()) instanceof Npc cop) || cop.duty == null || !"checking on a complaint".equals(cop.duty.why) || !(g.actor(job[0]) instanceof Actor a) || !a.alive) { it.remove(); continue; }
            if (cop.distTo(a) > 3.5f || !g.ai.canSee(cop, a)) {
                if (Math.hypot(cop.duty.x - a.x, cop.duty.z - a.z) > 2 && g.ai.canSee(cop, a)) { cop.duty.x = a.x; cop.duty.z = a.z; cop.duty.arrivedAt = -1; cop.nextThink = 0; }
                continue;
            }
            words++;
            cop.speechUntil = g.time - 1;
            g.ai.say(cop, job[2] == 0 ? line(cop, "Somebody says you're following them. Go another way.", "Give people some space. Find another street.")
                    : job[2] == 1 ? line(cop, "Hold on. Want to explain the blood?", "Stop there a second. Is that your blood?")
                    : line(cop, "What are we doing down there? Up you get. Move along.", "You're making people nervous. Move along."));
            cop.duty = null; cop.nextThink = 0;
            View v = view(job[1], job[0]);
            if (v != null) { v.suspicion = SHADY * .4f; v.tailed = 0; v.corners = 0; v.did = Move.NOTHING; }
            if (a instanceof Npc o && free(o)) step(o, cop, 12, "told to move along");
            it.remove();
        }
    }

    /** Fresh memories of somebody doing them, or somebody they care about, a wrong. */
    private void wrongs(Npc n) {
        for (Memory m : n.memories) {
            if (!m.crime() || m.subject == 0 || m.subject == n.id || m.settled || g.state.minutes - m.minutes > 60 || m.confidence < .45f) continue;
            boolean mine = m.victim == n.id, friend = !mine && m.victim != 0 && city.relations.of(n.id, m.victim) >= .45f;
            if (!mine && !friend || !wrongs.add(n.id + ":" + m.eventId + ":" + m.kind + ":" + m.subject)) continue;
            View v = viewFor(n.id, m.subject);
            if (v.grievance <= 0) v.wrongSince = g.time;
            v.grievance = Math.min(1, v.grievance + WRONGED); v.wrongAt = g.time;
            v.wrong = friend ? "friend" : m.kind.contains("THEFT") || m.kind.contains("ROB") ? "robbed" : "hurt";
            v.gloated = false;
        }
        if (wrongs.size() > 4000) wrongs.clear();
    }
    /** The one who did it is right there. */
    private void grudge(Npc n, Actor a, float d) {
        View v = view(n.id, a.id);
        if (v == null || v.grievance < .15f || d > 10 || g.time - v.wrongSince < 20 || g.time - v.spokeAt < 20 || down(a) || !g.ai.canSee(n, a)) return;
        v.spokeAt = g.time;
        n.wantYaw = (float) Math.atan2(-(a.x - n.x), -(a.z - n.z));
        if (g.law.inCustody(a) || a instanceof Npc o && o.restraint != 0) {
            if (v.gloated) return;
            v.gloated = true; gloats++;
            say(n, v.wrong.equals("friend") ? line(n, "That's for my friend, you piece of trash.", "I hope they never let you out.") : v.wrong.equals("robbed") ? line(n, "Not so quick now, are you?", "Where's my stuff? Ask them where my stuff is!")
                    : line(n, "That's them. That's the one who hurt me.", "Yeah. Not so tough now.", "Lock them up. Please."));
            return;
        }
        Temperament t = Temperament.of(n);
        boolean armed = a.main() != null && !a.sheathed;
        if (t.fight >= .5f && !armed && city.life.motives.fear(n) < .3f) {
            confronted++;
            say(n, v.wrong.equals("friend") ? line(n, "You. I know what you did to them.", "You've got some nerve coming around here.") : v.wrong.equals("robbed") ? line(n, "You! Give me back what you took!", "Thief! You think I forgot your face?")
                    : line(n, "You think I forgot?", "You. You want to try that again?", "Look who it is."));
            if (v.grievance >= .55f) g.ai.provoked(n, a);
            return;
        }
        avoided++;
        step(n, a, 16, "keeping away from somebody who did them wrong");
        say(n, v.wrong.equals("friend") ? line(n, "That's the one who did it. Oh God.", "They're here. They're just walking around.") : v.wrong.equals("robbed") ? line(n, "That's the one who robbed me.", "Not again. Take the long way.")
                : line(n, "That's them. Don't look. Don't look.", "No. Not them. Not again.", "They're just walking around like nothing happened."));
    }

    /** Things you don't see every day. */
    private String sight(Npc n) {
        if (city.ems.out(n)) return "crew";
        return switch (dark.law.Command.force(g, n)) { case MILITARY -> "soldier"; case SWAT -> "swat"; case null, default -> null; };
    }
    private void curious(Npc n, List<Actor> sights) {
        for (Actor a : sights) {
            if (a == n || n.distTo(a) > 18 || !g.vox.sight(n.x, n.eyeY(), n.z, a.x, a.chestY(), a.z)) continue;
            String what = a instanceof Npc o ? sight(o) : "dog";
            if (what == null || !known.computeIfAbsent(n.id, k -> new HashSet<>()).add(what)) continue;
            stared++;
            n.wantYaw = (float) Math.atan2(-(a.x - n.x), -(a.z - n.z));
            if (Math.floorMod(n.id, 3L) != 0) return;   // most people just look
            say(n, switch (what) {
                case "soldier" -> line(n, "Since when do we have soldiers?", "That's the army. That's the actual army.", "How bad does it have to get for them to show up?");
                case "swat" -> line(n, "Whoa. Who are they here for?", "That's a lot of armor for this street.", "Somebody's having a bad day.");
                case "crew" -> line(n, "Hope they're okay, whoever it is.", "Ambulance people. That's never good.", "Let them through. Let them through.");
                default -> line(n, "Look at the size of that dog.", "Good dog. Nice dog. Stay over there.", "Who's that dog looking for?");
            });
            return;
        }
    }

    /** Away from them, whichever way's open. */
    private void step(Npc n, Actor from, float far, String why) {
        double away = Math.atan2(n.z - from.z, n.x - from.x);
        for (int k = 0; k < 9; k++) {
            double a = away + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.PI / 7;
            float x = n.x + (float) Math.cos(a) * far, z = n.z + (float) Math.sin(a) * far;
            if (!DevCity.inCity(x, z) || !g.vox.navigation.validPoint(x, n.y, z, d -> !d.locked)) continue;
            n.duty = new Duty(Duty.Kind.MOVE_ASIDE, 0, x, z, Float.NaN, true, g.time + 14, why);
            n.nextThink = 0;
            return;
        }
    }
    /** David, yours go first here too. The old ones are for when your book comes up empty. */
    private void say(Npc n, Actor a, String shady, String old) {
        String l = n.speech != null ? null : city.banter.line(shady.equals("tail") ? "react.follow" : shady.equals("blood") ? "react.blood" : "react.crouch", n, a, false); say(n, l == null ? old : l);
    }
    private void say(Npc n, String l) { if (n.speech == null && !(said.getOrDefault(l, -99.0) > g.time - 40)) { said.put(l, g.time); g.ai.say(n, l); } }
    private static String line(Npc n, String... lines) { return lines[(int) Math.floorMod(n.id / 3, (long) lines.length)]; }
}
