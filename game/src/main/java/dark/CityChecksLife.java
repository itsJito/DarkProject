package dark;

import static dark.CityChecks.c;
import static dark.CityChecks.g;
import static dark.CityChecks.t;

import astratto.cam.AstrattoCam;
import dark.ai.People;
import dark.ai.Quarrels;
import dark.ai.Routine;
import dark.role.Roles;
import dark.social.Temperament;
import dark.world.DevCity;
import java.util.*;
import rpg.ai.Brain;
import rpg.ai.Npc;

/** Simon: what people get up to when nobody told them to. CITY_ONLY=crewShouts, rowFight, rowCools, rowPolice, rowPlayer, rowStreet */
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
            for (Npc o : g.npcs) if (o.routine != null && o.routine.postPlace != null && !o.watch()) {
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
    private static Quarrels.Row collide(Npc a, Npc b, int seconds) {
        var q = c.life.quarrels;
        float near = 9; int b0 = q.bumps;
        for (int f = 0; f < seconds * 60; f++) {
            Quarrels.Row r = q.of(a); if (r != null) return r; near = Math.min(near, a.distTo(b));
            if (f % 240 == 239) { System.out.printf(Locale.ROOT, "      (bump) closest %.2f m, %d bumps%n", near, q.bumps - b0); near = 9; }
            if (f % 240 == 0) {   // from another side every go, they remember a road that didn't work
                double k = f / 240 * .7; float cx = (float) Math.cos(k), cz = (float) Math.sin(k); q.forget();
                g.teleport(a, X - 2.2f * cx, DevCity.FLOOR, Z - 2.2f * cz); g.teleport(b, X + 2.2f * cx, DevCity.FLOOR, Z + 2.2f * cz);
                a.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, X + 5 * cx, Z + 5 * cz, Float.NaN, false, g.time + 3, "walking"); b.duty = new rpg.ai.Duty(rpg.ai.Duty.Kind.EVENT, 0, X - 5 * cx, Z - 5 * cz, Float.NaN, false, g.time + 3, "walking");
                for (Npc n : List.of(a, b)) { n.nextThink = 0; n.legs = null; n.hasGoalPos = false; n.navPauseUntil = 0; n.failStreak = 0; }
            }
            if (a.duty != null && a.distTo(b) < 1.1f) { a.duty = b.duty = null; a.nextThink = b.nextThink = 0; }
            t.frames(1);
        }
        return null;
    }
    private static void show(String name, Quarrels.Row r, int seconds, boolean film) {
        if (film) CityChecksReel.film(name, AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(r.a, r.b), List.of());
        Quarrels.Step was = r.step; double over = -1; most = 0;
        for (int f = 0; f < seconds * 60 && (over < 0 || g.time - over < 9); f++) {
            t.frames(1); listen(); most = Math.max(most, (int) g.npcs.stream().filter(c.life.onlookers::watching).filter(n -> n.distTo(r.x(), r.z()) < 12).count());
            if (r.step != was) { was = r.step; if (film && t.reel.rolling()) t.reel.mark(r.step == Quarrels.Step.BLOWS ? "the shove" : "over"); if (r.step == Quarrels.Step.OVER) over = g.time; }
        }
        if (film) t.cut();
        System.out.printf(Locale.ROOT, "    (row) %s: %s after %d turns, %d watching at most, hp %.0f and %.0f%n", name, r.end, r.turns, most, (double) r.a.hp, (double) r.b.hp);
    }
    private static int most;

    static void rowFight() {
        stage("a bump turns into a fistfight", 13);
        Npc a = one(Temperament.VOLATILE, "restless", X - 2, Z), b = one(Temperament.UNYIELDING, "gruff", X + 2, Z); t.frames(30);
        int b0 = c.life.quarrels.blows; float ra = c.relations.of(a.id, b.id), rb = c.relations.of(b.id, a.id);
        var r = collide(a, b, 60); if (!t.need("walking into each other starts it", r != null)) return; street();
        show("row", r, 75, FILM);
        t.need("it came to blows", c.life.quarrels.blows > b0); t.need("it ended (" + r.end + ")", r.step == Quarrels.Step.OVER); t.need("both alive", a.alive && b.alive);
        t.need("people came to watch (" + most + ")", most >= 2);
        t.need("they think less of each other", c.relations.of(a.id, b.id) < ra && c.relations.of(b.id, a.id) < rb);
        t.need("and it's stopped", a.fightTarget != b.id && b.fightTarget != a.id);
        // tomorrow's problem: same two, same pavement
        for (Npc n : List.copyOf(cast)) if (n != a && n != b) { cast.remove(n); g.ai.discard(n); }
        c.life.quarrels.forget(); a.hp = a.maxHp(); b.hp = b.maxHp(); a.duty = b.duty = null; a.fearOf = b.fearOf = 0; c.life.motives.forget(); g.teleport(a, X - 1.2f, DevCity.FLOOR, Z); g.teleport(b, X + 1.2f, DevCity.FLOOR, Z);
        Quarrels.Row again = null; for (int f = 0; f < 60 * 12 && again == null; f++) { a.wantYaw = (float) Math.atan2(a.x - b.x, a.z - b.z); b.wantYaw = (float) Math.atan2(b.x - a.x, b.z - a.z); t.frames(1); listen(); again = c.life.quarrels.of(a); if (again != null && !(again.a == b || again.b == b)) again = null; }
        t.need("next time they don't need a bump (" + (again == null ? "nothing" : again.why) + ")", again != null && again.why == Quarrels.Why.BLOOD);
    }
    static void rowCools() {
        stage("two mild people get over it", 13);
        Npc a = one(Temperament.ASSERTIVE, "cheerful", X - 2, Z), b = one(Temperament.PATIENT, "easygoing", X + 2, Z); int b0 = c.life.quarrels.blows, done = 0;
        for (int i = 0; i < 3; i++) { c.life.quarrels.forget(); a.duty = b.duty = null; g.teleport(a, X - .7f, DevCity.FLOOR, Z); g.teleport(b, X + .7f, DevCity.FLOOR, Z); t.frames(20); var r = c.life.quarrels.start(a, b, Quarrels.Why.TALK); show("cools" + i, r, 45, FILM && i == 0); if (r.step == Quarrels.Step.OVER) done++; }
        t.need("all three finished (" + done + ")", done == 3); t.need("and nobody got hit", c.life.quarrels.blows == b0);
    }
    static void rowPolice() {
        stage("a cop walks past", 13);
        Npc a = one(Temperament.VOLATILE, "restless", X - .7f, Z), b = one(Temperament.UNYIELDING, "gruff", X + .7f, Z); t.frames(20);
        var r = c.life.quarrels.start(a, b, Quarrels.Why.BUMP); for (int f = 0; f < 60 * 45 && r.step == Quarrels.Step.WORDS; f++) { t.frames(1); listen(); }
        if (!t.need("it came to blows", r.step == Quarrels.Step.BLOWS)) return; t.frames(180);
        Npc cop = People.make(g, People.Kind.POLICE, X, Z + 9, 0); cast.add(cop); cop.yaw = cop.wantYaw = (float) Math.atan2(0, 9);
        show("cop", r, 25, FILM); System.out.println("    (cop) " + cop.name + ": " + cop.goal + ", " + cop.lastOutcome + "; cases " + c.enforcement.incidents.values().stream().filter(i -> i.truth() == a.id || i.truth() == b.id).map(i -> i.kind + (i.discovered ? " known" : " unknown")).toList());
        t.need("they broke it off (" + r.end + ")", r.step == Quarrels.Step.OVER); t.need("the police know about it", c.enforcement.incidents.values().stream().anyMatch(i -> (i.truth() == a.id || i.truth() == b.id) && i.discovered));
    }
    /** The player walks into the middle of it. First they get told, then they get hit. And somebody who likes them. */
    static void rowPlayer() {
        for (int round = 0; round < 2; round++) {
            stage(round == 0 ? "the player gets in the middle" : "one of them's a friend", 13); g.ui.console.core.set("ai_ignore_player", "0");
            Npc a = one(Temperament.VOLATILE, "restless", X - .7f, Z), b = one(Temperament.UNYIELDING, "gruff", X + .7f, Z); if (round == 1) c.relations.nudge(b.id, c.me, .5f, "a favour"); t.frames(20);
            var r = c.life.quarrels.start(a, b, Quarrels.Why.BUMP); if (FILM) CityChecksReel.film("player" + round, AstrattoCam.Size.FULL, AstrattoCam.Angle.SIDE, List.of(g.player), List.of(a, b));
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
    private static final boolean FILM = "1".equals(System.getenv("CITY_DRAW"));
}
