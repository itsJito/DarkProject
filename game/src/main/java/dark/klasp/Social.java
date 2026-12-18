package dark.klasp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dark.City;
import dark.world.DevCity;
import rpg.Rpg;
import rpg.ai.Npc;
import rpg.interact.Result;

/**
 * Social intent: Greet and Antagonize, then Talk, Defuse, Provoke or Leave, and each resident's own
 * special (Order, Shop, Request Treatment, Surrender...). A press sends an intent; the resident answers from who they are
 * (their temperament, read from their trait), how they regard the player, what they are doing, what they can see in the
 * player's hands and what has passed between them lately. Nobody turns hostile from one press; nobody knows what they
 * have not seen. Speech is spoken in the world - it never pauses the game or opens a menu; Talk alone opens the
 * conversation.
 */
public final class Social {
    private final Rpg g;
    private final City city;

    /** What has passed between the player and one resident lately (saved: the town remembers). */
    public static final class History {
        public boolean introduced;
        public double complimentedAt = -1e9, greetedAt = -1e9, antagonizedAt = -1e9, provokedAt = -1e9, defusedAt = -1e9, lastAt = -1e9;
        public int greets, antagonizes, provokes, spoken;
        /** Their mood toward the player from these exchanges alone: +1 warm .. -1 furious; it settles back over minutes. */
        public float mood;
    }
    public final Map<Long, History> history = new LinkedHashMap<>();
    /** The outcome of the last intent (for tests and the inspector): who, what, how they took it. */
    public String last = "";
    public final Map<String, Integer> outcomes = new HashMap<>();

    /** Seconds between two intents to the same resident; a Greet is remembered for a minute (it opens Talk). */
    static final double COOLDOWN = 1.2, ENGAGED = 60, HEATED = 90;

    Social(Rpg g, City city) { this.g = g; this.city = city; }

    public History of(Npc n) { return history.computeIfAbsent(n.id, k -> new History()); }
    public boolean introduced(Npc n) { History h = history.get(n.id); return h != null && h.introduced; }
    public boolean engaged(Npc n) { History h = history.get(n.id); return h != null && g.time - h.greetedAt < ENGAGED && h.mood > -0.3f; }
    public boolean heated(Npc n) {
        History h = history.get(n.id);
        return h != null && (g.time - Math.max(h.antagonizedAt, h.provokedAt) < HEATED && h.mood < -0.15f) || n.fightTarget == g.player.id;
    }

    // ------------------------------------------------------------------ temperament, read from the trait
    public enum Temper { WARM, RESERVED, HOTHEADED, CALM, TIMID, OFFICIAL }
    public static Temper temper(Npc n) {
        String t = n.routine == null ? "" : n.routine.trait;
        return switch (t) {
            case "cheerful", "talkative", "lonely", "generous", "easygoing", "eager", "romantic", "nosy", "stylish", "smooth" -> Temper.WARM;
            case "gruff", "proud", "sharp", "restless", "stern" -> Temper.HOTHEADED;
            case "calm", "patient", "steady", "measured", "practical" -> Temper.CALM;
            case "nervous", "quiet", "wary" -> Temper.TIMID;
            case "by-the-book", "dutiful", "watchful", "alert", "firm", "disciplined" -> Temper.OFFICIAL;
            default -> Temper.RESERVED;
        };
    }
    static boolean police(Npc n) { return n.role == Npc.Role.GUARD || n.role == Npc.Role.LAWMAN; }
    private boolean armedVisibly() { return city.loadout.drawn() != null && !g.player.sheathed; }
    /** Busy with something that will not wait: a fight, fleeing, a pursuit, a call. */
    private boolean busy(Npc n) {
        return n.goal == rpg.ai.Brain.Goal.FIGHT || n.goal == rpg.ai.Brain.Goal.FLEE || n.hunt != null || n.fightTarget != 0 && n.fightTarget != g.player.id;
    }

    // ------------------------------------------------------------------ the actions a locked resident offers
    List<Klasp.Action> actions(Npc n) {
        // someone in an event (a mugger mid-demand, a resident handing over their cash) answers through the event
        var ev = city.events.actions(n);
        if (ev != null) return new ArrayList<>(ev);
        List<Klasp.Action> l = new ArrayList<>();
        History h = history.get(n.id);
        boolean cool = h == null || g.time - h.lastAt >= COOLDOWN;
        String wait = cool ? null : "Give them a moment.";
        // positive: Defuse a heated exchange; Greet a stranger; Talk once they are engaged
        if (heated(n)) l.add(new Klasp.Action(Klasp.Slot.POSITIVE, "defuse", "Defuse", cool, wait));
        else if (!engaged(n)) l.add(new Klasp.Action(Klasp.Slot.POSITIVE, "greet", "Greet", cool, wait));
        else {
            String why = busy(n) ? n.name + " can't stop to talk now." : null;
            l.add(new Klasp.Action(Klasp.Slot.POSITIVE, "talk", "Talk", why == null, why));
        }
        // negative: Antagonize, then Provoke while it is still hot; engaged and warm, it is still a choice
        boolean recent = h != null && g.time - h.antagonizedAt < HEATED;
        l.add(new Klasp.Action(Klasp.Slot.NEGATIVE, recent ? "provoke" : "antagonize", recent ? "Provoke" : "Antagonize", cool, wait));
        // special: the resident's own service or the law's
        Klasp.Action sp = special(n);
        if (sp != null) l.add(sp);
        return l;
    }
    private Klasp.Action special(Npc n) {
        String key = n.routine == null ? "" : n.routine.key;
        if (police(n) && g.law.pursued(g.player.id, DevCity.CITY)) return new Klasp.Action(Klasp.Slot.SPECIAL, "surrender", "Surrender", true, null);
        if (g.player.sneaking && behind(n) && !police(n)) {
            Object pick = n.options(g, g.player).stream().filter(o -> o.id().equals("pickpocket-direct")).findFirst().orElse(null);
            if (pick instanceof rpg.interact.Option o) return new Klasp.Action(Klasp.Slot.SPECIAL, "pickpocket", "Pickpocket", o.enabled(), o.reason());
        }
        return switch (key) {
            case "cook" -> new Klasp.Action(Klasp.Slot.SPECIAL, "order", "Order", true, null);
            case "manager", "employee" -> new Klasp.Action(Klasp.Slot.SPECIAL, "shop", "Shop", true, null);
            case "gunClerk" -> new Klasp.Action(Klasp.Slot.SPECIAL, "guns", "Shop", true, null);
            case "stylist" -> new Klasp.Action(Klasp.Slot.SPECIAL, "clothes", "Shop", true, null);
            case "medic" -> {
                String why = hurt() ? city.stores.get("clinic") != null && city.stores.get("clinic").stock("trauma_kit") > 0 ? null : "The clinic is out of trauma kits." : "You don't need treatment.";
                yield new Klasp.Action(Klasp.Slot.SPECIAL, "treat", "Request Treatment", why == null, why);
            }
            default -> null;
        };
    }
    private boolean hurt() { var p = g.player; return p.hp < p.maxHp() * 0.95f || p.hurtLegs() > 0 || p.hurtArms() > 0 || p.hurtTorso() > 0; }
    private boolean behind(Npc n) {
        float fx = (float) -Math.sin(n.yaw), fz = (float) -Math.cos(n.yaw), dx = g.player.x - n.x, dz = g.player.z - n.z, l = (float) Math.hypot(dx, dz);
        return l > 0.01f && (dx * fx + dz * fz) / l < -0.3f;
    }

    /** Armed aim at a resident: only the commands a drawn gun makes possible (armed mode). */
    public List<Klasp.Action> armed(Npc n) {
        List<Klasp.Action> l = new ArrayList<>();
        if (police(n)) { l.add(new Klasp.Action(Klasp.Slot.NEGATIVE, "threaten", "Threaten", true, null)); return l; }
        l.add(new Klasp.Action(Klasp.Slot.NEGATIVE, "threaten", "Threaten", true, null));
        l.add(new Klasp.Action(Klasp.Slot.POSITIVE, "lower", "Lower weapon", true, null));
        // (dark.events.Holdup) a hold-up: their cash, or they run, or they fight - by who they are
        String why = city.events.holdup.why(n);
        if (city.events.of(n) == null || why != null) l.add(new Klasp.Action(Klasp.Slot.SPECIAL, "rob", "Rob", why == null, why));
        return l;
    }

    // ------------------------------------------------------------------ carrying an intent out
    void perform(Npc n, String id, long req) {
        // an event the resident is part of takes what is done to them first (a refusal, a hand-over, a gun turned on a mugger)
        if (city.events.perform(n, id)) { outcome(n, id, "answered by the event"); return; }
        if (id.equals("rob")) { var r = city.events.holdup.rob(n); outcome(n, "rob", r.answer.name().toLowerCase()); return; }
        History h = of(n);
        if (!id.equals("talk") && !id.equals("lower") && g.time - h.lastAt < COOLDOWN) return;
        h.lastAt = g.time;
        switch (id) {
            case "greet" -> greet(n, h);
            case "talk" -> {
                Result r = g.interact.request(g.player, n, "talk", req);
                if (r != null && !r.rejected()) outcome(n, "talk", "opened the conversation");
                else { outcome(n, "talk", "refused (" + (r == null ? "?" : r.reason()) + ")"); if (r != null && r.reason() != null) city.notices.critical(r.reason()); }
            }
            case "antagonize" -> antagonize(n, h, false);
            case "provoke" -> antagonize(n, h, true);
            case "defuse" -> defuse(n, h);
            case "order" -> city.services.openStore("diner");
            case "shop" -> city.services.openStore("store");
            case "guns" -> city.services.openGunCounter();
            case "clothes" -> city.services.openClothes();
            case "treat" -> treat(n);
            case "surrender" -> { g.ai.say(n, "Hands where I can see them. You're coming with me."); outcome(n, "surrender", "arrested on surrender"); city.arrests.player(n, true); }
            case "pickpocket" -> g.interact.request(g.player, n, "pickpocket-direct", req);
            case "threaten" -> threaten(n, h);
            case "lower" -> { city.loadout.holsterHand(); outcome(n, "lower", "weapon put away"); }
            default -> { }
        }
        g.state.commit("KlaspIntent", g.player.id, n.id, DevCity.CITY, 0, id + ": " + last);
    }

    private boolean family(Npc n) { return city.roles.has(n.id,dark.role.Roles.Role.MAFIA); }

    private enum FamilyLine {
        ARMED("Put the iron away. We're talking here.",
                "You come to a sit-down like that?",
                "Easy, cowboy. Put it away.",
                "You planning a conversation or a funeral?",
                "Lose the piece, then we'll talk.",
                "Show me some manners. Holster it."),
        BUSY("Business first, paisan.",
                "Wait outside. I'll find you.",
                "You see me taking appointments?",
                "Later. I'm on the clock.",
                "Give me a minute, will you?"),
        COLD("You got some nerve showing your face.",
                "I don't know you. Understand?",
                "We got nothing to discuss.",
                "You forgot who did you a favor?",
                "Take a walk. A long one.",
                "You burned that bridge yourself.",
                "Respect goes both ways, remember?"),
        REPEAT("What, you miss me already?",
                "You collecting hellos now?",
                "Once is a greeting. Twice is a tax.",
                "You forget something, sweetheart?",
                "We doing laps around the block?",
                "Get to the point, already."),
        HEAT("You got the law on you. Keep walking.",
                "You trying to bring the cops to my door?",
                "I don't need the police asking about my friends.",
                "You and the badges got business. Leave me out.",
                "Do me a favor. Come back when the heat's off."),
        HELLO("Come on in, who sent you?",
                "How's the family? Everybody eating?",
                "You got a minute for an old friend?",
                "Look who finally came around!",
                "You here for coffee or business?",
                "What do I owe the pleasure?",
                "Hey, paisan. What's the word?",
                "Keep your voice down. These walls got cousins.",
                "We doing favors today?",
                "You got news for me or just a good suit?",
                "Sit down sometime. We'll talk numbers.",
                "Any word from the club?",
                "You hungry? I know a place.",
                "How's business treating you?",
                "Tell me something good, will you?",
                "Hey, salute! How you been?"),
        FIGHT("That's it. Roll up your sleeves.",
                "You want a lesson in respect?",
                "Now it's personal.",
                "We're settling this right here.",
                "You had your chance to walk."),
        WARN("Try that again in front of the boss.",
                "You got a big mouth for a small occasion.",
                "Pick your next words real careful.",
                "Who taught you manners?",
                "Do I look like I'm here to entertain you?",
                "Careful. I remember faces."),
        CALM("I'm letting that slide. Once.",
                "Forget it. We're among friends.",
                "Save the drama for Sunday dinner.",
                "Let's keep this civil, eh?",
                "I got better things to do than make enemies.");
        final String[] lines;
        FamilyLine(String... lines) { this.lines=lines; }
        String get(Npc n,History h) {
            return lines[Math.floorMod(n.id*31L+h.spoken,lines.length)];
        }
    }

    private void greet(Npc n, History h) {
        h.greets++;
        float regard = city.relations.of(n.id, city.me);
        Temper t = temper(n);
        boolean again = g.time - h.greetedAt < ENGAGED;
        h.greetedAt = g.time;
        if (armedVisibly()) { say(n, family(n) ? FamilyLine.ARMED.get(n,h) : pick(n, "Put that thing away first.", "Not while you're holding that.", "I'm not talking to you like this.")); h.mood -= 0.1f; outcome(n, "greet", "declined (armed)"); return; }
        if (busy(n)) { say(n, family(n) ? FamilyLine.BUSY.get(n,h) : pick(n, "Not now!", "Can't talk!", "Later.")); outcome(n, "greet", "ignored (busy)"); return; }
        face(n);
        if (family(n) && city.enforcement.stars() > 0 && knowsCrime(n)) {
            say(n, FamilyLine.HEAT.get(n,h));
            outcome(n, "greet", "declined (police attention)");
            return;
        }
        if (regard <= -0.35f || h.mood < -0.4f || knowsCrime(n) && t != Temper.WARM) {
            say(n, family(n) ? FamilyLine.COLD.get(n,h) : pick(n, "We've got nothing to say to each other.", "Keep walking.", "Don't.", "I know who you are."));
            outcome(n, "greet", "declined (cold)"); return;
        }
        if (again && h.greets > 2) {
            say(n, family(n) ? FamilyLine.REPEAT.get(n,h) : pick(n, "Yes, hello. Again.", "We've done this.", "You already said hi."));
            if (h.greets > 4) { h.mood -= 0.05f; city.relations.nudge(n.id, city.me, -0.01f, "a greeting too many"); }
            outcome(n, "greet", "repeated"); return;
        }
        String line = switch (t) {
            case WARM -> pick(n, "Hey! Good to see you.", "Hi there! How's it going?", "Oh, hello!", "Hey, you. Nice day for it.");
            case HOTHEADED -> pick(n, "Yeah?", "What.", "Hey.", "Mm. Hi.");
            case CALM -> pick(n, "Hello.", daypart() + ".", "Good to see you.", "Hi. All well?");
            case TIMID -> pick(n, "Oh - h-hi.", "...Hello.", "Um, hi.", "Hey.");
            case OFFICIAL -> pick(n, daypart() + ".", daypart() + ". Everything all right?", "Hello there. Stay safe.", "How's it going?");
            case RESERVED -> pick(n, "Hi.", "Hello.", "Hey.", "Hm? Oh, hi.");
        };
        if (family(n)) line = FamilyLine.HELLO.get(n,h);
        say(n, line);
        float d = t == Temper.WARM ? 0.04f : t == Temper.HOTHEADED || t == Temper.TIMID ? 0.015f : 0.025f;
        if (h.greets <= 2) city.relations.nudge(n.id, city.me, d, "a greeting");
        h.mood = Math.min(1, h.mood + 0.15f);
        h.introduced = true;
        n.knowsPlayer = true;
        outcome(n, "greet", "engaged");
    }

    private void antagonize(Npc n, History h, boolean provoke) {
        Temper t = temper(n);
        float regard = city.relations.of(n.id, city.me);
        if (!busy(n) && t!=Temper.TIMID) face(n);
        if (provoke) { h.provokes++; h.provokedAt = g.time; } else { h.antagonizes++; h.antagonizedAt = g.time; }
        h.mood = Math.max(-1, h.mood - (provoke ? 0.35f : 0.2f));
        city.relations.nudge(n.id, city.me, provoke ? -0.12f : -0.06f, provoke ? "provoked" : "antagonized");
        if (police(n)) {
            // the law does not rise to it: a warning, then (provoked, in public) disorderly conduct
            if (!provoke) { say(n, pick(n, "Watch your mouth.", "Move along.", "Keep it civil.")); outcome(n, "antagonize", "warned"); }
            else {
                say(n, pick(n, "That's enough. You're being written up.", "Right, that's disorderly conduct.", "That was your last warning."));
                g.law.crime(g.player, "DISORDERLY", n.id, 0, null, g.state.newRequestId());
                outcome(n, "provoke", "charged (disorderly)");
            }
            return;
        }
        switch (t) {
            case TIMID -> {
                say(n, pick(n, "I-I don't want any trouble!", "Leave me alone!", "Please, just go away."));
                // they leave: away from the player for a while, and they may report a menace
                g.ai.scare(n, g.player);
                if (provoke) { g.law.crime(g.player, "DISORDERLY", n.id, 0, null, g.state.newRequestId()); outcome(n, "provoke", "fled and reported"); }
                else outcome(n, "antagonize", "left");
            }
            case CALM -> {
                if (!provoke || h.provokes < 2) { say(n, family(n) ? FamilyLine.CALM.get(n,h) : pick(n, "Let's not do this.", "I'm not going to rise to that.", "Have a good day.", "Okay. I'll be going.")); outcome(n, provoke ? "provoke" : "antagonize", "defused"); }
                else { say(n, pick(n, "That's it - I'm calling someone.", "Enough. The police can deal with you.")); g.law.crime(g.player, "DISORDERLY", n.id, 0, null, g.state.newRequestId()); outcome(n, "provoke", "reported"); }
            }
            case HOTHEADED -> {
                if (provoke && (regard < 0 || h.provokes >= 2)) {
                    say(n, family(n) ? FamilyLine.FIGHT.get(n,h) : pick(n, "You want to go? Let's go!", "That's it!", "You asked for this!"));
                    g.ai.provoked(n, g.player);
                    outcome(n, "provoke", "escalated (fight)");
                } else { say(n, family(n) ? FamilyLine.WARN.get(n,h) : pick(n, "Say that again. I dare you.", "You looking for trouble?", "Watch it.", "What did you just say?")); outcome(n, provoke ? "provoke" : "antagonize", "insulted"); }
            }
            default -> {
                if (provoke && h.provokes >= 2 && regard < -0.2f) {
                    say(n, pick(n, "I've had enough of you.", "Back off. Now.")); g.ai.scare(n, g.player); outcome(n, "provoke", "left");
                } else { say(n, pick(n, "Excuse me?", "Wow. Okay.", "What's your problem?", "Rude.")); outcome(n, provoke ? "provoke" : "antagonize", "insulted"); }
            }
        }
    }

    /**
     * An insult chosen in conversation: the same intent as Antagonize (or Provoke while the last one is still hot), so the
     * resident answers from their temperament and the exchange is remembered. The conversation ends with it.
     */
    public boolean wouldProvoke(Npc n) { History h = history.get(n.id); return h != null && g.time - h.antagonizedAt < HEATED; }
    public void insult(Npc n) {
        History h = of(n);
        boolean provoke = wouldProvoke(n);
        h.lastAt = g.time;
        antagonize(n, h, provoke);
        g.state.commit("KlaspIntent", g.player.id, n.id, DevCity.CITY, 0, (provoke ? "provoke" : "antagonize") + ": " + last);
    }
    /** A compliment in conversation: taken by temperament, and worth less each time it is repeated within a few minutes. */
    public void compliment(Npc n) {
        History h = of(n);
        Temper t = temper(n);
        boolean again = g.time - h.complimentedAt < 180;
        h.complimentedAt = g.time;
        if (h.mood < -0.4f || city.relations.of(n.id, city.me) <= -0.35f) { say(n, pick(n, "Save it.", "Flattery won't fix this.", "Uh-huh.")); outcome(n, "compliment", "rebuffed"); return; }
        if (again) { say(n, pick(n, "You said that already.", "Alright, alright.", "Okay, now you're laying it on thick.")); h.mood -= 0.05f; outcome(n, "compliment", "repeated"); return; }
        city.relations.compliment(n);
        h.mood = Math.min(1, h.mood + 0.1f);
        say(n, switch (t) {
            case WARM -> pick(n, "Aw, that's sweet of you!", "Ha - thanks! You made my day.", "Hey! Knock it off!");
            case HOTHEADED -> pick(n, "...Yeah. Thanks.", "Huh. Okay.", "Don't get soft on me.");
            case CALM -> pick(n, "That's kind of you.", "Thank you.", "Appreciated.");
            case TIMID -> pick(n, "Oh - um, thank you.", "R-really? Thanks.", "That's... nice of you.");
            case OFFICIAL -> pick(n, "Noted. Thank you.", "Appreciate it. Stay out of trouble.", "Thanks. Appreciate it.");
            case RESERVED -> pick(n, "Thanks.", "Oh. Thank you.", "Hm. Thanks.");
        });
        outcome(n, "compliment", "pleased");
    }

    private void defuse(Npc n, History h) {
        h.defusedAt = g.time;
        if (!busy(n)) face(n);
        Temper t = temper(n);
        boolean fighting = n.fightTarget == g.player.id;
        boolean takes = !fighting || n.cs.lastHurt < g.time - 6 && (t == Temper.CALM || t == Temper.WARM || h.mood > -0.8f);
        if (!takes) { say(n, pick(n, "Too late for sorry!", "Save it!")); outcome(n, "defuse", "refused"); return; }
        if (fighting) { n.fightTarget = 0; n.cs.cancel(); g.ai.calm(n); }
        h.mood = Math.min(0.2f, h.mood + 0.45f);
        h.antagonizedAt = h.provokedAt = -1e9;
        city.relations.nudge(n.id, city.me, 0.04f, "made peace");
        say(n, pick(n, "Fine. Forget it.", "...Alright. We're good.", "Just don't do it again.", "Apology accepted."));
        outcome(n, "defuse", "calmed");
    }

    private void threaten(Npc n, History h) {
        h.mood = -1;
        city.relations.nudge(n.id, city.me, -0.3f, "threatened at gunpoint");
        g.law.crime(g.player, "BRANDISHING", n.id, 0, null, g.state.newRequestId());
        if (police(n)) { say(n, pick(n, "Drop the weapon!", "Put it down, now!")); g.ai.provoked(n, g.player); outcome(n, "threaten", "police respond"); return; }
        say(n, pick(n, "Okay! Okay! Don't shoot!", "Please - I have a family!", "Take it easy - I'm going!"));
        g.ai.scare(n, g.player);
        outcome(n, "threaten", "fled");
    }

    private void treat(Npc n) {
        var clinic = city.stores.get("clinic");
        if (!hurt()) { say(n, "You look fine to me."); return; }
        if (clinic == null || !city.stores.take(clinic, "trauma_kit", 1)) { say(n, "We're out of kits. Sorry."); return; }
        g.player.restore();
        say(n, pick(n, "Hold still... there. You'll live.", "That'll hold. Take it easy for a while.", "Patched up. Try not to do that again."));
        g.state.commit("PlayerTreated", n.id, g.player.id, DevCity.CITY, 0, "treated by " + n.name + " with a clinic trauma kit");
        outcome(n, "treat", "treated");
    }

    // ------------------------------------------------------------------ helpers
    private void say(Npc n, String line) { g.ai.say(n, line); of(n).spoken++; }
    /** Give routine activities a short conversational pause. Danger and urgent duties still take priority. */
    private void face(Npc n) { n.lookAt = g.player.id; n.lookUntil = g.time + 3; }
    private boolean knowsCrime(Npc n) { for (var m : n.memories) if (m.subject == city.me && m.crime() && m.confidence >= 0.45f) return true; return false; }
    /** A line chosen with variety: not the one this resident said last time. */
    /** The greeting word for the hour ("Morning", "Afternoon", "Evening"; late at night a plain "Hey"). */
    private String daypart() { double h = g.state.hourOfDay(); return h >= 4 && h < 12 ? "Morning" : h >= 12 && h < 18 ? "Afternoon" : h >= 18 && h < 23 ? "Evening" : "Hey"; }
    private String pick(Npc n, String... lines) {
        History h = of(n);
        int i = (int) Math.floorMod(n.id * 31 + h.spoken * 7 + (long) (g.time * 3), lines.length);
        return lines[i];
    }
    private void outcome(Npc n, String intent, String result) {
        last = n.name + " " + intent + " -> " + result;
        outcomes.merge(intent + ":" + result, 1, Integer::sum);
    }

    /** Moods settle back toward neutral over a few minutes. */
    public void update(float dt) { for (History h : history.values()) h.mood += (0 - h.mood) * Math.min(1, dt / 240f); }

    // ------------------------------------------------------------------ save
    public Map<String, Object> save() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (var e : history.entrySet()) {
            History h = e.getValue();
            m.put(String.valueOf(e.getKey()), List.of(h.greets, h.antagonizes, h.provokes, (double) h.mood, h.greetedAt - g.time, h.antagonizedAt - g.time, h.provokedAt - g.time, h.introduced));
        }
        return m;
    }
    @SuppressWarnings("unchecked")
    public void load(Map<String, Object> m) {
        history.clear();
        if (m == null) return;
        for (var e : m.entrySet()) {
            if (!(e.getValue() instanceof List<?> l) || l.size() < 7) continue;
            History h = new History();
            h.greets = ((Number) l.get(0)).intValue(); h.antagonizes = ((Number) l.get(1)).intValue(); h.provokes = ((Number) l.get(2)).intValue();
            h.mood = ((Number) l.get(3)).floatValue();
            // Old records count attempted greetings, including declined ones.
            h.introduced = l.size() > 7 && Boolean.TRUE.equals(l.get(7));
            h.greetedAt = g.time + ((Number) l.get(4)).doubleValue(); h.antagonizedAt = g.time + ((Number) l.get(5)).doubleValue(); h.provokedAt = g.time + ((Number) l.get(6)).doubleValue();
            try { history.put(Long.parseLong(e.getKey()), h); } catch (NumberFormatException ignored) { }
        }
    }
}
