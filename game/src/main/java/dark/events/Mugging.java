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
 * <p>Who: somebody who lives here, with nothing in their pocket and a reason, same as {@link Stickup}. Nobody gets made for
 * it. The old street muggers a save still has get first go, they've got nothing else on.
 *
 * <p>When: more often at night, in the dark, on quiet streets, with more cash showing; never with an officer about,
 * indoors, or with nothing worth taking.
 */
public final class Mugging implements Events.Kind {
    public static final String KIND = "mugging";
    final Rpg g; final City city;
    final long minCash; final double cooldown, nerve, demandSeconds;
    final float to;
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
        if (g.notarget()) return "nobody there";
        if (cash() < minCash) return "nothing worth taking";
        if (!outdoors()) return "indoors";
        if (!g.player.grounded) return "not on the street";
        if (Robbery.officerNear(g, g.player, 40) != null) return "police about";
        if (!city.events.stickup.quiet()) return "somebody else is being robbed";
        if (city.klasp.social.talkingTo() != null) return "in the middle of a talk";
        if (city.events.stickup.eyes(g.player, null) > (night() ? 2 : 1)) return "too many people about";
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
        Npc m = cast(ev.forced);
        if (m == null) { lastSpot = "nobody about who'd do it"; return null; }
        lastSpot = String.format("%s, %.0f m off", m.role == Npc.Role.MUGGER ? "an old hand" : "somebody skint", m.distTo(g.player)); city.events.stickup.rest();
        var r = new Run(ev, m, g.state.newEntityId());
        r.begin();
        return r;
    }

    /** One of the old street muggers if he's near enough, or whoever's broke enough to try it. Asked for by hand, the likeliest will do. */
    Npc cast(boolean forced) {
        for (long id : crew) {
            if (!(g.actor(id) instanceof Npc n) || !n.alive || !n.loaded || g.law.inCustody(n) || city.recovery.isDowned(n)) continue;
            if (n.duty != null || n.fightTarget != 0 || n.distTo(g.player) > 70 || n.distTo(g.player) < 15) continue;
            if (city.records.stars(n.id) > 0) continue;   // laying low with the police after them
            return n;
        }
        var st = city.events.stickup; Npc best = null; float most = 0;
        for (Npc n : g.npcs) {
            float d = n.distTo(g.player); if (!n.alive || !n.loaded || d < 5 || d > to || Math.abs(n.y - g.player.y) > 1.2f || city.records.stars(n.id) > 0 || city.roles.crew(n.id) != null || n.companionOf != 0 || n.watch() || n.soldier) continue;
            if (city.relations.of(n.id, city.me) >= .2f || !city.life.quarrels.free(n) || !g.ai.canSee(n, g.player)) continue;
            boolean would = st.desperate(n); if (!would && !(forced && dark.social.Temperament.of(n).flee < .5f && n.role != Npc.Role.MEDIC)) continue;
            float need = st.need(n) + (would ? 1 : 0); if (!forced && g.roll(n.id * 67, (long) g.time) > st.need(n) * st.need(n)) continue;
            if (need > most) { most = need; best = n; }
        }
        return best;
    }

    /** Taken in by the police: what they still have of the player's cash goes back to the player. */
    long restitution(Npc s) {
        Long o = owed.remove(s.id);
        if (o == null || o <= 0) return 0;
        long back = city.money.hand(s.id, city.me, o, "returned by the police (restitution)", city.ledger.newEvent());
        if (back > 0) city.notices.post("Police returned $" + back);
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
        boolean recorded, askedTwice, begged, helping;
        final Robbery.Stage stage; boolean showed;
        private boolean old() { return m.role == Npc.Role.MUGGER; }
        double deadline, bestDist = 1e9, progressAt, handAt = -1;
        float fleeX, fleeZ;
        int salt;
        /** Why they made the choice they made (the nerve test), for the record and the checks. */
        public String reason = "";

        Run(Events ev, Npc m, long id) { super(KIND, id, true, g.time); this.m = m; stage = new Robbery.Stage(g, city, m, g.player); }
        @Override protected void end(String how) { if (!done) { drop(); stage.straight(); g.player.handsUpUntil = Math.min(g.player.handsUpUntil, g.time); } super.end(how); }
        @Override public long npc() { return m.id; }
        @Override public boolean involves(Npc n) { return n == m; }
        @Override public Npc presenting() { return phase.equals("demand") ? m : null; }
        @Override public String subtitle() { return phase.equals("demand") ? begged ? "Hungry" : "Mugger" : phase.equals("approach") ? "Approaching" : ""; }
        @Override public boolean threatens(Actor a) { return a == m && (phase.equals("demand") || phase.equals("approach") && m.distTo(g.player) < 6 || phase.equals("fight")); }
        @Override public String detail() { return m.name + (took > 0 ? ", $" + took + " taken" : demanded > 0 ? ", $" + demanded + " demanded" : "") + (reason.isEmpty() ? "" : "; " + reason); }
        public Npc mugger() { return m; }
        /** Somebody who couldn't walk past while it was you. Hoodie, it only ever happened for residents, you could get robbed next to your best friend. */
        public Npc hero; private boolean looked; private double shoutAt;
        private boolean helped() {
            if (begged) return false;
            if (!looked && g.time - phaseAt > 1.8) {
                looked = true; hero = city.events.stickup.steps(g.player, m, id, .5f); if (hero == null) return false; shoutAt = g.time;
                city.life.onlookers.leave(hero); city.life.scenarios.interrupt(hero); boolean pal = city.relations.of(hero.id, city.me) >= .3f; rpg.render.Faces.react(g, hero, rpg.render.Faces.Mood.ANGRY, 6);
                g.ai.say(hero, pal ? g.ai.fresh(hero, "Hey! That's my friend!", "Get away from them!") : g.ai.fresh(hero, "Hey! Leave them alone!", "Back off! Let them go!"));
            }
            if (hero == null) return false; if (!hero.alive || !hero.loaded || hero.ragdoll != 0 || hero.fearOf != 0 || g.time - shoutAt > 12) { drop(); hero = null; return false; }
            float dx = hero.x - m.x, dz = hero.z - m.z, l = Math.max(.1f, (float) Math.hypot(dx, dz)), x = m.x + dx / l * 1.3f, z = m.z + dz / l * 1.3f;
            if (hero.duty == null || hero.duty.incident != id || Math.hypot(hero.duty.x - x, hero.duty.z - z) > .6) { hero.duty = new Duty(Duty.Kind.EVENT, id, x, z, Float.NaN, true, g.time + 14, "stopping a robbery"); hero.duty.within = .5f; hero.duty.target = m.id; hero.legs = null; hero.hasGoalPos = false; hero.nextThink = 0; }
            if (l > 2.2f) return false;
            city.relations.nudge(m.id, hero.id, -.3f, "got in the way"); city.relations.nudge(hero.id, city.me, .05f, "stepped in for them"); Npc h = hero; drop(); g.player.handsUpUntil = Math.min(g.player.handsUpUntil, g.time);
            if (brave(-.3f)) { say("Mind your own business!"); flee("somebody stepped in, and he went for them"); m.duty = null; g.ai.provoked(m, h); g.ai.provoked(h, m); }
            else { say(pick("Alright! I'm going!", "Forget it, I'm gone!")); flee("somebody stepped in"); }
            return true;
        }
        private void drop() { if (hero != null && hero.duty != null && hero.duty.incident == id) { hero.duty = null; hero.nextThink = 0; } }
        public boolean begged() { return begged; }

        void begin() {
            // they come at the player as anyone would walk up to them, not yet hostile: the threat is in the words
            m.hostileToPlayer = false; m.fightTarget = 0; m.fearOf = 0; m.hunt = null;
            m.sheathed = true; if (!old()) city.life.scenarios.interrupt(m);
            follow(false);
            progressAt = g.time;
            phase("approach", g.time);
        }
        /** Where he ends up stood: a stride off, where you can see each other. */
        private float[] spot() {
            float dx = m.x - g.player.x, dz = m.z - g.player.z, d = (float) Math.hypot(dx, dz);
            float r = 1.3f, tx = d < 0.01f ? g.player.x : g.player.x + dx / d * r, tz = d < 0.01f ? g.player.z : g.player.z + dz / d * r;
            // off his shoulder, not dead in front: from behind his own head he'd never see who's robbing him
            if (g.controller != null && d > .01f && d < 9) { float cam = g.controller.camYaw, ahead = -(float) (dx * Math.sin(cam) + dz * Math.cos(cam)) / d, right = (float) (dx * Math.cos(cam) - dz * Math.sin(cam)) / d; if (ahead > .7f) { float a = cam - (right < -.12f ? -1 : 1) * .72f; tx = g.player.x - (float) Math.sin(a) * r; tz = g.player.z - (float) Math.cos(a) * r; } }
            return new float[]{tx, tz};
        }
        void follow(boolean run) {
            float[] to = spot(); float tx = to[0], tz = to[1];
            if (m.duty == null || m.duty.kind != Duty.Kind.EVENT) { m.duty = new Duty(Duty.Kind.EVENT, id, tx, tz, Float.NaN, run, g.time + 1e6, "a word with a mark"); m.nextThink = 0; }
            else { m.duty.x = tx; m.duty.z = tz; }
            m.duty.target = g.player.id;
        }

        @Override public void update(float dt) {
            if (!m.alive) { end(city.recovery.isDowned(m) ? "mugger down" : "mugger killed"); return; }
            if (g.law.inCustody(m)) { end("mugger arrested"); return; }
            if (!g.player.alive) { leave("the mark went down", false); }
            if (g.notarget()) { end("lost sight of them"); return; }
            float d = m.distTo(g.player);
            boolean hit = m.cs.lastAttacker == g.player.id && g.time - m.cs.lastHurt < 1.5;
            boolean gun = city.loadout.drawn() != null && !g.player.sheathed && dark.item.CityItems.firearm(g.player.main());
            if (!phase.equals("approach")) stage.bodies(phase.equals("demand") && !begged && d < 2.2f && !gun || phase.equals("handover"), !helping, dt);
            switch (phase) {
                case "approach" -> {
                    if (hit) { fight("you struck first"); return; }
                    Npc cop = Robbery.officerNear(g, m, 24);
                    if (cop != null) { leave("a patrol came by (" + cop.name + ")", false); return; }
                    if (gun && d < 16 && g.ai.canSee(m, g.player)) { flee("saw the gun before a word was said"); return; }
                    follow(d > 10);
                    if (d < bestDist - 0.5) { bestDist = d; progressAt = g.time; }
                    if (g.time - progressAt > 35 || d > 50) { leave("lost the mark", false); return; }
                    if (d <= 2.4f) { if (city.events.stickup.eyes(g.player, m) > (night() ? 2 : 1)) { leave("too many people about", false); return; } demand(); }
                }
                case "demand" -> {
                    follow(false); if (d < 2.6f) { m.duty.x = m.x; m.duty.z = m.z; stage.closeIn(dt, spot()); }
                    Robbery.face(m, g.player); if (g.time - phaseAt > .9) stage.shifty();
                    // hands go up by themselves. Move or grab something and they're yours again
                    if (!gun && !begged && d < 3 && Math.hypot(g.player.vx, g.player.vz) < .4 && g.player.cs.phase == Actor.Combat.Phase.IDLE) g.player.handsUpUntil = g.time + .2;
                    if (helped()) return;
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
                        if (!askedTwice) { askedTwice = true; deadline = g.time + 10; say(book("mug.hurry", pick("I'm not asking twice.", "Did you hear me? The cash."))); }
                        else if (brave(0)) { say("Have it your way."); fight("tired of waiting"); }
                        else if (!beg()) { say("Forget it. Not worth it."); leave("gave up waiting", false); }
                    }
                }
                case "handover" -> {
                    double t = g.time - phaseAt;
                    if (!stage.met && d > 2.8f) { phase("demand", g.time); stage.offered = stage.grabbing = helping = false; deadline = g.time + 6; say("Where do you think you're going?"); return; }
                    Robbery.face(m, g.player); Robbery.face(g.player, m); if (!stage.met) stage.closeIn(dt, spot());
                    if (stage.across(t, false, !helping)) {
                        if (helping) { took = city.money.hand(city.me, m.id, Math.min(cash(), offer()), "gave it to somebody who was hungry", city.ledger.newEvent()); city.notices.post("Gave $" + took); lastWith.put(m.id, "helped"); }
                        else { record(); took = Robbery.pass(city, g.player, m, "handed over to a mugger"); if (took > 0) { city.notices.post("Handed over $" + took); owed.merge(m.id, took, Long::sum); } lastWith.put(m.id, "paid"); }
                    }
                    if (t < stage.over(!helping)) return;
                    if (helping) { say(book("mug.helped", pick("I'm sorry. I was hungry. I'm sorry.", "I... thanks. I shouldn't have done that."))); m.reply = Npc.Reply.NOD; m.replyAt = g.time; leave("given a hand instead", false); }
                    else { say(book("mug.paid", pick("Don't follow me.", "Stay there. Don't move.", "Smart."))); leave("paid", true); }
                }
                case "fight" -> {
                    m.hostileToPlayer = true; m.fightTarget = g.player.id; m.sheathed = false;
                    if (m.hp < m.maxHp() * 0.35f) { flee("hurt, ran for it"); return; }
                    if (!g.player.alive) { leave("left the mark on the ground", true); return; }
                    if (d > 40 || g.time - phaseAt > 90) leave("broke it off", false);
                }
                case "leave", "flee" -> {
                    if (m.fightTarget != 0) { if (g.time - phaseAt > 50) { release(); end(outcome == null ? "ended" : outcome); } return; }   // busy with whoever got in the way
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
            m.sheathed = false;   // the knife comes out, if he's got one
            g.law.started(m, g.player); m.reply = Npc.Reply.POINT; m.replyAt = g.time; rpg.render.Faces.react(g, m, rpg.render.Faces.Mood.ANGRY, 6);
            String again = "paid".equals(lastWith.get(m.id)) ? "You again. You know how this goes - " : "refused".equals(lastWith.get(m.id)) ? "Remember me? This time, " : "";
            if (!old() && again.isEmpty()) { String w = pick(city.events.stickup.wants(m)); say(city.events.stickup.needy(m) ? w : book("mug.ask", w)); } else { String l = pick("your cash. All of it. Now.", "wallet. Hand it over - all of it.", "empty your pockets. Every dollar."); String s = again.isEmpty() ? Character.toUpperCase(l.charAt(0)) + l.substring(1) : again + l; say("refused".equals(lastWith.get(m.id)) ? s : book(again.isEmpty() ? "mug.ask" : "mug.again", s)); }
            if (g.sfx != null) g.sfx.ui("text_popup", 0.5f);
            city.notices.critical("Mugged: pay or refuse");
        }
        /** What a hand costs: a quarter of what's on you, never less than five or more than twenty. */
        long offer() { return Math.clamp(cash() / 4, 5, 20); }
        /** Lost his nerve and he's still hungry. The hard man's gone, so he just asks. */
        private boolean beg() {
            if (old() || begged || cash() < 5 || !city.events.stickup.needy(m)) return false;
            begged = true; askedTwice = true; deadline = g.time + 12; m.sheathed = true; record(); rpg.render.Faces.react(g, m, rpg.render.Faces.Mood.SAD, 8);
            say(book("mug.beg", m.hunger > .5f ? pick("Look... I'm just hungry. Anything. Please.", "I can't even do this right. Have you got anything? For food?") : pick("I'm going to lose my place. Please. Anything.", "I'm sorry. It's the rent. Could you help me out?"))); return true;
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
            boolean help = !old() && c >= 5 && city.events.stickup.needy(m);
            if (begged) l.add(new Klasp.Action(Klasp.Slot.POSITIVE, "mugging.help", "Help $" + Math.min(c, offer()), true, null));
            else { l.add(new Klasp.Action(Klasp.Slot.POSITIVE, "mugging.comply", c > 0 ? "Pay $" + c : "I'm broke", true, null)); if (help) l.add(new Klasp.Action(Klasp.Slot.SPECIAL, "mugging.help", "Help $" + Math.min(c, offer()), true, null)); }
            l.add(new Klasp.Action(Klasp.Slot.NEGATIVE, "mugging.refuse", "Refuse", true, null));
            return l;
        }
        @Override public boolean perform(Npc n, String action) {
            switch (action) {
                case "mugging.comply" -> {
                    if (!phase.equals("demand")) return true;
                    if (cash() <= 0) { record(); say(book("mug.broke", "Nothing? Unbelievable.")); leave("the mark had nothing", false); return true; }
                    phase("handover", g.time);
                    Robbery.pocket(g, g.player);
                    return true;
                }
                case "mugging.help" -> {
                    if (!phase.equals("demand") || cash() < 5) return true;
                    helping = true; g.player.handsUpUntil = -99; phase("handover", g.time); Robbery.pocket(g, g.player);
                    return true;
                }
                case "mugging.refuse" -> {
                    if (!phase.equals("demand")) return true;
                    if (begged) { say(pick("Yeah. Okay. Sorry.", "Right. Forget I asked.")); leave("asked for help, got none", false); return true; }
                    lastWith.put(m.id, "refused");
                    if (brave(0)) { say(pick("Wrong answer.", "Then I'll take it.")); fight("refused, so they came at you"); }
                    else if (!beg()) { say(pick("Your loss.", "Tough guy, huh. Fine.")); leave("refused; they backed off", false); }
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
            if (!old()) v += .4f * (city.events.stickup.need(m) - .5f) + .3f * (dark.social.Temperament.of(m).fight - .5f);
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
            m.hostileToPlayer = false; g.ai.calm(m); m.fightTarget = 0; m.sheathed = true; if (demanded > 0) record();
            pickFlee();
            away(true);
        }
        void leave(String why, boolean run) {
            outcome = why;
            phase("leave", g.time); if (demanded > 0 && !helping) record();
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
            if (old()) { m.postX = m.dutyX = m.homeX = m.x; m.postZ = m.dutyZ = m.homeZ = m.z; m.postY = m.y; }   // everybody else has got a home to go to
            m.knowsPlayer = true;
            if (helping && took > 0) city.relations.nudge(m.id, city.me, .4f, "gave them money when they'd come to rob them");
            else city.relations.nudge(m.id, city.me, took > 0 ? 0.05f : -0.2f, took > 0 ? "robbed them" : "a mugging that went wrong");
        }
        /** David, your book goes first, mine's the spare. Once the gun's out nobody opens a book. */
        private String book(String topic, String mine) { String s = city.banter.line(topic, m, g.player, true); return s == null ? mine : s; }
        void say(String line) { g.ai.say(m, line); }
        String pick(String... lines) { return lines[(int) Math.floorMod(id + salt++, lines.length)]; }

        @Override public Map<String, Object> save() {
            var s = super.save();
            s.put("npc", m.id); s.put("demanded", demanded); s.put("took", took); s.put("recorded", recorded);
            return s;
        }
    }
}
