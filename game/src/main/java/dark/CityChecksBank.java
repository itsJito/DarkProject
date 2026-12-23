package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.checking;
import static dark.CityChecks.drain;
import static dark.CityChecks.fixture;
import static dark.CityChecks.g;
import static dark.CityChecks.pocket;
import static dark.CityChecks.savings;
import static dark.CityChecks.t;

import dark.ai.Residents;
import dark.econ.Money;
import dark.world.DevCity;
import java.util.Map;
import rpg.ai.Npc;

/** A skint newcomer and the bank: opening accounts, picking what to pay with, and the fees that follow you about. */
final class CityChecksBank {
    private CityChecksBank() {}

    /** Off the boat: $100, no account, fees and wages turning up before there's anywhere to put them. */
    static void banking() {
        t.section("The bank");
        t.need("the calendar starts on Sunday, June 3, 2007 (" + g.state.dateText() + ")", new rpg.state.WorldState().dateText().equals("Sunday, June 3, 2007"));
        Money m = c.money;
        Map<String, Object> kept = m.save();
        Money.Route paying = m.payWith;
        long cash = pocket(), bank = checking(), saved = savings();
        drain(Money.pocket(c.me)); drain(Money.checking(c.me)); drain(Money.savings(c.me));
        var fresh = new java.util.LinkedHashMap<>(kept);
        fresh.put("unopened", java.util.List.of(c.me)); fresh.put("savings", java.util.List.of()); fresh.put("debts", java.util.List.of()); fresh.put("claims", java.util.List.of()); fresh.remove("payWith");
        m.load(fresh);
        fixture(Money.pocket(c.me), 100);

        var place = DevCity.placeOrNull("bank");
        t.need("there's a bank in town", place != null);
        if (place == null) return;
        CityChecksEvents.hour(11);
        Npc teller = (Npc) g.actor(Residents.id("teller"));
        float[] at = place.point("teller"), front = place.point("customer");
        double end = g.time + 90;
        while (g.time < end && !place.inside(teller.x, teller.z)) t.frames(30);
        if (!place.inside(teller.x, teller.z)) g.teleport(teller, at[0], at[1], at[2]);
        g.teleport(g.player, front[0], front[1], front[2]);
        g.controller.snapTo((float) Math.atan2(-(at[0] - front[0]), -(at[2] - front[2])));
        t.frames(60); t.shot("bank-counter");
        t.need("somebody's serving at eleven in the morning (" + c.services.noTeller() + ")", c.services.noTeller() == null);

        t.need("no account: nothing goes in and nothing comes out", !m.deposit(c.me, 20).ok() && !m.withdraw(c.me, 1).ok() && !m.openSavings(c.me).ok() && pocket() == 100);
        var wage = m.wage("biz:store", c.me, 100, 100, Money.Route.CHECKING, "a day's work", c.ledger.newEvent());
        t.need("a wage due to Checking waits at the employer", wage.settled() == 0 && wage.unpaid() == 100 && checking() == 0 && pocket() == 100);
        long paid = m.charge(c.me, "pub:clinic", 100, "hospital recovery fee", c.ledger.newEvent());
        long later = m.charge(c.me, dark.econ.Tax.TREASURY, 150, "arrest fee", c.ledger.newEvent());
        t.need("with nothing in the bank both fees are owed, $250", paid == 0 && later == 0 && m.owes(c.me) == 250 && pocket() == 100);

        long trust = c.ledger.balance(Money.BANK);
        c.services.bank();
        t.frames(4); t.shot("bank-dialog"); g.ui.closeAll(); t.frames(2);
        t.need("$50 cash opens Checking and the waiting wage lands ($" + checking() + ")", m.openChecking(c.me).ok() && pocket() == 50 && c.ledger.balance(Money.BANK) == trust + 50 && checking() == 94);
        t.need("it only opens once", !m.openChecking(c.me).ok() && pocket() == 50);
        t.need("Savings wants $500 in Checking", !m.openSavings(c.me).ok() && savings() == 0);

        long civic = c.ledger.balance("pub:clinic");
        t.need("part of a fee paid: the oldest first, the rest still owed", m.payDebts(c.me, 60).ok() && c.ledger.balance("pub:clinic") == civic + 60 && m.owes(c.me) == 190 && checking() == 34);
        t.need("more than Checking holds is refused", !m.payDebts(c.me, 190).ok() && m.owes(c.me) == 190);
        Map<String, Object> mid = m.save();
        m.load(mid);
        t.need("a save keeps the account and what's owed", m.checkingOpen(c.me) && m.owes(c.me) == 190);
        fixture(Money.checking(c.me), 1000);
        t.need("the rest paid off", m.payDebts(c.me, 190).ok() && m.owes(c.me) == 0 && m.debts.isEmpty() && checking() == 844);
        t.need("Savings opens with $500 out of Checking", m.openSavings(c.me).ok() && savings() == 500 && checking() == 344);

        // what pays for what
        t.need("cash first, Checking when the cash runs short", m.payWith == null && m.payLabel().equals("Cash") && m.routeFor(20) == Money.Route.POCKET && m.routeFor(300) == Money.Route.CHECKING);
        long p = pocket(), k = checking();
        m.payWith = Money.Route.POCKET;
        t.need("told cash, it's cash", m.retail(c.me, "biz:store", 10, "a sandwich", c.ledger.newEvent()).ok() && pocket() == p - 10 && checking() == k);
        t.need("short of cash it's refused, not taken from Checking", !m.retail(c.me, "biz:store", 200, "test goods", c.ledger.newEvent()).ok() && pocket() == p - 10 && checking() == k);
        m.payWith = Money.Route.CHECKING;
        t.need("told Checking, it's Checking", m.retail(c.me, "biz:store", 10, "a sandwich", c.ledger.newEvent()).ok() && pocket() == p - 10 && checking() == k - 10);
        m.payWith = Money.Route.POCKET;
        fixture(Money.pocket(c.me), 3000);
        t.need("a grand or more is Checking whatever they want", !m.retail(c.me, "biz:store", 1200, "test goods", c.ledger.newEvent()).ok() && m.routeFor(1000) == Money.Route.CHECKING);
        g.ui.openScreen(new dark.ui.CounterScreen(g, "store")); t.frames(4); t.shot("bank-pay-choice"); g.ui.closeAll(); t.frames(2);
        CityChecksEvents.hour(18);
        t.need("shut at six in the evening", c.services.noTeller() != null);

        m.load(kept); m.payWith = paying;
        drain(Money.pocket(c.me)); drain(Money.checking(c.me)); drain(Money.savings(c.me));
        fixture(Money.pocket(c.me), cash); fixture(Money.checking(c.me), bank); fixture(Money.savings(c.me), saved);
    }
}
