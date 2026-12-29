package dark.ai;

import dark.City;
import dark.social.Temperament;
import dark.social.Ways;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.AiSystem;
import rpg.ai.Brain;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.render.Faces;

/**
 * Simon: two people, one stupid reason, and a whole street that suddenly has nowhere to be. Nobody picks who or when.
 * The bump, the grudge, the rent and whatever's in their blood do that.
 */
public final class Quarrels {
    /** What set it off. Every one of these has to have really happened, or they sound like lunatics. */
    public enum Why { BUMP, BLOOD, HIGH, TALK, RENT, THEFT, BREAK_IN }
    public enum Step { WORDS, BLOWS, OVER }
    /** How it ended. */
    public enum End { MADE_UP, WALKED, BACKED_DOWN, QUIT, KNOCKED_OUT, BROKEN_UP, POLICE, PLAYER, SPLIT }

    public static final class Row {
        public final Npc a, b; public final Why why; public final double since;
        public Step step = Step.WORDS; public End end;
        public float heatA, heatB; public int turns;
        /** Whoever's trying to stop it, whoever's piled in, whoever's had enough. */
        public Npc calmer, joined, backed, quit; double joinedAt;
        public Npc shoved;
        /** Simon: what he came over to say, when there's a history behind it. */
        public String open;
        double next, blowsAt, shoveAt = -1, calmAt = -1, calmNext, nosy = -1; float hpA, hpB; int butts; boolean looked, helped; double saidStop;
        Row(Npc a, Npc b, Why why, double now) { this.a = a; this.b = b; this.why = why; since = now; next = now + .5; }
        boolean has(Actor n) { return n == a || n == b; }
        Npc other(Npc n) { return n == a ? b : a; }
        float heat(Npc n) { return n == a ? heatA : heatB; }
        void heat(Npc n, float d) { if (n == a) heatA = Math.clamp(heatA + d, 0, 1.2f); else heatB = Math.clamp(heatB + d, 0, 1.2f); }
        public float hottest() { return Math.max(heatA, heatB); }
        public float x() { return (a.x + b.x) / 2; }
        public float z() { return (a.z + b.z) / 2; }
    }

    /** Swings when it boils over, past this. */
    static final float SWINGS = .35f;
    /** Two rows on one street is a riot. This far apart, and a breather after (m, s). */
    static final float APART = 45; static final double BREATHER = 75;

    private final Rpg g; private final City city;
    public final List<Row> rows = new ArrayList<>();
    private final Map<Long, Double> asked = new HashMap<>(), settled = new HashMap<>(), sorry = new HashMap<>();
    private double nextScan, quietTill; private float quietX, quietZ;
    /** Totals for the checks. */
    public int started, blows, bumps; public final Map<End, Integer> ends = new HashMap<>();
    public static boolean trace;

    public Quarrels(Rpg g, City city) { this.g = g; this.city = city; }
    /** A save was loaded: what they think of each other is in there, the shouting isn't. */
    public void forget() { rows.clear(); spats.clear(); asked.clear(); settled.clear(); sorry.clear(); nextScan = quietTill = 0; }

    public Row of(Actor n) { for (Row r : rows) if (r.has(n) || r.calmer == n || r.joined == n) return r; return null; }
    /** Mouths or fists, it's theirs. */
    public boolean arguing(Npc n, Actor o) { Row r = of(n); return r != null && r.step == Step.WORDS && r.has(n) && r.has(o); }
    public boolean in(Npc n) { Row r = of(n); return r != null && (r.step == Step.WORDS || r.calmer == n); }
    /** It's done between these two, so the last punch isn't a reason to start again. */
    public boolean settled(Npc n, Actor o) { Double at = settled.get(pair(n.id, o.id)); return at != null && g.time - at < 40 && n.cs.lastHurt <= at + .7; }
    private static long pair(long a, long b) { return Math.min(a, b) * 1_000_003L + Math.max(a, b); }

    // ------------------------------------------------------------------ who they are
    /** What's in them. Weed and smack put you on a bench, the rest puts you in somebody's face. The bar plugs in here. */
    public static float loose(Npc n) {
        var i = n.intoxication; if (i == null) return 0; if (i.drug == null) return .9f * i.strength;
        return switch (i.drug) { case WEED, HEROIN -> -.5f * i.strength; default -> i.strength; };
    }
    /** How short their fuse is with this one, 0 to 1. */
    float temper(Npc n, Npc o) {
        Temperament t = Temperament.of(n);
        return Math.clamp(.3f * Ways.of(n).touchy() - .1f + .4f * t.fight(n) + (t.objective == Temperament.Objective.CONFRONT ? .2f : t.objective == Temperament.Objective.DEFUSE ? -.12f : 0)
                + .35f * loose(n) + .25f * city.life.motives.stress(n) - .5f * city.relations.of(n.id, o.id), 0, 1);
    }
    /** Whether there's a punch in them at all, once it boils over. */
    float nerve(Npc n, Npc o) {
        Temperament t = Temperament.of(n);
        return t.fight(n) + (t == Temperament.DEFIANT ? .4f : 0) + .5f * loose(n) - .5f * Math.min(0, city.relations.of(n.id, o.id)) - (n.hp < .6f * n.maxHp() ? .4f : 0);
    }
    private static boolean soft(Npc n) { return Temperament.of(n).flee >= .5f; }
    private static boolean armed(Actor a) { return a.main() != null || a.off() != null; }

    /** Out and about with nothing on, nobody's crew, nobody's employee right now, and nothing in their hands. */
    public boolean free(Npc n) {
        if (!n.alive || !n.loaded || n.routine == null || n.watch() || n.companionOf != 0 || n.asleep() || n.duty != null || n.hunt != null || n.fightTarget != 0 || n.fearOf != 0 || n.ragdoll != 0 || n.reacting
                || n.restraint != 0 || n.drugAction != null || n.working != null || n.carryBody != 0 || armed(n) || n.hp < .7f * n.maxHp()) return false;
        if (n.goal != Brain.Goal.CITY && n.goal != Brain.Goal.SOCIALIZE && n.goal != Brain.Goal.IDLE && n.goal != Brain.Goal.WANDER) return false;
        if (n.role == Npc.Role.MUGGER || n.role == Npc.Role.THUG || n.role == Npc.Role.THIEF || city.roles.tight(n.id)) return false;   // that lot don't argue, they shoot
        if (n.routine.schedule != Routine.Schedule.IDLE && n.routine.onShift(g.state.hourOfDay())) return false;
        if (city.smart.counters.queued(n) || city.nightlife.out(n) && dark.life.Intoxication.loose(n) < .5f) return false;   // he's ordering, call him an idiot after
        return n != city.klasp.locked && n != city.klasp.social.talkingTo() && g.interact.of(n) == null && !city.ems.onCrew(n) && !g.law.inCustody(n) && !city.life.motives.shaken(n)
                && !city.alarm.shock.busy(n) && city.events.of(n) == null && !city.raids.keptBack(n) && of(n) == null;
    }

    // ------------------------------------------------------------------ the ones who go home together
    /** Who's with who. Nobody in this town was with anybody, so it's worked out from who lives under one roof, same answer every time. */
    private final Map<Long, Long> couples = new HashMap<>(); private int counted = -1;
    public Npc other(Npc n) {
        if (counted != g.npcs.size()) {
            counted = g.npcs.size(); couples.clear(); var homes = new HashMap<String, List<Npc>>();
            for (Npc o : g.npcs) if (o.alive && o.routine != null && o.home() != null && !o.home().isBlank() && !o.soldier && !city.roles.tight(o.id) && o.routine.visitor == null) homes.computeIfAbsent(o.home(), k -> new ArrayList<>()).add(o);
            for (var l : homes.values()) { l.sort(java.util.Comparator.comparingLong(o -> o.id)); for (int i = 0; i + 1 < l.size(); i += 2) if (g.roll(l.get(i).id * 59, l.get(i + 1).id) < .6) { couples.put(l.get(i).id, l.get(i + 1).id); couples.put(l.get(i + 1).id, l.get(i).id); } }
        }
        return couples.get(n.id) instanceof Long id && g.actor(id) instanceof Npc o && o.alive ? o : null;
    }
    /** One domestic: the talking's David's, who's sorry after is mine. */
    private static final class Spat { final Npc a, b; final double since; double quiet = -1; Spat(Npc a, Npc b, double t) { this.a = a; this.b = b; since = t; } }
    private final List<Spat> spats = new ArrayList<>();
    public int spatted, kissed, stormed;
    /** How badly today's been set up for it: rent, an empty cupboard, a few drinks, or just whoever they are. */
    private double strain(Npc a, Npc b) { return .08 + (behind(a) || behind(b) ? .25 : 0) + (city.trade.larder(a) + city.trade.larder(b) == 0 ? .2 : 0) + .4 * Math.max(0, Math.max(loose(a), loose(b))) + .2 * Math.max(temper(a, b), temper(b, a)); }
    public boolean spat(Npc a, Npc b) {
        city.life.scenarios.interrupt(a); city.life.scenarios.interrupt(b); a.speechUntil = Math.min(a.speechUntil, g.time); b.speechUntil = Math.min(b.speechUntil, g.time); if (a.speech != null && a.speechUntil <= g.time) a.speech = null; if (b.speech != null && b.speechUntil <= g.time) b.speech = null;
        if (!city.banter.start(a, b, "quarrel.couple")) return false;
        spats.add(new Spat(a, b, g.time)); spatted++; if (trace) System.out.printf(java.util.Locale.ROOT, "      (couple) %.1f %s and %s are at it%n", g.time, a.name, b.name); return true;
    }
    private void spats() {
        for (var it = spats.iterator(); it.hasNext(); ) {
            Spat s = it.next(); Npc a = s.a, b = s.b; if (gone(a) || gone(b) || a.fearOf != 0 || b.fearOf != 0 || a.distTo(b) > 9) { it.remove(); continue; }
            if (city.banter.inChat(a) || a.speech != null || b.speech != null) { s.quiet = -1; continue; }
            if (s.quiet < 0) s.quiet = g.time; if (g.time - s.quiet < .8) continue; it.remove();
            // David, last word's the one who's had enough. Half the time they're holding hands by the corner anyway
            boolean ok = g.roll(a.id * 61 + b.id, (long) s.since) < .55 + .25 * (Temperament.of(b).objective == Temperament.Objective.DEFUSE ? 1 : 0) - .3 * Math.max(temper(a, b), temper(b, a));
            if (ok) { kissed++; String l = city.banter.line("quarrel.makeup", b, a, false); say(b, l == null ? "Come here. I'm sorry." : l); gesture(b, Npc.Reply.SHRUG); gesture(a, Npc.Reply.NOD); city.relations.nudge(a.id, b.id, .03f, "made up"); city.relations.nudge(b.id, a.id, .03f, "made up"); }
            else { stormed++; gesture(b, Npc.Reply.SHAKE); off(b, a); city.relations.nudge(a.id, b.id, -.05f, "a row at home"); city.relations.nudge(b.id, a.id, -.05f, "a row at home"); }
            if (trace) System.out.printf(java.util.Locale.ROOT, "      (couple) %.1f %s and %s: %s%n", g.time, a.name, b.name, ok ? "made up" : b.name + " walks off");
        }
    }
    private void off(Npc n, Npc from) {
        double away = Math.atan2(n.z - from.z, n.x - from.x);
        for (int k = 0; k < 9; k++) {
            double t = away + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.PI / 6; float x = n.x + (float) Math.cos(t) * 9, z = n.z + (float) Math.sin(t) * 9;
            if (!g.vox.navigation.validPoint(x, rpg.world.Ground.at(x, z), z, d -> !d.locked)) continue;
            n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, x, z, Float.NaN, false, g.time + 12, "walking it off"); n.nextThink = 0; return;
        }
    }

    // ------------------------------------------------------------------ how it starts
    /** Once per pair per reason in a while: people don't reroll their temper every half second. */
    private boolean due(Npc a, Npc b, Why why, double every) {
        long k = pair(a.id, b.id) * 16 + why.ordinal(); Double at = asked.get(k);
        if (at != null && g.time - at < every) return false;
        if (asked.size() > 6000) asked.clear();
        asked.put(k, g.time); return true;
    }
    private boolean crowded(float x, float z) {
        if (g.time < quietTill && Math.hypot(quietX - x, quietZ - z) < APART) return true;
        for (Row r : rows) if (Math.hypot(r.x() - x, r.z() - z) < APART) return true;
        return rows.size() >= 3;
    }
    private void scan() {
        List<Npc> l = new ArrayList<>(); for (Npc n : g.npcs) if (n.loaded && n.alive && free(n)) l.add(n);
        for (int i = 0; i < l.size(); i++) for (int j = i + 1; j < l.size(); j++) {
            Npc a = l.get(i), b = l.get(j); float d = a.distTo(b);
            if (d > 4 || Math.abs(a.y - b.y) > .8f || of(a) != null || of(b) != null) continue;
            Double done = settled.get(pair(a.id, b.id)); if (done != null && g.time - done < 240) continue;   // give it a rest, you two
            Why why = null; Npc first = a;
            float ab = city.relations.of(a.id, b.id), ba = city.relations.of(b.id, a.id);
            if (d < 3 && other(a) == b && see(a, b) && due(a, b, Why.TALK, 600)) { if (g.roll(a.id * 67 + b.id, (long) g.time) < strain(a, b) && !crowded(a.x, a.z)) { Npc x = temper(a, b) >= temper(b, a) ? a : b; spat(x, x == a ? b : a); } continue; }
            if (d < .8f && touched(a, b) && due(a, b, Why.BUMP, 30)) {
                bumps++; city.life.lost.jolt(a, b); boolean mess;
                // whoever was stood there got walked into. He's the one with the complaint
                first = Math.hypot(a.vx, a.vz) < Math.hypot(b.vx, b.vz) ? a : b;
                Npc by = first == a ? b : a; mess = city.life.lost.armful.jolt(first, by, soft(by) || temper(by, first) < .4f);
                if (g.roll(first.id * 31 + by.id, (long) (g.time * 4)) < temper(first, by) * temper(first, by) * (mess ? 1.4 : .9)) why = Why.BUMP;
                else if (g.time - sorry.getOrDefault(by.id, -99.0) > 40 && by.speech == null) {
                    sorry.put(by.id, g.time); String s = soft(by) ? g.ai.fresh(by, "Oh God, sorry. Sorry.", "Sorry! My fault.") : temper(by, first) > .5f ? g.ai.fresh(by, "Watch it.", "Eyes up, huh?") : g.ai.fresh(by, "Sorry. Didn't see you.", "My bad.", "Excuse me.");
                    if (s != null) g.ai.say(by, s);
                }
            }
            if (why == null && Math.min(ab, ba) <= -.1f && see(a, b) && due(a, b, Why.BLOOD, 90)) {
                first = ab <= ba ? a : b; Npc o = first == a ? b : a;
                if (g.roll(first.id * 37 + o.id, (long) g.time) < .2 + temper(first, o) * .8) why = Why.BLOOD;
            }
            if (why == null && d < 3 && Math.max(loose(a), loose(b)) > .25f && see(a, b) && due(a, b, Why.HIGH, 60)) {
                first = loose(a) >= loose(b) ? a : b;
                if (g.roll(first.id * 41, (long) g.time) < .15 + .4 * loose(first)) why = Why.HIGH;
            }
            if (why == null && d < 3 && due(a, b, Why.RENT, 240) && a.home() != null && a.home().equals(b.home())) {
                Npc owes = behind(a) && !behind(b) ? a : behind(b) && !behind(a) ? b : null;
                if (owes != null) { first = owes == a ? b : a; if (g.roll(first.id * 43, (long) g.time) < .2 + temper(first, owes) * .5) why = Why.RENT; }
            }
            if (why == null && d < 2.4f && (chatting(a, b) || chatting(b, a)) && due(a, b, Why.TALK, 120)) {
                first = temper(a, b) >= temper(b, a) ? a : b; Npc o = first == a ? b : a;
                if (g.roll(first.id * 47 + o.id, (long) g.time) < temper(first, o) * temper(first, o) * .35) why = Why.TALK;
            }
            if (why != null && !crowded(a.x, a.z)) start(first, first == a ? b : a, why);
        }
    }
    private boolean behind(Npc n) { var r = city.households.rents.get(n.id); return r != null && r.owed > 0; }
    private boolean see(Npc a, Npc b) { return g.vox.sight(a.x, a.eyeY(), a.z, b.x, b.eyeY(), b.z) && (g.ai.canSee(a, b) || g.ai.canSee(b, a)); }
    private boolean chatting(Npc a, Npc b) { return a.socialPartner == b.id && a.chatUntil > g.time || city.life.scenarios.talkingWith(a).contains(b); }
    /** Shoulders met and somebody was moving at the other. Two people strolling side by side don't count. */
    private static boolean touched(Npc a, Npc b) {
        float vx = a.vx - b.vx, vz = a.vz - b.vz, dx = b.x - a.x, dz = b.z - a.z, l = Math.max(.05f, (float) Math.hypot(dx, dz));
        return (vx * dx + vz * dz) / l > .45f;
    }

    /** Off it goes. */
    public Row start(Npc a, Npc b, Why why) {
        Row r = new Row(a, b, why, g.time);
        r.heatA = .3f + .4f * temper(a, b) + .15f * Math.max(0, loose(a)); r.heatB = .1f + .35f * temper(b, a) + .15f * Math.max(0, loose(b));
        r.hpA = a.hp; r.hpB = b.hp;
        rows.add(r); started++;
        for (Npc n : List.of(a, b)) {
            city.life.scenarios.interrupt(n); if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
            n.socialPartner = 0; n.chatUntil = -9; n.legs = null; n.hasGoalPos = false; n.speechUntil = Math.min(n.speechUntil, g.time); n.nextThink = 0;
        }
        g.state.commit("QuarrelStarted", a.id, b.id, rpg.world.Places.jurisdiction(a.x, a.z), 0, a.name + " has it out with " + b.name + " (" + why + ")");
        if (trace) System.out.printf(java.util.Locale.ROOT, "      (row) %.1f %s (%s, nerve %.2f) and %s (%s, nerve %.2f): %s, heat %.2f/%.2f, at %.1f,%.1f%n", g.time, a.name, Temperament.of(a), nerve(a, b), b.name, Temperament.of(b), nerve(b, a), why, r.heatA, r.heatB, a.x, a.z);
        return r;
    }

    // ------------------------------------------------------------------ and how it goes
    public void update() {
        if (g.time >= nextScan) { nextScan = g.time + .2; scan(); }
        spats();
        for (Row r : List.copyOf(rows)) {
            if (r.step == Step.WORDS) words(r); else if (r.step == Step.BLOWS) fight(r);
            if (r.step != Step.OVER) { player(r); if (r.step != Step.OVER) friends(r); }
            if (r.step == Step.OVER) rows.remove(r);
        }
    }

    private boolean gone(Npc n) { return !n.alive || !n.loaded || n.ragdoll != 0 && !n.reacting || n.restraint != 0 || g.law.inCustody(n) || city.consciousness.unconscious(n); }

    private void words(Row r) {
        Npc a = r.a, b = r.b;
        if (gone(a) || gone(b) || a.distTo(b) > (r.turns == 0 && g.time - r.since < 7 ? 11 : 7)) { finish(r, End.SPLIT, null); return; }
        for (Npc n : List.of(a, b)) {
            Npc o = r.other(n);
            // something worse turned up. Nobody argues over rent with a gun going off
            if (n.fearOf != 0 || n.fightTarget != 0 && n.fightTarget != o.id || n.duty != null || armed(n)) { finish(r, End.SPLIT, null); return; }
        }
        if (r.shoveAt >= 0) { shove(r); return; }
        if (g.time < r.next || a.distTo(b) > 2.6f && g.time - r.since < 6) return;
        Npc n = r.turns % 2 == 0 ? a : b, o = r.other(n);
        if (r.turns >= 2 && g.roll(n.id, r.turns) < .25 && r.heat(n) > r.heat(o)) { Npc x = n; n = o; o = x; }   // one of them always talks over the other
        r.turns++; r.next = g.time + 2.5 + .9 * g.roll(n.id * 3, r.turns);
        float h = r.heat(n); Npc cop = g.ai.lawInSight(n, r.x(), r.z(), 14);
        if (cop != null && r.turns > 1) {
            // brave till there's a badge
            say(n, "Cop. Drop it.", "Not with a cop right there.", "Keep your voice down. Cop."); finish(r, End.POLICE, n); return;
        }
        if (r.turns > 2 && soft(n) && h < .9f && r.heat(o) > .55f) { say(n, "Okay. Okay! I'm going.", "I don't want any trouble. I'm leaving.", "Fine, you win. God."); gesture(n, Npc.Reply.STOP); finish(r, End.BACKED_DOWN, n); return; }
        if (r.turns > 3 && r.heatA < .28f && r.heatB < .28f) {
            String nice = city.banter.line("quarrel.makeup", n, o, false); if (nice != null) say(n, nice); else say(n, "Look, I'm sorry. Long day.", "Forget it. We're good.", "This is stupid. Sorry."); gesture(n, Npc.Reply.SHRUG); finish(r, End.MADE_UP, null); return;
        }
        if (h >= 1 && r.turns > 3) {
            if (nerve(n, o) >= SWINGS) { r.shoved = o; r.shoveAt = g.time + .8; n.hasGoalPos = false; say(n, "That's it!", "Say it again. Say it!", "Alright, let's go!"); Faces.react(g, n, Faces.Mood.FURIOUS, 6); return; }
            say(n, "I'm done. I'm not doing this.", "You know what? Talk to yourself.", "Unbelievable. I'm leaving."); gesture(n, Npc.Reply.SHAKE); finish(r, End.WALKED, n); return;
        }
        if (r.turns > 11) { say(n, "This is going nowhere. Neither are you.", "I've got better things to do."); finish(r, End.WALKED, n); return; }
        boolean hot = g.roll(n.id * 7 + r.turns, (long) (r.since * 10)) < .15 + h;
        // David, yours first, mine when you've got nothing. Don't get used to me saying it
        String l = r.open != null ? r.open : r.turns <= 2 ? city.banter.line(r.turns == 1 ? "quarrel.start" : "quarrel.answer", n, city.banter.facts(n, o).with("why", r.why.name().toLowerCase(java.util.Locale.ROOT)).with("hot", hot), false) : city.banter.line(!hot ? "quarrel.cool" : h > .72f ? "quarrel.worse" : "quarrel.more", n, city.banter.facts(n, o).with("why", r.why.name().toLowerCase(java.util.Locale.ROOT)), false);
        if (l == null) l = r.turns == 1 ? opener(r, n, o) : r.turns == 2 ? answer(r, n, o, hot) : hot ? h > .72f ? g.ai.fresh(n, HOT) : g.ai.fresh(n, SORE) : g.ai.fresh(n, COOL);
        r.open = null; if (l != null) g.ai.reply(n, l);
        gesture(n, hot ? h > .6f && (r.turns & 3) == 3 ? Npc.Reply.POINT : Npc.Reply.ARGUE : r.turns % 2 == 0 ? Npc.Reply.STOP : Npc.Reply.SHRUG);
        Faces.react(g, n, h > .8f ? Faces.Mood.FURIOUS : hot ? Faces.Mood.ANGRY : Faces.Mood.DISGUSTED, 3);
        float sting = Ways.of(o).touchy();
        r.heat(o, hot ? (.1f + .1f * h) * sting + .06f * Math.max(0, loose(o)) : -.13f - (Temperament.of(o).objective == Temperament.Objective.DEFUSE ? .1f : 0));
        r.heat(n, hot ? .05f : -.08f);
        if (hot && o.reply != Npc.Reply.ARGUE) { o.reply = Npc.Reply.SHAKE; o.replyAt = g.time + 1.3; }
        if (trace) System.out.printf(java.util.Locale.ROOT, "      (row) %.1f turn %d %s %s: \"%s\", heat %.2f/%.2f, %.2f m, goals %s/%s%n", g.time, r.turns, n.name, hot ? "hot" : "cool", l, r.heatA, r.heatB, a.distTo(b), a.goal, b.goal);
    }

    private void shove(Row r) {
        Npc o = r.shoved, n = r.other(o);
        if (g.time < r.shoveAt) return;
        // hold() is walking him in. If something's in the way, he swings from where he is
        if (!city.melee.opener(n, o) && g.time - r.shoveAt < 2) return;
        if (trace) System.out.printf(java.util.Locale.ROOT, "      (row) %.1f shove at %.2f m, %s%n", g.time, n.distTo(o), g.time - r.shoveAt < 2 ? "hands on" : "never got there: " + city.melee.openerWhy(n, o));
        g.law.swung(n, o);
        r.step = Step.BLOWS; r.blowsAt = g.time; r.hpA = r.a.hp; r.hpB = r.b.hp; blows++;
        g.ai.provoked(n, o);
        // shoved. Some of them shove back, the rest are halfway down the road
        if (nerve(o, n) + .25f >= SWINGS) g.ai.provoked(o, n); else r.quit = o;
        if (trace) System.out.printf(java.util.Locale.ROOT, "      (row) %.1f %s goes for %s, who %s%n", g.time, n.name, o.name, r.quit == null ? "stands" : "won't have it");
    }

    private void fight(Row r) {
        Npc a = r.a, b = r.b; double t = g.time - r.blowsAt;
        for (Npc n : List.of(a, b)) if (gone(n)) {
            Npc o = r.other(n); boolean out = city.consciousness.unconscious(n);
            if (out && !gone(o)) say(o, soft(o) ? "Oh no. Hey. Hey, wake up." : "Stay down.", "You asked for that. You all saw it.", "That's what you get.");
            finish(r, out ? End.KNOCKED_OUT : End.SPLIT, n); return;
        }
        if (r.quit != null && t > 1.1) { say(r.quit, "What is wrong with you?!", "Don't touch me! I'm going!", "You're crazy!"); finish(r, End.BACKED_DOWN, r.quit); return; }
        if (a.distTo(b) > 9) { finish(r, End.SPLIT, null); return; }
        if (armed(a) || armed(b)) { finish(r, End.SPLIT, null); return; }   // that's not a fistfight any more
        if (t < 2) return;
        for (Npc n : List.of(a, b)) {
            Npc o = r.other(n), cop = g.ai.lawInSight(n, r.x(), r.z(), 16);
            if (cop != null) { booked(r, cop); say(n, "Cops! Go!", "Shit, cops."); finish(r, End.POLICE, n); return; }
        }
        // had enough: it hurts more than it's worth. How much is worth it is up to them
        for (Npc n : List.of(a, b)) {
            Npc o = r.other(n); float lost = (n == a ? r.hpA : r.hpB) - n.hp, take = n.maxHp() * (.42f + .3f * Math.min(1, nerve(n, o))) * (r.joined == null ? 1 : r.backed == n ? 1.45f : .7f);   // two against one: he lasts longer, the other one doesn't
            boolean spent = t > 16 + 14 * g.roll(n.id, (long) (r.since * 10)) && n.hp <= o.hp;
            if (r.joined != null && g.time - r.joinedAt < 3.5) continue;   // his mate's only just got there
            if (t < 5 || lost < take && !spent || n.reacting || n.cs.staggered > 0 || city.melee.grapple.of(n) != null) continue;
            say(n, spent && lost < take ? new String[]{"Enough. I can't... enough.", "I'm done. I'm getting too old for this."} : new String[]{"Alright! Enough! You win!", "Stop! I'm done! I'm done!", "Okay! Okay! Jesus!"});
            gesture(n, Npc.Reply.STOP); finish(r, End.QUIT, n); return;
        }
        for (Npc n : List.of(a, b)) if (n.fightTarget == 0 && n.fearOf == 0 && !n.reacting && r.quit == null) g.ai.provoked(n, r.other(n));
        if (r.joined != null && !gone(r.joined) && r.joined.fightTarget == 0 && r.joined.fearOf == 0 && !r.joined.reacting) g.ai.provoked(r.joined, r.other(r.backed));
    }

    /** He's stood there watching them slug it out. He doesn't need it phoned in to him. */
    private void booked(Row r, Npc cop) {
        for (Npc n : List.of(r.a, r.b)) {
            Npc o = r.other(n); if (g.time - n.cs.lastAttack > 12) continue;   // only took it, never threw one
            dark.law.Enforcement.Incident in = null; for (var i : city.enforcement.incidents.values()) if (i.truth() == n.id && i.victim == o.id && i.kind.equals("DISORDERLY") && g.state.minutes - i.minutes <= (g.time - r.since + 2) * g.minuteRate()) in = i;
            if (in == null) g.law.witnessedBy(cop, n, "DISORDERLY", o.id, 0); else city.enforcement.report(in.id, "officer:" + cop.id, n.id, "", .95f, .95f);
        }
    }

    /** Whoever cares, or can't help themselves. One to stop it, one to make it worse. */
    private void friends(Row r) {
        Npc a = r.a, b = r.b; boolean loud = r.step == Step.BLOWS || r.hottest() > .6f;
        if (r.calmer != null) {
            Npc m = r.calmer;
            if (gone(m) || m.fightTarget != 0 || m.fearOf != 0 || m.distTo(r.x(), r.z()) > 16) { r.calmer = null; return; }
            if (r.calmAt < 0) { if (m.distTo(r.x(), r.z()) < 2.3f) { r.calmAt = g.time; r.calmNext = g.time + .2; } return; }
            if (g.time < r.calmNext) return;
            r.calmNext = g.time + 2.8;
            Npc worse = r.heatA >= r.heatB ? a : b; float bond = Math.max(bond(m, a), bond(m, b)); String who = first(m, worse);
            say(m, who != null ? who + "! Look at me. It's not worth it." : "Hey! Hey. Break it up.", who != null ? "Come on, " + who + ". Walk away." : "It's not worth it. Either of you.", "That's enough. Go home, both of you.");
            gesture(m, Npc.Reply.STOP);
            if (r.step == Step.WORDS) { r.heat(a, -.22f - .2f * bond); r.heat(b, -.22f - .2f * bond); }
            if (g.time - r.calmAt > 2.5 && g.roll(m.id, (long) (g.time * 3)) < (r.step == Step.WORDS ? .35 : .45) + .4 * bond) finish(r, End.BROKEN_UP, null);
            return;
        }
        if (!loud || g.time < r.nosy) return;
        r.nosy = g.time + 1.5;
        Npc calmer = null, fighter = null; Npc theirs = null; double bestC = .5, bestF = 0;
        for (Npc o : g.npcs) {
            if (o == a || o == b || !o.loaded || !o.alive || o.distTo(a) > 13 || !free(o) || !g.ai.canSee(o, a) && !g.ai.canSee(o, b)) continue;
            float ba = bond(o, a), bb = bond(o, b), tie = Math.max(ba, bb); Temperament t = Temperament.of(o);
            if (tie >= .3f && Math.min(ba, bb) < .3f && r.step == Step.BLOWS && t.fight(o) >= .2f && t.objective != Temperament.Objective.DEFUSE) { if (tie > bestF) { bestF = tie; fighter = o; theirs = ba > bb ? a : b; } continue; }
            double want = (t.objective == Temperament.Objective.DEFUSE ? .35 : t.objective == Temperament.Objective.DEFEND ? .15 : 0) + tie - .5 * t.flee + .5 * g.roll(o.id, (long) (r.since * 10)) - (tie >= .3f && Math.min(ba, bb) < .3f && t.objective != Temperament.Objective.DEFUSE ? 1.1 * t.fight(o) : 0);   // a hothead doesn't referee his own mate's row
            if (want > bestC) { bestC = want; calmer = o; }
        }
        // getting beaten on your mate's time? He's in
        if (fighter != null && r.joined == null && theirs.hp < (theirs == a ? r.hpA : r.hpB) - .06f * theirs.maxHp()) {
            Npc foe = r.other(theirs); String who = first(fighter, theirs); r.joined = fighter; r.backed = theirs; r.joinedAt = g.time;
            say(fighter, who == null ? "Get off them!" : "Get off " + who + "!", "Hey! Try me instead!"); g.ai.provoked(fighter, foe);
            city.relations.nudge(theirs.id, fighter.id, .15f, "backed them up in a fight"); city.relations.nudge(foe.id, fighter.id, -.25f, "jumped into a fight against them");
            if (trace) System.out.printf("      (row) %.1f %s piles in for %s%n", g.time, fighter.name, theirs.name);
        } else if (calmer != null) {
            city.life.onlookers.leave(calmer); city.life.scenarios.interrupt(calmer); r.calmer = calmer; r.calmAt = -1; calmer.nextThink = 0;
            if (trace) System.out.printf("      (row) %.1f %s steps in to stop it%n", g.time, calmer.name);
        }
    }
    /** What they are to each other, 0 to 1. Living under one roof counts for a lot, whatever they say about it. */
    private float bond(Npc o, Npc x) { return Math.max(city.relations.of(o.id, x.id), o.home() != null && o.home().equals(x.home()) && !o.home().isBlank() && o.homeX == x.homeX && o.homeZ == x.homeZ ? .5f : 0); }

    // ------------------------------------------------------------------ the player sticks their nose in
    private float likes(Npc n) { return city.relations.of(n.id, city.me); }
    private void player(Row r) {
        Actor p = g.player; if (!p.alive || g.notarget()) return;
        for (Npc n : List.of(r.a, r.b)) if (n.cs.lastAttacker == p.id && n.cs.lastHurt > r.since && g.time - n.cs.lastHurt < 1) { hit(r, n); return; }
        if (r.step != Step.WORDS) return;
        // stood right in between them. Took some nerve
        boolean between = Math.hypot(p.x - r.x(), p.z - r.z()) < .75 && Math.abs(p.y - r.a.y) < 1;
        if (!between) { r.looked = false; r.saidStop = g.time; return; }
        if (g.time - r.saidStop < .7 || r.looked) return;
        r.looked = true; butt(r, null);
    }
    /** Something the player said to one of them. True: it's been answered, and not the polite way. */
    public boolean spoken(Npc n, String id) {
        Row r = of(n); if (r == null || !r.has(n) || r.step != Step.WORDS) return false;
        switch (id) {
            case "defuse" -> {
                float heat = r.hottest();
                if (g.roll(n.id * 53 + r.turns, (long) g.time) < .8 - .55 * heat + .5 * Math.max(likes(r.a), likes(r.b))) {
                    r.heat(r.a, -.5f); r.heat(r.b, -.5f); say(n, "Yeah. Yeah, alright.", "You're right. It's stupid."); say(r.other(n), "Whatever. Fine.", "Lucky for you they're here.");
                    for (Npc x : List.of(r.a, r.b)) city.relations.nudge(x.id, city.me, .05f, "talked them down");
                    finish(r, End.BROKEN_UP, null);
                } else butt(r, n);
            }
            case "antagonize", "provoke" -> {
                Npc o = r.other(n); city.relations.nudge(n.id, city.me, -.12f, "stuck their nose in");
                r.heat(n, .35f);
                if (r.heat(n) >= .8f && nerve(n, o) >= SWINGS - .1f) turn(r, n);
                else { say(n, "Who the hell asked you?", "Oh, great. Now there's two of you."); if (o.speech == null) say(o, "Ha! They said it, not me.", "See? Everybody thinks so."); }
            }
            case "greet", "compliment", "talk" -> butt(r, n);
            default -> { return false; }
        }
        return true;
    }
    private void butt(Row r, Npc to) {
        r.butts++; Npc hot = to != null ? to : r.heatA >= r.heatB ? r.a : r.b, o = r.other(hot);
        if (r.butts < 2 && r.hottest() < .8f) { say(hot, "This doesn't concern you.", "Do you mind? We're talking.", "Stay out of it."); gesture(hot, Npc.Reply.STOP); r.heat(hot, .08f); return; }
        turn(r, likes(hot) >= .15f ? o : likes(o) >= .15f || nerve(hot, o) >= nerve(o, hot) ? hot : o);   // your mate's not the one who swings at you
    }
    /** They were at each other's throats a second ago. Now there's somebody better to hit. */
    private void turn(Row r, Npc lead) {
        Npc o = r.other(lead);
        if (nerve(lead, o) < SWINGS - .1f) { say(lead, "Oh, forget it. Both of you.", "I'm not doing this with an audience."); finish(r, End.WALKED, lead); return; }
        boolean friend = likes(o) >= .15f, both = !friend && nerve(o, lead) >= SWINGS - .1f;
        finish(r, End.PLAYER, null);
        say(lead, "You want some too? Come here!", "Alright, you first then!"); g.ai.provoked(lead, g.player);
        if (friend) { say(o, "Leave them out of it!", "You touch them, you deal with me!"); g.ai.provoked(o, lead); settled.remove(pair(o.id, lead.id)); }
        else if (both) { say(o, "Yeah, who asked you?", "Get them!"); g.ai.provoked(o, g.player); }
        if (trace) System.out.printf("      (row) %.1f %s turns on the player, %s %s%n", g.time, lead.name, o.name, friend ? "takes the player's side" : both ? "joins in" : "stays out of it");
    }
    private void hit(Row r, Npc n) {
        Npc o = r.other(n); boolean side = likes(o) >= .1f || city.relations.of(o.id, n.id) <= -.25f || r.step == Step.BLOWS && o.hp < n.hp, stands = nerve(n, o) + .3f >= SWINGS;
        finish(r, End.PLAYER, null);
        if (stands) { say(n, "You're dead!", "Wrong move, pal!"); g.ai.provoked(n, g.player); }
        if (side && nerve(o, n) >= SWINGS - .15f) { say(o, "Yeah! Not so big now, are you?", "Hold them still!"); g.ai.provoked(o, n); settled.remove(pair(o.id, n.id)); city.relations.nudge(o.id, city.me, .12f, "took their side in a fight"); }
        else if (!side && nerve(o, n) >= SWINGS) { say(o, "Hey! That's my fight!", "What the hell was that for?!"); g.ai.provoked(o, g.player); }
        else say(o, "Whoa! Whoa, no. I'm out.", "I didn't ask for that!");
    }

    // ------------------------------------------------------------------ how it ends
    private void finish(Row r, End end, Npc loser) {
        if (r.step == Step.OVER) return;
        boolean fought = r.step == Step.BLOWS && r.quit == null; r.step = Step.OVER; r.end = end; if (loser != null) r.quit = loser;
        ends.merge(end, 1, Integer::sum); settled.put(pair(r.a.id, r.b.id), g.time); quietTill = g.time + BREATHER; quietX = r.x(); quietZ = r.z();
        if (settled.size() > 400) settled.values().removeIf(at -> g.time - at > 240);
        for (Npc n : List.of(r.a, r.b)) {
            Npc o = r.other(n);
            if (n.fightTarget == o.id || n.provokedBy == o.id) { if (n.alive && !city.consciousness.unconscious(n)) { n.fightTarget = 0; n.cs.cancel(); g.combat.setBlock(n, false); city.melee.stand(n); } g.ai.calm(n); }
            // you don't ring the police about a fight you were in. Unless you're that sort, and you lost
            if (n != loser || Temperament.of(n).objective != Temperament.Objective.REPORT) for (var m : n.memories) if (m.kind.equals("DISORDERLY") && (m.subject == o.id || m.subject == n.id)) m.withheld = true;
            n.nextThink = 0;
        }
        if (r.joined != null && r.joined.alive) { Npc j = r.joined; settled.put(pair(j.id, r.a.id), g.time); settled.put(pair(j.id, r.b.id), g.time); g.ai.calm(j); }
        city.adversaries.feuds.ended(r.a, r.b, end == End.MADE_UP, end == End.QUIT || end == End.KNOCKED_OUT ? loser : null, fought);
        if (r.why == Why.THEFT || r.why == Why.BREAK_IN) city.adversaries.feuds.wrong(r.a.id, r.b.id, "robbed", r.why == Why.THEFT ? "you robbed me" : "you were in my house", 15);
        // the bit that lasts: what they think of each other tomorrow
        float mine = switch (end) { case MADE_UP -> .03f; case WALKED -> -.1f; case BACKED_DOWN -> -.08f; case BROKEN_UP -> fought ? -.2f : -.08f; case QUIT, KNOCKED_OUT -> -.15f; default -> fought ? -.2f : -.08f; };
        String why = end == End.MADE_UP ? "made up after a row" : fought ? "a fistfight" : "a row in the street";
        for (Npc n : List.of(r.a, r.b)) { Npc o = r.other(n); city.relations.nudge(n.id, o.id, n == loser && (end == End.QUIT || end == End.KNOCKED_OUT || end == End.BACKED_DOWN) ? mine - .18f : mine, why); }
        if (r.calmer != null && end == End.BROKEN_UP) for (Npc n : List.of(r.a, r.b)) city.relations.nudge(n.id, r.calmer.id, .06f, "broke up a row");
        g.state.commit("QuarrelEnded", r.a.id, r.b.id, rpg.world.Places.jurisdiction(r.a.x, r.a.z), 0, r.a.name + " and " + r.b.name + ": " + end + (loser == null ? "" : ", " + loser.name + " gave way"));
        if (trace) System.out.printf(java.util.Locale.ROOT, "      (row) %.1f over: %s%s after %.0f s and %d turns, %s; they think %.2f/%.2f of each other%n", g.time, end, loser == null ? "" : " (" + loser.name + ")", g.time - r.since, r.turns, fought ? "fought" : "words only", city.relations.of(r.a.id, r.b.id), city.relations.of(r.b.id, r.a.id));
        if (end == End.PLAYER || end == End.MADE_UP) return;
        for (Npc n : List.of(r.a, r.b)) {
            if (gone(n) || n.fightTarget != 0) continue;
            boolean goes = loser == null || n == loser || end == End.POLICE || end == End.KNOCKED_OUT;
            if (goes) off(n, r.other(n), 17, end == End.POLICE && fought, "walking off a row"); else stay(n, r.other(n));
        }
    }
    /** Won it. Stands there a second like that means something. */
    private void stay(Npc n, Npc o) {
        n.duty = new Duty(Duty.Kind.MOVE_ASIDE, 0, n.x, n.z, (float) Math.atan2(n.x - o.x, n.z - o.z), false, g.time + 4, "watching them go"); n.nextThink = 0;
    }
    /** Away from them, whichever way's open. */
    boolean off(Npc n, Actor from, float far, boolean run, String why) {
        double away = Math.atan2(n.z - from.z, n.x - from.x);
        for (int k = 0; k < 13; k++) {
            double a = away + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.PI / 8;
            float x = n.x + (float) Math.cos(a) * far, z = n.z + (float) Math.sin(a) * far;
            if (!dark.world.DevCity.inCity(x, z) || !g.vox.navigation.validPoint(x, n.y, z, d -> !d.locked)) continue;
            n.duty = new Duty(Duty.Kind.MOVE_ASIDE, 0, x, z, (float) Math.atan2(n.x - x, n.z - z), run, g.time + 16, why); n.legs = null; n.hasGoalPos = false; n.nextThink = 0;
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ everybody else
    /** A bare-knuckle row the street can watch, as opposed to a mugging. */
    public boolean brawl(Actor a, Actor b) { Row r = of(a); return r != null && r.step == Step.BLOWS && of(b) == r && !armed(a) && !armed(b); }
    /**
     * They saw the first punch. Some ring it in, some leave, most of them stay for the show. True: it's sorted here, no
     * screaming. Two idiots slapping each other isn't a murder.
     */
    public boolean seen(Npc n, Actor by, Actor victim) {
        if (!brawl(by, victim)) return false;
        Temperament t = Temperament.of(n); boolean rings = t.objective == Temperament.Objective.REPORT || t == Temperament.DUTIFUL;
        if (!rings) for (var m : n.memories) if (m.kind.equals("DISORDERLY") && m.subject == by.id && !m.reported) m.withheld = true;
        if (of(n) != null || n.watch() || n.duty != null || n.fightTarget != 0) return true;
        Faces.startle(g, n, soft(n) ? Faces.Mood.AFRAID : Faces.Mood.SURPRISED, 2.5);
        if (soft(n) && !rings && n.routine != null && !(n.routine.schedule != Routine.Schedule.IDLE && n.routine.onShift(g.state.hourOfDay())) && n.distTo(by) < 10) {
            city.life.onlookers.leave(n); city.life.scenarios.interrupt(n);
            if (off(n, by, 15, false, "getting away from a fight") && n.speech == null) say(n, "Nope. Not getting involved.", "Let's just go. Let's go.", "I'm not getting hit for this.");
        }
        return true;
    }

    /** The last bit, on his own feet. The engine walks to the middle of a block, so "half a step closer" used to mean stood there like a prick at 1.18 m. */
    public void pace(Npc n, float dx, float dz, float left, float fast, float dt) {
        float v = Math.clamp(left * 4, -fast, fast), x = n.x + dx * v * dt, z = n.z + dz * v * dt;
        if (n.body == 0 || !n.grounded || !g.vox.navigation.validPoint(x + dx * Math.signum(v) * n.radius, n.y, z + dz * Math.signum(v) * n.radius, k -> !k.locked)) return;
        g.game.commands().moverPlace(n.body, x, n.y, z, dx * v, 0, dz * v); n.vx = dx * v; n.vz = dz * v;
    }

    /** From the routine: where they stand and who they're looking at while it's still words. True: the day's on hold. */
    boolean hold(Npc n, float dt) {
        Row r = of(n); if (r == null) return false;
        if (n == r.calmer) {
            float x = r.x(), z = r.z(), dx = r.b.x - r.a.x, dz = r.b.z - r.a.z, l = Math.max(.1f, (float) Math.hypot(dx, dz)), side = (n.x - x) * -dz + (n.z - z) * dx > 0 ? 1 : -1, out = r.step == Step.BLOWS ? 1.7f : 1.1f;
            float tx = x - dz / l * out * side, tz = z + dx / l * out * side;
            if (Math.hypot(n.x - tx, n.z - tz) > .45) g.ai.brain().travel(n, tx, r.a.y, tz, r.step == Step.BLOWS && n.distTo(x, z) > 3, .35f); else g.ai.desire(n, AiSystem.A_HOLD);
            if (n.distTo(x, z) < 3) n.wantYaw = (float) Math.atan2(n.x - x, n.z - z);
            n.routine.doing = n.lastOutcome = "breaking up a row"; return true;
        }
        if (!r.has(n) || r.step != Step.WORDS) return false;
        Npc o = r.other(n); float d = Math.max(.05f, n.distTo(o)), gap = r.shoveAt >= 0 && g.time > r.shoveAt ? .8f : 1.45f - .35f * Math.min(1, r.hottest());
        boolean mover = r.shoveAt >= 0 ? n != r.shoved : r.heat(n) > r.heat(o) || r.heat(n) == r.heat(o) && n == r.a;
        if (d > 2.2f) g.ai.brain().travel(n, o.x + (n.x - o.x) / d * gap, o.y, o.z + (n.z - o.z) / d * gap, false, .2f);
        else {
            n.hasGoalPos = false; g.ai.desire(n, AiSystem.A_HOLD);
            // the hotter one walks in, the other one gives ground. Nose to nose, not nose through nose
            if (mover ? d > gap + .06f : d < gap - .15f) pace(n, (o.x - n.x) / d, (o.z - n.z) / d, d - gap, r.shoveAt >= 0 ? 1.3f : .8f, dt);
        }
        n.wantYaw = (float) Math.atan2(n.x - o.x, n.z - o.z);
        n.routine.doing = n.lastOutcome = "arguing";
        return true;
    }

    // ------------------------------------------------------------------ what they say
    private void gesture(Npc n, Npc.Reply what) { if (n.filming || n.reacting) return; n.reply = what; n.replyAt = g.time; }
    /** This one's got to be heard, whatever they were in the middle of saying. */
    private void say(Npc n, String... lines) { String l = g.ai.fresh(n, lines); if (l != null) g.ai.reply(n, l); }
    private String first(Npc speaker, Npc about) { String s = city.knownName(speaker, about.id); return s == null ? null : s.split(" ")[0]; }

    private String opener(Row r, Npc n, Npc o) {
        String who = first(n, o);
        return switch (r.why) {
            case BUMP -> g.ai.fresh(n, "Hey! You walked right into me!", "Watch where you're going!", "You just gonna plow through people?", "Ow! Hello? I'm standing here!");
            case BLOOD -> who != null ? g.ai.fresh(n, "Oh, look. " + who + ".", who + ". You've got some nerve.", "You again, " + who + "?") : g.ai.fresh(n, "You again.", "Oh, you've got some nerve.");
            case HIGH -> g.ai.fresh(n, "What are you looking at?", "Hey. Hey! You got a problem?", "You're staring. Why's everybody staring?");
            case TALK -> g.ai.fresh(n, "What's that supposed to mean?", "Excuse me? Say that again.", "You always do that. Every time.");
            case RENT -> who != null ? g.ai.fresh(n, who + ", you still owe on the rent.", "Where's the rent money, " + who + "?") : g.ai.fresh(n, "You still owe on the rent.", "Where's your half of the rent?");
            case BREAK_IN -> g.ai.fresh(n, "What the hell are you doing in my home?", "Hey! Put that down! That's mine!");
            case THEFT -> g.ai.fresh(n, "Hey! That's mine. I saw you pick it up.", "You just put my money in your pocket.");
        };
    }
    private String answer(Row r, Npc n, Npc o, boolean hot) {
        return switch (r.why) {
            case BUMP -> hot ? g.ai.fresh(n, "Then don't stand in the middle of the sidewalk!", "You walked into me!", "What, you own the street?") : g.ai.fresh(n, "I didn't see you, okay?", "It was an accident. Relax.");
            case BLOOD -> hot ? g.ai.fresh(n, "Oh good. You.", "What, you want to do this again?", "Turn around and keep walking.") : g.ai.fresh(n, "Can we not do this today?", "I'm not here for you.");
            case HIGH -> hot ? g.ai.fresh(n, "What are you on?", "Back up. You're a mess.", "I'm looking at an idiot.") : g.ai.fresh(n, "Nobody's staring. Go drink some water.", "Easy. You okay?");
            case TALK -> hot ? g.ai.fresh(n, "It means what it means.", "You heard me.", "Oh, now you're listening?") : g.ai.fresh(n, "I didn't mean it like that.", "Don't take it that way.");
            case RENT -> hot ? g.ai.fresh(n, "I said you'd get it!", "You're going to do this out here?", "I heard you the first ten times!") : g.ai.fresh(n, "I'm short this week. I'm sorry.", "I know. I'm working on it.");
            case BREAK_IN -> hot ? g.ai.fresh(n, "Get out of my way.", "You never saw me. Move.") : g.ai.fresh(n, "Easy. I'm going. I'm going.", "Wrong door. I'll just go.");
            case THEFT -> hot ? g.ai.fresh(n, "It was on the ground. Finders keepers.", "Prove it's yours.") : g.ai.fresh(n, "This? I didn't know whose it was.", "Alright, alright. I was going to ask.");
        };
    }
    private static final String[] SORE = {"Are you even listening to yourself?", "Don't talk to me like that.", "Oh, so it's my fault now?", "Who do you think you are?", "Lower your voice.", "You're unbelievable, you know that?", "Say sorry. It's not hard.", "Everybody's looking at you. Congratulations."};
    private static final String[] HOT = {"Get out of my face!", "Touch me. I dare you.", "One more word. One!", "You want to do this? Right here?", "Keep talking. See what happens.", "Back up! Back up!", "I will put you on the ground.", "You've got a big mouth, you know that?"};
    private static final String[] COOL = {"Okay. Let's both calm down.", "I don't want to fight about this.", "Can we just drop it?", "Look, I hear you. Alright?", "People are staring.", "Take a breath, will you?"};
}
