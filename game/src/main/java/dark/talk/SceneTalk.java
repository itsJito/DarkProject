package dark.talk;

import dark.City;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.audio.SpeechTrack;

/**
 * Hoodie, here go your one call: say(who, to, line, seconds). You, him, whoever, player included, both ends. Same bubble, mouth and hands as the block.
 * The street don't get a vote: nobody picks these people, shrinks 'em, talks over 'em or moves 'em till the line's done.
 */
public final class SceneTalk {
    private static final class Line { final Actor who, to; final double from, till; final boolean scene; double eyes = -1, theirs = -1; Line(Actor who, Actor to, double from, double till, boolean scene) { this.who = who; this.to = to; this.from = from; this.till = till; this.scene = scene; } }
    /** Past this the neck's done and the feet gotta help, down to here (rad). */
    private static final float NECK = 1.1f, EASY = .6f;

    private final Rpg g; private final City city; private final Map<Long, Line> on = new LinkedHashMap<>();
    SceneTalk(Rpg g, City city) { this.g = g; this.city = city; }

    /** to: null says it to nobody. seconds: how long it's up, 0 is long enough to read. A long line in a short time gets said quicker. */
    public void say(Actor who, Actor to, String line, double seconds) { say(who, to, line, seconds, Npc.Voice.SAY); }
    public void say(Actor who, Actor to, String line, double seconds, Npc.Voice how) {
        if (who == null || !who.alive || line == null || line.isBlank()) return; if (to == who) to = null;
        var t = new SpeechTrack(line, who.id, g.time); double typed = t.duration() - .65; if (seconds <= 0) seconds = Math.max(2.2, typed + 1.2); else if (typed > seconds * .8) t = new SpeechTrack(line, who.id, g.time, seconds * .8 / typed);
        var l = new Line(who, to, g.time, g.time + seconds, city.story.stage.on()); on.put(who.id, l); who.speech = line; who.speechTrack = t; who.speechAt = g.time; who.speechUntil = who.scripted = l.till; who.voice = how; who.reply = null;
        if (who instanceof Npc n) n.dialogueSource = null; swallow(who); turn(l);
    }
    /** Your big line, and she's bitin' a sandwich in the closeup. Swallow first. */
    private void swallow(Actor who) { if (who instanceof Npc n && n.routine != null) n.routine.eatingUntil = -1; if (who.working != null && (who.working.action.equals("eat") || who.working.action.equals("drink"))) g.interact.cancel(who, "talking"); }
    /** A move to go with it: LAUGH, POINT, SHRUG, NOD, any of 'em. */
    public void gesture(Actor who, Npc.Reply how) { if (who != null) { who.reply = how; who.replyAt = g.time; } }
    /** Still got the floor? */
    public boolean talking(Actor who) { return who != null && on.containsKey(who.id); }
    public boolean talking() { return !on.isEmpty(); }
    /** Shut him up mid-word. What he got out hangs there half a second, so you see it was cut and not finished. */
    public void cut(Actor who) {
        Line l = who == null ? null : on.remove(who.id); if (l == null) return; rest(l); String got = who.speechTrack.prefix(g.time).strip(); who.scripted = g.time + .5; if (got.isEmpty()) { who.speech = null; return; }
        if (got.length() < who.speechTrack.text.length()) got += "-"; who.speech = got; who.speechTrack = new SpeechTrack(got, who.id, g.time - 100); who.speechTrack.cursor = who.speechTrack.beats.size(); who.speechAt = g.time - 100; who.speechUntil = g.time + .5;
    }
    public void cut() { for (Line l : List.copyOf(on.values())) cut(l.who); }
    /** Talkin' or bein' talked to: the street leaves 'em be. */
    public boolean has(Actor a) { if (a == null) return false; if (a.staged || a.scripted > g.time && a.scripted < g.time + 60) return true; for (Line l : on.values()) if (l.who == a || l.to == a) return true; return false; }
    /** Everybody with words up right now, the one that's fadin' too. */
    public List<Actor> speakers() { var l = new ArrayList<Actor>(); for (Line x : on.values()) l.add(x.who); for (Actor a : fading) if (!l.contains(a)) l.add(a); return l; }
    private final Set<Actor> fading = new LinkedHashSet<>();

    /** Heads go to whoever's talkin' and whoever's listenin'. The script says look someplace else after, the script wins. */
    private void turn(Line l) { if (l.to == null) return; l.eyes = look(l.who, l.to, l, l.eyes); l.theirs = look(l.to, l.who, l, l.theirs); }
    private double look(Actor a, Actor at, Line l, double mine) {
        if (mine >= 0 && a.glanceAt != mine) return mine;
        if (mine < 0) { a.glance(g.time, at.x, at.z, (float) (l.till - g.time + .5)); mine = g.time; } else { a.glanceX = at.x; a.glanceZ = at.z; }
        float yaw = (float) Math.atan2(-(at.x - a.x), -(at.z - a.z)), off = Actor.wrap(yaw - a.yaw);
        if (Math.abs(off) > NECK && !city.story.stage.turn(a, yaw - Math.signum(off) * EASY) && a instanceof Npc n && !n.staged && n.duty == null && Math.hypot(n.vx, n.vz) < .3) n.wantYaw = yaw;
        return mine;
    }
    private void rest(Line l) { fading.add(l.who); if (l.who.glanceAt == l.eyes) l.who.glanceFor = Math.min(l.who.glanceFor, (float) (g.time - l.who.glanceAt + .55)); if (l.to != null && l.to.glanceAt == l.theirs) l.to.glanceFor = Math.min(l.to.glanceFor, (float) (g.time - l.to.glanceAt + .55)); }
    private boolean gone(Actor a) { return a == null || !a.alive || a != g.player && g.actor(a.id) != a; }

    void update() {
        for (var it = on.values().iterator(); it.hasNext(); ) {
            Line l = it.next();
            // scene's over, he's gone, or somebody loaded a save: it never happened
            if (gone(l.who) || l.from > g.time || l.scene && !city.story.stage.on()) { it.remove(); l.who.speech = null; l.who.scripted = -1; rest(l); fading.remove(l.who); continue; }
            if (g.time >= l.till) { it.remove(); rest(l); l.who.speech = null; fading.remove(l.who); continue; }
            if (l.to == null || !gone(l.to)) turn(l);
        }
        fading.removeIf(a -> { boolean out = a.speech == null || g.time >= a.speechUntil || a.speechUntil > g.time + 60; if (out) a.speech = null; return out; });
    }
}
