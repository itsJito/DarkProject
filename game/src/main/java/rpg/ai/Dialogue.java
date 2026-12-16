package rpg.ai;

import rpg.Rpg;
import rpg.ui.Dialog;

/**
 * What residents say outside the city's own conversations (dark.Services owns talking to the player): a witness being
 * leaned on, and the small talk two people trade in passing - news of what really happened near them first, then the
 * weather, the hour, their work and how they are.
 */
public final class Dialogue {
    private final Rpg g;

    public Dialogue(Rpg g) { this.g = g; }

    public Dialog talk(Npc n) {
        n.conversations++;
        // a witness being leaned on answers that first; everyone else is a resident of the city: their role's offers, the
        // services they run, the relationship (compliment, insult, provocation) through the city's conversation
        if (rpg.law.WitnessInfluence.pending(g, n) != null) return witness(n);
        return g.city.services.talk(n);
    }

    public Dialog witness(Npc n) {
        var memory = rpg.law.WitnessInfluence.pending(g, n);
        Dialog d = new Dialog(n.name, "I saw what happened. Why should I keep it from the police?"); d.npc = n.id; d.standoff = true;
        if (memory != null) {
            d.choice("Please don't report me.", () -> appeal(n, "witness_persuade"));
            d.choice("Keep quiet, or you'll regret it.", () -> appeal(n, "witness_threaten"));
            int price = rpg.law.WitnessInfluence.price(g, memory);
            d.choice("Would $" + price + " persuade you to keep quiet?", () -> appeal(n, "witness_bribe"));
        }
        d.closeChoice("Never mind.", () -> { }); return d;
    }

    private void appeal(Npc n, String method) {
        var result = rpg.law.WitnessInfluence.attempt(g, n, g.player, method, g.state.newRequestId());
        Dialog response = new Dialog(n.name, result.reason()); response.npc = n.id; response.standoff = true;
        response.closeChoice("Leave.", () -> { }); g.ui.dialog(response);
    }

    private String pick(Npc n, String... lines) { return lines[Math.floorMod(n.conversations + (int) n.id + (int) (g.state.minutes / 1440), lines.length)]; }

    /** A line of who they are: what the day is like for one of them. */
    private String calling(Npc n) {
        return switch (n.role) {
            case MERCHANT -> pick(n, "Slow day. Could be worse.", "Stock came in this morning. Half of it's wrong, as usual.", "Customers all morning, and not one of them buying.");
            case LAWMAN -> pick(n, "Quiet shift so far. Let's keep it that way.", "Paperwork's the real job. The rest is driving around.", "Another double. I've forgotten what my couch looks like.");
            case GUARD -> pick(n, "Long shift.", "Nothing to report. That's how I like it.", "Coffee's the only thing keeping me upright.");
            case WORKER -> pick(n, "Orders are orders.", "Hurry up and wait. Same as always.", "Can't say much. You know how it is.");
            case HEALER -> pick(n, "Three calls back to back. I haven't sat down since noon.", "Rough night on shift. Don't ask.", "Drink some water today. Doctor's orders.");
            case BEGGAR -> pick(n, "Cold one last night.", "People walk right past. Like I'm not here.", "Shelter was full again.");
            case MUGGER -> pick(n, "Mind your own business.", "What are you looking at?", "Keep walking.");
            case CONTACT -> pick(n, "Keep your voice down.", "Not here. Too many ears.", "You didn't see me today.");
            default -> pick(n, "Same old, same old.", "Can't complain. Well, I could.", "Just trying to get through the week.", "Rent's due again. Where does it go?");
        };
    }

    private String weatherTalk(Npc n) {
        var w = g.timeSystem == null ? null : g.timeSystem.weather;
        if (w == null) return null;
        if (w.snow > 0.3f) return pick(n, "Snow again. My feet haven't been warm in a week.", "Watch the ice on the steps.");
        if (w.rain > 0.5f) return pick(n, "This rain won't quit.", "Forgot my umbrella. Of course.", "Get under a roof, you'll catch your death.");
        if (w.fog > 0.4f) return pick(n, "Can't see a thing in this fog.", "Fog like this, anyone could walk right up on you.");
        if (w.wind > 0.6f) return pick(n, "Hold onto your hat.", "Wind's got teeth today.");
        return null;
    }

    private String hourTalk(Npc n) {
        double h = g.state.hourOfDay();
        if (h < 9) return pick(n, "Early start for you too?", "Morning. Not my best hour.");
        if (h < 13) return pick(n, "Half the day gone already.", "Busy morning.");
        if (h < 18) return pick(n, "Long afternoon.", "The day's dragging.");
        if (h < 22) return pick(n, "Getting dark already.", "Evening already. Where did the day go?");
        return pick(n, "It's late to be out.", "Shouldn't you be in bed?");
    }

    /**
     * What two residents say to each other in passing: news of a crime first, then whatever is on their minds - the
     * weather, their work, the day.
     */
    public String smallTalk(Npc n, Npc other) {
        for (Memory m : n.memories) if (m.crime() && m.subject != other.id) return pick(n, "Did you hear? " + g.nameOf(m.subject) + " - " + rpg.law.Law.crimeWord(m.kind) + "!", "Word is " + g.nameOf(m.subject) + " did it. The " + rpg.law.Law.crimeWord(m.kind) + ".", "You heard about " + g.nameOf(m.subject) + "?");
        String weather = weatherTalk(n);
        if (weather != null && (n.id + other.id) % 2 == 0) return weather;
        return switch ((int) Math.floorMod(n.id * 31 + other.id + (long) (g.state.minutes / 30), 5)) {
            case 1 -> hourTalk(n);
            case 2 -> pick(n, "How's the family, " + other.name + "?", "Good to see you, " + other.name + ".", "Still alive, " + other.name + "?");
            // what has really happened near them, how they are themselves, what the other is about
            case 3 -> { String s = gossip(n, other); if (s == null) s = needTalk(n); yield s != null ? s : calling(n); }
            default -> calling(n);
        };
    }

    /**
     * A piece of gossip from the world as it is: the latest thing that happened where they live that they would have
     * heard of, told their way (a mugger relishes what the honest deplore), or what the other one is visibly about. Null
     * when there is nothing.
     */
    String gossip(Npc n, Npc other) {
        boolean outlaw = ZonePolicy.outlaw(n);
        double since = g.state.minutes - 360;
        int k = (int) Math.floorMod(n.id + other.id + (long) (g.state.minutes / 20), 3);
        for (var e : g.state.recent(160)) {
            if (e.gameMinutes() < since) continue;
            String j = e.jurisdiction();
            if (j != null && !j.equals(n.homeJurisdiction) && !j.equals(rpg.world.Places.jurisdiction(n.x, n.z))) continue;
            if (e.actor() == n.id || e.actor() == other.id && k != 0) continue;
            String line = eventLine(n, e, outlaw);
            if (line != null && k-- <= 0) return line;
        }
        if (other.hp < other.maxHp() * 0.5f) return pick(n, "You're hurt, " + other.name + ". What happened?", "Jeez, " + other.name + ", sit down a minute.");
        return null;
    }

    /** One event of the world in a person's words (their manner by who they are), or null if it is nothing to talk of. */
    String eventLine(Npc n, rpg.state.DomainEvent e, boolean outlaw) {
        String pl = e.payload() == null ? "" : e.payload().toLowerCase(java.util.Locale.ROOT);
        String who = e.actor() == 0 ? "someone" : g.nameOf(e.actor());
        return switch (e.type()) {
            case "Broken" -> outlaw ? "Somebody cracked open a " + pl + ". Wish I'd got there first." : pick(n, "Somebody smashed up a " + pl + ". Bits everywhere.", "A " + pl + " got broken open. Thieves, probably.");
            case "FurnitureWrecked" -> pick(n, "I heard " + who + " smashed up a " + pl + ". Who does that?", "There's a wrecked " + pl + " somewhere around here. Someone's got a temper.");
            case "FireLit" -> pick(n, "Somebody's got a fire going. You can smell it.", "Smoke's up - someone's lit a fire.");
            case "AnimalBorn" -> pick(n, "There's a new litter around here somewhere.", "Something just had young nearby. Cute, I guess.");
            case "GlassBroken" -> pick(n, "Someone put a window through. Glass all over the street.", "Did you hear that crash? A window went.");
            case "ItemTaken" -> e.payload() != null && e.payload().contains("carried off by") ? pick(n, "Stuff keeps going missing around here.", "Somebody made off with a load of goods, I heard.") : null;
            default -> null;
        };
    }

    /** What their own state makes them say: hungry, hurt, rich or broke, up late. Null when they are well. */
    String needTalk(Npc n) {
        if (n.hunger > 0.75f) return pick(n, "I'm starving. Haven't eaten all day.", "My stomach's been growling since noon.");
        if (n.hp < n.maxHp() * 0.5f) return pick(n, "I'm not right - I took a knock.", "Everything hurts today.");
        if (g.city.money.pocketOf(n.id) < 5 && n.role != Npc.Role.MUGGER) return pick(n, "I'm broke till payday.", "Money's tight. Tighter than usual.");
        if (g.city.money.pocketOf(n.id) > 300) return pick(n, "Work's been good to me lately.", "Can't complain - got a little money put by.");
        double h = g.state.hourOfDay();
        if (h >= 21 || h < 5) return pick(n, "I should be in bed.", "Late. I'm dead on my feet.");
        return null;
    }
}
