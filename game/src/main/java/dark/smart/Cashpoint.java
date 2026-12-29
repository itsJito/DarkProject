package dark.smart;

import dark.City;
import java.util.List;
import rpg.Rpg;
import rpg.actor.Actor;
import rpg.ai.Npc;
import rpg.objects.Furniture;

/** Chris: a cash machine is a counter with nobody behind it, so it gets the same line as Simon's bar. Fewer glasses, same faces. */
final class Cashpoint implements Counters.Serving {
    /** What they like to keep on them, and how much it takes before they'd rather the bank worried about it. */
    static final long KEEP = 60, TOO_MUCH = 200;
    private final Rpg g; private final City city; private final Furniture f;
    Cashpoint(Rpg g, City city, Furniture f) { this.g = g; this.city = city; this.f = f; }
    @Override public boolean self() { return true; }
    @Override public String shut() { return city.smart.wrecked(f) || g.wreckage != null && g.wreckage.damaged(f) ? "Broken" : null; }
    @Override public List<Npc> staff() { return List.of(); }
    @Override public float makes(Actor who) { return 5.2f; }
    /** The money moves when the hand's on the keys. Whatever happens to him after that, it's happened. */
    @Override public boolean begin(Npc nobody, Actor who) { city.smart.press(who, f, () -> move((Npc) who)); return true; }
    @Override public boolean serve(Npc n) { return true; }
    @Override public void player() { city.smart.work(f, () -> { String no = shut(); if (no != null) city.notices.refuse(no); else city.services.atm(); }); }
    @Override public boolean busy(Actor who) { return city.smart.holds(f); }

    /** Out if they're short, in if they're flush. Null: no reason to be stood here. */
    static Long wants(City city, Npc n) {
        var m = city.money; if (!m.checkingOpen(n.id)) return null; long cash = m.pocketOf(n.id), bank = m.checkingOf(n.id);
        if (cash < 40 && bank >= 60) return Math.min(100, bank / 20 * 20);
        return cash >= TOO_MUCH ? -(cash - KEEP) / 20 * 20 : null;
    }
    private void move(Npc n) {
        Long want = wants(city, n);
        boolean ok = want != null && (want > 0 ? city.money.withdraw(n.id, want) : city.money.deposit(n.id, -want)).ok();
        if (!ok) g.ai.say(n, "Declined? Come on.");
        else { g.state.commit("CashMachine", n.id, f.id, f.jurisdiction(), 0, n.name + (want > 0 ? " took out $" + want : " paid in $" + -want)); if (g.sfx != null) g.sfx.play("coins", f.x, f.floor + 1.1f, f.z, .3f); }
    }
}
