package dark.events;

import dark.City;
import dark.social.Temperament;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;
import rpg.render.Faces;

/**
 * Simon: skint, starving, and there goes somebody on their own with a full wallet. Nobody's cast for this. He's broke
 * because the ledger says so, and the money that changes hands is real money.
 */
public final class Stickup {
    public static final String KIND = "stickup";
    /** Broke is broke ($), worth the bother ($), how far he'll follow a wallet (m), and how long the town gets off after one (s). */
    static final long BROKE = 12, WORTH = 15; static final float REACH = 16; static final double BREATHER = 300;
    public enum Answer { PAY, GIVE, REFUSE }

    private final Rpg g; private final City city;
    /** Who's still got whose money, till a copper turns their pockets out: robber, victim, dollars. */
    public final Map<Long, Map<Long, Long>> owed = new LinkedHashMap<>();
    private final Map<Long, Double> thought = new HashMap<>();
    private double nextLook, quietTill;
    public int tried, robbed, given, stopped; public static boolean trace;

    Stickup(Rpg g, City city) { this.g = g; this.city = city; }
    void forget() { thought.clear(); nextLook = quietTill = 0; }

    public long means(Npc n) { return city.money.pocketOf(n.id) + city.money.checkingOf(n.id) + city.money.savingsOf(n.id); }
    private boolean behind(Npc n) { var r = city.households.rents.get(n.id); return r != null && r.owed > 0; }
    private boolean night() { double h = g.state.hourOfDay(); return h >= 20 || h < 5.5; }
    /** Not a penny, a reason, and the sort who'd do it. Most broke people just go hungry. */
    public boolean desperate(Npc n) {
        Temperament t = Temperament.of(n);
        return t.flee < .5f && t != Temperament.DUTIFUL && t.objective != Temperament.Objective.DEFUSE && n.role != Npc.Role.MEDIC && !n.soldier
                && (n.hunger > .5f || behind(n)) && means(n) < BROKE && city.life.quarrels.free(n);
    }
    /** How far gone he is, 0 to 1. */
    float need(Npc n) { return Math.clamp(.1f + .5f * n.hunger + (behind(n) ? .15f : 0) + .25f * Temperament.of(n).fight(n) + (Temperament.of(n) == Temperament.DEFIANT ? .15f : 0) + (night() ? .15f : 0) + .3f * dark.ai.Quarrels.loose(n), 0, 1); }

    /** He says why, if there's a why. */
    String[] wants(Npc m) { return m.hunger > .6f ? new String[]{"Your cash. I haven't eaten. Don't make this hard.", "Give me your money. I'm starving, I'm not playing."} : behind(m) ? new String[]{"Your cash. I'm about to lose my place.", "I owe rent. Empty your pockets."} : new String[]{"Your cash. Now.", "Empty your pockets."}; }
    boolean needy(Npc n) { return n.hunger > .5f || behind(n); }
    /** Somebody just got robbed round here, him or the player. Town gets a rest. */
    boolean quiet() { return g.time >= quietTill && city.events.active(KIND) == null; }
    void rest() { quietTill = g.time + BREATHER; }
    /** On their own: nobody else who'd see it, bar one after dark. */
    int eyes(Actor v, Npc m) {
        int k = 0; for (Npc o : g.npcs) if (o != v && o != m && o.alive && o.loaded && !o.asleep() && o.distTo(v) < 14 && g.vox.sight(o.x, o.eyeY(), o.z, v.x, v.eyeY(), v.z)) k++;
        if (v != g.player && !g.notarget() && g.player.alive && g.player.distTo(v) < 9) k++;
        return k;
    }
    private boolean mark(Npc m, Npc v) {
        return v != m && v.loaded && v.alive && v.distTo(m) < REACH && Math.abs(v.y - m.y) < 1 && !v.watch() && !v.soldier && !v.combatant() && v.role != Npc.Role.MEDIC && city.roles.crew(v.id) == null
                && city.life.quarrels.free(v) && city.money.pocketOf(v.id) >= WORTH && city.relations.of(m.id, v.id) < .2f && (m.routine == null || v.routine == null || m.routine.home == null || !m.routine.home.equals(v.routine.home))
                && g.vox.skyLight((int) Math.floor(v.x), (int) Math.floor(v.eyeY()), (int) Math.floor(v.z)) > .5f && g.ai.canSee(m, v);
    }
    public void look() {
        if (g.time < nextLook) return; nextLook = g.time + 2;
        if (g.time < quietTill || city.events.active(KIND) != null || city.events.active(Mugging.KIND) != null) return;
        for (Npc m : g.npcs) {
            if (!m.loaded || !m.alive || m.hunger <= .5f && !behind(m) || g.time - thought.getOrDefault(m.id, -999.0) < 25 || !desperate(m)) continue;
            Npc best = null; float near = REACH; for (Npc v : g.npcs) if (v.loaded && v.distTo(m) < near && mark(m, v)) { near = v.distTo(m); best = v; }
            if (best == null) continue;
            thought.put(m.id, g.time);
            if (eyes(best, m) > (night() ? 1 : 0) || Robbery.officerNear(g, best, 35) != null || Robbery.officerNear(g, m, 35) != null) continue;
            float n = need(m); if (g.roll(m.id * 61 + best.id, (long) g.time) > n * n) continue;   // he talks himself out of it most days
            start(m, best); return;
        }
        if (thought.size() > 500) thought.values().removeIf(at -> g.time - at > 60);
    }
    public Run start(Npc m, Npc v) {
        Run r = new Run(m, v); tried++; quietTill = g.time + BREATHER; city.events.add(r);
        for (Npc n : List.of(m, v)) city.life.scenarios.interrupt(n);
        r.follow(); if (trace) System.out.printf(Locale.ROOT, "      (stickup) %.1f %s (%s, $%d to their name, hunger %.2f%s, need %.2f) goes after %s (%s, $%d on them), %.1f m, %d about%n", g.time, m.name, Temperament.of(m), means(m), m.hunger, behind(m) ? ", behind on rent" : "", need(m), v.name, Temperament.of(v), city.money.pocketOf(v.id), m.distTo(v), eyes(v, m));
        return r;
    }

    /** He's in cuffs: it goes back to whoever it came from, as much of it as he hasn't eaten. */
    long restitution(Npc s) {
        var o = owed.remove(s.id); if (o == null) return 0; long back = 0;
        for (var e : o.entrySet()) {
            long got = city.money.hand(s.id, e.getKey(), e.getValue(), "returned by the police (restitution)", city.ledger.newEvent()); back += got;
            // he's in cuffs and the cash is back in their pocket. You can come out from behind the bin now
            if (got > 0 && g.actor(e.getKey()) instanceof Npc v && v.fearOf == s.id) { g.ai.calm(v); v.hideSet = false; if (v.loaded && v.speech == null) g.ai.say(v, v.id % 2 == 0 ? "Is that... is that all of it?" : "You got him? You actually got him?"); }
        }
        return back;
    }
    List<Object> save() { List<Object> l = new ArrayList<>(); owed.forEach((m, o) -> o.forEach((v, d) -> l.add(List.of(m, v, d)))); return l; }
    public void load(Object o) { owed.clear(); forget(); if (o instanceof List<?> l) for (Object e : l) if (e instanceof List<?> t && t.size() == 3) owed.computeIfAbsent(((Number) t.get(0)).longValue(), k -> new LinkedHashMap<>()).put(((Number) t.get(1)).longValue(), ((Number) t.get(2)).longValue()); }

    /** How much of a hero somebody is about this one: who they are, and who's getting robbed. Over .5 they go. */
    float nerve(Npc o, Actor v, long salt) { Temperament t = Temperament.of(o); return t.fight(o) + (t.objective == Temperament.Objective.DEFEND ? .35f : t.objective == Temperament.Objective.CONFRONT ? .2f : 0) + .8f * city.relations.of(o.id, v == g.player ? city.me : v.id) - .6f * t.flee(o) + .2f * (float) g.roll(o.id, salt); }
    /** Whoever'd step in between these two, when one of 'em's you. Null: everybody's got a bus to catch. */
    Npc steps(Actor v, Actor robber, long salt, float bar) {
        Npc best = null; for (Npc o : g.npcs) { if (o == v || o == robber || !o.loaded || !o.alive || o.watch() || o.soldier || o.distTo(v) > 16 || !city.life.quarrels.free(o) || !g.ai.canSee(o, robber) && !g.vox.sight(o.x, o.eyeY(), o.z, robber.x, robber.eyeY(), robber.z)) continue; float w = nerve(o, v, salt); if (w > bar) { bar = w; best = o; } }
        return best;
    }

    public final class Run extends Events.Run {
        public final Npc m, v; public Answer answer; public Npc hero; public long took; boolean booked; private final Robbery.Stage stage;
        Run(Npc m, Npc v) { super(KIND, g.state.newEntityId(), false, g.time); this.m = m; this.v = v; stage = new Robbery.Stage(g, city, m, v); phase = "follow"; }
        @Override public long npc() { return m.id; }
        @Override public boolean involves(Npc n) { return n == m || n == v || n == hero; }
        @Override public boolean threatens(Actor a) { return a == m && (phase.equals("demand") || phase.equals("pay") || phase.equals("fight")); }
        @Override public String detail() { return m.name + " on " + v.name + (took > 0 ? ", $" + took : ""); }

        private void duty(Npc n, float x, float z, boolean run, float within, long target, String why) {
            if (n.duty != null && n.duty.incident == id && n.duty.run == run && n.duty.why.equals(why)) { if (Math.hypot(n.duty.x - x, n.duty.z - z) > .4) { n.duty.x = x; n.duty.z = z; n.duty.arrivedAt = -1; } return; }
            n.duty = new Duty(Duty.Kind.EVENT, id, x, z, Float.NaN, run, g.time + 90, why); n.duty.within = within; n.duty.target = target; n.legs = null; n.hasGoalPos = false; n.nextThink = 0;
        }
        private void to(Npc n, Actor o, float gap, boolean run, String why) { float dx = n.x - o.x, dz = n.z - o.z, d = Math.max(.1f, (float) Math.hypot(dx, dz)); duty(n, o.x + dx / d * gap, o.z + dz / d * gap, run, .5f, o.id, why); }
        void follow() { to(m, v, 1.25f, m.distTo(v) > 6, "after somebody's wallet"); }
        private boolean out(Npc n) { return !n.alive || !n.loaded || n.ragdoll != 0 || n.restraint != 0 || g.law.inCustody(n) || city.consciousness.unconscious(n); }
        private void drop(Npc n) { if (n != null && n.duty != null && n.duty.incident == id && n.duty.kind == Duty.Kind.EVENT) { n.duty = null; n.nextThink = 0; } if (n != null) n.handsUpUntil = Math.min(n.handsUpUntil, g.time); }
        @Override protected void end(String how) {
            if (done) return; super.end(how); stage.straight(); drop(m); drop(v); drop(hero); if (answer == Answer.REFUSE && v.fearOf == m.id) g.ai.calm(v);
            if (trace) System.out.printf(Locale.ROOT, "      (stickup) %.1f over: %s, $%d, %s thinks %.2f of %s%n", g.time, how, took, v.name, city.relations.of(v.id, m.id), m.name);
        }

        @Override public void update(float dt) {
            if (out(m)) { if (phase.equals("fight") && !out(v)) say(v, "Is it over? Is that it?"); end("robber down"); return; }
            double t = g.time - phaseAt; boolean before = phase.equals("follow"); if (!before) stage.bodies(phase.equals("demand") || phase.equals("pay"), answer != Answer.REFUSE, dt);
            if (out(v) && !phase.equals("away")) { away("left them on the ground"); return; }
            if (before) {
                if (v.fearOf != 0 || v.fightTarget != 0 || m.fightTarget != 0 || m.fearOf != 0) { end("something came up"); return; }
                if (Robbery.officerNear(g, m, 24) != null) { end("a cop came by"); return; }
                if (t > 40 || m.distTo(v) > 26) { end("lost them"); return; }
                follow(); if (m.distTo(v) < 1.9f) { if (eyes(v, m) > (night() ? 2 : 1)) { end("too many people about"); return; } demand(); }
                return;
            }
            // hit, or there's a gun on him: this just stopped being easy money
            if (!phase.equals("away") && !phase.equals("fight") && g.time - m.cs.lastHurt < .5 && m.cs.lastHurt > phaseAt) { Actor by = g.actor(m.cs.lastAttacker); if (by == g.player) { city.relations.nudge(v.id, by.id, .4f, "stepped in when they were being robbed"); say(v, "Thank you! Oh God, thank you!"); } if (by != null) fight(by); return; }
            if (!phase.equals("away") && Robbery.officerNear(g, m, 22) != null) { say(m, "Shit. Cops."); book(); away("saw a cop"); return; }
            switch (phase) {
                case "demand" -> {
                    hold(); if (t > .9) stage.shifty(); if (t < 1.5) return;
                    if (answer == null) { answer(); return; }
                    if (hero != null && step()) return;
                    if (t < 3.2) return;
                    // hands talk while the mouth does, and that beats the reach. He says it, then he digs for it
                    if (answer != Answer.REFUSE && v.speech != null && g.time < v.speechUntil && t < 8) return;
                    if (answer == Answer.REFUSE) {
                        book(); if (g.roll(m.id, id) < need(m) * .8f) { say(m, "Then I'll take it!", "Wrong answer."); fight(v); }
                        else { say(m, "Forget it. Forget it!", "I'm not doing this. Just go."); away("lost his nerve"); g.ai.calm(v); duty(v, v.x, v.z, false, .9f, m.id, "seeing them off"); }   // she won. She doesn't go and hide in a bush
                    } else { phase("pay", g.time); Robbery.pocket(g, v); }
                }
                case "pay" -> {
                    hold(); if (hero != null && step()) return;
                    boolean skint = took == 0 && city.money.pocketOf(v.id) <= 0;
                    if (stage.across(t, skint, answer == Answer.PAY)) { if (!skint) hand(); }   // hands stay down after. He's been paid, he's not collecting armpits
                    if (t < stage.over(took > 0 && answer == Answer.PAY)) return;
                    if (answer == Answer.GIVE) { say(m, "I'm sorry. I was hungry. I'm sorry.", "I... thanks. I shouldn't have done that."); m.reply = Npc.Reply.NOD; m.replyAt = g.time; end("given a hand instead"); return; }
                    say(m, took > 0 ? new String[]{"Don't follow me.", "Stay there. Don't move."} : new String[]{"That's it? That's all you've got?"}); away(took > 0 ? "robbed" : "nothing on them");
                }
                case "fight" -> {
                    if (t < 1) return;
                    if (m.hp < .45f * m.maxHp()) { g.ai.calm(m); say(m, "Alright! Alright, I'm going!"); stopped++; away("beaten off"); return; }
                    if (m.fightTarget == 0 || t > 25) away("broke it off");
                }
                case "away" -> { if (t > 14 || m.duty == null || m.distTo(v) > 34) end(outcome == null ? "got away" : outcome); }
                default -> { }
            }
        }
        private void hold() {
            duty(m, m.x, m.z, false, .9f, v.id, "robbing somebody"); duty(v, v.x, v.z, false, .9f, m.id, "being robbed");
            if (phase.equals("demand") && answer != Answer.REFUSE) v.handsUpUntil = g.time + .25;
            stage.closeIn((float) g.lastDt);
        }
        private void demand() {
            phase("demand", g.time); g.law.started(m, v); m.duty = null; v.duty = null; hold(); city.life.motives.feel(v, m.id, dark.ai.Motives.Impact.MEDIUM_HIGH, 1, 1);
            // he says why, because it's true. The hungry ones are hungry and the ones who owe rent owe rent
            say(m, wants(m));
            for (Npc o : g.npcs) if (o != m && o != v && o.loaded && heard(o)) { o.lookAt = m.id; o.lookUntil = g.time + 3; }
            m.reply = Npc.Reply.POINT; m.replyAt = g.time;
            Faces.react(g, m, Faces.Mood.ANGRY, 6); Faces.startle(g, v, Faces.Mood.AFRAID, 6); g.state.commit("StickupStarted", m.id, v.id, rpg.world.Places.jurisdiction(v.x, v.z), id, m.name + " holds up " + v.name);
        }
        /** Somebody yelling for money this close turns your head, whichever way you were walking. */
        private boolean heard(Npc o) { return o.distTo(v) < 11 && g.vox.sight(o.x, o.eyeY(), o.z, m.x, m.eyeY(), m.z); }
        private void answer() {
            Temperament t = Temperament.of(v); boolean hard = t.fight(v) >= .45f || t == Temperament.DEFIANT;
            answer = hard && city.life.motives.fear(v) < .75f ? Answer.REFUSE : t.objective == Temperament.Objective.DEFUSE && (m.hunger > .5f || behind(m)) ? Answer.GIVE : Answer.PAY;
            say(v, switch (answer) { case REFUSE -> new String[]{"No. Get out of my way.", "You picked the wrong one."}; case GIVE -> new String[]{"Hey. Hey, easy. You need money? Here.", "Okay. Put your hands down. I'll help you out."}; default -> new String[]{"Okay! Okay. Take it. Take it.", "Please don't hurt me. It's all I've got."}; });
            bystanders(); if (trace) System.out.printf(Locale.ROOT, "      (stickup) %.1f %s (%s): %s, %s%n", g.time, v.name, t, answer, hero == null ? "nobody steps in" : hero.name + " (" + Temperament.of(hero) + ") steps in");
        }
        /** Everybody who can see it does what they'd do: one wades in, the scared leave, the law hears about it from the rest. */
        private void bystanders() {
            float most = .5f;   // same sums as nerve() down the bottom
            for (Npc o : g.npcs) {
                if (o == m || o == v || !o.loaded || o.distTo(v) > 16 || !city.life.quarrels.free(o) || !g.ai.canSee(o, m) && !heard(o)) continue;
                Temperament t = Temperament.of(o); float bond = city.relations.of(o.id, v.id), w = t.fight(o) + (t.objective == Temperament.Objective.DEFEND ? .35f : t.objective == Temperament.Objective.CONFRONT ? .2f : 0) + .8f * bond - .6f * t.flee(o) + .2f * (float) g.roll(o.id, id);
                if (w > most) { most = w; hero = o; } else if (t.flee >= .5f) { g.ai.scare(o, m); if (o.speech == null) say(o, "They're robbing somebody!", "Oh God. Go, go."); }
            }
            if (hero != null) { city.life.onlookers.leave(hero); city.life.scenarios.interrupt(hero); String n = city.knownName(hero, v.id); say(hero, n != null && city.relations.of(hero.id, v.id) >= .3f ? "Get away from " + n.split(" ")[0] + "!" : "Hey! Leave them alone!", "Back off! Let them go!"); Faces.react(g, hero, Faces.Mood.ANGRY, 6); }
        }
        /** The one who couldn't walk past. True: he's there, and it's gone another way. */
        private boolean step() {
            if (out(hero)) { hero = null; return false; }
            to(hero, m, 1.3f, true, "stopping a robbery"); if (hero.distTo(m) > 2.2f) return false;
            stopped++; book(); city.relations.nudge(v.id, hero.id, .4f, "stepped in when they were being robbed"); city.relations.nudge(m.id, hero.id, -.3f, "got in the way");
            if (g.roll(m.id * 3, id) < need(m) * .5f) { say(m, "Mind your own business!"); Npc h = hero; drop(h); fight(h); g.ai.provoked(h, m); }
            else { say(m, "Alright! I'm going!", "Forget it, I'm gone!"); if (took == 0) say(v, "Thank you. Oh God, thank you.", "I thought that was it. Thank you."); away("chased off"); }
            return true;
        }
        private void book() { if (booked) return; booked = true; Robbery.offence(g, m, v, took); city.relations.nudge(v.id, m.id, -.6f, took > 0 ? "robbed them in the street" : "tried to rob them"); if (answer != Answer.REFUSE) city.life.motives.rattle(v); city.life.drives.badPlace(v, v.x, v.z); }
        private void hand() {
            long has = city.money.pocketOf(v.id);
            if (answer == Answer.GIVE) {
                took = city.money.hand(v.id, m.id, Math.clamp(has / 4, 5, 20), "gave it to somebody who was hungry", city.ledger.newEvent()); given++;
                city.relations.nudge(m.id, v.id, .4f, "gave them money when they'd come to rob them"); city.relations.nudge(v.id, m.id, -.05f, "tried it on, then said sorry"); return;
            }
            took = Robbery.pass(city, v, m, "robbed in the street"); if (took > 0) { robbed++; owed.computeIfAbsent(m.id, k -> new LinkedHashMap<>()).merge(v.id, took, Long::sum); } book();
        }
        private void fight(Actor who) {
            phase("fight", g.time); drop(m); drop(v); book(); g.ai.provoked(m, who);
            if (who == v) { Temperament t = Temperament.of(v); if (t.fight(v) >= .3f || t == Temperament.DEFIANT) g.ai.provoked(v, m); else g.ai.scare(v, m); } else g.ai.scare(v, m);
        }
        private void away(String how) {
            outcome = how; phase("away", g.time); drop(v); drop(hero); m.duty = null; m.fightTarget = 0; g.ai.calm(m); double from = Math.atan2(m.z - v.z, m.x - v.x);
            for (int k = 0; k < 13; k++) {
                double a = from + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.PI / 8; float x = m.x + (float) Math.cos(a) * 34, z = m.z + (float) Math.sin(a) * 34;
                if (!dark.world.DevCity.inCity(x, z) || !g.vox.navigation.validPoint(x, m.y, z, d -> !d.locked)) continue;
                duty(m, x, z, true, 1.5f, 0, "getting away with it"); break;
            }
            if (took > 0 && answer == Answer.PAY && !out(v)) { say(v, (m.look.female ? "She" : "He") + " took everything I had on me.", "Somebody! I've just been robbed!"); v.wantYaw = (float) Math.atan2(v.x - m.x, v.z - m.z); }
        }
        private void say(Npc n, String... lines) { String l = g.ai.fresh(n, lines); if (l != null) g.ai.reply(n, l); }
    }
}
