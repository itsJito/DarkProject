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
    /**
     * What a robbed resident does. The three broad answers (hand it over, get away, fight) are split by who they are: the
     * soft ones fall apart and hand it over in tears, the level-headed run and get the police on the phone, and anyone
     * carrying pulls their own piece instead of swinging at a gun.
     */
    public enum Answer { COMPLY, BREAKDOWN, FLEE, CALL, FIGHT, DRAW }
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
        // a weapon of their own, a fighter's trade
        boolean armed = false;
        for (var s : n.inv.stacks()) if (dark.item.CityItems.firearm(s.def)) armed = true;
        if (n.main() != null && dark.item.CityItems.firearm(n.main())) armed = true;
        float[] o = response(Social.temper(n),n.distTo(g.player),armed,n.combatant(),
                g.player.hp < g.player.maxHp()*.5f,Robbery.officerNear(g,n,35)!=null,
                n.hp/Math.max(1,n.maxHp()));
        // their own temperament leans it further: the runners run, the fighters fight (a lean, not a verdict)
        var tp = dark.social.Temperament.of(n);
        o[1] = Math.max(0, o[1] + .25f * (tp.flee(n) - .35f));
        o[2] = Math.max(0, o[2] + .25f * (tp.fight(n) - .10f));
        float sum = o[0] + o[1] + o[2];
        return new float[]{o[0] / sum, o[1] / sum, o[2] / sum};
    }

    static float[] response(Social.Temper temper,float distance,boolean armed,boolean combatant,
                            boolean robberHurt,boolean help,float health) {
        float comply, flee, fight;
        switch (temper) {
            case TIMID -> { comply = 0.75f; flee = 0.25f; fight = 0; }
            case WARM -> { comply = 0.65f; flee = 0.30f; fight = 0.05f; }
            case CALM -> { comply = 0.80f; flee = 0.15f; fight = 0.05f; }
            case HOTHEADED -> { comply = 0.30f; flee = 0.25f; fight = 0.45f; }
            case OFFICIAL -> { comply = 0.35f; flee = 0.45f; fight = 0.20f; }
            default -> { comply = 0.55f; flee = 0.35f; fight = 0.10f; }
        }
        if (armed) fight += .25f;
        if (combatant) fight += .2f;
        // Distance changes the chance of escape continuously, even at the edge of reach.
        float space = Math.max(0,Math.min(1,(distance-2)/3));
        comply += .1f*Math.max(0,Math.min(1,2-distance)) - .15f*space;
        flee += .25f*space;
        if (robberHurt) fight += .1f;
        if (help) { flee += .3f; comply -= .2f; }
        // An injured resident is less willing to fight and less able to run.
        float injury=Math.max(0,Math.min(1,(.75f-health)*2));
        comply+=injury*(fight*.75f+flee*.4f);
        fight*=1-.75f*injury;
        flee*=1-.4f*injury;
        comply = Math.max(0, comply); flee = Math.max(0, flee); fight = Math.max(0, fight);
        float t = comply + flee + fight;
        return new float[]{comply / t, flee / t, fight / t};
    }
    public Answer answer(Npc n, long seed) {
        float[] o = odds(n);
        double r = g.roll(seed, n.id ^ 0x40B);
        Answer base = r < o[0] ? Answer.COMPLY : r < o[0] + o[1] ? Answer.FLEE : Answer.FIGHT;
        Answer a = split(base, Social.temper(n), firearm(n) != null, n.hp / Math.max(1, n.maxHp()), Robbery.officerNear(g, n, 35) != null, g.roll(seed, n.id ^ 0x5A1));
        return a == Answer.CALL && city.roles.tight(n.id) ? Answer.FLEE : a;
    }
    /** The broad answer, made theirs: tears or a calm hand-over, a run or a run and a phone call, fists or a gun. */
    static Answer split(Answer base, Social.Temper temper, boolean armed, float health, boolean help, double r) {
        return switch (base) {
            case COMPLY -> {
                float cry = switch (temper) { case TIMID -> .45f; case WARM -> .30f; case RESERVED -> .20f; case HOTHEADED -> .02f; default -> .06f; };
                cry += .25f * Math.max(0, Math.min(1, (.75f - health) * 2));   // hurt and frightened: it all comes out
                yield r < cry ? Answer.BREAKDOWN : Answer.COMPLY;
            }
            case FLEE -> {
                // with an officer in sight they just run to them; otherwise the cool heads ring it in once they're clear
                float call = help ? 0 : switch (temper) { case OFFICIAL -> .60f; case CALM -> .50f; case RESERVED -> .35f; case WARM -> .30f; case HOTHEADED -> .20f; default -> .15f; };
                yield r < call ? Answer.CALL : Answer.FLEE;
            }
            case FIGHT -> armed && r < .85f ? Answer.DRAW : Answer.FIGHT;
            default -> base;
        };
    }
    /** A firearm this resident carries, in hand or packed (null: none). */
    static rpg.item.ItemStack firearm(Npc n) {
        var h = n.eq.get(rpg.item.ItemDef.Slot.MAIN);
        if (h != null && dark.item.CityItems.firearm(h.def)) return h;
        for (var s : n.inv.stacks()) if (s != null && dark.item.CityItems.firearm(s.def)) return s;
        return null;
    }

    // ------------------------------------------------------------------ a gun on them before anything is said
    /** How long someone stands frozen under a gun with nothing said before they decide for themselves (s). */
    static final double FREEZE = 7;
    private final Map<Long, double[]> frozen = new HashMap<>();   // id -> {since, last aimed at}
    /** Whether a resident is frozen under the player's gun right now. */
    public boolean frozen(Npc n) { double[] f = frozen.get(n.id); return f != null && g.time - f[1] < 1; }
    /**
     * The player's gun is on them: they stop dead, flinch and face it, and wait to be told what this is (Threaten, Rob,
     * Dismiss). Held there too long with nothing said, they make their own call.
     */
    public void aimed(Npc n) {
        if (n.watch() || n.soldier || !n.alive || n.combatant() && n.fightTarget != 0 || city.events.of(n) != null || n.fightTarget == g.player.id || g.law.inCustody(n)) return;
        double[] f = frozen.get(n.id);
        if (f == null || g.time - f[1] > 1) {
            f = new double[]{g.time, g.time};
            frozen.put(n.id, f);
            g.ai.say(n, pickFor(n, "Whoa - whoa, easy!", "Wait - what do you want?", "Don't - don't shoot!", "Okay... okay. I'm not moving."));
        }
        f[1] = g.time;
        n.hunt = null; n.fearOf = 0;
        if (n.duty == null || n.duty.kind != Duty.Kind.EVENT || !"frozen at gunpoint".equals(n.duty.why)) {
            n.duty = new Duty(Duty.Kind.EVENT, -n.id, n.x, n.z, Float.NaN, false, g.time + 0.8, "frozen at gunpoint");
            n.duty.target = g.player.id; n.nextThink = 0;
        } else n.duty.until = g.time + 0.8;
        g.interact.cancel(n, "held at gunpoint");   // the sandwich can wait
        Robbery.face(n, g.player);
        n.startleAt = g.time; n.startleK = .2f;
        n.handsUpUntil = g.time + 0.3;
        if (g.time - f[0] > FREEZE) {
            // nobody said a word: they make their own call (the bold go for the gun, the rest get away)
            frozen.remove(n.id);
            n.duty = null;
            Answer a = answer(n, g.state.newEntityId());
            if (a == Answer.FIGHT || a == Answer.DRAW) { arm(n, a); g.ai.provoked(n, g.player); n.hostileToPlayer = true; g.ai.say(n, "You gonna do something with that or what?"); }
            else { g.ai.say(n, "I'm leaving. I'm just... leaving."); g.ai.scare(n, g.player); }
            g.law.crime(g.player, "BRANDISHING", n.id, 0, null, g.state.newRequestId());
        }
    }
    /** The rest of the room, and when each of them cottons on. */
    private final Map<Long, Double> stirring = new HashMap<>();
    private double criedAt = -99;
    /** Somebody's being robbed over there: whoever can see it, or is near enough with nothing in the way, stops talking about the weather. */
    private void stir(Npc victim) {
        for (Npc o : g.npcs) {
            if (o == victim || !o.alive || !o.loaded || o.asleep() || o.watch() || o.soldier || o.combatant() || o.fearOf == g.player.id || city.events.of(o) != null || g.law.inCustody(o)) continue;
            float d = o.distTo(victim);
            if (d > 16 || Math.abs(o.y - victim.y) > 2 || city.consciousness.unconscious(o)) continue;
            boolean near = d < 10 && g.vox.sight(o.x, o.eyeY(), o.z, victim.x, victim.eyeY(), victim.z);
            if (near || g.ai.canSee(o, g.player)) stirring.putIfAbsent(o.id, g.time + .35 + d * .07 + Math.floorMod(o.id * 7, 10) * .08);
        }
    }
    /** One of 'em doesn't get behind something. It's one in a lot of robberies and you never see it coming. */
    private Npc hero; private double heroAt; public int steppedIn;
    private void brave(Npc victim) {
        if (hero != null && g.time - heroAt < 20) return; boolean gun = g.player.main() != null && dark.item.CityItems.firearm(g.player.main());
        hero = city.events.stickup.steps(victim, g.player, victim.id, gun ? .95f : .6f); if (hero == null) return; stirring.remove(hero.id); heroAt = g.time + 1.4 + hero.distTo(victim) * .08; hero.glance(g.time, g.player.x, g.player.z, 1.4f);
    }
    /** Called every frame: anyone the gun has come off of gets away from the player while they can. */
    public void tick() {
        if (hero != null && heroAt > 0 && g.time >= heroAt) {
            Npc h = hero; hero = null; heroAt = 0;
            if (h.alive && h.loaded && h.fearOf == 0 && h.fightTarget == 0 && h.distTo(g.player) < 20 && !g.law.inCustody(h)) { steppedIn++; stirring.remove(h.id); city.life.scenarios.interrupt(h); g.ai.say(h, pickFor(h, "Hey! Get away from them!", "Leave them alone!", "Not today, pal!")); g.ai.provoked(h, g.player); h.hostileToPlayer = true; }
        }
        for (var it = stirring.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (g.time < e.getValue()) continue;
            it.remove();
            if (!(g.actor(e.getKey()) instanceof Npc n) || !n.alive || n.fightTarget != 0 || g.law.inCustody(n)) continue;
            if (n.fearOf == g.player.id) continue;
            n.startleAt = g.time; n.startleK = .3f; g.ai.scare(n, g.player);
            // one of them says it out loud. the rest are too busy getting behind something
            if (g.time - criedAt > 6) { criedAt = g.time; g.ai.say(n, pickFor(n, "Oh God, it's a robbery!", "They've got a gun! Get down!", "This is not happening. This is not happening.", "Everybody get back!")); }
        }
        for (var it = frozen.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (g.time - e.getValue()[1] < 1.2) continue;
            it.remove();
            if (g.actor(e.getKey()) instanceof Npc n && n.alive && city.events.of(n) == null && n.fightTarget != g.player.id) {
                if (n.duty != null && "frozen at gunpoint".equals(n.duty.why)) n.duty = null;
                g.ai.scare(n, g.player);
            }
        }
    }
    /** Dismissed: the gun comes down and they're told to go. They do, fast. */
    public void dismiss(Npc n) {
        frozen.remove(n.id);
        if (n.duty != null && "frozen at gunpoint".equals(n.duty.why)) n.duty = null;
        g.ai.say(n, pickFor(n, "Th-thank you...", "I didn't see anything. I swear.", "I'm going, I'm going."));
        city.relations.nudge(n.id, city.me, -0.15f, "had a gun pointed at them");
        g.ai.scare(n, g.player);
    }
    /** Their own gun out and on the player. */
    void arm(Npc n, Answer a) {
        if (a != Answer.DRAW) return;
        var gun = firearm(n);
        if (gun == null) return;
        if (n.eq.get(rpg.item.ItemDef.Slot.MAIN) != gun) g.items.equipFirst(n, gun.def, rpg.item.ItemDef.Slot.MAIN, g.state.newRequestId());
        n.sheathed = false; n.armsUsedAt = g.time;
    }
    static String pickFor(Npc n, String... l) { return l[(int) Math.floorMod(n.id, l.length)]; }

    /** KLASP's Rob, pressed: the answer is decided now and played out by the run. */
    public Run rob(Npc n) {
        frozen.remove(n.id);
        if (n.duty != null && "frozen at gunpoint".equals(n.duty.why)) n.duty = null;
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

    /** For checks: a robbery with the answer fixed, so every kind of reaction can be watched through. */
    public Run robAs(Npc n, Answer a) {
        frozen.remove(n.id);
        if (n.duty != null && "frozen at gunpoint".equals(n.duty.why)) n.duty = null;
        Run r = new Run(n, g.state.newEntityId(), a);
        answers.merge(a, 1, Integer::sum);
        robbedAt.put(n.id, g.state.minutes);
        city.events.add(r);
        r.begin();
        return r;
    }

    Run resume(Map<String, Object> m) {
        // a hold-up is over in seconds: on a reload the victim simply gets away
        if (g.actor(((Number) m.getOrDefault("npc", 0)).longValue()) instanceof Npc n && n.alive) { n.duty = null; g.ai.scare(n, g.player); }
        var shop = m.get("shop") == null ? null : city.stores.get(String.valueOf(m.get("shop")));
        if (shop != null) city.services.putBack(shop, ((Number) m.getOrDefault("held", 0)).longValue());
        return null;
    }

    public final class Run extends Events.Run {
        final Npc v;
        public final Answer answer;
        long took = -1;
        boolean offered, called;
        /** Seconds the hand-over waits while they fall apart first. */
        double delay;
        /** Robbing somebody at work gets the shop's money, not their bus fare: whose till it is, and what's come out of it so far. */
        dark.econ.Stores.Store shop; rpg.objects.Furniture till; float[] stand; long held; double beat;
        /** How close the robber has to come for the clerk to reach them over the counter (m). */
        static final float ACROSS = 2.9f;
        Run(Npc v, long id, Answer answer) { super(KIND, id, false, g.time); this.v = v; this.answer = answer; }
        @Override public long npc() { return v.id; }
        @Override public boolean involves(Npc n) { return n == v; }
        @Override public List<dark.klasp.Klasp.Action> actions(Npc n) { return List.of(); }
        @Override public String detail() { return v.name + " " + answer.name().toLowerCase() + (took > 0 ? ", $" + took : ""); }
        public long took() { return Math.max(0, took); }

        void begin() {
            stir(v); brave(v);
            v.fearOf = 0; v.hunt = null;
            g.interact.cancel(v, "robbed");   // nobody finishes their lunch with a gun in their face
            shop = answer == Answer.COMPLY || answer == Answer.BREAKDOWN ? city.services.minding(v) : null;
            if (shop != null) { till = city.services.tillOf(shop.id); stand = city.services.tillStand(till); }
            switch (answer) {
                case COMPLY -> {
                    if (shop != null) { say(pick("Okay! Okay, I'm opening it!", "The register - I'll get it, just don't shoot!", "Alright, alright! It's yours, I'm opening it.")); toTill(); return; }
                    // frozen where they stand, facing the gun
                    v.duty = new Duty(Duty.Kind.EVENT, id, v.x, v.z, Float.NaN, false, g.time + 10, "handing over their cash at gunpoint");
                    v.duty.target = g.player.id;
                    v.nextThink = 0;
                    say(pick("Okay, okay! Don't shoot!", "Take it - just take it!", "Alright! Here, here!"));
                    phase("pocket", g.time);
                    Robbery.pocket(g, v);
                }
                case BREAKDOWN -> {
                    // they fold: hunched over, crying, and the money comes out late with shaking hands
                    delay = 2.6;
                    v.duty = new Duty(Duty.Kind.EVENT, id, v.x, v.z, Float.NaN, false, g.time + 14, "crying, handing over their cash at gunpoint");
                    v.duty.target = g.player.id;
                    v.nextThink = 0;
                    say(pick("Please... please, I've got kids...", "No, no, no... please don't...", "I don't want to die... please..."));
                    phase("crying", g.time);
                }
                case CALL -> {
                    say(pick("Somebody call the police!", "No - get away from me!", "Help!"));
                    runOff();
                    Robbery.offence(g, g.player, v, 0);
                    phase("calling", g.time);
                }
                case DRAW -> {
                    arm(v, Answer.DRAW);
                    say(pick("Two can play that game.", "You sure about this? 'Cause I'm not.", "Back off. Now."));
                    g.ai.provoked(v, g.player);
                    v.hostileToPlayer = true;
                    Robbery.offence(g, g.player, v, 0);
                    end("drew on the robber");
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
            if (!v.alive || g.law.inCustody(v)) { keep(); v.phoneUp = 0; v.phoneEar = false; end("interrupted"); return; }
            if (answer == Answer.CALL) { calling(); return; }
            if (answer == Answer.BREAKDOWN) {
                v.startleAt = g.time; v.startleK = .55f;   // shrunk down into themselves
                if (phase.equals("crying")) v.sobUntil = g.time + 0.3;
                if (phase.equals("crying")) {
                    if (city.loadout.drawn() == null || v.distTo(g.player) > 6) { say("..."); runOff(); end("got away in tears"); return; }
                    if (g.time - phaseAt < delay) return;
                    if (shop != null) { say(pick("Okay... okay, the register, I'll open it...", "I'll get it, I'll get it, please...", "Just... just let me get it open...")); toTill(); return; }
                    say(pick("Here... here, take it...", "It's all I have... please...", "Take it... just go..."));
                    phase("pocket", g.time);
                    Robbery.pocket(g, v);
                    return;
                }
            }
            if (shop != null) { atTill(); return; }
            double t = g.time - phaseAt;
            Robbery.face(v, g.player);
            // the gun put away or the robber gone off before the money changes hands: they run
            if (took < 0 && (v.distTo(g.player) > 6 || city.loadout.drawn() == null)) { say("..."); runOff(); end("got away before handing it over"); return; }
            if (!offered && t >= Robbery.OFFER) { offered = true; Robbery.offer(g, v, g.player); }
            if (took < 0 && t >= Robbery.MEET) {
                took = Robbery.pass(city, v, g.player, "taken at gunpoint");
                if (took > 0) city.notices.post("Took $" + took);
                else { say("That's all - I don't have any cash!"); city.notices.post("No cash"); }
                Robbery.offence(g, g.player, v, took);
            }
            if (t >= Robbery.DONE) { runOff(); end(took > 0 ? "handed it over" : "had nothing"); }
        }
        void toTill() {
            v.duty = new Duty(Duty.Kind.EVENT, id, stand[0], stand[1], Float.NaN, true, g.time + 40, "opening the register at gunpoint"); v.duty.within = .4f;
            v.nextThink = 0; beat = 0;
            phase("to the till", g.time);
        }
        /** Over to the register, drawer out, a bundle at a time, and then held out across the counter. */
        void atTill() {
            double t = g.time - phaseAt;
            // the gun's gone, or they have: it all goes back in and the clerk's off
            if (v.distTo(g.player) > 9 || city.loadout.drawn() == null) { keep(); say(pick("...", "Oh God. Oh my God.", "Are they gone?")); runOff(); end("got away before handing it over"); return; }
            switch (phase) {
                case "to the till" -> {
                    if (Math.hypot(v.x - stand[0], v.z - stand[1]) > .55) {
                        if (t > 9) { shop = null; phase("pocket", g.time); Robbery.pocket(g, v); }   // can't get to it: what's on them, then
                        return;
                    }
                    faceTill();
                    if (beat == 0) { beat = g.time + (answer == Answer.BREAKDOWN ? .9 : .45); return; }
                    if (g.time < beat) return;
                    if (!shop.drawerOpen) city.services.till(v, till, shop, "openTill");
                    beat = g.time + .8;
                    phase("drawer", g.time);
                }
                case "drawer" -> {
                    faceTill();
                    if (g.time < beat) return;
                    long got = city.services.lift(v, till, shop);
                    held += got;
                    if (got > 0) { beat = g.time + (answer == Answer.BREAKDOWN ? .95 : .7); return; }
                    if (held == 0) { say(pick("It's empty! Look - look, there's nothing in it!", "There's nothing in there, I swear!", "That's it, it's empty, I'm not lying!")); shop = null; phase("pocket", g.time); Robbery.pocket(g, v); return; }
                    say(pick("That's all of it - here!", "Here, that's everything! Take it!", "That's the whole drawer. Just take it and go."));
                    v.duty.target = g.player.id;
                    phase("handing", g.time);
                }
                case "handing" -> {
                    Robbery.face(v, g.player);
                    if (!offered) {
                        if (v.distTo(g.player) <= ACROSS) { if (t > .35) { offered = true; beat = g.time; Robbery.offer(g, v, g.player); } }
                        else if (t > 10) { keep(); say("It's right there. I'm not dying for it."); runOff(); end("left it in the drawer"); }
                        else if (t > 4 && v.speech == null) say(pick("Take it! Come on, it's right here!", "What are you waiting for? Take it!", "Here! Here, just take it!"));
                        return;
                    }
                    double h = g.time - beat;
                    if (took < 0 && h >= Robbery.MEET - Robbery.OFFER) {
                        took = city.services.handOver(shop, held); held = 0;
                        city.notices.post(took > 0 ? "Took $" + took : "Pockets full");
                        Robbery.offence(g, g.player, v, took);
                    }
                    if (h >= Robbery.DONE - Robbery.OFFER) { runOff(); end(took > 0 ? "emptied the register" : "had nothing"); }
                }
                default -> { }
            }
        }
        void faceTill() { v.wantYaw = (float) Math.atan2(-(till.x - v.x), -(till.z - v.z)); if (Math.abs(till.z - v.z) > .3f) v.wantYaw = (float) Math.atan2(-(till.x - v.x), 0); }
        void keep() { if (shop != null) city.services.putBack(shop, held); held = 0; }
        /** Clear of the robber, they stop and ring it in, then keep running. */
        void calling() {
            double t = g.time - phaseAt;
            if (!called && t > 3.5 && v.distTo(g.player) > 10) {
                called = true;
                v.duty = new Duty(Duty.Kind.EVENT, id, v.x, v.z, Float.NaN, false, g.time + 6, "calling the police");
                v.phoneUp = 1; v.phoneEar = true;
                v.fearOf = 0;   // stood up on the call, not crouched behind a bin: the run picks back up after
                say(pick("Police? I've just been robbed - they've got a gun!", "Hello? 911? Someone pulled a gun on me!", "I need the police - I was just held up!"));
                for (var m : List.copyOf(v.memories)) {
                    if (!m.kind.equals("ROBBERY") || m.reported) continue;
                    Npc officer = g.ai.lawmanTo(m.jurisdiction, v);
                    if (officer != null) g.law.report(v, m, officer, true);
                    break;
                }
                g.state.commit("RobberyCalledIn", v.id, g.player.id, dark.world.DevCity.CITY, id, v.name + " called the police");
                phase("on the phone", g.time);
                return;
            }
            if (called) { v.phoneUp = 1; v.fearOf = 0; Robbery.face(v, g.player); }
            if (called && t > 5) { v.phoneUp = 0; v.phoneEar = false; runOff(); end("called the police"); return; }
            if (!called && t > 20) end("ran");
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
        @Override public Map<String, Object> save() { var s = super.save(); s.put("npc", v.id); if (shop != null) { s.put("shop", shop.id); s.put("held", held); } return s; }
    }
}
