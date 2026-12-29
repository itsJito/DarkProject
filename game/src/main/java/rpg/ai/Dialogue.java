package rpg.ai;

import rpg.Rpg;
import rpg.ui.Dialog;

/**
 * Talking to you: a witness getting leaned on first, then whatever the city's got. What folks say to each other lives in
 * dark.talk now. Hoodie, that was sixty lines of rain and rent in here, and it's all in street.txt where you can get at it.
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
            d.choice("Plead", () -> appeal(n, "witness_persuade"));
            d.choice("Threaten", () -> appeal(n, "witness_threaten"));
            int price = rpg.law.WitnessInfluence.price(g, memory);
            d.choice("Bribe $" + price, () -> appeal(n, "witness_bribe"));
        }
        d.closeChoice("Never mind", () -> { }); return d;
    }

    private void appeal(Npc n, String method) {
        var result = rpg.law.WitnessInfluence.attempt(g, n, g.player, method, g.state.newRequestId());
        Dialog response = new Dialog(n.name, result.reason()); response.npc = n.id; response.standoff = true;
        response.closeChoice("Leave", () -> { }); g.ui.dialog(response);
    }
}
