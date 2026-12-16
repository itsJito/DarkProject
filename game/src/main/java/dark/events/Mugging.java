package dark.events;

import dark.City;
import dark.Data;
import dark.klasp.Klasp;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;

/**
 * The first random event: a mugger. Someone comes up out of the street to the player, knife out, and demands every
 * dollar of their cash. Through KLASP the player hands it over or refuses; anything else the player does - draws a gun,
 * swings first, walks off, says nothing, waits for a patrol car - is answered too, by the mugger's nerve against what
 * they are facing.
 *
 * <p>Who: a mugger the street already has (one who robbed the player before and is free, near enough to walk up), or a
 * new one made the same way the city makes any street robber ({@link dark.ai.People}), coming from out of the player's
 * view. Muggers stay in the world afterwards - with the cash, a record, and a memory of the player - for the police to
 * find and for the player to meet again.
 *
 * <p>When: more often at night, in the dark, on quiet streets, with more cash showing; never with an officer about,
 * indoors, or with nothing worth taking.
 */
public final class Mugging implements Events.Kind {
    public static final String KIND = "mugging";
    final Rpg g; final City city;
    final long minCash; final double cooldown, nerve, demandSeconds;
    final float from, to;
    /** The muggers the street has (they are residents once made), and what passed between each and the player. */
    public final List<Long> crew = new ArrayList<>();
    public final Map<Long, String> lastWith = new HashMap<>();
    /** What each mugger still has of the player's cash (returned if the police take them in). */
    public final Map<Long, Long> owed = new HashMap<>();
    public String lastSpot = "";

    Mugging(Rpg g, City city, Map<String, Object> cfg) {
        this.g = g; this.city = city;
        minCash = Data.lng(cfg, "minCash", 20);
        cooldown = Data.num(cfg, "cooldownMinutes", 480);
        nerve = Data.num(cfg, "nerve", 0.45);
        demandSeconds = Data.num(cfg, "demandSeconds", 14);
        from = (float) Data.num(cfg, "approachFrom", 22);
        to = (float) Data.num(cfg, "approachTo", 34);
    }
    @Override public String id() { return KIND; }
    @Override public double cooldown() { return cooldown; }

    long cash() { return city.money.pocketOf(city.me); }
    boolean night() { double h = g.state.hourOfDay(); return h >= 20 || h < 5.5; }
    float lightAtPlayer() { return g.ai.stealth.light(g.player); }
    boolean outdoors() {
        var p = g.player;
        return g.vox.skyLight((int) Math.floor(p.x), (int) Math.floor(p.eyeY()), (int) Math.floor(p.z)) > 0.5f;
    }

    @Override public String held(Events ev) {
        if (cash() < minCash) return "nothing worth taking";
        if (!outdoors()) return "indoors";
        if (!g.player.grounded) return "not on the street";
        if (Robbery.officerNear(g, g.player, 40) != null) return "police about";
        return null;
    }
    @Override public float weight(Events ev) {
        float w = 1;
        if (night()) w *= 2.5f;
        if (lightAtPlayer() < 0.35f) w *= 1.6f;
        int crowd = Robbery.onlookers(g, g.player, null, 20);
        w *= crowd > 14 ? 0.35f : crowd > 7 ? 0.7f : 1.1f;
        w *= (float) Math.min(2.2, 0.6 + Math.log10(Math.max(10, cash())) * 0.4);
        return w;
    }

    @Override public Events.Run start(Events ev) {
        float[] at = approach();
        if (at == null) { lastSpot = "no clear way to the player"; return null; }
        Npc m = cast(at);
        if (m == null) return null;
        var r = new Run(ev, m, g.state.newEntityId());
        r.begin();
        return r;
    }

    /**
     * Where they come from: a spot on open ground behind or beside the player's view, between {@code from} and {@code to}
     * metres off, outdoors, level with the player, with a clear walk straight to them.
     */
    float[] approach() {
        var p = g.player;
        float look = g.controller == null ? p.yaw : g.controller.camYaw;
        for (int ring = 0; ring < 3; ring++) for (int i = 0; i < 12; i++) {
            // behind first, then out to the sides
            float off = (float) Math.PI + (i % 2 == 0 ? 1 : -1) * (i / 2) * 0.26f;
            float yaw = look + off, d = from + (to - from) * (ring / 2f);
            float x = p.x - (float) Math.sin(yaw) * d, z = p.z - (float) Math.cos(yaw) * d;
            float y = rpg.world.Ground.at(x, z);
            if (Math.abs(y - p.y) > 1.2f) continue;
            int bx = (int) Math.floor(x), by = (int) Math.floor(y + 0.1f), bz = (int) Math.floor(z);
            if (g.vox.solid(bx, by, bz) || g.vox.solid(bx, by + 1, bz) || !g.vox.solid(bx, by - 1, bz)) continue;
            if (g.vox.skyLight(bx, by + 1, bz) < 0.5f) continue;
            if (!rpg.ai.Waypoints.clear(g.vox, x, z, p.x, p.z)) continue;
            lastSpot = String.format("%.0f m %s", d, i < 4 ? "behind" : "to the side");
            return new float[]{x, y, z};
        }
        return null;
    }
    /** One of the street's own muggers if one is free and within walking distance, else a new one at the spot. */
    Npc cast(float[] at) {
        for (long id : crew) {
            if (!(g.actor(id) instanceof Npc n) || !n.alive || !n.loaded || g.law.inCustody(n) || city.recovery.isDowned(n)) continue;
            if (n.duty != null || n.fightTarget != 0 || n.distTo(g.player) > 70 || n.distTo(g.player) < 15) continue;
            if (city.records.stars(n.id) > 0) continue;   // laying low with the police after them
            return n;
        }
        Npc m = dark.ai.People.make(g, dark.ai.People.Kind.MUGGER, at[0], at[2], 0);
        if (m == null) return null;
        crew.add(m.id);
        return m;
    }

    /** Taken in by the police: what they still have of the player's cash goes back to the player. */
    long restitution(Npc s) {
        Long o = owed.remove(s.id);
        if (o == null || o <= 0) return 0;
        long back = city.money.hand(s.id, city.me, o, "returned by the police (restitution)", city.ledger.newEvent());
        if (back > 0) city.notices.post("The police recovered $" + back + " of the cash " + s.name + " took from you.");
        return back;
    }

    @Override public Events.Run resume(Events ev, Map<String, Object> m) {
        if (!(g.actor(((Number) m.getOrDefault("npc", 0)).longValue()) instanceof Npc n) || !n.alive) return null;
        Run r = new Run(ev, n, ((Number) m.get("id")).longValue());
        r.demanded = ((Number) m.getOrDefault("demanded", 0)).longValue();
        r.took = ((Number) m.getOrDefault("took", 0)).longValue();
        r.recorded = Boolean.TRUE.equals(m.get("recorded"));
        // a demand left hanging when the game was saved does not hang on: they think better of it and go
        r.leave("left it after a reload", false);
        return r;
    }
    Map<String, Object> saveKind() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("crew", new ArrayList<>(crew));
        Map<String, Object> w = new LinkedHashMap<>(); for (var e : lastWith.entrySet()) w.put(String.valueOf(e.getKey()), e.getValue());
        m.put("with", w);
        Map<String, Object> o = new LinkedHashMap<>(); for (var e : owed.entrySet()) o.put(String.valueOf(e.getKey()), e.getValue());
        m.put("owed", o);
        return m;
    }
    @SuppressWarnings("unchecked")
    void loadKind(Map<String, Object> m) {
        crew.clear(); lastWith.clear(); owed.clear();
        for (var e : ((Map<String, Object>) m.getOrDefault("owed", Map.of())).entrySet()) owed.put(Long.parseLong(e.getKey()), ((Number) e.getValue()).longValue());
        for (Object o : (List<Object>) m.getOrDefault("crew", List.of())) crew.add(((Number) o).longValue());
        for (var e : ((Map<String, Object>) m.getOrDefault("with", Map.of())).entrySet()) lastWith.put(Long.parseLong(e.getKey()), String.valueOf(e.getValue()));
    }

    // ------------------------------------------------------------------ the run
    public final class Run extends Events.Run {
        final Npc m;
        long demanded, took;
        boolean recorded, askedTwice;
        double deadline, bestDist = 1e9, progressAt, handAt = -1;
        float fleeX, fleeZ;
        int salt;
        /** Why they made the choice they made (the nerve test), for the record and the checks. */
        public String reason = "";

        Run(Events ev, Npc m, long id) { super(KIND, id, true, g.time); this.m = m; }
        @Override public long npc() { return m.id; }
        @Override public boolean involves(Npc n) { return n == m; }
        @Override public Npc presenting() { return phase.equals("demand") ? m : null; }
        @Override public String subtitle() { return phase.equals("demand") ? "Demanding your cash" : phase.equals("approach") ? "Coming your way" : ""; }
        @Override public boolean threatens(Actor a) { return a == m && (phase.equals("demand") || phase.equals("approach") && m.distTo(g.player) < 6 || phase.equals("fight")); }
        @Override public String detail() { return m.name + (took > 0 ? ", $" + took + " taken" : demanded > 0 ? ", $" + demanded + " demanded" : "") + (reason.isEmpty() ? "" : "; " + reason); }
        public Npc mugger() { return m; }

        void begin() {
            // they come at the player as anyone would walk up to them, not yet hostile: the threat is in the words
            m.hostileToPlayer = false; m.fightTarget = 0; m.fearOf = 0; m.hunt = null;
            m.sheathed = true;
            follow(false);
            progressAt = g.time;
            phase("approach", g.time);
        }
        void follow(boolean run) {
            float dx = m.x - g.player.x, dz = m.z - g.player.z, d = (float) Math.hypot(dx, dz);
            float r = 1.3f, tx = d < 0.01f ? g.player.x : g.player.x + dx / d * r, tz = d < 0.01f ? g.player.z : g.player.z + dz / d * r;
            if (m.duty == null || m.duty.kind != Duty.Kind.EVENT) { m.duty = new Duty(Duty.Kind.EVENT, id, tx, tz, Float.NaN, run, g.time + 1e6, "a word with a mark"); m.nextThink = 0; }
            else { m.duty.x = tx; m.duty.z = tz; }
            m.duty.target = g.player.id;
        }

        @Override public void update(float dt) {
            if (!m.alive) { end(city.recovery.isDowned(m) ? "mugger down" : "mugger killed"); return; }
            if (g.law.inCustody(m)) { end("mugger arrested"); return; }
            if (!g.player.alive) { leave("the mark went down", false); }
            float d = m.distTo(g.player);
            boolean hit = m.cs.lastAttacker == g.player.id && g.time - m.cs.lastHurt < 1.5;
            boolean gun = city.loadout.drawn() != null && !g.player.sheathed && dark.item.CityItems.firearm(g.player.main());
            switch (phase) {
                case "approach" -> {
                    if (hit) { fight("you struck first"); return; }
                    Npc cop = Robbery.officerNear(g, m, 24);
                    if (cop != null) { leave("a patrol came by (" + cop.name + ")", false); return; }
                    if (gun && d < 16 && g.ai.canSee(m, g.player)) { flee("saw the gun before a word was said"); return; }
                    follow(d > 10);
                    if (d < bestDist - 0.5) { bestDist = d; progressAt = g.time; }
                    if (g.time - progressAt > 35 || d > 50) { leave("lost the mark", false); return; }
                    if (d <= 2.4f) demand();
                }
                case "demand" -> {
                    follow(false);
                    Robbery.face(m, g.player);
                    if (hit) { fight("you struck first"); return; }
                    Npc cop = Robbery.officerNear(g, m, 26);
                    if (cop != null) { flee("an officer came into view (" + cop.name + ")"); return; }
                    if (gun && g.ai.canSee(m, g.player)) { if (brave(-0.45f)) fight("called the bluff on the gun"); else flee("backed off from the gun"); return; }
                    if (d > 6.5f) {
                        if (brave(-0.15f)) { say("Hey! I'm not done with you!"); fight("chased the mark down"); }
                        else { say(pick("Yeah, keep walking.", "Run along, then.")); leave("the mark walked off", false); }
                        return;
                    }
                    if (g.time > deadline) {
                        if (!askedTwice) { askedTwice = true; deadline = g.time + 10; say(pick("I'm not asking twice.", "Did you hear me? The cash.")); }
                        else if (brave(0)) { say("Have it your way."); fight("tired of waiting"); }
                        else { say("Forget it. Not worth it."); leave("gave up waiting", false); }
                    }
                }
                case "handover" -> {
                    double t = g.time - phaseAt;
                    Robbery.face(m, g.player); Robbery.face(g.player, m);
                    if (handAt < 0 && t >= Robbery.OFFER) { handAt = g.time; Robbery.offer(g, g.player, m); }
                    if (took == 0 && t >= Robbery.MEET) {
                        took = Robbery.pass(city, g.player, m, "handed over to a mugger");
                        if (took > 0) { city.notices.post("You handed over $" + took + "."); owed.merge(m.id, took, Long::sum); }
                        lastWith.put(m.id, "paid");
                    }
                    if (t >= Robbery.DONE) { say(pick("Smart.", "Pleasure doing business.", "Don't follow me.")); leave("paid", true); }
                }
                case "fight" -> {
                    m.hostileToPlayer = true; m.fightTarget = g.player.id; m.sheathed = false;
                    if (m.hp < m.maxHp() * 0.35f) { flee("hurt, ran for it"); return; }
                    if (!g.player.alive) { leave("left the mark on the ground", true); return; }
                    if (d > 40 || g.time - phaseAt > 90) leave("broke it off", false);
                }
                case "leave", "flee" -> {
                    if (phase.equals("flee")) away(true);
                    else if (m.duty == null || m.duty.kind != Duty.Kind.EVENT) away(false);
                    if (d > 45 || g.time - phaseAt > 50 || m.distTo(fleeX, fleeZ) < 2) { release(); end(outcome == null ? "ended" : outcome); }
                }
                default -> { }
            }
        }

        void demand() {
            phase("demand", g.time);
            demanded = cash();
            deadline = g.time + demandSeconds;
            m.sheathed = false;   // the knife comes out
            String again = "paid".equals(lastWith.get(m.id)) ? "You again. You know how this goes - " : "refused".equals(lastWith.get(m.id)) ? "Remember me? This time, " : "";
            say(again + pick("your cash. All of it. Now.", "wallet. Hand it over - all of it.", "empty your pockets. Every dollar."));
            if (g.sfx != null) g.sfx.ui("text_popup", 0.5f);
            city.notices.critical("A mugger is demanding your cash. Hand it over or refuse.");
            record();
        }
        void record() {
            if (recorded) return;
            recorded = true;
            Robbery.offence(g, m, g.player, demanded);
        }

        // ------------------------------------------------------------------ KLASP
        @Override public List<Klasp.Action> actions(Npc n) {
            if (!phase.equals("demand")) return List.of();
            List<Klasp.Action> l = new ArrayList<>();
            long c = cash();
            l.add(new Klasp.Action(Klasp.Slot.POSITIVE, "mugging.comply", c > 0 ? "Hand over $" + c : "Show empty pockets", true, null));
            l.add(new Klasp.Action(Klasp.Slot.NEGATIVE, "mugging.refuse", "Refuse", true, null));
            return l;
        }
        @Override public boolean perform(Npc n, String action) {
            switch (action) {
                case "mugging.comply" -> {
                    if (!phase.equals("demand")) return true;
                    if (cash() <= 0) { say("Nothing? Unbelievable."); leave("the mark had nothing", false); return true; }
                    phase("handover", g.time);
                    Robbery.pocket(g, g.player);
                    return true;
                }
                case "mugging.refuse" -> {
                    if (!phase.equals("demand")) return true;
                    lastWith.put(m.id, "refused");
                    if (brave(0)) { say(pick("Wrong answer.", "Then I'll take it.")); fight("refused, so they came at you"); }
                    else { say(pick("Your loss.", "Tough guy, huh. Fine.")); leave("refused; they backed off", false); }
                    return true;
                }
                case "threaten" -> {   // a gun turned on them (KLASP armed)
                    if (brave(-0.6f)) { say("You won't use it."); fight("called the bluff on the gun"); }
                    else { say(pick("Whoa - whoa! I'm gone!", "Easy! Easy! I'm leaving!")); flee("ran from the gun"); }
                    return true;
                }
                default -> { return false; }
            }
        }

        // ------------------------------------------------------------------ nerve and endings
        /**
         * Whether they hold their nerve: their own nerve, braver at night and in the dark, shaken by a crowd, by a fit
         * opponent and by having lost to this player before; {@code mod} is what the moment adds (a gun: a lot).
         */
        boolean brave(float mod) {
            float v = (float) nerve + mod;
            if (night()) v += 0.1f;
            if (lightAtPlayer() < 0.3f) v += 0.05f;
            v -= Math.min(0.3f, Robbery.onlookers(g, m, g.player, 15) * 0.05f);
            v -= Math.min(0.2f, g.player.skills.level(rpg.skill.Skill.ATTACK) / 250f);
            if ("lost".equals(lastWith.get(m.id))) v -= 0.2f;
            if (m.hp < m.maxHp() * 0.7f) v -= 0.25f;
            boolean yes = g.roll(id + salt++, m.id) < Math.max(0.03f, Math.min(0.97f, v));
            reason = String.format("nerve %.2f -> %s", v, yes ? "held" : "broke");
            return yes;
        }
        void fight(String why) {
            outcome = why;
            phase("fight", g.time);
            m.duty = null;
            m.hostileToPlayer = true; m.fightTarget = g.player.id; m.sheathed = false; m.nextThink = 0;
            record();
        }
        void flee(String why) {
            outcome = why;
            phase("flee", g.time);
            lastWith.putIfAbsent(m.id, "lost");
            if (why.contains("hurt") || why.contains("gun")) lastWith.put(m.id, "lost");
            m.hostileToPlayer = false; m.fightTarget = 0; m.sheathed = true;
            pickFlee();
            away(true);
        }
        void leave(String why, boolean run) {
            outcome = why;
            phase("leave", g.time);
            m.hostileToPlayer = false; m.fightTarget = 0; m.sheathed = true;
            pickFlee();
            away(run);
        }
        void pickFlee() {
            float dx = m.x - g.player.x, dz = m.z - g.player.z, d = (float) Math.max(0.1, Math.hypot(dx, dz));
            fleeX = m.x + dx / d * 40; fleeZ = m.z + dz / d * 40;
            for (int i = 0; i < 8 && !rpg.ai.Waypoints.clear(g.vox, m.x, m.z, fleeX, fleeZ); i++) {
                double a = Math.atan2(dx, dz) + (i % 2 == 0 ? 1 : -1) * (i / 2 + 1) * 0.5;
                fleeX = m.x + (float) Math.sin(a) * 30; fleeZ = m.z + (float) Math.cos(a) * 30;
            }
        }
        void away(boolean run) {
            if (m.duty == null || m.duty.kind != Duty.Kind.EVENT || m.duty.run != run) { m.duty = new Duty(Duty.Kind.EVENT, id, fleeX, fleeZ, Float.NaN, run, g.time + 120, run ? "getting away" : "walking off"); m.nextThink = 0; }
            m.duty.x = fleeX; m.duty.z = fleeZ; m.duty.target = 0;
        }
        /** Back to the street: they keep what they took, remember the player, and loiter where they ended up. */
        void release() {
            if (m.duty != null && m.duty.kind == Duty.Kind.EVENT) m.duty = null;
            m.hostileToPlayer = false; m.fightTarget = 0; m.sheathed = true; m.nextThink = 0;
            m.postX = m.dutyX = m.homeX = m.x; m.postZ = m.dutyZ = m.homeZ = m.z; m.postY = m.y;
            m.knowsPlayer = true;
            city.relations.nudge(m.id, city.me, took > 0 ? 0.05f : -0.2f, took > 0 ? "robbed them" : "a mugging that went wrong");
        }
        void say(String line) { g.ai.say(m, line); }
        String pick(String... lines) { return lines[(int) Math.floorMod(id + salt++, lines.length)]; }

        @Override public Map<String, Object> save() {
            var s = super.save();
            s.put("npc", m.id); s.put("demanded", demanded); s.put("took", took); s.put("recorded", recorded);
            return s;
        }
    }
}
