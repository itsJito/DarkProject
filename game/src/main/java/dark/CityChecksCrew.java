package dark;

import static dark.CityChecks.*;

import java.util.*;
import dark.social.Temperament;
import rpg.ai.Companions.Order;
import rpg.ai.Npc;

/** David: the ones who walk with you. */
final class CityChecksCrew {
    private CityChecksCrew() {}
    static void saved(String slot) { var s = new rpg.SaveSystem(g); t.need("saves and loads", s.save(rpg.SaveSystem.slot(slot)) && s.load(rpg.SaveSystem.slot(slot))); t.frames(20); }

    /** Your helper follows you, you save, you load, you send him home: he better be on his own side again. CITY_ONLY=crewTeam */
    static void crewTeam() {
        t.section("Crew: the helper gets his own side back"); CityChecksEvents.bind(); CityChecksEvents.hour(12); g.ui.console.core.set("ai_ignore_player", "1");
        var R = c.roles; R.enrol(c.me, dark.role.Roles.Role.KINFOLK, 2, "kinfolk"); var org = R.org(c.me); Npc h = null;
        for (Npc n : g.npcs) if (n.alive && n.loaded && !n.watch() && !n.soldier && n.id != org.leader && n.team != g.player.team && org.members.contains(n.id)) { h = n; break; }
        if (!t.need("somebody of yours to help", h != null)) return;
        int own = h.team; long id = h.id; org.helper = id; c.relations.nudge(id, c.me, .6f, "a check");
        String why = R.command("follow", 0, null); t.need("he follows (" + why + ")", why == null && h.companionOf == c.me); t.frames(60); saved("crew-team");
        h = (Npc) g.actor(id); R.command("dismiss", 0, null); t.need("he's sent home", h.companionOf == 0);
        t.need("and he's on side " + own + " like before (" + h.team + ", you're " + g.player.team + ")", h.team == own);
    }

    private static float X, Y, Z; private static double at = 11;
    /** Noon, an open lot, nobody around but who I put there. */
    private static void lot() {
        CityChecksEvents.bind(); g.ui.console.core.set("ai_ignore_player", "0"); CityChecksEvents.hour(at); for (var d : List.copyOf(c.crew.deals.values())) if (g.actor(d.id) instanceof Npc n) c.crew.leave(n, "a check", null); c.crew.debts.clear();
        int[] at = CityChecksStress.openLot(18, 18); X = at[0] + 9; Z = at[1] + 9; Y = g.vox.standY(X, g.player.y, Z); g.player.restore(); t.at(X, Y, Z, 0); t.hud.closeAll(); c.klasp.aimHeld = false; t.frames(20);
        for (Npc n : g.npcs) if (n.loaded && n.distTo(X, Z) < 25) g.teleport(n, X + 45 + n.id % 9, Y, Z);
    }
    private static final Set<Long> used = new HashSet<>();
    /** Somebody off the clock with this kind of head on him, who knows you this well. */
    private static boolean works(Npc n) { double h = g.state.hourOfDay(); for (double k = 0; k <= spare; k += .5) if (n.routine.working(h + k)) return true; return false; }
    private static Npc pal(float likes, java.util.function.Predicate<Temperament> kind) { Npc n = cast(likes, kind); if (n == null) { used.clear(); n = cast(likes, kind); } if (n == null) { used.clear(); dayOff = true; try { n = cast(likes, kind); } finally { dayOff = false; } } return n; }
    /** Nobody like that off the clock: whoever's workin' gets the day off. Same head on him, no shift. */
    private static boolean dayOff, lawful;
    private static void off(Npc n) { var r = n.routine; if (dayOff && works(n)) { n.routine = new dark.ai.Routine(r.key, r.title, dark.ai.Routine.Schedule.IDLE, r.postPlace, r.postPoint, r.employer, r.trait, r.ambition); n.routine.sleepFrom = r.sleepFrom; System.out.println("    (crew) day off for " + n.name); } }
    private static Npc cast(float likes, java.util.function.Predicate<Temperament> kind) {
        for (Npc n : g.npcs) {
            if (!n.alive || !n.loaded || n.watch() || n.soldier || n.combatant() || n.routine == null || n.routine.visitor != null || n.duty != null && n.duty.kind != rpg.ai.Duty.Kind.MOVE_ASIDE || n.restraint != 0 || c.consciousness.unconscious(n) || c.hold(n) != null || works(n) && !dayOff || !kind.test(Temperament.of(n)) || lawful && c.roles.role(n.id) == dark.role.Roles.Role.INDEPENDENT_CRIMINAL || !used.add(n.id)) continue;
            off(n); c.klasp.social.history.remove(n.id); c.klasp.social.of(n).introduced = true; c.relations.nudge(n.id, c.me, likes - c.relations.of(n.id, c.me), "a check"); n.memories.clear(); n.hp = n.maxHp(); n.hunger = 0; n.fearOf = 0;
            g.teleport(n, X, Y, Z - 1.8f); t.at(X, Y, Z, 0); t.frames(6); if (likes >= .25f && c.crew.deals.isEmpty() && c.crew.no(n) != null) { System.out.println("    (crew) not " + n.name + ": " + c.crew.no(n)); g.teleport(n, X + 40, Y, Z); continue; } return n;
        }
        return null;
    }
    private static final java.util.function.Predicate<Temperament> ANY = k -> k != Temperament.AVOIDANT && k != Temperament.RESERVED, BRAVE = k -> k.bravery == Temperament.Bravery.RESOLUTE && k.flee < .4f, MEEK = k -> k.flee >= .7f, CALMER = k -> k.objective == Temperament.Objective.DEFUSE;
    /** Through the talk menu, like you'd do it. What he said back. */
    private static String ask(Npc n) { n.speech = null; t.hud.dialog(g.dialogue.talk(n)); if (!pick("Join me")) return "(no button)"; return n.speech == null ? "" : n.speech; }
    private static void bye(Npc n) { t.hud.closeDialog(); n.duty = null; n.fightTarget = 0; n.fearOf = 0; n.provokedUntil = 0; n.cs.lastAttacker = 0; g.ai.calm(n); if (c.crew.has(n)) c.crew.leave(n, "a check", null); g.teleport(n, X + 40, Y, Z); n.speech = null; }
    private static void cash(long want) { long have = c.money.pocketOf(c.me); if (have < want) c.money.pay(FUNDS, c.me, want - have, dark.econ.Money.Route.POCKET, "test cash", c.ledger.newEvent(), false); else if (have > want) c.ledger.transfer(dark.econ.Money.pocket(c.me), FUNDS, have - want, "test cash back", c.ledger.newEvent()); }
    private static double spare = 1.5;
    private static Npc along(float likes, java.util.function.Predicate<Temperament> kind, double hours) { spare = hours; try { return along(likes, kind); } finally { spare = 1.5; } }
    private static Npc along(float likes, java.util.function.Predicate<Temperament> kind) { cash(300); Npc n = pal(likes, kind); if (n == null) { t.need("somebody for this", false); return null; } String no = c.crew.no(n); boolean in = c.crew.join(n); t.need(n.name + " (" + Temperament.of(n) + ") comes along" + (no == null ? "" : ": " + no), in); return in ? n : null; }
    private static void walk(float yaw, int frames) { g.controller.snapTo(yaw); g.controller.in.forward = 1; t.frames(frames); g.controller.in.forward = 0; }

    /** Askin'. CITY_ONLY=crewAsk */
    static void crewAsk() {
        t.section("Crew: asking"); lot(); cash(300);
        Npc a = pal(.3f, ANY); if (!t.need("somebody to ask", a != null)) return; var h = c.klasp.social.of(a);
        h.introduced = false; no(a, "name"); h.introduced = true;
        float was = c.relations.of(a.id, c.me); c.relations.nudge(a.id, c.me, .1f - was, "a check"); no(a, "don't know you"); c.relations.nudge(a.id, c.me, was - c.relations.of(a.id, c.me), "a check"); c.klasp.social.of(a).mood = 0;
        a.hp = a.maxHp() * .3f; no(a, "doctor"); a.hp = a.maxHp();
        var org = c.roles.orgs.values().iterator().next(); c.roles.enrol(c.me, dark.role.Roles.Role.KINFOLK, 2, "kinfolk"); org = c.roles.org(c.me); long help = org.helper; org.helper = a.id; no(a, "payroll"); org.helper = help;
        c.crew.debts.put(a.id, new dark.social.Crew.Debt(a.id, 26, g.state.minutes)); no(a, "owe me $26"); c.crew.debts.clear();
        Npc w = null; for (Npc n : g.npcs) if (n.alive && !n.watch() && !n.soldier && n.routine != null && n.routine.visitor == null && n.routine.working(g.state.hourOfDay()) && n.companionOf == 0) { w = n; break; }
        if (t.need("somebody at work", w != null)) { c.klasp.social.of(w).introduced = true; c.klasp.social.of(w).mood = 0; c.relations.nudge(w.id, c.me, .4f - c.relations.of(w.id, c.me), "a check"); w.memories.clear(); w.hp = w.maxHp(); String s = c.crew.no(w); t.need(w.name + " is working: " + s, s != null && s.startsWith("I'm working")); }
        // the price, no thanks, then yes
        long price = c.crew.rate(a), had = c.money.pocketOf(c.me); String said = ask(a); t.need("he names his price: " + said, said.contains("$" + price)); System.out.println("    (crew) " + a.name + ", " + a.routine.title + " asks $" + price);
        t.need("no thanks costs nothing", pick("No thanks") && c.money.pocketOf(c.me) == had && !c.crew.has(a)); a.speech = null;
        cash(5); had = 5; ask(a); pick("Pay $"); t.need("no money, no company: " + a.speech, !c.crew.has(a) && c.money.pocketOf(c.me) == 5);
        cash(300); long his = c.money.pocketOf(a.id); ask(a); t.need("paid and in", pick("Pay $") && c.crew.has(a) && a.companionOf == c.me); t.need("the money went from you to him, once", c.money.pocketOf(c.me) == 300 - price && c.money.pocketOf(a.id) == his + price);
        Npc b = pal(.5f, ANY); if (t.need("a friend", b != null)) { no(b, a.name.split(" ")[0]); bye(a); long before = c.money.pocketOf(c.me); String s = ask(b); t.need("a friend comes for nothing: " + s, c.crew.has(b) && c.money.pocketOf(c.me) == before && c.crew.deals.get(b.id).rate == 0); bye(b); }
        Npc idle = null; for (Npc n : g.npcs) if (n.routine != null && n.routine.schedule == dark.ai.Routine.Schedule.IDLE) { idle = n; break; } if (idle != null) t.need("no job asks $26 (" + c.crew.rate(idle) + ")", c.crew.rate(idle) == 26);
        CityChecksEvents.hour(23.5); Npc sleepy = null; for (Npc n : g.npcs) if (!n.watch() && !n.soldier && n.routine != null && n.routine.visitor == null && n.routine.bedtime(23.9) && !n.routine.onShift(23.5) && c.hold(n) == null && n.duty == null && n.companionOf == 0) { sleepy = n; break; } if (t.need("somebody with a bedtime", sleepy != null)) { c.klasp.social.history.remove(sleepy.id); c.klasp.social.of(sleepy).introduced = true; sleepy.memories.clear(); sleepy.hp = sleepy.maxHp(); sleepy.fearOf = sleepy.fightTarget = 0; c.relations.nudge(sleepy.id, c.me, .5f - c.relations.of(sleepy.id, c.me), "a check"); String late = c.crew.no(sleepy); t.need("not at half past eleven: " + late, late != null && late.contains("bed")); } CityChecksEvents.hour(11);
    }
    private static void no(Npc n, String has) { String s = ask(n); t.need("no: \"" + s + "\"", s.contains(has) && !c.crew.has(n)); t.hud.closeDialog(); }

    /** The hours add up, on time or late. CITY_ONLY=crewPay */
    static void crewPay() {
        t.section("Crew: getting paid"); lot(); Npc n = along(.3f, ANY, 5); if (n == null) return; var d = c.crew.deals.get(n.id); long r = d.rate; long left = c.money.pocketOf(c.me); String said = "";
        hourOn(n); t.need("the second hour costs $" + r, c.money.pocketOf(c.me) == left - r && c.crew.has(n) && d.owed == 0);
        cash(0); hourOn(n); t.need("no cash: one hour on trust, owes " + d.owed, c.crew.has(n) && d.owed == r); hourOn(n); t.need("still nothing: he's gone (" + c.crew.gone + ")", !c.crew.has(n) && c.crew.gone.equals("unpaid") && n.companionOf == 0);
        t.need("and it's written down", c.crew.owed(n) == r); saved("crew-debt"); n = (Npc) g.actor(n.id); t.need("a save remembers what you owe", c.crew.owed(n) == r);
        float likes = c.relations.of(n.id, c.me); var b = c.crew.debts.get(n.id); c.crew.debts.put(n.id, new dark.social.Crew.Debt(n.id, b.owed, g.state.minutes - 1441)); t.frames(5); float now = c.relations.of(n.id, c.me); t.frames(120); t.need(String.format("a day late is a broken promise, once (%.2f to %.2f)", likes, now), Math.abs(likes - now - .2f) < .02f && Math.abs(c.relations.of(n.id, c.me) - now) < .02f);
        cash(200); t.need("you can still pay it", c.crew.settle(n) && c.crew.owed(n) == 0 && c.money.pocketOf(c.me) == 200 - r);
    }
    private static void hourOn(Npc n) { g.teleport(n, g.player.x + 1.5f, g.player.y, g.player.z); g.advanceTime(60.5, "an hour with a friend"); t.frames(260); }

    private static void aim(Npc n) { t.at(n.x, n.y, n.z + 2, 0); for (int i = 0; i < 40; i++) t.frames(1); c.klasp.aimHeld = true; t.frames(12); }
    /** Walk, wait, go there, sit down, eat. CITY_ONLY=crewWalk */
    static void crewWalk() {
        t.section("Crew: out together"); lot(); g.ui.console.core.set("ai_ignore_player", "1"); var k = c.klasp; Npc n = along(.6f, ANY); if (n == null) return; var S = dark.klasp.Klasp.Slot.SPECIAL;
        double far = 0, sum = 0, close = 99; int m = 0; g.controller.snapTo(0); g.controller.in.forward = 1; for (int i = 0; i < 300; i++) { t.frames(1); if (i > 90) { double d = n.distTo(g.player); far = Math.max(far, d); close = Math.min(close, d); sum += d; m++; } } g.controller.in.forward = 0; t.frames(60);
        t.need(String.format("he keeps up: %.1f m on average, %.1f at most", sum / m, far), far < 6 && sum / m < 3.5); t.need(String.format("and don't walk on your feet (%.1f m at the least)", close), close > .85); t.need(String.format("and stops by you (%.1f m)", n.distTo(g.player)), n.distTo(g.player) < 3.2 && n.distTo(g.player) > .85);
        aim(n); t.need("aimed at him it says Wait", k.locked == n && k.bound(S) != null && k.bound(S).label().equals("Wait")); t.shot("crew-wait"); k.press(S); k.aimHeld = false; t.frames(5); float x = n.x, z = n.z; walk((float) Math.PI, 200);
        t.need(String.format("he waits (%.1f m from there, you're %.1f off)", n.distTo(x, z), n.distTo(g.player)), n.order == Order.HOLD && n.distTo(x, z) < 1.2 && n.distTo(g.player) > 6);
        int minute = (int) g.state.minutes; saved("crew-hold"); n = (Npc) g.actor(n.id); t.need(String.format("saved and loaded, he's still waiting there (%.1f m)", n.distTo(x, z)), c.crew.has(n) && n.order == Order.HOLD && n.distTo(x, z) < 1.5);
        aim(n); t.need("now it says Follow", k.locked == n && k.bound(S) != null && k.bound(S).label().equals("Follow")); k.press(S); k.aimHeld = false; t.frames(120); t.need("and he comes", n.order == Order.FOLLOW && n.distTo(g.player) < 3.5);
        // the floor over there
        g.teleport(n, g.player.x + 1.6f, g.player.y, g.player.z + 1.5f); g.teleport(n, g.player.x + 1.6f, g.player.y, g.player.z + 1.2f); t.at(g.player.x, g.player.y, g.player.z, (float) Math.PI * .5f); g.controller.camPitch = -.3f; t.frames(10); k.aimHeld = true; t.frames(15); float[] at = c.crew.spot(); boolean send = k.locked == null && at != null && k.bound(S) != null && k.bound(S).id().equals("send"); t.shot("crew-send");
        if (t.need("looking at the floor it says Send", send)) { k.press(S); k.aimHeld = false; t.frames(420); t.need(String.format("he goes there (%.1f m off)", n.distTo(at[0], at[1])), n.order == Order.MOVE && n.distTo(at[0], at[1]) < 1.6); System.out.printf("    (crew) sent to %.1f %.1f, order %.1f %.1f, he's at %.1f %.1f: %s%n", at[0], at[1], n.orderX, n.orderZ, n.x, n.z, n.lastOutcome); } k.aimHeld = false; g.controller.camPitch = 0;
        c.crew.order(n, Order.FOLLOW, 0, 0); t.frames(200);
        // hungry with nothin' around but his sandwich, then you sit
        n.hunger = .8f; c.trade.stock(n, 2); boolean ate = false; for (int i = 0; i < 1500 && !ate; i++) { t.frames(1); ate = n.hunger < .7f; } if (!ate) System.out.println("    (crew) not eatin'" + why(n) + ", meal " + n.routine.mealStore + ", has " + n.inv.stacks()); t.need(String.format("hungry, he eats (%.2f)", n.hunger), ate); t.need("and he's still with you", c.crew.has(n));
        n.hunger = .8f; n.routine.eatingUntil = -1; c.trade.stock(n, -9); boolean told = false; for (int i = 0; i < 5800 && !told; i++) { t.frames(1); n.hunger = Math.max(n.hunger, .8f); told = n.speech != null && (n.speech.contains("find some food") || n.speech.contains("need to eat something") || n.speech.contains("a bite on me")); } t.need("bare cupboard, nothing open: he tells you", told);
        rpg.objects.Furniture seat = null; for (var o : g.objects.everything()) if (o instanceof rpg.objects.Furniture f && f.seat() && f.exists() && !f.taken(g, n.id) && g.ai.brain().seating.wayIn(f, f.x, f.z) != null) { for (var q : g.objects.near(f.x, f.z, 4)) if (q != f && q instanceof rpg.objects.Furniture e && e.seat() && !e.taken(g, n.id)) { seat = f; break; } if (seat != null) break; }
        if (t.need("a bench with room", seat != null)) { n.routine.eatingUntil = -1; float[] in = g.ai.brain().seating.wayIn(seat, seat.x, seat.z); t.at(in[0], seat.floor, in[1], seat.yaw()); g.teleport(n, in[0] + 1.2f, seat.floor, in[1]); t.frames(20); var r = c.smart.sitting.sit(seat); for (int i = 0; i < 900 && !n.seated; i++) t.frames(1); t.frames(90); t.need("you sit, he sits (" + r.reason() + ", " + n.lastOutcome + ", you're " + c.smart.sitting.on() + ")", c.smart.sitting.on() != null && n.seated); t.shot("crew-sit"); c.smart.sitting.stand(); t.frames(240); t.need("you get up, he gets up", !n.seated && n.distTo(g.player) < 4); }
        aim(n); t.hud.dialog(g.dialogue.talk(n)); t.need("Go home", pick("Go home") && !c.crew.has(n) && n.companionOf == 0); t.need("he says bye: " + n.speech, n.speech != null && c.crew.gone.equals("sent home")); k.aimHeld = false;
    }

    private static Npc thug(float x, float z) { Npc e = pal(-.3f, k -> true); if (e == null) return null; e.eq.set(rpg.item.ItemDef.Slot.MAIN, null); g.teleport(e, x, Y, z); return e; }
    private static void swing(Npc e, rpg.actor.Actor at) { if (e.fightTarget == at.id && e.goal == rpg.ai.Brain.Goal.FIGHT) return;   // he's on it already, don't keep startin' him over
        e.provokedBy = at.id; e.provokedUntil = g.time + 30; e.fightTarget = at.id; e.nextThink = 0; }
    /** One fight. What he picked, whether he ever swung at them, what he said. */
    private static Object[] scrap(Npc n, Npc e, rpg.actor.Actor at, int frames) {
        g.ui.console.immortal = true;   // one lucky punch and the rest of the check's about nobody
        n.speech = null; var said = new LinkedHashSet<String>(); boolean hit = false; double far = 0; swing(e, at); for (int i = 0; i < frames; i++) { if (i % 20 == 0 && e.alive && !c.consciousness.unconscious(e) && i < frames / 2 && c.crew.has(n)) swing(e, at); if (n.speech != null) said.add(n.speech); t.frames(1); if (i % 60 == 0 && System.getenv("CREW_TRACE") != null) System.out.printf("      (crew) %d %s at (%.1f, %.1f) v %.1f %s %s, %s at (%.1f, %.1f) %s%n", i, n.name, n.x, n.z, Math.hypot(n.vx, n.vz), n.goal, n.lastOutcome + (n.reacting ? " REACTING" : "") + (n.seated ? " SEATED" : "") + (n.cs.staggered > 0 ? " STAGGERED" : "") + (n.loaded ? "" : " UNLOADED") + " wait " + (n.waitUntil - g.time) + " think " + (n.nextThink - g.time) + (c.consciousness.unconscious(n) ? " OUT" : "") + " agent " + n.agent + " pace " + n.pace, e.name, e.x, e.z, e.goal); if (i % 15 == 0 && System.getenv("CREW_TRACE") != null) System.out.printf("      (crew) %d you at (%.1f, %.1f, %.1f) hp %.0f%s%s, last hit by %d, %s%n", i, g.player.x, g.player.y, g.player.z, g.player.hp, c.consciousness.unconscious(g.player) ? " OUT" : "", g.player.ragdoll != 0 ? " DOWN" : "", g.player.cs.lastAttacker, g.law.inCustody(g.player) ? "booked" : "free"); hit |= e.cs.lastAttacker == n.id; far = Math.max(far, n.distTo(e)); g.player.hp = Math.max(g.player.hp, g.player.maxHp() * .6f); }
        g.ui.console.immortal = false; System.out.printf("    (crew) %s (%s) against %s: hit %b, got %.1f m away, said %s, left: %s%n", n.name, Temperament.of(n), e.name, hit, far, said, c.crew.has(n) ? "no" : c.crew.gone); return new Object[]{hit, far, said};
    }
    /** Brave, scared, peacemaker, the fight you started, the police. CITY_ONLY=crewFight */
    static void crewFight() {
        t.section("Crew: when it kicks off");
        // the cops
        lot(); Npc n = along(.6f, BRAVE); Npc cop = null; for (Npc o : g.npcs) if (o.watch() && o.alive && o.duty == null) { cop = o; break; } if (n != null && cop != null) { g.teleport(cop, X - 1.5f, Y, Z - 2); var r = scrap(n, cop, g.player, 240); t.need("never the police", !(boolean) r[0]);
            // let him finish the arrest, or it lands in the middle of the next fight and you're gone
            g.ui.console.immortal = true; for (int i = 0; i < 1200 && !g.law.inCustody(g.player); i++) t.frames(1); t.frames(3); g.ui.console.immortal = false; t.need("you get booked: he goes home (" + c.crew.gone + "), said \"" + n.speech + "\"", g.law.inCustody(g.player) && !c.crew.has(n) && c.crew.gone.equals("you got booked")); c.law.release(); t.frames(5); t.need("and you're out again", !g.law.inCustody(g.player)); cop.fightTarget = 0; g.ai.calm(cop); bye(n); }
        lot(); n = along(.6f, BRAVE); Npc e = thug(X - 1.5f, Z - 3); if (n != null && t.need("somebody mean", e != null)) { var r = scrap(n, e, g.player, 600); t.need("brave: he helps you", (boolean) r[0]); bye(n); } if (e != null) bye(e);
        lot(); n = along(.6f, MEEK); e = thug(X - 1.5f, Z - 3); if (n != null && e != null) { var r = scrap(n, e, g.player, 600); t.need("scared: he runs and he's gone", !(boolean) r[0] && (double) r[1] > 8 && c.crew.gone.equals("ran") && !c.crew.has(n)); bye(n); } if (e != null) bye(e);
        lot(); n = along(.6f, CALMER); e = thug(X - 1.5f, Z - 3); if (n != null && e != null) { var r = scrap(n, e, g.player, 700); t.need("peacemaker: no swinging, he talks", !(boolean) r[0] && ((Set<?>) r[2]).size() > 0 && ((Set<?>) r[2]).stream().anyMatch(s -> s.toString().contains("Nobody has to"))); bye(n); } if (e != null) bye(e);
        // you hit first
        lot(); n = along(.6f, BRAVE); e = thug(X - 1.2f, Z - 1.2f); if (n != null && e != null) { e.cs.lastAttacker = c.me; e.cs.lastHurt = g.time; t.frames(3); t.need("he knows you started it", c.crew.started(e)); var r = scrap(n, e, g.player, 420); t.need("your fight: he stays out and says so", !(boolean) r[0] && ((Set<?>) r[2]).toString().contains("You started that")); 
            r = scrap(n, e, n, 420); t.need("but nobody swings at HIM for free", (boolean) r[0]); bye(n); } if (e != null) bye(e);
    }

    private static String why(Npc n) { return String.format(" | at %.1f %.1f v %.1f goal %.1f %.1f %b, does %s, pace %.2f, wait %.1f, frozen %.1f held %.1f slow %.1f, sneaks %b, tactic %s, target %d, legs %.2f, hp %.0f, ground %b, mover %b, says %s, %s", n.x, n.z, Math.hypot(n.vx, n.vz), n.gx, n.gz, n.hasGoalPos, n.nativeAction, n.pace, n.waitUntil - g.time, n.cs.frozenT, n.cs.heldT, n.cs.slowT, n.sneaking, n.scores, n.fightTarget, g.gore.legs(n), n.hp, n.grounded, n.body != 0, n.speech, n.lastOutcome); }
    /** Sat down, then somebody moves him: he better still have legs. CITY_ONLY=crewSeat */
    static void crewSeat() {
        t.section("Crew: up out of the chair"); lot(); Npc n = along(.6f, ANY); if (n == null) return; rpg.objects.Furniture seat = null;
        for (var o : g.objects.everything()) if (o instanceof rpg.objects.Furniture f && f.seat() && f.exists() && !f.taken(g, n.id) && g.ai.brain().seating.wayIn(f, f.x, f.z) != null) { seat = f; break; }
        if (!t.need("a seat", seat != null)) return; t.need("he's sat", g.ai.brain().seating.put(n, seat, 0)); t.frames(3);
        g.teleport(n, X + 1.5f, Y, Z + 7); t.at(X, Y, Z, 0); t.frames(150); t.need(String.format("moved out of it, he walks (%.1f m), feet down %b", n.distTo(X + 1.5f, Z + 7), n.grounded), n.distTo(X + 1.5f, Z + 7) > 3 && n.grounded); bye(n);
    }
    /** Everybody who'd come along can really walk, one by one. CITY_ONLY=crewAll */
    static void crewAll() {
        t.section("Crew: nobody's nailed to the floor"); lot(); int all = 0; var stuck = new ArrayList<String>();
        for (Npc n : List.copyOf(g.npcs)) {
            if (!n.alive || !n.loaded || n.watch() || n.soldier || n.routine == null || n.routine.visitor != null || n.duty != null || n.restraint != 0 || n.companionOf != 0 || all >= 60) continue;
            c.klasp.social.history.remove(n.id); c.klasp.social.of(n).introduced = true; c.relations.nudge(n.id, c.me, .6f - c.relations.of(n.id, c.me), "a check"); g.teleport(n, X + 1.5f, Y, Z + 7); t.frames(4);
            if (c.crew.no(n) != null || !c.crew.join(n)) { g.teleport(n, X + 40, Y, Z); continue; }
            all++; float face = all % 2 == 0 ? 0 : (float) Math.PI; t.at(X, Y, Z, face); g.controller.snapTo(face); t.frames(110); System.out.printf("    (crew) walked %.2f m to you, you %s: %s%n", n.distTo(X + 1.5f, Z + 7), face == 0 ? "facin' away" : "facin' him", n.name); if (n.distTo(X + 1.5f, Z + 7) < 1.5) { stuck.add(n.name); System.out.println("    (crew) stuck: " + n.name + " " + n.goal + " '" + n.lastOutcome + "' reacting " + n.reacting + " staggered " + n.cs.staggered + " seated " + n.seated + "/" + n.seatFurniture + " climbing " + n.traversal + " loaded " + n.loaded + " home " + n.homeX + " agent " + n.agent + " think " + (n.nextThink - g.time) + " hold " + c.hold(n) + why(n)); }
            bye(n);
        }
        t.need(all + " came along, stuck: " + stuck, all > 5 && stuck.isEmpty());
    }

    /** All the ways it ends. CITY_ONLY=crewLeave */
    static void crewLeave() {
        t.section("Crew: goodbyes");
        end("insulted twice", "insulted", n -> { c.klasp.social.insult(n); t.frames(100); if (!c.crew.has(n)) t.need("once isn't enough", false); c.klasp.social.insult(n); });
        end("you hit him", "you hit him", n -> { n.cs.lastAttacker = c.me; n.cs.lastHurt = g.time; n.hp -= 1; });
        end("hurt", "hurt", n -> n.hp = n.maxHp() * .3f);
        lawful = true; end("a crime he won't stand for", "crime", n -> crime(n, "ASSAULT")); lawful = false;
        // and somebody who lives like that himself don't blink at it
        lot(); Npc crook = null; for (Npc q : g.npcs) if (q.loaded && q.alive && !q.combatant() && c.roles.role(q.id) == dark.role.Roles.Role.INDEPENDENT_CRIMINAL) { crook = q; break; }
        if (t.need("a crook in town", crook != null)) { Npc k = crook; dayOff = true; used.clear(); for (Npc q : g.npcs) if (q != k) used.add(q.id); crook = cast(.5f, x -> true); dayOff = false; used.clear(); if (t.need(k.name + " comes along", crook != null && c.crew.join(crook))) { crook.speech = null; crime(crook, "ASSAULT"); t.frames(60); t.need("stays, and says: " + crook.speech, c.crew.has(crook) && crook.speech != null && crook.speech.contains("go, now")); bye(crook); } }
        end("cuffed", "arrested", n -> n.restraint = 1);
        end("knocked out", "knocked out", n -> c.consciousness.knockOut(n, g.player, 1, 0, 1));
        at = 19.5; spare = 5; end("bedtime", "bedtime", n -> { for (int i = 0; i < 13 && c.crew.has(n); i++) { g.advanceTime(60, "later"); t.frames(200); } });
        at = 11; spare = 1.5; end("you die", "you died", n -> { g.player.alive = false; t.frames(1); g.player.alive = true; g.player.restore(); });
        // somebody who's due in later today, half an hour at a time till he's gotta go. Picked after the clock's set: tomorrow he might be off
        lot(); used.clear(); for (Npc q : g.npcs) if (q.routine == null || !later(q)) used.add(q.id); Npc w = along(.5f, ANY); used.clear();
        if (w != null) { double due = 11; while (!w.routine.working(due)) due += .05; int side = w.homeTeam; c.crew.gone = ""; double left = -1; for (int i = 0; i < 14 && left < 0; i++) { g.advanceTime(30, "later"); for (int f = 0; f < 200 && left < 0; f++) { t.frames(1); if (!c.crew.has(w)) left = g.state.hourOfDay(); } }
            t.need(String.format("%s starts at %.1f, leaves at %.1f (%s), said \"%s\"", w.routine.title, due, left, c.crew.gone, w.speech), c.crew.gone.equals("shift") && w.team == side && left > due - .3 && left < due + .6); bye(w); }
        end("left standing there", "left waiting", n -> { c.crew.order(n, Order.HOLD, 0, 0); t.frames(60); for (int i = 0; i < 3 && c.crew.has(n); i++) { g.advanceTime(30, "later"); t.frames(200); if (i == 0) t.need("half an hour he'll stand for", c.crew.has(n)); } });
        end("you scare him", "threatened", n -> { t.need("gun out, Threaten's there", c.klasp.social.armed(n).stream().anyMatch(k -> k.id().equals("threaten"))); c.klasp.social.perform(n, "threaten", g.state.newRequestId()); t.frames(30); });
        end("asleep all night", "asleep", n -> g.advanceTime(480, "a night's sleep"));
        // friends let a small thing go, out loud
        lot(); Npc n = along(.6f, k -> ANY.test(k) && k.objective != Temperament.Objective.REPORT); if (n != null) { n.speech = null; crime(n, "THEFT"); t.frames(40); boolean quiet = n.memories.stream().anyMatch(m -> m.kind.equals("THEFT") && m.withheld); t.need("a friend stays over a small theft, and says: " + n.speech, c.crew.has(n) && n.speech != null && n.speech.contains("didn't see") && quiet); bye(n); }
        // no fire
        lot(); n = along(.6f, ANY); if (n != null) { float x = n.x, z = n.z; for (int i = 0; i < 300; i++) { if (i % 15 == 0) g.chemistry.emit(g.player, astratto.bridge.AstrattoNative.CHEM_FIRE, x, Y + .5f, z + 1, .8f, 3, 1); t.frames(1); } t.need(String.format("fire: he gets out of it (%.1f m, %s)", n.distTo(x, z), n.goal), n.distTo(x, z) > 2.5 && n.alive); bye(n); }
    }
    private static boolean later(Npc n) { for (double h = 11; h <= 12.6; h += .1) if (n.routine.working(h)) return false; for (double h = 12.7; h < 17; h += .1) if (n.routine.working(h)) return true; return false; }
    private static void crime(Npc n, String kind) { g.teleport(n, g.player.x, g.player.y, g.player.z - 2); n.yaw = n.wantYaw = (float) Math.PI; t.frames(3); g.law.crime(g.player, kind, 0, 30, null, g.state.newRequestId()); }
    private static void end(String what, String why, java.util.function.Consumer<Npc> does) {
        lot(); Npc n = along(.5f, ANY); if (n == null) return; int side = n.homeTeam; c.crew.gone = ""; n.speech = null; does.accept(n); String said = n.speech; for (int i = 0; i < 120 && c.crew.has(n); i++) { t.frames(1); } if (n.speech != null) said = n.speech;
        if (why.equals("crime")) t.need("in his own words: " + said, said != null && said.contains("I'm out"));
        t.need(what + ": he's gone (" + c.crew.gone + "), said \"" + said + "\"", !c.crew.has(n) && c.crew.gone.equals(why) && n.companionOf == 0 && n.team == side); n.restraint = 0; bye(n);
    }

    /** Nobody works for less than a till. CITY_ONLY=crewRate */
    static void crewRate() {
        t.section("Crew: the floor"); CityChecksEvents.bind(); long low = Long.MAX_VALUE, high = 0; Npc kip = null; int all = 0; for (Npc n : g.npcs) if (n.alive && n.routine != null && n.routine.visitor == null) { long r = c.crew.rate(n); low = Math.min(low, r); high = Math.max(high, r); all++; if (n.name.equals("Kip Lowe")) kip = n; }
        t.need("Kip wants $26 like anybody (" + (kip == null ? "nobody" : c.crew.rate(kip)) + ")", kip != null && c.crew.rate(kip) == 26); t.need(String.format("%d people, cheapest $%d, dearest $%d", all, low, high), low == 26 && high > 26);
    }

    // ------------------------------------------------------------------ one whole day
    private static final List<String> lines = new ArrayList<>(), odd = new ArrayList<>(); private static String talk;
    /** So many seconds of the day for real, and what he did with 'em. */
    private static void live(Npc n, String what, int seconds, Runnable each) {
        float yaw = n.yaw; var does = new TreeMap<String, Integer>(); var says = new ArrayList<String>(); int lag = 0; double fx = g.player.x, fz = g.player.z; double stiff = 0, worst = 0, sum = 0; int k = 0; double h = g.state.hourOfDay();
        for (int i = 0; i < seconds * 60 && c.crew.has(n); i++) {
            if (each != null) each.run(); t.frames(1); g.controller.in.forward = 0; k++; if (each != null && n.distTo(g.player) > 9) lag++; sum += n.distTo(g.player); boolean moves = Math.hypot(n.vx, n.vz) > .15;
            String d = n.seated ? "sits" : n.goal == rpg.ai.Brain.Goal.FIGHT ? "fights" : n.lastOutcome == null ? "nothing" : n.lastOutcome.replaceAll("with .*", moves ? "along" : "by you"); if (n.habit != null) d = n.habit.name().toLowerCase(Locale.ROOT); does.merge(d, 1, Integer::sum);
            if (n.speech != null && !n.speech.equals(talk)) { says.add(n.speech); lines.add(n.speech); } talk = n.speech;
            boolean turns = Math.abs(n.yaw - yaw) > .004; yaw = n.yaw; stiff = moves || turns || n.habit != null || n.speech != null || n.seated || g.time < n.routine.eatingUntil || g.interact.of(n) != null ? 0 : stiff + 1 / 60.; worst = Math.max(worst, stiff);
        }
        var top = does.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(5).map(e -> e.getKey() + " " + e.getValue() / 60 + "s").toList();
        System.out.printf(Locale.ROOT, "    (day) %05.2f %s: %s; %.1f m off, hunger %.2f, stiff %.0f s at most, says %s, you went %.0f m, over 9 m behind %d frames%n", h, what, top, sum / Math.max(1, k), n.hunger, worst, says, Math.hypot(g.player.x - fx, g.player.z - fz), lag); if (worst > 40) odd.add(what + " " + Math.round(worst) + " s");
    }
    /** On to this hour, never so far that he takes it for a night's sleep. */
    private static void till(Npc n, double h) { while (c.crew.has(n) && g.state.hourOfDay() < h - .02) { g.advanceTime(Math.min(45, (h - g.state.hourOfDay()) * 60), "later"); t.frames(20); } }
    private static rpg.objects.Furniture bench(Npc n) { for (var o : g.objects.everything()) if (o instanceof rpg.objects.Furniture f && f.seat() && f.exists() && !f.taken(g, n.id) && g.ai.brain().seating.wayIn(f, f.x, f.z) != null) for (var q : g.objects.near(f.x, f.z, 4)) if (q != f && q instanceof rpg.objects.Furniture e && e.seat() && !e.taken(g, n.id)) return f; return null; }
    private static boolean sit(Npc n) { var f = bench(n); if (f == null) return false; float[] in = g.ai.brain().seating.wayIn(f, f.x, f.z); t.at(in[0], f.floor, in[1], f.yaw()); g.teleport(n, in[0] + 1.2f, f.floor, in[1]); t.frames(20); c.smart.sitting.sit(f); for (int i = 0; i < 900 && !n.seated; i++) t.frames(1); return n.seated; }
    private static void out(Npc n) { t.at(X, Y, Z, 0); g.teleport(n, X, Y, Z - 1.8f); t.frames(10); }
    /** Stick forward round the block. Live runs the frame itself, so this only steers. */
    private static void steer() { float[] to = round.get(leg % round.size()); if (Math.hypot(to[0] - g.player.x, to[1] - g.player.z) < 1.6) { leg++; return; } g.controller.snapTo((float) Math.atan2(-(to[0] - g.player.x), -(to[1] - g.player.z))); g.controller.in.forward = 1; }
    /** A stretch of the day: this hour, this long to go, somebody who's free for it. */
    private static Npc day(double from, double free) {
        lines.clear(); odd.clear(); talk = null; at = from; spare = free; lot(); round = new ArrayList<>(); for (float[] q : dark.world.DevCity.patrol(dark.world.DevCity.CITY)) round.add(kerb(q)); leg = 1; X = round.get(0)[0]; Z = round.get(0)[1]; Y = g.vox.standY(X, g.player.y, Z); t.at(X, Y, Z, 0); ways(); CityChecksUi.dress();
        Npc n = along(.6f, ANY); at = 11; spare = 1.5; if (n != null) System.out.println("    (day) " + n.name + ", " + n.routine.title + ", " + Temperament.of(n) + ", day off " + n.routine.rests(dark.ai.Routine.today)); return n;
    }
    private static void sum() { var twice = new TreeSet<String>(); var once = new HashSet<String>(); for (String s : lines) if (!once.add(s)) twice.add(s); t.need(lines.size() + " lines, said twice: " + twice, lines.size() >= 4 && twice.isEmpty()); t.need("stood there like furniture: " + odd, odd.isEmpty()); }
    /** Somewhere to stand by this door, in or out. */
    private static float[] door(dark.world.DevCity.Place p, boolean in, float y) { var d = p.doors.getFirst().cells()[0]; for (int r = 2; r < 9; r++) for (int a = 0; a < 8; a++) { float x = d[0] + .5f + r * (float) Math.cos(a * Math.PI / 4), z = d[1] + .5f + r * (float) Math.sin(a * Math.PI / 4); if (p.inside(x, z) == in && g.vox.navigation.validPoint(x, y, z, q -> false)) return new float[]{x, z}; } return null; }
    /** Seven thirty to noon: a walk, a bench, the shop. CITY_ONLY=crewMorning */
    static void crewMorning() {
        t.section("Crew: the morning"); Npc n = day(7.5, 5); if (n == null) return;
        live(n, "good morning", 40, null); till(n, 8.5); live(n, "a walk", 45, () -> steer()); till(n, 9.5); t.need("he sits with you", sit(n)); live(n, "on the bench", 35, null); c.smart.sitting.stand(); t.frames(200); till(n, 10.5);
        // in the shop: he's left on the pavement and has to come in after you
        var store = dark.world.DevCity.place("store"); float y = g.vox.standY(store.cx(), g.player.y, store.cz()); float[] in = door(store, true, y), kerb = door(store, false, y); if (t.need("room in the shop", in != null && kerb != null)) { t.at(in[0], y, in[1], 0); g.teleport(n, kerb[0], y, kerb[1]); live(n, "in the store", 60, null); t.need(String.format("he came in after you (%.1f m)", n.distTo(g.player)), store.inside(n.x, n.z)); }
        out(n); till(n, 11.5); live(n, "a walk", 40, () -> steer()); t.need("still with you at noon", c.crew.has(n)); sum(); bye(n);
    }
    /** Lunch to six: he eats, he waits, somebody starts somethin'. CITY_ONLY=crewNoon */
    static void crewNoon() {
        t.section("Crew: the afternoon"); Npc n = day(12.6, 6); if (n == null) return; var diner = dark.world.DevCity.place("diner"); float y = g.vox.standY(diner.cx(), g.player.y, diner.cz()); float[] by = door(diner, false, y);
        // out of breakfast by now, and nobody skips the clock on him while he eats
        t.at(by[0], y, by[1], 0); g.teleport(n, by[0] + 1.2f, y, by[1] + .6f); n.hunger = .6f; boolean[] went = {false}; for (int i = 0; i < 3 && n.hunger > .5f && c.crew.has(n); i++) live(n, "outside the diner", 35, () -> went[0] |= diner.inside(n.x, n.z)); t.need(String.format("hungry at .60, he eats (%.2f, went in %b)", n.hunger, went[0]), n.hunger < .5f && went[0]);
        for (int i = 0; i < 900 && n.distTo(g.player) > 4; i++) t.frames(1); t.need(String.format("and he comes back out to you (%.1f m)", n.distTo(g.player)), n.distTo(g.player) < 4 && c.crew.has(n));
        out(n); till(n, 15); c.crew.order(n, Order.HOLD, 0, 0); live(n, "waitin' for you", 25, null); c.crew.order(n, Order.FOLLOW, 0, 0); live(n, "a walk", 40, () -> steer()); till(n, 17);
        X = g.player.x; Z = g.player.z; Npc e = null; for (Npc q : g.npcs) if (q.alive && q.loaded && q != n && !q.watch() && !q.soldier && !q.combatant() && q.routine != null && q.routine.visitor == null && Temperament.of(q).bravery == Temperament.Bravery.RESOLUTE && c.hold(q) == null && q.duty == null) { e = q; break; }
        if (t.need("somebody with a problem", e != null)) { Npc x = e; e.eq.set(rpg.item.ItemDef.Slot.MAIN, null); g.teleport(e, X - 1.5f, g.player.y, Z - 2.5f); g.ui.console.immortal = true; int[] tick = {0}; live(n, "a row in the street", 25, () -> { if (tick[0]++ % 30 == 0 && tick[0] < 400 && x.alive && !c.consciousness.unconscious(x)) swing(x, g.player); }); g.ui.console.immortal = false; x.fightTarget = 0; g.ai.calm(x); g.teleport(x, X + 45, g.player.y, Z); }
        g.player.restore(); live(n, "after that", 40, null); t.need("whatever he did, he did it for a reason (" + (c.crew.has(n) ? "still here" : c.crew.gone) + ")", c.crew.has(n) || List.of("ran", "hurt", "knocked out").contains(c.crew.gone)); sum(); bye(n);
    }
    /** Half past six till he's in bed. CITY_ONLY=crewNight */
    static void crewNight() {
        t.section("Crew: the evening"); Npc n = day(18.5, 5); if (n == null) return;
        live(n, "a walk", 45, () -> steer()); till(n, 20); live(n, "hangin' around", 60, null); till(n, 21.2); live(n, "a walk home", 40, () -> steer()); for (int i = 0; i < 12 && c.crew.has(n); i++) { till(n, Math.min(23.95, g.state.hourOfDay() + .3)); live(n, "late", 8, null); }
        double left = g.state.hourOfDay(); t.need(String.format("he calls it a night at %.1f (%s): \"%s\"", left, c.crew.gone, n.speech), c.crew.gone.equals("bedtime") && !c.crew.has(n));
        double most = n.distTo(n.homeX, n.homeZ); for (int i = 0; i < 9000 && !n.asleep(); i++) t.frames(1); t.need(String.format("and he's in bed (%.1f m from it, was %.1f, %s)", n.distTo(n.homeX, n.homeZ), most, n.goal), n.asleep()); sum();
    }
    /** Two on a bench, from the front. CITY_ONLY=crewSit */
    static void crewSit() {
        t.section("Crew: the bench, on film"); lot(); CityChecksUi.dress(); Npc n = along(.6f, ANY); if (n == null || !t.need("both sat", sit(n))) return; t.frames(60);
        t.need("the bench on film", CityChecksReel.film("bench", astratto.cam.AstrattoCam.Size.FULL, astratto.cam.AstrattoCam.Angle.THREE_QUARTER, List.of(n, g.player), List.of())); t.frames(480); t.cut(); c.smart.sitting.stand(); t.frames(200); bye(n);
    }

    /** Saves from before any of this. CITY_ONLY=crewOld */
    static void crewOld() {
        t.section("Crew: old saves"); CityChecksEvents.bind(); lot(); Npc n = along(.6f, ANY); if (n == null) return; n.homeTeam = 0; c.crew.deals.clear(); int side = n.team; saved("crew-stray"); n = (Npc) g.actor(n.id); t.need("an old companion with no deal goes home (" + n.companionOf + ")", n.companionOf == 0);
        for (String s : List.of("city-a20", "city-a41", "city-a44", "city-lockers")) { t.need(s + " loads", new rpg.SaveSystem(g).load(rpg.SaveSystem.slot(s))); t.frames(60); t.need(s + ": nobody hired, nobody owed", c.crew.deals.isEmpty() && c.crew.debts.isEmpty() && g.npcs.stream().noneMatch(q -> q.companionOf != 0)); }
        lot(); n = along(.6f, ANY); t.need("and you can still ask somebody in one", n != null);
    }

    /** You, walkin' the beat cop's round on the pavement like anybody would, corner to corner. */
    private static int leg; private static List<float[]> round;
    private static void stroll(int frames) {
        for (int i = 0; i < frames; i++) { float[] to = round.get(leg % round.size()); if (Math.hypot(to[0] - g.player.x, to[1] - g.player.z) < 1.6) { leg++; continue; } g.controller.snapTo((float) Math.atan2(-(to[0] - g.player.x), -(to[1] - g.player.z))); g.controller.in.forward = 1; t.frames(1); } g.controller.in.forward = 0;
    }
    /** The corner of the pavement by this crossing, not the middle of the road. */
    static float[] kerb(float[] q) { for (int r = 2; r < 16; r++) { float x = q[0] + r, z = q[1] + r; if (!dark.world.DevCity.onRoad((int) Math.floor(x), (int) Math.floor(z)) && g.vox.navigation.validPoint(x, g.vox.standY(x, g.player.y, z), z, k -> false)) return new float[]{x + .5f, z + .5f}; } return q; }
    /** The round from here on, by the way a person would take it. */
    private static void ways() {
        var nav = g.vox.navigation; var l = new ArrayList<float[]>(); float[] from = {X, Z}; float was = nav.road; nav.road = rpg.ai.RuntimeNavigation.ROAD;
        for (int i = 0; i < 4; i++) { float[] to = round.get((leg + i) % round.size()); int[] w = nav.route(from[0], Y, from[1], to[0], g.vox.standY(to[0], Y, to[1]), to[1], d -> false, false, 0, null, g.time); if (w == null) { System.out.println("    (crew) no way to corner " + i); continue; } for (int q : w) { float[] p = rpg.ai.Waypoints.point(q); l.add(new float[]{p[0], p[1]}); } from = to; }
        nav.road = was; if (!l.isEmpty()) { round = l; leg = 0; }
    }
    /** Askin', a walk through town, one fight, one goodbye. CITY_ONLY=crewReel CITY_HOUR=16 */
    static void crewReel() {
        t.section("Crew: the film"); lot(); String hr = System.getenv("CITY_HOUR"); CityChecksEvents.jump(hr == null ? 15 : Double.parseDouble(hr)); g.ui.console.core.set("ai_ignore_player", "0"); cash(300);
        round = new ArrayList<>(); for (float[] q : dark.world.DevCity.patrol(dark.world.DevCity.CITY)) round.add(kerb(q)); float[] mid = dark.world.DevCity.place("court").point("hangout"); leg = 0; for (int i = 0; i < round.size(); i++) if (Math.hypot(round.get(i)[0] - mid[0], round.get(i)[1] - mid[2]) < Math.hypot(round.get(leg)[0] - mid[0], round.get(leg)[1] - mid[2])) leg = i;
        float[] a = round.get(leg++); X = a[0]; Z = a[1]; Y = g.vox.standY(X, g.player.y, Z); CityChecksUi.dress(); t.at(X, Y, Z, 0); t.frames(60); ways();
        Npc n = pal(.3f, BRAVE); if (!t.need("somebody to star", n != null)) return; var p = g.player; var full = astratto.cam.AstrattoCam.Size.FULL; var any = astratto.cam.AstrattoCam.Angle.ANY; g.teleport(n, X, Y, Z - 1.7f); n.wantYaw = (float) Math.PI; p.yaw = 0; var S = c.klasp.social;
        S.perform(n, "greet", g.state.newRequestId()); t.frames(50); t.need("asking on film", CityChecksReel.film("ask", astratto.cam.AstrattoCam.Size.MEDIUM, astratto.cam.AstrattoCam.Angle.THREE_QUARTER, List.of(n), List.of(p))); t.frames(100); t.hud.dialog(g.dialogue.talk(n)); t.reel.mark("join me"); System.out.printf("    (crew) feet: you %.3f, him %.3f, floor %.3f; legs %.2f / %.2f; crouch %b, stamina %.0f, v %.2f, grounded %b/%b%n", p.y, n.y, g.vox.standY(p.x, p.y, p.z), g.gore.legs(p), g.gore.legs(n), p.sneaking, p.stamina, Math.hypot(p.vx, p.vz), p.grounded, n.grounded); pick("Join me"); t.frames(200); t.reel.mark("pay"); pick("Pay $"); t.frames(200); t.cut(); t.need("he's in", c.crew.has(n));
        t.need("walking on film", CityChecksReel.film("walk", full, astratto.cam.AstrattoCam.Angle.THREE_QUARTER, List.of(n, p), List.of())); double most = 0; for (int i = 0; i < 30; i++) { stroll(60); most = Math.max(most, n.distTo(p)); } t.frames(200); t.cut(); t.need(String.format("he kept up through town (%.1f m at most)", most), c.crew.has(n) && most < 8);
        // the scrap's out on the crossing, room to see it
        float[] mid2 = null; for (float[] q : dark.world.DevCity.patrol(dark.world.DevCity.CITY)) if (mid2 == null || p.distTo(q[0], q[1]) < p.distTo(mid2[0], mid2[1])) mid2 = q; t.at(mid2[0], g.vox.standY(mid2[0], p.y, mid2[1]), mid2[1], 0); g.teleport(n, mid2[0] + 1.4f, p.y, mid2[1] + .4f); t.frames(90);
        X = p.x; Z = p.z; Npc e = null; float px = p.x, pz = p.z, py = p.y; for (Npc q : g.npcs) if (q.alive && q.loaded && !q.watch() && !q.soldier && !q.combatant() && q.routine != null && q != n && Temperament.of(q).bravery == Temperament.Bravery.RESOLUTE && c.hold(q) == null && q.duty == null) { e = q; break; }
        if (t.need("somebody with a problem", e != null)) { float fx = (float) -Math.sin(p.yaw), fz = (float) -Math.cos(p.yaw); float ex = (float) Math.floor(px + fx * 3) + .5f, ez = (float) Math.floor(pz + fz * 3) + .5f, ey = g.vox.navigation.standY(ex, py, ez); System.out.printf("    (crew) his spot %.2f %.3f %.2f, good %b, you at %.3f%n", ex, ey, ez, g.vox.navigation.validPoint(ex, ey, ez, k -> false), py); g.teleport(e, ex, ey + .02f, ez); for (int i = 0; i < 90 && (i < 20 || !e.grounded); i++) t.frames(1); t.need(String.format("%s has his feet down (%.3f)", e.name, e.y), e.grounded); t.need("fight on film", CityChecksReel.film("fight", full, any, List.of(n, e), List.of(p))); System.out.println("    (crew) " + e.name + " loaded " + e.loaded + " wait " + (e.waitUntil - g.time) + " held " + e.cs.heldT + " frozen " + e.cs.frozenT + " busy " + g.interact.of(e)); swing(e, p); boolean hit = false; for (int i = 0; i < 900; i++) { t.frames(1); if (i % 60 == 0 && System.getenv("CREW_TRACE") != null) System.out.println("    (crew) " + i + " " + e.name + " " + e.goal + why(e) + " || " + n.name + " sees " + g.ai.canSee(n, e) + ", " + n.goal + " " + n.lastOutcome); hit |= e.cs.lastAttacker == n.id; p.hp = p.maxHp(); if (i % 30 == 0 && i < 400 && !c.consciousness.unconscious(e)) swing(e, p); } t.cut(); t.need("he had your back", hit); }
        n.hp = n.maxHp(); if (c.crew.has(n)) { e.fightTarget = 0; g.ai.calm(e); g.teleport(e, px + 40, py, pz); t.frames(260); g.controller.snapTo((float) Math.atan2(-(n.x - p.x), -(n.z - p.z))); t.need("goodbye on film", CityChecksReel.film("goodbye", full, any, List.of(n, p), List.of())); t.frames(60); t.hud.dialog(g.dialogue.talk(n)); pick("Go home"); t.reel.mark("go home"); t.frames(560); t.cut(); t.need(String.format("he walks off (%.1f m)", n.distTo(p)), n.companionOf == 0 && n.distTo(p) > 4); }
        else t.need("still there for the goodbye (" + c.crew.gone + ")", false);
    }
}
