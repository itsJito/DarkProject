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
        if (n.companionOf == city.me) return n.order == rpg.ai.Companions.Order.FOLLOW ? new Klasp.Action(Klasp.Slot.SPECIAL, "wait", "Wait", true, null) : new Klasp.Action(Klasp.Slot.SPECIAL, "follow", "Follow", true, null);
        if (police(n) && g.law.pursued(g.player.id, DevCity.CITY)) return new Klasp.Action(Klasp.Slot.SPECIAL, "surrender", "Surrender", true, null);
        if (g.player.sneaking && behind(n) && !police(n)) {
            Object pick = n.options(g, g.player).stream().filter(o -> o.id().equals("pickpocket-direct")).findFirst().orElse(null);
            if (pick instanceof rpg.interact.Option o) return new Klasp.Action(Klasp.Slot.SPECIAL, "pickpocket", "Pickpocket", o.enabled(), o.reason());
        }
        return switch (key) {
            case "cook", "cook2", "cook3", "cook4" -> new Klasp.Action(Klasp.Slot.SPECIAL, "order", "Order", true, null);
            case "manager", "employee", "employee2", "employee3" -> new Klasp.Action(Klasp.Slot.SPECIAL, "shop", "Shop", true, null);
            case "gunClerk", "gunClerk2", "gunClerk3" -> new Klasp.Action(Klasp.Slot.SPECIAL, "guns", "Shop", true, null);
            case "jeweler", "jeweler2", "jeweler3" -> new Klasp.Action(Klasp.Slot.SPECIAL, "jewels", "Shop", true, null);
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
        if (d == null || d.npc == 0 || d.pauseMenu || d.haggle != null || d.employment != null || d.offer != null) return false;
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
            case "wait" -> city.crew.order(n, rpg.ai.Companions.Order.HOLD, n.x, n.z);
            case "follow" -> city.crew.order(n, rpg.ai.Companions.Order.FOLLOW, 0, 0);
            case "lower" -> { city.loadout.holsterHand(); outcome(n, "lower", "weapon put away"); }
            case "dismiss" -> { city.loadout.holsterHand(); city.events.holdup.dismiss(n); outcome(n, "dismiss", "let go"); }
            default -> { }
        }
        g.state.commit("KlaspIntent", g.player.id, n.id, DevCity.CITY, 0, id + ": " + last);
        city.crew.spoken(n, id);
    }

    private boolean family(Npc n) { return city.roles.has(n.id,dark.role.Roles.Role.MAFIA); }

    /** You run with somebody now. His people say what's up different, and the other side knows whose you are. */
    private String ours(Npc n) {
        var me = city.roles.crew(city.me); var them = city.roles.crew(n.id); if (me == null || them == null || me.suspended || them.suspended) return null;
        return city.roles.sameFamily(n.id, city.me) ? "hi.crew" : me.role.feels(them.role) < 0 ? "hi.rival" : null;
    }

    /** David: every reply on this card lives in data/talk/card.txt now, the Family's too. Whoever typed sixty of 'em in here, I read 'em all, some of 'em slapped. */
    private String line(Npc n, String what) { return city.banter.line("card." + what, n, g.player, true); }

    private void greet(Npc n, History h) {
        h.greets++;
        float regard = city.relations.of(n.id, city.me);
        Temper t = temper(n);
        boolean again = g.time - h.greetedAt < ENGAGED;
        h.greetedAt = g.time;
        city.life.space.said(n, -.05f, 0);
        if (armedVisibly()) { say(n, line(n, "armed")); h.mood -= 0.1f; outcome(n, "greet", "declined (armed)"); return; }
        // whatever's staring them both in the face comes before hello
        var now = Moment.of(g, city, n);
        if (now != null && now.ends()) { if (!busy(n)) face(n); say(n, now.line(g, city, n)); rpg.render.Faces.react(g, n, now.face(n), 3.5); outcome(n, "greet", "moment: " + now.what()); return; }
        if (busy(n)) { say(n, line(n, "busy")); outcome(n, "greet", "ignored (busy)"); return; }
        face(n);
        if (family(n) && city.enforcement.stars() > 0 && knowsCrime(n)) {
            say(n, line(n, "heat"));
            outcome(n, "greet", "declined (police attention)");
            return;
        }
        if(n.intoxication!=null && n.intoxication.strength>.2f) {
            String hi = city.banter.line("card.hi.high", n, g.player, false); say(n, hi != null ? hi : n.intoxication.reply());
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
            say(n, line(n, "cold"));
            outcome(n, "greet", "declined (cold)"); return;
        }
        if (again && h.greets > 2) {
            say(n, line(n, "again"));
            if (h.greets > 4) { h.mood -= 0.05f; city.relations.nudge(n.id, city.me, -0.01f, "a greeting too many"); }
            outcome(n, "greet", "repeated"); return;
        }
        String line = now != null ? now.line(g, city, n) : ours(n) != null ? line(n, ours(n)) : family(n) ? line(n, "hi.family") : police(n) ? line(n, "hi.official") : hello(n, h);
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

    private String hello(Npc n,History h) {
        if(h.defusedAt>g.time-180 && h.defusedAt>h.antagonizedAt)
            return line(n, "hi.truce");
        if(n.grief>.2f) return line(n, "hi.grief");
        if(n.smoking!=null) return line(n, "hi.smoke");
        if(n.leisure==Npc.Leisure.MAP) return line(n, "hi.map");
        if(n.leisure==Npc.Leisure.READ) return line(n, "hi.read");
        if(n.leisure==Npc.Leisure.SELFIE) return line(n, "hi.selfie");
        if(n.routine!=null && n.routine.pet!=null) for(var pet:g.animals.all()) if(pet.owner==n.id && pet.alive && pet.distTo(n)<4)
            return line(n, "hi.pet");
        var dealer=city.market.dealerFor(n);
        if(dealer!=null && dealer.discovered) {
            for(var event:city.market.events) if(event.dealer.equals(dealer.key) && event.active(g.state.minutes) && event.notified) {
                String name=city.market.commodities.get(event.commodity).name();
                if(event.type.equals("DEMAND")) return "Looking for "+name+" today. I'm paying extra.";
                if(city.market.stock(dealer,event.commodity)>0) return "You're in luck. Got more "+name+" in.";
            }
            return line(n, "hi.dealer");
        }
        if(city.relations.partner(n.id)) return line(n, "hi.partner");
        if(city.relations.of(n.id,city.me)>=.45f) return line(n, "hi.friend");
        if(n.rainCover>.2f) return line(n, "hi.wet");
        if(n.fatigue>.7f) return line(n, "hi.tired");
        if(n.routine!=null && "TOURIST".equals(n.routine.visitor)) return line(n, "hi.tourist");
        if(n.routine!=null && n.routine.onShift(g.state.hourOfDay()))
            return line(n, "hi.work");
        return line(n, "hi." + temper(n).name().toLowerCase(java.util.Locale.ROOT));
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
            case LAUGH, DOUBLE -> rpg.render.Faces.Mood.LAUGHING;
            case WAVE, CLAP -> rpg.render.Faces.Mood.HAPPY;
            case NOD, POINT -> rpg.render.Faces.Mood.WARM;
            case WHISPER -> rpg.render.Faces.Mood.SMUG;
            case SHAKE -> rpg.render.Faces.Mood.DISGUSTED;
            case ARGUE -> rpg.render.Faces.Mood.ANGRY;
            case STOP -> rpg.render.Faces.Mood.DETERMINED;
            case SHRUG, WAVEOFF -> rpg.render.Faces.Mood.THINKING;
            case BACKOFF, TURNAWAY -> rpg.render.Faces.Mood.DISGUSTED;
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
            if (!provoke) { say(n, line(n, "cop.warn")); outcome(n, "antagonize", "warned"); }
            else {
                say(n, line(n, "cop.charge"));
                g.law.crime(g.player, "DISORDERLY", n.id, 0, null, g.state.newRequestId());
                outcome(n, "provoke", "charged (disorderly)");
            }
            return;
        }
        if(city.ems.out(n)) {
            say(n,line(n, "medic.busy"));
            outcome(n,provoke?"provoke":"antagonize","kept working");
            return;
        }
        gesture(n,provoke?Npc.Reply.STOP:t==Temper.WARM?Npc.Reply.SHRUG:Npc.Reply.SHAKE);
        if(provoke) city.life.scenarios.interrupt(n);
        if(!family(n) && t!=Temper.TIMID && h.recentProvokes<2) {
            String answer=null;
            if(g.time-h.defusedAt<120) answer=line(n, "insult.truce");
            else if(regard>=.45f || city.relations.partner(n.id))
                answer=line(n, "insult.friend");
            else if(g.time-h.greetedAt<30 && !provoke)
                answer=line(n, "insult.greeted");
            else if(t!=Temper.CALM && n.routine!=null && n.routine.onShift(g.state.hourOfDay()) && !provoke)
                answer=line(n, "insult.work");
            else if(t==Temper.WARM && provoke)
                answer=line(n, "insult.warm");
            if(answer!=null) {
                say(n,answer);
                outcome(n,provoke?"provoke":"antagonize","insulted");
                return;
            }
        }
        switch (t) {
            case TIMID -> {
                say(n, line(n, "insult.timid"));
                // they leave: away from the player for a while, and they may report a menace
                g.ai.scare(n, g.player);
                if (provoke && !g.city.roles.tight(n.id)) { g.law.crime(g.player, "DISORDERLY", n.id, 0, null, g.state.newRequestId()); outcome(n, "provoke", "fled and reported"); }
                else outcome(n, "antagonize", "left");
            }
            case CALM -> {
                if (!provoke || h.recentProvokes < 2) { say(n, line(n, "insult.calm")); outcome(n, provoke ? "provoke" : "antagonize", "defused"); }
                else if (g.city.roles.tight(n.id)) { say(n, "I'm done talking."); outcome(n, "provoke", "walked off"); g.ai.scare(n, g.player); }
                else { say(n, line(n, "insult.report")); g.law.crime(g.player, "DISORDERLY", n.id, 0, null, g.state.newRequestId()); outcome(n, "provoke", "reported"); }
            }
            case HOTHEADED -> {
                if (provoke && (regard < 0 || h.recentProvokes >= 2)) {
                    say(n, line(n, "insult.fight"));
                    g.ai.provoked(n, g.player);
                    outcome(n, "provoke", "escalated (fight)");
                } else { say(n, line(n, "insult.dare")); outcome(n, provoke ? "provoke" : "antagonize", "insulted"); }
            }
            default -> {
                if (provoke && h.recentProvokes >= 2 && regard < -0.2f) {
                    say(n, line(n, "insult.enough")); g.ai.scare(n, g.player); outcome(n, "provoke", "left");
                } else { say(n, line(n, "insult.plain")); outcome(n, provoke ? "provoke" : "antagonize", "insulted"); }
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
        city.crew.spoken(n, "antagonize");
    }
    /** A compliment in conversation: taken by temperament, and worth less each time it is repeated within a few minutes. */
    public void compliment(Npc n) {
        History h = of(n);
        Temper t = temper(n);
        boolean again = g.time - h.complimentedAt < 180;
        h.complimentedAt = g.time;
        face(n); rpg.render.Faces.react(g, g.player, rpg.render.Faces.Mood.HAPPY, 2.2);
        if (h.mood < -0.4f || city.relations.of(n.id, city.me) <= -0.35f) { say(n, line(n, "nice.save")); gesture(n, Npc.Reply.SHAKE); outcome(n, "compliment", "rebuffed"); return; }
        if (again) { say(n, line(n, "nice.again")); h.mood -= 0.05f; gesture(n, Npc.Reply.SHRUG); outcome(n, "compliment", "repeated"); return; }
        city.relations.compliment(n);
        h.mood = Math.min(1, h.mood + 0.1f);
        say(n, switch (t) {
            case WARM -> line(n, "nice.warm");
            case HOTHEADED -> line(n, "nice.hot");
            case CALM -> line(n, "nice.calm");
            case TIMID -> line(n, "nice.timid");
            case OFFICIAL -> line(n, "nice.official");
            case RESERVED -> line(n, "nice.reserved");
        });
        gesture(n, t == Temper.WARM ? Npc.Reply.LAUGH : Npc.Reply.NOD);
        outcome(n, "compliment", "pleased");
    }

    private void defuse(Npc n, History h) {

        if (!busy(n)) face(n);
        Temper t = temper(n);
        boolean fighting = n.fightTarget == g.player.id;
        boolean takes = !fighting || n.cs.lastHurt < g.time - 6 && (t == Temper.CALM || t == Temper.WARM || h.mood > -0.8f);
        if (!takes) { say(n, line(n, "sorry.late")); outcome(n, "defuse", "refused"); return; }
        h.defusedAt=g.time;
        city.life.space.said(n, -.15f, 0);
        h.recentProvokes=0;
        gesture(n,Npc.Reply.NOD);
        if (fighting) { n.fightTarget = 0; n.cs.cancel(); g.ai.calm(n); }
        h.mood = Math.min(0.2f, h.mood + 0.45f);
        h.antagonizedAt = h.provokedAt = -1e9;
        city.relations.nudge(n.id, city.me, 0.04f, "made peace");
        say(n, line(n, "sorry.ok"));
        outcome(n, "defuse", "calmed");
    }

    private void threaten(Npc n, History h) {
        h.mood = -1;
        city.relations.nudge(n.id, city.me, -0.3f, "threatened at gunpoint");
        g.law.crime(g.player, "BRANDISHING", n.id, 0, null, g.state.newRequestId());
        if (police(n)) { say(n, line(n, "gun.cop")); g.ai.provoked(n, g.player); outcome(n, "threaten", "police respond"); return; }
        say(n, line(n, "gun.scared"));
        g.ai.scare(n, g.player);
        outcome(n, "threaten", "fled");
    }

    private void treat(Npc n) {
        var clinic = city.stores.get("clinic");
        if (!hurt()) { say(n, "You look fine to me."); return; }
        if (clinic == null || !city.stores.take(clinic, "trauma_kit", 1)) { say(n, "We're out of kits. Sorry."); return; }
        g.player.restore();
        say(n, line(n, "patched"));
        g.state.commit("PlayerTreated", n.id, g.player.id, DevCity.CITY, 0, "treated by " + n.name + " with a clinic trauma kit");
        outcome(n, "treat", "treated");
    }

    // ------------------------------------------------------------------ helpers
    private void say(Npc n,String line) {
        History h=of(n);
        if(g.time-n.lastSaid(line)<12 && !family(n) && !police(n) && !busy(n)) {
            line=h.mood<-.1f ? line(n, "still.mad")
                : line(n, "still.fine");
        }
        g.ai.reply(n,line);
        h.spoken++;
        h.lastLine=line;
    }
    /** Give routine activities a short conversational pause. Danger and urgent duties still take priority. */
    private void face(Npc n) { n.lookAt = g.player.id; n.lookUntil = g.time + 3; }
    private boolean knowsCrime(Npc n) { for (var m : n.memories) if (m.subject == city.me && m.crime() && m.confidence >= 0.45f) return true; return false; }
    /** A line chosen with variety: not the one this resident said last time. */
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
