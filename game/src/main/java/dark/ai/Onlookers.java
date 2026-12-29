package dark.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import dark.social.Temperament;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.AiSystem;
import rpg.ai.Brain;
import rpg.ai.Npc;

/**
 * People stop and stare. Whenever the city has something worth gawping at - a body or someone hurt on the pavement, a
 * person being cuffed, police working a scene - the loose residents near it drift over and stand round it at a safe
 * distance, some with their phones up filming, muttering about what they can actually see. Nothing here is scripted:
 * the spectacles are read each second from the systems that own them (EMS scenes, restraints, live investigations),
 * and who turns up is down to the street: rain and the small hours thin the crowd, the quiet sort keep walking, the hurt
 * and the frightened stay away, people already busy stay busy. Gunfire anywhere near scatters the lot.
 */
public final class Onlookers {
    /** What there is to look at: where, what kind, who it's about (0: nobody in particular). */
    public record Spectacle(long key, String kind, float x, float y, float z, long subject) {}

    /** Who they are in the crowd at a fight. Filmed fights say somebody nearly always steps in or shouts stop, the ones egging it on are the odd two, and somebody's always leaving. */
    public enum Part { WATCH, FILM, CHEER, STOP, BACK, LEAVE }
    /** For the checks: how the crowds have split up. */
    public final Map<Part, Integer> parts = new java.util.EnumMap<>(Part.class);
    private Part part(Npc n, Spectacle s, boolean films) {
        Temperament t = Temperament.of(n); double roll = g.roll(n.id * 13, s.key()); int loud = 0; for (Watch w : watching.values()) if (w.s.key() == s.key() && w.part == Part.CHEER) loud++;
        if (roll < .12 + .25 * t.flee) return Part.LEAVE;
        if (t.objective == Temperament.Objective.DEFUSE || t.objective == Temperament.Objective.DEFEND || t.objective == Temperament.Objective.REPORT && roll > .6) return Part.STOP;
        if (t.flee >= .5f) return Part.BACK;
        if (loud < 2 && !films && (t.fight >= .5f || "restless".equals(n.routine.trait) || "cheerful".equals(n.routine.trait)) && roll > .45) return Part.CHEER;
        return films ? Part.FILM : roll > .75 ? Part.BACK : Part.WATCH;
    }

    /** One gawper: what they're watching, where they stand, when they came and when they'll lose interest. */
    static final class Watch {
        Spectacle s; float x, z; final double since; double until; final boolean films;
        boolean spoke, arrived; double cheer = -1; Part part = Part.WATCH;
        Watch(Spectacle s, float x, float z, double since, double until, boolean films) { this.s = s; this.x = x; this.z = z; this.since = since; this.until = until; this.films = films; }
    }

    /** How near something must be to draw a crowd; how close the crowd stands; the most at one thing. */
    public static final float DRAW = 28, RING = 7.5f, RING_SPREAD = 3.5f;
    public static final int MAX_AT_ONE = 7;

    private final Rpg g;
    private final Map<Npc, Watch> watching = new HashMap<>();
    private final Map<Long, Double> calmFrom = new HashMap<>();
    private double nextLook;
    /** For the checks: say who comes, who goes, and why. */
    public static boolean trace;
    /** A fire worth crossing the road for. It keeps its key while it spreads, so the crowd doesn't re-introduce itself every second. */
    static final class Blaze { long key; float x, y, z; int cells; double seen; }
    private final List<Blaze> blazes = new ArrayList<>();
    private long blazeKeys;
    /** How far back a crowd stands from a fire: past where the heat sends them running, or they'd yo-yo all night. */
    static final float HEAT = 13;
    /** The spectacles found at the last look (the checks read them). */
    public final List<Spectacle> spectacles = new ArrayList<>();
    /** Totals for the checks: people drawn in, people filming, crowds scattered by gunfire, lines said. */
    public long drawn, filmed, scattered, lines;
    /** Where and when a gun last went off (set by the firearms). */
    public double shotAt = -99; public float shotX, shotZ;

    public Onlookers(Rpg g) { this.g = g; }

    /** A save was loaded: there's nothing to look at any more. */
    public void forget() { for (Npc n : watching.keySet()) { n.filming = false; n.phoneUp = 0; } watching.clear(); calmFrom.clear(); blazes.clear(); spectacles.clear(); nextLook = 0; shotAt = -99; }

    public boolean watching(Npc n) { Watch w = watching.get(n); return w != null && g.time >= w.since; }
    /** Watching from their place in the ring (not still on the way to it). */
    public boolean settled(Npc n) { Watch w = watching.get(n); return w != null && w.arrived; }
    /** They've got something better to do than stand there. */
    public void leave(Npc n) { if (watching.remove(n) != null) { n.filming = false; n.phoneUp = 0; if (n.routine != null) n.routine.beatUntil = -1; } }
    /** How far back they stand. Nobody watches a slapping match from across the road. */
    private static float ring(Spectacle s) { return s.kind().equals("row") || s.kind().equals("fight") ? 4.4f : RING; }
    /** What they're gawping at and from where, for the checks. */
    public String where(Npc n) { Watch w = watching.get(n); return w == null ? "-" : String.format("%s at (%.1f, %.1f) from (%.1f, %.1f)", w.s.kind(), w.s.x(), w.s.z(), w.x, w.z); }
    public int crowd(long key) { int k = 0; for (Watch w : watching.values()) if (w.s.key() == key) k++; return k; }

    /** A gun went off: anyone gawping within earshot drops it and gets out of there. */
    public void shot(float x, float z) { shotAt = g.time; shotX = x; shotZ = z; }

    public void update(float dt) {
        if (g.city == null) return;
        // gunfire scatters the crowd: everyone within 40 m of the shot runs, and nobody comes back to look for a while
        if (g.time - shotAt < 0.5) {
            for (var it = watching.entrySet().iterator(); it.hasNext();) {
                var e = it.next(); Npc n = e.getKey();
                if (Math.hypot(n.x - shotX, n.z - shotZ) > 40) continue;
                n.phoneUp = 0; n.filming = false;
                if (g.roll(n.id, (long) (g.time * 10)) < 0.5) { g.ai.say(n, pick(n, "Gun! Get down!", "Shit, they're shooting!", "Go, go, go!", "Run!")); lines++; }
                if (n.routine != null) n.routine.beatUntil = -1;
                it.remove(); scattered++;
                calmFrom.put(n.id, g.time + 45);
            }
        }
        if (g.time >= nextLook) { nextLook = g.time + 1; look(); }
        for (var it = watching.entrySet().iterator(); it.hasNext();) {
            var e = it.next(); Npc n = e.getKey(); Watch w = e.getValue();
            boolean gone = spectacles.stream().noneMatch(s -> s.key() == w.s.key());
            if (!n.alive || !n.loaded || n.goal != Brain.Goal.CITY || n.fightTarget != 0 || n.fearOf != 0 || n.duty != null || g.time > w.until || gone) {
                n.filming = false;
                if (trace) System.out.printf("      (crowd) %.1f %s off again after %.1f s: goal %s, duty %s, fears %d, fighting %d, bored %b, nothing left to see %b, %s%n", g.time, n.name, g.time - w.since, n.goal, n.duty == null ? "none" : n.duty.why, n.fearOf, n.fightTarget, g.time > w.until, gone, n.lastOutcome);
                if (gone && g.time > w.since && !w.s.kind().equals("body") && !w.s.kind().equals("hurt") && n.alive && n.goal == Brain.Goal.CITY && g.roll(n.id, w.s.key()) < 0.35) { g.ai.say(n, pick(n, "Show's over, I suppose.", "Right. Well.", "Glad that's done.")); lines++; }
                if (n.routine != null) n.routine.beatUntil = -1;
                it.remove();
                continue;
            }
            n.phoneUp = n.filming ? Math.min(1, n.phoneUp + dt * 3) : Math.max(0, n.phoneUp - dt * 4);
        }
    }

    /**
     * Called from the routine each think (CityLife.act): a gawper walks to their spot and stands facing what they came to
     * see. True: the routine is held for it.
     */
    public boolean hold(Npc n) {
        Watch w = watching.get(n);
        if (w == null || g.time < w.since) return false;   // hasn't caught their eye yet
        float d = (float) Math.hypot(n.x - w.x, n.z - w.z);
        if (d > 1.1f) {
            g.ai.brain().travel(n, w.x, w.s.y(), w.z, false, 0.8f);   // (true only once they're there)
            if (n.routine != null) n.routine.doing = "going to see what's happening";
            return true;
        }
        g.ai.desire(n, AiSystem.A_HOLD);
        n.wantYaw = (float) Math.atan2(n.x - w.s.x(), n.z - w.s.z());
        if (!w.arrived) { w.arrived = true; if (w.films && !n.filming) filmed++; n.filming = w.films; }
        if (n.routine != null) n.routine.doing = w.films ? "filming the " + noun(w.s) : "watching the " + noun(w.s);
        if (!w.spoke && g.time - w.since > 3 + (n.id % 5)) { w.spoke = true; w.cheer = g.time + 9 + 9 * g.roll(n.id * 5, w.s.key()); String l = w.s.kind().equals("row") ? row(n) : null; if (l == null) l = line(n, w); if (l != null) { g.ai.say(n, l); lines++; } }
        if (w.s.kind().equals("fight") && (w.part == Part.CHEER || w.part == Part.STOP) && g.time > w.cheer) cheer(n, w);
        // an argument gets a crowd too, Simon, and they got notes
        if (w.spoke && w.s.kind().equals("row") && w.part != Part.LEAVE && g.time > w.cheer && n.speech == null) { w.cheer = g.time + 10 + 10 * g.roll(n.id * 7, (long) g.time); String l = row(n); if (l != null) { g.ai.say(n, l); lines++; } }
        return true;
    }
    /** One mouth at a time back there, or don't nobody hear the argument. */
    private String row(Npc n) {
        for (Npc o : watching.keySet()) if (o != n && o.speech != null && o.speechUntil > g.time && o.distTo(n) < 9) return null;
        return g.city.banter.line("crowd.row", n, (Actor) null, false);
    }
    /** David, I had the whole ring clapping like it was fight night at the Garden. Two of them do that. One's yelling stop, the rest just look, like people do. */
    private void cheer(Npc n, Watch w) {
        boolean first = w.cheer < 0, stop = w.part == Part.STOP; w.cheer = g.time + 3.5 + 5 * g.roll(n.id, (long) g.time); if (first) return;
        n.reply = stop ? Npc.Reply.STOP : (n.id + (long) g.time) % 3 == 0 ? Npc.Reply.POINT : Npc.Reply.CLAP; n.replyAt = g.time;
        if (g.roll(n.id * 3, (long) g.time) > .6 || n.speech != null) return;
        String l = g.city.banter.line(stop ? "crowd.stop" : "crowd.cheer", n, (Actor) null, false); if (l == null) l = line(n, w); if (l != null) { g.ai.say(n, l); lines++; }
    }

    private static boolean armed(Actor a) { return a.main() != null && !a.sheathed; }

    private static String noun(Spectacle s) {
        return switch (s.kind()) { case "fight" -> "fight"; case "row" -> "argument"; case "body" -> "body"; case "hurt" -> "injured"; case "arrest" -> "arrest"; case "fire" -> "fire"; case "raid" -> "raid"; default -> "police"; };
    }

    /** What the street has to look at, from the systems that own it. */
    private void look() {
        spectacles.clear();
        var ems = g.city.ems;
        if (ems != null) for (var sc : ems.scenes.values()) {
            Actor first = null; boolean dead = false;
            for (long id : sc.casualties) { Actor a = g.actor(id); if (a != null) { if (first == null) first = a; dead |= !a.alive; } }
            if (first == null) continue;
            spectacles.add(new Spectacle(sc.id * 31 + 1, dead ? "body" : "hurt", sc.x, first.y, sc.z, first.id));
        }
        for (Npc n : g.npcs) if (n.alive && n.restraint != 0 && n.loaded) spectacles.add(new Spectacle(n.id * 31 + 2, "arrest", n.x, n.y, n.z, n.id));
        if (g.player.alive && g.player.restraint != 0) spectacles.add(new Spectacle(g.player.id * 31 + 2, "arrest", g.player.x, g.player.y, g.player.z, g.player.id));
        // a fight with nothing worse than fists in it: that's a show. A blade or a gun out and nobody stops to watch
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.fightTarget == 0 || n.watch() || n.soldier || n.goal != Brain.Goal.FIGHT) continue;
            Actor o = g.actor(n.fightTarget);
            if (o == null || !o.alive || o.id != g.player.id && !(o instanceof Npc) || n.distTo(o) > 4) continue;
            if (o instanceof Npc m && (m.watch() || m.soldier || m.fightTarget == n.id && m.id < n.id)) continue;   // (one fight, not two)
            if (armed(n) || armed(o) || g.time - Math.max(o.cs.lastHurt, n.cs.lastHurt) > 8) continue;   // and it isn't a fight till somebody's landed one
            spectacles.add(new Spectacle(Math.min(n.id, o.id) * 31 + 4, "fight", (n.x + o.x) / 2, n.y, (n.z + o.z) / 2, o.id));
        }
        // Simon: same key as the fight it might turn into, so nobody has to find their seat twice
        for (var r : g.city.life.quarrels.rows) if (r.step == Quarrels.Step.WORDS && r.hottest() > .5f || r.step == Quarrels.Step.BLOWS && spectacles.stream().noneMatch(s -> s.key() == Math.min(r.a.id, r.b.id) * 31 + 4))
            spectacles.add(new Spectacle(Math.min(r.a.id, r.b.id) * 31 + 4, r.step == Quarrels.Step.WORDS ? "row" : "fight", r.x(), r.a.y, r.z(), r.b.id));
        var enf = g.city.enforcement;
        if (enf != null) for (var in : enf.incidents.values()) if (enf.working(in)) {
            boolean near = false;
            for (var s : spectacles) if (Math.hypot(s.x() - in.x, s.z() - in.z) < 12) { near = true; break; }
            if (!near) spectacles.add(new Spectacle(in.id * 31 + 3, "police", in.x, rpg.world.Ground.at(in.x, in.z), in.z, in.victim));
        }
        for (Npc cop : g.city.raids.onShow()) spectacles.add(new Spectacle(cop.id * 31 + 6, "raid", cop.x, cop.y, cop.z, 0));
        fires();
        if (spectacles.isEmpty()) return;
        // it's on the move (somebody being walked to the car): the crowd shuffles round to keep its distance. standing there
        // while a bloke in cuffs gets marched through you isn't watching, it's a queue
        for (var e : watching.entrySet()) {
            Watch w = e.getValue(); Npc n = e.getKey();
            for (Spectacle now : spectacles) if (now.key() == w.s.key()) {
                w.s = now;
                double gap = Math.hypot(w.x - now.x(), w.z - now.z());
                float keep = now.kind().equals("fire") ? HEAT : ring(now) + (w.part == Part.BACK ? 2 : 0);
                if (gap >= keep - .5f && gap <= keep + RING_SPREAD + 3) break;
                float[] spot = spot(now, n, 0);
                if (spot != null) { w.x = spot[0]; w.z = spot[1]; w.arrived = false; }
                else if (gap < keep - 1.5f) w.until = g.time;   // nowhere to back off to: that'll do, off they go
                break;
            }
        }
        // the street, as it is: rain and the dead of night keep most people walking
        float rain = g.timeSystem.weather.rain;
        double hour = g.state.hourOfDay();
        float pull = (rain > 0.15f ? 0.35f : 1f) * (hour < 6 || hour >= 23 ? 0.4f : 1f);
        for (Spectacle s : spectacles) {
            int have = crowd(s.key()), cap = Math.max(1, Math.round(MAX_AT_ONE * pull));
            if (have >= cap) continue;
            for (Npc n : g.npcs) {
                if (have >= cap) break;
                if (!free(n) || Math.hypot(n.x - s.x(), n.z - s.z()) > DRAW || n.id == s.subject() || had(n, s) || !aware(n, s)) continue;
                // each person's own nature decides: the nosy come, the timid hang back
                double want = 0.5 * pull + (switch (n.routine.trait) { case "nosy" -> 0.4; case "talkative", "cheerful", "restless" -> 0.15; case "nervous", "wary" -> -0.3; default -> 0; });
                if (g.roll(n.id, s.key() * 7 + (long) (g.time / 20)) > want) continue;
                float[] spot = spot(s, n, have);
                if (spot == null) continue;
                double stay = 25 + 35 * g.roll(n.id, s.key());
                // each in their own time, and no two at once
                double from = g.time + .3 + 2.2 * g.roll(n.id, s.key() * 5 + 2) * g.roll(n.id, s.key() * 11 + 3) + have * .13;
                boolean films = g.roll(n.id ^ 0x5F, s.key()) < (s.kind().equals("body") ? 0.25 : s.kind().equals("fight") ? 0.4 : 0.45) && rain < 0.15f;
                Part part = s.kind().equals("fight") ? part(n, s, films) : films ? Part.FILM : Part.WATCH; films = part == Part.FILM; if (part == Part.LEAVE) stay = 5 + 5 * g.roll(n.id, s.key());
                if (part == Part.BACK) { float ox = spot[0] - s.x(), oz = spot[1] - s.z(), k = 1 + 2.2f / Math.max(.5f, (float) Math.hypot(ox, oz)); if (g.vox.navigation.validPoint(s.x() + ox * k, rpg.world.Ground.at(s.x() + ox * k, s.z() + oz * k), s.z() + oz * k, door -> false)) { spot[0] = s.x() + ox * k; spot[1] = s.z() + oz * k; } }
                Watch w = new Watch(s, spot[0], spot[1], from, from + stay, films); w.part = part; if (s.kind().equals("fight")) parts.merge(part, 1, Integer::sum); watching.put(n, w);
                if (n.routine != null) n.routine.beatUntil = -1;
                have++; drawn++; if (trace) System.out.printf("      (crowd) %.1f %s comes to see the %s, %.1f m off%n", g.time, n.name, noun(s), Math.hypot(n.x - s.x(), n.z - s.z()));
            }
        }
    }

    /** Burning buildings and trees, lumped into one fire per 14 m; and anybody unlucky enough to be alight. */
    private void fires() {
        for (Blaze b : blazes) b.cells = 0;
        for (var c : g.chemistry.active) {
            if (!rpg.world.FireSafety.uncontrolled(c)) continue;
            Blaze in = null;
            for (Blaze b : blazes) if (Math.hypot(b.x - c.x(), b.z - c.z()) < 14) { in = b; break; }
            if (in == null) { in = new Blaze(); in.key = ++blazeKeys * 31 + 5; in.x = c.x(); in.y = c.y(); in.z = c.z(); blazes.add(in); }
            in.cells++; in.seen = g.time;
        }
        blazes.removeIf(b -> g.time - b.seen > 4);   // embers for a few seconds isn't a new fire
        for (Blaze b : blazes) spectacles.add(new Spectacle(b.key, "fire", b.x, rpg.world.Ground.at(b.x, b.z), b.z, 0));
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.burnSince >= 0) g.city.life.motives.alight(n);
        if (g.player.alive && g.player.burnSince >= 0) g.city.life.motives.alight(g.player);
    }
    private Blaze blaze(long key) { for (Blaze b : blazes) if (b.key == key) return b; return null; }

    /** Free to stop and stare: out about the city, not working, not hurt or frightened, not already doing something. */
    private boolean free(Npc n) {
        if (g.city.alarm.shock.standingBy(n) || g.city.alarm.shock.settling(n)) return false;   // his own shop, or he was in there when it went. That's not a show
        if (g.city.compounds.of(n.id) != null || g.city.streetSales.of(n.id) != null) return false;   // they've got a place to mind, and it isn't a show when it's yours
        return n.alive && n.loaded && n.goal == Brain.Goal.CITY && n.routine != null && g.city.life.quarrels.of(n) == null && !g.city.alarm.shock.busy(n) && !"quiet".equals(n.routine.trait)
                && !watching.containsKey(n) && !n.watch() && !g.city.ems.onCrew(n) && n.duty == null && n.fightTarget == 0 && n.fearOf == 0 && n.ragdoll == 0 && n.restraint == 0
                && n.seatFurniture == 0 && n.smoking == null && n.drugAction == null && n.hp > 0.6f * n.maxHp()
                && g.time >= calmFrom.getOrDefault(n.id, -1.0) && g.time >= n.routine.eatingUntil
                && g.city.life.motives.choose(n) != Motives.Choice.RUN && !g.city.life.scenarios.busy(n) && !g.law.inCustody(n);
    }

    /** Been through it already and it wasn't a show to them. The nosy ones do come back. */
    private boolean had(Npc n, Spectacle s) {
        if (s.subject() != 0 && g.gore != null) for (var e : g.gore.evidence) if (e.source == s.subject() && e.culprit == n.id) return true;   // he did it. He's not coming back for a look
        if (s.kind().equals("police") && g.city.enforcement.incidents.get((s.key() - 3) / 31) instanceof dark.law.Enforcement.Incident in && in.truth() == n.id) return true;   // his own mess. He knows what's happened
        boolean there = s.kind().equals("police") && g.city.alarm.shock.been(n, -((s.key() - 3) / 31));   // stood right there when it was smashed
        return (there || s.subject() != 0 && g.city.alarm.shock.been(n, s.subject())) && (Temperament.of(n).objective != Temperament.Objective.OBSERVE || g.city.alarm.shock.suspect(n) != null); }
    /** They can see it from here, or there's somebody close by already stood staring. */
    private boolean aware(Npc n, Spectacle s) {
        if (g.vox.sight(n.x, n.eyeY(), n.z, s.x(), s.y() + .8f, s.z())) return true;
        for (var e : watching.entrySet()) if (e.getValue().s.key() == s.key() && e.getValue().arrived && e.getKey().distTo(n) < 4) return true;
        return s.kind().equals("fire") || s.kind().equals("raid");   // the noise does it
    }

    /** A place in the ring round it, on open ground with a clear view, not on anybody else's toes. */
    private float[] spot(Spectacle s, Npc n, int slot) {
        float base = (float) Math.atan2(n.x - s.x(), n.z - s.z());
        for (int k = 0; k < 8; k++) {
            float a = base + (k % 2 == 0 ? 1 : -1) * (k / 2) * 0.45f + (slot % 3 - 1) * 0.2f;
            Blaze fire = blaze(s.key());
            float r = (fire != null ? HEAT : ring(s)) + (float) g.roll(n.id + k, s.key()) * (ring(s) < RING ? 1.8f : RING_SPREAD);
            float x = s.x() + (float) Math.sin(a) * r, z = s.z() + (float) Math.cos(a) * r, y = s.y();
            if (g.city.raids.inside(x, z)) continue;   // in the yard with the shooting is not a spectator seat
            if (!g.vox.navigation.validPoint(x, y, z, door -> false) 
                    || !(fire != null ? g.vox.sightCell(x, y + 1.6f, z, (int) Math.floor(fire.x), (int) Math.floor(fire.y), (int) Math.floor(fire.z))
                        : g.vox.clear(s.x(), y + 1.2f, s.z(), x, y + 1.2f, z))) continue;
            boolean crowded = false;
            // back from this one shouldn't mean on top of the next one along
            for (Spectacle o : spectacles) if (o.key() != s.key() && Math.hypot(o.x() - x, o.z() - z) < (o.kind().equals("fire") ? HEAT : ring(o)) - 1) { crowded = true; break; }
            for (Watch w : watching.values()) if (Math.hypot(w.x - x, w.z - z) < 1.1) { crowded = true; break; }
            if (!crowded) return new float[]{x, z};
        }
        return null;
    }

    /** What they mutter, by what's in front of them and what the street is like. */
    private String line(Npc n, Watch w) {
        float rain = g.timeSystem.weather.rain;
        double hour = g.state.hourOfDay();
        if (w.s.kind().equals("row")) {
            if (w.films) return pick(n, "Wait for it. Wait for it.", "They're about to go. Look.");
            return switch (n.routine.trait) { case "nervous", "wary", "calm", "practical" -> pick(n, "Just walk away, both of you.", "Somebody's going to get hurt.", "Not in front of everybody, come on.");
                default -> pick(n, "Ten bucks says somebody swings.", "Oh, here we go.", "What's it even about?", "Uh-oh."); };
        }
        if (w.s.kind().equals("fight")) {
            boolean kids = switch (n.routine.trait) { case "nervous", "wary", "calm", "practical" -> true; default -> false; };
            Actor hit = g.actor(w.s.subject());
            if (hit != null && hit.hp < hit.maxHp() * 0.35f) return pick(n, "Okay, that's enough! " + cap(they(hit)) + "'s done!", "Somebody stop this!", "Get off " + them(hit) + "!");
            if (w.films) return pick(n, "Oh, I'm filming this.", "Get in closer, get in closer.", "Nobody's gonna believe this.", "World's dumbest fight, right here.");
            return kids ? pick(n, "Hey! Knock it off!", g.city.roles.tight(n.id) ? "Take it somewhere else!" : "Is anybody calling the police?", "Leave it, both of you!")
                    : pick(n, "Ohh, that landed.", "Hit back!", "My money's on the other one.", "What are they even fighting about?");
        }
        if (w.s.kind().equals("fire")) {
            Blaze b = blaze(w.s.key());
            if (rain > 0.3f) return pick(n, "Rain's not even touching it.", "Come on, rain. Do something useful for once.");
            if (b != null && b.cells > 12) return pick(n, "It's spreading. Look at it, it's spreading!", "That whole place is going up.", "Back up. Back up, it's getting bigger.");
            if (w.films) return pick(n, "You seeing this? It's just burning.", "Hang on, let me get the flames in.");
            if (hour < 6 || hour >= 22) return pick(n, "I could see it from down the road.", "Was anybody asleep in there?");
            return pick(n, "Is anybody in there?", "I can feel the heat from here.", "How does that even start?", "Did everybody get out?");
        }
        if (w.s.kind().equals("raid")) {
            if (w.films) return pick(n, "They're kicking the door in. I'm getting all of it.", "SWAT. Actual SWAT. On my street.", "Hold still, hold still... got it.");
            if (hour < 6 || hour >= 22) return pick(n, "Couldn't they do this in the morning?", "Woke the whole street up.");
            return pick(n, "I always knew there was something going on in there.", "Who lives there? Does anybody know who lives there?", "They've got a ram. You see the ram?", "I used to say hello to those people.", "About time somebody did something about that place.");
        }
        if (w.films) return pick(n, "I'm getting all of this.", "Hold on, I'm recording.", "This is going straight online.", "Somebody's gonna want this footage.");
        if (rain > 0.08f && g.roll(n.id, 3) < 0.4) return pick(n, "Standing in the rain for this...", "I'm getting soaked here.");
        if ((hour < 6 || hour >= 22) && g.roll(n.id, 4) < 0.4) return pick(n, "Middle of the night and this.", "Can't even sleep round here.");
        Actor who = w.s.subject() == 0 ? null : g.actor(w.s.subject());
        boolean onScene = false;
        for (Npc o : g.npcs) if (o.alive && (o.watch() || o.duty != null) && Math.hypot(o.x - w.s.x(), o.z - w.s.z()) < 10) { onScene = true; break; }
        return switch (w.s.kind()) {
            case "body" -> onScene ? pick(n, "They're not even covering " + them(who) + " up.", "That's somebody's kid, that.", hour < 6 || hour >= 20 ? "Christ. Right out in the street." : "Christ. In broad daylight.")
                    : pick(n, "Has anybody called it in?", "Is " + they(who) + "... is " + they(who) + " breathing?", "Somebody call someone!");
            case "hurt" -> who != null && who.hp < who.maxHp() * 0.3f ? pick(n, cap(they(who)) + "'s losing a lot of blood.", "Give " + them(who) + " some room!", cap(they(who)) + " needs a hospital, now.")
                    : pick(n, cap(they(who)) + "'s moving. That's good, right?", "What happened to " + them(who) + "?");
            case "arrest" -> who == g.player ? pick(n, "Hey, I've seen that one around.", "What'd they do?", "Must be something, if they're cuffing them.")
                    : who != null && who.hp < who.maxHp() * 0.6f ? pick(n, "Easy! " + cap(they(who)) + "'s already hurt!", "Look at the state of " + them(who) + ".")
                    : pick(n, "What'd " + they(who) + " do?", "They've got " + them(who) + " now.", "That's cuffs. That's serious.", "Wonder if " + they(who) + " did it.");
            default -> pick(n, "Cops everywhere.", "Did anybody see what happened?", "Something went down here.", "Whatever it was, it was bad.");
        };
    }

    private static boolean her(Actor a) { return a instanceof Npc n && n.look != null && n.look.female; }
    private static String they(Actor a) { return her(a) ? "she" : "he"; }
    private static String them(Actor a) { return her(a) ? "her" : "him"; }
    private static String cap(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    private String pick(Npc n, String... lines) { return lines[(int) ((n.id * 0x9E3779B97F4A7C15L >>> 33) + (long) (g.time / 30)) % lines.length]; }
}
