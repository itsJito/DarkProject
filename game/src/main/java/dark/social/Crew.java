package dark.social;

import dark.City;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Companions;
import rpg.ai.Npc;

/** David: folks who come along 'cause they like you, or 'cause you pay. They got a job, a bedtime and an opinion. */
public final class Crew {
    /** How many walk with you at once. One for now, the plan says three later. Right here, nowhere else. */
    public static final int MOST = 1;
    /** Everybody you're bossin' around, your people and your outfit's together. */
    public static final int ORDERS = dark.role.Roles.ORDER_CAP[dark.role.Roles.ORDER_CAP.length - 1];
    public static final float LIKES = .25f, FRIEND = .45f, CLOSE = .75f;
    /** A cashier's day over a shift. What you ask when you ain't got a job. */
    private static final long JOBLESS = 165;
    private static final double HOUR = 60, DAY = 1440;

    /** What y'all agreed on. */
    public static final class Deal {
        public final long id, rate; public final double since; public double paidUntil; public long owed; public float liked;
        Deal(long id, long rate, double since) { this.id = id; this.rate = rate; this.since = since; }
    }
    /** Gone, and you still owe 'em. */
    public static final class Debt { public final long id; public long owed; public final double at; public boolean sore; public Debt(long id, long owed, double at) { this.id = id; this.owed = owed; this.at = at; } }
    public enum Way { FIGHT, TALK, BACK, RUN, OUT }
    /** What's goin' on in his head right now. None of it's worth savin'. */
    private static final class Mind {
        long foe; Way way; double wayAt, foeSeen = -99, sayNext, tryNext, chatNext, lostAt = -1, holdAt = -1, eatNext; boolean mine, onHim, helped; int rude; double stillAt = -1, strollNext, lookTill = -1; float[] stroll; float lookYaw; String shop; long seat; String news; double newsAt; double told = -99;
        final Set<String> known = new HashSet<>();
        /** What he told you already, and what day that was. Same joke twice, he's a parrot. */
        final Set<String> said = new LinkedHashSet<>(); int saidDay = -1;
    }

    private final Rpg g; private final City city;
    public final Map<Long, Deal> deals = new LinkedHashMap<>(); public final Map<Long, Debt> debts = new LinkedHashMap<>();
    private final Map<Long, Mind> minds = new HashMap<>();
    /** Who swung first, you or them. */
    private final Map<Long, double[]> first = new HashMap<>();
    private boolean loaded; private double next, clock = -1;
    /** Why the last one left, for the checks. */
    public String gone = "";

    public Crew(Rpg g, City city) { this.g = g; this.city = city; }
    private Companions com() { return g.ai.brain().companions; }
    private Mind mind(Npc n) { return minds.computeIfAbsent(n.id, k -> { var m = new Mind(); m.chatNext = g.time + 25; m.eatNext = g.time + 8; for (var x : n.memories) m.known.add(key(x)); return m; }); }
    private static String key(rpg.ai.Memory m) { return m.eventId != 0 ? m.kind + m.eventId : m.kind + m.minutes; }
    public boolean has(Npc n) { return deals.containsKey(n.id); }
    private boolean helper(Npc n) { var o = city.roles.org(city.me); return o != null && o.helper == n.id; }
    /** Whoever you'd be sendin' someplace. */
    public Npc first() { for (long id : deals.keySet()) if (g.actor(id) instanceof Npc n && n.alive) return n; var o = city.roles.org(city.me); return o != null && g.actor(o.helper) instanceof Npc h && h.alive && h.companionOf == city.me ? h : null; }
    private float likes(Npc n) { return city.relations.of(n.id, city.me); }
    private boolean close(Npc n) { return likes(n) >= CLOSE || city.relations.partner(n.id); }
    private void say(Npc n, String... lines) { String s = lines.length == 1 ? lines[0] : g.ai.fresh(n, lines); if (s == null) s = lines[0]; n.speechUntil = -1; g.ai.say(n, s); n.lookAt = city.me; n.lookUntil = g.time + 3; mind(n).told = g.time; }

    /** Somethin' he ain't said today. All said: null if he can shut up, or the one from longest ago if he's gotta answer. */
    private String anew(Mind m, boolean must, String... lines) {
        int day = (int) (g.state.minutes / DAY); if (day != m.saidDay) { m.saidDay = day; m.said.clear(); }
        var l = new ArrayList<>(List.of(lines)); l.removeAll(m.said); String s = !l.isEmpty() ? l.get(Math.min(l.size() - 1, (int) (g.roll(l.size() * 31L, (long) (g.time * 10)) * l.size()))) : null;
        if (s == null && must) for (String o : m.said) if (List.of(lines).contains(o)) { s = o; break; }
        if (s != null) { m.said.remove(s); m.said.add(s); } return s;
    }

    // ------------------------------------------------------------------ askin'
    /** By the hour, what his own job pays him. */
    public long rate(Npc n) {
        long floor = Math.round(JOBLESS / dark.ai.Routine.SHIFT);   // nobody walks around with you for less than a till job pays
        if (n.routine == null || n.routine.schedule == dark.ai.Routine.Schedule.IDLE) return floor;
        var p = city.households.pay(n); long day = p != null ? p.gross() : n.routine.employer != null ? dark.econ.Stores.shift(n.routine.employer) : JOBLESS;
        return Math.max(floor, Math.round(day / dark.ai.Routine.SHIFT));
    }
    public long price(Npc n) { return likes(n) >= FRIEND || city.relations.partner(n.id) ? 0 : rate(n); }
    private static String at(double h) { return String.format(Locale.ROOT, "%d:%02d", (int) h, (int) (h % 1 * 60)); }
    /** Why he ain't comin', in his own words. Null: he's down. */
    public String no(Npc n) {
        double h = g.state.hourOfDay(); var r = n.routine;
        if (has(n)) return "I'm right here with you.";
        if (helper(n)) return "I'm on your payroll already. Pick one.";
        if (debts.containsKey(n.id)) return "You still owe me $" + debts.get(n.id).owed + ". Money first.";
        if (n.watch() || n.soldier) return "Not in this uniform. I don't tag along with anybody.";
        if (r == null || r.visitor != null) return "I'm just passing through.";
        if (!city.klasp.social.introduced(n)) return "I don't even know your name.";
        if (city.klasp.social.heated(n)) return "After what you just said? No.";
        if (likes(n) < LIKES) return "I don't know you like that.";
        if (!lawless(n) && !close(n) && city.relations.knowsCriminal(n)) return "I know what you did. I'm not going anywhere with you.";
        if (n.hp < n.maxHp() * .5f) return "Look at me. I need a doctor, not a walk.";
        if (r.working(h)) return "I'm working. Come back after " + at(Math.min(23.99, r.hours()[1])) + ".";
        if (busy(n)) return "Can't. I'm in the middle of something.";
        for (double k = .25; k <= 1; k += .25) { if (r.working((h + k) % 24)) return "My shift starts soon. Another time."; if (r.bedtime((h + k) % 24)) return "It's late. I'm going to bed."; }
        var t = Temperament.of(n); if ((t == Temperament.AVOIDANT || t == Temperament.RESERVED) && likes(n) < FRIEND) return "I like being on my own. Nothing personal.";
        if (deals.size() >= MOST) return "You've got " + (g.actor(deals.keySet().iterator().next()) instanceof Npc o ? o.name.split(" ")[0] : "somebody") + " with you. You don't need me.";
        if (city.roles.ordersOut() + deals.size() >= ORDERS) return "You're running too many people as it is.";
        return null;
    }
    private boolean busy(Npc n) { return n.duty != null && n.duty.kind != rpg.ai.Duty.Kind.MOVE_ASIDE || n.hunt != null || n.fightTarget != 0 || n.fearOf != 0 || n.companionOf != 0 || city.events.of(n) != null || city.life.quarrels.of(n) != null || city.hold(n) != null; }
    /** He's in. False when you ain't got the first hour on you. */
    public boolean join(Npc n) {
        if (no(n) != null) return false;
        long rate = price(n); if (rate > 0 && (city.money.pocketOf(city.me) < rate || city.money.hand(city.me, n.id, rate, "an hour of " + n.name + "'s time", city.ledger.newEvent()) < rate)) return false;
        var d = new Deal(n.id, rate, g.state.minutes); d.paidUntil = g.state.minutes + HOUR; d.liked = likes(n); deals.put(n.id, d); minds.remove(n.id); mind(n);
        city.life.onlookers.leave(n); city.life.scenarios.interrupt(n); com().join(n);
        g.state.commit("CompanionJoined", n.id, city.me, dark.world.DevCity.CITY, 0, n.name + (rate > 0 ? " for $" + rate + " an hour" : " as a friend"));
        return true;
    }
    /** You settle up, now or a week later. */
    public boolean settle(Npc n) {
        var d = deals.get(n.id); var old = debts.get(n.id); long owed = d != null ? d.owed : old != null ? old.owed : 0;
        if (owed <= 0 || city.money.pocketOf(city.me) < owed || city.money.hand(city.me, n.id, owed, "wages owed to " + n.name, city.ledger.newEvent()) < owed) return false;
        if (d != null) d.owed = 0; else debts.remove(n.id); return true;
    }
    public long owed(Npc n) { return deals.containsKey(n.id) ? deals.get(n.id).owed : debts.containsKey(n.id) ? debts.get(n.id).owed : 0; }

    // ------------------------------------------------------------------ orders
    public void order(Npc n, Companions.Order o, float x, float z) {
        com().command(n, o, x, z); var m = mind(n); m.holdAt = g.state.minutes; m.lostAt = -1; m.shop = null;
        say(n, anew(m, true, switch (o) { case FOLLOW -> new String[]{"Right behind you.", "Finally. Let's go.", "Okay, coming.", "Lead the way."}; case HOLD -> new String[]{"I'll be right here.", "Don't take all day.", "Sure, I'll wait.", "Okay. I'm not moving."}; case MOVE -> new String[]{"Over there? Okay.", "On my way.", "Got it, over there.", "Alright, alright. Going."}; }));
    }
    /** The bit of floor you're lookin' at, if somebody could stand on it. */
    public float[] spot() {
        var c = g.controller; var h = g.vox.ray(c.cx, c.cy, c.cz, c.fx, c.fy, c.fz, 28, false, false); if (!h.hit) return null;
        // lookin' at a wall means the floor in front of it
        float x = h.x + h.nx * .6f, z = h.z + h.nz * .6f, near = h.ny > 0 ? h.y : g.player.y, y = g.vox.navigation.standY(x, near, z); return Math.hypot(x - g.player.x, z - g.player.z) < 20 && h.y < g.player.y + 3 && Float.isFinite(y) && Math.abs(y - near) < 1.2f ? new float[]{x, z} : null;
    }

    // ------------------------------------------------------------------ goodbye
    /** Back to his own life. No line: he ain't in shape to say one. */
    public void leave(Npc n, String why, String line) {
        var d = deals.remove(n.id); gone = why; if (d == null) return; if (d.owed > 0) debts.put(n.id, new Debt(n.id, d.owed, g.state.minutes)); city.adversaries.walked(n, why);
        if (line != null && n.alive) say(n, line);
        if (line != null && d.owed == 0 && g.state.minutes - d.since >= 30 && GOOD.contains(why)) city.relations.nudge(n.id, city.me, .05f, "time spent together");
        // no hard feelin's: what y'all went through stays between y'all, short of a body
        if (GOOD.contains(why)) for (var x : n.memories) if (x.crime() && x.minutes >= d.since && weight(x.kind) < 3) x.withheld = true;
        com().leave(n); minds.remove(n.id); g.state.commit("CompanionLeft", n.id, city.me, dark.world.DevCity.CITY, 0, n.name + ": " + why);
    }
    private static final Set<String> GOOD = Set.of("sent home", "shift", "bedtime", "asleep");
    /** You slept, or hours went by. He ain't been standin' by the bed. */
    public void slept() { for (long id : List.copyOf(deals.keySet())) if (g.actor(id) instanceof Npc n) leave(n, "asleep", null); else deals.remove(id); }

    /** Somethin' you said to him. */
    public void spoken(Npc n, String id) {
        if (!has(n)) return; var m = mind(n);
        if (id.equals("threaten")) leave(n, "threatened", null);
        else if ((id.equals("antagonize") || id.equals("provoke")) && ++m.rude > 1) leave(n, "insulted", "I don't need this. Find somebody else to talk to like that.");
    }

    // ------------------------------------------------------------------ every beat
    public void update(float dt) {
        if (loaded) { loaded = false; sort(); }
        double now = g.state.minutes; if (clock >= 0 && now - clock > 90 && !deals.isEmpty()) slept(); clock = now;
        for (var it = debts.values().iterator(); it.hasNext(); ) { var b = it.next(); if (!(g.actor(b.id) instanceof Npc n) || !n.alive) { it.remove(); continue; } if (!b.sore && now - b.at > DAY) { b.sore = true; city.relations.nudge(b.id, city.me, -.2f, "never paid them"); } }
        if (first() == null) { minds.clear(); first.clear(); return; }
        blame();
        // every tick, or he hollers "Thief!" at you like some stranger before he gets to it
        // you're dead. You wake up across town, he ain't still waitin' on that corner
        if (!g.player.alive) { for (long id : List.copyOf(deals.keySet())) if (g.actor(id) instanceof Npc n) leave(n, "you died", "Oh my God! Somebody help! Please!"); return; }
        // same if they lock you up, he ain't waitin' on the curb for a guy in a cell
        if (g.law.inCustody(g.player)) { for (long id : List.copyOf(deals.keySet())) if (g.actor(id) instanceof Npc n) leave(n, "you got booked", "They took them in. I'm going home."); return; }
        for (var d : List.copyOf(deals.values())) if (g.actor(d.id) instanceof Npc n && n.alive) { var m = mind(n); for (int i = n.memories.size() - 1; i >= Math.max(0, n.memories.size() - 4); i--) { var x = n.memories.get(i); if (x.subject == city.me && x.crime() && m.known.add(key(x)) && x.witnessed() && crime(n, d, m, x)) break; } }
        if (g.time < next) return; next = g.time + .4;
        for (var d : List.copyOf(deals.values())) { if (!(g.actor(d.id) instanceof Npc n)) { deals.remove(d.id); continue; } look(n, d, mind(n)); }
    }
    private void look(Npc n, Deal d, Mind m) {
        double now = g.state.minutes, h = g.state.hourOfDay(); Actor p = g.player;
        if (!n.alive) { leave(n, "dead", null); return; }
        if (n.companionOf != city.me) { leave(n, "taken off you", null); return; }
        if (g.law.inCustody(n) || n.restraint != 0) { leave(n, "arrested", null); return; }
        if (city.consciousness.unconscious(n)) { leave(n, "knocked out", null); return; }
        if (n.cs.lastAttacker == p.id && g.time - n.cs.lastHurt < 2) { leave(n, "you hit him", "What the hell is wrong with you?!"); g.ai.scare(n, p); return; }
        if (likes(n) < .1f) { leave(n, "had enough", "I'm done here. Don't follow me."); return; }
        d.liked = Math.max(d.liked - .001f, likes(n));
        boolean fight = m.way != null;
        if (m.way == Way.RUN && g.time - m.wayAt > 5) { Actor f = g.actor(m.foe); leave(n, "ran", null); if (f != null) g.ai.scare(n, f); return; }
        if (fight || n.reacting || n.ragdoll != 0) return;
        if (n.hp < n.maxHp() * .4f) { leave(n, "hurt", "I'm bleeding. I gotta get this looked at."); return; }
        if (g.time - m.told < 3) return;
        if (n.routine.working((h + .2) % 24)) { leave(n, "shift", "I gotta get to work. See you around."); return; }
        if (n.routine.bedtime((h + .2) % 24)) { leave(n, "bedtime", "I'm beat. I'm going home. Night."); return; }
        if (n.order != Companions.Order.FOLLOW && m.holdAt < 0) m.holdAt = now;
        if (n.order != Companions.Order.FOLLOW && now - m.holdAt > HOUR) { leave(n, "left waiting", "I'm not standing here all day. See you."); return; }
        if (d.rate > 0 && now >= d.paidUntil && pay(n, d)) return;
        chat(n, m);
    }
    /** The hour's up. Cash on you: he takes it. No cash: one hour on trust, then he's out. */
    private boolean pay(Npc n, Deal d) {
        if (n.distTo(g.player) < 6 && city.money.pocketOf(city.me) >= d.rate + d.owed) {
            long all = d.rate + d.owed; city.money.hand(city.me, n.id, all, "an hour of " + n.name + "'s time", city.ledger.newEvent()); d.owed = 0; d.paidUntil += HOUR; say(n, "That's another hour. $" + all + ". Thanks."); return false;
        }
        if (d.owed > 0) { leave(n, "unpaid", "You owe me $" + d.owed + ". Come find me when you've got it."); return true; }
        d.owed = d.rate; d.paidUntil += HOUR; say(n, "You're out of cash? One hour, on trust. That's $" + d.rate + " you owe me."); return false;
    }
    private boolean lawless(Npc n) { var r = city.roles.role(n.id); return r.syndicate() || r == dark.role.Roles.Role.INDEPENDENT_CRIMINAL || n.role == Npc.Role.THUG || n.role == Npc.Role.MUGGER || n.role == Npc.Role.THIEF; }
    private static int weight(String kind) { return switch (kind) { case "MURDER" -> 3; case "ASSAULT", "ARMED_ASSAULT", "ARSON" -> 2; case "THEFT", "LOCKPICKING", "VANDALISM", "DEALING" -> 1; default -> 0; }; }
    /** He saw that. Says what he thinks, and walks if it's more than he'll stand for. Stickin' around means keepin' his mouth shut. */
    private boolean crime(Npc n, Deal d, Mind m, rpg.ai.Memory x) {
        int w = weight(x.kind), stands = lawless(n) ? 3 : d.liked >= CLOSE || city.relations.partner(n.id) ? 2 : d.liked >= FRIEND ? 1 : 0; if (Temperament.of(n).objective == Temperament.Objective.REPORT) stands--;
        if (x.victim == n.id && x.subject == city.me) city.adversaries.turned(n); if (x.victim == n.id || w > stands) { leave(n, "crime", w >= 3 ? "You killed them. Stay away from me!" : w == 2 ? "You can't just do that to people! I'm out." : "I'm not going to jail for you. We're done."); return true; }
        x.withheld = true; m.news = null;
        say(n, w >= 2 ? "Christ. Okay. We need to go, now." : w == 1 ? "Seriously? Fine. I didn't see that." : "Careful. People are looking."); return false;
    }

    // ------------------------------------------------------------------ fights
    private void blame() {
        Actor p = g.player; first.values().removeIf(v -> g.time - v[1] > 60);
        for (Npc e : g.npcs) {
            if (!e.alive || !e.loaded || Math.abs(e.x - p.x) > 20 || Math.abs(e.z - p.z) > 20) continue;
            boolean me = e.cs.lastAttacker == p.id && g.time - e.cs.lastHurt < 1, they = p.cs.lastAttacker == e.id && g.time - p.cs.lastHurt < 1, eyes = e.fightTarget == p.id;
            if (!me && !they && !eyes) continue; double[] v = first.get(e.id);
            if (v != null) v[1] = g.time; else first.put(e.id, new double[]{me && !they || eyes && !they && e.provokedBy == p.id && (!p.sheathed || p.cs.phase != Actor.Combat.Phase.IDLE) ? 1 : 0, g.time});
        }
    }
    /** For the checks: you started it with this one. */
    public boolean started(Actor e) { double[] v = first.get(e.id); return v != null && v[0] == 1; }
    private boolean fair(Npc n, Actor e) { return e != null && e.alive && e != n && e.id != n.companionOf && !(e instanceof Npc o && (o.companionOf == n.companionOf || o.watch() || o.soldier || city.consciousness.unconscious(o) || city.recovery.isDowned(o) || city.apprehension.surrendered(o.id))) && !g.law.inCustody(e); }
    /** Somebody goin' off right behind him, he hears that. He don't need to be lookin'. */
    private boolean notices(Npc n, Npc e) { return g.ai.canSee(n, e) || e.distTo(n) < 6 && g.vox.sight(n.x, n.eyeY(), n.z, e.x, e.eyeY(), e.z); }
    /** They're down or they're leavin'. Nobody stomps 'em or chases 'em down the block for you. */
    private static boolean quit(Actor e, Actor n, Actor l) { return e.ragdoll != 0 || e instanceof Npc o && o.goal != rpg.ai.Brain.Goal.FIGHT && (e.distTo(l) > 4 || e.distTo(n) > 2.5f && e.distTo(l) > 2.5f); }
    /** Who he's got to deal with right now, and how. Only ever somebody comin' at him or at you, never the cops. */
    public Actor threat(Npc n, Actor leader) {
        var m = mind(n); Actor him = null, you = null;
        Actor hit = g.time - n.cs.lastHurt < 6 ? g.actor(n.cs.lastAttacker) : null; if (fair(n, hit) && !quit(hit, n, leader) && hit.distTo(n) < 16) him = hit;
        Actor blow = g.time - leader.cs.lastHurt < 8 ? g.actor(leader.cs.lastAttacker) : null; if (fair(n, blow) && !quit(blow, n, leader) && blow.distTo(n) < 16) you = blow;
        if (him == null || you == null) for (Npc e : g.npcs) {
            if (e.fightTarget != n.id && e.fightTarget != leader.id || !e.loaded || Math.abs(e.x - n.x) > 16 || Math.abs(e.z - n.z) > 16 || quit(e, n, leader) || !fair(n, e) || !notices(n, e)) continue;
            if (e.fightTarget == n.id && him == null) him = e; else if (e.fightTarget == leader.id && you == null) you = e;
        }
        Actor foe = him != null ? him : you;
        if (foe == null && m.way == Way.RUN && g.time - m.wayAt < 5.5 && g.actor(m.foe) instanceof Actor f && f.alive) return f;   // you don't stop runnin' the second you can't see him
        if (foe == null) { if (m.way != null && g.time - m.foeSeen > 2.5) over(n, m); return null; }
        m.foeSeen = g.time; boolean mine = him == null && started(foe);
        if (m.way == null || m.foe != foe.id || him != null && !m.onHim) { m.foe = foe.id; m.mine = mine; m.onHim = him != null; m.wayAt = g.time; m.sayNext = m.tryNext = 0; m.way = way(n, foe, him != null, mine); m.shop = null; m.seat = 0; opener(n, m, foe); }
        // you kicked it off and you're gettin' killed: a real friend drags you out of it
        if (m.way == Way.OUT && !m.helped && leader.hp < leader.maxHp() * .35f && close(n) && Temperament.of(n).bravery != Temperament.Bravery.CAUTIOUS) { m.helped = true; m.way = Way.TALK; m.wayAt = g.time; say(n, "That's enough! Both of you!"); }
        return m.way == Way.FIGHT || m.way == Way.RUN ? foe : null;
    }
    private static boolean gun(Actor a) { var s = a.eq.get(rpg.item.ItemDef.Slot.MAIN); return s != null && dark.item.CityItems.firearm(s.def) && !a.sheathed; }
    private Way way(Npc n, Actor foe, boolean onHim, boolean mine) {
        if (mine) return Way.OUT;
        var t = Temperament.of(n); boolean gun = gun(foe), meek = t.flee >= .6f;
        float nerve = t.bravery.factor + .3f * likes(n) + (n.main() != null ? .15f : 0) - (gun ? .35f : 0) - .5f * (1 - n.hp / n.maxHp());
        if (meek && (onHim || gun || likes(n) < CLOSE)) return Way.RUN;
        if (onHim) return nerve < .2f ? Way.RUN : Way.FIGHT;
        if (t.objective == Temperament.Objective.DEFUSE && !gun) return Way.TALK;
        return nerve >= .55f ? Way.FIGHT : nerve < .25f ? Way.RUN : Way.BACK;
    }
    private void opener(Npc n, Mind m, Actor foe) {
        say(n, switch (m.way) {
            case FIGHT -> m.onHim ? "You picked the wrong one!" : "Hey! Get off them!";
            case TALK -> "Whoa, whoa! Nobody has to get hurt!";
            case BACK -> "Leave them alone!";
            case RUN -> "Nope. I can't do this!";
            case OUT -> "You started that. I'm staying out of it.";
        });
    }
    private void over(Npc n, Mind m) { n.failStreak = 0; n.legs = null; n.hasGoalPos = false; n.lastOutcome = "catching their breath"; m.news = m.way == Way.FIGHT ? "fought" : m.way == Way.OUT ? "yours" : "fight"; m.newsAt = g.time; m.chatNext = g.time + 3; m.way = null; m.foe = 0; m.helped = false; m.seat = 0; }
    /** He's had enough: some folks fold sooner than others. */
    public boolean runs(Npc n, Actor foe) { var m = minds.get(n.id); return m != null && m.way == Way.RUN || n.hp < n.maxHp() * (.5f - .4f * Temperament.of(n).bravery.factor); }
    /** Things that come before you: fire, cuffs, hands up. */
    public boolean ownTrouble(Npc n) { return n.restraint != 0 || g.law.inCustody(n) || city.apprehension.surrendered(n.id) || rpg.world.FireSafety.observe(g, n, n.combatant() ? 7 : 11) != null; }

    // ------------------------------------------------------------------ what he does when he ain't just walkin'
    private void face(Npc n, float x, float z) { n.wantYaw = (float) Math.atan2(-(x - n.x), -(z - n.z)); }
    private void still(Npc n) { g.ai.desire(n, rpg.ai.AiSystem.A_IDLE); }
    /** True when he's busy with his own thing and the followin' can wait. */
    public boolean act(Npc n, Actor leader) {
        var m = mind(n);
        if (m.way != null && m.way != Way.FIGHT && m.way != Way.RUN) { standoff(n, m, g.actor(m.foe)); return true; }
        if (meal(n, m, leader)) return true;
        return sit(n, m, leader) || stroll(n, m, leader);
    }
    /** You ain't goin' nowhere, so he drifts: couple steps over there, looks at whatever's there, comes back. Walk off and he's right with you. */
    private boolean stroll(Npc n, Mind m, Actor l) {
        if (n.order != Companions.Order.FOLLOW || l.sneaking || Math.hypot(l.vx, l.vz) > .3 || n.distTo(l) > 6 || n.speech != null || city.klasp.social.talkingTo() == n) { m.stillAt = -1; m.stroll = null; m.lookTill = -1; return false; }
        if (m.stillAt < 0) { m.stillAt = g.time; m.strollNext = g.time + 9 + 8 * g.roll(n.id, (long) g.time); }
        if (m.stroll != null) {
            n.lastOutcome = "looking around"; if (!g.ai.brain().travel(n, m.stroll[0], l.y, m.stroll[1], false, .4f) && g.time < m.lookTill) return true;
            m.stroll = null; m.lookTill = g.time + 3.5 + 3 * g.roll(n.id * 3, (long) g.time); m.strollNext = m.lookTill + 10 + 12 * g.roll(n.id * 5, (long) g.time); return true;
        }
        if (g.time < m.lookTill) { still(n); n.wantYaw = m.lookYaw; n.lastOutcome = "looking around"; return true; }
        if (g.time < m.strollNext) return false;
        for (int k = 0; k < 8; k++) {
            double a = 2 * Math.PI * g.roll(n.id + k * 31, (long) g.time); float r = 1.7f + 1.1f * (float) g.roll(n.id * 7 + k, (long) g.time), x = l.x + r * (float) Math.cos(a), z = l.z + r * (float) Math.sin(a);
            if (Math.hypot(x - n.x, z - n.z) < 1.2 || !g.vox.navigation.validPoint(x, l.y, z, q -> false) || !g.vox.navigation.validLeg(n.x, n.y, n.z, x, l.y, z, q -> false)) continue;
            m.stroll = new float[]{x, z}; m.lookYaw = (float) Math.atan2(-(x - l.x), -(z - l.z)); m.lookTill = g.time + 6; return true;   // six seconds to get there or forget it
        }
        m.strollNext = g.time + 5; return false;
    }
    private void standoff(Npc n, Mind m, Actor foe) {
        if (foe == null) { still(n); return; }
        if (n.seated) g.ai.brain().seating.stand(n);
        float d = n.distTo(foe), want = m.way == Way.TALK ? 2.2f : 5; n.lastOutcome = m.way == Way.TALK ? "talking them down" : "keeping back";
        if (m.way == Way.TALK && d > want + .5f) { g.ai.brain().travel(n, foe.x, foe.y, foe.z, true, want); return; }
        if (m.way != Way.TALK && d < 3.5f) { float x = n.x + (n.x - foe.x) / Math.max(.1f, d) * 3, z = n.z + (n.z - foe.z) / Math.max(.1f, d) * 3; if (g.vox.navigation.validPoint(x, n.y, z, q -> !q.locked)) { g.ai.brain().travel(n, x, n.y, z, false, .6f); return; } }
        still(n); face(n, foe.x, foe.z);
        if (g.time > m.sayNext && g.time - m.wayAt > 2.5 && m.way != Way.OUT) { m.sayNext = g.time + 4; say(n, m.way == Way.TALK ? new String[]{"Come on, that's enough!", "Walk away. Both of you.", "It's not worth it!"} : new String[]{"Somebody call the police!", "Stop it! Leave them alone!", "Get out of there!"}); }
        if (m.way == Way.TALK && g.time - m.wayAt > 2.5 && g.time > m.tryNext) {
            m.tryNext = g.time + 2.8;
            if (foe instanceof Npc e && !gun(e) && city.events.of(e) == null && g.roll(n.id, (long) (g.time * 3)) < .45f) { e.fightTarget = 0; e.hostileToPlayer = false; e.cs.cancel(); g.combat.setBlock(e, false); city.melee.stand(e); g.ai.calm(e); g.player.cs.lastAttacker = 0; g.ai.say(e, "Fine. Whatever. Keep them away from me."); }
        }
    }
    /** Hungry: somewhere open right here, he goes in and buys it himself. Nothin' around, he eats what he brought. */
    private boolean meal(Npc n, Mind m, Actor leader) {
        var r = n.routine; if (r == null) return false;
        if (g.time < r.eatingUntil) {
            if (n.distTo(leader) > 14) { r.eatingUntil = -1; return false; }
            still(n); face(n, leader.x, leader.z); n.lastOutcome = "eating";
            if (Math.hypot(n.vx, n.vz) < .2f && g.interact.of(n) == null && g.time + 2.2 <= r.eatingUntil) g.interact.begin(new rpg.interact.Work(n, rpg.interact.ItemActions.selfTarget(n), "eat", "Eating", 2, false, g.time, rpg.interact.Result::ok));
            return true;
        }
        if (m.shop != null) {
            var s = city.stores.get(m.shop); if (s == null || !city.trade.open(m.shop) || n.distTo(leader) > 40 || g.time > m.eatNext) { m.shop = null; r.mealStore = null; return false; }
            city.life.lunch(n, s); if (r.mealStore == null) { m.shop = null; m.news = "ate"; m.newsAt = g.time; r.beatSeat = 0; }
            return true;
        }
        if (n.hunger < .55f || g.time < m.eatNext || leader.sneaking || n.order == Companions.Order.MOVE) return false;
        String shop = null; double best = 30;
        for (var s : city.stores.stores.values()) { if (s.feeds <= 0 || !city.trade.open(s.id)) continue; float[] at = dark.econ.Trade.till(s.id); if (at == null) continue; double d = Math.hypot(at[0] - n.x, at[2] - n.z); if (d < best && city.trade.dish(s, n, city.trade.purse(n)) != null) { best = d; shop = s.id; } }
        if (shop != null) { m.shop = shop; m.eatNext = g.time + 60; r.mealStore = null; say(n, anew(m, true, "I'm starving. Let me grab something in there.", "Hold on, I need to eat. Two minutes.", "I'm hungry again. I'll be quick.")); return true; }
        m.eatNext = g.time + 40; if (n.hunger < .7f) return false;
        // nothin' packed, nothin' open: he tells you instead of starvin' quietly
        if (!city.trade.eatIn(n)) { m.eatNext = g.time + 90; say(n, anew(m, true, "I'm starving and I've got nothing on me. Can we find some food?", "Seriously, I need to eat something.", "Is anything open? I haven't got a bite on me.")); return false; }
        r.eatingUntil = g.time + 9; r.beatSeat = 0; say(n, anew(m, true, "Hold up. I need a bite.", "Give me a minute. I packed something.", "Snack break. Don't look at me like that.")); return true;
    }
    /** You sit, he sits, if there's a seat goin'. */
    private boolean sit(Npc n, Mind m, Actor leader) {
        var on = leader == g.player ? city.smart.sitting.on() : null; var B = g.ai.brain();
        if (on == null) { if (n.seated) B.seating.stand(n); m.seat = 0; return n.riseSince >= 0; }
        rpg.objects.Furniture f = g.objects.get(m.seat) instanceof rpg.objects.Furniture k ? k : null;
        if (f == null || f.taken(g, n.id)) { var s = seat(n, leader); if (s == null) return false; m.seat = s.id; f = s; }
        if (B.seating.sitOn(n, f)) { n.lastOutcome = "sitting with you"; still(n); } else if (B.seating.refused(n, f)) { m.seat = 0; return false; }
        return true;
    }
    /** The closest free seat to yours in the same room, next to you on the bench if there's space. */
    private rpg.objects.Furniture seat(Npc n, Actor l) {
        rpg.objects.Furniture best = null; double bd = 6;
        for (var o : g.objects.near(l.x, l.z, 6)) {
            if (!(o instanceof rpg.objects.Furniture f) || !f.seat() || !f.exists() || f.taken(g, n.id) || g.ai.brain().seating.refused(n, f) || Math.abs(f.floor - l.y) > 1.2f || g.wreckage != null && g.wreckage.damaged(f)) continue;
            double d = Math.hypot(f.x - l.x, f.z - l.z); if (d < bd && g.vox.sight(l.x, l.eyeY(), l.z, f.x, f.floor + 1.4f, f.z)) { bd = d; best = f; }
        }
        return best;
    }
    /** Can't get to you. He tells you, waits a bit, then finds his own way home. */
    public boolean lost(Npc n, Actor leader) {
        var m = mind(n); float d = n.distTo(leader); boolean stuck = d > 9 && (n.failStreak >= 2 || n.lastOutcome != null && n.lastOutcome.startsWith("no traversable"));
        if (d < 8) m.lostAt = -1; else if (stuck && m.lostAt < 0) { m.lostAt = g.time; say(n, "I can't get over there! I'll wait here."); }
        if (m.lostAt < 0) return false;
        if (g.time - m.lostAt > 60) { if (!has(n)) { m.lostAt = -1; n.failStreak = 0; return false; } leave(n, "couldn't keep up", "I'll find my own way home."); return true; }
        // he gives it another go every few seconds
        if ((g.time - m.lostAt) % 8 > 5) return false; still(n); face(n, leader.x, leader.z); return true;
    }

    // ------------------------------------------------------------------ small talk
    private void chat(Npc n, Mind m) {
        if (g.time < m.chatNext || n.speech != null || n.distTo(g.player) > 7 || g.player.sneaking || city.klasp.social.talkingTo() != null) return;
        String tag = m.news == null || g.time - m.newsAt >= 40 ? null : m.news.equals("fought") || m.news.equals("yours") || m.news.equals("fight") ? m.news : "over"; m.news = null;
        // what he sees, what time it is, what y'all are doin': it's all conditions in data/talk/with.txt. Nothin' new to say, he looks again in a bit
        String s = city.banter.line("with", n, city.banter.facts(n, g.player).with("tag", tag), false);
        m.chatNext = g.time + (s == null ? 15 : 55 + 50 * g.roll(n.id, (long) g.time)); if (s != null) say(n, s);
    }

    // ------------------------------------------------------------------ the save
    public Map<String, Object> save() {
        var a = new ArrayList<Object>(); for (var d : deals.values()) a.add(List.of(d.id, d.rate, d.since, d.paidUntil, d.owed)); var b = new ArrayList<Object>(); for (var d : debts.values()) b.add(List.of(d.id, d.owed, d.at, d.sore));
        var m = new LinkedHashMap<String, Object>(); m.put("with", a); m.put("owed", b); return m;
    }
    @SuppressWarnings("unchecked") public void load(Map<String, Object> m) {
        deals.clear(); debts.clear(); minds.clear(); first.clear(); clock = -1; loaded = true;
        for (Object o : (List<Object>) m.getOrDefault("with", List.of())) { var l = (List<Object>) o; var d = new Deal(num(l, 0).longValue(), num(l, 1).longValue(), num(l, 2).doubleValue()); d.paidUntil = num(l, 3).doubleValue(); d.owed = num(l, 4).longValue(); deals.put(d.id, d); }
        for (Object o : (List<Object>) m.getOrDefault("owed", List.of())) { var l = (List<Object>) o; var d = new Debt(num(l, 0).longValue(), num(l, 1).longValue(), num(l, 2).doubleValue()); d.sore = Boolean.TRUE.equals(l.get(3)); debts.put(d.id, d); }
    }
    private static Number num(List<Object> l, int i) { return (Number) l.get(i); }
    /** Old saves: somebody trailin' you with no deal and no job for you goes home. */
    private void sort() {
        deals.values().removeIf(d -> !(g.actor(d.id) instanceof Npc n) || !n.alive || n.companionOf != city.me); for (var d : deals.values()) d.liked = likes((Npc) g.actor(d.id));
        for (Npc n : g.npcs) if (n.companionOf == city.me && !has(n) && !helper(n)) com().leave(n);
    }
}
