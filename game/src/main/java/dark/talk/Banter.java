package dark.talk;

import dark.City;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Brain;
import rpg.ai.Npc;
import rpg.render.Faces;

/**
 * Who's talkin', to who, and what they already said. Picks out the LineBook, runs a back-and-forth one line at a time and
 * drops it the second somethin' real happens. Officers trade what's in the case file, so eavesdrop on 'em: it's true.
 */
public final class Banter {
    /** How close you gotta be to hear it, how close they stand, how long a pair rests after (m, m, s). */
    static final float HEAR = 14, PAIR = 4.5f, EVERY = 40;
    /** You heard it, you ain't hearin' it again for a while. Same for whoever said it (s). */
    static final double PLAYER_HEARD = 480, SAID = 1200;

    private final Rpg g; private final City city; final News news;
    private final LineBook book = LineBook.book();
    private final Map<Long, Map<String, Double>> said = new HashMap<>(), told = new HashMap<>();
    private final Map<String, Double> heardAt = new HashMap<>();
    private final Map<Long, Double> talkedAt = new HashMap<>();
    private final java.util.SplittableRandom dice = new java.util.SplittableRandom(0x7A1C);
    private double next;
    /** Two people mid-conversation: whose go it is, and when. */
    static final class Chat { final Npc a, b; final List<String> says; final LineBook.Rule rule; int at = 1; double next; String now; boolean turned, going; float side = 1; double stalled, looked; Chat(Npc a, Npc b, List<String> says, LineBook.Rule rule) { this.a = a; this.b = b; this.says = says; this.rule = rule; } }
    private final List<Chat> chats = new ArrayList<>();
    /** For the checks. */
    public int conversations, finished, cut; public final List<String> heard = new ArrayList<>(); public final Map<String, Integer> used = new HashMap<>();

    public Banter(Rpg g, City city) { this.g = g; this.city = city; news = new News(g, city); light = new Spotlight(g, city, this); scene = new SceneTalk(g, city); }
    /** Who's got the street. */
    public final Spotlight light;
    /** Hoodie's: whoever a script put words in. */
    public final SceneTalk scene;
    boolean has(Chat c) { return chats.contains(c); }

    public Facts facts(Npc n, Actor o) { return new Facts(g, this, n, o); }
    /** Told somebody that today already. Can't have a runnin' gag with no memory. */
    boolean told(Npc n, String what) { var m = told.get(n.id); return m != null && g.state.minutes - m.getOrDefault(what, -1e9) < 1440; }

    // ------------------------------------------------------------------ pickin' one
    /**
     * The closest fit that ain't worn out. One step less exact gets a look-in now and then, or the landlord only ever talks rent.
     * must: somebody's standin' there waitin' on an answer, so whatever they said longest ago'll do.
     */
    public LineBook.Rule choose(String topic, Npc n, Facts f, boolean must, int most) { return choose(topic, n, f, must, most, false); }
    private LineBook.Rule choose(String topic, Npc n, Facts f, boolean must, int most, boolean bits) {
        List<LineBook.Rule> l = new ArrayList<>(); LineBook.Rule stale = null; double old = Double.MAX_VALUE; int top = -1;
        var mine = said.getOrDefault(n.id, Map.of());
        for (var r : book.topic(topic)) {
            if (r.says().size() > most || !r.fits(f)) continue;
            double till = Math.max(mine.getOrDefault(r.at(), -1e9) + SAID, heardAt.getOrDefault(r.at(), -1e9) + PLAYER_HEARD);
            if (till > g.time) { if (till < old) { old = till; stale = r; } continue; }
            l.add(r); top = Math.max(top, r.score());
        }
        if (l.isEmpty()) return must ? stale : null;
        if (bits && l.stream().anyMatch(r -> r.says().size() > 1)) { l.removeIf(r -> r.says().size() < 2); if (l.stream().anyMatch(r -> !echo(r))) l.removeIf(this::echo); top = l.stream().mapToInt(LineBook.Rule::score).max().orElse(top); }
        int best = top;
        int from = dice.nextInt(4) == 0 ? best - 1 : best; l.removeIf(r -> r.score() < from);
        return l.get(dice.nextInt(l.size()));
    }
    /** Three bits in one minute and every one of 'em went "And?". Not everybody can be the "And?" guy. */
    private final Map<String, Double> back = new HashMap<>();
    private boolean echo(LineBook.Rule r) { for (int i = 1; i < r.says().size(); i++) if (g.time - back.getOrDefault(r.says().get(i), -1e9) < 180) return true; return false; }
    private void spent(LineBook.Rule r, Npc n) {
        boolean caught = n.distTo(g.player) < 18 && !light.muted(n);   // no bubble, you ain't heard it
        if (caught) for (int i = 1; i < r.says().size(); i++) back.put(r.says().get(i), g.time);
        said.computeIfAbsent(n.id, k -> new HashMap<>()).put(r.at(), g.time);
        if (caught) heardAt.put(r.at(), g.time);
        if (r.sets() != null) told.computeIfAbsent(n.id, k -> new HashMap<>()).put(r.sets(), g.state.minutes);
        used.merge(r.at(), 1, Integer::sum);
    }
    /** One line, for when it's just the one. Null: nothin' worth sayin'. */
    public String line(String topic, Npc n, Actor o, boolean must) { return line(topic, n, facts(n, o), must); }
    public String line(String topic, Npc n, Facts f, boolean must) {
        if (SMALL.contains(topic)) for (Chat c : chats) if (c.a.distTo(n) < 7) return null;   // Simon, somebody's in the middle of a bit. Starin' can wait, glass can't
        var r = choose(topic, n, f, must, 1); if (r == null) return null;
        spent(r, n); return LineBook.fill(r.says().get(0), f);
    }

    // ------------------------------------------------------------------ back and forth
    /** Two of 'em stop on the street. If one of 'em saw a crime that's the news, else it's whatever's on they mind. */
    public boolean meet(Npc n, Npc p) {
        if (dice.nextInt(3) > 0) for (var m : n.memories) if (m.crime() && m.subject != p.id && m.victim != p.id) {
            String s = g.ai.rumors.news(n, m); if (g.time - n.lastSaid(s) < SAID || inChat(n) || inChat(p) || !air(n, p)) break;
            return open(n, p, List.of(s), null);
        }
        return start(n, p, "street");
    }
    /** Gets these two goin'. False if they got nothin', or somebody's already talkin' right there. */
    public boolean start(Npc a, Npc b, String topic) { return start(a, b, topic, facts(a, b)); }
    public boolean start(Npc a, Npc b, String topic, Facts f) {
        if (inChat(a) || inChat(b) || !air(a, b)) return false;
        // the bit beats "nice day" four times out of five, they was scorin' the same and I kept gettin' the weather
        boolean street = topic.equals("street"); var r = choose(topic, a, f, false, street ? 3 : 9, dice.nextInt(5) > 0); if (r == null) return false;   // three lines, then get out
        if (!open(a, b, r.says().stream().map(s -> LineBook.fill(s, f)).toList(), r)) return false;
        spent(r, a); return true;
    }
    private boolean open(Npc a, Npc b, List<String> says, LineBook.Rule rule) {
        g.ai.say(a, says.get(0));
        if (a.speech == null || a.speechAt != g.time) return false;   // somebody else just said it, or they ain't done with their last one
        // one line on its own still gets an answer, looked up when it's their turn and not now: a whole lot can happen in three seconds
        if (says.size() == 1) says = List.of(says.get(0), ANSWER);
        talkedAt.put(a.id, g.time); talkedAt.put(b.id, g.time); conversations++;
        face(a, b); note(a, says.get(0));
        Chat c = new Chat(a, b, says, rule); c.now = around(a, b); c.side = room(a, b); chats.add(c); light.offer(c); pace(c, a, b, 0); play(a, b, says.get(0), false);
        return true;
    }
    /** How long it's up, where he's lookin', and the quiet before the last one. */
    private void pace(Chat c, Npc who, Npc to, int i) {
        boolean joke = c.rule != null && c.says.size() > 1 && !c.turned, punch = joke && i == c.says.size() - 1; c.next = Spotlight.hold(who, punch) + (joke && i == c.says.size() - 2 ? Spotlight.BEAT : .2); light.speaks(who, to, punch); face(who, to);
        who.lookUntil = to.lookUntil = c.next + 1;
    }
    private void face(Npc who, Npc to) { who.lookAt = to.id; to.lookAt = who.id; who.lookUntil = to.lookUntil = who.speechUntil + 1; }
    /** Nobody stands square to who they talkin' to, that's a staredown. Feet off the line by this much, both to the same open side, head stays on the other one. */
    static final float OPEN = .66f;
    public float open(Npc n) { for (Chat c : chats) if (c.a == n || c.b == n) return OPEN * c.side * (c.a == n ? 1 : -1); return light.open(n); }
    /** Which side's got the room: not the wall, not whatever's parked there. +1 is to a's left lookin' at b. */
    float room(Npc a, Npc b) {
        float dx = b.x - a.x, dz = b.z - a.z, l = Math.max(.01f, (float) Math.hypot(dx, dz)), mx = (a.x + b.x) / 2, mz = (a.z + b.z) / 2, best = -99, side = 1;
        for (int s : (a.id & 1) == 0 ? new int[]{1, -1} : new int[]{-1, 1}) {
            float nx = s * dz / l, nz = -s * dx / l, free = 0; while (free < 8 && g.vox.sight(mx, a.y + 1, mz, mx + nx * (free + 1), a.y + 1, mz + nz * (free + 1))) free++;
            for (var o : g.objects.near(mx + nx * 2, mz + nz * 2, 1.6f)) if (Math.abs(o.y - a.y) < 1.5f) free -= 2;
            // room on both sides? Open up to whoever's standin' there, you don't show somebody your back
            if (g.player.distTo(a) < Spotlight.FAR && free > 1 && (g.player.x - mx) * nx + (g.player.z - mz) * nz > 0) free += 9;
            if (free > best) { best = free; side = s; }
        }
        return side;
    }
    /** One rule for a body, a fight and a cop: a clear line from your eyes to it. Walls count, whoever's behind 'em. */
    static boolean clear(Rpg g, Npc n, Actor o) { return g.vox.sight(n.x, n.eyeY(), n.z, o.x, o.y + (o.alive ? 1 : .5f), o.z); }
    /** They was on one thing and the street changed the subject. Just these two, not the whole town. */
    public boolean turned(Npc n) { for (Chat c : chats) if (c.a == n || c.b == n) return c.turned; return false; }
    public boolean inChat(Npc n) { for (Chat c : chats) if (c.a == n || c.b == n) return true; return false; }
    /** When whatever they're in is likely done. */
    public double until(Npc n) { for (Chat c : chats) if (c.a == n || c.b == n) return c.next + (c.says.size() - c.at) * 3.8; return n.speechUntil; }
    /** Nobody else mid-sentence right next to 'em. */
    private boolean air(Npc a, Npc b) { for (Npc x : g.npcs) if (x != a && x != b && x.loaded && x.speech != null && x.speechUntil > g.time && x.distTo(a) < 7) return false; return a.speech == null && b.speech == null; }
    private void note(Npc n, String s) { heard.add(n.name + ": " + s); if (heard.size() > 60) heard.remove(0); }

    public void update() {
        if (next > g.time + 13) next = g.time; if (gap > g.time + 40) gap = g.time;   // the clock went back: somebody loaded a save
        talkedAt.values().removeIf(t -> t > g.time); heardAt.values().removeIf(t -> t > g.time); back.values().removeIf(t -> t > g.time);
        scene.update(); light.update();
        for (var it = chats.listIterator(); it.hasNext(); ) {
            Chat c = it.next(); if (light.on == null && c.at < c.says.size()) light.offer(c);
            // a body don't wait for the end of the sentence
            if (!c.turned && g.time >= c.looked) { c.looked = g.time + .25; String w = around(c.a, c.b); if (("body".equals(w) || "fight".equals(w)) && !w.equals(c.now)) { c.next = Math.min(c.next, g.time); for (Npc n : List.of(c.a, c.b)) n.speechUntil = Math.min(n.speechUntil, g.time + .1); } }
            if (!free(c.a) || !free(c.b) || c.a.distTo(c.b) > 6 || c.next > g.time + 30) { it.remove(); cut++; continue; }
            if (light.walkedOut(c) && !c.going && c.at < c.says.size()) {
                c.going = true; light.left++; Npc end = c.at % 2 == 0 ? c.a : c.b; String bye = line("chat.left", end, end == c.a ? c.b : c.a, false); if (bye == null) { it.remove(); light.over(c); cut++; continue; }
                g.ai.reply(end, bye); note(end, bye); Spotlight.hold(end, false); it.remove(); cut++; continue;
            }
            if (g.time < c.next) { if (c.rule != null && !c.turned && c.at == c.says.size() - 1 && c.next - g.time < Spotlight.BEAT) light.hush(c); continue; }
            if (c.at == c.says.size() - 1 && !c.turned && light.stall(c)) { light.hush(c); continue; }
            Npc who = c.at % 2 == 0 ? c.a : c.b, to = who == c.a ? c.b : c.a; String s = c.says.get(c.at); Facts f = facts(who, to);
            // the street changed while they was talkin', so they talk about that instead. Once, or they never finish a sentence
            String now = around(c.a, c.b);
            if (now != null && !now.equals(c.now) && !c.turned) {
                Facts t = facts(who, to).with("tag", now); var r = choose("chat.interrupted", who, t, false, 9);
                if (r != null) { c.turned = true; c.now = now; turns++; spent(r, who); Chat was = c; c = swap(c, new Chat(who, to, r.says().stream().map(x -> LineBook.fill(x, t)).toList(), r), now); light.swapped(was, c); if (now.equals("body")) light.gasp(c); it = chats.listIterator(chats.indexOf(c) + 1); to = c.b; s = c.says.get(0); c.at = 0; f = t; }
            }
            // somebody dropped while they was talkin'. Whatever was funny ain't
            if (c.rule != null && c.says.size() > 2 && Boolean.TRUE.equals(f.apply("grave")) && !c.turned && !c.rule.about("grave", "hurt", "o.hurt", "grief", "o.grief", "robbed")) { it.remove(); cut++; continue; }
            if (s == ANSWER) { s = line("answer", who, f.with("asked", c.says.get(0).endsWith("?")), false); if (s == null) { it.remove(); finished++; continue; } }
            g.ai.reply(who, s); note(who, s); pace(c, who, to, c.at); boolean end = c.at == c.says.size() - 1; play(who, to, s, end && c.rule != null && c.says.size() > 1 && !c.turned);
            if (++c.at >= c.says.size()) { it.remove(); finished++; if (c.rule != null && c.rule.sets() != null && !Boolean.TRUE.equals(f.apply("grave"))) { gag = c.rule.sets(); gagBy = who; gagTo = to; gagAt = who.speechUntil + .3; } }
        }
        chime();
        if (g.time < next) return;
        next = g.time + .5; texts();
        // the best seat in the house, not the first two in the list
        Npc one = null, two = null; float top = 0;
        for (Npc a : g.npcs) {
            if (!a.loaded || a.distTo(g.player) > Spotlight.FAR || !atEase(a)) continue;
            for (Npc b : g.npcs) {
                if (b.id <= a.id || !b.loaded || a.distTo(b) > PAIR || !atEase(b)) continue;
                boolean cops = a.watch() && b.watch(); boolean stood = still(a) && still(b); if (!cops && (a.watch() != b.watch() || !stood && !passing(a, b))) continue;
                float w = light.on != null || !rested(a) || !rested(b) ? 0 : light.worth(a, b); if (w > top) { top = w; one = a; two = b; }
                else if (!cops && stood && !light.paired(a) && !light.paired(b) && a.distTo(b) < 3 && a.lookAt == b.id | b.lookAt == a.id) light.keep(a, b, 12);   // done talkin' ain't done standin' there
            }
        }
        if (one == null || g.time < gap) return; if (dice.nextInt(2) == 0) { Npc x = one; one = two; two = x; }
        if (!start(one, two, "street")) { talkedAt.put(one.id, g.time - EVERY + 8); return; }
        if (one.watch() && two.watch() || !still(one) || !still(two)) { stop(one, two); stop(two, one); } gap = until(one) + 5;
    }
    /** The phone goes and it's nobody you know. Three a day at the most, and the block watch only tells what really happened. */
    private void texts() {
        double h = g.state.hourOfDay(); if (h < 9 || h >= 21 || city.phone.device() == null || !g.player.alive) return;
        long slot = g.state.day() * 3 + (long) ((h - 9) / 4); if (slot == texted) return;
        if (texted < 0) { texted = slot; return; }   // you just got here, let folks breathe
        Npc by = null; for (Npc n : g.npcs) if (n.loaded && n.alive && (by == null || n.distTo(g.player) < by.distTo(g.player))) by = n; if (by == null) return;
        texted = slot; Facts f = facts(by, g.player).with("gang", false).with("uniform", false).with("grave", false).with("type", "plain");
        var r = choose("text", by, f, false, 2); if (r == null || r.says().size() < 2) return;
        spent(r, by); city.phone.message("text:" + slot, r.says().get(0), LineBook.fill(r.says().get(1), f));
    }
    private long texted = -1; private double gap;
    /** The little stuff. None of it's worth talkin' over somebody's punchline. */
    private static final java.util.Set<String> SMALL = java.util.Set.of("react.stare", "react.crouch", "react.jumping", "react.sprint", "react.follow", "react.undressed");
    public int turns;
    private Chat swap(Chat old, Chat with, String now) { with.turned = true; with.now = now; with.side = with.a == old.a ? old.side : -old.side; chats.set(chats.indexOf(old), with); return with; }
    /** The one thing goin' on right here nobody could talk past. Null: nothin'. */
    private String around(Npc a, Npc b) {
        boolean crew = Boolean.TRUE.equals(facts(a, b).apply("samecrew")); String l = null;
        for (Npc n : g.npcs) {
            if (!n.loaded || n == a || n == b) continue; float d = n.distTo(a);
            if (d < 18 && (!n.alive || city.recovery.isDowned(n)) && (clear(g, a, n) || clear(g, b, n))) return "body";   // canSee says no to anybody dead, so nobody ever saw a body
            if (d < 16 && n.alive && n.goal == Brain.Goal.FIGHT && n.fightTarget != 0 && clear(g, a, n)) l = "fight";
            else if (l == null && crew && !a.watch() && d < 11 && n.alive && n.watch() && clear(g, a, n)) l = "cop";
        }
        if (l != null) return l; var w = g.timeSystem == null ? null : g.timeSystem.weather; return w != null && w.rain > .4f && a.rainCover < .5f ? "rain" : null;
    }
    /** Who's talkin' closest to you, for the camera. Null: nobody. */
    public Npc[] talking() { Chat t = Spotlight.off ? null : light.on; if (t != null) return new Npc[]{t.a, t.b}; for (Chat c : chats) if (t == null || c.a.distTo(g.player) < t.a.distTo(g.player)) t = c; return t == null ? null : new Npc[]{t.a, t.b}; }
    private static final String ANSWER = "(answer)";
    private String gag; private Npc gagBy, gagTo; private double gagAt;
    /** Everybody in earshot heard that. Whoever's got the best comeback takes it, and most of the time nobody does. */
    private void chime() {
        if (gag == null || g.time < gagAt) return;
        String about = gag; gag = null; Npc best = null; LineBook.Rule top = null; Facts with = null;
        for (Npc n : g.npcs) if (n != gagBy && n != gagTo && n.loaded && n.distTo(gagBy) < 9 && atEase(n) && g.ai.canSee(n, gagBy)) {
            Facts f = facts(n, gagBy).with("gag", about); var r = choose("chime", n, f, false, 1); if (r != null && (top == null || r.score() > top.score())) { top = r; best = n; with = f; }
        }
        if (top == null) return;
        String s = LineBook.fill(top.says().get(0), with); g.ai.say(best, s); if (best.speech == null || best.speechAt != g.time) return;
        spent(top, best); note(best, s); best.lookAt = gagBy.id; gagBy.lookAt = gagTo.lookAt = best.id; best.lookUntil = gagBy.lookUntil = gagTo.lookUntil = best.speechUntil; play(best, gagBy, s, true);
    }
    /** The face and the hands. Whoever set it up looks like they mean it, whoever's hearin' it looks like they gotta live here. */
    private void play(Npc who, Npc to, String s, boolean punch) {
        boolean sad = Boolean.TRUE.equals(facts(who, to).apply("grave")); double t = Math.max(2, who.speechUntil - g.time);
        Faces.react(g, who, sad ? Faces.Mood.SAD : punch ? Faces.Mood.SMUG : s.endsWith("?") ? Faces.Mood.THINKING : s.endsWith("!") ? Faces.Mood.SURPRISED : Faces.Mood.DETERMINED, t);
        if (who.duty == null || who.duty.idle) { who.reply = sad ? Npc.Reply.NOD : s.endsWith("?") ? Npc.Reply.SHRUG : punch ? Npc.Reply.POINT : s.endsWith("!") ? Npc.Reply.ARGUE : Npc.Reply.NOD; who.replyAt = g.time; }
        if (sad || !punch) return;
        light.lands(who, to, city.relations.of(to.id, who.id) >= .2f || Boolean.TRUE.equals(facts(to, who).apply("samecrew")));
    }
    /** Officers on the move pull up for it, long as it takes. */
    private void stop(Npc n, Npc with) {
        var d = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, n.x, n.z, Float.NaN, false, Math.max(g.time + 7, until(n) + 3), "talking shop with " + with.name);
        d.target = with.id; d.idle = true; n.duty = d; n.legs = null; n.hasGoalPos = false; n.nextThink = 0;
    }
    boolean easy(Npc n) { return free(n) && !inChat(n) && (n.duty == null || n.duty.kind == rpg.ai.Duty.Kind.EVENT); }
    /** You run into people. Simon, nobody outside ever stood still next to nobody, so nobody ever said nothin'. Walkin', not runnin', on the sidewalk, and not every damn block. */
    private boolean passing(Npc a, Npc b) { return a.distTo(b) < 3.2f && strolls(a) && strolls(b); }
    private boolean strolls(Npc n) {
        if (n.duty != null || n.companionOf != 0 || n.carryBody != 0 || n.working != null || n.seatFurniture != 0 || Math.hypot(n.vx, n.vz) > 2 || g.time - talkedAt.getOrDefault(n.id, -1e9) < 300) return false;
        int under = g.vox.block((int) Math.floor(n.x), (int) Math.floor(n.y - .1f), (int) Math.floor(n.z)); return under != rpg.world.Blocks.ASPHALT && under != rpg.world.Blocks.CROSSWALK;
    }
    private static boolean still(Npc n) { return Math.hypot(n.vx, n.vz) < .35; }
    public boolean rested(Npc n) { return g.time - talkedAt.getOrDefault(n.id, -1e9) >= EVERY; }
    /** Nothin' on they mind worse than each other. */
    private boolean free(Npc n) {
        return n.alive && n.loaded && !scene.has(n) && !n.asleep() && !n.reacting && n.fightTarget == 0 && n.hunt == null && n.investigation == null && !g.law.inCustody(n) && !city.recovery.isDowned(n)
                && n != city.klasp.social.talkingTo() && n.goal != Brain.Goal.FIGHT && n.goal != Brain.Goal.FLEE && n.goal != Brain.Goal.HIDE && n.goal != Brain.Goal.REPORT_CRIME;
    }
    public boolean atEase(Npc n) {
        if (!free(n) || n.speech != null || inChat(n)) return false;
        if (n.duty == null) return true;
        var op = city.compounds.of(n.id); return op != null && op.quiet(n) && op.graft(n);   // hands busy, mouth ain't
    }
}
