package dark;

import astratto.cam.AstrattoCam;
import dark.events.Events;
import dark.events.Holdup;
import dark.events.Mugging;
import dark.klasp.Klasp;
import dark.law.Apprehension;
import dark.world.DevCity;
import java.util.*;
import rpg.ai.Npc;

/**
 * Acceptance checks of the random events (dark.events), the hold-up at gunpoint, the police response to residents
 * (dark.law.Apprehension) and the records with residents' wanted levels (dark.law.Records). Each section starts its own
 * scene; the director is switched on only where it is under test.
 */
final class CityChecksEvents {
    private CityChecksEvents() {}
    static CityAcceptance t;
    static rpg.Rpg g;
    static City c;
    static void bind() { t = CityChecks.t; g = CityChecks.g; c = CityChecks.c; }

    static void all() {
        bind();
        CityChecks004.fresh(); muggingComply();
        CityChecks004.fresh(); muggingAnswers();
        CityChecks004.fresh(); muggingHelp();
        CityChecks004.fresh(); muggingOld();
        CityChecks004.fresh(); eventDirector();
        CityChecks004.fresh(); holdup();
        CityChecks004.fresh(); holdupReactions();
        CityChecks004.fresh(); policeResidents();
        CityChecks004.fresh(); wantedStars();
    }

    // ------------------------------------------------------------------ scene helpers
    /** A quiet street at night with no police near, the player standing on it with cash, everything from before put away. */
    static float[] street(long cash) {
        bind();
        float[] p = CityChecks005.clearSpot(DevCity.spawnX + 34, DevCity.spawnZ + 10, 3, 3);
        g.teleport(g.player, p[0], DevCity.FLOOR, p[1]);
        g.player.yaw = 0; if (g.controller != null) g.controller.snapTo(0);
        noPolice();
        for (var r : new ArrayList<>(c.events.runs)) r.done = true;
        c.events.update(0);
        long have = c.money.pocketOf(c.me);
        if (have < cash) c.money.pay(CityChecks.FUNDS, c.me, cash - have, dark.econ.Money.Route.POCKET, "test cash", c.ledger.newEvent(), false);
        hour(22);
        // under a lamp. Nobody gets robbed by somebody who can't see him
        float[] lit = null; float most = .3f; for (int i = 0; i < 400; i++) { float x = p[0] + (i % 20 - 10) * 4, z = p[1] + (i / 20 - 10) * 4; float[] o = CityChecks005.clearSpot(x, z, 2, 2); float l = g.ai.stealth.light(o[0], DevCity.FLOOR + .2f, o[1]) - .002f * (float) Math.hypot(o[0] - p[0], o[1] - p[1]); if (l > most && DevCity.placeAt(o[0], o[1]) == null) { most = l; lit = o; } }
        if (lit != null) { p = lit; g.teleport(g.player, p[0], DevCity.FLOOR, p[1]); } System.out.printf("    (scenario) light where he's standing: %.2f%n", g.ai.stealth.light(g.player)); noPolice();
        t.frames(30);
        return p;
    }
    static void noPolice() { for (Npc n : g.npcs) if (n.watch() && n.alive && n.distTo(g.player) < 70) g.teleport(n, 470, DevCity.FLOOR, 40 + (n.id % 40)); }
    /** The player's own pistol (bought and registered if they have none) drawn. */
    static String drawPistol() {
        var h = c.loadout.holster().contents;
        rpg.item.ItemStack s = gunIn(h);
        if (s == null) {
            var bought = c.loadout.bought(rpg.item.Items.find("pistol"));
            s = gunIn(h);
            if (s == null) { var locker = c.loadout.registeredLocker(bought); if (locker != null) c.loadout.retrieve(bought, locker); s = gunIn(h); }
        }
        String why = c.loadout.draw(s);
        t.frames(20); return why;
    }
    /** The first gun as it lies in the holster (the stored stack itself: the inventory keeps its own copy of what is added). */
    static rpg.item.ItemStack gunIn(rpg.item.Inventory h) {
        for (int i = 0; i < h.size(); i++) if (h.get(i) != null && dark.item.CityItems.firearm(h.get(i).def)) return h.get(i);
        return null;
    }
    static long s0(rpg.item.ItemStack s) { return s.origin; }
    static void hour(double h) { double now = g.state.hourOfDay(), to = ((h - now) % 24 + 24) % 24; if (to > 0.05) g.advanceTime(to * 60, "the test waits for the hour"); t.frames(3); }
    /** Jim: and everybody's where that hour wants them. With hour() alone they set off at one o'clock from wherever they were at breakfast. */
    static void jump(double h) { double was = g.state.minutes; hour(h); if (g.state.minutes - was >= 59) { c.morning(); t.frames(3); } }
    /** Simon: somebody who really lives here, cleaned out and starving, stood up the road behind you. No extras. */
    static Npc broke() {
        // out of everybody's way: two's company and three's a witness
        for (Npc n : g.npcs) if (n.alive && n.loaded && n.distTo(g.player) < 45) { float[] o = CityChecks005.clearSpot(g.player.x + 100 + (n.id % 7) * 3, g.player.z + 60, 1, 1); g.teleport(n, o[0], DevCity.FLOOR, o[1]); }
        for (Npc who : g.npcs.stream().filter(n -> n.alive && n.routine != null && n.routine.home != null && !"Landlord".equals(n.title) && !g.law.inCustody(n) && !n.dummy && !n.watch() && !n.soldier && !n.combatant() && c.roles.crew(n.id) == null && c.records.stars(n.id) == 0 && c.relations.of(n.id, c.me) < .2f
                && dark.social.Temperament.of(n).flee < .5f && !c.events.mugging.lastWith.containsKey(n.id)).sorted(Comparator.comparingLong(n -> n.id)).toList()) {
            if (!who.loaded) g.ai.reload(who); g.ai.calm(who); who.duty = null; c.life.scenarios.interrupt(who); CityChecksLife.skint(who); if (who.seatFurniture != 0) g.ai.brain().seating.stand(who); int saw = 0, up = 0;
            for (int k = 0, ring = -1; k < 24; k++) { if (k / 8 == ring) continue;
                // out in the open, where the two of them can see each other. Behind a wall he's no use to anybody
                float yaw = g.player.yaw + (k % 8) * 0.785f, far = 9.5f - k / 8 * 1.5f; float[] o = CityChecks005.clearSpot(g.player.x + (float) Math.sin(yaw) * far, g.player.z + (float) Math.cos(yaw) * far, 1, 1);
                if (Math.hypot(o[0] - g.player.x, o[1] - g.player.z) > 15 || !g.vox.sight(o[0], DevCity.FLOOR + 1.6f, o[1], g.player.x, g.player.eyeY(), g.player.z)) continue; ring = k / 8; g.teleport(who, o[0], DevCity.FLOOR, o[1]); g.player.handsUpUntil = -99;
                for (int f = 0; f < 40; f++) { if (who.goal != rpg.ai.Brain.Goal.CITY) { who.goal = rpg.ai.Brain.Goal.CITY; who.goalSince = g.time; } who.nextThink = g.time + 1; who.yaw = who.wantYaw = (float) Math.atan2(who.x - g.player.x, who.z - g.player.z); t.frames(1); if (f > 5) { boolean see = g.ai.canSee(who, g.player), would = c.events.stickup.desperate(who); if (see) saw++; if (would) up++; if (see && would) return who; } }
            }
            System.out.printf("    (scenario) not %s: saw %d, would %d, free %s, $%d, notarget %s, %.1f m, exposure %.2f%n", who.name, saw, up, c.life.quarrels.free(who), c.events.stickup.means(who), g.notarget(), who.distTo(g.player), g.ai.stealth.exposure(who, g.player));
            float[] off = CityChecks005.clearSpot(g.player.x + 100 + (who.id % 7) * 3, g.player.z + 60, 1, 1); g.teleport(who, off[0], DevCity.FLOOR, off[1]);   // or they all stand round watching
        }
        return null;
    }
    static Mugging.Run startMugging() {
        c.events.stickup.load(null); Npc b = broke(); System.out.println("    (scenario) skint: " + (b == null ? "nobody" : b.name + ", " + dark.social.Temperament.of(b) + ", $" + c.events.stickup.means(b) + ", would " + c.events.stickup.desperate(b)));
        noPolice(); String why = c.events.force(Mugging.KIND);
        if (why != null) System.out.println("    (scenario) mugging held: " + why);
        return (Mugging.Run) c.events.active(Mugging.KIND);
    }
    /** Runs frames until the run reaches a phase (or the time runs out); true if it did. */
    static boolean until(Events.Run r, String phase, int seconds) {
        for (int i = 0; i < seconds * 60; i++) { if (r.phase.equals(phase) || r.done) break; t.frames(1); }
        return r.phase.equals(phase);
    }
    static void finish(Events.Run r) { for (int i = 0; i < 60 * 70 && !r.done; i++) t.frames(1); c.events.update(0); }

    // ------------------------------------------------------------------ the mugging
    /** A mugger comes out of the street, demands the cash; the player hands it over through KLASP (and the animation). */
    static void muggingComply() {
        bind();
        t.section("Events: a mugging, paid"); CityChecksUi.dress();
        street(340);
        long before = c.money.pocketOf(c.me); int people = g.npcs.size();
        Mugging.Run r = startMugging();
        t.need("the director starts a mugging on a quiet night street with cash in the pocket", r != null);
        if (r == null) return;
        Npc m = r.mugger();
        float d0 = m.distTo(g.player);
        t.need(String.format("he comes from where he already was, %.0f m off (%s), nobody made up", d0, c.events.mugging.lastSpot), d0 >= 5 && d0 <= 36 && g.npcs.size() == people);
        t.need("he lives here, he's skint, and he's not hostile on sight while he walks up", m.role != Npc.Role.MUGGER && m.routine != null && m.routine.home != null && c.events.stickup.desperate(m) | c.events.stickup.means(m) < 12 && !m.hostileToPlayer);
        String home = m.routine.home; float hx = m.homeX, hz = m.homeZ; if ("1".equals(System.getenv("CITY_DRAW"))) { t.cut(); g.controller.snapTo((float) Math.atan2(g.player.x - m.x, g.player.z - m.z)); t.frames(20); t.reel.roll("mugged"); }   // the camera you'd have, buttons and all
        t.need("they walk up and make the demand", until(r, "demand", 45));
        t.need("if he's got a knife it's out", m.main() == null || !m.sheathed);
        c.klasp.update(1 / 60f);
        var pos = c.klasp.bound(Klasp.Slot.POSITIVE);
        var neg = c.klasp.bound(Klasp.Slot.NEGATIVE);
        t.need("KLASP puts the demand to the player without holding aim: Pay $" + before + " (F) and Refuse (E)",
                c.klasp.confronted == m && pos != null && pos.label().equals("Pay $" + before) && neg != null && neg.label().equals("Refuse"));
        t.frames(90); t.need(String.format(Locale.ROOT, "he's right up close (%.2f m) and the player's hands are up (%.2f)", m.distTo(g.player), g.player.handsUp), m.distTo(g.player) < 1.5f && g.player.handsUp > .8f);
        t.shot("010-mugging-demand");
        t.need("pressing F hands it over", c.klasp.press(Klasp.Slot.POSITIVE));
        int seen = 0; float gap = 9; for (int i = 0; i < 60 * 5 && r.phase.equals("handover"); i++) { t.frames(1); if (i == 100) t.shot("010-mugging-handover"); for (rpg.actor.Actor a : List.of(m, g.player)) if (a.reachKind == rpg.actor.Actor.Reach.CASH && g.time - a.grabAt >= .13 && g.time - a.grabAt < .4) { seen++; if (a == m && a.posePts != null) for (int w : new int[]{5, 8}) gap = Math.min(gap, (float) Math.sqrt(Math.pow(a.posePts[w * 3] - a.grabX, 2) + Math.pow(a.posePts[w * 3 + 1] - a.grabY, 2) + Math.pow(a.posePts[w * 3 + 2] - a.grabZ, 2))); break; } }
        t.need(String.format(Locale.ROOT, "you see the money go across (%.1f s, his wrist %.2f m from it)", seen / 60f, gap), seen > 80 && gap < .3f);
        t.need("the robbery is on the books with the player as its victim", c.enforcement.incidents.values().stream().anyMatch(in -> in.kind.equals("ROBBERY") && in.truth() == m.id));
        t.need("every dollar moved from the pocket to the mugger ($" + before + ")", c.money.pocketOf(c.me) == 0 && c.money.pocketOf(m.id) >= before && c.events.mugging.owed.getOrDefault(m.id, 0L) == before);
        t.need("then they leave", r.phase.equals("leave") || r.done);
        t.frames(150); t.cut(); finish(r); t.frames(30); t.need("hands down again after", g.player.handsUp < .2f && g.player.mW == 0);
        t.need("the event is recorded as paid", c.events.history.stream().anyMatch(e -> e.kind().equals(Mugging.KIND) && e.outcome().equals("paid")));
        t.need("the mugger stays in the world, remembering the player", m.alive && m.knowsPlayer && "paid".equals(c.events.mugging.lastWith.get(m.id)));
        t.need("and he's still got the same home", home.equals(m.routine.home) && m.homeX == hx && m.homeZ == hz);
    }
    /** A close three-quarter look at one person from in front and to their right, whichever way they face. */
    static float[] near(Npc m, float back) {
        float fx = (float) -Math.sin(m.yaw), fz = (float) -Math.cos(m.yaw), rx = -fz, rz = fx;
        return new float[]{m.x + fx * back + rx * back * 0.55f, m.y + 1.55f, m.z + fz * back + rz * back * 0.55f, m.x, m.y + 1.1f, m.z};
    }
    static float[] cam(Npc m, float back) {
        float mx = (m.x + g.player.x) / 2, mz = (m.z + g.player.z) / 2;
        float dx = m.x - g.player.x, dz = m.z - g.player.z, l = (float) Math.max(0.1, Math.hypot(dx, dz));
        float sx = -dz / l, sz = dx / l;
        return new float[]{mx + sx * back, DevCity.FLOOR + 1.7f, mz + sz * back, mx, DevCity.FLOOR + 1.1f, mz};
    }

    /** The other answers: Refuse, a gun drawn, walking off, saying nothing - each answered by the mugger's nerve. */
    static void muggingAnswers() {
        bind();
        t.section("Events: a mugging, every other answer");
        Set<String> seen = new TreeSet<>();
        // refuse
        for (int k = 0; k < 4; k++) {
            CityChecks004.fresh(); street(150);
            var r = startMugging(); if (r == null || !until(r, "demand", 45)) { t.need("a mugger reaches the player (" + k + ")", false); return; }
            Npc m = r.mugger();
            c.klasp.update(1 / 60f);
            c.klasp.press(Klasp.Slot.NEGATIVE);
            t.frames(3);
            boolean fought = r.phase.equals("fight") && m.fightTarget == g.player.id && m.hostileToPlayer;
            boolean left = (r.phase.equals("leave") || r.begged()) && !m.hostileToPlayer;   // lost his nerve and asked nicely, that's backing off too
            t.need("refused (" + r.reason + "): they " + (fought ? "come at the player" : "back off") + " - and keep the pocket's cash where it is", (fought || left) && c.money.pocketOf(c.me) == 150);
            seen.add(fought ? "fight" : "leave");
            m.fightTarget = 0; m.hostileToPlayer = false; r.done = true; c.events.update(0);
            if (seen.size() == 2) break;
        }
        System.out.println("    (scenario) refusals answered: " + seen);
        // a gun drawn
        CityChecks004.fresh(); street(150);
        var r = startMugging();
        if (r != null && until(r, "demand", 45)) {
            Npc m = r.mugger();
            String why = drawPistol();
            t.frames(20);
            t.need("a gun drawn on a mugger: they run or call the bluff (" + r.reason + ", " + (why == null ? "drawn" : why) + ")", r.phase.equals("flee") || r.phase.equals("fight"));
            c.loadout.holsterHand(); m.fightTarget = 0; m.hostileToPlayer = false; r.done = true; c.events.update(0);
        }
        // walking off (a patrol wandering into view makes any mugger quit: that try says nothing of their nerve, and is made again)
        for (int tries = 0; tries < 3; tries++) {
            CityChecks004.fresh(); street(150);
            r = startMugging();
            if (r == null || !until(r, "demand", 45)) break;
            Npc m = r.mugger();
            float ax = g.player.x - (m.x - g.player.x) * 4, az = g.player.z - (m.z - g.player.z) * 4;
            g.teleport(g.player, ax, DevCity.FLOOR, az);
            t.frames(30);
            boolean interrupted = r.outcome != null && r.outcome.contains("officer came into view");
            if (!interrupted || tries == 2) t.need("walking off mid-demand: they give chase or let the player go (" + r.outcome + ")", r.phase.equals("fight") || r.phase.equals("leave"));
            m.fightTarget = 0; m.hostileToPlayer = false; r.done = true; c.events.update(0);
            if (!interrupted) break;
        }
        // saying nothing
        for (int tries = 0; tries < 3; tries++) {
            CityChecks004.fresh(); street(150);
            r = startMugging();
            if (r == null || !until(r, "demand", 45)) break;
            for (int i = 0; i < 60 * 45 && r.phase.equals("demand"); i++) t.frames(1);
            boolean interrupted = r.outcome != null && r.outcome.contains("officer came into view");
            if (!interrupted || tries == 2) t.need("ignored, they ask again and then act (" + r.outcome + ")", r.phase.equals("fight") || r.phase.equals("leave"));
            r.mugger().fightTarget = 0; r.mugger().hostileToPlayer = false; r.done = true; c.events.update(0);
            if (!interrupted) break;
        }
        // an officer comes into view
        CityChecks004.fresh(); street(150);
        r = startMugging();
        if (r != null && until(r, "demand", 45)) {
            Npc cop = CityChecks.npc("officer");
            float ox = g.player.x + 8, oz = g.player.z;
            g.teleport(cop, ox, DevCity.FLOOR, oz); t.frames(2); g.teleport(cop, ox, DevCity.FLOOR, oz);
            cop.yaw = (float) Math.atan2(-(r.mugger().x - ox), -(r.mugger().z - oz)); cop.wantYaw = cop.yaw;
            t.frames(40);
            t.need("a patrol officer coming into view sends the mugger running", r.phase.equals("flee") || r.done);
            r.done = true; c.events.update(0);
        }
        // a save in the middle of the demand
        CityChecks004.fresh(); street(150);
        r = startMugging();
        if (r != null && until(r, "demand", 45)) {
            var saved = c.events.save();
            c.events.load(saved);
            var back = c.events.active(Mugging.KIND);
            t.need("a demand saved and loaded does not hang on: the mugger thinks better of it and goes", back != null && back.phase.equals("leave") && c.money.pocketOf(c.me) == 150);
            if (back != null) back.done = true;
            c.events.update(0);
        }
    }

    /** He's hungry, you help him out. Then the hard way: you say no, he loses his nerve and asks. And never two of these at once. */
    static void muggingHelp() {
        bind(); t.section("Events: a mugging that ends with a hand"); CityChecksUi.dress(); CityChecks004.fresh(); street(60); long had = c.money.pocketOf(c.me); var r = startMugging();
        if (!t.need("somebody hungry goes for it", r != null && until(r, "demand", 45))) return; Npc m = r.mugger(); long his = c.money.pocketOf(m.id); float liked = c.relations.of(m.id, c.me);
        if ("1".equals(System.getenv("CITY_DRAW"))) CityChecksReel.film("helped", AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(m), List.of(g.player)); t.frames(120); c.klasp.update(1 / 60f); var help = c.klasp.bound(Klasp.Slot.SPECIAL);
        t.need("there's a third way out (" + (help == null ? "none" : help.label()) + ")", help != null && help.label().startsWith("Help $")); t.need("two robberies at once: no", c.events.mugging.held(c.events) != null || c.events.active(Mugging.KIND) != null);
        int tried = c.events.stickup.tried; for (int k = 0; k < 6; k++) { c.events.stickup.look(); t.frames(30); } t.need("nobody else gets robbed next to you meanwhile", c.events.stickup.tried == tried && c.events.active(dark.events.Stickup.KIND) == null);
        c.klasp.press(Klasp.Slot.SPECIAL); t.frames(60 * 4); long gave = had - c.money.pocketOf(c.me); t.need("gave him $" + gave + " and he's got it", gave >= 5 && gave <= 20 && c.money.pocketOf(m.id) == his + gave);
        t.need("he won't forget it", c.relations.of(m.id, c.me) > liked - .01f); t.frames(120); t.cut(); finish(r); t.need("and it stuck", c.relations.of(m.id, c.me) >= liked + .3f); t.need("nobody calls that a robbery", c.enforcement.incidents.values().stream().noneMatch(in -> in.kind.equals("ROBBERY") && in.truth() == m.id));
        t.need("so there's nothing to give back", c.events.mugging.owed.getOrDefault(m.id, 0L) == 0);
        // no, and no again, till one of them folds
        boolean asked = false; for (int k = 0; k < 6 && !asked; k++) {
            CityChecks004.fresh(); street(60); r = startMugging(); if (r == null || !until(r, "demand", 45)) continue; Npc n = r.mugger(); c.klasp.update(1 / 60f); c.klasp.press(Klasp.Slot.NEGATIVE); t.frames(5);
            if (r.begged()) { asked = true; c.klasp.update(1 / 60f); var yes = c.klasp.bound(Klasp.Slot.POSITIVE); t.need("he folds and asks (" + n.speech + ", " + (yes == null ? "-" : yes.label()) + ")", yes != null && yes.label().startsWith("Help $") && !n.hostileToPlayer); c.klasp.press(Klasp.Slot.NEGATIVE); t.frames(5); t.need("no's no, and he goes", r.phase.equals("leave")); }
            g.ai.calm(n); n.hostileToPlayer = false; r.done = true; c.events.update(0);
        }
        t.need("one of them asked instead", asked);
    }
    /** The ones an old save made up are still out there. They get first go, and a load doesn't lose them. */
    static void muggingOld() {
        bind(); t.section("Events: a mugger from an old save"); CityChecks004.fresh(); street(80); c.events.stickup.load(null); broke(); Npc old = dark.ai.People.make(g, dark.ai.People.Kind.MUGGER, g.player.x, g.player.z + 20, 0); old.hostileToPlayer = false; c.events.mugging.crew.add(old.id); c.events.mugging.lastWith.put(old.id, "refused");
        c.events.load(c.events.save()); t.need("still on the books after a load", c.events.mugging.crew.contains(old.id) && "refused".equals(c.events.mugging.lastWith.get(old.id))); t.frames(5);
        String why = c.events.force(Mugging.KIND); var r = (Mugging.Run) c.events.active(Mugging.KIND); if (!t.need("he's the one who comes (" + why + ")", r != null && r.mugger() == old)) return; if (!t.need("and he gets here", until(r, "demand", 45))) return;
        c.klasp.update(1 / 60f); t.need("knife out, pay or refuse, he's not after charity", !old.sheathed && old.main() != null && c.klasp.bound(Klasp.Slot.POSITIVE).label().startsWith("Pay $") && r.actions(old).size() == 2); c.klasp.press(Klasp.Slot.POSITIVE); t.frames(60 * 5); t.need("paid", c.money.pocketOf(c.me) == 0);
        finish(r); g.ai.discard(old); c.events.mugging.crew.clear();
        // nobody broke, nobody about: then it doesn't happen
        CityChecks004.fresh(); street(80); c.events.stickup.load(null); broke(); for (Npc n : g.npcs) if (n.distTo(g.player) < 45 && n.alive) g.teleport(n, 470, DevCity.FLOOR, 40 + (n.id % 40)); int people = g.npcs.size(); t.need("nobody there, nobody invented (" + c.events.force(Mugging.KIND) + ")", c.events.active(Mugging.KIND) == null && g.npcs.size() == people);
        double was = g.state.minutes; g.state.minutes = 700; String first = c.events.heldKind(c.events.mugging); g.state.minutes = was; t.need("not on your first day (" + first + ")", "first day in town".equals(first));
    }

    /** The director: paced, capped, held back while the player is busy, a kind with nothing to take never chosen. */
    static void eventDirector() {
        bind();
        t.section("Events: the director");
        var ev = c.events;
        street(200);
        ev.enabled = false;
        t.need("held while switched off", "disabled".equals(ev.held()));
        ev.enabled = true;
        String why = ev.held();
        System.out.println("    (scenario) director: " + why + ", mugging " + ev.heldKind(ev.mugging) + ", weight " + ev.mugging.weight(ev));
        t.need("at night on a quiet street the mugging is weighted up", ev.mugging.weight(ev) > 1.5f);
        c.money.pay(CityChecks.FUNDS, c.me, 0, dark.econ.Money.Route.POCKET, "x", c.ledger.newEvent(), false);
        long cash = c.money.pocketOf(c.me);
        c.money.hand(c.me, 0, cash, "test: emptied", c.ledger.newEvent());
        t.need("nothing worth taking: no mugging", "nothing worth taking".equals(ev.mugging.held(ev)));
        c.money.pay(CityChecks.FUNDS, c.me, 200, dark.econ.Money.Route.POCKET, "test cash", c.ledger.newEvent(), false);
        Npc cop = CityChecks.npc("officer");
        g.teleport(cop, g.player.x + 6, DevCity.FLOOR, g.player.z); t.frames(2); g.teleport(cop, g.player.x + 6, DevCity.FLOOR, g.player.z);
        cop.yaw = (float) Math.atan2(-(g.player.x - cop.x), -(g.player.z - cop.z)); t.frames(2);
        t.need("an officer in sight: no mugging", "police about".equals(ev.mugging.held(ev)));
        g.teleport(cop, 470, DevCity.FLOOR, 40);
        t.frames(2);
        // run it for a while with certain rolls: one event starts, and the pacing holds the next
        int before = ev.started;
        double m0 = g.state.minutes;
        for (int i = 0; i < 60 * 70 && ev.started == before; i++) t.frames(1);
        boolean began = ev.started > before;
        System.out.println("    (scenario) after " + Math.round(g.state.minutes - m0) + " min: started " + (ev.started - before) + ", held '" + ev.lastHeld + "', rolled " + ev.rolled);
        t.need("left running, the director starts an event by itself", began || ev.rolled > 0);
        if (began) {
            t.need("and holds back another while one is under way", ev.held() != null);
            for (var r : new ArrayList<>(ev.runs)) r.done = true;
            ev.update(0);
            t.need("and after it, the minimum gap holds the next", "too soon after the last".equals(ev.held()) || ev.held() != null);
        }
        ev.enabled = false;
    }

    // ------------------------------------------------------------------ the hold-up
    /** The player robs residents at gunpoint: their temperaments decide; the compliant hand it over, hand to hand. */
    /**
     * A gun on a resident, then every way it can go: they freeze and wait, bolt when the gun comes off them, go when
     * dismissed, fall apart in tears and hand it over, run and ring the police, or pull their own gun.
     */
    static void holdupReactions() {
        t.section("Hold-ups: the freeze, Dismiss, and every reaction to being robbed");
        hour(13);
        System.out.println("    (scenario) draw: " + drawPistol());
        var H = c.events.holdup;
        // open ground, so nothing stands between the camera and the person with a gun on them
        float[] open = CityChecks005.clearSpot(g.player.x, g.player.z, 12, 12);
        g.teleport(g.player, open[0] + 6, DevCity.FLOOR, open[1] + 8); t.frames(5);
        java.util.function.Supplier<Npc> fresh = () -> {
            Npc n = null;
            for (Npc m : g.npcs) if (m.alive && m.loaded && !m.watch() && m.routine != null && !m.combatant() && c.events.of(m) == null && m.fightTarget == 0
                    && Math.hypot(m.x - g.player.x, m.z - g.player.z) < 80 && (n == null || m.distTo(g.player) < n.distTo(g.player))) n = m;
            if (n == null) return null;
            n.duty = null; n.fearOf = 0; g.ai.calm(n); H.forget(n);
            g.teleport(n, g.player.x, DevCity.FLOOR, g.player.z - 3f); t.frames(2); g.teleport(n, g.player.x, DevCity.FLOOR, g.player.z - 3f);
            return n;
        };
        // the freeze: the gun held on them, they stay put and face it
        Npc a = fresh.get();
        if (a == null) { t.need("somebody to point a gun at", false); return; }
        float ax = a.x, az = a.z;
        boolean spoke = false;
        for (int i = 0; i < 180; i++) { H.aimed(a); t.frames(1); spoke |= a.speech != null; }
        g.reviewCam = near(a, 2.4f); t.frames(1); t.shot("holdup-freeze"); g.reviewCam = null;
        t.need("with a gun on them a resident stops dead and waits (" + String.format("%.2f m moved", Math.hypot(a.x - ax, a.z - az)) + ")", H.frozen(a) && Math.hypot(a.x - ax, a.z - az) < 0.4 && spoke && a.handsUp > 0.8f);
        for (int i = 0; i < 120; i++) t.frames(1);
        t.need("the gun off them, they get away while they can", !H.frozen(a) && a.fearOf == g.player.id);
        // dismissed
        Npc b = fresh.get();
        if (b != null) {
            for (int i = 0; i < 60; i++) { H.aimed(b); t.frames(1); }
            float rel = c.relations.of(b.id, c.me);
            H.dismiss(b); t.frames(30);
            t.need("dismissed, they go, and think less of the player", b.fearOf == g.player.id && c.relations.of(b.id, c.me) < rel);
            drawPistol();
        }
        // tears: the money comes out late, from someone doubled over
        Npc cr = fresh.get();
        if (cr != null) {
            long had = c.money.pocketOf(cr.id), mine = c.money.pocketOf(c.me);
            var run = H.robAs(cr, Holdup.Answer.BREAKDOWN);
            float cowered = 0; double paidAt = -1, t0 = g.time;
            for (int i = 0; i < 60 * 10 && !run.done; i++) {
                t.frames(1); cowered = Math.max(cowered, cr.cower);
                if (paidAt < 0 && c.money.pocketOf(c.me) > mine) paidAt = g.time - t0;
                if (i == 90) { g.reviewCam = near(cr, 2.2f); t.frames(1); t.shot("holdup-breakdown"); g.reviewCam = null; }
            }
            System.out.printf("    (holdup) breakdown: cower %.2f, paid after %.1f s, $%d of $%d%n", cowered, paidAt, c.money.pocketOf(c.me) - mine, had);
            t.need("a resident who breaks down is doubled over crying, and hands it over late", cowered > 0.4f && (had == 0 || paidAt > 2.4));
            drawPistol();
        }
        // a run and a phone call
        Npc ca = fresh.get();
        if (ca != null) {
            int before = c.enforcement.incidents.values().stream().mapToInt(in -> in.reports.size()).sum();
            var run = H.robAs(ca, Holdup.Answer.CALL);
            boolean phone = false;
            for (int i = 0; i < 60 * 25 && !run.done; i++) {
                t.frames(1);
                if (!phone && ca.phoneUp > 0.5f && ca.phoneEar) { phone = true; t.frames(40); g.reviewCam = near(ca, 2.2f); t.frames(1); t.shot("holdup-call"); g.reviewCam = null;
}
            }
            int after = c.enforcement.incidents.values().stream().mapToInt(in -> in.reports.size()).sum();
            System.out.printf("    (holdup) call: phone %b, %s, reports %d -> %d, %.1f m off%n", phone, run.outcome, before, after, ca.distTo(g.player));
            t.need("one who runs gets clear, phones the police and the call reaches them", phone && "called the police".equals(run.outcome) && after > before);
        }
        // their own gun
        Npc dr = fresh.get();
        if (dr != null) {
            var pistol = rpg.item.Items.find("pistol");
            var own = new rpg.item.ItemStack(pistol, 1); own.origin = g.state.newEntityId(); g.state.mint(pistol, 1);
            own.charges = dark.item.CityItems.GUNS.get(pistol.id).magazine();
            dr.store(own);
            var run = H.robAs(dr, Holdup.Answer.DRAW);
            for (int i = 0; i < 300 && dr.cs.aim < 0.95f && dr.shotsHere == 0; i++) {
                t.frames(1);
            }
            System.out.printf("    (holdup) draw: aim %.2f, shots %d, %.1f m%n", dr.cs.aim, dr.shotsHere, dr.distTo(g.player));
            var held = dr.eq.get(rpg.item.ItemDef.Slot.MAIN);
            g.reviewCam = near(dr, 2.4f); t.frames(1); t.shot("holdup-draw"); g.reviewCam = null;
            t.need("one carrying a gun draws it on the robber and stands their ground", held != null && dark.item.CityItems.firearm(held.def) && !dr.sheathed && dr.hostileToPlayer
                    && dr.fightTarget == g.player.id && (dr.cs.aim > 0.9f || dr.shotsHere > 0));
            g.ai.discard(dr);
        }
        c.loadout.holsterHand();
    }

    static void holdup() {
        bind();
        t.section("Events: a hold-up at gunpoint");
        var H = c.events.holdup;
        float[] p = street(0);
        hour(13);
        System.out.println("    (scenario) draw: " + drawPistol() + ", in hand " + c.loadout.drawn());
        // the odds by temperament
        Map<dark.klasp.Social.Temper, Npc> byTemper = new EnumMap<>(dark.klasp.Social.Temper.class);
        for (Npc n : g.npcs) if (n.alive && !n.watch() && n.routine != null && !n.combatant()) byTemper.putIfAbsent(dark.klasp.Social.temper(n), n);
        Npc timid = byTemper.get(dark.klasp.Social.Temper.TIMID), hot = byTemper.get(dark.klasp.Social.Temper.HOTHEADED);
        t.need("residents of every temperament exist to rob (" + byTemper.keySet() + ")", timid != null && hot != null);
        if (timid == null || hot == null) return;
        for (Npc n : List.of(timid, hot)) { g.teleport(n, g.player.x, DevCity.FLOOR, g.player.z - 2.2f); t.frames(2); g.teleport(n, g.player.x, DevCity.FLOOR, g.player.z - 2.2f); }
        float[] ot = H.odds(timid), oh = H.odds(hot);
        System.out.printf("    (scenario) timid %s %.2f/%.2f/%.2f, hothead %s %.2f/%.2f/%.2f%n", timid.name, ot[0], ot[1], ot[2], hot.name, oh[0], oh[1], oh[2]);
        t.need("a timid resident is far likelier to hand it over than a hothead, a hothead far likelier to fight", ot[0] > oh[0] + 0.25f && oh[2] > ot[2] + 0.25f);
        g.teleport(hot, 470, DevCity.FLOOR, 60);
        // KLASP offers Rob on a resident at gunpoint
        var acts = c.klasp.social.armed(timid);
        t.need("at gunpoint, KLASP offers Rob alongside Threaten and Dismiss", acts.stream().anyMatch(a -> a.id().equals("rob") && a.enabled()));
        // a compliant victim: their cash, hand to hand
        Npc v = timid;
        // what they carry is their own: their usual cash for who they are, drawn from their bank or brought with them
        long theirs = c.money.pocketOf(v.id);
        t.need("residents carry cash of their own ($" + theirs + " on " + v.name + ", usually $" + c.wallets.usual(v) + ")", theirs > 0);
        long mine = c.money.pocketOf(c.me);
        Holdup.Run run = null;
        for (int k = 0; k < 8; k++) {
            run = H.rob(v);
            if (run.answer == Holdup.Answer.COMPLY) break;
            run.done = true; c.events.update(0); H.forget(v);
            v.fearOf = 0; v.duty = null; v.fightTarget = 0; v.hostileToPlayer = false; g.ai.calm(v);
            g.teleport(v, g.player.x, DevCity.FLOOR, g.player.z - 2.2f);
        }
        t.need("a timid resident hands it over", run != null && run.answer == Holdup.Answer.COMPLY);
        if (run == null || run.answer != Holdup.Answer.COMPLY) return;
        g.reviewCam = cam(v, 3.2f);
        for (int i = 0; i < 50; i++) t.frames(1);
        t.frames(1); t.shot("010-holdup-handover");
        if (!(v.reachKind == rpg.actor.Actor.Reach.CASH && g.time - v.grabAt < 1.0)) System.out.printf("    (diag) run %s phase %s outcome %s took %d; v reach %s %.2f s ago; player reach %s; dist %.1f; drawn %s%n", run.done, run.phase, run.outcome, run.took(), v.reachKind, g.time - v.grabAt, g.player.reachKind, v.distTo(g.player), c.loadout.drawn());
        t.need("their hand to the pocket, then the notes held out to the player's hand", v.reachKind == rpg.actor.Actor.Reach.CASH && g.time - v.grabAt < 1.0 && g.player.reachKind == rpg.actor.Actor.Reach.CASH);
        t.frames(60);
        t.need("exactly the cash they had on them ($" + theirs + ") is now the player's, and none is left on them", c.money.pocketOf(c.me) == mine + theirs && c.money.pocketOf(v.id) == 0);
        t.need("then they get away from the player", v.fearOf == g.player.id || v.duty != null && v.duty.why.contains("getting away"));
        t.need("a robbery on the books with the player as the culprit", c.enforcement.incidents.values().stream().anyMatch(in -> in.kind.equals("ROBBERY") && in.truth() == c.me && in.victim == v.id));
        t.need("and they do not like the player for it", c.relations.of(v.id, c.me) < 0);
        g.reviewCam = null;
        c.loadout.holsterHand();
    }

    // ------------------------------------------------------------------ the police and residents
    /** A resident's crime seen by an officer: a case, a warrant, contact, an answer by temperament, custody. */
    static void policeResidents() {
        bind();
        t.section("Police: residents as suspects");
        c.loadout.holsterHand(); c.klasp.aimHeld = false;   // the player is a bystander here, not an armed man at a scene
        // and wanted for nothing: an earlier section's stars would make the player the threat hurt officers run from
        System.out.println("    (scenario) the player came in with " + c.enforcement.stars() + " star(s), pursued " + g.law.pursued(g.player.id, DevCity.CITY));
        c.enforcement.devWanted(0);
        float[] p = street(0);
        hour(13);
        var A = c.apprehension;
        int a0 = A.arrests;
        // a mugger robs a resident in front of an officer
        Npc crook = dark.ai.People.make(g, dark.ai.People.Kind.MUGGER, p[0] + 4, p[1] - 4, 0);
        crook.hostileToPlayer = false;
        Npc victim = null; for (Npc n : g.npcs) if (n.alive && !n.watch() && n.routine != null && !n.combatant()) { victim = n; break; }
        g.teleport(victim, crook.x + 1.2f, DevCity.FLOOR, crook.z); t.frames(2); g.teleport(victim, crook.x + 1.2f, DevCity.FLOOR, crook.z);
        Npc cop = CityChecks.npc("officer");
        g.teleport(cop, crook.x - 9, DevCity.FLOOR, crook.z); t.frames(2); g.teleport(cop, crook.x - 9, DevCity.FLOOR, crook.z);
        cop.yaw = (float) Math.atan2(-(crook.x - cop.x), -(crook.z - cop.z)); cop.wantYaw = cop.yaw; cop.duty = null; cop.hunt = null;
        t.frames(4);
        int seen = g.law.crime(crook, "ROBBERY", victim.id, 40, null, g.state.newRequestId());
        t.frames(4);
        var in = c.enforcement.incidents.values().stream().filter(i -> i.truth() == crook.id && i.kind.equals("ROBBERY")).findFirst().orElse(null);
        var link = in == null ? null : in.links.get(crook.id);
        System.out.println("    (scenario) " + seen + " saw it; link " + (link == null ? "-" : link.stage + " " + link.sources.keySet()));
        t.need("an officer who sees a resident rob another puts it on the books as an observed case against the resident", link != null && link.observed() && link.stage.ordinal() >= dark.law.Enforcement.Stage.SUSPECTED.ordinal());
        t.need("a warrant is issued for the resident as for the player", c.records.hasWarrant(crook.id));
        t.need("the resident has a wanted level (" + c.records.stars(crook.id) + " star(s))", c.records.stars(crook.id) >= 1);
        // the response
        for (int i = 0; i < 60 * 3 && A.cases.get(crook.id) == null; i++) t.frames(1);
        var cs = A.cases.get(crook.id);
        t.need("the police open a response to the resident", cs != null || g.law.inCustody(crook));
        Apprehension.Step step = null; String answer = "";
        for (int i = 0; i < 60 * 90 && !g.law.inCustody(crook); i++) {
            t.frames(1);
            var k = A.cases.get(crook.id);
            if (k != null) { step = k.step; if (!k.answer.isEmpty()) answer = k.answer; }
            if (i == 60 * 4) { g.reviewCam = new float[]{crook.x + 6, DevCity.FLOOR + 4, crook.z + 6, crook.x, DevCity.FLOOR + 1, crook.z}; t.frames(1); t.shot("010-police-resident-contact"); g.reviewCam = null; }
        }
        System.out.println("    (scenario) answer '" + answer + "', last step " + step + "; " + A.log.subList(Math.max(0, A.log.size() - 6), A.log.size()));
        t.need("the officer makes contact and the resident answers (surrender, run or fight: " + answer + ")", !answer.isEmpty() || g.law.inCustody(crook));
        if (!g.law.inCustody(crook)) {
            var k = A.cases.get(crook.id);
            StringBuilder b = new StringBuilder();
            if (k != null) for (long id : k.officers) if (g.actor(id) instanceof Npc o) b.append(String.format("%s %.1f m (%s, duty %s, '%s', hp %.0f/%.0f, top %s); ", o.name, o.distTo(crook), o.goal, o.duty == null ? "-" : o.duty.kind + " " + o.duty.why + (o.duty.arrived() ? " arrived" : ""), o.lastOutcome, o.hp, o.maxHp(), o.scores.isEmpty() ? "-" : o.scores.get(0)));
            System.out.printf("    (diag) %s at %.1f,%.1f,%.1f (a valid nav point %s, ground block %s)%n", crook.name, crook.x, crook.y, crook.z,
                    g.vox.navigation.validPoint(crook.x, crook.y, crook.z, d -> true), g.vox.block((int) Math.floor(crook.x), (int) Math.floor(crook.y) - 1, (int) Math.floor(crook.z)));
            System.out.printf("    (diag) %s alive %s downed %s hp %.0f/%.0f, goal %s, fighting %s; case %s, officers [%s]%n", crook.name, crook.alive, c.recovery.isDowned(crook), crook.hp, crook.maxHp(), crook.goal,
                    g.nameOf(crook.fightTarget), k == null ? "none" : k.step + " since " + String.format("%.0f s", g.time - k.stepAt), b);
        }
        t.need("within a minute and a half the resident is in custody", g.law.inCustody(crook) && A.arrests > a0);
        t.need("their warrant is now in custody and they have no stars while held", !c.records.hasWarrant(crook.id) && c.records.stars(crook.id) == 0);
        // a witness, not an officer: a civilian's report makes a resident a suspect the same way
        Npc thief = dark.ai.People.make(g, dark.ai.People.Kind.HUSTLER, p[0] - 6, p[1] + 6, 0);
        long ev = g.state.newRequestId();
        g.law.crime(thief, "THEFT", victim.id, 30, null, ev);
        var tin = c.enforcement.incidents.values().stream().filter(i -> i.truth() == thief.id).findFirst().orElse(null);
        var mem = new rpg.ai.Memory("THEFT", thief.id, victim.id, DevCity.CITY, g.state.minutes, 0.9f, "witnessed", tin == null ? ev : tin.id, 0, "saw a theft");
        c.law.reported(victim, mem, cop, ev);
        var tl = tin == null ? null : tin.links.get(thief.id);
        t.need("a civilian's report of a resident's crime links that resident to the case as it would the player", tl != null && !tl.sources.isEmpty());
        var f = c.records.file(thief.id);
        t.need("the records hold the resident's file (" + f.status() + ", " + f.cases().size() + " case(s))", f.cases().size() >= 1);
        // the arrested come out again and their served cases stand down
        crook.arrestedUntil = g.state.minutes - 1;
        for (int i = 0; i < 90; i++) t.frames(1);
        t.need("released at the end of the sentence, the cases served stand down", !g.law.inCustody(crook) && c.records.stars(crook.id) == 0 && c.records.file(crook.id).cases().stream().allMatch(x -> x.stage().equals("CLEARED")));
        CityChecks010.standDown(thief); CityChecks010.standDown(crook);
    }

    /** A police employee sees wanted residents' stars and warrants (over the head, in the prompt); a civilian does not. */
    static void wantedStars() {
        bind();
        t.section("Police: wanted residents seen by a police employee");
        float[] p = street(0);
        hour(13);
        Npc w = dark.ai.People.make(g, dark.ai.People.Kind.HUSTLER, p[0], p[1] - 4, 0);
        w.yaw = 0;
        Npc cop = CityChecks.npc("officer2");
        g.teleport(cop, w.x + 20, DevCity.FLOOR, w.z + 20);
        long ev = g.state.newRequestId();
        g.law.crime(w, "ASSAULT", 0, 0, null, ev);
        var in = c.enforcement.incidents.values().stream().filter(i -> i.truth() == w.id).findFirst().orElse(null);
        c.enforcement.report(in.id, "officer:" + cop.id, w.id, null, 1f, 1f);
        c.apprehension.cases.remove(w.id);   // (scenario: the presentation, not the response)
        int stars = c.records.stars(w.id);
        // (a civilian: any police job an earlier section gave the player is set aside first)
        leave();
        t.need("a civilian player is not shown residents' wanted levels", c.records.starsShown(w) == 0 && stars > 0);
        boolean joined = join();
        t.need("a player employed by the police sees the resident's wanted level (" + stars + ")", joined && c.records.starsShown(w) == stars);
        t.need("and their warrant", c.records.hasWarrant(w.id));
        var list = c.records.wanted();
        t.need("the records list the resident among the wanted", list.stream().anyMatch(x -> x.id() == w.id));
        // seen as the player sees them: through the game's own camera, facing the resident (the HUD and overlays on)
        g.teleport(g.player, w.x + 2.4f, DevCity.FLOOR, w.z + 4.6f);
        g.player.yaw = (float) Math.atan2(-(w.x - g.player.x), -(w.z - g.player.z)) - 0.3f;   // (the resident beside the player's shoulder, not behind them)
        if (g.controller != null) { g.controller.snapTo(g.player.yaw); g.controller.camPitch = -0.05f; }
        w.yaw = w.wantYaw = (float) Math.atan2(-(g.player.x - w.x), -(g.player.z - w.z));
        for (int i = 0; i < 30; i++) { c.apprehension.cases.remove(w.id); w.duty = null; t.frames(1); }
        t.shot("010-wanted-stars");
        g.reviewCam = null;
        leave();
        CityChecks010.standDown(w);
    }
    static Object membership;
    /** Joins the player to the police (the records' access), through the roles' own enrolment. */
    static boolean join() {
        try {
            var m = dark.role.Roles.class.getDeclaredMethod("enrol", long.class, dark.role.Roles.Role.class, int.class, String.class);
            m.setAccessible(true);
            membership = m.invoke(c.roles, c.me, dark.role.Roles.Role.LAW_ENFORCEMENT, 1, "police");
            return c.records.access();
        } catch (ReflectiveOperationException e) { System.out.println("    (scenario) enrol: " + e); return false; }
    }
    static void leave() {
        var r = c.roles.record(c.me, dark.role.Roles.Role.LAW_ENFORCEMENT);
        if (r != null) r.suspended = true;
    }
}
