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
        public String lastLine="";
        public int recentProvokes;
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
    /** How someone takes being spoken to: read off their temperament (the sworn answer as the uniform, whatever's under it). */
    public static Temper temper(Npc n) {
        if (n.watch() || n.soldier) return Temper.OFFICIAL;
        return switch (dark.social.Temperament.of(n)) {
            case MEDIATOR, CURIOUS, PROTECTIVE, ASSERTIVE -> Temper.WARM;
            case VOLATILE, DEFIANT, UNYIELDING -> Temper.HOTHEADED;
            case COMPOSED, STEADY, PATIENT, PRAGMATIC -> Temper.CALM;
            case ANXIOUS, TIMID, CAUTIOUS, AVOIDANT -> Temper.TIMID;
            case DUTIFUL, RESOLUTE -> Temper.OFFICIAL;
            case RESERVED, GUARDED -> Temper.RESERVED;
        };
    }
    static boolean police(Npc n) { return n.role == Npc.Role.GUARD || n.role == Npc.Role.OFFICER; }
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
        if (conv != null && conv.npc == n.id) return replies();
        List<Klasp.Action> l = new ArrayList<>();
        History h = history.get(n.id);
        boolean cool = h == null || g.time - h.lastAt >= COOLDOWN;
        String wait = cool ? null : "Wait";
        // positive: Defuse a heated exchange; Greet a stranger; Talk once they are engaged
        if (heated(n)) l.add(new Klasp.Action(Klasp.Slot.POSITIVE, "defuse", "Defuse", cool, wait));
        else if (!engaged(n)) l.add(new Klasp.Action(Klasp.Slot.POSITIVE, "greet", "Greet", cool, wait));
        else {
            String why = busy(n) ? "Busy" : null;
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
            case "cook", "cook2", "cook3", "cook4" -> new Klasp.Action(Klasp.Slot.SPECIAL, "order", "Order", true, null);
            case "manager", "employee", "employee2", "employee3" -> new Klasp.Action(Klasp.Slot.SPECIAL, "shop", "Shop", true, null);
            case "gunClerk" -> new Klasp.Action(Klasp.Slot.SPECIAL, "guns", "Shop", true, null);
            case "jeweler" -> new Klasp.Action(Klasp.Slot.SPECIAL, "jewels", "Shop", true, null);
            case "stylist" -> new Klasp.Action(Klasp.Slot.SPECIAL, "clothes", "Shop", true, null);
            case "medic" -> {
                String why = hurt() ? city.stores.get("clinic") != null && city.stores.get("clinic").stock("trauma_kit") > 0 ? null : "No trauma kits" : "Not hurt";
                yield new Klasp.Action(Klasp.Slot.SPECIAL, "treat", "Treat me", why == null, why);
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
        l.add(new Klasp.Action(Klasp.Slot.POSITIVE, "dismiss", "Dismiss", true, null));
        // (dark.events.Holdup) a hold-up: their cash, or they run, or they fight - by who they are
        String why = city.events.holdup.why(n);
        if (city.events.of(n) == null || why != null) l.add(new Klasp.Action(Klasp.Slot.SPECIAL, "rob", city.services.minding(n) != null ? "Rob till" : "Rob", why == null, why));
        return l;
    }

    // ------------------------------------------------------------------ carrying an intent out
    // ------------------------------------------------------------------ a conversation, spoken in the world
    /**
     * What used to be the old RPG box that froze you mid-street: the resident says their line out loud and the replies sit
     * on the prompt keys, three at a time, with More when there are more. Walk off or look away and it's over.
     */
    private rpg.ui.Dialog conv;
    private int convPage;
    /** Who the player is talking with now, if anyone. */
    public Npc talkingTo() { return answering != null ? answering : conv != null && g.actor(conv.npc) instanceof Npc n && n.alive ? n : null; }
    private Npc answering;
    /** The conversation running now, if any (the prompt and the checks read it). */
    public rpg.ui.Dialog conversation() { return conv; }
    /** Takes a resident's dialogue onto the prompt instead of a box. False: not one for the prompt (a menu, a shop board). */
    public boolean converse(rpg.ui.Dialog d) {
        if (d == null || d.npc == 0 || d.pauseMenu || d.market != null || d.employment != null || d.offer != null) return false;
        if (!(g.actor(d.npc) instanceof Npc n) || !n.alive) return false;
        conv = d.choices.isEmpty() ? null : d; convPage = 0; moodAt(n);
        if (d.text != null && !d.text.isBlank()) { n.speech = null; g.ai.say(n, d.text); }
        if (conv == null && d.dismissed != null) d.dismissed.run();
        return true;
    }
    /** A reply picked by its place in the whole list (the number keys, the checks). */
    public void choose(int k) { if (conv != null && g.actor(conv.npc) instanceof Npc n && k >= 0 && k < conv.choices.size()) reply(n, "reply:" + k); }
    /** Ends it, the way the box's close did. */
    public void hangUp() { var d = conv; conv = null; if (d != null && d.dismissed != null) d.dismissed.run(); }
    static final int PER_PAGE = 3;
    public String page() { int t = conv == null ? 0 : conv.choices.size(); return t <= PER_PAGE ? "" : (convPage + 1) + "/" + (t + PER_PAGE - 2) / (PER_PAGE - 1); }
    private static final Klasp.Slot[] REPLY_KEYS = {Klasp.Slot.POSITIVE, Klasp.Slot.SPECIAL, Klasp.Slot.NEGATIVE};
    private List<Klasp.Action> replies() {
        List<Klasp.Action> l = new ArrayList<>();
        int total = conv.choices.size();
        boolean paged = total > PER_PAGE;
        int per = paged ? PER_PAGE - 1 : PER_PAGE, pages = (total + per - 1) / per;
        if (convPage >= pages) convPage = 0;
        for (int i = 0; i < per && convPage * per + i < total; i++)
            l.add(new Klasp.Action(REPLY_KEYS[i], "reply:" + (convPage * per + i), conv.choices.get(convPage * per + i).label(), true, null));
        if (paged) l.add(new Klasp.Action(REPLY_KEYS[PER_PAGE - 1], "reply:more", "More", true, null));
        return l;
    }
    /** The conversation's keeping: it ends when the player walks off, looks elsewhere, or the resident can't go on. */
    public void keepConversation(Npc locked) {
        if (conv == null) return;
        // (someone who came up to the player to talk needs no lock: looking at somebody else does end it)
        if (!(g.actor(conv.npc) instanceof Npc n) || !n.alive || locked != null && locked != n || n.distTo(g.player) > 6 || g.law.inCustody(g.player)) hangUp();
    }
    private void reply(Npc n, String id) {
        var d = conv;
        if (id.equals("reply:more")) { convPage++; return; }
        int k = Integer.parseInt(id.substring(6));
        if (k >= d.choices.size()) return;
        var choice = d.choices.get(k);
        conv = null;
        // the hello's cut off here, or their real answer waits behind it and gets dropped
        double till = n.speechUntil; n.speechUntil = -1; answering = n;
        if (!d.stands(g)) { converse(g.dialogue.talk(n)); return; }
        try { choice.action().run(); } finally { answering = null; if (n.speechUntil < 0) n.speechUntil = till; }
        // David: back to the menu and hush. Sayin' hello again here is what ate every answer in the game
        if (conv == null && !choice.closes() && !d.event && n.alive && n.distTo(g.player) < 4 && g.ui != null && g.ui.dialog == null) back(g.dialogue.talk(n));
        else if (conv == null && choice.closes() && d.dismissed != null) d.dismissed.run();
    }

    private void back(rpg.ui.Dialog d) { if (d.standoff) { converse(d); return; } if (!d.choices.isEmpty()) conv = d; }
    /** They say it out loud, over whatever they were on about. A few takes so it ain't a parrot. */
    public void tell(Npc n, String... lines) { say(n, lines.length == 1 ? lines[0] : pick(n, lines)); }

    // ------------------------------------------------------------------ how they feel about you, for the card
    public enum Feeling { FURIOUS("Furious", -3), COLD("Cold", -2), WARY("Wary", -1), NEUTRAL("Neutral", 0), FRIENDLY("Friendly", 1), FOND("Fond", 2), LOVES("Loves you", 3);
        public final String label; public final int level; Feeling(String l, int v) { label = l; level = v; } }
    private float feltBefore; private double feltAt = -99; private int feltWay;
    private float felt(Npc n) { History h = history.get(n.id); return city.relations.of(n.id, city.me) + (h == null ? 0 : h.mood * .6f); }
    private void moodAt(Npc n) { feltBefore = felt(n); feltAt = -99; feltWay = 0; }
    public Feeling feeling(Npc n) {
        if (city.relations.partner(n.id) && felt(n) > 0) return Feeling.LOVES;
        float v = felt(n);
        return v <= -.6f ? Feeling.FURIOUS : v <= -.25f ? Feeling.COLD : v <= -.08f ? Feeling.WARY : v < .15f ? Feeling.NEUTRAL : v < .5f ? Feeling.FRIENDLY : Feeling.FOND;
    }
    /** +1 warming up, -1 cooling off, 0 nothing lately. since() is how long ago it moved. */
    public int swing(Npc n) { float v = felt(n); if (Math.abs(v - feltBefore) > .02f) { feltWay = v > feltBefore ? 1 : -1; feltAt = g.time; } feltBefore = v; return g.time - feltAt < 3 ? feltWay : 0; }
    public double since() { return g.time - feltAt; }

    public void perform(Npc n, String id, long req) {
        if (id.startsWith("reply:") && conv != null && conv.npc == n.id) { reply(n, id); outcome(n, "reply", id); return; }
        // an event the resident is part of takes what is done to them first (a refusal, a hand-over, a gun turned on a mugger)
        if (city.events.perform(n, id)) { outcome(n, id, "answered by the event"); return; }
        if (id.equals("rob")) { var r = city.events.holdup.rob(n); outcome(n, "rob", r.answer.name().toLowerCase()); return; }
        History h = of(n);
        if (!id.equals("talk") && !id.equals("lower") && !id.equals("dismiss") && g.time - h.lastAt < COOLDOWN) return;
        h.lastAt = g.time;
        if (city.life.quarrels.spoken(n, id)) { outcome(n, id, "butted into a row"); return; }   // Simon: they were busy yelling at each other
        // your own face goes with what you're saying to them
        var mine = switch (id) {
            case "greet" -> rpg.render.Faces.Mood.WARM;
            case "compliment" -> rpg.render.Faces.Mood.HAPPY;
            case "antagonize" -> rpg.render.Faces.Mood.SMUG;
            case "provoke" -> rpg.render.Faces.Mood.ANGRY;
            case "threaten" -> rpg.render.Faces.Mood.FURIOUS;
            case "defuse" -> rpg.render.Faces.Mood.EMBARRASSED;
            default -> null;
        };
        if (mine != null) rpg.render.Faces.react(g, g.player, mine, 2.2);
        switch (id) {
            case "greet" -> greet(n, h);
            case "talk" -> {
                Result r = g.interact.request(g.player, n, "talk", req);
                if (r != null && !r.rejected()) outcome(n, "talk", "opened the conversation");
                else { outcome(n, "talk", "refused (" + (r == null ? "?" : r.reason()) + ")"); if (r != null && r.reason() != null) city.notices.refuse(r.reason()); }
            }
            case "antagonize" -> antagonize(n, h, false);
            case "provoke" -> antagonize(n, h, true);
            case "defuse" -> defuse(n, h);
            case "order" -> city.services.openStore("diner");
            case "shop" -> city.services.openStore("store");
            case "guns" -> city.services.openGunCounter();
            case "jewels" -> city.services.jewelry();
            case "clothes" -> city.services.openClothes();
            case "treat" -> treat(n);
            case "surrender" -> { g.ai.say(n, "Hands where I can see them. You're coming with me."); outcome(n, "surrender", "arrested on surrender"); city.arrests.player(n, true); }
            case "pickpocket" -> g.interact.request(g.player, n, "pickpocket-direct", req);
            case "threaten" -> threaten(n, h);
            case "lower" -> { city.loadout.holsterHand(); outcome(n, "lower", "weapon put away"); }
            case "dismiss" -> { city.loadout.holsterHand(); city.events.holdup.dismiss(n); outcome(n, "dismiss", "let go"); }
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
        city.life.space.said(n, -.05f, 0);
        if (armedVisibly()) { say(n, family(n) ? FamilyLine.ARMED.get(n,h) : pick(n, "Put that thing away first.", "Not while you're holding that.", "I'm not talking to you like this.")); h.mood -= 0.1f; outcome(n, "greet", "declined (armed)"); return; }
        // whatever's staring them both in the face comes before hello
        var now = Moment.of(g, city, n);
        if (now != null && now.ends()) { if (!busy(n)) face(n); say(n, pick(n, now.lines())); rpg.render.Faces.react(g, n, now.face(n), 3.5); outcome(n, "greet", "moment: " + now.what()); return; }
        if (busy(n)) { say(n, family(n) ? FamilyLine.BUSY.get(n,h) : pick(n, "Not now!", "Can't talk!", "Later.")); outcome(n, "greet", "ignored (busy)"); return; }
        face(n);
        if (family(n) && city.enforcement.stars() > 0 && knowsCrime(n)) {
            say(n, FamilyLine.HEAT.get(n,h));
            outcome(n, "greet", "declined (police attention)");
            return;
        }
        if(n.intoxication!=null && n.intoxication.strength>.2f) {
            say(n,n.intoxication.reply());
            outcome(n,"greet","distracted");
            return;
        }
        var marketMemory=dark.ai.MarketWitness.recent(g,n);
        if(marketMemory!=null && city.market.dealerFor(n)==null && !family(n)) {
            boolean deal=marketMemory.kind.equals("DEALING");
            if(!marketMemory.witnessed()) say(n,deal?"People are talking about a deal. Is that true?":"I heard you might be in trouble. You okay?");
            else if(marketMemory.withheld) say(n,deal?"I kept quiet about that exchange. Don't put me in that spot again.":"I haven't told anyone. I'm worried about you.");
            else if(marketMemory.reported) say(n,"I already told them what I saw.");
            else say(n,deal?"I saw the money change hands.":"I saw what you were holding.");
            outcome(n,"greet","discussed recent sighting");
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
            case WARM -> pick(n, "Hey! Good to see you.", "Hi there! How's it going?", "Oh, hello!", "Hey, you. How's your day?");
            case HOTHEADED -> pick(n, "Yeah?", "What.", "Hey.", "Mm. Hi.");
            case CALM -> pick(n, "Hello.", daypart() + ".", "Good to see you.", "Hi. All well?");
            case TIMID -> pick(n, "Oh - h-hi.", "...Hello.", "Um, hi.", "Hey.");
            case OFFICIAL -> pick(n, daypart() + ".", daypart() + ". Everything all right?", "Hello there. Stay safe.", "How's it going?");
            case RESERVED -> pick(n, "Hi.", "Hello.", "Hey.", "Hm? Oh, hi.");
        };
        if (family(n)) line = FamilyLine.HELLO.get(n,h);
        else if(!police(n)) line=hello(n,h,line);
        if (now != null) line = pick(n, now.lines());
        gesture(n,t==Temper.WARM || regard>=.45f ? Npc.Reply.WAVE : Npc.Reply.NOD);
        say(n, line);
        float d = t == Temper.WARM ? 0.04f : t == Temper.HOTHEADED || t == Temper.TIMID ? 0.015f : 0.025f;
        if (h.greets <= 2) city.relations.nudge(n.id, city.me, d, "a greeting");
        h.mood = Math.min(1, h.mood + 0.15f);
        h.introduced = true;
        n.knowsPlayer = true;
        if (now != null) rpg.render.Faces.react(g, n, now.face(n), 3.5);
        outcome(n, "greet", now == null ? "engaged" : "engaged, moment: " + now.what());
    }

    private String hello(Npc n,History h,String fallback) {
        if(h.defusedAt>g.time-180 && h.defusedAt>h.antagonizedAt)
            return pick(n,"Fresh start? I can do that.","Look at us, being civil.","We're good. Let's keep it that way.");
        if(n.grief>.2f) return pick(n,"Thanks for checking in. Tough day.","Sorry. My mind's somewhere else.");
        if(n.smoking!=null) return pick(n,"Hey. Last one, I swear.","Just getting some fresh air. Sort of.");
        if(n.leisure==Npc.Leisure.MAP) return pick(n,"You local? I've walked past this corner twice.","Please tell me I'm holding this the right way up.");
        if(n.leisure==Npc.Leisure.READ) return pick(n,"Hi. Hang on, I lost my place.","Oh, hey. Good bit coming up.");
        if(n.leisure==Npc.Leisure.SELFIE) return pick(n,"Hey! You're in the shot now.","Smile. We get one take.");
        if(n.routine!=null && n.routine.pet!=null) for(var pet:g.animals.all()) if(pet.owner==n.id && pet.alive && pet.distTo(n)<4)
            return pick(n,"We're out for a walk. I'm mostly along for the ride.","Hey. Somebody here smells a snack.");
        var dealer=city.market.dealerFor(n);
        if(dealer!=null && dealer.discovered) {
            for(var event:city.market.events) if(event.dealer.equals(dealer.key) && event.active(g.state.minutes) && event.notified) {
                String name=city.market.commodities.get(event.commodity).name();
                if(event.type.equals("DEMAND")) return "Looking for "+name+" today. I'm paying extra.";
                if(city.market.stock(dealer,event.commodity)>0) return "You're in luck. Got more "+name+" in.";
            }
            return pick(n,"Back for business or just saying hello?","Hey. Take a look if you've got time.");
        }
        if(city.relations.partner(n.id)) return pick(n,"There you are. I was looking for you.","Hey, you. Staying out of trouble?");
        if(city.relations.of(n.id,city.me)>=.45f) return pick(n,"There's my favorite troublemaker.","Hey! You still owe me that story.","I was hoping I'd run into you.");
        if(n.rainCover>.2f) return pick(n,"Lovely weather for a swim.","Got room under an umbrella?","I picked a great day to walk.");
        if(n.fatigue>.7f) return pick(n,"Hey. If you see an empty bench, it's mine.","I'm running on fumes today.");
        if(n.routine!=null && "TOURIST".equals(n.routine.visitor)) return pick(n,"Hi! Any idea where to eat?","Do I look as lost as I feel?");
        if(n.routine!=null && n.routine.onShift(g.state.hourOfDay()))
            return pick(n,"Hey. I'm still on the clock.","Hi. You caught me between jobs.",daypart()+". What can I do for you?");
        return fallback;
    }

    private void gesture(Npc n,Npc.Reply reply) {
        if(n.fightTarget!=0 || n.reacting || n.duty!=null || n.carryBody!=0 || n.restraint!=0) return;
        n.reply=reply;
        n.replyAt=g.time;
        rpg.render.Faces.react(g,n,face(reply),1.45);
    }
    /** The face that goes with a gesture. */
    public static rpg.render.Faces.Mood face(Npc.Reply reply) {
        return switch(reply) {
            case LAUGH -> rpg.render.Faces.Mood.LAUGHING;
            case WAVE, CLAP -> rpg.render.Faces.Mood.HAPPY;
            case NOD, POINT -> rpg.render.Faces.Mood.WARM;
            case WHISPER -> rpg.render.Faces.Mood.SMUG;
            case SHAKE -> rpg.render.Faces.Mood.DISGUSTED;
            case ARGUE -> rpg.render.Faces.Mood.ANGRY;
            case STOP -> rpg.render.Faces.Mood.DETERMINED;
            case SHRUG -> rpg.render.Faces.Mood.THINKING;
        };
    }

    private void antagonize(Npc n, History h, boolean provoke) {
        Temper t = temper(n);
        float regard = city.relations.of(n.id, city.me);
        if (!busy(n) && t!=Temper.TIMID) face(n);
        if (provoke) {
            h.recentProvokes=g.time-h.provokedAt<HEATED?h.recentProvokes+1:1;
            h.provokes++; h.provokedAt=g.time;
        } else {
            h.recentProvokes=0; h.antagonizes++; h.antagonizedAt=g.time;
        }
        h.mood = Math.max(-1, h.mood - (provoke ? 0.35f : 0.2f));
        city.life.space.said(n, .15f, .10f);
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
        if(city.ems.out(n)) {
            say(n,pick(n,"I need space to work.","Talk later. Someone needs help."));
            outcome(n,provoke?"provoke":"antagonize","kept working");
            return;
        }
        gesture(n,provoke?Npc.Reply.STOP:t==Temper.WARM?Npc.Reply.SHRUG:Npc.Reply.SHAKE);
        if(provoke) city.life.scenarios.interrupt(n);
        if(!family(n) && t!=Temper.TIMID && h.recentProvokes<2) {
            String answer=null;
            if(g.time-h.defusedAt<120) answer=pick(n,"So much for that apology.","We're doing this again? Already?");
            else if(regard>=.45f || city.relations.partner(n.id))
                answer=pick(n,"I thought we were friends.","That one actually hurt.","You know me better than that.");
            else if(g.time-h.greetedAt<30 && !provoke)
                answer=pick(n,"You were nicer five seconds ago.","That was a short friendship.","So much for hello.");
            else if(t!=Temper.CALM && n.routine!=null && n.routine.onShift(g.state.hourOfDay()) && !provoke)
                answer=pick(n,"I don't get paid enough for this.","Take a number. Complaints start tomorrow.");
            else if(t==Temper.WARM && provoke)
                answer=pick(n,"Is this your whole act?","Save some charm for the rest of town.","You practice that in a mirror?");
            if(answer!=null) {
                say(n,answer);
                outcome(n,provoke?"provoke":"antagonize","insulted");
                return;
            }
        }
        switch (t) {
            case TIMID -> {
                say(n, pick(n, "I-I don't want any trouble!", "Leave me alone!", "Please, just go away."));
                // they leave: away from the player for a while, and they may report a menace
                g.ai.scare(n, g.player);
                if (provoke && !g.city.roles.tight(n.id)) { g.law.crime(g.player, "DISORDERLY", n.id, 0, null, g.state.newRequestId()); outcome(n, "provoke", "fled and reported"); }
                else outcome(n, "antagonize", "left");
            }
            case CALM -> {
                if (!provoke || h.recentProvokes < 2) { say(n, family(n) ? FamilyLine.CALM.get(n,h) : pick(n, "Let's not do this.", "I'm not going to rise to that.", "Have a good day.", "Okay. I'll be going.")); outcome(n, provoke ? "provoke" : "antagonize", "defused"); }
                else if (g.city.roles.tight(n.id)) { say(n, "I'm done talking."); outcome(n, "provoke", "walked off"); g.ai.scare(n, g.player); }
                else { say(n, pick(n, "That's it - I'm calling someone.", "Enough. The police can deal with you.")); g.law.crime(g.player, "DISORDERLY", n.id, 0, null, g.state.newRequestId()); outcome(n, "provoke", "reported"); }
            }
            case HOTHEADED -> {
                if (provoke && (regard < 0 || h.recentProvokes >= 2)) {
                    say(n, family(n) ? FamilyLine.FIGHT.get(n,h) : pick(n, "You want to go? Let's go!", "That's it!", "You asked for this!"));
                    g.ai.provoked(n, g.player);
                    outcome(n, "provoke", "escalated (fight)");
                } else { say(n, family(n) ? FamilyLine.WARN.get(n,h) : pick(n, "Say that again. I dare you.", "You looking for trouble?", "Watch it.", "What did you just say?")); outcome(n, provoke ? "provoke" : "antagonize", "insulted"); }
            }
            default -> {
                if (provoke && h.recentProvokes >= 2 && regard < -0.2f) {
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
        face(n); rpg.render.Faces.react(g, g.player, rpg.render.Faces.Mood.HAPPY, 2.2);
        if (h.mood < -0.4f || city.relations.of(n.id, city.me) <= -0.35f) { say(n, pick(n, "Save it.", "Flattery won't fix this.", "Uh-huh.")); gesture(n, Npc.Reply.SHAKE); outcome(n, "compliment", "rebuffed"); return; }
        if (again) { say(n, pick(n, "You said that already.", "Alright, alright.", "Okay, now you're laying it on thick.")); h.mood -= 0.05f; gesture(n, Npc.Reply.SHRUG); outcome(n, "compliment", "repeated"); return; }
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
        gesture(n, t == Temper.WARM ? Npc.Reply.LAUGH : Npc.Reply.NOD);
        outcome(n, "compliment", "pleased");
    }

    private void defuse(Npc n, History h) {

        if (!busy(n)) face(n);
        Temper t = temper(n);
        boolean fighting = n.fightTarget == g.player.id;
        boolean takes = !fighting || n.cs.lastHurt < g.time - 6 && (t == Temper.CALM || t == Temper.WARM || h.mood > -0.8f);
        if (!takes) { say(n, pick(n, "Too late for sorry!", "Save it!")); outcome(n, "defuse", "refused"); return; }
        h.defusedAt=g.time;
        city.life.space.said(n, -.15f, 0);
        h.recentProvokes=0;
        gesture(n,Npc.Reply.NOD);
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
    private void say(Npc n,String line) {
        History h=of(n);
        if(g.time-n.lastSaid(line)<12 && !family(n) && !police(n) && !busy(n)) {
            line=h.mood<-.1f ? pick(n,"I meant what I said.","You heard me.","I'm done talking.")
                : pick(n,"Still here?","Yeah, I'm listening.","Something else?");
        }
        g.ai.reply(n,line);
        h.spoken++;
        h.lastLine=line;
    }
    /** Give routine activities a short conversational pause. Danger and urgent duties still take priority. */
    private void face(Npc n) { n.lookAt = g.player.id; n.lookUntil = g.time + 3; }
    private boolean knowsCrime(Npc n) { for (var m : n.memories) if (m.subject == city.me && m.crime() && m.confidence >= 0.45f) return true; return false; }
    /** A line chosen with variety: not the one this resident said last time. */
    /** The greeting word for the hour ("Morning", "Afternoon", "Evening"; late at night a plain "Hey"). */
    private String daypart() { double h = g.state.hourOfDay(); return h >= 4 && h < 12 ? "Morning" : h >= 12 && h < 18 ? "Afternoon" : h >= 18 && h < 23 ? "Evening" : "Hey"; }
    private String pick(Npc n, String... lines) {
        History h = of(n);
        int i = (int) Math.floorMod(n.id * 31 + h.spoken * 7 + (long) (g.time * 3), lines.length);
        for(int k=0;k<lines.length;k++) {
            String line=lines[(i+k)%lines.length];
            if(!line.equals(h.lastLine) && g.time-n.lastSaid(line)>=12) return line;
        }
        return lines[i].equals(h.lastLine)?lines[(i+1)%lines.length]:lines[i];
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
            m.put(String.valueOf(e.getKey()), List.of(h.greets, h.antagonizes, h.provokes, (double) h.mood, h.greetedAt - g.time, h.antagonizedAt - g.time, h.provokedAt - g.time, h.introduced,
                    h.spoken,h.lastLine,h.lastAt-g.time,h.defusedAt-g.time,h.complimentedAt-g.time,h.recentProvokes));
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
            if(l.size()>=14) {
                h.spoken=((Number)l.get(8)).intValue(); h.lastLine=String.valueOf(l.get(9));
                h.lastAt=g.time+((Number)l.get(10)).doubleValue();
                h.defusedAt=g.time+((Number)l.get(11)).doubleValue();
                h.complimentedAt=g.time+((Number)l.get(12)).doubleValue();
                h.recentProvokes=((Number)l.get(13)).intValue();
            }
            try { history.put(Long.parseLong(e.getKey()), h); } catch (NumberFormatException ignored) { }
        }
    }
}
