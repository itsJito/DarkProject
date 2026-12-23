package dark;

import static dark.CityChecks.*;

import dark.econ.Money;
import dark.role.Contracts;
import dark.role.Contracts.Contract;
import dark.role.Contracts.Grievance;
import dark.role.Contracts.Standing;
import dark.role.Contracts.State;
import dark.role.Roles;
import dark.world.DevCity;
import java.util.*;
import rpg.SaveSystem;
import rpg.ai.Npc;
import rpg.item.ItemDef;
import rpg.item.ItemStack;
import rpg.ui.Dialog;

/** Paid work. CITY_ONLY=contracts,contractHit,contractYou */
final class CityChecksContracts {
    private CityChecksContracts() {}
    private static Contracts k() { return c.contracts; }
    private static long held() { return c.ledger.balance(Contracts.ESCROW); }
    private static boolean has(Dialog d, String s) { return d != null && d.choices.stream().anyMatch(q -> q.label().startsWith(s)); }
    private static Dialog talk(Npc n) { Dialog d = new Dialog("", ""); k().talk(d, n); return d; }
    /** Somebody real with nobody watching over them. */
    private static List<Npc> anyone(int many) { List<Npc> l = new ArrayList<>(); for (Npc n : g.npcs) if (l.size() < many && n.loaded && n.routine != null && !n.watch() && !n.soldier && k().offLimits(n.id) == null && !c.roles.tight(n.id) && c.roles.role(n.id) == Roles.Role.CIVILIAN && !dark.life.Recovery.protectedResident(n)) l.add(n); return l; }
    private static void fund(Npc n, long most) { long has = c.money.checkingOf(n.id); if (has < most) c.ledger.transfer(c.ledger.accounts().stream().filter(a -> a.external).findFirst().get().id, Money.checking(n.id), most - has, "check", c.ledger.newEvent()); }
    private static void gun(Npc n) { n.inv.add(new ItemStack(dark.item.CityItems.PISTOL, 1)); g.state.mint(dark.item.CityItems.PISTOL, 1); var i = new ItemStack(dark.item.CityItems.PISTOL, 1); i.charges = dark.item.Guns.magazine(i); if (n.eq.get(ItemDef.Slot.MAIN) == null) n.eq.set(ItemDef.Slot.MAIN, i); g.state.mint(dark.item.CityItems.PISTOL, 1); }
    private static void later(double hours) { double to = g.state.minutes + hours * 60; while (g.state.minutes < to) { g.state.minutes = Math.min(to, g.state.minutes + 30); g.time += 1; k().update(); } }

    static void contracts() {
        t.section("Contracts: who, why and how much");
        CityChecksEvents.bind(); CityChecksEvents.hour(13); g.ui.console.core.set("ai_disabled", "1"); g.state.minutes += 0;
        t.need("nobody asks you anything till you say so", !k().available && k().contracts.isEmpty()); t.frames(60);
        t.need("it's in the opportunities", has(c.services.capture(c.services::opportunitiesView), "Contract work: Off"));
        k().available = true; for (int i = 0; i < 120 && k().contracts.isEmpty(); i++) t.frames(1);
        Contract a = k().contracts.isEmpty() ? null : k().contracts.getFirst(); t.need("say you're listening and somebody turns up with a job", a != null && a.intro && a.offered == c.me && a.state == State.REQUESTED); if (a == null) return;
        Npc boss = (Npc) g.actor(a.by), mark = (Npc) g.actor(a.subject); Grievance why = k().grievance(a.grievance);
        t.need("real people, a real reason, and they can pay (" + boss.name + " wants " + mark.name + ")", boss.alive && mark.alive && why != null && why.severity >= 3 && Math.max(c.money.checkingOf(boss.id), c.money.pocketOf(boss.id)) >= 500 && a.amount == 500);
        t.need("you can see who to talk to, not who it's about", has(c.services.capture(c.services::opportunitiesView), "Contract - see " + boss.name) && c.services.capture(c.services::opportunitiesView).choices.stream().noneMatch(q -> q.label().contains(g.nameOf(a.subject))));
        t.need("they'll talk about it to your face", has(talk(boss), "The job") && !has(talk(mark), "The job"));
        long all = c.ledger.internalTotal(), cash = c.money.pocketOf(c.me);
        t.need("you take it", k().accept(a, c.me) == null && a.state == State.ACTIVE); t.need("the money's put aside and nobody made any (" + held() + ")", held() == 500 && c.ledger.internalTotal() == all && c.money.pocketOf(c.me) == cash);
        t.need("one at a time", k().accept(a, c.me) != null && k().mine() == a); t.need("three days", Math.abs(a.due - g.state.minutes - 72 * 60) < 5);
        t.need("it's in the journal", has(c.services.capture(c.services::journalView), "Contract: " + mark.name));
        // saved halfway
        new SaveSystem(g).save(SaveSystem.slot("city-contracts")); new SaveSystem(g).load(SaveSystem.slot("city-contracts")); t.frames(5);
        Contract b = k().mine(); t.need("still yours after a save, same money, same clock", b != null && b.id == a.id && b.amount == 500 && Math.abs(b.due - a.due) < 1 && held() == 500 && k().available && k().grievance(b.grievance) != null); if (b == null) return;
        boss = (Npc) g.actor(b.by); mark = (Npc) g.actor(b.subject);
        k().died(mark, c.me); t.need("done, and paid once (" + (c.money.pocketOf(c.me) - cash) + ")", b.state == State.COMPLETED && c.money.pocketOf(c.me) == cash + 500 && held() == 0);
        k().died(mark, c.me); t.need("not twice", c.money.pocketOf(c.me) == cash + 500 && k().records.get(c.me).done == 1);
        t.need("nobody pays for the same one again this soon", k().offLimits(mark.id) != null);
        t.need("the first job only comes round once", c.flags.has("contracts.intro"));

        // the ways it doesn't work out
        var l = anyone(8); t.need("people to do it with (" + l.size() + ")", l.size() == 8); Npc payer = l.get(0); fund(payer, 9000); long[] acc = {c.money.checkingOf(payer.id)}; int i = 1;
        Contract x = k().request(k().hold(9001, payer.id, l.get(i).id, "MURDER", 4, 1), "", payer.id, 1500); k().accept(x, c.me); k().died(l.get(i), l.get(7).id);
        t.need("somebody else got them: no pay, money back", x.state == State.INVALIDATED && c.money.checkingOf(payer.id) == acc[0] && held() == 0);
        x = k().request(k().hold(9002, payer.id, l.get(++i).id, "MURDER", 4, 1), "", payer.id, 1500); k().accept(x, c.me); later(73); t.need("run out the clock: money back (" + x.outcome + ")", x.state == State.EXPIRED && c.money.checkingOf(payer.id) >= acc[0] && held() == 0);
        long bal = c.money.checkingOf(payer.id); x = k().request(k().hold(9003, payer.id, l.get(++i).id, "MURDER", 4, 1), "", payer.id, 1500); k().accept(x, c.me); k().end(x, State.CANCELLED, "you backed out"); t.need("back out: money back", c.money.checkingOf(payer.id) == bal && held() == 0 && k().mine() == null);
        x = k().request(k().hold(9004, payer.id, l.get(++i).id, "MURDER", 4, 1), "", payer.id, 1500); t.need("nobody takes money to kill themselves, or for their own job", k().accept(x, l.get(i).id) != null && k().accept(x, payer.id) != null); k().end(x, State.CANCELLED, "check");
        Npc poor = l.get(6); long gone = Math.max(c.money.checkingOf(poor.id), 0); if (gone > 0) c.ledger.transfer(Money.checking(poor.id), "biz:bank", gone, "check", c.ledger.newEvent()); long pk = c.money.pocketOf(poor.id); if (pk > 0) c.ledger.transfer(Money.pocket(poor.id), "biz:bank", pk, "check", c.ledger.newEvent());
        x = k().request(k().hold(9005, poor.id, l.get(5).id, "MURDER", 4, 1), "", poor.id, 500); t.need("no money, no deal", k().accept(x, c.me) != null && !x.state.open() && held() == 0);
        t.need("not the people the town can't do without", k().offLimits(CityChecks005.res("medic").id) != null && k().offLimits(CityChecks005.res("officer").id) != null);

        // a crew
        k().available = false;
        for (String id : List.of("kinfolk", "demonios", "yakuza", "mafia")) {
            Roles.Org o = c.roles.orgs.get(id); if (o == null) { t.need(id + " exists", false); continue; }
            Npc low = null; for (long m : o.members) if (g.actor(m) instanceof Npc n && n.alive && m != o.leader && (low == null || c.roles.record(m, o.template).rank < c.roles.record(low.id, o.template).rank)) low = n;
            if (low == null) { t.need(id + " has people", false); continue; }
            var v = anyone(3); if (c.ledger.balance(o.treasury) < 6000) c.ledger.transfer(c.ledger.accounts().stream().filter(q -> q.external).findFirst().get().id, o.treasury, 6000, "check", c.ledger.newEvent()); long had = c.ledger.balance(o.treasury);
            Grievance small = k().hold(9100 + id.hashCode() % 50, low.id, v.get(0).id, "DISORDERLY", 1, 1), blind = k().hold(9200 + id.hashCode() % 50, low.id, 0, "MURDER", 4, 0), big = k().hold(9300 + id.hashCode() % 50, low.id, v.get(1).id, "MURDER", 4, 1);
            later(1.1); t.need(id + ": it goes up the chain", big.standing != Standing.OPEN && big.org.equals(o.id)); if (big.standing == Standing.WARNED || big.standing == Standing.SANCTIONED) big.standing = Standing.REPORTED;
            for (Contract q : List.copyOf(k().contracts)) if (q.org.equals(o.id)) k().end(q, State.CANCELLED, "check"); later(1.1); for (Contract q : List.copyOf(k().contracts)) if (q.org.equals(o.id)) k().end(q, State.CANCELLED, "check"); big.standing = Standing.REPORTED;
            t.need(id + ": not over an insult, and not without a name", k().sanction(small, o, o.leader) != null && k().sanction(blind, o, o.leader) != null); t.need(id + ": not on a nobody's word", k().sanction(big, o, low.id) != null);
            for (int h = 0; h < 3 && k().moved(o.id); h++) later(1); for (Contract q : List.copyOf(k().contracts)) if (q.org.equals(o.id)) k().end(q, State.CANCELLED, "check"); big.standing = Standing.REPORTED; long before = c.ledger.balance(o.treasury);
            String no = k().sanction(big, o, o.leader); Contract h = k().contracts.stream().filter(q -> q.org.equals(o.id) && q.state.open()).findFirst().orElse(null);
            t.need(id + ": the boss says so and it's done (" + no + ")", no == null && h != null && k().moved(o.id)); if (h == null) continue;
            t.need(id + ": from their own money (" + h.state + " " + g.nameOf(h.who) + ")", h.who == 0 || c.ledger.balance(o.treasury) == before - h.amount && held() >= h.amount); t.need(id + ": one at a time", k().sanction(big, o, o.leader) != null);
            k().end(h, State.CANCELLED, "check"); t.need(id + ": and it all comes back", c.ledger.balance(o.treasury) == before);
        }
        t.need("nothing left in the pot", held() == 0);

        // yours
        Npc hand = anyone(12).getLast(), enemy = anyone(12).get(4); gun(hand); boolean would = k().wouldDo(hand, "");
        t.need("no reason, no contract", !has(talk(hand), "Request contract")); Grievance mine = k().hold(9400, c.me, enemy.id, "ARMED_ASSAULT", 4, 1); System.out.println("    (contracts) " + hand.name + " " + hand.routine.trait + " would " + would);
        if (!would) for (Npc n : g.npcs) if (n.loaded && n.routine != null && !n.watch() && n != enemy) { if (c.roles.role(n.id) == Roles.Role.CIVILIAN && Set.of("restless", "proud", "gruff", "smooth", "eager").contains(n.routine.trait) && !c.roles.tight(n.id)) { hand = n; gun(n); break; } }
        t.need("with one, somebody who'd do it will hear you out", has(talk(hand), "Request contract")); c.relations.nudge(hand.id, c.me, .9f, "check");
        long need = 5000 - c.money.pocketOf(c.me); if (need > 0) c.ledger.transfer(c.ledger.accounts().stream().filter(q -> q.external).findFirst().get().id, Money.pocket(c.me), Math.min(need, c.money.room(c.me, Money.Route.POCKET)), "check", c.ledger.newEvent()); long mc = c.money.pocketOf(c.me);
        String said = k().commission(mine, hand, 5000); Contract y = k().contracts.stream().filter(q -> q.by == c.me && q.state.open()).findFirst().orElse(null); t.need("they take your money (" + said + ")", y != null && y.who != 0 && c.money.pocketOf(c.me) == mc - 5000 && held() == 5000);
        if (y != null) { k().end(y, State.CANCELLED, "called off"); t.need("call it off, get it back", c.money.pocketOf(c.me) == mc && held() == 0); }
        t.need("the books balance (" + c.ledger.reconcile() + ")", c.ledger.reconcile() == null || c.ledger.reconcile().isEmpty());
        g.ui.console.core.set("ai_disabled", "0");
    }

    /** Puts two of them on a clear bit of pavement a way apart. */
    private static float[] stage(Npc a, Npc b, float apart) { float[] p = CityChecks005.clearSpot(DevCity.spawnX, DevCity.spawnZ, 4, 6); for (Npc n : new Npc[]{a, b}) if (n != null) { n.duty = null; n.fightTarget = 0; n.fearOf = 0; n.hp = n.maxHp(); } g.teleport(a, p[0], DevCity.FLOOR, p[1] - apart); if (b != null) g.teleport(b, p[0], DevCity.FLOOR, p[1]); return p; }
    private static void look(Npc n, String shot) { g.reviewCam = CityChecksEvents.near(n, 3.6f); t.shot("contract-" + shot); g.reviewCam = null; }

    static void contractHit() {
        t.section("Contracts: one of them goes to work");
        CityChecksEvents.bind(); CityChecksEvents.hour(15); g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3); var l = anyone(3); Npc payer = l.get(0), hand = l.get(1), mark = l.get(2); fund(payer, 2000); gun(hand);
        c.factionOps.deathDay = -1; float[] p = stage(hand, mark, 26); float[] me = CityChecks005.clearSpot(p[0] + 14, p[1], 1, 1); g.teleport(g.player, me[0], DevCity.FLOOR, me[1]); long paid = c.money.pocketOf(hand.id);
        Contract x = k().request(k().hold(9501, payer.id, mark.id, "MURDER", 4, 1), "", payer.id, 500); t.need("taken", k().accept(x, hand.id) == null);
        double start = g.time; String last = ""; boolean walked = false, shot = false; int f = 0;
        while (g.time - start < 150 && x.state.open()) {
            t.frames(1); if (hand.duty != null && hand.duty.why.equals("looking for somebody") && !walked) { walked = true; t.frames(40); look(hand, "01-looking"); }
            if (x.engaged() && !shot) { shot = true; look(hand, "02-found"); } if (x.engaged() && f++ % 90 == 60 && f < 400) look(hand, "03-at-it-" + f);
            for (Npc n : new Npc[]{hand, mark}) if (n.speech != null && !last.contains(n.speech)) { last += n.speech; System.out.printf("      [%5.1f] %s: %s%n", g.time - start, n.name, n.speech); }
        }
        for (String s : k().log) System.out.println("      (contracts) " + s); System.out.println("      (contracts) " + x.state + ", " + x.outcome + ", " + hand.name + " alive " + hand.alive + ", " + mark.name + " alive " + mark.alive + " dead " + c.recovery.dead.contains(mark.id));
        t.need("they go looking", walked || x.engaged() || x.outcome.length() > 0); t.need("they find them and it starts", shot); t.need("it ends one way or the other (" + x.outcome + ")", !x.state.open());
        t.need("paid if they did it, not if they didn't", x.state == State.COMPLETED ? c.recovery.dead.contains(mark.id) && c.money.pocketOf(hand.id) >= paid + 500 : c.money.pocketOf(hand.id) <= paid + 5); t.need("nothing left in the pot", held() == 0);
        if (x.state == State.COMPLETED) t.need("that's the day's one", c.factionOps.deathDay == Math.floor(g.state.minutes / 1440)); if (mark.alive == false) look(hand, "04-after");
    }
    static void contractYou() {
        t.section("Contracts: somebody paid for you");
        CityChecksEvents.bind(); CityChecksEvents.hour(16); g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3); c.enforcement.devWanted(0); g.ui.closeAll(); c.factionOps.deathDay = -1; var l = anyone(2); Npc payer = l.get(0), hand = l.get(1); fund(payer, 2000); gun(hand);
        float[] p = stage(hand, null, 24); g.teleport(g.player, p[0], DevCity.FLOOR, p[1]); g.player.hp = g.player.maxHp(); g.player.cs.lastHurt = -99; g.player.cs.lastAttack = -99; t.frames(30);
        Contract x = k().request(k().hold(9601, payer.id, c.me, "MURDER", 4, 1), "", payer.id, 500); t.need("taken", x != null && k().accept(x, hand.id) == null); if (x == null) return;
        if (!k().fairGame()) { double s = g.time; while (g.time - s < 20) t.frames(1); t.need("not while you're new in town", !x.engaged()); later(25); CityChecksEvents.hour(16); stage(hand, null, 24); g.teleport(g.player, p[0], DevCity.FLOOR, p[1]); }
        t.need("fair game now, and a day's gone (" + x.state + ")", k().fairGame() && x.state.open()); double start = g.time; boolean shot = false; long deaths = c.recovery.deaths; int f = 0; String last = "";
        while (g.time - start < 160 && x.state.open()) { t.frames(1); if (hand.speech != null && !last.contains(hand.speech)) { last += hand.speech; System.out.printf("      [%5.1f] %s: %s%n", g.time - start, hand.name, hand.speech); } if (x.engaged() && !shot) { shot = true; t.frames(6); look(hand, "11-found-you"); } if (shot && f++ % 60 == 45 && f < 260) look(hand, "12-shooting-" + f); }
        System.out.println("      (contracts) " + x.state + ", " + x.outcome + ", you " + (g.player.alive ? "are up" : "are down") + ", held up by " + c.adversaries.held());
        t.need("they come and find you", shot); t.need("it settles (" + x.outcome + ")", !x.state.open() && held() == 0); t.need("if they got you it's one death and one payment", x.state != State.COMPLETED || c.recovery.deaths == deaths + 1 && k().records.get(hand.id).done == 1);
        for (int i = 0; i < 60 * 12 && !g.player.alive; i++) t.frames(1); if (!g.player.alive) c.recovery.playerProceed(); t.need("you get up again, and nobody can pay for you for two days", g.player.alive && k().offLimits(c.me) != null);
        c.roles.enrol(c.me, Roles.Role.KINFOLK, 0, "kinfolk"); c.phone.call = null; c.phone.dialEmergency(dark.phone.Emergency.Service.POLICE, q -> { }); t.need("run with a crew and you don't call the police either", c.phone.call == null); c.phone.dialEmergency(dark.phone.Emergency.Service.EMS, q -> { }); t.need("an ambulance is fine", c.phone.call != null || c.phone.blocked() != null); c.phone.call = null; c.roles.member(c.me).records.removeIf(m -> m.role == Roles.Role.KINFOLK);
    }
}
