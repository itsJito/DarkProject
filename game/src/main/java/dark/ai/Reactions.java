package dark.ai;

import java.nio.charset.StandardCharsets;
import java.util.*;
import dark.City;
import dark.Data;
import dark.events.Housebreak;
import dark.social.Temperament;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.actor.Appearance;
import rpg.ai.Brain;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.state.DomainEvent;
import astratto.util.Json;
import rpg.world.Ground;

/**
 * Something happened near me, this is what I do. The table's in data/reactions.json, David's got the mouth, this just
 * notices. They have to see it or hear it, they get bored of it, and anything serious goes first. Blood, creeping and
 * tails are in Wary already, don't put them in here twice like I nearly did.
 */
public final class Reactions {
    public enum Move { LOOK, FLINCH, BACK, POINT, SHAKE, SHRUG, NOD, WAVE, HURRY, SLOW, HALT }
    record Rule(float near, double cool, float say, Map<Move, float[]> moves) {}
    private record Due(double at, Npc n, String topic, Actor who, float x, float y, float z, String place) {}
    /** Something people still look at a day later: a pane nobody's fixed, or where somebody died. */
    private record Mark(String topic, int x, int y, int z, double minutes) {}
    /** One person's feet lately, for telling a sprint from a stroll and a hop from a stair. */
    private static final class Feet { boolean up; double[] hops = {-99, -99, -99}; double still = -1; }

    /** From this old it's yesterday's news, and past this nobody remembers (game minutes). We picked these. */
    static final double OLD = 480, FORGOTTEN = 4320;
    static final double STARED = 5, HOPS = 4;
    /** How far round the player anybody bothers (m), and over how many frames they take turns looking. */
    static final float SEEN = 45; static final int SLICES = 15;
    public static boolean trace;

    private final Rpg g; private final City city;
    private final Map<String, Rule> rules = new HashMap<>();
    private final List<Due> due = new ArrayList<>();
    private final List<Mark> marks = new ArrayList<>();
    private final Map<String, Double> bored = new HashMap<>();
    private final Map<Long, Double> last = new HashMap<>(), hurry = new HashMap<>(), slow = new HashMap<>(), halt = new HashMap<>(), burst = new HashMap<>();
    private final Map<Long, Feet> feet = new HashMap<>();
    private final Map<Long, Double> eyes = new HashMap<>(); private final Map<String, Double> spoken = new HashMap<>();
    private final List<Actor> about = new ArrayList<>(); private final Map<Actor, List<String>> odd = new IdentityHashMap<>();
    private double next; private boolean wet, first = true;
    /** Topics switched off: Hoodie wants every check to go red without its reaction, so that's the switch. */
    public final Set<String> off = new HashSet<>();
    /** For the checks: who did what about it, and what the lot of it costs. */
    public final Set<String> did = new HashSet<>();
    public final Map<String, Integer> done = new TreeMap<>(); public long nanos, frames;

    Reactions(Rpg g, City city) {
        this.g = g; this.city = city;
        try (var in = Reactions.class.getResourceAsStream("/data/reactions.json")) {
            if (in == null) throw new IllegalStateException("data/reactions.json is missing");
            var all = Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            for (String k : all.keySet()) if (!k.startsWith("_")) {
                var m = Data.obj(all, k); var mv = new EnumMap<Move, float[]>(Move.class);
                for (var e : Data.obj(m, "moves").entrySet()) { var l = (List<?>) e.getValue(); float[] v = new float[3]; for (int i = 0; i < 3; i++) v[i] = ((Number) l.get(i)).floatValue(); mv.put(Move.valueOf(e.getKey()), v); }
                rules.put(k, new Rule((float) Data.num(m, "near", 6), Data.num(m, "cool", 60), (float) Data.num(m, "say", 0), mv));
            }
        } catch (java.io.IOException e) { throw new IllegalStateException("data/reactions.json: " + e.getMessage(), e); }
        g.state.subscribe(this::happened);
    }

    /** A save was loaded. Yesterday's mess comes with it, everybody's grudges about jumping don't. */
    public void forget() { due.clear(); bored.clear(); last.clear(); hurry.clear(); slow.clear(); halt.clear(); burst.clear(); feet.clear(); eyes.clear(); spoken.clear(); about.clear(); odd.clear(); did.clear(); next = 0; first = true; }
    public List<Object> save() { var l = new ArrayList<Object>(); for (Mark m : marks) l.add(List.of(m.topic, m.x, m.y, m.z, m.minutes)); return l; }
    public void load(Object o) {
        marks.clear(); if (o instanceof List<?> l) for (Object e : l) if (e instanceof List<?> m && m.size() == 5) marks.add(new Mark((String) m.get(0), num(m, 1), num(m, 2), num(m, 3), ((Number) m.get(4)).doubleValue()));
    }
    private static int num(List<?> l, int i) { return ((Number) l.get(i)).intValue(); }

    // ------------------------------------------------------------------ what the game already tells us
    private void happened(DomainEvent e) {
        Actor who = e.actor() == 0 ? null : g.actor(e.actor());
        switch (e.type()) {
            case "GlassBroken" -> {
                var m = java.util.regex.Pattern.compile("\\((-?\\d+), (-?\\d+), (-?\\d+)\\)").matcher(e.payload() == null ? "" : e.payload()); if (!m.find()) return;
                int x = Integer.parseInt(m.group(1)), y = Integer.parseInt(m.group(2)), z = Integer.parseInt(m.group(3));
                mark("glass_old", x, y, z); heard("glass", who, x + .5f, y + .5f, z + .5f);
            }
            case "AlarmRaised" -> { for (var b : city.security.buildings.values()) if (b.panel != null && b.panel.id == e.subject()) heard("alarm", null, b.panel.x, b.panel.y + 1, b.panel.z); }
            case "DoorBarged" -> { if (who != null) heard("door", who, who.x, who.chestY(), who.z); }
            case "ResidentDied" -> { Actor d = g.actor(e.subject()); if (d != null) mark("where_they_died", (int) Math.floor(d.x), (int) Math.floor(d.y), (int) Math.floor(d.z)); }
            default -> { }
        }
    }
    private void mark(String topic, int x, int y, int z) {
        for (Mark m : marks) if (m.topic.equals(topic) && Math.abs(m.x - x) + Math.abs(m.z - z) < 4) return;   // one shop window's one mess, not nine
        marks.add(new Mark(topic, x, y, z, g.state.minutes)); if (marks.size() > 80) marks.removeFirst();
    }
    /** A noise. Half as far through a wall, and heads don't all come round on the same frame like a bloody chorus line. */
    private void heard(String topic, Actor who, float x, float y, float z) {
        Rule r = rules.get(topic); if (Math.hypot(g.player.x - x, g.player.z - z) > SEEN + r.near) return;
        for (Npc n : g.npcs) {
            if (n == who || !n.loaded || !n.alive) continue; float d = (float) Math.hypot(n.x - x, n.z - z);
            if (d > r.near || d > r.near / 2 && !g.vox.sight(n.x, n.eyeY(), n.z, x, y, z)) continue;
            due.add(new Due(g.time + .12 + d * .01 + .5 * g.roll(n.id, (long) (g.time * 10)), n, topic, who, x, y, z, null));
        }
    }
    /** Shots nobody needs to run from: past where it's dangerous, out to four times that. One look a burst, not one a round, and the further off the fewer heads. */
    public void farShot(Actor who, float x, float y, float z, float danger) {
        Double was = burst.put(who.id, g.time); if (burst.size() > 200) burst.values().removeIf(at -> g.time - at > 30);
        if (was != null && g.time >= was && g.time - was < 5 || off.contains("far_shot")) return; float far = danger * 4;
        for (Npc n : g.npcs) {
            if (n == who || !n.loaded || !n.alive) continue; float d = (float) Math.hypot(n.x - x, n.z - z); if (d <= danger || d > far) continue;
            // cops and crews listen harder. They know what that is, and it might be theirs
            double hears = Math.pow(1 - (d - danger) / (far - danger), 1.3) * (outdoors(n) ? 1 : .35) * (n.watch() || n.soldier || rpg.ai.AiSystem.crook(n) ? 1.6 : .9);
            if (g.roll(n.id * 53, (long) (g.time * 10)) < hears) due.add(new Due(g.time + d / 340 + .15 + .5 * g.roll(n.id, (long) (g.time * 10)), n, "far_shot", who, x, y, z, null));
        }
    }
    /** They got there and it's shut. From Trade, when the counter turns them down. */
    public void shut(Npc n, String shop) {
        var p = DevCity.placeOrNull(shop); if (p == null || !n.loaded || bored.getOrDefault(n.id + "shut", -99d) > g.time) return;
        var d = Housebreak.front(shop); float x = d == null ? p.cx() : d.x, z = d == null ? p.cz() : d.z; if (n.distTo(x, z) > 7 && !p.inside(n.x, n.z)) return;
        if (!p.inside(n.x, n.z) && d != null && !d.open && !off.contains("shut")) { d.rapAt = g.time; n.reach(g.time, Actor.Reach.PICKUP, d.x, n.y + 1.05f, d.z); }   // rattle it anyway. Everybody does
        react(n, "shut", null, x, n.eyeY(), z, p.name);
    }

    // ------------------------------------------------------------------ what they can see for themselves
    public void update() {
        long t0 = System.nanoTime(); frames++;
        for (int i = due.size() - 1; i >= 0; i--) if (due.get(i).at <= g.time) { Due d = due.remove(i); react(d.n, d.topic, d.who, d.x, d.y, d.z, d.place); }
        if (g.time >= next) { next = g.time + .25; gather(); }
        for (Actor a : about) hop(a);
        int k = (int) (frames % SLICES); for (int i = k; i < about.size(); i += SLICES) if (about.get(i) instanceof Npc n) look(n);
        nanos += System.nanoTime() - t0;
    }
    /** Three times off the ground inside four seconds and nobody's calling it a kerb. */
    private void hop(Actor a) {
        boolean up = !a.grounded && a.swimMode == rpg.actor.Swimming.NONE; Feet f = feet.get(a.id); if (f == null) { if (!up) return; feet.put(a.id, f = new Feet()); }
        if (up && !f.up) { f.hops[0] = f.hops[1]; f.hops[1] = f.hops[2]; f.hops[2] = g.time; } f.up = up;
    }
    /** Who's close enough for the player to catch them at it, and what's off about any of them. Hoodie, it was looking at all 509, that's where your third of a millisecond went. */
    private void gather() {
        about.clear(); odd.clear(); Actor p = g.player; if (p.alive && !g.notarget()) about.add(p);
        for (Npc n : g.npcs) if (n.loaded && n.alive && n.ragdoll == 0 && Math.abs(n.x - p.x) < SEEN && Math.abs(n.z - p.z) < SEEN) about.add(n);
        boolean now = g.timeSystem.weather.rain > .15f;
        for (Actor a : about) { var t = odd(a, now); if (t != null) odd.put(a, t); }
        if (now && !wet && !first) for (Actor a : about) if (a instanceof Npc n && outdoors(n)) due.add(new Due(g.time + .4 + 5 * g.roll(n.id, (long) g.time), n, "rain", null, n.x, n.eyeY(), n.z, null));
        wet = now; first = false; marks.removeIf(m -> g.state.minutes - m.minutes > FORGOTTEN);
        if (bored.size() > 3000) bored.values().removeIf(t -> t < g.time); if (eyes.size() > 500) eyes.clear(); if (feet.size() > 600) feet.clear();
    }
    /** One person has a look round. Everybody gets a turn four times a second, not all on the same frame. */
    private void look(Npc n) {
        if (!n.loaded || !n.alive || g.time - last.getOrDefault(n.id, -99d) < 3 || !free(n)) return;
        for (var e : odd.entrySet()) { Actor a = e.getKey(); if (a == n) continue; float d = n.distTo(a); for (String topic : e.getValue()) if (d < rules.get(topic).near && !dull(n, topic) && !pals(n, a) && g.ai.canSee(n, a)) { react(n, topic, a, a.x, a.chestY(), a.z, null); return; } }
        stares(n); passing(n); if (!marks.isEmpty()) old(n);
    }
    /** What's off about them just by looking. Nearly always nothing, so nearly always free. */
    private List<String> odd(Actor a, boolean raining) {
        List<String> l = null; Feet f = feet.get(a.id); DevCity.Place in = null; boolean cop = a instanceof Npc o && (o.watch() || o.soldier);
        if (!raining && Math.hypot(a.vx, a.vz) > g.cfg.jogSpeed * .8) l = add(l, "sprint");   // everybody runs in the rain, nobody turns round for it
        if (f != null && g.time - f.hops[0] < HOPS) l = add(l, "jumping");
        boolean mask = a.look.mask == Appearance.MASK_BALACLAVA && !cop, bare = (a.look.bare & Appearance.BARE_TOP) != 0, hot = hot(a);
        if (mask || bare || hot) in = DevCity.placeAt(a.x, a.z);
        if (mask && in != null) l = add(l, "mask"); if (hot) l = add(l, "carrying");
        if (bare && !(a instanceof Npc o && (o.leisure == Npc.Leisure.SUNBATHE || in != null && o.routine != null && in.id.equals(o.routine.home)))) l = add(l, "undressed");
        return l;
    }
    private boolean hot(Actor a) {
        if (a instanceof Npc n) return n.inHand != null && city.events.of(n) instanceof Housebreak.Run;
        var s = a.eq.get(ItemDef.Slot.MAIN); return s != null && s.stolen && !a.sheathed && !s.def.natural;
    }
    private static List<String> add(List<String> l, String s) { if (l == null) l = new ArrayList<>(2); l.add(s); return l; }
    /** Stood there gawping at them. Not if they're in the middle of talking to you, that's just manners. */
    private void stares(Npc n) {
        if (dull(n, "stare") || city.life.scenarios.busy(n)) return;
        for (Actor a : about) {
            if (a == n || Math.abs(a.x - n.x) > 5 || Math.abs(a.z - n.z) > 5) continue; float d = n.distTo(a); long k = n.id * 1_000_003L + a.id;
            double yaw = Math.atan2(-(n.x - a.x), -(n.z - a.z)), turn = Math.abs(Math.IEEEremainder(yaw - a.yaw, Math.PI * 2));
            boolean at = d > 1.3f && Math.hypot(a.vx, a.vz) < .2 && turn < .2 && !(a instanceof Npc o && (o.duty != null || o.working != null || o.speech != null || o.seatFurniture != 0 || city.life.scenarios.busy(o) || !free(o))) && !pals(n, a) && g.ai.canSee(n, a);
            if (!at) { eyes.remove(k); continue; }
            Double since = eyes.putIfAbsent(k, g.time); if (since != null && g.time - since > (a == g.player ? STARED : STARED * 2)) { eyes.remove(k); react(n, "stare", a, a.x, a.eyeY(), a.z, null); return; }
        }
    }
    /** You know him, he knows you, you both keep walking. */
    private void passing(Npc n) {
        if (Math.hypot(n.vx, n.vz) < .5 || dull(n, "nod")) return;
        for (Actor a : about) {
            if (a == n || Math.abs(a.x - n.x) > 5 || Math.abs(a.z - n.z) > 5) continue; float d = n.distTo(a); if (d > rules.get("nod").near || d < .9f || bored.getOrDefault("nod:" + Math.min(n.id, a.id) + ":" + Math.max(n.id, a.id), -99d) > g.time || !pals(n, a) || a instanceof Npc o && (!free(o) || o.routine != null && n.routine != null && Objects.equals(o.routine.home, n.routine.home)) || !g.ai.canSee(n, a)) continue;
            bored.put("nod:" + Math.min(n.id, a.id) + ":" + Math.max(n.id, a.id), g.time + 240); react(n, "nod", a, a.x, a.eyeY(), a.z, null);
            if (a instanceof Npc o && g.ai.canSee(o, n)) due.add(new Due(g.time + .5, o, "nod", n, n.x, n.eyeY(), n.z, null)); return;
        }
    }
    private void old(Npc n) {
        for (Mark m : marks) {
            double age = g.state.minutes - m.minutes; if (age < OLD || Math.abs(m.x - n.x) > 6 || Math.abs(m.z - n.z) > 6 || Math.abs(m.y - n.y) > 4 || dull(n, m.topic)) continue;
            if (Math.hypot(m.x + .5 - n.x, m.z + .5 - n.z) > rules.get(m.topic).near || m.topic.equals("glass_old") && g.vox.block(m.x, m.y, m.z) != 0) continue;   // Chris, once it's glazed they've got nothing to look at
            react(n, m.topic, null, m.x + .5f, m.y + .5f, m.z + .5f, null); return;
        }
    }

    // ------------------------------------------------------------------ what they do about it
    private boolean dull(Npc n, String topic) { return off.contains(topic) || bored.getOrDefault(n.id + topic, -99d) > g.time || g.time - last.getOrDefault(n.id, -99d) < 3; }
    private boolean pals(Npc n, Actor a) { return city.relations.of(n.id, a.id) >= .1f; }
    private boolean outdoors(Npc n) { return g.vox.skyLight((int) Math.floor(n.x), (int) Math.floor(n.eyeY() + 1), (int) Math.floor(n.z)) > .5f; }
    /** Whether they've got the room in their head for it. Anything that matters comes first. */
    private boolean free(Npc n) {
        return n.loaded && n.alive && !n.asleep() && n.ragdoll == 0 && n.restraint == 0 && n.fightTarget == 0 && n.fearOf == 0 && n.hunt == null && !n.reacting && n.carryBody == 0
                && n.goal != Brain.Goal.FIGHT && n.goal != Brain.Goal.FLEE && n.goal != Brain.Goal.HIDE && n.goal != Brain.Goal.HELD && n != city.klasp.locked && g.interact.of(n) == null && !g.law.inCustody(n)
                && city.events.of(n) == null && city.life.quarrels.of(n) == null && !city.alarm.shock.busy(n) && !city.life.motives.shaken(n) && !city.recovery.isDowned(n) && !city.consciousness.unconscious(n) && !city.ems.onCrew(n);
    }
    private void react(Npc n, String topic, Actor who, float x, float y, float z, String place) {
        if (dull(n, topic) || !free(n)) return; Rule r = rules.get(topic); Temperament t = Temperament.of(n); long roll = (long) (g.time * 4) * 31 + topic.hashCode();
        Move best = Move.LOOK; float top = -9;
        for (var e : r.moves.entrySet()) {
            float[] v = e.getValue(); float s = v[0] + v[1] * t.flee(n) + v[2] * t.fight(n) + .3f * (float) g.roll(n.id, roll + e.getKey().ordinal());
            if (e.getKey() == Move.BACK && (n.duty != null || n.working != null || n.seatFurniture != 0 || topic.equals("sprint") && !coming(who, n))) continue;
            if (s > top) { top = s; best = e.getKey(); }
        }
        bored.put(n.id + topic, g.time + r.cool * (.7 + .6 * g.roll(n.id, roll + 40))); last.put(n.id, g.time); done.merge(topic, 1, Integer::sum); if (trace) did.add(topic + n.id);
        move(n, best, who, x, y, z); String said = null;
        // three people doing the same bit at once is a sitcom
        if (n.speech == null && g.time - spoken.getOrDefault(topic, -99d) > 2.5 && g.roll(n.id, roll + 50) < r.say) {
            var f = city.banter.facts(n, who); said = city.banter.line("react." + topic, n, place == null ? f : f.with("place", place), false); if (said != null) { spoken.put(topic, g.time); g.ai.say(n, said); }
        }
        if (trace) System.out.printf(Locale.ROOT, "      (react) %.1f %s (%s) %s: %s, %.1f m%s%n", g.time, n.name, t, topic, best, Math.hypot(n.x - x, n.z - z), said == null ? "" : ", \"" + said + "\"");
    }
    /** Whether he's about to run them over, or just running. */
    private static boolean coming(Actor a, Npc n) { if (a == null) return false; double v = Math.hypot(a.vx, a.vz), d = n.distTo(a); return v > .1 && d > .01 && ((n.x - a.x) * a.vx + (n.z - a.z) * a.vz) / (v * d) > .6; }
    private void move(Npc n, Move m, Actor who, float x, float y, float z) {
        n.glance(g.time, x, z, m == Move.SLOW ? 3.5f : 2); n.habit = null;
        if (Math.hypot(n.vx, n.vz) < .2 && n.seatFurniture == 0 && n.working == null) n.wantYaw = (float) Math.atan2(-(x - n.x), -(z - n.z));
        switch (m) {
            case FLINCH -> { n.startleAt = g.time; n.startleK = .35f + .5f * Temperament.of(n).flee; n.startleX = x; n.startleZ = z; }
            case BACK -> { n.startleAt = g.time; n.startleK = .3f; aside(n, who, x, z); }
            case POINT -> reply(n, Npc.Reply.POINT); case SHAKE -> reply(n, Npc.Reply.SHAKE); case SHRUG -> reply(n, Npc.Reply.SHRUG);
            case NOD -> reply(n, Npc.Reply.NOD); case WAVE -> reply(n, Npc.Reply.WAVE);
            case HURRY -> hurry.put(n.id, g.time + 14); case SLOW -> slow.put(n.id, g.time + 3.5); case HALT -> halt.put(n.id, g.time + .9 + .7 * g.roll(n.id, (long) g.time)); default -> { }
        }
    }
    private void reply(Npc n, Npc.Reply r) { n.reply = r; n.replyAt = g.time + .15; }
    /** Out of a runner's way it's sideways. From anything else it's backwards. */
    private void aside(Npc n, Actor who, float x, float z) {
        double away = Math.atan2(n.z - z, n.x - x); if (who != null && Math.hypot(who.vx, who.vz) > 2) { double way = Math.atan2(who.vz, who.vx); away = way + (Math.sin(away - way) >= 0 ? 1 : -1) * Math.PI / 2; }
        for (int k = 0; k < 5; k++) {
            double a = away + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.PI / 6; float tx = n.x + (float) Math.cos(a) * 1.4f, tz = n.z + (float) Math.sin(a) * 1.4f;
            if (!g.vox.navigation.validPoint(tx, Ground.at(tx, tz), tz, d -> !d.locked) || !g.vox.navigation.validLeg(n.x, n.y, n.z, tx, Ground.at(tx, tz), tz, d -> false)) continue;
            n.duty = new Duty(Duty.Kind.MOVE_ASIDE, 0, tx, tz, (float) Math.atan2(-(x - tx), -(z - tz)), false, g.time + 2.5, "getting out of the way"); n.nextThink = 0; return;
        }
    }
    /** How it changes the walk they were on. */
    public float pace(Npc n) { return halt.getOrDefault(n.id, -1d) > g.time ? .02f : hurry.getOrDefault(n.id, -1d) > g.time ? 1.35f : slow.getOrDefault(n.id, -1d) > g.time ? .5f : 1; }
}
