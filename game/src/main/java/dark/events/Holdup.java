package dark.events;

import dark.City;
import dark.klasp.Social;
import java.util.*;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Duty;
import rpg.ai.Npc;

/**
 * The player's side of a robbery: a gun on a resident, KLASP's Rob. What the resident does is theirs: their temperament
 * (read from their trait, the same one every KLASP answer uses), whether they carry a weapon of their own, how close the
 * gun is, how hurt the player looks, whether help is in sight. They hand it over - a hand to the pocket, the notes held
 * out, the player's hand meeting them - and then get away; or they run; or they fight.
 *
 * <p>Either way it is a robbery on the books (the victim is a witness who will report it, and so is anyone watching),
 * and the victim remembers.
 */
public final class Holdup {
    public static final String KIND = "holdup";
    public enum Answer { COMPLY, FLEE, FIGHT }
    final Rpg g; final City city;
    /** When each resident was last robbed (world minutes): they have nothing left to give for a while. */
    final Map<Long, Double> robbedAt = new HashMap<>();
    public final Map<Answer, Integer> answers = new EnumMap<>(Answer.class);
    public String last = "";

    Holdup(Rpg g, City city) { this.g = g; this.city = city; }

    /** Why the player cannot rob this person now (null: they can). */
    public String why(Npc n) {
        if (n.watch()) return null;   // (not offered on the police at all)
        if (city.events.of(n) != null) return "Not now.";
        if (n.distTo(g.player) > 5) return "Get closer.";
        Double at = robbedAt.get(n.id);
        if (at != null && g.state.minutes - at < 120) return "They've already given you everything.";
        if (n.fightTarget == g.player.id) return "They're fighting you.";
        return null;
    }

    /** Forgets that someone was robbed (a scenario starting over). */
    public void forget(Npc n) { robbedAt.remove(n.id); }

    /** The odds of each answer for this person now: comply, flee, fight (they sum to 1). */
    public float[] odds(Npc n) {
        float comply, flee, fight;
        switch (Social.temper(n)) {
            case TIMID -> { comply = 0.75f; flee = 0.25f; fight = 0; }
            case WARM -> { comply = 0.65f; flee = 0.30f; fight = 0.05f; }
            case CALM -> { comply = 0.80f; flee = 0.15f; fight = 0.05f; }
            case HOTHEADED -> { comply = 0.30f; flee = 0.25f; fight = 0.45f; }
            case OFFICIAL -> { comply = 0.35f; flee = 0.45f; fight = 0.20f; }
            default -> { comply = 0.55f; flee = 0.35f; fight = 0.10f; }
        }
        // a weapon of their own, a fighter's trade
        boolean armed = false;
        for (var s : n.inv.stacks()) if (dark.item.CityItems.firearm(s.def)) armed = true;
        if (n.main() != null && dark.item.CityItems.firearm(n.main())) armed = true;
        if (armed) fight += 0.25f;
        if (n.combatant()) fight += 0.2f;
        // a gun at arm's length is obeyed; one across the street is run from
        float d = n.distTo(g.player);
        if (d > 3.5f) { flee += 0.25f; comply -= 0.15f; }
        else if (d < 2) { comply += 0.1f; }
        // the robber looks beaten up: worth a try
        if (g.player.hp < g.player.maxHp() * 0.5f) fight += 0.1f;
        // help in sight: run to it
        if (Robbery.officerNear(g, n, 35) != null) { flee += 0.3f; comply -= 0.2f; }
        comply = Math.max(0, comply); flee = Math.max(0, flee); fight = Math.max(0, fight);
        float t = comply + flee + fight;
        return new float[]{comply / t, flee / t, fight / t};
    }
    public Answer answer(Npc n, long seed) {
        float[] o = odds(n);
        double r = g.roll(seed, n.id ^ 0x40B);
        return r < o[0] ? Answer.COMPLY : r < o[0] + o[1] ? Answer.FLEE : Answer.FIGHT;
    }

    /** KLASP's Rob, pressed: the answer is decided now and played out by the run. */
    public Run rob(Npc n) {
        long id = g.state.newEntityId();
        Run r = new Run(n, id, answer(n, id));
        answers.merge(r.answer, 1, Integer::sum);
        robbedAt.put(n.id, g.state.minutes);
        city.relations.nudge(n.id, city.me, -0.6f, "robbed at gunpoint");
        n.knowsPlayer = true;
        city.events.add(r);
        r.begin();
        last = n.name + " -> " + r.answer;
        return r;
    }

    Run resume(Map<String, Object> m) {
        // a hold-up is over in seconds: on a reload the victim simply gets away
        if (g.actor(((Number) m.getOrDefault("npc", 0)).longValue()) instanceof Npc n && n.alive) { n.duty = null; g.ai.scare(n, g.player); }
        return null;
    }

    public final class Run extends Events.Run {
        final Npc v;
        public final Answer answer;
        long took = -1;
        boolean offered;
        Run(Npc v, long id, Answer answer) { super(KIND, id, false, g.time); this.v = v; this.answer = answer; }
        @Override public long npc() { return v.id; }
        @Override public boolean involves(Npc n) { return n == v; }
        @Override public List<dark.klasp.Klasp.Action> actions(Npc n) { return List.of(); }
        @Override public String detail() { return v.name + " " + answer.name().toLowerCase() + (took > 0 ? ", $" + took : ""); }
        public long took() { return Math.max(0, took); }

        void begin() {
            v.fearOf = 0; v.hunt = null;
            switch (answer) {
                case COMPLY -> {
                    // frozen where they stand, facing the gun
                    v.duty = new Duty(Duty.Kind.EVENT, id, v.x, v.z, Float.NaN, false, g.time + 10, "handing over their cash at gunpoint");
                    v.duty.target = g.player.id;
                    v.nextThink = 0;
                    say(pick("Okay, okay! Don't shoot!", "Take it - just take it!", "Alright! Here, here!"));
                    phase("pocket", g.time);
                    Robbery.pocket(g, v);
                }
                case FLEE -> {
                    say(pick("No way!", "Help! Somebody help!", "Get away from me!"));
                    runOff();
                    Robbery.offence(g, g.player, v, 0);
                    end("ran");
                }
                case FIGHT -> {
                    say(pick("You picked the wrong person.", "Not today.", "Big mistake."));
                    g.ai.provoked(v, g.player);
                    v.hostileToPlayer = true;
                    Robbery.offence(g, g.player, v, 0);
                    end("fought back");
                }
            }
        }
        @Override public void update(float dt) {
            if (!v.alive || g.law.inCustody(v)) { end("interrupted"); return; }
            double t = g.time - phaseAt;
            Robbery.face(v, g.player);
            // the gun put away or the robber gone off before the money changes hands: they run
            if (took < 0 && (v.distTo(g.player) > 6 || city.loadout.drawn() == null)) { say("..."); runOff(); end("got away before handing it over"); return; }
            if (!offered && t >= Robbery.OFFER) { offered = true; Robbery.offer(g, v, g.player); }
            if (took < 0 && t >= Robbery.MEET) {
                took = Robbery.pass(city, v, g.player, "taken at gunpoint");
                if (took > 0) city.notices.post("You took $" + took + " from " + city.klasp.nameOf(v) + ".");
                else { say("That's all - I don't have any cash!"); city.notices.post("They had no cash on them."); }
                Robbery.offence(g, g.player, v, took);
            }
            if (t >= Robbery.DONE) { runOff(); end(took > 0 ? "handed it over" : "had nothing"); }
        }
        void runOff() {
            if (v.duty != null && v.duty.kind == Duty.Kind.EVENT) v.duty = null;
            v.fearOf = g.player.id; v.fearX = g.player.x; v.fearZ = g.player.z; v.fearSeenAt = g.time; v.hideSet = false; v.nextThink = 0;
            if (v.combatant()) {
                // the street's own do not hide: they walk briskly away and keep their distance
                float dx = v.x - g.player.x, dz = v.z - g.player.z, d = (float) Math.max(0.1, Math.hypot(dx, dz));
                v.duty = new Duty(Duty.Kind.EVENT, id, v.x + dx / d * 30, v.z + dz / d * 30, Float.NaN, true, g.time + 30, "getting away from a robber");
            }
        }
        void say(String line) { g.ai.say(v, line); }
        String pick(String... l) { return l[(int) Math.floorMod(id, l.length)]; }
        @Override public Map<String, Object> save() { var s = super.save(); s.put("npc", v.id); return s; }
    }
}
