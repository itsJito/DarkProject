package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import astratto.cam.AstrattoCam;
import dark.ai.People;
import dark.ai.Quarrels;
import dark.ai.Routine;
import dark.role.Roles;
import dark.item.CityItems;
import dark.social.Temperament;
import dark.world.DevCity;
import java.util.*;
import rpg.ai.Brain;
import rpg.ai.Npc;

/** Simon: what people get up to when nobody told them to. CITY_ONLY=crewShouts, aidStays, stickups, lostCash, boxDay, breakIn, breakCaught, wallReport, copForce, breakWeek, lifeSave, rowFight, rowFriend, rowCalm, rowCools, rowPolice, rowPlayer, rowStreet */
final class CityChecksLife {
    private CityChecksLife() {}
    private static final List<Npc> cast = new ArrayList<>();
    private static float X, Z;

    private static void stage(String title, double hour) {
        t.section("Life: " + title); CityChecksEvents.bind(); CityChecks004.fresh(); CityChecksEvents.jump(hour);
        for (Npc n : cast) if (g.npcs.contains(n)) g.ai.discard(n); cast.clear(); c.life.quarrels.forget(); c.life.onlookers.forget(); c.life.motives.forget(); Quarrels.trace = true;
        float[] p = CityChecks005.clearSpot(DevCity.spawnX + 6, DevCity.spawnZ + 6, 5, 5); X = p[0]; Z = p[1];
        g.weatherSystem.force("clear", X, Z, 5); g.ui.console.core.set("ai_ignore_player", "1");
        t.at(X + 9, DevCity.FLOOR, Z + 9, 0); clear(); t.frames(60);
    }
    private static void clear() {
        for (Npc n : g.npcs) if (n.alive && !cast.contains(n) && Math.hypot(n.x - X, n.z - Z) < 45) { float[] o = CityChecks005.clearSpot(X + 90 + (n.id % 7) * 3, Z + 60, 1, 1); g.teleport(n, o[0], DevCity.FLOOR, o[1]); }
    }
    private static Npc one(Temperament want, String trait, float x, float z) {
        for (int i = 0; i < 60; i++) {
            Npc n = People.make(g, People.Kind.CIVILIAN, x, z, 0);
            int skip = cast.size(); for (Npc o : g.npcs) if (o.routine != null && o.routine.postPlace != null && !o.watch() && skip-- <= 0) {   // not all from the one flat, or nobody robs anybody
                var r = new Routine("life:" + n.id, "Local", Routine.Schedule.IDLE, o.routine.postPlace, o.routine.postPoint, null, trait, "");
                r.postX = x + (x - X); r.postY = DevCity.FLOOR; r.postZ = z + (z - Z); r.home = o.routine.home; n.routine = r; break;
            }
            n.hunger = n.fatigue = n.social = 0;
            if (Temperament.of(n) == want) { n.yaw = n.wantYaw = (float) Math.atan2(x - X, z - Z); cast.add(n); return n; }
            g.ai.discard(n);
        }
        throw new IllegalStateException("nobody in town's " + want);
    }
    /** Six people with better things to do, all round it. */
    private static List<Npc> street() {
        var l = new ArrayList<Npc>(); Object[][] who = {{Temperament.CURIOUS, "nosy"}, {Temperament.CURIOUS, "talkative"}, {Temperament.TIMID, "nervous"}, {Temperament.ANXIOUS, "nervous"}, {Temperament.ASSERTIVE, "cheerful"}, {Temperament.VOLATILE, "restless"}};
        for (int i = 0; i < who.length; i++) { double a = i * Math.PI / 3 + .3; l.add(one((Temperament) who[i][0], (String) who[i][1], X + 7 * (float) Math.cos(a), Z + 7 * (float) Math.sin(a))); }
        return l;
    }
    private static String words(Npc n) { return n.speech == null ? "" : n.speech; }
    private static final Map<Long, String> heard = new HashMap<>();
    private static void listen() { for (Npc n : cast) { String s = words(n); if (!s.isEmpty() && !s.equals(heard.put(n.id, s))) System.out.printf(Locale.ROOT, "      (says) %.1f %s: %s%n", g.time, n.name, s); } }

    /** Every crew, every old line that gave them away, and nobody gets a cop out of it. */
    static void crewShouts() {
        stage("crews don't call the cops", 13);
        for (Roles.Role r : new Roles.Role[]{Roles.Role.YAKUZA, Roles.Role.MAFIA, Roles.Role.DEMONIOS, Roles.Role.KINFOLK}) {
            Npc n = g.npcs.stream().filter(o -> o.alive && c.roles.crew(o.id) != null && c.roles.crew(o.id).role == r).findFirst().orElse(null);
            if (n == null && r == Roles.Role.YAKUZA) { n = People.make(g, People.Kind.YAKUZA, X, Z, 0); cast.add(n); }
            if (!t.need("somebody from " + r, n != null)) continue;
            var out = new ArrayList<String>();
            for (String s : List.of("Somebody call the cops! They're waving a weapon around!", "Somebody call the police!", "Help! Somebody call the police!", "Where's a cop when you need one?", "Police!", "I'd better call the police.")) { n.speech = null; n.speechUntil = -1; g.ai.reply(n, s); out.add(words(n)); }
            System.out.println("    (crew) " + r + ": " + out);
            t.need(r + " say something else", out.stream().noneMatch(s -> s.matches("(?i).*\\b(call|need|where's a) ?(the |a )?(cops?|police).*|Police!")));
        }
        // the real thing: a gun out in front of one of them till he's sick of it, an officer in earshot
        Npc y = g.npcs.stream().filter(o -> o.alive && c.roles.crew(o.id) != null && c.roles.crew(o.id).role == Roles.Role.YAKUZA).findFirst().orElse(null); Npc cop = People.make(g, People.Kind.POLICE, X + 12, Z, 0); cast.add(cop);
        if (y == null) return; if (!cast.contains(y)) cast.add(y);
        g.ui.console.core.set("ai_ignore_player", "0"); g.teleport(y, X, DevCity.FLOOR, Z); t.at(X + 3, DevCity.FLOOR, Z, 0); t.frames(10);
        var said = new LinkedHashSet<String>(); cop.watchTarget = 0;
        for (int i = 0; i < 5; i++) { y.yaw = y.wantYaw = (float) Math.atan2(y.x - g.player.x, y.z - g.player.z); y.goal = Brain.Goal.CITY; y.fightTarget = 0; y.armsSaidAt = -99; y.speech = null; y.speechUntil = -1; cop.yaw = (float) Math.atan2(cop.x + 20 - X, 0); g.ai.arms.shown(g.player, rpg.ai.Arms.Kind.SWING); if (y.speech != null) said.add(y.speech); t.frames(5); }
        System.out.println("    (crew) " + y.name + " with a weapon waved at him " + y.armsSeen + " times: " + said);
        t.need("he noticed it often enough to have called somebody (" + y.armsSeen + ")", y.armsSeen >= 3); t.need("and never asked for a cop", said.stream().noneMatch(s -> s.toLowerCase(Locale.ROOT).matches(".*(call|get|need).*(cop|police).*")));
        g.ui.console.core.set("ai_ignore_player", "1");
    }

    /** Two hotheads walk into each other. Nobody tells them to argue. */
    /** Both ends off X, Z. Something in the way? The whole scene moves over till there isn't. */
    private static boolean way(float ax, float az, float bx, float bz, float half) { float[] p = CityChecks.way(X, Z, ax, az, bx, bz, half, cast); if (p == null) return false; X = p[0]; Z = p[1]; return true; }
    private static Quarrels.Row collide(Npc a, Npc b, int seconds) {
        var q = c.life.quarrels;
        float near = 9; int b0 = q.bumps;
        for (int f = 0; f < seconds * 60; f++) {
            Quarrels.Row r = q.of(a); if (r != null) return r; near = Math.min(near, a.distTo(b));
            if (f % 240 == 239) { System.out.printf(Locale.ROOT, "      (bump) closest %.2f m, %d bumps%n", near, q.bumps - b0); near = 9; }
            if (f % 240 == 0) {   // from another side every go, they remember a road that didn't work
                double k = f / 240 * .7; for (int go = 0; go < 9 && !CityChecks.open(X - 5 * (float) Math.cos(k), Z - 5 * (float) Math.sin(k), X + 5 * (float) Math.cos(k), Z + 5 * (float) Math.sin(k), .3f, List.of(a, b)); go++) k += .35; float cx = (float) Math.cos(k), cz = (float) Math.sin(k); q.forget();
                g.teleport(a, X - 2.2f * cx, DevCity.FLOOR, Z - 2.2f * cz); g.teleport(b, X + 2.2f * cx, DevCity.FLOOR, Z + 2.2f * cz);
                a.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, X + 5 * cx, Z + 5 * cz, Float.NaN, false, g.time + 3, "walking"); b.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, X - 5 * cx, Z - 5 * cz, Float.NaN, false, g.time + 3, "walking");
                for (Npc n : List.of(a, b)) { n.nextThink = 0; n.legs = null; n.hasGoalPos = false; n.navPauseUntil = 0; n.failStreak = 0; }
            }
            if (a.duty != null && a.distTo(b) < 1.1f) { a.duty = b.duty = null; a.nextThink = b.nextThink = 0; }
            t.frames(1);
        }
        return null;
    }
    private static void show(String name, Quarrels.Row r, int seconds, boolean film, Npc... with) {
        if (film) CityChecksReel.film(name, with.length > 0 ? AstrattoCam.Size.WIDE : AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(r.a, r.b), List.of(with));
        Quarrels.Step was = r.step; double over = was == Quarrels.Step.OVER ? g.time : -1; most = 0;
        for (int f = 0; f < seconds * 60 && (over < 0 || g.time - over < (with.length > 0 ? 12 : 5)); f++) {
            t.frames(1); listen(); most = Math.max(most, (int) g.npcs.stream().filter(c.life.onlookers::watching).filter(n -> n.distTo(r.x(), r.z()) < 12).count());
            if (r.step != was) { was = r.step; if (film && t.reel.rolling()) t.reel.mark(r.step == Quarrels.Step.BLOWS ? "the shove" : "over"); if (r.step == Quarrels.Step.OVER) over = g.time; }
        }
        if (film) t.cut();
        System.out.printf(Locale.ROOT, "    (row) %s: %s after %d turns, %d watching at most, hp %.0f and %.0f%n", name, r.end, r.turns, most, (double) r.a.hp, (double) r.b.hp);
    }
    private static int most;

    private static void alone() { for (Npc n : cast) if (g.npcs.contains(n)) g.ai.discard(n); cast.clear(); c.life.quarrels.forget(); c.life.onlookers.forget(); c.life.motives.forget(); }
    /** A mate who isn't having it, and somebody who knows them both and wants to go home. Nobody's told to do either. */
    static void rowFriend() {
        stage("a friend piles in", 13); boolean in = false; float was = 0;
        for (int go = 0; go < 8 && !in; go++) {
            alone(); Npc a = one(Temperament.VOLATILE, "restless", X - .7f, Z), b = one(Temperament.UNYIELDING, "gruff", X + .7f, Z), f = one(Temperament.UNYIELDING, "gruff", X + 3, Z + 4), w = one(Temperament.CURIOUS, "nosy", X - 4, Z + 5);
            c.relations.nudge(f.id, b.id, .5f, "old friends"); c.relations.nudge(b.id, f.id, .5f, "old friends"); was = c.relations.of(b.id, f.id); t.frames(20);
            var r = c.life.quarrels.start(a, b, Quarrels.Why.BUMP); show("friend" + go, r, 60, FILM, f); in = r.joined == f; if (in) t.need("being backed up counts for something", c.relations.of(b.id, f.id) > was);
        }
        t.need("the friend piled in", in);
    }
    static void rowCalm() {
        stage("somebody breaks it up", 13); boolean in = false;
        for (int go = 0; go < 5 && !in; go++) {
            alone(); Npc a = one(Temperament.VOLATILE, "restless", X - .7f, Z), b = one(Temperament.UNYIELDING, "gruff", X + .7f, Z), m = one(Temperament.MEDIATOR, "cheerful", X + 3, Z + 4), w = one(Temperament.CURIOUS, "nosy", X - 4, Z + 5);
            for (Npc n : List.of(a, b)) c.relations.nudge(m.id, n.id, .3f, "neighbours"); t.frames(20);
            var r = c.life.quarrels.start(a, b, Quarrels.Why.BUMP); show("calm" + go, r, 60, FILM, m); in = r.end == Quarrels.End.BROKEN_UP && r.calmer == m;
        }
        t.need("they got talked out of it", in);
    }

    /** One bleeding, one knocked out, a few people about. Somebody decent does something. Nobody's picked for it. */
    static void aidStays() {
        stage("somebody stays with the hurt one", 13); dark.ai.Aid.trace = true; var aid = c.life.aid; aid.forget(); int s0 = aid.stayed, t0 = aid.thanked;
        for (int go = 0; go < 2; go++) {
            alone(); aid.forget(); Npc v = one(Temperament.STEADY, "practical", X, Z), by = one(Temperament.VOLATILE, "restless", X + 1, Z);
            one(Temperament.PROTECTIVE, "protective", X - 6, Z + 4); one(Temperament.CURIOUS, "nosy", X + 6, Z + 5); one(Temperament.TIMID, "nervous", X - 5, Z - 6); one(Temperament.MEDIATOR, "cheerful", X + 7, Z - 3); t.frames(20);
            if (go == 0) { v.cs.lastAttacker = by.id; c.consciousness.knockOut(v, by, .6f, 0, 1); } else g.combat.environmentalDamage(v, (int) v.hp + 1, "a fall");
            g.teleport(by, X + 60, DevCity.FLOOR, Z + 60); t.frames(40); System.out.printf(Locale.ROOT, "    (aid) %s: alive %b, saveable %b%n", v.name, v.alive, aid.saveable(v));
            dark.ai.Aid.Help h = null; double from = g.time, over = -1; boolean film = false; float stood = 0;
            while (g.time - from < 110 && (over < 0 || g.time - over < 6)) {
                t.frames(1); listen(); if (go == 0 && over < 0 && g.time - from > 2 && c.consciousness.remaining(v) > .5f) { float[] b = g.reactions.torso(v); if (b != null) stood = Math.max(stood, b[4] - DevCity.FLOOR); } if (h == null && (h = aid.helps.get(v.id)) != null && FILM) film = CityChecksReel.film(go == 0 ? "outcold" : "bleeding", AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(h.by), List.of(v));
                if (over < 0 && v.alive && !c.consciousness.unconscious(v)) { over = g.time; if (film) t.reel.mark("back on their feet"); }
            }
            if (film) t.cut();
            String who = go == 0 ? "out cold" : "bleeding"; if (!t.need(who + ": somebody went to them", h != null)) continue;
            t.need(String.format(Locale.ROOT, "%s: and had their hands on for a while (%.0f s)", who, h.held), h.held > 5); t.need(who + ": they made it", v.alive); t.need(who + ": and they won't forget it", c.relations.of(v.id, h.by.id) >= .2f);
            if (go == 0) t.need(String.format(Locale.ROOT, "out cold: and lying down the whole time (head never over %.2f m)", stood), stood > 0 && stood < .8f);
            t.need(who + ": nobody's left kneeling", h.by.tending == 0 && !h.by.kneeling && aid.of(h.by) == null); if (go == 1) t.need("stayed till the medics had them", aid.stayed > s0);
        }
    }

    static void skint(Npc n) {
        for (String acc : List.of(dark.econ.Money.pocket(n.id), dark.econ.Money.checking(n.id), dark.econ.Money.savings(n.id))) { long b = c.ledger.has(acc) ? c.ledger.balance(acc) : 0; if (b > 0) c.ledger.transfer(acc, "ext:loss", b, "spent it all", c.ledger.newEvent()); }
        n.hunger = .85f;
    }
    /** Broke, hungry, and somebody on their own. Four different victims, one with company. He decides, they decide. */
    static void stickups() {
        dark.events.Stickup.trace = true; var st = c.events.stickup; Object[][] who = {{Temperament.TIMID, "nervous"}, {Temperament.MEDIATOR, "cheerful"}, {Temperament.UNYIELDING, "gruff"}, {Temperament.TIMID, "nervous"}};
        String[] name = {"pays", "gives", "refuses", "stepsin"}; var ends = new ArrayList<String>();
        for (int go = 0; go < 4; go++) {
            stage("broke, and somebody's on their own: " + name[go], 13); st.load(null); Npc v = one((Temperament) who[go][0], (String) who[go][1], X, Z), m = null; dark.events.Stickup.Run run = null;
            c.money.openResident(v.id, v.name); c.ledger.transfer("ext:households", dark.econ.Money.pocket(v.id), 60, "their own cash", c.ledger.newEvent());
            // some of them would sooner starve. That's their business, next one
            for (int k = 0; k < 12 && run == null; k++) {
                if (m != null) { cast.remove(m); g.ai.discard(m); } m = one(Temperament.DEFIANT, "restless", X + 7, Z); c.money.openResident(m.id, m.name); skint(m); g.teleport(v, X, DevCity.FLOOR, Z); st.load(null);
                for (int f = 0; f < 60 * 3 && run == null; f++) { m.yaw = m.wantYaw = (float) Math.atan2(m.x - v.x, m.z - v.z); st.look(); t.frames(1); run = (dark.events.Stickup.Run) c.events.active(dark.events.Stickup.KIND); }
            }
            if (!t.need(name[go] + ": somebody broke enough went for it", run != null)) continue;
            Npc h = go == 3 ? one(Temperament.RESOLUTE, "protective", X - 8, Z + 5) : null; if (h != null) { h.routine.postX = h.postX = X + 9; h.routine.postZ = h.postZ = Z + 5; }   /* walking past, not walking off */ long all = c.money.pocketOf(v.id) + c.money.pocketOf(m.id), had = c.money.pocketOf(v.id); float liked = c.relations.of(v.id, m.id);
            g.weatherSystem.force("clear", X, Z, 5); if (FILM) CityChecksReel.film(name[go], AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(v, m), h == null ? List.of() : List.of(h));
            double paidAt = -1; int popped = 0; boolean close = false; /* she turns round to face him, so the camera gets a second go */ int shown = 0, up = 0; String was = run.phase; for (int f = 0; f < 60 * 45 && !run.done; f++) { t.frames(1); listen(); for (Npc x : List.of(v, m)) if (x.reachKind == rpg.actor.Actor.Reach.CASH && g.time - x.grabAt >= .13 && g.time - x.grabAt < .4 && x.posePts != null) { float off = 9; for (int w : new int[]{5, 8}) off = Math.min(off, (float) Math.sqrt(Math.pow(x.posePts[w * 3] - x.grabX, 2) + Math.pow(x.posePts[w * 3 + 1] - x.grabY, 2) + Math.pow(x.posePts[w * 3 + 2] - x.grabZ, 2)));
                if (off < .3f) shown++; break; } if (v.handsUp > .8f) up++; if (run.took > 0 && paidAt < 0) paidAt = g.time; if (paidAt >= 0 && g.time - paidAt > 1.2 && v.handsUp > .3f) popped++; if (!run.phase.equals(was)) { was = run.phase; if (FILM && t.reel.rolling()) t.reel.mark(was); } if (FILM && !close && m.distTo(v) < 1.7f && v.handsUp > .5f) { close = true; CityChecksReel.film(name[go] + "close", AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(v, m), List.of()); } } t.frames(120); if (FILM) t.cut();
            ends.add(name[go] + ": " + run.answer + ", " + run.outcome + ", $" + run.took); System.out.printf(Locale.ROOT, "    (stickup) %s, $%d before, $%d and $%d after%n", ends.getLast(), had, c.money.pocketOf(v.id), c.money.pocketOf(m.id));
            t.need(name[go] + ": it ended", run.done); t.need(name[go] + ": every dollar's still somewhere", had - c.money.pocketOf(v.id) == run.took && c.money.pocketOf(m.id) >= run.took);   /* his housemates slip him some too, that's theirs */ final Npc mm = m; final long rid = m.id;
            if (run.took > 0) t.need(name[go] + ": hands stay down once they have paid (" + popped + " frames up)", popped < 10);
            if (run.took > 0) t.need(String.format(Locale.ROOT, "%s: you can see the money change hands (%.1f s), hands up first (%.1f s)", name[go], shown / 60f, up / 60f), shown > 90 && up > 60);
            boolean known = c.enforcement.incidents.values().stream().anyMatch(i -> i.kind.equals("ROBBERY") && i.truth() == rid);
            switch (go) {
                case 0 -> { t.need("he got the lot", run.took == had); t.need("and it's a robbery on the books", known); t.need("the victim remembers", c.relations.of(v.id, m.id) < liked - .4f);
                    v.fearOf = m.id; v.fearX = m.x; v.fearZ = m.z; v.fearSeenAt = g.time; v.goal = rpg.ai.Brain.Goal.HIDE; long back = c.events.restitution(m); t.need("and they stop hiding from him", v.fearOf != m.id); t.need("the police can give it back ($" + back + ")", back == had && c.money.pocketOf(v.id) == had); }
                case 1 -> { t.need("given some, not robbed", run.answer == dark.events.Stickup.Answer.GIVE && run.took > 0 && run.took < had); t.need("nobody calls that a robbery", !known); t.need("and he won't forget it", c.relations.of(m.id, v.id) > .3f); }
                case 2 -> { t.need("and fighting him off isn't on her record", booked(v.id, "DISORDERLY", "ASSAULT") == 0); t.need("wasn't having it", run.answer == dark.events.Stickup.Answer.REFUSE && run.took == 0); t.need("tried is still a crime", known); }
                default -> { t.need("and it isn't on theirs either", h != null && booked(h.id, "DISORDERLY", "ASSAULT") == 0); t.need("somebody stepped in", run.hero != null || run.outcome.contains("chased") || run.outcome.contains("beaten")); t.need("and it counts for something", h != null && c.relations.of(v.id, h.id) > .3f); }
            }
            t.need(name[go] + ": nobody's left with their hands up", v.handsUp < .2f && (v.duty == null || !v.duty.why.equals("being robbed")));
            g.ai.calm(mm);
        }
        System.out.println("    (stickup) " + ends);
    }

    /** Somebody real, with a real home and nobody else in it, and the camera out of their hair. */
    private static Npc tenant(Temperament want, boolean house) {
        for (int pass = 0; pass < 2; pass++) for (Npc n : g.npcs) {
            var b = c.storage.of(n); if (!n.alive || !n.loaded || n.watch() || n.soldier || b == null || b.owner != n.id || used.contains(b.home) || c.roles.crew(n.id) != null || house != (DevCity.place(b.home).use == DevCity.Use.HOME) || dark.events.Housebreak.front(b.home) == null) continue;
            if (pass == 0 && want != null && Temperament.of(n) != want) continue; used.add(b.home); return n;
        }
        return null;
    }
    private static final Set<String> used = new HashSet<>();
    private static void vacate(rpg.objects.StorageBox b, Npc but) { var p = DevCity.place(b.home); for (Npc n : g.npcs) if (n != but && n.alive && (p.inside(n.x, n.z) || n.watch() && n.distTo(b.x, b.z) < 60)) { if (n.watch()) n.duty = null; g.teleport(n, X, DevCity.FLOOR, Z); } }
    private static void watch(rpg.objects.StorageBox b) { var d = dark.events.Housebreak.front(b.home); float[] o = d.front(d.x + 6, d.z + 6); t.at(o[0] + 5, d.floor, o[1] + 5, 0); g.ui.console.core.set("ai_ignore_player", "1"); t.frames(40); }
    /** Buys a coat, goes home, puts it away, gets what they need out, locks up and goes. */
    static void boxDay() {
        stage("a coat goes home and into the box", 19); dark.ai.Belongings.trace = true; var own = c.life.belongings;
        for (int go = 0; go < 2; go++) {
            Npc n = tenant(null, true); if (!t.need("somebody with a home of their own", n != null)) return; var b = c.storage.of(n); watch(b); vacate(b, n); own.forget();
            var rail = c.wardrobe.shop.values().iterator().next(); int b0 = own.bought; own.bought(n, "clothing", rail.sku); if (!t.need("paid for a coat, got a coat", own.bought == b0 + 1)) return;
            var coat = CityItems.garment(rail.sku, rail.name, rail.color); int in0 = b.contents.count(coat), p0 = own.put, f0 = own.forgot; b.locked = false; n.duty = null; n.failStreak = 0; n.hunger = n.fatigue = n.social = 0;
            g.teleport(n, n.homeX, n.homeY, n.homeZ); if (FILM) CityChecksReel.film("box" + go, AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(n), List.of());
            for (int f = 0; f < 60 * 45 && (own.put == p0 || !b.locked && own.forgot == f0); f++) { t.frames(1); if (f % 300 == 0) System.out.printf(Locale.ROOT, "    (box) %.0f %s: %s, %s, fails %d%n", g.time, n.name, n.goal, n.lastOutcome, n.failStreak); }
            t.frames(90); if (FILM) t.cut();
            t.need("it's in the box and not in their pocket", b.contents.count(coat) == in0 + 1 && n.count(coat) == 0); t.need("locked up, or they're the sort who forgets (" + n.routine.trait + ")", b.locked || own.forgot > f0);
            // cut and bruised, and there's a bandage in there
            if (go == 0) { var ban = new rpg.item.ItemStack(CityItems.BANDAGE, 1); ban.owner = n.id; g.state.mint(CityItems.BANDAGE, 1); b.contents.add(ban); n.takeItems(CityItems.BANDAGE, n.count(CityItems.BANDAGE)); n.hp = .6f * n.maxHp(); own.forget(); int k0 = own.took; g.teleport(n, n.homeX, n.homeY, n.homeZ); for (int f = 0; f < 60 * 40 && own.took == k0; f++) t.frames(1); t.need("hurt, so out comes a bandage", own.took > k0 && n.has(CityItems.BANDAGE, 1)); }
        }
    }
    /** Nobody in. Then the owner comes home: one who runs, one who doesn't. */
    static void breakIn() { breakIns(0, 1); }
    /** Same again, but somebody comes home. Runs on its own so neither half gets near the clock. */
    static void breakCaught() { breakIns(1, 3); }
    private static void breakIns(int from, int to) {
        dark.ai.Belongings.trace = dark.events.Housebreak.trace = true; var h = c.events.housebreak; var own = c.life.belongings; String[] name = {"clean", "runs", "squares"}; Temperament[] who = {null, Temperament.TIMID, Temperament.UNYIELDING};
        for (int go = from; go < to; go++) {
            stage("nobody's in: " + name[go], 14); own.load(null); Npc o = tenant(who[go], true); if (!t.need("a house with somebody in it", o != null)) return; var b = c.storage.of(o); var door = dark.events.Housebreak.front(b.home); watch(b); vacate(b, null);
            if (b.contents.isEmpty()) { var ring = new rpg.item.ItemStack(rpg.item.Items.find("gold_ring"), 1); ring.owner = o.id; g.state.mint(ring.def, 1); b.contents.add(ring); } b.locked = true; door.setLocked(g, true); int had = b.contents.stacks().stream().mapToInt(x -> x.amount).sum();
            float[] at = CityChecks005.clearSpot(door.x + 9, door.z + 9, 1, 1); Npc m = one(Temperament.DEFIANT, "restless", at[0], at[1]); m.routine.home = null; c.money.openResident(m.id, m.name); skint(m); c.tools.give(m, dark.tools.Tools.Tool.LOCKPICK); t.frames(10);   // he was borrowing the victim's address. Burgled his own flat for a week and my check clapped
            t.need("he'd do it on his own, sooner or later", h.trade(m) && h.target(m) != null); var run = h.start(m, b); if (!t.need("he goes for it", run != null)) continue;
            if (FILM) CityChecksReel.film("break" + name[go], AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(m), List.of(o)); boolean home = false; double t0 = g.time;
            double left = -1, faceOn = -1, faceOff = -1; float gap = 9;
            while (!run.done && g.time - t0 < 260) { t.frames(1); listen(); boolean on = false; for (var l : own.losses) if (l.thief == m.id && l.reported && c.enforcement.incidents.get(l.incident) instanceof dark.law.Enforcement.Incident i && i.links.containsKey(m.id)) on = true; if (on && faceOn < 0) faceOn = g.time - t0; if (!on && faceOn >= 0 && faceOff < 0) faceOff = g.time - t0; if (run.phase.equals("box") && m.tending == b.id && m.posePts != null) for (int w : new int[]{5, 8}) gap = Math.min(gap, (float) Math.sqrt(Math.pow(m.posePts[w * 3] - m.tendX, 2) + Math.pow(m.posePts[w * 3 + 1] - m.tendY, 2) + Math.pow(m.posePts[w * 3 + 2] - m.tendZ, 2))); if (left < 0 && (run.phase.equals("leave") || run.phase.equals("flee"))) left = g.time; if (left > 0 && g.time - left > 9 && t.reel.rolling()) t.cut(); if (go > 0 && !home && run.phase.equals("box")) { home = true; float[] f = door.front(door.x + (door.x - b.x), door.z + (door.z - b.z)); g.teleport(o, f[0], door.floor, f[1]); o.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, b.x, b.z, Float.NaN, false, g.time + 20, "home early"); o.duty.within = 2; o.nextThink = 0; } }
            if (FILM && t.reel.rolling()) { t.frames(120); t.cut(); } var loss = own.losses.isEmpty() ? null : own.losses.getLast();
            System.out.printf(Locale.ROOT, "    (break) %s: %s after %.0f s, %d things, $%d, box had %d has %d%n", name[go], run.outcome, g.time - t0, run.took, run.paid, had, b.contents.stacks().stream().mapToInt(x -> x.amount).sum());
            t.need(String.format(Locale.ROOT, "his hands get to the lock on the %s (wrist %.2f m off it)", b.name.toLowerCase(Locale.ROOT), gap), gap < .35f);   // the joint, not the fingertips: at .29 the hand's flat on the box in the film
            if (go == 0) {
                t.need("he got something (" + run.took + ")", run.took > 0 && loss != null); if (loss == null) continue; t.need("got rid of it, or couldn't (" + run.outcome + ", $" + run.paid + ")", run.done && (run.paid > 0 || run.outcome.contains("kept") || run.outcome.contains("got away"))); t.need("nobody knows yet", !loss.known); t.need("one break-in, one lock-picking on the books (" + (booked(m.id, "LOCKPICKING")) + ")", booked(m.id, "LOCKPICKING") == 1); t.need("and it's on the books as a crime", loss.incident != 0 && !c.enforcement.incidents.get(loss.incident).discovered);
                for (Npc x : List.copyOf(cast)) if (x == m) g.teleport(m, X, DevCity.FLOOR, Z); o.duty = null; o.failStreak = 0; own.forget(); g.teleport(o, o.homeX, o.homeY, o.homeZ); if (FILM) CityChecksReel.film("breaknotice", AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(o), List.of());
                for (int f = 0; f < 60 * 50 && !loss.reported; f++) { t.frames(1); listen(); } t.frames(120); if (FILM) t.cut(); if (!loss.known) System.out.println("    (break) owner: " + o.goal + ", " + o.lastOutcome); t.need("the owner sees it's gone", loss.known); t.need("and the police have a case", loss.reported && c.enforcement.incidents.get(loss.incident).discovered);
                var i = c.enforcement.incidents.get(loss.incident); t.need("with nobody's name on it, because nobody saw", i.links.isEmpty() || !i.links.containsKey(m.id));
                int kept = own.returned; long mine = m.grids().stream().flatMap(x -> x.stacks().stream()).filter(x -> x.stolen).count(); c.events.restitution(m); t.need("he had something to show for it: sold $" + run.paid + ", " + mine + " still on him", run.paid > 0 || mine > 0); t.need("nicked, and what he's still got goes back (" + mine + ")", own.returned - kept == mine);   // Hoodie, this one used to pass on nought. Worse than no check
            } else {
                t.need("they walked in on him", run.seenBy == o); for (int f = 0; f < 60 * 15 && loss != null && !loss.reported; f++) t.frames(1); System.out.printf(Locale.ROOT, "    (face) on the case at %.0f s, search given up at %.0f s%n", faceOn, faceOff);
                t.need("the police get a face this time", faceOn >= 0 || loss != null && loss.reported && c.enforcement.incidents.get(loss.incident).links.containsKey(m.id)); t.need("and they'll remember it", c.relations.of(o.id, m.id) <= -.3f);
            }
        }
    }
    /** Every last thing of theirs, wherever it's got to: box, floor, somebody's coat, a crew's stash or the shop's shelf. Hoodie, if this doesn't add up something's been eaten. */
    private static int whereabouts(long owner, rpg.objects.StorageBox b, boolean tell) {
        int box = b.contents.stacks().stream().mapToInt(x -> x.amount).sum(), coats = 0, floor = 0, stash = 0, shop = 0; var all = new ArrayList<rpg.actor.Actor>(g.npcs); all.add(g.player);
        for (var a : all) for (var inv : a.grids()) for (var x : inv.stacks()) if (x.stolen && x.owner == owner) coats += x.amount;
        for (var o : g.objects.everything()) if (o instanceof rpg.objects.GroundItem i && i.exists() && i.stack.owner == owner) floor += i.stack.amount; else if (o instanceof rpg.objects.Container k && k != b) for (var x : k.contents.stacks()) if (x.stolen && x.owner == owner) stash += x.amount;
        for (var u : c.pawn.shelf) if (u.from == owner) shop += u.amount;
        if (tell) System.out.printf("    (where) %d in the box, %d in coats, %d on the floor, %d stashed or in evidence, %d on the shop's shelf%n", box, coats, floor, stash, shop); return box + coats + floor + stash + shop;
    }
    /** One crew at a time, their own hours, their own habits. The street's empty and the owner's out. */
    static void breakMafia() { crewJob(People.Kind.MAFIA, 23); } static void breakYakuza() { crewJob(People.Kind.YAKUZA, 1.5); } static void breakKinfolk() { crewJob(People.Kind.KINFOLK, 13); } static void breakDemonios() { crewJob(People.Kind.DEMONIOS, 21.5); }
    private static void crewJob(People.Kind kind, double hour) {
        dark.ai.Belongings.trace = dark.events.Housebreak.trace = true; var h = c.events.housebreak; var own = c.life.belongings; stage(kind + " on a job", hour); own.load(null);
        Npc o = tenant(null, true); if (!t.need("a house with somebody in it", o != null)) return; var b = c.storage.of(o); var door = dark.events.Housebreak.front(b.home); watch(b); vacate(b, null); b.locked = true; door.setLocked(g, true);
        for (String k : new String[]{"gold_ring", "gold_necklace"}) { var x = new rpg.item.ItemStack(rpg.item.Items.find(k), 1); x.owner = o.id; g.state.mint(x.def, 1); b.contents.add(x); }
        Npc[] m = new Npc[2]; for (int i = 0; i < 2; i++) { float[] at = CityChecks005.clearSpot(door.x + 14 + 3 * i, door.z + 12, 1, 1); m[i] = People.make(g, kind, at[0], at[1], 0); cast.add(m[i]); c.money.openResident(m[i].id, m[i].name); } t.frames(10);
        var way = h.way(m[0]); int had = whereabouts(o.id, b, true); t.need(kind + " are " + way, way.name().equals(kind.name())); var run = h.start(m[0], b); if (!t.need("they go for it", run != null)) return; t.need("he brought somebody, if that's how they do it", way.mate == (run.mate != null));
        boolean rolled = false; double t0 = g.time, out = -1; boolean carried = false, stood = false; int walked = 0; Npc met = null;
        while (!run.done && g.time - t0 < 280) { if (FILM && !rolled && run.walked >= way.passes - 1) { rolled = true; CityChecksReel.film("crew" + kind.name().toLowerCase(Locale.ROOT), AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(m[0]), way.mate ? List.of(m[1]) : List.of()); }
            t.frames(1); listen(); walked = Math.max(walked, run.walked); if (out < 0 && run.phase.equals("leave")) out = g.time; carried |= out > 0 && m[0].inHand != null; stood |= run.mate != null && run.phase.equals("box") && run.mate.distTo(m[0]) < 25 && !run.mate.asleep();
            if (met == null && run.buyer != null) { met = run.buyer; float[] at = CityChecks005.clearSpot(m[0].x + 8, m[0].z, 1, 1); g.teleport(met, at[0], rpg.world.Ground.at(at[0], at[1]), at[1]); } }   // Chris, don't film a two block walk to the fence. He's round the corner tonight
        if (way.mate) t.need("somebody kept an eye on the street", stood); t.need("sold it (" + run.outcome + ", $" + run.paid + ")", run.paid > 0);
        if (FILM && t.reel.rolling()) t.cut(); System.out.printf(Locale.ROOT, "    (crew) %s: %s after %.0f s, walked past %d times, %d things, $%d%n", kind, run.outcome, g.time - t0, walked, run.took, run.paid);
        t.need("walked past " + way.passes + " times first", walked == way.passes); t.need("took what they take (" + run.took + " of " + way.haul + ")", run.took > 0 && run.took <= way.haul); t.need("you could see it in his hand", carried);
        t.need(way.mess ? "left the door hanging open" : way.tidy ? "locked up after himself" : "pulled the door to", way.mess ? door.open : way.tidy ? door.locked && !door.open : !door.open); if (way.mess) t.need("and the lid up", b.body.ajar());
        t.need("nothing's vanished and nothing's doubled (" + had + ")", whereabouts(o.id, b, true) == had); t.need("the books balance", c.ledger.reconcile() == null);
        float[] f = door.front(door.x + 3, door.z + 3); g.reviewCam = new float[]{door.x + 4, door.floor + 1.7f, door.z + 4, door.x, door.floor + 1.1f, door.z}; t.frames(4); t.shot("door-after"); g.reviewCam = null;
    }
    /** Hoodie, you wanted one that goes red. Every one gets staged twice, second time with the reaction pulled out, and if they still turn round then it was never mine. */
    private static void rise(String topic, int least, double secs, Runnable go) {
        var r = c.life.reactions; int[] got = new int[2], other = new int[2]; int loose = 0; boolean wrong = false; String odd = "";
        for (int k = 0; k < 2; k++) {
            r.forget(); r.off.clear(); if (k == 1) r.off.add(topic); r.done.clear(); var spots = new ArrayList<float[]>(); for (Npc n : cast) { if (n != mover) n.duty = null; n.speech = null; n.reply = null; n.glanceAt = -99; n.startleAt = -99; n.habit = null; spots.add(new float[]{n.x, n.z}); }
            cuffed.restraint = 1; double t0 = g.time; go.run(); for (int f = 0; f < secs * 60; f++) { if (cuffed.restraint == 0) { cuffed.restraint = 1; loose++; } t.frames(1); } listen();
            for (Npc n : cast) if (n != mover && n.glanceAt >= t0) { if (!r.did.contains(topic + n.id)) { other[k]++; continue; } got[k]++; if (n == far && !topic.equals("rain") || n == cuffed) { wrong = true; odd += " " + n.name; } }   // the head has to really turn. A flag saying so doesn't count
            for (int i = 0; i < spots.size() && i < cast.size(); i++) { cast.get(i).duty = null; g.teleport(cast.get(i), spots.get(i)[0], rpg.world.Ground.at(spots.get(i)[0], spots.get(i)[1]), spots.get(i)[1]); }
        }
        System.out.printf(Locale.ROOT, "    (rise) %s: %d turned round, %d with it off, looking anyway for their own reasons %d and %d, cuffs came off %d times%n", topic, got[0], got[1], other[0], other[1], loose);
        r.off.clear(); t.need(topic + ": somebody noticed (" + got[0] + ")", got[0] >= least); t.need(topic + ": nobody does with it switched off (" + got[1] + ")", got[1] == 0); t.need(topic + ": not the one down the road, not the one in cuffs" + odd, !wrong);
    }
    private static Npc mover, far, cuffed;
    /** The whole table, one after another, on six people, one who's too far off and one with bigger problems. */
    static void streetTable() {
        stage("the little things", 13); if (!way(-12, 0, 12, 0, 1)) return; dark.ai.Reactions.trace = true; var l = street(); mover = one(Temperament.STEADY, "steady", X - 12, Z); far = one(Temperament.CURIOUS, "nosy", X + 60, Z); cuffed = one(Temperament.CURIOUS, "nosy", X + 4, Z + 4); cuffed.restraint = 1; t.frames(60); var r = c.life.reactions; Npc a = l.get(0), b = l.get(1); int y = (int) rpg.world.Ground.at(X, Z) + 1;
        rise("glass", 3, 2.5, () -> { g.setBlock((int) X, y, (int) Z, rpg.world.Blocks.GLASS); t.frames(4); g.glass.shatter((int) X, y, (int) Z, X, y, Z, 1, 0, 0, 1, null, false); });   // Hoodie, last time I smashed a window that wasn't there. Zero people noticed. No shit
        rise("door", 3, 2.5, () -> { g.teleport(mover, X, rpg.world.Ground.at(X, Z), Z); g.state.commit("DoorBarged", mover.id, 0, "", 0, "a check"); });
        rise("sprint", 1, 4, () -> { float by = a.z; for (float d : new float[]{1.2f, -1.2f, 1.8f, -1.8f, 2.4f, -2.4f}) if (CityChecks.open(X - 12, a.z + d, X + 12, a.z + d, .3f, List.of())) { by = a.z + d; break; } g.teleport(mover, X - 12, rpg.world.Ground.at(X - 12, by), by); mover.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, X + 12, by, Float.NaN, true, g.time + 9, "late for something"); mover.nextThink = 0; });
        rise("jumping", 1, 5, () -> { g.teleport(mover, X, rpg.world.Ground.at(X, Z), Z); t.frames(5); for (int i = 0; i < 4; i++) { g.game.commands().moverPlace(mover.body, mover.x, mover.y + .02f, mover.z, 0, 4.5f, 0); t.frames(70); } });
        rise("undressed", 1, 3, () -> { mover.look.bare |= rpg.actor.Appearance.BARE_TOP; g.teleport(mover, X, rpg.world.Ground.at(X, Z), Z); }); mover.look.bare &= ~rpg.actor.Appearance.BARE_TOP;
        rise("nod", 1, 6, () -> { c.relations.nudge(a.id, b.id, .5f, "a check"); c.relations.nudge(b.id, a.id, .5f, "a check"); for (int i = 0; i < 2; i++) { Npc n = i == 0 ? a : b; float s = i == 0 ? -1 : 1; g.teleport(n, X + 6 * s, rpg.world.Ground.at(X + 6 * s, Z), Z + .8f * s); n.duty = null; mover.duty = null; n.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.MOVE_ASIDE, 0, X - 6 * s, Z + .8f * s, Float.NaN, false, g.time + 12, "walking by"); n.nextThink = 0; } });
        for (String old : new String[]{"where_they_died", "glass_old"}) { rise(old, 1, 2, () -> r.load(List.of(List.of(old, (int) a.x, (int) a.y + (old.equals("glass_old") ? 1 : 0), (int) a.z, g.state.minutes - 900)))); r.load(null); }
        rise("rain", 3, 6, () -> { g.weatherSystem.force("Sunny", X, Z, 3); g.timeSystem.weather.rain = 0; t.frames(30); g.weatherSystem.force("Rain", X, Z, 3); g.timeSystem.weather.rain = .6f; }); g.weatherSystem.force("Sunny", X, Z, 3);
        g.ui.console.core.set("ai_ignore_player", "0"); g.ui.console.invisible = false;
        rise("stare", 1, 7, () -> { float yaw = (float) Math.atan2(-(a.x - (a.x + 3)), 0); t.at(a.x + 3, rpg.world.Ground.at(a.x + 3, a.z), a.z, yaw); }); g.ui.console.core.set("ai_ignore_player", "1");
        System.out.printf(Locale.ROOT, "    (react) %d people about, %.3f ms a frame, by topic %s%n", g.npcs.size(), r.nanos / 1e6 / Math.max(1, r.frames), r.done); t.need("cheap (under a tenth of a millisecond)", r.nanos / 1e6 / Math.max(1, r.frames) < .1);
        cuffed.restraint = 0; dark.ai.Reactions.trace = false;
    }
    /** Two go at it, twelve who shouldn't be looking, and whoever's left lying there. Hoodie, that's the ring and the first aid in one go. */
    static void crowdRing() {
        stage("a fight and everybody round it", 13); dark.ai.Onlookers.trace = dark.ai.Aid.trace = true; var on = c.life.onlookers; on.parts.clear(); c.life.aid.forget();
        Npc a = one(Temperament.VOLATILE, "restless", X - .7f, Z), b = one(Temperament.UNYIELDING, "gruff", X + .7f, Z);
        Object[][] who = {{Temperament.CURIOUS, "nosy"}, {Temperament.CURIOUS, "talkative"}, {Temperament.MEDIATOR, "cheerful"}, {Temperament.PROTECTIVE, "protective"}, {Temperament.TIMID, "nervous"}, {Temperament.CAUTIOUS, "wary"}, {Temperament.ASSERTIVE, "cheerful"}, {Temperament.VOLATILE, "restless"}, {Temperament.COMPOSED, "easygoing"}, {Temperament.PRAGMATIC, "nosy"}, {Temperament.DEFIANT, "restless"}, {Temperament.CURIOUS, "eager"}};
        for (int i = 0; i < who.length; i++) { double k = i * Math.PI * 2 / who.length; one((Temperament) who[i][0], (String) who[i][1], X + (8 + i % 3) * (float) Math.cos(k), Z + (8 + i % 3) * (float) Math.sin(k)); }
        t.frames(30); g.ai.provoked(a, b); g.ai.provoked(b, a); if (FILM) CityChecksReel.film("ring", AstrattoCam.Size.WIDE, AstrattoCam.Angle.SIDE, List.of(a, b), List.of(cast.get(4), cast.get(5)));
        double t0 = g.time, down = -1; int most = 0, loud = 0, left = 0, was = 0; float near = 99; Npc hurt = null; boolean helped = false;
        while (g.time - t0 < 95 && (down < 0 || g.time - down < 35)) {
            t.frames(1); listen(); int now = 0, clap = 0; for (Npc n : cast) if (on.watching(n)) { now++; if (on.settled(n)) near = Math.min(near, Math.min(n.distTo(a), n.distTo(b))); if (g.time - n.replyAt < 1.5 && (n.reply == Npc.Reply.CLAP || n.reply == Npc.Reply.POINT)) clap++; }
            if (now < was && down < 0) left += was - now; was = now; most = Math.max(most, now); loud = Math.max(loud, clap);
            if (down < 0) for (Npc n : new Npc[]{a, b}) if (c.consciousness.unconscious(n) || !n.alive) { hurt = n; down = g.time; if (FILM) t.reel.mark("down"); }
            if (hurt != null && c.life.aid.helps.get(hurt.id) != null) { if (!helped && FILM) t.reel.mark("somebody helps"); helped = true; }
        }
        if (FILM) t.cut(); System.out.printf(Locale.ROOT, "    (ring) %s, %d at most, %d clapping at once, %d left early, nearest %.1f m, down %s, helped %b%n", on.parts, most, loud, left, near, hurt == null ? "nobody" : hurt.name, helped);
        t.need("a crowd (" + most + ")", most >= 4); t.need("one or two egging it on, no more (" + loud + ")", loud <= 2); t.need("they're not all the same (" + on.parts.size() + " sorts)", on.parts.size() >= 3); t.need("somebody leaves while it's still on (" + left + ")", left > 0); t.need(String.format(Locale.ROOT, "nobody's stood in it (%.1f m)", near), near > 1.5f);
        if (hurt != null) t.need("somebody got down and helped", helped); else System.out.println("    (ring) nobody got knocked out, so nobody needed helping. Not proven this time");
        dark.ai.Onlookers.trace = dark.ai.Aid.trace = false;
    }
    /** Simon, your ring, but they're only yellin'. It's gotta build, and the folks watchin' gotta have somethin' to say about it. CITY_ONLY=rowCrowd */
    static void rowCrowd() {
        stage("an argument and everybody listening", 13); int heard = 0, turns = 0; var twice = new ArrayList<String>(); var ends = new ArrayList<String>(); int over = 0;
        Quarrels.Why[] whys = {Quarrels.Why.RENT, Quarrels.Why.THEFT, Quarrels.Why.BUMP}; String[] jobs = {"nosy", "talkative", "cheerful", "nervous", "restless", "gruff", "easygoing"}; Temperament[] tempers = {Temperament.CURIOUS, Temperament.CURIOUS, Temperament.MEDIATOR, Temperament.CAUTIOUS, Temperament.COMPOSED, Temperament.CURIOUS, Temperament.PRAGMATIC};
        for (int go = 0; go < whys.length; go++) {
            alone(); Npc a = one(Temperament.VOLATILE, "restless", X - .7f, Z), b = one(Temperament.ASSERTIVE, "gruff", X + .7f, Z); for (int i = 0; i < jobs.length; i++) { double k = (i + .5) * Math.PI * 2 / jobs.length; one(tempers[i], jobs[i], X + 7.5f * (float) Math.cos(k), Z + 7.5f * (float) Math.sin(k)); }
            t.frames(30); var r = c.life.quarrels.start(a, b, whys[go]); if (!t.need("they start over " + whys[go], r != null)) continue;
            if (FILM) CityChecksReel.film("argue" + go, AstrattoCam.Size.WIDE, AstrattoCam.Angle.SIDE, List.of(a, b), List.of(cast.get(2), cast.get(4))); var said = new HashSet<String>(); var now = new java.util.HashMap<Long, String>(); double end = -1;
            for (int f = 0; f < 60 * 55 && (end < 0 || g.time - end < 4); f++) {
                t.frames(1); int up = 0; if (r.step != Quarrels.Step.WORDS && end < 0) end = g.time;
                for (Npc n : cast) {
                    String l = n.speech; if (l != null && n.speechUntil > g.time && n != a && n != b) up++; if (l == null || l.equals(now.put(n.id, l))) continue;
                    System.out.printf(Locale.ROOT, "    (argue) %4.1f %s%s: %s%n", g.time - r.since, n == a || n == b ? "" : "   crowd, ", n.name, l); if (!said.add(l)) twice.add(l); if (n == a || n == b) turns++; else heard++;
                }
                if (up > 1) over++;
            }
            if (FILM) t.cut(); ends.add(whys[go] + " " + r.end);
        }
        System.out.println("    (argue) ends " + ends + ", " + turns + " lines from them, " + heard + " from the crowd, two of the crowd at once for " + over + " frames");
        t.need("it goes back and forth (" + turns + ")", turns >= 12); t.need("the crowd's got opinions (" + heard + ")", heard >= 4); t.need("nobody says the same thing twice " + twice, twice.isEmpty());
    }
    /** You get mugged next to a mate, then you do the mugging next to somebody else's. */
    static void stepsIn() {
        stage("somebody steps in", 21);   /* one pair of eyes sends him home by day, and I stood two there */ g.ui.console.core.set("ai_ignore_player", "0"); var p = g.player; c.ledger.external("ext:street", "Street"); c.ledger.transfer("ext:street", dark.econ.Money.pocket(c.me), 120, "for the check", c.ledger.newEvent());
        g.teleport(p, X, rpg.world.Ground.at(X, Z), Z); Npc pal = one(Temperament.PROTECTIVE, "protective", X - 4, Z + 3), m = one(Temperament.VOLATILE, "restless", X + 9, Z), shy = one(Temperament.TIMID, "nervous", X - 5, Z - 4);
        c.relations.nudge(pal.id, c.me, .6f, "for the check"); m.hunger = .9f; long mp = c.money.pocketOf(m.id); if (mp > 0) c.money.hand(m.id, shy.id, mp, "for the check", c.ledger.newEvent()); m.yaw = m.wantYaw = (float) Math.atan2(m.x - p.x, m.z - p.z); t.frames(20);
        String why = c.events.force(dark.events.Mugging.KIND); var r = (dark.events.Mugging.Run) c.events.active(dark.events.Mugging.KIND);
        if (t.need("somebody mugs you (" + why + ")", r != null)) {
            if (FILM) CityChecksReel.film("steps-mugged", AstrattoCam.Size.WIDE, AstrattoCam.Angle.SIDE, List.of(r.mugger()), List.of(p, pal)); Npc who = null; double t0 = g.time, met = -1; long cash = c.money.pocketOf(c.me); String ph = "";
            while (g.time - t0 < 45 && !r.done && (met < 0 || g.time - met < 9)) { t.frames(1); listen(); if (r.hero != null) who = r.hero; if (!r.phase.equals(ph)) { ph = r.phase; System.out.printf(Locale.ROOT, "      (mugged) %.1f %s, hero %s%n", g.time - t0, ph, r.hero == null ? "nobody" : r.hero.name); if (met < 0 && (ph.equals("flee") || ph.equals("leave"))) met = g.time; } }
            if (FILM) t.cut(); System.out.println("    (steps) " + r.mugger().name + " and " + (who == null ? "nobody" : who.name) + ": " + r.outcome); t.need("your friend steps in (" + (who == null ? "nobody" : who.name) + ")", who == pal); t.need("and it's them that ends it (" + r.outcome + ")", r.outcome != null && r.outcome.startsWith("somebody stepped in")); t.need("you've still got your money", c.money.pocketOf(c.me) == cash);
        }
        alone(); c.events.holdup.steppedIn = 0; Npc v = one(Temperament.TIMID, "nervous", X, Z - 1.6f), hot = one(Temperament.PROTECTIVE, "protective", X + 5, Z - 4); c.relations.nudge(hot.id, v.id, .7f, "for the check"); one(Temperament.TIMID, "nervous", X - 5, Z - 4); g.teleport(p, X, rpg.world.Ground.at(X, Z), Z); t.frames(20);
        if (FILM) CityChecksReel.film("steps-robber", AstrattoCam.Size.WIDE, AstrattoCam.Angle.SIDE, List.of(v), List.of(p, hot)); c.events.holdup.robAs(v, dark.events.Holdup.Answer.COMPLY); double t0 = g.time; while (g.time - t0 < 9) { t.frames(1); listen(); } if (FILM) t.cut();
        t.need("rob somebody next to their friend and the friend comes for you", c.events.holdup.steppedIn == 1 && (hot.fightTarget == p.id || hot.hostileToPlayer)); g.ai.calm(hot); hot.hostileToPlayer = false; g.ui.console.core.set("ai_ignore_player", "1");
    }
    /** Walk into somebody with their dinner in their hand. One who's sorry and one who isn't. */
    static void fullHands() {
        stage("bumped with your hands full", 17); if (!way(-6, 0, 6, 0, .35f)) return; var h = c.life.lost.armful; dark.ai.Armful.trace = true;
        for (int go = 0; go < 2; go++) {
            alone(); clear(); Npc a = one(Temperament.CURIOUS, "cheerful", X, Z), b = one(go == 0 ? Temperament.MEDIATOR : Temperament.UNYIELDING, go == 0 ? "cheerful" : "gruff", X + 5, Z); c.trade.stock(a, 3); h.took(a, "sandwich", 3); int had = c.trade.larder(a); t.frames(30);
            t.need("it's in their hand", a.shopping != null); if (FILM) CityChecksReel.film("hands" + go, AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(a), List.of(b)); int s0 = h.spilled, p0 = h.pickedUp, h0 = h.helped;
            for (int k = 0; k < 6 && h.spilled == s0; k++) {   // it's a bump, it doesn't always knock it out of their hand
                float side = k % 2 == 0 ? 6 : -6; a.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, X + side, Z, Float.NaN, false, g.time + 12, "walking home"); b.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, X - side, Z, Float.NaN, true, g.time + 12, "late for something"); a.nextThink = b.nextThink = 0;
                for (int f = 0; f < 60 * 9 && h.spilled == s0; f++) { t.frames(1); listen(); }
            }
            boolean itself = h.spilled > s0; if (!itself) { System.out.println("    (hands) six goes and they never knocked it loose. Doing it for them"); h.spill(a, b, go == 0); } else System.out.println("    (hands) knocked out of their hand by the bump itself");
            t.need("on the floor, and one less in the cupboard (" + c.trade.larder(a) + " of " + had + ")", !h.spills.isEmpty() && c.trade.larder(a) == had - 1); if (FILM) t.reel.mark("drops it");
            double t0 = g.time; while (g.time - t0 < 25 && !h.spills.isEmpty()) { t.frames(1); listen(); } t.frames(120); if (FILM) t.cut();
            System.out.println("    (hands) " + a.name + " and " + b.name + ": helped " + (h.helped - h0) + ", picked up alone " + (h.pickedUp - p0) + ", cupboard " + c.trade.larder(a) + " of " + had);
            t.need("somebody picks it up", h.helped + h.pickedUp > h0 + p0); t.need("nothing vanished, nothing doubled", c.trade.larder(a) == had);
        }
        dark.ai.Armful.trace = false;
    }
    private static int under(float r) { int k = 0; for (Npc n : g.npcs) if (n.alive && n.loaded && !n.watch() && n.distTo(g.player) < r && g.vox.skyLight((int) Math.floor(n.x), (int) Math.floor(n.eyeY() + 1), (int) Math.floor(n.z)) < .5f) k++; return k; }
    private static int about(float r) { int k = 0; for (Npc n : g.npcs) if (n.alive && n.loaded && !n.watch() && n.distTo(g.player) < r) k++; return k; }
    /** The plaza on a nice evening, then it isn't. Nobody's told anything, the sky does it. */
    private static void rainStops() {
        CityChecksEvents.jump(17); g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3); float[] p = DevCity.place("plaza").point("gather"); t.at(p[0], p[1], p[2], 0); t.frames(60 * 25); int all = about(35), dry = under(35);
        var l = new ArrayList<Npc>(); for (Npc n : g.npcs) if (n.alive && n.loaded && !n.watch() && n.distTo(g.player) < 20) l.add(n); if (FILM && l.size() > 1) CityChecksReel.film("rain", AstrattoCam.Size.WIDE, AstrattoCam.Angle.ANY, List.of(l.get(0)), l.subList(1, Math.min(5, l.size())));
        g.weatherSystem.force("Rain", g.player.x, g.player.z, 3); if (FILM) t.reel.mark("rain"); int ran = 0; for (int i = 0; i < 40; i++) { t.frames(60); int k = 0; for (Npc n : g.npcs) if (n.alive && n.loaded && n.distTo(g.player) < 35 && n.goal == rpg.ai.Brain.Goal.SHELTER) k++; ran = Math.max(ran, k); }
        if (FILM) t.cut(); int all2 = about(35), dry2 = under(35); System.out.printf(Locale.ROOT, "    (rain) %d of %d under something before, %d of %d after, %d going for cover at once%n", dry, all, dry2, all2, ran);
        t.need("fewer of them stood in it", all - dry > all2 - dry2); g.weatherSystem.force("Sunny", g.player.x, g.player.z, 3);
    }
    /** Hoodie, your prisoner who tries it on. First go nobody tells him to, he has to come up with it himself. After that I give him a nudge so there's something to film. */
    static void prisonerRuns() {
        stage("a prisoner who tries it on", 13); var ar = c.arrests; int own = 0, walks = 0, got = 0, ran = 0;
        for (int go = 0; go < 4; go++) {
            alone(); clear(); Npc s = one(go % 2 == 0 ? Temperament.VOLATILE : Temperament.DEFIANT, "restless", X, Z), cop = People.make(g, People.Kind.POLICE, X, Z + 1.4f, 0); cast.add(cop); for (Npc n : List.of(s, cop)) g.ai.calm(n); t.frames(10);
            g.law.arrest(s, cop.homeJurisdiction, cop); double t0 = g.time; while (g.time - t0 < 25 && !ar.stageOf(s).equals("WALKING")) { t.frames(1); listen(); }
            if (!t.need("cuffed and walking (" + ar.stageOf(s) + ")", ar.stageOf(s).equals("WALKING"))) continue; walks++; int b0 = ar.bolted, r0 = ar.runDown; if (FILM && go < 2) CityChecksReel.film("prisoner" + go, AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(s), List.of(cop));
            double w = g.time; boolean nudged = false; float far = 0; double off = -1, back = -1; String was = "";
            while (g.time - w < 45 && (back < 0 || g.time - back < 6)) {
                t.frames(1); listen(); String st = ar.stageOf(s); if (!st.equals(was)) { System.out.printf(Locale.ROOT, "      (prisoner) %.1f %s, %.1f m apart%n", g.time - w, st, s.distTo(cop)); if (st.equals("BOLT")) { off = g.time; if (FILM && go < 2) t.reel.mark("bolts"); } if (was.equals("BOLT") && st.equals("WALKING")) back = g.time; was = st; }
                if (off < 0 && !nudged && g.time - w > 16) nudged = ar.bolts(s); if (off > 0 && back < 0) far = Math.max(far, s.distTo(cop)); if (st.isEmpty()) break;
            }
            if (FILM && go < 2) t.cut(); if (off > 0 && !nudged) own++; if (ar.bolted > b0) ran++; if (ar.runDown > r0) got++;
            System.out.printf(Locale.ROOT, "    (prisoner) %s (%s): %s, got %.1f m, %s, stage %s%n", s.name, Temperament.of(s), off < 0 ? "never tried" : nudged ? "nudged" : "his own idea", far, back > 0 ? String.format(Locale.ROOT, "back in hand after %.1f s", back - off) : "not back in hand", ar.stageOf(s));
            if (off > 0) { t.need(String.format(Locale.ROOT, "he gets some daylight (%.1f m)", far), far > 1.8f); t.need("and he's walked on, still cuffed", back > 0 && s.restraint == rpg.actor.Actor.CUFFED); }
        }
        System.out.println("    (prisoner) " + walks + " walked, " + ran + " ran, " + own + " by themselves, " + got + " run down"); t.need("they ran", ran > 0); t.need("all of them caught (" + got + " of " + ran + ")", got == ran);
    }
    private static final int HZ = 44100;
    private static float[] hear(double seconds, Runnable every) {
        float[] out = new float[(int) (seconds * HZ) + 8192]; int at = 0; double end = g.time + seconds;
        while (g.time < end) { double was = g.time; if (every != null) every.run(); t.frames(1); int n = Math.min(4096, Math.max(1, (int) Math.round((g.time - was) * HZ))); for (int i = 0; i < n && at < out.length; i++) out[at++] = (g.mix[i * 2] + g.mix[i * 2 + 1]) / 2; }
        return Arrays.copyOf(out, at);
    }
    /** What a phone lets through, which is what you need to follow somebody. */
    private static float[] speechBand(float[] w) { float[] o = new float[w.length]; float lo = 0, a = 0, b = 0; for (int i = 0; i < w.length; i++) { lo += .0418f * (w[i] - lo); a += .384f * (w[i] - lo - a); b += .384f * (a - b); o[i] = b; } return o; }
    private static void keep(String name, float[] w) {
        try { var d = java.nio.ByteBuffer.allocate(44 + w.length * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN); d.put("RIFF".getBytes()).putInt(36 + w.length * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(HZ).putInt(HZ * 2).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(w.length * 2);
            for (float v : w) d.putShort((short) (Math.max(-1, Math.min(1, v)) * 32767)); var dir = java.nio.file.Files.createDirectories(java.nio.file.Path.of("build/watch/guns")); java.nio.file.Files.write(dir.resolve(name + ".wav"), d.array()); } catch (java.io.IOException e) { System.out.println("    (gun) " + e); }
    }
    /** Hoodie: nobody in this game talks out loud, it's all bubbles. So the talking's a hiss shaped like talking, and it never leaves this check. */
    static void gunSound() {
        stage("twenty rounds next to somebody talking", 13); alone(); clear(); var rnd = new java.util.Random(7); float[] talk = new float[HZ * 7]; float a = 0, b = 0;
        for (int i = 0; i < talk.length; i++) { a += .2f * ((float) rnd.nextGaussian() - a); b += .02f * (a - b); talk[i] = (a - b) * .55f * (float) Math.pow(Math.max(0, Math.sin(Math.PI * 4 * i / HZ)), .7); }
        long said = g.game.engine().createSound(talk, 1, HZ); var p = g.player; p.sheathed = false; g.controller.camPitch = .5f; var heard = new ArrayList<String>(); var tap = g.sfx.tap;
        Runnable speak = () -> g.game.commands().voicePlay(g.game.reserve(astratto.bridge.AstrattoNative.KIND_VOICE), said, 2, astratto.bridge.AstrattoNative.VOICE_POSITIONAL | astratto.bridge.AstrattoNative.VOICE_REVERB, 1, 1, 0, g.controller.cx + 1.2f, g.controller.cy, g.controller.cz - 1, 32, 0);
        hear(3, null); speak.run(); float[] alone = hear(6.5, null); keep("ingame-talk", alone); float[] ref = speechBand(alone);
        for (String id : new String[]{"smg", "assault_rifle", "light_mg"}) {
            hear(3, null); var gun = new rpg.item.ItemStack(rpg.item.Items.find(id), 1); p.eq.set(rpg.item.ItemDef.Slot.MAIN, gun); int[] shots = {0}; double from = g.time + 1, last[] = {0}; speak.run();
            float[] both = hear(6.5, () -> { if (g.time < from || shots[0] >= 20) return; gun.charges = 30; p.gunReloadStart = -99; if (c.firearms.fire(p, g.controller.camYaw, .6f)) { shots[0]++; last[0] = g.time - from + 1; } }); keep("ingame-" + id, both);
            float[] y = speechBand(both); t.need(id + ": twenty rounds went off (" + shots[0] + ")", shots[0] == 20); StringBuilder row = new StringBuilder(); double after = -99, level = -99;
            for (double s = .25; s < 6; s += .25) {
                double ry = 0, rr = 0, yy = 0; for (int i = (int) (s * HZ), e = Math.min((int) ((s + .5) * HZ), Math.min(y.length, ref.length)); i < e; i++) { ry += ref[i] * y[i]; rr += ref[i] * ref[i]; yy += y[i] * y[i]; }
                double k = ry / Math.max(1e-12, rr), over = 10 * Math.log10(Math.max(1e-9, k * k * rr) / Math.max(1e-9, yy - k * k * rr)), down = 20 * Math.log10(Math.max(1e-3, Math.abs(k)));
                row.append(String.format(Locale.ROOT, " %+.2f:%.0f/%.0f", s - last[0], over, down)); if (after < -98 && s - last[0] >= 1) { after = over; level = down; }
            }
            System.out.println("    (gun) " + id + ", seconds from the last round: how far the talking is over everything else / how much it's been turned down, dB" + row);
            t.need(String.format(Locale.ROOT, "%s: a second after the last round you can follow the talking (%.0f dB over the rest, turned down %.1f dB)", id, after, -level), after > 6 && level > -2);
        }
        // the rest of the wiring: past your ear, a long way off, under a roof
        g.sfx.tap = heard::add; Npc s = one(Temperament.STEADY, "steady", X, Z); s.eq.set(rpg.item.ItemDef.Slot.MAIN, new rpg.item.ItemStack(rpg.item.Items.find("assault_rifle"), 1)); s.sheathed = false; t.frames(5);
        for (float off : new float[]{25, 70}) {
            heard.clear(); int was = c.firearms.passed; float[] at = null; for (int k = 0; k < 32 && at == null; k++) { float[] q = CityChecks005.clearSpot(p.x + off * (float) Math.cos(k * .19635), p.z + off * (float) Math.sin(k * .19635), 1, 1); float y = rpg.world.Ground.at(q[0], q[1]) + 1.6f; if (Math.abs(Math.hypot(q[0] - p.x, q[1] - p.z) - off) < 6 && g.vox.sight(q[0], y, q[1], g.controller.cx, g.controller.cy + .4f, g.controller.cz + 1.5f)) at = q; } if (!t.need("somewhere " + off + " m off that can see you", at != null)) continue; g.teleport(s, at[0], rpg.world.Ground.at(at[0], at[1]), at[1]); t.frames(3);
            for (int i = 0; i < 90; i++) { s.sheathed = false; s.duty = null; s.eq.get(rpg.item.ItemDef.Slot.MAIN).charges = 9; float dx = g.controller.cx - s.x, dz = g.controller.cz + 1.5f - s.z; if (s.cs.reload <= 0) c.firearms.fire(s, (float) Math.atan2(-dx, -dz), (float) Math.atan2(g.controller.cy + .4f - s.eyeY(), Math.hypot(dx, dz))); t.frames(1); }
            var kinds = new TreeSet<>(heard); System.out.println("    (gun) from " + Math.round(s.distTo(p)) + " m: " + (c.firearms.passed - was) + " by the ear, heard " + kinds);
            if (off < 30) t.need("rounds snap past the ear", c.firearms.passed > was && kinds.contains("bullet.crack")); else t.need("from down the road it's the far tape", kinds.contains("gun.far.rifle"));
        }
        g.sfx.tap = tap; alone();
    }
    /** Two people who live together, out for a walk, not speaking. Then speaking. */
    static void coupleRow() {
        stage("a couple", 17); var q = c.life.quarrels; Quarrels.trace = true; int pairs = 0; for (Npc n : g.npcs) if (q.other(n) != null) pairs++; t.need("people are with somebody (" + pairs / 2 + " couples)", pairs > 20); int up = q.kissed, off = q.stormed;
        for (int go = 0; go < 4; go++) {
            alone(); Npc a = null; for (Npc n : g.npcs) if (n.alive && q.other(n) != null && !n.watch() && n.routine != null && !cast.contains(n) && (a == null || g.roll(n.id, go * 7) > g.roll(a.id, go * 7))) a = n; if (a == null) return; Npc b = q.other(a); if (!a.loaded) g.ai.reload(a); if (!b.loaded) g.ai.reload(b);
            for (Npc n : List.of(a, b)) { n.duty = null; c.life.scenarios.interrupt(n); if (n.seatFurniture != 0) g.ai.brain().seating.stand(n); } g.teleport(a, X - .8f, rpg.world.Ground.at(X, Z), Z); g.teleport(b, X + .8f, rpg.world.Ground.at(X, Z), Z); t.frames(30);
            if (!t.need(a.name + " and " + b.name + " get into it", q.spat(a, b))) continue; if (FILM) CityChecksReel.film("couple" + go, AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(a), List.of(b));
            double t0 = g.time; int k = q.kissed + q.stormed, lines = 0; String sa = "", sb = ""; double done = -1; while (g.time - t0 < 45 && (done < 0 || g.time - done < 5)) { t.frames(1); if (a.speech != null && !a.speech.equals(sa)) { sa = a.speech; lines++; System.out.println("      (says) " + a.name + ": " + sa); } if (b.speech != null && !b.speech.equals(sb)) { sb = b.speech; lines++; System.out.println("      (says) " + b.name + ": " + sb); } if (done < 0 && q.kissed + q.stormed > k) done = g.time; }
            if (FILM) t.cut(); t.need("back and forth (" + lines + " lines), then it's over one way or the other", lines >= 2 && done > 0); t.need("no fists", a.fightTarget != b.id && b.fightTarget != a.id);
        }
        System.out.println("    (couple) made up " + (q.kissed - up) + ", walked off " + (q.stormed - off)); Quarrels.trace = false;
        alone(); rainStops();
    }
    /** The rest of it, the ones that need a shop round them. */
    static void streetShop() {
        stage("the little things, indoors", 13); dark.ai.Reactions.trace = true; dark.property.Security.Building in = null; DevCity.Place p = null;
        for (var b : c.security.buildings.values()) { var q = DevCity.placeOrNull(b.place); if (b.panel != null && q != null && c.stores.get(b.place) != null && !q.doors.isEmpty() && dark.world.CityFixtures.DOORS.get(b.place + "/" + q.doors.getFirst().name()) != null && (in == null || Math.hypot(q.cx() - X, q.cz() - Z) < Math.hypot(p.cx() - X, p.cz() - Z))) { in = b; p = q; } }
        if (!t.need("a shop with an alarm", in != null)) return; var hit = in; String shop = in.place; var d = dark.world.CityFixtures.DOORS.get(shop + "/" + p.doors.getFirst().name()); float[] at = CityChecks005.clearSpot(p.cx(), p.cz(), 1, 1); X = at[0]; Z = at[1];
        for (int i = 0; i < 4; i++) { float[] s = CityChecks005.clearSpot(X + (i % 2) * 2 - 1, Z + (i / 2) * 2 - 1, 1, 1); one(i < 2 ? Temperament.CURIOUS : Temperament.TIMID, i < 2 ? "nosy" : "nervous", s[0], s[1]); }
        mover = one(Temperament.STEADY, "steady", X + 1, Z); far = one(Temperament.CURIOUS, "nosy", X + 70, Z); cuffed = one(Temperament.CURIOUS, "nosy", X, Z + 1); cuffed.restraint = 1; t.frames(60); var r = c.life.reactions; Npc a = cast.get(0);
        rise("alarm", 1, 2.5, () -> g.state.commit("AlarmRaised", 0, hit.panel.id, "", 0, "a check"));
        rise("mask", 1, 3, () -> { mover.look.mask = rpg.actor.Appearance.MASK_BALACLAVA; g.teleport(mover, X, rpg.world.Ground.at(X, Z), Z); }); mover.look.mask = 0;
        float[] o = d.front(d.x + (d.x - p.cx()), d.z + (d.z - p.cz()));
        rise("shut", 1, 2, () -> { g.teleport(a, o[0], rpg.world.Ground.at(o[0], o[1]), o[1]); t.frames(5); r.shut(a, shop); });
        g.ui.console.core.set("ai_ignore_player", "0"); var s = new rpg.item.ItemStack(rpg.item.Items.find("gold_necklace"), 1); s.stolen = true; var had = g.player.eq.get(rpg.item.ItemDef.Slot.MAIN); boolean put = g.player.sheathed;
        rise("carrying", 1, 3, () -> { g.player.eq.set(rpg.item.ItemDef.Slot.MAIN, s); g.player.sheathed = false; t.at(X + .5f, rpg.world.Ground.at(X, Z), Z + .5f, 0); }); g.player.eq.set(rpg.item.ItemDef.Slot.MAIN, had); g.player.sheathed = put;
        g.ui.console.core.set("ai_ignore_player", "1"); cuffed.restraint = 0; dark.ai.Reactions.trace = false;
    }
    /** The numbers the design gives for food, sleep and what you can do to a gun in the street. Take one out and this goes red. */
    static void byTheBook() {
        stage("food, sleep and kit, by the book", 22); CityChecksUi.dress(); var p = g.player; var n = c.needs; c.focus.unlock();
        Object[][] menu = {{"apple", 5, 0, 0}, {"coffee", 0, 15, 10}, {"empanada", 15, 0, 0}, {"sandwich", 20, 0, 0}, {"big_bowl", 30, 0, 0}, {"vegan_bowl", 30, 20, 15}, {"taco_meal", 35, 25, 0}, {"burger_meal", 40, 30, 20}};
        for (Object[] m : menu) {
            var d = rpg.item.Items.find((String) m[0]); n.load(new HashMap<>()); n.hunger = .5f; p.hp = p.maxHp() * .4f; p.stamina = 0; p.cs.regenDelay = 60; c.focus.meter = 0; g.give(p, d, 1); p.cs.castCooldown = 0; g.items.perform(p, p.inv.first(d), "eat"); for (int f = 0; f < 240 && p.count(d) > 0; f++) t.frames(1);
            float hp = (p.hp / p.maxHp() - .4f) * 100, st = p.stamina / p.maxStamina() * 100, fo = c.focus.meter; t.need(String.format(Locale.ROOT, "%s: health %.1f, stamina %.1f, Focus %.1f", d.name, hp, st, fo), p.count(d) == 0 && Math.abs(hp - (int) m[1]) < 1.5 && Math.abs(st - (int) m[2]) < 1.5 && Math.abs(fo - (int) m[3]) < 1.5);
        }
        t.need("a burger keeps helping", n.help('h') > 1 && n.help('s') > 1 && n.help('f') > 1 && n.help('n') == 1); n.load(n.save()); t.need("through a load as well", n.help('s') > 1); n.update(121); t.need("not all night", n.help('s') == 1);
        n.load(new HashMap<>()); n.passed(960); t.need(String.format(Locale.ROOT, "sixteen hours up: hunger %.2f, sleep %.2f, tired %.2f", n.hunger, n.rest, n.fatigue), Math.abs(n.hunger - .5) < .01 && Math.abs(n.rest - .8) < .01 && Math.abs(n.fatigue - .4) < .01); t.need("short of wind", Math.abs(n.wind() - .75f) < .001);
        n.slept(60); t.need(String.format(Locale.ROOT, "an hour's sleep takes a quarter off each (%.2f, %.2f)", n.rest, n.fatigue), Math.abs(n.rest - .55) < .01 && Math.abs(n.fatigue - .15) < .01);
        var gun = c.loadout.bought(rpg.item.Items.find("smg")); t.need("a gun with a rail", gun != null); var l = c.loadout; t.need("nothing on him, nothing to fit", "Not on you".equals(l.field(gun, "suppressor"))); for (String k : new String[]{"suppressor", "flashlight"}) g.give(p, dark.item.Guns.partItem(k), 1);
        float loud = dark.item.Guns.noise(gun); String a = l.field(gun, "suppressor"), b = l.field(gun, "flashlight"); t.need("suppressor and light go on in the street (" + a + ", " + b + ")", a == null && b == null && dark.item.Guns.suppressed(gun) && dark.item.Guns.hasLight(gun) && dark.item.Guns.noise(gun) < loud * .5 && p.count(dark.item.Guns.partItem("suppressor")) == 0);
        t.need("no barrels, no drums, that's a counter job", !dark.item.Guns.PARTS.get("drum_mag").slot().equals("muzzle") && dark.item.Guns.profileOf(dark.item.Guns.model("smg"), Map.of("magazine", "drum_mag")).handling() == 1);
        String out = l.draw(gun); t.need("the gun comes out (" + out + ")", out == null && l.drawn() == gun); t.frames(60); g.controller.aimHeld = true; boolean before = g.ai.stealth.beamOn(p); l.lamp(); boolean on = g.ai.stealth.beamOn(p); t.need(String.format(Locale.ROOT, "the light's off till he switches it on (%s, %s; holding %s, put away %s, light fitted %s, lit %s, %.2f of daylight at %.1f)", before, on, l.drawn() == null ? "nothing" : l.drawn().def.id, p.sheathed, dark.item.Guns.hasLight(gun), l.lit, rpg.ai.Stealth.daylight(g.state.hourOfDay()), g.state.hourOfDay()), !before && on); l.load(l.save()); t.need("and off again after a load", !l.lit); g.controller.aimHeld = false;
        t.need("off again, back in the pack", l.field(gun, "suppressor") == null && !dark.item.Guns.suppressed(gun) && p.count(dark.item.Guns.partItem("suppressor")) == 1);
    }
    /** It says seven till ten on the door, so somebody had better be in there. */
    static void breakfast() {
        stage("the restaurant, open to close", 6.8); var s = c.stores.get("restaurant"); int[] on = new int[24], days = new int[7]; for (int d = 0; d < 4; d++) for (double h = 7.2; h < 22; h += 1) { CityChecksEvents.jump(h); t.frames(60 * 2); int k = 0; for (Npc n : g.npcs) if (c.staffOf(s).contains(n.id) && n.alive && n.routine != null && n.routine.onShift(g.state.hourOfDay())) k++; on[(int) h] += k > 0 ? 1 : 0; if (k == 0) System.out.printf(Locale.ROOT, "    (open) day %d, %.1f: nobody on%n", d, h); }
        for (int h = 7; h < 22; h++) t.need(h + " o'clock, somebody's on (" + on[h] + " of 4 days)", on[h] == 4); t.need("open at eight", c.trade != null && dark.econ.Trade.hours("restaurant")[0] == 7 && dark.econ.Trade.hours("restaurant")[1] == 22);
    }
    private static dark.smart.Bar pub(double hour) { return pub("restaurant", hour); }
    private static dark.smart.Bar pub(String shop, double hour) {
        stage("the bar", hour); c.elapsed.run(1); c.nightlife.trace = true; c.nightlife.update(); var bar = c.smart.counters.barOf(shop); t.need("there's a bar", bar != null); Npc by = c.nightlife.bartender(shop);
        t.need("and somebody's been taken on to mix (" + (by == null ? "nobody" : by.name + ", " + by.routine.trait) + ")", by != null); if (by == null) return null;
        var s = c.stores.get(shop); for (String k : dark.item.CityItems.COCKTAILS.keySet()) t.need(k + " on the shelf", s.line(k) != null && s.line(k).qty > 0); if (!by.loaded) g.ai.reload(by); by.duty = null; float[] at = DevCity.place(shop).point("counter"); g.teleport(by, at[0], at[1], at[2]);
        float[] cu = DevCity.place(shop).point("customer"); t.at(cu[0] - 6, cu[1], cu[2] + 3, 0); g.ui.console.core.set("ai_ignore_player", "1"); t.frames(60); return bar;
    }
    private static Npc regular(Temperament want, String trait, dark.smart.Bar bar, long cash) { Npc n = one(want, trait, X, Z); float[] cu = DevCity.place("restaurant").point("customer"); g.teleport(n, cu[0] - 5 - cast.size(), cu[1], cu[2] + 1.5f * cast.size()); long p = c.money.pocketOf(n.id); if (p < cash) c.ledger.transfer("ext:contracts", dark.econ.Money.pocket(n.id), cash - p, "check", c.ledger.newEvent()); n.hunger = .4f; return n; }
    private static long tipped() { return c.nightlife.books.getOrDefault("restaurant", new TreeMap<>()).values().stream().mapToLong(d -> d.tips).sum(); }   // out of the book, she buys her dinner with it
    /** Two mates, two drinks each, somebody mixing them. */
    static void barNight() {
        var bar = pub(18); if (bar == null) return; Npc by = c.nightlife.bartender("restaurant"); Npc a = regular(Temperament.CURIOUS, "cheerful", bar, 90), b = regular(Temperament.MEDIATOR, "talkative", bar, 90); var s = c.stores.get("restaurant"); int stock = 0; for (String k : dark.item.CityItems.COCKTAILS.keySet()) stock += s.line(k).qty; long till = c.ledger.balance(s.account), had = c.money.pocketOf(a.id) + c.money.pocketOf(b.id), tips = tipped();
        c.nightlife.take(a, b, "restaurant", 2); int mixed = bar.mixed, slid = 0, seated = 0; if (FILM) CityChecksReel.film("barnight", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(by), List.of(a, b)); double peak = 0; boolean held = false;
        for (int f = 0; f < 60 * 150 && (c.nightlife.out(a) || c.nightlife.out(b)); f++) { t.frames(1); listen(); held |= dark.item.CityItems.cocktail(a.inHand); peak = Math.max(peak, c.alcohol.level(a)); if (a.seated) seated++; if (f % 300 == 0) System.out.printf(Locale.ROOT, "    (bar) %.0f s %s: %s, %s: %s, %s: %s, %d glasses about%n", f / 60f, a.name, a.routine.doing, b.name, b.routine.doing, by.name, by.routine.doing, bar.glasses.size()); if (f % 300 == 0) System.out.println("    (bar) " + c.smart.counters.line(bar.f)); if (FILM && f == 60 * 75) t.cut(); }
        if (FILM) t.cut(); int now = 0; for (String k : dark.item.CityItems.COCKTAILS.keySet()) now += s.line(k).qty; long spent = had - c.money.pocketOf(a.id) - c.money.pocketOf(b.id);
        t.need("he mixed them (" + (bar.mixed - mixed) + ")", bar.mixed - mixed >= 3); t.need("off the shelf, one for one", stock - now == bar.mixed - mixed); t.need("they had them in their hands", held); t.need("they paid, the till got it ($" + spent + " out, $" + (c.ledger.balance(s.account) - till) + " in, $" + (tipped() - tips) + " tips)", spent > 0 && c.ledger.balance(s.account) > till && tipped() > tips);
        t.need(String.format(Locale.ROOT, "it's gone to their heads (%.2f)", peak), peak > .3); int took = bar.collected; for (int f = 0; f < 60 * 40 && !bar.glasses.isEmpty(); f++) t.frames(1); t.need("empties are in (" + bar.collected + "), bar's wiped (" + bar.wiped + ")", bar.glasses.isEmpty() && bar.collected > took - 1 && bar.collected > 0 && bar.wiped > 0);
    }
    /** The glasses, close up, and one for the player. */
    static void barPlayer() {
        var bar = pub(18); if (bar == null) return; g.ui.console.invisible = false; Npc by = c.nightlife.bartender("restaurant"); CityChecksUi.dress(); c.ledger.transfer("ext:contracts", dark.econ.Money.pocket(c.me), 200, "check", c.ledger.newEvent()); float[] cu = DevCity.place("restaurant").point("customer"); g.teleport(g.player, cu[0], cu[1], cu[2]); g.controller.snapTo((float) Math.atan2(g.player.x - bar.f.x, g.player.z - bar.f.z)); t.frames(20);
        String[] all = dark.item.CityItems.COCKTAILS.keySet().toArray(String[]::new); float[] o = c.smart.counters.out(bar.f); for (int i = 0; i < 5; i++) bar.show(all[i], (i - 2) * .55f); t.frames(5); g.reviewCam = new float[]{bar.f.x + o[0] * 1.75f, bar.f.floor + 1.55f, bar.f.z + o[1] * 1.75f, bar.f.x, bar.f.floor + 1.12f, bar.f.z}; t.frames(10); t.shot("bar-five"); g.reviewCam = new float[]{bar.f.x + o[0] * 6, bar.f.floor + 1.6f, bar.f.z + o[1] * 6, bar.f.x, bar.f.floor + 1.1f, bar.f.z}; t.frames(10); t.shot("bar-across"); g.reviewCam = null; bar.glasses.clear();
        { float[] spot = DevCity.place("restaurant").point("counter"); t.frames(60 * 8); g.teleport(by, spot[0], spot[1], spot[2]); t.frames(60 * 6); float[] back = {bar.f.x - o[0], bar.f.z - o[1]}; t.need(String.format(Locale.ROOT, "shoved off her spot, she walks back to it (%.2f m)", by.distTo(back[0], back[1])), by.distTo(back[0], back[1]) < .6); g.teleport(by, spot[0], spot[1], spot[2]); }
        if (FILM) CityChecksReel.film("barplayer", AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(g.player), List.of(by)); long cash = c.money.pocketOf(c.me); String no = bar.order("mai_tai"); t.need("ordered (" + no + ")", no == null); t.need("nothing for nothing yet", g.player.count(dark.item.CityItems.MAI_TAI) == 0); for (int f = 0; f < 60 * 25 && g.player.count(dark.item.CityItems.MAI_TAI) == 0; f++) t.frames(1); t.need("he was stood behind it (" + String.format(Locale.ROOT, "%.1f", (by.x - bar.f.x) * o[0] + (by.z - bar.f.z) * o[1]) + ")", (by.x - bar.f.x) * o[0] + (by.z - bar.f.z) * o[1] < -.4); t.need("got it, paid for it ($" + (cash - c.money.pocketOf(c.me)) + ")", g.player.count(dark.item.CityItems.MAI_TAI) == 1 && c.money.pocketOf(c.me) < cash);
        g.items.perform(g.player, g.player.inv.first(dark.item.CityItems.MAI_TAI), "eat"); t.frames(60 * 3); if (FILM) t.cut(); t.need("down it goes, glass stays", g.player.count(dark.item.CityItems.MAI_TAI) == 0 && bar.glasses.size() == 1);
        for (int i = 0; i < 4; i++) { c.alcohol.ordered(g.player); c.alcohol.sip(g.player, 1); } c.elapsed.run(30); t.frames(120); System.out.printf(Locale.ROOT, "    (bar) player at %.2f, %s%n", c.alcohol.level(g.player), c.alcohol.step(g.player)); t.need("he won't pour another (" + bar.order("mojito") + ")", "Cut off".equals(bar.refuse(g.player, by)));
        if (FILM) { t.reel.roll("barsway"); t.frames(60 * 8); t.cut(); } var kept = c.alcohol.save(); double was = c.alcohol.level(g.player); c.alcohol.load(null); t.need("an old save's sober", c.alcohol.level(g.player) == 0); c.alcohol.load(kept); t.need("a new one isn't", Math.abs(c.alcohol.level(g.player) - was) < .001);
        double at = g.state.minutes; while (c.alcohol.level(g.player) > 0 && g.state.minutes - at < 1440) c.elapsed.run(10); t.need(String.format(Locale.ROOT, "wears off (%.1f h)", (g.state.minutes - at) / 60), c.alcohol.level(g.player) == 0 && g.state.minutes - at < 600); g.ui.console.invisible = true; CityChecksEvents.jump(12); g.weatherSystem.force("clear", bar.f.x, bar.f.z, 5); g.reviewCam = new float[]{bar.f.x + o[0] * 6, bar.f.floor + 1.6f, bar.f.z + o[1] * 6, bar.f.x, bar.f.floor + 1.1f, bar.f.z}; t.frames(20); t.shot("bar-noon"); g.reviewCam = null;
    }
    /** One thing at a time and by name. More than ten seconds late and we stop right there and say what he's doing instead. Hoodie called the last one a raffle. He's right. */
    private static boolean step(String what, Npc n, double due, dark.smart.Bar bar, java.util.function.BooleanSupplier done) {
        double t0 = g.time; while (!done.getAsBoolean() && g.time - t0 < due + 10) t.frames(1); boolean ok = done.getAsBoolean(); float[] st = c.nightlife.stand(n);
        return t.need(String.format(Locale.ROOT, "%s %s (%.1f s, due in %.0f)%s", n.name, what, g.time - t0, due, ok ? "" : String.format(Locale.ROOT, ": instead he's %s, goal %s, holding %s, at %.1f,%.1f, spot %s, behind the bar: %s, line: %s; %s, stress %.2f, talking: %s, serving again: %s", n.routine.doing, n.goal, n.inHand == null ? "nothing" : n.inHand.id, n.x, n.z, st == null ? "none" : String.format(Locale.ROOT, "%.1f,%.1f", st[0], st[1]), c.nightlife.bartender("restaurant").routine.doing, c.smart.counters.line(bar.f), c.life.keeping(n), c.life.motives.stress(n), c.banter.inChat(n), bar.mixing() ? "yes" : bar.shut())), ok);
    }
    /** Two at the bar, stood up, one drink in. Then the same two on their fourth. Turn the sound off and tell me which is which. */
    static void barMates() { mates(); barFull(); }
    private static void mates() {
        var bar = pub(18); if (bar == null) return; Npc a = regular(Temperament.CURIOUS, "cheerful", bar, 140), b = regular(Temperament.MEDIATOR, "talkative", bar, 140); c.relations.nudge(a.id, b.id, .5f, "check"); c.relations.nudge(b.id, a.id, .5f, "check");
        for (int part = 0; part < 2; part++) {
            c.nightlife.take(a, b, "restaurant", 1); c.nightlife.pair(a, b); c.nightlife.stood(a, b); int said = c.banter.conversations;
            for (Npc n : List.of(a, b)) if (!step("gets to the bar", n, 5, bar, () -> n.distTo(bar.f.x, bar.f.z) < 6.5f && String.valueOf(n.routine.doing).startsWith("waiting at"))) return;
            Npc[] go = {a, b}; for (int f = 0; f < 60 * 14 && !bar.busy(a) && !bar.busy(b); f++) t.frames(1); if (bar.busy(b)) go = new Npc[]{b, a};
            for (Npc n : go) if (!step("orders", n, 4, bar, () -> bar.busy(n) || rpg.item.Items.drink(n.inHand)) || !step("gets served", n, 10, bar, () -> rpg.item.Items.drink(n.inHand)) || !step("gets to his own spot", n, 4, bar, () -> c.nightlife.stand(n) != null && n.distTo(c.nightlife.stand(n)[0], c.nightlife.stand(n)[1]) < .5f)) return;
            t.need(String.format(Locale.ROOT, "side by side, not on top of each other (%.2f m)", a.distTo(b)), a.distTo(b) > .85 && a.distTo(b) < 1.6);
            if (part == 1) { c.alcohol.at(a, 3.6); c.alcohol.at(b, 3.2); t.frames(240); }
            System.out.printf(Locale.ROOT, "    (mates) part %d: %s %.2f, %s %.2f, %.2f m apart%n", part, a.name, c.alcohol.level(a), b.name, c.alcohol.level(b), a.distTo(b)); if (FILM) CityChecksReel.film(part == 0 ? "mates1" : "mates4", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(a, b), List.of());
            int sips = 0, over = 0, both = 0, talk = 0, leanA = 0, leanB = 0, back = 0; boolean wasA = false, wasB = false; float far = 0, x0 = a.x, z0 = a.z;
            for (int f = 0; f < 60 * 45; f++) {
                t.frames(1); boolean da = a.working != null && a.working.action.equals("drink"), db = b.working != null && b.working.action.equals("drink"); if (da && !wasA) sips++; if (db && !wasB) sips++; wasA = da; wasB = db; boolean ta = a.speech != null && a.speechUntil > g.time, tb = b.speech != null && b.speechUntil > g.time;
                if (da && ta || db && tb) over++; if (ta && tb) both++; if (ta || tb) talk++; if (g.time - a.elbowAt < .5) leanA++; if (g.time - b.elbowAt < .5) leanB++; far = Math.max(far, (float) Math.hypot(a.x - x0, a.z - z0));
            }
            if (FILM) t.cut(); t.need(String.format(Locale.ROOT, "drink %d: %d sips, %.0f s of talk, both at once %.1f s, drinking while talking %.1f s, on the bar %.0f and %.0f s", part == 0 ? 1 : 4, sips, talk / 60f, both / 60f, over / 60f, leanA / 60f, leanB / 60f), sips >= 2 && talk > 60 * 10 && both < 30 && over < 20 && leanA > 0 && leanB > 0);
            t.need("they talked to each other (" + (c.banter.conversations - said) + " rounds)", c.banter.conversations - said >= 2);
        }
    }
    /** A full bar. Two and two and one on his own and one who walks off: somebody gets talked to in the line, somebody's had four already. Everybody gets a drink or this fails, and it's got to look like a night out. */
    static void barFull() {
        var bar = pub(18.5); if (bar == null) return; Npc by = c.nightlife.bartender("restaurant"); var all = new ArrayList<Npc>(); Temperament[] who = {Temperament.CURIOUS, Temperament.MEDIATOR, Temperament.STEADY, Temperament.PROTECTIVE, Temperament.GUARDED, Temperament.ASSERTIVE}; String[] trait = {"cheerful", "talkative", "easygoing", "warm", "gruff", "restless"};
        for (int i = 0; i < 6; i++) { Npc n = regular(who[i], trait[i], bar, 140); all.add(n); float[] q = null; for (int k = 0; k < 400 && q == null; k++) { float x = bar.f.x - 6 + k % 20 * .6f, z = bar.f.z - 6 + k / 20 * .6f; if (n.distTo(bar.f.x, bar.f.z) >= 0 && Math.hypot(x - bar.f.x, z - bar.f.z) > 2.6 && DevCity.place("restaurant").inside(x, z) && g.vox.navigation.validPoint(x, bar.f.floor, z, d -> false) && g.vox.clear(x, bar.f.floor + 1.2f, z, bar.f.x + c.smart.counters.out(bar.f)[0] * 1.6f, bar.f.floor + 1.2f, bar.f.z + c.smart.counters.out(bar.f)[1] * 1.6f)) { boolean free = true; for (Npc m : all) if (m != n && m.distTo(x, z) < 1) free = false; if (free) q = new float[]{x, z}; } } if (!t.need("somewhere for " + n.name + " to walk in from", q != null)) return; g.teleport(n, q[0], bar.f.floor, q[1]); }
        Npc a = all.get(0), b = all.get(1), d = all.get(2), e = all.get(3), solo = all.get(4), off = all.get(5); for (Npc[] p : new Npc[][]{{a, b}, {d, e}}) { c.relations.nudge(p[0].id, p[1].id, .5f, "check"); c.relations.nudge(p[1].id, p[0].id, .5f, "check"); } c.alcohol.at(d, 2.2);
        c.nightlife.take(a, b, "restaurant", 2); c.nightlife.take(d, e, "restaurant", 2); c.nightlife.take(solo, null, "restaurant", 2); c.nightlife.take(off, null, "restaurant", 1); c.nightlife.stood(all.toArray(Npc[]::new)); var got = new LinkedHashMap<Npc, Integer>(); boolean spoke = false, walked = false; int busy = 0, laughs = 0, turned = 0, alone = 0, n0 = 0; boolean rolling = false; double from = 0;
        for (int f = 0; f < 60 * 130; f++) {
            t.frames(1); for (Npc n : all) if (rpg.item.Items.drink(n.inHand)) got.putIfAbsent(n, f / 60);
            if (!spoke) for (Npc n : all) if (n != off && c.smart.counters.place(bar.f, n) == 1) { n.lookAt = by.id; n.lookUntil = g.time + 8; spoke = true; System.out.println("    (full) " + n.name + " gets talked to in the line"); break; }
            if (!walked && c.smart.counters.place(bar.f, off) == 0) { walked = true; c.nightlife.take(off, null, "restaurant", 1); off.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, off.x + c.smart.counters.out(bar.f)[0] * 3, off.z + c.smart.counters.out(bar.f)[1] * 3, Float.NaN, false, g.time + 12, "changed his mind"); off.nextThink = 0; System.out.println("    (full) " + off.name + " walks off from the front"); }
            if (!rolling && got.keySet().containsAll(List.of(a, b, d, e, solo))) { rolling = true; from = g.time; if (FILM) CityChecksReel.film("fullbar", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(a, b, d, e), List.of(solo, by)); }
            if (rolling) { n0++; if (by.inHand != null || bar.busy(a) || !"behind the bar".equals(by.routine.doing)) busy++; for (Npc n : all) if (n.reply == Npc.Reply.LAUGH || n.reply == Npc.Reply.DOUBLE) { laughs++; break; } float face = Math.abs(rpg.actor.Actor.wrap(solo.yaw - bar.facing())); if (c.nightlife.stands(solo)) { alone++; if (face > 2.2f) turned++; } if (g.time - from > 45) break; }
            if (f % 600 == 0) System.out.println("    (full) " + f / 60 + " s, " + c.smart.counters.line(bar.f) + ", served " + got.size());
        }
        if (FILM && rolling) t.cut(); for (Npc n : all) t.need(n.name + " got a drink" + (n == off ? " in the end" : "") + " (" + (got.containsKey(n) ? got.get(n) + " s" : "never, he's " + n.routine.doing) + ")", got.containsKey(n)); t.need("somebody got talked to and somebody walked off", spoke && walked);
        if (rolling) t.need(String.format(Locale.ROOT, "a night out: %.0f s of laughing, one on his own for %.0f s and turned to the room for %.0f of it, bartender busy %.0f of %.0f s", laughs / 60f, alone / 60f, turned / 60f, busy / 60f, n0 / 60f), laughs > 30 && alone > 600 && turned > 120 && busy > n0 * .4);
    }
    /** Hoodie's yellow room, one thing at a time: the old lamps, fewer lamps, the room's own colour, both, and then the light before the curve gets it. */
    static void barLight() {
        var bar = pub(18.6); if (bar == null) return; var p = DevCity.place("restaurant"); float[] o = c.smart.counters.out(bar.f); g.weatherSystem.force("clear", bar.f.x, bar.f.z, 5); var xs = new TreeSet<Integer>(); var zs = new TreeSet<Integer>(); var ys = new TreeSet<Integer>(); int fl = (int) bar.f.floor;
        for (int x = (int) p.x0; x <= p.x1; x++) for (int z = (int) p.z0; z <= p.z1; z++) for (int y = fl; y < fl + 6; y++) if (g.vox.block(x, y, z) == rpg.world.Blocks.SOFT_LAMP) { xs.add(x); zs.add(z); ys.add(y); }
        var gone = new ArrayList<int[]>(); for (int x : xs) for (int z : zs) for (int y : ys) { int was = g.vox.block(x, y, z); if (was != rpg.world.Blocks.SOFT_LAMP && was != rpg.world.Blocks.AIR) gone.add(new int[]{x, y, z, was}); } t.need("lamps to put back (" + gone.size() + ", " + xs + " by " + zs + ")", !gone.isEmpty());
        g.teleport(g.player, bar.f.x + o[0] * 6, bar.f.floor, bar.f.z + o[1] * 6); g.reviewCam = new float[]{bar.f.x + o[0] * 6, bar.f.floor + 1.6f, bar.f.z + o[1] * 6, bar.f.x, bar.f.floor + .6f, bar.f.z}; float bloom = g.cfg.bloom;
        for (int lamps = 1; lamps >= 0; lamps--) {
            for (int[] b : gone) g.setBlock(b[0], b[1], b[2], lamps == 1 ? rpg.world.Blocks.SOFT_LAMP : b[3]); t.frames(120);
            for (int k = 0; k < 3; k++) { rpg.render.Atmosphere.test = k == 0 ? 1 : k == 1 ? 0 : 2; g.cfg.bloom = k == 2 ? 0 : bloom; t.frames(300); t.shot("light-" + (lamps == 1 ? "oldlamps" : "fewlamps") + (k == 0 ? "-oldcolour" : k == 1 ? "-owncolour" : "-raw")); }
        }
        rpg.render.Atmosphere.test = 0; g.cfg.bloom = bloom; g.reviewCam = null;
    }
    /** The club. Anybody can have a drink at the front, nobody gets in the back, and what's in that till didn't come out of the restaurant's. */
    static void clubBar() {
        var bar = pub("clubhouse", 18); if (bar == null) return; g.ui.console.invisible = false; CityChecksUi.dress(); var s = c.stores.get("clubhouse"); long club = c.ledger.balance(s.account), rest = c.ledger.balance(c.stores.get("restaurant").account); int had = s.line("mojito").qty;
        var front = dark.world.CityFixtures.DOORS.get("clubhouse/Club door"); t.need("the front door's for everybody", front != null && !front.locked); Npc made = g.npcs.stream().filter(n -> n.alive && c.roles.has(n.id, dark.role.Roles.Role.MAFIA)).findFirst().orElse(null);
        for (String d : new String[]{"Meeting room door", "Office door", "Storeroom door"}) { var door = dark.world.CityFixtures.DOORS.get("clubhouse/" + d); t.need(d + ": not you, but him, sure", door != null && door.locked && door.access != null && door.access.apply(g.player) != null && made != null && door.access.apply(made) == null); }
        c.ledger.transfer("ext:contracts", dark.econ.Money.pocket(c.me), 100, "check", c.ledger.newEvent()); float[] cu = DevCity.place("clubhouse").point("customer"), o = c.smart.counters.out(bar.f); g.teleport(g.player, cu[0], cu[1], cu[2]); g.controller.snapTo((float) Math.atan2(g.player.x - bar.f.x, g.player.z - bar.f.z)); t.frames(20);
        if (FILM) CityChecksReel.film("clubbar", AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(g.player), List.of(c.nightlife.bartender("clubhouse"))); String no = bar.order("mojito"); t.need("ordered (" + no + ")", no == null); var d = rpg.item.Items.find("mojito"); for (int f = 0; f < 60 * 25 && g.player.count(d) == 0; f++) t.frames(1);
        t.need("got it", g.player.count(d) == 1); t.frames(120); if (FILM) t.cut(); g.reviewCam = new float[]{bar.f.x + o[0] * 6, bar.f.floor + 1.6f, bar.f.z + o[1] * 6, bar.f.x, bar.f.floor + 1.1f, bar.f.z}; t.frames(20); t.shot("club-bar"); g.reviewCam = null;
        t.need(String.format("the club's till took it ($%d), off the club's shelf (%d to %d), the restaurant's didn't move ($%d)", c.ledger.balance(s.account) - club, had, s.line("mojito").qty, c.ledger.balance(c.stores.get("restaurant").account) - rest), c.ledger.balance(s.account) > club && s.line("mojito").qty == had - 1 && c.ledger.balance(c.stores.get("restaurant").account) == rest); g.ui.console.invisible = true;
    }
    /** Two weeks of it with nobody watching, twice over with different luck. The books say what they say. */
    static void barWeek() {
        t.section("Life: two weeks behind the bar"); CityChecksEvents.bind(); CityChecks004.fresh(); dark.ai.Nightlife.trace = true; long was = c.elapsed.salt;
        for (long seed : new long[]{101, 202}) {
            c.elapsed.salt = seed; c.nightlife.load(new HashMap<>()); c.alcohol.load(null); c.nightlife.update(); Npc by = c.nightlife.bartender("restaurant"); t.need("seed " + seed + ": somebody's been taken on", by != null); if (by == null) continue; c.elapsed.run(1440 - g.state.minutes % 1440 + 1); long first = (long) (g.state.minutes / 1440), pay = c.ledger.balance(c.stores.get("restaurant").account);
            for (int w = 0; w < 2; w++) {
                c.elapsed.run(1440 * 7); long in = 0, stock = 0, wage = 0, tips = 0; int guests = 0, drinks = 0, cut = 0, nights = 0;
                for (var e : c.nightlife.books.get("restaurant").entrySet()) if (e.getKey() >= first + w * 7 && e.getKey() < first + w * 7 + 7) { var d = e.getValue(); if (d.wage > 0) nights++; in += d.in; stock += d.stock; wage += d.wage; tips += d.tips; guests += d.guests.size(); drinks += d.drinks; cut += d.cut; System.out.printf("    (week) seed %d day %d: %d guests, %d drinks, $%d in, $%d stock, $%d wages, $%d left, $%d tips, %d cut off%n", seed, e.getKey(), d.guests.size(), d.drinks, d.in, d.stock, d.wage, d.left(), d.tips, d.cut); }
                System.out.printf(Locale.ROOT, "    (week) seed %d week %d: %d nights, %.1f guests a night, %d drinks, $%d in, $%d stock, $%d wages = $%d, $%d tips, %d cut off; dark nights %s; still on: %s%n", seed, w + 1, nights, guests / (float) Math.max(1, nights), drinks, in, stock, wage, in - stock - wage, tips, cut, Arrays.toString(c.nightlife.closed.get("restaurant")), c.nightlife.bartender("restaurant") != null);
                t.need("seed " + seed + " week " + (w + 1) + ": people came, every shift he did got paid", guests > 0 && wage == nights * 155L);
            }
            { String acc = c.stores.get("restaurant").account; var sum = new TreeMap<String, Long>(); for (var e : c.ledger.log()) if (e.minute() >= first * 1440.0) { long v = acc.equals(e.to()) ? e.amount() : acc.equals(e.from()) ? -e.amount() : 0; if (v != 0) { String why = e.reason().replaceAll("[0-9$]+", "#"); int cutAt = why.indexOf(" at "); sum.merge(cutAt > 0 ? why.substring(0, cutAt) : why, v, Long::sum); } } sum.forEach((k, v) -> System.out.printf("    (ledger) %+d %s%n", v, k)); System.out.println("    (ledger) the log goes back to day " + (int) (c.ledger.log().getFirst().minute() / 1440)); }
            System.out.printf("    (week) seed %d: restaurant $%d before, $%d after%n", seed, pay, c.ledger.balance(c.stores.get("restaurant").account));
        }
        c.elapsed.salt = was;
    }
    /** One of them has too many. Slowed down, cut off, walked home by the one who didn't. */
    static void barDrunk() {
        var bar = pub(18); if (bar == null) return; Npc by = c.nightlife.bartender("restaurant"); Npc a = regular(Temperament.CURIOUS, "cheerful", bar, 140), b = regular(Temperament.MEDIATOR, "talkative", bar, 90); a.hunger = .7f; c.relations.nudge(a.id, b.id, .5f, "check"); c.relations.nudge(b.id, a.id, .5f, "check");
        // he got mugged this afternoon, that's his reason. How many he wants after that is his business
        long mugger = g.npcs.stream().filter(n -> n != a && n != b && n.alive && rpg.ai.AiSystem.crook(n)).mapToLong(n -> n.id).findFirst().orElse(0);   // b.id + 1 turned out to be a property box. He spent the whole night cursing out a box
        a.remember(new rpg.ai.Memory("ROBBERY", mugger, a.id, "DevCity", g.state.minutes - 200, 1, "witnessed", 0, 60, "robbed this afternoon"), 24); a.memories.getLast().reported = true; t.need("a rough day", c.nightlife.rough(a));
        c.nightlife.take(a, b, "restaurant", 1); c.nightlife.take(a, null, "restaurant", 0); c.nightlife.pair(a, b); c.nightlife.trace = true; int refusals = bar.refusals; double peak = 0; boolean water = false, loud = false, escorted = false, road = false; String said = ""; double homeAt = -1; int cuts = 0;
        
        for (int f = 0; f < 60 * 420 && c.nightlife.out(a); f++) {
            t.frames(1); peak = Math.max(peak, c.alcohol.level(a)); if (FILM && cuts == 0 && homeAt < 0 && c.alcohol.level(a) > 1.4) { CityChecksReel.film("drunk", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(a), List.of()); cuts = 1; } String now = a.speech == null ? "" : String.valueOf(a.speech); water |= a.routine.doing != null && c.nightlife.watered(a); if (b.lastOutcome != null && b.lastOutcome.startsWith("seeing")) { escorted = true; if (homeAt < 0) { homeAt = f; if (FILM) { t.cut(); CityChecksReel.film("walkedhome", AstrattoCam.Size.FULL, AstrattoCam.Angle.THREE_QUARTER, List.of(a, b), List.of()); cuts = 2; } } }
            if (!now.equals(said)) { said = now; if (!said.isEmpty()) System.out.printf(Locale.ROOT, "    (drunk) %.0f s at %.2f (%s) %s: %s%n", f / 60f, c.alcohol.level(a), c.alcohol.step(a), a.name, said); }
            road |= a.asleep(); if (homeAt >= 0 && cuts == 2 && f - homeAt > 60 * 40) { t.cut(); cuts = 0; }
            if (f % 600 == 0) System.out.printf(Locale.ROOT, "    (drunk) %.0f s %s %.2f heading for %.2f, %d drinks: %s | %s: %s%n", f / 60f, a.name, c.alcohol.level(a), c.alcohol.coming(a), c.alcohol.recent(a), a.routine.doing, b.name, b.routine.doing);
        }
        if (FILM && cuts > 0) t.cut(); System.out.printf(Locale.ROOT, "    (drunk) %s, %.0f kilos, peaked at %.2f%n", a.name, dark.life.Alcohol.kilos(a), peak);
        t.need(String.format(Locale.ROOT, "properly unsteady (%.2f)", peak), peak >= dark.life.Alcohol.UNSTEADY); t.need("water first", water); t.need("then cut off (" + (bar.refusals - refusals) + ")", bar.refusals > refusals); t.need(b.name + " saw them home", escorted); t.need("didn't drop off in the street", !road);
    }
    /** Eye to the glass, every kind of it, and everything that's supposed to take it away again. */
    static void sightView() {
        stage("looking down the sights", 14); CityChecksUi.dress(); var l = c.loadout; var pc = g.controller; g.reviewCam = null; float side = pc.shoulder; String[][] kit = {{"rifle", ""}, {"carbine_rifle", "reddot"}, {"carbine_rifle", "holo"}, {"carbine_rifle", "prism"}}; rpg.item.ItemStack gun = null; String had = "";
        for (String[] k : kit) {
            if (!k[0].equals(had)) gun = l.bought(rpg.item.Items.find(k[0])); had = k[0]; if (!k[1].isEmpty()) dark.item.Guns.setMod(gun, "optic", k[1]); l.draw(gun); g.player.sheathed = false; t.frames(60);
            pc.sightView(); t.frames(20); t.need(k[0] + " " + k[1] + ": nothing till he aims", pc.through == 0); hold(true, 30); pc.sightView(); hold(true, 40); float off = (float) Math.sqrt(Math.pow(pc.cx - g.player.x, 2) + Math.pow(pc.cy - g.player.eyeY(), 2) + Math.pow(pc.cz - g.player.z, 2));
            t.need(String.format(Locale.ROOT, "%s %s: his eye's behind it (%.2f, %.2f m off)", k[0], k[1], pc.through, off), pc.through > .99f && off < .05f); t.shot("sight-" + k[0] + "-" + (k[1].isEmpty() ? "own" : k[1])); hold(false, 30); t.need("let go and he's back on the same shoulder", pc.through < .01f && pc.shoulder == side);
        }
    }
    /** A rifle three blocks over. They stop, they look, they carry on. Nobody runs and nobody rings anybody. */
    static void farShots() {
        stage("shots a long way off", 14); g.ui.console.core.set("ai_ignore_player", "1"); g.ui.console.invisible = true; var rx = c.life.reactions; dark.ai.Reactions.trace = true; List<Npc> near = new ArrayList<>(), mid = new ArrayList<>(), all = new ArrayList<>();
        for (int i = 0; i < 24; i++) { float r = i < 6 ? 25 : i < 15 ? 85 : 170; double a = i * 2.39996; float[] q = CityChecks005.clearSpot(X + (float) Math.cos(a) * r, Z + (float) Math.sin(a) * r, 1, 1); Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, q[0], q[1], i); if (n == null) continue; if (n.distTo(X, Z) > 62) { all.add(n); if (n.distTo(X, Z) < 120) mid.add(n); } else near.add(n); }
        Npc man = one(Temperament.STEADY, "steady", X, Z); man.eq.set(rpg.item.ItemDef.Slot.MAIN, new rpg.item.ItemStack(rpg.item.Items.find("assault_rifle"), 1)); t.frames(60); int had = rx.done.getOrDefault("far_shot", 0), calls = c.enforcement.incidents.size(), shots = 0; Set<Long> stopped = new HashSet<>(), ran = new HashSet<>();
        for (int f = 0; f < 60 * 9; f++) { man.sheathed = false; if (f < 120) { man.eq.get(rpg.item.ItemDef.Slot.MAIN).charges = 9; if (man.cs.reload <= 0 && c.firearms.fire(man, 0, 1.2f)) shots++; } t.frames(1); for (Npc n : all) { if (rx.pace(n) < .1f) stopped.add(n.id); if (n.goal == rpg.ai.Brain.Goal.FLEE || n.goal == rpg.ai.Brain.Goal.HIDE || n.goal == rpg.ai.Brain.Goal.REPORT_CRIME) ran.add(n.id); } }
        int did = rx.done.getOrDefault("far_shot", 0) - had; int m = 0; for (Npc n : mid) if (stopped.contains(n.id)) m++; System.out.printf("    (far) %d rounds, %d heads turned in all of town, %d of my %d stopped (%d of the %d nearer ones), %d ran or rang%n", shots, did, stopped.size(), all.size(), m, mid.size(), ran.size());
        t.need("he let off a string of them (" + shots + ")", shots >= 8); t.need("people a long way off noticed (" + did + ")", did >= 3 && !stopped.isEmpty()); t.need("once each, not once a round", did <= g.npcs.stream().filter(n -> n.loaded).count()); t.need("and nobody out there ran or called it in (" + ran.size() + ")", ran.isEmpty());
        dark.ai.Reactions.trace = false; g.ui.console.core.set("ai_ignore_player", "0"); g.ui.console.invisible = false;
    }
    /** What a grudge weighs: beaten 15, beat you 20, fades after a week, never under 20 while it's open. */
    /** All eleven of them, one after the other, on their own feet: something happens, he walks over, he says it, you say something back. */
    /** Hoodie: the line first, then the people. Every walk in the scene, there and back. */
    private static boolean ground(float ax, float bx, float bz) { float[] m = CityChecks.way(X, Z, ax, 0, bx, bz, .4f, List.of(g.player)); if (m == null) return false; X = m[0]; Z = m[1]; clear(); return true; }
    static void elevenMeets() {
        stage("eleven ways to run into somebody", 14); if (!ground(-5, 7, 0)) return; g.ui.console.core.set("ai_ignore_player", "0"); var R = c.adversaries; var kept = R.save(); var liked = c.relations.save(); var jobs = c.roles.save(); var said = new TreeMap<String, String>(); var seen = new HashSet<String>(); var F = dark.social.Adversaries.Family.values(); int spoke = 0;
        for (var f : F) {
            for (Npc x : cast) if (g.npcs.contains(x)) g.ai.discard(x); cast.clear(); R.load(Map.of()); clear(); g.player.sheathed = true; g.player.hp = g.player.maxHp(); g.player.cs.lastHurt = g.player.cs.lastAttack = -99; if (g.ui.open() != null) g.ui.closeAll(); t.at(X, rpg.world.Ground.at(X, Z), Z, 0);
            Npc n = one(Temperament.ASSERTIVE, "gruff", X + 7, Z), foe = null; float d = switch (f) { case RECOGNITION, ESCALATION -> -.3f; case CONFRONTATION, AMBUSH -> -.65f; case RECONCILIATION -> -.15f; default -> 0; }; if (d < 0) c.relations.nudge(n.id, c.me, d, "robbed by you");
            var r = R.adversary(n.id); double now = g.state.minutes; if (r != null) r.known = f != dark.social.Adversaries.Family.RECOGNITION;
            switch (f) {
                case AMBUSH -> r.encounters = 2;
                case RECONCILIATION -> { r.encounters = 1; for (var x : r.grievances) x.resolved = true; }
                case RETURN -> { R.defeated(n, "a fight"); R.recovered(n); r = R.adversary(n.id); r.defeatedAt = now - 1500; r.recoveredAt = now - 100; r.known = true; }
                case RECRUITMENT -> { c.relations.nudge(n.id, c.me, .5f, "saved their life"); R.saved(n); var h = R.chances.get(n.id); R.chances.put(n.id, new dark.social.Adversaries.Chance(h.npc(), h.family(), now - 800, h.why(), h.what(), h.who())); t.need("saved is worth thirty (" + R.significance(R.adversary(n.id)) + ")", Math.abs(R.significance(R.adversary(n.id)) - 30) < .01); }
                case BETRAYAL -> { R.turned(n); t.need("sold out is worth forty (" + R.significance(R.adversary(n.id)) + ")", Math.abs(R.significance(R.adversary(n.id)) - 40) < .01); }
                case RESCUE -> { R.saved(n); foe = one(Temperament.VOLATILE, "restless", X - 1.5f, Z); g.ai.provoked(foe, g.player); }
                case LEADERSHIP -> { dark.role.Roles.Org o = null; for (var x : c.roles.orgs.values()) if (o == null && x.template.syndicate() && g.actor(x.leader) instanceof Npc && x.members.stream().filter(id -> g.actor(id) instanceof Npc m && m.alive && m.loaded).count() > 2) o = x; if (!t.need("a crew with a boss", o != null)) continue; R.defeated((Npc) g.actor(o.leader), "a fight"); c.roles.succession(o, "in hospital"); if (!t.need("somebody takes over", g.actor(o.leader) instanceof Npc)) continue; g.ai.discard(n); cast.remove(n); n = (Npc) g.actor(o.leader); if (!n.loaded) g.ai.reload(n); n.duty = null; g.teleport(n, X + 7, rpg.world.Ground.at(X + 7, Z), Z); }
                case AFTERMATH -> { Npc w = one(Temperament.STEADY, "steady", X + 30, Z + 30); var o = c.roles.orgs.values().stream().filter(x -> x.template.syndicate()).findFirst().orElse(null); if (!t.need("a crew to be in", o != null)) continue; c.roles.enrol(c.me, o.template, 0, o.id); o.members.add(c.me); R.takeover("the old laundry", o.template, dark.role.Roles.Role.CIVILIAN, List.of(w), List.of(n.id)); t.need("and the two of them have a history now", R.feuds.of(n.id, w.id) != null); }
                default -> {}
            }
            String line = null; Npc who = n; boolean fam = false, backs = false; R.update(0);
            for (int i = 0; i < 60 * 25 && line == null; i++) { t.frames(1); if (f == dark.social.Adversaries.Family.RESCUE) { g.player.hp = Math.max(g.player.hp, g.player.maxHp() * .6f); } fam |= R.current != null && R.current.family == f; if (R.current != null && R.current.family == f && R.current.state == dark.social.Adversaries.State.ACTIVE || R.log.stream().anyMatch(x -> x.contains(" " + f.name().toLowerCase(Locale.ROOT) + ": met: "))) line = R.log.stream().filter(x -> x.contains(": met: ")).reduce((a, b) -> b).map(x -> x.substring(x.indexOf(": met: ") + 7)).orElse(null); }
            System.out.printf(Locale.ROOT, "    (eleven) %s, %s: %s%n", f, who.name, line == null ? "NOTHING, held by " + R.held() + ", " + R.log : "\"" + line + "\""); t.need(f.name().toLowerCase(Locale.ROOT) + " happens", line != null); if (line == null) continue; spoke++; said.put(line, f.name()); System.out.println("    (eleven)   looks " + who.reply + ", " + (who.duty != null && who.duty.run || who.fightTarget != 0 ? "running" : "on foot")); t.need("nobody else looks like that", seen.add(who.reply + "/" + (f == dark.social.Adversaries.Family.AMBUSH || f == dark.social.Adversaries.Family.RESCUE ? f : "")));
            if (f == dark.social.Adversaries.Family.RESCUE) { final Npc e = foe; t.need("he goes for the one on you", who.fightTarget == e.id || who.provokedBy == e.id); g.ai.calm(who); g.ai.calm(foe); }
            else if (f == dark.social.Adversaries.Family.AMBUSH) { t.need("and he swings", who.fightTarget == c.me); g.ai.calm(who); }
            else { var dlg = g.ui.open(); if (t.need("you get to answer", dlg != null && !dlg.choices.isEmpty())) { System.out.println("    (eleven)   answers " + dlg.choices.stream().map(x -> x.label()).toList()); g.ui.choose(0); t.frames(20); } if (f == dark.social.Adversaries.Family.RECRUITMENT) { t.need("he's with you", c.crew.has(who)); if (c.crew.has(who)) c.crew.leave(who, "sent home", null); } }
            for (int i = 0; i < 240 && R.current != null; i++) t.frames(1); var back = R.save(); R.load(back); t.need("saved and back the same", R.save().get("feuds").equals(back.get("feuds")) && R.save().get("chances").equals(back.get("chances")));
        }
        t.need("eleven kinds, eleven different lines (" + said.size() + " of " + F.length + ")", spoke == F.length && said.size() == F.length);
        // and two who've never met you
        for (Npc x : cast) if (g.npcs.contains(x)) g.ai.discard(x); cast.clear(); R.load(Map.of()); R.feuds.eager = true; t.at(X, rpg.world.Ground.at(X, Z), Z + 6, 0); Quarrels.trace = true; g.ui.console.core.set("ai_ignore_player", "1");
        Npc a = one(Temperament.ASSERTIVE, "gruff", X - 5, Z), b = one(Temperament.DEFIANT, "restless", X + 5, Z); c.relations.nudge(a.id, b.id, -.35f, "robbed on the way home"); var q = R.feuds.of(a.id, b.id); t.need("he remembers who robbed him", q != null);
        for (int i = 0; i < 60 * 40 && q != null && q.times == 0; i++) t.frames(1); t.need("he goes over and says so", q != null && q.times == 1 && R.feuds.had.containsKey(dark.social.Adversaries.Family.RECOGNITION)); for (int i = 0; i < 60 * 40 && R.feuds.now != null; i++) t.frames(1); t.need("and it ends", R.feuds.now == null); R.feuds.eager = false;
        // ran for it
        for (Npc x : cast) if (g.npcs.contains(x)) g.ai.discard(x); cast.clear(); R.load(Map.of()); Npc z = one(Temperament.TIMID, "nervous", X + 34, Z); c.relations.nudge(z.id, c.me, -.2f, "assault"); z.cs.lastAttacker = c.me; z.cs.lastHurt = g.time; float was = R.significance(R.adversary(z.id)); g.ai.scare(z, g.player); for (int i = 0; i < 180; i++) { if (z.goal == rpg.ai.Brain.Goal.FLEE) z.cs.lastHurt = g.time; t.frames(1); } float is = R.adversary(z.id).weight; t.need(String.format(Locale.ROOT, "got away is worth ten (%.0f, from %.0f)", is, was), Math.abs(is - was - 10) < .01);
        R.load(kept); c.relations.load(liked); c.roles.load(jobs);
    }
    /** The two worth watching: the one you got off the pavement gets somebody off you, and your own guy who's had enough of you. Then two strangers, for free. */
    static void rivalFilm() {
        stage("somebody you know", 15); if (!ground(-5, 7, 1)) return; g.ui.console.core.set("ai_ignore_player", "0"); var R = c.adversaries; var kept = R.save(); var liked = c.relations.save(); var F = dark.social.Adversaries.Family.RESCUE; CityChecksUi.dress();
        R.load(Map.of()); g.player.sheathed = true; t.at(X, rpg.world.Ground.at(X, Z), Z, 0); Npc pal = one(Temperament.PROTECTIVE, "gruff", X + 7, Z + 1), bad = one(Temperament.VOLATILE, "restless", X - 2.2f, Z); R.saved(pal); g.controller.snapTo((float) Math.atan2(X - bad.x, 0)); t.frames(20);
        if (FILM) CityChecksReel.film("rescue", AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(g.player, bad), List.of(pal)); g.ai.provoked(bad, g.player); boolean came = false; for (int i = 0; i < 60 * 25; i++) { t.frames(1); g.player.hp = Math.max(g.player.hp, g.player.maxHp() * .6f); came |= R.current != null && R.current.family == F; if (!bad.alive || c.recovery.isDowned(bad) || came && R.current == null) break; }
        t.frames(150); if (FILM) t.cut(); t.need("he came and got him off you", came); System.out.println("    (rivals) rescue: " + R.log);
        for (Npc x : cast) if (g.npcs.contains(x)) g.ai.discard(x); cast.clear(); clear(); R.load(Map.of()); g.player.hp = g.player.maxHp(); g.player.cs.lastHurt = -99; t.at(X, rpg.world.Ground.at(X, Z), Z, 0); Npc own = one(Temperament.ASSERTIVE, "gruff", X + 7, Z); g.controller.snapTo((float) Math.atan2(X - own.x, 0)); R.turned(own); t.frames(20);
        if (FILM) CityChecksReel.film("betrayal", AstrattoCam.Size.MEDIUM, AstrattoCam.Angle.THREE_QUARTER, List.of(own, g.player), List.of()); for (int i = 0; i < 60 * 20 && g.ui.open() == null; i++) t.frames(1); boolean said = t.need("he says it to your face", g.ui.open() != null); t.frames(300); if (said && g.ui.open() != null) g.ui.choose(1); t.frames(240); if (FILM) t.cut(); System.out.println("    (rivals) betrayal: " + R.log);
        for (Npc x : cast) if (g.npcs.contains(x)) g.ai.discard(x); cast.clear(); clear(); R.load(Map.of()); g.ui.console.core.set("ai_ignore_player", "1"); t.at(X, rpg.world.Ground.at(X, Z + 9), Z + 9, 0); R.feuds.eager = true; Quarrels.trace = true; Npc a = one(Temperament.ASSERTIVE, "gruff", X - 5, Z), b = one(Temperament.DEFIANT, "restless", X + 4, Z); c.relations.nudge(a.id, b.id, -.7f, "robbed on the way home"); var q = R.feuds.of(a.id, b.id);
        if (t.need("he holds it against him", q != null)) { q.times = 2; if (FILM) CityChecksReel.film("feud", AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(a, b), List.of()); for (int i = 0; i < 60 * 40 && (q.met < 0 || R.feuds.now != null); i++) t.frames(1); t.frames(120); if (FILM) t.cut(); t.need("he went and said it", q.met >= 0); }
        R.feuds.eager = false; R.load(kept); c.relations.load(liked);
    }
    static void grudgeWeight() {
        t.section("what a grudge weighs"); var R = c.adversaries; var kept = R.save(); double then = g.state.minutes; Npc n = CityChecksEvents.broke(); R.load(Map.of()); R.defeated(n, "a fight"); var r = R.adversary(n.id); for (var gr : r.grievances) gr.resolved = true;
        t.need("beaten once: " + R.significance(r), Math.abs(R.significance(r) - 15) < .01); R.won(n.id); t.need("beat you after: " + R.significance(r), Math.abs(R.significance(r) - 35) < .01); R.load(R.save()); r = R.adversary(n.id); t.need("through a load: " + R.significance(r), Math.abs(R.significance(r) - 35) < .01);
        g.state.minutes = then + 6.9 * 1440; t.need("a week on, same", Math.abs(R.significance(r) - 35) < .01); g.state.minutes = then + 12 * 1440; t.need("five days past that, ten off: " + R.significance(r), Math.abs(R.significance(r) - 25) < .05); g.state.minutes = then + 40 * 1440; t.need("gone after a month", R.significance(r) == 0);
        R.grievance(n.id, "threatened at gunpoint", -.3f); t.need("open grudge, never under twenty: " + R.significance(r), R.significance(r) == 20); g.state.minutes = then; R.load(kept);
    }
    /** Stood still, running, on a knee, and holding the trigger down. The numbers, then the view coming back after the kick. */
    static void steadyHands() {
        stage("how a gun handles", 14); CityChecksUi.dress(); g.reviewCam = null; g.ui.console.core.set("ai_disabled", "1"); var fa = c.firearms; var pc = g.controller; var l = c.loadout; var gun = l.bought(rpg.item.Items.find("smg")); l.draw(gun); g.player.sheathed = false; if (!way(0, 0, 0, -5, .35f)) return; g.teleport(g.player, X, rpg.world.Ground.at(X, Z), Z); pc.snapTo(0); hold(true, 60);
        float still = fa.cone(), z0 = g.player.z, x0 = g.player.x; pc.in.forward = 1; pc.in.sprint = false; hold(true, 60); t.need(String.format(Locale.ROOT, "he walked and didn't bump anything (%.2f m on, %.2f m sideways)", z0 - g.player.z, Math.abs(g.player.x - x0)), z0 - g.player.z > .8f && Math.abs(g.player.x - x0) < .3f); float moving = fa.cone(); double pace = Math.hypot(g.player.vx, g.player.vz); pc.in.forward = 0; hold(true, 60); pc.in.sneak = true; hold(true, 60); float knee = fa.cone(); pc.in.sneak = false; hold(true, 60);
        t.need(String.format(Locale.ROOT, "walking's worse than standing (%.4f, %.4f at %.1f m/s), a knee's better (%.4f)", still, moving, pace, knee), pace > 1 && moving > still * 1.15f && knee < still * .9f);
        gun.charges = dark.item.Guns.magazine(gun); float pitch = pc.camPitch, worst = 0, top = pitch; int fired = 0; for (int f = 0; f < 60; f++) { g.player.cs.aim = 1; if (fa.fire(g.player, pc.aimYaw, pc.aimPitch)) fired++; hold(true, 1); worst = Math.max(worst, fa.cone()); top = Math.max(top, pc.camPitch); }
        hold(true, 90); t.need(String.format(Locale.ROOT, "%d rounds held down open it up (%.4f to %.4f) and it settles (%.4f)", fired, still, worst, fa.cone()), fired >= 8 && worst > still * 1.5f && worst < still * 2.5f && Math.abs(fa.cone() - still) < still * .05f);
        float left = (pc.camPitch - pitch) / Math.max(.0001f, top - pitch); t.need(String.format(Locale.ROOT, "the view comes most of the way back (%.0f%% of the climb left)", left * 100), top > pitch + .01f && left < .6f); hold(false, 1); g.ui.console.core.set("ai_disabled", "0");
    }
    private static void hold(boolean aim, int frames) { for (int f = 0; f < frames; f++) { g.controller.in.offDown = aim; c.klasp.aimHeld = aim; t.frames(1); } }
    /** A shot in the air outside the restaurant, twelve people on the pavement. Same noise, and they don't all have the same idea. */
    static void scatter() {
        stage("a shot outside the restaurant", 14); g.ui.console.core.set("ai_ignore_player", "1"); g.ui.console.invisible = true; var p = dark.world.DevCity.place("restaurant"); var fl = c.life.flight; float[] door = null;
        for (float[] o : c.smart.exits.street(p)) door = o; t.need("there's a door on the street", door != null); float mx = door[0] + door[2] * 13, mz = door[1] + door[3] * 13; float[] at = CityChecks005.clearSpot(mx, mz, 2, 2); List<Npc> street = new ArrayList<>();
        for (int i = 0; i < 12; i++) { double a = i * Math.PI / 6; float d = 7 + i % 3 * 4; float[] q = CityChecks005.clearSpot(at[0] + (float) Math.cos(a) * d, at[1] + (float) Math.sin(a) * d, 1, 1); Npc n = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, q[0], q[1], i); if (n != null) street.add(n); }
        Npc man = dark.ai.People.make(g, dark.ai.People.Kind.CIVILIAN, at[0], at[1], 0); var gun = c.loadout.bought(rpg.item.Items.find("pistol")); man.eq.set(gun.def.slot, gun); man.sheathed = false; t.frames(90); int[] was = fl.drawn.clone(); Set<Long> down = new HashSet<>(), in = new HashSet<>(), quiet = new HashSet<>(); float ducked = 0;
        if (FILM) CityChecksReel.film("scatter", AstrattoCam.Size.WIDE, AstrattoCam.Angle.THREE_QUARTER, List.of(man), new ArrayList<rpg.actor.Actor>(street)); t.frames(60); t.need("it goes off", c.firearms.fire(man, 0, 1.3f)); 
        for (int f = 0; f < 60 * 24; f++) { t.frames(1); if (f == 90) { man.sheathed = true; } for (Npc n : street) { var w = fl.of(n); if (w == null) continue; if (w.way == dark.ai.Flight.Way.COWER) { down.add(n.id); ducked = Math.max(ducked, n.ducked); } if (w.way == dark.ai.Flight.Way.INSIDE && dark.world.DevCity.placeAt(n.x, n.z) instanceof dark.world.DevCity.Place q && q.inside(n.x, n.z)) in.add(n.id); }
            if (f % 240 == 60) for (Npc n : street) { var w = fl.of(n); System.out.printf(Locale.ROOT, "    (scatter) %2d s %-10s %-10s %-7s %4.1f m, fear %.2f: %s%n", f / 60, n.name.split(" ")[0], dark.social.Temperament.of(n), w == null ? "-" : w.way, n.distTo(man), c.life.motives.fear(n), n.lastOutcome); } }
        if (FILM) t.cut(); int[] w = fl.drawn; int[] d = {w[0] - was[0], w[1] - was[1], w[2] - was[2], w[3] - was[3]}; int kinds = 0; for (int v : d) if (v > 0) kinds++; System.out.printf("    (scatter) ran %d, hid %d, went down %d, got indoors %d%n", d[0], d[1], d[2], d[3]);
        t.need("at least three different ideas (" + kinds + ")", kinds >= 3); t.need("somebody's down with their head covered (" + down.size() + ", " + ducked + ")", !down.isEmpty() && ducked > .8f); t.need("everybody who went for the door is through it (" + in.size() + " of " + d[3] + ")", in.size() >= d[3] && d[3] > 0);
        g.ui.console.core.set("ai_ignore_player", "0"); g.ui.console.invisible = false;
    }
    /** The player at one of each. Same lock, same hands as the burglar. */
    static void lockHands() {
        stage("the player's hands on a lock", 14); CityChecksUi.dress(); c.tools.give(g.player, dark.tools.Tools.Tool.LOCKPICK); g.ui.console.core.set("ai_disabled", "1"); g.ui.console.invisible = false;
        for (var size : rpg.objects.StorageBox.Size.values()) {
            var b = c.storage.all().stream().filter(x -> x.home.startsWith("home_") && x.owner != 0 && x.size == size && x.body.exists()).findFirst().orElse(null); if (b == null) { System.out.println("    (lock) no " + size + " in town"); continue; }
            b.locked = true; float[] l = c.storage.lockAt(b); float[] st = b.body.front(); g.teleport(g.player, b.x + st[0] * .84f, b.body.floor, b.z + st[1] * .84f); g.player.yaw = (float) Math.atan2(l[3] - b.x, l[4] - b.z); g.controller.snapTo(g.player.yaw); t.frames(30);
            if (FILM) CityChecksReel.film("hands" + size.name().toLowerCase(Locale.ROOT), AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(g.player), List.of()); var go = g.lockpicking.begin(g.player, b); float gap = 9;
            for (int f = 0; f < 60 * 4; f++) { g.lockpicking.tick(go, 1 / 60f, go.spot() + 90); t.frames(1); float[] p = g.player.posePts; if (f > 60 && p != null) for (int w : new int[]{5, 8}) gap = Math.min(gap, (float) Math.sqrt(Math.pow(p[w * 3] - l[0], 2) + Math.pow(p[w * 3 + 1] - l[1], 2) + Math.pow(p[w * 3 + 2] - l[2], 2))); }
            t.need(size + ": his feet are on the floor, not on the lid", Math.abs(g.player.y - b.body.floor) < .1); t.need(String.format(Locale.ROOT, "%s: the player's hands are on the lock (wrist %.2f m off it)", size, gap), gap < .35f); { float[] p = g.player.posePts; if (p != null) System.out.printf(Locale.ROOT, "    (lock) lock %.2f %.2f %.2f, wrists %.2f %.2f %.2f and %.2f %.2f %.2f, he's at %.2f %.2f %.2f, box floor %.2f, use %s%n", l[0], l[1], l[2], p[15], p[16], p[17], p[24], p[25], p[26], g.player.x, g.player.y, g.player.z, (float) b.body.floor, g.player.use);
                float ox = l[3] - l[0], oz = l[4] - l[2]; g.reviewCam = new float[]{l[0] + ox - oz * 2.2f, l[1] + .7f, l[2] + oz + ox * 2.2f, l[0] + ox * .5f, l[1] + .25f, l[2] + oz * .5f}; g.lockpicking.tick(go, 1 / 60f, go.spot() + 90); t.frames(2); t.shot("lock-" + size.name().toLowerCase(Locale.ROOT)); g.reviewCam = null; }
            { float[] p = g.player.posePts, o = b.body.front(); float clear = p == null ? -9 : (p[0] - b.x) * o[0] + (p[2] - b.z) * o[1], lid = switch (size) { case FOOTLOCKER -> .5f; case TRUNK -> .6f; default -> -9; };   // how far his head's out in front of the middle of the box
                t.need(String.format(Locale.ROOT, "%s: his face isn't on the lid (%.2f m out, head %.2f up)", size, clear, p == null ? 0 : p[1] - b.body.floor), lid < 0 || clear > .5f || p[1] - b.body.floor > lid + .45f); }
            g.lockpicking.abandon(go); t.frames(40); if (FILM) t.cut(); t.need(size + ": and off it again", g.player.tending == 0);
        }
        g.ui.console.core.set("ai_disabled", "0");
    }
    /** Money on the floor, a box nobody's looked in yet and a mugger's debts: all of it's still there after a load. */
    static void lifeSave() {
        stage("what a save remembers", 14); var own = c.life.belongings; var lost = c.life.lost; own.load(null); lost.settle(); Npc o = tenant(null, true); if (!t.need("somebody with a home", o != null)) return; var b = c.storage.of(o);
        c.money.openResident(o.id, o.name); c.ledger.transfer("ext:households", dark.econ.Money.pocket(o.id), 60, "their own cash", c.ledger.newEvent()); g.teleport(o, X, DevCity.FLOOR, Z); t.frames(5); var l = lost.drop(o, "check"); if (!t.need("notes on the floor", l != null)) return;
        Npc m = g.npcs.stream().filter(n -> n != o && n.alive && n.loaded && !n.watch() && c.storage.of(n) != null && c.storage.of(n) != b).findFirst().orElse(null); if (!t.need("a thief", m != null)) return; var ring = new rpg.item.ItemStack(rpg.item.Items.find("gold_ring"), 1); own.gone(b, m, ring, 0);
        c.events.stickup.owed.computeIfAbsent(m.id, k -> new java.util.LinkedHashMap<>()).put(o.id, 25L); long pocket = c.money.pocketOf(o.id), amount = l.amount; var file = java.nio.file.Path.of("build", "life-save.json");
        t.need("saved", new rpg.SaveSystem(g).save(file)); own.load(null); c.events.stickup.load(null); t.need("loaded", new rpg.SaveSystem(g).load(file)); t.frames(3);
        t.need("the money's still on the floor, same owner, same amount", lost.lying.stream().anyMatch(x -> x.owner.id == o.id && x.amount == amount) && c.money.pocketOf(o.id) == pocket);
        t.need("the burglary's still waiting to be found", own.loss(b.home) != null && own.loss(b.home).thief == m.id); t.need("he still owes", c.events.stickup.owed.getOrDefault(m.id, Map.of()).getOrDefault(o.id, 0L) == 25);
        t.need("the books balance", c.ledger.reconcile() == null);
    }
    /** Nobody staged, nobody told. Weeks go by, and somebody counts. BREAK_WEEKS. */
    static void breakWeek() {
        t.section("Life: how often anybody gets burgled"); CityChecksEvents.bind(); CityChecks004.fresh(); int weeks = Integer.parseInt(System.getenv().getOrDefault("BREAK_WEEKS", "4")); var h = c.events.housebreak; var own = c.life.belongings; own.load(null); boolean was = c.events.enabled; c.events.enabled = true; int most = 0, all = 0;
        for (int w = 0; w < weeks; w++) { int b0 = h.broke, t0 = h.tried, s0 = h.sold, u0 = own.bought; c.elapsed.run(7 * 1440); int k = h.broke - b0; most = Math.max(most, k); all += k; System.out.printf(Locale.ROOT, "    (week) %d: %d tried, %d broken into, %d sold on, %d things bought by residents%n", w + 1, h.tried - t0, k, h.sold - s0, own.bought - u0); }
        c.events.enabled = was; long skint = g.npcs.stream().filter(n -> n.alive && c.events.stickup.means(n) < 12).count(), pros = g.npcs.stream().filter(n -> n.alive && h.trade(n)).count(); System.out.printf(Locale.ROOT, "    (week) %.1f a week over %d weeks, %d people skint, %d in the trade%n", all / (double) weeks, weeks, skint, pros);
        t.need("it happens (" + all + ")", all > 0); t.need("and it isn't a wave (" + most + " in the worst week)", most <= 5);
    }

    /** A few notes on the pavement: a decent one behind them, then a skint one with the owner watching, then with nobody looking. */
    static void lostCash() {
        dark.ai.LostProperty.trace = true; var lost = c.life.lost; String[] name = {"returns", "caught", "pockets"};
        for (int go = 0; go < 3; go++) {
            stage("money on the ground: " + name[go], 13); if (!way(-5, 0, go == 2 ? 24 : 14, 0, .35f)) return; lost.forget(); Npc o = null, f = null; dark.ai.LostProperty.Lost l = null; long had = 0, his = 0;
            // some never notice, some surprise you. New two till one of them does what this one's about
            for (int k = 0; k < 10 && (l == null || l.finder == null || l.honest != (go == 0)); k++) {
                alone(); if (l != null && l.end == null) lost.settle(); o = one(Temperament.STEADY, "practical", X, Z); f = go == 0 ? one(Temperament.MEDIATOR, "cheerful", X - 4.5f, Z) : one(Temperament.DEFIANT, "restless", X - 4.5f, Z);
                for (Npc n : List.of(o, f)) c.money.openResident(n.id, n.name); c.ledger.transfer("ext:households", dark.econ.Money.pocket(o.id), 60, "their own cash", c.ledger.newEvent()); if (go > 0) { skint(f); f.hunger = 0; } f.routine.postX = f.postX = X + 14;   // skint, but he's had his lunch. And he's walking this way
                had = c.money.pocketOf(o.id); his = c.money.pocketOf(f.id); o.yaw = o.wantYaw = (float) Math.PI * (go == 1 ? .5f : -.5f); t.frames(5); l = lost.drop(o, "check"); if (!t.need("notes on the floor", l != null)) return;
                float away = go == 2 ? 24 : go == 0 ? 11 : 3; o.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, X + away, Z, go == 1 ? (float) Math.PI * .5f : Float.NaN, false, g.time + (go == 2 ? 14 : go == 1 ? 2.5 : 5), "walking on"); o.nextThink = 0;
                System.out.printf(Locale.ROOT, "    (lost) %s is %s, %s, free %b, %.1f m off%n", f.name, f.goal, f.lastOutcome, c.life.quarrels.free(f), f.distTo(o));
                for (int i = 0; i < 60 * 6 && l.finder == null; i++) { f.yaw = f.wantYaw = (float) Math.atan2(f.x - l.item.x, f.z - l.item.z); t.frames(1); }
            }
            if (!t.need(name[go] + ": somebody saw it", l.finder == f && l.honest == (go == 0))) continue;
            if (FILM) CityChecksReel.film("cash" + name[go], AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(f), List.of(o));
            for (int i = 0; i < 60 * 60 && l.end == null; i++) { t.frames(1); listen(); } t.frames(180); if (FILM) t.cut();
            System.out.printf(Locale.ROOT, "    (lost) %s: %s, $%d; owner $%d -> $%d, finder $%d -> $%d%n", name[go], l.end, l.amount, had, c.money.pocketOf(o.id), his, c.money.pocketOf(f.id));
            t.need(name[go] + ": no money's gone missing", c.money.pocketOf(o.id) + c.money.pocketOf(f.id) == had + his);
            switch (go) {
                case 0 -> { t.need("they got it back", l.end == dark.ai.LostProperty.End.GIVEN_BACK && c.money.pocketOf(o.id) == had); t.need("and they're grateful", c.relations.of(o.id, f.id) >= .2f); }
                case 1 -> { t.need("the owner saw and had it out with them (" + (l.row == null ? 0 : l.row.turns) + " turns, " + (l.row == null ? "-" : l.row.end) + ")", l.row != null && l.row.turns > 1 && l.end == dark.ai.LostProperty.End.CAUGHT); t.need("and thinks less of them", c.relations.of(o.id, f.id) < -.1f); }
                default -> t.need("kept it", c.money.pocketOf(f.id) == his + l.amount);
            }
        }
    }

    static void rowFight() {
        stage("a bump turns into a fistfight", 13);
        // two hotheads make up now and then, that's people. New pair, new bump, till one of them really goes off. Nobody's told to
        Npc a = null, b = null; Quarrels.Row r = null; int b0 = c.life.quarrels.blows; float ra = 0, rb = 0; var ends = new ArrayList<String>();
        for (int go = 0; go < 5 && c.life.quarrels.blows == b0; go++) {
            // one bump per pair: they said sorry and meant it, so it's somebody else's turn
            r = null; int pairs = 0; for (; pairs < 14 && r == null; pairs++) { alone(); a = one(Temperament.VOLATILE, "restless", X - 2, Z); b = one(Temperament.UNYIELDING, "gruff", X + 2, Z); t.frames(10); ra = c.relations.of(a.id, b.id); rb = c.relations.of(b.id, a.id); r = collide(a, b, 4); }
            if (!t.need("walking into each other starts it (pair " + pairs + ")", r != null)) return; street();
            show("row" + go, r, 75, FILM); ends.add(String.valueOf(r.end));
        }
        System.out.println("    (row) how they went: " + ends);
        t.need("it came to blows", c.life.quarrels.blows > b0); t.need("it ended (" + r.end + ")", r.step == Quarrels.Step.OVER); t.need("both alive", a.alive && b.alive);
        t.need("people came to watch (" + most + ")", most >= 2);
        t.need("they think less of each other", c.relations.of(a.id, b.id) < ra && c.relations.of(b.id, a.id) < rb);
        t.need("and it's stopped", a.fightTarget != b.id && b.fightTarget != a.id);
        // tomorrow's problem: same two, same pavement
        if (g.law.inCustody(a) || g.law.inCustody(b)) { System.out.println("    (row) one of them got arrested for it. No rematch"); return; }
        for (Npc n : List.copyOf(cast)) if (n != a && n != b) { cast.remove(n); g.ai.discard(n); }
        c.life.quarrels.forget(); a.hp = a.maxHp(); b.hp = b.maxHp(); a.duty = b.duty = null; a.fearOf = b.fearOf = 0; c.life.motives.forget(); g.teleport(a, X - 1.2f, DevCity.FLOOR, Z); g.teleport(b, X + 1.2f, DevCity.FLOOR, Z);
        // a grudge is likely, not certain: they pass each other a few times, like they would
        Quarrels.Row again = null; for (int go = 0; go < 5 && again == null; go++) { c.life.quarrels.forget(); a.duty = b.duty = null; g.teleport(a, X - 1.2f, DevCity.FLOOR, Z); g.teleport(b, X + 1.2f, DevCity.FLOOR, Z);
            for (int f = 0; f < 60 * 5 && again == null; f++) { a.wantYaw = (float) Math.atan2(a.x - b.x, a.z - b.z); b.wantYaw = (float) Math.atan2(b.x - a.x, b.z - a.z); t.frames(1); listen(); again = c.life.quarrels.of(a); if (again != null && !(again.a == b || again.b == b)) again = null; } }
        t.need("next time they don't need a bump (" + (again == null ? "nothing" : again.why) + ")", again != null && again.why == Quarrels.Why.BLOOD);
    }
    static void rowCools() {
        stage("two mild people get over it", 13);
        Npc a = one(Temperament.ASSERTIVE, "cheerful", X - 2, Z), b = one(Temperament.PATIENT, "easygoing", X + 2, Z); int b0 = c.life.quarrels.blows, done = 0;
        for (int i = 0; i < 3; i++) { c.life.quarrels.forget(); a.duty = b.duty = null; g.teleport(a, X - .7f, DevCity.FLOOR, Z); g.teleport(b, X + .7f, DevCity.FLOOR, Z); t.frames(20); var r = c.life.quarrels.start(a, b, Quarrels.Why.TALK); show("cools" + i, r, 45, FILM && i == 0); if (r.step == Quarrels.Step.OVER) done++; }
        t.need("all three finished (" + done + ")", done == 3); t.need("and nobody got hit", c.life.quarrels.blows == b0);
    }
    static void rowPolice() {
        stage("a cop walks past", 13); if (!way(0, 17, 0, -14, .35f)) return;
        Npc a = one(Temperament.VOLATILE, "restless", X - .7f, Z), b = one(Temperament.UNYIELDING, "gruff", X + .7f, Z); t.frames(20);
        var r = c.life.quarrels.start(a, b, Quarrels.Why.BUMP); for (int f = 0; f < 60 * 45 && r.step == Quarrels.Step.WORDS; f++) { t.frames(1); listen(); }
        if (!t.need("it came to blows", r.step == Quarrels.Step.BLOWS)) return;
        Npc cop = People.make(g, People.Kind.POLICE, X, Z + 17, 0); cast.add(cop); cop.yaw = cop.wantYaw = (float) Math.atan2(0, 9);   // he's on his way down the street, he walks into it
        cop.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, X, Z - 14, Float.NaN, false, g.time + 40, "on his round"); cop.duty.within = 1; cop.nextThink = 0;
        show("cop", r, 25, FILM, cop); System.out.println("    (cop) " + cop.name + ": " + cop.goal + ", " + cop.lastOutcome + "; cases " + c.enforcement.incidents.values().stream().filter(i -> i.truth() == a.id || i.truth() == b.id).map(i -> i.kind + (i.discovered ? " known" : " unknown")).toList());
        t.need("the badge is what broke it up (" + r.end + ")", r.end == Quarrels.End.POLICE); t.need("the police know about it", c.enforcement.incidents.values().stream().anyMatch(i -> (i.truth() == a.id || i.truth() == b.id) && i.discovered));
    }
    /** Somebody with something to report and the only cop is a foot away, on the other side of her bedroom wall. */
    static void wallReport() {
        stage("a cop on the wrong side of the wall", 14); Npc o = tenant(null, true), law = g.ai.officerFor(DevCity.CITY); if (!t.need("a house, somebody in it and a cop", o != null && law != null)) return; var b = c.storage.of(o); var p = DevCity.place(b.home); watch(b); vacate(b, o);
        float[] in = null, out = null; for (float x = b.x - 7; x <= b.x + 7 && in == null; x += .5f) for (float z = b.z - 7; z <= b.z + 7 && in == null; z += .5f) { if (!p.inside(x, z) || !g.vox.navigation.validPoint(x, b.body.floor, z, d -> true)) continue;
            for (int k = 0; k < 16 && in == null; k++) { float u = x + 1.9f * (float) Math.cos(k * Math.PI / 8), w = z + 1.9f * (float) Math.sin(k * Math.PI / 8); if (!p.inside(u, w) && g.vox.navigation.validPoint(u, DevCity.FLOOR, w, d -> true) && !g.vox.sight(x, b.body.floor + 1.6f, z, u, DevCity.FLOOR + 1.6f, w)) { in = new float[]{x, z}; out = new float[]{u, w}; } } }
        if (!t.need("a wall to stand either side of", in != null)) return; Npc thief = one(Temperament.DEFIANT, "restless", X, Z); o.memories.removeIf(rpg.ai.Memory::pendingReport); o.duty = null; g.ai.calm(o);
        g.teleport(o, in[0], b.body.floor, in[1]); g.law.witnessedBy(o, thief, "THEFT", 0, 20); var m = o.memories.stream().filter(rpg.ai.Memory::pendingReport).findFirst().orElse(null); if (!t.need("they've got something to report", m != null)) return;
        o.nextThink = 0; long no = g.law.rejectedReports; double t0 = g.time, up = -1; while (!m.reported && g.time - t0 < 30) { law.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, out[0], out[1], 0, false, g.time + 5, "on the pavement"); if (law.distTo(out[0], out[1]) > .4f) g.teleport(law, out[0], DevCity.FLOOR, out[1]); if (o.distTo(in[0], in[1]) > .3f) g.teleport(o, in[0], b.body.floor, in[1]); t.frames(1); listen(); if (up < 0 && o.phoneUp > .5f) up = g.time - t0; }
        System.out.printf(Locale.ROOT, "    (wall) %s and %s %.1f m apart, %d refusals, phone up at %.1f, told after %.1f, %s%n", o.name, law.name, o.distTo(law), g.law.rejectedReports - no, up, g.time - t0, o.lastOutcome);
        t.need("they don't stand there telling the bricks", g.law.rejectedReports - no < 5); t.need("they ring it in, phone to the ear", m.reported && up > 0); law.duty = null;
    }
    /** What a cop's allowed: a stick on somebody fighting the cuffs, yes. On somebody who's done, no. It asks the law about the hit, nobody actually swings. */
    static void copForce() {
        stage("what a cop's allowed to do with a stick", 13); String[] name = {"fighting it", "gave up", "flat on the floor", "running", "a shot at a runner", "nobody we want"};
        for (int go = 0; go < name.length; go++) {
            alone(); clear(); Npc s = one(Temperament.UNYIELDING, "gruff", X, Z), cop = People.make(g, People.Kind.POLICE, X, Z + 1.1f, 0); cast.add(cop); t.frames(5); g.ai.calm(s); g.ai.calm(cop); cop.gunShotAt = -99;
            if (go < 5) { var k = c.apprehension.forCheck(s, cop); k.step = go == 1 ? dark.law.Apprehension.Step.SURRENDER : go >= 3 ? dark.law.Apprehension.Step.FLEE : dark.law.Apprehension.Step.FIGHT; k.stepAt = g.time - 2; }
            if (go == 2) { s.cs.lastAttacker = cop.id; c.consciousness.knockOut(s, cop, .6f, 0, 1); for (int f = 0; f < 60 * 4 && !(s.wentDown && g.time - s.reactSince > 1.1); f++) { t.frames(1); g.ai.calm(cop); } var k = c.apprehension.forCheck(s, cop); k.step = dark.law.Apprehension.Step.FIGHT; if (!t.need("he's on the floor", s.wentDown)) continue; }
            // no price on his head in this one. priceOnHead does it with
            for (var m : g.law.all().values()) m.remove(s.id); cop.provokedBy = 0;
            if (go == 4) cop.gunShotAt = g.time; long n0 = c.enforcement.incidents.values().stream().filter(i -> i.truth() == cop.id).count();
            boolean bad = g.law.unlawful(cop, s); g.law.onHit(cop, s, g.state.newRequestId()); long n1 = c.enforcement.incidents.values().stream().filter(i -> i.truth() == cop.id).count(); boolean job = go == 0 || go == 3;
            if (bad == job || n1 > n0 == job) System.out.printf(Locale.ROOT, "    (force) %s: unlawful %b, on the books %d, lethal %b, provoked %b, down %b, crimes %s%n", name[go], bad, n1 - n0, c.policeArms.lethal(s), cop.provokedBy(s.id, g.time), s.wentDown, c.enforcement.incidents.values().stream().filter(i -> i.truth() == cop.id).map(i -> i.kind).toList());
            t.need(name[go] + ": " + (job ? "that's the job" : "that's a crime, badge or not"), bad != job && (n1 > n0) != job); c.apprehension.cases.remove(s.id);
        }
    }
    private static long booked(long who, String... kinds) { return c.enforcement.incidents.values().stream().filter(i -> i.truth() == who && List.of(kinds).contains(i.kind)).count(); }
    /** Five grand on him and every copper in town knows it. They still don't get to shoot him for having a face. */
    static void priceOnHead() {
        stage("a price on his head", 13); String[] name = {"running, stick", "running, a bullet", "gun in his hand, a bullet", "just fired and dropped it, a bullet", "knife in his hand, a bullet", "knife in somebody, a bullet"};
        for (int go = 0; go < name.length; go++) {
            alone(); clear(); Npc s = one(Temperament.UNYIELDING, "gruff", X, Z), v = one(Temperament.TIMID, "nervous", X + 1.1f, Z), cop = People.make(g, People.Kind.POLICE, X, Z + 6, 0); cast.add(cop); t.frames(5); for (Npc n : List.of(s, v, cop)) g.ai.calm(n);
            g.law.all().computeIfAbsent(cop.homeJurisdiction, q -> new HashMap<>()).put(s.id, 5000); var k = c.apprehension.forCheck(s, cop); k.step = dark.law.Apprehension.Step.FLEE; k.stepAt = g.time - 2;
            if (go == 2 || go >= 4) { var d = rpg.item.Items.find(go == 2 ? "pistol" : "knife"); if (!t.need(name[go] + ": something to hold", d != null)) continue; s.eq.set(rpg.item.ItemDef.Slot.MAIN, new rpg.item.ItemStack(d, 1, s.id, false, 0)); s.sheathed = false; }
            if (go == 3) c.policeArms.fired(s); if (go == 5) { g.law.swung(s, v); s.cs.lastAttack = g.time; }
            cop.provokedBy = 0; cop.gunShotAt = go == 0 ? -99 : g.time; long n0 = booked(cop.id, "ARMED_ASSAULT", "ASSAULT", "DISORDERLY"); boolean bad = g.law.unlawful(cop, s); g.law.onHit(cop, s, g.state.newRequestId()); long n1 = booked(cop.id, "ARMED_ASSAULT", "ASSAULT", "DISORDERLY"); boolean job = go != 1 && go != 4;
            t.need(name[go] + ": " + (job ? "that's the job" : "that's a crime, badge or not"), bad != job && (n1 > n0) != job); c.apprehension.cases.remove(s.id); for (var m : g.law.all().values()) m.remove(s.id);
        }
    }
    /** The real thing. He nicks something in front of a copper with a price already on him, and he legs it. */
    static void priceChase() {
        stage("a price on his head, and he runs", 13); boolean legged = false; for (int go = 0; go < 14 && !legged; go++) legged = chase(go); t.need("one of them ran for it", legged);
    }
    /** Some of them just put their hands up. Good for them, next one. True once somebody's run. */
    private static Npc runner() {   // whoever's most likely to leg it
        Npc best = null; float most = -9; var l = new ArrayList<Npc>(); for (int i = 0; i < 12; i++) { Npc n = People.make(g, People.Kind.CIVILIAN, X, Z, 0); l.add(n); var w = dark.social.Ways.of(n); float k = w.run() - w.give() - w.stand(); if (k > most) { most = k; best = n; } }
        for (Npc n : l) if (n != best) g.ai.discard(n); cast.add(best); return best;
    }
    private static boolean chase(int go) {
        alone(); clear(); Npc s = runner(), v = one(Temperament.TIMID, "nervous", X + 1.5f, Z + 1), cop = People.make(g, People.Kind.POLICE, X - 12, Z, 0); cast.add(cop); cop.duty = null;
        for (Npc n : List.of(s, v)) g.ai.calm(n); cop.yaw = cop.wantYaw = (float) Math.atan2(cop.x - s.x, cop.z - s.z); t.frames(40); cop.yaw = cop.wantYaw = (float) Math.atan2(cop.x - s.x, cop.z - s.z); t.frames(5);
        g.law.all().computeIfAbsent(cop.homeJurisdiction, q -> new HashMap<>()).merge(s.id, 5000, Integer::sum); g.law.crime(s, "THEFT", v.id, 60, null, g.state.newRequestId());
        if (FILM) CityChecksReel.film("pricechase" + go, AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(s, cop), List.of());
        int ran = 0, wanted = 0, after = 0, shots = 0; float far = 0, x0 = s.x, z0 = s.z; double t0 = g.time; var shot = new HashMap<Long, Double>(); for (Npc n : g.npcs) shot.put(n.id, n.gunShotAt); long held = c.firearms.heldFire;
        while (g.time - t0 < (c.apprehension.cases.containsKey(s.id) ? 75 : 10) && !g.law.inCustody(s) && s.alive) {
            t.frames(1); listen(); var k = c.apprehension.cases.get(s.id); if (k != null && k.step == dark.law.Apprehension.Step.FLEE) ran++; if (g.law.bounty(s.id, cop.homeJurisdiction) > 0) wanted++; far = Math.max(far, (float) Math.hypot(s.x - x0, s.z - z0));
            for (Npc n : g.npcs) if (n.watch()) { if (n.loaded && k != null && k.officers.contains(n.id) && Math.hypot(n.vx, n.vz) > 2) after++; if (n.gunShotAt > shot.getOrDefault(n.id, -99.0)) { shot.put(n.id, n.gunShotAt); if (n.fightTarget == s.id) shots++; }   /* at him. There's other people getting shot at in this town */ }
        }
        System.out.printf(Locale.ROOT, "    (price) ran %.1f s and %.0f m, police on foot after him %.1f s, wanted %.1f s, %d shots, %d held, custody %b after %.0f s%n", ran / 60f, far, after / 60f, wanted / 60f, shots, c.firearms.heldFire - held, g.law.inCustody(s), g.time - t0);
        t.need("and nobody laid a stick on him for having a price on him", booked(cop.id, "ASSAULT", "ARMED_ASSAULT", "DISORDERLY") == 0); if (ran < 60) { t.need("no chase, no shots either (" + shots + ")", shots == 0); if (FILM && t.reel.rolling()) t.cut(); return false; }
        t.need("he ran and they went after him", ran > 60 && after > 60); t.need("with the price on him all the way", wanted > 60); t.need("and nobody fired a shot (" + shots + ")", shots == 0); boolean got = t.need("they got him, breathing", s.alive && g.law.inCustody(s));
        if (FILM && t.reel.rolling()) { t.frames(90); t.cut(); } if (!got) return true;
        // now somebody wipes his duty while he's in cuffs. That used to take the whole game down
        var e = c.arrests.escorts.get(s.id); if (!t.need("there's a copper walking him in", e != null)) return true; int wiped = 0; for (int f = 0; f < 60 * 8 && c.arrests.escorts.containsKey(s.id); f++) { if (f % 20 == 0) { s.duty = null; wiped++; } t.frames(1); }
        t.need("lost his duty " + wiped + " times and he's still coming along", wiped > 5 && g.law.inCustody(s) && (s.duty != null || !c.arrests.escorts.containsKey(s.id))); return true;
    }
    private static boolean hit(rpg.actor.Actor a, Npc v) {
        float hp = v.hp; for (int f = 0; f < 60 * 6 && v.hp >= hp; f++) {
            float dx = v.x - a.x, dz = v.z - a.z, d = Math.max(.1f, (float) Math.hypot(dx, dz)); if (d > 1.1f || d < .6f) g.teleport(a, v.x - dx / d * .9f, DevCity.FLOOR, v.z - dz / d * .9f); a.yaw = (float) Math.atan2(a.x - v.x, a.z - v.z); if (a instanceof Npc n) n.wantYaw = a.yaw; else g.controller.snapTo(a.yaw);
            if (f % 45 == 0) c.melee.attack(a, false, a.yaw, 0, 0); t.frames(1);
        }
        return v.hp < hp;
    }
    /** Who's allowed to hit who, and when it stops. The robbed one, the one who steps in, and the player at both. */
    static void selfDefence() {
        String[] name = {"the one being robbed", "somebody stepping in", "the player, robbed", "the player stepping in", "the player starts it"}; String[] fists = {"DISORDERLY", "ASSAULT", "ARMED_ASSAULT"};
        for (int go = 0; go < name.length; go++) {
            stage("who started it: " + name[go], 13); Npc m = one(Temperament.DEFIANT, "restless", X, Z), v = one(Temperament.UNYIELDING, "gruff", X + 1.3f, Z), h = one(Temperament.RESOLUTE, "protective", X, Z + 2); t.frames(5); g.player.sheathed = true; if (c.loadout.drawn() != null) c.loadout.holsterHand();
            rpg.actor.Actor by = go == 0 ? v : go == 1 ? h : g.player, robbed = go == 2 ? g.player : v; if (by == g.player) t.at(X, DevCity.FLOOR, Z - 1, 0); long[] n0 = {booked(by.id, fists), booked(m.id, fists)};
            if (go < 4) { g.ai.say(m, "Your wallet. Now."); g.law.started(m, robbed); }
            boolean hit = hit(by, m); t.need(name[go] + ": the first punch lands", hit); long n1 = booked(by.id, fists);
            if (go == 4) { t.need("that's on the player", n1 > n0[0]); g.law.onHit(m, g.player, g.state.newRequestId()); t.need("and him hitting back isn't on him", booked(m.id, fists) == n0[1]); continue; }
            t.need("and it's not a crime (" + (n1 - n0[0]) + ")", n1 == n0[0]);
            // now he's had enough. Hands up, and a second for everybody to notice
            g.ai.calm(m); if (by instanceof Npc n) g.ai.calm(n); for (int f = 0; f < 60 * 3; f++) { m.handsUpUntil = g.time + .3; m.fightTarget = 0; t.frames(1); } hit = hit(by, m); long n2 = booked(by.id, fists);
            t.need(name[go] + ": he's done, hit him again", hit); t.need("and now it is one (" + (n2 - n1) + ")", n2 > n1);
        }
    }
    /** The player walks into the middle of it. First they get told, then they get hit. And somebody who likes them. */
    static void rowPlayer() {
        for (int round = 0; round < 2; round++) {
            stage(round == 0 ? "the player gets in the middle" : "one of them's a friend", 13); g.ui.console.core.set("ai_ignore_player", "0");
            Npc a = one(Temperament.VOLATILE, "restless", X - .7f, Z), b = one(Temperament.UNYIELDING, "gruff", X + .7f, Z); if (round == 1) c.relations.nudge(b.id, c.me, .5f, "a favour"); t.frames(20);
            var r = c.life.quarrels.start(a, b, Quarrels.Why.BUMP); if (FILM) CityChecksReel.film("player" + round, AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(round == 1 ? b : g.player), round == 1 ? List.of(a, g.player) : List.of(a, b));
            boolean told = false, ally = false, one = false; double over = -1;
            for (int f = 0; f < 60 * 40 && (over < 0 || g.time - over < 7); f++) {
                if (r.step == Quarrels.Step.WORDS && f % 240 > 100) g.teleport(g.player, r.x(), DevCity.FLOOR, r.z() + .3f); else if (f % 240 == 0 && r.step == Quarrels.Step.WORDS) g.teleport(g.player, X, DevCity.FLOOR, Z + 3);
                t.frames(1); listen(); told |= (words(a) + words(b)).matches("(?s).*(concern you|Do you mind|Stay out).*"); ally |= b.fightTarget == a.id && r.end == Quarrels.End.PLAYER; one |= a.fightTarget == g.player.id;
                if (r.step == Quarrels.Step.OVER && over < 0) over = g.time;
            }
            if (FILM) t.cut(); t.need("it became the player's problem (" + r.end + ")", r.end == Quarrels.End.PLAYER);
            if (round == 0) t.need("at least one of them went for the player", one); else t.need("the friend took the player's side", ally);
            for (Npc n : List.of(a, b)) g.ai.calm(n);
        }
        g.ui.console.core.set("ai_ignore_player", "1");
    }
    /** Nobody placed, nobody nudged: stand on the plaza and count. LIFE_MINUTES, LIFE_HOUR. */
    static void rowStreet() {
        t.section("Life: standing about on the plaza"); CityChecksEvents.bind(); CityChecks004.fresh(); double hour = Double.parseDouble(System.getenv().getOrDefault("LIFE_HOUR", "17.2")), mins = Double.parseDouble(System.getenv().getOrDefault("LIFE_MINUTES", "6"));
        CityChecksEvents.jump(hour); g.ui.console.core.set("ai_ignore_player", "1"); Quarrels.trace = true; float[] p = DevCity.place("plaza").point("gather"); t.at(p[0], p[1], p[2], 0); t.frames(300);
        var q = c.life.quarrels; q.forget(); int s0 = q.started, b0 = q.blows, k0 = q.bumps; double t0 = g.time, first = -1; Quarrels.Row filming = null; int n0 = 0, close = 0; var had = new HashSet<Quarrels.Row>();
        while (g.time - t0 < mins * 60) {
            t.frames(10); n0 = Math.max(n0, (int) g.npcs.stream().filter(n -> n.loaded && n.alive).count()); if (q.started > s0 && first < 0) first = g.time - t0;
            for (var r : q.rows) if (had.add(r) && Math.hypot(r.x() - p[0], r.z() - p[2]) < 45) close++;
            if (FILM && !q.rows.isEmpty() && filming == null) { filming = q.rows.getFirst(); show("street", filming, 60, true); }
        }
        System.out.printf(Locale.ROOT, "    (street) %.0f minutes from %.1f: %d bumps, %d rows, %d came to blows, ends %s, first after %.0f s, %d people loaded, %d within 45 m%n", mins, hour, q.bumps - k0, q.started - s0, q.blows - b0, q.ends, first, n0, close);
        t.need("something started by itself (" + (q.started - s0) + ")", q.started > s0); t.need("and it isn't a war zone from where you're stood (" + close + ")", close <= Math.max(2, mins));
    }
    private static final boolean FILM = "1".equals(System.getenv("CITY_DRAW")) || "1".equals(System.getenv("CITY_FILM"));
}
