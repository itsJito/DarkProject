package dark.ai;

import dark.City;
import dark.social.Temperament;
import dark.social.Ways;
import dark.world.DevCity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.AiSystem;
import rpg.ai.Brain;
import rpg.ai.Duty;
import rpg.ai.Memory;
import rpg.ai.Npc;
import rpg.combat.Gore;
import rpg.render.Faces;

/**
 * Jim: the few seconds between seeing something horrible and doing something about it. It used to take one frame: the
 * whole street looked up, said its line and had the police informed by telepathy before the poor sod had hit the floor.
 * Now they slow down and stare, it sinks in, they back off with a hand to their mouth, they look round for whoever did it,
 * and only then do they do what somebody like them would do. Anybody who only heard the scream gets the scream, not the body.
 */
public final class Shock {
    /** Noticing, it sinking in, looking round for who did it, then their own idea of what to do. HEARD: a scream and no idea why. */
    enum Phase { NOTICE, REALISE, SEARCH, STARE, HELP, FREEZE, HEARD, COMING }

    private static final class Moment {
        final Npc n; final Alarm.Scene s; Alarm.Step step; final double since;
        /** Who they saw do it (0: nobody), whether he finished the job, and when their head comes round. */
        long by; boolean killed, things; double head;
        Phase phase; double phaseAt, until; float x, y, z, fromX, fromZ; final long who; boolean close, spoke, knelt;
        Moment(Npc n, Alarm.Scene s, Alarm.Step step, long who, float x, float y, float z, Phase p, double now) { this.n = n; this.s = s; this.step = step; this.who = who; this.x = x; this.y = y; this.z = z; phase = p; since = phaseAt = now; }
    }

    private static final String WHY = "taking in something terrible";
    /** How far a scream carries through a wall, against one in the open (m). */
    private static final float MUFFLED = 6;
    /** Shots nearer than this and nobody stands there taking anything in (m). */
    private static final float CROSSFIRE = 22;

    private final Rpg g; private final City city;
    private final Map<Long, Moment> now = new HashMap<>();
    /** Whoever's on the phone about it, and since when. */
    private final Map<Long, Double> calls = new HashMap<>();
    /** What each of them has already been through, by who it happened to: one fright per person per event, whoever noticed it for them. */
    private final Map<Long, java.util.Set<Long>> had = new HashMap<>();
    /** Who they've heard screaming about what, and when. The sight of it carries on from there, it doesn't start them off again. */
    private final Map<Long, Map<Long, Double>> warned = new HashMap<>();
    /** Where each of them had theirs (x, z, when, how bad). The blood down the road from it is the same business, unless it's a lot worse than what they saw. */
    private final Map<Long, List<double[]>> spots = new HashMap<>();
    private boolean sameMess(Npc n, double x, double z, double bad) { var l = spots.get(n.id); if (l != null) for (double[] p : l) if (g.time - p[2] < 600 && Math.hypot(p[0] - x, p[1] - z) < 14 && bad <= p[3] + .2) return true; return false; }
    private void mark(Npc n, double x, double z, double bad, Alarm.Step step) { if (spots.size() > 3000) spots.clear(); var l = spots.computeIfAbsent(n.id, k -> new ArrayList<>()); if (l.size() > 5) l.removeFirst(); l.add(new double[]{x, z, g.time, bad, step.ordinal()}); }
    /** They've had this one, and now it's a different story: a stain that's got a body in it, or somebody's started shooting. */
    private boolean worse(Npc n, Alarm.Scene s, Alarm.Step step) {
        boolean been = false; var l = spots.get(n.id); if (l == null) return false;
        for (double[] p : l) if (g.time - p[2] < 600 && Math.hypot(p[0] - s.x(), p[1] - s.z()) < 14) { if (step.ordinal() <= p[4]) return false; been = true; }
        return been;
    }
    /** For the checks. */
    public int noticed, screams, heard, ran, froze, stared, helped, rang;

    Shock(Rpg g, City city) { this.g = g; this.city = city; }

    /** A save was loaded: nobody's in the middle of anything. */
    public void forget() { now.clear(); calls.clear(); had.clear(); warned.clear(); spots.clear(); wrecks.clear(); afters.clear(); }
    public boolean busy(Npc n) { return now.containsKey(n.id); }
    /** It's happened, their eyes have it, their head hasn't. Nobody runs from what they haven't understood yet. */
    public boolean unaware(Npc n) { Moment m = now.get(n.id); return m != null && m.phase == Phase.NOTICE; }
    /** They've already had this one, whatever they made of it. */
    public boolean been(Npc n, long who) { var h = had.get(n.id); return h != null && h.contains(who); }
    /** Only heard something so far: still free to walk into the sight of it. */
    boolean listening(Npc n) { Moment m = now.get(n.id); return m != null && (m.phase == Phase.HEARD || m.phase == Phase.COMING); }
    private boolean already(Npc n, long what) { if (had.size() > 3000) had.clear(); return !had.computeIfAbsent(n.id, k -> new java.util.HashSet<>()).add(what); }

    /**
     * How long this person takes over this one thing: most are fairly quick, a few take ages (lognormal). Drawn once and
     * kept, and never the same instant as somebody else, because a street that turns its head in one frame is a puppet show.
     * The seconds are ours, picked by eye. Nobody's measured this for real people.
     */
    private double takes(Npc n, long event, int part, double middle, double least, double most) {
        double a = Math.max(1e-6, g.roll(n.id * 131 + part, event)), b = g.roll(n.id * 137 + part, event * 3 + 1);
        double z = Math.sqrt(-2 * Math.log(a)) * Math.cos(2 * Math.PI * b), at = g.time + Math.max(least, Math.min(most, middle * Math.exp(.4 * z)));
        for (int i = 0; i < 40; i++) {
            boolean clash = false;
            for (Moment o : now.values()) if (o.n != n && (Math.abs(o.head - at) < .06 || Math.abs(o.until - at) < .06)) { clash = true; break; }
            if (!clash) break;
            at += .07;
        }
        return at - g.time;
    }

    // ------------------------------------------------------------------ what reaches them
    /** They've got eyes on it. How long till it means anything to them is down to how far off it is, the light, and who they are. */
    /** False: too busy with the last thing to look, ask again. */
    boolean see(Npc n, Alarm.Scene s, Alarm.Step step) {
        long what = s.about() != 0 ? s.about() : Float.floatToIntBits(s.x()) ^ (long) step.ordinal() << 40;
        Moment was = now.get(n.id);
        boolean worse = worse(n, s, step), busy = was != null && was.phase != Phase.HEARD && was.phase != Phase.COMING;
        if (busy && (!worse || was.phase == Phase.NOTICE)) return !worse;
        if (!worse && (s.bodies() == 0 && s.limbs() == 0 && (calls.containsKey(n.id) || sameMess(n, s.x(), s.z(), s.severity())) || already(n, what))) return true;
        mark(n, s.x(), s.z(), s.severity(), step);
        boolean braced = was != null || warned(n, what);
        double d = Math.hypot(n.x - s.x(), n.z - s.z());
        float dark = 1 - Math.min(1, g.ai.stealth.light(s.x(), s.y() + .2f, s.z()) * 1.4f);
        Moment m = new Moment(n, s, step, s.about(), s.x(), s.y(), s.z(), Phase.NOTICE, g.time);
        // a man lying still could be drunk, asleep or a coat. Further off or in the dark it's longer still
        double sinks = takes(n, what, 1, (1.3 + d * .06 + dark * .8 + (s.bodies() == 0 ? .3 : 0)) * (braced ? .55 : 1), .7, 4);
        m.head = g.time + Math.min(sinks * .6, takes(n, what, 2, .5, .3, .8)); m.until = g.time + sinks;
        m.close = s.about() != 0 && city.relations.of(n.id, s.about()) >= .3f;
        if (was != null) { m.fromX = n.x; m.fromZ = n.z; n.nextThink = 0; }   // still stood there listening: they stay put and it turns into this
        now.put(n.id, m); noticed++;
        return true;
    }

    /** They watched him do it. True: it's in hand here, nobody else needs to make them shout. */
    public boolean violence(Npc n, Actor by, Actor victim, boolean killed) {
        if (!killed && city.life.quarrels.seen(n, by, victim)) return true;   // Simon: it's a scrap, not a massacre
        Moment was = now.get(n.id);
        if (was != null && was.who == victim.id && was.by == by.id) { if (killed && !was.killed) { was.killed = true; if (was.phase != Phase.NOTICE) fright(was); } return true; }
        if (n == victim || n == by || !city.alarm.civilian(n) || city.roles.tight(n.id)) return false;
        if (already(n, victim.id)) return n.fearOf != 0;
        mark(n, victim.x, victim.z, 99, Alarm.Step.PANICKED);
        Moment m = new Moment(n, null, Alarm.Step.PANICKED, victim.id, victim.x, victim.y, victim.z, Phase.NOTICE, g.time);
        m.by = by.id; m.killed = killed; m.close = city.relations.of(n.id, victim.id) >= .3f;
        double sinks = takes(n, victim.id, 1, .85 + n.distTo(victim) * .02, .5, 1.8);
        m.head = g.time + Math.min(sinks * .7, takes(n, victim.id, 2, .45, .3, .8)); m.until = g.time + sinks;
        now.put(n.id, m); noticed++;
        return true;
    }
    /** Nobody's bleeding, somebody's taking the place apart. Same head, same delay, less of a fright. True: it's in hand here. */
    public boolean rampage(Npc n, Actor by, long incident) {
        n.memories.removeIf(k -> k.eventId == incident && k.subject == 0 && k.kind.equals("VANDALISM") && !k.reported);   // now he's seen who. That's the one he tells
        if (n == by || !city.alarm.civilian(n) || city.roles.tight(n.id)) return false;
        Moment was = now.get(n.id);
        if (was != null && was.phase != Phase.HEARD && was.phase != Phase.COMING || already(n, -incident)) return true;   // busy with worse, or had this one
        Moment m = new Moment(n, null, Alarm.Step.UNEASY, -incident, by.x, by.y, by.z, Phase.NOTICE, g.time);
        m.by = by.id; m.things = true;
        double sinks = takes(n, incident, 1, .75 + n.distTo(by) * .02, .45, 1.8);
        m.head = g.time + Math.min(sinks * .6, takes(n, incident, 2, .35, .2, .6)); m.until = g.time + sinks;
        now.put(n.id, m); noticed++;
        return true;
    }
    /** Whose shop's been taken apart, where, and since when. */
    private static final class Wreck { final String shop; final float x, z; final double at, minutes; boolean police; Npc sweeping; int swept; double next, said; Wreck(String shop, float x, float z, double at, double minutes) { this.shop = shop; this.x = x; this.z = z; this.at = at; this.minutes = minutes; } }
    private final List<Wreck> wrecks = new ArrayList<>();
    private void wreck(Actor by) {
        var s = city.storeAt(by.x, by.z); if (s == null) return;
        wrecks.removeIf(w -> w.shop.equals(s.id)); Wreck w = new Wreck(s.id, by.x, by.z, g.time, g.state.minutes); w.said = g.time + 6; wrecks.add(w);   // nobody's chatting about it before it's landed
    }
    /** Nobody stocks shelves with the place in bits. The police first, or an hour of nobody coming, then one of them clears up. True: that's what they're at. */
    boolean mind(Npc n, Routine r) {
        if (wrecks.isEmpty()) return false;
        var s = city.storeAt(r.postX, r.postZ); if (s == null || !staff(n, s)) return false;
        Wreck w = null; for (Wreck q : wrecks) if (q.shop.equals(s.id)) w = q;
        if (w == null) return false;
        if (!w.police) for (Npc o : g.npcs) if (o.watch() && o.alive && o.loaded && Math.hypot(o.x - w.x, o.z - w.z) < 5) w.police = true;
        if (n.seatFurniture != 0) g.ai.brain().seating.stand(n);
        // they're still photographing it. Broom stays in the cupboard
        boolean working = false; for (var pm : city.enforcement.perimeters) if (pm.active() && Math.hypot(pm.x - w.x, pm.z - w.z) < 12) working = true;
        boolean due = !working && (w.police || g.state.minutes - w.minutes > 60);
        if (due && (w.sweeping == null || !w.sweeping.alive || !w.sweeping.loaded || w.sweeping.duty != null || w.sweeping.goal != Brain.Goal.CITY || Math.hypot(w.sweeping.x - w.x, w.sweeping.z - w.z) > 25)) w.sweeping = n;
        if (due && w.sweeping == n) {
            r.beat = r.doing = "clearing up"; n.lastOutcome = r.doing;
            if (g.time < w.next) { g.ai.desire(n, AiSystem.A_HOLD); return true; }
            float[] bit = w.swept >= 12 ? null : g.wreckage.piece(w.x, w.z, 4);
            if (bit == null) { wrecks.remove(w); r.beat = ""; r.beatUntil = -1; return false; }
            if (Math.hypot(n.x - bit[0], n.z - bit[2]) > .9 && !city.life.travel(n, bit[0], n.y, bit[2], .8f) && g.time - w.next < 6) return true;
            w.next = g.time + 1.3; w.swept++; n.wantYaw = to(n, bit[0], bit[2]); g.ai.desire(n, AiSystem.A_HOLD);
            if (Math.hypot(n.x - bit[0], n.z - bit[2]) < 1.3) n.reach(g.time, Actor.Reach.PICKUP, bit[0], bit[1], bit[2]);
            g.wreckage.pickUp(bit[0], bit[2], .3);
            return true;
        }
        // one keeps people off it till the police are here. The rest are out by the door, looking up the road for them
        List<Npc> mates = new ArrayList<>(); for (Npc o : g.npcs) if (o.alive && o.loaded && o.routine != null && o.goal == Brain.Goal.CITY && o.restraint == 0 && (o.duty == null || o == n) && o.routine.onShift(g.state.hourOfDay()) && Math.hypot(o.x - w.x, o.z - w.z) < 25 && staff(o, s)) mates.add(o);
        int k = mates.indexOf(n); boolean keeper = !working && mates.size() > 1 && k == mates.size() - 1;
        var p = DevCity.placeAt(w.x, w.z); float[] door = null; double near = 1e9;
        if (p != null) for (float[] o : city.smart.exits.street(p)) { double d = Math.hypot(o[0] - w.x, o[1] - w.z); if (d < near) { near = d; door = o; } }
        if (keeper || door == null) {
            r.beat = r.doing = due ? "waiting till it's cleared up" : "keeping people off it"; n.lastOutcome = r.doing;
            double d = Math.max(.1, Math.hypot(n.x - w.x, n.z - w.z));
            if (d > 3.4 || d < 1.7) { float px = w.x + (float) ((n.x - w.x) / d) * 2.4f, pz = w.z + (float) ((n.z - w.z) / d) * 2.4f; if (g.vox.navigation.validPoint(px, n.y, pz, q -> false) && !city.life.travel(n, px, n.y, pz, .5f)) return true; }
            Npc who = null; double c = 4; for (Npc o : g.npcs) if (o != n && o.alive && o.loaded && !o.watch() && !mates.contains(o)) { double q = Math.hypot(o.x - w.x, o.z - w.z); if (q < c) { c = q; who = o; } }
            g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = who == null ? to(n, w.x, w.z) : to(n, who.x, who.z);
            if (who != null && c < 2.5 && g.time > w.said) { w.said = g.time + 14; say(n, pick(n, "Mind the glass, please.", "Stay back from that, would you?", "Don't touch any of it.")); }
            return true;
        }
        r.beat = r.doing = due ? "waiting till it's cleared up" : "looking out for the police"; n.lastOutcome = r.doing;
        // the two of them side by side, off the doorstep so nobody has to climb over them
        // now and then one of them goes to the kerb for a look up the road, and comes back
        long look = (long) ((g.time - w.at + n.id % 5) / 7); boolean kerb = Math.floorMod(look + n.id, 2) == 0;
        float side = (k % 2 == 0 ? 1 : -1) * (1.6f + .5f * (k / 2) + (kerb ? .8f : 0)), out = 1.8f + 1.1f * (k / 2) + (kerb ? 1.6f : 0);
        for (float turn : new float[]{1, -1}) {
            float px = door[0] + door[2] * out - door[3] * side * turn, pz = door[1] + door[3] * out + door[2] * side * turn;
            if (!g.vox.navigation.validPoint(px, n.y, pz, q -> true)) continue;
            // somebody's in the way of that spot? Then this one'll do, looking up the road from here
            double[] st = stood.computeIfAbsent(n.id, q -> new double[]{n.x, n.z, g.time, g.time}); if (Math.hypot(n.x - st[0], n.z - st[1]) > .3 || g.time - st[3] > 1 || g.time - st[2] > 8) { st[0] = n.x; st[1] = n.z; st[2] = g.time; } st[3] = g.time;   // on the phone doesn't count as stuck
            if (Math.hypot(n.x - px, n.z - pz) > .5 && g.time - st[2] < 2 && !city.life.travel(n, px, n.y, pz, .5f)) return true;
            break;
        }
        Npc mate = null; for (Npc o : mates) if (o != n && o.distTo(n) < 4.5) mate = o;
        g.ai.desire(n, AiSystem.A_HOLD);
        long beat = (long) ((g.time - w.at + n.id % 7) / 5); boolean talk = mate != null && g.roll(n.id, beat) < .5;
        n.wantYaw = talk ? to(n, mate.x, mate.z) : (float) Math.atan2(-door[2], -door[3]) + (float) (g.roll(n.id, beat + 90) - .5) * 1.6f;
        if (talk && g.time > w.said && n.speech == null && mate.speech == null) { w.said = g.time + 9; say(n, w.police ? pick(n, "Are they nearly done in there?", "I only turned round for a second.") : pick(n, "Are they coming or what?", "I only turned round for a second.", "Can you see them yet?")); }
        return true;
    }
    /** Theirs to stand by when it's their shop. The police don't shoo them off like a passer-by. */
    public boolean standingBy(Npc n) { if (wrecks.isEmpty() || n.routine == null) return false; var s = city.storeAt(n.routine.postX, n.routine.postZ); return s != null && staff(n, s) && wrecks.stream().anyMatch(w -> w.shop.equals(s.id)); }
    private boolean staff(Npc n, dark.econ.Stores.Store s) { Routine r = n.routine; return s.manager == n.id || city.staffOf(s).contains(n.id) || r != null && r.schedule != Routine.Schedule.IDLE && r.onShift(g.state.hourOfDay()) && city.storeAt(r.postX, r.postZ) == s; }

    // ------------------------------------------------------------------ and then what
    private enum Then { LOOK, TELL, HEAR, FILM }
    /** The shock's over and nobody's chasing them. One more look, a word with whoever's next to them, the phone or not, and on with their day. */
    private static final class After { final float x, z; final long what; final java.util.ArrayDeque<Then> left = new java.util.ArrayDeque<>(); Then at; double until = -1, last; Npc to; boolean said; After(float x, float z, long what) { this.x = x; this.z = z; this.what = what; } }
    private final Map<Long, After> afters = new HashMap<>();
    /** Where the ones waiting outside last got to, and when. */
    private final Map<Long, double[]> stood = new HashMap<>();
    private void afterwards(Moment m) {
        Npc n = m.n; if (n.fearOf != 0 || afters.containsKey(n.id)) return;
        var s = city.storeAt(n.x, n.z); if (s != null && staff(n, s)) return;   // his shop, his mess
        Temperament t = Temperament.of(n); After a = new After(m.x, m.z, m.who); a.last = g.time;
        if (m.phase != Phase.STARE) a.left.add(Then.LOOK);
        if (t.objective != Temperament.Objective.WITHDRAW && g.roll(n.id, m.who * 7 + 1) < .7) a.left.add(Then.TELL);
        if (g.roll(n.id, m.who * 7 + 2) < (t.objective == Temperament.Objective.OBSERVE ? .75 : .15)) { if ((n.id & 1) == 0) a.left.addFirst(Then.FILM); else a.left.add(Then.FILM); }
        if (!a.left.isEmpty()) afters.put(n.id, a);
    }
    private void film(Npc n, boolean on) { n.filming = on; if (!on) n.phoneUp = 0; }
    public boolean settling(Npc n) { return afters.containsKey(n.id); }
    /** From the routine, each think. True: not back to normal yet. */
    boolean after(Npc n) {
        After a = afters.get(n.id); if (a == null) return false;
        if (n.fearOf != 0 || g.time - a.last > 25 || Math.hypot(n.x - a.x, n.z - a.z) > 22) { afters.remove(n.id); film(n, false); return false; }
        a.last = g.time;
        if (a.at == null || a.until > 0 && g.time >= a.until) {
            film(n, false); a.at = a.left.poll(); a.until = -1; a.said = false;
            if (a.at == null) { afters.remove(n.id); if (n.routine != null) n.routine.beatUntil = -1; return false; }
            double r = g.roll(n.id, a.what * 11 + a.at.ordinal());
            switch (a.at) {
                case LOOK -> a.until = g.time + 1.2 + 3.5 * r;
                case FILM -> a.until = g.time + 4 + 5 * r;
                case HEAR -> a.until = g.time + 2.8 + r;
                case TELL -> {
                    a.to = null; double d = 7;
                    for (Npc o : g.npcs) { double q = o.distTo(n); if (o != n && q < d && o.alive && o.loaded && !o.watch() && o.goal == Brain.Goal.CITY && o.duty == null && o.fearOf == 0 && o.restraint == 0 && o.seatFurniture == 0 && o.speech == null && o.phoneUp < .1f && !(afters.get(o.id) instanceof After x && (x.at == Then.TELL || x.at == Then.HEAR))) { d = q; a.to = o; } }
                    a.until = g.time + (a.to == null ? 0 : 7);
                }
            }
        }
        g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = to(n, a.x, a.z);
        switch (a.at) {
            case LOOK -> n.lastOutcome = "taking it in";
            case FILM -> { n.lastOutcome = "filming the damage"; n.filming = true; n.phoneUp = Math.min(1, n.phoneUp + .12f); }
            case HEAR -> {
                n.lastOutcome = "being told what happened"; if (a.to == null || !a.to.alive) { a.until = g.time; return true; } n.wantYaw = to(n, a.to.x, a.to.z);
                if (!a.said && g.time > a.until - 1.4) { a.said = true; g.ai.reply(n, saw(n, a) ? pick(n, "I saw it. The whole thing.", "I know. I was stood right here.") : pick(n, "No. I only heard it go.", "I wasn't even looking.", "Is anybody hurt?")); }
            }
            case TELL -> {
                n.lastOutcome = "asking who saw it"; if (a.to == null || !a.to.alive || a.to.fearOf != 0) { a.until = g.time; return true; }
                if (a.said) { n.wantYaw = to(n, a.to.x, a.to.z); return true; }
                if (n.distTo(a.to) > 1.8 && !city.life.travel(n, a.to.x + (n.x - a.to.x) / Math.max(.1f, n.distTo(a.to)) * 1.3f, n.y, a.to.z + (n.z - a.to.z) / Math.max(.1f, n.distTo(a.to)) * 1.3f, .5f)) return true;
                n.wantYaw = to(n, a.to.x, a.to.z); a.said = true; a.until = g.time + 3.4;
                say(n, saw(n, a) ? pick(n, "Did you see that? Just smashed it. Just like that.", "Tell me you saw that.") : pick(n, "Did you see who did that?", "What happened? Did you see it?"));
                // and whoever's being asked turns round and answers
                After b = afters.computeIfAbsent(a.to.id, k -> { After x = new After(a.x, a.z, a.what); x.last = g.time; return x; }); film(a.to, false); b.left.remove(Then.TELL); b.at = Then.HEAR; b.to = n; b.said = false; b.until = g.time + 3; a.to.nextThink = 0;
            }
        }
        return true;
    }
    private static boolean saw(Npc n, After a) { return n.memories.stream().anyMatch(k -> k.kind.equals("VANDALISM") && k.witnessed() && k.subject != 0 && k.eventId == -a.what); }
    private static boolean armed(Actor a) { return a != null && a.main() != null && !a.main().natural && a.main().damageType != null && !a.sheathed; }
    private boolean worksHere(Npc n) { var s = city.storeAt(n.x, n.z); return s != null && staff(n, s); }
    /** Something goes to pieces behind them. They turn round first and find out what it was after. */
    public void crash(Actor by, long incident, List<Npc> saw) {
        wreck(by);
        for (Npc o : g.npcs) {
            // on the police and nothing on: he looks round like anybody else, he just doesn't get a fright from it
            if (o != by && o.watch() && o.alive && o.loaded && !o.asleep() && o.fightTarget == 0 && o.duty == null && !saw.contains(o) && o.distTo(by) < 18 && (o.distTo(by) <= MUFFLED || g.vox.clear(o.x, o.eyeY(), o.z, by.x, by.eyeY(), by.z))) {
                o.duty = new Duty(Duty.Kind.MOVE_ASIDE, 0, o.x, o.z, to(o, by.x, by.z), false, g.time + takes(o, incident, 3, 1.8, 1.2, 2.6), "looking round at a noise"); o.nextThink = 0; continue;
            }
            if (o == by || saw.contains(o) || !o.alive || !o.loaded || !city.alarm.civilian(o) || city.roles.tight(o.id) || now.containsKey(o.id) || o.fearOf != 0) continue;
            double d = o.distTo(by);
            if (d > 18 || d > MUFFLED && !g.vox.clear(o.x, o.eyeY(), o.z, by.x, by.eyeY(), by.z) || already(o, -incident)) continue;
            Moment m = new Moment(o, null, Alarm.Step.UNEASY, -incident, by.x, by.y, by.z, Phase.HEARD, g.time);
            m.by = by.id; m.things = true; m.fromX = o.x; m.fromZ = o.z;
            m.phaseAt = m.head = g.time + takes(o, incident, 3, .4 + d * .01, .25, 1); m.until = m.phaseAt + takes(o, incident, 4, .7, .4, 1.4);
            now.put(o.id, m); heard++;
        }
    }
    /** The start of it: a flinch, and whatever comes out of their mouth. */
    private void racket(Moment m) {
        Npc n = m.n; Temperament t = Temperament.of(n); Actor by = g.actor(m.by);
        float d = by == null ? 9 : n.distTo(by);
        city.life.motives.feel(n, m.who, armed(by) || d < 4 ? Motives.Impact.MEDIUM : Motives.Impact.MEDIUM_LOW, d, 1);
        Faces.startle(g, n, t.fight >= .5f ? Faces.Mood.ANGRY : Faces.Mood.AFRAID, 4); n.startleAt = g.time; n.startleK = t.bravery == Temperament.Bravery.RESOLUTE ? .25f : .6f;
        if (worksHere(n)) say(n, pick(n, "Hey! HEY! Get away from that!", "What are you doing?! Stop!", "That's it, I'm calling the police!"));
        else if (t.flee < .5f || g.roll(n.id, m.who) < .5) say(n, pick(n, "Jesus!", "What the hell?!", "Whoa, whoa, whoa!", "What is " + he(m.by, "he", "she") + " doing?!"));
    }
    /** They know what it is now. Out, if they scare easily or it's close with something sharp. The nosy watch, the rest step off and ring. */
    private boolean enough(Moment m) {
        Npc n = m.n; Temperament t = Temperament.of(n); Actor by = g.actor(m.by);
        boolean near = by != null && by.alive && g.ai.canSee(n, by);
        if (near && (t.flee >= .5f || armed(by) && n.distTo(by) < 5 && t.bravery != Temperament.Bravery.RESOLUTE)) { ran++; done(n); n.fearOf = by.id; n.fearX = by.x; n.fearZ = by.z; n.fearSeenAt = g.time; n.hideSet = false; return false; }
        if (t.objective == Temperament.Objective.OBSERVE && !worksHere(n)) { stared++; m.phase = Phase.STARE; m.phaseAt = g.time; m.until = g.time + 3 + 3 * g.roll(n.id, 8); return true; }
        return false;
    }
    /** The fear of it, once each for the blow and the death. How much is down to how far off they're standing. */
    private void fright(Moment m) { city.life.motives.feel(m.n, m.who, m.killed || m.close ? Motives.Impact.HIGH : Motives.Impact.MEDIUM_HIGH, (float) Math.hypot(m.n.x - m.x, m.n.z - m.z), 1); }

    /** Somebody near them just screamed. They know where she is and nothing else. */
    /** What's going on in their head, for the checks. */
    public String of(Npc n) {
        Moment m = now.get(n.id); var l = spots.get(n.id); var s = new StringBuilder(m == null ? "nothing on their mind" : m.phase + " for " + Math.round(g.time - m.since) + " s, " + Math.round(m.until - g.time) + " s left"); s.append(calls.containsKey(n.id) ? ", rang" : "").append(afters.containsKey(n.id) ? ", settling" : "");
        if (l != null) for (double[] p : l) s.append(String.format(java.util.Locale.ROOT, ", saw step %.0f at %.0f, %.0f %.0f s ago", p[4], p[0], p[1], g.time - p[2])); return s.toString();
    }
    private boolean warned(Npc n, long what) { var w = warned.get(n.id); return w != null && g.time - w.getOrDefault(what, -99.0) < 60; }
    private void scream(Npc from, long by, long about) {
        screams++;
        if (g.sfx != null) g.sfx.voice(from.look.female ? "hurt.female" : "hurt.male", from.x, from.y + 1.6f, from.z, 1, 1.15f);
        for (Npc o : g.npcs) {
            if (o == from || o.id == by || guilty(o, from) || !city.alarm.civilian(o) || now.containsKey(o.id) || o.fearOf != 0) continue;
            double d = o.distTo(from);
            if (d > Alarm.SCREAM || d > MUFFLED && !g.vox.clear(o.x, o.eyeY(), o.z, from.x, from.eyeY(), from.z)) continue;
            Moment m = new Moment(o, null, Alarm.Step.NONE, from.id, from.x, from.y, from.z, Phase.HEARD, g.time);
            long what = from.id * 31 + (long) g.time;
            m.phaseAt = m.head = g.time + takes(o, what, 3, .45 + d * .01, .3, 1.2); m.until = m.phaseAt + takes(o, what, 4, 1.4, .8, 3);
            m.fromX = from.x; m.fromZ = from.z; now.put(o.id, m); heard++;
            if (warned.size() > 3000) warned.clear();
            if (about != 0) warned.computeIfAbsent(o.id, k -> new HashMap<>()).put(about, g.time);
        }
    }
    /** It's their work she's screaming at. They don't come over to ask what's wrong. */
    private boolean guilty(Npc o, Npc from) { for (var e : g.gore.evidence) if (e.culprit == o.id && Math.hypot(e.x - from.x, e.z - from.z) < 25) return true; return false; }
    /** Where to look: at her, or at where she was stood if she's off down the road. Nobody jogs after a stranger to ask why she's running. */
    private boolean still(Moment m, Npc her) {
        boolean there = Math.hypot(her.x - m.fromX, her.z - m.fromZ) < 3;
        m.x = there ? her.x : m.fromX; m.z = there ? her.z : m.fromZ; return there;
    }

    // ------------------------------------------------------------------ every frame
    void update(float dt) {
        for (Moment m : new ArrayList<>(now.values())) if (!step(m, dt) && now.get(m.n.id) == m) { now.remove(m.n.id); done(m.n); if (m.things) afterwards(m); }
        phones(dt);
    }
    private void done(Npc n) { if (n.duty != null && WHY.equals(n.duty.why)) n.duty = null; n.kneeling = false; n.pace = 1; n.nextThink = 0; }
    private static float to(Npc n, float x, float z) { return (float) Math.atan2(-(x - n.x), -(z - n.z)); }

    private boolean step(Moment m, float dt) {
        Npc n = m.n;
        if (!n.alive || !n.loaded || n.reacting || n.ragdoll != 0 || n.restraint != 0 || n.fightTarget != 0 || g.time - n.cs.lastHurt < 1 && g.time - m.since > .1) return false;
        if (n.goal == Brain.Goal.FLEE || n.goal == Brain.Goal.HIDE) return false;
        // somebody's shooting now: this can wait. It used to be thrown away, and they'd already had that one, so nobody ever screamed at it
        if (city.firearms.shotsNear(n.x, n.z, CROSSFIRE, .3) > 0) {   // near him, that is. Two streets off he can still see what's at his feet
            if (m.phase != Phase.NOTICE || g.time - m.since > 8) return false;
            m.head += dt; m.until += dt; return true;
        }
        boolean own = n.duty != null && WHY.equals(n.duty.why);
        if (n.duty != null && !own || m.phase != Phase.NOTICE && m.phase != Phase.HEARD && !own) return false;   // somebody with a badge has other plans for them
        double t = g.time - m.phaseAt;
        float body = to(n, m.x, m.z);
        switch (m.phase) {
            case NOTICE -> {
                // still walking, not really: the feet slow down before the head's worked out why
                if (g.time < m.head) return true;
                n.pace = Math.max(.25f, 1 - (float) ((g.time - m.head) / Math.max(.2, m.until - m.head)) * .9f); gaze(n, body); if (n.nativeAction.startsWith("hold")) n.wantYaw = body;
                if (g.time >= m.until) sinksIn(m);
            }
            case REALISE -> { n.pace = .42f; gaze(n, body); if (g.time >= m.until) { if (m.things) return enough(m); if (m.by != 0) return danger(m); m.phase = Phase.SEARCH; m.phaseAt = g.time; m.until = g.time + .9 + .9 * g.roll(n.id, m.who + 3); if (m.step == Alarm.Step.UNEASY) return false; } }
            case SEARCH -> { gaze(n, n.yaw); Actor him = suspect(n); if (him != null) { from(m, him); return false; } if (g.time >= m.until) return decide(m); }
            case STARE -> { gaze(n, body); n.pace = .5f; if (g.time >= m.until) return false; }
            case HELP -> {
                gaze(n, body);
                boolean there = Math.hypot(n.x - m.x, n.z - m.z) < 1.5;
                if (there && !m.knelt) { m.knelt = n.kneeling = true; m.until = g.time + 5; say(n, m.close ? pick(n, "No. No, no, no. " + first(m.who) + "!", first(m.who) + "? " + first(m.who) + ", look at me. Look at me!", "Not you. Please, not you.") : pick(n, "Hey. Can you hear me?", "Come on. Come on, breathe.", "Stay with me. Stay with me!")); }
                if (m.knelt && m.close && t > 1) n.sobUntil = g.time + .3;
                if (g.time >= m.until) { if (m.knelt) say(n, m.close ? "Somebody help me!" : pick(n, "There's nothing. There's no pulse.", "Cold already. God.", "Gone. " + he(m.who, "He's", "She's") + " gone.")); return false; }
            }
            case FREEZE -> { gaze(n, body); n.startleAt = g.time - .02; n.startleK = .55f; if (g.time >= m.until) { run(m); return false; } }
            case HEARD -> {
                if (t < 0) return true;
                if (!own) turnTo(m);
                if (g.actor(m.who) instanceof Npc her) still(m, her);
                gaze(n, to(n, m.x, m.z));
                if (g.time >= m.until) return heardWhat(m);
            }
            case COMING -> {
                if (!(g.actor(m.who) instanceof Npc her) || !her.alive || g.time >= m.until) return false;
                boolean there = still(m, her); gaze(n, to(n, m.x, m.z));
                if (!there && Math.hypot(n.x - m.x, n.z - m.z) < 2.6) return false;
                if (!m.spoke && n.distTo(her) < 3.2f) { m.spoke = true; m.until = g.time + 3; say(n, pick(n, "What is it? What happened?", "Are you hurt? What's wrong?", "Hey. Hey, what did you see?", "Who's screaming? What's going on?")); }
            }
        }
        return true;
    }

    /** Called from the brain while it's their turn to move: where their feet go in each of these. */
    public boolean acting(Npc n) {
        Moment m = now.get(n.id);
        if (m == null || n.duty == null || !WHY.equals(n.duty.why)) return false;
        double t = g.time - m.phaseAt, d = Math.hypot(n.x - m.x, n.z - m.z);
        n.lastOutcome = m.phase.name().toLowerCase(java.util.Locale.ROOT) + " (" + WHY + ")";
        switch (m.phase) {
            case REALISE -> {
                n.wantYaw = to(n, m.x, m.z);
                // a step back, still looking at it. The steady ones stay put
                float dx = n.x - m.x, dz = n.z - m.z, l = Math.max(.1f, (float) Math.hypot(dx, dz)), bx = m.fromX + dx / l * .9f, bz = m.fromZ + dz / l * .9f;
                if (t > .25 && Temperament.of(n).bravery != Temperament.Bravery.RESOLUTE && !m.close && m.step != Alarm.Step.UNEASY && Math.hypot(n.x - m.fromX, n.z - m.fromZ) < .7 && g.vox.navigation.validPoint(bx, n.y, bz, q -> false)) g.ai.brain().travel(n, bx, n.y, bz, false, .15f);
                else g.ai.desire(n, AiSystem.A_HOLD);
            }
            case SEARCH -> {
                // over one shoulder, then the other
                g.ai.desire(n, AiSystem.A_HOLD); double u = t / Math.max(.3, m.until - m.phaseAt), side = (n.id & 1) == 0 ? 1 : -1;
                n.wantYaw = to(n, m.x, m.z) + (float) (side * (u < .5 ? 1.35 : -1.35));
            }
            case STARE -> { if (d > 3.2 && Temperament.of(n) == Temperament.CURIOUS) g.ai.brain().travel(n, m.x, m.y, m.z, false, 3); else { g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = to(n, m.x, m.z); } }
            case HELP -> { if (d > 1.45 && !m.knelt) g.ai.brain().travel(n, m.x + (n.x - m.x) / (float) Math.max(.1, d), m.y, m.z + (n.z - m.z) / (float) Math.max(.1, d), true, .35f); else { g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = to(n, m.x, m.z); } }
            case COMING -> { if (d > 2.4) g.ai.brain().travel(n, m.x, m.y, m.z, false, 2.2f); else { g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = to(n, m.x, m.z); } }
            default -> { g.ai.desire(n, AiSystem.A_HOLD); n.wantYaw = to(n, m.x, m.z); }
        }
        return true;
    }

    /** The head goes first and the rest of them follows. */
    private static void gaze(Npc n, float yaw) { n.aimYaw = n.yaw + Math.max(-1.1f, Math.min(1.1f, Actor.wrap(yaw - n.yaw))); }
    private void turnTo(Moment m) { m.n.duty = new Duty(Duty.Kind.MOVE_ASIDE, 0, m.n.x, m.n.z, to(m.n, m.x, m.z), false, g.time + 30, WHY); m.n.nextThink = 0; }

    // ------------------------------------------------------------------ it sinks in
    private void sinksIn(Moment m) {
        Npc n = m.n; Temperament t = Temperament.of(n);
        m.phase = Phase.REALISE; m.phaseAt = g.time; m.fromX = n.x; m.fromZ = n.z; m.until = g.time + (m.by != 0 ? takes(n, m.who, 5, .7, .4, 1.4) : takes(n, m.who, 5, 1.5, 1, 2.6)); turnTo(m);
        float d = (float) Math.hypot(n.x - m.x, n.z - m.z);
        if (m.things) { racket(m); return; }
        if (m.by != 0) { fright(m); saw(m); return; }
        city.life.motives.feel(n, m.who != 0 ? m.who : Float.floatToIntBits(m.x), m.close || m.step == Alarm.Step.PANICKED ? Motives.Impact.HIGH
                : m.step == Alarm.Step.UNEASY ? Motives.Impact.MEDIUM_LOW : m.s.fresh() > 0 ? Motives.Impact.MEDIUM_HIGH : Motives.Impact.MEDIUM, d, 1);
        city.alarm.count(m.step);
        if (m.step == Alarm.Step.UNEASY) { Faces.startle(g, n, Faces.Mood.DISGUSTED, 2); say(n, pick(n, "Is that blood?", "Somebody got hurt here.", "That's not paint, is it.", "What the hell happened here?", "That's fresh. That's still wet.")); return; }
        float fear = city.life.motives.fear(n);
        Faces.startle(g, n, fear > .5f ? Faces.Mood.TERRIFIED : t.fight >= .5f ? Faces.Mood.ANGRY : Faces.Mood.AFRAID, 5);
        if (fear > .35f && t.bravery != Temperament.Bravery.RESOLUTE) n.sobUntil = g.time + 1.1 + .5 * g.roll(n.id, 5);   // hand to the mouth
        boolean loud = switch (t) { case ANXIOUS, TIMID, CAUTIOUS, VOLATILE, CURIOUS, MEDIATOR -> true; default -> false; };
        if (!loud && !m.close) { say(n, pick(n, "Oh... oh no.", "Jesus.", "God. No.", "What in the...")); return; }
        String he = he(m.who, "he", "she");
        say(n, m.close ? first(m.who) + "!" : m.s.bodies() > 1 ? pick(n, "They're dead! They're all dead!", "Oh God! Oh God, all of them!") : m.s.bodies() == 0 ? m.s.limbs() > 0 ? pick(n, "That's an arm! Oh God, that's somebody's arm!", "What is that? What IS that?!") : pick(n, "There's blood everywhere!", "Oh God! Whose is that?!")
                : city.life.aid.saveable(g.actor(m.who) instanceof Npc v ? v : null) ? pick(n, "Oh my God! Are they breathing?", "They're bleeding! Somebody do something!", "Somebody help them! Please!")   // Simon: he was looking right at us, breathing, and she's telling the street he's dead
                : pick(n, "Oh my God! Oh my God!", he(m.who, "He's", "She's") + " dead! Oh God, " + he + "'s dead!", "Somebody! Somebody, please!", "No! No, no, no!"));
        scream(n, m.by, m.who);
    }

    /** It lands: that wasn't a shove. */
    private void saw(Moment m) {
        Npc n = m.n; Temperament t = Temperament.of(n); city.alarm.count(Alarm.Step.PANICKED);
        Faces.startle(g, n, t.fight >= .5f ? Faces.Mood.ANGRY : Faces.Mood.TERRIFIED, 6); n.startleAt = g.time; n.startleK = t.bravery == Temperament.Bravery.RESOLUTE ? .35f : .8f;
        boolean loud = switch (t) { case ANXIOUS, TIMID, CAUTIOUS, VOLATILE, CURIOUS, MEDIATOR, PROTECTIVE, ASSERTIVE -> true; default -> false; };
        String him = he(m.by, "He", "She"), them = he(m.who, "him", "her");
        if (!loud && !m.close) { say(n, pick(n, "Oh God.", "Jesus Christ.", "No. No, no.")); return; }
        Actor by = g.actor(m.by); boolean gun = by != null && dark.item.CityItems.firearm(by.main()), blade = !gun && by != null && by.main() != null && !by.main().natural;
        say(n, m.close ? first(m.who) + "! No!" : t.fight >= .5f || t.objective == Temperament.Objective.DEFEND ? pick(n, "Hey! HEY! Get off " + them + "!", "What are you doing?! Stop!")
                : gun ? him + " shot " + them + "! Oh my God!" : blade ? pick(n, him + " stabbed " + them + "! Oh my God!", him + "'s got a weapon!", "Oh my God! Somebody, help!") : pick(n, him + "'s killing " + them + "!", "Stop it! Stop it!"));
        scream(n, m.by, m.who);
    }

    /** He's right there and they saw him do it. Some can't move. The rest find they already are. */
    private boolean danger(Moment m) {
        Npc n = m.n; Temperament t = Temperament.of(n); Actor by = g.actor(m.by);
        if (by == null || !by.alive || !g.ai.canSee(n, by)) { m.by = 0; m.phase = Phase.SEARCH; m.phaseAt = g.time; m.until = g.time + takes(n, m.who, 6, 1.2, .7, 2.2); if (m.s == null) return aftermath(m); return true; }
        double d = n.distTo(by);
        if (t.bravery.factor <= .4f && d > 5 && g.roll(n.id, m.who * 13 + 4) < .3) { froze++; m.x = by.x; m.z = by.z; m.phase = Phase.FREEZE; m.phaseAt = g.time; m.until = g.time + takes(n, m.who, 7, 2.5, 1.5, 5); return true; }
        ran++; done(n); n.fearOf = by.id; n.fearX = by.x; n.fearZ = by.z; n.fearSeenAt = g.time; n.hideSet = false;
        return false;
    }
    /** He's gone. The one on the ground isn't: the same moment again, but about the body. */
    private boolean aftermath(Moment m) {
        for (Alarm.Scene s : city.alarm.lastScenes) if (s.about() == m.who) { Moment b = new Moment(m.n, s, m.step, m.who, s.x(), s.y(), s.z(), Phase.SEARCH, g.time); b.close = m.close; b.until = m.until; b.fromX = m.n.x; b.fromZ = m.n.z; now.put(m.n.id, b); return true; }
        return false;
    }

    /** Stood there with a weapon out, or red to the elbows. Nobody needs a detective for that. */
    Actor suspect(Npc n) {
        for (Actor a : g.actors()) {
            if (a == n || !a.alive || a.dummy || !(a == g.player || a instanceof Npc) || n.distTo(a) > 20 || a == g.player && g.notarget()) continue;
            if (a instanceof Npc o && (!o.loaded || o.watch() || o.soldier || o.role == Npc.Role.MEDIC)) continue;
            boolean armed = a.main() != null && !a.main().natural && a.main().damageType != null && !a.sheathed;
            if ((armed || a.bloodied >= .25f && !g.ai.bloodExplained(n, a)) && g.ai.canSee(n, a)) return a;
        }
        return null;
    }
    /** He's still here. Away from him first, the phone after. */
    private void from(Moment m, Actor him) {
        Npc n = m.n; remember(m, false); ran++;
        city.life.motives.feel(n, him.id, Motives.Impact.HIGH, n.distTo(him), 1);
        done(n); n.fearOf = him.id; n.fearX = him.x; n.fearZ = him.z; n.fearSeenAt = g.time; n.hideSet = false;
        n.speechUntil = g.time - 1; say(n, him.main() != null && !him.sheathed ? pick(n, he(him.id, "He's", "She's") + " still here! Run!", "Oh God. Oh God, it was " + he(him.id, "him", "her") + ".", "Stay away from me! Stay back!") : pick(n, "That's blood on " + he(him.id, "him", "her") + "...", "It was " + he(him.id, "him", "her") + ". It was " + he(him.id, "him", "her") + "!"));
    }

    // ------------------------------------------------------------------ what somebody like them does
    /** Their nerve and their nature against how scared they are, same sums the rest of their day runs on. */
    private boolean decide(Moment m) {
        Npc n = m.n; Temperament t = Temperament.of(n);
        float f = city.life.motives.fear(n), b = t.bravery.factor, bad = Math.min(1, m.s.severity() / 8), r = m.close ? 1 : .5f, danger = m.s.fresh() > 0 ? .5f : .2f;
        float flee = .10f + .65f * f + .30f * t.flee(n) - .25f * b + .10f * city.life.motives.stress(n) + (t.objective == Temperament.Objective.WITHDRAW ? t.bias : 0);
        float report = .10f + .45f * f + .25f * bad + .20f * r + .025f + (t.objective == Temperament.Objective.REPORT ? t.bias : 0);
        float help = Math.max(.15f + .35f * b + .30f * danger - .20f * f + (t.objective == Temperament.Objective.DEFEND ? t.bias : 0), .20f + .30f * r - .35f * f + .025f + (t.objective == Temperament.Objective.DEFUSE ? t.bias : 0));
        if (m.close && m.s.bodies() > 0) help += .3f;   // that's not a body, that's somebody they had lunch with
        if (m.s.bodies() == 0) help = 0;
        boolean kind = t.objective == Temperament.Objective.DEFEND || t.objective == Temperament.Objective.DEFUSE;
        if (help > flee && (help > report || kind && help > report - .2f)) { helped++;
            if (g.actor(m.who) instanceof Npc v && city.life.aid.take(n, v)) { remember(m, false); return false; }   // Simon: still breathing. Stop announcing the poor sod's dead
            remember(m, false); m.phase = Phase.HELP; m.phaseAt = g.time; m.until = g.time + 12; return true; }
        if (flee > report + .05f) {
            // the ones who'd rather not know: some lock up first, the rest are off, and neither's ringing anybody
            remember(m, t.objective == Temperament.Objective.WITHDRAW);
            if (g.roll(n.id, m.who * 13 + 4) < .3) { froze++; m.phase = Phase.FREEZE; m.phaseAt = g.time; m.until = g.time + 3 + 3 * g.roll(n.id, 6); say(n, Ways.line(n, "scene", "I can't. I can't.")); return true; }
            run(m); return false;
        }
        remember(m, t == Temperament.GUARDED);
        if (t.objective == Temperament.Objective.OBSERVE) { stared++; m.phase = Phase.STARE; m.phaseAt = g.time; m.until = g.time + 4 + 4 * g.roll(n.id, 8); say(n, Ways.line(n, "scene", "Is that... is that a body?")); return true; }
        // too rattled to stand next to it: they'll ring from round the corner. Anybody steadier rings from here
        if (t.flee >= .5f || f > .75f) { run(m); return false; }
        say(n, Ways.line(n, "scene", "I'm calling it in."));
        return false;
    }
    private void run(Moment m) {
        Npc n = m.n; ran++; done(n);
        n.fearOf = n.id; n.fearX = m.x; n.fearZ = m.z; n.fearSeenAt = g.time; n.hideSet = false;
        say(n, Ways.line(n, "scene", "I'm getting out of here."));
    }

    /** They heard her and that's all they've got. Some go to her, some go the other way, most stand there like the rest of us. */
    private boolean heardWhat(Moment m) {
        Npc n = m.n; Temperament t = Temperament.of(n);
        if (m.things) {
            Actor by = g.actor(m.by);
            // it's been smashed, and that's all they know. Whoever's stood there now might only be a customer
            if (n.memories.stream().noneMatch(k -> k.eventId == -m.who && k.witnessed())) {
                boolean theirs = worksHere(n);
                Memory k = new Memory("VANDALISM", 0, 0, rpg.world.Places.jurisdiction(m.x, m.z), g.state.minutes, theirs ? .8f : .5f, "witnessed", -m.who, 0, theirs ? "found the shop smashed up" : "found something smashed up");
                k.witness = n.id; k.withheld = !theirs && g.roll(n.id, m.who + 9) > .35;   // most people reckon somebody else has rung
                n.remember(k, Npc.MEMORIES);
            }
            if (by != null && by.alive && g.ai.canSee(n, by)) { sinksIn(m); return true; }
            say(n, pick(n, "What was that?", "Something broke.", "Did you hear that?")); return false;
        }
        city.life.motives.feel(n, m.who, Motives.Impact.MEDIUM_LOW, (float) Math.hypot(n.x - m.x, n.z - m.z), 1);
        if (t.flee >= .5f) { n.fearOf = n.id; n.fearX = m.x; n.fearZ = m.z; n.fearSeenAt = g.time - 8; n.hideSet = false; say(n, pick(n, "What was that? No. Nope.", "I don't want to know. I don't want to know.", "Somebody's screaming. Go, just go.")); return false; }
        switch (t.objective) {
            case OBSERVE, DEFEND, DEFUSE -> { m.phase = Phase.COMING; m.phaseAt = g.time; m.until = g.time + 10; Faces.react(g, n, Faces.Mood.THINKING, 3); return true; }
            default -> { say(n, pick(n, "What? What is it?", "Who's that screaming?", "What's going on over there?", "Everything alright?")); return false; }
        }
    }

    // ------------------------------------------------------------------ what they'll say about it later
    private void remember(Moment m, boolean keepsQuiet) {
        long id = 0; Gore.Kind best = null;
        for (var e : g.gore.evidence) if ((e.source == m.who || m.who == 0 && Math.hypot(e.x - m.x, e.z - m.z) < 1) && (best == null || e.kind == Gore.Kind.BODY || e.kind == Gore.Kind.LIMB && best == Gore.Kind.BLOOD)) { best = e.kind; id = e.id; }
        String what = m.s.bodies() > 0 ? "a body" : m.s.limbs() > 0 ? "a severed limb" : "blood";
        for (Memory k : m.n.memories) if (k.kind.equals("MURDER") && k.victim == m.who && k.witnessed() && (k.subject != 0 || k.detail.endsWith(what))) return;   // one death, one call
        Memory k = new Memory("MURDER", 0, m.who, rpg.world.Places.jurisdiction(m.x, m.z), g.state.minutes, 1, "witnessed", id, 0, "found " + what);
        k.withheld = keepsQuiet; m.n.remember(k, Npc.MEMORIES);
        g.state.commit("EvidenceFound", m.n.id, m.who, k.jurisdiction, 0, String.format("%s at (%.1f, %.1f)", what, m.x, m.z));
    }

    // ------------------------------------------------------------------ the phone
    /** What they tell whoever picks up. In the brain's hands: when, how long, and whether it goes through. Null: nothing new to say. */
    public String onThePhone(Npc n, Memory m, double in) {
        calls.put(n.id, g.time);
        if (m.kind.equals("VANDALISM") && m.subject == 0) return in < 3.8 ? m.detail.contains("shop") ? "Police? Somebody's just smashed my shop up." : "Police? Something's just been smashed to bits here." : pick(n, "No, I didn't see who did it. I only heard it go.", "I had my back to it. Just send somebody.");
        if (!m.kind.equals("MURDER")) return null;
        if (m.subject != 0) return in < 3.8 ? "Police! " + he(m.victim, "A man", "A woman") + " just got killed, right in front of me!" : pick(n, "I saw " + he(m.subject, "him", "her") + ". I saw " + he(m.subject, "his", "her") + " face.", "I don't know where " + he(m.subject, "he", "she") + " went! Just send somebody!", "Yes, I saw it. I saw all of it.");
        String he = he(m.victim, "He's", "She's"), man = he(m.victim, "a man", "a woman");
        if (in < 3.8) return m.detail.endsWith("body") ? pick(n, "Police? There's " + man + " on the ground. " + he + " not moving.", "Hello? There's " + man + " lying in the street. I think " + he.toLowerCase(java.util.Locale.ROOT) + " dead.", "I need the police. I just found somebody. There's so much blood.")
                : m.detail.endsWith("limb") ? "Police? There's an arm. Just an arm. No, I'm not joking!" : pick(n, "There's blood all over the pavement. Somebody's badly hurt.", "Police? There's a lot of blood here and nobody in it.");
        return m.detail.endsWith("body") ? pick(n, "No, I didn't see who. " + he + " just lying there.", "No. No, I'm not touching anything.", "I don't know! I just came round the corner!") : pick(n, "No, there's nobody here. That's why I'm calling.", "I don't know whose it is!");
    }
    private void phones(float dt) {
        for (Iterator<Map.Entry<Long, Double>> it = calls.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (!(g.actor(e.getKey()) instanceof Npc n) || !n.alive) { it.remove(); continue; }
            boolean on = g.time - e.getValue() < .2 && !n.reacting;
            if (on) { n.phoneEar = true; n.phoneUp = Math.min(1, n.phoneUp + dt * 8); }   // the street takes a bit back every frame, hence 8
            else if (n.phoneUp <= .05f) { n.phoneEar = false; it.remove(); }
        }
    }
    /** It went through. Now somebody knows, and not a second before. */
    public void gotThrough(Npc n, Memory m) {
        rang++;
        // one call covers what he did to him: the stab and the killing aren't two phone calls
        for (Memory k : n.memories) if (k != m && k.victim == m.victim && k.subject == m.subject && k.pendingReport()) k.reported = true;
        if (m.kind.equals("MURDER") && m.subject == 0) city.alarm.reported(n, m);
        else if (m.kind.equals("VANDALISM") && m.subject == 0) city.enforcement.anonymous(m.eventId, "somebody who heard it");
    }

    // ------------------------------------------------------------------ odds and ends
    private void say(Npc n, String line) { g.ai.say(n, line); }
    private static String pick(Npc n, String... lines) { return lines[(int) Math.floorMod(n.id * 31 + 7, (long) lines.length)]; }
    private String first(long who) { return g.nameOf(who).split(" ")[0]; }
    private String he(long who, String him, String her) { return g.actor(who) instanceof Actor a && a.look != null && a.look.female ? her : him; }
}
